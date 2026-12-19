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

SKIN = ["161c18", "1f2822", "29342c", "344238", "405044", "4e6050", "60725f", "788a72", "98a88e", "bfcbb0"]
HAIR = ["050706", "0a0e0c", "101713", "17211a", "1f2c22", "2b3b2e"]
VEIL = ["3e4a40", "56625a", "6f7c70", "8b9789", "a6b0a0", "c2cab8"]
BONE = ["2a2620", "4a4536", "6f6a52", "948c70", "b8b092", "d8d1b2", "eee8cc"]
OAK = ["0c0907", "15100c", "1f1711", "2a1f16", "36281c", "463424", "56412d"]
MOSS = ["17210f", "222f15", "2f3f1b", "3f5222", "526a2a", "6a8434"]
LEECH = ["0a0807", "130f0d", "1d1714", "2a211b", "3a2e24", "4e3e30"]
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


def smooth(x, y, z, s):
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
                out += w * noise(ix + dx, iy + dy, iz + dz, s)
    return out


def ramp(r, t):
    return rgb(r[max(0, min(len(r) - 1, int(t * len(r))))])


def light(q, top=.14, bottom=-.18, front=.03):
    return {"top": top, "bottom": bottom, "front": front}.get(q.face, 0)


def fine(q, salt=0):
    return noise(q.X * 2, q.Y * 2, q.Z * 2, salt)


VEINS = [True]


def vein(q):
    """Level V: branching veins (a thin wandering line every few pixels)."""
    if not VEINS[0]:
        return False
    u = q.X * .9 + math.sin(q.Y * .7 + q.Z * .4) * 1.6
    w = q.Y * .5 + math.sin(q.X * .6) * 1.2
    return abs((u + w * .3) % 4.2 - 2.1) < .28 and smooth(q.X, q.Y, q.Z, 3) > .42


# ---------------------------------------------------------------- materials (q: box_paint's texel)
def skin(q, base=.46, veins=True):
    t = base + light(q) + (smooth(q.X, q.Y, q.Z, 4) - .5) * .24 + (fine(q) - .5) * .04
    if q.face in ("left", "right", "front", "back") and noise(math.floor(q.X * 2), math.floor(q.Z * 2), 7) > .82:
        t -= .08                                                  # dark wet runnels down her
    if fine(q, 3) > .985:
        t += .3                                                   # pale glints of wet skin
    if veins and vein(q):
        return rgb(VEIN[1] if fine(q, 5) > .5 else VEIN[0])
    return ramp(SKIN, t)


def chest(q):
    if q.face in ("front", "left", "right") and q.Y > -2:
        rib = (q.y - q.box[1]) % 2
        if rib < .5 and abs(q.X) > 1:
            return ramp(SKIN, .66 + light(q))                     # ribs under the skin
        if rib < 1:
            return ramp(SKIN, .3)
    if q.face == "back" and abs(q.X) < 1 and int(math.floor(q.Y)) % 2 == 0:
        return ramp(SKIN, .7)                                     # spine knobs
    return skin(q, .48)


def belly(q):
    """Pale and stretched; split by glowing cracks; dark veins."""
    t = .56 + light(q, .1, -.22) + (smooth(q.X, q.Y, q.Z, 2) - .5) * .18
    if q.face != "top":
        wave = q.Y * 2 + 2.6 * math.sin(q.X * 1.1 + q.Z * .7)
        if abs(wave % 5 - 2.5) < .5 and smooth(q.X, q.Y + 9, q.Z, 2.2) > .38:
            return rgb(GLOW[3] if abs(wave % 5 - 2.5) < .2 else GLOW[2])
        if abs(wave % 5 - 2.5) < 1:
            return ramp(SKIN, .24)                                # the crack's dark lips
    if vein(q):
        return rgb(VEIN[0])
    if fine(q, 9) > .9:
        return ramp(SKIN, .3)
    return ramp(SKIN, t)


def pelvis(q):
    return skin(q, .38)


def skull(q):
    x, yy, z = abs(q.x), q.y - q.box[1], q.z - q.box[2]          # yy down from the crown, z back from the face
    if q.face == "front":
        top = 3.5 + max(0, 2.4 - x) * .45                         # slanted down to the middle: a glare
        if top <= yy < 5 and 1 <= x < 4.2:
            return rgb(EYE[2] if top + .5 <= yy < 4.5 and 1.5 <= x < 3.5 else EYE[1] if yy < 4.5 else EYE[0])
        if 2.5 <= yy < 6 and x < 4.7:
            return rgb("050705")                                  # deep sockets
        if yy >= 8:
            return ramp(SKIN, .16)                                # the upper lip, drawn back
        if yy >= 6:
            return ramp(SKIN, .3 if int(x * 2) % 3 else .14)      # a sunken, creased face, no nose
        if yy < 2.5:
            return ramp(SKIN, .4 + (fine(q) - .5) * .1 - (.12 if int(yy * 2) % 2 else 0))   # a furrowed brow
        return skin(q, .38, False)
    if q.face == "bottom":
        if z < 5:
            return rgb(GLOW[1] if z > 2.5 else GLOW[0])           # down her throat: green light
        return ramp(SKIN, .2)
    if q.face in ("left", "right") and 2.5 <= yy < 5 and z < 2:
        return ramp(SKIN, .25)                                    # sunken temples
    return skin(q, .44, False)


def brow(q):
    return ramp(SKIN, {"top": .45, "bottom": .06}.get(q.face, .26) + (fine(q) - .5) * .1)


def jaw(q):
    z = q.z - q.box[2]
    if q.face == "top":
        return rgb(GLOW[2] if z < 3 else GLOW[1] if z < 5 else GLOW[0])
    if q.face == "front":
        return ramp(SKIN, .4 - .06 * (q.y - q.box[1]))
    return skin(q, .4, False)


def teeth(q):
    """A row of jagged points: hanging (upper) or standing (lower); some long, some broken."""
    i = math.floor((q.x - q.box[0]) * 2)
    down = q.j if q.key == "upper_teeth" else q.fh - 1 - q.j
    long = (1.5 + noise(i, 3) * 2.5) if i % 2 == 0 and noise(i, 6) > .15 else 0
    if down >= long:
        return None
    return ramp(BONE, .72 - .12 * down - .12 * noise(i, 5))


def fang(q):
    u = (q.y - q.box[1]) / q.box[4]
    return ramp(BONE, .5 + .45 * (u if q.key.startswith("up") else 1 - u))


def drool(q):
    """Green drool: thick at the lip, thinning, a drop at the end."""
    u = q.j / max(1, q.fh - 1)
    if .7 < u < .85:
        return None                                               # a drop about to fall
    return rgb(GLOW[3] if u >= .85 else GLOW[1] if u < .5 else GLOW[2])


def hair(q):
    t = .45 + light(q, .15, -.2) + (noise(math.floor(q.x * 2), math.floor(q.z * 2), q.key) - .5) * .4
    if fine(q, 11) > .93:
        t += .35                                                  # wet sheen
    return ramp(HAIR, t)


def strand(q):
    """A strand of weed hair: ragged, thinner at the end (no alpha: a whole strand reads as hair at a distance)."""
    t = .4 + light(q) + (noise(q.j // 2, q.key, q.face) - .5) * .4
    if q.j >= q.fh - 2 and noise(q.i, q.key) > .5:
        return None
    if noise(q.j, q.i, q.key, 2) > .97:
        return ramp(MOSS, .4)                                     # a bit of weed caught in it
    return ramp(HAIR, t)


def veil(q):
    """The pale torn veil down her back: folds, stains, a ragged hem and moth holes."""
    col = math.floor((q.x - q.box[0]) * 2 + (q.z - q.box[2]) * 2)
    hem = q.fh - 1 - q.j
    if hem < 2 + noise(col, q.key) * 7 or noise(col // 2, q.j // 3, q.key) > .94:
        return None
    t = .55 + (.15 if col % 3 == 0 else -.08 if col % 3 == 2 else 0) - .35 * (q.j / q.fh) * (noise(col, 9) * .6 + .4)
    if noise(col // 2, q.j // 4, 4) > .85:
        t -= .25                                                  # mire stains
    return ramp(VEIL, t)


def arm(q):
    t = .36 + light(q) + (smooth(q.X, q.Y, q.Z, 2) - .5) * .2
    if int(math.floor(q.y - q.box[1])) in (0, q.box[4] - 1) and q.face != "top":
        t -= .1                                                   # joints
    if vein(q):
        return rgb(VEIN[0])
    return ramp(SKIN, t)


def hand(q):
    return ramp(SKIN, .26 + light(q) + (fine(q) - .5) * .1)


def claw(q):
    u = (q.y - q.box[1]) / q.box[4]
    return ramp(BONE, .25 + .65 * u + (.08 if q.face == "front" else 0))


def tendril(q):
    """Dark back, a pale underside with sucker rings; the tip's suckers glow."""
    t = .28 + light(q) + (smooth(q.X, q.Y, q.Z, 2) - .5) * .2
    tip = q.key in ("tendril_5", "tendril_6")
    if q.face in ("front", "bottom"):
        a, b = (q.x - q.box[0]) % 1.5, (q.y - q.box[1]) % 1.5
        if .25 <= a < 1.25 and .25 <= b < 1.25:
            if .5 <= a < 1 and .5 <= b < 1:
                return rgb(GLOW[2]) if tip else ramp(SKIN, .12)
            return ramp(SKIN, .78)
        t += .2
    if vein(q):
        return rgb(VEIN[1])
    return ramp(SKIN, t)


def leg(q):
    return skin(q, .32)


def foot(q):
    if q.face == "front" and int(math.floor((q.x - q.box[0]) * 2)) % 2 == 1:
        return ramp(BONE, .3)                                     # toe claws
    return ramp(SKIN, .2 + light(q))


def leech(q):
    t = .45 + light(q, .2, -.2) + (.2 if int(math.floor((q.y - q.box[1]) * 2)) % 2 else 0)
    if q.face == "bottom" and q.j <= 1:
        return rgb(GLOW[1])
    if fine(q, 13) > .9:
        t += .3
    return ramp(LEECH, t)


def oak(q, base=.45, along="y"):
    a = {"y": q.x + q.z, "x": q.y + q.z, "z": q.x + q.y}[along]
    t = base + light(q, .12, -.25) + (noise(math.floor(a * 2), 21) - .5) * .25 + (smooth(q.X, q.Y, q.Z, 1.5) - .5) * .15
    if noise(math.floor(a * 2), 22) > .9:
        t -= .25                                                  # cracks in the grain
    if q.face == "top" and smooth(q.X, q.Y, q.Z, 2) > .45 or q.Y > 21 and smooth(q.X, q.Y, q.Z, 1.5) > .5:
        return ramp(MOSS, .3 + fine(q) * .5)                      # moss on tops and low down
    if fine(q, 23) > .997:
        return rgb(GLOW[3])                                       # a fleck of glowing fungus
    return ramp(OAK, t)


def seat(q):
    return oak(q, .5, "z" if q.face in ("top", "bottom") else "x")


def board(q):
    """A broken board of the throne's back: a jagged point at the top."""
    i = q.x - q.box[0] + q.z - q.box[2]
    from_top = q.j if q.face not in ("top", "bottom") else 9
    if q.face not in ("top", "bottom") and from_top < 1.5 * K * abs(i - q.box[3] * .5) + noise(q.key, q.face) * 2:
        return None
    return oak(q, .4)


def root(q):
    return oak(q, .35, "x")


# ---------------------------------------------------------------- the model (pixels, y down, facing -z)
def part(name, parent, pivot, rot, *cubes):
    return _part(name, parent, list(pivot), list(rot), [{"key": k, "box": list(b), "mirror": m, "mat": mat} for k, b, mat, m in cubes])


def model():
    P = [
        part("throne", None, (0, 24, 2), (0, 0, 0),
             ("seat", (-7, -10, -3, 14, 3, 9), seat, False), ("trunk", (-6, -7, -2, 12, 7, 7), root, False),
             ("back", (-8, -34, 5, 16, 24, 3), oak, False)),
        part("hips", None, (0, 6, 1), (0, 0, 0), ("pelvis", (-4, -3, -3, 8, 4, 6), pelvis, False)),
        part("belly", "hips", (0, -2, -2), (.12, 0, 0), ("belly", (-4.5, -5, -5, 9, 8, 7), belly, False),
             ("leech", (1, -2, -5.5, 2, 3, 1), leech, False), ("leech", (-3.5, 0, -5.5, 2, 3, 1), leech, False)),
        part("torso", "hips", (0, -2.5, .5), (.55, 0, 0), ("chest", (-5, -10, -3, 10, 10, 7), chest, False),
             ("shoulders", (-6, -10.5, -2.5, 12, 3, 5), chest, False), ("leech", (-4, -7, -3.5, 2, 3, 1), leech, False)),
        part("head", "torso", (0, -10, -1.5), (-.5, 0, 0), ("skull", (-5, -9, -7.5, 10, 9, 9), skull, False),
             ("brow", (-5, -6.5, -8, 10, 1.5, 1.5), brow, False), ("cap", (-5.5, -9.5, -8, 11, 1.5, 10), hair, False),
             ("upper_teeth", (-4, 0, -7, 8, 2, 0), teeth, False)),
        part("jaw", "head", (0, 0, -.5), (.75, 0, 0), ("jaw", (-4.5, 0, -7, 9, 3.5, 8), jaw, False),
             ("lower_teeth", (-4, -2, -6.5, 8, 2, 0), teeth, False)),
    ]
    for i, (x, ln) in enumerate(((-2, 4.5), (.5, 7), (2.5, 3.5))):
        P.append(part(f"drool_{i}", "jaw", (x, 3.5, -6.5), (-.35, 0, 0), (f"drool{i}", (-.25, 0, 0, .5, ln, 0), drool, False)))
    # weed hair: strands framing the face, down the sides and the back
    hair_at = [(-5.2, -7.4, 18), (5.2, -7.4, 16), (-4.5, -7.9, 11), (4.5, -7.9, 13), (-5.6, -4, 15), (5.6, -3.5, 17), (-5.6, -.5, 12),
               (5.6, 0, 13), (-2.5, 2, 11), (2, 2, 12)]
    for i, (x, z, ln) in enumerate(hair_at):
        P.append(part(f"hair_{i}", "head", (x, -8.8, z), (.05 if z < -6 else .12, 0, .05 * (1 if x > 0 else -1)),
                      (f"strand{i}", (-.5, 0, -.5, 1, ln, 1), strand, False)))
    for i, (x, ln) in enumerate(((-3.5, 18), (-1, 23), (1.5, 21), (3.8, 17))):
        P.append(part(f"veil_{i}", "head", (x, -8.5, 1.8), (.22, 0, 0), (f"veil{i}", (-1.5, 0, 0, 3, ln, 0), veil, False)))
    for s, n in ((-1, "right"), (1, "left")):
        m = s > 0

        def bx(x, y, z, w, h, d, s=s):
            return (x if s < 0 else -x - w, y, z, w, h, d)
        P += [
            part(f"{n}_arm", "torso", (s * 6, -9, 0), (-.75, 0, s * -.12), ("upper_arm", bx(-1, -1, -1, 2, 11, 2), arm, m)),
            part(f"{n}_forearm", f"{n}_arm", (0, 10, 0), (-.35, 0, 0), ("forearm", bx(-1, 0, -1, 2, 11, 2), arm, m)),
            part(f"{n}_hand", f"{n}_forearm", (0, 10.5, 0), (0, 0, 0), ("hand", bx(-1.5, 0, -1.5, 3, 2, 3), hand, m)),
            part(f"{n}_thigh", "hips", (s * 2.5, 1, 0), (0, 0, 0), ("thigh", bx(-1.5, 0, -1.5, 3, 9, 3), leg, m)),
            part(f"{n}_shin", f"{n}_thigh", (0, 9, 0), (0, 0, 0), ("shin", bx(-1.25, 0, -1.25, 2.5, 7, 2.5), leg, m),
                 ("foot", bx(-1.5, 7, -3, 3, 1, 4), foot, m)),
        ]
        for c, cx in enumerate((-1, 0, 1)):
            P.append(part(f"{n}_claw_{c}", f"{n}_hand", (s * -cx * 1.1, 1.5, -1), (-.45, 0, s * cx * .22), ("claw", (-.25, 0, -.25, .5, 8, .5), claw, m)))
    # from Level II the right arm is a tendril (the renderer shows one or the other)
    sizes = [(3, 6), (3, 6), (2.5, 6), (2, 5), (2, 5), (1.5, 4), (1, 4)]
    parent = "torso"
    for i, (w, ln) in enumerate(sizes):
        P.append(part(f"tendril_{i}", parent, (-6, -9, 0) if i == 0 else (0, sizes[i - 1][1] - .5, 0), (-.75 if i == 0 else .22, 0, .12 if i == 0 else 0),
                      (f"tendril_{i}", (-w / 2, 0, -w / 2, w, ln, w), tendril, False)))
        parent = f"tendril_{i}"
    for i, (x, h, rz) in enumerate(((-7, 12, -.14), (-4.5, 9, .08), (-1.5, 12, -.05), (1.5, 9, .1), (4.5, 12, -.08), (7, 7, .16))):
        P.append(part(f"board_{i}", "throne", (x, -33, 6.5), (0, 0, rz), (f"board{h}", (-1, -h, -1, 2, h, 2), board, False)))
    for s, n in ((-1, "right"), (1, "left")):
        P.append(part(f"{n}_rest", "throne", (s * 8, -14, 0), (0, 0, 0), ("rest", (-1, 0, -3, 2, 2, 9), seat, s > 0),
                      ("rest_post", (-1, 2, -3, 2, 4, 2), root, s > 0)))
        P.append(part(f"{n}_root", "throne", (s * 6, -1, -3), (0, s * .5, s * -.3), ("root", (-1.5, -1.5, -5, 3, 3, 6), root, s > 0)))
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
