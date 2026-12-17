"""Detailed map of the Capital, drawn from the plan the game builds from. Run from the repo root."""
import json
import numpy as np
from PIL import Image, ImageDraw, ImageFont

DATA = "src/main/resources/data/mechanical/capital/"
plan = json.load(open(DATA + "plan.json", encoding="utf-8"))
px = np.asarray(Image.open(DATA + "plan.png").convert("RGB")).astype(int)
level, kind, district = px[:, :, 0], px[:, :, 1], px[:, :, 2]
K = {n: i for i, n in enumerate(plan["kinds"])}
D = plan["districts"]

S = 4                       # map pixels per block
M = 170                     # blocks of countryside round the plan
H0, W0 = kind.shape
H, W = H0 + 2 * M, W0 + 2 * M
rng = np.random.default_rng(5)

def noise(cell, h=H, w=W):
    small = rng.random((h // cell + 3, w // cell + 3)).astype(np.float32)
    im = Image.fromarray(small).resize(((w // cell + 3) * cell, (h // cell + 3) * cell), Image.BICUBIC)
    return np.asarray(im)[:h, :w] - 0.5

def pad(a, fill):
    out = np.full((H, W), fill, a.dtype)
    out[M:M + H0, M:M + W0] = a
    return out

kind_p, level_p, dist_p = pad(kind, K["outside"]), pad(level, 255), pad(district, 0)
inside = level_p != 255

# ground: meadow and woods outside, district paving inside
img = np.zeros((H, W, 3)) + (128, 164, 86)
img[noise(90) + noise(25) * 0.5 > 0.12] = (108, 148, 74)
ground = {"common": (196, 178, 142), "castle": (190, 186, 178), "noble": (214, 204, 176), "scholar": (188, 184, 160),
          "craft": (188, 164, 128), "east": (184, 168, 130), "harbour": (170, 154, 124), "slum": (150, 130, 102),
          "magic": (188, 172, 200), "outside": (160, 150, 112)}
for i, n in enumerate(D):
    img[inside & (dist_p == i)] = ground[n]
for n, c in [("street", (168, 154, 128)), ("main_street", (222, 204, 164)), ("square", (226, 214, 184)),
             ("green", (112, 156, 76)), ("quay", (146, 136, 118)), ("water", (66, 126, 172)),
             ("pier", (138, 100, 64)), ("bridge", (176, 166, 148))]:
    img[inside & (kind_p == K[n])] = c

# the water outside the wall: carry the river on from the water gates
wet = Image.new("L", (W * S, H * S), 0)

lvl = np.where(inside, level_p, 0).astype(float)
step = np.clip((lvl - np.roll(np.roll(lvl, 2, 0), 2, 1)) * 0.05, -0.3, 0.3)
img *= (1 + step + lvl * 0.0022)[:, :, None]                      # terraces: higher is lighter, edges cast shade
img += (noise(3) * 14 + noise(14) * 10)[:, :, None]
base = Image.fromarray(np.clip(img, 0, 255).astype(np.uint8)).resize((W * S, H * S), Image.NEAREST)
d = ImageDraw.Draw(base)

def P(x, z):  # blocks from the city's middle -> map pixels
    return ((x - plan["x0"] + M) * S, (z - plan["z0"] + M) * S)

def font(n, b=True):
    return ImageFont.truetype("C:/Windows/Fonts/" + ("georgiab.ttf" if b else "georgiai.ttf"), n)

def text(x, z, s, n=40, b=True, fill=(255, 250, 235)):
    d.text(P(x, z), s, font=font(n, b), fill=fill, anchor="mm", stroke_width=4, stroke_fill=(35, 28, 20), align="center")

def line(pts, fill, width):
    q = [P(*p) for p in pts]
    d.line(q, fill=fill, width=width, joint="curve")
    for x, y in (q[0], q[-1]):
        d.ellipse([x - width / 2, y - width / 2, x + width / 2, y + width / 2], fill=fill)

# river and roads outside the wall
wall = [tuple(p) for p in plan["wall"]]
edge = M + 40
for (a, b), out in zip(plan["water_gates"], [(-1, 1), (1, 1)]):
    xs = [t for t in np.linspace(0, 1, 400)]
    hit = [t for t in xs if 0 <= int(wall[a][1] + (wall[b][1] - wall[a][1]) * t - plan["z0"]) < H0
           and kind[int(wall[a][1] + (wall[b][1] - wall[a][1]) * t - plan["z0"]) + (6 if wall[a][1] < 0 else -6),
                    int(wall[a][0] + (wall[b][0] - wall[a][0]) * t - plan["x0"])] == K["water"]]
    t = (min(hit) + max(hit)) / 2
    gx, gz = wall[a][0] + (wall[b][0] - wall[a][0]) * t, wall[a][1] + (wall[b][1] - wall[a][1]) * t
    half = (max(hit) - min(hit)) * np.hypot(wall[b][0] - wall[a][0], wall[b][1] - wall[a][1]) / 2
    sign = -1 if gz < 0 else 1
    far = plan["z0"] - M if sign < 0 else plan["z0"] + H0 + M
    course = [(gx + np.sin((k / 40) * 7) * 45 * (k / 40), gz - sign * 8 + (far - gz + sign * 8) * k / 40) for k in range(41)]
    for i in range(40):     # widens into the great river away from the city
        line(course[i:i + 2], (108, 104, 76), int((half * 2 + 14 + i * 2.6) * S))
    for i in range(40):
        line(course[i:i + 2], (66, 126, 172), int((half * 2 + i * 2.6) * S))

roads = {"A": ([(10, 562), (25, 640), (-10, 700), (20, 800)], "Kungsvägen, söderut\nmot The Sunsands"),
         "B": ([(-580, 110), (-650, 130), (-700, 100), (-780, 120)], "mot Westhaven"),
         "C": ([(590, 110), (650, 90), (710, 125), (780, 110)], "mot\nöster"),
         "D": ([(40, -572), (20, -640), (60, -710), (40, -800)], "mot Frostmarch")}
for pts, _ in roads.values():
    line(pts, (126, 108, 78), 16 * S)
    line(pts, (200, 176, 130), 11 * S)

# countryside: fields, then trees where nothing else is
taken = np.asarray(base.resize((W, H), Image.BILINEAR)).astype(int)
ins_img = Image.new("L", (W, H), 0)
ImageDraw.Draw(ins_img).polygon([(x - plan["x0"] + M, z - plan["z0"] + M) for x, z in wall], fill=255, outline=255)
ins_wall = np.asarray(ins_img) > 0

def green_at(x, z, r):
    i, j = int(z - plan["z0"] + M), int(x - plan["x0"] + M)
    if not (r <= i < H - r and r <= j < W - r) or ins_wall[i - r:i + r + 1, j - r:j + r + 1].any():
        return False
    patch = taken[i - r:i + r + 1, j - r:j + r + 1]
    return (patch[:, :, 1] > patch[:, :, 0] + 12).all() and (patch[:, :, 1] > patch[:, :, 2] + 30).all()

placed = []
for _ in range(2500):
    x, z = rng.uniform(plan["x0"] - M, plan["x0"] + W0 + M), rng.uniform(plan["z0"] - M, plan["z0"] + H0 + M)
    w, h = rng.uniform(34, 60), rng.uniform(24, 40)
    near = min(np.hypot(x - g["x"], z - g["z"]) for g in plan["gates"])
    if len(placed) < 34 and near < 260 and green_at(x, z, 32) and all(np.hypot(x - a, z - b) > 66 for a, b in placed):
        placed.append((x, z))
        col = [(196, 170, 84), (166, 150, 76), (140, 112, 76), (150, 164, 80)][rng.integers(4)]
        d.rectangle([*P(x - w / 2, z - h / 2), *P(x + w / 2, z + h / 2)], fill=col, outline=(92, 76, 48), width=4)
        for k in np.arange(-h / 2 + 4, h / 2 - 2, 5):
            d.line([P(x - w / 2 + 2, z + k), P(x + w / 2 - 2, z + k)], fill=tuple(c - 30 for c in col), width=5)

def tree(x, z, r):
    a, b = P(x, z)
    r *= S
    d.ellipse([a - r + 9, b - r + 11, a + r + 9, b + r + 11], fill=(62, 84, 52))
    g = int(rng.integers(-12, 14))
    d.ellipse([a - r, b - r, a + r, b + r], fill=(74 + g, 116 + g, 56 + g // 2), outline=(48, 76, 40))
    d.ellipse([a - r * 0.6, b - r * 0.65, a + r * 0.15, b + r * 0.05], fill=(108 + g, 146 + g, 72 + g // 2))

woods = noise(120)
for z in range(plan["z0"] - M, plan["z0"] + H0 + M, 13):
    for x in range(plan["x0"] - M, plan["x0"] + W0 + M, 13):
        jx, jz = x + rng.uniform(-5, 5), z + rng.uniform(-5, 5)
        i, j = int(jz - plan["z0"] + M), int(jx - plan["x0"] + M)
        dense = 0 <= i < H and 0 <= j < W and woods[i, j] > 0.05
        if (dense or rng.random() < 0.05) and green_at(jx, jz, 9) and all(abs(jx - a) > 40 or abs(jz - b) > 30 for a, b in placed):
            tree(jx, jz, rng.uniform(4.5, 7.5))

# trees in the city's parks
for z in range(0, H0, 9):
    for x in range(0, W0, 9):
        jx, jz = int(x + rng.integers(-3, 4)), int(z + rng.integers(-3, 4))
        if 6 <= jz < H0 - 6 and 6 <= jx < W0 - 6 and (kind[jz - 5:jz + 6, jx - 5:jx + 6] == K["green"]).all() and rng.random() < 0.6:
            tree(jx + plan["x0"], jz + plan["z0"], rng.uniform(3, 4.5))

# houses: every plot of the plan becomes its own roof with shadow, ridge, windows and chimney
roofs = {"common": [(168, 84, 60), (150, 70, 52), (184, 106, 68), (132, 74, 58)],
         "castle": [(82, 80, 92), (96, 94, 108), (70, 68, 80)], "noble": [(92, 118, 158), (224, 218, 204), (108, 134, 172)],
         "scholar": [(96, 102, 124), (122, 124, 136), (86, 96, 112)], "craft": [(172, 116, 62), (146, 92, 56), (160, 76, 54)],
         "east": [(96, 140, 118), (190, 150, 82), (150, 86, 62)], "harbour": [(124, 90, 60), (100, 86, 78), (140, 106, 70)],
         "slum": [(112, 92, 68), (94, 80, 62), (128, 108, 80)], "magic": [(108, 82, 160), (134, 108, 186)],
         "outside": [(140, 100, 66)]}
def paint_roof(mask, bx, bz, name):
    h, w = mask.shape
    col = roofs[name][rng.integers(len(roofs[name]))]
    big = Image.fromarray(mask).resize((w * S, h * S), Image.NEAREST)
    at = (int((bx + M) * S), int((bz + M) * S))
    tall = 10 if name != "slum" else 6
    base.paste((48, 38, 32), (at[0] + tall, at[1] + tall + 3), big)           # shadow
    roof = np.zeros((h * S, w * S, 3)) + col
    yy, xx = np.mgrid[0:h * S, 0:w * S]
    along_x = w >= h
    across = (yy / (h * S)) if along_x else (xx / (w * S))
    roof *= np.where(across < 0.5, 1.14, 0.82)[:, :, None]                    # two slopes
    roof *= (1 - 0.1 * (((yy if along_x else xx) % 9) < 2))[:, :, None]       # tile courses
    base.paste(Image.fromarray(np.clip(roof, 0, 255).astype(np.uint8)), at, big)
    m = np.asarray(big) > 0
    rim = m & ~(np.roll(m, 3, 0) & np.roll(m, -3, 0) & np.roll(m, 3, 1) & np.roll(m, -3, 1))
    base.paste((44, 32, 26), at, Image.fromarray((rim * 255).astype(np.uint8)))
    full = mask.mean() / 255 > 0.7
    if full and min(w, h) >= 5:
        cx, cy = at[0] + w * S / 2, at[1] + h * S / 2
        ridge = [(at[0] + 8, cy), (at[0] + w * S - 8, cy)] if along_x else [(cx, at[1] + 8), (cx, at[1] + h * S - 8)]
        d.line(ridge, fill=tuple(int(c * 0.55) for c in col), width=4)
        ux, uy = rng.uniform(0.2, 0.75), rng.uniform(0.2, 0.3)
        chx, chy = at[0] + w * S * ux, at[1] + h * S * uy
        d.rectangle([chx, chy, chx + 9, chy + 9], fill=(92, 84, 80), outline=(36, 28, 24), width=2)
        if max(w, h) >= 18:     # dormers on the larger houses
            for k in np.linspace(0.2, 0.8, max(2, max(w, h) // 10)):
                a, b = (at[0] + w * S * k, at[1] + h * S * 0.72) if along_x else (at[0] + w * S * 0.72, at[1] + h * S * k)
                d.rectangle([a - 6, b - 6, a + 6, b + 6], fill=(236, 214, 150), outline=(52, 36, 28), width=3)

seen = np.zeros(kind.shape, bool)
building = kind == K["building"]
for sz, sx in zip(*np.nonzero(building)):
    if seen[sz, sx]:
        continue
    seen[sz, sx] = True
    stack, cells = [(sz, sx)], []
    while stack:
        z, x = stack.pop()
        cells.append((z, x))
        for a, b in ((z + 1, x), (z - 1, x), (z, x + 1), (z, x - 1)):
            if 0 <= a < H0 and 0 <= b < W0 and building[a, b] and not seen[a, b]:
                seen[a, b] = True
                stack.append((a, b))
    if len(cells) < 6:
        continue
    zs, xs = np.array(cells).T
    mask = np.zeros((zs.max() - zs.min() + 1, xs.max() - xs.min() + 1), np.uint8)
    mask[zs - zs.min(), xs - xs.min()] = 255
    paint_roof(mask, xs.min(), zs.min(), D[np.bincount(district[zs, xs]).argmax()])

poly = Image.new("L", (W0, H0), 0)
ImageDraw.Draw(poly).polygon([((x - plan["x0"]) * 0.975 - plan["x0"] * 0.025, (z - plan["z0"]) * 0.975 - plan["z0"] * 0.025) for x, z in plan["wall"]], fill=255)
free = np.isin(kind, [K["ground"]]) & (level != 255) & (np.asarray(poly) > 0) & ~np.isin(district, [D.index("castle"), D.index("magic"), 0])
yy, xx = np.mgrid[0:H0, 0:W0]
for l in plan["landmarks"]:     # the landmarks' own yards stay open
    r = {1: 0, 12: 52, 13: 45, 15: 62, 16: 55, 17: 48, 18: 50, 21: 48, 22: 42, 23: 36, 6: 46, 8: 20, 9: 24, 20: 22, 14: 75}.get(l["n"], 0)
    if r:
        free &= np.hypot(xx - (l["x"] - plan["x0"]), yy - (l["z"] - plan["z0"])) > r
grown = building.copy()         # a lane round every plot
for dz in range(-3, 4):
    for dx in range(-3, 4):
        grown |= np.roll(np.roll(building, dz, 0), dx, 1)
free &= ~grown
street = np.isin(kind, [K[n] for n in ("street", "main_street", "square", "quay")])
taken_house = np.zeros(kind.shape, bool)

def place(x, z, w, h, gap):
    if x < gap or z < gap or x + w + gap >= W0 or z + h + gap >= H0 or not free[z:z + h, x:x + w].all():
        return False
    if taken_house[z - gap:z + h + gap, x - gap:x + w + gap].any():
        return False
    name = D[district[z + h // 2, x + w // 2]]
    taken_house[z:z + h, x:x + w] = True
    paint_roof(np.full((h, w), 255, np.uint8), x, z, name)
    return True

def size(name, along):
    lo, hi = {"noble": (15, 24), "slum": (5, 8), "harbour": (8, 15)}.get(name, (7, 13))
    return int(rng.integers(lo, hi + 1))

# rows along the streets
for dz, dx in ((1, 0), (-1, 0), (0, 1), (0, -1)):
    front = free & np.roll(np.roll(street, dz * 2, 0), dx * 2, 1)
    for z, x in zip(*np.nonzero(front)):
        name = D[district[z, x]]
        w, h = size(name, True), size(name, False)
        place(int(x if dx != -1 else x - w + 1), int(z if dz != -1 else z - h + 1), w, h, 1 if name != "noble" else 5)
# the insides
for z in range(0, H0, 3):
    for x in range(0, W0, 3):
        if free[z, x]:
            name = D[district[z, x]]
            place(x, z, size(name, True), size(name, False), {"noble": 7, "slum": 1}.get(name, 3))
# yard trees in what is left
for z in range(8, H0 - 8, 11):
    for x in range(8, W0 - 8, 11):
        if free[z - 3:z + 4, x - 3:x + 4].all() and not taken_house[z - 5:z + 6, x - 5:x + 6].any() and rng.random() < 0.5:
            tree(x + plan["x0"], z + plan["z0"], rng.uniform(2.8, 4.2))
# the forecourt's tents outside the King's Gate
for _ in range(26):
    x, z = rng.uniform(-175, -40), rng.uniform(595, 685)
    c = [(186, 74, 58), (214, 190, 140), (84, 116, 156), (170, 140, 90)][rng.integers(4)]
    d.polygon([P(x - 7, z + 5), P(x, z - 8), P(x + 7, z + 5)], fill=c, outline=(50, 34, 22), width=4)

# market stalls, fountains, boats
def clear(x, z, r, what):
    i, j = int(z - plan["z0"]), int(x - plan["x0"])
    return r <= i < H0 - r and r <= j < W0 - r and (kind[i - r:i + r + 1, j - r:j + r + 1] == K[what]).all()

for l in plan["landmarks"]:
    if l["n"] in (5, 19):
        for ring, n in ((28, 14), (16, 8)):
            for k in range(n):
                x, z = l["x"] + ring * np.cos(k / n * 6.283), l["z"] + ring * np.sin(k / n * 6.283)
                c = [(196, 64, 52), (226, 186, 70), (70, 118, 180), (86, 140, 80), (236, 228, 208)][rng.integers(5)]
                if clear(x, z, 3, "square"):
                    d.rectangle([*P(x - 3.5, z - 2.5), *P(x + 3.5, z + 2.5)], fill=c, outline=(50, 36, 26), width=3)
        a, b = P(l["x"], l["z"])
        d.ellipse([a - 30, b - 30, a + 30, b + 30], fill=(170, 166, 156), outline=(60, 54, 46), width=5)
        d.ellipse([a - 17, b - 17, a + 17, b + 17], fill=(84, 150, 196))

boats = []
for _ in range(20000):
    x, z = rng.uniform(plan["x0"], plan["x0"] + W0), rng.uniform(plan["z0"], plan["z0"] + H0)
    if len(boats) < 16 and clear(x, z, 9, "water") and z > 180 and all(np.hypot(x - a, z - b) > 40 for a, b in boats):
        boats.append((x, z))
        t = rng.uniform(-0.6, 0.6)
        u, v = np.array((np.cos(t), np.sin(t))), np.array((-np.sin(t), np.cos(t)))
        hull = [np.array((x, z)) + u * a + v * b for a, b in ((-9, -3), (4, -3.5), (10, 0), (4, 3.5), (-9, 3))]
        d.polygon([P(*p) for p in hull], fill=(122, 82, 50), outline=(46, 30, 20), width=3)
        d.line([P(*(np.array((x, z)) - v * 6)), P(*(np.array((x, z)) + v * 6))], fill=(240, 234, 214), width=9)

# Magic Guild: the tall tower, five schools round its court and silver paths between them (its own classes build it)
mg = next(l for l in plan["landmarks"] if l["n"] == 14)
def cone(x, z, r, col):
    a, b = P(x, z)
    r *= S
    d.ellipse([a - r + 14, b - r + 18, a + r + 14, b + r + 18], fill=(70, 58, 78))
    for k in range(12):
        shade = 1.18 - 0.36 * abs(k - 7.5) / 6
        d.pieslice([a - r, b - r, a + r, b + r], k * 30, (k + 1) * 30, fill=tuple(min(255, int(c * shade)) for c in col))
    d.ellipse([a - r, b - r, a + r, b + r], outline=(46, 34, 58), width=5)
    d.ellipse([a - 8, b - 8, a + 8, b + 8], fill=(226, 230, 240))
pts = [(mg["x"] + 44 * np.cos(k / 5 * 6.283 - 1.57), mg["z"] + 44 * np.sin(k / 5 * 6.283 - 1.57)) for k in range(5)]
for i in range(5):
    line([pts[i], pts[(i + 2) % 5]], (214, 218, 232), 2 * S)
    line([pts[i], pts[(i + 1) % 5]], (232, 226, 240), 4 * S)
for x, z in pts:
    cone(x, z, 13, (128, 100, 176))
cone(mg["x"], mg["z"], 22, (108, 82, 160))

# wall, towers, gates
water_edges = {tuple(e) for e in plan["water_gates"]}
def tower(x, z, r):
    a, b = P(x, z)
    r *= S
    d.ellipse([a - r + 12, b - r + 16, a + r + 12, b + r + 16], fill=(46, 40, 34))
    d.ellipse([a - r, b - r, a + r, b + r], fill=(146, 142, 134), outline=(44, 38, 34), width=6)
    for k in range(10):
        t = k / 10 * 6.283
        d.ellipse([a + np.cos(t) * r * 0.8 - 5, b + np.sin(t) * r * 0.8 - 5, a + np.cos(t) * r * 0.8 + 5, b + np.sin(t) * r * 0.8 + 5], fill=(76, 70, 64))
    d.ellipse([a - r * 0.52, b - r * 0.52, a + r * 0.52, b + r * 0.52], fill=(92, 72, 98), outline=(44, 38, 34), width=4)

n = len(wall)
for i in range(n):
    a, b = np.array(wall[i], float), np.array(wall[(i + 1) % n], float)
    if (i, (i + 1) % n) in water_edges:
        line([a, b], (44, 40, 38), 3 * S)
    else:
        line([a + 2, b + 2], (52, 46, 40), 12 * S)
        line([a, b], (158, 154, 146), 11 * S)
        line([a, b], (196, 190, 178), 6 * S)
        length = np.hypot(*(b - a))
        for t in np.arange(6, length, 7):       # merlons on the outer edge
            p = a + (b - a) * t / length
            nrm = np.array((b[1] - a[1], a[0] - b[0])) / length
            nrm = nrm if np.dot(nrm, p) > 0 else -nrm
            x, y = P(*(p + nrm * 5))
            d.rectangle([x - 6, y - 6, x + 6, y + 6], fill=(108, 102, 94))
        for k in range(1, int(length // 90) + 1):
            tower(*(a + (b - a) * k / (int(length // 90) + 1)), 10)
for i in range(n):
    tower(*wall[i], 14)
for g in plan["gates"]:
    a, b = np.array(wall[(g["at"] - 1) % n], float), np.array(wall[(g["at"] + 1) % n], float)
    u = (b - a) / np.hypot(*(b - a))
    c = np.array((g["x"], g["z"]), float)
    nrm = np.array((u[1], -u[0]))
    line([c - nrm * 14, c + nrm * 14], (200, 176, 130), 9 * S)
    for side in (-1, 1):
        tower(*(c + u * side * 17), 13)

# labels
names = {"A": "A  Kungsporten", "B": "B  Västporten", "C": "C  Östporten", "D": "D  Norrporten"}
for g in plan["gates"]:
    off = {"A": (120, 34), "B": (-70, -55), "C": (70, -55), "D": (-130, -34)}[g["name"]]
    text(g["x"] + off[0], g["z"] + off[1], names[g["name"]], 58)
for key, (pts, label) in roads.items():
    x, z = pts[-1]
    at = {"A": (190, -75), "B": (80, 45), "C": (-60, 45), "D": (-150, 55)}[key]
    text(x + at[0], z + at[1], label, 46, False)
text(330, -690, "Norra floden\n(ur bergen)", 48, False, (200, 226, 244))
text(560, 690, "Södra floden\n(mot havet)", 48, False, (200, 226, 244))

for l in plan["landmarks"]:
    a, b = P(l["x"], l["z"])
    d.ellipse([a - 36 + 6, b - 36 + 8, a + 36 + 6, b + 36 + 8], fill=(40, 30, 22))
    d.ellipse([a - 36, b - 36, a + 36, b + 36], fill=(250, 232, 184), outline=(50, 34, 22), width=6)
    d.text((a, b), str(l["n"]), font=font(38), fill=(44, 30, 18), anchor="mm")

# compass and scale
a, b = P(plan["x0"] - 80, plan["z0"] - 60)
d.polygon([(a, b - 130), (a + 34, b), (a, b - 26), (a - 34, b)], fill=(250, 232, 184), outline=(40, 30, 22), width=5)
d.text((a, b + 50), "N", font=font(70), fill=(255, 250, 235), anchor="mm", stroke_width=5, stroke_fill=(35, 28, 20))
x0, z0 = plan["x0"] - 120, plan["z0"] + H0 + 120
for k in range(5):
    d.rectangle([*P(x0 + k * 50, z0), *P(x0 + (k + 1) * 50, z0 + 8)], fill=(40, 30, 22) if k % 2 == 0 else (250, 240, 214), outline=(40, 30, 22), width=4)
text(x0 + 125, z0 - 22, "250 block", 52)

# legend panel
panel = 1150
sheet = Image.new("RGB", (W * S + panel, H * S), (236, 224, 196))
sheet.paste(base, (0, 0))
p = ImageDraw.Draw(sheet)
ink = (46, 32, 20)
x = W * S + 60
p.text((x, 60), "KINGSREACH", font=font(120), fill=ink)
p.text((x, 200), "Huvudstaden i The Heartlands", font=font(52, False), fill=ink)
p.line([(x, 290), (x + panel - 120, 290)], fill=ink, width=6)
y, done = 330, set()
for l in sorted(plan["landmarks"], key=lambda l: l["n"]):
    if l["n"] in done:
        continue
    done.add(l["n"])
    p.ellipse([x, y, x + 72, y + 72], fill=(250, 232, 184), outline=ink, width=5)
    p.text((x + 36, y + 36), str(l["n"]), font=font(36), fill=ink, anchor="mm")
    name = l["name"]
    size = 44
    while p.textlength(name, font=font(size, False)) > panel - 230:
        size -= 2
    p.text((x + 100, y + 36), name, font=font(size, False), fill=ink, anchor="lm")
    y += 92
y += 40
p.text((x, y), "Kvarterens tak", font=font(60), fill=ink)
y += 100
for key, label in [("castle", "Slottet"), ("noble", "Adeln"), ("scholar", "De lärda"), ("magic", "Magikerna"), ("common", "Borgare"),
                   ("craft", "Hantverk"), ("east", "Östra marknaden"), ("harbour", "Hamnen"), ("slum", "Slummen")]:
    p.rectangle([x, y, x + 100, y + 60], fill=roofs[key][0], outline=ink, width=5)
    p.text((x + 130, y + 30), label, font=font(44, False), fill=ink, anchor="lm")
    y += 82
sheet.resize((5200, sheet.height * 5200 // sheet.width), Image.LANCZOS).save("docs/maps/capital-detail.png")
print(sheet.size, "legend ends at", y)
