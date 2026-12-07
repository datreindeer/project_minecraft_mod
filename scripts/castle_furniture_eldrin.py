"""Eldrin's furniture (worldgen/EldrinHouse): a poor scholar's, bare boards and rubble stone, and paper, books and
research everywhere. His great canvas of stars and old things hangs on the north wall, four blocks wide and three high.
Facing north like every piece: front to z = 0, the wall behind z = 16."""
import math
import random

from PIL import Image, ImageDraw

SPINES = [(112, 44, 36), (52, 68, 96), (74, 94, 56), (128, 96, 52), (92, 62, 74), (148, 124, 88), (70, 52, 38), (60, 86, 86)]


def _noisy(img, seed, amount=6):
    rng = random.Random(seed)
    px = img.load()
    for y in range(img.height):
        for x in range(img.width):
            r, g, b, a = px[x, y]
            n = rng.randint(-amount, amount)
            px[x, y] = (max(0, min(255, r + n)), max(0, min(255, g + n)), max(0, min(255, b + n)), a)
    return img


def _paper(seed):
    """Close lines of small writing, a ringed sketch in one corner, a red mark."""
    rng = random.Random(seed)
    img = Image.new("RGBA", (16, 16), (222, 208, 170, 255))
    d = ImageDraw.Draw(img)
    for y in range(2, 15, 2):
        x = 1
        while x < 14:
            n = rng.randint(1, 4)
            d.line([(x, y), (min(14, x + n - 1), y)], fill=(112, 90, 66, 255))
            x += n + 1
    d.rectangle([8, 7, 14, 13], fill=(222, 208, 170, 255))
    d.ellipse([9, 8, 13, 12], outline=(86, 64, 46, 255))
    d.point((11, 10), fill=(150, 44, 36, 255))
    return _noisy(img, seed, 4)


def _spines():
    """Eight book backs, two texels wide each, with a band near the head and the foot."""
    img = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(img)
    for i, c in enumerate(SPINES):
        d.rectangle([i * 2, 0, i * 2 + 1, 15], fill=c + (255,))
        d.line([(i * 2 + 1, 0), (i * 2 + 1, 15)], fill=tuple(v * 3 // 4 for v in c) + (255,))
        for y in (2, 12):
            d.line([(i * 2, y), (i * 2 + 1, y)], fill=(188, 156, 92, 255))
    return _noisy(img, 41, 4)


def _rubble():
    rng = random.Random(42)
    img = Image.new("RGBA", (16, 16), (70, 66, 60, 255))
    d = ImageDraw.Draw(img)
    for row, y in enumerate(range(0, 16, 4)):
        x = -(row % 2) * 3
        while x < 16:
            w = rng.randint(4, 7)
            c = rng.choice([(130, 126, 118), (112, 110, 104), (142, 134, 120), (104, 100, 92)])
            d.rectangle([x, y, x + w - 2, y + 2], fill=c + (255,))
            d.line([(x, y), (x + w - 2, y)], fill=tuple(v + 18 for v in c) + (255,))
            x += w
    return _noisy(img, 43, 7)


# ---------------------------------------------------------------- the canvas

W, H = 128, 96
GOLD, PALE, DIM = (214, 178, 96, 255), (232, 226, 200, 255), (128, 120, 140, 255)


def _canvas():
    """The wheel of the twelve signs with the Eye of the Rift at its heart and the World Eater coiled round it; beside it,
    in the margins, what an old man has seen and heard of."""
    rng = random.Random(7)
    img = Image.new("RGBA", (128, 128), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    for y in range(H):
        t = abs(y - 44) / 52
        d.line([(0, y), (W - 1, y)], fill=(int(36 - 12 * t), int(34 - 12 * t), int(60 - 20 * t), 255))
    for _ in range(190):                                              # the stars behind everything
        d.point((rng.randrange(W), rng.randrange(H)), fill=rng.choice([DIM, DIM, DIM, PALE, (96, 120, 170, 255)]))
    cx, cy = 48, 47

    def at(a, r):
        return (round(cx + math.cos(a) * r), round(cy + math.sin(a) * r))

    # the World Eater: a long body round the wheel, from a thin tail to a horned head that meets it
    steps = 260
    for i in range(steps):
        t = i / steps
        a = -0.35 + t * math.tau * 0.9
        r = 40 + math.sin(t * 38) * 1.4
        x, y = at(a, r)
        w = 1 + round(t * 3)
        d.ellipse([x - w // 2, y - w // 2, x + (w + 1) // 2, y + (w + 1) // 2], fill=(86, 112, 66, 255))
        if i % 11 == 5 and t > 0.15:
            d.line([at(a, r + w / 2), at(a + 0.03, r + w / 2 + 2)], fill=(176, 150, 88, 255))
        if i % 5 == 0 and w > 2:
            d.point(at(a, r - 1), fill=(150, 168, 96, 255))
    a = -0.35 + math.tau * 0.9
    hx, hy = at(a, 40)
    d.polygon([(hx - 4, hy - 5), (hx + 5, hy - 3), (hx + 11, hy + 1), (hx + 5, hy + 2), (hx + 10, hy + 6), (hx + 1, hy + 6), (hx - 4, hy + 3)], fill=(86, 112, 66, 255))
    d.line([(hx - 3, hy - 5), (hx - 9, hy - 11)], fill=PALE)
    d.line([(hx + 1, hy - 4), (hx - 1, hy - 11)], fill=PALE)
    d.rectangle([hx + 1, hy - 2, hx + 2, hy - 1], fill=(255, 196, 60, 255))
    d.point([(hx + 6, hy + 2), (hx + 8, hy + 2), (hx + 7, hy + 5)], fill=PALE)  # teeth

    # the wheel: two rings, twelve spokes, a sign in each house
    for r in (35, 23):
        d.ellipse([cx - r, cy - r, cx + r, cy + r], outline=GOLD)
    for k in range(12):
        a = k * math.tau / 12
        d.line([at(a, 23), at(a, 35)], fill=(150, 122, 72, 255))
        pts = [at(a + (0.09 + 0.36 * rng.random()) * math.tau / 12 * 1.7, 25.5 + rng.random() * 7) for _ in range(rng.randint(3, 5))]
        pts.sort(key=lambda p: (p[0], p[1]))
        d.line(pts, fill=(110, 130, 180, 255))
        for p in pts:
            d.point(p, fill=PALE)
        d.point(at(a + math.tau / 24, 37), fill=GOLD)

    # the Eye: a torn red wound across the dark, and in it a lidless almond of fire with a slit
    d.line([(34, 33), (40, 40), (37, 44), (44, 47), (52, 47), (59, 51), (56, 55), (63, 62)], fill=(156, 36, 40, 255), width=2)
    for half, col in ((15, (170, 48, 30, 255)), (13, (232, 108, 34, 255)), (9, (255, 190, 70, 255)), (5, (255, 238, 170, 255))):
        tall = half * 0.6
        pts = [(cx + x, cy - tall * math.cos(x / half * math.pi / 2)) for x in range(-half, half + 1)]
        pts += [(cx + x, cy + tall * math.cos(x / half * math.pi / 2)) for x in range(half, -half - 1, -1)]
        d.polygon(pts, fill=col)
    d.polygon([(cx, cy - 8), (cx + 2, cy), (cx, cy + 8), (cx - 2, cy)], fill=(20, 6, 14, 255))

    # the margin, right: the moon's turning
    for i, lit in enumerate((0, 3, 7, 3)):
        x = 93 + i * 8
        d.ellipse([x, 5, x + 5, 10], outline=DIM)
        if lit:
            d.ellipse([x, 5, x + min(5, lit), 10], fill=PALE)
    # the Capital over its walls
    for x, top, w in ((97, 24, 5), (104, 18, 7), (113, 22, 5), (119, 27, 4)):
        d.rectangle([x, top, x + w - 1, 31], fill=(172, 164, 150, 255))
        d.polygon([(x - 1, top), (x + w // 2, top - 5), (x + w, top)], fill=(60, 80, 150, 255))
    d.rectangle([94, 30, 124, 34], fill=(150, 142, 130, 255))
    for x in range(94, 124, 4):
        d.point([(x, 29), (x + 1, 29)], fill=(150, 142, 130, 255))
    d.rectangle([107, 31, 110, 34], fill=(40, 28, 24, 255))
    # the Ancient Oak
    d.rectangle([101, 48, 103, 58], fill=(120, 86, 52, 255))
    d.line([(101, 58), (97, 60)], fill=(120, 86, 52, 255))
    d.line([(103, 58), (107, 60)], fill=(120, 86, 52, 255))
    for x, y, r in ((102, 43, 6), (96, 47, 4), (108, 47, 4)):
        d.ellipse([x - r, y - r, x + r, y + r], fill=(80, 128, 62, 255))
    d.point([(100, 41), (106, 45), (95, 47), (103, 46)], fill=(160, 196, 100, 255))
    # a waystone with its rune, and the Watcher beside it
    d.polygon([(114, 60), (114, 45), (117, 41), (120, 45), (120, 60)], fill=(170, 164, 152, 255))
    d.line([(117, 46), (117, 53)], fill=(120, 226, 226, 255))
    d.line([(115, 49), (119, 49)], fill=(120, 226, 226, 255))
    d.rectangle([122, 49, 125, 60], fill=(104, 100, 96, 255))
    d.rectangle([122, 45, 125, 48], fill=(124, 118, 112, 255))
    d.point([(122, 46), (125, 46)], fill=(150, 240, 255, 255))
    # the elk-headed one: antlers, a long skull, two embers
    d.line([(100, 72), (96, 66), (92, 66)], fill=PALE)
    d.line([(96, 66), (96, 62)], fill=PALE)
    d.line([(105, 72), (109, 66), (113, 66)], fill=PALE)
    d.line([(109, 66), (109, 62)], fill=PALE)
    d.polygon([(99, 72), (106, 72), (104, 82), (101, 82)], fill=(208, 198, 170, 255))
    d.point([(101, 75), (104, 75)], fill=(255, 130, 40, 255))
    # and something green that hisses, drawn very small in the corner
    d.rectangle([117, 82, 123, 88], fill=(92, 160, 72, 255))
    d.point([(118, 84), (119, 84), (121, 84), (122, 84), (120, 86), (119, 87), (120, 87), (121, 87)], fill=(12, 24, 10, 255))
    # the way: from the light where one wakes, dot by dot, past his own roof, up to the city
    d.ellipse([5, 84, 9, 88], fill=(159, 232, 255, 255))
    d.polygon([(19, 86), (23, 82), (27, 86)], fill=(150, 100, 220, 255))
    d.rectangle([20, 86, 26, 89], fill=(172, 150, 110, 255))
    for x, y in ((12, 87), (15, 88), (30, 90), (36, 91), (44, 91), (52, 90), (60, 90), (68, 89), (75, 86), (80, 81), (85, 74), (88, 66), (90, 57), (91, 48), (92, 40)):
        d.point([(x, y), (x + 1, y)], fill=(206, 70, 60, 255))
    # "10000": the years since
    digits = {"1": ("010", "110", "010", "010", "111"), "0": ("111", "101", "101", "101", "111")}
    for n, ch in enumerate("10000"):
        for j, row in enumerate(digits[ch]):
            for i, bit in enumerate(row):
                if bit == "1":
                    d.point((6 + n * 4 + i, 5 + j), fill=GOLD)
    _noisy(img, 8, 5)
    # a plain wooden stretcher round the cloth
    for k, c in enumerate(((58, 40, 26, 255), (112, 82, 50, 255), (82, 58, 36, 255))):
        d.rectangle([k, k, W - 1 - k, H - 1 - k], outline=c)
    return img


def register(F):
    F.mats["eldrin_paper"] = _paper(31)
    F.mats["eldrin_spines"] = _spines()
    F.mats["eldrin_rubble"] = _rubble()
    F.mats["eldrin_canvas"] = _canvas()
    box = F.box

    def sheet(x, y, z, w, d, angle=0):
        """A leaf lying flat, turned a little."""
        return box((x, y, z), (x + w, y + 0.15, z + d), "eldrin_paper", rot=("y", angle, (x + w / 2, y, z + d / 2)) if angle else None,
                   uv={"up": (0, 0, 16, 16)}, faces=("up",))

    def book(lo, hi, c, angle=0):
        u = c % 8 * 2
        mid = tuple((a + b) / 2 for a, b in zip(lo, hi))
        return box(lo, hi, "eldrin_spines", rot=("y", angle, mid) if angle else None,
                   uv={f: (u, 0, u + 2, 16) for f in ("north", "south", "west", "east", "up", "down")})

    def stack(x, z, n, seed, y=0.0):
        """Books lying one on another, none quite square to the next; pale page edges between the boards."""
        rng = random.Random(seed)
        out = []
        for i in range(n):
            w, d, hh = rng.choice((5, 6, 7)), rng.choice((4, 5)), rng.choice((1.4, 1.8, 2.2))
            a = rng.choice((0, 0, 22.5, -22.5))
            c = rng.randrange(8)
            out.append(book((x, y, z), (x + w, y + 0.4, z + d), c, a))
            out.append(box((x + 0.3, y + 0.4, z + 0.3), (x + w - 0.3, y + hh - 0.4, z + d - 0.3), "linen", rot=("y", a, (x + w / 2, y, z + d / 2)) if a else None))
            out.append(book((x, y + hh - 0.4, z), (x + w, y + hh, z + d), c, a))
            y += hh
        return out

    def scroll(x, y, z, length, axis="x"):
        lo, hi = (x, y, z), (x + length, y + 1.6, z + 1.6) if axis == "x" else (x + 1.6, y + 1.6, z + length)
        mid = (x + (length / 2 if axis == "x" else 0.8), y, z + (0.8 if axis == "x" else length / 2))
        tie = box((mid[0] - 0.5, y - 0.05, z - 0.05), (mid[0] + 0.5, y + 1.65, z + 1.65), "velvet_red") if axis == "x" else \
            box((x - 0.05, y - 0.05, mid[2] - 0.5), (x + 1.65, y + 1.65, mid[2] + 0.5), "velvet_red")
        return [box(lo, hi, "linen"), tie]

    def candle(x, y, z, h):
        return [box((x - 1, y, z - 1), (x + 1, y + h, z + 1), "wax"), box((x - 1.6, y, z - 1.6), (x + 1.6, y + 0.4, z + 1.6), "wax")] + F.cross((x, y + h, z), 2.4, 3.4)

    # ---- shelves of bare boards, crammed
    shelves = []
    for part in range(4):
        rng = random.Random(100 + part)
        els = [box((0, 0, 8), (1.5, 16, 16), "pine"), box((14.5, 0, 8), (16, 16, 16), "pine"), box((1.5, 0, 15), (14.5, 16, 16), "walnut")]
        for y in (0, 7.5, 15):
            els.append(box((1.5, y, 8.5), (14.5, y + 1, 15), "pine"))
        for y in (1, 8.5):
            x = 1.8
            while x < 13.5:
                kind = rng.random()
                if kind < 0.7:
                    w, h = rng.choice((1, 1.4, 1.8)), rng.choice((4, 4.8, 5.6, 6))
                    els.append(book((x, y, rng.choice((9.5, 10))), (x + w, y + h, 14.5), rng.randrange(8)))
                    x += w
                elif kind < 0.9 and x < 10:
                    for j in range(rng.randint(2, 3)):
                        els += scroll(x + (j % 2) * 0.4, y + j * 1.6, 9, 4, "z")
                    x += 2.4
                elif x < 11.5:
                    els += [box((x + 0.4, y, 10), (x + 2.8, y + 3.2, 12.4), "wool_grey"), box((x + 1, y + 3.2, 10.6), (x + 2.2, y + 4, 11.8), "leather")]
                    x += 3.2
                else:
                    break
        if part % 2:
            els.append(sheet(4, 7.5 + 1.0, 8.0, 5, 3, 22.5))
        shelves.append(els)
    F.block("castle_eldrin_shelf", "Scholar's Shelf", shelves, shape=(0, 0, 8, 16, 16, 16))

    # ---- the writing desk: planks on four legs, buried in work
    desk = [box((0, 10.5, 2), (16, 12, 15), "pine")]
    for x in (1, 13.5):
        for z in (3, 12.5):
            desk.append(box((x, 0, z), (x + 1.5, 10.5, z + 1.5), "oak"))
    desk += [box((2.5, 4, 13), (13.5, 5, 14), "oak")]
    desk += [sheet(1, 12.05, 3, 5, 6, 22.5), sheet(2.5, 12.2, 4, 5, 6, -22.5), sheet(9, 12.05, 9, 6, 5, 45), sheet(6, 12.05, 2.2, 4, 5)]
    desk += [box((4, 12, 6), (8, 12.8, 11), "leather"), box((8, 12, 6), (12, 12.8, 11), "leather"),            # the open book
             box((4.4, 12.8, 6.4), (7.9, 13.4, 10.6), "eldrin_paper", uv={"up": (0, 0, 16, 16)}), box((8.1, 12.8, 6.4), (11.6, 13.4, 10.6), "eldrin_paper", uv={"up": (0, 0, 16, 16)})]
    desk += [box((12.5, 12, 4), (14.5, 13.8, 6), "soot"), box((13, 13.6, 4.6), (13.6, 19, 5.2), "linen", rot=("x", 22.5, (13.3, 13.6, 4.9)))]
    desk += candle(2.5, 12, 12.5, 3.5) + stack(9.5, 10, 2, 5, 12) + scroll(1, 12, 1.6, 7)
    desk += [box((14.8, 6, 9), (15.9, 12, 12), "eldrin_paper", faces=("east", "west"))]                        # a leaf hanging off
    F.block("castle_eldrin_desk", "Scholar's Desk", desk, shape=(0, 0, 2, 16, 13, 15), light=11)

    stool = [box((4, 7, 4), (12, 8.5, 12), "oak")]
    for x, z in ((4.5, 4.5), (10, 4.5), (7.25, 10)):
        stool.append(box((x, 0, z), (x + 1.5, 7, z + 1.5), "pine"))
    F.block("castle_eldrin_stool", "Three-Legged Stool", stool, shape=(4, 0, 4, 12, 9, 12))

    books = [stack(2, 3, 5, 1) + stack(9, 8, 3, 2) + [sheet(8, 0.05, 1, 6, 5, 22.5)],
             stack(5, 5, 8, 3) + scroll(1, 0, 2, 8),
             stack(1, 8, 3, 4) + stack(8, 2, 4, 6) + stack(8, 10, 2, 8),
             stack(3, 4, 4, 9) + candle(5.5, 7.4, 6, 2.5) + [sheet(9, 0.05, 9, 5, 6, -22.5)]]
    F.block("castle_eldrin_books", "Heaped Books", books, shape=(1, 0, 1, 15, 10, 15))

    papers = [[sheet(1, 0.05, 2, 6, 7, 22.5), sheet(8, 0.1, 6, 5, 7, -22.5), sheet(3, 0.15, 9, 6, 5, 45)],
              [sheet(4, 0.05, 1, 6, 7, -22.5), sheet(7, 0.1, 8, 7, 6, 22.5)] + scroll(2, 0, 11, 7),
              [sheet(2, 0.05, 7, 5, 7, -45), sheet(9, 0.1, 2, 5, 6, 22.5), box((11, 0, 11), (13.5, 2, 13.5), "eldrin_paper", rot=("y", 45, (12, 1, 12)))],
              [sheet(0.5, 0.05, 0.5, 7, 6), sheet(7, 0.1, 5, 7, 8, 45), sheet(3, 0.15, 8, 5, 7, -22.5), sheet(10, 0.2, 0.5, 5, 6, -45)]]
    F.block("castle_eldrin_papers", "Strewn Papers", papers, shape=(0, 0, 0, 16, 1, 16), collide=False)

    # ---- notes pinned to the wall, tied together with red thread
    notes = []
    for part in range(4):
        rng = random.Random(200 + part)
        els = []
        pins = []
        for k, (x, y) in enumerate(((1, 8), (9, 9), (2, 1), (9.5, 1.5))):
            if rng.random() < 0.15:
                continue
            w, h = rng.choice((4.5, 5, 6)), rng.choice((5, 6))
            z = 15.6 - k * 0.05
            els.append(box((x, y, z), (x + w, y + h, z + 0.1), "eldrin_paper", rot=("z", rng.choice((0, 22.5, -22.5)), (x + w / 2, y + h / 2, z)),
                           uv={"north": (0, 0, 16, 16)}, faces=("north",)))
            pins.append((x + w / 2, y + h - 1))
            els.append(box((x + w / 2 - 0.4, y + h - 1.4, z - 0.4), (x + w / 2 + 0.4, y + h - 0.6, z), "iron"))
        if len(pins) > 1:
            (x0, y0), (x1, _) = pins[0], pins[1]
            els.append(box((x0, y0 - 0.2, 15.2), (x1, y0 + 0.1, 15.4), "velvet_red"))
        notes.append(els)
    F.block("castle_eldrin_notes", "Pinned Notes", notes, shape=(0, 0, 15, 16, 16, 16), collide=False)

    # ---- a rubble hearth: two jambs under a timber lintel, a kettle over the fire, the hood above
    jamb = [box((0, 0, 6), (16, 12, 16), "eldrin_rubble"), box((0, 12, 4), (16, 14.5, 16), "walnut")]
    left = jamb + stack(4, 6, 2, 11, 14.5)
    right = jamb + candle(8, 14.5, 9, 3)
    fire = [box((0, 0, 3), (16, 1.5, 16), "eldrin_rubble"), box((0, 1.5, 14), (16, 12, 16), "soot"), box((0, 12, 4), (16, 14.5, 16), "walnut"),
            box((2, 1.5, 7), (14, 3.5, 9), "oak", rot=("y", 22.5, (8, 2, 8))), box((2, 1.5, 10), (14, 3.5, 12), "walnut", rot=("y", -22.5, (8, 2, 11))),
            box((4, 1.5, 6), (12, 2, 13), "ember"), box((5.5, 11, 8), (6, 12, 8.5), "iron"), box((6, 7, 7), (10, 10, 11), "black_steel"),
            box((7.7, 10, 8.7), (8.3, 12, 9.3), "iron"), box((10, 8.5, 8.5), (11.5, 9.5, 9.5), "black_steel")]
    fire += F.cross((8, 2, 9), 9, 6) + F.cross((4.5, 2, 11), 5, 5) + F.cross((11.5, 2, 11), 5, 5)
    hood = [box((1, 0, 8), (15, 6, 16), "eldrin_rubble"), box((3, 6, 10), (13, 11, 16), "eldrin_rubble"), box((4, 11, 11), (12, 16, 16), "eldrin_rubble")]
    F.block("castle_eldrin_hearth", "Rubble Hearth", [left, fire, right, hood], shape=(0, 0, 3, 16, 16, 16), light=13)

    # ---- the canvas: three rows of four, part 0 at the viewer's left
    for row, bid in enumerate(("top", "mid", "low")):
        parts = [[box((0, 0, 15), (16, 16, 16), "eldrin_canvas", uv={"north": (c * 4, row * 4, c * 4 + 4, row * 4 + 4)}, faces=("north",)),
                  box((0, 0, 15.01), (16, 16, 16), "walnut", faces=("up", "down", "east", "west"))] for c in range(4)]
        F.block("castle_eldrin_canvas_" + bid, f"Star Canvas ({bid.title()})", parts, shape=(0, 0, 15, 16, 16, 16), collide=False)
