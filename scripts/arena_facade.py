"""The Arena's outer wall as one quarter of cells (docs/capital-plan.md, "Arena: bygget"), for castle_furniture_arena.py.

The wall is a ring r 42.5..44.5 round the arena's middle (the corner between cells at plan (-425, 245)), 40 bays of 9
degrees, three storeys of round arches four wide with parallel jambs, a plinth, two bands and a cornice that follow the
curve, dressed voussoirs and pilasters on the piers. Each cell of the quarter x >= 0, z >= 0 (from the middle, x east,
z south) is cut out of that solid in 16 x 16 x 16 points and is then: nothing, a whole block, a curve stone (one upright
plane, arena_curve.py's rule, when it matches the points closely) or a sliced model of its own (castle_arena_facade_*).
The other quarters are the same, turned (the bays repeat every 90 degrees).
"""
import math

import numpy as np

import arena_curve as ac

R_IN, R_OUT = 42.5, 44.5
BAYS = 40
BAY = 2 * math.pi / BAYS
HALF_OPEN, ARCH_R = 2.0, 2.0
# the storeys' arches: (first row of the opening, springing height); a head of radius ARCH_R over it
STOREYS = ((1, 5.0), (8, 11.0), (15, 17.0))
OPEN_TOP = {1: 7, 8: 13, 15: 19}
# rows: the plinth, the bands, the cornice (with the dressed stone's profile), the attic; the top
PLINTH, BANDS, CORNICE, ATTIC, TOP = 1, (7, 13), 19, 20, 21
# rows with floors inside the wall behind it (the ambulatories' ceilings, the top tier)
INNER_FLOORS = (7, 13)
VOUSSOIR = 0.55
PILASTER_W, PILASTER_OUT = 0.65, 3 / 16
N = 16
TOL = 0.06  # how many points a curve stone may get wrong of a cell and still stand in for it

TRAV, DRESSED = 1, 2


def profile_of(row):
    return 3 if row == PLINTH else 1 if row in BANDS else 2 if row == CORNICE else 0


def storey(row):
    for first, spring in STOREYS:
        if first <= row < OPEN_TOP[first]:
            return first, spring
    return None


def solid(px, py, pz):
    """Material at points (arrays, blocks from the middle; py over the ground block's top): 0 air, TRAV, DRESSED."""
    r = np.hypot(px, pz)
    phi = np.arctan2(pz, px)
    k = np.round(phi / BAY)
    d = phi - k * BAY
    u = r * np.sin(d)                      # across the bay's middle line
    kp = np.floor(phi / BAY)               # the pier between bay kp and kp + 1
    up = r * np.sin(phi - (kp + 0.5) * BAY)
    row = np.floor(py).astype(int)
    fy = py - row
    push = np.zeros_like(px)
    for rw, prof in ((PLINTH, 3), (BANDS[0], 1), (BANDS[1], 1), (CORNICE, 2)):
        for y0, y1, p in ac.PROFILES[prof]:
            push = np.where((row == rw) & (fy >= y0) & (fy < y1), p, push)
    pil_rows = ((row >= 2) & (row <= 6)) | ((row >= 8) & (row <= 12)) | ((row >= 14) & (row <= 18))
    pilaster = pil_rows & (np.abs(up) < PILASTER_W) & (r >= R_OUT - 0.01) & (r <= R_OUT + PILASTER_OUT)
    wall = (r >= R_IN) & (r <= R_OUT + push) & (row >= 1) & (row <= ATTIC)
    opening = np.zeros_like(px, dtype=bool)
    ring = np.zeros_like(px, dtype=bool)
    for first, spring in STOREYS:
        top = OPEN_TOP[first]
        inrows = (py >= first) & (py < top)
        head = py >= spring
        hy = py - spring
        o = inrows & (np.abs(u) < HALF_OPEN) & (~head | (u * u + hy * hy < ARCH_R * ARCH_R))
        opening |= o
        rr = np.sqrt(u * u + hy * hy)
        ring |= inrows & head & (rr >= ARCH_R) & (rr < ARCH_R + VOUSSOIR)
    inner = (r < R_IN) & np.isin(row, INNER_FLOORS)
    stone = (wall & ~opening) | pilaster & ~opening
    dressed = stone & (np.isin(row, (PLINTH, CORNICE) + BANDS) | ring | pilaster)
    out = np.where(stone, np.where(dressed, DRESSED, TRAV), 0)
    out = np.where(inner & (out == 0), DRESSED, out)
    return out


def _grid():
    c = (np.arange(N) + 0.5) / N
    return np.meshgrid(c, c, c, indexing="ij")  # x, y, z within a cell


GX, GY, GZ = _grid()


def generic_mask(q, a, f, prof):
    """The points a curve stone of that state fills, in the cell's own frame (x east, z south)."""
    # the model is made facing north (q = 0) and turned clockwise q quarters: a point of the turned cell, turned back
    x, z = GX, GZ
    for _ in range(q):
        x, z = z, 1 - x
    return ac.solid(a, f, prof, x, GY, z)


def classify():
    """Every cell of the quarter: dict (i, row, j) -> ("full", mat) | ("curve", mat, q, a, f, prof) | ("own", key, mats)."""
    cells = {}
    own = {}
    for i in range(0, 46):
        for j in range(0, 46):
            rmin = math.hypot(max(0, i), max(0, j))
            rmax = math.hypot(i + 1, j + 1)
            if rmax < R_IN - 0.5 or rmin > R_OUT + 0.7:
                continue
            for row in range(1, TOP):
                m = solid(i + GX, row + GY, j + GZ)
                if not m.any():
                    continue
                if (m == m.flat[0]).all():
                    cells[(i, row, j)] = ("full", int(m.flat[0]))
                    continue
                mats = set(np.unique(m)) - {0}
                occ = m > 0
                best = None
                if len(mats) == 1:
                    mat = mats.pop()
                    cx, cz = i + 0.5, j + 0.5
                    rc = math.hypot(cx, cz)
                    th = math.atan2(cz, cx)
                    prof = profile_of(row) if mat == DRESSED else 0
                    cands = [(th, R_OUT - rc, prof), (th + math.pi, rc - R_IN, 0)]
                    k = round(th / BAY)
                    t = (-math.sin(k * BAY), math.cos(k * BAY))
                    uc = cx * t[0] + cz * t[1]
                    if uc > 0:   # the jamb at u = +2: stone beyond it, its face looks back toward the opening (-t)
                        cands.append((math.atan2(-t[1], -t[0]), uc - HALF_OPEN, 0))
                    else:
                        cands.append((math.atan2(t[1], t[0]), -uc - HALF_OPEN, 0))
                    for th2, s, pr in cands:
                        q, a, f = ac.quantize(th2, s, pr)
                        if f <= 0 or f >= ac.FILLS:
                            continue
                        g = generic_mask(q, a, f, pr)
                        bad = np.count_nonzero(g != occ) / occ.size
                        if bad <= TOL and (best is None or bad < best[0]):
                            best = (bad, q, a, f, pr, mat)
                if best:
                    _, q, a, f, pr, mat = best
                    cells[(i, row, j)] = ("curve", mat, q, a, f, pr)
                else:
                    key = m.astype(np.uint8).tobytes()
                    own.setdefault(key, m)
                    cells[(i, row, j)] = ("own", key)
    return cells, own


if __name__ == "__main__":
    import time
    t0 = time.time()
    cells, own = classify()
    kinds = {}
    for v in cells.values():
        kinds[v[0]] = kinds.get(v[0], 0) + 1
    print(kinds, "own models", len(own), f"{time.time() - t0:.1f} s")
