"""The Hoarwight (ritual.boss.Hoarwight; docs/ritual-circles-plan.md, Boss details > Cold): model geometry (Java), skin,
three glow layers, spawn egg, lang and the hp_boss tag.

Look (the approved mockup): a frozen dead king. Frost-rimed plate over a dark fur mantle and a torn navy cape, a rusted
iron crown, a pale dead face with deep sockets and glowing blue eyes, a jaw of square teeth with a beard of icicles,
manacles at the wrists. Levels I-III: chains from the manacles and the belt to stakes in the floor. IV (awakened): the
chains broken to swinging stubs, antlers of ice, spiked ice on the pauldrons. V (true form): a crown of ice spikes,
spikes out of the back, lit blue from within through cracks in the armour.

Glow layers: _glow (the eyes, always), _breath (the ice heart in the chest and the throat: drawn as Frost Breath winds
up), _core (V: cracks, ice, the eyes' halo). Which parts each level shows: client.ritual.boss.HoarwightClient.

Texture: 256 x 256 declared, painted at k = 2 (512 x 512 PNG): half-pixel boxes, finer detail on a big model.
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
SIZE, K = (256, 256), 2

STEEL = ["10151e", "1a2230", "263042", "354156", "47546c", "5d6b84", "77859c", "93a0b4", "b3bfcd", "d6dee8"]
RIME = ["8ea4b8", "aabed0", "c6d6e4", "e0eaf2", "f4f8fb"]
RUST = ["24140e", "3e2216", "5c301c", "7a4022", "96522a", "b06a34", "c88648", "dca066"]
FACE = ["161c26", "2a3442", "44505e", "66727e", "8a96a2", "aab4be", "c6ced6", "e2e8ec"]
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
# The look is painted, not noisy: light from above down every face, a bright worn upper edge and a dark lower one on every
# plate, rime lying on what faces up and dripping over upper edges in columns that line up from box to box.
def grad(q, top=.1, bottom=-.12):
    """Light from above down a side face; tops and bottoms as face_t."""
    if q.face in ("top", "bottom"):
        return face_t(q)
    return top + (bottom - top) * (q.j + .5) / q.fh


def edges(q, hi=.1, lo=-.07):
    """A worn bright upper edge, a shadowed lower one, lighter side edges."""
    if q.face == "bottom":
        return 0
    if q.face == "top":
        return hi * .5 if q.i in (0, q.fw - 1) or q.j in (0, q.fh - 1) else 0
    if q.j == 0:
        return hi
    if q.j == q.fh - 1:
        return lo
    return hi * .35 if q.i in (0, q.fw - 1) else 0


def frost(q, c, amount):
    """Rime: over most of what faces up, and dripping down from upper edges (one drip length a column of texels)."""
    if amount <= 0 or q.face == "bottom":
        return c
    if q.face == "top":
        if noise(q.X * .25, q.Z * .25, 2) < .3 + amount:
            GLOW["core"].setdefault((q.tx, q.ty), ramp(ICE, .12))
            return ramp(RIME, .45 + .35 * noise(q.X * .25, q.Z * .25, 3))
        return c
    col = noise(round(q.X * 2), round(q.Z * 2), 7)
    drip = int(amount * 6 * col * col * col)
    if q.j < drip:
        GLOW["core"].setdefault((q.tx, q.ty), ramp(ICE, .2))
        return ramp(RIME, .15 + .6 * (1 - q.j / max(1, drip)))
    return c


def crack(q, salt, every=5):
    """Thin jagged cracks in plate: lit from within at V (the core layer)."""
    u = q.Y * 1.3 + math.sin(q.X * .9 + salt) * 1.6 + q.Z * .3
    return abs((u % every) - every / 2) < .26 and noise(q.X, q.Y, q.Z, salt) < .72


def plate(q, base=.5, rime=.3, cracks=True, salt=0):
    """Frost-rimed steel: lit from above, worn bright edges, cracks that light at V, rime."""
    t = base + .06 + grad(q) + edges(q) + (noise(q.X, q.Y, q.Z, salt) - .5) * .03
    if cracks and q.face not in ("top", "bottom") and crack(q, salt):
        GLOW["core"][(q.tx, q.ty)] = ramp(BLUE, .55 + .3 * noise(q.X, q.Y, 9))
        return ramp(STEEL, .1)
    if q.face not in ("top", "bottom") and q.j == 0:
        GLOW["core"].setdefault((q.tx, q.ty), ramp(ICE, .15))         # the worn upper edges catch the light within
    return frost(q, ramp(STEEL, t), rime)


def chest(q):
    """The breastplate: a ridge down the middle, a curved seam under the chest, rivets; the back plain."""
    x, y = abs(q.X), q.y - q.box[1]                                   # y down from the collar
    if q.face == "front":
        if x < .5:
            return frost(q, ramp(STEEL, .78 - y * .03), .3)           # the ridge
        if abs(y - (5.2 - x * .25)) < .26:
            return ramp(STEEL, .12)                                   # the seam under the chest, curving up at the sides
        if abs(y - 1.5) < .3 and abs(x - 5) < .3:
            return ramp(RUST, .5)                                     # rivets, rusted
        return plate(q, .5 - abs(x - 3) * .02, .35, salt=1)
    if q.face == "back":
        return plate(q, .36, .15, salt=2)
    return plate(q, .44, .3, salt=3)


def abdomen(q):
    """The fauld: overlapping lames, each bright along its top and shadowed under the one above."""
    if q.face in ("top", "bottom"):
        return ramp(STEEL, .25)
    y = q.y - q.box[1]
    f = (y % 2.5) / 2.5
    t = .5 + (.12 if f < .12 else -.12 if f > .88 else 0) + grad(q, .04, -.06)
    return frost(q, ramp(STEEL, t), .12 if f < .2 else 0)


def core(q):
    """The heart of ice set in the breastplate: rimmed with iron, a crystal inside; it is what glows before the breath."""
    if q.face == "front" and 1 <= q.i < q.fw - 1 and 1 <= q.j < q.fh - 1:
        u, v = (q.i - q.fw / 2 + .5) / (q.fw / 2), (q.j - q.fh / 2 + .5) / (q.fh / 2)
        d = abs(u) + abs(v)
        c = ramp(ICE, .45 - d * .35)
        mark("breath", q, ramp(BLUE, .95 - d * .5))
        GLOW["core"][(q.tx, q.ty)] = ramp(BLUE, .6 - d * .3)
        return c
    return ramp(RUST, .35 + face_t(q) + edges(q))


def fur(q):
    """The rimed fur mantle: strands hanging down, white-tipped on top, grey below, a ragged hem of uneven tufts."""
    along = q.X if q.face in ("front", "back") else q.Z
    strand = noise(int(math.floor(along * 2)), 5)
    if q.face == "top":
        return ramp(FUR, .75 + .25 * noise(q.X, q.Z, 4))
    if q.face == "bottom":
        return ramp(FUR, .1)
    left = q.fh - 1 - q.j                                             # texels up from the hem
    if left < int(strand * 4):
        return None                                                   # the tufts hang unevenly
    t = .9 - .6 * (q.j + .5) / q.fh + (strand - .5) * .25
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
    if frayed(q, x, y, 2, 7) or (y > 9 and noise(x, y * .7, 3) < .05):
        return None
    fold = math.sin(x * 1.1) * .5 + .5
    t = .15 + .45 * fold - y * .014
    if y < 2.5 and noise(x * 2, 8) < .7 - y * .25:
        return ramp(RIME, .1 + .3 * noise(x, y))
    return ramp(CLOTH, t)


def tabard(q):
    """A torn tabard under the belt: the faded crest of a king, frayed into strips below."""
    y, x = q.y - q.box[1], q.x
    if frayed(q, x - q.box[0], y, 1.5, 4):
        return None
    if 1.5 < y < 5 and abs(x) < 2:
        crest = (y < 2.5 and int(x * 2) % 2 == 0) or (2.5 <= y < 4.5 and abs(x) < 1.6)
        if crest:
            return ramp(STEEL, .6 - y * .04)
    return ramp(CLOTH, .45 - y * .03 + (.08 if abs(x) > 2.8 else 0))


def belt(q):
    if q.face == "front" and abs(q.X) < 1.6:
        return ramp(RUST, .55 + face_t(q))
    if q.face in ("front", "left", "right", "back") and q.j in (0, q.fh - 1):
        return ramp(LEATHER, .1)
    if int(q.X * 2 + q.Z * 2) % 7 == 0:
        return ramp(STEEL, .6)                                        # iron studs
    return ramp(LEATHER, .55 + grad(q))


def buckle(q):
    if q.face == "front" and (q.i in (0, q.fw - 1) or q.j in (0, q.fh - 1)):
        return ramp(RUST, .85)
    return ramp(RUST, .4 + face_t(q))


def chainring(q):
    """Chain round the belt: links along it, open between."""
    along = q.X * 2 if q.face in ("front", "back") else q.Z * 2
    k = int(math.floor(along)) % 4
    if q.face in ("top", "bottom"):
        return None
    if k == 3 or (k in (1, 2) and q.j == 1):
        return None
    return frost(q, ramp(CHAIN, .5 + (.2 if q.j == 0 else 0) + (.1 if k == 0 else 0)), .2)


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
    c = ramp(CHAIN, .55 + (.2 if k in (0, 3) else 0) - (.15 if q.face == "back" else 0))
    return ramp(RIME, .4) if noise(q.x, y, 3) < .1 else c


def stake(q):
    return frost(q, ramp(IRON, .5 + grad(q) + edges(q)), .4)


def post(q):
    """An iron stake driven into the floor: rust down its sides, a ring at the top, rime on the head."""
    y = q.y - q.box[1]
    if q.face == "top":
        return ramp(RIME, .5)
    c = ramp(RUST if noise(q.X * 2, q.Y * 2, 5) < .3 else IRON, .55 + face_t(q) - y * .04 + (.15 if q.i == 0 else 0))
    return frost(q, c, .3)


def plate_floor(q):
    """The stake's iron collar on the floor, cracked into it."""
    return ramp(IRON, .3 + face_t(q, .1, 0) + edges(q) + noise(q.X * 2, q.Z * 2, 6) * .15)


def face_crack(x, y):
    """Frost cracks over the dead face: one down from the brow on the left, a shorter one on the right."""
    a = abs(x - (-3.4 + .45 * (y - 1.5) + .3 * math.sin(y * 4.1))) < .26 and 1.5 <= y < 6
    b = abs(x - (2.6 - .35 * (y - 4.6) + .25 * math.sin(y * 5.3))) < .26 and 4.6 <= y < 6.6
    return a or b


def skull(q):
    """The dead king's skull-face (front: y down from the top of the head, x across). Deep black sockets under the
    brow ridge (its own box) with small burning blue pupils, a dark triangular nasal cavity, gaunt blue-grey hollows
    under the cheekbones, frost cracks; the long teeth are their own boxes below. Frozen white hair at the back."""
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
        if 4.75 <= y < 6.5 and ax < (y - 4.75) * .5 + .25:
            return rgb("040508")                                       # the nasal cavity, a dark triangle
        if face_crack(x, y):
            GLOW["core"][(q.tx, q.ty)] = rgb(BLUE[1])
            return ramp(FACE, .1)
        if 5 <= y < 7 and 2.5 <= ax < 4.5:
            return ramp(FACE, .3 - (y - 5) * .04)                      # gaunt hollows under the cheekbones
        if 4.75 <= y < 5.25 and 1.5 <= ax < 4.25:
            return ramp(FACE, .82)                                     # the cheekbone's ridge
        if y >= 6.5:
            return ramp(FACE, .3)                                      # the gum over the teeth
        return ramp(FACE, .72 - abs(y - 1) * .03 - ax * .015)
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
            return ramp(FACE, .3)                                      # the sunken temple
        return ramp(FACE, .55 - .025 * y)
    return frost(q, ramp(FACE, .55), .5)


def brow(q):
    """The heavy brow ridge over the sockets: bone, rimed on top, black underneath (the sockets' roof)."""
    if q.face == "bottom":
        return rgb("05070a")
    if q.face == "top":
        return ramp(RIME, .3 + .4 * noise(q.X * 2, 5))
    ax = abs(q.X)
    return ramp(FACE, .8 - ax * .03 + edges(q, .1, -.25))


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
    return ramp(ICE, .7 + .2 * u) if u > .7 else ramp(FACE, .85 - .25 * (1 - u))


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
        return ramp(FACE, .62 - y * .08)
    if q.face == "top":
        d = (q.z - q.box[2]) / q.box[5]
        mark("breath", q, ramp(BLUE, .9 - d * .5))
        return rgb("0a0e18")                                           # the throat: glows as the breath comes
    if q.face == "bottom":
        return ramp(FACE, .18)
    return ramp(FACE, .42 - y * .06)


def stepped(q):
    """One step of a stepped spike or point (key kind~i~n, i = 0 at the root): u runs 0 at the tip to 1 at the root over
    the whole spike, so the steps shade as one."""
    kind, i, n = q.key.split("~")
    i, n = int(i), int(n)
    f = (q.y - q.box[1]) / q.box[4]                                     # 0 at this step's tip end
    u = ((n - 1 - i) + f) / n
    e = .1 if q.face != "bottom" and q.j == 0 else 0
    if kind.startswith("crownpt"):                                      # rusted iron: rime on the tip, dark at the root
        if u < .05 and q.face != "bottom":
            return ramp(RIME, .6)
        t = .8 - u * .5 + face_t(q) + e + (.08 if q.i == 0 else -.04 if q.i == q.fw - 1 else 0)
        return ramp(RUST, t)
    c = ramp(ICE, 1.02 - u * .6 + e + (.08 if q.i == 0 else 0) + face_t(q, .1, -.2))
    if u < .6:
        GLOW["core"][(q.tx, q.ty)] = ramp(BLUE, .95 - u * .9)
    return c


def icicle(q):
    """Hanging ice: tapers to a point (cut from the sides lower down), bright edges, glows at V."""
    u = (q.y - q.box[1]) / q.box[4]
    if q.face not in ("top", "bottom") and u > .6 and q.i == q.fw - 1:
        return None
    c = ramp(ICE, .8 - u * .45 + (.12 if q.i == 0 else 0))
    GLOW["core"][(q.tx, q.ty)] = ramp(BLUE, .5 - u * .3)
    return c


def ice(q):
    """Clear ice: lighter at the top, a bright edge, darker deep inside."""
    u = (q.y - q.box[1]) / max(1, q.box[4])
    edge = q.i in (0, q.fw - 1) or q.j in (0, q.fh - 1)
    t = .72 + face_t(q, .2, -.3) - .25 * u + (.18 if edge else 0)
    t += (noise(q.X, q.Y, q.Z, 2) - .5) * .08
    c = ramp(ICE, t)
    GLOW["core"][(q.tx, q.ty)] = ramp(BLUE, t * .7)
    return c


def crown_band(q):
    """The rusted iron circlet: rust-brown, a raised rim, a dull blue stone at the front."""
    t = .5 + face_t(q) + grad(q, .05, -.05)
    if q.face != "top" and q.j in (0, q.fh - 1):
        t += .2
    if q.face == "front" and abs(q.X) < .75 and 1 <= q.j < q.fh - 1:
        return mark("glow", q, rgb(BLUE[1]))
    iron = noise(q.X * 1.3, q.Y * 2, q.Z * 1.3, 8) < .25
    return frost(q, ramp(IRON, t) if iron else ramp(RUST, t), .1)


def pauldron(q):
    """A shoulder lame: a bright rolled upper edge, the plate lit from above, rime on top."""
    if q.face == "top":
        return frost(q, ramp(STEEL, .7), .4)
    return plate(q, .5, .12, salt=4)


def mail(q):
    """Dark mail under the plate: fine rows of rings."""
    b = int(math.floor(q.Y * 2))
    t = .4 + grad(q, .06, -.1)
    return frost(q, ramp(STEEL, t), .05)


def vambrace(q):
    return plate(q, .46, .25, salt=5)


def gauntlet(q):
    """The back of a plated fist: knuckle ridge across the bottom."""
    y = q.y - q.box[1]
    if q.face not in ("top", "bottom") and y > q.box[4] - 1:
        return ramp(STEEL, .62 if q.j % 2 == 0 else .3)
    return plate(q, .48, .25, cracks=False)


def claw(q):
    """A clawed finger: pale plated joints, the last one a hooked talon of ice."""
    if q.key.endswith("tip"):
        u = (q.y - q.box[1]) / q.box[4]
        GLOW["core"][(q.tx, q.ty)] = ramp(BLUE, .3 + .4 * u)
        return ramp(ICE, .55 + .4 * u + face_t(q))
    return ramp(STEEL, .62 + grad(q) + edges(q, .15))


def manacle(q):
    t = .45 + grad(q) + edges(q, .22) + (noise(q.X, q.Y, q.Z, 6) - .5) * .1
    return frost(q, ramp(RUST if noise(q.X, q.Z, 1) < .4 else CHAIN, t), .2)


def cuisse(q):
    return plate(q, .46, .2, salt=6)


def tasset(q):
    """A plate hanging over the thigh: two lames, the lower one darker."""
    y = q.y - q.box[1]
    f = (y % 2) / 2
    return frost(q, ramp(STEEL, .5 + (.16 if f < .15 else -.12 if f > .85 else 0) - y * .03 + face_t(q)), .2 if f < .15 else 0)


def greave(q):
    y = q.y - q.box[1]
    if q.face == "front" and abs(q.x - (q.box[0] + q.box[3] / 2)) < .5:
        return ramp(STEEL, .78 - y * .04)
    return plate(q, .46, .22, salt=7)


def sabaton(q):
    if q.face in ("left", "right") and int(q.Z * 2) % 3 == 0:
        return ramp(STEEL, .3)                                         # the joints between the toe lames
    return frost(q, ramp(STEEL, .5 + grad(q) + edges(q)), .45)


# ---------------------------------------------------------------- the model (pixels, y down, facing -z; feet at 24)
def part(name, parent, pivot, rot, *cubes):
    p = _part(name, parent, list(pivot), list(rot))
    for key, box, mat, mirror in cubes:
        p["cubes"].append(cube(key, *box, mat, mirror))
    return p


def steps(name, parent, pivot, rot, kind, segs, mirror=False):
    """A tapering spike of stacked steps from the pivot up (-y): segs [(width, height)] root first. Painted by stepped()."""
    cubes, y = [], 0
    for i, (w, h) in enumerate(segs):
        y -= h
        cubes.append((f"{kind}~{i}~{len(segs)}", (-w / 2, y, -w / 2, w, h, w), stepped, mirror))
    return part(name, parent, pivot, rot, *cubes)


def taper(h, w=2, n=3):
    """Steps for a spike h long and w wide at the root, narrower and shorter towards the point (half-pixel sizes)."""
    fr = {2: (.6, .4), 3: (.45, .33, .22), 4: (.34, .28, .22, .16)}[n]
    out, left = [], h
    for i in range(n):
        ww = max(.5, round(w * (1 - i / (n - .5)) * 2) / 2)
        hh = left if i == n - 1 else max(.5, round(h * fr[i] * 2) / 2)
        out.append((ww, max(.5, hh)))
        left -= hh
    return out


# crown points (x, z), rot, length: big rust points, the front and the back tallest, each leaning its own way
# rot signs: a part pointing up (-y) leans to the front with +x rot, to +x (its left) with +z rot
CROWN = [((0, -4.5), (.22, 0, 0), 9), ((3.5, -4), (.2, 0, .32), 6.5), ((-3.5, -4), (.18, 0, -.36), 7.5),
         ((4.5, 0), (0, 0, .5), 5.5), ((-4.5, .5), (0, 0, -.52), 5), ((3, 4.25), (-.28, 0, .28), 6),
         ((-3, 4.25), (-.32, 0, -.24), 7), ((0, 4.5), (-.34, 0, 0), 5)]
ICE_CROWN = [((0, 0, -4), (.12, 0, 0), 13), ((2.6, 0, -3.6), (.12, 0, .2), 9), ((4, 0, -.6), (0, 0, .32), 10),
             ((3.4, 0, 3.2), (-.18, 0, .18), 8), ((0, 0, 4), (-.2, 0, 0), 11), ((-3.4, 0, 3.2), (-.18, 0, -.2), 9),
             ((-4, 0, -.6), (0, 0, -.3), 8.5), ((-2.6, 0, -3.6), (.12, 0, -.18), 10.5), ((1.2, 0, -1), (.05, 0, .06), 7)]
BACK_SPIKES = [((-4, -12.5, 3.5), (-.7, 0, -.4), 12), ((4, -12.5, 3.5), (-.7, 0, .42), 11), ((0, -11, 4.5), (-.85, 0, 0), 10),
               ((-3, -6, 3.5), (-1.1, 0, -.3), 7), ((3, -6, 3.5), (-1.1, 0, .3), 8), ((-6, -13, 1), (-.35, 0, -.85), 7),
               ((6, -13, 1), (-.35, 0, .85), 6)]
BEARD = [(-3.75, 3), (-2.5, 5), (-1.25, 3.5), (0, 6.5), (1.25, 4), (2.5, 5.5), (3.5, 2.5)]
CLAWS = [(-2.25, -.1), (-.75, -.03), (.75, .03), (2.25, .1)]


def model():
    P = [
        part("hips", None, (0, 11, 0), (0, 0, 0), ("belt", (-5.5, -1, -3.5, 11, 3, 7), belt, False),
             ("buckle", (-1.5, -.5, -4, 3, 2, .5), buckle, False)),
        part("waist_chain", "hips", (0, 0, 0), (0, 0, 0), ("waistchain", (-6, 0, -4, 12, 1, 8), chainring, False)),
        part("tabard", "hips", (0, 2, -3.75), (0, 0, 0), ("tabard", (-3.5, 0, 0, 7, 10, 0), tabard, False)),
        part("torso", "hips", (0, -1, 0), (0, 0, 0),
             ("chest", (-7, -12, -4.5, 14, 7.5, 8.5), chest, False),
             ("abdomen", (-5.5, -5, -3.5, 11, 5, 7), abdomen, False),
             ("core", (-1.5, -9.5, -5, 3, 3.5, .5), core, False),
             ("hump", (-6, -14.5, -1, 12, 5, 6.5), fur, False),
             ("mantle", (-8.5, -13.5, -5.5, 17, 3, 11), fur, False),
             ("mantle2", (-8, -11, -5, 16, 3, 10.5), fur, False)),
        part("cape", "torso", (0, -12.5, 5.75), (.08, 0, 0), ("cape", (-7, 0, 0, 14, 21, 0), cape, False)),
        part("head", "torso", (0, -11, -3), (.1, 0, 0), ("skull", (-4.5, -7, -4.5, 9, 7, 9), skull, False),
             ("brow", (-4.5, -5, -5.25, 9, 1, 1), brow, False),
             ("crownband", (-5, -7.5, -5, 10, 2, 10), crown_band, False),
             ("mouth", (-3.5, 0, -4.25, 7, 1.5, 7), mouth, False),
             ("upteeth", (-3.75, 0, -4.6, 7.5, 2, 0), teeth, False)),
        part("crown_points", "head", (0, -7.5, 0), (0, 0, 0)),
        part("jaw", "head", (0, 1.25, -.5), (.22, 0, 0), ("jaw", (-4, 0, -4, 8, 3, 7.5), jaw, False),
             ("lowteeth", (-3, -1.5, -4.15, 7, 1.5, 0), teeth, False)),
        part("beard", "jaw", (0, 3, -3.5), (.08, 0, 0)),
        part("ice_crown", "head", (0, -7.5, 0), (0, 0, 0)),
        part("back_spikes", "torso", (0, 0, 0), (0, 0, 0)),
    ]
    for i, (s, rz) in enumerate(((-1, .1), (1, -.08))):
        P.append(part(f"cape_tatter_{i}", "cape", (s * 5.5, 1, .25), (.05, 0, rz), ("tatter", (-2, 0, 0, 4, 19, 0), cape, s > 0)))
    for i, (x, h) in enumerate(BEARD):
        P.append(steps(f"icicle_{i}", "beard", (x, 0, 0), (math.pi, 0, 0), "icicle", taper(h, 1, 2)))
    for i, ((x, z), rot, h) in enumerate(CROWN):
        P.append(steps(f"crown_point_{i}", "crown_points", (x, 0, z), rot, "crownpt", taper(h, 2.5, 4)))
    for i, (pivot, rot, h) in enumerate(ICE_CROWN):
        P.append(steps(f"crown_spike_{i}", "ice_crown", pivot, rot, "icespike", taper(h, 2)))
    for i, (pivot, rot, h) in enumerate(BACK_SPIKES):
        P.append(steps(f"back_spike_{i}", "back_spikes", pivot, rot, "backspike", taper(h, 3)))
    for s, n in ((1, "left"), (-1, "right")):
        m = s < 0

        def box(x, y, z, w, h, d, s=s):
            return (x if s > 0 else -x - w, y, z, w, h, d)

        P += [
            part(n + "_tether", "hips", (s * 5, 1, 2), (.62, 0, s * -.32), ("tether", (-1, 0, 0, 2, 12.5, 0), chain, m)),
            part(n + "_thigh", "hips", (s * 3, 2, 0), (0, 0, 0),
                 ("thigh", (-2.75, 0, -2.75, 5.5, 3.5, 5.5), cuisse, m), ("thigh2", (-2.25, 3.5, -2.25, 4.5, 3, 4.5), cuisse, m),
                 ("tasset", box(-2.75, -1, -3.5, 6, 4.5, 1), tasset, m), ("tasset_side", box(2.5, -1, -2.75, 1, 4, 5.5), tasset, m)),
            part(n + "_shin", n + "_thigh", (0, 6.5, 0), (0, 0, 0),
                 ("kneecop", (-2.5, -1, -3.25, 5, 2.5, 1.5), greave, m),
                 ("greave", (-2.5, 0, -2.5, 5, 2.5, 5), greave, m), ("ankle", (-2, 2.5, -2, 4, 1, 4), greave, m),
                 ("sabaton", (-2.75, 3, -3.75, 5.5, 1.5, 6.5), sabaton, m), ("toe", (-1.75, 3.5, -5.25, 3.5, 1, 1.5), sabaton, m)),
            part(n + "_arm", "torso", (s * 9, -10.5, 0), (0, 0, s * -.1),
                 ("upperarm", (-2.25, -1.5, -2.25, 4.5, 4.5, 4.5), mail, m), ("upperarm2", (-2, 3, -2, 4, 3.5, 4), mail, m),
                 ("couter", (-2.5, 5.5, -2.5, 5, 1.5, 5), vambrace, m)),
            # the pauldron on its own part: the client turns it back part of the way when the arm swings up or out,
            # so it rides the shoulder and never sweeps into the head
            part(n + "_pauldron", n + "_arm", (0, 0, 0), (0, 0, 0),
                 ("pauldron", box(-3, -3.5, -4.25, 7.5, 2.5, 8.5), pauldron, m),
                 ("pauldron2", box(-1.5, -1, -3.75, 7.5, 2, 7.5), pauldron, m),
                 ("pauldron3", box(.5, 1, -3.25, 6, 2, 6.5), pauldron, m)),
            part(n + "_frost_pauldron", n + "_pauldron", (s * 1, -3.5, 0), (0, 0, 0), ("frostcrust", box(-3, -1.5, -4.5, 7.5, 1.5, 9), ice, m)),
            steps(n + "_pspike_a", n + "_frost_pauldron", (s * 3, -1, -1.5), (-.2, 0, s * .55), "pspike", taper(9, 2), m),
            steps(n + "_pspike_b", n + "_frost_pauldron", (s * 1.5, -1, 1.5), (.4, 0, s * .25), "pspike", taper(6, 2), m),
            steps(n + "_pspike_c", n + "_frost_pauldron", (s * 4, -1, 2.5), (.45, 0, s * .95), "pspike", taper(5, 1.5, 2), m),
            part(n + "_forearm", n + "_arm", (0, 6.5, 0), (-.1, 0, 0),
                 ("vambrace", (-2, 0, -2, 4, 2.5, 4), vambrace, m), ("vambrace2", (-2.5, 2, -2.5, 5, 2.5, 5), vambrace, m),
                 ("gauntlet", (-3, 4.5, -3, 6, 2.5, 6), gauntlet, m), ("manacle", (-3.25, 2.5, -3.25, 6.5, 1.5, 6.5), manacle, m)),
            part(n + "_chain", n + "_forearm", (s * 3.25, 3.25, 0), (.08, 0, s * -.5), ("armchain", (-1, 0, 0, 2, 13.5, 0), chain, m)),
            part(n + "_stub", n + "_forearm", (s * 3.25, 3.25, 0), (0, 0, s * -.15), ("stub", (-1, 0, 0, 2, 6, 0), chain, m),
                 ("stublink", (-.75, 5.5, -.75, 1.5, 1.5, 1.5), stake, m)),
            part(n + "_thumb", n + "_forearm", (s * -2.5, 6, -1.5), (-.5, 0, s * .45),
                 ("claw", (-.5, 0, -.5, 1, 2.5, 1), claw, m), ("clawtip", (-.5, 2.5, -.5, 1, 1.5, .5), claw, m)),
            # the ice antlers of the awakened: three bent segments sweeping out and back, tines off them
            part(n + "_antler", "head", (s * 4.5, -7, -.5), (-.2, 0, s * .8), ("antler", (-1, -4, -1, 2, 4, 2), ice, m)),
            part(n + "_antler_b", n + "_antler", (0, -4, 0), (-.3, 0, s * -.55), ("antlerb", (-.75, -5, -.75, 1.5, 5, 1.5), ice, m)),
            steps(n + "_antler_c", n + "_antler_b", (0, -5, 0), (-.25, 0, s * -.45), "antlertip", taper(7, 1.5, 2), m),
            steps(n + "_tine_a", n + "_antler", (0, -3, 0), (.6, 0, s * -.8), "tine", taper(5, 1, 2), m),
            steps(n + "_tine_b", n + "_antler_b", (0, -3.5, 0), (.6, 0, s * -.7), "tine", taper(4.5, 1, 2), m),
            steps(n + "_tine_c", n + "_antler_b", (0, -1, 0), (.9, 0, s * .2), "tine", taper(3.5, 1, 2), m),
        ]
        for i, (x, r) in enumerate(CLAWS):                            # long clawed fingers hanging from the fist, curled in
            P.append(part(f"{n}_claw{i}", n + "_forearm", (s * x, 7, -1.5), (-.3 - abs(x) * .03, 0, s * r),
                          ("claw", (-.5, 0, -.5, 1, 2.5, 1), claw, m), ("claw2", (-.5, 2.5, -.75, 1, 2, 1), claw, m),
                          ("clawtip", (-.5, 4.5, -1, 1, 1.5, .5), claw, m)))
    stakes(P)
    return P


# The bound pose (I-III) the client sets up (HoarwightClient.Model.setupAnim): stakes stand where the chains end in it.
BOUND = {"hips": ((0, 1.6, 0), (0, 0, 0)), "torso": ((0, 0, 0), (.34, 0, 0)), "head": ((0, 0, 0), (-.12, 0, 0)),
         "left_thigh": ((0, 0, 0), (-.5, 0, -.12)), "right_thigh": ((0, 0, 0), (-.5, 0, .12)),
         "left_shin": ((0, 0, 0), (.8, 0, 0)), "right_shin": ((0, 0, 0), (.8, 0, 0)),
         "left_arm": ((0, 0, 0), (.25, 0, .18)), "right_arm": ((0, 0, 0), (.25, 0, -.18))}


def stakes(P):
    """An iron stake on the floor (y 24) under the end of each chain, its ring where the chain ends."""
    from critter_paint import world, mv
    for n in ("left_chain", "right_chain", "left_tether", "right_tether"):
        R, t = world(P, n, BOUND)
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
