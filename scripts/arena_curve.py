"""The Arena's curve stones (docs/capital-plan.md, "Arena: bygget"): one rule shared by the block models
(gen_capital_blocks.py, arena()), the facade's generator (castle_furniture_arena.py) and the build (CapitalCurve.java,
which must agree with this file number for number).

A curve stone is a block cut by an upright plane. Its state: facing (the quarter turn, north 0 .. west 3), angle (0..15)
and fill (1..15). In plan coordinates (x east, z south) the plane's outward normal (out of the stone, into the air) points
at theta = facing * 90 + (angle + 0.5) * 90 / 16 degrees (0 east, 90 south), and the stone is every point p of the cell
with n . (p - centre) <= s + prof(y), where s runs from smin to smax over the fill (s = smin + (smax - smin) * fill / 16).
The profiled stone adds a moulding: prof(y) pushes the face out by a height's own amount (a band, a cornice, a plinth).
The bench is a band of wood W deep from s out along n, BENCH_H high.

The models are made for facing north (angle within the first quarter) and turned by the blockstate's y; they are cut in
sixteen slices across the normal's main axis, so the face reads as a smooth curve.
"""
import math

ANGLES, FILLS = 16, 16
# the profiles of the dressed stone: (height from, to, push out) in blocks, bottom up
PROFILES = {
    0: [(0, 1, 0.0)],                                                                        # plain
    1: [(0, 4 / 16, 0.0), (4 / 16, 6 / 16, 2 / 16), (6 / 16, 13 / 16, 5 / 16), (13 / 16, 1, 3 / 16)],   # a band: fillet, roll, fillet
    2: [(0, 4 / 16, 1 / 16), (4 / 16, 8 / 16, 3 / 16), (8 / 16, 12 / 16, 6 / 16), (12 / 16, 1, 9 / 16)],  # a cornice, stepping out
    3: [(0, 6 / 16, 4 / 16), (6 / 16, 9 / 16, 2 / 16), (9 / 16, 1, 0.0)],                    # a plinth: a chamfered foot
}
BENCH_W, BENCH_H = 10 / 16, 7 / 16


def theta(angle):
    """The normal's angle within the quarter, radians."""
    return (angle + 0.5) * (math.pi / 2) / ANGLES


def half(angle):
    """How far the cell reaches along the normal from its centre."""
    t = theta(angle)
    return (abs(math.cos(t)) + abs(math.sin(t))) / 2


def srange(angle, profile=0, bench=False):
    h = half(angle)
    if bench:   # the band [s - W, s] meets the cell for s in (-h, h + W)
        return -h, h + BENCH_W
    pushes = [p for _, _, p in PROFILES[profile]]
    return -h - max(pushes), h - min(pushes)


def offset(angle, fill, profile=0, bench=False):
    lo, hi = srange(angle, profile, bench)
    return lo + (hi - lo) * fill / FILLS


def quantize(th, s, profile=0, bench=False):
    """(facing, angle, fill) for a plane with outward normal at th (radians, plan coordinates) s from the cell's centre;
    fill 0: no stone in the cell, FILLS: all of it."""
    th %= 2 * math.pi
    q = int(th // (math.pi / 2)) % 4
    a = min(ANGLES - 1, int((th - q * math.pi / 2) / (math.pi / 2) * ANGLES))
    lo, hi = srange(a, profile, bench)
    f = round((s - lo) / (hi - lo) * FILLS)
    return q, a, max(0, min(FILLS, f))


def slabs(angle, fill, profile=0, bench=False, n=16):
    """The stone of a north-facing state as boxes (x0, y0, z0, x1, y1, z1) in blocks: n slices across the normal's main
    axis, one box per slice and moulding course; slices of one reach are merged."""
    t = theta(angle)
    nx, nz = math.cos(t), math.sin(t)
    s = offset(angle, fill, profile, bench)
    rows = [(0, BENCH_H, 0.0)] if bench else PROFILES[profile]
    out = []
    along_z = nx >= nz  # the normal mostly east: cut in slices along z, each reaching east to the face
    for y0, y1, push in rows:
        run = None
        for i in range(n):
            c = (i + 0.5) / n
            if along_z:
                far = 0.5 + (s + push - nz * (c - 0.5)) / nx
                near = 0.5 + (s + push - BENCH_W - nz * (c - 0.5)) / nx if bench else 0.0
            else:
                far = 0.5 + (s + push - nx * (c - 0.5)) / nz
                near = 0.5 + (s + push - BENCH_W - nx * (c - 0.5)) / nz if bench else 0.0
            near, far = max(0.0, min(1.0, near)), max(0.0, min(1.0, far))
            key = (round(near * 64) / 64, round(far * 64) / 64) if far - near > 1 / 64 else None
            if run and run[0] == key:
                run[2] = i + 1
            else:
                if run and run[0]:
                    out.append((run, along_z, y0, y1))
                run = [key, i, i + 1]
        if run and run[0]:
            out.append((run, along_z, y0, y1))
    boxes = []
    for (key, i0, i1), az, y0, y1 in out:
        near, far = key
        if az:
            boxes.append((near, y0, i0 / n, far, y1, i1 / n))
        else:
            boxes.append((i0 / n, y0, near, i1 / n, y1, far))
    return boxes


def solid(angle, fill, profile, x, y, z, bench=False):
    """Whether the north-facing state's stone holds the point (x, y, z) in blocks within its cell (numpy arrays welcome)."""
    t = theta(angle)
    nx, nz = math.cos(t), math.sin(t)
    s = offset(angle, fill, profile, bench)
    d = nx * (x - 0.5) + nz * (z - 0.5)
    if bench:
        return (d <= s) & (d >= s - BENCH_W) & (y < BENCH_H)
    push = 0 * y
    for y0, y1, p in PROFILES[profile]:
        push = push + p * ((y >= y0) & (y < y1))
    return d <= s + push
