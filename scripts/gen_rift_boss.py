"""The Sunless One (rift/RiftBoss): its model, skin and glow layers (client/people/SunlessGeometry.java), lang and loot.

Look: a gaunt giant of black iron and burnt flesh that hangs in the air, no legs under its robe. Its head is one eye like
a sun: a ball of fire with a slit pupil, between two banded iron lids that shut over it (phase 3, while nothing can hurt
it) and a crown of flames turning behind it. Under spiked pauldrons the ribs stand open over a furnace heart; arms to the
knees end in molten hands with bone claws and broken shackles; a cape with the eclipse stitched on its back, a tabard,
and a robe that frays away into nothing above the floor.

The renderer draws it twice its size, so it is painted at k = 2 (512 x 512 PNG for a 256 x 256 layout) with half-pixel
boxes: vanilla's texel size.

Glow layers (full bright, added): sunless_one_glow.png always, sunless_one_fury.png from phase 2 (the seams of its armour
catch fire), sunless_one_wrath.png in phase 3 (the eclipse on its cape, the veins of the eye). Seams that are not yet lit
are painted cold in the skin.

Run after gen_rift_monsters.py. Run: python scripts/gen_rift_boss.py [--shots DIR]
(--shots: pictures as in the game, scripts/model_scene.py)
"""
import math
import sys
from pathlib import Path

from PIL import Image

from box_paint import Model, java_method, pack, paint, write_java
from gen_giant_deer import keys, noise
from gen_rift_monsters import A, D, ROOT, S, entry, write

SIZE, K = (256, 256), 2
OPEN, WIDE = 0.87, 1.25  # how far the lids stand back from shut: at rest, and when it stares (SunlessClient)
EYE = (0, -20, -0.5)     # the middle of the eye, model space

IRON = keys((8, 6, 10), (22, 17, 24), (40, 32, 42), (64, 54, 66), (98, 86, 98), (140, 128, 138), n=12)
VOID = keys((4, 2, 8), (14, 7, 20), (28, 13, 36), (48, 22, 56), (76, 38, 84), n=10)
LINING = keys((26, 3, 8), (64, 7, 12), (112, 14, 16), (156, 32, 20), n=8)
CHAR = keys((10, 6, 8), (26, 15, 16), (46, 28, 26), (70, 46, 40), n=8)
BONE = keys((40, 30, 28), (90, 74, 64), (140, 122, 104), (190, 172, 148), (226, 214, 190), n=10)
FIRE = keys((70, 10, 6), (150, 24, 6), (226, 70, 10), (255, 140, 24), (255, 200, 70), (255, 240, 170), (255, 252, 236), n=14)
GOLD = keys((50, 26, 10), (110, 62, 18), (170, 108, 34), (220, 164, 60), (250, 220, 120), n=8)

GLOW = {1: {}, 2: {}, 3: {}}  # layer -> {(tx, ty): rgb}


def pick(r, t):
    return r[max(0, min(len(r) - 1, int(round(t))))]


def light(q):
    """Painted light from above, in ramp steps."""
    ny = q.n[1]
    if ny < -.6:
        return 1.0
    if ny > .6:
        return -1.5
    return (.5 - (q.j + .5) / q.fh) * (1.2 if q.fh >= 8 else .5)


def seam(q, density, salt, period=11):
    """Thin cracks wandering down and across a face."""
    down = ((q.i + int(2.6 * math.sin(q.j * .45 + salt + q.tx * .07))) % period == period // 2
            and noise(q.tx // 5, q.ty // 6, salt) < density)
    across = ((q.j + int(2.2 * math.sin(q.i * .5 + salt * 1.7))) % (period + 4) == 3
              and noise(q.tx // 6, q.ty // 4, salt + 9) < density * .55)
    return down or across


def ember(q, salt, heat=0.0):
    return pick(FIRE, 4 + heat * 4 + noise(q.tx, q.ty, salt) * 2.5)


def across(q):
    """Texels along a face's width, the same on its front and its back."""
    return (q.x if q.face in ("front", "back", "top", "bottom") else q.z) * q.k


# ---------------------------------------------------------------- materials: (rgb or None, layer it shines in or 0)
def m_plate(q, trim=False, salt=29):
    i, j, fw, fh = q.i, q.j, q.fw, q.fh
    big = fw >= 6 and fh >= 6
    side = q.face not in ("top", "bottom")
    if trim and big and side and fh - 5 <= j <= fh - 3:  # a gilt band above the lower edge
        return pick(GOLD, (5.5, 3.5, 1.5)[j - fh + 5] + (noise(i // 2, j, salt) - .5) * 2), 0
    if min(fw, fh) >= 3:
        if i == 0 or j == 0:
            return pick(IRON, 6.5 + noise(q.tx, q.ty, salt)), 0  # the worn edge
        if i == fw - 1 or j == fh - 1:
            return pick(IRON, .5), 0
    if min(fw, fh) >= 10 and i in (2, fw - 3) and j in (2, fh - 3 - (3 if trim and side else 0)):
        return pick(IRON, 9.5), 0  # rivets
    if seam(q, .26, salt):
        return ember(q, salt), 2
    tone = 3 + light(q) + (noise(q.tx, q.ty, salt) - .5) * 1.6 + (noise(q.tx // 3, q.ty // 3, salt + 1) - .5) * 1.6
    return pick(IRON, tone), 0


def m_iron(q):
    rust = noise(q.tx // 2, q.ty // 2, 23) > .7
    tone = 5 + light(q) + (noise(q.tx, q.ty, 24) - .5) * 3
    return (pick(keys((50, 24, 16), (104, 56, 36), (140, 84, 52), n=6), tone - 2) if rust else pick(IRON, tone)), 0


def m_flesh(q, heat=.35, salt=61):
    """Burnt crust, split by seams of fire."""
    if seam(q, heat, salt, 7):
        return ember(q, salt, heat), 1
    tone = 2.5 + light(q) + (noise(q.tx // 2, q.ty // 2, salt) - .5) * 3 + (noise(q.tx, q.ty, salt + 1) - .5) * 1.5
    return pick(CHAR, tone), 0


def m_fore(q):
    return m_flesh(q, .3 + .55 * q.y / 9, 63)  # hotter towards the hand


def m_molten(q):
    """The hands and the heart: more fire than crust."""
    if noise(q.tx // 2, q.ty // 2, 91) < .42 and not seam(q, .6, 92, 5):
        return pick(CHAR, 2 + noise(q.tx, q.ty, 93) * 3), 0
    return pick(FIRE, 4.5 + noise(q.tx // 2, q.ty // 2, 94) * 4 + (noise(q.tx, q.ty, 95) - .5) * 1.5), 1


def m_furnace(q):
    """The back of the open chest, lit by the heart in front of it."""
    if q.face != "front":
        return m_flesh(q, .3, 67)
    heat = max(0.0, 1 - math.hypot(q.X, q.Y + 3.5) / 7.5) + (noise(q.tx // 2, q.ty // 2, 68) - .5) * .12
    if seam(q, .5, 69, 7):
        return ember(q, 69, heat), 1
    if heat > .3:
        return pick(FIRE, heat * 6.5 - 1.5), 1
    return m_flesh(q, .4, 67)


def m_bone(q, base=6.0, salt=17):
    tone = base + light(q) * 1.3 + (noise(q.tx, q.ty, salt) - .5) * 1.6
    if noise(q.tx // 2, q.ty, salt + 3) < .08:
        tone -= 3
    return pick(BONE, tone), 0


def m_finger(q):
    t = (q.y - q.box[1]) / q.box[4]
    if t < .16:
        return ember(q, 21, .2), 1
    return pick(BONE, 1.5 + t * 4 + light(q) * .6 + (noise(q.tx, q.ty, 22) - .5) * 1.5), 0


def m_rib(q):
    """A rib, burnt black towards its broken end and still glowing there."""
    x0, w = q.box[0], q.box[3]
    f = (q.x - x0) / w if w > 1 else 0  # ribs are given for the right side: the end is the high x
    if f > .86:
        return ember(q, 18, .3), 1
    c, _ = m_bone(q, 5.0 - 4 * max(0.0, f - .35) / .5)
    return c, 0


def m_horn(q, long):
    t = -q.y / long  # 0 at the root, 1 at the point
    if t > 1 - 1.25 / long:
        return ember(q, 19, .2), 2
    return pick(BONE, .8 + t * 5.5 + light(q) * .6 + (noise(q.tx, q.ty, 20) - .5) * 1.5), 0


def m_cloth(q, r=VOID, base=3.0, salt=5, motes=.993):
    u = across(q)
    fold = math.sin(u * .75 + 2.2 * noise(int(u // 7), salt)) + .5 * math.sin(u * 1.9 + salt)
    tone = base + fold * 1.3 + light(q) + (noise(q.tx, q.ty, salt) - .5) * 1.2
    if noise(q.tx, q.ty, salt + 2) > motes and q.Y > 12:
        return (190, 36, 26), 1  # sparks caught in the hem
    return pick(r, tone), 0


def torn(q, salt, deep=.55):
    """True where the cloth is gone: long tongues torn out of the lower edge, and pinholes above them."""
    if q.face == "bottom":
        return True
    if q.face == "top":
        return False
    u = round(across(q))
    edge = q.fh * (1 - deep * noise(u // 2, salt) ** 1.5) - 2 * noise(u, salt + 1) - 1
    if q.j > edge:
        return True
    return q.j > edge - 6 and noise(q.tx, q.ty, salt + 2) < .2 * (1 - (edge - q.j) / 6)


def m_tatter(q, salt=41, deep=.55):
    if torn(q, salt, deep):
        return None, 0
    c, s = m_cloth(q, VOID, 2.4, salt)
    if not s and torn(type(q)(**{**vars(q), "j": q.j + 1}), salt, deep) and noise(q.tx, q.ty, salt + 5) < .3:
        return (176, 30, 16), 1  # the frayed edge smoulders
    return c, s


def m_gut(q):
    """The waist: windings of black cloth round the spine."""
    if round(q.y * q.k) % 3 == 0:
        return pick(VOID, 1), 0
    if seam(q, .1, 51, 9):
        return ember(q, 51), 1
    return m_cloth(q, VOID, 3.4, 52, motes=2)


def m_cape(q, end=False):
    """Void cloth lined with dark red; on its back the eclipse: a ring of gold thread, rays, and a shut eye in the dark."""
    if end and torn(q, 43, .6):
        return None, 0
    if q.face == "front":
        return m_cloth(q, LINING, 2.6, 44, motes=2)
    if q.face == "back" and not end:
        dx, dy = q.x, q.y - 6.5
        r, a = math.hypot(dx, dy), math.atan2(dy, dx)
        thread = lambda t: (pick(GOLD, t + (noise(q.tx, q.ty, 45) - .5) * 2), 3)  # noqa: E731
        if 3.5 <= r < 4.5:
            return thread(4.5 if r < 4 else 3)
        if 5.25 <= r < (7.25 if round(a / (math.tau / 16)) % 2 == 0 else 6.25) and abs(math.sin(a * 8)) < .38:
            return thread(3.5)
        if r < 3.5:
            if abs(dy - .25 * (1 - (dx / 2.5) ** 2)) < .3 and abs(dx) < 2.5:
                return thread(5)  # the lid's line
            if .3 < dy < 1.6 and abs(dx) < 2.3 and round(dx * 2) % 2 == 0 and dy < 1.6 - abs(dx) * .3:
                return thread(2.5)  # lashes
            return pick(VOID, .6 + noise(q.tx, q.ty, 46)), 0
    c, s = m_cloth(q, VOID, 3.0, 47)
    if end and not s and q.face == "back" and q.j < 2:
        return pick(GOLD, 2.5 - q.j + noise(q.tx, q.ty, 48) * 1.5), 0  # a stitched band where the two lengths meet
    return c, s


def m_tabard(q):
    if torn(q, 49, .35):
        return None, 0
    if q.face == "front":
        if q.i in (0, q.fw - 1):
            return pick(GOLD, 3.5 + (noise(q.tx, q.ty, 50) - .5) * 3), 0
        dx, dy = q.x, q.y - 3
        r = math.hypot(dx, dy)
        if r < 1.9:  # the Eye, small
            if abs(dx) < .3 and abs(dy) < 1.3:
                return (12, 2, 2), 0
            return (pick(FIRE, 10 - r * 2.5), 1) if r < 1.4 else (pick(GOLD, 4), 0)
        if abs(dx) < .3 and 5.2 < q.y < 8.5 or (abs(q.y - 5.6) < .3 and abs(dx) < 1.3):
            return pick(GOLD, 3), 0
    return m_cloth(q, LINING, 3.4, 53, motes=2)


def m_sigil(q):
    if q.face != "front":
        return pick(GOLD, 2.5 + light(q)), 0
    dx, dy = (q.i + .5 - q.fw / 2) / (q.fw / 2), (q.j + .5 - q.fh / 2) / (q.fh / 2)
    r = math.hypot(dx, dy * .8)
    if r < .55:
        return ((14, 2, 2), 0) if abs(dx) < .2 else (pick(FIRE, 9.5 - r * 5), 1)
    return pick(GOLD, 6 - r * 3 + (noise(q.tx, q.ty, 54) - .5)), 0


def m_link(q):
    """A chain painted on a plane: a ring seen flat, then one seen edge on."""
    if q.face not in ("front", "back"):
        return None, 0
    i, row = int((q.x - q.box[0]) * q.k), q.j % 6
    if not (i in (1, 2) if row in (0, 3, 4, 5) else i in (0, 3)):
        return None, 0
    return m_iron(q)


def m_eye(q):
    """The eye, painted by where a texel lies on the ball: slit pupil, burning iris, a dark ring, then the burnt white
    with veins of fire running back from the iris."""
    r = math.sqrt(q.x * q.x + q.y * q.y + q.z * q.z) or 1.0
    th = math.acos(max(-1.0, min(1.0, -q.z / r)))  # the angle from straight ahead
    a = math.atan2(q.y, q.x)
    px, py = th * math.cos(a), th * math.sin(a)
    slit = .05 + .13 * max(0.0, 1 - (py / .68) ** 2)
    if abs(py) < .68 and abs(px) < slit:
        return ((72, 8, 4) if abs(px) > slit - .045 else (9, 1, 2)), 0
    spoke = math.floor((a + math.pi) / math.tau * 44)
    if th < .98:
        heat = 1 - th / .98
        near = abs(abs(px) - slit) if abs(py) < .68 else math.hypot(px, abs(py) - .68)
        tone = 4.2 + heat * 5.5 + (noise(spoke, 3) - .5) * 3.2 + max(0.0, 1 - near / .16) * 3 + (noise(q.tx, q.ty, 5) - .5)
        return pick(FIRE, tone - (2.5 if th > .86 else 0)), 1
    if th < 1.1:
        return (34, 5, 5), 0
    vein = math.floor((a + math.pi) / math.tau * 30 + .8 * math.sin(th * 5))
    reach = 1.1 + noise(math.floor((a + math.pi) / math.tau * 30), 8) * 1.1
    if noise(vein, 7) < .22 and th < reach:
        return pick(FIRE, 8 - (th - 1.1) * 5), 1
    if noise(vein, 7) > .8 and th < reach + .3:
        return pick(FIRE, 7 - (th - 1.1) * 4), 3
    return m_flesh(q, .12, 71)


def m_lid(q, up):
    """A lid: bands of black iron round the ball, riveted, with a row of hot teeth along the edge that closes."""
    y = q.y if up else -q.y  # the upper lid's own space: y <= 0, z <= 0
    if q.face == ("bottom" if up else "top"):  # the cut at the eye's equator: flat colours, the boxes share this plane
        return (pick(FIRE, 5), 1) if math.hypot(q.x, q.z) > 5.75 else ((8, 4, 6), 0)
    if q.face == "back":
        return (14, 10, 14), 0
    el = math.atan2(-y, -q.z)  # 0 at the edge that closes, pi / 2 over the top
    along = q.z if q.face in ("left", "right") else q.x
    if el < .11:
        return pick(FIRE, 9 if int(math.floor(along * 2 + 100)) % 4 < 2 else 3.5), 1
    if el < .2:
        return pick(IRON, 1), 0
    f = el / .262 % 1
    if f < .16:
        return pick(IRON, .6), 0
    if int(el / .262) == 2 and .4 < f < .62 and int(math.floor(along * 2 + 100)) % 5 == 0:
        return pick(IRON, 10), 0  # rivets
    if seam(q, .2, 31 + up):
        return ember(q, 31), 2
    return pick(IRON, 3.2 + (2.6 if f > .8 else 0) + (noise(q.tx, q.ty, 32) - .5) * 1.8), 0


def m_flame(q, salt):
    """A tongue of fire cut out of a plane: white at the root, red at the tip, sparks torn loose above it."""
    if q.face not in ("front", "back"):
        return None, 0
    fw, fh = q.fw, q.fh
    u = math.floor((q.x - q.box[0]) * q.k) + .5
    t = 1 - (q.j + .5) / fh  # 0 at the root, 1 at the tip
    c = fw / 2 + math.sin(t * 5.5 + salt) * fw * .22 * t
    w = max(.5, fw / 2 * (1 - t) ** .75 * (.82 + .18 * math.sin(t * 11 + salt * 2)))
    d = abs(u - c)
    if d > w:
        return (pick(FIRE, 5), 1) if t > .5 and d < w + 2 and noise(u, q.j, salt) > .93 else (None, 0)
    return pick(FIRE, 2.5 + (1 - t) * (1 - .5 * d / w) * 11), 1


MATERIALS = {k[2:]: v for k, v in list(globals().items()) if k.startswith("m_")}


def cold(c):
    """A seam that is not lit yet."""
    return round(c[0] * .2) + 10, round(c[1] * .06) + 3, round(c[2] * .1) + 4


def colour(m, q):
    name, args = (m, ()) if isinstance(m, str) else (m[0], m[1:])
    c, shine = MATERIALS[name](q, *args)
    if c is None:
        return None
    if shine:
        GLOW[shine][(q.tx, q.ty)] = c
        return cold(c) if shine > 1 else tuple(round(v * .3) for v in c)  # the glow layer is added to the skin
    return c


# ---------------------------------------------------------------- the boxes
class Rig(Model):
    """Model whose unrotated parts take pivots and boxes in model space at rest (y down, ground at 24, -z front)."""
    def __init__(self):
        super().__init__("sunless", SIZE, K, colour)
        self.at = {None: (0, 0, 0)}

    def joint(self, name, parent, pivot, rot=(0, 0, 0)):
        o = self.at[parent]
        self.part(name, parent, tuple(a - b for a, b in zip(pivot, o)), rot)
        self.at[name] = pivot

    def ab(self, pname, mat, x, y, z, w, hh, d, **kw):
        ox, oy, oz = self.at[pname]
        self.box(pname, mat, x - ox, y - oy, z - oz, w, hh, d, **kw)

    def both(self, pname, mat, x, y, z, w, hh, d, tag):
        """A box given for the right side (-x) of a part in the middle, and its mirror image."""
        ox = self.at[pname][0] if pname in self.at else 0
        assert ox == 0
        add = self.ab if pname in self.at else self.box
        add(pname, mat, x, y, z, w, hh, d, key=tag)
        add(pname, mat, -x - w, y, z, w, hh, d, mirror=True, key=tag)


BALL = [(13, 7, 7), (7, 13, 7), (7, 7, 13), (11, 11, 7), (11, 7, 11), (7, 11, 11), (9, 9, 9)]  # a ball of 13, in steps


def sunless():
    m = Rig()
    m.joint("body", None, (0, 8, 0))
    # hips: a belt with the Eye for a buckle, tassets, and the waist wound in black round the spine
    m.ab("body", ("plate", True), -5, 6, -3, 10, 3, 6)
    m.ab("body", "sigil", -1.5, 5.5, -3.5, 3, 4, .5)
    m.both("body", ("plate", True), -7, 6.5, -2.5, 2, 5, 5, "tasset")
    m.ab("body", "gut", -3, .5, -1.5, 6, 5.5, 3.5)
    for i, y in enumerate((.75, 2.75, 4.5)):
        m.ab("body", ("bone", 4.0), -1, y, 2, 2, 1.5, 2, key="vertebra")
    # the chest: a furnace behind ribs that stand open, wider the lower they sit
    m.ab("body", "furnace", -6, -8, 0, 12, 9, 4.5)
    m.ab("body", ("flesh", .5), -5, 0, -4, 10, 1, 4)
    for k in range(4):
        y = -7.5 + 2 * k
        m.both("body", ("bone", 4.0), -7, y, -4, 1, 1, 4.5, f"rib_side{k}")
        m.both("body", "rib", -6.5, y, -5, 4 - .5 * k, 1, 1, f"rib{k}")
        m.both("body", "rib", -3 - .5 * k, y + .5, -5, .5, 1, 1, f"rib_hook{k}")
    m.ab("body", "rib", -1, -8, -5, 2, 2.5, 1, key="sternum")
    m.joint("heart", "body", (0, -3.5, -1.75))
    m.box("heart", "molten", -2.5, -2.5, -1.75, 5, 5, 3.5)
    # the yoke and a high collar behind the eye
    m.ab("body", ("plate", True), -7, -10, -4.5, 14, 2, 9.5)
    m.ab("body", "plate", -4, -13, 3.5, 8, 3, 1.5)
    m.both("body", "plate", -5.5, -12, .5, 1.5, 2, 4.5, "collar")
    # pauldrons in three lames, three horns on each
    m.both("body", ("plate", True), -11.5, -11, -4.5, 5, 3.5, 10, "pauldron")
    m.both("body", "plate", -11, -12.5, -3.5, 4, 1.5, 8, "pauldron_up")
    m.both("body", "plate", -12, -7.5, -4, 4, 1.5, 9, "pauldron_low")
    horns = [((-7.75, -12.5, 0), -.12, [(1.5, 3), (1, 2)]), ((-9.5, -12.5, .5), -.3, [(2, 4), (1.5, 3), (1, 2.5)]),
             ((-11.25, -11, 0), -.65, [(1.5, 3), (1, 2.5)])]
    for side, sx in (("right", 1), ("left", -1)):
        for i, ((x, y, z), lean, steps) in enumerate(horns):
            name = f"{side}_horn{i}"
            m.joint(name, "body", (x * sx, y, z), (0, 0, lean * sx))
            long, up = sum(s[1] for s in steps), 0
            for j, (w, hh) in enumerate(steps):
                m.box(name, ("horn", long), -w / 2, -up - hh, -w / 2, w, hh, w, mirror=sx < 0, key=f"horn{i}.{j}")
                up += hh

    # the neck: bare vertebrae and two cords
    m.joint("neck", "body", (0, -10, 1))
    m.ab("neck", ("bone", 4.5), -1.5, -11.5, -.5, 3, 1.5, 3)
    m.ab("neck", ("bone", 4.5), -1, -13, 0, 2, 1.5, 2)
    m.ab("neck", ("bone", 4.5), -1.5, -14, -.5, 3, 1, 3)
    m.both("neck", ("flesh", .5), -2.5, -13.5, .5, 1, 3.5, 1, "cord")

    # the head: the eye, its lids, the crown of flame
    m.joint("head", "neck", EYE)
    for w, hh, d in BALL:
        m.box("head", "eye", -w / 2, -hh / 2, -d / 2, w, hh, d)
    for name, up in (("lid_upper", True), ("lid_lower", False)):
        m.part(name, "head", (0, 0, 0), (-OPEN if up else OPEN, 0, 0))
        for w, hh, d in BALL:  # the ball's quarter, half a pixel bigger
            w, hh, d = w + 1, hh / 2 + .5, d / 2 + .5
            m.box(name, ("lid", up), -w / 2, -hh if up else 0, -d, w, hh, d)
    m.part("corona", "head", (0, 0, 2.5))
    for k in range(RAYS):
        a = k / RAYS * math.tau
        m.part(f"ray{k}", "corona", (7.5 * math.sin(a), -7.5 * math.cos(a), 0), (0, 0, a))
        long = (12, 7, 9.5)[k % 3]
        m.box(f"ray{k}", ("flame", k % 3 * 2.1), -2, -long, 0, 4, long, 0, key=f"ray_{k % 3}")
    m.part("halo", "head", (0, 0, 3.5))
    for k in range(RAYS):
        a = (k + .5) / RAYS * math.tau
        m.part(f"flare{k}", "halo", (6.5 * math.sin(a), -6.5 * math.cos(a), 0), (0, 0, a))
        m.box(f"flare{k}", ("flame", 4 + k % 2 * 1.3), -1.5, -5, 0, 3, 5, 0, key=f"flare_{k % 2}")

    # arms to the knees: wrapped shoulder, plate, a burning forearm in a vambrace, a broken shackle, a hand of claws
    for side, sx in (("right", 1), ("left", -1)):
        def box(pname, mat, x, y, z, w, hh, d, tag, sx=sx, side=side):
            m.box(pname, mat, x if sx > 0 else -x - w, y, z, w, hh, d, mirror=sx < 0, key=f"{pname.replace(side, 'arm')}.{tag}")
        arm, fore, claws, chain = (f"{side}_{n}" for n in ("arm", "fore", "claws", "chain"))
        m.joint(arm, "body", (-9.5 * sx, -7.5, .5), (0, 0, .1 * sx))
        box(arm, ("flesh", .3), -1.5, 0, -1.5, 3, 10, 3, "bone")
        box(arm, "cloth", -2, 0, -2, 4, 3, 4, "wrap")
        box(arm, "plate", -2, 4, -2, 4, 3.5, 4, "rerebrace")
        box(arm, "plate", -1, 8.5, 1.5, 2, 2, 1.5, "couter")
        box(arm, ("horn", 2.0), -.5, 9, 3, 1, 1, 2, "spike")
        m.part(fore, arm, (0, 10, 0), (-.2, 0, 0))
        box(fore, "fore", -1.5, 0, -1.5, 3, 9, 3, "bone")
        box(fore, ("plate", True), -2, 2, -2, 4, 5, 4, "vambrace")
        box(fore, "plate", -3, 2.5, -.5, 1, 4, 1, "fin")
        box(fore, "plate", -3.5, 2, -.5, .5, 2, 1, "fin_tip")
        box(fore, "iron", -2.5, 7.5, -2.5, 5, 1, 5, "shackle")
        m.part(chain, fore, (-2.5 * sx, 8.5, 0), (.2, 0, -.1 * sx))
        box(chain, "link", -1, 0, 0, 2, 7, 0, "links")
        m.part(claws, fore, (0, 9, 0), (-.3, 0, 0))
        box(claws, "molten", -2, 0, -1, 4, 2.5, 2, "palm")
        for i, (x, long) in enumerate(((-2.5, 5), (-1, 6), (.5, 5))):
            box(claws, "finger", x, 2.5, -.5, 1, long - 1.5, 1, f"finger{i}")
            box(claws, ("bone", 8.0), x + .25, 1 + long, -.25, .5, 1.5, .5, f"claw{i}")
        box(claws, "finger", 1.5, 1.5, -1.75, 1, 3, 1, "thumb")
        box(claws, ("bone", 8.0), 1.75, 4.5, -1.5, .5, 1, .5, "thumb_claw")

    # the robe: a column, hip drapes, and a hem that frays away to nothing; a tabard over it
    m.joint("skirt", "body", (0, 9, 0))
    m.ab("skirt", "cloth", -4.5, 9, -3, 9, 8, 6)
    m.both("skirt", ("tatter", 37, .3), -6, 9, -3.5, 2, 7, 7, "drape")
    m.joint("tatter", "skirt", (0, 17, 0))
    m.ab("tatter", "tatter", -5.5, 17, -3.5, 11, 7, 7)
    m.ab("tatter", ("tatter", 38, .7), -4, 17, -1.5, 8, 6.5, 0)
    m.ab("tatter", ("tatter", 39, .7), -4, 17, 1.5, 8, 7, 0)
    m.ab("tatter", ("tatter", 40, .7), 0, 17, -3, 0, 6, 6)
    m.joint("tabard", "body", (0, 9, -3.5))
    m.ab("tabard", "tabard", -2.5, 9, -3.75, 5, 10.5, .5)

    # the cape, in two lengths
    m.joint("cape", "body", (0, -9.5, 5.75), (.16, 0, 0))
    m.box("cape", "cape", -8, 0, 0, 16, 13, .5)
    m.part("cape_end", "cape", (0, 13, 0), (.1, 0, 0))
    m.box("cape_end", ("cape", True), -9.5, 0, 0, 19, 15, .5)
    return m


RAYS = 12


def build():
    for g in GLOW.values():
        g.clear()
    m = sunless()
    uv = pack(m.parts, *SIZE)
    skin = paint(m.parts, uv, SIZE, K)
    glows = {}
    for n, name in ((1, "glow"), (2, "fury"), (3, "wrath")):
        im = Image.new("RGBA", skin.size, (0, 0, 0, 0))
        for at, c in GLOW[n].items():
            im.putpixel(at, (*c, 255))
        assert im.getbbox(), name
        glows[name] = im
    return m, uv, skin, glows


def save(m, uv, skin, glows):
    tex = A / "textures/entity/rift"
    skin.save(tex / "sunless_one.png")
    for name, im in glows.items():
        im.save(tex / f"sunless_one_{name}.png")
    write_java(ROOT / "src/main/java/com/mechanical/client/people/SunlessGeometry.java", "com.mechanical.client.people",
               "SunlessGeometry", "scripts/gen_rift_boss.py", [java_method("sunless", m.parts, uv, SIZE)])
    write(D / "loot_table/entities/sunless_one.json", {"type": "minecraft:entity", "pools": [
        entry(S + "umbrite_ingot", None, 3, 5), entry(S + "runed_shard", None, 6, 10), entry(S + "rough_eyestone", None, 2, 3),
        entry(S + "sunless_coin", None, 4, 8)], "random_sequence": S + "entities/sunless_one"})


# ---------------------------------------------------------------- pictures
def sided(pose):
    """A pose given for the right side ("~arm": (offset, rotation)), and mirrored for the left."""
    out = {}
    for k, (o, (rx, ry, rz)) in pose.items():
        out["right_" + k[1:]] = (o, (rx, ry, rz))
        out["left_" + k[1:]] = (o, (rx, -ry, -rz))
    return out


def lids(angle):
    return {"lid_upper": ((0, 0, 0), (OPEN - angle, 0, 0)), "lid_lower": ((0, 0, 0), (angle - OPEN, 0, 0))}


# What SunlessClient's setupAnim does, for the pictures.
STARE = {"body": ((0, 0, 0), (-.2, 0, 0)), "skirt": ((0, 0, 0), (.2, 0, 0)), "tabard": ((0, 0, 0), (.2, 0, 0)),
         "neck": ((0, 0, 0), (.1, 0, 0)), "head": ((0, 0, 0), (.1, 0, 0)), "cape": ((0, 0, 0), (.35, 0, 0)),
         "cape_end": ((0, 0, 0), (.2, 0, 0)), **lids(WIDE),
         **sided({"~arm": ((0, 0, 0), (-1.25, 0, .55)), "~fore": ((0, 0, 0), (-.5, 0, 0)), "~claws": ((0, 0, 0), (.5, 0, 0)),
                  "~chain": ((0, 0, 0), (1.75, 0, -.55))})}
SHUT = lids(0)
STRIKE = {"right_arm": ((0, 0, 0), (-2.0, 0, 0)), "right_fore": ((0, 0, 0), (-.4, 0, 0)), "right_chain": ((0, 0, 0), (2.4, 0, 0)),
          "body": ((0, 0, 0), (.1, 0, 0)), "skirt": ((0, 0, 0), (.05, 0, 0)), "cape": ((0, 0, 0), (.3, 0, 0))}


def shots(m, uv, skin, glows, out):
    """The Sunless One as the game draws it, on the tiles of its arena: scripts/model_scene.py."""
    import numpy as np
    import model_scene as ms
    out = Path(out)
    out.mkdir(parents=True, exist_ok=True)
    block = lambda n: np.asarray(Image.open(A / f"textures/block/rift/{n}.png").convert("RGBA")).astype(float)  # noqa: E731
    faces = []
    for k in range(8):  # the pillars of the fight, nearer than they stand
        a = math.radians(k * 45 + 22.5)
        x, z = round(math.cos(a) * 14), round(math.sin(a) * 14)
        for dx, dz in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)):
            for y in range(12):
                faces += ms.block(x + dx, y, z + dz, block("pillar"), sides=((0, 0, 1), (0, 0, -1), (1, 0, 0), (-1, 0, 0)))
            faces += ms.block(x + dx, 12, z + dz, block("chiseled"))
    hall = dict(faces=faces, at=(0, 0), shadow=0.0)
    rift = dict(floor=block("tiles"), sky=((10, 3, 8), (60, 14, 12)), amb=(.8, .72, .72))
    phase = {1: glows["glow"], 2: Image.alpha_composite(glows["glow"], glows["fury"])}
    phase[3] = Image.alpha_composite(phase[2], glows["wrath"])

    def boss(pose=None, ph=1, yaw=-.3):
        return ms.actor(m.parts, uv, skin, K, phase[ph], pose, 2.0, yaw=yaw, shadow=1.8)

    def shot(actors, eye, look, fov=70.0):
        return ms.render([*actors, hall], eye, look, fov=fov, **rift)

    man = ms.steve((2.4, -2.4), 2.7)
    pics = {
        "hero": shot([boss(), man], (4.2, 1.7, -7.2), (0, 3.6, 0)),
        "front": shot([boss(yaw=0)], (0, 3.4, -9.5), (0, 3.4, 0)),
        "side": shot([boss(yaw=0)], (10, 3.4, 0), (0, 3.4, 0)),
        "back": shot([boss(yaw=0)], (-3.5, 3.4, 9.5), (0, 3.4, 0)),
        "eye": shot([boss(yaw=0)], (1.6, 5.0, -3.6), (0, 5.45, 0)),
        "chest": shot([boss(yaw=0)], (1.5, 3.4, -3.4), (0, 3.6, 0)),
        "hand": shot([boss(yaw=0)], (3.4, 1.4, -2.8), (1.3, 1.3, 0)),
        "below": shot([boss(yaw=0)], (1.2, 1.7, -3.4), (0, 4.6, 0), 80),
        "stare": shot([boss(STARE), man], (4.2, 1.7, -7.2), (0, 3.8, 0)),
        "strike": shot([boss(STRIKE), man], (4.2, 1.7, -7.2), (0, 3.6, 0)),
        "phase2": shot([boss(ph=2), man], (4.2, 1.7, -7.2), (0, 3.6, 0)),
        "shut": shot([boss(SHUT, 3), man], (4.2, 1.7, -7.2), (0, 3.6, 0)),
        "gathering": shot([boss(STARE, 3), man], (4.2, 1.7, -7.2), (0, 3.8, 0)),
        "shut_eye": shot([boss(SHUT, 3, 0)], (1.6, 5.0, -3.6), (0, 5.45, 0)),
        "cape": shot([boss(ph=3, yaw=0)], (-1.2, 3.6, 5.5), (0, 3.6, 0)),
    }
    for name, im in pics.items():
        im.save(out / f"{name}.png")
    ms.sheet([(n, pics[n]) for n in ("hero", "front", "side", "back")], out / "sheet_views.png")
    ms.sheet([(n, pics[n]) for n in ("eye", "chest", "hand", "below")], out / "sheet_detail.png")
    ms.sheet([(n, pics[n]) for n in ("stare", "strike", "phase2", "shut", "gathering", "cape")], out / "sheet_fight.png", cols=3)
    skin.save(out / "skin.png")


LANG = {
    "entity.mechanical.sunless_one": "The Sunless One",
    "message.mechanical.rift.boss_wakes": "The Eye turns its whole regard on you. The Sunless One rises",
    "message.mechanical.rift.boss_pillars": "The pillars groan. There will be less to hide behind",
    "message.mechanical.rift.boss_open": "The Eye closes against you. Strike it while it gathers its light",
}


def add_lang():
    import json
    path = A / "lang/en_us.json"
    data = json.loads(path.read_text(encoding="utf-8"))
    data.update(LANG)
    path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


if __name__ == "__main__":
    made = build()
    if "--shots" in sys.argv:  # pictures only: nothing in the mod is written
        shots(*made, sys.argv[sys.argv.index("--shots") + 1])
    else:
        save(*made)
        add_lang()
    print(f"rift boss ok ({len(made[0].parts)} parts, {sum(len(p['cubes']) for p in made[0].parts)} boxes)")
