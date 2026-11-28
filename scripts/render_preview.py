#!/usr/bin/env python3
"""离线渲染 DemuGlass 算法预览图。

逐像素复现 glass/.../DemuGlassSurface.kt 里的 AGSL：

    sd        = length(max(d,0)) + min(max(d.x,d.y),0) - radius
    alpha     = clamp(0.5 - sd)
    x         = clamp(-sd / edge)
    profile   = sqrt(1 - (1-x)^2)
    uv        = screenCoord + normal * ((1-profile) * depth)
    rimMask   = smoothstep(0.70, 1.0, 1-x)
    col       = mix(col + col*rim*lit*rimMask, tint, tintAlpha) * (1 - darken*y/h)
    out       = col*alpha + bg*(1-alpha)        # 预乘 alpha

渲染按 2 倍超采样，最后降采样得到抗锯齿边缘。这不是真机截图，只是同一套数学的离线预览。
"""

import os

import numpy as np
from PIL import Image, ImageDraw, ImageFont
from scipy.ndimage import map_coordinates

SS = 2  # 超采样倍数
PT = 2.5  # 1dp 对应的逻辑像素（渲染时再乘 SS）

LIGHT = np.array([-0.4, 0.6, 0.8], dtype=np.float32)
LIGHT = LIGHT / np.linalg.norm(LIGHT)


def normalize(v):
    n = np.linalg.norm(v, axis=-1, keepdims=True)
    return np.divide(v, np.maximum(n, 1e-6))


def smoothstep(a, b, x):
    t = np.clip((x - a) / (b - a), 0.0, 1.0)
    return t * t * (3.0 - 2.0 * t)


TILES = [
    (0.00, 0.00, 0.34, 0.30, (0xE4, 0x57, 0x4B)),
    (0.34, 0.00, 0.66, 0.30, (0x3F, 0xBF, 0xA8)),
    (0.66, 0.00, 1.00, 0.30, (0x5C, 0x7C, 0xFA)),
    (0.00, 0.30, 0.34, 0.64, (0xF0, 0xC1, 0x4B)),
    (0.34, 0.30, 0.66, 0.64, (0xB5, 0x6C, 0xF0)),
    (0.66, 0.30, 1.00, 0.64, (0x2E, 0xE8, 0xC8)),
    (0.00, 0.64, 0.34, 1.00, (0xFF, 0x8A, 0x3D)),
    (0.34, 0.64, 0.66, 1.00, (0x7B, 0xE8, 0xD0)),
    (0.66, 0.64, 1.00, 1.00, (0xD9, 0x4A, 0xC8)),
]


def demo_background(w, h):
    """斜向深色渐变 + 高对比色块 + 彩色光斑（相当于“一张有细节的壁纸”）。"""
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    t = (xx / w + yy / h) * 0.5
    c0 = np.array([0x08, 0x0D, 0x1A], dtype=np.float32) / 255.0
    c1 = np.array([0x2B, 0x1B, 0x46], dtype=np.float32) / 255.0
    c2 = np.array([0x0E, 0x2C, 0x33], dtype=np.float32) / 255.0
    a = np.clip(t / 0.5, 0, 1)[..., None]
    b = np.clip((t - 0.5) / 0.5, 0, 1)[..., None]
    base = (c0 * (1 - a) + c1 * a) * (1 - b) + c2 * b

    img = Image.fromarray((np.clip(base, 0, 1) * 255).astype(np.uint8), "RGB").convert("RGBA")
    draw = ImageDraw.Draw(img, "RGBA")
    for x0f, y0f, x1f, y1f, rgb in TILES:
        box = [x0f * w + 6, y0f * h + 6, x1f * w - 6, y1f * h - 6]
        draw.rounded_rectangle(
            box,
            radius=int(min(w, h) * 0.045),
            fill=(rgb[0], rgb[1], rgb[2], 130),
            outline=(255, 255, 255, 40),
            width=2,
        )

    bg = np.asarray(img, dtype=np.float32)[..., :3] / 255.0

    dots = [(0.16, 0.18, (0xE4, 0x57, 0x4B)), (0.76, 0.30, (0x3F, 0xBF, 0xA8)),
            (0.28, 0.58, (0xF0, 0xC1, 0x4B)), (0.82, 0.72, (0x5C, 0x7C, 0xFA))]
    r = min(w, h) * 0.16
    for fx, fy, rgb in dots:
        cx, cy = w * fx, h * fy
        dist = np.sqrt((xx - cx) ** 2 + (yy - cy) ** 2)
        k = np.clip(1.0 - dist / r, 0.0, 1.0)[..., None] ** 2 * 0.5
        bg = bg * (1 - k) + (np.array(rgb, dtype=np.float32) / 255.0) * k

    return np.clip(bg, 0, 1)


def sample_bilinear(img, xs, ys):
    h, w, _ = img.shape
    xs = np.clip(xs, 0, w - 1)
    ys = np.clip(ys, 0, h - 1)
    out = np.empty(xs.shape + (3,), dtype=np.float32)
    for ch in range(3):
        out[..., ch] = map_coordinates(img[..., ch], [ys, xs], order=1, mode="nearest")
    return out


def draw_glass(canvas, x0, y0, w, h, radius, edge, depth,
               tint=(1.0, 1.0, 1.0), tint_alpha=0.10, darken=0.14, rim=1.2):
    """把一块玻璃合成到 canvas 上（就地修改）。坐标单位是渲染像素。"""
    hgt, wid, _ = canvas.shape
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    c = np.stack([xx, yy], axis=-1)

    half = np.array([w * 0.5, h * 0.5], dtype=np.float32)
    q = c - half
    d = np.abs(q) - (half - radius)
    sdf = (np.sqrt(np.sum(np.maximum(d, 0.0) ** 2, axis=-1))
           + np.minimum(np.maximum(d[..., 0], d[..., 1]), 0.0) - radius)
    alpha = np.clip(0.5 - sdf, 0.0, 1.0)

    x = np.clip(-sdf / max(edge, 1.0), 0.0, 1.0)
    profile = np.sqrt(np.clip(1.0 - (1.0 - x) ** 2, 0.0, 1.0))

    # edgeNormal
    dx, dy = d[..., 0], d[..., 1]
    corner = (dx > 0) & (dy > 0)
    norm_q = normalize(q)
    nx = np.where(corner, norm_q[..., 0],
                  np.where(dy > 0, 0.0, np.where(dx > 0, np.sign(q[..., 0]), 0.0)))
    ny = np.where(corner, norm_q[..., 1],
                  np.where(dy > 0, np.sign(q[..., 1]), 0.0))

    push = ((1.0 - profile) * depth)
    gx = x0 + xx + nx * push
    gy = y0 + yy + ny * push
    col = sample_bilinear(canvas, gx, gy)

    rim_mask = smoothstep(0.70, 1.0, 1.0 - x)
    n3 = normalize(np.stack([nx, ny, np.ones_like(nx)], axis=-1))
    lit = np.maximum(np.sum(n3 * LIGHT, axis=-1), 0.0)
    col = col + col * (rim * lit * rim_mask)[..., None]

    col = col * (1 - tint_alpha) + np.array(tint, dtype=np.float32) * tint_alpha

    v = (yy / max(h, 1.0))[..., None]
    col = col * (1.0 - darken * v)
    col = np.clip(col, 0.0, 1.0)

    # 预乘 alpha 合成
    bg = canvas[y0:y0 + h, x0:x0 + w]
    a3 = alpha[..., None]
    canvas[y0:y0 + h, x0:x0 + w] = col * a3 + bg * (1 - a3)


def rounded_panel(img, xy, size, radius, color, outline=None):
    draw = ImageDraw.Draw(img, "RGBA")
    box = [xy[0], xy[1], xy[0] + size[0], xy[1] + size[1]]
    draw.rounded_rectangle(box, radius=radius, fill=color, outline=outline, width=2)


FONT_CANDIDATES = [
    "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc",
    "/usr/share/fonts/opentype/noto/NotoSansCJK-Medium.ttc",
    "/usr/share/fonts/truetype/noto/NotoSansCJK-Regular.ttc",
]


def caption(img, text):
    draw = ImageDraw.Draw(img, "RGBA")
    w, h = img.size
    draw.rectangle([0, h - 46, w, h], fill=(6, 8, 16, 150))
    draw.text((w / 2, h - 23), text, font=font(20), fill=(255, 255, 255, 175), anchor="mm")


def font(size):
    for path in FONT_CANDIDATES:
        if os.path.exists(path):
            return ImageFont.truetype(path, size)
    return ImageFont.load_default()


def scene_button():
    w, h = int(560 * PT) * SS, int(400 * PT) * SS
    bg = demo_background(w, h)
    canvas = bg.copy()

    d = int(96 * PT) * SS  # 96dp 特写按钮
    x0 = (w - d) // 2 + int(40 * PT) * SS
    y0 = (h - d) // 2
    draw_glass(canvas, x0, y0, d, d, radius=d / 2,
               edge=12 * PT * SS, depth=24 * PT * SS,
               tint_alpha=0.06, darken=0.05, rim=1.45)

    img = Image.fromarray((np.clip(canvas, 0, 1) * 255).astype(np.uint8))
    img = img.resize((w // SS, h // SS), Image.LANCZOS)
    draw = ImageDraw.Draw(img)

    # 按钮内容（在玻璃之上绘制，与 Compose 内容层一致）
    cx, cy = (x0 + d / 2) / SS, (y0 + d / 2) / SS
    f = font(int(44 * PT))
    draw.text((cx, cy), "‹", font=f, fill=(255, 255, 255, 235), anchor="mm")

    caption(img, "DemuGlassIconButton · 96dp 特写 · edge 12dp / depth 24dp（放大参数以便观察折射）")
    return img


def scene_bar():
    w, h = int(660 * PT) * SS, int(400 * PT) * SS
    bg = demo_background(w, h)
    canvas = bg.copy()

    bw, bh = int(420 * PT) * SS, int(56 * PT) * SS
    x0 = (w - bw) // 2
    y0 = (h - bh) // 2
    draw_glass(canvas, x0, y0, bw, bh, radius=bh / 2,
               edge=9 * PT * SS, depth=14 * PT * SS,
               tint_alpha=0.12, darken=0.20, rim=1.3)

    # 第二个胶囊条做对比（更厚）
    bw2, bh2 = int(300 * PT) * SS, int(46 * PT) * SS
    x2 = (w - bw2) // 2
    y2 = y0 + bh + int(60 * PT) * SS
    draw_glass(canvas, x2, y2, bw2, bh2, radius=bh2 / 2,
               edge=12 * PT * SS, depth=18 * PT * SS,
               tint_alpha=0.10, darken=0.24, rim=1.45)

    img = Image.fromarray((np.clip(canvas, 0, 1) * 255).astype(np.uint8))
    img = img.resize((w // SS, h // SS), Image.LANCZOS)
    draw = ImageDraw.Draw(img)
    f = font(int(18 * PT))
    f_big = font(int(22 * PT))

    cyb = (y0 + bh / 2) / SS
    draw.text((x0 / SS + 46 * PT / 2, cyb), "‹", font=f_big, fill=(255, 255, 255, 235), anchor="mm")
    draw.text((w // SS / 2, cyb), "今天", font=f_big, fill=(255, 255, 255, 235), anchor="mm")
    draw.text(((x0 + bw) / SS - 46 * PT / 2, cyb), "›", font=f_big, fill=(255, 255, 255, 235), anchor="mm")

    cyb2 = (y2 + bh2 / 2) / SS
    for i, label in enumerate(["课表", "统计", "我的"]):
        cx2 = (x2 / SS) + (bw2 / SS) * (i + 0.5) / 3.0
        draw.text((cx2, cyb2), label, font=f, fill=(255, 255, 255, 225), anchor="mm")

    caption(img, "DemuGlassBar · 上：420dp / edge 9dp / depth 14dp · 下：加厚对比 depth 18dp")
    return img


def scene_card():
    w, h = int(700 * PT) * SS, int(520 * PT) * SS
    bg = demo_background(w, h)
    canvas = bg.copy()

    cw, ch = int(380 * PT) * SS, int(180 * PT) * SS
    x0 = (w - cw) // 2
    y0 = int(90 * PT) * SS
    draw_glass(canvas, x0, y0, cw, ch, radius=24 * PT * SS,
               edge=16 * PT * SS, depth=22 * PT * SS,
               tint_alpha=0.12, darken=0.26, rim=1.6)

    img = Image.fromarray((np.clip(canvas, 0, 1) * 255).astype(np.uint8))
    img = img.resize((w // SS, h // SS), Image.LANCZOS)
    draw = ImageDraw.Draw(img)

    tx = x0 / SS + 20 * PT
    ty = y0 / SS + 22 * PT
    draw.text((tx, ty), "高等数学 A", font=font(int(21 * PT)), fill=(255, 255, 255, 240))
    draw.text((tx, ty + 40 * PT), "08:00 - 09:40 · 三教 401 · 张老师",
              font=font(int(13 * PT)), fill=(255, 255, 255, 205))
    draw.line([(tx, ty + 78 * PT), (tx + 300 * PT, ty + 78 * PT)],
              fill=(255, 255, 255, 70), width=1)
    draw.text((tx, ty + 92 * PT), "下节课  10:00  大学物理 B（实验）",
              font=font(int(13 * PT)), fill=(255, 255, 255, 185))

    caption(img, "Modifier.demuGlass · Rounded(24dp) · edge 16dp / depth 22dp（放大参数以便观察折射）")
    return img


def main():
    out_dir = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "docs")
    os.makedirs(out_dir, exist_ok=True)
    for name, fn in (("preview-button", scene_button),
                     ("preview-bar", scene_bar),
                     ("preview-card", scene_card)):
        img = fn()
        path = os.path.join(out_dir, name + ".png")
        img.save(path, optimize=True)
        print("wrote", path, img.size)


if __name__ == "__main__":
    main()
