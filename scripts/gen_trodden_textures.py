"""Textures for the worldgen roads' own ground (worldgen.Trails, blocks in gen_road_ground.py): Trodden Earth and Trodden
Mud, four faces each. The road picks its earth in long patches; the faces (picked and turned at random per block by the
blockstate) give the texture inside a patch: pebbles pressed in, hoof prints, a root crossing, dry cracks.

Trodden Earth is vanilla coarse dirt pressed flat (its bright grains pulled toward the mean, a shade darker); Trodden Mud
is packed mud the same way. Every mark keeps a pixel clear of the edge, so faces side by side never cut one in half.
Standalone: python scripts/gen_trodden_textures.py (needs the patched jar in build/moddev/artifacts).
"""
import io
import random
import zipfile
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/mechanical/textures/block"
JAR = zipfile.ZipFile(next((ROOT / "build/moddev/artifacts").glob("minecraft-patched-*[0-9].jar")))


def vanilla(name):
    return Image.open(io.BytesIO(JAR.read(f"assets/minecraft/textures/block/{name}.png"))).convert("RGBA")


def lum(c):
    return 0.299 * c[0] + 0.587 * c[1] + 0.114 * c[2]


def mix(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3)) + (255,)


def shade(c, k):
    return tuple(max(0, min(255, int(v * k))) for v in c[:3]) + (255,)


def pressed(src, flatten, dark, warm):
    """The ground pressed hard: grains pulled toward the mean, a shade darker, a touch warmer (never olive)."""
    img = src.copy()
    px = img.load()
    mean = sum(lum(px[x, y]) for x in range(16) for y in range(16)) / 256
    for y in range(16):
        for x in range(16):
            c = px[x, y]
            l = lum(c)
            target = tuple(int(v * mean / max(l, 1)) for v in c[:3])
            c = mix(c, target, flatten)
            px[x, y] = mix(shade(c, dark), warm, 0.12)
    return img


def pebbles(img, rnd, n, stone, size=(2, 3)):
    """Small stones pressed into the ground: lit on top, a dark crescent under, never on the edge or touching."""
    px = img.load()
    taken = set()
    placed = 0
    for _ in range(60):
        if placed == n:
            break
        w, h = rnd.choice([(2, 1), (2, 2), (1, 1), (3, 2)][: size[1]])
        x, y = rnd.randint(1, 14 - w), rnd.randint(1, 13 - h)
        cells = {(x + i, y + j) for i in range(-1, w + 1) for j in range(-1, h + 2)}
        if cells & taken:
            continue
        taken |= cells
        tone = rnd.uniform(0.85, 1.12)
        for i in range(w):
            for j in range(h):
                c = shade(stone, tone * (1.18 if j == 0 and i == 0 else 1.0 if j == 0 else 0.9))
                px[x + i, y + j] = c
            px[x + i, y + h] = shade(px[x + i, y + h], 0.62)  # the shadow it sits in
        placed += 1


def hoof(img, x, y, k=0.72):
    """A horse's hoof print, open at the heel: a dark U, the inside a little pressed down."""
    px = img.load()
    rim = [(0, 1), (0, 2), (1, 0), (2, 0), (3, 1), (3, 2), (0, 3), (3, 3)]
    inner = [(1, 1), (2, 1), (1, 2), (2, 2)]
    for dx, dy in rim:
        px[x + dx, y + dy] = shade(px[x + dx, y + dy], k)
    for dx, dy in inner:
        px[x + dx, y + dy] = shade(px[x + dx, y + dy], 0.88)
    # the lip of earth pushed up behind the toe
    for dx in (1, 2):
        px[x + dx, y - 1] = shade(px[x + dx, y - 1], 1.12)


def root(img, rnd, colour):
    """A root crossing the path, worn smooth on top: one pixel thick, wandering a little, a highlight along its back."""
    px = img.load()
    y = rnd.randint(5, 10)
    for x in range(2, 14):
        if rnd.random() < 0.3:
            y = max(3, min(12, y + rnd.choice((-1, 1))))
        px[x, y] = colour
        px[x, y - 1] = mix(px[x, y - 1], shade(colour, 1.5), 0.45)
        px[x, y + 1] = shade(px[x, y + 1], 0.8)


def cracks(img, rnd, k=0.8):
    """Dry mud cracking into plates: two short faint lines meeting at a corner, the plate's lip a shade lighter."""
    px = img.load()
    nodes = [(rnd.randint(4, 11), rnd.randint(4, 11))]
    for (ax, ay) in nodes:
        for _ in range(3):
            x, y = ax, ay
            dx, dy = rnd.choice([(1, 0), (-1, 0), (0, 1), (0, -1)])
            for _ in range(rnd.randint(3, 5)):
                if not (1 <= x <= 14 and 1 <= y <= 14):
                    break
                px[x, y] = shade(px[x, y], k)
                if 1 <= x + dy <= 14 and 1 <= y + dx <= 14:
                    px[x + dy, y + dx] = shade(px[x + dy, y + dx], 1.06)
                if rnd.random() < 0.35:
                    dx, dy = (dy, dx) if rnd.random() < 0.5 else (-dy, -dx)
                x, y = x + dx, y + dy


def mottle(img, rnd, amount):
    """A soft lighter and darker patch of its own on every face, so no two faces read as one stamped tile."""
    px = img.load()
    blobs = [(rnd.uniform(0, 16), rnd.uniform(0, 16), rnd.uniform(4, 7), rnd.choice((-1, 1))) for _ in range(2)]
    for y in range(16):
        for x in range(16):
            k = 1.0
            for cx, cy, r, sign in blobs:
                d = ((x - cx) ** 2 + (y - cy) ** 2) ** 0.5
                k += sign * amount * max(0.0, 1 - d / r)
            px[x, y] = shade(px[x, y], k)


def earth(seed):
    base = pressed(vanilla("coarse_dirt"), 0.45, 0.94, (120, 84, 56))
    rnd = random.Random(seed)
    faces = [base.copy() for _ in range(4)]
    for f in faces:
        mottle(f, rnd, 0.06)
    pebbles(faces[1], rnd, 3, (128, 122, 114))
    hoof(faces[2], 3, 4, 0.6)
    hoof(faces[2], 9, 9, 0.64)
    root(faces[3], rnd, (78, 54, 34))
    pebbles(faces[3], rnd, 1, (128, 122, 114))
    return faces


def mud(seed):
    base = pressed(vanilla("packed_mud"), 0.15, 0.95, (130, 96, 70))
    rnd = random.Random(seed)
    faces = [base.copy() for _ in range(4)]
    for f in faces:
        mottle(f, rnd, 0.07)
    cracks(faces[1], rnd)
    pebbles(faces[2], rnd, 3, (124, 118, 110), (1, 2))
    hoof(faces[3], 6, 6, 0.7)
    return faces


for name, faces in (("trodden_earth", earth(21)), ("trodden_mud", mud(22))):
    for i, f in enumerate(faces):
        f.save(OUT / f"{name}_{i}.png")
print("ok")
