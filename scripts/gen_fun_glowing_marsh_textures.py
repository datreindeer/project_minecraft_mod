"""Glowing Marsh textures (16x16): lantern mushroom stem, cap and gills, marsh_glowcap, glow sedge and the will-o'-wisp.
Run: python scripts/gen_fun_glowing_marsh_textures.py"""
import math
import random
from pathlib import Path

from PIL import Image

T = Path(__file__).resolve().parent.parent / "src/main/resources/assets/mechanical/textures"
rnd = random.Random(7)


def new():
    return Image.new("RGBA", (16, 16), (0, 0, 0, 0))


def put(im, x, y, c, a=255):
    if 0 <= x < 16 and 0 <= y < 16:
        im.putpixel((x, y), (*c, a))


def shade(c, k):
    return tuple(max(0, min(255, int(v * k))) for v in c)


def save(im, name, folder="block"):
    (T / folder).mkdir(parents=True, exist_ok=True)
    im.save(T / folder / f"{name}.png")


# stem: pale sea-green flesh in upright fibres, darker toward the edges of the 8 px post
im = new()
fibre = [rnd.uniform(0.85, 1.1) for _ in range(16)]
for x in range(16):
    for y in range(16):
        k = fibre[x] * (1 - 0.03 * abs(x - 7.5)) * rnd.uniform(0.95, 1.05)
        put(im, x, y, shade((168, 188, 170), k))
for _ in range(9):  # short teal veins
    x, y = rnd.randrange(4, 12), rnd.randrange(16)
    for i in range(rnd.randrange(2, 5)):
        put(im, x, (y + i) % 16, (96, 158, 150))
save(im, "lantern_mushroom_stem")

im = new()
for x in range(16):
    for y in range(16):
        d = math.hypot(x - 7.5, y - 7.5)
        put(im, x, y, shade((176, 196, 176), (0.8 if int(d) % 2 else 1.0) * rnd.uniform(0.94, 1.04)))
save(im, "lantern_mushroom_stem_top")

# cap: deep violet-blue with soft mottling; the glow layer is a few cyan spots with a dimmer ring
base, glow = new(), new()
for x in range(16):
    for y in range(16):
        k = 1 + 0.12 * math.sin((x + 2 * y) * math.pi / 8) + rnd.uniform(-0.08, 0.08)
        put(base, x, y, shade((64, 52, 108), k))
for cx, cy, r in ((3, 3, 2), (11, 2, 1), (8, 8, 2), (13, 11, 2), (3, 12, 1)):
    for x in range(cx - r, cx + r + 1):
        for y in range(cy - r, cy + r + 1):
            d = math.hypot(x - cx, y - cy)
            if d <= r:
                c = (206, 255, 244) if d < r * 0.6 else (86, 214, 214)
                put(base, x % 16, y % 16, c)
                put(glow, x % 16, y % 16, c)
save(base, "lantern_mushroom_cap")
save(glow, "lantern_mushroom_cap_glow")

# gills: thin hanging threads with amber drops like little lanterns
im = new()
for x, length in ((1, 8), (4, 13), (6, 6), (9, 11), (12, 15), (14, 7)):
    for y in range(length):
        put(im, x, y, shade((110, 190, 176), 1 - y * 0.02))
    for dx, dy, c in ((0, 0, (255, 236, 160)), (0, 1, (255, 196, 90)), (-1, 0, (232, 150, 62)), (1, 0, (232, 150, 62))):
        put(im, x + dx, length - 1 + dy, c)
save(im, "lantern_gills")

# marsh_glowcap: three little glowing mushrooms
im = new()
for cx, top, r in ((4, 9, 2), (10, 6, 3), (13, 12, 1)):
    for y in range(top + 1, 16):
        put(im, cx, y, (190, 214, 200))
    for x in range(cx - r, cx + r + 1):
        put(im, x, top, (64, 176, 190))
        if abs(x - cx) < r:
            put(im, x, top - 1, (110, 226, 220))
    put(im, cx, top - 2, (110, 226, 220))
    put(im, cx - (r > 1), top - 1, (222, 255, 246))
save(im, "marsh_glowcap")

# glow sedge: grey blades (tinted by the season), and the seed tips on their own glowing layer
blades, tips, item = new(), new(), new()
for root, height, lean in ((3, 9, -2), (5, 13, -1), (7, 11, 0), (8, 14, 1), (10, 10, 2), (12, 12, 2), (6, 7, -3), (11, 6, 3)):
    for i in range(height):
        t = i / height
        x = round(root + lean * t * t)
        put(blades, x, 15 - i, shade((170, 170, 170), 0.7 + 0.45 * t))
    if height >= 10:
        x, y = round(root + lean), 15 - height
        put(tips, x, y, (246, 255, 168))
        put(tips, x, y + 1, (190, 232, 96))
for x in range(16):
    for y in range(16):
        r, g, b, a = blades.getpixel((x, y))
        if a:
            put(item, x, y, (r * 100 // 255, g * 160 // 255, b * 90 // 255))
item.alpha_composite(tips)
save(blades, "glow_sedge")
save(tips, "glow_sedge_tips")
save(item, "glow_sedge_item")

# will-o'-wisp: a white-hot core in a soft cyan halo
im = new()
for x in range(16):
    for y in range(16):
        d = math.hypot(x - 7.5, y - 7.5) / 7.5
        if d < 1:
            core = max(0.0, 1 - d / 0.45)
            put(im, x, y, (int(120 + 135 * core), 255, int(225 + 30 * core)), int(255 * min(1.0, (1 - d) ** 1.6 + core)))
save(im, "will_o_wisp", "particle")
print("glowing marsh textures ok")
