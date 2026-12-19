"""The Wardens' sites in The Warded Wood (docs/warded-wood-ruins-plan.md §4; Java: worldgen/WardRuins.java and
WardRuinsBuild.java): Wardens' Barracks, the Ward-Keeper's Lodge and the Wardens' Graveyard. Writes the textures, models,
blockstates and item definitions of their blocks (Rotted Bed Frame, Wardens' Weapon Rack, Broken Map Table, Warden's
Cairn, Rusted Warden's Helm), block loot, tags and the lang lines. The rust is Highwatch's (gen_highwatch.py:
beacon_basket); the cairn's stones are vanilla's cobble, mossy cobble and andesite.

Needs build/moddev/artifacts/minecraft-patched-*.jar (vanilla textures). Any time after gen_highwatch.py, before
gen_block_items.py, gen_advancements.py and gen_registry.py.
Run: python scripts/gen_ward_ruins.py
"""
import io
import json
import random
import zipfile
from pathlib import Path

from PIL import Image
from model_zfix import defight_model  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
A, D = ROOT / "src/main/resources/assets/mechanical", ROOT / "src/main/resources/data"
TEX = A / "textures/block"
M = "mechanical:"
JAR = zipfile.ZipFile(next((ROOT / "build/moddev/artifacts").glob("minecraft-patched-*[0-9].jar")))
ROT = {"north": 0, "east": 90, "south": 180, "west": 270}
ALL = ("north", "south", "east", "west", "up", "down")


def w(path, obj):
    obj = defight_model(obj)
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8", newline="\n")


def vanilla(name):
    return Image.open(io.BytesIO(JAR.read(f"assets/minecraft/textures/block/{name}.png"))).convert("RGBA")


def lum(c):
    return 0.299 * c[0] + 0.587 * c[1] + 0.114 * c[2]


def ranks(img):
    levels = sorted({round(lum(img.getpixel((x, y)))) for y in range(16) for x in range(16)})
    pos = {v: i / max(1, len(levels) - 1) for i, v in enumerate(levels)}
    return [[pos[round(lum(img.getpixel((x, y))))] for x in range(16)] for y in range(16)]


def recolour(src, palette, seed, specks=(), speck_chance=0.0):
    """src's shading mapped onto palette (dark to light), now and then a speck of another colour (moss, rot)."""
    base, rnd = ranks(src), random.Random(seed)
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            c = palette[min(len(palette) - 1, int(base[y][x] * (len(palette) - 0.01)))]
            if specks and rnd.random() < speck_chance:
                c = specks[rnd.randrange(len(specks))]
            img.putpixel((x, y), tuple(c) + (255,))
    return img


# ---------------------------------------------------------------- textures
# Old Timber: silver-grey wood two hundred years out in the rain, the grain gone open, green in the cracks.
TIMBER = [(46, 42, 36), (62, 57, 49), (80, 74, 63), (98, 91, 78), (114, 107, 92), (128, 121, 105)]
MOSSY = [(70, 86, 48), (84, 100, 54), (60, 74, 42)]
# Rotted Straw: what is left of a straw tick, grey-brown and black where it rotted.
STRAW = [(40, 34, 26), (66, 56, 40), (92, 80, 56), (114, 100, 70), (132, 118, 84)]
PARCH = [(150, 128, 92), (170, 148, 108), (186, 166, 124), (198, 180, 138)]
INK = (70, 48, 32)


def timber():
    return recolour(vanilla("stripped_spruce_log"), TIMBER, 7, MOSSY, 0.035)


def straw():
    img = recolour(vanilla("hay_block_top"), STRAW, 8)
    rnd = random.Random(9)
    for _ in range(14):  # black rot
        x, y = rnd.randrange(16), rnd.randrange(16)
        img.putpixel((x, y), (30, 26, 20, 255))
    return img


def ward_map():
    """The keepers' map on the table: faded parchment, the wall's ring in brown ink with its towers, Highwatch red in the
    middle, a water stain, the corner torn off (the table's wood shows through: it is transparent here)."""
    rnd = random.Random(12)
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            img.putpixel((x, y), PARCH[rnd.randrange(len(PARCH))] + (255,))
    import math
    for i in range(64):  # the ring, a little uneven like the real one
        a = i / 64 * 2 * math.pi
        r = 5.3 + 0.6 * math.sin(a * 3 + 1) + 0.3 * math.sin(a * 5)
        x, y = round(7.5 + r * math.cos(a)), round(7.5 + r * math.sin(a))
        if 0 <= x < 16 and 0 <= y < 16:
            img.putpixel((x, y), INK + (255,))
    for i in range(8):  # towers: a darker dot every so often
        a = i / 8 * 2 * math.pi + 0.3
        r = 5.3 + 0.6 * math.sin(a * 3 + 1) + 0.3 * math.sin(a * 5)
        x, y = round(7.5 + r * math.cos(a)), round(7.5 + r * math.sin(a))
        img.putpixel((x, y), (40, 26, 18, 255))
    for x, y in ((7, 7), (8, 7), (7, 8), (8, 8)):
        img.putpixel((x, y), (128, 40, 30, 255))
    for x, y in ((10, 10), (11, 9)):  # Ashford, a black blot
        img.putpixel((x, y), (36, 30, 26, 255))
    for x, y in ((3, 11), (4, 11), (3, 12), (4, 12), (5, 12), (4, 13)):  # a water stain
        c = img.getpixel((x, y))
        img.putpixel((x, y), tuple(max(0, v - 28) for v in c[:3]) + (255,))
    for y in range(16):  # the torn corner
        for x in range(16):
            if x + (15 - y) > 25:
                img.putpixel((x, y), (0, 0, 0, 0))
    return img


def textures():
    timber().save(TEX / "old_timber.png")
    straw().save(TEX / "rotted_straw.png")
    ward_map().save(TEX / "ward_map.png")


# ---------------------------------------------------------------- models
def box(frm, to, tex, rot=None, uv=None):
    e = {"from": frm, "to": to, "faces": {d: ({"texture": tex, "uv": uv} if uv else {"texture": tex}) for d in ALL}}
    if rot:
        e["rotation"] = rot
    return e


def model(name, textures, elements, cutout=False):
    m = {"parent": "minecraft:block/block", "textures": textures, "elements": elements}
    if cutout:
        m["render_type"] = "minecraft:cutout"
    w(A / f"models/block/{name}.json", m)


WOOD = {"particle": M + "block/old_timber", "wood": M + "block/old_timber", "straw": M + "block/rotted_straw",
        "rust": M + "block/beacon_basket"}


def bed_frame(head, broken):
    """One end of a low wardens' cot (head points north): corner posts, side rails, slats (some gone), the rotted tick.
    The head end has its tall posts and a headboard rail; a broken one has lost slats and its tick is half gone."""
    els = []
    tall = 11 if head else 6
    for x in (0, 14):
        els.append(box([x, 0, 0], [x + 2, tall, 2], "#wood"))
        els.append(box([x, 0, 14], [x + 2, 6 if not head else 6, 16], "#wood"))
        els.append(box([x, 3, 0], [x + 2, 5, 16], "#wood"))  # side rail
    if head:
        els.append(box([2, 7, 0.5], [14, 10, 1.5], "#wood"))
        if not broken:
            els.append(box([2, 4, 0.5], [14, 5.5, 1.5], "#wood"))
    slats = (1, 5, 9, 13) if not broken else (1, 9)
    for z in slats:
        els.append(box([2, 4, z], [14, 5, z + 2], "#wood"))
    if broken:  # a snapped slat sagging into the frame
        els.append(box([2, 3, 5], [9, 4, 7], "#wood", {"angle": -22.5, "axis": "z", "origin": [2, 4, 6]}))
        els.append(box([3, 5, 9], [12, 6, 15], "#straw"))
        els.append(box([4, 6, 10], [9, 7, 13], "#straw"))
    else:
        els.append(box([2.5, 5, 0.5 if not head else 2], [13.5, 6.5, 16], "#straw"))
        els.append(box([4, 6.5, 4], [11, 7.5, 12], "#straw"))
    return els


def weapon_rack(spear):
    """A wardens' spear rack, its back to the north: a base beam, two uprights, two cross rails with pegs; a shaft with no
    head lying against it always, and with SPEAR the one rusted spearhead left, on its broken shaft."""
    els = [box([0, 0, 10], [16, 2, 14], "#wood"),
           box([1, 0, 12], [3, 15, 14], "#wood"), box([13, 0, 12], [15, 13, 14], "#wood"),
           box([0, 12, 12.5], [16, 13.5, 13.5], "#wood", {"angle": 22.5, "axis": "z", "origin": [3, 13, 13]}),  # the top rail come loose
           box([1, 6, 12.5], [15, 7.5, 13.5], "#wood")]
    for x in (4, 7.5, 11):
        els.append(box([x, 6.5, 11], [x + 1, 7.5, 12.5], "#wood"))  # pegs
    els.append(box([9.5, 0, 9], [10.5, 12, 10], "#wood", {"angle": 22.5, "axis": "x", "origin": [10, 0, 9.5]}))  # headless shaft
    if spear:
        els.append(box([5, 1, 10.5], [6, 13, 11.5], "#wood", {"angle": 22.5, "axis": "x", "origin": [5.5, 1, 11]}))
        els += [box([4.75, 13, 10.25], [6.25, 14, 11.75], "#rust", {"angle": 22.5, "axis": "x", "origin": [5.5, 1, 11]}),  # socket
                box([4.5, 14, 10.5], [6.5, 17, 11.5], "#rust", {"angle": 22.5, "axis": "x", "origin": [5.5, 1, 11]}),  # blade
                box([5, 17, 10.5], [6, 18.5, 11.5], "#rust", {"angle": 22.5, "axis": "x", "origin": [5.5, 1, 11]})]  # tip
    return els


def map_table():
    """The keepers' map table: the west half of its top still on its legs, the east half sagging where the east legs
    broke (one a stub, one gone), the map's west part lying on the whole half, the torn rest on the sagging one."""
    sag = {"angle": -22.5, "axis": "z", "origin": [8, 14, 8]}
    els = [box([1, 0, 1], [3, 12, 3], "#wood"), box([1, 0, 13], [3, 12, 15], "#wood"), box([13, 0, 13], [15, 5, 15], "#wood"),
           box([0, 12, 0], [8, 14, 16], "#wood"),
           box([8, 12, 0], [16, 14, 16], "#wood", sag),
           box([3, 10, 1.5], [8, 11, 2.5], "#wood"),  # a rail under the top
           {"from": [1, 14, 1.5], "to": [8, 14.1, 14.5], "faces": {"up": {"texture": "#map", "uv": [1, 1.5, 8, 14.5]}}},
           {"from": [8, 14, 1.5], "to": [15, 14.1, 14.5], "rotation": sag, "faces": {"up": {"texture": "#map", "uv": [8, 1.5, 15, 14.5]}}},
           box([10, 0, 3], [15, 1.5, 4.5], "#wood", {"angle": 22.5, "axis": "y", "origin": [12, 0, 4]})]  # the broken leg lying under it
    return els


def cairn(low):
    """A warden's cairn: a heap of field stones over a bed of them; the top stone reaches the block's top (a helm sits
    there). The low one has slumped: no top stone, stones spilled over the edge."""
    els = [box([0, 0, 0], [16, 5, 16], "#cobble"),
           box([1, 5, 2], [7, 10, 8], "#mossy"), box([8, 5, 1], [15, 9, 7], "#andesite"),
           box([2, 5, 9], [9, 9, 15], "#cobble"), box([9, 5, 8], [15, 10, 15], "#mossy")]
    if low:
        els += [box([5, 9, 5], [11, 11, 11], "#mossy")]
    else:
        els += [box([4, 9, 4], [12, 12, 12], "#cobble"), box([5, 12, 5], [11, 16, 11], "#mossy")]
    return els


def helm(tilt):
    """A rusted kettle helm: brim, dome in three steps, the nasal bar down the front; TILT: tipped back, as if it rolled."""
    r = {"angle": -22.5, "axis": "x", "origin": [8, 0, 8]} if tilt else None
    els = [box([2, 0, 2], [14, 1, 14], "#rust", r), box([3, 1, 3], [13, 5, 13], "#rust", r), box([4, 5, 4], [12, 7, 12], "#rust", r),
           box([6, 7, 6], [10, 8, 10], "#rust", r), box([7.25, 0.5, 2.5], [8.75, 5, 3], "#rust", r)]
    return els


STONES = {"particle": "minecraft:block/mossy_cobblestone", "cobble": "minecraft:block/cobblestone",
          "mossy": "minecraft:block/mossy_cobblestone", "andesite": "minecraft:block/andesite"}


def facing_state(name, extra=None):
    """FACING (and the extra boolean properties given, each -> model name suffix) rotated round y."""
    extra = extra or {}
    variants = {}
    combos = [{}]
    for prop, (yes, no) in extra.items():
        combos = [dict(c, **{prop: v}) for c in combos for v in ("true", "false")]
    for f, r in ROT.items():
        for c in combos:
            key = ",".join([f"facing={f}"] + [f"{p}={v}" for p, v in sorted(c.items())])
            suffix = "".join(extra[p][0] if v == "true" else extra[p][1] for p, v in sorted(c.items()))
            m = {"model": M + f"block/{name}{suffix}"}
            if r:
                m["y"] = r
            variants[key] = m
    w(A / f"blockstates/{name}.json", {"variants": variants})


def models():
    for head in (False, True):
        for broken in (False, True):
            model("rotted_bed_frame" + ("_head" if head else "") + ("_broken" if broken else ""), WOOD, bed_frame(head, broken))
    # the bed frame: head/foot by HEAD, broken or whole by the block's position (a random pick, the same each time)
    variants = {}
    for f, r in ROT.items():
        for head in ("true", "false"):
            base = "rotted_bed_frame" + ("_head" if head == "true" else "")
            variants[f"facing={f},head={head}"] = [{"model": M + f"block/{base}", **({"y": r} if r else {})},
                                                   {"model": M + f"block/{base}_broken", **({"y": r} if r else {})}]
    w(A / "blockstates/rotted_bed_frame.json", {"variants": variants})
    model("wardens_weapon_rack", WOOD, weapon_rack(True))
    model("wardens_weapon_rack_empty", WOOD, weapon_rack(False))
    facing_state("wardens_weapon_rack", {"spear": ("", "_empty")})
    model("broken_map_table", dict(WOOD, map=M + "block/ward_map"), map_table(), cutout=True)
    facing_state("broken_map_table")
    model("wardens_cairn", STONES, cairn(False))
    model("wardens_cairn_tilted", STONES, cairn(True))
    facing_state("wardens_cairn", {"tilt": ("_tilted", "")})
    model("graveyard_helm", {"particle": M + "block/beacon_basket", "rust": M + "block/beacon_basket"}, helm(False))
    model("graveyard_helm_tilted", {"particle": M + "block/beacon_basket", "rust": M + "block/beacon_basket"}, helm(True))
    facing_state("graveyard_helm", {"tilt": ("_tilted", "")})
    for name, m in (("rotted_bed_frame", "rotted_bed_frame_head"), ("wardens_weapon_rack", None), ("broken_map_table", None),
                    ("wardens_cairn", None), ("graveyard_helm", None)):
        w(A / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": M + "block/" + (m or name)}})


# ---------------------------------------------------------------- loot, tags, lang
def drop_self(name):
    w(D / f"mechanical/loot_table/blocks/{name}.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [
        {"type": "minecraft:item", "name": M + name}], "condition": {"type": "minecraft:survives_explosion"}}],
        "random_sequence": f"mechanical:blocks/{name}"})


def tag(path, *values):
    p = D / path
    t = json.loads(p.read_text(encoding="utf-8")) if p.exists() else {"values": []}
    for v in values:
        if v not in t["values"]:
            t["values"].append(v)
    w(p, t)


LANG = {
    "block.mechanical.rotted_bed_frame": "Rotted Bed Frame",
    "block.mechanical.wardens_weapon_rack": "Wardens' Weapon Rack",
    "block.mechanical.broken_map_table": "Broken Map Table",
    "block.mechanical.wardens_cairn": "Warden's Cairn",
    "block.mechanical.graveyard_helm": "Rusted Helm on a Cairn",
    "item.mechanical.ward_keepers_map": "The Old Ward, as the Keepers Drew It",
    "message.mechanical.map_table.copied": "The map on the table is too far gone to lift, but you copy the wall's line onto a fresh sheet",
    "message.mechanical.map_table.have": "You already carry the keepers' map of the wall",
    "message.mechanical.map_table.faded": "The ink has faded past reading",
    "message.mechanical.weapon_rack.taken": "You work the rusted spearhead loose from its rotten shaft",
    "message.mechanical.wardens_cairn.disturbed": "The dead of the watch do not forgive the hand that disturbs them",
    "gui.mechanical.loading.ward_ruins": "Letting the wardens' halls fall",
}


def main():
    textures()
    models()
    for n in ("rotted_bed_frame", "wardens_weapon_rack", "broken_map_table"):
        drop_self(n)
    # the cairn and the helm are grave goods: they drop nothing (WardRuins.GraveBlock lays the Ward's Curse on the digger)
    tag("minecraft/tags/block/mineable/axe.json", *(M + n for n in ("rotted_bed_frame", "wardens_weapon_rack", "broken_map_table")))
    tag("minecraft/tags/block/mineable/pickaxe.json", M + "wardens_cairn", M + "graveyard_helm")
    p = A / "lang/en_us.json"
    d = json.loads(p.read_text(encoding="utf-8"))
    d.update(LANG)
    p.write_text(json.dumps(d, indent=2, ensure_ascii=True) + "\n", encoding="utf-8")
    print("ward ruins: blocks written")


if __name__ == "__main__":
    main()
