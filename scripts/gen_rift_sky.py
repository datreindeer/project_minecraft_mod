"""The Rift's sky (client/RiftSky.java), after the Oblivion realms: a burning horizon, two decks of black smoke, a vortex of
cloud turning round the Eye, jagged spires standing round the world, and the Eye itself with its slit pupil.
Run: python scripts/gen_rift_sky.py
"""
import math
from pathlib import Path

import numpy as np
from PIL import Image

OUT = Path(__file__).resolve().parent.parent / "src/main/resources/assets/mechanical/textures/environment/rift"
RNG = np.random.default_rng(1906)


def save(rgba, name):
    OUT.mkdir(parents=True, exist_ok=True)
    Image.fromarray(np.clip(rgba, 0, 255).astype(np.uint8), "RGBA").save(OUT / f"{name}.png")


def noise(x, y, period_x, grid):
    """Value noise over arrays of coordinates; wraps every ``period_x`` cells in x."""
    xi, yi = np.floor(x).astype(int), np.floor(y).astype(int)
    xf, yf = x - xi, y - yi
    u, v = xf * xf * (3 - 2 * xf), yf * yf * (3 - 2 * yf)
    n = grid.shape[0]

    def at(i, j):
        return grid[np.mod(j, n), np.mod(np.mod(i, period_x), n)]

    return (at(xi, yi) * (1 - u) + at(xi + 1, yi) * u) * (1 - v) + (at(xi, yi + 1) * (1 - u) + at(xi + 1, yi + 1) * u) * v


def fbm(u, v, cells_x, cells_y, octaves=5, grid=None):
    """Fractal noise in 0..1, seamless along u (0..1)."""
    grid = RNG.random((256, 256)) if grid is None else grid
    total, amp, norm = 0, 1.0, 0
    for o in range(octaves):
        fx = cells_x << o
        total = total + amp * noise(u * fx, v * (cells_y << o) + o * 17.3, fx, grid)
        norm += amp
        amp *= 0.55
    return total / norm


def ramp(t, stops):
    """Colours along ``stops`` [(t, (r, g, b)), ...]."""
    ts = [s[0] for s in stops]
    return np.stack([np.interp(t, ts, [s[1][c] for s in stops]) for c in range(3)], axis=-1)


def smooth(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def uv(w, h):
    return np.meshgrid((np.arange(w) + 0.5) / w, (np.arange(h) + 0.5) / h)


def dome():
    """The whole sphere: u round the horizon, v from the zenith (0) to under your feet (1). Opaque."""
    u, v = uv(1024, 512)
    warp = fbm(u, v, 6, 4) - 0.5
    horizon = v + warp * 0.06
    col = ramp(horizon, [(0.0, (22, 2, 4)), (0.18, (46, 4, 6)), (0.32, (92, 10, 6)), (0.42, (156, 30, 6)), (0.48, (236, 92, 12)),
                         # under the horizon is only seen past the rim of the Ichor sea: its colour far off, no glow
                         (0.492, (255, 150, 40)), (0.503, (112, 22, 6)), (0.53, (88, 13, 6)), (0.62, (64, 6, 5)), (1.0, (40, 2, 4))])
    # tongues of fire licking up from the horizon
    lick = fbm(u, v * 1.0, 28, 40)
    band = smooth(0.34, 0.49, v) * (1 - smooth(0.49, 0.503, v))
    fire = smooth(0.56, 0.78, lick) * band
    col = col + fire[..., None] * np.array((90, 62, 8))
    # darker banks of ash across the sky
    ash = smooth(0.45, 0.75, fbm(u + warp * 0.08, v, 5, 14))
    col = col * (1 - 0.45 * ash[..., None] * (1 - smooth(0.47, 0.5, v))[..., None])
    save(np.dstack([col, np.full(u.shape, 255)]), "dome")


def clouds(name, cells, cover, top, bottom, dark, lit):
    """A deck of smoke on the dome: black bodies with their undersides lit from the burning ground."""
    u, v = uv(1024, 256)  # drawn between latitudes only, see RiftSky
    grid = RNG.random((256, 256))
    wx = fbm(u, v, cells, 3, 4, grid) - 0.5
    d = fbm(u + wx * 0.16, v + wx * 0.25, cells, 7, 6, grid)
    below = fbm(u + wx * 0.16, v + wx * 0.25 + 0.035, cells, 7, 6, grid)
    a = smooth(cover, cover + 0.2, d) * smooth(top, top + 0.22, v) * (1 - smooth(bottom - 0.22, bottom, v))
    rim = np.clip((d - below) * 9, 0, 1)  # where the cloud thins downward it catches the glow
    col = np.array(dark)[None, None, :] * (1 - rim[..., None]) + np.array(lit)[None, None, :] * rim[..., None]
    save(np.dstack([col, a * 235]), name)


def vortex():
    """Spiral arms of cloud drawn down into the dark round the Eye; turned as a whole in the game."""
    n = 768
    u, v = uv(n, n)
    x, y = u * 2 - 1, v * 2 - 1
    r = np.hypot(x, y)
    a = np.arctan2(y, x) / (2 * math.pi) + 0.5
    twist = a + np.log(r + 0.05) * 0.42
    d = fbm(np.mod(twist, 1), r, 9, 5, 6)
    arms = smooth(0.46, 0.7, d)
    alpha = arms * smooth(0.12, 0.3, r) * (1 - smooth(0.62, 1.0, r))
    heat = 1 - smooth(0.15, 0.62, r)
    edge = smooth(0.46, 0.55, d) * (1 - smooth(0.55, 0.66, d))
    col = ramp(heat, [(0, (20, 3, 4)), (0.55, (52, 6, 5)), (0.85, (130, 24, 6)), (1, (220, 82, 14))])
    col = col + (edge * (0.35 + heat))[..., None] * np.array((150, 52, 8))
    # a black well behind the Eye, so that it stands out of the burning sky
    well = (1 - smooth(0.16, 0.5, r)) * 0.9
    alpha_all = alpha + well * (1 - alpha)
    col = (col * alpha[..., None] + np.array((10, 1, 2)) * (well * (1 - alpha))[..., None]) / np.maximum(alpha_all, 1e-4)[..., None]
    save(np.dstack([col, alpha_all * 255]), "vortex")


def spires():
    """The black land round the horizon: broken mountains and thin horned towers, a few red slits alight in them."""
    w, h = 2048, 256
    u, v = uv(w, h)
    grid = RNG.random((256, 256))
    ridge = fbm(u, np.zeros_like(u), 14, 1, 6, grid)[0]
    heights = (ridge - 0.28) * h * 0.85 + 18
    glow = np.zeros((h, w))
    for _ in range(34):
        cx = int(RNG.integers(0, w))
        tall = float(RNG.uniform(70, 225 if RNG.random() < 0.2 else 150))
        base = float(RNG.uniform(5, 15))
        for dx in range(-int(base) - 14, int(base) + 15):
            i = (cx + dx) % w
            k = abs(dx) / base
            body = tall * (1 - 0.22 * min(1, k)) if k <= 1 else 0
            if base + 2 < abs(dx) <= base + 5:  # two horns reaching off the shoulders
                body = tall * 0.66 + (abs(dx) - base) * 7
            if abs(dx) <= 1:
                body = tall + 22  # the needle
            heights[i] = max(heights[i], body)
        for _ in range(int(RNG.integers(2, 6))):
            y = int(h - RNG.uniform(20, tall * 0.9))
            x = cx + int(RNG.integers(-int(base) // 2, int(base) // 2 + 1))
            glow[max(0, y):y + int(RNG.integers(3, 9)), [(x) % w, (x + 1) % w]] = 1
    solid = (h - v * h) <= heights[None, :]
    col = ramp(v, [(0, (10, 2, 3)), (0.7, (16, 4, 4)), (0.86, (56, 10, 5)), (1, (92, 16, 6))])
    col = np.where(glow[..., None] > 0, np.array((255, 96, 20))[None, None, :], col)
    # the foot melts into the far sea instead of ending in an edge
    save(np.dstack([col, solid * 255 * (1 - smooth(0.82, 1.0, v))]), "spires")


def eye():
    """The Eye: a lidless almond of fire, white-gold at the heart, its edge torn into tongues of flame."""
    w, h = 512, 256
    u, v = uv(w, h)
    x, y = u * 2 - 1, v * 2 - 1
    lid = np.maximum(0, 1 - (x / 0.86) ** 2) ** 0.85 * 0.74
    ang = np.mod(np.arctan2(y, x * 0.55) / (2 * math.pi), 1)
    flame = fbm(ang, np.hypot(x, y * 1.6), 40, 3, 5)
    inside = y / np.maximum(lid, 1e-3)
    d = np.abs(inside)  # 0 on the middle line, 1 on the lid
    body = (1 - smooth(0.92, 1.08, d)) * (lid > 0.02)
    iris = np.hypot(x / 0.62, y / 0.74)
    streak = fbm(np.mod(np.arctan2(y, x) / (2 * math.pi), 1), iris, 90, 4, 4)
    col = ramp(np.clip(iris + (streak - 0.5) * 0.45, 0, 1.4),
               [(0, (255, 246, 190)), (0.3, (255, 208, 70)), (0.62, (255, 118, 8)), (0.9, (206, 36, 0)), (1.15, (104, 8, 0)), (1.4, (50, 2, 0))])
    rim = smooth(0.72, 0.98, d) * body
    col = col * (1 - 0.35 * rim[..., None])
    # flames standing off the lids, longer toward the corners
    off = np.abs(y) - lid
    reach = 0.16 + 0.6 * np.clip(flame - 0.4, 0, 1) * 2.4
    tongue = np.clip(1 - np.maximum(off, 0) / reach, 0, 1) * (1 - body) * (1 - smooth(0.8, 1.0, np.abs(x)))
    tongue = np.clip(tongue * 1.5, 0, 1) * smooth(0.34, 0.56, flame)
    fire = ramp(tongue, [(0, (90, 6, 0)), (0.5, (214, 52, 0)), (1, (255, 170, 30))])
    alpha = body + tongue * (1 - body)
    col = np.where(body[..., None] > 0.5, col, fire)
    save(np.dstack([col, alpha * 255]), "eye")


def pupil():
    """The slit: black, with a thread of ember round it."""
    w, h = 64, 256
    u, v = uv(w, h)
    x, y = u * 2 - 1, v * 2 - 1
    half = np.maximum(0, 1 - y * y) ** 1.1 * 0.62
    d = np.abs(x) / np.maximum(half, 1e-3)
    core = (1 - smooth(0.78, 1.0, d)) * (half > 0.01)
    ember = np.clip(1 - np.abs(d - 1.08) / 0.42, 0, 1) * (half > 0.01) * (1 - core)
    col = np.where(core[..., None] > 0.5, np.array((6, 0, 0))[None, None, :], np.array((255, 150, 24))[None, None, :])
    save(np.dstack([col, (core + ember * 0.85) * 255]), "pupil")


def mist():
    """Wisps of red mist, seamless both ways: laid in sheets over the Ichor sea."""
    n, cells = 256, 5
    u, v = uv(n, n)
    total, amp, norm = 0, 1.0, 0
    for o in range(5):
        c = cells << o
        total = total + amp * noise(u * c, v * c, c, RNG.random((c, c)))  # a grid of the period wraps both ways
        norm += amp
        amp *= 0.55
    d = total / norm
    a = smooth(0.42, 0.78, d)
    col = ramp(a, [(0, (96, 8, 6)), (0.6, (168, 26, 10)), (1, (236, 84, 28))])
    save(np.dstack([col, a * 255]), "mist")


def halo():
    n = 256
    u, v = uv(n, n)
    r = np.hypot(u * 2 - 1, v * 2 - 1)
    a = np.clip(1 - r, 0, 1) ** 1.9
    col = ramp(r, [(0, (255, 150, 30)), (0.45, (210, 50, 4)), (1, (90, 4, 0))])
    save(np.dstack([col, a * 215]), "halo")


if __name__ == "__main__":
    dome()
    clouds("clouds_low", 7, 0.41, 0.28, 1.0, (16, 3, 4), (214, 74, 10))
    clouds("clouds_high", 5, 0.43, 0.0, 0.82, (30, 4, 6), (150, 34, 8))
    vortex()
    spires()
    eye()
    pupil()
    halo()
    mist()
    print("rift sky ok")
