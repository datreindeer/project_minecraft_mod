"""The Ember Vent (worldgen/EmberVent.java): Emberheart Ore and Ember Crust textures, blockstates, models, loot tables,
tags, the structure + structure set + biome tag, and lang.

Emberheart Ore: dark vent rock (blackstone-like chunks) with faceted hot-orange Emberheart crystals in a heat-stained
halo and hairline ember cracks; the crystals glow (an emissive overlay, like the Meteorite's specks). Needs a steel
pickaxe (#minecraft:needs_diamond_tool, the steel tools' tier) and drops one Emberheart (Silk Touch gives the block).
Ember Crust: cooled basalt plates over glowing cracks (an animated emissive overlay that breathes), the vent's lip.

Generator order: any time before gen_block_items.py, gen_heightmap.py, gen_advancements.py, gen_loot_format.py.
Run: python scripts/gen_ember_vent.py [contact_sheet.png]"""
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


def wd(a, b):
    """Signed wrapped difference a - b on the 16 px torus."""
    d = (a - b) % 16
    return d - 16 if d > 8 else d


def cells(x, y, seeds):
    """(nearest seed index, distance, gap to the second nearest) on the tiling torus."""
    ds = sorted((math.hypot(wd(x + 0.5, sx), wd(y + 0.5, sy)), i) for i, (sx, sy) in enumerate(seeds))
    return ds[0][1], ds[0][0], ds[1][0] - ds[0][0]


def plates(seeds, crack, salt, warp=0.0):
    """Per pixel: (plate index or -1 for a crack, crack core 0..1, bevel -1 shaded / 0 / 1 lit). warp bends the cracks."""
    grid = [[None] * 16 for _ in range(16)]
    for y in range(16):
        for x in range(16):
            wx = x + (smooth(x, y, 4, salt + 1) - 0.5) * warp
            wy = y + (smooth(x, y, 4, salt + 2) - 0.5) * warp
            i, _, gap = cells(wx, wy, seeds)
            wob = crack + (h(x, y, salt) - 0.5) * 0.35
            grid[y][x] = (-1, 1 - gap / wob) if gap < wob else (i, 0)
    out = [[None] * 16 for _ in range(16)]
    for y in range(16):
        for x in range(16):
            i, core = grid[y][x]
            bevel = 0
            if i >= 0:  # lit from the top left: an edge facing up/left catches light, one facing down/right is shaded
                if grid[(y - 1) % 16][x][0] != i or grid[y][(x - 1) % 16][0] != i:
                    bevel = 1
                elif grid[(y + 1) % 16][x][0] != i or grid[y][(x + 1) % 16][0] != i:
                    bevel = -1
            out[y][x] = (i, core, bevel)
    return out


# ---------------------------------------------------------------- Emberheart Ore

ROCK = [hexc(c) for c in ("161113", "221a1d", "2e2427", "3a2e32", "473a3e", "56474b", "66565a")]
HEAT = [hexc(c) for c in ("3a1512", "52190f")]  # the rock stained by the stone's heat
GEM = {"line": hexc("400806"), "dark": hexc("6e120c"), "deep": hexc("961e10"), "mid": hexc("d6421a"),
       "bright": hexc("f68030"), "light": hexc("ffc260"), "hi": hexc("fff2ba")}
ROCK_SEEDS = [(2.5, 2.0), (8.0, 1.5), (13.5, 3.5), (5.0, 7.5), (11.0, 8.5), (1.0, 12.0), (7.5, 13.0), (14.0, 13.5), (15.5, 8.0)]
# crystals: rows of the shape ('o' outline/shadow, 'm' body, 'b' bright, 'l' light, 'h' highlight), its top-left corner
BIG = ["...lh...",
       "..lhlb..",
       ".lbhlbm.",
       "lbblbbmo",
       "bbbbmmdo",
       ".mbmmdo.",
       "..mmdo..",
       "...do..."]
MED = ["..h..",
       ".lhb.",
       "lblbm",
       "bbmdo",
       ".mdo.",
       "..o.."]
TINY = [".l.",
        "lbm",
        ".do"]
CRYSTALS = [(BIG, 2, 2), (MED, 10, 9), (TINY, 12, 1)]
# hairline cracks leading out of the big crystal: lists of pixels
EMBER_CRACKS = [[(10, 6), (11, 6), (12, 7)], [(4, 10), (4, 11), (3, 12)], [(8, 13), (7, 14)]]
HALO = hexc("7a2410")  # the faint glow the hot crystals cast on the rock round them


def emberheart_ore():
    img = Image.new("RGBA", (16, 16))
    pl = plates(ROCK_SEEDS, 0.5, 51)
    for y in range(16):
        for x in range(16):
            i, core, bevel = pl[y][x]
            if i < 0:
                v = 0.4 + h(x, y, 55) * 0.8
            else:
                v = 3.0 + (h(i, 0, 52) - 0.5) * 1.6 + (smooth(x, y, 4, 53) - 0.5) * 1.0 + (h(x, y, 54) - 0.5) * 0.7 + bevel * 1.3
            img.putpixel((x, y), ROCK[max(0, min(len(ROCK) - 1, round(v)))] + (255,))
    glow = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    mask = set()
    for shape, ox, oy in CRYSTALS:
        for j, row in enumerate(shape):
            for i, ch in enumerate(row):
                if ch != ".":
                    mask.add(((ox + i) % 16, (oy + j) % 16))
    # a heat-stained halo round every crystal, darkest right against it
    for (x, y) in list(mask):
        for dx in (-1, 0, 1):
            for dy in (-1, 0, 1):
                p = ((x + dx) % 16, (y + dy) % 16)
                if p not in mask and (dx == 0 or dy == 0) and h(p[0], p[1], 56) < 0.75:
                    img.putpixel(p, (HEAT[0] if (dx + dy) > 0 else HEAT[1]) + (255,))
    for (x, y) in list(mask):  # a faint ember halo in the rock, in the glow layer
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            p = ((x + dx) % 16, (y + dy) % 16)
            if p not in mask and h(p[0], p[1], 57) < 0.6:
                glow.putpixel(p, HALO + (255,))
    for crack in EMBER_CRACKS:
        for k, p in enumerate(crack):
            c = GEM["mid"] if k == 0 else GEM["deep"] if k < len(crack) - 1 else HEAT[1]
            img.putpixel(p, c + (255,))
            if k == 0:
                glow.putpixel(p, GEM["mid"] + (255,))
    key = {"o": "line", "d": "dark", "m": "mid", "b": "bright", "l": "light", "h": "hi"}
    for shape, ox, oy in CRYSTALS:
        for j, row in enumerate(shape):
            for i, ch in enumerate(row):
                if ch == ".":
                    continue
                p = ((ox + i) % 16, (oy + j) % 16)
                c = GEM[key[ch]]
                img.putpixel(p, c + (255,))
                if ch in "mblh":  # the hot heart of each crystal glows; its shadowed rim stays dark
                    glow.putpixel(p, c + (255,))
    return img, glow


# ---------------------------------------------------------------- Ember Crust

CRUST = [hexc(c) for c in ("17151b", "1f1d24", "28262e", "333039", "3f3b45", "4c4752")]
ASH = hexc("5e5862")
CRACK = [hexc(c) for c in ("2a0d0a", "5c1a0e", "a8320f", "e8661c", "ffae3c", "ffe08a")]
# the crack network, drawn by hand as polylines on the tiling torus (a line leaving one edge comes back at the other)
CRACK_LINES = [[(7, -1), (7, 1), (6, 2), (6, 3), (4, 5)], [(4, 5), (3, 5), (2, 7), (-1, 7)], [(16, 7), (15, 8), (13, 8), (12, 7)],
               [(12, 7), (11, 5), (12, 3), (12, 1), (13, -1)], [(13, 16), (13, 14), (11, 13), (10, 11)], [(4, 5), (5, 7), (5, 9), (7, 10)],
               [(7, 10), (8, 11), (10, 11)], [(7, 10), (6, 12), (8, 14), (7, 16)], [(12, 7), (12, 9), (10, 11)]]
# fine dark cracks in the cooled plates themselves (no glow)
HAIRLINES = [[(9, 2), (10, 4)], [(1, 10), (2, 12)], [(14, 11), (15, 13)], [(9, 7), (8, 8)]]
FRAMES = 6


def line(a, b):
    """4-connected pixels from a to b (so the glow never breaks at a diagonal step)."""
    (x0, y0), (x1, y1) = a, b
    pts, x, y = [(x0, y0)], x0, y0
    while (x, y) != (x1, y1):
        ex = abs(x1 - x) / max(1, abs(x1 - x0)) if x1 != x else -1
        ey = abs(y1 - y) / max(1, abs(y1 - y0)) if y1 != y else -1
        if ex >= ey:
            x += 1 if x1 > x else -1
        else:
            y += 1 if y1 > y else -1
        pts.append((x, y))
    return pts


def crack_pixels(lines):
    out = set()
    for pl in lines:
        for a, b in zip(pl, pl[1:]):
            out.update((x % 16, y % 16) for x, y in line(a, b))
    return out


def ember_crust():
    main_, hair = crack_pixels(CRACK_LINES), crack_pixels(HAIRLINES) - crack_pixels(CRACK_LINES)
    cracks = main_ | hair
    nb = lambda x, y: sum(((x + dx) % 16, (y + dy) % 16) in main_ for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
    heat = {}  # how hot each crack pixel is: junctions hottest, hairlines barely
    for x, y in main_:
        heat[(x, y)] = 2.6 + (1.3 if nb(x, y) >= 3 else 0) + (h(x, y, 62) - 0.5) * 1.2
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            if (x, y) in main_:
                c = CRACK[max(0, min(5, round(heat[(x, y)])))]
            elif (x, y) in hair:
                c = CRUST[0]
            else:
                up, left = ((x, (y - 1) % 16) in main_), (((x - 1) % 16, y) in main_)
                down, right = ((x, (y + 1) % 16) in main_), (((x + 1) % 16, y) in main_)
                bevel = 1 if up or left else -1 if down or right else 0
                v = 2.3 + (smooth(x, y, 4, 64) - 0.5) * 1.4 + (smooth(x, y, 2, 69) - 0.5) * 0.6 + (h(x, y, 65) - 0.5) * 0.6 + bevel * 1.3
                c = CRUST[max(0, min(5, round(v)))]
                if (down or right) and h(x, y, 66) < 0.6:  # the plate's lower edge, over the crack, is scorched red-brown
                    c = CRACK[1] if h(x, y, 70) < 0.6 else CRACK[0]
                elif bevel > 0 and h(x, y, 67) < 0.22:  # pale ash caught on the lit rims
                    c = ASH
            img.putpixel((x, y), c + (255,))
    # the glow: the cracks breathe, each stretch at its own time, so the heat seems to move under the crust
    glow = Image.new("RGBA", (16, 16 * FRAMES), (0, 0, 0, 0))
    for f in range(FRAMES):
        for (x, y), v0 in heat.items():
            pulse = 0.5 + 0.5 * math.sin(2 * math.pi * (f / FRAMES + h(x // 4, y // 4, 68)))
            v = v0 + (pulse - 0.5) * 1.6
            if v >= 2.3:
                glow.putpixel((x, y + 16 * f), CRACK[max(0, min(5, round(v)))] + (255,))
    return img, glow


# ---------------------------------------------------------------- data

def glow_model(base, glow):
    cube = lambda lo, hi, tex, extra: dict({"from": lo, "to": hi, "faces": {f: {"texture": tex, "uv": [0, 0, 16, 16], "cullface": f}
                                                                         for f in ("down", "up", "north", "south", "west", "east")}}, **extra)
    return {"parent": "minecraft:block/block",
            "textures": {"base": base, "glow": glow, "particle": base},
            "elements": [cube([0, 0, 0], [16, 16, 16], "#base", {}),
                         cube([-0.01, -0.01, -0.01], [16.01, 16.01, 16.01], "#glow", {"light_emission": 15, "shade": False})]}


def rotated_variants(model):
    return {"variants": {"": [{"model": model, "y": y} for y in (0, 90, 180, 270)]}}


def tag_add(path, *values):
    data = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {"replace": False, "values": []}
    for v in values:
        if v not in data["values"]:
            data["values"].append(v)
    w(path, data)


def main():
    tex = A / "textures/block"
    ore, ore_glow = emberheart_ore()
    crust, crust_glow = ember_crust()
    ore.save(tex / "emberheart_ore.png")
    ore_glow.save(tex / "emberheart_ore_glow.png")
    crust.save(tex / "ember_crust.png")
    crust_glow.save(tex / "ember_crust_glow.png")
    w(tex / "ember_crust_glow.png.mcmeta", {"animation": {"frametime": 8, "interpolate": True}})
    if len(sys.argv) > 1:  # contact sheet: each texture tiled 2x2, the glow over its base, and the bare glow
        lit_ore = ore.copy()
        lit_ore.alpha_composite(ore_glow)
        lit_crust = crust.copy()
        lit_crust.alpha_composite(crust_glow.crop((0, 0, 16, 16)))
        tiles = [ore, ore_glow, crust, crust_glow.crop((0, 0, 16, 16)), crust_glow.crop((0, 48, 16, 64))]
        sheet = Image.new("RGBA", (len(tiles) * 330 + 10, 340), (40, 40, 40, 255))
        for i, t in enumerate(tiles):
            tiled = Image.new("RGBA", (32, 32))
            for ox in (0, 16):
                for oy in (0, 16):
                    tiled.paste(t, (ox, oy))
            sheet.paste(tiled.resize((320, 320), Image.NEAREST), (10 + i * 330, 10))
        sheet.save(sys.argv[1])

    w(A / "models/block/emberheart_ore.json", glow_model(M + "block/emberheart_ore", M + "block/emberheart_ore_glow"))
    w(A / "models/block/ember_crust.json", glow_model(M + "block/ember_crust", M + "block/ember_crust_glow"))
    w(A / "blockstates/emberheart_ore.json", rotated_variants(M + "block/emberheart_ore"))
    w(A / "blockstates/ember_crust.json", rotated_variants(M + "block/ember_crust"))

    w(D / "mechanical/loot_table/blocks/emberheart_ore.json", {
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "entries": [{"type": "minecraft:alternatives", "children": [
            {"type": "minecraft:item", "condition": "minecraft:tool/can_silk_touch", "name": M + "emberheart_ore"},
            {"type": "minecraft:item", "name": M + "emberheart", "modifier": [{"type": "minecraft:explosion_decay"}]}]}]}],
        "random_sequence": M + "blocks/emberheart_ore"})
    w(D / "mechanical/loot_table/blocks/ember_crust.json", {
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "condition": {"type": "minecraft:survives_explosion"},
                   "entries": [{"type": "minecraft:item", "name": M + "ember_crust"}]}],
        "random_sequence": M + "blocks/ember_crust"})
    tag_add(D / "minecraft/tags/block/mineable/pickaxe.json", M + "emberheart_ore", M + "ember_crust")
    tag_add(D / "minecraft/tags/block/needs_diamond_tool.json", M + "emberheart_ore")  # the steel tools' tier
    tag_add(D / "minecraft/tags/block/infiniburn_overworld.json", M + "ember_crust")  # a fire lit on it never goes out

    w(D / "mechanical/worldgen/structure/ember_vent.json", {
        "type": M + "ember_vent", "biomes": "#mechanical:has_structure/ember_vent",
        "spawn_overrides": {}, "step": "top_layer_modification"})
    # one try per 32x32 chunks, hot dry biomes and level dry ground only: one now and then while crossing the desert
    w(D / "mechanical/worldgen/structure_set/ember_vent.json", {
        "structures": [{"structure": M + "ember_vent", "weight": 1}],
        "placement": {"type": "minecraft:random_spread", "salt": 412977563, "spacing": 32, "separation": 12,
                      "exclusion_zone": {"other_set": "minecraft:villages", "chunk_count": 10}}})
    w(D / "mechanical/tags/worldgen/biome/has_structure/ember_vent.json", {"values": [
        M + "scorched_barrens", "minecraft:desert", "minecraft:badlands", "minecraft:eroded_badlands", "minecraft:wooded_badlands",
        "minecraft:savanna", "minecraft:savanna_plateau", "minecraft:windswept_savanna", M + "ochre_badlands", M + "gypsum_flats"]})

    lang_path = A / "lang/en_us.json"
    text = lang_path.read_text(encoding="utf-8")
    lang = {"block.mechanical.emberheart_ore": "Emberheart Ore",
            "block.mechanical.ember_crust": "Ember Crust",
            "gui.mechanical.map.place.ember_vent": "Ember Vent",
            "gui.mechanical.map.places.ember_vent": "Ember Vents"}
    for k, v in lang.items():  # by text: the file mixes escaped and plain non-ASCII, keep it as it is
        if f'"{k}"' not in text:
            text = text.replace("{\n", f'{{\n  "{k}": "{v}",\n', 1)
    lang_path.write_text(text, encoding="utf-8")
    print("gen_ember_vent: Emberheart Ore, Ember Crust, ember_vent structure + set + biome tag")


if __name__ == "__main__":
    main()
