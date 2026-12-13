from PIL import Image, ImageDraw, ImageFont, ImageFilter

W, H = 1280, 640
FONT = r"C:\dev\proyekpdf\app\src\main\res\font"
PLAY = r"C:\dev\proyekpdf\store-screenshots\play"

def font(name, size):
    return ImageFont.truetype(f"{FONT}\\{name}", size)

semibold = lambda s: font("poppins_semibold.ttf", s)
medium = lambda s: font("poppins_medium.ttf", s)
regular = lambda s: font("poppins_regular.ttf", s)

# Cobalt gradient background, paper-dark to ink.
img = Image.new("RGB", (W, H))
px = img.load()
c1 = (37, 79, 195)    # #254FC3
c2 = (18, 26, 40)     # #121A28
for y in range(H):
    for x in range(W):
        t = (x / W * 0.45) + (y / H * 0.55)
        t = t ** 1.15
        px[x, y] = tuple(int(c1[i] + (c2[i] - c1[i]) * t) for i in range(3))

d = ImageDraw.Draw(img, "RGBA")

# Subtle rings, echoing the launcher.
for r in (330, 430, 540):
    d.ellipse([W - r - 40, H // 2 - r, W + r - 40, H // 2 + r], outline=(255, 255, 255, 12), width=2)

# Soft cobalt glow behind the phones.
glow = Image.new("RGBA", (W, H), (0, 0, 0, 0))
gd = ImageDraw.Draw(glow)
gd.ellipse([690, 40, 1330, 640], fill=(126, 166, 255, 60))
glow = glow.filter(ImageFilter.GaussianBlur(90))
img = Image.alpha_composite(img.convert("RGBA"), glow)
d = ImageDraw.Draw(img, "RGBA")

X = 78

# Logo: white rounded square with a cobalt T.
d.rounded_rectangle([X, 96, X + 84, 180], radius=22, fill=(255, 255, 255, 255))
cx = X + 42
d.rounded_rectangle([cx - 7, 118, cx + 7, 162], radius=7, fill=(37, 79, 195, 255))
d.rounded_rectangle([cx - 21, 118, cx + 21, 132], radius=7, fill=(37, 79, 195, 255))

# Eyebrow.
d.text((X + 108, 122), "T-SCANNER  ·  ANDROID", font=semibold(22), fill=(255, 255, 255, 200))

# Headline, sized to fit the text column.
def fit(text, family, start, maxw):
    size = start
    while size > 20 and d.textlength(text, font=family(size)) > maxw:
        size -= 2
    return family(size)

COL = 520
h1 = fit("38 PDF tools.", semibold, 74, COL)
d.text((X, 214), "38 PDF", font=h1, fill=(255, 255, 255, 255))
w1 = d.textlength("38 PDF ", font=h1)
d.text((X + w1, 214), "tools.", font=h1, fill=(255, 255, 255, 255))

h2 = fit("One free app.", semibold, 74, COL)
d.text((X, 214 + 92), "One ", font=h2, fill=(255, 255, 255, 255))
w2 = d.textlength("One ", font=h2)
d.text((X + w2, 214 + 92), "free", font=h2, fill=(126, 166, 255, 255))
w3 = d.textlength("One free", font=h2)
d.text((X + w3, 214 + 92), " app.", font=h2, fill=(255, 255, 255, 255))

# Subline.
sub = regular(26)
lines = ["Scan, merge, sign and compress — all on your", "phone. No ads, no sign-up, no tracking."]
for i, line in enumerate(lines):
    d.text((X, 438 + i * 40), line, font=sub, fill=(255, 255, 255, 190))

# Chips.
chips = ["No ads", "Works offline", "No sign-up"]
cx2 = X
cf = medium(21)
for c in chips:
    tw = d.textlength(c, font=cf)
    d.rounded_rectangle([cx2, 540, cx2 + tw + 40, 584], radius=22, outline=(255, 255, 255, 90), width=2)
    d.text((cx2 + 20, 552), c, font=cf, fill=(255, 255, 255, 230))
    cx2 += tw + 52

# Phones.
def phone(path, height):
    im = Image.open(path).convert("RGBA")
    w = round(im.width * height / im.height)
    im = im.resize((w, height), Image.LANCZOS)
    mask = Image.new("L", im.size, 0)
    md = ImageDraw.Draw(mask)
    md.rounded_rectangle([0, 0, im.width - 1, im.height - 1], radius=40, fill=255)
    out = Image.new("RGBA", im.size, (0, 0, 0, 0))
    out.paste(im, (0, 0), mask)
    return out

shots = [
    (f"{PLAY}\\01-home.png", 470, 700, 118),
    (f"{PLAY}\\03-tool-merge.png", 470, 880, 96),
    (f"{PLAY}\\02-scanner.png", 470, 1060, 118),
]

for path, hgt, x, y in shots:
    p = phone(path, hgt)
    # Shadow.
    sh = Image.new("RGBA", (p.width + 80, p.height + 80), (0, 0, 0, 0))
    sd = ImageDraw.Draw(sh)
    sd.rounded_rectangle([40, 48, 40 + p.width, 48 + p.height], radius=44, fill=(4, 10, 24, 150))
    sh = sh.filter(ImageFilter.GaussianBlur(22))
    img.alpha_composite(sh, (x - 40, y - 40))
    img.alpha_composite(p, (x, y))

img.convert("RGB").save(f"{PLAY}\\feature-graphic.png", optimize=True)
print("wrote feature-graphic.png", img.size)
