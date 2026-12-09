"""The Arena's own pieces (docs/capital-plan.md, "Arena: bygget").

First the outer wall's sliced cells (castle_arena_facade_*): arena_facade.py cuts one quarter of the round wall out of
its solid in 16 x 16 x 16 points; every cell that is neither a whole block nor one curve stone (the arches' heads and
the corners of their jambs) becomes a model of boxes of its own, four to a block, drawn in the blocks' own travertine
and limestone; CapitalArenaFacade.java gets the quarter's table (the other quarters are the same, turned).

Then the furniture, everything facing north (front to z = 0, back to z = 16; a wall piece has its back at z = 16). A
run east-west has part 0 single, 1 west end, 2 middle, 3 east end. Pieces several cells high have part 0 at the bottom.
  canopy           the royal box's cloth roof, a run; navy with a gilt edge and a dagged valance in front; its end
                   cells carry the gilded post up from canopy_post below
  canopy_post      a slim gilded post: 0 foot, 1 shaft, 2 head under the canopy
  throne, royal_chair
  royal_drape      a wall piece three high (0 bottom .. 2 top with its rod): the crowned tower in gold on navy
  box_rail         the royal box's balustrade, a run: limestone balusters, a gilt cap
  gate_a, gate_b   a fighters' gate leaf standing open against the passage wall, 2 wide and 4 high: cell (c, r), c from
                   the model's west, r from the bottom: i = r * 2 + c, gate_a holds rows 0 and 1, gate_b rows 2 and 3
  herald_stand     the herald's pulpit, draped in madder
  tally, tally_b   the tournament board on two legs, 3 wide and 2 high: i = r * 3 + c, block i // 4
  mast             a banner mast: 0 foot, 1 pole, 2 head with the tournament's pennant, 3 head with the King's
  banner           a long wall banner, 4 high (0 bottom .. 3 top with its rod): madder, ochre border, a laurel wreath
  bet_counter      the bet taker's counter, a run: slate and coins, money box and ledger, tally sticks
  odds_board       the chalked odds on the booth's back wall, 2 wide (part 0 west, 1 east)
  booth_roof       a striped pent roof over a stall, a run; booth_post a slim oak post (0 foot, 1 shaft, 2 head)
  food_counter     a food stall's counter, a run: 1 a grill with sausages over embers, 2 pies, 3 rolls and a jug
  notice           the notice of the next tournament on two legs, 2 x 2: i = r * 2 + c
  brazier          an iron fire bowl on a stone foot, burning (light 15)
  lantern          an iron lantern hung on its chain (part 0; part 1 the chain alone, for a longer drop)
  wall_lantern     a lantern on a bracket off the wall
  bench            a plain oak bench, a run
  cot              a healer's cot, two long (part 0 head west, 1 foot east)
  rake, sand_cart, lance_rack (0 bottom, 1 top), shields (0..2 three blazons)
"""
import math
import random

import numpy as np
from PIL import Image, ImageDraw

import arena_facade as AF
from castle_furniture_arcane import _cloth, _tex
from castle_furniture_hall import flat

T = "mechanical:block/capital/"
FAC_TEX = {"arena_trav": T + "arena_travertine", "arena_lime": T + "arena_dressed"}
MAT_NAME = {AF.TRAV: "arena_trav", AF.DRESSED: "arena_lime"}
NL = chr(10)

NAVY, NAVY_D, NAVY_L = (30, 40, 92), (16, 22, 56), (56, 72, 140)
MADDER, MADDER_D, MADDER_L = (152, 42, 34), (104, 26, 22), (188, 74, 58)
OCHRE, OCHRE_D, OCHRE_L = (206, 152, 58), (160, 110, 36), (234, 190, 100)
GILT, GILT_D, CREAM = (228, 186, 80), (150, 108, 40), (236, 226, 200)


# ---------------------------------------------------------------- the facade's cells

def _boxes(m):
    """A cell's points (16 x 16 x 16, x y z, 0 air) as boxes of one material each, greedily grown along x, then z, then y."""
    seen = np.zeros(m.shape, dtype=bool)
    out = []
    n = m.shape[0]
    for y in range(n):
        for z in range(n):
            for x in range(n):
                v = m[x, y, z]
                if v == 0 or seen[x, y, z]:
                    continue
                x1 = x + 1
                while x1 < n and m[x1, y, z] == v and not seen[x1, y, z]:
                    x1 += 1
                z1 = z + 1
                while z1 < n and (m[x:x1, y, z1] == v).all() and not seen[x:x1, y, z1].any():
                    z1 += 1
                y1 = y + 1
                while y1 < n and (m[x:x1, y1, z:z1] == v).all() and not seen[x:x1, y1, z:z1].any():
                    y1 += 1
                seen[x:x1, y:y1, z:z1] = True
                out.append(((x, y, z), (x1, y1, z1), int(v)))
    return out


def _faces(m, lo, hi):
    """The faces of a box worth drawing: those on the cell's sides (they cull against a whole neighbour) and those
    with air somewhere in front of them inside the cell."""
    (x0, y0, z0), (x1, y1, z1) = lo, hi
    out = []
    for face, edge, sl in (("west", x0 == 0, lambda: m[x0 - 1, y0:y1, z0:z1]), ("east", x1 == 16, lambda: m[x1, y0:y1, z0:z1]),
                           ("down", y0 == 0, lambda: m[x0:x1, y0 - 1, z0:z1]), ("up", y1 == 16, lambda: m[x0:x1, y1, z0:z1]),
                           ("north", z0 == 0, lambda: m[x0:x1, y0:y1, z0 - 1]), ("south", z1 == 16, lambda: m[x0:x1, y0:y1, z1])):
        if edge or (sl() == 0).any():
            out.append((face, edge))
    return out


def facade(F):
    """Registers the facade's own cells as castle_arena_facade_* and writes the quarter's table."""
    cells, own = AF.classify()
    keys = sorted(own, key=lambda k: min(r for (i, r, j), v in cells.items() if v[0] == "own" and v[1] == k))
    index = {}
    for g in range(0, len(keys), 4):
        parts = []
        for part, k in enumerate(keys[g:g + 4]):
            m = own[k]
            els = []
            for lo, hi, mat in _boxes(m):
                fs = _faces(m, lo, hi)
                if not fs:
                    continue
                e = F.box(lo, hi, MAT_NAME[mat], faces=tuple(f for f, _ in fs))
                for f, edge in fs:
                    if edge:
                        e["faces"][f]["cullface"] = f
                els.append(e)
            parts.append(els)
            index[k] = (g // 4, part)
        F.block(f"castle_arena_facade_{g // 4}", f"Arena Facade Stone {g // 4 + 1}", parts, extra=FAC_TEX)
    rows = []
    for (i, row, j), v in sorted(cells.items()):
        if v[0] == "full":
            kind, pay = (0 if v[1] == AF.TRAV else 1), 0
        elif v[0] == "curve":
            _, mat, q, a, f, prof = v
            kind, pay = (2 if mat == AF.TRAV else 3), q | a << 2 | f << 6 | prof << 10
        else:
            piece, part = index[v[1]]
            kind, pay = 4, part | piece << 2
        rows.append(row | i << 5 | j << 11 | kind << 17 | pay << 20)
    packed = "".join(f"{r & 0xFFFFFFFF:08x}" for r in rows)
    chunks = [packed[k:k + 120] for k in range(0, len(packed), 120)]
    text = ("package com.mechanical.capital;" + NL + NL
            + "/** The Arena's outer wall, a quarter cell by cell, as scripts/castle_furniture_arena.py cut it (generated: do not edit). */" + NL
            + "final class CapitalArenaFacade {" + NL
            + f"    /** How many sliced pieces it has: castle_arena_facade_0 .. {(len(keys) + 3) // 4 - 1}. */" + NL
            + f"    static final int PIECES = {(len(keys) + 3) // 4};" + NL
            + "    /**" + NL + "     * The quarter x >= 0, z >= 0 from the arena's middle, eight hex digits a cell: row (bits 0-4, over the ground block),"
            + NL + "     * x (5-10), z (11-16), kind (17-19: 0 travertine, 1 limestone, 2 curve travertine, 3 curve limestone, 4 sliced piece),"
            + NL + "     * then for a curve facing | angle << 2 | fill << 6 | profile << 10, for a piece part | piece << 2 (bits 20-31)." + NL + "     */" + NL
            + "    static final String CELLS = " + (NL + "            + ").join(f'"{c}"' for c in chunks) + ";" + NL + NL
            + "    private CapitalArenaFacade() {}" + NL + "}" + NL)
    from pathlib import Path
    (Path(__file__).resolve().parent.parent / "src/main/java/com/mechanical/capital/CapitalArenaFacade.java").write_text(text, encoding="utf-8")


# ---------------------------------------------------------------- textures

def _plain(c, d, k=11):
    def fn(x, y, r):
        return d if (x * 3 + y * 5) % k == 0 else c
    return fn


def _wood(base, dark, light, boards=4):
    def fn(x, y, r):
        bh = 16 // boards
        if y % bh == bh - 1:
            return dark
        k = y // bh
        g = math.sin(x * 0.55 + k * 2.3 + (y % bh) * 0.9) + math.sin(x * 0.21 - k * 1.7 + y * 0.4)
        return light if g > 1.25 else tuple((a + b) // 2 for a, b in zip(base, dark)) if g < -1.2 else base
    return fn


def _stripes(a, b, w=4):
    def fn(x, y, r):
        c = a if (x // w) % 2 == 0 else b
        return tuple(max(0, v - 14) for v in c) if y % 4 == 3 else c
    return fn


def _crown(img, cx, top, col, dark):
    """The King's crowned tower, 9 x 13 texels: a crown of three points over a tower with a gate."""
    d = ImageDraw.Draw(img)
    for i in (0, 4, 8):
        d.rectangle([cx - 4 + i, top, cx - 4 + i, top + 1], fill=col)
    d.rectangle([cx - 4, top + 2, cx + 4, top + 3], fill=col)
    d.rectangle([cx - 3, top + 4, cx + 3, top + 12], fill=col)
    for i in (-3, -1, 1, 3):
        d.point((cx + i, top + 4), fill=dark)
    d.rectangle([cx - 1, top + 9, cx + 1, top + 12], fill=dark)
    d.point((cx, top + 6), fill=dark)


def _wreath(img, cx, cy, col, dark):
    d = ImageDraw.Draw(img)
    for k in range(14):
        a = math.pi * (0.15 + 0.7 * k / 13)
        for side in (-1, 1):
            x, y = cx + side * 5 * math.sin(a), cy - 5 * math.cos(a) + 1
            d.point((round(x), round(y)), fill=col)
            d.point((round(x + side * 0.9), round(y - 0.6)), fill=dark if k % 2 else col)
    d.line([(cx - 2, cy + 5), (cx + 2, cy + 5)], fill=col)
    d.line([(cx, cy - 4), (cx, cy + 2)], fill=col)   # a sword upright in the wreath
    d.line([(cx - 2, cy - 1), (cx + 2, cy - 1)], fill=col)


def _cut(img, n, prefix):
    """A tall painting w x 16n as its cells from the bottom: prefix_0 the lowest."""
    w, h = img.size
    out = {}
    cols = w // 16
    for r in range(h // 16):
        for c in range(cols):
            out[f"{prefix}_{r * cols + c}"] = img.crop((c * 16, h - 16 * (r + 1), c * 16 + 16, h - 16 * r))
    return out


def _cloth_img(w, h, field, dark, seed):
    rng = random.Random(seed)
    img = Image.new("RGBA", (w, h), field + (255,))
    px = img.load()
    for y in range(h):
        for x in range(w):
            k = (0.95 if y % 2 else 1.0) * (0.93, 1.0, 1.04, 1.0)[x % 4] + rng.uniform(-0.03, 0.03)
            px[x, y] = tuple(max(0, min(255, int(v * k))) for v in field) + (255,)
    return img


def _drape():
    img = _cloth_img(16, 48, NAVY, NAVY_D, 5101)
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 15, 47], outline=GILT)
    d.rectangle([1, 1, 14, 46], outline=GILT_D)
    _crown(img, 8, 17, GILT, GILT_D)
    for x in range(16):  # the fringe's dags at the foot
        for y in range(44, 48):
            if (x % 4) < 2 and y > 45:
                img.putpixel((x, y), (0, 0, 0, 0))
            elif y >= 44:
                img.putpixel((x, y), GILT + (255,))
    return _cut(img, 3, "arena_drape")


def _banner():
    img = _cloth_img(16, 64, MADDER, MADDER_D, 5102)
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 15, 63], outline=OCHRE)
    d.rectangle([2, 4, 13, 59], outline=OCHRE_D)
    _wreath(img, 8, 22, OCHRE_L, OCHRE_D)
    for k in range(3):  # three ochre bars low down: the games' colours
        d.rectangle([3, 38 + k * 5, 12, 39 + k * 5], fill=OCHRE)
    for x in range(16):
        for y in range(60, 64):
            if (x % 4) >= 2 and y > 61:
                img.putpixel((x, y), (0, 0, 0, 0))
            else:
                img.putpixel((x, y), OCHRE + (255,))
    return _cut(img, 4, "arena_banner")


def _tally():
    """48 x 32: the tournament board: a header of the games' colours, two rows of painted shields with chalked strokes."""
    rng = random.Random(5103)
    img = Image.new("RGBA", (48, 32), (58, 44, 30, 255))
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 47, 31], outline=(34, 24, 16))
    d.rectangle([1, 1, 46, 5], fill=MADDER)
    for x in range(2, 46, 4):
        d.rectangle([x, 2, x + 1, 4], fill=OCHRE)
    blazons = [(MADDER, OCHRE), (NAVY_L, CREAM), ((40, 92, 52), OCHRE), (OCHRE, MADDER), (CREAM, (40, 40, 44)), ((96, 52, 110), CREAM)]
    for row in range(2):
        for k in range(3):
            x0, y0 = 3 + k * 15, 8 + row * 12
            f, c = blazons[row * 3 + k]
            d.polygon([(x0, y0), (x0 + 6, y0), (x0 + 6, y0 + 5), (x0 + 3, y0 + 8), (x0, y0 + 5)], fill=f)
            d.line([(x0 + 3, y0), (x0 + 3, y0 + 7)], fill=c) if k % 2 else d.line([(x0, y0 + 3), (x0 + 6, y0 + 3)], fill=c)
            for s in range(rng.randint(1, 5)):  # strokes in chalk
                d.line([(x0 + 8 + s, y0 + 1), (x0 + 8 + s, y0 + 5)], fill=(226, 222, 210))
    return _cut(img, 2, "arena_tally")


def _notice():
    """32 x 32: the notice of the next tournament: two crossed lances over a shield, lines of a herald's hand, a seal."""
    img = Image.new("RGBA", (32, 32), (226, 210, 168, 255))
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 31, 31], outline=(120, 84, 48))
    d.rectangle([2, 2, 29, 6], fill=MADDER)
    for x in range(4, 28, 3):
        d.point((x, 4), fill=OCHRE_L)
    d.line([(6, 9), (25, 22)], fill=(110, 80, 50))
    d.line([(25, 9), (6, 22)], fill=(110, 80, 50))
    d.polygon([(12, 11), (19, 11), (19, 17), (15, 20), (12, 17)], fill=NAVY_L)
    d.line([(15, 11), (15, 19)], fill=OCHRE)
    for y in (24, 26, 28):
        d.line([(4, y), (27 - (y % 3) * 2, y)], fill=(140, 110, 80))
    d.ellipse([24, 24, 28, 28], fill=MADDER_D)
    return _cut(img, 2, "arena_notice")


def _odds():
    img = Image.new("RGBA", (32, 16), (40, 42, 40, 255))
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 31, 15], outline=(96, 66, 40))
    rng = random.Random(5104)
    for row in range(4):
        y = 2 + row * 3
        d.rectangle([2, y, 4, y + 1], fill=[MADDER, NAVY_L, OCHRE, (40, 110, 60)][row])
        for k in range(rng.randint(2, 4)):
            d.line([(7 + k * 3, y), (8 + k * 3, y + 1)], fill=(222, 220, 210))
        d.point((20, y), fill=(222, 220, 210))
        d.line([(23, y), (27, y + 1)], fill=(222, 220, 210))
    return {"arena_odds_0": img.crop((0, 0, 16, 16)), "arena_odds_1": img.crop((16, 0, 32, 16))}


def _shields():
    out = {}
    for k, (f, c) in enumerate([(MADDER, OCHRE), (NAVY_L, CREAM), ((40, 92, 52), OCHRE)]):
        img = Image.new("RGBA", (16, 16), f + (255,))
        d = ImageDraw.Draw(img)
        if k == 0:
            d.rectangle([0, 6, 15, 9], fill=c)
        elif k == 1:
            d.polygon([(0, 0), (15, 15), (15, 11), (4, 0)], fill=c)
        else:
            d.rectangle([6, 0, 9, 15], fill=c)
            d.rectangle([0, 5, 15, 8], fill=c)
        out[f"arena_shield_{k}"] = img
    return out


def _textures(mats):
    t = {"arena_navy": _tex(_cloth(NAVY, NAVY_D, NAVY_L), 5001, 3), "arena_madder": _tex(_cloth(MADDER, MADDER_D, MADDER_L), 5002, 3),
         "arena_ochre": _tex(_cloth(OCHRE, OCHRE_D, OCHRE_L), 5003, 3), "arena_stripe": _tex(_stripes(MADDER, OCHRE), 5004, 3),
         "arena_stripe_v": _tex(_stripes(MADDER, OCHRE), 5004, 3).transpose(Image.ROTATE_90),
         "arena_oak": _tex(_wood((92, 64, 40), (56, 38, 24), (118, 84, 54)), 5005, 3), "arena_iron": _tex(_plain((52, 52, 56), (30, 30, 34)), 5006, 3),
         "arena_slate": _tex(_plain((44, 46, 46), (30, 32, 32)), 5007, 2), "arena_sand": _tex(_plain((210, 180, 124), (186, 156, 104), 5), 5008, 6),
         "arena_glow": _tex(lambda x, y, r: (255, 226, 150) if 3 < x < 12 and 3 < y < 12 else (255, 196, 96), 5009, 4),
         "arena_ember": _tex(lambda x, y, r: (44, 34, 30) if r.random() < 0.3 else (226, 90, 34) if r.random() < 0.5 else (255, 170, 70), 5010, 4),
         "arena_pie": _tex(lambda x, y, r: (196, 136, 70) if (x + y) % 5 else (150, 98, 48), 5011, 4),
         "arena_sausage": _tex(lambda x, y, r: (140, 64, 44) if y % 4 else (100, 40, 28), 5012, 4),
         "arena_lance": _tex(lambda x, y, r: MADDER if (y // 3) % 2 else CREAM, 5013, 3)}
    t["arena_oak_v"] = t["arena_oak"].transpose(Image.ROTATE_90)
    t.update(_drape())
    t.update(_banner())
    t.update(_tally())
    t.update(_notice())
    t.update(_odds())
    t.update(_shields())
    return t


# ---------------------------------------------------------------- the pieces

def register(F):
    facade(F)
    F.mats.update(_textures(F.mats))
    B = F.box
    OAK, OAKV, IRN, GLD, NAV, MAD, OCH, LIN, WOOL = "arena_oak", "arena_oak_v", "arena_iron", "gold", "arena_navy", "arena_madder", "arena_ochre", "linen", "wool_grey"
    LIME, TRAV = "arena_lime", "arena_trav"
    GLOW = "arena_glow"

    def block(bid, name, parts, **kw):
        extra = dict(FAC_TEX)
        extra.update(kw.pop("extra", {}))
        F.block("castle_arena_" + bid, name, [flat(p) for p in parts], extra=extra, **kw)

    def run4(make):
        return [make(True, True), make(True, False), make(False, False), make(False, True)]

    def post(x, z, y0, y1, w, mat):
        return B((x - w / 2, y0, z - w / 2), (x + w / 2, y1, z + w / 2), mat)

    def lantern_body(y0):
        """An iron lantern 6 texels square, its glass glowing, a little roof and ring: from y0 up 8 texels."""
        return [B((5, y0, 5), (11, y0 + 1, 11), IRN), B((5.5, y0 + 1, 5.5), (10.5, y0 + 6, 10.5), GLOW, shade=False),
                post(5.5, 5.5, y0 + 1, y0 + 6, 1, IRN), post(10.5, 5.5, y0 + 1, y0 + 6, 1, IRN), post(5.5, 10.5, y0 + 1, y0 + 6, 1, IRN), post(10.5, 10.5, y0 + 1, y0 + 6, 1, IRN),
                B((4.5, y0 + 6, 4.5), (11.5, y0 + 7, 11.5), IRN), B((6, y0 + 7, 6), (10, y0 + 8, 10), IRN)]

    # ---- the royal box
    def canopy(left, right):
        x0, x1 = (0.5 if left else 0), (15.5 if right else 16)
        els = [B((x0, 13, 0.5), (x1, 14, 16), NAV), B((x0, 14, 0.5), (x1, 14.5, 1.5), GLD), B((x0 + 1, 14, 6), (x1 - (1 if right else 0), 15, 10), NAV)]
        els += [B((x0, 9.5, 0.5), (x1, 13, 1.2), NAV), B((x0, 9, 0.4), (x1, 9.5, 1.3), GLD)]
        for k in range(4):   # dags along the valance
            els.append(B((k * 4 + 1, 7.5, 0.6), (k * 4 + 3, 9, 1.1), GLD))
        if left:
            els += [B((0.5, 9.5, 0.5), (1.2, 13, 16), NAV), B((0.4, 9, 0.5), (1.3, 9.5, 16), GLD)]
        if right:
            els += [B((14.8, 9.5, 0.5), (15.5, 13, 16), NAV), B((14.7, 9, 0.5), (15.6, 9.5, 16), GLD)]
        if left or right:   # the gilded post standing up from canopy_post below through to the roof, a knob over it
            els += [post(8, 8, 0, 13, 2.5, GLD), post(8, 8, 14, 16, 2, GLD)]
        return els
    block("canopy", "Royal Canopy", run4(canopy), shape=(0, 9, 0, 16, 15, 16), collide=False)
    block("canopy_post", "Royal Canopy Post", [
        [post(8, 8, 0, 3, 5, LIME), post(8, 8, 3, 4, 4, GLD), post(8, 8, 4, 16, 2.5, GLD)],
        [post(8, 8, 0, 16, 2.5, GLD)],
        [post(8, 8, 0, 11, 2.5, GLD), post(8, 8, 11, 13, 4, GLD), post(8, 8, 13, 16, 3, NAV)]], shape=(6, 0, 6, 10, 16, 10))
    block("throne", "Arena Throne", [[
        B((2, 0, 2), (14, 2, 14), "walnut"), post(2.5, 2.5, 2, 6, 1.5, GLD), post(13.5, 2.5, 2, 6, 1.5, GLD),
        B((2, 6, 2), (14, 8, 14), GLD), B((3, 8, 2.5), (13, 9.5, 13), NAV), B((2, 8, 13), (14, 20, 15.5), GLD), B((3, 9, 12.5), (13, 19, 13.2), NAV),
        B((1.5, 8, 3), (3, 12, 13), GLD), B((13, 8, 3), (14.5, 12, 13), GLD), B((6, 20, 13.5), (10, 22, 15), GLD), B((7.5, 22, 14), (8.5, 24, 14.6), GLD)]],
        shape=(2, 0, 2, 14, 16, 15))
    block("royal_chair", "Royal Box Chair", [[
        post(3, 3, 0, 6, 1.5, "walnut"), post(13, 3, 0, 6, 1.5, "walnut"), post(3, 13, 0, 6, 1.5, "walnut"), post(13, 13, 0, 6, 1.5, "walnut"),
        B((2.5, 6, 2.5), (13.5, 7, 13.5), "walnut"), B((3, 7, 3), (13, 8, 12.5), NAV), B((2.5, 7, 12.5), (13.5, 15, 14), "walnut"), B((3.5, 8, 12.2), (12.5, 14, 12.6), NAV),
        B((2.5, 15, 12.5), (13.5, 15.6, 14), GLD)]], shape=(2, 0, 2, 14, 15, 14))
    block("royal_drape", "Royal Drape", [
        [B((1, 0, 15), (15, 16, 15.6), f"arena_drape_{k}", shade=True)] + ([B((0, 13.5, 14.6), (16, 15, 16), GLD), post(0.5, 15.2, 13, 15.5, 1.6, GLD), post(15.5, 15.2, 13, 15.5, 1.6, GLD)] if k == 2 else [])
        for k in range(3)], shape=(0, 0, 14, 16, 16, 16), collide=False)

    def rail(left, right):
        x0, x1 = (1 if left else 0), (15 if right else 16)
        els = [B((x0, 0, 4), (x1, 2, 12), LIME), B((x0, 10, 3.5), (x1, 12, 12.5), LIME), B((x0, 12, 4.5), (x1, 12.6, 11.5), GLD)]
        for k in range(4):
            cx = k * 4 + 2
            if x0 <= cx - 1.5 and cx + 1.5 <= x1:
                els += [post(cx, 8, 2, 3, 3, LIME), post(cx, 8, 3, 9, 2, LIME), post(cx, 8, 9, 10, 3, LIME)]
        if left:
            els.append(B((0, 0, 3), (3, 13, 13), LIME))
        if right:
            els.append(B((13, 0, 3), (16, 13, 13), LIME))
        return els
    block("box_rail", "Royal Box Balustrade", run4(rail), shape=(0, 0, 3, 16, 13, 13))

    # ---- the fighters' gates: oak leaves with iron straps, standing open against the passage's side wall
    def leaf():
        els = []
        for c in range(2):
            for r in range(4):
                cell = []
                x0, x1 = (0, 16)
                cell.append(B((x0, 0, 13), (x1, 16, 16), OAKV))
                if r in (0, 3) or r in (1, 2) and False:
                    pass
                for y in ((3, 4.5), (11, 12.5)):
                    cell.append(B((x0, y[0], 12.4), (x1, y[1], 13), IRN))
                for k in range(3):
                    cell.append(B((2 + k * 6, 7.5, 12.6), (3 + k * 6, 8.5, 13), IRN))
                if c == 0:
                    cell.append(B((0, 2, 12), (1.5, 6, 16), IRN))
                if r == 3:
                    cell.append(B((x0, 14.5, 12.4), (x1, 16, 13), IRN))
                els.append((r * 2 + c, cell))
        els.sort()
        return [e for _, e in els]
    cells = leaf()
    block("gate_a", "Arena Gate", cells[0:4], shape=(0, 0, 12, 16, 16, 16))
    block("gate_b", "Arena Gate Top", cells[4:8], shape=(0, 0, 12, 16, 16, 16))

    # ---- the herald's pulpit and the tournament board
    block("herald_stand", "Herald's Stand", [[
        B((2, 0, 3), (14, 2, 14), OAK), B((2.5, 2, 3.5), (13.5, 11, 13.5), OAK), B((2, 3, 2.6), (14, 10, 3.5), MAD), B((2, 9, 2.5), (14, 10.5, 3.4), OCH),
        B((6, 5, 2.4), (10, 8, 2.7), OCH), B((2, 11, 2), (14, 12, 14), OAK), B((3, 12, 3), (13, 12.5, 10), "parchment"),
        B((4, 12.5, 11), (12, 14, 12.5), GLD), B((11, 12.5, 10.5), (13, 15, 13), GLD)]], shape=(2, 0, 2, 14, 12, 14))
    tally = []
    for i in range(6):
        c, r = i % 3, i // 3
        cell = [B((0, 0 if r else 3, 7), (16, 16, 8.5), f"arena_tally_{i}")]
        if r == 1:
            cell.append(B((0, 15, 6.5), (16, 16, 9), OAK))
        if r == 0:
            cell.append(B((0, 2, 6.5), (16, 3, 9), OAK))
            if c in (0, 2):
                cell.append(post(8, 9.5, 0, 16, 2, OAK))
        else:
            if c in (0, 2):
                cell.append(post(8, 9.5, 0, 15, 2, OAK))
        tally.append(cell)
    block("tally", "Tournament Board", tally[0:4], shape=(0, 0, 6, 16, 16, 10))
    block("tally_b", "Tournament Board Top", tally[4:6], shape=(0, 0, 6, 16, 16, 10))

    # ---- masts and banners
    def pennant(f, b):
        els = []
        for k in range(14):   # a swallow tail flying east from the mast, two colours in bands
            x = 9 + k
            y0, y1 = 6 + k * 0.12, 15 - k * 0.12
            if k > 10:
                mid = (y0 + y1) / 2
                els += [B((x, y0, 7.75), (x + 1, mid - 0.8, 8.25), f), B((x, mid + 0.8, 7.75), (x + 1, y1, 8.25), f)]
            else:
                els += [B((x, y0, 7.75), (x + 1, (y0 + y1) / 2, 8.25), b), B((x, (y0 + y1) / 2, 7.75), (x + 1, y1, 8.25), f)]
        return els
    pole = lambda y0, y1: post(8, 8, y0, y1, 2, "walnut")
    block("mast", "Arena Banner Mast", [
        [post(8, 8, 0, 3, 4, IRN), pole(3, 16)],
        [pole(0, 16)],
        [pole(0, 15), post(8, 8, 15, 16, 3, GLD)] + pennant(MAD, OCH),
        [pole(0, 15), post(8, 8, 15, 16, 3, GLD)] + pennant(NAV, GLD)], shape=(7, 0, 7, 9, 16, 9))
    block("banner", "Arena Banner", [
        [B((1, 0, 15), (15, 16, 15.6), f"arena_banner_{k}")] + ([B((0, 14, 14.6), (16, 15.5, 16), "walnut"), post(0.5, 15, 13.5, 16, 1.8, GLD), post(15.5, 15, 13.5, 16, 1.8, GLD)] if k == 3 else [])
        for k in range(4)], shape=(0, 0, 14, 16, 16, 16), collide=False)

    # ---- the booths: the bet taker's and the food stalls
    def counter(top):
        def make(left, right):
            x0, x1 = (0.5 if left else 0), (15.5 if right else 16)
            els = [B((x0, 0, 4), (x1, 13, 14), OAK), B((x0, 13, 3), (x1, 14, 15), OAK), B((x0, 9, 3.6), (x1, 11, 4), MAD), B((x0, 1, 3.6), (x1, 2, 4), IRN)]
            return els + top(left, right)
        return make

    def bet_top(left, right):
        if left and right:
            return [B((3, 14, 5), (9, 14.5, 10), "arena_slate"), B((10, 14, 6), (13, 15.5, 9), IRN), B((10.5, 15.5, 6.5), (12.5, 15.8, 8.5), GLD)]
        if left:
            return [B((3, 14, 5), (10, 14.4, 10), "arena_slate"), B((11, 14, 6), (13, 14.8, 8), GLD), B((11.5, 14.8, 6.5), (12.5, 15.4, 7.5), GLD)]
        if right:
            return [B((3, 14, 6), (12, 14.6, 8), "walnut")] + [B((4 + k * 2, 14.6, 6.3), (5 + k * 2, 16, 7.3), "pine") for k in range(4)]
        return [B((3, 14, 5), (9, 18, 11), IRN), B((3.5, 18, 5.5), (8.5, 18.5, 10.5), GLD), B((10, 14, 4.5), (14, 14.8, 10), "leather"), B((10.5, 14.8, 5), (13.5, 15.1, 9.5), "parchment")]
    block("bet_counter", "Bet Taker's Counter", run4(counter(bet_top)), shape=(0, 0, 3, 16, 14, 15))
    block("odds_board", "Odds Board", [[B((0 if k else 1, 2, 15), (15 if k else 16, 14, 16), f"arena_odds_{k}"), B((0 if k else 0.5, 1.5, 14.6), (16 if k else 16, 2.5, 16), OAK),
                                        B((0, 13.5, 14.6), (16, 14.5, 16), OAK)] for k in range(2)], shape=(0, 1, 14, 16, 15, 16), collide=False)

    def roof(left, right):
        x0, x1 = (0 if left else 0), 16
        els = [B((x0, 12, -1), (x1, 13, 19), "arena_stripe_v", rot=("x", -22.5, (8, 12.5, 8)))]
        els += [B((x0, 8.5, -0.6), (x1, 10.5, 0), "arena_stripe")]
        for k in range(4):
            els.append(B((k * 4 + 0.5, 7.5, -0.5), (k * 4 + 2.5, 8.5, 0), MAD))
        return els
    block("booth_roof", "Stall Roof", run4(roof), shape=(0, 9, 0, 16, 16, 16), collide=False)
    block("booth_post", "Stall Post", [
        [post(8, 8, 0, 2, 4, "stone"), post(8, 8, 2, 16, 2.4, OAK)],
        [post(8, 8, 0, 16, 2.4, OAK)],
        [post(8, 8, 0, 12, 2.4, OAK), post(8, 8, 12, 13, 3.4, OAK)]], shape=(6, 0, 6, 10, 16, 10))

    def food_top(left, right):
        if left and not right:
            els = [B((2, 14, 4), (14, 15, 12), IRN), B((3, 15, 5), (13, 15.6, 11), "arena_ember", shade=False)]
            els += [B((3.5 + k * 2.2, 15.6, 6), (4.9 + k * 2.2, 16.6, 10), "arena_sausage") for k in range(5)]
            return els
        if not left and not right:
            return [B((2 + k * 4.5, 14, 5), (5.5 + k * 4.5, 15.5, 9), "arena_pie") for k in range(3)] + [B((3, 14, 9.5), (13, 14.3, 13), OAK)]
        if right and not left:
            return [B((3, 14, 5), (9, 16, 11), "straw"), B((4, 16, 6), (8, 16.8, 10), "food"), B((11, 14, 6), (13.5, 18, 8.5), "stone")]
        return [B((3, 14, 5), (13, 15, 11), "food")]
    block("food_counter", "Food Stall Counter", run4(counter(food_top)), shape=(0, 0, 3, 16, 14, 15), light=0)
    notice = []
    for i in range(4):
        c, r = i % 2, i // 2
        cell = [B((0, 0 if r else 4, 7), (16, 16 if r else 16, 8), f"arena_notice_{i}")]
        if r == 1:
            cell += [B((0, 15, 6), (16, 17, 9.5), "shingle" if False else OAK)]
        if r == 0:
            cell.append(B((0, 3, 6.5), (16, 4, 8.5), OAK))
        cell.append(post(2 if c == 0 else 14, 8.8, 0, 16 if r == 0 else 15, 2, OAK))
        notice.append(cell)
    block("notice", "Tournament Notice", notice, shape=(0, 0, 6, 16, 16, 10))

    # ---- lights
    block("lantern", "Arena Lantern", [lantern_body(4) + [post(8, 8, 12, 16, 0.8, IRN)], [post(8, 8, 0, 16, 0.8, IRN)]], shape=(4, 4, 4, 12, 16, 12), light=14, collide=False)
    block("wall_lantern", "Arena Wall Lantern", [lantern_body(3) + [B((7, 12, 7), (9, 13, 16), IRN), B((6, 10, 15), (10, 15, 16), IRN), B((7.5, 11, 8), (8.5, 12, 9), IRN)]],
          shape=(4, 3, 4, 12, 15, 16), light=14, collide=False)

    block("brazier", "Arena Brazier", [[post(8, 8, 0, 1.5, 11, LIME), post(8, 8, 1.5, 3, 8, LIME), post(8, 8, 3, 9, 3.5, IRN), post(8, 8, 9, 10, 7, IRN),
                                         B((2.5, 10, 2.5), (13.5, 12.5, 13.5), IRN), B((3.5, 11.5, 3.5), (12.5, 12.6, 12.5), "arena_ember", shade=False),
                                         B((5, 12.6, 5), (11, 15, 11), GLOW, shade=False), B((6.5, 15, 6.5), (9.5, 16, 9.5), GLOW, shade=False)]],
          shape=(2.5, 0, 2.5, 13.5, 16, 13.5), light=15)

    # ---- rooms
    def bench(left, right):
        x0, x1 = (1 if left else 0), (15 if right else 16)
        els = [B((x0, 6, 4), (x1, 7.5, 12), OAK)]
        if left:
            els += [B((2, 0, 5), (3.5, 6, 11), OAK)]
        if right:
            els += [B((12.5, 0, 5), (14, 6, 11), OAK)]
        if not left and not right:
            els += [B((7, 0, 5), (9, 6, 11), OAK)]
        els.append(B((x0, 2, 7.2), (x1, 3, 8.8), OAK))
        return els
    block("bench", "Arena Bench", run4(bench), shape=(0, 0, 4, 16, 7.5, 12))
    block("cot", "Healer's Cot", [
        [post(2, 3, 0, 6, 2, OAK), post(2, 13, 0, 6, 2, OAK), B((1, 4, 2), (16, 6, 14), OAK), B((1.5, 6, 2.5), (16, 7, 13.5), LIN), B((2, 7, 4), (6, 9, 12), LIN), B((1, 4, 1.5), (2.5, 11, 14.5), OAK)],
        [post(14, 3, 0, 6, 2, OAK), post(14, 13, 0, 6, 2, OAK), B((0, 4, 2), (15, 6, 14), OAK), B((0, 6, 2.5), (14.5, 7, 13.5), LIN), B((0, 7, 2.2), (13, 7.6, 13.8), WOOL), B((13.5, 4, 1.5), (15, 8, 14.5), OAK)]], shape=(0, 0, 1.5, 16, 8, 14.5))
    block("rake", "Sand Rake", [[B((7.5, 0, 12), (8.5, 15, 13), OAK, rot=("x", 22.5, (8, 0, 12))), B((3, 0, 6.5), (13, 1.5, 8), OAK)]
                                + [B((3.5 + k * 2, -0.0, 6), (4.2 + k * 2, 0.8, 6.7), IRN) for k in range(5)]], shape=(3, 0, 6, 13, 15, 16), collide=False)
    block("sand_cart", "Sand Barrow", [[B((3, 3, 2), (13, 9, 12), OAK), B((3.5, 9, 2.5), (12.5, 10.5, 11.5), "arena_sand"), B((5, 10.5, 4), (11, 11.5, 10), "arena_sand"),
                                        B((7, 0, 0), (9, 5, 3), IRN), B((6.5, 1, 0.5), (9.5, 4, 2.5), "walnut"), B((3.5, 2, 12), (4.5, 6, 16), OAK), B((11.5, 2, 12), (12.5, 6, 16), OAK),
                                        post(4, 13, 0, 3, 1.2, OAK), post(12, 13, 0, 3, 1.2, OAK)]], shape=(3, 0, 0, 13, 11, 16))

    def lances(top):
        els = [B((1, 0, 9), (15, 2, 14), OAK)] if not top else [B((1, 10, 10.5), (15, 11.5, 13), OAK)]
        for k in range(4):
            x = 2.5 + k * 3.4
            els.append(post(x, 11.5, 0 if top else 2, 16 if not top else 15, 1.6 if top else 2.2, "arena_lance"))
            if top:
                els.append(post(x, 11.5, 15, 16, 1, IRN))
            else:
                els.append(post(x, 11.5, 6, 8, 3.4, "arena_lance"))   # the vamplate, a hand guard
        return els
    block("lance_rack", "Tournament Lance Rack", [lances(False), lances(True)], shape=(1, 0, 9, 15, 16, 14))
    block("shields", "Tournament Shields", [[B((4, 3, 15), (12, 13, 16), f"arena_shield_{k}"), B((5, 1.5, 15), (11, 3, 16), f"arena_shield_{k}"), B((7, 0.5, 15), (9, 1.5, 16), f"arena_shield_{k}"),
                                             B((7.5, 13, 15.5), (8.5, 15, 16), IRN)] for k in range(3)], shape=(4, 0, 15, 12, 15, 16), collide=False)
