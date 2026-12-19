"""The Rootmother (ritual.boss.Rootmother, docs/ritual-circles-plan.md "Forest: The Rootmother"): model geometry (Java) and
skins for her, her Lashing Roots and snares, the Root-Hearts of her Bloom, her Thorn Spirits and Thornwardens; the Blighted
Root Wall block, the spawn egg, the hp_boss tag and lang.

Look (the approved mockup): a rotten tree-mother. Bark body with deep grooves, blight and moss; a hollow chest where a
glowing heartwood core shows behind bark ribs; a pale carved mask with glowing eye-holes and splinter teeth; a dead antler
crown with sparks at the tips; root hair; a root skirt on Levels I-III (bound by roots), root legs on IV-V. Glow:
yellow-green (the blight), amber at Level V (rootmother_bloom*.png).

Run: python scripts/gen_rootmother.py [--preview out.png]  (needs the merged Minecraft jar for the egg)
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
from box_paint import java_method, paint, write_java  # noqa: E402
from critter_paint import cube, pack, part           # noqa: E402

ROOT = HERE.parent
A = ROOT / "src/main/resources/assets/mechanical"
D = ROOT / "src/main/resources/data"
TEX = A / "textures/entity/ritual"
K = 2  # two texels a pixel: she is drawn 1.4 to 2.6 times as big

BARK = ["120c08", "1e150e", "2c1f14", "3c2b1c", "4e3925", "634a30", "7a5d3e", "93744f"]
ROT = ["1c2212", "26301a", "334222", "445628"]
MOSS = ["17280b", "213a10", "2f5214", "3f6c18", "56892a", "74a83a"]
MASK = ["2e2a22", "4a4436", "6a6250", "8a816a", "a39a80", "b9b096"]
GREEN = ["2a4206", "557c0c", "8ab814", "c4ec30", "e8ff8a", "fbffe0"]
AMBER = ["4a2004", "8c4808", "d47c12", "ffb43a", "ffe08a", "fff6dc"]
DEAD = ["2a2620", "433c32", "5e5546", "7c715e", "9c9078"]


def rgb(h):
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def noise(*v):
    n = 0x9e3779b9
    for a in v:
        n = ((n ^ (int(math.floor(a)) & 0xffffffff)) * 0x01000193) & 0xffffffff
        n ^= n >> 15
        n = (n * 0x85ebca6b) & 0xffffffff
        n ^= n >> 13
    return (n & 1023) / 1023


def ramp(r, t):
    return rgb(r[max(0, min(len(r) - 1, int(t * len(r))))])


def mix(a, b, t):
    return tuple(round(x + (y - x) * t) for x, y in zip(a, b))


def light(q):
    return {"top": .1, "bottom": -.14}.get(q.face, 0)


def across(q):
    """The coordinate across the face (texels), so grooves run down every side."""
    return {"front": q.X, "back": -q.X, "left": q.Z, "right": -q.Z}.get(q.face, q.X + q.Z) * K


# ---------------------------------------------------------------- materials: each returns (skin, glow or None)
def bark(q, twist=0.0, blight=True, veins=True, salt=0):
    u, v = across(q), q.Y * K
    w = u + twist * v + 1.6 * math.sin(v * .11 + u * .07 + salt) + (noise(u // 2, v // 6, salt) - .5) * 1.4
    g = (w % 5) / 5
    t = .48 + .2 * math.sin(g * math.pi) + light(q) + (noise(u, v, 3 + salt) - .5) * .12
    groove = g < .2
    if groove:
        t = .08 + (noise(u, v // 3, salt) * .08)
    if q.face == "top":
        t = .5 + (noise(q.X * K, q.Z * K, salt) - .5) * .3
    c = ramp(BARK, t)
    if blight and noise(q.X * K // 5, q.Y * K // 5, q.Z * K // 5, 11 + salt) > .8:
        c = mix(c, ramp(ROT, t * 1.3), .45)
    if q.face == "top" and noise(q.X * K // 2, q.Z * K // 2, 5 + salt) > .45:
        c = ramp(MOSS, .3 + noise(q.X * K, q.Z * K, 9) * .5)
    glow = None
    if veins and groove and q.face != "top" and noise(u // 2, v // 5, 21 + salt) > .76:
        c = ramp(GREEN, .25)
        glow = ramp(GREEN, .5 + noise(u, v, 4) * .3)
    return c, glow


def root_mat(twist=.55, salt=0, veins=False):
    def m(q):
        c, g = bark(q, twist, salt=salt, veins=veins)
        if q.face == "bottom":
            c = mix(c, rgb("2a1e12"), .5)                       # soil on the underside
        return c, g
    return m


def body(q):
    return bark(q)


def chest_wall(q):
    c, g = bark(q, salt=1)
    if q.face == "front" or (q.face in ("left", "right") and q.key == "wall" and q.i * 1.0 / q.fw < .25):
        c = mix(c, ramp(BARK, .05), .35)                       # the lip of the hollow
    return c, g


def cavity(q):
    """The back wall of the hollow: dark wood lit green from the core."""
    if q.face == "front":
        r = math.hypot(q.X, (q.Y - 5) * .8)
        t = max(0, 1 - r / 6)
        c = mix(ramp(BARK, .05), ramp(GREEN, .2), t * .8)
        return c, (tuple(int(v * t * .5) for v in rgb(GREEN[2])) if t > .25 else None)
    return bark(q, salt=2)


def core(q):
    """The heartwood: rings round a burning middle, with a carved spiral sigil (the mockup's rune) over it."""
    cx, cy = q.X, q.Y - 5.0
    r = math.hypot(cx * 1.1, cy)
    ring = (r * K) % 2.2 < .9
    t = max(0, 1 - r / 3.4)
    c = ramp(GREEN, .45 + t * .55 - (.15 if ring else 0))
    a = math.atan2(cy, cx)
    spiral = abs(((r * 1.4 - a / math.pi * 1.2) % 2.0) - 1.0) < .28 and r < 2.6 and q.face == "front"
    if spiral:
        c = ramp(GREEN, .32)
        return c, ramp(GREEN, .5)
    return c, c


def rib(q):
    t = .62 + light(q) + (noise(q.X * K, q.Y * K, 7) - .5) * .12 - (.12 if (q.X * K) % 4 < 1 else 0)
    c = ramp(BARK, t)
    if q.face == "bottom":
        return ramp(GREEN, .3), ramp(GREEN, .45)                  # lit from the core below
    return c, None


def skull(q):
    if q.face == "top":
        return moss(q)
    return bark(q, salt=4, veins=False)


def moss(q):
    t = .35 + noise(q.X * K, q.Z * K, q.Y * K, 9) * .5 + light(q)
    c = ramp(MOSS, t)
    if noise(q.X * K, q.Z * K, q.Y * K, 31) > .93:
        return ramp(GREEN, .8), ramp(GREEN, .8)                   # spores ready to burst
    if q.face != "top" and q.j > q.fh * .55:
        c = ramp(BARK, .3)
    return c, None


EYE_L = {(5, 3), (5, 4), (6, 2), (6, 3), (6, 4), (7, 2), (7, 3), (7, 4), (8, 3)}     # (row, column) on the mask, left eye


def mask(q):
    """The carved face, 12 x 16 texels: a pale, dirty bark mask. Deep slanted eye-holes dark to the back with a small ember
    low in each, rot weeping from them, a split down the middle (no nose), and a jagged gash of splinter teeth."""
    if q.face != "front":
        return ramp(MASK, .3 + light(q) + (noise(q.X * K, q.Y * K, 2) - .5) * .1), None
    i, j = q.i, q.j
    m = min(i, 11 - i)                                           # mirrored column: 0 at the edge, 5 in the middle
    left = i < 6
    grain = .12 * math.sin(i * 1.7 + j * .3) + (noise(i, j // 3, 8) - .5) * .16
    t = .62 + grain - .2 * (m == 0) - .1 * (j > 12)
    c = ramp(MASK, t)
    # eye-holes: slanted down toward the middle (a scowl), rows 4-8
    socket = {(4, 1), (4, 2), (5, 1), (5, 2), (5, 3), (6, 1), (6, 2), (6, 3), (6, 4), (7, 2), (7, 3), (7, 4), (8, 3)}
    if (j, m) in socket:
        if (j, m) in {(7, 3), (6, 3)}:
            g = ramp(GREEN, .82 if (j, m) == (7, 3) else .55)
            return g, g                                          # the ember deep inside
        return rgb("080604"), None
    if (j, m) in {(3, 1), (3, 2), (3, 3), (4, 3), (5, 4)}:
        return ramp(MASK, .18), None                             # the heavy carved brow over the holes
    if (j, m) in {(9, 3), (10, 3), (11, 2), (9, 2)} and noise(i, j, 33) > .3:
        return ramp(ROT, .5), None                               # rot weeping from the eyes
    if m == 5 and (j < 10 or (j < 11 and left)):
        return ramp(MASK, .12 if j % 3 else .22), None           # the split down the mask
    # the gash: rows 11-15, upper splinters hanging at uneven lengths, lower ones standing
    if j >= 11 and m >= 1:
        upper = {0: 1, 1: 3, 2: 1, 3: 2, 4: 4, 5: 1}[m]          # how far each upper splinter hangs
        lower = {0: 1, 1: 2, 2: 1, 3: 3, 4: 1, 5: 2}[m]
        jj = j - 11
        if (jj < upper and (i + (0 if left else 1)) % 2 == 0) or (4 - jj < lower and (i + (1 if left else 0)) % 2 == 0):
            return ramp(MASK, .8 - .1 * jj), None
        return rgb("060403"), None
    if left and abs((i - 1) - (j - 8) * .45) < .5 and 8 <= j <= 11:
        return ramp(MASK, .12), None                             # a deep crack down the cheek
    if noise(i, j, 71) > .9:
        c = ramp(ROT, .6)                                        # blight spots
    return c, None


def beard(q):
    """Moss and root-threads hanging from the chin."""
    col = q.i
    if col % 2 == 1 and noise(col, 5) > .35:
        return None
    if q.j > q.fh * (.35 + .65 * noise(col, 61)):
        return None
    return (ramp(MOSS, .2 + .3 * noise(col, q.j // 3)) if noise(col, 7) > .4 else ramp(BARK, .25)), None


def jaw(q):
    if q.face == "front":
        i, j = q.i, q.j
        if j <= 1 and i % 2 == 1:
            return ramp(MASK, .82), None                          # lower splinter teeth
        if j <= 1:
            return rgb("0c0a04"), None
        return ramp(MASK, .62 + (noise(i, j, 5) - .5) * .1), None
    if q.face == "top":
        return rgb("0c0a04"), ramp(GREEN, .1)
    return ramp(MASK, .45 + light(q)), None


def hair(q):
    """Root strands hanging in a curtain, each its own length; some end in a spore."""
    col = q.i
    if col % 3 == 2 and noise(col, 4) > .3:
        return None
    length = q.fh * (.45 + .55 * noise(col // 1, 77))
    if q.j > length:
        return None
    if q.j > length - 1 and noise(col, 13) > .7:
        return ramp(GREEN, .7), ramp(GREEN, .7)
    t = .25 + .25 * noise(col, q.j // 4, 3) - .1 * (q.j / q.fh)
    c = ramp(BARK, t)
    if noise(col, q.j // 5, 6) > .8:
        c = ramp(MOSS, .3)
    return c, None


def antler(q):
    """Dead pale-grey wood, darker at the root; the last texels of a tip smoulder."""
    u = 1 - (q.Y - (-40)) / 40
    t = .35 + .35 * (q.y - q.box[1] < q.box[4] * .5) + light(q) + (noise(q.x * K, q.y * K, q.z * K, 3) - .5) * .15
    return ramp(DEAD, t), None


def antler_tip(q):
    if q.y - q.box[1] < .5:
        c = ramp(GREEN, .62)
        return c, c
    return antler(q)


def arm(q):
    return bark(q, twist=.4, salt=5)


def finger(q):
    if q.y - q.box[1] > q.box[4] - .6:
        return ramp(DEAD, .8), None
    return bark(q, twist=.6, salt=6, veins=False)


def claw(q):
    t = (q.y - q.box[1]) / q.box[4]
    return ramp(DEAD, .45 + .5 * t + light(q)), None


def band(q):
    """A binding root: lighter, twisted in diagonal grooves."""
    u, v = across(q), q.Y * K
    g = ((u + v * 1.2) % 4) / 4
    t = .55 + .2 * math.sin(g * math.pi) + light(q) if g > .22 else .15
    return ramp(BARK, t), None


def tatter(q):
    col = q.i
    if col % 2 == 1 and noise(col, 3) > .4:
        return None
    if q.j > q.fh * (.4 + .6 * noise(col, 91)):
        return None
    return ramp(BARK, .2 + .3 * noise(col, q.j // 3, 2)), None


# ---------------------------------------------------------------- her model (pixels, y down, ground at 24, facing -z)
def P(name, parent, pivot, rot, *cubes):
    return part(name, parent, list(pivot), list(rot), [cube(k, *b, mat=m, mirror=mi) for k, b, m, mi in cubes])


def mother():
    S = [
        P("body", None, (0, 14, 0), (0, 0, 0), ("waist", (-4.5, -3, -3.5, 9, 6, 7), body, False)),
        P("chest", "body", (0, -3, .5), (.08, 0, 0),
          ("back", (-6, -11, 0, 12, 11, 4), cavity, False),
          ("sill", (-4, -2.5, -4, 8, 2.5, 4), chest_wall, False),
          ("yoke", (-7, -13.5, -4.5, 14, 3, 9), chest_wall, False),
          ("core", (-3, -9.5, -2, 6, 7, 2.5), core, False)),
        P("left_wall", "chest", (4, 0, 0), (0, 0, 0), ("wall", (0, -11, -4.5, 2, 11, 4.5), chest_wall, False)),
        P("right_wall", "chest", (-4, 0, 0), (0, 0, 0), ("wall", (-2, -11, -4.5, 2, 11, 4.5), chest_wall, True)),
        P("neck", "chest", (0, -13, -.5), (0, 0, 0), ("neck", (-2, -2, -2, 4, 2, 4), body, False)),
        P("head", "neck", (0, -1.5, -.5), (0, 0, 0),
          ("skull", (-3.5, -9.5, -3, 7, 10, 6), skull, False),
          ("cap", (-4, -10.5, -3.5, 8, 1.5, 7), moss, False),
          ("mask", (-3, -8.5, -4, 6, 8, 1), mask, False),
          ("back_hair", (-3.5, -9, 3.1, 7, 16, 0), hair, False)),
        P("jaw", "head", (0, -.5, -3), (0, 0, 0), ("jaw", (-2.5, 0, -1.2, 5, 1.5, 1.5), jaw, False),
          ("beard", (-2.5, 1.5, -1.3, 5, 5, 0), beard, False)),
        P("left_hair", "head", (3.6, -9, -1), (0, -.45, -.1), ("side_hair", (0, 0, -3, 0, 15, 6), hair, False)),
        P("right_hair", "head", (-3.6, -9, -1), (0, .45, .1), ("side_hair", (0, 0, -3, 0, 15, 6), hair, True)),
        P("skirt", "body", (0, 3, 0), (0, 0, 0), ("flare", (-5.5, 0, -4.5, 11, 4, 9), root_mat(.2, 3, True), False)),
        P("bind", "body", (0, 0, 0), (0, 0, 0), ("band", (-5, -1.5, -4, 10, 1.5, 8), band, False)),
        P("bind2", "body", (0, 1.5, 0), (0, 0, .12), ("band2", (-5, -1, -4, 10, 1, 8), band, False)),
        P("tatters", "body", (0, 3, 0), (0, 0, 0),
          ("tatter_f", (-4.5, 0, -3.6, 9, 3.5, 0), tatter, False),
          ("tatter_b", (-4.5, 0, 3.6, 9, 3.5, 0), tatter, False)),
    ]
    # the root skirt: nine roots splaying out to the ground, two pieces each
    for n in range(9):
        a = n / 9 * math.tau + .3
        dx, dz = math.sin(a), math.cos(a)
        ln = 5.5
        S.append(P(f"root_{n}", "skirt", (dx * 3.5, 2, dz * 3), (1.0, a, 0),
                   (f"root_up", (-1.5, 0, -1.5, 3, 5, 3), root_mat(.5, n), False)))
        S.append(P(f"root_{n}_low", f"root_{n}", (0, 4.5, 0), (.45, 0, 0),
                   (f"root_low", (-1, 0, -1, 2, ln, 2), root_mat(.6, n), False)))
    for s, side in ((1, "left"), (-1, "right")):
        m = s < 0

        def bx(x, y, z, w, h, d):
            return (x if s > 0 else -x - w, y, z, w, h, d)
        S += [
            P(f"{side}_arm", "chest", (s * 7, -11, -1), (-.1, 0, s * -.22),
              ("arm", bx(-1.5, -1.5, -1.5, 3, 10, 3), arm, m),
              ("shoulder", bx(-2.5, -2.5, -2.5, 4.5, 3.5, 5), arm, m)),
            P(f"{side}_arm_band", f"{side}_arm", (0, 3, 0), (0, 0, s * .15), ("arm_band", bx(-2, 0, -2, 4, 1.5, 4), band, m)),
            P(f"{side}_forearm", f"{side}_arm", (0, 9, 0), (-.35, 0, s * .1),
              ("forearm", bx(-1, 0, -1, 2, 9, 2.5), arm, m)),
            P(f"{side}_hand", f"{side}_forearm", (0, 8.5, .2), (0, 0, 0),
              ("palm", bx(-1.5, 0, -1.5, 3, 2, 3), arm, m)),
            P(f"{side}_antler", "head", (s * 2.2, -10, .5), (-.1, 0, s * .55),
              ("beam", (-.5, -6, -.5, 1.5, 6, 1.5), antler, m)),
            P(f"{side}_antler_2", f"{side}_antler", (0, -5.5, 0), (0, 0, s * -.35),
              ("beam2", (-.5, -6, -.5, 1, 6, 1), antler, m)),
            P(f"{side}_antler_3", f"{side}_antler_2", (0, -5.5, 0), (.1, 0, s * .3),
              ("beam3", (-.5, -4, -.5, 1, 4, 1), antler_tip, m)),
            P(f"{side}_tine", f"{side}_antler", (0, -3, 0), (-.5, 0, s * .9),
              ("tine", (-.5, -3.5, -.5, 1, 3.5, 1), antler_tip, m)),
            P(f"{side}_tine_2", f"{side}_antler_2", (0, -3, 0), (.6, 0, s * -.7),
              ("tine2", (-.5, -3, -.5, 1, 3, 1), antler_tip, m)),
            P(f"{side}_tine_3", f"{side}_antler_2", (0, -1, 0), (0, 0, s * 1.0),
              ("tine3", (-.5, -2.5, -.5, 1, 2.5, 1), antler_tip, m)),
            # root legs (Levels IV-V)
            P(f"{side}_leg", "body", (s * 2.5, 3, 0), (0, 0, s * -.2),
              ("thigh", bx(-2, 0, -2, 4, 4.5, 4), root_mat(.7, 7), m)),
            P(f"{side}_shin", f"{side}_leg", (0, 4, 0), (0, 0, s * .16),
              ("shin", bx(-1.5, 0, -1.5, 3, 4.5, 3), root_mat(.8, 8), m)),
        ]
        for r in range(3):  # bark ribs over the hollow, sloping down to the middle like a cage
            S.append(P(f"{side}_rib_{r}", "chest", (s * 4.2, -10 + r * 2.6, -4), (0, s * .12, s * -.3),
                       ("rib", bx(-4.5, 0, -.5, 4.5, 1, 1), rib, m)))
        for f in range(3):  # three root fingers, splayed
            fa = (f - 1) * .45
            S.append(P(f"{side}_finger_{f}", f"{side}_hand", (s * (f - 1) * .9, 1.5, -.8 + abs(f - 1) * .6), (-.25 + abs(f - 1) * .1, 0, s * fa),
                       (f"finger", (-.5, 0, -.5, 1, 4.5, 1), finger, m)))
            S.append(P(f"{side}_finger_{f}_tip", f"{side}_finger_{f}", (0, 4.2, 0), (-.5, 0, 0),
                       ("claw", (-.5, 0, -.5, 1, 3, 1), claw, m)))
        for t in range(3):  # root toes
            ta = (t - 1) * .7
            S.append(P(f"{side}_toe_{t}", f"{side}_shin", (s * (t - 1) * .6, 4, 0), (1.35, ta + (3.14 if t == 3 else 0), 0),
                       ("toe", (-.5, 0, -.5, 1, 3.5, 1), root_mat(.4, 9), m)))
        S.append(P(f"{side}_heel", f"{side}_shin", (0, 4, .5), (-1.2, 0, 0), ("heel", (-.5, 0, -.5, 1, 2.5, 1), root_mat(.4, 10), m)))
    return S


# ---------------------------------------------------------------- the lashing root, the snare and its ring (one model)
def thorn_root(q):
    c, g = bark(q, twist=.9, salt=12, blight=True, veins=False)
    if q.y - q.box[1] < .6 and q.box[4] < 5:
        return ramp(DEAD, .8), None                               # the pale point
    return c, g


def thorn(q):
    return ramp(DEAD, .55 + .4 * (1 - (q.y - q.box[1]) / max(.5, q.box[4]))), None


def snare_ring(q):
    """A ring of glowing blight on the floor (the tell), with root-runes on it."""
    if q.face not in ("top", "bottom"):
        return None
    x, z = q.x, q.z
    r = math.hypot(x, z)
    a = math.atan2(z, x)
    if 3.4 < r < 4.4:
        g = ramp(GREEN, .75 if abs(r - 3.9) < .3 else .5)
        return g, g
    if 2.0 < r < 2.6 and int((a + math.pi) / math.tau * 18) % 2 == 0:
        g = ramp(GREEN, .55)
        return g, g
    return None


def root_model():
    S = [P("lash", None, (0, 24, 0), (0, 0, 0), ("lash1", (-1.5, -8, -1.5, 3, 8, 3), thorn_root, False)),
         P("lash2", "lash", (0, -7.5, 0), (0, 0, 0), ("lash2", (-1, -8, -1, 2, 8, 2), thorn_root, False)),
         P("lash3", "lash2", (0, -7.5, 0), (0, 0, 0), ("lash3", (-.5, -6, -.5, 1, 6, 1), thorn_root, False)),
         P("lash_thorn", "lash", (1.2, -5, 0), (0, 0, -.9), ("thorn", (-.5, -2.5, -.5, 1, 2.5, 1), thorn, False)),
         P("lash_thorn2", "lash2", (-.8, -4, .4), (.3, 0, .9), ("thorn", (-.5, -2.5, -.5, 1, 2.5, 1), thorn, False)),
         P("lash_thorn3", "lash", (0, -2, -1.2), (-.9, 0, 0), ("thorn", (-.5, -2.5, -.5, 1, 2.5, 1), thorn, False)),
         P("ring", None, (0, 24, 0), (0, 0, 0), ("ring", (-4.5, -.1, -4.5, 9, 0, 9), snare_ring, False))]
    for n in range(5):
        a = n / 5 * math.tau
        S.append(P(f"claw_{n}", None, (math.sin(a) * 3.5, 24, math.cos(a) * 3.5), (0, a, 0),
                   ("claw1", (-1, -6, -1, 2, 6, 2), thorn_root, False)))
        S.append(P(f"claw_{n}_tip", f"claw_{n}", (0, -5.5, 0), (0, 0, 0), ("claw2", (-.5, -4.5, -.5, 1, 4.5, 1), thorn_root, False)))
    return S


# ---------------------------------------------------------------- the Root-Heart (Bloom)
def bulb(q):
    """A knot of roots split open over a glowing heart: bright through the cracks."""
    u, v = across(q), q.Y * K
    crack = abs(((u * .7 + v * .45) % 6) - 3) < .7 or abs(((u * .7 - v * .5) % 7) - 3.5) < .5
    if crack and q.face != "bottom":
        g = ramp(GREEN, .55 + noise(u, v) * .2)
        return g, g
    return bark(q, twist=.3, salt=14, veins=False)


def heart_model():
    S = [P("heart", None, (0, 24, 0), (0, 0, 0), ("bulb", (-4, -10, -4, 8, 8, 8), bulb, False),
           ("knot", (-2, -12.5, -2, 4, 2.5, 4), root_mat(.5, 15), False))]
    for n in range(4):
        a = n / 4 * math.tau + .78
        S.append(P(f"cage_{n}", "heart", (math.sin(a) * 3.5, -1, math.cos(a) * 3.5), (-.25, a, 0),
                   ("cage", (-1, -12, -1, 2, 12, 2), root_mat(.7, 16 + n), False)))
        S.append(P(f"foot_{n}", "heart", (math.sin(a) * 3, -1, math.cos(a) * 3), (1.35, a, 0),
                   ("foot", (-1, 0, -1, 2, 5, 2), root_mat(.4, 20 + n), False)))
    return S


# ---------------------------------------------------------------- the Thorn Spirit (a reskinned vex: ritual.boss.RootmotherThornSpirit)
def seed(q):
    """The burning seed with a face: two eyes and a little open mouth on the front."""
    if q.face == "front":
        i, j = q.i, q.j
        if j == 2 and i in (1, 4):
            return rgb("fbffe0"), rgb("fbffe0")
        if j == 4 and i in (2, 3):
            return rgb("1a2408"), None
    g = ramp(GREEN, .55 + noise(q.x * K, q.y * K, q.z * K) * .3)
    return g, g


def shell(q):
    c, _ = bark(q, twist=.5, salt=30, veins=False)
    return c, None


def leaf(q):
    """A dead leaf, veined, its edge eaten."""
    t = abs(q.x - (q.box[0] if q.box[0] >= 0 else q.box[0] + q.box[3])) / q.box[3]   # 0 at the body, 1 at the tip
    z, d = q.z - q.box[2], q.box[5]
    if abs(z - d / 2) > d / 2 * math.sin(math.pi * min(1, t * .95 + .05)) + .1:
        return None
    if abs(z - d / 2) < .3:
        return ramp(DEAD, .6), None
    return ramp(ROT if noise(q.x * K, z * K, 5) > .6 else MOSS, .5), None


def wisp(q):
    col = q.i
    if q.j > q.fh * (.5 + .5 * noise(col, 41)) or col % 2:
        return None
    g = ramp(GREEN, .45 - .35 * q.j / q.fh)
    return g, g


def spirit_model():
    S = [P("body", None, (0, 18, 0), (0, 0, 0), ("seed", (-1.5, -1.5, -1.5, 3, 3, 3), seed, False),
           ("husk", (-2, -2, .5, 4, 4, 2), shell, False), ("tail", (-1.5, 1.5, 0, 3, 5, 0), wisp, False)),
         P("left_wing", "body", (1.5, -1, 0), (0, 0, -.2), ("leaf", (0, 0, -1, 5, 0, 4), leaf, False)),
         P("right_wing", "body", (-1.5, -1, 0), (0, 0, .2), ("leaf", (-5, 0, -1, 5, 0, 4), leaf, True))]
    for n, (rx, rz) in enumerate(((0, 0), (.9, .6), (-.9, .6), (.4, -1.4), (-.4, 1.6), (1.9, 0), (-1.9, .2))):
        S.append(P(f"thorn_{n}", "body", (0, 0, 0), (rx, 0, rz), ("spike", (-.5, -4, -.5, 1, 2.5, 1), thorn, False)))
    return S


# ---------------------------------------------------------------- the Thornwarden (a bark knight: ritual.boss.RootmotherThornwarden, zombie rig)
def helm(q):
    if q.face == "front":
        i, j = q.i, q.j                                         # 16 x 16
        if j in (6, 7) and 2 <= i <= 13:
            if j == 7 and i not in (7, 8) or i in (4, 5, 10, 11):
                g = ramp(GREEN, .75 if i in (4, 5, 10, 11) else .45)
                return g, g
            return rgb("0a0804"), None                           # the eye slit, burning along its floor
        if i in (7, 8) and 8 <= j <= 13:
            return ramp(BARK, .1), None                          # the nose guard's shadow
    c, _ = bark(q, twist=0, salt=40, veins=False)
    return mix(c, ramp(BARK, .7), .25 if q.face == "front" else 0), None


def plate(q):
    """Bark armour: plates with dark seams and a raised rim."""
    c, g = bark(q, twist=.1, salt=41, veins=True)
    if q.j % 8 == 0 or q.i % 10 == 0:
        c = ramp(BARK, .12)
    elif q.j % 8 == 1:
        c = ramp(BARK, .72)
    return c, g


def limb(q):
    return bark(q, twist=.5, salt=42, veins=False)


def club(q):
    c, g = bark(q, twist=1.0, salt=43, veins=True)
    return c, g


def warden_model():
    S = [P("head", None, (0, 0, 0), (0, 0, 0), ("helm", (-4, -8, -4, 8, 8, 8), helm, False)),
         P("hat", "head", (0, 0, 0), (0, 0, 0), ("crest", (-.5, -10, -3, 1, 2, 7), plate, False)),
         P("left_horn", "hat", (3.5, -7, 0), (-.3, 0, -.6), ("horn", (-.5, -5, -.5, 1, 5, 1), thorn, False)),
         P("right_horn", "hat", (-3.5, -7, 0), (-.3, 0, .6), ("horn", (-.5, -5, -.5, 1, 5, 1), thorn, True)),
         P("body", None, (0, 0, 0), (0, 0, 0), ("cuirass", (-4.5, 0, -2.5, 9, 12, 5), plate, False),
           ("moss_cloak", (-4, 0, 2.6, 8, 14, 0), hair, False)),
         P("right_arm", None, (-5, 2, 0), (0, 0, 0), ("arm", (-3, -2, -2, 4, 12, 4), limb, False),
           ("pauldron", (-4, -3, -3, 5, 3, 6), plate, False), ("club", (-3, 9, -2.5, 4, 8, 5), club, False)),
         P("right_spike", "right_arm", (-3.5, -3, 0), (0, 0, .7), ("spike", (-.5, -3, -.5, 1, 3, 1), thorn, False)),
         P("left_arm", None, (5, 2, 0), (0, 0, 0), ("arm", (-1, -2, -2, 4, 12, 4), limb, True),
           ("pauldron", (-1, -3, -3, 5, 3, 6), plate, True)),
         P("left_spike", "left_arm", (3.5, -3, 0), (0, 0, -.7), ("spike", (-.5, -3, -.5, 1, 3, 1), thorn, True)),
         P("club_thorn", "right_arm", (-1, 13, -2.6), (-1.2, 0, 0), ("spike", (-.5, -3, -.5, 1, 3, 1), thorn, False)),
         P("club_thorn2", "right_arm", (-3.1, 15, 0), (0, 0, 1.2), ("spike", (-.5, -3, -.5, 1, 3, 1), thorn, False)),
         P("right_leg", None, (-1.9, 12, 0), (0, 0, 0), ("leg", (-2, 0, -2, 4, 12, 4), limb, False)),
         P("left_leg", None, (1.9, 12, 0), (0, 0, 0), ("leg", (-2, 0, -2, 4, 12, 4), limb, True))]
    return S


# ---------------------------------------------------------------- painting, Java
def for_paint(parts):
    """Mirrored boxes share their twin's texels: paint the unmirrored ones only."""
    return [p for p in parts if not any(c["mirror"] for c in p["cubes"])]


def layers(parts, size):
    """(uv, skin, glow): every cube key painted once from its unmirrored owner."""
    paintable = for_paint(parts)
    uv = pack(parts, *size)
    skin_parts = [{**p, "cubes": [{**c, "mat": (lambda m: lambda q: (lambda r: None if r is None else r[0])(m(q)))(c["mat"])} for c in p["cubes"]]}
                  for p in paintable]
    glow_parts = [{**p, "cubes": [{**c, "mat": (lambda m: lambda q: (lambda r: None if r is None else r[1])(m(q)))(c["mat"])} for c in p["cubes"]]}
                  for p in paintable]
    return uv, paint(skin_parts, uv, size, K), paint(glow_parts, uv, size, K)


def amber(img, skin=None, glow=None):
    """The Level V look: glowing texels turn from blight-green to amber (skin and glow alike)."""
    out = img.copy()
    px, g = out.load(), glow.load() if glow else None
    for y in range(out.height):
        for x in range(out.width):
            r, gg, b, a = px[x, y]
            if not a or (g and not g[x, y][3]):
                continue
            t = (r * .3 + gg * .55 + b * .15) / 255
            px[x, y] = (*ramp(AMBER, min(.99, t * .95)), a)
    return out


# ---------------------------------------------------------------- the wall block, the egg
def wall_texture(top):
    im = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            if top:
                r = math.hypot(x - 7.5, y - 7.5)
                w = (math.atan2(y - 7.5, x - 7.5) * 2.5 + r * .6) % 3
                t = .5 + .2 * math.sin(w * 2) - .3 * (w < .6)
            else:
                w = (x + 2.2 * math.sin(y * .5 + x * .3) + (noise(x // 2, y // 4, 3) - .5) * 2) % 4
                t = .55 + .2 * math.sin(w / 4 * math.pi) - .4 * (w < .9)
            c = ramp(BARK, t + (noise(x, y, 9) - .5) * .1)
            if noise(x // 3, y // 3, 4) > .7:
                c = mix(c, ramp(ROT, t), .6)
            if noise(x, y, 17) > .955:
                c = ramp(GREEN, .75)
            im.putpixel((x, y), (*c, 255))
    return im


def egg():
    jar = zipfile.ZipFile(sorted(glob.glob(str(ROOT / "build/moddev/artifacts/minecraft-patched-*-merged.jar")))[-1])
    van = Image.open(io.BytesIO(jar.read("assets/minecraft/textures/item/creaking_spawn_egg.png"))).convert("RGBA")
    out = van.copy()
    for y in range(van.height):
        for x in range(van.width):
            r, g, b, a = van.getpixel((x, y))
            if a:
                t = (r + g + b) / 765
                out.putpixel((x, y), (*(ramp(GREEN, t * 1.3) if g > r + 30 or r > 200 and g > 120 else ramp(BARK, t * 1.5)), a))
    return out


def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def data():
    egg_id = "rootmother_spawn_egg"
    write(A / f"models/item/{egg_id}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"mechanical:item/{egg_id}"}})
    write(A / f"items/{egg_id}.json", {"model": {"type": "minecraft:model", "model": f"mechanical:item/{egg_id}"}})
    w = "blighted_root_wall"
    write(A / f"models/block/{w}.json", {"parent": "minecraft:block/cube_column",
                                         "textures": {"side": f"mechanical:block/{w}", "end": f"mechanical:block/{w}_top"}})
    write(A / f"blockstates/{w}.json", {"variants": {"": {"model": f"mechanical:block/{w}"}}})
    write(A / f"items/{w}.json", {"model": {"type": "minecraft:model", "model": f"mechanical:block/{w}"}})
    boss = D / "mechanical/tags/entity_type/hp_boss.json"
    text = boss.read_text(encoding="utf-8")                      # one entry a line, hand-written: kept that way
    if "rootmother" not in text:
        boss.write_text(text.replace('    "minecraft:ender_dragon"', '    {"id": "mechanical:rootmother", "required": false},\n    "minecraft:ender_dragon"'),
                        encoding="utf-8")
    path = A / "lang/en_us.json"
    text = path.read_text(encoding="utf-8")
    lang = json.loads(text)
    new = {"entity.mechanical.rootmother": "The Rootmother", "entity.mechanical.rootmother_root": "Lashing Root",
           "entity.mechanical.rootmother_heart": "Root-Heart", "entity.mechanical.thorn_spirit": "Thorn Spirit",
           "entity.mechanical.thornwarden": "Thornwarden", "item.mechanical.rootmother_spawn_egg": "Rootmother Spawn Egg",
           "block.mechanical.blighted_root_wall": "Blighted Root Wall",
           "message.mechanical.rootmother.bloom": "The Rootmother blooms: her spores heal her. Cut the Root-Hearts!",
           "message.mechanical.rootmother.bloom_solo": "The Rootmother blooms: strike the Root-Heart while it glows!",
           "message.mechanical.rootmother.cut": "The Root-Hearts burst: the Bloom withers.",
           "message.mechanical.rootmother.uproots": "The Rootmother tears herself out of the ground!"}
    add = {k: v for k, v in new.items() if lang.get(k) != v}
    if add:
        body_ = text.rstrip().removesuffix("}").rstrip()
        path.write_text(body_ + "".join(f",\n  {json.dumps(k)}: {json.dumps(v)}" for k, v in add.items()) + "\n}\n", encoding="utf-8")


MODELS = [("createMother", mother, (128, 128), "rootmother"), ("createRoot", root_model, (64, 32), "rootmother_root"),
          ("createHeart", heart_model, (64, 64), "rootmother_heart"), ("createSpirit", spirit_model, (32, 32), "thorn_spirit"),
          ("createWarden", warden_model, (64, 64), "thornwarden")]

if __name__ == "__main__":
    TEX.mkdir(parents=True, exist_ok=True)
    methods, built = [], {}
    for name, fn, size, file in MODELS:
        parts = fn()
        uv, skin, glow = layers(parts, size)
        skin.save(TEX / f"{file}.png")
        glow.save(TEX / f"{file}_glow.png")
        built[file] = (parts, uv, skin, glow, size)
        methods.append(java_method(name, parts, uv, size))
        if file == "rootmother":
            amber(skin, glow=glow).save(TEX / "rootmother_bloom.png")
            amber(glow, glow=glow).save(TEX / "rootmother_bloom_glow.png")
    out = ROOT / "src/main/java/com/mechanical/client/ritual/boss"
    out.mkdir(parents=True, exist_ok=True)
    write_java(out / "RootmotherGeometry.java", "com.mechanical.client.ritual.boss", "RootmotherGeometry", "scripts/gen_rootmother.py", methods)
    (A / "textures/block").mkdir(parents=True, exist_ok=True)
    wall_texture(False).save(A / "textures/block/blighted_root_wall.png")
    wall_texture(True).save(A / "textures/block/blighted_root_wall_top.png")
    egg().save(A / "textures/item/rootmother_spawn_egg.png")
    data()
    if "--preview" in sys.argv:
        from model_preview import preview
        dst = sys.argv[sys.argv.index("--preview") + 1]
        parts, uv, skin, glow, size = built["rootmother"]
        rooted = [p for p in parts if not any(k in p["name"] for k in ("_leg", "_shin", "_toe", "_heel", "tatters"))]
        walking = [p for p in parts if not (p["name"].startswith(("root_", "bind", "skirt")) or "arm_band" in p["name"])]
        for tag, ps, s, g in (("rooted", rooted, skin, glow), ("walking", walking, amber(skin, glow=glow), amber(glow, glow=glow))):
            shown = s.copy()
            shown.alpha_composite(g)
            keep = {p["name"] for p in ps}
            while True:
                kept = [p for p in ps if p["parent"] is None or p["parent"] in keep]
                if len(kept) == len(ps):
                    break
                ps, keep = kept, {p["name"] for p in kept}
            preview(ps, uv, size, shown, g, dst.replace(".png", f"_{tag}.png"), k=K, cell=(420, 520), title=f"Rootmother {tag}")
        for file in ("rootmother_root", "rootmother_heart", "thorn_spirit", "thornwarden"):
            parts, uv, skin, glow, size = built[file]
            shown = skin.copy()
            shown.alpha_composite(glow)
            preview(parts, uv, size, shown, glow, dst.replace(".png", f"_{file}.png"), k=K, cell=(300, 360), title=file)
    print("rootmother ok")
