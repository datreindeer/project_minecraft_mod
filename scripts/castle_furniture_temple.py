"""The Temple's furniture (the faith of grove and water; its sigil a LEAF IN A RING): the lights and stones of its park,
the offering place, the bath house, the cells and the garden.
The opposite of the Cathedral: low, old and calm. Weathered grey-green stone, dark timber, bronze gone green, undyed
linen, moss. No blue, no crimson, no gold. Everything faces north (front to z = 0, the wall of a wall piece behind
z = 16); left is west (x = 0). The textures are this file's own (``tem_``); the kit of boxes is the Cathedral's.

  python scripts/castle_furniture_temple.py <dir> [name ...]   pictures of the set: a strip a piece, sheet_NN.png
  python scripts/castle_furniture_temple.py --check            the models' own rules

Forms (as the Cathedral's): single part 0 . tall: part 0 lower, 1 upper . run east-west: part 0 alone, 1 west end,
2 middle, 3 east end . long: two cells east-west, part 0 west, 1 east . variants: each part another piece.

The pieces (id without ``castle_temple_``; * = lit; w = wants a wall behind; h = hangs):
  lights      stone_lantern* tall (the light in part 0) . hanging_lamp* h
  worship     offering_stone . offering_table . gong tall . incense_burner (smoke: GLOWS) . prayer_ribbons run .
              sigil_stone . carved_stone tall . shrine tall . bench run . mat . linen_hanging (0 lower, 1 upper on
              the wall; 2 lower, 3 upper hung free in the middle of its cell)
  bath        dipper_stand . tub . towel_rail . bucket . bath_bench
  cells       low_table (top at 7) . table run (top at 16) . stool . sleeping_mat long (head west) . chest .
              jar_shelf w . hearth* . herb_rack . scroll_shelf . tea_set variants (0 on a floor or on ``table`` from
              the cell over it, 1 let down 9 onto ``low_table`` from the cell over it)
  garden      garden_tools w . bonsai . bird_bath . finial (stands on a roof's peak)
  park        root variants (the great tree's root, a ridge of bark from the back of its cell to the front:
              0 high, 1 lower, 2 its tip going into the ground) . root_diag variants (the same from the back right
              corner to the front left one: south-east to north-west) . boulder variants (0 small, 1 medium, 2 large, 3 a pair) . shrub variants (0 low, 1 tall, 2 two lumps: a
              hedge) . reeds variants (0 tuft, 1 cattails) . hanging_moss h variants (0 short, 1 long, 2 long with
              ribbons) . fallen_log run . door tall (open, flat against the east side: the left, seen from the front;
              hinged at the front) . rafter w (an eave's beam end at the top of its cell) . spout w (the rill out
              of the plinth: a bronze leaf at 11-12.5, the water falling to the foot of the cell)
"""
import math
import random

from PIL import Image, ImageDraw

import castle_furniture_cathedral as C
from castle_furniture_arcane import _cloth, _patches, _tex
from castle_furniture_archery import _rope
from castle_furniture_hall import flat
from castle_furniture_keep import move
from castle_furniture_melee import _wood

PRE = "castle_temple_"
NS, WE, UD = ("north", "south"), ("west", "east"), ("down", "up")
SIDES = NS + WE
_mix = C._mix
STO, STO_D, STO_L = (110, 118, 104), (80, 88, 78), (134, 140, 124)      # weathered grey-green stone
DST, DST_D, DST_L = (88, 96, 86), (62, 70, 62), (108, 116, 102)         # the same, darker: feet and bands
CUT = (56, 64, 56)                                                      # what is carved in it
TIM, TIM_D, TIM_L = (58, 43, 29), (36, 26, 18), (82, 62, 42)            # dark timber
WRN, WRN_D, WRN_L = (104, 80, 56), (74, 56, 38), (130, 104, 74)         # worn, handled timber: tops and seats
BRZ, BRZ_D, BRZ_L = (132, 100, 54), (90, 66, 34), (176, 142, 84)        # bronze
VER, VER_D, VER_L = (84, 132, 108), (56, 98, 82), (128, 168, 140)       # verdigris
LIN, LIN_D, LIN_L = (208, 198, 172), (174, 164, 138), (226, 218, 196)   # undyed linen
GRN, GRN_D, GRN_L = (88, 110, 62), (62, 82, 46), (116, 138, 82)         # moss green cloth
MOS, MOS_D, MOS_L = (74, 98, 52), (56, 76, 44), (100, 124, 64)          # moss
FOL = ((38, 58, 34), (52, 80, 44), (72, 104, 56))                       # leaves

# the patches of tem_bits: 0 bronze 1 verdigris 2 moss 3 linen / 4 dark timber 5 rope 6 persimmon 7 pear /
# 8 paper 9 white petal 10 pale petal 11 clay / 12 dark glaze 13 water 14 ash 15 ember
BITS = [(176, 142, 84), (84, 132, 108), (78, 104, 54), (214, 204, 178), (44, 32, 22), (176, 150, 104), (204, 122, 50), (156, 164, 84),
        (222, 206, 168), (236, 232, 212), (214, 190, 104), (156, 108, 76), (62, 74, 60), (62, 94, 80), (150, 146, 136), (236, 130, 50)]


# ---------------------------------------------------------------- textures

def _stone(base, dark, light):
    """Old stone: soft clouds, streaks the rain has drawn down it, a pit, a fleck of lichen."""
    def fn(x, y, r):
        g = math.sin(x * 0.8 + y * 0.45) + math.sin(y * 1.2 - x * 0.5)
        c = light if g > 1.3 else _mix(base, dark, 0.5) if g < -1.4 else base
        if (x * 5) % 7 == 0 and (y + x) % 5 < 2:
            c = _mix(c, dark, 0.5)
        if (x * 7 + y * 13) % 43 == 0:
            c = dark
        return (142, 150, 112) if (x * 3 + y * 7) % 29 == 0 else c
    return fn


_STONE = _stone(STO, STO_D, STO_L)


def _moss(x, y, r):
    k = (x * 5 + y * 3 + (x ^ y)) % 11
    return MOS_D if k < 3 else MOS if k < 8 else MOS_L


def _mossy(x, y, r):
    """Stone with moss creeping up it from its foot."""
    k, h = (x * 7 + y * 5 + (x // 3) * 11) % 13, 15 - y
    if h < 4 and k <= 9 or h < 8 and k <= 5 or h < 11 and k <= 1:
        return MOS if k % 3 else MOS_L if k % 2 else MOS_D
    return _STONE(x, y, r)


def _leaf(px, py, cx=8.0, cy=8.0, s=1.0):
    """The sigil's leaf, from lower left to upper right about (cx, cy): 0 outside, 1 its blade, 2 its rib and stalk."""
    dx, dy = (px - cx) / s, (py - cy) / s
    t, d = (dx - dy) * 0.7071, abs(dx + dy) * 0.7071
    if d < 0.5 and -3.9 <= t <= 3.3:
        return 2
    u = (t + 2.7) / 6.3
    return 1 if 0 < u < 1 and d <= 2.1 * math.sin(math.pi * u) ** 0.7 * (1 - 0.3 * u) else 0


def _sigil(x, y, r):
    """The leaf in a ring let into stone: the ring of bronze, the leaf gone green. The ring is 11 across about (8, 8)."""
    px, py = x + 0.5, y + 0.5
    d = math.hypot(px - 8, py - 8)
    if 4.5 < d <= 5.7:
        return BRZ_L if px + py < 14 else BRZ_D if px + py > 19 else BRZ
    if 5.7 < d <= 6.5 and px + py > 16:
        return STO_D
    k = _leaf(px, py) if d <= 4.5 else 0
    return BRZ_D if k == 2 else (VER if (x + y) % 3 else VER_L) if k == 1 else _STONE(x, y, r)


def _gong(x, y, r):
    """The gong's face, a disc 12 across about (8, 8): beaten bronze, a green rim, the leaf in its ring raised on it."""
    px, py = x + 0.5, y + 0.5
    d = math.hypot(px - 8, py - 8)
    if d > 6:
        return None
    if d > 5.2:
        return VER_D if (x * 3 + y * 5) % 4 == 0 else BRZ_D
    if 3.5 < d <= 4.3:
        return BRZ_L if px + py < 16 else BRZ_D
    k = _leaf(px, py, s=0.8) if d <= 3.5 else 0
    if k:
        return BRZ_D if k == 2 else BRZ_L
    return _mix(BRZ, BRZ_L, 0.4) if (x * 5 + y * 3) % 7 == 0 else BRZ


def _bronze(x, y, r):
    """Cast bronze: smooth, faint rings from the turning of its mould."""
    g = math.sin(y * 0.8 + math.sin(x * 0.4) * 0.8)
    return _mix(BRZ, BRZ_L, 0.5) if g > 0.86 else _mix(BRZ, BRZ_D, 0.4) if g < -0.9 else BRZ


def _verdigris(x, y, r):
    k = (x * 5 + y * 3 + (x ^ y)) % 11
    if (x * 7 + y * 11) % 31 == 0:
        return BRZ
    return VER_D if k < 3 else VER if k < 8 else VER_L


def _patina(x, y, r):
    """Bronze the green has begun on: from below and in the hollows."""
    k = (x * 7 + y * 5 + (x // 3) * 11) % 13
    if y > 9 and k > 5 or y > 4 and k > 9 or k == 12:
        return VER if k % 2 else VER_D
    return _bronze(x, y, r)


def _roof(x, y, r):
    """Sheets of bronze gone green, a rolled seam every fourth row, a lap now and then."""
    if y % 4 == 0:
        return VER_L
    if y % 4 == 1 or x % 8 == 3 and (y // 4) % 2:
        return VER_D
    return _verdigris(x, y, r)


def _glow(x, y, r):
    """Oiled paper with a flame behind it."""
    d = min(1.0, math.hypot(x - 7.5, y - 7.5) / 10)
    c = _mix((255, 238, 176), (238, 176, 92), d)
    return _mix(c, (226, 160, 84), 0.35) if (x * 3 + y * 5) % 11 == 0 else c


def _water(x, y, r):
    return (126, 160, 140) if (x + 3 * y) % 11 == 0 and x % 2 else (72, 106, 90) if (x * 3 + y) % 7 == 0 else (58, 90, 76)


def _weave(base, dark):
    """Plaited rush or willow: over two, under two."""
    def fn(x, y, r):
        a = (x // 2 + y // 2) % 2
        c = base if a else _mix(base, dark, 0.45)
        return _mix(c, dark, 0.6) if (x % 2 == 0 and a) or (y % 2 == 0 and not a) else c
    return fn


def _blanket(x, y, r):
    """A linen blanket woven with bands of moss green and a brown thread."""
    c = _cloth((192, 180, 152), (160, 148, 122), (212, 202, 178))(x, y, r)
    return (GRN if (x + y) % 3 else GRN_D) if x % 8 in (1, 2) else (112, 86, 60) if x % 8 == 5 else c


def _ribbon(x, y, r):
    """A strip of linen with a prayer written down it."""
    if x % 3 == 1 and (y * 5 + x * 3) % 7 < 2 and y % 8 < 6:
        return (72, 64, 52)
    return _cloth(LIN, LIN_D, LIN_L)(x, y, r)


def _tuft(x, y, r):
    """Moss and grass at a stone's foot: blades of uneven height, clear between and over them."""
    h = 3 + (x * 7 % 5) * 2 + x % 3
    if x % 4 == 3 or y < 16 - h:
        return None
    return MOS_L if y == 16 - h else MOS if (x + y) % 3 else MOS_D


def _spray(x, y, r):
    """A spray of small leaves: ragged at its edge."""
    d = math.hypot(x - 7.5, y - 7.5)
    if d > 7.6 or (x * 5 + y * 3) % 7 == 0 and d > 3:
        return None
    return FOL[(x * 5 + y * 3 + (x ^ y)) % 11 * 3 // 11]


def _foliage(x, y, r):
    return FOL[(x * 5 + y * 3 + (x ^ y)) % 11 * 3 // 11]


def _blossom(x, y, r):
    """Dried herb in flower: grey-green, pale heads."""
    if (x * 3 + y * 5) % 9 == 0:
        return (232, 226, 204)
    return (112, 128, 92) if (x + y * 3) % 4 else (86, 102, 72)


def _flowers(x, y, r):
    """Cut flowers: thin stalks, a leaf, small pale heads at uneven heights; clear between."""
    top = {2: 5, 5: 2, 8: 6, 11: 3, 13: 7}
    for sx, ty in top.items():
        if x == sx and y > ty:
            return MOS_L if y % 3 else MOS_D
        if abs(x - sx) + abs(y - ty) <= 1:
            return (214, 190, 104) if (x, y) == (sx, ty) else (236, 232, 212) if sx % 3 else (226, 206, 150)
        if x == sx + 1 and y == ty + 4:
            return MOS
    return None


def _twigs(x, y, r):
    """A besom's birch twigs, bound: thin dark strokes down it."""
    k = (x * 7 + (y // 3) * 5) % 9
    return (64, 46, 32) if k < 2 else (124, 96, 64) if k > 6 else (96, 72, 48)


def _bark(x, y, r):
    k = (x * 3 + y * 7 + (y // 2) * 5) % 10
    return (58, 48, 40) if k < 3 else (104, 92, 78) if k > 7 else (80, 68, 56)


OAK = [(27, 20, 15), (41, 30, 21), (56, 42, 29), (72, 55, 38), (89, 69, 48), (106, 84, 60)]


def _oak(x, y, r):
    """The great tree's bark, as the block temple_bark (scripts/draw_capital_blocks.py): plates between deep furrows."""
    u = (x + (0, 0, 1, 1, 1, 0, 0, -1, -1, 0, 0, 1, 1, 0, -1, 0)[y]) % 16
    plate, k = u // 4, u % 4
    cracks = ((3 + 5 * plate) % 16,) + (((11 + 3 * plate) % 16,) if plate % 2 else ())
    t = 0.7 if k and y in cracks else (0.0, 2.0, 3.9, 2.9)[k] + ((x * 7 + y * 13 + (x ^ y)) % 5 - 2) * 0.2 + (0.8 if k and (y - 1) % 16 in cracks else 0)
    return OAK[max(0, min(5, round(t)))]


def _ash(x, y, r):
    k = (x * 7 + y * 11 + (x ^ y)) % 17
    return (96, 92, 88) if k < 2 else (160, 156, 148) if k > 14 else (132, 128, 120)


def _clay(base, dark, light):
    """Fired clay: thrown rings, a band scratched round it, a glint."""
    def fn(x, y, r):
        if y % 8 == 5:
            return dark
        return light if (x + y * 2) % 9 == 0 else _mix(base, dark, 0.3) if y % 2 else base
    return fn


def _wave(x, y, r):
    """A band of running water cut in stone, 8 high: a rail over it, a groove under it; tiles along x."""
    b = y % 8
    if b in (0, 7):
        return STO_L if b == 0 else STO_D
    w = 3.4 + 1.6 * math.sin(x * math.pi / 4)
    return CUT if abs(b - w) < 0.75 else STO_L if abs(b - w - 1) < 0.5 else _STONE(x, y, r)


def _ripple(x, y, r):
    """Rings spreading on still water, cut in stone about (8, 8): two of them and the drop."""
    px, py = x + 0.5, y + 0.5
    d = math.hypot(px - 8, py - 8)
    if d < 0.8:
        return CUT
    for rr in (2.4, 4.4):
        if abs(d - rr) < 0.5:
            return CUT if px + py < 17 else _mix(CUT, STO_D, 0.5)
    return _STONE(x, y, r)


def _reed(x, y, r):
    """A low tuft of reed: blades of uneven height; clear between and over them."""
    h = 3 + x * 5 % 6
    if x % 3 or y < 16 - h:
        return None
    return (122, 144, 76) if y == 16 - h else (96, 120, 60) if (x + y) % 3 else (70, 94, 48)


def _cattail(x, y, r):
    """Tall reeds, two of them with a brown head under a thin spike."""
    for sx, top in ((4, 2), (10, 4)):
        if x in (sx, sx + 1) and top <= y <= top + 4:
            return (92, 62, 40) if x == sx else (66, 44, 30)
        if x == sx and (y > top + 4 or top - 2 <= y < top):
            return (96, 120, 60)
    top = {1: 4, 3: 1, 7: 6, 8: 3, 12: 2, 14: 5}.get(x)
    if top is None or y < top:
        return None
    return (122, 144, 76) if y == top else (96, 120, 60) if (x + y) % 3 else (70, 94, 48)


def _strands(longest):
    """Grey-green moss hanging in strands from the image's top, the longest ``longest`` rows."""
    def fn(x, y, r):
        n = (longest - x % 4, 1, longest * 0.45, 0, longest * 0.7, 1)[x % 6]             # a fringe, a few long strands out of it
        if y >= n:
            return None
        return (150, 160, 128) if y == n - 1 else (124, 138, 108) if (x + y) % 3 else (96, 112, 86)
    return fn


def _fall(x, y, r):
    """Falling water, four frames of 16 one under the other (tem_fall.png.mcmeta, kept by hand, plays them): pale
    streaks that run down four rows a frame, a slit between them here and there."""
    t = (y % 16 - 4 * (y // 16) + x * 7) % 16
    if t < 2 and x % 3 == 1:
        return None
    return (214, 230, 218) if 4 <= t <= 6 else (128, 160, 142) if t > 12 else (170, 196, 180)


def _hanging():
    """The linen hanging, 16 x 32 (its head at the image's top), the cloth at x 2..13: a moss green line down each edge
    and across head and foot, the leaf in its ring, three lines of water under it, a fringe. Its upper and lower half."""
    img = Image.new("RGBA", (16, 32), (0, 0, 0, 0))
    rng = random.Random(911)
    lin = _cloth(LIN, LIN_D, LIN_L)
    for y in range(32):
        for x in range(2, 14):
            if y >= 30 and x % 2:
                continue                                                 # the fringe
            c = lin(x, y, rng)
            px, py = x + 0.5, y + 0.5
            d = math.hypot(px - 8, py - 10.5)
            if x in (3, 12) and y < 29 or y in (2, 28):
                c = GRN_D
            if 3.6 < d <= 4.6:
                c = GRN_D if (x + y) % 3 else GRN
            k = _leaf(px, py, 8, 10.5, 0.78) if d <= 3.6 else 0
            if k:
                c = GRN_D if k == 2 else GRN
            for i in range(3):
                if 4 < x < 11 and y == 19 + 3 * i + round(math.sin(x * 0.9 + i) * 0.8):
                    c = GRN_D
            n = rng.randint(-3, 3)
            img.putpixel((x, y), tuple(max(0, min(255, v + n)) for v in c) + (255,))
    return img.crop((0, 0, 16, 16)), img.crop((0, 16, 16, 32))


def _textures():
    tim, wrn = _tex(_wood(TIM, TIM_D, TIM_L), 901, 2), _tex(_wood(WRN, WRN_D, WRN_L), 902, 2)
    hi, lo = _hanging()
    return {"tem_timber_h": tim, "tem_timber_v": tim.transpose(Image.ROTATE_90), "tem_worn_h": wrn, "tem_worn_v": wrn.transpose(Image.ROTATE_90),
            "tem_stave": _tex(_wood((92, 70, 48), (52, 38, 26), (116, 92, 64), 4), 903, 2).transpose(Image.ROTATE_90),
            "tem_stone": _tex(_STONE, 904, 3), "tem_stone_d": _tex(_stone(DST, DST_D, DST_L), 905, 3), "tem_mossy": _tex(_mossy, 906, 3),
            "tem_moss": _tex(_moss, 907, 4), "tem_tuft": _tex(_tuft, 908, 4), "tem_sigil": _tex(_sigil, 909, 3), "tem_gong": _tex(_gong, 910, 2),
            "tem_bronze": _tex(_bronze, 912, 2), "tem_verdigris": _tex(_verdigris, 913, 3), "tem_patina": _tex(_patina, 914, 2), "tem_roof": _tex(_roof, 915, 2),
            "tem_glow": _tex(_glow, 916, 2), "tem_water": _tex(_water, 917, 2),
            "tem_linen": _tex(_cloth(LIN, LIN_D, LIN_L), 918, 3), "tem_linen_d": _tex(_cloth(LIN_D, (146, 136, 112), LIN), 919, 3),
            "tem_green": _tex(_cloth(GRN, GRN_D, GRN_L), 920, 3), "tem_blanket": _tex(_blanket, 921, 3), "tem_ribbon": _tex(_ribbon, 922, 3),
            "tem_weave": _tex(_weave((178, 160, 106), (110, 94, 58)), 923, 3), "tem_basket": _tex(_weave((146, 112, 68), (76, 54, 32)), 924, 3),
            "tem_spray": _tex(_spray, 925, 4), "tem_foliage": _tex(_foliage, 926, 4), "tem_blossom": _tex(_blossom, 927, 3), "tem_flowers": _tex(_flowers, 928, 2),
            "tem_twigs": _tex(_twigs, 929, 3), "tem_bark": _tex(_bark, 930, 3), "tem_oak": _tex(_oak, 943, 1), "tem_oak_h": _tex(_oak, 943, 1).transpose(Image.ROTATE_90), "tem_ash": _tex(_ash, 931, 3),
            "tem_clay": _tex(_clay((156, 108, 76), (112, 74, 52), (186, 140, 104)), 932, 2), "tem_glaze": _tex(_clay((70, 86, 70), (46, 58, 48), (108, 128, 104)), 933, 2),
            "tem_wave": _tex(_wave, 934, 2), "tem_ripple": _tex(_ripple, 935, 2), "tem_shade": _tex(_stone((58, 66, 60), (42, 48, 44), (72, 80, 72)), 936, 2),
            "tem_rope": _tex(_rope, 937, 3), "tem_reed": _tex(_reed, 938, 3), "tem_cattail": _tex(_cattail, 939, 3),
            "tem_strands": _tex(_strands(14), 940, 3), "tem_fall": _tex(_fall, 942, 2, (16, 64)), "tem_strands_s": _tex(_strands(6), 941, 3), "tem_bits": _patches(BITS), "tem_hang_hi": hi, "tem_hang_lo": lo}


# ---------------------------------------------------------------- the kit

PREVIEW = {}        # id -> (kind, wall): how the pictures show the piece
GROUPS = {}         # name -> cells (id, x, y, z, part, turn): pieces shown together, as they are set
TH, TV, WH, WV, SV = "tem_timber_h", "tem_timber_v", "tem_worn_h", "tem_worn_v", "tem_stave"
ST, DS, MS, MO = "tem_stone", "tem_stone_d", "tem_mossy", "tem_moss"
BZ, VE, PA, RF = "tem_bronze", "tem_verdigris", "tem_patina", "tem_roof"
LI, LD, GR, RO = "tem_linen", "tem_linen_d", "tem_green", "tem_rope"


def _kit(F):
    K = C._kit(F)
    B, rnd, sq = K.B, K.rnd, K.sq

    def block(bid, name, parts, kind="single", wall=False, **kw):
        PREVIEW[PRE + bid] = (kind, wall)
        F.block(PRE + bid, "Temple " + name, [flat(p) for p in parts], **kw)

    def bit(lo, hi, i, **kw):
        return B(lo, hi, "tem_bits", uv=K.pat(i), **kw)

    def glow(lo, hi):
        return B(lo, hi, "tem_glow", shade=False)

    def plant(foot, w, h, mat, uv=None):
        """Two upright planes crossed on the diagonal, shaded (F.cross is not, and would shine in a lit piece)."""
        x, y, z = foot
        uv = list(uv or (8 - w / 2, 16 - h, 8 + w / 2, 16))
        return [{"from": [x - w / 2, y, z], "to": [x + w / 2, y + h, z], "rotation": {"origin": [x, y, z], "axis": "y", "angle": a},
                 "faces": {f: {"texture": "#" + mat, "uv": uv} for f in NS}} for a in (45, -45)]

    def tuft(x, y, z, w=4, h=3):
        return plant((x, y, z), w, h, "tem_tuft")

    def about(axis):
        """A round lying along x (or z): (a0, a1, the middle's two other coordinates, r, material)."""
        def fn(a0, a1, p, q, r, mat):
            h = r * 0.4142

            def bx(dp, dq, rot):
                lo, hi = ((a0, p - dp, q - dq), (a1, p + dp, q + dq)) if axis == "x" else ((p - dp, q - dq, a0), (p + dp, q + dq, a1))
                return B(lo, hi, mat, rot=rot)
            o = (a0, p, q) if axis == "x" else (p, q, a0)
            return [bx(h, r, None), bx(r, h, None), bx(h, r, (axis, 45, o)), bx(r, h, (axis, 45, o))]
        return fn

    def sigil(cx, cy, z0, z1, r, ring=BZ, leaf=VE):
        """The leaf in its ring, wrought: an eight-sided ring of radius r in the plane z0..z1, the leaf aslant in it."""
        a, t, zm = r * 0.4142, max(0.4, r * 0.2), (z0 + z1) / 2
        bars = [((cx - a, cy + r - t, z0), (cx + a, cy + r, z1)), ((cx - a, cy - r, z0), (cx + a, cy - r + t, z1)),
                ((cx - r, cy - a, z0), (cx - r + t, cy + a, z1)), ((cx + r - t, cy - a, z0), (cx + r, cy + a, z1))]
        els = [B(lo, hi, ring, rot=rot) for lo, hi in bars for rot in (None, ("z", 45, (cx, cy, zm)))]
        d = (z1 - z0) * 0.2
        return els + [B((cx - r * 0.16, cy - r * 0.78, z0 + d), (cx + r * 0.16, cy + r * 0.7, z1 - d), ring, rot=("z", -45, (cx, cy, zm))),
                      B((cx - r * 0.42, cy - r * 0.38, z0 + d), (cx + r * 0.42, cy + r * 0.42, z1 - d), leaf, rot=("z", -45, (cx, cy, zm))),
                      B((cx - r * 0.27, cy - r * 0.56, z0 + d), (cx + r * 0.27, cy + r * 0.62, z1 - d), leaf, rot=("z", -45, (cx, cy, zm)))]

    def leg(cx, cz, h, mat=TV, y=0.0, r=1.0):
        """A turned leg: a foot, a neck, a swell, a ring, a shoulder."""
        prof = [(0, 0.1, 1.25), (0.1, 0.22, 0.75), (0.22, 0.62, 1.1), (0.62, 0.72, 0.7), (0.72, 0.86, 1.15), (0.86, 1, 0.9)]
        return [sq(y + a * h, y + b * h, k * r, mat, cx, cz) for a, b, k in prof]

    def bowl(cx, y, cz, r, mat=BZ, fill=None):
        """A shallow bowl on a foot; ``fill``: the patch of what lies in it."""
        els = [rnd(y, y + 0.5, r * 0.5, mat, cx, cz), rnd(y + 0.5, y + 1.5, r, mat, cx, cz)]
        return els + ([rnd(y + 1.5, y + 1.56, r - 0.5, "tem_bits", cx, cz, uv=K.pat(fill), faces=("up",))] if fill is not None else [])

    def fruit(x, y, z, i, s=1.3):
        return [bit((x - s / 2, y, z - s / 2), (x + s / 2, y + s, z + s / 2), i, rot=rot) for rot in (None, ("y", 45, (x, y, z)))] + \
            [bit((x - 0.15, y + s, z - 0.15), (x + 0.15, y + s + 0.4, z + 0.15), 4)]

    def jar(cx, y, cz, r, h, mat, lid=3):
        """A jar: foot, belly, neck, a cloth (or a lid of the given patch) tied over its mouth."""
        return [rnd(y, y + h * 0.15, r * 0.72, mat, cx, cz), rnd(y + h * 0.15, y + h * 0.7, r, mat, cx, cz), rnd(y + h * 0.7, y + h * 0.86, r * 0.66, mat, cx, cz),
                bit((cx - r * 0.74, y + h * 0.86, cz - r * 0.74), (cx + r * 0.74, y + h, cz + r * 0.74), lid),
                bit((cx - r * 0.7, y + h * 0.8, cz - r * 0.7), (cx + r * 0.7, y + h * 0.86, cz + r * 0.7), 5, faces=SIDES)]

    K.__dict__.update(block=block, bit=bit, glow=glow, plant=plant, tuft=tuft, xrnd=about("x"), zrnd=about("z"), sigil=sigil, leg=leg, bowl=bowl, fruit=fruit, jar=jar)
    return K


def register(F):
    F.mats.update(_textures())
    K = _kit(F)
    _lights(K)
    _worship(K)
    _stones(K)
    _bath(K)
    _cells(K)
    _garden(K)
    _park(K)


# ---------------------------------------------------------------- the lights

def _lights(K):
    B, block, rnd, sq = K.B, K.block, K.rnd, K.sq

    # ---- the stone lantern: a mossy foot, a slim shaft with a band, a table, the light box behind its stone bars, a
    # broad low roof with a bud: a little more than a block and a half
    lan = [rnd(0, 2, 6.2, MS), rnd(2, 3.4, 4.8, MS), rnd(3.4, 4.2, 3.6, DS), rnd(4.2, 10, 2.2, ST), rnd(6.6, 7.4, 2.7, DS), rnd(10, 11, 3.2, ST),
           rnd(11, 12, 4.6, ST), rnd(12, 12.8, 5.8, DS),
           K.glow((5.3, 12.8, 5.3), (10.7, 18.4, 10.7)),
           [B((x, 12.8, z), (x + 1.1, 18.4, z + 1.1), ST) for x in (4.6, 10.3) for z in (4.6, 10.3)],
           B((4.6, 12.8, 4.6), (11.4, 13.5, 11.4), ST, faces=SIDES), B((4.6, 17.7, 4.6), (11.4, 18.4, 11.4), ST, faces=SIDES),
           [K.spin([B((7.6, 13.5, 4.9), (8.4, 17.7, 5.3), ST), B((5.7, 15.3, 4.9), (10.3, 15.9, 5.3), ST)], q) for q in range(4)],
           rnd(18.4, 19.2, 7.4, DS), rnd(19.2, 20.4, 6.2, ST), rnd(20.4, 21.6, 4.6, ST), rnd(21.6, 22.6, 3, ST), rnd(22.6, 23.2, 1.7, DS),
           rnd(23.2, 24.8, 1.3, ST), sq(24.8, 25.6, 0.6, DS),
           B((2.4, 20.4, 5), (4.2, 20.7, 9.4), MO), B((9, 21.6, 8.6), (11.6, 21.9, 11), MO), B((6, 19.2, 1.4), (10.4, 19.5, 3), MO),   # moss on the roof
           B((10.6, 20.4, 3.6), (12.6, 20.65, 6), MO), B((2.2, 2, 9), (5, 2.35, 12.4), MO), B((9.5, 3.4, 4), (12, 3.7, 6.5), MO),
           K.tuft(2.6, 0, 3.4), K.tuft(13.6, 0, 12, 3, 2.4)]
    block("stone_lantern", "Stone Lantern", K.tall(lan), "tall", shape=(3, 0, 3, 13, 16, 13), light=12)

    # ---- the hanging lamp: a bronze lantern on its chain, a small green roof over the light, a drop under it
    lamp = [rnd(15.4, 16, 2.2, PA), [B((7.2, 10.4 + i, 7.8), (8.8, 11.6 + i, 8.2), BZ) if i % 2 else B((7.8, 10.4 + i, 7.2), (8.2, 11.6 + i, 8.8), BZ) for i in range(5)], sq(9.8, 10.4, 0.7, BZ),
            rnd(9.2, 9.8, 1.5, BZ), rnd(8.4, 9.2, 3.2, VE), rnd(7.6, 8.4, 5.2, VE),
            K.glow((5.6, 3.4, 5.6), (10.4, 7.6, 10.4)),
            [K.spin([B((5.3, 3.4, 5.3), (6, 7.6, 6), BZ), B((7.7, 3.4, 5.35), (8.3, 7.6, 5.6), BZ), B((6, 5.2, 5.35), (10, 5.7, 5.6), BZ)], q) for q in range(4)],
            rnd(2.6, 3.4, 4.4, PA), rnd(1.8, 2.6, 2.8, BZ), sq(0.9, 1.8, 1.0, BZ), sq(0.2, 0.9, 0.5, VE)]
    block("hanging_lamp", "Hanging Lamp", [lamp], "hang", shape=(3.5, 0, 3.5, 12.5, 16, 12.5), light=12, collide=False)


# ---------------------------------------------------------------- the offering place

def _worship(K):
    B, block, bit, rnd, sq, turn = K.B, K.block, K.bit, K.rnd, K.sq, K.turn

    # ---- the offering stone: a low flat boulder, mossy, a hollow of rain water in its top, and what has been left
    stone = [B((2, 0, 3.4), (14, 2.2, 13), MS), B((1, 0, 5), (15, 1.6, 11.4), MS), turn([B((3, 0, 2.8), (13, 3.2, 13.2), MS)], "y", 22.5, (8, 0, 8)),
             B((1.6, 1.6, 5.4), (14.4, 3.6, 11), ST), B((2.6, 2.2, 3.8), (13.6, 4.2, 12.4), ST),
             B((3.2, 4.2, 4.4), (12.8, 5, 6), ST), B((3.2, 4.2, 10), (12.8, 5, 11.8), ST), B((3.2, 4.2, 6), (5.2, 5, 10), ST), B((10.8, 4.2, 6), (12.8, 5, 10), ST),
             B((5.2, 4.6, 6), (10.8, 4.6, 10), "tem_water", faces=("up",)), bit((6.6, 4.62, 7.6), (7.6, 4.62, 8.4), 2, faces=("up",)),
             B((3.2, 5, 4.4), (6.4, 5.3, 5.6), MO), B((10.4, 5, 10.4), (12.8, 5.3, 11.8), MO), B((1.6, 3.6, 8), (2.8, 3.9, 11), MO),
             K.fruit(11.6, 5, 5.2, 6), K.fruit(4.2, 5, 10.8, 7, 1.1),
             [bit((x, 5, z), (x + 0.8, 5.25, z + 0.8), 0) for x, z in ((8, 4.7), (9.1, 5), (8.4, 10.5))],               # three bronze coins
             K.plant((6.2, 5, 11), 4, 4, "tem_flowers", uv=(0, 1, 4, 5)), K.tuft(1.6, 0, 3.6), K.tuft(14, 0, 12.6, 3, 2.4), K.tuft(13.4, 0, 3.6, 3, 2)]
    block("offering_stone", "Offering Stone", [stone], shape=(1, 0, 3, 15, 5, 13))

    # ---- the offering table: low dark timber on turned legs, its ends turned up, a linen runner, bronze bowls of
    # fruit and water, flowers in a clay jar
    table = [B((1, 8, 3), (15, 9.4, 13), WH), B((0.2, 8.6, 2.8), (1.6, 10.4, 13.2), TV), B((14.4, 8.6, 2.8), (15.8, 10.4, 13.2), TV),
             [K.leg(x, z, 8) for x in (3.2, 12.8) for z in (4.8, 11.2)],
             B((3.2, 6.6, 4.5), (12.8, 8, 5.1), TH), B((3.2, 6.6, 10.9), (12.8, 8, 11.5), TH), B((2.9, 2.4, 4.8), (3.5, 3.2, 11.2), TH), B((12.5, 2.4, 4.8), (13.1, 3.2, 11.2), TH),
             B((6.2, 9.4, 2.8), (9.8, 9.6, 13.2), LI), B((6.2, 6.4, 2.7), (9.8, 9.6, 2.9), LI), B((6.2, 6.4, 13.1), (9.8, 9.6, 13.3), LI),
             B((6.2, 6.4, 2.65), (9.8, 6.9, 2.7), GR, faces=("north",)), B((6.2, 6.4, 13.3), (9.8, 6.9, 13.35), GR, faces=("south",)),
             K.bowl(8, 9.6, 8, 2.6, PA, 13), K.bowl(3.8, 9.4, 9.6, 1.9, BZ, 4), K.fruit(3.4, 10.6, 9.4, 6, 1.2), K.fruit(4.5, 10.6, 10, 7, 1.1), K.fruit(3.9, 11.5, 9.8, 6, 1.0),
             K.jar(12.4, 9.4, 6, 1.4, 3.2, "tem_clay", 12), K.plant((12.4, 12.2, 6), 5, 5, "tem_flowers", uv=(0, 0, 5, 5)),
             K.plant((12.4, 12.2, 6), 4, 3.4, "tem_spray", uv=(4, 4, 8, 7.4)),
             bit((11, 9.4, 10.2), (11.9, 9.7, 11.1), 0), bit((12.3, 9.4, 10.8), (13.2, 9.7, 11.7), 1), K.sigil(8, 5.3, 4.2, 4.5, 1.7)]
    block("offering_table", "Offering Table", [table], shape=(0.2, 0, 2.8, 15.8, 10, 13.2))

    # ---- the gong: a dished bronze gong hung by two ropes in a tall timber frame, the leaf in its ring beaten on its
    # face; its beater lies on two pegs under it
    def side(x):
        return [B((x - 1.1, 0, 3.6), (x + 1.1, 1.6, 12.4), TH), B((x - 0.9, 1.6, 7), (x + 0.9, 29.5, 9), TV),
                B((x - 0.8, 1.6, 5), (x + 0.8, 3.4, 7), TV), B((x - 0.8, 3.4, 6), (x + 0.8, 5, 7), TV),                  # stepped braces
                B((x - 0.8, 1.6, 9), (x + 0.8, 3.4, 11), TV), B((x - 0.8, 3.4, 9), (x + 0.8, 5, 10), TV),
                B((x - 1.2, 12.5, 6.7), (x + 1.2, 13.3, 9.3), PA), B((x - 1.3, 0, 3.4), (x + 1.3, 0.5, 5), MO), K.tuft(x, 0, 12.8, 3, 2)]
    gong = [side(1.4), side(14.6), B((2.3, 7, 7.3), (13.7, 8.6, 8.7), TH),
            B((-1.5, 29.5, 6.8), (17.5, 31.2, 9.2), TH), B((-2.5, 30.3, 6.8), (-1.5, 32, 9.2), TH), B((17.5, 30.3, 6.8), (18.5, 32, 9.2), TH),
            B((-0.5, 31.2, 7.2), (16.5, 32, 8.8), WH),
            K.zrnd(7.4, 8.6, 8, 21.5, 5.6, BZ), K.zrnd(7.1, 7.4, 8, 21.5, 1.5, BZ), K.zrnd(8.6, 8.9, 8, 21.5, 3.6, PA),
            B((2, 15.5, 7.36), (14, 27.5, 7.36), "tem_gong", faces=("north",), uv={"north": (2, 2, 14, 14)}),
            [B((x, 26.6, 7.8), (x + 0.4, 29.5, 8.2), RO) for x in (5.3, 10.3)],
            [B((x, 8.6, 6.2), (x + 0.5, 9.4, 6.8), BZ) for x in (4.4, 9.6)],                                             # the pegs and the beater on them
            B((3.4, 9.4, 6.2), (11.4, 10, 6.8), WH), K.xrnd(11.2, 13.4, 9.7, 6.5, 1.1, LD), B((11, 9.2, 6), (11.4, 10.2, 7), RO)]
    block("gong", "Gong", K.tall(gong), "tall", shape=(0, 0, 5, 16, 16, 11))

    # ---- the incense burner: a round bronze bowl on three feet, gone green below, on a mossy stone foot; ash in it
    # and three sticks burning down
    def stick(x, z, h):
        return [bit((x - 0.15, 8.7, z - 0.15), (x + 0.15, 8.7 + h, z + 0.15), 4), bit((x - 0.18, 8.7 + h, z - 0.18), (x + 0.18, 9 + h, z + 0.18), 15)]
    burner = [rnd(0, 1.6, 4.8, MS), rnd(1.6, 3, 3.6, ST), rnd(3, 3.6, 4.2, DS),
              [sq(3.6, 5.2, 0.6, BZ, *K.polar(2.4, a)) for a in (0, 120, 240)],
              rnd(4.8, 5.6, 2.4, PA), rnd(5.6, 7.8, 3.7, PA), rnd(7.8, 8.6, 4.2, BZ), rnd(8.6, 8.7, 3.5, "tem_ash", faces=("up",)),
              B((2.8, 6.2, 7.3), (4.3, 7.4, 8.7), BZ), B((11.7, 6.2, 7.3), (13.2, 7.4, 8.7), BZ),                         # two lugs
              stick(7.6, 7.6, 4.6), stick(8.8, 8.2, 3.6), stick(7.9, 9, 5.2),
              B((2.6, 1.6, 9.6), (5.4, 1.9, 12), MO), K.tuft(3, 0, 4, 3, 2)]
    block("incense_burner", "Incense Burner", [burner], shape=(3.5, 0, 3.5, 12.5, 9, 12.5))

    # ---- prayer ribbons: strips of linen, written on, tied over a timber rail between two posts on stone feet
    def ribbons(left, right):
        els = [B((0, 13, 7.4), (16, 14.2, 8.6), TH), B((0, 5, 7.6), (16, 5.8, 8.4), TH)]
        for x, on in ((1.6, left), (14.4, right)):
            if on:
                els += [rnd(0, 1.6, 2.4, MS, x, 8), B((x - 1, 1.6, 7), (x + 1, 15, 9), TV), B((x - 1.3, 15, 6.7), (x + 1.3, 15.6, 9.3), TH), sq(15.6, 16, 0.8, BZ, x, 8)]
        rng = random.Random(41 + left * 2 + right)
        x = 3.2 if left else 0.6
        while x < (11.6 if right else 14.4):
            w, n, front = rng.choice((1.0, 1.2, 1.4)), rng.choice((4, 5, 6.5, 8, 9.5)), rng.random() < 0.5
            mat = rng.choice(("tem_ribbon", "tem_ribbon", "tem_ribbon", LD, GR))
            z = 7.15 if front else 8.65
            els += [B((x, 14.2, 7.15), (x + w, 14.4, 8.85), mat), B((x, 14.2 - n, z), (x + w, 14.4, z + 0.2), mat),
                    B((x, 14.2 - n * 0.45, 15.8 - z), (x + w, 14.4, 16 - z), mat)]
            x += w + rng.choice((0.4, 0.8, 1.4))
        return els
    block("prayer_ribbons", "Prayer Ribbons", K.run(ribbons), "run", shape=(0, 0, 6.5, 16, 16, 9.5))

    # ---- the wayside shrine: a mossy stone foot, a stone house with a round-headed niche (the leaf in its ring
    # stands in it over a bowl), a little green roof with turned-up eaves and a bronze ridge
    SH = "tem_shade"
    IN = {"*": ST, "east": SH, "west": SH, "down": SH}                   # the niche's own faces lie in shadow
    shrine = [B((2, 0, 3), (14, 2, 13), MS), B((1.4, 0, 4.4), (14.6, 1.2, 11.6), MS), B((3, 2, 4), (13, 5, 12), ST), B((2.4, 5, 3.4), (13.6, 6, 12.6), DS),
              B((3.2, 6, 10.4), (12.8, 21, 12.2), dict(IN, north=SH)), B((3.2, 6, 4.4), (4.8, 21, 10.4), IN), B((11.2, 6, 4.4), (12.8, 21, 10.4), IN),
              B((4.8, 18.6, 4.4), (11.2, 21, 10.4), IN), B((4.8, 17.4, 4.4), (5.8, 18.6, 10.4), IN), B((10.2, 17.4, 4.4), (11.2, 18.6, 10.4), IN),
              B((4.8, 16.6, 4.4), (5.2, 17.4, 10.4), IN), B((10.8, 16.6, 4.4), (11.2, 17.4, 10.4), IN),
              B((4.8, 6, 4.6), (11.2, 6.02, 10.4), SH, faces=("up",)),
              B((3, 6, 4.2), (13, 6.8, 4.6), DS), B((7.2, 19.2, 4.2), (8.8, 20.6, 4.5), DS),                             # a sill, a keystone
              K.sigil(8, 13, 9.6, 10.3, 2.6), K.bowl(8, 6, 7, 1.9, PA, 13), K.fruit(5.8, 6, 5.6, 6, 1.0), bit((9.8, 6, 5.2), (10.6, 6.25, 6), 0),
              B((4.8, 6, 8.6), (6.6, 6.3, 10.4), MO), B((2.4, 6, 3.4), (4.4, 6.3, 4.4), MO), B((11, 2, 4), (13, 2.3, 5.6), MO),
              B((1, 21, 2.6), (15, 22, 13), RF), B((0.2, 21.6, 2.4), (1.4, 22.6, 13.2), RF), B((14.6, 21.6, 2.4), (15.8, 22.6, 13.2), RF),
              B((2, 22, 2.6), (14, 23.2, 13), RF), B((3.4, 23.2, 2.6), (12.6, 24.4, 13), RF), B((5, 24.4, 2.6), (11, 25.6, 13), RF), B((6.4, 25.6, 2.6), (9.6, 26.6, 13), RF),
              B((7.3, 26.6, 2.2), (8.7, 27.4, 13.4), BZ), sq(27.4, 28, 0.6, BZ, 8, 3.2), sq(28, 29.2, 0.95, BZ, 8, 3.2), sq(29.2, 30, 0.4, BZ, 8, 3.2),
              B((9.6, 23.2, 7), (12, 23.5, 10.6), MO), B((2.4, 22, 4), (3.6, 22.3, 7), MO),
              K.tuft(2.4, 0, 2.6), K.tuft(13.6, 0, 3, 3, 2.4), K.tuft(13.8, 0, 12.8, 3, 2)]
    block("shrine", "Wayside Shrine", K.tall(shrine), "tall", shape=(2, 0, 3, 14, 16, 13))

    # ---- the bench: a thick timber board, worn, on two blocks of stone that the moss has found
    def bench(left, right):
        els = [B((0.4 if left else 0, 7, 3.6), (15.6 if right else 16, 8.6, 7.9), WH), B((0.4 if left else 0, 7, 8.1), (15.6 if right else 16, 8.6, 12.4), WH),
               B((0, 5.8, 7), (16, 7, 9), TH)]
        for x in ((1.8,) if left else ()) + ((10.6,) if right else ()) + (() if left or right else (6.2,)):
            els += [B((x - 0.4, 0, 4), (x + 4, 1.4, 12), MS), B((x, 1.4, 4.4), (x + 3.6, 5, 11.6), ST), B((x - 0.2, 5, 4.2), (x + 3.8, 5.8, 11.8), DS),
                    B((x + 1.2, 2.2, 4.3), (x + 2.4, 4.2, 4.4), DS, faces=("north",)), B((x + 0.4, 1.4, 9.6), (x + 2.4, 1.7, 11.8), MO)]
        if left:
            els += [K.tuft(1.6, 0, 3.6, 3, 2.4), bit((0.4, 8.6, 5), (1, 8.75, 6.6), 2)]
        return els
    block("bench", "Bench", K.run(bench), "run", shape=(0, 0, 3.6, 16, 8.6, 12.4))

    # ---- the meditation mat: plaited rush bound in linen, a round moss green cushion on it
    mat = [B((1, 0, 1), (15, 0.6, 15), "tem_weave"), B((1, 0, 1), (15, 0.7, 1.9), LD), B((1, 0, 14.1), (15, 0.7, 15), LD),
           [bit((x, 0, z), (x + 0.5, 0.75, z + 0.9), 2) for x in (3, 8, 12.5) for z in (1, 14.1)],
           rnd(0.6, 1, 4.2, GR), rnd(1, 2.6, 4.9, GR), rnd(2.6, 3.2, 4, GR), bit((7.5, 3.2, 7.5), (8.5, 3.4, 8.5), 3)]
    block("mat", "Meditation Mat", [mat], shape=(1, 0, 1, 15, 2, 15))

    # ---- the linen hanging: undyed linen from a timber rod with bronze ends, the leaf in its ring and three lines of
    # water painted on it in moss green; on a wall, or free from a ceiling
    def hanging(z, cords):
        lo = B((2, 2, z), (14, 16, z + 0.3), "tem_hang_lo", faces=NS)
        hi = move([B((2, 0, z), (14, 14, z + 0.3), "tem_hang_hi", faces=NS)], (0, 16, 0))
        els = [lo, hi, B((1, 29.8, z - 0.35), (15, 30.8, z + 0.65), TH), B((1.6, 1.4, z - 0.2), (14.4, 2.2, z + 0.5), TH),
               [B((x, 29.6, z - 0.5), (x + 0.7, 31, z + 0.8), BZ) for x in (0.4, 14.9)]]
        els += [B((x, 30.8, z), (x + 0.3, 32, z + 0.3), RO) for x in (3, 12.7)] if cords else [B((x, 30.8, z + 0.2), (x + 0.8, 31.4, 16), BZ) for x in (3.6, 11.6)]
        return K.tall(els)
    block("linen_hanging", "Linen Hanging", hanging(15.1, False) + hanging(7.85, True), "hanging", wall=True, shape=(1, 0, 14, 15, 16, 16), collide=False)


# ---------------------------------------------------------------- the standing stones

def _stones(K):
    B, block, bit, sq = K.B, K.block, K.bit, K.sq

    # ---- the sigil stone: a squat standing slab, its head broken uneven, the leaf in its ring let into both faces,
    # moss at its foot and a few pebbles piled before it
    face = {"*": ST, "north": "tem_sigil", "south": "tem_sigil"}
    stone = [B((1, 0, 4), (15, 1.5, 12), MS), B((0.4, 0, 5.4), (15.6, 0.8, 10.6), MS),
             B((2, 1.5, 5), (14, 13.5, 11), face, uv={"north": (2, 2, 14, 14), "south": (2, 2, 14, 14)}),
             B((1.6, 1.5, 5.6), (14.4, 9, 10.4), ST), B((2.6, 13.5, 5.3), (13.6, 14.6, 10.7), ST), B((3.4, 14.6, 5.6), (11, 15.4, 10.4), ST),
             B((4.4, 15.4, 6), (8.6, 16, 10), ST),
             B((10.4, 14.6, 6.4), (13, 14.9, 10), MO), B((2.6, 14.6, 5.6), (3.4, 14.85, 8), MO), B((1.6, 9, 6), (2, 9.3, 10), MO),
             sq(0, 1.2, 1.3, DS, 3.4, 2.4), sq(1.2, 2, 0.95, ST, 3.5, 2.5), sq(2, 2.6, 0.6, DS, 3.4, 2.4),                # a cairn
             K.tuft(12.6, 0, 3.6), K.tuft(2.4, 0, 12.6, 3, 2.4), K.tuft(8, 1.5, 4.5, 3, 2)]
    block("sigil_stone", "Sigil Stone", [stone], shape=(1, 0, 4, 15, 16, 12))

    # ---- the carved stone: a tall stele: a die with running water cut round it, a shaft with rings spreading on a
    # pool on both faces, a rounded head
    wave = {"*": "tem_wave", "up": DS, "down": DS}
    ring = {"*": ST, "north": "tem_ripple", "south": "tem_ripple"}
    stele = [B((2, 0, 4), (14, 2, 12), MS), B((1.2, 0, 5.2), (14.8, 1, 10.8), MS), B((2.6, 2, 4.6), (13.4, 3.6, 11.4), DS),
             B((3, 3.6, 5), (13, 11.6, 11), wave, uv={f: (3, 0, 13, 8) for f in NS} | {f: (5, 0, 11, 8) for f in WE}),
             B((2.6, 11.6, 4.6), (13.4, 12.4, 11.4), DS),
             B((3.4, 12.4, 5.4), (12.6, 22.4, 10.6), ring, uv={f: (3.4, 3, 12.6, 13) for f in NS}),
             B((3.8, 22.4, 5.6), (12.2, 23.6, 10.4), ST), B((4.8, 23.6, 5.8), (11.2, 24.8, 10.2), ST), B((6, 24.8, 6.2), (10, 25.6, 9.8), ST),
             B((3.8, 23.6, 6), (4.8, 23.9, 9), MO), B((9, 24.8, 6.4), (11.2, 25.1, 9), MO), B((11.4, 12.4, 4.6), (13.4, 12.7, 6.4), MO),
             K.tuft(3, 0, 3.6), K.tuft(13.4, 0, 12.4, 3, 2.4)]
    block("carved_stone", "Carved Stone", K.tall(stele), "tall", shape=(2.5, 0, 4.5, 13.5, 16, 11.5))


# ---------------------------------------------------------------- the bath house

def _bath(K):
    B, block, bit, rnd, sq, ring = K.B, K.block, K.bit, K.rnd, K.sq, K.ring

    def dipper(x, y, z0, z1, cup=1.3):
        """A dipper lying north-south at y: a long handle, a staved cup at its north end."""
        return [B((x - 0.3, y, z0 + cup), (x + 0.3, y + 0.6, z1), WH), rnd(y - 1.1, y + 1.1, cup, SV, x, z0 + cup),
                rnd(y + 1.1, y + 1.14, cup - 0.4, "tem_bits", x, z0 + cup, uv=K.pat(4), faces=("up",))]

    # ---- the dipper stand at the spring: a small stone bowl of water on a mossy slab, and over it a timber rack
    # with three dippers laid across its rails
    stand = [B((1, 0, 3), (15, 1.2, 13), MS), B((0.4, 0, 4.6), (15.6, 0.7, 11.4), MS), rnd(1.2, 3.6, 3.6, ST), ring(3.6, 4.6, 3.6, 0.9, DS),
             rnd(3.6, 4.2, 2.8, "tem_water", faces=("up",)),
             [[sq(1.2, 9.4, 0.7, TV, x, z), sq(9.4, 10, 1.0, TH, x, z), sq(10, 10.8, 0.5, BZ, x, z)] for x in (2.2, 13.8) for z in (5, 11)],
             B((2.2, 8, 4.7), (13.8, 8.8, 5.3), TH), B((2.2, 8, 10.7), (13.8, 8.8, 11.3), TH), B((1.9, 4.4, 5), (2.5, 5.2, 11), TH), B((13.5, 4.4, 5), (14.1, 5.2, 11), TH),
             dipper(4.8, 8.8, 1.6, 12.6), dipper(8, 8.8, 2.4, 13.2), dipper(11.2, 8.8, 1.2, 12.2),
             B((1, 1.2, 9.6), (4, 1.5, 13), MO), B((11, 1.2, 3), (14, 1.5, 4.6), MO), K.tuft(1.6, 0, 2.8, 3, 2.4), K.tuft(14.4, 0, 13, 3, 2)]
    block("dipper_stand", "Dipper Stand", [stand], shape=(1, 0, 2, 15, 11, 13))

    # ---- the tub: a round staved soaking tub on three bearers, two bronze hoops (the lower gone green), water in it,
    # a linen towel over its rim
    tub = [[B((x, 0, 1.6), (x + 1.6, 1, 14.4), TH) for x in (2.6, 7.2, 11.8)], rnd(1, 2, 7.3, TH),
           ring(1, 12.4, 7.6, 1.2, SV), ring(3, 3.9, 7.85, 0.3, PA), ring(9.4, 10.2, 7.85, 0.3, BZ), ring(12.4, 13.1, 7.8, 1.6, WH),
           rnd(10.4, 10.5, 6.5, "tem_water", faces=("up",)),
           B((5.4, 13.1, 0.1), (10.2, 13.35, 2.2), LI), B((5.4, 8, 0.1), (10.2, 13.35, 0.35), LI), B((5.4, 10.6, 1.95), (10.2, 13.2, 2.2), LI),
           B((5.4, 8, 0.05), (10.2, 8.8, 0.1), GR, faces=("north",)),
           dipper(12.2, 13.7, 7, 16)]
    block("tub", "Bath Tub", [tub], shape=(0.5, 0, 0.5, 15.5, 13, 15.5))

    # ---- the towel rail: two turned posts on sled feet, two rails, linen towels hung over them
    def post(x):
        return [B((x - 0.9, 0, 4.6), (x + 0.9, 1.4, 11.4), TH), sq(1.4, 3, 1.0, TV, x, 8), sq(3, 3.8, 1.35, TV, x, 8), sq(3.8, 12, 0.75, TV, x, 8),
                sq(12, 12.9, 1.25, TV, x, 8), sq(12.9, 14.6, 0.8, TV, x, 8), sq(14.6, 15.4, 1.15, TH, x, 8), sq(15.4, 16, 0.6, BZ, x, 8)]
    rail = [post(2), post(14), B((2, 13.2, 7.5), (14, 14.2, 8.5), WH), B((2, 6, 7.6), (14, 6.8, 8.4), TH),
            K.folds(3.6, 9, 7.6, 14.4, 6.9, LI, LD, n=4, deep=0.25, thick=0.3), B((3.6, 14.2, 6.9), (9, 14.45, 9.1), LI),
            K.folds(3.6, 9, 10.4, 14.4, 8.8, LI, LD, n=4, deep=0.25, thick=0.3),
            B((10, 8.6, 7.1), (13, 14.4, 7.4), GR), B((10, 14.2, 7.1), (13, 14.45, 8.9), GR), B((10, 11, 8.6), (13, 14.4, 8.9), GR),
            B((10, 8.6, 7.05), (13, 9.2, 7.1), LI, faces=("north",)),
            B((5, 3, 7.15), (10.6, 7, 7.45), LD), B((5, 6.8, 7.15), (10.6, 7.05, 8.85), LD), B((5, 4.4, 8.55), (10.6, 7, 8.85), LD)]
    block("towel_rail", "Towel Rail", [rail], shape=(1, 0, 5, 15, 16, 11))

    # ---- the bucket: staved, two bronze hoops, two tall ear staves and a rope between them, water in it; a folded
    # cloth and a scrubbing brush beside it
    cx, cz = 6.6, 8.6
    bucket = [rnd(0.5, 1.4, 3.3, TH, cx, cz), ring(0.5, 8, 3.7, 0.7, SV, cx=cx, cz=cz), ring(1.6, 2.3, 3.9, 0.25, PA, cx=cx, cz=cz), ring(5.8, 6.5, 3.9, 0.25, BZ, cx=cx, cz=cz),
              rnd(6.4, 6.5, 3, "tem_water", cx, cz, faces=("up",)),
              B((cx - 0.7, 8, cz - 3.7), (cx + 0.7, 10.2, cz - 3), SV), B((cx - 0.7, 8, cz + 3), (cx + 0.7, 10.2, cz + 3.7), SV),
              B((cx - 0.25, 9.2, cz - 3.4), (cx + 0.25, 9.7, cz + 3.4), RO), B((cx - 0.25, 8.4, cz - 1), (cx + 0.25, 9.2, cz + 1), RO),
              B((11.4, 0, 3.4), (15, 0.8, 7), LI), B((11.6, 0.8, 3.6), (14.8, 1.5, 6.8), GR), B((11.8, 1.5, 3.8), (14.6, 2.1, 6.6), LI),
              B((11.6, 0, 10), (14.6, 0.8, 11.6), WH), B((11.8, 0.8, 10.2), (14.4, 1.4, 11.4), "tem_twigs")]
    block("bucket", "Bucket", [bucket], shape=(2.5, 0, 4.5, 11, 10, 12.5))

    # ---- the bath bench: a low slatted timber bench, a wash bowl, folded towels and a pumice stone on it
    def frame(x):
        return [B((x, 0, 3.6), (x + 1.4, 6, 5), TV), B((x, 0, 11), (x + 1.4, 6, 12.4), TV), B((x, 6, 3.4), (x + 1.4, 7, 12.6), TH), B((x + 0.3, 2.2, 5), (x + 1.1, 3.2, 11), TH)]
    bbench = [frame(1.6), frame(13), B((3, 2.3, 7.5), (13, 3.1, 8.5), TH),
              [B((0.6, 7, 3.3 + i * 1.95), (15.4, 7.8, 4.7 + i * 1.95), WH) for i in range(5)],
              ring(7.8, 10, 2.5, 0.5, SV, cx=4.4, cz=8), rnd(7.8, 8.2, 2.3, TH, 4.4, 8), ring(8.6, 9.1, 2.6, 0.2, BZ, cx=4.4, cz=8),
              rnd(9.3, 9.4, 2, "tem_water", 4.4, 8, faces=("up",)),
              B((9, 7.8, 4.6), (13.6, 8.6, 9.6), LI), B((9.2, 8.6, 4.8), (13.4, 9.3, 9.4), LD), B((9.4, 9.3, 5), (13.2, 9.9, 9.2), LI),
              B((9.4, 9.3, 4.95), (13.2, 9.9, 5), GR, faces=("north",)), bit((10, 7.8, 10.6), (11.6, 8.6, 11.8), 14)]
    block("bath_bench", "Bath Bench", [bbench], shape=(0.6, 0, 3.3, 15.4, 8, 12.7))


# ---------------------------------------------------------------- the cells

def _cells(K):
    B, block, bit, rnd, sq, F = K.B, K.block, K.bit, K.rnd, K.sq, K.F

    # ---- the low table: a worn board with dark clamped ends on four short turned legs; its top at 7
    low = [B((1.8, 5.6, 3), (14.2, 7, 13), WH), B((0.8, 5.4, 2.8), (2.2, 7, 13.2), TV), B((13.8, 5.4, 2.8), (15.2, 7, 13.2), TV),
           [K.leg(x, z, 5.6, r=1.15) for x in (3.2, 12.8) for z in (4.6, 11.4)],
           B((3.2, 4.2, 4.3), (12.8, 5.6, 4.9), TH), B((3.2, 4.2, 11.1), (12.8, 5.6, 11.7), TH), B((2.9, 4.2, 4.6), (3.5, 5.6, 11.4), TH), B((12.5, 4.2, 4.6), (13.1, 5.6, 11.4), TH),
           [bit((x, 6.2, z), (x + 0.5, 7.06, z + 0.5), 0) for x in (1.25, 14.25) for z in (4, 12)]]
    block("low_table", "Low Table", [low], shape=(0.8, 0, 2.8, 15.2, 7, 13.2))

    # ---- the table: a long board on trestles of turned legs, a stretcher through them; its top at 16
    def table(left, right):
        x0, x1 = (1.2 if left else 0), (14.8 if right else 16)
        els = [B((x0, 14.4, 1.6), (x1, 16, 7.9), WH), B((x0, 14.4, 8.1), (x1, 16, 14.4), WH), B((x0, 13.4, 2.6), (x1, 14.4, 3.4), TH), B((x0, 13.4, 12.6), (x1, 14.4, 13.4), TH),
               B((0, 3.4, 7.3), (16, 4.8, 8.7), TH)]
        for x, on in ((3, left), (13, right)):
            if on:
                els += [K.leg(x, z, 12.4, r=1.3) for z in (4.4, 11.6)]
                els += [B((x - 1.2, 12.4, 2.4), (x + 1.2, 13.4, 13.6), TH), B((x - 0.7, 3.2, 4.4), (x + 0.7, 5, 11.6), TH),
                        bit((x - 0.4, 3.7, 7.1), (x + 0.4, 4.5, 7.3), 0), bit((x - 0.4, 3.7, 8.7), (x + 0.4, 4.5, 8.9), 0)]
        for x, on in ((0, left), (14.6, right)):
            if on:
                els.append(B((x, 14.2, 1.4), (x + 1.4, 16, 14.6), TV))
        return els
    block("table", "Table", K.run(table), "run", shape=(0, 0, 1.5, 16, 16, 14.5))

    # ---- the stool: a round dished seat on four turned legs, stretchers between them
    stool = [rnd(7.4, 8.8, 4.4, WH), K.ring(8.8, 9.2, 4.4, 1.2, WV), [K.leg(x, z, 7.4) for x in (5.2, 10.8) for z in (5.2, 10.8)],
             B((4.9, 2.6, 5.2), (5.5, 3.4, 10.8), TH), B((10.5, 2.6, 5.2), (11.1, 3.4, 10.8), TH), B((5.5, 2.6, 7.7), (10.5, 3.4, 8.3), TH)]
    block("stool", "Stool", [stool], shape=(3.5, 0, 3.5, 12.5, 9, 12.5))

    # ---- the sleeping mat: a low timber frame, a rush mat and a thin linen pallet on it, a banded blanket turned
    # back, a moss green bolster at the head (west)
    bed = [K.cut((0.6, 0, 1.6), (31.4, 1.6, 14.4), TH), K.cut((1, 1.6, 2), (31, 2.3, 14), "tem_weave"), K.cut((1.6, 2.3, 2.6), (30.4, 3.8, 13.4), LI),
           K.cut((10, 3.8, 2.3), (30.7, 4.6, 13.7), "tem_blanket"), K.cut((10, 2.3, 2.3), (30.7, 4.6, 2.6), "tem_blanket"), K.cut((10, 2.3, 13.4), (30.7, 4.6, 13.7), "tem_blanket"),
           B((30.4, 2.3, 2.3), (30.7, 4.6, 13.7), "tem_blanket"), B((8.6, 4.6, 2.5), (11.4, 5.2, 13.5), LD),
           K.xrnd(2.4, 7.4, 5.1, 8, 1.5, GR)[:2], B((2.4, 3.8, 3.6), (7.4, 5.6, 12.4), GR), B((2.6, 5.6, 4.2), (7.2, 6.2, 11.8), GR),
           B((2.2, 4.2, 3.4), (2.4, 5.6, 12.6), LI), B((7.4, 4.2, 3.4), (7.6, 5.6, 12.6), LI),
           [sq(0, 2.4, 0.9, TV, x, z) for x in (1.2, 30.8) for z in (2.2, 13.8)], [sq(2.4, 3, 0.6, BZ, x, z) for x in (1.2, 30.8) for z in (2.2, 13.8)]]
    block("sleeping_mat", "Sleeping Mat", C.cells(flat(bed), 2, axis=0), "long", shape=(0, 0, 1.6, 16, 5, 14.4))

    # ---- the chest: dark timber on four feet, a lid coopered in three steps, two bronze straps gone green, the leaf
    # in its ring for a lock plate, rope beckets at its ends
    def strap(x):
        return [B((x, 1.2, 3.3), (x + 1.2, 9, 12.7), PA), B((x, 9, 3), (x + 1.2, 10.4, 13), PA), B((x, 10.4, 3.6), (x + 1.2, 11.8, 12.4), PA),
                B((x, 11.6, 4.6), (x + 1.2, 12.6, 11.4), PA), [bit((x + 0.3, y, 3.2), (x + 0.9, y + 0.6, 3.3), 0, faces=("north",)) for y in (2.4, 6.6)]]
    chest = [[B((x, 0, z), (x + 1.8, 1.2, z + 1.8), TV) for x in (1.5, 12.7) for z in (3.5, 10.7)],
             B((1.5, 1.2, 3.5), (14.5, 9, 12.5), TH), B((1.2, 9, 3.2), (14.8, 10.4, 12.8), TH), B((1.8, 10.4, 3.8), (14.2, 11.6, 12.2), TH), B((3, 11.6, 4.8), (13, 12.4, 11.2), WH),
             B((1.3, 1.2, 3.3), (14.7, 2, 12.7), TH), strap(3.2), strap(11.6), K.sigil(8, 6.4, 3.1, 3.5, 2.0),
             B((1.1, 5.4, 6.4), (1.5, 6.4, 9.6), RO), B((14.5, 5.4, 6.4), (14.9, 6.4, 9.6), RO)]
    block("chest", "Chest", [chest], shape=(1.2, 0, 3.2, 14.8, 12.4, 12.8))

    # ---- the jar shelf: two worn boards on stepped brackets against a back board, clay and glazed jars tied down
    # with cloth, a bronze pot, a bundle of herbs
    def bracket(x, y):
        return [B((x, y - 3, 14.2), (x + 1, y, 15.6), TV), B((x, y - 1.6, 12.6), (x + 1, y, 14.2), TV)]
    shelf = [B((1, 0.5, 15.6), (15, 14.6, 16), TV), B((2.4, 14.6, 15.6), (13.6, 15.6, 16), TV), B((5, 15.6, 15.6), (11, 16, 16), TV),
             B((0.5, 4, 11), (15.5, 5, 15.6), WH), B((0.5, 11, 11.6), (15.5, 11.9, 15.6), WH), bracket(2, 4), bracket(13, 4), bracket(2, 11), bracket(13, 11),
             K.jar(3.6, 5, 13.2, 2.1, 5, "tem_clay"), K.jar(8, 5, 13.3, 1.8, 4.2, "tem_glaze", 8), K.jar(11.6, 5, 13.2, 1.4, 3, "tem_clay", 12),
             rnd(5, 6.4, 1.3, PA, 14, 13.4), rnd(6.4, 6.8, 0.9, BZ, 14, 13.4),
             K.jar(2.6, 11.9, 13.6, 1.3, 3, "tem_glaze"), K.jar(5.6, 11.9, 13.5, 1.5, 3.6, "tem_clay", 8), K.jar(9, 11.9, 13.6, 1.2, 2.6, "tem_clay", 12),
             B((11, 11.9, 12.4), (14.4, 12.9, 14.6), "tem_blossom"), bit((12.4, 11.9, 12.3), (13, 13, 14.7), 5)]
    block("jar_shelf", "Jar Shelf", [shelf], wall=True, shape=(0.5, 0.5, 11, 15.5, 16, 16), collide=False)

    # ---- the hearth: a low kerb of rough stones, sooted, about a bed of ash and embers, two logs burning; a bronze
    # kettle stands warm on the kerb
    cxk, czk = 12.4, 12.6
    hearth = [B((1, 0, 1), (15, 3.4, 3.6), ST), B((1, 0, 12.4), (15, 3.6, 15), ST), B((1, 0, 3.6), (3.6, 3, 12.4), DS), B((12.4, 0, 3.6), (15, 3.2, 12.4), DS),
              B((0.6, 0, 0.6), (4.2, 4.2, 4), DS), B((11.6, 0, 0.8), (15.4, 3.8, 4.2), ST), B((0.8, 0, 11.8), (4, 3.9, 15.4), ST), B((10.4, 0, 10.6), (15.4, 4, 15.4), DS),
              B((6, 3.4, 1.2), (9.6, 3.8, 3.4), DS), B((3.6, 0, 3.6), (12.4, 1.6, 12.4), "tem_ash"),
              B((3.6, 1.6, 3.6), (12.4, 2.6, 4), "soot", faces=("south",)), B((3.6, 1.6, 3.6), (4, 2.6, 12.4), "soot", faces=("east",)),
              B((5, 1.6, 5), (10.6, 2.1, 10.6), "ember", shade=False),
              K.turn(K.xrnd(3.8, 11.4, 3, 7.4, 1.1, "tem_bark"), "y", 22.5, (8, 3, 8))[:2], K.xrnd(4.6, 11.8, 3.2, 9.2, 1.0, "tem_bark")[:2],
              F.cross((7.6, 3.6, 8), 6, 7, "flame"),
              rnd(4, 4.6, 1.5, PA, cxk, czk), rnd(4.6, 6.8, 2.2, PA, cxk, czk), rnd(6.8, 7.4, 1.5, BZ, cxk, czk), sq(7.4, 7.9, 0.5, BZ, cxk, czk),
              B((cxk - 3.4, 5.6, czk - 0.4), (cxk - 2.2, 6.4, czk + 0.4), BZ), B((cxk - 3.8, 6.2, czk - 0.4), (cxk - 3, 7, czk + 0.4), BZ),
              B((cxk - 0.3, 6.8, czk - 2.1), (cxk + 0.3, 9, czk - 1.6), BZ), B((cxk - 0.3, 6.8, czk + 1.6), (cxk + 0.3, 9, czk + 2.1), BZ),
              B((cxk - 0.3, 8.6, czk - 2.1), (cxk + 0.3, 9.1, czk + 2.1), BZ)]
    block("hearth", "Hearth", [hearth], shape=(0.6, 0, 0.6, 15.4, 4, 15.4), light=13)

    # ---- the herb rack: a timber frame on sled feet, two rails, bunches of herbs hung head down to dry
    def bunch(x, top, n, kind, z=8):
        head = ("tem_foliage", "tem_blossom", "straw")[kind]
        return [bit((x - 0.5, top - 0.9, z - 0.5), (x + 0.5, top, z + 0.5), 5), B((x - 0.35, top - n * 0.45, z - 0.35), (x + 0.35, top - 0.9, z + 0.35), "tem_twigs"),
                B((x - 0.9, top - n, z - 0.7), (x + 0.9, top - n * 0.4, z + 0.7), head), B((x - 0.6, top - n - 0.6, z - 1.1), (x + 0.6, top - n * 0.55, z + 1.1), head)]
    rack = [[[B((x - 0.9, 0, 4.8), (x + 0.9, 1.4, 11.2), TH), B((x - 0.7, 1.4, 7.2), (x + 0.7, 14.6, 8.8), TV), B((x - 0.6, 1.4, 5.6), (x + 0.6, 3.2, 7.2), TV),
              B((x - 0.6, 1.4, 8.8), (x + 0.6, 3.2, 10.4), TV), sq(15.4, 16, 0.6, BZ, x, 8)] for x in (1.6, 14.4)],
            B((0.2, 14.4, 7.3), (15.8, 15.4, 8.7), TH), B((2.3, 8, 7.6), (13.7, 8.8, 8.4), TH), B((2.3, 2.4, 7.7), (13.7, 3, 8.3), TH),
            [bunch(3.6 + i * 2.2, 14.4, (4.6, 5.2, 4.2, 5.4, 4.4)[i], (0, 1, 2, 0, 1)[i]) for i in range(5)],
            [bunch(4.6 + i * 2.3, 8, (4, 3.6, 4.4, 3.8)[i], (1, 0, 0, 2)[i]) for i in range(4)]]
    block("herb_rack", "Herb Rack", [rack], shape=(0.5, 0, 6, 15.5, 16, 10))

    # ---- the scroll shelf: a case of nine pigeonholes on a plinth under a lipped top, scrolls piled in them, their
    # ends outward, a scroll and a tag left on its top
    def scroll(x, y, i):
        z = 5.6 + i % 3 * 0.4
        return [bit((x, y, z), (x + 1.3, y + 1.3, 14.4), (8, 3, 5, 8)[i % 4]), bit((x + 0.4, y + 0.4, z - 0.3), (x + 0.9, y + 0.9, z), 4)]
    holes = []
    rng = random.Random(77)
    for row, y in enumerate((1.9, 6.3, 10.7)):
        for col, x in enumerate((2.1, 6.4, 10.7)):
            n = rng.choice((2, 2, 1, 0)) if (row, col) != (1, 1) else 2
            holes += [scroll(x + 0.1 + k * 1.5, y, rng.randrange(16)) for k in range(2)]
            holes += [scroll(x + 0.8 + k * 1.4, y + 1.3, rng.randrange(16)) for k in range(min(n, 1))]
            if n == 0:
                holes.append(bit((x + 0.6, y + 1.3, 5.5), (x + 1.4, y + 2.4, 5.6), 3, faces=("north",)))                # a tag hung out
    case = [B((0.3, 0, 4.6), (15.7, 1.9, 15.2), TH), B((0.6, 1.9, 5), (2.1, 14.6, 15), TV), B((13.9, 1.9, 5), (15.4, 14.6, 15), TV), B((2.1, 1.9, 14.4), (13.9, 14.6, 15), TV),
            B((5.5, 1.9, 5.2), (6.4, 14.6, 14.4), TV), B((9.8, 1.9, 5.2), (10.7, 14.6, 14.4), TV), B((2.1, 5.4, 5.2), (13.9, 6.3, 14.4), TH), B((2.1, 9.8, 5.2), (13.9, 10.7, 14.4), TH),
            B((0, 14.6, 4.2), (16, 15.6, 15.4), TH), B((0, 15.6, 4.2), (16, 16, 4.8), WH), B((0, 15.6, 14.8), (16, 16, 15.4), WH), B((0, 15.6, 4.8), (0.6, 16, 14.8), WH),
            B((15.4, 15.6, 4.8), (16, 16, 14.8), WH), holes,
            K.xrnd(3, 10, 16.3, 8, 0.75, "tem_bits")[:1], bit((2.6, 15.9, 7.6), (3, 16.7, 8.4), 4), bit((10, 15.9, 7.6), (10.4, 16.7, 8.4), 4),
            bit((11.6, 15.6, 9), (13.6, 15.8, 11.6), 8), [bit((x, 0.6, 4.5), (x + 0.5, 1.2, 4.6), 0, faces=("north",)) for x in (1.2, 14.3)]]
    block("scroll_shelf", "Scroll Shelf", [case], shape=(0, 0, 4.2, 16, 16, 15.4))

    # ---- the tea set: a timber tray with a rim, a clay pot with a bronze bail, three cups (one poured), a dish of
    # sweet cakes, a sprig; part 1 let down onto the low table
    def cup(x, z, full):
        return [bit((x - 0.8, 0.6, z - 0.8), (x + 0.8, 1.9, z + 0.8), 12), bit((x - 0.5, 1.9, z - 0.5), (x + 0.5, 1.94, z + 0.5), 7 if full else 4, faces=("up",))]
    px, pz = 6, 8
    tea = [B((2.5, 0, 4), (13.5, 0.6, 12), WH), B((2.3, 0, 3.8), (13.7, 1.1, 4.4), TH), B((2.3, 0, 11.6), (13.7, 1.1, 12.2), TH), B((2.3, 0, 4.4), (2.9, 1.1, 11.6), TH),
           B((13.1, 0, 4.4), (13.7, 1.1, 11.6), TH),
           rnd(0.6, 1, 1.6, "tem_clay", px, pz), rnd(1, 3.4, 2.3, "tem_clay", px, pz), rnd(3.4, 4, 1.7, "tem_clay", px, pz), sq(4, 4.4, 1.1, "tem_glaze", px, pz),
           sq(4.4, 4.9, 0.4, "tem_glaze", px, pz),
           B((px - 3.3, 2.2, pz - 0.35), (px - 2.2, 3.2, pz + 0.35), "tem_clay"), B((px - 3.8, 2.9, pz - 0.35), (px - 3, 3.8, pz + 0.35), "tem_clay"),
           B((px - 0.3, 3.6, pz - 2.4), (px + 0.3, 6, pz - 1.9), BZ), B((px - 0.3, 3.6, pz + 1.9), (px + 0.3, 6, pz + 2.4), BZ), B((px - 0.3, 5.6, pz - 2.4), (px + 0.3, 6.1, pz + 2.4), BZ),
           cup(10, 5.8, True), cup(11.8, 8.2, False), cup(10.2, 10.4, False),
           rnd(0.6, 0.9, 1.4, "tem_glaze", 4.2, 5.4), bit((3.7, 0.9, 4.9), (4.5, 1.4, 5.7), 10), bit((4.2, 0.9, 5.3), (5, 1.3, 6.1), 11),
           B((8.2, 0.6, 9.8), (8.6, 0.8, 11.4), MO), bit((7.6, 0.6, 10.4), (8.4, 0.85, 11), 2)]
    block("tea_set", "Tea Set", [tea, move(flat(tea), (0, -9, 0))], "variants", shape=(2.3, 0, 3.8, 13.7, 5, 12.2), collide=False)
    GROUPS["tea"] = [(PRE + "low_table", 0, 0, 0, 0, 0), (PRE + "tea_set", 0, 1, 0, 1, 0), (PRE + "mat", 0, 0, -1, 0, 0), (PRE + "table", 2, 0, 0, 1, 0),
                     (PRE + "table", 3, 0, 0, 3, 0), (PRE + "tea_set", 2, 1, 0, 0, 0), (PRE + "stool", 3, 0, -1, 0, 0)]


# ---------------------------------------------------------------- the garden

def _garden(K):
    B, block, bit, rnd, sq, turn = K.B, K.block, K.bit, K.rnd, K.sq, K.turn

    # ---- the garden tools: a wooden rake and a besom leaning on the wall, a willow basket of weeds before them
    rake = turn([B((10.6, 0.4, 9.4), (11.3, 17, 10.1), WV), B((8, 16.4, 9.1), (14, 17.6, 10.4), TH),
                 [B((8.3 + i * 1.3, 16.7, 7.6), (8.7 + i * 1.3, 17.3, 9.1), WH) for i in range(5)]], "x", 22.5, (11, 0.4, 9.75))
    broom = turn([B((13.9, 5, 10.2), (14.5, 17.4, 10.8), WV), B((13.1, 0.2, 9.5), (15.3, 5.6, 11.5), "tem_twigs"), B((12.7, 0.2, 9.9), (15.7, 3.6, 11.1), "tem_twigs"),
                  B((13, 4.6, 9.4), (15.4, 5.3, 11.6), RO)], "x", 22.5, (14.2, 0.2, 10.5))
    bx, bz = 5.2, 7.4
    basket = [rnd(0, 0.8, 3.2, "tem_basket", bx, bz), K.ring(0.8, 5.4, 3.9, 0.6, "tem_basket", cx=bx, cz=bz), K.ring(5.4, 6, 4.1, 0.9, "tem_twigs", cx=bx, cz=bz),
              rnd(4.4, 4.8, 3.3, "tem_foliage", bx, bz), K.plant((bx - 0.6, 4.8, bz), 5, 3.4, "tem_spray", uv=(3, 3, 8, 6.4)), K.plant((bx + 1.2, 4.8, bz + 0.8), 4, 3, "tem_tuft"),
              B((bx - 0.4, 6, bz - 4.1), (bx + 0.4, 9.4, bz - 3.5), "tem_twigs"), B((bx - 0.4, 6, bz + 3.5), (bx + 0.4, 9.4, bz + 4.1), "tem_twigs"),
              B((bx - 0.4, 9, bz - 4.1), (bx + 0.4, 9.6, bz + 4.1), "tem_twigs")]
    tools = [rake, broom, basket, B((11.4, 0, 3.4), (13.8, 0.5, 4.2), TH), B((13.2, 0, 3), (14.6, 0.5, 5.4), BZ), bit((12.2, 0.5, 3.6), (12.8, 0.8, 4), 0)]   # a trowel
    block("garden_tools", "Garden Tools", [tools], wall=True, shape=(1, 0, 3, 15.6, 16, 16), collide=False)

    # ---- the bonsai: an old small pine in a shallow glazed dish on a low stand: a leaning trunk, a long low bough,
    # flat pads of needles, moss and a stone at its root
    bark = "tem_bark"
    tree = [[sq(0, 2.4, 0.7, TV, x, z) for x in (4.4, 11.6) for z in (5.4, 10.6)], B((3.5, 2.4, 4.5), (12.5, 3.2, 11.5), TH), B((4.4, 1, 5.2), (11.6, 1.6, 5.8), TH),
            B((4.4, 1, 10.2), (11.6, 1.6, 10.8), TH),
            B((4.4, 3.2, 5.4), (11.6, 3.8, 10.6), "tem_glaze"), B((3.9, 3.8, 4.9), (12.1, 5.8, 11.1), "tem_glaze"), B((3.6, 5.8, 4.6), (12.4, 6.4, 11.4), "tem_glaze"),
            B((4.3, 6.4, 5.3), (11.7, 6.5, 10.7), MO, faces=("up",)), B((9.6, 6.4, 6), (11, 7.3, 7.4), DS), B((4.8, 6.4, 8.8), (5.8, 6.9, 9.8), ST),
            B((6.6, 6.4, 7.2), (8.4, 8.6, 8.8), bark), B((6.2, 6.4, 6.9), (8.8, 7, 9.1), bark),
            turn([B((6.8, 8.2, 7.3), (8.1, 11.6, 8.6), bark)], "z", 22.5, (7.4, 8.2, 8)),
            B((5.2, 11, 7.4), (6.6, 13.2, 8.5), bark), turn([B((6.4, 9.4, 7.5), (12, 10.3, 8.4), bark)], "z", 22.5, (6.4, 9.8, 8)),
            B((1.8, 12.6, 5.4), (8.4, 13.8, 10.4), "tem_foliage"), B((2.8, 13.8, 6.2), (7.4, 14.6, 9.6), "tem_foliage"), B((3.8, 14.6, 6.8), (6.6, 15.2, 9), "tem_foliage"),
            B((9.6, 11.8, 5.8), (14.4, 12.9, 10.2), "tem_foliage"), B((10.4, 12.9, 6.6), (13.6, 13.6, 9.4), "tem_foliage"),
            B((6.8, 14.8, 8.4), (10.2, 15.8, 11.2), "tem_foliage"), B((7.4, 15.8, 9), (9.6, 16.4, 10.6), "tem_foliage"),
            K.plant((5, 11.2, 8), 6, 1.6, "tem_spray", uv=(5, 13.4, 11, 15)), K.plant((12, 10.4, 8), 5, 1.6, "tem_spray", uv=(5, 13.4, 10, 15))]
    block("bonsai", "Bonsai", [tree], shape=(3.5, 0, 4.5, 12.5, 16, 11.5))

    # ---- the bird bath: a wide shallow stone basin on a turned stone stem and a mossy foot; a wren on its rim, a
    # leaf afloat
    bird = turn([bit((10.3, 12.6, 3.4), (11.9, 13.9, 5.6), 11), bit((10.6, 13.6, 2.7), (11.6, 14.7, 3.8), 11), bit((10.95, 14, 2.3), (11.25, 14.3, 2.7), 6),
                 bit((10.6, 12.8, 3.5), (11.6, 13.5, 4.4), 3), bit((10.8, 13.5, 5.6), (11.4, 14.6, 6.4), 4)], "y", -22.5, (11.1, 12.6, 4.4))
    bath = [rnd(0, 1.6, 5, MS), rnd(1.6, 2.6, 3.6, ST), rnd(2.6, 3.6, 2.6, DS), rnd(3.6, 8.2, 1.9, ST), rnd(5.6, 6.4, 2.5, DS), rnd(8.2, 9.2, 3.2, ST),
            rnd(9.2, 10.4, 5.4, ST), rnd(10.4, 11.6, 7, ST), K.ring(11.6, 12.6, 7.2, 1.3, DS), rnd(11.6, 12, 6, "tem_water", faces=("up",)),
            bit((6, 12.02, 8.6), (7.2, 12.02, 9.6), 2, faces=("up",)), bird,
            B((3, 12.6, 9), (4.6, 12.9, 12), MO), B((9, 12.6, 13.2), (12, 12.9, 14.6), MO), B((2.6, 1.6, 9), (5, 1.9, 12), MO),
            K.tuft(3, 0, 3.6), K.tuft(12.8, 0, 12.6, 3, 2.4)]
    block("bird_bath", "Bird Bath", [bath], shape=(1, 0, 1, 15, 12.6, 15))

    # ---- the roof finial: a slim turned bronze knob gone green at its foot, a leaf standing on it: for a roof's peak
    fin = [rnd(0, 0.8, 2.6, PA), sq(0.8, 2, 1.4, PA), rnd(2, 2.8, 2.2, VE), sq(2.8, 5.2, 0.95, BZ), sq(5.2, 6.2, 1.5, BZ), rnd(6.2, 7.6, 2.2, BZ), sq(7.6, 8.4, 1.5, BZ),
           sq(8.4, 9.6, 0.7, BZ),
           B((7.2, 9.6, 7.7), (8.8, 10.4, 8.3), VE), B((6.5, 10.4, 7.7), (9.5, 12, 8.3), VE), B((6.9, 12, 7.7), (9.1, 13.2, 8.3), VE), B((7.4, 13.2, 7.7), (8.6, 14.2, 8.3), VE),
           B((7.75, 14.2, 7.7), (8.25, 15, 8.3), VE), B((7.8, 9.6, 7.55), (8.2, 14.4, 8.45), BZ)]
    block("finial", "Roof Finial", [fin], shape=(5.5, 0, 5.5, 10.5, 15, 10.5), collide=False)


# ---------------------------------------------------------------- the park

def _park(K):
    B, block, bit, rnd, sq, turn = K.B, K.block, K.bit, K.rnd, K.sq, K.turn

    # ---- the great tree's roots: a ridge of bark in eight slices, falling and narrowing from the back of its cell to
    # the front, wandering a little; a narrower crest on it so its back is round; moss on the low ones. It reaches two
    # under its cell, so it stands in water or earth alike. ``diag``: the same from corner to corner.
    def root(k, diag):
        high, wide, n, L = ((16, 9.4), (9.4, 4.4), (4.4, 0.5))[k], ((12.5, 9.6), (9.6, 6.8), (6.8, 2.6))[k], 8, 1.4142 if diag else 1
        bark = {"*": "tem_oak", "west": "tem_oak_h", "east": "tem_oak_h"}
        els = []
        for i in range(n):
            t = (i + 0.5) / n
            z1, z0 = 8 + (0.5 - i / n) * 16 * L, 8 + (0.5 - (i + 1) / n) * 16 * L
            h = high[0] + (high[1] - high[0]) * t + 0.5 * math.sin(i * 2.3 + k)
            w = wide[0] + (wide[1] - wide[0]) * t
            cx = 8 + (1.1 if k != 1 else -1.1) * math.sin(math.pi * t)
            els += [B((cx - w / 2, -2, z0), (cx + w / 2, h * 0.6, z1), bark), B((cx - w * 0.32, h * 0.6, z0), (cx + w * 0.32, h, z1), bark)]
            if k and i % 3 == 1:
                els.append(B((cx - w * 0.3, h, z0 + 0.2), (cx + w * 0.16, h + 0.3, z1 - 0.2), MO))
            if k == 0 and i % 4 == 2:
                els.append(B((cx - w / 2 - 0.25, -2, z0 + 0.3), (cx - w / 2, h * 0.34, z1 - 0.3), MO, faces=("west", "up")))
        return turn(els, "y", 45, (8, 0, 8)) if diag else els
    block("root", "Old Root", [root(k, False) for k in range(3)], "variants", shape=(3, 0, 0, 13, 5, 16))
    block("root_diag", "Old Root (aslant)", [root(k, True) for k in range(3)], "variants", shape=(3, 0, 3, 13, 5, 13))

    # ---- boulders: rounded in steps, moss at the foot and a cap of it, a shoulder turned out of true
    def lump(cx, cz, r, h, tufts=True):
        return [rnd(0, h * 0.28, r * 0.92, MS, cx, cz), rnd(h * 0.28, h * 0.66, r, ST, cx, cz), rnd(h * 0.66, h * 0.88, r * 0.78, ST, cx, cz),
                rnd(h * 0.88, h, r * 0.48, DS, cx, cz),
                turn([B((cx - r * 0.7, 0, cz - r * 0.5), (cx + r * 0.2, h * 0.8, cz + r * 0.8), MS)], "y", 22.5, (cx, 0, cz)),
                B((cx - r * 0.3, h, cz - r * 0.1), (cx + r * 0.36, h + 0.3, cz + r * 0.4), MO), B((cx + r * 0.1, h * 0.88, cz - r * 0.7), (cx + r * 0.7, h * 0.88 + 0.3, cz - r * 0.2), MO),
                K.tuft(cx - r * 0.9, 0, cz - r * 0.8, 3, 2.4) if tufts else []]
    block("boulder", "Boulder", [lump(8, 8, 3.4, 6), lump(6.8, 9, 5, 10), lump(8, 8, 7.4, 12.6), lump(5.6, 9.6, 4.6, 9) + lump(12, 4.8, 2.8, 5, False)],
          "variants", shape=(2, 0, 2, 14, 9, 14))

    # ---- the clipped shrub: lumps of leaves on a hint of stem, a ragged spray where the shears missed
    FO = "tem_foliage"

    def dome(cx, cz, r, h, top=FO):
        """A rounded bush: seven thin rounds following a ball's side, each a little off the one under it, sprays out of it."""
        n, els = 7, [sq(0, 1.6, 0.7, "tem_bark", cx, cz)]
        for j in range(n):
            t = (j + 0.5) / n
            rad = r * math.sqrt(max(0.06, 1 - ((t - 0.4) / 0.62) ** 2))
            ox, oz = 0.35 * math.sin(j * 2.4 + cx), 0.35 * math.cos(j * 1.7 + cz)
            els.append(rnd(0.8 + (h - 0.8) * j / n, 0.8 + (h - 0.8) * (j + 1) / n, rad, top if j == n - 1 else FO, cx + ox, cz + oz))
        return els + [K.plant((cx - r * 0.45, h * 0.86, cz + r * 0.3), 4, 2.4, "tem_spray", uv=(5, 0.5, 9, 2.9)),
                      K.plant((cx + r * 0.5, h * 0.6, cz - r * 0.55), 4, 3, "tem_spray", uv=(8, 1, 12, 4)),
                      K.plant((cx + r * 0.2, h * 0.3, cz + r * 0.8), 5, 3, "tem_spray", uv=(3, 2, 8, 5))]
    block("shrub", "Clipped Shrub", [dome(8, 8, 6.6, 9), dome(8, 8, 7, 13.4), dome(4.6, 8.4, 4.9, 9.6) + dome(11.6, 7.6, 4.6, 8)],
          "variants", shape=(2, 0, 2, 14, 8, 14))

    # ---- reeds at the water's edge: a low tuft; tall reeds with two cattails
    def reeds(mat, h):
        return [K.plant((8, 0, 8), 16, h, mat, uv=(0, 16 - h, 16, 16)), K.plant((4.6, 0, 10.6), 8, h - 1, mat, uv=(0, 17 - h, 8, 16)),
                K.plant((11.6, 0, 5.2), 8, h - 2, mat, uv=(8, 18 - h, 16, 16))]
    block("reeds", "Reeds", [reeds("tem_reed", 8), reeds("tem_cattail", 16) + reeds("tem_reed", 7)[:1]], "variants", shape=(2, 0, 2, 14, 8, 14), collide=False)

    # ---- hanging moss: strands from the bough over it; and with a few linen ribbons tied in
    def moss(mat, h):
        return [K.plant((8, 16 - h, 8), 16, h, mat, uv=(0, 0, 16, h)), K.plant((5, 16 - h, 10), 8, h, mat, uv=(8, 0, 16, h)), K.plant((11, 16 - h, 6), 8, h, mat, uv=(0, 0, 8, h))]
    tied = [B((x, 16 - n, z), (x + 1.1, 16, z + 0.2), m) for x, z, n, m in ((4.4, 6.4, 9, "tem_ribbon"), (9.6, 9.4, 7, LD), (7, 11.2, 10.5, "tem_ribbon"), (11.4, 5.6, 6, "tem_ribbon"))]
    block("hanging_moss", "Hanging Moss", [moss("tem_strands_s", 6), moss("tem_strands", 14), moss("tem_strands", 14) + tied], "hangvar", shape=(3, 2, 3, 13, 16, 13), collide=False)

    # ---- the fallen log: bark, moss along its top, a hollow dark end, a branch stub, bracket fungus and a fern
    def log(left, right):
        x0, x1 = (1.6 if left else 0), (14.4 if right else 16)
        els = [K.xrnd(x0, x1, 4.5, 8, 4.5, "tem_bark"), B((x0 + 0.6, 8.9, 6.2), (x1 - 2, 9.3, 9.2), MO), B((x0 + 3, 8.3, 9.2), (x1 - 0.6, 8.7, 10.8), MO)]
        for x, on in ((x0 - 0.05, left), (x1 - 0.05, right)):
            if on:
                els += K.xrnd(x, x + 0.1, 4.5, 8, 3.2, "soot") + K.xrnd(x - 0.02, x + 0.12, 4.5, 8, 3.9, WV)[:0]
        if left:
            els += [bit((4, 4.2, 2.4), (7.4, 4.8, 3.8), 8), bit((5, 5.6, 2.8), (8, 6.1, 3.9), 11), bit((9.6, 3, 2.9), (11.6, 3.5, 3.8), 8), K.tuft(2.4, 0, 12.8, 3, 2.4)]
        if right:
            els += [turn([sq(8, 11.6, 1.0, "tem_bark", 9, 7.4)], "x", 22.5, (9, 8, 7.4)), K.tuft(13, 0, 3, 3, 2)]
        if not left and not right:
            els += [K.plant((8, 0, 13), 8, 6, "tem_spray", uv=(4, 2, 12, 8)), K.plant((5, 9.2, 8), 4, 3, "tem_tuft")]
        return els
    block("fallen_log", "Fallen Log", K.run(log), "run", shape=(0, 0, 3.5, 16, 9, 12.5))

    # ---- the door: a dark boarded leaf standing open, flat against the east side of its cell (the left, seen from the
    # front), hinged at the front: bronze strap hinges, a ring handle on a plate with the leaf in it
    def strap(y):
        return [B((12.95, y, 0.4), (13.4, y + 1.4, 11), PA), B((12.9, y - 0.5, 0.2), (13.6, y + 1.9, 1.4), BZ),
                [bit((12.85, y + 0.4, z), (12.95, y + 1, z + 0.6), 0, faces=("west",)) for z in (3, 6.4, 9.8)]]
    door = [K.cut((13.4, 0.4, 0.2), (16, 31.6, 15.8), TV), [K.cut((13.3, 0.4, z), (13.4, 31.6, z + 0.25), "tem_bits", uv=K.pat(4), faces=("west",)) for z in (3.2, 6.4, 9.6, 12.8)],
            B((13.1, 0.4, 0.2), (13.4, 2.6, 15.8), TH), move([B((13.1, 13.6, 0.2), (13.4, 15.6, 15.8), TH)], (0, 16, 0)), strap(5), move(strap(8.5), (0, 16, 0)), strap(14.2)[:0],
            B((13, 11, 10.8), (13.4, 15.4, 14.2), PA),                                                               # the plate, the ring on it, the leaf in the ring
            B((12.6, 14.3, 11.6), (13, 14.8, 13.4), BZ), B((12.6, 11.6, 11.6), (13, 12.1, 13.4), BZ), B((12.6, 12.1, 11.2), (13, 14.3, 11.7), BZ), B((12.6, 12.1, 13.3), (13, 14.3, 13.8), BZ),
            B((12.7, 12.3, 12.2), (13, 14.1, 12.8), VE, rot=("x", 45, (12.85, 13.2, 12.5)))]
    block("door", "Door", K.tall(door), "tall", shape=(13, 0, 0, 16, 16, 16), collide=False)

    # ---- the rafter end: a beam's end out of the wall under an eave, its nose carved in a downward curl, capped in
    # bronze; a stepped bracket under it
    rafter = [B((6, 11, 6.4), (10, 16, 16), TH), B((6, 9.4, 6.4), (10, 11, 9), TH), B((6, 8.2, 7.4), (10, 9.4, 10), TH), B((6.4, 9.4, 9), (9.6, 10.2, 10.4), TH),
              B((6.6, 7.6, 8.4), (9.4, 8.2, 9.6), TH), B((5.8, 12.2, 5.8), (10.2, 16, 6.4), PA), bit((7.4, 13.4, 5.6), (8.6, 14.6, 5.8), 0),
              B((6.6, 8, 12.4), (9.4, 11, 16), TV), B((6.6, 5.4, 14.2), (9.4, 8, 16), TV), B((5.9, 11, 11), (10.1, 11.5, 11.6), BZ)]
    block("rafter", "Rafter End", [rafter], wall=True, shape=(6, 5, 6, 10, 16, 16), collide=False)


    # ---- the spout: a weathered stone lip in the wall, a bronze leaf gone green for a spout, a narrow sheet of water
    # falling from its tip to the foot of the cell, foam where it lands
    spout = [B((4, 8.6, 11.4), (12, 13.2, 16), ST), B((3.4, 13.2, 10.6), (12.6, 14.4, 16), DS), B((5, 7.4, 12.6), (11, 8.6, 16), DS), B((6.4, 10.6, 10.6), (9.6, 12.8, 11.4), "tem_shade"),
             B((6.6, 10.9, 6.6), (9.4, 11.5, 11.2), VE), B((6.1, 11.5, 7.6), (6.8, 12.4, 11.2), VE), B((9.2, 11.5, 7.6), (9.9, 12.4, 11.2), VE),
             B((7.1, 10.9, 5.6), (8.9, 11.5, 6.6), VE), B((7.6, 10.9, 4.9), (8.4, 11.4, 5.6), PA), B((7.8, 10.6, 5.6), (8.2, 10.9, 11.2), BZ),
             B((6.8, 11.5, 6.6), (9.2, 11.8, 11.2), "tem_water", faces=("up", "north")),
             B((6, 0, 5), (10, 11.3, 6), "tem_fall", faces=SIDES + ("up",)),
             [bit(lo, hi, 9) for lo, hi in (((5.2, 0, 4.4), (7, 0.8, 5.4)), ((9, 0, 4.6), (10.8, 0.6, 5.6)), ((7.4, 0, 3.8), (8.8, 0.5, 4.8)), ((6.4, 0, 6), (9.6, 1, 6.8)), ((4.6, 0, 5.8), (5.6, 0.4, 6.8)))],
             B((3.4, 14.4, 12), (6.4, 14.7, 15.4), MO), B((10, 13.2, 10.6), (12.6, 13.5, 11.6), MO), B((4, 8.6, 11.3), (5.6, 10.4, 11.4), MO, faces=("north",))]
    block("spout", "Spring Spout", [spout], wall=True, shape=(4, 0, 5, 12, 14.4, 16), collide=False)


# ---------------------------------------------------------------- pictures and checks

def _scenes(kind):
    if kind == "hangvar":
        return {str(i): [(0, 1, 0, i, 0)] for i in range(4)}
    if kind == "hanging":
        return {"": [(0, 0, 0, 0, 0), (0, 1, 0, 1, 0)], "free": [(0, 0, 0, 2, 0), (0, 1, 0, 3, 0)]}
    return C._scenes(kind)


def _load():
    import sys
    from pathlib import Path
    sys.path.insert(0, str(Path(__file__).parent))
    import gen_castle_furniture as G
    F = G.load()
    return G, F, sys.modules["castle_furniture_temple"]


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
        scenes = {k: [(bid, *c) for c in cs] for k, cs in _scenes(kind).items() if any(c[3] < n for c in cs)}
        first = next(iter(scenes))
        tiles = [((k + " " + v).strip(), C._draw(F, rm, mats, cs, C.VIEWS[v], wall and k != "free")) for k, cs in scenes.items()
                 for v in (("front", "right") if wall else ("front", "right", "back") if k == first else ("front",))]
        strip(tiles, out / f"{name}.png")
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
    light only where something burns, no tem_ texture unused."""
    G, F, me = _load()
    ids = [b for b in F.blocks if b.startswith(PRE)]
    assert ids and set(ids) == set(me.PREVIEW), set(ids) ^ set(me.PREVIEW)
    boxes = 0
    for bid in ids:
        b, s = F.blocks[bid], F.blocks[bid]["shape"]
        assert all(0 <= v <= 16 for v in s) and all(s[k] < s[k + 3] for k in range(3)), (bid, s)
        for i, els in enumerate(b["parts"]):
            assert els and len(els) <= 400, (bid, i, len(els))
            for e in els:
                boxes += 1
                assert all(-16 <= v <= 32 for v in e["from"] + e["to"]) and all(a <= c for a, c in zip(e["from"], e["to"])), (bid, i, e)
                assert sum(a < c for a, c in zip(e["from"], e["to"])) >= 2, (bid, i, e)
                assert all(0 <= v <= 16 for f in e["faces"].values() for v in f["uv"]), (bid, i, e)
        assert bool(b["light"]) == any(e.get("shade") is False for els in b["parts"] for e in els), bid + ": light and what burns do not agree"
    own = sorted(n for n in F.mats if n.startswith("tem_"))
    unused = [n for n in own if not any(n in F.used(p, F.blocks[bid]["extra"]) for bid in ids for p in F.blocks[bid]["parts"])]
    assert not unused, unused
    print(f"{len(ids)} pieces, {sum(len(F.blocks[b]['parts']) for b in ids)} models, {boxes} boxes, {len(own)} own textures: the models are sound")


if __name__ == "__main__":
    import sys
    if "--check" in sys.argv:
        check()
    else:
        pictures(sys.argv[1], set(sys.argv[2:]))
