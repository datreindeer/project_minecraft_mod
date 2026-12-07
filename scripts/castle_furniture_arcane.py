"""The Magic Guild's furniture: the mage academy's benches and stills, circles and crystals, the star room, the library,
the healers' ward, the elements' halls and its lamps. Pale cool stone, violet and silver, glowing crystal: nothing of
the castle's walnut, blue and gold (dark wood only for benches and shelves). Everything faces north (front to z = 0,
the wall of a wall piece behind z = 16); left is west (x = 0). The textures are this file's own (``arc_``).

A piece two cells high is drawn whole (y to 32) and cut into lower and upper by ``tall``; the circles on the floor are
painted 32 x 32 and cut into their four quadrants (part 0 north-west, 1 north-east, 2 south-west, 3 south-east)."""
import math
import random

from PIL import Image, ImageDraw

from castle_furniture_hall import flat
from castle_furniture_keep import split

NS, WE, UD = ("north", "south"), ("west", "east"), ("down", "up")
SIDES = NS + WE
VIOLET, LILAC, SILVER, PALE, DEEP = (112, 64, 176), (190, 160, 232), (206, 212, 226), (236, 226, 255), (44, 26, 84)


# ---------------------------------------------------------------- textures

def _tex(fn, seed, noise=4, size=(16, 16)):
    """fn(x, y, rng) -> a colour, or None for a hole."""
    rng = random.Random(seed)
    img = Image.new("RGBA", size, (0, 0, 0, 0))
    px = img.load()
    for y in range(size[1]):
        for x in range(size[0]):
            c = fn(x, y, rng)
            if c is not None:
                n = rng.randint(-noise, noise)
                px[x, y] = tuple(max(0, min(255, int(v) + n)) for v in c) + (255,)
    return img


def _halves(img):
    """A 16 x 32 painting (row 31 - y of the model) as its lower and upper 16 x 16."""
    return img.crop((0, 16, 16, 32)), img.crop((0, 0, 16, 16))


def _stone(x, y, r):
    g = math.sin(x * 0.9 + y * 0.4) + math.sin(y * 1.3 - x * 0.5)
    c = (232, 230, 238) if g > 1.2 else (192, 190, 204) if g < -1.3 else (214, 212, 224)
    if (x * 7 + y * 13) % 41 == 0:
        c = (170, 166, 186)
    return c


def _ashlar(x, y, r):
    c = _stone(x, y, r)
    if y % 4 == 3 or (x + (y // 4) * 5) % 8 == 0:
        c = (150, 146, 168)
    elif y % 4 == 0:
        c = (240, 238, 246)
    return c


def _rock(x, y, r):
    k = r.random()
    c = (96, 90, 104) if k < 0.2 else (58, 54, 66) if k < 0.42 else (76, 72, 86)
    if (x * 5 + y * 3) % 17 == 0:
        c = (40, 38, 48)
    return c


def _menhir(x, y, r):
    """A standing stone: weathered grey, runnels down it, lichen."""
    g = math.sin(x * 1.7 + math.sin(y * 0.5) * 1.5)
    c = (150, 150, 160) if g > 0.75 else (104, 104, 116) if g < -0.8 else (128, 128, 140)
    if (x * 3 + y * 7) % 23 == 0:
        c = (132, 146, 110)
    return c


def _metal(base, dark, light, band=8):
    def fn(x, y, r):
        t = (x + y * 0.7) % band
        c = light if t < 1.2 else base if t < band * 0.6 else dark
        return tuple(v * 0.7 for v in dark) if y % 8 == 7 else c
    return fn


def _cloth(base, dark, light):
    def fn(x, y, r):
        if (x + y) % 4 == 0:
            return tuple((a * 3 + b) // 4 for a, b in zip(base, light))
        if (x - y) % 4 == 2:
            return tuple((a * 3 + b) // 4 for a, b in zip(base, dark))
        return base
    return fn


def _grain(x, y, r):
    """Dark, almost black-violet wood, the grain along x."""
    g = math.sin(y * 2.4 + math.sin(x * 0.45) * 1.3) + math.sin(y * 0.9 + x * 0.15)
    c = (84, 62, 70) if g > 1.1 else (40, 28, 36) if g < -1.2 else (60, 42, 50)
    if y in (5, 12) and (x + y * 3) % 11 < 5:
        c = (26, 18, 24)
    return c


def _crystal(deep, base, light, core):
    """Facets: slanting bands, a bright edge where two meet, a white glint."""
    def fn(x, y, r):
        f, g = (x + y * 2) % 8, (x * 3 - y) % 11
        c = core if f == 0 else light if f in (1, 2) else deep if f == 7 or g == 0 else base
        return (255, 255, 255) if (x * 5 + y * 3) % 31 == 0 else c
    return fn


def _ice(x, y, r):
    """Clear ice: long pale veins down it, a glint here and there (calm, so a carved shape reads)."""
    g = math.sin(x * 1.1 + math.sin(y * 0.35) * 1.4)
    c = (228, 242, 252) if g > 0.8 else (156, 198, 232) if g < -0.85 else (190, 220, 242)
    return (252, 254, 255) if (x * 5 + y * 3) % 29 == 0 else c


def _glass(x, y, r):
    k = (x + y) % 16
    return (244, 250, 255) if k in (3, 4) else (176, 196, 218) if k in (10, 11, 12) else (206, 222, 236)


def _pane(x, y, r):
    """Clear glass: nothing but its rim and a couple of glints (cut-out)."""
    if x in (0, 15) or y in (0, 15):
        return (214, 228, 240)
    return (240, 248, 255) if (x + y) in (9, 10, 21) and 2 < x < 13 else None


def _brew(x, y, r):
    w = math.sin(x * 0.9 + math.sin(y * 0.8) * 2.0) + math.sin(y * 1.1 - x * 0.4)
    c = (214, 150, 255) if w > 1.3 else (70, 26, 120) if w < -1.1 else (128, 56, 190)
    if (x % 5, y % 6) == (2, 3):
        c = (244, 220, 255)               # a bubble
    return c


def _swirl(a, b, c, core):
    """A ball of light: a bright heart, veils turning about it."""
    def fn(x, y, r):
        d = math.hypot(x - 7.5, y - 7.5)
        t = math.sin(math.atan2(y - 7.5, x - 7.5) * 2 + d * 0.9)
        if d < 2.2:
            return core
        return c if t > 0.55 else a if t < -0.5 else b
    return fn


def _coal(x, y, r):
    k = r.random()
    c = (255, 150, 220) if k < 0.14 else (196, 52, 120) if k < 0.4 else (84, 24, 70)
    return (30, 16, 30) if (x + y * 3) % 5 == 0 else c


def _patches(cols):
    """4 x 4 patches for small boxes: a glint top left, a shade bottom right."""
    img = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(img)
    for i, c in enumerate(cols):
        x, y = i % 4 * 4, i // 4 * 4
        d.rectangle([x, y, x + 3, y + 3], fill=c + (255,))
        d.point([(x + 1, y + 1), (x + 1, y + 2)], fill=tuple(min(255, v + 70) for v in c) + (255,))
        d.point([(x + 3, y + 3), (x + 2, y + 3), (x + 3, y + 2)], fill=tuple(max(0, v - 40) for v in c) + (255,))
    return img


# 0 red 1 blue 2 green 3 violet / 4 amber 5 cyan 6 pink 7 milk / 8 ink 9 orange 10 lime 11 teal / 12 moon 13 sun 14 indigo 15 earth
POTIONS = [(196, 40, 52), (52, 84, 204), (62, 150, 72), (140, 62, 206), (226, 160, 44), (70, 200, 220), (232, 120, 180), (236, 232, 222),
           (30, 26, 40), (236, 110, 36), (160, 220, 60), (36, 132, 124), (176, 182, 196), (250, 206, 90), (58, 44, 128), (132, 92, 60)]


def _scroll():
    """The ends of rolled scrolls, 4 x 4 each: the row their paper (cream, old, blue, violet), the column the same."""
    img = Image.new("RGBA", (16, 16))
    for i in range(16):
        lite = ((236, 222, 184), (212, 190, 140), (200, 214, 236), (220, 200, 240))[i // 4]
        dark, mid = tuple(v - 60 for v in lite), tuple(v - 24 for v in lite)
        for dy, row in enumerate(("DLLD", "LSSL", "LMSL", "DLLD")):
            for dx, k in enumerate(row):
                img.putpixel((i % 4 * 4 + dx, i // 4 * 4 + dy), {"D": dark, "L": lite, "M": mid, "S": (70, 50, 40)}[k] + (255,))
    return img


def _paper(x, y, r):
    c = (232, 220, 186) if (x * 3 + y * 5) % 13 else (214, 198, 158)
    return (196, 178, 136) if x in (0, 15) or y in (0, 15) else c


def _page(x, y, r):
    """An open grimoire, both pages: lines of glowing script, a sigil, the gutter down the middle."""
    if x in (7, 8):
        return (150, 132, 110)
    if x in (0, 15) or y in (0, 15):
        return (206, 190, 150)
    if 9 < x < 15 and 2 < y < 8:
        d = math.hypot(x - 12, y - 5)
        if 1.6 < d < 2.6 or (x, y) == (12, 5):
            return (150, 90, 255)
    elif y % 2 == 0 and 1 < y < 14 and (x * 7 + y * 3) % 5:
        return (120, 70, 230) if (x + y) % 3 else (190, 150, 255)
    return (240, 232, 206)


GLYPHS = (((0, -1), (0, 0), (0, 1), (1, -1)), ((-1, -1), (0, 0), (1, 1), (-1, 1)), ((0, -1), (0, 0), (1, 0), (0, 1)),
          ((-1, 0), (0, 0), (1, 0), (0, 1)), ((-1, 1), (0, 0), (1, 1), (0, -1)), ((-1, -1), (-1, 0), (0, 1), (1, 0), (1, -1)))


def _circle(seed, line, core, points, step, turn, rings=((14.2, 15.4), (9.4, 10.3)), bed=None):
    """A circle drawn on the floor, 32 x 32 (cut-out): two rings, runes between them, a star of ``points`` inside."""
    rng = random.Random(seed)
    img = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    if bed:                                                   # a ground of chalk dust or soot under the lines
        for y in range(32):
            for x in range(32):
                r = math.hypot(x - 15.5, y - 15.5)
                if r < 15.9 and (r > 9.4 or (x * 3 + y * 5) % 4 == 0):
                    img.putpixel((x, y), bed + (255,))
    pts = [(15.5 + 9.6 * math.cos(math.radians(turn + 360 / points * k)), 15.5 + 9.6 * math.sin(math.radians(turn + 360 / points * k))) for k in range(points)]
    for k in range(points):
        d.line([pts[k], pts[(k + step) % points]], fill=line + (255,))
    for y in range(32):
        for x in range(32):
            r = math.hypot(x - 15.5, y - 15.5)
            if any(a <= r < b for a, b in rings) or 2.2 <= r < 3.1:
                img.putpixel((x, y), (core if 2.2 <= r < 3.1 or r >= 14.8 else line) + (255,))
    for k in range(16):
        a = math.radians(k * 22.5 + 11)
        cx, cy = 15.5 + 12.3 * math.cos(a), 15.5 + 12.3 * math.sin(a)
        for dx, dy in rng.choice(GLYPHS):
            img.putpixel((int(round(cx + dx)), int(round(cy + dy))), core + (255,))
    d.point((15, 15), fill=core + (255,)); d.point((16, 16), fill=core + (255,))
    return [img.crop((x, y, x + 16, y + 16)) for y in (0, 16) for x in (0, 16)], pts


def _chart(seed):
    """A chart of the sky, the sheet at 2..14: night blue, a silver rule, stars joined into constellations."""
    rng = random.Random(seed)
    img = Image.new("RGBA", (16, 16), (24, 26, 66, 255))
    d = ImageDraw.Draw(img)
    for y in range(16):
        for x in range(16):
            if (x * 5 + y * 3 + seed) % 7 == 0:
                img.putpixel((x, y), (34, 38, 88, 255))
    d.rectangle([2, 2, 13, 13], outline=(150, 156, 190, 255))
    if seed % 4 == 0:
        d.ellipse([4, 4, 11, 11], outline=(70, 84, 150, 255))                       # the ecliptic
    elif seed % 4 == 1:
        d.line([(3, 8), (12, 8)], fill=(70, 84, 150, 255)); d.line([(8, 3), (8, 12)], fill=(70, 84, 150, 255))
    elif seed % 4 == 2:
        d.ellipse([9, 4, 12, 7], fill=(236, 232, 200, 255)); d.ellipse([10, 3, 13, 6], fill=(24, 26, 66, 255))   # a crescent moon
    else:
        d.arc([-2, 5, 12, 20], 270, 360, fill=(70, 84, 150, 255))
    for _ in range(2 + seed % 2):
        p = (rng.randint(4, 11), rng.randint(4, 11))
        run = [p]
        for _ in range(rng.randint(2, 3)):
            p = (max(4, min(11, p[0] + rng.randint(-3, 3))), max(4, min(11, p[1] + rng.randint(-3, 3))))
            run.append(p)
        d.line(run, fill=(110, 130, 200, 255))
        for q in run:
            d.point(q, fill=(255, 250, 220, 255))
    for _ in range(7):
        d.point((rng.randint(3, 12), rng.randint(3, 12)), fill=(190, 200, 240, 255))
    return img


def _mirror():
    """The mirror's glass, 16 x 32: violet deepening downward, slow bright veils across it, sparks."""
    img = Image.new("RGBA", (16, 32))
    rng = random.Random(41)
    for y in range(32):
        for x in range(16):
            w = math.sin(x * 0.55 + y * 0.38) + math.sin(y * 0.21 - x * 0.9)
            c = (226, 204, 255) if w > 1.45 else (168, 122, 240) if w > 0.7 else (58, 30, 118) if w < -1.2 else (106, 66, 190)
            if rng.random() < 0.035:
                c = (255, 250, 255)
            img.putpixel((x, 31 - y), c + (255,))
    return _halves(img)


def _banner():
    """The guild's banner, 16 x 32, the cloth at x 2..13, y 6..27: violet, a silver border, a tower under a star."""
    img = Image.new("RGBA", (16, 32), (0, 0, 0, 0))
    rng = random.Random(42)
    tower = {(x, 11) for x in range(5, 11)} | {(x, y) for x in range(6, 10) for y in range(12, 19)} | {(x, y) for x in range(5, 11) for y in (19, 20)}
    tower |= {(x, 21) for x in (5, 7, 8, 10)}
    holes = {(7, 12), (8, 12), (7, 13), (8, 13), (7, 16), (8, 16)}
    star = {(7, 23), (8, 23), (7, 26), (8, 26)} | {(x, y) for x in range(6, 10) for y in (24, 25)}
    for y in range(6, 28):
        for x in range(2, 14):
            if y < 10 and abs(x - 7.5) < (10 - y) * 1.1:
                continue                                       # the swallow tail
            c = VIOLET if (x + y) % 4 else (128, 78, 196)
            if x in (2, 13) or y == 27 or (y < 10 and abs(x - 7.5) < (10 - y) * 1.1 + 1):
                c = SILVER if (x + y) % 3 else (250, 252, 255)
            elif (x, y) in holes:
                c = DEEP
            elif (x, y) in tower or (x, y) in star:
                c = (150, 156, 184) if (x + 1, y) not in tower | star or (x, y - 1) not in tower | star else (236, 240, 250)
            n = rng.randint(-4, 4)
            img.putpixel((x, 31 - y), tuple(max(0, min(255, v + n)) for v in c) + (255,))
    return _halves(img)


def _glyph(kind):
    """The rune cut into a standing stone, 16 x 32 (cut-out): its strokes glowing, a dark edge to the cut."""
    img = Image.new("RGBA", (16, 32), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    runs = ([[(8, 6), (8, 25)], [(8, 9), (11, 12), (8, 15)], [(8, 18), (5, 21)]] if kind == 0 else
            [[(6, 7), (6, 25)], [(10, 7), (10, 25)], [(6, 12), (10, 16)], [(6, 19), (10, 23)]])
    for dx, col in ((1, (50, 46, 60)), (0, (150, 236, 255) if kind else (200, 150, 255))):
        for run in runs:
            d.line([(x + dx, y) for x, y in run], fill=col + (255,))
    return _halves(img)


def _target(scorch):
    def fn(x, y, r):
        d = math.hypot(x - 7.5, y - 7.5)
        if d > 7.9:
            return None
        ring = int(d / 1.6) % 2
        if scorch:
            c = (176, 60, 52) if ring else (206, 200, 196)
            burn = math.hypot(x - 9, y - 6)
            if burn < 2.3:
                return (22, 18, 18)
            if burn < 4.2 and (x + y) % 2 or (x * 7 + y * 3) % 13 == 0:
                return (64, 50, 46)
            return (236, 120, 36) if burn < 3 else c
        c = (70, 110, 190) if ring else (214, 226, 240)
        if (x * 5 + y * 7) % 9 == 0 or math.hypot(x - 5, y - 9) < 2.2:
            return (240, 250, 255)
        return (150, 206, 236) if (x - y) % 5 == 0 else c
    return fn


def _dial(x, y, r):
    """The astrolabe's face: a brass limb with its degrees, a silver net of stars, the pin."""
    d = math.hypot(x - 7.5, y - 7.5)
    if d > 7.9:
        return None
    if d > 6.2:
        return (120, 84, 30) if int(math.degrees(math.atan2(y - 7.5, x - 7.5)) // 18) % 2 else (232, 190, 96)
    if d < 1.2:
        return (60, 50, 40)
    if 3.4 < d < 4.4 or abs(x - 7.5) < 0.6 or abs(math.hypot(x - 7.5, y - 10.5) - 3.5) < 0.5:
        return SILVER
    return (176, 132, 58) if (x + y) % 3 else (206, 160, 76)


def _agate(core, band):
    """A geode cut through: the rind, a white band, banded colour, the hollow."""
    def fn(x, y, r):
        d = math.hypot((x - 7.5) * 0.85, y - 7.5) + math.sin(x * 1.3 + y * 0.7) * 0.5
        return (30, 22, 40) if d < 2.2 else core if d < 3.4 else band if d < 4.4 else PALE if d < 5.4 else band if d < 6.1 else (84, 78, 94)
    return fn


def _herb(kind):
    """A bunch of herbs hung head down: the stalks tied at the top, the heads spread below."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    stalk, leaf, head = (((98, 128, 84), (120, 150, 100), (150, 100, 220)), ((120, 140, 110), (160, 180, 150), (190, 206, 180)),
                         ((110, 96, 60), (130, 110, 70), (200, 50, 70)), ((120, 130, 70), (150, 160, 90), (244, 214, 80)))[kind]
    for i, x in enumerate((2, 4, 6, 8, 9, 11, 13)):
        d.line([(8, 2), (x, 11 + i % 3)], fill=stalk + (255,))
        d.point((x + (1 if x < 8 else -1), 8 + i % 2), fill=leaf + (255,))
        d.rectangle([x - (kind % 2), 11 + i % 3, x + 1 - (kind == 0), 14 + i % 2], fill=head + (255,))
        d.point((x, 12 + i % 3), fill=tuple(min(255, v + 50) for v in head) + (255,))
    d.rectangle([7, 0, 8, 3], fill=(170, 138, 90, 255))        # the twine
    return img


def _spark():
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.line([(8, 0), (5, 4), (9, 6), (4, 10), (8, 11), (6, 15)], fill=(150, 200, 255, 255), width=2)
    d.line([(8, 0), (5, 4), (9, 6), (4, 10), (8, 11), (6, 15)], fill=(250, 252, 255, 255))
    d.line([(9, 6), (13, 8), (11, 11)], fill=(190, 226, 255, 255)); d.line([(5, 4), (2, 6)], fill=(190, 226, 255, 255))
    return img


def _recolour(img, core, mid, outer):
    """The castle's flame in other colours."""
    out = img.copy()
    px = out.load()
    for y in range(16):
        for x in range(16):
            r, g, b, a = px[x, y]
            if a:
                px[x, y] = (core if g > 230 else mid if g > 160 else outer) + (255,)
    return out


def _textures(flame):
    wood = _tex(_grain, 301)
    mir, ban, ga, gb = _mirror(), _banner(), _glyph(0), _glyph(1)
    runes, _ = _circle(321, (150, 100, 240), (226, 204, 255), 6, 2, 0)
    summon, _ = _circle(322, (96, 58, 170), (176, 136, 255), 5, 2, -80, bed=(22, 18, 36))
    t = {"arc_stone": _tex(_stone, 302), "arc_ashlar": _tex(_ashlar, 303), "arc_rock": _tex(_rock, 304, 5), "arc_menhir": _tex(_menhir, 305, 5),
         "arc_silver": _tex(_metal((196, 202, 218), (132, 138, 160), (250, 252, 255)), 306, 3),
         "arc_copper": _tex(_metal((204, 112, 66), (130, 62, 36), (250, 180, 130)), 307, 3),
         "arc_brass": _tex(_metal((212, 168, 74), (140, 102, 36), (252, 228, 150)), 308, 3),
         "arc_violet": _tex(_cloth(VIOLET, (72, 36, 124), (160, 110, 224)), 309), "arc_lilac": _tex(_cloth(LILAC, (150, 120, 196), (226, 206, 250)), 310),
         "arc_wood_h": wood, "arc_wood_v": wood.transpose(Image.ROTATE_90),
         "arc_crystal": _tex(_crystal((110, 50, 200), (170, 104, 250), (216, 176, 255), (246, 232, 255)), 311, 3),
         "arc_crystal_blue": _tex(_crystal((40, 120, 200), (96, 190, 240), (170, 232, 255), (236, 252, 255)), 312, 3),
         "arc_ice": _tex(_ice, 313, 3),
         "arc_glass": _tex(_glass, 314, 2), "arc_pane": _tex(_pane, 315, 0), "arc_brew": _tex(_brew, 316, 3), "arc_coal": _tex(_coal, 317, 5),
         "arc_orb": _tex(_swirl((120, 60, 210), (176, 120, 250), (226, 200, 255), (255, 250, 255)), 318, 3),
         "arc_storm": _tex(_swirl((60, 110, 220), (130, 190, 250), (214, 240, 255), (255, 255, 255)), 319, 3),
         "arc_potions": _patches(POTIONS), "arc_scroll": _scroll(), "arc_paper": _tex(_paper, 320, 3), "arc_page": _tex(_page, 323, 2),
         "arc_mirror_lo": mir[0], "arc_mirror_hi": mir[1], "arc_banner_lo": ban[0], "arc_banner_hi": ban[1],
         "arc_glyph_a_lo": ga[0], "arc_glyph_a_hi": ga[1], "arc_glyph_b_lo": gb[0], "arc_glyph_b_hi": gb[1],
         "arc_target_burnt": _tex(_target(True), 324, 4), "arc_target_frost": _tex(_target(False), 325, 4), "arc_dial": _tex(_dial, 326, 3),
         "arc_agate_violet": _tex(_agate((216, 176, 255), (150, 84, 230)), 327, 3), "arc_agate_blue": _tex(_agate((190, 240, 255), (70, 160, 226)), 328, 3),
         "arc_spark": _spark(),
         "arc_flame_cold": _recolour(flame, (250, 254, 255), (150, 214, 255), (64, 132, 236)),
         "arc_flame_magic": _recolour(flame, (255, 226, 250), (226, 96, 220), (170, 36, 96))}
    for i in range(4):
        t[f"arc_rune_{i}"], t[f"arc_summon_{i}"], t[f"arc_chart_{i}"], t[f"arc_herb_{i}"] = runes[i], summon[i], _chart(330 + i), _herb(i)
    return t


# ---------------------------------------------------------------- the pieces

def register(F):
    F.mats.update(_textures(F.mats["flame"]))
    B = F.box
    ST, AS, SI, CU, BR, VI, LI, WH, WV = ("arc_" + n for n in ("stone", "ashlar", "silver", "copper", "brass", "violet", "lilac", "wood_h", "wood_v"))
    CR, CB, ICE, GL, PANE, POT, PAPER, SCROLL = ("arc_" + n for n in ("crystal", "crystal_blue", "ice", "glass", "pane", "potions", "paper", "scroll"))

    def block(bid, name, parts, **kw):
        F.block(bid, name, [flat(p) for p in parts], **kw)

    def tall(els):
        return split(els, 1)

    def pat(i):
        """The uv of patch i of a 4 x 4 sheet of patches, on every face."""
        x, y = i % 4 * 4, i // 4 * 4
        return {f: (x, y, x + 4, y + 4) for f in UD + SIDES}

    def whole(*faces):
        return {f: (0, 0, 16, 16) for f in faces}

    def turn(els, axis, angle, origin):
        """The elements turned as one about a line through origin."""
        els = flat(els if isinstance(els, list) else [els])
        for e in els:
            e["rotation"] = {"origin": [float(v) for v in origin], "axis": axis, "angle": angle}
        return els

    def sq(y0, y1, r, mat, cx=8, cz=8, **kw):
        return B((cx - r, y0, cz - r), (cx + r, y1, cz + r), mat, **kw)

    def rnd(y0, y1, r, mat, cx=8, cz=8, **kw):
        """A round of radius r, near enough: a square and the same square turned an eighth."""
        a = r * 0.82
        return [sq(y0, y1, a, mat, cx, cz, **kw), sq(y0, y1, a, mat, cx, cz, rot=("y", 45, (cx, y0, cz)), **kw)]

    def orb(cx, cy, cz, r, mat):
        """A ball: five layers stepped to its curve, the middle one eight-sided."""
        els = []
        for i in range(5):
            a0, a1 = -r + 0.4 * r * i, -r + 0.4 * r * (i + 1)
            w = math.sqrt(r * r - ((a0 + a1) / 2) ** 2) * 0.94
            els.append(sq(cy + a0, cy + a1, w, mat, cx, cz))
            if i in (1, 2, 3):
                els.append(sq(cy + a0, cy + a1, w * 0.8, mat, cx, cz, rot=("y", 45, (cx, cy, cz))))
        return els

    def ring(y0, y1, r, t, mat, cx=8, cz=8):
        """A flat square ring: outer half-width r, t thick."""
        return [B((cx - r, y0, cz - r), (cx + r, y1, cz - r + t), mat), B((cx - r, y0, cz + r - t), (cx + r, y1, cz + r), mat),
                B((cx - r, y0, cz - r + t), (cx - r + t, y1, cz + r - t), mat), B((cx + r - t, y0, cz - r + t), (cx + r, y1, cz + r - t), mat)]

    def hoop(cx, cy, r, t, z0, z1, mat):
        """An upright square ring in the x-y plane."""
        return [B((cx - r, cy + r - t, z0), (cx + r, cy + r, z1), mat), B((cx - r, cy - r, z0), (cx + r, cy - r + t, z1), mat),
                B((cx - r, cy - r + t, z0), (cx - r + t, cy + r - t, z1), mat), B((cx + r - t, cy - r + t, z0), (cx + r, cy + r - t, z1), mat)]

    def shard(cx, cz, y0, h, w, mat=CR, lean=None):
        """A crystal: a shaft and a narrower point; lean = (axis, angle) tips it about its foot."""
        els = [sq(y0, y0 + h * 0.75, w / 2, mat, cx, cz), sq(y0 + h * 0.75, y0 + h * 0.92, w * 0.34, mat, cx, cz), sq(y0 + h * 0.92, y0 + h, w * 0.16, mat, cx, cz)]
        return turn(els, lean[0], lean[1], (cx, y0, cz)) if lean else els

    def bottle(x, y, z, i, h=3, w=2):
        n = w / 2 - 0.5
        return [B((x, y, z), (x + w, y + h, z + w), POT, uv=pat(i)), B((x + n, y + h, z + n), (x + n + 1, y + h + 1, z + n + 1), GL),
                B((x + n - 0.15, y + h + 1, z + n - 0.15), (x + n + 1.15, y + h + 1.5, z + n + 1.15), "oak")]

    def flask(cx, y, cz, i, r=1.75):
        """A round-bellied flask: its liquor, the glass above it, a long neck."""
        return [sq(y, y + r, r, POT, cx, cz, uv=pat(i)), sq(y + r, y + r * 1.7, r * 0.8, GL, cx, cz), sq(y + r * 1.7, y + r * 1.7 + 2, 0.5, GL, cx, cz),
                sq(y + r * 1.7 + 2, y + r * 1.7 + 2.4, 0.75, GL, cx, cz)]

    def candle(cx, y, cz, h=3, flame="flame"):
        return [sq(y, y + h, 0.75, "wax", cx, cz), sq(y + h, y + h + 0.5, 0.15, "soot", cx, cz), F.cross((cx, y + h + 0.2, cz), 3, 3.5, flame)]

    def book(x, y, z, w, d, h, cover):
        """A closed book lying flat, its spine west."""
        return [B((x, y, z), (x + w, y + h, z + d), cover), B((x + 0.4, y + 0.3, z - 0.01), (x + w + 0.01, y + h - 0.3, z + d + 0.01), PAPER, faces=NS + ("east",)),
                B((x - 0.02, y + h * 0.3, z + 0.5), (x, y + h * 0.7, z + d - 0.5), SI, faces=("west",))]

    def scroll(x, y, z, length, i, r=0.75, axis="z"):
        """A rolled scroll lying along an axis from (x, y, z), its rolled ends showing."""
        if axis == "z":
            lo, hi, ends, rest = (x, y, z), (x + 2 * r, y + 2 * r, z + length), NS, UD + WE
        else:
            lo, hi, ends, rest = (x, y, z), (x + length, y + 2 * r, z + 2 * r), WE, UD + NS
        return [B(lo, hi, PAPER, faces=rest), B(lo, hi, SCROLL, faces=ends, uv={f: pat(i)[f] for f in ends})]

    def star(cx, cy, z, r, mat=SI):
        """A star on a north face: a square and the same turned an eighth."""
        return [B((cx - r, cy - r, z - 0.1), (cx + r, cy + r, z), mat, faces=("north",)),
                B((cx - r, cy - r, z - 0.1), (cx + r, cy + r, z), mat, faces=("north",), rot=("z", 45, (cx, cy, z)))]

    def foot(x, z, w=2, h=1, mat=SI):
        return B((x - 0.25, 0, z - 0.25), (x + w + 0.25, h, z + w + 0.25), mat)

    # ================================================================ the laboratory
    # ---- the alchemy bench (runs east-west): a stone slab on dark timber, a shelf of jars under it, the work on top
    def retort(x):
        """A burner under a retort, its beak running down to a receiver."""
        return [B((x + 0.2, 14.5, 5.2), (x + 0.6, 17.5, 5.6), "iron"), B((x + 4.4, 14.5, 5.2), (x + 4.8, 17.5, 5.6), "iron"),
                B((x + 0.2, 14.5, 9.4), (x + 0.6, 17.5, 9.8), "iron"), B((x + 4.4, 14.5, 9.4), (x + 4.8, 17.5, 9.8), "iron"),
                ring(17.2, 17.6, 2.5, 0.5, "iron", x + 2.5, 7.5),
                sq(14.5, 15.7, 1, CU, x + 2.5, 7.5), F.cross((x + 2.5, 15.6, 7.5), 2.5, 2.4, "arc_flame_magic"),
                sq(17.6, 19.3, 1.75, POT, x + 2.5, 7.5, uv=pat(2)), sq(19.3, 21, 1.75, GL, x + 2.5, 7.5), sq(21, 21.8, 1.1, GL, x + 2.5, 7.5),
                turn(B((x + 3.2, 20.6, 7), (x + 8.6, 21.6, 8), GL), "z", -22.5, (x + 3.2, 21.1, 7.5)),
                flask(x + 8.6, 14.5, 7.5, 5, 1.4)]

    def tubes(x, z):
        """A rack of test tubes."""
        els = [B((x, 14.5, z), (x + 7, 15, z + 2), WH), B((x, 15, z + 0.5), (x + 0.6, 18.5, z + 1.5), WV), B((x + 6.4, 15, z + 0.5), (x + 7, 18.5, z + 1.5), WV),
               B((x, 17.6, z + 0.2), (x + 7, 18.1, z + 1.8), WH)]
        for k, i in enumerate((0, 4, 10, 1)):
            els += [B((x + 1 + k * 1.4, 15, z + 0.6), (x + 1.8 + k * 1.4, 17, z + 1.4), POT, uv=pat(i)),
                    B((x + 1 + k * 1.4, 17, z + 0.6), (x + 1.8 + k * 1.4, 19.4, z + 1.4), GL)]
        return els

    def mortar(x, z):
        return [sq(14.5, 15, 1.2, ST, x, z), ring(15, 17, 1.9, 0.6, ST, x, z), sq(15, 16.2, 1.3, POT, x, z, uv=pat(10)),
                turn(B((x - 0.4, 16, z - 0.4), (x + 0.4, 20, z + 0.4), "arc_ashlar"), "z", -22.5, (x, 16, z))]

    def scales(x, z):
        """A balance: a silver post and beam, two brass pans on their chains, one heavier."""
        els = [sq(14.5, 15, 1.5, SI, x, z), sq(15, 20.5, 0.3, SI, x, z), B((x - 4, 20, z - 0.2), (x + 4, 20.4, z + 0.2), SI), sq(20.5, 21.3, 0.5, CR, x, z)]
        for dx, y in ((-3.6, 16.2), (3.6, 17.2)):
            els += [B((x + dx - 1.4, y, z - 1.4), (x + dx + 1.4, y + 0.3, z + 1.4), BR), B((x + dx - 0.1, y, z - 0.1), (x + dx + 0.1, 20, z + 0.1), "iron"),
                    B((x + dx - 1.3, y + 0.3, z - 0.1), (x + dx + 1.3, y + 0.5, z + 0.1), BR)]
        els += [B((x - 4.4, 16.5, z - 0.8), (x - 2.8, 17.6, z + 0.8), POT, uv=pat(13))]
        return els

    def lab(left, right, top):
        els = [B((0, 12.5, 1), (16, 14.5, 15), ST), B((0, 13.1, 0.85), (16, 13.9, 1), SI, faces=("north", "up", "down")),
               B((0, 10.5, 2), (16, 12.5, 3), WH), B((0, 10.5, 13), (16, 12.5, 14), WH), B((0, 3, 3), (16, 4, 13), WH)]
        for at, on in ((0.5, left), (13.5, right)):
            if on:
                els += [B((at, 0, 2), (at + 2, 12.5, 4), WV), B((at, 0, 12), (at + 2, 12.5, 14), WV), foot(at, 2), foot(at, 12),
                        B((at + 0.5, 3, 4), (at + 1.5, 4.5, 12), WH), B((at + 0.25, 10.5, 4), (at + 1.75, 12.5, 12), WH)]
        return els + top

    under_a = [bottle(3, 4, 5, 3, 4, 3), bottle(7, 4, 6, 8, 3), bottle(10, 4, 4.5, 6, 5, 2.5), book(5, 4, 9.5, 5, 3, 1.2, VI), book(5.4, 5.2, 9.7, 4.5, 2.6, 1, "velvet_red")]
    under_b = [B((2, 4, 5), (8, 8, 11), WH), ring(8, 8.6, 3.2, 0.7, WV, 5, 8), sq(7.2, 7.6, 2.5, "arc_coal", 5, 8), bottle(10, 4, 6, 9, 4, 3), bottle(13.5, 4, 5, 1)]
    block("castle_arcane_alchemy_bench", "Arcane Alchemy Bench", [
        lab(True, True, [retort(1), mortar(13.2, 4), bottle(11, 14.5, 11, 0), bottle(13.3, 14.5, 11.5, 3, 4), bottle(2, 14.5, 11.5, 4, 2.5)] + under_a),
        lab(True, False, [retort(3), tubes(4, 11.5), bottle(1.5, 14.5, 3, 6, 2.5)] + under_b),
        lab(False, False, [scales(8, 9), book(2, 14.5, 3, 5, 3.5, 1.2, VI), mortar(12.5, 4.5), bottle(1, 14.5, 11.5, 11), bottle(13, 14.5, 12, 9, 2.5)] + under_a),
        lab(False, True, [flask(4.5, 14.5, 9, 3, 2.6), tubes(7, 11.5), candle(12.5, 14.5, 4.5), book(6, 14.5, 3, 4.5, 3, 1, "velvet_blue"),
                          book(6.3, 15.5, 3.2, 4, 2.6, 1, VI), bottle(1, 14.5, 3.5, 0, 2)] + under_b)],
        shape=(0, 0, 1, 16, 14.5, 15))

    # ---- the alembic: a copper pot over a burner, its head and swan neck, the receiver catching the drip
    alembic = [rnd(0, 1.5, 7, ST), sq(1.5, 2, 6.5, AS),
               [B((x, 2, z), (x + 0.7, 7, z + 0.7), "iron") for x, z in ((2.2, 4.2), (8.6, 4.2), (2.2, 10.6), (8.6, 10.6))],
               ring(6.6, 7.2, 3.7, 0.7, "iron", 5.75, 7.75),
               sq(2, 3.2, 1.3, "iron", 5.75, 7.75), sq(3.2, 3.8, 1.6, "arc_coal", 5.75, 7.75), F.cross((5.75, 3.6, 7.75), 3.5, 3.4, "arc_flame_magic"),
               rnd(7.2, 12.5, 3.8, CU, 5.75, 7.75), sq(6.8, 7.2, 2.2, CU, 5.75, 7.75), ring(9.4, 10.2, 3.35, 0.4, BR, 5.75, 7.75),
               rnd(12.5, 14, 2.9, CU, 5.75, 7.75), sq(14, 16, 1.7, CU, 5.75, 7.75), sq(16, 17.5, 2.3, CU, 5.75, 7.75), sq(17.5, 18.3, 1.5, CU, 5.75, 7.75),
               sq(18.3, 19, 0.6, BR, 5.75, 7.75),
               B((7.5, 16.2, 7.25), (9, 17.2, 8.25), CU), turn(B((8.6, 16.2, 7.25), (13.6, 17.2, 8.25), CU), "z", -22.5, (8.6, 16.7, 7.75)),
               B((12.5, 8.5, 7.25), (13.5, 15, 8.25), CU), B((12.3, 11, 7.05), (13.7, 11.6, 8.45), BR), B((12.7, 7.6, 7.45), (13.3, 8.5, 8.05), BR),
               sq(2, 2.6, 1.6, SI, 13, 7.75), sq(2.6, 5, 2.1, POT, 13, 7.75, uv=pat(3)), sq(5, 6.4, 2.1, GL, 13, 7.75), sq(6.4, 7.4, 1.2, GL, 13, 7.75),
               sq(7.4, 7.8, 1.5, GL, 13, 7.75), bottle(10.5, 2, 12, 5, 2.5), bottle(2, 2, 12.5, 4, 2, 1.6)]
    block("castle_arcane_alembic", "Arcane Alembic", [alembic], shape=(1, 0, 1, 15, 16, 15), light=6)

    # ---- the potion shelf: two shelves on the wall, on silver brackets
    def potions(seed):
        rng = random.Random(seed)
        els = [B((1, 1, 15.25), (15, 15.5, 16), WH), B((0.5, 15, 14.75), (15.5, 16, 16), WH), B((1, 2, 11), (15, 3, 15.25), WH), B((1, 9, 11), (15, 10, 15.25), WH),
               B((1, 3, 14.9), (15, 9, 15.25), VI, faces=("north",)), B((1, 10, 14.9), (15, 15, 15.25), VI, faces=("north",)), star(8, 15.5, 14.75, 0.6)]
        for x in (2.5, 12.5):
            els += [B((x, 0.5, 11.5), (x + 1, 2, 15.25), SI), B((x, 0, 14.25), (x + 1, 0.5, 15.25), SI), B((x, 7.5, 11.5), (x + 1, 9, 15.25), SI),
                    B((x, 6.5, 14), (x + 1, 7.5, 15.25), SI)]
        for y in (3, 10):
            x = 1.4 + rng.random()
            while x < 12.6:
                w = rng.choice((1.5, 2, 2, 2.5))
                h = rng.choice((2, 2.5, 3, 3.5)) if y == 10 else rng.choice((2.5, 3, 4))
                kind = rng.random()
                if kind < 0.2:
                    els += flask(x + 1.2, y, 12.8, rng.randrange(12), 1.2)
                    w = 2.4
                elif kind < 0.3 and seed % 2:
                    els += [B((x, y, 12), (x + 2, y + 2.4, 14), GL), B((x - 0.1, y + 2.4, 11.9), (x + 2.1, y + 2.9, 14.1), "leather")]   # a jar tied down
                    w = 2
                else:
                    els += bottle(x, y, 12.9 - w / 2, rng.randrange(12), h, w)
                x += w + rng.choice((0.5, 0.75, 1.25))
        if seed % 4 == 3:
            els += candle(13.6, 10, 12.5, 2.2)
        return els
    block("castle_arcane_potion_shelf", "Arcane Potion Shelf", [potions(s) for s in (511, 512, 517, 519)], shape=(0.5, 0, 11, 15.5, 16, 16))

    # ---- the cauldron: a black pot on three legs over embers, a violet brew bubbling to the brim
    cauldron = [ring(0, 1.2, 5.5, 2, "arc_rock"), sq(0.2, 1.6, 3.4, "arc_coal"), F.cross((8, 1, 8), 6, 3, "arc_flame_magic"),
                [B((x, 0, z), (x + 1.4, 4, z + 1.4), "iron") for x, z in ((2.6, 2.6), (12, 2.6), (2.6, 12), (12, 12))],
                sq(3, 4, 4.2, "iron"), rnd(4, 10, 6.4, "iron"), sq(10, 11, 4.6, "iron"), ring(11, 12.6, 5.6, 1.1, "iron"), ring(10.6, 11, 6, 1.5, "black_steel"),
                sq(11.6, 12.1, 4.5, "arc_brew", faces=("up",)),
                [sq(12.1, 12.1 + h, r, "arc_brew", x, z) for x, z, r, h in ((6, 6.5, 0.9, 0.7), (9.6, 9, 1.1, 0.9), (10, 5.6, 0.6, 0.5), (6.4, 10.2, 0.6, 0.4))],
                sq(13.6, 14.2, 0.4, "arc_orb", 7.2, 8.6), sq(15, 15.5, 0.3, "arc_orb", 9.4, 6.6), sq(16.4, 16.8, 0.25, "arc_orb", 8, 9.4),
                B((1, 8, 7), (1.8, 10.5, 9), "iron"), B((14.2, 8, 7), (15, 10.5, 9), "iron"),
                turn(B((10, 9, 7.6), (10.8, 19, 8.4), WV), "z", -22.5, (10.4, 11, 8)), turn(B((9.7, 18.4, 7.4), (11.1, 19.4, 8.6), WV), "z", -22.5, (10.4, 11, 8))]
    block("castle_arcane_cauldron", "Arcane Cauldron", [cauldron], shape=(1.5, 0, 1.5, 14.5, 12.6, 14.5), light=8)

    # ================================================================ scrying and focus
    # ---- the crystal ball: a round table under a violet cloth, a silver claw holding the ball
    ball = [rnd(0, 1, 4.6, WH), sq(1, 2, 2.2, WV), sq(2, 8, 1.2, WV), rnd(4.4, 5.6, 2, SI), sq(8, 9, 2.6, WV), rnd(9, 10.2, 7, WH),
            ring(9.3, 9.9, 5.8, 0.3, SI), sq(10.2, 10.45, 4.6, VI),
            [B((x, 7.4, z), (x + w, 10.3, z + d), VI) for x, z, w, d in ((3.4, 3.2, 9.2, 0.25), (3.4, 12.55, 9.2, 0.25), (3.2, 3.4, 0.25, 9.2), (12.55, 3.4, 0.25, 9.2))],
            [B((x, 6.9, z), (x + w, 7.4, z + d), SI) for x, z, w, d in ((3.4, 3.15, 9.2, 0.3), (3.4, 12.55, 9.2, 0.3), (3.15, 3.4, 0.3, 9.2), (12.55, 3.4, 0.3, 9.2))],
            rnd(10.45, 11.2, 2.6, SI), sq(11.2, 12, 1.2, SI),
            [B((8 + dx * 2.2 - 0.4, 12, 8 + dz * 2.2 - 0.4), (8 + dx * 2.2 + 0.4, 14.4, 8 + dz * 2.2 + 0.4), SI) for dx in (-1, 1) for dz in (-1, 1)],
            [B((8 + dx * 2.2 - 0.9, 11.6, 8 + dz * 2.2 - 0.9), (8 + dx * 2.2 + 0.9, 12.2, 8 + dz * 2.2 + 0.9), SI) for dx in (-1, 1) for dz in (-1, 1)],
            orb(8, 15.6, 8, 3.5, "arc_orb")]
    block("castle_arcane_crystal_ball", "Arcane Crystal Ball", [ball], shape=(2, 0, 2, 14, 10.5, 14), light=10)

    # ---- the focus: a great crystal standing in silver claws on a plinth of pale stone, lesser crystals about it
    focus = [sq(0, 2, 7.5, ST), sq(2, 3.5, 6.5, AS), sq(3.5, 11, 4.5, AS), ring(6.5, 7.6, 4.8, 0.4, SI), sq(11, 12.5, 5.5, ST), sq(12.5, 14, 6.5, ST),
             ring(13, 13.6, 6.7, 0.3, SI),
             [B(lo, hi, CR, faces=(f,)) for f, lo, hi in (("north", (7.4, 4.2, 3.4), (8.6, 10.4, 3.5)), ("south", (7.4, 4.2, 12.5), (8.6, 10.4, 12.6)),
                                                         ("west", (3.4, 4.2, 7.4), (3.5, 10.4, 8.6)), ("east", (12.5, 4.2, 7.4), (12.6, 10.4, 8.6)))],
             [B((8 + dx * 3.6 - 0.6, 14, 8 + dz * 3.6 - 0.6), (8 + dx * 3.6 + 0.6, 18.5, 8 + dz * 3.6 + 0.6), SI) for dx in (-1, 1) for dz in (-1, 1)],
             [B((8 + dx * 2.9 - 0.6, 18.5, 8 + dz * 2.9 - 0.6), (8 + dx * 2.9 + 0.6, 20, 8 + dz * 2.9 + 0.6), SI) for dx in (-1, 1) for dz in (-1, 1)],
             sq(14, 15, 3.4, SI),
             sq(15, 26, 2.6, CR), sq(15, 26, 2.1, CR, rot=("y", 45, (8, 16, 8))), sq(26, 28.5, 1.8, CR), sq(28.5, 30.5, 1, CR), sq(30.5, 31.6, 0.4, CR),
             shard(8, 8, 15, 11, 2.4, CR, ("z", 22.5)), shard(8, 8, 15, 10, 2.2, CR, ("z", -22.5)),
             shard(8, 8, 15, 10.5, 2.2, CR, ("x", 22.5)), shard(8, 8, 15, 9, 2.4, CR, ("x", -22.5)),
             shard(2.2, 3, 14, 4, 1.2), shard(13.4, 12.6, 14, 5, 1.4), shard(13, 3, 14, 2.6, 1), shard(2.8, 13, 14, 3, 1)]
    block("castle_arcane_focus", "Arcane Focus", tall(focus), shape=(0.5, 0, 0.5, 15.5, 16, 15.5), light=14)

    # ---- the circles: drawn on the floor, two blocks across (part 0 north-west, 1 north-east, 2 south-west, 3 south-east)
    def plane(tex):
        return B((0, 0, 0), (16, 0.12, 16), tex, faces=("up",), shade=False)
    block("castle_arcane_rune_circle", "Arcane Rune Circle", [[plane(f"arc_rune_{i}")] for i in range(4)], shape=(0, 0, 0, 16, 1, 16), light=7, collide=False)

    _, pts = _circle(322, (0, 0, 0), (0, 0, 0), 5, 2, -80)
    summon = [[plane(f"arc_summon_{i}")] for i in range(4)]
    for k, (x, z) in enumerate(pts):
        x, z = 15.5 + (x - 15.5) * 1.33 + 0.5, 15.5 + (z - 15.5) * 1.33 + 0.5
        h = (4, 2.5, 3.5, 2, 3)[k]
        summon[(x >= 16) + 2 * (z >= 16)] += flat([sq(0.1, 0.5, 1.3, "soot", x % 16, z % 16), candle(x % 16, 0.5, z % 16, h),
                                                  B((x % 16 + 0.75, 0.5, z % 16 - 0.3), (x % 16 + 1.1, 0.5 + h * 0.5, z % 16 + 0.3), "wax")])
    summon[1] += flat([sq(0.1, 1.1, 1.1, "linen", 3, 12), sq(1.1, 2.3, 1.3, "linen", 3, 12), B((2.1, 1.3, 10.65), (2.7, 1.9, 10.75), "soot", faces=("north",)),
                       B((3.3, 1.3, 10.65), (3.9, 1.9, 10.75), "soot", faces=("north",))])                       # a skull
    summon[2] += flat([sq(0.1, 0.9, 1.6, "black_steel", 12, 4), sq(0.9, 1.1, 1.2, "arc_coal", 12, 4, faces=("up",))])   # a bowl of offerings
    block("castle_arcane_summoning_circle", "Arcane Summoning Circle", summon, shape=(0, 0, 0, 16, 1, 16), light=5, collide=False)

    # ================================================================ the star room
    # ---- the orrery: the sun in a cage of rings, the planets on their arms, on a turned pedestal
    orrery = [rnd(0, 1.5, 6.5, ST), rnd(1.5, 3, 5, ST), sq(3, 4, 2.6, WV), sq(4, 13, 1.4, WV), rnd(6.5, 8, 2.4, BR), rnd(10, 10.8, 2, SI), rnd(12.6, 14.2, 3.2, BR),
              B((1, 14.2, 7.4), (15, 15.2, 8.6), BR), B((1, 15.2, 7.4), (2, 22.6, 8.6), BR), B((14, 15.2, 7.4), (15, 22.6, 8.6), BR),
              B((0.6, 21.4, 7.1), (2.4, 23, 8.9), SI), B((13.6, 21.4, 7.1), (15.4, 23, 8.9), SI),
              hoop(8, 22.2, 6.3, 0.7, 7.65, 8.35, SI), ring(21.9, 22.5, 6.3, 0.7, BR),
              turn(ring(21.9, 22.5, 5.2, 0.6, SI), "z", 22.5, (8, 22.2, 8)), turn(ring(21.9, 22.5, 4.2, 0.5, BR), "x", -22.5, (8, 22.2, 8)),
              sq(15.2, 29.4, 0.3, BR), sq(29.4, 30.6, 0.7, CR),
              sq(20.6, 23.8, 1.6, POT, uv=pat(13)), sq(20.6, 23.8, 1.6, POT, uv=pat(13), rot=("y", 45, (8, 22, 8))), sq(20.2, 24.2, 1, POT, uv=pat(13)),
              B((8, 23.6, 7.8), (12.4, 24, 8.2), BR), B((11.8, 23, 7.2), (13.4, 24.6, 8.8), POT, uv=pat(1)),
              B((7.8, 20.4, 3.4), (8.2, 20.8, 8), BR), B((7.3, 19.9, 2.4), (8.7, 21.3, 3.8), POT, uv=pat(0)),
              turn([B((3, 25, 7.8), (8, 25.4, 8.2), BR), B((2.2, 24.4, 7.1), (4, 26.2, 8.9), POT, uv=pat(2)), B((1.2, 26.4, 7.6), (2, 27.2, 8.4), POT, uv=pat(12)),
                    B((1.5, 25.4, 7.9), (2.4, 26.6, 8.1), BR)], "y", 45, (8, 25, 8)),
              turn([B((7.8, 18.6, 8), (8.2, 19, 12.6), BR), B((7, 17.8, 11.6), (9, 19.8, 13.6), POT, uv=pat(4)),
                    B((6, 18.6, 10.6), (10, 19, 14.6), SI)], "y", 22.5, (8, 18.8, 8))]
    block("castle_arcane_orrery", "Arcane Orrery", tall(orrery), shape=(1.5, 0, 1.5, 14.5, 16, 14.5))

    # ---- the star chart: night-blue vellum hung on the wall between two silver-tipped rods
    def chart(i):
        return [B((2, 2, 15.5), (14, 14, 15.7), f"arc_chart_{i}", faces=("north",)), B((2, 2, 15.5), (14, 14, 15.7), PAPER, faces=UD + WE + ("south",)),
                B((1.5, 13.6, 15), (14.5, 14.6, 16), WH), B((1.5, 1.4, 15), (14.5, 2.4, 16), WH),
                [B((x, y - 0.15, 14.85), (x + 0.7, y + 1.15, 16), SI) for x in (0.8, 14.5) for y in (13.6, 1.4)],
                B((4, 14.6, 15.6), (4.3, 15.6, 15.9), SI), B((11.7, 14.6, 15.6), (12, 15.6, 15.9), SI), B((4, 15.4, 15.6), (12, 15.7, 15.9), SI),
                B((7.5, 15.2, 15.3), (8.5, 16, 16), "iron"),
                B((6.5, 0.2, 15.4), (9.5, 1.4, 15.6), VI, faces=("north",)), B((7.6, 0.5, 15.3), (8.4, 1.1, 15.4), SI, faces=("north",))]
    block("castle_arcane_star_chart", "Arcane Star Chart", [chart(i) for i in range(4)], shape=(1, 0, 14.5, 15, 16, 16), collide=False)

    # ---- the astrolabe: a brass disc with its silver net and rule, hung in a stand
    astro = [rnd(0, 1.2, 5, ST), sq(1.2, 2, 3, WV), sq(2, 3, 1.6, SI), B((7.4, 3, 7.4), (8.6, 5.5, 8.6), WV), rnd(4, 4.8, 1.6, SI),
             B((1.6, 5.5, 7.3), (14.4, 6.6, 8.7), WV), B((1.6, 6.6, 7.4), (2.8, 21, 8.6), WV), B((13.2, 6.6, 7.4), (14.4, 21, 8.6), WV),
             B((1.6, 21, 7.3), (14.4, 22.2, 8.7), WV), B((1.3, 22.2, 7.2), (3.1, 23, 8.8), SI), B((12.9, 22.2, 7.2), (14.7, 23, 8.8), SI), sq(22.2, 23.6, 0.8, SI),
             B((7.7, 19.6, 7.7), (8.3, 21, 8.3), "iron"), hoop(8, 19.2, 1.1, 0.35, 7.8, 8.2, SI),
             B((3.4, 10.6, 7.6), (12.6, 15.4, 8.4), BR), B((4.6, 9.2, 7.6), (11.4, 16.8, 8.4), BR), B((6, 8.4, 7.6), (10, 17.6, 8.4), BR),
             B((3.4, 8.4, 7.5), (12.6, 17.6, 8.5), "arc_dial", faces=NS, uv=whole(*NS)),
             turn(B((3.4, 12.6, 7.1), (12.6, 13.4, 7.5), SI), "z", 22.5, (8, 13, 7.3)), B((7.4, 12.4, 6.9), (8.6, 13.6, 7.5), SI),
             turn(B((3.4, 12.6, 8.5), (12.6, 13.4, 8.9), SI), "z", -22.5, (8, 13, 8.7))]
    block("castle_arcane_astrolabe", "Arcane Astrolabe", [astro], shape=(3, 0, 3, 13, 16, 13))

    # ================================================================ the library
    # ---- the scroll rack: nine pigeonholes of rolled scrolls
    def rack(seed):
        rng = random.Random(seed)
        els = [B((1, 0, 6), (15, 1.5, 16), WH), B((1, 15, 6), (15, 16, 16), WH), B((0.5, 16, 5.5), (15.5, 17, 16), WH), B((1, 1.5, 6), (2, 15, 16), WV),
               B((14, 1.5, 6), (15, 15, 16), WV), B((2, 1.5, 15), (14, 15, 16), WV), B((2, 1.5, 14.6), (14, 15, 15), "soot", faces=("north",)),
               B((5.7, 1.5, 6.3), (6.3, 15, 15), WV), B((9.7, 1.5, 6.3), (10.3, 15, 15), WV), B((2, 5.6, 6.3), (14, 6.2, 15), WH), B((2, 10.3, 6.3), (14, 10.9, 15), WH),
               B((0.8, 0, 5.8), (2.2, 1, 7), SI), B((13.8, 0, 5.8), (15.2, 1, 7), SI), star(8, 16.5, 5.5, 0.5)]
        for row, y in enumerate((1.5, 6.2, 10.9)):
            for col, x in enumerate((2, 6.3, 10.3)):
                n = rng.choice((0, 2, 3, 3, 4, 5)) if seed % 4 == 3 else rng.choice((2, 3, 4, 5, 5))
                for k in range(n):
                    sx, sy = x + 0.2 + (k % 2) * 1.7, y + (k // 2) * 1.35
                    if k == 4:
                        sx = x + 1.0
                    els += scroll(sx, sy, 6.4 + rng.choice((0, 0.4, 0.9, 1.4)), 8, rng.randrange(16), 0.7)
        if seed % 4 in (1, 3):
            els += scroll(3, 17, 7.5, 9, 9, 0.75, "x") + [B((6.6, 16.95, 7.45), (7.6, 18.55, 9.05), VI)]
        if seed % 4 == 2:
            els += book(8, 17, 7.5, 5, 3.5, 1.2, VI) + candle(4, 17, 9, 2.5)
        return els
    block("castle_arcane_scroll_rack", "Arcane Scroll Rack", [rack(s) for s in (540, 541, 542, 543)], shape=(1, 0, 6, 15, 16, 16))

    # ---- the tome stand: a grimoire lying open on a silver-bound lectern, its script alight, motes rising from it
    desk_o = (8, 14, 8)
    tome = [rnd(0, 1.5, 5.5, ST), sq(1.5, 2.5, 3.6, AS), sq(2.5, 3.5, 2.4, SI), sq(3.5, 12, 1.5, WV), rnd(6.5, 7.8, 2.2, SI), sq(12, 13, 2.4, SI),
            turn([B((1.5, 13.4, 2.5), (14.5, 14.6, 12.5), WH), B((1.5, 14.6, 2.5), (14.5, 15.6, 3.3), SI),                                 # the desk, its lip
                  B((1.2, 13.2, 2.2), (2.2, 14.9, 3.2), SI), B((13.8, 13.2, 2.2), (14.8, 14.9, 3.2), SI),
                  B((1.2, 13.2, 11.8), (2.2, 14.9, 12.8), SI), B((13.8, 13.2, 11.8), (14.8, 14.9, 12.8), SI),
                  B((2.2, 14.6, 3.5), (13.8, 15.1, 11.5), VI),                                                                             # the cover
                  B((2.6, 15.1, 3.8), (7.8, 16, 11.2), PAPER, faces=SIDES), B((8.2, 15.1, 3.8), (13.4, 16, 11.2), PAPER, faces=SIDES),
                  B((2.6, 15.1, 3.8), (13.4, 16, 11.2), "arc_page", faces=("up",), uv={"up": (0, 0, 16, 16)}),
                  B((7.6, 14.9, 3.5), (8.4, 16.05, 11.5), VI, faces=NS), B((9.6, 16, 2.6), (10.2, 16.1, 11), "velvet_red", faces=("up", "north"))],
                 "x", -22.5, desk_o),
            sq(18.5, 19.3, 0.4, "arc_orb", 6, 7), sq(20.5, 21.1, 0.3, "arc_orb", 10, 8.5), sq(22.4, 23, 0.35, "arc_orb", 7.6, 9.6), sq(24.2, 24.6, 0.2, "arc_orb", 9, 7.4),
            B((12.6, 2.5, 11), (13.4, 3, 11.8), SI), candle(13, 1.5, 12.4, 2.6)]
    block("castle_arcane_tome_stand", "Arcane Tome Stand", [tome], shape=(2, 0, 2, 14, 16, 14), light=6)

    # ---- the floating books: a low rune-cut plinth, three tomes turning in the air above it
    floating = [sq(0, 1.5, 6, ST), sq(1.5, 3.2, 5, AS), sq(3.2, 4, 5.6, ST), ring(4, 4.15, 4.4, 0.6, CR), sq(4, 4.15, 1.2, CR),
                [B(lo, hi, CR, faces=(f,)) for f, lo, hi in (("north", (6, 1.9, 2.9), (10, 2.8, 3)), ("west", (2.9, 1.9, 6), (3, 2.8, 10)))],
                turn(book(4.5, 8, 5.5, 7, 5, 1.8, VI), "y", 22.5, (8, 8, 8)), turn(book(5, 10.6, 5.8, 6.5, 4.6, 1.5, "velvet_blue"), "y", -22.5, (8, 10, 8)),
                turn(book(5.2, 13.4, 6, 5.6, 4, 1.4, "velvet_red"), "z", 22.5, (8, 14, 8)),
                sq(5.6, 6.1, 0.3, "arc_orb", 5, 6), sq(6.6, 7, 0.25, "arc_orb", 10.5, 9.5), sq(12.4, 12.8, 0.25, "arc_orb", 12, 5), sq(16.4, 16.9, 0.3, "arc_orb", 6, 10)]
    block("castle_arcane_floating_books", "Arcane Floating Books", [floating], shape=(2, 0, 2, 14, 4, 14))

    # ---- the writing desk: a gallery of pigeonholes, the ink and quill, a scroll half read, a crystal lamp
    desk = [B((0.5, 12, 2), (15.5, 13.5, 14), WH), B((0.5, 12.4, 1.85), (15.5, 13, 2), SI, faces=("north", "up", "down")),
            B((2, 13.5, 3), (10.5, 13.6, 10), VI, faces=("up",)), B((3, 10.5, 3.2), (9.5, 12, 4), WH), B((1.5, 10.5, 12.5), (14.5, 12, 13.3), WH),
            [B((x, 0, z), (x + 1.6, 12, z + 1.6), WV) for x in (1, 13.4) for z in (2.6, 11.8)], [foot(x, z, 1.6) for x in (1, 13.4) for z in (2.6, 11.8)],
            B((1.4, 3, 4.2), (2.2, 4, 11.8), WH), B((9.6, 6.5, 3.2), (14.6, 12, 12.6), WH), B((10, 7, 3), (14.2, 9, 3.2), WV), B((10, 9.5, 3), (14.2, 11.5, 3.2), WV),
            B((11.7, 7.7, 2.7), (12.5, 8.3, 3), SI), B((11.7, 10.2, 2.7), (12.5, 10.8, 3), SI),
            B((0.5, 13.5, 13.4), (15.5, 19.5, 14), WH), B((0.5, 13.5, 11), (1.1, 19.5, 13.4), WV), B((14.9, 13.5, 11), (15.5, 19.5, 13.4), WV),
            B((0.5, 19.5, 10.6), (15.5, 20.3, 14), WH), B((5.2, 13.5, 11), (5.7, 19.5, 13.4), WV), B((10.3, 13.5, 11), (10.8, 19.5, 13.4), WV),
            B((1.1, 16.3, 11), (14.9, 16.8, 13.4), WH), B((0.9, 20.3, 12.6), (2.1, 21.3, 13.8), SI), B((13.9, 20.3, 12.6), (15.1, 21.3, 13.8), SI),
            [scroll(x, y, 10.9, 2.5, i, 0.65) for x, y, i in ((1.4, 13.5, 0), (3, 13.5, 5), (2.2, 14.8, 12), (6.2, 16.8, 8), (8, 16.8, 2), (11.2, 13.5, 13),
                                                              (12.8, 13.5, 4), (11.4, 16.8, 9))],
            bottle(6.4, 13.5, 11.3, 3, 1.6, 1.4), bottle(8.4, 13.5, 11.3, 8, 1.4, 1.4), book(1.6, 16.8, 11, 3, 2.4, 0.9, "velvet_red"),
            B((2.6, 13.6, 3.8), (8, 13.75, 9.4), "arc_page", faces=("up",), uv={"up": (8, 0, 16, 16)}), B((2.6, 13.6, 3.8), (8, 13.75, 9.4), PAPER, faces=SIDES),
            scroll(2.4, 13.6, 9.2, 6, 4, 0.6, "x"),
            sq(13.5, 15, 0.8, "soot", 10.2, 4.6), ring(15, 15.3, 1, 0.3, SI, 10.2, 4.6),
            turn([B((9.9, 15, 4.3), (10.3, 20.5, 4.7), "linen"), B((9.5, 17, 4.4), (10.9, 20.8, 4.6), "linen")], "z", -22.5, (10.2, 15, 4.5)),
            rnd(13.5, 14, 1.5, SI, 13, 6.5), sq(14, 16.5, 0.35, SI, 13, 6.5), ring(16.5, 17, 1.1, 0.3, SI, 13, 6.5), shard(13, 6.5, 16.6, 4, 1.5),
            [B((13 + dx * 0.9 - 0.15, 17, 6.5 + dz * 0.9 - 0.15), (13 + dx * 0.9 + 0.15, 19, 6.5 + dz * 0.9 + 0.15), SI) for dx in (-1, 1) for dz in (-1, 1)]]
    block("castle_arcane_desk", "Arcane Desk", [desk], shape=(0.5, 0, 2, 15.5, 13.5, 14), light=6)

    # ================================================================ staves, wands and herbs
    # ---- the staff rack: staves leaning in a rack against the wall, each with its own head
    def staff(x, kind, h):
        z = 12.2
        els = [B((x - 0.4, 1, z - 0.4), (x + 0.4, h, z + 0.4), WV if kind % 2 == 0 else "oak"), sq(0.8, 1.6, 0.55, SI, x, z), sq(h - 3, h - 2.5, 0.6, SI, x, z)]
        if kind == 0:      # a violet crystal in four silver claws
            els += [sq(h, h + 0.6, 0.9, SI, x, z), shard(x, z, h + 0.4, 4.4, 1.5),
                    [B((x + dx * 0.9 - 0.15, h + 0.6, z + dz * 0.9 - 0.15), (x + dx * 0.9 + 0.15, h + 2.6, z + dz * 0.9 + 0.15), SI) for dx in (-1, 1) for dz in (-1, 1)]]
        elif kind == 1:    # a silver crescent moon
            els += [B((x - 1.6, h, z - 0.3), (x + 1.6, h + 0.7, z + 0.3), SI), B((x - 2.2, h + 0.7, z - 0.3), (x - 1.3, h + 3, z + 0.3), SI),
                    B((x + 1.3, h + 0.7, z - 0.3), (x + 2.2, h + 3, z + 0.3), SI), B((x - 1.8, h + 3, z - 0.3), (x - 1.1, h + 4, z + 0.3), SI),
                    B((x + 1.1, h + 3, z - 0.3), (x + 1.8, h + 4, z + 0.3), SI), sq(h + 1.5, h + 2.7, 0.6, CB, x, z)]
        elif kind == 2:    # a gnarled crook holding a blue stone
            els += [B((x - 0.5, h, z - 0.5), (x + 0.5, h + 3.4, z + 0.5), WV), B((x - 0.5, h + 3.4, z - 0.5), (x + 2.6, h + 4.3, z + 0.5), WV),
                    B((x + 1.8, h + 1.6, z - 0.5), (x + 2.6, h + 3.4, z + 0.5), WV), B((x + 0.6, h + 1.4, z - 0.5), (x + 1.7, h + 2.5, z + 0.5), CB),
                    B((x + 0.9, h + 0.9, z - 0.3), (x + 2.2, h + 1.6, z + 0.3), WV)]
        elif kind == 3:    # a ball of storm in a ring
            els += [hoop(x, h + 2, 1.9, 0.45, z - 0.3, z + 0.3, BR), sq(h + 1.1, h + 2.9, 0.9, "arc_storm", x, z)]
        elif kind == 4:    # a flame-red stone under a silver spike
            els += [sq(h, h + 0.5, 0.8, SI, x, z), sq(h + 0.5, h + 2.4, 1, POT, x, z, uv=pat(0)), sq(h + 2.4, h + 2.9, 0.7, SI, x, z), sq(h + 2.9, h + 4.6, 0.3, SI, x, z)]
        else:              # a star of ice
            els += [sq(h, h + 3.6, 0.45, ICE, x, z), B((x - 1.8, h + 1.4, z - 0.4), (x + 1.8, h + 2.2, z + 0.4), ICE),
                    turn(B((x - 1.5, h + 1.4, z - 0.35), (x + 1.5, h + 2.2, z + 0.35), ICE), "z", 45, (x, h + 1.8, z)),
                    turn(B((x - 1.5, h + 1.4, z - 0.35), (x + 1.5, h + 2.2, z + 0.35), ICE), "z", -45, (x, h + 1.8, z))]
        return els

    def staves(kinds):
        els = [B((0.5, 0, 9.5), (15.5, 1.2, 15), WH), B((0.5, 0, 9), (2, 2, 15.5), WV), B((14, 0, 9), (15.5, 2, 15.5), WV),
               B((1, 2, 13.4), (2.4, 15, 15), WV), B((13.6, 2, 13.4), (15, 15, 15), WV), B((0.5, 11.5, 12.9), (15.5, 13, 14.2), WH),
               B((2.4, 13, 14.2), (13.6, 14.6, 15), WH), B((2.4, 3, 14.4), (13.6, 11.5, 15), VI, faces=("north",)),
               B((0.8, 15, 13.2), (2.6, 16, 15.2), SI), B((13.4, 15, 13.2), (15.2, 16, 15.2), SI), star(8, 13.8, 14.2, 0.6),
               B((0.5, 1.2, 9.5), (15.5, 1.6, 10), SI)]
        for (x, kind, h) in kinds:
            els += [B((x - 0.9, 11.3, 11.3), (x + 0.9, 13.2, 11.7), SI), B((x - 0.9, 11.3, 11.7), (x - 0.5, 13.2, 12.9), SI), B((x + 0.5, 11.3, 11.7), (x + 0.9, 13.2, 12.9), SI)]
            els += staff(x, kind, h)
        return els
    block("castle_arcane_staff_rack", "Arcane Staff Rack", [staves([(3.4, 0, 21), (6.6, 1, 23.5), (9.6, 2, 20), (12.6, 3, 22.5)]),
                                                            staves([(3.8, 4, 22.5), (8, 5, 24.5), (12.2, 0, 20.5)])], shape=(0.5, 0, 9, 15.5, 16, 15.5))

    # ---- the wand case: wands on violet velvet under a lid of glass
    def wand(z, x0, x1, wood, tip, i):
        return [B((x0, 11.2, z), (x1, 11.7, z + 0.5), wood), B((x0 - 0.3, 11.1, z - 0.1), (x0 + 1.4, 11.8, z + 0.6), SI if i % 2 else "leather"),
                B((x1, 11.15, z - 0.05), (x1 + 0.7, 11.75, z + 0.55), tip)]
    case = [[B((x, 0, z), (x + 1.5, 8, z + 1.5), WV) for x in (1.5, 13) for z in (3.5, 11)], [foot(x, z, 1.5) for x in (1.5, 13) for z in (3.5, 11)],
            B((2, 2.5, 4), (14, 3.2, 12), WH), book(4, 3.2, 5.5, 5, 3.6, 1.3, VI), bottle(10.5, 3.2, 7, 5, 2.5),
            B((1, 8, 3), (15, 11, 13), WH), B((1, 9.2, 2.85), (15, 9.8, 3), SI, faces=("north",)), B((7.4, 8.6, 2.6), (8.6, 10.4, 3), SI),
            B((1.6, 11, 3.6), (14.4, 11.2, 12.4), VI, faces=("up",)),
            wand(4.4, 3.4, 10.6, WV, CR, 0), wand(5.9, 4.4, 12, "oak", CB, 1), wand(7.4, 3, 9.8, "pine", POT, 2), wand(8.9, 4, 11.6, WV, "arc_orb", 3),
            wand(10.4, 3.6, 11, "walnut", ICE, 4),
            [B((x, 11, z), (x + 0.6, 14, z + 0.6), SI) for x in (1, 14.4) for z in (3, 12.4)],
            B((1, 13.6, 3), (15, 14.2, 3.6), SI), B((1, 13.6, 12.4), (15, 14.2, 13), SI), B((1, 13.6, 3.6), (1.6, 14.2, 12.4), SI), B((14.4, 13.6, 3.6), (15, 14.2, 12.4), SI),
            B((1, 11, 3), (15, 11.5, 3.6), SI), B((1, 11, 12.4), (15, 11.5, 13), SI), B((1, 11, 3.6), (1.6, 11.5, 12.4), SI), B((14.4, 11, 3.6), (15, 11.5, 12.4), SI),
            B((1.3, 11.5, 3.3), (14.7, 14, 12.7), PANE, faces=SIDES + ("up",), uv=whole(*SIDES, "up")), sq(14.2, 14.8, 0.6, CR, 8, 3.3)]
    block("castle_arcane_wand_case", "Arcane Wand Case", [case], shape=(1, 0, 3, 15, 14.2, 13))

    # ---- the herb rack: bunches hung head down to dry from a frame
    def herbs(kinds, extra):
        els = [B((0.5, 0, 5.5), (2.5, 1.2, 10.5), WH), B((13.5, 0, 5.5), (15.5, 1.2, 10.5), WH), B((1, 1.2, 7.3), (2, 16, 8.7), WV), B((14, 1.2, 7.3), (15, 16, 8.7), WV),
               B((0.5, 14.2, 7.4), (15.5, 15.4, 8.6), WH), B((2, 5, 7.7), (14, 5.6, 8.3), WH), B((0.8, 16, 7.1), (2.2, 16.8, 8.9), SI), B((13.8, 16, 7.1), (15.2, 16.8, 8.9), SI),
               turn(B((2, 1.2, 7.7), (2.6, 5, 8.3), WV), "z", -22.5, (2, 1.2, 8)), turn(B((13.4, 1.2, 7.7), (14, 5, 8.3), WV), "z", 22.5, (14, 1.2, 8))]
        for k, kind in enumerate(kinds):
            x = 3.6 + k * 2.95
            drop = (0, 1.2, 0.4, 1.6)[k]
            els += [B((x - 0.15, 13 - drop, 7.85), (x + 0.15, 14.2, 8.15), "arc_paper"), B((x - 0.45, 14.1, 7.3), (x + 0.45, 15.5, 8.7), "arc_paper")]
            for e in F.cross((x, 6.6 - drop, 8), 5, 7, f"arc_herb_{kind}"):
                els.append(e)
        return els + extra
    garlic = [sq(y, y + 1.3, 0.75, "linen", 8.3 + (k % 2) * 0.9, 8) for k, y in enumerate((2.6, 3.7, 1.5))] + [B((8.6, 3, 7.9), (8.8, 5, 8.1), PAPER)]
    block("castle_arcane_herb_rack", "Arcane Herb Rack", [herbs((0, 1, 2, 3), []), herbs((0, 0, 3, 0), garlic), herbs((2, 1, 1, 2), [bottle(4, 5.6, 7.2, 2, 2, 1.6)]),
                                                          herbs((3, 2, 0, 1), garlic + [bottle(11, 5.6, 7.2, 4, 2, 1.6)])], shape=(0.5, 0, 6, 15.5, 16, 10))

    # ================================================================ the healers' ward
    # ---- the healer's bed (part 0 the foot, part 1 the head, a block further on): white linen, a lilac blanket
    def bed(head):
        z0, z1 = (2, 16) if head else (0, 14)
        els = [B((1.25, 3, z0), (2.5, 6, z1), WH), B((13.5, 3, z0), (14.75, 6, z1), WH), B((2.5, 4, z0), (13.5, 8, z1), "linen")]
        if head:
            els += [B((1, 0, 0), (3, 18, 2), WV), B((13, 0, 0), (15, 18, 2), WV), foot(1, 0), foot(13, 0),
                    B((1.25, 18, 0.25), (2.75, 19, 1.75), SI), B((13.25, 18, 0.25), (14.75, 19, 1.75), SI), B((1.6, 19, 0.6), (2.4, 20.4, 1.4), SI),
                    B((13.6, 19, 0.6), (14.4, 20.4, 1.4), SI),
                    B((3, 4, 0.25), (13, 15, 1.75), WH), B((2.5, 15, 0), (13.5, 16.5, 2), WH), B((4.5, 16.5, 0.25), (11.5, 17.5, 1.75), WH),
                    B((6.5, 17.5, 0.4), (9.5, 18.4, 1.6), WH), B((4.5, 9, 1.75), (11.5, 14, 1.95), LI), B((4.5, 6, 0.05), (11.5, 14, 0.25), LI),
                    sq(18.4, 19.8, 0.6, CR, 8, 1), sq(19.8, 20.4, 0.3, CR, 8, 1),
                    B((7, 10.5, 1.95), (9, 12.5, 2.1), SI), B((7, 10.5, 1.95), (9, 12.5, 2.1), SI, rot=("z", 45, (8, 11.5, 2))),
                    B((3.5, 8, 3), (12.5, 10, 7.5), "linen"), B((4, 10, 3.5), (12, 10.5, 7), "linen"),                    # the pillow
                    B((1, 3.5, 11), (15, 9, 16), LI), B((1, 6.5, 9), (15, 9.3, 11), "linen")]                               # the sheet turned down
        else:
            els += [B((1, 0, 14), (3, 11, 16), WV), B((13, 0, 14), (15, 11, 16), WV), foot(1, 14), foot(13, 14),
                    B((1.25, 11, 14.25), (2.75, 12, 15.75), SI), B((13.25, 11, 14.25), (14.75, 12, 15.75), SI),
                    B((3, 3, 14.25), (13, 9.5, 15.75), WH), B((2.5, 9.5, 14), (13.5, 10.5, 16), WH), B((4.5, 4.5, 15.75), (11.5, 8.5, 15.95), LI),
                    B((1, 3.5, 0), (15, 9, 13.5), LI),
                    B((0.95, 3.5, 2), (15.05, 9.05, 2.6), SI, faces=("up", "west", "east")), B((0.95, 3.5, 3.4), (15.05, 9.05, 3.7), VI, faces=("up", "west", "east")),
                    B((2, 9, 8), (14, 10.2, 13.2), VI), B((2, 10.2, 8.3), (14, 11.2, 12.9), "linen"),                      # a folded blanket, a fresh sheet on it
                    B((1.95, 9, 10), (14.05, 10.25, 10.6), SI, faces=("up", "west", "east"))]
        return els
    block("castle_arcane_healer_bed", "Arcane Healer Bed", [bed(False), bed(True)], shape=(1, 0, 0, 15, 9, 16))

    # ================================================================ the elements
    # ---- the ice sculpture: a robed mage cut from ice, staff in hand, on a block of it
    ice = [sq(0, 2.5, 6.5, ICE), sq(2.5, 3.5, 5.5, ICE),
           B((3, 3.5, 4), (12, 6, 12), ICE), B((3.5, 6, 4.5), (11.5, 8, 11.5), ICE), B((4, 8, 5), (11, 11, 11), ICE), B((4.5, 11, 5.5), (10.5, 15, 10.5), ICE),       # the robe's skirt
           B((5.5, 3.5, 3.6), (7, 9, 4.5), ICE), B((9, 3.5, 3.6), (10.5, 7.5, 4.4), ICE),                                                 # its folds
           B((4.5, 15, 6), (10.5, 16.5, 10), "arc_crystal_blue"),                                                                      # the belt
           B((4.5, 16.5, 5.8), (10.5, 21.5, 10.2), ICE), B((3.5, 20, 6.2), (11.5, 22.5, 9.8), ICE),                                    # chest, shoulders
           B((2.5, 15.5, 6.5), (4.5, 21, 9.5), ICE), B((11, 19, 6.5), (13, 22, 9.5), ICE),                                             # the arms
           turn(B((11.4, 20, 4), (13, 21.6, 8), ICE), "x", 22.5, (12, 21, 8)),                                                         # the fore-arm raised
           B((6, 22.5, 6.2), (10, 26, 9.8), ICE), B((6.5, 21.5, 5.2), (9.5, 23.6, 6.2), ICE),                                          # the head, the beard
           B((4.2, 25.5, 4.6), (11.8, 26.4, 11.4), ICE), B((6, 26.5, 6.3), (10, 28.5, 9.7), ICE), B((6.8, 28.5, 7), (9.2, 30.2, 9.2), ICE),   # the hat
           B((7.5, 30.2, 7.6), (8.8, 31.6, 8.8), ICE),
           B((2.7, 3.5, 4.9), (3.9, 29, 6.1), ICE), B((1.7, 27, 4.7), (4.9, 28, 6.3), ICE), sq(28.6, 30.8, 1.1, "arc_crystal_blue", 3.3, 5.5),   # the staff
           sq(30.8, 31.6, 0.5, "arc_crystal_blue", 3.3, 5.5),
           sq(22, 24.4, 1.2, "arc_crystal_blue", 12.2, 4.4),                                                                           # the orb in the raised hand
           shard(13.4, 13, 2.5, 4, 1.4, ICE), shard(2.2, 13.4, 2.5, 3, 1.2, ICE), shard(13.6, 2.6, 2.5, 2.4, 1, ICE)]
    block("castle_arcane_ice_sculpture", "Arcane Ice Sculpture", tall(ice), shape=(1.5, 0, 1.5, 14.5, 16, 14.5), light=3)

    # ---- the frost brazier: a silver bowl on three tall legs, hung with icicles, a cold flame over ice
    frost = [[B((x, 0, z), (x + 1, 9, z + 1), SI) for x, z in ((3, 3), (12, 3), (3, 12), (12, 12))],
             [foot(x, z, 1, 0.8) for x, z in ((3, 3), (12, 3), (3, 12), (12, 12))], ring(4, 4.8, 5, 0.8, SI),
             B((7.5, 4.8, 7.5), (8.5, 9, 8.5), SI), B((3.5, 4.1, 7.6), (12.5, 4.7, 8.4), SI), B((7.6, 4.1, 3.5), (8.4, 4.7, 12.5), SI),
             sq(9, 10, 3.6, SI), rnd(10, 12.6, 6.6, SI), ring(12.6, 13.6, 6, 1, SI), ring(11.2, 11.8, 6.2, 0.4, CB),
             sq(12.6, 13.2, 5, ICE, faces=("up",)),
             shard(6, 6.6, 13, 3.4, 1.6, ICE), shard(10, 9.4, 13, 4, 1.8, CB), shard(9.6, 5.6, 13, 2.6, 1.4, ICE), shard(5.8, 10, 13, 2.4, 1.2, CB),
             [B((x, 13.6 - h - 1, z), (x + 0.7, 12.6, z + 0.7), ICE) for x, z, h in ((2.2, 5, 2.6), (2.2, 10.4, 1.4), (13.1, 4, 1.8), (13.1, 9.6, 3),
                                                                                     (6, 2.2, 2), (10.6, 2.2, 3.2), (4.6, 13.1, 2.4), (9.4, 13.1, 1.4))],
             F.cross((8, 13.4, 8), 9, 10, "arc_flame_cold"), F.cross((8, 13.4, 8), 5, 5, "arc_flame_cold")]
    block("castle_arcane_frost_brazier", "Arcane Frost Brazier", [frost], shape=(2, 0, 2, 14, 13.6, 14), light=10)

    # ---- the flame brazier: a dark bowl of violet coals on a pedestal of pale stone, the flame standing high
    blaze = [sq(0, 1.5, 5.5, ST), sq(1.5, 3, 4.4, AS), sq(3, 8, 2.8, AS), ring(5, 6, 3.1, 0.4, SI), sq(8, 9, 3.6, ST), sq(9, 10, 4.6, ST),
             [B(lo, hi, "arc_coal", faces=(f,)) for f, lo, hi in (("north", (7.3, 3.6, 5.1), (8.7, 7.4, 5.2)), ("south", (7.3, 3.6, 10.8), (8.7, 7.4, 10.9)),
                                                                 ("west", (5.1, 3.6, 7.3), (5.2, 7.4, 8.7)), ("east", (10.8, 3.6, 7.3), (10.9, 7.4, 8.7)))],
             sq(10, 11, 5, "black_steel"), rnd(11, 13.4, 7.4, "black_steel"), ring(13.4, 14.6, 6.8, 1.1, "black_steel"), ring(14.6, 15, 6.8, 0.5, SI),
             [B((8 + dx * 6.8 - 0.6, 12, 8 + dz * 6.8 - 0.6), (8 + dx * 6.8 + 0.6, 16.4, 8 + dz * 6.8 + 0.6), SI) for dx in (-1, 1) for dz in (-1, 1)],
             [B((8 + dx * 6.8 - 0.35, 16.4, 8 + dz * 6.8 - 0.35), (8 + dx * 6.8 + 0.35, 17.6, 8 + dz * 6.8 + 0.35), CR) for dx in (-1, 1) for dz in (-1, 1)],
             sq(13.4, 14.4, 5.7, "arc_coal"), sq(14.4, 15.2, 3.6, "arc_coal", 7.2, 8.6), sq(14.4, 15.6, 1.8, "arc_coal", 10.4, 6.4),
             F.cross((8, 14.6, 8), 12, 14, "arc_flame_magic"), F.cross((6.4, 15, 9.4), 6, 7, "arc_flame_magic"), F.cross((10.2, 15.2, 6.6), 5, 6, "arc_flame_magic")]
    block("castle_arcane_flame_brazier", "Arcane Flame Brazier", [blaze], shape=(1, 0, 1, 15, 15, 15), light=14)

    # ---- the lightning rod: a copper mast wound with coils between glass discs, a ball of storm at its head
    rod = [sq(0, 2, 6.5, ST), sq(2, 3.5, 5, AS), sq(3.5, 5, 3.4, ST), rnd(5, 6, 2.6, CU), sq(6, 29, 0.7, CU),
           [ring(y, y + 0.9, r, 0.9, CU) for y, r in ((8, 3.4), (10, 3), (12, 2.6), (14, 2.2))], [sq(y + 0.9, y + 2, 1.1, BR) for y in (8, 10, 12, 14)],
           rnd(16.6, 17.4, 4.4, GL), rnd(18.6, 19.2, 3.4, GL), rnd(20.4, 21, 2.6, GL), sq(17.4, 20.4, 1.2, BR),
           [ring(y, y + 0.7, 1.9, 0.7, CU) for y in (22.4, 23.8, 25.2)],
           B((3, 26.2, 7.6), (13, 27, 8.4), CU), B((7.6, 26.2, 3), (8.4, 27, 13), CU),
           [B((x, 27, z), (x + 0.8, 30.4, z + 0.8), CU) for x, z in ((3, 7.6), (12.2, 7.6), (7.6, 3), (7.6, 12.2))],
           [B((x, 30.4, z), (x + 0.6, 31.4, z + 0.6), SI) for x, z in ((3.1, 7.7), (12.3, 7.7), (7.7, 3.1), (7.7, 12.3))],
           orb(8, 29.2, 8, 2.6, "arc_storm"),
           F.cross((4.6, 18, 5), 5, 6, "arc_spark"), F.cross((11.6, 21.5, 11), 4, 5, "arc_spark"),
           B((11.4, 3.5, 7.4), (12.6, 4.4, 8.6), CU), B((12.6, 2, 7.6), (13.4, 4.2, 8.4), CU), B((13, 0, 7.4), (15.5, 0.8, 8.6), CU)]      # the earth strap
    block("castle_arcane_lightning_rod", "Arcane Lightning Rod", tall(rod), shape=(1.5, 0, 1.5, 14.5, 16, 14.5), light=9)

    # ---- the storm jar: a great jar of glass on a silver stand, a cloud and its lightning shut inside
    jar = [rnd(0, 1, 5.6, WH), [B((x, 1, z), (x + 1, 4, z + 1), SI) for x, z in ((3.5, 3.5), (11.5, 3.5), (3.5, 11.5), (11.5, 11.5))], ring(2.2, 2.8, 4.5, 0.5, SI),
           sq(4, 5, 5, SI), ring(5, 5.8, 4.8, 0.5, SI),
           B((3.4, 5, 3.4), (12.6, 15.6, 12.6), PANE, faces=SIDES, uv=whole(*SIDES)), B((3.4, 5, 3.4), (12.6, 15.6, 12.6), GL, faces=("down",)),
           [B((x, 5, z), (x + 0.4, 15.6, z + 0.4), GL) for x, z in ((3.3, 3.3), (12.3, 3.3), (3.3, 12.3), (12.3, 12.3))],
           B((4.6, 12.4, 5), (11.4, 14.6, 11), "wool_grey"), B((5.4, 13.4, 4.4), (10.4, 15.2, 11.6), "wool_grey"), B((6, 11.6, 5.8), (10.6, 12.6, 10.2), "iron"),
           F.cross((8, 5.6, 8), 7, 7, "arc_spark"), sq(5, 5.5, 1.2, "arc_storm", faces=("up",)),
           sq(15.6, 16.6, 5, SI), sq(16.6, 17.4, 3.6, SI), sq(17.4, 18.2, 1.2, SI), sq(18.2, 19.4, 0.8, CB),
           B((2.4, 9, 7.4), (3.4, 10.2, 8.6), SI), B((12.6, 9, 7.4), (13.6, 10.2, 8.6), SI), B((3, 15.6, 7), (3.6, 16.2, 9), "iron"), B((12.4, 15.6, 7), (13, 16.2, 9), "iron")]
    block("castle_arcane_storm_jar", "Arcane Storm Jar", [jar], shape=(3, 0, 3, 13, 16, 13), light=8)

    # ---- the geode: a boulder split open, its hollow lined with crystal; the other half lying by it
    def geode(cr, agate):
        return [B((3, 0, 7), (14, 9, 13.5), "arc_rock"), B((4.5, 9, 7), (12.5, 11.5, 12.5), "arc_rock"), B((6, 11.5, 7), (11, 12.6, 11), "arc_rock"),
                B((2, 0, 8), (3, 6, 12.5), "arc_rock"), B((14, 0, 8.5), (15, 5, 12), "arc_rock"), B((4, 0, 13.5), (13, 6.5, 14.6), "arc_rock"),
                B((3.4, 0.4, 6.8), (13.6, 12.2, 7), agate, faces=("north",), uv={"north": (0, 0, 16, 16)}),
                shard(8.5, 7, 4.4, 4.6, 1.6, cr),
                [shard(x, z, y, h, w, cr, lean) for x, z, y, h, w, lean in ((6.4, 6.6, 3.6, 4, 1.3, ("z", 22.5)), (10.6, 6.6, 3.4, 4.4, 1.4, ("z", -22.5)),
                                                                           (7.6, 6, 2.6, 3, 1.1, ("x", -22.5)), (9.6, 6.2, 5.6, 3, 1, ("x", -22.5)))],
                B((1.5, 0, 1.5), (8, 2.6, 5.5), "arc_rock"), B((2.4, 2.6, 2), (7.2, 3.4, 5), "arc_rock"),                      # the fallen half, its hollow up
                B((2.9, 3.4, 2.4), (6.7, 3.5, 4.6), agate, faces=("up",), uv={"up": (2, 3, 14, 13)}),
                shard(4, 3.4, 3.4, 3, 1.1, cr), shard(5.6, 3.6, 3.4, 2.2, 1, cr, ("z", -22.5)), shard(3.2, 4, 3.4, 1.8, 0.8, cr, ("z", 22.5)),
                B((10.5, 0, 2.5), (12.5, 1.4, 4.4), "arc_rock"), shard(13, 5, 0, 2.6, 1, cr, ("z", -22.5)), sq(0, 0.8, 0.6, cr, 9.6, 4.6)]
    block("castle_arcane_geode", "Arcane Geode", [geode(CR, "arc_agate_violet"), geode(CB, "arc_agate_blue")], shape=(2, 0, 2, 15, 12, 14.5), light=5)

    # ---- the standing stone: a rough menhir, a rune cut deep into its face and alight (two stones: parts 0/1 and 2/3)
    def menhir(kind):
        M = "arc_menhir"
        g = f"arc_glyph_{'ab'[kind]}"
        lean = 1 if kind else 0
        els = [B((2.5, 0, 4.5), (13.5, 2, 12), "arc_rock"), B((3.5, 0, 5.5), (12.5, 9, 11), M), B((3.8 + lean, 9, 5.8), (12.2 + lean * 0.4, 16, 10.8), M),
               B((4.2 + lean, 16, 6), (12 + lean * 0.5, 22, 10.6), M), B((4.8 + lean, 22, 6.2), (11.6 + lean * 0.4, 26.5, 10.4), M),
               B((5.6 + lean * 2, 26.5, 6.5), (10.8 + lean, 29, 10.2), M), B((6.4 - lean * 0.4 + lean * 2, 29, 6.8), (9.6 + lean, 30.4 + lean, 9.8), M),
               B((3.2, 4, 6.4), (3.5 + 0.3, 13, 10), M), B((12.2, 6, 6.6), (12.9, 18, 9.8), M),
               B((3.5, 2, 5.3), (7, 5, 5.5), "arc_rock", faces=("north", "up")), B((10, 2, 5.2), (12.6, 3.6, 5.5), "arc_rock"),
               B((4, 0, 3.6), (6.5, 1.2, 5.5), "arc_rock"), B((11, 0, 11), (13.6, 1.6, 13), "arc_rock"),
               B((0, 0, 5.75), (16, 16, 5.79), g + "_lo", faces=("north",), shade=False), B((0, 16, 5.95), (16, 32, 5.99), g + "_hi", faces=("north",), shade=False)]
        return tall(els)
    block("castle_arcane_stone_circle", "Arcane Standing Stone", menhir(0) + menhir(1), shape=(3.5, 0, 5.5, 12.5, 16, 11), light=3)

    # ================================================================ the hall
    # ---- the mirror: tall, framed in silver, its glass a slow violet shimmer
    mirror = [B((1.5, 0, 3), (3.5, 1.2, 13), SI), B((12.5, 0, 3), (14.5, 1.2, 13), SI), B((1.8, 1.2, 5.5), (3.2, 2.2, 10.5), SI), B((12.8, 1.2, 5.5), (14.2, 2.2, 10.5), SI),
              B((2, 2.2, 7), (3.6, 27, 9), SI), B((12.4, 2.2, 7), (14, 27, 9), SI), B((2, 2.6, 7), (14, 4.2, 9), SI), B((3.6, 4.2, 8.4), (12.4, 27, 9), SI, faces=("south", "up")),
              B((2, 27, 7), (14, 28.4, 9), SI), B((3.5, 28.4, 7.1), (12.5, 29.6, 8.9), SI), B((5, 29.6, 7.2), (11, 30.6, 8.8), SI), B((6.6, 30.6, 7.4), (9.4, 31.4, 8.6), SI),
              B((3.6, 4.2, 7.9), (12.4, 16, 8.4), "arc_mirror_lo", faces=("north",)), B((3.6, 16, 7.9), (12.4, 27, 8.4), "arc_mirror_hi", faces=("north",)),
              B((3.6, 4.2, 7.3), (4.2, 27, 7.9), SI), B((11.8, 4.2, 7.3), (12.4, 27, 7.9), SI), B((4.2, 26.2, 7.3), (11.8, 27, 7.9), SI), B((4.2, 4.2, 7.3), (11.8, 4.8, 7.9), SI),
              B((4.2, 25.2, 7.4), (5.2, 26.2, 7.9), SI), B((10.8, 25.2, 7.4), (11.8, 26.2, 7.9), SI),
              sq(28.6, 30.2, 0.9, CR, 8, 6.9), B((1.6, 13.4, 6.7), (4, 14.6, 9.3), SI), B((12, 13.4, 6.7), (14.4, 14.6, 9.3), SI),
              sq(27, 28.6, 0.6, CR, 2.8, 6.9), sq(27, 28.6, 0.6, CR, 13.2, 6.9), sq(2.8, 4, 0.5, CR, 2.8, 6.9), sq(2.8, 4, 0.5, CR, 13.2, 6.9)]
    block("castle_arcane_mirror", "Arcane Mirror", tall(mirror), shape=(1.5, 0, 6, 14.5, 16, 10), light=4)

    # ---- the chair: high-backed and pointed, silver finials, a violet cushion
    chair = [[B((x, 0, z), (x + 2, 8, z + 2), WV) for x in (3, 11) for z in (3, 11)], [foot(x, z) for x in (3, 11) for z in (3, 11)],
             B((5, 3, 3.5), (11, 4, 4.5), WH), B((3.5, 3, 5), (4.5, 4, 11), WH), B((11.5, 3, 5), (12.5, 4, 11), WH),
             B((2.5, 8, 2.5), (13.5, 9.5, 13.5), WH), B((2.5, 8.4, 2.35), (13.5, 9, 2.5), SI, faces=("north",)),
             B((3.5, 9.5, 3.5), (12.5, 10.8, 12), VI), B((3.4, 9.5, 3.4), (12.6, 10, 12.1), SI),
             B((3, 9.5, 12), (5, 25, 14), WV), B((11, 9.5, 12), (13, 25, 14), WV), B((5, 12, 12.5), (11, 22, 13.5), VI),
             B((5, 11, 12.25), (11, 12, 13.75), WH), B((4.5, 22, 12), (11.5, 23.5, 14), WH), B((5.8, 23.5, 12.2), (10.2, 25, 13.8), WH),
             B((6.9, 25, 12.4), (9.1, 26.4, 13.6), WH), sq(26.4, 28.2, 0.55, CR, 8, 13), sq(28.2, 28.8, 0.25, CR, 8, 13),
             B((3.25, 25, 12.25), (4.75, 26, 13.75), SI), B((11.25, 25, 12.25), (12.75, 26, 13.75), SI),
             B((3.6, 26, 12.6), (4.4, 27.6, 13.4), SI), B((11.6, 26, 12.6), (12.4, 27.6, 13.4), SI), star(8, 17, 12.5, 1.3),
             B((5.5, 12.5, 12.4), (10.5, 13, 12.5), SI, faces=("north",)), B((5.5, 21, 12.4), (10.5, 21.5, 12.5), SI, faces=("north",))]
    block("castle_arcane_chair", "Arcane Chair", [chair], shape=(2.5, 0, 2.5, 13.5, 10.8, 13.5))

    # ---- the bench (runs east-west): dark timber, a long violet cushion piped in silver
    def bench(left, right):
        x0, x1 = (1 if left else 0), (15 if right else 16)
        els = [B((0, 7, 4), (16, 8.5, 12), WH), B((0, 5.5, 5), (16, 7, 6), WH), B((0, 5.5, 10), (16, 7, 11), WH), B((x0, 8.5, 4.5), (x1, 9.6, 11.5), VI),
               B((x0, 8.5, 4.4), (x1, 8.9, 4.5), SI, faces=("north",)), B((x0, 8.5, 11.5), (x1, 8.9, 11.6), SI, faces=("south",)),
               B((0, 7.4, 3.9), (16, 8, 4), SI, faces=("north",))]
        for at, on in ((1, left), (13, right)):
            if on:
                els += [B((at, 0, 4.5), (at + 2, 7, 6.5), WV), B((at, 0, 9.5), (at + 2, 7, 11.5), WV), B((at + 0.5, 2.5, 6.5), (at + 1.5, 3.5, 9.5), WH),
                        foot(at, 4.5), foot(at, 9.5), B((at - 0.2, 8.5, 4.3), (at + 0.3, 9.9, 11.7), SI) if at == 1 else B((at + 1.7, 8.5, 4.3), (at + 2.2, 9.9, 11.7), SI)]
        if not (left or right) or (left and right):
            els += star(8, 6.2, 5, 0.6)
        return els
    block("castle_arcane_bench", "Arcane Bench", [bench(True, True), bench(True, False), bench(False, False), bench(False, True)], shape=(0, 0, 4, 16, 8.5, 12))

    # ---- the standing lamp, three blocks high (part 0 the foot, 1 the shaft, 2 the head): a crystal caged in silver
    lamp_foot = [rnd(0, 1.2, 5.5, ST), sq(1.2, 2.2, 3.6, AS), rnd(2.2, 3.2, 2.8, SI), sq(3.2, 5, 1.6, SI), rnd(5, 6, 2.2, SI), sq(6, 16, 0.9, SI), sq(10, 11, 1.4, SI),
                 [B((8 + dx * 3 - 0.5, 1.2, 8 + dz * 3 - 0.5), (8 + dx * 3 + 0.5, 3.4, 8 + dz * 3 + 0.5), SI) for dx in (-1, 1) for dz in (-1, 1)], sq(10.2, 10.8, 1.5, CR)]
    lamp_shaft = [sq(0, 16, 0.9, SI), rnd(3, 4.2, 1.7, SI), sq(4.2, 6.4, 1.3, CR), rnd(6.4, 7.6, 1.7, SI), sq(11.5, 12.3, 1.3, SI), sq(15, 16, 1.4, SI),
                  [B((8 + dx * 1.3 - 0.15, 4.2, 8 + dz * 1.3 - 0.15), (8 + dx * 1.3 + 0.15, 6.4, 8 + dz * 1.3 + 0.15), SI) for dx in (-1, 1) for dz in (-1, 1)]]
    lamp_head = [sq(0, 2.5, 0.9, SI), rnd(2.5, 3.5, 2.4, SI), sq(3.5, 4.3, 3.8, SI), ring(4.3, 5, 3.8, 0.6, SI),
                 [B((8 + dx * 3.4 - 0.35, 5, 8 + dz * 3.4 - 0.35), (8 + dx * 3.4 + 0.35, 11.6, 8 + dz * 3.4 + 0.35), SI) for dx in (-1, 1) for dz in (-1, 1)],
                 ring(8, 8.5, 3.75, 0.35, SI), ring(11.6, 12.4, 3.9, 0.8, SI), sq(12.4, 13.2, 2.6, SI), sq(13.2, 14, 1.4, SI), sq(14, 15.8, 0.45, SI),
                 sq(4.3, 9.4, 1.8, CR), sq(4.3, 9.4, 1.5, CR, rot=("y", 45, (8, 6, 8))), sq(9.4, 10.6, 1.2, CR), sq(10.6, 11.5, 0.6, CR),
                 shard(8, 8, 4.3, 5, 1.2, CR, ("z", 22.5)), shard(8, 8, 4.3, 5, 1.2, CR, ("x", -22.5))]
    block("castle_arcane_lamp", "Arcane Lamp", [lamp_foot, lamp_shaft, lamp_head], shape=(4, 0, 4, 12, 16, 12), light=14)

    # ---- the sconce: a crystal in a silver cage on an arm from the wall
    sconce = [B((5.5, 4, 15.4), (10.5, 13, 16), SI), B((6.5, 13, 15.4), (9.5, 14.2, 16), SI), B((6.5, 2.8, 15.4), (9.5, 4, 16), SI), star(8, 10.4, 15.4, 1),
              B((7.4, 5.4, 11.5), (8.6, 6.4, 15.4), SI), B((7.5, 4.4, 13.6), (8.5, 5.4, 15.4), SI), sq(6.4, 7.2, 1.3, SI, 8, 11.5), sq(7.2, 7.8, 2.4, SI, 8, 11.5),
              ring(7.8, 8.4, 2.4, 0.4, SI, 8, 11.5),
              [B((8 + dx * 2.1 - 0.2, 8.4, 11.5 + dz * 2.1 - 0.2), (8 + dx * 2.1 + 0.2, 12.4, 11.5 + dz * 2.1 + 0.2), SI) for dx in (-1, 1) for dz in (-1, 1)],
              ring(12.4, 13, 2.4, 0.6, SI, 8, 11.5), sq(13, 13.6, 1.2, SI, 8, 11.5), sq(13.6, 14.6, 0.4, SI, 8, 11.5),
              sq(7.8, 11, 1.2, CR, 8, 11.5), sq(7.8, 11, 1, CR, 8, 11.5, rot=("y", 45, (8, 9, 11.5))), sq(11, 12, 0.7, CR, 8, 11.5), sq(12, 12.5, 0.3, CR, 8, 11.5)]
    block("castle_arcane_sconce", "Arcane Sconce", [sconce], shape=(5, 2.5, 9, 11, 15, 16), light=13, collide=False)

    # ---- the practice target: a ringed slab on a stone post, burnt by fire bolts or rimed by frost
    def target(burnt):
        face = "arc_target_burnt" if burnt else "arc_target_frost"
        els = [sq(0, 1.5, 5, ST), sq(1.5, 2.5, 3.6, AS), B((6.4, 2.5, 7), (9.6, 9, 10), AS), B((6, 6.4, 6.7), (10, 7.4, 10.3), SI),
               B((2.5, 7.5, 7.6), (13.5, 18.5, 9.4), ST, faces=("south",) + UD + WE), B((1.5, 9.5, 7.6), (14.5, 16.5, 9.4), ST, faces=("south",) + UD + WE),
               B((4.5, 6.5, 7.6), (11.5, 19.5, 9.4), ST, faces=("south",) + UD + WE),
               B((1, 6, 7.5), (15, 20, 7.6), face, faces=("north",), uv={"north": (0, 0, 16, 16)}),
               B((7.4, 12.4, 6.9), (8.6, 13.6, 7.5), "iron")]
        if burnt:
            els += [B((9, 13.5, 7.3), (12, 16.5, 7.5), "soot"), B((3.5, 0, 3), (6, 0.6, 5), "soot"), B((10, 0, 2.6), (11.6, 0.4, 4), "soot"), sq(0.6, 1, 0.5, "ember", 4.6, 4),
                    sq(1.5, 1.9, 2, "soot", 8, 5.6, faces=("up",)), F.cross((10.6, 14.6, 7.2), 3, 3.4, "flame")]
        else:
            els += [shard(4, 7, 8.2, 3.6, 1.3, ICE, ("x", -45)), shard(5.6, 7.1, 9.4, 2.6, 1, ICE, ("x", -45)), shard(3, 7.1, 10.4, 2.2, 0.9, CB, ("x", -45)),
                    [B((x, 7.5 - h, 7.9), (x + 0.7, 7.6, 8.6), ICE) for x, h in ((3, 2.2), (5.2, 1.2), (10.6, 2.8), (12.4, 1.4))],
                    shard(4.5, 4.5, 0, 3, 1.2, ICE), shard(11.5, 5, 0, 2.2, 1, CB, ("z", -22.5)), shard(5.8, 3.6, 0, 1.6, 0.8, CB, ("z", 22.5)),
                    B((2.5, 18.5, 7.6), (13.5, 19, 9.4), ICE), B((4.5, 19.5, 7.6), (11.5, 20, 9.4), ICE)]
        return els
    block("castle_arcane_target", "Arcane Target", [target(True), target(False)], shape=(3, 0, 5, 13, 16, 11))

    # ---- the banner stand: the guild's violet banner, a silver tower under a star, hung from a silver pole
    banner = [rnd(0, 1.2, 5, ST), sq(1.2, 2.2, 3.2, AS), rnd(2.2, 3.2, 2, SI), sq(3.2, 29.6, 0.6, SI, 8, 9.6), sq(12, 12.8, 1, SI, 8, 9.6), sq(21, 21.8, 1, SI, 8, 9.6),
              B((7.4, 2.2, 8.2), (8.6, 3.2, 10.2), SI),
              B((2, 27.8, 8.2), (14, 28.8, 9), SI), B((1.4, 27.5, 7.9), (2.4, 29.1, 9.3), SI), B((13.6, 27.5, 7.9), (14.6, 29.1, 9.3), SI), B((7.6, 28.2, 9), (8.4, 28.8, 9.6), SI),
              sq(29.6, 30.4, 1, SI, 8, 9.6), shard(8, 9.6, 30.2, 1.7, 1.1),
              B((0, 0, 8.5), (16, 16, 8.6), "arc_banner_lo", faces=NS, shade=False), B((0, 16, 8.5), (16, 32, 8.6), "arc_banner_hi", faces=NS, shade=False),
              B((1.5, 23, 8.3), (1.9, 27.8, 8.5), VI), B((14.1, 23, 8.3), (14.5, 27.8, 8.5), VI), sq(21.2, 22.4, 0.3, CR, 1.7, 8.4), sq(21.2, 22.4, 0.3, CR, 14.3, 8.4),
              B((1.6, 22.4, 8.35), (1.8, 23, 8.45), SI), B((14.2, 22.4, 8.35), (14.4, 23, 8.45), SI)]
    block("castle_arcane_banner_stand", "Arcane Banner Stand", tall(banner), shape=(4, 0, 5, 12, 16, 12))
