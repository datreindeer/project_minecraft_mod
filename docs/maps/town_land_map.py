"""Draws docs/maps/town-land-v2.png: proposal for a large town's land (docs/town-lands-plan.md). Run from the repo root.
Coordinates are blocks from the middle of the castle, x east and z south."""
import math

import numpy as np
from PIL import Image, ImageDraw, ImageFont

OUT = "docs/maps/town-land-v2.png"
S, HALF = 6, 430            # pixels per block while drawing (halved at the end), blocks from the middle to the edge
N = HALF * 2
rng = np.random.default_rng(11)
INK = (46, 36, 28)


def noise(cell):
    n = N // cell + 3
    g = Image.fromarray((rng.random((n, n)) * 255).astype(np.uint8)).resize((n * cell, n * cell), Image.BICUBIC)
    return np.asarray(g).astype(float)[:N, :N] / 255


def P(x, z):
    return ((x + HALF) * S, (z + HALF) * S)


def curve(pts, step=1.5):
    """A smooth line through the points, as close samples."""
    out, p = [], [pts[0], *pts, pts[-1]]
    for a, b, c, e in zip(p, p[1:], p[2:], p[3:]):
        n = max(2, int(math.dist(b, c) / step))
        for i in range(n):
            t = i / n
            out.append(tuple(0.5 * (2 * b[k] + (c[k] - a[k]) * t + (2 * a[k] - 5 * b[k] + 4 * c[k] - e[k]) * t * t
                                    + (3 * b[k] - a[k] - 3 * c[k] + e[k]) * t ** 3) for k in (0, 1)))
    return out + [pts[-1]]


# ---- the plan ----
WALL = [(R * math.sin(a), -R * math.cos(a)) for a, R in
        ((math.radians(i * 15), r) for i, r in enumerate(
            [350, 346, 352, 340, 350, 356, 352, 346, 352, 344, 350, 342, 348, 352, 344, 350, 354, 346, 350, 342, 338, 348, 352, 344]))]
GATES = {"North Gate": 0, "East Gate": 6, "South Gate": 12, "West Gate": 18}
BROOK = curve([(-430, -60), (-345, -35), (-262, 30), (-222, 95), (-175, 165), (-110, 218), (-40, 246), (30, 246), (95, 226),
               (165, 236), (225, 275), (290, 345), (350, 430)])
ROADS = {  # name: (points, width)
    "south": ([(0, 50), (0, 95), (6, 150), (-3, 230), (6, 290), (0, 348), (12, 430)], 6),
    "west": ([(0, 95), (-76, 118), (-150, 108), (-240, 122), (-350, 0), (-430, 10)], 6),
    "east": ([(0, 95), (90, 104), (180, 72), (270, 48), (352, 0), (430, -12)], 6),
    "north": ([(86, 103), (94, 30), (84, -50), (44, -100), (30, -180), (-8, -265), (0, -350), (8, -430)], 5),
    "mine": ([(44, -100), (-40, -96), (-125, -135), (-205, -185)], 4),
    "link": ([(-125, -135), (-165, -40), (-150, 108)], 4),
    "barley": ([(30, -180), (95, -205), (165, -200), (215, -180)], 4),
    "meadow": ([(180, 72), (196, 120), (232, 165), (262, 190)], 4),
    "wood": ([(5, 286), (-55, 284), (-120, 268), (-165, 250)], 4),
    "church": ([(-118, 112), (-124, 150), (-104, 180), (-72, 198)], 4),
    "guild": ([(90, 104), (102, 140), (92, 178), (66, 198)], 4),
    "fold": ([(94, 30), (160, 12), (215, 22), (270, 48)], 4),
    "ridge": ([(84, -50), (150, -68), (215, -64), (286, -78)], 4),
    "reeds": ([(-240, 122), (-264, 160), (-236, 200)], 4),
    "farms": ([(5, 286), (70, 284), (145, 280)], 4),
    "brookside": ([(-165, -40), (-215, -48), (-266, -58)], 4),
    "mills": ([(-72, 198), (-30, 188), (4, 180), (40, 190), (66, 198)], 4),
}
ROADS = {k: (curve(p), w) for k, (p, w) in ROADS.items()}

TILE, SLATE, THATCH, WOOD = (168, 84, 60), (92, 94, 112), (190, 160, 92), (128, 92, 60)
GUILD_ROOF = (108, 82, 160)
# what nobody lives in, placed by hand: x, z, width, depth, turn in degrees, roof
WORK = [(62, 138, 28, 15, 0, GUILD_ROOF), (-72, 210, 18, 11, 28, WOOD), (66, 213, 14, 12, -15, TILE), (214, -196, 18, 11, 25, WOOD),
        (262, 190, 18, 11, 45, WOOD), (-176, 258, 16, 10, 15, WOOD), (-52, 88, 22, 12, 0, TILE), (52, 80, 20, 13, 0, SLATE), (74, 58, 13, 11, 0, TILE),
        (-18, 209, 17, 12, 0, SLATE), (-166, -204, 17, 12, 30, SLATE), (-60, -262, 14, 10, 0, WOOD), (-40, -124, 18, 10, 0, SLATE),
        (-214, 158, 16, 11, 60, WOOD), (296, 18, 15, 9, 0, WOOD), (-240, -92, 15, 10, 10, WOOD), (36, -218, 15, 10, 15, WOOD),
        (166, 124, 15, 10, 0, WOOD), (150, 262, 13, 9, 0, WOOD), (20, -318, 11, 8, 0, SLATE), (21, 320, 11, 8, 0, SLATE), (318, -26, 8, 11, 0, SLATE),
        (-310, 74, 8, 11, 0, SLATE), (-24, 264, 12, 9, 0, WOOD), (170, -86, 13, 9, 0, WOOD)]
# homes stand in rows along the roads: road, x from-to, z from-to, blocks between them, roofs
ROWS = [("south", (-30, 30), (122, 224), 16, (TILE, TILE, SLATE)), ("west", (-190, -62), (90, 130), 17, (TILE, SLATE, TILE)),
        ("east", (100, 176), (60, 110), 17, (TILE, SLATE)), ("church", (-140, -84), (132, 190), 17, (TILE, THATCH)),
        ("guild", (84, 110), (122, 184), 17, (TILE, TILE, SLATE)), ("barley", (48, 205), (-230, -180), 25, (THATCH,)),
        ("meadow", (180, 258), (95, 190), 23, (THATCH,)), ("mine", (-185, -70), (-180, -100), 25, (SLATE, WOOD)),
        ("wood", (-150, -20), (245, 290), 27, (WOOD, THATCH)), ("ridge", (115, 275), (-90, -50), 33, (THATCH,)),
        ("fold", (112, 200), (0, 40), 33, (THATCH, TILE)), ("reeds", (-275, -230), (135, 205), 24, (WOOD, THATCH)),
        ("farms", (40, 140), (270, 290), 34, (THATCH,)), ("brookside", (-262, -185), (-70, -35), 31, (THATCH,)),
        ("link", (-175, -140), (-10, 90), 30, (THATCH, TILE))]
FIELDS = [(60, -262, 50, 34, 0), (116, -262, 50, 34, 0), (172, -252, 42, 30, 12), (110, -158, 46, 24, 0), (164, -156, 44, 26, 8),
          (246, 114, 28, 40, -20), (278, 126, 26, 40, -20), (160, 172, 36, 40, 0), (196, 196, 34, 28, 15), (-274, -114, 36, 34, 10),
          (-288, -32, 26, 30, 10), (272, -130, 34, 32, 0), (104, 302, 32, 22, 0), (56, 309, 34, 22, 0), (120, -20, 34, 30, 0), (182, -20, 30, 30, 0)]
ORCHARD = (222, -146, 5, 5)
PASTURE = [(258, -20, 74, 48)]
VINES = (140, -106, 46, 24)
POND = (146, 50)
CHURCHYARD = (-108, 26, 48, 36)
PLANTATION = [(-190, 222, 7, 5), (-48, 308, 7, 3)]
MINE = (-222, -200)

# ---- ground ----
h = noise(110) * 0.65 + noise(45) * 0.25 + noise(16) * 0.1
gz, gx = np.mgrid[-HALF:HALF, -HALF:HALF]
h += 0.5 * np.exp(-((gx + 250) ** 2 + (gz + 225) ** 2) / 70 ** 2)
img = np.zeros((N, N, 3)) + (134, 168, 88)
img *= (0.86 + 0.26 * h)[..., None]
img *= (1 + np.clip((h - np.pad(h, ((3, 0), (3, 0)), "edge")[:N, :N]) * 2.2, -0.16, 0.16))[..., None]
img *= (1 + (rng.random((N, N)) - 0.5) * 0.05)[..., None]
base = Image.fromarray(np.clip(img, 0, 255).astype(np.uint8)).resize((N * S, N * S), Image.BICUBIC)
d = ImageDraw.Draw(base)
taken = Image.new("L", (N, N), 0)      # one pixel a block: where no tree grows
t = ImageDraw.Draw(taken)


def stroke(pts, w, fill, dr=d, s=S):
    q = [((x + HALF) * s, (z + HALF) * s) for x, z in pts]
    dr.line(q, fill=fill, width=max(1, int(w * s)), joint="curve")
    r = w * s / 2
    for x, y in (q[0], q[-1]):
        dr.ellipse((x - r, y - r, x + r, y + r), fill=fill)


def box(x, z, w, h, deg, grow=0):
    a = math.radians(deg)
    return [(x + px * math.cos(a) - pz * math.sin(a), z + px * math.sin(a) + pz * math.cos(a))
            for px, pz in ((-w / 2 - grow, -h / 2 - grow), (w / 2 + grow, -h / 2 - grow), (w / 2 + grow, h / 2 + grow), (-w / 2 - grow, h / 2 + grow))]


def poly(pts, fill, outline=None, width=1):
    d.polygon([P(*p) for p in pts], fill=fill, outline=outline, width=width)


def claim(pts):
    t.polygon([(x + HALF, z + HALF) for x, z in pts], fill=255)


def shade(c, f):
    return tuple(int(min(255, v * f)) for v in c)


def house(x, z, w, h, deg, roof):
    poly([(px + 2, pz + 2.4) for px, pz in box(x, z, w, h, deg)], (58, 62, 40))
    b = box(x, z, w, h, deg)
    m0, m1 = [((b[i][0] + b[j][0]) / 2, (b[i][1] + b[j][1]) / 2) for i, j in ((0, 3), (1, 2))]
    poly([b[0], b[1], m1, m0], shade(roof, 1.16))
    poly([m0, m1, b[2], b[3]], shade(roof, 0.82))
    for k in range(1, int(w // 2)):
        f = k / (w / 2)
        for (p, q, r, s), c in (((b[0], b[1], m0, m1), 1.04), ((m0, m1, b[3], b[2]), 0.74)):
            d.line([P(p[0] + (q[0] - p[0]) * f, p[1] + (q[1] - p[1]) * f), P(r[0] + (s[0] - r[0]) * f, r[1] + (s[1] - r[1]) * f)], fill=shade(roof, c), width=2)
    poly(b, None, INK, 4)
    d.line([P(*m0), P(*m1)], fill=INK, width=3)
    a = math.radians(deg)
    cx, cz = x + w * 0.28 * math.cos(a), z + w * 0.28 * math.sin(a)
    poly(box(cx, cz, 1.8, 1.8, deg), (120, 112, 104), INK, 2)


def tree(x, z, r, c=(62, 104, 52)):
    c = shade(c, 0.86 + rng.random() * 0.3)
    for ox, oz, k, f in ((0.9, 1.2, 1.05, None), (0, 0, 1, 0.72), (-0.15, -0.2, 0.82, 1), (-0.35, -0.4, 0.45, 1.28)):
        q, (px, pz) = r * k * S, P(x + ox * (r * 0.5 if f is None else r * 0.5), z + oz * r * 0.5)
        d.ellipse((px - q, pz - q, px + q, pz + q), fill=(64, 78, 42) if f is None else shade(c, f))


# everything the town owns lies inside the wall
for x, z, w, hh, deg in [*FIELDS, *((*b, 0) for b in PASTURE), *(b[:5] for b in WORK),
                         *((x, z, nx * 8 + 4, nz * 8 + 4, 0) for x, z, nx, nz in [ORCHARD, *PLANTATION])]:
    assert max(math.hypot(*c) for c in box(x, z, w, hh, deg)) < 338, (x, z)

# ---- the brook, fields, pasture ----
for w, c in ((13, (112, 116, 70)), (10, (64, 124, 176)), (5, (82, 144, 194))):
    stroke(BROOK[::6] + BROOK[-1:], w, c)
stroke(BROOK, 18, 255, t, 1)
for i, (x, z, w, hh, deg) in enumerate(FIELDS):
    c = [(206, 172, 78), (150, 166, 70), (140, 102, 66), (218, 190, 96)][i % 4]
    b = box(x, z, w, hh, deg)
    poly(b, c)
    for k in range(1, int(hh // 3)):
        f = k * 3 / hh
        d.line([P(b[0][0] + (b[3][0] - b[0][0]) * f, b[0][1] + (b[3][1] - b[0][1]) * f), P(b[1][0] + (b[2][0] - b[1][0]) * f, b[1][1] + (b[2][1] - b[1][1]) * f)],
               fill=shade(c, 0.8), width=5)
    poly(b, None, (96, 72, 46), 5)
    claim(box(x, z, w, hh, deg, 5))
x, z, w, hh = PASTURE[0]
poly(box(x, z, w, hh, 0), (150, 188, 98), (96, 72, 46), 6); claim(box(x, z, w, hh, 0, 5))
for _ in range(16):
    px, pz = P(x + rng.uniform(-w / 2 + 4, w / 2 - 4), z + rng.uniform(-hh / 2 + 4, hh / 2 - 4))
    d.ellipse((px - 9, pz - 6, px + 9, pz + 6), fill=(240, 236, 224), outline=INK, width=2)

x, z, w, hh = VINES
poly(box(x, z, w, hh, 0), (158, 150, 92), (96, 72, 46), 5); claim(box(x, z, w, hh, 0, 5))
for k in range(6):
    for i in range(22):
        px, pz = P(x - w / 2 + 2 + i * 2, z - hh / 2 + 2 + k * 4)
        d.ellipse((px - 6, pz - 7, px + 6, pz + 7), fill=(84, 118, 50) if i % 3 else (104, 60, 100))

# ---- homes along the roads, each with a garden or a shed behind it where there is room ----
solid = Image.new("L", (N, N), 0)
sd = ImageDraw.Draw(solid)


def block(pts):
    sd.polygon([(x + HALF, z + HALF) for x, z in pts], fill=255)


for pts, w in ROADS.values(): stroke(pts, w + 2, 255, sd, 1)
stroke(BROOK, 16, 255, sd, 1)
stroke(WALL + WALL[:1], 40, 255, sd, 1)
for x, z, w, hh, deg in [*FIELDS, *((*b, 0) for b in (*PASTURE, VINES, CHURCHYARD)),
                         *((x, z, nx * 8 + 4, nz * 8 + 4, 0) for x, z, nx, nz in [ORCHARD, *PLANTATION]),
                         (62, 158, 32, 18, 0), (-110, 66, 52, 30, 0), (0, -4, 128, 122, 0), (POND[0], POND[1], 46, 28, 0), (114, 50, 18, 18, 0)]:
    block(box(x, z, w, hh, deg, 2))
sd.ellipse((HALF - 36, HALF + 69, HALF + 36, HALF + 119), fill=255)
sd.ellipse((MINE[0] - 34 + HALF, MINE[1] - 27 + HALF, MINE[0] + 34 + HALF, MINE[1] + 27 + HALF), fill=255)


def fits(b, grow=1.5):
    m = Image.new("L", (N, N), 0)
    ImageDraw.Draw(m).polygon([(x + HALF, z + HALF) for x, z in box(*b, grow)], fill=255)
    return not np.any(np.asarray(m) & np.asarray(solid))


for b in WORK:
    if math.hypot(b[0], b[1]) < 300 and not fits(b[:5], 0): print("in the way:", b)
    block(box(*b[:5]))
homes, gardens, sheds = [], [], []
for road, xs, zs, every, roofs in ROWS:
    pts, w = ROADS[road]
    run = [i for i, p in enumerate(pts) if xs[0] <= p[0] <= xs[1] and zs[0] <= p[1] <= zs[1]]
    for side in (-1, 1):
        for i in run[int(every / 3) if side > 0 else 2::max(1, round(every / 1.5))]:
            (x0, z0), (x1, z1) = pts[max(0, i - 3)], pts[min(len(pts) - 1, i + 3)]
            a = math.atan2(z1 - z0, x1 - x0)
            nx, nz = -math.sin(a) * side, math.cos(a) * side
            ww, dd = rng.uniform(11, 14), rng.uniform(8.5, 10.5)
            off = w / 2 + 3 + dd / 2 + rng.uniform(0, 2)
            b = (pts[i][0] + nx * off, pts[i][1] + nz * off, ww, dd, math.degrees(a) + rng.uniform(-4, 4))
            if not fits(b): continue
            block(box(*b)); homes.append((*b, roofs[len(homes) % len(roofs)]))
            back = off + dd / 2 + 6.5
            g = (pts[i][0] + nx * back, pts[i][1] + nz * back, ww, 9, b[4])
            if fits(g, 0.5):
                block(box(*g)); gardens.append(g)
                if len(gardens) % 3 == 0: sheds.append(g)
for g in gardens:
    b = box(*g)
    if g not in sheds:
        poly(b, (128, 104, 66))
        for k in (0.2, 0.5, 0.8):
            for j in range(1, 8):
                e = [b[0][c] + (b[1][c] - b[0][c]) * j / 8 + (b[3][c] - b[0][c]) * k for c in (0, 1)]
                x, y = P(*e)
                d.ellipse((x - 6, y - 6, x + 6, y + 6), fill=[(88, 140, 60), (196, 92, 60), (120, 160, 70)][(j + int(k * 10)) % 3])
    else: poly(b, (164, 148, 104))
    poly(b, None, (96, 72, 46), 4)
    claim(box(*g, 2))

# ---- roads; every home gets a path to the nearest one ----
samples = [p for pts, _ in ROADS.values() for p in pts]
paths = []
for x, z, *_ in [*homes, *WORK, (-108, 66), (-88, -204), (206, -96), (114, 50)]:
    paths.append([(x, z), min(samples, key=lambda p: math.dist(p, (x, z)))])
for p in paths:
    stroke(p, 3.6, (128, 102, 66)); stroke(p, 2.4, (186, 154, 106)); stroke(p, 9, 255, t, 1)
for pts, w in ROADS.values():
    stroke(pts, w + 1.8, (128, 102, 66)); stroke(pts, w + 10, 255, t, 1)
for pts, w in ROADS.values():
    stroke(pts, w, (204, 174, 124))
wet = Image.new("L", (N, N), 0)
stroke(BROOK, 13, 255, ImageDraw.Draw(wet), 1)
wet = np.asarray(wet) > 0
for pts, w in ROADS.values():          # a stone bridge wherever a road crosses the brook
    over = [p for p in pts if abs(p[0]) < HALF - 1 and abs(p[1]) < HALF - 1 and wet[int(p[1] + HALF), int(p[0] + HALF)]]
    if over:
        stroke(over, w + 4, INK); stroke(over, w + 2.6, (160, 156, 148)); stroke(over, w - 1, (196, 190, 178))
# ---- trees ----
px, pz = P(0, 92)
t.ellipse((HALF - 40, HALF + 64, HALF + 40, HALF + 124), fill=255)
claim([(-84, -80), (84, -80), (84, 66), (-84, 66)])
claim(box(62, 152, 40, 50, 0)); claim(box(-108, 46, 60, 78, 0)); claim(box(*POND, 48, 30, 0))
for x, z in ((-88, -204), (206, -96), (-108, -52), (114, 50)): claim(box(x, z, 34, 32, 0))
ring = [(x * f, z * f) for x, z in WALL for f in (1,)]
t.line([(x + HALF, z + HALF) for x, z in ring + ring[:1]], fill=255, width=34)
for x, z, *_ in [*homes, *WORK]:
    t.ellipse((x - 11 + HALF, z - 11 + HALF, x + 11 + HALF, z + 11 + HALF), fill=255)
t.ellipse((MINE[0] - 34 + HALF, MINE[1] - 30 + HALF, MINE[0] + 34 + HALF, MINE[1] + 30 + HALF), fill=255)
for ox, oz, nx, nz in [ORCHARD, *PLANTATION]:
    claim(box(ox, oz, nx * 8 + 6, nz * 8 + 6, 0))
free = np.asarray(taken) == 0
wood = noise(90) * 0.7 + noise(30) * 0.3
wood += 0.16 * (np.hypot(gx, gz) / 350) - 0.1
for p, r in (((-60, -250), 75), ((-310, 190), 80), ((210, 50), 0), ((150, 330), 60), ((-250, 60), 45)):
    if r: wood += 0.22 * np.exp(-((gx - p[0]) ** 2 + (gz - p[1]) ** 2) / r ** 2)
spots = []
for z in range(-HALF, HALF, 6):
    for x in range(-HALF, HALF, 6):
        tx, tz = x + rng.uniform(0, 6), z + rng.uniform(0, 6)
        ix, iz = min(N - 1, int(tx + HALF)), min(N - 1, int(tz + HALF))
        if free[iz, ix] and (wood[iz, ix] > 0.56 or rng.random() < 0.05):
            spots.append((tx, tz, rng.uniform(3.2, 5.4), (62, 104, 52)))
for (ox, oz, nx, nz), c, r in ((ORCHARD, (104, 138, 62), 2.6), (PLANTATION[0], (48, 92, 56), 3), (PLANTATION[1], (48, 92, 56), 3)):
    poly(box(ox, oz, nx * 8 + 4, nz * 8 + 4, 0), (146, 152, 88) if c[0] > 60 else (116, 112, 70), (96, 72, 46), 4)
    spots += [(ox + (i - (nx - 1) / 2) * 8, oz + (j - (nz - 1) / 2) * 8, r, c) for i in range(nx) for j in range(nz)]
for s in sorted(spots, key=lambda s: s[1]):
    tree(*s)

# ---- the mine: a stepped pit against the hill, with the adit at its foot ----
for k, c in ((1, (128, 118, 100)), (0.78, (150, 140, 122)), (0.56, (120, 112, 100)), (0.34, (92, 86, 80))):
    poly([(MINE[0] + math.cos(a) * 30 * k * (1 + 0.1 * math.sin(a * 3)), MINE[1] + math.sin(a) * 23 * k) for a in np.linspace(0, 6.28, 40)], c, INK, 3)
poly(box(*MINE, 8, 6, 0), (26, 22, 22), (110, 78, 46), 6)
for _ in range(16):
    a, r = rng.random() * 6.28, rng.uniform(20, 32)
    x, y = P(MINE[0] + math.cos(a) * r, MINE[1] + math.sin(a) * r * 0.8)
    d.ellipse((x - 8, y - 6, x + 8, y + 6), fill=(142, 138, 132), outline=INK, width=2)


# ---- the square, church, guild and castle ----
def tower(x, z, r, roof=(146, 142, 138)):
    (a, b), q = P(x, z), r * S
    d.ellipse((a - q + 9, b - q + 12, a + q + 9, b + q + 12), fill=(58, 62, 40))
    d.ellipse((a - q, b - q, a + q, b + q), fill=shade(roof, 0.8), outline=INK, width=5)
    q *= 0.62
    d.ellipse((a - q, b - q, a + q, b + q), fill=shade(roof, 1.12), outline=INK, width=3)


def rampart(pts, w):
    stroke([(x + 2, z + 3) for x, z in pts], w, (62, 70, 42))
    stroke(pts, w, INK); stroke(pts, w - 1.4, (168, 164, 156)); stroke(pts, w - 3.6, (194, 190, 180))


a, b = P(0, 94)
d.ellipse((a - 34 * S, b - 23 * S, a + 34 * S, b + 23 * S), fill=(214, 196, 156), outline=(128, 102, 66), width=8)
d.ellipse((a - 4 * S, b - 4 * S, a + 4 * S, b + 4 * S), fill=(170, 166, 160), outline=INK, width=4)
d.ellipse((a - 2.5 * S, b - 2.5 * S, a + 2.5 * S, b + 2.5 * S), fill=(82, 144, 194))
for i in range(10):
    q = i / 10 * 6.283 + 0.3
    poly(box(22 * math.cos(q), 94 + 14 * math.sin(q), 4.4, 3.2, 0), [(176, 56, 48), (236, 226, 200), (58, 98, 150), (214, 170, 60)][i % 4], INK, 3)
x, z, w, hh = CHURCHYARD
poly(box(x, z, w, hh, 0), (124, 158, 86), (110, 106, 100), 7)
for i in range(44):
    if i % 11 != 5: poly(box(x - 20 + i % 11 * 4, z - 12 + i // 11 * 8, 1.7, 2.8, 0), (186, 184, 178), INK, 2)
stroke([(x, z + hh / 2), (x, z - hh / 2 + 3)], 2.4, (186, 154, 106))
for q in (-21, 21): tree(x + q, z - 15, 3.4, (48, 84, 56))
x, y = P(*POND)                                                            # the fishpond and its jetty
d.ellipse((x - 22 * S, y - 12 * S, x + 22 * S, y + 12 * S), fill=(112, 116, 70))
d.ellipse((x - 20 * S, y - 10.5 * S, x + 20 * S, y + 10.5 * S), fill=(64, 124, 176))
d.ellipse((x - 14 * S, y - 7 * S, x + 14 * S, y + 7 * S), fill=(82, 144, 194))
poly(box(POND[0] - 15, POND[1] + 5, 2.4, 12, 0), (150, 112, 70), INK, 3)
for x, z in ((-96, -210), (-80, -200), (-92, -192)):                       # charcoal kilns
    tower(x, z, 4.6, (84, 70, 60))
for k in range(9):                                                         # the old stone circle
    q = k / 9 * 6.283
    poly(box(-108 + 12 * math.cos(q), -52 + 10 * math.sin(q), 3, 2, math.degrees(q) + 90), (150, 150, 148), INK, 3)
for k in range(8):                                                         # beehives
    poly(box(164 + k % 4 * 4, 257 + k // 4 * 6, 2.4, 2.4, 0), (222, 176, 80), INK, 3)
for k in range(5):                                                         # the timber yard by the sawmill
    poly(box(-98 + k * 3, 204 + k % 2, 2.2, 8, 20), (170, 124, 76), INK, 3)
for x, z in ((-128, 124), (112, 122), (140, -214), (224, 150), (-124, -128), (-84, 270)):   # wells
    a, b = P(x, z)
    d.ellipse((a - 15, b - 15, a + 15, b + 15), fill=(160, 156, 150), outline=INK, width=4)
    d.ellipse((a - 7, b - 7, a + 7, b + 7), fill=(64, 124, 176))
poly(box(62, 157, 32, 20, 0), (198, 176, 132), (96, 72, 46), 5)            # the guild's training yard
for i in range(3):
    x, y = P(52 + i * 10, 158)
    for r, c in ((14, (240, 234, 220)), (10, (176, 56, 48)), (5, (240, 234, 220))):
        d.ellipse((x - r, y - r, x + r, y + r), fill=c, outline=INK, width=2)
for b in [*homes, *WORK]: house(*b)
for g in sheds: house(g[0], g[1], 6.5, 5, g[4], WOOD)
house(-106, 66, 42, 14, 0, SLATE); house(-97, 66, 28, 12, 90, SLATE)       # the church: nave, transept, choir, tower
tower(-85, 66, 6.5, SLATE); poly(box(-130, 66, 12, 12, 0), shade(SLATE, 0.9), INK, 5); tower(-130, 66, 4, SLATE)
tower(206, -96, 6.5, (176, 120, 80))                                       # the windmill
poly(box(114, 50, 18, 18, 0), (150, 166, 110), (110, 106, 100), 4); tower(114, 50, 6.5, GUILD_ROOF)     # the town mage's tower in its herb garden
for q in (35, 125): poly(box(206, -96, 25, 2.4, q), (236, 228, 206), INK, 3)
for x, z in ((-64, 219), (72, 221)):                                       # the mills' wheels
    poly(box(x, z, 9, 3, 28 if x < 0 else -15), (96, 66, 40), INK, 4)

court = [(-56, -52), (0, -60), (56, -52), (60, 0), (54, 46), (6, 50), (-6, 50), (-54, 46), (-60, 0)]
poly(court, (198, 186, 160))
rampart(court + court[:1], 7)
house(0, -22, 58, 24, 0, SLATE); house(-21, -4, 16, 26, 0, SLATE); house(21, -4, 16, 26, 0, SLATE)
house(-42, 20, 12, 30, 0, TILE); house(43, 18, 12, 24, 0, WOOD); house(38, 37, 18, 9, 0, WOOD)
for x, z in ((-29, -34), (29, -34), (-29, -10), (29, -10)): tower(x, z, 6, SLATE)
for x, z in court: tower(x, z, 5)
poly(box(0, 50, 8, 5, 0), (92, 66, 42), INK, 4)

# ---- the outer wall with towers, gates and water gates; the guards' round inside it ----
beat = [(x * 0.962, z * 0.962) for x, z in WALL]
loop = curve(beat + beat[:1])
for i in range(0, len(loop) - 5, 10):
    d.line([P(*loop[i]), P(*loop[i + 5])], fill=(190, 48, 40), width=7)
rampart(WALL + WALL[:1], 8)
for i, p in enumerate(WALL):
    if i not in GATES.values(): tower(*p, 6.5)
for name, i in GATES.items():
    x, z = WALL[i]
    side = (1, 0) if i in (0, 12) else (0, 1)
    poly(box(x, z, *((14, 9) if i in (0, 12) else (9, 14)), 0), (92, 66, 42), INK, 5)
    for s in (-11, 11): tower(x + side[0] * s, z + side[1] * s, 7, (150, 60, 52))
edge = Image.new("L", (N, N), 0)
stroke(WALL + WALL[:1], 5, 255, ImageDraw.Draw(edge), 1)
edge, hits = np.asarray(edge) > 0, []
for p in BROOK:
    if abs(p[0]) < HALF and abs(p[1]) < HALF and edge[int(p[1] + HALF) - 0, int(p[0] + HALF)]: hits.append(p)
for side in ([p for p in hits if p[0] < 0], [p for p in hits if p[0] > 0]):
    x, z = side[len(side) // 2]
    q = math.degrees(math.atan2(z, x)) + 90
    poly(box(x, z, 17, 9, q), (130, 128, 124), INK, 4)
    for k in range(-3, 4):
        a = math.radians(q)
        d.line([P(x + k * 2 * math.cos(a) - 4 * math.sin(a) * -1, z + k * 2 * math.sin(a) - 4 * math.cos(a)),
                P(x + k * 2 * math.cos(a) - 4 * math.sin(a), z + k * 2 * math.sin(a) + 4 * math.cos(a))], fill=(40, 40, 44), width=4)


# ---- words ----
def font(n, bold=True):
    return ImageFont.truetype("georgiab.ttf" if bold else "georgiai.ttf", n)


def text(x, z, s, n=60, bold=True):
    d.text(P(x, z), s, font=font(n, bold), fill=(255, 250, 235), stroke_width=6, stroke_fill=INK, anchor="mm", align="center")


text(122, -240, "Barleythorpe", 62); text(214, 100, "Meadowford", 62); text(-112, -178, "Stonehollow", 62); text(-92, 244, "Oakrise", 62)
text(236, -50, "Eastfold", 62); text(-246, 180, "Reedham", 62)
text(-250, 8, "The Green Brook", 44, False)
text(0, -376, "North Gate", 56); text(0, 372, "South Gate", 56); text(394, 22, "East Gate", 56); text(-394, 34, "West Gate", 56)
MARKS = [(1, 0, -28), (2, -42, 20), (3, 43, 28), (4, 0, 78), (5, -108, 66), (6, 52, 80), (7, 62, 136), (8, 4, 166), (9, -86, 222), (10, 80, 208),
         (11, -222, -226), (12, -166, -204), (13, -88, -184), (14, -190, 196), (15, 222, -172), (16, 224, 0), (17, 140, -122), (18, 206, -80),
         (19, 146, 50), (20, -214, 158), (21, 180, 260), (22, -60, -262), (23, -40, -124), (24, -108, -52), (25, -52, 88), (26, 74, 58), (27, -18, 209),
         (28, 20, -318), (28, 21, 320), (28, 318, -26), (28, -310, 74), (29, 0, 250), (30, 114, 36)]


def mark(dr, x, y, n, r=34):
    dr.ellipse((x - r, y - r, x + r, y + r), fill=(250, 236, 196), outline=INK, width=5)
    dr.text((x, y), str(n), font=font(int(r * 1.1)), fill=INK, anchor="mm")


for n, x, z in MARKS:
    mark(d, *P(x, z), n)
x, y = P(-400, 405)
for i in range(4):
    d.rectangle((x + i * 50 * S, y, x + (i + 1) * 50 * S, y + 22), fill=INK if i % 2 == 0 else (255, 250, 235), outline=INK, width=3)
text(-300, 396, "200 block", 50)
text(-400, -376, "N", 80)
d.polygon([P(-400, -412), P(-393, -388), P(-400, -393), P(-407, -388)], fill=(255, 250, 235), outline=INK)

panel = 1640
sheet = Image.new("RGB", (N * S + panel, N * S), (236, 224, 196))
sheet.paste(base, (0, 0))
p = ImageDraw.Draw(sheet)
L, y = N * S + 70, 60
p.text((L, y), "GREENBROOK", font=font(150), fill=INK); y += 190
p.text((L, y), "Förslag: en stor stads mark, ca 700 block tvärs över", font=font(54, False), fill=INK); y += 90
p.line((L, y, L + panel - 140, y), fill=INK, width=5); y += 60
LEGEND = ["Slottet, där lorden eller ladyn bor", "Vakternas barack", "Stall och förråd", "Torget med marknad", "Kyrkan och kyrkogården",
          "Värdshuset", "Gillet (här magi) med övningsgård", "Hantverksgatan: smed, bagare, vävare", "Sågverket och brädgården",
          "Vattenkvarnen", "Gruvan och stenbrottet", "Smältverket", "Kolmilorna", "Trädodlingen, planteras om", "Fruktträdgården och ladan",
          "Betesmarken", "Vingården", "Väderkvarnen", "Fiskdammen", "Garveriet", "Biodlingen", "Jägarstugan", "Kapellet", "Den gamla stencirkeln",
          "Saluhallen", "Bryggeriet", "Badhuset", "Vaktstuga vid varje port", "Stenbro", "Stadsmagikerns torn"]
for i, s in enumerate(LEGEND, 1):
    mark(p, L + 34, y + 34, i)
    p.text((L + 96, y + 34), s, font=font(54, False), fill=INK, anchor="lm"); y += 82
for k in range(3):
    p.line((L + k * 26, y + 34, L + k * 26 + 14, y + 34), fill=(190, 48, 40), width=9)
p.text((L + 96, y + 34), "Vakternas runda innanför muren", font=font(54, False), fill=INK, anchor="lm"); y += 150
FOLK = [("Lorden, familjen och tjänstefolk", 12), ("Vakter", 24), ("Gillet", 10), ("Hantverkare och handlare", 30), ("Bönder och herdar", 34),
        ("Gruvarbetare och smältare", 10), ("Skogshuggare och sågare", 8), ("Präst, lykttändare, bud med flera", 12), ("Barn", 10)]
p.text((L, y), "Vilka bor här (förslag)", font=font(84), fill=INK); y += 130
for s, n in [*FOLK, ("Tillsammans", sum(n for _, n in FOLK)), ("Bostadshus utanför slottet", len(homes)), ("Andra byggnader, utom bodar", len(WORK) + 2)]:
    p.text((L, y), s, font=font(54, s in ("Tillsammans",)), fill=INK); p.text((L + panel - 160, y), str(n), font=font(54), fill=INK, anchor="ra"); y += 80
y += 60
p.text((L, y), "Byarna innanför muren", font=font(84), fill=INK); y += 130
for a, b in (("Barleythorpe", "åkrar, lada, frukt"), ("Meadowford", "åkrar och bete"), ("Stonehollow", "gruvfolk"), ("Oakrise", "skogsfolk"),
             ("Eastfold", "får, vin, väderkvarn"), ("Reedham", "garvare, fiskare")):
    p.text((L, y), a, font=font(54), fill=INK); p.text((L + 470, y), b, font=font(54, False), fill=INK); y += 80
sheet.resize((sheet.width // 2, sheet.height // 2), Image.LANCZOS).save(OUT, optimize=True)
print("homes", len(homes), "gardens", len(gardens), "folk", sum(n for _, n in FOLK), sheet.size)
