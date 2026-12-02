"""The Meteor Crater (worldgen/MeteorCrater.java, docs/wizard-quest-plan.md step 2): Meteorite and Impactite textures,
blockstates, models, loot tables, tags, the structure + structure set + biome tag, and lang.

Meteorite: dark fused iron-flecked stone with thumbprint pits and faint glowing starfall specks (an emissive overlay,
like the Rift's glowing blocks); needs a steel pickaxe (#minecraft:needs_diamond_tool, the steel tools' tier) and drops
1-2 Starfall Shards (Fortune helps, Silk Touch gives the block). Impactite: rock melted to black-green glass by the blast.

Generator order: any time before gen_block_items.py, gen_heightmap.py, gen_advancements.py, gen_loot_format.py.
Run: python scripts/gen_meteor_crater.py [contact_sheet.png]"""
import json
import math
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
R = ROOT / "src/main/resources"
A, D = R / "assets/mechanical", R / "data"
M = "mechanical:"


def w(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


def h(x, y, salt=0):
    n = (x * 374761393 + y * 668265263 + salt * 2147483647) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) % 1000) / 1000.0


def hexc(s):
    return tuple(int(s[i:i + 2], 16) for i in (0, 2, 4))


def smooth(x, y, cell, salt):
    """Tiling value noise (period 16) in cells of `cell` pixels."""
    n = 16 // cell
    cx, cy = x // cell, y // cell
    fx, fy = (x % cell + 0.5) / cell, (y % cell + 0.5) / cell
    fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
    g = lambda i, j: h(i % n, j % n, salt)
    a = g(cx, cy) + (g(cx + 1, cy) - g(cx, cy)) * fx
    b = g(cx, cy + 1) + (g(cx + 1, cy + 1) - g(cx, cy + 1)) * fx
    return a + (b - a) * fy


def wrap_d(a, b):
    d = abs(a - b) % 16
    return min(d, 16 - d)


# ---------------------------------------------------------------- Meteorite

CRUST = [hexc(c) for c in ("17151a", "211e25", "2b2730", "36313b", "433d48", "524a56")]
IRON = [hexc(c) for c in ("6d6f76", "9a9ea6", "c9ccd2")]
RUST = [hexc(c) for c in ("5a3a2a", "7c5136")]
STAR = {"core": hexc("ffffff"), "hi": hexc("c8e4ff"), "mid": hexc("8fb4ee"), "halo": hexc("3c5aa8")}
# thumbprint pits (regmaglypts): centre x, y, radius x, radius y; they wrap round the tile edges
PITS = [(3.5, 4.0, 2.6, 2.1), (11.0, 2.5, 2.2, 1.8), (9.5, 10.0, 2.9, 2.3), (2.5, 12.5, 2.0, 1.7), (14.5, 13.5, 1.8, 1.6)]
FLECKS = [(6, 1), (13, 6), (1, 8), (12, 13), (6, 15)]
SPECKS = [(8, 4, 2), (14, 10, 1), (4, 9, 2), (11, 15, 1)]  # x, y, size (2: a cross of light)


def pit_at(x, y):
    """(inside 0..1 depth, lit rim, shaded rim) of the deepest pit at x, y."""
    best = (0, False, False)
    for px, py, rx, ry in PITS:
        dx = min((x + 0.5 - px) % 16, 16 - (x + 0.5 - px) % 16) * (1 if ((x + 0.5 - px) % 16) < 8 else -1)
        dy = min((y + 0.5 - py) % 16, 16 - (y + 0.5 - py) % 16) * (1 if ((y + 0.5 - py) % 16) < 8 else -1)
        r = math.hypot(dx / rx, dy / ry)
        if r < 1 and 1 - r > best[0]:
            # lit from the top left: inside a hollow the far (bottom right) wall catches the light
            best = (1 - r, r > 0.45 and dx + dy > 0.4, r > 0.45 and dx + dy < -0.4)
    return best


def meteorite():
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            v = 3.0 + (smooth(x, y, 4, 1) - 0.5) * 1.2 + (h(x, y, 3) - 0.5) * 0.7
            depth, lit, shaded = pit_at(x, y)
            if depth:
                v -= 1.0 + depth * 1.6
                if lit:
                    v += 2.4
                if shaded:
                    v -= 0.6
            c = CRUST[max(0, min(len(CRUST) - 1, round(v)))]
            img.putpixel((x, y), c + (255,))
    for i, (x, y) in enumerate(FLECKS):  # iron: a bright glint with a darker grain beside it, some rusted
        rusty = i % 3 == 2
        img.putpixel((x, y), (RUST[1] if rusty else IRON[2]) + (255,))
        img.putpixel(((x + 1) % 16, y), (RUST[0] if rusty else IRON[1]) + (255,))
        if not rusty:
            img.putpixel((x, (y + 1) % 16), IRON[0] + (255,))
    glow = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for x, y, size in SPECKS:
        pts = [((x, y), STAR["core"] if size == 2 else STAR["hi"])]
        if size == 2:
            pts += [(((x + dx) % 16, (y + dy) % 16), STAR["mid"]) for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))]
            pts += [(((x + dx) % 16, (y + dy) % 16), STAR["halo"]) for dx, dy in ((1, 1), (-1, -1))]
        else:
            pts += [(((x + 1) % 16, y), STAR["halo"])]
        for p, c in pts:
            glow.putpixel(p, c + (255,))
            img.putpixel(p, c + (255,))
    return img, glow


# ---------------------------------------------------------------- Impactite

GLASS = [hexc(c) for c in ("0e1311", "161d1a", "1e2823", "28352e", "33443a", "40564a")]
SHEEN = [hexc(c) for c in ("5a7c6a", "8db3a0")]
SCORCH = hexc("3a2c22")
VESICLES = [(3, 3), (12, 5), (8, 11), (14, 14)]


def impactite():
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            # flow bands: melt that ran and froze, wavy across the block
            band = math.sin((y + 1.6 * math.sin(2 * math.pi * x / 16) + 0.8 * math.sin(4 * math.pi * x / 16 + 1)) * 2 * math.pi / 5.33)
            v = 2.5 + band * 1.3 + (smooth(x, y, 4, 7) - 0.5) * 0.9 + (h(x, y, 8) - 0.5) * 0.4
            c = GLASS[max(0, min(len(GLASS) - 1, round(v)))]
            if smooth(x, y, 8, 9) > 0.72 and h(x, y, 10) < 0.5:
                c = SCORCH
            img.putpixel((x, y), c + (255,))
    # glassy sheen: short bright strokes on the band crests, lit from the top left
    for x, y, n in ((2, 6, 3), (11, 9, 3), (5, 13, 2)):
        for i in range(n):
            img.putpixel(((x + i) % 16, (y - (i // 2)) % 16), (SHEEN[1] if i == 0 else SHEEN[0]) + (255,))
    for x, y in VESICLES:  # gas bubbles: a dark hole with a bright lip on its lower right
        img.putpixel((x, y), GLASS[0] + (255,))
        img.putpixel(((x + 1) % 16, (y + 1) % 16), SHEEN[0] + (255,))
        img.putpixel(((x - 1) % 16, y), GLASS[1] + (255,))
    return img


# ---------------------------------------------------------------- data

def glow_model(name, base, glow):
    cube = lambda lo, hi, tex, extra: dict({"from": lo, "to": hi, "faces": {f: {"texture": tex, "uv": [0, 0, 16, 16], "cullface": f}
                                                                         for f in ("down", "up", "north", "south", "west", "east")}}, **extra)
    return {"parent": "minecraft:block/block",
            "textures": {"base": base, "glow": glow, "particle": base},
            "elements": [cube([0, 0, 0], [16, 16, 16], "#base", {}),
                         cube([-0.01, -0.01, -0.01], [16.01, 16.01, 16.01], "#glow", {"light_emission": 15, "shade": False})]}


def rotated_variants(model):
    """Random turns so a cliff of the block never shows one repeated tile."""
    return {"variants": {"": [{"model": model, "y": y} for y in (0, 90, 180, 270)]}}


def tag_add(path, *values):
    data = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {"replace": False, "values": []}
    for v in values:
        if v not in data["values"]:
            data["values"].append(v)
    w(path, data)


def main():
    tex = A / "textures/block"
    met, glow = meteorite()
    imp = impactite()
    met.save(tex / "meteorite.png")
    glow.save(tex / "meteorite_glow.png")
    imp.save(tex / "impactite.png")
    if len(sys.argv) > 1:
        sheet = Image.new("RGBA", (3 * (32 * 10 + 10) + 10, 32 * 10 + 20), (40, 40, 40, 255))
        for i, t in enumerate((met, glow, imp)):
            tiled = Image.new("RGBA", (32, 32))
            for ox in (0, 16):
                for oy in (0, 16):
                    tiled.paste(t, (ox, oy))
            sheet.paste(tiled.resize((320, 320), Image.NEAREST), (10 + i * 330, 10))
        sheet.save(sys.argv[1])

    w(A / "models/block/meteorite.json", glow_model("meteorite", M + "block/meteorite", M + "block/meteorite_glow"))
    w(A / "models/block/impactite.json", {"parent": "minecraft:block/cube_all", "textures": {"all": M + "block/impactite"}})
    w(A / "blockstates/meteorite.json", rotated_variants(M + "block/meteorite"))
    w(A / "blockstates/impactite.json", rotated_variants(M + "block/impactite"))

    w(D / "mechanical/loot_table/blocks/meteorite.json", {
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "entries": [{"type": "minecraft:alternatives", "children": [
            {"type": "minecraft:item", "condition": "minecraft:tool/can_silk_touch", "name": M + "meteorite"},
            {"type": "minecraft:item", "name": M + "starfall_shard", "modifier": [
                {"type": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": 1, "max": 2}},
                {"type": "minecraft:apply_bonus", "enchantment": "minecraft:fortune", "formula": "minecraft:ore_drops"},
                {"type": "minecraft:explosion_decay"}]}]}]}],
        "random_sequence": M + "blocks/meteorite"})
    w(D / "mechanical/loot_table/blocks/impactite.json", {
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "condition": {"type": "minecraft:survives_explosion"},
                   "entries": [{"type": "minecraft:item", "name": M + "impactite"}]}],
        "random_sequence": M + "blocks/impactite"})
    tag_add(D / "minecraft/tags/block/mineable/pickaxe.json", M + "meteorite", M + "impactite")
    tag_add(D / "minecraft/tags/block/needs_diamond_tool.json", M + "meteorite")  # the steel tools' tier

    w(D / "mechanical/worldgen/structure/meteor_crater.json", {
        "type": M + "meteor_crater", "biomes": "#mechanical:has_structure/meteor_crater",
        "spawn_overrides": {}, "step": "top_layer_modification"})
    # one try per 44x44 chunks; open biomes and level dry ground only, so about one crater every few thousand blocks
    w(D / "mechanical/worldgen/structure_set/meteor_crater.json", {
        "structures": [{"structure": M + "meteor_crater", "weight": 1}],
        "placement": {"type": "minecraft:random_spread", "salt": 1873205411, "spacing": 44, "separation": 18,
                      "exclusion_zone": {"other_set": "minecraft:villages", "chunk_count": 12}}})
    w(D / "mechanical/tags/worldgen/biome/has_structure/meteor_crater.json", {"values": [
        "minecraft:plains", "minecraft:sunflower_plains", "minecraft:snowy_plains", "minecraft:desert", "minecraft:savanna",
        "minecraft:savanna_plateau", "minecraft:badlands", "minecraft:ice_spikes",
        M + "mammoth_steppe", M + "chalk_downs", M + "gypsum_flats", M + "hazel_meadow", M + "pine_heath",
        M + "glacial_moraine", M + "ochre_badlands"]})

    lang_path = A / "lang/en_us.json"
    text = lang_path.read_text(encoding="utf-8")
    lang = {"block.mechanical.meteorite": "Meteorite",
            "block.mechanical.impactite": "Impactite",
            "gui.mechanical.map.place.meteor_crater": "Meteor Crater",
            "gui.mechanical.map.places.meteor_crater": "Meteor Craters"}
    for k, v in lang.items():  # by text: the file mixes escaped and plain non-ASCII, keep it as it is
        if f'"{k}"' not in text:
            text = text.replace("{\n", f'{{\n  "{k}": "{v}",\n', 1)
    lang_path.write_text(text, encoding="utf-8")
    print("gen_meteor_crater: Meteorite, Impactite, meteor_crater structure + set + biome tag")


if __name__ == "__main__":
    main()
