"""The land sites of The Warded Wood's lesser ruins (worldgen/WardLandRuins.java, WardQuarry, BeaconHill, HollowSteading;
docs/warded-wood-ruins-plan.md §4). Writes the textures, models, blockstates and item definitions of the quarry's blocks
(Half-Cut Stone, Rusted Quarry Tools, Broken Windlass), their loot tables and mining tags, and the lang lines (blocks and
the loading line). The advancements are in gen_advancements.py. Standalone, needs no jar; any time after
gen_stone_families and gen_highwatch, before gen_registry.
Run: python scripts/gen_ward_land_ruins.py
"""
import json
import random
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
A, D = RES / "assets/mechanical", RES / "data"
TB = A / "textures/block"
S = "mechanical:"
RUST = [(46, 34, 30), (74, 46, 32), (104, 58, 34), (138, 76, 40), (164, 98, 52)]
WOOD = [(52, 38, 26), (70, 52, 36), (88, 66, 44), (104, 80, 54)]  # old, grey-brown rotten handle wood
ROPE = [(78, 66, 46), (104, 90, 62), (128, 112, 78), (150, 134, 96)]


def w(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8", newline="\n")


def own(name):
    return Image.open(TB / f"{name}.png").convert("RGBA")


def shade(c, k):
    return tuple(max(0, min(255, round(v * k))) for v in c[:3]) + (255,)


# ---------------------------------------------------------------- Half-Cut Stone
# Dolomite with the cutters' work on it: along the top a row of wedge holes (dark slots, a lit lip on the far side) on
# a scored line; down the sides the split begun from the holes (a dark kerf with a lit edge, running out half way)
# and the half-round drill grooves of the holes at the top edge; chisel tooling as faint diagonal scratches.
def half_cut_textures():
    base, smooth = own("dolomite"), own("polished_dolomite")
    rnd = random.Random(11)
    top = smooth.copy()
    for x in range(16):  # the scored line across the middle
        top.putpixel((x, 7), shade(top.getpixel((x, 7)), 0.86))
    for x0 in (1, 5, 9, 13):  # four wedge holes on it
        for x in (x0, x0 + 1):
            top.putpixel((x, 7), (70, 64, 62, 255))
            top.putpixel((x, 8), (92, 85, 82, 255))
            top.putpixel((x, 6), shade(top.getpixel((x, 6)), 1.12))
    for _ in range(10):  # tooling
        x, y = rnd.randrange(14), rnd.randrange(14)
        if y in (6, 7, 8):
            continue
        top.putpixel((x, y), shade(top.getpixel((x, y)), 1.08))
        top.putpixel((x + 1, y + 1), shade(top.getpixel((x + 1, y + 1)), 0.94))
    top.save(TB / "half_cut_stone_top.png")
    side = base.copy()
    for y in range(16):
        for x in range(16):
            if (x + y) % 5 == 0 and rnd.random() < 0.35:  # chisel scratches
                side.putpixel((x, y), shade(side.getpixel((x, y)), 1.07))
    for x0 in (1, 5, 9, 13):  # drill grooves at the top edge
        for y in range(3):
            side.putpixel((x0, y), shade(side.getpixel((x0, y)), 0.7))
            side.putpixel((x0 + 1, y), shade(side.getpixel((x0 + 1, y)), 1.15))
    kerf = [(7, 0), (7, 1), (7, 2), (8, 3), (8, 4), (7, 5), (7, 6), (8, 7), (8, 8), (8, 9), (9, 10)]
    for x, y in kerf:  # the split running down from the middle hole, out by two thirds
        side.putpixel((x, y), (66, 60, 58, 255))
        side.putpixel((x + 1, y), shade(side.getpixel((x + 1, y)), 1.18))
    side.save(TB / "half_cut_stone_side.png")
    bottom = base.copy()
    bottom.save(TB / "half_cut_stone_bottom.png")


# ---------------------------------------------------------------- Rusted Quarry Tools
# Lying on the ground: a quarry pick (a long rotten handle corner to corner, a rusted head across its top end, one point
# broken short), two iron wedges and the head of a mallet whose handle rotted away. Transparent around them.
TOOLS = [
    "................",
    "..........rr....",
    "...........Rr...",
    "........r..wRr..",
    ".........rRRr...",
    "..........wR.r..",
    ".........w..R...",
    "........w....r..",
    ".......w........",
    "..ee..w.....kk..",
    "..eE.w.....kKKk.",
    "....w......kKKk.",
    "...w........kk..",
    "..w..ee.........",
    ".w...eE.........",
    "................",
]


def tools_texture():
    rnd = random.Random(3)
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(TOOLS):
        for x, ch in enumerate(row):
            if ch == ".":
                continue
            if ch == "w":
                c = WOOD[rnd.randrange(1, 4)]
            elif ch in "rR":
                c = RUST[4 if ch == "R" else rnd.randrange(1, 4)]
            elif ch in "eE":  # wedges: dark iron gone to rust at the edges
                c = RUST[3] if ch == "E" else RUST[1]
            else:  # the mallet's iron-bound head
                c = (58, 54, 56) if ch == "k" else RUST[2]
            img.putpixel((x, y), c + (255,))
    img.save(TB / "rusted_quarry_tools.png")


def tools_model():
    return {"parent": "minecraft:block/block", "render_type": "minecraft:cutout",
            "textures": {"particle": S + "block/rusted_quarry_tools", "tools": S + "block/rusted_quarry_tools"},
            "elements": [{"from": [0, 0.1, 0], "to": [16, 0.35, 16], "faces": {
                "up": {"texture": "#tools", "uv": [0, 0, 16, 16]}, "down": {"texture": "#tools", "uv": [0, 16, 16, 0]}}}]}


# ---------------------------------------------------------------- Broken Windlass
# The crane's rope drum: two cheek boards standing on their sills, the drum between them with a few turns of rotten rope
# and a frayed end hanging, a stub of the axle through one cheek where the crank snapped, the crank's arm on the ground.
def rope_texture():
    rnd = random.Random(7)
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            wrap = (x + y // 2) % 3  # diagonal lay of the strands
            c = ROPE[3 - wrap] if wrap < 3 else ROPE[0]
            if y % 4 == 3:
                c = ROPE[0]
            if rnd.random() < 0.12:
                c = shade(c, 0.8)
            img.putpixel((x, y), c[:3] + (255,))
    for x in (2, 3, 9, 10, 11):  # rotted through: the wood of the drum shows
        for y in range(16):
            if rnd.random() < 0.6:
                img.putpixel((x, y), WOOD[rnd.randrange(4)] + (255,))
    img.save(TB / "broken_windlass_rope.png")


def box(frm, to, tex, uv=None):
    faces = {}
    for d in ("north", "south", "east", "west", "up", "down"):
        faces[d] = {"texture": tex}
        if uv:
            faces[d]["uv"] = uv
    return {"from": frm, "to": to, "faces": faces}


def windlass_model():
    els = [
        box([1, 0, 1], [3, 1.5, 15], "#wood"), box([13, 0, 1], [15, 1.5, 15], "#wood"),  # sills
        box([1, 1.5, 4], [3, 12, 12], "#plank"), box([13, 1.5, 4], [15, 11, 12], "#plank"),  # cheeks, one split lower
        box([3, 6, 5.5], [13, 11, 10.5], "#rope"),  # the drum with its rope
        box([-0.5, 7.5, 7], [1, 9.5, 9], "#wood"), box([15, 7.5, 7], [16, 9.5, 9], "#wood"),  # axle ends, the crank snapped off
        box([5, 0, 11.5], [12, 1, 12.5], "#wood"),  # the crank's arm, fallen
        box([7, 1.5, 9], [8, 6, 10], "#rope"),  # the frayed end of the rope hanging down
    ]
    return {"parent": "minecraft:block/block", "render_type": "minecraft:cutout",
            "textures": {"particle": "minecraft:block/stripped_spruce_log", "wood": "minecraft:block/stripped_spruce_log",
                         "plank": "minecraft:block/spruce_planks", "rope": S + "block/broken_windlass_rope"},
            "elements": els}


ROT = {"north": 0, "east": 90, "south": 180, "west": 270}


def piece_blockstate(name):
    v = {}
    for fc, r in ROT.items():
        for tilt in ("false", "true"):
            m = {"model": S + f"block/{name}"}
            if r:
                m["y"] = r
            v[f"facing={fc},tilt={tilt}"] = m
    w(A / f"blockstates/{name}.json", {"variants": v})


def loot(name):
    w(D / f"mechanical/loot_table/blocks/{name}.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [
        {"type": "minecraft:item", "name": S + name}], "condition": {"type": "minecraft:survives_explosion"}}],
        "random_sequence": S + f"blocks/{name}"})


def tag(path, names):
    p = D / path
    t = json.loads(p.read_text(encoding="utf-8")) if p.exists() else {"values": []}
    t["values"] += [S + n for n in names if S + n not in t["values"]]
    w(p, t)


def main():
    half_cut_textures()
    tools_texture()
    rope_texture()
    w(A / "models/block/half_cut_stone.json", {"parent": "minecraft:block/cube_bottom_top", "textures": {
        "top": S + "block/half_cut_stone_top", "side": S + "block/half_cut_stone_side", "bottom": S + "block/half_cut_stone_bottom"}})
    w(A / "blockstates/half_cut_stone.json", {"variants": {"": {"model": S + "block/half_cut_stone"}}})
    w(A / "models/block/rusted_quarry_tools.json", tools_model())
    w(A / "models/block/broken_windlass.json", windlass_model())
    piece_blockstate("rusted_quarry_tools")
    piece_blockstate("broken_windlass")
    w(A / "items/half_cut_stone.json", {"model": {"type": "minecraft:model", "model": S + "block/half_cut_stone"}})
    w(A / "items/broken_windlass.json", {"model": {"type": "minecraft:model", "model": S + "block/broken_windlass"}})
    w(A / "models/item/rusted_quarry_tools.json", {"parent": "minecraft:item/generated", "textures": {"layer0": S + "block/rusted_quarry_tools"}})
    w(A / "items/rusted_quarry_tools.json", {"model": {"type": "minecraft:model", "model": S + "item/rusted_quarry_tools"}})
    for n in ("half_cut_stone", "rusted_quarry_tools", "broken_windlass"):
        loot(n)
    tag("minecraft/tags/block/mineable/pickaxe.json", ["half_cut_stone", "rusted_quarry_tools"])
    tag("minecraft/tags/block/mineable/axe.json", ["broken_windlass"])
    lang_path = A / "lang/en_us.json"
    lang = json.loads(lang_path.read_text(encoding="utf-8"))
    lang.update({
        "block.mechanical.half_cut_stone": "Half-Cut Stone",
        "block.mechanical.rusted_quarry_tools": "Rusted Quarry Tools",
        "block.mechanical.broken_windlass": "Broken Windlass",
        "gui.mechanical.loading.ward_land_ruins": "Letting the beacons of the Ward go cold",
    })
    lang_path.write_text(json.dumps(lang, indent=2, ensure_ascii=True) + "\n", encoding="utf-8", newline="\n")


if __name__ == "__main__":
    main()
