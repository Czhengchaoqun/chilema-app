package com.zheng.recipe.service;

import org.springframework.stereotype.Component;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * @className ScreenshotPhotoFinder
 * @description 在菜谱截图里找出照片（成品图、步骤图）的位置，并在照片上标出编号，供看图模型说明哪张照片属于哪一步
 * @author zhengchaoqun
 * @date 2026/12/02 11:01
 */
@Component
public class ScreenshotPhotoFinder {

    /** 分析时把截图缩到这么宽：只是找位置，不需要原图那么清楚，缩小后快很多 */
    private static final int ANALYZE_WIDTH = 270;

    /** 一个点的颜色和底色差多少以上，才算"不是底色" */
    private static final int COLOR_DIFF = 28;

    /** 一行里不是底色的点占多少以上，这一行才算在照片里。文字行达不到这个比例 */
    private static final double ROW_FILL = 0.55;

    /** 照片中间允许夹着多高的底色缝隙（相对截图宽度）。拼图类的照片各小图之间有细缝，不能因此被拆开 */
    private static final double MAX_GAP = 0.02;

    /** 照片至少多高、多宽（相对截图宽度）。头像、小缩略图达不到 */
    private static final double MIN_HEIGHT = 0.22;
    private static final double MIN_WIDTH = 0.5;

    /** 区域里和它自己的主色不一样的点占多少以上才算照片。纯色的卡片、色块达不到 */
    private static final double MIN_VARIETY = 0.4;

    /** 编号标记的高度（相对截图宽度） */
    private static final double MARK_HEIGHT = 0.11;

    /** 七段数码管的笔画：每个数字由哪几段组成，顺序是 上、右上、右下、下、左下、左上、中 */
    private static final boolean[][] DIGITS = {
            {true, true, true, true, true, true, false}, {false, true, true, false, false, false, false},
            {true, true, false, true, true, false, true}, {true, true, true, true, false, false, true},
            {false, true, true, false, false, true, true}, {true, false, true, true, false, true, true},
            {true, false, true, true, true, true, true}, {true, true, true, false, false, false, false},
            {true, true, true, true, true, true, true}, {true, true, true, true, false, true, true}};

    /**
     * 找出截图里的照片，按从上到下的顺序返回它们在原图上的位置
     */
    public List<Rectangle> find(BufferedImage image) {
        // 1. 缩小成分析用的小图，并找出底色（出现最多的颜色）
        int width = Math.min(ANALYZE_WIDTH, image.getWidth());
        double scale = (double) image.getWidth() / width;
        int height = Math.max(1, (int) (image.getHeight() / scale));
        int[][] pixels = new int[height][width];
        Map<Integer, Integer> colorCount = new HashMap<>();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int rgb = image.getRGB(Math.min(image.getWidth() - 1, (int) (x * scale)), Math.min(image.getHeight() - 1, (int) (y * scale)));
                pixels[y][x] = rgb;
                colorCount.merge(rough(rgb), 1, Integer::sum);
            }
        }
        int background = mainColor(colorCount);

        // 2. 逐行判断是不是在照片里
        boolean[] photoRow = new boolean[height];
        for (int y = 0; y < height; y++) {
            int filled = 0;
            for (int x = 0; x < width; x++) {
                if (rough(pixels[y][x]) != background && differs(pixels[y][x], background)) {
                    filled++;
                }
            }
            photoRow[y] = filled >= width * ROW_FILL;
        }

        // 3. 把连续的照片行合成一块，中间的细缝忽略
        List<Rectangle> photos = new ArrayList<>();
        int maxGap = (int) Math.ceil(width * MAX_GAP);
        int start = -1;
        int last = -1;
        for (int y = 0; y <= height; y++) {
            boolean in = y < height && photoRow[y];
            if (in) {
                if (start < 0) {
                    start = y;
                }
                last = y;
            } else if (start >= 0 && (y == height || y - last > maxGap)) {
                // 4. 一块结束：量出左右边界，太小的、几乎是纯色的不要
                Rectangle found = bounds(pixels, background, start, last, width);
                if (found != null) {
                    photos.add(new Rectangle((int) (found.x * scale), (int) (found.y * scale),
                            Math.min(image.getWidth() - (int) (found.x * scale), (int) (found.width * scale)),
                            Math.min(image.getHeight() - (int) (found.y * scale), (int) (found.height * scale))));
                }
                start = -1;
            }
        }
        return photos;
    }

    /**
     * 一张照片所在的那一步从哪一行开始。常见的排版是"步骤标题、照片、文字"，所以从照片往上找：
     * 越过照片上方的空白，再越过紧挨着的那一行标题，停在标题上面的空白里
     *
     * @return 这一步开始的纵坐标（原图上的像素行）。照片上方不是这种排版时，返回照片上边缘稍靠上的位置
     */
    public int sectionTop(BufferedImage image, Rectangle photo) {
        int width = image.getWidth();
        int gapLimit = (int) (width * 0.1);
        int titleLimit = (int) (width * 0.14);
        int stepX = Math.max(1, width / ANALYZE_WIDTH);
        // 1. 取照片上方一小片区域的底色
        Map<Integer, Integer> colorCount = new HashMap<>();
        int from = Math.max(0, photo.y - gapLimit - titleLimit - gapLimit);
        for (int y = from; y < photo.y; y += stepX) {
            for (int x = 0; x < width; x += stepX) {
                colorCount.merge(rough(image.getRGB(x, y)), 1, Integer::sum);
            }
        }
        if (colorCount.isEmpty()) {
            return 0;
        }
        int background = mainColor(colorCount);
        // 2. 从照片上边缘往上走：空白 -> 标题 -> 空白
        int y = photo.y - 1;
        int gapEnd = y;
        while (y >= from && photo.y - y <= gapLimit && blankRow(image, y, background, stepX)) {
            y--;
        }
        int titleBottom = y;
        while (y >= from && titleBottom - y <= titleLimit && !blankRow(image, y, background, stepX)) {
            y--;
        }
        // 3. 没找到"空白 + 一行标题 + 空白"的结构（上面紧挨着大段文字或别的照片），就从照片上方的空白处开始
        if (titleBottom == gapEnd || y < from || !blankRow(image, y, background, stepX)) {
            return Math.max(0, (titleBottom + gapEnd) / 2);
        }
        int blankBottom = y;
        while (y >= from && blankBottom - y <= gapLimit && blankRow(image, y, background, stepX)) {
            y--;
        }
        return Math.max(0, (y + blankBottom) / 2);
    }

    /** 这一行是不是空白：几乎全是底色 */
    private boolean blankRow(BufferedImage image, int y, int background, int stepX) {
        int filled = 0;
        int total = 0;
        for (int x = 0; x < image.getWidth(); x += stepX) {
            int rgb = image.getRGB(x, y);
            if (rough(rgb) != background && differs(rgb, background)) {
                filled++;
            }
            total++;
        }
        return filled <= total * 0.01;
    }

    /**
     * 在照片的左上角画一个红底白字的编号。数字用笔画拼出来，不依赖服务器上装了什么字体
     */
    public void mark(BufferedImage image, Rectangle photo, int number) {
        String text = String.valueOf(number);
        int markHeight = (int) Math.max(20, image.getWidth() * MARK_HEIGHT);
        int pad = markHeight / 6;
        int digitHeight = markHeight - pad * 2;
        int digitWidth = digitHeight / 2;
        int stroke = Math.max(2, digitHeight / 7);
        int markWidth = pad * 2 + text.length() * digitWidth + (text.length() - 1) * pad;
        int left = photo.x + pad;
        int top = photo.y + pad;
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(Color.WHITE);
        graphics.fillRect(left - stroke, top - stroke, markWidth + stroke * 2, markHeight + stroke * 2);
        graphics.setColor(new Color(225, 30, 30));
        graphics.fillRect(left, top, markWidth, markHeight);
        graphics.setColor(Color.WHITE);
        for (int i = 0; i < text.length(); i++) {
            boolean[] on = DIGITS[text.charAt(i) - '0'];
            int x = left + pad + i * (digitWidth + pad);
            int y = top + pad;
            int half = digitHeight / 2;
            if (on[0]) graphics.fillRect(x, y, digitWidth, stroke);
            if (on[1]) graphics.fillRect(x + digitWidth - stroke, y, stroke, half);
            if (on[2]) graphics.fillRect(x + digitWidth - stroke, y + half, stroke, digitHeight - half);
            if (on[3]) graphics.fillRect(x, y + digitHeight - stroke, digitWidth, stroke);
            if (on[4]) graphics.fillRect(x, y + half, stroke, digitHeight - half);
            if (on[5]) graphics.fillRect(x, y, stroke, half);
            if (on[6]) graphics.fillRect(x, y + half - stroke / 2, digitWidth, stroke);
        }
        graphics.dispose();
    }

    /** 量出一块照片行的左右边界；不够大或几乎是纯色时返回 null */
    private Rectangle bounds(int[][] pixels, int background, int top, int bottom, int width) {
        int rows = bottom - top + 1;
        if (rows < width * MIN_HEIGHT) {
            return null;
        }
        // 1. 一列里不是底色的点过半，这一列才算在照片里
        int left = -1;
        int right = -1;
        for (int x = 0; x < width; x++) {
            int filled = 0;
            for (int y = top; y <= bottom; y++) {
                if (rough(pixels[y][x]) != background && differs(pixels[y][x], background)) {
                    filled++;
                }
            }
            if (filled >= rows * 0.5) {
                if (left < 0) {
                    left = x;
                }
                right = x;
            }
        }
        if (left < 0 || right - left + 1 < width * MIN_WIDTH) {
            return null;
        }
        // 2. 照片的颜色很杂；一整块差不多同一个颜色的是卡片或色块，不是照片
        Map<Integer, Integer> colorCount = new HashMap<>();
        for (int y = top; y <= bottom; y++) {
            for (int x = left; x <= right; x++) {
                colorCount.merge(rough(pixels[y][x]), 1, Integer::sum);
            }
        }
        int area = rows * (right - left + 1);
        if (area - colorCount.get(mainColor(colorCount)) < area * MIN_VARIETY) {
            return null;
        }
        return new Rectangle(left, top, right - left + 1, rows);
    }

    /** 把颜色归并成粗一些的档位（每个通道 16 档），相近的颜色算同一种 */
    private int rough(int rgb) {
        return rgb & 0xF0F0F0;
    }

    private int mainColor(Map<Integer, Integer> colorCount) {
        int best = 0;
        int bestCount = -1;
        for (Map.Entry<Integer, Integer> entry : colorCount.entrySet()) {
            if (entry.getValue() > bestCount) {
                best = entry.getKey();
                bestCount = entry.getValue();
            }
        }
        return best;
    }

    private boolean differs(int rgb, int background) {
        return Math.abs(((rgb >> 16) & 0xFF) - ((background >> 16) & 0xFF)) > COLOR_DIFF
                || Math.abs(((rgb >> 8) & 0xFF) - ((background >> 8) & 0xFF)) > COLOR_DIFF
                || Math.abs((rgb & 0xFF) - (background & 0xFF)) > COLOR_DIFF;
    }
}
