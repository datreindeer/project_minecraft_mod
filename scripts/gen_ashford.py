"""Ashford, the burnt city (docs/warded-wood-ruins-plan.md §3): its blocks and the Ashford Chest's loot.

Blocks (Java: worldgen/Ashford.java): Charred Beam (hewn timber, alligator-checked char, axis), Charred Planks and
Charred Slab (burnt floorboards), Sooty Stone (fieldstone masonry blackened by the fire, 3 texture variants) with its
Slab and Stairs, Mossy Sooty Stone, Ash Layer (1-8 layers like snow, never melts) and the Ashford Chest (personal loot,
AshfordChest.java). Writes textures (drawn here from vanilla's cobblestone/planks shading, recoloured), blockstates,
models, item models, block loot, tags, lang and the chest loot table chests/ashford (26.x keys: modifier, condition).

Needs build/moddev/artifacts/minecraft-patched-*.jar (vanilla textures). Generator order: any time before
gen_block_items.py, gen_heightmap.py, gen_advancements.py, gen_loot_format.py and gen_registry.py.
Run: python scripts/gen_ashford.py
"""
import io
import json
import random
import zipfile
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
A, D = ROOT / "src/main/resources/assets/mechanical", ROOT / "src/main/resources/data"
TEX = A / "textures/block"
M = "mechanical:"
JAR = zipfile.ZipFile(next((ROOT / "build/moddev/artifacts").glob("minecraft-patched-*[0-9].jar")))


def w(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


def vanilla(name):
    return Image.open(io.BytesIO(JAR.read(f"assets/minecraft/textures/block/{name}.png"))).convert("RGBA")


def lum(c):
    return 0.299 * c[0] + 0.587 * c[1] + 0.114 * c[2]


def noise(seed, cell=4):
    """Tileable value noise 0..1 on 16x16 (bilinear between a wrapped grid of cell-sized steps)."""
    rnd = random.Random(seed)
    n = 16 // cell
    g = [[rnd.random() for _ in range(n)] for _ in range(n)]
    out = [[0.0] * 16 for _ in range(16)]
    for y in range(16):
        for x in range(16):
            gx, gy = x / cell, y / cell
            x0, y0 = int(gx) % n, int(gy) % n
            x1, y1 = (x0 + 1) % n, (y0 + 1) % n
            fx, fy = gx - int(gx), gy - int(gy)
            a = g[y0][x0] * (1 - fx) + g[y0][x1] * fx
            b = g[y1][x0] * (1 - fx) + g[y1][x1] * fx
            out[y][x] = a * (1 - fy) + b * fy
    return out


def ranks(img):
    """Each pixel's brightness as a 0..1 rank among the image's distinct brightness levels."""
    levels = sorted({round(lum(img.getpixel((x, y)))) for y in range(16) for x in range(16)})
    pos = {v: i / max(1, len(levels) - 1) for i, v in enumerate(levels)}
    return [[pos[round(lum(img.getpixel((x, y))))] for x in range(16)] for y in range(16)]


def put(img, x, y, c):
    img.putpixel((x, y), tuple(c[:3]) + (255,))


# ---------------------------------------------------------------- Sooty Stone
# Cobblestone's stones and joints, in a grey-brown fieldstone palette; soot settles as soft black clouds (darker in
# the joints) and a few stones keep their pale face. Three variants so a wall does not repeat.
STONE = [(44, 41, 39), (64, 60, 57), (84, 80, 75), (104, 99, 93), (122, 117, 110), (140, 134, 126), (158, 151, 141)]
SOOT = [(20, 18, 17), (28, 25, 23), (38, 34, 31), (48, 43, 39), (58, 52, 47), (70, 63, 57), (84, 76, 69)]


def sooty_stone(seed, soot):
    base = ranks(vanilla("cobblestone"))
    cloud = noise(seed, 8)
    fine = noise(seed + 7, 4)
    rnd = random.Random(seed)
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            r = base[y][x]
            i = min(6, int(r * 6.99))
            s = cloud[y][x] * 0.7 + fine[y][x] * 0.3
            if s > soot or (r < 0.3 and s > soot - 0.15):  # soot: its own darker scale, the stone's shading kept
                c = SOOT[max(0, min(6, i - (2 if s > soot + 0.2 else 1)))]
            else:
                c = STONE[i]
            if rnd.random() < 0.04 and r > 0.5:
                c = tuple(v + 10 for v in c)
            put(img, x, y, c)
    return img


def mossy(img, seed):
    """Moss from vanilla Mossy Cobblestone (the pixels it greens) laid over a stone texture."""
    cob, moss = vanilla("cobblestone"), vanilla("mossy_cobblestone")
    out = img.copy()
    for y in range(16):
        for x in range(16):
            a, b = cob.getpixel((x, y)), moss.getpixel((x, y))
            if b[1] > b[0] + 8 and a != b:
                l = lum(b)
                put(out, x, y, (int(l * 0.5), int(l * 0.66) + 4, int(l * 0.36)))
    return out


# ---------------------------------------------------------------- Charred Beam
# A hewn beam burnt to alligator char: columns of scales along the grain, each scale lit on its top-left and split from
# the next by a black crack; one column still shows scorched brown wood.
CHAR = [(14, 12, 11), (24, 20, 18), (33, 28, 24), (43, 36, 31), (56, 47, 40), (70, 59, 50)]
SCORCH = [(40, 26, 18), (56, 37, 24), (72, 48, 30), (90, 60, 38)]


def alligator(img, x0, x1, seed, lit=0):
    """Char scales between columns x0..x1: rows of short blocks along the grain (vertical), staggered, split by black
    cracks, each a little lit on its upper edge; now and then a speck of brown wood shows in a crack."""
    rnd = random.Random(seed)
    x = x0
    while x < x1:
        cw = min(rnd.choice((2, 3, 3, 4)), x1 - x)
        y = rnd.randrange(5)
        while y < 16 + 5:
            ch = rnd.choice((4, 5, 5, 6))
            shade = rnd.choice((2, 2, 3, 3, 4))
            for dy in range(ch):
                for dx in range(cw):
                    px, py = x + dx, (y + dy) % 16
                    if dx == cw - 1 and x + cw < x1:
                        c = CHAR[0] if rnd.random() > 0.08 else SCORCH[1]  # the grain splits deep
                    elif dy == ch - 1:
                        c = CHAR[1] if rnd.random() > 0.1 else SCORCH[0]  # across it, shallower
                    elif dy == 0:
                        c = CHAR[min(5, shade + 1 + lit)]
                    else:
                        c = CHAR[min(5, shade - (1 if rnd.random() < 0.25 else 0) + lit)]
                    put(img, px, py, c)
            y += ch
        x += cw


def charred_beam_side(seed=11):
    """Stripped dark oak's grain (hewn timber) burnt black: its shading on the char scale, the grain lines split deep,
    short cross checks across the grain (the alligator pattern), and a little brown left in the deepest cracks."""
    base = ranks(vanilla("stripped_dark_oak_log"))
    rnd = random.Random(seed)
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            r = base[y][x]
            put(img, x, y, CHAR[min(5, 1 + int(r * 4.6))])
    x = 1
    while x < 15:  # cross checks: 2-4 px long, staggered down the beam
        y = rnd.randrange(6)
        while y < 16:
            ln = rnd.choice((2, 3, 3, 4))
            if rnd.random() < 0.6:
                for dx in range(ln):
                    if x + dx < 15:
                        put(img, x + dx, y, CHAR[0])
                        if y + 1 < 16 and rnd.random() < 0.5:
                            put(img, x + dx, (y + 1) % 16, CHAR[4])  # the scale's lit lip below the check
            y += rnd.choice((4, 5, 6))
        x += rnd.choice((2, 3))
    for _ in range(5):
        put(img, rnd.randrange(1, 15), rnd.randrange(16), SCORCH[1])
    for y in range(16):  # the arrises
        put(img, 0, y, CHAR[1])
        put(img, 15, y, CHAR[1])
    return img


def charred_beam_end(seed=12):
    """End grain burnt in from the edge: a black rim of uneven depth, the rings dark brown inside, split by checks."""
    rnd = random.Random(seed)
    img = Image.new("RGBA", (16, 16))
    depth = [[1 + (rnd.random() < 0.4) for _ in range(16)] for _ in range(4)]
    for y in range(16):
        for x in range(16):
            edge = min(x, y, 15 - x, 15 - y)
            side = 0 if y == edge else 1 if 15 - x == edge else 2 if 15 - y == edge else 3
            along = x if side in (0, 2) else y
            if edge < depth[side][along]:
                c = CHAR[1] if rnd.random() < 0.7 else CHAR[3]
            else:
                ring = abs(x - 7.5) + abs(y - 7.5) * 0.8 + rnd.random() * 0.8
                c = SCORCH[1] if int(ring) % 3 == 0 else SCORCH[0] if rnd.random() < 0.7 else CHAR[2]
            put(img, x, y, c)
    for (x, y) in [(7, 2), (7, 3), (8, 4), (12, 8), (13, 8), (11, 7), (4, 10), (3, 11), (8, 12), (8, 13)]:  # checks
        put(img, x, y, CHAR[0])
    return img


# ---------------------------------------------------------------- Charred Planks
# Vanilla's plank layout (four boards, their joints and nails), each board burnt a little differently: most to char
# scales, some only scorched brown along the grain.
def charred_planks(seed=21):
    base = ranks(vanilla("spruce_planks"))
    rnd = random.Random(seed)
    img = Image.new("RGBA", (16, 16))
    for board in range(4):
        burnt = board != 1 and not (board == 3 and seed % 2)
        for y in range(board * 4, board * 4 + 4):
            for x in range(16):
                r = base[y][x]
                if y % 4 == 3:
                    c = CHAR[0]  # the gap between boards
                elif burnt:
                    c = CHAR[min(5, 2 + int(r * 2.99) + (1 if y % 4 == 0 else 0))]
                else:
                    c = SCORCH[min(3, int(r * 3.99))]
                put(img, x, y, c)
        if burnt:  # cross cracks of the char, at random along the board
            for cx in rnd.sample(range(16), 4):
                for y in range(board * 4, board * 4 + 3):
                    put(img, cx, y, CHAR[0])
        else:  # scorched at the ends where the burnt boards meet
            for y in range(board * 4, board * 4 + 3):
                for x in range(16):
                    if rnd.random() < 0.18:
                        put(img, x, y, CHAR[2])
    return img


# ---------------------------------------------------------------- Ash Layer
ASH = [(62, 59, 56), (74, 71, 67), (86, 82, 77), (98, 94, 88), (112, 107, 100)]


def ash(seed=31):
    rnd = random.Random(seed)
    n = noise(seed, 4)
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            v = n[y][x] * 0.7 + rnd.random() * 0.3
            put(img, x, y, ASH[min(4, int(v * 4.99))])
    for _ in range(7):  # bits of charcoal, 1x1 and 2x1
        x, y = rnd.randrange(16), rnd.randrange(16)
        put(img, x, y, CHAR[1])
        if rnd.random() < 0.6:
            put(img, (x + 1) % 16, y, CHAR[3])
    for _ in range(5):  # white flecks of burnt-out ember
        put(img, rnd.randrange(16), rnd.randrange(16), (146, 141, 133))
    return img


# ---------------------------------------------------------------- Ashford Chest
# Smoke-darkened oak boards under two iron bands, a heavy lock plate; the lid seam at the model's height 10 (row 6).
WOOD = [(36, 26, 19), (50, 36, 25), (64, 46, 31), (78, 57, 38), (92, 68, 45)]
IRON = [(30, 30, 33), (52, 52, 56), (76, 75, 78), (100, 98, 100)]
RUST = (104, 58, 34)


def chest_face(seed, kind):
    rnd = random.Random(seed)
    base = ranks(vanilla("dark_oak_planks"))
    smoke = noise(seed, 8)
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            i = min(4, int(base[y][x] * 4.99))
            if smoke[y][x] > 0.6 and i > 0:
                i -= 1
            if y >= 12 and smoke[y][x] > 0.3 and i > 0:  # soot rose from the floor
                i -= 1
            put(img, x, y, WOOD[i])
    bands = (3, 12) if kind != "side" else (2, 13)
    for bx in bands:
        for y in range(16):
            c = IRON[2] if y % 5 else IRON[3]  # a rivet every five
            if rnd.random() < 0.15:
                c = RUST
            put(img, bx, y, c)
            put(img, bx + (1 if bx < 8 else -1), y, IRON[1])
    if kind in ("front", "side"):
        for x in range(16):
            put(img, x, 6, WOOD[0])  # the lid seam
    if kind == "front":  # the lock plate over the seam
        for y in range(5, 10):
            for x in range(6, 10):
                edge = x in (6, 9) or y in (5, 9)
                put(img, x, y, IRON[1] if edge else IRON[2])
        put(img, 7, 7, IRON[0])
        put(img, 7, 8, IRON[0])
        put(img, 8, 6, RUST)
    for x in range(16):  # the box's dark bottom edge
        put(img, x, 15, WOOD[0])
    return img


def textures():
    for i, (seed, soot) in enumerate(((101, 0.62), (202, 0.6), (303, 0.66))):
        img = sooty_stone(seed, soot)
        img.save(TEX / f"sooty_stone{'' if i == 0 else '_' + str(i + 1)}.png")
        if i == 0:
            mossy(img, seed).save(TEX / "mossy_sooty_stone.png")
    charred_beam_side().save(TEX / "charred_beam.png")
    charred_beam_end().save(TEX / "charred_beam_top.png")
    charred_planks().save(TEX / "charred_planks.png")
    ash().save(TEX / "ash_layer.png")
    for kind, seed in (("front", 41), ("side", 42), ("top", 43)):
        chest_face(seed, kind).save(TEX / f"ashford_chest_{kind}.png")


# ---------------------------------------------------------------- models and blockstates
def model(name, parent, **tex):
    w(A / f"models/block/{name}.json", {"parent": parent, "textures": {k: (v if ":" in v else M + "block/" + v) for k, v in tex.items()}})


def item(name, model_ref=None):
    w(A / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": model_ref or M + "block/" + name}})


def blockstates():
    # Charred Beam
    model("charred_beam", "minecraft:block/cube_column", end="charred_beam_top", side="charred_beam")
    model("charred_beam_horizontal", "minecraft:block/cube_column_horizontal", end="charred_beam_top", side="charred_beam")
    w(A / "blockstates/charred_beam.json", {"variants": {
        "axis=y": {"model": M + "block/charred_beam"},
        "axis=z": {"model": M + "block/charred_beam_horizontal", "x": 90},
        "axis=x": {"model": M + "block/charred_beam_horizontal", "x": 90, "y": 90}}})
    item("charred_beam")
    # Charred Planks and Slab
    model("charred_planks", "minecraft:block/cube_all", all="charred_planks")
    w(A / "blockstates/charred_planks.json", {"variants": {"": {"model": M + "block/charred_planks"}}})
    item("charred_planks")
    slab("charred_slab", "charred_planks", "charred_planks")
    stairs("charred_stairs", "charred_planks")
    # Charred Post: a fence of the beam's char, for the thin posts and rails of the burnt timber frames
    model("charred_post", "minecraft:block/fence_post", texture="charred_beam")
    model("charred_post_side", "minecraft:block/fence_side", texture="charred_beam")
    model("charred_post_inventory", "minecraft:block/fence_inventory", texture="charred_beam")
    w(A / "blockstates/charred_post.json", {"multipart": [{"apply": {"model": M + "block/charred_post"}}] + [
        {"when": {d: "true"}, "apply": {"model": M + "block/charred_post_side", **({"y": y} if y else {}), "uvlock": True}}
        for d, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270))]})
    item("charred_post", M + "block/charred_post_inventory")
    # Sooty Stone: three textures, each also turned (stone has no grain)
    for i, suffix in enumerate(("", "_2", "_3")):
        model("sooty_stone" + suffix, "minecraft:block/cube_all", all="sooty_stone" + suffix)
    w(A / "blockstates/sooty_stone.json", {"variants": {"": [
        {"model": M + "block/sooty_stone" + s, **({"y": y} if y else {})} for s in ("", "_2", "_3") for y in (0, 180)]}})
    item("sooty_stone")
    slab("sooty_stone_slab", "sooty_stone", "sooty_stone")
    stairs("sooty_stone_stairs", "sooty_stone")
    model("mossy_sooty_stone", "minecraft:block/cube_all", all="mossy_sooty_stone")
    w(A / "blockstates/mossy_sooty_stone.json", {"variants": {"": [{"model": M + "block/mossy_sooty_stone"},
                                                                   {"model": M + "block/mossy_sooty_stone", "y": 180}]}})
    item("mossy_sooty_stone")
    # Ash Layer: vanilla's snow heights, retextured
    for h in range(2, 16, 2):
        model(f"ash_layer_height{h}", f"minecraft:block/snow_height{h}", texture="ash_layer", particle="ash_layer")
    model("ash_layer_block", "minecraft:block/cube_all", all="ash_layer")
    w(A / "blockstates/ash_layer.json", {"variants": {f"layers={n}": {"model": M + (f"block/ash_layer_height{n * 2}" if n < 8 else "block/ash_layer_block")}
                                                      for n in range(1, 9)}})
    item("ash_layer", M + "block/ash_layer_height2")
    # Ashford Chest: a box 1..15 x 0..14 with the lock plate standing out, front to the north
    f = lambda tex, uv: {"texture": tex, "uv": uv}
    w(A / "models/block/ashford_chest.json", {"parent": "minecraft:block/block", "textures": {
        "particle": M + "block/ashford_chest_side", "side": M + "block/ashford_chest_side", "front": M + "block/ashford_chest_front",
        "top": M + "block/ashford_chest_top"}, "elements": [
        {"from": [1, 0, 1], "to": [15, 14, 15], "faces": {
            "north": f("#front", [1, 2, 15, 16]), "south": f("#side", [1, 2, 15, 16]), "east": f("#side", [1, 2, 15, 16]),
            "west": f("#side", [1, 2, 15, 16]), "up": f("#top", [1, 1, 15, 15]), "down": {**f("#top", [1, 1, 15, 15]), "cullface": "down"}}},
        {"from": [6.5, 6, 0.5], "to": [9.5, 10, 1], "faces": {d: f("#front", [6, 5, 10, 9]) for d in ("north", "east", "west", "up", "down")}}]})
    w(A / "blockstates/ashford_chest.json", {"variants": {f"facing={d}": {"model": M + "block/ashford_chest", **({"y": y} if y else {})}
                                                          for d, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270))}})
    item("ashford_chest")


def slab(name, full, tex):
    model(name, "minecraft:block/slab", bottom=tex, top=tex, side=tex)
    model(name + "_top", "minecraft:block/slab_top", bottom=tex, top=tex, side=tex)
    w(A / f"blockstates/{name}.json", {"variants": {"type=bottom": {"model": M + "block/" + name}, "type=top": {"model": M + "block/" + name + "_top"},
                                                   "type=double": {"model": M + "block/" + full}}})
    item(name)


def stairs(name, tex):
    for suffix, parent in (("", "stairs"), ("_inner", "inner_stairs"), ("_outer", "outer_stairs")):
        model(name + suffix, "minecraft:block/" + parent, bottom=tex, top=tex, side=tex)
    variants = {}
    for facing, fy in (("east", 0), ("south", 90), ("west", 180), ("north", 270)):
        for half in ("bottom", "top"):
            for shape in ("straight", "inner_left", "inner_right", "outer_left", "outer_right"):
                m = name + ("" if shape == "straight" else "_inner" if shape.startswith("inner") else "_outer")
                y = fy
                if shape.endswith("left"):
                    y += 270 if half == "bottom" else 0
                elif shape.endswith("right") and half == "top":
                    y += 90
                v = {"model": M + "block/" + m}
                if half == "top":
                    v["x"] = 180
                if y % 360:
                    v["y"] = y % 360
                if half == "top" or y % 360:
                    v["uvlock"] = True
                variants[f"facing={facing},half={half},shape={shape}"] = v
    w(A / f"blockstates/{name}.json", {"variants": variants})
    item(name)


# ---------------------------------------------------------------- loot, tags, lang
def drop_self(name, silk_only=False):
    w(D / f"mechanical/loot_table/blocks/{name}.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [
        {"type": "minecraft:item", "name": M + name}], "condition": {"type": "minecraft:survives_explosion"}}],
        "random_sequence": f"mechanical:blocks/{name}"})


def drop_slab(name):
    w(D / f"mechanical/loot_table/blocks/{name}.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [
        {"type": "minecraft:item", "name": M + name, "modifier": [
            {"type": "minecraft:set_count", "count": 2, "condition": {"type": "minecraft:match_block", "blocks": M + name, "state": {"type": "double"}}},
            {"type": "minecraft:explosion_decay"}]}]}], "random_sequence": f"mechanical:blocks/{name}"})


def loot():
    for n in ("charred_beam", "charred_planks", "charred_stairs", "charred_post", "sooty_stone", "sooty_stone_stairs", "mossy_sooty_stone"):
        drop_self(n)
    drop_slab("charred_slab")
    drop_slab("sooty_stone_slab")
    # Ash Layer: one per layer, with a shovel (like snow); by hand it just scatters
    w(D / "mechanical/loot_table/blocks/ash_layer.json", {"type": "minecraft:block", "pools": [{"rolls": 1,
        "condition": {"type": "minecraft:match_tool", "predicate": {"items": "#minecraft:shovels"}},
        "entries": [{"type": "minecraft:item", "name": M + "ash_layer", "modifier": [
            {"type": "minecraft:set_count", "count": n, "condition": {"type": "minecraft:match_block", "blocks": M + "ash_layer", "state": {"layers": str(n)}}}
            for n in range(1, 9)]}]}], "random_sequence": "mechanical:blocks/ash_layer"})
    # the chest cannot be broken in survival (AshfordChest): nothing to drop
    # chests/ashford: what a burnt house still held. Basics, a few coins, now and then a Stone Age tool.
    cnt = lambda lo, hi: [{"type": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": lo, "max": hi}}]
    entry = lambda name, weight, lo=1, hi=1: {"type": "minecraft:item", "name": name, "weight": weight, **({"modifier": cnt(lo, hi)} if hi > 1 else {})}
    w(D / "mechanical/loot_table/chests/ashford.json", {"type": "minecraft:chest", "pools": [
        {"rolls": {"type": "minecraft:uniform", "min": 3, "max": 5}, "entries": [
            entry(M + "plant_fibre", 8, 2, 6), entry(M + "twine", 6, 1, 4), entry(M + "cordage", 4, 1, 2),
            entry("minecraft:flint", 7, 1, 3), entry("minecraft:stick", 7, 2, 6), entry("minecraft:charcoal", 5, 1, 4),
            entry(M + "charred_beam", 2, 1, 2), entry(M + "jerky", 3, 1, 3), entry(M + "dried_berries", 4, 1, 4),
            entry(M + "hazelnuts", 4, 2, 5), entry(M + "dried_fish", 3, 1, 2), entry("minecraft:bread", 1, 1, 2),
            entry(M + "copper_coin", 5, 1, 4)]},
        {"rolls": 1, "entries": [{"type": "minecraft:empty", "weight": 82}, entry(M + "silver_coin", 10),
                                 entry(M + "flint_knife", 3), entry(M + "flint_axe", 2), entry(M + "crude_stone_axe", 2), entry(M + "flint_spear", 1)]}],
        "random_sequence": "mechanical:chests/ashford"})


def tag(path, *values):
    p = D / path
    t = json.loads(p.read_text(encoding="utf-8")) if p.exists() else {"values": []}
    for v in values:
        if v not in t["values"]:
            t["values"].append(v)
    w(p, t)


def tags():
    tag("minecraft/tags/block/mineable/pickaxe.json", *(M + n for n in ("sooty_stone", "sooty_stone_slab", "sooty_stone_stairs", "mossy_sooty_stone")))
    tag("minecraft/tags/block/mineable/axe.json", *(M + n for n in ("charred_beam", "charred_planks", "charred_slab", "charred_stairs", "charred_post")))
    tag("minecraft/tags/block/mineable/shovel.json", M + "ash_layer")
    for kind in ("block", "item"):
        tag(f"minecraft/tags/{kind}/slabs.json", M + "charred_slab", M + "sooty_stone_slab")
        tag(f"minecraft/tags/{kind}/stairs.json", M + "sooty_stone_stairs", M + "charred_stairs")
        tag(f"minecraft/tags/{kind}/fences.json", M + "charred_post")


LANG = {
    "block.mechanical.charred_beam": "Charred Beam",
    "block.mechanical.charred_planks": "Charred Planks",
    "block.mechanical.charred_slab": "Charred Slab",
    "block.mechanical.charred_stairs": "Charred Stairs",
    "block.mechanical.charred_post": "Charred Post",
    "place.mechanical.ashford": "Ashford",
    "gui.mechanical.map.place.ashford": "Ashford",
    "gui.mechanical.map.places.ashford": "Ashford",
    "gui.mechanical.loading.ashford": "Burning Ashford to the ground",
    # the same as gen_advancements.py writes, so this script alone keeps the file's order and escapes
    "advancements.mechanical.stone_age.ashes_of_ashford.title": "Ashes of Ashford",
    "advancements.mechanical.stone_age.ashes_of_ashford.description":
        "Find Ashford, the burnt town of The Warded Wood, and walk in through the gap in its broken wall",
    "block.mechanical.sooty_stone": "Sooty Stone",
    "block.mechanical.sooty_stone_slab": "Sooty Stone Slab",
    "block.mechanical.sooty_stone_stairs": "Sooty Stone Stairs",
    "block.mechanical.mossy_sooty_stone": "Mossy Sooty Stone",
    "block.mechanical.ash_layer": "Ash Layer",
    "block.mechanical.ashford_chest": "Ashford Chest",
    "block.mechanical.ashford_chest.desc": "Whatever is left in it is yours alone",
}


def lang():
    p = A / "lang/en_us.json"
    text = p.read_text(encoding="utf-8")
    d = json.loads(text)
    d.update(LANG)
    # keep the file's \\u escapes (gen_usable_furniture restores them the same way)
    p.write_text(json.dumps(d, indent=2, ensure_ascii=True) + "\n", encoding="utf-8")


if __name__ == "__main__":
    textures()
    blockstates()
    loot()
    tags()
    lang()
    print("ashford: blocks, chest and loot written")
