"""The Order Hall's own pieces (docs/capital-plan.md): the hall where the city's folk give their orders to the guilds and
fetch the finished work. Market-style booths (posts with curved brackets, pent hoods with dagged madder-and-ochre valances,
painted guild signs standing on the hoods, spindled screens), order counters with books, slips, stamps and bells, clerks'
stools, the guilds' shields and long banners, the Great Order Board (five by three, both faces pinned with slips), the
pick-up counter, parcel shelves and stacks, the sealing desk with its glowing wax pot, ledger shelves, the master's desk
and chair, chairs and benches, the iron chandelier and lanterns, the courier's handcart, notice posts, pigeonholes,
satchels and mail sacks, the City's Order Seal (three by three), the roof's boards and rafters and its great curved
braces, the guild chamber's table, gallery rails, the great door leaf and an iron-bound chest.

Honey oak, black-tarred oak for the heavy timbers, black iron, gilt; cream paper and parchment, brown wrapping paper,
hemp twine, red sealing wax; madder, deep green and ochre cloth. No city blue. The guild marks are the Craft Streets'
(``castle_furniture_craft.MARKS``, signs ``craft_sign_{i}``): 0 smith, 1 cooper, 2 joiner, 3 weaver, 4 dyer,
5 chandler, 6 glassblower, 7 potter, 8 cobbler, 9 locksmith, 10 tanner, 11 guild.

Everything faces north (front to z = 0, back to z = 16; a wall piece has its back at z = 16). A run east-west has part 0
single, 1 west end, 2 middle, 3 east end. Pieces two or three cells high have part 0 at the bottom.

Pieces over several cells, cell (c, r) with column c from the model's west and row r from the bottom:
  board .. board_d   the Great Order Board, 5 x 3: i = r * 5 + c, block i // 4 (board, _b, _c, _d), part i % 4.
  seal .. seal_c     the City's Order Seal on a wall, 3 x 3: i = r * 3 + c, block i // 4 (seal, _b, _c), part i % 4.
  courier_cart       part 0 the box on its wheels; part 1 the handles and resting leg, in the cell IN FRONT of part 0
                     (toward the facing: placed facing f, part 1 is at part 0's position + f).
  brace              a quarter-circle arch brace over a 2 x 2 square, its circle's centre at (z -16, y 0) of part 0's
                     cell: part 0 the back-bottom cell (foot against the wall post at z 16), part 1 the back-top cell
                     above it, part 2 the front-top cell (in front, -z, of part 1, under the tie beam); the front-bottom
                     cell stays empty.
  booth_sign         stands on a booth_canopy in the cell below: its feet reach 3 texels down onto the hood's slope.
  roof_boards        a 45 degree board plane from the cell's bottom-front edge (y 0, z 0) to its top-back edge (y 16,
                     z 16): cells set diagonally (each one up and one back) make one ceiling; rafters hang on the room
                     side (below, in front)."""
import math
import random

from PIL import Image

from castle_furniture_arcane import _cloth, _tex
from castle_furniture_craft import MARKS
from castle_furniture_hall import flat
from castle_furniture_keep import split

NS, WE, UD = ("north", "south"), ("west", "east"), ("up", "down")
SIDES = NS + WE
MADDER, GREEN, OCHRE, BLACK = (150, 42, 34), (40, 84, 50), (204, 150, 56), (36, 30, 26)
GILT, GILT_D, CREAM = (228, 186, 80), (150, 108, 40), (234, 224, 196)
FIELDS = ("madder", "green", "ochre", "black")


# ---------------------------------------------------------------- textures

def _wood(base, dark, light, boards=4):
    def fn(x, y, r):
        bh = 16 // boards
        if y % bh == bh - 1:
            return dark
        k = y // bh
        g = math.sin(x * 0.55 + k * 2.3 + (y % bh) * 0.9) + math.sin(x * 0.21 - k * 1.7 + y * 0.4)
        return light if g > 1.25 else tuple((a + b) // 2 for a, b in zip(base, dark)) if g < -1.2 else base
    return fn


def _metal(base, dark, light):
    def fn(x, y, r):
        t = math.sin(x * 0.7 + y * 0.3) + math.sin(y * 0.9 - x * 0.2)
        return light if t > 1.3 else dark if t < -1.2 else base
    return fn


def _paper(x, y, r):
    """Cream paper written over: faint brown lines of a clerk's hand."""
    if y % 3 == 1 and 1 <= x <= 14 and (x * 7 + y * 5) % 6:
        return (164, 140, 112)
    return (236, 226, 198) if (x + y) % 7 else (226, 214, 184)


def _plain(c, d):
    def fn(x, y, r):
        return d if (x * 3 + y * 5) % 11 == 0 else c
    return fn


def _brown(x, y, r):
    """Brown wrapping paper, a crease or two across it."""
    if (x + y) % 9 == 0 or (x - 2 * y) % 13 == 0:
        return (136, 96, 58)
    return (166, 122, 76) if (x * 5 + y) % 7 else (178, 134, 86)


def _twine(x, y, r):
    return (204, 176, 118) if (x + y) % 3 else (150, 122, 76)


def _wax(x, y, r):
    t = math.sin(x * 0.9 + y * 0.5) + math.sin(y * 1.1 - x * 0.4)
    return (214, 70, 56) if t > 1.2 else (124, 22, 22) if t < -1.2 else (176, 36, 32)


def _cork(x, y, r):
    k = r.random()
    return (200, 152, 100) if k < 0.15 else (132, 92, 56) if k > 0.85 else (168, 124, 80)


def _shingle(x, y, r):
    """Courses of oak shingles, four rows to a block, the joints staggered, each lower edge lit."""
    if y % 4 == 3:
        return (62, 44, 30)
    if (x + (y // 4 % 2) * 2) % 4 == 0:
        return (78, 56, 38)
    return (132, 98, 64) if y % 4 == 2 else (110, 80, 52)


def _glass(x, y, r):
    if x in (0, 15) or y in (0, 15):
        return (120, 92, 50)
    return (255, 238, 196) if x in (3, 4) and 2 < y < 13 else (240, 210, 150)


def _glow(x, y, r):
    t = math.sin(x * 1.3 + y * 0.7) + math.sin(y * 1.6 - x * 0.9)
    return (255, 226, 140) if t > 1.0 else (236, 108, 44) if t < -0.8 else (255, 166, 70)


def _ledgers(x, y, r):
    """Tall order books on end: madder, green and brown cloth, a gilt band at head and foot, a paper label."""
    col = ((122, 36, 30), (40, 74, 48), (96, 60, 36), (70, 44, 30), (150, 50, 38))[(x // 3 + x // 7) % 5]
    if x % 3 == 2:
        return (28, 20, 14)
    if y in (1, 14):
        return GILT
    if 4 <= y <= 7 and x % 3 == 0:
        return (230, 218, 186)
    return col


def _rush(x, y, r):
    k = (x // 2 + y // 2) % 2
    if (x + y) % 2 == 0:
        return (206, 180, 110) if k else (176, 148, 84)
    return (150, 124, 66) if k else (190, 164, 98)


def _canvas(x, y, r):
    if (x * 5 + y * 3) % 17 == 0:
        return (140, 122, 86)
    return (180, 160, 118) if (x + y) % 2 else (170, 150, 108)


def _paint(c):
    def fn(x, y, r):
        t = math.sin(x * 0.4 + y * 1.3)
        return tuple(min(255, v + 10) for v in c) if t > 0.9 else tuple(int(v * 0.9) for v in c) if t < -0.9 else c
    return fn


def _emblem(x, y, r):
    """The Order Hall's emblem for the board's header (drawn for the rows 3..12 used on an 8 x 5 panel): a deep green field
    in a gilt line, an open ledger in the middle, a red wax seal on its foot."""
    if y < 3 or y > 12:
        return GREEN
    if x in (0, 15) or y in (3, 12):
        return GILT
    if math.hypot(x - 7.5, y - 10.4) < 1.7:
        return (196, 40, 32) if math.hypot(x - 7.5, y - 10.4) < 1.0 else (140, 24, 22)
    if 2 <= x <= 13 and 5 <= y <= 10 - (abs(x - 7.5) > 4.5):
        if x in (7, 8):
            return (120, 90, 60)
        if y in (6, 8) and x not in (2, 13):
            return (150, 126, 96)
        return (238, 228, 200)
    if 2 <= x <= 13 and y == 11 - 1 * (abs(x - 7.5) > 4.5) - 1:
        return (110, 70, 40)
    return GREEN if (x + y) % 6 else (48, 94, 58)


def _mark(i):
    """A guild's mark on its own (the rest cut away) with a gilt line round it, for a shield's field."""
    m = MARKS[i]

    def at(x, y):
        c = m(x - 7.5, 7.5 - y) if 0 <= x < 16 and 0 <= y < 16 else None
        if c and c[2] > c[0]:   # the craft marks' iron grey, warmed
            c = (c[0] + 8, c[1] + 2, c[0])
        return c

    def fn(x, y, r):
        c = at(x, y)
        if c:
            return c
        if any(at(x + dx, y + dy) for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
            return GILT
        return None
    return fn


# the banner's device, 8 x 12 over x 4..11 from y 26 down: two keys crossed (bits at the head, bows at the foot) and a quill
DEVICE = ("d..qq..d",
          "gd.qq.dg",
          ".g.qq.g.",
          "..gqqg..",
          "...gg...",
          "..gqqg..",
          ".g..q.g.",
          "ggg.qggg",
          "g.g.qg.g",
          "ggg.qggg",
          "....q...",
          "....d...")


def _banner(field, border):
    """A guild banner 16 x 32 (row 31 - y), the cloth over x 3..12: a border, the cross-keys and quill in gilt, the foot
    cut to a swallowtail."""
    def tail(x):
        return 3 + 4 * max(0.0, 1 - abs(x + 0.5 - 8) / 2.5)

    def fn(x, row, r):
        y = 31 - row
        if not 3 <= x <= 12 or y >= 30 or y < tail(x) - 0.5:
            return field
        if x in (3, 12) or y < tail(x) + 1.0 or y in (28, 29):
            return border
        r, c = 26 - y, x - 4
        if 0 <= r < len(DEVICE) and 0 <= c < 8:
            k = DEVICE[r][c]
            if k != ".":
                return {"g": GILT, "d": GILT_D, "q": (250, 232, 160)}[k]
        return field
    return fn


def _textures(mats):
    t = {"order_black": _tex(_wood((48, 36, 28), (22, 16, 12), (70, 52, 38)), 4001, 3),
         "order_iron": _tex(_metal((46, 44, 42), (24, 23, 22), (92, 88, 82)), 4002, 3),
         "order_paper": _tex(_paper, 4003, 2), "order_cream": _tex(_plain((238, 228, 202), (224, 212, 184)), 4004, 3),
         "order_brown": _tex(_brown, 4005, 3), "order_twine": _tex(_twine, 4006, 3), "order_wax": _tex(_wax, 4007, 2),
         "order_madder": _tex(_cloth(MADDER, (104, 26, 22), (186, 72, 58)), 4008, 3),
         "order_green": _tex(_cloth(GREEN, (26, 58, 34), (66, 114, 74)), 4009, 3),
         "order_ochre": _tex(_cloth(OCHRE, (160, 110, 36), (232, 186, 96)), 4010, 3),
         "order_cork": _tex(_cork, 4011, 2), "order_shingle": _tex(_shingle, 4012, 4), "order_glass": _tex(_glass, 4013, 2),
         "order_glow": _tex(_glow, 4014, 5), "order_ledgers": _tex(_ledgers, 4015, 2), "order_rush": _tex(_rush, 4016, 3),
         "order_canvas": _tex(_canvas, 4017, 4), "order_leather_green": _tex(_cloth((44, 80, 52), (28, 54, 34), (66, 106, 72)), 4018, 3),
         "order_emblem": _tex(_emblem, 4019, 2), "order_coal": _tex(lambda x, y, r: (44, 34, 30) if r.random() < 0.3 else (220, 90, 34) if r.random() < 0.5 else (255, 170, 70), 4020, 4)}
    t["order_black_v"] = t["order_black"].transpose(Image.ROTATE_90)
    t["order_oak_v"] = mats["oak"].transpose(Image.ROTATE_90)
    for name, c in zip(FIELDS, (MADDER, GREEN, OCHRE, BLACK)):
        t[f"order_paint_{name}"] = _tex(_paint(c), 4030 + len(t), 2)
    for i in range(12):
        t[f"order_mark_{i}"] = _tex(_mark(i), 4050 + i, 1)
    for key, field in (("m", MADDER), ("g", GREEN)):
        img = _tex(_banner(field, OCHRE), 4070, 2, (16, 32))
        t[f"order_banner_{key}_hi"], t[f"order_banner_{key}_lo"] = img.crop((0, 0, 16, 16)), img.crop((0, 16, 16, 32))
    return t


# ---------------------------------------------------------------- the pieces

def register(F):
    F.mats.update(_textures(F.mats))
    OAK, OAKV, BLK, BLKV, IRN, GLD = "oak", "order_oak_v", "order_black", "order_black_v", "order_iron", "gold"
    PAP, CRM, BRN, TWN, WAX, MAD, GRN, OCH = "order_paper", "order_cream", "order_brown", "order_twine", "order_wax", "order_madder", "order_green", "order_ochre"
    INK, GLS, STONE, LEA = "soot", "order_glass", "stone", "leather"
    B = F.box

    def block(bid, name, parts, **kw):
        F.block("castle_order_" + bid, name, [flat(p) for p in parts], **kw)

    def sq(y0, y1, r, mat, cx=8, cz=8, **kw):
        return B((cx - r, y0, cz - r), (cx + r, y1, cz + r), mat, **kw)

    def rnd(y0, y1, r, mat, cx=8, cz=8, **kw):
        a = r * 0.82
        return [sq(y0, y1, a, mat, cx, cz, **kw), sq(y0, y1, a, mat, cx, cz, rot=("y", 45, (cx, y0, cz)), **kw)]

    def turned(profile, mat, cx=8, cz=8):
        return [rnd(y0, y1, r, mat, cx, cz) for y0, y1, r in profile]

    def run4(make, **kw):
        return [make(True, True, **kw), make(True, False, **kw), make(False, False, **kw), make(False, True, **kw)]

    def ends(left, right):
        return (0.5 if left else 0), (15.5 if right else 16)

    def disc_x(cx, cy, z0, z1, r, mat):
        """A round in the x-y plane."""
        a = r * 0.82
        return [B((cx - a, cy - a, z0), (cx + a, cy + a, z1), mat), B((cx - a, cy - a, z0), (cx + a, cy + a, z1), mat, rot=("z", 45, (cx, cy, z0)))]

    def tangent_spec(cx, cy, cz, length, w, h, ang, plane="xz"):
        """(lo, hi, rot) of a short straight piece centred at the point, along the direction ang (degrees, snapped to 22.5)
        in the plane: xz (lying, from +x toward +z) or xy (upright, from +x toward +y)."""
        a = round((((ang + 90) % 180) - 90) / 22.5) * 22.5   # -90..90
        if abs(a) > 45:   # along the other axis
            b = a - 90 if a > 0 else a + 90
            if plane == "xz":
                lo, hi, rot = (cx - w / 2, cy - h / 2, cz - length / 2), (cx + w / 2, cy + h / 2, cz + length / 2), ("y", -b)
            else:
                lo, hi, rot = (cx - w / 2, cy - length / 2, cz - h / 2), (cx + w / 2, cy + length / 2, cz + h / 2), ("z", b)
        elif plane == "xz":   # along x turned about y: (1, 0) goes to (cos t, -sin t)
            lo, hi, rot = (cx - length / 2, cy - h / 2, cz - w / 2), (cx + length / 2, cy + h / 2, cz + w / 2), ("y", -a)
        else:   # along x turned about z: (1, 0) goes to (cos t, sin t)
            lo, hi, rot = (cx - length / 2, cy - w / 2, cz - h / 2), (cx + length / 2, cy + w / 2, cz + h / 2), ("z", a)
        return lo, hi, ((rot[0], rot[1] + 0.0, (cx, cy, cz)) if rot[1] else None)

    def tangent_box(cx, cy, cz, length, w, h, ang, mat, plane="xz"):
        lo, hi, rot = tangent_spec(cx, cy, cz, length, w, h, ang, plane)
        return B(lo, hi, mat, rot=rot)

    def ring16(cx, cy, cz, r, w, h, mat, plane="xz", n=16):
        L = 2 * r * math.tan(math.pi / n) + 0.15
        out = []
        for k in range(n):
            phi = k * 360 / n
            p, q = r * math.cos(math.radians(phi)), r * math.sin(math.radians(phi))
            if plane == "xz":
                out.append(tangent_box(cx + p, cy, cz + q, L, w, h, phi + 90, mat))
            else:
                out.append(tangent_box(cx + p, cy + q, cz, L, w, h, phi + 90, mat, "xy"))
        return out

    # ---- small things on tables and shelves
    def book(cx, cz, y, cover=LEA, w=3.4, d=2.4):
        """An open book: the cover, the pages bowing up from the gutter in half-texel slices."""
        els = [B((cx - w, y, cz - d), (cx + w, y + 0.4, cz + d), cover)]
        n = int((w - 0.3) / 0.5)
        for side in (-1, 1):
            for k in range(n):
                x = cx + side * (0.15 + k * 0.5)
                hgt = 0.35 + 0.55 * math.sin(math.pi * (k + 0.5) / n) ** 0.7
                lo, hi = (x, x + 0.5) if side > 0 else (x - 0.5, x)
                els.append(B((lo, y + 0.4, cz - d + 0.25), (hi, y + 0.4 + hgt, cz + d - 0.25), PAP))
        return els + [B((cx - 0.15, y + 0.4, cz - d + 0.3), (cx + 0.15, y + 0.6, cz + d - 0.3), "order_ledgers")]

    def quill(cx, cz, y, lean=-22.5, h=5.4):
        o = (cx, y, cz)
        return [B((cx - 0.1, y, cz - 0.1), (cx + 0.1, y + h, cz + 0.1), CRM, rot=("z", lean, o)),
                B((cx - 0.7, y + h * 0.45, cz - 0.06), (cx + 0.12, y + h + 0.2, cz + 0.06), "linen", rot=("z", lean, o))]

    def inkwell(cx, cz, y, quills=1):
        els = [rnd(y, y + 1.0, 0.95, IRN, cx, cz), sq(y + 1.0, y + 1.3, 0.55, IRN, cx, cz), sq(y + 1.29, y + 1.31, 0.4, INK, cx, cz, faces=("up",))]
        if quills:
            els += quill(cx, cz, y + 0.6)
        if quills > 1:
            els += quill(cx + 0.2, cz + 0.2, y + 0.6, 22.5, 5.0)
        return els

    def pile(cx, cz, y, n, w=1.7, d=2.2, seed=0, top=PAP):
        rng = random.Random(seed)
        els = []
        for k in range(n):
            jx, jz = rng.uniform(-0.4, 0.4), rng.uniform(-0.4, 0.4)
            els.append(B((cx - w + jx, y + k * 0.25, cz - d + jz), (cx + w + jx, y + (k + 1) * 0.25, cz + d + jz), top if k == n - 1 else CRM))
        return els

    def stamp(cx, cz, y):
        return [B((cx - 1.0, y, cz - 0.8), (cx + 1.0, y + 0.3, cz + 0.8), GLD), B((cx - 0.9, y + 0.3, cz - 0.7), (cx + 0.9, y + 1.2, cz + 0.7), OAK),
                turned(((y + 1.2, y + 1.8, 0.45), (y + 1.8, y + 3.0, 0.3), (y + 3.0, y + 4.0, 0.62)), OAK, cx, cz)]

    def inkpad(cx, cz, y):
        return [B((cx - 1.5, y, cz - 1.1), (cx + 1.5, y + 0.5, cz + 1.1), IRN), B((cx - 1.2, y + 0.5, cz - 0.8), (cx + 1.2, y + 0.55, cz + 0.8), "order_paint_madder", faces=("up",))]

    def bell(cx, cz, y):
        return [turned(((y, y + 0.4, 1.5), (y + 0.4, y + 1.4, 1.2), (y + 1.4, y + 2.2, 0.85), (y + 2.2, y + 2.6, 0.5)), GLD, cx, cz),
                rnd(y + 2.6, y + 4.6, 0.32, BLK, cx, cz), rnd(y + 4.6, y + 5.4, 0.6, BLK, cx, cz)]

    def seal_blob(x, y, z, r=0.6, face="up"):
        if face == "up":
            return B((x - r, y, z - r), (x + r, y + 0.3, z + r), WAX)
        return B((x - r, y - r, z - 0.3), (x + r, y + r, z), WAX)   # on a north face at z

    def parcel(x0, y0, z0, x1, y1, z1, mat=BRN, twine=2, sealed=False, tag=False):
        """A wrapped parcel: twine round it both ways and knotted on top, a wax seal, a paper tag on the front."""
        cx, cz = (x0 + x1) / 2, (z0 + z1) / 2
        els = [B((x0, y0, z0), (x1, y1, z1), mat)]
        if twine:
            els.append(B((x0 - 0.06, y0, cz - 0.15), (x1 + 0.06, y1 + 0.06, cz + 0.15), TWN))
        if twine > 1:
            els += [B((cx - 0.15, y0, z0 - 0.06), (cx + 0.15, y1 + 0.09, z1 + 0.06), TWN), B((cx - 0.4, y1, cz - 0.4), (cx + 0.4, y1 + 0.4, cz + 0.4), TWN)]
        if sealed:
            els.append(seal_blob(cx + (x1 - x0) * 0.25, y1 + 0.05, cz + (z1 - z0) * 0.22, 0.55))
        if tag:
            els += [B((x0 + 0.6, y1 - 2.6, z0 - 0.1), (x0 + 2.2, y1 - 1.2, z0), CRM), B((x0 + 1.3, y1 - 1.2, z0 - 0.1), (x0 + 1.5, y1, z0), TWN)]
        return els

    def candle(cx, cz, y, h=4):
        return [sq(y, y + 0.5, 1.0, GLD, cx, cz), sq(y + 0.5, y + h, 0.5, "wax", cx, cz), B((cx - 0.08, y + h, cz - 0.08), (cx + 0.08, y + h + 0.5, cz + 0.08), INK)]

    def legs(x0, x1, z0, z1, h, mat=OAKV, t=1.4):
        return [B((x, 0, z), (x + t, h, z + t), mat) for x in (x0, x1 - t) for z in (z0, z1 - t)]

    def split2(els):
        """A piece drawn two cells high as its parts; unturned boxes over y 16 are cut there first."""
        out = []
        for e in flat(els):
            if "rotation" not in e and e["from"][1] < 16 < e["to"][1]:
                mat = next(iter(e["faces"].values()))["texture"][1:]
                faces = tuple(e["faces"])
                for a, b in ((e["from"][1], 16), (16, e["to"][1])):
                    out.append(B((e["from"][0], a, e["from"][2]), (e["to"][0], b, e["to"][2]), mat, faces=faces, shade=e.get("shade", True)))
            else:
                out.append(e)
        return split(out, 1)

    def canvas(w, h, draw):
        """A piece w x h cells drawn whole; each box lands in the cell its middle lies in. Unturned boxes (and boxes turned
        about x, along x) are cut at the cell lines first, so a long rail is shared out."""
        cells = [[] for _ in range(w * h)]

        def put(lo, hi, mat, rot=None, **kw):
            c = max(0, min(w - 1, int(((lo[0] + hi[0]) / 2) // 16)))
            r = max(0, min(h - 1, int(((lo[1] + hi[1]) / 2) // 16)))
            sh = lambda p: (p[0] - 16 * c, p[1] - 16 * r, p[2])
            cells[r * w + c].append(B(sh(lo), sh(hi), mat, rot=(rot[0], rot[1], sh(rot[2])) if rot else None, **kw))

        def P(lo, hi, mat, rot=None, **kw):
            xs = [lo[0]] + [16 * k for k in range(1, w) if lo[0] < 16 * k < hi[0]] + [hi[0]] if rot is None or rot[0] == "x" else [lo[0], hi[0]]
            ys = [lo[1]] + [16 * k for k in range(1, h) if lo[1] < 16 * k < hi[1]] + [hi[1]] if rot is None else [lo[1], hi[1]]
            for xa, xb in zip(xs, xs[1:]):
                for ya, yb in zip(ys, ys[1:]):
                    if xb - xa > 1e-6 and yb - ya > 1e-6:
                        put((xa, ya, lo[2]), (xb, yb, hi[2]), mat, rot, **kw)
        draw(P)
        return cells

    # ================================================================ the booths
    # ---- the booth post: a stone-shod foot, the shaft, the head with two curved brackets out east and west under a beam
    def bracket(side):
        """A knee bracket in half-texel slices: thick at the post, its underside a quarter circle, thin under the beam's end."""
        els = []
        for k in range(10):
            d = k * 0.5
            x = 9.5 + d if side > 0 else 6.5 - d - 0.5
            yb = 6.5 + math.sqrt(max(0.0, 25 - (5 - d - 0.25) ** 2))
            els.append(B((x, yb, 7.1), (x + 0.5, 13, 8.9), OAKV))
        return els
    post = lambda y0, y1: [B((6.5, y0, 6.5), (9.5, y1, 9.5), OAKV)]
    foot = [sq(0, 2.2, 3.1, STONE), sq(2.2, 2.8, 2.5, STONE), post(2.8, 16), B((6.3, 2.8, 6.3), (9.7, 3.4, 9.7), IRN)]
    head = [post(0, 13), bracket(1), bracket(-1), B((0.5, 13, 6.2), (15.5, 16, 9.8), OAK), B((0.5, 12.6, 6.6), (1.5, 13, 9.4), OAK), B((14.5, 12.6, 6.6), (15.5, 13, 9.4), OAK)]
    block("booth_post", "Booth Post", [foot, post(0, 16), head], shape=(6.5, 0, 6.5, 9.5, 16, 9.5))

    # ---- the booth's pent hood: planks falling to the front on rafters, over a beam at the back, a dagged valance
    def canopy(left, right):
        tilt = ("x", -22.5, (8, 15.5, 14))
        x0, x1 = (0.3 if left else 0), (15.7 if right else 16)
        els = [B((x0, 14.5, -5.5), (x1, 15.5, 14.6), OAKV, rot=tilt), B((0, 11.6, 13), (16, 14.6, 16), BLK)]
        els += [B((x, 12.8, -4.6), (x + 1.4, 14.5, 14.0), OAK, rot=tilt) for x in (2.6, 12.0)]
        els += [B((0, 6.6, -4.3), (16, 8.2, -3.5), OAK)]   # the fascia under the hood's front edge
        els.append(B((0, 5.4, -4.6), (16, 7.6, -4.3), MAD))   # the valance: a madder band, then dags of madder and ochre in turn
        for k in range(8):
            mat = OCH if k % 2 == 0 else MAD
            for j in range(4):   # each dag a tongue 2 wide, its foot a half circle
                u = (j + 0.5) * 0.5 - 1
                yb = 3.6 - math.sqrt(max(0.0, 1 - u * u)) * 1.2
                els.append(B((k * 2 + j * 0.5, yb, -4.56 + (k % 2) * 0.06), (k * 2 + j * 0.5 + 0.5, 5.4, -4.34 + (k % 2) * 0.06), mat))
        els.append(B((0, 7.0, -4.75), (16, 7.6, -4.6), OCH))   # a binding along its head
        for at, on in ((0.3, left), (14.9, right)):
            if on:   # the end board under the hood, along the slope
                els += [B((at, 11.8, -5.0), (at + 0.8, 14.5, 14.6), OAK, rot=tilt)]
        return els
    block("booth_canopy", "Booth Canopy", run4(canopy), shape=(0, 4, -4, 16, 16, 16), collide=False)

    # ---- the painted guild sign standing on the hood: a moulded frame, a little gable, two feet
    def sign(i):
        tex = f"craft_sign_{i}"
        els = [B((2, 2.6, 7.6), (14, 12.6, 8.4), OAK, faces=WE + UD), B((2, 2.6, 7.6), (14, 12.6, 7.6), tex, faces=("north",), uv={"north": (0, 0, 16, 16)}),
               B((2, 2.6, 8.4), (14, 12.6, 8.4), tex, faces=("south",), uv={"south": (0, 0, 16, 16)}),
               B((1.3, 1.9, 7.2), (14.7, 2.6, 8.8), OAK), B((1.3, 12.6, 7.2), (14.7, 13.3, 8.8), OAK), B((1.3, 2.6, 7.2), (2.0, 12.6, 8.8), OAKV), B((14, 2.6, 7.2), (14.7, 12.6, 8.8), OAKV),
               B((3, -2.8, 7.3), (4.2, 1.9, 8.7), OAKV), B((11.8, -2.8, 7.3), (13, 1.9, 8.7), OAKV)]
        for x in (2.4, 11.2):   # the feet's soles lie on the hood's slope (its top at y 13 of the cell below, at z 8)
            els.append(B((x, -3.0, 5.6), (x + 2.4, -2.4, 10.4), OAK, rot=("x", -22.5, (x + 1.2, -3.0, 8))))
        apex = (8, 16, 8)
        els += [B((0.8, 15.2, 6.9), (8.1, 16, 9.1), OAK, rot=("z", 22.5, apex)), B((7.9, 15.2, 6.9), (15.2, 16, 9.1), OAK, rot=("z", -22.5, apex))]
        for k in range(26):   # the gable's field, under the boards
            x = 1.5 + k * 0.5
            top = 15.2 - abs(x + 0.25 - 8) * 0.414 - 0.1
            if top > 13.3:
                els.append(B((x, 13.3, 7.6), (x + 0.5, top, 8.4), "order_paint_green"))
        els += [sq(15.6, 16.4, 0.55, GLD, 8, 8)]
        return els
    for suffix, rng_i, names in (("", range(0, 4), "Smith, Cooper, Joiner, Weaver"), ("_b", range(4, 8), "Dyer, Chandler, Glassblower, Potter"),
                                 ("_c", range(8, 12), "Cobbler, Locksmith, Tanner, Guild")):
        block("booth_sign" + suffix, f"Booth Sign ({names})", [sign(i) for i in rng_i], shape=(1.3, 0, 6.2, 14.7, 16, 9.8), collide=False)

    # ---- the booth's screen: a framed plank panel below, turned spindles under a rail above
    def spindle(cx):
        return turned(((0, 0.8, 0.75), (0.8, 2.5, 0.5), (2.5, 3.4, 0.7), (3.4, 9.6, 0.42), (9.6, 10.5, 0.7), (10.5, 12.5, 0.5), (12.5, 13.6, 0.75)), OAK, cx, 8)
    lower = [B((0, 0, 7), (1.2, 16, 9), OAKV), B((14.8, 0, 7), (16, 16, 9), OAKV), B((1.2, 0, 7.1), (14.8, 2, 8.9), OAK), B((1.2, 13.4, 7.1), (14.8, 16, 8.9), OAK),
             B((7.4, 2, 7.2), (8.6, 13.4, 8.8), OAKV), B((1.2, 2, 7.7), (14.8, 13.4, 8.3), OAKV)]
    for a in (1.2, 8.6):   # a bead round each field
        lower += [B((a + 0.6, 2.6, 7.5), (a + 5.6, 3.0, 8.5), OAK), B((a + 0.6, 12.4, 7.5), (a + 5.6, 12.8, 8.5), OAK)]
    upper = [B((0, 0, 7), (1.2, 16, 9), OAKV), B((14.8, 0, 7), (16, 16, 9), OAKV), B((1.2, 13.6, 7.1), (14.8, 15.4, 8.9), OAK), B((0, 15.4, 6.7), (16, 16, 9.3), OAK)]
    upper += [spindle(x) for x in (2.6, 4.8, 7.0, 9.0, 11.2, 13.4)]
    block("booth_screen", "Booth Screen", [lower, upper], shape=(0, 0, 7, 16, 16, 9))

    # ================================================================ the counters
    def order_counter(left, right):
        x0, x1 = ends(left, right)
        els = [B((x0, 0, 0.8), (x1, 1.6, 2.8), OAK), B((x0, 1.6, 1.4), (x1, 12.6, 2.8), OAK), B((x0, 12.6, 0.9), (x1, 13.4, 2.8), OAK),
               B((x0 - (0.3 if left else 0), 13.4, 0), (x1 + (0.3 if right else 0), 15, 15.6), OAK), B((x0, 0, 2.8), (x1, 1, 15.4), OAK),
               B((x0, 6.6, 11.2), (x1, 7.4, 15.4), OAK), B((x0, 0, 14.4), (x1, 1.6, 15.4), OAK)]
        for a in (1.4, 9.0):   # raised panels
            els += [B((a, 3.2, 1.1), (a + 5.6, 11.4, 1.4), OAKV), B((a + 0.8, 4.0, 0.9), (a + 4.8, 10.6, 1.1), OAK)]
        if not left:
            els.append(B((-0.2, 1.6, 1.0), (0.2, 12.6, 1.4), OAKV))
        for at, on in ((0.5, left), (14.0, right)):
            if on:
                els.append(B((at, 0, 0.8), (at + 1.5, 13.4, 15.4), OAKV))
        if not (left or right) or not left:
            els.append(B((7.4, 1, 14.4), (8.6, 13.4, 15.4), OAKV))   # a back upright carries the shelf and the top
        els += pile(4, 13.2, 7.4, 4, 1.6, 1.6, 11) + pile(11, 13.4, 7.4, 6, 1.7, 1.5, 12, CRM)   # slips on the clerks' shelf
        y = 15
        if left and right:
            els += book(6, 8, y, w=3.2) + stamp(12.4, 6, y) + inkpad(12.4, 10, y)
        elif left:
            els += book(7, 8, y, w=3.4) + inkwell(12.6, 6, y)
        elif right:
            els += bell(4.6, 6, y) + [B((8.6, y, 6.4), (14, y + 2, 11), OAK), B((9, y + 1.9, 6.8), (11, y + 2.0, 10.6), MAD, faces=("up",)),
                                      B((11, y + 1.9, 6.8), (13.6, y + 2.0, 10.6), GRN, faces=("up",)), B((8.6, y + 2, 10.8), (14, y + 6, 11.2), OAK, rot=("x", 22.5, (11, y + 2, 11)))]
        else:
            els += pile(5, 7.4, y, 5, seed=13) + pile(9.2, 9.0, y, 3, seed=14, top=CRM) + stamp(13, 6, y) + inkpad(13, 10, y) + [seal_blob(5.6, y + 1.25, 8.6, 0.5)]
        return els
    block("counter", "Order Counter", run4(order_counter), shape=(0, 0, 0, 16, 15, 16))

    # ---- the clerk's tall stool: a round seat, four splayed legs, a foot ring
    stool = [rnd(10, 11, 3.6, OAK), rnd(9.4, 10, 2.8, OAK)]
    for d, axis, ang in ((-1, "x", 22.5), (1, "x", -22.5), (-1, "z", -22.5), (1, "z", 22.5)):
        if axis == "x":
            cz = 8 + d * 2.3
            stool.append(B((7.4, -0.8, cz - 0.6), (8.6, 9.6, cz + 0.6), OAKV, rot=("x", ang, (8, 9.6, cz))))
        else:
            cx = 8 + d * 2.3
            stool.append(B((cx - 0.6, -0.8, 7.4), (cx + 0.6, 9.6, 8.6), OAKV, rot=("z", ang, (cx, 9.6, 8))))
    rr = 2.3 + (9.6 - 3.6) * math.tan(math.radians(22.5))
    for (ax, az), (bx, bz) in zip(((0, -1), (1, 0), (0, 1), (-1, 0)), ((1, 0), (0, 1), (-1, 0), (0, -1))):
        p, q = (8 + ax * rr, 8 + az * rr), (8 + bx * rr, 8 + bz * rr)
        L = math.hypot(q[0] - p[0], q[1] - p[1]) + 0.6
        ang = 45 if (q[0] - p[0]) * (q[1] - p[1]) > 0 else -45
        stool.append(tangent_box((p[0] + q[0]) / 2, 3.6, (p[1] + q[1]) / 2, L, 0.6, 0.6, ang, OAK))
    block("stool", "Clerk's Stool", [stool], shape=(3, 0, 3, 13, 11, 13))

    # ================================================================ the guilds on the walls
    # ---- the heater shield on its carved backboard: field, gilt rim, the trade's mark
    def heater(out):
        """(x0, x1, ybottom) half-texel columns of a heater shield 10 wide, 12 high (grown by out)."""
        cols = []
        a, rr, half = 2.4, 7.4 + out, 5 + out
        n = int(round(2 * half / 0.5))
        for k in range(n):
            x = 8 - half + k * 0.5
            dx = abs(x + 0.25 - 8)
            yb = 9 - math.sqrt(max(0.0, rr * rr - (dx + a) ** 2))
            cols.append((x, x + 0.5, yb))
        return cols

    def shield(i):
        field = f"order_paint_{FIELDS[i % 4]}"
        els = [B((1.6, 1.0, 15.2), (14.4, 13.4, 16), OAK)]
        for k in range(26):   # the backboard's arched head
            x = 1.6 + k * 0.5
            els.append(B((x, 13.4, 15.2), (x + 0.5, 13.4 + 2.2 * math.sqrt(max(0.0, 1 - ((x + 0.25 - 8) / 6.4) ** 2)), 16), OAK))
        els += [B((1.2, 0.6, 14.8), (14.8, 1.4, 16), OAK), B((1.2, 1.4, 14.9), (2.0, 13.0, 15.2), OAKV), B((14.0, 1.4, 14.9), (14.8, 13.0, 15.2), OAKV),
                disc_x(2.4, 1.6, 14.6, 15.0, 1.0, OAK), disc_x(13.6, 1.6, 14.6, 15.0, 1.0, OAK)]
        for x0, x1, yb in heater(0.7):
            els.append(B((x0, yb + 1.2, 13.6), (x1, 14.9, 14.8), GLD))
        for x0, x1, yb in heater(0):
            els.append(B((x0, yb + 1.9, 13.35), (x1, 14.2, 13.6), field))
        els.append(B((4.2, 5.6, 13.3), (11.8, 13.2, 13.3), f"order_mark_{i}", faces=("north",), uv={"north": (0, 0, 16, 16)}))
        return els
    for suffix, rng_i, names in (("", range(0, 4), "Smith, Cooper, Joiner, Weaver"), ("_b", range(4, 8), "Dyer, Chandler, Glassblower, Potter"),
                                 ("_c", range(8, 12), "Cobbler, Locksmith, Tanner, Guild")):
        block("shield" + suffix, f"Guild Shield ({names})", [shield(i) for i in rng_i], shape=(1.2, 0.6, 13.3, 14.8, 15.6, 16), collide=False)

    # ---- the long guild banner, two cells: the rod on its brackets and the cloth's head; the cloth's foot, a swallowtail
    FOLD = (0.0, 0.25, 0.5, 0.6, 0.45, 0.2, 0.05, 0.3, 0.55, 0.35)

    def banner(key, upper):
        hi, lo = f"order_banner_{key}_hi", f"order_banner_{key}_lo"
        els = []
        for k in range(10):
            x = 3 + k
            z = 13.0 + FOLD[k]
            if upper:
                els.append(B((x, 0, z), (x + 1, 29.6 - 16, z + 0.3), hi))
            else:
                yb = 3 + 4 * max(0.0, 1 - abs(x + 0.5 - 8) / 2.5)
                els.append(B((x, yb, z), (x + 1, 16, z + 0.3), lo))
        if upper:
            els += [B((1.2, 13.2, 12.4), (14.8, 14.2, 13.4), GLD), sq(13.0, 14.4, 0.8, GLD, 1.0, 12.9), sq(13.0, 14.4, 0.8, GLD, 15.0, 12.9)]
            for x in (2.2, 13.0):
                els += [B((x, 13.3, 13.4), (x + 0.8, 14.1, 16), IRN), B((x - 0.2, 11.6, 15.4), (x + 1.0, 15.6, 16), IRN),
                        B((x, 10.8, 14.2), (x + 0.8, 11.6, 16), IRN, rot=("x", -45, (x + 0.4, 11.2, 16)))]
        else:
            for x in (3.5, 12.5):   # tassels at the tails' tips
                els += [B((x - 0.12, 1.8, 13.3), (x + 0.12, 3.2, 13.5), OCH), sq(0.4, 2.0, 0.45, OCH, x, 13.4), sq(1.8, 2.2, 0.3, GLD, x, 13.4)]
        return els
    block("banner", "Guild Banner (Madder, Green)", [banner("m", False), banner("m", True), banner("g", False), banner("g", True)],
          shape=(1, 0, 12.4, 15, 16, 16), collide=False)

    # ================================================================ the Great Order Board, 5 x 3, both faces pinned
    def slips(P, rng, x0, x1, y0, y1, zf, d):
        y = y1 - rng.uniform(0.3, 0.9)
        while y > y0 + 2.6:
            band = rng.uniform(4.6, 7.0)
            x = x0 + rng.uniform(0.3, 1.6)
            while x < x1 - 2.4:
                w = rng.choice((2.4, 3, 3.4, 4, 4.4, 5, 5.6))
                h = min(band - rng.uniform(0.4, 1.4), y - y0 - 0.4)
                w = min(w, x1 - 0.3 - x)
                if w < 2 or h < 2:
                    break
                top = y - rng.uniform(0, 0.9)
                k = rng.random()
                mat = BRN if k < 0.2 else PAP if k < 0.72 else CRM
                packet = mat == BRN and rng.random() < 0.6
                t = (0.7 if packet else 0.1) + 0.12 * rng.randint(0, 2)
                za, zb = (zf - t, zf) if d < 0 else (zf, zf + t)
                front = za if d < 0 else zb
                cx = x + w / 2
                if rng.random() < 0.13 and not packet:   # a slip whose foot curls away from the board
                    split_y = top - h * 0.62
                    P((x, split_y, za), (x + w, top, zb), mat)
                    P((x, top - h, za), (x + w, split_y, zb), mat, rot=("x", 22.5 if d < 0 else -22.5, (cx, split_y, front)))
                else:
                    P((x, top - h, za), (x + w, top, zb), mat)
                if packet:   # a folded packet tied with twine both ways
                    P((cx - 0.15, top - h - 0.05, za - 0.05), (cx + 0.15, top + 0.05, zb + 0.05), TWN)
                    P((x - 0.05, top - h * 0.55 - 0.15, za - 0.05), (x + w + 0.05, top - h * 0.55 + 0.15, zb + 0.05), TWN)
                elif rng.random() < 0.3:   # a red seal at its foot
                    s = 0.55
                    P((cx - s, top - h + 0.4, min(front, front + d * 0.3)), (cx + s, top - h + 1.5, max(front, front + d * 0.3)), WAX)
                pin = GLD if rng.random() < 0.5 else IRN
                P((cx - 0.25, top - 0.9, min(front, front + d * 0.3)), (cx + 0.25, top - 0.4, max(front, front + d * 0.3)), pin)
                x += w + rng.uniform(0.3, 1.4)
            y -= band

    def board_draw(P):
        rng = random.Random(4101)
        for px in (0.5, 75.5):   # the posts, their feet, their caps
            P((px, 0, 5.2), (px + 4, 44.6, 10.8), OAKV)
            P((px - 0.3, 0, 1.4), (px + 4.3, 1.6, 14.6), OAK)
            P((px + 0.3, 1.6, 2.4), (px + 3.7, 2.6, 13.6), OAK)
            P((px - 0.2, 38.0, 4.8), (px + 4.2, 39.4, 11.2), OAK)
        P((4.5, 3.0, 5.6), (75.5, 5.2, 10.4), OAK)                          # the foot rail
        P((4.5, 5.2, 6.2), (75.5, 37.6, 9.8), "order_cork")                 # the board
        P((4.5, 37.6, 5.4), (75.5, 39.4, 10.6), OAK)                        # the moulded rail
        P((4.0, 39.4, 4.9), (76.0, 40.0, 11.1), OAK)
        for mx in (16, 32, 48, 64):                                         # battens over the board's joints
            P((mx - 0.6, 5.2, 5.8), (mx + 0.6, 37.6, 10.2), OAKV)
        P((3.0, 40.0, 6.4), (77.0, 45.0, 9.6), BLK)                          # the header band
        P((3.0, 40.0, 6.1), (77.0, 40.6, 9.9), OAK)
        P((3.0, 44.4, 6.1), (77.0, 45.0, 9.9), OAK)
        for zf, face in ((6.05, "north"), (9.95, "south")):                 # the painted emblem on both faces
            P((35.6, 40.7, zf), (44.4, 44.3, zf), "order_emblem", faces=(face,), uv={face: (0, 3, 16, 13)})
            P((35.2, 40.6, min(zf, 6.15) if face == "north" else 9.85), (44.8, 44.4, 6.1 if face == "north" else max(zf, 9.9)), GLD, faces=WE + UD)
        for cx in (12, 24, 56, 68):                                         # carved roundels along the band
            for zf in (6.0, 9.6):
                P((cx - 1.2, 41.3, zf), (cx + 1.2, 43.7, zf + 0.4), OAK)
        for side, rotd in ((-1, -22.5), (1, 22.5)):                          # the shingled cap, pitched front and back
            z0, z1 = (2.0, 8.2) if side < 0 else (7.8, 14.0)
            P((2.0, 46.6, z0), (78.0, 47.6, z1), "order_shingle", rot=("x", -rotd, (40, 47.6, 8)))
            P((2.0, 45.8, z0), (78.0, 46.6, z1), OAK, rot=("x", -rotd, (40, 47.6, 8)))
        P((2.0, 47.4, 7.3), (78.0, 48.0, 8.7), BLK)                         # the ridge
        for gx in (2.4, 77.0):                                              # the gable ends
            for k in range(24):
                z = 2.6 + k * 0.45
                top = 45.8 - abs(z + 0.22 - 8) * 0.414 + 1.6
                P((gx, 45.0, z), (gx + 0.6, min(top, 47.4), z + 0.45), OAK)
        for gx in (2.2, 77.8):
            P((gx - 0.5, 47.2, 7.5), (gx + 0.5, 48.0, 8.5), GLD)
        slips(P, rng, 5.2, 74.8, 5.6, 37.2, 6.2, -1)
        slips(P, rng, 5.2, 74.8, 5.6, 37.2, 9.8, 1)
    bc = canvas(5, 3, board_draw)
    for k, suffix in enumerate(("", "_b", "_c", "_d")):
        block("board" + suffix, f"Great Order Board ({k + 1} of 4)", bc[k * 4:k * 4 + 4], shape=(0, 0, 6, 16, 16, 10))

    # ================================================================ fetching the work
    def pickup(left, right):
        x0, x1 = ends(left, right)
        els = [B((x0, 0, 0.8), (x1, 1.8, 3.0), BLK), B((x0, 1.8, 1.4), (x1, 12.8, 3.0), BLKV), B((x0, 12.8, 0.8), (x1, 13.4, 3.0), BLK),
               B((x0 - (0.3 if left else 0), 13.4, 0), (x1 + (0.3 if right else 0), 15, 15.6), BLK), B((x0 - (0.3 if left else 0), 14.2, -0.2), (x1 + (0.3 if right else 0), 15.05, 0.2), GLD),
               B((x0, 0, 3.0), (x1, 1, 15.4), BLK), B((x0, 0, 14.4), (x1, 13.4, 15.4), BLKV), B((x0, 6.4, 3), (x1, 7.2, 14.4), BLK)]
        for a in (1.6, 9.2):   # sunk panels with iron studs at their corners
            els += [B((a, 3.4, 1.0), (a + 5.2, 11.2, 1.4), BLKV)] + [B((a + dx - 0.3, y - 0.3, 0.8), (a + dx + 0.3, y + 0.3, 1.0), IRN) for dx in (0.6, 4.6) for y in (4.0, 10.6)]
        for at, on in ((0.5, left), (14.0, right)):
            if on:
                els.append(B((at, 0, 0.8), (at + 1.5, 13.4, 15.4), BLKV))
        els += parcel(3, 7.2, 8, 7, 9.6, 13, sealed=True) + parcel(9, 7.2, 7.6, 14, 8.8, 13.6, CRM, 1)
        y = 15
        if left and right:
            els += parcel(2.4, y, 4.6, 9, y + 3.4, 11.4, sealed=True, tag=True) + bell(12.4, 7, y)
        elif left:
            els += bell(4, 6.4, y) + parcel(7.4, y, 4.2, 14, y + 4.2, 12, sealed=True, tag=True)
        elif right:
            els += [B((2, y, 4), (8.6, y + 1.6, 9), LEA), B((2.3, y + 1.6, 4.3), (8.3, y + 1.8, 8.7), PAP)] + \
                rnd(y, y + 2.6, 1.6, TWN, 11.6, 7) + rnd(y, y + 2.6, 0.5, OAK, 11.6, 7) + [rnd(y, y + 0.35, 1.9, OAK, 11.6, 7), rnd(y + 2.6, y + 2.95, 1.9, OAK, 11.6, 7),
                                                                                          B((11.0, y, 8.6), (12.2, y + 0.2, 11.4), TWN)]
        else:
            els += parcel(1.6, y, 3.6, 8.6, y + 3.0, 12.2) + parcel(8.4, y, 5.4, 14.4, y + 2.4, 11.2, CRM, 2, True) + parcel(9.4, y + 2.4, 6.2, 13.2, y + 4.6, 10.2, BRN, 2, False, True)
        return els
    block("pickup_counter", "Pick-Up Counter", run4(pickup), shape=(0, 0, 0, 16, 15, 16))

    def parcel_shelf():
        els = [B((0.5, 0, 2.5), (1.8, 32, 16), OAKV), B((14.2, 0, 2.5), (15.5, 32, 16), OAKV), B((1.8, 0, 15), (14.2, 32, 16), OAK), B((0.2, 31, 2.2), (15.8, 32, 16), OAK),
               B((1.8, 0, 2.5), (14.2, 1.4, 15), OAK)]
        for y in (8, 16, 24):
            els.append(B((1.8, y - 0.8, 2.5), (14.2, y, 15), OAK))
        rows = ((1.4, ((2.2, 7.6, 3.6, 13.6, 5.4, BRN, 2, True, True), (7.8, 13.8, 5.0, 14.6, 4.0, CRM, 2, False, False))),
                (8.0, ((2.2, 6.4, 4.0, 14.0, 3.4, BRN, 1, False, True), (6.6, 10.4, 6.0, 14.4, 6.2, BRN, 2, True, False), (10.6, 13.9, 4.4, 13.6, 2.8, CRM, 2, False, True))),
                (16.0, ((2.0, 9.2, 4.4, 14.6, 3.0, BRN, 2, True, False), (9.6, 14.0, 6.0, 14.2, 5.6, BRN, 2, False, True))),
                (24.0, ((2.4, 6.8, 5.0, 14.0, 4.4, CRM, 1, True, False), (7.2, 13.8, 4.0, 14.6, 3.0, BRN, 2, False, True))))
        for y, ps in rows:
            for x0, x1, z0, z1, h, mat, tw, sealed, tag in ps:
                els += parcel(x0, y, z0, x1, y + h, z1, mat, tw, sealed, tag)
        els += parcel(2.6, 19.0, 5.0, 8.6, 21.4, 13.8, BRN, 1) + parcel(11.0, 27.0, 6.0, 13.4, 28.6, 13.0, CRM, 1, True)
        return split2(els)
    block("parcel_shelf", "Parcel Shelf", parcel_shelf(), shape=(0.5, 0, 2.5, 15.5, 16, 16))

    def crate(x0, z0, x1, z1, h, y=0):
        els = [B((x0, y, z0), (x1, y + h, z1), "order_oak_v"), B((x0 - 0.15, y + h - 0.8, z0 - 0.15), (x1 + 0.15, y + h, z1 + 0.15), OAK),
               B((x0 - 0.15, y, z0 - 0.15), (x1 + 0.15, y + 0.8, z1 + 0.15), OAK)]
        return els + [B((x0 - 0.2, y + 1, z0 + 0.4), (x1 + 0.2, y + h - 1, z0 + 1.0), IRN), B((x0 - 0.2, y + 1, z1 - 1.0), (x1 + 0.2, y + h - 1, z1 - 0.4), IRN)]
    stacks = [parcel(1.6, 0, 2.0, 9.4, 4.4, 9.6, BRN, 2, True) + parcel(2.4, 4.4, 2.8, 8.0, 7.4, 8.4, CRM, 2) + parcel(3.4, 7.4, 3.6, 7.0, 9.6, 7.4, BRN, 2, False, True) +
              parcel(9.6, 0, 7.0, 14.6, 5.6, 14.0, BRN, 1, False, True),
              crate(1.6, 2.6, 9.6, 10.6, 7) + parcel(2.4, 7, 3.4, 8.4, 10.2, 9.0, BRN, 2, True) + parcel(10.2, 0, 6.0, 14.4, 3.6, 13.0, CRM, 2, True),
              parcel(2.0, 0, 3.0, 14.0, 4.0, 12.0, BRN, 2, False, True) + parcel(3.0, 4.0, 4.0, 10.0, 8.0, 11.0, BRN, 2, True) + parcel(10.4, 4.0, 5.0, 13.4, 6.0, 9.0, CRM, 1) +
              parcel(4.0, 8.0, 5.0, 8.6, 11.0, 9.6, CRM, 2, True),
              crate(6.0, 4.0, 14.6, 12.6, 6.0) + crate(7.0, 5.0, 13.4, 11.4, 5.0, 6.0) + parcel(1.4, 0, 2.6, 5.6, 3.0, 8.0, BRN, 2, True, True) + parcel(1.6, 0, 9.4, 5.6, 2.4, 13.4, CRM, 1)]
    block("parcels", "Stacked Parcels", stacks, shape=(1.4, 0, 2, 14.6, 11, 14))

    # ================================================================ sealing and writing
    def desk_body(x0, x1, left, right, mat=OAK, matv=OAKV):
        els = [B((x0 - (0.3 if left else 0), 11.4, 1.2), (x1 + (0.3 if right else 0), 12.8, 15.2), mat), B((x0, 9.4, 1.6), (x1, 11.4, 2.6), mat),
               B((x0, 9.4, 13.8), (x1, 11.4, 14.8), mat), B((x0, 1.6, 7.6), (x1, 2.6, 8.4), mat)]
        for at, on in ((1.0, left), (13.4, right)):
            if on:
                els += [B((at, 0, 1.8), (at + 1.6, 11.4, 3.4), matv), B((at, 0, 12.8), (at + 1.6, 11.4, 14.4), matv), B((at, 1.4, 3.4), (at + 1.6, 2.6, 12.8), mat)]
        return els

    def brazier(cx, cz, y):
        els = [B((cx - 0.3, y, cz - 2.4), (cx + 0.3, y + 3.4, cz - 1.8), IRN), B((cx - 2.3, y, cz + 1.0), (cx - 1.7, y + 3.4, cz + 1.6), IRN), B((cx + 1.7, y, cz + 1.0), (cx + 2.3, y + 3.4, cz + 1.6), IRN)]
        els += [rnd(y + 2.6, y + 3.0, 1.8, IRN, cx, cz), rnd(y + 3.0, y + 3.9, 2.6, IRN, cx, cz), rnd(y + 3.4, y + 4.3, 2.2, "order_coal", cx, cz, shade=False)]
        els += [B((cx - 1.9, y + 4.3, cz - 0.15), (cx + 1.9, y + 4.6, cz + 0.15), IRN), B((cx - 0.15, y + 4.3, cz - 1.9), (cx + 0.15, y + 4.6, cz + 1.9), IRN)]   # the trivet
        els += [rnd(y + 4.6, y + 6.2, 1.15, IRN, cx, cz), B((cx - 0.8, y + 6.19, cz - 0.8), (cx + 0.8, y + 6.21, cz + 0.8), "order_glow", faces=("up",), shade=False),
                B((cx + 0.9, y + 5.7, cz - 0.15), (cx + 2.6, y + 6.0, cz + 0.15), BLK), B((cx - 0.5, y + 6.0, cz - 0.1), (cx + 0.1, y + 7.6, cz + 0.1), IRN, rot=("z", -22.5, (cx, y + 6, cz)))]
        return els

    def sealing(left, right):
        x0, x1 = ends(left, right)
        els = desk_body(x0, x1, left, right)
        y = 12.8
        if left and right:
            els += brazier(4.4, 7.4, y) + pile(10.6, 6.6, y, 6, 1.8, 1.4, 21, CRM) + [seal_blob(10.6, y + 1.5, 6.6, 0.55), turned(((y, y + 0.5, 0.9), (y + 0.5, y + 2.2, 0.65), (y + 2.2, y + 2.8, 0.85)), GLD, 12.8, 10.6)]
        elif left:
            els += brazier(7, 8, y) + [B((11, y, 5), (14, y + 0.3, 11), CRM), seal_blob(12.5, y + 0.3, 8, 0.6)]
        elif right:
            for k in range(4):
                els += pile(4.4 + (k % 2) * 0.3, 6.4 + k * 0.2, y + k * 1.2, 4, 1.8, 1.3, 30 + k, CRM) + [seal_blob(4.6, y + k * 1.2 + 1.0, 7.3, 0.5)]
            els += turned(((y, y + 0.6, 1.2), (y + 0.6, y + 2.6, 0.95), (y + 2.6, y + 3.2, 1.15)), OAK, 11.4, 7.4) + [sq(y + 3.2, y + 3.5, 0.7, GLD, 11.4, 7.4)] + \
                [B((9, y, 10.4), (14, y + 0.25, 13.6), PAP)]
        else:
            els += [B((2.4, y, 4.4), (9.6, y + 0.6, 7.2), BLK), B((2.4, y, 7.0), (9.6, y + 3.0, 7.6), BLK)]
            for k, x in enumerate((3.4, 5.2, 7.0, 8.8)):   # seal matrices on turned handles, standing in the rack
                els += turned(((y + 0.6, y + 1.2, 0.7), (y + 1.2, y + 3.4, 0.35), (y + 3.4, y + 4.4, 0.6)), OAK if k % 2 else BLK, x, 5.8) + [rnd(y + 0.6, y + 0.9, 0.75, GLD, x, 5.8)]
            for k, (z, mat) in enumerate(((9.6, MAD), (11.4, GRN), (13.2, OCH))):   # ribbon rolls lying on their sides
                els += [disc_x(11.8, y + 0.9, z - 0.7, z + 0.7, 0.9, mat), disc_x(11.8, y + 0.9, z - 0.75, z + 0.75, 0.35, OAK)]
            els += [B((10.9, y, 9.1), (13.8, y + 0.1, 10.1), MAD), B((3, y, 9.4), (8, y + 0.25, 13), PAP)]
        return els
    block("sealing_desk", "Sealing Desk", run4(sealing), shape=(0, 0, 1.2, 16, 12.8, 15.2), light=11)

    def ledger_shelf():
        els = [B((0.5, 0, 2.5), (1.8, 32, 16), OAKV), B((14.2, 0, 2.5), (15.5, 32, 16), OAKV), B((1.8, 0, 15), (14.2, 32, 16), OAK), B((0.2, 31, 2.2), (15.8, 32, 16), OAK),
               B((0.2, 0, 2.2), (15.8, 1.2, 16), OAK)]
        rows = ((1.2, 7.0), (9.0, 6.6), (16.8, 6.8), (24.6, 5.8))
        for k, (y, h) in enumerate(rows):
            if k:
                els.append(B((1.8, y - 0.8, 2.5), (14.2, y, 15), OAK))
            cut = (9.0, 10.6, 5.0, 12.0)[k]
            els += [B((1.8, y, 4.2), (cut, y + h, 14.8), "order_ledgers", uv={"north": (1.8 + k * 3, 16 - h * 1.8, cut + k * 3, 16)}),
                    B((cut + 2.2, y, 4.6), (14.2, y + h - 0.6, 14.8), "order_ledgers", uv={"north": (0, 2, 14.2 - cut - 2.2, 16)})]
            els.append(B((cut, y, 4.4), (cut + 1.6, y + h - 0.8, 14.8), "order_ledgers", rot=("z", -22.5, (cut + 1.6, y, 9))))
        els += [B((cut + 2.6, 30.4, 5), (13.6, 31, 14), PAP)]
        return split2(els)
    block("ledger_shelf", "Order Book Shelf", ledger_shelf(), shape=(0.5, 0, 2.5, 15.5, 16, 16))

    def master(left, right):
        x0, x1 = ends(left, right)
        els = [B((x0 - (0.4 if left else 0), 12.2, 0.4), (x1 + (0.4 if right else 0), 13.6, 15.4), OAK), B((x0 + (0.6 if left else 0), 13.6, 1.4), (x1 - (0.6 if right else 0), 13.7, 14.4), "order_leather_green"),
               B((x0, 11.4, 0.8), (x1, 12.2, 15.0), BLK), B((x0, 0, 1.0), (x1, 11.4, 2.4), OAK), B((x0, 0, 0.6), (x1, 1.2, 2.6), BLK)]
        for a in (1.6, 9.2):   # carved panels: a moulded field, a gilt boss
            els += [B((a, 2.4, 0.7), (a + 5.2, 10.4, 1.0), OAKV), B((a + 0.8, 3.2, 0.5), (a + 4.4, 9.6, 0.7), OAK), disc_x(a + 2.6, 6.4, 0.2, 0.5, 0.9, GLD)]
        if left or right:
            p0 = 0.5 if left else 9.5
            els += [B((p0, 1.2, 2.4), (p0 + 6, 11.4, 15), OAK)] + [B((p0 + 2.4, yy, 15.0), (p0 + 3.6, yy + 0.6, 15.4), GLD) for yy in (3.4, 7.2, 10.2)]
            els += [B((p0 - 0.2, 0, 0.6), (p0 + 6.2, 1.2, 15.2), BLK)]
        y = 13.7
        if left and right:
            els += book(6.4, 7.6, y, LEA, 3.8, 2.8) + inkwell(12.4, 5.2, y, 2) + candle(12.6, 11, y, 5)
        elif left:
            els += [B((4, y, 3.6), (13, y + 0.6, 8.6), BLK), B((4.2, y + 0.6, 3.8), (12.8, y + 0.8, 8.4), GLD)] + inkwell(6.6, 6.0, y + 0.8, 2) + inkwell(10.6, 6.0, y + 0.8, 0) + \
                [sq(y + 0.8, y + 2.0, 0.8, GLD, 8.6, 6.6)] + [B((3, y, 10), (8, y + 0.2, 13.4), PAP), B((3.6, y + 0.2, 10.4), (8.6, y + 0.35, 13.8), CRM)]
        elif right:
            els += [B((3, y, 4), (8, y + 1.2, 8), BLK), B((4.6, y + 1.2, 5.4), (6.4, y + 2.6, 6.6), GLD)] + turned(((y + 2.6, y + 3.2, 0.8), (y + 3.2, y + 5.4, 0.4), (y + 5.4, y + 6.4, 0.75)), BLK, 5.5, 6.0) + \
                candle(11.6, 6, y, 6) + pile(10, 11.4, y, 3, 2.0, 1.6, 41)
        else:
            els += book(8, 7.4, y, "order_leather_green", 5.6, 3.4) + [B((3, y, 11.4), (7, y + 0.2, 14.2), PAP), seal_blob(6.0, y + 0.2, 12.6, 0.5)]
        return els
    block("master_desk", "Order Master's Desk", run4(master), shape=(0, 0, 0.4, 16, 13.7, 15.4))

    mchair = [legs(2.4, 13.6, 2.4, 13.6, 7, OAKV, 1.4), B((2, 7, 2), (14, 8.2, 14), OAK), B((2.4, 8.2, 2.4), (13.6, 10, 13.2), "order_leather_green"),
              B((2.2, 8.2, 12.6), (3.8, 30, 14.4), OAKV), B((12.2, 8.2, 12.6), (13.8, 30, 14.4), OAKV), B((3.8, 10, 12.8), (12.2, 27, 13.8), OAK),
              B((4.2, 11, 12.2), (11.8, 26, 12.8), "order_leather_green"), [B((x, 11.4, 12.0), (x + 0.6, 12.0, 12.2), GLD) for x in (4.8, 7.7, 10.6)],
              [B((x, 25.2, 12.0), (x + 0.6, 25.8, 12.2), GLD) for x in (4.8, 7.7, 10.6)],
              B((1.0, 8.2, 3.0), (2.2, 13, 4.4), OAKV), B((13.8, 8.2, 3.0), (15.0, 13, 4.4), OAKV), B((0.8, 13, 2.6), (2.4, 14.2, 13), OAK), B((13.6, 13, 2.6), (15.2, 14.2, 13), OAK),
              B((2.2, 2.4, 3.8), (13.8, 3.4, 4.8), OAK), sq(30, 31.2, 1.0, GLD, 3.0, 13.5), sq(30, 31.2, 1.0, GLD, 13.0, 13.5)]
    for k in range(17):   # the crest rail's arched head
        x = 3.8 + k * 0.5
        mchair.append(B((x, 27, 12.8), (x + 0.5, 27 + 2.6 * math.sqrt(max(0.0, 1 - ((x + 0.25 - 8) / 4.6) ** 2)), 13.8), OAK))
    block("master_chair", "Order Master's Chair", [mchair], shape=(0.8, 0, 2, 15.2, 14.2, 14.4))

    chair = [legs(3.6, 12.4, 3.6, 12.4, 7.6, OAKV, 1.2), B((3.2, 7.6, 3.2), (12.8, 8.4, 12.8), OAK), B((3.6, 8.4, 3.6), (12.4, 8.9, 12.0), "order_rush"),
             B((3.6, 8.4, 11.2), (4.8, 21, 12.4), OAKV), B((11.2, 8.4, 11.2), (12.4, 21, 12.4), OAKV), B((3.6, 2.6, 4.0), (12.4, 3.2, 4.6), OAK),
             B((4.0, 2.6, 3.6), (4.6, 3.2, 12.4), OAK), B((11.4, 2.6, 3.6), (12.0, 3.2, 12.4), OAK), sq(21, 21.8, 0.75, OAK, 4.2, 11.8), sq(21, 21.8, 0.75, OAK, 11.8, 11.8)]
    chair += [B((4.8, y, 11.5), (11.2, y + 1.3, 12.1), OAK) for y in (12, 15.4, 18.8)]
    block("chair", "Rush Chair", [chair], shape=(3.2, 0, 3.2, 12.8, 8.9, 12.8))

    def bench(left, right):
        x0, x1 = ends(left, right)
        els = [B((x0, 7.2, 2), (x1, 8.6, 13), OAK), B((x0, 8, 13), (x1, 9.2, 14.4), OAK), B((x0, 14, 13.2), (x1, 18, 14.2), OAK), B((x0, 18, 12.8), (x1, 19, 14.8), OAK),
               B((x0, 1.4, 7), (x1, 2.4, 8.2), OAK)]
        els += [B((x, 9.2, 13.3), (x + 1.2, 14, 14.1), OAKV) for x in (2, 6, 10, 14) if x0 <= x and x + 1.2 <= x1]
        for at, on in ((1, left), (13.6, right)):
            if on:
                els += [B((at, 0, 2.4), (at + 1.4, 12, 3.8), OAKV), B((at, 0, 12.8), (at + 1.4, 19, 14.2), OAKV), B((at - 0.2, 11, 2.2), (at + 1.6, 12.2, 14.2), OAK),
                        B((at, 1.4, 3.8), (at + 1.4, 2.4, 12.8), OAK)]
        if not (left or right):
            els += [B((7.3, 0, 7), (8.7, 7.2, 8.2), OAKV)]
        return els
    block("bench", "Waiting Bench", run4(bench), shape=(0, 0, 2, 16, 9.2, 14.8))

    # ================================================================ light
    chain = [[B((7.7, y, 7.4), (8.3, y + 2.6, 8.6), IRN), B((7.4, y + 2, 7.7), (8.6, y + 4.6, 8.3), IRN)] for y in range(0, 16, 4)]
    lamp = ring16(8, 6.0, 8, 6.4, 0.9, 1.0, IRN) + [B((1.6, 5.7, 7.6), (14.4, 6.3, 8.4), IRN), B((7.6, 5.7, 1.6), (8.4, 6.3, 14.4), IRN),
                                                   turned(((3.4, 4.4, 0.7), (4.4, 7.2, 1.2), (7.2, 8.0, 0.6)), IRN), sq(2.4, 3.4, 0.35, GLD)]
    for k in range(6):   # six candles round the hoop
        a = math.radians(k * 60 + 30)
        cx, cz = 8 + 6.4 * math.cos(a), 8 + 6.4 * math.sin(a)
        lamp += [sq(6.5, 6.9, 0.9, IRN, cx, cz), sq(6.9, 9.6, 0.45, "wax", cx, cz), F.cross((cx, 9.6, cz), 1.5, 2.0, "flame")]
    for x, z in ((8, 1.6), (8, 14.4), (1.6, 8), (14.4, 8)):   # four small lanterns hung under the hoop
        lamp += [B((x - 0.1, 3.6, z - 0.1), (x + 0.1, 5.5, z + 0.1), IRN), sq(3.0, 3.6, 0.8, IRN, x, z), sq(0.8, 1.2, 0.95, IRN, x, z),
                 sq(1.2, 3.0, 0.75, GLS, x, z, shade=False), F.cross((x, 1.3, z), 1.0, 1.3, "flame")]
        for dx, dz in ((-0.85, -0.85), (0.65, -0.85), (-0.85, 0.65), (0.65, 0.65)):
            lamp.append(B((x + dx, 1.2, z + dz), (x + dx + 0.2, 3.0, z + dz + 0.2), IRN))
    lamp += [B((7.7, 8.0, 7.7), (8.3, 15.0, 8.3), IRN), sq(14.2, 14.8, 1.0, IRN)]
    for x, z, axis, ang in ((8, 1.6, "x", 45), (8, 14.4, "x", -45), (1.6, 8, "z", -45), (14.4, 8, "z", 45)):   # chains from the hoop to the top ring
        if axis == "x":
            lamp.append(B((x - 0.15, 6.4, z - 0.15), (x + 0.15, 6.4 + 11.0, z + 0.15), IRN, rot=("x", ang, (x, 6.4, z))))
        else:
            lamp.append(B((x - 0.15, 6.4, z - 0.15), (x + 0.15, 6.4 + 11.0, z + 0.15), IRN, rot=("z", ang, (x, 6.4, z))))
    lamp += [B((7.6, 14.8, 7.6), (8.4, 16, 8.4), IRN)]
    block("chandelier", "Iron Chandelier", [chain, lamp], shape=(1, 0, 1, 15, 16, 15), light=15, collide=False)

    def lantern_body(cx, cz, y, brass=True):
        m = GLD if brass else IRN
        els = [sq(y, y + 0.8, 1.9, m, cx, cz), sq(y + 0.8, y + 6.2, 1.5, GLS, cx, cz, shade=False), F.cross((cx, y + 1.4, cz), 1.6, 2.4, "flame")]
        els += [B((cx + dx, y + 0.8, cz + dz), (cx + dx + 0.5, y + 6.2, cz + dz + 0.5), m) for dx in (-1.75, 1.25) for dz in (-1.75, 1.25)]
        els += [sq(y + 6.2, y + 7.0, 2.0, m, cx, cz), sq(y + 7.0, y + 7.8, 1.3, m, cx, cz), sq(y + 7.8, y + 8.4, 0.6, m, cx, cz), sq(y + 1.0, y + 1.6, 0.6, "wax", cx, cz)]
        return els
    wall_l = lantern_body(8, 9.6, 2.4) + [B((7.4, 4.0, 15.2), (8.6, 14.6, 16), IRN), B((7.6, 13.2, 9.4), (8.4, 14.0, 16), IRN), B((7.8, 10.8, 9.5), (8.2, 13.2, 9.7), IRN),
                                         sq(10.2, 10.8, 0.5, IRN, 8, 9.6)]
    for k in range(10):   # the scroll under the bracket, a quarter circle in slices
        z = 10.6 + k * 0.5
        yb = 13.2 - math.sqrt(max(0.0, 25 - (z + 0.25 - 10.6) ** 2)) * 0.9
        wall_l.append(B((7.75, yb, z), (8.25, yb + 0.5, z + 0.5), IRN))
    block("lantern", "Brass Wall Lantern", [wall_l], shape=(5.6, 2.4, 7.2, 10.4, 14.6, 16), light=14, collide=False)
    hang = lantern_body(8, 8, 3.2, False) + [sq(11.6, 12.2, 0.4, IRN), B((7.8, 12.2, 7.6), (8.2, 13.6, 8.4), IRN), B((7.6, 13.4, 7.8), (8.4, 15.2, 8.2), IRN),
                                             B((7.8, 15.0, 7.6), (8.2, 16, 8.4), IRN)]
    block("hanging_lantern", "Hanging Iron Lantern", [hang], shape=(5.6, 3.2, 5.6, 10.4, 16, 10.4), light=14, collide=False)

    # ================================================================ the couriers
    def wheel_x(x0, x1, cy, cz, r, t=1.0):
        """A spoked wheel upright in the y-z plane (beside a cart running along z)."""
        els = []
        for a in (0, 45):
            rot = {"rot": ("x", a, (x0, cy, cz))} if a else {}
            els += [B((x0, cy + r - t, cz - r * 0.42), (x1, cy + r, cz + r * 0.42), OAK, **rot), B((x0, cy - r, cz - r * 0.42), (x1, cy - r + t, cz + r * 0.42), OAK, **rot),
                    B((x0, cy - r * 0.42, cz - r), (x1, cy + r * 0.42, cz - r + t), OAK, **rot), B((x0, cy - r * 0.42, cz + r - t), (x1, cy + r * 0.42, cz + r), OAK, **rot),
                    B((x0 + 0.2, cy - r + 0.5, cz - 0.35), (x1 - 0.2, cy + r - 0.5, cz + 0.35), OAKV, **rot), B((x0 + 0.2, cy - 0.35, cz - r + 0.5), (x1 - 0.2, cy + 0.35, cz + r - 0.5), OAK, **rot)]
            els += [B((x0 - 0.1, cy + r - 0.4, cz - r * 0.44), (x1 + 0.1, cy + r + 0.05, cz + r * 0.44), IRN, **rot), B((x0 - 0.1, cy - r - 0.05, cz - r * 0.44), (x1 + 0.1, cy - r + 0.4, cz + r * 0.44), IRN, **rot),
                    B((x0 - 0.1, cy - r * 0.44, cz - r - 0.05), (x1 + 0.1, cy + r * 0.44, cz - r + 0.4), IRN, **rot), B((x0 - 0.1, cy - r * 0.44, cz + r - 0.4), (x1 + 0.1, cy + r * 0.44, cz + r + 0.05), IRN, **rot)]
        a = 1.2 * 0.82
        return els + [B((x0 - 0.4, cy - a, cz - a), (x1 + 0.4, cy + a, cz + a), IRN), B((x0 - 0.4, cy - a, cz - a), (x1 + 0.4, cy + a, cz + a), IRN, rot=("x", 45, (x0, cy, cz)))]

    def cart():
        """Drawn over z 0..32: z 0..16 the front cell (handles, part 1), z 16..32 the box on its wheels (part 0)."""
        R, CY, CZ = 5.6, 5.6, 23.6
        els = wheel_x(0.6, 1.8, CY, CZ, R) + wheel_x(14.2, 15.4, CY, CZ, R) + [B((0.2, CY - 0.4, CZ - 0.4), (15.8, CY + 0.4, CZ + 0.4), IRN)]
        for x in (3.0, 11.8):   # the rails: under the box, on to the handles
            els += [B((x, 6.0, 16.0), (x + 1.2, 7.4, 30.4), OAK), B((x, 6.0, 1.0), (x + 1.2, 7.4, 16.0), OAK), sq(6.1, 7.3, 0.55, OAKV, x + 0.6, 0.6),
                    B((x + 0.1, 0, 5.4), (x + 1.1, 6.0, 6.6), OAKV), B((x - 0.4, 0, 5.0), (x + 1.6, 0.6, 7.0), IRN)]
            els += [B((x + 0.2, 5.2, CZ - 1.4), (x + 1.0, 6.0, CZ + 1.4), IRN)]   # the axle's bearing
        els += [B((4.2, 1.6, 5.6), (11.8, 2.6, 6.4), OAK), B((4.2, 6.2, 2.2), (11.8, 7.2, 3.2), OAK)]
        els += [B((2.4, 7.4, 16.4), (13.6, 8.2, 31.0), OAK), B((2.4, 8.2, 16.4), (13.6, 13.0, 17.2), OAK), B((2.4, 8.2, 30.2), (13.6, 13.0, 31.0), OAK),
                B((2.4, 8.2, 17.2), (3.2, 13.0, 30.2), OAKV), B((12.8, 8.2, 17.2), (13.6, 13.0, 30.2), OAKV), B((2.2, 12.6, 16.2), (13.8, 13.3, 31.2), BLK, faces=SIDES + ("down",)),
                B((2.2, 12.6, 16.2), (13.8, 13.3, 16.8), BLK), B((2.2, 12.6, 30.6), (13.8, 13.3, 31.2), BLK), B((2.2, 12.6, 16.8), (2.8, 13.3, 30.6), BLK), B((13.2, 12.6, 16.8), (13.8, 13.3, 30.6), BLK)]
        for z in (17.0, 30.4):   # iron corner straps
            for x in (2.2, 13.4):
                els.append(B((x, 7.6, z - 0.2), (x + 0.4, 13.1, z + 0.4), IRN))
        els += [B((5.2, 7.0, 15.6), (10.8, 9.6, 16.4), OAK)]
        els += parcel(3.4, 8.2, 18.0, 8.8, 15.4, 24.6, BRN, 2, True, True) + parcel(9.0, 8.2, 18.2, 12.6, 14.2, 23.4, CRM, 2) + parcel(8.6, 14.2, 19.0, 12.2, 16.4, 22.6, BRN, 1, True)
        els += [rnd(8.2, 14.6, 3.4, "order_canvas", 7.6, 27.4), rnd(14.6, 16.0, 2.4, "order_canvas", 7.6, 27.4), rnd(16.0, 17.0, 0.9, TWN, 7.6, 27.4), rnd(17.0, 18.0, 1.4, "order_canvas", 7.6, 27.4),
                B((11.2, 8.2, 25.6), (12.6, 13.0, 30.0), "order_canvas"), B((2.7, 8.2, 21.0), (2.9, 12.8, 22.2), LEA)]
        els += [B((2.2, 15.4, 21.0), (8.9, 15.6, 22.2), LEA), B((8.9, 16.4, 21.0), (12.4, 16.6, 22.2), LEA), B((8.6, 15.4, 21.0), (9.0, 16.6, 22.2), LEA),
                B((12.3, 13.0, 21.0), (12.5, 16.6, 22.2), LEA), B((2.0, 12.0, 20.8), (2.4, 15.6, 22.4), LEA), B((2.0, 12.6, 21.2), (2.5, 13.4, 22.0), GLD)]
        return split(els, 2, order=(1, 0))
    block("courier_cart", "Courier's Handcart", cart(), shape=(0, 0, 0, 16, 13.3, 16))

    np_post = [sq(0, 2.4, 3.0, STONE), sq(2.4, 3.0, 2.4, STONE), B((6.5, 3.0, 6.5), (9.5, 16, 9.5), OAKV), B((6.3, 3.0, 6.3), (9.7, 3.6, 9.7), IRN)]
    np_head = [B((6.5, 0, 6.5), (9.5, 12.6, 9.5), OAKV), B((5.4, 2.0, 5.4), (10.6, 11.4, 10.6), OAK), B((5.0, 11.4, 5.0), (11.0, 12.4, 11.0), OAK), B((5.0, 1.4, 5.0), (11.0, 2.0, 11.0), OAK)]
    rngp = random.Random(4201)
    for face in range(4):   # a board on each side with slips pinned to it
        for k in range(3):
            w, h = rngp.uniform(1.6, 2.2), rngp.uniform(2.2, 3.4)
            u0 = 5.8 + k * 1.75 + rngp.uniform(-0.15, 0.1)
            top = 10.8 - rngp.uniform(0, 1.2) - (k % 2) * 0.4
            mat = (PAP, CRM, BRN)[(face + k) % 3]
            t = 0.1 + 0.06 * (k % 2)
            if face == 0:
                np_head += [B((u0, top - h, 5.4 - t), (u0 + w * 0.8, top, 5.4), mat), B((u0 + w * 0.4 - 0.2, top - 0.7, 5.4 - t - 0.25), (u0 + w * 0.4 + 0.2, top - 0.3, 5.4 - t), GLD)]
            elif face == 1:
                np_head += [B((u0, top - h, 10.6), (u0 + w * 0.8, top, 10.6 + t), mat), B((u0 + w * 0.4 - 0.2, top - 0.7, 10.6 + t), (u0 + w * 0.4 + 0.2, top - 0.3, 10.6 + t + 0.25), GLD)]
            elif face == 2:
                np_head += [B((5.4 - t, top - h, u0), (5.4, top, u0 + w * 0.8), mat), B((5.4 - t - 0.25, top - 0.7, u0 + w * 0.4 - 0.2), (5.4 - t, top - 0.3, u0 + w * 0.4 + 0.2), GLD)]
            else:
                np_head += [B((10.6, top - h, u0), (10.6 + t, top, u0 + w * 0.8), mat), B((10.6 + t, top - 0.7, u0 + w * 0.4 - 0.2), (10.6 + t + 0.25, top - 0.3, u0 + w * 0.4 + 0.2), GLD)]
    for k in range(8):   # the pyramid cap of shingles, in half-texel courses
        r = 4.4 - k * 0.5
        np_head.append(sq(12.4 + k * 0.5, 12.9 + k * 0.5, r, "order_shingle"))
    np_head += turned(((16.4, 16.0 + 0.6, 0.6),), OAK) + [sq(15.6, 16.4, 0.45, OAK)]
    np_head = [e for e in flat(np_head) if e["to"][1] <= 17.01]
    block("notice_post", "Notice Post", [np_post, np_head], shape=(5, 0, 5, 11, 16, 11))

    def pigeonholes():
        els = [B((0.5, 0, 6), (1.4, 32, 16), OAKV), B((14.6, 0, 6), (15.5, 32, 16), OAKV), B((1.4, 0, 15.2), (14.6, 32, 16), BLK), B((0.2, 30.8, 5.6), (15.8, 32, 16), OAK),
               B((0.2, 0, 5.8), (15.8, 2.0, 16), OAK)]
        rng = random.Random(4301)
        for r in range(7):
            y0 = 2.0 + r * 4.1
            els.append(B((1.4, y0 - 0.4, 6.2), (14.6, y0, 15.2), OAK))
            for c in range(4):
                x0 = 1.4 + c * 3.3
                if c:
                    els.append(B((x0 - 0.2, y0, 6.2), (x0 + 0.2, y0 + 3.7, 15.2), OAK))
                k = rng.random()
                xa, xb = x0 + 0.3, x0 + 3.0
                if k < 0.18:
                    continue   # an empty hole
                if k < 0.6:   # folded letters lying in a pile, sometimes a seal
                    for j in range(rng.randint(1, 4)):
                        els.append(B((xa + 0.1 * j, y0 + j * 0.35, 6.8 + 0.2 * j), (xb - 0.1 * j, y0 + (j + 1) * 0.35, 14.6), CRM if j % 2 else PAP))
                    if rng.random() < 0.5:
                        els.append(B((xa + 1.0, y0 + 0.4, 6.4), (xa + 1.8, y0 + 1.2, 6.8), WAX))
                elif k < 0.85:   # sealed scrolls, ends out
                    for j, (dx, dy) in enumerate(((0.4, 0), (1.6, 0), (1.0, 1.2))):
                        cxs, cys = xa + dx + 0.5, y0 + dy + 0.6
                        els += [B((cxs - 0.55, cys - 0.55, 7.0), (cxs + 0.55, cys + 0.55, 14.8), CRM), B((cxs - 0.6, cys - 0.6, 9.0), (cxs + 0.6, cys + 0.6, 9.4), MAD if j % 2 else WAX)]
                else:   # a bundle tied with twine standing on end
                    els += [B((xa + 0.2, y0, 7.4), (xb - 0.2, y0 + 3.0, 14.0), BRN), B((xa + 0.1, y0 + 1.4, 7.3), (xb - 0.1, y0 + 1.7, 14.1), TWN)]
        return split2(els)
    block("pigeonholes", "Pigeonholes", pigeonholes(), shape=(0.5, 0, 6, 15.5, 16, 16))

    def satchel(cx, top, mat=LEA):
        return [B((cx - 0.3, top - 0.6, 14.0), (cx + 0.3, top + 0.6, 14.6), mat), B((cx - 2.2, top - 5.6, 14.6), (cx - 1.8, top + 0.2, 15.0), mat, rot=("z", -22.5, (cx - 2.0, top - 5.6, 14.8))),
                B((cx + 1.8, top - 5.6, 14.6), (cx + 2.2, top + 0.2, 15.0), mat, rot=("z", 22.5, (cx + 2.0, top - 5.6, 14.8))),
                B((cx - 2.3, top - 11.0, 13.2), (cx + 2.3, top - 5.6, 15.8), mat), B((cx - 2.4, top - 7.8, 13.0), (cx + 2.4, top - 5.4, 15.8), mat),
                B((cx - 0.4, top - 8.6, 12.9), (cx + 0.4, top - 7.6, 13.1), GLD)]
    sat = [B((0.5, 12.0, 15.0), (15.5, 13.8, 16), OAK)] + [B((x, 12.4, 13.4), (x + 0.8, 13.2, 15.0), OAKV) for x in (3.0, 8.2, 12.6)]
    sat += satchel(3.4, 12.8) + satchel(8.6, 12.6, "craft_leather")
    for k, (z, dx) in enumerate(((13.6, 0.0), (13.9, 0.4), (14.1, 0.8), (13.8, 1.0))):   # the cloak hanging off the last peg, in folds
        sat.append(B((11.2 + k * 0.9, 0.6 + (k % 2) * 0.4, z), (12.1 + k * 0.9, 13.0, z + 0.6), GRN))
    sat += [B((11.0, 12.0, 13.4), (14.8, 13.4, 14.4), GRN), B((12.2, 12.6, 13.2), (13.2, 13.6, 13.6), GLD)]
    block("satchels", "Courier Satchels", [sat], shape=(0.5, 0.6, 12.9, 15.5, 13.8, 16), collide=False)

    def sack(cx, cz):
        """A canvas sack standing: bellied, drawn in at the neck under its twine, the mouth's ruffle above."""
        prof = ((0, 0.8, 2.8), (0.8, 3.0, 3.6), (3.0, 5.0, 3.3), (5.0, 6.0, 2.6), (6.0, 6.6, 1.6))
        return [turned(prof, "order_canvas", cx, cz), rnd(6.2, 6.8, 1.25, TWN, cx, cz), rnd(6.8, 7.8, 1.6, "order_canvas", cx, cz), rnd(7.8, 8.2, 1.0, "order_canvas", cx, cz)]
    msacks = sack(5.0, 6.0) + [B((7.4, 0, 8.4), (15.0, 5.4, 13.6), "order_canvas"), B((6.4, 0.4, 9.2), (7.4, 4.6, 12.8), "order_canvas"),
                               B((5.6, 1.2, 10.2), (6.4, 3.6, 11.8), TWN), B((15.0, 0.6, 9.0), (15.6, 4.8, 13.0), "order_canvas"), B((10.6, 5.4, 8.3), (11.4, 5.6, 13.7), TWN)]
    msacks += [B((1.6, 0, 11), (4.8, 0.2, 13.4), CRM, rot=("y", 22.5, (3.2, 0, 12.2))), B((2.6, 0, 1.6), (5.4, 0.2, 3.8), PAP, rot=("y", -22.5, (4, 0, 2.7))),
               B((11.0, 0, 2.6), (13.8, 0.4, 4.8), BRN), B((11.1, 0.4, 3.6), (13.7, 0.5, 3.8), TWN), seal_blob(4.0, 0.2, 2.7, 0.4)]
    block("mail_sacks", "Mail Sacks", [msacks], shape=(1.4, 0, 2, 15.6, 9, 14))

    # ================================================================ the City's Order Seal, 3 x 3 on a wall
    def vcol(P, x, w, y0, y1, z0, z1, mat):
        if y1 - y0 > 0.01:
            P((x, y0, z0), (x + w, y1, z1), mat)

    def seal_draw(P):
        C, R_OUT, R_IN, R_BACK = 24.0, 23.0, 19.6, 23.8
        for i in range(96):
            x = i * 0.5
            dx = abs(x + 0.25 - C)
            hb = math.sqrt(max(0.0, R_BACK ** 2 - dx ** 2))
            vcol(P, x, 0.5, C - hb, C + hb, 15.4, 16, OAK)                                   # the carved oak roundel behind
            ho, hi_ = math.sqrt(max(0.0, R_OUT ** 2 - dx ** 2)), math.sqrt(max(0.0, R_IN ** 2 - dx ** 2))
            vcol(P, x, 0.5, C - ho, C - hi_, 14.0, 15.4, GLD)                                 # the gilt wreath's band
            vcol(P, x, 0.5, C + hi_, C + ho, 14.0, 15.4, GLD)
            vcol(P, x, 0.5, C - hi_, C + hi_, 15.0, 15.4, "order_paint_madder")              # the madder field
        for k in range(36):   # laurel leaves round the band, two to a place, rising from the tie at the foot to the top
            a = -90 + (k + 0.5) * 10 if k < 18 else -90 - (k - 17.5) * 10
            if abs(((a + 90) % 360) - 180) < 8:
                continue
            ar = math.radians(a)
            for off, tilt in ((-0.9, 22.5), (0.9, -22.5)):
                rr = 21.3 + off
                px, py = C + rr * math.cos(ar), C + rr * math.sin(ar)
                tang = a + 90 + (tilt if k < 18 else -tilt)
                lo, hi, rot = tangent_spec(px, py, 13.6, 2.6, 1.1, 0.8, tang, "xy")
                P(lo, hi, GLD, rot=rot)
        P((22.0, 0.6, 13.0), (26.0, 2.8, 14.0), MAD)                                          # the wreath's tie at its foot
        P((23.2, 0.2, 12.8), (24.8, 3.2, 13.2), GLD)
        for k in range(36):   # the open ledger: pages bowing from the gutter, half-texel slices
            side = -1 if k < 18 else 1
            j = k if k < 18 else k - 18
            x = C - 0.25 - (j + 1) * 0.5 if side < 0 else C + 0.25 + j * 0.5
            t = (j + 0.5) / 18
            top = 27.6 - 0.9 * (1 - math.sin(math.pi * t)) + 0.6 * t
            bot = 17.0 + 0.7 * (1 - math.sin(math.pi * t)) - 0.3 * t
            P((x, bot, 13.6), (x + 0.5, top, 14.5), "order_paper")
            P((x, bot - 0.6, 14.5), (x + 0.5, top + 0.4, 15.0), LEA)
        P((C - 0.25, 16.8, 13.4), (C + 0.25, 27.4, 14.6), BLK)                                 # the gutter
        P((14.0, 21.2, 12.9), (34.6, 22.2, 13.3), "linen", rot=("z", 45, (C, 21.7, 13.1)))     # the quill laid across it
        P((14.0, 21.5, 12.7), (24.0, 21.9, 12.9), CRM, rot=("z", 45, (C, 21.7, 13.1)))
        P((34.6, 21.4, 12.9), (36.4, 22.0, 13.3), INK, rot=("z", 45, (C, 21.7, 13.1)))
        for x0, ang in ((20.6, 22.5), (26.6, -22.5)):                                          # the ribbon and the hanging seal
            P((x0, 10.6, 14.0), (x0 + 0.8, 17.0, 14.6), OCH, rot=("z", ang, (x0 + 0.4, 17.0, 14.3)))
        for i in range(14):
            x = C - 3.5 + i * 0.5
            hh = math.sqrt(max(0.0, 3.4 ** 2 - (x + 0.25 - C) ** 2))
            h2 = math.sqrt(max(0.0, 2.5 ** 2 - (x + 0.25 - C) ** 2))
            if hh > 0:   # the wax: a raised rim round a sunk face with the city's mark pressed in it
                if h2 > 0:
                    P((x, 8.2 - hh, 13.2), (x + 0.5, 8.2 - h2, 14.8), WAX)
                    P((x, 8.2 + h2, 13.2), (x + 0.5, 8.2 + hh, 14.8), WAX)
                    P((x, 8.2 - h2, 13.6), (x + 0.5, 8.2 + h2, 14.8), WAX)
                else:
                    P((x, 8.2 - hh, 13.2), (x + 0.5, 8.2 + hh, 14.8), WAX)
        P((C - 0.4, 6.6, 13.4), (C + 0.4, 9.8, 13.6), WAX)
        P((C - 1.6, 8.4, 13.4), (C + 1.6, 9.2, 13.6), WAX)
        P((19.4, 29.0, 13.4), (28.6, 30.8, 14.8), GLD)                                         # the crown: its band, its points with pearls
        for x, h in ((19.4, 3.0), (21.8, 2.2), (23.4, 4.0), (25.4, 2.2), (27.4, 3.0)):
            P((x, 30.8, 13.6), (x + 1.2, 30.8 + h, 14.6), GLD)
            P((x + 0.3, 30.8 + h, 13.8), (x + 0.9, 31.4 + h, 14.4), "wax")
        for x, mat in ((20.6, GRN), (23.6, WAX), (26.6, GRN)):
            P((x, 29.4, 13.2), (x + 0.8, 30.4, 13.4), mat)
    sc = canvas(3, 3, seal_draw)
    block("seal", "City Order Seal (1 of 3)", sc[0:4], shape=(0, 0, 12, 16, 16, 16), collide=False)
    block("seal_b", "City Order Seal (2 of 3)", sc[4:8], shape=(0, 0, 12, 16, 16, 16), collide=False)
    block("seal_c", "City Order Seal (3 of 3)", [sc[8]], shape=(0, 0, 12, 16, 16, 16), collide=False)

    # ================================================================ the roof inside
    slope = ("x", -45, (8, 8, 8))
    L = 8 * math.sqrt(2)
    boards = [B((0, 7.25, 8 - L), (16, 8.75, 8 + L), OAK, rot=slope)]
    rafter = [B((6.75, 4.25, 8 - L), (9.25, 7.25, 8 + L), OAKV, rot=slope)]
    principal = [B((6.0, 3.25, 8 - L), (10.0, 7.25, 8 + L), BLKV, rot=slope)]
    block("roof_boards", "Roof Boards (Plain, Rafter, Principal)", [boards, boards + rafter, boards + principal], shape=(0, 0, 0, 16, 16, 16), collide=False)

    def brace():
        """The quarter circle, drawn in part 0's cell (z -16..16, y 0..32), cut at y 16 and z 0 into its three cells."""
        RO, RI, CZ = 32.0, 28.5, -16.0
        pieces = []
        for k in range(46):   # below the 45 degree line: flat slabs up the steep part
            y0 = k * 0.5
            ym = y0 + 0.25
            zo = CZ + math.sqrt(RO ** 2 - ym ** 2)
            zi = CZ + max(math.sqrt(max(0.0, RI ** 2 - ym ** 2)), ym)
            if zo - zi > 0.05:
                pieces.append(((zi, y0), (zo, y0 + 0.5)))
        for k in range(46):   # above it: upright slices along the flat part
            d0 = k * 0.5
            dm = d0 + 0.25
            yo = math.sqrt(RO ** 2 - dm ** 2)
            yi = max(math.sqrt(max(0.0, RI ** 2 - dm ** 2)), dm)
            if yo - yi > 0.05:
                pieces.append(((CZ + d0, yi), (CZ + d0 + 0.5, yo)))
        parts = [[], [], []]
        for (z0, y0), (z1, y1) in pieces:
            for ya, yb in ((y0, min(y1, 16)), (max(y0, 16), y1)):
                for za, zb in ((z0, min(z1, 0)), (max(z0, 0), z1)):
                    if yb - ya < 1e-6 or zb - za < 1e-6:
                        continue
                    top, back = ya >= 16, za >= 0
                    p = 0 if not top else 1 if back else 2
                    assert top or back
                    parts[p].append(B((6.25, ya - (16 if top else 0), za + (0 if back else 16)), (9.75, yb - (16 if top else 0), zb + (0 if back else 16)), BLK))
        return parts
    block("brace", "Arch Brace", brace(), shape=(6, 0, 0, 10, 16, 16), collide=False)

    # ================================================================ the guild chamber
    def chamber(left, right):
        x0, x1 = ends(left, right)
        els = [B((x0, 12, 0.6), (x1, 13.4, 15.4), OAK), B((x0, 10.4, 1.4), (x1, 12, 2.4), OAK), B((x0, 10.4, 13.6), (x1, 12, 14.6), OAK), B((x0, 2, 7.4), (x1, 3, 8.6), OAK)]
        for at, on in ((1.2, left), (13.0, right)):
            if on:
                prof = ((0, 1.6, 1.1), (1.6, 3.0, 0.8), (3.0, 6.6, 1.2), (6.6, 9.0, 0.75), (9.0, 12, 1.0))
                els += turned(prof, OAK, at + 0.9, 3.0) + turned(prof, OAK, at + 0.9, 13.0) + [B((at + 0.3, 1.6, 3.0), (at + 1.5, 2.6, 13.0), OAK)]
        y = 13.4
        if left and right:
            els += [B((2, y, 3), (9, y + 0.2, 11), "order_paper"), seal_blob(5.5, y + 0.2, 10, 0.6)] + inkwell(11.6, 5, y) + candle(12, 11.6, y, 5)
        elif left:
            els += [B((2.6, y, 2.6), (8.2, y + 0.2, 10), "order_paper", rot=("y", 22.5, (5.4, y, 6.3))), B((9.4, y, 3.4), (14.4, y + 0.2, 9.8), CRM)] + inkwell(12, 12, y) + \
                [seal_blob(11.8, y + 0.2, 8.6, 0.6), B((11.7, y - 1.6, 8.85), (11.9, y + 0.2, 9.0), MAD)]
        elif right:
            els += [B((3, y, 4), (5.6, y + 1.2, 6.0), OAK), B((2.4, y + 0.1, 4.6), (3.0, y + 1.1, 5.4), OAK)] + [B((5.6, y + 0.4, 4.8), (11, y + 0.8, 5.2), OAK)] + \
                [turned(((y, y + 0.4, 1.6), (y + 0.4, y + 1.0, 0.6), (y + 1.0, y + 5.6, 0.4), (y + 5.6, y + 6.0, 1.0)), GLD, 11, 11)] + \
                [sq(y + 6.0, y + 6.4, 1.0, GLD, 11, 11), sq(y + 6.4, y + 10.0, 0.5, "wax", 11, 11), B((10.92, y + 10.0, 10.92), (11.08, y + 10.5, 11.08), INK)] + \
                [B((2.4, y, 8.6), (7.6, y + 0.2, 13.6), PAP)]
        else:
            els += [B((1.4, y, 3), (7, y + 0.2, 10.6), "order_paper"), B((8.6, y, 4), (14.4, y + 0.2, 11.6), "order_paper", rot=("y", -22.5, (11.5, y, 7.8))),
                    seal_blob(4.2, y + 0.2, 9.4, 0.6), seal_blob(12.6, y + 0.2, 10.6, 0.6)] + inkwell(8, 12.4, y)
        return els
    block("chamber_table", "Guild Chamber Table", run4(chamber), shape=(0, 0, 0.6, 16, 13.4, 15.4))

    def rail(left, right):
        els = [B((0, 0, 6.6), (16, 1.6, 9.4), OAK), B((0, 13.2, 6.8), (16, 14.4, 9.2), OAK), B((-0.01, 14.4, 6.2), (16.01, 15.4, 9.8), OAK)]
        prof = ((1.6, 2.4, 1.1), (2.4, 4.0, 0.7), (4.0, 7.6, 1.15), (7.6, 9.0, 0.6), (9.0, 11.2, 0.8), (11.2, 13.2, 1.0))
        for x in (2, 6, 10, 14):
            if (left and x < 4) or (right and x > 12):
                continue
            els += turned(prof, OAK, x, 8)
        if left:
            els += [B((0, 0, 5.6), (3.4, 15.0, 10.4), OAKV), B((-0.3, 15.0, 5.3), (3.7, 15.8, 10.7), OAK), rnd(15.8, 16.0, 1.2, OAK, 1.7, 8)]
        if right:
            els += [B((12.6, 0, 5.6), (16, 15.0, 10.4), OAKV), B((12.3, 15.0, 5.3), (16.3, 15.8, 10.7), OAK), rnd(15.8, 16.0, 1.2, OAK, 14.3, 8)]
        return els
    block("rail", "Gallery Rail", run4(rail), shape=(0, 0, 6, 16, 16, 10))

    def door_leaf(part):
        els = [B((0, 0, 13.4), (16, 16, 15.6), OAKV), B((0, 0, 15.6), (1.0, 16, 16), IRN)]
        for x in (4, 8, 12):   # the joints between the planks
            els.append(B((x - 0.1, 0, 13.3), (x + 0.1, 16, 13.4), BLK))

        def strap(y):
            out = [B((0, y - 0.7, 13.0), (12.0, y + 0.7, 13.4), IRN)]
            for k in range(8):   # its end split in two scrolls, curved in half-texel slices
                t = k / 7
                for s in (1, -1):
                    yy = y + s * (0.6 + 1.6 * math.sin(math.pi * 0.5 * t))
                    out.append(B((12.0 + k * 0.5, yy - 0.3, 13.0), (12.5 + k * 0.5, yy + 0.3, 13.4), IRN))
            out += [B((15.5, y + s * 2.2 - 0.6, 13.0), (16.0, y + s * 2.2 + 0.6, 13.4), IRN) for s in (1, -1)]
            out += [B((x - 0.3, y - 0.3, 12.8), (x + 0.3, y + 0.3, 13.0), "order_black") for x in (1.5, 4.5, 7.5, 10.5)]
            return out
        if part == 0:
            els += strap(4) + [B((2, 0, 13.0), (14, 0.8, 13.4), IRN)]
            els += [disc_x(12.6, 11.4, 13.0, 13.4, 1.2, IRN), B((12.4, 9.6, 12.6), (12.8, 11.4, 13.0), IRN)]
            els += ring16(12.6, 8.4, 12.4, 1.6, 0.4, 0.4, IRN, "xy", 12)
        elif part == 1:
            for y in (3, 8, 13):
                els += [B((x - 0.3, y - 0.3, 13.0), (x + 0.3, y + 0.3, 13.4), IRN) for x in (2, 6, 10, 14)]
        else:
            els += strap(10)
        return els
    block("door", "Great Oak Door Leaf", [door_leaf(p) for p in range(3)], shape=(0, 0, 13, 16, 16, 16), collide=False)

    chest = [B((2, 0, 3.6), (14, 8, 12.4), OAKV), B((1.8, 0, 3.4), (14.2, 1.0, 12.6), BLK)]
    for k in range(18):   # the lid's barrel top
        z = 3.4 + k * 0.5
        h = 2.8 * math.sqrt(max(0.0, 1 - ((z + 0.25 - 8) / 4.7) ** 2))
        chest.append(B((1.8, 8, z), (14.2, 8.4 + h, z + 0.5), OAK))
        if k in (0, 17) or True:
            for x in (3.2, 11.8):
                chest.append(B((x, 8.0, z - 0.02), (x + 1.0, 8.6 + h, z + 0.52), IRN))
    chest += [B((x, 0.6, 3.3), (x + 1.0, 8.1, 12.7), IRN) for x in (3.2, 11.8)]
    chest += [B((1.6, 7.4, 3.2), (14.4, 8.2, 12.8), IRN), B((7.2, 5.0, 3.0), (8.8, 8.6, 3.4), IRN), B((7.6, 5.6, 2.8), (8.4, 6.6, 3.0), GLD),
              B((1.4, 4.8, 7.2), (1.8, 5.6, 8.8), IRN), B((14.2, 4.8, 7.2), (14.6, 5.6, 8.8), IRN)]
    block("chest", "Iron-Bound Chest", [chest], shape=(1.6, 0, 3, 14.4, 11.2, 13))
