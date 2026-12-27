#!/usr/bin/env python3
"""Generates ZeroChat's launcher icons and the original doodle chat wallpaper.

usage: make_assets.py <logo.png> <path to app/src/main/res>
Requires Pillow. The wallpaper is drawn from scratch here; no third-party artwork is used.
"""
import math, random, sys
from pathlib import Path
from PIL import Image, ImageChops, ImageDraw

logo_path, res = Path(sys.argv[1]), Path(sys.argv[2])

# ---------- launcher icon: white mark on black ----------
src = Image.open(logo_path).convert("RGBA")
flat = Image.new("RGBA", src.size, "white")
flat.alpha_composite(src)
mask = ImageChops.invert(flat.convert("L"))          # dark strokes -> opaque
mask = mask.crop(mask.point(lambda v: 255 if v > 40 else 0).getbbox())


def mark(size, frac, colour="white"):
    big = size * 4
    w, h = mask.size
    k = big * frac / max(w, h)
    m = mask.resize((round(w * k), round(h * k)), Image.LANCZOS)
    m = m.point(lambda v: max(0, min(255, (v - 96) * 4)))  # crisp edges after upscaling
    out = Image.new("L", (big, big), 0)
    out.paste(m, ((big - m.width) // 2, (big - m.height) // 2))
    out = out.resize((size, size), Image.LANCZOS)
    img = Image.new("RGBA", (size, size), colour)
    img.putalpha(out)
    return img


def tile(size, round_):
    big = size * 4
    m = Image.new("L", (big, big), 0)
    r = big / 2 if round_ else big * 0.22
    ImageDraw.Draw(m).rounded_rectangle((0, 0, big - 1, big - 1), r, fill=255)
    base = Image.new("RGBA", (size, size), "black")
    base.putalpha(m.resize((size, size), Image.LANCZOS))
    base.alpha_composite(mark(size, 0.62))
    return base


for d, k in dict(ldpi=.75, mdpi=1, hdpi=1.5, xhdpi=2, xxhdpi=3, xxxhdpi=4).items():
    out = res / f"mipmap-{d}"
    tile(round(48 * k), False).save(out / "ic_launcher_lastchat.png")
    tile(round(48 * k), True).save(out / "ic_launcher_lastchat_round.png")
    if d != "ldpi":
        mark(round(108 * k), 0.46).save(out / "ic_launcher_lastchat_foreground.png")
nod = res / "drawable-nodpi"
nod.mkdir(exist_ok=True)
mark(512, 0.9).save(nod / "zero_mark.png")
for name in ("ic_launcher-web.png", "playstore-icon.png"):
    full = Image.new("RGBA", (512, 512), "black")
    full.alpha_composite(mark(512, 0.62))
    full.convert("RGB").save(res / name)

# ---------- doodle wallpaper: seamless alpha tile, tinted at runtime ----------
random.seed(11)
SS, W, H = 3, 1080, 1440
STROKE = 3.0
img = Image.new("L", (W * SS, H * SS), 0)
drw = ImageDraw.Draw(img)


def circ(cx, cy, r, a0=0, a1=360, ry=None, n=40):
    ry = r if ry is None else ry
    return [(cx + r * math.cos(math.radians(a0 + (a1 - a0) * i / n)),
             cy + ry * math.sin(math.radians(a0 + (a1 - a0) * i / n))) for i in range(n + 1)]


def poly(*p): return list(p)


def shut(*p): return list(p) + [p[0]]


def rrect(x0, y0, x1, y1, r):
    return (circ(x0 + r, y0 + r, r, 180, 270, n=8) + circ(x1 - r, y0 + r, r, 270, 360, n=8) +
            circ(x1 - r, y1 - r, r, 0, 90, n=8) + circ(x0 + r, y1 - r, r, 90, 180, n=8) + [(x0, y0 + r)])


def star(n, ro, ri):
    pts = [((ro if i % 2 == 0 else ri) * math.sin(math.pi * i / n),
            -(ro if i % 2 == 0 else ri) * math.cos(math.pi * i / n)) for i in range(2 * n)]
    return pts + [pts[0]]


def petal(a, r0, r1, w):
    out = []
    for s in (1, -1):
        seg = [(r0 + (r1 - r0) * t / 14, s * w * math.sin(math.pi * t / 14)) for t in range(15)]
        out += seg if s == 1 else seg[::-1]
    c, s = math.cos(a), math.sin(a)
    return [(x * c - y * s, x * s + y * c) for x, y in out]


# every doodle lives in a roughly [-50, 50] box
D = [
    [circ(0, 0, 44), circ(-15, -10, 7, 180, 360), circ(15, -10, 7, 180, 360), circ(0, 6, 24, 0, 180), poly((-24, 6), (24, 6))],
    [petal(i * math.pi / 4, 9, 50, 8) for i in range(8)] + [circ(0, 0, 7)],
    [rrect(-44, -14, 44, 44, 10), circ(0, 14, 17), circ(0, 14, 8), poly((-18, -14), (-11, -28), (11, -28), (18, -14))],
    [circ(0, 0, 44), circ(0, 0, 18, ry=44), poly((-44, 0), (44, 0)), circ(0, -58, 52, 48, 132), circ(0, 58, 52, 228, 312)],
    [shut((-8, -48), (18, -48), (4, -12), (26, -12), (-16, 48), (-4, 4), (-26, 4))],
    [rrect(-32, -46, 32, 46, 9), rrect(-24, -34, 24, 28, 3), circ(0, 37, 4)],
    [rrect(-34, -8, 34, 44, 8), circ(0, -10, 21, 180, 360), circ(0, 14, 6), poly((0, 20), (0, 30))],
    [circ(-22, 34, 12), circ(28, 26, 12), poly((-10, 34), (-10, -34), (40, -44), (40, 26)), poly((-10, -18), (40, -28))],
    [[(2.7 * 16 * math.sin(t) ** 3, -2.7 * (13 * math.cos(t) - 5 * math.cos(2 * t) - 2 * math.cos(3 * t) - math.cos(4 * t)))
      for t in (2 * math.pi * i / 48 for i in range(49))]],
    [rrect(-34, -14, 22, 42, 10), circ(24, 12, 13, -90, 90), circ(-18, -30, 7, 90, 270), circ(-18, -44, 7, -90, 90), circ(4, -30, 7, 90, 270), circ(4, -44, 7, -90, 90)],
    [star(5, 48, 21)],
    [circ(-20, 8, 20, 90, 270), circ(-4, -10, 22, 190, 350), circ(24, 8, 20, 270, 450), poly((-20, 28), (24, 28))],
    [shut((-48, -4), (48, -44), (12, 44), (-4, 12)), poly((-4, 12), (48, -44))],
    [circ(0, -14, 30, 140, 400), poly((-23, 6), (-12, 24)), poly((23, 6), (12, 24)), rrect(-12, 24, 12, 44, 5), poly((-12, 33), (12, 33)), poly((-10, -8), (0, 4), (10, -8))],
    [circ(-14, 26, 21), circ(-14, 26, 6), poly((2, 12), (38, -26)), rrect(26, -48, 48, -26, 4), poly((-4, 7), (28, -28))],
    [shut((-44, 44), (-30, -14), (-4, -14), (-18, 44)), shut((-36, -14), (0, -48), (6, -14)), poly((-33, 0), (-8, 0)), poly((-38, 22), (-12, 22))],
    [circ(0, 4, 40, ry=36), circ(0, 4, 22, ry=36), poly((0, -32), (4, -46), (14, -50)), circ(0, 4, 8, ry=36)],
    [shut((0, -50), (18, -20), (18, 24), (-18, 24), (-18, -20)), circ(0, -8, 8), poly((-18, 4), (-34, 32), (-18, 24)), poly((18, 4), (34, 32), (18, 24)), poly((-8, 30), (0, 48), (8, 30))],
    [rrect(-46, -30, 46, 30, 12), poly((-30, 0), (-14, 0)), poly((-22, -8), (-22, 8)), circ(18, 7, 5), circ(31, -7, 5)],
    [circ(0, -6, 44, 180, 360, ry=38), poly((-44, -6), (44, -6)), poly((0, -6), (0, 36)), circ(8, 36, 8, 0, 180), poly((0, -44), (0, -50)), circ(0, -6, 18, 180, 360, ry=38)],
    [rrect(-24, -44, 24, 20, 22), poly((-6, 20), (-6, 46), (6, 46), (6, 20)), poly((-10, -18), (-4, -12)), poly((10, -18), (4, -12)), circ(0, -4, 8, 0, 180)],
    [poly((-46, 38), (-8, -34), (8, -34), (46, 38), (-46, 38)), circ(-8, 14, 6), circ(14, 22, 5), circ(4, -8, 5)],
    [rrect(-46, -28, 46, 34, 6), poly((-46, -22), (0, 10), (46, -22))],
    [circ(0, 0, 42), circ(0, 0, 32), poly((0, -20), (0, 0), (14, 10))],
    [shut((-40, -34), (40, -34), (40, 18), (-10, 18), (-28, 38), (-28, 18), (-40, 18)), poly((-24, -16), (24, -16)), poly((-24, 0), (10, 0))],
    [circ(0, 0, 14), circ(0, 0, 48, 200, 520, ry=15)] ,
    [poly((-30, 44), (-30, -10)), poly((0, 44), (0, -44)), poly((30, 44), (30, -24)), poly((-30, 20), (0, 28)), poly((0, 6), (30, 14)), circ(-30, -20, 10), circ(30, -34, 10)],
    [circ(-4, 0, 40, 40, 320), circ(12, 0, 32, 62, 298)],
    [rrect(-46, -12, 46, 12, 11), poly((-20, -12), (-20, 0)), poly((0, -12), (0, 4)), poly((20, -12), (20, 0))],
    [shut((-38, -20), (38, -20), (28, 44), (-28, 44)), poly((-38, -20), (-26, -38), (26, -38), (38, -20)), poly((-20, -4), (-16, 30)), poly((20, -4), (16, 30)), poly((0, -4), (0, 30))],
    [circ(0, 10, 36, ry=30), shut((-32, -4), (-34, -40), (-10, -20)), shut((32, -4), (34, -40), (10, -20)), circ(-12, 6, 3), circ(12, 6, 3), poly((-5, 18), (0, 22), (5, 18)), poly((-24, 16), (-46, 12)), poly((24, 16), (46, 12))],
    [shut((-46, 8), (-20, -20), (26, -20), (46, 8)), poly((-46, 8), (0, 46), (46, 8)), poly((-20, -20), (-10, 8), (0, 46)), poly((26, -20), (12, 8), (0, 46))],
]
SMALL = [
    [circ(0, 0, 9)], [circ(0, 0, 6)], [circ(0, 0, 12)],
    [[(0, -18), (4, -4), (18, 0), (4, 4), (0, 18), (-4, 4), (-18, 0), (-4, -4), (0, -18)]],
    [rrect(-18, -6, 18, 6, 6)], [shut((-9, -9), (9, -9), (9, 9), (-9, 9))],
    [poly((-10, -10), (10, 10)), poly((10, -10), (-10, 10))],
]


def put(shape, cx, cy, ang, k):
    c, s = math.cos(ang), math.sin(ang)
    for ox in (-W, 0, W):
        for oy in (-H, 0, H):
            if not (-90 < cx + ox < W + 90 and -90 < cy + oy < H + 90):
                continue
            for line in shape:
                pts = [((cx + ox + k * (x * c - y * s)) * SS, (cy + oy + k * (x * s + y * c)) * SS) for x, y in line]
                drw.line(pts, fill=255, width=round(STROKE * SS), joint="curve")
                r = STROKE * SS / 2
                for x, y in (pts[0], pts[-1]):
                    drw.ellipse((x - r, y - r, x + r, y + r), fill=255)


def gap(a, b):
    dx, dy = abs(a[0] - b[0]), abs(a[1] - b[1])
    return math.hypot(min(dx, W - dx), min(dy, H - dy))


placed, bag = [], []
for _ in range(60000):
    k = random.uniform(.92, 1.25)
    p = (random.random() * W, random.random() * H, 52 * k)
    if all(gap(p, q) > (p[2] + q[2]) * .98 for q in placed):
        if not bag:
            bag = random.sample(range(len(D)), len(D))
        put(D[bag.pop()], p[0], p[1], random.uniform(-.5, .5), k)
        placed.append(p)
for _ in range(40000):
    p = (random.random() * W, random.random() * H, 15)
    if all(gap(p, q) > (p[2] + q[2]) * .98 for q in placed):
        put(random.choice(SMALL), p[0], p[1], random.uniform(-.6, .6), 1)
        placed.append(p)
a = img.resize((W, H), Image.LANCZOS)
out = Image.new("LA", (W, H), 255)
out.putalpha(a)
out.convert("RGBA").save(nod / "zero_wallpaper.webp", lossless=True)
print("doodles", len(placed))
