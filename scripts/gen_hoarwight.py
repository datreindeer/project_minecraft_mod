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

STEEL = ["0c1018", "141a26", "1c2434", "263044", "303c54", "3e4c66", "52627c", "6c7e96", "90a2b8"]
RIME = ["8ea4b8", "aabed0", "c6d6e4", "e0eaf2", "f4f8fb"]
RUST = ["24140e", "3e2216", "5c301c", "7a4022", "96522a", "b06a34", "c88648"]
FACE = ["161c26", "2a3442", "44505e", "5e6a78", "7c8894", "9aa4ae", "b8c0c8", "d2d8de"]
CLOTH = ["0a0e18", "121a2a", "1a263c", "24344e", "324664", "48607e"]
FUR = ["3a4452", "4e5a6a", "687686", "8492a2", "a6b4c2", "c8d4de"]
LEATHER = ["1a1412", "2a201c", "3a2c26", "4c3a30"]
ICE = ["1e4a78", "2c64a0", "407ec0", "5e9ad6", "84b8e8", "acd4f4", "d2ecfc", "f0faff"]
BLUE = ["1a5cc8", "2e86ff", "5cb0ff", "9ad4ff", "d8f2ff", "ffffff"]
CHAIN = ["14161a", "262a30", "3c424a", "5a626c", "7e8892", "a8b2bc"]
IRON = ["0e1014", "181b21", "23272f", "30353e", "40464f", "565d67"]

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
    up = q.face == "top" or (q.face != "bottom" and q.j == 0 and noise(q.X, q.Z, 7) < .6)
    if up and noise(q.X * 2, q.Y * 2, q.Z * 2) < amount * (1.4 if q.face == "top" else .9):
        return ramp(RIME, .3 + .7 * noise(q.X, q.Z, 3))
    return c


def crack(q, salt, every=5):
    """Thin jagged cracks in plate: lit from within at V (the core layer)."""
    u = q.Y * 1.3 + math.sin(q.X * .9 + salt) * 1.6 + q.Z * .3
    return abs((u % every) - every / 2) < .26 and noise(q.X, q.Y, q.Z, salt) < .72


def plate(q, base=.5, rime=.3, cracks=True, salt=0):
    """Frost-rimed steel: darker in the seams, a bright rim on edges, rivets, rime."""
    t = base + face_t(q) + (noise(q.X, q.Y, q.Z, salt) - .5) * .05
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
        c = plate(q, .42 - y * .022, .35 - y * .03, salt=1)
        return c
    if q.face == "back":
        return plate(q, .26, .15, salt=2)
    return plate(q, .34 - y * .015, .28, salt=3)


def core(q):
    """The heart of ice set in the breastplate: rimmed with iron, a crystal inside; it is what glows before the breath."""
    if q.face == "front" and 1 <= q.i < q.fw - 1 and 1 <= q.j < q.fh - 1:
        u, v = (q.i - q.fw / 2 + .5) / (q.fw / 2), (q.j - q.fh / 2 + .5) / (q.fh / 2)
        d = abs(u) + abs(v)
        c = ramp(ICE, .4 - d * .35)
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


def frayed(q, x, y, period, depth):
    """A tattered hem: strips of cloth of uneven length with gaps between them; None where nothing hangs."""
    strip = math.floor(x / period)
    hem = q.box[4] - .5 - depth * noise(strip, 31)
    if y > hem:
        return True
    return y > q.box[4] - depth - 1.5 and (x % period) < .5


def cape(q):
    """Torn navy cape: folds running down, frost along the top, frayed strips and holes at the bottom."""
    y, x = q.y - q.box[1], q.x - q.box[0]
    if frayed(q, x, y, 2, 6) or (y > 9 and noise(x, y * .7, 3) < .04):
        return None
    fold = math.sin(x * 1.3) * .5 + .5
    t = .2 + .35 * fold - y * .012 + (noise(x, y, 6) - .5) * .08
    if y < 2 and noise(x * 2, y * 2, 8) < .6 - y * .25:
        return ramp(RIME, .1 + .3 * noise(x, y))
    if noise(x, y, 40) < .05:
        return ramp(CLOTH, .02)
    return ramp(CLOTH, t)


def tabard(q):
    """A torn tabard under the belt: the faded crest of a king, frayed into strips below."""
    y, x = q.y - q.box[1], q.x
    if frayed(q, x - q.box[0], y, 1.5, 4):
        return None
    if 1.5 < y < 5 and abs(x) < 2:
        crest = (y < 2.5 and int(x * 2) % 2 == 0) or (2.5 <= y < 4.5 and abs(x) < 1.6)
        if crest:
            return ramp(STEEL, .5 - y * .04)
    return ramp(CLOTH, .38 - y * .025 + (.06 if abs(x) > 2.8 else 0))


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
    return frost(q, ramp(IRON, .45 + face_t(q) + noise(q.X, q.Y, q.Z) * .2), .4)


def post(q):
    """An iron stake driven into the floor: rust down its sides, a ring at the top, rime on the head."""
    y = q.y - q.box[1]
    if q.face == "top":
        return ramp(RIME, .5)
    c = ramp(RUST if noise(q.X * 2, q.Y * 2, 5) < .3 else IRON, .5 + face_t(q) - y * .04 + (.15 if q.i == 0 else 0))
    return frost(q, c, .3)


def plate_floor(q):
    """The stake's iron collar on the floor, cracked into it."""
    return ramp(IRON, .3 + face_t(q, .1, 0) + noise(q.X * 2, q.Z * 2, 6) * .25)


def face_crack(x, y):
    """Frost cracks over the dead face: one down from the brow on the left, a shorter one on the right."""
    a = abs(x - (-3.4 + .45 * (y - 1.5) + .3 * math.sin(y * 4.1))) < .26 and 1.5 <= y < 6
    b = abs(x - (2.6 - .35 * (y - 4.6) + .25 * math.sin(y * 5.3))) < .26 and 4.6 <= y < 6.6
    return a or b


def skull(q):
    """The dead king's skull-face (front: y down from the top of the head, x across). A scowling brow over deep black
    sockets with small burning blue pupils, a dark triangular nasal cavity, gaunt blue-grey hollows under the cheekbones,
    frost cracks; the long teeth are their own boxes below. Frozen white hair at the back."""
    y, x = q.y - q.box[1], q.x
    ax = abs(x)
    if q.face == "front":
        top = 2.25 + (.5 if ax < 1.75 else 0)                          # the brow comes down at the middle: a scowl
        if top <= y < 5 and .5 <= ax < 4 and not (ax >= 3.5 and y >= 4.5):
            if 3.5 <= y < 4.5 and 2.25 <= ax < 2.75:                   # the pupil: a small burning point
                return mark("glow", q, rgb(BLUE[5]) if y < 4 else rgb(BLUE[3]))
            if 3.5 <= y < 4.5 and 1.75 <= ax < 3.25 or 3 <= y < 3.5 and 2.25 <= ax < 2.75:
                return mark("glow", q, rgb(BLUE[0]))                   # its light on the bone round it
            return rgb("040508")
        if top - .5 <= y < top and .5 <= ax < 4:
            return ramp(FACE, .82)                                     # the brow's edge
        if 4.75 <= y < 6.5 and ax < (y - 4.75) * .5 + .25:
            return rgb("040508")                                       # the nasal cavity, a dark triangle
        if face_crack(x, y):
            GLOW["core"][(q.tx, q.ty)] = rgb(BLUE[1])
            return ramp(FACE, .1)
        if 5 <= y < 7 and 2.5 <= ax < 4.5:
            return ramp(FACE, .25 - (y - 5) * .03)                     # gaunt hollows under the cheekbones
        if 4.75 <= y < 5.25 and 1.5 <= ax < 4.25:
            return ramp(FACE, .72)                                     # the cheekbone's ridge
        if y >= 6.5:
            return ramp(FACE, .3)                                      # the gum over the teeth
        t = .6 - abs(y - 2) * .03 + (noise(q.X, q.Y, 1) - .5) * .06
        return frost(q, ramp(FACE, t), .04)
    if q.face == "bottom":
        mark("breath", q, ramp(BLUE, .3))
        return rgb("080b12")                                           # the roof of the open mouth
    z = q.z - q.box[2]
    if q.face == "back" or (q.face in ("left", "right") and z > 3.5):
        strand = noise(int(q.X * 2 if q.face == "back" else q.Z * 2), 11)
        return ramp(RIME, .1 + .55 * strand - y * .04)                 # long frozen hair
    if q.face in ("left", "right"):
        if 2.5 <= y < 5 and z < 1:
            return rgb("040508")                                       # the socket seen from the side
        if 3 <= y < 6.5 and z < 3:
            return ramp(FACE, .28)                                     # the sunken temple
        return ramp(FACE, .5 - .02 * y)
    return frost(q, ramp(FACE, .5), .5)


def teeth(q):
    """Long uneven teeth on a strip (upper: hanging from the gum; lower: standing up from the jaw), ice at the tips.
    One tooth a pixel with a half-pixel gap; the canines longest."""
    lower = q.key == "lowteeth"
    x = q.x - q.box[0]
    n = math.floor(x / 1.5)
    if x - n * 1.5 >= 1:
        return None
    long = 1 if n in (1, 3) else 0
    length = min(q.box[4], .75 + .5 * noise(n, 21) + long * (.75 if not lower else .5))
    d = (q.box[1] + q.box[4] - q.y) if lower else (q.y - q.box[1])     # from the root
    if d > length:
        return None
    if d > length - .5 and (x - n * 1.5) >= .5:
        return None                                                    # a point, not a square
    u = d / length
    return ramp(ICE, .7 + .2 * u) if u > .7 else ramp(FACE, .8 - .25 * (1 - u))


def mouth(q):
    """Inside the open mouth: black, lit blue down the throat when the breath comes."""
    d = (q.z - q.box[2]) / q.box[5]
    mark("breath", q, ramp(BLUE, .8 - d * .5))
    return rgb("05070c")


def jaw(q):
    """The long lower jaw: a gaunt chin, dark under the teeth, the throat inside lit when the breath comes."""
    y = q.y - q.box[1]
    if q.face == "front":
        if y < .5:
            return ramp(FACE, .15)
        if face_crack(q.x * .8 + .5, y + 4.6):
            return ramp(FACE, .12)
        return frost(q, ramp(FACE, .55 - y * .07 + (noise(q.X, q.Y, 2) - .5) * .06), .06)
    if q.face == "top":
        d = (q.z - q.box[2]) / q.box[5]
        mark("breath", q, ramp(BLUE, .9 - d * .5))
        return rgb("0a0e18")                                           # the throat: glows as the breath comes
    if q.face == "bottom":
        return ramp(FACE, .18)
    return ramp(FACE, .38 - y * .05)


def icicle(q):
    """Hanging ice: tapers to a point (cut from the sides lower down), bright edges, glows at V."""
    u = (q.y - q.box[1]) / q.box[4]
    if q.face not in ("top", "bottom") and u > .6 and q.i == q.fw - 1:
        return None
    c = ramp(ICE, .75 - u * .45 + (.12 if q.i == 0 else 0))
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
    """The rusted iron circlet: black iron eaten by rust, a raised rim, a dull blue stone at the front."""
    t = .45 + face_t(q) + (noise(q.X, q.Y, q.Z, 5) - .5) * .2
    if q.face != "top" and q.j in (0, q.fh - 1):
        t += .25
    if q.face == "front" and abs(q.X) < .75 and 1 <= q.j < q.fh - 1:
        return mark("glow", q, rgb(BLUE[1]))
    rust = noise(q.X * 1.3, q.Y * 2, q.Z * 1.3, 8) < .35
    return frost(q, ramp(RUST, t - .1) if rust else ramp(IRON, t), .12)


def crown_point(q):
    """A tall jagged iron point (y from the tip down): tapered, nicked, rust at the root, frost on the tip."""
    d = q.y - q.box[1]
    u = d / q.box[4]
    half = q.fw / 2
    reach = half * (.15 + .85 * u ** .7)                               # a sharp point, wider towards the root
    if q.face not in ("top", "bottom") and abs(q.i + .5 - half) > reach:
        return None
    if q.face == "top":
        return ramp(IRON, .3)
    if d < .5 and q.face != "back" and noise(q.X, q.Z, 17) < .6:
        return ramp(RIME, .35)
    rust = u > .6 and noise(q.X * 2, q.Y * 2, q.Z * 2, 9) < .5
    return ramp(RUST, .3 + .2 * (1 - u)) if rust else ramp(IRON, .45 + face_t(q) + (.15 if q.i == 0 else 0))


def pauldron(q):
    """Layered shoulder plates (lames running down), each with a bright upper edge, rime on top."""
    y = q.y - q.box[1]
    if q.face == "top":
        return ramp(RIME, .15 + .5 * noise(q.X * 2, q.Z * 2, 2)) if noise(q.X, q.Z, 13) < .75 else ramp(STEEL, .5)
    lame = int(math.floor(y * 2)) % 3
    t = .45 - y * .05 + (.18 if lame == 0 else -.1 if lame == 2 else 0) + face_t(q)
    return plate(q, t, .25, salt=4) if lame != 0 else frost(q, ramp(STEEL, t), .4)


def mail(q):
    """Dark mail under the plate: fine rows, no checker."""
    b = int(math.floor(q.Y * 2))
    t = .3 + (.06 if b % 2 else 0) + face_t(q) + (noise(q.X, q.Y, q.Z, 12) - .5) * .04
    return frost(q, ramp(STEEL, t), .08)


def vambrace(q):
    return plate(q, .4, .25, salt=5)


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
        return plate(q, .42, .18, salt=6)
    return mail(q)


def greave(q):
    y = q.y - q.box[1]
    if q.face == "front" and abs(q.x - (q.box[0] + q.box[3] / 2)) < .5:
        return ramp(STEEL, .7 - y * .03)
    return plate(q, .42 - y * .03, .22, salt=7)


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
BEARD = [(-3.5, 2.5), (-2, 4.5), (-.5, 3.5), (1, 5), (2.5, 3)]
CROWN = [((0, -4.75), (.18, 0, 0), 6), ((3.75, -4.25), (.2, 0, -.25), 4.5), ((-3.75, -4.25), (.2, 0, .25), 4.5),
         ((4.75, .5), (0, 0, -.3), 3.5), ((-4.75, -.5), (0, 0, .3), 4), ((3, 4.75), (-.2, 0, -.2), 3),
         ((-3, 4.75), (-.2, 0, .2), 3.5)]


def model():
    P = [
        part("hips", None, (0, 11, 0), (0, 0, 0), ("belt", (-5.5, -1, -3.5, 11, 3, 7), belt, False),
             ("buckle", (-1.5, -.5, -4, 3, 2, .5), buckle, False)),
        part("waist_chain", "hips", (0, 0, 0), (0, 0, 0), ("waistchain", (-6, 0, -4, 12, 1, 8), chainring, False)),
        part("tabard", "hips", (0, 2, -3.75), (0, 0, 0), ("tabard", (-3.5, 0, 0, 7, 9, 0), tabard, False)),
        part("torso", "hips", (0, -1, 0), (0, 0, 0), ("chest", (-6, -12, -3.5, 12, 12, 7), chest, False),
             ("core", (-1.5, -5, -4, 3, 3.5, .5), core, False),
             ("mantle", (-7, -13, -4, 14, 3, 8), fur, False)),
        part("cape", "torso", (0, -11, 3.75), (.06, 0, 0), ("cape", (-6.5, 0, 0, 13, 20, 0), cape, False)),
        part("head", "torso", (0, -10.5, -1.5), (.1, 0, 0), ("skull", (-4.5, -7, -4.5, 9, 7, 9), skull, False),
             ("crownband", (-5, -7.5, -5, 10, 2, 10), crown_band, False),
             ("mouth", (-3.5, 0, -4.25, 7, 1.5, 7), mouth, False),
             ("upteeth", (-3.75, 0, -4.6, 7.5, 2, 0), teeth, False)),
        part("crown_points", "head", (0, -7.5, 0), (0, 0, 0)),
        part("jaw", "head", (0, 1.25, -.5), (.22, 0, 0), ("jaw", (-4, 0, -4, 8, 3, 7.5), jaw, False),
             ("lowteeth", (-3, -1.5, -4.15, 7, 1.5, 0), teeth, False)),
        part("beard", "jaw", (0, 3, -3.5), (.08, 0, 0),
             *[(f"icicle{i}", (x, 0, -.5, 1, h, .5), icicle, False) for i, (x, h) in enumerate(BEARD)]),
        part("ice_crown", "head", (0, -7.5, 0), (0, 0, 0)),
        part("back_spikes", "torso", (0, 0, 0), (0, 0, 0)),
    ]
    for i, ((x, z), rot, h) in enumerate(CROWN):
        P.append(part(f"crown_point_{i}", "crown_points", (x, 0, z), rot, (f"crownpt{h}", (-.75, -h, -.5, 1.5, h, 1), crown_point, False)))
    for i, (pivot, rot, h) in enumerate(ICE_CROWN):
        P.append(part(f"crown_spike_{i}", "ice_crown", pivot, rot, (f"crown{h}spike", (-.75, -h, -.75, 1.5, h, 1.5), spike, False)))
    for i, (pivot, rot, h) in enumerate(BACK_SPIKES):
        P.append(part(f"back_spike_{i}", "back_spikes", pivot, rot, (f"back{h}spike", (-1, -h, -1, 2, h, 2), spike, False)))
    for s, n in ((1, "left"), (-1, "right")):
        m = s < 0

        def box(x, y, z, w, h, d, s=s):
            return (x if s > 0 else -x - w, y, z, w, h, d)

        P += [
            part(n + "_tether", "hips", (s * 5, 1, 2), (.62, 0, s * -.32), ("tether", (-1, 0, 0, 2, 12.5, 0), chain, m)),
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
            part(n + "_chain", n + "_forearm", (s * 3.25, 3.25, 0), (.08, 0, s * -.5), ("armchain", (-1, 0, 0, 2, 13.5, 0), chain, m)),
            part(n + "_stub", n + "_forearm", (s * 3.25, 3.25, 0), (0, 0, s * -.15), ("stub", (-1, 0, 0, 2, 6, 0), chain, m),
                 ("stublink", (-.75, 5.5, -.75, 1.5, 1.5, 1.5), stake, m)),
            part(n + "_antler", "head", (s * 4, -7.5, -.5), (-.15, 0, s * .55), ("antler", (-.75, -10, -.75, 1.5, 10, 1.5), ice, m)),
            part(n + "_tine_a", n + "_antler", (0, -4, 0), (-.7, 0, s * -.75), ("tinea", (-.5, -5, -.5, 1, 5, 1), spike, m)),
            part(n + "_tine_b", n + "_antler", (0, -7, 0), (.5, 0, s * -.7), ("tineb", (-.5, -4, -.5, 1, 4, 1), spike, m)),
            part(n + "_tine_c", n + "_antler", (0, -10, 0), (-.25, 0, s * -.45), ("tinec", (-.5, -3.5, -.5, 1, 3.5, 1), spike, m)),
        ]
    stakes(P)
    return P


def stakes(P):
    """An iron stake on the floor (y 24) under the end of each chain, its ring where the chain ends."""
    from critter_paint import world, mv
    for n in ("left_chain", "right_chain", "left_tether", "right_tether"):
        R, t = world(P, n)
        L = next(p for p in P if p["name"] == n)["cubes"][0]["box"][4]
        x, y, z = (a + b for a, b in zip(mv(R, (0, L, 0)), t))
        h = max(2.0, round((24 - y) * 2) / 2)
        kind = "arm" if n.endswith("chain") else "tether"
        P.append(part(n + "_stake", None, (round(x * 2) / 2, 24, round(z * 2) / 2), (0, 0, 0),
                      (f"{kind}post", (-.75, -h, -.75, 1.5, h, 1.5), post, n.startswith("right")),
                      (f"{kind}ring", (-1, -h - 1, -.25, 2, 1.5, .5), stake, n.startswith("right")),
                      ("stakeplate", (-1.75, -.5, -1.75, 3.5, .5, 3.5), plate_floor, n.startswith("right"))))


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
CHAINED = ("waist_chain", "left_tether", "right_tether", "left_chain", "right_chain",
           "left_chain_stake", "right_chain_stake", "left_tether_stake", "right_tether_stake")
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
