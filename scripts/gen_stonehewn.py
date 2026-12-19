"""The Stonehewn (ritual/boss/Stonehewn, Mountain ritual boss, docs/ritual-circles-plan.md) and its brood: boxes
(client/ritual/boss/StonehewnGeometry.java), skins with their glow sheets, the spawn egg, lang.

A colossal living statue: dark basalt body split by molten-orange cracks, light grey granite plates on the shoulders,
head and fists, moss on the tops, carved runes glowing on the chest plate, a stern carved face with a V-brow, glowing
eyes and a cracked jaw. Parts the renderer shows per ritual level: rubble (I, buried to the waist), the armour (chest
plate, pauldrons: until phase 2), wings (IV-V); the core behind the chest plate shows once the plate is gone.
Also: the Stone Imp / Gargoyle (one model, wings for the gargoyle), the Heartstone Pillar and the boulder.

Run: python scripts/gen_stonehewn.py [--preview out.png]
"""
import glob
import io
import json
import math
import random
import sys
import zipfile
import zlib
from pathlib import Path

from PIL import Image

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
from box_paint import Model, h, java_method, lerp, pack, paint, shade, write_java  # noqa: E402

ROOT = HERE.parent
A = ROOT / "src/main/resources/assets/mechanical"
M = "mechanical:"

GLOW, HOT, CORE = (255, 122, 18), (255, 195, 90), (255, 240, 192)
BASALT, DARK = (78, 79, 86), (52, 51, 55)
GRANITE, RIM, GRANITE_DARK = (168, 162, 150), (222, 212, 196), (120, 114, 106)
MOSS, LICHEN = (78, 106, 42), (163, 173, 92)
SLATE, BONE = (88, 90, 97), (214, 206, 190)
RUBBLE = (84, 78, 72)

# ---------------------------------------------------------------- crack walks, cached per box face
_cracks = {}
BOSS_K = 2          # the boss is painted 2 texels a pixel: chisel bevels, chips and thin cracks need the finer grain


def crack_set(q, count, salt):
    """Texels on this face that a few wandering cracks pass through (2 = the hot core of a crack, 1 = its edge)."""
    key = (q.key, q.face, salt)
    if key in _cracks:
        return _cracks[key]
    r = random.Random(f"{q.key}{q.face}{salt}")
    out = {}
    n = round(count * q.fw * q.fh / (80 * q.k * q.k))
    for _ in range(n):
        i, j = r.randrange(q.fw), 0 if r.random() < 0.6 else r.randrange(q.fh)
        steps = r.randrange(q.fh // 2 + 2, q.fh + 5)
        for _ in range(steps):
            out[(i, j)] = 2
            if r.random() < 0.35:  # a scorched lip here and there, not a thick band
                out.setdefault((i + r.choice((-1, 1)), j), 1)
            j += 1
            i += r.choice((-1, 0, 0, 1))
            if r.random() < 0.08:  # a branch kicks off sideways for a few texels
                bi, bj = i, j
                d = r.choice((-1, 1))
                for _ in range(r.randrange(2, 5) * q.k):
                    bi += d
                    bj += r.choice((0, 1))
                    out[(bi, bj)] = 2
            if not (0 <= i < q.fw and 0 <= j < q.fh):
                break
    _cracks[key] = out
    return out


def vnoise(x, y, z, s, salt=0):
    """Smooth value noise over s pixels (model space): broad weathering, not texel speckle."""
    x, y, z = x / s, y / s, z / s
    ix, iy, iz = math.floor(x), math.floor(y), math.floor(z)
    fx, fy, fz = (f * f * (3 - 2 * f) for f in (x - ix, y - iy, z - iz))
    out = 0.0
    for dx in (0, 1):
        for dy in (0, 1):
            for dz in (0, 1):
                w = (fx if dx else 1 - fx) * (fy if dy else 1 - fy) * (fz if dz else 1 - fz)
                out += w * h(ix + dx + 31 * (iz + dz), iy + dy, salt + 101)
    return out


def grain(q, base, spread=0.12, salt=7):
    return shade(base, 1 - spread / 2 + spread * h(q.tx, q.ty, salt))


def chisel(q, col, rim=RIM, bevel=1.0):
    """A carved block's edges: a pale chamfer along the top edge, a dark seam at the foot, shaded sides, and chipped corners."""
    k = q.k
    top_rows, foot = q.j < k, q.j >= q.fh - k
    side = q.i < k or q.i >= q.fw - k
    if q.face == "top":
        if q.i < k or q.j < k or q.i >= q.fw - k or q.j >= q.fh - k:
            return lerp(col, rim, 0.45 * bevel)
        return shade(col, 1.06)
    if q.face == "bottom":
        return shade(col, 0.7)
    # a chip knocked out of a corner: a dark scar with a pale broken lip
    for ci, cj, c in ((0, 0, 0), (q.fw - 1, 0, 1), (0, q.fh - 1, 2), (q.fw - 1, q.fh - 1, 3)):
        if h(zlib.crc32(q.key.encode()) & 0xffff, zlib.crc32(q.face.encode()) & 0xff, 300 + c) > 0.55:
            rr = (1.2 + 1.6 * h(zlib.crc32(q.key.encode()) & 0xffff, c, 301)) * k
            d = math.hypot(q.i - ci, q.j - cj)
            if d < rr - 0.8:
                return shade(col, 0.58)
            if d < rr:
                return lerp(col, rim, 0.5)
    if top_rows:
        return lerp(col, rim, 0.38 * bevel)
    if foot:
        return shade(col, 0.72)
    f = 1.04 - 0.12 * q.j / max(1, q.fh - 1)   # light from above: each face darker towards its foot
    if side:
        f *= 0.9
    return shade(col, f)


def basalt(q, density=1.0, base=BASALT):
    """Dark basalt in big chiselled courses, split by molten cracks: (rgb, shines)."""
    c = crack_set(q, density, 1).get((q.i, q.j))
    if c == 2:
        return (HOT if h(q.tx, q.ty, 5) > 0.7 else GLOW), True
    if c == 1:
        return (92, 44, 28), False  # the scorched lip of the crack
    col = shade(base, 0.86 + 0.24 * vnoise(q.X, q.Y, q.Z, 3.5) + 0.04 * h(q.tx, q.ty, 3))
    k = q.k
    if q.face not in ("top", "bottom"):
        row = (q.j // k) % 6
        if row == 5 and (q.j % k == k - 1):
            col = shade(col, 0.55)              # the seam between two courses
        elif row == 0 and q.j % k == 0 and q.j > 0:
            col = shade(col, 1.18)              # the chisel bevel under it
        if (q.i // k + 3 * ((q.j // k) // 6)) % 7 == 6 and q.i % k == k - 1:
            col = shade(col, 0.62)              # upright joints, staggered course to course
    return chisel(q, col, (126, 126, 134), 0.7), False


def granite(q, moss=0.0, base=GRANITE):
    """Light granite: broad weathering, a pale chamfered rim, chipped corners, dark hairline cracks, moss on the tops."""
    w = vnoise(q.X, q.Y, q.Z, 4)
    col = shade(base, 0.88 + 0.2 * w + 0.03 * h(q.tx, q.ty, 11))
    if q.face not in ("top", "bottom") and h(math.floor(q.x * 2 + q.z * 2), 17, 13) > 0.8:
        col = shade(col, 0.93 - 0.06 * q.j / max(1, q.fh))   # rain streaks down from the top
    if h(q.tx, q.ty, 12) > 0.985:
        col = shade(col, 0.75)                               # a pit in the stone
    col = chisel(q, col)
    if crack_set(q, 0.3, 9).get((q.i, q.j)) == 2 and q.j >= q.k:
        col = shade(col, 0.5)
    if moss:
        m = vnoise(q.X, q.Y * 0.5, q.Z, 2.2, 17)
        if q.face == "top" and m < moss:
            t = (moss - m) / moss
            return lerp(MOSS, LICHEN, 0.6 * h(q.tx // 2, q.ty // 2, 19) * (1 - t)) if t > 0.15 else shade(MOSS, 0.8), False
        if q.face not in ("top", "bottom") and q.j < q.k * (1 + 3 * h(q.i // q.k, 3, 18)) and m < moss * 0.9:
            return shade(MOSS, 0.85 - 0.1 * q.j / q.k), False  # moss hanging over the edge
    return col, False


GLYPHS = {"M": ["X.X", "XXX", "XXX", "X.X", "X.X"], "A": ["XX.", "X.X", "XX.", "X.X", "X.."],
          "R": ["XX.", "X.X", "XX.", "X.X", "X.X"], "V": ["X.X", "X.X", "X.X", ".X.", ".X."],
          "T": ["XXX", ".X.", ".X.", ".X.", ".X."]}

# runes as strokes in a 3 x 6 cell (pixels): Mannaz, Fehu, Raido, as on the mockup's chest plate
RUNES = [[(0, 0, 0, 6), (3, 0, 3, 6), (0, 0, 3, 2.4), (3, 0, 0, 2.4)],
         [(.6, 0, .6, 6), (.6, 2, 3, .4), (.6, 3.8, 3, 2.2)],
         [(.6, 0, .6, 6), (.6, 0, 2.7, 1.4), (2.7, 1.4, .6, 2.9), (.6, 2.9, 2.9, 6)]]


def seg_dist(px, py, x0, y0, x1, y1):
    dx, dy = x1 - x0, y1 - y0
    t = max(0.0, min(1.0, ((px - x0) * dx + (py - y0) * dy) / (dx * dx + dy * dy)))
    return math.hypot(px - x0 - t * dx, py - y0 - t * dy)


def rune_at(u, v, fw_px, fh_px):
    """Distance (pixels) from (u, v) on a face to the nearest rune stroke, the three runes centred."""
    cell, gap = 3.0, 1.8
    x0 = (fw_px - (3 * cell + 2 * gap)) / 2
    y0 = (fh_px - 6) / 2
    best = 99.0
    for n, strokes in enumerate(RUNES):
        ox = x0 + n * (cell + gap)
        for a, b, c, d in strokes:
            best = min(best, seg_dist(u, v, ox + a, y0 + b, ox + c, y0 + d))
    return best


def crack_web(q):
    """A molten crack web burst out from a point off the plate's middle: branching, mostly slanting and sideways,
    never a straight upright stroke (no letter shapes). 3 = white-hot trunk, 2 = glowing, 1 = scorched lip."""
    key = (q.key, q.face, "web")
    if key in _cracks:
        return _cracks[key]
    r = random.Random(f"{q.key}web")
    out = {}
    cx, cy = q.fw * 0.46, q.fh * 0.52
    live = [(cx, cy, r.uniform(0, math.tau), 3, q.fw * 0.55) for _ in range(6)]
    while live:
        x, y, a, w, ln = live.pop()
        steps = int(ln)
        for _ in range(steps):
            a += r.uniform(-0.45, 0.45)
            if abs(math.cos(a)) < 0.35:                       # steer away from upright strokes
                a += 0.5 if math.cos(a) >= 0 else -0.5
            x, y = x + math.cos(a), y + math.sin(a)
            i, j = int(x), int(y)
            if not (0 <= i < q.fw and 0 <= j < q.fh):
                break
            out[(i, j)] = max(out.get((i, j), 0), w)
            for di, dj in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                out.setdefault((i + di, j + dj), 1)
            if w > 2 and r.random() < 0.12:
                live.append((x, y, a + r.choice((-1, 1)) * r.uniform(0.6, 1.2), w - 1, ln * 0.5))
        w = max(2, w - 1)
    _cracks[key] = out
    return out


def glyph_at(word, i, j, fw, top):
    """True where the carved word lies on a face fw wide, rows top..top+4."""
    width = len(word) * 4 - 1
    x0 = (fw - width) // 2
    if not (top <= j < top + 5) or not (x0 <= i < x0 + width):
        return False
    k, col = divmod(i - x0, 4)
    return col < 3 and GLYPHS[word[k]][j - top][col] == "X"


def own(m, q):
    """(rgb or None, shines) for every material."""
    g = h(q.tx, q.ty, 23)
    k = q.k
    u, v = (q.i + .5) / k, (q.j + .5) / k          # pixels across / down the face
    if m == "basalt":
        return basalt(q)
    if m == "basalt_dim":
        return basalt(q, 0.45, DARK)
    if m == "granite":
        return granite(q)
    if m == "granite_moss":
        return granite(q, 0.42)
    if m == "granite_dark":
        return granite(q, 0.25, (132, 126, 116))
    if m == "spike":
        return granite(q, 0.15, (150, 145, 135))
    if m == "plate":  # the chest plate: three runes carved deep in its face, molten light inside
        if q.face == "front":
            fwp, fhp = q.fw / k, q.fh / k
            if (0.7 <= u < 1.2 or fwp - 1.2 <= u < fwp - 0.7) and 0.7 <= v < fhp - 0.7 or \
                    (0.7 <= v < 1.2 or fhp - 1.2 <= v < fhp - 0.7) and 0.7 <= u < fwp - 0.7:
                return shade(GRANITE, 0.55), False  # a carved frame
            c = crack_web(q).get((q.i, q.j))
            if c == 3:
                return HOT, True
            if c == 2:
                return GLOW, True
            if c == 1:
                return (70, 40, 30), False     # the crack's scorched lip
        return granite(q, 0.3, (164, 158, 146))
    if m == "face":  # the head: a stern carved face, deep sockets under the brow slab with molten slits, moss on the crown
        if q.face == "front":
            fwp = q.fw / k
            x = abs(u - fwp / 2)                      # from the middle of the face
            slit = 3.2 + (4.0 - x) * 0.3             # the slit's centre line: lower towards the nose, a glare
            if 0.9 <= x < 4.2 and 2.2 <= v < 5.2:
                if abs(v - slit) < 0.5:
                    return (CORE if abs(v - slit) < .2 and 1.6 < x < 3.4 else HOT if x < 3 else GLOW), True
                return ((14, 10, 10) if v < slit else (34, 28, 28)), False   # deep sockets
            if u < fwp / 2 and 3.2 < x < 3.7 and v >= 5.2 and h(q.i, q.j // 3, 7) > .25:
                return GLOW, True                     # a burning crack runs down from its right eye
            if 5 <= v and 3.0 < x < 4.4:
                return shade(granite(q, 0.0, (150, 144, 134))[0], 0.72), False   # hollow cheeks
            if v < 1.0:
                return shade(granite(q, 0.0, (150, 144, 134))[0], 1.12), False
            return granite(q, 0.0, (152, 146, 136))
        return granite(q, 0.6 if q.face == "top" else 0.2)
    if m == "band":  # the chest plate's heavy lip: plain dark stone
        return chisel(q, grain(q, GRANITE_DARK, 0.06)), False
    if m == "brow":
        return granite(q, 0.35, (142, 136, 126))
    if m == "nose":
        return granite(q, 0.0, (146, 140, 130))
    if m == "jaw":  # cracked jaw: a grim straight seam of a mouth with heat behind it, a split down the chin
        if q.face == "top":  # in the shadow of the head
            return grain(q, (40, 36, 34), 0.2), False
        if q.face == "front":
            if q.j < k:
                return (24, 18, 18), False  # a grim straight seam
            if abs(u - q.fw / k / 2 + 0.6 - 0.4 * (q.j // k % 2)) < 0.3:
                return GLOW, True
        return granite(q, 0.0, (134, 128, 119))
    if m == "core":  # the Heartstone: white-hot in the middle
        dx, dy = (q.i - (q.fw - 1) / 2) / max(1, q.fw / 2), (q.j - (q.fh - 1) / 2) / max(1, q.fh / 2)
        r = math.hypot(dx, dy)
        return (CORE if r < 0.45 else HOT if r < 0.85 else GLOW), True
    if m == "core_rim":  # the jagged black lip round the core
        return grain(q, (34, 30, 30), 0.2), q.face == "front" and g > 0.8
    if m == "bone":  # the wings' spars: pale weathered stone bone, darker joints
        col = shade(BONE, 0.9 + 0.12 * vnoise(q.X, q.Y, q.Z, 2))
        if q.face == "bottom":
            col = shade(col, 0.7)
        elif q.j < k and q.face != "top":
            col = lerp(col, (245, 240, 228), .4)
        return col, False
    if m == "knuckle":
        return chisel(q, shade(BONE, 0.85 + 0.1 * vnoise(q.X, q.Y, q.Z, 1.5))), False
    if m == "membrane":  # stone bat-wing: a triangle of slate under its spar, ragged scallops, veins, holes
        if q.face in ("front", "back"):
            L = q.box[3]
            frac = max(0.0, min(1.0, (q.box[0] + L - q.x) / L))   # 0 at the knuckle .. 1 at the spar's end
            depth = q.box[4] * (0.25 + 0.75 * math.sqrt(frac))
            scallop = 1.6 * abs(math.sin(frac * math.pi * 2.5)) + 0.6 * h(q.i // k, 5, 33)
            dv = q.y - q.box[1]
            if dv > depth - scallop:
                return None, False
            if h(q.i // (2 * k), q.j // (2 * k), 34) > 0.97:
                return None, False                          # a torn hole
            col = shade(SLATE, 0.8 + 0.3 * vnoise(q.X, q.Y, q.Z, 2.5))
            if abs(((frac * 4.0 + dv * 0.12) % 1.0) - 0.5) < 0.05:
                col = shade(col, 0.62)                      # veins fanning from the spar
            if dv < 0.6:
                col = shade(col, 0.7)                       # tucked under the spar
            if crack_set(q, 0.2, 31).get((q.i, q.j)) == 2:
                return GLOW, True
            return col, False
        return grain(q, SLATE, 0.1), False
    if m == "rubble":  # the mound it is buried in: broken stone, gravel, moss, the ground cracked and glowing
        col = shade(RUBBLE, 0.85 + 0.25 * vnoise(q.X, q.Y, q.Z, 2.5))
        if vnoise(q.X, q.Y, q.Z, 1.5, 41) > 0.78:
            col = shade((128, 122, 113), 0.85 + 0.2 * h(q.tx, q.ty, 42))
        if q.face == "top" and vnoise(q.X, q.Y, q.Z, 2, 43) < 0.28:
            col = shade(MOSS, 0.8 + 0.3 * h(q.tx, q.ty, 44))
        if crack_set(q, 0.5, 45).get((q.i, q.j)) == 2:
            return GLOW, True
        return chisel(q, col, (150, 144, 134), 0.5), False
    if m == "pillar":  # Heartstone pillar block: granite, a glowing rune in each face, a crack
        if q.face not in ("top", "bottom") and glyph_at("V", q.i, q.j, q.fw, q.fh // 2 - 2):
            return (HOT if q.j == q.fh // 2 - 2 else GLOW), True
        if q.face not in ("top", "bottom") and crack_set(q, 0.25, 51).get((q.i, q.j)) == 2:
            return GLOW, True
        return granite(q, 0.1)
    if m == "pillar_cap":
        return granite(q, 0.6)
    if m == "imp":  # Stone Imp: weathered grey, darker below
        col = grain(q, (122, 119, 115), 0.18)
        if q.face == "bottom" or q.j == q.fh - 1:
            col = shade(col, 0.7)
        if crack_set(q, 0.9, 61).get((q.i, q.j)) == 2:
            return GLOW, True
        return col, False
    if m == "imp_face":
        if q.face == "front":
            if q.j == 2 and q.i in (1, q.fw - 2):
                return HOT, True
            if q.j == 3 and 1 < q.i < q.fw - 2:
                return (36, 30, 30), False
        return own("imp", q)
    if m == "imp_wing":
        if q.face in ("front", "back"):
            t = (q.i + 0.5) / q.fw * 2
            if q.j >= q.fh - round(q.fh * 0.35 * abs(math.sin(math.pi * t))):
                return None, False
        return grain(q, (96, 96, 102), 0.15), False
    if m == "rock":
        return granite(q, 0.3, (140, 134, 124)) if h(q.tx // 3, q.ty // 3, 71) > 0.25 else basalt(q, 0.8)
    raise ValueError(m)


def mirrored(sx, x, w):
    return x if sx > 0 else -x - w


# ---------------------------------------------------------------- the boxes (pixels, y down, ground at y = 24, -z front)

def stonehewn(m):
    """About 2.3 blocks at scale 1 (the ritual level sets its scale): a hunched carved colossus. The head sits low and
    forward between two uneven, spiked pauldrons; a broad stepped chest over a narrower waist; short thick legs;
    stepped granite fists hanging to the knees."""
    m.part("body", None, (0, 13, 0))
    m.box("body", "basalt_dim", -7, -3, -4.5, 14, 5, 9)
    m.box("body", "basalt", -8.5, -11, -5, 17, 8.5, 10)
    m.box("body", "basalt", -10.5, -18, -6, 21, 7.5, 12)
    m.box("body", "basalt", -9.5, -19.5, -5, 19, 1.5, 10.5)        # stepped back at the top: a chamfer, not a box edge
    m.box("body", "basalt", -11, -16.5, -4.5, .5, 5, 8)           # the chest's flanks stepped out unevenly
    m.box("body", "basalt", 10.5, -17, -5, 1, 6, 9)
    m.box("body", "basalt", -8, -22, -1.5, 16, 3, 7.5)            # the hunch behind the head
    m.box("body", "basalt", -6, -23.5, -.5, 11, 1.5, 5.5)
    m.box("body", "basalt_dim", -9, -4.5, -4.5, 1, 3, 8)          # chipped waist steps
    m.box("body", "basalt_dim", 8, -5, -4, 1, 4, 7.5)
    m.box("body", "granite_dark", -9.5, -11.5, -5.5, 4, 2, 3.5)   # broken ledges where the chest steps in
    m.box("body", "granite_dark", 6, -11.5, -5.5, 3.5, 2, 3)
    m.part("core", "body", (0, -12.5, -5.5))
    m.box("core", "core", -3, -3, -1, 6, 6, 1.5)
    # a jagged black lip round it: uneven shards, not a frame
    for x, y, w, hh in ((-3.5, -4, 4, 1.5), (.5, -3.5, 3.5, 1), (-4, -2.5, 1, 4), (3, -3, 1.5, 3.5), (-3, 3, 3.5, 1), (0, 2.5, 4, 1.5),
                        (-4.5, 1, 1.5, 2.5), (3.5, .5, 1, 2.5)):
        m.box("core", "core_rim", x, y, -1.5, w, hh, 1.5)
    m.part("chest_plate", "body", (0, -10, -6))
    m.box("chest_plate", "plate", -7.5, -6, -1, 15, 10, 1.5)
    m.box("chest_plate", "band", -8.5, -7.5, -1.5, 17, 1.5, 2.5)
    # head: smaller than the shoulders, sunk low and forward; a heavy brow slab, a nose ridge, a mossy crown
    m.part("head", "body", (0, -16.5, -4))
    m.box("head", "face", -5, -8, -5, 10, 8, 9)
    m.box("head", "brow", -5.5, -6.5, -6.5, 11, 1.5, 2.5)
    m.box("head", "nose", -1, -5, -5.75, 2, 3.5, 1)
    m.box("head", "granite_dark", -2.5, -8.5, -2, 5, .5, 4)
    for side, sx in (("left", 1), ("right", -1)):
        m.part(f"{side}_brow", "head", (3.0 * sx, -6.2, -6.2), (0, 0, -0.28 * sx))
        m.limb(f"{side}_brow", sx, (-3, -1, -.5, 6, 1.5, 1.5), mat="brow")
    m.part("jaw", "head", (0, 0, -0.5))
    m.box("jaw", "jaw", -4.5, 0, -4.5, 9, 2.5, 8)
    # arms: pauldron (armour, moss and spikes; the left one bigger), a tapering basalt arm, a stepped granite fist
    for side, sx in (("left", 1), ("right", -1)):
        arm = f"{side}_arm"
        m.part(arm, "body", (12.5 * sx if sx > 0 else -12, -17.5 if sx > 0 else -15.5, 0 if sx > 0 else -.5),
               (0.05 if sx > 0 else -0.06, 0, -0.14 if sx > 0 else 0.05))
        m.limb(arm, sx, (-3.5, 0, -3.5, 7, 5, 7), (-3, 5, -3, 6, 4.5, 6), mat=["basalt", "basalt"])
        m.part(f"{side}_pauldron", arm, (0, 0, 0))
        m.limb(f"{side}_pauldron", sx, (-6, -5, -6.5, 12, 8, 13), (-5, -6.5, -5, 9, 1.5, 9), (-3.5, -9.5, -2.5, 3, 3, 3),
               (-2.5, -11.5, -1.5, 1, 2, 1), (0.5, -8.5, -0.5, 3, 2, 3), (1.5, -10.5, 0.5, 1, 2, 1),
               mat=["granite_moss", "granite", "spike", "spike", "spike", "spike"])
        m.part(f"{side}_fore", arm, (0, 9, 0))
        m.limb(f"{side}_fore", sx, (-2.5, 0, -2.5, 5, 3, 5), (-3.5, 2.5, -3.5, 7, 1.5, 7), (-5.5, 4, -5.5, 11, 6.5, 11),
               (-5, 10.5, -6, 10, 2, 9.5), (-4.5, 5, -6, 9, 2, .5), (-6, 5.5, -4.5, .5, 4.5, 8),
               mat=["basalt", "granite_dark", "granite_moss", "granite", "band", "granite_dark"])
    # uneven shoulders: a third tall spike and a slab of fallen stone on the left, a broken stub on the right
    m.box("left_pauldron", "spike", 1, -12.5, -3, 3, 4, 3)
    m.box("left_pauldron", "spike", 1.5, -14.5, -2.5, 2, 2, 2)
    m.box("left_pauldron", "granite_moss", -1, -7.5, 2, 6, 2.5, 4)
    m.box("right_pauldron", "granite_dark", -5, -2, -7, 4, 3, 1)
    # legs: thick basalt, a granite knee plate, a heavy stepped boot
    for side, sx in (("left", 1), ("right", -1)):
        m.part(f"{side}_leg", None, (5 * sx, 15, 0))
        m.limb(f"{side}_leg", sx, (-4, 0, -4, 8, 7, 8), (-4.5, 1, -4.5, 9, 3, 1), (-4.5, 6, -5, 9, 3, 10), (-4, 5, -4.5, 8, 1, 9),
               mat=["basalt", "granite", "granite", "granite_dark"])
    # gargoyle wings (IV-V): a stone-bone arm spar, a knuckle, three finger spars fanned out, ragged membranes between
    for side, sx in (("left", 1), ("right", -1)):
        w = f"{side}_wing"
        m.part(w, "body", (5 * sx, -18, 5.5), (0, -0.35 * sx, -0.75 * sx))
        m.limb(w, sx, (-15, -1, -1, 15, 2, 2), (-15, 1, 0, 15, 11, 0), mat=["bone", "membrane"])
        m.part(f"{side}_wing_tip", w, (15 * sx, 0, 0), (0, 0, -0.45 * sx))
        m.limb(f"{side}_wing_tip", sx, (-1.5, -1.5, -1.5, 3, 3, 3), (-2.5, -4, -.75, 1.5, 3, 1.5), mat=["knuckle", "bone"])
        for f, (ln, a) in enumerate(((15, 0.0), (13, 0.5), (10, 1.0))):
            fn = f"{side}_finger_{f}"
            m.part(fn, f"{side}_wing_tip", (0, 0, 0), (0, 0, a * sx))
            m.limb(fn, sx, (-ln, -.5, -.5, ln, 1, 1), (-ln, .5, 0, ln, 7 if f < 2 else 9, 0), mat=["bone", "membrane"])
    # the rubble it is buried in at Level I (shown by the renderer only then): a stepped mound, carved blocks tumbled round
    m.part("rubble", None, (0, 24, 0))
    m.box("rubble", "rubble", -16, -5, -13, 32, 5, 26)
    m.box("rubble", "rubble", -13, -9, -10.5, 26, 4, 21)
    m.box("rubble", "rubble", -10, -11, -8, 20, 2, 16)
    chunks = [(-15, -14, .2, .4, "granite_moss", 6, 5, 6), (13, -12, -.3, -.2, "granite", 7, 4, 5), (-17, 4, .5, .1, "granite", 5, 7, 5),
              (16, 6, -.4, .3, "granite_moss", 6, 6, 6), (-8, 15, .15, .6, "rubble", 8, 3, 5), (7, 15, -.2, -.5, "granite_dark", 5, 5, 5),
              (0, -16, .3, 0, "granite", 4, 3, 4), (-19, -4, -.25, .7, "granite_dark", 4, 9, 4)]
    for n, (x, z, rx, rz, mat, w, hh, d) in enumerate(chunks):
        m.part(f"rubble_{n}", "rubble", (x, -4, z), (rx, rz * 2, rz))
        m.box(f"rubble_{n}", mat, -w / 2, -hh / 2, -d / 2, w, hh, d)


def pillar(m):
    """A Heartstone pillar: five rough granite drums with runes, a mossy cap; about 5.4 blocks."""
    m.part("pillar", None, (0, 24, 0))
    r = random.Random(7)
    for k in range(5):
        dx, dz = r.choice((-0.5, 0, 0.5)), r.choice((-0.5, 0, 0.5))
        m.box("pillar", "pillar", -7 + dx, -16 * (k + 1), -7 + dz, 14, 16, 14, key="pillar.drum")
    m.box("pillar", "pillar_cap", -8, -86, -8, 16, 6, 16)
    m.box("pillar", "granite_moss", -9, -4, -9, 18, 4, 18)


def imp(m):
    """The Stone Imp (0.6 blocks): a squat stone thing with horns and glowing eyes; the Gargoyle is one with wings."""
    m.part("body", None, (0, 19, 0), (0.2, 0, 0))
    m.box("body", "imp", -3.5, -3, -3.5, 7, 6, 7)
    m.part("head", "body", (0, -2, -3))
    m.box("head", "imp_face", -3, -4, -4, 6, 5, 5)
    for sx in (1, -1):
        m.box("head", "imp", mirrored(sx, 2, 1), -6, -2, 1, 2, 1)
    for side, sx in (("left", 1), ("right", -1)):
        m.part(f"{side}_wing", "body", (2.5 * sx, -2.5, 2.5), (0, -0.5 * sx, -0.5 * sx))
        m.limb(f"{side}_wing", sx, (0, 0, 0, 9, 7, 0), mat="imp_wing")
    for name, x, z in (("left_front", 2, -2), ("right_front", -2, -2), ("left_hind", 2, 2), ("right_hind", -2, 2)):
        m.part(f"{name}_leg", None, (x, 21, z))
        m.box(f"{name}_leg", "imp", -1.5, 0, -1.5, 3, 3, 3, key="imp.leg")


def boulder(m):
    m.part("rock", None, (0, 0, 0))
    m.box("rock", "rock", -6, -6, -6, 12, 12, 12)
    m.box("rock", "rock", -4, -8, -3, 8, 2, 7)
    m.box("rock", "rock", -8, -3, -4, 2, 7, 8)
    m.box("rock", "rock", 2, 6, -3, 3, 2, 5)


MODELS = [("stonehewn", stonehewn, (256, 256)), ("stonehewn_pillar", pillar, (128, 64)),
          ("stonehewn_imp", imp, (64, 32)), ("stonehewn_boulder", boulder, (64, 64))]


def egg():
    jar = zipfile.ZipFile(sorted(glob.glob(str(ROOT / "build/moddev/artifacts/minecraft-patched-*-merged.jar")))[-1])
    van = Image.open(io.BytesIO(jar.read("assets/minecraft/textures/item/silverfish_spawn_egg.png"))).convert("RGBA")
    out = van.copy()
    for y in range(van.height):
        for x in range(van.width):
            r, g, b, a = van.getpixel((x, y))
            if a:
                t = (r + g + b) / 765
                spot = (x * 7 + y * 5) % 11 == 0 and 0.3 < t < 0.85
                out.putpixel((x, y), (*(GLOW if spot else shade(GRANITE if t > 0.55 else BASALT, 0.6 + t * 0.7)), a))
    return out


LANG = {
    "entity.mechanical.stonehewn": "The Stonehewn",
    "entity.mechanical.stonehewn_imp": "Stone Imp",
    "entity.mechanical.stonehewn_pillar": "Heartstone Pillar",
    "entity.mechanical.stonehewn_boulder": "Boulder",
    "item.mechanical.stonehewn_spawn_egg": "The Stonehewn Spawn Egg",
    "item.mechanical.stonehewn_imp_spawn_egg": "Stone Imp Spawn Egg",
    "entity.mechanical.stonehewn_gargoyle": "Gargoyle",
    "message.mechanical.stonehewn.shed": "The Stonehewn sheds its stone armour",
    "message.mechanical.stonehewn.heartstone": "Its Heartstone hardens. Topple the pillars onto it",
    "message.mechanical.stonehewn.heartstone_solo": "Its Heartstone hardens. Topple the pillar onto it",
    "message.mechanical.stonehewn.exposed": "The Heartstone cracks open: strike it now",
    "message.mechanical.stonehewn.one_pillar": "One pillar is not enough: bring down the other, quickly",
}


def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def data():
    for n in ("stonehewn_spawn_egg", "stonehewn_imp_spawn_egg"):
        write(A / f"models/item/{n}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"mechanical:item/{n}"}})
        write(A / f"items/{n}.json", {"model": {"type": "minecraft:model", "model": f"mechanical:item/{n}"}})
    egg().save(A / "textures/item/stonehewn_spawn_egg.png")
    small = egg()
    small = small.point(lambda v: v)  # the imp's egg: the same stone, a little lighter
    small = Image.blend(small, Image.new("RGBA", small.size, (200, 196, 188, 0)), 0.2)
    small.putalpha(egg().getchannel("A"))
    small.save(A / "textures/item/stonehewn_imp_spawn_egg.png")
    path = A / "lang/en_us.json"
    text = path.read_text(encoding="utf-8")
    lang = json.loads(text)
    add = {k: v for k, v in LANG.items() if lang.get(k) != v}
    if add:  # appended as text: the file's own escapes stay as they are
        body = text.rstrip().removesuffix("}").rstrip()
        path.write_text(body + "".join(f",\n  {json.dumps(k)}: {json.dumps(v)}" for k, v in add.items()) + "\n}\n", encoding="utf-8")


def build(preview=None):
    tex = A / "textures/entity/ritual"
    tex.mkdir(parents=True, exist_ok=True)
    methods, shown = [], []
    for name, shape, size in MODELS:
        uv, imgs = None, {}
        for suffix in ("", "_glow"):
            def colour(mat, q, glow=suffix):
                c, shines = own(mat, q)
                if c is None:
                    return None
                if glow:
                    return tuple(c) if shines else None
                return tuple(c)
            k = BOSS_K if name == "stonehewn" else 1
            model = Model(name, size, k, colour)
            shape(model)
            if uv is None:
                uv = pack(model.parts, *size)
                methods.append(java_method(name.replace("stonehewn_", "") if name != "stonehewn" else "stonehewn", model.parts, uv, size))
            imgs[suffix] = paint(model.parts, uv, size, k)
            imgs[suffix].save(tex / f"{name}{suffix}.png")
        shown.append((name, model.parts, uv, size, imgs, k))
    write_java(ROOT / "src/main/java/com/mechanical/client/ritual/boss/StonehewnGeometry.java", "com.mechanical.client.ritual.boss",
               "StonehewnGeometry", "scripts/gen_stonehewn.py", methods)
    data()
    if preview:
        from model_preview import preview as pv
        for name, parts, uv, size, imgs, k in shown:
            skin = imgs[""].copy()
            skin.alpha_composite(imgs["_glow"])
            if name == "stonehewn":
                hide = {"rubble"}
                for lvl, drop in ((1, {"left_wing", "right_wing", "left_wing_tip", "right_wing_tip", "left_leg", "right_leg"}),
                                  (3, {"rubble", "chest_plate", "left_pauldron", "right_pauldron", "left_wing", "right_wing", "left_wing_tip", "right_wing_tip"}),
                                  (5, hide)):
                    for p in parts:  # a dropped part takes its children with it
                        if p["parent"] in drop:
                            drop = drop | {p["name"]}
                    keep = [p for p in parts if p["name"] not in drop]
                    pose = {"body": ((0, 11, 0), (0, 0, 0))} if lvl == 1 else None
                    pv(keep, uv, size, skin, imgs["_glow"], preview.replace(".png", f"_{name}_{lvl}.png"), pose=pose, k=k, cell=(420, 460), title=f"Stonehewn {lvl}")
            else:
                pv(parts, uv, size, skin, imgs["_glow"], preview.replace(".png", f"_{name}.png"), cell=(300, 360), title=name)


if __name__ == "__main__":
    build(sys.argv[sys.argv.index("--preview") + 1] if "--preview" in sys.argv else None)
    print("stonehewn ok")
