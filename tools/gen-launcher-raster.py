"""Draw the launcher icons for the phones that cannot draw the adaptive one.

Android 8 and newer draw the adaptive icon: the vector background and foreground
in mipmap-anydpi-v26. Android 7 and older take the flat picture instead, so the
same mark is drawn here: the deep navy tile with the cobalt glow, and the rounded
T on top.

The geometry is the one in the vector drawables: a 108 by 108 canvas, the T from
x 32 to 76 and y 32.45 to 75.53, and the glow centred at 88, 104 with a radius of
130.
"""

import io
import os

from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "app", "src", "main", "res")

# the densities Android asks for, and the size of the tile in each of them
DENSITIES = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}

SCALE = 4  # drawn big, then made smaller, so the edges stay smooth

GLOW = (0x25, 0x4F, 0xC3)  # cobalt
NAVY = (0x1C, 0x28, 0x39)
DEEP = (0x12, 0x1A, 0x28)
MARK = (0x7E, 0xA6, 0xFF)  # the T

# the 108 by 108 canvas the vectors use
CANVAS = 108.0
GLOW_CENTER = (88.0, 104.0)
GLOW_RADIUS = 130.0

# the T, in canvas units
T_LEFT, T_RIGHT = 32.0, 76.0
T_TOP, T_BAR = 32.45, 43.73
T_CAP = 5.72
STEM_LEFT, STEM_RIGHT = 48.22, 59.77
STEM_BOTTOM = 69.78
STEM_CAP = (STEM_RIGHT - STEM_LEFT) / 2.0

# The adaptive icon is cut to the middle 72 of its 108 canvas, so the mark reads
# large there. The flat icon shows the whole canvas, so the mark is grown by the
# same 1.5 to look the same size on the home screen.
LEGACY_SCALE = 1.5


def grow(value):
    """Move a canvas value out from the middle, for the flat icon."""
    return CANVAS / 2.0 + (value - CANVAS / 2.0) * LEGACY_SCALE


def mix(a, b, t):
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3))


def background(size):
    """The tile: cobalt near the glow, then navy, then deep navy at the edges."""
    big = size * SCALE
    image = Image.new("RGB", (big, big))
    pixels = image.load()
    # the glow centre in canvas units, then in pixels of this tile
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

    left, right = px(grow(T_LEFT)), px(grow(T_RIGHT))
    top, bar = px(grow(T_TOP)), px(grow(T_BAR))
    cap = px(T_CAP) * LEGACY_SCALE
    # the top bar: flat bottom, rounded shoulders
    draw.rectangle([left, top + cap, right, bar], fill=255)
    draw.ellipse([left, top, left + 2 * cap, top + 2 * cap], fill=255)
    draw.ellipse([right - 2 * cap, top, right, top + 2 * cap], fill=255)
    # the stem: straight sides, rounded foot
    sl, sr = px(grow(STEM_LEFT)), px(grow(STEM_RIGHT))
    sb = px(grow(STEM_BOTTOM))
    foot = px(STEM_CAP) * LEGACY_SCALE
    draw.rectangle([sl, bar, sr, sb], fill=255)
    draw.ellipse([sl, sb - foot, sr, sb + foot], fill=255)

    image = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    tint = Image.new("RGBA", (big, big), MARK + (255,))
    image.paste(tint, (0, 0), mask)
    return image


def rounded_square(size, radius):
    mask = Image.new("L", (size, size), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, size - 1, size - 1], radius=radius, fill=255)
    return mask


def circle(size):
    mask = Image.new("L", (size, size), 0)
    ImageDraw.Draw(mask).ellipse([0, 0, size - 1, size - 1], fill=255)
    return mask


def draw_icon(size, round_shape, tile=None):
    """The flat icon: the tile with the mark on it, cut to its shape.

    The alpha stays. Outside the shape there is nothing to show, so those
    pixels must be see-through, or the tile reads as a black square on the
    phones that do not mask the icon themselves.
    """
    if tile is None:
        tile = background(size)
    tile = tile.convert("RGBA")
    tile.alpha_composite(mark(size))
    if round_shape:
        shape = circle(size * SCALE)
    else:
        shape = rounded_square(size * SCALE, int(size * SCALE * 0.22))
    out = Image.new("RGBA", tile.size, (0, 0, 0, 0))
    out.paste(tile, (0, 0), shape)
    return out.resize((size, size), Image.LANCZOS)


def save(image, path):
    image.save(path, "WEBP", lossless=True, quality=100, method=6)


def main():
    for density, size in DENSITIES.items():
        folder = os.path.join(RES, "mipmap-" + density)
        os.makedirs(folder, exist_ok=True)
        tile = background(size)
        save(draw_icon(size, False, tile), os.path.join(folder, "ic_launcher.webp"))
        save(draw_icon(size, True, tile), os.path.join(folder, "ic_launcher_round.webp"))
        print("mipmap-%s: %d px" % (density, size))


if __name__ == "__main__":
    main()
