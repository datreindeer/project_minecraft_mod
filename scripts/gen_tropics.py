"""Data and models of the fruit plants with their own shapes (docs/fruit-visuals-plan.md; Java: Tropics,
worldgen/TropicPlantFeature, GrapeVineFeature): Banana, Coconut Palm and Papaya (stem, crown with the big leaves and the
fruit, outer fronds), the Kiwi and Passion Fruit vines, Pineapple, Dragon Fruit and Physalis, their loot, worldgen, items,
tags and lang. Textures: scripts/gen_tropics_textures.py. Previews: scripts/tropics_preview.py.
Generator order: after gen_flora.py. Run: python scripts/gen_tropics.py"""
import json
import math
from pathlib import Path
from climate import climate
from fruit_homes import HOMES
from model_zfix import defight_model  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent / "src/main/resources"
A, D = ROOT / "assets/mechanical", ROOT / "data"
M, S = "minecraft:", "mechanical:"
T = S + "block/"


def read(path, default):
    return json.loads(path.read_text(encoding="utf-8")) if path.exists() else default


def w(path, obj, ascii=False):
    obj = defight_model(obj)
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2, ensure_ascii=ascii) + "\n", encoding="utf-8")


def tag(path, *values):
    t = read(path, {"values": []})
    t["values"] += [v for v in values if v not in t["values"]]
    w(path, t)


def homes(name, tmin, tmax, dmin, dmax):
    """HOMES[name], checked against the plant's climate window (beaches are no "land biome" in climate(): 0.8, 0.4)."""
    ok = set(climate(tmin, tmax, dmin, dmax)) | ({M + "beach"} if tmin <= 0.8 <= tmax and dmin <= 0.4 <= dmax else set())
    off = set(HOMES[name]) - ok
    assert not off, f"{name}: outside its climate window: {sorted(off)}"
    return HOMES[name]


def model(name, textures, elements):
    for e in elements:  # the game refuses a model outside -16..32
        assert all(-16 <= v <= 32 for v in e["from"] + e["to"]), (name, e["from"], e["to"])
    w(A / f"models/block/{name}.json", {"parent": M + "block/block", "ambientocclusion": False,
                                        "textures": {"particle": next(iter(textures.values())), **textures}, "elements": elements})


# ---------------------------------------------------------------- geometry
def box(f, t, tex, rot=None, uv=None):
    """A box; the texture is taken from its size (so a small box shows a small piece of the skin)."""
    dx, dy, dz = (t[i] - f[i] for i in range(3))
    size = {"north": (dx, dy), "south": (dx, dy), "east": (dz, dy), "west": (dz, dy), "up": (dx, dz), "down": (dx, dz)}
    el = {"from": [round(v, 3) for v in f], "to": [round(v, 3) for v in t],
          "faces": {d: {"uv": uv or [0, 0, round(min(16, a), 3), round(min(16, b), 3)], "texture": tex} for d, (a, b) in size.items()}}
    if rot:
        el["rotation"] = rot
    return el


def turn(origin, x=0, y=0):
    """Free rotation: tilt about x first (positive lifts the north end), then turn about y."""
    return {"origin": [round(v, 3) for v in origin], "x": round(x, 2), "y": round(y, 2), "z": 0}


def midpoints(origin, yaw, segments):
    """Where each segment of a bending leaf has its middle, and its end, seen from the leaf's origin."""
    ox, oy, oz = origin
    turn_ = math.radians(yaw)
    at = lambda y, r: (ox - math.sin(turn_) * r, y, oz - math.cos(turn_) * r)
    y, r, mids = oy, 0.0, []
    for length, pitch, width in segments:
        a = math.radians(pitch)
        mids.append(at(y + length / 2 * math.sin(a), r + length / 2 * math.cos(a)))
        y += length * math.sin(a)
        r += length * math.cos(a)
    return mids, at(y, r)


def blade(origin, yaw, segments, tex, u=(0, 16)):
    """A long leaf from origin, pointing north turned by yaw, bending along its length. segments: (length, pitch, width);
    the texture's strip u runs along it, the base at the bottom (v 16). Each segment turns about its own middle, so its
    untilted box stays near where it ends up (the game's limit is -16..32)."""
    total, done, els = sum(s[0] for s in segments), 0.0, []
    for (length, pitch, width), (x, y, z) in zip(segments, midpoints(origin, yaw, segments)[0]):
        v_base, v_tip = 16 - 16 * done / total, 16 - 16 * (done + length) / total
        u0, u1 = u
        els.append({"from": [round(x - width / 2, 3), round(y, 3), round(z - length / 2, 3)],
                    "to": [round(x + width / 2, 3), round(y, 3), round(z + length / 2, 3)], "shade": False, "rotation": turn((x, y, z), pitch, yaw),
                    "faces": {"up": {"uv": [u0, round(v_tip, 3), u1, round(v_base, 3)], "texture": tex},
                              "down": {"uv": [u0, round(v_base, 3), u1, round(v_tip, 3)], "texture": tex}}})
        done += length
    return els


def cross(x, z, y0, y1, width, tex, yaw=45):
    """Two upright planes crossed, the whole texture on each."""
    els = []
    for a in (yaw, -yaw):
        els.append({"from": [x - width / 2, y0, z], "to": [x + width / 2, y1, z], "shade": False, "rotation": turn((x, y0, z), 0, a),
                    "faces": {d: {"uv": [0, 0, 16, 16], "texture": tex} for d in ("north", "south")}})
    return els


def blob(cx, cy, cz, wide, tall, tex, rot=None):
    """A rounded fruit: a box with a slimmer, taller one and a wider, flatter one through it."""
    h, th = wide / 2, tall / 2
    return [box((cx - h, cy - th * 0.7, cz - h), (cx + h, cy + th * 0.7, cz + h), tex, rot),
            box((cx - h * 0.66, cy - th, cz - h * 0.66), (cx + h * 0.66, cy + th, cz + h * 0.66), tex, rot),
            box((cx - h * 1.14, cy - th * 0.36, cz - h * 0.8), (cx + h * 1.14, cy + th * 0.36, cz + h * 0.8), tex, rot),
            box((cx - h * 0.8, cy - th * 0.34, cz - h * 1.14), (cx + h * 0.8, cy + th * 0.34, cz + h * 1.14), tex, rot)]


# ---------------------------------------------------------------- stems
LEAN = [0, 0, 1, 3, 6, 9, 12, 14, 16]  # Tropics.LEAN
SHIFT_AT = 5
FACINGS = (("north", 0), ("east", 90), ("south", 180), ("west", 270))


def stem_model(name, side, top, radius, slices):
    """slices: (y0, y1, z offset toward north, extra radius)."""
    els = []
    for y0, y1, off, extra in slices:
        r = radius + extra
        el = box((8 - r, y0, 8 - off - r), (8 + r, y1, 8 - off + r), "#side")
        for d, f in el["faces"].items():
            if d in ("up", "down"):
                f["texture"], f["uv"] = "#top", [8 - r, 8 - r, 8 + r, 8 + r]
            else:
                f["uv"] = [8 - r, 16 - y1, 8 + r, 16 - y0]
        els.append(el)
    model(name, {"side": T + side, "top": T + top}, els)


def states(block, variants):
    w(A / f"blockstates/{block}.json", {"variants": variants})


def apply(name, y):
    return {"model": T + name, **({"y": y} if y else {})}


def stems():
    stem_model("banana_stem", "banana_stem", "banana_stem_top", 4.2, [(0, 16, 0, 0)])
    stem_model("papaya_trunk", "papaya_trunk", "papaya_trunk_top", 3, [(0, 16, 0, 0)])
    for s in range(8):  # four slices per block, stepping along the lean; segment 0 is the swollen foot
        slices = []
        for i in range(4):
            off = LEAN[s] + (LEAN[s + 1] - LEAN[s]) * (i + 0.5) / 4 - (16 if s >= SHIFT_AT else 0)
            flare = (1.6 - i * 0.5 if s == 0 else 0) + (0.35 if i == 3 else 0)  # a lip at the top of every block: a leaf scar ring
            slices.append((i * 4, i * 4 + 4, round(off, 2), flare))
        stem_model(f"coconut_trunk_{s}", "coconut_trunk", "coconut_trunk_top", 2.8, slices)
    for trunk, names in (("banana_stem", ["banana_stem"] * 8), ("papaya_trunk", ["papaya_trunk"] * 8),
                         ("coconut_trunk", [f"coconut_trunk_{s}" for s in range(8)])):
        states(trunk, {f"facing={f},segment={s}": apply(names[s], y if trunk == "coconut_trunk" else 0)
                       for f, y in FACINGS for s in range(8)})


# ---------------------------------------------------------------- crowns (built for facing north; the fruit hangs below them)
def banana_fruit(age):
    """A bunch on a stalk that bends out of the crown and hangs down the north side: tiers of upturned fingers, the purple
    bud at the end."""
    if not age:
        return []
    els = [box((7.2, 4, 1), (8.8, 5.6, 6), "#stalk"), box((7.2, -12, -0.6), (8.8, 5, 1), "#stalk")]
    tiers = {1: 0, 2: 3, 3: 4}[age]
    skin = "#ripe" if age == 3 else "#green"
    for t in range(tiers):
        y = 1.6 - t * 3.3
        for k in range(6):
            yaw = k * 60 + t * 30
            o = (8, y, 0.2)
            thick = 0.62 if age == 2 else 0.82
            els.append(box((8 - thick, y - thick, -3.4), (8 + thick, y + thick, -0.2), skin, turn(o, -12, yaw)))  # out from the stalk
            els.append(box((8 - thick, y - thick, -4.6), (8 + thick, y + 2.6 if age == 3 else y + 2.0, -3.1), skin, turn(o, -12, yaw)))  # turned up
    bud_y = -11.4 if age > 1 else -6
    if age == 1:
        for k in range(5):
            els.append(box((7.5, -2.5, -3.4), (8.5, -1.2, -0.6), "#floret", turn((8, -2, 0.2), -20, k * 72)))
    size = 1.0 if age == 1 else 0.75 if age == 2 else 0.6
    for dy, half in ((0, 1.6), (-1.6, 2.2), (-3.4, 1.7), (-4.8, 0.9)):
        h = half * size
        els.append(box((8 - h, bud_y + dy * size - 1.0 * size, 0.2 - h), (8 + h, bud_y + dy * size + 0.8 * size, 0.2 + h), "#bud"))
    return els


def coconut_fruit(age):
    if not age:
        return []
    els = []
    if age == 1:
        for yaw in (30, 110, 200, 290):
            els += blade((8, 2, 8), yaw, [(4, 15, 4), (5, -55, 5), (4, -80, 5)], "#blossom")
        return els
    for cx, cy, cz, size in ((3.4, -2.2, 6.2, 5.8), (12.6, -3.4, 9.6, 6.0), (8.8, -2.8, 2.8, 5.6), (6.6, -5.0, 12.6, 5.2)):
        if age == 2:
            size *= 0.72
        els += blob(cx, cy, cz, size, size * 1.15, "#ripe" if age == 3 else "#green")
        els.append(box((cx - 0.5, cy, cz - 0.5), (cx + 0.5, 2.5, cz + 0.5), "#stalk"))
    return els


def papaya_fruit(age):
    if not age:
        return []
    els = []
    spots = [(0, -2.6, 0), (72, -5.4, 0.3), (144, -3.0, -0.2), (216, -7.6, 0.2), (288, -4.6, 0), (36, -9.6, 0), (180, -10.4, 0.2)]
    for i, (yaw, y, out) in enumerate(spots):
        rot = turn((8, y, 8), 0, yaw)
        if age == 1:
            els.append(box((7.2, y + 1, 3.6), (8.8, y + 2.6, 5.2), "#floret", rot))
            els.append(box((7.6, y + 2.6, 4), (8.4, y + 3.4, 4.8), "#floret", rot))
            continue
        wide, tall = (2.4, 3.4) if age == 2 else (3.4, 5.4)
        z = 5 - wide / 2 - out
        skin = "#ripe" if age == 3 and i != 5 else "#green"
        els += [box((8 - wide / 2, y - tall / 2, z - wide / 2), (8 + wide / 2, y + tall / 4, z + wide / 2), skin, rot),
                box((8 - wide / 3, y + tall / 4, z - wide / 3), (8 + wide / 3, y + tall / 2, z + wide / 3), skin, rot),
                box((8 - wide / 3, y - tall / 2 - 0.6, z - wide / 3), (8 + wide / 3, y - tall / 2, z + wide / 3), skin, rot)]
    return els


BANANA_TEX = {"leaf": T + "banana_leaf", "old": T + "banana_leaf_old", "stem": T + "banana_stem", "stalk": T + "papaya_stalk",
              "green": T + "banana_green", "ripe": T + "banana_ripe", "bud": T + "banana_bud", "floret": T + "banana_floret"}
COCONUT_TEX = {"frond": T + "coconut_frond", "fibre": T + "coconut_fibre", "stalk": T + "papaya_stalk", "green": T + "coconut_green",
               "ripe": T + "coconut_ripe", "blossom": T + "palm_blossom"}
PAPAYA_TEX = {"leaf": T + "papaya_leaf", "stalk": T + "papaya_stalk", "stem": T + "papaya_trunk", "green": T + "papaya_green",
              "ripe": T + "papaya_ripe", "floret": T + "banana_floret"}


def banana_crown():
    els = [box((4.5, 0, 4.5), (11.5, 7, 11.5), "#stem")]
    els += blade((8, 5, 8), 20, [(7, 80, 3), (8, 76, 6), (6, 62, 4)], "#old", (8, 16))  # the young leaf, still rolled
    for i, yaw in enumerate((45, 135, 225, 315)):  # the four big diagonal paddles
        rise = 52 if i % 2 else 36
        els += blade((8, 6, 8), yaw, [(4, rise + 14, 3), (8, rise - 6, 13), (8, 0, 15), (7, -40, 11)], "#leaf", (0, 8) if i % 3 else (8, 16))
    els += blade((8, 6, 8), 162, [(6, 74, 3), (11, 56, 14), (9, 22, 12)], "#leaf", (0, 8))
    els += blade((8, 6, 8), 287, [(6, 76, 3), (11, 62, 14), (9, 30, 11)], "#leaf", (8, 16))
    els += blade((8, 7, 8), 70, [(6, 68, 3), (10, 44, 13), (8, 8, 11)], "#leaf", (0, 8))
    els += blade((8, 3, 8), 118, [(5, -20, 2), (6, -68, 6), (6, -84, 6)], "#old", (0, 8))  # a dry one hanging down the stem
    els += blade((8, 2, 8), 250, [(5, -35, 2), (8, -80, 5)], "#old", (0, 8))
    return els


def coconut_crown():
    els = [box((5.4, 0, 5.4), (10.6, 4, 10.6), "#fibre"), box((6.2, 4, 6.2), (9.8, 7, 9.8), "#fibre")]
    for yaw in (45, 135, 225, 315):
        els += blade((8, 4, 8), yaw, [(8, 42, 8), (9, 12, 15), (8, -24, 12), (7, -58, 8)], "#frond", (0, 8))
    for yaw in (20, 112, 196, 292):  # a tier standing higher
        els += blade((8, 5, 8), yaw, [(8, 58, 5), (9, 34, 13), (8, 2, 12), (5, -46, 7)], "#frond", (0, 8))
    for yaw, p in ((70, 76), (240, 80)):  # the young ones
        els += blade((8, 6, 8), yaw, [(7, p, 3), (9, p - 16, 8), (6, p - 46, 6)], "#frond", (0, 8))
    return els


def papaya_crown():
    els = [box((5.6, 0, 5.6), (10.4, 4, 10.4), "#stem"), box((6.6, 4, 6.6), (9.4, 7, 9.4), "#stalk")]
    for yaw, y, rise, stalk, size in ((0, 2, 14, 10, 17), (52, 4, 34, 10, 16), (101, 1, 2, 11, 17), (148, 5, 40, 8, 15), (196, 3, 20, 11, 17),
                                      (250, 5, 44, 8, 15), (303, 2, 8, 11, 17), (25, 6, 58, 7, 13), (170, 6, 66, 7, 13), (280, 6, 72, 6, 11),
                                      (75, 3, 22, 9, 14), (225, 1, 6, 8, 14)):
        o, size = (8, y, 8), min(size, 14)
        a = math.radians(rise)
        els += blade(o, yaw, [(stalk, rise, 0.8)], "#stalk")
        # the leaf sits at the stalk's end, tipped outward and down
        tip = stalk - 4.2
        r = math.radians(yaw)
        end = (8 - math.sin(r) * tip * math.cos(a), y + tip * math.sin(a) + 0.2, 8 - math.cos(r) * tip * math.cos(a))
        els += blade(end, yaw, [(size * 0.55, max(2, rise - 14), size), (size * 0.45, -38, size)], "#leaf")
    return els


def frond_block(tex, segments, extra=()):
    """The outer block's leaf, built for facing north: it starts at the crown's middle, one block to the south."""
    els = blade((8, 7, 24), 0, segments[0], tex, (0, 8))
    for yaw, segs, u in extra:
        els += blade((8, 6, 24), yaw, segs, tex, u)
    return els


def crowns():
    for name, tex, leaves, fruit in (("banana_crown", BANANA_TEX, banana_crown(), banana_fruit),
                                     ("coconut_crown", COCONUT_TEX, coconut_crown(), coconut_fruit),
                                     ("papaya_crown", PAPAYA_TEX, papaya_crown(), papaya_fruit)):
        for age in range(4):
            model(f"{name}_{age}", tex, leaves + fruit(age))
        states(name, {f"age={age},facing={f}": apply(f"{name}_{age}", y) for age in range(4) for f, y in FACINGS})
    a = frond_block("#leaf", [[(6, 56, 3), (9, 30, 14), (10, 2, 16), (9, -34, 14), (7, -58, 10)]])
    b = frond_block("#leaf", [[(6, 48, 3), (9, 16, 13), (10, -16, 16), (9, -48, 13), (6, -70, 9)]])
    model("banana_leaf_a", BANANA_TEX, a)
    model("banana_leaf_b", BANANA_TEX, b)
    c = frond_block("#frond", [[(9, 36, 8), (10, 14, 16), (10, -12, 16), (9, -38, 13), (7, -60, 9)]])
    d = frond_block("#frond", [[(9, 20, 8), (10, -4, 16), (10, -30, 15), (9, -56, 12), (7, -74, 8)]])
    model("coconut_frond_a", COCONUT_TEX, c)
    model("coconut_frond_b", COCONUT_TEX, d)
    for name in ("banana_leaf", "coconut_frond"):
        states(name, {f"facing={f}": [apply(f"{name}_{v}", y) for v in "ab"] for f, y in FACINGS})


# ---------------------------------------------------------------- vines (as the grape vine, gen_flora.py)
VINE_LOOKS = {"stage0": {"age": "0", "leafless": "false"}, "stage1": {"age": "1", "leafless": "false"},
              "stage2": {"age": "2", "leafless": "false"}, "stage3": {"age": "3", "leafless": "false"}, "bare": {"leafless": "true"}}


def vine(name):
    def plane(f, t, faces, tex, mirror=False):
        return {"from": f, "to": t, "shade": False,
                "faces": {d: {"uv": [16, 0, 0, 16] if mirror else [0, 0, 16, 16], "texture": tex, "tintindex": 0} for d in faces}}

    parts = []
    for look, when in VINE_LOOKS.items():
        tex = {"particle": T + f"{name}_{look}", "vine": T + f"{name}_{look}"}
        side = [plane([0, 0, 0.8], [16, 16, 0.8], ("north", "south"), "#vine")]
        up = [plane([0, 15.2, 0], [16, 15.2, 16], ("up", "down"), "#vine")]
        if look in ("stage1", "stage2", "stage3"):
            tex["fruit"] = T + f"{name}_{look}_fruit"
            side.append(plane([0, 0, 2.4], [16, 16, 2.4], ("north", "south"), "#fruit"))
            up.append(plane([0, 13.6, 0], [16, 13.6, 16], ("down",), "#fruit"))
        w(A / f"models/block/{name}_{look}.json", {"ambientocclusion": False, "textures": tex, "elements": side})
        mirrored = [plane(e["from"], e["to"], ("north", "south"), e["faces"]["north"]["texture"], True) for e in side]
        w(A / f"models/block/{name}_{look}_m.json", {"ambientocclusion": False, "textures": tex, "elements": mirrored})
        w(A / f"models/block/{name}_up_{look}.json", {"ambientocclusion": False, "textures": tex, "elements": up})
        for d, y in FACINGS:
            parts.append({"when": {d: "true", **when}, "apply": [apply(f"{name}_{look}", y), apply(f"{name}_{look}_m", y)]})
        parts.append({"when": {"up": "true", **when}, "apply": {"model": T + f"{name}_up_{look}"}})
    w(A / f"blockstates/{name}.json", {"multipart": parts})


# ---------------------------------------------------------------- ground plants
def pineapple(age):
    big = 0.6 if age == 0 else 1.0
    els = []
    for i in range(26):
        yaw = i * 137.5 % 360
        pitch = (20, 40, 58, 74)[i % 4] if i < 22 else 82
        length = (11, 12, 11, 9)[i % 4] * big
        els += blade((8, 0.5, 8), yaw, [(length * 0.55, pitch, 4 * big), (length * 0.45, pitch - 26, 4 * big)], "#leaf")
    if age == 1:
        els.append(box((7.4, 0, 7.4), (8.6, 8, 8.6), "#stalk"))
        els += blob(8, 9.6, 8, 3.2, 3.8, "#flower")
    if age >= 2:
        skin = "#ripe" if age == 3 else "#green"
        wide, y0, y1 = (3.6, 5, 10) if age == 2 else (5.2, 4, 11.6)
        h = wide / 2
        els.append(box((7.2, 0, 7.2), (8.8, y0, 8.8), "#stalk"))
        els.append(box((8 - h, y0 + 0.8, 8 - h), (8 + h, y1 - 0.8, 8 + h), skin))
        els.append(box((8 - h * 0.7, y0, 8 - h * 0.7), (8 + h * 0.7, y1, 8 + h * 0.7), skin))
        for i in range(8):  # the tuft of small leaves on top
            els += blade((8, y1 - 0.2, 8), i * 137.5 % 360, [(2.4 + i % 3, 44 + (i % 4) * 13, 2.2)], "#leaf")
    return els


def rib(origin, yaw, segments):
    """A dragon fruit stem: the flat blade twice, the second turned upright, so it has body from every side."""
    els = blade(origin, yaw, segments, "#stem")
    for (length, pitch, width), (x, y, z) in zip(segments, midpoints(origin, yaw, segments)[0]):
        els.append({"from": [round(x, 3), round(y - width / 2, 3), round(z - length / 2, 3)],
                    "to": [round(x, 3), round(y + width / 2, 3), round(z + length / 2, 3)], "shade": False, "rotation": turn((x, y, z), pitch, yaw),
                    "faces": {d: {"uv": [0, 0, 16, 16], "rotation": 90, "texture": "#stem"} for d in ("east", "west")}})
    return els


def segment_end(origin, yaw, segments):
    return midpoints(origin, yaw, segments)[1]


def dragon_fruit(age):
    top = 7 if age == 0 else 13
    els = [box((7, 0, 7), (9, top, 9), "#stake")]
    if age == 0:
        for yaw in (0, 140):
            els += rib((8, 0.5, 8), yaw, [(3, 20, 4), (6, 82, 4)])
        return els
    for yaw in (20, 200):  # climbing the stake
        r = math.radians(yaw)
        els += rib((8 - math.sin(r) * 1.6, 0, 8 - math.cos(r) * 1.6), yaw, [(12, 90, 4)])
    arms = [(0, [(4, 40, 4), (5, -10, 4), (6, -72, 4)]), (95, [(5, 30, 4), (5, -30, 4), (4, -80, 4)]),
            (178, [(4, 45, 4), (5, -5, 4), (7, -68, 4)]), (272, [(5, 35, 4), (4, -25, 4), (5, -78, 4)])]
    for i, (yaw, segs) in enumerate(arms):
        o = (8, 12, 8)
        els += rib(o, yaw, segs)
        if i == 3 and age != 3:
            continue
        x, y, z = segment_end(o, yaw, segs[:2])
        if age == 1:
            els += cross(round(x, 2), round(z, 2), round(y - 1, 2), round(y + 5, 2), 6, "#flower")
        else:
            wide, tall = (2.2, 3.0) if age == 2 else (3.6, 4.6)
            skin = "#ripe" if age == 3 else "#green"
            cy = y - tall / 2
            els += blob(round(x, 2), round(cy, 2), round(z, 2), wide, tall, skin)
            for k in range(4):  # the leafy scales that curl off the fruit
                els += blade((round(x, 2), round(cy, 2), round(z, 2)), k * 90 + 45, [(wide * 0.6 + 0.8, 10, 2.2), (1.8, 60, 1.4)], "#scale")
    return els


def physalis(age, frozen=False):
    els = []
    stems = [(20, 58, 12), (130, 66, 13), (215, 48, 11), (305, 62, 12), (80, 84, 13)]
    if age == 0:
        stems = [(20, 62, 6), (170, 74, 7), (290, 58, 5)]
    for n, (yaw, pitch, length) in enumerate(stems):
        o = (8, 0, 8)
        segs = [(length * 0.6, pitch + 8, 0.9), (length * 0.4, pitch - 18, 0.9)]
        els += blade(o, yaw, segs, "#stem")
        if frozen:
            continue
        for k, part in enumerate((0.42, 0.68, 1.0)):
            end = segment_end(o, yaw, [segs[0]] if part == 1.0 else [(length * part, pitch + 8, 1)])
            if part == 1.0:
                end = segment_end(o, yaw, segs)
            p = tuple(round(v, 2) for v in end)
            size = 5 if age else 3.6
            els += blade(p, yaw + (75 if k % 2 else -75) if part < 1 else yaw, [(size, 12 - k * 6, size)], "#leaf")
        if age and n != 4:
            x, y, z = (round(v, 2) for v in segment_end(o, yaw + 8, [(length * 0.72, pitch - 4, 1)]))
            if age == 1:
                els.append({"from": [x - 2, y, z - 2], "to": [x + 2, y, z + 2], "shade": False,
                            "faces": {d: {"uv": [0, 0, 16, 16], "texture": "#flower"} for d in ("up", "down")}})
            else:
                size = 4.6 if age == 2 else 5.4
                els += cross(x, z, max(0.2, round(y - size, 2)), round(max(0.2, y - size) + size, 2), size, "#green" if age == 2 else "#ripe")
                if n % 2 == 0:
                    x2, z2 = round(16 - x, 2) * 0.5 + 4, round(16 - z, 2) * 0.5 + 4
                    els += cross(x2, z2, 2.0, 2.0 + size * 0.8, size * 0.8, "#green" if age == 2 else "#ripe")
    return els


GROUND = {
    "pineapple_plant": (pineapple, {"leaf": T + "pineapple_leaf", "stalk": T + "banana_stem", "flower": T + "pineapple_flower",
                                    "green": T + "pineapple_green", "ripe": T + "pineapple_ripe"}),
    "dragon_fruit_cactus": (dragon_fruit, {"stem": T + "dragon_fruit_stem", "stake": T + "dragon_fruit_stake", "flower": T + "dragon_fruit_flower",
                                           "scale": T + "dragon_green", "green": T + "dragon_green", "ripe": T + "dragon_ripe"}),
    "physalis_bush": (physalis, {"leaf": T + "physalis_leaf", "stem": T + "physalis_stem", "flower": T + "physalis_flower",
                                 "green": T + "physalis_lantern_green", "ripe": T + "physalis_lantern_ripe"}),
}


def ground_plants():
    for name, (build, tex) in GROUND.items():
        for age in range(4):
            model(f"{name}_stage{age}", tex, build(age))
        if name == "physalis_bush":
            model(f"{name}_frozen", tex, build(1, True))
        states(name, {f"age={age},frozen={str(frozen).lower()}": [apply(f"{name}_frozen" if frozen and name == "physalis_bush" else f"{name}_stage{age}", y)
                                                                  for y in (0, 90, 180, 270)] for age in range(4) for frozen in (False, True)})


# ---------------------------------------------------------------- items, lang, loot, tags
FRUIT = {"bananas": ("Bananas", 3), "coconut": ("Coconut", 10), "papaya": ("Papaya", 3), "kiwi": ("Kiwi", 10),
         "passion_fruit": ("Passion Fruit", 3), "pineapple": ("Pineapple", 10), "dragon_fruit": ("Dragon Fruit", 3), "physalis": ("Physalis", 10)}
# planting item (a block): English, its picture (a block texture or its own item texture)
PLANTING = {"banana_sucker": ("Banana Sucker", "block/banana_sucker"), "coconut_sapling": ("Sprouting Coconut", "block/coconut_sapling"),
            "papaya_sapling": ("Papaya Sapling", "block/papaya_sapling"), "kiwi_vine": ("Kiwi Vine", "item/kiwi_vine"),
            "passion_fruit_vine": ("Passion Fruit Vine", "item/passion_fruit_vine"), "pineapple_plant": ("Pineapple Top", "item/pineapple_top"),
            "dragon_fruit_cactus": ("Dragon Fruit Cutting", "item/dragon_fruit_cutting"), "physalis_bush": ("Physalis Plant", "item/physalis_plant")}
PARTS = {"banana_stem": "Banana Stem", "banana_crown": "Banana Crown", "banana_leaf": "Banana Leaf", "coconut_trunk": "Coconut Palm Trunk",
         "coconut_crown": "Coconut Palm Crown", "coconut_frond": "Coconut Palm Frond", "papaya_trunk": "Papaya Trunk", "papaya_crown": "Papaya Crown"}
PART_ICON = {"banana_stem": T + "banana_stem", "banana_crown": T + "banana_leaf", "banana_leaf": T + "banana_leaf",
             "coconut_trunk": T + "coconut_trunk", "coconut_crown": T + "coconut_frond", "coconut_frond": T + "coconut_frond",
             "papaya_trunk": T + "papaya_trunk", "papaya_crown": T + "papaya_leaf"}


def flat_item(name, tex):
    w(A / f"models/item/{name}.json", {"parent": M + "item/generated", "textures": {"layer0": tex}})
    w(A / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": S + f"item/{name}"}})


def pool(item, lo=1, hi=1, condition=None):
    entry = {"type": "minecraft:item", "name": item}
    if hi > 1:
        entry["modifier"] = [{"type": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": lo, "max": hi}}]
    return {"rolls": 1, **({"condition": condition} if condition else {}), "entries": [entry]}


def loot(block, *pools):
    w(D / f"mechanical/loot_table/blocks/{block}.json", {"type": "minecraft:block", "pools": list(pools),
                                                          "random_sequence": f"mechanical:blocks/{block}"})


def is_state(block, **state):
    return {"type": "minecraft:match_block", "blocks": S + block, "state": state}


CUT = {"type": "minecraft:any_of", "terms": [{"type": "minecraft:match_tool", "predicate": {"items": "#mechanical:knives"}},
                                             {"type": "minecraft:match_tool", "predicate": {"items": M + "shears"}}]}


def data():
    lang = read(A / "lang/en_us.json", {})
    for item, (en, days) in FRUIT.items():
        flat_item(item, S + f"item/{item}")
        lang[f"item.mechanical.{item}"] = en
        for t in ("basket_storable", f"perishes_{days}_days"):
            tag(D / f"mechanical/tags/item/{t}.json", S + item)
    tag(D / "mechanical/tags/item/dryable_berries.json", *(S + i for i in ("physalis", "bananas", "papaya", "kiwi", "pineapple", "dragon_fruit")))
    for block, (en, tex) in PLANTING.items():
        flat_item(block, S + tex)
        lang[f"block.mechanical.{block}"] = en
        tag(D / "mechanical/tags/item/compostable.json", S + block)
    for block, en in PARTS.items():
        flat_item(block, PART_ICON[block])
        lang[f"block.mechanical.{block}"] = en
    for block in ("banana_sucker", "coconut_sapling", "papaya_sapling"):
        w(A / f"models/block/{block}.json", {"parent": M + "block/cross", "textures": {"cross": T + block}})
        states(block, {"": {"model": T + block}})
        loot(block, pool(S + block))
    # banana, coconut, papaya: the crown gives a new plant and its ripe fruit
    loot("banana_crown", pool(S + "banana_sucker", 1, 2), pool(S + "bananas", 3, 5, is_state("banana_crown", age="3")))
    loot("coconut_crown", pool(S + "coconut_sapling"), pool(S + "coconut", 1, 2, is_state("coconut_crown", age="3")))
    loot("papaya_crown", pool(S + "papaya_sapling", 1, 2), pool(S + "papaya", 1, 2, is_state("papaya_crown", age="3")))
    loot("banana_stem", pool(S + "plant_fibre", 1, 3))
    loot("papaya_trunk", pool(S + "plant_fibre", 1, 2))
    loot("coconut_trunk", pool(S + "coconut_trunk"))
    loot("banana_leaf", pool(S + "plant_fibre", 1, 2))
    loot("coconut_frond", pool(M + "stick", 1, 2))
    for block, fruit in (("kiwi_vine", "kiwi"), ("passion_fruit_vine", "passion_fruit")):
        loot(block, pool(S + block, condition=CUT), pool(S + fruit, 1, 2, is_state(block, age="3", leafless="false")))
        for t in ("climbable", "replaceable_by_trees"):
            tag(D / f"minecraft/tags/block/{t}.json", S + block)
        tag(D / "minecraft/tags/block/mineable/axe.json", S + block)
    for block, fruit, hi in (("pineapple_plant", "pineapple", 1), ("dragon_fruit_cactus", "dragon_fruit", 2), ("physalis_bush", "physalis", 3)):
        loot(block, pool(S + block), pool(S + fruit, 1, hi, is_state(block, age="3")))
    tag(D / "minecraft/tags/block/mineable/axe.json", S + "banana_stem", S + "coconut_trunk", S + "papaya_trunk")
    w(A / "lang/en_us.json", lang)


# ---------------------------------------------------------------- worldgen
def placed(name, feature, biomes, rarity, heightmap="MOTION_BLOCKING_NO_LEAVES", *extra):
    w(D / f"mechanical/worldgen/placed_feature/{name}.json", {"feature": S + feature, "placement": [
        {"type": "minecraft:rarity_filter", "chance": rarity}, *extra, {"type": "minecraft:in_square"},
        {"type": "minecraft:heightmap", "heightmap": heightmap}, {"type": "minecraft:biome"}]})
    w(D / f"mechanical/neoforge/biome_modifier/add_{name}.json", {"type": "neoforge:add_features", "biomes": biomes,
                                                                  "features": S + name, "step": "vegetal_decoration"})
    print(f"{name}: {', '.join(b.split(':')[1] for b in biomes)}")


def worldgen():
    for kind, window, rarity, name in (("banana", (0.9, 1.0, 0.7, 1.0), 5, "banana_plants"), ("papaya", (0.9, 1.0, 0.7, 1.0), 12, "papaya_plants"),
                                       ("coconut_palm", (0.75, 0.9, 0.3, 0.5), 3, "coconut_palms")):
        w(D / f"mechanical/worldgen/feature/{kind}.json", {"type": S + "tropic_plant", "kind": kind})
        w(D / f"mechanical/worldgen/feature/{name}.json", {"type": S + "tropic_plant", "kind": kind, "wild": True})
        placed(name, name, homes(name, *window), rarity)
    for block, window, rarity in (("kiwi_vine", (0.45, 0.8, 0.7, 1.0), 5), ("passion_fruit_vine", (0.9, 1.0, 0.7, 1.0), 6)):
        w(D / f"mechanical/worldgen/feature/{block}.json", {"type": S + block})
        placed(block, block, homes(block, *window), rarity)
    # ground plants: small patches on natural ground, ripe as the berry bushes are (out of season the fruit falls)
    ground = {"type": "minecraft:any_of", "predicates": [{"type": "minecraft:matching_block_tag", "tag": t, "offset": [0, -1, 0]}
                                                         for t in (M + "substrate_overworld", M + "sand", M + "supports_dry_vegetation")]}
    for block, patch, window, rarity, count in (("pineapple_plant", "pineapple_patch", (0.9, 2.0, 0.0, 0.9), 8, 8),
                                                ("dragon_fruit_cactus", "dragon_fruit_patch", (0.9, 2.0, 0.0, 0.9), 10, 6),
                                                ("physalis_bush", "physalis_patch", (0.5, 0.9, 0.2, 0.8), 14, 8)):
        w(D / f"mechanical/worldgen/feature/{patch}.json", {"type": "minecraft:simple_block", "to_place": {"id": S + block}})
        tri = {"type": "minecraft:trapezoid", "min": -4, "max": 4, "plateau": 0}
        w(D / f"mechanical/worldgen/placed_feature/{patch}.json", {"feature": S + patch, "placement": [
            {"type": "minecraft:rarity_filter", "chance": rarity}, {"type": "minecraft:in_square"}, {"type": "minecraft:count", "count": count},
            {"type": "minecraft:offset", "x": tri, "y": 0, "z": tri}, {"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING_NO_LEAVES"},
            {"type": "minecraft:biome"}, {"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of",
                                                                                              "predicates": [{"type": "minecraft:replaceable"}, ground]}}]})
        biomes = homes(patch, *window)
        w(D / f"mechanical/neoforge/biome_modifier/add_{patch}.json", {"type": "neoforge:add_features", "biomes": biomes,
                                                                       "features": S + patch, "step": "vegetal_decoration"})
        print(f"{patch}: {', '.join(b.split(':')[1] for b in biomes)}")


if __name__ == "__main__":
    stems(); crowns(); vine("kiwi_vine"); vine("passion_fruit_vine"); ground_plants(); data(); worldgen()
    print("tropics ok")
