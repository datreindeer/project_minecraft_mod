"""Elder Bark and Mossy Elder Bark, 16x16, tileable. Run: python scripts/gen_fun_elder_grove_textures.py"""
import math
import random
from pathlib import Path

from PIL import Image

OUT = Path(__file__).resolve().parent.parent / "src/main/resources/assets/mechanical/textures/block"
BARK = [(33, 25, 19), (52, 40, 29), (68, 53, 38), (82, 65, 47), (97, 79, 57), (115, 96, 70)]
MOSS = [(52, 74, 30), (70, 98, 36), (90, 120, 44), (116, 142, 56)]


def bark():
    rnd = random.Random(41)
    img = Image.new("RGB", (16, 16))
    furrows = [(1, 0.0), (6, 2.1), (11, 4.0)]  # x, phase: deep wandering cracks, periodic in y
    for y in range(16):
        xs = sorted((x + round(1.2 * math.sin(y * math.pi / 8 + ph))) % 16 for x, ph in furrows)
        for x in range(16):
            d = min(((x - f) % 16 for f in xs))  # distance right of the nearest furrow
            left = min(((f - x) % 16 for f in xs))
            if d == 0:
                c = 0
            elif d == 1:
                c = 4  # lit edge of the plate
            elif left == 1:
                c = 1  # shaded edge
            else:
                c = 2 + (rnd.random() < 0.4) + (rnd.random() < 0.08) * 2
            img.putpixel((x, y), BARK[min(5, c)])
    # short cross cracks break the plates up
    for x, y, n in ((3, 4, 3), (8, 12, 2), (13, 7, 3), (8, 1, 2)):
        for i in range(n):
            img.putpixel(((x + i) % 16, y), BARK[1])
            img.putpixel(((x + i) % 16, (y + 1) % 16), BARK[4])
    return img


def mossy():
    rnd = random.Random(7)
    img = bark()
    for _ in range(11):
        cx, cy, r = rnd.randrange(16), rnd.randrange(16), rnd.choice((1.2, 1.8, 2.5))
        for dx in range(-3, 4):
            for dy in range(-3, 4):
                if math.hypot(dx, dy) <= r and rnd.random() < 0.85:
                    shade = 2 - (dy > 0) + (dy < 0 and rnd.random() < 0.5)
                    img.putpixel(((cx + dx) % 16, (cy + dy) % 16), MOSS[max(0, min(3, shade - (rnd.random() < 0.2)))])
    return img


OUT.mkdir(parents=True, exist_ok=True)
bark().save(OUT / "elder_bark.png")
mossy().save(OUT / "mossy_elder_bark.png")
print("elder bark textures ok")
