"""The Market Hall's own pieces (docs/capital-plan.md, "Market Hall: bygget"): the stall counters of the six trades with
their racks behind, the stall posts and plank hoods with painted signs, the hall's lanterns, the weighmaster's great
balance and table, the reeve's desk, the tavern corner, carts and barrows, and the clock on the west gable. Grey oak,
iron, rose sandstone; painted signs in madder and ochre. No city blue.

Everything faces north (front to z = 0); a run east-west has part 0 single, 1 west end, 2 middle, 3 east end."""
import math

from castle_furniture_arcane import _tex
from castle_furniture_hall import flat
from castle_furniture_keep import split

NS, WE, UD = ("north", "south"), ("west", "east"), ("up", "down")
SIDES = NS + WE
MADDER, OCHRE, CREAM, BROWN = (160, 60, 44), (204, 156, 64), (228, 214, 180), (92, 70, 52)


# ---------------------------------------------------------------- textures

def _meat(x, y, r):
    g = math.sin(x * 1.1 + y * 0.6) + math.sin(y * 1.7 - x * 0.4)
    return (236, 214, 196) if g > 1.3 else (150, 46, 42) if g < -0.8 else (184, 64, 56)


def _fish(x, y, r):
    if y in (0, 15):
        return (96, 104, 104)
    s = (x + (y // 2) % 2 * 2) % 4
    return (214, 222, 218) if s == 0 else (150, 164, 160) if y < 6 else (178, 190, 186)


def _ice(x, y, r):
    g = math.sin(x * 0.9 + y * 1.3) + math.sin(y * 0.5 - x * 1.1)
    return (246, 250, 248) if g > 1.1 else (196, 216, 214) if g < -1.0 else (222, 236, 232)


def _cheese(x, y, r):
    if (x * 5 + y * 3) % 13 == 0:
        return (200, 160, 70)
    return (236, 200, 104) if 2 < y < 14 else (196, 138, 58)


def _rind(x, y, r):
    return (176, 112, 50) if (x + y) % 5 else (150, 92, 40)


def _heap(c):
    def fn(x, y, r):
        return tuple(v + (16 if (x * 3 + y * 7) % 5 == 0 else -14 if (x + y * 5) % 7 == 0 else 0) for v in c)
    return fn


def _fascia(x, y, r):
    """The hood's painted edge board: an ochre band between dark lines, a madder dog-tooth along it."""
    if y in (0, 15) or y in (1, 14):
        return (60, 46, 36)
    if 5 <= y <= 10 and abs((x % 8) - 4) <= (10 - y if y > 7 else y - 5) + 1:
        return MADDER
    return OCHRE


def _board(x, y, r):
    """Grey-oak boards running across."""
    k = y // 4
    return tuple(v + (8 if (x + k * 5) % 9 == 0 else 0) - (14 if y % 4 == 0 else 0) for v in ((128, 112, 96) if k % 2 else (116, 100, 86)))


# the painted signs: a dark frame, a cream field, the trade's mark in madder, ochre and brown
def _sign(mark):
    def fn(x, y, r):
        if x in (0, 15) or y in (0, 15):
            return (70, 52, 38)
        if x in (1, 14) or y in (1, 14):
            return OCHRE
        c = mark(x - 7.5, 7.5 - y)
        return c or CREAM
    return fn


def _m_meat(u, v):          # a ham: a pear of meat with a bone
    if u > 3.5 and abs(v - 2.5) < 0.9 and u < 6:
        return (240, 232, 214)
    return MADDER if (u + 1) ** 2 / 20 + v ** 2 / 9 < 1 and v > -4 else None


def _m_fish(u, v):
    if abs(v) < 2.6 - abs(u) * 0.38 and u < 3.5:
        return (96, 110, 110) if abs(v) > 1.6 - abs(u) * 0.2 else (170, 180, 176)
    if 3.5 <= u < 6 and abs(v) < (u - 3.5) * 0.9 + 0.3:
        return (96, 110, 110)
    return (40, 40, 40) if abs(u + 3.6) < 0.6 and abs(v - 0.6) < 0.6 else None


def _m_bread(u, v):
    if u * u / 36 + (v + 1) ** 2 / 9 < 1 and v > -2.5:
        return (240, 220, 160) if abs(u - 2 * round(u / 2)) < 0.4 and v > 0 else (180, 116, 54)
    return None


def _m_cheese(u, v):        # a wedge with holes
    if -5 <= u <= 5 and -3 <= v <= 3 - (u + 5) * 0.4:
        return (200, 150, 60) if (round(u), round(v)) in ((-2, 0), (1, -1), (3, -2), (-3, -2)) else (236, 196, 96)
    return None


def _m_spice(u, v):         # a mortar and pestle
    if abs(u) < 4.5 - (max(0, -v - 1)) * 0.6 and -5 <= v <= 0:
        return BROWN
    if abs(u - v * 0.5 - 1) < 0.9 and 0 < v < 5:
        return (150, 120, 90)
    return MADDER if abs(u) < 4 and -0.2 < v < 1 else None


def _m_greens(u, v):        # a cabbage and a carrot
    if (u + 1.5) ** 2 + v ** 2 < 14:
        return (70, 120, 56) if ((u + 1.5) * 2 + v) % 3 < 1 else (104, 150, 70)
    if u > 2 and abs(v - (u - 2) * 0.8 + 3) < 1.0 - (u - 2) * 0.12:
        return (220, 120, 40)
    return None


def _m_ale(u, v):           # a tankard with froth
    if -4 <= u <= 2 and -5 <= v <= 2:
        return (150, 108, 60) if abs(u + 1) % 3 > 0.5 else (90, 64, 40)
    if -4.5 <= u <= 2.5 and 2 < v <= 4:
        return (244, 236, 216)
    if 2 < u < 5 and -3 < v < 1 and not (2.8 < u < 4.2 and -2.2 < v < 0.2):
        return (90, 64, 40)
    return None


def _m_scales(u, v):
    if abs(u) < 0.6 and -5 < v < 4:
        return (70, 52, 38)
    if abs(v - 3.5) < 0.6 and abs(u) < 5.5:
        return (70, 52, 38)
    for c in (-4, 4):
        if abs(u - c) < 2.4 and -2 < v < -0.8 + (abs(u - c) < 1.6):
            return OCHRE
        if abs(u - c) + 0.0 < 0.4 + (3.5 - v) * 0.4 and -0.8 < v < 3.5 and abs(abs(u - c) - (3.5 - v) * 0.45) < 0.5:
            return (70, 52, 38)
    return MADDER if abs(u) < 2 and -6 < v < -5 else None


DIAL = 160   # the clock's picture, seven blocks across, drawn on five by five cells of 32 pixels


def _dial_picture():
    """The clock's face: a moulded rose stone ring (fillet, hollow, roll), a dark chapter ring with gilt hour marks and
    minute dots, a cream dial with a gilt sun in its middle; transparent outside."""
    pic, R = {}, DIAL / 2
    for y in range(DIAL):
        for x in range(DIAL):
            u, v = x + 0.5 - R, R - y - 0.5
            d = math.hypot(u, v) / R * 80
            if d > 80:
                continue
            a = math.degrees(math.atan2(u, v)) % 360
            near = min(a % 30, 30 - a % 30)
            if d > 74:
                c = (196, 154, 136) if d < 78 else (140, 102, 90)          # the roll, its shadowed edge
            elif d > 70:
                c = (120, 86, 76)                                          # the hollow
            elif d > 67:
                c = (214, 176, 156)                                        # the fillet
            elif d > 54:
                c = (58, 44, 36)                                           # the chapter ring
                if near < (3.2 if a % 90 < 1 or 90 - a % 90 < 1 else 2.0) and 56 < d < 66:
                    c = (220, 176, 76)                                     # an hour's mark
                elif min(a % 6, 6 - a % 6) < 0.9 and 63 < d < 66:
                    c = (200, 160, 70)                                     # a minute's dot
            elif d > 9:
                c = (234, 222, 192) if (int(d) // 4) % 2 else (226, 212, 180)
            else:
                c = (220, 176, 76) if d > 3 or (x + y) % 2 else (180, 136, 50)   # the gilt sun
                if d > 6 and near % 30 > 8:
                    c = (234, 222, 192)
            pic[x, y] = c
    return pic


def _textures():
    t = {"market_meat": _tex(_meat, 1101, 3), "market_fish": _tex(_fish, 1102, 2), "market_ice": _tex(_ice, 1103, 2),
         "market_cheese": _tex(_cheese, 1104, 2), "market_rind": _tex(_rind, 1105, 3), "market_fascia": _tex(_fascia, 1106, 2),
         "market_board": _tex(_board, 1107, 3), "market_spice_red": _tex(_heap((170, 60, 36)), 1108, 4),
         "market_spice_yellow": _tex(_heap((214, 168, 44)), 1109, 4), "market_spice_brown": _tex(_heap((120, 76, 44)), 1110, 4),
         "market_stone": _tex(lambda x, y, r: (176, 140, 124) if (x + y * 3) % 11 else (150, 116, 102), 1111, 4),
         "market_ember": _tex(lambda x, y, r: (255, 170, 60) if (x * 7 + y * 3) % 5 == 0 else (170, 50, 24), 1112, 10)}
    for i, m in enumerate((_m_meat, _m_fish, _m_bread, _m_cheese, _m_spice, _m_greens, _m_ale, _m_scales)):
        t[f"market_sign_{i}"] = _tex(_sign(m), 1120 + i, 2)
    pic = _dial_picture()
    for r in range(5):
        for p in range(5):
            t[f"market_dial_{r}{p}"] = _tex(lambda x, y, rng, r=r, p=p: pic.get(((4 - p) * 32 + x, (4 - r) * 32 + y)), 1130 + r * 5 + p, 1, (32, 32))
    t["market_bronze"] = _tex(lambda x, y, r: (150, 112, 56) if (x * 3 + y) % 7 else (118, 86, 40), 1160, 5)
    t["market_canvas"] = _tex(lambda x, y, r: (214, 202, 172) if (x + y * 2) % 6 else (190, 176, 146), 1161, 4)
    return t


# ---------------------------------------------------------------- the pieces

def register(F):
    F.mats.update(_textures())
    OH, OV, IR, ROPE, BT, STAVE = "street_oak_h", "street_oak_v", "street_iron", "street_rope", "street_bits", "street_stave"
    MEAT, FISH, ICE, CHEESE, RIND, FASCIA, BOARD, STONE = ("market_" + n for n in ("meat", "fish", "ice", "cheese", "rind", "fascia", "board", "stone"))
    B = F.box

    def block(bid, name, parts, **kw):
        F.block("castle_market_" + bid, name, [flat(p) for p in parts], **kw)

    def sq(y0, y1, r, mat, cx=8, cz=8, **kw):
        return B((cx - r, y0, cz - r), (cx + r, y1, cz + r), mat, **kw)

    def rnd(y0, y1, r, mat, cx=8, cz=8):
        a = r * 0.82
        return [sq(y0, y1, a, mat, cx, cz), sq(y0, y1, a, mat, cx, cz, rot=("y", 45, (cx, y0, cz)))]

    def disc(cx, cy, z0, z1, r, mat):
        """A round lying in the x-y plane (a wheel, a barrel's end seen from the front)."""
        a = r * 0.82
        return [B((cx - a, cy - a, z0), (cx + a, cy + a, z1), mat), B((cx - a, cy - a, z0), (cx + a, cy + a, z1), mat, rot=("z", 45, (cx, cy, z0)))]

    def bit(lo, hi, i, **kw):
        x, y = i % 4 * 4, i // 4 * 4
        return B(lo, hi, BT, uv={f: (x, y, x + 4, y + 4) for f in UD + SIDES}, **kw)

    def run4(make, **kw):
        """A run's four parts from make(left_end, right_end)."""
        return [make(True, True, **kw), make(True, False, **kw), make(False, False, **kw), make(False, True, **kw)]

    def lantern(cx, y0, cz, a=2.2, h=5.0):
        t, g = y0 + h, (0, 0, 5, 6)
        return [sq(y0 - 0.6, y0, a + 0.4, IR, cx, cz), [B((cx + dx * a - 0.3, y0, cz + dz * a - 0.3), (cx + dx * a + 0.3, t, cz + dz * a + 0.3), IR) for dx in (-1, 1) for dz in (-1, 1)],
                [F.box((cx - a, y0, cz + d), (cx + a, t, cz + d), "street_glass", faces=NS, shade=False, uv={f: g for f in NS}) for d in (-a, a)],
                [F.box((cx + d, y0, cz - a), (cx + d, t, cz + a), "street_glass", faces=WE, shade=False, uv={f: g for f in WE}) for d in (-a, a)],
                sq(t, t + 0.6, a + 0.6, IR, cx, cz), sq(t + 0.6, t + 1.3, a - 0.4, IR, cx, cz), sq(t + 1.3, t + 2.0, 0.5, IR, cx, cz),
                B((cx - 0.4, y0, cz - 0.4), (cx + 0.4, y0 + 1, cz + 0.4), "wax"), F.cross((cx, y0 + 1, cz), 2.8, 3.0, "flame")]

    # ---- the stall counter: plank front and ends, a thick top, a shelf on the keeper's side, the trade's goods on top
    def counter(left, right, goods):
        x0, x1 = (0.5 if left else 0), (15.5 if right else 16)
        els = [B((x0, 0, 1), (x1, 13, 2.5), OV), B((x0, 13, 0.4), (x1, 14.6, 15.6), OH), B((x0, 4, 12), (x1, 5, 15), OH), B((x0, 0, 2.5), (x1, 1, 15), OH)]
        els += [B((x0, 11.6, 0.6), (x1, 12.4, 1), OH)]   # a moulded lip under the top
        for at, on in ((0.5, left), (14, right)):
            if on:
                els += [B((at, 0, 1), (at + 1.5, 13, 15), OV)]
        for at in (5.3, 10.7):   # the boards' joints show on the front
            els.append(B((at - 0.2, 0.5, 0.8), (at + 0.2, 12.5, 1), OH))
        return els + goods(left, right)

    def joint(cx, cz, r=2.4, h=2.6):
        return [B((cx - r, 14.6, cz - r * 0.7), (cx + r, 14.6 + h, cz + r * 0.7), MEAT), B((cx + r, 15.2, cz - 0.5), (cx + r + 1.6, 16.2, cz + 0.5), "linen")]

    def fish(cx, cz, ang=0, y=15.0, length=5.6):
        rot = {"rot": ("y", ang, (cx, y, cz))} if ang else {}
        return [B((cx - length / 2, y, cz - 0.9), (cx + length / 2, y + 1.2, cz + 0.9), FISH, **rot),
                B((cx + length / 2, y + 0.1, cz - 1.2), (cx + length / 2 + 1.2, y + 0.9, cz + 1.2), FISH, **rot)]

    def wheel(cx, cz, r, y=14.6, h=3):
        return [rnd(y, y + h, r, CHEESE, cx, cz), rnd(y + h - 0.01, y + h, r - 0.01, RIND, cx, cz)]

    def heap(cx, cz, mat, r=2.2):
        return [rnd(14.6, 15.8, r + 0.4, STAVE, cx, cz), rnd(15.8, 16.6, r, mat, cx, cz), sq(16.6, 17.2, r * 0.5, mat, cx, cz)]

    def pile(x0, z0, x1, z1, y, i, n=3):
        """A heap of round produce: rows of small pieces, higher in the middle."""
        out, w, d = [], (x1 - x0) / n, (z1 - z0) / n
        for a in range(n):
            for b in range(n):
                cx, cz = x0 + (a + 0.5) * w, z0 + (b + 0.5) * d
                up = 0.9 if (a, b) == (n // 2, n // 2) else 0
                r = min(w, d) * 0.42
                out.append(bit((cx - r, y + up, cz - r), (cx + r, y + up + 2 * r, cz + r), i))
        return out

    def tray(x0, x1):
        return [B((x0, 14.6, 2), (x1, 15.4, 14), STAVE), B((x0 + 0.4, 15.0, 2.4), (x1 - 0.4, 15.5, 13.6), ICE)]

    goods = {
        "meat": ("Butcher's Counter", lambda l, r: [B((2, 14.6, 4), (14, 15.4, 12), OH)] + joint(5, 7) + joint(10.5, 9.5, 2, 2.2) +
                 [B((11, 15.4, 4.4), (14, 15.6, 6), IR), B((13.6, 15.4, 4.8), (15, 16, 5.6), OH)]),
        "fish": ("Fishmonger's Counter", lambda l, r: tray(1 if l else 0, 15 if r else 16) + fish(4, 5, 22.5, 15.5) + fish(10, 6, -22.5, 15.5) + fish(6, 10.5, 0, 15.5, 6.4)
                 + fish(12, 11, 45, 15.5, 4.4)),
        "bread": ("Baker's Counter", lambda l, r: [rnd(14.6, 16.6, 3, ROPE, 4.5, 7), bit((2.6, 16.6, 5.4), (6.4, 17.8, 8.6), 0),
                                                  bit((9, 14.6, 3.5), (14, 16.6, 7), 0), bit((9.6, 14.6, 8.5), (13.4, 17, 12.4), 1), bit((10, 17, 9), (13, 17.6, 12), 0),
                                                  bit((3, 14.6, 10.4), (7.4, 16.2, 13), 0)]),
        "cheese": ("Cheesemonger's Counter", lambda l, r: wheel(4.5, 6, 3.4) + wheel(4.5, 6, 2.6, 17.6, 2.4) + wheel(11, 8, 3.2, 14.6, 2.6)
                   + [B((9.6, 14.6, 11.6), (14.4, 16, 14), CHEESE), B((13, 14.6, 3), (15, 15, 6), OH)]),
        "spice": ("Spice Merchant's Counter", lambda l, r: heap(4, 5, "market_spice_red") + heap(10.5, 5, "market_spice_yellow", 2) + heap(7, 10.8, "market_spice_brown", 2.4)
                  + [B((12, 14.6, 10), (14.6, 18, 12.6), STAVE), B((12.2, 18, 10.2), (14.4, 18.6, 12.4), "linen")]),
        "greens": ("Greengrocer's Counter", lambda l, r: [B((1.5, 14.6, 2.5), (8, 16.4, 13.5), STAVE), B((8.6, 14.6, 2.5), (14.5, 16.4, 13.5), STAVE)]
                   + pile(2, 3, 7.5, 7.8, 16.4, 4) + pile(2, 8.2, 7.5, 13, 16.4, 5, 2) + pile(9.1, 3, 14, 7.8, 16.4, 3) + pile(9.1, 8.2, 14, 13, 16.4, 15))}
    for trade, (name, g) in goods.items():
        block("counter_" + trade, name, run4(counter, goods=g), shape=(0, 0, 0, 16, 14.6, 16))

    # ---- racks behind the keeper, two cells high: oak uprights, shelves or a hook rail, the trade's goods
    def uprights(h=30):
        return [B((0.5, 0, 12), (2, h, 13.5), OV), B((14, 0, 12), (15.5, h, 13.5), OV), B((0.5, 0, 2.5), (2, h, 4), OV), B((14, 0, 2.5), (15.5, h, 4), OV)]

    def shelves(ys, fill):
        els = uprights()
        for y in ys:
            els += [B((0.5, y, 2.5), (15.5, y + 1, 13.5), OH)] + fill(y + 1)
        return els

    def rail():
        els = uprights(29) + [B((0.5, 28, 7.2), (15.5, 29.4, 8.8), OH), B((0.5, 2, 2.5), (15.5, 3, 13.5), OH), B((2, 3, 3), (14, 4, 13), STAVE)]
        for x, ln in ((3.5, 9), (8, 11), (12.5, 8)):
            els += [B((x - 0.2, 26, 7.8), (x + 0.2, 28, 8.2), IR), B((x - 1.8, 26 - ln, 6.4), (x + 1.8, 26, 9.6), MEAT), B((x - 0.5, 26, 7.5), (x + 0.5, 27, 8.5), "linen")]
        els += [B((5.4, 18, 7.6), (6.4, 28, 8.4), MEAT), B((9.8, 20, 7.6), (10.8, 28, 8.4), MEAT)]   # sausages on strings
        return split(els, 1)
    block("meat_rail", "Butcher's Hook Rail", rail(), shape=(0.5, 0, 2.5, 15.5, 16, 13.5))

    def loaves(y):
        return [bit((2.5, y, 4), (6.5, y + 2.2, 7.5), 0), bit((7, y, 4.6), (10.4, y + 2.6, 8), 1), bit((11, y, 4), (13.8, y + 2, 7.4), 0),
                bit((3, y, 8.5), (7.6, y + 2, 12), 0), bit((9, y, 8.5), (13.5, y + 1.8, 12.4), 2)]
    block("bread_rack", "Baker's Bread Rack", split(shelves((3, 11, 19, 27), loaves), 1), shape=(0.5, 0, 2.5, 15.5, 16, 13.5))

    def cheeses(y):
        return [rnd(y, y + 3, 2.8, CHEESE, 4.5, 8), rnd(y + 3 - 0.01, y + 3, 2.79, RIND, 4.5, 8), rnd(y, y + 2.4, 2.4, CHEESE, 11, 7),
                rnd(y + 2.39, y + 2.4, 2.39, RIND, 11, 7)]
    block("cheese_shelf", "Cheese Shelf", split(shelves((3, 11, 19, 27), cheeses), 1), shape=(0.5, 0, 2.5, 15.5, 16, 13.5))

    def jars(y):
        return [bit((2.6, y, 5), (5, y + 3.4, 7.4), 6), bit((6.2, y, 5.4), (8.2, y + 2.6, 7.4), 2), bit((9.4, y, 5), (11.8, y + 3.6, 7.4), 6),
                bit((12.4, y, 5.6), (13.8, y + 2.2, 7), 10), B((3, y, 9), (7, y + 1.6, 12), STAVE), B((3.4, y + 1.6, 9.4), (6.6, y + 2, 11.6), "market_spice_red"),
                B((9, y, 9), (13, y + 1.6, 12), STAVE), B((9.4, y + 1.6, 9.4), (12.6, y + 2, 11.6), "market_spice_yellow")]
    herbs = [[B((x - 0.8, 24, 3.2), (x + 0.8, 30, 4.4), BT, uv={f: (0, 4, 4, 8) for f in UD + SIDES}), B((x - 0.1, 30, 3.6), (x + 0.1, 31, 4.0), ROPE)] for x in (4, 8, 12)]
    block("spice_shelf", "Spice Shelf", split(shelves((3, 11, 18), jars) + [B((0.5, 31, 2.5), (15.5, 32, 4), OH)] + herbs, 1), shape=(0.5, 0, 2.5, 15.5, 16, 13.5))

    def stores(y):
        return [B((2.5, y, 4), (7, y + 4, 12), OH), B((9, y, 5), (13.5, y + 3, 11), STAVE), bit((9.5, y + 3, 5.5), (13, y + 3.6, 10.5), 12)] if y < 20 else \
            [B((2.4, y, 5), (3.6, y + 4.4, 11), "leather"), B((3.8, y, 5), (5, y + 4.8, 11), "parchment"), B((5.2, y, 5), (6.6, y + 4, 11), "leather"),
             bit((9, y, 6), (12, y + 3, 9), 6)]
    block("shelf", "Market Shelf", split(shelves((3, 11, 19, 26), stores), 1), shape=(0.5, 0, 2.5, 15.5, 16, 13.5))

    # ---- the produce stand: a stepped stand of slatted crates leaning back, heaped (greens and carrots, or apples and plums)
    def stand(a, b):
        return [B((1, 0, 9), (15, 8, 15), OH), B((1, 0, 2), (15, 4, 8.5), OH), pile(1.5, 2.5, 14.5, 8, 4, a, 4), pile(1.5, 9.5, 14.5, 14.5, 8, b, 4),
                [B((x, 0.5, 1.8), (x + 0.4, 3.6, 2), OH) for x in (4, 8, 12)]]
    block("produce_stand", "Produce Stand", [stand(4, 5), stand(3, 15)], shape=(1, 0, 2, 15, 9.4, 15))

    block("ice_tub", "Fish Tub on Ice", [[rnd(0, 10, 6, STAVE), rnd(1.4, 2.2, 6.1, IR), rnd(7.8, 8.6, 6.1, IR), rnd(9.4, 9.6, 5.4, ICE)] + fish(6, 7, 22.5, 9.6) + fish(10, 10, -45, 9.6, 4.6)],
          shape=(2, 0, 2, 14, 10, 14))

    block("block", "Butcher's Block", [[B((3, 0, 3), (4.4, 7, 4.4), OV), B((11.6, 0, 3), (13, 7, 4.4), OV), B((3, 0, 11.6), (4.4, 7, 13), OV), B((11.6, 0, 11.6), (13, 7, 13), OV),
                                         rnd(7, 14, 6, OH), rnd(13.99, 14, 5.99, "market_board"), B((8, 14, 6), (12, 14.3, 8.2), IR), B((11.6, 14, 6.6), (14.4, 14.8, 7.6), OV)]],
          shape=(2, 0, 2, 14, 14, 14))

    # ---- the stall post, three cells: a rose stone foot, the post, its head with braces along the hood both ways
    def braces():
        return [B((x0, 9, 7.3), (x1, 10.4, 8.7), OH, rot=("z", a, (8, 9.7, 8))) for x0, x1, a in ((0, 8, -45), (8, 16, 45))]
    block("stall_post", "Market Stall Post", [[sq(0, 2, 3.4, STONE), sq(2, 3, 2.6, STONE), sq(3, 16, 1.4, OV)], [sq(0, 16, 1.4, OV)],
                                               [sq(0, 15, 1.4, OV), sq(15, 16, 2, OH)] + braces()], shape=(6.6, 0, 6.6, 9.4, 16, 9.4))

    # ---- the plank hood over a counter (in the posts' third cell): boards falling to the front, a painted fascia, rails into the posts; its middle has a lantern
    def hood(left, right, lamp=False):
        slope = ("x", -22.5, (8, 12, 8))
        xa, xb = (-6.6 if left else 0), (22.6 if right else 16)
        els = [B((xa, 11.6, -1), (xb, 12.6, 17), BOARD, rot=slope), B((xa, 6.2, -2.3), (xb, 9.6, -1.4), FASCIA, rot=slope, faces=NS + UD),
               B((-8 if left else 0, 6, 1), (24 if right else 16, 7.2, 2.2), OH), B((-8 if left else 0, 14, 7.4), (24 if right else 16, 15.2, 8.6), OH)]
        if lamp:
            els += [lantern(8, -1.2, 2.2, 1.8, 4.0), B((7.8, 3.6, 2), (8.2, 6, 2.4), IR)]
        return els
    block("canopy", "Market Stall Hood", [hood(False, False, True), hood(True, False), hood(False, False), hood(False, True)], shape=(0, 4, 0, 16, 16, 16), light=13, collide=False)

    # ---- the painted signs standing on the hoods: a board between two irons, the trade's mark both sides
    def sign(i):
        tex = f"market_sign_{i}"
        return [B((2, 0, 11.2), (14, 12, 12.2), "street_oak_h", faces=WE + UD), B((2, 0, 11.2), (14, 12, 11.2), tex, faces=("north",), uv={"north": (0, 0, 16, 16)}),
                B((2, 0, 12.2), (14, 12, 12.2), tex, faces=("south",), uv={"south": (0, 0, 16, 16)}),
                B((3, -4, 11.4), (3.6, 0.5, 12), IR), B((12.4, -4, 11.4), (13, 0.5, 12), IR), B((1.6, 12, 10.8), (14.4, 12.8, 12.6), OH)]
    block("sign", "Market Sign (Meat, Fish, Bread, Cheese)", [sign(i) for i in range(4)], shape=(2, 0, 11, 14, 12.8, 12.6), collide=False)
    block("sign_b", "Market Sign (Spice, Greens, Ale, Scales)", [sign(i) for i in range(4, 8)], shape=(2, 0, 11, 14, 12.8, 12.6), collide=False)

    # ---- the hall's lamps
    stand_head = [sq(0, 4, 1.1, IR), sq(4, 4.8, 2.6, IR), lantern(8, 4.8, 8, 2.4, 6.0)]
    block("lamp_standard", "Market Lamp Standard", [[sq(0, 2, 3.6, STONE), sq(2, 3, 2.8, STONE), sq(3, 4, 1.8, IR), sq(4, 16, 1.1, IR)],
                                                    [sq(0, 16, 1.1, IR), sq(9, 10, 1.6, IR), B((4, 12, 7.6), (12, 12.8, 8.4), IR)], stand_head],
          shape=(5, 0, 5, 11, 16, 11), light=15)
    chain = [[B((7.7, y, 7.4), (8.3, y + 2.6, 8.6), IR), B((7.4, y + 2, 7.7), (8.6, y + 4.6, 8.3), IR)] for y in range(0, 16, 4)]
    block("lantern", "Market Hall Lantern", [chain, [lantern(8, 3, 8, 2.8, 7.0), [B((7.7, y, 7.4), (8.3, y + 2.6, 8.6), IR) for y in (11.2, 13.6)], sq(15.4, 16, 0.6, IR)]],
          shape=(5, 2, 5, 11, 16, 11), light=15, collide=False)
    block("wall_lantern", "Market Wall Lantern", [[B((7, 8, 13.6), (9, 14, 16), IR), B((7.6, 12.6, 6.8), (8.4, 13.4, 14), IR), B((7.6, 9, 12), (8.4, 13, 12.8), IR, rot=("x", 45, (8, 9, 12.4))),
                                                   B((7.7, 9.6, 7.6), (8.3, 12.6, 8.2), IR), lantern(8, 2.4, 8, 2.0, 5.0)]], shape=(5, 2, 5, 11, 14, 16), light=15, collide=False)

    # ---- the weighmaster's great balance, two cells: an oak frame, the iron beam on its pivot, two great pans on chains, weights by its foot
    def pan(x, y):
        return [B((x - 0.15, y + 0.4, 7.85), (x + 0.15, 25, 8.15), IR), B((x - 3, y, 5), (x + 3, y + 0.5, 11), "gold"), B((x - 3.2, y + 0.4, 4.8), (x + 3.2, y + 1, 5.2), "gold"),
                B((x - 3.2, y + 0.4, 10.8), (x + 3.2, y + 1, 11.2), "gold")]
    beam = [B((0.5, 0, 6.8), (2.4, 30, 9.2), OV), B((13.6, 0, 6.8), (15.5, 30, 9.2), OV), B((0, 0, 5), (3, 1.4, 11), OH), B((13, 0, 5), (16, 1.4, 11), OH),
            B((0.5, 30, 6.6), (15.5, 32, 9.4), OH), B((7.4, 27, 7.4), (8.6, 30, 8.6), IR), B((1.6, 25, 7.6), (14.4, 26, 8.4), IR), sq(25.5, 27.5, 1, "gold"),
            pan(3.2, 8), pan(12.8, 10), B((11, 1.4, 6.6), (13, 3, 9.4), IR), B((3.6, 0, 6.6), (5.4, 2, 9.4), IR), B((5.8, 0, 7), (7, 1.2, 9), IR)]
    block("weigh_beam", "Great Balance", split(beam, 1), shape=(0, 0, 5, 16, 16, 11))

    def wtable(left, right):
        x0, x1 = (0.5 if left else 0), (15.5 if right else 16)
        els = [B((x0, 12, 1), (x1, 13.6, 15), OH), B((x0, 0, 13), (x1, 12, 14.4), OV)]
        for at, on in ((1, left), (13.6, right)):
            if on:
                els += [B((at, 0, 2), (at + 1.4, 12, 3.4), OV), B((at, 0, 12), (at + 1.4, 12, 13), OV)]
        if left:
            els += [B((3, 13.6, 4), (5, 15.6, 6), IR), B((5.6, 13.6, 4.4), (7, 15, 5.8), IR), B((7.6, 13.6, 4.6), (8.6, 14.6, 5.6), IR), B((9.6, 13.6, 7), (14, 14.2, 11), "parchment")]
        elif right:
            els += [B((3, 13.6, 6), (5.4, 18, 8.4), "gold"), B((2, 18, 7), (6.4, 18.4, 7.4), "gold"), B((9, 13.6, 4), (13, 14.4, 7), "leather")]
        else:
            els += [B((3, 13.6, 4), (8, 14.4, 9), "leather"), B((9, 13.6, 5), (10.4, 15, 6.4), IR), B((11, 13.6, 5), (12.8, 15.8, 6.8), IR), B((10, 13.6, 9), (11, 14.4, 10), "gold")]
        return els
    block("weigh_table", "Weighmaster's Table", run4(wtable), shape=(0, 0, 1, 16, 13.6, 15))

    # ---- the market reeve's desk, at the office window: a sloped top with ledgers, ink and quills
    def desk(left, right):
        x0, x1 = (0.5 if left else 0), (15.5 if right else 16)
        els = [B((x0, 0, 1), (x1, 11, 2.4), OV), B((x0, 11, 1), (x1, 12.4, 15), OH), B((x0, 12.4, 9), (x1, 14.6, 15), OH)]
        if left:
            els += [B((0.5, 0, 2.4), (2, 11, 15), OV), B((4, 12.4, 3), (10, 13.2, 8), "parchment"), B((11, 12.4, 4), (12.4, 14, 5.4), "iron"), B((11.6, 14, 4.6), (11.8, 18, 4.8), "linen")]
        if right:
            els += [B((14, 0, 2.4), (15.5, 11, 15), OV), B((5, 12.4, 3), (11, 14.2, 7), "leather"), B((5.4, 14.2, 3.4), (10.6, 15, 6.6), "leather")]
        if not left and not right:
            els += [B((3, 12.4, 3), (8, 12.8, 7), "parchment"), B((9, 12.4, 3), (13, 13.4, 6), STAVE)]
        return els
    block("reeve_desk", "Market Reeve's Desk", run4(desk), shape=(0, 0, 1, 16, 14.6, 15))

    block("strongbox", "Strongbox", [[B((2, 0, 4), (14, 8, 13), OH), B((1.6, 7, 3.6), (14.4, 9.4, 13.4), OH), [B((x, 0, 3.8), (x + 1, 9.6, 13.2), IR) for x in (2.6, 7.5, 12.4)],
                                       B((7, 5, 3.4), (9, 7.6, 3.8), "gold")]], shape=(1.6, 0, 3.6, 14.4, 9.6, 13.4))
    block("stool", "Stool", [[rnd(7, 8.4, 4, OH), [B((x - 0.6, 0, z - 0.6), (x + 0.6, 7, z + 0.6), OV) for x, z in ((5, 6), (11, 6), (8, 11.4))]]], shape=(4, 0, 4, 12, 8.4, 12))

    # ---- the tavern: its counter with tankards, kegs on cradles, the grill
    def tcounter(left, right):
        x0, x1 = (0.5 if left else 0), (15.5 if right else 16)
        els = [B((x0, 0, 1), (x1, 13, 2.5), "walnut"), B((x0, 13, 0.4), (x1, 14.6, 15.6), "walnut"), B((x0, 0, 2.5), (x1, 1, 15), OH), B((x0, 3, 1), (x1, 3.6, 0.6), IR)]
        for at, on in ((0.5, left), (14, right)):
            if on:
                els.append(B((at, 0, 1), (at + 1.5, 13, 15), "walnut"))
        mugs = [(4, 6), (10.5, 5)] if left or right else [(6, 8)]
        for cx, cz in mugs:
            els += [rnd(14.6, 18, 1.4, STAVE, cx, cz), rnd(17.6, 18, 1.2, "linen", cx, cz), B((cx + 1.2, 15.4, cz - 0.3), (cx + 2.2, 17.4, cz + 0.3), IR)]
        if not left and not right:
            els += [rnd(14.6, 19, 1.8, "stone", 11, 6), B((10.4, 19, 5.4), (11.6, 19.8, 6.6), "stone")]
        return els
    block("tavern_counter", "Tavern Counter", run4(tcounter), shape=(0, 0, 0, 16, 14.6, 16))

    def keg(cy, r=5.4):
        return [disc(8, cy, 2, 14, r, STAVE), disc(8, cy, 1.6, 2, r - 0.6, "oak"), disc(8, cy, 3.4, 4.2, r + 0.15, IR), disc(8, cy, 11.8, 12.6, r + 0.15, IR),
                B((7.4, cy - 1, 0.4), (8.6, cy, 1.6), "gold"), B((7.6, cy - 2, 0.2), (8.4, cy - 1, 0.8), "gold")]
    block("keg_rack", "Ale Kegs on a Cradle", [[B((2, 0, 3), (14, 2.4, 5), OH), B((2, 0, 11), (14, 2.4, 13), OH), B((1.4, 0, 2), (3, 4, 14), OH), B((13, 0, 2), (14.6, 4, 14), OH)] + keg(7.6)],
          shape=(1.4, 0, 1.4, 14.6, 13.4, 14.6))
    block("grill", "Tavern Grill", [[B((1, 0, 2), (15, 9, 14), STONE), B((2, 9, 3), (14, 9.4, 13), "market_ember", shade=False), [B((2, 10, z), (14, 10.4, z + 0.4), IR) for z in (4, 6, 8, 10, 12)],
                                      B((1, 9, 2), (15, 10.6, 3), STONE), B((1, 9, 13), (15, 10.6, 14), STONE), B((3.4, 10.4, 5), (12, 11.4, 6.2), MEAT), B((4, 10.4, 8.6), (11, 11.4, 9.8), MEAT),
                                      B((2, 2, 1.6), (14, 6, 2), "soot")]], shape=(1, 0, 2, 15, 11.4, 14), light=10)

    def trestle(left, right):
        x0, x1 = (0.5 if left else 0), (15.5 if right else 16)
        els = [B((x0, 12, 1.5), (x1, 13.4, 14.5), OH), B((x0, 6, 7.4), (x1, 7, 8.6), OH)]
        for at, on in ((1.2, left), (13.6, right)):
            if on:
                els += [B((at, 0, 3.4), (at + 1.2, 12, 4.6), OV, rot=("x", -22.5, (at, 12, 4))), B((at, 0, 11.4), (at + 1.2, 12, 12.6), OV, rot=("x", 22.5, (at, 12, 12)))]
        if left:
            els += [rnd(13.4, 16.6, 1.3, STAVE, 4, 5), rnd(13.4, 14.4, 2.4, "stone", 9, 10)]
        elif right:
            els += [rnd(13.4, 16.6, 1.3, STAVE, 11, 11), bit((3, 13.4, 4), (7, 15, 7), 0)]
        else:
            els += [rnd(13.4, 14.4, 2.4, "stone", 6, 5), rnd(13.4, 16.6, 1.3, STAVE, 10, 11)]
        return els
    block("trestle", "Tavern Trestle Table", run4(trestle), shape=(0, 0, 1.5, 16, 13.4, 14.5))

    # ---- the market cart, two cells long (front with the shafts, back), loaded with barrels or with sacks
    def cart(load):
        els = [B((1.5, 8, 2), (14.5, 9.4, 30), OH), B((1, 9.4, 2), (2, 14, 30), OH), B((14, 9.4, 2), (15, 14, 30), OH), B((2, 9.4, 29), (14, 14, 30), OH), B((2, 9.4, 2), (14, 13, 3), OH),
               B((5, 7, 6), (11, 8, 26), OH)]
        for x0 in (-0.4, 15.0):   # the wheels on their axle, under the bed's middle
            els += [B((x0, 0.8, 9.6), (x0 + 1.4, 13.2, 22.4), "street_oak_v", rot=("x", 45, (x0, 7, 16))), B((x0, 0.8, 9.6), (x0 + 1.4, 13.2, 22.4), "street_oak_v"),
                    B((x0 + 0.2, 6, 15), (x0 + 1.2, 8, 17), IR)]
        els += [B((0, 6.4, 15.4), (16, 7.4, 16.6), IR)]
        for x in (3, 12):   # the shafts, resting on a prop
            els += [B((x, 7.6, -14), (x + 1.2, 8.8, 4), OH), B((x, 0, -12), (x + 1.2, 7.6, -10.8), OV)]
        if load == 0:
            for cz in (8, 15, 22):
                els += [rnd(9.4, 17, 3.2, STAVE, 5.5, cz + 2), rnd(12.6, 13.2, 3.3, IR, 5.5, cz + 2)] if cz != 15 else [rnd(9.4, 17, 3.2, STAVE, 10.5, cz)]
            els += [rnd(9.4, 17, 3.2, STAVE, 10.5, 24)]
        else:
            els += [B((2.5, 9.4, 4), (8, 13.4, 14), "linen"), B((8.4, 9.4, 5), (13.5, 13, 15), "linen"), B((3, 9.4, 16), (13, 13.6, 27), "straw"), B((4, 13.4, 6), (11, 16.4, 12), "linen")]
        return split(els, 2)
    block("cart", "Market Cart", cart(0) + cart(1), shape=(0, 0, 0, 16, 14, 16))

    block("sack_barrow", "Sack Barrow", [[B((5, 0, 9), (6, 16, 10), OV, rot=("x", -22.5, (8, 0, 10))), B((10, 0, 9), (11, 16, 10), OV, rot=("x", -22.5, (8, 0, 10))),
                                          disc(3.6, 2.4, 9, 10.4, 2.4, OH)[0], disc(12.4, 2.4, 9, 10.4, 2.4, OH)[0], B((4.4, 0.6, 7), (11.6, 1.4, 10), IR),
                                          B((5.4, 1.4, 5.4), (10.6, 9.8, 9.6), "linen", rot=("x", -22.5, (8, 1.4, 9.6)))]], shape=(3, 0, 3, 13, 14, 12))

    # ---- the pent hood over a side door outside: boards out from the wall on two brackets
    def awning(left, right):
        slope = ("x", 22.5, (8, 8, 8))
        els = [B((0, 7.4, 1), (16, 8.4, 17), BOARD, rot=slope), B((0, 3.6, -0.6), (16, 6.6, 0.2), FASCIA, faces=NS + UD)]
        for at, on in ((1, left), (14, right)):
            if on:
                els += [B((at, 0, 13.6), (at + 1, 8, 16), OH), B((at, 4, 3), (at + 1, 5.2, 16), OH, rot=("x", -22.5, (at, 4.6, 16)))]
        return els
    block("wall_awning", "Pent Hood", run4(awning), shape=(0, 4, 0, 16, 12, 16), collide=False)

    block("hay_rack", "Hay Rack", [[B((0.5, 4, 13), (15.5, 5.4, 16), OH), B((0.5, 14, 6), (15.5, 15.4, 7.4), OH), [B((x, 5, 7), (x + 0.8, 14.6, 8), OV, rot=("x", -22.5, (x, 5, 14))) for x in (1.5, 4.5, 7.5, 10.5, 13.5)],
                                    B((1.5, 5.4, 9), (14.5, 12, 15.6), "straw"), B((0.5, 0, 14), (1.5, 5, 16), OH), B((14.5, 0, 14), (15.5, 5, 16), OH)]], shape=(0, 0, 6, 16, 15.4, 16))

    # ---- the market clock: seven blocks across on the gables, set out from five by five cells, each drawing its fifth of the
    # face (a cell's share reaches past its own edges); the gilt hands on the middle one
    def dial(r, p):
        x0, y0 = -16 + 6.4 * p, -16 + 6.4 * r
        els = [B((x0, y0, 15), (x0 + 22.4, y0 + 22.4, 16), f"market_dial_{r}{p}", faces=("north",), uv={"north": (0, 0, 16, 16)})]
        if (r, p) == (2, 2):
            els += [B((6.8, 6.8, 13.4), (9.2, 9.2, 15), "gold"), B((7.4, 8, 14), (8.6, 30, 14.6), "gold"),                    # the boss, the minute hand at twelve
                    B((7.3, 8, 13.6), (8.7, 22, 14.2), "market_bronze", rot=("z", -45, (8, 8, 14)))]                         # the hour hand toward two
        return els
    cells = [dial(r, p) for r in range(5) for p in range(5)]
    for i in range(7):
        block(f"clock_{i}", f"Market Clock ({i + 1} of 7)", cells[4 * i:4 * i + 4], shape=(0, 0, 15, 16, 16, 16), collide=False)

    # ---- the bell in the gable's bell-cote: a bronze bell on a yoke hung from the cote's head
    bell = [B((1, 13.4, 7), (15, 16, 9), OH), [B((x, 10, 7.2), (x + 1, 13.4, 8.8), IR) for x in (5, 10)],
            sq(9.2, 10.4, 1.6, "market_bronze"), sq(6.6, 9.2, 2.8, "market_bronze"), sq(3.4, 6.6, 3.6, "market_bronze"), sq(2.2, 3.4, 4.4, "market_bronze"),
            sq(0.6, 2.2, 0.6, IR)]
    block("bell", "Market Bell", [bell], shape=(3.6, 0, 3.6, 12.4, 16, 12.4), collide=False)

    # ---- the hoist on the loading dock, three cells: a post on a stone, a jib out to the front on a brace, the pulley, a rope with a sack on it
    hoist = [[sq(0, 2, 3.2, STONE), sq(2, 16, 1.4, OV)],
             [sq(0, 16, 1.4, OV), B((7.85, 4, -12.15), (8.15, 16, -11.85), ROPE), B((5.6, 1, -14.4), (10.4, 6, -9.6), "linen"), B((7.6, 6, -12.4), (8.4, 6.6, -11.6), ROPE)],
             [sq(0, 16, 1.4, OV), sq(15, 16, 1.8, OH), B((7, 12, -16), (9, 13.6, 9.4), OH), B((7.2, 1, -2), (8.8, 2.4, 12), OH, rot=("x", -45, (8, 1.7, 7))),
              B((7.4, 9.6, -13), (8.6, 12, -11), IR), B((7.85, 0, -12.15), (8.15, 9.6, -11.85), ROPE)]]
    block("hoist", "Loading Hoist", hoist, shape=(6, 0, 6, 10, 16, 10))

    # ---- the wagon, three cells long: the pole and fore carriage with its wheels, the bed loaded under a canvas tilt, the back wheels
    def wagon():
        parts = [[], [], []]

        def W(lo, hi, mat, rot=None):
            """A box of the whole wagon (z 0 at the front of its first cell), kept in the cell its middle lies in."""
            i = max(0, min(2, int(((lo[2] + hi[2]) / 2) // 16)))
            sh = lambda p: (p[0], p[1], p[2] - 16 * i)
            parts[i].append(B(sh(lo), sh(hi), mat, **({"rot": (rot[0], rot[1], sh(rot[2]))} if rot else {})))
        W((1.5, 9, 4), (14.5, 10.4, 46), OH)
        for x0, x1 in ((1, 2), (14, 15)):
            W((x0, 10.4, 4), (x1, 15, 25), OH)
            W((x0, 10.4, 25), (x1, 15, 46), OH)
        W((2, 10.4, 45), (14, 15, 46), OH)
        W((2, 10.4, 4), (14, 15, 5), OH)
        W((7.2, 7.6, -16), (8.8, 9, 6), OH)
        W((5, 8, 6), (11, 9, 44), OH)
        W((7.4, 0, -14), (8.6, 7.6, -12.8), OV)
        for zc in (12, 38):
            for x0 in (-0.6, 15.2):
                W((x0, 0.5, zc - 6.2), (x0 + 1.4, 12.9, zc + 6.2), "street_oak_v", ("x", 45, (x0, 6.7, zc)))
                W((x0, 0.5, zc - 6.2), (x0 + 1.4, 12.9, zc + 6.2), "street_oak_v")
                W((x0 + 0.2, 5.7, zc - 1), (x0 + 1.2, 7.7, zc + 1), IR)
            W((0, 6.2, zc - 0.6), (16, 7.2, zc + 0.6), IR)
        for cx in (5, 11):
            for e in rnd(10.4, 18, 3, STAVE, cx, 10):
                parts[0].append(e)
        W((2.5, 10.4, 15), (8, 14.4, 25), "linen")
        W((8.4, 10.4, 15), (13.5, 14, 25), "linen")
        for z in (27, 33, 39, 44):   # the tilt's hoops and canvas over the back of the bed
            W((1, 15, z), (15, 15.6, z + 0.6), OV)
        for z0, z1 in ((26.5, 36), (36, 45)):
            W((1, 15, z0), (1.6, 24, z1), "market_canvas")
            W((14.4, 15, z0), (15, 24, z1), "market_canvas")
            W((1, 24, z0), (15, 24.6, z1), "market_canvas")
        return parts
    block("wagon", "Market Wagon", wagon(), shape=(0, 0, 0, 16, 15, 16))
