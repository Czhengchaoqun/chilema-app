package com.zheng.recipe.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Iterator;
import java.util.List;

/**
 * @className LongImageSlicer
 * @description 把长截图从上到下切成几段：图太长时看图模型会先整体缩小再看，上面的字就看不清，切开后每一段都接近一屏
 * @author zhengchaoqun
 * @date 2026/12/02 10:38
 */
@Slf4j
@Component
public class LongImageSlicer {

    /** 高是宽的多少倍以上算长截图 */
    private static final double LONG_RATIO = 2.2;

    /** 切出来的每一段，高大约是宽的多少倍（接近一屏） */
    private static final double PIECE_RATIO = 1.6;

    /** 相邻两段各多带一点对方的内容，避免正好把一行字切成两半 */
    private static final double OVERLAP = 0.04;

    /** 每一段最宽多少像素，手机截图一般就是这个宽度 */
    private static final int MAX_WIDTH = 1080;

    /** 超过这么多像素的图不切，原样交给模型：整张解码太占内存 */
    private static final long MAX_PIXELS = 40_000_000L;

    /**
     * @param images    每张是一个 data:image/...;base64,... 形式的字符串
     * @param maxPieces 所有图加起来最多多少段
     * @return 普通图片原样返回；长截图换成切开的几段，顺序不变
     */
    public List<String> slice(List<String> images, int maxPieces) {
        // 1. 读出每张图的宽高，算出各切几段。读不出宽高的（比如 webp）算 1 段，原样返回
        List<byte[]> contents = new ArrayList<>();
        int[] counts = new int[images.size()];
        int total = 0;
        for (int i = 0; i < images.size(); i++) {
            byte[] content = Base64.getDecoder().decode(images.get(i).substring(images.get(i).indexOf(',') + 1));
            contents.add(content);
            int[] size = readSize(content);
            counts[i] = 1;
            if (size != null && (long) size[0] * size[1] <= MAX_PIXELS && (double) size[1] / size[0] > LONG_RATIO) {
                counts[i] = (int) Math.ceil((double) size[1] / size[0] / PIECE_RATIO);
            }
            total += counts[i];
        }

        // 2. 总段数超了就从段数最多的那张开始减，每一段会比一屏高一些
        while (total > maxPieces) {
            int largest = 0;
            for (int i = 1; i < counts.length; i++) {
                if (counts[i] > counts[largest]) {
                    largest = i;
                }
            }
            if (counts[largest] <= 1) {
                break;
            }
            counts[largest]--;
            total--;
        }

        // 3. 逐张处理：只有 1 段的原样返回，其余的切开。切不了时（图片损坏等）也原样返回，交给模型尽力识别
        List<String> result = new ArrayList<>();
        for (int i = 0; i < images.size(); i++) {
            if (counts[i] <= 1) {
                result.add(images.get(i));
                continue;
            }
            try {
                result.addAll(cut(contents.get(i), counts[i]));
            } catch (IOException | RuntimeException e) {
                log.warn("切长截图失败，原样识别", e);
                result.add(images.get(i));
            }
        }
        return result;
    }

    /** 只读图片的宽高，不解码整张图；读不出来返回 null */
    private int[] readSize(byte[] content) {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(content))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                return null;
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in);
                return new int[]{reader.getWidth(0), reader.getHeight(0)};
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** 把一张图从上到下切成 count 段，每一段存成 JPEG */
    private List<String> cut(byte[] content, int count) throws IOException {
        BufferedImage source = ImageIO.read(new ByteArrayInputStream(content));
        if (source == null) {
            throw new IOException("图片解码失败");
        }
        double scale = Math.min(1.0, (double) MAX_WIDTH / source.getWidth());
        double step = (double) source.getHeight() / count;
        double extra = step * OVERLAP;
        List<String> pieces = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            int top = (int) Math.max(0, i * step - extra);
            int height = (int) Math.min(source.getHeight(), (i + 1) * step + extra) - top;
            int outWidth = Math.max(1, (int) Math.round(source.getWidth() * scale));
            int outHeight = Math.max(1, (int) Math.round(height * scale));
            // 画到白底的 RGB 画布上再存成 JPEG：JPEG 没有透明通道，直接转会让透明区域变黑
            BufferedImage piece = new BufferedImage(outWidth, outHeight, BufferedImage.TYPE_INT_RGB);
            Graphics2D graphics = piece.createGraphics();
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, outWidth, outHeight);
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.drawImage(source.getSubimage(0, top, source.getWidth(), height), 0, 0, outWidth, outHeight, null);
            graphics.dispose();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(piece, "jpg", out);
            pieces.add("data:image/jpeg;base64," + Base64.getEncoder().encodeToString(out.toByteArray()));
        }
        return pieces;
    }
}
