"""The keep's defences, cellars, dungeon and yards: ballista, bolts and stones for the wall top; tuns, kegs and the wine
rack below; the cell door, shackles, cot and stocks; the sarcophagus and the bell; the pieces of the yard and the
guardroom. Everything faces north (front to z = 0, the wall of a wall piece behind z = 16); left is west (x = 0).

A piece of two cells is drawn whole (its second cell at 16..32 along its length) and cut into its parts by ``split``:
a box belongs to the cell its middle lies in, and may reach into the other."""
import copy
import math
import random

from PIL import Image

from castle_furniture_hall import flat, mirror

FACES = ("down", "up", "north", "south", "west", "east")


# ---------------------------------------------------------------- textures

def _tex(fn, seed, noise=4):
    rng = random.Random(seed)
    img = Image.new("RGBA", (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            n = rng.randint(-noise, noise)
            px[x, y] = tuple(max(0, min(255, v + n)) for v in fn(x, y, rng)) + (255,)
    return img


def _masonry(base, joint, light, dark):
    def fn(x, y, r):
        if y % 8 == 7 or (x + (y // 8) * 5) % 10 == 9:
            return joint
        if y % 8 == 0 or (x + (y // 8) * 5) % 10 == 0:
            return light
        return dark if r.random() < 0.14 else base
    return fn


def _courses(base, joint, light, shades):
    """Shingles or slates: courses four high, every piece its own shade, a shadow under each course."""
    def fn(x, y, r):
        row = y // 4
        piece = (x + row * 2) // 4 % 4
        c = tuple(v + shades[(piece * 3 + row * 5) % len(shades)] for v in base)
        if y % 4 == 3:
            return joint
        if (x + row * 2) % 4 == 3:
            return tuple((a + b) // 2 for a, b in zip(c, joint))
        return light if y % 4 == 0 and (x + row) % 3 == 0 else c
    return fn


def _standard():
    """The standard's cloth, 16 wide and 32 high (a pixel a 1/16, row 31 - y): blue, a gold border, a gold tower."""
    img = Image.new("RGBA", (16, 32), (0, 0, 0, 0))
    rng = random.Random(77)
    gold, lite, deep = (228, 186, 84), (255, 238, 160), (22, 34, 92)
    tower = {(x, 14) for x in range(4, 12)} | {(x, y) for x in range(6, 10) for y in range(15, 22)} | {(x, y) for x in range(5, 11) for y in (22, 23)}
    tower |= {(x, 24) for x in (5, 7, 8, 10)}
    holes = {(7, 15), (8, 15), (7, 16), (8, 16), (7, 19), (8, 19)}
    for y in range(32):
        for x in range(2, 14):
            c = (40, 62, 146) if (x + y) % 4 else (50, 74, 160)
            if x in (2, 13) or y in (3, 5, 28):
                c = gold if (x + y) % 3 else lite
            elif y == 7 or (x, y) in ((7, 10), (8, 10), (7, 11), (8, 11), (6, 26), (9, 26), (7, 26), (8, 26), (4, 26), (11, 26)):
                c = gold
            elif (x, y) in holes:
                c = deep
            elif (x, y) in tower:
                c = lite if (x + 1, y) not in tower or (x, y + 1) not in tower else gold
            n = rng.randint(-4, 4)
            img.putpixel((x, 31 - y), tuple(max(0, min(255, v + n)) for v in c) + (255,))
    return img.crop((0, 0, 16, 16)), img.crop((0, 16, 16, 32))


def _textures():
    oak = [(138, 100, 60), (126, 90, 52), (150, 110, 68), (132, 96, 58)]

    def stave(along):
        def fn(x, y, r):
            a, b = (x, y) if along else (y, x)
            if a % 4 == 3:
                return (88, 60, 34)
            c = oak[a // 4]
            if (b * 3 + a // 4 * 5) % 7 == 0:
                c = tuple(v - 16 for v in c)
            return tuple(v + 14 for v in c) if a % 4 == 0 else c
        return fn

    def bronze(x, y, r):
        t = (x * 0.5 + y) / 22
        c = tuple(int(a + (b - a) * t) for a, b in zip((206, 156, 84), (112, 72, 36)))
        if x in (3, 11) and y % 7 > 2 and r.random() < 0.6:
            return (104, 140, 112)                                    # verdigris, run down in streaks
        return (236, 196, 122) if (x + y * 2) % 11 == 0 else c

    def bottle(x, y, r):
        if r.random() < 0.12:
            return (150, 156, 138)                                    # dust
        return (150, 196, 150) if (x % 4, y % 4) == (1, 1) else (56, 104, 66) if (x + y) % 3 else (40, 80, 50)

    def rock(base):
        def fn(x, y, r):
            k = r.random()
            return tuple(v + 22 for v in base) if k < 0.16 else tuple(v - 24 for v in base) if k < 0.34 else base
        return fn

    def rust(x, y, r):
        k = r.random()
        return (134, 78, 44) if k < 0.16 else (96, 60, 42) if k < 0.3 else (96, 98, 106) if x % 4 == 0 else (58, 58, 64)

    def rope(x, y, r):
        return ((198, 168, 110), (160, 128, 78), (112, 86, 50))[(x + y) % 3]

    def sack(x, y, r):
        c = (180, 154, 108) if (x + y) % 2 else (168, 142, 98)
        return (146, 120, 80) if y % 4 == 3 or x % 8 == 5 else c

    def horn(x, y, r):
        c = (226, 208, 168) if y % 5 else (188, 162, 116)
        return (150, 122, 84) if (x * 3 + y) % 13 == 0 else c

    def grit(x, y, r):
        k = r.random()
        return (168, 162, 148) if k < 0.2 else (132, 126, 114) if k < 0.34 else (150, 144, 132)

    def water(x, y, r):
        return (150, 196, 232) if (x + y * 3) % 9 == 0 else (60, 108, 172) if (x - y) % 5 else (46, 88, 150)

    def ash(x, y, r):
        k = r.random()
        return (206, 204, 198) if k < 0.14 else (54, 50, 50) if k < 0.3 else (128, 124, 120)

    def plaster(x, y, r):
        if (x, y) in ((3, 4), (4, 5), (4, 6), (11, 10), (12, 11), (10, 9)):
            return (170, 160, 140)
        return (232, 226, 210) if (x * 5 + y * 3) % 7 else (216, 208, 190)

    def glow(x, y, r):
        if x % 8 == 0 or y % 8 == 0:
            return (40, 36, 34)
        return (255, 236, 150) if (x % 8, y % 8) in ((3, 3), (4, 4), (3, 4), (4, 3)) else (244, 176, 70)

    def ale(x, y, r):
        return (250, 244, 226) if (x * 3 + y * 7) % 5 == 0 else (236, 224, 196)

    hi, lo = _standard()
    return {"keep_blackstone": _tex(_masonry((40, 38, 50), (18, 17, 24), (62, 60, 76), (32, 30, 40)), 51),
            "keep_ashlar": _tex(_masonry((208, 200, 182), (150, 142, 124), (230, 224, 208), (190, 182, 162)), 52),
            "keep_stave_v": _tex(stave(True), 53), "keep_stave_h": _tex(stave(False), 54),
            "keep_bronze": _tex(bronze, 55, 5), "keep_bottle": _tex(bottle, 56, 5),
            "keep_shingle": _tex(_courses((122, 88, 56), (60, 40, 26), (160, 122, 80), (0, -14, 12, -6, 8)), 57),
            "keep_slate": _tex(_courses((72, 80, 100), (34, 38, 52), (108, 118, 142), (0, -10, 10, -5, 6)), 58),
            "keep_rock": _tex(rock((134, 132, 126)), 59), "keep_rock2": _tex(rock((106, 102, 100)), 60),
            "keep_rust": _tex(rust, 61), "keep_rope": _tex(rope, 62), "keep_sack": _tex(sack, 63), "keep_horn": _tex(horn, 64),
            "keep_grit": _tex(grit, 65), "keep_water": _tex(water, 66), "keep_ash": _tex(ash, 67), "keep_plaster": _tex(plaster, 68, 3),
            "keep_glow": _tex(glow, 69, 3), "keep_foam": _tex(ale, 70, 3), "keep_standard_hi": hi, "keep_standard_lo": lo}


# ---------------------------------------------------------------- helpers

def move(els, d):
    out = copy.deepcopy(flat(els))
    for e in out:
        for k in range(3):
            e["from"][k] += d[k]
            e["to"][k] += d[k]
            if "rotation" in e:
                e["rotation"]["origin"][k] += d[k]
    return out


def split(els, axis, order=(0, 1)):
    """A piece drawn whole, two cells long on ``axis``, as its parts: parts[order[i]] is cell i."""
    parts = [[], []]
    for e in flat(els):
        i = 1 if (e["from"][axis] + e["to"][axis]) / 2 >= 16 else 0
        e = move([e], [-16 * i if k == axis else 0 for k in range(3)])[0]
        assert all(-16 <= v <= 32 for v in e["from"] + e["to"]), e
        parts[order[i]].append(e)
    return parts


def register(F):
    F.mats.update(_textures())
    W, OAK, PINE, IRON, BLK, STEEL, GOLD, ROPE = "walnut", "oak", "pine", "iron", "black_steel", "steel", "gold", "keep_rope"
    BLUE, RUST, SOOT, STONE, ASHLAR, BSTONE = "velvet_blue", "keep_rust", "soot", "stone", "keep_ashlar", "keep_blackstone"
    STAVE_Y = {"*": "keep_stave_v", "up": OAK, "down": OAK}                                    # a barrel standing
    STAVE_Z = {"*": "keep_stave_h", "up": "keep_stave_v", "down": "keep_stave_v", "north": OAK, "south": OAK}   # lying, its head north
    STAVE_X = {"*": "keep_stave_h", "west": OAK, "east": OAK}

    def B(lo, hi, mat, rot=None, **kw):
        """F.box, for a box that may lie in a second cell (made a cell nearer and moved back: the uv is the same), and
        whose material may be a dict face -> material ("*": the rest)."""
        s = [16 * max(0, math.floor((a + b) / 32)) for a, b in zip(lo, hi)]
        m = mat if isinstance(mat, str) else mat["*"]
        el = F.box([a - k for a, k in zip(lo, s)], [a - k for a, k in zip(hi, s)], m,
                   rot=(rot[0], rot[1], [a - k for a, k in zip(rot[2], s)]) if rot else None, **kw)
        if not isinstance(mat, str):
            for f, face in el["faces"].items():
                face["texture"] = "#" + mat.get(f, m)
        return move([el], s)[0]

    def S(*els):
        """The elements and their mirror image east-west."""
        return flat(list(els)) + mirror(list(els))

    def cyl(axis, c, r, a0, a1, mat, **kw):
        """A round bar along ``axis`` as three crossed boxes; c: its centre in the other two coordinates, in x, y, z order."""
        out = []
        for hp, hq in ((1, 0.41), (0.74, 0.74), (0.41, 1)):
            p, q = r * hp, r * hq
            if axis == "y":
                out.append(B((c[0] - p, a0, c[1] - q), (c[0] + p, a1, c[1] + q), mat, **kw))
            elif axis == "z":
                out.append(B((c[0] - p, c[1] - q, a0), (c[0] + p, c[1] + q, a1), mat, **kw))
            else:
                out.append(B((a0, c[0] - p, c[1] - q), (a1, c[0] + p, c[1] + q), mat, **kw))
        return out

    def barrel(axis, c, r, a0, a1, mat, bulge=0.5, hoop=IRON):
        n = a1 - a0
        e = cyl(axis, c, r, a0, a1, mat) + cyl(axis, c, r + bulge, a0 + n * 0.3, a1 - n * 0.3, mat)
        hw = max(0.6, n * 0.07)
        for at in (a0 + n * 0.1, a1 - n * 0.1 - hw):
            e += cyl(axis, c, r + 0.3, at, at + hw, hoop)
        for at in (a0 + n * 0.3 - hw / 2, a1 - n * 0.3 - hw / 2):
            e += cyl(axis, c, r + bulge + 0.25, at, at + hw, hoop)
        return e

    def ball(c, r, mat):
        x, y, z = c
        return [B((x - r * p, y - r * q, z - r * s), (x + r * p, y + r * q, z + r * s), mat)
                for p, q, s in ((1, 0.55, 0.55), (0.55, 1, 0.55), (0.55, 0.55, 1), (0.78, 0.78, 0.78))]

    def chain(x, y0, y1, z, rot=None, mat=IRON):
        """Links hanging from y1 down to y0, turned by turns."""
        out, y, k = [], y1, 0
        while y - 1.4 >= y0 - 0.01:
            a, b = (0.55, 0.18) if k % 2 else (0.18, 0.55)
            out.append(B((x - a, y - 1.4, z - b), (x + a, y, z + b), mat, rot=rot))
            y -= 1.15
            k += 1
        return out

    def tankard(x, y, z, foam=True):
        e = [B((x, y, z), (x + 2, y + 2.6, z + 2), "keep_stave_v"), B((x - 0.1, y + 0.3, z - 0.1), (x + 2.1, y + 0.7, z + 2.1), IRON),
             B((x - 0.1, y + 1.9, z - 0.1), (x + 2.1, y + 2.3, z + 2.1), IRON),
             B((x + 2, y + 1.7, z + 0.7), (x + 3, y + 2.1, z + 1.3), OAK), B((x + 2.6, y + 0.6, z + 0.7), (x + 3, y + 1.7, z + 1.3), OAK),
             B((x + 2, y + 0.5, z + 0.7), (x + 2.6, y + 0.9, z + 1.3), OAK)]
        if foam:
            e += [B((x + 0.2, y + 2.6, z + 0.2), (x + 1.8, y + 3, z + 1.8), "keep_foam"), B((x - 0.15, y + 1.6, z + 0.4), (x, y + 2.7, z + 1), "keep_foam")]
        return e

    def block(bid, name, els, **kw):
        F.block(bid, name, flat(els), **kw)

    # ================================================================ the wall top
    def ballista():
        e = [B((7, 0, 4), (9, 1.5, 24), W), *S(B((1, 0, 13), (7, 1.5, 15), W)),                      # the cross foot
             *S(B((0.7, -0.01, 12.7), (2.2, 1.9, 15.3), IRON)), B((6.7, -0.01, 3.7), (9.3, 1.9, 5.2), IRON), B((6.7, -0.01, 22.8), (9.3, 1.9, 24.3), IRON),
             B((6.5, 1.5, 12.5), (9.5, 8, 15.5), W),                                                 # the post, its four braces
             *S(B((2.5, 1.2, 13.5), (9, 2.4, 14.5), W, rot=("z", 45, (2.5, 1.5, 14)))),
             B((7.5, 1.2, 6.5), (8.5, 2.4, 13), W, rot=("x", -45, (8, 1.5, 6.5))),
             B((7.5, 1.2, 15), (8.5, 2.4, 21.5), W, rot=("x", 45, (8, 1.5, 21.5))),
             B((5.75, 8, 11.75), (10.25, 9.5, 16.25), IRON), B((6.25, 7.4, 12.25), (9.75, 8, 15.75), GOLD),          # the swivel
             *S(B((5.3, 9.5, 12.5), (6.5, 13, 15.5), IRON)), B((4.8, 10.6, 13.5), (11.2, 11.6, 14.5), GOLD),
             B((6.5, 9.5, 1), (9.5, 12, 16), W), B((6.5, 9.5, 16), (9.5, 12, 30), W),                # the stock, the bolt's trough
             B((7.2, 12, 1.5), (8.8, 12.3, 16), PINE), B((7.2, 12, 16), (8.8, 12.3, 25), PINE),
             B((6.3, 9.3, 8), (9.7, 12.15, 9), IRON), B((6.3, 9.3, 20.5), (9.7, 12.15, 21.5), IRON), B((6.3, 9.3, 29.3), (9.7, 12.2, 30.4), IRON),
             B((7.4, 10.2, 30.4), (8.6, 11.4, 31.2), GOLD),
             # the spring frame: two beams, the skeins of rope between them under iron washers
             B((0.5, 8.2, 2), (15.5, 10, 6.5), W), B((0.5, 15, 2), (15.5, 16.8, 6.5), W),
             *S(B((0.5, 10, 2.5), (1.8, 15, 6), W), B((5.2, 10, 2.5), (6.5, 15, 6), W),
                cyl("y", (3.5, 4.25), 1.25, 10, 15, ROPE), B((2.1, 16.8, 2.9), (4.9, 17.5, 5.6), IRON), B((3, 17.5, 3.75), (4, 18.3, 4.75), GOLD),
                B((2.1, 7.5, 2.9), (4.9, 8.2, 5.6), IRON), B((0.3, 8, 1.8), (1.9, 17, 2), IRON), B((5.1, 8, 1.8), (6.6, 17, 2), IRON),
                B((0.6, 8.6, 1.65), (1.3, 9.3, 1.8), GOLD), B((0.6, 15.8, 1.65), (1.3, 16.5, 1.8), GOLD),
                # an arm swept back, iron-bound, and its half of the string drawn to the claw
                B((-9.5, 11.8, 3.6), (3.5, 13.2, 4.9), W, rot=("y", 22.5, (3.5, 12.5, 4.25))),
                *[B((x, 11.6, 3.4), (x + 1, 13.4, 5.1), IRON, rot=("y", 22.5, (3.5, 12.5, 4.25))) for x in (-9.8, -6.5, -3.2, 0.2)],
                B((-8.4, 12.3, 9.0), (9.3, 12.7, 9.4), ROPE, rot=("y", -22.5, (-8.4, 12.5, 9.2)))),
             B((7, 15.2, 1.75), (9, 16.6, 2), GOLD), B((7.5, 16.8, 3.5), (8.5, 17.6, 5), GOLD),
             # the bolt
             B((7.6, 12.3, -4), (8.4, 13.1, 16), OAK), B((7.25, 11.95, -6.5), (8.75, 13.45, -4), IRON), B((7.6, 12.3, -8), (8.4, 13.1, -6.5), IRON),
             B((7.9, 13.1, 10.5), (8.1, 14.3, 15.5), "linen"), B((6.6, 12.6, 10.5), (7.6, 12.8, 15.5), "linen"), B((8.4, 12.6, 10.5), (9.4, 12.8, 15.5), "linen"),
             # the claw, its rope, the windlass and its handspikes
             B((6.9, 12.3, 16.1), (9.1, 13.5, 18.6), IRON), *S(B((6.9, 13.5, 16.1), (7.5, 14.1, 17), IRON)), B((7.7, 12.5, 18.6), (8.3, 13.1, 25.5), ROPE),
             B((9.6, 10.6, 17), (10.2, 11.2, 22), IRON), B((9.5, 10.3, 21.5), (10.3, 11.5, 22.6), GOLD),
             *S(B((5, 9.5, 25), (6.3, 15.2, 28.5), IRON)), *cyl("x", (13.5, 26.75), 1.5, 6.3, 9.7, ROPE), B((3.8, 13, 26.25), (12.2, 14, 27.25), IRON),
             *S(B((3.4, 12.6, 25.85), (4.4, 14.4, 27.65), GOLD), B((3.6, 9.5, 26.4), (4.2, 17.5, 27.1), W), B((3.6, 13.15, 22.7), (4.2, 13.85, 30.8), W)),
             B((10.4, 14.4, 26.2), (11.2, 15.6, 27.3), GOLD)]
        return split(e, 2)
    F.block("castle_ballista", "Castle Ballista", ballista(), shape=(2, 0, 0, 14, 15, 16))

    def bolt(x, z, top, mat=OAK):
        return [B((x - 0.35, 2, z - 0.35), (x + 0.35, top, z + 0.35), mat), B((x - 0.65, top, z - 0.65), (x + 0.65, top + 1.5, z + 0.65), IRON),
                B((x - 0.3, top + 1.5, z - 0.3), (x + 0.3, top + 2.6, z + 0.3), IRON),
                B((x - 1, 3.6, z - 0.1), (x + 1, 6.8, z + 0.1), "linen"), B((x - 0.1, 3.6, z - 1), (x + 0.1, 6.8, z + 1), "linen")]

    def spear(x, z, top, pennon):
        e = [B((x - 0.4, 2, z - 0.4), (x + 0.4, top, z + 0.4), W), B((x - 0.6, top, z - 0.6), (x + 0.6, top + 1, z + 0.6), GOLD),
             B((x - 0.9, top + 1, z - 0.2), (x + 0.9, top + 3.4, z + 0.2), STEEL), B((x - 0.5, top + 3.4, z - 0.2), (x + 0.5, top + 4.6, z + 0.2), STEEL),
             B((x - 0.2, top + 4.6, z - 0.15), (x + 0.2, top + 5.4, z + 0.15), STEEL)]
        if pennon:
            e += [B((x + 0.4, top - 3.5, z - 0.08), (x + 4, top - 0.5, z + 0.08), BLUE), B((x + 4, top - 2.8, z - 0.08), (x + 5.2, top - 1.2, z + 0.08), BLUE),
                  B((x + 0.4, top - 3.9, z - 0.1), (x + 4, top - 3.5, z + 0.1), GOLD), B((x + 0.4, top - 0.5, z - 0.1), (x + 4, top - 0.1, z + 0.1), GOLD)]
        return e

    stand = [B((2, 0, 4.5), (14, 2.5, 11.5), W), B((1.7, 0.7, 4.2), (14.3, 1.5, 11.8), IRON), B((2.6, 2.5, 5.1), (13.4, 2.7, 10.9), SOOT),
             *S(B((1, 0, 3.5), (3, 1, 12.5), W), B((1.2, 0, 7), (2.8, 13, 9), W), B((1, 13, 6.8), (3, 13.8, 9.2), IRON), B((1.4, 13.8, 7.2), (2.6, 14.6, 8.8), GOLD),
                B((1.5, 9.6, 5), (3, 10.8, 11), OAK)),
             B((1.5, 9.6, 5), (14.5, 10.8, 6), OAK), B((1.5, 9.6, 10), (14.5, 10.8, 11), OAK), B((7.2, 9.9, 4.85), (8.8, 10.5, 5), GOLD),
             *[bolt(x, 7, t) for x, t in ((4.3, 15.5), (6.2, 16.5), (8.1, 15), (10, 16.2))], *[bolt(x, 9, t, PINE) for x, t in ((5.2, 17), (7.2, 15.8), (9.1, 17.4))],
             *spear(12, 8.2, 23, True), *spear(11, 9.3, 20.5, False), *spear(3.4, 9, 21.5, False)]
    block("castle_bolt_stand", "Castle Bolt Stand", stand, shape=(1, 0, 4, 15, 16, 12))

    rng = random.Random(7)
    pile = [B((0.5, 0, 0.5), (15.5, 2.5, 2), W), B((0.5, 0, 14), (15.5, 2.5, 15.5), W), *S(B((0.5, 0, 2), (2, 2.5, 14), W)),
            B((2, 0, 2), (14, 0.4, 14), "pine"),
            *S(B((0.2, 0, 0.2), (2.3, 3.6, 2.3), W), B((0.2, 0, 13.7), (2.3, 3.6, 15.8), W), B((0, 2.6, 0), (2.5, 3.2, 2.5), IRON), B((0, 2.6, 13.5), (2.5, 3.2, 16), IRON),
               B((0.7, 3.6, 0.7), (1.8, 4.1, 1.8), GOLD), B((0.7, 3.6, 14.2), (1.8, 4.1, 15.3), GOLD)),
            B((5, 0.6, 0.3), (11, 1.9, 0.5), IRON), B((7.3, 0.8, 0.15), (8.7, 1.7, 0.3), GOLD)]
    for y, cs in ((2.5, (4.1, 8, 11.9)), (5.5, (6.05, 9.95)), (8.5, (8,))):
        for cx in cs:
            for cz in cs:
                pile += ball((cx + rng.uniform(-0.15, 0.15), y, cz + rng.uniform(-0.15, 0.15)), rng.uniform(2.05, 2.3), rng.choice(("keep_rock", "keep_rock", "keep_rock2")))
    pile += ball((13.6, 4.4, 2.6), 1.6, "keep_rock2")                                                # one set on the frame's corner
    block("castle_stone_pile", "Castle Stone Pile", pile, shape=(0.5, 0, 0.5, 15.5, 10, 15.5))

    # ================================================================ the cellar
    def tun(ground, bung):
        e = barrel("z", (8, 9.5), 6.3, 0.5, 15.5, STAVE_Z, bulge=0.6)
        for z in (2.2, 11.8):                                                                        # the cradle
            e += [B((1, 1.2 if ground else -0.2, z), (15, 3, z + 2), W), *S(B((1, 3, z), (3, 6.4, z + 2), W), B((3, 3, z), (4.4, 4.6, z + 2), W),
                                                                              B((0.8, 3.4, z - 0.15), (3.2, 4.1, z + 2.15), IRON))]
        if ground:
            e += S(B((1.3, 0, 0.5), (3.1, 1.2, 15.5), W), B((1.1, 0, 0.2), (3.3, 1.6, 1), IRON))
        e += [B((2, 8.9, 0.2), (14, 10.3, 0.5), W), B((7.1, 3.4, 0.2), (8.9, 8.9, 0.5), W),                # the head's battens
              B((6.3, 11.2, 0.05), (9.7, 14.6, 0.3), BLUE, rot=("z", 45, (8, 12.9, 0.2))),           # the painted mark
              B((7.4, 12.3, -0.05), (8.6, 13.5, 0.06), GOLD, rot=("z", 45, (8, 12.9, 0))),
              B((11.3, 11.4, 0.3), (11.6, 13.2, 0.42), "linen"), B((12, 11.4, 0.3), (12.3, 13.2, 0.42), "linen"), B((12.7, 11.4, 0.3), (13, 13.2, 0.42), "linen"),
              B((7.3, 5, -2.2), (8.7, 6.3, 0.5), GOLD), B((7.6, 6.3, -1.6), (8.4, 7.6, -0.8), GOLD), B((6.9, 7.6, -1.6), (9.1, 8.2, -0.8), GOLD),   # the tap
              B((7.5, 3.9, -2.2), (8.5, 5, -1.2), GOLD), B((6.9, 4.6, 0.1), (9.1, 6.7, 0.5), IRON)]
        if bung:
            e += [B((7.1, 16.2, 7.1), (8.9, 17.2, 8.9), W), B((6.6, 16.3, 6.6), (9.4, 16.6, 9.4), "linen")]
        return e
    F.block("castle_tun", "Castle Tun", [tun(True, True), tun(True, False), tun(False, True)], shape=(1, 0, 0, 15, 16, 16))

    def bottle(a, b, kind):
        r = ("z", 45, (8, 8, 8))
        if kind == 0:
            return []
        if kind == 1:                                                                               # its foot outwards
            return [B((8 + a - 1.25, 8 + b - 1.25, 2.4), (8 + a + 1.25, 8 + b + 1.25, 14), "keep_bottle", rot=r),
                    B((8 + a - 0.4, 8 + b - 0.4, 2.3), (8 + a + 0.4, 8 + b + 0.4, 2.4), "wool_grey", rot=r)]
        return [B((8 + a - 1.25, 8 + b - 1.25, 5), (8 + a + 1.25, 8 + b + 1.25, 14), "keep_bottle", rot=r),      # its neck outwards
                B((8 + a - 0.5, 8 + b - 0.5, 2.6), (8 + a + 0.5, 8 + b + 0.5, 5), "keep_bottle", rot=r),
                B((8 + a - 0.65, 8 + b - 0.65, 2.9), (8 + a + 0.65, 8 + b + 0.65, 3.5), "wax" if kind == 2 else "velvet_red", rot=r),
                B((8 + a - 0.35, 8 + b - 0.35, 2.1), (8 + a + 0.35, 8 + b + 0.35, 2.6), PINE, rot=r)]

    rack = [B((0, 0, 2), (16, 1.5, 16), W), B((0, 14.5, 2), (16, 16, 16), W), *S(B((0, 1.5, 2), (1.5, 14.5, 16), W)), B((1.5, 1.5, 15), (14.5, 14.5, 16), SOOT),
            B((1.5, 1.5, 6), (14.5, 14.5, 15), SOOT, faces=("north",)),
            B((-0.3, 15.2, 1.6), (16.3, 16.4, 16.1), OAK), B((-0.3, -0.01, 1.6), (16.3, 1, 16.1), OAK),          # cornice and plinth
            B((5.5, 14.7, 1.8), (10.5, 15.9, 2), GOLD), B((6.2, 15, 1.7), (9.8, 15.6, 1.8), BLUE),
            *S(B((0.2, 2, 1.8), (1.2, 14, 2), OAK), B((0.4, 13, 1.65), (1, 13.6, 1.8), GOLD), B((0.4, 2.4, 1.65), (1, 3, 1.8), GOLD)),
            # a bottle left on top
            B((10, 16.4, 6), (12, 21, 8), "keep_bottle"), B((10.55, 21, 6.55), (11.45, 23, 7.45), "keep_bottle"), B((10.7, 23, 6.7), (11.3, 23.6, 7.3), PINE),
            B((9.9, 17.5, 5.9), (12.1, 19.5, 8.1), "parchment")]
    for d in (-7.2, -3.6, 0, 3.6, 7.2):
        n = 9.1 - abs(d)
        for a in (45, -45):
            rack.append(B((8 - n, 8 + d - 0.35, 2.3), (8 + n, 8 + d + 0.35, 14), W, rot=("z", a, (8, 8, 8))))
    kinds = random.Random(11)
    for a in (-5.4, -1.8, 1.8, 5.4):
        for b in (-5.4, -1.8, 1.8, 5.4):
            if abs(a) + abs(b) < 8:
                rack += bottle(a, b, 0 if (a, b) == (1.8, -5.4) else kinds.choice((1, 1, 1, 2, 3, 1, 1)))
    block("castle_wine_rack", "Castle Wine Rack", rack, shape=(0, 0, 2, 16, 16, 16))

    def keg_up(cx, cz, h=9.5, r=3.1):
        return barrel("y", (cx, cz), r, 0, h, STAVE_Y) + [B((cx - 0.6, h, cz + 0.6), (cx + 0.6, h + 0.5, cz + 1.8), W),
                                                         B((cx - r * 0.7, h - 0.02, cz - r * 0.7), (cx + r * 0.7, h + 0.06, cz + r * 0.7), OAK, faces=("up",))]

    def keg_ly(cx, cy, z0=3, z1=13, r=3.1, tap=False):
        e = barrel("z", (cx, cy), r, z0, z1, STAVE_Z) + [B((cx - 0.5, cy + r + 0.4, 7.4), (cx + 0.5, cy + r + 1, 8.6), W),
                                                        B((cx - 1.2, cy + 0.9, z0 - 0.12), (cx + 1.2, cy + 1.5, z0), BLUE), B((cx - 0.4, cy + 1, z0 - 0.2), (cx + 0.4, cy + 1.4, z0 - 0.1), GOLD)]
        if tap:
            e += [B((cx - 0.45, cy - 2, z0 - 1.8), (cx + 0.45, cy - 1.1, z0), GOLD), B((cx - 0.3, cy - 1.1, z0 - 1.5), (cx + 0.3, cy - 0.2, z0 - 0.9), GOLD),
                  B((cx - 0.9, cy - 0.2, z0 - 1.5), (cx + 0.9, cy + 0.2, z0 - 0.9), GOLD), B((cx - 0.35, cy - 2.7, z0 - 1.8), (cx + 0.35, cy - 2, z0 - 1.1), GOLD)]
        return e

    def chocks(cx, z0=4, z1=12, w=3.4, h=2):
        return [e for z in (z0, z1 - 1.5) for e in (B((cx - w, 0, z), (cx + w, 0.8, z + 1.5), W), B((cx - w, 0.8, z), (cx - w + 1.3, h, z + 1.5), W),
                                                    B((cx + w - 1.3, 0.8, z), (cx + w, h, z + 1.5), W))]

    keg1 = keg_up(8, 8.5) + [B((7, 9.56, 6.2), (9, 9.9, 7.4), "linen"), *tankard(11.3, 0, 2.2, False)]
    keg2 = keg_up(4.8, 6) + keg_up(11.2, 10.6, h=10.5) + tankard(9.9, 10.56, 9.3) + [B((3.6, 9.56, 4.6), (5.6, 9.8, 6.4), "parchment")]
    keg3 = keg_ly(8, 4.6, tap=True) + chocks(8) + tankard(1.2, 0, 0.6)
    keg4 = keg_ly(4.3, 4.3) + keg_ly(11.7, 4.3, z0=3.6, z1=13.6) + keg_ly(8, 10.2, z0=2.6, z1=12.6, tap=True) + chocks(8, w=7.6, h=2.4) + [
        B((7.2, 0.8, 4), (8.8, 1.9, 5.5), W), B((7.2, 0.8, 10.5), (8.8, 1.9, 12), W)]
    F.block("castle_keg", "Castle Keg", [flat(keg1), flat(keg2), flat(keg3), flat(keg4)], shape=(1, 0, 1, 15, 11, 15))

    # ================================================================ the dungeon
    def cell_door():
        e = [B((0, 0, 6.5), (16, 1, 9.5), BSTONE), *S(B((0, 1, 6.75), (1.6, 16, 9.25), BLK), B((0, 16, 6.75), (1.6, 30, 9.25), BLK)), B((0, 30, 6.75), (16, 32, 9.25), BLK),
             *S(B((1.6, 27.5, 7), (3.4, 30, 9), BLK), B((3.4, 28.8, 7), (5, 30, 9), BLK)),                 # the head's haunches
             B((1.6, 2.8, 7.2), (14.4, 4.4, 8.8), IRON), B((1.6, 14.6, 7.2), (14.4, 16.2, 8.8), IRON), B((1.6, 25, 7.2), (14.4, 26.6, 8.8), IRON),
             B((6, 30.4, 6.6), (10, 31.6, 6.75), GOLD), B((7.4, 30.6, 6.5), (8.6, 31.4, 6.6), BLK)]
        for i, x in enumerate((2.6, 4.8, 7, 9.2, 11.4, 13.6)):
            e += [B((x - 0.45, 1, 7.55), (x + 0.45, 16, 8.45), RUST), B((x - 0.45, 16, 7.55), (x + 0.45, 28.8 if 0 < i < 5 else 27.5, 8.45), RUST)]
            e += [B((x - 0.35, y, 7.05), (x + 0.35, y + 0.7, 7.2), STEEL) for y in (3.25, 15.05, 25.45)]
        e += [B((4.3, 5.5, 7.3), (9.7, 6.3, 8.7), IRON), B((4.3, 9.4, 7.3), (9.7, 10.2, 8.7), IRON), B((5, 5.2, 7), (9, 5.6, 7.3), IRON),   # the hatch for the bowl
              # the lock: a box on the bars, its bolt shot into the frame
              B((10.2, 9.5, 6.3), (14.6, 14.4, 9.7), BLK), B((9.9, 9.2, 6.5), (14.9, 9.9, 9.5), IRON), B((9.9, 14, 6.5), (14.9, 14.7, 9.5), IRON),
              B((11.6, 11, 6.15), (13.2, 13.2, 6.3), GOLD), B((12.15, 11.4, 6.05), (12.65, 12.6, 6.16), SOOT), B((11.95, 12.2, 6.05), (12.85, 12.8, 6.16), SOOT),
              B((9.2, 11.4, 6.9), (10.2, 12.4, 7.5), STEEL), B((10.5, 9.9, 6.15), (10.9, 10.3, 6.3), STEEL), B((13.9, 13.6, 6.15), (14.3, 14, 6.3), STEEL),
              *chain(11, 5.6, 9.4, 6.6), B((10.3, 3.9, 6.2), (11.7, 5.7, 7), IRON), B((10.6, 5.72, 6.4), (11.4, 6.5, 6.8), STEEL),       # a spare padlock on a chain
              B((-0.2, 6, 6.4), (2.4, 7.4, 7), IRON), B((-0.2, 22, 6.4), (2.4, 23.4, 7), IRON), B((0.2, 5.6, 6.1), (1, 7.8, 6.5), STEEL), B((0.2, 21.6, 6.1), (1, 23.8, 6.5), STEEL)]
        return split(e, 1)
    F.block("castle_cell_door", "Castle Cell Door", cell_door(), shape=(0, 0, 6.75, 16, 16, 9.25))

    # the grille beside and over it, bar for bar the door's own (vanilla bars will not join a door): its foot on a sill, and the run above
    def cell_bars(foot):
        e = [B((1.14 + 2.286 * i - 0.45, 1 if foot else 0, 7.55), (1.14 + 2.286 * i + 0.45, 16, 8.45), RUST) for i in range(7)]
        if foot:
            return e + [B((0, 0, 6.5), (16, 1, 9.5), BSTONE), B((0, 2.8, 7.2), (16, 4.4, 8.8), IRON), B((0, 14.6, 7.2), (16, 16, 8.8), IRON)]
        return e + [B((0, 9, 7.2), (16, 10.6, 8.8), IRON)]
    F.block("castle_cell_bars", "Castle Cell Bars", [cell_bars(True), cell_bars(False)], shape=(0, 0, 6.75, 16, 16, 9.25))

    def cuff(yt, rot):
        return [B((5.9, yt - 0.8, 13.8), (10.1, yt, 15.2), STEEL, rot=rot), B((5.9, yt - 4.3, 13.8), (10.1, yt - 3.5, 15.2), STEEL, rot=rot),
                B((5.9, yt - 3.5, 13.8), (6.7, yt - 0.8, 15.2), IRON, rot=rot), B((9.3, yt - 3.5, 13.8), (10.1, yt - 0.8, 15.2), IRON, rot=rot),
                B((5.4, yt - 2.9, 14.1), (5.9, yt - 1.4, 14.9), RUST, rot=rot), B((10.1, yt - 3.1, 14), (11.1, yt - 1.2, 15), BLK, rot=rot),
                B((10.35, yt - 2.4, 13.9), (10.85, yt - 1.9, 14), GOLD, rot=rot)]

    rl, rr = ("z", -22.5, (8, 10.2, 14.5)), ("z", 22.5, (8, 10.2, 14.5))
    shackles = [B((5, 11.2, 15.4), (11, 15.6, 16), BLK), B((5.6, 10.6, 15.5), (10.4, 11.2, 16), BLK), B((5.6, 15.6, 15.5), (10.4, 16, 16), BLK),
                *[B((x, y, 15.2), (x + 0.7, y + 0.7, 15.4), STEEL) for x in (5.4, 9.9) for y in (11.6, 14.5)],
                B((7.1, 12.8, 13.9), (8.9, 14.2, 15.4), IRON), B((7.5, 13.2, 13.5), (8.5, 13.8, 13.9), STEEL),
                B((6.3, 12.9, 14.2), (9.7, 13.5, 14.8), RUST), B((6.3, 9.7, 14.2), (9.7, 10.3, 14.8), RUST),        # the ring
                B((6.3, 10.3, 14.2), (6.9, 12.9, 14.8), RUST), B((9.1, 10.3, 14.2), (9.7, 12.9, 14.8), RUST),
                *chain(8, 4.6, 10, 14.5, rl, RUST), *cuff(5, rl), *chain(8, 6.8, 10, 14.5, rr, RUST), *cuff(7.2, rr)]
    block("castle_shackles", "Castle Shackles", shackles, shape=(3, 0, 13.5, 13, 16, 16), collide=False)

    def cot():
        e = [*S(B((1.2, 0, 0.3), (3.2, 5.5, 2.3), PINE), B((1.2, 0, 29.7), (3.2, 4.6, 31.7), PINE), B((1.4, 2.8, 2.3), (2.9, 4.6, 16), PINE), B((1.4, 2.8, 16), (2.9, 4.6, 29.7), PINE)),
             B((3.2, 4.4, 0.6), (12.8, 8.4, 1.5), PINE), B((3.5, 6.6, 0.4), (9.5, 9.4, 1.3), OAK), B((3.2, 2.6, 30.2), (12.8, 4.4, 31.2), PINE),
             *[B((2.9, 3.4, z), (13.1, 4.4, z + w), PINE if i % 2 else OAK) for i, (z, w) in enumerate(((2.4, 4.4), (7.1, 3.9), (11.3, 4.5), (16.1, 4.2), (20.6, 4.6), (25.5, 4)))],
             B((2.3, 4.4, 2), (13.7, 5.9, 16), "straw"), B((2.3, 4.4, 16), (13.7, 5.6, 26.6), "straw"),            # the straw, spilling
             B((1, 4.2, 5), (2.3, 5.2, 9), "straw"), B((13.7, 4, 19), (15, 5, 24), "straw"), B((0.4, 0, 6), (3, 0.3, 10.5), "straw"), B((12.5, 0, 20), (15.6, 0.3, 26), "straw"),
             B((4, 0, 31.5), (9, 0.25, 32), "straw"), B((3.2, 5.9, 2.4), (12.8, 7.4, 7.2), "keep_sack"), B((5.5, 7.4, 3), (10.5, 7.8, 6.6), "keep_sack"),   # a sack for a pillow
             B((3.6, 6.2, 4.5), (4, 6.9, 5.1), ROPE), B((12.8, 6.2, 4.5), (13.6, 6.9, 5.1), "keep_sack"),
             # the thin blanket, thrown back in a heap, patched, frayed at the foot
             B((2, 5.6, 17.5), (14, 6.2, 26), "wool_grey"), B((2.4, 6.2, 16.2), (13.6, 7.3, 19), "wool_grey"), B((3.6, 7.3, 16.8), (10.5, 7.8, 18.4), "wool_grey"),
             B((2, 5.9, 13.6), (8.5, 6.4, 16), "wool_grey"), B((1.2, 3.2, 18), (1.4, 6.2, 25.5), "wool_grey"), B((1.15, 3.15, 17.9), (1.45, 3.6, 25.6), "linen"),
             *[B((x, 5.3, 26), (x + 0.7, 6, 26.8), "wool_grey") for x in (2.4, 4.6, 6.8, 9, 11.2, 13.2)],
             B((8.6, 6.2, 20.5), (11, 6.26, 23), "leather", faces=("up",)), B((8.4, 6.22, 21.5), (8.7, 6.3, 22), "linen"), B((10.9, 6.22, 21.2), (11.2, 6.3, 21.7), "linen"),
             B((4, 6.2, 23.5), (5.6, 6.26, 25), "linen", faces=("up",)),
             # his bowl and a crust on the bare boards
             B((4.2, 4.4, 27), (7.4, 5.5, 29.8), OAK), B((4.6, 5.4, 27.4), (7, 5.56, 29.4), "keep_foam", faces=("up",)), B((6.2, 5.56, 28), (9.4, 5.8, 28.4), W),
             B((9.4, 4.4, 27.4), (11.6, 5.3, 29), "food", uv={f: (0, 0, 4, 4) for f in FACES}),
             B((13.3, 2.6, 29.4), (15.2, 3.8, 32), IRON), *chain(15.6, 0.4, 3.4, 30.7), B((14.6, 0, 27.5), (16.6, 0.5, 30), IRON)]   # a ring and chain on the foot
        return split(e, 2, order=(1, 0))
    F.block("castle_prison_cot", "Castle Prison Cot", cot(), shape=(1, 0, 0, 15, 6.5, 16))

    stocks = [*S(B((0.3, 0, 2), (3.2, 1.6, 14), W), B((0.8, 1.6, 6.5), (2.8, 21, 9.5), W), B((0.5, 21, 6.2), (3.1, 22, 9.8), IRON), B((1.1, 22, 6.8), (2.5, 23, 9.2), W),
                 B((1.3, 1.3, 2.5), (2.3, 2.5, 8.5), W, rot=("x", -45, (1.8, 1.6, 2.5))), B((1.3, 1.3, 7.5), (2.3, 2.5, 13.5), W, rot=("x", 45, (1.8, 1.6, 13.5))),
                 B((0.6, 10.6, 6.3), (3, 11.4, 9.7), IRON)),
              B((-1, 11.4, 7), (17, 14, 9), OAK), B((-1, 17, 7), (17, 19.6, 9), OAK),                         # the two boards, the holes between
              *[B((a, 14, 7), (b, 17, 9), OAK) for a, b in ((-1, 2.6), (4.8, 6.3), (9.7, 11.2), (13.4, 17))],
              *[B((a, 15.4, 6.9), (b, 15.6, 9.1), SOOT) for a, b in ((-1.1, 2.58), (4.82, 6.28), (9.72, 11.18), (13.42, 17.1))],
              B((-1.4, 13.6, 6.7), (-0.2, 17.4, 9.3), IRON), B((-1.6, 14.9, 6.5), (0, 16.1, 9.5), STEEL),        # the hinge
              B((15.6, 13.2, 6.6), (17.3, 17.8, 7), IRON), B((16, 14.4, 6.1), (17, 15, 6.6), STEEL),             # the hasp, the padlock
              B((15.4, 11.6, 5.7), (17.6, 14.2, 6.6), BLK), B((16.1, 12.4, 5.6), (16.9, 13.2, 5.7), GOLD), B((15.7, 14.2, 5.9), (16.1, 15, 6.4), STEEL), B((16.9, 14.2, 5.9), (17.3, 15, 6.4), STEEL),
              *[B((x, 11.8, 6.85), (x + 0.8, 19.2, 7), IRON) for x in (0, 15.2)], *[B((x, y, 6.75), (x + 0.5, y + 0.5, 6.86), STEEL) for x in (0.15, 15.35) for y in (12.4, 18.2)],
              B((10.6, 17.8, 6.8), (12.2, 19, 7), "velvet_red"), B((11.2, 16.6, 6.85), (11.7, 17.8, 7), "velvet_red"), B((4.4, 12, 6.85), (5.3, 12.8, 7), "velvet_red"),   # what the crowd threw
              B((4, 0, 3), (6, 1.4, 4.8), "velvet_red"), B((4.6, 1.4, 3.6), (5.2, 1.8, 4.2), W)]
    block("castle_stocks", "Castle Stocks", stocks, shape=(0, 0, 6, 16, 19.5, 10))

    def sarcophagus():
        e = [B((0, 0, 0), (16, 2.5, 16), BSTONE), B((0, 0, 16), (16, 2.5, 32), BSTONE), B((0.7, 2.5, 0.7), (15.3, 3.8, 16), BSTONE), B((0.7, 2.5, 16), (15.3, 3.8, 31.3), BSTONE),
             B((1.6, 3.8, 1.6), (14.4, 10, 16), ASHLAR), B((1.6, 3.8, 16), (14.4, 10, 30.4), ASHLAR),
             B((1.2, 3.8, 1.2), (14.8, 4.8, 16), STONE), B((1.2, 3.8, 16), (14.8, 4.8, 30.8), STONE),              # the chest's foot and lid mouldings
             B((0.9, 10, 0.9), (15.1, 11.4, 16), STONE), B((0.9, 10, 16), (15.1, 11.4, 31.1), STONE), B((1.7, 11.4, 1.7), (14.3, 12.1, 16), STONE), B((1.7, 11.4, 16), (14.3, 12.1, 30.3), STONE),
             B((0.85, 10.5, 0.85), (15.15, 10.8, 16), GOLD), B((0.85, 10.5, 16), (15.15, 10.8, 31.15), GOLD)]
        for z in (1.4, 8.4, 15.4, 22.4, 29.4):                                                       # pilasters, a shield in each bay
            e += S(B((1.2, 4.8, z), (1.6, 10, z + 1.2), STONE))
        for i, z in enumerate((4.2, 11.2, 18.2, 25.2)):
            e += S(B((1.35, 6, z), (1.6, 8.8, z + 2.8), BLUE if i % 2 == 0 else GOLD), B((1.35, 5.3, z + 0.7), (1.6, 6, z + 2.1), BLUE if i % 2 == 0 else GOLD),
                   B((1.25, 6.9, z + 0.9), (1.36, 7.9, z + 1.9), GOLD if i % 2 == 0 else BLUE))
        e += [B((1.2, 4.8, 1.2), (2.4, 10, 1.6), STONE), B((13.6, 4.8, 1.2), (14.8, 10, 1.6), STONE), B((6, 5.6, 1.35), (10, 9, 1.6), GOLD), B((7, 6.4, 1.25), (9, 8.2, 1.36), BLUE),
              # the king: a pillow, his crowned head to the north, hands on the sword, a hound at his feet
              B((4.6, 12.1, 2.2), (11.4, 13.2, 7), STONE), B((4.3, 12.4, 2.9), (4.6, 12.9, 3.4), GOLD), B((11.4, 12.4, 2.9), (11.7, 12.9, 3.4), GOLD),
              B((6.4, 13.2, 3.2), (9.6, 15.8, 6.4), "wax"), B((7.6, 15.8, 4.6), (8.4, 16.2, 5.4), "wax"), B((6.8, 13.2, 6.4), (9.2, 14.6, 7.4), "wax"),   # head, nose, beard
              B((6.1, 13, 2.7), (9.9, 16.1, 3.7), GOLD), *[B((x, y, 2.1), (x + 0.7, y + 0.7, 2.7), GOLD) for x, y in ((6.1, 15.4), (7.65, 15.4), (9.2, 15.4), (6.1, 13.9), (9.2, 13.9))],
              B((7.75, 15.5, 2), (8.25, 16, 2.1), BLUE),
              B((4.4, 12.1, 7.2), (11.6, 14.8, 13.4), "wax"), B((4.8, 12.1, 13.4), (11.2, 14.5, 16), "wax"), B((4.9, 12.1, 16), (11.1, 14.3, 20), "wax"),
              B((4.7, 14.3, 16.4), (11.3, 14.6, 17.4), GOLD), B((4.8, 14.1, 19.4), (11.2, 14.4, 20.1), GOLD), B((5.1, 12.6, 26.3), (5.3, 13.4, 27.5), GOLD), B((10.7, 12.6, 26.3), (10.9, 13.4, 27.5), GOLD),            # the body in its robe
              B((5, 12.1, 20), (7.8, 14, 27), "wax"), B((8.2, 12.1, 20), (11, 14, 27), "wax"), B((5.2, 12.1, 26.2), (7.6, 15.6, 27.6), "wax"), B((8.4, 12.1, 26.2), (10.8, 15.6, 27.6), "wax"),
              B((3.6, 12.1, 7.6), (4.9, 14.2, 13.5), "wax"), B((11.1, 12.1, 7.6), (12.4, 14.2, 13.5), "wax"),        # arms, hands
              B((4.4, 14.2, 11.4), (7.2, 15.2, 13.2), "wax"), B((8.8, 14.2, 11.4), (11.6, 15.2, 13.2), "wax"), B((6.6, 14.8, 11.6), (9.4, 15.9, 13.4), "wax"),
              B((4.4, 14.8, 7.2), (11.6, 15, 8), GOLD), B((7.3, 14.8, 8), (8.7, 15, 9.4), GOLD),                    # a collar
              B((7.4, 14.8, 9.6), (8.6, 15.7, 11.6), GOLD), B((7.6, 15.3, 10.2), (8.4, 15.8, 10.8), BLUE),           # the sword: pommel, guard, blade
              B((5.6, 14.9, 13.4), (10.4, 15.6, 14.3), GOLD), B((7.3, 14.8, 14.3), (8.7, 15.2, 16), STEEL), B((7.3, 14.3, 16), (8.7, 14.9, 25), STEEL), B((7.6, 14, 25), (8.4, 14.5, 26.4), STEEL),
              B((7.85, 14.9, 16.5), (8.15, 15, 24), IRON),
              B((5.4, 12.1, 27.8), (10.6, 14.4, 30), "keep_rock"), B((4.2, 12.6, 28), (5.6, 15, 29.8), "keep_rock"), B((3.7, 12.9, 28.4), (4.3, 13.9, 29.4), "keep_rock"),   # the hound
              B((4.3, 15, 28.1), (4.9, 15.7, 28.6), "keep_rock"), B((4.3, 15, 29.2), (4.9, 15.7, 29.7), "keep_rock"), B((10.6, 12.6, 28.6), (12, 13.2, 29.2), "keep_rock")]
        return split(e, 2, order=(1, 0))
    F.block("castle_sarcophagus", "Castle Sarcophagus", sarcophagus(), shape=(0, 0, 0, 16, 12, 16))

    def bell():
        BR, hub = "keep_bronze", (-3.3, 28.5, 8)
        e = [*S(B((-2, 0, 1), (0, 2, 15), W), B((-2, 2, 6.5), (0, 16, 9.5), W), B((-2, 16, 6.5), (0, 27, 9.5), W),      # the frame
                B((-1.5, 1.6, 1.8), (-0.5, 2.8, 8.8), W, rot=("x", -45, (-1, 2, 1.8))), B((-1.5, 1.6, 7.2), (-0.5, 2.8, 14.2), W, rot=("x", 45, (-1, 2, 14.2))),
                B((-2.3, 27, 6.2), (0.3, 28, 9.8), IRON), B((-2.2, 12, 6.3), (0.2, 13, 9.7), IRON),
                B((-2.6, 28, 7.2), (-0.2, 29.4, 8.8), STEEL)),
             B((0.2, 26.6, 5.6), (15.8, 31, 10.4), W), B((2, 31, 6), (14, 32.2, 10), W),                           # the headstock
             *[B((x, 26.4, 5.4), (x + 1, 32.4, 10.6), IRON) for x in (3, 12)], B((6.4, 26.4, 5.4), (9.6, 32.4, 10.6), IRON), B((7.2, 32.4, 7.2), (8.8, 33.2, 8.8), GOLD),
             B((-4.2, 28, 7.5), (-2.6, 29, 8.5), GOLD),
             # the wheel and its rope
             *[B((-3.6, 28.5 + s * 5.5 - 0.4, 5.5), (-3, 28.5 + s * 5.5 + 0.4, 10.5), W, rot=r and ("x", r, hub)) for s in (1, -1) for r in (None, 45, -45)],
             *[B((-3.6, 26, 8 + s * 5.5 - 0.4), (-3, 31, 8 + s * 5.5 + 0.4), W) for s in (1, -1)],
             B((-3.5, 23, 7.6), (-3.1, 34, 8.4), OAK), B((-3.5, 28.1, 2.5), (-3.1, 28.9, 13.5), OAK),
             B((-3.5, 23, 7.6), (-3.1, 34, 8.4), OAK, rot=("x", 45, hub)), B((-3.5, 28.1, 2.5), (-3.1, 28.9, 13.5), OAK, rot=("x", 45, hub)),
             B((-3.7, 16, 1.6), (-3.1, 27, 2.2), ROPE), B((-3.7, 1.5, 1.6), (-3.1, 16, 2.2), ROPE),
             B((-4, 7, 1.3), (-2.8, 11, 2.5), BLUE), B((-4.1, 6.5, 1.2), (-2.7, 7, 2.6), GOLD), B((-4.1, 11, 1.2), (-2.7, 11.5, 2.6), GOLD), B((-3.9, 0.6, 1.4), (-2.9, 1.5, 2.4), GOLD),
             # the bell: crown, shoulder, waist, the gold band of the founder's words, the lip, the clapper
             B((6.8, 25, 6.8), (9.2, 26.6, 9.2), IRON), *S(B((5.6, 24.4, 7.3), (6.8, 26.6, 8.7), IRON)),
             *cyl("y", (8, 8), 3.3, 23, 25, BR), *cyl("y", (8, 8), 4, 20.5, 23, BR), *cyl("y", (8, 8), 4.5, 18.8, 20.5, BR), *cyl("y", (8, 8), 4.75, 17.6, 18.8, GOLD),
             *cyl("y", (8, 8), 4.6, 16, 17.6, BR), *cyl("y", (8, 8), 5, 13.5, 16, BR), *cyl("y", (8, 8), 5.6, 11.6, 13.5, BR), *cyl("y", (8, 8), 5.85, 12.3, 12.8, GOLD),
             *cyl("y", (8, 8), 6.5, 10, 11.6, BR), *cyl("y", (8, 8), 5.4, 9.95, 10.4, SOOT),
             B((7.6, 6.5, 7.6), (8.4, 10, 8.4), IRON), *ball((8, 5.6, 8), 1.4, IRON),
             B((7.2, 21.2, 3.9), (8.8, 22.6, 4.05), GOLD), B((7.6, 20.6, 3.9), (8.4, 21.2, 4.05), GOLD)]             # the founder's mark
        return split(e, 1)
    F.block("castle_bell", "Castle Bell", bell(), shape=(0, 0, 2, 16, 16, 14))

    # ================================================================ the yards
    kennel = [B((1.5, 0, 3), (14.5, 1, 16), W), *S(B((1.5, 1, 3), (2.5, 9, 16), OAK), B((2.5, 1, 3), (5, 9, 4), OAK), B((5, 6.4, 3), (6, 7.6, 4), OAK),
                                                 B((1.2, 0, 2.7), (2.8, 9, 4.3), W), B((1.2, 0, 14.7), (2.8, 9, 16.2), W)),
              B((2.5, 1, 15), (13.5, 9, 16), OAK), B((5, 7.6, 3), (11, 9, 4), OAK), B((2.6, 1, 4.5), (13.4, 9, 14.9), SOOT),
              B((4.6, 0.9, 2.6), (11.4, 1.3, 3.2), W), B((2.5, 1, 4), (13.5, 2, 6), "straw"), B((5, 1, 1.6), (11, 1.7, 4.4), "straw"), B((6, 0, 0.6), (9.5, 0.3, 2.2), "straw"),
              B((4, 0, 1.2), (5.5, 0.25, 2.8), "straw"),
              B((6.5, 9.4, 2.75), (9.5, 10.8, 3), GOLD), B((7, 9.7, 2.65), (9, 10.5, 2.76), BLUE),                    # the hound's name
              B((7, 15.3, 1.6), (9, 16.3, 17.4), W), B((7.4, 16.3, 1.4), (8.6, 17, 2.6), GOLD),
              B((-0.2, 5, 4.5), (1.5, 6, 5.5), IRON), *chain(0.3, 0.3, 5.2, 5), B((-0.6, 0, 3.4), (1.6, 0.4, 6), IRON),    # a ring and the hound's chain
              # the bowl, a bone
              B((10.2, 0, 0), (14.2, 0.6, 3), STEEL), B((9.8, 0.6, -0.3), (14.6, 1.6, 3.3), STEEL), B((10.3, 1.5, 0.2), (14.1, 1.65, 2.8), "keep_water", faces=("up",)),
              B((2, 0, -0.2), (4.6, 0.6, 0.4), "wax"), B((1.6, 0, -0.5), (2.2, 0.8, 0.7), "wax"), B((4.4, 0, -0.5), (5, 0.8, 0.7), "wax")]
    for i in range(5):                                                                              # the shingle roof, its gable to the north
        kennel.append(B((0.3 + i * 1.45, 9 + i * 1.3, 2), (15.7 - i * 1.45, 10.3 + i * 1.3, 17), "keep_shingle"))
    kennel += [B((0.1, 8.7, 1.8), (15.9, 9.3, 2.1), W), *S(B((0.1, 8.7, 1.8), (0.5, 9.3, 17.2), W))]
    block("castle_kennel", "Castle Kennel", kennel, shape=(1, 0, 3, 15, 15, 16))

    def dove(x, y, z, north):
        def T(lo, hi, mat):  # drawn looking north; looking west: x and z changed over
            if north:
                return B((x + lo[0], y + lo[1], z + lo[2]), (x + hi[0], y + hi[1], z + hi[2]), mat)
            return B((x + lo[2], y + lo[1], z + lo[0]), (x + hi[2], y + hi[1], z + hi[0]), mat)
        return [T((-0.9, 0.3, -1.5), (0.9, 1.9, 1.5), "wax"), T((-0.6, 1.6, -2.2), (0.6, 2.9, -1), "wax"), T((-0.2, 2, -2.7), (0.2, 2.3, -2.2), "ember"),
                T((-0.7, 0.9, 1.5), (0.7, 1.4, 2.7), "wool_grey"), T((-1.05, 0.7, -0.6), (1.05, 1.7, 1.3), "linen"), T((-0.62, 2.2, -1.9), (0.62, 2.5, -1.6), SOOT),
                T((-0.5, 0, -0.3), (-0.2, 0.3, 0), "ember"), T((0.2, 0, -0.3), (0.5, 0.3, 0), "ember")]

    def dovecote():
        P = "keep_plaster"
        e = [B((7, 0, 7), (9, 16, 9), W), B((7, 16, 7), (9, 18, 9), W), B((3, 0, 7.2), (13, 1.2, 8.8), W), B((7.2, 0, 3), (8.8, 1.2, 13), W),
             B((6.6, 5.5, 6.6), (9.4, 6.3, 9.4), IRON),
             *S(B((3.5, 0.8, 7.5), (9, 1.8, 8.5), W, rot=("z", 45, (3.5, 1, 8))), B((2.4, 12, 7.5), (8.2, 13, 8.5), W, rot=("z", -45, (8.2, 12.5, 8)))),
             B((7.5, 0.8, 3.5), (8.5, 1.8, 9), W, rot=("x", -45, (8, 1, 3.5))), B((7.5, 0.8, 7), (8.5, 1.8, 12.5), W, rot=("x", 45, (8, 1, 12.5))),
             B((7.5, 12, 2.4), (8.5, 13, 8.2), W, rot=("x", 45, (8, 12.5, 8.2))), B((7.5, 12, 7.8), (8.5, 13, 13.6), W, rot=("x", -45, (8, 12.5, 7.8))),
             B((1.5, 17.2, 1.5), (14.5, 18.2, 14.5), W), B((3, 18.2, 3), (13, 27, 13), P),                           # the floor, the cote
             *[B((x, 18.2, z), (x + 1.2, 27, z + 1.2), W) for x in (2.6, 12.2) for z in (2.6, 12.2)],
             B((2.2, 22.4, 2.2), (13.8, 22.9, 13.8), OAK), B((2.6, 26.4, 2.6), (13.4, 27, 13.4), W)]                 # the upper landing ledge
        for y in (18.6, 23.2):                                                                      # the pigeonholes
            for a in (5.1, 8.9):
                e += [B((a, y, 2.9), (a + 2, y + 2.2, 3), SOOT, faces=("north",)), B((a + 0.5, y + 2.2, 2.9), (a + 1.5, y + 2.9, 3), SOOT, faces=("north",)),
                      B((2.9, y, a), (3, y + 2.2, a + 2), SOOT, faces=("west",)), B((2.9, y + 2.2, a + 0.5), (3, y + 2.9, a + 1.5), SOOT, faces=("west",)),
                      B((13, y, a), (13.1, y + 2.2, a + 2), SOOT, faces=("east",)), B((a, y, 13), (a + 2, y + 2.2, 13.1), SOOT, faces=("south",))]
        for i, (inset, y0, y1) in enumerate(((1.2, 27, 28.2), (2.5, 28.2, 29.8), (3.8, 29.8, 31.4), (5, 31.4, 33), (6.1, 33, 34.6), (7, 34.6, 36.2))):
            e.append(B((inset, y0, inset), (16 - inset, y1, 16 - inset), "keep_slate"))
        e += [B((7.3, 36.2, 7.3), (8.7, 37.4, 8.7), GOLD), B((7.7, 37.4, 7.7), (8.3, 39, 8.3), GOLD), B((6.8, 38, 7.85), (9.2, 38.3, 8.15), GOLD),
              *dove(6.2, 22.9, 1.6, True), *dove(1.6, 18.2, 10.5, False), B((9.6, 18.2, 1.7), (11.2, 18.5, 2.6), "straw")]
        return split(e, 1)
    F.block("castle_dovecote", "Castle Dovecote", dovecote(), shape=(4, 0, 4, 12, 16, 12))

    def banner():
        e = [B((3.5, 0, 7), (12.5, 1, 9), BLK), B((7, 0, 3.5), (9, 1, 12.5), BLK), B((6.2, 1, 6.2), (9.8, 2.2, 9.8), BLK), B((6.8, 2.2, 6.8), (9.2, 3.2, 9.2), GOLD),
             *[B((x, 0, z), (x + 1.4, 1.5, z + 1.4), GOLD) for x, z in ((2.9, 7.3), (11.7, 7.3), (7.3, 2.9), (7.3, 11.7))],
             B((7.5, 3.2, 7.5), (8.5, 16, 8.5), BLK), B((7.5, 16, 7.5), (8.5, 30.6, 8.5), BLK),
             B((7.2, 9, 7.2), (8.8, 9.8, 8.8), GOLD), B((7.2, 20, 7.2), (8.8, 20.8, 8.8), GOLD),
             B((1.2, 29.2, 7.2), (14.8, 30.2, 8), GOLD), *S(B((0.5, 28.9, 6.9), (1.6, 30.5, 8.3), GOLD), B((0.8, 25, 7.4), (1.2, 28.9, 7.8), GOLD), B((0.5, 23.2, 7.1), (1.5, 25, 8.1), BLUE),
                                                         B((0.45, 24.6, 7.05), (1.55, 25.05, 8.15), GOLD)),
             B((7, 30.6, 7), (9, 31.6, 9), GOLD), B((7.2, 31.6, 7.7), (8.8, 34.4, 8.3), GOLD), B((7.6, 34.4, 7.7), (8.4, 35.8, 8.3), GOLD),      # the spear-point finial
             B((6.6, 32.4, 7.75), (9.4, 33.2, 8.25), GOLD),
             B((2, 16, 6.9), (14, 29.2, 7.2), "keep_standard_hi"), B((2, 5, 6.9), (14, 16, 7.2), "keep_standard_lo"),   # the cloth, its two tails, the fringe
             B((2, 3, 6.9), (6, 5, 7.2), "keep_standard_lo"), B((10, 3, 6.9), (14, 5, 7.2), "keep_standard_lo"),
             *[B((x, 2.2, 6.85), (x + 0.6, 3, 7.25), GOLD) for x in (2, 3.1, 4.2, 5.3, 10.1, 11.2, 12.3, 13.4)], *[B((x, 4.2, 6.85), (x + 0.6, 5, 7.25), GOLD) for x in (6.5, 7.7, 8.9)],
             B((2.4, 29.1, 6.8), (3.6, 30.6, 7.3), BLUE), B((12.4, 29.1, 6.8), (13.6, 30.6, 7.3), BLUE), B((7.4, 29.1, 6.8), (8.6, 30.6, 7.3), BLUE)]   # the loops over the bar
        return split(e, 1)
    F.block("castle_banner_stand", "Castle Banner Stand", banner(), shape=(5, 0, 5, 11, 16, 11))

    pump = [B((2, 0, 5.9), (14, 4.6, 15.5), ASHLAR), B((2.8, 4.6, 6.6), (13.2, 5.6, 14.7), STONE), B((1.6, 0, 5.5), (14.4, 1.2, 15.9), BSTONE),
            *cyl("y", (8, 10.5), 2.6, 5.6, 6.6, BLK), *cyl("y", (8, 10.5), 1.9, 6.6, 15, BLK), *cyl("y", (8, 10.5), 2.15, 9.5, 10.2, GOLD), *cyl("y", (8, 10.5), 2.5, 15, 16, BLK),
            *cyl("y", (8, 10.5), 1.5, 16, 16.8, IRON), B((7.6, 16.8, 10.1), (8.4, 20, 10.9), STEEL), B((7.3, 20, 9.8), (8.7, 21, 11.2), IRON),     # the rod
            B((7.1, 11.6, 2.4), (8.9, 13.4, 9), BLK), B((7.1, 10.4, 2.4), (8.9, 11.6, 3.8), BLK), B((6.9, 11.4, 6.5), (9.1, 13.6, 7.2), GOLD),    # the spout
            B((7.7, 4.4, 2.8), (8.3, 10.4, 3.4), "keep_water"),
            B((9.9, 13, 9.6), (11.4, 16.5, 11.4), IRON), B((10.2, 18, 10), (11, 20.6, 11), IRON),                # the handle's fork and link
            B((7.4, 20.1, 10.1), (11, 20.9, 10.9), IRON),
            B((10, 15.4, 10.1), (20.5, 16.4, 10.9), BLK, rot=("z", -22.5, (10.6, 15.9, 10.5))), B((17.5, 15.1, 9.8), (21.5, 16.7, 11.2), W, rot=("z", -22.5, (10.6, 15.9, 10.5))),
            B((10.3, 15.5, 9.4), (10.9, 16.3, 11.6), GOLD),
            # the bucket under the spout
            *cyl("y", (8, 2.7), 2.4, 0, 4.4, STAVE_Y), *cyl("y", (8, 2.7), 2.65, 0.6, 1.2, IRON), *cyl("y", (8, 2.7), 2.65, 3.2, 3.8, IRON),
            *cyl("y", (8, 2.7), 1.9, 4.3, 4.5, "keep_water"), *S(B((5.2, 3.6, 2.3), (5.6, 6.4, 3.1), IRON)), B((5.2, 6.2, 2.4), (10.8, 6.6, 3), IRON),
            B((2.6, 0, 0.6), (4.6, 0.12, 2.2), "keep_water", faces=("up",)), B((11, 0, 3.6), (13, 0.12, 4.6), "keep_water", faces=("up",))]
    block("castle_pump", "Castle Pump", pump, shape=(2, 0, 1, 14, 16, 15.5))

    grind = [*S(B((3.6, 0, 1.5), (5.4, 11, 3.3), W), B((3.6, 0, 12.7), (5.4, 11, 14.5), W), B((3.4, 9.2, 1.2), (5.6, 11, 14.8), W), B((3.8, 2, 3.3), (5.2, 3.4, 12.7), W),
                B((3.2, 10.2, 6.9), (5.8, 11.8, 9.1), IRON), B((3.3, 0, 1.2), (5.7, 0.8, 3.6), IRON), B((3.3, 0, 12.4), (5.7, 0.8, 14.8), IRON)),
             B((5.4, 2, 1.7), (10.6, 3.2, 2.9), W), B((5.4, 2, 13.1), (10.6, 3.2, 14.3), W),
             *cyl("x", (11, 8), 5.6, 6.6, 9.4, "keep_grit"), *cyl("x", (11, 8), 1.6, 6.3, 9.7, IRON), B((2, 10.5, 7.5), (14, 11.5, 8.5), STEEL),       # the wheel, its axle
             B((1.4, 7.6, 7.6), (2.2, 11.6, 8.4), IRON), B((-0.6, 7.3, 7.5), (1.4, 8.3, 8.5), W),                     # the crank
             B((1.5, 0.8, 7.7), (2.1, 7.8, 8.3), IRON), B((0.4, 0.3, 2), (3.2, 1, 9.5), OAK), B((0.2, 0, 1.2), (3.4, 0.5, 2.2), IRON),   # the treadle and its rod
             B((5.6, 3.2, 3.6), (10.4, 5.6, 12.4), W), B((6.1, 5.3, 4.1), (9.9, 5.62, 11.9), "keep_water", faces=("up",)),   # the trough
             B((5.5, 4.2, 3.5), (10.5, 4.8, 12.5), IRON), B((7.2, 5.6, 11.6), (8.8, 6.3, 12.3), "keep_water"),
             # a sword laid across the frame, a whetstone and an oil horn
             B((-2.5, 11, 12.2), (9.5, 11.3, 13.4), STEEL), B((-3.6, 11, 12.5), (-2.5, 11.3, 13.1), STEEL), B((0, 11.3, 12.7), (9, 11.36, 12.9), IRON),
             B((9.5, 10.8, 11.2), (10.3, 11.6, 14.4), GOLD), B((10.3, 10.85, 12.4), (13.2, 11.55, 13.2), "leather"), B((13.2, 10.7, 12.2), (14.3, 11.7, 13.4), GOLD),
             B((10.8, 10.8, 12.35), (11.1, 11.6, 13.25), GOLD), B((12.2, 10.8, 12.35), (12.5, 11.6, 13.25), GOLD),
             B((10.6, 11, 2.2), (12.2, 11.7, 5), "keep_rock2"), B((3.4, 11, 2.6), (4.6, 13.4, 3.8), "keep_horn"), B((3.5, 13.4, 2.7), (4.5, 13.8, 3.7), GOLD)]
    block("castle_grindstone", "Castle Grindstone", grind, shape=(3, 0, 1.5, 13, 16, 14.5))

    steps = [B((1, 0, 0), (15, 4, 16), ASHLAR), B((1, 4, 5.4), (15, 9, 16), ASHLAR), B((1, 9, 10.8), (15, 14, 16), ASHLAR), B((0.6, 0, -0.3), (15.4, 0.8, 16.3), BSTONE)]
    for y, z0, z1 in ((4, -0.4, 5.9), (9, 5, 11.3), (14, 10.4, 16)):                                  # the treads, worn hollow in the middle
        steps += [B((0.6, y, z0), (4.5, y + 1, z1), STONE), B((11.5, y, z0), (15.4, y + 1, z1), STONE), B((4.5, y, z0 + 0.3), (11.5, y + 0.6, z1), STONE),
                  B((5.5, y + 0.6, z0 + 2), (10.5, y + 0.62, z1 - 0.6), "keep_grit", faces=("up",))]
    steps += [B((0.5, 9.3, 12.6), (1, 10.8, 14), IRON), B((0.2, 6.6, 12.4), (0.7, 7.2, 14.2), RUST), B((0.2, 9.4, 12.4), (0.7, 10, 14.2), RUST),     # the iron ring
              B((0.2, 7.2, 12.4), (0.7, 9.4, 13), RUST), B((0.2, 7.2, 13.6), (0.7, 9.4, 14.2), RUST), B((0.75, 9.1, 12.3), (1.02, 11.1, 14.3), BLK),
              B((12.2, 5, 1), (12.8, 5.3, 3.4), IRON), B((13.8, 5, 1), (14.4, 5.3, 3.4), IRON), B((12.2, 5, 3.4), (14.4, 5.3, 4), IRON),             # a cast shoe
              B((14.6, 1.5, 3), (15.02, 3, 5), "keep_grit", faces=("east", "up")), B((0.98, 5.5, 7), (1.4, 6.4, 9.6), "keep_grit", faces=("west",)),
              B((2.2, 15, 12.5), (4.6, 15.3, 15), "leather"), B((2.6, 15.3, 13), (4.2, 15.9, 14.4), "leather"), B((6, 14.6, 15.2), (9.5, 14.9, 15.8), "straw")]   # a glove left behind
    block("castle_mounting_block", "Castle Mounting Block", steps, shape=(1, 0, 0, 15, 10, 16))

    def hoist():
        SK = "keep_sack"
        e = [B((6, 0, 12), (10, 1.5, 16), BSTONE), B((6.5, 1.5, 12.5), (9.5, 16, 15.5), W), B((6.5, 16, 12.5), (9.5, 31, 15.5), W), B((6.2, 31, 12.2), (9.8, 32, 15.8), IRON),
             B((6.2, 5.5, 12.2), (9.8, 6.7, 16), IRON), B((6.2, 24, 12.2), (9.8, 25.2, 16), IRON),                   # ties to the wall
             B((7, 27, -10), (9, 29.6, 12.5), W), B((6.8, 26.8, -10.4), (9.2, 29.8, -9.2), IRON), B((6.8, 26.8, 1), (9.2, 29.8, 2.2), IRON),      # the jib
             B((7.2, 15.6, -3.2), (8.8, 17.2, 12.5), W, rot=("x", 45, (8, 16.4, 12.5))),                            # the brace
             B((6.3, 15.4, 12), (9.7, 17.4, 12.5), IRON),
             *S(B((6.6, 22.6, -8.4), (7.2, 27, -5.4), IRON)), B((7.2, 23, -8.2), (8.8, 26.2, -5.6), OAK), B((6.4, 24.2, -7.4), (9.6, 25, -6.6), GOLD),   # the pulley
             B((7.7, 26.2, -6.2), (8.3, 29.9, -5.7), ROPE), B((7.7, 29.6, -5.7), (8.3, 30, 12.3), ROPE), B((7.7, 16, 11.8), (8.3, 30, 12.3), ROPE), B((7.7, 10.5, 11.8), (8.3, 16, 12.3), ROPE),
             B((7.7, 16, -8.1), (8.3, 23.2, -7.5), ROPE), B((7.7, 11.6, -8.1), (8.3, 16, -7.5), ROPE),
             # the windlass on the post
             *S(B((5.4, 7.6, 10), (6.5, 11.4, 12.5), IRON)), *cyl("x", (9.5, 11), 1.5, 6.5, 9.5, ROPE), B((3.6, 9.1, 10.6), (12.4, 9.9, 11.4), STEEL),
             B((3.2, 6.6, 10.5), (3.9, 10, 11.5), IRON), B((1.4, 6.3, 10.5), (3.2, 7.3, 11.5), W), B((12.1, 8.6, 10.1), (12.9, 10.4, 11.9), GOLD),
             # the hook and the sack on it
             B((7.5, 10.6, -8.3), (8.5, 11.6, -7.3), IRON), B((7.6, 9.2, -7.5), (8.4, 10.6, -6.9), IRON), B((7.6, 8.6, -8.7), (8.4, 9.2, -6.9), IRON), B((7.6, 9.2, -8.7), (8.4, 9.8, -8.1), IRON),
             B((5.2, 1.8, -10.6), (10.8, 7, -5), SK), B((5.8, 1.2, -10), (10.2, 1.8, -5.6), SK), B((5.8, 7, -10), (10.2, 8, -5.6), SK), B((6.9, 8, -8.9), (9.1, 9, -6.7), SK),
             B((6.7, 8.2, -9.1), (9.3, 8.6, -6.5), ROPE), B((6, 9, -9.6), (7.4, 9.8, -8.4), SK), B((8.6, 9, -7.2), (10, 9.8, -6), SK),
             B((6.4, 3.4, -10.75), (9.6, 5.6, -10.6), BLUE), B((7.4, 3.9, -10.85), (8.6, 5.1, -10.74), GOLD)]
        return split(e, 1)
    F.block("castle_hoist", "Castle Hoist", hoist(), shape=(6, 0, 12, 10, 16, 16))

    lean = ("x", -22.5, (8, 8.6, 11.5))
    torch = [B((5.8, 5, 15.4), (10.2, 13.5, 16), BLK), B((6.6, 4.2, 15.5), (9.4, 5, 16), BLK), B((6.6, 13.5, 15.5), (9.4, 14.3, 16), BLK),
             B((7.2, 3.4, 15.6), (8.8, 4.2, 16), GOLD), B((7.2, 14.3, 15.6), (8.8, 15.1, 16), GOLD),
             *[B((x, y, 15.2), (x + 0.7, y + 0.7, 15.4), GOLD) for x in (6.2, 9.1) for y in (5.6, 12.2)],
             B((7.4, 8, 11.5), (8.6, 9.2, 15.4), IRON), B((7.5, 5.4, 14.4), (8.5, 8, 15.4), IRON), B((7.5, 6.4, 13.2), (8.5, 7.4, 14.4), IRON),    # the arm and its scroll
             B((7.6, 9.2, 13.6), (8.4, 10.2, 14.4), IRON),
             B((6.3, 7.6, 9.8), (9.7, 8.4, 13.2), IRON, rot=lean), B((6.3, 10.2, 9.8), (9.7, 11, 13.2), IRON, rot=lean),                         # the cage
             *[B((x, 8.4, z), (x + 0.6, 10.2, z + 0.6), IRON, rot=lean) for x in (6.3, 9.1) for z in (9.8, 12.6)],
             B((6.6, 7.3, 10.1), (9.4, 7.6, 12.9), GOLD, rot=lean),
             B((7.25, 2.5, 10.75), (8.75, 13, 12.25), W, rot=lean), B((7.1, 1.7, 10.6), (8.9, 2.5, 12.4), IRON, rot=lean),                     # the torch
             B((6.8, 13, 10.3), (9.2, 15.4, 12.7), SOOT, rot=lean), B((6.7, 13.4, 10.2), (9.3, 13.9, 12.8), ROPE, rot=lean), B((6.7, 14.5, 10.2), (9.3, 14.9, 12.8), ROPE, rot=lean),
             B((7.1, 15.4, 10.6), (8.9, 15.9, 12.4), "ember", rot=lean, shade=False),
             F.cross((8, 14.6, 8.9), 6, 7), F.cross((8, 14.9, 8.9), 3.4, 4.2)]
    block("castle_torch", "Castle Torch", torch, shape=(5, 1.5, 7, 11, 16, 16), light=14, collide=False)

    def arrow(x, z, top, rot, vane):
        return [B((x - 0.2, 8, z - 0.2), (x + 0.2, top, z + 0.2), PINE, rot=rot), B((x - 0.8, top - 2.6, z - 0.08), (x + 0.8, top - 0.4, z + 0.08), vane, rot=rot),
                B((x - 0.08, top - 2.6, z - 0.8), (x + 0.08, top - 0.4, z + 0.8), vane, rot=rot), B((x - 0.3, top, z - 0.3), (x + 0.3, top + 0.4, z + 0.3), W, rot=rot)]

    abar = barrel("y", (9, 8.5), 4.4, 0, 11, STAVE_Y) + [*cyl("y", (9, 8.5), 3.7, 10.9, 11.05, SOOT), *cyl("y", (9, 8.5), 5.2, 4.8, 6.4, BLUE),
                                                        B((8.2, 5, 3.15), (9.8, 6, 3.3), GOLD), B((8.6, 6, 3.15), (9.4, 6.3, 3.3), GOLD)]
    ar = random.Random(5)
    for i, (x, z) in enumerate(((7, 6.5), (9, 6), (11, 6.8), (6.4, 8.6), (8.4, 8.2), (10.2, 8.8), (11.8, 8.6), (7.2, 10.4), (9.2, 10.8), (11, 10.4), (8.2, 9.6), (10, 7.4))):
        tilt = ar.choice((None, None, ("z", 22.5, (x, 9, z)), ("z", -22.5, (x, 9, z)), ("x", 22.5, (x, 9, z)), ("x", -22.5, (x, 9, z))))
        abar += arrow(x, z, ar.uniform(17, 20.5), tilt if abs(x - 9) + abs(z - 8.5) > 1.6 else None, ("linen", "wool_grey", "velvet_red", "linen", BLUE)[i % 5])
    abar += [B((2.4, 7.5, 5.6), (3.2, 12.5, 6.5), "leather"),                                          # the bow propped on it: grip, limbs, string
             B((2.5, 0.3, 5.7), (3.1, 8, 6.4), OAK, rot=("x", 22.5, (2.8, 7.8, 6))), B((2.5, 12, 5.7), (3.1, 19.7, 6.4), OAK, rot=("x", -22.5, (2.8, 12.2, 6))),
             B((2.4, 0.2, 2.6), (3.2, 1, 3.6), GOLD), B((2.4, 19, 2.6), (3.2, 19.8, 3.6), GOLD), B((2.7, 0.8, 3), (2.9, 19.2, 3.2), "linen"),
             B((3.2, 0, 2), (4.6, 0.3, 4.4), IRON), B((12.5, 0, 2.2), (13.1, 0.3, 7), PINE), B((12.3, 0, 1.4), (13.3, 0.32, 2.2), IRON)]    # a stray arrow on the floor
    block("castle_arrow_barrel", "Castle Arrow Barrel", abar, shape=(2, 0, 2, 14, 16, 14))

    H = "keep_horn"
    up, dn = ("z", 22.5, (10.5, 11, 8)), ("z", -22.5, (2.6, 11, 8))
    horn = [B((1, 0, 4.5), (15, 1.4, 11.5), W), *S(B((0.6, 0, 4), (2.6, 0.9, 12), W), B((0.8, 1.4, 4.6), (1.6, 2, 11.4), IRON)), B((6.5, 1.4, 4.6), (9.5, 1.8, 4.8), GOLD),
            *[e for x in (3.2, 9.6) for e in (B((x, 1.4, 6.8), (x + 1.8, 7.2, 9.2), W), B((x, 5.6, 4.8), (x + 1.8, 7.2, 11.2), W), B((x, 7.2, 4.8), (x + 1.8, 10.2, 6), W),
                                              B((x, 7.2, 10), (x + 1.8, 10.2, 11.2), W), B((x - 0.2, 9.6, 4.6), (x + 2, 10.4, 6.2), GOLD), B((x - 0.2, 9.6, 9.8), (x + 2, 10.4, 11.4), GOLD),
                                              B((x + 0.4, 2.4, 6.6), (x + 1.4, 4.6, 6.8), GOLD))],
            # the horn: its bell to the west, narrowing and rising to the mouthpiece
            *cyl("x", (11, 8), 3.6, -3.4, 2.6, H, rot=dn), *cyl("x", (11, 8), 4, -4.3, -3.4, GOLD, rot=dn), *cyl("x", (11, 8), 3, -4.35, -3.9, SOOT, rot=dn),
            *cyl("x", (10.6, 8), 2.9, 2.2, 6.4, H), *cyl("x", (10.6, 8), 3.25, 1.8, 2.8, GOLD), *cyl("x", (10.2, 8), 2.2, 6.4, 10.5, H), *cyl("x", (10.3, 8), 2.6, 6, 7, GOLD),
            *cyl("x", (11, 8), 1.6, 10.3, 15, W, rot=up), *cyl("x", (11, 8), 1.95, 10.3, 11.3, GOLD, rot=up), *cyl("x", (11, 8), 1.2, 15, 16.6, GOLD, rot=up),
            *cyl("x", (11, 8), 1.7, 16.6, 17.2, GOLD, rot=up),
            # the baldric looped under it, a tassel
            B((2, 13.4, 7.6), (2.6, 14.4, 8.4), GOLD), B((6.3, 12.4, 7.6), (6.9, 13.4, 8.4), GOLD), B((2.1, 6.4, 6.2), (2.5, 9, 6.6), BLUE), B((2.1, 6, 6.2), (6.8, 6.4, 6.6), BLUE),
            B((6.5, 6.4, 6.2), (6.9, 8.5, 6.6), BLUE), B((1.9, 3.6, 6), (2.7, 6, 6.8), BLUE), B((1.8, 5.4, 5.9), (2.8, 6.05, 6.9), GOLD), B((1.9, 3.2, 6), (2.7, 3.6, 6.8), GOLD)]
    block("castle_signal_horn", "Castle Signal Horn", horn, shape=(1, 0, 4, 15, 15, 12))

    caul = [*S(B((0, 0, 1.5), (1.8, 1.6, 14.5), W), B((0.1, 1.6, 6.8), (1.7, 12, 9.2), W), B((-0.1, 12, 6.6), (1.9, 12.8, 9.4), IRON), B((-0.1, 9, 6.6), (1.9, 9.6, 9.4), IRON),
               B((0.4, 1.2, 2.2), (1.4, 2.4, 9), W, rot=("x", -45, (0.9, 1.6, 2.2))), B((0.4, 1.2, 7), (1.4, 2.4, 13.8), W, rot=("x", 45, (0.9, 1.6, 13.8))),
               B((1.7, 10.2, 7.3), (2.8, 11.6, 8.7), STEEL), B((-0.2, 0, 1.2), (2, 0.9, 2.6), IRON), B((-0.2, 0, 13.4), (2, 0.9, 14.8), IRON)),
            B((1.8, 0.2, 2), (14.2, 1.4, 3.2), W), B((1.8, 0.2, 12.8), (14.2, 1.4, 14), W),
            # the pot: foot, belly, a riveted band, the rim and its lip towards the gate
            *cyl("y", (8, 8), 3.4, 3.4, 4.4, BLK), *cyl("y", (8, 8), 4.6, 4.4, 5.8, BLK), *cyl("y", (8, 8), 5.4, 5.8, 12, BLK), *cyl("y", (8, 8), 5.65, 9.6, 10.6, IRON),
            *cyl("y", (8, 8), 5.9, 12, 13, IRON), *cyl("y", (8, 8), 4.9, 12.9, 13.06, SOOT), B((6.8, 12, 1.2), (9.2, 13, 2.6), IRON), B((7.3, 12.4, 1.1), (8.7, 13.06, 2.4), SOOT),
            *[B((x, 9.8, z), (x + 0.6, 10.4, z + 0.6), STEEL) for x, z in ((7.7, 2.1), (4.4, 3.2), (11, 3.2), (2.1, 7.7), (2.9, 5))],
            B((6.2, 6.5, 2.3), (9.8, 9, 2.6), GOLD), B((7.2, 7, 2.2), (8.8, 8.5, 2.31), BLK),
            # the tipping bar, the cold ashes, the ladle on its hook
            B((14.2, 10.4, 7.5), (15.2, 11.4, 21), IRON, rot=("x", 22.5, (14.7, 10.9, 8))), B((14, 10.2, 17), (15.4, 11.6, 21.6), W, rot=("x", 22.5, (14.7, 10.9, 8))),
            B((3.5, 0, 3.8), (12.5, 0.9, 12.2), "keep_ash"), B((5, 0.9, 5.2), (11, 1.8, 10.8), "keep_ash"), B((4.2, 0.6, 6.8), (12.4, 1.9, 8), SOOT, rot=("y", 22.5, (8, 1, 8))),
            B((4.6, 1, 7.6), (11.6, 2.3, 8.8), SOOT, rot=("y", -45, (8, 1, 8))), B((10.4, 1.4, 5), (11.2, 2.2, 5.8), "keep_ash"), B((2.6, 0, 2.6), (4.2, 1.1, 4.2), "keep_rock2"),
            B((12, 0, 3.4), (13.4, 1, 4.8), "keep_rock"), B((2.4, 0, 11.4), (3.8, 1, 12.8), "keep_rock"), B((12.2, 0, 11.6), (13.6, 1.1, 13), "keep_rock2"),
            B((0.5, 9.8, 5.6), (1.3, 10.4, 6.8), IRON), B((0.6, 3.6, 5.8), (1.2, 10, 6.4), IRON), B((-0.4, 1.8, 4.8), (2.2, 3.6, 7.4), IRON), B((0, 3.5, 5.2), (1.8, 3.62, 7), SOOT, faces=("up",)),
            B((0.5, 6.2, 5.7), (1.3, 6.6, 6.5), GOLD)]
    block("castle_cauldron", "Castle Cauldron", caul, shape=(0, 0, 1.5, 16, 13, 14.5))

    def card(x, z, a, pip):
        r = ("y", a, (x + 0.8, 12.6, z + 1.1)) if a else None
        return [B((x, 12.5, z), (x + 1.6, 12.58, z + 2.2), "wax", rot=r), B((x + 0.5, 12.58, z + 0.7), (x + 1.1, 12.6, z + 1.5), pip, rot=r, faces=("up",))]

    def key(z, a):
        r = ("y", a, (6.8, 12.6, 11.6))
        return [B((7, 12.5, z), (9.8, 12.8, z + 0.4), IRON, rot=r), B((9, 12.5, z + 0.4), (9.8, 12.8, z + 1), IRON, rot=r), B((6.6, 12.52, z - 0.3), (7.2, 12.85, z + 0.7), IRON, rot=r)]

    gt = [B((0.4, 11, 2), (15.6, 12.5, 6), PINE), B((0.8, 11, 6.1), (15.2, 12.4, 9.9), OAK), B((0.3, 11, 10), (15.8, 12.5, 14), PINE),          # three uneven planks
          *S(B((1.4, 0, 3), (3.4, 11, 5), W), B((1.4, 0, 11), (3.4, 11, 13), W), B((1.8, 3, 5), (3, 4.4, 11), W), B((1, 9.6, 2.6), (3.8, 11, 13.4), W),
             B((1.2, 0, 2.8), (3.6, 0.7, 5.2), IRON), B((1.2, 0, 10.8), (3.6, 0.7, 13.2), IRON)),
          B((3, 3.2, 7.4), (13, 4.2, 8.6), W), B((3.8, 9.8, 2.8), (12.2, 11, 3.6), W), B((3.8, 9.8, 12.4), (12.2, 11, 13.2), W),
          *[B((x, 12.5, z), (x + 0.5, 12.9, z + 0.5), STEEL) for x in (1.2, 14.3) for z in (3.6, 11.6)],
          # the lantern
          B((10.2, 12.5, 9.4), (13.8, 13.1, 13), BLK), B((10.7, 13.1, 9.9), (13.3, 16.4, 12.5), "keep_glow", shade=False),
          *[B((x, 13.1, z), (x + 0.6, 16.4, z + 0.6), BLK) for x in (10.4, 13) for z in (9.6, 12.2)],
          B((10.2, 16.4, 9.4), (13.8, 17, 13), BLK), B((10.9, 17, 10.1), (13.1, 17.7, 12.3), BLK), B((11.5, 17.7, 10.7), (12.5, 18.3, 11.7), GOLD),
          B((11.1, 18.3, 11), (12.9, 18.6, 11.4), IRON), B((11.1, 18.3, 11), (11.4, 19.8, 11.4), IRON), B((12.6, 18.3, 11), (12.9, 19.8, 11.4), IRON), B((11.1, 19.8, 11), (12.9, 20.1, 11.4), IRON),
          # tankards, one knocked over in its spill
          *tankard(1.4, 12.5, 9.6), *tankard(11.6, 12.5, 2.8, False),
          B((6.6, 12.5, 2.6), (9.2, 14.5, 4.6), "keep_stave_h"), B((6.9, 12.4, 2.5), (7.3, 14.6, 4.7), IRON), B((8.4, 12.4, 2.5), (8.8, 14.6, 4.7), IRON),
          B((3.4, 12.5, 2.4), (6.6, 12.56, 5.2), "keep_foam", faces=("up",)), B((4, 12.3, 1.9), (5, 12.56, 2.4), "keep_foam"), B((4.2, 10.6, 1.85), (4.7, 12.3, 2), "keep_foam"),
          # dice, cards, a few coins, the keys
          B((7.3, 12.4, 7), (8.2, 13.3, 7.9), "wax"), B((7.6, 13.3, 7.3), (7.9, 13.32, 7.6), SOOT, faces=("up",)),
          B((8.8, 12.4, 6.2), (9.7, 13.3, 7.1), "wax", rot=("y", 22.5, (9.25, 12.8, 6.65))), B((7.25, 12.75, 7.3), (7.3, 13, 7.6), SOOT, faces=("west",)),
          *card(4.6, 6.4, 0, "velvet_red"), *card(5.4, 7.6, 22.5, SOOT), *card(3.4, 7.8, -22.5, "velvet_red"), *card(9.4, 8.4, 45, SOOT),
          B((10.4, 12.4, 6), (11.3, 13.1, 6.9), GOLD), B((11.2, 12.4, 7.2), (12.1, 12.7, 8.1), GOLD), B((9.9, 12.4, 7.3), (10.8, 12.6, 8.2), GOLD),
          B((4.6, 12.5, 10.4), (7, 12.75, 10.8), GOLD), B((4.6, 12.5, 12.4), (7, 12.75, 12.8), GOLD), B((4.6, 12.5, 10.8), (5, 12.75, 12.4), GOLD), B((6.6, 12.5, 10.8), (7, 12.75, 12.4), GOLD),
          *key(11.4, 0), *key(11.4, -22.5), *key(11.4, 22.5),
          # a helmet set down on the corner
          B((12.4, 12.5, 5.6), (15.2, 14.4, 8.4), STEEL), B((12.8, 14.4, 6), (14.8, 15.2, 8), STEEL), B((13.5, 15.2, 5.8), (14.1, 15.7, 8.2), GOLD),
          B((13.55, 12.5, 5.3), (14.05, 14.6, 5.6), STEEL), B((12.3, 12.52, 5.5), (15.3, 12.9, 8.5), GOLD)]
    block("castle_guard_table", "Castle Guard Table", gt, shape=(0, 0, 2, 16, 12.5, 14), light=9)
