"""Textures for the Capital's wall (docs/capital-plan.md): pixel art in the game's 16-texels-per-block scale.

Rampart Ashlar is one 128 x 128 picture of large coursed stones over 8 x 8 blocks; each block shows the part its
position picks (capital/CapitalBlocks), so the stones run across block edges and the wall shows no grid. Its top is a
128 x 128 picture of flagstones the same way. The rest are ordinary 16 x 16 textures.

Rampart Ashlar Weathered and Mossy are the same picture grimy and mossy (the lower wall and its foot); Capital Pennant the flag cloth.

Run: python scripts/draw_capital_blocks.py [preview]   (writes the textures; "preview" also draws a wall elevation
to docs/concept/capital_wall_textures.png)
"""
import math
import random
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
TEX = ROOT / "src/main/resources/assets/mechanical/textures/block/capital"

# a cool grey limestone, darkest first; WARM is the same with a little ochre, for a stone here and there
STONE = [(50, 50, 57), (68, 69, 77), (88, 89, 97), (106, 107, 114), (123, 124, 130), (140, 141, 146), (158, 159, 163), (176, 177, 180)]
WARM = [(56, 52, 52), (76, 71, 68), (97, 91, 86), (116, 110, 103), (133, 127, 119), (150, 144, 135), (167, 161, 152), (183, 178, 170)]
# a sandy stone, rarer still, for a warm note across the wall at a distance
OCHRE = [(58, 53, 46), (80, 74, 64), (102, 95, 83), (122, 114, 100), (140, 132, 117), (157, 149, 133), (173, 165, 149), (188, 181, 166)]
MORTAR = (52, 52, 58)
LICHEN = [(96, 106, 84), (118, 128, 98)]
SLATE = [(30, 34, 48), (40, 46, 63), (52, 60, 80), (64, 74, 97), (78, 90, 114), (96, 108, 132), (116, 128, 150)]


def blank(w, h, colour=MORTAR):
    return Image.new("RGBA", (w, h), colour + (255,))


def put(img, x, y, c):
    w, h = img.size
    img.putpixel((x % w, y % h), tuple(c) + (255,) if len(c) == 3 else c)


def smooth_noise(rng, w, h, cell):
    """Value noise that wraps at w x h, 0..1."""
    gw, gh = max(1, w // cell), max(1, h // cell)
    g = [[rng.random() for _ in range(gw)] for _ in range(gh)]

    def at(x, y):
        fx, fy = x / cell, y / cell
        x0, y0 = int(fx), int(fy)
        tx, ty = fx - x0, fy - y0
        tx, ty = tx * tx * (3 - 2 * tx), ty * ty * (3 - 2 * ty)
        a, b = g[y0 % gh][x0 % gw], g[y0 % gh][(x0 + 1) % gw]
        c, d = g[(y0 + 1) % gh][x0 % gw], g[(y0 + 1) % gh][(x0 + 1) % gw]
        return (a * (1 - tx) + b * tx) * (1 - ty) + (c * (1 - tx) + d * tx) * ty
    return at


def stone_face(img, rng, x0, y0, w, h, tone, pal, noise, chips=True, bevel=True, chunky=False):
    """One dressed stone, w x h texels including its mortar on the right and bottom (img wraps): a broad soft cloud of
    tone over it, faint diagonal tooling from the mason's chisel, a lit arris top and left and a shadow under its foot
    two texels deep, so each stone stands a little proud of its sunk joints."""
    fw, fh = w - 1, h - 1
    slope = rng.choice((1, -1))
    for y in range(fh):
        for x in range(fw):
            if chunky:  # the game's own way: blotches two texels across, few tones, a one-texel bevel
                t = tone + (noise((x0 + x) // 2 * 2, (y0 + y) // 2 * 2) - 0.5) * 1.5
                t += 1.0 if y == 0 else 0.5 if x == 0 else 0
                t -= 1.0 if y == fh - 1 or x == fw - 1 else 0
                put(img, x0 + x, y0 + y, pal[max(0, min(len(pal) - 1, round(t)))])
                continue
            t = tone + (noise(x0 + x, y0 + y) - 0.5) * 1.2
            r = rng.random()
            if r < 0.025:
                t -= 1
            elif r < 0.04:
                t += 1
            if (x + slope * y) % 3 == 0 and 1 < x < fw - 2 and 1 < y < fh - 2 and rng.random() < 0.55:
                t -= 0.5  # tooling
            if bevel:
                if y == 0:
                    t += 1.5
                elif x == 0:
                    t += 0.8
                if y == fh - 1:
                    t -= 1.5
                elif y == fh - 2:
                    t -= 0.5
                if x == fw - 1:
                    t -= 1.0
            put(img, x0 + x, y0 + y, pal[max(0, min(len(pal) - 1, round(t)))])
    if chips:  # a knocked corner or two, and a pit
        for cx, cy in ((0, 0), (fw - 1, 0), (0, fh - 1), (fw - 1, fh - 1)):
            if rng.random() < 0.22:
                put(img, x0 + cx, y0 + cy, MORTAR)
        if rng.random() < 0.45 and fw > 4 and fh > 4:
            px, py = x0 + rng.randrange(2, fw - 2), y0 + rng.randrange(2, fh - 2)
            put(img, px, py, pal[max(0, round(tone) - 2)])
            put(img, px + 1, py, pal[max(0, round(tone) - 1)])


def joints(rng, total, lo, hi, avoid=(), gap=5):
    """Stone lengths in one course, wrapping at total; the joints keep gap texels from those in ``avoid``."""
    for _ in range(500):
        start = rng.randrange(total)
        cuts, pos = [], start
        while True:
            n = rng.randint(lo, hi)
            if pos + n - start > total - lo:
                break
            pos += n
            cuts.append(pos % total)
        cuts = [start % total] + cuts
        if all(min(abs(a - b), total - abs(a - b)) >= gap for a in cuts for b in avoid):
            return sorted(cuts)
    return sorted(cuts)


N = 128  # the pattern: 8 x 8 blocks


def ashlar(weathering=0, courses=(16, 14, 18, 16, 15, 17, 16, 16), lengths=(18, 36), chunky=False, cell=7):
    """N x N: eight courses of big stones, 14 to 18 texels high. ``weathering`` 1 or 2: the same stones (same joints,
    so they meet seamlessly on a course line) grimy (1, the lower wall: darkened, damp streaks, a little moss) or
    mossy (2, the foot: darker, streaked, moss in the joints, on the ledges and in cushions)."""
    rng = random.Random(24)
    img = blank(N, N)
    noise = smooth_noise(rng, N, N, cell)
    hue = random.Random(5)  # its own draws, so the share of warm stones does not move the joints
    y, prev = 0, ()
    for h in courses:
        cuts = joints(rng, N, lengths[0], lengths[1], prev, gap=3 if lengths[0] < 14 else 5)
        for a, b in zip(cuts, cuts[1:] + [cuts[0] + N]):
            r = hue.random()
            pal = OCHRE if r < 0.03 else WARM if r < 0.11 else STONE
            tones = (2.4, 2.9, 3.3, 3.7, 4.0, 4.2, 4.5, 4.9, 5.3, 5.8) if pal is STONE else (3.0, 3.4, 3.8, 4.2)  # warm ones never the brightest
            stone_face(img, rng, a, y, b - a, h, rng.choice(tones), pal, noise, chips=not chunky, chunky=chunky)
        prev, y = cuts, y + h
    # a few long hairline cracks that cross a stone, and lichen low on two stones
    for sx, sy, n in ():
        x = sx
        for k in range(n):
            put(img, x, sy + k, STONE[1])
            x += rng.choice((-1, 0, 0, 1))
    for cx, cy in ((22, 44), (109, 124)):
        for _ in range(9):
            put(img, cx + rng.randint(-3, 3), cy + rng.randint(-1, 1), rng.choice(LICHEN))
    return weather(img, weathering) if weathering else img


MOSS = [(58, 76, 46), (78, 98, 56), (100, 120, 68)]


def darker(c, k=1):
    """The colour k steps down its own palette (STONE or WARM), or itself if it is in neither."""
    for pal in (STONE, WARM, OCHRE):
        if tuple(c[:3]) in pal:
            return pal[max(0, pal.index(tuple(c[:3])) - k)]
    return tuple(c[:3])


def weather(img, level):
    rng = random.Random(77)
    heavy = level >= 2
    noise = smooth_noise(rng, N, N, 8)
    out = img.copy()
    for y in range(N):
        for x in range(N):
            c = img.getpixel((x, y))[:3]
            if c == MORTAR:
                if rng.random() < (0.45 if heavy else 0.08):
                    put(out, x, y, rng.choice(MOSS[:2]))
                continue
            n = noise(x, y)
            k = (1 if n < 0.62 else 2) if heavy else (1 if n > 0.45 else 0)
            put(out, x, y, darker(c, k))
            above = img.getpixel((x, (y - 1) % N))[:3]
            if above == MORTAR and rng.random() < (0.75 if heavy else 0.12):  # moss on the top edge of each stone
                put(out, x, y, rng.choice(MOSS))
    for _ in range(46 if heavy else 34):  # damp streaks running down from the joints
        x, y = rng.randrange(N), rng.randrange(N)
        for k in range(rng.randint(5, 22)):
            c = out.getpixel((x, (y + k) % N))[:3]
            if c not in MOSS and c != MORTAR:
                put(out, x, y + k, darker(c))
    for _ in range(40 if heavy else 0):  # cushions of moss creeping out of the joints
        cx, cy = rng.randrange(N), rng.randrange(N)
        for _ in range(rng.randint(8, 18)):
            put(out, cx + rng.randint(-3, 3), cy + rng.randint(-2, 1), rng.choice(MOSS))
    return out


def pennant():
    """16 x 16: the left half deep blue cloth with faint folds, the right half gold for the stripe and finial."""
    blue = [(18, 28, 70), (26, 40, 96), (34, 52, 122), (46, 68, 148)]
    gold = [(150, 104, 28), (196, 146, 44), (232, 190, 74), (250, 224, 128)]
    rng = random.Random(61)
    img = blank(16, 16)
    for y in range(16):
        for x in range(16):
            if x < 8:
                t = 2 + (1 if y % 5 == 1 else 0) - (1 if y % 5 == 3 else 0) - (rng.random() < 0.08)
                put(img, x, y, blue[max(0, min(3, t))])
            else:
                t = 2 - (1 if y % 4 == 3 else 0) + (rng.random() < 0.15)
                put(img, x, y, gold[max(0, min(3, t))])
    return img


def pennant_cloth():
    """40 x 24, drawn on the waving pennant (client/PennantRenderer): deep blue cloth with soft folds and a gold stripe,
    tapering from the pole to a swallow tail; outside the cloth transparent."""
    blue = [(18, 28, 70), (26, 40, 96), (34, 52, 122), (46, 68, 148)]
    gold = [(150, 104, 28), (196, 146, 44), (232, 190, 74), (250, 224, 128)]
    rng = random.Random(62)
    img = Image.new("RGBA", (40, 24), (0, 0, 0, 0))
    for x in range(40):
        half = 12 - x * 0.16                       # tapering
        for y in range(24):
            d = abs(y - 11.5)
            if d > half or x >= 30 and d < (x - 29) * 0.75:  # outside, or in the swallow tail's notch
                continue
            if d < 1.6:
                t = 2 - (1 if x % 7 == 3 else 0) + (rng.random() < 0.15)
                c = gold[max(0, min(3, t))]
            else:
                t = 2 + (1 if x % 9 in (1, 2) else 0) - (1 if x % 9 in (5, 6) else 0) - (rng.random() < 0.08)
                c = blue[max(0, min(3, t))]
            img.putpixel((x, y), c + (255,))
    for y in range(24):                            # a hem along the pole
        if img.getpixel((0, y))[3]:
            img.putpixel((0, y), gold[1] + (255,))
    return img


def window_glow():
    """16 x 16 leaded glass lit from within: warm amber quarries in a diamond lattice of dark lead, brightest low in the
    middle where the fire is."""
    amber = [(150, 74, 20), (196, 108, 30), (232, 150, 52), (250, 196, 96), (255, 230, 160)]
    lead = (46, 34, 26)
    rng = random.Random(83)
    img = blank(16, 16)
    for y in range(16):
        for x in range(16):
            if (x + y) % 6 == 0 or (x - y) % 6 == 0:
                put(img, x, y, lead)
                continue
            glow = 4.2 - abs(x - 7.5) * 0.28 - abs(y - 10) * 0.2 + rng.uniform(-0.6, 0.4)
            put(img, x, y, amber[max(0, min(4, round(glow)))])
    return img


def flagstones():
    """N x N top: worn rectangular flags in staggered rows."""
    rng = random.Random(7)
    img = blank(N, N)
    noise = smooth_noise(rng, N, N, 6)
    y, prev = 0, ()
    for h in (17, 15, 18, 14, 16, 16, 15, 17):
        cuts = joints(rng, N, 14, 28, prev, 4)
        for a, b in zip(cuts, cuts[1:] + [cuts[0] + N]):
            stone_face(img, rng, a, y, b - a, h, rng.choice((3.4, 3.8, 4.2, 4.6)), STONE, noise, bevel=False)
            # worn: a softer, lighter middle
            for k in range(rng.randint(3, 7)):
                put(img, a + rng.randint(2, max(2, b - a - 4)), y + rng.randint(2, h - 4), STONE[5])
        prev, y = cuts, y + h
    return img


def dressed(seed=3, tone=4.3):
    """16 x 16 smooth dressed stone with faint tooling: the corbels and the jambs of arrow loops."""
    rng = random.Random(seed)
    img = blank(16, 16)
    noise = smooth_noise(rng, 16, 16, 4)
    stone_face(img, rng, 0, 0, 16, 16, tone, STONE, noise, chips=False)
    for x in range(2, 14, 3):  # drafted tool lines
        for y in range(3, 13):
            if rng.random() < 0.35:
                put(img, x, y, STONE[round(tone) - 1])
    return img


def grain(img, rng, x0, y0, w, h, tone):
    """Weathered, grainy limestone, as busy as the game's own stones beside it: two-texel blotches, a heavy speckle,
    tooled grooves, pits with a lit lower lip."""
    noise = smooth_noise(rng, 16, 16, 4)
    for y in range(y0, y0 + h):
        for x in range(x0, x0 + w):
            t = tone + (noise(x // 2 * 2, y // 2 * 2) - 0.5) * 1.6
            r = rng.random()
            t += -1 if r < 0.13 else 1 if r < 0.26 else 1.8 if r < 0.28 else 0
            put(img, x, y, STONE[max(0, min(7, round(t)))])
    for _ in range(w * h // 50):  # short slanting chisel grooves, their lower side catching the light
        x, y = rng.randrange(x0 + 1, x0 + w - 2), rng.randrange(y0, y0 + h - 2)
        for k in range(2):
            put(img, x + k, y + k, STONE[3])
            put(img, x + k, y + k + 1, STONE[5])
    for _ in range(w * h // 64):
        x, y = rng.randrange(x0, x0 + w - 1), rng.randrange(y0, y0 + h - 1)
        put(img, x, y, STONE[2])
        put(img, x, y + 1, STONE[6])


def coping_side():
    """A moulded coping: a light arris and roll on top, a shadowed groove, then the plain face; one stone per block."""
    rng = random.Random(11)
    img = blank(16, 16)
    grain(img, rng, 0, 0, 16, 16, 4.2)
    for x in range(15):
        put(img, x, 0, STONE[rng.choice((5, 6, 6))])
        for y in (1, 2):
            put(img, x, y, STONE[rng.choice((4, 5, 5, 3))])
        put(img, x, 3, STONE[rng.choice((1, 2, 2))])
        put(img, x, 4, STONE[rng.choice((2, 3, 3))])
        put(img, x, 15, STONE[rng.choice((1, 2, 2))])
    for y in range(16):
        put(img, 15, y, STONE[rng.choice((1, 2, 2))])
    return img


def coping_top():
    """The top of a coping stone: grainy, its edges knocked about, dark joints."""
    rng = random.Random(12)
    img = blank(16, 16)
    grain(img, rng, 0, 0, 16, 16, 4.3)
    for i in range(15):  # a broken lit arris top and left, sunk joints right and bottom
        if rng.random() < 0.75:
            put(img, i, 0, STONE[rng.choice((5, 6))])
        if rng.random() < 0.65:
            put(img, 0, i, STONE[5])
    for i in range(16):
        put(img, 15, i, STONE[rng.choice((1, 2, 2))])
        put(img, i, 15, STONE[rng.choice((1, 2, 2))])
    for x, y in ((14, 3), (14, 4), (6, 14), (7, 14), (0, 0), (10, 0)):  # knocked edges
        put(img, x, y, STONE[2])
    return img


def merlon_face(left, right, top):
    """One course of big stones per block, the joints of the upper block (``top``) set over from the lower one; a free
    end of the merlon shows a dressed corner margin (``left``, ``right``)."""
    rng = random.Random(31 + left * 2 + right + top * 4)
    img = blank(16, 16)
    noise = smooth_noise(rng, 16, 16, 3)
    stone_face(img, rng, 5 if top else 11, 0, 16, 16, 3.9 if top else 4.3, STONE, noise)
    for side, x0 in ((left, 0), (right, 13)):
        if side:  # the quoin margin: a lighter drafted edge three texels wide
            for y in range(16):
                for x in range(x0, x0 + 3):
                    if y == 15:
                        continue
                    t = 5.2 + (noise(x, y) - 0.5) - (0.9 if (x == x0 + 2 and x0 == 0) or (x == x0 and x0 == 13) else 0)
                    put(img, x, y, STONE[max(0, min(7, round(t)))])
    return img


def merlon_cap():
    """The saddleback cap stone: light weathered top, a drip shadow under it."""
    rng = random.Random(41)
    img = blank(16, 16)
    noise = smooth_noise(rng, 16, 16, 4)
    for y in range(16):
        for x in range(16):
            t = 5.0 + (noise(x, y) - 0.5) * 1.4 + (rng.random() < 0.08) * rng.choice((-1, 1))
            if y == 0:
                t += 1
            if y >= 14:
                t = 2.4
            put(img, x, y, STONE[max(0, min(7, round(t)))])
    return img


def loop_stone():
    """The jambs round an arrow loop: dressed, with joints every half block."""
    img = dressed(17, 4.6)
    for x in range(16):
        put(img, x, 7, MORTAR)
        put(img, x, 15, MORTAR)
    return img


def corbel():
    img = dressed(21, 4.4)
    for x in range(16):
        put(img, x, 0, STONE[6])
        put(img, x, 15, STONE[2])
    return img


def slate():
    """Fish-scale slates: rounded tails, each row half a slate over."""
    rng = random.Random(51)
    img = blank(16, 16, SLATE[0])
    for row in range(4):
        y0 = row * 4
        shift = 0 if row % 2 == 0 else 2
        for n in range(4):
            x0 = n * 4 + shift
            tone = rng.choice((2.6, 3.0, 3.4, 3.8))
            for dy in range(5):  # a slate is 4 wide and 5 tall, its rounded tail over the row below
                for dx in range(4):
                    if dy == 4 and dx in (0, 3):
                        continue
                    t = tone + (1.2 if dx == 0 else 0) - (1.3 if dy == 4 or dx == 3 else 0) - (0.6 if dy == 3 else 0)
                    if rng.random() < 0.1:
                        t += rng.choice((-1, 1))
                    put(img, x0 + dx, y0 + dy, SLATE[max(0, min(6, round(t)))])
    return img


def slate_top():
    rng = random.Random(52)
    img = blank(16, 16, SLATE[1])
    for y in range(16):
        for x in range(16):
            t = 2.4 + (rng.random() < 0.15) * rng.choice((-1, 1)) - (1 if y % 4 == 3 else 0)
            put(img, x, y, SLATE[max(0, min(6, round(t)))])
    return img


TEXTURES = {
    "rampart_ashlar": ashlar, "rampart_ashlar_weathered": lambda: ashlar(1), "rampart_ashlar_mossy": lambda: ashlar(2), "capital_pennant": pennant, "capital_pennant_cloth": pennant_cloth, "window_glow": window_glow,"rampart_flagstones": flagstones, "rampart_dressed": dressed,
    "rampart_coping": coping_side, "rampart_coping_top": coping_top,
    **{f"merlon_{part}{end}": (lambda l, r, t: lambda: merlon_face(l, r, t))("l" in end, "r" in end, part == "top")
       for part in ("face", "top") for end in ("", "_l", "_r", "_lr")},
    "merlon_cap": merlon_cap, "loop_stone": loop_stone, "corbel": corbel,
    "royal_slate": slate, "royal_slate_top": slate_top,
}


def paint():
    TEX.mkdir(parents=True, exist_ok=True)
    out = {}
    for name, f in TEXTURES.items():
        img = f()
        img.save(TEX / f"{name}.png")
        out[name] = img
    return out


def preview(tex):
    """A wall elevation: 16 x 10 blocks of ashlar picked by position (as the game does), merlons and coping on top,
    plus a plain 16 x 16 tiling of vanilla-like stone bricks for scale. Scaled x4."""
    W, H = 18, 12
    img = Image.new("RGBA", (W * 16, H * 16), (150, 190, 230, 255))
    a = tex["rampart_ashlar"]
    for by in range(9):           # world y 0..8, drawn bottom up
        for bx in range(W):
            u, v = bx % 8, 7 - by % 8
            img.paste(a.crop((u * 16, v * 16, u * 16 + 16, v * 16 + 16)), (bx * 16, (H - 1 - by) * 16))
    y = (H - 1 - 9) * 16          # coping course at y 9
    for bx in range(W):
        img.paste(tex["rampart_coping"], (bx * 16, y))
    for bx in range(W):           # merlons two wide, one gap
        if bx % 3 == 2:
            continue
        left, right = bx % 3 == 0, bx % 3 == 1
        end = "_l" if left else "_r"
        img.paste(tex["merlon_face" + end], (bx * 16, y - 16))
        top = tex["merlon_top" + end].copy()
        cap = tex["merlon_cap"]
        top.paste(cap.crop((0, 0, 16, 3)), (0, 0))
        img.paste(top, (bx * 16, y - 32))
    img = img.resize((img.width * 4, img.height * 4), Image.NEAREST)
    sheet = Image.new("RGBA", (img.width + 40 + 16 * 4 * 4, img.height), (40, 40, 44, 255))
    sheet.paste(img, (0, 0))
    x = img.width + 20
    for i, name in enumerate(["rampart_flagstones", "rampart_dressed", "rampart_coping", "rampart_coping_top", "merlon_cap",
                              "loop_stone", "corbel", "royal_slate", "royal_slate_top"]):
        t = tex[name].resize((tex[name].width * 4, tex[name].height * 4), Image.NEAREST)
        if t.width > 64 * 4:
            t = t.resize((256, 256), Image.NEAREST)
        sheet.paste(t, (x + (i % 2) * 130, 10 + (i // 2) * 140)) if t.width <= 64 else sheet.paste(t, (x, 10 + 4 * 140 + 140))
    sheet.save(ROOT / "docs/concept/capital_wall_textures.png")


if __name__ == "__main__":
    t = paint()
    if "preview" in sys.argv:
        preview(t)
