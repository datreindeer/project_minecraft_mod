"""Textures for the Capital's houses (docs/capital-plan.md), in the game's 16-texels-per-block scale, drawn like the
rampart's ashlar: one picture over many blocks, so a wall reads as one timber frame and not as a grid of cubes.

  capital_timber_frame<t>_<p>   64 x 64 (t: '' white limewash, _ochre, _rose, _sage; the slum's _grimy, _patched): one bay of a timber-framed storey, 4 blocks wide and 4 high: a post on its left
                             (the next bay's post closes it on the right), the top plate and the sill beam, and between
                             them lime plaster with the bay's braces (p 0: a rail with a V of braces under it, 1: the window
                             bay, studs framing blocks 1-2 of rows 1-2 for a casement two high, a rail under it, 2: a stud with curved braces up to
                             the plate). Each beam is lit on its upper left and casts a two-texel shadow on the plaster
  capital_timber             16 x 16 end grain-less beam texture: window frames, corner posts
  capital_roof_tiles_<c><k>  16 x 16, four of each colour c (red, umber): clay tiles in staggered rows, each lapping the
                             one below, a tile now and then darker, chipped or lichened; _top the same turned a
                             quarter clockwise, for the stairs' tops (rows along the ridge, lapping down toward -x)
  capital_casement(_lit)     16 x 16 leaded diamond glass: dark with a sky streak, or lit warm from within

Run: python scripts/draw_capital_houses.py [preview]   (preview also draws docs/concept/capital_house_textures.png)
"""
import math
import random
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
TEX = ROOT / "src/main/resources/assets/mechanical/textures/block/capital"

# lime plaster, darkest first: warm off-white with a little ochre in it
PLASTER = [(150, 138, 118), (172, 161, 140), (190, 180, 160), (204, 195, 176), (215, 207, 190), (224, 217, 201), (231, 225, 211), (238, 233, 221)]
# limewash tints: the plaster's tones times these (ochre, rose, sage)
TINTS = {"": (1, 1, 1), "_ochre": (1.0, 0.9, 0.7), "_rose": (1.0, 0.85, 0.8), "_sage": (0.88, 0.95, 0.86),
         # the slum's (docs/capital-plan.md, "Slum: bygget"): a dingy grey limewash gone streaky with soot and rain, and a
         # yellowed one mended in patches of other plasters, a hole here and there showing the laths
         "_grimy": (0.74, 0.71, 0.66), "_patched": (0.9, 0.81, 0.64)}
SLUM = {"_grimy": False, "_patched": True}


def tinted(m):
    return [tuple(min(255, round(v * k)) for v, k in zip(c, m)) for c in PLASTER]


# dark oak timber, darkest first
OAK = [(30, 21, 15), (42, 30, 21), (55, 39, 27), (68, 49, 34), (82, 59, 41), (97, 71, 50), (114, 85, 61)]
LEAD = (44, 44, 50)


def blank(w, h, c=(0, 0, 0)):
    return Image.new("RGBA", (w, h), c + (255,))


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


def pal(p, t):
    return p[max(0, min(len(p) - 1, round(t)))]


# ---------------------------------------------------------------- timber frame bays

class Frame:
    """A bay's layout: per texel which beam covers it (-1 plaster) and that beam's grain direction."""

    def __init__(self, n=64):
        self.n = n
        self.beam = [[-1] * n for _ in range(n)]
        self.dirs = []          # per beam: unit vector along it
        self.pegs = []

    def rect(self, x0, y0, x1, y1):
        k = len(self.dirs)
        self.dirs.append((0.0, 1.0) if y1 - y0 > x1 - x0 else (1.0, 0.0))
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                if 0 <= x < self.n and 0 <= y < self.n:
                    self.beam[y][x] = k

    def line(self, ax, ay, bx, by, width=4.4):
        """A straight brace from a to b, width texels across."""
        k = len(self.dirs)
        L = math.hypot(bx - ax, by - ay)
        ux, uy = (bx - ax) / L, (by - ay) / L
        self.dirs.append((ux, uy))
        for y in range(self.n):
            for x in range(self.n):
                px, py = x + 0.5 - ax, y + 0.5 - ay
                t = px * ux + py * uy
                if -1 <= t <= L + 1 and abs(px * uy - py * ux) <= width / 2 and self.beam[y][x] == -1:
                    self.beam[y][x] = k

    def arc(self, cx, cy, r, a0, a1, width=4.4):
        """A curved brace: the ring r +- width/2 round c between angles a0 and a1 (degrees, y down)."""
        k = len(self.dirs)
        self.dirs.append(None)  # grain follows the curve
        self.centres = getattr(self, "centres", {})
        self.centres[k] = (cx, cy)
        for y in range(self.n):
            for x in range(self.n):
                dx, dy = x + 0.5 - cx, y + 0.5 - cy
                a = math.degrees(math.atan2(dy, dx)) % 360
                if abs(math.hypot(dx, dy) - r) <= width / 2 and (a0 <= a <= a1) and self.beam[y][x] == -1:
                    self.beam[y][x] = k


def layout(pattern):
    f = Frame()
    f.rect(0, 0, 3, 63)            # the post; the plate and sill run over it
    f.rect(0, 0, 63, 3)
    f.rect(0, 60, 63, 63)
    if pattern == 0:
        f.rect(4, 30, 63, 33)
        f.rect(30, 4, 33, 29)
        f.line(4, 59.5, 31, 34)
        f.line(63.9, 59.5, 33, 34)
        f.pegs += [(2, 31), (31, 2), (31, 31), (2, 61), (61, 61)]
    elif pattern == 1:                 # the window bay: studs either side of blocks 1-2 of row 1, a rail under, a cross below
        f.rect(12, 4, 15, 47)          # studs either side of blocks 1-2 of rows 1-2 (a casement two high)
        f.rect(48, 4, 51, 47)
        f.rect(4, 48, 63, 51)          # the rail under the sill
        f.rect(30, 52, 33, 59)         # and a short stud under it
        f.pegs += [(2, 49), (13, 2), (49, 2), (13, 49), (49, 49), (31, 61)]
    else:
        f.rect(30, 4, 33, 59)
        f.rect(4, 42, 29, 45)
        f.rect(34, 42, 63, 45)
        f.arc(24, 24, 20, 180, 270)
        f.arc(54, 24, 20, 180, 270)
        f.pegs += [(2, 2), (31, 2), (31, 43), (2, 43), (2, 61), (31, 61)]
    return f


def bay(pattern, seed, plaster=None):
    plaster = plaster or PLASTER
    rng = random.Random(seed)
    f = layout(pattern)
    n = f.n
    img = blank(n, n)
    cloud = smooth_noise(rng, n, n, 8)
    fine = smooth_noise(rng, n, n, 2)
    grainn = smooth_noise(rng, 64, 64, 4)

    def solid(x, y):
        return 0 <= x < n and 0 <= y < n and f.beam[y][x] >= 0

    # plaster: soft cloud, trowel speckle, grime gathering toward the sill, shadow under and right of each beam
    for y in range(n):
        for x in range(n):
            if solid(x, y):
                continue
            t = 5.2 + (cloud(x, y) - 0.5) * 1.6 + (fine(x, y) - 0.5) * 0.8
            t -= max(0, y - 46) / 16 * 1.3                       # rain splash and grime low in the bay
            r = rng.random()
            t += -0.8 if r < 0.08 else 0.7 if r < 0.16 else 0
            # sun from the upper left: beams above and to the left throw a shadow
            if solid(x, y - 1) or solid(x - 1, y):
                t -= 2.4
            elif solid(x, y - 2) or solid(x - 2, y) or solid(x - 1, y - 1):
                t -= 1.2
            if solid(x, y + 1) or solid(x + 1, y):           # the plaster's lip against a beam
                t += 0.7
            img.putpixel((x, y), pal(plaster, t) + (255,))
    # hairline cracks running off beam corners
    for _ in range(3):
        x, y = rng.randrange(6, n - 6), rng.randrange(6, n - 6)
        for _ in range(rng.randrange(5, 11)):
            if solid(x, y):
                break
            c = img.getpixel((x, y))
            img.putpixel((x, y), tuple(max(0, v - 34) for v in c[:3]) + (255,))
            x += rng.choice((-1, 0, 1))
            y += 1
    # timber: grain along the beam, lit edges top and left, dark edges bottom and right, now and then a check or knot
    for y in range(n):
        for x in range(n):
            k = f.beam[y][x]
            if k < 0:
                continue
            d = f.dirs[k]
            if d is None:
                cx, cy = f.centres[k]
                across = math.hypot(x + 0.5 - cx, y + 0.5 - cy) * 1.0
                along = math.degrees(math.atan2(y - cy, x - cx)) / 6
            else:
                across = (x * d[1] - y * d[0])
                along = (x * d[0] + y * d[1])
            g = math.sin(across * 2.1 + grainn(abs(along) * 0.6 % 64, abs(across) * 2 % 64) * 5)
            t = 3.0 + g * 0.7 + (rng.random() - 0.5) * 0.6
            if not solid(x, y - 1) or not solid(x - 1, y):
                t += 1.6
            if not solid(x, y + 1) or not solid(x + 1, y):
                t -= 1.4
            img.putpixel((x, y), pal(OAK, t) + (255,))
    for _ in range(4):                                       # checks: short dark splits along a beam
        x, y = rng.randrange(n), rng.randrange(n)
        k = f.beam[y][x]
        if k < 0 or f.dirs[k] is None:
            continue
        dx, dy = f.dirs[k]
        for s in range(rng.randrange(3, 7)):
            px, py = round(x + dx * s), round(y + dy * s)
            if solid(px, py) and solid(px + 1, py) and solid(px, py + 1):
                img.putpixel((px, py), OAK[0] + (255,))
    for x, y in f.pegs:                                      # oak pegs at the joints
        img.putpixel((x, y), OAK[1] + (255,))
        img.putpixel((x - 1, y - 1), OAK[5] + (255,))
    return img


# ---------------------------------------------------------------- plain beam, roof tiles, glass

def timber(seed=11):
    rng = random.Random(seed)
    img = blank(16, 16)
    gn = smooth_noise(rng, 16, 16, 4)
    for y in range(16):
        for x in range(16):
            g = math.sin(x * 2.1 + gn(x, y) * 5)
            t = 3.0 + g * 0.7 + (rng.random() - 0.5) * 0.6
            img.putpixel((x, y), pal(OAK, t) + (255,))
    for _ in range(2):
        x, y = rng.randrange(16), rng.randrange(12)
        for s in range(4):
            img.putpixel((x, y + s), OAK[0] + (255,))
    return img


CLAY = {"red": [(62, 26, 20), (88, 38, 28), (112, 50, 36), (134, 62, 44), (154, 76, 54), (172, 92, 66), (188, 112, 84)],
        "umber": [(40, 30, 26), (58, 44, 36), (76, 58, 46), (94, 72, 56), (112, 87, 68), (130, 103, 82), (148, 121, 98)],
        # green-glazed, the Archery Guild's roofs
        "green": [(18, 36, 26), (26, 52, 36), (36, 68, 46), (46, 84, 56), (58, 100, 66), (74, 116, 78), (94, 134, 94)]}
LICHEN = [(112, 112, 80), (126, 124, 90), (98, 102, 78)]


def tiles(colour, seed):
    """Clay tiles in four rows of four texels, each row's joints staggered from the last; a tile's lower texel row is
    its shadow on the one below, its upper left lit, its middle a little rounded."""
    rng = random.Random(seed)
    p = CLAY[colour]
    img = blank(16, 16)
    for row in range(4):
        y0 = row * 4
        x = (row % 2) * 2 + rng.randrange(0, 2)
        widths = []
        while sum(widths) < 16:
            widths.append(rng.choice((4, 4, 5, 3)))
        start = x
        for w in widths:
            tone = 3.6 + rng.uniform(-0.9, 0.9)
            if rng.random() < 0.08:
                tone -= 1.6                                  # a darker, older replacement tile
            moss = rng.random() < 0.035
            for i in range(w):
                for j in range(4):
                    px = (start + i) % 16
                    t = tone + (0.5 if 0 < i < w - 1 else -0.4) + (rng.random() - 0.5) * 0.7
                    if j == 3:
                        t -= 2.2                             # shadow where it laps the row below
                    elif j == 0:
                        t += 0.8
                    if i == w - 1:
                        t -= 1.0                             # joint
                    c = pal(p, t)
                    if moss and j in (1, 2) and rng.random() < 0.55:
                        c = rng.choice(LICHEN)
                    img.putpixel((px, y0 + j), c + (255,))
            start += w
    return img


def casement_clear():
    """Plain old glass: nothing but a few glints, so one looks straight out."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))     # not blank(): that is opaque
    for x, y in ((3, 6), (4, 5), (5, 4), (4, 7), (5, 6), (10, 12), (11, 11), (12, 10)):
        img.putpixel((x, y), (214, 232, 236, 150))
    return img


def casement(lit):
    """Leaded diamond quarries: lead came on a 5-texel diagonal grid, solid, a little darker than the glass and lit on
    one side; the glass see-through, faintly green-grey with a pale streak of sky (or warm and glowing, brightest low in
    the middle, less clear)."""
    img = blank(16, 16)
    for y in range(16):
        for x in range(16):
            if lit:
                d = math.hypot(x - 7.5, y - 10) / 11
                c = (int(250 - 40 * d), int(196 - 64 * d), int(112 - 50 * d))
            else:
                s = 1 if 8 <= (x + 16 - y) % 16 <= 11 else 0     # a diagonal sky reflection
                k = y / 15
                c = (int(70 + 44 * s - 10 * k), int(88 + 46 * s - 12 * k), int(92 + 48 * s - 12 * k))
            a, b = (x + y) % 5 == 0, (x - y) % 5 == 0
            alpha = 170 if lit else 96 + 40 * s              # the glass is seen through, the lit one less (warm light)
            if a or b:
                c = tuple(int(v * 0.5) for v in c) if lit else (54, 56, 60)
                alpha = 255                                   # the lead came is solid
            elif (x + y) % 5 == 1 or (x - y) % 5 == 1:
                c = tuple(min(255, int(v * 1.08)) for v in c)       # a bright lip along the came
            img.putpixel((x, y), c + (alpha,))
    return img


def chimney_pot():
    """16 x 16: the pots' terracotta (top half, banded) and their sooty mouths (bottom half)."""
    img = blank(16, 16)
    rng = random.Random(5)
    for y in range(8):
        for x in range(16):
            t = (150, 82, 56) if y not in (0, 6) else (122, 64, 44)
            j = rng.randint(-8, 8)
            img.putpixel((x, y), tuple(max(0, min(255, v + j)) for v in t) + (255,))
    for y in range(8, 16):
        for x in range(16):
            j = rng.randint(0, 10)
            img.putpixel((x, y), (24 + j, 20 + j, 18 + j, 255))
    return img


def soil(img, pattern, seed, patched):
    """A slum bay: the plaster streaked with soot and rain from the plate and the rails, splashed low, stained; patched: a
    few mended patches of fresher or other plaster with a dark edge, and a hole broken through to the laths."""
    rng = random.Random(seed)
    f = layout(pattern)
    n = f.n
    out = img.copy()

    def plaster(x, y):
        return 0 <= x < n and 0 <= y < n and f.beam[y][x] < 0

    def shade(x, y, k):
        c = out.getpixel((x, y))
        out.putpixel((x, y), tuple(max(0, min(255, round(v * k))) for v in c[:3]) + (255,))
    stain = smooth_noise(rng, n, n, 10)
    for y in range(n):
        for x in range(n):
            if plaster(x, y):
                shade(x, y, 0.84 + stain(x, y) * 0.22 - max(0, y - 44) / 20 * 0.22)
    for _ in range(14):                                    # streaks running down from a beam
        x = rng.randrange(n)
        y = next((yy for yy in range(n) if plaster(x, yy)), n)
        for k in range(rng.randrange(5, 26)):
            if not plaster(x, y + k):
                break
            shade(x, y + k, 0.74 + k * 0.007)
            if rng.random() < 0.15:
                x += rng.choice((-1, 1))
                x = max(0, min(n - 1, x))
    if patched:
        mends = [(214, 204, 178), (184, 150, 106), (160, 156, 146), (206, 170, 132)]
        for i in range(3):
            w, h = rng.randrange(11, 21), rng.randrange(8, 14)
            for _ in range(30):
                x0, y0 = rng.randrange(4, n - w - 4), rng.randrange(4, n - h - 4)
                if all(plaster(x, y) for x in range(x0, x0 + w) for y in range(y0, y0 + h)):
                    break
            else:
                continue
            base = mends[(seed + i) % len(mends)]
            for y in range(y0, y0 + h):
                for x in range(x0, x0 + w):
                    if not plaster(x, y):
                        continue
                    edge = x in (x0, x0 + w - 1) or y in (y0, y0 + h - 1)
                    j = rng.randint(-6, 6)
                    c = tuple(max(0, v - 34) for v in base) if edge and rng.random() < 0.8 else tuple(max(0, min(255, v + j)) for v in base)
                    out.putpixel((x, y), c + (255,))
        for _ in range(30):                                # a hole: plaster fallen away, the laths behind
            w, h = rng.randrange(6, 10), rng.randrange(5, 8)
            x0, y0 = rng.randrange(4, n - w - 4), rng.randrange(8, n - h - 8)
            if all(plaster(x, y) for x in range(x0 - 1, x0 + w + 1) for y in range(y0 - 1, y0 + h + 1)):
                for y in range(y0, y0 + h):
                    for x in range(x0, x0 + w):
                        rag = (x in (x0, x0 + w - 1) or y in (y0, y0 + h - 1)) and rng.random() < 0.4
                        if rag:
                            continue
                        lath = (y - y0) % 2 == 0
                        out.putpixel((x, y), (pal(OAK, 4 + rng.random()) if lath else (34, 26, 20)) + (255,))
                break
    return out


def main():
    TEX.mkdir(parents=True, exist_ok=True)
    out = {}
    for tint, m in TINTS.items():
        for p in range(3):
            out[f"capital_timber_frame{tint}_{p}"] = bay(p, 40 + p, tinted(m))
            if tint in SLUM:
                out[f"capital_timber_frame{tint}_{p}"] = soil(out[f"capital_timber_frame{tint}_{p}"], p, 70 + p * 3 + len(tint), SLUM[tint])
    out["capital_chimney_pot"] = chimney_pot()
    out["capital_timber"] = timber()
    for c in CLAY:
        for k in range(4):
            out[f"capital_roof_tiles_{c}{k}"] = tiles(c, sum(map(ord, c)) * 7 + k)
            out[f"capital_roof_tiles_{c}{k}_top"] = out[f"capital_roof_tiles_{c}{k}"].rotate(-90)   # for the stairs: laps toward -x
    out["capital_casement"] = casement(False)
    out["capital_casement_lit"] = casement(True)
    out["capital_casement_clear"] = casement_clear()
    for name, img in out.items():
        img.save(TEX / f"{name}.png")
    if "preview" in sys.argv:
        preview(out)


def preview(t):
    """A gable wall elevation: two storeys of three bays over a stone ground floor, a tiled roof slope, windows set in."""
    W, H = 16 * 12, 16 * 14
    img = blank(W, H, (150, 190, 230))
    for s in range(2):
        for b in range(3):
            img.paste(t[f"capital_timber_frame_{(b + s) % 3}"], (b * 64, 64 + s * 64))
    for s in range(2):
        for b in range(3):
            if (b + s) % 3 == 1:                     # casements in the window bays
                for dx in (1, 2):
                    img.paste(t["capital_casement_lit" if s else "capital_casement"], (b * 64 + dx * 16, 64 + s * 64 + 16))
    for i in range(12):                              # a stone ground floor
        for j in range(3):
            img.paste((112, 112, 118), (i * 16, 192 + j * 16 - 0, i * 16 + 15, 192 + j * 16 + 15))
    for r in range(4):                               # roof slope tiles over the top
        for i in range(12):
            img.paste(t[f"capital_roof_tiles_{'red' if i % 5 else 'umber'}{(i * 7 + r) % 4}"], (i * 16, r * 16))
    img = img.resize((W * 4, H * 4), Image.NEAREST)
    (ROOT / "docs/concept").mkdir(parents=True, exist_ok=True)
    img.save(ROOT / "docs/concept/capital_house_textures.png")


if __name__ == "__main__":
    main()
