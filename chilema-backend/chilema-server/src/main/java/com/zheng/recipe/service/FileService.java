package com.zheng.recipe.service;

import com.zheng.recipe.common.BizException;
import com.zheng.recipe.common.UploadFiles;
import com.zheng.recipe.common.UserContext;
import com.zheng.recipe.config.AppProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * @className FileService
 * @description 保存用户上传的菜品图片、步骤图、头像，并返回可访问地址
 * @author zhengchaoqun
 * @date 2026/11/27 14:11
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FileService {

    /** 从其他平台转存来的图片，文件名带这个前缀，用来和用户自己上传的图片区分开 */
    private static final String IMPORTED_PREFIX = "imp_";

    private static final Set<String> ALLOWED_EXT = new HashSet<>(Arrays.asList("jpg", "jpeg", "png", "gif", "webp"));

    /** 做菜视频的文件名带这个前缀，保存菜谱时靠它确认填进来的确实是传到本服务的视频 */
    private static final String VIDEO_PREFIX = "vid_";

    private static final Set<String> VIDEO_EXT = new HashSet<>(Arrays.asList("mp4", "mov", "m4v"));

    /** 单张图片的大小上限。整个上传请求的上限为了视频放宽了，图片仍按原来的 10MB 限制 */
    private static final long MAX_IMAGE_BYTES = 10L * 1024 * 1024;

    /** 单个视频的大小上限，与配置里的上传请求上限、网关的请求体上限保持一致 */
    private static final long MAX_VIDEO_BYTES = 50L * 1024 * 1024;

    private final AppProperties appProperties;

    private final ContentSecurityService contentSecurityService;

    /** 缩略图最长边的像素。列表里的封面最大显示约 350 像素宽，留一点余量保证高清屏上不糊 */
    private static final int THUMB_MAX_SIDE = 480;

    public String uploadImage(MultipartFile file) {
        // 1. 校验：非空、且扩展名在图片白名单内（文件名由服务端重新生成，不使用用户传入的名字，防止路径穿越）
        if (file == null || file.isEmpty()) {
            throw new BizException("请选择图片");
        }
        if (file.getSize() > MAX_IMAGE_BYTES) {
            throw new BizException("图片太大了，请压缩后再上传");
        }
        String ext = StringUtils.getFilenameExtension(file.getOriginalFilename());
        ext = ext == null ? "" : ext.toLowerCase(Locale.ROOT);
        if (!ALLOWED_EXT.contains(ext)) {
            throw new BizException("只支持 jpg / png / gif / webp 图片");
        }

        // 2. 保存并返回访问地址
        try (InputStream in = file.getInputStream()) {
            return saveImage(in, ext, false);
        } catch (IOException e) {
            log.error("读取上传的图片失败", e);
            throw new BizException("图片上传失败，请重试");
        }
    }

    /**
     * 保存用户上传的做菜视频，返回访问地址。视频不送微信的内容安全检测（那个接口不支持视频），
     * 带视频的菜谱公开时由管理员在后台人工审核
     */
    public String uploadVideo(MultipartFile file) {
        // 1. 校验：非空、大小不超限、扩展名在视频白名单内
        if (file == null || file.isEmpty()) {
            throw new BizException("请选择视频");
        }
        if (file.getSize() > MAX_VIDEO_BYTES) {
            throw new BizException("视频太大了，请控制在 50MB 以内");
        }
        String ext = StringUtils.getFilenameExtension(file.getOriginalFilename());
        ext = ext == null ? "" : ext.toLowerCase(Locale.ROOT);
        if (!VIDEO_EXT.contains(ext)) {
            throw new BizException("只支持 mp4 / mov 视频");
        }

        // 2. 保存并返回访问地址
        try (InputStream in = file.getInputStream()) {
            return saveVideo(in, ext);
        } catch (IOException e) {
            log.error("保存视频失败", e);
            throw new BizException("视频上传失败，请重试");
        }
    }

    /**
     * 把一段视频的内容存到上传目录，返回访问地址。用户上传和"链接导入时转存视频"都走这里。
     * 边读边写，不把整个视频放进内存；内容超过大小上限或读到一半出错时删掉没写完的文件再抛出异常
     *
     * @param ext 扩展名，调用方必须已确认是允许的视频格式
     */
    public String saveVideo(InputStream in, String ext) throws IOException {
        // 1. 按日期分目录保存，文件名由服务端生成，不使用用户传入的名字，防止路径穿越
        String day = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        String fileName = VIDEO_PREFIX + UUID.randomUUID().toString().replace("-", "") + "." + ext;
        Path target = Paths.get(appProperties.getUpload().getDir()).toAbsolutePath().normalize()
                .resolve(day).resolve(fileName);
        Files.createDirectories(target.getParent());
        try (OutputStream out = Files.newOutputStream(target)) {
            byte[] buffer = new byte[65536];
            long total = 0;
            int read;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > MAX_VIDEO_BYTES) {
                    throw new IOException("视频超过大小上限");
                }
                out.write(buffer, 0, read);
            }
        } catch (IOException e) {
            Files.deleteIfExists(target);
            throw e;
        }

        // 2. 拼出访问地址，对应 WebConfig 中的 /files/** 映射
        String baseUrl = appProperties.getUpload().getBaseUrl();
        if (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        return baseUrl + "/files/" + day + "/" + fileName;
    }

    /**
     * 一个地址是不是存在本服务的视频（用户上传的，或链接导入时转存的）
     */
    public static boolean isUploadedVideo(String url) {
        if (url == null || !url.contains("/files/") || !url.contains("/" + VIDEO_PREFIX)) {
            return false;
        }
        String ext = StringUtils.getFilenameExtension(url);
        return ext != null && VIDEO_EXT.contains(ext.toLowerCase(Locale.ROOT));
    }

    /**
     * 把一张图片的内容存到上传目录，返回访问地址。用户上传和"链接导入时转存图片"都走这里，
     * 所以两种来源的图片都会送去做内容安全检测
     *
     * @param ext      扩展名，调用方必须已确认是允许的图片格式
     * @param imported 是否是从其他平台转存来的图片
     */
    public String saveImage(InputStream in, String ext, boolean imported) {
        // 1. 按日期分目录保存，文件名由服务端生成。转存来的图片在文件名上做标记
        String day = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        String fileName = (imported ? IMPORTED_PREFIX : "") + UUID.randomUUID().toString().replace("-", "") + "." + ext;
        Path target = Paths.get(appProperties.getUpload().getDir()).toAbsolutePath().normalize()
                .resolve(day).resolve(fileName);
        try {
            Files.createDirectories(target.getParent());
            Files.copy(in, target);
        } catch (IOException e) {
            log.error("保存图片失败, target={}", target, e);
            throw new BizException("图片上传失败，请重试");
        }

        // 2. 拼出访问地址，对应 WebConfig 中的 /files/** 映射
        String baseUrl = appProperties.getUpload().getBaseUrl();
        if (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        String url = baseUrl + "/files/" + day + "/" + fileName;

        // 3. 提交内容安全检测（异步出结果，违规的图片会在回调时被删除）
        contentSecurityService.submitImageCheck(UserContext.currentUserId(), url, day + "/" + fileName);
        return url;
    }

    /**
     * 取一张图片的缩略图文件，没有就现场生成并保存。列表页用缩略图，能明显减少流量和加载时间。
     * 生成不了缩略图时（文件已被删除返回 null；格式不支持则返回原图）由调用方决定怎么响应
     *
     * @param relativePath 图片相对上传目录的路径，调用方必须已校验过格式
     */
    public Path thumbnail(String relativePath) {
        Path root = Paths.get(appProperties.getUpload().getDir()).toAbsolutePath().normalize();
        Path original = root.resolve(relativePath).normalize();
        Path thumb = root.resolve(UploadFiles.thumbRelativePath(relativePath)).normalize();
        // 1. 再校验一次路径都在上传目录内，防止被用来读取其他文件
        if (!original.startsWith(root) || !thumb.startsWith(root) || !Files.isRegularFile(original)) {
            return null;
        }
        // 2. 已经生成过，直接用
        if (Files.isRegularFile(thumb)) {
            return thumb;
        }
        try {
            // 3. 读原图。ImageIO 不支持的格式（如 webp）读出来是 null，这种情况退回原图
            BufferedImage source = ImageIO.read(original.toFile());
            if (source == null) {
                return original;
            }
            // 4. 原图本来就不大时不放大，按原尺寸重新编码
            double scale = Math.min(1.0, (double) THUMB_MAX_SIDE / Math.max(source.getWidth(), source.getHeight()));
            int width = Math.max(1, (int) Math.round(source.getWidth() * scale));
            int height = Math.max(1, (int) Math.round(source.getHeight() * scale));
            // 5. 画到白底的 RGB 画布上再存成 JPEG：JPEG 没有透明通道，直接转会让透明区域变黑
            BufferedImage target = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            Graphics2D graphics = target.createGraphics();
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, width, height);
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.drawImage(source, 0, 0, width, height, null);
            graphics.dispose();
            // 6. 先写临时文件再改名：两个请求同时生成同一张缩略图时，不会读到写了一半的文件
            Files.createDirectories(thumb.getParent());
            Path temp = Files.createTempFile(thumb.getParent(), "thumb", ".tmp");
            ImageIO.write(target, "jpg", temp.toFile());
            Files.move(temp, thumb, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            return thumb;
        } catch (IOException | RuntimeException e) {
            // 图片损坏等原因生成失败时退回原图，保证列表里至少能显示
            log.warn("生成缩略图失败, relativePath={}", relativePath, e);
            return original;
        }
    }
}
