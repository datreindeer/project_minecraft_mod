"""The Dawn Stones (worldgen/DawnStones.java, worldgen/DawnheartStone.java): Weathered Megalith (+ slab, stairs), the
Sun-Carved Megalith and the Dawnheart Stone: textures, blockstates, models, loot tables, tags, recipes, the structure +
structure set + biome tag, and lang.

Weathered Megalith: old grey stone, rain-runnelled and pitted, with a lichen overlay (map lichen with its black rims, orange
wall lichen, grey crust) that client.SeasonalFoliage tints with the winter frost filter, so it dulls and greys in the cold.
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

ROOT = Path(__file__).resolve().parent.parent
R = ROOT / "src/main/resources"
A, D = R / "assets/mechanical", R / "data"
M = "mechanical:"
TEX = A / "textures/block"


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
    for y in range(16):
        for x in range(16):
            v[y][x] = (4.2 + (smooth(x, y, 8, salt) - 0.5) * 2.6 + (smooth(x, y, 4, salt + 1) - 0.5) * 1.5
                       + (smooth(x, y, 2, salt + 2) - 0.5) * 0.5 + (h(x, y, salt + 3) - 0.5) * 0.55)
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

MAP = [hexc(c) for c in ("858d6c", "9da583", "b5bc98", "c9cdad", "d9dcc2")]
RIM = hexc("5c5f4d")
ORANGE = [hexc(c) for c in ("97683e", "b27e4b", "c99860", "dcb27c")]
CRUST = [hexc(c) for c in ("8e938b", "a9ada3", "c4c7bc")]


def lichen(salt, patches):
    """patches: (x, y, radius, kind) with kind map / orange / crust. Blobs with lobed edges; map lichen ringed in black."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for i, (px, py, r, kind) in enumerate(patches):
        for y in range(16):
            for x in range(16):
                dx, dy = wrap(x + 0.5 - px), wrap(y + 0.5 - py)
                a = math.atan2(dy, dx)
                lobe = 1 + 0.1 * math.sin(3 * a + i * 1.7) + 0.07 * math.sin(7 * a + i) + (smooth(x, y, 2, salt + 80 + i) - 0.5) * 0.45
                d = math.hypot(dx, dy) / (r * lobe)
                if d >= 1:
                    continue
                n = smooth(x, y, 2, salt + 30 + i) * 0.6 + h(x, y, salt + 40 + i) * 0.4
                if kind == "map":
                    if d > 0.8:
                        c = RIM if h(x, y, salt + 50) < 0.75 else MAP[0]
                    else:
                        # areoles: small cells, lighter in the middle of each, with dark cracks between
                        c = MAP[1 + min(3, int(n * 3.6 + (0.8 - d) * 0.8))]
                        if h(x, y, salt + 51) < 0.12:
                            c = MAP[0]
                elif kind == "orange":
                    c = ORANGE[min(3, int((1 - d) * 2.2 + n * 1.8))]
                else:
                    if d > 0.7 and h(x, y, salt + 52) < 0.5:
                        continue  # crust thins out at its edge
                    c = CRUST[min(2, int(n * 3))]
                img.putpixel((x, y), c + (255,))
    # scattered specks: young thalli
    for k in range(3):
        x, y = int(h(k, 1, salt + 60) * 16), int(h(k, 2, salt + 60) * 16)
        if img.getpixel((x, y))[3] == 0:
            img.putpixel((x, y), (ORANGE[1] if k % 3 == 0 else MAP[2]) + (255,))
    return img


LICHEN_1 = [(4.0, 3.5, 2.3, "map"), (12.5, 12.0, 1.5, "crust"), (11.5, 4.0, 0.9, "orange")]
LICHEN_2 = [(10.5, 7.5, 2.5, "map"), (3.0, 13.0, 0.9, "orange"), (2.5, 2.5, 1.4, "crust")]
LICHEN_TOP = [(5.0, 10.0, 2.9, "map"), (11.0, 4.0, 1.9, "map"), (12.0, 12.5, 1.0, "orange"), (8.0, 14.5, 1.2, "crust")]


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

# crystals on the side, back to front: base x, base y, tip x, tip y, half width
CRYSTALS = [(10.8, 14.5, 13.6, 4.0, 1.9), (5.0, 14.5, 2.2, 5.5, 1.8), (7.8, 14.5, 7.3, 1.0, 2.5), (9.7, 14.5, 10.5, 9.0, 1.2)]
LIGHT = (-0.6, -0.8)  # from the top left


def crystal_at(x, y):
    """(index, shade 0..7 of the facet, u up the crystal 0..1, s across -1..1) of the frontmost crystal at x, y, or None.
    A hexagonal prism seen from the side: lit left face, front face, shaded right face, then a three-faceted point."""
    hit = None
    px, py = x + 0.5, y + 0.5
    for i, (bx, by, tx, ty, hw) in enumerate(CRYSTALS):
        ax, ay = tx - bx, ty - by
        L = math.hypot(ax, ay)
        ux, uy = ax / L, ay / L
        u = ((px - bx) * ux + (py - by) * uy) / L
        s = ((px - bx) * -uy + (py - by) * ux) / hw  # across: negative on the left
        if u < 0 or u > 1:
            continue
        neck = 0.8
        width = 1 if u < neck else (1 - u) / (1 - neck)
        if abs(s) > width:
            continue
        if u < neck:
            shade = 4.4 if s < -0.33 else 3.3 if s < 0.4 else 2.0
        else:
            shade = 6.0 if s < -0.15 * width else 4.6 if s < 0.4 * width else 3.0
        if abs(abs(s) - width) < 0.28 and u < neck:
            shade -= 0.8  # the prism's edge
        hit = (i, shade, u, s)
    return hit


def heart_side(phase):
    img = paint(stone_values(5), 5)
    glow = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    # carved rays fanning out from the crystal, worn; they glow with it at dawn
    for ang in (-150, -118, -62, -30, 200, 340):
        a = math.radians(ang)
        for k in range(8):
            d = 6.0 + k * 0.55
            x, y = int(7.5 + math.cos(a) * d * 1.05), int(9.5 + math.sin(a) * d * 0.95)
            if not (0 <= x < 16 and 0 <= y < 16) or crystal_at(x, y) or h(x, y, 94) < 0.15:
                continue
            img.putpixel((x, y), STONE[2] + (255,))
            if x + 1 < 16 and y + 1 < 16 and not crystal_at(x + 1, y + 1):
                img.putpixel((x + 1, y + 1), STONE[6] + (255,))
            if phase == "lit":
                glow.putpixel((x, y), RAY + (255,))
    for y in range(16):
        for x in range(16):
            c = crystal_at(x, y)
            if c is None:
                if any(crystal_at(x + dx, y + dy) for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                    img.putpixel((x, y), STONE[1] + (255,))  # the socket it grew in
                continue
            i, shade, u, s = c
            if phase == "spent":
                # chipped out: a raw hollow, the upper left inner wall in shadow, the lower right one fresh pale stone,
                # dull stubs left at the root
                if u < 0.14 and h(x, y, 95) < 0.8:
                    col = SLEEP[max(0, min(7, round(shade)))]
                elif s > 0.45 or (u < 0.3 and s > 0):
                    col = FRESH[2 if s > 0.75 else 1]
                elif s < -0.5:
                    col = HOLLOW[0]
                else:
                    col = HOLLOW[1 + int(u * 2.5) % 3]
                img.putpixel((x, y), col + (255,))
                continue
            k = shade + (h(x, y, 96) - 0.5) * 0.6 - (0.7 if u < 0.12 else 0)
            img.putpixel((x, y), SLEEP[max(0, min(7, round(k)))] + (255,))
            if phase == "lit":
                glow.putpixel((x, y), GOLD[max(0, min(7, round(k + 1.2)))] + (255,))
    if phase == "lit":
        for x, y in ((7, 2), (2, 6), (13, 5)):  # the points flare
            if crystal_at(x, y):
                glow.putpixel((x, y), GOLD[7] + (255,))
    return img, glow


def heart_top(phase):
    img = paint(stone_values(6, top=True), 6)
    glow = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    # the crystal points from above: hexagons split into six facets, each shaded by the way it faces
    ends = [(8.0, 7.0, 3.8), (3.8, 11.8, 2.4), (12.3, 11.6, 2.6)]
    for y in range(16):
        for x in range(16):
            best = None
            for ex, ey, r in ends:
                dx, dy = x + 0.5 - ex, y + 0.5 - ey
                a = math.atan2(dy, dx)
                sector = round(a / (math.pi / 3))
                d = math.hypot(dx, dy) * math.cos(a - sector * math.pi / 3) / (r * 0.87)
                if d < 1 and (best is None or d < best[0]):
                    best = (d, sector * math.pi / 3)
            if best is None:
                if any(math.hypot(x + 0.5 - ex, y + 0.5 - ey) < r + 0.9 for ex, ey, r in ends):
                    img.putpixel((x, y), STONE[1] + (255,))
                continue
            d, facing = best
            lit = -(math.cos(facing) * LIGHT[0] + math.sin(facing) * LIGHT[1])  # 1 facing the light, -1 away
            if phase == "spent":
                col = (FRESH[1] if lit < -0.3 else HOLLOW[1]) if d > 0.7 else HOLLOW[0 if lit > 0 else 2]
                img.putpixel((x, y), col + (255,))
                continue
            k = 4.0 + lit * 2.3 - (1.6 if d > 0.82 else 0) + (h(x, y, 97) - 0.5) * 0.4
            img.putpixel((x, y), SLEEP[max(0, min(7, round(k)))] + (255,))
            if phase == "lit":
                glow.putpixel((x, y), GOLD[max(0, min(7, round(k + 1.3)))] + (255,))
    return img, glow


# ---------------------------------------------------------------- models

JAR = None


def jar():
    global JAR
    if JAR is None:
        JAR = zipfile.ZipFile(sorted(glob.glob(str(ROOT / "build/moddev/artifacts/minecraft-patched-*-merged.jar")))[0])
    return JAR


def lichened(parent):
    """Vanilla block model {parent} (cube or slab/stairs) with a tinted lichen copy of every face: #lichen on the sides,
    #lichen_top on top and bottom. Written as mechanical:block/lichened_{parent}."""
    m = json.loads(jar().read(f"assets/minecraft/models/block/{parent}.json"))
    els = []
    for e in m["elements"]:
        els.append(e)
        faces = {d: {**f, "texture": "#lichen_top" if d in ("up", "down") else "#lichen", "tintindex": 0} for d, f in e["faces"].items()}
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
        "weathered_megalith_lichen_top": lichen(3, LICHEN_TOP),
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
                                   "lichen": b + lichen_, "lichen_top": b + "weathered_megalith_lichen_top"}
    looks = {"weathered_megalith": stone("weathered_megalith", "weathered_megalith_lichen"),
             "weathered_megalith_b": stone("weathered_megalith_2", "weathered_megalith_lichen_2")}
    for name, t in looks.items():
        cube_tex = {"down": t["bottom"], "up": t["top"], "north": t["side"], "south": t["side"], "west": t["side"], "east": t["side"],
                    "particle": t["side"], "lichen": t["lichen"], "lichen_top": t["lichen_top"]}
        w(A / f"models/block/{name}.json", {"parent": b + "lichened_cube", "textures": cube_tex})
    w(A / "blockstates/weathered_megalith.json", {"variants": {"": [{"model": b + m, "y": y} for m in looks for y in (0, 90, 180, 270)]}})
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
        {"up": b + "weathered_megalith_lichen_top", "south": b + "weathered_megalith_lichen", "west": b + "weathered_megalith_lichen_2",
         "east": b + "weathered_megalith_lichen"}))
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
    # one try per 36x36 chunks, and only where a summit over y 160 falls away on every side: a few per big mountain range
    w(D / "mechanical/worldgen/structure_set/dawn_stones.json", {
        "structures": [{"structure": M + "dawn_stones", "weight": 1}],
        "placement": {"type": "minecraft:random_spread", "salt": 610392847, "spacing": 36, "separation": 14}})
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
