#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
火花盒 SparkBox 应用图标生成器
- 依据 docs/design/icon-spark-box.svg 的几何数据，用 Pillow 超采样渲染 PNG
- 输出：mipmap-*/ic_launcher.png、ic_launcher_round.png（传统图标兜底）
- 输出：审查用预览图（各密度 / 圆形裁切 / 深色背景 / 安全区示意）

几何坐标系说明
--------------
母版画布 108×108（与 Android 自适应图标 foreground 一致），
启动器实际可见区域是中央 72×72 窗口（四周各留 18dp 给蒙版与视差）。
因此传统图标 = 裁出中央 72 窗口 → 铺满图标画布。
"""

import os
import math
from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
RES = os.path.join(ROOT, "app", "src", "main", "res")
PREVIEW = "/sdcard/Download/DSH-Go/sparkbox-icon-preview"

SS = 4  # 超采样倍数

# ---- 母版几何（108 坐标系）----
STAR_SEGS = [
    ((54.0, 27.0), (54.9, 37.4), (61.6, 44.1), (72.0, 45.0)),
    ((72.0, 45.0), (61.6, 45.9), (54.9, 52.6), (54.0, 63.0)),
    ((54.0, 63.0), (53.1, 52.6), (46.4, 45.9), (36.0, 45.0)),
    ((36.0, 45.0), (46.4, 44.1), (53.1, 37.4), (54.0, 27.0)),
]
RIM = (37.0, 74.5, 71.0, 79.5, 2.5)  # x0, y0, x1, y1, r

OFF = 18.0   # 可见窗口偏移
VIS = 72.0   # 可见窗口边长

# ---- 配色 ----
STOPS = [(0.00, (94, 92, 230)),    # #5E5CE6
         (0.55, (63, 107, 245)),   # #3F6BF5
         (1.00, (0, 122, 255))]    # #007AFF
WHITE = (255, 255, 255)


def lerp_stops(t):
    t = min(1.0, max(0.0, t))
    for i in range(len(STOPS) - 1):
        t0, c0 = STOPS[i]
        t1, c1 = STOPS[i + 1]
        if t0 <= t <= t1:
            k = 0.0 if t1 == t0 else (t - t0) / (t1 - t0)
            return tuple(int(round(c0[j] + (c1[j] - c0[j]) * k)) for j in range(3))
    return STOPS[-1][1]


def gradient_rgba(size):
    """对角线渐变，低分辨率生成后放大，避免逐像素遍历大图。"""
    low = 192
    img = Image.new("RGB", (low, low))
    px = img.load()
    for y in range(low):
        for x in range(low):
            px[x, y] = lerp_stops((x + y) / (2.0 * (low - 1)))
    return img.resize((size, size), Image.BICUBIC).convert("RGBA")


def glow_layer(size):
    """左上柔光：白色径向 alpha。"""
    low = 192
    img = Image.new("L", (low, low), 0)
    px = img.load()
    cx, cy, r = 8.0 / VIS, 0.0 / VIS, 78.0 / VIS
    for y in range(low):
        ny = y / (low - 1)
        for x in range(low):
            nx = x / (low - 1)
            d = math.hypot(nx - cx, ny - cy)
            a = 0.0 if d >= r else 0.20 * (1.0 - d / r) ** 1.6
            px[x, y] = int(round(a * 255))
    mask = img.resize((size, size), Image.BICUBIC)
    white = Image.new("RGBA", (size, size), WHITE + (255,))
    white.putalpha(mask)
    return white


def bezier_points(p0, p1, p2, p3, steps=28):
    pts = []
    for i in range(steps + 1):
        t = i / steps
        u = 1 - t
        x = u**3 * p0[0] + 3 * u**2 * t * p1[0] + 3 * u * t**2 * p2[0] + t**3 * p3[0]
        y = u**3 * p0[1] + 3 * u**2 * t * p1[1] + 3 * u * t**2 * p2[1] + t**3 * p3[1]
        pts.append((x, y))
    return pts


def star_points(size, content_scale=1.0):
    pts = []
    for seg in STAR_SEGS:
        pts.extend(bezier_points(*seg)[:-1])
    return [map_pt(p, size, content_scale) for p in pts]


def map_pt(p, size, content_scale=1.0):
    x = (p[0] - OFF) / VIS * size
    y = (p[1] - OFF) / VIS * size
    if content_scale != 1.0:
        c = size / 2.0
        x = c + (x - c) * content_scale
        y = c + (y - c) * content_scale
    return (x, y)


def rim_box(size, content_scale=1.0):
    x0, y0, x1, y1, r = RIM
    p0 = map_pt((x0, y0), size, content_scale)
    p1 = map_pt((x1, y1), size, content_scale)
    rr = r / VIS * size * content_scale
    return (p0[0], p0[1], p1[0], p1[1], rr)


def render_icon(size, shape="square"):
    """shape: square（圆角方形）| round（圆形）。返回 RGBA 图。"""
    W = size * SS
    bg = gradient_rgba(W)
    bg = Image.alpha_composite(bg, glow_layer(W))

    # 前景（白色元素）先单独画，再整体与背景合成
    fg = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    d = ImageDraw.Draw(fg)
    cs = 0.80 if shape == "round" else 1.0
    d.polygon(star_points(W, cs), fill=WHITE + (255,))
    rx0, ry0, rx1, ry1, rr = rim_box(W, cs)
    d.rounded_rectangle([rx0, ry0, rx1, ry1], radius=rr, fill=WHITE + (255,))

    icon = Image.alpha_composite(bg, fg)

    # 形状蒙版
    mask = Image.new("L", (W, W), 0)
    md = ImageDraw.Draw(mask)
    if shape == "round":
        md.ellipse([0, 0, W - 1, W - 1], fill=255)
    else:
        md.rounded_rectangle([0, 0, W - 1, W - 1], radius=round(0.225 * W), fill=255)
    icon.putalpha(mask)

    return icon.resize((size, size), Image.LANCZOS)


def render_adaptive_window(size=432, mask="circle"):
    """模拟启动器：渲染 108 图层，再套 72/108 的圆形或方圆形蒙版。"""
    W = size
    layer = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    bg = gradient_rgba(W)
    layer = Image.alpha_composite(layer, bg)
    layer = Image.alpha_composite(layer, glow_layer(W))

    fg = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    d = ImageDraw.Draw(fg)
    d.polygon(star_points(W, 1.0), fill=WHITE + (255,))
    rx0, ry0, rx1, ry1, rr = rim_box(W, 1.0)
    d.rounded_rectangle([rx0, ry0, rx1, ry1], radius=rr, fill=WHITE + (255,))
    layer = Image.alpha_composite(layer, fg)

    # 72dp 可见区域 → 正方形输出（裁掉四周 18dp）
    inset = int(round(W * 18.0 / 108.0))
    win = layer.crop((inset, inset, W - inset, W - inset))
    m = Image.new("L", win.size, 0)
    md = ImageDraw.Draw(m)
    if mask == "circle":
        md.ellipse([0, 0, win.size[0] - 1, win.size[1] - 1], fill=255)
    elif mask == "squircle":
        md.rounded_rectangle([0, 0, win.size[0] - 1, win.size[1] - 1],
                             radius=round(0.225 * win.size[0]), fill=255)
    else:
        md.rectangle([0, 0, win.size[0] - 1, win.size[1] - 1], fill=255)
    win.putalpha(m)
    return win


def safe_area_diagram(size=432):
    """108 图层 + 66dp 安全圆 + 72dp 蒙版圆，审查构图是否越界。"""
    W = size
    layer = Image.new("RGBA", (W, W), (255, 255, 255, 255))
    bg = gradient_rgba(W)
    layer = Image.alpha_composite(layer, bg)
    layer = Image.alpha_composite(layer, glow_layer(W))
    fg = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    d = ImageDraw.Draw(fg)
    d.polygon(star_points(W, 1.0), fill=WHITE + (255,))
    rx0, ry0, rx1, ry1, rr = rim_box(W, 1.0)
    d.rounded_rectangle([rx0, ry0, rx1, ry1], radius=rr, fill=WHITE + (255,))
    layer = Image.alpha_composite(layer, fg)

    ov = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    od = ImageDraw.Draw(ov)
    c = W / 2.0
    for r_dp, color, dash in ((33.0, (255, 214, 10, 235), 12), (36.0, (255, 59, 48, 235), 18)):
        r = r_dp / 108.0 * W
        # 虚线圆
        steps = int(2 * math.pi * r / dash)
        for i in range(steps):
            a0 = i * 2 * math.pi / steps
            a1 = a0 + (2 * math.pi / steps) * 0.55
            od.arc([c - r, c - r, c + r, c + r], math.degrees(a0), math.degrees(a1),
                   fill=color, width=max(2, W // 216))
    layer = Image.alpha_composite(layer, ov)
    return layer


def font(px):
    for p in ("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
              "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"):
        if os.path.exists(p):
            return ImageFont.truetype(p, px)
    return ImageFont.load_default()


def on_bg(icon, canvas, bg):
    img = Image.new("RGBA", (canvas, canvas), bg + (255,))
    img.alpha_composite(icon, ((canvas - icon.width) // 2, (canvas - icon.height) // 2))
    return img


def main():
    os.makedirs(PREVIEW, exist_ok=True)
    densities = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
    made = []

    for dpi, px in densities.items():
        d = os.path.join(RES, "mipmap-" + dpi)
        os.makedirs(d, exist_ok=True)
        sq = render_icon(px, "square")
        rd = render_icon(px, "round")
        sq.save(os.path.join(d, "ic_launcher.png"), "PNG", optimize=True)
        rd.save(os.path.join(d, "ic_launcher_round.png"), "PNG", optimize=True)
        sq.save(os.path.join(PREVIEW, "icon-%d-%s.png" % (px, dpi)), "PNG")
        rd.save(os.path.join(PREVIEW, "icon-round-%d-%s.png" % (px, dpi)), "PNG")
        made.append((dpi, px))

    big_sq = render_icon(512, "square")
    big_rd = render_icon(512, "round")

    # 深色 / 浅色背景
    on_bg(big_sq, 640, (18, 18, 20)).save(os.path.join(PREVIEW, "icon-512-on-dark.png"))
    on_bg(big_rd, 640, (18, 18, 20)).save(os.path.join(PREVIEW, "icon-round-512-on-dark.png"))
    on_bg(big_sq, 640, (242, 242, 247)).save(os.path.join(PREVIEW, "icon-512-on-light.png"))

    # 启动器蒙版模拟（108 图层 → 72 窗口 → 圆/方圆形）
    circle = render_adaptive_window(648, "circle")
    squircle = render_adaptive_window(648, "squircle")
    circle.save(os.path.join(PREVIEW, "mask-circle-432.png"))
    squircle.save(os.path.join(PREVIEW, "mask-squircle-432.png"))
    on_bg(circle, 640, (18, 18, 20)).save(os.path.join(PREVIEW, "mask-circle-432-on-dark.png"))

    safe = safe_area_diagram(432)
    safe.save(os.path.join(PREVIEW, "safe-area-432.png"))

    # 主题图标（单色层）示意
    mono = Image.new("RGBA", (432, 432), (232, 222, 248, 255))
    md = ImageDraw.Draw(mono)
    md.polygon(star_points(432, 0.86), fill=(29, 25, 43, 255))
    rx0, ry0, rx1, ry1, rr = rim_box(432, 0.86)
    md.rounded_rectangle([rx0, ry0, rx1, ry1], radius=rr, fill=(29, 25, 43, 255))
    mono.save(os.path.join(PREVIEW, "monochrome-themed-432.png"))

    # 小尺寸可读性：48px 原尺寸放大 8 倍（最近邻，看像素表现）
    small = render_icon(48, "square").resize((384, 384), Image.NEAREST)
    small.save(os.path.join(PREVIEW, "legibility-48px-x8.png"))

    # 汇总审查图
    sheet_w, pad = 1180, 40
    f_title, f_lbl, f_small = font(38), font(22), font(18)
    rows = [
        ("Adaptive icon — launcher mask (72dp window)", [circle, squircle]),
        ("Dark background", [on_bg(big_sq, 200, (18, 18, 20)), on_bg(big_rd, 200, (18, 18, 20))]),
        ("Legacy densities", [render_icon(p, "square").resize((p * 2, p * 2), Image.LANCZOS)
                              for _, p in densities.items()]),
    ]
    heights = [470, 250, 460]
    sheet_h = pad + 60 + sum(heights) + pad
    sheet = Image.new("RGBA", (sheet_w, sheet_h), (250, 250, 252, 255))
    sd = ImageDraw.Draw(sheet)
    sd.text((pad, 18), "SparkBox icon review", font=f_title, fill=(20, 20, 30))

    y = pad + 60
    for (label, imgs), h in zip(rows, heights):
        sd.text((pad, y), label, font=f_lbl, fill=(90, 90, 110))
        x = pad
        yy = y + 34
        for im in imgs:
            if im.mode != "RGBA":
                im = im.convert("RGBA")
            sheet.alpha_composite(im, (x, yy))
            x += im.width + 26
        y += h
    sheet.convert("RGB").save(os.path.join(PREVIEW, "preview-sheet.png"), "PNG")

    print("generated res PNGs:", ", ".join("%s=%dpx" % m for m in made))
    for f in sorted(os.listdir(PREVIEW)):
        p = os.path.join(PREVIEW, f)
        with Image.open(p) as im:
            print("preview %-34s %s %s" % (f, im.size, im.mode))


if __name__ == "__main__":
    main()
