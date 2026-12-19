"""The Sun-Scoured King (ritual.boss.SunScouredKing, docs/ritual-circles-plan.md "Sand: The Sun-Scoured King"): model
geometry (client/ritual/boss/SunKingGeometry.java), skins (normal and the golden-white true form of Level V) and their glow
layers, the Scarab and Mummy skins (recoloured vanilla silverfish and husk), the spawn egg, lang and tags.

Look (the approved mockup, boss_sand/sun_king.png): a mummified desert king in torn, sun-bleached linen; a gold-and-lapis
death mask with amber eyes under a striped nemes headcloth, a broad collar, a scarab pectoral with a sun disc, a pleated gold
kilt, gold bracers; a crown of sun-ray spikes. Level I-II: an open sarcophagus of dark stone with a gold-and-lapis lintel
stands around him (Level I: bound in linen bands, arms crossed). Level IV+: long linen streamers fly from his arms. Level V:
sun orbs in both hands, the linen bleached golden-white. Glow: eyes, ray tips, crown gems, the scarab's sun, the orbs.

Needs the merged Minecraft jar (vanilla husk/silverfish skins and the husk egg).
Run: python scripts/gen_sun_king.py [--preview out.png]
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
from box_paint import Model, h, java_method, lerp, lit, pack, paint, shade, write_java  # noqa: E402

ROOT = HERE.parent
A = ROOT / "src/main/resources/assets/mechanical"
D = ROOT / "src/main/resources/data"
TEX = A / "textures/entity/ritual"
JAVA = ROOT / "src/main/java/com/mechanical/client/ritual/boss/SunKingGeometry.java"
SIZE, K = (256, 256), 2


def rgb(hx):
    return tuple(int(hx[i:i + 2], 16) for i in (0, 2, 4))


def ramp(pal, t):
    t = max(0.0, min(1.0, t)) * (len(pal) - 1)
    i = min(int(t), len(pal) - 2)
    return lerp(pal[i], pal[i + 1], t - i)


LINEN = [rgb(c) for c in ("2e2418", "554631", "7d6c4c", "a8956c", "c4b088")]      # old, sand-stained, never clean
LINEN_TRUE = [rgb(c) for c in ("9a7a3e", "cda962", "ecd496", "fbeec8", "fffaea")]
GOLD = [rgb(c) for c in ("2e1e08", "6a4a16", "a67c24", "d6aa46", "f2d488")]        # tarnished, darkest in the hollows
LAPIS = [rgb(c) for c in ("0c1440", "16286a", "2546a8", "4a6fd0")]
TURQ = rgb("2a9a8a")
FLESH = [rgb(c) for c in ("1e140b", "3b2b1d", "5a4430")]
STONE = [rgb(c) for c in ("0e0c09", "1a1611", "28211a", "3a3126")]
AMBER, AMBER_W, AMBER_D = rgb("ffa62a"), rgb("fff0b8"), rgb("c86a10")
SOCKET = rgb("140c04")
TRUE = False                     # painting the Level V skin


def linen_pal():
    return LINEN_TRUE if TRUE else LINEN


# ------------------------------------------------------------------ materials
def wrap(q, salt, period=2.0):
    """Linen wound round a limb: broad diagonal bands, each lapping over the one below (a soft shadow under its edge, a
    lit rim on it), rounded across the face; old stains in large soft patches; here and there a gap to the dried flesh."""
    around = (q.X if q.face in ("front", "back") else q.Z) * (1 if q.face in ("front", "left") else -1)
    u = (q.Y + 0.25 * around) / (period * 1.5)
    band, frac = math.floor(u), u - math.floor(u)
    t = 0.62 + 0.1 * (h(band, salt, 3) - 0.5)
    if frac < 0.14:
        t -= 0.3                                          # the seam
    elif frac < 0.32:
        t -= 0.12                                         # in the shadow of the band above
    elif frac > 0.8:
        t += 0.1                                          # the band's rim, catching the sun
    if q.face in ("front", "back", "left", "right") and q.fw > 2:
        e = abs((q.i + 0.5) / q.fw - 0.5) * 2
        t -= 0.14 * e * e                                 # rounded: darker toward the limb's edges
    if h(band, int(around * 1.5), salt + 7) > 0.955 and 0.3 < frac < 0.75:
        return ramp(FLESH, 0.45 + 0.25 * (frac - 0.3) * 2)  # torn: the body under it
    c = ramp(linen_pal(), t)
    s = 0.5 + 0.5 * math.sin(q.X * 0.45 + q.Y * 0.3 + salt) * math.sin(q.Z * 0.5 - q.Y * 0.21 + salt * 0.7)
    if s > 0.72:
        c = lerp(c, rgb("5e4528") if not TRUE else rgb("c89a48"), (s - 0.72) * 1.1)   # old stains, soft-edged
    return c


def gold(q, salt=11):
    t = 0.58 + 0.16 * h(q.tx, q.ty, salt)
    if q.face == "top" or q.j < q.k:
        t += 0.2
    if q.face == "bottom" or q.j >= q.fh - q.k:
        t -= 0.25
    if q.i < 1 or q.i >= q.fw - 1:
        t -= 0.1
    return ramp(GOLD, t)


def lapis(q, salt=13):
    if h(q.tx, q.ty, salt) > 0.95:
        return ramp(GOLD, 0.8)                            # the pyrite flecks of real lapis
    return ramp(LAPIS, 0.45 + 0.3 * h(q.tx // 2, q.ty, salt))


def striped(q, axis_v, width=0.5):
    """Gold and lapis in stripes along axis_v (the nemes, the beard, the lintel)."""
    return gold(q) if math.floor(axis_v / width) % 2 == 0 else lapis(q)


FACE = ["DDDDDD", "LSSDDD", "LSSSSD", "LSSESH", "GDSSSH", "GLDDSH", "GLDDDH", "GLGGDH", "GGGHHH", "GGDMMM", "GGDHHH", "DGGGGG"]
EMBER = {(3, 3)}                                                      # (row, col from the edge)


def mask_face(q):
    """The death mask, 12 x 12 texels (the left half drawn in FACE, mirrored): deep sockets slanting down to the nose with
    one hot ember far inside each, lapis kohl running from them like old tears, hollow cheeks, a hard ridge of a nose, a
    thin mouth dragged down at its corners; tarnished, cracked across one side."""
    i, j = q.i, q.j
    m = min(i, 11 - i)
    ch = FACE[j][m]
    if ch == "S" or ch == "M":
        return SOCKET
    if ch == "E":
        return AMBER
    if ch == "L":
        return ramp(LAPIS, 0.35 + 0.1 * (j % 2))
    t = {"G": 0.56, "H": 0.72, "D": 0.3}[ch] - 0.06 * (m == 0) - 0.03 * max(0, j - 8)
    if i < 6 and abs((i - 0.5) - 0.5 * (j - 5)) < 0.5 and 5 <= j <= 11 and ch != "D":
        t = 0.12                                                      # a crack down the cheek
    c = ramp(GOLD, t)
    if 0.5 + 0.5 * math.sin(i * 0.9 + j * 0.4) * math.sin(j * 0.7 - i * 0.3) > 0.82:
        c = lerp(c, rgb("3a3a22"), 0.3)                               # tarnish
    return c


def head(q):
    """The nemes: broad gold bands with narrow lapis ones between, round the head and over its crown."""
    v = (q.z + 10) if q.face == "top" else (q.y + 10)
    s = (v / 1.5) % 1.0
    c = lapis(q) if s > 0.66 else gold(q)
    return c


def collar(q):
    """The broad collar: rings of gold, lapis, gold beads, turquoise, and a hem of gold drops."""
    if q.face == "top":
        d = math.hypot(q.x, q.z * 1.35)
        ring = int(d / 0.75)
    elif q.face == "bottom":
        return gold(q)
    else:
        ring = int((q.y - q.box[1]) / 0.5) + 2
    band = ring % 5
    if band == 0:
        return gold(q)
    if band == 1:
        return lapis(q)
    if band == 2:
        return ramp(GOLD, 0.85 if q.i % 2 == 0 else 0.45)           # beads
    if band == 3:
        return lerp(TURQ, rgb("6ad0c0"), h(q.tx, q.ty, 31) * 0.4)
    return ramp(GOLD, 0.7) if q.i % 3 else AMBER_D                   # drops


def kilt(q):
    if q.face in ("top", "bottom"):
        return gold(q)
    if q.y > q.box[1] + q.box[4] - 1:
        return lapis(q)                                              # its hem
    pleat = (q.i // q.k) % 2
    return ramp(GOLD, 0.62 + 0.12 * pleat - 0.08 * (q.y - q.box[1]) / q.box[4] + (h(q.tx, q.ty, 41) - 0.5) * 0.08)


def apron(q):
    if q.i < q.k or q.i >= q.fw - q.k or q.j >= q.fh - q.k:
        return gold(q)
    return lapis(q) if (q.i // q.k) % 2 else ramp(GOLD, 0.55)


def belt(q):
    if q.face in ("front", "back", "left", "right") and (q.i // (2 * q.k)) % 2 and q.k <= q.j < q.fh - q.k:
        return lapis(q)
    return gold(q)


def scarab(q):
    """The pectoral: a gold beetle with lapis wings pushing a sun disc."""
    if q.face != "front":
        return gold(q)
    x, y = q.x, q.y - q.box[1]
    if y < 1.0 and abs(x) < 0.75:
        return AMBER if abs(x) < 0.5 else AMBER_D                    # the sun it carries
    if abs(x) > 0.5 and y > 0.6:
        return lapis(q)                                              # wings
    return gold(q)


def bracer(q):
    if q.face in ("top", "bottom"):
        return gold(q)
    r = q.j // q.k
    return lapis(q) if r in (1, 3) else gold(q)


def hand(q):
    if q.face == "bottom" or (q.face == "front" and q.i % (2 * q.k) == 0):
        return ramp(FLESH, 0.2)                                      # fingers
    if h(q.tx // 2, q.ty, 51) > 0.6:
        return wrap(q, 52)
    return ramp(FLESH, 0.4 + 0.4 * h(q.tx, q.ty, 53))


def foot(q):
    if q.face == "front" and q.i % (2 * q.k) == 0:
        return ramp(FLESH, 0.25)
    return wrap(q, 54, 0.8)


def stone(q):
    """The sarcophagus: dark stone, smooth-dressed, a thin gold inlay framing the big faces, rows of small lapis-and-gold
    signs carved on them; the pillars ringed with gold every few pixels."""
    e = min(q.i, q.fw - 1 - q.i, q.j, q.fh - 1 - q.j)
    c = ramp(STONE, 0.45 + 0.18 * math.sin(q.Y * 0.35 + q.X * 0.2) + 0.08 * (h(q.tx // 3, q.ty // 3, 62) - 0.5))
    if q.face == "top":
        c = ramp(STONE, 0.7)
    big = q.fw >= 16 and q.fh >= 16
    if big and q.face != "bottom" and (e == 1 or e == 0 and q.face != "top"):
        return ramp(GOLD, 0.5 if e == 1 else 0.3)
    if q.fw <= 6 and q.face != "top" and q.fh > 30 and (q.j // q.k) % 9 in (0,):
        return ramp(GOLD, 0.55 if q.j % q.k == 0 else 0.35)               # a gold ring round the pillar
    if big and q.face in ("front", "back", "left", "right") and e >= 3:
        cx, cy = q.i // 5, q.j // 6
        ii, jj = q.i % 5, q.j % 6
        if 1 <= ii <= 3 and 1 <= jj <= 4 and h(cx, cy, 63) > 0.35 and h(q.tx, q.ty, 64) > 0.3:
            return ramp(LAPIS, 0.55) if h(cx, cy, 65) > 0.55 else ramp(GOLD, 0.4)
    return c


def lintel(q):
    if q.face == "front":
        if abs(q.x) < 1.5 and q.box[1] + 0.5 < q.y < q.box[1] + q.box[4] - 0.5:
            return AMBER if math.hypot(q.x, q.y - (q.box[1] + q.box[4] / 2)) < 1.0 else ramp(GOLD, 0.8)   # a sun disc
        return striped(q, q.y + 20, 0.5)
    return striped(q, q.y + 20, 0.5) if q.face in ("left", "right", "back") else gold(q)


CRYSTAL = [rgb(c) for c in ("8a6420", "d0a850", "f0d690", "fcefc0", "fff8e0")]


def ray(q):
    """A sun ray of the crown: a needle of sun-glass, gold at its root, paling to white at the point; a lit edge, a dark one."""
    up = (q.box[1] + q.box[4] - q.y) / q.box[4]                    # 0 at the root, 1 at the tip (of this segment)
    t = {1.5: 0.15, 1.0: 0.35, 0.5: 0.6}.get(q.box[3], 0.4) + 0.3 * up      # thinner segments sit higher
    t += {"front": 0.08, "left": 0.12, "right": -0.05, "back": -0.04}.get(q.face, 0)
    return ramp(CRYSTAL, t)


def band(q):
    if q.face == "top":
        return ramp(GOLD, 0.35) if abs(q.x) < 3 and abs(q.z) < 3 else gold(q)
    if q.face == "front" and q.j >= q.k // 2 and q.j < q.fh - q.k // 2 and (q.i // q.k) % 3 == 1:
        return AMBER if abs(q.x) < 1 else lapis(q)
    return gold(q)


def orb(q):
    d = math.hypot((q.i + 0.5) / q.fw - 0.5, (q.j + 0.5) / q.fh - 0.5)
    return lerp(AMBER_W, AMBER, min(1, d * 2.2))


def strip(q):
    """Loose linen hanging or flying: torn at the end, with holes."""
    along = (q.z - q.box[2]) if q.box[5] > q.box[4] else (q.y - q.box[1])
    length = max(q.box[5], q.box[4])
    if along > length - 2.5 and h(q.tx, 0, 71) * 2.5 < along - (length - 2.5):
        return None
    if h(q.tx // 2, q.ty // 3, 72) > 0.96:
        return None
    t = 0.6 + 0.12 * math.sin(along * 0.9 + q.tx) - (0.18 if q.i == 0 or q.j == 0 else 0)
    return ramp(linen_pal(), t)


def binding(q):
    c = wrap(q, 81, 0.7)
    return lerp(c, rgb("8a7652"), 0.25)


def beard(q):
    return striped(q, q.y + 10, 0.5)


MATS = dict(linen=lambda q: wrap(q, 1), torso=lambda q: wrap(q, 2, 2.0), gold=gold, lapis=lapis, head=head, collar=collar, kilt=kilt,
            apron=apron, belt=belt, scarab=scarab, bracer=bracer, hand=hand, foot=foot, stone=stone, lintel=lintel, ray=ray,
            band=band, orb=orb, strip=strip, binding=binding, beard=beard, nemes=head,
            mask=lambda q: mask_face(q) if q.face == "front" else ramp(GOLD, 0.4 - (0.15 if q.face == "bottom" else 0)),
            uraeus=lambda q: (AMBER if q.face == "front" and q.j == 1 and q.i in (1, 2) else lapis(q)) if q.key == "uraeus_hood" else gold(q),
            finger=lambda q: ramp(FLESH, 0.35 + 0.4 * (q.face == "top")) if q.box[4] < 2 else wrap(q, 55, 0.8),
            brow=lambda q: ramp(LAPIS, 0.1) if q.face == "bottom" else (lapis(q) if q.face == "front" and q.j == q.fh - 1 else ramp(GOLD, 0.45 + 0.1 * (q.face == "top"))),
            cheek=lambda q: ramp(GOLD, 0.62 if q.face in ("top", "front") else 0.3))


def colour(m, q):
    c = MATS[m](q)
    if c is None:
        return None
    if m in ("orb",):
        return c
    if m not in ("strip", "mask", "ray") and q.face != "bottom" and q.fw > 2 and q.fh > 2:
        if q.j == 0 and q.face != "top":
            c = shade(c, 1.1)                                        # every block's top edge catches the light
        elif q.j == q.fh - 1 or q.i in (0, q.fw - 1):
            c = shade(c, 0.86)                                       # and its other edges fall into shadow
    return lit(c, q, top=-22, bottom=24, amt=0.14)


def glow(m, q):
    """Full-bright texels: the eyes, the ray tips, the crown's gems, the scarab's sun, the orbs; in the true form also the linen's seams."""
    if m == "mask" and q.face == "front":
        mm = min(q.i, 11 - q.i)
        if (q.j, mm) in EMBER:
            return AMBER_W                                           # a small hot ember deep in each hole
        if (q.j, mm) in ((4, 3), (3, 2)):
            return (190, 80, 10, 110)
    if m == "uraeus" and q.key == "uraeus_hood" and q.face == "front" and q.j == 1 and q.i in (1, 2):
        return AMBER
    if m == "ray" and q.box[3] == 0.5 and (q.box[1] + q.box[4] - q.y) / q.box[4] > (0.3 if TRUE else 0.6):
        return lerp(AMBER, AMBER_W, 0.6)
    if TRUE and m == "torso" and q.face == "front":
        x, y = q.X, q.Y
        if abs(abs(x) - (0.4 + 0.5 * (y - 2.5) + 0.3 * math.sin(y * 1.7))) < 0.3 and 0 < y < 9 or abs(x - 0.3 * math.sin(y)) < 0.3 and 3 < y < 7:
            return (255, 200, 90, 220)                               # the sun breaking out of him in cracks
    if m == "band" and q.face == "front" and q.j >= q.k // 2 and q.j < q.fh - q.k // 2 and (q.i // q.k) % 3 == 1:
        return AMBER
    if m == "scarab" and q.face == "front" and q.y - q.box[1] < 1.0 and abs(q.x) < 0.5:
        return AMBER_W
    if m == "orb":
        return orb(q)
    if m == "lintel" and q.face == "front" and abs(q.x) < 1.5 and math.hypot(q.x, q.y - (q.box[1] + q.box[4] / 2)) < 1.0:
        return AMBER
    if TRUE and m in ("linen", "torso"):
        around = (q.X if q.face in ("front", "back") else q.Z) * (1 if q.face in ("front", "left") else -1)
        u = (q.Y + 0.45 * around) / 1.25
        if u - math.floor(u) < 0.12 and h(math.floor(u), 3, 91) > 0.5:
            return (255, 214, 120, 150)                              # light leaking through the seams
    return None


# ------------------------------------------------------------------ the model (pixels, y down, feet at 24, facing -z)
# the crown: needles of sun-glass, fanned, uneven: (x, z, lean out, lean back, length, root width); mirrored but the middle
RAYS = [(0, -0.75, 0, -0.1, 14, 1.5), (-1.0, -0.25, -0.12, -0.28, 9, 1.0), (-1.75, -0.75, -0.22, -0.08, 12, 1.5),
        (-2.5, 0.25, -0.4, -0.3, 7, 1.0), (-3.0, -0.5, -0.55, -0.1, 9.5, 1.0), (-3.5, 0.75, -0.8, -0.35, 5.5, 1.0),
        (-1.5, 1.75, -0.2, -0.55, 6.5, 1.0)]


def sided(M, n, parent, pivot, rot, *boxes, mat):
    """A part on both sides: given for the right (-x); the left mirrors pivot, rotation and boxes (sharing the texels)."""
    for side, s in ((-1, "right"), (1, "left")):
        px, py, pz = pivot
        rx, ry, rz = rot
        M.part(n.format(s=s), parent.format(s=s) if parent else None, (px if side < 0 else -px, py, pz),
               (rx, ry, rz) if side < 0 else (rx, -ry, -rz))
        M.limb(n.format(s=s), side, *boxes, mat=mat)


def needle(M, name, parent, pivot, rot, ln, w):
    """A tapering needle up from its root: each step half a pixel thinner, a little bent, the point the longest."""
    steps = [w - 0.5 * i for i in range(int(w / 0.5))]
    share = [0.3, 0.3, 0.4][-len(steps):] if len(steps) == 3 else ([0.4, 0.6] if len(steps) == 2 else [1.0])
    par, piv, r = parent, pivot, rot
    for i, (sw, f) in enumerate(zip(steps, share)):
        seg = max(1.0, round(ln * f * 2) / 2)
        n = name if i == 0 else f"{name}_{i}"
        M.part(n, par, piv, r)
        M.box(n, "ray", -sw / 2, -seg, -sw / 2, sw, seg, sw, key=f"{name}_{i}")
        par, piv, r = n, (0, -seg + 0.25, 0), (-0.04, 0, 0)


def model():
    M = Model("sun_king", SIZE, K, colour)
    # legs: a wrapped thigh, a knotted knee, a thin shin, bony ankle, a long wrapped foot; the kilt's lower hem rides on them
    for side, name in ((-1, "right_leg"), (1, "left_leg")):
        M.part(name, None, (side * 2.25, 12, 0))
        M.limb(name, side, (-2.25, 0, -2.25, 4.5, 5.5, 4.5), (-2.0, 5.0, -2.5, 4, 1.5, 4.5), (-1.75, 6.5, -1.75, 3.5, 3, 3.5),
               (-1.5, 9.5, -1.5, 3, 1.5, 3), (-1.75, 11, -3.5, 3.5, 1, 5.5), (-1.5, 11.5, -4.5, 3, 0.5, 1),
               (-2.0, 9.0, -2.0, 4, 0.5, 4), (-2.75, 0.5, -3.25, 5.5, 3, 6.5),
               mat=("linen", "binding", "linen", "linen", "foot", "foot", "gold", "kilt"))
        M.box(name, "strip", -2.25 if side < 0 else 2.25, 5.5, -1, 0, 5, 1.5, key="strip_knee", mirror=side > 0)
    M.part("body", None, (0, 12, 0))
    M.box("body", "belt", -4.75, -3.5, -3.0, 9.5, 1.5, 6)
    M.box("body", "kilt", -4.5, -2.0, -2.75, 9, 3, 5.5)
    M.box("body", "torso", -3.0, -6.5, -2.0, 6, 3.5, 4)                  # the starved waist
    M.box("body", "torso", -4.25, -10.5, -2.75, 8.5, 4.5, 5)             # the ribs
    M.box("body", "torso", -5.0, -13.5, -3.0, 10, 3.5, 5.5)              # the shoulders, hunched forward
    M.box("body", "torso", -3.5, -13.5, 2.0, 7, 4.5, 1.5)                # the hump of the back
    M.box("body", "collar", -5.75, -14.0, -3.5, 11.5, 2, 6.5)
    M.box("body", "collar", -4.5, -12.5, -3.75, 9, 1.5, 0.5, key="collar_drop")
    M.box("body", "scarab", -1.5, -11.0, -3.5, 3, 2.5, 0.5)
    M.box("body", "lapis", -3.5, -10.75, -3.25, 2, 1.5, 0.5, key="scarab_wing")
    M.box("body", "lapis", 1.5, -10.75, -3.25, 2, 1.5, 0.5, key="scarab_wing", mirror=True)
    for i, (x, z, ln) in enumerate(((-4.75, -2.0, 10), (4.75, 0.5, 8), (-4.75, 1.0, 6.5))):
        M.box("body", "strip", x, -2, z, 0, ln, 1.5, key=f"strip_hip{i}")
    M.part("apron", "body", (0, -2, -3.0), (-0.12, 0, 0))
    M.box("apron", "apron", -1.25, 0, -0.5, 2.5, 7.5, 0.5)
    M.box("apron", "gold", -1.75, 7.5, -0.5, 3.5, 1, 0.5)
    # loose wraps lapping round the trunk, askew
    for i, (y, zr, xr, w, d) in enumerate(((-8.5, 0.16, 0.0, 9.5, 6), (-5.25, -0.13, 0.06, 7, 5), (-11.75, -0.07, 0.0, 11, 6.5))):
        n = f"wrap{i}"
        M.part(n, "body", (0, y, -0.25), (xr, 0, zr))
        M.box(n, "binding", -w / 2, -0.5, -d / 2, w, 1, d)
    M.part("back_strips", "body", (0, -12, 3.5), (0.08, 0, 0))
    for i, (x, ln, w) in enumerate(((-3.0, 15, 1.5), (-1.25, 10, 1.0), (0.5, 18, 2.0), (2.75, 12, 1.5), (3.75, 7, 1.0))):
        M.box("back_strips", "strip", x, 0, 0, w, ln, 0, key=f"strip_back{i}")
    # level I: bound in linen, bands crossing over the folded arms and round the knees
    M.part("bindings", "body", (0, 0, 0))
    M.box("bindings", "binding", -5.5, -1.0, -3.5, 11, 1, 7)
    M.box("bindings", "binding", -5.0, 7.0, -3.0, 10, 1.5, 6, key="bindings_knee")
    for i, (y, zr) in enumerate(((-9.0, 0.32), (-6.5, -0.36))):
        M.part(f"bindings{i}", "bindings", (0, y, 0.25), (0, 0, zr))
        M.box(f"bindings{i}", "binding", -6.5, -0.75, -4.25, 13, 1.5, 8)
    # the head: a nemes round a death mask set under a heavy brow, cheekbones standing out of it
    M.part("head", "body", (0, -13.5, -1.25))
    M.box("head", "nemes", -3.5, -8.5, -3.0, 7, 8, 6.5)
    M.box("head", "mask", -3.0, -7.0, -3.75, 6, 6, 1)
    M.box("head", "mask", -2.25, -1.0, -3.5, 4.5, 1.5, 1, key="chin")
    M.box("head", "brow", -3.25, -7.5, -4.25, 6.5, 1, 1)
    M.box("head", "cheek", -3.25, -3.5, -4.0, 1.5, 1, 0.5, key="cheek")
    M.box("head", "cheek", 1.75, -3.5, -4.0, 1.5, 1, 0.5, key="cheek", mirror=True)
    M.box("head", "nemes", -4.5, -8.0, -2.25, 1.5, 4.5, 5, key="flare")              # the cloth flaring over the ears
    M.box("head", "nemes", 3.0, -8.0, -2.25, 1.5, 4.5, 5, mirror=True, key="flare")
    M.box("head", "nemes", -4.75, -3.5, -2.5, 1.5, 4, 2.5, key="lappet")
    M.box("head", "nemes", 3.25, -3.5, -2.5, 1.5, 4, 2.5, mirror=True, key="lappet")
    M.box("head", "nemes", -5.0, 0.5, -2.75, 2, 4.5, 2.5, key="lappet_lo")
    M.box("head", "nemes", 3.0, 0.5, -2.75, 2, 4.5, 2.5, mirror=True, key="lappet_lo")
    M.box("head", "nemes", -2.0, -2.5, 3.0, 4, 4, 1.5, key="queue")
    M.box("head", "nemes", -1.5, 1.5, 3.0, 3, 3, 1.5, key="queue_lo")
    M.box("head", "band", -3.75, -9.75, -3.25, 7.5, 1.5, 7)
    M.box("head", "uraeus", -0.5, -10.0, -4.25, 1, 2.5, 1, key="uraeus")
    M.box("head", "uraeus", -1.0, -11.0, -4.5, 2, 1.5, 0.5, key="uraeus_hood")
    M.part("beard", "head", (0, -0.5, -3.0), (-0.14, 0, 0))
    M.box("beard", "beard", -0.75, 0, -0.75, 1.5, 3.5, 1.5)
    M.part("beard_tip", "beard", (0, 3.25, 0), (-0.45, 0, 0))
    M.box("beard_tip", "gold", -0.5, 0, -0.5, 1, 1.5, 1)
    for i, (x, z, out, back, ln, w) in enumerate(RAYS):
        for s, suf in (((-1, "r"), (1, "l")) if x else ((-1, ""),)):
            needle(M, f"ray{i}{suf}", "head", (x if s < 0 else -x, -9.5, z), (back, 0, out if s < 0 else -out), ln, w)
    # arms: a shoulder thick with wraps, a thin upper arm under a gold armlet, a forearm narrowing to the wrist, long fingers
    sided(M, "{s}_arm", "body", (-5.75, -12, -0.5), (0, 0, 0),
          (-2.25, -2.0, -2.0, 3.5, 3.5, 4), (-1.5, 1.5, -1.5, 3, 4.5, 3), (-1.75, 1.5, -1.75, 3.5, 1, 3.5),
          mat=("linen", "linen", "gold"))
    sided(M, "{s}_forearm", "{s}_arm", (0, 5.5, 0), (0, 0, 0),
          (-1.5, 0, -1.5, 3, 3, 3), (-1.25, 3, -1.25, 2.5, 3.5, 2.5), (-1.75, 0.5, -1.75, 3.5, 2.5, 3.5),
          (-1.25, 6.5, -1.5, 2.5, 1.5, 3),
          mat=("linen", "linen", "bracer", "hand"))
    M.box("right_forearm", "strip", -0.75, 1, 1.5, 1.5, 6, 0, key="strip_elbow")
    M.box("left_forearm", "strip", -0.75, 1, 1.5, 1.5, 6, 0, key="strip_elbow", mirror=True)
    for f, (x, z, rx, rz, ln) in enumerate(((-0.75, -1.0, -0.35, 0.12, 3.0), (0.0, -1.25, -0.45, 0.0, 3.5), (0.75, -1.0, -0.35, -0.12, 3.0),
                                           (-1.0, 0.5, 0.3, 0.3, 2.5))):
        sided(M, "{s}_finger%d" % f, "{s}_forearm", (x, 7.75, z), (rx, 0, rz), (-0.25, 0, -0.25, 0.5, ln, 0.5), mat="finger")
        sided(M, "{s}_claw%d" % f, "{s}_finger%d" % f, (0, ln - 0.25, 0), (-0.6 if f < 3 else 0.6, 0, 0), (-0.25, 0, -0.25, 0.5, 1.5, 0.5), mat="finger")
    for side, name in ((-1, "right_orb"), (1, "left_orb")):
        M.part(name, name.replace("orb", "forearm"), (0, 9.5, -1.0))
        M.limb(name, side, (-1.5, -1.5, -1.5, 3, 3, 3), mat="orb")
    for side, name in ((-1, "right_streamer"), (1, "left_streamer")):
        M.part(name, name.replace("streamer", "forearm"), (side * 0.5, 3, 1.25), (0.35, 0, 0))
        M.limb(name, side, (0, -1, 0, 0, 1.5, 18), (0, 1.0, 1.0, 0, 1, 13), (0.25, 2.5, 0.5, 0, 1, 9), mat="strip")
    # the sarcophagus: a stepped plinth, a carved back wall, pillars with gold capitals, a flared cornice under a winged sun
    M.part("sarcophagus", None, (0, 24, 0))
    M.box("sarcophagus", "stone", -9.0, -1, -6.5, 18, 1, 13)
    M.box("sarcophagus", "stone", -8.0, -2, -5.5, 16, 1, 11.5, key="sarc_step")
    M.box("sarcophagus", "stone", -6.5, -47, 4.0, 13, 45, 2)
    M.box("sarcophagus", "stone", -8.0, -47, -1.5, 1.5, 45, 6, key="sarc_side")
    M.box("sarcophagus", "stone", 6.5, -47, -1.5, 1.5, 45, 6, mirror=True, key="sarc_side")
    M.box("sarcophagus", "stone", -9.0, -47, -3.5, 2.5, 45, 2.5, key="sarc_pillar")
    M.box("sarcophagus", "stone", 6.5, -47, -3.5, 2.5, 45, 2.5, mirror=True, key="sarc_pillar")
    M.box("sarcophagus", "gold", -9.5, -49, -4.0, 3.5, 2, 3.5, key="sarc_capital")
    M.box("sarcophagus", "gold", 6.0, -49, -4.0, 3.5, 2, 3.5, mirror=True, key="sarc_capital")
    M.box("sarcophagus", "lintel", -9.5, -52, -4.0, 19, 3, 10.5)
    M.box("sarcophagus", "gold", -10.5, -54, -5.0, 21, 2, 12, key="sarc_cornice")
    M.box("sarcophagus", "orb", -1.5, -52.5, -4.5, 3, 3, 0.5, key="sarc_sun")
    M.box("sarcophagus", "lapis", -7.0, -51.75, -4.25, 5.5, 1.5, 0.5, key="sarc_wing")
    M.box("sarcophagus", "lapis", 1.5, -51.75, -4.25, 5.5, 1.5, 0.5, mirror=True, key="sarc_wing")
    for i, (x, ln) in enumerate(((-8.5, 2.5), (-5.5, 4), (-2.5, 3), (0, 6), (2.5, 3), (5.5, 4), (8.5, 2.5))):
        needle(M, f"sarcophagus_spike{i}", "sarcophagus", (x, -54, 1), (0, 0, 0), ln, 1.0)
    for i, (x, z, ln) in enumerate(((-6.0, -2.5, 26), (-5.0, -1.0, 17), (5.25, -2.0, 21), (6.0, 0.5, 31), (-6.0, 2.0, 12))):
        M.box("sarcophagus", "strip", x, -47, z, 0, ln, 1.5, key=f"sarc_shroud{i}")      # old linen hanging in the opening
    M.part("sarcophagus_lid", "sarcophagus", (10.5, -2, 1.5), (0, -0.35, -0.1))
    M.box("sarcophagus_lid", "stone", 0, -40, -6, 1.5, 40, 12, key="sarc_lid")
    M.box("sarcophagus_lid", "gold", 1.5, -33, -3, 0.5, 26, 6, key="sarc_lid_king")
    return M


# ------------------------------------------------------------------ the adds and the egg (recoloured vanilla)
def jar():
    return zipfile.ZipFile(sorted(glob.glob(str(ROOT / "build/moddev/artifacts/minecraft-patched-*-merged.jar")))[-1])


def vanilla(z, path):
    return Image.open(io.BytesIO(z.read(path))).convert("RGBA")


def scarab_skin(z):
    """The silverfish's sheet as a scarab: a dark green-black shell catching gold on its ridges."""
    van = vanilla(z, "assets/minecraft/textures/entity/silverfish/silverfish.png")
    out = van.copy()
    shell = [rgb(c) for c in ("0a120f", "14241e", "1f3a30", "2e5446", "c99a2e", "f0c860")]
    for y in range(van.height):
        for x in range(van.width):
            r, g, b, a = van.getpixel((x, y))
            if a:
                t = (r + g + b) / 765
                out.putpixel((x, y), (*ramp(shell, t * 1.15 + (0.08 if h(x, y, 101) > 0.85 else 0)), a))
    return out


def mummy_skin(z):
    """The husk's sheet wound in linen: wrap seams across it, dried flesh in the gaps, amber points for eyes."""
    van = vanilla(z, "assets/minecraft/textures/entity/zombie/husk.png")
    out = van.copy()
    for y in range(van.height):
        for x in range(van.width):
            r, g, b, a = van.getpixel((x, y))
            if not a:
                continue
            t = (r + g + b) / 765
            u = (y + 0.5 * x) / 3.0
            c = ramp(LINEN, 0.35 + t * 0.7)
            if u - math.floor(u) < 0.3:
                c = lerp(c, LINEN[0], 0.55)
            if h(math.floor(u), x // 3, 102) > 0.9:
                c = ramp(FLESH, 0.5)
            out.putpixel((x, y), (*c, a))
    for (x, y), c in {(9, 12): SOCKET, (10, 12): AMBER, (13, 12): AMBER, (14, 12): SOCKET}.items():
        out.putpixel((x, y), (*c, 255))
    return out


def egg(z):
    van = vanilla(z, "assets/minecraft/textures/item/husk_spawn_egg.png")
    out = van.copy()
    for y in range(van.height):
        for x in range(van.width):
            r, g, b, a = van.getpixel((x, y))
            if a:
                t = (r + g + b) / 765
                out.putpixel((x, y), (*(ramp(GOLD, t * 1.2) if (x + y) % 5 and t > 0.45 else ramp(LAPIS, t * 1.6)), a))
    return out


# ------------------------------------------------------------------ data
def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def tag_add(path, *values):
    tag = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {"values": []}
    add = [v for v in values if v not in tag["values"] and {"id": v, "required": False} not in tag["values"]]
    if add:
        tag["values"] += add
        write(path, tag)


def data():
    n = "sun_scoured_king_spawn_egg"
    write(A / f"models/item/{n}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"mechanical:item/{n}"}})
    write(A / f"items/{n}.json", {"model": {"type": "minecraft:model", "model": f"mechanical:item/{n}"}})
    boss = D / "mechanical/tags/entity_type/hp_boss.json"
    text = boss.read_text(encoding="utf-8")                        # one entry a line, hand-written: kept that way
    if "sun_scoured_king" not in text:
        boss.write_text(text.replace('    "minecraft:ender_dragon"', '    {"id": "mechanical:sun_scoured_king", "required": false},\n    "minecraft:ender_dragon"'),
                        encoding="utf-8")
    tag_add(D / "minecraft/tags/entity_type/undead.json", "mechanical:sun_scoured_king", "mechanical:sun_king_mummy")
    tag_add(D / "minecraft/tags/entity_type/arthropod.json", "mechanical:sun_king_scarab")
    path = A / "lang/en_us.json"
    text = path.read_text(encoding="utf-8")
    lang = json.loads(text)
    new = {"entity.mechanical.sun_scoured_king": "The Sun-Scoured King", "entity.mechanical.sun_king_scarab": "Scarab",
           "entity.mechanical.sun_king_mummy": "Mummy", "entity.mechanical.sun_king_shard": "Glass Shard",
           "entity.mechanical.sun_king_hazard": "Drifting Sand", "item.mechanical.sun_scoured_king_spawn_egg": "Sun-Scoured King Spawn Egg"}
    add = {k: v for k, v in new.items() if lang.get(k) != v}
    if add:                                                         # appended as text: the file's own escapes stay as they are
        body = text.rstrip().removesuffix("}").rstrip()
        path.write_text(body + "".join(f",\n  {json.dumps(k)}: {json.dumps(v)}" for k, v in add.items()) + "\n}\n", encoding="utf-8")


# ------------------------------------------------------------------ previews (poses as SunKingModel sets them, roughly)
LEVEL_PARTS = {1: {"streamer", "orb"}, 2: {"streamer", "orb", "bindings"}, 3: {"streamer", "orb", "bindings", "sarcophagus"},
               4: {"orb", "bindings", "sarcophagus"}, 5: {"bindings", "sarcophagus"}}
def P(**kw):
    """A pose as SunKingClient.Model sets it: {part: rotation}; arms, forearms, legs, head and body have no rest rotation."""
    return {k: ((0, 0, 0), v) for k, v in kw.items()}


IDLE = P(right_arm=(-0.12, 0, 0.1), left_arm=(-0.12, 0, -0.1), right_forearm=(-0.3, 0, 0), left_forearm=(-0.3, 0, 0))
CROSSED = P(right_arm=(-0.6, 0, 0.15), right_forearm=(-1.75, -1.3, 0), left_arm=(-0.6, 0, -0.15), left_forearm=(-1.95, 1.3, 0),
            head=(0.15, 0, 0))
STRIDE = P(right_leg=(0.6, 0, 0), left_leg=(-0.6, 0, 0), right_arm=(-1.31, 0, 0.1), right_forearm=(-0.25, 0, 0), left_arm=(0.36, 0, -0.1),
           left_forearm=(-0.3, 0, 0), body=(0.1, 0, 0), right_streamer=(0.2, 0.2, 0), left_streamer=(-0.15, -0.2, 0), back_strips=(0.25, 0, 0))
RAISED = P(right_arm=(-2.85, 0, -0.4), left_arm=(-2.85, 0, 0.4), right_forearm=(-0.2, 0, 0), left_forearm=(-0.2, 0, 0), head=(-0.45, 0, 0),
           body=(-0.15, 0, 0), back_strips=(0.25, 0, 0))
TELLS = [  # (title, level, pose)
    ("I burst tell", 1, {**CROSSED, **P(head=(-0.45, 0, 0), body=(-0.12, 0, 0.04))}),
    ("III burst tell", 3, P(right_arm=(-0.3, 0, 1.35), left_arm=(-0.3, 0, -1.35), right_forearm=(-0.7, 0, 0), left_forearm=(-0.7, 0, 0),
                            body=(-0.25, 0, 0), head=(-0.45, 0, 0))),
    ("III shards tell", 3, P(right_arm=(-2.62, 0, -0.35), right_forearm=(-0.8, 0, 0), body=(0, 0.3, 0), left_arm=(-0.9, 0, -0.1),
                             left_forearm=(-0.3, 0, 0))),
    ("III summon", 3, P(right_arm=(-1.35, 0, 0.1), left_arm=(-1.35, 0, -0.1), right_forearm=(-0.15, 0, 0), left_forearm=(-0.15, 0, 0),
                        head=(0.35, 0, 0), body=(0.15, 0, 0))),
    ("IV burial tell", 4, P(right_arm=(-1.6, -0.15, 0.1), right_forearm=(-0.1, 0, 0), left_arm=(-0.12, 0, -0.1), left_forearm=(-0.3, 0, 0),
                            body=(0.2, 0, 0), head=(0.2, 0, 0))),
    ("IV stride", 4, STRIDE),
    ("V sunfall", 5, RAISED),
]
LEVEL_POSE = {1: CROSSED, 2: IDLE, 3: IDLE, 4: STRIDE, 5: RAISED}


def shown_parts(M, lvl):
    return [p for p in M.parts if not any(s in p["name"] for s in LEVEL_PARTS[lvl])]


def previews(M, uv, skins, out):
    """A sheet of the tells: front, three-quarter and side of each, to look for clipping."""
    import numpy as np
    from PIL import ImageDraw
    from model_preview import texels, view
    cell, rows = (300, 420), []
    for title, lvl, pose in TELLS:
        skin, gl = skins[lvl == 5]
        shown = skin.copy()
        shown.alpha_composite(gl)
        pos, nrm, col, two = texels(shown_parts(M, lvl), uv, K, shown, gl, pose)
        row = Image.new("RGB", (cell[0] * 3, cell[1] + 20), (20, 10, 12))
        for i, yaw in enumerate((0.0, 0.7, 1.5708)):
            row.paste(view(pos, nrm, col, two, yaw, 0.15, 6.0, cell, K, np.array([0.0, 6.0, 0.0])), (i * cell[0], 20))
        ImageDraw.Draw(row).text((8, 4), title, fill=(230, 210, 170))
        rows.append(row)
    sheet = Image.new("RGB", (rows[0].width * 2, rows[0].height * ((len(rows) + 1) // 2)), (20, 10, 12))
    for i, r in enumerate(rows):
        sheet.paste(r, ((i % 2) * r.width, (i // 2) * r.height))
    sheet.save(out)


LINEUP = Path("C:/Users/Yngve/AppData/Local/Temp/claude/s/754825163472/scratchpad/lineups/sun_king.png")
SIZES = (1.3, 1.6, 1.9, 2.2, 2.5)                                   # SunScouredKing.SIZE


def lineup(M, uv, skins, path):
    """Levels I-V side by side at their true sizes, seen from a three-quarter front view, the feet on one line."""
    import numpy as np
    from PIL import ImageDraw
    from model_preview import texels, view
    path.parent.mkdir(parents=True, exist_ok=True)
    H, unit = 900, 5.2                                               # screen pixels per model pixel at size 1
    cells = []
    for lvl, pose in LEVEL_POSE.items():
        parts = shown_parts(M, lvl)
        skin, gl = skins[lvl == 5]
        shown = skin.copy()
        shown.alpha_composite(gl)
        pos, nrm, col, two = texels(parts, uv, K, shown, gl, pose)
        px = unit * SIZES[lvl - 1]
        w = int(max(260, 30 * px))
        centre = np.array([0.0, 24 - 0.43 * H / px, 0.0])
        cells.append(view(pos, nrm, col, two, 0.45, 0.12, px, (w, H), K, centre))
    out = Image.new("RGB", (sum(c.width for c in cells), H + 30), (20, 10, 12))
    d = ImageDraw.Draw(out)
    x = 0
    for i, c in enumerate(cells):
        out.paste(c, (x, 30))
        d.text((x + 10, 8), f"Level {'I II III IV V'.split()[i]}  (x{SIZES[i]})", fill=(230, 210, 170))
        x += c.width
    out.save(path)


def main():
    global TRUE
    TEX.mkdir(parents=True, exist_ok=True)
    M = model()
    uv = pack(M.parts, *M.size)
    skins = {}
    for true in (False, True):
        TRUE = true
        skin = paint(M.parts, uv, M.size, M.k)
        gparts = [dict(p, cubes=[dict(c, mat=lambda q, mn=c["mname"]: glow(mn, q)) for c in p["cubes"]]) for p in M.parts]
        gl = paint(gparts, uv, M.size, M.k)
        suffix = "_true" if true else ""
        skin.save(TEX / f"sun_scoured_king{suffix}.png")
        gl.save(TEX / f"sun_scoured_king{suffix}_glow.png")
        skins[true] = (skin, gl)
    TRUE = False
    z = jar()
    scarab_skin(z).save(TEX / "sun_king_scarab.png")
    mummy_skin(z).save(TEX / "sun_king_mummy.png")
    egg(z).save(A / "textures/item/sun_scoured_king_spawn_egg.png")
    JAVA.parent.mkdir(parents=True, exist_ok=True)
    write_java(JAVA, "com.mechanical.client.ritual.boss", "SunKingGeometry", "scripts/gen_sun_king.py", [java_method("create", M.parts, uv, M.size)])
    data()
    print(f"sun king: {len(M.parts)} parts, {sum(len(p['cubes']) for p in M.parts)} boxes")
    lineup(M, uv, skins, LINEUP)
    if "--preview" in sys.argv:
        previews(M, uv, skins, sys.argv[sys.argv.index("--preview") + 1])


if __name__ == "__main__":
    main()
