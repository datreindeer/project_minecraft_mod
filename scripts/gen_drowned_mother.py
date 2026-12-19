"""The Drowned Mother (ritual.boss.DrownedMother, the Swamp boss of the Ritual Circles, docs/ritual-circles-plan.md): model
geometry (Java), skin and glow layers, her lantern and will-o'-wisp, the leech's skin, the mire, spawn egg, lang and tags.

Look (the approved mockup): a hunched drowned woman-thing of murky grey-green skin with pale wet highlights, a big skull of a
head with a screaming toothed mouth, green drool, glowing pale-green eyes in deep sockets, black weed hair hanging in strands
to frame the face, a tattered pale veil down her back, a sagging belly split by glowing cracks, long thin arms with long
claws (from Level II the right one is a suckered tendril), leeches on her. Levels I-III sit on a sunken throne of bog oak,
its back of broken spiked boards, moss and fungus. Glow (one hue, pale green): eyes, the mouth, drool, belly cracks, the
tendril's suckers; Level V adds veins over the chest, arms and belly (the _true layer).

Needs the merged Minecraft jar (vanilla Drowned egg, Silverfish skin). Run: python scripts/gen_drowned_mother.py [--preview out.png]
"""
import glob
import io
import json
import math
import sys
import zipfile
import zlib
from pathlib import Path

from PIL import Image

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
from box_paint import java_method, paint, write_java   # noqa: E402
from critter_paint import pack, part as _part         # noqa: E402

ROOT = HERE.parent
A = ROOT / "src/main/resources/assets/mechanical"
D = ROOT / "src/main/resources/data"
TEX = A / "textures/entity/ritual"
M = "mechanical:"
SIZE, K = (128, 128), 2          # declared texture size; painted K texels a pixel (she is drawn up to 2.5 times as big)
SMALL, LSIZE = (32, 32), (64, 64)   # the wisp's and the lantern's sheets (K too)

SKIN = ["0f1411", "161d18", "1d2620", "253029", "2e3b32", "38473c", "435347", "506053", "5f6f60", "71806f", "889582", "a4ae9a"]
BLOAT = ["1a251b", "263526", "334733", "425b40", "52704f", "63845e", "76986f", "8aab81", "9fbd94", "b5cfa9", "cbdfc0"]
PALE = ["1c221e", "28302a", "353f37", "445046", "546155", "65725f", "77846f", "8a967f", "9ea98f", "b3bca2", "c8cfb6", "dde2cb"]
HAIR = ["030504", "070a08", "0c110e", "121a15", "19241c", "223026", "2e3f31"]
VEIL = ["3e4a40", "56625a", "6f7c70", "8b9789", "a6b0a0", "c2cab8", "d6dccc"]
BONE = ["2a2620", "4a4536", "6f6a52", "948c70", "b8b092", "d8d1b2", "eee8cc"]
OAK = ["0d0806", "170d09", "22130d", "2e1a11", "3b2215", "4a2b1a", "5a3520", "6c4128"]
MOSS = ["141d0e", "1d2a13", "283a18", "344b1e", "425e25", "54752e", "6c9038"]
LEECH = ["0a0807", "130f0d", "1d1714", "2a211b", "3a2e24", "4e3e30", "66523f"]
IRON = ["141615", "202322", "2e3230", "3f4441", "555b57", "717872"]
# the one glowing hue: exact colours, so the glow layers can pick them out of the skin
EYE = ["8cff6a", "c6ff9e", "f0ffe0"]
GLOW = ["2c7a22", "46b030", "6fe04a", "a6ff78"]
VEIN = ["2f6a26", "4a9a36"]                                      # Level V only (the _true layer)
FLAME = ["ffd860", "fff2b0", "fffbe6"]
GLOWING = {c for c in EYE + GLOW + FLAME}


def rgb(h):
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


GLOW_RGB = {rgb(c) for c in GLOWING}
VEIN_RGB = {rgb(c) for c in VEIN}


def noise(*v):
    """0..1, the same for the same whole coordinates."""
    n = 0x9e3779b9
    for a in v:
        a = zlib.crc32(a.encode()) if isinstance(a, str) else a
        n = ((n ^ (int(math.floor(a)) & 0xffffffff)) * 0x01000193) & 0xffffffff
        n ^= n >> 15
        n = (n * 0x85ebca6b) & 0xffffffff
        n ^= n >> 13
    return (n & 1023) / 1023


def smooth(x, y, z, s, salt=0):
    """Value noise, smooth over s pixels."""
    x, y, z = x / s, y / s, z / s
    ix, iy, iz = math.floor(x), math.floor(y), math.floor(z)
    fx, fy, fz = x - ix, y - iy, z - iz
    fx, fy, fz = (f * f * (3 - 2 * f) for f in (fx, fy, fz))
    out = 0
    for dx in (0, 1):
        for dy in (0, 1):
            for dz in (0, 1):
                w = (fx if dx else 1 - fx) * (fy if dy else 1 - fy) * (fz if dz else 1 - fz)
                out += w * noise(ix + dx, iy + dy, iz + dz, s, salt)
    return out


def ramp(r, t):
    """A smooth ramp: painted, not posterised (glow colours never come out of it)."""
    t = max(0.0, min(1.0, t)) * (len(r) - 1)
    i = min(len(r) - 2, int(t))
    f = t - i
    a, b = rgb(r[i]), rgb(r[i + 1])
    out = tuple(round(a[c] + (b[c] - a[c]) * f) for c in range(3))
    return out if out not in GLOW_RGB and out not in VEIN_RGB else (out[0], out[1] - 1, out[2])


def light(q, top=.14, bottom=-.18, front=.03):
    return {"top": top, "bottom": bottom}.get(q.face, 0)


def form(q, top=.12, bottom=-.22, grad=.16, bevel=.09):
    """Painted shading of one box face: light from above, each side face lighter at its top edge and darker at its foot,
    a pale bevel along the top edge, a dark seam at the bottom: the boxes read carved and rounded, not flat."""
    if q.face == "top":
        edge = q.i in (0, q.fw - 1) or q.j in (0, q.fh - 1)
        return top + (bevel * .6 if edge else 0)
    if q.face == "bottom":
        return bottom
    u = q.j / max(1, q.fh - 1)
    t = grad * (.5 - u)
    if q.j == 0:
        t += bevel
    elif q.j == q.fh - 1:
        t -= bevel * .8
    if q.i in (0, q.fw - 1):
        t -= .05
    return t


def fine(q, salt=0):
    return noise(q.X * 2, q.Y * 2, q.Z * 2, salt)


VEINS = [True]


def vein(q):
    """Level V: branching veins (a thin wandering line every few pixels)."""
    if not VEINS[0]:
        return False
    u = q.X * .9 + math.sin(q.Y * .7 + q.Z * .4) * 1.6
    w = q.Y * .5 + math.sin(q.X * .6) * 1.2
    return abs((u + w * .3) % 4.6 - 2.3) < .2 and smooth(q.X, q.Y, q.Z, 3) > .5


def wet(q):
    """Runnels down her sides: a pale wet streak with a dark trail beside it."""
    if q.face in ("top", "bottom"):
        return 0
    col = math.floor((q.x + q.z) * 2)
    n = noise(col, q.key, 7)
    if n > .86:
        return .14 * (1 - q.j / max(1, q.fh))
    if n < .1:
        return -.08
    return 0


# ---------------------------------------------------------------- materials (q: box_paint's texel)
def skin(q, base=.46, veins=True, pal=SKIN):
    t = base + form(q) + (smooth(q.X, q.Y, q.Z, 3.5) - .5) * .2 + wet(q) + (fine(q) - .5) * .03
    if fine(q, 3) > .992:
        t += .25                                                  # pale glints of wet skin
    if veins and vein(q):
        return rgb(VEIN[1] if fine(q, 5) > .5 else VEIN[0])
    if q.face in ("top", "front", "left", "right") and smooth(q.X, q.Y, q.Z, 2.5, 40) > .7 and q.face != "bottom":
        return ramp(MOSS, .25 + smooth(q.X, q.Y, q.Z, 1, 41) * .5 + form(q))      # algae caked on her
    return ramp(pal, t)


def chest(q):
    if q.face in ("front", "left", "right") and q.key == "chest":
        rib = (q.y - q.box[1] - 2) % 2.5
        if q.y - q.box[1] > 2 and abs(q.X) > 1:
            if rib < .5:
                return ramp(SKIN, .7 + form(q))                   # ribs under the skin
            if rib < 1:
                return ramp(SKIN, .22)
    if q.face == "back" and abs(q.X) < .75 and int(math.floor(q.Y * 1.5)) % 2 == 0:
        return ramp(SKIN, .72)                                    # spine knobs
    return skin(q, .44)


def hump(q):
    if q.face == "back" and abs(q.X) < .75:
        return ramp(SKIN, .75 + form(q))
    return skin(q, .42)


def belly(q):
    """Pale, drum-tight and swollen: a sheen on top, split by glowing cracks with dark lips, dark veins, leech scars."""
    t = .5 + form(q, .14, -.3, .1) + (smooth(q.X, q.Y, q.Z, 2.5) - .5) * .18
    if q.face in ("front", "left", "right"):
        cx = (q.x - q.box[0]) / q.box[3] - .5                    # a round highlight: the belly reads swollen
        t += .16 * max(0, 1 - (cx * 2.2) ** 2 - ((q.j / q.fh - .35) * 2.4) ** 2)
    if q.face != "top":
        wave = q.Y * 1.6 + 2.6 * math.sin(q.X * 1.1 + q.Z * .7)
        m = abs(wave % 6 - 3)
        if m < .28 and smooth(q.X, q.Y + 9, q.Z, 2.2) > .42:
            return rgb(GLOW[3] if m < .12 else GLOW[2])
        if m < .7 and smooth(q.X, q.Y + 9, q.Z, 2.2) > .38:
            return ramp(BLOAT, .16)                               # the crack's dark lips
    if vein(q):
        return rgb(VEIN[0])
    if smooth(q.X, q.Y, q.Z, 1.5, 50) > .8:
        return ramp(BLOAT, t - .22)                               # bruised, mottled
    return ramp(BLOAT, t)


def pelvis(q):
    return skin(q, .36)


def skull(q):
    """Pale drowned flesh tight on the bone. Front: slanted glowing slits in deep sockets, a nose of two black slits,
    hollow cheeks. Underneath: down her throat, green light."""
    x, yy, z = abs(q.x), q.y - q.box[1], q.z - q.box[2]          # yy down from the crown, z back from the face
    sh = smooth(q.X, q.Y, q.Z, 2) - .5
    if q.face == "front":
        top = 2.7 + (3.0 - x) * .45                               # slanted down to the middle: a glare
        if top <= yy < 4.5 and .6 <= x < 3.0:
            core = top + .4 <= yy < 4.1 and .9 <= x < 2.6
            return rgb(EYE[2] if core else EYE[1] if yy < 4.1 else EYE[0])
        if 2.4 <= yy < 5.1 and .35 <= x < 3.3:
            return rgb("040604") if yy > 2.8 else ramp(PALE, .12)  # deep sockets
        if 5.3 <= yy < 6.6 and .15 < x < .6:
            return rgb("050705")                                  # nose: two black slits
        if yy >= 7.3:
            return ramp(PALE, .22 - .1 * (yy - 7.3))              # the upper lip, drawn back from the teeth
        if 5.1 <= yy < 7.3 and 1.1 < x < 3.1:
            return ramp(PALE, .3 + (yy - 5.1) * .05)              # hollow cheeks sucked in under the sockets
        if yy < 2.4:
            return ramp(PALE, .66 + sh * .12 - (.08 if int(yy * 2) % 2 else 0))   # a furrowed brow
        return ramp(PALE, .58 + sh * .12 + form(q) * .5)
    if q.face == "bottom":
        if z < 4.5 and x < 2:
            return rgb(GLOW[1] if z > 3 and x < 1.6 else GLOW[0]) if z > 2 else ramp(PALE, .06)
        return ramp(PALE, .1)
    if q.face in ("left", "right") and 2 <= yy < 6 and z < 2.5:
        return ramp(PALE, .38 + sh * .1)                          # sunken temples
    return ramp(PALE, .56 + form(q) + sh * .14 + wet(q))


def brow(q):
    x = abs(q.x)
    return ramp(PALE, {"top": .8, "bottom": .05}.get(q.face, .5 - (.12 if x < 1 else 0)) + (fine(q) - .5) * .05)


def hood(q):
    """The torn bridal veil over her crown: grey-white, sodden, weed and mire stains, frayed at the brim."""
    t = .4 + form(q, .1, -.25, .12, .06) + (smooth(q.X * 2, q.Y, q.Z * 2, 2, 70) - .5) * .3
    if q.face not in ("top", "bottom") and q.j == q.fh - 1 and noise(q.i, 71) > .5:
        return ramp(VEIL, .2)
    if smooth(q.X, q.Y, q.Z, 1.5, 72) > .72:
        return ramp(MOSS, .3 + fine(q) * .3)
    return ramp(VEIL, t)


def neck(q):
    if q.face in ("left", "right", "bottom") and int(math.floor(q.z * 2)) % 3 == 0:
        return ramp(SKIN, .28)                                    # sinews in a starved neck
    return skin(q, .44, pal=PALE)


def scalp(q):
    """The bald wet crown: pale, a sheen, black weed roots combed back in streaks."""
    if q.face == "top" and noise(math.floor(q.x * 2), 61) > .72 and q.z - q.box[2] > 2.5 + noise(math.floor(q.x * 2), 62) * 4:
        return ramp(HAIR, .3 + noise(math.floor(q.x * 2), 63) * .3)
    return ramp(PALE, .6 + form(q) + (smooth(q.X, q.Y, q.Z, 2) - .5) * .16)


def cheek(q):
    return ramp(PALE, .62 + form(q) * 1.2)


def jaw(q):
    z = q.z - q.box[2]
    if q.face == "top":                                           # inside the mouth: dark, green light far back
        if z > 4.5 and abs(q.x) < 2.5:
            return rgb(GLOW[1] if z > 5.5 else GLOW[0])
        return ramp(PALE, .04 + .04 * z / 7)
    if q.face == "front":
        return ramp(PALE, .5 - .08 * (q.y - q.box[1]) + (fine(q) - .5) * .04)
    if q.face == "bottom":
        return ramp(PALE, .2)
    return ramp(PALE, .46 + form(q) + (smooth(q.X, q.Y, q.Z, 2) - .5) * .1)


def chin(q):
    return ramp(PALE, .42 + form(q))


def teeth(q):
    """A row of jagged needle teeth: hanging (upper) or standing (lower); long and short, some broken; gaps between."""
    i = math.floor((q.x - q.box[0]) * 2)
    down = q.j if q.key == "upper_teeth" else q.fh - 1 - q.j
    long = (1.5 + noise(i, 3, q.key) * 2.6) if i % 2 == 0 and noise(i, 6, q.key) > .12 else 0
    if down >= long:
        return None
    return ramp(BONE, .82 - .16 * down - .14 * noise(i, 5))


def fang(q):
    u = (q.y - q.box[1]) / q.box[4]
    return ramp(BONE, .45 + .5 * (1 - u) + (.06 if q.face == "front" else 0))


def drool(q):
    """Green drool: thick at the lip, thinning, a drop at the end."""
    u = q.j / max(1, q.fh - 1)
    if .7 < u < .85:
        return None                                               # a drop about to fall
    return rgb(GLOW[3] if u >= .85 else GLOW[1] if u < .5 else GLOW[2])


def hair(q):
    t = .42 + form(q, .16, -.2, .1, .05) + (noise(math.floor(q.x * 2), math.floor(q.z * 2), q.key) - .5) * .35
    if fine(q, 11) > .9:
        t += .3                                                   # wet sheen
    return ramp(HAIR, t)


def strand(q):
    """A strand of weed hair: wet black, a green-black sheen down one edge, ragged and thinning at the end."""
    left = q.fh - q.j
    if left <= 3 and noise(q.i, q.key) > (left - 1) / 3:
        return None
    if q.face in ("front", "back", "left", "right") and q.i == 0:
        return ramp(HAIR, .9)                                     # the wet sheen catching the light
    t = .35 + form(q, .1, -.1, .12, 0) + (noise(q.j // 3, q.key, q.face) - .5) * .3
    if noise(q.j // 2, q.i, q.key, 2) > .95:
        return ramp(MOSS, .45)                                    # a bit of weed caught in it
    return ramp(HAIR, t)


def veil(q):
    """The pale torn veil down her back: folds, stains, a ragged hem and moth holes."""
    col = math.floor((q.x - q.box[0]) * 2 + (q.z - q.box[2]) * 2)
    hem = q.fh - 1 - q.j
    if hem < 2 + noise(col, q.key) * 8 or noise(col // 2, q.j // 3, q.key) > .94:
        return None
    t = .62 + (.14 if col % 3 == 0 else -.1 if col % 3 == 2 else 0) - .38 * (q.j / q.fh) * (noise(col, 9) * .6 + .4)
    if noise(col // 2, q.j // 4, 4) > .85:
        t -= .25                                                  # mire stains
    return ramp(VEIL, t)


def shroud(q):
    """Rotten grave-cloth hanging off her hips: dark, torn into tongues."""
    col = math.floor((q.x - q.box[0]) * 2 + (q.z - q.box[2]) * 2)
    hem = q.fh - 1 - q.j
    if hem < 1 + noise(col, q.key) * 9 or (col % 4 == 3 and hem < q.fh * .5):
        return None
    t = .36 + (.1 if col % 3 == 0 else -.06) - .2 * q.j / q.fh
    if noise(col // 2, q.j // 3, 8) > .8:
        return ramp(MOSS, .3)
    return ramp(VEIL, t - .15)


def arm(q):
    t = .4 + form(q, .12, -.2, .2, .1) + (smooth(q.X, q.Y, q.Z, 2) - .5) * .16 + wet(q)
    if vein(q):
        return rgb(VEIN[0])
    return ramp(SKIN, t)


def knob(q):
    return ramp(SKIN, .55 + form(q) * 1.2 + (fine(q) - .5) * .05)  # knuckles and elbows: bone under thin skin


def hand(q):
    return ramp(SKIN, .38 + form(q, .15, -.2, .16, .1) + (fine(q) - .5) * .06)


def finger(q):
    u = (q.y - q.box[1]) / q.box[4]
    return ramp(SKIN, .42 + form(q, .1, -.2, .1, .06) - .1 * u) if u < .8 else ramp(BONE, .35 + form(q))


def claw(q):
    u = (q.y - q.box[1]) / q.box[4]
    return ramp(BONE, .28 + .62 * u + (.08 if q.face == "front" else 0) + form(q, .1, -.2, 0, 0))


def tendril(q):
    """Dark back, a pale underside with sucker rings; the tip's suckers glow."""
    t = .3 + form(q, .12, -.2, .1, .06) + (smooth(q.X, q.Y, q.Z, 2) - .5) * .2
    tip = q.key in ("tendril_4", "tendril_5", "tendril_6")
    if q.face in ("front", "bottom"):
        a, b = (q.x - q.box[0]) % 1.5, (q.y - q.box[1]) % 1.5
        if .25 <= a < 1.25 and .25 <= b < 1.25:
            if .5 <= a < 1 and .5 <= b < 1:
                return rgb(GLOW[2]) if tip else ramp(SKIN, .1)
            return ramp(PALE, .42)
        t += .2
    if vein(q):
        return rgb(VEIN[1])
    return ramp(SKIN, t)


def ring(q):
    return ramp(SKIN, .2 + form(q, .2, -.1, .1, .12))             # the ridge between two segments


def hook(q):
    u = (q.y - q.box[1]) / q.box[4]
    return ramp(BONE, .3 + .6 * u)


def leg(q):
    return skin(q, .34)


def foot(q):
    if q.face == "front" and int(math.floor((q.x - q.box[0]) * 2)) % 2 == 1:
        return ramp(BONE, .35)                                    # toe claws
    return ramp(SKIN, .22 + form(q))


def leech(q):
    t = .45 + light(q, .2, -.2) + (.2 if int(math.floor((q.y - q.box[1]) * 2)) % 2 else 0)
    if q.face == "bottom" and q.j <= 1:
        return rgb(GLOW[1])
    if fine(q, 13) > .9:
        t += .3
    return ramp(LEECH, t)


def oak(q, base=.45, along="y"):
    a = {"y": q.x + q.z, "x": q.y + q.z, "z": q.x + q.y}[along]
    t = base + form(q, .12, -.25, .14, .1) + (noise(math.floor(a * 2), 21) - .5) * .22 + (smooth(q.X, q.Y, q.Z, 1.5) - .5) * .12
    if noise(math.floor(a * 2), 22) > .88:
        t -= .25                                                  # cracks in the grain
    if (q.face == "top" and smooth(q.X, q.Y, q.Z, 2) > .42) or (q.Y > 20 and smooth(q.X, q.Y, q.Z, 1.5) > .48) or \
            (q.face != "bottom" and q.j <= 1 and smooth(q.X, q.Y, q.Z, 1.5, 3) > .55):
        return ramp(MOSS, .25 + fine(q) * .3 + smooth(q.X, q.Y, q.Z, 1, 5) * .3)   # moss on tops, edges and low down
    if fine(q, 23) > .9995:
        return rgb(GLOW[3])                                       # a fleck of glowing fungus
    return ramp(OAK, t)


def seat(q):
    return oak(q, .5, "z" if q.face in ("top", "bottom") else "x")


def board(q):
    return oak(q, .42)


def spike(q):
    """A board's broken top: splintered to a point."""
    w = q.fw
    c = abs(q.i - (w - 1) / 2) / max(1, w / 2)
    if q.face not in ("top", "bottom") and q.j < q.fh * c * (.8 + .4 * noise(q.key, q.face)):
        return None
    return oak(q, .38)


def root(q):
    return oak(q, .35, "x")


def drape(q):
    """Pale rags of veil and weed hung over the throne's back."""
    col = math.floor((q.x - q.box[0]) * 2)
    hem = q.fh - 1 - q.j
    if hem < 2 + noise(col, q.key) * 10:
        return None
    if q.j < 3 + noise(col // 2, 31, q.key) * 4:
        return ramp(MOSS, .2 + .35 * noise(col, q.j, 32))                  # weed tangled where it hangs over
    return ramp(VEIL, .5 - .3 * q.j / q.fh + (smooth(q.x * 2, q.y, 0, 2, 33) - .5) * .2)


# ---------------------------------------------------------------- the model (pixels, y down, facing -z)
def part(name, parent, pivot, rot, *cubes):
    return _part(name, parent, list(pivot), list(rot), [{"key": k, "box": list(b), "mirror": m, "mat": mat} for k, b, mat, m in cubes])


def model():
    P = [
        part("throne", None, (0, 24, 2), (0, 0, 0),
             ("seat", (-7.5, -10, -3.5, 15, 3, 10), seat, False), ("trunk", (-6.5, -7, -2.5, 13, 7, 8), root, False),
             ("back", (-7, -29, 5, 14, 19, 3), oak, False)),
        part("hips", None, (0, 6, 1), (0, 0, 0), ("pelvis", (-4, -3, -3, 8, 4, 6), pelvis, False)),
        # the swollen belly, hanging forward and low: it must read from the front, under her head
        part("belly", "hips", (0, -2, -2), (.12, 0, 0), ("belly", (-6.5, -7, -6.5, 13, 10, 9), belly, False),
             ("sag", (-5.5, 3, -6, 11, 2.5, 7.5), belly, False),
             ("leech", (1.5, -3, -7, 2, 3, 1), leech, False), ("leech", (-4, 0, -7, 2, 3, 1), leech, False)),
        # hunched: a narrow ribcage pitched far forward, a hump of shoulders over it
        part("torso", "hips", (0, -2.5, .5), (.55, 0, 0), ("chest", (-5.5, -10, -3, 11, 10, 7), chest, False),
             ("shoulders", (-7, -11, -2.5, 14, 3.5, 6), hump, False), ("hump", (-5, -14.5, -1, 10, 5, 5.5), hump, False),
             ("leech", (-4, -7, -3.5, 2, 3, 1), leech, False)),
        # a narrow, long, sunken skull pushed far forward on a starved neck, under a torn veil
        part("head", "torso", (0, -8.5, -5.5), (-.35, 0, 0), ("skull", (-3.5, -8, -6, 7, 8, 7), skull, False),
             ("neck", (-2, -5.5, -.5, 4, 4.5, 6), neck, False),
             ("hood", (-4, -8.75, -6.5, 8, 1.5, 8.5), hood, False), ("hood_back", (-4, -7.5, 1.5, 8, 5, 1), hood, False),
             ("brow", (-3.5, -6, -6.5, 7, 1, 1), brow, False),
             ("cheek", (-4, -3.5, -5, 1, 2, 3), cheek, False), ("cheek", (3, -3.5, -5, 1, 2, 3), cheek, True),
             ("upper_teeth", (-3, 0, -5.75, 6, 2, 0), teeth, False),
             ("fang", (-2.75, -.5, -5.75, .5, 3, .5), fang, False), ("fang", (2.25, -.5, -5.75, .5, 3, .5), fang, True)),
        part("jaw", "head", (0, 0, -.5), (.6, 0, 0), ("jaw", (-3, 0, -5.5, 6, 3, 6), jaw, False),
             ("chin", (-2, 3, -5.5, 4, 1, 3), chin, False), ("lower_teeth", (-2.5, -2, -5.25, 5, 2, 0), teeth, False)),
    ]
    for i, (x, ln) in enumerate(((-1.5, 4.5), (.5, 7), (1.75, 3.5))):
        P.append(part(f"drool_{i}", "jaw", (x, 3.5, -5.3), (-.35, 0, 0), (f"drool{i}", (-.25, 0, 0, .5, ln, 0), drool, False)))
    # weed hair: strands framing the face (over the outer corners of the eyes), down the sides and the back
    # weed hair: long uneven strands from under the veil, framing the face and falling past her shoulders
    hair_at = [(-4.0, -5.6, 24), (4.0, -5.6, 19), (-4.4, -4.6, 15), (4.4, -4.4, 26), (-4.5, -2.5, 21), (4.5, -2, 17),
               (-4.3, -.5, 25), (4.3, 0, 22), (-2.2, 2.2, 18), (2.2, 2.2, 23)]
    for i, (x, z, ln) in enumerate(hair_at):
        P.append(part(f"hair_{i}", "head", (x, -8.2, z), (.06 if z < -5 else .16, 0, .07 * (1 if x > 0 else -1)),
                      (f"strand{i}", (-.5, 0, -.25, 1, ln, .5), strand, False)))
    for i, (x, ln) in enumerate(((-3, 20), (-1, 25), (1.2, 22), (3.2, 18))):
        P.append(part(f"veil_{i}", "head", (x, -8.5, 2.6), (.25, 0, 0), (f"veil{i}", (-1.5, 0, 0, 3, ln, 0), veil, False)))
    # grave-cloth tongues off her hips, round the sides and back
    for i, (x, z, ry, ln) in enumerate(((-4.2, -1, -1.57, 11), (4.2, 0, 1.57, 12), (-2.5, 3.1, 0, 13), (1.5, 3.1, 0, 10))):
        P.append(part(f"shroud_{i}", "hips", (x, -1, z), (.12 if ry == 0 else 0, ry, .12 if ry else 0),
                      (f"shroud{i}", (-2, 0, 0, 4, ln, 0), shroud, False)))
    for s, n in ((-1, "right"), (1, "left")):
        m = s > 0

        def bx(x, y, z, w, h, d, s=s):
            return (x if s < 0 else -x - w, y, z, w, h, d)
        P += [
            part(f"{n}_arm", "torso", (s * 7, -9.5, 0), (-.75, 0, s * -.12), ("upper_arm", bx(-1.25, -1, -1.25, 2.5, 10, 2.5), arm, m),
                 ("elbow", bx(-1.5, 8.5, -1, 3, 2.5, 3), knob, m)),
            part(f"{n}_forearm", f"{n}_arm", (0, 10, 0), (-.35, 0, 0), ("forearm", bx(-1, 0, -1, 2, 10.5, 2), arm, m),
                 ("wrist", bx(-.75, 10, -.75, 1.5, 1.5, 1.5), knob, m)),
            part(f"{n}_hand", f"{n}_forearm", (0, 11, 0), (0, 0, 0), ("hand", bx(-1.5, 0, -1.25, 3, 2, 2.5), hand, m),
                 ("knuckles", bx(-1.75, 1.5, -1.5, 3.5, 1, 2), knob, m)),
            part(f"{n}_thigh", "hips", (s * 2.5, 1, 0), (0, 0, 0), ("thigh", bx(-1.5, 0, -1.75, 3, 8, 3.5), leg, m),
                 ("knee", bx(-1.25, 7.5, -2, 2.5, 2, 3), knob, m)),
            part(f"{n}_shin", f"{n}_thigh", (0, 9, 0), (0, 0, 0), ("shin", bx(-1, 0, -1, 2, 7, 2), leg, m),
                 ("foot", bx(-1.5, 7, -3.5, 3, 1, 5), foot, m)),
        ]
        for c, cx in enumerate((-1.3, -.45, .45, 1.3)):
            P.append(part(f"{n}_claw_{c}", f"{n}_hand", (s * -cx, 2.2, -.5), (-.5, 0, s * cx * .2), ("finger", (-.5, 0, -.5, 1, 4.5, 1), finger, m)))
            P.append(part(f"{n}_claw_{c}_tip", f"{n}_claw_{c}", (0, 4.3, 0), (-.45, 0, 0), ("claw", (-.25, 0, -.25, .5, 5.5, .5), claw, m)))
    # from Level II the right arm is a tendril (the renderer shows one or the other): ringed segments, a hook at the end
    sizes = [(3.5, 6), (3, 6), (3, 6), (2.5, 5.5), (2, 5), (1.5, 4.5), (1, 4)]
    parent = "torso"
    for i, (w, ln) in enumerate(sizes):
        cubes = [(f"tendril_{i}", (-w / 2, 0, -w / 2, w, ln, w), tendril, False)]
        if i:
            cubes.append((f"ring_{i}", (-w / 2 - .5, -.5, -w / 2 - .5, w + 1, 1, w + 1), ring, False))
        if i == len(sizes) - 1:
            cubes.append(("hook", (-.25, ln - .5, -1.75, .5, 2.5, .5), hook, False))
        P.append(part(f"tendril_{i}", parent, (-7, -9.5, 0) if i == 0 else (0, sizes[i - 1][1] - .5, 0),
                      (-.75 if i == 0 else .22, 0, .12 if i == 0 else 0), *cubes))
        parent = f"tendril_{i}"
    # the throne's back: broken bog-oak boards fanned out like a crown of stakes, splintered to points
    for i, (x, h, rz) in enumerate(((-7.5, 13, -.32), (-5, 16, -.2), (-2.5, 18, -.09), (0, 21, 0), (2.5, 17, .1), (5, 15, .21), (7.5, 12, .33))):
        P.append(part(f"board_{i}", "throne", (x * .8, -27, 6.5), (-.08, 0, rz), (f"board{h}", (-1.25, -h, -1, 2.5, h, 2), board, False)))
        P.append(part(f"board_{i}_tip", f"board_{i}", (0, -h, 0), (0, 0, rz * .4), (f"spike{i % 3}", (-1.25, -4, -1, 2.5, 4, 2), spike, False)))
    for i, (x, ln) in enumerate(((-4.5, 14), (1, 18), (5, 11))):
        P.append(part(f"drape_{i}", "throne", (x, -27, 4.8), (0, 0, 0), (f"drape{i}", (-1.5, 0, 0, 3, ln, 0), drape, False)))
    for s, n in ((-1, "right"), (1, "left")):
        P.append(part(f"{n}_rest", "throne", (s * 8, -14, 0), (0, 0, 0), ("rest", (-1.25, 0, -3.5, 2.5, 2, 9.5), seat, s > 0),
                      ("rest_post", (-1, 2, -3.5, 2, 4, 2), root, s > 0), ("rest_knob", (-1.5, -1, -4.5, 3, 2, 2.5), root, s > 0)))
        P.append(part(f"{n}_root", "throne", (s * 6, -1, -3), (0, s * .5, s * -.3), ("root", (-1.5, -1.5, -6, 3, 3, 7), root, s > 0),
                      ("root_tip", (-1, -1, -9, 2, 2, 3), root, s > 0)))
    return P


def wisp_model():
    def core(q):
        return rgb(EYE[2] if q.face in ("front", "back") else EYE[1])

    def halo(q):
        cx, cy = (q.fw - 1) / 2, (q.fh - 1) / 2
        d = math.hypot(q.i - cx, q.j - cy) / (q.fw / 2)
        if d > 1:
            return None
        return (*rgb(GLOW[3] if d < .45 else GLOW[2] if d < .7 else GLOW[1]), int(255 * (1 - d) ** .7))
    return [part("wisp", None, (0, 20, 0), (0, 0, 0), ("core", (-1, -1, -1, 2, 2, 2), core, False),
                 ("halo_a", (-3, -3, 0, 6, 6, 0), halo, False), ("halo_b", (0, -3, -3, 0, 6, 6), halo, False))]


def lantern_model():
    def post(q):
        return oak(q, .4)

    def cage(q):
        i, j = q.i / K, q.j / K
        edge = i < .5 or j < .5 or i >= q.fw / K - .5 or j >= q.fh / K - .5 or abs(i - q.fw / K / 2) < .25
        if q.face in ("top", "bottom") or edge:
            return ramp(IRON, .35 + light(q) + fine(q) * .25)
        return (*rgb("24382c"), 150)                              # green-black glass

    def flame(q):
        u = q.j / max(1, q.fh - 1)
        w = abs(q.i - (q.fw - 1) / 2) / (q.fw / 2)
        if w > .3 + .7 * u:
            return None
        return rgb(FLAME[2] if w < .35 and u > .4 else FLAME[1] if u > .25 else FLAME[0])
    return [part("lantern", None, (0, 24, 0), (0, 0, 0), ("post", (-1, -26, -1, 2, 26, 2), post, False),
                 ("foot", (-2, -2, -2, 4, 2, 4), root, False), ("cage", (-2.5, -32, -2.5, 5, 6, 5), cage, False),
                 ("cap", (-3, -33, -3, 6, 1, 6), lambda q: ramp(IRON, .5 + light(q)), False),
                 ("finial", (-.5, -35, -.5, 1, 2, 1), lambda q: ramp(IRON, .6), False)),
            part("flame", "lantern", (0, -28, 0), (0, 0, 0), ("flame_a", (-1, -3, 0, 2, 3, 0), flame, False),
                 ("flame_b", (0, -3, -1, 0, 3, 2), flame, False))]


def layer(img, colours):
    """The texels of the skin in these colours, the rest clear."""
    out = Image.new("RGBA", img.size, (0, 0, 0, 0))
    src, dst = img.load(), out.load()
    for y in range(img.height):
        for x in range(img.width):
            c = src[x, y]
            if c[3] and c[:3] in colours:
                dst[x, y] = c
    return out


def without(img, colours, ramp_to):
    """The skin with the Level V veins painted over in plain skin: they only show on her true form."""
    out = img.copy()
    px = out.load()
    for y in range(out.height):
        for x in range(out.width):
            c = px[x, y]
            if c[3] and c[:3] in colours:
                px[x, y] = (*rgb(ramp_to), c[3])
    return out


# ---------------------------------------------------------------- textures beside the model
def jar():
    return zipfile.ZipFile(sorted(glob.glob(str(ROOT / "build/moddev/artifacts/minecraft-patched-*-merged.jar")))[-1])


def recolour(path, fn):
    van = Image.open(io.BytesIO(jar().read(path))).convert("RGBA")
    out = van.copy()
    for y in range(van.height):
        for x in range(van.width):
            r, g, b, a = van.getpixel((x, y))
            if a:
                out.putpixel((x, y), (*fn(x, y, (r + g + b) / 765), a))
    return out


def leech_skin():
    """The vanilla Silverfish sheet as a leech: black-brown rings, a pale-green mouth."""
    return recolour("assets/minecraft/textures/entity/silverfish/silverfish.png",
                    lambda x, y, t: rgb(GLOW[1]) if t > .8 and y < 8 and x < 12 else ramp(LEECH, t * 1.3 + (.15 if y % 2 else 0)))


def egg():
    return recolour("assets/minecraft/textures/item/drowned_spawn_egg.png",
                    lambda x, y, t: rgb(GLOW[2]) if t > .62 else ramp(SKIN, t * 1.4) if t > .3 else ramp(HAIR, t * 2.2))


def mire():
    """32x32, tiling: murky water with scum, swirls and green flecks (drawn translucent)."""
    im = Image.new("RGBA", (32, 32))
    for y in range(32):
        for x in range(32):
            a, b = x / 32 * math.tau, y / 32 * math.tau
            n = (math.sin(a * 2 + math.sin(b) * 1.5) + math.sin(b * 3 + math.cos(a * 2)) + math.sin((a + b) * 1)) / 6 + .5
            t = .2 + n * .55 + (noise(x, y, 31) - .5) * .12
            c = ramp(["101a12", "17241a", "1e2f20", "273c27", "344d2f", "4a6338"], t)
            if noise(x, y, 33) > .975:
                c = rgb(GLOW[1])
            im.putpixel((x, y), (*c, 205))
    return im


# ---------------------------------------------------------------- data
def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def tag_add(path, entry, key):
    text = path.read_text(encoding="utf-8")
    if key in text:
        return
    lines = text.rstrip().splitlines()
    i = max(n for n, ln in enumerate(lines) if ln.strip().startswith(("\"", "{")))
    lines[i] = lines[i].rstrip().rstrip(",") + ","
    lines.insert(i + 1, "    " + entry)
    path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def data():
    n = "drowned_mother_spawn_egg"
    write(A / f"models/item/{n}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"mechanical:item/{n}"}})
    write(A / f"items/{n}.json", {"model": {"type": "minecraft:model", "model": f"mechanical:item/{n}"}})
    tags = D / "mechanical/tags/entity_type"
    tag_add(tags / "hp_boss.json", '{"id": "mechanical:drowned_mother", "required": false}', "drowned_mother")
    tag_add(tags / "bloodless.json", '"mechanical:drowned_mother_wisp"', "drowned_mother_wisp")
    path = A / "lang/en_us.json"
    text = path.read_text(encoding="utf-8")
    lang = json.loads(text)
    new = {"entity.mechanical.drowned_mother": "The Drowned Mother", "entity.mechanical.drowned_mother_leech": "Mire Leech",
           "entity.mechanical.drowned_mother_wisp": "Will-o'-the-Wisp", "entity.mechanical.drowned_mother_lantern": "Drowned Lantern",
           "entity.mechanical.drowned_mother_thrall": "Drowned Thrall", "item.mechanical.drowned_mother_spawn_egg": "Drowned Mother Spawn Egg"}
    add = {k: v for k, v in new.items() if lang.get(k) != v}
    if add:                                                       # appended as text: the file's own escapes stay as they are
        body = text.rstrip().removesuffix("}").rstrip()
        path.write_text(body + "".join(f",\n  {json.dumps(k)}: {json.dumps(v)}" for k, v in add.items()) + "\n}\n", encoding="utf-8")


# ---------------------------------------------------------------- poses for the preview (the Java animation does the same)
SEATED = {"hips": ((0, 7, 2), (0, 0, 0)), "torso": ((0, 0, 0), (.15, 0, 0)), "right_thigh": ((0, 0, 0), (-1.45, .15, 0)),
          "left_thigh": ((0, 0, 0), (-1.45, -.15, 0)), "right_shin": ((0, 0, 0), (1.3, 0, 0)), "left_shin": ((0, 0, 0), (1.3, 0, 0))}


def shown(parts, lv):
    """What the renderer shows at level lv: the throne up to III, the tendril from II."""
    hide = set()
    if lv >= 4:
        hide |= {p["name"] for p in parts if p["name"] == "throne" or p["parent"] in ("throne",) or p["name"].startswith("board_")}
    hide |= {p["name"] for p in parts if p["name"].startswith("tendril_")} if lv < 2 else \
        {p["name"] for p in parts if p["name"].startswith(("right_arm", "right_forearm", "right_hand", "right_claw"))}
    return [p for p in parts if p["name"] not in hide]


if __name__ == "__main__":
    parts = model()
    uv = pack(parts, *SIZE)
    full = paint(parts, uv, SIZE, K)
    VEINS[0] = False
    skin_img = paint(parts, uv, SIZE, K)
    glow = layer(full, GLOW_RGB)
    true = layer(full, GLOW_RGB | VEIN_RGB)
    TEX.mkdir(parents=True, exist_ok=True)
    skin_img.save(TEX / "drowned_mother.png")
    glow.save(TEX / "drowned_mother_glow.png")
    true.save(TEX / "drowned_mother_true.png")
    wisp, lantern = wisp_model(), lantern_model()
    wuv, luv = pack(wisp, *SMALL), pack(lantern, *LSIZE)
    wisp_img = paint(wisp, wuv, SMALL, K)
    wisp_img.save(TEX / "drowned_mother_wisp.png")
    lantern_img = paint(lantern, luv, LSIZE, K)
    lantern_glow = layer(lantern_img, GLOW_RGB)
    lit_parts = [p for p in lantern if p["name"] == "flame"]
    lantern_img.save(TEX / "drowned_mother_lantern.png")
    lantern_glow.save(TEX / "drowned_mother_lantern_glow.png")
    leech_skin().save(TEX / "drowned_mother_leech.png")
    mire().save(TEX / "drowned_mother_mire.png")
    egg().save(A / "textures/item/drowned_mother_spawn_egg.png")
    write_java(ROOT / "src/main/java/com/mechanical/client/ritual/boss/DrownedMotherGeometry.java", "com.mechanical.client.ritual.boss",
               "DrownedMotherGeometry", "scripts/gen_drowned_mother.py",
               [java_method("createBodyLayer", parts, uv, SIZE), java_method("createWispLayer", wisp, wuv, SMALL),
                java_method("createLanternLayer", lantern, luv, LSIZE)])
    data()
    if "--preview" in sys.argv:
        from model_preview import preview
        out = sys.argv[sys.argv.index("--preview") + 1]
        for lv in (1, 2, 4, 5):
            s = skin_img.copy()
            g = glow if lv < 5 else true
            preview(shown(parts, lv), uv, SIZE, s, g, out.replace(".png", f"_{lv}.png"), pose=SEATED if lv < 4 else None, k=K,
                    cell=(420, 520), title=f"Drowned Mother {'I II III IV V'.split()[lv - 1]}")
        preview(lantern, luv, LSIZE, lantern_img, lantern_glow, out.replace(".png", "_lantern.png"), k=K, cell=(260, 360), title="Lantern")
    print("drowned mother ok")
