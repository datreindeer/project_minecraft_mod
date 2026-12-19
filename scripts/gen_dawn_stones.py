"""The Dawn Stones (worldgen/DawnStones.java, worldgen/DawnheartStone.java): Weathered Megalith (+ slab, stairs), the
Sun-Carved Megalith and the Dawnheart Stone: textures, blockstates, models, loot tables, tags, recipes, the structure +
structure set + biome tag, and lang.

Weathered Megalith: old grey stone weathered into rounded bosses, rain-runnelled and pitted, with a lichen overlay (a few
large soft grey-green crusts, most on the top and the weather side, north and west) that client.SeasonalFoliage tints with
the winter frost filter, so it dulls and greys in the cold.
The Dawnheart Stone has a vein of amber crystal: dull and asleep (dormant), blazing gold with glowing carved rays at dawn
(lit: an emissive overlay, light 13), and chipped out to a raw hollow (spent).

Generator order: any time before gen_block_items.py, gen_heightmap.py, gen_advancements.py, gen_loot_format.py.
Run: python scripts/gen_dawn_stones.py [contact_sheet.png]"""
import glob
import json
import math
import sys
import zipfile
from pathlib import Path

from PIL import Image
from model_zfix import defight_model  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
R = ROOT / "src/main/resources"
A, D = R / "assets/mechanical", R / "data"
M = "mechanical:"
TEX = A / "textures/block"


def w(path, obj):
    obj = defight_model(obj)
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


def wrap(dx):
    """Shortest signed distance on the 16 px torus."""
    dx %= 16
    return dx - 16 if dx > 8 else dx


# ---------------------------------------------------------------- the stone

STONE = [hexc(c) for c in ("45423d", "524e49", "605b55", "6e6962", "7c766e", "8b857c", "9a938a", "aaa398", "bab3a8")]
SPECK = hexc("bdb7ab")


def stone_values(salt, top=False):
    """Brightness (index into STONE, float) per pixel: grainy weathered stone, rain runnels down the sides, pits, a crack."""
    v = [[0.0] * 16 for _ in range(16)]
    # weathered into rounded bosses a few pixels across (like the stone chunks in the user's library): each boss a little
    # lighter on its top left, shaded on its bottom right, with dark seams where two meet
    seeds = [(h(i, 0, salt + 100) * 16, h(i, 1, salt + 100) * 16) for i in range(7)]
    for y in range(16):
        for x in range(16):
            ds = sorted((math.hypot(wrap(x + 0.5 - sx), wrap(y + 0.5 - sy)), wrap(x + 0.5 - sx), wrap(y + 0.5 - sy), i)
                        for i, (sx, sy) in enumerate(seeds))
            d0, dx, dy, i = ds[0]
            boss = (h(i, 2, salt + 100) - 0.5) * 1.1 - (dx + dy) / max(d0 + 1.5, 2.5) * 0.55
            seam = -0.7 if ds[1][0] - d0 < 0.7 else 0
            v[y][x] = (4.3 + boss + seam + (smooth(x, y, 8, salt) - 0.5) * 1.4 + (smooth(x, y, 2, salt + 2) - 0.5) * 0.4
                       + (h(x, y, salt + 3) - 0.5) * 0.35)
    if top:
        # the weathered top: shallow solution pans, dark at the bottom with a lit far rim
        for px, py, r in ((4.5, 5.0, 2.4), (11.0, 10.5, 2.0), (12.5, 3.0, 1.3)):
            for y in range(16):
                for x in range(16):
                    dx, dy = wrap(x + 0.5 - px), wrap(y + 0.5 - py)
                    d = math.hypot(dx, dy) / r
                    if d < 1:
                        v[y][x] -= 1.1 * (1 - d) + 0.3
                        if d > 0.55 and dx + dy > 0.5:
                            v[y][x] += 1.3
    else:
        # rain runnels: dark wet-worn grooves running down, each with a lit right edge
        for i, cx in enumerate((3 + salt % 3, 10 + salt % 2)):
            start, length = int(h(i, salt, 5) * 16), 9 + int(h(i, salt, 6) * 6)
            for k in range(length):
                y = (start + k) % 16
                x = (cx + (1 if h(k // 3, i, salt + 7) > 0.75 else 0)) % 16
                fade = 1 - abs(k - length / 2) / (length / 2 + 1)
                v[y][x] -= 1.4 * fade + 0.35
                v[y][(x + 1) % 16] += 0.6 * fade
    # pits: a dark hollow, its lower right lip catching the light (lit from the top left)
    for i in range(5):
        px, py = int(h(i, 1, salt + 11) * 16), int(h(i, 2, salt + 11) * 16)
        v[py][px] -= 1.8
        v[(py + 1) % 16][(px + 1) % 16] += 0.9
        if h(i, 3, salt + 11) > 0.5:
            v[py][(px + 1) % 16] -= 0.9
    # one hairline crack, wandering down and across
    x, y = int(h(salt, 9, 13) * 16), int(h(salt, 10, 13) * 16)
    for k in range(6 + int(h(salt, 11, 13) * 4)):
        v[y % 16][x % 16] -= 1.7
        v[(y + 1) % 16][(x + 1) % 16] += 0.5
        y += 1
        x += -1 if h(k, salt, 14) < 0.3 else 1 if h(k, salt, 14) > 0.7 else 0
    return v


def paint(v, salt):
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            c = STONE[max(0, min(len(STONE) - 1, round(v[y][x])))]
            if h(x, y, salt + 21) > 0.99 and v[y][x] > 4.0:
                c = SPECK  # a feldspar glint
            img.putpixel((x, y), c + (255,))
    return img


def megalith(salt, top=False):
    return paint(stone_values(salt, top), salt)


# ---------------------------------------------------------------- lichen (overlay, tinted grey in winter)

def lichen(salt, patches):
    """patches: (x, y, radius) soft crusts of muted grey-green lichen: a darker rim, a mottled body a shade or two either way,
    pale where it is oldest in the middle, the odd bare hole. Few and large, never specks."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for i, (px, py, r) in enumerate(patches):
        for y in range(16):
            for x in range(16):
                dx, dy = wrap(x + 0.5 - px), wrap(y + 0.5 - py)
                a = math.atan2(dy, dx)
                lobe = 1 + 0.12 * math.sin(3 * a + i * 1.7) + 0.08 * math.sin(5 * a + i) + (smooth(x, y, 2, salt + 80 + i) - 0.5) * 0.35
                d = math.hypot(dx, dy) / (r * lobe)
                if d >= 1:
                    continue
                n = smooth(x, y, 2, salt + 30 + i) * 0.7 + h(x, y, salt + 40 + i) * 0.3
                if d > 0.8:
                    c = LICHEN[0]
                elif d < 0.45 and n > 0.55:
                    c = LICHEN[4]  # the old pale heart of the patch
                else:
                    if 0.25 < d < 0.75 and h(x, y, salt + 41 + i) < 0.07:
                        continue  # a bare hole
                    c = LICHEN[1 + min(2, int(n * 3.2))]
                img.putpixel((x, y), c + (255,))
    return img


# muted grey-green: rim, body x3, pale heart
LICHEN = [hexc(c) for c in ("5e6455", "7a8270", "889079", "969d86", "a9ae98")]
# the weather side (north and west faces) and the top carry most of it; the lee side only a little
LICHEN_1 = [(4.5, 4.0, 4.2), (13.0, 12.5, 2.6)]
LICHEN_2 = [(10.0, 6.5, 4.6), (2.5, 13.5, 2.2)]
LICHEN_LEE = [(12.0, 3.0, 2.0)]
LICHEN_TOP = [(5.0, 9.5, 5.2), (12.0, 4.0, 3.4)]


# ---------------------------------------------------------------- the carved sun

SUN = ["......#......",
       "......#......",
       "..#.......#..",
       "...#.....#...",
       ".....###.....",
       "....#...#....",
       "##..#.#.#..##",
       "....#...#....",
       ".....###.....",
       "...#.....#...",
       "..#.......#..",
       "......#......",
       "......#......"]


def carved(salt):
    """A worn sun cut into the stone: a ring round a cup and eight rays. The grooves are dark, darkest under their upper left
    wall, and their lower right lip catches the light; a few cut pixels have weathered away."""
    v = stone_values(salt)
    groove = [[False] * 16 for _ in range(16)]
    for j, row in enumerate(SUN):
        for i, ch in enumerate(row):
            if ch == "#" and h(i, j, salt + 70) > 0.08:
                groove[j + 1][i + 1] = True
    for y in range(16):
        for x in range(16):
            if math.hypot(x - 7, y - 7) < 7.5:
                v[y][x] = 4.4 + (v[y][x] - 4.4) * 0.45  # the face was dressed smooth before it was cut
    for y in range(16):
        for x in range(16):
            if groove[y][x]:
                v[y][x] = 1.9 + (smooth(x, y, 2, salt + 71) - 0.5) * 0.8 - (0.8 if not groove[y - 1][x] or not groove[y][x - 1] else 0)
            elif (groove[y - 1][x] or groove[y][x - 1]) and x > 0 and y > 0:
                v[y][x] = max(v[y][x], 4.6) + 0.6  # the lower-right lip of a cut catches the light
    return paint(v, salt), groove


# ---------------------------------------------------------------- the Dawnheart Stone

GOLD = [hexc(c) for c in ("8a4310", "b25e1c", "d9822b", "f0a43a", "fbc457", "ffdd85", "fff0c2", "fffbea")]
GREY = (104, 99, 92)
# asleep: the same amber under a grey film, dull and smoky
SLEEP = [tuple(round(a * 0.42 + g * 0.58 - 14) for a, g in zip(c, GREY)) for c in GOLD]
RAY = hexc("d08a32")
HOLLOW = [hexc(c) for c in ("2a2621", "35302a", "403a33", "4c463e")]
FRESH = [hexc(c) for c in ("9a948a", "b5afa4", "cfc9bd")]

LIGHT = (-0.6, -0.8)  # from the top left


def side_carving():
    """The carving on each side: {(x, y): kind} with kind 'crystal' (the edge of the crystal set into the top, showing where
    the face meets it), 'groove' (a half sun hanging from the top edge and its rays running down the face) and 'seam' (the
    joint under the cap and the long crack the middle ray becomes). Light runs along all of it at dawn."""
    cut = {}
    cx, cy = 7.5, -0.5
    for y in range(16):
        for x in range(16):
            d = math.hypot(x + 0.5 - cx, y + 0.5 - cy)
            if d < 2.6:
                cut[(x, y)] = "crystal"
            elif 3.3 <= d < 4.3 and y >= 1:
                cut[(x, y)] = "groove"
    for ang, length in ((22, 3.5), (55, 6.0), (90, 9.5), (125, 6.0), (158, 3.5)):
        a = math.radians(ang)
        for k in range(int(length * 2)):
            r = 5.2 + k * 0.5
            x, y = int(cx + math.cos(a) * r), int(cy + math.sin(a) * r)
            if 0 <= x < 16 and 0 <= y < 16:
                cut.setdefault((x, y), "groove")
    # the middle ray runs on as a hairline crack, wandering a little, to the foot
    x = 7
    for y in range(10, 16):
        if h(y, 3, 77) < 0.25:
            x += 1 if h(y, 4, 77) < 0.5 else -1
        cut.setdefault((x, y), "seam")
    # the joint under the cap stone: a line one pixel down, broken here and there by wear
    for x in range(16):
        if (x, 1) not in cut and h(x, 1, 78) > 0.3 and not 3 <= x <= 12:
            cut[(x, 1)] = "seam"
    return cut


def heart_side(phase):
    v = stone_values(5)
    cut = side_carving()
    for y in range(16):  # the face round the carving dressed smooth
        for x in range(16):
            if math.hypot(x - 7.5, y + 0.5) < 11:
                v[y][x] = 4.4 + (v[y][x] - 4.4) * 0.5
    img = paint(v, 5)
    glow = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for (x, y), kind in cut.items():
        depth = math.hypot(x + 0.5 - 7.5, y + 1)
        if kind == "crystal":
            # the crystal's edge: facets lit on the left; gone (a raw hollow with a pale broken rim) once spent
            f = 4.8 + (1.0 if x < 7 else -0.8) - depth * 0.5 + (h(x, y, 96) - 0.5) * 0.5
            if phase == "spent":
                c = HOLLOW[1] if depth < 1.8 else FRESH[1]
            else:
                c = SLEEP[max(0, min(7, round(f)))]
            img.putpixel((x, y), c + (255,))
            if phase == "lit":
                glow.putpixel((x, y), GOLD[max(0, min(7, round(f + 1.6)))] + (255,))
            continue
        # a groove: dark, darkest under its upper left wall, a dull amber thread deep in the cut; its lower right lip catches light
        deep = kind == "groove" and h(x, y, 97) < 0.14 and phase != "spent"
        img.putpixel((x, y), (SLEEP[2] if deep else STONE[1] if kind == "groove" else STONE[2]) + (255,))
        lip = (x + 1, y + 1)
        if kind == "groove" and lip not in cut and x + 1 < 16 and y + 1 < 16:
            img.putpixel(lip, STONE[6] + (255,))
        if phase == "lit":
            # light welling up from the crystal: brightest near the top, fading down the rays and the crack
            k = 6.4 - depth * 0.42 - (1.0 if kind == "seam" else 0)
            glow.putpixel((x, y), GOLD[max(1, min(7, round(k)))] + (255,))
    return img, glow


def heart_top(phase):
    v = stone_values(6, top=True)
    for y in range(16):
        for x in range(16):
            v[y][x] = 4.5 + (v[y][x] - 4.5) * 0.5  # a dressed top
    img = paint(v, 6)
    glow = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    # a hexagonal crystal set flush in the middle, a carved ring round it and twelve rays out to the edges
    for y in range(16):
        for x in range(16):
            dx, dy = x + 0.5 - 8, y + 0.5 - 8
            d = math.hypot(dx, dy)
            a = math.atan2(dy, dx)
            sector = round(a / (math.pi / 3))
            hexd = d * math.cos(a - sector * math.pi / 3) / 3.4
            if hexd < 1:
                facing = sector * math.pi / 3
                lit = -(math.cos(facing) * LIGHT[0] + math.sin(facing) * LIGHT[1])
                k = 4.2 + lit * 1.8 * min(1, hexd * 1.6) - (1.4 if hexd > 0.84 else 0) + (h(x, y, 98) - 0.5) * 0.4
                if phase == "spent":
                    c = (FRESH[1] if lit < -0.2 else HOLLOW[2]) if hexd > 0.72 else HOLLOW[0 if lit > 0 else 1]
                else:
                    c = SLEEP[max(0, min(7, round(k)))]
                img.putpixel((x, y), c + (255,))
                if phase == "lit":
                    glow.putpixel((x, y), GOLD[max(0, min(7, round(k + 1.6)))] + (255,))
                continue
            ring = 4.6 <= d < 5.5
            ray = d >= 5.5 and min(abs(math.degrees(a) % 30 - 15) for _ in [0]) > 11.5 and d < 8.6
            if ring or ray:
                img.putpixel((x, y), STONE[1] + (255,))
                if x + 1 < 16 and y + 1 < 16 and math.hypot(dx + 1, dy + 1) > 5.5:
                    pass
                if phase == "lit":
                    glow.putpixel((x, y), GOLD[max(1, min(7, round(6.2 - (d - 4.6) * 0.6)))] + (255,))
    return img, glow


# ---------------------------------------------------------------- models

JAR = None


def jar():
    global JAR
    if JAR is None:
        JAR = zipfile.ZipFile(sorted(glob.glob(str(ROOT / "build/moddev/artifacts/minecraft-patched-*-merged.jar")))[0])
    return JAR


def lichened(parent):
    """Vanilla block model {parent} (cube or slab/stairs) with a tinted lichen copy of its faces: #lichen on the weather side
    (north, west), #lichen_lee on the other two, #lichen_top on top, none underneath. Written as mechanical:block/lichened_{parent}."""
    m = json.loads(jar().read(f"assets/minecraft/models/block/{parent}.json"))
    els = []
    for e in m["elements"]:
        els.append(e)
        tex = {"up": "#lichen_top", "north": "#lichen", "west": "#lichen", "south": "#lichen_lee", "east": "#lichen_lee"}
        faces = {d: {**f, "texture": tex[d], "tintindex": 0} for d, f in e["faces"].items() if d in tex}
        if not faces:
            continue
        els.append({**{k: v for k, v in e.items() if k != "faces"}, "faces": faces})
    m["elements"] = els
    w(A / f"models/block/lichened_{parent}.json", m)


def cube(tex, extra=None, emissive=None):
    """A full block from per-face textures: tex = {face: texture}; extra = a second tinted layer per face (may leave faces
    out); emissive = an unshaded light-emitting layer per face."""
    faces = lambda texmap, more: {f: dict({"texture": "#" + texmap[f], "uv": [0, 0, 16, 16], "cullface": f}, **more) for f in texmap}
    layers = [{"from": [0, 0, 0], "to": [16, 16, 16], "faces": faces({f: f for f in tex}, {})}]
    textures = dict(tex)
    if extra:
        layers.append({"from": [0, 0, 0], "to": [16, 16, 16], "faces": faces({f: "x_" + f for f in extra}, {"tintindex": 0})})
        textures.update({"x_" + f: t for f, t in extra.items()})
    if emissive:
        layers.append({"from": [-0.01, -0.01, -0.01], "to": [16.01, 16.01, 16.01], "light_emission": 15, "shade": False,
                       "faces": faces({f: "e_" + f for f in emissive}, {})})
        textures.update({"e_" + f: t for f, t in emissive.items()})
    textures["particle"] = tex["north"]
    return {"parent": "minecraft:block/block", "textures": textures, "elements": layers}


SIDES = ("north", "south", "west", "east")


def tag_add(path, *values):
    data = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {"replace": False, "values": []}
    for v in values:
        if v not in data["values"]:
            data["values"].append(v)
    w(path, data)


def self_drop(block):
    w(D / f"mechanical/loot_table/blocks/{block}.json", {
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "condition": {"type": "minecraft:survives_explosion"}, "entries": [{"type": "minecraft:item", "name": M + block}]}],
        "random_sequence": M + "blocks/" + block})


def main():
    b = M + "block/"
    imgs = {
        "weathered_megalith": megalith(1), "weathered_megalith_2": megalith(2), "weathered_megalith_top": megalith(3, top=True),
        "weathered_megalith_lichen": lichen(1, LICHEN_1), "weathered_megalith_lichen_2": lichen(2, LICHEN_2),
        "weathered_megalith_lichen_lee": lichen(4, LICHEN_LEE), "weathered_megalith_lichen_top": lichen(3, LICHEN_TOP),
    }
    imgs["sun_carved_megalith"], _ = carved(4)
    for phase in ("dormant", "lit", "spent"):
        side, glow = heart_side(phase)
        top, tglow = heart_top(phase)
        suffix = "" if phase == "dormant" else "_" + phase
        if phase != "lit":
            imgs["dawnheart_stone" + suffix] = side
            imgs["dawnheart_stone_top" + suffix] = top
        else:
            imgs["dawnheart_stone_glow"] = glow
            imgs["dawnheart_stone_top_glow"] = tglow
    for name, img in imgs.items():
        img.save(TEX / f"{name}.png")
    if len(sys.argv) > 1:
        names = list(imgs)
        sheet = Image.new("RGBA", (len(names) * 170 + 10, 2 * 170 + 20), (40, 40, 40, 255))
        for i, n in enumerate(names):
            im = imgs[n]
            sheet.paste(im.resize((160, 160), Image.NEAREST), (10 + i * 170, 10), im.resize((160, 160), Image.NEAREST))
            tiled = Image.new("RGBA", (32, 32), (90, 90, 90, 255))
            for ox in (0, 16):
                for oy in (0, 16):
                    base = imgs["weathered_megalith"] if "lichen" in n else None
                    if base:
                        tiled.paste(base, (ox, oy))
                    tiled.paste(im, (ox, oy), im)
            sheet.paste(tiled.resize((160, 160), Image.NEAREST), (10 + i * 170, 190))
        sheet.save(sys.argv[1])

    # Weathered Megalith: two looks, each turned four ways, so a stone never shows one tile repeated
    for parent in ("cube", "slab", "slab_top", "stairs", "inner_stairs", "outer_stairs"):
        lichened(parent)
    stone = lambda side, lichen_: {"side": b + side, "top": b + "weathered_megalith_top", "bottom": b + "weathered_megalith_top",
                                   "lichen": b + lichen_, "lichen_lee": b + "weathered_megalith_lichen_lee",
                                   "lichen_top": b + "weathered_megalith_lichen_top"}
    looks = {"weathered_megalith": stone("weathered_megalith", "weathered_megalith_lichen"),
             "weathered_megalith_b": stone("weathered_megalith_2", "weathered_megalith_lichen_2")}
    for name, t in looks.items():
        cube_tex = {"down": t["bottom"], "up": t["top"], "north": t["side"], "south": t["side"], "west": t["side"], "east": t["side"],
                    "particle": t["side"], "lichen": t["lichen"], "lichen_lee": t["lichen_lee"], "lichen_top": t["lichen_top"]}
        w(A / f"models/block/{name}.json", {"parent": b + "lichened_cube", "textures": cube_tex})
    # two looks, never turned: the weather side stays north-west on every stone
    w(A / "blockstates/weathered_megalith.json", {"variants": {"": [{"model": b + m} for m in looks]}})
    t = dict(looks["weathered_megalith"], particle=looks["weathered_megalith"]["side"])
    for kind, models in (("slab", {"": "slab", "_top": "slab_top"}), ("stairs", {"": "stairs", "_inner": "inner_stairs", "_outer": "outer_stairs"})):
        name = f"weathered_megalith_{kind}"
        state = jar().read(f"assets/minecraft/blockstates/sandstone_{kind}.json").decode()
        state = state.replace(f"minecraft:block/sandstone_{kind}", b + name).replace('"minecraft:block/sandstone"', f'"{b}weathered_megalith"')
        w(A / f"blockstates/{name}.json", json.loads(state))
        for suffix, parent in models.items():
            w(A / f"models/block/{name}{suffix}.json", {"parent": b + "lichened_" + parent, "textures": t})
        loot = jar().read(f"data/minecraft/loot_table/blocks/sandstone_{kind}.json").decode().replace(f"minecraft:sandstone_{kind}", M + name)
        w(D / f"mechanical/loot_table/blocks/{name}.json", json.loads(loot.replace(f"minecraft:blocks/sandstone_{kind}", f"mechanical:blocks/{name}")))

    # Sun-Carved Megalith: the sun on the north face (the model's front), lichen on the other faces only
    side, top = b + "weathered_megalith", b + "weathered_megalith_top"
    w(A / "models/block/sun_carved_megalith.json", cube(
        {"down": top, "up": top, "north": b + "sun_carved_megalith", "south": side, "west": side, "east": side},
        {"up": b + "weathered_megalith_lichen_top", "south": b + "weathered_megalith_lichen_lee", "west": b + "weathered_megalith_lichen_lee",
         "east": b + "weathered_megalith_lichen_lee"}))
    turn = {"north": 0, "east": 90, "south": 180, "west": 270}
    w(A / "blockstates/sun_carved_megalith.json", {"variants": {f"facing={f}": {"model": b + "sun_carved_megalith", "y": y} if y else
                                                                {"model": b + "sun_carved_megalith"} for f, y in turn.items()}})

    # Dawnheart Stone: dormant, lit (the same with a glowing layer), spent
    heart = lambda s, t_: {"down": top, "up": b + t_, "north": b + s, "south": b + s, "west": b + s, "east": b + s}
    w(A / "models/block/dawnheart_stone.json", cube(heart("dawnheart_stone", "dawnheart_stone_top")))
    w(A / "models/block/dawnheart_stone_lit.json", cube(heart("dawnheart_stone", "dawnheart_stone_top"), None,
                                                        {f: b + ("dawnheart_stone_top_glow" if f == "up" else "dawnheart_stone_glow") for f in ("up",) + SIDES}))
    w(A / "models/block/dawnheart_stone_spent.json", cube(heart("dawnheart_stone_spent", "dawnheart_stone_top_spent")))
    w(A / "blockstates/dawnheart_stone.json", {"variants": {
        "phase=dormant": {"model": b + "dawnheart_stone"}, "phase=lit": {"model": b + "dawnheart_stone_lit"},
        "phase=spent": {"model": b + "dawnheart_stone_spent"}}})

    for block in ("weathered_megalith", "sun_carved_megalith"):
        self_drop(block)
    tag_add(D / "minecraft/tags/block/mineable/pickaxe.json", *(M + x for x in ("weathered_megalith", "weathered_megalith_slab",
                                                                                 "weathered_megalith_stairs", "sun_carved_megalith")))
    tag_add(D / "minecraft/tags/block/slabs.json", M + "weathered_megalith_slab")
    tag_add(D / "minecraft/tags/block/stairs.json", M + "weathered_megalith_stairs")
    tag_add(D / "minecraft/tags/item/slabs.json", M + "weathered_megalith_slab")
    tag_add(D / "minecraft/tags/item/stairs.json", M + "weathered_megalith_stairs")
    recipe = lambda name, pattern, result, count: w(D / f"mechanical/recipe/{name}.json", {
        "category": "building", "type": "minecraft:crafting_shaped", "pattern": pattern, "key": {"#": M + "weathered_megalith"},
        "result": {"id": M + result, "count": count}})
    recipe("weathered_megalith_slab", ["###"], "weathered_megalith_slab", 6)
    recipe("weathered_megalith_stairs", ["#  ", "## ", "###"], "weathered_megalith_stairs", 4)

    w(D / "mechanical/worldgen/structure/dawn_stones.json", {
        "type": M + "dawn_stones", "biomes": "#mechanical:has_structure/dawn_stones",
        "spawn_overrides": {}, "step": "surface_structures"})
    # ten summit tries per 16x16 chunks, and only where a summit over y 140 falls away on every side: a few per big mountain range
    w(D / "mechanical/worldgen/structure_set/dawn_stones.json", {
        "structures": [{"structure": M + "dawn_stones", "weight": 1}],
        "placement": {"type": "minecraft:random_spread", "salt": 610392847, "spacing": 27, "separation": 10}})
    w(D / "mechanical/tags/worldgen/biome/has_structure/dawn_stones.json", {"values": [
        "minecraft:stony_peaks", "minecraft:jagged_peaks", "minecraft:frozen_peaks", "minecraft:snowy_slopes", "minecraft:meadow",
        "minecraft:windswept_hills", M + "slate_highlands"]})

    lang_path = A / "lang/en_us.json"
    text = lang_path.read_text(encoding="utf-8")
    lang = {"block.mechanical.weathered_megalith": "Weathered Megalith",
            "block.mechanical.weathered_megalith_slab": "Weathered Megalith Slab",
            "block.mechanical.weathered_megalith_stairs": "Weathered Megalith Stairs",
            "block.mechanical.sun_carved_megalith": "Sun-Carved Megalith",
            "block.mechanical.dawnheart_stone": "Dawnheart Stone",
            "message.mechanical.dawnheart_stone.dormant": "The stone sleeps, cold and grey. It wakes at first light.",
            "message.mechanical.dawnheart_stone.chisel": "The stone glows with the dawn. A chisel could free a piece of its light.",
            "message.mechanical.dawnheart_stone.chipped": "You chip a Dawnstone from the waking stone.",
            "message.mechanical.dawnheart_stone.spent": "The stone is spent. Its light gathers again over three dawns.",
            "gui.mechanical.map.place.dawn_stones": "Dawn Stones",
            "gui.mechanical.map.places.dawn_stones": "Dawn Stones"}
    for k, v in lang.items():  # by text: the file mixes escaped and plain non-ASCII, keep it as it is
        if f'"{k}"' not in text:
            text = text.replace("{\n", f'{{\n  "{k}": "{v}",\n', 1)
    lang_path.write_text(text, encoding="utf-8")
    print("gen_dawn_stones: Weathered Megalith (+slab, stairs), Sun-Carved Megalith, Dawnheart Stone, dawn_stones structure + set + biome tag")


if __name__ == "__main__":
    main()
