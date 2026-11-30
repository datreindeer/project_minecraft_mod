"""The Large Corrupt Waystones (worldgen/CorruptWaystones.java, people/CorruptWatcher.java, people/RiftWretch.java). Writes:
- textures: the stone's black rock (still), its blood-red core and the crack light on the rock (animated, full bright),
  the corrupt ground (rock with red cracks); the corrupt ring's and the Warden's skins (the Watcher's boxes, painter
  from gen_stone_watchers.py) with their glows; the Rift Wretch's skin and glow
- the monolith: one block model per cell of the 2 x 7 x 2 stone, cut from one shape; blockstates, item model
- client/people/RiftWretchGeometry.java
- the feature mechanical:corrupt_waystone and its biome modifier, the damage type rift_drain, block tags, loot, lang
Run after gen_stone_watchers.py, before gen_block_items.
Run: python scripts/gen_corrupt_waystone.py
"""
import json
import math
import random

from PIL import Image

import gen_stone_watchers as watch
from box_paint import Model, h, java_method, lit, pack, paint, shade, write_java
from gen_stone_watchers import A, D, ROOT, TEX, animated, cuboid, face, save, write
from gen_waystone_textures import LOOKS, clamp, mix, noise

S = "mechanical:"
WIDTH, HEIGHT = 4, 28
PX = WIDTH * 16  # the footprint in pixels
RED, DEEP_RED, HOT = (232, 20, 12), (104, 4, 6), (255, 120, 70)
BLACK = (11, 6, 9)

# the corrupt Watchers wear the Watcher's own cut in black and blood: (base, dark, light, accent, accent2, glow)
CORRUPT_LOOKS = {
    "corrupt": ((52, 32, 36), (16, 9, 12), (86, 52, 56), (0, 0, 0), (0, 0, 0), (226, 24, 16)),
    "warden": ((78, 26, 28), (30, 5, 8), (128, 54, 48), (0, 0, 0), (0, 0, 0), (255, 56, 24)),
}


# ---------------------------------------------------------------- textures

def red(t):
    """0 black-red, 0.5 blood, 1 white-hot."""
    if t < 0.35:
        return clamp(mix(BLACK, DEEP_RED, t / 0.35))
    if t < 0.75:
        return clamp(mix(DEEP_RED, RED, (t - 0.35) / 0.4))
    return clamp(mix(RED, HOT, (t - 0.75) / 0.25))


def black_rock(seed=91):
    """Glassy black stone: broad dark facets, thin pale edges catching the light, a little dried-blood grain."""
    rng = random.Random(seed)
    n1, n2 = noise(seed, 3), noise(seed + 5, 6)
    ramp = [(9, 7, 10), (17, 13, 17), (25, 19, 24), (35, 26, 32), (50, 37, 43)]
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            v = n1[y][x] * 0.65 + n2[y][(x + y // 2) % 16] * 0.35
            i = min(4, max(0, int((v - 0.22) * 8)))
            c = ramp[i]
            if rng.random() < 0.05:
                c = (46, 14, 18)
            img.putpixel((x, y), (*c, 255))
    for _ in range(5):  # chipped edges: a pale line with a black one under it
        x, y = rng.randrange(16), rng.randrange(16)
        for k in range(rng.randrange(3, 6)):
            img.putpixel(((x + k) % 16, (y + k // 2) % 16), (64, 50, 58, 255))
            img.putpixel(((x + k) % 16, (y + k // 2 + 1) % 16), (6, 4, 6, 255))
    return img


def crack_paths(seed, count):
    """Texels of a few jagged cracks across a 16 x 16 face, each with how deep into the crack it is (1 the heart)."""
    rng = random.Random(seed)
    out = {}
    for _ in range(count):
        x, y = rng.randrange(2, 14), 0
        while y < 16:
            out[(x % 16, y)] = 1.0
            if rng.random() < 0.18:  # a side shoot
                dx, bx = rng.choice((-1, 1)), x
                for k in range(1, rng.randrange(2, 5)):
                    bx += dx
                    out.setdefault((bx % 16, (y + k // 2) % 16), 0.7 - 0.1 * k)
            x += rng.choice((-1, 0, 0, 1))
            y += 1
    return out


def crack_frames(seed, count, frames=24):
    """The light in the cracks (cutout): beats like a heart, and a bright knot runs along each."""
    paths = crack_paths(seed, count)
    out = []
    for f in range(frames):
        t = f / frames
        beat = max(math.exp(-((t - 0.12) * 14) ** 2), 0.7 * math.exp(-((t - 0.32) * 14) ** 2))
        im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        for (x, y), depth in paths.items():
            run = max(0.0, math.cos(2 * math.pi * (y / 16 - 2 * t))) ** 6
            im.putpixel((x, y), (*red(min(1.0, 0.28 + 0.26 * depth + 0.3 * beat + 0.28 * run * depth)), 255))
        out.append(im)
    return out


def core_frames(frames=24):
    """The wound inside the stone: black and red slag turning over, with white-hot threads."""
    a, b = noise(3, 4), noise(11, 7)
    out = []
    for f in range(frames):
        t = 2 * math.pi * f / frames
        im = Image.new("RGBA", (16, 16))
        for y in range(16):
            for x in range(16):
                u = a[(y - f * 16 // frames) % 16][x]
                v = b[(y + f * 16 // frames) % 16][(x + int(round(2 * math.sin(t + y / 3)))) % 16]
                ridge = 1.0 - abs(u - v) * 3.2
                value = 0.12 + 0.82 * max(0.0, ridge) ** 3 + 0.12 * v
                im.putpixel((x, y), (*red(min(1.0, value)), 255))
        out.append(im)
    return out


def textures():
    save(black_rock(), TEX / "block/corrupt_waystone_stone.png")
    save(black_rock(207), TEX / "block/corrupt_waystone_stone2.png")
    animated(core_frames(), TEX / "block/corrupt_waystone_core.png", 3)
    for i in range(3):
        animated(crack_frames(20 + i * 17, 2 if i else 1), TEX / f"block/corrupt_waystone_cracks_{i}.png", 2)
    ground = black_rock(133)
    for (x, y), depth in crack_paths(61, 3).items():
        for dx in (-1, 1):  # scorched lips along each crack
            if 0 <= x + dx < 16:
                ground.putpixel((x + dx, y), (46, 12, 14, 255))
        ground.putpixel((x, y), (*red(0.28), 255))
    save(ground, TEX / "block/corrupt_rock.png")
    animated(crack_frames(61, 3), TEX / "block/corrupt_rock_glow.png", 3)


# ---------------------------------------------------------------- the monolith

def shape():
    """The stone as boxes (x0, y0, z0, x1, y1, z1, kind) in pixels over its 64 x 320 x 64 footprint: four leaning slabs
    of black rock, plated with broken ledges, split by a crooked cross of fissures that gapes wider the higher it goes,
    over a burning core, and tearing apart into four great horns at the crown."""
    rng = random.Random(4)
    boxes = []
    mid = PX // 2
    # (to height, outer edge inward from the footprint, half the fissure's width) per band: it barely narrows, so it
    # stands like a tower, while the split in it gapes wider the higher it goes
    tops = (7, 18, 34, 48, 66, 82, 100, 116, 136, 152, 170, 186, 204, 220, 238, 254, 272, 288, 304, 320, 336)
    bands = [(top, 0 if i < 2 else 1 + i * 5 // 20, 1 + (i * 5 + 3) // 20) for i, top in enumerate(tops)]
    wander = {k: mid for k in "nsew"}  # where the fissure runs on each face
    y = 0
    for band, (top, inset, gap) in enumerate(bands):
        for k in wander:
            wander[k] = max(mid - 7, min(mid + 7, wander[k] + rng.choice((-4, -3, -2, 2, 3, 4))))
        for qx in (0, 1):
            for qz in (0, 1):
                ox = max(0, inset + rng.choice((-2, -1, 0, 0, 1, 2)))
                oz = max(0, inset + rng.choice((-2, -1, 0, 0, 1, 2)))
                cut_x = wander["n" if qz == 0 else "s"]
                cut_z = wander["w" if qx == 0 else "e"]
                x0, x1 = (ox, cut_x - gap) if qx == 0 else (cut_x + gap, PX - ox)
                z0, z1 = (oz, cut_z - gap) if qz == 0 else (cut_z + gap, PX - oz)
                kind = "rock2" if (band + qx * 2 + qz) % 3 == 0 else "rock"
                boxes.append((x0, y, z0, x1, top, z1, kind))
                # broken plates standing proud of the two outer faces
                for axis in (0, 1):
                    if rng.random() < 0.6:
                        tall = rng.randrange(4, max(5, top - y))
                        py = y + rng.randrange(0, max(1, top - y - tall + 1))
                        lo, hi = (z0, z1) if axis == 0 else (x0, x1)
                        wide = rng.randrange(6, max(7, hi - lo - 3))
                        at = rng.randrange(lo + 1, max(lo + 2, hi - wide))
                        out = rng.choice((2, 3, 4))
                        other = "rock" if kind == "rock2" else "rock2"
                        if axis == 0:
                            edge = x0 - out if qx == 0 else x1
                            boxes.append((edge, py, at, edge + out, py + tall, min(hi, at + wide), other))
                        else:
                            edge = z0 - out if qz == 0 else z1
                            boxes.append((at, py, edge, min(hi, at + wide), py + tall, edge + out, other))
        boxes.append((inset + 5, y, inset + 5, PX - 5 - inset, top, PX - 5 - inset, "core"))
        y = top
    crown = y
    # the crown: each quarter tears away in its own horn, splaying out as it climbs, a lesser barb beside it
    for (qx, qz), height in zip(((0, 0), (1, 0), (1, 1), (0, 1)), (448, 404, 430, 386)):
        for scale, reach, start_off, drift in ((1.0, height, 8.0, -1.6), (0.55, crown + (height - crown) // 2, 3.0, -3.0)):
            y, width, off, step = crown, int(22 * scale), start_off, 0
            while y < reach:
                top = min(reach, y + (17 if width > 6 else 12))
                x0 = round(off) if qx == 0 else round(PX - off - width)
                z0 = round(off) if qz == 0 else round(PX - off - width)
                boxes.append((x0, y, z0, x0 + width, top, z0 + width, "rock2" if step % 2 else "rock"))
                y = top
                step += 1
                width = max(2, width - 2)
                off += drift if step < 4 else 0.9  # out, then the tips hook back in
    for a, b, lo, hi in ((21, 43, crown, crown + 24), (25, 39, crown + 24, crown + 46), (29, 35, crown + 46, crown + 78)):
        boxes.append((a, lo, a, b, hi, b, "core"))
    # the roots: great splinters thrown up round the foot, spilling past the footprint
    for x0, z0, w, tall in ((-9, 6, 11, 34), (-6, 26, 9, 18), (-10, 46, 12, 44), (8, -9, 10, 26), (30, -7, 9, 40),
                            (50, -10, 11, 22), (62, 10, 11, 46), (64, 31, 8, 20), (61, 49, 12, 32), (45, 63, 10, 42),
                            (22, 64, 9, 22), (4, 62, 11, 36), (-8, -8, 12, 24), (60, -8, 12, 30), (60, 60, 12, 20),
                            (-8, 60, 12, 28)):
        for part, (lo, hi) in enumerate(((0, tall // 2), (tall // 2, tall * 5 // 6), (tall * 5 // 6, tall + 5))):
            s = part * 2
            boxes.append((x0 + s, lo, z0 + s, x0 + w - s, hi, z0 + w - s, "rock" if part != 1 else "rock2"))
    return boxes


def cells():
    """The boxes cut up by the blocks they stand in: {(cx, cy, cz): [(from, to, kind)]} in each block's own pixels.
    What overhangs the footprint stays with the edge block."""
    out = {(x, y, z): [] for x in range(WIDTH) for y in range(HEIGHT) for z in range(WIDTH)}
    for x0, y0, z0, x1, y1, z1, kind in shape():
        for (cx, cy, cz), els in out.items():
            def reach(c, side):
                if side == 0:
                    return -16 if c == 0 else 16 * c
                return 16 * c + 32 if c == WIDTH - 1 else 16 * c + 16
            lo = [reach(cx, 0), 16 * cy, reach(cz, 0)]
            hi = [reach(cx, 1), 16 * cy + 16, reach(cz, 1)]
            a = [max(p, q) for p, q in zip((x0, y0, z0), lo)]
            b = [min(p, q) for p, q in zip((x1, y1, z1), hi)]
            if all(p < q for p, q in zip(a, b)):
                origin = (16 * cx, 16 * cy, 16 * cz)
                els.append(([p - o for p, o in zip(a, origin)], [p - o for p, o in zip(b, origin)], kind))
    return out


def cell_elements(boxes, cell):
    """One block's share of the stone; the crack light lies a hair outside faces that look away from the stone's middle."""
    els = []
    for i, (a, b, kind) in enumerate(boxes):
        if kind == "core":
            els.append(cuboid(a, b, "#core", True))
            continue
        els.append(cuboid(a, b, "#" + kind))
        pick = random.Random(cell[0] * 7919 + cell[1] * 131 + cell[2] * 17 + i)
        if b[0] - a[0] >= 5 and b[1] - a[1] >= 5 and pick.random() < 0.5:
            tex = f"#crack{pick.randrange(3)}"
            sides = []
            if cell[2] == 0:
                sides.append(("north", [a[0], a[1], a[2] - 0.03], [b[0], b[1], a[2] - 0.03]))
            if cell[2] == WIDTH - 1:
                sides.append(("south", [a[0], a[1], b[2] + 0.03], [b[0], b[1], b[2] + 0.03]))
            if cell[0] == 0:
                sides.append(("west", [a[0] - 0.03, a[1], a[2]], [a[0] - 0.03, b[1], b[2]]))
            if cell[0] == WIDTH - 1:
                sides.append(("east", [b[0] + 0.03, a[1], a[2]], [b[0] + 0.03, b[1], b[2]]))
            for name, frm, to in sides:
                if all(-16 <= v <= 32 for v in frm + to):
                    els.append({"from": frm, "to": to, "light_emission": 15, "shade": False, "faces": {name: face(tex)}})
    return els


def fit_uv(els):
    """Vanilla's automatic UVs, slid back inside the texture: a box past its block's edge would read outside it."""
    for e in els:
        (x0, y0, z0), (x1, y1, z1) = e["from"], e["to"]
        auto = {"north": (16 - x1, 16 - y1, 16 - x0, 16 - y0), "south": (x0, 16 - y1, x1, 16 - y0),
                "west": (z0, 16 - y1, z1, 16 - y0), "east": (16 - z1, 16 - y1, 16 - z0, 16 - y0),
                "up": (x0, z0, x1, z1), "down": (x0, 16 - z1, x1, 16 - z0)}
        for name, f in e["faces"].items():
            u0, v0, u1, v1 = auto[name]
            w, hh = min(16, u1 - u0), min(16, v1 - v0)
            u, v = min(max(u0 % 16, 0), 16 - w), min(max(v0 % 16, 0), 16 - hh)
            f["uv"] = [round(a, 3) for a in (u, v, u + w, v + hh)]
    return els


def stone_textures():
    t = f"{S}block/corrupt_waystone_"
    return {"particle": t + "stone", "rock": t + "stone", "rock2": t + "stone2", "core": t + "core", **{f"crack{i}": f"{t}cracks_{i}" for i in range(3)}}


def block_models():
    variants = {}
    for (cx, cy, cz), boxes in cells().items():
        name = f"corrupt_waystone_{cx}_{cy}_{cz}"
        write(A / f"models/block/{name}.json", {"parent": "minecraft:block/block", "textures": stone_textures(),
                                                 "elements": fit_uv(cell_elements(boxes, (cx, cy, cz)))})
        variants[f"cx={cx},cy={cy},cz={cz}"] = {"model": f"{S}block/{name}"}
    write(A / "blockstates/corrupt_waystone.json", {"variants": variants})
    # the item: the whole stone, shrunk to fit a block model's space
    els = []
    for x0, y0, z0, x1, y1, z1, kind in shape():
        frm = [8 + (x0 - PX / 2) * 0.07, y0 * 0.07 - 8, 8 + (z0 - PX / 2) * 0.07]
        to = [8 + (x1 - PX / 2) * 0.07, y1 * 0.07 - 8, 8 + (z1 - PX / 2) * 0.07]
        els.append(cuboid([round(v, 2) for v in frm], [round(v, 2) for v in to], "#" + kind, kind == "core"))
    write(A / "models/item/corrupt_waystone.json", {
        "parent": "minecraft:block/block", "textures": stone_textures(), "elements": fit_uv(els),
        "display": {"gui": {"rotation": [30, 225, 0], "scale": [0.46, 0.46, 0.46], "translation": [0, 0.5, 0]},
                    "ground": {"translation": [0, 4, 0], "scale": [0.25, 0.25, 0.25]},
                    "fixed": {"scale": [0.45, 0.45, 0.45]},
                    "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 1, 0], "scale": [0.25, 0.25, 0.25]},
                    "firstperson_righthand": {"rotation": [0, 45, 0], "scale": [0.25, 0.25, 0.25]}}})
    write(A / "items/corrupt_waystone.json", {"model": {"type": "minecraft:model", "model": f"{S}item/corrupt_waystone"}})

    ground = cuboid([0, 0, 0], [16, 16, 16], "#rock")
    for name, f in ground["faces"].items():
        f["cullface"] = name
    shine = {"from": [0, 16.02, 0], "to": [16, 16.02, 16], "light_emission": 15, "shade": False, "faces": {"up": face("#glow")}}
    write(A / "models/block/corrupt_rock.json", {"parent": "minecraft:block/block", "textures": {
        "particle": f"{S}block/corrupt_rock", "rock": f"{S}block/corrupt_rock", "glow": f"{S}block/corrupt_rock_glow"},
        "elements": [ground, shine]})
    write(A / "blockstates/corrupt_rock.json", {"variants": {"": {"model": f"{S}block/corrupt_rock"}}})
    write(A / "items/corrupt_rock.json", {"model": {"type": "minecraft:model", "model": f"{S}block/corrupt_rock"}})
    write(D / "mechanical/loot_table/blocks/corrupt_rock.json", {"type": "minecraft:block", "pools": [{
        "rolls": 1, "entries": [{"type": "minecraft:item", "name": S + "corrupt_rock"}],
        "condition": {"type": "minecraft:survives_explosion"}}]})


# ---------------------------------------------------------------- the platform

SEAM, EDGE, FLAG = (7, 5, 7), (62, 46, 54), [(22, 17, 21), (28, 21, 26), (35, 27, 32)]
FRAMES = 24


def pulse(f, phase=0.0):
    return 0.5 + 0.5 * math.sin(2 * math.pi * (f / FRAMES + phase))


def flagstone(seed):
    """Dressed black flags, four to the block, bevelled: light on the upper edges, shadow under."""
    rng = random.Random(seed)
    img = Image.new("RGBA", (16, 16))
    tone = [rng.choice(FLAG) for _ in range(4)]
    for y in range(16):
        for x in range(16):
            i, j = x % 8, y % 8
            c = tone[(x // 8) + 2 * (y // 8)]
            if i == 7 or j == 7:
                c = SEAM
            elif i == 0 or j == 0:
                c = EDGE
            elif i == 6 or j == 6:
                c = (15, 11, 14)
            elif rng.random() < 0.12:
                c = shade(c, rng.choice((0.8, 1.25)))
            img.putpixel((x, y), (*c, 255))
    return img


def inlay_frames(pixels, phase=0.0, low=0.2, high=0.62):
    """Glowing pixels {(x, y): weight} breathing, a bright knot running along them."""
    out = []
    for f in range(FRAMES):
        im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        for (x, y), weight in pixels.items():
            run = max(0.0, math.cos(2 * math.pi * ((x + y) / 24 - 2 * f / FRAMES))) ** 8
            im.putpixel((x, y), (*red(min(1.0, (low + (high - low) * pulse(f, phase)) * weight + 0.3 * run * weight)), 255))
        out.append(im)
    return out


# eight runes on a 10 x 10 field
BIG_RUNES = [
    ["....##....", "...#..#...", "..#.##.#..", ".#..##..#.", "#...##...#", "....##....", "...####...", "..#.##.#..", ".#..##..#.", "....##...."],
    ["##......##", ".##....##.", "..##..##..", "...####...", "....##....", "...####...", "..##..##..", ".##.##.##.", "##..##..##", "....##...."],
    ["....##....", "..######..", ".##....##.", ".#..##..#.", "##.####.##", "##.####.##", ".#..##..#.", ".##....##.", "..######..", "....##...."],
    [".#......#.", ".##....##.", ".#.#..#.#.", ".#..##..#.", ".#..##..#.", ".#.#..#.#.", ".##....##.", ".#......#.", "..#....#..", "...####..."]]


def rune_pixels(k, offset=3):
    return {(x + offset, y + offset): 1.0 for y, row in enumerate(BIG_RUNES[k]) for x, ch in enumerate(row) if ch == "#"}


def chiselled(seed):
    """A carved block: a raised frame and a sunk field for its rune."""
    img = flagstone(seed)
    for y in range(16):
        for x in range(16):
            ring = max(abs(x - 7.5), abs(y - 7.5))
            if ring > 6.9:
                img.putpixel((x, y), (*SEAM, 255))
            elif ring > 5.9:
                img.putpixel((x, y), (*(EDGE if x + y < 15 else (18, 13, 16)), 255))
            else:
                img.putpixel((x, y), (*shade(FLAG[1], 0.82 + 0.3 * h(x, y, seed)), 255))
    for (x, y) in rune_pixels(seed % 4):
        img.putpixel((x, y), (52, 8, 12, 255))
    return img


def step_side(seed):
    img = flagstone(seed)
    for x in range(16):
        for y, c in ((8, EDGE), (9, FLAG[2]), (15, SEAM)):
            img.putpixel((x, y), (*c, 255))
        for y in range(10, 15):
            img.putpixel((x, y), (*shade(FLAG[0], 0.8 + 0.4 * h(x, y, seed)), 255))
    return img


STEP_GLYPHS = {(x, y): 1.0 for x, y in ((1, 11), (2, 12), (3, 13), (3, 11), (1, 13), (6, 11), (6, 12), (6, 13), (7, 12), (8, 11),
                                       (11, 11), (12, 12), (13, 11), (12, 13), (12, 11))}


def obelisk_side():
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            c = shade(FLAG[1], 0.8 + 0.35 * h(x, y, 41))
            if x in (3, 12):
                c = EDGE if x == 3 else SEAM
            if 6 <= x <= 9:
                c = (14, 6, 9)
            if y == 15:
                c = SEAM
            img.putpixel((x, y), (*c, 255))
    return img


def climbing_frames():
    """The groove up an obelisk: runes of light that climb."""
    shape_ = {(7, 1): 1, (8, 1): 1, (6, 2): .8, (9, 2): .8, (7, 3): 1, (8, 4): 1, (7, 5): 1, (7, 6): .7, (8, 6): .7,
              (6, 9): 1, (7, 10): 1, (8, 10): 1, (9, 9): 1, (7, 11): .8, (8, 12): .8, (7, 13): 1, (8, 13): 1}
    out = []
    for f in range(16):
        im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        for (x, y), w in shape_.items():
            climb = max(0.0, math.cos(2 * math.pi * (y / 16 + f / 16))) ** 4
            im.putpixel((x, y), (*red(min(1.0, w * (0.32 + 0.6 * climb))), 255))
        out.append(im)
    return out


def platform_textures():
    t = TEX / "block"
    save(flagstone(5), t / "corrupt_tile.png")
    animated(inlay_frames({(7, 7): 1.0, (6, 7): .6, (8, 7): .6, (7, 6): .6, (7, 8): .6}), t / "corrupt_tile_glow.png", 3)
    for k in range(4):
        save(chiselled(40 + k), t / f"corrupt_rune_{k}.png")
        animated(inlay_frames(rune_pixels(k), k / 4, 0.38, 0.82), t / f"corrupt_rune_glow_{k}.png", 3)
    save(step_side(12), t / "corrupt_step_side.png")
    animated(inlay_frames(STEP_GLYPHS, 0.0, 0.3, 0.75), t / "corrupt_step_glow.png", 3)
    save(obelisk_side(), t / "corrupt_obelisk_side.png")
    animated(climbing_frames(), t / "corrupt_obelisk_glow.png", 2)


# ---------------------------------------------------------------- the great circles (drawn by client.CorruptClient)

def circle_art(size, rings, star=None, glyph_ring=None, nodes=0):
    """Pixel-art ritual circle, white-hot lines on nothing; radii are shares of the half-size."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    c = (size - 1) / 2

    def put(x, y, t):
        x, y = int(round(x)), int(round(y))
        if 0 <= x < size and 0 <= y < size:
            img.putpixel((x, y), (*red(t), 255))

    for radius, thick, t in rings:
        r = radius * c
        for a in range(int(2 * math.pi * r * 2)):
            for k in range(thick):
                ang = a / (r * 2)
                put(c + math.cos(ang) * (r - k), c + math.sin(ang) * (r - k), t - 0.12 * k)

    def line(p, q, t):
        steps = int(max(abs(p[0] - q[0]), abs(p[1] - q[1]))) + 1
        for s in range(steps + 1):
            x, y = p[0] + (q[0] - p[0]) * s / steps, p[1] + (q[1] - p[1]) * s / steps
            put(x, y, t)
            put(x + 1, y, t - 0.2)

    if star:
        points, skip, radius, t = star
        at = [(c + math.cos(2 * math.pi * i / points) * radius * c, c + math.sin(2 * math.pi * i / points) * radius * c) for i in range(points)]
        for i in range(points):
            line(at[i], at[(i + skip) % points], t)
        for i in range(nodes):
            x, y = at[i % points]
            for a in range(64):
                for rr, tt in ((9, 0.72), (4, 0.9)):
                    put(x + math.cos(a / 10.2) * rr, y + math.sin(a / 10.2) * rr, tt)
    if glyph_ring:
        radius, count, px = glyph_ring
        for i in range(count):
            ang = 2 * math.pi * i / count
            rows = BIG_RUNES[(i * 3) % 4]
            for gy, row in enumerate(rows):
                for gx, ch in enumerate(row):
                    if ch != "#":
                        continue
                    for sx in range(px * 2):
                        for sy in range(px * 2):
                            lx, ly = (gx - 5) * px + sx / 2, (gy - 5) * px + sy / 2
                            r = radius * c - ly
                            put(c + math.cos(ang) * r - math.sin(ang) * lx, c + math.sin(ang) * r + math.cos(ang) * lx, 0.66)
    return img


def circles():
    save(circle_art(416, [(1.0, 3, 0.7), (0.975, 1, 0.45), (0.855, 2, 0.62), (0.46, 2, 0.55)],
                    star=(8, 3, 0.85, 0.5), glyph_ring=(0.915, 36, 2)), TEX / "entity/corrupt_circle_outer.png")
    save(circle_art(288, [(1.0, 2, 0.68), (0.8, 1, 0.5), (0.34, 2, 0.6)],
                    star=(7, 3, 0.8, 0.58), glyph_ring=(0.9, 24, 2), nodes=7), TEX / "entity/corrupt_circle_inner.png")
    save(circle_art(160, [(1.0, 2, 0.72), (0.76, 2, 0.6)], glyph_ring=(0.88, 20, 1)), TEX / "entity/corrupt_circle_band.png")


def lit_layer(frm, to, side, tex, uv=None):
    return {"from": frm, "to": to, "light_emission": 15, "shade": False, "faces": {side: face(tex, uv)}}


def block_item(name, model):
    write(A / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"{S}block/{model}"}})


def platform_models():
    t = f"{S}block/corrupt_"

    def model(name, textures, elements):
        write(A / f"models/block/{name}.json", {"parent": "minecraft:block/block",
                                                 "textures": {k: v if ":" in v else t + v for k, v in textures.items()}, "elements": elements})

    def full(tex, top=None):
        e = cuboid([0, 0, 0], [16, 16, 16], tex)
        for name, f in e["faces"].items():
            f["cullface"] = name
        if top:
            e["faces"]["up"]["texture"] = top
        return e

    over = lambda y: lit_layer([0, y, 0], [16, y, 16], "up", "#glow", [0, 0, 16, 16])
    model("corrupt_tile", {"particle": "tile", "side": "tile", "glow": "tile_glow"}, [full("#side"), over(16.02)])
    write(A / "blockstates/corrupt_tile.json", {"variants": {"": [{"model": f"{t}tile", "y": y} for y in (0, 90, 180, 270)]}})
    for k in range(4):
        model(f"corrupt_rune_{k}", {"particle": "tile", "side": "tile", "top": f"rune_{k}", "glow": f"rune_glow_{k}"},
              [full("#side", "#top"), over(16.02)])
    write(A / "blockstates/corrupt_rune.json", {"variants": {"": [{"model": f"{t}rune_{k}"} for k in range(4)]}})
    slab = {"from": [0, 0, 0], "to": [16, 8, 16], "faces": {
        "up": face("#top", [0, 0, 16, 16]), "down": {**face("#top", [0, 0, 16, 16]), "cullface": "down"},
        **{n: face("#side", [0, 8, 16, 16]) for n in ("north", "south", "east", "west")}}}
    model("corrupt_step", {"particle": "tile", "top": "tile", "side": "step_side", "glow": "step_glow"},
          [slab, lit_layer([0, 0, -0.02], [16, 8, -0.02], "north", "#glow", [0, 8, 16, 16])])
    write(A / "blockstates/corrupt_step.json", {"variants": {
        f"facing={d}": {"model": f"{t}step", **({"y": y} if y else {})} for d, y in
        (("north", 0), ("east", 90), ("south", 180), ("west", 270))}})
    shaft = {"from": [3, 0, 3], "to": [13, 16, 13], "faces": {
        **{n: face("#side", [3, 0, 13, 16]) for n in ("north", "south", "east", "west")},
        "up": face("#side", [3, 3, 13, 13]), "down": face("#side", [3, 3, 13, 13])}}
    model("corrupt_obelisk", {"particle": "obelisk_side", "side": "obelisk_side", "glow": "obelisk_glow", "cap": "tile"},
          [shaft, cuboid([2, 0, 2], [14, 2, 14], "#cap"),
           lit_layer([3, 0, 2.98], [13, 16, 2.98], "north", "#glow", [3, 0, 13, 16]),
           lit_layer([3, 0, 13.02], [13, 16, 13.02], "south", "#glow", [3, 0, 13, 16]),
           lit_layer([2.98, 0, 3], [2.98, 16, 13], "west", "#glow", [3, 0, 13, 16]),
           lit_layer([13.02, 0, 3], [13.02, 16, 13], "east", "#glow", [3, 0, 13, 16])])
    write(A / "blockstates/corrupt_obelisk.json", {"variants": {"": {"model": f"{t}obelisk"}}})
    turn = {"origin": [8, 14, 8], "axis": "y", "angle": 45}
    els = [cuboid([2, 0, 2], [14, 3, 14], "#cap"), cuboid([4, 3, 4], [12, 4, 12], "#cap")]
    for x, z in ((2, 2), (12, 2), (2, 12), (12, 12)):  # four black claws curling round the crystal
        els.append(cuboid([x, 3, z], [x + 2, 11, z + 2], "#claw"))
        els.append(cuboid([x + (1 if x < 8 else -1), 11, z + (1 if z < 8 else -1)],
                          [x + (3 if x < 8 else 1), 15, z + (3 if z < 8 else 1)], "#claw"))
    for frm, to in (([5, 9, 5], [11, 21, 11]), ([6.5, 21, 6.5], [9.5, 25, 9.5]), ([6.5, 5, 6.5], [9.5, 9, 9.5])):
        e = cuboid(frm, to, "#crystal", True, rotation=turn)
        for f in e["faces"].values():
            f["uv"] = [2, 2, 14, 14]
        els.append(e)
    model("corrupt_crystal", {"particle": "tile", "cap": "tile", "claw": "waystone_stone2", "crystal": "waystone_core"}, els)
    write(A / "blockstates/corrupt_crystal.json", {"variants": {"": {"model": f"{t}crystal"}}})
    block_item("corrupt_tile", "corrupt_tile")
    block_item("corrupt_rune", "corrupt_rune_0")
    block_item("corrupt_step", "corrupt_step")
    block_item("corrupt_obelisk", "corrupt_obelisk")
    block_item("corrupt_crystal", "corrupt_crystal")


# ---------------------------------------------------------------- the corrupt Watchers

IRON = [(30, 26, 30), (52, 44, 50), (74, 62, 68), (98, 82, 88)]
BONE = [(112, 96, 84), (158, 142, 124), (196, 182, 160), (224, 212, 190)]


def ring_skin():
    """The ring wears the Watcher's own boxes and plain dark iron: gold is the Warden's alone."""
    LOOKS["corrupt"] = CORRUPT_LOOKS["corrupt"]  # the Watcher's painter reads its colours here
    gold, watch.GOLD = watch.GOLD, IRON
    skin, glow_only = watch.painter("corrupt")
    for suffix, colour in (("", skin), ("_glow", glow_only)):
        m = watch.build_model(colour)
        uv = pack(m.parts, 128, 128)  # the same boxes pack the same way as StoneWatcherGeometry's
        save(paint(m.parts, uv, m.size), TEX / f"entity/stone_watcher/corrupt{suffix}.png")
    watch.GOLD = gold
    del LOOKS["corrupt"]


def warden_material(m, q):
    """(rgb or None, lit) for what only the Warden wears, or None for the Watcher's own materials."""
    g = h(q.tx, q.ty, 9)
    side = q.face not in ("top", "bottom")
    if m in ("cape", "capeend"):
        c = shade((62, 8, 14) if q.face == "front" else (28, 10, 14), 0.82 + 0.3 * g - (0.14 if q.i % 3 == 0 else 0))
        if not side:
            return c, False
        if m == "capeend":
            torn = q.fh - 1 - (q.i * 5 + q.i // 3) % 5
            if q.j > torn:
                return None, False
            if q.j == torn:
                return red(0.5), True  # the tatters smoulder
        if q.face == "back":
            mid = abs(q.i - (q.fw - 1) / 2)
            if mid > q.fw / 2 - 1.6:
                return watch.GOLD[2 if q.j % 3 else 1], False
            col, row = int(q.i - (q.fw - 3) // 2), q.j % 5
            if 0 <= col < 3 and row > 0 and watch.GLYPHS[(q.j // 5 + (m == "capeend") * 3) % 8][row - 1][col] == "#":
                return red(0.66 + 0.2 * g), True
        return c, False
    if m == "antler":
        return shade((38, 20, 24), 0.85 + 0.35 * g), False
    if m == "tip":
        return red(0.72 + 0.28 * g), True
    if m == "bone":
        return shade(BONE[2], 0.88 + 0.22 * g), False
    if m == "mask":  # a bone half-mask over the mouth: a row of long teeth cut in it
        if q.face == "front" and q.j >= 1 and q.i % 2 == 1:
            return (30, 8, 10), False
        return shade(BONE[3 if q.j == 0 else 1], 0.9 + 0.2 * g), False
    if m == "plate":
        if side and q.j == 0:
            return watch.GOLD[3], False
        if q.face == "front" and q.j == 2 and q.i % 2 == 1:
            return red(0.7), True
        return shade((46, 18, 22), 0.85 + 0.3 * g), False
    if m == "heart":
        return red(min(1.0, 0.55 + 0.4 * g + (0.2 if q.i == q.fw // 2 else 0))), True
    return None


def warden_model(colour):
    m = watch.build_model(colour)
    m.size = (128, 192)

    def mirrored(sx, x, w):
        return x if sx > 0 else -x - w

    # a great rack of black antlers, burning at the tips
    for sx in (-1, 1):
        for x, y, w, hh in ((5, -13, 3, 2), (7, -17, 2, 4), (8, -22, 2, 5), (10, -26, 1, 4), (10, -18, 3, 1), (12, -22, 1, 4),
                            (6, -21, 1, 4), (7, -17, 1, 1)):
            m.box("head", "antler", mirrored(sx, x, w), y, 0, w, hh, 1)
        for x, y in ((10, -28), (12, -24), (6, -23)):
            m.box("head", "tip", mirrored(sx, x, 1), y, 0, 1, 2, 1)
    m.box("head", "mask", -3, -3, -4.5, 6, 3, 1)
    m.box("head", "bone", -4, -8, -5, 8, 1, 1)
    for x, tall in ((-3, 2), (-0.5, 3), (2, 2)):
        m.box("head", "bone", x, -8 - tall, -5, 1, tall, 1)
    # the crystal over his brow
    m.part("diadem", "head", (0, -17, 0), (0, 0.785, 0))
    m.box("diadem", "heart", -1.5, -2, -1.5, 3, 4, 3)
    m.box("diadem", "tip", -0.5, -4, -0.5, 1, 2, 1)
    m.box("diadem", "tip", -0.5, 2, -0.5, 1, 2, 1)
    # shoulder plates with bone spikes
    for sx in (-1, 1):
        m.box("body", "plate", mirrored(sx, 5, 5), -3, -4, 5, 3, 8)
        m.box("body", "plate", mirrored(sx, 8, 3), -1, -3, 3, 3, 6)
        for x, y, z, tall in ((7, -7, -2, 4), (9, -9, 1, 6)):
            m.box("body", "bone", mirrored(sx, x, 1), y, z, 1, tall, 1)
    # the long cape, in three hanging lengths
    m.part("cape", "body", (0, -1, 4.6), (0.1, 0, 0))
    m.box("cape", "cape", -7, 0, 0, 14, 8, 1)
    m.part("cape_mid", "cape", (0, 8, 0), (0.07, 0, 0))
    m.box("cape_mid", "cape", -8, 0, 0, 16, 8, 1)
    m.part("cape_end", "cape_mid", (0, 8, 0), (0.07, 0, 0))
    m.box("cape_end", "capeend", -9, 0, 0.5, 18, 10, 0)
    # a heart torn from the stone, beating before his chest
    m.part("heart", "hover", (0, 4, -8))
    m.box("heart", "heart", -1.5, -2, -1, 3, 4, 2)
    m.box("heart", "heart", -0.5, -3, -0.5, 1, 1, 1)
    m.box("heart", "heart", -0.5, 2, -0.5, 1, 1, 1)
    # a second, greater ring of broken blades behind the first, turning against it
    m.part("crown_ring", "hover", (0, -6, 8))
    for i in range(10):
        m.part(f"blade{i}", "crown_ring", (0, 0, 0), (0, 0, i / 10 * 2 * math.pi + 0.31))
        long = 7 if i % 2 == 0 else 4
        m.box(f"blade{i}", "antler", -1, -17 - long, -0.5, 2, long, 1)
        m.box(f"blade{i}", "tip", -0.5, -19 - long, -0.5, 1, 2, 1)
        m.box(f"blade{i}", "tip", -2, -17, -0.5, 4, 1, 1)
    return m


def watchers():
    ring_skin()
    LOOKS["warden"] = CORRUPT_LOOKS["warden"]
    base_skin, base_glow = watch.painter("warden")

    def skin(m, q):
        own = warden_material(m, q)
        if own is None:
            return base_skin(m, q)
        return None if own[0] is None else lit(own[0], q, -24.0, 24.0)

    def glow_only(m, q):
        own = warden_material(m, q)
        if own is None:
            return base_glow(m, q)
        return tuple(own[0]) if own[0] is not None and own[1] else None

    uv = None
    for suffix, colour in (("", skin), ("_glow", glow_only)):
        m = warden_model(colour)
        if uv is None:
            uv = pack(m.parts, *m.size)
            write_java(ROOT / "src/main/java/com/mechanical/client/people/WardenGeometry.java", "com.mechanical.client.people",
                       "WardenGeometry", "scripts/gen_corrupt_waystone.py", [java_method("warden", m.parts, uv, m.size)])
        save(paint(m.parts, uv, m.size), TEX / f"entity/stone_watcher/warden{suffix}.png")
    del LOOKS["warden"]


# ---------------------------------------------------------------- the Rift Wretch

def wretch_material(m, q):
    """(rgb or None, lit)."""
    g = h(q.tx, q.ty, 5)
    hide = shade((38, 24, 30), 0.82 + 0.36 * g)
    if m == "torso":
        if q.face == "front":  # ribs over the burning inside
            mid = (q.fw - 1) / 2
            if q.j in (1, 3, 5) and 0.4 < abs(q.i - mid) < 2.6:
                return red(0.62 + 0.3 * g), True
            if abs(q.i - mid) < 0.6 and 0 < q.j < 6:
                return red(0.9), True
        if q.face == "back" and q.i in (q.fw // 2 - 1, q.fw // 2) and q.j % 2 == 0:
            return (74, 54, 58), False  # the spine
        return hide, False
    if m == "head":
        if q.face == "front":
            if q.j == 1 and q.i in (0, 1, q.fw - 2, q.fw - 1):
                return red(1.0 if q.i in (1, q.fw - 2) else 0.8), True
            if q.j == q.fh - 1:
                return (208, 194, 170) if q.i % 2 == 0 else (26, 6, 8), False  # upper teeth
        return hide, False
    if m == "jaw":
        if q.face == "top":
            return red(0.45 + 0.3 * g), True
        if q.face == "front" and q.j == 0:
            return (208, 194, 170) if q.i % 2 else (60, 20, 22), False
        return shade(hide, 0.85), False
    if m == "horn":
        return shade((92, 76, 74), 1.15 - 0.09 * q.j + 0.1 * g), False
    if m == "limb":
        return shade(hide, 0.9 if q.j % 3 else 1.15), False
    if m == "claw":
        return shade((150, 128, 112), 0.8 + 0.3 * g), False
    if m == "bone":
        return shade((70, 40, 44), 0.85 + 0.3 * g), False
    if m in ("web", "webtip"):  # the membrane: ragged lower edge, veins of red light
        far = q.i if m == "webtip" else 0
        edge = q.fh - 1 - (1, 0, 2, 3, 1, 0, 2, 1, 3, 0)[(q.i + (3 if m == "webtip" else 0)) % 10] - far // 2
        if q.j > edge or (q.j == 3 and q.i % 7 == 5):
            return None, False
        if q.i % 4 == 1 and q.j < edge - 1:
            return red(0.42 + 0.18 * g), True
        return shade((58, 10, 16), 0.75 + 0.4 * g - (0.2 if q.j == edge else 0)), False
    raise KeyError(m)


def wretch_model(colour):
    m = Model("wretch", (64, 64), 1, colour)
    m.part("torso", None, (0, 16, 0))
    m.box("torso", "torso", -2.5, -4, -1.5, 5, 7, 3)
    m.box("torso", "torso", -1.5, 3, -1, 3, 2, 2)
    m.part("head", "torso", (0, -4, -0.5))
    m.box("head", "head", -2.5, -4, -2.5, 5, 4, 4)
    for x in (-3, 2):
        m.box("head", "horn", x, -7, -0.5, 1, 4, 1)
        m.box("head", "horn", x, -8, 0.5, 1, 2, 1)
    m.part("jaw", "head", (0, 0, 0))
    m.box("jaw", "jaw", -2, 0, -2.5, 4, 1, 3)
    for side, sx in (("right", -1), ("left", 1)):
        m.part(f"{side}_wing", "torso", (2 * sx, -3, 1.5), (0, 0, 0.12 * sx))
        m.box(f"{side}_wing", "bone", 0 if sx > 0 else -8, -1, -0.5, 8, 1, 1)
        m.box(f"{side}_wing", "web", 0 if sx > 0 else -8, 0, 0, 8, 8, 0)
        m.part(f"{side}_tip", f"{side}_wing", (8 * sx, -0.5, 0), (0, 0, -0.25 * sx))
        m.box(f"{side}_tip", "bone", 0 if sx > 0 else -7, -0.5, -0.5, 7, 1, 1)
        m.box(f"{side}_tip", "claw", 6 * sx if sx > 0 else -7, -2.5, -0.5, 1, 2, 1)
        m.box(f"{side}_tip", "webtip", 0 if sx > 0 else -7, 0.5, 0, 7, 7, 0)
        m.part(f"{side}_arm", "torso", (3 * sx, -2.5, 0))
        m.box(f"{side}_arm", "limb", -0.5, 0, -0.5, 1, 6, 1)
        m.box(f"{side}_arm", "claw", -1, 6, -1, 2, 2, 1)
        m.part(f"{side}_leg", "torso", (1.5 * sx, 4.5, 0))
        m.box(f"{side}_leg", "limb", -0.5, 0, -0.5, 1, 5, 1)
        m.box(f"{side}_leg", "claw", -1, 5, -2, 2, 1, 2)
    m.part("tail", "torso", (0, 4, 1), (-0.9, 0, 0))
    m.box("tail", "limb", -0.5, 0, -0.5, 1, 6, 1)
    m.part("tail_end", "tail", (0, 6, 0), (0.5, 0, 0))
    m.box("tail_end", "limb", -0.5, 0, -0.5, 1, 4, 1)
    m.box("tail_end", "claw", -1.5, 4, -0.5, 3, 2, 1)
    return m


def wretch():
    def skin(m, q):
        c, _ = wretch_material(m, q)
        return None if c is None else lit(c, q, 8.0, 28.0)

    def glow_only(m, q):
        c, is_lit = wretch_material(m, q)
        return tuple(c) if c is not None and is_lit else None

    uv = None
    for suffix, colour in (("", skin), ("_glow", glow_only)):
        m = wretch_model(colour)
        if uv is None:
            uv = pack(m.parts, 64, 64)
            write_java(ROOT / "src/main/java/com/mechanical/client/people/RiftWretchGeometry.java", "com.mechanical.client.people",
                       "RiftWretchGeometry", "scripts/gen_corrupt_waystone.py", [java_method("wretch", m.parts, uv, m.size)])
        save(paint(m.parts, uv, m.size), TEX / f"entity/rift_wretch{suffix}.png")


# ---------------------------------------------------------------- data and lang

LANG = {
    "block.mechanical.corrupt_waystone": "Corrupt Waystone",
    "block.mechanical.corrupt_rock": "Corrupt Rock",
    "block.mechanical.corrupt_tile": "Corrupt Flagstone",
    "block.mechanical.corrupt_rune": "Corrupt Runestone",
    "block.mechanical.corrupt_step": "Corrupt Step",
    "block.mechanical.corrupt_obelisk": "Corrupt Obelisk",
    "block.mechanical.corrupt_crystal": "Corrupt Crystal",
    "entity.mechanical.corrupt_watcher": "Stone Watcher",
    "entity.mechanical.corrupt_watcher.warden": "Warden of the Rift",
    "entity.mechanical.rift_wretch": "Rift Wretch",
    "message.mechanical.corrupt_waystone.unstable": "The stone shudders under your hand. It is not stable enough to take you anywhere",
    "message.mechanical.corrupt_waystone.channeling": "The Watcher does not look away from the stone",
    "message.mechanical.corrupt_waystone.untouchable": "Your blow breaks on the Watcher's magic",
    "chat.mechanical.warden.warn": "Stand back! The stone is dangerous. Come no closer.",
    "chat.mechanical.warden.warn_again": "I warned you. Come near the stone again and I will not stop. This time you die.",
    "chat.mechanical.warden.back": "Back! I cannot speak with you here. It is dangerous. Pass five trials of the Watch, and then we will talk.",
    "chat.mechanical.warden.drain": "Fool! I will not let you feed it!",
    "chat.mechanical.warden.after": "Stay back. That was your only warning. Next time the drain will not stop until you are dead.",
    "chat.mechanical.warden.kill": "I warned you.",
    "chat.mechanical.warden.calm.0": "You have walked far enough with the Watch to stand here. Stay close to me all the same.",
    "chat.mechanical.warden.calm.1": "This was a waystone once. Something on the other side found it, and began to pull.",
    "chat.mechanical.warden.calm.2": "The ring holds it shut. If we let our hands fall for one night, it will tear wide open.",
    "chat.mechanical.warden.calm.3": "Those things in the cracks are only what is small enough to slip through. I take them before they take wing.",
    "chat.mechanical.warden.calm.4": "One day we may steady it enough to cross. There is a world behind this stone, and it is not ours. Not yet.",
    "death.attack.mechanical.rift_drain": "%1$s was drained by the Warden of the Rift",
}


def data():
    write(D / "mechanical/worldgen/feature/corrupt_waystone.json", {"type": S + "corrupt_waystone"})
    write(D / "mechanical/worldgen/placed_feature/corrupt_waystone.json", {"feature": S + "corrupt_waystone", "placement": []})
    write(D / "mechanical/neoforge/biome_modifier/add_corrupt_waystone.json", {
        "type": "neoforge:add_features", "biomes": "#minecraft:is_overworld", "features": S + "corrupt_waystone", "step": "top_layer_modification"})
    write(D / "mechanical/damage_type/rift_drain.json", {"message_id": "mechanical.rift_drain", "exhaustion": 0.0, "scaling": "never"})
    tags = [(f"minecraft/tags/block/{n}", S + "corrupt_" + b) for n in ("wither_immune", "dragon_immune", "features_cannot_replace")
            for b in ("waystone", "tile", "rune", "step", "obelisk", "crystal")]
    tags += [(f"minecraft/tags/damage_type/{n}", S + "rift_drain") for n in ("bypasses_armor", "bypasses_invulnerability")]
    tags += [("minecraft/tags/block/mineable/pickaxe", S + "corrupt_rock")]
    for name, value in tags:
        path = D / f"{name}.json"
        tag = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {"values": []}
        if value not in tag["values"]:
            tag["values"].append(value)
            write(path, tag)
    path = A / "lang/en_us.json"
    lang = json.loads(path.read_text(encoding="utf-8"))
    lang.update(LANG)
    path.write_text(json.dumps(lang, indent=2, ensure_ascii=True) + "\n", encoding="utf-8")


if __name__ == "__main__":
    textures()
    block_models()
    platform_textures()
    platform_models()
    circles()
    watchers()
    wretch()
    data()
    print("corrupt waystone ok")
