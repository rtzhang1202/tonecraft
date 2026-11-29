#!/usr/bin/env python3
"""Generate Nothing-aesthetic ToneCraft launcher icons (black bg + dot-matrix EQ bars + red bass peak)."""
import os
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "app", "src", "main", "res")

BLACK = (10, 10, 10, 255)
WHITE = (255, 255, 255, 255)
NOTHING_RED = (215, 25, 33, 255)
DIM_WHITE = (255, 255, 255, 36)

# 7x7 dot-matrix equalizer glyph: left columns = deep bass (with red peak), mid/treble bars
EQ_GLYPH = [
    ".R.....",
    "RR...X.",
    "XX.X.X.",
    "XX.X.XX",
    "XX.XXXX",
    "XXXXXXX",
    "XXXXXXX",
]


def draw_eq(draw, origin, spacing, radius):
    ox, oy = origin
    for r, row in enumerate(EQ_GLYPH):
        for c, ch in enumerate(row):
            if ch in ("X", "R"):
                col = NOTHING_RED if ch == "R" else WHITE
                x = ox + c * spacing
                y = oy + r * spacing
                draw.ellipse([x - radius, y - radius, x + radius, y + radius], fill=col)


def make_foreground(size=432):
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    spacing = int(size * 0.068)
    radius = int(spacing * 0.35)
    gw = 6 * spacing
    gh = 6 * spacing
    small = max(2, radius // 3)
    margin = int(size * 0.12)
    for gx in range(11):
        for gy in range(11):
            x = margin + gx * int(size * 0.076)
            y = margin + gy * int(size * 0.076)
            if x > size - margin or y > size - margin:
                continue
            if abs(x - size / 2) > size * 0.25 or abs(y - size / 2) > size * 0.25:
                d.ellipse([x - small, y - small, x + small, y + small], fill=DIM_WHITE)
    origin = ((size - gw) // 2, (size - gh) // 2)
    draw_eq(d, origin, spacing, radius)
    return img


def make_legacy(size=192, round_mask=False):
    img = Image.new("RGBA", (size, size), BLACK)
    d = ImageDraw.Draw(img)
    spacing = int(size * 0.095)
    radius = int(spacing * 0.36)
    gw = 6 * spacing
    gh = 6 * spacing
    origin = ((size - gw) // 2, (size - gh) // 2)
    draw_eq(d, origin, spacing, radius)
    if round_mask:
        mask = Image.new("L", (size, size), 0)
        ImageDraw.Draw(mask).ellipse([0, 0, size - 1, size - 1], fill=255)
        out = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        out.paste(img, (0, 0), mask)
        return out
    return img


def main():
    os.makedirs(os.path.join(RES, "drawable"), exist_ok=True)
    os.makedirs(os.path.join(RES, "mipmap-xxhdpi"), exist_ok=True)
    os.makedirs(os.path.join(RES, "mipmap-anydpi-v26"), exist_ok=True)
    Image.new("RGBA", (432, 432), BLACK).save(os.path.join(RES, "drawable", "ic_launcher_background.png"))
    make_foreground().save(os.path.join(RES, "drawable", "ic_launcher_foreground.png"))
    make_legacy().save(os.path.join(RES, "mipmap-xxhdpi", "ic_launcher.png"))
    make_legacy(round_mask=True).save(os.path.join(RES, "mipmap-xxhdpi", "ic_launcher_round.png"))
    print("ToneCraft icons written to", RES)


if __name__ == "__main__":
    main()
