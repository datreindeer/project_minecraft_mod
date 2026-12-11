"""The roadside ruins of The Warded Wood (worldgen/WardRoadside.java, docs/warded-wood-ruins-plan.md §4): Pilgrim Shrines
(Headless Statue, Statue Head, Offering Bowl) and Sunken Waystations (Old Milestone, Old Manger). Writes their textures,
models, blockstates, item definitions, block loot tables, mineable tags, the worldgen feature that places them and the
lang lines. The Old Bridge uses vanilla stone only (worldgen/OldBridge.java).
Needs build/moddev/artifacts/minecraft-patched-*.jar (vanilla textures). Any time before gen_registry.
Run: python scripts/gen_ward_roadside.py
"""
import io
import json
import random
import zipfile
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
A, D = RES / "assets/mechanical", RES / "data"
TB = A / "textures/block"
S = "mechanical:"
JAR = zipfile.ZipFile(next((ROOT / "build/moddev/artifacts").glob("minecraft-patched-*[0-9].jar")))
MOSS = [(58, 72, 34), (72, 88, 40), (86, 104, 46), (100, 118, 54), (116, 134, 62)]
LICHEN = [(150, 152, 118), (168, 170, 132), (128, 134, 104)]


def w(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8", newline="\n")


def vanilla(name):
    return Image.open(io.BytesIO(JAR.read(f"assets/minecraft/textures/block/{name}.png"))).convert("RGBA")


def lum(c):
    return 0.299 * c[0] + 0.587 * c[1] + 0.114 * c[2]


def put(img, x, y, c):
    img.putpixel((x, y), tuple(int(max(0, min(255, v))) for v in c[:3]) + (255,))


def shade(c, k):
    return tuple(max(0, min(255, round(v * k))) for v in c[:3]) + (255,)


def noise(seed, cell=4):
    """Tileable value noise 0..1 on 16x16."""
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


# ---------------------------------------------------------------- stone: old pale statue stone, weathered
STATUE = [(92, 90, 84), (108, 106, 99), (122, 120, 112), (136, 133, 124), (150, 147, 137), (163, 159, 148)]


def worn_stone(seed, base="stone", palette=STATUE, moss_below=None, moss_top=0, lichen=0.025, thr=0.45):
    """A pale, rain-streaked stone: vanilla base's shading in our palette, darker streaks running down from the top,
    moss rising from the foot (rows >= moss_below) and caught on the top rows, specks of lichen."""
    src = vanilla(base)
    levels = sorted({round(lum(src.getpixel((x, y)))) for y in range(16) for x in range(16)})
    rank = {v: i / max(1, len(levels) - 1) for i, v in enumerate(levels)}
    rnd = random.Random(seed)
    cloud, fine = noise(seed, 8), noise(seed + 3, 4)
    streak = [rnd.random() for _ in range(16)]
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            r = rank[round(lum(src.getpixel((x, y))))] * 0.6 + cloud[y][x] * 0.25 + fine[y][x] * 0.15
            i = max(0, min(len(palette) - 1, int(r * len(palette))))
            if streak[x] > 0.8 and rnd.random() < 0.75:  # rain streaks down the face
                i = max(0, i - 2)
            c = palette[i]
            if rnd.random() < lichen:
                c = LICHEN[rnd.randrange(3)]
            m = moss_below is not None and y >= moss_below and (cloud[y][x] + (y - moss_below) * 0.12) > 0.55
            if m or (y < moss_top and fine[y][x] > thr):
                c = MOSS[rnd.randrange(len(MOSS))]
            put(img, x, y, c)
    return img


def folds(img, xs, seed):
    """Vertical robe folds: a dark crease with a lit edge beside it."""
    rnd = random.Random(seed)
    for x in xs:
        for y in range(16):
            if rnd.random() < 0.85:
                put(img, x, y, shade(img.getpixel((x, y)), 0.74))
                if x + 1 < 16:
                    put(img, x + 1, y, shade(img.getpixel((x + 1, y)), 1.1))
    return img


def statue_textures():
    lower = folds(worn_stone(11, moss_below=11), (3, 7, 10, 13), 1)
    upper = folds(worn_stone(12, moss_top=0), (4, 8, 11), 2)
    for x in range(16):  # the folded arms: a sleeve band across the upper part, rows 5-8 (y 24-27 lie at rows 4-8)
        for y in (9, 10):
            put(upper, x, y, shade(upper.getpixel((x, y)), 0.8 if y == 10 else 1.12))
    top = worn_stone(13, moss_top=16, lichen=0.05, thr=0.62)
    stump = worn_stone(14, palette=[(140, 136, 126), (156, 152, 141), (172, 168, 156), (186, 181, 168), (198, 193, 180)], lichen=0)
    rnd = random.Random(4)
    for _ in range(14):  # the break: rough pale stone, a few dark pits
        put(stump, rnd.randrange(16), rnd.randrange(16), (96, 92, 84))
    lower.save(TB / "headless_statue_lower.png")
    upper.save(TB / "headless_statue_upper.png")
    top.save(TB / "headless_statue_top.png")
    stump.save(TB / "headless_statue_break.png")
    # the fallen head: the same stone, a worn face on the north side (brows, sunken eyes, a broken nose, the mouth)
    face = worn_stone(15, moss_top=3, lichen=0.06)
    for x, y in [(5, 6), (6, 6), (9, 6), (10, 6)]:  # brows
        put(face, x, y, shade(face.getpixel((x, y)), 1.15))
    for x, y in [(5, 7), (6, 7), (9, 7), (10, 7)]:  # eye hollows
        put(face, x, y, (58, 56, 50))
    for y in (8, 9, 10):  # the nose's ridge, broken off at its tip
        put(face, 7, y, shade(face.getpixel((7, y)), 1.15))
        put(face, 8, y, shade(face.getpixel((8, y)), 0.85))
    for x in range(6, 10):
        put(face, x, 12, (70, 68, 61))  # the mouth
    face.save(TB / "statue_head_face.png")
    worn_stone(16, moss_top=6, lichen=0.07).save(TB / "statue_head.png")


def split(frm, to, faces_fn):
    """An element split at y=16 so each half maps into its own texture (lower / upper); returns the elements."""
    out = []
    for lo, hi, tex in ((frm[1], min(to[1], 16), "#lower"), (max(frm[1], 16), to[1], "#upper")):
        if hi <= lo:
            continue
        out.append({"from": [frm[0], lo, frm[2]], "to": [to[0], hi, to[2]], "faces": faces_fn(frm, to, lo, hi, tex)})
    return out


def sides(frm, to, lo, hi, tex, top=True, bottom=True):
    base = 16 if tex == "#upper" else 0
    v0, v1 = 16 - (hi - base), 16 - (lo - base)
    f = {"north": {"texture": tex, "uv": [frm[0], v0, to[0], v1]}, "south": {"texture": tex, "uv": [16 - to[0], v0, 16 - frm[0], v1]},
         "west": {"texture": tex, "uv": [frm[2], v0, to[2], v1]}, "east": {"texture": tex, "uv": [16 - to[2], v0, 16 - frm[2], v1]}}
    if top:
        f["up"] = {"texture": "#top", "uv": [frm[0], frm[2], to[0], to[2]]}
    if bottom:
        f["down"] = {"texture": "#top", "uv": [frm[0], frm[2], to[0], to[2]]}
    return f


def statue_model(tilt):
    """A robed figure, hands folded, the head broken off at the neck. Faces north; 1 3/4 blocks tall."""
    els = []
    for frm, to in (([2, 0, 3], [14, 3, 13]),  # the hem, flaring
                    ([3, 3, 4], [13, 13, 12]),  # the robe
                    ([3.5, 13, 4.5], [12.5, 23, 11.5]),  # the body
                    ([2, 20, 5], [14, 24, 11]),  # shoulders
                    ([2, 13, 5.5], [3.5, 20, 10.5]), ([12.5, 13, 5.5], [14, 20, 10.5]),  # hanging sleeves
                    ([4, 15, 3], [12, 19, 4.5])):  # the folded arms, a little proud of the chest
        els += split(frm, to, sides)
    els.append({"from": [6, 24, 6.5], "to": [10, 25.5, 9.5], "faces": {
        **{d: {"texture": "#break", "uv": [0, 0, 4, 1.5]} for d in ("north", "south", "east", "west")},
        "up": {"texture": "#break", "uv": [6, 6, 10, 9]}}})
    if tilt:
        for e in els:
            e["rotation"] = {"angle": -22.5, "axis": "x", "origin": [8, 0, 8]}
    return {"parent": "minecraft:block/block", "textures": {
        "particle": S + "block/headless_statue_lower", "lower": S + "block/headless_statue_lower",
        "upper": S + "block/headless_statue_upper", "top": S + "block/headless_statue_top", "break": S + "block/headless_statue_break"},
        "elements": els}


def head_model(tilt):
    """The statue's head lying in the grass: face north, tipped back (TILT: rolled onto its cheek)."""
    all6 = ("north", "south", "east", "west", "up", "down")
    els = [{"from": [4, 0, 4], "to": [12, 8, 12], "faces": {d: {"texture": "#face" if d == "north" else "#side"} for d in all6}},
           {"from": [4.5, 8, 4.5], "to": [11.5, 9, 11.5], "faces": {d: {"texture": "#side"} for d in all6}},  # worn crown of the head
           {"from": [7, 2, 3], "to": [9, 4.5, 4], "faces": {d: {"texture": "#side"} for d in all6}}]  # what is left of the nose
    rot = {"angle": 45, "axis": "z", "origin": [8, 4, 8]} if tilt else {"angle": -22.5, "axis": "x", "origin": [8, 0, 8]}
    for e in els:
        e["rotation"] = rot
    return {"parent": "minecraft:block/block", "textures": {"particle": S + "block/statue_head", "face": S + "block/statue_head_face",
                                                             "side": S + "block/statue_head"}, "elements": els}


# ---------------------------------------------------------------- Offering Bowl
BOWL = [(70, 70, 68), (84, 84, 80), (98, 97, 92), (112, 110, 104), (126, 124, 117)]
VERDIGRIS = [(58, 112, 96), (74, 132, 110), (96, 150, 120), (140, 98, 62), (166, 116, 70)]


def bowl_textures():
    worn_stone(21, base="polished_andesite", palette=BOWL, moss_below=13, lichen=0.05).save(TB / "offering_bowl.png")
    inner = worn_stone(22, base="polished_andesite", palette=[(40, 40, 38), (52, 51, 48), (62, 61, 57), (72, 70, 66)], lichen=0)
    inner.save(TB / "offering_bowl_inner.png")
    rnd = random.Random(23)
    coins = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            c = VERDIGRIS[rnd.randrange(3)] if rnd.random() < 0.7 else VERDIGRIS[3 + rnd.randrange(2)]
            if (x + y) % 5 == 0:
                c = shade(c, 0.75)
            put(coins, x, y, c)
    coins.save(TB / "offering_bowl_coins.png")


def bowl_model(coins):
    all6 = ("north", "south", "east", "west", "up", "down")

    def box(frm, to, tex="#stone", faces=all6):
        return {"from": frm, "to": to, "faces": {d: {"texture": tex} for d in faces}}

    els = [box([5, 0, 5], [11, 2, 11]),  # the foot
           box([4, 2, 4], [12, 3, 12], "#inner"),  # the floor of the bowl
           box([3, 2, 3], [13, 5, 4]), box([3, 2, 12], [13, 5, 13]), box([3, 2, 4], [4, 5, 12]), box([12, 2, 4], [13, 5, 12]),
           box([4, 3, 4], [12, 4.5, 4.5], "#inner", ("south",)), box([4, 3, 11.5], [12, 4.5, 12], "#inner", ("north",))]
    if coins:  # green old coins and a few bright new ones in the bottom
        for frm, to in (([5, 3, 5], [7.5, 3.5, 7.5]), ([8, 3, 6], [10.5, 3.6, 8.5]), ([6, 3, 8.5], [8.5, 3.4, 11]),
                        ([9, 3, 9], [11, 3.7, 11]), ([6.5, 3.5, 6.5], [8.5, 3.9, 8.5])):
            els.append(box(frm, to, "#coins", ("up", "north", "south", "east", "west")))
    return {"parent": "minecraft:block/block", "textures": {"particle": S + "block/offering_bowl", "stone": S + "block/offering_bowl",
                                                             "inner": S + "block/offering_bowl_inner", "coins": S + "block/offering_bowl_coins"},
            "elements": els}


# ---------------------------------------------------------------- Old Milestone
MILE = [(86, 86, 82), (100, 99, 94), (114, 112, 106), (128, 126, 118), (142, 139, 130)]


def milestone_textures():
    lower = worn_stone(31, base="stone", palette=MILE, moss_below=10, lichen=0.05)
    upper = worn_stone(32, base="stone", palette=MILE, moss_top=3, lichen=0.06)
    cut = (58, 57, 53)
    # carved in the face (x 4..11 of the lower texture, which the front face maps): the Roman XL (forty), a line under it
    for x, y in [(4, 3), (6, 3), (5, 4), (4, 5), (6, 5), (8, 3), (8, 4), (8, 5), (9, 5), (10, 5)]:
        put(lower, x, y, cut)
    for x in range(4, 12):
        if x != 7:
            put(lower, x, 7, cut)
    # above, a small crown for the king's city (upper texture rows 10-13 sit at y 18-21 of the stone)
    for x, y in [(5, 10), (7, 9), (8, 9), (10, 10), (5, 11), (6, 11), (7, 11), (8, 11), (9, 11), (10, 11), (5, 12), (10, 12),
                 (5, 13), (6, 13), (7, 13), (8, 13), (9, 13), (10, 13)]:
        put(upper, x, y, cut)
    lower.save(TB / "old_milestone_lower.png")
    upper.save(TB / "old_milestone_upper.png")
    worn_stone(33, base="stone", palette=MILE, moss_top=16, lichen=0.05, thr=0.62).save(TB / "old_milestone_top.png")


def milestone_model(tilt):
    """A rounded, waist-high stone by the road, its face (north) carved: a crown over XL."""
    els = []
    for frm, to in (([3, 0, 4], [13, 2, 12]),  # sunk into the ground, a wider foot
                    ([4, 2, 5], [12, 20, 11]),  # the shaft
                    ([5, 20, 5.5], [11, 22, 10.5]), ([6, 22, 6], [10, 23, 10])):  # the rounded head
        els += split(frm, to, sides)
    if tilt:
        for e in els:
            e["rotation"] = {"angle": 22.5, "axis": "x", "origin": [8, 0, 8]}
    return {"parent": "minecraft:block/block", "textures": {"particle": S + "block/old_milestone_lower", "lower": S + "block/old_milestone_lower",
                                                             "upper": S + "block/old_milestone_upper", "top": S + "block/old_milestone_top"},
            "elements": els}


# ---------------------------------------------------------------- Old Manger
GREY_WOOD = [(52, 48, 42), (66, 61, 53), (80, 74, 64), (94, 88, 76), (108, 101, 88), (122, 115, 100)]
OLD_HAY = [(92, 80, 46), (110, 96, 54), (128, 112, 62), (100, 92, 58), (76, 70, 44)]


def manger_textures():
    src = vanilla("spruce_planks")
    levels = sorted({round(lum(src.getpixel((x, y)))) for y in range(16) for x in range(16)})
    rank = {v: i / max(1, len(levels) - 1) for i, v in enumerate(levels)}
    rnd = random.Random(41)
    wood = Image.new("RGBA", (16, 16))
    cloud = noise(41, 8)
    for y in range(16):
        for x in range(16):
            i = min(5, int(rank[round(lum(src.getpixel((x, y))))] * 5.99))
            c = GREY_WOOD[i]
            if cloud[y][x] > 0.72 and rnd.random() < 0.7:  # green rot where the rain lay
                c = MOSS[rnd.randrange(3)]
            elif rnd.random() < 0.03:
                c = (34, 30, 26)  # worm holes
            put(wood, x, y, c)
    wood.save(TB / "old_manger.png")
    hay_src = vanilla("hay_block_top")
    hay = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            l = lum(hay_src.getpixel((x, y)))
            c = OLD_HAY[min(4, int(l / 52))]
            if rnd.random() < 0.08:
                c = MOSS[rnd.randrange(2)]
            put(hay, x, y, c)
    hay.save(TB / "old_manger_hay.png")


def manger_model(broken):
    """A plank trough on two legs, old hay rotting in it, running east-west. Broken: a leg gone, the end on the ground."""
    all6 = ("north", "south", "east", "west", "up", "down")

    def box(frm, to, tex="#wood"):
        return {"from": frm, "to": to, "faces": {d: {"texture": tex} for d in all6}}

    els = [box([1, 5, 3], [15, 6, 13]),  # floor
           box([0, 6, 3], [16, 10, 4]), box([0, 6, 12], [16, 9, 13]),  # the sides, the south one a board short
           box([0, 6, 4], [1, 10, 12]), box([15, 6, 4], [16, 9.5, 12]),  # the ends
           box([1, 6, 4], [15, 7.5, 12], "#hay")]
    if broken:
        els.append(box([12, 0, 4], [14, 5, 12]))  # one leg left, the other end down in the grass
        for e in els:
            e["rotation"] = {"angle": -22.5, "axis": "z", "origin": [13, 0, 8]}
    else:
        els += [box([2, 0, 4], [4, 5, 12]), box([12, 0, 4], [14, 5, 12])]
    return {"parent": "minecraft:block/block", "textures": {"particle": S + "block/old_manger", "wood": S + "block/old_manger",
                                                             "hay": S + "block/old_manger_hay"}, "elements": els}


ROT = {"north": 0, "east": 90, "south": 180, "west": 270}


def piece_blockstate(name):
    v = {}
    for f, r in ROT.items():
        for tilt in (False, True):
            m = {"model": S + f"block/{name}" + ("_tilted" if tilt else "")}
            if r:
                m["y"] = r
            v[f"facing={f},tilt={'true' if tilt else 'false'}"] = m
    w(A / f"blockstates/{name}.json", {"variants": v})
    w(A / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": S + f"block/{name}"}})


def loot(name):
    w(D / f"mechanical/loot_table/blocks/{name}.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [
        {"type": "minecraft:item", "name": S + name}], "condition": {"type": "minecraft:survives_explosion"}}],
        "random_sequence": S + f"blocks/{name}"})


def tag(path, names):
    p = D / path
    t = json.loads(p.read_text(encoding="utf-8"))
    t["values"] += [S + n for n in names if S + n not in t["values"]]
    w(p, t)


def main():
    statue_textures()
    bowl_textures()
    milestone_textures()
    manger_textures()
    for name, make in (("headless_statue", statue_model), ("statue_head", head_model), ("old_milestone", milestone_model),
                       ("old_manger", manger_model)):
        w(A / f"models/block/{name}.json", make(False))
        w(A / f"models/block/{name}_tilted.json", make(True))
        piece_blockstate(name)
    w(A / "models/block/offering_bowl.json", bowl_model(False))
    w(A / "models/block/offering_bowl_coins.json", bowl_model(True))
    w(A / "blockstates/offering_bowl.json", {"variants": {"coins=false": {"model": S + "block/offering_bowl"},
                                                         "coins=true": {"model": S + "block/offering_bowl_coins"}}})
    w(A / "items/offering_bowl.json", {"model": {"type": "minecraft:model", "model": S + "block/offering_bowl"}})
    stones = ("headless_statue", "statue_head", "offering_bowl", "old_milestone")
    for n in stones + ("old_manger",):
        loot(n)
    tag("minecraft/tags/block/mineable/pickaxe.json", stones)
    tag("minecraft/tags/block/mineable/axe.json", ("old_manger",))
    # the feature that builds the shrines and waystations beside the roads, chunk by chunk
    w(D / "mechanical/worldgen/feature/ward_roadside.json", {"type": S + "ward_roadside"})
    w(D / "mechanical/worldgen/placed_feature/ward_roadside.json", {"feature": S + "ward_roadside", "placement": []})
    w(D / "mechanical/neoforge/biome_modifier/ward_roadside.json", {"type": "neoforge:add_features", "biomes": "#minecraft:is_overworld",
                                                                   "features": S + "ward_roadside", "step": "surface_structures"})
    lang_path = A / "lang/en_us.json"
    lang = json.loads(lang_path.read_text(encoding="utf-8"))
    lang.update({
        "block.mechanical.headless_statue": "Headless Statue",
        "block.mechanical.statue_head": "Statue Head",
        "block.mechanical.offering_bowl": "Offering Bowl",
        "block.mechanical.old_milestone": "Old Milestone",
        "block.mechanical.old_manger": "Old Manger",
        "message.mechanical.old_milestone": "Kingsreach — 40 leagues",
        "message.mechanical.offering_bowl.look": "Old coins lie green in the bowl. Pilgrims left one here for the road",
        "message.mechanical.offering_bowl.wait": "The bowl still holds your last coin. Come back another day",
        "message.mechanical.offering_bowl.taken": "The coin settles among the old ones",
        "message.mechanical.offering_bowl.warm": "A warmth goes through you, as if someone walked beside you",
        "message.mechanical.offering_bowl.whisper.0": "...keep the fires lit on the hills...",
        "message.mechanical.offering_bowl.whisper.1": "...forty leagues to Kingsreach, and none of us went...",
        "message.mechanical.offering_bowl.whisper.2": "...a coin for the road, a prayer for the wall...",
        "message.mechanical.offering_bowl.whisper.3": "...walk soft. The wood is listening...",
        "message.mechanical.offering_bowl.whisper.4": "...the bells of Ashford rang until morning...",
        "message.mechanical.offering_bowl.whisper.5": "...the trees broke high up, and no one would say why...",
        "message.mechanical.offering_bowl.whisper.6": "...for the watch on the wall, and for those who wait for them...",
        "message.mechanical.offering_bowl.whisper.7": "...we did not look outside. We were told not to look...",
    })
    lang_path.write_text(json.dumps(lang, indent=2, ensure_ascii=True) + "\n", encoding="utf-8", newline="\n")


if __name__ == "__main__":
    main()
