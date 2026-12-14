#!/usr/bin/env python3
"""Раскладывает выбранные иконки в ресурсы Android.

Для каждого варианта: адаптивная иконка ic_launcher_<key>.xml + PNG-слои
(fg/bg) во всех плотностях, плюс PNG-превью для экрана настроек.
"""
import os
import subprocess

ROOT = os.path.join(os.path.dirname(__file__), "..")
SRC = os.path.join(ROOT, "docs", "icons")
RES = os.path.join(ROOT, "app", "src", "main", "res")

# key -> исходный вариант из tools/make_icons.py
VARIANTS = {
    "warm": "01-warm",
    "badge": "02-badge",
    "chibi": "04-chibi",
    "head": "05-head",
}

DENSITIES = {"mdpi": 108, "hdpi": 162, "xhdpi": 216, "xxhdpi": 324, "xxxhdpi": 432}

ADAPTIVE_XML = '''<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@mipmap/ic_launcher_{key}_bg" />
    <foreground android:drawable="@mipmap/ic_launcher_{key}_fg" />
</adaptive-icon>
'''


def render(svg: str, png: str, size: int) -> None:
    os.makedirs(os.path.dirname(png), exist_ok=True)
    subprocess.run(["rsvg-convert", "-w", str(size), "-h", str(size), svg, "-o", png], check=True)


def main() -> None:
    anydpi = os.path.join(RES, "mipmap-anydpi-v26")
    previews = os.path.join(RES, "drawable-nodpi")
    os.makedirs(anydpi, exist_ok=True)
    os.makedirs(previews, exist_ok=True)

    for key, src in VARIANTS.items():
        fg_svg = os.path.join(SRC, f"{src}-fg.svg")
        bg_svg = os.path.join(SRC, f"{src}-bg.svg")

        for dpi, px in DENSITIES.items():
            render(fg_svg, os.path.join(RES, f"mipmap-{dpi}", f"ic_launcher_{key}_fg.png"), px)
            render(bg_svg, os.path.join(RES, f"mipmap-{dpi}", f"ic_launcher_{key}_bg.png"), px)

        with open(os.path.join(anydpi, f"ic_launcher_{key}.xml"), "w") as fh:
            fh.write(ADAPTIVE_XML.format(key=key))

        # Превью для экрана настроек: фон + рисунок, обрезанные до видимых 72dp из 108dp,
        # чтобы превью совпадало с тем, что показывает лаунчер (экран рисует его в круге).
        from PIL import Image
        bg = Image.open(os.path.join(SRC, f"{src}-bg.png")).convert("RGBA")
        fg = Image.open(os.path.join(SRC, f"{src}-fg.png")).convert("RGBA")
        bg.alpha_composite(fg)
        side = bg.size[0]
        visible = int(round(side * 72 / 108))
        offset = (side - visible) // 2
        bg.crop((offset, offset, offset + visible, offset + visible)).resize(
            (256, 256), Image.LANCZOS).save(
            os.path.join(previews, f"icon_preview_{key}.png"))

        print(f"  {key}: {len(DENSITIES)} плотностей + превью")

    # старые файлы больше не нужны
    for stale in (
        os.path.join(anydpi, "ic_launcher.xml"),
        os.path.join(RES, "drawable", "ic_launcher_foreground.xml"),
    ):
        if os.path.exists(stale):
            os.remove(stale)
            print(f"  удалил {os.path.relpath(stale, ROOT)}")


if __name__ == "__main__":
    main()
    print("иконки разложены")
