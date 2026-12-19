"""Highwatch, the fallen watch tower at spawn (worldgen/Highwatch.java, docs/warded-wood-ruins-plan.md §1). Writes the
textures, models, blockstates and item definitions of its debris blocks (Fallen Crown Stone, Broken Beacon Basket, Rusted
Grate), their loot tables and pickaxe tag, and the lang lines. The tower itself is built from the Dolomite family
(gen_stone_families.py) and the Spirit blocks (gen_spawn_monument.py). Standalone, needs no jar; any time after
gen_stone_families, before gen_heightmap / gen_registry.
Run: python scripts/gen_highwatch.py
"""
import json
import random
from pathlib import Path

from PIL import Image
from model_zfix import defight_model  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
A, D = RES / "assets/mechanical", RES / "data"
TB = A / "textures/block"
S = "mechanical:"
MOSS = [(82, 93, 57), (90, 109, 65), (98, 121, 65), (115, 133, 82), (122, 143, 85)]  # mossy_dolomite_bricks' greens
RUST = [(46, 34, 30), (74, 46, 32), (104, 58, 34), (138, 76, 40), (164, 98, 52)]
IRON = [(40, 38, 40), (58, 54, 56), (78, 72, 72)]


def w(path, obj):
    obj = defight_model(obj)
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8", newline="\n")


def own(name):
    return Image.open(TB / f"{name}.png").convert("RGBA")


def shade(c, k):
    return tuple(max(0, min(255, round(v * k))) for v in c[:3]) + (255,)


# ---------------------------------------------------------------- Fallen Crown Stone
# The parapet's coping: a band of the tower's key pattern along the top (the chiseled bricks' band), dressed stone under it
# going darker where it lay in the earth, a crack, and moss caught on the upper edge and the worn top.
def crown_textures():
    band, plain, mossy = own("chiseled_dolomite_bricks"), own("polished_dolomite"), own("mossy_dolomite_bricks")
    rnd = random.Random(5)
    side = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            c = band.getpixel((x, y)) if y < 4 else plain.getpixel((x, y))
            if y >= 12:
                c = shade(c, 1 - (y - 11) * 0.06)  # earth-stained foot
            side.putpixel((x, y), c)
    for x, y in [(9, 5), (9, 6), (10, 7), (10, 8), (11, 9), (11, 10), (12, 11)]:  # a crack down from the band
        side.putpixel((x, y), shade(side.getpixel((x, y)), 0.62))
        side.putpixel((x + 1, y), shade(side.getpixel((x + 1, y)), 1.08))
    for x in list(range(4)) + list(range(12, 16)):  # moss caught at the ends of the top edge, the band left readable
        for y in range(2 if x in (0, 15) else 1):
            if rnd.random() < 0.75:
                side.putpixel((x, y), MOSS[rnd.randrange(len(MOSS))] + (255,))
    top = plain.copy()
    for y in range(16):
        for x in range(16):
            edge = min(x, y, 15 - x, 15 - y)
            c = top.getpixel((x, y))
            if edge == 0:
                c = shade(c, 0.86)
            m = mossy.getpixel((x, y))
            if m[1] > m[0] + 6 and rnd.random() < 0.85:  # moss where the mossy bricks have it, a bit thinner
                c = m
            top.putpixel((x, y), c)
    side.save(TB / "fallen_crown_stone_side.png")
    top.save(TB / "fallen_crown_stone_top.png")


def faces(tex, uv_side, uv_top, sides=("north", "south", "east", "west")):
    f = {d: {"texture": tex, "uv": uv_side} for d in sides}
    f["up"] = {"texture": "#top", "uv": uv_top}
    f["down"] = {"texture": "#top", "uv": uv_top}
    return f


def crown_model(tilt):
    els = [
        {"from": [1, 0, 2], "to": [15, 9, 14], "faces": faces("#side", [1, 6, 15, 15], [1, 2, 15, 14])},
        {"from": [0, 9, 1], "to": [16, 12, 15], "faces": faces("#side", [0, 0, 16, 3], [0, 1, 16, 15])},
        {"from": [3, 12, 4], "to": [13, 13.5, 12], "faces": faces("#top", [3, 4, 13, 5.5], [3, 4, 13, 12])},
    ]
    if tilt:
        for e in els:
            e["rotation"] = {"angle": 22.5, "axis": "z", "origin": [8, 0, 8]}
    return {"parent": "minecraft:block/block", "textures": {"particle": S + "block/fallen_crown_stone_side",
                                                             "side": S + "block/fallen_crown_stone_side", "top": S + "block/fallen_crown_stone_top"},
            "elements": els}


# ---------------------------------------------------------------- Rusted Grate and the Beacon Basket's iron
def iron_texture(seed):
    """Old wrought iron eaten by rust: dark iron showing through orange-brown blotches."""
    rnd = random.Random(seed)
    img = Image.new("RGBA", (16, 16))
    coarse = [[rnd.random() for _ in range(5)] for _ in range(5)]  # rust in patches a few pixels across

    def patch(x, y):
        fx, fy = x / 4, y / 4
        ix, iy = int(fx), int(fy)
        tx, ty = fx - ix, fy - iy
        a = coarse[iy % 5][ix % 5] * (1 - tx) + coarse[iy % 5][(ix + 1) % 5] * tx
        b = coarse[(iy + 1) % 5][ix % 5] * (1 - tx) + coarse[(iy + 1) % 5][(ix + 1) % 5] * tx
        return a * (1 - ty) + b * ty

    for y in range(16):
        for x in range(16):
            v = patch(x, y) + (rnd.random() - 0.5) * 0.22
            if v < 0.38:
                c = IRON[min(2, int(v * 6))]
            else:
                c = RUST[min(4, 1 + int((v - 0.38) * 6.5))]
            img.putpixel((x, y), c + (255,))
    return img


def grate_texture():
    """A lattice of rusted bars in a frame, rivets at the crossings, one bar and a corner broken out."""
    iron = iron_texture(3)
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            bar = x in (0, 5, 10, 15) or y in (0, 5, 10, 15)
            if not bar:
                continue
            c = iron.getpixel((x, y))
            if x in (0, 5, 10, 15) and y in (0, 5, 10, 15):
                c = shade(RUST[4] + (255,), 1.1)  # rivet
            elif x in (0, 15) or y in (0, 15):
                c = shade(c, 0.85)
            img.putpixel((x, y), c)
    for x, y in [(10, 11), (10, 12), (10, 13), (13, 15), (14, 15), (15, 15), (15, 14)]:
        img.putpixel((x, y), (0, 0, 0, 0))
    img.save(TB / "rusted_grate.png")


def grate_model(tilt):
    e = {"from": [0, 0, 0], "to": [16, 1.5, 16], "faces": {
        "up": {"texture": "#grate", "uv": [0, 0, 16, 16]}, "down": {"texture": "#grate", "uv": [0, 0, 16, 16]},
        "north": {"texture": "#iron", "uv": [0, 0, 16, 1.5]}, "south": {"texture": "#iron", "uv": [0, 4, 16, 5.5]},
        "east": {"texture": "#iron", "uv": [0, 8, 16, 9.5]}, "west": {"texture": "#iron", "uv": [0, 12, 16, 13.5]}}}
    if tilt:  # propped up: the north edge raised (FACING), the south edge on the ground
        e["rotation"] = {"angle": 22.5, "axis": "x", "origin": [8, 0, 16]}
    return {"parent": "minecraft:block/block", "render_type": "minecraft:cutout",
            "textures": {"particle": S + "block/beacon_basket", "grate": S + "block/rusted_grate", "iron": S + "block/beacon_basket"},
            "elements": [e]}


def bar(frm, to, rot=None):
    e = {"from": frm, "to": to, "faces": {d: {"texture": "#iron"} for d in ("north", "south", "east", "west", "up", "down")}}
    if rot:
        e["rotation"] = rot
    return e


def basket_model(tilt):
    """The fire basket lying on its side, its axis east-west: two square hoops, the long straps (one snapped, one bent
    out), a half hoop round the middle, the grate of its floor at the east end, and cold coals spilled along the bottom."""
    t = 1.5
    els = []
    for x0, whole in ((1, True), (13.5, False)):
        x1 = x0 + t
        els += [bar([x0, 0, 2], [x1, t, 14]), bar([x0, 0, 2], [x1, 12.5, 2 + t]), bar([x0, 0, 14 - t], [x1, 12.5 if whole else 7, 14])]
        if whole:
            els.append(bar([x0, 11, 2], [x1, 12.5, 14]))
    els += [bar([1, 0, 2], [15, t, 2 + t]), bar([1, 0, 14 - t], [15, t, 14]),
            bar([1, 11, 2], [9, 12.5, 2 + t]),  # snapped off half way
            bar([2.5, 11, 14 - t], [14, 12.5, 14], {"angle": -22.5, "axis": "x", "origin": [8, 11, 14]}),  # bent outward
            bar([7.25, 0, 2], [8.75, 12.5, 2 + t]), bar([7.25, 0, 2], [8.75, t, 14])]  # the middle hoop, half of it
    els.append({"from": [14.5, 0, 2], "to": [15, 12.5, 14], "faces": {
        "east": {"texture": "#grate", "uv": [2, 0, 14, 12.5]}, "west": {"texture": "#grate", "uv": [2, 0, 14, 12.5]}}})
    for frm, to in (([3, 0.5, 4], [9, 3, 11]), ([6, 0.5, 8], [12.5, 2.5, 12.5]), ([10, 0.5, 4.5], [13, 2, 7]), ([-1.5, 0, 6], [1, 1, 8.5])):
        els.append({"from": frm, "to": to, "faces": {d: {"texture": "#coal"} for d in ("north", "south", "east", "west", "up", "down")}})
    if tilt:
        for e in els:
            if "rotation" not in e:
                e["rotation"] = {"angle": 22.5, "axis": "x", "origin": [8, 0, 8]}
    return {"parent": "minecraft:block/block", "render_type": "minecraft:cutout",
            "textures": {"particle": S + "block/beacon_basket", "iron": S + "block/beacon_basket", "grate": S + "block/rusted_grate",
                         "coal": "minecraft:block/coal_block"},
            "elements": els}


ROT = {"north": 0, "east": 90, "south": 180, "west": 270}


def blockstate(name):
    v = {}
    for f, r in ROT.items():
        for tilt in (False, True):
            m = {"model": S + f"block/{name}" + ("_tilted" if tilt else "")}
            if r:
                m["y"] = r
            v[f"facing={f},tilt={'true' if tilt else 'false'}"] = m
    w(A / f"blockstates/{name}.json", {"variants": v})
    w(A / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": S + f"block/{name}"}})


def main():
    crown_textures()
    iron_texture(9).save(TB / "beacon_basket.png")
    grate_texture()
    for name, make in (("fallen_crown_stone", crown_model), ("rusted_grate", grate_model), ("beacon_basket", basket_model)):
        w(A / f"models/block/{name}.json", make(False))
        w(A / f"models/block/{name}_tilted.json", make(True))
        blockstate(name)
        w(D / f"mechanical/loot_table/blocks/{name}.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [
            {"type": "minecraft:item", "name": S + name}], "condition": {"type": "minecraft:survives_explosion"}}],
            "random_sequence": S + f"blocks/{name}"})
    p = D / "minecraft/tags/block/mineable/pickaxe.json"
    tag = json.loads(p.read_text(encoding="utf-8"))
    tag["values"] += [S + n for n in ("fallen_crown_stone", "rusted_grate", "beacon_basket") if S + n not in tag["values"]]
    w(p, tag)
    lang_path = A / "lang/en_us.json"
    lang = json.loads(lang_path.read_text(encoding="utf-8"))
    lang.update({
        "place.mechanical.highwatch": "Highwatch",
        "block.mechanical.fallen_crown_stone": "Fallen Crown Stone",
        "block.mechanical.beacon_basket": "Broken Beacon Basket",
        "block.mechanical.rusted_grate": "Rusted Grate",
    })
    lang_path.write_text(json.dumps(lang, indent=2, ensure_ascii=True) + "\n", encoding="utf-8", newline="\n")


if __name__ == "__main__":
    main()
