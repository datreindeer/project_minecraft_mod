"""The Hoarwight (ritual.boss.Hoarwight; docs/ritual-circles-plan.md, Boss details > Cold): model geometry (Java), skin,
three glow layers, spawn egg, lang and the hp_boss tag.

Look (the approved mockup): a frozen dead king. Frost-rimed plate over a dark fur mantle and a torn navy cape, a rusted
iron crown, a pale dead face with deep sockets and glowing blue eyes, a jaw of square teeth with a beard of icicles,
manacles at the wrists. Levels I-III: chains from the manacles and the belt to stakes in the floor. IV (awakened): the
chains broken to swinging stubs, antlers of ice, spiked ice on the pauldrons. V (true form): a crown of ice spikes,
spikes out of the back, lit blue from within through cracks in the armour.

Glow layers: _glow (the eyes, always), _breath (the ice heart in the chest and the throat: drawn as Frost Breath winds
up), _core (V: cracks, ice, the eyes' halo). Which parts each level shows: client.ritual.boss.HoarwightClient.

Texture: 256 x 128 declared, painted at k = 2 (512 x 256 PNG): half-pixel boxes, finer detail on a big model.
Needs the merged Minecraft jar (the Stray's egg). Run: python scripts/gen_hoarwight.py [--preview out.png]
Order: before gen_block_items / gen_advancements / gen_registry.
"""
import glob
import io
import json
import math
import sys
import zipfile
from pathlib import Path

from PIL import Image

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
from box_paint import paint, java_method, write_java   # noqa: E402
from critter_paint import pack, part as _part, cube    # noqa: E402

ROOT = HERE.parent
A = ROOT / "src/main/resources/assets/mechanical"
D = ROOT / "src/main/resources/data"
SIZE, K = (256, 128), 2

STEEL = ["1c222c", "2a323e", "3a4452", "4e5a6a", "667486", "8292a4", "a4b4c4", "c6d4e0", "e4eef6"]
RIME = ["a6b8c8", "c2d2e0", "dae6f0", "eef5fa", "ffffff"]
RUST = ["24140e", "3e2216", "5c301c", "7a4022", "96522a", "b06a34", "c88648"]
FACE = ["2e3640", "56626e", "7e8a96", "a2aeb8", "c2ccd4", "dbe2e8", "eef2f5"]
CLOTH = ["0a0e18", "121a2a", "1a263c", "24344e", "324664", "48607e"]
FUR = ["6e7c8a", "8e9cab", "aebac6", "cbd5de", "e2e9ef", "f6f9fb"]
LEATHER = ["1a1412", "2a201c", "3a2c26", "4c3a30"]
ICE = ["1e4a78", "2c64a0", "407ec0", "5e9ad6", "84b8e8", "acd4f4", "d2ecfc", "f0faff"]
BLUE = ["1a5cc8", "2e86ff", "5cb0ff", "9ad4ff", "d8f2ff", "ffffff"]
CHAIN = ["14161a", "262a30", "3c424a", "5a626c", "7e8892", "a8b2bc"]

GLOW = {"glow": {}, "breath": {}, "core": {}}


def rgb(h):
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def noise(*v):
    n = 0x9e3779b9
    for a in v:
        n = ((n ^ (int(math.floor(a * 2)) & 0xffffffff)) * 0x01000193) & 0xffffffff
        n ^= n >> 15
        n = (n * 0x85ebca6b) & 0xffffffff
        n ^= n >> 13
    return (n & 1023) / 1023


def ramp(r, t):
    return rgb(r[max(0, min(len(r) - 1, int(t * len(r))))])


def mark(kind, q, c):
    """A texel that also shines in a glow layer (the same colour, or g)."""
    GLOW[kind][(q.tx, q.ty)] = c
    return c


def face_t(q, top=.16, bottom=-.18):
    return {"top": top, "bottom": bottom}.get(q.face, 0)


# ---------------------------------------------------------------- materials (q: box_paint's texel; k = 2: q.i/j in half pixels)
def frost(q, c, amount):
    """Rime settles on what faces up and on upper edges."""
    up = q.face == "top" or (q.face != "bottom" and q.j < 2 and noise(q.X, q.Z, 7) < .7)
    if up and noise(q.X * 2, q.Y * 2, q.Z * 2) < amount:
        return ramp(RIME, .3 + .7 * noise(q.X, q.Z, 3))
    return c


def crack(q, salt, every=5):
    """Thin jagged cracks in plate: lit from within at V (the core layer)."""
    u = q.Y * 1.3 + math.sin(q.X * .9 + salt) * 1.6 + q.Z * .3
    return abs((u % every) - every / 2) < .26 and noise(q.X, q.Y, q.Z, salt) < .72


def plate(q, base=.5, rime=.3, cracks=True, salt=0):
    """Frost-rimed steel: darker in the seams, a bright rim on edges, rivets, rime."""
    t = base + face_t(q) + (noise(q.X, q.Y, q.Z, salt) - .5) * .12
    edge = q.i in (0, q.fw - 1) or q.j in (0, q.fh - 1)
    if edge:
        t += .14 if q.face != "bottom" else -.1
    c = ramp(STEEL, t)
    if cracks and q.face not in ("top", "bottom") and crack(q, salt):
        GLOW["core"][(q.tx, q.ty)] = ramp(BLUE, .55 + .3 * noise(q.X, q.Y, 9))
        return ramp(STEEL, .12)
    return frost(q, c, rime)


def chest(q):
    """Breastplate: a ridge down the middle, plates in rows, rivets; rime on the shoulders, darker towards the belt."""
    x, y = abs(q.X), q.y - q.box[1]                                   # y down from the collar
    if q.face == "front":
        if x < .5:
            return frost(q, ramp(STEEL, .72 - y * .02), .35)          # the ridge
        if abs(y - 5.5) < .26 or abs(y - 8.5) < .26:
            return ramp(STEEL, .14)                                   # the seams between the lames
        if (abs(y - 6) < .3 or abs(y - 9) < .3) and abs(x - 4.5) < .3:
            return ramp(RUST, .5)                                     # rivets, rusted
        c = plate(q, .5 - y * .022, .45 - y * .03, salt=1)
        return c
    if q.face == "back":
        return plate(q, .32, .2, salt=2)
    return plate(q, .42 - y * .015, .35, salt=3)


def core(q):
    """The heart of ice set in the breastplate: rimmed with iron, a crystal inside; it is what glows before the breath."""
    if q.face == "front" and 1 <= q.i < q.fw - 1 and 1 <= q.j < q.fh - 1:
        u, v = (q.i - q.fw / 2 + .5) / (q.fw / 2), (q.j - q.fh / 2 + .5) / (q.fh / 2)
        d = abs(u) + abs(v)
        c = ramp(ICE, .95 - d * .55)
        mark("breath", q, ramp(BLUE, .95 - d * .5))
        GLOW["core"][(q.tx, q.ty)] = ramp(BLUE, .6 - d * .3)
        return c
    return ramp(RUST, .3 + face_t(q) + noise(q.X, q.Y, 4) * .2)


def fur(q):
    """The rimed fur mantle: tufts, white on top, grey below."""
    t = .55 + face_t(q, .3, -.35) + (noise(q.X * 2, q.Z * 2, q.Y) - .5) * .35
    if q.face not in ("top", "bottom"):
        t += .18 - .1 * q.j
        if q.j == q.fh - 1 and noise(q.X * 2, q.Z * 2) < .5:
            return None if noise(q.X * 2, q.Z * 2, 5) < .4 else ramp(FUR, .1)  # ragged hem
    return ramp(FUR, t)


def cape(q):
    """Torn navy cape: folds running down, frost along the top, a ragged hem with holes."""
    y, x = q.y - q.box[1], q.x - q.box[0]
    hem = q.box[4] - 1.5 - 2.5 * noise(x * .7, 1) - (1.5 if noise(x * .35, 2) < .3 else 0)
    if y > hem or (y > hem - 5 and noise(x, y * .7, 3) < .06):
        return None
    fold = math.sin(x * 1.3) * .5 + .5
    t = .25 + .4 * fold - y * .01 + (noise(x, y, 6) - .5) * .1
    if y < 2.5 and noise(x * 2, y * 2, 8) < .7 - y * .25:
        return ramp(RIME, .2 + .4 * noise(x, y))
    if y > hem - 1:
        return ramp(CLOTH, .05)
    return ramp(CLOTH, t)


def tabard(q):
    """A torn tabard under the belt: the faded crest of a king, a crown in old silver."""
    y, x = q.y - q.box[1], q.x
    hem = q.box[4] - 1 - 2 * noise(x * 2, 4)
    if y > hem:
        return None
    if 1.5 < y < 5 and abs(x) < 2:
        crest = (y < 2.5 and int(x * 2) % 2 == 0) or (2.5 <= y < 4.5 and abs(x) < 1.6)
        if crest:
            return ramp(STEEL, .62 - y * .04)
    return ramp(CLOTH, .45 - y * .03 + (.08 if abs(x) > 2.8 else 0))


def belt(q):
    if q.face == "front" and abs(q.X) < 1.6:
        return ramp(RUST, .55 + face_t(q))
    if q.face in ("front", "left", "right", "back") and q.j in (0, q.fh - 1):
        return ramp(LEATHER, .1)
    if int(q.X * 2 + q.Z * 2) % 7 == 0:
        return ramp(STEEL, .5)                                        # iron studs
    return ramp(LEATHER, .5 + face_t(q) + noise(q.X, q.Z) * .3)


def buckle(q):
    i, j = q.i, q.j
    if q.face == "front" and (i in (0, q.fw - 1) or j in (0, q.fh - 1)):
        return ramp(RUST, .8)
    return ramp(RUST, .4 + face_t(q))


def chainring(q):
    """Chain round the belt: links along it, open between."""
    along = q.X * 2 if q.face in ("front", "back") else q.Z * 2
    k = int(math.floor(along)) % 4
    if q.face in ("top", "bottom"):
        return None
    if k == 3 or (k in (1, 2) and q.j == 1):
        return None
    return frost(q, ramp(CHAIN, .45 + (.2 if q.j == 0 else 0) + (.1 if k == 0 else 0)), .25)


def chain(q):
    """A strip of links hanging down (y along it): flat links and side-on links by turns, rimed."""
    y = q.y - q.box[1]
    k = int(math.floor(y * 2)) % 6
    mid = abs(q.x - (q.box[0] + q.box[3] / 2))
    if k < 3:                                                         # a flat link: a ring
        if mid > .9 or (mid < .35 and k == 1):
            return None
    elif mid > .35:                                                   # side-on: a bar
        return None
    c = ramp(CHAIN, .5 + (.2 if k in (0, 3) else 0) - (.15 if q.face == "back" else 0))
    return ramp(RIME, .4) if noise(q.x, y, 3) < .12 else c


def stake(q):
    return frost(q, ramp(CHAIN, .35 + face_t(q) + noise(q.X, q.Y, q.Z) * .2), .4)


def skull(q):
    """The dead king's face (front: y down from the top of the head, x across): a pale brow, deep sockets with burning
    blue eyes, a black nose hole, hollow cheeks, a row of square teeth at the bottom; frost in the hair at the back."""
    y, x = q.y - q.box[1], q.x
    ax = abs(x)
    if q.face == "front":
        if 2.5 <= y < 4.5 and .5 <= ax < 3.5:                         # the sockets
            if 3 <= y < 4 and 1 <= ax < 3:                            # the eye: a bright bar with a white core
                c = rgb(BLUE[4]) if 1.5 <= ax < 2.5 else rgb(BLUE[2])
                return mark("glow", q, c)
            GLOW["core"][(q.tx, q.ty)] = rgb(BLUE[0])
            return mark("glow", q, rgb("0e1a30")) if y >= 4 else rgb("06080e")
        if 2 <= y < 2.5 and .5 <= ax < 3.5:
            return ramp(FACE, .95)                                    # the brow's edge over the sockets
        if 4.5 <= y < 5.5 and ax < .75:
            return rgb("0a0c12")                                      # the nose hole
        if y >= 5.5:                                                  # upper teeth: square, with black between
            col = int(math.floor((x + 3.5) * 2))
            if ax < 3.25 and y < 6.75:
                return ramp(FACE, .9 - (y - 5.5) * .15) if col % 3 else rgb("06080e")
            return ramp(FACE, .45)
        t = .72 - abs(y - 2) * .04 - (.12 if 4.5 <= y < 5.5 and 1.5 < ax < 3.5 else 0)   # cheeks hollow under the eyes
        return frost(q, ramp(FACE, t + (noise(q.X, q.Y, 1) - .5) * .08), .05)
    if q.face == "bottom":
        mark("breath", q, ramp(BLUE, .3))
        return rgb("0c1018")                                          # the roof of the open mouth
    if q.face == "back" or (q.face in ("left", "right") and (q.z - q.box[2]) > 3):
        strand = noise(int(q.X * 2 if q.face == "back" else q.Z * 2), 11)
        return ramp(RIME, .2 + .6 * strand - y * .03)                 # long white frozen hair
    if q.face in ("left", "right"):
        if 2.5 <= y < 4.5 and (q.z - q.box[2]) < 1:
            return rgb("06080e")                                      # the socket seen from the side
        return ramp(FACE, .62 - .02 * y)
    return frost(q, ramp(FACE, .6), .5)


def jaw(q):
    y = q.y - q.box[1]
    if q.face == "front":
        if y < 1.25 and abs(q.x) < 3.25:                              # lower teeth
            col = int(math.floor((q.x + 3.5) * 2))
            return ramp(FACE, .85) if (col + 1) % 3 else rgb("06080e")
        return frost(q, ramp(FACE, .6 - y * .08), .1)
    if q.face == "top":
        d = (q.z - q.box[2]) / q.box[5]
        mark("breath", q, ramp(BLUE, .9 - d * .5))
        return rgb("101826")                                          # the throat: glows as the breath comes
    if q.face == "bottom":
        return ramp(FACE, .3)
    return ramp(FACE, .55 - y * .06)


def icicle(q):
    """Hanging ice: tapers to a point (cut from the sides lower down), bright edges, glows at V."""
    u = (q.y - q.box[1]) / q.box[4]
    if q.face not in ("top", "bottom") and u > .55 and (q.i == 0 if u < .8 else q.i != q.fw // 2):
        return None
    c = ramp(ICE, .9 - u * .5 + (.08 if q.i == 0 else 0))
    GLOW["core"][(q.tx, q.ty)] = ramp(BLUE, .5 - u * .3)
    return c


def ice(q):
    """Clear ice: lighter at the top, a bright edge, darker deep inside."""
    u = (q.y - q.box[1]) / max(1, q.box[4])
    edge = q.i in (0, q.fw - 1) or q.j in (0, q.fh - 1)
    t = .7 + face_t(q, .2, -.3) - .25 * (1 - u if q.key.endswith("spike") else u) + (.18 if edge else 0)
    t += (noise(q.X, q.Y, q.Z, 2) - .5) * .12
    c = ramp(ICE, t)
    GLOW["core"][(q.tx, q.ty)] = ramp(BLUE, t * .7)
    return c


def spike(q):
    """An ice spike, its point at the box's far end along -y (y runs from the tip down to the root)."""
    u = (q.y - q.box[1]) / q.box[4]                                   # 0 at the tip
    if q.face not in ("top", "bottom") and u < .3 and q.i in (0, q.fw - 1):
        return None
    c = ramp(ICE, .92 - u * .55 + (.06 if q.i == 0 else 0))
    GLOW["core"][(q.tx, q.ty)] = ramp(BLUE, .75 - u * .5)
    return c


def crown_band(q):
    """The rusted iron circlet: a raised rim, a dull gem at the front, rust eating it."""
    t = .45 + face_t(q) + (noise(q.X, q.Y, q.Z, 5) - .5) * .3
    if q.face != "top" and q.j == 0:
        t += .2
    if q.face == "front" and abs(q.X) < .75:
        return mark("glow", q, rgb(BLUE[2])) if q.j >= 1 else ramp(RUST, .8)
    return frost(q, ramp(RUST, t), .15)


def crown_points(q):
    """The crown's points: tall at the front and corners, shorter between (y down; the box's top half is points)."""
    if q.face in ("top", "bottom"):
        return None
    y = q.y - q.box[1]
    w = q.fw / 2
    pos = (q.i + .5) / w                                              # 0..2 across the face in pixels
    phase = (pos * 2) % 2                                             # two points a face
    height = 3 - abs(phase - 1) * 3.2
    if y < 3 - height:
        return None
    t = .5 + (.25 if abs(phase - 1) < .3 else 0) + (noise(q.X, q.Y, q.Z) - .5) * .25 - y * .05
    return ramp(RUST, t)


def pauldron(q):
    """Layered shoulder plates (lames running down), each with a bright upper edge, heavy rime on top."""
    y = q.y - q.box[1]
    if q.face == "top":
        return ramp(RIME, .3 + .6 * noise(q.X * 2, q.Z * 2, 2))
    lame = int(math.floor(y * 2)) % 3
    t = .55 - y * .05 + (.18 if lame == 0 else -.08 if lame == 2 else 0) + face_t(q)
    return plate(q, t, .25, salt=4) if lame != 0 else frost(q, ramp(STEEL, t), .4)


def mail(q):
    """Mail under the plate: rings in rows, rimed."""
    a, b = int(math.floor(q.X * 2 + q.Z * 2)), int(math.floor(q.Y * 2))
    t = .42 + (.07 if (a + b) % 2 == 0 else -.03) + (.06 if b % 2 else 0) + face_t(q)
    return frost(q, ramp(STEEL, t), .12)


def vambrace(q):
    return plate(q, .5, .3, salt=5)


def gauntlet(q):
    """A plated fist: knuckle plates across the front, fingers in rows below."""
    y = q.y - q.box[1]
    if q.face == "front" and y > 2:
        return ramp(STEEL, .35 + (.2 if int(math.floor(q.x * 2)) % 3 else -.1))
    if q.face == "bottom":
        return ramp(STEEL, .2 + (.15 if int(math.floor(q.x * 2)) % 3 else 0))
    return plate(q, .48 + (.12 if 1.5 < y < 2.5 else 0), .25, cracks=False)


def manacle(q):
    t = .42 + face_t(q) + (noise(q.X, q.Y, q.Z, 6) - .5) * .25
    if q.face not in ("top", "bottom") and q.j in (0, q.fh - 1):
        t += .2
    return frost(q, ramp(RUST if noise(q.X, q.Z, 1) < .35 else CHAIN, t), .2)


def cuisse(q):
    if q.face == "front" and q.j < 6:
        return plate(q, .52, .2, salt=6)
    return mail(q)


def greave(q):
    y = q.y - q.box[1]
    if q.face == "front" and abs(q.x - (q.box[0] + q.box[3] / 2)) < .5:
        return ramp(STEEL, .7 - y * .03)
    return plate(q, .5 - y * .03, .25, salt=7)


def sabaton(q):
    return frost(q, ramp(STEEL, .4 + face_t(q) + (.15 if q.i % 3 == 0 else 0)), .5)


# ---------------------------------------------------------------- the model (pixels, y down, facing -z; feet at 24)
def part(name, parent, pivot, rot, *cubes):
    p = _part(name, parent, list(pivot), list(rot))
    for key, box, mat, mirror in cubes:
        p["cubes"].append(cube(key, *box, mat, mirror))
    return p


ICE_CROWN = [((0, 0, -4), (.3, 0, 0), 9), ((2.6, 0, -3.6), (.25, 0, .2), 7), ((4, 0, -.6), (0, 0, .42), 6),
             ((3.4, 0, 3.2), (-.3, 0, .3), 7), ((0, 0, 4), (-.35, 0, 0), 8), ((-3.4, 0, 3.2), (-.3, 0, -.3), 7),
             ((-4, 0, -.6), (0, 0, -.42), 6), ((-2.6, 0, -3.6), (.25, 0, -.2), 7)]
BACK_SPIKES = [((-4, -11, 3), (-.55, 0, -.35), 9), ((4, -11, 3), (-.55, 0, .35), 9), ((0, -9, 3.5), (-.75, 0, 0), 8),
               ((-2.5, -5, 3.5), (-.9, 0, -.2), 6), ((2.5, -5, 3.5), (-.9, 0, .2), 6)]
BEARD = [(-3, 4), (-1.75, 5.5), (-.5, 7), (.75, 5.5), (2, 4)]


def model():
    P = [
        part("hips", None, (0, 11, 0), (0, 0, 0), ("belt", (-5.5, -1, -3.5, 11, 3, 7), belt, False),
             ("buckle", (-1.5, -.5, -4, 3, 2, .5), buckle, False)),
        part("waist_chain", "hips", (0, 0, 0), (0, 0, 0), ("waistchain", (-6, 0, -4, 12, 1, 8), chainring, False)),
        part("tabard", "hips", (0, 2, -3.75), (0, 0, 0), ("tabard", (-3.5, 0, 0, 7, 9, 0), tabard, False)),
        part("torso", "hips", (0, -1, 0), (0, 0, 0), ("chest", (-6, -12, -3.5, 12, 12, 7), chest, False),
             ("core", (-2.5, -5.5, -4.25, 5, 4.5, 1), core, False),
             ("mantle", (-7, -13, -4, 14, 3, 8), fur, False)),
        part("cape", "torso", (0, -11, 3.75), (.06, 0, 0), ("cape", (-6.5, 0, 0, 13, 20, 0), cape, False)),
        part("head", "torso", (0, -12.5, -1), (0, 0, 0), ("skull", (-4, -7, -4, 8, 7, 8), skull, False),
             ("crownband", (-4.5, -8, -4.5, 9, 1.5, 9), crown_band, False)),
        part("crown_points", "head", (0, -8, 0), (0, 0, 0), ("crownpts", (-4.5, -3, -4.5, 9, 3, 9), crown_points, False)),
        part("jaw", "head", (0, -2, -.5), (.05, 0, 0), ("jaw", (-3.5, 0, -3.5, 7, 2.5, 7), jaw, False)),
        part("beard", "jaw", (0, 2.5, -3), (.05, 0, 0),
             *[(f"icicle{i}", (x, 0, -.5, 1, h, 1), icicle, False) for i, (x, h) in enumerate(BEARD)],
             ("icicle5", (-2.5, 0, .5, 1, 3, 1), icicle, False), ("icicle6", (1.5, 0, .5, 1, 3, 1), icicle, False)),
        part("ice_crown", "head", (0, -8, 0), (0, 0, 0)),
        part("back_spikes", "torso", (0, 0, 0), (0, 0, 0)),
    ]
    for i, (pivot, rot, h) in enumerate(ICE_CROWN):
        P.append(part(f"crown_spike_{i}", "ice_crown", pivot, rot, (f"crown{h}spike", (-.75, -h, -.75, 1.5, h, 1.5), spike, False)))
    for i, (pivot, rot, h) in enumerate(BACK_SPIKES):
        P.append(part(f"back_spike_{i}", "back_spikes", pivot, rot, (f"back{h}spike", (-1, -h, -1, 2, h, 2), spike, False)))
    for s, n in ((1, "left"), (-1, "right")):
        m = s < 0

        def box(x, y, z, w, h, d, s=s):
            return (x if s > 0 else -x - w, y, z, w, h, d)

        P += [
            part(n + "_tether", "hips", (s * 5, 1, 2), (.62, 0, s * -.32), ("tether", (-1, 0, 0, 2, 15, 0), chain, m),
                 ("tetherstake", (-1.25, 13.5, -1.25, 2.5, 2.5, 2.5), stake, m)),
            part(n + "_thigh", "hips", (s * 2.75, 2, 0), (0, 0, 0), ("thigh", (-2.5, 0, -2.5, 5, 6.5, 5), cuisse, m)),
            part(n + "_shin", n + "_thigh", (0, 6.5, 0), (0, 0, 0), ("greave", (-2.75, 0, -2.75, 5.5, 4.5, 5.5), greave, m),
                 ("sabaton", (-2.5, 3, -4.5, 5, 1.5, 2), sabaton, m)),
            part(n + "_arm", "torso", (s * 7.5, -10, 0), (0, 0, s * -.1), ("upperarm", box(-2.5, -1.5, -2.5, 5, 8, 5), mail, m),
                 ("pauldron", box(-2.5, -3.5, -3.5, 6.5, 4.5, 7), pauldron, m)),
            part(n + "_frost_pauldron", n + "_arm", (s * 1, -3.5, 0), (0, 0, 0), ("frostcrust", box(-3, -1.5, -3.75, 7, 1.5, 7.5), ice, m)),
            part(n + "_pspike_a", n + "_frost_pauldron", (s * 2.5, -1, -1.5), (-.2, 0, s * .5), ("pspike7spike", (-.75, -7, -.75, 1.5, 7, 1.5), spike, m)),
            part(n + "_pspike_b", n + "_frost_pauldron", (s * .5, -1, 1), (.35, 0, s * .2), ("pspike5spike", (-.75, -5, -.75, 1.5, 5, 1.5), spike, m)),
            part(n + "_pspike_c", n + "_frost_pauldron", (s * 3.5, -1, 2), (.4, 0, s * .85), ("pspike4spike", (-.5, -4, -.5, 1, 4, 1), spike, m)),
            part(n + "_forearm", n + "_arm", (0, 6.5, 0), (-.1, 0, 0), ("vambrace", (-2.5, 0, -2.5, 5, 4.5, 5), vambrace, m),
                 ("gauntlet", (-3, 4, -3, 6, 4.5, 6), gauntlet, m), ("manacle", (-3.25, 2.5, -3.25, 6.5, 1.5, 6.5), manacle, m)),
            part(n + "_chain", n + "_forearm", (s * 3.25, 3.25, 0), (.08, 0, s * -.5), ("armchain", (-1, 0, 0, 2, 16, 0), chain, m),
                 ("armstake", (-1.25, 14.5, -1.25, 2.5, 2.5, 2.5), stake, m)),
            part(n + "_stub", n + "_forearm", (s * 3.25, 3.25, 0), (0, 0, s * -.15), ("stub", (-1, 0, 0, 2, 6, 0), chain, m),
                 ("stublink", (-.75, 5.5, -.75, 1.5, 1.5, 1.5), stake, m)),
            part(n + "_antler", "head", (s * 3.5, -7.5, -.5), (-.15, 0, s * .55), ("antler", (-.75, -10, -.75, 1.5, 10, 1.5), ice, m)),
            part(n + "_tine_a", n + "_antler", (0, -4, 0), (-.7, 0, s * -.75), ("tinea", (-.5, -5, -.5, 1, 5, 1), spike, m)),
            part(n + "_tine_b", n + "_antler", (0, -7, 0), (.5, 0, s * -.7), ("tineb", (-.5, -4, -.5, 1, 4, 1), spike, m)),
            part(n + "_tine_c", n + "_antler", (0, -10, 0), (-.25, 0, s * -.45), ("tinec", (-.5, -3.5, -.5, 1, 3.5, 1), spike, m)),
        ]
    return P


def for_paint(parts):
    return [p for p in parts if not p["name"].startswith("right_")]


def layer(skin, kind):
    im = Image.new("RGBA", skin.size, (0, 0, 0, 0))
    px = im.load()
    for (x, y), c in GLOW[kind].items():
        if skin.getpixel((x, y))[3]:
            px[x, y] = (*c[:3], 255)
    return im


def egg():
    jar = zipfile.ZipFile(sorted(glob.glob(str(ROOT / "build/moddev/artifacts/minecraft-patched-*-merged.jar")))[-1])
    van = Image.open(io.BytesIO(jar.read("assets/minecraft/textures/item/stray_spawn_egg.png"))).convert("RGBA")
    out = van.copy()
    for y in range(van.height):
        for x in range(van.width):
            r, g, b, a = van.getpixel((x, y))
            if a:
                t = (r + g + b) / 765
                out.putpixel((x, y), (*(ramp(BLUE, t * 1.4) if b > r + 20 and t > .45 else ramp(STEEL, t * 1.25)), a))
    return out


# ---------------------------------------------------------------- data
def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def data():
    n = "hoarwight_spawn_egg"
    write(A / f"models/item/{n}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"mechanical:item/{n}"}})
    write(A / f"items/{n}.json", {"model": {"type": "minecraft:model", "model": f"mechanical:item/{n}"}})
    boss = D / "mechanical/tags/entity_type/hp_boss.json"
    text = boss.read_text(encoding="utf-8")                           # one entry a line, hand-written: kept that way
    if "hoarwight" not in text:
        boss.write_text(text.replace('    "minecraft:ender_dragon"', '    {"id": "mechanical:hoarwight", "required": false},\n    "minecraft:ender_dragon"'),
                        encoding="utf-8")
    path = A / "lang/en_us.json"
    text = path.read_text(encoding="utf-8")
    lang = json.loads(text)
    new = {"entity.mechanical.hoarwight": "The Hoarwight", "item.mechanical.hoarwight_spawn_egg": "Hoarwight Spawn Egg",
           "entity.mechanical.frost_draugr": "Frost Draugr",
           "message.mechanical.hoarwight.wakes": "The Hoarwight tears at its chains: the ice answers",
           "message.mechanical.hoarwight.whiteout": "Whiteout! Stand together, or by a glowing rune",
           "message.mechanical.hoarwight.whiteout_solo": "Whiteout! Get to the glowing rune",
           "message.mechanical.hoarwight.spawned": "The Hoarwight, level %s"}
    add = {k: v for k, v in new.items() if lang.get(k) != v}
    if add:                                                           # appended as text: the file's own escapes stay as they are
        body = text.rstrip().removesuffix("}").rstrip()
        path.write_text(body + "".join(f",\n  {json.dumps(k)}: {json.dumps(v)}" for k, v in add.items()) + "\n}\n", encoding="utf-8")


# which parts each level shows (kept in step with HoarwightClient.Model.show)
CHAINED = ("waist_chain", "left_tether", "right_tether", "left_chain", "right_chain")
AWAKE = ("left_stub", "right_stub", "left_antler", "right_antler", "left_frost_pauldron", "right_frost_pauldron")
TRUE = ("ice_crown", "back_spikes")


def shown(parts, level):
    hide = set()
    if level >= 4:
        hide.update(CHAINED)
    else:
        hide.update(AWAKE)
    if level < 5:
        hide.update(TRUE)
    else:
        hide.add("crown_points")
    by = {p["name"]: p for p in parts}

    def hidden(p):
        while p:
            if p["name"] in hide:
                return True
            p = by.get(p["parent"])
        return False
    return [p for p in parts if not hidden(p)]


if __name__ == "__main__":
    parts = model()
    uv = pack(for_paint(parts), *SIZE)
    skin = paint(for_paint(parts), uv, SIZE, K)
    tex = A / "textures/entity/ritual"
    tex.mkdir(parents=True, exist_ok=True)
    skin.save(tex / "hoarwight.png")
    glows = {k: layer(skin, k) for k in GLOW}
    for k, im in glows.items():
        im.save(tex / f"hoarwight_{k}.png")
    egg().save(A / "textures/item/hoarwight_spawn_egg.png")
    write_java(ROOT / "src/main/java/com/mechanical/client/ritual/boss/HoarwightGeometry.java", "com.mechanical.client.ritual.boss",
               "HoarwightGeometry", "scripts/gen_hoarwight.py", [java_method("createBodyLayer", parts, uv, SIZE)])
    data()
    if "--preview" in sys.argv:
        from model_preview import preview
        out = sys.argv[sys.argv.index("--preview") + 1]
        for lv in (1, 4, 5):
            shown_skin = skin.copy()
            shown_skin.alpha_composite(glows["glow"])
            glow = glows["glow"].copy()
            if lv == 5:
                shown_skin.alpha_composite(glows["core"])
                glow.alpha_composite(glows["core"])
            preview(shown(parts, lv), uv, SIZE, shown_skin, glow, out.replace(".png", f"_{lv}.png"), k=K, cell=(420, 520),
                    title=f"Hoarwight {'I II III IV V'.split()[lv - 1]}")
    print("hoarwight ok")
