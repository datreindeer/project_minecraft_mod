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
from box_paint import Model, h, java_method, lerp, lit, pack, paint, write_java  # noqa: E402

ROOT = HERE.parent
A = ROOT / "src/main/resources/assets/mechanical"
D = ROOT / "src/main/resources/data"
TEX = A / "textures/entity/ritual"
JAVA = ROOT / "src/main/java/com/mechanical/client/ritual/boss/SunKingGeometry.java"
SIZE, K = (128, 128), 2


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
    """Linen wound round a limb: diagonal bands, a dark seam between, here and there a gap to the dried flesh."""
    around = (q.X if q.face in ("front", "back") else q.Z) * (1 if q.face in ("front", "left") else -1)
    u = (q.Y + 0.45 * around) / period
    band, frac = math.floor(u), u - math.floor(u)
    t = 0.6 + 0.2 * h(band, salt, 3) + (h(q.tx // 2, q.ty, salt) - 0.5) * 0.05
    if frac < 0.25:
        t -= 0.32                                         # the seam
    elif frac > 0.75:
        t += 0.12                                         # the band's raised edge, catching the sun
    if h(band, int(around * 2), salt + 7) > 0.965 and 0.3 < frac < 0.7:
        return ramp(FLESH, 0.5 + 0.3 * h(q.tx, q.ty, 9))  # torn: the body under it
    c = ramp(linen_pal(), t)
    if h(q.tx // 8, q.ty // 8, salt + 3) > 0.85:
        c = lerp(c, rgb("6e5634"), 0.25)                  # old stains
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


def mask_face(q):
    """The death mask: gold, lapis brows and kohl, dark sockets with amber eyes, a straight nose, closed lips."""
    x, y, ax = q.x, q.y, abs(q.x)
    if y < -6.5:
        return gold(q) if not (-7.5 < y < -7) else lapis(q)          # the headband of the nemes
    # deep eye holes slanting down to the nose: black, with a small ember far inside
    hole = -5.75 + 0.25 * (ax - 0.5) < y < -3.75 - 0.2 * ax and 0.5 < ax < 3.0
    if hole:
        return AMBER if 1.0 < ax < 2.0 and -4.9 < y < -4.15 else SOCKET
    if -6.25 + 0.25 * (ax - 0.5) < y <= -5.75 + 0.25 * (ax - 0.5) and 0.25 < ax < 3.25:
        return ramp(LAPIS, 0.25)                                      # a hard brow over each hole
    if -3.75 - 0.2 * ax <= y < -3.25 - 0.2 * ax and 0.5 < ax < 3.0:
        return ramp(GOLD, 0.12)                                       # the hollow under the eye
    if -1.5 < y < -0.75 and ax < 2.0:
        return SOCKET if ax < 1.5 else ramp(GOLD, 0.15)               # a straight grim slit of a mouth
    crack = abs((x - 1.4) + 0.55 * (y + 3.2)) < 0.25 and y > -3.6 or abs((x + 0.8) - 0.4 * (y + 6.0)) < 0.25 and -6.5 < y < -5.6
    if crack:
        return ramp(GOLD, 0.05)                                       # the mask is cracked
    t = 0.5 - 0.18 * ax / 3.5 + (h(q.tx, q.ty, 21) - 0.5) * 0.12
    if ax < 0.5 and -3.5 < y < -2.0:
        t += 0.1                                                      # the faintest ridge of a nose
    c = ramp(GOLD, t)
    if h(q.tx // 2, q.ty // 2, 22) > 0.78:
        c = lerp(c, rgb("3a3a22"), 0.45)                              # tarnish
    return c


def head(q):
    if q.face == "front":
        return mask_face(q)
    if q.face == "top":
        return striped(q, q.z + 10, 1.0)
    return striped(q, q.y + 10, 0.5)                                  # the nemes: stripes round the head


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
    """The sarcophagus: dark stone, a gold rim along every edge, columns of small lapis-and-gold signs on its faces."""
    e = min(q.i, q.fw - 1 - q.i, q.j, q.fh - 1 - q.j)
    if e < q.k // 2 + 1 and q.face not in ("bottom",):
        return ramp(GOLD, 0.45 + 0.3 * h(q.tx, q.ty, 61))
    c = ramp(STONE, 0.4 + 0.4 * h(q.tx // 2, q.ty // 2, 62))
    if q.face in ("front", "back") and q.fw >= 6 * q.k and e >= 2 * q.k:
        cx, cy = q.i // (2 * q.k), q.j // (2 * q.k)
        if h(cx, cy, 63) > 0.45 and (q.i % (2 * q.k)) and (q.j % (2 * q.k)) and h(q.tx, q.ty, 64) > 0.25:
            return ramp(LAPIS, 0.6) if h(cx, cy, 65) > 0.6 else ramp(GOLD, 0.35)
    return c


def lintel(q):
    if q.face == "front":
        if abs(q.x) < 1.5 and q.box[1] + 0.5 < q.y < q.box[1] + q.box[4] - 0.5:
            return AMBER if math.hypot(q.x, q.y - (q.box[1] + q.box[4] / 2)) < 1.0 else ramp(GOLD, 0.8)   # a sun disc
        return striped(q, q.y + 20, 0.5)
    return striped(q, q.y + 20, 0.5) if q.face in ("left", "right", "back") else gold(q)


def ray(q):
    """A sun ray of the crown: gold, paling to its point."""
    up = (q.box[1] + q.box[4] - q.y) / q.box[4]                    # 0 at the root, 1 at the tip
    return ramp(GOLD, 0.3 + 0.6 * up + (0.1 if q.face in ("front", "left") else 0))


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
    if h(q.tx, q.ty, 72) > 0.95:
        return None
    t = 0.55 + 0.25 * h(int(along * 2), 0, 73) - (0.25 if (q.i // q.k) == 0 else 0)
    return ramp(linen_pal(), t)


def binding(q):
    c = wrap(q, 81, 0.7)
    return lerp(c, rgb("8a7652"), 0.25)


def beard(q):
    return striped(q, q.y + 10, 0.5)


MATS = dict(linen=lambda q: wrap(q, 1), torso=lambda q: wrap(q, 2, 2.0), gold=gold, lapis=lapis, head=head, collar=collar, kilt=kilt,
            apron=apron, belt=belt, scarab=scarab, bracer=bracer, hand=hand, foot=foot, stone=stone, lintel=lintel, ray=ray,
            band=band, orb=orb, strip=strip, binding=binding, beard=beard, nemes=lambda q: striped(q, q.y + 10, 0.5),
            uraeus=lambda q: lapis(q) if q.j < q.k else gold(q),
            brow=lambda q: ramp(LAPIS, 0.15) if q.face == "bottom" else ramp(GOLD, 0.3 + 0.15 * h(q.tx, q.ty, 23)))


def colour(m, q):
    c = MATS[m](q)
    if c is None:
        return None
    if m in ("orb",):
        return c
    return lit(c, q, top=-22, bottom=24, amt=0.14)


def glow(m, q):
    """Full-bright texels: the eyes, the ray tips, the crown's gems, the scarab's sun, the orbs; in the true form also the linen's seams."""
    if m == "head" and q.face == "front":
        ax = abs(q.x)
        if -4.9 < q.y < -4.15 and 1.0 < ax < 2.0:
            return AMBER                                             # a small ember deep in each hole
    if m == "ray" and (q.box[1] + q.box[4] - q.y) / q.box[4] > (0.55 if TRUE else 0.75):
        return lerp(AMBER, AMBER_W, 0.5)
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
RAYS = [(-4.5, -0.95, 6), (-3.2, -0.65, 8), (-2.0, -0.38, 10), (-0.9, -0.16, 11), (0, 0, 13), (0.9, 0.16, 11), (2.0, 0.38, 10),
        (3.2, 0.65, 8), (4.5, 0.95, 6)]


def model():
    M = Model("sun_king", SIZE, K, colour)
    for side, name in ((-1, "right_leg"), (1, "left_leg")):
        M.part(name, None, (side * 2.25, 12, 0))
        M.limb(name, side, (-2, 0, -2, 4, 11, 4), (-2, 11, -3, 4, 1, 5), (-2.25, 9, -2.25, 4.5, 1, 4.5), mat=("linen", "foot", "gold"))
    M.part("body", None, (0, 12, 0))
    M.box("body", "kilt", -4.5, -2, -2.75, 9, 6, 5.5)
    M.box("body", "apron", -1.5, -1, -3.25, 3, 7.5, 0.5)
    M.box("body", "belt", -4.75, -3, -3, 9.5, 1.5, 6)
    M.box("body", "torso", -4, -13, -2.25, 8, 10.5, 4.5)
    M.box("body", "collar", -5.5, -13.5, -2.75, 11, 3, 5.5)
    M.box("body", "scarab", -1.5, -10, -2.75, 3, 2.5, 0.5)
    M.box("body", "strip", -4.75, -2, -2, 0, 11, 1.5, key="strip_hip")  # torn linen hanging from the belt
    M.box("body", "strip", 4.75, -2, 0.5, 0, 9, 1.5, key="strip_hip2")
    M.part("back_strips", "body", (0, -12, 2.3), (0.08, 0, 0))
    for i, (x, ln) in enumerate(((-3, 15), (-1, 11), (1.5, 17), (3, 12))):
        M.box("back_strips", "strip", x, 0, 0, 1.5, ln, 0, key=f"strip_back{i}")
    M.part("bindings", "body", (0, 0, 0))
    M.box("bindings", "binding", -6, -9, -4, 12, 1.5, 7)
    M.box("bindings", "binding", -6, -6, -4, 12, 1.5, 7)
    M.box("bindings", "binding", -5, -1, -3.5, 10, 1, 6.5)
    M.part("head", "body", (0, -13.5, 0))
    M.box("head", "head", -3.5, -8, -3.5, 7, 8, 7)
    M.box("head", "nemes", -4.25, -7.5, -2.5, 8.5, 3.5, 6.5)
    M.box("head", "nemes", -4.5, -4.5, -2.25, 1.5, 8, 2.5, key="lappet")
    M.box("head", "nemes", 3, -4.5, -2.25, 1.5, 8, 2.5, mirror=True, key="lappet")
    M.box("head", "nemes", -2.5, -3, 3, 5, 5, 1.5, key="queue")
    M.box("head", "uraeus", -0.5, -9, -4.25, 1, 2, 1)
    M.box("head", "brow", -3.5, -6.5, -4, 7, 0.5, 0.5)                # a heavy brow: the eye holes sit in its shadow
    M.box("head", "beard", -0.75, 0, -3.25, 1.5, 3.5, 1.5)
    M.box("head", "band", -3.75, -9.5, -3.75, 7.5, 1.5, 7.5)
    for i, (x, zr, ln) in enumerate(RAYS):
        n = f"ray{i}"
        M.part(n, "head", (x * 0.85, -9.5, -1.5 + abs(x) * 0.55), (-0.22 - 0.05 * abs(x), 0, zr * 0.55))
        a, b = round(ln * 0.7) / 2, round(ln * 1.3) / 2         # whole texels: the root and the point
        M.box(n, "ray", -0.5, -a, -0.5, 1, a, 1, key=f"ray{i}a")
        M.box(n, "ray", -0.25, -a - b, -0.25, 0.5, b, 0.5, key=f"ray{i}b")
    for side, name in ((-1, "right_arm"), (1, "left_arm")):
        M.part(name, "body", (side * 5.5, -11.5, 0))
        M.limb(name, side, (-1.5, -1.5, -1.5, 3, 7, 3), (-1.75, 1, -1.75, 3.5, 1, 3.5), mat=("linen", "gold"))
        fa = name.replace("arm", "forearm")
        M.part(fa, name, (0, 5.5, 0))
        M.limb(fa, side, (-1.5, 0, -1.5, 3, 6, 3), (-1.75, 0.5, -1.75, 3.5, 3, 3.5), (-1.25, 6, -1.5, 2.5, 2.5, 3), mat=("linen", "bracer", "hand"))
        ob = name.replace("arm", "orb")
        M.part(ob, fa, (0, 8.5, -0.5))
        M.limb(ob, side, (-1.5, -1.5, -1.5, 3, 3, 3), mat="orb")
        st = name.replace("arm", "streamer")
        M.part(st, fa, (side * 0.5, 3, 1.5), (0.35, 0, 0))
        M.limb(st, side, (0, -1, 0, 0, 2.5, 16), mat="strip")
    M.part("sarcophagus", None, (0, 24, 0))
    M.box("sarcophagus", "stone", -7.5, -1, -5, 15, 1, 11)
    M.box("sarcophagus", "stone", -6.5, -46, 4, 13, 45, 2)       # tall enough for his crown under the lintel
    M.box("sarcophagus", "stone", -8, -46, -2, 1.5, 45, 7, key="sarc_side")
    M.box("sarcophagus", "stone", 6.5, -46, -2, 1.5, 45, 7, mirror=True, key="sarc_side")
    M.box("sarcophagus", "lintel", -8.5, -49, -2.5, 17, 3, 9)
    for i, (x, ln) in enumerate(((-6, 2), (-3, 3), (0, 4), (3, 3), (6, 2))):
        M.box("sarcophagus", "ray", x - 0.5, -49 - ln, 0.5, 1, ln, 1, key=f"sarc_ray{i}")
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
CROSSED = {"right_arm": ((0, 0, 0), (-0.6, 0, 0.15)), "right_forearm": ((0, 0, 0), (-1.75, -1.3, 0)),
           "left_arm": ((0, 0, 0), (-0.6, 0, -0.15)), "left_forearm": ((0, 0, 0), (-1.95, 1.3, 0))}
STRIDE = {"right_leg": ((0, 0, 0), (-0.45, 0, 0)), "left_leg": ((0, 0, 0), (0.4, 0, 0)), "right_arm": ((0, 0, 0), (-2.4, 0.2, 0.25)),
          "left_arm": ((0, 0, 0), (-0.7, 0, -0.35)), "left_forearm": ((0, 0, 0), (-0.6, 0, 0)), "right_streamer": ((0, 0, 0), (0.6, 0.3, 0)),
          "left_streamer": ((0, 0, 0), (0.9, -0.2, 0)), "back_strips": ((0, 0, 0), (0.6, 0, 0))}
RAISED = {"right_arm": ((0, 0, 0), (-0.7, 0, 0.45)), "left_arm": ((0, 0, 0), (-0.7, 0, -0.45)), "head": ((0, 0, 0), (-0.1, 0, 0)),
          "right_streamer": ((0, 0, 0), (0.3, 0.4, 0)), "left_streamer": ((0, 0, 0), (0.3, -0.4, 0)), "back_strips": ((0, 0, 0), (0.4, 0, 0))}


def previews(M, uv, skins, out):
    from model_preview import preview
    drop = lambda lvl: [p for p in M.parts if not any(p["name"].startswith(s) or p["name"].endswith(s) or s in p["name"] for s in LEVEL_PARTS[lvl])]
    for lvl, pose in ((1, CROSSED), (2, None), (3, None), (4, STRIDE), (5, RAISED)):
        skin, gl = skins[lvl == 5]
        shown = skin.copy()
        shown.alpha_composite(gl)
        preview(drop(lvl), uv, M.size, shown, gl, out.replace(".png", f"_{lvl}.png"), pose=pose, k=K, cell=(420, 560), title=f"Sun-Scoured King {lvl}")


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
    for lvl, pose in ((1, CROSSED), (2, None), (3, None), (4, STRIDE), (5, RAISED)):
        parts = [p for p in M.parts if not any(s in p["name"] for s in LEVEL_PARTS[lvl])]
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
