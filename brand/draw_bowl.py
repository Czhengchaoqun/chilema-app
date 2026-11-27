# 手绘风俯视面碗头像：有机抖动的轮廓 + 略微错位的描边 + 纸张颗粒
import math, random, sys
from PIL import Image, ImageDraw, ImageFilter, ImageChops

S = 2048
PALETTES = {
    "orange": dict(bg=(242, 107, 58), shadow=(214, 86, 44)),
    "cream":  dict(bg=(253, 240, 213), shadow=(240, 219, 180)),
    "green":  dict(bg=(46, 110, 92), shadow=(36, 90, 75)),
}
INK = (58, 40, 32)
BOWL = (255, 249, 238); BOWL_SHADE = (240, 228, 208); BLUE = (62, 108, 170)
BROTH = (244, 170, 66); BROTH_LIGHT = (250, 196, 104)
NOODLE = (255, 233, 170); NOODLE_LINE = (214, 160, 70)
EGG = (255, 252, 244); YOLK = (247, 150, 30); YOLK_LIGHT = (255, 196, 92)
GREEN = (104, 170, 84); GREEN_DARK = (58, 120, 62)
NORI = (44, 74, 62); PINK = (240, 120, 130); WOOD = (176, 112, 62); WOOD_LIGHT = (206, 146, 92)

def blob(cx, cy, rx, ry, wobble, rnd, n=220, rot=0.0):
    """带低频抖动的椭圆轮廓，模拟手画的不规则感"""
    ph = [rnd.uniform(0, 6.28) for _ in range(3)]
    pts = []
    for i in range(n):
        a = 2 * math.pi * i / n
        k = 1 + wobble * (0.5 * math.sin(2 * a + ph[0]) + 0.3 * math.sin(3 * a + ph[1]) + 0.2 * math.sin(5 * a + ph[2]))
        x, y = rx * k * math.cos(a), ry * k * math.sin(a)
        pts.append((cx + x * math.cos(rot) - y * math.sin(rot), cy + x * math.sin(rot) + y * math.cos(rot)))
    return pts

def stroke(d, pts, color, width, closed=True):
    p = pts + [pts[0]] if closed else pts
    d.line(p, fill=color, width=width, joint="curve")
    r = width / 2
    for x, y in (p[0], p[-1]):
        d.ellipse((x - r, y - r, x + r, y + r), fill=color)

def shape(d, pts, fill, rnd, ink_w=16, off=7):
    """先填色，再画一圈略微错位的墨线，做出套印没对齐的手作感"""
    d.polygon(pts, fill=fill)
    dx, dy = rnd.uniform(-off, off), rnd.uniform(-off, off)
    stroke(d, [(x + dx, y + dy) for x, y in pts], INK, ink_w)

def curve(points, steps=40):
    """Catmull-Rom 样条，把几个控制点连成顺滑曲线"""
    out = []
    P = [points[0]] + points + [points[-1]]
    for i in range(1, len(P) - 2):
        p0, p1, p2, p3 = P[i - 1], P[i], P[i + 1], P[i + 2]
        for s in range(steps):
            t = s / steps
            out.append(tuple(0.5 * ((2 * p1[k]) + (-p0[k] + p2[k]) * t + (2 * p0[k] - 5 * p1[k] + 4 * p2[k] - p3[k]) * t * t
                                    + (-p0[k] + 3 * p1[k] - 3 * p2[k] + p3[k]) * t ** 3) for k in (0, 1)))
    out.append(points[-1])
    return out

def draw(palette, seed=7):
    rnd = random.Random(seed)
    pal = PALETTES[palette]
    img = Image.new("RGB", (S, S), pal["bg"])
    d = ImageDraw.Draw(img)
    cx, cy = 1024, 1050

    # 碗的投影
    d.polygon(blob(cx + 50, cy + 70, 690, 690, 0.012, rnd), fill=pal["shadow"])
    # 碗沿
    shape(d, blob(cx, cy, 660, 660, 0.012, rnd), BOWL, rnd, ink_w=20)
    # 碗沿上的手绘蓝色短纹
    for i in range(26):
        a = 2 * math.pi * i / 26 + rnd.uniform(-0.03, 0.03)
        r1, r2 = 560 + rnd.uniform(-6, 6), 622 + rnd.uniform(-6, 6)
        stroke(d, [(cx + r1 * math.cos(a), cy + r1 * math.sin(a)), (cx + r2 * math.cos(a + 0.05), cy + r2 * math.sin(a + 0.05))], BLUE, 22, closed=False)
    # 汤
    broth = blob(cx, cy, 520, 520, 0.012, rnd)
    shape(d, broth, BROTH, rnd, ink_w=16)
    # 汤面的高光
    for r, a0, a1 in ((440, 200, 250), (400, 20, 55), (300, 100, 130)):
        arc = [(cx + r * math.cos(math.radians(a)), cy + r * math.sin(math.radians(a))) for a in range(a0, a1, 2)]
        stroke(d, arc, BROTH_LIGHT, 26, closed=False)

    # 面条：几股交叠的波浪线，先粗的深色再细的浅色，形成带边的条
    strands = [
        [(640, 1010), (760, 1180), (900, 1090), (1010, 1260), (1150, 1170), (1260, 1330)],
        [(620, 1130), (740, 1290), (880, 1200), (990, 1370), (1130, 1290), (1220, 1420)],
        [(680, 1260), (800, 1400), (930, 1320), (1040, 1460), (1140, 1400)],
        [(700, 900), (820, 1060), (960, 980), (1080, 1140), (1220, 1060), (1330, 1210)],
    ]
    for pts in strands:
        # 沿曲线密集盖圆点来画粗线，边缘比折线拼接更顺滑
        c = curve(pts, steps=120)
        for color, r in ((NOODLE_LINE, 37), (NOODLE, 26)):
            for x, y in c:
                d.ellipse((x - r, y - r, x + r, y + r), fill=color)

    # 海苔：斜插在左上
    nori = [(600, 620), (820, 540), (900, 800), (690, 880)]
    d.polygon(nori, fill=NORI)
    stroke(d, [(x + 5, y - 4) for x, y in nori], INK, 16)
    for t in (0.3, 0.55, 0.8):
        a = (600 + (690 - 600) * t + 30, 620 + (880 - 620) * t)
        b = (820 + (900 - 820) * t - 30, 540 + (800 - 540) * t)
        stroke(d, [a, b], (70, 104, 88), 10, closed=False)

    # 溏心蛋两半
    for ex, ey, rot in ((1230, 760, -0.5), (1010, 700, 0.35)):
        shape(d, blob(ex, ey, 150, 120, 0.03, rnd, rot=rot), EGG, rnd, ink_w=16)
        d.polygon(blob(ex + 6, ey + 4, 78, 66, 0.05, rnd, rot=rot), fill=YOLK)
        d.polygon(blob(ex - 18, ey - 16, 26, 18, 0.05, rnd, rot=rot), fill=YOLK_LIGHT)

    # 鱼板
    fx, fy = 1340, 1010
    shape(d, blob(fx, fy, 96, 96, 0.06, rnd), EGG, rnd, ink_w=14)
    spiral = [(fx + (8 + 9.5 * t) * math.cos(t * 1.5), fy + (8 + 9.5 * t) * math.sin(t * 1.5)) for t in [i * 0.2 for i in range(34)]]
    stroke(d, spiral, PINK, 18, closed=False)

    # 葱花
    for gx, gy in ((880, 900), (1130, 930), (780, 1090), (1240, 1240), (960, 1160), (1100, 1380), (860, 1420), (1180, 1080), (700, 1230)):
        gx += rnd.uniform(-14, 14); gy += rnd.uniform(-14, 14)
        ring = blob(gx, gy, 30, 26, 0.08, rnd, n=40, rot=rnd.uniform(0, 3))
        stroke(d, ring, GREEN_DARK, 22)
        stroke(d, ring, GREEN, 12)

    # 筷子：搭在右上碗沿
    for (x1, y1, x2, y2) in ((1330, 300, 1790, 1120), (1440, 250, 1870, 1050)):
        stroke(d, [(x1 + 26, y1 + 30), (x2 + 26, y2 + 30)], pal["shadow"], 46, closed=False)
        stroke(d, [(x1, y1), (x2, y2)], INK, 52, closed=False)
        stroke(d, [(x1, y1), (x2, y2)], WOOD, 34, closed=False)
        stroke(d, [(x1 - 3, y1 + 20), ((x1 + x2) / 2, (y1 + y2) / 2)], WOOD_LIGHT, 10, closed=False)

    # 纸张颗粒：叠一层很淡的噪点，避免大色块显得"电脑味"太重
    noise = Image.effect_noise((S, S), 22).convert("RGB")
    img = ImageChops.overlay(img, Image.blend(Image.new("RGB", (S, S), (128, 128, 128)), noise, 0.35))
    return img.resize((1024, 1024), Image.LANCZOS)

if __name__ == "__main__":
    for name in PALETTES:
        draw(name).save("bowl-%s.png" % name)
    # 圆形裁切对比图
    W, P = 420, 30
    sheet = Image.new("RGB", (P + 3 * (W + P), W + 2 * P), (247, 244, 240))
    for i, name in enumerate(PALETTES):
        im = Image.open("bowl-%s.png" % name).resize((W, W), Image.LANCZOS)
        mask = Image.new("L", (W, W), 0); ImageDraw.Draw(mask).ellipse((0, 0, W - 1, W - 1), fill=255)
        sheet.paste(im, (P + i * (W + P), P), mask)
    sheet.save("bowl-compare.png")
