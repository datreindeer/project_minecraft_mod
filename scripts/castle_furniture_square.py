"""The Great Square's own pieces (docs/capital-plan.md, "Great Square: bygget"): the fountain, market booths under cloth
awnings in warm colours, banner poles, the pillory, the proclamation stone, the herald's stand, the public scales and a
water carrier's yoke. Warm limestone, weathered oak, bronze; madder, ochre and moss-green cloth. No city blue.

The fountain is a solid of revolution (stepped round basin, a drum with lion masks, two bowls on baluster stems, a bronze
pine cone) cut into cells: each cell's model is the part of every ring inside it, in slices a sixteenth wide, so its
rounds are true curves. Only a quarter of it is made (cells east and south of the axis); the rest is the same pieces
turned. Which piece stands in which cell goes to CapitalSquareFountain.java, written here.

Everything faces north (front to z = 0); a run east-west has part 0 single, 1 west end, 2 middle, 3 east end."""
import json
import math
from pathlib import Path

from castle_furniture_arcane import _tex
from castle_furniture_hall import flat
from castle_furniture_keep import split

NS, WE = ("north", "south"), ("west", "east")
CREAM = (232, 220, 190)
CLOTHS = {"madder": (168, 62, 46), "ochre": (206, 158, 66), "moss": (96, 122, 72)}
JAVA = Path(__file__).resolve().parent.parent / "src/main/java/com/mechanical/capital/CapitalSquareFountain.java"
WATER_FRAMES = 8


# ---------------------------------------------------------------- textures

def _limestone(light):
    def fn(x, y, r):
        g = math.sin(x * 0.7 + y * 0.35) + math.sin(y * 0.9 - x * 0.3)
        c = (222, 206, 168) if g > 1.2 else (196, 180, 144) if g < -1.3 else (210, 194, 156)
        return tuple(v + light for v in c)
    return fn


def _bronze(x, y, r):
    g = math.sin(x * 0.8 + y * 0.6) + math.sin(y * 1.3 - x * 0.5)   # old verdigris: calm green-grey, so it reads as a statue, not wood
    return (70, 96, 88) if g < -1.2 else (124, 156, 138) if g > 1.3 else (94, 126, 112)


def _water(x, y, r):
    """Still water with slow ripples, eight frames one under the other."""
    t, v = y // 16 * math.tau / WATER_FRAMES, y % 16
    w = math.sin(x * math.tau / 16 * 2 + math.sin(v * math.tau / 16 + t) * 1.5) + math.sin(v * math.tau / 16 * 2 - x * math.tau / 16 + t)
    return (166, 208, 200) if w > 1.45 else (62, 122, 128) if w < -1.2 else (86, 150, 152)


def _fall(x, y, r):
    """Falling water: pale streaks sliding down, eight frames."""
    v = (y % 16 - y // 16 * 2) % 16
    s = (v + x * 5) % 8
    return (226, 240, 238) if s < 2 else (150, 198, 198) if s < 5 else (112, 170, 174) if s < 6 else None


def _shade(colour):
    """A shade cloth of homespun wool: bands of the colour and cream, four pixels wide, laid so the tile reads the same turned
    half round (a cloth across cells facing either way keeps its bands), a dark thread at each band's edge, the weave showing."""
    def fn(x, y, r):
        band = (x + 2) % 8
        c = colour if band < 4 else CREAM
        edge = band in (0, 3) and c is colour
        return tuple(max(0, v + (-22 if edge else 0) + (5 if (x + y) % 2 == 0 else -5) - (7 if (x * 3 + y * 5) % 11 == 0 else 0)) for v in c)
    return fn


def _stripes(colour):
    def fn(x, y, r):
        c = colour if x % 8 < 4 else CREAM
        return tuple(v + (6 if x % 4 < 2 else -6) - (8 if (x + y * 3) % 7 == 0 else 0) for v in c)
    return fn


def _valance(colour):
    def fn(x, y, r):
        if y > 3 or y == 3 and x % 4 in (0, 3):
            return None
        return tuple(v - (24 if y == 3 else 0) for v in (colour if x % 8 < 4 else CREAM))
    return fn


def _banner(colour, device):
    """A hanging banner: a border, a swallow tail, the city's tower in a ring."""
    def fn(x, y, r):
        if y > 12 and abs(x - 7.5) < (y - 12) * 1.3:
            return None
        if x in (0, 15) or y == 0:
            return device
        dx, dy = x - 7.5, y - 6
        if 3.2 <= math.hypot(dx, dy) < 4.4 or abs(dx) < 1.5 and 4 <= y <= 8 or abs(dx) < 2.5 and y == 4 and x % 2 == 1:
            return device
        return tuple(v + (5 if (x + y) % 3 == 0 else -4) for v in colour)
    return fn


def _letters(x, y, r):
    """Cut lettering on stone: rows of short strokes."""
    if y % 3 == 1 and 1 <= x <= 14 and (x * 7 + y * 3) % 5 != 0:
        return (150, 134, 104)
    return (212, 196, 158)


def _textures():
    t = {"square_stone": _tex(_limestone(0), 901, 3), "square_cut": _tex(_limestone(14), 902, 2), "square_bronze": _tex(_bronze, 903, 4),
         "square_water": _tex(_water, 904, 2, (16, 16 * WATER_FRAMES)), "square_fall": _tex(_fall, 905, 3, (16, 16 * WATER_FRAMES)),
         "square_letters": _tex(_letters, 906, 3)}
    for n, c in CLOTHS.items():
        t["square_awning_" + n] = _tex(_stripes(c), 910 + len(t), 3)
        t["square_valance_" + n] = _tex(_valance(c), 920 + len(t), 3)
        t["square_cloth_" + n] = _tex(lambda x, y, r, c=c: tuple(v + (6 if (x + y) % 4 == 0 else -5 if (x - y) % 4 == 2 else 0) for v in c), 930 + len(t), 3)
    for i, (n, c) in enumerate(CLOTHS.items()):
        t["square_shade_" + n] = _tex(_shade(c), 960 + i, 3)
    t["square_banner_madder"] = _tex(_banner(CLOTHS["madder"], (226, 186, 92)), 940, 2)
    t["square_banner_ochre"] = _tex(_banner(CLOTHS["ochre"], (120, 40, 34)), 941, 2)
    return t


# ---------------------------------------------------------------- the fountain

STONE, CUT, BRONZE, WATER, FALL = "square_stone", "square_cut", "square_bronze", "square_water", "square_fall"
# the fountain as first drawn, then grown to stand on the terrace: radii 1.75 times, heights 1.6 times
_RINGS = [
    (6.6, 7.6, 0, 0.8125, STONE), (6.6, 7.6, 0.25, 0.3125, CUT), (6.4, 7.8, 0.8125, 1.0, CUT),   # the basin's wall, a band, its coping
    (2.3, 6.6, 0.6875 - 0.01, 0.6875, WATER),
    (0, 2.6, 0, 0.3125, CUT), (0, 2.3, 0.3125, 1.375, STONE), (0, 2.55, 1.375, 1.5, CUT), (0, 2.1, 1.5, 1.625, CUT),                  # the drum
    (0, 0.7, 1.625, 3.0, STONE), (0, 1.0, 1.875, 2.0, CUT), (0, 1.2, 2.0, 2.3125, STONE), (0, 1.0, 2.3125, 2.4375, CUT),              # a baluster stem
    (0, 1.3, 3.0, 3.125, STONE), (0, 2.1, 3.125, 3.25, STONE), (0, 2.8, 3.25, 3.375, STONE), (0, 3.2, 3.375, 3.5, STONE),             # the great bowl, swelling
    (2.9, 3.3, 3.5, 3.6875, STONE), (2.85, 3.42, 3.6875, 3.75, CUT), (0, 2.9, 3.625, 3.635, WATER),
    (0, 0.5, 3.5, 5.0, STONE), (0, 0.75, 4.0, 4.125, CUT), (0, 0.9, 4.125, 4.375, STONE), (0, 0.75, 4.375, 4.5, CUT),                 # the second stem
    (0, 0.8, 5.0, 5.125, STONE), (0, 1.3, 5.125, 5.25, STONE), (0, 1.6, 5.25, 5.375, STONE),                                          # the little bowl
    (1.3, 1.65, 5.375, 5.5, STONE), (1.25, 1.75, 5.5, 5.5625, CUT), (0, 1.3, 5.45, 5.46, WATER)]
_EXTRAS = [
    (2.3, 0.8125, -0.25, 2.55, 1.1875, 0.25, BRONZE), (2.55, 0.875, -0.125, 2.74, 1.0, 0.125, BRONZE),   # a lion mask on the drum, its spout and the water from it
    (2.74, 0.6875, -0.0625, 2.8, 0.9375, 0.0625, FALL),
    (2.4, 0.6875, 2.4, 2.52, 3.7, 2.52, FALL),                                                           # the great bowl spills over at four lips, between the masks
    (1.75, 3.635, -0.125, 1.8, 5.52, 0.125, FALL)]                                                       # and the little bowl at four, over them
GROW_R, GROW_Y = 1.75, 1.6
SURFACE = 0.6875 * GROW_Y   # the basin's water over the terrace
RINGS = [(r0 * GROW_R, r1 * GROW_R, y0 * GROW_Y, y1 * GROW_Y, m) for r0, r1, y0, y1, m in _RINGS] + [
    (0, 0.42, 8.6, 10.5, STONE), (0, 0.6, 9.6, 9.8, CUT), (0, 0.75, 10.5, 10.75, CUT), (0, 0.62, 10.75, 11.0, CUT)]   # the pedestal the bronze king stands on, flat at 11
EXTRAS = [(x0 * GROW_R, y0 * GROW_Y, z0 * GROW_R, x1 * GROW_R, y1 * GROW_Y, z1 * GROW_R, m) for x0, y0, z0, x1, y1, z1, m in _EXTRAS]
LAYERS, REACH = 11, 14
# the terrace the fountain stands on, two high: four steps round it (risers half a block), a low balustrade on its rim
# with a way in at each quarter; the cells wholly inside TERRACE_IN are whole blocks of the square's paving, set by the shape
PAVE = "square_terrace_top"
TERRACE = [(0, 26.0, 0, 0.5, CUT), (0, 25.1, 0.5, 1.0, CUT), (0, 24.2, 1.0, 1.5, CUT), (0, 23.3, 1.5, 1.9375, CUT), (0, 23.3, 1.9375, 2.0, PAVE)]
BALUSTRADE = [(22.2, 22.8, 2.0, 2.25, CUT), (22.3, 22.7, 2.25, 2.75, STONE), (22.05, 22.95, 2.75, 3.0, CUT)]
TERRACE_IN, TERRACE_REACH = 21.4, 27


def _slices(rings, cx, cz, layer):
    """The rings' parts inside cell (cx, cz) of ``layer``, as (lo, hi, material) in the cell's own sixteenths."""
    out = []
    by_x = abs(cz) >= abs(cx)   # slices run across the way the curve runs here, so no step is more than a texel
    u0, v0 = ((cx, cz) if by_x else (cz, cx))
    u0, v0 = u0 - 0.5, v0 - 0.5
    for r0, r1, y0, y1, mat in rings:
        a, b = max(y0, layer), min(y1, layer + 1)
        if b <= a:
            continue
        runs = []
        for i in range(16):
            u = abs(u0 + (i + 0.5) / 16)
            if u >= r1:
                continue
            hi, lo = math.sqrt(r1 * r1 - u * u), math.sqrt(r0 * r0 - u * u) if u < r0 else 0.0
            for s0, s1 in ([(-hi, hi)] if lo == 0 else [(lo, hi), (-hi, -lo)]):
                p, q = round((max(s0, v0) - v0) * 64) / 4, round((min(s1, v0 + 1) - v0) * 64) / 4
                if q > p:
                    runs.append([i, i + 1, p, q])
        runs.sort(key=lambda r: (r[2], r[3], r[0]))
        merged = []
        for r in runs:
            if merged and merged[-1][2:] == r[2:] and merged[-1][1] == r[0]:
                merged[-1][1] = r[1]
            else:
                merged.append(r)
        ya, yb = (a - layer) * 16, (b - layer) * 16
        for i0, i1, p, q in merged:
            out.append(((i0, ya, p), (i1, yb, q), mat) if by_x else ((p, ya, i0), (q, yb, i1), mat))
    return out


def _fountain(F):
    """Registers the fountain's pieces and returns the table rows (layer, cx, cz, piece, part)."""
    models, rows = {}, []
    for layer in range(LAYERS):
        for cx in range(0, REACH + 1):
            for cz in range(0, REACH + 1):
                if cx == 0 and cz != 0:
                    continue
                els = [F.box(lo, hi, mat, faces=("up",) if mat == WATER else ("up", "north", "south", "west", "east") if lo[1] == 0 and layer == 0 else
                             ("down", "up", "north", "south", "west", "east")) for lo, hi, mat in _slices(RINGS, cx, cz, layer)]
                for x0, y0, z0, x1, y1, z1, mat in EXTRAS:
                    if round((x0 + x1) / 2) != cx or round((z0 + z1) / 2) != cz or min(y1, layer + 1) <= max(y0, layer):
                        continue
                    assert cx > 0, "nothing of a quarter's share in the middle cell"
                    lo = ((x0 - cx + 0.5) * 16, (max(y0, layer) - layer) * 16, (z0 - cz + 0.5) * 16)
                    hi = ((x1 - cx + 0.5) * 16, (min(y1, layer + 1) - layer) * 16, (z1 - cz + 0.5) * 16)
                    uv = {f: (0, 0, min(16, max(hi[0] - lo[0], hi[2] - lo[2])), hi[1] - lo[1]) for f in NS + WE} if mat == FALL else None
                    els.append(F.box(lo, hi, mat, faces=NS + WE if mat == FALL else NS + WE + ("up", "down"), uv=uv,
                                     shade=mat != FALL))
                if not els:
                    continue
                # what a walker meets: the height most of the cell's stone reaches (none: water, or a bowl overhead)
                tops = sorted((max([min(y1, layer + 1) - layer for r0, r1, y0, y1, mat in RINGS if mat != WATER and y0 < layer + 1 and y1 > layer
                                    and r0 <= math.hypot(cx - 0.375 + i * 0.25, cz - 0.375 + j * 0.25) < r1] or [0]) for i in range(4) for j in range(4)), reverse=True)
                high = 0 if layer >= 2 and (cx, cz) != (0, 0) else round(tops[5] * 16)
                key = json.dumps(els, sort_keys=True)
                models.setdefault(high, {}).setdefault(key, els)
                rows.append((layer, cx, cz, high, key))
    return _register(F, "fountain", "Great Fountain Stone", models, rows, 0, light=7)  # the water glints by night, or the fountain stands black between its lamps


def _register(F, kind, name, models, rows, n, light=0, extra=None):
    """Groups the models by the height a walker meets, four to a block; returns the next block's number and the rows (layer, cx, cz, block, part)."""
    index, n0 = {}, n
    for high in sorted(models):
        keys = list(models[high])
        for g in range(0, len(keys), 4):
            F.block(f"castle_square_{kind}_{n - n0}", f"{name} {n - n0 + 1}", [models[high][k] for k in keys[g:g + 4]],
                    shape=(0, 0, 0, 16, max(high, 1), 16), light=light, collide=high > 0, extra=extra)
            for part, k in enumerate(keys[g:g + 4]):
                index[k] = (n, part)
            n += 1
    return n - n0, [(layer, cx, cz, *(index[key] if key else (-1, 0))) for layer, cx, cz, high, key in rows]


def _height(rings, d):
    return max([y1 for r0, r1, y0, y1, mat in rings if r0 <= d < r1] or [0])


def _terrace(F):
    """The terrace's cells, a quarter: a whole layer of stone is a row with block -1 (the shape sets paving), the rest its sliced model."""
    models, rows = {}, []
    for layer in range(3):
        for cx in range(1, TERRACE_REACH + 1):
            for cz in range(0, TERRACE_REACH + 1):
                near = math.hypot(max(cx - 0.5, 0), max(cz - 0.5, 0))
                if near >= TERRACE[0][1]:
                    continue
                rings = TERRACE + (BALUSTRADE if min(cx, cz) > 1 else [])   # a way in, three wide, at each quarter
                far = math.hypot(cx + 0.5, cz + 0.5)
                if layer < 2 and _height(TERRACE, far) >= layer + 1:
                    rows.append((layer, cx, cz, 0, None))
                    continue
                els = [F.box(lo, hi, mat, faces=("up", "north", "south", "west", "east") if lo[1] == 0 and layer == 0 else ("down", "up", "north", "south", "west", "east"))
                       for lo, hi, mat in _slices(rings, cx, cz, layer)]
                if not els:
                    continue
                if layer == 2:
                    high = 16
                else:
                    tops = sorted((min(max(_height(rings, math.hypot(cx - 0.375 + i * 0.25, cz - 0.375 + j * 0.25)) - layer, 0), 1) for i in range(4) for j in range(4)), reverse=True)
                    high = round(tops[5] * 16)
                key = json.dumps(els, sort_keys=True)
                models.setdefault(high, {}).setdefault(key, els)
                rows.append((layer, cx, cz, high, key))
    return _register(F, "terrace", "Great Square Terrace Stone", models, rows, 0, extra={PAVE: "mechanical:block/capital/square_paving_0"})


NL = chr(10)


def _java(n, rows, tn, trows):
    def table(rs):
        return "".join("            " + " ".join("{" + ", ".join(str(v) for v in r) + "}," for r in rs[i:i + 8]) + NL for i in range(0, len(rs), 8))
    text = ("package com.mechanical.capital;" + NL + NL + "/** The Great Square's fountain and terrace cell by cell, as scripts/castle_furniture_square.py made them (generated: do not edit). */" + NL
            + "final class CapitalSquareFountain {" + NL + "    /** How many pieces each has: castle_square_fountain_0 and on, castle_square_terrace_0 and on. */" + NL
            + f"    static final int PIECES = {n}, TERRACE_PIECES = {tn};" + NL
            + "    /** A quarter of the fountain: the layer over the terrace, the cell east and south of the axis, the piece, its part. The other quarters are the same, turned. */" + NL
            + "    static final int[][] CELLS = {" + NL + table(rows) + "    };" + NL
            + "    /** A quarter of the terrace, the same way from the paving up; piece -1: a whole block of paving. */" + NL
            + "    static final int[][] TERRACE = {" + NL + table(trows) + "    };" + NL + NL + "    private CapitalSquareFountain() {}" + NL + "}" + NL)
    if not JAVA.exists() or JAVA.read_text(encoding="utf-8") != text:
        JAVA.write_text(text, encoding="utf-8")


# ---------------------------------------------------------------- the pieces

def register(F):
    F.mats.update(_textures())
    for n in ("square_water", "square_fall"):   # the two moving pictures
        meta = Path(__file__).resolve().parent.parent / f"src/main/resources/assets/mechanical/textures/block/castle/{n}.png.mcmeta"
        text = json.dumps({"animation": {"frametime": 6 if n == "square_water" else 2}}) + "\n"
        if not meta.exists() or meta.read_text(encoding="utf-8") != text:
            meta.parent.mkdir(parents=True, exist_ok=True)
            meta.write_text(text, encoding="utf-8")
    _java(*_fountain(F), *_terrace(F))

    OH, OV, IR, ROPE, BT, STAVE = "street_oak_h", "street_oak_v", "street_iron", "street_rope", "street_bits", "street_stave"
    B = F.box

    def block(bid, name, parts, **kw):
        F.block("castle_square_" + bid, name, [flat(p) for p in parts], **kw)

    def sq(y0, y1, r, mat, cx=8, cz=8, **kw):
        return B((cx - r, y0, cz - r), (cx + r, y1, cz + r), mat, **kw)

    def rnd(y0, y1, r, mat, cx=8, cz=8):
        a = r * 0.82
        return [sq(y0, y1, a, mat, cx, cz), sq(y0, y1, a, mat, cx, cz, rot=("y", 45, (cx, y0, cz)))]

    def bit(lo, hi, i):
        x, y = i % 4 * 4, i // 4 * 4
        return B(lo, hi, BT, uv={f: (x, y, x + 4, y + 4) for f in ("down", "up") + NS + WE})

    # ---- the market booth's table: a board on trestles, a linen cloth over its front, the goods on it
    def table(left, right, goods):
        x0, x1 = (0.5 if left else 0), (15.5 if right else 16)
        els = [B((x0, 11, 2), (x1, 12.2, 14), OH), B((x0, 4.5, 1.8), (x1, 12.3, 2), "linen", faces=("north", "south", "west", "east"))]
        for at, on in ((1.2, left), (13.6, right)):
            if on:
                els += [B((at, 0, 3.4), (at + 1.2, 11, 4.6), OV, rot=("x", -22.5, (at, 11, 4))), B((at, 0, 11.4), (at + 1.2, 11, 12.6), OV, rot=("x", 22.5, (at, 11, 12))),
                        B((at, 5, 4), (at + 1.2, 6, 12), OH)]
        return els + goods

    def basket(cx, cz, i, r=2.6):
        return [sq(12.2, 14.6, r, ROPE, cx, cz), sq(14.6, 15, r + 0.3, ROPE, cx, cz), bit((cx - r + 0.4, 14.6, cz - r + 0.4), (cx + r - 0.4, 15.8, cz + r - 0.4), i)]

    def pot(cx, cz, i, r=1.6, h=4):
        return [
            bit((cx - r, 12.2, cz - r), (cx + r, 12.2 + h, cz + r), i), bit((cx - r * 0.6, 12.2 + h, cz - r * 0.6), (cx + r * 0.6, 12.9 + h, cz + r * 0.6), i),
            bit((cx - r * 0.8, 12.9 + h, cz - r * 0.8), (cx + r * 0.8, 13.3 + h, cz + r * 0.8), i)]

    goods = {
        "produce": ("Market Booth Table with Greens", [basket(4, 5, 3) + basket(11.5, 4.6, 4) + basket(5, 11, 5) + [bit((9.5, 12.2, 9), (13.5, 14.4, 12.6), 15)],
                                                         basket(8, 5, 5) + basket(4, 10.6, 15, 2.2) + basket(12, 10.8, 3, 2.4)]),
        "bread": ("Market Booth Table with Bread", [[bit((2, 12.2, 3.5), (7, 14.2, 6.5), 0), bit((2.5, 14.2, 4), (6.5, 15.6, 6), 0), bit((9, 12.2, 3), (14, 14, 6), 0),
                                                     bit((3, 12.2, 9), (6.6, 14.6, 12.6), 2), bit((8.5, 12.2, 8.5), (13.5, 13.2, 12.5), 1), bit((9.5, 13.2, 9.5), (12.5, 14.2, 11.5), 0)],
                                                    [bit((1.5, 12.2, 8), (6.5, 14.2, 11), 0), bit((9, 12.2, 3.6), (12.6, 14.8, 7.2), 2), bit((10, 14.8, 4.6), (11.6, 15.4, 6.2), 2),
                                                     bit((3, 12.2, 3.4), (7, 13.4, 6.4), 1), bit((9.5, 12.2, 9.4), (14, 14, 12.4), 0)]]),
        "cloth": ("Market Booth Table with Cloth", [[B((2, 12.2, 3), (5, 15.2, 13), "square_cloth_madder"), B((5.4, 12.2, 3), (8.4, 15.2, 13), "square_cloth_ochre"),
                                                     B((3.7, 15.2, 3.4), (6.7, 18, 12.6), "square_cloth_moss"), B((10, 12.2, 4), (14.4, 13.2, 12), "linen"), B((10.3, 13.2, 4.3), (14.1, 14.2, 11.7), "square_cloth_ochre")],
                                                    [B((1.6, 12.2, 3), (4.6, 15.2, 13), "square_cloth_moss"), B((5, 12.2, 3), (8, 15.2, 13), "linen"), B((8.4, 12.2, 3), (11.4, 15.2, 13), "square_cloth_madder"),
                                                     B((11.8, 12.2, 5), (14.6, 13.4, 11), "wool_grey")]]),
        "pots": ("Market Booth Table with Pots", [pot(3.6, 5, 6) + pot(8, 4.4, 12, 1.3, 3) + pot(12.4, 5.4, 6, 1.9, 5) + pot(5, 10.8, 13, 1.4, 2.4) + pot(10.4, 11, 6, 1.5, 3.2),
                                                  pot(4, 10.4, 6, 2, 5.4) + pot(9, 5, 6, 1.4, 3) + pot(12.6, 10, 12, 1.5, 3.6) + pot(5, 4.6, 13, 1.2, 2.2)])}
    for bid, (name, (ga, gb)) in goods.items():
        block("stall_" + bid, name, [table(True, True, ga), table(True, False, ga), table(False, False, gb), table(False, True, gb)], shape=(0, 0, 2, 16, 12.2, 14))

    # ---- its awning, in the cell over the table: four posts down to the ground, rails, striped cloth falling to the front, a scalloped edge
    def canopy(left, right, cloth):
        aw, va = "square_awning_" + cloth, "square_valance_" + cloth
        slope = ("x", -22.5, (8, 17, 6))
        els = [B((0, 16.7, -7), (16, 17.3, 19), aw, rot=slope), B((0, 13.4, -7.2), (16, 16.6, -7), va, rot=slope, faces=NS, uv={f: (0, 0, 16, 3.2) for f in NS}),
               B((0, 12, 1.8), (16, 13, 2.8), OH), B((0, 20.4, 13.6), (16, 21.4, 14.6), OH)]
        for at, on in ((0.5, left), (14.1, right)):
            if on:
                els += [B((at, -16, 1.6), (at + 1.4, 13, 3), OV), B((at, -16, 13.4), (at + 1.4, 21.4, 14.8), OV), B((at + 0.2, 12.6, 3), (at + 1.2, 13.6, 13.6), OH, rot=("x", 22.5, (at, 13, 3))),
                        B((at + 0.3, 5, 3), (at + 1.1, 6, 13.4), OH)]
        return els
    for cloth in CLOTHS:
        block("awning_" + cloth, f"Market Booth Awning ({cloth.capitalize()})", [canopy(True, True, cloth), canopy(True, False, cloth), canopy(False, False, cloth), canopy(False, True, cloth)],
              shape=(0, 10, 0, 16, 16, 16), collide=False)
    # ---- the awning's middle with a lantern hung from its front rail on a hook: the market's own light by night
    def lantern(cx=8.0, cz=2.8, y0=3.0, a=1.6, h=3.6):
        t, g = y0 + h, (0, 0, 5, 6)
        return [sq(y0 - 0.5, y0, a + 0.3, IR, cx, cz), [B((cx + dx * a - 0.3, y0, cz + dz * a - 0.3), (cx + dx * a + 0.3, t, cz + dz * a + 0.3), IR) for dx in (-1, 1) for dz in (-1, 1)],
                [F.box((cx - a, y0, cz + d), (cx + a, t, cz + d), "street_glass", faces=NS, shade=False, uv={f: g for f in NS}) for d in (-a, a)],
                [F.box((cx + d, y0, cz - a), (cx + d, t, cz + a), "street_glass", faces=WE, shade=False, uv={f: g for f in WE}) for d in (-a, a)],
                sq(t, t + 0.5, a + 0.5, IR, cx, cz), sq(t + 0.5, t + 1.1, a - 0.4, IR, cx, cz), B((cx - 0.2, t + 1.1, cz - 0.2), (cx + 0.2, 12, cz + 0.2), IR),   # its roof and the hook up to the rail
                B((cx - 0.4, y0, cz - 0.4), (cx + 0.4, y0 + 1, cz + 0.4), "wax"), F.cross((cx, y0 + 1, cz), 2.6, 2.6, "flame")]
    for cloth in CLOTHS:
        block("awning_lantern_" + cloth, f"Market Booth Awning with Lantern ({cloth.capitalize()})", [canopy(False, False, cloth) + lantern()], shape=(0, 10, 0, 16, 16, 16), light=13, collide=False)

    # ---- a shade cloth over a sitting place in a desert town's yard (village/TownBuildings.shadeYard): one thin banded cloth
    # ---- laid over the posts' heads, a cell a block, a scalloped hem hanging from its outer edges; over a post the cloth
    # ---- tents up a little and a rope lashes it on. shade_: 0 within, 1 a north edge, 2 a west edge; shade_corner_: 0 north-west, 1 north-east
    def shade(cloth, n=False, w=False, e=False, post=False):
        sh, va = "square_shade_" + cloth, "square_valance_" + cloth
        els = [B((0, 0.4, 0), (16, 1.2, 16), sh, uv={f: (0, 0, 16, 16) for f in ("up", "down")})]
        if n:
            els.append(B((0, -2.8, 0), (16, 0.4, 0.2), va, faces=NS, uv={f: (0, 0, 16, 3.2) for f in NS}))
        for at, on in ((0, w), (15.8, e)):
            if on:
                els.append(B((at, -2.8, 0), (at + 0.2, 0.4, 16), va, faces=WE, uv={f: (0, 0, 16, 3.2) for f in WE}))
        if post:
            els += [B((6.2, 1.2, 6.2), (9.8, 1.8, 9.8), sh), B((7, 1.8, 7), (9, 2.2, 9), sh), sq(-0.6, 0.4, 1.3, ROPE), sq(-1.4, -0.6, 1.1, ROPE)]
        return els
    for cloth in CLOTHS:
        block("shade_" + cloth, f"Shade Cloth ({cloth.capitalize()})", [shade(cloth), shade(cloth, n=True), shade(cloth, w=True)],
              shape=(0, 0, 0, 16, 1.2, 16), collide=False)
        block("shade_corner_" + cloth, f"Shade Cloth Corner ({cloth.capitalize()})", [shade(cloth, n=True, w=True, post=True), shade(cloth, n=True, e=True, post=True)],
              shape=(0, 0, 0, 16, 2.2, 16), collide=False)

    # ---- the banner pole, four cells: a stone socket, the pole, its head with a cross bar and the hanging banner (madder, or ochre)
    def head(banner):
        return [sq(0, 11, 0.8, OV), sq(11, 12, 1.2, "gold"), sq(12, 14.4, 1.6, "gold"), sq(14.4, 16, 0.5, "gold"), B((1.5, 7.2, 7.6), (14.5, 8, 8.4), OH),
                [B((x, 6.2, 7.5), (x + 0.6, 7.2, 8.5), IR) for x in (2.6, 12.8)],
                B((2.5, -14, 6.9), (13.5, 7.2, 7.1), banner, faces=NS, uv={f: (0, 0, 16, 16) for f in NS})]
    block("banner_pole", "Banner Pole", [[sq(0, 3, 3.4, STONE), sq(3, 5, 2.6, CUT), sq(5, 6, 1.6, IR), sq(6, 16, 0.9, OV)], [sq(0, 16, 0.9, OV), sq(7, 8, 1.2, IR)],
                                         head("square_banner_madder"), head("square_banner_ochre")], shape=(6, 0, 6, 10, 16, 10))

    # ---- the pillory, two cells high: a post on a stone, the board with its three holes, an iron hasp
    pillory = [sq(0, 3, 6, STONE), sq(3, 4, 4.5, CUT), B((7, 4, 7), (9, 30, 9), OV), B((6.2, 4, 7.4), (7.4, 11, 8.6), OV, rot=("z", 22.5, (7, 4, 8))),
               B((8.6, 4, 7.4), (9.8, 11, 8.6), OV, rot=("z", -22.5, (9, 4, 8))),
               B((0.5, 17.6, 7.1), (15.5, 20.6, 8.9), OH), B((0.5, 23, 7.1), (15.5, 26, 8.9), OH),
               [B((a, 20.6, 7.1), (b, 23, 8.9), OH) for a, b in ((0.5, 2.6), (4.6, 6.4), (9.6, 11.4), (13.4, 15.5))],
               B((15.5, 19.6, 7.4), (16, 24, 8.6), IR), B((0, 20, 7.4), (0.5, 23.6, 8.6), IR), sq(30, 31, 1.6, OH)]
    block("pillory", "Pillory", split(pillory, 1), shape=(1, 0, 6, 15, 16, 10))

    # ---- the proclamation stone, two cells high: a round-headed slab on two steps, the city's law cut in it under a bronze roundel
    slab = [sq(0, 2, 7, STONE), sq(2, 3.5, 6, CUT), B((3, 3.5, 5.5), (13, 26, 10.5), STONE), B((3.6, 26, 5.5), (12.4, 27, 10.5), STONE), B((4.6, 27, 5.5), (11.4, 28, 10.5), STONE),
            B((6, 28, 5.5), (10, 28.8, 10.5), STONE), B((2.6, 3.5, 5.1), (13.4, 5, 10.9), CUT),
            [B((4, 8, z), (12, 22, z + 0.2), "square_letters", faces=(f,), uv={f: (0, 0, 16, 16)}) for z, f in ((5.3, "north"), (10.5, "south"))],
            B((6.4, 22.8, 5.1), (9.6, 26, 5.5), BRONZE), B((7.2, 23.6, 4.9), (8.8, 25.2, 5.1), "gold")]
    block("proclamation_stone", "Proclamation Stone", split(slab, 1), shape=(2, 0, 5, 14, 16, 11))

    # ---- the herald's stand: a rail hung with madder cloth, his hand bell and a rolled proclamation on it
    block("herald_stand", "Herald's Stand", [[B((2, 0, 7), (3.2, 13, 8.2), OV), B((12.8, 0, 7), (14, 13, 8.2), OV), B((1.5, 13, 6.4), (14.5, 14.2, 8.8), OH),
                                              B((2.6, 3.5, 6.7), (13.4, 13, 6.9), "square_cloth_madder", faces=NS), B((2.6, 3.5, 6.6), (13.4, 4.3, 6.7), "gold", faces=("north",)),
                                              rnd(14.2, 16.4, 1.3, BRONZE, 5, 7.6), sq(16.4, 18.2, 0.4, OV, 5, 7.6), B((8.6, 14.2, 7), (13.4, 15.4, 8.2), "linen")]],
          shape=(1.5, 0, 6.4, 14.5, 14.2, 8.8))

    # ---- the public scales: an iron beam on an oak post, two brass pans on chains, weights by its foot
    def pan(x, y):
        return [B((x - 0.1, y, 7.9), (x + 0.1, 12.6, 8.1), IR), B((x - 2.2, y - 0.6, 5.8), (x + 2.2, y, 10.2), "gold"), B((x - 2.5, y, 5.5), (x + 2.5, y + 0.4, 5.9), "gold"),
                B((x - 2.5, y, 10.1), (x + 2.5, y + 0.4, 10.5), "gold")]
    block("scales", "Public Scales", [[sq(0, 1.5, 4.2, STONE), sq(1.5, 15, 0.9, OV), sq(15, 16, 1.3, IR), B((1.4, 12.6, 7.6), (14.6, 13.4, 8.4), IR), pan(3, 6.4), pan(13, 5),
                                       bit((11.6, 5.4, 6.8), (14.4, 7, 9.2), 12), [B((x, 1.5, 3.4), (x + w, 1.5 + w, 3.4 + w), IR) for x, w in ((4.6, 1.6), (6.6, 1.2), (8.2, 0.9))]]],
          shape=(4, 0, 4, 12, 16, 12))

    # ---- a water carrier's yoke laid over her two buckets
    def bucket(cx):
        return [rnd(0, 5, 2.3, STAVE, cx, 8), sq(1.4, 2, 2.2, IR, cx, 8), sq(3.6, 4.2, 2.2, IR, cx, 8), sq(4.4, 4.42, 1.6, WATER, cx, 8, faces=("up",), uv={"up": (0, 0, 4, 4)})]
    block("yoke", "Water Carrier's Yoke", [[bucket(3.6), bucket(12.4), B((1, 5.2, 7.2), (15, 6.3, 8.8), OH), B((6, 6.3, 7), (10, 7, 9), OH),
                                            [B((x, 5, 7.85), (x + 0.3, 6.3, 8.15), ROPE) for x in (3.45, 12.25)]]], shape=(1, 0, 5, 15, 7, 11))

    # ---- round work for the fountain's column and the urns: a true round cut in half-pixel slices, as the fountain is;
    # the cutter splits such a tall list into cells (all of it kept under 16 * cells)
    def ring(y0, y1, r, mat):
        n = max(2, round(r * 4))   # slices across the diameter
        out = []
        for i in range(n):
            z0, z1 = 8 - r + 2 * r * i / n, 8 - r + 2 * r * (i + 1) / n
            hw = math.sqrt(r * r - ((z0 + z1) / 2 - 8) ** 2)   # the width at the slice's middle
            out.append(((8 - hw, y0, z0), (8 + hw, y1, z1), mat, 0))
        return out

    def cut(g, n):
        cells = []
        for k in range(n):
            lo_, hi_ = 16 * k, 16 * k + 16
            cells.append([B((x0, max(y0, lo_) - lo_, z0), (x1, min(y1, hi_) - lo_, z1), m, **({"rot": ("y", ang, (8, 0, 8))} if ang else {}))
                          for (x0, y0, z0), (x1, y1, z1), m, ang in g if min(y1, hi_) > max(y0, lo_)])
        return cells

    # ---- the fountain's column, three cells over its pedestal: a moulded base, a fluted shaft with a little entasis (eight
    # fillets standing proud of the round), a necking and a moulded capital under a square abacus, then a verdigris orb
    # with a gilt band and a small open crown on top
    def finial():
        g = ring(0, 1.4, 4.4, CUT) + ring(1.4, 2.4, 3.8, STONE) + ring(2.4, 3.2, 3.3, CUT)
        for y0, y1, r in ((3.2, 14, 2.75), (14, 24, 2.62), (24, 33.4, 2.48)):     # the shaft, a touch thinner as it rises
            g += ring(y0, y1, r - 0.3, STONE)
            g += [((8 - 0.35, y0, 8 - r - 0.05), (8 + 0.35, y1, 8 + r + 0.05), CUT, ang) for ang in (0, 45, -45)] + [((8 - r - 0.05, y0, 8 - 0.35), (8 + r + 0.05, y1, 8 + 0.35), CUT, 0)]
        g += ring(33.4, 34.4, 2.9, CUT) + ring(34.4, 36, 3.3, STONE) + ring(36, 37.4, 3.9, CUT) + [((3.4, 37.4, 3.4), (12.6, 39, 12.6), CUT, 0)]
        g += ring(39, 40.2, 1.3, BRONZE) + ring(40.2, 40.9, 1.9, BRONZE) + ring(40.9, 43.3, 2.5, BRONZE) + ring(42.0, 42.5, 2.6, "gold") + ring(43.3, 44, 1.9, BRONZE)
        g += ring(44, 44.8, 1.6, BRONZE) + [((x, 44.8, z), (x + 0.8, 46.2, z + 0.8), BRONZE, 0) for x, z in ((6.4, 6.4), (8.8, 6.4), (6.4, 8.8), (8.8, 8.8))]
        g += [((7.7, 44.8, 7.7), (8.3, 47.6, 8.3), "gold", 0), ((7.0, 46.6, 7.7), (9.0, 47.1, 8.3), "gold", 0)]   # the crown's arches meet in a little gilt cross
        return cut(g, 3)
    block("finial", "Fountain Column", finial(), shape=(3.5, 0, 3.5, 12.5, 16, 12.5))

    # ---- a bronze urn on a plain dressed plinth (part 0), where the south road comes in
    def urn():
        g = ring(0, 1.2, 3.0, BRONZE) + ring(1.2, 2.6, 1.6, BRONZE) + ring(2.6, 4, 3.4, BRONZE) + ring(4, 8.6, 4.4, BRONZE) + ring(6.0, 6.6, 4.5, "gold")
        g += ring(8.6, 10, 3.8, BRONZE) + ring(10, 11.4, 2.6, BRONZE) + ring(11.4, 12.6, 3.6, BRONZE)
        g += [((x0, 7.6, 7.4), (x1, 11.8, 8.6), BRONZE, 0) for x0, x1 in ((2.9, 3.7), (12.3, 13.1))] + [((x0, 11.0, 7.4), (x1, 11.8, 8.6), BRONZE, 0) for x0, x1 in ((3.7, 4.9), (11.1, 12.3))]   # two handles
        return cut(g, 1)
    plinth = [sq(0, 2, 7.6, STONE), sq(2, 3, 7.0, CUT), sq(3, 13, 6.2, STONE), sq(13, 14, 6.8, CUT), sq(14, 16, 7.2, CUT)]
    block("urn", "Bronze Urn on a Plinth", [plinth] + urn(), shape=(1, 0, 1, 15, 16, 15))

    # ---- the market pavilion's oak post, three cells: a stone foot, the post, its head with four curved braces up to the plates
    def braces():
        return [B((7, 9, 7), (9, 16, 9), OV), B((5.5, 15, 5.5), (10.5, 16, 10.5), OH)] + [
            B((x0, 11, 7.3), (x1, 12.4, 8.7), OH, rot=("z", a, (8, 11.7, 8))) for x0, x1, a in ((-1, 8, -45), (8, 17, 45))] + [
            B((7.3, 11, z0), (8.7, 12.4, z1), OH, rot=("x", a, (8, 11.7, 8))) for z0, z1, a in ((-1, 8, 45), (8, 17, -45))]
    block("pavilion_post", "Market Pavilion Post", [[sq(0, 2.5, 4.4, STONE), sq(2.5, 3.5, 3.6, CUT), sq(3.5, 16, 1.6, OV)], [sq(0, 16, 1.6, OV)], [sq(0, 9, 1.6, OV)] + braces()],
          shape=(6, 0, 6, 10, 16, 10))
