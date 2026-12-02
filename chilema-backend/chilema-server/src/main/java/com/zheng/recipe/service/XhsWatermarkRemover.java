package com.zheng.recipe.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.util.StreamUtils;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * @className XhsWatermarkRemover
 * @description 去掉小红书分享页图片正中间的平台标志：确认图上确实有这个标志后，参照同一张图不带标志的小预览图，从标志周围找最像的画面把它盖住的地方补上
 * @author zhengchaoqun
 * @date 2026/12/02 19:01
 */
@Slf4j
@Component
public class XhsWatermarkRemover {

    /** 标志的形状：一行一行的点阵，# 是标志盖住的像素。标志大小固定，不随图片大小变，位置在图片正中间 */
    private static final String TEMPLATE_FILE = "xhs-watermark.txt";

    /** 标志是不透明的白色，亮度高于这个值的像素才算"是标志" */
    private static final int WHITE_LUMA = 215;

    /** 模板上的像素里至少有这么大比例是白的，才认为图上有标志。实测带标志的图在 0.93 以上，没有标志的图接近 0 */
    private static final double MATCH_RATIO = 0.85;

    /** 标志边缘有一圈压缩留下的发白像素，补的时候把范围往外扩这么多像素 */
    private static final int DILATE = 2;

    /** 补的时候一次贴一小块，小块是边长 2 * PATCH_RADIUS + 1 的正方形 */
    private static final int PATCH_RADIUS = 3;

    /** 在标志四周这么多像素以内找可以贴过来的小块 */
    private static final int SEARCH_RADIUS = 40;

    /** 挑小块时"预览图上像不像"相对"和已有画面接不接得上"的比重 */
    private static final double GUIDE_WEIGHT = 3.0;

    /** 补完之后在补过的像素上轻轻抹几遍，盖住小块之间的接缝 */
    private static final int SEAM_SMOOTH_ROUNDS = 1;

    private static final float JPEG_QUALITY = 0.92f;

    /** 模板：template[y][x] 为 true 表示这个位置是标志。读不到模板文件时为空数组，这时不做任何处理 */
    private final boolean[][] template;

    public XhsWatermarkRemover() {
        boolean[][] loaded = new boolean[0][];
        try {
            String[] lines = StreamUtils.copyToString(new ClassPathResource(TEMPLATE_FILE).getInputStream(), StandardCharsets.UTF_8).split("\n");
            loaded = new boolean[lines.length][];
            for (int y = 0; y < lines.length; y++) {
                String line = lines[y].trim();
                loaded[y] = new boolean[line.length()];
                for (int x = 0; x < line.length(); x++) {
                    loaded[y][x] = line.charAt(x) == '#';
                }
            }
        } catch (IOException e) {
            log.warn("读取水印模板失败，导入的图片将保持原样", e);
        }
        this.template = loaded;
    }

    /**
     * 去掉图片正中间的平台标志，返回处理后的 JPEG 内容。
     * 图上没有这个标志、图片格式读不了（如 webp）、或处理出错时返回 null，调用方继续用原图
     *
     * @param preview 同一张图不带标志的小预览图，用来还原标志盖住的画面（比如作者写在图上的字）。
     *                没有时传 null，这时只能按"和四周接得上"去补，盖住的地方有字时补出来的不一定对
     */
    public byte[] remove(byte[] data, byte[] preview) {
        if (template.length == 0) {
            return null;
        }
        try {
            // 1. 读图。读不了的格式直接放弃
            BufferedImage source = ImageIO.read(new ByteArrayInputStream(data));
            if (source == null) {
                return null;
            }
            int width = source.getWidth();
            int height = source.getHeight();
            int templateHeight = template.length;
            int templateWidth = template[0].length;
            // 标志的左上角。四周要留出补图时取样的余量，图片太小就不处理
            int left = width / 2 - templateWidth / 2;
            int top = height / 2 - templateHeight / 2;
            int margin = DILATE + PATCH_RADIUS + 1;
            if (left < margin || top < margin || left + templateWidth + margin > width || top + templateHeight + margin > height) {
                return null;
            }
            // 统一转成 RGB，后面按像素读写，也保证能存成 JPEG
            BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            Graphics2D graphics = image.createGraphics();
            graphics.drawImage(source, 0, 0, null);
            graphics.dispose();

            // 2. 确认图上有标志：模板上的像素在图里绝大多数是白的。没有标志的图不动
            int total = 0;
            int white = 0;
            for (int y = 0; y < templateHeight; y++) {
                for (int x = 0; x < templateWidth; x++) {
                    if (!template[y][x]) {
                        continue;
                    }
                    total++;
                    int rgb = image.getRGB(left + x, top + y);
                    int luma = (((rgb >> 16) & 0xFF) * 299 + ((rgb >> 8) & 0xFF) * 587 + (rgb & 0xFF) * 114) / 1000;
                    if (luma > WHITE_LUMA) {
                        white++;
                    }
                }
            }
            if (total == 0 || (double) white / total < MATCH_RATIO) {
                return null;
            }

            // 3. 只在标志附近的一块区域里处理：标志四周各留出找小块的范围，碰到图片边缘就截断
            int reach = SEARCH_RADIUS + PATCH_RADIUS;
            int regionLeft = Math.max(0, left - reach);
            int regionTop = Math.max(0, top - reach);
            int regionWidth = Math.min(width, left + templateWidth + reach) - regionLeft;
            int regionHeight = Math.min(height, top + templateHeight + reach) - regionTop;
            // 3.1 标出要补的像素：标志本身，再往外扩一圈
            boolean[][] mask = new boolean[regionHeight][regionWidth];
            for (int y = 0; y < templateHeight; y++) {
                for (int x = 0; x < templateWidth; x++) {
                    if (!template[y][x]) {
                        continue;
                    }
                    for (int dy = -DILATE; dy <= DILATE; dy++) {
                        for (int dx = -DILATE; dx <= DILATE; dx++) {
                            mask[top - regionTop + y + dy][left - regionLeft + x + dx] = true;
                        }
                    }
                }
            }
            // 3.2 这块区域的颜色，[y][x][0..2] 分别是红绿蓝
            int[][][] color = new int[regionHeight][regionWidth][3];
            for (int y = 0; y < regionHeight; y++) {
                for (int x = 0; x < regionWidth; x++) {
                    int rgb = image.getRGB(regionLeft + x, regionTop + y);
                    color[y][x][0] = (rgb >> 16) & 0xFF;
                    color[y][x][1] = (rgb >> 8) & 0xFF;
                    color[y][x][2] = rgb & 0xFF;
                }
            }
            // 3.3 参照图：把小预览图放大到和原图一样大，取出同一块区域。它很模糊，不能直接贴，只用来判断"哪两处画面相像"。
            //     预览图读不了、或者长宽比和原图对不上（说明被裁过，位置对不齐）时没有参照图，guide 为 null
            int[][][] guide = null;
            BufferedImage small = preview == null ? null : ImageIO.read(new ByteArrayInputStream(preview));
            if (small != null && Math.abs((double) small.getWidth() / small.getHeight() - (double) width / height) < 0.01) {
                BufferedImage scaled = new BufferedImage(regionWidth, regionHeight, BufferedImage.TYPE_INT_RGB);
                Graphics2D scaledGraphics = scaled.createGraphics();
                scaledGraphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                scaledGraphics.translate(-regionLeft, -regionTop);
                scaledGraphics.drawImage(small, 0, 0, width, height, null);
                scaledGraphics.dispose();
                guide = new int[regionHeight][regionWidth][3];
                for (int y = 0; y < regionHeight; y++) {
                    for (int x = 0; x < regionWidth; x++) {
                        int rgb = scaled.getRGB(x, y);
                        guide[y][x][0] = (rgb >> 16) & 0xFF;
                        guide[y][x][1] = (rgb >> 8) & 0xFF;
                        guide[y][x][2] = rgb & 0xFF;
                    }
                }
            }
            // 3.4 可以拿来贴的小块：以它为中心的整个小块都在区域内，并且一个标志像素都不沾
            boolean[][] usable = new boolean[regionHeight][regionWidth];
            for (int y = PATCH_RADIUS; y < regionHeight - PATCH_RADIUS; y++) {
                for (int x = PATCH_RADIUS; x < regionWidth - PATCH_RADIUS; x++) {
                    boolean clean = true;
                    for (int dy = -PATCH_RADIUS; dy <= PATCH_RADIUS && clean; dy++) {
                        for (int dx = -PATCH_RADIUS; dx <= PATCH_RADIUS; dx++) {
                            if (mask[y + dy][x + dx]) {
                                clean = false;
                                break;
                            }
                        }
                    }
                    usable[y][x] = clean;
                }
            }

            // 4. 一小块一小块地补，直到没有要补的像素。抹平式的补法会留下一块糊斑，贴真实的画面才能保住纹理和字的清晰边缘
            boolean[][] unknown = new boolean[regionHeight][regionWidth];
            for (int y = 0; y < regionHeight; y++) {
                unknown[y] = mask[y].clone();
            }
            while (true) {
                // 4.1 选下一个要补的位置：周围已知像素最多的那个，这样总是从最有把握的地方补起
                int targetX = -1;
                int targetY = -1;
                int mostKnown = -1;
                for (int y = PATCH_RADIUS; y < regionHeight - PATCH_RADIUS; y++) {
                    for (int x = PATCH_RADIUS; x < regionWidth - PATCH_RADIUS; x++) {
                        if (!unknown[y][x]) {
                            continue;
                        }
                        int known = 0;
                        for (int dy = -PATCH_RADIUS; dy <= PATCH_RADIUS; dy++) {
                            for (int dx = -PATCH_RADIUS; dx <= PATCH_RADIUS; dx++) {
                                if (!unknown[y + dy][x + dx]) {
                                    known++;
                                }
                            }
                        }
                        if (known > mostKnown) {
                            mostKnown = known;
                            targetX = x;
                            targetY = y;
                        }
                    }
                }
                if (targetX < 0) {
                    break;
                }
                // 4.2 在可用的小块里找最像的一个。"像"看两样：这个位置周围已知的像素和它接不接得上；
                //     两处在预览图上像不像（预览图上标志盖住的地方也是有画面的，所以能知道这里原本大概是什么）
                int sourceX = -1;
                int sourceY = -1;
                double best = Double.MAX_VALUE;
                for (int y = PATCH_RADIUS; y < regionHeight - PATCH_RADIUS; y++) {
                    for (int x = PATCH_RADIUS; x < regionWidth - PATCH_RADIUS; x++) {
                        if (!usable[y][x]) {
                            continue;
                        }
                        double cost = 0;
                        for (int dy = -PATCH_RADIUS; dy <= PATCH_RADIUS && cost < best; dy++) {
                            for (int dx = -PATCH_RADIUS; dx <= PATCH_RADIUS; dx++) {
                                int[] candidate = color[y + dy][x + dx];
                                if (!unknown[targetY + dy][targetX + dx]) {
                                    int[] current = color[targetY + dy][targetX + dx];
                                    for (int c = 0; c < 3; c++) {
                                        int diff = current[c] - candidate[c];
                                        cost += diff * diff;
                                    }
                                }
                                if (guide != null) {
                                    int[] here = guide[targetY + dy][targetX + dx];
                                    int[] there = guide[y + dy][x + dx];
                                    for (int c = 0; c < 3; c++) {
                                        int diff = here[c] - there[c];
                                        cost += GUIDE_WEIGHT * diff * diff;
                                    }
                                }
                            }
                        }
                        if (cost < best) {
                            best = cost;
                            sourceX = x;
                            sourceY = y;
                        }
                    }
                }
                if (sourceX < 0) {
                    // 区域里找不到一块不沾标志的画面（图片太小），放弃处理
                    return null;
                }
                // 4.3 把这一小块里还没补的像素贴过来
                for (int dy = -PATCH_RADIUS; dy <= PATCH_RADIUS; dy++) {
                    for (int dx = -PATCH_RADIUS; dx <= PATCH_RADIUS; dx++) {
                        if (unknown[targetY + dy][targetX + dx]) {
                            color[targetY + dy][targetX + dx] = color[sourceY + dy][sourceX + dx].clone();
                            unknown[targetY + dy][targetX + dx] = false;
                        }
                    }
                }
            }

            // 5. 贴过来的小块之间会有细小的接缝，在补过的像素上轻轻抹一下：每个像素和上下左右的平均值各占一半
            for (int round = 0; round < SEAM_SMOOTH_ROUNDS; round++) {
                int[][][] smoothed = new int[regionHeight][regionWidth][];
                for (int y = 1; y < regionHeight - 1; y++) {
                    for (int x = 1; x < regionWidth - 1; x++) {
                        if (!mask[y][x]) {
                            continue;
                        }
                        int[] value = new int[3];
                        for (int c = 0; c < 3; c++) {
                            value[c] = (color[y][x][c] * 4 + color[y - 1][x][c] + color[y + 1][x][c] + color[y][x - 1][c] + color[y][x + 1][c] + 4) / 8;
                        }
                        smoothed[y][x] = value;
                    }
                }
                for (int y = 1; y < regionHeight - 1; y++) {
                    for (int x = 1; x < regionWidth - 1; x++) {
                        if (smoothed[y][x] != null) {
                            color[y][x] = smoothed[y][x];
                        }
                    }
                }
            }

            // 6. 写回图片，存成高质量的 JPEG
            for (int y = 0; y < regionHeight; y++) {
                for (int x = 0; x < regionWidth; x++) {
                    if (mask[y][x]) {
                        image.setRGB(regionLeft + x, regionTop + y, (color[y][x][0] << 16) | (color[y][x][1] << 8) | color[y][x][2]);
                    }
                }
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageWriter writer = ImageIO.getImageWritersByFormatName("jpg").next();
            try (ImageOutputStream imageOut = ImageIO.createImageOutputStream(out)) {
                ImageWriteParam param = writer.getDefaultWriteParam();
                param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                param.setCompressionQuality(JPEG_QUALITY);
                writer.setOutput(imageOut);
                writer.write(null, new IIOImage(image, null, null), param);
            } finally {
                writer.dispose();
            }
            return out.toByteArray();
        } catch (IOException | RuntimeException e) {
            // 图片损坏等原因处理不了时用原图，不影响导入
            log.warn("去除图片水印失败，保留原图", e);
            return null;
        }
    }
}
