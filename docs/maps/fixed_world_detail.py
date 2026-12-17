"""The detailed world map. Geography and places come from fixed_world_map.py; run from the repo root."""
import heapq
import runpy
import numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageFilter

g = runpy.run_path("docs/maps/fixed_world_map.py")
S = 5                       # blocks per pixel (twice the sketch)
NORTH = 7500                # blocks of extra sea for Hollowfrost
X0, Z0 = g["X0"], g["Z0"] - NORTH
W, H = (g["X1"] - X0) // S, (g["Z1"] - Z0) // S
TOP = NORTH // S
rng = np.random.default_rng(12)

def noise(cell, h=H, w=W):
    small = rng.random((h // cell + 3, w // cell + 3)).astype(np.float32)
    im = Image.fromarray(small).resize(((w // cell + 3) * cell, (h // cell + 3) * cell), Image.BICUBIC)
    return np.asarray(im)[:h, :w] - 0.5

def up(a):
    """A field of the sketch, at twice the size, with the sea strip on top."""
    big = np.asarray(Image.fromarray(np.asarray(a, np.float32)).resize((W, H - TOP), Image.BILINEAR))
    return np.concatenate([np.zeros((TOP, W), np.float32), big])

zz, xx = np.mgrid[0:H, 0:W]
X, Z = X0 + xx * S, Z0 + zz * S

# land, with a finer coast than the sketch
landf = up(g["land"]) + 0.55 * noise(14) + 0.3 * noise(6)
land = landf > 0.5
HX, HZ = 9500, -15600                                   # Hollowfrost: small, far north
frost = (1 - np.hypot((X - HX) / 820, (Z - HZ) / 650) + 0.55 * noise(70) + 0.25 * noise(22)) > 0
land |= frost
def bay(mouth, tip, r0, r1):
    (ax, az), (bx, bz) = mouth, tip
    t = np.clip(((X - ax) * (bx - ax) + (Z - az) * (bz - az)) / ((bx - ax) ** 2 + (bz - az) ** 2), 0, 1)
    return np.hypot(X - ax - t * (bx - ax), Z - az - t * (bz - az)) < (r0 + (r1 - r0) * t) * (1 + 0.5 * noise(40) + 0.3 * noise(12))
land &= ~(bay((14900, 4500), (12350, 5100), 800, 260) | bay((10500, 7500), (11400, 5950), 520, 240))
BX, BZ = 3000, 8500                                     # the Scorched Barrens, an island of their own
scorch = (1 - np.hypot((X - BX) / 1350, (Z - BZ) / 950) + 0.55 * noise(80) + 0.25 * noise(24)) > 0
land |= scorch
temp = up(g["temp"]); temp[frost] = -9000; temp[scorch] = 4500
moist = up(g["moist"])
mount = up(g["m"]); mount[frost | scorch] = 0
mount[frost & (noise(40) > 0.12)] = 0.5
rift = up(g["rift"] > 0) > 0.5
wreck = up(g["wreck"] > 0) > 0.5
isl = up(g["isl"]) > 0.5

def grow(mask, n):
    return np.asarray(Image.fromarray((mask * 255).astype(np.uint8)).filter(ImageFilter.MaxFilter(n))) > 0
def disc(cx, cz, rx, rz):
    return np.hypot((X + 500 * WOB - cx) / rx, (Z + 500 * WOB2 - cz) / rz) < 1

WOB, WOB2 = noise(120), noise(120)
swamp = disc(9300, 4300, 1800, 1500) & isl & land
barrens = scorch
warded = (np.hypot(X - g["SX"], Z) < 1500) & land

theta = np.arctan2(Z, X - g["SX"])
rad = np.hypot(X - g["SX"], Z) - (1400 + 90 * np.sin(3 * theta) + 60 * np.sin(7 * theta))
clearing = (rad > 0) & (rad < 230 + 50 * np.sin(11 * theta)) & land
WALL = ((12230, 5140), (11400, 5830))                   # the Sunwall, bay to bay
GATE = tuple((a + b) / 2 for a, b in zip(*WALL))

# ---- ground colours
col = np.zeros((H, W, 3), np.float32)
glow = np.asarray(Image.fromarray((land * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(38)), np.float32) / 255
col[:] = (38, 74, 116)
col += glow[:, :, None] * (80, 110, 100)                # shallows light up towards the coasts
col += (noise(90) * 16 + noise(9) * 5)[:, :, None]

def paint(mask, c):
    col[mask & land] = c

paint(land, (158, 180, 108))
paint((temp > -3500) & (temp < 3500) & (moist > 0.02), (128, 158, 92))
paint((temp <= -3500) & (temp > -6000), (116, 144, 112))
paint(temp <= -6000, (232, 236, 236))
paint((temp >= 3500) & (temp < 5600), (196, 186, 118))
paint(temp >= 5600, (230, 206, 142))
paint(swamp, (112, 128, 90))
paint(barrens, (150, 108, 84))
paint(warded, (112, 146, 84))
paint(clearing, (176, 158, 112))
paint(rift, (150, 150, 140)); paint(wreck, (146, 144, 122)); paint(frost, (226, 234, 242))
rock = np.clip((mount - 0.2) * 2.2, 0, 1)[:, :, None]
col = np.where(land[:, :, None], col * (1 - rock) + np.array((156, 146, 130)) * rock, col)
relief = mount * 26 + noise(50) * 7 + noise(14) * 2
shade = np.clip(1 + (relief - np.roll(np.roll(relief, 4, 0), 4, 1)) * 0.09, 0.72, 1.25)
col[land] *= shade[land][:, None]
col += np.where(land, noise(5) * 12 + noise(36) * 14, 0)[:, :, None]
im = Image.fromarray(np.clip(col, 0, 255).astype(np.uint8))
d = ImageDraw.Draw(im)

def P(x, z):
    return ((x - X0) / S, (z - Z0) / S)

INK = (58, 44, 30)

# coast: an ink line and two fading wave lines
dist = land.copy()
rings = [(grow(land, 5), (50, 40, 30), 1.0)]
prev = rings[0][0]
arr = np.asarray(im).astype(np.float32)
arr[prev & ~land] = (56, 46, 36)
for size, alpha in ((19, 0.55), (37, 0.3)):
    outer = grow(land, size)
    ring = outer & ~grow(land, size - 4)
    arr[ring] = arr[ring] * (1 - alpha) + np.array((200, 224, 236)) * alpha
im = Image.fromarray(arr.astype(np.uint8))
d = ImageDraw.Draw(im)

# ---- where nothing may be scattered: rivers, roads, towns
used = Image.new("L", (W, H), 0)
u = ImageDraw.Draw(used)

def wander(pts, amp, step=260):
    """A road between waypoints that bends like a real one."""
    out = []
    for (ax, az), (bx, bz) in zip(pts, pts[1:]):
        L = np.hypot(bx - ax, bz - az)
        n = max(2, int(L // step))
        nx, nz = (az - bz) / L, (bx - ax) / L
        p1, p2 = rng.uniform(0, 6.3), rng.uniform(0, 6.3)
        for t in np.linspace(0, 1, n * 4, endpoint=False):
            k = amp * np.sin(np.pi * t) * (np.sin(t * L / 420 + p1) + 0.5 * np.sin(t * L / 170 + p2))
            out.append((ax + (bx - ax) * t + nx * k, az + (bz - az) * t + nz * k))
    out.append(pts[-1])
    return out

lakes = [(-4250, -350, 190, 150, "Heron Water", False), (-5500, -2900, 420, 300, "North Mere", False),
         (8500, 150, 620, 420, "Mirrormere", False), (15700, -2250, 330, 430, "Highwater", False),
         (14100, -7000, 640, 420, "The Still Ice", True), (12950, 6600, 270, 210, "The Oasis", False)]
# roads find their own way: never through the sea, round the lakes, straight over rivers
K = 6
wet = Image.new("L", (W, H), 0)
w_ = ImageDraw.Draw(wet)
for q, w0, w1 in g["rivers"]:
    w_.line([P(*p) for p in q], fill=255, width=int((w0 + w1) / 2 / S), joint="curve")
for x, z, rx, rz, *_ in lakes:
    a, b = P(x, z)
    w_.ellipse([a - rx / S - 10, b - rz / S - 10, a + rx / S + 10, b + rz / S + 10], fill=128)
h_, c_ = H // K, W // K
def blocks(a):
    return a[:h_ * K, :c_ * K].reshape(h_, K, c_, K)
wetc = blocks(np.asarray(wet)).max((1, 3))
cost = 1 + 4 * blocks(mount).mean((1, 3)) + 1.6 * np.clip(noise(12, h_, c_) + 0.5, 0, 1)
cost[wetc == 255] = 22
cost[wetc == 128] = 150
cost[~blocks(grow(~land, 9) == False).all((1, 3))] = 900

bend = [noise(34, h_, c_), noise(34, h_, c_)]
sw = Image.new("L", (W, H), 0)
ImageDraw.Draw(sw).line([P(*p) for p in WALL], fill=255, width=14)
gx_, gz_ = P(*GATE)
ImageDraw.Draw(sw).ellipse([gx_ - 24, gz_ - 24, gx_ + 24, gz_ + 24], fill=0)
cost[blocks(np.asarray(sw)).max((1, 3)) > 0] = 5000
def route(a, b):
    start, goal = [(int(z - Z0) // S // K, int(x - X0) // S // K) for x, z in (a, b)]
    best, prev, todo = {start: 0.0}, {}, [(0.0, start)]
    while todo:
        _, c = heapq.heappop(todo)
        if c == goal:
            break
        for di, dj, step in ((1, 0, 1), (-1, 0, 1), (0, 1, 1), (0, -1, 1), (1, 1, 1.414), (1, -1, 1.414), (-1, 1, 1.414), (-1, -1, 1.414)):
            n = (c[0] + di, c[1] + dj)
            if 0 <= n[0] < h_ and 0 <= n[1] < c_:
                v = best[c] + step * cost[n]
                if v < best.get(n, 1e18):
                    best[n], prev[n] = v, c
                    heapq.heappush(todo, (v + np.hypot(n[0] - goal[0], n[1] - goal[1]), n))
    path = [goal]
    while path[-1] != start:
        path.append(prev[path[-1]])
    pts = [(X0 + (j * K + K / 2) * S, Z0 + (i * K + K / 2) * S) for i, j in path[::-1]]
    pts = [a] + pts[3:-3:3] + [b]
    for _ in range(3):          # round the corners
        pts = [a] + [(p[0] * t + q[0] * (1 - t), p[1] * t + q[1] * (1 - t)) for p, q in zip(pts, pts[1:]) for t in (0.75, 0.25)] + [b]
    out = []
    for n, (x, z) in enumerate(pts):          # no road runs like a ruler; the ends stay put
        i, j = min(h_ - 1, int(z - Z0) // S // K), min(c_ - 1, int(x - X0) // S // K)
        amp = 520 * min(1, n / 25, (len(pts) - 1 - n) / 25)
        nx, nz = x + bend[0][i, j] * amp, z + bend[1][i, j] * amp
        a_, b_ = min(h_ - 1, int(nz - Z0) // S // K), min(c_ - 1, int(nx - X0) // S // K)
        out.append((nx, nz) if cost[a_, b_] < 20 else (x, z))
    pts = out
    for i, j in path:           # later roads join this one
        cost[i, j] = min(cost[i, j], 0.7) if wetc[i, j] == 0 else min(cost[i, j], 6)
    return pts

roads = []
for r in g["roads"]:
    ends = [p for n, p in enumerate(r) if n in (0, len(r) - 1) or p in g["towns"] or p in (g["capital"], g["SAND"], g["SNOW"])]
    roads.append([p for n, (a, b) in enumerate(zip(ends, ends[1:])) for p in route(a, b)[n > 0:]])
towns = list(g["towns"]) + [g["SAND"], g["SNOW"]]
capital, sh, mh = g["capital"], g["sh"], g["mh"]
villages = [g["on_land"](*v) for v in g["villages"]]
ashhaven = (sh - 80, 0)
for q, w0, w1 in g["rivers"]:
    u.line([P(*p) for p in q], fill=255, width=int(w1 / S) + 16, joint="curve")
for r in roads:
    u.line([P(*p) for p in r], fill=255, width=26)
for (x, z), rad in [(t, 420) for t in towns] + [(v, 230) for v in villages] + [(capital, 760), (ashhaven, 330), ((g["SX"], 0), 220)]:
    a, b = P(x, z); u.ellipse([a - rad / S, b - rad / S, a + rad / S, b + rad / S], fill=255)
for x, z in g["waystones"] + g["corrupt"]:
    a, b = P(x, z); u.ellipse([a - 40, b - 40, a + 40, b + 40], fill=255)
used = np.asarray(used) > 0

# ---- rivers, with brooks running into them
def river(q, w0, w1):
    for extra, c in ((34, (86, 104, 82)), (12, (58, 96, 128)), (0, (86, 150, 196))):
        for i in range(len(q) - 1):
            near = min(np.hypot(q[i][0] - 11996, q[i][1] + 144), np.hypot(q[i][0] - 12241, q[i][1] - 871))
            r = (min(w0 + (w1 - w0) * i / len(q), 46 + near * 0.12) + extra) / S
            a, b = P(*q[i]), P(*q[i + 1])
            d.line([a, b], fill=c, width=int(r))
            d.ellipse([b[0] - r / 2, b[1] - r / 2, b[0] + r / 2, b[1] + r / 2], fill=c)
    for i in range(3, len(q) - 3, 4):
        d.line([P(q[i][0] - 14, q[i][1]), P(q[i + 2][0] - 14, q[i + 2][1])], fill=(150, 200, 226), width=2)

before = im.copy()
main = g["rivers"][0][0] + g["rivers"][1][0]
for _ in range(26):     # brooks from the hills down to the great river
    q = main[rng.integers(10, len(main) - 30)]
    side = rng.choice((-1, 1))
    if np.hypot(q[0] - 11800, q[1] - 400) < 1900:
        continue
    end = (q[0] + side * rng.uniform(900, 2400), q[1] - rng.uniform(300, 1400))
    a = P(*end)
    if 0 < a[0] < W and 0 < a[1] < H and land[int(a[1]), int(a[0])]:
        river(wander([end, q], 170, 200)[:], 20, 46)
for r in g["rivers"]:
    river(*r)
im.paste(before, (0, 0), Image.fromarray((~land * 255).astype(np.uint8)))
d = ImageDraw.Draw(im)
# ---- lakes: (x, z, radius x, radius z, name, frozen)
wx_, wz_ = noise(60) * 2 + noise(20), noise(60)[::-1] * 2 + noise(20)[:, ::-1]
for x, z, rx, rz, name, frozen in lakes:
    blob = (np.hypot((X + 260 * wx_ - x) / rx, (Z + 260 * wz_ - z) / rz) < 1) & land
    shore_ = grow(blob, 9) & ~blob & land
    a_ = np.asarray(im).copy()
    a_[shore_] = (92, 106, 80)
    a_[blob] = (164, 204, 232) if frozen else (86, 150, 196)
    im = Image.fromarray(a_)
d = ImageDraw.Draw(im)
lake = (np.asarray(im)[:, :, 2].astype(int) - np.asarray(im)[:, :, 0] > 60) & land
used |= grow(lake, 9)

# ---- terrain symbols, scattered and drawn back to front
def shadow(a, b, r):
    d.ellipse([a - r * 0.8, b - r * 0.25, a + r * 1.3, b + r * 0.45], fill=(72, 82, 58))

def conifer(a, b, r, c=(62, 96, 72), snow=False):
    shadow(a, b, r)
    for k, s in ((0, 1.0), (-0.75, 0.78), (-1.4, 0.55)):
        d.polygon([(a - r * s, b + r * k), (a, b + r * (k - 1.5 * s)), (a + r * s, b + r * k)], fill=c, outline=(34, 56, 42))
    if snow:
        d.polygon([(a - r * 0.3, b - r * 1.9), (a, b - r * 2.25), (a + r * 0.3, b - r * 1.9)], fill=(244, 248, 250))

def broadleaf(a, b, r):
    shadow(a, b, r)
    v = int(rng.integers(-14, 16))
    d.line([(a, b), (a, b - r)], fill=(92, 68, 44), width=2)
    d.ellipse([a - r, b - r * 2.3, a + r, b - r * 0.3], fill=(84 + v, 124 + v, 62 + v // 2), outline=(48, 74, 38))
    d.ellipse([a - r * 0.65, b - r * 2.05, a + r * 0.15, b - r * 1.25], fill=(122 + v, 154 + v, 82 + v // 2))

def peak(a, b, r, snow):
    d.polygon([(a - r, b), (a + r * 0.1, b - r * 1.35), (a + r * 1.15, b)], fill=(120, 110, 100))
    d.polygon([(a - r, b), (a + r * 0.1, b - r * 1.35), (a + r * 0.05, b - r * 0.5), (a - r * 0.2, b)], fill=(184, 174, 158))
    d.line([(a - r, b), (a + r * 0.1, b - r * 1.35), (a + r * 1.15, b)], fill=INK, width=2)
    d.line([(a + r * 0.1, b - r * 1.35), (a + r * 0.3, b - r * 0.7), (a + r * 0.16, b - r * 0.3)], fill=INK, width=2)
    if snow:
        d.polygon([(a - r * 0.34, b - r * 0.82), (a + r * 0.1, b - r * 1.35), (a + r * 0.55, b - r * 0.78),
                   (a + r * 0.28, b - r * 0.9), (a + r * 0.05, b - r * 0.68), (a - r * 0.1, b - r * 0.92)], fill=(246, 249, 252))

step = 17
for y in range(TOP // 4, H - 8, step):
    for x in range(8, W - 8, step):
        a, b = x + rng.uniform(-6, 6) + (8 if (y // step) % 2 else 0), y + rng.uniform(-6, 6)
        i, j = int(b), int(a)
        if not (0 <= i < H and 0 <= j < W) or not land[i, j] or used[i, j] or not land[min(H - 1, i + 7), j]:
            continue
        t, mo, m, roll = temp[i, j], moist[i, j], mount[i, j], rng.random()
        if clearing[i, j]:
            if roll < 0.45:
                d.rectangle([a - 3, b - 4, a + 3, b + 1], fill=(108, 82, 56), outline=INK)
            continue
        if m > 0.5:
            if roll < 0.55:
                peak(a, b, rng.uniform(17, 30) * min(1.2, m + 0.2), m > 0.62 or t < -5000)
        elif m > 0.28:
            if roll < 0.5:
                d.arc([a - 13, b - 10, a + 13, b + 12], 190, 350, fill=(92, 82, 64), width=3)
            elif roll < 0.65 and t < 3500:
                conifer(a, b, 6)
        elif rift[i, j] or wreck[i, j]:
            if roll < 0.2: conifer(a, b, 6, (74, 92, 76), rift[i, j])
            elif roll < 0.4: d.polygon([(a - 7, b), (a - 2, b - 7), (a + 7, b - 3), (a + 6, b + 1)], fill=(110, 108, 100), outline=INK)
        elif swamp[i, j]:
            if roll < 0.45:
                for k in (-6, 0, 6):
                    d.line([(a + k, b), (a + k * 1.3, b - 10)], fill=(62, 84, 46), width=2)
                d.line([(a - 10, b + 2), (a + 10, b + 2)], fill=(92, 124, 128), width=3)
            elif roll < 0.6: broadleaf(a, b, 7)
        elif barrens[i, j]:
            if roll < 0.35:
                d.line([(a, b), (a, b - 15)], fill=(52, 36, 28), width=3)
                d.line([(a, b - 8), (a - 7, b - 15)], fill=(52, 36, 28), width=2)
                d.line([(a, b - 11), (a + 6, b - 18)], fill=(52, 36, 28), width=2)
        elif warded[i, j]:
            broadleaf(a, b, rng.uniform(7, 10))
        elif t <= -6000:
            if roll < 0.14: conifer(a, b, 6.5, (96, 122, 108), True)
            elif roll < 0.3: d.arc([a - 14, b - 5, a + 14, b + 9], 200, 340, fill=(174, 192, 208), width=2)
        elif t <= -3500:
            if roll < (0.8 if mo > 0 else 0.45): conifer(a, b, rng.uniform(6, 9), snow=t < -5300)
        elif t >= 5600:
            if roll < 0.4:
                d.arc([a - 17, b - 6, a + 13, b + 12], 200, 335, fill=(178, 148, 92), width=3)
            elif roll < 0.42:
                d.line([(a, b), (a + 2, b - 14)], fill=(110, 82, 50), width=3)
                for dx, dy in ((-9, -12), (-6, -20), (5, -21), (11, -13)):
                    d.line([(a + 2, b - 14), (a + dx, b + dy)], fill=(84, 124, 62), width=3)
        elif t >= 3500:
            if roll < 0.14:
                shadow(a, b, 8); d.line([(a, b), (a, b - 9)], fill=(100, 74, 46), width=2)
                d.ellipse([a - 11, b - 17, a + 11, b - 7], fill=(128, 140, 66), outline=(78, 86, 40))
            elif roll < 0.35: d.line([(a - 4, b), (a - 6, b - 6)], fill=(150, 136, 72), width=2)
        elif mo > 0.02:
            if roll < 0.82: broadleaf(a, b, rng.uniform(6, 9))
        else:
            if roll < 0.06: broadleaf(a, b, 7)
            elif roll < 0.3:
                for k in (-4, 0, 4):
                    d.line([(a + k, b), (a + k * 1.6, b - 6)], fill=(116, 140, 74), width=2)

# ---- region borders
tm = temp
for edge in (-3500, 3500):
    side = tm > edge
    line = grow((side ^ np.roll(side, 2, 0)) & isl & land, 5) & (((xx + zz) // 30) % 2 == 0) & land & (zz > TOP + 10)
    arr = np.asarray(im).copy(); arr[line] = (170, 40, 32); im = Image.fromarray(arr)
d = ImageDraw.Draw(im)

# ---- roads
for r in roads:
    pts = [P(*p) for p in r]
    d.line(pts, fill=(92, 70, 46), width=9, joint="curve")
for r in roads:
    d.line([P(*p) for p in r], fill=(226, 200, 148), width=5, joint="curve")
done = []
for r in roads:                 # a stone bridge wherever a road meets water
    pts = [P(*p) for p in r]
    fine = [(a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t) for a, b in zip(pts, pts[1:]) for t in np.linspace(0, 1, 12, endpoint=False)]
    on = [0 <= int(y) < H and 0 <= int(x) < W and bool(lake[int(y), int(x)]) for x, y in fine]
    i = 0
    while i < len(fine):
        if not on[i]:
            i += 1
            continue
        j = i
        while j < len(fine) - 1 and any(on[j + 1:j + 14]):
            j += 1
        (ax, ay), (bx, by) = fine[i], fine[j]
        L = np.hypot(bx - ax, by - ay)
        if L > 3 and all(np.hypot(ax - u, ay - v) > 30 for u, v in done):
            ex, ey = (bx - ax) / L * 9, (by - ay) / L * 9
            span = [(ax - ex, ay - ey), (bx + ex, by + ey)]
            d.line(span, fill=INK, width=17)
            d.line(span, fill=(188, 182, 168), width=11)
            done.append((ax, ay))
        i = j + 1
print("bridges:", len(done))

# ---- farms and houses
ROOF = {"north": ((98, 72, 56), (214, 222, 228)), "mid": ((176, 82, 56), (124, 54, 40)), "south": ((214, 170, 108), (168, 122, 74))}
def region(z):
    return "north" if z < -3500 else "south" if z > 3500 else "mid"

def house(a, b, w, h, kind):
    lit, dark = ROOF[kind]
    d.rectangle([a - w / 2 + 3, b - h / 2 + 4, a + w / 2 + 4, b + h / 2 + 5], fill=(78, 68, 50))
    if kind == "south":     # flat roofs
        d.rectangle([a - w / 2, b - h / 2, a + w / 2, b + h / 2], fill=lit, outline=INK)
        d.rectangle([a - w / 4, b - h / 4, a + w / 4, b + h / 4], fill=dark)
    else:
        d.rectangle([a - w / 2, b - h / 2, a + w / 2, b], fill=lit)
        d.rectangle([a - w / 2, b, a + w / 2, b + h / 2], fill=dark)
        d.rectangle([a - w / 2, b - h / 2, a + w / 2, b + h / 2], outline=INK)

def farms(x, z, n, r0, r1):
    for _ in range(n * 3):
        ang, r = rng.uniform(0, 6.3), rng.uniform(r0, r1)
        a, b = P(x + r * np.cos(ang), z + r * np.sin(ang))
        i, j = int(b), int(a)
        if n and 20 < i < H - 20 and 20 < j < W - 20 and land[i - 14:i + 14, j - 18:j + 18].all() and not lake[i - 14:i + 14, j - 18:j + 18].any():
            n -= 1
            w, h = rng.uniform(22, 36), rng.uniform(16, 26)
            c = [(214, 186, 92), (178, 158, 80), (150, 116, 76), (146, 168, 82)][rng.integers(4)]
            d.rectangle([a - w / 2, b - h / 2, a + w / 2, b + h / 2], fill=c, outline=(100, 84, 52))
            for k in np.arange(-h / 2 + 4, h / 2 - 2, 5):
                d.line([(a - w / 2 + 2, b + k), (a + w / 2 - 2, b + k)], fill=tuple(v - 34 for v in c), width=2)

def town(x, z, walled=True):
    kind = region(z)
    if kind != "north":
        farms(x, z, 9, 330, 620)
    a, b = P(x, z)
    if walled:
        d.ellipse([a - 50, b - 42, a + 50, b + 44], fill=(208, 190, 152), outline=(96, 90, 80), width=8)
        d.ellipse([a - 50, b - 42, a + 50, b + 44], outline=INK, width=2)
    placed = []
    for _ in range(400):
        hx, hy = a + rng.uniform(-36, 36), b + rng.uniform(-28, 30)
        if len(placed) < 15 and all(abs(hx - p) > 14 or abs(hy - q) > 13 for p, q in placed):
            placed.append((hx, hy))
    for hx, hy in sorted(placed, key=lambda p: p[1]):
        house(hx, hy, rng.uniform(11, 16), rng.uniform(9, 13), kind)
    if walled:
        for k in range(8):
            tx, ty = a + 50 * np.cos(k / 8 * 6.283 + 0.4), b + 43 * np.sin(k / 8 * 6.283 + 0.4)
            d.ellipse([tx - 7, ty - 7, tx + 7, ty + 7], fill=(150, 142, 128), outline=INK, width=2)

def village(x, z):
    kind = region(z)
    if kind != "north":
        farms(x, z, 5, 130, 330)
    a, b = P(x, z)
    for dx, dy in ((-14, 0), (10, -10), (8, 12), (-6, -18)):
        house(a + dx, b + dy, 13, 11, kind)

for v in villages:
    village(*v)
for t in towns:
    town(*t)

def pier(x, z, dx):
    a, b = P(x, z)
    for off in (-26, 4, 34):
        d.line([(a, b + off), (a + dx * 62, b + off)], fill=(96, 66, 40), width=8)

def ship(a, b, s=1.0, flip=1):
    d.polygon([(a - 30 * s, b), (a + 30 * s, b), (a + 20 * s, b + 12 * s), (a - 20 * s, b + 12 * s)], fill=(116, 76, 46), outline=INK)
    d.line([(a, b), (a, b - 40 * s)], fill=INK, width=3)
    d.polygon([(a + 2 * flip, b - 38 * s), (a + 24 * s * flip, b - 24 * s), (a + 2 * flip, b - 8 * s)], fill=(240, 232, 212), outline=INK)
    d.arc([a - 44 * s, b + 6 * s, a - 8 * s, b + 22 * s], 190, 350, fill=(206, 228, 238), width=2)

# Ashhaven and Westhaven, with piers and ships
town(*ashhaven, walled=False); pier(sh, 0, 1); ship(P(sh, 0)[0] + 90, P(sh, 0)[1] + 20)
wx, wz = g["mh"] + 250, 1600
pier(g["mh"] + 60, wz, -1); ship(P(mh, wz)[0] - 80, P(mh, wz)[1] - 30, flip=-1); ship(P(mh, wz)[0] - 60, P(mh, wz)[1] + 55, 0.8)

# the Capital: its real wall, streets and roofs
plan = g["plan"]
farms(*capital, 40, 700, 1400)
ring = [P(capital[0] + x, capital[1] + z) for x, z in plan["wall"]]
d.polygon(ring, fill=(214, 194, 150))
res = runpy  # noqa: the plan picture below gives the river and the streets their true shape
pic = np.asarray(Image.open("src/main/resources/data/mechanical/capital/plan.png").convert("RGB"))
kinds = plan["kinds"]
small = np.zeros(pic.shape[:2] + (4,), np.uint8)
for name, c in (("water", (86, 150, 196)), ("street", (168, 150, 118)), ("main_street", (240, 222, 180)), ("square", (240, 226, 196)),
                ("green", (122, 156, 80)), ("building", (92, 76, 92))):
    small[pic[:, :, 1] == kinds.index(name)] = c + (255,)
roofs = [(176, 82, 56), (150, 66, 48), (190, 108, 66), (100, 108, 134)]
free = pic[:, :, 1] == kinds.index("ground")
for z in range(4, free.shape[0] - 14, 17):
    for x in range(4, free.shape[1] - 14, 17):
        if free[z:z + 13, x:x + 13].all():
            c = roofs[rng.integers(4)]
            small[z + 1:z + 7, x + 1:x + 12] = c + (255,)
            small[z + 7:z + 12, x + 1:x + 12] = tuple(int(v * 0.7) for v in c) + (255,)
city = Image.fromarray(small, "RGBA").resize((pic.shape[1] // S, pic.shape[0] // S), Image.LANCZOS)
at = P(capital[0] + plan["x0"], capital[1] + plan["z0"])
im.paste(city, (int(at[0]), int(at[1])), city)
d = ImageDraw.Draw(im)
d.line(ring + ring[:1], fill=INK, width=12, joint="curve")
d.line(ring + ring[:1], fill=(196, 188, 172), width=6, joint="curve")
for a, b in ring:
    d.ellipse([a - 10, b - 10, a + 10, b + 10], fill=(160, 150, 136), outline=INK, width=3)

# the Old Ward: a broken wall with its watchtowers
t = np.linspace(0, 2 * np.pi, 260)
rr = 1400 + 90 * np.sin(3 * t) + 60 * np.sin(7 * t)
ward = [P(g["SX"] + r * np.cos(k), r * np.sin(k)) for r, k in zip(rr, t)]
for i in range(len(ward) - 1):
    if i % 17 not in (0, 1):
        d.line(ward[i:i + 2], fill=INK, width=13); d.line(ward[i:i + 2], fill=(176, 170, 156), width=7)
for i in range(6, len(ward), 26):
    a, b = ward[i]
    d.rectangle([a - 9, b - 13, a + 9, b + 9], fill=(164, 156, 142), outline=INK, width=3)
a, b = P(g["SX"], 0)       # Highwatch, the fallen tower at the spawn
d.polygon([(a - 16, b + 18), (a - 13, b - 34), (a - 4, b - 22), (a + 4, b - 40), (a + 14, b - 18), (a + 16, b + 18)], fill=(226, 222, 210), outline=INK, width=3)
d.ellipse([a - 6, b - 52, a + 6, b - 40], fill=(150, 236, 250))

# Bonewatch: the fort ruin and its jetty
WX, WZ = g["WX"], g["WZ"]
d.line([P(WX - 1050, WZ), P(WX - 650, WZ)], fill=(96, 66, 40), width=10)
a, b = P(WX, WZ)
d.polygon([(a - 56, b + 34), (a - 56, b - 34), (a - 40, b - 34), (a - 40, b - 18), (a - 24, b - 18), (a - 24, b - 34), (a - 8, b - 34),
           (a - 8, b - 6), (a + 14, b - 14), (a + 22, b - 2), (a + 36, b - 22), (a + 52, b - 16), (a + 52, b + 34)], fill=(186, 180, 164), outline=INK, width=4)
d.pieslice([a - 14, b + 8, a + 10, b + 60], 180, 360, fill=(52, 42, 36))
for dx, dz in ((-420, 380), (380, -420), (480, 330), (-300, -480)):
    x, y = P(WX + dx, WZ + dz)
    d.ellipse([x - 8, y - 9, x + 8, y + 5], fill=(236, 232, 218), outline=INK, width=2)
    d.rectangle([x - 4, y + 3, x + 4, y + 9], fill=(236, 232, 218))
    for ex in (-3, 3):
        d.ellipse([x + ex - 2, y - 4, x + ex + 2, y], fill=INK)

# ---- stones and portal
def obelisk(x, z, k, c, halo):
    a, b = P(x, z)
    for r, al in ((44, 0.2), (30, 0.3), (18, 0.4)):
        r *= k
        box = (int(a - r), int(b - r), int(a + r), int(b + r))
        patch = im.crop(box)
        m = Image.new("L", patch.size, 0)
        ImageDraw.Draw(m).ellipse([0, 0, patch.width, patch.height], fill=int(255 * al))
        im.paste(Image.composite(Image.new("RGB", patch.size, halo), patch, m), box)
    dd = ImageDraw.Draw(im)
    dd.polygon([(a - 13 * k, b + 18 * k), (a - 9 * k, b - 28 * k), (a, b - 46 * k), (a + 9 * k, b - 28 * k), (a + 13 * k, b + 18 * k)], fill=c, outline=(26, 18, 36), width=3)
    dd.line([(a, b - 30 * k), (a, b + 8 * k)], fill=(255, 255, 255), width=2)

ly_, lx_ = np.nonzero(land[::4, ::4])
for x, z in g["waystones"]:
    if (x, z) == (-6200, 6200):     # the sketch's legend
        continue
    a, b = P(x, z)
    k = np.argmin((lx_ * 4 - a) ** 2 + (ly_ * 4 - b) ** 2)
    if not land[int(b), int(a)]:        # the finer coast can leave a stone in the water
        x, z = X0 + lx_[k] * 4 * S, Z0 + ly_[k] * 4 * S
    obelisk(x, z, 1.0, (100, 218, 226), (150, 244, 250))
for x, z in g["corrupt"]:
    obelisk(x, z, 1.25, (170, 86, 224), (206, 130, 255))
obelisk(g["RX"], g["RZ"], 2.1, (170, 86, 224), (206, 130, 255))
town(HX - 120, HZ + 250, walled=False); pier(HX - 260, HZ + 620, 0.6)
obelisk(HX + 230, HZ - 180, 0.01, (0, 0, 0), (130, 230, 250))
d = ImageDraw.Draw(im)
a, b = P(HX + 230, HZ - 180)
d.rectangle([a - 30, b - 8, a - 16, b + 34], fill=(56, 48, 78), outline=INK)
d.rectangle([a + 16, b - 8, a + 30, b + 34], fill=(56, 48, 78), outline=INK)
d.arc([a - 30, b - 40, a + 30, b + 22], 180, 360, fill=(56, 48, 78), width=14)
d.ellipse([a - 16, b - 24, a + 16, b + 34], fill=(104, 224, 244))

# ---- sea life, routes
def sail(a, b, bend):
    pts = [P(a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t - bend * np.sin(np.pi * t)) for t in np.linspace(0, 1, 90)]
    for i in range(0, 88, 4):
        d.line(pts[i:i + 3], fill=(238, 244, 248), width=5)

sail((sh + 500, 0), (WX - 1150, WZ), 350)
sail((WX + 900, WZ), (mh - 250, 1600), 500)
ship(*P((sh + WX) / 2 - 300, -360), 1.2)
for _ in range(700):
    a, b = rng.uniform(40, W - 40), rng.uniform(40, H - 40)
    if glow[int(b), int(a)] < 0.02:
        for k in (0, 18):
            d.arc([a + k - 9, b - 4, a + k + 9, b + 10], 200, 340, fill=(96, 142, 178), width=2)
a, b = P(1500, -10200)      # something large in the deep
for k in range(4):
    d.arc([a + k * 56, b - 26 + k * 3, a + k * 56 + 52, b + 30], 180, 360, fill=(24, 52, 84), width=15 - k * 2)
d.ellipse([a - 34, b - 16, a + 8, b + 12], fill=(24, 52, 84)); d.ellipse([a - 22, b - 9, a - 15, b - 2], fill=(210, 200, 120))

# ---- names
def font(n, b=True):
    return ImageFont.truetype("C:/Windows/Fonts/" + ("georgiab.ttf" if b else "georgiai.ttf"), n)

def text(x, z, s, n=34, b=True, fill=(255, 250, 232)):
    d.text(P(x, z), s, font=font(n, b), fill=fill, anchor="mm", stroke_width=max(3, n // 12), stroke_fill=(44, 32, 22), align="center")

W_, N_, E_, S_, NE_SNOW, NW_SNOW, NW, NE, SW, SE = g["towns"]
for (x, z), name in [(N_, "Millbridge"), (E_, "Stonegate"), (S_, "Reedford"), (NE_SNOW, "Sealwick"), (NW_SNOW, "Furholt"), (NW, "Gullcliff"),
                     (NE, "Highpass"), (SW, "Saltmere"), (SE, "Dunewell")]:
    text(x, z + 340, name, 40)
text(W_[0] - 250, W_[1] - 380, "Westhaven", 46)
text(g["SNOW"][0], g["SNOW"][1] - 430, "Isenhall", 46)
text(g["SAND"][0] - 60, g["SAND"][1] + 390, "Sunhold", 46)
text(capital[0], capital[1] + 880, "KINGSREACH", 66)
text(sh - 250, 480, "Ashhaven", 40)
text(g["SX"], -420, "Highwatch", 30); text(g["SX"], 1120, "The Warded Wood", 44, False)
text(g["SX"] + 150, -1650, "The Old Ward", 28, False)
text(g["SX"], -5600, "WARDHOLM", 84)
text(6600, -8900, "EALDMARK", 110)
text(12900, -7900, "F R O S T M A R C H", 58)
text(9100, -1700, "T H E\nH E A R T L A N D S", 54)
text(11900, 7500, "T H E   S U N S A N D S", 58)
text(14100, -3700, "The Spine", 46, False); text(9200, 4300, "Blackmire", 44, False); text(BX, BZ - 1300, "The Scorched Barrens", 40)
text(12500, 2000, "The Great River", 38, False, (214, 236, 250))
text(WX, WZ - 1350, "Bonewatch", 50)
text(g["RX"], g["RZ"] - 1250, "Rift Isle", 50, True, (232, 200, 255))
text(HX, HZ - 1050, "HOLLOWFROST", 56)
text(HX - 120, HZ + 900, "Rimehaven", 30); text(HX + 1100, HZ - 180, "Dungeon\nGate", 30, False)
text(-500, 4500, "T H E   S T O R M   S E A", 64, False, (176, 210, 232))

# ---- what waits on Wardholm and on the small islands (proposals)
def ruin(a, b):
    for k, h in ((-24, 26), (-6, 38), (14, 18)):
        d.rectangle([a + k, b - h, a + k + 12, b + 8], fill=(176, 170, 156), outline=INK, width=3)
    d.line([(a - 32, b + 10), (a + 34, b + 10)], fill=INK, width=4)

def tower(a, b):
    d.polygon([(a - 16, b + 14), (a - 10, b - 40), (a + 10, b - 40), (a + 16, b + 14)], fill=(214, 208, 192), outline=INK, width=3)
    d.ellipse([a - 9, b - 56, a + 9, b - 38], fill=(255, 196, 92), outline=INK, width=2)

def mine(a, b):
    d.pieslice([a - 30, b - 24, a + 30, b + 36], 180, 360, fill=(52, 42, 36), outline=(150, 130, 100), width=6)

def tents(a, b):
    for k, m in ((-24, 6), (10, -8), (20, 16)):
        d.polygon([(a + k - 16, b + m), (a + k, b + m - 26), (a + k + 16, b + m)], fill=(186, 62, 50), outline=INK)

def temple(a, b):
    for k in (-24, -8, 8, 24):
        d.rectangle([a + k - 4, b - 24, a + k + 4, b + 6], fill=(232, 214, 160), outline=INK, width=2)
    d.polygon([(a - 34, b - 24), (a, b - 46), (a + 34, b - 24)], fill=(214, 190, 134), outline=INK, width=3)

for x, z, draw, name, dz in [(-5100, -3900, mine, "Stonehowe Quarry", 520), (-5300, 3000, ruin, "Cinder Fields", 520),
                             (1200, -6550, tower, "Frostwatch", 640), (-200, 6450, temple, "Sunken Temple", 520),
                             (-9750, 6900, tents, "Smugglers' Cove", 520)]:
    draw(*P(x, z))
    d.text(P(x, z + dz), name, font=ImageFont.truetype("C:/Windows/Fonts/georgiab.ttf", 30), fill=(255, 250, 232),
           anchor="mm", align="center", stroke_width=3, stroke_fill=(44, 32, 22))
for x, z, rx, rz, name, frozen in lakes:
    d.text(P(x, z if frozen else z + rz + 190), name, font=ImageFont.truetype("C:/Windows/Fonts/georgiai.ttf", 28), fill=(214, 236, 250),
           anchor="mm", stroke_width=3, stroke_fill=(44, 32, 22))

# ---- the Sunwall and its gate
(ax, ay), (bx, by) = [P(*p) for p in WALL]
d.line([(ax, ay), (bx, by)], fill=INK, width=24)
d.line([(ax, ay), (bx, by)], fill=(214, 186, 132), width=15)
for k in np.linspace(0, 1, 7):
    tx, ty = ax + (bx - ax) * k, ay + (by - ay) * k
    d.rectangle([tx - 12, ty - 16, tx + 12, ty + 12], fill=(204, 176, 122), outline=INK, width=3)
a, b = P(*GATE)
for off in (-26, 26):
    d.rectangle([a + off - 13, b - 38, a + off + 13, b + 18], fill=(214, 186, 132), outline=INK, width=4)
d.pieslice([a - 16, b - 14, a + 16, b + 40], 180, 360, fill=(52, 42, 36))

def small(x, z, name, size=28, italic=False):
    d.text(P(x, z), name, font=ImageFont.truetype("C:/Windows/Fonts/georgia%s.ttf" % ("i" if italic else "b"), size),
           fill=(255, 250, 232), anchor="mm", align="center", stroke_width=3, stroke_fill=(44, 32, 22))

small(13050, 4750, "The Sunwall", 32); small(GATE[0] + 700, GATE[1] + 120, "Sun Gate", 26)
small(g["SX"], -2050, "The Wardens' Clearing", 28, True)

def cave(a, b):
    d.pieslice([a - 24, b - 20, a + 24, b + 30], 180, 360, fill=(52, 42, 36), outline=(150, 130, 100), width=5)

def stones(a, b):
    for k in range(7):
        x, y = a + 24 * np.cos(k * 0.9), b + 15 * np.sin(k * 0.9)
        d.rectangle([x - 4, y - 14, x + 4, y + 4], fill=(150, 146, 138), outline=INK, width=2)

def bones(a, b):
    d.line([(a - 36, b + 4), (a + 28, b - 4)], fill=INK, width=10)
    for k in (-20, -6, 8):
        d.arc([a + k - 11, b - 26, a + k + 11, b + 18], 180, 360, fill=INK, width=7)
    d.line([(a - 34, b + 4), (a + 26, b - 4)], fill=(236, 232, 218), width=6)
    for k in (-20, -6, 8):
        d.arc([a + k - 9, b - 24, a + k + 9, b + 16], 180, 360, fill=(236, 232, 218), width=4)
    d.ellipse([a + 22, b - 14, a + 40, b + 2], fill=(236, 232, 218), outline=INK, width=2)

def wreck_(a, b):
    d.polygon([(a - 30, b - 6), (a + 24, b + 6), (a + 14, b + 16), (a - 22, b + 10)], fill=(104, 70, 44), outline=INK)
    d.line([(a - 4, b + 2), (a + 8, b - 34)], fill=INK, width=4)
    d.polygon([(a + 6, b - 30), (a - 16, b - 14), (a + 2, b - 8)], fill=(200, 194, 176), outline=INK)

def great_tree(a, b):
    d.line([(a, b + 16), (a, b - 8)], fill=(92, 68, 44), width=8)
    d.ellipse([a - 28, b - 48, a + 28, b], fill=(70, 130, 108), outline=INK, width=3)
    d.ellipse([a - 16, b - 42, a + 6, b - 22], fill=(128, 190, 158))

def hut(a, b):
    d.rectangle([a - 14, b - 8, a + 14, b + 12], fill=(150, 112, 76), outline=INK, width=2)
    d.polygon([(a - 20, b - 8), (a, b - 30), (a + 20, b - 8)], fill=(110, 74, 52), outline=INK)

def barrow(a, b):
    d.pieslice([a - 32, b - 20, a + 32, b + 34], 180, 360, fill=(120, 140, 82), outline=INK, width=3)
    d.rectangle([a - 8, b - 4, a + 8, b + 8], fill=(52, 42, 36), outline=(176, 170, 156), width=3)

def colossus(a, b):
    d.ellipse([a - 17, b - 34, a + 17, b + 2], fill=(206, 180, 130), outline=INK, width=3)
    d.rectangle([a - 30, b - 2, a + 30, b + 10], fill=(230, 206, 142))
    for k in (-7, 7):
        d.rectangle([a + k - 3, b - 22, a + k + 3, b - 17], fill=INK)

def pyramid(a, b):
    d.polygon([(a - 32, b + 12), (a, b - 34), (a, b + 12)], fill=(232, 206, 146), outline=INK)
    d.polygon([(a, b - 34), (a + 32, b + 12), (a, b + 12)], fill=(180, 148, 98), outline=INK)

lz_, lx_ = np.nonzero(land[::4, ::4])
def poi(x, z, draw, name):
    a, b = P(x, z)
    if not land[int(b), int(a)]:
        k = np.argmin((lx_ * 4 - a) ** 2 + (lz_ * 4 - b) ** 2)
        x, z = X0 + lx_[k] * 4 * S, Z0 + lz_[k] * 4 * S
        a, b = P(x, z)
    draw(a, b)
    small(x, z + 270, name, 25)

for args in [
    # Frostmarch
    (15300, -7600, bones, "Dragon Bones"), (11100, -8900, wreck_, "The Frozen Fleet"), (16600, -6600, stones, "Giant's Cairn"),
    (10300, -5900, cave, "Ironvein Mine"), (8100, -5300, great_tree, "Elder Grove"),
    # Heartlands
    (8900, -3100, great_tree, "Moonwood"), (9400, -900, barrow, "King's Barrow"), (11700, -1900, ruin, "Lost Abbey"),
    (13200, -1700, stones, "Watcher Circle"), (10100, 1150, ruin, "Gallows Hill"), (7500, 2700, tower, "Rivermouth Light"),
    (16000, -350, tower, "Beacon Hill"), (14200, 900, ruin, "Old Battlefield"), (15500, 2500, hut, "Hunter's Lodge"),
    (13700, 1500, cave, "Spider Hollow"),
    # Sunsands
    (8500, 3600, hut, "Witch's Hut"), (7200, 6700, colossus, "The Buried Colossus"), (11700, 3600, tents, "Caravan Camp"),
    (13100, 3900, mine, "Glass Crater"), (12200, 6500, pyramid, "Tomb of the Sun Kings"), (14500, 6400, temple, "The Sand Library"),
    # Wardholm: inside the wall are the places the game already has
    (-5850, -550, ruin, "Ashford"), (-5750, 550, hut, "Lindholt"), (-4350, 500, hut, "Eldrin's House"),
    (-7300, -800, stones, "Watcher Stones"), (-6700, 2500, hut, "Hermit's Hut"), (-3300, -1900, tower, "Raven Tor"),
    # the islands
    (BX - 250, BZ, ruin, "Elkwight Ruins"), (BX + 600, BZ + 250, bones, "Ashen Bones")]:
    poi(*args)

for x, z, name in [(-8321, -6700, "Whitecap"), (-7131, -7150, "The Tooth"), (3908, -7050, "Pale Rest"),
                   (5856, -3950, "Pinehold"), (6721, -5300, "Gannet Rock"), (-853, -2600, "Gull Skerry"), (3604, -350, "Lookout Rock"),
                   (2202, 4150, "Driftwood Isle"), (-295, 7350, "Tidefall"), (-10183, 5050, "Saltcay"), (4871, 7950, "Shell Key"),
                   (1273, 6750, "Crab Key"), (17700, 8150, "Far Key"), (17000, -9050, "Raven Isle"), (18200, 5200, "Last Light")]:
    small(x, z, name, 30, True)

# ---- compass, scale, legend, frame
a, b = P(-10800, -13600)
for r, w in ((190, 5), (170, 2)):
    d.ellipse([a - r, b - r, a + r, b + r], outline=(226, 214, 176), width=w)
for k in range(8):
    ang = k * np.pi / 4 - np.pi / 2
    r = 250 if k % 2 == 0 else 150
    tip = (a + r * np.cos(ang), b + r * np.sin(ang))
    l = (a + 30 * np.cos(ang - 1.57), b + 30 * np.sin(ang - 1.57)); rt = (a + 30 * np.cos(ang + 1.57), b + 30 * np.sin(ang + 1.57))
    d.polygon([tip, l, (a, b)], fill=(240, 228, 190), outline=INK); d.polygon([tip, rt, (a, b)], fill=(146, 100, 60), outline=INK)
for s, dx, dy in (("N", 0, -295), ("S", 0, 295), ("W", -295, 0), ("E", 295, 0)):
    d.text((a + dx, b + dy), s, font=font(62), fill=(255, 250, 232), anchor="mm", stroke_width=5, stroke_fill=(44, 32, 22))

x, z = -12300, 9300
for k in range(5):
    d.rectangle([*P(x + k * 1000, z), *P(x + (k + 1) * 1000, z + 130)], fill=INK if k % 2 == 0 else (244, 234, 204), outline=(244, 234, 204), width=2)
text(x + 2500, z - 280, "5000 blocks (about 20 min on foot)", 36)

lx, ly = W - 720, 90
d.rounded_rectangle([lx, ly, lx + 640, ly + 700], 18, fill=(236, 224, 196), outline=INK, width=6)
d.text((lx + 320, ly + 55), "Legend", font=font(48), fill=INK, anchor="mm")
def row(i, label):
    y = ly + 140 + i * 90
    d.text((lx + 190, y), label, font=font(36, False), fill=INK, anchor="lm")
    return lx + 95, y
a, b = row(0, "Capital"); d.ellipse([a - 32, b - 28, a + 32, b + 28], fill=(214, 194, 150), outline=INK, width=7)
a, b = row(1, "Town"); d.ellipse([a - 30, b - 26, a + 30, b + 26], fill=(208, 190, 152), outline=(96, 90, 80), width=6); house(a, b, 24, 18, "mid")
a, b = row(2, "Village"); house(a - 14, b + 4, 20, 16, "mid"); house(a + 14, b - 8, 20, 16, "mid")
for i, (label, c) in enumerate([("Waystone", (100, 218, 226)), ("Corrupt Waystone", (170, 86, 224))], 3):
    a, b = row(i, label); d.polygon([(a - 13, b + 24), (a - 9, b - 20), (a, b - 36), (a + 9, b - 20), (a + 13, b + 24)], fill=c, outline=INK, width=3)
a, b = row(5, "Region border")
for k in (-36, 6):
    d.line([(a + k, b), (a + k + 28, b)], fill=(170, 40, 32), width=8)

for inset, w, c in ((8, 18, (44, 32, 22)), (30, 4, (214, 190, 138))):
    d.rectangle([inset, inset, W - inset, H - inset], outline=c, width=w)
im.save("docs/maps/fixed-world-v17.png")
print(im.size)
