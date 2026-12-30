#!/usr/bin/env python3
"""Render a vertical VK Stories clip (1080x1920, 30 fps, <= 15 s) from the store shots.

The clip opens with the turtle mascot and the slogan "мои первые шаги в Android",
then shows four RuStore screenshots as animated cards. Frames are composed with Pillow
and piped into ffmpeg (libx264, yuv420p, faststart), so no intermediate frames hit disk.

Usage (from the repository root):

    python3 tools/make_vk_story.py

Outputs:
    docs/play/vk/stopokhod-story.mp4   — the story video
    docs/play/vk/story-intro.png       — still of the intro slide (cover/preview)
"""
from __future__ import annotations

import math
import os
import subprocess
from pathlib import Path

import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parent.parent
SHOTS_DIR = ROOT / "docs" / "play" / "rustore" / "ru"
OUT_DIR = ROOT / "docs" / "play" / "vk"
OUT_VIDEO = OUT_DIR / "stopokhod-story.mp4"
OUT_COVER = OUT_DIR / "story-intro.png"
TURTLE_PATH = ROOT / "app" / "src" / "main" / "res" / "mipmap-xxxhdpi" / "ic_launcher_head_fg.png"

# Canvas and timeline. VK Stories caps a clip at 15 s; stay below that.
W, H, FPS = 1080, 1920, 30
INTRO = 3.0
SLIDE = 2.7
TRANSITION = 0.36
FADE_OUT = 0.4
# The first card starts entering when the intro has finished fading out.
SLIDE_STARTS = [INTRO + TRANSITION / 2 + i * SLIDE for i in range(4)]
TOTAL = SLIDE_STARTS[-1] + SLIDE + TRANSITION / 2 + FADE_OUT

# Brand colors sampled from the light-theme screenshots.
BG_TOP = (254, 246, 235)
BG_BOTTOM = (247, 240, 231)
CARD = (255, 255, 255)
SURFACE = (240, 231, 222)
TEXT = (28, 26, 24)
MUTED = (110, 104, 98)
ORANGE = (195, 65, 13)
PEACH = (250, 226, 202)
OLIVE = (221, 224, 200)
BORDER = (232, 222, 212)

FONT_DIR = "/usr/share/fonts/noto"
FONT_BOLD = os.path.join(FONT_DIR, "NotoSans-Bold.ttf")
FONT_MEDIUM = os.path.join(FONT_DIR, "NotoSans-Medium.ttf")
FONT_REGULAR = os.path.join(FONT_DIR, "NotoSans-Regular.ttf")

SLOGAN_LINES = ("мои первые шаги", "в Android")
APP_NAME = "Стопоход"

SLIDES = [
    ("01_today.jpg", "Сегодня", "Шаги, цель, серия дней и калории"),
    ("04_workout_active.jpg", "Тренировка", "Таймер, участки маршрута, темп и график"),
    ("06_route_map.jpg", "Маршрут", "Карта трека, экспорт в GPX и KML"),
    ("08_widgets.jpg", "Виджеты", "Шаги и прогресс на главном экране"),
]

# Screenshot card geometry: 9:16 card inside the vertical story, clear of the
# VK header (~250 px) and the reply bar (~250 px at the bottom).
CARD_W, CARD_H = 720, 1280
CARD_X = (W - CARD_W) // 2
CARD_Y = 250
CARD_R = 44
CAPTION_Y = 1590
KEN_BURNS = 0.045
HERO_Y = 740


def font(path: str, size: int) -> ImageFont.FreeTypeFont:
    return ImageFont.truetype(path, size)


def clamp01(x: float) -> float:
    return 0.0 if x < 0 else 1.0 if x > 1 else x


def ease_out_cubic(t: float) -> float:
    t = clamp01(t)
    return 1 - (1 - t) ** 3


def ease_in_out(t: float) -> float:
    t = clamp01(t)
    return t * t * (3 - 2 * t)


def ease_out_back(t: float, s: float = 1.6) -> float:
    t = clamp01(t)
    return 1 + (s + 1) * (t - 1) ** 3 + s * (t - 1) ** 2


def progress(t: float, start: float, duration: float) -> float:
    return clamp01((t - start) / duration)


def rounded_mask(size: tuple[int, int], radius: int) -> Image.Image:
    """Anti-aliased rounded-rectangle mask (drawn 4x, downsampled)."""
    ss = 4
    w, h = size
    big = Image.new("L", (w * ss, h * ss), 0)
    ImageDraw.Draw(big).rounded_rectangle(
        [0, 0, big.width - 1, big.height - 1], radius=radius * ss, fill=255
    )
    return big.resize(size, Image.LANCZOS)


def make_background() -> Image.Image:
    """Cream gradient with two soft blobs, echoing the widget promo background.

    The blobs are drawn and blurred on an RGB copy of the gradient: blurring an
    RGBA layer would bleed transparent black into the edges and leave dark halos.
    """
    y = np.linspace(0, 1, H, dtype=np.float32)[:, None, None]
    grad = np.array(BG_TOP, dtype=np.float32) * (1 - y) + np.array(BG_BOTTOM, dtype=np.float32) * y
    base = Image.fromarray(np.repeat(grad, W, axis=1).astype(np.uint8), "RGB")

    blobs = base.copy()
    draw = ImageDraw.Draw(blobs)
    draw.ellipse([560, -320, 1380, 560], fill=PEACH)
    draw.ellipse([-400, 1220, 380, 2020], fill=OLIVE)
    blobs = blobs.filter(ImageFilter.GaussianBlur(140))
    return Image.blend(base, blobs, 0.8)


def blurred_shadow(size: tuple[int, int], radius: int, blur: int, alpha: int) -> Image.Image:
    """Return an inflated ('L') shadow mask for a rounded rect of `size`."""
    pad = blur * 2
    layer = Image.new("L", (size[0] + pad * 2, size[1] + pad * 2), 0)
    ImageDraw.Draw(layer).rounded_rectangle(
        [pad, pad, pad + size[0] - 1, pad + size[1] - 1], radius=radius, fill=alpha
    )
    return layer.filter(ImageFilter.GaussianBlur(blur)), pad


def draw_text_alpha(
    canvas: Image.Image,
    xy: tuple[float, float],
    text: str,
    fnt: ImageFont.FreeTypeFont,
    color: tuple[int, int, int],
    alpha: float,
    anchor: str = "mm",
) -> None:
    """Paste text with a per-frame alpha onto an RGB canvas."""
    if alpha <= 0.001:
        return
    tmp = ImageDraw.Draw(Image.new("L", (1, 1)))
    box = tmp.textbbox((0, 0), text, font=fnt, anchor="lt")
    tw, th = box[2] - box[0] + 8, box[3] - box[1] + 8
    tile = Image.new("RGBA", (tw, th), (0, 0, 0, 0))
    ImageDraw.Draw(tile).text(
        (4 - box[0], 4 - box[1]), text, font=fnt, fill=color + (int(round(255 * alpha)),), anchor="lt"
    )
    if anchor == "mm":
        x, y = xy[0] - tw / 2, xy[1] - th / 2
    else:
        x, y = xy
    canvas.paste(tile, (int(round(x)), int(round(y))), tile)


def trim_alpha(image: Image.Image) -> Image.Image:
    box = image.getchannel("A").getbbox()
    return image.crop(box) if box else image


class Intro:
    """Turtle hero card with the app name and the slogan."""

    def __init__(self) -> None:
        self.ring = self._make_ring(520, 28)
        turtle = trim_alpha(Image.open(TURTLE_PATH).convert("RGBA"))
        self.turtle = turtle.resize(
            (360, int(round(360 * turtle.height / turtle.width))), Image.LANCZOS
        )
        self.title = font(FONT_BOLD, 72)
        self.slogan = [
            self._fit_font(font(FONT_BOLD, 92), line, 920) for line in SLOGAN_LINES
        ]
        glow = Image.radial_gradient("L").resize((980, 980), Image.LANCZOS)
        glow = glow.point(lambda v: int((255 - v) * 0.16))
        self.glow = glow

    @staticmethod
    def _make_ring(diameter: int, ring_width: int) -> Image.Image:
        ss = 2
        d = diameter * ss
        img = Image.new("RGBA", (d, d), (0, 0, 0, 0))
        draw = ImageDraw.Draw(img)
        draw.ellipse([0, 0, d - 1, d - 1], fill=ORANGE + (255,))
        inner = ring_width * ss
        draw.ellipse([inner, inner, d - inner - 1, d - inner - 1], fill=CARD + (255,))
        return img.resize((diameter, diameter), Image.LANCZOS)

    @staticmethod
    def _fit_font(fnt: ImageFont.FreeTypeFont, text: str, max_width: int) -> ImageFont.FreeTypeFont:
        size = fnt.size
        while size > 24 and fnt.getlength(text) > max_width:
            size -= 2
            fnt = font(FONT_MEDIUM, size)
        return fnt

    def render(self, canvas: Image.Image, t: float) -> None:
        # Soft pulsing glow behind the hero card.
        glow_alpha = 0.85 + 0.15 * math.sin(t * 2.4)
        glow = self.glow.point(lambda v: int(v * glow_alpha))
        canvas.paste(Image.new("RGB", glow.size, ORANGE), (540 - 490, HERO_Y - 490), glow)

        cx, cy = 540, HERO_Y

        # Hero circle pops in with a slight overshoot.
        pop = ease_out_back(progress(t, 0.05, 0.55))
        scale = 0.62 + 0.38 * pop
        alpha = ease_out_cubic(progress(t, 0.05, 0.35))
        d = max(8, int(round(self.ring.width * scale)))
        ring = self.ring.resize((d, d), Image.BILINEAR)
        mask = ImageChops.multiply(ring.getchannel("A"), Image.new("L", ring.size, int(255 * alpha)))
        canvas.paste(ring.convert("RGB"), (int(cx - d / 2), int(cy - d / 2)), mask)

        # Turtle bobs gently and wobbles a couple of degrees around its centre.
        bob = 12 * math.sin((t - 0.25) * 2.6)
        wobble = 2.6 * math.sin((t - 0.2) * 2.2)
        tw = max(8, int(round(self.turtle.width * scale * 0.94)))
        th = max(8, int(round(self.turtle.height * scale * 0.94)))
        turtle = self.turtle.resize((tw, th), Image.BILINEAR).rotate(
            wobble, resample=Image.BICUBIC, expand=True
        )
        tmask = ImageChops.multiply(
            turtle.getchannel("A"), Image.new("L", turtle.size, int(255 * alpha))
        )
        canvas.paste(
            turtle.convert("RGB"),
            (int(cx - turtle.width / 2), int(cy + bob - turtle.height / 2)),
            tmask,
        )

        # App name and slogan slide up and fade in.
        title_p = ease_out_cubic(progress(t, 0.5, 0.5))
        draw_text_alpha(
            canvas,
            (540, 1146 + 34 * (1 - title_p)),
            APP_NAME,
            self.title,
            TEXT,
            title_p,
        )

        # Slogan in two large dark lines; the second line trails the first.
        for line, line_font, start, y in zip(
            SLOGAN_LINES, self.slogan, (0.85, 1.05), (1290, 1404)
        ):
            line_p = ease_out_cubic(progress(t, start, 0.5))
            draw_text_alpha(
                canvas,
                (540, y + 28 * (1 - line_p)),
                line,
                line_font,
                TEXT,
                line_p,
            )

        # Short brand accent under the slogan.
        rule_p = ease_in_out(progress(t, 1.35, 0.45))
        if rule_p > 0:
            half = 84 * rule_p
            draw = ImageDraw.Draw(canvas)
            draw.rounded_rectangle(
                [540 - half, 1492, 540 + half, 1498], radius=3, fill=ORANGE
            )


class SlideDeck:
    """Screenshots shown as rounded, gently zooming cards with captions."""

    def __init__(self, bg: Image.Image) -> None:
        self.bg = bg
        self.mask = rounded_mask((CARD_W, CARD_H), CARD_R)
        self.sources = [Image.open(SHOTS_DIR / name).convert("RGB") for name, _, _ in SLIDES]
        self.captions = [
            (font(FONT_BOLD, 58), font(FONT_REGULAR, 38), title, subtitle)
            for _, title, subtitle in SLIDES
        ]
        shadow, pad = blurred_shadow((CARD_W, CARD_H), CARD_R, 34, 130)
        # Background with the static card shadow baked in (the shadow is the
        # same for every slide, so it is composited exactly once).
        self.base = bg.copy()
        self.base.paste(Image.new("RGB", shadow.size, (92, 74, 58)), (CARD_X - pad, CARD_Y - pad + 22), shadow)

    def card(self, index: int, zoom: float) -> Image.Image:
        src = self.sources[index]
        zw = int(round(CARD_W * zoom))
        zh = int(round(CARD_H * zoom))
        scaled = src.resize((zw, zh), Image.BILINEAR)
        cx, cy = (zw - CARD_W) // 2, (zh - CARD_H) // 2
        crop = scaled.crop((cx, cy, cx + CARD_W, cy + CARD_H))
        crop.putalpha(self.mask)
        return crop

    def _paste_card(
        self,
        canvas: Image.Image,
        card: Image.Image,
        alpha: float,
        offset_y: float,
        scale: float,
    ) -> None:
        if alpha <= 0.002:
            return
        w = max(8, int(round(CARD_W * scale)))
        h = max(8, int(round(CARD_H * scale)))
        img = card if (w, h) == (CARD_W, CARD_H) else card.resize((w, h), Image.BILINEAR)
        mask = ImageChops.multiply(img.getchannel("A"), Image.new("L", img.size, int(255 * alpha)))
        x = int(round(CARD_X + (CARD_W - w) / 2))
        y = int(round(CARD_Y + (CARD_H - h) / 2 + offset_y))
        canvas.paste(img.convert("RGB"), (x, y), mask)

        # Hairline border around the card for definition on the cream background.
        if alpha > 0.35:
            draw = ImageDraw.Draw(canvas)
            radius = int(CARD_R * scale)
            draw.rounded_rectangle([x, y, x + w - 1, y + h - 1], radius=radius, outline=BORDER, width=2)

    def render(self, canvas: Image.Image, t: float) -> None:
        canvas.paste(self.base)

        for index, start in enumerate(SLIDE_STARTS):
            local = t - start
            # Slide is visible from half a transition before its start until
            # half a transition after the next slide's start.
            if local < -TRANSITION / 2:
                continue
            end = SLIDE + TRANSITION / 2
            if local > end:
                continue

            enter = ease_out_cubic(progress(local, -TRANSITION / 2, TRANSITION))
            exit_p = ease_in_out(progress(local, SLIDE - TRANSITION / 2, TRANSITION))
            if index == 0:
                # The intro owns the screen until its own fade has finished.
                enter = ease_out_cubic(progress(local, -TRANSITION / 2, TRANSITION))
            # Exit only matters while the next slide is entering on top.
            if index == len(SLIDE_STARTS) - 1:
                exit_p = 0.0

            zoom = 1.0 + KEN_BURNS * clamp01(local / SLIDE)
            card = self.card(index, zoom)

            alpha_in = enter
            alpha_out = 1.0
            offset = 150 * (1 - enter)
            scale = 0.94 + 0.06 * enter

            if exit_p > 0:
                offset -= 110 * exit_p
                scale -= 0.05 * exit_p
                alpha_out = 1.0 - exit_p

            self._paste_card(canvas, card, alpha_in * alpha_out, offset, scale)

            # Caption block under the card.
            cap_alpha = clamp01(enter * 1.4) * (1.0 - exit_p)
            if cap_alpha > 0.002:
                title_font, subtitle_font, title, subtitle = self.captions[index]
                draw_text_alpha(
                    canvas,
                    (540, CAPTION_Y + 26 * (1 - enter)),
                    title,
                    title_font,
                    TEXT,
                    cap_alpha,
                )
                draw_text_alpha(
                    canvas,
                    (540, CAPTION_Y + 72 + 26 * (1 - enter)),
                    subtitle,
                    subtitle_font,
                    MUTED,
                    cap_alpha,
                )


def frame_stream(total_frames: int, render_frame) -> subprocess.Popen:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    command = [
        "ffmpeg",
        "-y",
        "-hide_banner",
        "-loglevel",
        "error",
        "-f",
        "rawvideo",
        "-pix_fmt",
        "rgb24",
        "-s",
        f"{W}x{H}",
        "-r",
        str(FPS),
        "-i",
        "-",
        "-an",
        "-c:v",
        "libx264",
        "-preset",
        "medium",
        "-crf",
        "18",
        "-pix_fmt",
        "yuv420p",
        "-profile:v",
        "high",
        "-level",
        "4.0",
        "-movflags",
        "+faststart",
        str(OUT_VIDEO),
    ]
    return subprocess.Popen(command, stdin=subprocess.PIPE)


def main() -> None:
    missing = [name for name, _, _ in SLIDES if not (SHOTS_DIR / name).exists()]
    if missing:
        raise SystemExit("Missing screenshots: " + ", ".join(missing))
    if TOTAL > 15.0:
        raise SystemExit(f"Story is {TOTAL:.2f} s, VK limit is 15 s")

    bg = make_background()
    intro = Intro()
    deck = SlideDeck(bg)

    fade_start = TOTAL - FADE_OUT
    fade_layer = Image.new("RGB", (W, H), BG_BOTTOM)

    def render_frame(t: float) -> bytes:
        if t < INTRO:
            canvas = bg.copy()
            intro.render(canvas, t)
            # Fade the intro elements out into the background itself.
            fade = 1.0 - ease_in_out(progress(t, INTRO - 0.4, 0.4))
            if fade < 0.999:
                canvas = Image.blend(bg, canvas, clamp01(fade))
        else:
            canvas = Image.new("RGB", (W, H))
            deck.render(canvas, t)
        if t > fade_start:
            canvas = Image.blend(canvas, fade_layer, ease_in_out(progress(t, fade_start, FADE_OUT)))
        return canvas.tobytes()

    total_frames = int(round(TOTAL * FPS))
    proc = frame_stream(total_frames, render_frame)
    assert proc.stdin is not None

    # Save the intro as a still for the cover/preview.
    cover_t = 1.9
    cover = bg.copy()
    intro.render(cover, cover_t)
    cover.save(OUT_COVER, "PNG", optimize=True)

    for i in range(total_frames):
        proc.stdin.write(render_frame(i / FPS))
        if i % 60 == 0:
            print(f"  frame {i}/{total_frames}", flush=True)
    proc.stdin.close()
    code = proc.wait()
    if code != 0:
        raise SystemExit(f"ffmpeg exited with {code}")

    size_mb = OUT_VIDEO.stat().st_size / (1024 * 1024)
    print(f"{OUT_VIDEO.relative_to(ROOT)} — {TOTAL:.2f} s, {W}x{H}@{FPS}, {size_mb:.1f} MB")
    print(f"{OUT_COVER.relative_to(ROOT)} — intro still")


if __name__ == "__main__":
    main()
