"""The Rift's creatures, designed (scripts/gen_rift_monsters.py writes them out; gen_rift_boss.py the Sunless One).

Every material is painted on purpose, face by face: plates with a bevel, a dark lower edge and rivets; cloth in folds
with a hem; crust split by cracks that run on as lines; bone that lightens toward its tips. Bodies have depth and a
silhouette that reads from afar. Vanilla's texel size (k = 1) and whole-texel boxes.

A material is a function of the texel q (box_paint.paint) returning (rgb or None, shines).
Part names the client moves (client/people/RiftMonsterClient): body, head, right_arm, left_arm, right_leg, left_leg
(at the root), skirt and tatter under the body, right_chain/left_chain and orb and weapon under the arms.
"""
import math
import random
import zlib

from box_paint import h

EMBER, HOT, CORE, BLOOD = (214, 62, 10), (255, 150, 40), (255, 226, 150), (176, 14, 10)


def shade(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c)


def mix(a, b, t):
    return tuple(int(x + (y - x) * t) for x, y in zip(a, b))


def grain(q, base, spread=0.18, salt=7):
    return shade(base, 1 - spread / 2 + spread * h(q.tx, q.ty, salt))


_LINES = {}


def lines(q, per, salt, down=True):
    """Cells of a few cracks wandering over this face: each a connected run of texels, not loose dots."""
    key = (q.key, q.face, salt)
    if key not in _LINES:
        rng = random.Random(zlib.crc32(repr(key).encode()))
        cells = set()
        count = q.fw * q.fh * per / 40
        count = int(count) + (rng.random() < count % 1)
        for _ in range(count):
            x, y = rng.randrange(q.fw), rng.randrange(q.fh)
            for _ in range(rng.randrange(2, 3 + max(q.fw, q.fh) // 2)):
                cells.add((x, y))
                x = min(q.fw - 1, max(0, x + rng.choice((-1, 0, 1))))
                y = min(q.fh - 1, max(0, y + (rng.choice((0, 1, 1)) if down else rng.choice((-1, 0, 1)))))
        _LINES[key] = cells
    return (q.i, q.j) in _LINES[key]


def bevel(q, base, light=1.32, dark=0.48, rivets=False, edge=None):
    """A plate: lit top and left edge, dark bottom and right edge, a rivet in each corner of a big enough face."""
    if q.j == 0 or q.i == 0:
        return edge or shade(base, light)
    if q.j == q.fh - 1 or q.i == q.fw - 1:
        return shade(base, dark)
    if rivets and q.fw >= 5 and q.fh >= 4 and q.i in (1, q.fw - 2) and q.j in (1, q.fh - 2):
        return shade(base, 1.75)
    return grain(q, base, 0.12)


def folds(q, base, period=4, hem=None, hem_rows=1, ragged=False):
    """Cloth: soft vertical folds, darker toward the bottom, a coloured hem, a torn lower edge."""
    if ragged and q.face not in ("top", "bottom"):
        tear = (0, 2, 1, 3, 0, 1, 4, 2, 1, 0, 3, 1)[(q.i + q.tx // 7) % 12]
        if q.j >= q.fh - tear:
            return None
    if q.face == "bottom" and ragged:
        return None
    if hem and q.face not in ("top", "bottom") and q.fh - 1 - (q.j if not ragged else q.j) < hem_rows and not ragged:
        return grain(q, hem, 0.15)
    f = 0.86 + 0.2 * math.cos((q.i % period) / period * math.tau) - 0.14 * (q.j / max(1, q.fh - 1))
    return grain(q, shade(base, f), 0.1)


def ember_line(q):
    return CORE if h(q.tx, q.ty, 91) > 0.82 else HOT if h(q.tx, q.ty, 92) > 0.45 else EMBER


# ---------------------------------------------------------------- materials

def ash(q, per=0.5):
    if lines(q, per, 11):
        return ember_line(q), True
    if q.face == "top" and h(q.tx, q.ty, 3) > 0.62:
        return grain(q, (92, 84, 80), 0.2), False  # ash settled on it
    return grain(q, (40, 31, 30), 0.3), False


def material(m, q):
    g = h(q.tx, q.ty, 5)
    # ---- the Ash Husk
    if m == "ash":
        return ash(q, 0.85)
    if m == "ash_dim":
        return ash(q, 0.35)
    if m == "flame":  # tongues of fire standing up out of it, white at the root
        t = q.j / max(1, q.fh - 1)
        return ((255, 236, 170) if t > 0.75 else HOT if t > 0.4 else EMBER), True
    if m == "stake":  # a charred pike it was run through with, the iron head still on
        if q.face in ("top", "bottom"):
            return EMBER if q.face == "top" else (20, 14, 12), q.face == "top"
        return grain(q, (52, 36, 26) if q.i % 3 else (34, 22, 16), 0.25), False
    if m == "ribs":  # the ribcage: bars of black bone over a burning heart
        if q.face != "front":
            return ash(q, 0.5)
        mid = (q.fw - 1) / 2
        if abs(q.i - mid) < 0.6:
            return grain(q, (70, 58, 54)), False  # the breastbone
        if q.j % 2 == 0 and q.j < q.fh - 1:
            return shade((86, 70, 62), 1.1 - 0.12 * abs(q.i - mid) / mid), False
        heat = 1 - (abs(q.i - mid) / (mid + 1)) * 0.7 - abs(q.j - q.fh / 2) / q.fh * 0.6
        return (CORE if heat > 0.78 else HOT if heat > 0.5 else EMBER), True
    if m == "skull":
        if q.face == "front":
            mid = (q.fw - 1) / 2
            if q.j in (1, 2) and 0.5 < abs(q.i - mid) < 2.6:
                return (CORE if q.j == 1 and abs(q.i - mid) < 1.6 else HOT), True  # the eyes
            if q.j == 0 and abs(q.i - mid) < 2.8:
                return (24, 16, 16), False  # the brow's shadow
            if q.j == 3 and abs(q.i - mid) < 0.6:
                return (12, 6, 6), False
            if q.j == q.fh - 1:
                return ((196, 178, 152) if q.i % 2 else (20, 10, 10)), False  # teeth
        return ash(q, 0.5)
    if m == "jaw":
        if q.face == "front" and q.j == 0:
            return ((196, 178, 152) if q.i % 2 == 0 else (60, 14, 10)), False
        if q.face == "top":
            return mix(EMBER, (40, 6, 6), 0.4), True  # the burning mouth
        return ash(q, 0.4)
    if m == "bone":
        return shade((158, 140, 122), 0.86 + 0.24 * g), False
    if m == "claw":
        return shade((176, 158, 138), 1.15 - 0.15 * q.j), False
    if m == "rag":  # a loincloth burnt to tatters
        c = folds(q, (54, 40, 32), 3, ragged=True)
        return (c, False) if c is None else (c, False)

    # ---- the Ashen Wretch
    if m == "scab":  # grey skin cracked like burnt earth, an ember in the deepest splits
        if lines(q, 0.3, 61):
            return (ember_line(q), True) if h(q.tx, q.ty, 62) > 0.72 else ((30, 20, 20), False)
        if q.face == "top" and h(q.tx, q.ty, 63) > 0.6:
            return grain(q, (150, 138, 130), 0.15), False
        return grain(q, (104, 90, 86), 0.24), False
    if m in ("flap", "ear"):  # its own hide hanging loose: pale and dry, creased, torn at the lower edge
        c = folds(q, (146, 128, 116) if m == "flap" else (128, 96, 90), 4, ragged=True)
        if c is not None and q.face in ("front", "back") and lines(q, 0.2, 67):
            return (62, 40, 38), False  # splits in it
        return c, False
    if m == "snout":  # the skin drawn back off the muzzle: bare teeth, two small hungry eyes
        if q.face == "front":
            mid = (q.fw - 1) / 2
            if q.j == 0:
                return ((HOT, True) if abs(q.i - mid) > 1 else ((36, 22, 22), False))
            if q.j == q.fh - 1:
                return ((214, 198, 170) if q.i % 2 == 0 else (24, 6, 6)), False
            return shade((150, 132, 116), 0.9 + 0.15 * g), False
        if q.face in ("left", "right") and q.j == q.fh - 1:
            return ((214, 198, 170) if q.i % 2 else (40, 8, 8)), False
        return material("scab", q)
    # ---- the Chain Wraith
    if m == "shroud":
        return folds(q, (58, 52, 64), 4), False
    if m == "shroud_end":
        c = folds(q, (50, 44, 56), 4, ragged=True)
        return c, False
    if m == "hood":
        if q.face == "front":
            mid = (q.fw - 1) / 2
            inside = abs(q.i - mid) <= q.fw / 2 - 2 and 1 <= q.j <= q.fh - 1
            if inside:
                if q.j == 4 and 0.5 < abs(q.i - mid) < 2:
                    return (196, 236, 255), True
                if q.j == 5 and 0.5 < abs(q.i - mid) < 2:
                    return (90, 150, 200), True
                return (6, 4, 9), False
            if abs(q.i - mid) <= q.fw / 2 - 1:
                return shade((58, 52, 64), 0.7), False  # the hood's rim, folded in
        return folds(q, (58, 52, 64), 4), False
    if m == "pale":
        return shade((150, 142, 150), 0.85 + 0.25 * g), False
    if m == "iron":
        c = bevel(q, (64, 60, 68), rivets=True)
        if h(q.tx // 2, q.ty // 2, 23) > 0.86 and q.i and q.j:
            c = mix(c, (110, 56, 30), 0.6)  # rust
        return c, False
    if m == "link":  # one link of a chain, its hole open
        if q.face in ("front", "back", "left", "right") and q.fw >= 3 and 0 < q.i < q.fw - 1 and 0 < q.j < q.fh - 1:
            return None, False
        return shade((96, 90, 100), 1.15 if q.j == 0 else 0.8 if q.j == q.fh - 1 else 1.0), False
    if m == "lock":
        if q.face == "front" and q.i == q.fw // 2 and q.j == q.fh // 2:
            return (120, 220, 255), True
        return bevel(q, (150, 112, 46)), False
    # ---- the Bloodbound Knight
    if m == "plate":
        c = bevel(q, (44, 36, 42), rivets=True)
        if q.face not in ("top", "bottom") and lines(q, 0.18, 29):
            return mix(BLOOD, (255, 60, 30), 0.25 * g), True  # it weeps red through its seams
        return c, False
    if m == "breast":
        if q.face == "front":
            dx, dy = q.i - (q.fw - 1) / 2, q.j - (q.fh - 1) / 2 + 0.5
            r = (dx / 2.6) ** 2 + (dy / 1.6) ** 2
            if r <= 1:
                return ((14, 2, 2) if abs(dx) < 0.6 else (255, 70, 30) if r < 0.45 else (196, 30, 14)), abs(dx) >= 0.6
            if r <= 1.7:
                return bevel(q, (186, 134, 52)), False  # the gold eye on its breast
        return material("plate", q)
    if m == "helm":
        if q.face == "front":
            mid = (q.fw - 1) / 2
            if q.j == 3 and 0.5 < abs(q.i - mid) < q.fw / 2 - 1:
                return (255, 80, 36) if abs(q.i - mid) > 1.2 else (255, 170, 90), True  # the burning visor
            if q.j > 3 and abs(q.i - mid) < 0.6:
                return (16, 10, 14), False
            if q.j in (5, 6) and abs(q.i - mid) in (1.0, 2.0):
                return (12, 8, 10), False  # breaths
        return bevel(q, (44, 36, 42)), False
    if m == "gold":
        return bevel(q, (178, 128, 50), 1.25, 0.55), False
    if m == "leather":
        return grain(q, (70, 44, 30) if q.j % 3 else (56, 34, 24), 0.15), False
    if m == "tabard":
        c = folds(q, (112, 12, 16), 3, ragged=True)
        if c is not None and q.i in (0, q.fw - 1):
            c = grain(q, (176, 126, 48), 0.15)
        return c, False
    if m == "cape":
        return folds(q, (70, 8, 12), 4, ragged=True), False
    if m == "blade":
        if q.face in ("left", "right") and abs(q.i - (q.fw - 1) / 2) < 0.6 and q.j % 5 != 4:
            return (255, 60, 22) if q.j % 5 != 2 else (255, 170, 90), True  # the fuller burns
        if q.face in ("left", "right") and q.i in (0, q.fw - 1):
            return (176, 168, 176), False  # the edges
        return grain(q, (52, 48, 58), 0.15), False
    if m == "horn":
        return shade((168, 146, 124), 0.72 + 0.5 * (1 - q.j / max(1, q.fh - 1)) + 0.08 * g), False
    # ---- the Eye Acolyte
    if m == "robe":
        return folds(q, (110, 10, 16), 4, hem=(186, 132, 50), hem_rows=2), False
    if m == "robe_dark":
        return folds(q, (58, 6, 12), 3), False
    if m == "robe_end":
        c = folds(q, (96, 8, 14), 4, ragged=True)
        if c is not None and q.face not in ("top", "bottom") and q.j == 0:
            c = grain(q, (186, 132, 50), 0.1)
        return c, False
    if m == "cowl":  # a deep hood; its front is the dark the mask hangs in
        if q.face == "front":
            mid = (q.fw - 1) / 2
            if abs(q.i - mid) <= q.fw / 2 - 2 and q.j >= 2:
                return (8, 2, 4), False
            if q.i in (0, q.fw - 1) or q.j == 0:
                return grain(q, (186, 132, 50), 0.15), False  # a gold edge to the hood
            return folds(q, (96, 8, 14), 4), False
        return folds(q, (96, 8, 14), 4), False
    if m == "mask":  # one great eye for a face
        if q.face == "front":
            dx, dy = q.i - (q.fw - 1) / 2, q.j - (q.fh - 1) / 2
            r = (dx / (q.fw * 0.5)) ** 2 + (dy / (q.fh * 0.36)) ** 2
            if r <= 1:
                if abs(dx) < 0.6 and abs(dy) < q.fh * 0.22:
                    return (14, 2, 2), False
                return (CORE if r < 0.25 else HOT if r < 0.6 else EMBER), True
            return bevel(q, (186, 132, 50), 1.2, 0.6), False
        return grain(q, (150, 104, 40)), False
    if m == "orb":
        return (CORE if g > 0.7 else HOT if g > 0.3 else EMBER), True
    if m == "skin":
        return grain(q, (126, 108, 104), 0.15), False
    if m == "censer":
        if q.face in ("front", "back", "left", "right") and q.j in (1, 2) and q.i % 2 == 1:
            return HOT, True
        return bevel(q, (150, 106, 40)), False
    # ---- the Gatewarden
    if m == "warplate":
        c = bevel(q, (34, 30, 36), 1.45, 0.4, rivets=True)
        if q.face not in ("top", "bottom") and q.j == 1 and 0 < q.i < q.fw - 1 and h(q.tx // 3, q.ty, 3) > 0.8:
            return (150, 20, 12), True  # red light in the plates' seams
        return c, False
    if m == "furnace":  # bars over a fire
        if q.face != "front":
            return material("warplate", q)
        if q.i in (0, q.fw - 1) or q.j in (0, q.fh - 1):
            return shade((34, 30, 36), 1.3), False
        if q.i % 2 == 0:
            return grain(q, (82, 76, 86), 0.15), False
        heat = 1 - q.j / q.fh
        return (CORE if heat > 0.7 else HOT if heat > 0.35 else EMBER), True
    if m == "cage":  # the helm: a cage over a furnace where a face should be
        if q.face == "front" and 1 <= q.j <= q.fh - 2 and 1 <= q.i <= q.fw - 2:
            if q.i % 2 == 0 or q.j == q.fh // 2:
                return grain(q, (90, 84, 94), 0.15), False
            return (HOT if q.j < q.fh // 2 else EMBER), True
        return bevel(q, (34, 30, 36), 1.45, 0.4), False
    if m == "spike":
        return shade((176, 156, 132), 0.7 + 0.55 * (1 - q.j / max(1, q.fh - 1))), False
    if m == "chimney":
        if q.face == "top":
            return (HOT if (q.i + q.j) % 2 else CORE), True
        return bevel(q, (44, 40, 46), 1.3, 0.5), False
    raise KeyError(m)


# ---------------------------------------------------------------- the five

def sides():
    return (("right", -1), ("left", 1))


def m_(sx, x, w):
    """x given for the creature's right side (-x); the same box on its left."""
    return x if sx < 0 else -x - w


def link_chain(m, part, links, x=0.0, z=0.0, size=3):
    """A chain of real links down from the part's pivot, each a quarter turned from the last."""
    for k in range(links):
        y = k * (size - 1)
        if k % 2 == 0:
            m.box(part, "link", x - size / 2, y, z - 0.5, size, size + 1, 1)
        else:
            m.box(part, "link", x - 0.5, y, z - size / 2, 1, size + 1, size)


def ash_husk(m):
    """A burnt husk of a man, bent forward, too thin and arms too long, its ribs open over the fire inside."""
    m.part("body", None, (0, 12, 0), (0.38, 0, 0))
    m.box("body", "ash_dim", -3.5, -2, -2, 7, 3, 4)  # pelvis
    m.box("body", "ash", -2.5, -6, -1.5, 5, 4, 3)  # the waist, all but gone
    m.box("body", "ribs", -4, -11, -2.5, 8, 5, 5)
    m.box("body", "ash_dim", -4.5, -12, 1, 4, 3, 2)  # shoulder blades
    m.box("body", "ash_dim", 0.5, -12, 1, 4, 3, 2)
    for k, y in enumerate((-11, -9, -7, -5, -3)):  # the spine standing out of the back
        m.box("body", "bone", -0.5, y, 1.5 + (k % 2) * 0.5, 1, 1, 1 + k % 2)
    m.box("body", "rag", -2.5, 0, -2.2, 5, 6, 0)
    m.box("body", "rag", -2.5, 0, 2.2, 5, 5, 0)
    # two charred pikes it was run through with and walks on regardless
    m.part("stake0", "body", (1, -8, 0), (0.5, 0.35, 0.2))
    m.box("stake0", "stake", -1, -1, -9, 2, 2, 18)
    m.box("stake0", "spike", -0.5, -0.5, -12, 1, 1, 3)
    m.part("stake1", "body", (-1.5, -4, 0), (-0.3, -0.6, -0.15))
    m.box("stake1", "stake", -0.5, -0.5, -6, 1, 1, 16)
    m.box("stake1", "rag", -1.5, 0.5, 8, 3, 4, 0)  # a scrap of its banner still on the shaft
    for side, sx in sides():  # the shoulders smoulder
        m.box("body", "flame", m_(sx, -4.5, 2), -14, 0, 2, 2, 1)
        m.box("body", "flame", m_(sx, -4, 1), -15, 1, 1, 2, 1)
    m.part("head", "body", (0, -11.5, -1), (-0.42, 0, 0))
    m.box("head", "skull", -3, -6, -3.5, 6, 5, 5)
    m.box("head", "ash", -3.5, -5, -4, 7, 1, 1)  # the brow
    m.box("head", "ash_dim", -2.5, -7, -2.5, 5, 1, 4)
    for x, z, tall in ((-2.5, -1.5, 2), (-1, -2.5, 4), (1.5, -1, 3), (-2, 0.5, 3), (0.5, 1, 5), (2, 1.5, 2)):
        m.box("head", "flame", x, -7 - tall, z, 1, tall, 1)  # its scalp still burns in thin tongues
    m.part("jaw", "head", (0, -1, -1), (0.35, 0, 0))
    m.box("jaw", "jaw", -2.5, 0, -2.5, 5, 2, 4)
    for side, sx in sides():
        m.part(f"{side}_arm", "body", (4.8 * sx, -10.5, 0), (0, 0, 0.08 * sx))
        m.box(f"{side}_arm", "ash_dim", -1, -1, -1, 2, 8, 2)
        m.box(f"{side}_arm", "ash", -1.5, -1.5, -1.5, 3, 2, 3)  # the shoulder
        m.part(f"{side}_fore", f"{side}_arm", (0, 7, 0), (-0.45, 0, 0))
        m.box(f"{side}_fore", "ash", -1, 0, -1, 2, 7, 2)
        m.box(f"{side}_fore", "ash_dim", -1.5, 7, -1.5, 3, 2, 3)
        if sx > 0:  # a shackle still on the left wrist, its chain snapped
            m.box(f"{side}_fore", "iron", -1.5, 5, -1.5, 3, 1, 3)
            link_chain(m, f"{side}_fore", 3, 1.5, 0, 2)
        for k, fx in enumerate((-1.5, 0, 1.5)):
            m.box(f"{side}_fore", "claw", fx - 0.5, 9, -1.5 + (k == 1) * -0.5, 1, 3 + (k == 1), 1)
        m.part(f"{side}_leg", None, (2.2 * sx, 12, 0.5))
        m.box(f"{side}_leg", "ash_dim", -1.5, 0, -1.5, 3, 6, 3)
        m.box(f"{side}_leg", "ash", -1, 6, -1, 2, 5, 2)
        m.box(f"{side}_leg", "bone", -1.5, 5, -2, 3, 1, 1)  # the knee
        m.box(f"{side}_leg", "ash_dim", -1.5, 11, -3, 3, 1, 4)
        m.box(f"{side}_leg", "claw", -1.5, 11, -4, 1, 1, 1)
        m.box(f"{side}_leg", "claw", 0.5, 11, -4, 1, 1, 1)


def ashen_wretch(m):
    """A starved scavenger of the shore: hunched almost double over arms longer than its legs, knuckles in the ash, the
    spine standing out in hooks and its own dry hide hanging off its back in torn layers."""
    m.part("body", None, (0, 15, 1), (0.75, 0, 0))
    m.box("body", "scab", -3.5, -10, -2.5, 7, 6, 5)  # the chest, all rib
    m.box("body", "ribs", -3, -9, -3, 6, 4, 1)
    m.box("body", "ash_dim", -2, -4, -1.5, 4, 5, 3)  # the sunken belly
    m.box("body", "scab", -2.5, 0, -2, 5, 2, 4)  # the hips
    for k, y in enumerate((-10, -8, -6, -4, -2)):  # the spine in hooks
        m.box("body", "bone", -0.5, y, 2, 1, 1, 2 + (k < 3))
        m.box("body", "claw", -0.5, y - 1, 3 + (k < 3), 1, 1, 1)
    # the loose hide: two layers off the shoulders, parted by the spine, and a strip off each hip
    for side, sx in sides():
        m.part(f"{side}_hide", "body", (0.8 * sx, -9.5, 2.6), (0.18, 0, -0.14 * sx))
        m.box(f"{side}_hide", "flap", m_(sx, -5, 5), 0, 0, 5, 9, 0)
        m.part(f"{side}_hide_low", f"{side}_hide", (0, 4, 0.2), (0.28, 0, -0.1 * sx))
        m.box(f"{side}_hide_low", "flap", m_(sx, -4, 4), 0, 0, 4, 9, 0)
        m.part(f"{side}_flap", "body", (3.6 * sx, -9.5, 0), (0.15, 0, -0.5 * sx))
        m.box(f"{side}_flap", "flap", m_(sx, -0.5, 1), 0, -2, 1, 8, 4)
        m.box("body", "flap", m_(sx, -3, 2), 1, 0, 2, 6, 0)
    m.part("head", "body", (0, -10, -2), (-0.75, 0, 0))
    m.box("head", "scab", -2.5, -4, -3.5, 5, 5, 5)
    m.box("head", "ash_dim", -3, -3.5, -4, 6, 1, 1)  # the brow
    m.box("head", "snout", -2, -2, -7.5, 4, 3, 4)
    m.part("jaw", "head", (0, 1, -3), (0.4, 0, 0))
    m.box("jaw", "jaw", -1.5, 0, -4.5, 3, 1, 5)
    for side, sx in sides():
        m.part(f"{side}_ear", "head", (2.2 * sx, -3.5, -0.5), (-0.25, 0, 0.55 * sx))
        m.box(f"{side}_ear", "ear", m_(sx, -0.5, 1), -5, -0.5, 1, 5, 2)
        m.box("head", "claw", m_(sx, -2, 1), 1, -7, 1, 2, 1)  # tusks
        m.part(f"{side}_arm", "body", (4.4 * sx, -9, -0.5), (-0.55, 0, -0.08 * sx))
        m.box(f"{side}_arm", "scab", -1, -1, -1, 2, 8, 2)
        m.box(f"{side}_arm", "scab", -1.5, -2, -1.5, 3, 3, 3)  # the shoulder
        m.box(f"{side}_arm", "bone", -1.5, 6, -1, 3, 1, 3)  # the elbow
        m.box(f"{side}_arm", "ash_dim", -1, 7, -1, 2, 6, 2)
        m.box(f"{side}_arm", "scab", -2, 12, -1.5, 4, 2, 3)  # the knuckled hand
        for fx in (-2, -0.5, 1):
            m.box(f"{side}_arm", "claw", fx, 13, -3.5, 1, 1, 3)  # claws along the ground
        m.part(f"{side}_leg", None, (2.2 * sx, 16, 2))
        m.box(f"{side}_leg", "scab", -1.5, -1, -2.5, 3, 5, 4)  # the folded thigh
        m.box(f"{side}_leg", "ash_dim", -1, 3, 0, 2, 5, 2)
        m.box(f"{side}_leg", "ash_dim", -1.5, 7, -2, 3, 1, 3)
        m.box(f"{side}_leg", "claw", -1.5, 7, -3, 1, 1, 1)
        m.box(f"{side}_leg", "claw", 0.5, 7, -3, 1, 1, 1)


def chain_wraith(m):
    """A gaoler's ghost: a deep hood and rags over nothing, an iron collar with its lock, a ring of keys, and from both
    shackled wrists a chain of real links ending in a spiked weight."""
    m.part("body", None, (0, 6, 0), (0.08, 0, 0))
    m.box("body", "shroud", -4, -7, -2.5, 8, 9, 5)
    m.box("body", "shroud", -4.5, -3, -3, 9, 3, 6)  # the robe gathered at the waist
    m.box("body", "iron", -5, -8.5, -3.5, 10, 2, 7)  # the collar
    m.box("body", "lock", -1, -7, -4.2, 2, 3, 1)
    m.box("body", "iron", -4.5, -1, -3.2, 9, 1, 6)  # the girdle
    m.box("body", "lock", 2.5, 0, -3.8, 2, 2, 1)  # the ring of keys
    for k, x in enumerate((2.5, 3.5, 4.5)):
        m.box("body", "gold", x, 2, -3.6, 1, 2 + k % 2, 0)
    link_chain(m, "body", 4, -2.8, -3.2, 2)  # a chain looped across the chest
    m.part("skirt", "body", (0, 2, 0), (0.1, 0, 0))
    m.box("skirt", "shroud", -4.5, 0, -3, 9, 7, 6)
    m.part("tatter", "skirt", (0, 7, 0), (0.16, 0, 0))
    for x, z, w, d, long in ((-4, -3, 3, 1, 10), (-1, -3, 2, 1, 13), (1, -3, 3, 1, 8), (-4, 2, 4, 1, 12),
                             (0, 2, 4, 1, 9), (-4.5, -2, 1, 4, 11), (3.5, -2, 1, 4, 9)):
        m.box("tatter", "shroud_end", x, 0, z, w, long, d)
    m.part("head", "body", (0, -8.5, 0))
    m.box("head", "hood", -4.5, -9, -4.5, 9, 9, 8)
    m.box("head", "shroud", -3.5, -10, -2.5, 7, 1, 6)
    m.box("head", "shroud", -2, -12, 0, 4, 2, 4)  # the hood's point, falling back
    m.box("head", "shroud", -1, -13, 2, 2, 2, 3)
    for side, sx in sides():
        m.part(f"{side}_arm", "body", (5.5 * sx, -7, 0), (0, 0, -0.22 * sx))
        m.box(f"{side}_arm", "shroud", -2, -1, -2, 4, 7, 4)
        m.box(f"{side}_arm", "shroud_end", -2.5, 5, -2.5, 5, 4, 5)  # the sleeve hangs in rags
        m.box(f"{side}_arm", "pale", -1, 8, -1, 2, 3, 2)
        m.box(f"{side}_arm", "iron", -1.5, 9, -1.5, 3, 2, 3)  # the shackle
        m.part(f"{side}_chain", f"{side}_arm", (0, 11, 0))
        link_chain(m, f"{side}_chain", 6)
        m.box(f"{side}_chain", "iron", -1.5, 12, -1.5, 3, 3, 3)
        for x, y, z, w, hh, d in ((-0.5, 15, -0.5, 1, 1, 1), (-2.5, 13, -0.5, 1, 1, 1), (1.5, 13, -0.5, 1, 1, 1),
                                  (-0.5, 13, -2.5, 1, 1, 1), (-0.5, 13, 1.5, 1, 1, 1)):
            m.box(f"{side}_chain", "spike", x, y, z, w, hh, d)


def bloodbound_knight(m):
    """A knight in black plate that weeps red at the seams: horned helm with a burning visor, layered pauldrons, the
    gold Eye on its breast, a ragged tabard and cape, and a great blade whose fuller burns."""
    for side, sx in sides():
        m.part(f"{side}_leg", None, (2.6 * sx, 12, 0))
        m.box(f"{side}_leg", "plate", -2, 0, -2, 4, 5, 4)
        m.box(f"{side}_leg", "plate", -2.5, 4, -3, 5, 2, 2)  # the knee cop
        m.box(f"{side}_leg", "plate", -2, 6, -2, 4, 5, 4)
        m.box(f"{side}_leg", "plate", -2, 11, -3, 4, 1, 5)
        m.box(f"{side}_leg", "plate", -1, 11, -4, 2, 1, 1)
    m.part("body", None, (0, 12, 0))
    m.box("body", "plate", -4, -3, -2.5, 8, 3, 5)  # the faulds
    m.box("body", "leather", -4.5, -4, -3, 9, 1, 6)
    m.box("body", "gold", -1, -4, -3.4, 2, 1, 1)
    m.box("body", "breast", -4.5, -12, -3, 9, 8, 6)
    m.box("body", "plate", -3.5, -11, 2.5, 7, 6, 1)  # the backplate's ridge
    m.box("body", "plate", -3, -13, -2.5, 6, 1, 5)  # the gorget
    m.box("body", "tabard", -2, -3, -3.2, 4, 9, 0)
    for k, x in enumerate((-4.5, 2.5)):  # tassets
        m.box("body", "plate", x, -3, -3, 2, 3, 1)
    m.part("cape", "body", (0, -12, 3.2), (0.1, 0, 0))
    m.box("cape", "cape", -4.5, 0, 0, 9, 17, 1)
    m.part("head", "body", (0, -13, 0))
    m.box("head", "helm", -3.5, -7, -3.5, 7, 7, 7)
    m.box("head", "plate", -0.5, -9, -3, 1, 2, 6)  # the crest
    m.box("head", "plate", -3, -2, -4, 6, 2, 1)  # the bevor
    for side, sx in sides():
        m.box("head", "horn", m_(sx, -5.5, 2), -6, -1, 2, 2, 2)
        m.box("head", "horn", m_(sx, -6.5, 1), -9, -1, 1, 3, 1)
        m.box("head", "horn", m_(sx, -6.5, 1), -11, -2, 1, 2, 1)
        m.part(f"{side}_arm", "body", (6 * sx, -11, 0))
        m.box(f"{side}_arm", "plate", -3, -2.5, -3, 6, 3, 6)  # the pauldron, in two lames
        m.box(f"{side}_arm", "plate", -2.5, 0.5, -2.5, 5, 2, 5)
        m.box(f"{side}_arm", "horn", -0.5, -4.5, -0.5, 1, 2, 1)
        m.box(f"{side}_arm", "leather", -1.5, 2, -1.5, 3, 4, 3)
        m.box(f"{side}_arm", "plate", -2, 6, -2, 4, 4, 4)  # the vambrace
        m.box(f"{side}_arm", "plate", -2, 10, -2, 4, 2, 4)  # the gauntlet
    m.part("weapon", "right_arm", (0, 11, 0), (-0.6, 0, 0))
    m.box("weapon", "leather", -0.5, -4, -0.5, 1, 6, 1)
    m.box("weapon", "gold", -1, -5, -1, 2, 1, 2)  # the pommel
    m.box("weapon", "gold", -0.5, 2, -4, 1, 1, 8)  # the guard
    m.box("weapon", "blade", -0.5, 3, -2, 1, 18, 4)
    m.box("weapon", "blade", -0.5, 21, -1, 1, 3, 2)


def eye_acolyte(m):
    """A tall priest in blood red under a deep hood, its face a gold mask of one burning eye; an ember turns over its
    right hand and a censer swings from its left."""
    m.part("body", None, (0, 9, 0))
    m.box("body", "robe_dark", -4, -10, -2.5, 8, 11, 5)
    m.box("body", "gold", -1.5, -10, -2.8, 3, 11, 0)  # the stole
    m.box("body", "gold", -4.5, -11, -3, 9, 1, 6)  # the collar's rim
    m.box("body", "robe", -4.5, -14, -3, 9, 3, 6)  # the high collar
    m.box("body", "leather", -4.5, -2, -3, 9, 1, 6)  # the girdle
    m.part("skirt", "body", (0, 1, 0))
    m.box("skirt", "robe", -4.5, 0, -3, 9, 8, 6)
    m.part("tatter", "skirt", (0, 8, 0))
    m.box("tatter", "robe_end", -5.5, 0, -3.5, 11, 6, 7)
    m.part("head", "body", (0, -12, 0))
    m.box("head", "cowl", -4.5, -9, -4.5, 9, 10, 9)
    m.box("head", "mask", -2.5, -6, -4.7, 5, 4, 1)
    m.box("head", "robe", -2, -12, -1, 4, 3, 4)  # the hood's peak
    m.box("head", "robe", -1, -14, 0, 2, 2, 3)
    m.part("crown", "head", (0, -4, 4.6))
    for k in range(7):  # gold rays standing up behind the hood
        a = (k - 3) * 0.32
        m.part(f"ray{k}", "crown", (0, 0, 0), (0, 0, a))
        m.box(f"ray{k}", "gold", -0.5, -9 - (2 if k % 2 == 0 else 0), 0, 1, 4 + (2 if k % 2 == 0 else 0), 1)
    for side, sx in sides():
        m.part(f"{side}_arm", "body", (5.5 * sx, -10, 0), (0, 0, -0.12 * sx))
        m.box(f"{side}_arm", "robe_dark", -1.5, -1, -1.5, 3, 6, 3)
        m.box(f"{side}_arm", "robe", -3, 5, -3, 6, 5, 6)  # the bell sleeve
        m.box(f"{side}_arm", "gold", -3, 9, -3, 6, 1, 6)
        m.box(f"{side}_arm", "skin", -1, 10, -1, 2, 3, 2)
    m.part("orb", "right_arm", (0, 16, -1))
    m.box("orb", "orb", -1.5, -1.5, -1.5, 3, 3, 3)
    m.part("censer", "left_arm", (0, 13, 0))
    link_chain(m, "censer", 3, size=2)
    m.box("censer", "censer", -1.5, 4, -1.5, 3, 4, 3)
    m.box("censer", "gold", -1, 3, -1, 2, 1, 2)


def gatewarden(m):
    """The keeper of the Keep's gate: a hunched siege of black iron, a furnace burning in its belly and behind the cage
    of its helm, chimneys smoking on its back, horns, its keys at its belt, and a spiked ball on a chain of real links."""
    for side, sx in sides():
        m.part(f"{side}_leg", None, (4.5 * sx, 12, 0))
        m.box(f"{side}_leg", "warplate", -3, 0, -3, 6, 5, 6)
        m.box(f"{side}_leg", "warplate", -3.5, 4, -4, 7, 3, 2)
        m.box(f"{side}_leg", "spike", -0.5, 4, -5, 1, 1, 1)
        m.box(f"{side}_leg", "warplate", -3, 6, -3, 6, 5, 6)
        m.box(f"{side}_leg", "warplate", -3.5, 11, -4.5, 7, 1, 8)
        for x in (-3, -0.5, 2):
            m.box(f"{side}_leg", "spike", x, 11, -5.5, 1, 1, 1)
    m.part("body", None, (0, 12, 0), (0.22, 0, 0))
    m.box("body", "warplate", -6, -3, -4, 12, 3, 8)
    m.box("body", "furnace", -6.5, -9, -4.5, 13, 6, 9)  # the belly, a furnace behind bars
    m.box("body", "warplate", -8, -16, -5.5, 16, 7, 11)  # the chest
    m.box("body", "warplate", -7, -18, -2.5, 14, 2, 8)  # the hump of the shoulders
    m.box("body", "iron", -7, -10, -5, 14, 1, 1)  # a band over the furnace
    for k, x in enumerate((-5, -1, 3)):  # chimneys on its back
        m.box("body", "chimney", x, -21 - (k % 2) * 2, 3, 2, 7 + (k % 2) * 2, 2)
    for k, x in enumerate((-7, -3, 1, 5)):  # spines down the back
        m.box("body", "spike", x + 0.5, -18, 5.5, 1, 1, 2)
    m.box("body", "leather", -6.5, -3.5, -4.6, 13, 1, 9)  # the belt
    m.box("body", "lock", 3, -3, -5.2, 3, 3, 1)  # the ring of keys
    for k, x in enumerate((3, 4, 5)):
        m.box("body", "gold", x, 0, -5, 1, 2 + k % 2, 0)
    link_chain(m, "body", 5, -3.5, -5.8, 3)  # a chain over its chest
    m.part("head", "body", (0, -15, -3.5))
    m.box("head", "cage", -4, -6, -4.5, 8, 7, 7)
    m.box("head", "warplate", -4.5, -7, -3.5, 9, 1, 6)
    for side, sx in sides():
        m.box("head", "spike", m_(sx, -6.5, 3), -5, -1, 3, 2, 2)  # horns, sweeping forward
        m.box("head", "spike", m_(sx, -8, 2), -8, -2, 2, 3, 2)
        m.box("head", "spike", m_(sx, -8, 1), -10, -4, 1, 2, 2)
        m.part(f"{side}_arm", "body", (9.5 * sx, -14, 0))
        m.box(f"{side}_arm", "warplate", -4, -3, -4.5, 8, 5, 9)  # the pauldron
        m.box(f"{side}_arm", "spike", -2.5, -5, -0.5, 1, 2, 1)
        m.box(f"{side}_arm", "spike", 1.5, -6, -0.5, 1, 3, 1)
        m.box(f"{side}_arm", "iron", -2.5, 2, -2.5, 5, 5, 5)
        m.box(f"{side}_arm", "warplate", -3, 7, -3, 6, 6, 6)
        m.box(f"{side}_arm", "iron", -3.5, 9, -3.5, 7, 1, 7)
        m.box(f"{side}_arm", "warplate", -3.5, 13, -3.5, 7, 5, 7)  # the fist
    m.part("weapon", "right_arm", (0, 18, 0))
    link_chain(m, "weapon", 6, size=3)
    m.part("ball", "weapon", (0, 13, 0))
    m.box("ball", "warplate", -4, 0, -4, 8, 8, 8)
    for x, y, z, w, hh, d in ((-1, 8, -1, 2, 3, 2), (-7, 3, -1, 3, 2, 2), (4, 3, -1, 3, 2, 2), (-1, 3, -7, 2, 2, 3),
                              (-1, 3, 4, 2, 2, 3), (-1, -2, -1, 2, 2, 2)):
        m.box("ball", "spike", x, y, z, w, hh, d)


# per creature: name, shape, texture size
CREATURES = {"ash_husk": ("Ash Husk", ash_husk, (128, 128)), "ashen_wretch": ("Ashen Wretch", ashen_wretch, (128, 128)),
             "chain_wraith": ("Chain Wraith", chain_wraith, (128, 128)),
             "bloodbound_knight": ("Bloodbound Knight", bloodbound_knight, (128, 128)),
             "eye_acolyte": ("Eye Acolyte", eye_acolyte, (128, 128)),
             "gatewarden": ("The Gatewarden", gatewarden, (256, 256))}


# ---------------------------------------------------------------- the Rift Wretch (people/RiftWretch and rift/RiftFlyer)

def wretch_material(m, q):
    """What the winged thing out of the stone is made of; the rest is the creatures' (material)."""
    g = h(q.tx, q.ty, 41)
    if m == "hide":  # leathery black skin, scabbed, the corruption showing through in thin lines
        if lines(q, 0.22, 43):
            return ember_line(q), True
        return grain(q, (44, 28, 34) if q.j % 4 else (34, 22, 28), 0.3), False
    if m == "chest":  # a narrow keel of a chest, ribs standing out over the burning inside
        if q.face != "front":
            return wretch_material("hide", q)
        mid = (q.fw - 1) / 2
        if abs(q.i - mid) < 0.6:
            return grain(q, (120, 100, 92)), False  # the keel bone
        if q.j % 2 == 1 and q.j < q.fh - 1:
            return shade((132, 112, 100), 1.1 - 0.25 * abs(q.i - mid) / mid), False
        heat = 1 - abs(q.i - mid) / (mid + 1) * 0.8 - q.j / q.fh * 0.4
        return (CORE if heat > 0.75 else HOT if heat > 0.45 else EMBER), True
    if m == "wskull":  # a long bare skull: four close burning eyes, a mouth split back to the ears
        mid = (q.fw - 1) / 2
        if q.face == "front":
            if q.j == 1 and abs(q.i - mid) in (0.5, 1.5):
                return (CORE if abs(q.i - mid) < 1 else HOT), True
            if q.j == q.fh - 1:
                return ((214, 198, 170) if q.i % 2 == 0 else (30, 4, 6)), False
            return shade((150, 132, 116), 1.05 - 0.1 * q.j + 0.12 * g), False
        if q.face == "top" and q.j < 3 and abs(q.i - mid) in (0.5, 1.5):
            return (HOT, True) if q.j == 0 else (shade((150, 132, 116), 0.7), False)  # the eyes from above, in pits
        if q.face in ("left", "right") and q.j == q.fh - 1:
            return ((214, 198, 170) if q.i % 2 else (30, 4, 6)), False  # the teeth run back along the jaw
        if q.face == "top":
            return shade((150, 132, 116), 0.95 + 0.15 * g), False
        return shade((128, 110, 98), 0.85 + 0.2 * g - 0.04 * q.j), False
    if m == "wjaw":
        if q.face == "top":
            return mix(EMBER, (60, 4, 4), 0.35 + 0.3 * g), True  # the burning gullet
        if q.face in ("front", "left", "right") and q.j == 0:
            return ((214, 198, 170) if q.i % 2 == 0 else (60, 8, 8)), False
        return shade((118, 100, 90), 0.85 + 0.2 * g), False
    if m == "finger":  # the long bones of the wing, pale at the knuckles
        return shade((110, 84, 84), 0.8 + 0.35 * (q.i % 4 == 0) + 0.15 * g), False
    if m in ("web", "webtip"):  # membrane: thin dark red, veined with light, torn and holed at the trailing edge
        tear = (0, 1, 3, 1, 0, 2, 5, 2, 0, 1, 2, 4, 1)[(q.i + (5 if m == "webtip" else 0)) % 13]
        if m == "webtip":
            tear += max(0, int(abs(q.x)) - q.fw // 2)  # narrowing toward the fingertip (x runs out from the wrist)
        if q.j >= q.fh - tear or (h(q.tx // 2, q.ty // 2, 47) > 0.985 and 1 < q.j < q.fh - tear - 1):
            return None, False
        if q.j < q.fh - tear - 1 and lines(q, 0.8, 49):
            return mix(BLOOD, HOT, 0.25 + 0.35 * g), True  # veins of light, running down from the bone
        smooth = h(q.tx // 3, q.ty // 3, 53)
        return shade((122, 22, 30), (0.62 if q.j >= q.fh - tear - 1 else 0.9 + 0.15 * smooth) - 0.2 * q.j / q.fh), False
    if m == "spine":  # ridge spines down its back, bone fading to black
        return shade((150, 124, 108), 1.0 - 0.45 * q.j / max(1, q.fh - 1)), False
    return material(m, q)


def rift_wretch(m):
    """A starved, bat-winged thing some three blocks across the wings: a keel of a chest burning between its ribs, a long
    bare skull with four close burning eyes and a mouth split back to its ears, wings of torn red membrane on long
    fingers, hooked thumbs, clawed hands held up to grab, talons, and a long barbed tail.
    Part names: client/people/RiftWretchModel."""
    m.part("torso", None, (0, 14, 0))
    m.box("torso", "chest", -3, -5, -2, 6, 7, 4)
    m.box("torso", "hide", -2, 2, -1.5, 4, 3, 3)  # the pinched belly
    m.box("torso", "hide", -4, -6, -1.5, 8, 2, 4)  # the shoulders, hunched up round the neck
    for k, y in enumerate((-6, -4, -2, 0, 2)):
        m.box("torso", "spine", -0.5, y - (k == 0), 2, 1, 2, 1 + (k < 3))
    m.part("head", "torso", (0, -5.5, -1))
    m.box("head", "wskull", -2.5, -3, -6.5, 5, 3, 7)  # long and low, pushed forward
    m.box("head", "hide", -3, -3.5, -0.5, 6, 3, 3)  # the back of the skull
    for side, sx in sides():  # horns swept back along the skull, curling down
        m.box("head", "horn", m_(sx, -3.5, 1), -4, -2, 1, 1, 4)
        m.box("head", "horn", m_(sx, -3.5, 1), -4.5, 2, 1, 1, 3)
        m.box("head", "horn", m_(sx, -3.5, 1), -4, 4.5, 1, 2, 1)
    m.box("head", "spine", -0.5, -4.5, -3, 1, 1, 5)  # a crest
    m.part("jaw", "head", (0, 0, 0))
    m.box("jaw", "wjaw", -2, 0, -6, 4, 1, 6)
    for side, sx in sides():
        # the wing: the arm bone out to the wrist, then the tip with its long fingers fanning the membrane
        m.part(f"{side}_wing", "torso", (3 * sx, -5, 1), (0, 0, 0.18 * sx))
        m.box(f"{side}_wing", "finger", m_(sx, -10, 10), -1, -0.5, 10, 1, 1)
        m.box(f"{side}_wing", "hide", m_(sx, -3, 3), -1.5, -1, 3, 2, 2)  # the shoulder's muscle
        m.box(f"{side}_wing", "web", m_(sx, -10, 10), 0, 0, 10, 12, 0)
        m.part(f"{side}_tip", f"{side}_wing", (10 * sx, -0.5, 0), (0, 0, -0.3 * sx))
        m.box(f"{side}_tip", "finger", m_(sx, -1.5, 2), -1, -1, 2, 2, 2)  # the wrist
        m.box(f"{side}_tip", "claw", m_(sx, -1, 1), -3, -1, 1, 2, 1)  # the hooked thumb
        m.box(f"{side}_tip", "claw", m_(sx, -1, 1), -4, -2, 1, 1, 1)
        for k, (turn, long, deep) in enumerate(((0.12, 13, 8), (0.62, 12, 7), (1.12, 10, 6))):
            # three long fingers fanning out and down from the wrist, the membrane hanging behind each
            f = f"{side}_finger{k}"
            m.part(f, f"{side}_tip", (0, 0, 0), (0, 0, turn * sx))
            m.box(f, "finger", m_(sx, -long, long), -0.5, -0.5, long, 1, 1)
            m.box(f, "claw", m_(sx, -long - 1, 1), -0.5, -0.5, 1, 1, 1)
            m.box(f, "webtip", m_(sx, -long, long), 0.5, 0.01 * k, long, deep, 0)
        m.part(f"{side}_arm", "torso", (3.5 * sx, -4, -1))
        m.box(f"{side}_arm", "hide", -0.5, 0, -0.5, 1, 5, 1)
        m.box(f"{side}_arm", "hide", -1, 4.5, -1.5, 2, 1, 2)
        for k, fx in enumerate((-1, 0, 1)):  # three hooked fingers
            m.box(f"{side}_arm", "claw", fx - 0.5, 5.5, -1.5 - (k == 1), 1, 2 + (k == 1), 1)
        m.part(f"{side}_leg", "torso", (1.5 * sx, 4.5, 0))
        m.box(f"{side}_leg", "hide", -1, 0, -1, 2, 3, 2)  # the haunch
        m.box(f"{side}_leg", "hide", -0.5, 3, 0, 1, 3, 1)  # the shin, bent back
        m.box(f"{side}_leg", "claw", -1.5, 6, -2, 1, 1, 3)  # talons
        m.box(f"{side}_leg", "claw", 0.5, 6, -2, 1, 1, 3)
        m.box(f"{side}_leg", "claw", -0.5, 6, 0.5, 1, 1, 2)
    m.part("tail", "torso", (0, 4.5, 1), (-0.9, 0, 0))
    m.box("tail", "hide", -1, 0, -1, 2, 6, 2)
    m.box("tail", "spine", -0.5, 1, 1, 1, 1, 1)
    m.box("tail", "spine", -0.5, 4, 1, 1, 1, 1)
    m.part("tail_end", "tail", (0, 6, 0), (0.45, 0, 0))
    m.box("tail_end", "hide", -0.5, 0, -0.5, 1, 7, 1)
    m.box("tail_end", "claw", -0.5, 7, -0.5, 1, 4, 1)  # the barb, with two hooks
    m.box("tail_end", "claw", -2, 7, -0.5, 1, 2, 1)
    m.box("tail_end", "claw", 1, 7, -0.5, 1, 2, 1)
