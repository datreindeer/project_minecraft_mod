"""The East Craft Market's own pieces (docs/capital-plan.md, "East Craft Market: bygget"): the market roof's dressed oak
post with its knee braces, the stall counters of six trades (leather, rope and nets, woodenware, baskets, metal goods,
furs) and the goods kept behind them, harbour bales and crates, racks of nets, furs and turned ware, the rope walk (the
spinning jack, its trestles, the strands and the sledge at the far end) and the workshops' hanging signs. Dark oak,
iron, hemp, wicker, leather and fur; no city blue.

Everything faces north (front to z = 0); a run east-west has part 0 single, 1 west end, 2 middle, 3 east end."""
import math

from castle_furniture_arcane import _tex
from castle_furniture_hall import flat
from castle_furniture_keep import split

NS, WE, UD = ("north", "south"), ("west", "east"), ("up", "down")
SIDES = NS + WE
INK, OCHRE, CREAM, MADDER = (52, 40, 30), (204, 156, 64), (228, 214, 180), (160, 60, 44)


# ---------------------------------------------------------------- textures

def _wicker(x, y, r):
    """Willow wicker: rows of withies passing over and under the stakes."""
    over = (x // 2 + y // 2) % 2
    base = (178, 140, 86) if over else (146, 110, 64)
    return tuple(v - 22 for v in base) if (x % 2 == 0 and not over) or y % 2 == 1 and x % 4 == 0 else base


def _hemp(x, y, r):
    """Coiled hemp: a twist running across."""
    return (196, 170, 116) if (x + y * 2) % 4 < 2 else (160, 132, 84)


def _net(x, y, r):
    """A net's knotted mesh: dark twine on nothing."""
    if (x + y) % 5 == 0 or (x - y) % 5 == 0:
        return (92, 84, 60) if (x * 3 + y) % 7 else (70, 62, 44)
    return None


def _fur(c):
    def fn(x, y, r):
        g = math.sin(x * 1.7 + y * 0.5) + math.sin(y * 2.3 - x * 0.9)
        return tuple(max(0, min(255, v + (22 if g > 1.0 else -20 if g < -0.9 else 0))) for v in c)
    return fn


def _turned(x, y, r):
    """Pale turned sycamore: fine rings."""
    return (214, 184, 136) if (x * x + y * y) % 7 else (184, 152, 104)


def _stencil(x, y, r):
    """A ship's crate board with a merchant's mark burnt in."""
    if (x - 8) ** 2 + (y - 8) ** 2 < 20 and ((x - 8) ** 2 + (y - 8) ** 2 > 9 or abs(x - 8) < 1):
        return (60, 40, 26)
    return (170, 132, 88) if y % 5 else (128, 96, 62)


def _sign(mark):
    def fn(x, y, r):
        if x in (0, 15) or y in (0, 15):
            return INK
        if x in (1, 14) or y in (1, 14):
            return OCHRE
        return mark(x - 7.5, 7.5 - y) or CREAM
    return fn


def _m_rope(u, v):          # a coil of rope with its tail
    d = math.hypot(u, v)
    if 2 < d < 5.6 and int(d * 2) % 2 == 0:
        return (150, 112, 60)
    if 2 < d < 5.6:
        return (196, 160, 98)
    return (150, 112, 60) if 4.5 < u < 6.5 and -6 < v < -2 else None


def _m_fur(u, v):           # a pelt stretched out: a body, four legs, a tail
    if (u / 3.6) ** 2 + (v / 5) ** 2 < 1:
        return (120, 82, 50)
    if abs(abs(u) - 3.4) < 1 and 2.5 < abs(v) < 6:
        return (98, 66, 40)
    return (98, 66, 40) if abs(u) < 0.8 and -7 < v < -4 else None


def _m_scales(u, v):
    if abs(u) < 0.6 and -5 < v < 4 or abs(v - 3.5) < 0.6 and abs(u) < 5.5:
        return (60, 46, 34)
    for c in (-4, 4):
        if abs(u - c) < 2.4 and -2 < v < -0.8:
            return OCHRE
        if abs(abs(u - c) - (3.5 - v) * 0.45) < 0.5 and -0.8 < v < 3.5:
            return (60, 46, 34)
    return MADDER if abs(u) < 2.2 and -6.5 < v < -5 else None


def _m_bowl(u, v):          # a turned bowl and a spoon
    if -5 < u < 3 and -3 < v < 1 and (u + 1) ** 2 / 16 + (v - 1) ** 2 / 16 < 1:
        return (170, 120, 70) if v < 0.2 else (120, 80, 44)
    return (170, 120, 70) if abs(u - v - 2) < 0.8 and 1 < v < 6 or (u - 5.6) ** 2 + (v - 5.4) ** 2 < 2 else None


def _oak(x, y, r):
    """Dressed oak, adzed and weathered: straight grain running up, a darker fleck here and there."""
    g = math.sin(x * 2.1 + math.sin(y * 0.35) * 1.4) + math.sin(x * 0.7 + 1.3)
    c = (128, 94, 62) if g > 0.9 else (100, 72, 46) if g < -1.0 else (114, 83, 54)
    return tuple(v - 16 for v in c) if (x * 5 + y * 3) % 23 == 0 else c


def _textures():
    t = {"eastmarket_oak": _tex(_oak, 1500, 3), "eastmarket_wicker": _tex(_wicker, 1501, 4), "eastmarket_hemp": _tex(_hemp, 1502, 4), "eastmarket_net": _tex(_net, 1503, 3),
         "eastmarket_fur_brown": _tex(_fur((120, 82, 52)), 1504, 6), "eastmarket_fur_grey": _tex(_fur((150, 146, 140)), 1505, 6),
         "eastmarket_fur_fox": _tex(_fur((186, 98, 46)), 1506, 6), "eastmarket_fur_white": _tex(_fur((226, 222, 212)), 1507, 5),
         "eastmarket_turned": _tex(_turned, 1508, 4), "eastmarket_stencil": _tex(_stencil, 1509, 4),
         "eastmarket_cork": _tex(lambda x, y, r: (176, 130, 80) if (x + y) % 3 else (140, 98, 56), 1510, 6),
         "eastmarket_stone": _tex(lambda x, y, r: (150, 144, 134) if (x * 3 + y) % 7 else (118, 112, 104), 1511, 5),
         "eastmarket_canvas": _tex(lambda x, y, r: (206, 194, 164) if (x + y * 2) % 6 else (182, 168, 138), 1512, 4),
         "eastmarket_madder": _tex(lambda x, y, r: (164, 64, 46) if y % 4 else (128, 44, 34), 1513, 4),
         "eastmarket_ochre": _tex(lambda x, y, r: (204, 156, 66) if y % 4 else (168, 124, 46), 1514, 4)}
    for i, m in enumerate((_m_rope, _m_fur, _m_scales, _m_bowl)):
        t[f"eastmarket_sign_{i}"] = _tex(_sign(m), 1520 + i, 2)
    return t


# ---------------------------------------------------------------- the pieces

def register(F):
    F.mats.update(_textures())
    OH, OV, IR, ROPE, STAVE = "street_oak_h", "street_oak_v", "street_iron", "street_rope", "street_stave"
    WICKER, HEMP, NET, TURNED, CORK, STONE = ("eastmarket_" + n for n in ("wicker", "hemp", "net", "turned", "cork", "stone"))
    FURS = ("eastmarket_fur_brown", "eastmarket_fur_grey", "eastmarket_fur_fox", "eastmarket_fur_white")
    DO = "eastmarket_oak"
    B = F.box

    def block(bid, name, parts, **kw):
        F.block("castle_eastmarket_" + bid, name, [flat(p) for p in parts], **kw)

    def sq(y0, y1, r, mat, cx=8, cz=8, **kw):
        return B((cx - r, y0, cz - r), (cx + r, y1, cz + r), mat, **kw)

    def rnd(y0, y1, r, mat, cx=8, cz=8):
        a = r * 0.82
        return [sq(y0, y1, a, mat, cx, cz), sq(y0, y1, a, mat, cx, cz, rot=("y", 45, (cx, y0, cz)))]

    def ring(y0, y1, r, w, mat, cx=8, cz=8):
        """A flat ring lying down (a coil of rope, a hoop): eight boards round an octagon."""
        out, a = [], r * 0.414
        for k in range(4):
            rot = ("y", 45, (cx, y0, cz)) if k % 2 else None
            if k < 2:
                out += [B((cx - a, y0, cz - r), (cx + a, y1, cz - r + w), mat, rot=rot), B((cx - a, y0, cz + r - w), (cx + a, y1, cz + r), mat, rot=rot)]
            else:
                out += [B((cx - r, y0, cz - a), (cx - r + w, y1, cz + a), mat, rot=rot), B((cx + r - w, y0, cz - a), (cx + r, y1, cz + a), mat, rot=rot)]
        return out

    def disc(cx, cy, z0, z1, r, mat):
        a = r * 0.82
        return [B((cx - a, cy - a, z0), (cx + a, cy + a, z1), mat), B((cx - a, cy - a, z0), (cx + a, cy + a, z1), mat, rot=("z", 45, (cx, cy, z0)))]

    def coil(cx, cz, y, r=2.6, h=2.4):
        """A coil of hemp rope: rings stacked, its eye dark."""
        return [ring(y, y + h, r, 1.3, HEMP, cx, cz), ring(y + h - 0.1, y + h, r - 1.2, 0.6, HEMP, cx, cz)]

    def bowl(cx, cz, y, r=1.8, h=1.2):
        return [rnd(y, y + h, r, TURNED, cx, cz), rnd(y + h - 0.01, y + h, r - 0.4, "walnut", cx, cz)]

    def basket(cx, cz, y, r=2.4, h=3.0):
        return [rnd(y, y + h, r, WICKER, cx, cz), rnd(y + h, y + h + 0.5, r + 0.25, WICKER, cx, cz)]

    def pelt(x0, z0, x1, z1, y, mat, h=0.8):
        return B((x0, y, z0), (x1, y + h, z1), mat)

    def run4(make, **kw):
        return [make(True, True, **kw), make(True, False, **kw), make(False, False, **kw), make(False, True, **kw)]

    # ---- the market roof's post, five cells: a dressed stone pad, the dressed oak post (part 1 twice), an iron hook for a
    # lamp or a coil, its head with a moulded cap and three curved knee braces out to the plates either side and in to the tie beam
    def brace_x(side):
        cx = 8 + side * 12
        return [B((cx - 10.6, 7.6, 6.9), (cx + 10.6, 10.4, 9.1), DO, rot=("z", 45 * side, (cx, 9, 8)))]

    def brace_z():
        return [B((6.9, 7.6, 20 - 10.6), (9.1, 10.4, 20 + 10.6), DO, rot=("x", 45, (8, 9, 20)))]

    def shaft(y0, y1):   # chamfered: two crossed slabs leave the corners cut back
        return [B((4.2, y0, 3.4), (11.8, y1, 12.6), DO), B((3.4, y0, 4.2), (12.6, y1, 11.8), DO)]
    post = [[sq(0, 2.2, 6.8, STONE), sq(2.2, 3.2, 6.0, STONE), sq(3.2, 4.4, 5.2, DO), shaft(4.4, 16)],
            [shaft(0, 16)],
            [shaft(0, 16), B((7.4, 9, 2.6), (8.6, 10, 3.4), IR), B((7.5, 6.4, 2.0), (8.5, 9.2, 2.8), IR), B((7.5, 6.4, 2.0), (8.5, 7.2, 3.4), IR)],
            [shaft(0, 12.6), sq(12.6, 14, 5.0, DO), sq(14, 16, 5.4, DO)] + brace_x(-1) + brace_x(1) + brace_z()]
    block("post", "Market Roof Post", post, shape=(3.4, 0, 3.4, 12.6, 16, 12.6))

    # ---- the stall counters: a board on trestles, a linen cloth hung down its front, the trade's goods on it
    def table(left, right, goods):
        x0, x1 = (0.5 if left else 0), (15.5 if right else 16)
        els = [B((x0, 11, 2), (x1, 12.2, 14), OH), B((x0, 4.5, 1.8), (x1, 12.3, 2), "linen", faces=SIDES)]
        for at, on in ((1.2, left), (13.6, right)):
            if on:
                els += [B((at, 0, 3.4), (at + 1.2, 11, 4.6), OV, rot=("x", -22.5, (at, 11, 4))), B((at, 0, 11.4), (at + 1.2, 11, 12.6), OV, rot=("x", 22.5, (at, 11, 12))),
                        B((at, 5, 4), (at + 1.2, 6, 12), OH)]
        return els + goods

    Y = 12.2
    leather = ([B((2, Y, 3), (8, Y + 0.8, 10), "leather"), B((2.4, Y + 0.8, 3.4), (7.6, Y + 1.6, 9.6), "leather"), B((2.8, Y + 1.6, 3.8), (7.2, Y + 2.2, 9.2), "leather"),
                B((9.5, Y, 3.5), (14, Y + 3.2, 6.5), "leather"), B((10, Y + 3.2, 4.4), (13.5, Y + 4, 5.6), "leather"), B((9.5, Y, 8.5), (10.4, Y + 0.4, 13.5), "leather"),
                B((11, Y, 8.5), (11.9, Y + 0.4, 13.5), "leather"), B((12.5, Y, 8.5), (13.4, Y + 0.4, 13.5), "leather"), B((11, Y + 0.4, 10.6), (11.9, Y + 0.6, 11.4), "gold")],
               [B((1.5, Y, 4), (6.5, Y + 2.6, 7.5), "leather"), B((2, Y + 2.6, 5.2), (6, Y + 3.2, 6.3), "leather"), B((8, Y, 3), (14.5, Y + 0.8, 12), "leather"),
                B((8.4, Y + 0.8, 3.4), (14, Y + 1.4, 11.6), "leather"), B((2, Y, 9), (6, Y + 1.6, 12.5), "leather"), B((3.6, Y + 1.6, 10.4), (4.4, Y + 1.8, 11.2), "gold")])
    rope = (coil(4.4, 6, Y) + coil(4.4, 6, Y + 2.4, 2.2, 2) + coil(11, 5.4, Y, 2.4, 2) + [B((8.5, Y, 9), (14.5, Y + 2.4, 13), NET, faces=UD + SIDES), B((9, Y + 2.4, 9.6), (14, Y + 2.8, 12.4), CORK)],
            coil(4, 5, Y, 2.4, 2) + coil(11, 6, Y) + [B((2, Y, 9.5), (8, Y + 1.6, 13), NET, faces=UD + SIDES), B((10, Y, 10), (12, Y + 1.4, 12), CORK), B((12.4, Y, 10.4), (14, Y + 1.2, 12), CORK)])
    wood = (bowl(4, 5, Y) + bowl(4, 5, Y + 1.2, 1.6, 1.0) + bowl(4, 5, Y + 2.2, 1.4, 0.9) + bowl(10.5, 5, Y, 2.2, 1.0) + rnd(Y, Y + 0.6, 2.6, TURNED, 6, 10.6)
            + [B((10, Y, 9), (10.6, Y + 0.6, 13.5), TURNED), B((11.4, Y, 8.6), (12, Y + 0.6, 13.4), TURNED), B((12.8, Y, 9.2), (13.4, Y + 0.6, 13.8), TURNED), B((9.6, Y, 12.6), (11, Y + 0.8, 14), TURNED)],
            bowl(11, 5.5, Y, 2, 1.1) + bowl(11, 5.5, Y + 1.1, 1.7, 1.0) + rnd(Y, Y + 0.6, 2.8, TURNED, 5, 6) + rnd(Y + 0.6, Y + 1.2, 2.4, TURNED, 5, 6)
            + [B((3, Y, 10), (3.6, Y + 0.6, 14), TURNED), B((4.4, Y, 9.6), (5, Y + 0.6, 13.8), TURNED), B((8.5, Y, 10), (14, Y + 2.6, 13), STAVE)])
    baskets = (basket(4.4, 6, Y) + basket(11, 5.4, Y, 2.2, 2.4) + basket(11, 5.4, Y + 2.9, 1.8, 2.0) + [B((2.5, Y, 9.5), (7.5, Y + 1.4, 13), WICKER), B((9, Y, 9.5), (14, Y + 1.4, 13), WICKER)],
               basket(4, 5, Y, 2.0, 2.6) + basket(4, 5, Y + 3.1, 1.6, 1.8) + basket(10.6, 6, Y, 2.6, 3.2) + [B((2.5, Y, 9.5), (14, Y + 1.0, 13.5), WICKER), B((8, Y + 1.0, 10), (13, Y + 2.0, 13), "straw")])
    metal = ([B((2, Y, 3.5), (6.5, Y + 2.4, 8), IR), B((2.3, Y + 2.4, 3.8), (6.2, Y + 2.6, 7.7), "soot"), B((6.5, Y + 1.6, 5.4), (9, Y + 2, 6.2), IR), B((10, Y, 3), (14, Y + 0.6, 6), "gold"),
              B((10, Y, 8), (14.5, Y + 0.4, 8.6), "steel"), B((10, Y, 9.6), (14.5, Y + 0.4, 10.2), "steel"), B((10, Y, 11.2), (14.5, Y + 0.4, 11.8), "steel"), B((9, Y, 8), (10, Y + 0.6, 12), "walnut"),
              ring(Y, Y + 0.5, 2, 0.7, IR, 4.5, 11)],
             [ring(Y, Y + 0.5, 2, 0.7, IR, 4, 5), ring(Y + 0.5, Y + 1, 2, 0.7, IR, 4.4, 5.4), B((8, Y, 3), (13, Y + 3, 7), STAVE), B((8.4, Y + 3, 3.4), (12.6, Y + 3.2, 6.6), IR),
              B((2, Y, 9), (7, Y + 2, 13), IR), B((2.4, Y + 2, 9.4), (6.6, Y + 2.2, 12.6), "soot"), B((9, Y, 9), (14, Y + 0.8, 13), "gold")])
    furs = ([pelt(1.5, 2.6, 8, 13, Y, FURS[0]), pelt(2, 3, 7.5, 12.5, Y + 0.8, FURS[2]), pelt(2.5, 3.5, 7, 12, Y + 1.6, FURS[1]), B((1.5, Y - 4, 2.0), (8, Y, 2.6), FURS[0]),
             pelt(8.6, 2.6, 14.5, 13, Y, FURS[3]), pelt(9, 3, 14, 12.4, Y + 0.8, FURS[0]), B((8.6, Y - 3, 2.0), (14.5, Y, 2.6), FURS[3])],
            [pelt(1.5, 3, 14.5, 12.5, Y, FURS[1]), pelt(2, 3.5, 8, 12, Y + 0.8, FURS[0]), pelt(8.5, 3.5, 14, 12, Y + 0.8, FURS[2]), pelt(3, 4.5, 13, 11, Y + 1.6, FURS[3]),
             B((1.5, Y - 5, 2.0), (14.5, Y, 2.6), FURS[1])])
    for bid, name, (ga, gb) in (("leather", "Leather Stall", leather), ("rope", "Rope and Net Stall", rope), ("wood", "Woodenware Stall", wood),
                                ("baskets", "Basket Stall", baskets), ("metal", "Metal Goods Stall", metal), ("furs", "Fur Stall", furs)):
        block("stall_" + bid, name, [table(True, True, ga), table(True, False, ga), table(False, False, gb), table(False, True, gb)], shape=(0, 0, 2, 16, 12.2, 14))

    # ---- the goods a stallholder keeps behind him: stacked baskets, coils and a net, a bundle of pelts on a low trestle, a crate of bowls and ladles
    goods = [basket(5, 5, 0, 3.4, 5) + basket(5, 5, 5.5, 3.0, 4) + basket(11.4, 10.4, 0, 3.0, 4.4) + basket(11, 4.6, 0, 2.2, 3),
             coil(5, 5, 0, 3.6, 3) + coil(5, 5, 3, 3.2, 2.6) + coil(11, 11, 0, 3.4, 2.8) + [B((8.6, 0, 1.5), (15, 5, 7.5), NET, faces=UD + SIDES), B((9, 5, 2), (14.6, 5.4, 7), CORK)],
             [B((2, 0, 3), (3.2, 5, 4.2), OV), B((12.8, 0, 3), (14, 5, 4.2), OV), B((2, 0, 11.8), (3.2, 5, 13), OV), B((12.8, 0, 11.8), (14, 5, 13), OV), B((1.5, 5, 2.5), (14.5, 6, 13.5), OH),
              pelt(2, 3, 14, 13, 6, FURS[0], 1.4), pelt(2.6, 3.6, 13.4, 12.4, 7.4, FURS[2], 1.2), pelt(3, 4, 13, 12, 8.6, FURS[1], 1.2), pelt(3.6, 4.6, 12.4, 11.4, 9.8, FURS[3], 1),
              B((2, 2, 2.6), (14, 6, 3.2), FURS[0])],
             [B((2, 0, 3), (14, 7, 13), STAVE), B((1.6, 6.4, 2.6), (14.4, 7.4, 13.4), OH), bowl(5, 6, 7.4, 2.2, 1.2), bowl(5, 6, 8.6, 1.9, 1.1), bowl(10.6, 9.6, 7.4, 2.4, 1.2),
              B((9, 7.4, 3.5), (9.6, 12, 4.1), TURNED, rot=("z", 22.5, (9, 7.4, 4))), B((11, 7.4, 3.5), (11.6, 11.4, 4.1), TURNED, rot=("z", -22.5, (11, 7.4, 4))), sq(11.2, 12.2, 1, TURNED, 9.9, 3.8)]]
    block("goods", "Stallholder's Goods (Baskets, Rope, Furs, Woodenware)", goods, shape=(1.5, 0, 1.5, 14.5, 10, 14.5))

    # ---- bales and crates off the ships: a wool bale corded, two cloth bales, a pair of merchant's crates, a crate with a sack on it
    def cords(x0, y0, z0, x1, y1, z1, n=2, along="x"):
        out = []
        for i in range(n):
            if along == "x":
                c = x0 + (x1 - x0) * (i + 1) / (n + 1)
                out += [B((c - 0.4, y0 - 0.1, z0 - 0.1), (c + 0.4, y1 + 0.1, z1 + 0.1), ROPE, faces=UD + NS)]
            else:
                c = z0 + (z1 - z0) * (i + 1) / (n + 1)
                out += [B((x0 - 0.1, y0 - 0.1, c - 0.4), (x1 + 0.1, y1 + 0.1, c + 0.4), ROPE, faces=UD + WE)]
        return out
    bales = [[B((1.5, 0, 2), (14.5, 9, 14), "eastmarket_canvas")] + cords(1.5, 0, 2, 14.5, 9, 14, 3) + cords(1.5, 0, 2, 14.5, 9, 14, 2, "z"),
             [B((1.5, 0, 1.5), (14.5, 6, 7.5), "eastmarket_madder"), B((1.5, 0, 8.5), (14.5, 6, 14.5), "eastmarket_ochre"), B((3, 6, 4), (13, 11, 12), "eastmarket_canvas")]
             + cords(1.5, 0, 1.5, 14.5, 6, 7.5, 2) + cords(1.5, 0, 8.5, 14.5, 6, 14.5, 2) + cords(3, 6, 4, 13, 11, 12, 2),
             [B((1, 0, 1), (15, 8, 15), "eastmarket_stencil"), B((3, 8, 3), (13, 15, 13), "eastmarket_stencil"), [B((x, 0, 0.8), (x + 1, 8, 15.2), OH) for x in (1, 14)],
              [B((x, 8, 2.8), (x + 0.8, 15, 13.2), OH) for x in (3, 12.2)]],
             [B((1.5, 0, 1.5), (14.5, 8, 14.5), "eastmarket_stencil"), [B((x, 0, 1.3), (x + 1, 8, 14.7), OH) for x in (1.5, 13.5)],
              B((3.5, 8, 4), (12, 13, 11), "linen", rot=("y", 22.5, (8, 8, 8))), B((6, 13, 6), (9.6, 14.4, 9), "linen", rot=("y", 22.5, (8, 8, 8)))]]
    block("bales", "Harbour Bales and Crates", bales, shape=(1, 0, 1, 15, 15, 15))

    # ---- the net rack, two cells: two posts and a rail, a fishing net hung over it with cork floats along its edge
    rack = [B((1, 0, 7), (2.6, 30, 8.6), OV), B((13.4, 0, 7), (15, 30, 8.6), OV), B((0.5, 28, 6.6), (15.5, 30, 9), OH), B((0, 0, 4), (3.6, 1.4, 11.6), OH), B((12.4, 0, 4), (16, 1.4, 11.6), OH),
            B((2.6, 6, 7.4), (13.4, 28, 7.4), NET, faces=NS, uv={f: (0, 0, 16, 16) for f in NS}), B((2.6, 9, 9.2), (13.4, 28, 9.2), NET, faces=NS, uv={f: (0, 0, 16, 16) for f in NS})]
    rack += [B((x, 5.2, 6.8), (x + 1.4, 6.8, 8), CORK) for x in (3.4, 6.4, 9.4, 12)] + [B((x, 8.4, 9.2), (x + 1.4, 10, 10.2), CORK) for x in (4.6, 8, 11.2)]
    block("net_rack", "Net Rack", split(rack, 1), shape=(1, 0, 6.6, 15, 16, 9.2))

    # ---- the fur rack, two cells: a frame of poles, pelts hung over its bars
    fr = [B((1, 0, 7), (2.4, 30, 8.4), OV), B((13.6, 0, 7), (15, 30, 8.4), OV), B((0.5, 29, 6.6), (15.5, 30.4, 8.8), OH), B((0.5, 17, 6.8), (15.5, 18.2, 8.6), OH),
          B((0, 0, 3.5), (3.4, 1.4, 12), OH), B((12.6, 0, 3.5), (16, 1.4, 12), OH)]
    for i, (x0, x1, top, low, m) in enumerate(((2.6, 7.6, 29, 19, 0), (8, 13.4, 29, 21, 2), (2.8, 7.2, 17, 6, 1), (8.2, 13.2, 17, 8, 3))):
        fr += [B((x0, low, 6.0), (x1, top, 7.0), FURS[m]), B((x0, top - 4, 8.4), (x1, top, 9.4), FURS[m]), B((x0 + 1.2, low - 3, 6.2), (x1 - 1.2, low, 6.9), FURS[m])]
    block("fur_rack", "Fur Rack", split(fr, 1), shape=(1, 0, 6, 15, 16, 9.4))

    # ---- the turner's shelf, two cells: shelves of bowls, platters on edge, spoons and ladles hung from the top rail
    sh = [B((0.5, 0, 12), (2, 30, 13.5), OV), B((14, 0, 12), (15.5, 30, 13.5), OV), B((0.5, 0, 3), (2, 30, 4.5), OV), B((14, 0, 3), (15.5, 30, 4.5), OV)]
    for y in (3, 11, 19):
        sh += [B((0.5, y, 3), (15.5, y + 1, 13.5), OH)]
    sh += bowl(4.5, 8, 4, 2.4, 1.4) + bowl(4.5, 8, 5.4, 2.0, 1.2) + bowl(11, 8, 4, 2.6, 1.6) + rnd(12, 12.6, 3.2, TURNED, 5, 8) + rnd(12.6, 13.2, 2.8, TURNED, 5, 8) + bowl(11.4, 7, 12, 2, 1.2)
    sh += [B((3, 20, 11), (13, 26.4, 12), TURNED), B((3.4, 20, 10), (12.6, 25, 11), TURNED), B((0.5, 28.6, 3), (15.5, 29.6, 4.5), OH)]
    sh += [B((x, 22.6, 3.4), (x + 0.6, 28.6, 4), TURNED) for x in (3.6, 6, 8.4, 10.8, 13)] + [sq(21.4, 22.6, 0.9, TURNED, x + 0.3, 3.7) for x in (3.6, 8.4, 13)]
    block("wood_shelf", "Turner's Shelf", split(sh, 1), shape=(0.5, 0, 3, 15.5, 16, 13.5))

    # ---- the rope walk. The jack, two cells: a sill and two uprights, the great wheel on its crank, three hooks at the front
    # at the strands' height (part 0's y 12); the strands run off its front (north) along z
    jack = [B((1, 0, 3), (15, 2, 14), OH), B((1.5, 2, 7), (3.5, 28, 9.6), OV), B((12.5, 2, 7), (14.5, 28, 9.6), OV), B((1.5, 26, 6.4), (14.5, 28.6, 10.2), OH),
            B((1.5, 2, 9), (3.5, 14, 11), OV, rot=("x", -22.5, (2.5, 2, 10))), B((12.5, 2, 9), (14.5, 14, 11), OV, rot=("x", -22.5, (13.5, 2, 10))),
            B((3.5, 10.6, 7.4), (12.5, 13.4, 9.2), OH)]
    for x in (5.2, 8, 10.8):   # the whirls: hooks out of the front bar, each turned by the wheel's band
        jack += [B((x - 0.5, 11.5, 4.4), (x + 0.5, 12.5, 7.4), IR), B((x - 0.5, 11.5, 3.6), (x + 0.5, 13.4, 4.4), IR), sq(12, 13, 1.1, OH, x, 6.8)]
    wheel_c, wheel_y = 10.2, 20
    R = 6.8
    for ang in (0, 45, -45):   # the wheel: spokes through the hub, a rim of eight felloes
        jack += [B((8 - R, wheel_y - 0.5, wheel_c - 0.5), (8 + R, wheel_y + 0.5, wheel_c + 0.5), OH, rot=("z", ang, (8, wheel_y, wheel_c)) if ang else None)]
    jack += [B((7.5, wheel_y - R, wheel_c - 0.5), (8.5, wheel_y + R, wheel_c + 0.5), OH), sq(wheel_y - 1.2, wheel_y + 1.2, 1.2, IR, 8, wheel_c)]
    half = R * math.tan(math.radians(22.5))
    for k in range(8):
        a = math.radians(k * 45)
        cx, cy = 8 + R * math.cos(a), wheel_y + R * math.sin(a)
        tang = (k * 45 + 90) % 180
        if tang == 0:
            jack += [B((cx - half, cy - 0.7, wheel_c - 0.8), (cx + half, cy + 0.7, wheel_c + 0.8), OH)]
        elif tang == 90:
            jack += [B((cx - 0.7, cy - half, wheel_c - 0.8), (cx + 0.7, cy + half, wheel_c + 0.8), OH)]
        else:
            jack += [B((cx - half, cy - 0.7, wheel_c - 0.8), (cx + half, cy + 0.7, wheel_c + 0.8), OH, rot=("z", 45 if tang == 45 else -45, (cx, cy, wheel_c)))]
    jack += [B((7, wheel_y - 1, 9), (9, wheel_y + 1, 13.6), IR), B((7.3, wheel_y - 0.6, 13.6), (8.7, wheel_y + 6, 14.6), OH), B((7.3, wheel_y + 5, 14.6), (8.7, wheel_y + 6.4, 17), OH)]
    block("rope_wheel", "Ropemaker's Jack", split(jack, 1), shape=(1, 0, 3, 15, 16, 14))

    # ---- a trestle of the walk: a stake with a cross-head studded with pegs, the strands laid between them (they run along z)
    trestle = [sq(0, 1.2, 2.6, STONE), sq(1.2, 11.4, 1.2, OV), B((1.5, 11.4, 6.8), (14.5, 12.0, 9.2), OH), [B((x - 0.35, 12.0, 7.6), (x + 0.35, 13.6, 8.4), OV) for x in (2.2, 5.8, 10.2, 13.8)],
               B((5, 6, 7.4), (7, 11.4, 8.6), OV, rot=("z", 45, (7, 11.4, 8))), B((9, 6, 7.4), (11, 11.4, 8.6), OV, rot=("z", -45, (9, 11.4, 8)))]
    block("rope_post", "Rope Walk Trestle", [trestle], shape=(5.4, 0, 5.4, 10.6, 13.6, 10.6))

    # ---- the strands along the walk (no collision): three strands drawn out, the three closing as they twist, the laid rope,
    # and the strands meeting the laying top (a grooved cone of wood) held in its handle
    def strands(gap, y=12.6, w=0.55):
        return [B((8 + o - w / 2, y - w / 2, 0), (8 + o + w / 2, y + w / 2, 16), HEMP) for o in (-gap, 0, gap)]
    top = [B((6.5, 11.2, 10), (9.5, 14, 13), STAVE), B((7, 11.6, 13), (9, 13.6, 14.4), STAVE), B((7.6, 6, 11), (8.4, 11.2, 11.8), OV), B((6.4, 5.2, 10.6), (9.6, 6, 12.2), OV)]
    block("rope_strand", "Rope Walk Strands", [strands(1.8), strands(0.9), [B((7.4, 12, 0), (8.6, 13.2, 16), HEMP), B((7.3, 12.2, 3), (8.7, 12.4, 3.4), "street_rope"), B((7.3, 12.8, 10), (8.7, 13.0, 10.4), "street_rope")],
                                                  strands(1.6) + top + [B((7.4, 12, 13), (8.6, 13.2, 16), HEMP)]],
          shape=(5, 10, 0, 11, 14.6, 16), collide=False)

    # ---- the sledge at the walk's far end: two runners, a post with the hook the laid rope is made fast to, stones to weight it
    sledge = [B((2, 0, 1), (4, 2, 15), OH), B((12, 0, 1), (14, 2, 15), OH), B((2, 0, 0), (4, 1.2, 1.4), OH, rot=("x", 22.5, (3, 0, 1))), B((12, 0, 0), (14, 1.2, 1.4), OH, rot=("x", 22.5, (13, 0, 1))),
              B((1.5, 2, 2), (14.5, 3, 14), OH), sq(3, 13, 1.4, OV, 8, 4), B((6.6, 10.6, 3.4), (9.4, 12, 6.2), OH), B((7.5, 11.8, 1.4), (8.5, 12.8, 3.6), IR), B((7.5, 11.8, 1.0), (8.5, 13.6, 1.6), IR),
              B((3, 3, 7), (7.6, 6.4, 11.6), STONE), B((8, 3, 6.4), (13, 7, 12), STONE), B((5, 6.4, 8), (10, 9, 12.4), STONE, rot=("y", 22.5, (8, 6, 10)))]
    block("rope_sledge", "Rope Walk Sledge", [sledge], shape=(1.5, 0, 0, 14.5, 13.6, 15))

    # ---- the workshops' hanging signs, as the Craft Streets' are: a bracket out from the wall, the board square to the front
    def sign(i):
        tex = f"eastmarket_sign_{i}"
        return [B((7.4, 13.6, -6), (8.6, 14.6, 16), IR), B((7, 11, 15), (9, 16, 16), IR), B((7.6, 8, 4), (8.4, 13.6, 16), IR, rot=("x", 45, (8, 13.6, 16))),
                [B((7.8, 11.6, z), (8.2, 13.6, z + 0.4), IR) for z in (-4, 8)],
                B((7.5, 0, -5), (8.5, 11.6, 9), OV, faces=NS + UD), B((7.5, 0, -5), (7.5, 11.6, 9), tex, faces=("west",), uv={"west": (0, 0, 16, 16)}),
                B((8.5, 0, -5), (8.5, 11.6, 9), tex, faces=("east",), uv={"east": (0, 0, 16, 16)}), B((7.2, 11.2, -5.4), (8.8, 11.8, 9.4), OH),
                sq(13.6, 15, 0.9, "gold", 8, -6)]
    block("sign", "Market Trade Sign (Rope, Furs, Scales, Woodenware)", [sign(i) for i in range(4)], shape=(7, 0, -5, 9, 16, 16), collide=False)
