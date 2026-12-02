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
 * @description 去掉小红书分享页图片正中间的平台标志：确认图上确实有这个标志后，参照同一张图不带标志的小预览图，把标志盖住的地方补上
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

    /** 补完之后在补过的范围内再抹匀多少遍，去掉一圈一圈往里填留下的痕迹 */
    private static final int SMOOTH_ROUNDS = 10;

    /** 判断一个位置附近有没有字或花纹时，看预览图上它周围这么多像素以内的明暗差 */
    private static final int DETAIL_RADIUS = 5;

    /**
     * 明暗差低于 DETAIL_LOW 算底色平整，只用周围的画面补；高于 DETAIL_HIGH 算有字或花纹，完全参照预览图；中间的按比例混合。
     * 预览图压缩得厉害，平整的地方本身就有 30～50 的噪点，下限要定在这之上
     */
    private static final double DETAIL_LOW = 60;
    private static final double DETAIL_HIGH = 120;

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
     *                没有时传 null，这时只能用标志周围的画面去补，盖住的地方有字或花纹时会糊成一片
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
            int margin = DILATE + 3;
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

            // 3. 只在标志附近的一小块区域里处理。先标出要补的像素：标志本身，再往外扩一圈
            int regionLeft = left - margin;
            int regionTop = top - margin;
            int regionWidth = templateWidth + margin * 2;
            int regionHeight = templateHeight + margin * 2;
            boolean[][] mask = new boolean[regionHeight][regionWidth];
            for (int y = 0; y < templateHeight; y++) {
                for (int x = 0; x < templateWidth; x++) {
                    if (!template[y][x]) {
                        continue;
                    }
                    for (int dy = -DILATE; dy <= DILATE; dy++) {
                        for (int dx = -DILATE; dx <= DILATE; dx++) {
                            mask[y + margin + dy][x + margin + dx] = true;
                        }
                    }
                }
            }
            // 这块区域原来的颜色，[y][x][0..2] 分别是红绿蓝
            double[][][] origin = new double[regionHeight][regionWidth][3];
            for (int y = 0; y < regionHeight; y++) {
                for (int x = 0; x < regionWidth; x++) {
                    int rgb = image.getRGB(regionLeft + x, regionTop + y);
                    origin[y][x][0] = (rgb >> 16) & 0xFF;
                    origin[y][x][1] = (rgb >> 8) & 0xFF;
                    origin[y][x][2] = rgb & 0xFF;
                }
            }

            // 4. 第一种补法：只用标志周围的画面往里补。底色平整的地方这样补最干净，但标志盖住的地方有字或花纹时会糊成一片
            double[][][] color = new double[regionHeight][regionWidth][3];
            for (int y = 0; y < regionHeight; y++) {
                for (int x = 0; x < regionWidth; x++) {
                    color[y][x] = origin[y][x].clone();
                }
            }
            fill(color, mask);

            // 5. 第二种补法：参照不带标志的小预览图，把被盖住的字和花纹找回来
            // 5.1 把预览图放大到和原图一样大，取出同一块区域。
            //     预览图读不了、或者长宽比和原图对不上（说明被裁过，位置对不齐）时跳过这一步
            BufferedImage small = preview == null ? null : ImageIO.read(new ByteArrayInputStream(preview));
            if (small != null && Math.abs((double) small.getWidth() / small.getHeight() - (double) width / height) < 0.01) {
                BufferedImage scaled = new BufferedImage(regionWidth, regionHeight, BufferedImage.TYPE_INT_RGB);
                Graphics2D scaledGraphics = scaled.createGraphics();
                scaledGraphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                scaledGraphics.translate(-regionLeft, -regionTop);
                scaledGraphics.drawImage(small, 0, 0, width, height, null);
                scaledGraphics.dispose();
                double[][][] guide = new double[regionHeight][regionWidth][3];
                for (int y = 0; y < regionHeight; y++) {
                    for (int x = 0; x < regionWidth; x++) {
                        int rgb = scaled.getRGB(x, y);
                        guide[y][x][0] = (rgb >> 16) & 0xFF;
                        guide[y][x][1] = (rgb >> 8) & 0xFF;
                        guide[y][x][2] = rgb & 0xFF;
                    }
                }
                // 5.2 预览图的颜色和原图有细微出入，直接贴上去会有色差。所以补的是"原图减预览图"的差：
                //     这个差在标志周围是已知的，往里补完再加回预览图，颜色就和四周接得上
                double[][][] diff = new double[regionHeight][regionWidth][3];
                for (int y = 0; y < regionHeight; y++) {
                    for (int x = 0; x < regionWidth; x++) {
                        for (int c = 0; c < 3; c++) {
                            diff[y][x][c] = origin[y][x][c] - guide[y][x][c];
                        }
                    }
                }
                fill(diff, mask);
                // 5.3 两种补法按位置混合：预览图上这一带明暗变化大（有字、有花纹）就用第二种，
                //     变化小（底色平整）就用第一种，因为预览图很小、噪点多，放大后在平整的地方反而显得脏
                for (int y = 0; y < regionHeight; y++) {
                    for (int x = 0; x < regionWidth; x++) {
                        if (!mask[y][x]) {
                            continue;
                        }
                        double min = 255;
                        double max = 0;
                        for (int dy = -DETAIL_RADIUS; dy <= DETAIL_RADIUS; dy++) {
                            for (int dx = -DETAIL_RADIUS; dx <= DETAIL_RADIUS; dx++) {
                                int ny = y + dy;
                                int nx = x + dx;
                                if (ny < 0 || nx < 0 || ny >= regionHeight || nx >= regionWidth) {
                                    continue;
                                }
                                double luma = guide[ny][nx][0] * 0.299 + guide[ny][nx][1] * 0.587 + guide[ny][nx][2] * 0.114;
                                min = Math.min(min, luma);
                                max = Math.max(max, luma);
                            }
                        }
                        double weight = Math.max(0, Math.min(1, (max - min - DETAIL_LOW) / (DETAIL_HIGH - DETAIL_LOW)));
                        for (int c = 0; c < 3; c++) {
                            color[y][x][c] += weight * (guide[y][x][c] + diff[y][x][c] - color[y][x][c]);
                        }
                    }
                }
            }

            // 6. 写回图片，存成高质量的 JPEG
            for (int y = 0; y < regionHeight; y++) {
                for (int x = 0; x < regionWidth; x++) {
                    if (mask[y][x]) {
                        int rgb = 0;
                        for (int c = 0; c < 3; c++) {
                            rgb = (rgb << 8) | Math.max(0, Math.min(255, (int) Math.round(color[y][x][c])));
                        }
                        image.setRGB(regionLeft + x, regionTop + y, rgb);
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

    /**
     * 把 mask 标出的像素补上：从外往里一圈一圈地填，再抹匀。两种补法都要用，所以单独成一个方法
     *
     * @param color 这块区域每个像素的值，[y][x][0..2]；mask 以外的是已知的，mask 以内的会被改写
     */
    private void fill(double[][][] color, boolean[][] mask) {
        int regionHeight = mask.length;
        int regionWidth = mask[0].length;
        // 1. 从外往里一圈一圈地补：每一轮只补紧挨着"已知像素"的那些，值取周围已知像素的加权平均，离得近的权重大
        boolean[][] unknown = new boolean[regionHeight][regionWidth];
        for (int y = 0; y < regionHeight; y++) {
            unknown[y] = mask[y].clone();
        }
        boolean filled = true;
        while (filled) {
            filled = false;
            boolean[][] next = new boolean[regionHeight][regionWidth];
            for (int y = 0; y < regionHeight; y++) {
                next[y] = unknown[y].clone();
            }
            for (int y = 2; y < regionHeight - 2; y++) {
                for (int x = 2; x < regionWidth - 2; x++) {
                    if (!unknown[y][x]) {
                        continue;
                    }
                    double weightSum = 0;
                    double[] sum = new double[3];
                    int knownNeighbors = 0;
                    for (int dy = -2; dy <= 2; dy++) {
                        for (int dx = -2; dx <= 2; dx++) {
                            if (unknown[y + dy][x + dx]) {
                                continue;
                            }
                            if (Math.abs(dy) <= 1 && Math.abs(dx) <= 1) {
                                knownNeighbors++;
                            }
                            double weight = 1.0 / (dx * dx + dy * dy);
                            weightSum += weight;
                            for (int c = 0; c < 3; c++) {
                                sum[c] += color[y + dy][x + dx][c] * weight;
                            }
                        }
                    }
                    // 紧挨着的已知像素不到两个的留到下一轮，这样是整圈整圈地往里推，不会从一个角斜着灌进去
                    if (knownNeighbors >= 2) {
                        for (int c = 0; c < 3; c++) {
                            color[y][x][c] = sum[c] / weightSum;
                        }
                        next[y][x] = false;
                        filled = true;
                    }
                }
            }
            unknown = next;
        }

        // 2. 在补过的范围内抹匀几遍，去掉一圈一圈往里填留下的痕迹
        for (int round = 0; round < SMOOTH_ROUNDS; round++) {
            double[][][] smoothed = new double[regionHeight][regionWidth][];
            for (int y = 1; y < regionHeight - 1; y++) {
                for (int x = 1; x < regionWidth - 1; x++) {
                    if (!mask[y][x]) {
                        continue;
                    }
                    double[] value = new double[3];
                    for (int c = 0; c < 3; c++) {
                        value[c] = (color[y - 1][x][c] + color[y + 1][x][c] + color[y][x - 1][c] + color[y][x + 1][c]) / 4;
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
    }
}
