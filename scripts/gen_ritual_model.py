"""The Ritual Circle as one sculpture of box models instead of blocks: a look prototype, drawn without the client.

One shape runs through all of it, the talon: the four obelisks are fangs hooked in over the circle, the altar's claws
cup the blood bowl, the braziers stand on them, the outer stones lean in like teeth, and four chains bind the Eye that
hangs over the bowl. The floor is rings of flagstones laid round (every flag turned to its place on the ring, some
heaved, some gone) over ground that burns in the joints, with the cracks, the four channels and the glyph band carved
across them from one polar picture.

    python scripts/gen_ritual_model.py                      writes the mod's files
    python scripts/gen_ritual_model.py --shots <dir> [--quick]   only draws pictures

Pieces: floor, altar, eye, obelisk (with its chain), brazier, four outer stones; each in seven looks (RitualProps.GLOW: 0
the Rift's ember, then Ritual.Group order: its boss's glow and its land's touch). Writes textures/entity/ritual/
<piece>_<look>[_glow].png, client/ritual/RitualGeometry.java, and the ground under the flags, textures/block/ritual/
floor_<look>[_glow].png (RitualProps.Floor's 15 x 15 block picture; run after gen_ritual_blocks.py). Drawn by
client/ritual/RitualAltarRenderer over the circle's blocks, which keep the collision and stand where they stood: the
obelisks at (+-4, +-4), the braziers at (+-7, 0) and (0, +-7), the altar two blocks tall on its 5 x 5 dais.
"""
import math
import random
import sys
import zlib
from pathlib import Path
from types import SimpleNamespace

import numpy as np
from PIL import Image

import model_scene as ms
from box_paint import Model, h as hsh, java_method, lerp, pack, paint, shade, write_java
from critter_paint import mv, world

STOPS = [0, .3, .55, .8, 1.0]
GLOWS = [[(30, 6, 2), (176, 34, 8), (255, 90, 42), (255, 179, 71), (255, 226, 160)],  # gen_ritual_blocks.GLOWS, look 0-6
         [(6, 18, 52), (26, 92, 200), (46, 134, 255), (154, 212, 255), (240, 250, 255)],
         [(40, 16, 2), (200, 106, 16), (255, 166, 42), (255, 216, 120), (255, 246, 210)],
         [(18, 28, 4), (85, 124, 12), (138, 184, 20), (196, 236, 48), (251, 255, 224)],
         [(6, 24, 8), (44, 122, 34), (70, 176, 48), (111, 224, 74), (240, 255, 224)],
         [(40, 8, 2), (200, 70, 10), (255, 122, 18), (255, 195, 90), (255, 240, 192)],
         [(6, 22, 14), (40, 110, 70), (63, 154, 100), (141, 255, 176), (217, 255, 224)]]
STONE = [(15, 14, 20), (27, 25, 34), (41, 38, 51), (58, 54, 70), (80, 75, 95)]  # Rift black, a violet cast
BLOOD = [(24, 6, 9), (40, 9, 12), (58, 13, 16), (78, 19, 20), (102, 30, 27)]  # bloodstone: dried, not painted (daylight shows it raw)
IRON = [(16, 16, 19), (28, 28, 32), (42, 41, 46), (60, 58, 62), (84, 80, 82)]
ASH = [(26, 24, 29), (38, 36, 41), (52, 49, 54), (68, 65, 69), (88, 84, 87)]
GORE = [(30, 2, 5), (58, 4, 8), (92, 9, 12), (132, 20, 18)]
CHALK = [(120, 122, 112), (158, 160, 148), (196, 197, 184), (226, 226, 214)]
TOUCH = [None,  # the land's touch on the stone: rime, sand, moss, mud, slate, chalk
         [(150, 180, 205), (185, 210, 230), (215, 232, 245), (240, 248, 255)], [(150, 120, 74), (180, 150, 98), (205, 178, 124), (226, 204, 154)],
         [(44, 70, 30), (62, 94, 38), (84, 118, 48), (110, 140, 62)], [(30, 24, 18), (46, 36, 26), (62, 50, 36), (80, 66, 48)],
         [(58, 66, 80), (76, 86, 102), (98, 108, 124), (122, 132, 146)], CHALK]
T = SimpleNamespace(glow=GLOWS[0], heat=0.75, touch=None)  # the look being painted
OUT = ms.ROOT / "src/main/resources/assets/mechanical/textures"
FACE = {"top": 0, "bottom": 1, "front": 2, "back": 3, "left": 4, "right": 5}
RUNES = [[r for r in s.split("/")] for s in (
    "..#../.###./#.#.#/..#../..#../..#../..#..", "#...#/#...#/.#.#./..#../.#.#./#...#/#...#",
    "..#../.#.#./#...#/#...#/#...#/.#.#./..#..", "#..../##.../#.#../#..#./#.#../##.../#....",
    "#.#.#/#.#.#/#.#.#/.###./..#../..#../..#..", "..#../..#../#####/..#../..#../.#.#./#...#",
    "#...#/##.##/#.#.#/#...#/#...#/#...#/#...#", ".###./.#.#./.###./..#../..#../.###./..#..")]
_salt = {}


def pick(r, t):
    return r[max(0, min(len(r) - 1, int(t * len(r))))]


def ramp(t):
    t = max(0.0, min(1.0, t))
    for k in range(4):
        if t <= STOPS[k + 1]:
            return lerp(T.glow[k], T.glow[k + 1], (t - STOPS[k]) / (STOPS[k + 1] - STOPS[k]))
    return T.glow[-1]


def salt(key):
    if key not in _salt:
        _salt[key] = zlib.crc32(key.encode()) % 9973
    return _salt[key]


def adiff(a, b):
    return (a - b + math.pi) % (2 * math.pi) - math.pi


class Piece(Model):
    """A model whose materials are functions q -> rgb or (rgb, heat): heat lights the texel on the glow layer and darkens
    it in the skin, so skin + glow gives the ramp's colour and not white."""
    def __init__(self, name, size=(256, 256)):
        super().__init__(name, size, 1, self._colour)
        self.lit = {}

    def _colour(self, mat, q):
        out = mat(q)
        if out is None:
            return None
        rgb, heat = out if out[0] is None or isinstance(out[0], tuple) else (out, 0.0)
        heat = min(1.0, heat * T.heat)
        if heat > 0.05:
            self.lit[(q.tx, q.ty)] = (*ramp(heat), 255)
        if rgb is None:
            return None  # light alone (a flame): nothing is left of it once the circle is dead
        if heat > 0.05:
            rgb = lerp(rgb, shade(ramp(heat), .3), min(1.0, heat * 1.5))
        return rgb

    def finish(self):
        uv = pack(self.parts, *self.size)
        skin = paint(self.parts, uv, self.size, 1)
        glow = Image.new("RGBA", self.size, (0, 0, 0, 0))
        for at, c in self.lit.items():
            glow.putpixel(at, c)
        return SimpleNamespace(parts=self.parts, uv=uv, skin=skin, glow=glow, size=self.size, boxes=sum(len(p["cubes"]) for p in self.parts))


# ---------------------------------------------------------------- materials

def rock(q, r=STONE, tone=.45, grain=3, edges=True, chalk=0.0):
    """Blotched stone in whole pixels: tops lighter, a chipped light edge along the top of each side, a dark foot."""
    s = salt(q.key) + FACE[q.face] * 13
    t = tone + (hsh(q.i // grain, q.j // grain, s) - .5) * .36 + (hsh(q.i, q.j, s + 5) - .5) * .14
    top = q.face == "top"
    if top:
        t += .14
        if edges and (q.i in (0, q.fw - 1) or q.j in (0, q.fh - 1)):
            t -= .16
    elif q.face == "bottom":
        t -= .3
    else:
        t -= .16 * q.j / max(1, q.fh - 1)
        if q.j == 0:
            t += .2
        if q.i in (0, q.fw - 1):
            t -= .1
    if chalk and T.touch and hsh(q.i // 4, q.j // 4, s + 90) > .45:  # the land's touch: thin, in patches, thickest on the edges
        rim = top and (q.i < 2 or q.j < 2 or q.i >= q.fw - 2 or q.j >= q.fh - 2)
        if hsh(q.i, q.j, s + 91) < chalk * (.44 if rim else .14 if top else .4 if q.j < 2 else .04):
            return lerp(pick(r, t), pick(T.touch, .6 * hsh(q.tx, q.ty, 17)), .55)
    return pick(r, t)


def veined(q, r=STONE, tone=.52, chalk=1.0):
    """Outer stone: bloodstone veins that smoulder faintly."""
    s = salt(q.key) + FACE[q.face]
    if q.face not in ("top", "bottom") and q.fw >= 5 and hsh(s, 0, 9) > .3:  # one wandering vein down the face
        cx = q.fw * (.3 + .4 * hsh(s, 1, 2)) + 1.3 * math.sin(q.j * .28 + s) + .5 * math.sin(q.j * .8 + s * 2)
        if abs(q.i + .5 - cx) < .6 and hsh(q.j // 6, s, 3) > .18:
            return lerp(pick(BLOOD, .7), shade(ramp(.55), .6), .6), .17  # in the circle's own colour
        if abs(q.i + .5 - cx) < 1.6:
            return shade(rock(q, r, tone), .7)
    return rock(q, r, tone, chalk=chalk)


CRACKS = [(.31, .95), (1.07, .7), (1.93, 1.0), (2.7, .8), (3.62, .9), (4.4, .72), (5.28, 1.0), (5.96, .62)]


def carve(wx, wz):
    """What is cut into the floor at a world point (blocks): 'core' (the burning bottom of a cut) or 'wall', and its heat.
    Four straight channels run from the pillar to the obelisks; eight cracks wander out from under the dais."""
    px = math.hypot(wx, wz) * 16
    th = math.atan2(wx, wz)
    if 13 < px < 96:
        for k in range(4):
            d = abs(adiff(th, math.pi / 4 + k * math.pi / 2)) * px
            if d < .75:
                return "core", .95 - px / 96 * .35
            if d < 1.9:
                return "wall", .2
    for a0, reach in CRACKS:
        end = reach * 122
        if 27 < px < end:
            a = a0 + .1 * math.sin(px * .12 + a0 * 7) + .05 * math.sin(px * .33 + a0)
            d = abs(adiff(th, a)) * px
            w = .45 + (1 - px / end) * .8
            if d < w * .6:
                return "core", (1 - px / end) * .7 + .18
            if d < w + .7:
                return "wall", .1
    return None, 0.0


def flag(ri, k, depth):
    """A floor flag: its top carved from the circle's one picture, a glyph on each flag of the second ring."""
    rune = RUNES[(k * 5 + ri * 3) % len(RUNES)]

    def m(q):
        if q.face != "top":
            c = rock(q, STONE, .3)
            return (c, .28) if q.j >= q.fh - 1 else c  # the burning ground lights its foot
        kind, heat = carve(-q.X / 16, q.Z / 16)
        if kind == "core":
            return STONE[0], heat
        c = rock(q, BLOOD if ri == 1 else STONE, .42 if ri == 1 else .5 - ri * .03, edges=False, chalk=.25 * ri)
        if kind == "wall":
            return shade(c, .5), heat
        if abs(q.x) > q.box[3] / 2 - 1 or abs(q.z) > depth / 2 - 1:
            return shade(c, .68)  # the worn joint
        if ri == 1:
            gx, gy = math.floor(q.x + 2.5), math.floor(q.z + 3.5)
            if 0 <= gx < 5 and 0 <= gy < 7 and rune[gy][gx] == "#":
                return STONE[0], .62
            if -1 <= gx < 6 and -1 <= gy < 8:
                return shade(c, .8)  # the bed the glyph is cut in
        return c
    return m


def kerb(q):
    return rock(q, BLOOD, .4, chalk=.35)


def dais(step):
    def m(q):
        if q.face == "top":
            wx, wz = -q.X / 16, q.Z / 16
            px = math.hypot(wx, wz) * 16
            kind, heat = carve(wx, wz)
            if kind == "core":
                return STONE[0], heat
            c = rock(q, BLOOD if step == 0 else STONE, .45, edges=False)
            if kind == "wall":
                return shade(c, .5), heat
            if step == 1 and 19 <= px < 20.2:
                return STONE[0], .7  # the ember groove round the pillar
            if step == 1 and (18 <= px < 19 or 20.2 <= px < 21.2):
                return shade(c, .6)
            if px > (40 if step == 0 else 27) - 1.3:
                return shade(c, 1.25)  # the worn lip of the step
            return c
        c = rock(q, BLOOD if step == 0 else STONE, .4)
        return (STONE[0], .55) if step == 1 and q.j == 2 else c
    return m


def pillar(q):
    if q.face not in ("top", "bottom") and q.i == q.fw // 2 and q.j % 4 != 3:
        return STONE[0], .45  # a line of light down each face
    return rock(q, STONE, .4)


def slot(q):
    return (STONE[0], .9) if q.face not in ("top", "bottom") and q.j == 1 else rock(q, IRON, .45)


def bowl(q):
    if q.face == "top":
        px = math.hypot(q.X, q.Z)
        if px < 11.5:  # the blood
            t = .4 + .28 * math.sin(math.atan2(q.X, q.Z) * 2 + px * .7) + (hsh(q.tx, q.ty, 9) - .5) * .2
            return (pick(GORE, t), .3) if t > .62 else pick(GORE, t)
    return rock(q, STONE, .5)


def rim(q):
    return rock(q, BLOOD, .55)


def claw(i, n):
    """A talon's segment i of n: black, a smouldering vein down the inside, the tip hot."""
    def m(q):
        c = rock(q, STONE, .36 + .05 * i, grain=2)
        if i >= n - 2 and q.face != "bottom":
            return c, (.35 if i == n - 2 else .85) * (1 - .5 * q.j / max(1, q.fh - 1))
        if q.face == "back" and q.i == q.fw // 2 and hsh(q.j // 2, i, 5) > .25:
            return pick(BLOOD, .8), .3
        return c
    return m


def lid(up, layer):
    """A lid's layer (0 at the seam): plates of dark iron, light leaking out of the seam between the two lids."""
    def m(q):
        c = rock(q, IRON, .5 - .06 * layer, grain=2)
        if q.face in ("front", "left", "right", "back"):
            if layer == 0 and q.j == (q.fh - 1 if up else 0):
                return STONE[0], (.8 if q.face == "front" else .4) * (.55 + .45 * hsh(q.i // 2, 2, 7))
            if q.face == "front" and q.i % 4 == 1 and layer < 2:
                return shade(c, .6)  # the lid's folds
        if q.face == ("bottom" if up else "top") and layer == 0:
            return pick(GORE, .1 + .5 * hsh(q.i // 2, q.j // 2, 8))  # its wet inside, seen when it is open
        return c
    return m


def ball(q):
    if q.face == "front":
        rr = math.hypot(q.x, q.y)
        if abs(q.x) < 1 and abs(q.y) < 5.2:
            return (3, 2, 3)  # the slit
        if abs(q.x) < 2 and abs(q.y) < 6.2:
            return STONE[0], .78 / T.heat
        if -4 <= q.x < -2 and -5 <= q.y < -3:
            return (255, 255, 255), .9  # the wet highlight
        if rr < 6.7:
            return STONE[0], (.4 + .22 * hsh(int(math.atan2(q.x, q.y) * 5), int(rr * .5), 3) + .12 * (rr > 5)) / T.heat
        if rr < 7.8:
            return (8, 3, 5)
    v = (q.i * 2 + q.j * 3 + int(2 * math.sin(q.j))) % 11 == 0
    return pick(GORE, .95 if v else .45 + .3 * hsh(q.i // 2, q.j // 2, 6)), .1 / T.heat


def iron(q):
    return rock(q, IRON, .45, grain=2)


def link(zone):
    def m(q):
        c = rock(q, IRON, .4 + .1 * zone, grain=1)
        return (c, (0, .15, .4)[zone]) if zone and q.face not in ("front", "back") and q.i in (1, q.fw - 2) else c
    return m


def shaft(i):
    """The obelisk's segment i: a carved channel of burning runes up the face it turns to the altar, the slit eye on top."""
    def m(q):
        c = rock(q, STONE, .4 + .03 * i)
        if q.face == "front" and i < 2:
            cx = q.i - (q.fw - 5) // 2
            if 0 <= cx < 5:
                row = q.j % 9
                if row < 7 and RUNES[(q.j // 9 + i * 3) % len(RUNES)][row][cx] == "#":
                    return STONE[0], .7
                return STONE[0]
            if cx in (-1, 5):
                return shade(c, .55)
        if q.face == "front" and i == 2:  # the eye
            x, y = q.i - (q.fw - 1) / 2, q.j - 8
            half = 3.2 * (1 - (y / 7) ** 2) if abs(y) < 7 else -1
            if abs(x) <= half:
                return ((3, 2, 3) if abs(x) < 1 and abs(y) < 4.5 else STONE[0]), (0 if abs(x) < 1 and abs(y) < 4.5 else .85)
            if abs(x) <= half + 1.2:
                return STONE[0]
        if q.face in ("left", "right") and q.i == q.fw // 2 and hsh(q.j // 3, i, 8) > .55:
            return pick(BLOOD, .7), .22
        return c
    return m


def collar(q):
    return (STONE[0], .6) if q.face not in ("top", "bottom") and q.j == 1 else rock(q, BLOOD, .5)


def spike(q):
    return rock(q, STONE, .32, grain=2)


def coals(q):
    if q.face == "top" and 0 < q.i < q.fw - 1 and 0 < q.j < q.fh - 1:
        return STONE[0], .45 + .5 * hsh(q.i // 2, q.j // 2, 12)
    return rock(q, IRON, .4, grain=2)


TONGUES = [3, 6, 8, 11, 13, 10, 12, 8, 5, 2]


def flame(q):
    up = q.fh - q.j  # 1 at the foot
    top = TONGUES[q.i % len(TONGUES)] * q.fh / 13
    if up > top or (up > top - 2 and hsh(q.i, q.j, 2) < .35):
        return None
    return None, 1.0 - .75 * up / max(1.0, top)


def smooth(x, y, s):
    """Value noise, 0-1."""
    x0, y0 = math.floor(x), math.floor(y)
    fx, fy = x - x0, y - y0
    fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
    a, b, c, d = hsh(x0, y0, s), hsh(x0 + 1, y0, s), hsh(x0, y0 + 1, s), hsh(x0 + 1, y0 + 1, s)
    return (a + (b - a) * fx) * (1 - fy) + (c + (d - c) * fx) * fy


# ---------------------------------------------------------------- shapes

def poly(m, name, mat, R, h0, hgt, n, parent=None, pivot=(0, 0)):
    """A regular 2n-sided prism standing on height h0: n bars crossed through its axis."""
    wd = max(1, round(2 * R * math.tan(math.pi / (2 * n))))
    for k in range(n):
        m.part(f"{name}{k}", parent, (pivot[0], 24 - h0 + k * .04, pivot[1]), (0, k * math.pi / n, 0))  # each a hair lower: no two tops in one plane
        m.box(f"{name}{k}", mat, -R, -hgt, -wd / 2, 2 * R, hgt, wd)


def spine(m, name, parent, pivot, segs, mat, yaw=0.0):
    """A fang: boxes end to end, each bent a little more. segs: (w, length, d, xRot[, zRot]). Returns the last part."""
    for i, (w, ln, d, rx, *rz) in enumerate(segs):
        m.part(f"{name}{i}", parent if i == 0 else f"{name}{i - 1}", pivot if i == 0 else (0, -(segs[i - 1][1] - 1.5), 0),
               (rx, yaw if i == 0 else 0, rz[0] if rz else 0))
        m.box(f"{name}{i}", mat(i, len(segs)), -w / 2, -ln, -d / 2, w, ln, d)
    return f"{name}{len(segs) - 1}"


RINGS = [(36, 52, 16), (53, 71, 20), (72, 92, 28), (93, 113, 34)]  # inner and outer radius in pixels, flags
OBELISK, BRAZIER, EYE = 4 * math.sqrt(2) * 16, 112, 62  # how far out the obelisks and braziers stand (pixels), how high the Eye hangs


def floor():
    m = Piece("floor", (512, 512))
    rnd = random.Random(51)
    for ri, (a, b, n) in enumerate(RINGS):
        depth, off, t = b - a, rnd.random(), math.tan(math.pi / n)
        for k in range(n):
            phi = (k + off) / n * 2 * math.pi
            held = (ri >= 2 and min(abs(adiff(phi, math.pi / 4 + j * math.pi / 2)) for j in range(4)) < .2
                    or ri == 3 and min(abs(adiff(phi, j * math.pi / 2)) for j in range(4)) < .16)  # something stands on it
            wild = 0 if held else 1 + ri * .7
            if rnd.random() < (0, .03, .09, .16)[ri] * bool(wild):
                continue  # gone: the ground burns in the hole
            rm, name = (a + b) / 2, f"f{ri}_{k}"
            heave = wild and rnd.random() < .08
            m.part(name, None, (math.sin(phi) * rm, 22.5 - (rnd.choice((0, 0, .5, 1)) if wild else 0) - 2 * heave, math.cos(phi) * rm),
                   (rnd.uniform(-1, 1) * (.2 if heave else .045) * wild, phi, rnd.uniform(-1, 1) * (.14 if heave else .045) * wild))
            for half, r0 in ((0, a), (1, rm)):  # two boxes, the outer wider: a flag that widens as its ring does
                w = max(4, int(2 * r0 * t) - 1)
                m.box(name, flag(ri, k, depth), -w / 2, 0, -depth / 2 + half * depth / 2, w, 3, depth // 2)
    n = 46
    for k in range(n):  # the kerb: a ragged ring of bloodstone teeth
        phi, hgt = (k + .5) / n * 2 * math.pi, rnd.choice((4, 5, 5, 6, 7, 9))
        if rnd.random() < .13 or min(abs(adiff(phi, j * math.pi / 2)) for j in range(4)) < .09:
            continue  # gone, or a brazier stands in its place
        m.part(f"k{k}", None, (math.sin(phi) * 119, 24, math.cos(phi) * 119),
               (rnd.uniform(-.1, .1), phi + rnd.uniform(-.07, .07), rnd.uniform(-.1, .1)))
        m.box(f"k{k}", kerb, -7, -hgt, -5, 14, hgt + 2, 10)
        if rnd.random() < .3:
            m.part(f"kt{k}", f"k{k}", (rnd.uniform(-3, 3), -hgt + 1, 0), (-.35, 0, rnd.uniform(-.3, .3)))
            m.box(f"kt{k}", spike, -1.5, -5, -1.5, 3, 5, 3)
    return m


def altar():
    m = Piece("altar", (512, 512))
    poly(m, "step_a", dais(0), 40, 0, 6, 6)  # the dais blocks: 6 and 12 high
    poly(m, "step_b", dais(1), 27, 6, 6, 6)
    poly(m, "pillar", pillar, 6, 12, 13, 4)
    poly(m, "slot", slot, 8, 17, 3, 4)
    poly(m, "cup", rim, 10, 24, 3, 4)
    poly(m, "bowl", bowl, 14, 27, 3, 4)
    for k in range(8):  # the lip: the blood lies below it
        m.part(f"lip{k}", None, (0, -6 + k * .04, 0), (0, k * math.pi / 4, 0))
        m.box(f"lip{k}", rim, -6, -2, 11, 12, 2, 3)
    for k in range(4):  # the claws that cup the bowl and hold the Eye up
        m.part(f"claw{k}", None, (0, 12, 0), (0, math.pi / 4 + k * math.pi / 2, 0))
        spine(m, f"c{k}_", f"claw{k}", (0, 0, -22), [(8, 18, 8, .3), (7, 16, 7, -.55), (6, 13, 5, -.6), (4, 10, 4, -.5), (2, 6, 2, -.3)], claw)
    return m


def eye():
    m = Piece("eye")
    m.part("eye", None, (0, 24 - EYE, 0))
    for b in ((-8, -8, -8, 16, 16, 16), (-10, -6, -6, 20, 12, 12), (-6, -10, -6, 12, 20, 12), (-6, -6, -10, 12, 12, 20)):
        m.box("eye", ball, *b)
    for sx in (-1, 1):
        for sz in (-1, 1):
            m.box("eye", iron, sx * 12 - 1.5, -1.5, sz * 11 - 1.5, 3, 3, 3)  # where the chains take hold
    # the lids: two stepped halves of an almond, pointed at the corners, that part like jaws when it opens
    for name, up, layers in (("lid_up", True, ((17, 3, -12, 11), (14, 3, -12, 11), (10, 3, -11, 10), (5, 2, -9, 8))),
                             ("lid_low", False, ((17, 3, -12, 11), (13, 3, -11, 10), (7, 2, -9, 8)))):
        m.part(name, "eye", (0, 0, 0))
        y = 0
        for i, (hw, hh, z0, z1) in enumerate(layers):
            m.box(name, lid(up, i), -hw, -y - hh if up else y, z0, 2 * hw, hh, z1 - z0)
            y += hh
        for x in ((-13, -9, -5, -.5, 4, 8, 12) if up else (-11, -7, -2.5, 2, 6, 10)):  # lashes of iron
            m.part(f"lash{name}{int(x * 2 + 30)}", name, (x + .5, -2 if up else 2, -12), (-.6 if up else .6, 0, 0))
            m.box(f"lash{name}{int(x * 2 + 30)}", spike, -.5, -.5, -6, 1, 1, 6, key="lash")
    for x, ln in ((-7, 7), (0, 10), (7, 7)):  # a crown of spines on its brow
        m.part(f"crown{x + 7}", "lid_up", (x, -10 if x else -11, 3), (-.55, 0, x * .04))
        m.box(f"crown{x + 7}", spike, -1.5, -ln, -1.5, 3, ln, 3)
        m.part(f"crownt{x + 7}", f"crown{x + 7}", (0, -ln + 1, 0), (.6, 0, 0))
        m.box(f"crownt{x + 7}", spike, -.5, -5, -.5, 1, 5, 1, key="crownt")
    return m


OPEN = {"lid_up": ((0, 0, 0), (-.62, 0, 0)), "lid_low": ((0, 0, 0), (.42, 0, 0))}


def obelisk():
    m = Piece("obelisk", (256, 256))
    m.part("base", None, (0, 24, 0))
    m.box("base", rim, -10, -5, -10, 20, 5, 20)
    m.box("base", spike, -8, -8, -8, 16, 3, 16)
    segs = [(13, 28, 11, .07), (11, 25, 9, .11), (9, 21, 8, .17), (6, 13, 5, .3), (3, 9, 3, .34), (1, 5, 1, .2)]
    tip = spine(m, "s", "base", (0, -7, 0), segs, lambda i, n: shaft(i))
    for i in (0, 1):
        w, ln, d = segs[i][:3]
        m.box(f"s{i}", collar, -w / 2 - 1, -ln + 1, -d / 2 - 1, w + 2, 3, d + 2)
        for j in (0, 1):  # a ridge of spines down its back
            m.part(f"dorsal{i}{j}", f"s{i}", (0, -ln * (.3 + .4 * j), d / 2), (-1.0, 0, 0))
            m.box(f"dorsal{i}{j}", spike, -1, -7 + 2 * i, -1, 2, 7 - 2 * i, 2)
    for sx in (-1, 1):  # horns
        m.part(f"horn{'lr'[sx > 0]}", "s2", (sx * 3.5, -12, 0), (.45, 0, sx * 1.05))
        m.box(f"horn{'lr'[sx > 0]}", spike, -2.5, -9, -2, 5, 9, 4)
        m.part(f"hornt{'lr'[sx > 0]}", f"horn{'lr'[sx > 0]}", (0, -8, 0), (.5, 0, -sx * .35))
        m.box(f"hornt{'lr'[sx > 0]}", spike, -1.5, -7, -1.5, 3, 7, 3)
        m.part(f"hornp{'lr'[sx > 0]}", f"hornt{'lr'[sx > 0]}", (0, -6, 0), (.4, 0, -sx * .3))
        m.box(f"hornp{'lr'[sx > 0]}", spike, -.5, -5, -.5, 1, 5, 1)
    R, t = world(m.parts, tip)  # the chain: from the hooked point down to the Eye's casing
    a = np.array(t) + mv(R, (0, -4, 0))
    b = np.array((0, 24 - EYE, -(OBELISK - 15)))
    n = int(np.linalg.norm(b - a) * 1.06 / 4.5)
    at = lambda u: a + (b - a) * u + np.array((0, 13 * 4 * u * (1 - u), 0))  # noqa: E731
    for i in range(n):
        u = (i + .5) / n
        d = at(u + .01) - at(u - .01)
        m.part(f"chain{i}", None, tuple(at(u)), (math.atan2(-d[1], d[2]), 0, 0))
        zone = 0 if u < .5 else 1 if u < .8 else 2
        m.box(f"chain{i}", link(zone), *((-1.5, -1, -3, 3, 2, 6) if i % 2 else (-1, -1.5, -3, 2, 3, 6)), key=f"link{i % 2}{zone}")
    return m


def brazier():
    m = Piece("brazier")
    for k in range(3):
        m.part(f"leg{k}", None, (0, 24, 0), (0, k * math.pi * 2 / 3 + .5, 0))
        spine(m, f"l{k}_", f"leg{k}", (0, 0, -8), [(3, 7, 3, -.45), (2, 6, 2, .6)], lambda i, n: iron)
    poly(m, "pan", iron, 6, 9, 3, 4)
    poly(m, "fire", coals, 8, 12, 3, 4)  # the brazier block is 12 high, its flame particles at 15
    for k in range(4):
        m.part(f"prong{k}", None, (0, 9, 0), (0, math.pi / 4 + k * math.pi / 2, 0))
        m.part(f"prongt{k}", f"prong{k}", (0, 0, -7), (.45, 0, 0))
        m.box(f"prongt{k}", spike, -1, -6, -1, 2, 6, 2, key="prong")
    for k, (w, hh) in enumerate(((8, 9), (8, 9))):  # low tongues: the block's own flame particles burn over them
        m.part(f"flame{k}", None, (0, 9, 0), (0, k * math.pi / 2 + math.pi / 4, 0))
        m.box(f"flame{k}", flame, -w / 2, -hh, 0, w, hh, 0)
    return m


def stone(kind):
    m = Piece("stone_" + kind)
    mat = lambda i=0, n=0: veined  # noqa: E731
    m.part("foot", None, (0, 24, 0))
    if kind == "fang":
        spine(m, "s", "foot", (0, 1, 0), [(15, 24, 11, .1), (12, 21, 9, .16), (8, 17, 7, .25), (4, 10, 4, .3), (2, 6, 2, .2)], mat)
        spine(m, "t", "foot", (9, 1, 2), [(6, 13, 6, .1, .35), (3, 8, 3, .2, -.2)], mat, yaw=.3)
    elif kind == "twin":
        spine(m, "s", "foot", (-5, 1, 0), [(9, 20, 8, .12, -.22), (6, 15, 6, .2, .1), (3, 9, 3, .25)], mat)
        spine(m, "t", "foot", (5, 1, 1), [(8, 14, 7, .2, .25), (5, 11, 5, .2, -.1), (2, 7, 2, .2)], mat, yaw=-.3)
    elif kind == "stub":
        m.part("stub", "foot", (0, 1, 0), (.1, .3, -.08))
        m.box("stub", veined, -8, -11, -6, 16, 11, 12)
        m.box("stub", veined, -7, -16, -2, 5, 5, 5)
        m.box("stub", veined, 2, -14, -4, 4, 3, 6)
        for i, (x, z, r) in enumerate(((-13, 5, .5), (11, -8, 1.1), (6, 11, 2.0))):
            m.part(f"rub{i}", "foot", (x, 0, z), (.3 * i, r, .2))
            m.box(f"rub{i}", veined, -3, -4 - i, -2.5, 6, 5 + i, 5)
    else:  # fallen, broken in two, half sunk
        m.part("a", "foot", (0, -3, 6), (1.47, .15, 0))
        m.box("a", veined, -6.5, -24, -5, 13, 24, 10)
        m.part("b", "foot", (4, -2, -22), (1.52, -.3, .1))
        m.box("b", veined, -5, -18, -4, 10, 18, 8)
        m.box("b", veined, -2.5, -27, -2, 5, 9, 4)
        m.part("c", "foot", (-3, 1, 9), (.15, .4, -.1))
        m.box("c", veined, -7, -7, -5, 14, 7, 11)
    return m


def decal(n=352, half=11.0):
    """The ground under and round it, a 22 x 22 block picture: the burning soot under the flags, the ash apron fraying
    into the grass. Returns (rgba, glow) as float arrays."""
    tex, glow = np.zeros((n, n, 4)), np.zeros((n, n, 4))
    for j in range(n):
        for i in range(n):
            wx, wz = -half + (i + .5) / 16, -half + (j + .5) / 16
            r, th = math.hypot(wx, wz), math.atan2(wx, wz)
            edge = 99 if half < 9 else 9.9 + .55 * math.sin(3 * th + 1) + .3 * math.sin(7 * th) + .2 * math.sin(13 * th + 2)
            if r > edge:
                if hsh(i, j, 3) < .3 * max(0.0, 1 - (r - edge) / 1.3):
                    tex[j, i] = (*pick(ASH, .2 + .5 * hsh(i, j, 4)), 255)
                continue
            if r > edge - .7 and hsh(i // 2, j // 2, 5) > (edge - r) / .7 + .25:
                continue  # the ragged fringe
            heat = 0.0
            if r < 7.3:
                # a black crust, burning only in its cracks and a few embers (the game draws this at full light)
                crack = abs(smooth(wx * .9 + 40, wz * .9 + 40, 6) - .5) < .03
                heat = max(0.0, 1 - r * .09) * (.6 if crack else .75 if hsh(i // 2, j // 2, 6) > .96 else 0)
                c = pick(STONE, .06 + .22 * hsh(i // 2, j // 2, 7))
            else:
                ray = hsh(int(th * 46), 0, 8)  # soot blown out in rays
                c = pick(ASH, .34 + .3 * hsh(i // 2, j // 2, 9) + (.22 if ray > .7 else -.16 if ray < .22 else 0) - .25 * max(0.0, 8.4 - r))
                if T.touch and hsh(i // 3, j // 3, 10) < .1 and r > 8.2:
                    c = lerp(c, pick(T.touch, .5 * hsh(i, j, 11)), .5)
                kind, kh = carve(wx, wz)
                if kind == "core":
                    c, heat = STONE[0], kh
                elif kind == "wall":
                    c = shade(c, .55)
            heat = min(1.0, heat * T.heat)
            if heat > .05:
                glow[j, i] = (*ramp(heat), 255)
                c = lerp(c, shade(ramp(heat), .3), min(1.0, heat * 1.5))
            tex[j, i] = (*c, 255)
    return tex, glow


# ---------------------------------------------------------------- the scene

def build(look=0, heat=0.75):
    T.glow, T.heat, T.touch = GLOWS[look], heat, TOUCH[look]
    P = {m.name: m.finish() for m in (floor(), altar(), eye(), obelisk(), brazier(), *(stone(k) for k in ("fang", "twin", "stub", "fallen")))}
    P["decal"] = decal()
    return P


def act(p, **kw):
    return ms.actor(p.parts, p.uv, p.skin, glow=p.glow, **kw)


def circle(P, running=False):
    tex, glow = P["decal"]
    ground = [dict(o=np.array((-11.0 + i, .02, -11.0 + j)), du=np.array((1 / 16, 0, 0)), dv=np.array((0, 0, 1 / 16)), uv=(i * 16, j * 16),
                   wh=(16, 16), tex=tex, glow=glow, light=1.0, n=np.array((0, 1.0, 0))) for i in range(22) for j in range(22)]
    A = [dict(faces=ground, at=(0, 0), shadow=0.0), act(P["floor"]), act(P["altar"]), act(P["eye"], pose=OPEN if running else None)]
    for k in range(4):
        a = math.pi / 4 + k * math.pi / 2
        A.append(act(P["obelisk"], at=(math.sin(a) * OBELISK / 16, math.cos(a) * OBELISK / 16), yaw=a))
        A.append(act(P["brazier"], at=(math.sin(a - math.pi / 4) * BRAZIER / 16, math.cos(a - math.pi / 4) * BRAZIER / 16), yaw=a))
    rnd = random.Random(8)
    kinds = ["fang", "stub", "twin", "fang", "fallen", "twin", "fang", "fang", "twin", "stub", "fang", "fallen", "fang", "twin"]
    for i, kind in enumerate(kinds):  # the outer ring: teeth leaning in, a gate of the two tallest to the south
        a = (i + .5) / len(kinds) * 2 * math.pi + rnd.uniform(-.07, .07)
        gate = i in (6, 7)
        r = 9.5 + rnd.uniform(-.3, .3)
        A.append(act(P["stone_" + kind], at=(math.sin(a) * r, math.cos(a) * r), yaw=a + rnd.uniform(-.3, .3) * (not gate),
                     scale=1.45 if gate else rnd.uniform(.85, 1.25)))
    for i in range(18):  # rubble spikes in the ash
        a, r = rnd.uniform(0, 2 * math.pi), rnd.uniform(8.0, 10.2)
        A.append(act(P["stone_" + rnd.choice(("stub", "twin", "stub"))], at=(math.sin(a) * r, math.cos(a) * r), yaw=rnd.uniform(0, 6.3),
                     scale=rnd.uniform(.28, .5)))
    if running:
        A.append(wall())
    return A


def wall():
    """While a ritual runs: the barrier round the circle and the beam out of the Eye."""
    w, hgt = 28, 96
    texs = []
    for v in range(4):
        tex = np.zeros((hgt, w, 4))
        for j in range(hgt):
            for i in range(w):
                g, row = (i // 2) % 7, j % 24 - 8
                band = j >= 24 and (j % 24 in (0, 1) or (0 <= row < 7 and g < 5 and RUNES[(j // 24 * 3 + v * 2 + i // 14) % len(RUNES)][row][g] == "#"))
                tex[j, i] = (*ramp(.8 if band else .45), (110 if band else 30) * min(1.0, j / 40))
        texs.append(tex)
    faces, n, r = [], 34, 8.9
    for k in range(n):
        a0, a1 = k / n * 2 * math.pi, (k + 1) / n * 2 * math.pi
        p0, p1 = np.array((math.sin(a0) * r, 6.0, math.cos(a0) * r)), np.array((math.sin(a1) * r, 6.0, math.cos(a1) * r))
        faces.append(ms._quad(p0, p1 - p0, (0, -6.0, 0), texs[k % 4], 1.0))
    beam = np.zeros((64, 9, 4))
    for i in range(9):
        beam[:, i] = (*ramp(1.0 - abs(i - 4) * .12), 255 * (1 - abs(i - 4) / 5) ** 1.5)
    beam[:, :, 3] *= np.linspace(.15, 1, 64)[:, None]
    y = EYE / 16 + .6
    for du in ((1.0, 0, 0), (0, 0, 1.0)):
        faces.append(ms._quad((-du[0] / 2, y + 20, -du[2] / 2), du, (0, -20.0, 0), beam, 1.0))
    return dict(faces=faces, at=(0, 0), shadow=0.0, translucent=True, bright=True)


DUSK = dict(sky=((20, 22, 42), (112, 76, 70)), amb=(.52, .5, .6))
DARK = dict(sky=((6, 7, 16), (30, 20, 26)), amb=(.26, .27, .38))


def shots(out, quick=False):
    out.mkdir(parents=True, exist_ok=True)
    size, ss = ((640, 480), 1) if quick else ((960, 720), 2)
    P = build()
    print("boxes:", {k: v.boxes for k, v in P.items() if k != "decal"})
    P["altar"].skin.save(out / "skin_altar.png")
    man = ms.steve((2.4, -8.3), math.pi + .25)
    trees = ms.scenery(keep_clear=((0, 0, 11.8),))
    C = circle(P) + [man, trees]

    def take(name, eye_, look, A=C, **kw):
        im = ms.render(A, eye_, look, size=size, ss=ss, **{**DUSK, **kw})
        im.save(out / f"{name}.png")
        return name, im

    hero = ((-9.3, 9.5, -13.6), (0, 1.2, 0))
    views = [take("hero", *hero), take("at the gate", (-.6, 1.7, -14.6), (0, 3.2, 0), fov=75),
             take("from above", (.01, 25, -.8), (0, 0, 0), fov=50)]
    if not quick or "--run" in sys.argv:
        run = build(heat=1.5)
        views.append(take("ritual running", hero[0], (0, 2.6, 0), circle(run, True) + [man, trees], **DARK))
    ms.sheet(views, out / "sheet_views.png")
    detail = [take("altar and Eye", (.9, 3.1, -6.6), (0, 2.7, 0)), take("obelisk", (-1.2, 2.2, 1.5), (-4.6, 2.9, 4.6), fov=75),
              take("floor and brazier", (-3.4, 2.1, -8.6), (0, .8, -5.1)), take("outer stones", (-1.5, 2.0, -5.5), (-5.5, 1.6, -9.5), fov=75)]
    if not quick or "--run" in sys.argv:
        detail += [take("the Eye open", (.5, 3.6, -3.6), (0, EYE / 16, 0), circle(run, True) + [man, trees], **DARK),
                   take("running, at the gate", (-.6, 1.7, -14.6), (0, 3.6, 0), circle(run, True) + [man, trees], fov=75, **DARK)]
    ms.sheet(detail, out / "sheet_detail.png")
    if not quick:
        pl = build(6)
        ms.sheet([take("plains", *hero, circle(pl) + [man, trees]),
                  take("plains altar", (.9, 3.1, -6.6), (0, 2.7, 0), circle(pl) + [man, trees])], out / "sheet_plains.png")
    print("ritual model ok")


def save():
    (OUT / "entity/ritual").mkdir(parents=True, exist_ok=True)
    for look in range(7):
        P = build(look, 1.0)  # at full heat: the renderer dims the glow while the circle waits
        tex, glow = decal(240, 7.5)
        Image.fromarray(tex[..., :3].astype(np.uint8), "RGB").save(OUT / f"block/ritual/floor_{look}.png")
        Image.fromarray(glow.astype(np.uint8), "RGBA").save(OUT / f"block/ritual/floor_{look}_glow.png")
        for name, p in P.items():
            if name != "decal":
                p.skin.save(OUT / f"entity/ritual/{name}_{look}.png")
                p.glow.save(OUT / f"entity/ritual/{name}_{look}_glow.png")
        if look == 0:
            write_java(ms.ROOT / "src/main/java/com/mechanical/client/ritual/RitualGeometry.java", "com.mechanical.client.ritual", "RitualGeometry",
                       "scripts/gen_ritual_model.py", [java_method(n, p.parts, p.uv, p.size) for n, p in P.items() if n != "decal"])
    print("ritual model ok")


if __name__ == "__main__":
    if "--shots" in sys.argv:
        shots(Path(sys.argv[sys.argv.index("--shots") + 1]), "--quick" in sys.argv)
    else:
        save()
