"""The Craft Streets' own pieces (docs/capital-plan.md, "Craft Streets: bygget"): the shop fronts' folding shutters (the
lower leaf let down as a counter with the trade's wares on it, the upper propped out as a hood), hanging trade signs on
iron brackets, and each workshop's tools: the smith's forge, anvil, quench tub and tool board; the cooper's half-raised
barrels, hoops, shaving horse and stave fire; the joiner's bench, pole lathe, sawhorse and planks; the weaver's loom,
spinning wheel and cloth; the dyer's vats, copper and skein rack; the chandler's dipping frame, wax pot and candles; the
glassblower's furnace, marver and bottles; the potter's wheel, kiln and pots; the cobbler's bench and boots; the
locksmith's bench and key board; the tanner's hide frames and beam; and the cloth and washing hung across the lanes.
Grey and brown oak, black iron, brick, clay; madder, ochre, weld and leaf green. No city blue.

Everything faces north (front to z = 0, a wall piece's wall behind z = 16); left is west (x = 0). A run east-west has
part 0 single, 1 west end, 2 middle, 3 east end; a piece two cells high is drawn whole and cut by ``split``."""
import math

from castle_furniture_arcane import _cloth, _metal, _tex
from castle_furniture_hall import flat
from castle_furniture_keep import split

NS, WE, UD = ("north", "south"), ("west", "east"), ("up", "down")
SIDES = NS + WE
MADDER, OCHRE, LEAF, WALNUT, CREAM, INK = (166, 54, 42), (206, 156, 60), (86, 124, 62), (110, 74, 46), (230, 216, 182), (54, 42, 34)
DYES = {"red": (150, 40, 34), "yellow": (214, 170, 46), "green": (70, 112, 52), "brown": (96, 64, 40)}


# ---------------------------------------------------------------- textures

def _clay(x, y, r):
    g = math.sin(x * 1.3 + y * 0.4) + math.sin(y * 0.9 - x * 0.7)
    return (150, 126, 104) if g > 1.0 else (112, 92, 76) if g < -1.1 else (132, 110, 90)


def _terracotta(x, y, r):
    if y % 5 == 0:
        return (148, 76, 46)
    return (192, 106, 64) if (x + y) % 7 else (172, 94, 56)


def _brick(x, y, r):
    if y % 4 == 3 or (x + (y // 4 % 2) * 4) % 8 == 0:
        return (92, 80, 74)
    return ((150, 68, 50), (132, 60, 46), (164, 80, 58))[(x // 8 * 3 + y // 4) % 3]


def _coal(x, y, r):
    g = math.sin(x * 1.7 + y * 0.9) + math.sin(y * 1.9 - x * 1.1)
    return (255, 214, 96) if g > 1.3 else (240, 120, 36) if g > 0.2 else (150, 40, 20) if g > -0.9 else (40, 30, 28)


def _liquid(c):
    def fn(x, y, r):
        g = math.sin(x * 0.7 + math.sin(y * 0.6) * 1.8) + math.sin(y * 1.0 - x * 0.35)
        return tuple(min(255, v + 34) for v in c) if g > 1.3 else tuple(int(v * 0.8) for v in c) if g < -1.2 else c
    return fn


def _bolt(c):
    """Cloth rolled on a bolt: bands of the turns, a lighter weave."""
    def fn(x, y, r):
        k = tuple(int(v * 0.78) for v in c) if y % 4 == 3 else tuple(min(255, v + 14) for v in c) if (x + y) % 5 == 0 else c
        return k
    return fn


def _hanging(c, stripe=None):
    """A length of dyed cloth hung to dry: soft folds down it, a darker hem."""
    def fn(x, y, r):
        if y >= 14:
            return tuple(int(v * 0.7) for v in c)
        k = c if (x // 2) % 3 else tuple(int(v * 0.86) for v in c)
        if stripe and y in (3, 4, 10):
            k = stripe
        return k
    return fn


def _hide(x, y, r):
    d = abs(x - 7.5) / 8 + abs(y - 7.5) / 9
    if d > 0.98:
        return None
    return (214, 186, 140) if d < 0.5 and (x * 3 + y) % 9 else (190, 150, 100) if d < 0.85 else (150, 112, 74)


def _glass(c):
    def fn(x, y, r):
        return tuple(min(255, v + 60) for v in c) if x in (3, 4) and 2 < y < 12 else c
    return fn


def _shavings(x, y, r):
    return (224, 190, 130) if (x * 5 + y * 3) % 4 else (186, 146, 92)


def _wool(c):
    def fn(x, y, r):
        return tuple(min(255, v + 22) for v in c) if (x + 2 * y) % 4 == 0 else tuple(int(v * 0.84) for v in c) if (x - y) % 5 == 0 else c
    return fn


def _keys(x, y, r):
    """A board of hooks with keys: dark oak, brass keys in rows."""
    if (x % 4 == 1 and y % 5 in (1, 2, 3)) or (x % 4 == 1 and y % 5 == 0 and (x + y) % 3):
        return (204, 168, 70)
    if x % 4 == 2 and y % 5 == 1:
        return (204, 168, 70)
    return (80, 62, 46) if (x + y // 5) % 7 else (64, 50, 38)


# the painted trade signs: a dark frame, a cream field, the trade's mark (u right, v up, both -7.5..7.5)
def _sign(mark, field=CREAM):
    def fn(x, y, r):
        if x in (0, 15) or y in (0, 15):
            return INK
        if x in (1, 14) or y in (1, 14):
            return OCHRE
        return mark(x - 7.5, 7.5 - y) or field
    return fn


def _m_smith(u, v):         # an anvil under a hammer
    if -5 <= u <= 4 and -2 <= v <= 0 or -2 <= u <= 1 and -5 <= v < -2 or -4 <= u <= 3 and v == -5.5:
        return (52, 52, 58)
    if 4 < u <= 6 and -1.5 <= v <= -0.5:
        return (52, 52, 58)
    if abs(u - v + 1) < 1 and 0 < v < 5:
        return WALNUT
    return (120, 120, 128) if 1 <= u <= 5 and 4 <= v <= 6 else None


def _m_cooper(u, v):        # a barrel, end on
    if (u / 5) ** 2 + (v / 6) ** 2 <= 1:
        if abs(v - 3) < 0.7 or abs(v + 3) < 0.7:
            return (52, 52, 58)
        return (150, 104, 62) if int(u + 6) % 3 else (110, 74, 44)
    return None


def _m_joiner(u, v):        # a plane over a saw
    if -5 <= u <= 5 and 1 <= v <= 4:
        return (150, 104, 62) if v < 4 else WALNUT
    if -1 <= u <= 1 and 4 <= v <= 6:
        return WALNUT
    if -6 <= u <= 4 and -4 <= v <= -2 + (u + 6) * 0.1:
        return (170, 172, 180) if v > -3.6 or int(u) % 2 else (120, 120, 128)
    return MADDER if 4 < u <= 6 and -4 <= v <= -1 else None


def _m_weaver(u, v):        # a shuttle on a length of cloth
    if -6 <= u <= 6 and -6 <= v <= -1:
        return MADDER if (int(u + 7) + int(v + 7)) % 3 else OCHRE
    if abs(v - 2.5) < 1.6 - abs(u) * 0.22 and abs(u) < 6.5:
        return (150, 104, 62) if abs(u) > 1 else (240, 230, 200)
    return None


def _m_dyer(u, v):          # a skein hung over a vat
    if -5 <= u <= 5 and -6 <= v <= -1:
        return (110, 74, 44) if abs(v + 2) > 0.6 else (52, 52, 58)
    if -4 <= u <= 4 and -1 < v <= 0:
        return DYES["red"]
    if abs(u) < 2.5 and 1 <= v <= 6:
        return DYES["yellow"] if abs(u) > 0.8 else (160, 120, 30)
    return None


def _m_chandler(u, v):      # three candles of falling height
    for cx, top in ((-3.5, 3), (0, 5), (3.5, 1)):
        if abs(u - cx) < 1.1 and -6 <= v <= top:
            return (244, 232, 200)
        if abs(u - cx) < 0.9 and top < v <= top + 2.4 - abs(u - cx):
            return (250, 190, 60)
    return (110, 74, 44) if -6.5 <= v < -5 and abs(u) < 6 else None


def _m_glass(u, v):         # a bottle and a goblet
    if -5 <= u <= -1 and -6 <= v <= 1 or -4 <= u <= -2 and 1 < v <= 5:
        return (126, 160, 70)
    if 1.5 <= u <= 5.5 and 0 <= v <= 4 - (abs(u - 3.5) > 1.6) * 0:
        return (214, 160, 60) if (u - 3.5) ** 2 / 4 + (v - 2) ** 2 / 4 <= 1 else None
    if abs(u - 3.5) < 0.6 and -5 <= v < 0 or 1.5 <= u <= 5.5 and -6 <= v < -5:
        return (214, 160, 60)
    return None


def _m_potter(u, v):        # a jug
    if (u / 4.5) ** 2 + ((v + 1.5) / 4.5) ** 2 <= 1 or abs(u) < 2 and -1 <= v <= 5:
        return (192, 106, 64) if abs(v - 1) > 0.7 else (150, 70, 40)
    if 3 <= u <= 5.5 and -1 <= v <= 3 and not (3.8 < u < 4.8 and 0 < v < 2):
        return (192, 106, 64)
    return None


def _m_cobbler(u, v):       # a boot
    if -3 <= u <= 1 and -2 <= v <= 6:
        return (96, 58, 34) if v < 5 else (140, 92, 54)
    if -3 <= u <= 6 and -6 <= v < -2:
        return (96, 58, 34) if v > -5.2 else INK
    return None


def _m_lock(u, v):          # a key
    if (u + 3) ** 2 + (v - 1) ** 2 <= 9 and (u + 3) ** 2 + (v - 1) ** 2 > 2:
        return (204, 168, 70)
    if -0.5 <= u <= 6 and 0 <= v <= 1.6:
        return (204, 168, 70)
    return (204, 168, 70) if 3.5 <= u <= 6 and -2 <= v < 0 and int(u * 2) % 2 == 0 else None


def _m_tanner(u, v):        # a stretched hide on its frame
    if abs(u) >= 6 or abs(v) >= 6:
        return (110, 74, 44) if abs(u) < 7 and abs(v) < 7 else None
    return (210, 176, 126) if abs(u) / 5.4 + abs(v) / 5.8 < 1 else None


def _m_guild(u, v):         # the craft guild's mark: a hammer crossed with a shuttle under a crown
    if abs(u - v) < 1.0 and -5 < u < 5:
        return (52, 52, 58)
    if abs(u + v) < 1.4 - abs(u - v) * 0.0 and -5 < u < 5 and abs(u + v) < 1.6 - abs(u) * 0.15:
        return (150, 104, 62)
    if 3 <= v <= 6.5 and abs(u) < 4 and (v < 5 or abs(u) in (0.5, 3.5) or abs(abs(u) - 2) < 0.6):
        return OCHRE if v < 5 else MADDER
    return None


MARKS = (_m_smith, _m_cooper, _m_joiner, _m_weaver, _m_dyer, _m_chandler, _m_glass, _m_potter, _m_cobbler, _m_lock, _m_tanner, _m_guild)


def _textures():
    t = {"craft_clay": _tex(_clay, 1201, 3), "craft_terracotta": _tex(_terracotta, 1202, 3), "craft_brick": _tex(_brick, 1203, 4),
         "craft_coal": _tex(_coal, 1204, 6), "craft_hide": _tex(_hide, 1205, 3), "craft_shavings": _tex(_shavings, 1206, 4), "craft_keys": _tex(_keys, 1207, 2),
         "craft_glass_amber": _tex(_glass((206, 148, 52)), 1208, 3), "craft_glass_green": _tex(_glass((110, 150, 70)), 1209, 3),
         "craft_glass_clear": _tex(_glass((206, 214, 200)), 1210, 3), "craft_glow": _tex(lambda x, y, r: (255, 200, 90) if (x + y) % 3 else (255, 150, 50), 1211, 6),
         "craft_wax": _tex(lambda x, y, r: (244, 232, 198) if y % 5 else (226, 210, 170), 1212, 3), "craft_leather": _tex(_cloth((128, 78, 44), (90, 52, 28), (162, 108, 64)), 1213, 3)}
    for name, c in DYES.items():
        t[f"craft_dye_{name}"] = _tex(_liquid(c), 1220 + len(t), 3)
    for name, c in (("madder", MADDER), ("ochre", OCHRE), ("leaf", LEAF), ("cream", (226, 214, 184)), ("russet", (140, 70, 40))):
        t[f"craft_bolt_{name}"] = _tex(_bolt(c), 1240 + len(t), 3)
        t[f"craft_cloth_{name}"] = _tex(_hanging(c, (226, 214, 184) if name in ("madder", "leaf") else None), 1260 + len(t), 2)
        t[f"craft_wool_{name}"] = _tex(_wool(c), 1280 + len(t), 3)
    for i, m in enumerate(MARKS):
        t[f"craft_sign_{i}"] = _tex(_sign(m), 1300 + i, 2)
    return t


# ---------------------------------------------------------------- the pieces

def register(F):
    F.mats.update(_textures())
    OH, OV, IR, ROPE, BT, ST, STO, WATER = "street_oak_h", "street_oak_v", "street_iron", "street_rope", "street_bits", "street_stave", "street_stone", "street_water"
    BRICK, CLAY, TERRA, COAL, GLOW = "craft_brick", "craft_clay", "craft_terracotta", "craft_coal", "craft_glow"
    B = F.box

    def block(bid, name, parts, **kw):
        F.block("castle_craft_" + bid, name, [flat(p) for p in parts], **kw)

    def sq(y0, y1, r, mat, cx=8, cz=8, **kw):
        return B((cx - r, y0, cz - r), (cx + r, y1, cz + r), mat, **kw)

    def rnd(y0, y1, r, mat, cx=8, cz=8, **kw):
        a = r * 0.82
        return [sq(y0, y1, a, mat, cx, cz, **kw), sq(y0, y1, a, mat, cx, cz, rot=("y", 45, (cx, y0, cz)), **kw)]

    def disc(cx, cy, z0, z1, r, mat):
        """A round in the x-y plane (a wheel seen from the front)."""
        a = r * 0.82
        return [B((cx - a, cy - a, z0), (cx + a, cy + a, z1), mat), B((cx - a, cy - a, z0), (cx + a, cy + a, z1), mat, rot=("z", 45, (cx, cy, z0)))]

    def wheel(cx, cy, z0, z1, r, mat, t=1.0):
        """A spoked wheel in the x-y plane: a rim of eight short boards, two spokes crossed, a hub."""
        els = []
        for a in (0, 45):
            rot = {"rot": ("z", a, (cx, cy, z0))} if a else {}
            els += [B((cx - r * 0.42, cy + r - t, z0), (cx + r * 0.42, cy + r, z1), mat, **rot), B((cx - r * 0.42, cy - r, z0), (cx + r * 0.42, cy - r + t, z1), mat, **rot),
                    B((cx - r, cy - r * 0.42, z0), (cx - r + t, cy + r * 0.42, z1), mat, **rot), B((cx + r - t, cy - r * 0.42, z0), (cx + r, cy + r * 0.42, z1), mat, **rot),
                    B((cx - 0.4, cy - r, z0 + 0.2), (cx + 0.4, cy + r, z1 - 0.2), mat, **rot), B((cx - r, cy - 0.4, z0 + 0.2), (cx + r, cy + 0.4, z1 - 0.2), mat, **rot)]
        return els + [disc(cx, cy, z0 - 0.4, z1 + 0.4, 1.4, IR)]

    def barrel(cx, cz, y0, h, r, top=None, hoops=(0.2, 0.72)):
        els = [rnd(y0, y0 + h * 0.14, r * 0.88, ST, cx, cz), rnd(y0 + h * 0.14, y0 + h * 0.86, r, ST, cx, cz), rnd(y0 + h * 0.86, y0 + h, r * 0.88, ST, cx, cz)]
        els += [rnd(y0 + h * k, y0 + h * k + 0.8, r + 0.2, IR, cx, cz) for k in hoops]
        if top:
            els += [sq(y0 + h, y0 + h + 0.03, r * 0.62, top, cx, cz, faces=("up",)), sq(y0 + h, y0 + h + 0.03, r * 0.62, top, cx, cz, faces=("up",), rot=("y", 45, (cx, y0 + h, cz)))]
        return els

    def bit(lo, hi, i, **kw):
        x, y = i % 4 * 4, i // 4 * 4
        return B(lo, hi, BT, uv={f: (x, y, x + 4, y + 4) for f in UD + SIDES}, **kw)

    def legs(x0, x1, z0, z1, h, mat=OV, t=1.4):
        return [B((x, 0, z), (x + t, h, z + t), mat) for x in (x0, x1 - t) for z in (z0, z1 - t)]

    def ends(left, right):
        return (0.5 if left else 0), (15.5 if right else 16)

    # ---- the lower shutter let down as a counter: a ledge under the opening, the leaf out on two chains, the trade's wares
    def jug(cx, cz, y, mat=TERRA, h=3.4, r=1.6):
        return [rnd(y, y + h * 0.7, r, mat, cx, cz), rnd(y + h * 0.7, y + h, r * 0.55, mat, cx, cz)]

    def bottle(cx, cz, y, mat, h=4.2):
        return [rnd(y, y + h * 0.62, 1.1, mat, cx, cz), sq(y + h * 0.62, y + h, 0.45, mat, cx, cz), sq(y + h, y + h + 0.4, 0.55, "oak", cx, cz)]

    def candle(cx, cz, y, h=5, lit=False):
        els = [sq(y, y + h, 0.55, "craft_wax", cx, cz)]
        return els + ([F.cross((cx, y + h, cz), 1.6, 2.0, "flame")] if lit else [B((cx - 0.1, y + h, cz - 0.1), (cx + 0.1, y + h + 0.6, cz + 0.1), "soot")])

    def boot(cx, cz, y, mat="craft_leather", flip=False):
        d = -1 if flip else 1
        return [B((cx - 1.2, y, cz - 1.2), (cx + 1.2, y + 5, cz + 1.2), mat), B((cx - 1.2, y, cz + d * 1.2 - (2.6 if flip else 0)), (cx + 1.2, y + 1.8, cz + d * 1.2 + (0 if flip else 2.6)), mat),
                B((cx - 1.3, y, cz - 1.3), (cx + 1.3, y + 0.5, cz + 1.3), "soot")]

    def ware(kind, x0, x1):
        y = 10.4
        if kind == "cloth":
            return [B((x0 + 1, y, -7), (x1 - 1, y + 0.6, -1), "craft_bolt_cream"), B((x0 + 1.5, y + 0.6, -6.5), (x0 + 7, y + 3, -4), "craft_bolt_madder"),
                    B((x0 + 1.5, y + 0.6, -3.6), (x0 + 7, y + 2.6, -1.4), "craft_bolt_ochre"), B((x0 + 8, y + 0.6, -6.4), (x1 - 1.5, y + 2.4, -4), "craft_bolt_leaf")]
        if kind == "pots":
            return jug(x0 + 3, -4.5, y) + jug(x0 + 8, -3.5, y, TERRA, 4.4, 2.0) + [rnd(y, y + 1.4, 2.2, TERRA, x0 + 12.6, -4.6), rnd(y + 1.0, y + 1.4, 1.8, CLAY, x0 + 12.6, -4.6)]
        if kind == "boots":
            return boot(x0 + 4, -5, y) + boot(x0 + 7, -5, y) + boot(x0 + 12, -4.4, y, "craft_leather", True)
        if kind == "candles":
            return [B((x0 + 1, y, -7), (x1 - 1, y + 0.5, -1.5), "oak")] + [candle(x0 + cx, cz, y + 0.5, h) for cx, cz, h in ((2.5, -5.5, 5), (4, -5.5, 6), (5.5, -5.5, 4), (9, -3, 6), (11, -3, 5), (13, -3, 6))]
        if kind == "tools":
            return [B((x0 + 1, y, -6.6), (x0 + 7, y + 1, -4.8), IR), B((x0 + 2, y, -3.6), (x0 + 3.2, y + 0.8, -1.2), IR), B((x0 + 1.2, y, -2.4), (x0 + 6, y + 0.6, -1.8), OH),
                    B((x0 + 9, y, -6), (x0 + 14, y + 0.6, -5.2), IR), B((x0 + 9.4, y, -3.8), (x0 + 13.6, y + 2.6, -1.6), IR), B((x0 + 10.4, y + 2.6, -3), (x0 + 12.6, y + 3, -2.4), IR)]
        if kind == "bottles":
            return bottle(x0 + 3, -5, y, "craft_glass_green") + bottle(x0 + 5.6, -3, y, "craft_glass_amber", 3.4) + bottle(x0 + 9, -5.2, y, "craft_glass_clear", 4.8) + \
                bottle(x0 + 12.4, -3.4, y, "craft_glass_amber")
        if kind == "keys":
            return [B((x0 + 1.5, y, -6.5), (x0 + 6, y + 3, -3), IR), B((x0 + 3, y + 3, -5.6), (x0 + 4.6, y + 4.2, -4), IR), B((x0 + 3.4, y + 1, -3.1), (x0 + 4.2, y + 2, -2.9), "gold"),
                    [B((x0 + 8 + i * 1.6, y, -6), (x0 + 8.6 + i * 1.6, y + 0.4, -2.6), "gold") for i in range(4)], B((x0 + 8, y, -2.4), (x0 + 14, y + 0.4, -1.6), IR)]
        if kind == "leather":
            return [B((x0 + 1, y, -7), (x0 + 8, y + 0.6, -1.5), "craft_leather"), B((x0 + 1.5, y + 0.6, -6.4), (x0 + 7.5, y + 1.2, -2), "leather"),
                    rnd(y, y + 2.4, 2.2, "craft_leather", x0 + 11.5, -4.5), rnd(y + 2.4, y + 2.6, 1.0, "gold", x0 + 11.5, -4.5)]
        # a bare board with a cloth on it
        return [B((x0 + 3, y, -6.5), (x1 - 3, y + 0.3, -2), "linen")]

    def counter(kind):
        def make(left, right):
            x0, x1 = ends(left, right)
            els = [B((0, 0, 2), (16, 9, 14), "oak"), B((-0.01, 9, 1.4), (16.01, 10.4, 14.6), OH), B((0, 9, -8), (16, 10.4, 0), "street_pine_h"),
                   B((0, 8.4, -8), (16, 9, -7.2), OH)]
            els += [B((x, 3, -0.4), (x + 1.2, 9, 0.6), IR, rot=("x", -45, (x + 0.6, 3.4, 0))) for x in (2, 12.8)]   # the stays
            els += [B((x, 9.6, -8.4), (x + 0.4, 10.6, 0), IR) for x in (3.5, 12.1)]                                 # the leaf's strap hinges
            return els + ware(kind, x0, x1)
        return make

    def four(kinds):
        return [counter(k)(True, True) for k in kinds]
    block("shop_counter", "Shop Counter (Cloth, Pots, Boots, Candles)", four(("cloth", "pots", "boots", "candles")), shape=(0, 0, 0, 16, 10.4, 14.6))
    block("shop_counter_b", "Shop Counter (Tools, Bottles, Keys, Leather)", four(("tools", "bottles", "keys", "leather")), shape=(0, 0, 0, 16, 10.4, 14.6))

    # ---- the upper shutter propped out as a hood over the opening, its edge painted the house's colour
    def flap(edge):
        tilt = ("x", -22.5, (8, 16, 0))
        els = [B((0, 15, -14), (16, 16, 0), "street_pine_h", rot=tilt), B((0, 14, -14), (16, 15, -13), edge, rot=tilt),
               [B((x, 14, -10), (x + 1, 15, -1), OH, rot=tilt) for x in (1.5, 13.5)],
               [B((x, 8, -0.6), (x + 0.8, 8.8, 0.4), IR) for x in (2, 13.2)], [B((x, 8.4, -6), (x + 0.6, 9, 0), IR, rot=("x", 45, (x, 8.6, 0))) for x in (2.1, 13.3)],
               B((0, 15, 0), (16, 16, 2), OH)]
        return els
    block("shop_flap", "Shop Shutter Hood", [flap(m) for m in ("street_pine_h", "craft_bolt_ochre", "craft_bolt_madder", "craft_bolt_leaf")],
          shape=(0, 4, -8, 16, 16, 2), collide=False)

    # ---- the hanging trade sign: an iron bracket out from the wall with a scroll under it, the board hung square to the
    # front so it is read down the street, both faces painted
    def sign(i):
        tex = f"craft_sign_{i}"
        return [B((7.4, 13.6, -6), (8.6, 14.6, 16), IR), B((7, 11, 15), (9, 16, 16), IR), B((7.6, 8, 4), (8.4, 13.6, 16), IR, rot=("x", 45, (8, 13.6, 16))),
                [B((7.8, 11.6, z), (8.2, 13.6, z + 0.4), IR) for z in (-4, 8)],
                B((7.5, 0, -5), (8.5, 11.6, 9), "street_oak_v", faces=NS + UD), B((7.5, 0, -5), (7.5, 11.6, 9), tex, faces=("west",), uv={"west": (0, 0, 16, 16)}),
                B((8.5, 0, -5), (8.5, 11.6, 9), tex, faces=("east",), uv={"east": (0, 0, 16, 16)}), B((7.2, 11.2, -5.4), (8.8, 11.8, 9.4), OH),
                sq(13.6, 15, 0.9, "gold", 8, -6)]
    block("sign", "Trade Sign (Smith, Cooper, Joiner, Weaver)", [sign(i) for i in range(4)], shape=(7, 0, -5, 9, 16, 16), collide=False)
    block("sign_b", "Trade Sign (Dyer, Chandler, Glassblower, Potter)", [sign(i) for i in range(4, 8)], shape=(7, 0, -5, 9, 16, 16), collide=False)
    block("sign_c", "Trade Sign (Cobbler, Locksmith, Tanner, Guild)", [sign(i) for i in range(8, 12)], shape=(7, 0, -5, 9, 16, 16), collide=False)

    # ---- the smith's forge, two cells: a brick hearth with glowing coals and its bellows; the hood drawing into the flue
    hearth = [B((1, 0, 3), (15, 11, 16), BRICK), B((0.5, 11, 2.5), (15.5, 12, 16), STO), B((2.5, 12, 4.5), (13.5, 12.6, 14), COAL, shade=False),
              B((5, 12.6, 6), (11, 13.4, 12), GLOW, shade=False), B((4.5, 4, 2.6), (11.5, 9, 3), "soot"), B((5, 5, 2.4), (11, 8, 2.6), GLOW, shade=False),
              B((13.6, 12.6, 7), (16, 13.2, 9), IR), B((0.6, 12, 10), (6, 12.6, 11), IR)]
    bellows = [B((-0.4, 6, 4), (1, 10, 13), "leather"), B((-0.6, 9.6, 3.6), (1.2, 10.4, 13.4), OH), B((-0.6, 5.6, 3.6), (1.2, 6.4, 13.4), OH), B((-0.2, 10.4, 4), (0.6, 18, 4.8), OH)]
    hood = [B((0, 20, 2), (16, 22, 16), BRICK), B((2, 22, 4), (14, 26, 16), BRICK), B((4, 26, 6), (12, 32, 16), BRICK), B((-0.4, 19, 1.4), (16.4, 20.2, 16), STO),
            B((1, 18, 1.6), (2, 20, 3), IR), B((14, 18, 1.6), (15, 20, 3), IR)]
    block("forge", "Smith's Forge", split(hearth + bellows + hood, 1), shape=(0, 0, 2, 16, 16, 16), light=13)

    block("anvil", "Anvil on its Block", [[rnd(0, 7, 4.6, "street_logs"), rnd(6.99, 7, 4.59, "street_logs"), B((5, 7, 6), (11, 8.5, 10), "black_steel"), B((6.4, 8.5, 6.8), (9.6, 11, 9.2), "black_steel"),
                                           B((3, 11, 5.8), (13, 13.6, 10.2), "black_steel"), B((13, 11.8, 6.8), (15.4, 13.4, 9.2), "black_steel"), B((1.8, 12.2, 7), (3, 13.6, 9), "black_steel"),
                                           B((9, 13.6, 7), (10.4, 15, 8.6), IR), B((10.4, 14, 7.5), (14.6, 14.6, 8.1), OH), B((4, 13.6, 6.6), (7, 14, 9.2), "craft_glow", shade=False)]],
          shape=(3, 0, 3, 13, 14, 13))
    block("quench_tub", "Quench Tub", [barrel(8, 8, 0, 9, 5.6, WATER, (0.25, 0.75)) + [B((6, 9, 2), (6.6, 13, 13), IR, rot=("z", 22.5, (6.3, 9, 8))), B((9.5, 9, 3), (10.1, 12, 13), IR, rot=("z", -22.5, (9.8, 9, 8)))]],
          shape=(2, 0, 2, 14, 9, 14))
    rack = [B((0.5, 2, 14.4), (15.5, 14, 16), OH), B((0.5, 12.6, 13), (15.5, 13.6, 14.4), OH)]
    for x, ln, mat in ((2.5, 9, IR), (5, 7, IR), (7.5, 10, IR), (10, 6, OH), (12.5, 8, IR)):
        rack += [B((x - 0.3, 13.6 - ln, 13.2), (x + 0.3, 13.6, 13.8), mat), B((x - 1.2, 13.6 - ln - 1.6, 12.8), (x + 1.2, 13.6 - ln, 14.2), IR)]
    block("tool_rack", "Smith's Tool Board", [rack + [B((1, 1, 13), (15, 2, 16), OH), B((3, 2, 13.4), (7, 3.2, 15.6), IR), B((9, 2, 13.4), (13, 4, 15.6), IR)]],
          shape=(0.5, 1, 12.8, 15.5, 14, 16), collide=False)

    # ---- the rest of the smithy: the great bellows on its trestle, the coal bin with its shovel, the grindstone, bar stock in its rack
    block("bellows", "Smith's Great Bellows", [legs(2, 14, 4, 12, 6) + [B((1.5, 6, 3), (14.5, 7, 13), OH), B((2.2, 7, 3.6), (13.8, 9.6, 12.4), "leather"),
                                               B((1.5, 9.6, 3), (14.5, 10.6, 13), OH, rot=("x", -22.5, (8, 9.6, 13))), B((6.8, 6.6, 0), (9.2, 8.6, 3), IR),
                                               B((7.2, 10, 12.6), (8.8, 11, 16), OH), B((7.6, 9, 13), (8.4, 10.6, 13.8), IR)]],
          shape=(1.5, 0, 0, 14.5, 12, 16))
    coal = [B((1, 0, 2), (15, 1, 14), OH), B((1, 1, 2), (15, 7, 3.2), OH), B((1, 1, 12.8), (15, 9, 14), OH), B((1, 1, 3.2), (2.2, 8, 12.8), OH),
            B((13.8, 1, 3.2), (15, 8, 12.8), OH), B((2.2, 5, 3.2), (13.8, 7, 12.8), "soot"), rnd(7, 8.6, 4.6, "soot", 8, 8.4), rnd(8.6, 9.6, 2.6, "soot", 7, 9),
            B((1, 7, 2), (15, 7.6, 3.2), IR), B((10.6, 6, 5), (11.6, 16, 6), OH, rot=("z", 22.5, (11.1, 6, 5.5))), B((9.4, 6, 4), (12.6, 9, 6.6), IR, rot=("z", 22.5, (11.1, 6, 5.5)))]
    block("coal_bin", "Coal Bin", [coal], shape=(1, 0, 2, 15, 9.6, 14))
    grind = legs(2, 14, 5, 11, 6) + [B((1, 6, 5), (15, 7.4, 11), OH), disc(8, 11, 7, 9, 5.4, STO), disc(8, 11, 6.8, 9.2, 1.2, IR),
                                     B((7.4, 10.4, 3.4), (8.6, 11.6, 12.4), IR), B((7.6, 6, 3), (8.4, 11, 3.8), IR), B((7, 5.4, 1), (9, 6.4, 3.8), OH),
                                     B((3, 7.4, 3), (13, 9, 5), ST), B((3.4, 8.8, 3.4), (12.6, 8.9, 4.6), "street_water", faces=("up",))]
    block("grindstone", "Grindstone", [grind], shape=(1, 0, 1, 15, 16.4, 12.4))
    bars = [B((0.5, 0, 12.6), (15.5, 1.6, 16), OH), B((0.5, 12, 14.6), (15.5, 13, 16), OH), B((0.5, 1.6, 14.8), (1.5, 12, 16), OV), B((14.5, 1.6, 14.8), (15.5, 12, 16), OV)]
    bars += [B((2 + i * 1.8, 1.4, 12.8), (2.8 + i * 1.8, 15.6, 13.6), "black_steel" if i % 3 else IR, rot=("x", 22.5, (2.4 + i * 1.8, 1.4, 13.2))) for i in range(7)]
    block("bar_rack", "Rack of Bar Iron", [bars], shape=(0.5, 0, 11, 15.5, 15.6, 16), collide=False)

    # ---- the cooper: a barrel being raised (staves in a hoop, splayed) and one hooped but headless; the hoop rack, the horse, the fire
    def staves(cx, cz, r0, r1, h, n=12):
        els = []
        for i in range(n):
            a = math.radians(i * 360 / n)
            x, z = cx + math.sin(a) * (r0 + r1) / 2, cz + math.cos(a) * (r0 + r1) / 2
            els.append(B((x - 0.9, 0, z - 0.9), (x + 0.9, h, z + 0.9), ST))
        return els
    raised = staves(8, 8, 4.6, 5.4, 14) + [rnd(10.6, 11.6, 6.0, IR), rnd(3, 4, 5.6, IR), rnd(0, 0.4, 4.6, "craft_shavings")]
    hooped = barrel(8, 8, 0, 13, 5.8, None, (0.12, 0.3, 0.7, 0.88)) + [sq(12.99, 13, 4.6, "soot", faces=("up",)), rnd(9, 9.4, 4.2, "craft_shavings")]
    block("barrel_new", "Cooper's Barrel in the Making", [raised, hooped], shape=(2, 0, 2, 14, 14, 14))
    hoops = [B((0.5, 12, 14), (15.5, 13.4, 16), OH), [B((x, 13.4, 14.4), (x + 0.8, 14.4, 15.6), IR) for x in (3, 7.6, 12.2)]]
    for cx, r, y in ((3.4, 3.2, 12), (8, 3.6, 12), (12.6, 3.0, 12)):
        hoops += [B((cx - r, y - 2 * r, 14.2), (cx + r, y - 2 * r + 0.5, 15.8), IR), B((cx - r, y - 0.5, 14.2), (cx + r, y, 15.8), IR),
                  B((cx - r, y - 2 * r, 14.2), (cx - r + 0.5, y, 15.8), IR), B((cx + r - 0.5, y - 2 * r, 14.2), (cx + r, y, 15.8), IR)]
    block("hoop_rack", "Cooper's Hoop Rack", [hoops], shape=(0.5, 4, 14, 15.5, 14.4, 16), collide=False)
    horse = [B((1, 5, 6.6), (15, 6.6, 9.4), OH), legs(1.5, 14.5, 4.5, 11.5, 5), B((7, 6.6, 6), (15, 9, 10), OH, rot=("z", -22.5, (7, 6.6, 8))),
             B((3, 6.6, 7), (4, 14, 9), OV), B((1.8, 13, 6.4), (5.2, 14.4, 9.6), OH), B((10, 9.4, 7.2), (15.6, 10.2, 8.8), ST), B((2, 3, 6), (5, 4, 10), OH),
             B((9, 10.4, 5), (11, 11, 11), IR), B((8.4, 10.4, 4.4), (9.2, 11.2, 5.4), OV), B((8.4, 10.4, 10.6), (9.2, 11.2, 11.6), OV)]
    block("shaving_horse", "Shaving Horse", [horse], shape=(1, 0, 4.5, 15, 14.4, 11.5))
    fire = [rnd(0, 2, 5, STO), rnd(2, 3, 4.2, "craft_coal", shade=False), F.cross((8, 3, 8), 6, 6, "flame"), F.cross((8, 3, 8), 4, 8, "flame")]
    fire += [B((8 + 4.6 * math.sin(math.radians(a)) - 0.8, 0, 8 + 4.6 * math.cos(math.radians(a)) - 0.8), (8 + 4.6 * math.sin(math.radians(a)) + 0.8, 15, 8 + 4.6 * math.cos(math.radians(a)) + 0.8), ST)
             for a in range(0, 360, 60)]
    block("stave_fire", "Cooper's Stave Fire", [fire + [rnd(13, 14, 5.4, IR)]], shape=(2, 0, 2, 14, 15, 14), light=12)

    # ---- the joiner: the bench with its vice and tools, the pole lathe, the sawhorse, planks leaning
    def bench(left, right):
        x0, x1 = ends(left, right)
        els = [B((x0, 12, 3), (x1, 14, 15), OH), B((x0, 3, 4), (x1, 4, 14), OH), B((x0, 12, 2.4), (x1, 14, 3), OV)]
        if left:
            els += legs(1, 3, 4, 14, 12) + [B((-0.6, 9, 1.2), (3, 14, 2.4), OH), B((0.4, 10.6, 0.2), (1, 11.2, 2.4), IR), B((-0.4, 10.4, -0.6), (2, 11.4, 0.2), OV)]
        if right:
            els += legs(13, 15, 4, 14, 12) + [B((12, 14, 5), (14, 14.6, 8), IR)]
        if left or not right:
            els += [B((4, 14, 6), (10, 15.6, 8.4), "walnut"), B((6.4, 15.6, 6.8), (7.6, 17, 7.8), "walnut"), B((4.2, 14, 6.2), (9.8, 14.4, 8.2), IR)]
        if right or not left:
            els += [B((3, 14, 10), (12, 14.4, 12), "steel"), B((10.6, 14, 9.6), (13, 15.2, 12.4), OH), B((2, 14, 4), (7, 14.2, 5.6), "craft_shavings")]
        els += [B((x0 + 1, 4, 5), (x1 - 1, 5.6, 13), "craft_shavings")] if not (left and right) else []
        return els
    block("workbench", "Joiner's Bench", [bench(True, True), bench(True, False), bench(False, False), bench(False, True)], shape=(0, 0, 2.4, 16, 14, 15))
    lathe = [B((1, 9, 6.6), (15, 11, 9.4), OH), legs(1, 15, 5, 11, 9), B((2, 11, 6.8), (4, 15, 9.2), OH), B((12, 11, 6.8), (14, 15, 9.2), OH),
             B((4, 12.4, 7.4), (12, 13.6, 8.6), "pine"), rnd(12.4, 13.6, 1.4, "pine", 8, 8), B((7.9, 13.6, 7.9), (8.1, 32, 8.1), ROPE),
             B((2, 30, 7.6), (15, 31, 8.4), "pine", rot=("z", -22.5, (2, 30, 8))), B((5, 0.5, 2), (11, 1.4, 6), OH), B((7.6, 1.4, 5), (8.4, 9, 6), ROPE),
             B((2, 0, 3), (14, 0.3, 13), "craft_shavings")]
    block("lathe", "Pole Lathe", [lathe], shape=(1, 0, 2, 15, 15, 13))
    planks = [B((1 + i * 2.6, y0, 9 + i * 0.6), (3.4 + i * 2.6, y1, 10.4 + i * 0.6), "street_pine_v", rot=("x", 22.5, (1, 0, 9 + i * 0.6))) for i in range(5) for y0, y1 in ((0, 16), (16, 30))]  # cut at 16 so split gives each cell its half
    block("plank_stack", "Planks Leaning", split([B((0, 0, 4), (16, 1, 9), OH)] + planks, 1), shape=(0, 0, 4, 16, 16, 16), collide=False)
    saw = [legs(2, 14, 6, 10, 9, OV, 1.2), B((1, 9, 6.6), (15, 11, 9.4), OH), B((-2, 11, 4), (18, 12, 12), "street_pine_h"), B((3, 12, 10), (12, 12.4, 10.6), "steel"),
           B((11.4, 12, 9.6), (13.4, 15, 11), OH)]
    block("sawhorse", "Sawhorse with a Plank", [saw], shape=(1, 0, 4, 15, 12.4, 12))

    # ---- the weaver: the loom (two cells along x), the spinning wheel, bolts on their shelf, baskets of wool
    def loom(west):
        els = [B((0, 0, 2), (16, 2, 3.4), OH), B((0, 0, 13), (16, 2, 14.4), OH), B((0, 21, 7.4), (16, 22.4, 8.6), OH),
               B((0, 11, 1), (16, 12, 3), OH), B((0, 9, 12), (16, 10.4, 14), OH), B((0, 10.6, 3), (16, 10.8, 12), "craft_wool_cream"),
               B((0, 11, 5), (16, 19, 5.2), "craft_wool_cream"), B((0, 15, 5.6), (16, 16.4, 6.6), OH), B((0, 10.8, 3.4), (16, 11.2, 7), "craft_bolt_madder")]
        post = 1 if west else 13.6
        els += [B((post, 0, 2), (post + 1.4, 24, 3.4), OV), B((post, 0, 13), (post + 1.4, 22, 14.4), OV), B((post, 22, 2), (post + 1.4, 23.4, 14.4), OH)]
        if west:
            els += [B((2, 5, 13.6), (14, 6, 16), OH), B((4, 10.8, 8), (10, 11.4, 9), OV)]
        else:
            els += [B((-2, 4, 14), (10, 5, 16), OH), disc(14.2, 12, 1, 2, 1.8, IR)[0]]
        return els
    block("loom", "Loom", [loom(True), loom(False)], shape=(0, 0, 1, 16, 16, 15))
    wheelp = [B((2, 4, 6.6), (14, 5.6, 9.4), OH), B((2.6, 0, 6.8), (3.8, 4, 8), OV), B((12.2, 0, 6.8), (13.4, 4, 8), OV), B((7.4, 0, 8.6), (8.6, 4, 9.8), OV),
              B((4, 5.6, 7.4), (5, 9, 8.6), OV), B((4, 5.6, 7.4), (5, 9, 8.6), OV), B((10.4, 5.6, 7.6), (11.4, 14, 8.4), OV),
              wheel(5.6, 12.4, 7.6, 8.4, 5.4, "oak", 0.9), B((10.6, 13, 6.4), (12.6, 15, 9.6), "craft_wool_cream"), B((12.6, 13.6, 7.6), (14, 14.2, 8.4), OV),
              B((5.4, 1, 3), (9, 1.6, 6.6), OH)]
    block("spinning_wheel", "Spinning Wheel", [wheelp], shape=(2, 0, 3, 14, 18, 10))
    def bolts(y, mats):
        out = []
        for i, m in enumerate(mats):
            out += [B((1.5, y + i * 0.0, 4 + i * 0), (14.5, y + 3.2, 7.4), f"craft_bolt_{m[0]}"), B((1.5, y, 8.2), (14.5, y + 3.2, 11.6), f"craft_bolt_{m[1]}")]
        return out
    shelf = [B((0.5, 0, 12), (2, 30, 13.5), OV), B((14, 0, 12), (15.5, 30, 13.5), OV), B((0.5, 0, 2.5), (2, 30, 4), OV), B((14, 0, 2.5), (15.5, 30, 4), OV)]
    for y, m in ((3, (("madder", "cream"),)), (11, (("ochre", "leaf"),)), (19, (("russet", "madder"),)), (27, (("cream", "ochre"),))):
        shelf += [B((0.5, y - 1, 2.5), (15.5, y, 13.5), OH)] + bolts(y, m)
    block("cloth_bolts", "Shelf of Cloth Bolts", split(shelf, 1), shape=(0.5, 0, 2.5, 15.5, 16, 13.5))
    def basket(cx, cz, y, mat):
        return [rnd(y, y + 4.4, 3, "straw", cx, cz), rnd(y + 4.4, y + 6.2, 2.4, mat, cx, cz), rnd(y + 6, y + 6.6, 1.6, mat, cx, cz)]
    block("wool_baskets", "Baskets of Wool", [basket(4.6, 5, 0, "craft_wool_cream") + basket(11, 6, 0, "craft_wool_madder") + basket(7.6, 11.4, 0, "craft_wool_ochre")],
          shape=(1, 0, 1.6, 15, 6.6, 15))

    # ---- the dyer: vats of four dyes, the copper over its fire, skeins hung on a rack
    def vat(c):
        return barrel(8, 8, 0, 10, 6.4, f"craft_dye_{c}", (0.18, 0.8)) + [B((4, 10, 7.6), (14, 10.6, 8.4), OH, rot=("z", -22.5, (4, 10.3, 8)))]
    block("dye_vat", "Dye Vat (Madder, Weld, Green, Walnut)", [vat(c) for c in ("red", "yellow", "green", "brown")], shape=(1.6, 0, 1.6, 14.4, 10.6, 14.4))
    copper = [rnd(0, 6, 6.2, BRICK), B((4, 1, 1.4), (12, 5, 2), "soot"), B((5, 1.6, 1.2), (11, 4.4, 1.6), GLOW, shade=False), rnd(6, 12, 5.6, "market_bronze"),
              rnd(11.4, 11.5, 4.8, "craft_dye_red", faces=("up",)), rnd(12, 12.8, 5.9, "market_bronze"), B((3, 11, 7.6), (15, 11.6, 8.4), OH, rot=("z", 22.5, (9, 11.3, 8)))]
    block("dye_copper", "Dyer's Copper", [copper], shape=(1.8, 0, 1.8, 14.2, 12.8, 14.2), light=10)
    skeins = [B((0, 28, 7.4), (16, 29.4, 8.6), OH), B((0.4, 0, 7.2), (1.8, 29.4, 8.8), OV), B((14.2, 0, 7.2), (15.6, 29.4, 8.8), OV),
              B((0, 0, 5), (2.2, 1, 11), OH), B((13.8, 0, 5), (16, 1, 11), OH)]
    for i, (x, m, ln) in enumerate(((3.6, "madder", 12), (6.4, "ochre", 14), (9.2, "leaf", 11), (12, "russet", 13))):
        skeins += [B((x - 1, 28 - ln, 7), (x + 1, 28, 9), f"craft_wool_{m}"), B((x - 1.2, 28 - ln - 1, 6.8), (x + 1.2, 28 - ln, 9.2), f"craft_wool_{m}")]
    block("skein_rack", "Skeins Drying", split(skeins, 1), shape=(0, 0, 5, 16, 16, 11), collide=False)

    # ---- the chandler: the dipping frame with rows of candles, the wax pot over coals, a shelf of finished candles burning
    dip = [B((0.5, 0, 7.2), (2, 26, 8.8), OV), B((14, 0, 7.2), (15.5, 26, 8.8), OV), B((0, 24, 7.4), (16, 25.4, 8.6), OH), B((0, 0, 4), (2.5, 1, 12), OH), B((13.5, 0, 4), (16, 1, 12), OH)]
    for rz in (5.6, 10.4):
        dip.append(B((1, 22, rz - 0.3), (15, 22.6, rz + 0.3), OH))
        for i in range(6):
            x = 2.6 + i * 2.2
            dip += [B((x - 0.05, 20, rz - 0.05), (x + 0.05, 22, rz + 0.05), ROPE), sq(13 - (i % 3), 20, 0.5, "craft_wax", x, rz)]
    block("candle_rack", "Candle Dipping Frame", split(dip, 1), shape=(0, 0, 4, 16, 16, 12), collide=False)
    waxpot = [rnd(0, 5, 5.6, STO), B((4, 1, 2.2), (12, 4, 2.6), GLOW, shade=False), rnd(5, 11, 4.8, IR), rnd(10.6, 10.7, 4.0, "craft_wax", faces=("up",)), rnd(11, 11.6, 5.0, IR),
              B((7.8, 11, 7.8), (8.2, 16, 8.2), "pine"), B((2, 15.4, 7.6), (14, 16, 8.4), "pine")]
    block("wax_pot", "Wax Pot", [waxpot], shape=(2.4, 0, 2.4, 13.6, 16, 13.6), light=9)
    cshelf = [B((0.5, 0, 12), (2, 30, 13.5), OV), B((14, 0, 12), (15.5, 30, 13.5), OV), B((0.5, 0, 2.5), (2, 30, 4), OV), B((14, 0, 2.5), (15.5, 30, 4), OV)]
    for y, lit in ((3, False), (10, False), (17, True), (24, False)):
        cshelf.append(B((0.5, y - 1, 2.5), (15.5, y, 13.5), OH))
        for i, (cx, cz) in enumerate(((3.6, 6), (6, 9), (8.4, 6), (10.8, 9), (13, 6.4))):
            cshelf += candle(cx, cz, y, 3 + (i * 7 + y) % 4, lit and i % 2 == 0)
    block("candle_shelf", "Shelf of Candles", split(cshelf, 1), shape=(0.5, 0, 2.5, 15.5, 16, 13.5), light=12)

    # ---- the glassblower: the beehive furnace (two cells) with glowing glory holes, the marver bench and pipes, the bottle shelf
    furnace = [rnd(0, 14, 7.6, BRICK), rnd(14, 22, 6.8, BRICK), rnd(22, 27, 5, BRICK), rnd(27, 32, 2.6, BRICK), B((5, 6, 0.2), (11, 11, 1.4), "soot"),
               B((5.6, 6.4, 0), (10.4, 10.4, 0.3), GLOW, shade=False), B((6.6, 16, 1), (9.4, 19, 2.2), "soot"), B((7, 16.4, 0.8), (9, 18.6, 1.1), GLOW, shade=False),
               B((3, 0, 0), (13, 2, 2), STO), B((4, 11.6, -0.4), (12, 12.4, 1.2), STO)]
    block("glass_furnace", "Glass Furnace", split(furnace, 1), shape=(0.4, 0, 0.4, 15.6, 16, 15.6), light=13)
    marver = [B((1, 10, 3), (15, 12, 13), OH), legs(1.5, 14.5, 3.5, 12.5, 10), B((9, 12, 4), (15, 12.6, 12), "steel"), B((1, 13.4, 6), (14, 14, 6.6), IR),
              B((13.4, 12.6, 5.6), (15.2, 14.6, 7), "craft_glass_amber"), B((2, 12, 9), (6, 13, 12), "parchment"), B((1, 12, 1.4), (15, 12.6, 2.4), IR),
              B((2, 3, 4), (14, 4, 12), OH), bottle(5, 8, 4, "craft_glass_green"), bottle(9, 9, 4, "craft_glass_clear", 3.6)]
    block("marver", "Glassblower's Marver", [marver], shape=(1, 0, 1.4, 15, 14.6, 13))
    gshelf = list(shelf[:4])
    for y in (3, 10, 17, 24):
        gshelf.append(B((0.5, y - 1, 2.5), (15.5, y, 13.5), OH))
        for i, cx in enumerate((3.4, 6.2, 9, 11.8)):
            gshelf += bottle(cx, 6 + (i % 2) * 2.4, y, ("craft_glass_green", "craft_glass_amber", "craft_glass_clear", "craft_glass_amber")[(i + y) % 4], 3.6 + (i * 3 + y) % 3)
    block("glass_shelf", "Shelf of Glass", split(gshelf, 1), shape=(0.5, 0, 2.5, 15.5, 16, 13.5))

    cullet = [B((1, 0, 2), (15, 1, 14), OH), B((1, 1, 2), (15, 8, 3.2), OH), B((1, 1, 12.8), (15, 8, 14), OH), B((1, 1, 3.2), (2.2, 8, 12.8), OH),
              B((13.8, 1, 3.2), (15, 8, 12.8), OH), B((2.2, 6, 3.2), (13.8, 7, 12.8), "craft_glass_clear")]
    cullet += [B((x, 7, z), (x + 1.8, 7.8, z + 1.2), m, rot=("y", a, (x + 0.9, 7, z + 0.6))) for x, z, m, a in
               ((3, 4.6, "craft_glass_clear", 22.5), (6.4, 9.6, "craft_glass_amber", -22.5), (9.6, 5.4, "craft_glass_clear", 45), (11, 9.8, "craft_glass_green", 0), (5, 7, "craft_glass_green", 45))]
    block("cullet", "Crate of Cullet", [cullet], shape=(1, 0, 2, 15, 8, 14))

    # ---- the potter: the kick wheel with a pot on it, the kiln (two cells), the pot shelf, pots standing about
    pwheel = [rnd(0, 1.4, 6, OH), B((7.4, 1.4, 7.4), (8.6, 9, 8.6), IR), rnd(9, 10, 4.6, OH), rnd(10, 12, 2.4, CLAY), rnd(12, 13.6, 1.6, CLAY),
              B((0, 0, 11), (16, 6, 15), OH), B((1, 6, 11), (15, 7, 15), OH), B((10, 0, 2), (15, 4, 6), "craft_clay")]
    block("potter_wheel", "Potter's Wheel", [pwheel], shape=(0, 0, 1.6, 16, 13.6, 15))
    kiln = [rnd(0, 12, 7.6, BRICK), rnd(12, 20, 6.6, BRICK), rnd(20, 26, 4.6, BRICK), rnd(26, 32, 2.4, BRICK), B((4.6, 0, 0), (11.4, 7, 1.4), "soot"),
            B((5.4, 0.6, -0.1), (10.6, 6.2, 0.2), GLOW, shade=False), B((4, 7, -0.4), (12, 8, 1.4), STO), sq(28, 32, 1.2, "soot", faces=("up",))]
    block("kiln", "Potter's Kiln", split(kiln, 1), shape=(0.4, 0, 0.4, 15.6, 16, 15.6), light=12)
    pshelf = list(shelf[:4])
    for y in (3, 11, 19, 27):
        pshelf.append(B((0.5, y - 1, 2.5), (15.5, y, 13.5), OH))
        pshelf += jug(4, 7, y, TERRA if y != 11 else CLAY, 4.6, 2.0) + jug(9, 8, y, TERRA, 3.6, 1.6) + [rnd(y, y + 1.6, 2.0, TERRA, 12.6, 7)]
    block("pot_shelf", "Shelf of Pots", split(pshelf, 1), shape=(0.5, 0, 2.5, 15.5, 16, 13.5))
    block("pots", "Pots", [jug(5, 5, 0, TERRA, 9, 3.4) + jug(11, 8, 0, TERRA, 6, 2.6) + jug(6, 11.4, 0, CLAY, 5, 2.2),
                           jug(8, 8, 0, TERRA, 12, 4.4) + [rnd(0, 2, 2.4, TERRA, 13, 3)],
                           [rnd(0, 3, 5, TERRA), rnd(3, 3.1, 4.2, "soot", faces=("up",))] + jug(3.4, 3.4, 0, TERRA, 5, 2) + jug(12.6, 12.4, 0, TERRA, 6, 2.4),
                           jug(4.6, 6, 0, CLAY, 7, 2.8) + jug(11, 5, 0, CLAY, 5, 2) + jug(9, 11.6, 0, TERRA, 8, 3)],
          shape=(1, 0, 1, 15, 12, 15))

    # ---- the cobbler: the low bench with a last, tools and leather; boots on a wall rack
    cbench = [B((0, 5, 3), (16, 7, 13), OH), legs(0.6, 15.4, 3.6, 12.4, 5), B((9, 7, 4), (15, 9, 12), "walnut"), B((10, 9, 6), (14, 9.4, 10), "craft_leather"),
              B((2, 7, 7), (3.4, 12, 8.4), OV), boot(2.7, 7.7, 12, "walnut"), B((5, 7, 4.4), (6.6, 7.8, 6), IR), B((5, 7, 9), (8, 7.4, 12), "craft_leather"),
              B((6.4, 7, 6.6), (7, 9, 7.2), OH), B((1, 0, 4), (6, 3, 8), "craft_leather")]
    block("cobbler_bench", "Cobbler's Bench", [cbench], shape=(0, 0, 3, 16, 12, 13))
    brack = [B((0.5, 4, 14.6), (15.5, 5, 16), OH), B((0.5, 11, 14.6), (15.5, 12, 16), OH), B((0.5, 4, 10.6), (15.5, 4.6, 14.6), OH), B((0.5, 11, 10.6), (15.5, 11.6, 14.6), OH)]
    for y in (4.6, 11.6):
        brack += boot(3.4, 12.4, y) + boot(7, 12.4, y, "walnut") + boot(11.4, 12.4, y)
    block("boot_rack", "Rack of Boots", [brack], shape=(0.5, 4, 10.6, 15.5, 16, 16), collide=False)

    # ---- the locksmith: the bench with its vice and locks, the key board on the wall
    def lbench(left, right):
        x0, x1 = ends(left, right)
        els = [B((x0, 12, 2), (x1, 14, 15), "walnut"), B((x0, 2, 13), (x1, 12, 15), "walnut"), B((x0, 12, 1.4), (x1, 14, 2), OH)]
        if left:
            els += [B((0.5, 0, 2), (2, 12, 15), "walnut"), B((2, 14, 3), (5, 17, 6), IR), B((2.6, 17, 3.6), (4.4, 17.6, 5.4), IR), B((1, 15, 2.4), (6, 15.6, 3), IR)]
        if right:
            els += [B((14, 0, 2), (15.5, 12, 15), "walnut")]
        els += [B((x0 + 5, 14, 4), (x0 + 8, 16, 7), IR), B((x0 + 5.8, 16, 4.6), (x0 + 7.2, 17.2, 5.2), IR), B((x0 + 9, 14, 9), (x0 + 13, 14.4, 11), "gold"),
                B((x0 + 9, 14, 5), (x0 + 10, 14.6, 8), IR)]
        return els
    block("lock_bench", "Locksmith's Bench", [lbench(True, True), lbench(True, False), lbench(False, False), lbench(False, True)], shape=(0, 0, 1.4, 16, 14, 15))
    block("key_board", "Board of Keys", [[B((1, 3, 15), (15, 14, 16), "craft_keys", faces=("north",), uv={"north": (0, 0, 16, 16)}), B((1, 3, 15), (15, 14, 16), "walnut", faces=SIDES[1:] + UD),
                                          B((0.6, 14, 14.2), (15.4, 15, 16), OH), B((2, 3, 13.6), (7, 7, 15), IR), B((3.6, 7, 14), (5.4, 8.4, 14.6), IR), B((9, 3, 13.8), (13, 6, 15), "gold")]],
          shape=(0.6, 3, 13.6, 15.4, 15, 16), collide=False)

    # ---- the tanner: a hide laced in its frame, the fleshing beam
    def hide(lean):
        tilt = ("x", lean, (8, 0, 9))
        return [B((0.4, 0, 8.2), (1.8, 30, 9.8), OV, rot=tilt), B((14.2, 0, 8.2), (15.6, 30, 9.8), OV, rot=tilt), B((0, 28, 8.2), (16, 29.4, 9.8), OH, rot=tilt),
                B((0, 3, 8.2), (16, 4.4, 9.8), OH, rot=tilt), B((2, 5, 8.6), (14, 27, 8.8), "craft_hide", uv={"north": (0, 0, 16, 16), "south": (0, 0, 16, 16)}, rot=tilt),
                [B((1.8, y, 8.6), (2.4, y + 0.3, 8.9), ROPE, rot=tilt) for y in range(7, 27, 4)], [B((13.6, y, 8.6), (14.2, y + 0.3, 8.9), ROPE, rot=tilt) for y in range(7, 27, 4)],
                B((0, 0, 3), (2.4, 1, 14), OH), B((13.6, 0, 3), (16, 1, 14), OH)]
    block("hide_frame", "Hide Frame", split(hide(-22.5), 1), shape=(0, 0, 3, 16, 16, 14))
    beam = [B((1, 0, 7), (3, 8, 9), OV), B((0, 7, 6.4), (16, 10, 9.6), "street_logs", rot=("z", 22.5, (1, 8, 8))), B((3, 9.8, 5.4), (13, 10.4, 10.6), "craft_hide", rot=("z", 22.5, (1, 8, 8))),
            legs(12, 15, 4, 12, 4), B((10, 0, 12), (14, 3, 15), "craft_hide"), B((6, 12, 5.6), (11, 12.6, 6.6), "steel", rot=("z", 22.5, (1, 8, 8)))]
    block("fleshing_beam", "Fleshing Beam", [beam], shape=(0, 0, 4, 16, 14, 12))

    # ---- lines across the lanes, between the jetties: a rope with cloth (or washing) hung to dry; and the posts they hang from
    def line(cloths):
        els = [B((0, 14.6, 7.8), (16, 15.0, 8.2), ROPE)]
        for x0, x1, m, drop in cloths:
            els += [B((x0, 15.0 - drop, 7.9), (x1, 15.0, 8.1), m, uv={"north": (0, 0, 16, 16), "south": (0, 0, 16, 16)}),
                    B((x0 + 0.4, 14.4, 7.6), (x0 + 1.0, 15.4, 8.4), "oak"), B((x1 - 1.0, 14.4, 7.6), (x1 - 0.4, 15.4, 8.4), "oak")]
        return els
    block("cloth_line", "Cloth Drying Line", [line([]), line([(0.5, 15.5, "craft_cloth_madder", 13)]), line([(0.5, 15.5, "craft_cloth_ochre", 12)]),
                                               line([(0.5, 15.5, "craft_cloth_leaf", 13)])], shape=(0, 0, 7, 16, 16, 9), collide=False)
    shirt = [(1, 7, "linen", 7), (8.5, 15, "craft_cloth_cream", 6)]
    block("washing_line", "Washing Line", [line(shirt), line([(1, 15, "linen", 10)]), line([(0.5, 6, "craft_cloth_russet", 6), (7, 11, "linen", 8), (11.6, 15.5, "craft_cloth_cream", 5)]),
                                            line([(2, 6, "craft_cloth_ochre", 4), (9, 14, "linen", 5)])], shape=(0, 0, 7, 16, 16, 9), collide=False)
    lpost = [[B((6.6, 0, 6.6), (9.4, 2, 9.4), STO), sq(2, 16, 1.2, OV)], [sq(0, 16, 1.2, OV)],
             [sq(0, 14, 1.2, OV), sq(14, 15.2, 1.6, OH), B((0, 14.2, 7.7), (16, 15.0, 8.3), ROPE)]]
    block("line_post", "Line Post", lpost, shape=(6.6, 0, 6.6, 9.4, 16, 9.4))
