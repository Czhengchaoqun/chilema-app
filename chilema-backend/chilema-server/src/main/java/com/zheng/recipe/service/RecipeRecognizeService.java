package com.zheng.recipe.service;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.errors.AnthropicException;
import com.anthropic.models.messages.Base64ImageSource;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.StructuredMessage;
import com.anthropic.models.messages.StructuredMessageCreateParams;
import com.zheng.recipe.common.BizException;
import com.zheng.recipe.config.AppProperties;
import com.zheng.recipe.dto.RecipeDraft;
import com.zheng.recipe.dto.RecipeImportVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * @className RecipeRecognizeService
 * @description 调用 Claude 把粘贴的文字或菜谱截图识别成结构化菜谱草稿
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RecipeRecognizeService {

    /** Claude 单张图片 base64 前的大小上限约 5MB，留一点余量 */
    private static final long MAX_IMAGE_BYTES = 4L * 1024 * 1024;

    private static final List<String> IMAGE_EXT = Arrays.asList("jpg", "jpeg", "png", "gif", "webp");

    private static final Pattern DATA_URL = Pattern.compile("data:image/(jpeg|png|gif|webp);base64,([A-Za-z0-9+/=]+)");

    /** 一次识别最多交给模型多少张图。长截图会切成几段，每段算一张 */
    private static final int MAX_PIECES = 12;

    /** 等大模型回答的最长时间。小程序和网关都是 70 秒超时，要留出余量 */
    private static final int LLM_TIMEOUT_MILLIS = 60000;

    /** 图文一起识别时等得短一些：它失败后还要再用文字识别一次，两次加起来不能超过上面的 70 秒 */
    private static final int NOTE_TIMEOUT_MILLIS = 40000;

    /** 等模型看视频的最长时间。实测两分多钟的视频要十几秒；它失败后还要再按图文识别一次，所以比上面的还要短 */
    private static final int VIDEO_NOTE_TIMEOUT_MILLIS = 30000;

    private static final String PHOTO_PROMPT = "\n图片里的照片左上角有红底白字的数字，那是照片的编号。"
            + "长截图已经按步骤切开：一张图里带编号的照片，和这张图里它前后的文字属于同一步，照片上自带的说明文字不算这一步的文字。"
            + "steps 里每一步的 photo 填这一步的照片编号，同一张照片只配给一步；coverPhoto 填成品图的编号，可以和某一步的照片是同一张。"
            + "广告、评论区的照片不要用。";

    private static final String NOTE_PROMPT = "下面是一篇笔记的标题和正文，前面的图片是它的配图。"
            + "配图上常写着正文里没有的用量、火候和处理方法，这些也算原文，请结合图片和正文一起整理。\n"
            + "每张配图前面写了它是第几张，这就是它的编号。steps 里每一步的 photo 填拍的是这一步、或图上的字说的是这一步的那张配图的编号，"
            + "同一张图只配给一步；找不到对应的图就填 0，不要硬配，也不要为了配图多写一步没有文字的步骤。"
            + "几张照片拼在一起的图、只拍了备好的食材的图不要配给步骤。coverPhoto 填最能代表成品的那张配图的编号。\n\n";

    private static final String VIDEO_NOTE_PROMPT = "下面是一篇视频笔记的标题和正文，前面的视频是它的内容。"
            + "这类笔记的食材、用量和做法大多只出现在视频的画面和字幕里，正文里往往没有，这些也算原文，请看完视频后结合正文一起整理。\n"
            + "字幕是自动识别出来的，常有错别字和听错的词，按做菜的常识理解它的意思，不要把看不懂的字幕原样抄进来。"
            + "食材的用量只写视频里说了或画面上看得出来的，不要在用量和步骤后面加括号解释你是怎么判断的。"
            + "菜名用这道菜本身的名字，不要用笔记的标题。\n\n";

    /** 步骤怎么划分：一般情况由模型按顺序拆 */
    private static final String STEP_RULE = "- 步骤按顺序拆分，每步一条，不要带\"1.\"\"第一步\"这类序号。\n";

    /** 步骤怎么划分：截图里有照片时照原文的分法，这样每一步和它的照片才能对上 */
    private static final String STEP_RULE_WITH_PHOTO = "- 步骤的划分：如果原文自己已经分好了步骤（有\"步骤1\"\"步骤2\"\"第一步\"这样的标题），严格照原文的分法，原文有几步 steps 就有几条，"
            + "每条的内容是这一步标题下面的全部文字，不要带\"步骤1\"这个标题本身；一步里面的文字如果还列了 1、2、3 几个小点，这些小点仍然属于这一步，"
            + "保留它们的序号、每个小点一行，不要把小点拆成单独的步骤；原文某一步只有照片没有文字时，这一步的文字留空。"
            + "只有原文没有分步骤时，才由你按顺序拆分，每步一条，不带序号。\n";

    private static final String SYSTEM_PROMPT = "你是菜谱小程序的录入助手。用户会给你一段从别处复制的菜谱文字，或一张菜谱截图/照片。"
            + "请把其中的菜谱整理成结构化数据，供用户在表单里确认后保存。\n"
            + "要求：\n"
            + "- 忠于原文，不要编造原文没有的食材、用量或步骤；原文没写用量就留空字符串。\n"
            + "- 去掉广告、点赞关注、作者寒暄等与做菜无关的内容。\n"
            + STEP_RULE
            + "- 如果内容里有多道菜，只整理第一道。\n"
            + "- 如果内容根本不是菜谱，name 返回空字符串，其余字段返回空。";

    private final AppProperties appProperties;

    private final RecipeTextParser recipeTextParser;

    private final LlmRecipeClient llmRecipeClient;

    private final LongImageSlicer longImageSlicer;

    private final FileService fileService;

    private volatile AnthropicClient client;

    public RecipeDraft recognizeText(String text) {
        // 1. 配了国内大模型就优先用它。调用失败（超时、欠费等）时不让用户白等，继续走第 3 步按规则拆分
        if (llmRecipeClient.available()) {
            RecipeDraft draft = null;
            try {
                draft = llmRecipeClient.recognize(SYSTEM_PROMPT, "请整理下面这段菜谱文字：\n\n" + text,
                        Collections.<String>emptyList(), null, false, false, LLM_TIMEOUT_MILLIS);
            } catch (BizException e) {
                log.warn("大模型识别文字失败，改用规则拆分");
            }
            if (draft != null) {
                // 模型认为内容不是菜谱时菜名为空，这种情况直接告诉用户，不再用规则硬拆
                if (!StringUtils.hasText(draft.getName())) {
                    throw new BizException("没有识别出菜谱内容，换一段文字试试");
                }
                return draft;
            }
        } else if (StringUtils.hasText(appProperties.getAi().getApiKey())) {
            // 2. 只配了 Claude 时用 Claude
            return recognize(Collections.singletonList(ContentBlockParam.ofText("请整理下面这段菜谱文字：\n\n" + text)));
        }

        // 3. 按常见写法拆分。效果不如大模型，但"食材：……步骤：1. 2. 3."这类规整的文字够用
        RecipeDraft draft = recipeTextParser.parse(null, text);
        if (!StringUtils.hasText(draft.getName())) {
            throw new BizException("没有识别出菜谱内容，换一段文字试试");
        }
        return draft;
    }

    /**
     * 整理一篇图文笔记。这类笔记常把用量、火候写在配图上，正文里反而没有，所以把配图和正文一起交给看图模型
     *
     * @param text   笔记的标题和正文
     * @param images 笔记的配图，每张是一个 data:image/...;base64,... 形式的字符串，可以为空
     * @return 草稿。图文一起整理成功时，coverPhoto 和 stepPhotos 里的编号指的是 images 里的第几张（从 1 开始）；只整理了文字时没有编号
     */
    public RecipeDraft recognizeNote(String text, List<String> images) {
        // 1. 有配图且配了国内大模型时，图文一起整理。失败或没整理出菜名时不报错，退到第 2 步只整理文字
        if (!images.isEmpty() && llmRecipeClient.available()) {
            try {
                RecipeDraft draft = llmRecipeClient.recognize(SYSTEM_PROMPT, NOTE_PROMPT + text, images, null, true, true, NOTE_TIMEOUT_MILLIS);
                if (StringUtils.hasText(draft.getName())) {
                    return draft;
                }
            } catch (BizException e) {
                log.warn("大模型图文一起识别失败，改为只识别文字");
            }
        }
        // 2. 只整理文字
        return recognizeText(text);
    }

    /**
     * 整理一篇视频笔记：让看图模型把视频看一遍，从画面和字幕里整理出食材和步骤
     *
     * @param text     笔记的标题和正文
     * @param videoUrl 视频的地址，必须是公网能直接打开的
     * @return 草稿；没配国内大模型、模型没看成、或没整理出菜名时返回 null，调用方改用别的办法
     */
    public RecipeDraft recognizeVideoNote(String text, String videoUrl) {
        if (!llmRecipeClient.available()) {
            return null;
        }
        try {
            RecipeDraft draft = llmRecipeClient.recognize(SYSTEM_PROMPT, VIDEO_NOTE_PROMPT + text, Collections.<String>emptyList(), videoUrl, false, false, VIDEO_NOTE_TIMEOUT_MILLIS);
            return StringUtils.hasText(draft.getName()) ? draft : null;
        } catch (BizException e) {
            log.warn("大模型看视频识别失败，改为只识别图文");
            return null;
        }
    }

    public RecipeImportVO recognizeImage(MultipartFile file) {
        // 1. 校验图片：非空、大小不超限、格式受支持
        if (file == null || file.isEmpty()) {
            throw new BizException("请选择图片");
        }
        if (file.getSize() > MAX_IMAGE_BYTES) {
            throw new BizException("图片太大了，请选择 4MB 以内的图片");
        }
        String ext = StringUtils.getFilenameExtension(file.getOriginalFilename());
        ext = ext == null ? "" : ext.toLowerCase(Locale.ROOT);
        if (!IMAGE_EXT.contains(ext)) {
            throw new BizException("只支持 jpg / png / gif / webp 图片");
        }

        // 2. 转成内嵌的图片字符串，和多张图走同一套识别
        try {
            String mime = "image/" + ("jpg".equals(ext) ? "jpeg" : ext);
            return recognizeImages(Collections.singletonList(
                    "data:" + mime + ";base64," + Base64.getEncoder().encodeToString(file.getBytes())));
        } catch (IOException e) {
            throw new BizException("图片读取失败，请重试");
        }
    }

    /**
     * 把一张或几张图片合并识别成一道菜谱。视频类平台的配料和步骤常分散在几个画面里，所以允许一次给多张截图；
     * 其中的长截图会先切成几段
     *
     * @param images 每张是一个 data:image/...;base64,... 形式的字符串
     */
    public RecipeImportVO recognizeImages(List<String> uploaded) {
        // 1. 校验格式：必须是内嵌的 jpg / png / gif / webp 图片
        for (String image : uploaded) {
            if (!DATA_URL.matcher(image == null ? "" : image).matches()) {
                throw new BizException("只支持 jpg / png / gif / webp 图片");
            }
        }

        // 2. 长截图切成几段，并找出截图里的照片、标上编号。只记张数和每张的大小，不记内容，识别不出来时靠它排查
        List<BufferedImage> photos = new ArrayList<>();
        List<String> images = longImageSlicer.slice(uploaded, MAX_PIECES, photos);
        log.info("识别图片, 上传 {} 张, 切段后 {} 张, 找到照片 {} 张, 上传的各张字符数={}", uploaded.size(), images.size(), photos.size(),
                uploaded.stream().map(String::length).collect(Collectors.toList()));
        String prompt = (images.size() > 1 ? "这几张图片说的是同一道菜（可能是一张长截图从上到下切开的几段，相邻两段会有少量重复），请按顺序合在一起整理成一份菜谱。" : "请整理这张图片里的菜谱。")
                + (photos.isEmpty() ? "" : PHOTO_PROMPT);

        // 3. 识别：配了国内大模型就用它的看图模型，否则用 Claude（图片放在文字指令之前）
        RecipeDraft draft;
        if (llmRecipeClient.available()) {
            // 有照片时换一条划分步骤的规则：照原文的分法，每一步才能和它的照片对上
            String systemPrompt = photos.isEmpty() ? SYSTEM_PROMPT : SYSTEM_PROMPT.replace(STEP_RULE, STEP_RULE_WITH_PHOTO);
            draft = llmRecipeClient.recognize(systemPrompt, prompt, images, null, !photos.isEmpty(), false, LLM_TIMEOUT_MILLIS);
            if (!StringUtils.hasText(draft.getName())) {
                throw new BizException("没有识别出菜谱内容，换一张图片试试");
            }
        } else {
            List<ContentBlockParam> blocks = new ArrayList<>();
            for (String image : images) {
                Matcher matcher = DATA_URL.matcher(image);
                matcher.matches();
                blocks.add(ContentBlockParam.ofImage(Base64ImageSource.builder()
                        .mediaType(Base64ImageSource.MediaType.of("image/" + matcher.group(1)))
                        .data(matcher.group(2))
                        .build()));
            }
            blocks.add(ContentBlockParam.ofText(prompt));
            draft = recognize(blocks);
        }

        // 4. 补上被模型省掉的"只有照片的步骤"。照片是从上到下编号的：一张照片没被任何一步用到，
        //    但排在它后面的照片被用到了，说明它是夹在步骤中间的一步（比如第一步只拍了备好的食材，没有文字），
        //    按顺序补成一步。排在所有已用照片之后的不补，那些是广告、评论区的图；成品图不重复补
        List<String> steps = new ArrayList<>(draft.getSteps() == null ? Collections.<String>emptyList() : draft.getSteps());
        List<Integer> stepPhotos = new ArrayList<>();
        for (int i = 0; i < steps.size(); i++) {
            Integer number = draft.getStepPhotos() != null && i < draft.getStepPhotos().size() ? draft.getStepPhotos().get(i) : null;
            stepPhotos.add(number == null || number < 1 || number > photos.size() ? 0 : number);
        }
        int lastUsed = stepPhotos.stream().mapToInt(Integer::intValue).max().orElse(0);
        for (int number = 1; number < lastUsed; number++) {
            if (stepPhotos.contains(number) || Integer.valueOf(number).equals(draft.getCoverPhoto())) {
                continue;
            }
            // 插在第一个用了更靠后照片的步骤前面
            int position = 0;
            while (stepPhotos.get(position) < number) {
                position++;
            }
            steps.add(position, "");
            stepPhotos.add(position, number);
        }

        // 5. 把成品图和步骤图存下来。只存用到的，截图里的广告、评论配图不会存。
        //    这些照片来自别的平台，按"导入的图片"保存
        RecipeImportVO vo = new RecipeImportVO();
        vo.setName(draft.getName());
        vo.setCategory(draft.getCategory());
        vo.setIngredients(draft.getIngredients());
        vo.setSteps(steps);
        vo.setRemark(draft.getRemark());
        Map<Integer, String> saved = new HashMap<>();
        String cover = savePhoto(draft.getCoverPhoto(), photos, saved);
        vo.setImages(cover.isEmpty() ? Collections.<String>emptyList() : Collections.singletonList(cover));
        List<String> stepImages = new ArrayList<>();
        // 同一张照片只配给最先用到它的那一步，模型偶尔会把一张图重复配给相邻的两步
        Set<Integer> usedBySteps = new HashSet<>();
        for (int i = 0; i < steps.size(); i++) {
            int number = stepPhotos.get(i);
            stepImages.add(number == 0 || !usedBySteps.add(number) ? "" : savePhoto(number, photos, saved));
        }
        vo.setStepImages(stepImages);
        return vo;
    }

    /**
     * 保存编号为 number 的照片并返回地址；编号无效或保存失败时返回空串。同一张照片只存一次
     *
     * @param saved 已经存过的照片：编号 -> 地址
     */
    private String savePhoto(Integer number, List<BufferedImage> photos, Map<Integer, String> saved) {
        if (number == null || number < 1 || number > photos.size()) {
            return "";
        }
        if (saved.containsKey(number)) {
            return saved.get(number);
        }
        String url = "";
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(photos.get(number - 1), "jpg", out);
            url = fileService.saveImage(new ByteArrayInputStream(out.toByteArray()), "jpg", true);
        } catch (IOException | BizException e) {
            log.warn("保存截图里的照片失败", e);
        }
        saved.put(number, url);
        return url;
    }

    private RecipeDraft recognize(List<ContentBlockParam> userContent) {
        // 1. 未配置 API Key 时直接提示，不影响手动录入
        AppProperties.Ai ai = appProperties.getAi();
        if (!StringUtils.hasText(ai.getApiKey())) {
            throw new BizException("智能识别服务尚未配置，请先手动录入");
        }

        // 2. 调用 Claude，使用结构化输出直接得到 RecipeDraft，避免自己解析 JSON
        StructuredMessageCreateParams<RecipeDraft> params = MessageCreateParams.builder()
                .model(ai.getModel())
                .maxTokens(16000L)
                .outputConfig(RecipeDraft.class)
                .system(SYSTEM_PROMPT)
                .addUserMessageOfContentBlockParams(userContent)
                .build();
        StructuredMessage<RecipeDraft> message;
        try {
            message = getClient().messages().create(params);
        } catch (AnthropicException e) {
            log.error("调用 Claude 识别菜谱失败", e);
            throw new BizException("识别失败，请稍后重试或手动录入");
        }

        // 3. 被拒答或输出被截断时，结构化内容不可信，按失败处理
        StopReason stopReason = message.stopReason().orElse(null);
        if (StopReason.REFUSAL.equals(stopReason) || StopReason.MAX_TOKENS.equals(stopReason)) {
            log.warn("Claude 识别菜谱未正常结束, stopReason={}", stopReason);
            throw new BizException("识别失败，请稍后重试或手动录入");
        }

        // 4. 取出草稿；菜名为空表示内容不是菜谱
        RecipeDraft draft = message.content().stream()
                .filter(block -> block.text().isPresent())
                .map(block -> block.text().get().text())
                .findFirst()
                .orElse(null);
        if (draft == null || !StringUtils.hasText(draft.getName())) {
            throw new BizException("没有识别出菜谱内容，换一段文字或图片试试");
        }
        return draft;
    }

    private AnthropicClient getClient() {
        // 懒加载：没配 API Key 的环境不需要创建客户端
        if (client == null) {
            synchronized (this) {
                if (client == null) {
                    AppProperties.Ai ai = appProperties.getAi();
                    AnthropicOkHttpClient.Builder builder = AnthropicOkHttpClient.builder()
                            .apiKey(ai.getApiKey())
                            // 小程序 wx.request 默认 60 秒超时，这里留出余量并关闭重试，避免用户端先超时
                            .timeout(Duration.ofSeconds(50))
                            .maxRetries(0);
                    if (StringUtils.hasText(ai.getBaseUrl())) {
                        builder.baseUrl(ai.getBaseUrl());
                    }
                    client = builder.build();
                }
            }
        }
        return client;
    }
}
