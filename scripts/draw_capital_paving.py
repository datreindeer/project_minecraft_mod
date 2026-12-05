"""The Capital's paving textures (docs/capital-plan.md, approved 2026-12-05): 128 x 128 pictures spread over 8 x 8
blocks like rampart_ashlar, so the stones run across block edges and no grid shows. Each in three: plain, worn (the
middle of a street) and mossy (moss in the joints, at the edges).
  capital_paving_fan     fan setts in arcs: the parade street and the main streets
  capital_paving_cobble  round cobbles: ordinary streets
  capital_paving_flag    irregular flagstones: squares
Run before gen_capital_blocks.py: python scripts/draw_capital_paving.py
"""
import math, random, sys
from PIL import Image

N = 128
MORTAR = (58, 56, 60)
STONES = [(128, 128, 132), (116, 117, 122), (138, 136, 134), (106, 107, 112), (124, 121, 116), (146, 145, 146), (112, 110, 106)]
# the fan's small setts in a narrower range: at a distance the full range flickers
FAN_STONES = [tuple(int(124 + (c - 124) * 0.5) for c in s) for s in STONES]


def wrapd(ax, ay, bx, by):
    dx = (ax - bx + N / 2) % N - N / 2
    dy = (ay - by + N / 2) % N - N / 2
    return dx, dy


def shade(base, f, rnd):
    n = rnd.uniform(-5, 5)
    return tuple(max(0, min(255, int(c * f + n))) for c in base)


def voronoi(cell, jitter, joint, seed, dome):
    rnd = random.Random(seed)
    k = N // cell
    pts = []
    for j in range(k):
        for i in range(k):
            pts.append(((i + 0.5 + rnd.uniform(-jitter, jitter)) * cell, (j + 0.5 + rnd.uniform(-jitter, jitter)) * cell, rnd.choice(STONES)))
    img = Image.new("RGB", (N, N))
    px = img.load()
    for y in range(N):
        for x in range(N):
            best = []
            for p in pts:
                dx, dy = wrapd(x + 0.5, y + 0.5, p[0], p[1])
                best.append((dx * dx + dy * dy, dx, dy, p))
            best.sort(key=lambda t: t[0])
            d1, d2 = math.sqrt(best[0][0]), math.sqrt(best[1][0])
            edge = (d2 * d2 - d1 * d1) / (2 * max(1e-6, math.dist(best[0][3][:2], best[0][3][:2]) + 1))
            gap = d2 - d1
            _, dx, dy, p = best[0]
            if gap < joint:
                px[x, y] = shade(MORTAR, 1.0, rnd)
                continue
            r = cell * 0.55
            f = 1.0 + dome * (-(dx + dy) / (2 * r))  # light from the top left
            if gap < joint + 1.2:
                f *= 0.88  # the stone's rounded rim
            px[x, y] = shade(p[2], f, rnd)
    return img


def fan(seed, w=32, stone=5.0):
    """Fan (arc) setts: scales on a staggered lattice, each filled with rings of small setts."""
    rnd = random.Random(seed)
    cols = {}
    img = Image.new("RGB", (N, N))
    px = img.load()
    h = w / 2
    R = w * 0.72
    for y in range(N):
        for x in range(N):
            hit = None
            # front-most scale: the one whose centre lies lowest (largest y) and still holds the pixel
            for j in range(-2, int(N / h) + 3):
                for i in range(-2, int(N / w) + 3):
                    cx = i * w + (w / 2 if j % 2 else 0)
                    cy = j * h
                    dx, dy = wrapd(x + 0.5, y + 0.5, cx % N, cy % N)
                    d = math.hypot(dx, dy)
                    if d < R and dy <= 0.0:
                        key = (round(cx) % N, round(cy) % N)
                        if hit is None or cy > hit[0]:
                            hit = (cy, key, dx, dy, d)
            if hit is None:
                px[x, y] = shade(MORTAR, 1, rnd)
                continue
            _, key, dx, dy, d = hit
            ring = int(d / stone)
            rr = (ring + 0.5) * stone
            a = math.atan2(dy, dx)  # -pi..0
            n_in_ring = max(1, round(math.pi * rr / stone))
            ai = int((a + math.pi) / math.pi * n_in_ring)
            radial = d - ring * stone
            along = ((a + math.pi) / math.pi * n_in_ring - ai)
            if radial < 1.0 or along < 1.0 / (math.pi * rr / n_in_ring) or d > R - 1.0:
                px[x, y] = shade(MORTAR, 1, rnd)
                continue
            sk = (key, ring, ai)
            if sk not in cols:
                cols[sk] = random.Random(hash(sk) ^ seed).choice(FAN_STONES)
            f = 1.0 + 0.06 * (0.5 - radial / stone) + 0.04 * (0.5 - along)
            px[x, y] = shade(cols[sk], f, rnd)
    return img


def tint(img, mode, seed):
    """worn: lighter, smoother stones; moss: green in the joints and on some stones."""
    rnd = random.Random(seed)
    out = img.copy()
    p = out.load()
    for y in range(N):
        for x in range(N):
            c = p[x, y]
            joint = abs(c[0] - MORTAR[0]) < 12 and abs(c[2] - MORTAR[2]) < 12
            if mode == "worn":
                p[x, y] = tuple(min(255, int((v * 1.08 + 5) * 0.8 + 132 * 0.2)) for v in c) if not joint else tuple(int(v * 1.25) for v in c)  # polished: lighter, evener, joints filled with dust
            elif mode == "moss":
                if joint and rnd.random() < 0.75:
                    p[x, y] = rnd.choice([(62, 86, 40), (74, 98, 46), (54, 74, 36)])
                elif False:
                    p[x, y] = rnd.choice([(92, 110, 64), (84, 104, 58)])
    return out



if __name__ == "__main__":
    from pathlib import Path
    out = Path(__file__).resolve().parent.parent / "src/main/resources/assets/mechanical/textures/block/capital"
    designs = {"fan": fan(31), "cobble": voronoi(8, 0.38, 1.1, 11, 0.22), "flag": voronoi(21, 0.42, 1.0, 23, 0.10)}
    for name, t in designs.items():
        t.save(out / f"capital_paving_{name}.png")
        tint(t, "worn", 1).save(out / f"capital_paving_{name}_worn.png")
        tint(t, "moss", 2).save(out / f"capital_paving_{name}_mossy.png")
