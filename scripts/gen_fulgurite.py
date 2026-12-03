"""Fulgurite block texture (worldgen/Fulgurite.java): sand the lightning fused, a crust of sintered tan-grey grains round
branching veins of black glass with a faint violet sheen (the Nightglass it may hold). The trunk vein runs top to bottom and
meets itself, so a stacked root reads as one channel. Deterministic (seeded); run from the repo root."""
import random
from pathlib import Path

from PIL import Image

OUT = Path("src/main/resources/assets/mechanical/textures/block/fulgurite.png")
N = 16
r = random.Random(7031)

core = set()


def put(x, y):
    core.add((x % N, y % N))


# the trunk: a wandering 2-wide channel from top to bottom that ends where it began
xs, x = [], 7
for y in range(N):
    left = N - 1 - y
    if abs(x - 7) >= left:  # steer home so the tile meets itself
        x += -1 if x > 7 else 1 if x < 7 else 0
    elif r.random() < 0.45:
        x += r.choice((-1, 1))
    xs.append(x)
for y, x in enumerate(xs):
    put(x, y)
    put(x + 1, y)
    if y % 6 == 2:
        put(x + 2, y)  # swells now and then
    if y in (3, 4, 11):
        put(x - 1, y)  # a bead where the melt pooled

# forks: thin, falling away from the trunk, a twig off some
for y0, d, length in ((2, -1, 6), (6, 1, 5), (9, -1, 4), (12, 1, 6), (14, -1, 3)):
    x, y = xs[y0] + (2 if d > 0 else -1), y0
    for i in range(length):
        put(x, y)
        x += d
        if r.random() < 0.55:
            y += 1
        if i == 2 and length > 4:  # a twig
            tx, ty = x, y
            for _ in range(2):
                ty += 1
                tx += -d if r.random() < 0.4 else 0
                put(tx, ty)

# colours
CRUST = [(128, 111, 86), (119, 103, 80), (136, 118, 91), (111, 96, 75), (146, 127, 97)]
HALO = [(74, 60, 48), (66, 54, 44), (82, 67, 53)]
GLASS = [(20, 16, 26), (26, 21, 33), (16, 13, 21), (31, 25, 39)]
SHEEN, GLINT, STAR = (58, 47, 78), (104, 86, 142), (190, 174, 228)
trunk = {(xs[y] % N, y) for y in range(N)} | {((xs[y] + 1) % N, y) for y in range(N)}


def near(x, y, d=1, diag=True):
    return any(((x + dx) % N, (y + dy) % N) in core for dx in range(-d, d + 1) for dy in range(-d, d + 1)
               if diag or dx == 0 or dy == 0)


# soft grain: a coarse 4x4 value field under the per-pixel jitter, so the crust has clumps, not static
field = [[r.random() for _ in range(4)] for _ in range(4)]


def grain(x, y):
    fx, fy = x / 4.0, y / 4.0
    x0, y0 = int(fx), int(fy)
    tx, ty = fx - x0, fy - y0
    a, b = field[y0 % 4][x0 % 4], field[y0 % 4][(x0 + 1) % 4]
    c, d = field[(y0 + 1) % 4][x0 % 4], field[(y0 + 1) % 4][(x0 + 1) % 4]
    return (a * (1 - tx) + b * tx) * (1 - ty) + (c * (1 - tx) + d * tx) * ty


img = Image.new("RGBA", (N, N))
for y in range(N):
    for x in range(N):
        if (x, y) in core:
            c = r.choice(GLASS)
            lip = ((x - 1) % N, y) not in core
            if (x, y) in trunk and lip and r.random() < 0.85:
                c = SHEEN  # the lit left lip of the main channel
                if r.random() < 0.25:
                    c = GLINT
            elif (x, (y - 1) % N) not in core and r.random() < 0.2:
                c = SHEEN
        elif near(x, y, 1, False):
            c = r.choice(HALO)  # scorched melt rim
        else:
            v = grain(x, y) + r.uniform(-0.18, 0.18)
            c = sorted(CRUST, key=sum)[min(4, max(0, int(v * 5)))]
            if near(x, y, 1):
                c = tuple(int(q * 0.82) for q in c)  # browned by the heat
        img.putpixel((x, y), c + (255,))

# a few gas bubbles in the crust (dark pit, lit lower rim) and star glints in the glass
spots = [(x, y) for x in range(N) for y in range(N) if not near(x, y, 2) and not near(x, (y + 1) % N, 2)]
for x, y in r.sample(spots, min(3, len(spots))):
    img.putpixel((x, y), (82, 68, 54, 255))
    img.putpixel((x, (y + 1) % N), (158, 139, 107, 255))
glass = sorted(p for p in trunk if img.getpixel(p)[:3] in GLASS)
for p in r.sample(glass, 2):
    img.putpixel(p, STAR + (255,))

OUT.parent.mkdir(parents=True, exist_ok=True)
img.save(OUT)
print("wrote", OUT, len(core), "glass pixels")
