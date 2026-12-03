"""Fulgurite textures (worldgen/Fulgurite.java). fulgurite, fulgurite_2, fulgurite_3: sand the lightning fused, a crust of
sintered tan-grey grains round branching veins of black glass with a faint violet sheen (the Nightglass it may hold). The trunk
vein enters and leaves every variant at the same column, so a stacked root reads as one channel whatever the variant (the
blockstate only rotates round y). scorched_sand, scorched_red_sand, scorched_gravel: the vanilla texture with a light, mottled
scorch and soot specks, fading out at the border, for the ragged halo round the fused surface. Deterministic (seeded); needs
build/moddev/artifacts/minecraft-patched-*-merged.jar; run from the repo root."""
import glob
import io
import random
import zipfile
from pathlib import Path

from PIL import Image

TEX = Path("src/main/resources/assets/mechanical/textures/block")
N = 16


# crust and melt rim per ground, sampled from the vanilla texture: the crust is the ground's own colours a shade darker
# (never lighter, so a strip of fulgurite does not read as a pale tile), the rim the same colours deep in soot
def palette(ground):
    px = sorted(vanilla(ground).get_flattened_data(), key=lambda c: c[0] + c[1] + c[2])
    q = [px[int(len(px) * f)][:3] for f in (0.15, 0.35, 0.5, 0.65, 0.85)]
    crust = [tuple(int(v * 0.9) for v in c) for c in q]
    rim = [tuple(int(v * f) for v in q[2]) for f in (0.42, 0.37, 0.47)]
    return crust, rim


GROUNDS = ("sand", "red_sand", "gravel")


def fulgurite(seed, forks=None, ground="sand"):
    r = random.Random(seed)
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
    if forks is None:  # a fresh set: five forks down the trunk, sides alternating from a random start
        d0 = r.choice((-1, 1))
        forks = [(y0, d0 * (1 if i % 2 == 0 else -1), r.randint(3, 6)) for i, y0 in enumerate(sorted(r.sample(range(1, 15), 5)))]
    for y0, d, length in forks:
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
    CRUST, HALO = palette(ground)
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
                    c = tuple(int(q * 0.78) for q in c)  # browned by the heat
                edge = min(x, y, N - 1 - x, N - 1 - y)
                if edge < 3:  # sooted toward the border, to meet the heavy scorch ring round the glass
                    f = 1 - (0.2 - 0.065 * edge) * r.uniform(0.7, 1.0)
                    c = tuple(int(q * f) for q in c)
            img.putpixel((x, y), c + (255,))

    # a few gas bubbles in the crust (dark pit, lit lower rim) and star glints in the glass
    spots = [(x, y) for x in range(N) for y in range(N) if not near(x, y, 2) and not near(x, (y + 1) % N, 2)]
    for x, y in r.sample(spots, min(3, len(spots))):
        img.putpixel((x, y), tuple(int(v * 0.6) for v in CRUST[3]) + (255,))
        img.putpixel((x, (y + 1) % N), tuple(CRUST[4]) + (255,))
    glass = sorted(p for p in trunk if img.getpixel(p)[:3] in GLASS)
    for p in r.sample(glass, 2):
        img.putpixel(p, STAR + (255,))

    return img, len(core)


def vanilla(name):
    jar = glob.glob("build/moddev/artifacts/minecraft-patched-*-merged.jar")[0]
    with zipfile.ZipFile(jar) as z:
        return Image.open(io.BytesIO(z.read(f"assets/minecraft/textures/block/{name}.png"))).convert("RGBA")


def scorched(base, seed, heavy=False):
    """The base texture under a light mottled scorch: a wrapped 4x4 value field darkens and greys it in soft clumps."""
    r = random.Random(seed)
    def noise(cell):  # a wrapped value field with cells this many pixels wide
        g = N // cell
        field = [[r.random() for _ in range(g)] for _ in range(g)]

        def at(x, y):
            fx, fy = x / cell, y / cell
            x0, y0 = int(fx), int(fy)
            tx, ty = fx - x0, fy - y0
            tx, ty = tx * tx * (3 - 2 * tx), ty * ty * (3 - 2 * ty)
            a, b = field[y0 % g][x0 % g], field[y0 % g][(x0 + 1) % g]
            c, d = field[(y0 + 1) % g][x0 % g], field[(y0 + 1) % g][(x0 + 1) % g]
            return (a * (1 - tx) + b * tx) * (1 - ty) + (c * (1 - tx) + d * tx) * ty
        return at

    coarse, fine = noise(4), noise(2)

    def smooth(x, y):  # broad burnt patches with ragged edges
        return 0.65 * coarse(x, y) + 0.35 * fine(x, y)

    img = base.copy()
    soot = (52, 42, 36)
    heat = {}
    for y in range(N):
        for x in range(N):
            edge = min(x, y, N - 1 - x, N - 1 - y)
            if heavy:  # the inner ring, glass to the north (y 0): burnt to that edge, fading south, softer east and west
                fall = (1 - y / (N - 1)) ** 1.2 * (0.7 + 0.3 * min(1.0, min(x, N - 1 - x) / 4.0))
            else:
                fall = 0.08 + 0.92 * min(1.0, edge / 4.5) ** 1.3  # fades out at the border, so the tile never shows its square
            v = (0.55 + 0.45 * smooth(x, y) if heavy else min(1.0, max(0.0, smooth(x, y) - 0.3) / 0.45)) * fall  # only the upper part of the field burns: open patches
            heat[x, y] = v
            k = (0.33 if heavy else 0.55) * v  # the heavy ring's peak kept below the glass crust's sooted border
            px = img.getpixel((x, y))
            c = tuple(int(px[i] * (1 - k) + soot[i] * k) for i in range(3))
            if v > 0.45 and r.random() < 0.10:
                c = tuple(int(q * 0.7) for q in c)  # a speck of soot
            img.putpixel((x, y), c + (255,))
    # no glass bead: at the same spot in every tile the beads lined up in a grid across the halo
    return img


if __name__ == "__main__":
    TEX.mkdir(parents=True, exist_ok=True)
    first = ((2, -1, 6), (6, 1, 5), (9, -1, 4), (12, 1, 6), (14, -1, 3))
    for ground in GROUNDS:  # three vein patterns per ground, the same patterns on each
        prefix = "fulgurite" if ground == "sand" else f"fulgurite_{ground}"
        for suffix, seed, forks in (("", 7031, first), ("_2", 7032, None), ("_3", 7033, None)):
            img, n = fulgurite(seed, forks, ground)
            img.save(TEX / f"{prefix}{suffix}.png")
            print("wrote", prefix + suffix, n, "glass pixels")
    for name, base, seed in (("scorched_sand", "sand", 81), ("scorched_red_sand", "red_sand", 82), ("scorched_gravel", "gravel", 83)):
        for suffix, salt, heavy in (("", 0, False), ("_2", 100, False), ("_heavy", 200, True), ("_heavy_2", 300, True)):
            scorched(vanilla(base), seed + salt, heavy).save(TEX / f"{name}{suffix}.png")  # two patterns each, so tiles do not stamp
            print("wrote", name + suffix)
