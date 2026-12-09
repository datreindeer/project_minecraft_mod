"""The inns' own pieces (docs/capital-plan.md, "Inns: bygget"): the four hanging signs (the Salt Anchor's anchor, the Coach
and Horses' wheel and horn, the Crossed Swords' blades over a horseshoe, the Golden Pear's pear), the shelf of bottles
behind a bar, the high-backed settle by a hearth, a card table with its game laid out, a stable's stall partition, the
Salt Anchor's ship things on the wall (an anchor, a ship's wheel) and the slate of the day's fare chalked up.

Everything faces north (front to z = 0, its back against a wall at z = 16); a run has part 0 single, 1 west end, 2 middle,
3 east end."""
import math

from castle_furniture_arcane import _tex
from castle_furniture_hall import flat
from castle_furniture_keep import split

NS, WE, UD = ("north", "south"), ("west", "east"), ("up", "down")
SIDES = NS + WE
GOLD, CREAM, IRONC = (214, 170, 66), (226, 212, 176), (70, 72, 80)
GROUNDS = ((40, 64, 92), (118, 34, 36), (44, 46, 52), (46, 86, 52))   # each board's paint: harbour blue, coach red, black, garden green


# ---------------------------------------------------------------- the signs' motifs: (u, v) in -7.5..7.5, v up

def _m_anchor(u, v):
    if abs(u) < 0.8 and -5 < v < 4.5:                       # the shank
        return GOLD
    if abs(v - 3.2) < 0.7 and abs(u) < 3.6:                 # the stock
        return CREAM
    if 0.6 < math.hypot(u, v - 5.4) < 1.6:                  # the ring
        return CREAM
    d = math.hypot(u, v + 1.5)
    if 3.8 < d < 5.0 and v < -2.0:                          # the arms
        return GOLD
    if v < -2 and (abs(u - 4.6) < 1.2 or abs(u + 4.6) < 1.2) and -3.4 < v < -1.4:   # the flukes
        return GOLD
    return None


def _m_coach(u, v):
    d = math.hypot(u + 1.2, v + 0.8)
    if 4.2 < d < 5.4:                                       # the wheel's rim
        return GOLD
    if d < 1.2:
        return GOLD
    a = math.atan2(v + 0.8, u + 1.2)
    if d < 4.4 and abs((a * 3 / math.pi) % 1 - 0.5) > 0.4:   # six spokes
        return (200, 150, 60)
    if 4.5 < u < 6.8 and 1.5 < v < 6.5 and abs((u - 4.5) * 2.2 - (v - 1.5)) < 1.6:   # the post horn's bell up by the rim
        return CREAM
    return None


def _m_swords(u, v):
    for s in (1, -1):
        w = u * s
        t = (w + v) / math.sqrt(2)          # along the blade
        n = (w - v) / math.sqrt(2)          # across it
        if -6 < t < 5.6 and abs(n) < 0.7:
            return (206, 210, 220) if t > -3.6 else (120, 84, 50)
        if abs(t + 3.6) < 0.5 and abs(n) < 2.2:
            return GOLD
    d = math.hypot(u, v + 4.4)
    if 1.8 < d < 3.0 and v < -3.0:          # the horseshoe under the hilts, open upward
        return IRONC if v > -3.6 or (int(u * 2) % 3) else (150, 150, 160)
    return None


def _m_pear(u, v):
    w = 2.6 + 1.4 * max(0.0, min(1.0, (-v + 2) / 6))   # broad below, narrow at the neck
    if (u / w) ** 2 + ((v + 1.4) / 5) ** 2 < 1:
        return (236, 196, 74) if u < 0.8 or (u + v) % 3 > 1 else (196, 150, 46)
    if abs(u - 0.3) < 0.5 and 3.4 < v < 5.8:          # the stalk
        return (96, 64, 40)
    if ((u - 2.2) / 2.0) ** 2 + ((v - 5.2) / 0.9) ** 2 < 1:   # a leaf
        return (80, 140, 60)
    return None


def _sign(i, mark):
    ground = GROUNDS[i]

    def fn(x, y, r):
        if x in (0, 15) or y in (0, 15):
            return (52, 40, 30)
        if x in (1, 14) or y in (1, 14):
            return GOLD
        return mark(x - 7.5, 7.5 - y) or ground
    return fn


def _slate(x, y, r):
    """A slate with the fare chalked up: a frame, a heading, lines of dishes and prices."""
    if x in (0, 15) or y in (0, 15):
        return (120, 84, 50)
    if y == 2 and 3 <= x <= 12:
        return (232, 228, 214)
    if y in (5, 7, 9, 11, 13) and (2 <= x <= 9 and (x * 7 + y) % 5 or 11 <= x <= 13):
        return (210, 208, 198)
    return (46, 50, 52) if (x + y) % 5 else (56, 60, 62)


def _cards(x, y, r):
    """The baize: green felt, worn paler in the middle."""
    d = abs(x - 7.5) + abs(y - 7.5)
    return (52, 104, 62) if d > 6 else (64, 120, 72)


def _card(x, y, r):
    if x in (0, 15) or y in (0, 15):
        return (196, 186, 160)
    return (160, 36, 36) if 5 <= x <= 10 and 5 <= y <= 10 and (x + y) % 2 else (236, 230, 214)


def _textures():
    t = {"inn_slate": _tex(_slate, 1700, 3), "inn_baize": _tex(_cards, 1701, 4), "inn_card": _tex(_card, 1702, 2),
         "inn_bottle_green": _tex(lambda x, y, r: (44, 92, 52) if x % 4 else (78, 132, 86), 1703, 5),
         "inn_bottle_brown": _tex(lambda x, y, r: (96, 58, 30) if x % 4 else (140, 92, 52), 1704, 5),
         "inn_stoneware": _tex(lambda x, y, r: (202, 190, 164) if y % 6 else (120, 96, 66), 1705, 4),
         "inn_pewter": _tex(lambda x, y, r: (150, 154, 158) if (x + y) % 5 else (186, 190, 194), 1706, 4)}
    for i, m in enumerate((_m_anchor, _m_coach, _m_swords, _m_pear)):
        t[f"inn_sign_{i}"] = _tex(_sign(i, m), 1710 + i, 2)
    return t


# ---------------------------------------------------------------- the pieces

def register(F):
    F.mats.update(_textures())
    OH, OV, IR = "street_oak_h", "street_oak_v", "street_iron"
    W = "walnut"
    B = F.box

    def block(bid, name, parts, **kw):
        F.block("castle_inn_" + bid, name, [flat(p) for p in parts], **kw)

    def sq(y0, y1, r, mat, cx=8, cz=8, **kw):
        return B((cx - r, y0, cz - r), (cx + r, y1, cz + r), mat, **kw)

    def bottle(cx, cz, y, mat, h=4.6, r=0.9):
        return [sq(y, y + h, r, mat, cx, cz), sq(y + h, y + h + 1.6, r * 0.45, mat, cx, cz), sq(y + h + 1.6, y + h + 2.0, r * 0.5, "cork" if "cork" in F.mats else OV, cx, cz)]

    def jug(cx, cz, y, h=4.0, r=1.5):
        return [sq(y, y + h, r, "inn_stoneware", cx, cz), sq(y + h, y + h + 0.8, r * 0.6, "inn_stoneware", cx, cz), B((cx + r, y + 1, cz - 0.3), (cx + r + 0.8, y + h - 0.6, cz + 0.3), "inn_stoneware")]

    def tankard(cx, cz, y):
        return [sq(y, y + 2.4, 0.9, "inn_pewter", cx, cz), B((cx + 0.9, y + 0.6, cz - 0.2), (cx + 1.5, y + 2, cz + 0.2), "inn_pewter")]

    # ---- the hanging signs: a wrought-iron bracket out of the upper wall with a scroll under it, the board (larger than a
    # cell) hung square to the front on two rings below it, painted both sides with the inn's mark
    def sign(i):
        tex = f"inn_sign_{i}"
        return [B((7.4, 14.0, -14), (8.6, 15.2, 16), IR), B((7, 9, 15), (9, 16, 16), IR), B((7.6, 6, 6), (8.4, 14, 16), IR, rot=("x", 45, (8, 14, 16))),
                B((7.6, 11.6, 4), (8.4, 12.4, 12), IR), sq(15.2, 16.4, 1.0, "gold", 8, -14),
                [B((7.8, 11.0, z - 0.2), (8.2, 14.0, z + 0.2), IR) for z in (-10.4, 7.4)],
                B((7.4, -9, -11.6), (8.6, 11, 9), W, faces=NS + UD), B((7.4, -9, -11.6), (7.4, 11, 9), tex, faces=("west",), uv={"west": (0, 0, 16, 16)}),
                B((8.6, -9, -11.6), (8.6, 11, 9), tex, faces=("east",), uv={"east": (0, 0, 16, 16)}), B((7.1, 10.6, -12), (8.9, 11.4, 9.4), OH),
                B((7.1, -9.4, -12), (8.9, -8.8, 9.4), OH)]
    block("sign", "Inn Sign (Anchor, Coach Wheel, Crossed Swords, Golden Pear)", [sign(i) for i in range(4)], shape=(7, 0, -12, 9, 16, 16), collide=False)

    # ---- a window box under a casement: a planked box on two iron brackets, flowers in it (two plantings)
    def wbox(cols):
        els = [B((0.5, 9, 10.5), (15.5, 13, 16), OH), B((0.3, 12.6, 10.3), (15.7, 13.4, 16), OV), B((0.6, 12.4, 10.6), (15.4, 12.43, 15.4), "street_earth", faces=("up",))]
        els += [B((x, 4, 15), (x + 1, 9, 16), IR) for x in (3, 12)] + [B((x, 5.4, 12.6), (x + 1, 6.4, 16), IR) for x in (3, 12)]
        els += [B((1, 12.4, 11.4), (15, 14, 15), "street_leaves")]
        els += [F.cross((x, 12.4, 13.2), 7, 7, cols[k % len(cols)]) for k, x in enumerate((2.6, 5.4, 8.2, 11, 13.6))]
        return els
    block("window_box", "Window Box", [wbox(("street_flowers_red", "street_flowers_yellow")), wbox(("street_flowers_blue", "street_flowers_red"))], shape=(0.5, 4, 10.3, 15.5, 16, 16), collide=False)

    # ---- the bottle shelf behind a bar, two cells high: a dresser of oak, its back boarded, five shelves of bottles,
    # stoneware jugs and pewter tankards, a cornice on top
    sh = [B((0.5, 0, 9), (1.8, 30, 16), OV), B((14.2, 0, 9), (15.5, 30, 16), OV), B((0.5, 0, 15), (15.5, 30, 16), W),
          B((0.3, 30, 8.4), (15.7, 31.4, 16), OH), B((0, 31.4, 8), (16, 32, 16), OH), B((0.5, 0, 9), (15.5, 2, 9.6), OH)]
    for y in (2, 8, 14, 20, 26):
        sh += [B((0.5, y - 0.8, 9), (15.5, y, 15), OH)]
    sh += bottle(3, 12, 2, "inn_bottle_green") + bottle(5, 12.4, 2, "inn_bottle_brown") + jug(9, 12, 2) + bottle(12.6, 12, 2, "inn_bottle_green", 4, 0.8)
    sh += tankard(3, 11.4, 8) + tankard(5.6, 11.4, 8) + tankard(8.2, 11.4, 8) + jug(12, 12, 8, 4.4, 1.6)
    sh += bottle(3.4, 12, 14, "inn_bottle_brown", 4.2) + bottle(6, 12, 14, "inn_bottle_brown", 4.2) + bottle(8.6, 12, 14, "inn_bottle_green", 4.2) + bottle(11.2, 12, 14, "inn_bottle_brown", 4.2)
    sh += jug(4, 12, 20, 3.6, 1.4) + bottle(8, 12.4, 20, "inn_bottle_green") + bottle(10.4, 12, 20, "inn_bottle_green") + bottle(12.6, 12.4, 20, "inn_bottle_brown")
    sh += [B((2.4, 26, 10.6), (6.6, 29, 14.4), "street_stave"), B((2.2, 26.6, 10.4), (6.8, 27.2, 14.6), IR), B((8, 26, 11), (13.6, 27.6, 14.4), "linen")]
    block("bottle_shelf", "Bottle Shelf", split(sh, 1), shape=(0.5, 0, 9, 15.5, 16, 16))

    # ---- the settle: a high-backed oak bench by the fire, its back boarded and panelled, arms at the ends, a cushion
    def settle(left, right):
        x0, x1 = (1 if left else 0), (15 if right else 16)
        els = [B((x0, 6, 4), (x1, 7.4, 14), OH), B((x0, 0, 13), (x1, 26, 15.6), W), B((x0, 25, 12.4), (x1, 26.6, 16), OH),
               B((x0, 7.4, 4.4), (x1, 8.4, 13.4), "velvet_red"), B((x0, 0, 4.4), (x1, 6, 5.4), W)]
        els += [B((x, 9, 15.6), (x + 0.6, 24, 15.8), OH) for x in (4, 8, 12) if x0 < x < x1]
        for at, on in ((1, left), (13.6, right)):
            if on:
                els += [B((at, 0, 4), (at + 1.4, 12, 14), W), B((at - 0.2, 12, 3.6), (at + 1.6, 13, 14), OH)]
        return els
    block("settle", "Settle", [settle(True, True), settle(True, False), settle(False, False), settle(False, True)], shape=(0, 0, 4, 16, 16, 16))

    # ---- the card table: a round top covered in baize on a turned pedestal, cards dealt, a pile of coins, a candle
    ct = [sq(0, 1.2, 4.4, W), sq(1.2, 2.4, 3.0, W), sq(2.4, 11, 1.2, W), sq(11, 12, 6.6, W), sq(11, 12, 6.6, W, rot=("y", 45, (8, 11, 8))),
          sq(12, 12.2, 6.0, "inn_baize"), sq(12, 12.2, 6.0, "inn_baize", rot=("y", 45, (8, 12, 8)))]
    for cx, cz, a in ((5, 6, 22.5), (11, 7, -22.5), (8, 11, 0), (9.6, 5, 45)):
        ct += [B((cx - 1.0, 12.2, cz - 1.4), (cx + 1.0, 12.4, cz + 1.4), "inn_card", rot=("y", a, (cx, 12.2, cz)) if a else None)]
    ct += [sq(12.2, 12.8, 0.7, "gold", 5.6, 10.4), sq(12.8, 13.3, 0.6, "gold", 5.8, 10.2), sq(12.2, 12.8, 0.7, "gold", 11, 10.8),
           sq(12.2, 13.0, 0.9, "inn_pewter", 11.4, 4.6), sq(13.0, 16, 0.4, "wax" if "wax" in F.mats else "linen", 11.4, 4.6)]
    block("card_table", "Card Table", [ct], shape=(1.4, 0, 1.4, 14.6, 12.2, 14.6))

    # ---- the stall partition: a stout post at the manger end, planked boards to shoulder height, a rail on top
    block("stall", "Stall Partition", [[B((7, 0, 0), (9, 14, 16), OH), B((6.6, 14, 0), (9.4, 15.2, 16), OV), B((6.8, 0, 0), (9.2, 16, 2), OV), B((6.8, 0, 14), (9.2, 16, 16), OV)]
                                       + [B((6.9, y, 0), (9.1, y + 0.3, 16), W) for y in (3.4, 7, 10.6)]],
          shape=(6.6, 0, 0, 9.4, 15.2, 16))

    # ---- the Salt Anchor's ship things on the wall (no collision): a black iron anchor on two hooks, a ship's wheel
    def arm(s):
        return B((min(8, 8 + s * 6), 2.6, 14.6), (max(8, 8 + s * 6), 3.8, 15.6), IR, rot=("z", s * 22.5, (8, 3.2, 15)))
    anchor = [B((7.4, 2.4, 14.6), (8.6, 13.6, 15.6), IR), B((3.4, 11, 14.4), (12.6, 12.2, 15.6), OH), sq(13.6, 15.4, 0.9, IR, 8, 15), arm(1), arm(-1),
              B((1.6, 4.2, 14.4), (4, 6.4, 15.6), IR), B((12, 4.2, 14.4), (14.4, 6.4, 15.6), IR), B((2.6, 11.6, 15.6), (3.4, 12.4, 16), IR), B((12.6, 11.6, 15.6), (13.4, 12.4, 16), IR)]
    wheel, R = [], 6.0
    for ang in (0, 45, -45):   # spokes through the hub, their handles out past the rim; the upright one below
        wheel += [B((8 - R - 1.6, 7.5, 14.6), (8 + R + 1.6, 8.5, 15.4), W, rot=("z", ang, (8, 8, 15)) if ang else None)]
    wheel += [B((7.5, 8 - R - 1.6, 14.6), (8.5, 8 + R + 1.6, 15.4), W)]
    half = R * math.tan(math.radians(22.5))
    for k in range(8):   # the rim: eight felloes round an octagon
        a = math.radians(k * 45)
        cx, cy = 8 + R * math.cos(a), 8 + R * math.sin(a)
        tang = (k * 45 + 90) % 180
        if tang == 90:
            wheel += [B((cx - 0.6, cy - half, 14.4), (cx + 0.6, cy + half, 15.6), OH)]
        elif tang == 0:
            wheel += [B((cx - half, cy - 0.6, 14.4), (cx + half, cy + 0.6, 15.6), OH)]
        else:
            wheel += [B((cx - half, cy - 0.6, 14.4), (cx + half, cy + 0.6, 15.6), OH, rot=("z", 45 if tang == 45 else -45, (cx, cy, 15)))]
    wheel += [sq(7, 9, 1.4, IR, 8, 15)]
    block("anchor", "Ship Things (Anchor, Ship's Wheel)", [anchor, wheel], shape=(1, 1, 14.4, 15, 15.4, 16), collide=False)

    # ---- the slate of the day's fare, chalked up in a frame on its nail (no collision)
    block("slate", "Fare Slate", [[B((2, 2, 15), (14, 14, 16), W, faces=("south",) + WE + UD), B((2, 2, 15), (14, 14, 15), "inn_slate", faces=("north",), uv={"north": (0, 0, 16, 16)}),
                                   B((7.5, 14, 15.4), (8.5, 15.4, 16), IR), B((3, 1.4, 14.6), (13, 2, 15.6), OH)]],
          shape=(2, 2, 15, 14, 14, 16), collide=False)
