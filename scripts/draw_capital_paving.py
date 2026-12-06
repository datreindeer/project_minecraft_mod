"""The Capital's paving textures (docs/capital-plan.md, approved 2026-12-05; redrawn 2026-12-06 to sit with the game's
own stone): 128 x 128 pictures spread over 8 x 8 blocks like rampart_ashlar, so the stones run across block edges and no
grid shows. Drawn the way the game draws cobblestone: a handful of hard greys (cobblestone's own), stones of a few
texels, each lit on its upper left and dark on its lower right, a speckle of texel noise, dark joints. Each in three:
plain, worn (the middle of a street) and mossy (moss in the joints, at the edges).
  capital_paving_fan     fan setts in arcs: the parade street and the main streets
  capital_paving_cobble  round cobbles: ordinary streets
  capital_paving_flag    irregular flagstones: squares
Run before gen_capital_blocks.py: python scripts/draw_capital_paving.py
"""
import math
import random

from PIL import Image

N = 128
# cobblestone's greys, darkest first (index 0 the joints)
GREY = [(70, 70, 70), (82, 82, 82), (97, 97, 97), (110, 109, 109), (127, 127, 127), (136, 135, 136), (143, 143, 143), (166, 166, 166), (181, 181, 181)]
MOSS = [(60, 78, 34), (74, 95, 35), (89, 109, 45), (104, 124, 54)]


def wrapd(ax, ay, bx, by):
    dx = (ax - bx + N / 2) % N - N / 2
    dy = (ay - by + N / 2) % N - N / 2
    return dx, dy


def voronoi(k, jitter, joint, seed):
    """Labels per texel: k x k jittered stones over the picture (wrapping), -1 in the joints between them."""
    rnd = random.Random(seed)
    cell = N / k
    pts = [((i + 0.5 + rnd.uniform(-jitter, jitter)) * cell, (j + 0.5 + rnd.uniform(-jitter, jitter)) * cell) for j in range(k) for i in range(k)]
    lab = [[-1] * N for _ in range(N)]
    for y in range(N):
        for x in range(N):
            ds = []
            for n, (px, py) in enumerate(pts):
                dx, dy = wrapd(x + 0.5, y + 0.5, px, py)
                ds.append((dx * dx + dy * dy, n))
            ds.sort()
            if math.sqrt(ds[1][0]) - math.sqrt(ds[0][0]) >= joint:
                lab[y][x] = ds[0][1]
    return lab


def fan(w=32, stone=4.0):
    """Labels per texel for fan (arc) setts: scales on a staggered lattice, each filled with rings of small setts."""
    lab = [[-1] * N for _ in range(N)]
    ids = {}
    h = w / 2
    R = w * 0.72
    for y in range(N):
        for x in range(N):
            hit = None
            for j in range(-2, int(N / h) + 3):
                for i in range(-2, int(N / w) + 3):
                    cx = i * w + (w / 2 if j % 2 else 0)
                    cy = j * h
                    dx, dy = wrapd(x + 0.5, y + 0.5, cx % N, cy % N)
                    d = math.hypot(dx, dy)
                    if d < R and dy <= 0.0 and (hit is None or cy > hit[0]):
                        hit = (cy, (round(cx) % N, round(cy) % N), dx, dy, d)
            if hit is None:
                continue
            _, key, dx, dy, d = hit
            ring = int(d / stone)
            rr = (ring + 0.5) * stone
            a = math.atan2(dy, dx)
            n_in_ring = max(1, round(math.pi * rr / stone))
            pos = (a + math.pi) / math.pi * n_in_ring
            ai = int(pos)
            if d - ring * stone < 1.0 or pos - ai < 1.0 / (math.pi * rr / n_in_ring) or d > R - 1.0:
                continue
            lab[y][x] = ids.setdefault((key, ring, ai), len(ids))
    return lab


def paint(lab, seed, lo=3, hi=6):
    """Each stone a tone from lo..hi of GREY; its texels lit where the stone's edge faces up or left, dark where it faces
    down or right, a quarter of them a step off at random; the joints two dark greys."""
    rnd = random.Random(seed)
    tone = {}
    img = Image.new("RGB", (N, N))
    px = img.load()
    for y in range(N):
        for x in range(N):
            s = lab[y][x]
            if s < 0:
                px[x, y] = GREY[1 if rnd.random() < 0.6 else 2]
                continue
            t = tone.setdefault(s, rnd.randint(lo, hi))
            up, left = lab[(y - 1) % N][x] != s, lab[y][(x - 1) % N] != s
            down, right = lab[(y + 1) % N][x] != s, lab[y][(x + 1) % N] != s
            v = t + (2 if up or left else 0) - (2 if down or right else 0)
            r = rnd.random()
            v += 1 if r < 0.13 else -1 if r < 0.26 else 0
            px[x, y] = GREY[max(1, min(len(GREY) - 1, v))]
    return img


def tint(img, lab, mode, seed):
    """worn: a step lighter and evener, the joints filled with dust; mossy: moss in most joints and creeping onto stones."""
    rnd = random.Random(seed)
    out = img.copy()
    p = out.load()
    idx = {c: i for i, c in enumerate(GREY)}
    for y in range(N):
        for x in range(N):
            i = idx.get(p[x, y], 4)
            joint = lab[y][x] < 0
            if mode == "worn":
                p[x, y] = GREY[2] if joint else GREY[min(len(GREY) - 1, max(3, i + (1 if rnd.random() < 0.6 else 0)))]
            elif mode == "moss":
                if joint and rnd.random() < 0.8:
                    p[x, y] = MOSS[rnd.randint(0, 2)]
                elif not joint and rnd.random() < 0.06:
                    p[x, y] = MOSS[rnd.randint(1, 3)]
    return out


if __name__ == "__main__":
    from pathlib import Path
    out = Path(__file__).resolve().parent.parent / "src/main/resources/assets/mechanical/textures/block/capital"
    labs = {"fan": (fan(), 31, 4, 6), "cobble": (voronoi(27, 0.4, 1.0, 11), 11, 3, 6), "flag": (voronoi(14, 0.42, 1.0, 23), 23, 3, 5)}
    for name, (lab, seed, lo, hi) in labs.items():
        t = paint(lab, seed, lo, hi)
        t.save(out / f"capital_paving_{name}.png")
        tint(t, lab, "worn", 1).save(out / f"capital_paving_{name}_worn.png")
        tint(t, lab, "moss", 2).save(out / f"capital_paving_{name}_mossy.png")
