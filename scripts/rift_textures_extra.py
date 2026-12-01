"""More looks for the Rift's concept blocks (scripts/draw_rift_blocks.py): the extra materials, the weighted variants
("name~n" is another look of "name") and the decorations' textures. Drafts, not part of the mod.
"""
import math
import random

from rift_pixels import ASH, BONE, BRICK, BRONZE, IRON, MORTAR, ROCK, blank, grain, px, red, rough

SLATE = [(20, 11, 14), (33, 16, 20), (47, 21, 25), (62, 28, 30), (80, 38, 36)]
CLOTH = [(36, 4, 8), (58, 6, 11), (82, 9, 14), (108, 14, 17), (134, 24, 22)]
CRYSTAL = [(60, 2, 8), (118, 6, 12), (184, 16, 14), (240, 52, 22), (255, 150, 90)]
SHADES = [(0, 0, 0), (60, 0, 0), (120, 0, 0), (180, 0, 0), (240, 0, 0)]  # a plain 0..240 noise, read from red


def shade_px(img, x, y, f):
    c = img[y % 16, x % 16]
    img[y % 16, x % 16] = (*(min(255, int(v * f)) for v in c[:3]), c[3])


def chipped(bricks, seed):
    """A brick with its corner knocked off and pits in the face."""
    img = bricks(seed)
    rng = random.Random(seed + 1)
    cx, cy = rng.randrange(3, 12), rng.choice((0, 4, 8, 12))
    for x, y in ((0, 0), (1, 0), (2, 0), (0, 1), (1, 1), (0, 2)):
        px(img, cx + x, cy + y, MORTAR if x + y < 2 else BRICK[0])
    for _ in range(7):
        x, y = rng.randrange(16), rng.randrange(16)
        px(img, x, y, BRICK[0])
        px(img, x, y + 1, BRICK[4])
    return img


def odd_brick(bricks, seed):
    """One brick in the course burnt redder than its neighbours."""
    img = bricks(seed)
    for y in range(4, 7):
        for x in range(4, 11):
            r, g, b = (int(v) for v in img[y, x][:3])
            img[y, x] = (min(255, int(r * 1.35)), int(g * 0.8), int(b * 0.8), 255)
    return img


def soot(bricks, seed):
    img = bricks(seed)
    n = rough(seed + 3, SHADES, 4, 0)
    for y in range(16):
        for x in range(16):
            shade_px(img, x, y, 0.42 + int(n[y, x][0]) / 600 + y / 70)
    return img


def damp(bricks, seed):
    """The foot of a wall in the Ichor's breath: a red stain creeping up, crusted at its edge."""
    rng = random.Random(seed)
    img = bricks(seed)
    edge = 7
    for x in range(16):
        edge = max(3, min(11, edge + rng.choice((-1, 0, 0, 1))))
        for y in range(edge, 16):
            r, g, b = (int(v) for v in img[y, x][:3])
            k = min(1.0, (y - edge) / 6 + 0.25)
            img[y, x] = (min(255, int(r * (1 + 0.3 * k))), int(g * (1 - 0.55 * k)), int(b * (1 - 0.55 * k)), 255)
        px(img, x, edge, (74, 20, 20))
    return img


def ashen(bricks, seed):
    """Ash drifted on a ledge and trickling down the joints."""
    rng = random.Random(seed)
    img = bricks(seed)
    depth = 3
    for x in range(16):
        depth = max(1, min(5, depth + rng.choice((-1, 0, 1))))
        for y in range(depth):
            px(img, x, y, grain(rng, ASH, 3 if y == 0 else 2 if y < depth - 1 else 1, 0.25))
        if rng.random() < 0.18:
            for y in range(depth, depth + rng.randrange(2, 5)):
                px(img, x, y, ASH[1])
    return img


def ashlar(seed):
    """Great dressed stones for the foundations, two courses to the block."""
    rng = random.Random(seed)
    img = blank(MORTAR)
    joint = rng.randrange(3, 13)
    for row, offset in enumerate((joint, (joint + 8) % 16)):
        tone = rng.choice((1, 2, 2))
        for y in range(7):
            for k in range(15):
                x = offset + 1 + k
                i = tone + (1 if y == 0 or k == 0 else 0) - (1 if y == 6 or k == 14 else 0)
                px(img, x, row * 8 + y, grain(rng, ROCK[1:] + [BRICK[4]], i, 0.2))
        for _ in range(3):
            x, y = offset + rng.randrange(2, 13), row * 8 + rng.randrange(1, 5)
            px(img, x, y, ROCK[0])
            px(img, x + 1, y + 1, ROCK[0])
            px(img, x, y + 1, BRICK[4])
    return img


def band(bricks):
    """A rusted iron strap riveted round the masonry."""
    rng = random.Random(107)
    img = bricks(107)
    for x in range(16):
        for y, i in zip(range(5, 12), (-1, 4, 2, 2, 2, 1, -1)):
            px(img, x, y, MORTAR if i < 0 else (88, 40, 24) if rng.random() < 0.12 else grain(rng, IRON, i, 0.15))
    for x in (3, 11):
        for dx, dy, c in ((0, 0, IRON[4]), (1, 0, IRON[3]), (0, 1, IRON[3]), (1, 1, IRON[0])):
            px(img, x + dx, 7 + dy, c)
    return img


def arcade(frame):
    """A blind gothic arcade for friezes: two pointed niches."""
    img = frame(109)
    for left in (2, 9):
        for y, a, b in ((3, 2, 2), (4, 1, 3), (5, 1, 3), (6, 0, 4), (7, 0, 4), (8, 0, 4), (9, 0, 4), (10, 0, 4),
                        (11, 0, 4), (12, 0, 4)):
            for x in range(a, b + 1):
                px(img, left + x, y, BRICK[0] if x in (a, b) else MORTAR if y < 9 else (26, 7, 10))
            px(img, left + a - 1, y, BRICK[4])
    return img


def shingles(seed):
    """Roof slates the colour of dried blood, laid like scales."""
    rng = random.Random(seed)
    img = blank((10, 4, 6))
    for row in range(4):
        shift = 0 if row % 2 == 0 else 2
        for n in range(4):
            tone = rng.choice((1, 2, 2, 3))
            for x in range(4):
                for y in range(4):
                    if y == 3 and x in (0, 3):
                        continue
                    i = tone + (1 if x == 1 else 0) - (1 if x == 3 else 0) - (2 if y == 0 else 0)
                    px(img, shift + n * 4 + x, row * 4 + y, grain(rng, SLATE, i + (1 if y == 2 else 0), 0.1))
    return img


def cobble(seed, gap=ASH[0]):
    """Worn setts with ash packed between them."""
    rng = random.Random(seed)
    stones = [((gx * 4 + rng.uniform(0.5, 3.5)) % 16, (gy * 4 + rng.uniform(0.5, 3.5)) % 16, rng.choice((1, 2, 2, 3)))
              for gx in range(4) for gy in range(4)]
    img = blank(gap)

    def wrap(a):
        return (a + 8) % 16 - 8

    for y in range(16):
        for x in range(16):
            near = sorted((math.hypot(wrap(x - a), wrap(y - b)), i) for i, (a, b, _) in enumerate(stones))
            if near[1][0] - near[0][0] < 0.75:
                px(img, x, y, grain(rng, [MORTAR, gap, gap], 1, 0.3))
                continue
            a, b, tone = stones[near[0][1]]
            lit = wrap(x - a) + wrap(y - b)
            px(img, x, y, grain(rng, BRICK, tone + (1 if lit < -1 else -1 if lit > 1 else 0), 0.14))
    return img


def ash_tiles(floor, seed):
    img = floor[0].copy()
    drift = rough(seed, SHADES, 3, 0)
    rng = random.Random(seed)
    for y in range(16):
        for x in range(16):
            d = int(drift[y, x][0])
            if d > 100 or (d > 40 and rng.random() < 0.3):
                px(img, x, y, grain(rng, ASH, 1 if d < 170 else 2, 0.3))
    return img


def strata(seed):
    """Layered cliff rock."""
    rng = random.Random(seed)
    img = blank(ROCK[1])
    layers = []
    while len(layers) < 16:
        tone, thick = rng.choice((0, 1, 2, 2, 3)), rng.randrange(1, 4)
        layers += [(tone, k == 0) for k in range(thick)]
    wob = [0]
    for _ in range(15):
        wob.append(max(-1, min(1, wob[-1] + rng.choice((-1, 0, 0, 0, 1)))))
    for y in range(16):
        for x in range(16):
            tone, top = layers[(y + wob[x]) % 16]
            px(img, x, y, grain(rng, ROCK, tone + (1 if top else 0), 0.22))
    for _ in range(3):
        x, y = rng.randrange(16), rng.randrange(16)
        for k in range(rng.randrange(3, 7)):
            px(img, x + (k // 3), y + k, (7, 5, 7))
    return img


def mosaic(seed):
    """Floor mosaic: rays of red and bronze tesserae round a black pupil."""
    rng = random.Random(seed)
    img, g = blank(MORTAR), blank()
    for y in range(16):
        for x in range(16):
            dx, dy = (x // 2) * 2 - 7, (y // 2) * 2 - 7
            r = math.hypot(dx, dy * 1.5)
            ray = int((math.degrees(math.atan2(dy, dx)) + 360) // 30) % 2
            if r < 2.2:
                c = (8, 4, 6)
            elif r < 4.2:
                c = grain(rng, [red(0.3), red(0.4), red(0.48)], 1, 0.3)
            elif r < 7.5:
                c = grain(rng, BRONZE if ray else CLOTH, 2, 0.35)
            else:
                c = grain(rng, BRICK, 2, 0.2)
            if x % 4 == 3 or y % 4 == 3:
                c = tuple(int(v * 0.55) for v in c)
            px(img, x, y, c)
            if 2.2 <= r < 3.4:
                px(g, x, y, red(0.4))
    return img, g


def eyestone(seed, vein=True):
    """Polished black stone with veins that still burn."""
    rng = random.Random(seed)
    img = rough(seed, [(9, 5, 9), (14, 8, 13), (20, 11, 17), (28, 15, 22), (46, 26, 36)], 3, 0.02, (60, 40, 52))
    g = blank()
    x, y = rng.randrange(16), 0 if vein else 16
    while y < 16:
        px(img, x, y, red(0.2))
        if rng.random() < 0.22:
            px(g, x, y, red(rng.uniform(0.3, 0.44)))
        x += rng.choice((-1, -1, 0, 1, 1))
        y += rng.choice((0, 1, 1))
    for k in range(5):
        px(img, 2 + k, 2 + (k // 2), (64, 46, 62))
    return img, g


def window(bricks, seed, arch):
    """Leaded blood glass; ``arch`` gives the pointed head of the window."""
    rng = random.Random(seed)
    img, g = bricks(seed), blank()
    head = [7, 6, 5, 4, 3, 2, 1, 1, 0, 0]
    for y in range(16):
        half = 5 if not arch or y >= 10 else max(1, 5 - head[y])
        if arch and y < 2:
            continue
        for x in range(8 - half, 8 + half):
            edge = x in (8 - half, 7 + half)
            lead = (x + y) % 5 == 0 or (x - y) % 5 == 0
            if edge:
                px(img, x, y, BRICK[4] if x < 8 else BRICK[0])
            elif lead:
                px(img, x, y, (18, 6, 8))
            else:
                c = red(max(0.3, min(0.9, 0.64 - abs(x - 7.5) * 0.04 + rng.uniform(-0.14, 0.12))))
                px(img, x, y, c)
                px(g, x, y, c)
    return img, g


def banner(part):
    """A war banner of the Eye: the rod and folds at the top, the emblem, the torn end."""
    rng = random.Random(113 + part)
    img = blank()
    folds = [1, 2, 3, 3, 2, 1, 1, 2, 3, 3, 2, 1, 2, 2, 1, 1]
    torn = [6, 9, 4, 2, 7, 10, 8, 3, 1, 6, 9, 5]
    for x in range(2, 14):
        bottom = 16 if part < 2 else min(16, 5 + torn[x - 2] + rng.randrange(2))
        for y in range(bottom):
            px(img, x, y, grain(rng, CLOTH, folds[x], 0.12))
            if x in (2, 13) and rng.random() < 0.8:
                px(img, x, y, BRONZE[3])
    if part == 0:
        for x in range(16):
            px(img, x, 0, IRON[4])
            px(img, x, 1, IRON[1])
    if part == 1:
        shape = {3: (7, 8), 4: (6, 9), 5: (5, 10), 6: (4, 11), 7: (4, 11), 8: (4, 11), 9: (4, 11), 10: (5, 10),
                 11: (6, 9), 12: (7, 8)}
        for x, (a, b) in shape.items():
            for y in range(a, b + 1):
                pupil = x in (7, 8) and 5 <= y <= 10
                px(img, x, y, (10, 2, 3) if pupil or y in (a, b) else BRONZE[4])
    if part == 3:
        return img
    if part == 2:
        for _ in range(6):
            img[rng.randrange(1, 8), rng.randrange(3, 13)] = (0, 0, 0, 0)
    return img


def drape(torn):
    """The full width of a great banner: broad soft folds from edge to edge."""
    rng = random.Random(115 + torn)
    img = blank()
    folds = [1, 1, 2, 2, 3, 3, 2, 2, 1, 1, 1, 2, 3, 2, 1, 1]
    ragged = [9, 12, 7, 5, 10, 15, 13, 8, 4, 11, 14, 10, 6, 9, 12, 8]
    for x in range(16):
        for y in range(ragged[x] if torn else 16):
            px(img, x, y, grain(rng, CLOTH, folds[x], 0.07))
    return img


def skull_face():
    img = rough(127, BONE, 4, 0.05, (80, 60, 56))
    for ox in (2, 9):
        for x in range(5):
            for y in range(4):
                if not (x in (0, 4) and y in (0, 3)):
                    px(img, ox + x, 8 + y, (12, 5, 5))
    for x, y in ((7, 12), (8, 12), (7, 13), (8, 13)):
        px(img, x, y, (28, 14, 12))
    for x in range(3, 13):
        px(img, x, 14, (30, 16, 14))
        px(img, x, 15, (30, 16, 14) if x % 2 else BONE[4])
    return img


def old_bone(seed):
    rng = random.Random(seed)
    img = rough(seed, BONE, 4, 0.04, (80, 60, 56))
    for _ in range(4):
        x, y = rng.randrange(16), rng.randrange(16)
        for k in range(rng.randrange(3, 9)):
            px(img, x + k // 4, y + k, BONE[0])
    return img


def crystal():
    img, g = blank(), blank()
    rng = random.Random(131)
    for y in range(16):
        for x in range(16):
            i = (4 if x % 5 == 1 else 3 if x % 5 == 2 else 1 if x % 5 == 4 else 2) + (1 if y < 3 else 0)
            c = grain(rng, CRYSTAL, i - (1 if y > 11 else 0), 0.14)
            px(img, x, y, c)
            px(g, x, y, c)
    return img, g


def cap(glowing):
    rng = random.Random(137)
    img, g = blank(), blank()
    for y in range(16):
        for x in range(16):
            if glowing:
                spot = (x * 5 + y * 3) % 11 == 0
                c = (255, 190, 110) if spot else grain(rng, [red(0.5), red(0.6), red(0.68), red(0.74)], 1, 0.3)
                px(g, x, y, c)
            else:
                c = grain(rng, BONE, 1 if x % 4 else 0, 0.2)
            px(img, x, y, c)
    return img, g if glowing else None


def thorn(seed):
    rng = random.Random(seed)
    img, g = blank(), blank()
    for start in (4, 8, 11):
        x, y = start, 15
        for y in range(15, rng.randrange(1, 7), -1):
            px(img, x, y, (34, 20, 20) if y % 3 else (52, 30, 28))
            if rng.random() < 0.34:
                d = rng.choice((-1, 1))
                for k in range(1, rng.randrange(2, 4)):
                    px(img, max(0, min(15, x + d * k)), y - k, (40, 23, 22))
            x = max(1, min(14, x + rng.choice((-1, 0, 0, 1))))
        px(img, x, y - 1, red(0.55))
        px(g, x, y - 1, red(0.55))
    return img, g


def vine(seed):
    """Black creeper with dull red leaves hanging down a wall."""
    rng = random.Random(seed)
    img = blank()
    for start in (2, 6, 9, 13):
        x = start
        for y in range(rng.randrange(8, 17)):
            px(img, x, y, (24, 13, 13))
            if rng.random() < 0.45:
                px(img, max(0, min(15, x + rng.choice((-1, 1)))), y, CLOTH[rng.randrange(1, 4)])
            x = max(0, min(15, x + rng.choice((-1, 0, 0, 0, 1))))
    return img


def dressed(ramp, seed):
    """One pale carved stone to the block, its edges chamfered."""
    rng = random.Random(seed)
    img = blank(ramp[0])
    for y in range(16):
        for x in range(16):
            i = 3 if x == 0 or y == 0 else 1 if x == 15 or y >= 14 else 2
            px(img, x, y, grain(rng, ramp, i, 0.22))
    for x in range(1, 15):
        px(img, x, 7, ramp[1])
        px(img, x, 8, ramp[3])
    return img


def smoulder(colours, seed):
    """An even glow with no pattern of its own, so that many blocks read as one surface."""
    rng = random.Random(seed)
    img, g = blank(), blank()
    for y in range(16):
        for x in range(16):
            k = rng.random() * 0.45 + (0.4 if (x * 3 + y * 7 + seed) % 13 < 3 else 0.15)
            c = tuple(int(a + (b - a) * k) for a, b in zip(*colours))
            px(img, x, y, c)
            px(g, x, y, c)
    return img, g


def tint(img, r, g, b):
    out = img.copy()
    for i, k in enumerate((r, g, b)):
        out[..., i] = (out[..., i].astype(float) * k).clip(0, 255).astype(out.dtype)
    return out


def rune_blade():
    """Black steel with a burning fuller down the middle."""
    img, g = rough(359, [(18, 16, 20), (24, 22, 27), (31, 29, 35), (40, 37, 44), (52, 48, 56)], 5, 0.02), blank()
    for y in range(16):
        for x in (7, 8):
            c = red(0.62 if y % 6 in (1, 2) else 0.46)
            px(img, x, y, c)
            px(g, x, y, c)
        if y % 6 == 4:
            for x in (5, 6, 9, 10):
                px(img, x, y, red(0.4))
                px(g, x, y, red(0.4))
    return img, g


def decor_textures(bricks, frame, floor, cracked_floor, rock):
    """The extra looks; the arguments are the base painters of draw_rift_blocks."""
    t = {}

    def add(name, *looks):
        for i, look in enumerate(looks):
            t[name if i == 0 else f"{name}~{i}"] = look if isinstance(look, tuple) else (look, None)

    add("riftbrick", bricks(7), bricks(151), bricks(7), chipped(bricks, 153), bricks(157), odd_brick(bricks, 159))
    add("soot", *(soot(bricks, s) for s in (161, 163, 167)))
    add("damp", *(damp(bricks, s) for s in (171, 173, 179)))
    add("ashen", *(ashen(bricks, s) for s in (181, 183, 187)))
    add("ashlar", *(ashlar(s) for s in (191, 193, 197)))
    add("band", band(bricks))
    add("arcade", arcade(frame))
    add("shingles", *(shingles(s) for s in (199, 201, 203)))
    add("cobble", cobble(207), cobble(209), cobble(211, ASH[1]))
    add("tiles", floor, floor, cobble(213, MORTAR), cracked_floor, floor)
    add("ashtiles", *(ash_tiles(floor, s) for s in (217, 219, 223)))
    add("strata", *(strata(s) for s in (227, 229, 233)))
    add("ashstone", rock, rough(239, ROCK, 5), rock, rough(241, ROCK, 3, 0.09))
    soft = [(66, 56, 56), (71, 61, 60), (76, 65, 64), (82, 71, 69), (90, 78, 75)]
    add("ash", rough(59, soft, 7, 0.012, (104, 92, 87)), rough(243, soft, 5, 0.02, (44, 36, 36)),
        rough(247, soft, 6, 0.015, (140, 122, 108)))
    pale = [(66, 55, 58), (80, 68, 69), (94, 81, 81), (108, 94, 93), (126, 111, 108)]
    add("sentinel_stone", *(rough(s, pale, 4, 0.05, (52, 34, 38)) for s in (341, 347, 349)))
    steel = [(74, 68, 76), (90, 83, 91), (104, 97, 105), (120, 112, 120), (148, 138, 144)]
    add("steel", rough(351, steel, 6, 0.02, (110, 60, 50)))
    add("bronze", rough(353, BRONZE[:4] + [BRONZE[3]], 3, 0.03, (52, 60, 48)))
    add("void", rough(357, [(3, 1, 2), (4, 2, 3), (6, 3, 4), (8, 3, 5), (10, 4, 6)], 4, 0))
    add("rune_blade", rune_blade())
    pale_trim = [(58, 45, 47), (70, 56, 58), (83, 68, 69), (97, 81, 81), (114, 97, 95)]
    add("trim", *(dressed(pale_trim, s) for s in (361, 363, 365)))
    add("redslate", *(tint(shingles(s), 1.75, 0.92, 0.86) for s in (367, 369, 371)))
    add("redbrick", *(tint(bricks(s), 1.38, 0.86, 0.74) for s in (373, 375, 377)))
    gold = [(62, 38, 16), (84, 53, 21), (108, 70, 27), (134, 90, 35), (166, 116, 48)]
    add("gilt", dressed(gold, 379))
    for name, colours in (("iris_hot", ((255, 196, 96), (255, 226, 140))),
                          ("iris_mid", ((226, 84, 18), (255, 128, 30))),
                          ("iris_edge", ((104, 10, 6), (146, 22, 8)))):
        add(name, *(smoulder(colours, s) for s in (381, 383, 385)))
    add("mosaic", mosaic(251), mosaic(253))
    add("eyestone", eyestone(257, False), eyestone(263, False), eyestone(269, False), eyestone(271))
    add("window", *(window(bricks, s, False) for s in (271, 277, 281)))
    add("window_top", window(bricks, 283, True))
    add("banner_top", banner(0))
    add("banner_eye", banner(1))
    add("banner_end", banner(2))
    add("banner_mid", banner(3))
    add("drape", drape(False), drape(False), drape(False))
    add("drape_end", drape(True))
    add("skull", skull_face())
    add("bone", *(old_bone(s) for s in (287, 293, 307)))
    add("crystal", crystal())
    add("cap", cap(True))
    add("stem", cap(False))
    add("thorn", *(thorn(s) for s in (311, 313, 317)))
    add("vine", vine(331), vine(337))
    add("wax", rough(339, [(120, 92, 78), (142, 112, 94), (164, 132, 110), (184, 152, 126), (200, 170, 142)], 3, 0))
    return t
