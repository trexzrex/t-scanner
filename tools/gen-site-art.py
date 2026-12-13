"""Draw the pictures the landing page needs: the app icon and the share card.

The app mark is the one in the app: a rounded cobalt T on a deep navy tile,
with the glow at the bottom right. The share card (1200 by 630) puts that mark
and the name on the same tile, so the link preview looks like the app.

Usage: python tools/gen-site-art.py
"""

import io
import os

from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "site", "assets")

GLOW = (0x25, 0x4F, 0xC3)  # cobalt
NAVY = (0x1C, 0x28, 0x39)
DEEP = (0x12, 0x1A, 0x28)
MARK = (0x7E, 0xA6, 0xFF)  # the T
PAPER = (0xF4, 0xF6, 0xFA)
WHITE = (0xFF, 0xFF, 0xFF)

CANVAS = 108.0
GLOW_CENTER = (88.0, 104.0)
GLOW_RADIUS = 130.0

T_LEFT, T_RIGHT = 32.0, 76.0
T_TOP, T_BAR = 32.45, 43.73
T_CAP = 5.72
STEM_LEFT, STEM_RIGHT = 48.22, 59.77
STEM_BOTTOM = 69.78
STEM_CAP = (STEM_RIGHT - STEM_LEFT) / 2.0

SCALE = 4  # drawn big, then made smaller, so the edges stay smooth


def mix(a, b, t):
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3))


def background(size):
    """The tile: cobalt near the glow, then navy, then deep navy at the edges."""
    big = size * SCALE
    image = Image.new("RGB", (big, big))
    pixels = image.load()
    cx = GLOW_CENTER[0] / CANVAS * big
    cy = GLOW_CENTER[1] / CANVAS * big
    radius = GLOW_RADIUS / CANVAS * big
    for y in range(big):
        for x in range(big):
            d = ((x - cx) ** 2 + (y - cy) ** 2) ** 0.5 / radius
            if d <= 0.5:
                pixels[x, y] = mix(GLOW, NAVY, d / 0.5)
            elif d <= 1.0:
                pixels[x, y] = mix(NAVY, DEEP, (d - 0.5) / 0.5)
            else:
                pixels[x, y] = DEEP
    return image


def mark(size):
    """The T, drawn on a transparent tile of the same size."""
    big = size * SCALE
    mask = Image.new("L", (big, big), 0)
    draw = ImageDraw.Draw(mask)

    def px(value):
        return value / CANVAS * big

    left, right = px(T_LEFT), px(T_RIGHT)
    top, bar = px(T_TOP), px(T_BAR)
    cap = px(T_CAP)
    draw.rectangle([left, top + cap, right, bar], fill=255)
    draw.ellipse([left, top, left + 2 * cap, top + 2 * cap], fill=255)
    draw.ellipse([right - 2 * cap, top, right, top + 2 * cap], fill=255)
    sl, sr = px(STEM_LEFT), px(STEM_RIGHT)
    sb = px(STEM_BOTTOM)
    foot = px(STEM_CAP)
    draw.rectangle([sl, bar, sr, sb], fill=255)
    draw.ellipse([sl, sb - foot, sr, sb + foot], fill=255)

    image = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    tint = Image.new("RGBA", (big, big), MARK + (255,))
    image.paste(tint, (0, 0), mask)
    return image


def app_icon(size):
    """The square icon, with the mark on the tile."""
    tile = background(size).convert("RGBA")
    tile.alpha_composite(mark(size))
    mask = Image.new("L", (size * SCALE, size * SCALE), 0)
    ImageDraw.Draw(mask).rounded_rectangle(
        [0, 0, size * SCALE - 1, size * SCALE - 1], radius=int(size * SCALE * 0.22), fill=255
    )
    out = Image.new("RGBA", tile.size, (0, 0, 0, 0))
    out.paste(tile, (0, 0), mask)
    return out.resize((size, size), Image.LANCZOS)


def font(size, bold=False):
    """A font from Windows, so the card can carry the name."""
    name = "arialbd.ttf" if bold else "arial.ttf"
    path = os.path.join(os.environ.get("WINDIR", r"C:\Windows"), "Fonts", name)
    if not os.path.exists(path):
        path = os.path.join(os.environ.get("WINDIR", r"C:\Windows"), "Fonts", "segoeui.ttf")
    return ImageFont.truetype(path, size)


def share_card():
    """The link preview: the mark, the name, and the one line that says it all."""
    width, height = 1200, 630
    tile = background(width).convert("RGBA")
    tile.alpha_composite(mark(width))
    out = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    out.paste(tile, (0, 0))

    draw = ImageDraw.Draw(out)
    # a soft dark veil on the left, so the words stay readable over the glow
    veil = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    vd = ImageDraw.Draw(veil)
    for x in range(width):
        t = max(0.0, 1.0 - x / (width * 0.75))
        vd.line([(x, 0), (x, height)], fill=NAVY + (int(190 * t),))
    out.alpha_composite(veil.filter(ImageFilter.GaussianBlur(40)))

    draw = ImageDraw.Draw(out)
    # the mark in the corner, as a small rounded tile
    icon = app_icon(112)
    out.alpha_composite(icon, (72, 72))
    draw = ImageDraw.Draw(out)
    draw.text((228, 88), "T-Scanner", font=font(64, bold=True), fill=WHITE)
    draw.text((228, 168), "38 alat PDF dan pemindai dokumen", font=font(30), fill=(0xCF, 0xDD, 0xF5))

    draw.text((72, 330), "Pindai. Gabung. Pisah.", font=font(58, bold=True), fill=WHITE)
    draw.text((72, 404), "Tanda tangani. Kompres.", font=font(58, bold=True), fill=WHITE)
    draw.text((72, 486), "Semua di perangkat Anda.", font=font(58, bold=True), fill=MARK)

    # the three promises, as small pills
    labels = ["Tanpa iklan", "Tanpa akun", "Berjalan offline"]
    x = 72
    for label in labels:
        f = font(26)
        box = draw.textbbox((0, 0), label, font=f)
        w = box[2] - box[0]
        draw.rounded_rectangle([x, 556, x + w + 44, 606], radius=25, fill=NAVY + (140,), outline=(0x7E, 0xA6, 0xFF, 120))
        draw.text((x + 22, 566), label, font=f, fill=(0xE6, 0xEE, 0xFA))
        x += w + 44 + 16
    return out.convert("RGB")


def main():
    os.makedirs(OUT, exist_ok=True)
    icon = app_icon(512)
    icon.save(os.path.join(OUT, "icon-512.png"))
    print("icon-512.png 512x512")
    icon.resize((192, 192), Image.LANCZOS).save(os.path.join(OUT, "icon-192.png"))
    print("icon-192.png 192x192")
    card = share_card()
    card.save(os.path.join(OUT, "share-card.png"), "PNG", optimize=True)
    print("share-card.png %dx%d" % card.size)


if __name__ == "__main__":
    main()
