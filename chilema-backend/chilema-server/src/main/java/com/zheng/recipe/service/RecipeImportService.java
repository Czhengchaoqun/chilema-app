package com.zheng.recipe.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zheng.recipe.common.BizException;
import com.zheng.recipe.dto.RecipeDraft;
import com.zheng.recipe.dto.RecipeImportVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @className RecipeImportService
 * @description 从小红书的分享链接导入菜谱：像收到链接的人那样打开公开的分享页，取出标题、正文和图片，整理成草稿交给用户确认
 * @author zhengchaoqun
 * @date 2026/11/30 15:44
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RecipeImportService {

    /** 只允许访问这些域名（含子域名）。链接是用户填的，不加限制的话可以被用来探测服务器所在的内网 */
    private static final List<String> PAGE_HOSTS = Arrays.asList("xhslink.cn", "xhslink.com", "xiaohongshu.com");

    /** 笔记图片所在的域名 */
    private static final List<String> IMAGE_HOSTS = Arrays.asList("xhscdn.com");

    private static final Pattern URL_PATTERN = Pattern.compile("https?://[A-Za-z0-9._~:/?#\\[\\]@!$&'()*+,;=%-]+");

    /** 普通手机浏览器的标识：分享页是给手机浏览器看的，用它才能拿到手机版页面 */
    private static final String USER_AGENT = "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15"
            + " (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1";

    private static final int MAX_REDIRECTS = 6;
    private static final int TIMEOUT_MILLIS = 10000;
    private static final int MAX_PAGE_BYTES = 3 * 1024 * 1024;
    private static final int MAX_IMAGE_BYTES = 5 * 1024 * 1024;

    /** 最多转存几张图，与一道菜谱最多能放的成品图数量一致 */
    private static final int MAX_IMAGES = 9;

    /** 交给看图模型读的配图：单张和合计的大小上限。太大的不给模型看，只转存 */
    private static final int MAX_MODEL_IMAGE_BYTES = 2 * 1024 * 1024;
    private static final int MAX_MODEL_TOTAL_BYTES = 6 * 1024 * 1024;

    /** 转存视频最多花这么久，超过就不要视频了：整个导入要在小程序的等待时间内返回，前面读页面、转存图片、整理文字已经用掉一部分 */
    private static final int VIDEO_BUDGET_MILLIS = 30000;

    private static final String SOURCE_NAME = "小红书";

    private static final int MAX_SOURCE_TEXT = 5000;

    private static final String STATE_MARK = "window.__INITIAL_STATE__=";

    private final RecipeRecognizeService recipeRecognizeService;

    private final FileService fileService;

    private final XhsWatermarkRemover xhsWatermarkRemover;

    private final ObjectMapper objectMapper;

    public RecipeImportVO importFromLink(String text) {
        // 1. 从整段分享文字里找出链接，并确认是支持的平台
        Matcher matcher = URL_PATTERN.matcher(text);
        if (!matcher.find()) {
            throw new BizException("没有找到链接。请在小红书里点“分享”再点“复制链接”，然后整段粘贴过来");
        }
        String link = matcher.group();
        if (!hostAllowed(link, PAGE_HOSTS)) {
            throw new BizException("目前只支持小红书的分享链接，其他平台的菜谱可以复制文字后粘贴进来");
        }

        // 2. 打开分享页
        String html = fetchPage(link);

        // 3. 取出笔记的标题、正文、作者和图片
        JsonNode note = findNote(html);
        if (note == null) {
            throw new BizException("这条笔记打不开，可能已被删除或设为仅自己可见");
        }
        String title = note.path("title").asText("");
        String desc = note.path("desc").asText("");
        String author = note.path("user").path("nickName").asText(note.path("user").path("nickname").asText(""));

        if (!StringUtils.hasText(title) && !StringUtils.hasText(desc)) {
            throw new BizException("这条笔记没有文字内容，没法导入");
        }

        // 4. 转存图片。原图地址带有效期，过一阵就打不开，所以要存一份到自己的服务里；个别图片失败不影响导入。
        //    转存的同时把图片内容留一份（modelImages），下一步交给看图模型读图上的字；
        //    modelImageUrls 记下交给模型的每一张转存后的地址，模型说"第几张"时靠它找回是哪张
        List<String> images = new ArrayList<>();
        List<String> modelImages = new ArrayList<>();
        List<String> modelImageUrls = new ArrayList<>();
        int[] modelBytes = {0};
        for (JsonNode image : note.path("imageList")) {
            if (images.size() >= MAX_IMAGES) {
                break;
            }
            int modelCount = modelImages.size();
            // 页面给每张图配了一张不带平台标志的小预览图，去标志时拿它做参照
            String previewUrl = "";
            for (JsonNode info : image.path("infoList")) {
                if ("H5_PRV".equals(info.path("imageScene").asText(""))) {
                    previewUrl = info.path("url").asText("");
                }
            }
            String saved = copyImage(image.path("url").asText(""), previewUrl, modelImages, modelBytes);
            if (saved != null) {
                images.add(saved);
                if (modelImages.size() > modelCount) {
                    modelImageUrls.add(saved);
                }
            }
        }

        // 5. 视频笔记开始转存视频。视频地址和图片一样带有效期，所以要存一份。
        //    视频有几十兆，转存要十几秒，放到后台和下一步的整理同时进行，两件事加起来才不会超过小程序的等待时间
        JsonNode stream = note.path("video").path("media").path("stream").path("h264").path(0);
        String streamUrl = stream.path("masterUrl").asText("");
        boolean hasVideo = hostAllowed(streamUrl, IMAGE_HOSTS) && "mp4".equals(stream.path("format").asText(""));
        CompletableFuture<String> videoTransfer = null;
        if (hasVideo) {
            videoTransfer = CompletableFuture.supplyAsync(() -> {
                // 5.1 限定总用时：对方给得慢的时候不能一直等下去
                long deadline = System.currentTimeMillis() + VIDEO_BUDGET_MILLIS;
                try {
                    HttpURLConnection connection = open(streamUrl);
                    if (connection.getResponseCode() != 200) {
                        connection.disconnect();
                        return null;
                    }
                    try (InputStream in = new FilterInputStream(connection.getInputStream()) {
                        @Override
                        public int read(byte[] buffer, int offset, int length) throws IOException {
                            if (System.currentTimeMillis() > deadline) {
                                throw new IOException("转存视频超时");
                            }
                            return super.read(buffer, offset, length);
                        }
                    }) {
                        // 5.2 大小上限由保存方法把关，超了会抛异常
                        return fileService.saveVideo(in, "mp4");
                    }
                } catch (IOException | RuntimeException e) {
                    log.warn("转存视频失败, url={}", streamUrl, e);
                    return null;
                }
            });
        }

        // 6. 把标题、正文和配图整理成菜名、食材、步骤。标题放在第一行，规则拆分时会把它当菜名
        String sourceText = title + "\n" + desc;
        // 6.1 视频笔记的做法大多只在视频里，先让看图模型把视频看一遍。给模型的是笔记原来的视频地址：
        //     模型那边要自己下载视频，从原地址下载只要几秒，从本服务下载受带宽限制要一分多钟
        RecipeDraft draft = hasVideo ? recipeRecognizeService.recognizeVideoNote(sourceText, streamUrl) : null;
        // 6.2 不是视频笔记、或视频没看成时，按图文笔记整理：配了大模型用大模型，否则按规则拆分
        if (draft == null) {
            draft = recipeRecognizeService.recognizeNote(sourceText, modelImages);
        }

        // 7. 按模型的判断把配图分到各个步骤，其余的留作成品图。只整理了文字、没有照片编号时，全部留作成品图
        // 7.1 每一步配的图。同一张图只配给最先用到它的那一步
        List<String> steps = draft.getSteps() == null ? new ArrayList<>() : draft.getSteps();
        List<String> stepImages = new ArrayList<>();
        Set<String> usedBySteps = new HashSet<>();
        for (int i = 0; i < steps.size(); i++) {
            Integer number = draft.getStepPhotos() != null && i < draft.getStepPhotos().size() ? draft.getStepPhotos().get(i) : null;
            String url = number == null || number < 1 || number > modelImageUrls.size() ? "" : modelImageUrls.get(number - 1);
            stepImages.add(url.isEmpty() || !usedBySteps.add(url) ? "" : url);
        }
        // 7.2 成品图：模型选的成品图排第一张当封面（它同时是某一步的图也保留），后面是没有分给步骤的图
        Integer coverNumber = draft.getCoverPhoto();
        String cover = coverNumber == null || coverNumber < 1 || coverNumber > modelImageUrls.size() ? "" : modelImageUrls.get(coverNumber - 1);
        List<String> coverImages = new ArrayList<>();
        if (!cover.isEmpty()) {
            coverImages.add(cover);
        }
        for (String image : images) {
            if (!image.equals(cover) && !usedBySteps.contains(image)) {
                coverImages.add(image);
            }
        }
        // 7.3 图全被分给了步骤时，留原来的第一张当封面，不让菜谱没有封面
        if (coverImages.isEmpty() && !images.isEmpty()) {
            coverImages.add(images.get(0));
        }

        // 8. 等视频转存完。转存不了不影响导入，只是菜谱里没有视频
        String videoUrl = videoTransfer == null ? null : videoTransfer.join();

        // 9. 备注里注明出处
        String source = "来自小红书" + (StringUtils.hasText(author) ? " @" + author : "") + " 的笔记";
        String remark = StringUtils.hasText(draft.getRemark()) ? draft.getRemark() + "\n" + source : source;

        RecipeImportVO vo = new RecipeImportVO();
        vo.setName(draft.getName());
        vo.setCategory(draft.getCategory());
        vo.setIngredients(draft.getIngredients());
        vo.setSteps(steps);
        vo.setRemark(remark.length() > 500 ? remark.substring(remark.length() - 500) : remark);
        vo.setImages(coverImages);
        vo.setStepImages(stepImages);
        vo.setVideoUrl(videoUrl);
        // 10. 带上来源平台和原文，保存菜谱时一起存下。表情符号是 4 字节字符，有的库表存不了，统一去掉
        vo.setImportSource(SOURCE_NAME);
        sourceText = sourceText.replaceAll("[\\x{10000}-\\x{10FFFF}]", "").trim();
        vo.setSourceText(sourceText.length() > MAX_SOURCE_TEXT ? sourceText.substring(0, MAX_SOURCE_TEXT) : sourceText);
        return vo;
    }

    /**
     * 打开分享链接并返回页面内容。短链接会跳转几次才到笔记页，这里自己一跳一跳地跟，
     * 每一跳都检查域名，防止被带到别的地址
     */
    private String fetchPage(String link) {
        String current = link;
        try {
            for (int i = 0; i < MAX_REDIRECTS; i++) {
                if (!hostAllowed(current, PAGE_HOSTS)) {
                    throw new BizException("这个链接跳到了不支持的地址，没法导入");
                }
                HttpURLConnection connection = open(current);
                int status = connection.getResponseCode();
                if (status >= 300 && status < 400) {
                    String location = connection.getHeaderField("Location");
                    connection.disconnect();
                    if (!StringUtils.hasText(location)) {
                        break;
                    }
                    current = new URL(new URL(current), location).toString();
                    continue;
                }
                // 被带到登录页或"页面不存在"，说明这条笔记已经不能公开查看
                if (status != 200 || current.contains("/login") || current.contains("/404")) {
                    connection.disconnect();
                    throw new BizException("这条笔记打不开，可能已被删除或设为仅自己可见");
                }
                try (InputStream in = connection.getInputStream()) {
                    return new String(readLimited(in, MAX_PAGE_BYTES), StandardCharsets.UTF_8);
                }
            }
        } catch (IOException e) {
            log.warn("打开分享链接失败, link={}", link, e);
            throw new BizException("链接暂时打不开，请稍后再试");
        }
        throw new BizException("这个链接打不开，请确认是从小红书里复制的分享链接");
    }

    /** 从页面内嵌的数据里找出笔记：同时带有标题、正文和图片列表的那个节点 */
    private JsonNode findNote(String html) {
        int start = html.indexOf(STATE_MARK);
        if (start < 0) {
            return null;
        }
        int end = html.indexOf("</script>", start);
        if (end < 0) {
            return null;
        }
        // 页面数据是 JS 对象写法，里面的 undefined 不是合法 JSON，换成 null 才能解析
        String json = html.substring(start + STATE_MARK.length(), end)
                .replaceAll("(?<=[:\\[,])undefined(?=[,}\\]])", "null");
        try {
            return findNoteNode(objectMapper.readTree(json));
        } catch (IOException e) {
            log.warn("解析分享页数据失败", e);
            return null;
        }
    }

    private JsonNode findNoteNode(JsonNode node) {
        if (node.isObject() && node.has("desc") && node.has("title") && node.has("imageList")) {
            return node;
        }
        for (Iterator<JsonNode> it = node.elements(); it.hasNext(); ) {
            JsonNode found = findNoteNode(it.next());
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    /**
     * 下载一张笔记图片并存到本服务，返回新的地址；下载不了时返回 null
     *
     * @param previewUrl  这张图不带平台标志的小预览图地址，去标志时做参照；没有时传空串
     * @param modelImages 交给看图模型的图片，下载成功且大小没超限时把这张加进去
     * @param modelBytes  已经加进 modelImages 的图片合计多少字节，只有一个元素，用数组是为了能在这里累加
     */
    private String copyImage(String url, String previewUrl, List<String> modelImages, int[] modelBytes) {
        if (!hostAllowed(url, IMAGE_HOSTS)) {
            return null;
        }
        try {
            HttpURLConnection connection = open(url);
            if (connection.getResponseCode() != 200) {
                connection.disconnect();
                return null;
            }
            String type = String.valueOf(connection.getContentType()).toLowerCase(Locale.ROOT);
            String ext = type.contains("png") ? "png" : type.contains("webp") ? "webp" : type.contains("gif") ? "gif" : "jpg";
            byte[] data;
            try (InputStream in = connection.getInputStream()) {
                data = readLimited(in, MAX_IMAGE_BYTES);
            }
            // 去掉图片正中间的平台标志。图上没有标志或处理不了时返回 null，继续用原图。
            // 小预览图下载不了不影响导入，只是标志盖住的地方补得粗一些
            byte[] preview = null;
            if (hostAllowed(previewUrl, IMAGE_HOSTS)) {
                try {
                    HttpURLConnection previewConnection = open(previewUrl);
                    if (previewConnection.getResponseCode() == 200) {
                        try (InputStream in = previewConnection.getInputStream()) {
                            preview = readLimited(in, MAX_IMAGE_BYTES);
                        }
                    } else {
                        previewConnection.disconnect();
                    }
                } catch (IOException | BizException e) {
                    log.warn("下载预览图失败, url={}", previewUrl, e);
                }
            }
            byte[] cleaned = xhsWatermarkRemover.remove(data, preview);
            if (cleaned != null) {
                data = cleaned;
                ext = "jpg";
            }
            String saved = fileService.saveImage(new ByteArrayInputStream(data), ext, true);
            if (data.length <= MAX_MODEL_IMAGE_BYTES && modelBytes[0] + data.length <= MAX_MODEL_TOTAL_BYTES) {
                modelBytes[0] += data.length;
                modelImages.add("data:image/" + ("jpg".equals(ext) ? "jpeg" : ext) + ";base64," + Base64.getEncoder().encodeToString(data));
            }
            return saved;
        } catch (IOException | BizException e) {
            log.warn("转存图片失败, url={}", url, e);
            return null;
        }
    }

    private HttpURLConnection open(String url) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        // 跳转由调用方自己处理，这样每一跳都能检查域名
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(TIMEOUT_MILLIS);
        connection.setReadTimeout(TIMEOUT_MILLIS);
        connection.setRequestProperty("User-Agent", USER_AGENT);
        return connection;
    }

    /** 地址必须是 http(s)、默认端口，并且域名是允许的域名或它的子域名 */
    private boolean hostAllowed(String url, List<String> hosts) {
        try {
            URL parsed = new URL(url);
            String protocol = parsed.getProtocol();
            if (!"http".equals(protocol) && !"https".equals(protocol)) {
                return false;
            }
            if (parsed.getPort() != -1 && parsed.getPort() != parsed.getDefaultPort()) {
                return false;
            }
            String host = parsed.getHost().toLowerCase(Locale.ROOT);
            return hosts.stream().anyMatch(h -> host.equals(h) || host.endsWith("." + h));
        } catch (IOException e) {
            return false;
        }
    }

    /** 最多读 max 个字节，超出就报错，避免对方返回超大内容把内存占满 */
    private byte[] readLimited(InputStream in, int max) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) != -1) {
            out.write(buffer, 0, read);
            if (out.size() > max) {
                throw new IOException("内容超过大小上限");
            }
        }
        return out.toByteArray();
    }
}
