"""Pixel helpers and palettes shared by the Rift's concept textures."""
import random

import numpy as np

BRICK = [(33, 22, 28), (43, 30, 37), (53, 37, 45), (64, 45, 53), (78, 57, 64)]
MORTAR = (11, 6, 9)
ROCK = [(14, 11, 14), (22, 18, 22), (30, 25, 30), (40, 33, 38), (52, 43, 47)]
ASH = [(48, 41, 42), (58, 50, 50), (69, 60, 59), (80, 70, 68), (94, 83, 79)]
IRON = [(20, 19, 22), (34, 32, 37), (49, 46, 52), (66, 61, 68), (88, 81, 88)]
BRONZE = [(38, 22, 14), (62, 36, 20), (90, 54, 28), (122, 78, 40), (158, 108, 58)]
BONE = [(92, 80, 74), (116, 102, 92), (140, 125, 112), (162, 146, 130), (184, 168, 150)]


def blank(colour=(0, 0, 0, 0)):
    return np.full((16, 16, 4), colour if len(colour) == 4 else (*colour, 255), np.uint8)


def px(img, x, y, c):
    img[y % 16, x % 16] = (*c, 255)


def grain(rng, ramp, base, spread=0.25):
    i = base + (1 if rng.random() < spread else 0) - (1 if rng.random() < spread else 0)
    return ramp[max(0, min(len(ramp) - 1, i))]


def red(t):
    stops = [(0, (30, 3, 5)), (0.35, (104, 6, 6)), (0.65, (222, 22, 10)), (0.85, (255, 110, 40)), (1, (255, 214, 150))]
    return tuple(int(np.interp(t, [s[0] for s in stops], [s[1][i] for s in stops])) for i in range(3))


def rough(seed, ramp, cells=5, speck=0.05, speck_colour=(46, 14, 18)):
    rng = random.Random(seed)
    g = [[rng.random() for _ in range(cells)] for _ in range(cells)]
    img = blank(ramp[0])
    for y in range(16):
        for x in range(16):
            fx, fy = x * cells / 16, y * cells / 16
            ix, iy, tx, ty = int(fx), int(fy), fx % 1, fy % 1
            a, b = g[iy % cells][ix % cells], g[iy % cells][(ix + 1) % cells]
            c, d = g[(iy + 1) % cells][ix % cells], g[(iy + 1) % cells][(ix + 1) % cells]
            v = (a * (1 - tx) + b * tx) * (1 - ty) + (c * (1 - tx) + d * tx) * ty
            i = int((v - 0.2) * 7.5)
            px(img, x, y, speck_colour if rng.random() < speck else grain(rng, ramp, max(0, min(4, i)), 0.18))
    return img
