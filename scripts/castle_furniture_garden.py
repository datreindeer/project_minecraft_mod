"""The castle's outdoor pieces: garden bench, urns, statues, lamp post, topiary, flower beds, trellis, sundial, bird
bath, well, fountain, brazier, wheelbarrow, beehive, archery butt, hitching post. Everything faces north. Leaves,
flowers and water are drawn into this file's own textures (no biome tint)."""
import math
import random

from PIL import Image

from castle_furniture_hall import flat, mirror

NESW = ("north", "east", "south", "west")
ALL = ("down", "up", "north", "south", "west", "east")


# ---------------------------------------------------------------- textures

def _tex(fn, seed, noise=4):
    """fn(x, y, rng) -> a colour, or None for a hole."""
    rng = random.Random(seed)
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            c = fn(x, y, rng)
            n = rng.randint(-noise, noise)
            if c is not None:
                img.putpixel((x, y), tuple(max(0, min(255, int(v) + n)) for v in c) + (255,))
    return img


def _mix(a, b, t):
    return tuple(a[i] + (b[i] - a[i]) * t for i in range(3))


def _stone(x, y, r):
    """Weathered pale stone: soft blotches, a pit here and there, a little lichen."""
    g = math.sin(x * 0.9 + y * 0.4) + math.sin(y * 1.3 - x * 0.5)
    c = (218, 211, 194) if g > 1.2 else (192, 184, 166) if g < -1.3 else (206, 198, 180)
    if (x * 7 + y * 13) % 41 == 0:
        c = (170, 162, 146)
    if (x, y) in ((2, 3), (3, 3), (12, 10), (12, 11)):
        c = (172, 176, 140)
    return c


def _ashlar(x, y, r):
    """The same stone laid in courses: a joint every 4 up, the uprights staggered."""
    c = _stone(x, y, r)
    if y % 4 == 3 or (x + (y // 4) * 5) % 8 == 0:
        c = (146, 138, 122)
    elif y % 4 == 0:
        c = _mix(c, (240, 236, 224), 0.5)
    return c


def _blackstone(x, y, r):
    g = math.sin(x * 0.7 - y * 0.9) + math.sin(y * 0.5 + x * 1.9)
    c = (58, 58, 72) if g > 1.2 else (26, 26, 34) if g < -1.0 else (40, 40, 50)
    if y % 8 == 7 or (x + (y // 8) * 7) % 16 == 0:
        c = (16, 16, 22)
    elif y % 8 == 0:
        c = (70, 72, 88)
    return c


def _bronze(x, y, r):
    g = math.sin(x * 1.1 + y * 0.7) + math.sin(y * 1.7 - x * 0.3)
    c = (124, 86, 44)
    if g > 1.2:
        c = (86, 142, 122)            # verdigris
    elif g > 0.6:
        c = (104, 112, 82)
    elif g < -1.1:
        c = (178, 132, 70)
    elif (x + y) % 5 == 0:
        c = (96, 64, 34)
    return c


def _iron(x, y, r):
    c = (30, 32, 40)
    if x % 4 == 1:
        c = (62, 66, 80)
    elif x % 4 == 3:
        c = (16, 17, 22)
    if (x * 3 + y * 5) % 17 == 0:
        c = (84, 62, 48)              # a rust fleck
    return c


def _leaf(greens):
    def fn(x, y, r):
        return r.choices(greens, weights=(40, 26, 22, 12))[0]
    return fn


def _soil(x, y, r):
    return r.choices([(74, 52, 36), (56, 38, 26), (96, 70, 48), (132, 122, 106)], weights=(50, 28, 18, 4))[0]


def _water(x, y, r):
    g = math.sin(x * 0.8 + math.sin(y * 0.9) * 1.6) + math.sin(y * 1.3 + x * 0.3)
    return (206, 230, 246) if g > 1.5 else (126, 174, 222) if g > 0.7 else (40, 86, 154) if g < -1.2 else (62, 116, 182)


def _fall(x, y, r):
    """Falling water: streaks, pale and paler, a few holes."""
    if (x * 5 + y) % 13 == 0:
        return None
    if (x % 4 == 1 and y % 5 < 3) or (x * 7 + y * 3) % 11 == 0:
        return (238, 247, 253)
    return (118, 174, 228) if x % 4 == 3 else (160, 204, 240)


def _glaze(x, y, r):
    c = (38, 60, 146)
    if x in (3, 4, 11):
        c = (92, 122, 208)
    elif x in (7, 8, 15):
        c = (26, 40, 108)
    if y in (0, 15):
        c = (22, 34, 92)
    return c


def _clay(x, y, r):
    return (140, 74, 46) if y % 5 == 4 else (196, 116, 76) if x % 6 == 1 else (172, 96, 60)


def _slate(x, y, r):
    row = y // 4
    c = (66, 74, 92) if (x // 4 + row) % 3 else (56, 62, 80)
    if y % 4 == 3:
        c = (34, 38, 50)
    elif (x + row * 2) % 4 == 0:
        c = (42, 48, 62)
    elif y % 4 == 0:
        c = (96, 106, 126)
    if (x, y) in ((5, 5), (6, 5), (13, 9), (2, 13)):
        c = (92, 116, 84)             # moss
    return c


def _skep(x, y, r):
    c = ((232, 198, 108), (204, 164, 78), (150, 110, 48))[y % 3]
    if (x + y // 3 * 2) % 4 == 0 and y % 3 != 2:
        c = (122, 86, 38)             # the stitching
    return c


def _rope(x, y, r):
    return ((206, 176, 120), (168, 134, 84), (120, 92, 56))[(x + y) % 3]


def _coals(x, y, r):
    g = math.sin(x * 1.9 + y * 0.6) + math.sin(y * 2.3 - x * 0.8)
    return (255, 214, 96) if g > 1.5 else (236, 110, 30) if g > 0.9 else (150, 40, 18) if g > 0.5 else r.choice([(26, 22, 22), (40, 34, 32), (16, 14, 14)])


def _glow(x, y, r):
    d = ((x - 7.5) ** 2 + (y - 8) ** 2) ** 0.5 / 9
    c = _mix((255, 248, 196), (240, 140, 44), min(1, d))
    if x in (0, 15) or y in (0, 15) or x in (7, 8) and y % 5 == 0:
        c = (110, 74, 30)
    return c


def _plaque(x, y, r):
    c = (228, 186, 84)
    if x in (0, 15) or y in (0, 15):
        c = (255, 238, 160)
    elif x in (1, 14) or y in (1, 14):
        c = (150, 108, 38)
    elif y in (5, 8, 11) and 3 <= x <= 12 and (x + y) % 5:
        c = (112, 78, 26)
    return c


def _dial(x, y, r):
    d = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5
    a = math.atan2(y - 7.5, x - 7.5)
    c = (154, 108, 54) if (x + y) % 3 else (134, 92, 46)
    if 2.6 <= d < 3.4:
        c = (84, 56, 28)
    elif d >= 3.4 and abs(math.sin(a * 6)) < 0.45:
        c = (244, 212, 116)           # the hours
    elif d < 1.2:
        c = (244, 212, 116)
    elif d > 4.6 and (x * 3 + y) % 4 == 0:
        c = (96, 142, 120)            # verdigris at the rim
    return c


def _target(x, y, r):
    d = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5
    for lim, c in ((1.6, (240, 200, 70)), (3.4, (176, 34, 40)), (5.2, (44, 66, 150)), (6.8, (236, 230, 214)), (8.6, (30, 30, 36))):
        if d < lim:
            return c
    return (196, 160, 72)


def _petals(x, y, r):
    """4 x 4 patches: 0 red 1 white 2 blue 3 yellow 4 lavender 5 pink 6 bee 7 feather."""
    cols = [((176, 28, 40), (232, 84, 90), (110, 14, 30)), ((238, 234, 224), (255, 255, 252), (196, 186, 168)), ((62, 96, 204), (134, 166, 244), (34, 56, 150)),
            ((238, 198, 52), (255, 238, 134), (190, 138, 28)), ((138, 106, 198), (182, 156, 230), (94, 68, 154)), ((226, 132, 150), (248, 188, 196), (176, 84, 104)),
            ((240, 196, 48), (240, 196, 48), (24, 20, 18)), ((232, 228, 216), (250, 248, 240), (176, 34, 40))]
    i = (y // 4) * 4 + x // 4
    if i >= len(cols):
        return (176, 28, 40)
    m, hi, lo = cols[i]
    px, py = x % 4, y % 4
    if i == 6:
        return lo if px % 2 else m
    return hi if (px, py) in ((1, 1), (2, 0)) else lo if (px, py) in ((2, 2), (3, 3), (0, 3)) else m


FOLIAGE = ((46, 96, 42), (66, 124, 52), (34, 74, 36), (96, 152, 64))
GREY_FOLIAGE = ((88, 118, 92), (110, 140, 108), (66, 94, 74), (132, 160, 124))
IVY = ((36, 84, 46), (58, 112, 58), (22, 56, 34), (92, 142, 76))
KINDS = {  # style, main, light, dark / heart
    "red": ("round", (176, 28, 40), (232, 84, 90), (110, 14, 30)),
    "white": ("round", (238, 234, 224), (255, 255, 252), (200, 188, 168)),
    "lily": ("star", (246, 244, 236), (255, 255, 255), (234, 190, 56)),
    "blue": ("dot", (62, 96, 204), (134, 166, 244), (34, 56, 150)),
    "yellow": ("dot", (238, 198, 52), (255, 238, 134), (190, 138, 28)),
    "lavender": ("spike", (138, 106, 198), (182, 156, 230), (94, 68, 154)),
}


def _bloom(px, x, y, kind, wrap):
    style, m, hi, lo = KINDS[kind]
    if style == "round":
        cells = {(dx, dy): m for dx in range(3) for dy in range(3)}
        cells[(1, 1)] = lo
        cells[(0, 0)] = hi
        cells[(2, 2)] = lo
    elif style == "star":
        cells = {(1, 0): m, (0, 1): m, (2, 1): hi, (1, 2): m, (1, 1): lo}
    elif style == "dot":
        cells = {(0, 0): hi, (1, 0): m, (0, 1): m, (1, 1): lo}
    else:
        cells = {(0, 0): hi, (0, 1): m, (0, 2): lo, (0, 3): m}
    for (dx, dy), c in cells.items():
        xx, yy = x + dx, y + dy
        if wrap:
            xx, yy = xx % 16, yy % 16
        if 0 <= xx < 16 and 0 <= yy < 16:
            px[xx, yy] = c + (255,)


def _mass(kind, seed):
    """A dense bed seen from any side: foliage with blooms all over it; tiles."""
    greens = (GREY_FOLIAGE[0], KINDS[kind][1], GREY_FOLIAGE[2], KINDS[kind][3]) if kind == "lavender" else FOLIAGE
    img = _tex(_leaf(greens), seed, 3)
    rng = random.Random(seed + 1)
    px = img.load()
    if kind == "lavender":                                    # spikes standing close, their heads at every height
        for x in range(16):
            for y in range(rng.randint(0, 3), 16, rng.choice((5, 6))):
                if rng.random() < 0.8:
                    _bloom(px, x, y, kind, True)
        return img
    step = 4 if KINDS[kind][0] in ("round", "star") else 3
    for gy in range(0, 16, step):
        for gx in range(0, 16, step):
            if rng.random() < 0.85:
                _bloom(px, gx + rng.randint(-1, 1), gy + rng.randint(-1, 1), kind, True)
    return img


def _spray(kind, seed):
    """Loose stems, each with its bloom, on nothing: for upright planes. A few leaves at the foot."""
    greens = GREY_FOLIAGE if kind == "lavender" else FOLIAGE
    style = KINDS[kind][0]
    rng = random.Random(seed)
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    for y in range(13, 16):
        for x in range(16):
            if rng.random() < 0.3 + (y - 13) * 0.2:
                px[x, y] = rng.choice(greens[:3]) + (255,)
    x = rng.randint(0, 1)
    while x < 16:
        top = rng.randint(8, 11) if style == "spike" else rng.randint(9, 12)
        for y in range(top + 1, 16):
            px[x, y] = greens[(y + x) % 2] + (255,)
            if y % 3 == x % 3 and y > top + 2:                # a leaf
                px[max(0, min(15, x + (1 if y % 2 else -1))), y] = greens[3] + (255,)
        if style == "spike":
            for dy in range(5):
                px[x, max(0, top - dy)] = KINDS[kind][1 + (dy + x) % 3] + (255,)
                if dy in (1, 3):
                    px[max(0, min(15, x + (1 if dy == 1 else -1))), top - dy] = KINDS[kind][2] + (255,)
        else:
            _bloom(px, x - (1 if style in ("round", "star") else 0), top - (2 if style in ("round", "star") else 1), kind, False)
        x += rng.choice((2, 3)) if style in ("spike", "dot") else rng.choice((3, 4))
    return img


def _climber(kind, seed):
    """Stems winding up a trellis with leaves (and roses): on nothing, tiles upward."""
    rng = random.Random(seed)
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    dense = kind == "ivy"
    for sx, ph in ((3, 0.0), (8, 2.1), (13, 4.0)):
        for y in range(16):
            x = int(round(sx + math.sin(y * math.pi / 8 + ph) * 1.6))
            px[x % 16, y] = (86, 62, 38, 255)
            for _ in range(1):
                lx, ly = x + rng.randint(-2, 2) - (y % 2 if dense else 0), y + rng.randint(-1, 1)
                c = rng.choice(IVY if dense else FOLIAGE)
                for dx, dy in ((0, 0), (1, 0), (0, 1)):
                    px[(lx + dx) % 16, (ly + dy) % 16] = c + (255,)
    if not dense:
        for gy in range(0, 16, 5):
            for gx in range(1, 16, 5):
                _bloom(px, gx + rng.randint(0, 2), gy + rng.randint(0, 2), kind, True)
    return img


def _textures():
    t = {"garden_stone": _tex(_stone, 61), "garden_ashlar": _tex(_ashlar, 62), "garden_shadow": _tex(lambda x, y, r: _mix(_stone(x, y, r), (60, 54, 48), 0.55), 63),
         "garden_stone2": _tex(lambda x, y, r: _mix(_stone(x, y, r), (96, 92, 88), 0.38), 60),
         "garden_blackstone": _tex(_blackstone, 64), "garden_bronze": _tex(_bronze, 65), "garden_iron": _tex(_iron, 66, 3),
         "garden_leaf": _tex(_leaf(FOLIAGE), 67, 5), "garden_ivy_mass": _tex(_leaf(IVY), 68, 5), "garden_soil": _tex(_soil, 69),
         "garden_water": _tex(_water, 70, 3), "garden_fall": _tex(_fall, 71, 3), "garden_glaze": _tex(_glaze, 72), "garden_clay": _tex(_clay, 73),
         "garden_slate": _tex(_slate, 74), "garden_skep": _tex(_skep, 75), "garden_rope": _tex(_rope, 76), "garden_coals": _tex(_coals, 77, 3),
         "garden_glow": _tex(_glow, 78, 0), "garden_plaque": _tex(_plaque, 79, 3), "garden_dial": _tex(_dial, 80, 3), "garden_target": _tex(_target, 81, 5),
         "garden_petals": _tex(_petals, 82, 3)}
    for i, kind in enumerate(KINDS):
        t["garden_mass_" + kind] = _mass(kind, 90 + i * 3)
        t["garden_spray_" + kind] = _spray(kind, 91 + i * 3)
    for i, kind in enumerate(("red", "white", "ivy")):
        t["garden_climb_" + kind] = _climber(kind, 120 + i)
    return t


# ---------------------------------------------------------------- the pieces

def register(F):
    B = F.box
    F.mats.update(_textures())
    ST, ASH, SH, BLK, BRZ, IRON, LEAF, SOIL = ("garden_stone", "garden_ashlar", "garden_shadow", "garden_blackstone", "garden_bronze", "garden_iron",
                                               "garden_leaf", "garden_soil")
    WATER, FALL, S2 = "garden_water", "garden_fall", "garden_stone2"

    def block(bid, name, parts, **kw):
        """parts: a list of models (each a nested list of elements)."""
        F.block(bid, name, [flat(p) for p in parts], **kw)

    def q(v):
        return round(v * 2) / 2

    def T(k, lo, hi, mat, faces=ALL, uv=None, **kw):
        """The box turned k quarter turns about the block's middle; its named faces turn with it."""
        def p(x, z):
            return ((x, z), (16 - z, x), (16 - x, 16 - z), (z, 16 - x))[k]

        def tf(f):
            return NESW[(NESW.index(f) + k) % 4] if f in NESW else f
        (xa, za), (xb, zb) = p(lo[0], lo[2]), p(hi[0], hi[2])
        return B((min(xa, xb), lo[1], min(za, zb)), (max(xa, xb), hi[1], max(za, zb)), mat, faces=tuple(tf(f) for f in faces),
                 uv={tf(f): v for f, v in uv.items()} if uv else None, **kw)

    def four(lo, hi, mat, **kw):
        return [T(k, lo, hi, mat, **kw) for k in range(4)]

    def sq(c, y0, y1, r, mat, **kw):
        """A square slab about the upright through (c, c)."""
        return B((c - r, y0, c - r), (c + r, y1, c + r), mat, **kw)

    def disc(cx, cz, y0, y1, r, mat):
        """A round-ish slab: an octagon of strips that do not overlap."""
        if r < 2.5:
            return [B((cx - r, y0, cz - r), (cx + r, y1, cz + r), mat)]
        if r < 4:
            a = q(r * 0.6)
            return [B((cx - a, y0, cz - r), (cx + a, y1, cz + r), mat), B((cx - r, y0, cz - a), (cx - a, y1, cz + a), mat), B((cx + a, y0, cz - a), (cx + r, y1, cz + a), mat)]
        a, b = q(r * 0.45), q(r * 0.8)
        return [B((cx - a, y0, cz - r), (cx + a, y1, cz + r), mat),
                B((cx - b, y0, cz - b), (cx - a, y1, cz + b), mat), B((cx + a, y0, cz - b), (cx + b, y1, cz + b), mat),
                B((cx - r, y0, cz - a), (cx - b, y1, cz + a), mat), B((cx + b, y0, cz - a), (cx + r, y1, cz + a), mat)]

    def ball(cx, cy, cz, r, mat, n):
        out = []
        for i in range(n):
            ya, yb = cy - r + 2 * r * i / n, cy - r + 2 * r * (i + 1) / n
            out += disc(cx, cz, ya, yb, max(1, q(math.sqrt(max(0, r * r - ((ya + yb) / 2 - cy) ** 2)) + 0.35)), mat)
        return out

    def ring(x0, z0, x1, z1, y0, y1, t, mat):
        """Four walls t thick round a rectangle, not overlapping."""
        return [B((x0, y0, z0), (x1, y1, z0 + t), mat), B((x0, y0, z1 - t), (x1, y1, z1), mat),
                B((x0, y0, z0 + t), (x0 + t, y1, z1 - t), mat), B((x1 - t, y0, z0 + t), (x1, y1, z1 - t), mat)]

    def plane(cx, y, cz, w, h, mat, angle=0, u0=0, ew=False):
        """An upright sheet of a cut-out texture, texel for texel (the texture's foot at the sheet's foot)."""
        uv = [u0, 16 - h, u0 + w, 16]
        if ew:
            return {"from": [cx, y, cz - w / 2], "to": [cx, y + h, cz + w / 2], "shade": False,
                    "faces": {"west": {"texture": "#" + mat, "uv": uv}, "east": {"texture": "#" + mat, "uv": uv}}}
        return {"from": [cx - w / 2, y, cz], "to": [cx + w / 2, y + h, cz], "shade": False,
                "rotation": {"origin": [cx, y, cz], "axis": "y", "angle": angle},
                "faces": {"north": {"texture": "#" + mat, "uv": uv}, "south": {"texture": "#" + mat, "uv": uv}}}

    def sprays(cx, y, cz, w, h, mat, u0=0):
        return [plane(cx, y, cz, w, h, mat, 45, u0), plane(cx, y, cz, w, h, mat, -45, u0)]

    def petal(x, y, z, s, i):
        """A small bloom: a cube of patch i of the petal sheet."""
        u, v = i % 4 * 4, i // 4 * 4
        return B((x - s / 2, y, z - s / 2), (x + s / 2, y + s, z + s / 2), "garden_petals", uv={f: (u, v, u + 4, v + 4) for f in ALL})

    PET = {"red": 0, "white": 1, "lily": 1, "blue": 2, "yellow": 3, "lavender": 4}
    glow = {f: (0, 0, 16, 16) for f in NESW}

    # ---------------------------------------------------------------- the garden bench (runs east-west)
    def bench_end():
        return [B((0, 0, 3), (3, 1.5, 14), ST),                                                   # the foot
                B((0.5, 1.5, 3.5), (2.5, 7, 13.5), ST),                                           # the slab the seat rests on
                B((0.3, 2.5, 5), (0.5, 6, 12), SH, faces=("west",)), B((2.5, 2.5, 5), (2.7, 6, 12), SH, faces=("east",)),   # its sunk panel
                B((0.35, 3.5, 7.75), (0.5, 5, 9.25), BRZ, faces=("west", "up", "down", "north", "south")),               # a bronze boss in it
                B((0.5, 7, 3.5), (2.5, 11, 5.5), ST),                                             # the arm's front post
                B((0.5, 7, 11.5), (2.5, 18, 13.5), ST),                                           # the back's upright
                B((0, 11, 4), (3, 12.5, 13.5), ST),                                               # the arm
                B((-0.25, 10.25, 2.25), (3.25, 13.25, 4.75), ST),                                 # its scroll: a roll, an eye of bronze
                B((-0.4, 11, 2.75), (-0.25, 12.5, 4.25), BRZ, faces=("west", "up", "down", "north", "south")),
                B((0.5, 9.25, 2.75), (2.5, 10.25, 4.25), ST),                                     # the curl under it
                B((0, 17.5, 11), (3, 20, 14), ST),                                                # the scroll that ends the back
                B((-0.15, 18, 11.75), (0, 19.5, 13.25), BRZ, faces=("west", "up", "down", "north", "south")),
                B((0.5, 16.5, 10.5), (2.5, 17.5, 11.5), ST)]

    def bench(left, right):
        x0, x1 = (2.5 if left else 0), (13.5 if right else 16)
        els = [B((x0, 7, z), (x1, 8, z + 2.4), "walnut") for z in (3.8, 6.6, 9.4)]                # the seat's slats
        els += [B((x0, y, 12.3), (x1, y + 2, 13.1), "walnut") for y in (9.5, 12.25, 15)]          # the back's
        els += [B((x0, 6.2, 5), (x1, 7, 5.8), IRON), B((x0, 6.2, 10.4), (x1, 7, 11.2), IRON)]     # iron bearers
        els += [B((x, 8, 13.1), (x + 1, 17.5, 13.7), IRON) for x in ((7.5,) if left and right else (3.5, 11.5) if not (left or right) else (9.5,) if left else (5.5,))]
        if not (left and right):                                                                  # a run's joint: an iron leg, gilt feet
            at = 14 if left else 0.5 if right else 7.25
            els += [B((at, 0.5, 5), (at + 1.5, 6.2, 5.8), IRON), B((at, 0.5, 10.4), (at + 1.5, 6.2, 11.2), IRON), B((at + 0.35, 3, 5.8), (at + 1.15, 3.8, 10.4), IRON),
                    B((at - 0.25, 0, 4.6), (at + 1.75, 0.5, 6.2), "gold"), B((at - 0.25, 0, 10), (at + 1.75, 0.5, 11.6), "gold")]
        if left:
            els += bench_end()
        if right:
            els += mirror(bench_end())
        return els
    block("castle_garden_bench", "Castle Garden Bench", [bench(True, True), bench(True, False), bench(False, False), bench(False, True)], shape=(0, 0, 3, 16, 9, 14))

    # ---------------------------------------------------------------- the urn
    def urn(planting):
        els = [sq(8, 0, 1.5, 4.5, ASH), sq(8, 1.5, 3, 3.5, ST), sq(8, 3, 4, 2.5, ST), sq(8, 4, 5.5, 1.25, ST), sq(8, 5.5, 6.25, 1.75, BRZ),
               disc(8, 8, 6.25, 7.5, 3.5, ST), disc(8, 8, 7.5, 11.5, 5, ST), disc(8, 8, 11.5, 12.5, 4, ST), disc(8, 8, 12.5, 13.5, 5.5, ST),
               four((7.25, 7.5, 2.6), (8.75, 11, 3), ST), four((7.5, 8.25, 2.45), (8.5, 10.25, 2.6), BRZ),      # a rib and a bronze mask on each side
               disc(8, 8, 13.5, 13.8, 4.5, SOIL)]
        for s in (0, 1):                                                                           # the handles
            h = [B((1.4, 9, 7.25), (3, 10, 8.75), ST), B((1.4, 10, 7.25), (2.3, 12, 8.75), ST), B((1.4, 12, 7.25), (3, 12.75, 8.75), ST)]
            els += mirror(h) if s else h
        if planting in ("blue", "yellow"):
            m, sp = "garden_mass_" + planting, "garden_spray_" + planting
            els += [disc(8, 8, 13.8, 16.5, 5, m), disc(8, 8, 16.5, 19, 3.5, m), sq(8, 19, 21, 2, m),
                    sprays(8, 14, 8, 14, 12, sp), plane(8, 15, 6.5, 10, 10, sp, 0, 3), plane(8, 15, 9.5, 10, 10, sp, 0, 5),
                    plane(6.5, 15, 8, 10, 10, sp, u0=1, ew=True), plane(9.5, 15, 8, 10, 10, sp, u0=6, ew=True)]
            els += [petal(x, y, z, 1.5, PET[planting]) for x, y, z in ((4.5, 16.5, 5), (11, 16.5, 4.5), (3.5, 16, 10), (12, 16.5, 11), (6, 19, 5.5), (10.5, 19, 9), (8, 21, 8), (6, 19, 10.5))]
        elif planting == "ball":
            els += [B((7.4, 13.8, 7.4), (8.6, 15.5, 8.6), "walnut"), ball(8, 20.5, 8, 5.5, LEAF, 7)]
        else:
            iv = "garden_ivy_mass"
            els += [disc(8, 8, 13.8, 16, 4.5, iv), disc(8, 8, 16, 18.5, 4, iv), disc(8, 8, 18.5, 21, 3, iv), sq(8, 21, 23, 1.5, iv),
                    B((5, 17, 8.5), (7.5, 19.5, 11), iv), B((9, 19, 5.5), (11, 21.5, 7.5), iv), B((7.5, 23, 6.75), (9, 25, 8.25), iv),
                    B((5.5, 20.5, 6), (7, 22, 7.5), iv)]
            for k, (a, low) in enumerate(((4, 4), (10, 7.5), (5.5, 1.5), (9, 6))):                 # a trail down each side, each its own length
                els += [T(k, (a, low, 2.1), (a + 3, 14, 2.3), "garden_climb_ivy", faces=("north", "south"), shade=False),
                        T(k, (a + 0.5, 12.5, 1.6), (a + 2.5, 14.5, 3), iv), T(k, (a + 1, low + 1, 1.9), (a + 2, low + 2.5, 2.5), iv)]
        return els
    block("castle_urn", "Castle Urn", [urn("blue"), urn("yellow"), urn("ball"), urn("ivy")], shape=(3, 0, 3, 13, 16, 13))

    # ---------------------------------------------------------------- the statue: two blocks tall
    def pedestal():
        return [sq(8, 0, 2, 7, BLK), sq(8, 2, 3, 6, ST), sq(8, 3, 8, 5, BLK), sq(8, 8, 9.5, 6.5, ST), sq(8, 9.5, 10, 5.5, BLK),
                four((4, 3, 2.6), (12, 8, 3), BLK),                                                # a raised field on each face
                B((5, 4.25, 2.4), (11, 7, 2.6), "garden_plaque", faces=("north", "up", "down", "west", "east"), uv={"north": (0, 0, 16, 16)})]

    def knight(upper):
        if not upper:
            return pedestal() + [
                B((5, 10, 5.5), (7.5, 11.2, 9.75), ST), B((8.5, 10, 5.5), (11, 11.2, 9.75), ST),                       # the feet
                B((5.25, 11.2, 7), (7.25, 16, 9.5), ST), B((8.75, 11.2, 7), (10.75, 16, 9.5), ST),                     # the greaves
                B((5, 14.5, 6.6), (7.5, 16, 9.75), ST), B((8.5, 14.5, 6.6), (11, 16, 9.75), ST),                       # the knees
                B((4, 10, 9.75), (12, 16, 11.5), S2), B((3.5, 10, 10.5), (12.5, 12, 12.25), S2),
                [B((x, 12, 11.5), (x + 1, 16, 11.9), ST) for x in (5.5, 7.5, 9.5)],                            # the cloak falling behind
                B((7.5, 10, 4.9), (8.5, 16, 5.5), BRZ)]                                                                # the sword's point on the stone
        return [B((5.25, 0, 7), (7.25, 3, 9.5), ST), B((8.75, 0, 7), (10.75, 3, 9.5), ST),                             # the thighs
                B((4.75, 2, 6.5), (11.25, 4.5, 10), ST), B((5.5, 1, 6.3), (7.25, 3, 6.5), ST), B((8.75, 1, 6.3), (10.5, 3, 6.5), ST),   # the skirt of plates
                B((4.6, 4.5, 6.35), (11.4, 5.3, 10.15), S2),                                                          # the belt
                B((4.75, 5.3, 6.5), (11.25, 10.5, 10), ST), B((6.25, 6.25, 6.1), (9.75, 10, 6.5), ST),                 # the breastplate, its ridge
                B((7.6, 6.5, 5.95), (8.4, 9.75, 6.1), SH),
                B((2.75, 9, 6.25), (5.5, 11.25, 10.25), ST), B((10.5, 9, 6.25), (13.25, 11.25, 10.25), ST),            # the pauldrons
                B((3, 5.75, 7), (4.75, 9, 9.5), ST), B((11.25, 5.75, 7), (13, 9, 9.5), ST),                            # the arms, bent to the hilt
                B((3.25, 5, 5), (4.9, 6.6, 7.5), ST), B((11.1, 5, 5), (12.75, 6.6, 7.5), ST),
                B((4.9, 5.1, 4.7), (6.75, 6.5, 6), ST), B((9.25, 5.1, 4.7), (11.1, 6.5, 6), ST),
                B((6.75, 4.9, 4.5), (9.25, 6.9, 6), ST),                                                               # the hands
                B((7.5, 0, 4.9), (8.5, 4.5, 5.5), BRZ), B((5.75, 4.1, 4.7), (10.25, 4.9, 5.7), BRZ),                   # the blade, the guard
                B((7.4, 6.9, 4.7), (8.6, 8.1, 5.9), "gold"),                                                           # the pommel
                B((4.5, 0, 10), (11.5, 10, 11), S2), B((4, 0, 10.75), (12, 6, 11.5), S2),
                B((5.5, 0, 11.5), (6.5, 7, 11.9), ST), B((7.5, 0, 11.5), (8.5, 5, 11.9), ST), B((9.5, 0, 11.5), (10.5, 8, 11.9), ST),
                B((5.5, 6, 11), (6.5, 9.5, 11.4), ST), B((9.5, 6, 11), (10.5, 9.5, 11.4), ST),                              # the cloak
                B((7, 10.5, 7.25), (9, 11.5, 9.25), ST),                                                               # the neck
                B((6, 11.5, 6), (10, 15.5, 10), ST), B((5.75, 12.5, 5.75), (10.25, 13, 10.25), S2),                    # the helm, its band
                B((6.5, 13.4, 5.85), (9.5, 14.1, 6), SH, faces=("north", "up", "down", "west", "east")),               # the slit
                B((7.6, 11.5, 5.5), (8.4, 15.5, 6), ST),                                                               # the nasal
                B((7.5, 15.5, 6), (8.5, 16.5, 10.5), S2), B((7.4, 13.5, 10), (8.6, 17.25, 11.5), S2)]                  # the crest and its plume

    def king(upper):
        if not upper:
            return pedestal() + [
                B((4.5, 10, 5.5), (11.5, 16, 10.5), ST), B((4, 10, 5), (12, 11, 11), ST),                              # the robe to the ground, its hem
                B((5, 11, 5.1), (6.25, 16, 5.5), ST), B((7.25, 11, 5.1), (8.75, 16, 5.5), ST), B((9.75, 11, 5.1), (11, 16, 5.5), ST),     # its folds
                B((6.25, 11, 5.4), (7.25, 16, 5.5), SH, faces=("north",)), B((8.75, 11, 5.4), (9.75, 16, 5.5), SH, faces=("north",)),
                B((5.5, 10, 4.2), (7.25, 10.9, 5), ST), B((8.75, 10, 4.2), (10.5, 10.9, 5), ST),                       # the toes
                B((3.5, 10, 10.5), (12.5, 16, 12), S2), B((3, 10, 11), (13, 12.5, 13), S2),
                B((5, 12.5, 12), (6.25, 16, 12.4), ST), B((7.4, 12.5, 12), (8.6, 16, 12.4), ST), B((9.75, 12.5, 12), (11, 16, 12.4), ST),
                B((3.5, 10, 3.9), (4.3, 16, 4.7), "gold"), B((3.25, 10, 3.65), (4.55, 10.6, 4.95), "gold")]                # the sceptre's foot                            # the mantle's train
        return [B((4.75, 0, 6), (11.25, 5, 10.5), ST), B((7.6, 0, 5.85), (8.4, 4.2, 6), SH),
                B((4.6, 4.2, 5.85), (11.4, 5, 10.6), "gold"), B((7.25, 3.9, 5.6), (8.75, 5.3, 5.85), "gold"),          # the girdle, its clasp
                B((4.75, 5, 6.25), (11.25, 10.5, 10.25), ST),
                B((4.5, 5, 10.25), (11.5, 10, 11.5), S2), B((3.5, 0, 10.5), (12.5, 5, 12), S2),
                B((5, 0, 12), (6.25, 4.5, 12.4), ST), B((7.4, 0, 12), (8.6, 5, 12.4), ST), B((9.75, 0, 12), (11, 4, 12.4), ST),
                B((5.5, 5, 11.5), (6.5, 9, 11.9), ST), B((7.5, 5, 11.5), (8.5, 9.5, 11.9), ST), B((9.5, 5, 11.5), (10.5, 8.5, 11.9), ST),                                                                 # the mantle
                B((3.5, 9.5, 5.5), (12.5, 11, 11.5), ST), B((4, 8.5, 5.75), (6, 9.5, 6.25), ST), B((10, 8.5, 5.75), (12, 9.5, 6.25), ST),   # the ermine collar
                B((3, 6, 7), (4.75, 9.5, 9.5), ST), B((3, 5.5, 4.5), (4.75, 7, 7), ST), B((2.9, 5.3, 3.6), (4.9, 7.3, 5), ST),          # the arm with the sceptre
                B((3.5, 0, 3.9), (4.3, 12, 4.7), "gold"), B((3, 12, 3.4), (4.8, 13.5, 5.2), "gold"), B((3.5, 13.5, 3.9), (4.3, 14.75, 4.7), "gold"),
                B((2.6, 12.5, 3.9), (5.2, 13, 4.7), "gold"),
                B((11.25, 6, 7), (13, 9.5, 9.5), ST), B((10, 5.5, 4.8), (12.8, 7, 7), ST),                             # the arm with the orb
                B((9.75, 7, 4.2), (11.75, 9, 6.2), "gold"), B((10.5, 9, 4.95), (11, 10.25, 5.45), "gold"), B((10.1, 9.5, 4.95), (11.4, 9.9, 5.45), "gold"),
                B((7, 10.5, 7.25), (9, 11, 9.25), ST),
                B((6, 11, 6), (10, 15, 10), ST),                                                                       # the head
                B((6.25, 10.25, 5.4), (9.75, 12.6, 6), S2), B((7, 9, 5.5), (9, 10.25, 6), S2),                         # the beard
                B((7.6, 12.75, 5.5), (8.4, 13.75, 6), ST),                                                             # the nose
                B((6.5, 13.6, 5.9), (7.5, 14.1, 6), SH, faces=("north",)), B((8.5, 13.6, 5.9), (9.5, 14.1, 6), SH, faces=("north",)),
                B((5.5, 11, 7), (6, 14.75, 10.4), S2), B((10, 11, 7), (10.5, 14.75, 10.4), S2), B((5.75, 10.5, 10), (10.25, 14.75, 10.6), S2),   # the hair
                B((5.6, 14.75, 5.6), (10.4, 15.75, 10.4), "gold"),                                                     # the crown
                [T(k, (5.6, 15.75, 5.6), (6.6, 17.25, 6.6), "gold") for k in range(4)], [T(k, (7.5, 15.75, 5.6), (8.5, 16.75, 6.4), "gold") for k in range(4)],
                B((7.5, 15, 5.4), (8.5, 15.6, 5.6), "velvet_blue")]                                                    # its stone
    block("castle_statue", "Castle Statue", [knight(False), knight(True), king(False), king(True)], shape=(1, 0, 1, 15, 16, 15))

    # ---------------------------------------------------------------- the lamp post: three blocks tall
    def lantern(cx):
        els = [B((cx - 0.4, 5.5, 7.6), (cx + 0.4, 7, 8.4), IRON),
               B((cx - 1.25, 5, 6.75), (cx + 1.25, 5.75, 9.25), IRON), B((cx - 2, 4.5, 6), (cx + 2, 5, 10), IRON), B((cx - 2.75, 4, 5.25), (cx + 2.75, 4.5, 10.75), "gold"),
               B((cx - 1.75, 0, 6.25), (cx + 1.75, 4, 9.75), "garden_glow", faces=NESW, uv=glow, shade=False),
               B((cx - 2.5, -0.5, 5.5), (cx + 2.5, 0, 10.5), "gold"), B((cx - 1.5, -1.1, 6.5), (cx + 1.5, -0.5, 9.5), IRON), B((cx - 0.5, -2, 7.5), (cx + 0.5, -1.1, 8.5), "gold")]
        els += [B((cx + sx * 2.3 - 0.35, 0, 8 + sz * 2.3 - 0.35), (cx + sx * 2.3 + 0.35, 4, 8 + sz * 2.3 + 0.35), "gold") for sx in (-1, 1) for sz in (-1, 1)]
        return els

    lamp_base = [sq(8, 0, 2, 5.5, ASH), sq(8, 2, 3.5, 4.5, ST), sq(8, 3.5, 5, 3.5, ST), four((6.5, 2, 3.2), (9.5, 4.25, 3.5), SH, faces=("north", "up", "west", "east")),
                 sq(8, 5, 6.5, 2.75, IRON), sq(8, 6.5, 7, 2.25, "gold"), sq(8, 7, 11, 1.75, IRON), four((7.5, 7.25, 5.9), (8.5, 10.75, 6.25), IRON),
                 sq(8, 11, 11.75, 2.25, "gold"), sq(8, 11.75, 13, 1.5, IRON), sq(8, 13, 16, 1, IRON)]
    lamp_shaft = [sq(8, 0, 16, 1, IRON), sq(8, 5.5, 6, 1.75, "gold"), sq(8, 6, 8.5, 1.5, IRON), sq(8, 8.5, 9, 1.75, "gold"),
                  B((3.5, 12.6, 7.6), (12.5, 13.4, 8.4), IRON), B((2.75, 12.25, 7.25), (4, 13.75, 8.75), "gold"), B((12, 12.25, 7.25), (13.25, 13.75, 8.75), "gold"),
                  sq(8, 12.25, 13.75, 1.4, IRON)]                                                  # the ladder bar a lamplighter leans on
    arm = [B((-3.5, 7, 7.5), (7, 8, 8.5), IRON),                                                   # one arm: out, a curl up at its end, a curl under it
           B((-4.5, 7, 7.5), (-3.5, 10.5, 8.5), IRON), B((-3.5, 9.5, 7.5), (-1.5, 10.5, 8.5), IRON), B((-2.5, 8.6, 7.6), (-1.5, 9.5, 8.4), IRON),
           B((5.5, 3.5, 7.6), (7, 4.4, 8.4), IRON), B((4.5, 4.4, 7.6), (5.5, 5.4, 8.4), IRON), B((3.5, 5.4, 7.6), (4.5, 6.2, 8.4), IRON), B((2.5, 6.2, 7.6), (3.5, 7, 8.4), IRON),
           B((1.5, 5.4, 7.6), (2.5, 6.2, 8.4), IRON), B((1.5, 4.6, 7.6), (3.5, 5.4, 8.4), IRON),
           B((2.25, 7.9, 7.25), (3.75, 8.6, 8.75), "gold")] + lantern(-0.5)
    lamp_head = [sq(8, 0, 9, 1, IRON), sq(8, 2.5, 3.25, 1.5, "gold"), sq(8, 6.5, 8.5, 1.5, IRON), sq(8, 9, 10, 1.75, IRON), sq(8, 10, 10.5, 2.25, "gold"),
                 sq(8, 10.5, 12, 1.25, IRON), sq(8, 12, 14, 0.6, IRON), sq(8, 14, 15.5, 1, "gold"), sq(8, 15.5, 16.5, 0.4, "gold"),
                 arm, mirror(arm)]
    block("castle_lamp_post", "Castle Lamp Post", [lamp_base, lamp_shaft, lamp_head], shape=(5.5, 0, 5.5, 10.5, 16, 10.5), light=15)

    # ---------------------------------------------------------------- topiary in a tub
    def tub(glazed):
        m = "garden_glaze" if glazed else ST
        els = [four((3.5, 0, 3.5), (5.5, 0.75, 5.5), "gold" if glazed else ST), sq(8, 0.75, 2, 5, m if glazed else ASH), sq(8, 2, 7, 4.5, m),
               ring(3, 3, 13, 13, 7, 8.5, 1.25, "gold" if glazed else ST), B((4.25, 7.8, 4.25), (11.75, 8, 11.75), SOIL, faces=("up",)),
               sq(8, 7, 7.8, 3.75, SOIL)]
        if glazed:
            els += [four((3.4, 2.75, 3.4), (12.6, 3.25, 3.5), "gold", faces=("north", "up", "down")), four((7, 4, 3.3), (9, 6, 3.5), "gold"),
                    four((7.5, 4.5, 3.2), (8.5, 5.5, 3.3), "garden_glaze")]
        else:
            els += [four((5, 3, 3.4), (11, 6, 3.5), SH, faces=("north",)), four((7, 3.75, 3.2), (9, 5.25, 3.5), BRZ)]
        return els

    def topiary(kind):
        els = tub(kind in (1, 3))
        if kind == 0:                                                                              # a cone
            els += [sq(8, 7.8, 9.5, 0.75, "walnut")]
            for i, r in enumerate((5.5, 5.5, 4.5, 4, 3, 2.5, 1.5, 1)):
                els += disc(8, 8, 9 + i * 2.65, 9 + (i + 1) * 2.65, r, LEAF)
        elif kind == 1:                                                                            # a ball on a stem
            els += [sq(8, 7.8, 19, 0.75, "walnut"), disc(8, 8, 8, 9.5, 2.5, LEAF), ball(8, 24, 8, 6, LEAF, 8)]
        elif kind == 2:                                                                            # a spiral: a ribbon of leaf winding up the stem
            els += [sq(8, 7.8, 29, 0.75, "walnut")]
            for i in range(17):
                r = 3.6 - i * 0.14
                a = i * math.pi / 4
                cx, cz, y = 8 + q(math.sin(a) * r * 0.7), 8 - q(math.cos(a) * r * 0.7), 8.6 + i * 1.2
                els += [B((cx - q(r), y, cz - q(r)), (cx + q(r), y + 2, cz + q(r)), LEAF)]
            els += [sq(8, 29, 31, 1, LEAF)]
        else:                                                                                      # three tiers
            els += [sq(8, 7.8, 29, 0.75, "walnut")]
            for y, h, r in ((9.5, 6, 5.5), (18, 5, 4.25), (25, 4.5, 3)):
                for j, f in enumerate((0.72, 1, 1, 0.72)):
                    els += disc(8, 8, y + j * h / 4, y + (j + 1) * h / 4, q(r * f), LEAF)
            els += [sq(8, 29.5, 30.5, 1, LEAF)]
        return els
    block("castle_topiary", "Castle Topiary", [topiary(k) for k in range(4)], shape=(3, 0, 3, 13, 24, 13))

    # ---------------------------------------------------------------- the flower bed
    def bed(kind):
        els = [four((0, 0, 0), (2.5, 5.5, 2.5), ST), four((0.4, 5.5, 0.4), (2.1, 6.25, 2.1), ST),                       # corner blocks with a cap
               four((2.5, 0, 0.25), (13.5, 4, 2), ASH), four((2.5, 4, 0), (13.5, 5, 2.25), ST),                         # the kerb and its coping
               B((2, 3.8, 2), (14, 4, 14), SOIL, faces=("up",))]
        spots = ((5, 5), (11, 5), (8, 8), (5, 11), (11, 11))
        if kind == "mix":
            for i, (lo, hi) in enumerate((((2.1, 4, 2.1), (8, 7.5, 8)), ((8, 4, 2.1), (13.9, 7, 8)), ((2.1, 4, 8), (8, 7, 13.9)), ((8, 4, 8), (13.9, 7.5, 13.9)))):
                els.append(B(lo, hi, "garden_mass_" + ("blue", "yellow")[i in (1, 2)]))
            els += [B((6, 7, 6), (10, 9, 10), "garden_mass_yellow"), petal(8, 9, 8, 2, 3)]
            for i, (x, z) in enumerate(spots):
                k = ("blue", "yellow", "yellow", "yellow", "blue")[i]
                els += [sprays(x, 5, z, 8, 9, "garden_spray_" + k, i * 2), petal(x + 1.5, 8, z - 1.5, 1.5, PET[k]), petal(x - 2, 7.5, z + 1, 1.5, PET[k])]
            return els
        m, sp = "garden_mass_" + kind, "garden_spray_" + kind
        if kind == "lavender":                                                                     # three clipped rows, spikes standing out of them
            for z in (2.4, 6.4, 10.4):
                els += [B((2.2, 4, z), (13.8, 8, z + 3.2), m), B((2.8, 8, z + 0.6), (13.2, 9.5, z + 2.6), m),
                        plane(8, 2, z + 1.6, 12, 12.5, sp), plane(8, 1, z + 0.5, 12, 12.5, sp, u0=3), plane(8, 1, z + 2.7, 12, 12.5, sp, u0=2)]
                els += [plane(x, 2, z + 1.6, 3.2, 12.5, sp, u0=i * 3 % 12, ew=True) for i, x in enumerate((3.5, 5.5, 7.5, 9.5, 11.5, 12.5))]
            return els
        tall = kind == "lily"
        els += [B((2.1, 4, 2.1), (13.9, 7, 13.9), m), B((3, 7, 3), (8, 9, 7.5), m), B((8.5, 7, 8.5), (13, 9.5 if not tall else 8.5, 13), m),
                B((3.5, 7, 9), (7.5, 8.5, 13), m), B((9, 7, 3.5), (12.5, 8.5, 7), m)]
        for i, (x, z) in enumerate(spots):
            els += [sprays(x, 5.5 if tall else 5, z, 8, 9, sp, i * 2)]
            if not tall:
                els += [petal(x + 1, 9.5 if i in (0, 3) else 9, z - 1.5, 2, PET[kind]), petal(x - 2, 8.5, z + 1.5, 1.5, PET[kind])]
            else:
                els += [petal(x + 1.5, 9, z - 1, 1.5, 1), petal(x - 1.5, 8.5, z + 1.5, 1.5, 1), B((x + 1.25, 10.5, z - 1.25), (x + 1.75, 11, z - 0.75), "gold")]
        return els
    block("castle_flower_bed", "Castle Flower Bed", [bed("red"), bed("lily"), bed("mix"), bed("lavender")], shape=(0, 0, 0, 16, 5, 16), collide=False)

    # ---------------------------------------------------------------- the trellis, flat against the wall
    def trellis(kind):
        W = "oak"
        els = [B((0.75, 0, 14.5), (2, 30, 15.9), W), B((14, 0, 14.5), (15.25, 30, 15.9), W),                           # the stiles
               B((0.25, 29, 14.3), (15.75, 30.5, 16), W), B((0.75, 0, 14.4), (15.25, 1.25, 16), W),                    # head and foot
               B((0.6, 30.5, 14.4), (2.15, 32, 15.95), "gold"), B((13.85, 30.5, 14.4), (15.4, 32, 15.95), "gold"),     # gilt knobs
               B((7, 30.5, 14.6), (9, 31.5, 15.8), W)]
        els += [B((x, 1.25, 15.2), (x + 0.8, 29, 15.8), W) for x in (4.1, 7.6, 11.1)]                                   # the lattice: uprights behind,
        els += [B((2, y, 14.6), (14, y + 0.8, 15.2), W) for y in (4.5, 8, 11.5, 15, 18.5, 22, 25.5)]                    # laths before
        if kind == "bare":
            return els + [B((2, 0, 13), (14, 1.5, 14.4), SOIL), plane(8, 1.5, 14.3, 12, 5, "garden_climb_ivy", u0=2)]   # a dug strip, the first shoots
        c = "garden_climb_" + kind
        lm = "garden_ivy_mass" if kind == "ivy" else LEAF
        els += [plane(8, 0, 14.3, 16, 16, c), plane(8, 16, 14.3, 16, 11, c), plane(5, 27, 14.3, 6, 2.5, c, u0=1)]
        if kind != "ivy":
            els += [plane(8, 2, 13.7, 12, 16, c, u0=3)]
        rng = random.Random(len(kind) * 7 + 3)
        for i in range(8):                                                # clumps of leaf standing proud
            x, y, s = rng.uniform(2, 13), 1 + i * 3.3 + rng.uniform(-1, 1), rng.choice((2, 2.5, 3))
            els.append(B((q(x) - s / 2, q(y), 14.3 - s * 0.55), (q(x) + s / 2, q(y) + s, 14.6), lm))
        if kind != "ivy":
            for i in range(9):                                                                     # roses
                x, y = rng.uniform(2, 13), 3 + i * 3 + rng.uniform(-1, 1)
                els.append(petal(q(x), q(y), 13.4, 2, PET[kind]))
        return els
    block("castle_trellis", "Castle Trellis", [trellis("red"), trellis("white"), trellis("ivy"), trellis("bare")], shape=(0, 0, 14, 16, 16, 16), collide=False)

    # ---------------------------------------------------------------- the sundial
    dial = [sq(8, 0, 2, 5.5, ASH), sq(8, 2, 3.5, 4, ST), sq(8, 3.5, 4.5, 2.5, ST), disc(8, 8, 4.5, 6, 3.5, ST), disc(8, 8, 6, 9, 3, ST),   # a turned baluster
            sq(8, 9, 10.5, 1.5, ST), sq(8, 10.5, 11.25, 2.25, BRZ), sq(8, 11.25, 12.5, 1.75, ST), sq(8, 12.5, 13.5, 3, ST),
            disc(8, 8, 13.5, 15, 5.5, ST),                                                                                   # the table
            four((7.25, 6.25, 4.7), (8.75, 8.75, 5), SH, faces=("north",)),
            disc(8, 8, 15, 15.5, 4.5, "garden_dial"),                                                                        # the bronze plate
            B((7.5, 15.5, 4.5), (8.5, 16.5, 11), "gold"), B((7.5, 16.5, 6.5), (8.5, 17.5, 11), "gold"), B((7.5, 17.5, 8.25), (8.5, 18.75, 11), "gold"),
            B((7.5, 18.75, 9.75), (8.5, 20, 11), "gold"), B((7.25, 15.5, 11), (8.75, 21, 11.75), BRZ),                       # the gnomon, its bronze back
            four((7.5, 15.5, 3.5), (8.5, 16, 4.25), "gold")]                                                                 # a stud at each quarter
    block("castle_sundial", "Castle Sundial", [dial], shape=(3, 0, 3, 13, 16, 13))

    # ---------------------------------------------------------------- the bird bath
    bath = [sq(8, 0, 1.5, 4.5, ASH), sq(8, 1.5, 2.5, 3.5, ST), sq(8, 2.5, 9.5, 1.75, ST), four((6, 2.5, 6), (7, 9, 7), ST),  # a stem with a rib at each corner
            sq(8, 5.5, 6.25, 2.25, BRZ), sq(8, 9.5, 10.5, 2.75, ST), disc(8, 8, 10.5, 12, 4.5, ST), disc(8, 8, 12, 13.5, 6.5, ST),
            disc(8, 8, 13.5, 14.2, 6.5, WATER),                                                                              # the water
            B((1, 13.5, 4.5), (2, 15, 11.5), ST), B((14, 13.5, 4.5), (15, 15, 11.5), ST), B((4.5, 13.5, 1), (11.5, 15, 2), ST), B((4.5, 13.5, 14), (11.5, 15, 15), ST),   # the rim
            B((2, 13.5, 2), (4.5, 15, 3), ST), B((2, 13.5, 3), (3, 15, 4.5), ST), B((11.5, 13.5, 2), (14, 15, 3), ST), B((13, 13.5, 3), (14, 15, 4.5), ST),
            B((2, 13.5, 13), (4.5, 15, 14), ST), B((2, 13.5, 11.5), (3, 15, 13), ST), B((11.5, 13.5, 13), (14, 15, 14), ST), B((13, 13.5, 11.5), (14, 15, 13), ST),
            B((1.2, 15, 6.4), (1.5, 16, 6.7), BRZ), B((1.2, 15, 7.3), (1.5, 16, 7.6), BRZ),                                  # the bronze bird: legs,
            B((0.5, 16, 5.75), (2.5, 17.75, 8.25), BRZ), B((0.75, 17, 8.25), (2.25, 18.5, 9.75), BRZ),                       # body, tail lifted,
            B((0.75, 17.5, 4.5), (2.25, 19.25, 6), BRZ), B((1.2, 18, 3.6), (1.8, 18.5, 4.5), "gold"),                        # head and gilt beak
            B((9, 14.2, 9.5), (11, 14.3, 11), LEAF, faces=("up",))]                                                          # a leaf adrift
    block("castle_bird_bath", "Castle Bird Bath", [bath], shape=(1.5, 0, 1.5, 14.5, 15, 14.5))

    # ---------------------------------------------------------------- the well: two blocks tall
    def bucket(x, y, z):
        return [B((x, y, z), (x + 4, y + 4.5, z + 4), "oak"), B((x - 0.2, y + 0.75, z - 0.2), (x + 4.2, y + 1.5, z + 4.2), IRON),
                B((x - 0.2, y + 3, z - 0.2), (x + 4.2, y + 3.75, z + 4.2), IRON), B((x + 0.5, y + 4.5, z + 0.5), (x + 3.5, y + 4.6, z + 3.5), WATER, faces=("up",)),
                ring(x, z, x + 4, z + 4, y + 4.5, y + 5, 0.5, "oak"),
                B((x - 0.3, y + 3.75, z + 1.7), (x + 0.1, y + 7, z + 2.3), IRON), B((x + 3.9, y + 3.75, z + 1.7), (x + 4.3, y + 7, z + 2.3), IRON),
                B((x - 0.3, y + 7, z + 1.7), (x + 4.3, y + 7.5, z + 2.3), IRON)]

    well_lo = [B((3, 0, 0), (13, 11, 3), ASH), B((3, 0, 13), (13, 11, 16), ASH), B((0, 0, 3), (3, 11, 13), ASH), B((13, 0, 3), (16, 11, 13), ASH),
               four((1, 0, 1), (3, 11, 3), ASH),
               B((3.5, 11, -0.5), (12.5, 12.5, 3.5), ST), B((3.5, 11, 12.5), (12.5, 12.5, 16.5), ST), B((-0.5, 11, 3), (3.5, 12.5, 13), ST), B((12.5, 11, 3), (16.5, 12.5, 13), ST),
               four((0.5, 11, 0.5), (3.5, 12.5, 3), ST),                                                                 # the coping
               B((3, 5, 3), (13, 5.2, 13), WATER, faces=("up",)), B((3, 0, 3), (13, 5, 13), "soot", faces=("up",)),
               B((0.5, 12.5, 6.75), (2.75, 16, 9.25), "oak"), B((13.25, 12.5, 6.75), (15.5, 16, 9.25), "oak"),           # the posts
               B((0.25, 12.5, 6.5), (3, 13.5, 9.5), IRON), B((13, 12.5, 6.5), (15.75, 13.5, 9.5), IRON),                 # their iron shoes
               B((7.6, 13, 7.6), (8.4, 16, 8.4), "garden_rope"), B((7.25, 11.5, 7.6), (8.75, 13, 8.4), IRON), B((7.25, 10.75, 7.6), (7.9, 11.5, 8.4), IRON),   # the rope's hook
               bucket(8.5, 12.5, -0.25),
               B((4, 12.5, 0.5), (7.5, 13.25, 3), "garden_rope"), B((4.5, 13.25, 1), (7, 13.9, 2.5), "garden_rope")]     # a coil of spare rope
    well_hi = [B((0.5, 0, 6.75), (2.75, 11, 9.25), "oak"), B((13.25, 0, 6.75), (15.5, 11, 9.25), "oak"),
               B((-1.5, 5.6, 7.6), (18, 6.4, 8.4), IRON),                                                                # the axle
               B((3.25, 4.5, 6.5), (12.75, 7.5, 9.5), "oak"), B((3.25, 4.25, 6.25), (4, 7.75, 9.75), IRON), B((12, 4.25, 6.25), (12.75, 7.75, 9.75), IRON),   # the drum
               B((5, 4.2, 6.2), (11, 7.8, 9.8), "garden_rope"), B((7.6, 0, 7.6), (8.4, 4.2, 8.4), "garden_rope"),
               B((17.2, 2, 7.6), (18, 6.4, 8.4), IRON), B((18, 1.75, 7.4), (20.5, 3, 8.6), "walnut"),                    # the crank
               B((0.25, 4.75, 6.5), (3, 7.25, 9.5), IRON), B((13, 4.75, 6.5), (15.75, 7.25, 9.5), IRON),                 # the bearings
               B((-1, 11, 6.5), (17, 12.5, 9.5), "oak"),                                                                 # the tie beam
               B((2.75, 8.5, 7.25), (4.25, 9.5, 8.75), "oak"), B((4.25, 9.5, 7.25), (5.75, 11, 8.75), "oak"),            # braces
               B((11.75, 8.5, 7.25), (13.25, 9.5, 8.75), "oak"), B((10.25, 9.5, 7.25), (11.75, 11, 8.75), "oak")]
    for x in (0, 14):                                                                                                    # the gables
        well_hi += [B((x, 12.5, 1), (x + 2, 14, 15), "oak"), B((x, 14, 3.5), (x + 2, 15.5, 12.5), "oak"), B((x, 15.5, 6), (x + 2, 17, 10), "oak")]
    for y, a, b in ((12, -2.5, 2.5), (13.5, 0.5, 5), (15, 3, 7.5)):                                                      # slates, lapping up to the ridge
        well_hi += [B((-2.5, y, a), (18.5, y + 1.5, b), "garden_slate"), B((-2.5, y, 16 - b), (18.5, y + 1.5, 16 - a), "garden_slate")]
    well_hi += [B((-2.5, 16.5, 5.5), (18.5, 18, 10.5), "garden_slate"), B((-3, 18, 7), (19, 19, 9), ST),
                B((-3.25, 18.5, 7.25), (-2.5, 20.5, 8.75), "gold"), B((18.5, 18.5, 7.25), (19.25, 20.5, 8.75), "gold")]
    block("castle_well", "Castle Well", [well_lo, well_hi], shape=(0, 0, 0, 16, 16, 16))

    # ---------------------------------------------------------------- the fountain's centrepiece: two blocks tall
    fount_lo = [disc(8, 8, 0, 2, 7, ASH), disc(8, 8, 2, 3.5, 5.5, ST), sq(8, 3.5, 8.5, 3, ST), sq(8, 4.5, 5.25, 3.5, BRZ),
                four((4.5, 3.5, 4.5), (6, 8.5, 6), ST),                                                                  # a pilaster at each corner
                four((6.5, 5.75, 4.8), (9.5, 8, 5), SH, faces=("north",)),
                sq(8, 8.5, 14.5, 4, ST), sq(8, 14.5, 15.25, 4.5, ST), sq(8, 15.25, 16, 3, ST)]
    for k in range(4):                                                                                                   # the lion masks and their water
        fount_lo += [T(k, (5.5, 9.25, 3), (10.5, 14, 4), BRZ), T(k, (5.25, 12.75, 2.75), (10.75, 14.25, 3.5), BRZ),      # face, mane
                     T(k, (5.25, 13.75, 2.75), (6.5, 15, 3.75), BRZ), T(k, (9.5, 13.75, 2.75), (10.75, 15, 3.75), BRZ),  # ears
                     T(k, (5, 9.75, 3.25), (5.5, 13, 4), BRZ), T(k, (10.5, 9.75, 3.25), (11, 13, 4), BRZ),
                     T(k, (6.75, 9.5, 2), (9.25, 11.75, 3), BRZ), T(k, (7.4, 11.75, 2.25), (8.6, 12.75, 3), BRZ),        # muzzle, nose
                     T(k, (6.25, 12, 2.85), (7.1, 12.7, 3), "gold"), T(k, (8.9, 12, 2.85), (9.75, 12.7, 3), "gold"),     # eyes
                     T(k, (7.5, 9.9, 0.25), (8.5, 10.9, 2), FALL), T(k, (7.5, 8.75, -1), (8.5, 10.5, 0.25), FALL),       # the arc
                     T(k, (7.5, 5.5, -2.1), (8.5, 9.5, -1), FALL), T(k, (7.5, 0, -2.9), (8.5, 6.5, -2.1), FALL)]
    fount_hi = [sq(8, 0, 3, 2.5, ST), sq(8, 1, 1.75, 3, BRZ), disc(8, 8, 3, 4.5, 4, ST), disc(8, 8, 4.5, 6.5, 6.5, ST), disc(8, 8, 6.5, 8, 8.5, ST),
                disc(8, 8, 8, 10.4, 9.5, ST), disc(8, 8, 10.4, 10.6, 8.5, WATER),                                        # the bowl, brimming
                four((6.5, 8.6, -1.75), (9.5, 10, -1.5), BRZ), four((7.25, 8.9, -1.9), (8.75, 9.7, -1.75), "gold"),      # a bronze shell on each side
                sq(8, 10, 14, 1.5, ST), sq(8, 11.5, 12.25, 2, BRZ), disc(8, 8, 14, 15.5, 3.5, ST), sq(8, 15.5, 15.75, 2.75, WATER),
                sq(8, 15.5, 17, 1, "gold"), sq(8, 17, 19.5, 1.5, "gold"), sq(8, 19.5, 21, 0.9, "gold"), sq(8, 21, 23, 0.4, "gold"),
                four((7.5, 18, 6), (8.5, 19, 6.5), "gold")]
    for k in range(4):
        fount_hi += [T(k, (7.5, 10.6, 4.25), (8.5, 15.6, 4.5), FALL),                                                    # the dish dribbles to the bowl
                     T(k, (7.25, 15.5, 4.25), (8.75, 15.8, 5.25), WATER)]
        for a in (4, 10.5):                                                                                              # the bowl spills over its lip
            fount_hi += [T(k, (a, 10.4, -1.75), (a + 1.5, 10.65, -0.5), WATER),
                         T(k, (a, -3, -1.9), (a + 1.5, 10.5, -1.6), FALL), T(k, (a, -16, -1.9), (a + 1.5, -3, -1.6), FALL)]
    block("castle_fountain", "Castle Fountain", [fount_lo, fount_hi], shape=(3, 0, 3, 13, 16, 13))

    # ---------------------------------------------------------------- the brazier
    braz = [B((6.75, 0, 1), (9.25, 1, 3.75), IRON), B((7.25, 1, 2.25), (8.75, 10, 3.75), IRON),                           # three legs, each with a foot
            B((1.75, 0, 11), (4.25, 1, 14), IRON), B((2.5, 1, 11.5), (4, 10, 13), IRON), B((11.75, 0, 11), (14.25, 1, 14), IRON), B((12, 1, 11.5), (13.5, 10, 13), IRON),
            B((7.6, 4, 3.75), (8.4, 4.8, 8), IRON), sq(8, 3.5, 5.3, 1.25, "gold"),                                       # the stretchers to a gilt hub
            B((7.6, 4, 8), (8.4, 4.8, 14.2), IRON, rot=("y", 45, (8, 4.4, 8))), B((7.6, 4, 8), (8.4, 4.8, 14.2), IRON, rot=("y", -45, (8, 4.4, 8))),
            disc(8, 8, 9.5, 10.5, 5.5, IRON),                                                                            # the basket's floor
            disc(8, 8, 10.5, 14.5, 4.75, "garden_coals"), B((4.5, 14.5, 5), (8, 15.5, 9), "garden_coals"), B((7.5, 14.5, 7), (11.5, 16, 11), "garden_coals"),
            B((5.5, 14.5, 9.5), (8, 15.25, 11.5), "soot"), B((9, 14.5, 4.5), (11, 15.25, 6.5), "soot"),
            ring(2.5, 2.5, 13.5, 13.5, 12.25, 13, 0.75, IRON), ring(1.75, 1.75, 14.25, 14.25, 15, 16, 0.9, IRON)]         # its hoops
    for k in range(4):
        braz += [T(k, (x, 10.5, 2.5), (x + 0.8, 15, 3.25), IRON) for x in (2.5, 5.2, 7.6, 10, 12.7)]                      # its bars
        braz += [T(k, (1.4, 15.75, 1.4), (2.9, 17, 2.9), "gold")]
    braz += [F.cross((8, 15.25, 8), 9, 9), F.cross((5.5, 15, 6), 5, 6), F.cross((10.5, 15.5, 10), 6, 7), F.cross((10, 15, 5.5), 4, 4.5), F.cross((6, 15, 10.5), 4, 5)]
    block("castle_brazier", "Castle Brazier", [braz], shape=(2, 0, 2, 14, 16, 14), light=15)

    # ---------------------------------------------------------------- the wheelbarrow (its wheel to the north)
    def wheel(r, x0, x1, mat):                                                                                           # eight-sided, about (y 4.4, z 3)
        a, b = q(r * 0.4), q(r * 0.75)
        return [B((x0, 4.4 - r, 3 - a), (x1, 4.4 + r, 3 + a), mat), B((x0, 4.4 - a, 3 - r), (x1, 4.4 + a, 3 + r), mat), B((x0, 4.4 - b, 3 - b), (x1, 4.4 + b, 3 + b), mat)]

    barrow = [wheel(4.4, 7.5, 8.5, IRON), wheel(3.75, 7.1, 8.9, "walnut"),                                                 # the wheel in its iron tyre
              B((6.9, 3.4, 2), (9.1, 5.4, 4), IRON), B((5, 4, 2.6), (11, 4.8, 3.4), IRON),                               # hub and axle
              B((5, 3.75, 2.25), (6, 5.5, 3.75), IRON), B((10, 3.75, 2.25), (11, 5.5, 3.75), IRON)]                      # the forks
    for x in (5, 10):
        barrow += [B((x, 5.5, 1.5), (x + 1, 6.5, 19.5), "oak"), B((x - 0.15, 5.35, 17.5), (x + 1.15, 6.65, 20), "walnut"),  # the shafts, their grips
                   B((x, 0, 14), (x + 1, 5.5, 15), "oak"), B((x - 0.25, 0, 13.75), (x + 1.25, 0.6, 15.25), IRON)]        # the legs, shod
    barrow += [B((6, 2.5, 14.2), (10, 3.3, 14.8), "oak"),
               B((3, 6.5, 7.5), (13, 7.5, 15.5), "oak"),                                                                 # the tray: floor and four boards
               B((2.25, 7.5, 7), (3.25, 12, 16), "oak"), B((12.75, 7.5, 7), (13.75, 12, 16), "oak"),
               B((3.25, 7.5, 7), (12.75, 12.5, 8), "oak"), B((3.25, 7.5, 15), (12.75, 11, 16), "oak"),
               B((2, 9.5, 6.75), (14, 10.25, 7), IRON, faces=("north", "up", "down", "west", "east")),                   # iron straps
               B((2, 7.5, 6.75), (2.25, 12, 7.75), IRON), B((13.75, 7.5, 6.75), (14, 12, 7.75), IRON),
               B((2, 7.5, 15.25), (2.25, 12, 16.25), IRON), B((13.75, 7.5, 15.25), (14, 12, 16.25), IRON),
               B((3.25, 7.5, 8), (12.75, 11.5, 15), SOIL), B((4, 11.5, 8.5), (12, 12.75, 14.5), SOIL), B((5.5, 12.75, 9.5), (10.5, 13.75, 13), SOIL),   # the load
               B((9.9, 12.5, 10.3), (11.4, 15.5, 10.7), "steel", rot=("z", -22.5, (10.6, 12.5, 10.5))),                  # a trowel stuck in it
               B((10.3, 15.5, 10.15), (11, 18.5, 10.85), "walnut", rot=("z", -22.5, (10.6, 12.5, 10.5))),
               B((4.25, 12.75, 11.25), (6.75, 15, 13.75), "garden_clay"), ring(4, 11, 7, 14, 15, 15.6, 0.5, "garden_clay"),   # a potted seedling
               B((4.5, 15.2, 11.5), (6.5, 15.3, 13.5), SOIL, faces=("up",)), B((5.2, 15.3, 12.2), (5.8, 17, 12.8), LEAF),
               B((4.6, 16.5, 12), (6.4, 17.5, 13), LEAF), petal(5.5, 17.5, 12.5, 1.25, 3)]
    block("castle_wheelbarrow", "Castle Wheelbarrow", [barrow], shape=(2, 0, 0, 14, 12, 16))

    # ---------------------------------------------------------------- the beehive: a straw skep on a stand
    hive = [four((2.5, 0, 2.5), (4.25, 5, 4.25), "oak"), four((4.25, 2, 3), (11.75, 3, 3.75), "oak"),
            B((1.5, 5, 1.5), (14.5, 6.5, 14.5), "oak"), B((5, 6.5, 0.25), (11, 7.1, 2.5), "pine"),                        # the board, the bees' landing
            B((5.5, 4, 0.75), (6.5, 6.5, 1.75), "oak"), B((9.5, 4, 0.75), (10.5, 6.5, 1.75), "oak")]
    for i, r in enumerate((5, 5.5, 5.5, 5, 4.5, 3.5, 2.5)):
        hive += disc(8, 8, 6.5 + i * 1.5, 8 + i * 1.5, r, "garden_skep")
    hive += [sq(8, 17, 18, 1.25, "garden_skep"), B((7.6, 18, 7.25), (8.4, 19.5, 7.75), "garden_rope"), B((7.6, 18, 8.25), (8.4, 19.5, 8.75), "garden_rope"),
             B((7.6, 19.5, 7.25), (8.4, 20, 8.75), "garden_rope"),                                                       # the loop it is carried by
             B((7, 6.5, 2.85), (9, 8.25, 3), "soot", faces=("north", "up", "west", "east")),                             # the door
             B((6.5, 8.25, 2.7), (9.5, 8.75, 3), "garden_rope")]
    bee = {f: (8, 4, 12, 8) for f in ALL}
    hive += [B(lo, tuple(v + s for v, s in zip(lo, (0.9, 0.6, 0.9))), "garden_petals", uv=bee)
             for lo in ((9.6, 7.1, 1), (5.6, 7.1, 1.5), (10, 9.5, 2.1), (5.2, 11, 2.1), (8.6, 14.6, 3.2))]                # bees about the door
    block("castle_beehive", "Castle Beehive", [hive], shape=(2.5, 0, 2.5, 13.5, 16, 13.5))

    # ---------------------------------------------------------------- the archery butt
    butt = []
    for x0, x1, y0, y1 in ((3, 13, 9, 25), (1, 3, 11, 23), (13, 15, 11, 23), (0, 1, 13, 21), (15, 16, 13, 21)):          # a round straw boss, its face painted
        butt += [B((x0, y0, 5), (x1, y1, 9), "straw", faces=("down", "up", "south", "west", "east")),
                 B((x0, y0, 5), (x1, y1, 9), "garden_target", faces=("north",), uv={"north": (x0, 25 - y1, x1, 25 - y0)})]
    butt += [B((2.5, 0, 9), (4.25, 15, 10.75), "oak"), B((11.75, 0, 9), (13.5, 15, 10.75), "oak"),                        # the stand: two legs, a bar,
             B((1.5, 13, 9.25), (14.5, 14.5, 10.5), "oak"), B((7, 14.5, 9), (9, 22, 10.25), "oak"),                      # a back board,
             B((7.1, -1.5, 9.5), (8.9, 17, 11), "oak", rot=("x", -22.5, (8, 17, 10.25))),                              # and a prop slanting back
             B((2.25, 0, 8.75), (4.5, 0.75, 11), IRON), B((11.5, 0, 8.75), (13.75, 0.75, 11), IRON),
             B((7.5, 22, 9), (8.5, 23.5, 10), "garden_rope"), B((2.5, 5, 9.5), (13.5, 6, 10.25), "oak")]
    feather = {f: (12, 4, 16, 8) for f in ALL}
    for x, y, rot in ((8.75, 17.5, None), (5, 13.5, ("y", 22.5, (5.25, 13.75, 5)))):                                      # two arrows
        butt += [B((x, y, -2.5), (x + 0.5, y + 0.5, 5), "pine", rot=rot),
                 B((x + 0.15, y - 0.6, -2.5), (x + 0.35, y + 1.1, -0.5), "garden_petals", uv=feather, rot=rot),
                 B((x - 0.6, y + 0.15, -2.5), (x + 1.1, y + 0.35, -0.5), "garden_petals", uv=feather, rot=rot)]
    block("castle_archery_butt", "Castle Archery Butt", [butt], shape=(0, 0, 5, 16, 24, 11))

    # ---------------------------------------------------------------- the hitching post (runs east-west)
    def iron_ring(x):
        return [B((x - 0.5, 9.6, 6.3), (x + 0.5, 10.6, 7), IRON),                                                         # a staple, the ring hanging in it
                B((x - 1.5, 9.2, 6.2), (x + 1.5, 9.8, 6.7), IRON), B((x - 1.5, 6.8, 6.2), (x + 1.5, 7.4, 6.7), IRON),
                B((x - 1.5, 7.4, 6.2), (x - 0.9, 9.2, 6.7), IRON), B((x + 0.9, 7.4, 6.2), (x + 1.5, 9.2, 6.7), IRON)]

    def hpost(x):
        return [B((x, 0, 6.5), (x + 3, 14, 9.5), "walnut"), B((x - 0.5, 0, 6), (x + 3.5, 1.5, 10), ST),                   # the post in a stone shoe
                B((x - 0.25, 9.25, 6.25), (x + 3.25, 10, 9.75), IRON), B((x - 0.25, 12.5, 6.25), (x + 3.25, 13.25, 9.75), IRON),   # straps over the rail
                B((x - 0.25, 14, 6.25), (x + 3.25, 15, 9.75), IRON), B((x + 0.5, 15, 7), (x + 2.5, 15.75, 9), IRON), B((x + 1, 15.75, 7.5), (x + 2, 16.75, 8.5), "gold")]

    def tether(x):
        return [B((x, 9.8, 6.8), (x + 1, 12.7, 9.2), "garden_rope"), B((x + 0.2, 4, 6.4), (x + 0.8, 10, 6.8), "garden_rope"),
                B((x - 0.2, 3, 6.3), (x + 1.2, 4, 6.9), "garden_rope")]

    def hitch(left, right):
        els = [B((0, 10, 7), (16, 12.5, 9), "oak"), B((0, 4.5, 7.4), (16, 5.75, 8.6), "oak")]
        if left and right:
            els += hpost(1) + hpost(12) + iron_ring(6.5) + iron_ring(10) + tether(7.75)
        elif left:
            els += hpost(1) + iron_ring(7) + iron_ring(12.5)
        elif right:
            els += hpost(12) + iron_ring(3.5) + iron_ring(9) + tether(5.75)
        else:
            els += hpost(6.5) + iron_ring(3) + iron_ring(13)
        return els
    block("castle_hitching_post", "Castle Hitching Post", [hitch(True, True), hitch(True, False), hitch(False, False), hitch(False, True)], shape=(0, 0, 6.5, 16, 15, 9.5))
