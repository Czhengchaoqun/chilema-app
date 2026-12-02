package com.zheng.recipe.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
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
@RequiredArgsConstructor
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

    /** 一次最多从截图里取出多少张照片 */
    private static final int MAX_PHOTOS = 20;

    private final ScreenshotPhotoFinder photoFinder;

    /**
     * @param images    每张是一个 data:image/...;base64,... 形式的字符串
     * @param maxPieces 所有图加起来最多多少段
     * @param photos    输出：截图里找到的照片，按编号顺序（第 1 张在下标 0）。找到的照片会在交给模型的图上标出编号
     * @return 交给模型的图片：长截图换成切开的几段，其余的原样或标上编号后返回，顺序不变
     */
    public List<String> slice(List<String> images, int maxPieces, List<BufferedImage> photos) {
        // 1. 读出每张图的宽高，算出各切几段。读不出宽高的（比如 webp）或太大的算 1 段，原样返回
        List<byte[]> contents = new ArrayList<>();
        int[] counts = new int[images.size()];
        boolean[] readable = new boolean[images.size()];
        int total = 0;
        for (int i = 0; i < images.size(); i++) {
            byte[] content = Base64.getDecoder().decode(images.get(i).substring(images.get(i).indexOf(',') + 1));
            contents.add(content);
            int[] size = readSize(content);
            counts[i] = 1;
            readable[i] = size != null && (long) size[0] * size[1] <= MAX_PIXELS;
            if (readable[i] && (double) size[1] / size[0] > LONG_RATIO) {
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

        // 3. 逐张处理。处理不了时（图片损坏等）原样返回，交给模型尽力识别
        List<String> result = new ArrayList<>();
        for (int i = 0; i < images.size(); i++) {
            if (!readable[i]) {
                result.add(images.get(i));
                continue;
            }
            try {
                BufferedImage source = ImageIO.read(new ByteArrayInputStream(contents.get(i)));
                if (source == null) {
                    throw new IOException("图片解码失败");
                }
                // 3.1 找出截图里的照片：先把照片本身留一份，再在图上标编号（标了编号的图只给模型看）
                List<Rectangle> found = photoFinder.find(source);
                int kept = 0;
                for (Rectangle photo : found) {
                    if (photos.size() >= MAX_PHOTOS) {
                        break;
                    }
                    BufferedImage copy = new BufferedImage(photo.width, photo.height, BufferedImage.TYPE_INT_RGB);
                    Graphics2D graphics = copy.createGraphics();
                    graphics.setColor(Color.WHITE);
                    graphics.fillRect(0, 0, photo.width, photo.height);
                    graphics.drawImage(source.getSubimage(photo.x, photo.y, photo.width, photo.height), 0, 0, null);
                    graphics.dispose();
                    photos.add(copy);
                    kept++;
                }
                List<Integer> sectionTops = new ArrayList<>();
                for (int k = 0; k < kept; k++) {
                    sectionTops.add(photoFinder.sectionTop(source, found.get(k)));
                    photoFinder.mark(source, found.get(k), photos.size() - kept + k + 1);
                }
                // 3.2 不用切、也没标编号的原样返回；否则切段（只有 1 段时相当于重新存一遍）。
                //     这张图最多切几段：总数里扣掉已经切出来的，再给后面每张图至少留一段
                if (counts[i] <= 1 && kept == 0) {
                    result.add(images.get(i));
                } else {
                    int limit = Math.max(1, maxPieces - result.size() - (images.size() - 1 - i));
                    result.addAll(cut(source, ranges(source, sectionTops, counts[i], limit)));
                }
            } catch (IOException | RuntimeException e) {
                log.warn("处理截图失败，原样识别", e);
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

    /**
     * 算出一张图切成哪几段，每一段是 {上边, 下边}。
     * 找到了照片时按步骤切：每一段从一张照片所在那一步的开头，到下一张照片所在那一步的开头，
     * 这样一步的标题、照片和文字都在同一段里，模型不会把文字配给别的步骤。没找到照片、或这样切段数超了，就按固定高度切
     *
     * @param sectionTops 每张照片所在那一步的开头，从上到下
     * @param count       按固定高度切时切几段
     * @param limit       这张图最多切几段
     */
    private List<int[]> ranges(BufferedImage source, List<Integer> sectionTops, int count, int limit) {
        int width = source.getWidth();
        int height = source.getHeight();
        List<int[]> ranges = new ArrayList<>();
        // 1. 按步骤切。太靠近上一个分界的不单独成段；一段太高（比如最后一步后面跟着长长的评论区）再按高度细分
        if (!sectionTops.isEmpty()) {
            List<Integer> cuts = new ArrayList<>();
            cuts.add(0);
            for (int top : sectionTops) {
                if (top - cuts.get(cuts.size() - 1) > width * 0.1) {
                    cuts.add(top);
                }
            }
            cuts.add(height);
            for (int i = 0; i + 1 < cuts.size(); i++) {
                int top = cuts.get(i);
                int bottom = cuts.get(i + 1);
                double ratio = (double) (bottom - top) / width;
                int parts = ratio > LONG_RATIO ? (int) Math.ceil(ratio / PIECE_RATIO) : 1;
                double step = (double) (bottom - top) / parts;
                for (int k = 0; k < parts; k++) {
                    // 步骤之间的分界不留重叠，同一步内部细分时才留，避免上一步的文字出现在下一段里
                    int extra = (int) (step * OVERLAP);
                    ranges.add(new int[]{(int) (top + k * step) - (k > 0 ? extra : 0), (int) (top + (k + 1) * step) + (k < parts - 1 ? extra : 0)});
                }
            }
            if (ranges.size() <= limit) {
                return ranges;
            }
            ranges.clear();
        }
        // 2. 按固定高度切
        int parts = Math.max(1, Math.min(count, limit));
        double step = (double) height / parts;
        int extra = (int) (step * OVERLAP);
        for (int k = 0; k < parts; k++) {
            ranges.add(new int[]{Math.max(0, (int) (k * step) - extra), Math.min(height, (int) ((k + 1) * step) + extra)});
        }
        return ranges;
    }

    /** 按给定的上下边把一张图切开，每一段存成 JPEG */
    private List<String> cut(BufferedImage source, List<int[]> ranges) throws IOException {
        double scale = Math.min(1.0, (double) MAX_WIDTH / source.getWidth());
        List<String> pieces = new ArrayList<>();
        for (int[] range : ranges) {
            int top = range[0];
            int height = range[1] - top;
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
