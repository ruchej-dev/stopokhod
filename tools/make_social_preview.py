#!/usr/bin/env python3
"""GitHub social preview for Stopokhod (1280x640 PNG, well under 1 MB).

Composes the launcher icon, the product name in both languages, the stack chips
and three real screenshots. Run it from the repository root:

    python3 tools/make_social_preview.py

Output: docs/social-preview.png. GitHub has no API for this field, so the file is
uploaded by hand: Settings -> Social preview -> Edit -> Upload an image.
"""
import os

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

W, H = 1280, 640
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "docs", "social-preview.png")

# Brand colors, mirrored from ui/theme/Theme.kt.
BG = (20, 18, 16)            # 0xFF141210
SURFACE = (30, 27, 25)       # 0xFF1E1B19
BORDER = (51, 46, 42)        # 0xFF332E2A
TEXT = (237, 230, 225)       # 0xFFEDE6E1
MUTED = (184, 175, 168)      # 0xFFB8AFA8
DIM = (120, 112, 106)
ORANGE = (255, 122, 26)      # 0xFFFF7A1A
GREEN = (129, 199, 132)      # 0xFF81C784

FONT_DIR = "/usr/share/fonts/noto"
FONT_BOLD = os.path.join(FONT_DIR, "NotoSans-Bold.ttf")
FONT_MEDIUM = os.path.join(FONT_DIR, "NotoSans-Medium.ttf")
FONT_REGULAR = os.path.join(FONT_DIR, "NotoSans-Regular.ttf")

# Left text column and the screenshot strip to the right of it.
COL_X = 68
COL_RIGHT = 560
SHOT_W, SHOT_H, SHOT_R = 236, 525, 26
SHOTS = [
    ("docs/screenshot-today.png", 596, 58),
    ("docs/screenshot-report.png", 856, 86),
    ("docs/screenshot-profile.png", 1116, 114),
]


def font(path, size):
    return ImageFont.truetype(path, size)


def rounded_mask(size, radius):
    """Anti-aliased rounded-rectangle mask (drawn 4x, downsampled)."""
    ss = 4
    w, h = size
    big = Image.new("L", (w * ss, h * ss), 0)
    ImageDraw.Draw(big).rounded_rectangle([0, 0, big.width - 1, big.height - 1],
                                         radius=radius * ss, fill=255)
    return big.resize((w, h), Image.LANCZOS)


def background():
    """Vertical gradient plus a restrained orange glow behind the icon."""
    y = np.linspace(0, 1, H, dtype=np.float32)[:, None, None]
    grad = np.array(SURFACE, dtype=np.float32) * (1 - y) + np.array(BG, dtype=np.float32) * y
    img = Image.fromarray(np.repeat(grad, W, axis=1).astype(np.uint8), "RGB")

    # radial_gradient is white in the centre, black at the edge: keep the centre.
    glow = Image.radial_gradient("L").resize((900, 900), Image.LANCZOS)
    glow = glow.point(lambda v: int(v * 0.34))
    img.paste(Image.new("RGB", glow.size, ORANGE), (150 - glow.width // 2, 300 - glow.height // 2), glow)
    return img


def drop_shadow(img, box, radius, blur, alpha):
    shadow = Image.new("RGBA", img.size, (0, 0, 0, 0))
    ImageDraw.Draw(shadow).rounded_rectangle(box, radius=radius, fill=(0, 0, 0, alpha))
    img.paste(Image.new("RGB", img.size, (0, 0, 0)), (0, 0), shadow.filter(ImageFilter.GaussianBlur(blur)))


def paste_icon(img, path, xy, size, radius):
    paste_icon.xy = xy
    icon = Image.open(path).convert("RGBA").resize((size, size), Image.LANCZOS)
    icon.putalpha(Image.composite(icon.getchannel("A"), Image.new("L", icon.size, 0),
                                  rounded_mask((size, size), radius)))
    drop_shadow(img, [xy[0], xy[1] + 10, xy[0] + size, xy[1] + size + 10], radius, 18, 170)
    img.paste(icon, xy, icon)


def paste_screenshot(img, path, x, y, size=(SHOT_W, SHOT_H), radius=SHOT_R):
    """Paste a phone screenshot with a shadow and a hairline border.

    Cards that cross the right edge are cropped instead of being shifted, so the
    composition reads as "the strip continues off-canvas".
    """
    w, h = size
    drop_shadow(img, [x, y + 14, x + w, y + h + 14], radius, 22, 200)

    crop = min(w, W - x)
    shot = Image.open(os.path.join(ROOT, path)).convert("RGB").resize(size, Image.LANCZOS)
    mask = rounded_mask(size, radius)
    img.paste(shot.crop((0, 0, crop, h)), (x, y), mask.crop((0, 0, crop, h)))

    draw = ImageDraw.Draw(img)
    draw.rounded_rectangle([x, y, x + w - 1, y + h - 1], radius=radius, outline=BORDER, width=1)


def chip(draw, x, y, text, fnt, color):
    pad_x, pad_y = 16, 10
    box = draw.textbbox((0, 0), text, font=fnt)
    w, h = box[2] - box[0], box[3] - box[1]
    height = h + pad_y * 2 + 4
    draw.rounded_rectangle([x, y, x + w + pad_x * 2, y + height],
                           radius=height // 2, fill=SURFACE, outline=BORDER)
    draw.text((x + pad_x, y + pad_y - box[1] + 2), text, font=fnt, fill=color)
    return w + pad_x * 2


def text_width(text, path, size):
    return font(path, size).getlength(text)


def main():
    img = background()
    draw = ImageDraw.Draw(img)

    for path, x, y in SHOTS:
        paste_screenshot(img, path, x, y)

    paste_icon(img, os.path.join(ROOT, "docs/icons/01-warm-squircle.png"), (COL_X - 4, 78), 112, 26)

    draw.text((COL_X, 226), "Стопоход", font=font(FONT_BOLD, 84), fill=TEXT)
    draw.text((COL_X + 4, 352), "Stopokhod", font=font(FONT_MEDIUM, 32), fill=ORANGE)
    draw.text((COL_X + 4, 400), "Step tracker for Android", font=font(FONT_MEDIUM, 26), fill=MUTED)

    x = COL_X + 4
    chip_font = font(FONT_REGULAR, 21)
    for label, color in (("Kotlin", ORANGE), ("Jetpack Compose", GREEN), ("Material 3", MUTED)):
        x += chip(draw, x, 462, label, chip_font, color) + 12

    footer = "Non-commercial license · github.com/ruchej-dev/stopokhod"
    draw.text((COL_X + 4, 558), footer, font=font(FONT_REGULAR, 18), fill=DIM)

    # Nothing in the text column may run under the screenshot strip.
    first_shot_x = SHOTS[0][1]
    for label, text, path, size in (
        ("title", "Стопоход", FONT_BOLD, 84),
        ("name", "Stopokhod", FONT_MEDIUM, 32),
        ("tagline", "Step tracker for Android", FONT_MEDIUM, 26),
        ("footer", footer, FONT_REGULAR, 18),
    ):
        width = text_width(text, path, size)
        assert COL_X + width < first_shot_x, f"{label} is {width:.0f}px wide and would overlap the cards"
    assert COL_RIGHT < first_shot_x

    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    img.save(OUT, "PNG", optimize=True)
    print(f"wrote {os.path.relpath(OUT, ROOT)} {img.size[0]}x{img.size[1]} "
          f"{os.path.getsize(OUT) / 1024:.0f} KiB")


if __name__ == "__main__":
    main()
