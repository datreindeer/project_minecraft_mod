"""The Giant Deer (wildlife.GiantDeer, Megaloceros, a forest mini-boss): model geometry (Java), skin, flesh skins and the
two glow layers, all from the one table below.

Look: an old lord of the forest. A deep chest under a dark shoulder hump, tucked loins, hind legs with a real hock, cloven
hooves; a two-part neck with a shaggy dark throat mane; a long head with heavy brows, a jaw that opens when it bellows;
and the antlers: a beam out of each burr, sweeping out, back and up into a cupped palm of three plates with tines fanning
from its upper rim, a forked brow tine, runes carved across the palms, moss in the cups and beard lichen hanging from them.
The two antlers are not alike: the right one has a snapped tine and its own lichen. Coat after the cave paintings: fawn
with a dark hump, a dark stripe behind the shoulder, a dark collar, pale belly and rump patch, dark legs; old claw scars on
the left flank.

The renderer draws the model twice its size, so it is painted at k = 2 (512 x 512 PNG for a 256 x 256 layout) with
half-pixel boxes: the giant keeps vanilla's texel size.

Glow layers (client.wildlife.AngryEyesLayer): giant_deer_eyes.png (the eyes, red while it charges), giant_deer_runes.png
(the runes and tine tips, always, faint).

Run: python scripts/gen_giant_deer.py [--shots DIR]   (--shots: pictures as in the game, scripts/model_scene.py)
Standalone; before gen_aged_textures / gen_registry.
"""
import math
import sys
from pathlib import Path

from PIL import Image

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
from box_paint import Model, java_method, paint, write_java   # noqa: E402
from critter_paint import mm, pack, world                     # noqa: E402

ROOT = HERE.parent
TEX = ROOT / "src/main/resources/assets/mechanical/textures/entity"
SIZE, K = (256, 256), 2
RAISE = 1.5  # the body stands this much higher than the first layout the markings were laid out on
HALF_PI = math.pi / 2


def keys(*stops, n):
    """A ramp of n colours through the stops."""
    out = []
    for i in range(n):
        f = i / (n - 1) * (len(stops) - 1)
        a, b = stops[min(int(f), len(stops) - 2)], stops[min(int(f), len(stops) - 2) + 1]
        t = f - min(int(f), len(stops) - 2)
        out.append(tuple(round(a[c] + (b[c] - a[c]) * t) for c in range(3)))
    return out


# tone 0..13: 2-3 the chocolate of hump and mane, 5 the back, 7 the flank, 10-11 the belly, 12-13 the rump patch
COAT = keys((27, 17, 12), (58, 37, 23), (101, 69, 42), (148, 108, 68), (186, 146, 98), (216, 188, 142), (238, 224, 192),
            (248, 242, 226), n=27)  # two colours a tone: fur(t)
BONE = keys((50, 38, 26), (98, 78, 54), (148, 126, 92), (190, 170, 130), (218, 202, 166), (238, 228, 200), (250, 246, 230), n=12)
MOSS = keys((30, 52, 24), (52, 92, 34), (86, 136, 48), (136, 180, 76), n=6)
LICHEN = keys((70, 92, 70), (120, 148, 116), (176, 198, 166), n=5)
HOOF = keys((12, 10, 9), (34, 29, 26), (70, 62, 56), n=5)
NOSE = keys((10, 8, 8), (30, 24, 24), (64, 52, 50), n=4)
SCAR, SCAR_EDGE = (204, 156, 134), (92, 58, 42)
EAR_IN = keys((120, 84, 70), (206, 170, 146), (232, 208, 186), n=4)
EYE = dict(lid=(22, 15, 11), amber=(168, 116, 44), amber_dark=(112, 74, 30), pupil=(12, 9, 8), glint=(255, 246, 220))
RUNE, TIP, TIP_LOW = (40, 150, 80), (120, 210, 120), (22, 64, 40)
ANGRY, ANGRY_RIM = (255, 36, 24), (255, 140, 110)

GLOW = {"eyes": {}, "runes": {}}
MAT = {}  # (tx, ty) -> material, for the flesh skins


def noise(*v):
    n = 0x9e3779b9
    for a in v:
        n = ((n ^ (int(math.floor(a)) & 0xffffffff)) * 0x01000193) & 0xffffffff
        n ^= n >> 15
        n = (n * 0x85ebca6b) & 0xffffffff
        n ^= n >> 13
    return (n & 1023) / 1023


def smooth(t):
    t = max(0.0, min(1.0, t))
    return t * t * (3 - 2 * t)


def ramp(r, t):
    return r[max(0, min(len(r) - 1, int(round(t))))]


def fur(t):
    return ramp(COAT, t * 2)


# ---------------------------------------------------------------- shading shared by the materials (in ramp steps)
def strand(q, salt=0, long=3):
    """Hair: clumps one texel wide and a few long, lying down the sides and back along the top (-1, 0 or +1)."""
    k = q.k
    if q.face in ("top", "bottom"):
        u, v = q.x * k, q.z * k
    elif q.face in ("left", "right"):
        u, v = q.z * k, q.y * k
    else:
        u, v = q.x * k, q.y * k
    n = noise(u, (v + noise(u, salt + 1) * long) / long, salt)
    return -1 if n < .15 else 1 if n > .86 else 0


def light(q, amt=1.0):
    """Painted light from above: what faces up a step lighter, undersides darker, a soft fall down tall sides, and a
    shadowed lowest row."""
    ny = q.n[1]
    if ny < -.6:
        return .7 * amt
    if ny > .6:
        return -1.4 * amt
    g = (.5 - (q.j + .5) / q.fh) * (1.1 if q.fh >= 8 else .5)
    return (g - (.7 if q.j == q.fh - 1 and q.fh >= 4 else 0)) * amt


def coat(q, t, salt=0, hair=1.0):
    return ramp(COAT, (t + light(q)) * 2 + strand(q, salt) * hair)


# ---------------------------------------------------------------- materials
def body_tone(q):
    """The coat over body and thighs, from the texel's place on the animal (model space at rest)."""
    X, Y, Z = q.X, q.Y + RAISE, q.Z
    side = abs(q.n[0]) > .6
    t = 7.2 - 2.4 * smooth((5.5 - Y) / 5) + 3.6 * smooth((Y - 9.5) / 4)
    if q.n[1] > .6:
        t = 11
    # the hump's dark saddle running down over the shoulders
    t -= 3.0 * smooth((6.5 - Y) / 5) * smooth((-1.5 - Z) / 4)
    # the cave painters' stripe: a dark band running down and back from the withers, behind the shoulder
    s = (Z + 4.2) - (Y - 2.0) * .5
    if side and abs(s) < 1.0 and 2.5 < Y < 11.5:
        t = min(t, 2.4 + abs(s) * 1.8)
    # pale rump patch round the tail, with a dark rim
    if Z > 8:
        d = math.hypot(X / 4.8, (Y - 6.5) / 4.6) if q.n[2] > .6 else math.hypot((13.4 - Z) / 2.2, (Y - 6.5) / 4.2) if side else 9
        if d < 1.0:
            t = 12.4
        elif d < 1.25:
            t = min(t, 6.0)
    if q.n[2] < -.6:  # the chest: the dark collar runs down onto it
        t = min(t, 3.0 + 4.5 * smooth((Y - 5) / 5))
    return t


def scar(q):
    """Three old claw marks across the left flank."""
    Y = q.Y + RAISE
    if q.n[0] < .6 or not (-2.5 < q.Z < 5.5 and 4.5 < Y < 10):
        return None
    for c, top, bottom in ((-0.5, 5, 9), (1.25, 4.75, 9.75), (3, 5.5, 9.25)):
        u = q.Z - c - (Y - 7) * .45
        if top < Y < bottom:
            if abs(u) < .3:
                return SCAR
            if abs(u) < .8 and u < 0:
                return SCAR_EDGE
    return None


def m_fur(q):
    return scar(q) or coat(q, body_tone(q), 1)


def m_hump(q):
    t = 2.6 + .9 * smooth((q.Z + 4) / 6) + (1.4 if q.n[1] < -.6 and noise(q.X * 2, q.Z * 2, 5) > .78 else 0)  # frosted tips
    if q.n[1] < -.6 and q.Z < -3:  # moss along the ridge, with the flowers that follow it
        b = noise(q.X * .7 + 3, q.Z * .7, 11) + .25 * noise(q.X * 2, q.Z * 2, 12)
        if b > .72:
            f = noise(q.X * 2, q.Z * 2, 13)
            if f > .955:
                return (244, 244, 236) if f > .975 else (104, 150, 240)
            return ramp(MOSS, 1.2 + 3.6 * noise(q.X * 2, q.Z * 2, 14))
    return coat(q, t, 2, 1.2)


def m_tail(q):
    if q.face == "front" or q.face == "bottom":
        return coat(q, 12.5, 3, .5)
    stripe = q.face == "back" and abs(q.x) < .5
    return coat(q, 3.4 if stripe or q.face == "top" else 12, 3, .5)


def m_neck(q):
    """Both neck parts: -z is the throat, +z the nape; darker down towards the collar."""
    Y = q.Y + RAISE
    t = 6.6 - 2.2 * smooth((Y - .5) / 5)
    if q.face == "back":
        t -= 2.2
    if q.face == "top":
        t -= 1.6  # the ledge where the neck narrows: no bright rim
    if q.face == "front":
        t = min(t, 4.4)  # the mane's dark runs down the throat
    return coat(q, t, 4)


def m_crest(q):
    return coat(q, 2.4 + (1.6 if q.face == "back" and noise(q.x * 2, q.y, 6) > .7 else 0), 5, 1.2)


def m_mane(q):
    """The throat mane: long dark hair."""
    return fur(3.0 + strand(q, 7, 5) * .6 + light(q, .6))


def fringe(q, salt, base=2.8, gaps=.14):
    """Hanging hair on a flat plane: strands of uneven length with gaps between them."""
    col = q.i
    length = q.fh * (.42 + .58 * noise(col, salt))
    if q.j >= length or noise(col, salt + 1) < gaps:
        return None
    tip = q.j / max(1.0, length)
    return fur(base + 2.8 * tip * tip + (noise(col, q.j // 3, salt + 2) - .5) * 1.4)


def m_fringe(q):
    return fringe(q, 21 + int(q.box[2]))


def m_beard(q):
    return fringe(q, 33, base=3.0, gaps=.2)


def m_head(q):
    x, y, z = q.x, q.y, q.z
    t = 6.0
    if q.face == "top":
        t = 5.8 if abs(x) > 1 else 4.2 if z > -6 else 3.4  # the dark blaze down the bridge of the nose
    elif q.face == "bottom":
        t = 10.5
    elif q.face in ("left", "right"):
        if z > -6.2:  # skull: a pale ring round the eye, the dark tear line under its front corner
            d = math.hypot((z + 4.5) / 2.0, (y + 2.5) / 1.6)
            t = 9.4 if d < 1.45 else 6.2 - 1.2 * smooth((-1.5 - y) / 2)
            if -7 < z < -5.2 and abs((y + 1.4) - (-5.6 - z) * .5) < .4:
                t = 2.6
            if y > .25:
                t = 9.6  # jaw line
        else:  # muzzle: darkening to the nose, a pale lip
            t = 5.4 - 2.4 * smooth((-10 - z) / 3.5)
            if y > .5:
                t = 10.6
    elif q.face == "front":
        t = 5.2 if abs(x) > 1 else 3.6
    return coat(q, t, 9, .7)


def m_brow(q):
    return coat(q, 3.6 + (1.2 if q.face == "top" else 0), 10, .5)


def m_jaw(q):
    t = 10.8 if q.face in ("bottom", "front") or q.z < -9 else 8.6
    if q.face == "top":
        return (96, 40, 44)  # the mouth, seen when it bellows
    return coat(q, t, 11, .6)


def m_nose(q):
    if q.face == "front":
        if q.j in (1, 2) and q.i in (1, q.fw - 2):
            return NOSE[0]  # nostrils
        return ramp(NOSE, 2.4 - q.j * .7)
    return ramp(NOSE, 1.2 + (1 if q.face == "top" else 0))


def m_eye(q):
    """A heavy lid over an amber eye; the eye itself glows red in the eyes layer while the deer charges."""
    if q.face not in ("left", "right"):
        return EYE["lid"]
    i = q.i if q.face == "left" else q.fw - 1 - q.i  # 0 = the front corner
    if q.j == 0:
        return EYE["lid"]
    if q.j == 1:
        c = (EYE["amber"], EYE["pupil"], EYE["pupil"], EYE["amber_dark"])[i]
        GLOW["eyes"][(q.tx, q.ty)] = ANGRY if c == EYE["pupil"] else ANGRY_RIM
        return EYE["glint"] if i == 1 else c
    c = (EYE["lid"], EYE["amber_dark"], EYE["amber_dark"], EYE["lid"])[i]
    if c != EYE["lid"]:
        GLOW["eyes"][(q.tx, q.ty)] = ANGRY_RIM
    return c


def m_ear(q):
    if q.face == "front":
        rim = q.i in (0, q.fw - 1) or q.j == 0
        return fur(3.4) if rim else ramp(EAR_IN, 1 + 2 * noise(q.i, q.j // 2, 15) + (1 if q.j > q.fh * .6 else 0))
    return coat(q, 4.2 - 1.4 * smooth((-3.5 - q.y) / 2.5), 16, .6)


def leg_tone(q, knee):
    """Fawn at the top, darkening to chocolate stockings below the knee."""
    t = min(body_tone(q), 7.4) - 4.6 * smooth((q.Y - (knee - 5)) / 5)
    if q.n[2] > .6 and q.Y < knee:
        t += 1.6  # paler behind
    return max(2.0, t)


def m_foreleg(q):
    return coat(q, leg_tone(q, 19.0), 17, .8)


def m_hindleg(q):
    return coat(q, leg_tone(q, 18.5), 18, .8)


def m_knee(q):
    return coat(q, 2.6 + (1.3 if q.j == 0 and q.face not in ("top", "bottom") else 0), 19, .5)


def m_shin(q):
    tendon = q.face == "back" and q.fw >= 3 and q.i in (q.fw // 2 - 1, q.fw // 2)
    return coat(q, 2.2 + (1.2 if tendon else 0), 20, .6)


def m_hoof(q):
    if q.face == "bottom":
        return HOOF[0]
    if q.face == "top":
        return fur(4.5)
    if q.j == 0:
        return fur(5.6 + noise(q.tx, 22))  # the pale hair of the coronet
    shine = q.face in ("front", "left", "right") and q.i == 1 and q.j < q.fh - 1
    return ramp(HOOF, 1.6 + (1.6 if shine else 0) - (.8 if q.j == q.fh - 1 else 0) + (.6 if q.face == "front" else 0))


def m_dewclaw(q):
    return ramp(HOOF, 1.5 + (1 if q.j == 0 else 0))


# ---- antlers
GLYPHS = ["X.X/X.X/.X./.X./.X.",  # algiz, the elk
          ".X./XXX/.X./.X./.X.", "XX./X.X/XX./X.X/X.X", "X../XX./X.X/X.X/X.X", ".X./X.X/.X./X.X/X.X",
          "X.X/XXX/X.X/X.X/X.X", ".X./XX./.X./.XX/.X.", "XX./X.X/XX./X.X/XX."]


def rune_at(q, salt):
    """Big runes carved in a row across a palm plate, two texels a stroke, standing upright on the rising plate:
    1 = a carved texel, 2 = the shadowed lip under a stroke."""
    n = q.fw // 8

    def carved(i, j):
        if n < 1 or not (0 <= i < n * 8 and 0 <= j < 10) or i % 8 >= 6:
            return False
        cell = i // 8
        g = GLYPHS[0 if (cell + salt) % 3 == 0 else 1 + int(noise(cell, salt) * 6.99)]
        return g.split("/")[j // 2][(i % 8) // 2] == "X"
    i, j = q.i - (q.fw - (n * 8 - 2)) // 2, (q.fh - 1 - q.j) - (q.fh - 10) // 2
    return 1 if carved(i, j) else 2 if carved(i, j - 1) else 0


def reach(q):
    """0 at the skull, 1 at the far tines: how far out along the antler a texel sits."""
    return smooth((math.hypot(q.X, min(0.0, q.Y + 15.5)) - 3) / 26)


def moss(q, amount):
    b = noise(q.X * .5, q.Y * .5, q.Z * .5, 31) + .2 * noise(q.x * 2, q.z * 2, 32)
    return ramp(MOSS, .6 + 3.2 * noise(q.x * 2, q.y * 2, q.z * 2, 33)) if b > 1.1 - amount else None


def m_burr(q):
    pearl = (q.i + q.j) % 2 == 0
    return ramp(BONE, 1.2 + (1.6 if pearl else 0) + light(q, .5))


def m_beam(q):
    if q.face == "top":
        g = moss(q, .34)
        if g:
            return g
    ridge = (q.j % 2 == 0) if q.face not in ("left", "right") else (q.i % 2 == 0)
    pearl = noise(q.tx, q.ty, 34) > .86
    return ramp(BONE, 2.6 + 2.2 * reach(q) + (-.9 if ridge else 0) + (1.6 if pearl else 0) + light(q, .6))


def m_palm(q):
    """A palm plate: growth grooves fanning to the tines, a worn pale rim, runes carved across the face that looks
    forward, moss where the plates cup."""
    out = reach(q)
    t = 4.6 + 2.6 * out
    flat = q.face in ("top", "bottom")
    if flat:
        rim = q.i in (0, q.fw - 1) or q.j in (0, q.fh - 1)
        groove = (q.i + (q.j // 5)) % 4 == 0 and not rim
        if q.face == "top":
            r = rune_at(q, int(q.box[5] * 2) + (7 if q.X < 0 else 0))
            if r == 1:
                GLOW["runes"][(q.tx, q.ty)] = RUNE
                return ramp(BONE, 1.0)
            if r == 2:
                return ramp(BONE, t - 2.6)
            g = moss(q, .36) if q.key.endswith("palm_a.0") and q.j < 7 else None
            if g:
                return g
        elif groove and noise(q.i, q.j // 3, 36) > .8:
            GLOW["runes"][(q.tx, q.ty)] = TIP_LOW  # the growth grooves glow faintly underneath
        t += (1.2 if rim else -1.3 if groove else 0) - (1.2 if q.face == "bottom" else 0)
        return ramp(BONE, t + (noise(q.tx, q.ty, 37) - .5) * .8)
    return ramp(BONE, t + 1.6)


def m_tine(q):
    """Darker at the root, polished ivory at the point; the points glow."""
    name, i, n = q.key.rsplit("~", 2)
    i, n = int(i), int(n)
    x0, y0, z0, w, hh, d = q.box
    along = (i + (y0 + hh - q.y) / hh) / n
    if q.face == "bottom":
        return ramp(BONE, 4)
    t = 5.0 + 6.0 * along + (.8 if q.i == 0 else 0)
    if along > .62:
        GLOW["runes"][(q.tx, q.ty)] = TIP if along > .82 else TIP_LOW
    return ramp(BONE, t)


def m_stub(q):
    """The snapped tine: a splintered pale break across its end."""
    if q.face == "top":
        return ramp(BONE, 9 if (q.i + q.j) % 2 else 3)
    return ramp(BONE, 5.4 + (2 if q.j == 0 and q.i % 2 else 0))


def m_lichen(q):
    """Beard lichen: thin pale strands, forking, of uneven length."""
    col = q.i
    length = q.fh * (.3 + .7 * noise(col, int(q.box[4] * 4), 51))
    if q.j >= length or (col % 2 and noise(col, q.j // 4, 52) < .6) or noise(col, 53) < .2:
        return None
    return ramp(LICHEN, 1 + 3 * noise(col, q.j // 2, 54) + (1 if q.j > length - 2 else 0))


MATERIALS = {k[2:]: v for k, v in globals().items() if k.startswith("m_")}
KEEP = {"burr", "beam", "palm", "tine", "stub", "lichen", "hoof", "dewclaw"}  # what a skinned carcass keeps as it is
HAIR = {"fringe", "beard"}                                          # planes of hair: gone with the hide


def colour(mat, q):
    c = MATERIALS[mat](q)
    if c is not None:
        MAT[(q.tx, q.ty)] = mat
    return c


# ---------------------------------------------------------------- geometry
def euler(R):
    """(x, y, z) angles of a ModelPart whose rotation is R = Rz * Ry * Rx."""
    return math.atan2(R[2][1], R[2][2]), -math.asin(max(-1.0, min(1.0, R[2][0]))), math.atan2(R[1][0], R[0][0])


def transpose(R):
    return [[R[j][i] for j in range(3)] for i in range(3)]


def taper(length, w):
    """Steps of a tine: w wide at the root, a point half a pixel wide."""
    n = 3 if length >= 4.5 else 2
    fr = (.42, .33, .25) if n == 3 else (.58, .42)
    out, left = [], length
    for i in range(n):
        ww = max(.5, round(w * (1 - i / (n - .5)) * 2) / 2)
        hh = left if i == n - 1 else max(.5, round(length * fr[i] * 2) / 2)
        out.append((ww, hh))
        left -= hh
    return out


def model():
    m = Model("giant_deer", SIZE, K, colour)

    def body(mat, hw, y0, y1, z0, z1):
        m.box("body", mat, -hw, y0 - 7, z0, 2 * hw, y1 - y0, z1 - z0)

    def both(pname, mat, x, y, z, w, hh, d):
        key = f"{pname}.{len(m.by[pname]['cubes'])}"
        m.box(pname, mat, x, y, z, w, hh, d, key=key)
        m.box(pname, mat, -x - w, y, z, w, hh, d, True, key=key)

    def sym(name, parent, pivot, rot, *boxes):
        """A left and a right part: given for the left (+x), the right one mirrored and sharing its texels. A parent
        written "~x" is that side's x."""
        for s, side in ((1, "left_"), (-1, "right_")):
            par = side + parent[1:] if parent and parent.startswith("~") else parent
            m.part(side + name, par, (s * pivot[0], pivot[1], pivot[2]), (rot[0], s * rot[1], s * rot[2]))
            for i, (mat, x, y, z, w, hh, d) in enumerate(boxes):
                m.box(side + name, mat, x if s > 0 else -x - w, y, z, w, hh, d, s < 0, key=f"{name}.{i}")

    # ---- body: chest, ribs, tucked loin, haunch; the hump and the spine on top
    m.part("body", None, (0, 7 - RAISE, 0))
    body("fur", 5.5, 1.5, 14, -12.5, -4)
    body("fur", 4, 4, 13, -14, -12.5)
    body("fur", 5, 2, 13, -4, 3)
    body("fur", 4.5, 2.5, 11.5, 3, 6.5)
    body("fur", 5.5, 2, 12.5, 6.5, 12)
    body("fur", 4.5, 3, 11, 12, 13)
    body("hump", 4, -1.5, 2, -12, -3)
    body("hump", 2.5, -3, -1.5, -11, -5)
    body("hump", 3, 0, 2.5, -3, 1.5)
    body("hump", 1.5, 1.5, 3, 1.5, 9)
    both("body", "fur", 5.5, 3 - 7, -11.5, .5, 8, 6)       # shoulder
    both("body", "fur", 5.5, 3.5 - 7, 7, .5, 8, 4.5)       # haunch
    m.box("body", "fringe", 0, 14 - 7, -12, 0, 2.5, 8)   # hair under the chest and the belly
    m.box("body", "fringe", 0, 13 - 7, -4, 0, 1.5, 7)

    m.part("tail", "body", (0, -3.5, 12.5), (.4, 0, 0))
    m.box("tail", "tail", -1.5, 0, -.5, 3, 4, 1.5)
    m.box("tail", "tail", -1, 4, -.5, 2, 1.5, 1.5)

    # ---- neck in two parts, the mane under both
    m.part("neck", "body", (0, -2.5, -11), (.8, 0, 0))
    m.box("neck", "neck", -3.5, -7.5, -3.5, 7, 9, 7.5)
    m.box("neck", "crest", -1, -7.5, 4, 2, 8, 1)
    m.box("neck", "mane", -2.5, -7.5, -4.5, 5, 6.5, 1)
    m.box("neck", "fringe", 0, -7, -7.5, 0, 8, 3)
    m.part("neck_upper", "neck", (0, -6.5, 0), (-.45, 0, 0))
    m.box("neck_upper", "neck", -2.5, -8.5, -2.5, 5, 9.5, 5.5)
    m.box("neck_upper", "crest", -1, -8, 3, 2, 8.5, .5)
    m.box("neck_upper", "mane", -2, -6.5, -3.5, 4, 7.5, 1)
    m.box("neck_upper", "fringe", 0, -6, -5.5, 0, 6.5, 2)

    # ---- head
    m.part("head", "neck_upper", (0, -7.5, 0), (0, 0, 0))
    m.box("head", "head", -3, -4.5, -6, 6, 6, 7.5)
    m.box("head", "head", -2.5, -3, -10.5, 5, 4.5, 4.5)
    m.box("head", "head", -2, -2, -14, 4, 3.5, 3.5)
    m.box("head", "nose", -1.5, -2, -14.5, 3, 2, .5)
    both("head", "brow", 2.5, -4.75, -6.5, 1, 1.5, 4)
    both("head", "eye", 3, -3.25, -5.5, .5, 1.5, 2)
    both("head", "head", 3, -1, -4.5, .5, 2.5, 4.5)
    m.part("jaw", "head", (0, 1.5, 0))
    m.box("jaw", "jaw", -2.5, 0, -5.5, 5, 1.5, 6)
    m.box("jaw", "jaw", -1.5, 0, -13.5, 3, 1, 8)
    m.box("jaw", "beard", 0, 1, -11, 0, 3.5, 6)
    sym("ear", "head", (3, -3, .75), (-.2, -.35, 1.2), ("ear", -1, -5, -.5, 2, 5, 1), ("ear", -.5, -6.5, -.5, 1, 1.5, 1))

    # ---- legs: the forelegs straight with a knee, the hind legs angled at stifle and hock
    hoof = lambda y: (("hoof", .25, y, -2.25, 1.5, 1.5, 3.5), ("hoof", -1.75, y, -2.25, 1.5, 1.5, 3.5),      # noqa: E731
                      ("dewclaw", .5, y - 1, 1.25, 1, 1, .5), ("dewclaw", -1.5, y - 1, 1.25, 1, 1, .5))
    sym("front_leg", None, (3.25, 9.5, -8.5), (0, 0, 0),
        ("foreleg", -2, -2, -2.5, 4, 5, 5), ("foreleg", -2, 3, -2.25, 4, 4, 4.5), ("foreleg", -1.5, 7, -1.75, 3, 3, 3.5))
    sym("front_lower", "~front_leg", (0, 9.5, 0), (0, 0, 0),
        ("knee", -1.75, -.75, -2, 3.5, 1.5, 3.5), ("shin", -1.25, .5, -1.25, 2.5, 3, 2.5), *hoof(3.5))
    sym("hind_leg", None, (3, 8, 8.5), (0, 0, 0), ("hindleg", -2.25, -2.5, -3.5, 4.5, 8.5, 6.5))
    sym("hind_shank", "~hind_leg", (0, 5, -1.5), (.6435, 0, 0),
        ("hindleg", -1.75, -1.5, -1.75, 3.5, 5, 3.5), ("hindleg", -1.5, 3.5, -1.5, 3, 3.5, 3))
    sym("hind_lower", "~hind_shank", (0, 6.875, 0), (-.6435, 0, 0),
        ("knee", -1.5, -1, -1.5, 3, 2, 3.5), ("knee", -1, -2, 1, 2, 2, 1.5), ("shin", -1.25, .5, -1.25, 2.5, 3.5, 2.5), *hoof(4))

    # ---- antlers, built level (the part undoes the head's tilt)
    m.part("antlers", "head", (0, -4.5, -.5), (-.35, 0, 0))
    antler(m, 1, dict(t1=5, t2=7.5, t9=8, t3=7, t4=6.5, t5=6, t6=5, t7=3.5, brow=7, snapped=None,
                      lichen=(("palm_b", (3, 0, -3), 3, 7.5), ("palm_c", (3.5, 0, -2.5), 2, 5), ("beam2", (2, 1, 0), 2.5, 6))))
    antler(m, -1, dict(t1=5.5, t2=8, t9=7, t3=7.5, t4=6, t5=6.5, t6=4.5, t7=3, brow=6.5, snapped="t3",
                       lichen=(("palm_a", (3, 0, -2), 2.5, 6.5), ("palm_c", (2, 0, -2.5), 3, 8.5), ("beam2", (3.5, 1, 0), 2, 4.5))))
    return m


def antler(m, s, P):
    """One antler (s = 1 the left): burr, a beam in two bends, a cupped palm of three plates, tines round its rim."""
    n = "left_" if s > 0 else "right_"

    def part(name, parent, pivot, rot):
        m.part(n + name, parent if parent == "antlers" else n + parent, (s * pivot[0], pivot[1], pivot[2]), (rot[0], s * rot[1], s * rot[2]))

    def box(name, mat, x, y, z, w, hh, d, key=None):
        m.box(n + name, mat, x if s > 0 else -x - w, y, z, w, hh, d, key=key)

    def tine(name, parent, pivot, rot, length, w=1.5, mat="tine"):
        """A tapering tine from the pivot along the part's -y."""
        part(name, parent, pivot, rot)
        y, segs = 0, taper(length, w)
        for i, (ww, hh) in enumerate(segs):
            y -= hh
            m.box(n + name, mat, -ww / 2, y, -ww / 2, ww, hh, ww, key=f"{n}{name}~{i}~{len(segs)}")

    m.box("antlers", "burr", 1.25 if s > 0 else -2.75, -1.5, -1, 1.5, 2.5, 2, key=f"{n}pedicle")
    part("beam1", "antlers", (2.25, -1.5, 0), (0, -.30, -.20))
    box("beam1", "burr", -.25, -1.5, -1.5, 1, 3, 3)
    box("beam1", "beam", .75, -1, -1, 6.5, 2, 2)
    part("beam2", "beam1", (7.25, 0, 0), (0, -.10, -.15))
    box("beam2", "beam", -.5, -1, -1.25, 5.5, 2, 2.5)
    # the palm: its plates rise up and back from the beam, each curling further up
    part("palm_a", "beam2", (5, 0, 0), (1.05, 0, 0))
    box("palm_a", "palm", -.5, -.75, -2, 7.5, 1.5, 8)
    part("palm_b", "palm_a", (7, 0, 0), (0, -.25, -.12))
    box("palm_b", "palm", -1, -.5, -3, 8, 1, 10)
    part("palm_c", "palm_b", (7, 0, 0), (0, -.30, -.15))
    box("palm_c", "palm", -1, -.5, -2.5, 6.5, 1, 8.5)

    up = -HALF_PI  # a tine in the plane of its plate, off the upper rim
    tine("t1", "palm_a", (3, 0, 6), (up, -.25, 0), P["t1"])
    tine("t2", "palm_b", (1.25, 0, 7), (up, -.08, 0), P["t2"])
    tine("t9", "palm_b", (3.5, 0, 7), (up, .08, 0), P["t9"])
    if P["snapped"] == "t3":
        part("t3", "palm_b", (5.75, 0, 7), (up, .22, 0))
        box("t3", "stub", -.75, -2, -.75, 1.5, 2, 1.5)
    else:
        tine("t3", "palm_b", (5.75, 0, 7), (up, .22, 0), P["t3"])
    tine("t4", "palm_c", (1.5, 0, 6), (up, .38, 0), P["t4"])
    tine("t5", "palm_c", (4.75, 0, 5.5), (up, .8, 0), P["t5"])
    tine("t6", "palm_c", (5.25, 0, 2.5), (up, 1.4, 0), P["t6"])
    tine("t7", "palm_c", (5, 0, -2), (up, 2.0, 0), P["t7"], 1)
    tine("t8", "palm_b", (3.5, 0, -3), (HALF_PI, .15, 0), 3, 1)
    tine("bez", "palm_a", (2.5, 0, -2), (HALF_PI, .3, 0), 3.5, 1)
    tine("back", "beam2", (2.5, 0, 1), (-1.0, 0, 0), 4.5)
    # the brow tine: forward over the face, forked at its end
    tine("brow", "beam1", (2, 0, -.5), (1.25, .35, 0), P["brow"])
    tine("brow_fork", "brow", (0, -P["brow"] * .5, 0), (.75, 0, .3), 3, 1)

    # beard lichen: crossed planes hanging straight down whatever way the antler leans
    for i, (parent, at, w, hh) in enumerate(P["lichen"]):
        R, _ = world(m.parts, n + parent)
        rx, ry, rz = euler(transpose(R))
        m.part(f"{n}lichen{i}", n + parent, (s * at[0], at[1], at[2]), (rx, ry, rz))
        m.box(f"{n}lichen{i}", "lichen", -w / 2, 0, 0, w, hh, 0)
        m.box(f"{n}lichen{i}", "lichen", 0, 0, -w / 2, 0, hh - 1, w)


# ---------------------------------------------------------------- output
def layer(skin, kind):
    im = Image.new("RGBA", skin.size, (0, 0, 0, 0))
    px = im.load()
    for (x, y), c in GLOW[kind].items():
        if c and skin.getpixel((x, y))[3]:
            px[x, y] = (*c, 255)
    assert im.getbbox(), kind
    return im


def flesh(skin):
    """The skinned carcass: bare flesh, the antlers and hooves as they were, the hanging hair gone with the hide."""
    from gen_skinned_textures import skin as skin_it
    out = skin_it(skin.copy())
    src, dst = skin.load(), out.load()
    for (x, y), mat in MAT.items():
        if mat in KEEP:
            dst[x, y] = src[x, y]
        elif mat in HAIR:
            dst[x, y] = (0, 0, 0, 0)
    return out


def build():
    m = model()
    uv = pack(m.parts, *SIZE)
    skin = paint(m.parts, uv, SIZE, K)
    return m, uv, skin


# Poses the client sets up (GiantDeerModel.setupAnim), for the pictures: {part: (pivot offset, rotation offset)}.
def sided(pose):
    return {(side + k[1:] if k.startswith("~") else k): v for side in ("left_", "right_") for k, v in pose.items()}


GRAZE = {"neck": ((0, 2, 0), (1.05, 0, 0)), "neck_upper": ((0, 0, 0), (.75, 0, 0)), "head": ((0, 0, 0), (-.75, 0, 0))}
CHARGE = {"neck": ((0, 1, 0), (.5, 0, 0)), "neck_upper": ((0, 0, 0), (.3, 0, 0)), "head": ((0, 0, 0), (.3, 0, 0)),
          "jaw": ((0, 0, 0), (.4, 0, 0)), **sided({"~ear": ((0, 0, 0), (-.6, 0, 0))})}
DOZE = {"body": ((0, 11.5, 0), (0, 0, 0)), "neck": ((0, 0, 0), (.6, .4, 0)), "neck_upper": ((0, 0, 0), (.2, 0, 0)),
        "head": ((0, 0, 0), (-.75, 0, 0)),
        **sided({"~front_leg": ((0, 11.5, 0), (-1.45, 0, 0)), "~front_lower": ((0, 0, 0), (2.85, 0, 0)),
                 "~hind_leg": ((0, 11.5, 0), (-1.0, 0, 0)), "~hind_shank": ((0, 0, 0), (1.5, 0, 0)),
                 "~hind_lower": ((0, 0, 0), (-2.1, 0, 0))})}
WALK = {"left_front_leg": ((0, 0, 0), (.55, 0, 0)), "right_hind_leg": ((0, 0, 0), (.45, 0, 0)),
        "right_front_leg": ((0, 0, 0), (-.55, 0, 0)), "left_hind_leg": ((0, 0, 0), (-.45, 0, 0)),
        "right_front_lower": ((0, 0, 0), (.9, 0, 0)), "left_hind_lower": ((0, 0, 0), (.5, 0, 0)),
        "neck": ((0, 0, 0), (.05, 0, 0))}
REAR = {**sided({"~front_leg": ((0, 0, 0), (-.9, 0, 0)), "~front_lower": ((0, 0, 0), (1.6, 0, 0))}),
        "neck": ((0, 0, 0), (-.3, 0, 0)), "jaw": ((0, 0, 0), (.35, 0, 0))}
HOOF_Y, HOOF_Z, REAR_ANGLE = 24.0, 11.125, .7


def rear_root():
    a = -REAR_ANGLE
    return ((0, HOOF_Y - (HOOF_Y * math.cos(a) - HOOF_Z * math.sin(a)), HOOF_Z - (HOOF_Y * math.sin(a) + HOOF_Z * math.cos(a))), (a, 0, 0))


def shots(m, uv, skin, glows, bare, out):
    """The deer as the game draws it: scripts/model_scene.py."""
    from model_scene import actor, render, scenery, sheet, steve
    out = Path(out)
    out.mkdir(parents=True, exist_ok=True)
    calm, angry = glows["runes"], Image.alpha_composite(glows["runes"], glows["eyes"])
    sc = scenery()

    def deer(pose=None, glow=calm, yaw=0.5, root=None):
        return actor(m.parts, uv, skin, K, glow, pose, 2.0, yaw=yaw, root=root, shadow=2.4)

    pics = {
        "hero": render([deer(yaw=-.2), steve((-2.9, -3.4), 3.6), sc], (5.6, 1.7, -8.6), (-.3, 4.0, -.4), fov=66),
        "side": render([deer(yaw=0), sc], (13, 3.2, -1), (0, 3.4, -1), fov=50),
        "front": render([deer(yaw=0), sc], (0, 2.2, -12), (0, 4.0, 0), fov=60),
        "behind": render([deer(), sc], (-7, 3.5, 9.5), (0, 3.2, 0), fov=60),
        "head": render([deer(yaw=.35), sc], (2.6, 4.2, -7.2), (.4, 5.2, -2.6), fov=55),
        "coat": render([deer(yaw=0), sc], (8.5, 2.6, 0), (0, 2.6, 0), fov=50),
        "legs": render([deer(yaw=.6), sc], (5, 1.4, -4.5), (0, 1.5, .5), fov=55),
        "face": render([deer(yaw=0), sc], (1.2, 3.6, -8.5), (0, 4.6, -2.5), fov=50),
        "above": render([deer(yaw=.3), sc], (5, 11, -7), (0, 3.5, -.5), fov=55),
        "walk": render([deer(WALK, yaw=1.2), sc], (9, 2.6, -7), (0, 3.2, 0), fov=55),
        "graze": render([deer(GRAZE, yaw=1.1), sc], (9, 2.4, -7), (0, 2.6, -1), fov=55),
        "charge": render([deer(CHARGE, angry, yaw=.35), steve((1.5, -8.5), 3.3), sc], (6.5, 2.0, -11), (0, 2.6, -1), fov=60),
        "rear": render([deer(REAR, angry, yaw=1.0, root=rear_root()), sc], (10, 2.6, -6), (0, 4.2, 0), fov=60),
        "doze": render([deer(DOZE, yaw=.9), sc], (6, 2.2, -6), (0, 1.6, -.5), fov=55),
        "rump": render([deer(yaw=.3), sc], (-3.5, 2.6, 7.5), (0, 2.4, 1), fov=55),
        "skinned": render([actor(m.parts, uv, bare, K, None, None, 2.0, yaw=.9, shadow=2.4), sc], (9, 3, -7), (0, 3.6, 0), fov=55),
        "night": render([deer(yaw=.5), sc], (6.5, 2.4, -10.5), (0, 3.4, 0), night=True),
        "night_charge": render([deer(CHARGE, angry, yaw=.3), sc], (4.5, 2.0, -10), (0, 2.8, -1), fov=60, night=True),
    }
    for name, im in pics.items():
        im.save(out / f"{name}.png")
    sheet([(k, pics[k]) for k in ("hero", "side", "front", "behind")], out / "sheet_views.png")
    sheet([(k, pics[k]) for k in ("head", "above", "night", "night_charge")], out / "sheet_detail.png")
    sheet([(k, pics[k]) for k in ("coat", "legs", "face", "rump", "skinned")], out / "sheet_close.png", cols=3)
    sheet([(k, pics[k]) for k in ("walk", "graze", "charge", "rear", "doze")], out / "sheet_poses.png", cols=3)


def main():
    m, uv, skin = build()
    glows = {k: layer(skin, k) for k in GLOW}
    skin.save(TEX / "wildlife/giant_deer.png")
    for k, im in glows.items():
        im.save(TEX / f"wildlife/giant_deer_{k}.png")
    bare = flesh(skin)
    bare.save(TEX / "skinned/wildlife/giant_deer.png")
    from gen_aged_textures import dry
    dry(bare).save(TEX / "skinned_aged/wildlife/giant_deer.png")
    write_java(ROOT / "src/main/java/com/mechanical/client/wildlife/GiantDeerGeometry.java", "com.mechanical.client.wildlife",
               "GiantDeerGeometry", "scripts/gen_giant_deer.py", [java_method("createBodyLayer", m.parts, uv, SIZE)])
    if "--shots" in sys.argv:
        shots(m, uv, skin, glows, bare, sys.argv[sys.argv.index("--shots") + 1])
    cubes = sum(len(p["cubes"]) for p in m.parts)
    print(f"giant deer ok ({len(m.parts)} parts, {cubes} boxes)")


if __name__ == "__main__":
    main()
