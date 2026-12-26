#!/usr/bin/env python3
"""Generate the Fluent Design Artisha Connect "A" monogram and all raster icon sizes.

The same geometry (108-unit canvas) is used by:
  * app/src/main/res/drawable/ic_launcher_foreground.xml
  * app/src/main/res/drawable/ic_launcher_background.xml
  * app/src/main/java/com/artisha/vpn/ui/ArtishaBasics.kt (ArtishaMark)

Run from the project root:
    python scripts/generate_fluent_icons.py
Requires Pillow and NumPy.
"""
from __future__ import annotations

import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "app" / "src" / "main" / "res"
SHOTS = ROOT / "docs" / "screenshots"

U = 108.0
S = 1024                    # master resolution
SS = 2                      # supersampling for masks
C = S * SS                  # mask canvas

# --- A monogram geometry (units in the 108-unit adaptive-icon viewport) ---
APEX = (54.0, 28.0)
LEFT_BOTTOM = (37.0, 75.5)
RIGHT_BOTTOM = (71.0, 75.5)
LEG_WIDTH = 7.6
CROSSBAR_Y = 60.8
CROSSBAR_LEFT = 44.2
CROSSBAR_RIGHT = 63.8
CROSSBAR_WIDTH = 5.2
SPARKLE_CENTER = (70.8, 32.5)
SPARKLE_RADIUS = 3.1

# --- palette -----------------------------------------------------------------
INK = (5, 14, 25)


def hex_rgb(value: str) -> np.ndarray:
    value = value.lstrip("#")
    return np.array([int(value[i:i + 2], 16) for i in (0, 2, 4)], dtype=np.float32)


def smoothstep(edge0, edge1, x):
    t = np.clip((x - edge0) / (edge1 - edge0 + 1e-9), 0.0, 1.0)
    return t * t * (3.0 - 2.0 * t)


def gradient(t, stops):
    """stops: [(position, '#RRGGBB'), ...] -> float RGB array shaped like t + (3,)."""
    out = np.zeros(t.shape + (3,), dtype=np.float32)
    pos = [p for p, _ in stops]
    cols = [hex_rgb(c) for _, c in stops]
    for i in range(len(stops) - 1):
        p0, p1 = pos[i], pos[i + 1]
        local = np.clip((t - p0) / max(p1 - p0, 1e-9), 0.0, 1.0)
        local = local * local * (3.0 - 2.0 * local)
        sel = (t >= p0) & (t <= p1) if i < len(stops) - 2 else (t >= p0)
        if i == 0:
            sel = (t >= 0.0) & (t <= p1)
        mask = sel[..., None]
        out = np.where(mask, cols[i] + (cols[i + 1] - cols[i]) * local[..., None], out)
    return out


def over(base, color, alpha):
    """Normal alpha composite color (RGB tuple or array) over base RGB."""
    a = alpha[..., None] if alpha.ndim == 2 else alpha
    col = color[None, None, :] if isinstance(color, np.ndarray) and color.ndim == 1 else color
    return base * (1.0 - a) + col * a


def upsample_mask(mask_img: Image.Image, size: int, blur: float = 0.0) -> np.ndarray:
    if mask_img.size != (size, size):
        mask_img = mask_img.resize((size, size), Image.Resampling.LANCZOS)
    if blur > 0:
        mask_img = mask_img.filter(ImageFilter.GaussianBlur(blur))
    return np.asarray(mask_img, dtype=np.float32) / 255.0


def rounded_mask(size: int, radius_px: float, shape: str) -> Image.Image:
    mask = Image.new("L", (size, size), 0)
    d = ImageDraw.Draw(mask)
    if shape == "circle":
        d.ellipse((0, 0, size - 1, size - 1), fill=255)
    else:
        d.rounded_rectangle((0, 0, size - 1, size - 1), radius=radius_px, fill=255)
    return mask


def stroke_mask(points, width_units: float, canvas: int = C, blur_units: float = 0.0, offset=(0.0, 0.0)) -> np.ndarray:
    """Supersampled round-capped polyline mask, downsampled to S."""
    mask = Image.new("L", (canvas, canvas), 0)
    d = ImageDraw.Draw(mask)
    k = canvas / U
    width = width_units * k
    pts = [((x + offset[0]) * k, (y + offset[1]) * k) for x, y in points]
    d.line(pts, fill=255, width=max(1, round(width)), joint="curve")
    r = width / 2.0
    for x, y in pts:
        d.ellipse((x - r, y - r, x + r, y + r), fill=255)
    if blur_units:
        mask = mask.filter(ImageFilter.GaussianBlur(blur_units * canvas / U))
    mask = mask.resize((S, S), Image.Resampling.LANCZOS)
    return np.asarray(mask, dtype=np.float32) / 255.0


def polygon_mask(points, canvas: int = C) -> np.ndarray:
    mask = Image.new("L", (canvas, canvas), 0)
    d = ImageDraw.Draw(mask)
    k = canvas / U
    d.polygon([(x * k, y * k) for x, y in points], fill=255)
    mask = mask.resize((S, S), Image.Resampling.LANCZOS)
    return np.asarray(mask, dtype=np.float32) / 255.0


def master(shape: str = "rounded") -> Image.Image:
    """Render the 1024x1024 Fluent blue A icon for the given launcher shape."""
    y, x = np.mgrid[0:S, 0:S].astype(np.float32)
    nx = x / (S - 1)
    ny = y / (S - 1)

    # Deep Fluent blue acrylic field with a diagonal light falloff.
    t = np.clip(0.62 * nx + 0.38 * ny, 0.0, 1.0)
    base = gradient(t, [(0.0, "#146BE8"), (0.35, "#0D4CCB"), (0.72, "#0A339C"), (1.0, "#051C52")])

    # Soft bloom: cool cyan from top-left, electric blue from bottom-right.
    def glow(cx, cy, rx, ry, color, strength, power=2.0):
        nonlocal base
        dist = np.sqrt(((nx - cx) / rx) ** 2 + ((ny - cy) / ry) ** 2)
        a = np.clip(1.0 - dist, 0.0, 1.0) ** power * strength
        base = over(base, hex_rgb(color), a)

    glow(0.18, 0.02, 0.82, 0.70, "#79DEFF", 0.48, 2.2)
    glow(0.94, 0.92, 0.62, 0.58, "#3A8EFF", 0.42, 2.0)
    glow(0.05, 1.02, 0.78, 0.50, "#020E2C", 0.35, 1.6)

    # Fluent "mica" waves: two overlapping translucent ribbons.
    wave = 0.545 + 0.055 * np.sin(2.0 * math.pi * (0.90 * nx + 0.06)) + 0.022 * np.sin(2.0 * math.pi * (1.75 * nx + 0.32))
    band = smoothstep(0.0, 0.19, ny - wave) * (1.0 - smoothstep(0.34, 0.64, ny - wave))
    base = over(base, hex_rgb("#9ADFFF"), band * 0.11)
    crest = np.exp(-((ny - wave) / 0.006) ** 2) * 0.20
    base = over(base, hex_rgb("#D3F4FF"), crest)
    wave2 = 0.685 + 0.045 * np.sin(2.0 * math.pi * (0.73 * nx + 0.47)) + 0.018 * np.sin(2.0 * math.pi * (1.55 * nx + 0.12))
    band2 = smoothstep(0.0, 0.10, ny - wave2)
    base = over(base, hex_rgb("#03163C"), band2 * 0.34)
    crest2 = np.exp(-((ny - wave2) / 0.008) ** 2) * 0.10
    base = over(base, hex_rgb("#8DE5FF"), crest2)

    # Faint diagonal glass sheen.
    diag = nx * 0.72 + ny * 0.28
    sheen = np.exp(-((diag - 0.33) / 0.085) ** 2) * 0.055 + np.exp(-((diag - 0.60) / 0.018) ** 2) * 0.035
    base = over(base, hex_rgb("#E7F9FF"), sheen)

    # Subtle acrylic grain.
    rng = np.random.default_rng(20261221)
    base = np.clip(base + rng.normal(0.0, 1.6, (S, S, 1)).astype(np.float32), 0, 255)

    # Launcher shape mask (anti-aliased, rendered at 2x).
    radius_px = (0.23 * 108.0) * (C / U)
    shape_mask_img = rounded_mask(C, radius_px, shape)
    shape_mask = upsample_mask(shape_mask_img, S)
    # Round mask touches the canvas edge; inset by a hair to keep clean anti-aliased rim.
    inner_mask_img = rounded_mask(C, radius_px, shape)

    # Inner glass bevel outline (rim light strongest at the top-left).
    outline = Image.new("L", (C, C), 0)
    od = ImageDraw.Draw(outline)
    inset = 1.05 * C / U
    rim = 0.72 * C / U
    if shape == "circle":
        od.ellipse((inset, inset, C - 1 - inset, C - 1 - inset), outline=255, width=max(1, round(rim)))
    else:
        od.rounded_rectangle((inset, inset, C - 1 - inset, C - 1 - inset), radius=radius_px - inset, outline=255, width=max(1, round(rim)))
    rim_mask = upsample_mask(outline, S)
    rim_alpha = rim_mask * (0.48 * (1.0 - 0.66 * (nx * 0.5 + ny * 0.5)) + 0.05)
    base = over(base, np.array([255, 255, 255], dtype=np.float32), rim_alpha)
    # Dark inner lower rim for depth.
    bottom_shade = np.clip((ny - 0.72) / 0.28, 0.0, 1.0) ** 2 * 0.16
    base = over(base, hex_rgb("#020D25"), bottom_shade * (rim_mask * 0.35 + 0.65 * smoothstep(0.75, 1.0, ny)))

    # Build masks for the A glyph.
    left_mask = stroke_mask([LEFT_BOTTOM, APEX], LEG_WIDTH)
    right_mask = stroke_mask([APEX, RIGHT_BOTTOM], LEG_WIDTH)
    cross_mask = stroke_mask([(CROSSBAR_LEFT, CROSSBAR_Y), (CROSSBAR_RIGHT, CROSSBAR_Y)], CROSSBAR_WIDTH)
    glyph_mask = np.clip(left_mask + right_mask + cross_mask, 0.0, 1.0)

    # 1. Soft drop shadow under the glass A.
    for offset, blur, strength in [((0.0, 1.85), 1.65, 0.46), ((0.0, 0.70), 0.42, 0.36)]:
        shadow = stroke_mask([LEFT_BOTTOM, APEX], LEG_WIDTH, blur_units=blur, offset=offset)
        shadow_r = stroke_mask([APEX, RIGHT_BOTTOM], LEG_WIDTH, blur_units=blur, offset=offset)
        shadow_c = stroke_mask([(CROSSBAR_LEFT, CROSSBAR_Y), (CROSSBAR_RIGHT, CROSSBAR_Y)], CROSSBAR_WIDTH, blur_units=blur, offset=offset)
        s = np.clip(shadow + shadow_r + shadow_c, 0.0, 1.0)
        base = over(base, hex_rgb("#010B22"), s * strength)

    # 2. Soft light spill around the glyph.
    glow_mask = np.clip(left_mask + right_mask + cross_mask, 0.0, 1.0)
    glow_img = Image.fromarray((glow_mask * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(12.0))
    glow_a = np.asarray(glow_img, dtype=np.float32) / 255.0
    base = over(base, hex_rgb("#9CE8FF"), glow_a * 0.13)

    # 3. Gradients. The left leg is lit ice-glass; the right leg is deeper azure.
    ty = (y / (S - 1) - APEX[1] / U) / ((LEFT_BOTTOM[1] - APEX[1]) / U)  # 0 at apex, 1 at bottom
    ty = np.clip(ty, 0.0, 1.0)
    left_rgb = gradient(ty, [(0.0, "#F2FDFF"), (0.32, "#B4EFFF"), (0.68, "#58D3FF"), (1.0, "#2EAEFF")])
    right_rgb = gradient(ty, [(0.0, "#8DE7FF"), (0.34, "#3AB9FF"), (0.72, "#1B7FF2"), (1.0, "#0F58CC")])
    tx = np.clip((nx - CROSSBAR_LEFT / U) / ((CROSSBAR_RIGHT - CROSSBAR_LEFT) / U), 0.0, 1.0)
    cross_rgb = gradient(tx, [(0.0, "#E7FBFF"), (0.45, "#9FEAFF"), (1.0, "#48C6FF")])

    base = over(base, left_rgb, left_mask)
    base = over(base, right_rgb, right_mask)
    base = over(base, cross_rgb, cross_mask)

    # 4. Bevel highlights: thin light edges along the upper-left facets.
    def highlight(points, width, start_alpha, end_alpha, blur=0.12):
        nonlocal base
        m = stroke_mask(points, width, blur_units=blur)
        # Gradient along the vertical extent of this highlight.
        ys = [p[1] for p in points]
        tloc = np.clip((y / (S - 1) * U - min(ys)) / max(max(ys) - min(ys), 1e-6), 0.0, 1.0)
        a = m * (start_alpha + (end_alpha - start_alpha) * tloc)
        base = over(base, np.array([255, 255, 255], dtype=np.float32), a)

    highlight([(52.1, 31.4), (35.4, 73.0)], 1.20, 0.72, 0.08, 0.14)
    highlight([(55.5, 31.0), (68.4, 72.3)], 1.05, 0.48, 0.04, 0.14)
    highlight([(45.0, 58.9), (62.8, 58.9)], 0.95, 0.62, 0.36, 0.12)
    # Crisp glint on the apex joint.
    glint = Image.new("L", (S, S), 0)
    gd = ImageDraw.Draw(glint)
    k = S / U
    gx, gy, gr = APEX[0] * k, (APEX[1] - 0.1) * k, 1.35 * k
    gd.ellipse((gx - gr * 1.6, gy - gr * 0.75, gx + gr * 1.6, gy + gr * 0.75), fill=255)
    glint = glint.filter(ImageFilter.GaussianBlur(0.5 * k))
    glint_mask = np.asarray(glint, dtype=np.float32) / 255.0
    base = over(base, np.array([255, 255, 255], dtype=np.float32), glint_mask * 0.38 * left_mask)

    # 5. Fluent sparkle: a soft four-point star with a tiny glow.
    cx, cy = SPARKLE_CENTER
    pts = []
    for i in range(8):
        ang = -math.pi / 2 + i * math.pi / 4
        rad = SPARKLE_RADIUS if i % 2 == 0 else SPARKLE_RADIUS * 0.28
        pts.append((cx + math.cos(ang) * rad, cy + math.sin(ang) * rad))
    spark_mask = polygon_mask(pts)
    spark_glow = Image.fromarray((spark_mask * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(4.0 * S / U))
    sg = np.asarray(spark_glow, dtype=np.float32) / 255.0
    base = over(base, hex_rgb("#BCF0FF"), sg * 0.32)
    spark_rgb = gradient(np.clip((ny - (cy - SPARKLE_RADIUS) / U) / (2 * SPARKLE_RADIUS / U), 0, 1),
                         [(0.0, "#FFFFFF"), (0.55, "#D7F9FF"), (1.0, "#71DAFF")])
    base = over(base, spark_rgb, spark_mask * 0.96)

    # Slightly darken the very edges to make the tile feel like layered acrylic.
    edge_falloff = smoothstep(0.0, 0.08, np.minimum(np.minimum(nx, 1 - nx), np.minimum(ny, 1 - ny)))
    base = base * (0.94 + 0.06 * edge_falloff)[..., None]
    base = np.clip(base, 0, 255).astype(np.uint8)

    rgba = np.dstack([base, (shape_mask * 255).astype(np.uint8)])
    return Image.fromarray(rgba, mode="RGBA")


def preview_icon(tile: Image.Image) -> Image.Image:
    """640px presentation preview on the app's ink-blue background."""
    W = 640
    yy, xx = np.mgrid[0:W, 0:W].astype(np.float32)
    nx, ny = xx / (W - 1), yy / (W - 1)
    t = np.clip(0.6 * nx + 0.4 * ny, 0, 1)
    bg = gradient(t, [(0.0, "#0B1F35"), (0.5, "#071524"), (1.0, "#040B14")])
    dist = np.sqrt((nx - 0.5) ** 2 + (ny - 0.12) ** 2)
    glow = np.clip(1.0 - dist / 0.68, 0, 1) ** 2 * 0.25
    bg = over(bg, hex_rgb("#1B9CF2"), glow)
    canvas = Image.fromarray(np.dstack([np.clip(bg, 0, 255).astype(np.uint8), np.full((W, W), 255, np.uint8)]), "RGBA")
    size = 480
    icon = tile.resize((size, size), Image.Resampling.LANCZOS)
    # Soft shadow under the tile.
    shadow = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    sd = ImageDraw.Draw(shadow)
    sd.rounded_rectangle((80, 92, 560, 572), radius=110, fill=(0, 3, 10, 185))
    shadow = shadow.filter(ImageFilter.GaussianBlur(34))
    canvas = Image.alpha_composite(canvas, shadow)
    canvas.alpha_composite(icon, (80, 68))
    return canvas


def main() -> None:
    square = master("rounded")
    circle = master("circle")

    # Docs / preview assets.
    SHOTS.mkdir(parents=True, exist_ok=True)
    square.resize((512, 512), Image.Resampling.LANCZOS).save(SHOTS / "app-icon-512.png", optimize=True)
    preview_icon(square).save(SHOTS / "app-icon-preview.png", optimize=True)

    # Android 7-8 legacy mipmaps.
    sizes = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
    for bucket, size in sizes.items():
        out = RES / f"mipmap-{bucket}"
        out.mkdir(parents=True, exist_ok=True)
        square.resize((size, size), Image.Resampling.LANCZOS).save(out / "ic_launcher.png", optimize=True)
        circle.resize((size, size), Image.Resampling.LANCZOS).save(out / "ic_launcher_round.png", optimize=True)

    print("Generated Fluent Design icons:")
    print("  docs/screenshots/app-icon-512.png")
    print("  docs/screenshots/app-icon-preview.png")
    print("  mipmap-* ic_launcher.png / ic_launcher_round.png")


if __name__ == "__main__":
    main()
