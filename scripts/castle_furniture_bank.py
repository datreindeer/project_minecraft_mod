"""The Bank's own pieces (docs/capital-plan.md, "Bank: bygget"): the banking hall's counter with its brass grille and
clerks' windows, the money-changers' tables with scales and piles of the world's coins (copper, silver, gold), benches,
the exchange-rate board, desks, the director's desk and chair, ledger shelves, the coin cabinet, bronze lamps, the open
bronze doors, the pediment's coin and scales and its swags, urns and balustrades, the round vault door (frame and open
leaf, true curves in slices), coin chests, stacked bars, strongboxes, safe-deposit walls, the strongbox cart, the
guards' halberd rack and desk, the boardroom table and the stair rail. Walnut, bronze and brass, green baize, oxblood
leather, granite and marble. No city blue.

Everything faces north (front to z = 0, back to z = 16); a run east-west has part 0 single, 1 west end, 2 middle, 3 east
end. Pieces over several cells (the device, the vault door) are drawn whole on a canvas and cut into cells, cell (c, r)
column c from the model's west, row r from the bottom."""
import math

from castle_furniture_arcane import _tex
from castle_furniture_hall import flat
from castle_furniture_keep import split

NS, WE, UD = ("north", "south"), ("west", "east"), ("up", "down")
SIDES = NS + WE
COPPER = ((200, 122, 72), (154, 85, 48), (234, 166, 118), (110, 58, 31))
SILVER = ((195, 202, 207), (141, 149, 155), (238, 242, 244), (100, 106, 112))
GOLD = ((230, 187, 58), (184, 138, 28), (251, 229, 138), (138, 98, 18))


# ---------------------------------------------------------------- textures

def _metal(base, dark, light):
    def fn(x, y, r):
        t = (math.sin(x * 0.7 + y * 0.3) + math.sin(y * 0.9 - x * 0.2)) * 0.5
        return light if t > 0.75 else dark if t < -0.8 else base
    return fn


def _cloth(base, dark, light):
    def fn(x, y, r):
        return light if (x + 2 * y) % 7 == 0 else dark if (2 * x + y) % 9 == 0 else base
    return fn


def _coin_edge(pal):
    """Coins stacked: a fine line between each, milled edges catching light."""
    def fn(x, y, r):
        if y % 2 == 1:
            return pal[3]
        return pal[2] if x % 3 == 0 else pal[0] if x % 3 == 1 else pal[1]
    return fn


def _coin_face(pal):
    """A coin's face from above: a rim, a field, a head in the middle."""
    def fn(x, y, r):
        d = math.hypot(x - 7.5, y - 7.5)
        if d > 7.6:
            return pal[1]
        if d > 6.2:
            return pal[2] if (x + y) % 2 else pal[0]
        if d < 3.4 and abs(x - 7 + (y - 7) * 0.3) < 2.4:
            return pal[2]
        return pal[0] if (x * 3 + y) % 5 else pal[1]
    return fn


def _heap(pal):
    """Loose coins heaped: overlapping discs of the metal, rims lit."""
    def fn(x, y, r):
        k = (x * 7 + y * 11) % 13
        return pal[2] if k < 2 else pal[1] if k > 10 else pal[0] if (x + y) % 3 else pal[3]
    return fn


def _marble(x, y, r):
    v = abs(math.sin(x * 0.45 + y * 0.8) + math.sin(y * 0.3 - x * 0.6))
    return (190, 188, 182) if v < 0.12 else (234, 232, 226) if (x + y) % 5 else (224, 222, 216)


def _granite(pal):
    def fn(x, y, r):
        k = r.random()
        return pal[2] if k < 0.08 else pal[3] if k > 0.94 else pal[0] if (x * 5 + y * 3) % 7 else pal[1]
    return fn


def _ledgers(x, y, r):
    """Tall ledgers on a shelf: bound in red, green and brown, a gilt band near head and foot, a paper label."""
    col = ((116, 34, 30), (40, 70, 48), (92, 58, 34), (60, 40, 30))[(x // 3 + (x // 7)) % 4]
    if x % 3 == 2:
        return (26, 18, 14)
    if y in (2, 13):
        return (214, 176, 84)
    if 5 <= y <= 8 and x % 3 == 0:
        return (226, 214, 184)
    return col


def _rates(part):
    """The exchange-rate board, two blocks: a black board in a gilt line, coin roundels and tally strokes in white."""
    def fn(x, y, r):
        X = x + 16 * part
        if y in (0, 15) or X in (0, 31):
            return (176, 138, 60)
        rows = ((3, COPPER, SILVER), (9, SILVER, GOLD))
        for yc, a, b in rows:
            for xc, pal in ((5, a), (24, b)):
                if math.hypot(X - xc, y - yc - 0.5) < 2.4:
                    return pal[0] if math.hypot(X - xc, y - yc - 0.5) < 1.6 else pal[1]
            if abs(y - yc - 0.5) < 2 and 9 <= X <= 19:
                if X in (10, 11) and abs(y - yc - 0.5) < 1.6:   # "10": a one and a nought
                    return (236, 232, 220) if X == 10 or y in (yc - 1, yc + 2) else (20, 22, 24)
                if X in (14, 15, 16, 17) and y in (yc, yc + 1):   # "="
                    return (236, 232, 220)
        if y == 14 and 4 < X < 27 and X % 2:
            return (120, 124, 120)
        return (20, 22, 24) if (x + y) % 5 else (28, 30, 32)
    return fn


def _leaves(x, y, r):
    k = r.random()
    return (52, 92, 40) if k < 0.4 else (70, 118, 52) if k < 0.75 else (38, 70, 32) if k < 0.93 else (104, 146, 70)


def _textures():
    t = {"bank_bronze": _tex(_metal((152, 112, 56), (96, 68, 32), (212, 170, 98)), 1201, 3),
         "bank_brass": _tex(_metal((212, 172, 84), (150, 110, 40), (250, 226, 150)), 1202, 3),
         "bank_baize": _tex(_cloth((48, 90, 58), (34, 66, 42), (66, 112, 76)), 1203, 3),
         "bank_oxblood": _tex(_cloth((112, 36, 30), (76, 22, 18), (146, 60, 48)), 1204, 3),
         "bank_marble": _tex(_marble, 1205, 2),
         "bank_granite": _tex(_granite(((80, 77, 74), (68, 65, 63), (50, 48, 47), (128, 123, 117))), 1206, 3),
         "bank_silverstone": _tex(_granite(((172, 169, 162), (160, 157, 150), (130, 127, 122), (206, 203, 197))), 1207, 3),
         "bank_ledgers": _tex(_ledgers, 1208, 2), "bank_leaves": _tex(_leaves, 1209, 3),
         "bank_rates_0": _tex(_rates(0), 1210, 1), "bank_rates_1": _tex(_rates(1), 1211, 1)}
    t.update(_cells(_portrait(), "bank_portrait"))
    t.update(_cells(_charter(), "bank_charter"))
    t["bank_embers"] = _tex(_embers, 1303, 2)
    t["bank_rug_0"], t["bank_rug_1"], t["bank_rug_2"] = _tex(_rug(False, False), 1304, 3), _tex(_rug(True, False), 1304, 3), _tex(_rug(False, True), 1304, 3)
    for name, pal in (("copper", COPPER), ("silver", SILVER), ("gold", GOLD)):
        t[f"bank_edge_{name}"] = _tex(_coin_edge(pal), 1220, 2)
        t[f"bank_face_{name}"] = _tex(_coin_face(pal), 1221, 2)
        t[f"bank_heap_{name}"] = _tex(_heap(pal), 1222, 3)
    return t


# ---------------------------------------------------------------- pictures for the hall and the director's rooms (48 x 32, cut in 16 x 16 cells)

def _portrait():
    """The founder at his counting table: a grey-bearded man in a black coat with a white collar and a gold chain of
    office, his hand on a ledger; scales and coins on the table; a dark olive ground with a red curtain at the left."""
    from PIL import Image
    import random as _r
    rng = _r.Random(1301)
    img = Image.new("RGBA", (48, 32))
    px = img.load()
    for y in range(32):
        for x in range(48):
            g = 0.55 + 0.45 * (1 - math.hypot(x - 22, y - 12) / 34)
            c = (int(62 * g), int(58 * g), int(36 * g))
            if x < 9 and (x * 3 + y) % 7 != 0:
                c = (118 - y, 30, 26) if (x + y // 3) % 4 else (90 - y, 22, 20)
            if y >= 22:   # the table, green cloth
                c = (40, 70, 46) if (x + y) % 5 else (52, 86, 58)
            if y == 22:
                c = (28, 48, 32)
            n = rng.randint(-5, 5)
            px[x, y] = tuple(max(0, min(255, v + n)) for v in c) + (255,)
    def put(x, y, c):
        if 0 <= x < 48 and 0 <= y < 32:
            px[x, y] = c + (255,)
    for y in range(9, 23):   # the coat: a broad dark shape, shoulders out
        half = 5 + min(5, (y - 9))
        for x in range(21 - half, 21 + half + 1):
            put(x, y, (18, 18, 22) if (x + y) % 6 else (32, 32, 38))
    for y in range(3, 11):   # the head
        for x in range(17, 26):
            d = ((x - 21) / 4.2) ** 2 + ((y - 6.5) / 4.0) ** 2
            if d <= 1:
                put(x, y, (226, 186, 156) if y < 8 else (200, 160, 132))
    for x in range(17, 26):   # grey hair and beard
        put(x, 3, (176, 172, 166))
        if x not in (17, 25):
            put(x, 2, (160, 156, 150))
    for y in range(8, 12):
        for x in range(18 + (y - 8) // 2, 25 - (y - 8) // 2):
            put(x, y, (200, 198, 192) if (x + y) % 3 else (176, 174, 168))
    put(19, 6, (40, 30, 26)); put(23, 6, (40, 30, 26))
    for x in range(16, 27):   # the white collar
        put(x, 12, (236, 234, 226))
    for i, x in enumerate(range(15, 28)):   # the gold chain hanging in a curve
        put(x, 13 + int(3 * math.sin(i / 12 * math.pi)), GOLD[2] if i % 2 else GOLD[0])
    for y in range(17, 19):
        for x in range(20, 23):
            put(x, y, GOLD[0])
    for y in range(19, 22):   # his hand on the ledger
        for x in range(26, 32):
            put(x, y, (226, 186, 156) if x < 29 else (120, 40, 34))
    for x in range(26, 34):
        put(x, 22, (236, 228, 200))
    for x in range(36, 46):   # the scales and coins on the table
        put(x, 12, GOLD[0])
    for y in range(12, 22):
        put(41, y, GOLD[1])
    for y in range(12, 18):
        put(37, y, GOLD[2]); put(45, y, GOLD[2])
    for x in range(35, 40):
        put(x, 18, GOLD[0])
    for x in range(43, 48):
        put(x, 18, GOLD[0])
    for x, pal in ((34, COPPER), (37, SILVER), (40, GOLD), (44, COPPER)):
        for dx in range(2):
            put(x + dx, 23, pal[0]); put(x + dx, 24, pal[2])
    return img


def _charter():
    """The city's charter to the bank: parchment, a great red-and-gold initial, ruled lines of black-letter, two
    signatures and a red wax seal on a cord at the foot."""
    from PIL import Image
    import random as _r
    rng = _r.Random(1302)
    img = Image.new("RGBA", (48, 32))
    px = img.load()
    for y in range(32):
        for x in range(48):
            e = min(x, 47 - x, y, 31 - y)
            c = (226, 210, 168) if e > 1 else (196, 176, 130)
            n = rng.randint(-6, 6)
            px[x, y] = tuple(max(0, min(255, v + n)) for v in c) + (255,)
    def put(x, y, c):
        px[x, y] = c + (255,)
    for x in range(8, 40):   # the gilt heading
        put(x, 3, GOLD[1] if x % 3 else GOLD[2])
        put(x, 4, GOLD[0])
    for y in range(7, 14):   # the initial
        for x in range(4, 11):
            put(x, y, (150, 36, 30) if (x in (4, 10) or y in (7, 13)) else GOLD[0] if (x + y) % 2 else (176, 48, 38))
    for row in range(7, 25, 2):
        x = 12 if row < 15 else 4
        while x < 44:
            w = rng.randint(2, 5)
            for k in range(w):
                if x + k < 44 and not (row > 21 and 18 <= x + k <= 30):
                    put(x + k, row, (40, 34, 30))
            x += w + 1
    for x in range(6, 16):   # signatures
        put(x, 26 + (x % 3 == 0), (52, 40, 60))
    for x in range(32, 42):
        put(x, 26 + (x % 4 == 1), (52, 40, 60))
    for y in range(22, 31):   # the cord and the seal
        put(23, y, (176, 48, 38)); put(25, y, (150, 36, 30))
    for y in range(25, 31):
        for x in range(20, 29):
            if math.hypot(x - 24, y - 27.5) < 3.6:
                put(x, y, (166, 28, 26) if math.hypot(x - 24, y - 27.5) < 2.6 else (130, 20, 20))
    return img


def _cells(img, prefix):
    """A 48 x 32 picture as cells: name prefix_c_r (column from the left, row from the bottom)."""
    return {f"{prefix}_{c}_{r}": img.crop((c * 16, 16 * (1 - r), c * 16 + 16, 16 * (2 - r))) for c in range(3) for r in range(2)}


def _embers(x, y, r):
    k = r.random()
    return (255, 196, 80) if k < 0.25 else (232, 110, 36) if k < 0.6 else (150, 44, 20) if k < 0.85 else (40, 30, 28)


def _rug(edge, corner):
    """An oxblood rug with a gold-and-cream border and a small lozenge field; the border at the top rows (north) for an edge,
    at the top and the left for a corner."""
    def fn(x, y, r):
        b = min(y, x if corner else 99)
        if edge or corner:
            if b < 1:
                return (70, 20, 18)
            if b < 2:
                return (206, 168, 82)
            if b < 4:
                return (176, 54, 40) if (x + y) % 4 else (226, 214, 180)
            if b < 5:
                return (206, 168, 82)
        d = (abs(x - 7.5) + abs(y - 7.5)) % 8
        return (222, 196, 120) if d < 1 else (122, 36, 30) if (x + 2 * y) % 9 else (100, 28, 24)
    return fn


# ---------------------------------------------------------------- the pieces

def register(F):
    F.mats.update(_textures())
    W, BR, BS, BZ, OX, MB, GR, SS, IR, ST = "walnut", "bank_bronze", "bank_brass", "bank_baize", "bank_oxblood", "bank_marble", "bank_granite", "bank_silverstone", "iron", "steel"
    METALS = ("copper", "silver", "gold")
    B = F.box

    def block(bid, name, parts, **kw):
        F.block("castle_bank_" + bid, name, [flat(p) for p in parts], **kw)

    def sq(y0, y1, r, mat, cx=8, cz=8, **kw):
        return B((cx - r, y0, cz - r), (cx + r, y1, cz + r), mat, **kw)

    def rnd(y0, y1, r, mat, cx=8, cz=8):
        a = r * 0.82
        return [sq(y0, y1, a, mat, cx, cz), sq(y0, y1, a, mat, cx, cz, rot=("y", 45, (cx, y0, cz)))]

    def turned(profile, mat, cx=8, cz=8):
        """A round thing turned to a profile of (y0, y1, r) rings: a baluster, an urn, a post."""
        return [rnd(y0, y1, r, mat, cx, cz) for y0, y1, r in profile]

    def run4(make, **kw):
        return [make(True, True, **kw), make(True, False, **kw), make(False, False, **kw), make(False, True, **kw)]

    def stack(cx, cz, y, h, metal, r=1.3):
        """A pile of coins: the edge striped, the top a coin's face."""
        return [rnd(y, y + h, r, f"bank_edge_{metal}", cx, cz), sq(y + h - 0.01, y + h, r * 0.82, f"bank_face_{metal}", cx, cz)]

    def globe_lamp(cx, y0, cz, r=1.8):
        """A glass globe on a bronze cup, the flame inside."""
        return [rnd(y0, y0 + 0.8, r * 0.7, BR, cx, cz), B((cx - r, y0 + 0.8, cz - r), (cx + r, y0 + 0.8 + 2 * r, cz + r), "street_glass", shade=False),
                rnd(y0 + 0.8 + 2 * r, y0 + 1.3 + 2 * r, r * 0.5, BR, cx, cz), F.cross((cx, y0 + 1.2, cz), 2.0, 2.4, "flame")]

    # ---- the counter: a walnut front of raised panels on a plinth, a white marble top, a shelf of ledgers on the clerks' side
    def counter(left, right):
        x0, x1 = (0.5 if left else 0), (15.5 if right else 16)
        els = [B((x0, 0, 0.6), (x1, 1.6, 2.6), W), B((x0, 1.6, 1.2), (x1, 13, 2.6), W), B((x0, 13, 0.4), (x1, 14, 2.6), W),
               B((x0 - (0.4 if left else 0), 14, 0), (x1 + (0.4 if right else 0), 16, 16), MB), B((x0, 0, 2.6), (x1, 1, 15), W),
               B((x0, 6, 12), (x1, 7, 15.5), W), B((2, 7, 12.4), (5, 12, 15), "bank_ledgers"), B((5.4, 7, 12.6), (7.4, 11, 15), "bank_ledgers"),
               B((10, 7, 12.6), (14, 9, 15), "parchment")]
        for a in (1.5, 9.5):   # two raised fields to a cell, a brass bead round each
            els += [B((a, 3.4, 0.8), (a + 5, 11.4, 1.2), W), B((a, 11.4, 0.9), (a + 5, 11.8, 1.1), BS), B((a, 3, 0.9), (a + 5, 3.4, 1.1), BS)]
        for at, on in ((0.5, left), (14, right)):
            if on:
                els.append(B((at, 0, 0.6), (at + 1.5, 14, 16), W))
        return els
    block("counter", "Bank Counter", run4(counter), shape=(0, 0, 0, 16, 16, 16))

    # ---- the grille on the counter: brass bars between a foot rail and a corniced head rail; part 0 a clerk's window with an arched
    # head, a sill and a name plate; parts 1 and 3 the end posts
    def grille(part):
        els = [B((0, 0, 6.8), (16, 1, 9.2), BS), B((0, 22, 6.4), (16, 23.4, 9.6), BS), B((0, 23.4, 6), (16, 24, 10), BR)]
        bars = [x for x in range(1, 16, 2)]
        if part == 0:
            els += [B((3.4, 0, 2), (12.6, 0.8, 9), MB), B((3.6, 0.8, 7.4), (4.4, 13, 8.6), BS), B((11.6, 0.8, 7.4), (12.4, 13, 8.6), BS),
                    B((6, 18, 7), (10, 20.4, 7.4), BR), B((6.4, 18.4, 6.9), (9.6, 20, 7.0), BS)]
            for i in range(16):   # the window's arched head, a true curve in half-texel slices
                x = 4 + i * 0.5
                y = 13 + math.sqrt(max(0, 16 - (x + 0.25 - 8) ** 2))
                els.append(B((x, y - 0.4, 7.4), (x + 0.5, y + 0.4, 8.6), BS))
            bars = [x for x in bars if x < 4 or x > 12] + [5, 7, 9, 11]
            els += stack(6, 4, 0.8, 1.6, "silver", 1.1) + stack(9.6, 4.6, 0.8, 1.0, "copper", 1.1)
        for x in bars:
            y0 = 13 + math.sqrt(max(0, 16 - (x - 8) ** 2)) if part == 0 and 4 < x < 12 else 1
            els.append(B((x - 0.3, y0, 7.7), (x + 0.3, 22, 8.3), BS))
        if part == 1:
            els += [B((0, 0, 6.4), (1.6, 24.6, 9.6), BR), sq(24.6, 26, 1.0, BS, 0.8, 8)]
        if part == 3:
            els += [B((14.4, 0, 6.4), (16, 24.6, 9.6), BR), sq(24.6, 26, 1.0, BS, 15.2, 8)]
        return els
    block("grille", "Bank Counter Grille", [grille(p) for p in range(4)], shape=(0, 0, 6.4, 16, 16, 9.6))

    # ---- the counter's gate: a low walnut flap swung back against its post, the way through open
    block("counter_gate", "Counter Gate", [[B((0, 0, 0.6), (1.6, 16, 2.6), W), B((1.6, 1, 1.0), (2.8, 13.6, 15), W), B((1.2, 13.6, 0.6), (3.2, 14.6, 15.4), MB),
                                            B((1.8, 5, 0.6), (2.2, 6, 2), BS), B((1.8, 10, 0.6), (2.2, 11, 2), BS)]], shape=(0, 0, 0, 3.2, 16, 15.4), collide=False)

    # ---- the money-changer's table: green baize on walnut, the west end with a balance, the middle with piles of coins, the east end a
    # ledger and an open coin box
    def scales(cx, cz, y):
        return [B((cx - 2, y, cz - 1.4), (cx + 2, y + 0.8, cz + 1.4), W), B((cx - 0.4, y + 0.8, cz - 0.4), (cx + 0.4, y + 8, cz + 0.4), BS),
                B((cx - 5, y + 7.4, cz - 0.3), (cx + 5, y + 8, cz + 0.3), BS), sq(y + 8, y + 9, 0.6, BS, cx, cz)] + \
            [e for d in (-4.4, 4.4) for e in (B((cx + d - 0.1, y + 3, cz - 0.1), (cx + d + 0.1, y + 7.4, cz + 0.1), BS), rnd(y + 2.4, y + 3, 1.8, BS, cx + d, cz))]

    def ctable(left, right):
        x0, x1 = (0.5 if left else 0), (15.5 if right else 16)
        els = [B((x0, 11.6, 1), (x1, 13, 15), W), B((x0 + 0.2, 13, 1.2), (x1 - 0.2, 13.2, 14.8), BZ), B((x0, 9.6, 1.4), (x1, 11.6, 2.4), W)]
        for at, on in ((1.2, left), (13.4, right)):
            if on:
                els += [B((at, 0, 2), (at + 1.4, 11.6, 3.4), W), B((at, 0, 12.6), (at + 1.4, 11.6, 14), W), B((at, 2, 3.4), (at + 1.4, 3, 12.6), W)]
        y = 13.2
        if left and right:
            els += scales(5, 9, y) + stack(10, 5, y, 2.4, "gold") + stack(12.6, 6.6, y, 1.6, "silver") + stack(10.6, 9.4, y, 3.2, "copper")
        elif left:
            els += scales(6, 9, y) + stack(12, 5, y, 1.4, "copper") + [B((10.6, y, 10), (14, y + 0.6, 13), BR), B((11, y + 0.6, 10.4), (13.6, y + 1.8, 12.6), BR)]
        elif right:
            els += [B((2, y, 4), (8, y + 0.8, 11), "leather"), B((2.4, y + 0.8, 4.4), (7.6, y + 1.0, 10.6), "parchment"), B((9.4, y, 5), (14, y + 2.6, 10), W),
                    B((9.8, y + 2.6, 5.4), (13.6, y + 3.0, 9.6), "bank_heap_silver"), B((9.4, y + 2.6, 9.6), (14, y + 6.6, 10.2), W, rot=("x", -22.5, (11.7, y + 2.6, 9.9)))]
        else:
            els += stack(3, 5, y, 2.0, "copper") + stack(5.6, 5.4, y, 3.0, "copper") + stack(8.4, 4.8, y, 1.4, "silver") + stack(11, 5.6, y, 2.6, "silver") \
                + stack(13.4, 5, y, 1.8, "gold") + stack(4.4, 9.4, y, 1.0, "silver") + stack(9.6, 9.6, y, 2.2, "gold") + [B((11.4, y, 8.6), (14.4, y + 0.4, 12), "bank_heap_copper")]
        return els
    block("changer_table", "Money-Changer's Table", run4(ctable), shape=(0, 0, 1, 16, 13.2, 15))

    # ---- seats
    def legs(x0, z0, x1, z1, h, mat=W, t=1.2):
        return [B((x, 0, z), (x + t, h, z + t), mat) for x in (x0, x1 - t) for z in (z0, z1 - t)]
    block("chair", "Clerk's Chair", [[legs(3.5, 3.5, 12.5, 12.5, 7.6), B((3, 7.6, 3), (13, 8.4, 13), W), B((3.4, 8.4, 3.4), (12.6, 9.4, 12.6), OX),
                                      B((3.5, 7.6, 11.4), (4.7, 20, 12.6), W), B((11.3, 7.6, 11.4), (12.5, 20, 12.6), W), B((3.5, 13, 11.6), (12.5, 19, 12.4), OX),
                                      B((3.2, 19.4, 11.2), (12.8, 20.6, 12.8), W)]], shape=(3, 0, 3, 13, 9.4, 13))
    block("director_chair", "Director's Chair", [[legs(2.5, 2.5, 13.5, 13.5, 7), B((2, 7, 2), (14, 8.2, 14), W), B((2.4, 8.2, 2.4), (13.6, 10, 13.6), OX),
                                                  B((2, 8, 12), (14, 27, 14.4), W), B((2.8, 10, 11.6), (13.2, 26, 12.2), OX), B((1.6, 26, 11.6), (14.4, 28, 14.8), W),
                                                  B((1, 8, 3), (2.4, 13, 13), W), B((13.6, 8, 3), (15, 13, 13), W), B((0.8, 13, 2.6), (2.6, 14.2, 13.4), OX),
                                                  B((13.4, 13, 2.6), (15.2, 14.2, 13.4), OX), [B((x, 26.6, 11.4), (x + 0.8, 27.4, 11.8), BS) for x in (4, 7.6, 11.2)]]],
          shape=(1, 0, 2, 15, 14.2, 14.8))

    def bench(left, right):
        x0, x1 = (0.5 if left else 0), (15.5 if right else 16)
        els = [B((x0, 6, 2), (x1, 7.2, 13), W), B((x0, 7.2, 2.4), (x1, 8.6, 12.6), OX), B((x0, 8, 13), (x1, 18, 14.4), W), B((x0, 10, 12.6), (x1, 17, 13), OX),
               B((x0, 18, 12.6), (x1, 19, 14.8), W), B((x0, 1, 7), (x1, 2, 8.4), W)]
        for at, on in ((1, left), (13.6, right)):
            if on:
                els += [B((at, 0, 2.4), (at + 1.4, 12, 3.8), W), B((at, 0, 12.6), (at + 1.4, 19, 14.4), W), B((at - 0.2, 11, 2.2), (at + 1.6, 12.2, 14.4), W)]
        return els
    block("bench", "Bank Bench", run4(bench), shape=(0, 0, 2, 16, 8.6, 14.8))

    # ---- the exchange-rate board on the wall, two blocks: "ten copper make a silver, ten silver a gold"
    def rates(part):
        x0, x1 = (1 if part == 0 else 0), (15 if part == 1 else 16)
        return [B((x0, 2, 14.6), (x1, 14, 16), W), B((x0, 2.4, 14.4), (x1, 13.6, 14.6), f"bank_rates_{part}", faces=("north",), uv={"north": (x0, 2.4, x1, 13.6)}),
                B((x0, 13.6, 14), (x1, 14.4, 16), BS), B((x0, 1.6, 14), (x1, 2.4, 16), BS)]
    block("rate_board", "Exchange-Rate Board", [rates(0), rates(1)], shape=(0, 1.6, 14, 16, 14.4, 16), collide=False)

    # ---- the clerk's desk against a wall: knee space at the front, a sloped top rising to a riser of pigeonholes at the back
    def desk(left, right):
        x0, x1 = (0.5 if left else 0), (15.5 if right else 16)
        els = [B((x0, 11, 4), (x1, 12.2, 16), W, rot=("x", 22.5, (8, 11.6, 10))), B((x0, 0, 14), (x1, 12, 15.6), W), B((x0, 12, 13.6), (x1, 20, 16), W),
               B((x0, 15.6, 13.2), (x1, 16.2, 15.6), W), B((x0, 12.4, 4), (x1, 13.2, 5.4), W)]
        for at, on in ((0.6, left), (13.8, right)):
            if on:
                els += [B((at, 0, 3.4), (at + 1.6, 12.4, 16), W)]
        for x in (3, 7, 11):   # pigeonholes with papers
            els.append(B((x, 16.2, 13.4), (x + 2.4, 17.6, 14.6), "parchment"))
        if left and right or left:
            els += [B((3, 12.6, 6), (9, 13.6, 11), "leather", rot=("x", 22.5, (6, 13, 8.5))), B((3.4, 13.4, 6.2), (8.6, 13.8, 10.6), "parchment", rot=("x", 22.5, (6, 13, 8.5)))]
        if not left and not right or left and right:   # the counting frame: a walnut frame, wires with beads
            els += [B((7, 14, 9), (14, 14.8, 9.8), W), B((7, 14, 12), (14, 14.8, 12.8), W), B((7, 13.4, 9), (7.8, 18, 12.8), W), B((13.2, 13.4, 9), (14, 18, 12.8), W)]
            for i, y in enumerate((14.8, 15.8, 16.8)):
                els += [B((7.8, y, 10.8), (13.2, y + 0.3, 11.1), IR)] + [B((7.8 + k * 1.1 + (i % 2) * 0.6, y - 0.3, 10.5), (8.6 + k * 1.1 + (i % 2) * 0.6, y + 0.6, 11.4), "bank_brass") for k in range(3)]
        if right and not left:
            els += stack(4, 8, 12.6, 1.6, "silver") + stack(6.6, 7, 12.6, 2.4, "copper") + [rnd(12.6, 14.2, 1.1, "black_steel", 11, 7), B((11.6, 14.2, 7.2), (11.8, 18, 7.4), "linen")]
        if not left and not right:
            els += [B((2, 12.8, 5), (6, 13.4, 9), BR), B((2.4, 13.4, 5.4), (5.6, 13.8, 8.6), "bank_heap_copper")]
        return els
    block("desk", "Clerk's Desk", run4(desk), shape=(0, 0, 3.4, 16, 13.6, 16))

    # ---- the director's desk: a pedestal desk of walnut, panelled to the visitors (front), knee space behind, green leather top
    def ddesk(left, right):
        x0, x1 = (0.5 if left else 0), (15.5 if right else 16)
        els = [B((x0, 0, 1), (x1, 12, 2.4), W), B((x0, 12, 0.4), (x1, 13.4, 15.6), W), B((x0 + 0.6, 13.4, 1.2), (x1 - 0.6, 13.6, 14.8), "bank_baize"),
               B((x0, 0, 1), (x1, 0.8, 15), W)]
        for a in (2, 9):
            els += [B((a, 3, 0.6), (a + 5, 10, 1), W), B((a, 10, 0.7), (a + 5, 10.4, 0.9), BS)]
        if left or right:   # a pedestal of drawers with brass pulls
            p0 = 0.5 if left else 9.5
            els += [B((p0, 0.8, 2.4), (p0 + 6, 12, 15), W)] + [B((p0 + 2.4, y, 14.9), (p0 + 3.6, y + 0.6, 15.4), BS) for y in (3, 6.5, 10)]
        if left and not right:
            els += [B((9, 13.6, 4), (14, 14, 11), "parchment"), B((9.4, 14, 4.4), (13.6, 14.3, 10.6), "parchment"), sq(13.6, 15.4, 1.2, BS, 4, 6), B((3.6, 15.4, 5.6), (3.8, 19, 5.8), "linen")]
        elif right and not left:
            els += scales(8, 10, 13.6) + [B((2, 13.6, 4), (6, 14.6, 7), BS), rnd(13.6, 16, 1.1, BS, 12.6, 5)]
        else:
            els += [B((3, 13.6, 4), (13, 14, 12), "leather"), B((4, 14, 5), (12, 14.2, 11), "parchment"), sq(13.6, 15.2, 1.0, BS, 13.6, 13), B((12, 13.6, 2), (15, 15, 3.6), "bank_ledgers")]
        return els
    block("director_desk", "Director's Desk", run4(ddesk), shape=(0, 0, 0.4, 16, 13.6, 15.6))

    # ---- shelves of ledgers, two high, against a wall
    def shelves():
        els = [B((0.5, 0, 4), (1.6, 32, 16), W), B((14.4, 0, 4), (15.5, 32, 16), W), B((0.5, 0, 15), (15.5, 32, 16), W), B((0, 31, 3.4), (16, 32, 16), W)]
        for y in (0, 8, 16, 24):
            els += [B((0.5, y, 4), (15.5, y + 1, 16), W), B((1.6, y + 1, 5.6 + (y % 16) / 8), (14.4, y + 7.2 - (y == 24) * 1.4, 14.8), "bank_ledgers")]
        els += [B((5, 25, 4.4), (11, 26, 15), "parchment"), B((1.6, 9, 5), (3.2, 15.6, 15), "bank_ledgers", rot=("z", 22.5, (1.6, 9, 10)))]
        return split(els, 1)
    block("ledger_shelf", "Ledger Shelf", shelves(), shape=(0.5, 0, 4, 15.5, 16, 16))

    # ---- the records table: walnut on turned legs, open ledgers and stacks of them
    def rtable(left, right):
        x0, x1 = (0.5 if left else 0), (15.5 if right else 16)
        els = [B((x0, 11.8, 1), (x1, 13.2, 15), W), B((x0, 10, 1.6), (x1, 11.8, 2.6), W), B((x0, 10, 13.4), (x1, 11.8, 14.4), W)]
        for at, on in ((2, left), (12.6, right)):
            if on:
                els += turned(((0, 2, 1.0), (2, 9, 0.7), (9, 11.8, 1.0)), W, at + 0.7, 3) + turned(((0, 2, 1.0), (2, 9, 0.7), (9, 11.8, 1.0)), W, at + 0.7, 13)
        if left and not right:
            els += [B((3, 13.2, 3), (13, 13.8, 11), "leather"), B((3.4, 13.8, 3.4), (8, 14.4, 10.6), "parchment"), B((8, 13.8, 3.4), (12.6, 14.4, 10.6), "parchment", rot=("z", -22.5, (8, 13.8, 7)))]
        elif right and not left:
            els += [B((3, 13.2, 4), (9, 17, 9), "bank_ledgers"), B((10, 13.2, 6), (14, 14.6, 12), "bank_ledgers"), sq(13.2, 14.8, 1.1, "black_steel", 5, 12), B((5.8, 14.8, 11.6), (6, 18, 11.8), "linen")]
        else:
            els += [B((2, 13.2, 3), (12, 13.8, 10), "leather"), B((2.4, 13.8, 3.4), (6.8, 14.4, 9.6), "parchment"), B((7.2, 13.8, 3.4), (11.6, 14.4, 9.6), "parchment"),
                    B((12, 13.2, 9), (15, 16, 13), "bank_ledgers")]
        return els
    block("records_table", "Records Table", run4(rtable), shape=(0, 0, 1, 16, 13.2, 15))

    # ---- the director's coin cabinet, two high: walnut, glazed doors, trays of coins of every metal behind them
    def cabinet():
        els = [B((1, 0, 4), (15, 3, 15.6), W), B((1, 3, 14.6), (15, 30, 15.6), W), B((1, 3, 4), (2.2, 30, 15.6), W), B((13.8, 3, 4), (15, 30, 15.6), W),
               B((0.6, 30, 3.4), (15.4, 32, 16), W), B((7.6, 3, 4.2), (8.4, 30, 5), W), B((2.2, 3, 4.6), (13.8, 30, 4.8), "street_glass")]
        for i, y in enumerate((5, 11, 17, 23)):
            m = METALS[i % 3]
            els += [B((2.2, y, 5), (13.8, y + 0.8, 14.6), W), B((2.6, y + 0.8, 5.6), (13.4, y + 1.4, 14), "bank_baize")]
            els += [rnd(y + 1.4, y + 1.8, 1.0, f"bank_face_{m}", cx, cz) for cx in (4, 7, 10, 12.6) for cz in (7.6, 11)]
        els += [B((7, 15, 4.0), (7.6, 17, 4.6), BS), B((8.4, 15, 4.0), (9, 17, 4.6), BS)]
        return split(els, 1)
    block("cabinet", "Coin Cabinet", cabinet(), shape=(0.6, 0, 3.4, 15.4, 16, 16))

    # ---- lamps: a chandelier of bronze (its chain, then the ring with six globes), a wall sconce, a lamp standard of three cells
    chain = [[B((7.7, y, 7.4), (8.3, y + 2.6, 8.6), BR), B((7.4, y + 2, 7.7), (8.6, y + 4.6, 8.3), BR)] for y in range(0, 16, 4)]
    ring = [rnd(9, 10, 6.4, BR), turned(((3, 4, 2.4), (4, 9, 1.0), (9, 12, 1.4), (12, 16, 0.6)), BR), sq(1.6, 3, 1.6, BS)]
    for i in range(6):
        a = math.radians(i * 60 + 30)
        cx, cz = 8 + 5.6 * math.cos(a), 8 + 5.6 * math.sin(a)
        ring += globe_lamp(cx, 10, cz, 1.5)
    block("chandelier", "Bank Chandelier", [chain, ring], shape=(1, 0, 1, 15, 16, 15), light=15, collide=False)
    block("sconce", "Bronze Sconce", [[B((6.6, 5, 14.6), (9.4, 11, 16), BR), B((7.6, 7.4, 9), (8.4, 8.2, 15), BR, rot=("x", -22.5, (8, 7.8, 15))), sq(8, 8.6, 1.6, BR, 8, 9.4)] + globe_lamp(8, 8.6, 9.4, 1.9)],
          shape=(5, 5, 7, 11, 13, 16), light=14, collide=False)
    lamp_head = [sq(0, 3, 0.8, BR), B((2, 3, 7.4), (14, 4, 8.6), BR), B((7.4, 3, 2), (8.6, 4, 14), BR), globe_lamp(8, 4, 8, 2.2)] + [globe_lamp(x, 4, z, 1.6) for x, z in ((2.6, 8), (13.4, 8), (8, 2.6), (8, 13.4))]
    block("lamp_standard", "Bronze Lamp Standard", [[sq(0, 2, 3.6, GR), sq(2, 3, 2.8, GR), sq(3, 5, 1.6, BR), sq(5, 16, 0.9, BR)],
                                                    [sq(0, 16, 0.9, BR), sq(8, 9, 1.4, BR)], lamp_head], shape=(4.4, 0, 4.4, 11.6, 16, 11.6), light=15)

    # ---- out of doors: a granite bollard with a bronze cap, a stone urn, the roof's balustrade
    block("bollard", "Granite Bollard", [turned(((0, 2, 3.0), (2, 9, 2.4), (9, 10, 2.8), (10, 11.4, 2.0)), GR) + [rnd(11.4, 12.4, 1.4, BR)]], shape=(5, 0, 5, 11, 12.4, 11))
    block("urn", "Stone Urn", [turned(((0, 2, 4.4), (2, 3, 3.4), (3, 4.4, 1.8), (4.4, 6, 2.8), (6, 9, 4.6), (9, 11, 5.0), (11, 12, 4.2), (12, 13, 3.0), (13, 14.4, 3.6),
                                       (14.4, 15.4, 1.6), (15.4, 17, 1.0)), SS)], shape=(3, 0, 3, 13, 16, 13))

    def baluster(cx):
        return turned(((2, 3, 1.6), (3, 5, 2.2), (5, 6, 1.4), (6, 9, 1.9), (9, 11, 1.2), (11, 12, 1.8)), SS, cx)

    def balustrade(left, right):
        els = [B((0, 0, 2.4), (16, 2, 13.6), SS), B((0, 12, 2), (16, 13.4, 14), SS), B((-0.01, 13.4, 1.6), (16.01, 15, 14.4), SS), baluster(4), baluster(12)]
        for at, on in ((0, left), (13, right)):
            if on:
                els.append(B((at, 0, 2), (at + 3, 15, 14), SS))
        return els
    block("balustrade", "Stone Balustrade", run4(balustrade), shape=(0, 0, 2, 16, 15, 14))

    # ---- the bronze door leaves, folded open against the wall: part 0 the foot with its kick plate, 1 a panel, 2 the head
    def leaf(part):
        els = [B((0.4, 0, 13.4), (15.6, 16, 15.6), BR), B((0, 0, 13.2), (0.8, 16, 16), BS)]
        if part == 0:
            els += [B((1, 0.6, 13.0), (15, 5, 13.4), BS), B((2, 7, 13.0), (14, 16, 13.4), BR)]
        elif part == 1:
            els += [B((2, 0, 13.0), (14, 14, 13.4), BR), B((3.4, 1.4, 12.8), (12.6, 12.6, 13.0), BR), sq(6, 8, 1.6, BS, 8, 12.4), B((7, 3.6, 12.2), (9, 6, 12.8), BS)]
        else:
            els += [B((2, 0, 13.0), (14, 12, 13.4), BR), B((1, 13, 13.0), (15, 15, 13.4), BS)]
        return els
    block("door", "Bronze Door Leaf", [leaf(p) for p in range(3)], shape=(0, 0, 12.2, 16, 16, 16), collide=False)

    # ---- the pediment's device, three wide and two high: a great gilt coin, a balance over it, laurel at its foot
    def canvas(w, h, draw):
        """Cells of a picture w x h blocks drawn whole, in order row by row from the bottom: each box goes to the cell its middle lies in."""
        cells = [[] for _ in range(w * h)]

        def P(lo, hi, mat, **kw):
            c = max(0, min(w - 1, int(((lo[0] + hi[0]) / 2) // 16)))
            r = max(0, min(h - 1, int(((lo[1] + hi[1]) / 2) // 16)))
            sh = lambda p: (p[0] - 16 * c, p[1] - 16 * r, p[2])
            if "rot" in kw:
                kw["rot"] = (kw["rot"][0], kw["rot"][1], sh(kw["rot"][2]))
            cells[r * w + c].append(B(sh(lo), sh(hi), mat, **kw))
        draw(P)
        return cells

    def device(P):
        for i in range(52):   # the coin: half-texel slices, a rim, a raised field
            x = 11 + i * 0.5
            h = math.sqrt(max(0, 169 - (x + 0.25 - 24) ** 2))
            if h > 0:
                P((x, 17 - h, 13.4), (x + 0.5, 17 + h, 16), BS)
            h2 = math.sqrt(max(0, 110 - (x + 0.25 - 24) ** 2))
            if h2 > 0:
                P((x, 17 - h2, 12.8), (x + 0.5, 17 + h2, 13.4), "gold")
        P((22.6, 2, 10.6), (25.4, 30, 12.8), "gold")               # the balance's post
        P((21, 30, 10.6), (27, 31, 12.8), "gold")
        P((23, 31, 10.6), (25, 32, 12.8), "gold")
        P((6, 26.6, 10.8), (42, 28, 12.6), "gold")                  # its beam
        for cx in (9, 39):
            for dx in (-3, 3):
                P((cx + dx - 0.25, 12, 11.4), (cx + dx + 0.25, 26.6, 12.0), "gold")
            P((cx - 4.6, 10.4, 10.4), (cx + 4.6, 12, 13), "gold")   # the pans
            P((cx - 3.4, 9.6, 10.8), (cx + 3.4, 10.4, 12.6), "gold")
        P((16, 0, 10.4), (32, 2, 13.6), "gold")                     # the foot
        for side in (-1, 1):                                        # laurel sprays from the foot
            for k in range(5):
                x = 24 + side * (9 + k * 3)
                y = 2 + k * 1.6
                P((x - 1.6, y, 12.4), (x + 1.6, y + 1.2, 13.4), "gold", rot=("z", -22.5 * side, (x, y, 12.9)))
                P((x - 0.4, y + 1.0, 12.4), (x + 1.4, y + 3.0, 13.4), "gold", rot=("z", 22.5 * side, (x, y + 1, 12.9)))
    dev = canvas(3, 2, device)
    block("device", "Bank Device (1 of 2)", dev[:4], shape=(0, 0, 10, 16, 16, 16), collide=False)
    block("device_b", "Bank Device (2 of 2)", dev[4:], shape=(0, 0, 10, 16, 16, 16), collide=False)

    # ---- a carved swag of laurel between two rosettes, three cells long, in the pediment's stone
    def swag(P):
        for i in range(44):
            x = 2 + i
            y = 4 + 6 * ((x - 24) / 22) ** 2
            P((x - 0.6, y - 1.6, 13), (x + 0.6, y + 1.6, 16), SS)
            if i % 3 == 0:
                P((x - 1.2, y - 2.2, 12.6), (x + 1.2, y - 0.4, 13.2), SS, rot=("z", 22.5, (x, y - 1.3, 12.9)))
                P((x - 1.2, y + 0.4, 12.6), (x + 1.2, y + 2.2, 13.2), SS, rot=("z", -22.5, (x, y + 1.3, 12.9)))
        for cx in (2.5, 45.5):
            P((cx - 2.4, 9.6, 12.6), (cx + 2.4, 14.4, 16), SS)
            P((cx - 1.2, 10.8, 12.0), (cx + 1.2, 13.2, 12.6), BS)
            P((cx - 0.4, 2, 13.4), (cx + 0.4, 9.6, 14.2), SS)      # the ribbon's tail
    block("swag", "Pediment Swag", canvas(3, 1, swag), shape=(0, 0, 12, 16, 16, 16), collide=False)

    # ---- the vault door, three by three: the frame (a steel ring through the wall, granite round it) and the open leaf
    R_IN, R_OUT = 20.0, 23.0

    def ring(P):
        for i in range(48):
            x = i + 0.5
            dx = abs(x - 24)
            hi_out = math.sqrt(max(0, R_OUT ** 2 - dx ** 2))
            hi_in = math.sqrt(max(0, R_IN ** 2 - dx ** 2))
            for c in range(3):   # each cell's share of the column: stone outside the ring, steel in it, open inside
                cy = 16 * c
                for lo, hi, mat in ((0, 24 - hi_out, GR), (24 - hi_out, 24 - hi_in, ST), (24 + hi_in, 24 + hi_out, ST), (24 + hi_out, 48, GR)):
                    a, b = max(lo, cy), min(hi, cy + 16)
                    if b - a > 0.01:
                        P((i, a, 0), (i + 1, b, 16), mat)
            if hi_out > 0:   # the ring's face stands proud of the wall on the leaf's side
                for lo, hi in ((24 - hi_out, 24 - hi_in), (24 + hi_in, 24 + hi_out)):
                    for c in range(3):
                        a, b = max(lo, 16 * c), min(hi, 16 * c + 16)
                        if b - a > 0.01:
                            P((i, a, -1), (i + 1, b, 0), ST)
        for k in range(12):   # the bolt holes round the steel
            a = math.radians(k * 30)
            cx, cy = 24 + 21.5 * math.cos(a), 24 + 21.5 * math.sin(a)
            P((cx - 0.6, cy - 0.6, -1.2), (cx + 0.6, cy + 0.6, -0.9), "black_steel")
    rc = canvas(3, 3, ring)
    block("vault_ring", "Vault Door Frame (corners)", [rc[0], rc[2], rc[6], rc[8]], shape=(0, 0, 0, 16, 16, 16))
    block("vault_ring_b", "Vault Door Frame", [rc[1], rc[3], rc[5], rc[7]], shape=(0, 0, 0, 16, 16, 16), collide=False)

    def leafdisc(P):
        R = 22.4
        for i in range(90):
            x = 1.6 + i * 0.5
            h = math.sqrt(max(0, R ** 2 - (x + 0.25 - 24) ** 2))
            if h > 0:
                P((x, 24 - h, 4), (x + 0.5, 24 + h, 15), ST)
                h2 = math.sqrt(max(0, (R - 2.4) ** 2 - (x + 0.25 - 24) ** 2))
                if h2 > 0:
                    P((x, 24 - h2, 3.2), (x + 0.5, 24 + h2, 4), "black_steel")
        P((5, 23, 1.8), (43, 25, 3.2), BS)   # the bolt bars from the hub to the rim, and their bolts standing out of the edge
        P((23, 5, 1.8), (25, 43, 3.2), BS)
        for ang in (45, -45):
            P((5, 23, 1.8), (43, 25, 3.2), BS, rot=("z", ang, (24, 24, 2.5)))
        for k in range(8):
            a = math.radians(k * 45)
            cx, cy = 24 + 21.6 * math.cos(a), 24 + 21.6 * math.sin(a)
            P((cx - 1.4, cy - 1.4, 5), (cx + 1.4, cy + 1.4, 14), BS)
        for r, z0, mat in ((7, 1.2, BS), (5, 0.6, "gold"), (2, 0, BS)):   # the hub with its gear wheels
            for i in range(int(4 * r)):
                x = 24 - r + i * 0.5
                h = math.sqrt(max(0, r * r - (x + 0.25 - 24) ** 2))
                if h > 0:
                    P((x, 24 - h, z0), (x + 0.5, 24 + h, z0 + 0.6), mat)
        for cx, cy, r in ((14, 30, 3.4), (33, 16, 3.0)):
            P((cx - r, cy - r, 2.2), (cx + r, cy + r, 3.2), "gold")
            P((cx - r, cy - r, 2.2), (cx + r, cy + r, 3.2), "gold", rot=("z", 45, (cx, cy, 2.7)))
        for y in (10, 38):   # the hinge knuckles on the frame's side
            P((44, y - 3, 6), (48, y + 3, 13), ST)
            P((45, y - 4, 7.6), (47, y + 4, 11.4), "black_steel")
    lc = canvas(3, 3, leafdisc)
    block("vault_leaf", "Vault Door (1 of 3)", lc[:4], shape=(0, 0, 3, 16, 16, 16))
    block("vault_leaf_b", "Vault Door (2 of 3)", lc[4:8], shape=(0, 0, 3, 16, 16, 16))
    block("vault_leaf_c", "Vault Door (3 of 3)", [lc[8]], shape=(0, 0, 3, 16, 16, 16))

    # ---- in the vault: chests of coin, stacked bars, strongboxes, a wall of safe-deposit boxes
    def chest(metal):
        return [B((1.5, 0, 3), (14.5, 8, 13), "oak"), B((1.5, 8, 3), (14.5, 8.6, 13), IR), [B((x, 0, 2.8), (x + 1, 8.2, 13.2), IR) for x in (2.4, 7.5, 12.6)],
                B((2.2, 7.4, 3.6), (13.8, 9.6, 12.4), f"bank_heap_{metal}"), sq(9.6, 10.6, 1.8, f"bank_heap_{metal}", 6, 7), sq(9.6, 10.2, 1.2, f"bank_heap_{metal}", 11, 9),
                B((1.5, 8.6, 12.6), (14.5, 18, 14.2), "oak", rot=("x", -22.5, (8, 8.6, 13.4))), B((7, 4, 2.6), (9, 6.4, 3), BS)]
    block("coin_chest", "Coin Chest (Copper, Silver, Gold)", [chest(m) for m in METALS], shape=(1.5, 0, 2.6, 14.5, 12, 14.4))

    def bars(metal):
        pal = {"copper": "bank_edge_copper", "silver": "bank_face_silver", "gold": "gold"}[metal]
        mat = {"copper": "bank_heap_copper", "silver": "bank_heap_silver", "gold": "gold"}[metal]
        els = [B((1, 0, 1), (15, 1, 15), "oak"), [B((x, 1, 1), (x + 2, 2, 15), "oak") for x in (1, 7, 13)]]
        for layer in range(3):
            y = 2 + layer * 2
            if layer % 2 == 0:
                els += [B((2 + i * 4, y, 2.5 + layer * 0.5), (5.4 + i * 4, y + 2, 13.5 - layer * 0.5), mat) for i in range(3 - layer // 2)]
            else:
                els += [B((2.5, y, 3 + i * 4), (13.5, y + 2, 6.4 + i * 4), mat) for i in range(3)]
        return els + [B((6, 8, 6), (10, 8.4, 10), pal)]
    block("bar_stack", "Stack of Bars (Gold, Silver, Copper)", [bars(m) for m in ("gold", "silver", "copper")], shape=(1, 0, 1, 15, 8.4, 15))

    block("strongbox", "Bank Strongbox", [[B((2, 0, 3), (14, 9, 13), "black_steel"), [B((x, 0, 2.8), (x + 1.2, 9.2, 13.2), BR) for x in (2.6, 12.2)], B((2, 7.6, 2.8), (14, 8.4, 13.2), BR),
                                           B((6.4, 3.4, 2.6), (9.6, 6.6, 3), BS), B((7.8, 4, 2.4), (8.2, 5.6, 2.6), "black_steel"), B((5, 9, 7), (11, 9.8, 9), BR)]],
          shape=(2, 0, 2.6, 14, 9.8, 13.2))

    def deposit():
        els = [B((0, 0, 4), (16, 32, 16), "black_steel"), B((0, 31, 3.4), (16, 32, 16), BR), B((0, 0, 3.4), (16, 1, 16), BR)]
        for row in range(5):
            for col in range(3):
                x, y = 1 + col * 5, 1.6 + row * 6
                els += [B((x, y, 3.6), (x + 4.4, y + 5.2, 4), BR), B((x + 1.6, y + 3.4, 3.4), (x + 2.8, y + 4.4, 3.6), BS), B((x + 2, y + 1.2, 3.4), (x + 2.4, y + 2.4, 3.6), "black_steel")]
        return split(els, 1)
    block("deposit_wall", "Safe-Deposit Boxes", deposit(), shape=(0, 0, 3.4, 16, 16, 16))

    # ---- the strongbox cart, two cells: shafts and front in the first, the bed with its iron-bound boxes over the wheels in the second
    def cart():
        els = [B((1.5, 8, 2), (14.5, 9.4, 30), "oak"), B((1, 9.4, 2), (2, 13, 30), "oak"), B((14, 9.4, 2), (15, 13, 30), "oak"), B((2, 9.4, 29), (14, 13, 30), "oak"),
               B((2, 9.4, 2), (14, 13, 3), "oak"), B((5, 7, 6), (11, 8, 26), "oak"), B((0, 6.4, 19.4), (16, 7.4, 20.6), IR)]
        for x0 in (-0.4, 15.0):
            els += [B((x0, 0.8, 13.6), (x0 + 1.4, 13.2, 26.4), "street_oak_v", rot=("x", 45, (x0, 7, 20))), B((x0, 0.8, 13.6), (x0 + 1.4, 13.2, 26.4), "street_oak_v"),
                    B((x0 + 0.2, 6, 19), (x0 + 1.2, 8, 21), IR)]
        for x in (3, 12):
            els += [B((x, 7.6, -14), (x + 1.2, 8.8, 4), "oak"), B((x, 0, -12), (x + 1.2, 7.6, -10.8), "oak")]
        for x0, z0, h in ((2.6, 5, 7), (8.6, 5, 6), (2.6, 17, 6), (8.4, 17.6, 7)):
            els += [B((x0, 9.4, z0), (x0 + 5, 9.4 + h, z0 + 9), "black_steel"), B((x0 - 0.2, 9.4 + h - 1.4, z0 - 0.2), (x0 + 5.2, 9.4 + h - 0.6, z0 + 9.2), BR),
                    B((x0 + 1.8, 12, z0 - 0.3), (x0 + 3.2, 14, z0), BS)]
        return split(els, 2)
    block("strong_cart", "Strongbox Cart", cart(), shape=(0, 0, 0, 16, 16, 16))

    # ---- the guards: a halberd rack, two high, against a wall; the sentry's standing desk with the watch book
    def halberds():
        els = [B((1, 2, 13), (15, 3.6, 15.4), W), B((1, 20, 13), (15, 21.6, 15.4), W), B((1, 0, 14), (2.4, 30, 15.6), W), B((13.6, 0, 14), (15, 30, 15.6), W)]
        for x in (4, 8, 12):
            els += [B((x - 0.5, 1, 12), (x + 0.5, 29, 13), W), B((x - 0.5, 26, 11.6), (x + 0.5, 31, 13.4), ST), B((x + 0.5, 26.6, 11.9), (x + 3, 29.6, 13.1), ST),
                    B((x - 2.4, 27, 12.2), (x - 0.5, 28.2, 12.8), ST)]
        return split(els, 1)
    block("rack", "Halberd Rack", halberds(), shape=(1, 0, 11.6, 15, 16, 15.6))
    block("guard_desk", "Sentry's Desk", [[sq(0, 2, 3.4, W), sq(2, 13, 1.4, W), B((2, 13, 3), (14, 14.4, 13), W, rot=("x", -22.5, (8, 13.7, 8))),
                                           B((3, 14, 4), (13, 14.8, 11), "leather", rot=("x", -22.5, (8, 14.4, 8))), B((3.4, 14.8, 4.4), (12.6, 15.2, 10.6), "parchment", rot=("x", -22.5, (8, 14.4, 8))),
                                           B((2, 14.6, 11.4), (14, 15.6, 13), W)]], shape=(4, 0, 4, 12, 15.6, 12))

    # ---- the boardroom table, walnut on panelled pedestals, leather blotters and papers
    def council(left, right):
        x0, x1 = (0.5 if left else 0), (15.5 if right else 16)
        els = [B((x0, 11.6, 0.6), (x1, 13.2, 15.4), W), B((x0, 10.4, 1.2), (x1, 11.6, 2.2), W), B((x0, 10.4, 13.8), (x1, 11.6, 14.8), W)]
        if left or right:
            els += [B((5, 0, 4), (11, 10.4, 12), W), B((4, 0, 3), (12, 1, 13), W)]
        els += [B((2, 13.2, 1.4), (7, 13.5, 5), OX), B((9, 13.2, 11), (14, 13.5, 14.6), OX), B((2.6, 13.5, 2), (6, 13.7, 4.4), "parchment")]
        if not left and not right:
            els += [sq(13.2, 15, 1.2, BS, 8, 8), B((7.8, 15, 7.8), (8.2, 17, 8.2), BS)]
        return els
    block("council_table", "Boardroom Table", run4(council), shape=(0, 0, 0.6, 16, 13.2, 15.4))

    # ---- the stair rail round the vault stair's well: a granite curb, bronze balusters and a brass handrail; the ends with newels
    def rail(left, right):
        els = [B((0, 0, 5.6), (16, 2, 10.4), GR), B((0, 14, 7), (16, 15.6, 9), BS)]
        for x in (4, 12):
            els += turned(((2, 3, 0.9), (3, 12, 0.5), (12, 14, 0.8)), BR, x, 8)
        for at, on in ((1.6, left), (14.4, right)):
            if on:
                els += turned(((0, 2, 2.2), (2, 15, 1.5), (15, 16.4, 2.0), (16.4, 18, 1.2)), BR, at, 8)
        return els
    block("stair_rail", "Bronze Stair Rail", run4(rail), shape=(0, 0, 5.6, 16, 16, 10.4))

    # ---- a bronze planter with a clipped bay, for the hall's corners; the customers' standing desk with ink and slips
    bay = [rnd(9, 11, 3.6, "bank_leaves", 8, 8), rnd(11, 16, 4.6, "bank_leaves", 8, 8), rnd(16, 19, 4.0, "bank_leaves", 8, 8), rnd(19, 21, 2.6, "bank_leaves", 8, 8)]
    block("planter", "Bronze Planter", [turned(((0, 1.4, 3.6), (1.4, 3, 2.4), (3, 8, 4.4), (8, 9, 5.0)), BR) + [rnd(8.6, 9, 4.4, "soot")] + [sq(8, 10, 0.6, "oak")] + bay],
          shape=(3, 0, 3, 13, 16, 13))
    block("writing_desk", "Customers' Writing Desk", [[sq(0, 1.6, 3.6, MB, 8, 8), sq(1.6, 14, 1.6, W, 8, 8), B((1, 16, 2), (15, 17.4, 14), W, rot=("x", 22.5, (8, 16.7, 8))),
                                                      B((1, 17.4, 11.6), (15, 18.4, 14.4), W), [rnd(18.4, 19.8, 1.0, "black_steel", x, 13) for x in (4, 12)],
                                                      B((3, 17, 3), (7, 17.6, 9), "parchment", rot=("x", 22.5, (5, 17.3, 6))), B((9, 17, 3.4), (13, 17.6, 9.4), "parchment", rot=("x", 22.5, (11, 17.3, 6.4)))]],
          shape=(1, 0, 2, 15, 16, 14))


    # ---- pictures, three wide and two high, in a gilt frame: the founder's portrait and the city's charter
    def picture(prefix):
        cells = []
        for r in range(2):
            for c in range(3):
                els = [B((0, 0, 15), (16, 16, 16), W), B((0, 0, 14.6), (16, 16, 15), f"{prefix}_{2 - c}_{r}", faces=("north",), uv={"north": (0, 0, 16, 16)})]
                if c == 0:
                    els += [B((0, 0, 13.6), (1.6, 16, 16), BS), B((1.6, 0, 14.2), (2.2, 16, 14.6), BR)]
                if c == 2:
                    els += [B((14.4, 0, 13.6), (16, 16, 16), BS), B((13.8, 0, 14.2), (14.4, 16, 14.6), BR)]
                if r == 0:
                    els += [B((0, 0, 13.6), (16, 1.6, 16), BS), B((0, 1.6, 14.2), (16, 2.2, 14.6), BR)]
                if r == 1:
                    els += [B((0, 14.4, 13.6), (16, 16, 16), BS), B((0, 13.8, 14.2), (16, 14.4, 14.6), BR)]
                if r == 1 and c == 1:
                    els += [B((6, 15, 13.2), (10, 17.6, 15.4), BS)]   # a cartouche on the frame's head
                cells.append(els)
        return cells
    pp, cp = picture("bank_portrait"), picture("bank_charter")
    block("portrait", "The Founder's Portrait (1 of 2)", pp[:4], shape=(0, 0, 13.6, 16, 16, 16), collide=False)
    block("portrait_b", "The Founder's Portrait (2 of 2)", pp[4:], shape=(0, 0, 13.6, 16, 16, 16), collide=False)
    block("charter", "The Bank's Charter (1 of 2)", cp[:4], shape=(0, 0, 13.6, 16, 16, 16), collide=False)
    block("charter_b", "The Bank's Charter (2 of 2)", cp[4:], shape=(0, 0, 13.6, 16, 16, 16), collide=False)

    # ---- the chimneypiece, three wide and two high: granite hearth, marble jambs and frieze, an iron firebox with embers
    # and brass firedogs, a marble mantel shelf, a walnut overmantel in a brass frame
    def chimneypiece(P):
        P((0, 0, 0), (48, 1.2, 8), GR)
        for x0 in (2, 38):
            P((x0, 0, 4), (x0 + 8, 14, 16), MB)
            P((x0 - 0.6, 0, 3.4), (x0 + 8.6, 1.6, 16), GR)
            P((x0 + 1, 2, 3.6), (x0 + 7, 12.6, 4), MB)
        P((10, 0, 14.4), (38, 14, 16), "black_steel")
        P((10, 0, 9), (11, 14, 14.4), "black_steel")
        P((37, 0, 9), (38, 14, 14.4), "black_steel")
        P((14, 1.2, 9), (34, 3.4, 13), "bank_embers")
        for x in (15, 32):
            P((x, 1.2, 6), (x + 1.2, 6, 7.2), BS)
            P((x, 1.2, 6), (x + 1.2, 2, 13), BS)
        P((2, 14, 4), (46, 20, 16), MB)
        P((20, 15, 3.6), (28, 19, 4), BS)
        P((0, 20, 2), (48, 22, 16), MB)
        P((6, 22, 14), (42, 32, 16), W)
        P((8, 24, 13.4), (40, 30, 14), W)
        for (lo, hi) in (((6, 22, 13.2), (42, 23, 14)), ((6, 31, 13.2), (42, 32, 14)), ((6, 22, 13.2), (7, 32, 14)), ((41, 22, 13.2), (42, 32, 14))):
            P(lo, hi, BS)
    ch = canvas(3, 2, chimneypiece)
    block("fireplace", "Bank Chimneypiece (1 of 2)", ch[:4], shape=(0, 0, 4, 16, 16, 16), light=12)
    block("fireplace_b", "Bank Chimneypiece (2 of 2)", ch[4:], shape=(0, 0, 4, 16, 16, 16), light=12)

    # ---- walnut wainscot laid against an outer wall, two high: part 0 with a skirting, part 1 with a moulded rail
    def wainscot(part):
        els = [B((0, 0, 14.6), (16, 16, 16), W), B((2, 2, 14), (14, 14, 14.6), W)]
        els += [B((0, 0, 13.6), (16, 1.6, 16), W)] if part == 0 else [B((0, 14.2, 13.4), (16, 15.2, 16), W), B((0, 15.2, 13.8), (16, 16, 16), BS)]
        return els
    block("wainscot", "Walnut Wainscot", [wainscot(0), wainscot(1)], shape=(0, 0, 13.4, 16, 16, 16), collide=False)

    # ---- the director's rug: 0 the field, 1 an edge (border to the north), 2 a corner (border north and west)
    block("rug", "Bank Rug", [[B((0, 0, 0), (16, 0.8, 16), f"bank_rug_{k}", faces=("up", "north", "south", "west", "east"))] for k in range(3)],
          shape=(0, 0, 0, 16, 1, 16), collide=False)
