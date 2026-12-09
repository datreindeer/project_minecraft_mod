"""The Library's furniture, its rooms off the reading hall: the scriptorium and bindery, the map room, the lecture room,
the librarian's study and the archive, the observatory, and what stands out of doors.
Calm and scholarly: dark oak, brass, green leather, parchment, slate, honey stone. No blue, no crimson, no purple.
Everything faces north (front to z = 0, the wall of a wall piece behind z = 16); west is x = 0. The textures are this
file's own (``libr_``); the kit of boxes is the Cathedral's.

  python scripts/castle_furniture_library_rooms.py <dir> [name ...]   pictures of the set: a strip a piece, sheet_NN.png
  python scripts/castle_furniture_library_rooms.py --check            the models' own rules

Forms: single part 0 . tall n: part k the k-th cell from the floor . run east-west: part 0 alone, 1 west end, 2 middle,
3 east end . long: part 0 west, 1 east . quad: part 0 lower west, 1 upper west, 2 lower east, 3 upper east.

The pieces (id without ``castle_library_``; * = lit; w = wants a wall behind):
  scriptorium  scribe_desk (hugs the front of its cell) . ink_shelf w . binding_press . sewing_frame (hugs the front) .
               paper_stack . glue_pot*
  map room     map_table run (0 alone: a chart and dividers; 2 dividers and a rule; 3 a magnifying glass) .
               scroll_rack tall w . wall_map quad w
  lecture room lecture_bench run (sitters face north; 0 a notebook, 2 a slate) . lecture_desk . slate_board run w
  study        study_desk long* (the lamp in part 0; the sitter south of it) . glazed_case tall w . chest . strongbox .
               chained_book w
  observatory  telescope tall (eyepiece low at the south) . armillary
  outdoors     garden_bench run . statue tall 3 . sundial (lies on a pier) . herb_label . urn . bee_skep
"""
import math
import random

from PIL import Image, ImageDraw

import castle_furniture_cathedral as C
from castle_furniture_arcane import _patches, _tex
from castle_furniture_hall import flat
from castle_furniture_keep import move
from castle_furniture_melee import _wood

PRE = "castle_library_"
NS, WE, UD = ("north", "south"), ("west", "east"), ("down", "up")
SIDES = NS + WE
_mix = C._mix
OAK, OAK_D, OAK_L = (55, 38, 23), (30, 21, 13), (84, 59, 36)
WRN, WRN_D, WRN_L = (100, 71, 44), (69, 48, 29), (120, 88, 58)
BRS, BRS_D, BRS_L, BRS_H, BRS_K = (176, 140, 54), (134, 100, 34), (214, 182, 88), (240, 220, 140), (92, 66, 22)
IRN, IRN_D, IRN_L = (62, 62, 68), (36, 36, 42), (104, 104, 114)
HON, HON_D, HON_L = (210, 180, 124), (174, 141, 88), (226, 200, 148)
HDK, HDK_D, HDK_L = (174, 141, 88), (150, 118, 70), (194, 162, 106)
SLA, SLA_D, SLA_L = (57, 70, 66), (45, 56, 53), (84, 100, 93)
PAR, PAR_D, PAR_L = (226, 208, 166), (190, 168, 124), (240, 228, 196)
INK, OXB = (58, 44, 36), (124, 38, 30)
FOL = ((38, 66, 36), (52, 84, 44), (70, 104, 58))
SPINES = [(124, 38, 30), (42, 74, 54), (110, 78, 40), (150, 124, 70), (70, 60, 46), (196, 182, 150)]

# the patches of libr_bits: 0 brass 1 dark brass 2 iron 3 ink / 4 paper 5 thread 6 oxblood 7 bottle green /
# 8 tan 9 ochre 10 black-brown 11 dark glass / 12 terracotta 13 chalk 14 sealing wax 15 bone
BITS = [(214, 182, 88), (134, 100, 34), (104, 104, 114), (30, 24, 22), (236, 222, 188), (196, 182, 150), (124, 38, 30), (42, 74, 54),
        (110, 78, 40), (150, 124, 70), (70, 60, 46), (26, 44, 38), (166, 104, 70), (232, 232, 220), (158, 40, 30), (226, 218, 196)]


# ---------------------------------------------------------------- textures

def _metal(base, dark, light):
    """Turned metal: smooth, faint rings, a glint."""
    def fn(x, y, r):
        g = math.sin(y * 0.8 + math.sin(x * 0.4) * 0.8)
        return _mix(base, light, 0.6) if g > 0.86 else _mix(base, dark, 0.5) if g < -0.9 else base
    return fn


def _plate(x, y, r):
    """Iron plates: a seam every eight, a row of rivets along each seam."""
    if x % 8 == 0 or y % 8 == 0:
        return IRN_D
    if (x % 8 in (1, 7) and y % 2 == 1) or (y % 8 in (1, 7) and x % 2 == 1):
        return IRN_L
    return _mix(IRN, IRN_D, 0.3) if (x + y) % 8 in (3, 4) else IRN


def _stone(base, dark, light):
    """Honey stone: soft clouds, a darker bed here and there, a pit."""
    def fn(x, y, r):
        g = math.sin(x * 0.7 + y * 0.5) + math.sin(y * 1.1 - x * 0.45)
        c = light if g > 1.3 else _mix(base, dark, 0.45) if g < -1.4 else base
        return dark if (x * 7 + y * 13) % 47 == 0 else c
    return fn


def _robe(x, y, r):
    """Stone cut in long falling folds."""
    k = (x + (1 if y % 9 > 5 else 0)) % 5
    return HON_L if k == 0 else HON_D if k == 3 else _mix(HON, HON_D, 0.5) if k == 4 else HON


def _volute(x, y, r):
    """A scroll cut in stone: a spiral about (8, 8)."""
    px, py = x + 0.5 - 8, y + 0.5 - 8
    d = math.hypot(px, py)
    if d > 7.6:
        return HDK
    t = (d - (math.atan2(py, px) / (2 * math.pi)) * 3.0) % 3.0
    return HDK_D if t < 1.0 else HON_L if t < 1.6 else HON


def _slate(x, y, r):
    k = (x * 7 + y * 11 + (x ^ y)) % 23
    c = SLA_D if k < 3 else _mix(SLA, SLA_L, 0.35) if k > 20 else SLA
    return _mix(c, SLA_L, 0.3) if (x + y * 3) % 16 in (5, 6) and (x // 4 + y // 5) % 3 == 0 else c      # a smear of old chalk


def _chalk(kind):
    """What is drawn on the slate, clear about it: 0 a circle and its triangle, 1 lines of writing, 2 stars joined."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    w, g = (232, 232, 220, 255), (164, 174, 164, 255)
    if kind == 0:
        d.ellipse((1, 1, 13, 13), outline=w)
        d.line([(7, 1), (12, 10), (2, 10), (7, 1)], fill=g)
        d.point([(7, 7)], fill=w)
    elif kind == 1:
        rng = random.Random(5)
        for row, y in enumerate((2, 5, 8, 11, 14)):
            x = 1 + (row == 0) * 2
            while x < (14 if row < 4 else 8):
                n = rng.choice((2, 3, 3, 4))
                for i in range(min(n, 15 - x)):
                    d.point([(x + i, y)], fill=w if (x + i) % 3 else g)
                if rng.random() < 0.5:
                    d.point([(x, y - 1)], fill=g)
                x += n + 1
    else:
        pts = [(2, 4), (6, 2), (10, 5), (13, 3), (12, 10), (7, 12), (3, 10)]
        d.line(pts[:5], fill=g)
        d.line([pts[2], pts[5], pts[6]], fill=g)
        for i, (x, y) in enumerate(pts):
            d.point([(x, y)], fill=w)
            if i in (1, 4, 5):
                d.point([(x - 1, y), (x + 1, y), (x, y - 1), (x, y + 1)], fill=w)
    return img


def _leather(base, dark, light):
    def fn(x, y, r):
        if (x * 5 + y * 9) % 29 < 2:
            return dark
        return light if (x + y * 3) % 13 == 0 else base
    return fn


def _parch(base, dark, light):
    def fn(x, y, r):
        g = math.sin(x * 0.6 + y * 0.9) + math.sin(y * 0.5 - x * 1.1)
        return light if g > 1.5 else _mix(base, dark, 0.4) if g < -1.6 else base
    return fn


_PARCH = _parch(PAR, PAR_D, PAR_L)


def _writing(x, y, r):
    """A sheet being written: a red initial, lines of ink, the last one half done."""
    if x in (2, 3) and y in (1, 2, 3):
        return OXB
    if 2 <= x <= 13 and y % 2 == 1 and 1 <= y <= 11 and not (y < 4 and x < 5):
        return None if False else (INK if (x * 3 + y * 5) % 7 else _mix(PAR, INK, 0.4)) if not (y == 11 and x > 7) and (x + y * 2) % 6 else PAR
    return _PARCH(x, y, r)


def _page(x, y, r):
    """An open book's two leaves: the gutter down the middle, lines of writing, a red initial."""
    if x in (7, 8):
        return PAR_D
    if (x, y) in ((1, 2), (2, 2), (1, 3), (2, 3)):
        return OXB
    if x in (0, 15) or y in (0, 15):
        return PAR
    if y % 2 == 0 and 2 <= y <= 13 and x not in (6, 9) and (x + y * 3) % 7:
        return _mix(INK, PAR, 0.2)
    return PAR_L


def _wrap(x, y, r):
    """A ream in its wrapper: coarse ochre paper, a fold at each end, the maker's label."""
    if 5 <= x <= 10 and 6 <= y <= 9:
        return _mix(PAR, INK, 0.6) if y == 7 and x in (6, 7, 9) else PAR_L
    if x in (2, 13) or abs(x - 2) == abs(y - 8) and x < 2 or abs(x - 13) == abs(y - 8) and x > 13:
        return (128, 104, 62)
    return (172, 146, 92) if (x * 3 + y * 5) % 7 else (160, 134, 82)


def _map():
    """The great map of the chart table, 48 x 16 (west end, middle, east end; the middle tiles with itself): land to the
    north, a coast, sea with a compass rose, rivers, hills, a town."""
    img = Image.new("RGBA", (48, 16))
    rng = random.Random(4101)
    land, sea, hill, water = (234, 218, 178), (212, 200, 160), (150, 124, 70), (84, 100, 93)
    for X in range(48):
        x = X % 16
        yc = 6.5 + 2.0 * math.sin(2 * math.pi * x / 16) + 1.0 * math.sin(4 * math.pi * x / 16 + 1)
        for y in range(16):
            c = land if y < yc else sea
            if y >= yc and (x * 3 + y * 5) % 13 == 0:
                c = _mix(sea, water, 0.5)
            if abs(y + 0.5 - yc) < 0.75:
                c = INK
            if y < yc - 1 and x == round(11 + math.sin(y * 1.1)) and y > 2:
                c = water                                                   # a river to the coast
            for hx, hy in ((3, 3), (6, 2), (14, 3)):
                if (x, y) in ((hx, hy), (hx - 1, hy + 1), (hx + 1, hy + 1)) and y < yc - 1:
                    c = hill
            if y in (2, 13) and False:
                c = INK
            n = rng.randint(-3, 3)
            img.putpixel((X, y), tuple(max(0, min(255, v + n)) for v in c) + (255,))
    d = ImageDraw.Draw(img)
    d.line([(5, 10), (5, 14)], fill=INK + (255,))                               # the rose
    d.line([(3, 12), (7, 12)], fill=INK + (255,))
    d.point([(4, 11), (6, 11), (4, 13), (6, 13)], fill=BRS_D + (255,))
    d.point([(5, 10)], fill=OXB + (255,))
    d.point([(5, 12)], fill=BRS_L + (255,))
    d.rectangle((39, 4, 41, 6), outline=INK + (255,), fill=OXB + (255,))      # the town
    d.point([(38, 12), (39, 12), (40, 12), (39, 11)], fill=INK + (255,))        # a ship
    d.line([(2, 2), (2, 13)], fill=_mix(PAR, INK, 0.5) + (255,))
    d.line([(45, 2), (45, 13)], fill=_mix(PAR, INK, 0.5) + (255,))
    return [img.crop((i * 16, 0, i * 16 + 16, 16)) for i in range(3)]


def _chart(x, y, r):
    """A sea chart: rhumb lines from a rose, a coast, a ruled edge."""
    if x in (2, 13) or y in (2, 13):
        return _mix(PAR, INK, 0.55) if 2 <= x <= 13 and 2 <= y <= 13 else _PARCH(x, y, r)
    if not (2 < x < 13 and 2 < y < 13):
        return _PARCH(x, y, r)
    yc = 5.5 + 1.6 * math.sin(x * 0.8)
    if abs(y + 0.5 - yc) < 0.7:
        return INK
    if y < yc:
        return (232, 214, 172)
    dx, dy = x - 6, y - 10
    if (dx, dy) == (0, 0):
        return OXB
    if dx == 0 or dy == 0 or abs(dx) == abs(dy):
        return (176, 150, 104)
    return PAR


def _wallmap():
    """The great wall map, 32 x 32 as it is seen (its painted field at 4..27): a realm in its sea, hills, a river, the
    walled city in the middle, a cartouche, a rose. Cut in four as the parts: 0 lower west, 1 upper west, 2 lower east,
    3 upper east (west is the right of what is seen)."""
    img = Image.new("RGBA", (32, 32), PAR + (255,))
    d = ImageDraw.Draw(img)
    sea, land, water, hill = (208, 196, 156), (236, 220, 180), (84, 100, 93), (134, 100, 60)
    d.rectangle((0, 0, 31, 31), fill=sea + (255,))
    for y in range(32):
        for x in range(32):
            if (x * 3 + y * 5) % 13 == 0 and (x + y) % 2:
                img.putpixel((x, y), _mix(sea, water, 0.45) + (255,))
    d.polygon([(8, 9), (12, 6), (17, 7), (22, 6), (26, 10), (25, 15), (27, 19), (23, 23), (18, 22), (14, 25), (9, 22), (10, 17), (6, 14)],
              fill=land + (255,), outline=INK + (255,))
    for hx, hy in ((11, 10), (14, 9), (17, 10), (13, 12), (21, 9), (23, 11)):
        d.point([(hx, hy), (hx - 1, hy + 1), (hx + 1, hy + 1)], fill=hill + (255,))
    d.line([(15, 12), (16, 13), (18, 14), (19, 17), (18, 19), (19, 22)], fill=water + (255,))
    d.line([(12, 20), (14, 19), (15, 17)], fill=_mix(land, INK, 0.35) + (255,))      # a road
    d.rectangle((14, 14, 18, 17), outline=INK + (255,), fill=OXB + (255,))           # the walled city
    d.point([(14, 13), (16, 13), (18, 13)], fill=INK + (255,))
    d.point([(16, 15), (16, 16)], fill=BRS_L + (255,))
    for tx, ty in ((21, 18), (11, 15), (22, 13)):                                    # towns
        d.point([(tx, ty)], fill=OXB + (255,))
    d.rectangle((5, 23, 11, 27), outline=BRS_D + (255,), fill=PAR_L + (255,))        # the cartouche
    d.line([(7, 25), (9, 25)], fill=INK + (255,))
    d.point([(6, 23), (10, 23), (6, 27), (10, 27)], fill=OXB + (255,))
    d.line([(26, 4), (26, 8)], fill=INK + (255,))                                    # the rose
    d.line([(24, 6), (28, 6)], fill=INK + (255,))
    d.point([(26, 4)], fill=OXB + (255,))
    d.point([(26, 6)], fill=BRS_L + (255,))
    d.rectangle((4, 4, 27, 27), outline=_mix(PAR, INK, 0.6) + (255,))
    rng = random.Random(4102)
    px = img.load()
    for y in range(32):
        for x in range(32):
            n = rng.randint(-3, 3)
            px[x, y] = tuple(max(0, min(255, v + n)) for v in px[x, y][:3]) + (255,)
    return {"libr_wallmap_0": img.crop((16, 16, 32, 32)), "libr_wallmap_1": img.crop((16, 0, 32, 16)),
            "libr_wallmap_2": img.crop((0, 16, 16, 32)), "libr_wallmap_3": img.crop((0, 0, 16, 16))}


def _spines():
    """A row of old books, their feet at the image's foot: gilt bands, a vellum label on some. Tiles sideways."""
    rng = random.Random(4107)
    img = Image.new("RGBA", (16, 16))
    x = 0
    while x < 16:
        w = min(rng.choice((1, 1, 2, 2, 2)), 16 - x)
        c = rng.choice(SPINES)
        gilt, label = rng.random() < 0.6, rng.random() < 0.25
        for dx in range(w):
            for y in range(16):
                col = tuple(max(0, v - 22) for v in c) if dx == w - 1 and w > 1 else c
                if gilt and y == 11:
                    col = BRS_L
                if label and y == 13 and w > 1 and dx < w - 1:
                    col = (206, 192, 160) if c != SPINES[5] else OXB
                img.putpixel((x + dx, y), col + (255,))
        x += w
    return img


def _glass(x, y, r):
    """A pane: clear but for a glint or two."""
    if x + y == 9 and 4 <= x <= 5:
        return (176, 196, 182)
    return None


def _glow(x, y, r):
    d = min(1.0, math.hypot(x - 7.5, y - 7.5) / 9)
    return _mix((255, 246, 214), (255, 226, 150), d)


def _shade(x, y, r):
    """Green glass, the lamp behind it."""
    c = _mix((70, 150, 100), (40, 110, 72), min(1.0, y / 11))
    return _mix(c, (120, 190, 140), 0.5) if (x + y * 2) % 11 == 0 else c


def _ember(x, y, r):
    k = (x * 5 + y * 3 + (x ^ y)) % 7
    return (255, 196, 92) if k == 0 else (236, 120, 40) if k < 4 else (150, 52, 24)


def _straw(x, y, r):
    """A coil of straw rope sewn round and round with split bramble."""
    row = y // 2
    if (x + row * 3) % 5 == 0:
        return (156, 122, 60)
    return (212, 178, 100) if y % 2 == 0 else (168, 134, 68)


def _foliage(x, y, r):
    return FOL[(x * 5 + y * 3 + (x ^ y)) % 11 * 3 // 11]


def _sprout(x, y, r):
    """A seedling: a stalk and its first two leaves; clear about it."""
    if x in (7, 8) and y >= 7:
        return FOL[1] if x == 7 else FOL[0]
    for cx in (4.5, 11.5):
        if ((x + 0.5 - cx) / 3.2) ** 2 + ((y + 0.5 - 5) / 2.4) ** 2 <= 1:
            return FOL[2] if y < 5 else FOL[1]
    return None


def _dial(x, y, r):
    """What is cut in the sundial's plate, about (8, 8), 10 across: a ring, the hour lines; clear between."""
    px, py = x + 0.5 - 8, y + 0.5 - 8
    d = math.hypot(px, py)
    if d > 5:
        return None
    if d > 4.3:
        return BRS_K
    a = math.atan2(px, -py) / (math.pi / 6)
    if (3 < d or 1.5 < d and round(a) % 3 == 0) and abs(a - round(a)) * d * 0.52 < 0.4 and py < 1:
        return BRS_K
    return None


def _plaque(x, y, r):
    """A brass plate with an open book raised on it (the book at x 4..11, y 5..10)."""
    c = _metal(BRS_D, BRS_K, BRS)(x, y, r)
    if x in (7, 8) and 6 <= y <= 10:
        return BRS_K if y < 10 else BRS_L
    if 4 <= x <= 11 and (6 <= y <= 9 or y == 5 and x in (4, 5, 6, 9, 10, 11)):
        return BRS if y in (7, 9) and x not in (4, 11) else BRS_H
    if 4 <= x <= 11 and y == 10:
        return BRS_K
    return c


def _textures():
    oak, wrn = _tex(_wood(OAK, OAK_D, OAK_L), 4001, 2), _tex(_wood(WRN, WRN_D, WRN_L), 4002, 2)
    a, b, c = _map()
    t = {"libr_oak_h": oak, "libr_oak_v": oak.transpose(Image.ROTATE_90), "libr_worn_h": wrn, "libr_worn_v": wrn.transpose(Image.ROTATE_90),
         "libr_dark": _tex(_wood((22, 16, 11), (14, 10, 7), (30, 21, 13)), 4003, 1),
         "libr_brass": _tex(_metal(BRS, BRS_D, BRS_L), 4004, 2), "libr_brass_d": _tex(_metal((150, 116, 44), BRS_K, BRS), 4005, 2),
         "libr_iron": _tex(_metal(IRN, IRN_D, IRN_L), 4006, 2), "libr_plate": _tex(_plate, 4007, 2),
         "libr_copper": _tex(_metal((154, 106, 70), (108, 70, 44), (200, 150, 108)), 4008, 2),
         "libr_stone": _tex(_stone(HON, HON_D, HON_L), 4009, 3), "libr_stone_d": _tex(_stone(HDK, HDK_D, HDK_L), 4010, 3),
         "libr_robe": _tex(_robe, 4011, 3), "libr_volute": _tex(_volute, 4012, 2),
         "libr_slate": _tex(_slate, 4013, 2), "libr_chalk_circle": _chalk(0), "libr_chalk_text": _chalk(1), "libr_chalk_stars": _chalk(2),
         "libr_leather": _tex(_leather((44, 84, 58), (28, 58, 40), (66, 110, 78)), 4014, 2),
         "libr_hide": _tex(_leather((104, 66, 38), (74, 46, 26), (130, 88, 54)), 4015, 2),
         "libr_tan": _tex(_leather((170, 132, 84), (134, 100, 60), (194, 158, 108)), 4016, 2),
         "libr_parch": _tex(_PARCH, 4017, 3), "libr_vellum": _tex(_parch((200, 180, 138), (168, 146, 104), (218, 200, 160)), 4018, 3),
         "libr_writing": _tex(_writing, 4019, 2), "libr_page": _tex(_page, 4020, 2), "libr_wrap": _tex(_wrap, 4021, 3),
         "libr_map_a": a, "libr_map_b": b, "libr_map_c": c, "libr_chart": _tex(_chart, 4022, 2),
         "libr_spines": _spines(), "libr_glass": _tex(_glass, 4023, 0), "libr_glow": _tex(_glow, 4024, 0), "libr_shade": _tex(_shade, 4025, 2),
         "libr_ember": _tex(_ember, 4026, 3), "libr_straw": _tex(_straw, 4027, 3), "libr_foliage": _tex(_foliage, 4028, 4),
         "libr_sprout": _tex(_sprout, 4029, 3), "libr_dial": _tex(_dial, 4030, 2), "libr_plaque": _tex(_plaque, 4031, 2),
         "libr_bits": _patches(BITS)}
    t.update(_wallmap())
    return t


# ---------------------------------------------------------------- the kit

PREVIEW = {}        # id -> (kind, wall): how the pictures show the piece
GROUPS = {}         # name -> cells (id, x, y, z, part, turn): pieces shown together, as they are set
OH, OV, WH, WV, DK = "libr_oak_h", "libr_oak_v", "libr_worn_h", "libr_worn_v", "libr_dark"
BR, BD, IR, CU = "libr_brass", "libr_brass_d", "libr_iron", "libr_copper"
ST, SD, RB, SL = "libr_stone", "libr_stone_d", "libr_robe", "libr_slate"
LE, HD, TN, PA, VL = "libr_leather", "libr_hide", "libr_tan", "libr_parch", "libr_vellum"


def _kit(F):
    K = C._kit(F)
    B, rnd, sq = K.B, K.rnd, K.sq

    def block(bid, name, parts, kind="single", wall=False, **kw):
        PREVIEW[PRE + bid] = (kind, wall)
        F.block(PRE + bid, "Library " + name, [flat(p) for p in parts], **kw)

    def bit(lo, hi, i, **kw):
        return B(lo, hi, "libr_bits", uv=K.pat(i), **kw)

    def X(lo, hi, m, **kw):
        """A box of a material, or (a number) of a patch of libr_bits."""
        return bit(lo, hi, m, **kw) if isinstance(m, int) else B(lo, hi, m, **kw)

    def glow(lo, hi, mat="libr_glow"):
        return B(lo, hi, mat, shade=False)

    def plant(foot, w, h, mat, uv=(0, 0, 16, 16)):
        """Two upright planes crossed on the diagonal, shaded."""
        x, y, z = foot
        return [{"from": [x - w / 2, y, z], "to": [x + w / 2, y + h, z], "rotation": {"origin": [x, y, z], "axis": "y", "angle": a},
                 "faces": {f: {"texture": "#" + mat, "uv": list(uv)} for f in NS}} for a in (45, -45)]

    def about(axis):
        """A round lying along x (or z): (a0, a1, the middle's two other coordinates, r, material); ``dot``: the patch of
        the dark heart at its ends (a roll's)."""
        def fn(a0, a1, p, q, r, m, dot=None):
            def bx(dp, dq, rot, lo=None, hi=None, mm=None, **kw):
                lo, hi = a0 if lo is None else lo, a1 if hi is None else hi
                a, b = ((lo, p - dp, q - dq), (hi, p + dp, q + dq)) if axis == "x" else ((p - dp, q - dq, lo), (p + dp, q + dq, hi))
                return X(a, b, m if mm is None else mm, rot=rot, **kw)
            o = (a0, p, q) if axis == "x" else (p, q, a0)
            if r < 1.9:
                els = [bx(r * 0.84, r * 0.84, None), bx(r * 0.84, r * 0.84, (axis, 45, o))]
            else:
                h = r * 0.4142
                els = [bx(h, r, None), bx(r, h, None), bx(h, r, (axis, 45, o)), bx(r, h, (axis, 45, o))]
            if dot is not None:
                lo_f, hi_f = ("west", "east") if axis == "x" else ("north", "south")
                els += [bx(r * 0.3, r * 0.3, None, a0 - 0.03, a0, dot, faces=(lo_f,)), bx(r * 0.3, r * 0.3, None, a1, a1 + 0.03, dot, faces=(hi_f,))]
            return els
        return fn

    def leg(cx, cz, h, mat=OV, y=0.0, r=1.0):
        """A turned leg: a square foot, a neck, a swell, a ring, a square head."""
        prof = [(0, 0.1, 1.0, 0), (0.1, 0.17, 0.7, 1), (0.17, 0.3, 1.05, 1), (0.3, 0.6, 0.8, 1), (0.6, 0.68, 1.12, 1), (0.68, 0.76, 0.72, 1), (0.76, 1, 1.0, 0)]
        return [(rnd if t else sq)(y + a * h, y + b * h, k * r, mat, cx, cz) for a, b, k, t in prof]

    def book(x0, z0, x1, z1, y, h, cov, spine="w"):
        """A closed book lying at y: two boards, a spine on the side named, the leaves' edges set in a little."""
        i = {"w": (0.25, 0.2, 0.2, 0.2), "e": (0.2, 0.2, 0.25, 0.2), "n": (0.2, 0.25, 0.2, 0.2), "s": (0.2, 0.2, 0.2, 0.25)}[spine]
        sp = {"w": ((x0, z0), (x0 + 0.25, z1)), "e": ((x1 - 0.25, z0), (x1, z1)), "n": ((x0, z0), (x1, z0 + 0.25)), "s": ((x0, z1 - 0.25), (x1, z1))}[spine]
        return [X((x0, y, z0), (x1, y + 0.2, z1), cov), X((x0, y + h - 0.2, z0), (x1, y + h, z1), cov),
                X((sp[0][0], y + 0.2, sp[0][1]), (sp[1][0], y + h - 0.2, sp[1][1]), cov),
                B((x0 + i[0], y + 0.2, z0 + i[1]), (x1 - i[2], y + h - 0.2, z1 - i[3]), PA, faces=SIDES)]

    def obook(x0, z0, x1, z1, y, cov=HD, north=False):
        """An open book lying at y: its boards, its leaves, two pages of writing; ``north``: read from the north."""
        mx = (x0 + x1) / 2
        if north:
            return [X((x0, y, z0), (x1, y + 0.3, z1), cov), B((x0 + 0.3, y + 0.3, z0 + 0.3), (x1 - 0.3, y + 0.7, z1 - 0.3), PA, faces=SIDES),
                    B((x0 + 0.3, y + 0.7, z0 + 0.3), (mx, y + 0.7, z1 - 0.3), "libr_page", faces=("up",), uv={"up": (16, 16, 8, 0)}),
                    B((mx, y + 0.7, z0 + 0.3), (x1 - 0.3, y + 0.7, z1 - 0.3), "libr_page", faces=("up",), uv={"up": (8, 16, 0, 0)})]
        return [X((x0, y, z0), (x1, y + 0.3, z1), cov), B((x0 + 0.3, y + 0.3, z0 + 0.3), (x1 - 0.3, y + 0.7, z1 - 0.3), PA, faces=SIDES),
                B((x0 + 0.3, y + 0.7, z0 + 0.3), (mx, y + 0.7, z1 - 0.3), "libr_page", faces=("up",), uv={"up": (0, 0, 8, 16)}),
                B((mx, y + 0.7, z0 + 0.3), (x1 - 0.3, y + 0.7, z1 - 0.3), "libr_page", faces=("up",), uv={"up": (8, 0, 16, 16)})]

    def handle(x, y, z, s):
        """An iron ring on an end: x the face it hangs on, s -1 on a west end, 1 on an east one."""
        a, b = sorted((x + s * 0.3, x + s * 0.6))
        return [B((min(x, x + s * 0.7), y - 0.2, z - 0.4), (max(x, x + s * 0.7), y + 0.5, z + 0.4), IR),
                B((a, y - 2.3, z - 1.3), (b, y - 2, z + 1.3), IR), B((a, y - 2, z - 1.3), (b, y, z - 1), IR), B((a, y - 2, z + 1), (b, y, z + 1.3), IR)]

    def quill(x, y, z, h=4.4, lean=22.5, m=4):
        """A quill standing at (x, y, z), leaning east (or, lean < 0, west)."""
        o = (x, y, z)
        return [X((x - 0.12, y, z - 0.12), (x + 0.12, y + h, z + 0.12), m, rot=("z", -lean, o)),
                X((x - 0.5, y + h * 0.45, z - 0.06), (x + 0.5, y + h, z + 0.06), m, rot=("z", -lean, o))]

    def hourglass(cx, y, cz):
        return [sq(y, y + 0.3, 0.9, BR, cx, cz), sq(y + 2.7, y + 3, 0.9, BR, cx, cz),
                [B((cx + a - 0.12, y + 0.3, cz + b - 0.12), (cx + a + 0.12, y + 2.7, cz + b + 0.12), BR) for a, b in ((-0.7, -0.7), (0.7, -0.7), (0, 0.7))],
                bit((cx - 0.5, y + 0.3, cz - 0.5), (cx + 0.5, y + 1.2, cz + 0.5), 9), bit((cx - 0.2, y + 1.2, cz - 0.2), (cx + 0.2, y + 1.8, cz + 0.2), 15),
                bit((cx - 0.5, y + 1.8, cz - 0.5), (cx + 0.5, y + 2.7, cz + 0.5), 15)]

    K.__dict__.update(block=block, bit=bit, X=X, glow=glow, plant=plant, xrnd=about("x"), zrnd=about("z"), leg=leg, book=book, obook=obook,
                      handle=handle, quill=quill, hourglass=hourglass)
    return K


def register(F):
    F.mats.update(_textures())
    K = _kit(F)
    _maps(K)
    _lecture(K)
    _scriptorium(K)
    _study(K)
    _observatory(K)
    _outdoors(K)


# ---------------------------------------------------------------- the map room

def _maps(K):
    B, block, bit, X, rnd, sq, turn = K.B, K.block, K.bit, K.X, K.rnd, K.sq, K.turn

    def weight(cx, cz, y=15.04):
        return [rnd(y, y + 0.7, 0.8, BR, cx, cz), sq(y + 0.7, y + 1.1, 0.3, BR, cx, cz)]

    def dividers(hx, hz, y=15.05):
        o = (hx, y, hz)
        return [[B((hx - 0.15, y, hz), (hx + 0.15, y + 0.3, hz + 4.4), BR, rot=("y", a, o)), B((hx - 0.08, y + 0.05, hz + 4.4), (hx + 0.08, y + 0.25, hz + 5.6), IR, rot=("y", a, o))] for a in (22.5, -22.5)] + \
            [rnd(y, y + 0.5, 0.5, BR, hx, hz), B((hx - 0.15, y, hz - 1), (hx + 0.15, y + 0.3, hz), BR)]

    # ---- the chart table: a deep top on turned legs, a shelf of rolled maps under it open to the north, drawers to
    # the south; the great map spread over it
    def table(left, right):
        x0, x1 = (1 if left else 0), (15 if right else 16)
        els = [B((0, 13.5, 0), (16, 15, 16), WH), B((x0 - (0.5 if left else 0), 12.9, 0.5), (x1 + (0.5 if right else 0), 13.5, 15.5), OH),
               B((x0, 11.7, 1.2), (x1, 12.9, 1.9), OH), B((x0, 6, 1.2), (x1, 6.8, 14), OH),
               B((x0, 6, 14), (x1, 12.9, 14.8), OH),
               [[B((x, 7.6, 14.8), (x + 6.6, 12.2, 15.1), WH), bit((x + 2.9, 9.5, 15.1), (x + 3.7, 10.3, 15.5), 0)] for x in (1.2, 8.2)]]
        for end, x in ((left, 2), (right, 14)):
            if end:
                els += [K.leg(x, 2.2, 12.9), K.leg(x, 13.8, 12.9), B((x - 0.4, 11.7, 3.2), (x + 0.4, 12.9, 12.8), OH), B((x - 0.4, 2.4, 3.2), (x + 0.4, 3.4, 12.8), OH)]
        rolls = [(3.9, 1.2, PA, 1.4), (6.7, 1.0, VL, 2.2), (9.5, 1.3, VL, 1.5), (12.4, 1.1, PA, 1.9)]
        els += [K.zrnd(z, 13.6, x, 6.8 + r, r, m, dot=3) for x, r, m, z in rolls]
        els += [K.zrnd(1.7, 13.4, 8.1, 9.9, 1.0, PA, dot=3), bit((7.0, 8.8, 2.6), (9.2, 11, 3.2), 6, rot=("z", 45, (8.1, 9.9, 2.6)))]      # one more over them, a ribbon about it
        if left and right:                                                   # alone: a chart and a pair of dividers
            els += [B((2, 15, 2), (14, 15.04, 14), "libr_chart", faces=("up",), uv={"up": (2, 2, 14, 14)}),
                    dividers(9.5, 5), weight(3.2, 3.2), weight(12.8, 12.8)]
            return els
        a, b = (1.6 if left else 0), (14.4 if right else 16)
        els += [B((a, 15, 1.2), (b, 15.04, 14.8), "libr_map_a" if left else "libr_map_c" if right else "libr_map_b", faces=("up",))]
        if left:
            els += [K.zrnd(1.2, 14.8, 1.5, 15.6, 0.7, PA, dot=3), weight(3.4, 2.4), weight(3.4, 13.6)]       # its rolled end
        if right:
            els += [weight(13.4, 2.4), weight(13.4, 13.6),
                    K.ring(15.05, 15.45, 1.7, 0.4, BR, cx=8.5, cz=6), bit((7.4, 15.2, 4.9), (9.6, 15.22, 7.1), 15, faces=("up",)),     # the glass
                    B((8.2, 15.05, 7.6), (8.8, 15.45, 11.6), OH, rot=("y", 22.5, (8.5, 15.05, 6)))]
        if not left and not right:
            els += [dividers(5, 4.5), turn([B((4.5, 15.05, 10.6), (13.5, 15.3, 11.6), WH), bit((4.5, 15.06, 10.55), (5.1, 15.32, 11.65), 0),
                                              bit((12.9, 15.06, 10.55), (13.5, 15.32, 11.65), 0)], "y", 22.5, (9, 15.05, 11.1))]
        return els
    block("map_table", "Map Table", K.run(table), "run", shape=(0, 0, 0, 16, 15, 16))
    GROUPS["map_table3"] = [(PRE + "map_table", i, 0, 0, i + 1, 0) for i in range(3)]

    # ---- the scroll rack: pigeon holes against the wall, nine a cell, rolled maps and scrolls in most of them
    W, H = 14 / 3, 28 / 6
    rack = [K.cut((0, 0, 6.4), (1, 30, 16), OV), K.cut((15, 0, 6.4), (16, 30, 16), OV), K.cut((1, 0, 15.2), (15, 30, 16), OH),
            K.cut((1, 2, 15.15), (15, 30, 15.2), DK, faces=("north",)), B((1, 0, 7), (15, 2, 15.2), OH),
            B((0, 30, 6.2), (16, 30.8, 16), OH), B((0, 30.8, 5.6), (16, 32, 16), WH), B((0, 0, 6.2), (1, 1.2, 6.4), OV), B((15, 0, 6.2), (16, 1.2, 6.4), OV),
            [B((1, 2 + k * H - (0.3 if k else 0), 6.6), (15, 2 + k * H + (0.3 if k < 6 else 0), 15.2), OH) for k in range(7)],
            [K.cut((1 + k * W - 0.3, 2, 6.6), (1 + k * W + 0.3, 30, 15.2), OV) for k in (1, 2)]]
    rng = random.Random(77)
    for row in range(6):
        for col in range(3):
            if (row, col) in ((0, 1), (2, 2), (4, 0), (5, 2)):
                continue
            cx, y = 1 + (col + 0.5) * W, 2 + row * H + 0.3
            kind = rng.choice((0, 1, 1, 2, 2))
            spots = [[(0, 1.5)], [(-0.95, 0.95), (0.95, 0.95)], [(-0.95, 0.9), (0.95, 0.9), (0.1, 0.85)]][kind]
            for n, (dx, r) in enumerate(spots):
                yc = y + r + (1.55 if n == 2 else 0)
                z0, m = 6.5 + rng.random() * 1.3, rng.choice((PA, PA, VL))
                rack.append(K.zrnd(z0, 14.8, cx + dx, yc, r, m, dot=3))
                k = rng.random()
                if k < 0.3:                                                  # a ribbon about it
                    rack.append(K.zrnd(z0 + 0.7, z0 + 1.3, cx + dx, yc, r + 0.12, rng.choice((6, 7))))
                elif k < 0.5 and n < 2 and row:                                # a tag on a thread
                    rack += [bit((cx + dx - 0.06, yc - r - 0.7, z0 - 0.12), (cx + dx + 0.06, yc, z0 - 0.04), 5),
                             bit((cx + dx - 0.5, yc - r - 2, z0 - 0.14), (cx + dx + 0.5, yc - r - 0.7, z0 - 0.04), 4)]
    block("scroll_rack", "Scroll Rack", K.tall(rack, 2), "tall", True, shape=(0, 0, 6, 16, 16, 16))

    # ---- the wall map: a great painted map of the realm in a moulded oak frame, over four cells
    frame = [K.cut((2, 2, 14.6), (30, 4, 16), OH), K.cut((2, 28, 14.6), (30, 30, 16), OH), K.cut((2, 4, 14.6), (4, 28, 16), OV), K.cut((28, 4, 14.6), (30, 28, 16), OV),
             K.cut((1.7, 1.7, 14.2), (30.3, 2.5, 16), WH), K.cut((1.7, 29.5, 14.2), (30.3, 30.3, 16), WH), K.cut((1.7, 2.5, 14.2), (2.5, 29.5, 16), WV), K.cut((29.5, 2.5, 14.2), (30.3, 29.5, 16), WV),
             K.cut((3.5, 3.5, 14.3), (28.5, 4, 14.6), WH), K.cut((3.5, 28, 14.3), (28.5, 28.5, 14.6), WH), K.cut((3.5, 4, 14.3), (4, 28, 14.6), WV), K.cut((28, 4, 14.3), (28.5, 28, 14.6), WV),
             K.cut((4, 4, 15.5), (28, 28, 16), OH), K.cut((12.5, 2.6, 14.35), (19.5, 3.4, 14.6), BR),
             [K.sq(0, 1, 0.01, BR) for _ in ()]]
    parts = [[], [], [], []]
    for e in flat(frame):
        ix, iy = (min(1, int((e["from"][k] + e["to"][k]) / 2 // 16)) for k in (0, 1))
        parts[ix * 2 + iy] += move([e], [-16 * ix, -16 * iy, 0])
    for ix in (0, 1):
        for iy in (0, 1):
            xa, xb, ya, yb = (4, 16, 4, 16) if (ix, iy) == (0, 0) else (4 if not ix else 0, 16 if not ix else 12, 4 if not iy else 0, 16 if not iy else 12)
            parts[ix * 2 + iy].append(B((xa, ya, 15.3), (xb, yb, 15.5), f"libr_wallmap_{ix * 2 + iy}", faces=("north",),
                                        uv={"north": (16 - xb, 16 - yb, 16 - xa, 16 - ya)}))
    block("wall_map", "Wall Map", parts, "quad", True, shape=(0, 0, 14, 16, 16, 16), collide=False)


# ---------------------------------------------------------------- the lecture room

def _lecture(K):
    B, block, bit, X, rnd, sq, turn = K.B, K.block, K.bit, K.X, K.rnd, K.sq, K.turn
    SLOPE = ("x", 22.5, (8, 14.4, 0))                    # the writing shelf: high at the north, falling to the sitter

    # ---- the lecture bench: a seat with a panelled back, and before it its own narrow sloped writing shelf
    def std(x, inner):
        """An end standard, 1.2 thick, its arm rest and cap leaning ``inner`` (1 east, -1 west) a little."""
        a, b = (x, x + 1.5) if inner > 0 else (x - 0.3, x + 1.2)
        return [B((x, 0, 0), (x + 1.2, 1.6, 16), OV), B((x, 1.6, 0), (x + 1.2, 14.2, 1.6), OV), B((x, 1.6, 1.6), (x + 1.2, 13, 3.2), OV),
                B((x, 1.6, 3.2), (x + 1.2, 12.2, 4.6), OV), B((x, 1.6, 4.6), (x + 1.2, 4.6, 8), OV), B((x, 4.6, 4.6), (x + 1.2, 6.6, 6), OV),
                B((x, 1.6, 8), (x + 1.2, 10, 14), OV), B((a, 10, 7.4), (b, 11, 14), WH), B((a, 9.2, 7.4), (b, 10, 8.4), WH),
                B((x, 1.6, 14), (x + 1.2, 18.6, 16), OV), B((a, 18.6, 13.7), (b, 19.4, 16), WH), B((a, 14.2, 0), (b, 15, 1.9), WH)]

    def bench(left, right):
        els = [turn([B((0, 13.7, 0.2), (16, 14.4, 4.5), WH), B((0, 14.4, 4.1), (16, 14.8, 4.5), OH)], *SLOPE),
               B((0, 7, 0.4), (16, 13.4, 1.1), OH), B((0, 12, 0.2), (16, 13.2, 0.4), OH), B((0, 7, 0.2), (16, 8.2, 0.4), OH),
               B((0, 8.2, 0.2), (0.9, 12, 0.4), OV), B((15.1, 8.2, 0.2), (16, 12, 0.4), OV), B((2.2, 8.9, 0.25), (13.8, 11.3, 0.4), WV),
               B((0, 7, 1.1), (16, 7.7, 4.2), OH),                                                                          # a shelf for books under it
               B((0, 6.8, 7.6), (16, 8, 14.6), WH), B((0, 6.2, 7.6), (16, 6.8, 8.6), OH), B((0, 4.8, 8.8), (16, 6.8, 9.6), OH),
               B((0, 1.6, 15.2), (16, 17.4, 16), OH), B((0, 8, 14.6), (16, 9.6, 15.2), OH), B((0, 15.8, 14.6), (16, 17.4, 15.2), OH),
               B((0, 9.6, 14.6), (0.9, 15.8, 15.2), OV), B((15.1, 9.6, 14.6), (16, 15.8, 15.2), OV), B((2.4, 10.8, 14.9), (13.6, 14.6, 15.2), WV),
               B((0, 17.4, 14.2), (16, 18.2, 16), WH)]
        if left:
            els += std(0, 1)
        if right:
            els += std(14.8, -1)
        if not left and not right:                                           # a leg under the middle of a long one
            els += [B((7.4, 0, 8.6), (8.6, 6.2, 15.2), OV), B((7.2, 0, 8), (8.8, 1.2, 15.6), OV), B((7.4, 0, 0.4), (8.6, 7, 1.6), OV), B((7.2, 0, 0.2), (8.8, 1.2, 2.4), OV)]
        if left and right:
            els += turn(K.obook(5.4, 0.7, 10.6, 3.9, 14.4), *SLOPE)
        if not left and not right:
            els += turn([B((5.2, 14.4, 0.7), (10.2, 14.7, 4), WH), B((5.6, 14.7, 1.1), (9.8, 14.72, 3.6), SL, faces=("up",)),
                         B((5.6, 14.72, 1.1), (9.8, 14.73, 3.6), "libr_chalk_text", faces=("up",), uv={"up": (0, 0, 12, 8)}),
                         bit((11, 14.4, 2.6), (12.4, 14.75, 2.95), 13)], *SLOPE)
        return els
    block("lecture_bench", "Lecture Bench", K.run(bench), "run", shape=(0, 0, 0, 16, 16, 16))
    GROUPS["lecture_bench3"] = [(PRE + "lecture_bench", i, 0, 0, i + 1, 0) for i in range(3)]

    # ---- the lecturer's desk: a tall panelled lectern, a brass open book on the side the hall sees, a sloped top
    TOP = ("x", -22.5, (8, 18, 3))
    desk = [B((2, 0, 3), (14, 1.6, 13), OH), B((2.4, 1.6, 3.4), (13.6, 2.6, 12.6), WH), B((3.4, 2.6, 4.4), (12.6, 17, 11.6), OH),
            [B((x, 2.6, z), (x + 1.4, 17, z + 1.4), OV) for x in (2.8, 11.8) for z in (3.8, 10.8)],
            [[B((4.2, y, z), (11.8, y + h, z + 0.5), OH) for z in (3.9, 11.6)] + [B((x, y, 5.2), (x + 0.5, y + h, 10.8), OH) for x in (2.9, 12.6)] for y, h in ((2.6, 2.2), (14.6, 2.4))],
            B((5.2, 5.6, 4.15), (10.8, 13.8, 4.4), WV), B((5.2, 5.6, 11.6), (10.8, 13.8, 11.85), WV),
            B((3.15, 5.6, 6), (3.4, 13.8, 10), WV), B((12.6, 5.6, 6), (12.85, 13.8, 10), WV),
            B((4.5, 8, 3.95), (11.5, 13, 4.15), "libr_plaque", uv={"north": (4.5, 5.5, 11.5, 10.5)}),
            B((2.4, 17, 3.4), (13.6, 18, 12.6), WH), B((2.8, 18, 6.4), (13.2, 19.3, 12.6), OH), B((2.8, 19.3, 9.6), (13.2, 20.7, 12.6), OH),
            turn([B((2, 18, 3), (14, 18.9, 13.4), WH), B((2, 18.9, 3), (14, 19.5, 3.6), OH), K.obook(4.6, 5, 11.4, 10.6, 18.9, north=True),
                  B((3, 18.9, 3.6), (12.4, 19.2, 3.95), WH), bit((12.4, 18.88, 3.58), (13.2, 19.22, 3.97), 0)], *TOP),             # the pointer in the lip
            B((2, 21.5, 11.4), (14, 22.3, 13.6), WH), B((2, 20.7, 12.8), (14, 21.5, 13.6), OH), K.hourglass(4.2, 22.3, 12.5),
            bit((10.6, 22.3, 12), (12.2, 22.7, 13), 13), bit((9.2, 22.3, 12.3), (10.4, 22.6, 12.6), 13)]
    block("lecture_desk", "Lecture Desk", [desk], shape=(2, 0, 3, 14, 16, 13))

    # ---- the slate board: dark slate in an oak frame along the wall, a ledge for chalk under it
    def board(left, right):
        draw = "libr_chalk_circle" if left else "libr_chalk_stars" if right else "libr_chalk_text"
        els = [B((0, 4, 15.5), (16, 28, 16), OH), B((0, 5, 15), (16, 27, 15.5), SL, faces=("north",)),
               B((0, 8, 14.97), (16, 24, 15), draw, faces=("north",), uv={"north": (0, 0, 16, 16)}),
               B((0, 26.4, 14.4), (16, 27.4, 16), OH), B((0, 27.4, 14), (16, 28, 16), WH), B((0, 4, 14.4), (16, 5.4, 16), OH),
               B((0, 3.2, 12.6), (16, 4, 16), WH), B((0, 4, 12.6), (16, 4.5, 13), OH),
               [B((x, 2, 14.4), (x + 1, 3.2, 16), OV) for x in ((2, 13) if left and right else (2,) if left else (13,) if right else (7.5,))]]
        if left:
            els += [B((0, 3.2, 14.2), (1.4, 28, 16), OV), bit((4, 4, 13.6), (6.2, 4.4, 14), 13), bit((6.8, 4, 13.3), (8.6, 4.4, 13.7), 13, rot=("y", 22.5, (7.7, 4, 13.5)))]
        if right:
            els += [B((14.6, 3.2, 14.2), (16, 28, 16), OV), bit((9.6, 4, 13.5), (11.4, 4.4, 13.9), 13)]
        if left == right:
            els += [bit((9.4, 4, 13.2), (12.2, 5, 14.4), 9), bit((3, 4, 13.5), (4.8, 4.4, 13.9), 13)]                            # the sponge
            if not left:
                els += [bit((5.4, 4, 13.7), (7, 4.4, 14.1), 13)]
        return els
    block("slate_board", "Slate Board", K.run(board), "run", True, shape=(0, 2, 14, 16, 16, 16), collide=False)


# ---------------------------------------------------------------- the scriptorium and the bindery

def _scriptorium(K):
    B, block, bit, X, rnd, sq, turn = K.B, K.block, K.bit, K.X, K.rnd, K.sq, K.turn

    # ---- the scribe's desk: a slope on two shaped ends, a rail along its top for ink, pounce and quill
    SL_ = ("x", -22.5, (8, 14, 0))

    def end(x):
        return [B((x - 0.2, 0, 0.4), (x + 1.4, 1.4, 10.8), OV), B((x, 1.4, 3), (x + 1.2, 11, 8.4), OV), B((x, 9, 1.6), (x + 1.2, 13.2, 10.6), OV),
                B((x, 13.2, 3.4), (x + 1.2, 14.8, 10.6), OV), B((x, 14.8, 6.4), (x + 1.2, 16.4, 10.8), OV), B((x, 1.4, 1.8), (x + 1.2, 3, 9.6), OV)]
    desk = [end(0.5), end(14.3), B((1.7, 3, 5), (14.3, 4.2, 6.2), WH), B((1.7, 9.4, 1.6), (14.3, 10.2, 10), OH), B((1.7, 10.2, 9.6), (14.3, 16.4, 10.4), OH),
            turn([B((0.3, 13.2, 0), (15.7, 14, 8.6), WH), B((0.3, 14, 0), (15.7, 14.5, 0.5), OH),
                  B((3.6, 14, 1), (10.6, 14.03, 8), "libr_writing", faces=("up",), uv={"up": (15, 14, 1, 0)}),
                  B((11.2, 14, 2.4), (14.4, 14.03, 6.6), PA, faces=("up",))], *SL_),
            B((0.3, 16.4, 7.8), (15.7, 17.5, 11), WH),
            rnd(17.5, 18, 1.0, BR, 12.6, 9.5), bit((12, 18, 8.9), (13.2, 18.02, 10.1), 3, faces=("up",)),                         # the inkwell
            sq(17.5, 18.6, 0.5, BR, 4, 9.6), K.quill(4, 18.2, 9.6),
            sq(17.5, 19, 0.75, WV, 8.4, 9.6), sq(19, 19.3, 0.85, BR, 8.4, 9.6), bit((8.1, 19.3, 9.3), (8.7, 19.5, 9.9), 1),        # the pounce pot
            K.xrnd(3, 9, 11.0, 4, 0.8, PA, dot=3), K.xrnd(3.6, 10.4, 11.0, 5.9, 0.8, VL, dot=3), K.xrnd(4.4, 9.6, 12.3, 4.9, 0.75, PA, dot=3)]
    block("scribe_desk", "Scribe's Desk", [desk], shape=(0, 0, 0, 16, 16, 11))

    # ---- the ink shelf: two boards on shaped brackets, and what a scribe needs
    def bottle(cx, y, cz, r=0.9, h=2.2, label=True):
        return [sq(y, y + h, r, "libr_bits", cx, cz, uv=K.pat(11)), sq(y + h, y + h + 0.6, r * 0.45, "libr_bits", cx, cz, uv=K.pat(11)),
                sq(y + h + 0.6, y + h + 0.95, r * 0.55, "libr_bits", cx, cz, uv=K.pat(8))] + \
            ([bit((cx - r * 0.7, y + h * 0.25, cz - r - 0.03), (cx + r * 0.7, y + h * 0.75, cz - r), 4, faces=("north",))] if label else [])

    def bracket(x, y):
        return [B((x, y - 1.8, 13.6), (x + 1, y, 16), OV), B((x, y - 1, 11.4), (x + 1, y, 13.6), OV), B((x, y - 2.6, 15), (x + 1, y - 1.8, 16), OV)]
    shelf = [B((0.5, 4, 10.4), (15.5, 4.8, 16), WH), B((0.5, 11, 10.4), (15.5, 11.8, 16), WH), B((1.2, 4.8, 15.4), (14.8, 13.4, 16), OH),
             B((0.8, 13.4, 15), (15.2, 14.2, 16), WH), [bracket(x, y) for x in (2, 13) for y in (4, 11)],
             bottle(3, 4.8, 13), bottle(5.3, 4.8, 12.4, 1.0, 2.6), bottle(7.5, 4.8, 13.2, 0.8, 1.9, False),
             B((10, 4.8, 11.4), (14.4, 5.7, 14.8), PA), turn([B((10.2, 5.7, 11.5), (14.2, 5.9, 14.6), PA)], "y", 22.5, (12.2, 5.7, 13)),
             turn([bit((11, 5.9, 12.6), (12.4, 6.05, 12.9), 2), bit((12.4, 5.9, 12.5), (13.8, 6.15, 13), 15)], "y", 22.5, (12.2, 5.7, 13)),   # the penknife
             rnd(11.8, 14.2, 1.2, "libr_bits", 3.4, 13, uv=K.pat(12)), rnd(14.2, 14.6, 1.35, "libr_bits", 3.4, 13, uv=K.pat(12)),             # the jar of quills
             K.quill(3.6, 13.6, 13.2, 4.6), K.quill(3.2, 13.6, 12.8, 4.2, -22.5), K.quill(3.4, 13.6, 13.4, 5, 0, 15),
             sq(11.8, 13.4, 0.8, BR, 7, 13), sq(13.4, 13.8, 0.6, BR, 7, 13), bit((6.7, 13.8, 12.7), (7.3, 14, 13.3), 1),                      # the sand shaker
             bottle(10, 11.8, 13.2, 1.1, 2.4), bottle(12.6, 11.8, 12.6, 0.8, 1.8)]
    block("ink_shelf", "Ink Shelf", [shelf], wall=True, shape=(0, 2, 10, 16, 16, 16), collide=False)

    # ---- the binding press: a heavy bed on a trestle, two posts, a head, a great wooden screw with an iron bar
    press = [[[B((x, 0, 3), (x + 2.2, 1.6, 13), OH), B((x + 0.4, 1.6, 6.4), (x + 1.8, 10, 9.6), OV), B((x + 0.4, 8, 4.4), (x + 1.8, 10, 11.6), OV)] for x in (1.4, 12.4)],
             B((3.2, 3.6, 7.2), (12.8, 5.2, 8.8), OH),
             B((1, 10, 3), (15, 12, 13), OH), B((1.4, 12, 3.4), (14.6, 12.02, 12.6), WH, faces=("up",)),
             [[B((x, 12, 6.8), (x + 2, 26.4, 9.2), OV), B((x - 0.2, 26.4, 6.6), (x + 2.2, 27, 9.4), WH)] for x in (1.4, 12.6)],
             B((1, 21.6, 6.4), (15, 25.2, 9.6), OH), B((6, 21, 6.6), (10, 21.6, 9.4), WH),
             [rnd(17.2 + i * 0.6, 17.8 + i * 0.6, 1.35 if i % 2 else 1.05, WV) for i in range(7)],                                 # the screw's thread
             rnd(25.2, 26, 1.35, WV), rnd(26, 27.6, 1.9, WH), rnd(27.6, 28.2, 1.2, WV),
             B((1.8, 26.5, 7.7), (14.2, 27.1, 8.3), IR), sq(26.3, 27.3, 0.5, IR, 1.6, 8), sq(26.3, 27.3, 0.5, IR, 14.4, 8),
             B((3.6, 15.5, 4), (12.4, 16.8, 12), OH), rnd(16.8, 17.2, 1.9, IR), B((3.6, 15.9, 7.4), (3.9, 16.4, 8.6), IR), B((12.1, 15.9, 7.4), (12.4, 16.4, 8.6), IR),
             B((4, 12.02, 4.4), (12, 12.4, 11.6), WH), K.book(4.6, 4.8, 11.4, 11.2, 12.4, 1.0, 6), K.book(4.6, 4.8, 11.4, 11.2, 13.4, 0.9, 7),
             K.book(4.6, 4.8, 11.4, 11.2, 14.3, 0.8, 8), B((4, 15.1, 4.4), (12, 15.5, 11.6), WH)]
    block("binding_press", "Binding Press", [press], shape=(1, 0, 2, 15, 16, 14))

    # ---- the sewing frame on the binder's bench: cords stretched from a crossbar, a book half sewn against them
    bench = [B((0, 13.4, 0), (16, 15, 12), WH), [sq(0, 13.4, 0.9, OV, x, z) for x in (1.5, 14.5) for z in (1.5, 10.5)],
             B((2.4, 11.4, 1), (13.6, 13.4, 1.7), OH), B((2.4, 11.4, 10.3), (13.6, 13.4, 11), OH), B((1, 11.4, 2.4), (1.7, 13.4, 9.6), OH), B((14.3, 11.4, 2.4), (15, 13.4, 9.6), OH),
             B((1, 3, 2.4), (2, 4.2, 9.6), OH), B((14, 3, 2.4), (15, 4.2, 9.6), OH), B((2, 3, 5.4), (14, 4.2, 6.6), WH),
             B((5, 11.7, 0.8), (11, 13.1, 1), WH), bit((7.6, 12.1, 0.4), (8.4, 12.7, 0.8), 0),                                     # a drawer
             B((2, 15, 6), (14, 15.7, 11.4), OH), B((4, 15.7, 9.3), (12, 15.9, 9.9), WH),
             [[K.lathe(x, 9.6, [(0, 0.8, 0.9), (0.8, 3.2, 0.55), (3.2, 3.8, 0.8), (3.8, 6.2, 0.5), (7.6, 8.2, 0.75), (8.2, 8.7, 0.4)], OV, 15.7)] for x in (3, 13)],
             B((2, 21.9, 9.1), (14, 23.3, 10.1), OH),
             [bit((x - 0.1, 15.9, 9.5), (x + 0.1, 21.9, 9.7), 5) for x in (5.4, 6.7, 8, 9.3, 10.6)],
             [bit((x - 0.25, 23.3, 9.35), (x + 0.25, 23.7, 9.85), 8) for x in (5.4, 6.7, 8, 9.3, 10.6)],                           # their pegs
             [B((4.8 + i * 0.15, 15.7 + i * 0.45, 6.6), (11.2 - (i % 2) * 0.2, 16.1 + i * 0.45, 9.45), PA) for i in range(4)],     # the gatherings sewn so far
             turn([bit((2.2, 15, 1.2), (6.2, 15.25, 1.8), 15)], "y", -22.5, (4, 15, 1.5)),                                          # the bone folder
             sq(15, 15.3, 0.8, WV, 13.2, 2.6), sq(15.3, 16.5, 0.55, "libr_bits", 13.2, 2.6, uv=K.pat(5)), sq(16.5, 16.8, 0.8, WV, 13.2, 2.6),
             B((8, 15, 1.4), (11.6, 15.6, 4.4), PA), turn([B((8.1, 15.6, 1.5), (11.5, 15.9, 4.3), PA)], "y", -22.5, (9.8, 15.6, 2.9))]
    block("sewing_frame", "Sewing Frame", [bench], shape=(0, 0, 0, 16, 15, 12))

    # ---- the paper stack: a pallet, two wrapped reams tied with string, loose sheets, three rolled hides across
    def ream(x0, z0, x1, z1, y0, y1):
        mx, mz = (x0 + x1) / 2, (z0 + z1) / 2
        return [B((x0, y0, z0), (x1, y1, z1), "libr_wrap"), bit((mx - 0.15, y0, z0 - 0.06), (mx + 0.15, y1 + 0.06, z1 + 0.06), 5),
                bit((x0 - 0.06, y0, mz - 0.15), (x1 + 0.06, y1 + 0.06, mz + 0.15), 5), bit((mx - 0.3, y1 + 0.06, mz - 0.3), (mx + 0.3, y1 + 0.3, mz + 0.3), 5)]
    stack = [[B((x, 0, 1.4), (x + 1.4, 1, 14.6), OH) for x in (1.4, 7.3, 13.2)], [B((1, 1, 1 + i * 3.6), (15, 1.8, 3.8 + i * 3.6), WH) for i in range(4)],
             ream(1.6, 1.6, 8, 9.2, 1.8, 5.6), ream(8.6, 1.4, 14.6, 8.8, 1.8, 5.2),
             B((9, 5.5, 1.9), (14.2, 7.4, 8.4), PA), turn([B((9.1, 7.4, 2), (14.1, 8.1, 8.2), PA)], "y", 22.5, (11.6, 7.4, 5.2)),
             turn([B((9.4, 8.1, 2.4), (13.8, 8.3, 7.8), VL)], "y", -22.5, (11.6, 8.1, 5.2)),
             K.xrnd(1.4, 14.2, 3.4, 11, 1.45, HD, dot=10), K.xrnd(2.2, 14.8, 3.3, 13.5, 1.35, LE, dot=10), K.xrnd(1.8, 13.4, 5.6, 12.2, 1.3, TN, dot=10),
             [K.xrnd(x, x + 0.4, 3.4, 11, 1.55, 5) for x in (4, 11.4)], [K.xrnd(x, x + 0.4, 5.6, 12.2, 1.4, 5) for x in (4.6, 10.6)]]
    block("paper_stack", "Paper Stack", [stack], shape=(1, 0, 1, 15, 10, 15))

    # ---- the glue pot: a small iron stove on three legs, embers behind its grate, a copper pot of glue and its brush
    pot = [[[sq(0, 3, 0.4, IR, *K.polar(2.9, d)), sq(0, 0.5, 0.7, IR, *K.polar(3.3, d))] for d in (60, 180, 300)],
           rnd(2.6, 3.2, 3.2, IR), K.ring(3.2, 6.6, 3.2, 0.5, IR, skip=(0,)), K.ring(6.6, 7.3, 3.5, 1.1, IR),
           K.glow((5.6, 3.2, 5.4), (10.4, 5.4, 10.4), "libr_ember"),
           [B((x, 3.2, 4.8), (x + 0.3, 6.6, 5.2), IR) for x in (6.7, 7.45, 8.25, 9.0)], B((6.6, 4.7, 4.75), (9.4, 5.1, 4.85), IR),
           rnd(7.3, 7.9, 2.2, CU), K.ring(7.9, 10.4, 2.5, 0.4, CU), K.ring(10.4, 10.9, 2.8, 0.5, CU),
           rnd(9.6, 9.62, 2.1, "libr_bits", uv=K.pat(9), faces=("up",)),
           B((10.5, 9.6, 7.6), (12.2, 10.1, 8.4), CU), B((12.2, 9.4, 7.5), (14.6, 10.3, 8.5), WH),
           turn([B((6.7, 9, 6.7), (7.3, 15, 7.3), WV), bit((6.6, 9, 6.6), (7.4, 10.4, 7.4), 1)], "z", 22.5, (7, 9, 7))]
    block("glue_pot", "Glue Pot", [pot], shape=(4, 0, 4, 12, 12, 12), light=6)


# ---------------------------------------------------------------- the study and the archive

def _study(K):
    B, block, bit, X, rnd, sq, turn = K.B, K.block, K.bit, K.X, K.rnd, K.sq, K.turn

    # ---- the librarian's desk: two pedestals of drawers, a knee hole between, green leather let into its top
    desk = [K.cut((0, 13.4, 1), (32, 15, 15), WH), K.cut((0.3, 12.8, 1.3), (31.7, 13.4, 14.7), OH),
            K.cut((2, 15, 2.8), (30, 15.04, 13.2), LE, faces=("up",)),
            K.cut((1.8, 15, 2.6), (30.2, 15.07, 2.8), BR), K.cut((1.8, 15, 13.2), (30.2, 15.07, 13.4), BR),
            B((1.8, 15, 2.8), (2, 15.07, 13.2), BR), B((30, 15, 2.8), (30.2, 15.07, 13.2), BR),
            K.cut((10.6, 3.4, 2), (21.4, 12.8, 2.8), OH), K.cut((12, 5, 1.85), (20, 11.4, 2), WV),
            K.cut((10.6, 10.4, 2.8), (21.4, 12.8, 14.2), OH), K.cut((11.4, 10.7, 14.2), (20.6, 12.5, 14.5), WH),
            bit((13, 11.3, 14.5), (13.7, 11.9, 14.9), 0), bit((18.3, 11.3, 14.5), (19, 11.9, 14.9), 0)]
    for x in (0.6, 21.4):
        desk += [B((x, 1.2, 1.8), (x + 10, 12.8, 14.2), OH), B((x - 0.3, 0, 1.5), (x + 10.3, 1.2, 14.5), OH),
                 [[B((x + 0.8, y, 14.2), (x + 9.2, y + 3.1, 14.5), WH), bit((x + 3.6, y + 1.3, 14.5), (x + 3.9, y + 1.7, 14.8), 1), bit((x + 6.1, y + 1.3, 14.5), (x + 6.4, y + 1.7, 14.8), 1),
                   bit((x + 3.4, y + 1.3, 14.8), (x + 6.6, y + 1.7, 15), 0)] for y in (1.9, 5.6, 9.3)],
                 B((x + 0.4, 1.6, 1.6), (x + 1.8, 12.6, 1.8), OV), B((x + 8.2, 1.6, 1.6), (x + 9.6, 12.6, 1.8), OV),
                 B((x + 1.8, 1.6, 1.6), (x + 8.2, 3.2, 1.8), OH), B((x + 1.8, 11, 1.6), (x + 8.2, 12.6, 1.8), OH), B((x + 2.8, 4.2, 1.65), (x + 7.2, 10, 1.8), WV)]
    desk += [rnd(15.04, 15.7, 1.9, BR, 6, 5), rnd(15.7, 16.3, 1.1, BR, 6, 5), sq(16.3, 21, 0.35, BR, 6, 5), rnd(18, 18.5, 0.7, BR, 6, 5),      # the lamp
             B((2.8, 20.2, 3.2), (9.2, 20.9, 6.8), "libr_shade"), B((3.4, 20.9, 3.6), (8.6, 21.9, 6.4), "libr_shade"), B((4.2, 21.9, 4), (7.8, 22.5, 6), "libr_shade"),
             B((5.2, 22.5, 4.4), (6.8, 22.9, 5.6), BR), K.glow((3.2, 19.9, 3.5), (8.8, 20.2, 6.5)),
             bit((8, 18.2, 5.9), (8.16, 20.2, 6.06), 0), bit((7.9, 17.8, 5.8), (8.26, 18.2, 6.16), 0),
             K.book(10.6, 4.4, 15.2, 10.2, 15.04, 1.2, 6), K.book(10.8, 4.8, 15, 10, 16.24, 1.0, 7, "e"),
             turn(K.book(11, 5.2, 14.6, 9.6, 17.24, 0.9, 8), "y", 22.5, (12.8, 17.24, 7.4)),
             B((19, 15.05, 7), (28, 15.25, 13), HD), B((19.7, 15.25, 7.6), (27.3, 15.3, 12.4), PA, faces=("up",) + SIDES),             # the blotter
             B((21.4, 15.3, 8.2), (26, 15.32, 12.2), "libr_writing", faces=("up",)),
             B((16.8, 15.05, 3.6), (20, 15.13, 5.8), PA), turn([B((17.6, 15.13, 4.4), (20.8, 15.2, 6.6), VL), bit((18.9, 15.2, 5.2), (19.5, 15.36, 5.8), 14)], "y", 22.5, (19.2, 15.13, 5.5)),
             B((22, 15.05, 3.2), (27, 15.5, 5.8), BD), [[sq(15.5, 16.4, 0.7, "libr_bits", x, 4.5, uv=K.pat(11)), sq(16.4, 16.65, 0.8, BR, x, 4.5)] for x in (23.2, 25.8)],
             sq(15.5, 16.2, 0.3, BR, 24.5, 4.5), K.quill(24.5, 16, 4.5, 4.6),
             [[K.ring(15.05, 15.2, 0.75, 0.2, BR, cx=x, cz=9.6), bit((x - 0.45, 15.1, 9.15), (x + 0.45, 15.12, 10.05), 15, faces=("up",))] for x in (29, 30.8)],   # the spectacles
             B((29.7, 15.05, 9.5), (30.1, 15.2, 9.7), BR), B((28.1, 15.05, 9.7), (28.3, 15.2, 12), BR), B((31.5, 15.05, 9.7), (31.7, 15.2, 12), BR)]
    block("study_desk", "Study Desk", C.cells(flat(desk), 2, 0), "long", shape=(0, 0, 1, 16, 15, 15), light=14)
    GROUPS["study_desk2"] = [(PRE + "study_desk", i, 0, 0, i, 0) for i in range(2)]

    # ---- the glazed bookcase: a cupboard of two panelled doors, over it two glazed doors on old books and a curio
    def door(x):
        return [B((x, 2.4, 4.4), (x + 1.3, 12.8, 5), OV), B((x + 5.9, 2.4, 4.4), (x + 7.2, 12.8, 5), OV), B((x + 1.3, 2.4, 4.4), (x + 5.9, 3.8, 5), OH),
                B((x + 1.3, 11.4, 4.4), (x + 5.9, 12.8, 5), OH), B((x + 2, 4.6, 4.6), (x + 5.2, 10.6, 4.9), WV)]

    def glazed(x):
        return [K.cut((x, 15, 7), (x + 1.1, 29.4, 7.6), OV), K.cut((x + 6.1, 15, 7), (x + 7.2, 29.4, 7.6), OV), B((x + 1.1, 15, 7), (x + 6.1, 16, 7.6), OH),
                B((x + 1.1, 28.3, 7), (x + 6.1, 29.4, 7.6), OH), K.cut((x + 3.4, 16, 7.1), (x + 3.8, 28.3, 7.5), OV),
                [B((x + 1.1, y, 7.1), (x + 6.1, y + 0.4, 7.5), OH) for y in (19.9, 24.1)],
                [B((x + 1.1 + i * 2.7, 16.4 + j * 4.2, 7.3), (x + 3.4 + i * 2.7, 19.9 + j * 4.2, 7.3), "libr_glass", faces=("north",),
                   uv={"north": (3, 2, 6, 6.5)}) for i, j in ((0, 2), (1, 0))]]

    def row(x0, x1, y, h, u=0.0, z=9.6):
        return B((x0, y, z), (x1, y + h, 14.6), {"*": DK, "north": "libr_spines", "up": PA}, uv={"north": ((x0 + u) % 16 if (x0 + u) % 16 + (x1 - x0) <= 16 else 0, 16 - h, ((x0 + u) % 16 if (x0 + u) % 16 + (x1 - x0) <= 16 else 0) + (x1 - x0), 16)})
    case = [B((0, 0, 4.8), (16, 2, 16), OH), B((0.4, 2, 5), (15.6, 13, 16), OH), door(0.6), door(8.2),
            bit((6.6, 7.4, 4), (7.2, 8, 4.4), 0), bit((8.8, 7.4, 4), (9.4, 8, 4.4), 0),
            B((0, 13, 3.8), (16, 13.8, 16), WH), B((0, 13.8, 4.4), (16, 14.6, 16), OH),
            K.cut((0, 14.6, 7.2), (1, 30, 16), OV), K.cut((15, 14.6, 7.2), (16, 30, 16), OV), K.cut((1, 14.6, 15.2), (15, 30, 16), OH),
            K.cut((1, 14.6, 15.15), (15, 30, 15.2), DK, faces=("north",)),
            glazed(0.8), glazed(8), B((1, 21.8, 8.4), (15, 22.4, 15.2), OH),
            B((0, 29.4, 7), (16, 30.4, 16), OH), B((0, 30.4, 6.4), (16, 31.2, 16), WH), B((0, 31.2, 5.8), (16, 32, 16), OH),
            row(1.2, 5.6, 14.6, 5.6), row(5.6, 9, 14.6, 4.8, 3), row(11.4, 14.8, 14.6, 5.2, 7),
            K.hourglass(10.2, 14.6, 11),
            row(1.2, 4.4, 22.4, 5), row(8, 12, 22.4, 5.4, 5), row(12, 14.8, 22.4, 4.4, 9),
            turn([row(4.6, 5.8, 22.4, 4.8, 2)], "z", -22.5, (5.8, 22.4, 12)),                                                    # one leaning
            rnd(22.4, 22.8, 0.9, BR, 6.9, 11), sq(22.8, 23.6, 0.25, BR, 6.9, 11), K.zrnd(10.7, 11.3, 6.9, 25, 1.4, BR), bit((6.6, 24.7, 10.6), (7.2, 25.3, 10.7), 1)]  # a small brass instrument
    block("glazed_case", "Glazed Bookcase", K.tall(case, 2), "tall", True, shape=(0, 0, 4, 16, 16, 16))

    # ---- the chest: oak, a slightly domed lid, three iron bands, a brass lock plate and hasp, ring handles
    def band(x):
        a, b = x, x + 1.2
        return [B((a, 0.6, 3.25), (b, 8.6, 3.4), IR), B((a, 0.6, 12.6), (b, 8.6, 12.75), IR), B((a, 8.6, 3.05), (b, 10.4, 3.2), IR), B((a, 8.6, 12.8), (b, 10.4, 12.95), IR),
                B((a, 10.4, 3.05), (b, 10.55, 4), IR), B((a, 10.4, 12), (b, 10.55, 12.95), IR), B((a, 10.4, 3.85), (b, 11.6, 4), IR), B((a, 10.4, 12), (b, 11.6, 12.15), IR),
                B((a, 11.6, 3.85), (b, 11.75, 5.2), IR), B((a, 11.6, 10.8), (b, 11.75, 12.15), IR), B((a, 11.6, 5.05), (b, 12.5, 5.2), IR), B((a, 11.6, 10.8), (b, 12.5, 10.95), IR),
                B((a, 12.5, 5.05), (b, 12.65, 10.95), IR)]
    chest = [B((1, 0, 3), (15, 1.2, 13), OH), B((1.4, 1.2, 3.4), (14.6, 8.6, 12.6), OH), B((1.2, 8.6, 3.2), (14.8, 10.4, 12.8), OH),
             B((1.4, 10.4, 4), (14.6, 11.6, 12), OH), B((1.6, 11.6, 5.2), (14.4, 12.5, 10.8), WH), B((1.2, 8.3, 3.3), (14.8, 8.6, 12.7), DK, faces=SIDES),
             band(2.4), band(7.4), band(12.4),
             B((6.8, 5.2, 3.1), (9.2, 8, 3.25), BR), bit((7.8, 5.8, 3.04), (8.2, 6.6, 3.1), 3), B((7.5, 7, 2.9), (8.5, 9.6, 3.1), BD), bit((7.7, 7.2, 2.7), (8.3, 7.8, 2.9), 0),
             K.handle(1.4, 6.6, 8, -1), K.handle(14.6, 6.6, 8, 1)]
    block("chest", "Chest", [chest], shape=(1, 0, 3, 15, 13, 13))

    # ---- the strongbox: an iron coffer on an oak skid, plates and rivets, corner straps, a heavy brass padlock
    PL = "libr_plate"
    box = [B((2, 0, 3.6), (14, 1.2, 5.6), OH), B((2, 0, 10.4), (14, 1.2, 12.4), OH), B((2.6, 1.2, 3.6), (13.4, 9.6, 12.4), PL),
           B((2.4, 9.6, 3.4), (13.6, 11, 12.6), IR), B((3.2, 11, 4.2), (12.8, 11.6, 11.8), PL),
           [[B((x, 1.2, z), (x + 1.4, 9.6, z + 0.2), IR) for z in (3.4, 12.4)] for x in (2.4, 12.2)],
           [[B((x, 1.2, z), (x + 0.2, 9.6, z + 1.4), IR) for z in (3.4, 11.2)] for x in (2.4, 13.4)],
           [B((3.8, y, 3.42), (12.2, y + 1, 3.6), IR) for y in (2, 7.4)], [B((3.8, y, 12.4), (12.2, y + 1, 12.58), IR) for y in (2, 7.4)],
           [bit((x, y + 0.3, 3.3), (x + 0.4, y + 0.7, 3.42), 2) for y in (2, 7.4) for x in (4.6, 6.4, 9.2, 11)],
           [bit((x, y, 3.28), (x + 0.4, y + 0.4, 3.4), 2) for x in (2.9, 12.7) for y in (2.2, 5.2, 8.2)],
           B((7.3, 6.4, 3.15), (8.7, 10.6, 3.4), IR), B((7.5, 5, 3), (8.5, 5.8, 3.4), IR),                                         # the hasp and its staple
           B((6.9, 2.6, 2.5), (9.1, 4.8, 3.3), BR), B((7.1, 2.4, 2.6), (8.9, 2.6, 3.2), BD), bit((7.8, 3.2, 2.44), (8.2, 4, 2.5), 3),
           B((7.1, 4.8, 2.75), (7.4, 5.9, 3.05), IR), B((8.6, 4.8, 2.75), (8.9, 5.9, 3.05), IR), B((7.1, 5.9, 2.75), (8.9, 6.2, 3.05), IR),
           K.handle(2.6, 7.4, 8, -1), K.handle(13.4, 7.4, 8, 1)]
    block("strongbox", "Strongbox", [box], shape=(2, 0, 3, 14, 12, 13))

    # ---- the chained book: a sloped ledge on brackets against a back board, a great book on it chained to a rail
    LEDGE = ("x", -22.5, (8, 12, 6))
    led = [B((0.5, 7, 15), (15.5, 27.2, 16), OH), B((0, 27.2, 14.4), (16, 28, 16), WH), B((1.8, 18, 14.8), (14.2, 25, 15), WV),
           [[B((x, 7, 13), (x + 1.2, 14, 15), OV), B((x, 9.4, 10.4), (x + 1.2, 13, 13), OV), B((x, 10.8, 7.6), (x + 1.2, 11.9, 10.4), OV)] for x in (2.4, 12.4)],
           turn([B((0.5, 11.2, 6), (15.5, 12, 16.8), WH), B((0.5, 12, 6), (15.5, 12.7, 6.6), OH),
                 K.book(3.4, 6.8, 12.6, 15, 12, 2.2, HD, "e"),
                 [bit((x, 14.2, z), (x + 1.3, 14.26, z + 1.3), 0, faces=("up",) + SIDES) for x in (3.4, 11.3) for z in (6.8, 13.7)],
                 B((3.2, 12.9, 10.2), (4.4, 13.5, 11.6), BR), B((3.3, 13.5, 10.4), (5.6, 14.3, 11.4), BR),                          # the clasp
                 bit((10.6, 14.2, 13.4), (11.4, 14.6, 14.2), 2)], *LEDGE),
           B((1, 25.7, 13.5), (15, 26.3, 14.1), IR), [B((x, 25.5, 14.1), (x + 0.6, 26.5, 15), IR) for x in (1.2, 14.2)],
           B((10.5, 25.2, 13.3), (11.5, 26.8, 14.3), IR, faces=WE + UD), B((10.3, 25.4, 13.2), (11.7, 25.7, 14.4), IR)]
    led += [B((10.7, y, 13.75), (11.3, y + 1.1, 13.95), IR) if i % 2 else B((10.9, y, 13.5), (11.1, y + 1.1, 14.2), IR) for i, y in enumerate([18.6 + k * 0.95 for k in range(7)])]
    block("chained_book", "Chained Book", [led], wall=True, shape=(0, 0, 6, 16, 16, 16))


# ---------------------------------------------------------------- the observatory

def _observatory(K):
    B, block, bit, X, rnd, sq, turn = K.B, K.block, K.bit, K.X, K.rnd, K.sq, K.turn

    # ---- the telescope: a brass tube on a yoke, on an oak tripod; it looks up to the north, the eye is at the south
    P = (8, 21.8, 8)
    T = ("x", 45, P)

    def tube(z0, z1, r, m, dy=0.0, **kw):
        return B((8 - r, P[1] + dy - r, z0), (8 + r, P[1] + dy + r, z1), m, rot=T, **kw)
    scope = [[B((7.4, -1.4, 6.8), (8.6, 16.5, 8), OV, rot=("x", 22.5, (8, 16.5, 7.4))), B((7.3, -1.4, 6.7), (8.7, -0.2, 8.1), BR, rot=("x", 22.5, (8, 16.5, 7.4)))],
             [[B((7.4, -1.4, 8), (8.6, 16.5, 9.2), OV, rot=("z", a, (8, 16.5, 8.6))), B((7.3, -1.4, 7.9), (8.7, -0.2, 9.3), BR, rot=("z", a, (8, 16.5, 8.6)))] for a in (22.5, -22.5)],
             B((4, 6.3, 8.3), (12, 6.9, 8.9), BR), B((7.7, 6.3, 3.4), (8.3, 6.9, 8.6), BR), rnd(6.1, 7.1, 1.1, BR, 8, 8.4),
             rnd(15.2, 17.5, 1.9, OV), rnd(17.5, 18.3, 1.5, BR), sq(18.3, 19.2, 0.6, BR),
             B((5.9, 19.2, 7.3), (10.1, 19.9, 8.7), BR), B((5.9, 19.9, 7.4), (6.5, 23, 8.6), BR), B((9.5, 19.9, 7.4), (10.1, 23, 8.6), BR),
             B((5.5, 21.3, 7.5), (5.9, 22.3, 8.5), BD), B((10.1, 21.3, 7.5), (10.5, 22.3, 8.5), BD),
             tube(-4.4, 12, 1.3, BR), tube(-5, -4.4, 1.6, BD), tube(-5.02, -5, 1.1, 11 if False else "libr_dark", faces=("north",)),
             tube(3.4, 4.2, 1.5, BD), tube(11.2, 12, 1.5, BD), tube(12, 19, 1.0, BD), tube(19, 19.6, 1.2, BR), tube(19.6, 21, 0.7, BR),
             tube(21, 21.02, 0.4, "libr_dark", faces=("south",)),
             tube(0, 8, 0.5, BD, 2.1), tube(1.4, 2, 0.4, BR, 1.5), tube(6, 6.6, 0.4, BR, 1.5)]
    block("telescope", "Telescope", K.tall(scope, 2), "tall", shape=(4, 0, 4, 12, 16, 12))

    # ---- the armillary sphere: a horizon ring and a meridian ring on a brass cradle, the tilted band of the ecliptic
    # within them, a small golden ball on its axis
    cy = 20.0

    def meridian(r, t, w):
        h = r * 0.4142 + 0.01
        o = (8, cy, 8)
        segs = [((8 - w, cy + r - t, 8 - h), (8 + w, cy + r, 8 + h)), ((8 - w, cy - r, 8 - h), (8 + w, cy - r + t, 8 + h)),
                ((8 - w, cy - h, 8 - r), (8 + w, cy + h, 8 - r + t)), ((8 - w, cy - h, 8 + r - t), (8 + w, cy + h, 8 + r))]
        return [B(lo, hi, BR, rot=rot) for lo, hi in segs for rot in (None, ("x", 45, o))]

    def ecliptic(r, t, w):
        """A band about the middle, tilted an eighth of a quarter about the north-south line; its corners in steps."""
        o, h = (8, cy, 8), r * 0.4142
        els = [((8 - h, cy - w, 8 - r), (8 + h, cy + w, 8 - r + t)), ((8 - h, cy - w, 8 + r - t), (8 + h, cy + w, 8 + r)),
               ((8 - r, cy - w, 8 - h), (8 - r + t, cy + w, 8 + h)), ((8 + r - t, cy - w, 8 - h), (8 + r, cy + w, 8 + h))]
        n = 3
        for sx in (-1, 1):
            for sz in (-1, 1):
                for i in range(n):                                           # from the end of a north-south side to the end of an east-west one
                    a, b = h + (r - h) * i / n, h + (r - h) * (i + 1) / n
                    xa, xb = sorted((8 + sx * a, 8 + sx * b))
                    zo = r - (r - h) * (i + 0.5) / n
                    za, zb = sorted((8 + sz * (zo - t / 2 - 0.25), 8 + sz * (zo + t / 2 + 0.25)))
                    els.append(((xa, cy - w, za), (xb, cy + w, zb)))
        return [B(lo, hi, BD, rot=("z", 22.5, o)) for lo, hi in els]
    arm = [rnd(0, 1.2, 4.2, OH), rnd(1.2, 2, 3.2, WH), K.lathe(8, 8, [(2, 3, 2.2), (3, 5.6, 1.2), (5.6, 6.4, 1.7), (6.4, 8.2, 1.0), (8.2, 9, 1.6)], OV),
           rnd(9, 9.8, 1.3, BR), sq(9.8, 12.4, 0.5, BR), [B((8 - 3.2, cy - 7.7, 7.55), (8 + 3.2, cy - 7, 8.45), BR, rot=rot) for rot in (None, ("z", 45, (8, cy, 8)), ("z", -45, (8, cy, 8)))],   # the cradle
           B((0.3, cy - 3.2, 7.55), (1, cy - 0.4, 8.45), BR), B((15, cy - 3.2, 7.55), (15.7, cy - 0.4, 8.45), BR),
           K.ring(cy - 0.4, cy + 0.4, 7, 0.6, BR), meridian(7, 0.6, 0.4), ecliptic(5.9, 0.35, 0.7),
           B((7.8, cy - 6.4, 7.8), (8.2, cy + 6.4, 8.2), BD, rot=("x", 22.5, (8, cy, 8))),
           rnd(cy - 1.3, cy + 1.3, 1.5, ST), sq(27, 28, 0.4, BR), sq(28, 28.5, 0.6, BR)]
    block("armillary", "Armillary Sphere", [arm], shape=(3, 0, 3, 13, 16, 13))


# ---------------------------------------------------------------- out of doors

def _outdoors(K):
    B, block, bit, X, rnd, sq, turn = K.B, K.block, K.bit, K.X, K.rnd, K.sq, K.turn
    VO = "libr_volute"

    # ---- the garden bench: carved stone ends with a scroll, oak slats for seat and back
    def end(x, s):
        """A stone end 2.6 thick from x; s: the side its carved face looks to (-1 west, 1 east)."""
        f = "west" if s < 0 else "east"
        return [B((x - 0.2, 0, 3), (x + 2.8, 1.4, 15), SD), B((x, 1.4, 3.6), (x + 2.6, 7, 14.6), ST), B((x, 7, 11.6), (x + 2.6, 14.6, 14.8), ST),
                B((x, 7, 5.6), (x + 2.6, 9.2, 11.6), ST), B((x - 0.1, 6.4, 3.2), (x + 2.7, 10, 6.8), {"*": ST, f: VO}, uv={f: (0, 0, 16, 16)}),
                B((x - 0.1, 13.8, 11.8), (x + 2.7, 17.2, 15.2), {"*": ST, f: VO}, uv={f: (0, 0, 16, 16)}),
                B((x + 0.3, 2.4, 5), (x + 2.3, 5.6, 13), SD, faces=(f,)) if False else B((x - 0.05 if s < 0 else x + 2.6, 2.6, 5.2), (x if s < 0 else x + 2.65, 5.6, 13), SD, faces=(f,))]

    def gbench(left, right):
        a, b = (2.6 if left else 0), (13.4 if right else 16)
        els = [[B((a, 7, z), (b, 8, z + 2.3), WH) for z in (4.2, 6.9, 9.6)],
               [B((a, y, 13), (b, y + 2.3, 13.9), WH) for y in (9.6, 12.4)], B((a, 15.2, 12.6), (b, 16.6, 14.2), WH)]
        if left:
            els += end(0, -1)
        if right:
            els += end(13.4, 1)
        if not left and not right:                                           # a stone foot and an oak stay under the middle of a long one
            els += [B((6.4, 0, 4.6), (9.6, 1.2, 14.4), SD), B((6.8, 1.2, 5), (9.2, 6.2, 14), ST), B((7, 6.2, 4.4), (9, 7, 12), OH), B((7.2, 6.2, 13.9), (8.8, 16, 14.7), OV)]
        return els
    block("garden_bench", "Garden Bench", K.run(gbench), "run", shape=(0, 0, 3, 16, 10, 15))

    # ---- the statue: a scholar in honey stone on a low moulded base, an open book in his left hand before the
    # chest, the right raised with a quill; a bearded head under a soft cap. He looks north.
    R = {"*": RB, "up": ST, "down": ST}

    def b(x0, y0, z0, x1, y1, z1, m=R, **kw):
        return B((8 + x0, y0, 8 + z0), (8 + x1, y1, 8 + z1), m, **kw)
    ARM = ("x", -45, (12.5, 26.4, 7))
    BK = ("x", 22.5, (8, 27, 4.4))
    man = [b(-5.4, 0, -5.4, 5.4, 1.4, 5.4, SD), b(-4.9, 1.4, -4.9, 4.9, 2.6, 4.9, ST), b(-4.4, 2.6, -4.4, 4.4, 4, 4.4, SD),
           b(-4.2, 4, -3.2, 4.2, 7.5, 3.4), b(-3.9, 7.5, -3, 3.9, 12.5, 3.1), b(-3.6, 12.5, -2.8, 3.6, 17.5, 2.9), b(-3.3, 17.5, -2.6, 3.3, 22, 2.7),     # the robe to the ground
           b(-3, 4, -3.7, -1.8, 13, -3.2), b(-0.6, 4, -3.8, 0.7, 16, -3.2), b(1.9, 4, -3.7, 3.1, 11, -3.2), b(-1.6, 4, -3.5, -0.8, 9, -3.2),              # folds before
           b(1, 4, -3.5, 1.7, 8, -3.2), b(-2.4, 4, 3.4, -1.2, 14, 3.8), b(0.8, 4, 3.4, 2.2, 17, 3.8), b(-0.6, 4, 3.4, 0.2, 10, 3.7),                       # and behind
           b(-2.6, 4, -4.3, -0.9, 4.9, -3.2, SD), b(0.9, 4, -4.3, 2.6, 4.9, -3.2, SD),                                                                     # his shoes
           b(-3.5, 21.4, -2.9, 3.5, 22.4, 3, SD), b(0.6, 17.6, -3.05, 1.4, 21.4, -2.6, SD), b(0.4, 16.8, -3.1, 1.6, 17.6, -2.6, SD),                       # a girdle, its end and tassel
           b(-3.6, 22.4, -2.5, 3.6, 28, 2.6), b(-3.9, 28, -2.6, 3.9, 31.2, 2.7), b(-3.2, 31.2, -2.2, 3.2, 32.3, 2.4), b(-1.3, 32.3, -1.3, 1.3, 33.4, 1.4, ST),
           b(-1.7, 28.6, -2.9, 1.7, 31.4, -2.6, SD), b(-2.6, 30, 2.7, 2.6, 32.6, 3.3),                                                                      # a collar, a hood on his back
           # the left arm (west) and the book
           b(-5.3, 25, -1.7, -3.6, 31, 1.7), b(-5.3, 24.4, -4.4, -3.5, 26.6, -1.7), b(-5.5, 21, -3.8, -3.4, 24.4, -1.2), b(-5.3, 19.2, -3.2, -3.6, 21, -1.4),
           turn([b(-4.6, 26.6, -6, 1.8, 27.4, -2.4, SD), b(-4.3, 27.4, -5.8, -1.6, 28.1, -2.6, ST), b(-1.2, 27.4, -5.8, 1.5, 28.1, -2.6, ST),
                 b(-1.6, 27.4, -5.8, -1.2, 27.7, -2.6, ST),
                 [b(x, 28.1, z, x + 1.9, 28.13, z + 0.3, SD, faces=("up",)) for x in (-3.9, -0.8) for z in (-5.3, -4.6, -3.9, -3.2)]], *BK),
           b(-4.6, 25.6, -5.2, -2.8, 26.4, -4.2, ST), [b(x, 25.9, -5.9, x + 0.38, 27.3, -5.4, ST) for x in (-4.5, -4.02, -3.54, -3.06)], b(-4.9, 26.2, -4.6, -4.5, 27.5, -3.8, ST),   # the hand under it: fingers, thumb
           # the right arm (east), raised, and the quill
           b(3.6, 25.4, -1.7, 5.3, 31, 1.7), b(3.5, 21.6, -2.6, 5.5, 25.4, 0.8), b(3.7, 20, -2.2, 5.3, 21.6, 0.4),
           turn([b(3.7, 25.6, -1.8, 5.3, 31.2, -0.2), b(3.9, 31.2, -1.7, 5.1, 32.2, -0.3, ST), b(3.8, 32.2, -1.9, 5.2, 33.4, -0.4, ST),
                 [b(x, 33.4, -1.9, x + 0.4, 34, -1.1, ST) for x in (3.85, 4.75)], b(4.3, 33.4, -0.9, 4.7, 34.1, -0.4, ST),
                 b(4.34, 33.2, -1.5, 4.66, 39.2, -1.18, ST), b(4.42, 35.6, -2, 4.58, 39.6, -0.7, ST)], *ARM),
           # the head
           b(-2, 33.4, -2, 2, 38.4, 2.1, ST), b(-2.35, 33.4, -0.4, 2.35, 37.2, 2.5, RB), b(-1.9, 31.4, -2.7, 1.9, 34.8, -1.7, RB), b(-1.2, 29.8, -2.6, 1.2, 31.4, -1.9, RB),
           b(-1.45, 34.8, -2.35, 1.45, 35.4, -1.9, RB), b(-0.45, 35.2, -2.7, 0.45, 36.7, -2, ST), b(-2.1, 36.9, -2.3, 2.1, 37.5, -1.9, ST),
           b(-1.5, 36.2, -2.03, -0.6, 36.9, -1.98, SD, faces=("north",)), b(0.6, 36.2, -2.03, 1.5, 36.9, -1.98, SD, faces=("north",)),
           b(-0.6, 34.2, -2.72, 0.6, 34.5, -2.66, SD, faces=("north",)),
           b(-2.6, 38.4, -2.6, 2.6, 39.5, 2.7, SD), b(-2.3, 39.5, -2.2, 2.6, 40.8, 2.9, ST), b(-1.2, 40.8, -1.4, 2.8, 41.6, 2.9, ST), b(1.6, 39.2, 0.4, 3.3, 40.8, 3.2, ST)]
    block("statue", "Scholar's Statue", K.tall(man, 3), "tall3", shape=(3, 0, 3, 13, 16, 13))

    # ---- the sundial: a moulded cap for a pier, a brass plate cut with the hours, a gnomon rising to the north
    G = ("x", 45, (8, 1.9, 10.6))
    sun = [B((3, 0, 3), (13, 0.8, 13), ST), B((3.5, 0.8, 3.5), (12.5, 1.5, 12.5), SD), rnd(1.5, 1.9, 4.9, BR),
           B((3, 1.9, 3), (13, 1.92, 13), "libr_dial", faces=("up",), uv={"up": (3, 3, 13, 13)}),
           B((7.8, 1.9, 4.4), (8.2, 2.4, 10.6), BD, rot=G), B((7.8, 1.9, 6.3), (8.2, 5.2, 7.4), BD), B((7.8, 1.9, 7.4), (8.2, 4.2, 8.4), BD), B((7.8, 1.9, 8.4), (8.2, 3.2, 9.4), BD),
           B((7.8, 1.9, 9.4), (8.2, 2.3, 10.2), BD)]
    block("sundial", "Sundial", [sun], shape=(3, 0, 3, 13, 4, 13), collide=False)

    # ---- the herb label: an oak stake with a slate tied to it, a seedling in a little pot beside it
    herb = [B((6.1, 0, 8.6), (6.9, 6.6, 9.3), OV), B((6.3, 6.6, 8.7), (6.7, 7.2, 9.2), OV),
            B((5, 3.8, 8.2), (8, 6.2, 8.6), SL), bit((5.5, 5.2, 8.17), (7.5, 5.4, 8.2), 13, faces=("north",)), bit((5.5, 4.5, 8.17), (6.9, 4.7, 8.2), 13, faces=("north",)),
            bit((6, 5.7, 8.1), (7, 5.95, 9.4), 5),
            rnd(0, 2.2, 1.3, "libr_bits", 9.4, 7, uv=K.pat(12)), rnd(2.2, 2.9, 1.6, "libr_bits", 9.4, 7, uv=K.pat(12)),
            rnd(2.7, 2.72, 1.2, "libr_bits", 9.4, 7, uv=K.pat(10), faces=("up",)), K.plant((9.4, 2.7, 7), 3.2, 3.6, "libr_sprout")]
    block("herb_label", "Herb Label", [herb], shape=(5, 0, 5, 11, 8, 11), collide=False)

    # ---- the urn: honey stone on a square foot, a clipped ball of box in it
    FO = "libr_foliage"
    urn = [sq(0, 1.6, 4.8, ST), sq(1.6, 2.5, 4, SD), rnd(2.5, 3.8, 2.9, ST), rnd(3.8, 6.8, 1.9, ST), rnd(6.8, 7.8, 2.7, SD),
           rnd(7.8, 9.4, 3.5, ST), rnd(9.4, 12.6, 4.8, ST), rnd(12.6, 15, 5.3, ST), rnd(15, 15.9, 6, SD), rnd(15.9, 16.8, 5.4, ST),
           rnd(16.8, 18.6, 4.4, FO), rnd(18.6, 20.4, 5.4, FO), rnd(20.4, 24.6, 5.9, FO), rnd(24.6, 26.4, 5.2, FO), rnd(26.4, 27.6, 4, FO), rnd(27.6, 28.3, 2.4, FO)]
    block("urn", "Garden Urn", [urn], shape=(3, 0, 3, 13, 16, 13))

    # ---- the bee skep: coils of straw narrowing to a dome, on a low three-legged stand with an alighting board
    SW = "libr_straw"
    skep = [[sq(0, 5, 0.6, OV, *K.polar(4, d)) for d in (0, 120, 240)], rnd(5, 6, 5.8, WH), B((5.6, 5.4, 0.4), (10.4, 6, 2.4), WH),
            rnd(6, 8.2, 5.1, SW), rnd(8.2, 10.4, 5.4, SW), rnd(10.4, 12.2, 5.0, SW), rnd(12.2, 13.8, 4.3, SW), rnd(13.8, 15, 3.3, SW), rnd(15, 15.9, 2.2, SW),
            rnd(15.9, 16.5, 1.0, SW),
            bit((7.1, 6, 2.86), (8.9, 7.3, 2.9), 3, faces=("north",)), bit((7.5, 7.3, 2.86), (8.5, 7.7, 2.9), 3, faces=("north",)),
            bit((6.4, 6, 1.2), (6.8, 6.3, 1.7), 9), bit((9.6, 8.6, 2.3), (10, 8.9, 2.6), 9)]                                       # two bees
    block("bee_skep", "Bee Skep", [skep], shape=(2, 0, 2, 14, 16, 14))


# ---------------------------------------------------------------- pictures and checks

def _load():
    import sys
    from pathlib import Path
    sys.path.insert(0, str(Path(__file__).parent))
    import gen_castle_furniture as G
    F = G.load()
    return G, F, sys.modules["castle_furniture_library_rooms"]


def pictures(out, only):
    """A strip a piece (front, right and back, then its other forms), a strip a group, and sheets of twelve pieces, each
    from the front and from the right. Nothing is written but into ``out``."""
    from pathlib import Path
    import registry_models as rm
    G, F, me = _load()
    mats = dict(F.mats)
    out = Path(out)
    out.mkdir(parents=True, exist_ok=True)
    T = 310

    def strip(tiles, path, t=T):
        img = Image.new("RGB", (len(tiles) * t, t + 20), (58, 54, 60))
        d = ImageDraw.Draw(img)
        for n, (label, tile) in enumerate(tiles):
            img.paste(tile, (n * t + 5, 5), tile)
            d.text((n * t + 9, t + 2), label, fill=(240, 230, 200))
        img.save(path)
    sheet = []
    for bid, (kind, wall) in me.PREVIEW.items():
        name = bid[len(PRE):]
        if only and name not in only:
            continue
        n = len(F.blocks[bid]["parts"])
        scenes = {k: [(bid, *c) for c in cs] for k, cs in C._scenes(kind).items() if any(c[3] < n for c in cs)}
        first = next(iter(scenes))
        tiles = [((k + " " + v).strip(), C._draw(F, rm, mats, cs, C.VIEWS[v], wall, size=460)) for k, cs in scenes.items()
                 for v in (("front", "right", "above") if wall else ("front", "right", "back", "above") if k == first else ("front", "back"))]
        strip(tiles, out / f"{name}.png", 470)
        big = max(scenes.values(), key=len) if kind == "run" else scenes[first]
        sheet.append((name, [C._draw(F, rm, mats, big, C.VIEWS[v], wall) for v in ("front", "right")]))
    for name, cs in me.GROUPS.items():
        if not only or name in only:
            strip([(name + " " + v, C._draw(F, rm, mats, cs, C.VIEWS[v], size=460)) for v in ("front", "right", "back")], out / f"group_{name}.png", 470)
    if not only:
        for s in range(0, len(sheet), 12):
            page = sheet[s:s + 12]
            img = Image.new("RGB", (6 * T, ((len(page) + 2) // 3) * (T + 20)), (58, 54, 60))
            d = ImageDraw.Draw(img)
            for n, (label, (a, b)) in enumerate(page):
                x, y = n % 3 * 2 * T, n // 3 * (T + 20)
                img.paste(a, (x + 5, y + 5), a)
                img.paste(b, (x + T + 5, y + 5), b)
                d.text((x + 9, y + T + 2), label, fill=(240, 230, 200))
            img.save(out / f"sheet_{s // 12 + 1:02d}.png")
    print(f"{len(sheet)} pieces and {len(me.GROUPS)} groups drawn to {out}")


def check():
    """The models' own rules: boxes in bounds and the right way round, uv in the tile, at most four parts, a sane shape,
    light only where something burns, a leaning piece flat against its wall, no libr_ texture unused."""
    G, F, me = _load()
    ids = [b for b in F.blocks if b.startswith(PRE) and b in me.PREVIEW]
    assert ids and set(ids) == set(me.PREVIEW), set(ids) ^ set(me.PREVIEW)
    boxes = 0
    for bid in ids:
        b, s = F.blocks[bid], F.blocks[bid]["shape"]
        assert b["name"].startswith("Library "), bid
        assert all(0 <= v <= 16 for v in s) and all(s[k] < s[k + 3] for k in range(3)), (bid, s)
        for i, els in enumerate(b["parts"]):
            assert els and len(els) <= 400, (bid, i, len(els))
            for e in els:
                boxes += 1
                assert all(-16 <= v <= 32 for v in e["from"] + e["to"]) and all(a <= c for a, c in zip(e["from"], e["to"])), (bid, i, e)
                assert sum(a < c for a, c in zip(e["from"], e["to"])) >= 2, (bid, i, e)
                assert all(0 <= v <= 16 for f in e["faces"].values() for v in f["uv"]), (bid, i, e)
                assert e.get("rotation", {}).get("angle", 0) in (-45, -22.5, 0, 22.5, 45), (bid, i, e)
                if me.PREVIEW[bid][1] and "rotation" not in e:
                    assert e["to"][2] <= 16, (bid, i, e)
        assert bool(b["light"]) == any(e.get("shade") is False for els in b["parts"] for e in els), bid + ": light and what burns do not agree"
    own = sorted(n for n in F.mats if n.startswith("libr_"))
    unused = [n for n in own if not any(n in F.used(p, F.blocks[bid]["extra"]) for bid in ids for p in F.blocks[bid]["parts"])]
    assert not unused, unused
    print(f"{len(ids)} pieces, {sum(len(F.blocks[b]['parts']) for b in ids)} models, {boxes} boxes, {len(own)} own textures: the models are sound")
    for bid in ids:
        b = F.blocks[bid]
        print(f"  {bid}: parts {len(b['parts'])} ({'/'.join(str(len(p)) for p in b['parts'])} boxes), shape {b['shape']}, light {b['light']}, collide {b['collide']}")


if __name__ == "__main__":
    import sys
    if "--check" in sys.argv:
        check()
    else:
        pictures(sys.argv[1], set(sys.argv[2:]))
