#!/usr/bin/env python3
"""Иконки шагомера «бегущая черепашка в спортивной повязке».

Сделано под адаптивную иконку Android: рисунок отдельно от фона и вписан в
безопасную зону (66 % от 108dp), поэтому маска лаунчера его не срежет.

Выходные файлы (docs/icons/):
  NN-name.svg        — вся иконка целиком (для просмотра/правок)
  NN-name-fg.png     — foreground, прозрачный фон
  NN-name-bg.png     — background
  contact-sheet.png  — превью: рисунок, круглая маска, squircle, 48px
"""
import math
import os
import subprocess

from PIL import Image, ImageDraw, ImageFont

OUT = os.path.join(os.path.dirname(__file__), "..", "docs", "icons")
os.makedirs(OUT, exist_ok=True)

CANVAS = 512                 # внутреннее разрешение генератора
ADAPTIVE_VISIBLE = 72 / 108  # лаунчер показывает центральные 72dp из 108dp
SAFE_RADIUS_RATIO = 33 / 108  # безопасная зона — круг 66dp: радиус 33dp из 108dp
SAFE_MARGIN = 0.98           # запас, чтобы антиалиасинг не вылез за круг
ART_CX, ART_CY = 256, 292   # визуальный центр рисунка


def palette(shell="#2E7D32", shell_light="#4CAF50", belly="#C5E1A5",
            skin="#8BC34A", skin_dark="#689F38", band="#E53935"):
    return dict(shell=shell, shell_light=shell_light, belly=belly,
                skin=skin, skin_dark=skin_dark, band=band)


def turtle(p, scale=1.0, head_r=54.0, head_scale=1.0,
           flat=False, eye=True, mouth=True, shell_scale=1.0):
    """Черепашка на задних лапках в беге, морда вправо (система 512x512)."""
    skin, dark = p["skin"], p["skin_dark"]
    shell, shell_light, belly, band = p["shell"], p["shell_light"], p["belly"], p["band"]

    g = f'<g transform="scale({scale})">'

    # хвост
    g += f'<path d="M148 330 L104 344 Q100 346 104 350 L148 358 Z" fill="{skin}"/>'
    # дальняя рука
    g += (f'<path d="M186 302 Q146 310 124 346" stroke="{skin}" stroke-width="24" '
          f'stroke-linecap="round" fill="none"/>')
    g += f'<circle cx="122" cy="348" r="14" fill="{skin}"/>'
    # дальняя нога
    g += (f'<path d="M200 346 Q170 390 158 418" stroke="{skin}" stroke-width="32" '
          f'stroke-linecap="round" fill="none"/>')
    g += f'<rect x="132" y="410" width="52" height="22" rx="11" fill="{skin}" ' \
         f'transform="rotate(-8 158 421)"/>'

    # панцирь
    rx, ry, cx, cy = 97 * shell_scale, 103 * shell_scale, 236, 264
    g += f'<ellipse cx="{cx}" cy="{cy}" rx="{rx:.0f}" ry="{ry:.0f}" fill="{shell}"/>'
    if not flat:
        g += (f'<ellipse cx="{cx}" cy="{cy}" rx="{rx:.0f}" ry="{ry:.0f}" fill="none" '
              f'stroke="{dark}" stroke-width="10" opacity=".5"/>')
        g += f'<ellipse cx="{cx}" cy="{cy + 10}" rx="{rx * 0.68:.0f}" ry="{ry * 0.66:.0f}" fill="{belly}"/>'
        g += (f'<path d="M{cx} {cy - 92} L{cx + 42} {cy - 58} L{cx + 29} {cy - 16} '
              f'L{cx - 29} {cy - 16} L{cx - 42} {cy - 58} Z" fill="{shell_light}" opacity=".95"/>')
        g += (f'<path d="M{cx - 63} {cy - 8} L{cx - 29} {cy - 10} L{cx - 35} {cy + 32} '
              f'L{cx - 59} {cy + 18} Z" fill="{shell_light}" opacity=".8"/>')
        g += (f'<path d="M{cx + 63} {cy - 8} L{cx + 29} {cy - 10} L{cx + 35} {cy + 32} '
              f'L{cx + 59} {cy + 18} Z" fill="{shell_light}" opacity=".8"/>')
        g += (f'<ellipse cx="{cx - 32}" cy="{cy - 58}" rx="24" ry="15" fill="#FFFFFF" '
              f'opacity=".18" transform="rotate(-28 {cx - 32} {cy - 58})"/>')

    # ближняя нога
    g += (f'<path d="M284 344 Q318 380 332 410" stroke="{skin}" stroke-width="32" '
          f'stroke-linecap="round" fill="none"/>')
    g += f'<rect x="312" y="408" width="54" height="22" rx="11" fill="{skin}" ' \
         f'transform="rotate(6 339 419)"/>'

    # шея и голова
    g += (f'<path d="M296 236 Q338 200 372 168" stroke="{skin}" stroke-width="42" '
          f'stroke-linecap="round" fill="none"/>')
    hx, hy = 398.0, 142.0
    hr = head_r * head_scale
    g += f'<circle cx="{hx}" cy="{hy}" r="{hr:.1f}" fill="{skin}"/>'

    if eye:
        ex, ey = hx + hr * 0.34, hy + hr * 0.04
        g += f'<circle cx="{ex:.1f}" cy="{ey:.1f}" r="{hr * 0.2:.1f}" fill="#FFFFFF"/>'
        g += f'<circle cx="{ex + hr * 0.07:.1f}" cy="{ey:.1f}" r="{hr * 0.11:.1f}" fill="#1B1B1B"/>'
        g += f'<circle cx="{ex + hr * 0.02:.1f}" cy="{ey - hr * 0.06:.1f}" r="{hr * 0.04:.1f}" fill="#FFFFFF"/>'
        g += (f'<circle cx="{hx + hr * 0.26:.1f}" cy="{hy + hr * 0.46:.1f}" r="{hr * 0.16:.1f}" '
              f'fill="#FFCC80" opacity=".5"/>')

    if mouth:
        mx, my = hx + hr * 0.24, hy + hr * 0.4
        g += (f'<path d="M{mx:.1f} {my:.1f} q{hr * 0.16:.1f} {hr * 0.2:.1f} {hr * 0.38:.1f} {-hr * 0.04:.1f}" '
              f'stroke="{dark}" stroke-width="{max(3.5, hr * 0.08):.1f}" fill="none" stroke-linecap="round"/>')

    # повязка: ширина = хорда головы
    dy_band = -hr * 0.42
    band_h = hr * 0.44
    half_chord = math.sqrt(max(hr * hr - dy_band * dy_band, 1.0)) + 2
    by = hy + dy_band - band_h / 2
    g += f'<g transform="rotate(-11 {hx} {hy + dy_band})">'
    g += (f'<rect x="{hx - half_chord:.1f}" y="{by:.1f}" width="{2 * half_chord:.1f}" '
          f'height="{band_h:.1f}" rx="{band_h / 2:.1f}" fill="{band}"/>')
    g += (f'<rect x="{hx - half_chord:.1f}" y="{by + band_h * 0.62:.1f}" width="{2 * half_chord:.1f}" '
          f'height="{band_h * 0.18:.1f}" fill="#FFFFFF" opacity=".3"/>')
    g += '</g>'
    kx, ky = hx - half_chord + 2, hy + dy_band - 2
    g += f'<circle cx="{kx:.1f}" cy="{ky:.1f}" r="{hr * 0.2:.1f}" fill="{band}"/>'
    g += (f'<path d="M{kx:.1f} {ky:.1f} q{-hr * 0.42:.1f} {-hr * 0.34:.1f} {-hr * 0.8:.1f} {-hr * 0.14:.1f}" '
          f'stroke="{band}" stroke-width="{hr * 0.17:.1f}" fill="none" stroke-linecap="round"/>')
    g += (f'<path d="M{kx:.1f} {ky + hr * 0.1:.1f} q{-hr * 0.4:.1f} {hr * 0.2:.1f} {-hr * 0.74:.1f} {hr * 0.4:.1f}" '
          f'stroke="{band}" stroke-width="{hr * 0.17:.1f}" fill="none" stroke-linecap="round"/>')

    # ближняя рука
    g += (f'<path d="M300 300 Q352 296 372 272" stroke="{skin}" stroke-width="26" '
          f'stroke-linecap="round" fill="none"/>')
    g += f'<circle cx="376" cy="268" r="15" fill="{skin}"/>'

    g += '</g>'
    return g



def big_head(p, hr=118.0, hx=330.0, hy=196.0):
    """Голова крупным планом + часть панциря — читается даже в 48 px."""
    skin, dark, band = p["skin"], p["skin_dark"], p["band"]
    shell, shell_light, belly = p["shell"], p["shell_light"], p["belly"]
    g = '<g>'

    # панцирь снизу-слева
    scx, scy, srx, sry = 176.0, 372.0, 152.0, 142.0
    g += f'<ellipse cx="{scx}" cy="{scy}" rx="{srx}" ry="{sry}" fill="{shell}"/>'
    g += (f'<ellipse cx="{scx}" cy="{scy}" rx="{srx}" ry="{sry}" fill="none" '
          f'stroke="{dark}" stroke-width="12" opacity=".5"/>')
    g += f'<ellipse cx="{scx}" cy="{scy + 8}" rx="{srx * 0.66:.0f}" ry="{sry * 0.64:.0f}" fill="{belly}"/>'
    g += (f'<path d="M{scx} {scy - 122:.0f} L{scx + 54:.0f} {scy - 78:.0f} L{scx + 38:.0f} {scy - 26:.0f} '
          f'L{scx - 38:.0f} {scy - 26:.0f} L{scx - 54:.0f} {scy - 78:.0f} Z" fill="{shell_light}" opacity=".95"/>')

    # шея
    g += (f'<path d="M{hx - hr * 0.55:.0f} {hy + hr * 0.45:.0f} Q{hx - hr * 0.95:.0f} {hy + hr * 1.0:.0f} '
          f'{hx - hr * 1.25:.0f} {hy + hr * 1.35:.0f}" stroke="{skin}" stroke-width="{hr * 0.6:.0f}" '
          f'stroke-linecap="round" fill="none"/>')

    # голова
    g += f'<circle cx="{hx}" cy="{hy}" r="{hr}" fill="{skin}"/>'
    ex, ey = hx + hr * 0.32, hy + hr * 0.02
    g += f'<circle cx="{ex:.0f}" cy="{ey:.0f}" r="{hr * 0.22:.0f}" fill="#FFFFFF"/>'
    g += f'<circle cx="{ex + hr * 0.08:.0f}" cy="{ey:.0f}" r="{hr * 0.12:.0f}" fill="#1B1B1B"/>'
    g += f'<circle cx="{ex + hr * 0.02:.0f}" cy="{ey - hr * 0.07:.0f}" r="{hr * 0.045:.0f}" fill="#FFFFFF"/>'
    g += (f'<circle cx="{hx + hr * 0.24:.0f}" cy="{hy + hr * 0.46:.0f}" r="{hr * 0.16:.0f}" '
          f'fill="#FFCC80" opacity=".5"/>')
    g += (f'<path d="M{hx + hr * 0.2:.0f} {hy + hr * 0.42:.0f} q{hr * 0.16:.0f} {hr * 0.22:.0f} '
          f'{hr * 0.4:.0f} {-0.03 * hr:.0f}" stroke="{dark}" stroke-width="{hr * 0.09:.0f}" '
          f'fill="none" stroke-linecap="round"/>')

    # повязка
    dy_band = -hr * 0.4
    band_h = hr * 0.46
    half_chord = math.sqrt(max(hr * hr - dy_band * dy_band, 1.0)) + 4
    by = hy + dy_band - band_h / 2
    g += f'<g transform="rotate(-10 {hx} {hy + dy_band})">'
    g += (f'<rect x="{hx - half_chord:.0f}" y="{by:.0f}" width="{2 * half_chord:.0f}" '
          f'height="{band_h:.0f}" rx="{band_h / 2:.0f}" fill="{band}"/>')
    g += (f'<rect x="{hx - half_chord:.0f}" y="{by + band_h * 0.62:.0f}" '
          f'width="{2 * half_chord:.0f}" height="{band_h * 0.18:.0f}" fill="#FFFFFF" opacity=".3"/>')
    g += '</g>'
    kx, ky = hx - half_chord + 4, hy + dy_band - 4
    g += f'<circle cx="{kx:.0f}" cy="{ky:.0f}" r="{hr * 0.21:.0f}" fill="{band}"/>'
    g += (f'<path d="M{kx:.0f} {ky:.0f} q{-hr * 0.45:.0f} {-hr * 0.34:.0f} {-hr * 0.86:.0f} '
          f'{-hr * 0.1:.0f}" stroke="{band}" stroke-width="{hr * 0.18:.0f}" fill="none" stroke-linecap="round"/>')
    g += (f'<path d="M{kx:.0f} {ky + hr * 0.12:.0f} q{-hr * 0.42:.0f} {hr * 0.22:.0f} '
          f'{-hr * 0.78:.0f} {hr * 0.44:.0f}" stroke="{band}" stroke-width="{hr * 0.18:.0f}" '
          f'fill="none" stroke-linecap="round"/>')
    g += '</g>'
    return g


def speed_lines(color="#FFFFFF", opacity=".5", width=15):
    return (f'<g stroke="{color}" stroke-opacity="{opacity}" stroke-linecap="round" '
            f'stroke-width="{width}">'
            '<line x1="60" y1="200" x2="130" y2="200"/>'
            '<line x1="34" y1="262" x2="104" y2="262"/>'
            '<line x1="66" y1="324" x2="126" y2="324"/>'
            '</g>')


def silhouette_radius(im: Image.Image, cx: float, cy: float) -> float:
    """Максимальное расстояние от (cx, cy) до непрозрачного пикселя.

    Считается по уменьшенной маске: точности хватает, а 512x512 перебор заметно медленнее.
    """
    alpha = im.split()[3].point(lambda a: 255 if a > 12 else 0)
    step = 2
    small = alpha.resize((CANVAS // step, CANVAS // step), Image.NEAREST)
    px = small.load()
    side = small.size[0]
    scale = CANVAS / side
    radius = 0.0
    for y in range(side):
        for x in range(side):
            if px[x, y] > 0:
                radius = max(radius, math.hypot((x + 0.5) * scale - cx, (y + 0.5) * scale - cy))
    return radius


def fg_svg(art: str, scale: float = 1.0) -> str:
    """Прозрачный слой адаптивной иконки: рисунок целиком вписан в безопасный круг 66dp.

    Масштаб считается по силуэту, а не по bounding box: рисунок с раскинутыми лапами
    заполняет круг полностью, и ни один пиксель не выходит за маску лаунчера.
    """
    tmp = os.path.join(OUT, "_tmp.svg")
    with open(tmp, "w") as fh:
        fh.write(f'<svg xmlns="http://www.w3.org/2000/svg" width="{CANVAS}" height="{CANVAS}" '
                 f'viewBox="0 0 {CANVAS} {CANVAS}">{art}</svg>')
    png = tmp.replace(".svg", ".png")
    subprocess.run(["rsvg-convert", "-w", str(CANVAS), "-h", str(CANVAS), tmp, "-o", png], check=True)

    im = Image.open(png).convert("RGBA")
    bbox = im.split()[3].point(lambda a: 255 if a > 12 else 0).getbbox()
    os.remove(tmp)
    os.remove(png)
    if bbox is None:
        bbox = (0, 0, CANVAS, CANVAS)

    bcx, bcy = (bbox[0] + bbox[2]) / 2, (bbox[1] + bbox[3]) / 2
    radius = silhouette_radius(im, bcx, bcy) or 1.0
    # 1 % запас: маска лаунчера не должна срезать даже сглаженный край
    target = CANVAS * SAFE_RADIUS_RATIO * SAFE_MARGIN * scale
    k = target / radius

    return (
        f'<svg xmlns="http://www.w3.org/2000/svg" width="{CANVAS}" height="{CANVAS}" '
        f'viewBox="0 0 {CANVAS} {CANVAS}">'
        f'<g transform="translate({CANVAS / 2},{CANVAS / 2}) scale({k:.4f}) '
        f'translate(-{bcx:.1f},-{bcy:.1f})">'
        f'{art}</g></svg>'
    )


def background(inner: str, gradient: tuple[str, str], direction="0,0;0.4,1") -> str:
    start, end = direction.split(";")
    x1, y1 = start.split(",")
    x2, y2 = end.split(",")
    return f'''<svg xmlns="http://www.w3.org/2000/svg" width="512" height="512" viewBox="0 0 512 512">
  <defs>
    <linearGradient id="g" x1="{x1}" y1="{y1}" x2="{x2}" y2="{y2}">
      <stop offset="0" stop-color="{gradient[0]}"/>
      <stop offset="1" stop-color="{gradient[1]}"/>
    </linearGradient>
  </defs>
  <rect width="512" height="512" fill="url(#g)"/>
  {inner}
</svg>'''


variants = []

# 1. Тёплый
variants.append(dict(
    name="01-warm", label="1. Тёплый",
    bg=background("", ("#FFE9C7", "#FFB74D")),
    fg=fg_svg(speed_lines() + turtle(palette())),
    flat_bg=None,
))

# 2. Эмблема
variants.append(dict(
    name="02-badge", label="2. Эмблема",
    bg=background(
        '<circle cx="256" cy="256" r="176" fill="none" stroke="#A5D6A7" '
        'stroke-opacity=".35" stroke-width="12"/>',
        ("#0E3B2C", "#15553E"), "0,0;1,1"),
    fg=fg_svg(
        turtle(palette(shell="#43A047", shell_light="#81C784", belly="#DCEDC8",
                       skin="#AED581", skin_dark="#558B2F", band="#FF7043")),
        scale=0.92),
    flat_bg=None,
))

# 3. Динамика
chevrons = ('<g stroke="#FFFFFF" stroke-opacity=".85" stroke-width="17" '
            'stroke-linecap="round" fill="none">'
            '<path d="M96 210 L54 262 L96 314"/>'
            '<path d="M152 210 L110 262 L152 314"/></g>')
variants.append(dict(
    name="03-dynamic", label="3. Динамика",
    bg=background("", ("#123D1B", "#5E9B33"), "0,1;1,0"),
    fg=fg_svg(
        chevrons + turtle(palette(shell="#12301B", shell_light="#1B4A28", belly="#1B4A28",
                                  skin="#12301B", skin_dark="#0D2414", band="#FFC107"),
                          flat=True, eye=False, mouth=False)),
    flat_bg=None,
))

# 4. Чиби
dots = ('<g opacity=".75"><circle cx="92" cy="108" r="24" fill="#FFFFFF"/>'
        '<circle cx="416" cy="92" r="15" fill="#FFFFFF"/>'
        '<circle cx="436" cy="392" r="21" fill="#FFFFFF"/>'
        '<circle cx="70" cy="352" r="12" fill="#FFFFFF"/></g>')
variants.append(dict(
    name="04-chibi", label="4. Чиби",
    bg=background(dots, ("#EEF9F0", "#B2DFDB"), "0,0;0.6,1"),
    fg=fg_svg(
        turtle(palette(shell="#558B2F", shell_light="#8BC34A", belly="#DCEDC8",
                       skin="#AED581", skin_dark="#558B2F", band="#EC407A"),
               head_scale=1.32, shell_scale=0.86),
        scale=0.98),
    flat_bg=None,
))


# 5. Голова
variants.append(dict(
    name="05-head", label="5. Голова",
    bg=background("", ("#0C3B3A", "#17706A"), "0,0;1,1"),
    fg=fg_svg(
        '<g stroke="#FFFFFF" stroke-opacity=".45" stroke-linecap="round" stroke-width="22">'
        '<line x1="60" y1="300" x2="150" y2="300"/>'
        '<line x1="40" y1="380" x2="130" y2="380"/></g>'
        + big_head(palette(shell="#2E7D32", shell_light="#4CAF50", belly="#C5E1A5",
                           skin="#8BC34A", skin_dark="#558B2F", band="#FF5252"))),
    flat_bg=None,
))

def render(svg: str, path: str, size: int = 512) -> None:
    svg_path = path.replace(".png", ".svg")
    with open(svg_path, "w") as fh:
        fh.write(svg)
    subprocess.run(["rsvg-convert", "-w", str(size), "-h", str(size), svg_path, "-o", path],
                   check=True)


def mask_launcher(im: Image.Image, radius_ratio: float = 0.5) -> Image.Image:
    """Превью того, что увидит лаунчер: центральные 72dp из 108dp под маской.

    Раньше маска накладывалась на весь canvas, поэтому превью «не замечало» обрезку,
    которую лаунчер делает по краям.
    """
    size = im.size[0]
    visible = int(round(size * ADAPTIVE_VISIBLE))
    offset = (size - visible) // 2
    crop = im.crop((offset, offset, offset + visible, offset + visible))

    mask = Image.new("L", (visible, visible), 0)
    draw = ImageDraw.Draw(mask)
    if radius_ratio >= 0.5:
        draw.ellipse((0, 0, visible - 1, visible - 1), fill=255)
    else:
        draw.rounded_rectangle((0, 0, visible - 1, visible - 1),
                               radius=int(visible * radius_ratio), fill=255)

    out = Image.new("RGBA", (visible, visible), (0, 0, 0, 0))
    out.paste(crop, (0, 0), mask)
    return out


for v in variants:
    base = os.path.join(OUT, v["name"])
    render(v["bg"], f"{base}-bg.png")
    render(v["fg"], f"{base}-fg.png")
    # итоговая композиция
    bg = Image.open(f"{base}-bg.png").convert("RGBA")
    fg = Image.open(f"{base}-fg.png").convert("RGBA")
    bg.alpha_composite(fg)
    bg.save(f"{base}.png")
    bg.convert("RGB").resize((512, 512), Image.LANCZOS).save(f"{base}_512.png")
    for size in (96, 48):
        bg.convert("RGB").resize((size, size), Image.LANCZOS).save(f"{base}_{size}.png")
    mask_launcher(bg, 0.5).save(f"{base}-circle.png")
    mask_launcher(bg, 0.28).save(f"{base}-squircle.png")

# ---------- контактный лист ----------
art, small, gap = 300, 130, 22
W = art + small * 2 + gap * 4
H = 4 * (art + 56) + gap * 2
sheet = Image.new("RGB", (W, H), "#F4F4F4")
draw = ImageDraw.Draw(sheet)
bold = ImageFont.truetype("/usr/share/fonts/TTF/arialbd.ttf", 26)
tiny = ImageFont.truetype("/usr/share/fonts/TTF/arial.ttf", 17)

for i, v in enumerate(variants):
    y = gap + i * (art + 56)
    pic = Image.open(os.path.join(OUT, f'{v["name"]}.png')).convert("RGBA").resize((art, art), Image.LANCZOS)
    sheet.paste(pic, (gap, y), pic)
    draw.text((gap + 4, y + art + 8), v["label"], fill="#1A1A1A", font=bold)

    for j, (suffix, caption) in enumerate((("circle", "круг"), ("squircle", "squircle"))):
        icon = Image.open(os.path.join(OUT, f'{v["name"]}-{suffix}.png')).convert("RGBA").resize((small, small), Image.LANCZOS)
        x = gap * 2 + art + j * (small + gap)
        sheet.paste(icon, (x, y), icon)
        draw.text((x + 2, y + small + 6), caption, fill="#666666", font=tiny)

    tiny_icon = Image.open(os.path.join(OUT, f'{v["name"]}_48.png')).convert("RGB")
    sheet.paste(tiny_icon, (gap * 2 + art, y + small + 32))
    draw.text((gap * 2 + art + 56, y + small + 38), "48 px", fill="#666666", font=tiny)

sheet.save(os.path.join(OUT, "contact-sheet.png"))
print("готово:", ", ".join(v["name"] for v in variants))
