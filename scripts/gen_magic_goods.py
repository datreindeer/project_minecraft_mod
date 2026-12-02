"""The first magic goods (people/MagicGoods.java): arcane dust, starfall shard, four gems, four runes. Writes the 16x16
textures (drawn here, deterministic), item models and item definitions, and lang. Any time before gen_block_items / gen_advancements.
Run: python scripts/gen_magic_goods.py
"""
import json
import math
from pathlib import Path

from PIL import Image

from box_paint import h, lerp, shade

ROOT = Path(__file__).resolve().parent.parent
A = ROOT / "src/main/resources/assets/mechanical"
M = "mechanical:"

GEMS = {  # name: (dark, mid, light), lang name
    "seers_eye": ((28, 52, 130), (70, 130, 235), (190, 225, 255)),
    "emberheart": ((120, 20, 16), (225, 70, 30), (255, 200, 110)),
    "dawnstone": ((190, 130, 40), (250, 205, 90), (255, 248, 200)),
    "nightglass": ((24, 16, 52), (84, 52, 140), (190, 150, 240)),
}
RUNES = {  # name: glow colour, glyph rows (7x7)
    "rune_of_flame": ((255, 150, 50), ["...#...", "..###..", ".#####.", ".#.#.#.", ".#####.", "..###..", "...#..."]),
    "rune_of_frost": ((140, 220, 255), ["#..#..#", ".#.#.#.", "..###..", "#######", "..###..", ".#.#.#.", "#..#..#"]),
    "rune_of_light": ((255, 240, 150), ["...#...", "#..#..#", ".#.#.#.", "..###..", "###.###", "..###..", "...#..."]),
    "rune_of_ward": ((170, 255, 160), ["#######", "#.....#", "#.###.#", "#.#.#.#", "#.###.#", "#.....#", "#######"]),
}
NAMES = {"arcane_dust": "Arcane Dust", "starfall_shard": "Starfall Shard", "seers_eye": "Seer's Eye", "emberheart": "Emberheart",
         "dawnstone": "Dawnstone", "nightglass": "Nightglass", "rune_of_flame": "Rune of Flame", "rune_of_frost": "Rune of Frost",
         "rune_of_light": "Rune of Light", "rune_of_ward": "Rune of Ward"}


def new():
    return Image.new("RGBA", (16, 16), (0, 0, 0, 0))


def arcane_dust():
    im = new()
    for y in range(16):
        for x in range(16):
            d = math.hypot((x - 7.5) / 6.5, (y - 10.5) / 3.6)  # a low heap
            if d < 1 - 0.18 * h(x, y, 1):
                t = h(x, y, 2)
                c = lerp((90, 60, 170), (190, 150, 255), t * 0.8 + (1 - d) * 0.4)
                im.putpixel((x, y), (*c, 255))
    for x, y in ((4, 6), (11, 5), (8, 3), (13, 8), (3, 9)):  # motes above
        im.putpixel((x, y), (235, 220, 255, 255))
    return im


def starfall_shard():
    im = new()
    rows = [(7, 8), (6, 9), (6, 9), (5, 10), (5, 10), (6, 9), (6, 9), (7, 8), (7, 8), (7, 8), (7, 8)]  # a spike pointing up
    for i, (x0, x1) in enumerate(rows):
        for x in range(x0, x1):
            f = (x - x0) / max(1, x1 - x0 - 1)
            c = lerp((60, 80, 170), (230, 240, 255), 0.25 + 0.6 * (1 - abs(f - 0.35)) * (1 - i / 14))
            im.putpixel((x, 2 + i), (*c, 255))
    for x, y in ((3, 4), (12, 3), (2, 10), (13, 11)):
        im.putpixel((x, y), (255, 255, 255, 255))
    return im


def gem(dark, mid, light):
    """A cut gem: faceted diamond outline, light upper-left, dark lower-right."""
    im = new()
    for y in range(16):
        for x in range(16):
            dx, dy = x - 7.5, y - 7.5
            if abs(dx) * 1.0 + abs(dy) * 0.95 <= 6.2:
                t = (dx + dy) / 12 + 0.5 + (h(x, y, 3) - 0.5) * 0.15
                c = lerp(light, mid, t * 2) if t < 0.5 else lerp(mid, dark, (t - 0.5) * 2)
                if abs(dx) + abs(dy) > 5.2:
                    c = shade(dark, 0.8)  # the rim
                im.putpixel((x, y), (*c, 255))
    for x, y in ((6, 5), (7, 4)):
        im.putpixel((x, y), (255, 255, 255, 255))
    return im


def rune(glow, glyph):
    im = new()
    for y in range(1, 15):
        for x in range(2, 14):
            c = lerp((92, 94, 104), (138, 140, 150), h(x, y, 4))
            if x in (2, 13) or y in (1, 14):
                c = shade(c, 0.7)
            im.putpixel((x, y), (*c, 255))
    for j, row in enumerate(glyph):
        for i, ch in enumerate(row):
            if ch == "#":
                im.putpixel((4 + i, 4 + j), (*glow, 255))
    return im


def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    pics = {"arcane_dust": arcane_dust(), "starfall_shard": starfall_shard()}
    pics.update({n: gem(*c) for n, c in GEMS.items()})
    pics.update({n: rune(*v) for n, v in RUNES.items()})
    for name, im in pics.items():
        (A / "textures/item").mkdir(parents=True, exist_ok=True)
        im.save(A / f"textures/item/{name}.png")
        write(A / f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": M + "item/" + name}})
        write(A / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": M + "item/" + name}})
    path = A / "lang/en_us.json"
    lang = json.loads(path.read_text(encoding="utf-8"))
    lang.update({f"item.mechanical.{k}": v for k, v in NAMES.items()})
    path.write_text(json.dumps(lang, indent=2, ensure_ascii=True) + "\n", encoding="utf-8")
    print("magic goods ok")
