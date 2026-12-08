"""The Cathedral's furniture (Church of the First Light): the nave's pews, pulpit, font and lights, the choir's stalls,
high altar, reredos and organ, the chapels' altars, tombs and figures, the sacristy, chapter house, cloister and crypt,
the belfry's great bell, and the graveyard's stones.
Black oak, ivory stone, deep crimson cloth, a little dull gold, beeswax and wrought iron: no city blue, nothing of the
castle's walnut and bright gold or of a guild's colours. The sigil (a flame standing in an arch open below) is on two
pieces only, the high altar's frontal and the processional banner, both from the block texture ``cath_sigil``.
Everything faces north (front to z = 0, the wall of a wall piece behind z = 16); left is west (x = 0). The textures are
this file's own (``cath_``).

  python scripts/castle_furniture_cathedral.py <dir> [name ...]   pictures of the set: a strip a piece, sheet_NN.png
  python scripts/castle_furniture_cathedral.py --check            the models' own rules, and the written files if they are there

Forms (CapitalFurniture has ``facing`` and ``part`` 0..3, one collision box and one light level a block, no more):
  single      part 0
  tall        part 0 lower, 1 upper                    tall3 / tall4: parts 0..2 / 0..3 from the floor up
  run         east-west: part 0 alone, 1 west end, 2 middle, 3 east end (turn ``facing`` for north-south)
  long        two cells east-west: part 0 west, 1 east
  quad        two long and two high: part 0 west lower, 1 west upper, 2 east lower, 3 east upper
  variants    each part another piece of the same kind
A piece that is both a run and tall is two ids (``x`` below, ``x_top`` above); one wider than a cell reaches out of
its cell (a model may lie in -16..32).

The pieces (id without ``castle_cathedral_``; * = lit; w = on the wall, no collision):
  nave        pew run . kneeler . alms_box . stoup . hymn_board w . pulpit (0 foot and tub, 1 its stair, in the cell
              east) + pulpit_top (0 tub and back, 1 tester: the two cells over the foot) . lectern* tall . font tall
              (1 = its cover) . votive_rack* . standing_candle* tall . candelabrum* tall . candle_stand* .
              corona* (3 x 3 cells wide, hung, one block) . chain (0 length, 1 with the ceiling plate) .
              banner tall (processional, the sigil) . great_banner tall4 w . processional_cross tall .
              confessional quad . bier long (0-1 bare, 2-3 with a coffin under its pall)
  choir       choir_stall run (alone it is the chapter house's seat) + choir_stall_top run . cathedra tall3 .
              altar run (its top at 16: altar_set stands on it) .
              altar_set* variants (0 two candlesticks, 1 chalice and candle, 2 missal and candle) .
              reredos tall3 (the middle) + reredos_wing tall3 (each side) . tabernacle tall . sanctuary_lamp* (hung) .
              credence . sedilia run . altar_rail run . screen run + screen_mid run + screen_top run (the choir
              screen, three high: dado, lights, loft; leave the two lower out for its doorway) .
              organ_console* tall . organ_pipes tall4 . organ_tower tall4 . bell_rope (0 length, 1 sally and tail:
              the tail hangs 9 below its cell, 2 through a floor, 3 the ringer's box)
  chapels     side_altar* . reliquary* tall . figure (0 pedestal, 1-3 three figures: stand one on a pedestal) +
              figure_canopy w . tomb_effigy long . memorial w variants . ledger variants (floor) .
              grille (0 lower, 1 upper, 2 gate lower, 3 gate upper; no end posts: any length)
  sacristy,   vestment_press tall . vestment_stand tall . chalice_cupboard tall . table run (0-3, the vesting kit) .
  cloister,   refectory_table run . bench run . cloister_bench run . reading_desk . scriptorium_desk* .
  crypt       book_press tall . lavabo w . sarcophagus long . bone_niche w variants . crypt_lamp* w
  belfry,     great_bell (2 x 2 x 2 cells, one block: the cell is its lower north-west corner) . bell_frame variants
  work        (0 post, 1 post head with braces, 2 beam) . bell_wheel (two cells east of the bell's and one up) .
              tool_rack tall w . censer_stand tall
  graveyard   headstone variants (0 round, 1 pointed, 2 shouldered, 3 leaning and mossy) . headstone_old variants
              (0 sunken, 1 leaning west, 2 leaning east, 3 broken) . grave_marker variants
              (0 wooden board, 1 small stone, 2 footstone) . grave_cross tall . table_tomb long . grave_lantern* .
              mausoleum_door tall . yew variants (0 yew in a tub, 1 wreath on a stand, 2 wreath laid down)

Not made, for they are there already and fit: castle_wheelbarrow, castle_cot, castle_street_bench,
castle_street_wall_lantern, castle_street_well. Wanted of CapitalFurniture, and till then only less exact: the light of
the tall lit pieces from their upper part alone (LIT_PART: lectern, standing_candle, candelabrum, reliquary,
organ_console: 1); a thread of smoke from censer_stand's part 1 and a mote from the candles (GLOWS); a collision box
for more cells than one (great_bell, corona, the canopies).
"""
import copy
import math
import random
from types import SimpleNamespace

from PIL import Image, ImageDraw

from castle_furniture_arcane import _cloth, _halves, _patches, _tex
from castle_furniture_archery import _rope
from castle_furniture_hall import flat
from castle_furniture_keep import move
from castle_furniture_melee import _disc_rows, _plate, _wood

PRE = "castle_cathedral_"
NS, WE, UD = ("north", "south"), ("west", "east"), ("down", "up")
SIDES = NS + WE
OAK, OAK_D, OAK_L = (64, 50, 44), (38, 29, 27), (92, 74, 62)            # black oak
WAL, WAL_D, WAL_L = (98, 76, 60), (66, 50, 40), (126, 102, 82)          # worn, handled oak: seats and tops
IVO, IVO_D, IVO_L = (226, 216, 196), (186, 174, 150), (242, 236, 222)   # ivory stone
BLK, BLK_D, BLK_L = (44, 42, 48), (25, 24, 29), (76, 74, 84)            # black polished stone
CRI, CRI_D, CRI_L = (128, 22, 36), (88, 12, 24), (164, 44, 54)          # deep crimson
SAB, SAB_D, SAB_L = (38, 36, 42), (22, 21, 26), (62, 60, 68)            # black cloth
GOLD, GOLD_D, GOLD_L = (182, 148, 66), (128, 98, 40), (218, 190, 116)   # dull gold (the sigil's c4a046 and a07c2c)
IRON, IRON_D, IRON_L = (58, 58, 64), (33, 33, 39), (100, 102, 112)
WAX, WAX_D, WAX_L = (232, 204, 132), (198, 166, 94), (248, 230, 178)    # beeswax
LIN, LIN_D, LIN_L = (232, 226, 208), (198, 190, 168), (246, 242, 230)
BRZ, BRZ_D, BRZ_L = (140, 110, 62), (94, 70, 38), (184, 154, 96)        # bell metal
SIGIL = "mechanical:block/capital/cath_sigil"

# the patches of cath_bits: 0 gold 1 dark iron 2 crimson 3 ivory / 4 black 5 rope 6 parchment 7 red glass /
# 8 bone 9 ink 10 moss 11 bronze / 12 pewter 13 water 14 amber 15 earth
BITS = [(204, 172, 88), (48, 48, 54), (140, 26, 40), (236, 228, 208), (20, 19, 22), (176, 150, 104), (222, 206, 168), (196, 36, 44),
        (224, 214, 190), (30, 28, 40), (84, 108, 58), (150, 118, 66), (156, 158, 162), (70, 96, 108), (244, 176, 64), (96, 76, 56)]


# ---------------------------------------------------------------- textures

def _mix(a, b, t):
    return tuple(int(x + (y - x) * t) for x, y in zip(a, b))


def _stone(base, dark, light):
    """Fine limestone: soft clouds, a pit here and there."""
    def fn(x, y, r):
        g = math.sin(x * 0.8 + y * 0.45) + math.sin(y * 1.2 - x * 0.5)
        c = light if g > 1.3 else _mix(base, dark, 0.5) if g < -1.4 else base
        return dark if (x * 7 + y * 13) % 43 == 0 else c
    return fn


def _carved(base, dark, light, deep):
    """A blind arcade cut in a panel: two pointed lights with a cusp, a rail over and a sill under; tiles along x."""
    def fn(x, y, r):
        cx = x % 8
        if y == 0 or y == 15:
            return light if y == 0 else dark
        if y == 14:
            return light
        lo, hi = (3, 4) if y in (2, 3) else (2, 5) if y == 4 else (1, 6)
        if 2 <= y <= 13 and lo <= cx <= hi and not (y == 6 and cx in (1, 6)):
            return dark if cx == lo or y == (2 if lo == 3 else y) and y < 5 and cx == lo else deep if cx < hi else _mix(deep, base, 0.5)
        return base if (x + y * 3) % 7 else _mix(base, light, 0.5)
    return fn


def _quatre(base, dark, light):
    """A pierced band: a lozenge cut through each square of 8, a bead between them (no four-leaf: at this size that
    reads as a row of crosses)."""
    def fn(x, y, r):
        cx, cy = x % 8 - 3.5, y % 8 - 3.5
        d = abs(cx) + abs(cy)
        if d < 2.6:
            return dark
        if d < 3.6:
            return light if cy < 0 else base
        return base if (x + y) % 5 else _mix(base, dark, 0.4)
    return fn


def _brocade(x, y, r):
    """Crimson silk, a small diaper of dull gold woven in."""
    if (x % 8, y % 8) in ((1, 1), (5, 5)):
        return GOLD
    if (x % 8, y % 8) in ((0, 1), (2, 1), (1, 0), (1, 2), (4, 5), (6, 5), (5, 4), (5, 6)):
        return _mix(CRI, GOLD_D, 0.5)
    return CRI_L if (x + y) % 4 == 0 else CRI_D if (x - y) % 4 == 2 else CRI


def _orphrey(x, y, r):
    """A gold band: woven, a crimson stone set every fourth."""
    if (x % 8, y % 4) == (2, 2):
        return CRI
    return _mix(GOLD, GOLD_L, 0.5) if (x + y) % 4 == 0 else _mix(GOLD, GOLD_D, 0.5) if (x - y) % 4 == 1 else GOLD


def _pall(x, y, r):
    """The black pall: a crimson stripe along x between two ivory lines."""
    if 6 <= y <= 9:
        return CRI if (x + y) % 4 else CRI_L
    if y in (5, 10):
        return LIN_D
    return SAB_L if (x + y) % 4 == 0 else SAB_D if (x - y) % 4 == 2 else SAB


def _fringe(x, y, r):
    """A gold fringe hanging: threads, the gaps between them open at the foot."""
    if y > 10 and x % 2:
        return None
    return GOLD_L if x % 2 == 0 and y % 3 == 0 else GOLD if x % 2 == 0 else GOLD_D


def _leaded(tint, lead=(52, 54, 58)):
    """Leaded quarries: a lozenge net of lead, most panes clear (holes), a few catching the light."""
    def fn(x, y, r):
        if (x + y) % 6 == 0 or (x - y) % 6 == 0:
            return lead
        k = ((x + y) // 6 * 5 + (x - y) // 6 * 3) % 7
        return tint if k == 0 else _mix(tint, (255, 255, 255), 0.5) if k == 3 and (x + y) % 6 == 2 else None
    return fn


def _glowpane(x, y, r):
    """A lantern's horn pane lit from inside, a lead across it."""
    if x % 8 == 0 or y % 8 == 0:
        return (70, 50, 30)
    d = math.hypot(x % 8 - 4, y % 8 - 4)
    return (255, 236, 160) if d < 1.6 else (250, 196, 92) if d < 3 else (226, 150, 60)


def _redglass(x, y, r):
    """The sanctuary lamp's ruby glass, the flame behind it."""
    d = math.hypot(x % 8 - 3.5, (y % 8 - 4.5) * 0.8)
    return (255, 190, 120) if d < 1.2 else (236, 70, 60) if d < 2.6 else (176, 26, 40)


def _bellmetal(x, y, r):
    """Cast bell metal: smooth, faint rings from the turning of its mould, a green fleck."""
    if (x * 7 + y * 13) % 61 == 0:
        return (112, 124, 92)
    g = math.sin(y * 0.8 + math.sin(x * 0.4) * 0.8)
    return _mix(BRZ, BRZ_L, 0.45) if g > 0.86 else _mix(BRZ, BRZ_D, 0.35) if g < -0.9 else BRZ


def _water(x, y, r):
    return (128, 150, 156) if (x + 3 * y) % 11 == 0 and x % 2 else (62, 84, 96)


def _page(x, y, r):
    """An open book: lines of black letter, a crimson initial at the head of each page."""
    if (x % 8, y) in ((1, 1), (2, 1), (1, 2), (2, 2)):
        return CRI
    if y % 2 == 1 and 1 <= x % 8 <= 6 and (x + y * 5) % 9 and y < 15:
        return (58, 48, 46)
    return (232, 220, 188) if (x + y) % 6 else (212, 198, 160)


def _spines(x, y, r):
    """Big bound books standing: black, crimson, tan and ivory spines 2 to 3 wide, raised bands, a gold line."""
    k = (0, 0, 0, 1, 1, 2, 2, 2, 3, 3, 4, 4, 4, 5, 5, 5)[x]
    c = ((52, 44, 42), CRI_D, (132, 100, 64), (40, 38, 46), (206, 194, 166), CRI)[k]
    edge = x in (2, 4, 7, 9, 12, 15)
    if y in (3, 8, 12):
        return GOLD if k in (1, 3, 5) else _mix(c, (255, 255, 255), 0.25)
    return _mix(c, (0, 0, 0), 0.35) if edge else c


def _flatbooks(x, y, r):
    """Books lying in a pile, their fore-edges out: pages between two boards, a clasp."""
    row = y % 4
    if row == 3:
        return (34, 28, 28)
    board = ((70, 30, 30), (52, 44, 42), (120, 92, 60), (40, 38, 46))[(y // 4) % 4]
    if row == 0:
        return board
    if x in (4, 11):
        return GOLD_D
    return (226, 214, 184) if (x + y) % 3 else (196, 182, 150)


def _hymn(x, y, r):
    """The hymn board, 32 to the tile: three rows of ivory number cards slid into black rails (three, two, three), a few
    dark pips on each for its number."""
    if x < 4 or x > 27 or y < 4 or (y - 4) % 8 == 7:
        return (30, 26, 26)
    row, col, px, py = (y - 4) // 8, (x - 4) // 8, (x - 4) % 8, (y - 4) % 8
    if row > 2 or col >= (3, 2, 3)[row] or px == 7:
        return (40, 34, 32)
    pips = ({(1, 1)}, {(0, 0), (2, 2)}, {(0, 0), (1, 1), (2, 2)}, {(0, 0), (2, 0), (0, 2), (2, 2)}, {(0, 1), (2, 1)})[(row * 3 + col * 2 + 1) % 5]
    return (34, 30, 34) if px % 2 and py % 2 and (px // 2, py // 2) in pips else (236, 228, 204)


def _inscr(base, dark, light, cut):
    """A cut inscription: a border line, a few short lines of letters, a date under them."""
    def fn(x, y, r):
        if x in (1, 14) and 1 <= y <= 14 or y in (1, 14) and 1 <= x <= 14:
            return cut
        if 3 <= x <= 12 and y in (4, 6, 8) and (x * 3 + y) % 5:
            return cut
        if 5 <= x <= 10 and y == 11 and x % 3:
            return cut
        g = math.sin(x * 0.8 + y * 0.45) + math.sin(y * 1.2 - x * 0.5)
        return light if g > 1.3 else dark if (x * 7 + y * 13) % 43 == 0 else base
    return fn


def _moss(x, y, r):
    """Moss and lichen creeping up a stone: thick at the foot, thinning, holes above."""
    k = (x * 7 + y * 5 + (x // 3) * 11) % 13
    if y < 5 and k > 3 or y < 10 and k > 8 or k == 12 and y < 13:
        return (150, 150, 110) if k == 12 else None
    return (72, 96, 52) if k % 3 else (98, 122, 64) if k % 2 else (56, 76, 44)


def _weathered(x, y, r):
    """Old ivory stone gone grey: streaks down it, lichen spots."""
    c = _stone((186, 180, 164), (146, 140, 126), (206, 200, 186))(x, y, r)
    if (x * 5) % 7 == 0 and (y + x) % 5 < 3:
        return (150, 146, 134)
    return (170, 176, 140) if (x * 3 + y * 7) % 23 == 0 else c


def _skull(x, y, r):
    """A skull's face, 8 x 8, twice across and twice down: the dome, two sockets, the nose, a row of teeth."""
    cx, cy = x % 8, y % 8
    bone, shade = (226, 216, 190), (186, 172, 142)
    if cy == 0 and cx in (0, 7) or cy == 7 and cx in (0, 1, 6, 7) or cy == 6 and cx in (0, 7):
        return (34, 28, 26)
    if cy in (3, 4) and cx in (1, 2, 5, 6) or (cx, cy) in ((3, 5), (4, 5)):
        return (30, 24, 24)
    if cy == 7:
        return bone if cx % 2 else (70, 60, 52)
    return shade if cx in (0, 7) or cy == 6 else bone


def _bones(x, y, r):
    """Long bones stacked, their knuckle ends out: pale rounds in dark."""
    cx, cy = x % 4, y % 4
    if (cx, cy) in ((0, 0), (3, 0), (0, 3), (3, 3)):
        return (34, 28, 26)
    return (150, 136, 110) if (cx, cy) in ((1, 1), (2, 2)) and (x // 4 + y // 4) % 2 else (228, 218, 192) if cx in (1, 2) or cy in (1, 2) else (190, 176, 146)


def _yew(x, y, r):
    """Clipped yew: dark needles close set, a red berry now and then."""
    k = (x * 5 + y * 3 + (x ^ y)) % 11
    if (x * 7 + y * 11) % 53 == 0:
        return (170, 36, 40)
    return (30, 52, 36) if k < 4 else (44, 72, 46) if k < 8 else (62, 94, 58)


def _wreath(x, y, r):
    """A wreath, a ring about (7.5, 7.5): yew and ivy, white flowers, a crimson ribbon at its foot."""
    d = math.hypot(x - 7.5, y - 7.5)
    if not 3.4 < d < 7.2:
        return (128, 22, 36) if 12 <= y <= 15 and abs(x - 7.5) < 1.5 + (y - 12) * 0.9 and abs(x - 7.5) > (y - 13) * 0.6 else None
    if (x * 3 + y * 5) % 9 == 0:
        return (240, 236, 220)
    return _yew(x, y, r)


def _chainlinks(x, y, r):
    """A chain hanging: long links, every other one seen edge on; clear beside it."""
    if y % 4 < 3:
        return (IRON_L if x in (6, 7) else IRON) if (y // 4) % 2 and 6 <= x <= 9 and (x in (6, 9) or y % 4 != 1) else \
            (IRON_L if x == 7 else IRON_D) if not (y // 4) % 2 and 7 <= x <= 8 else None
    return IRON if 7 <= x <= 8 else None


def _lattice(metal, dark):
    """A pierced grille: a net of bars on the slant, clear between them."""
    def fn(x, y, r):
        if (x + y) % 4 == 0:
            return metal
        return dark if (x - y) % 4 == 0 else None
    return fn


def _pipe(x, y, r):
    """Organ pipes of grey tin standing close, 4 wide each, a glint down each."""
    c = x % 4
    return (72, 74, 80) if c == 3 else (232, 234, 238) if c == 1 else (176, 180, 188) if c == 0 else (140, 144, 154)


def _earth(x, y, r):
    k = (x * 7 + y * 13 + (x * y) % 5) % 9
    return (72, 56, 42) if k < 3 else (96, 76, 56) if k < 7 else (118, 96, 72)


def _keys(x, y, r):
    """Two manuals: ivory naturals with dark sharps over them, twice down the tile."""
    row = y % 8
    if row in (0, 7):
        return (40, 32, 30)
    if row <= 3 and x % 4 in (1, 3) and x % 16 not in (3, 15):
        return (26, 24, 26)
    return (200, 190, 166) if x % 2 == 0 and row > 3 else (238, 230, 208)


def _robe(base, dark, light):
    """Carved drapery: long folds falling straight, deep between them."""
    def fn(x, y, r):
        k = (x + (1 if y > 9 else 0)) % 4
        return dark if k == 3 else light if k == 1 else base
    return fn


def _banner():
    """The processional banner's cloth, 16 x 32 (x 2..13, y 3..28): crimson silk, a black border with a gold line, a gold
    fringe at its swallow-tailed foot. Its middle (x 4..11, y 14..22) is left plain for the sigil laid over it."""
    img = Image.new("RGBA", (16, 32), (0, 0, 0, 0))
    rng = random.Random(701)
    for y in range(3, 29):
        for x in range(2, 14):
            if y < 7 and abs(x - 7.5) < (7 - y) * 0.9:
                continue                                                # the swallow tail
            edge = x in (2, 13) or y == 28 or (y < 8 and abs(x - 7.5) < (8 - y) * 0.9 + 0.2)
            c = _brocade(x, y, rng)
            if x in (3, 12) or y == 27:
                c = SAB
            if x in (4, 11) and y < 27 or y == 26 and 4 <= x <= 11:
                c = GOLD_D
            if edge:
                c = GOLD if (x + y) % 2 else GOLD_L
            if 24 <= y <= 25 and 5 <= x <= 10:
                c = SAB if (x + y) % 3 else GOLD_D                      # a line of lettering over the sigil
            n = rng.randint(-3, 3)
            img.putpixel((x, 31 - y), tuple(max(0, min(255, v + n)) for v in c) + (255,))
    return _halves(img)


def _great_banner():
    """The long hanging, 16 x 64 (four cells, bottom to top), the cloth at x 1..14 with two tails: black, a broad crimson
    pale down its middle between ivory lines, gold bars across it near head and foot, a gold fringe on the tails."""
    img = Image.new("RGBA", (16, 64), (0, 0, 0, 0))
    rng = random.Random(702)
    for y in range(64):
        for x in range(1, 15):
            gap = 4.4 - y * 0.5
            if y < 9 and abs(x - 7.5) < gap:
                continue
            c = SAB if (x + y) % 4 else SAB_L
            if 5 <= x <= 10:
                c = CRI if (x + y) % 4 else CRI_L
                if (y % 12 == 6 and x in (7, 8)) or (y % 12 in (5, 7) and x in (7, 8)) and 14 < y < 54:
                    c = GOLD_D
            if x in (4, 11):
                c = LIN_D
            if y in (12, 13, 52, 53):
                c = GOLD if (x + y) % 2 else GOLD_D
            if x in (1, 14) or y >= 61:
                c = SAB_D
            if y < 9 and abs(x - 7.5) < gap + 1 or y == 0:
                c = GOLD if (x + y) % 2 else GOLD_L
            n = rng.randint(-3, 3)
            img.putpixel((x, 63 - y), tuple(max(0, min(255, v + n)) for v in c) + (255,))
    return [img.crop((0, 48 - 16 * k, 16, 64 - 16 * k)) for k in range(4)]


def _textures():
    oak, wal = _tex(_wood(OAK, OAK_D, OAK_L), 801, 2), _tex(_wood(WAL, WAL_D, WAL_L), 802, 2)
    ban = _banner()
    t = {f"cath_great_banner_{k}": g for k, g in enumerate(_great_banner())}
    t |= {"cath_oak_h": oak, "cath_oak_v": oak.transpose(Image.ROTATE_90), "cath_worn_h": wal, "cath_worn_v": wal.transpose(Image.ROTATE_90),
          "cath_carved": _tex(_carved(OAK, OAK_D, OAK_L, (24, 18, 18)), 803, 2),
          "cath_carved_stone": _tex(_carved(IVO, IVO_D, IVO_L, (132, 120, 100)), 804, 2),
          "cath_quatre": _tex(_quatre(OAK, (22, 16, 16), OAK_L), 805, 2),
          "cath_stone": _tex(_stone(IVO, IVO_D, IVO_L), 807, 3), "cath_dark": _tex(_stone(BLK, BLK_D, BLK_L), 808, 2),
          "cath_weathered": _tex(_weathered, 809, 3), "cath_moss": _tex(_moss, 810, 4),
          "cath_inscr": _tex(_inscr(IVO, IVO_D, IVO_L, (120, 106, 88)), 811, 2), "cath_inscr_dark": _tex(_inscr(BLK, BLK_D, BLK_L, (196, 176, 120)), 812, 2),
          "cath_inscr_old": _tex(_inscr((186, 180, 164), (146, 140, 126), (206, 200, 186), (112, 106, 96)), 813, 3),
          "cath_crimson": _tex(_cloth(CRI, CRI_D, CRI_L), 814, 3), "cath_crimson_d": _tex(_cloth(CRI_D, (60, 8, 18), CRI), 815, 3),
          "cath_sable": _tex(_cloth(SAB, SAB_D, SAB_L), 816, 3), "cath_linen": _tex(_cloth(LIN, LIN_D, LIN_L), 817, 3),
          "cath_brocade": _tex(_brocade, 818, 3), "cath_orphrey": _tex(_orphrey, 819, 3), "cath_pall": _tex(_pall, 820, 3), "cath_fringe": _tex(_fringe, 821, 3),
          "cath_gold": _tex(_plate(GOLD, GOLD_D, GOLD_L), 822, 3), "cath_iron": _tex(_plate(IRON, IRON_D, IRON_L), 823, 2),
          "cath_bronze": _tex(_bellmetal, 824, 2), "cath_wax": _tex(_plate(WAX, WAX_D, WAX_L), 825, 2),
          "cath_glass": _tex(_leaded((190, 214, 206)), 826, 0), "cath_glow": _tex(_glowpane, 827, 2), "cath_redglass": _tex(_redglass, 828, 2),
          "cath_water": _tex(_water, 829, 2), "cath_page": _tex(_page, 830, 2), "cath_spines": _tex(_spines, 831, 3), "cath_flatbooks": _tex(_flatbooks, 832, 2),
          "cath_hymn": _tex(_hymn, 833, 1, (32, 32)), "cath_skull": _tex(_skull, 834, 3), "cath_bones": _tex(_bones, 835, 3),
          "cath_yew": _tex(_yew, 836, 4), "cath_wreath": _tex(_wreath, 837, 3), "cath_chain": _tex(_chainlinks, 838, 2),
          "cath_grille": _tex(_lattice(IRON_L, IRON_D), 839, 2), "cath_grille_gold": _tex(_lattice(GOLD, GOLD_D), 840, 2),
          "cath_pipe": _tex(_pipe, 841, 3), "cath_earth": _tex(_earth, 842, 4), "cath_keys": _tex(_keys, 843, 1),
          "cath_robe": _tex(_robe(IVO, IVO_D, IVO_L), 844, 2), "cath_rope": _tex(_rope, 845, 3),
          "cath_bits": _patches(BITS), "cath_banner_lo": ban[0], "cath_banner_hi": ban[1]}
    return t


# ---------------------------------------------------------------- the kit: boxes, turnings, arches, cloth

PREVIEW = {}        # id -> (kind, wall): how the pictures show the piece
GROUPS = {}         # name -> cells (id, x, y, z, part, turn): pieces shown together, as they are set


def cells(els, n, axis=1):
    """A piece drawn whole, n cells long on ``axis``, as its n parts."""
    parts = [[] for _ in range(n)]
    for e in flat(els):
        i = max(0, min(n - 1, int((e["from"][axis] + e["to"][axis]) / 2 // 16)))
        e = move([e], [-16 * i if k == axis else 0 for k in range(3)])[0]
        assert all(-16 <= v <= 32 for v in e["from"] + e["to"]), e
        parts[i].append(e)
    return parts


def mirror(els, c=8.0, axis=0):
    """The elements mirrored in the plane x = c (or z = c)."""
    out = []
    a, b = (("west", "east"), ("y", "z")) if axis == 0 else (("north", "south"), ("x", "y"))
    for e in copy.deepcopy(flat(els if isinstance(els, list) else [els])):
        lo, hi = e["from"][axis], e["to"][axis]
        e["from"][axis], e["to"][axis] = 2 * c - hi, 2 * c - lo
        f = e["faces"]
        p, q = f.pop(a[0], None), f.pop(a[1], None)
        if p:
            f[a[1]] = p
        if q:
            f[a[0]] = q
        r = e.get("rotation")
        if r:
            r["origin"][axis] = 2 * c - r["origin"][axis]
            if r["axis"] in b:
                r["angle"] = -r["angle"]
        out.append(e)
    return out


def _kit(F):
    K = SimpleNamespace()
    K.OH, K.OV, K.WH, K.WV = "cath_oak_h", "cath_oak_v", "cath_worn_h", "cath_worn_v"
    K.ST, K.DK, K.CR, K.CRD, K.SA, K.LI = "cath_stone", "cath_dark", "cath_crimson", "cath_crimson_d", "cath_sable", "cath_linen"
    K.GO, K.IR, K.BZ, K.WX, K.BT, K.ROPE = "cath_gold", "cath_iron", "cath_bronze", "cath_wax", "cath_bits", "cath_rope"
    K.CV, K.CVS, K.QT, K.QTS = "cath_carved", "cath_carved_stone", "cath_quatre", "cath_quatre_stone"
    BT = K.BT

    def B(lo, hi, mat, **kw):
        """F.box; the material may be a dict face -> material ("*": the rest)."""
        m = mat if isinstance(mat, str) else mat["*"]
        s = [16 * max(0, math.ceil((b - 32) / 16)) for b in hi]          # what lies beyond 32 is made nearer and moved out
        rot = kw.pop("rot", None)
        el = F.box([a - k for a, k in zip(lo, s)], [a - k for a, k in zip(hi, s)], m,
                   rot=(rot[0], rot[1], [a - k for a, k in zip(rot[2], s)]) if rot else None, **kw)
        if not isinstance(mat, str):
            for f, face in el["faces"].items():
                face["texture"] = "#" + mat.get(f, m)
        return move([el], s)[0] if any(s) else el

    def block(bid, name, parts, kind="single", wall=False, **kw):
        PREVIEW[PRE + bid] = (kind, wall)
        F.block(PRE + bid, "Cathedral " + name, [flat(p) for p in parts], **kw)

    def pat(i):
        x, y = i % 4 * 4, i // 4 * 4
        return {f: (x, y, x + 4, y + 4) for f in UD + SIDES}

    def bit(lo, hi, i, **kw):
        return B(lo, hi, BT, uv=pat(i), **kw)

    def turn(els, axis, angle, origin):
        """The elements turned as one about a line through origin."""
        els = flat(els if isinstance(els, list) else [els])
        for e in els:
            e["rotation"] = {"origin": [float(v) for v in origin], "axis": axis, "angle": angle}
        return els

    def sq(y0, y1, r, mat, cx=8, cz=8, **kw):
        return B((cx - r, y0, cz - r), (cx + r, y1, cz + r), mat, **kw)

    def rnd(y0, y1, r, mat, cx=8, cz=8, **kw):
        """A round of radius r (to its flats): a true octagon, a cross of two slabs and the same cross turned an eighth
        (two squares make a star). A thin one is a square and the square turned."""
        if r < 1.9:
            return [sq(y0, y1, r * 0.84, mat, cx, cz, **kw), sq(y0, y1, r * 0.84, mat, cx, cz, rot=("y", 45, (cx, y0, cz)), **kw)]
        h = r * 0.4142
        out = []
        for rot in (None, ("y", 45, (cx, y0, cz))):
            out += [B((cx - r, y0, cz - h), (cx + r, y1, cz + h), mat, rot=rot, **kw), B((cx - h, y0, cz - r), (cx + h, y1, cz + r), mat, rot=rot, **kw)]
        return out

    def spin(els, q):
        """The elements turned q quarter turns about the cell's middle (north to east), their faces with them."""
        out = copy.deepcopy(flat(els if isinstance(els, list) else [els]))
        for _ in range(q % 4):
            for e in out:
                (x0, _, z0), (x1, _, z1) = e["from"], e["to"]
                e["from"][0], e["to"][0], e["from"][2], e["to"][2] = 16 - z1, 16 - z0, x0, x1
                f = e["faces"]
                e["faces"] = {{"north": "east", "east": "south", "south": "west", "west": "north"}.get(k, k): v for k, v in f.items()}
                for k in UD:
                    if k in e["faces"]:
                        e["faces"][k] = dict(e["faces"][k], rotation=(e["faces"][k].get("rotation", 0) + 90) % 360)
                r = e.get("rotation")
                if r:
                    assert r["axis"] == "y", e
                    r["origin"][0], r["origin"][2] = 16 - r["origin"][2], r["origin"][0]
        return out

    def octo(els, y=0.0):
        """What stands on the north side of an eight-sided thing, on all eight: four turned by quarters, four an eighth on."""
        return [spin(els, q) for q in range(4)] + [turn(spin(els, q), "y", 45, (8, y, 8)) for q in range(4)]

    def polar(r, deg, off=0.0):
        """The point r from the cell's middle, deg clockwise from north, off to its right."""
        a = math.radians(deg)
        return 8 + r * math.sin(a) + off * math.cos(a), 8 - r * math.cos(a) + off * math.sin(a)

    def lathe(cx, cz, prof, mat, y=0.0, square=False):
        """A turning: (y0, y1, r[, material]) from the foot up; rounds where it is thick enough to show."""
        out = []
        for p in prof:
            m = p[3] if len(p) > 3 else mat
            out.append(rnd(y + p[0], y + p[1], p[2], m, cx, cz) if p[2] >= 1.4 and not square else sq(y + p[0], y + p[1], p[2], m, cx, cz))
        return out

    def ring(y0, y1, r, t, mat, skip=(), cx=8, cz=8):
        """An eight-sided wall of radius r (to its flats), t thick; ``skip``: sides left out, 0 north and on clockwise
        (1 north-east, 2 east ...)."""
        h = r * math.tan(math.radians(22.5)) + 0.01
        out = []
        for k in range(8):
            if k in skip:
                continue
            base = [B((cx - h, y0, cz - r), (cx + h, y1, cz - r + t), mat), B((cx + r - t, y0, cz - h), (cx + r, y1, cz + h), mat),
                    B((cx - h, y0, cz + r - t), (cx + h, y1, cz + r), mat), B((cx - r, y0, cz - h), (cx - r + t, y1, cz + h), mat)][k // 2]
            if k % 2:
                base["rotation"] = {"origin": [float(cx), float(y0), float(cz)], "axis": "y", "angle": -45}
            out.append(base)
        return out

    def gable(x0, x1, y0, h, z0, z1, mat, rows=None, face=None):
        """A pointed gable in steps, its foot x0..x1 at y0, h high."""
        n = rows or max(2, int(round(h)))
        w = (x1 - x0) / 2
        out = []
        for i in range(n):
            inset = w * (i / n) ** 1.0
            if w - inset < 0.25:
                break
            out.append(B((x0 + inset, y0 + h * i / n, z0), (x1 - inset, y0 + h * (i + 1) / n, z1), mat))
        return out

    def arch(x0, x1, y0, y1, z0, z1, mat, rows=None, top=0.0):
        """The stone (or wood) about a pointed opening x0..x1 that springs at y0 and comes to its point at y1: the two
        spandrels, in steps; ``top``: as much solid over the point."""
        n = rows or max(3, int(round(y1 - y0)))
        w = (x1 - x0) / 2
        cx = (x0 + x1) / 2
        out = []
        for i in range(n):
            t = (i + 1) / n
            half = w * math.sqrt(max(0.0, 1 - t ** 1.7))
            if half > w - 0.15:
                continue
            ya, yb = y0 + (y1 - y0) * i / n, y0 + (y1 - y0) * (i + 1) / n
            if half < 0.2:
                out.append(B((x0, ya, z0), (x1, yb, z1), mat))
            else:
                out += [B((x0, ya, z0), (cx - half, yb, z1), mat), B((cx + half, ya, z0), (x1, yb, z1), mat)]
        if top:
            out.append(B((x0, y1, z0), (x1, y1 + top, z1), mat))
        return out

    def folds(x0, x1, y0, y1, z, mat, dark, n=None, deep=0.5, thick=0.6, drop=0.0):
        """Cloth hanging in folds across x at depth z (its front): strips by turns forward and back, the ones back darker;
        ``drop``: how much lower every other fold hangs."""
        n = n or max(2, int(round((x1 - x0) / 1.5)))
        w = (x1 - x0) / n
        return [B((x0 + i * w, y0 - (drop if i % 2 else 0), z + (deep if i % 2 else 0)), (x0 + (i + 1) * w, y1, z + thick + (deep if i % 2 else 0)), dark if i % 2 else mat)
                for i in range(n)]

    def candle(x, y, z, h=3.0, w=1.0, lit=True, mat=None):
        els = [B((x - w / 2, y, z - w / 2), (x + w / 2, y + h, z + w / 2), mat or K.WX),
               B((x - 0.1, y + h, z - 0.1), (x + 0.1, y + h + 0.4, z + 0.1), "soot")]
        return els + (F.cross((x, y + h + 0.2, z), 1.6 + w * 0.8, 2.2 + w, "flame") if lit else [])

    def glow(lo, hi, mat="cath_glow", **kw):
        return B(lo, hi, mat, shade=False, **kw)

    def P(lo, hi, mat, **kw):
        """A plane or a painted face: F.box with what lies beyond 32 moved as B does."""
        return B(lo, hi, mat, **kw)

    def flipy(els, c):
        """The elements turned upside down about y = c."""
        els = flat(els if isinstance(els, list) else [els])
        for e in els:
            a, b = e["from"][1], e["to"][1]
            e["from"][1], e["to"][1] = 2 * c - b, 2 * c - a
            f = e["faces"]
            f["up"], f["down"] = f.get("down"), f.get("up")
            e["faces"] = {k: v for k, v in f.items() if v}
        return els

    def book(x0, z0, x1, z1, y, cover=K.CRD, h=1.0, open_=False):
        """A book lying at y: closed (boards, the pages' edge, a clasp) or open (two leaves of writing)."""
        if open_:
            mx = (x0 + x1) / 2
            return [B((x0, y, z0), (x1, y + 0.3, z1), cover), B((x0 + 0.3, y + 0.3, z0 + 0.3), (x1 - 0.3, y + 0.7, z1 - 0.3), K.LI, faces=SIDES),
                    F.box((x0 + 0.3, y + 0.7, z0 + 0.3), (mx, y + 0.7, z1 - 0.3), "cath_page", faces=("up",), uv={"up": (0, 0, 8, 16)}),
                    F.box((mx, y + 0.7, z0 + 0.3), (x1 - 0.3, y + 0.7, z1 - 0.3), "cath_page", faces=("up",), uv={"up": (8, 0, 16, 16)})]
        return [B((x0, y, z0), (x1, y + h, z1), cover), B((x0 + 0.2, y + 0.2, z0 - 0.02), (x1 - 0.2, y + h - 0.2, z0 + 0.2), K.LI, faces=("north",)),
                bit((x0 + (x1 - x0) * 0.4, y + 0.2, z0 - 0.12), (x0 + (x1 - x0) * 0.6, y + h - 0.2, z0), 0)]

    def finial(cx, y, cz, mat=None, s=1.0):
        """A small turned finial: a neck, a bud, a point."""
        m = mat or K.GO
        return [sq(y, y + 0.6 * s, 0.5 * s, m, cx, cz), sq(y + 0.6 * s, y + 2 * s, 0.9 * s, m, cx, cz), sq(y + 2 * s, y + 3 * s, 0.45 * s, m, cx, cz)]

    def pinnacle(cx, y, cz, h, r, mat, tip=None):
        """A square shaft that ends in a stepped spirelet with a bud."""
        return [sq(y, y + h * 0.5, r, mat, cx, cz), sq(y + h * 0.5, y + h * 0.58, r * 1.3, mat, cx, cz), sq(y + h * 0.58, y + h * 0.74, r * 0.8, mat, cx, cz),
                sq(y + h * 0.74, y + h * 0.88, r * 0.55, mat, cx, cz), sq(y + h * 0.88, y + h, r * 0.3, tip or mat, cx, cz)]

    def cut(lo, hi, mat, **kw):
        """A long box as one box a cell it lies in (along x and y), so that each part keeps its own."""
        out = []
        xs = [lo[0]] + [v for v in (0, 16, 32) if lo[0] < v < hi[0]] + [hi[0]]
        ys = [lo[1]] + [v for v in (16, 32, 48) if lo[1] < v < hi[1]] + [hi[1]]
        for xa, xb in zip(xs, xs[1:]):
            for ya, yb in zip(ys, ys[1:]):
                sx, sy = 16 * max(0, math.floor((xa + xb) / 32)), 16 * max(0, math.floor((ya + yb) / 32))
                out += move([B((xa - sx, ya - sy, lo[2]), (xb - sx, yb - sy, hi[2]), mat, **kw)], [sx, sy, 0])
        return out

    def far(fn, d):
        """Elements made a cell nearer and moved out by d: for what lies beyond 32."""
        return move(flat(fn()), d)

    def tall(els, n=2):
        return cells(flat(els), n)

    def run(fn):
        """The four parts of a run from fn(west_end, east_end)."""
        return [fn(True, True), fn(True, False), fn(False, False), fn(False, True)]

    K.__dict__.update(B=B, block=block, pat=pat, bit=bit, turn=turn, sq=sq, rnd=rnd, lathe=lathe, ring=ring, gable=gable, arch=arch, folds=folds,
                      candle=candle, glow=glow, P=P, spin=spin, octo=octo, polar=polar, flipy=flipy, book=book, finial=finial, pinnacle=pinnacle, cut=cut, far=far, tall=tall, run=run, F=F)
    return K


def register(F):
    F.mats.update(_textures())
    K = _kit(F)
    _nave(K)
    _nave2(K)
    _choir(K)
    _chapels(K)
    _sacristy(K)
    _belfry(K)
    _yard(K)
    _polish(K)


# ---------------------------------------------------------------- the nave

def _nave(K):
    B, block, bit, sq, rnd, lathe, turn, F = K.B, K.block, K.bit, K.sq, K.rnd, K.lathe, K.turn, K.F
    OH, OV, WH, WV, ST, DK, CR, CRD, SA, LI, GO, IR, WX, CV, CVS = K.OH, K.OV, K.WH, K.WV, K.ST, K.DK, K.CR, K.CRD, K.SA, K.LI, K.GO, K.IR, K.WX, K.CV, K.CVS

    # ---- the pew: a black oak bench with a panelled back, a book ledge behind it for the row after, a kneeling board
    # before it, and at each end of a row a bench end carved with a blind arcade under a poppy head
    def pew_end(x):
        side = {"*": OV, "west": CV, "east": CV}
        return [B((x, 0, 2.6), (x + 1.8, 9.4, 15.4), side), B((x, 9.4, 4.6), (x + 1.8, 15, 15.4), side),             # the slab, an arm rest cut in its front
                B((x - 0.2, 8.6, 2.2), (x + 2, 9.8, 4.8), OH),                                                         # the arm's roll
                B((x, 15, 6), (x + 1.8, 17.4, 14), OV), B((x, 17.4, 7.6), (x + 1.8, 19, 12.4), OV),                      # the shoulders
                B((x + 0.3, 19, 9), (x + 1.5, 20, 11), OV),                                                            # the neck
                B((x - 0.1, 20, 8), (x + 1.9, 23.4, 12), OV), B((x, 20.8, 6.8), (x + 1.8, 22.6, 8), OV), B((x, 20.8, 12), (x + 1.8, 22.6, 13.2), OV),
                B((x + 0.2, 23.4, 9), (x + 1.6, 24.8, 11), OV),                                                        # the poppy head: three leaves and a bud
                B((x - 0.15, 0, 2.4), (x + 1.95, 1.2, 15.6), OH)]

    def pew(left, right):
        els = [B((0, 7.4, 4.4), (16, 8.8, 13.2), WH), B((0, 6.6, 4.4), (16, 7.4, 5.2), OH),                             # the seat and its nosing
               B((0, 1.2, 12.8), (16, 17, 14.2), {"*": OH, "north": CV, "south": CV}), B((0, 17, 12.4), (16, 18.2, 14.6), WH),   # the back and its capping
               B((0, 0, 12.6), (16, 1.2, 14.4), OH),
               B((0, 11.2, 14.2), (16, 12, 16), OH), B((0, 12, 15.5), (16, 12.7, 16), OH),                              # the book ledge
               B((0, 1.4, 0.6), (16, 2.4, 3.4), OH), B((0, 2.4, 0.8), (16, 3.3, 3.2), CR)]                              # the kneeling board, padded
        for x, on in ((0, left), (14.2, right)):
            els += pew_end(x) if on else []
        for x in ((2.4,) if left else ()) + ((12.6,) if right else ()) + (() if left or right else (7.5,)):
            els += [B((x, 0, 5), (x + 1, 7.4, 12.8), OV), B((x, 0, 0.9), (x + 1, 1.4, 3.1), OV)]                       # a standard under the seat
        if left:
            els += K.book(4.2, 14.3, 7, 15.9, 12, K.CRD, 0.9)
        if not left and not right:
            els += K.book(9, 6, 11.6, 9.6, 8.8, SA, 0.8)
        return els
    block("pew", "Pew", K.run(pew), "run", shape=(0, 0, 4, 16, 16, 14.6))

    # ---- the kneeler: a prie-dieu, a padded step to kneel on and a sloping desk for a book
    side = [B((2, 0, 1.6), (3.4, 13.6, 5.4), OV), B((2, 0, 5.4), (3.4, 2.6, 14.6), OH), B((1.8, 0, 1.4), (3.6, 1, 14.8), OH),
            B((2, 2.6, 5.4), (3.4, 6, 7), OV, rot=("x", -22.5, (2.7, 2.6, 5.4)))]
    kneeler = [side, mirror(side),
               B((3.4, 1.2, 6.4), (12.6, 2.6, 14.4), OH), B((3.6, 2.6, 6.6), (12.4, 3.8, 14.2), CR), B((3.6, 2.6, 6.5), (12.4, 3.1, 6.6), "cath_fringe", faces=("north",)),
               B((3.4, 1.4, 2), (12.6, 12.6, 3), {"*": OH, "north": CV, "south": CV}),                                  # the front panel
               B((3.4, 7, 3), (12.6, 7.8, 5.4), OH),                                                                   # a shelf for books
               K.book(4.4, 3.2, 7.4, 5.2, 7.8, SA, 1), K.book(8, 3.3, 10.4, 5.1, 7.8, K.CRD, 0.8),
               turn([B((1.4, 13.4, 0.6), (14.6, 14.4, 6.4), WH), B((1.4, 14.4, 5.8), (14.6, 15, 6.4), OH), K.book(4.6, 1.4, 11.4, 5.6, 14.4, K.CRD, open_=True)],
                    "x", 22.5, (8, 13.4, 3.5))]
    block("kneeler", "Kneeler", [kneeler], shape=(2, 0, 1, 14, 14, 15))

    # ---- the alms box: an oak trunk on a post, bound in iron, a slot in its lid and a padlock on its hasp
    alms = [sq(0, 1.6, 4.5, DK), sq(1.6, 2.6, 3.6, ST), B((5.6, 2.6, 5.6), (10.4, 11, 10.4), OV), sq(6, 7, 2.9, IR), sq(11, 12, 3.6, OH),
            B((3.6, 12, 4), (12.4, 18.4, 12), OH), B((3.3, 18.4, 3.7), (12.7, 19.6, 12.3), OH),
            [[B((x, 12, 3.8), (x + 1.2, 19.75, 12.2), IR), [bit((x + 0.3, y, 3.7), (x + 0.9, y + 0.6, 3.8), 0, faces=("north",)) for y in (13, 16.2, 18.7)]] for x in (4.4, 10.4)],
            B((3.4, 12, 3.8), (12.6, 12.8, 12.2), IR),
            bit((6.4, 19.6, 7.6), (9.6, 19.66, 8.4), 4, faces=("up",)), B((6, 19.6, 7.2), (10, 19.64, 8.8), IR, faces=("up",)),     # the slot in its plate
            B((7.3, 16.6, 3.6), (8.7, 19.8, 4), IR), B((7, 14.4, 3.2), (9, 16.6, 3.9), IR), bit((7.6, 15, 3.1), (8.4, 15.8, 3.2), 4, faces=("north",)),
            B((7.3, 16.4, 3.3), (7.6, 17.4, 3.6), IR), B((8.4, 16.4, 3.3), (8.7, 17.4, 3.6), IR),                         # the padlock and its bow
            B((5.2, 8, 5.3), (10.8, 10.4, 5.6), GO), bit((5.8, 8.6, 5.25), (10.2, 9.8, 5.3), 4, faces=("north",))]       # a plate: for the poor
    block("alms_box", "Alms Box", [alms], shape=(3.5, 0, 3.5, 12.5, 16, 12.5))

    # ---- the stoup: a bowl of ivory stone on a shaft, a band of black stone under its rim, the water still in it
    stoup = [rnd(0, 1.6, 5, DK), rnd(1.6, 2.8, 4, ST), lathe(8, 8, [(2.8, 4, 2.6), (4, 8.6, 1.9), (8.6, 9.4, 2.6), (9.4, 10.4, 3.6), (10.4, 11.4, 4.8)], ST),
             rnd(11.4, 14.2, 6, {"*": ST, "north": CVS, "south": CVS, "west": CVS, "east": CVS}), rnd(14.2, 15, 6.5, DK), K.ring(15, 16, 6.5, 1.3, ST),
             sq(15.5, 15.52, 4.8, "cath_water", faces=("up",)), sq(15.5, 15.52, 4.4, "cath_water", faces=("up",), rot=("y", 45, (8, 15.5, 8))),
             [sq(2.8, 9.4, 0.6, DK, 8 + dx, 8 + dz) for dx, dz in ((2.6, 0), (-2.6, 0), (0, 2.6), (0, -2.6))]]            # four black shafts about the stem
    block("stoup", "Holy Water Stoup", [stoup], shape=(2, 0, 2, 14, 16, 14))

    # ---- the hymn board: the day's numbers on ivory cards slid into a black oak board, a gable over it
    hymn = [B((2, 1.6, 15), (14, 13, 16), {"*": OH, "north": "cath_hymn"}, uv={"north": (2, 2, 14, 13.4)}),
            B((1.2, 1, 14.6), (2.4, 13.4, 16), OV), B((13.6, 1, 14.6), (14.8, 13.4, 16), OV), B((0.8, 0.2, 14.4), (15.2, 1.4, 16), OH), B((0.8, 13, 14.4), (15.2, 14, 16), OH),
            K.gable(1.6, 14.4, 14, 2, 14.7, 16, OH, rows=4), K.finial(8, 15.4, 15.3, GO, 0.45),
            bit((7.4, 14.3, 14.6), (8.6, 15.3, 14.7), 0, faces=("north",)),
            B((3, 1.4, 14), (13, 1.8, 14.6), OH), [B((x, 1.8, 14.1), (x + 1.6, 2.3 + i * 0.15, 14.5), LI) for i, x in enumerate((3.6, 5.3, 9.6))]]   # spare cards on its ledge
    block("hymn_board", "Hymn Board", [hymn], wall=True, shape=(1, 0, 14, 15, 16, 16), collide=False)

    # ---- the pulpit: a tub of carved oak on a stone stem, a crimson fall over its desk, a tall back and a tester (sounding
    # board) over the preacher's head; its stair is a cell of its own, east of it, rising west. The floor of the tub is
    # 9 up (the collision box), so that a man stands in it.
    tubwall = {"*": OH, "north": CV, "south": CV, "west": CV, "east": CV}
    pulpit = [rnd(0, 1.4, 5.6, DK), rnd(1.4, 2.4, 4.6, ST), lathe(8, 8, [(2.4, 5.4, 2.8), (5.4, 6.2, 3.6), (6.2, 7.2, 4.8), (7.2, 8.2, 6.2)], ST),
              [sq(2.4, 6.2, 0.6, DK, 8 + dx, 8 + dz) for dx, dz in ((3.4, 3.4), (-3.4, 3.4), (3.4, -3.4), (-3.4, -3.4))],
              rnd(8.2, 9, 8.6, OH),                                                                                  # the floor
              K.ring(9, 10.4, 8.4, 1.4, OH, skip=(2,)), K.ring(10.4, 23, 8, 0.9, tubwall, skip=(2,)), K.ring(23, 24.4, 8.5, 1.6, OH, skip=(2,)),
              [turn(B((7.4, 9, -0.6), (8.6, 24.4, 0.4), OV), "y", a, (8, 9, 8)) for a in (22.5, -22.5)],                # the tub's corner posts
              [turn(B((7.4, 9, 15.6), (8.6, 24.4, 16.6), OV), "y", a, (8, 9, 8)) for a in (22.5, -22.5)],
              B((3.6, 24.4, -2.4), (12.4, 25.4, 2.4), WH, rot=("x", 22.5, (8, 24.4, 0))),                              # the desk
              F.box((4.4, 15, -0.75), (11.6, 24.6, -0.7), "cath_brocade", faces=NS), F.box((4.4, 14, -0.75), (11.6, 15, -0.7), "cath_fringe", faces=NS),   # its fall
              B((4.4, 24.3, -0.8), (11.6, 24.7, 0.2), "cath_brocade"),
              B((2.6, 9, 14.6), (13.4, 41, 16), {"*": OH, "north": CV}), B((1.6, 9, 14.2), (3, 42, 16), OV), B((13, 9, 14.2), (14.4, 42, 16), OV),   # the back
              K.P((4.6, 27, 14.55), (11.4, 38, 14.6), "cath_crimson", faces=("north",)), K.P((4.6, 26, 14.55), (11.4, 27, 14.6), "cath_fringe", faces=("north",)),
              rnd(42, 43.6, 10.4, OH), rnd(43.6, 44.6, 9.2, OH), K.ring(40.6, 42, 10, 0.8, K.QT),                       # the tester and its pierced valance
              sq(41.4, 42, 1.4, GO), sq(40.6, 41.4, 0.7, GO),                                                         # a boss under it
              [K.pinnacle(8 + dx, 44.6, 8 + dz, 4.4, 0.8, OV, GO) for dx, dz in ((7.6, 3.2), (-7.6, 3.2), (7.6, -3.2), (-7.6, -3.2), (3.2, 7.6), (-3.2, 7.6), (3.2, -7.6), (-3.2, -7.6))],
              lathe(8, 8, [(44.6, 46.4, 3.4), (46.4, 48, 2.2), (48, 50.4, 1.5), (50.4, 51.2, 2.1), (51.2, 53.4, 1), (53.4, 55.4, 0.5, GO)], OV)]
    stair = [B((10.8, 0, 3), (16, 3, 13), OH), B((5.4, 0, 3), (10.8, 6, 13), OH), B((0, 0, 3), (5.4, 9, 13), OH),
             [B((x, y, 2.8), (x + 5.6, y + 0.8, 13.2), WH) for x, y in ((10.6, 2.6), (5.2, 5.6), (-0.2, 8.6))],          # the treads, worn
             [[B((14.4, 0, z), (16, 14, z + 1.6), OV), K.finial(15.2, 14, z + 0.8, OV, 0.8), B((7.2, 5.6, z + 0.2), (8.4, 17.6, z + 1.4), OV), B((0, 8.6, z), (1.6, 23, z + 1.6), OV),
               turn(B((-1.4, 21.4, z + 0.1), (17, 22.8, z + 1.5), OH), "z", -22.5, (0, 22.2, z + 0.8))] for z in (1.6, 12.8)],
             ]
    low, mid, top = cells(flat(pulpit), 3)
    block("pulpit", "Pulpit", [low, flat(stair)], "variants", shape=(0, 0, 0, 16, 9, 16))
    block("pulpit_top", "Pulpit Tester", [mid, top], "tall", shape=(0, 0, 0, 16, 16, 16), collide=False)
    P, T = PRE + "pulpit", PRE + "pulpit_top"
    GROUPS["pulpit"] = [(P, 0, 0, 0, 0, 0), (P, 1, 0, 0, 1, 0), (T, 0, 1, 0, 0, 0), (T, 0, 2, 0, 1, 0)]


def _nave2(K):
    B, block, bit, sq, rnd, lathe, turn, F = K.B, K.block, K.bit, K.sq, K.rnd, K.lathe, K.turn, K.F
    OH, OV, WH, WV, ST, DK, CR, CRD, SA, LI, GO, IR, WX, CV, CVS = K.OH, K.OV, K.WH, K.WV, K.ST, K.DK, K.CR, K.CRD, K.SA, K.LI, K.GO, K.IR, K.WX, K.CV, K.CVS
    BT = K.BT

    # ---- the lectern: a desk of two slopes on a turned stem, a great book open on each, a candle on an iron arm each side
    def slope():
        return turn([B((1.6, 21.4, 1.6), (14.4, 22.4, 8), WH), B((1.6, 22.4, 1.6), (14.4, 23.2, 2.3), OH), K.book(3.4, 2.6, 12.6, 7.2, 22.4, CRD, open_=True)],
                    "x", -22.5, (8, 22.4, 8))
    lect = [B((2.4, 0, 6.6), (13.6, 1.6, 9.4), OH), B((6.6, 0, 2.4), (9.4, 1.6, 13.6), OH),
            [sq(0, 2.4, 1.3, OV, x, z) for x, z in ((3, 8), (13, 8), (8, 3), (8, 13))],
            lathe(8, 8, [(1.6, 3, 2.8), (3, 4, 1.9), (4, 9, 1.3), (9, 10.4, 2.3, GO), (10.4, 11.4, 1.6), (11.4, 17, 1.2), (17, 18, 2.2), (18, 19.4, 3.2)], OV),
            slope(), mirror(slope(), 8, 2),
            [[B((x, 19.4, 2.6), (x + 1, 20.6, 13.4), OH), B((x, 20.6, 4.4), (x + 1, 21.8, 11.6), OH), B((x, 21.8, 6.2), (x + 1, 23, 9.8), OH),
              bit((x - 0.1 if x < 8 else x + 0.9, 20.4, 7.4), (x + 0.1 if x < 8 else x + 1.1, 21.6, 8.6), 0, faces=WE)] for x in (1.2, 13.8)],     # the ends, a gold boss on each
            B((1.2, 23, 7.4), (14.8, 23.8, 8.6), OH),                                                                   # the ridge
            [[B((x0, 15, 7.6), (x1, 15.8, 8.4), IR), B((cx - 0.4, 15.8, 7.6), (cx + 0.4, 24, 8.4), IR), sq(24, 24.6, 1.5, GO, cx, 8), K.candle(cx, 24.6, 8, 4.4, 1.2)]
             for x0, x1, cx in ((-0.4, 6.8, 0), (9.2, 16.4, 16))]]
    block("lectern", "Lectern", K.tall(lect), "tall", shape=(2, 0, 2, 14, 16, 14), light=9)

    # ---- the font: an eight-sided bowl of ivory stone on a clustered stem, and over it its cover, a spire of black oak
    # with a gold bud, that a chain lifts
    carved = {"*": ST, "north": CVS, "south": CVS, "west": CVS, "east": CVS}
    font = [rnd(0, 2, 7.6, DK), rnd(2, 3.4, 5.8, ST), rnd(3.4, 9, 3.4, ST), [sq(3.4, 9, 0.8, DK, *K.polar(4.3, a)) for a in range(0, 360, 45)],
            rnd(9, 10, 5, ST), rnd(10, 11, 6.4, DK), rnd(11, 15.2, 7.6, carved), rnd(15.2, 16, 8, ST),
            rnd(16, 17, 7.4, OH), rnd(17, 18, 6.6, WH), K.ring(18, 20, 6, 0.7, K.QT),                                 # the cover's rim, pierced
            [K.pinnacle(*K.polar(6.1, a)[:1], 18, K.polar(6.1, a)[1], 5, 0.6, OV, GO) for a in range(22, 360, 45)],
            lathe(8, 8, [(18, 20.4, 5.2), (20.4, 22.6, 4.3), (22.6, 24.6, 3.4), (24.6, 26.4, 2.6), (26.4, 28, 1.8), (28, 29, 2.3), (29, 30.2, 1.2), (30.2, 31.2, 0.8, GO), (31.2, 32, 0.4, GO)], OV),
            [sq(y, y + 0.5, r, GO) for y, r in ((20.4, 4.5), (24.6, 2.8))]]
    block("font", "Font", K.tall(font), "tall", shape=(1, 0, 1, 15, 16, 15))

    # ---- the votive rack: three iron steps of small candles, some in red glasses, a sand tray under them and a box for
    # the pennies at its front
    rack = [[B((x, 0, z), (x + 0.9, h, z + 0.9), IR) for x in (1.2, 13.9) for z, h in ((2.6, 8.6), (13, 15))],
            [B((x, 3.4, 3.5), (x + 0.6, 4.2, 13), IR) for x in (1.35, 14.05)], B((2.1, 3.4, 12.9), (13.9, 4.2, 13.5), IR),
            B((0.8, 6.4, 1.8), (15.2, 7, 14.2), IR), sq(7, 7.02, 6.2, BT, faces=("up",), uv=K.pat(6)),                    # the tray of sand
            B((0.8, 7, 1.8), (15.2, 7.6, 2.3), IR), B((0.8, 7, 13.7), (15.2, 7.6, 14.2), IR), B((0.8, 7, 2.3), (1.3, 7.6, 13.7), IR), B((14.7, 7, 2.3), (15.2, 7.6, 13.7), IR),
            B((1.2, 15, 13.1), (14.8, 15.6, 13.9), IR), [K.finial(x, 15.6, 13.5, IR, 0.7) for x in (1.6, 14.4)],
            B((5, 2.4, 0.6), (11, 6.4, 2.4), OH), B((4.8, 6.4, 0.4), (11.2, 7, 2.6), WH), bit((6.6, 7, 1.2), (9.4, 7.04, 1.7), 4, faces=("up",)),
            B((7.4, 3.6, 0.3), (8.6, 5, 0.6), IR), B((5, 2.4, 0.5), (11, 3, 0.6), IR, faces=("north",))]
    hts = ((2.2, 1.4, 2.8, 1.8, 2.4), (2.6, 1.2, 2, 2.8, 1.6), (1.8, 2.6, 2.2, 1.4, 2.8))
    for k in range(3):
        y, z = 8.6 + 2.2 * k, 3.4 + 3.5 * k
        rack += [B((1.4, y, z), (14.6, y + 0.5, z + 2.6), IR), B((1.4, y - 1.4, z + 2.2), (14.6, y, z + 2.6), IR, faces=("north", "south"))]
        for i in range(5):
            x = 2.8 + 2.6 * i
            if (i + k) % 4 == 1:                                                                                     # a red glass, its flame inside it
                rack += [K.glow((x - 0.8, y + 0.5, z + 0.5), (x + 0.8, y + 2.3, z + 2.1), "cath_redglass"), B((x - 0.9, y + 0.5, z + 0.4), (x + 0.9, y + 0.8, z + 2.2), IR)]
            elif (i * 2 + k) % 7 == 3:                                                                               # one burnt out
                rack += [B((x - 0.5, y + 0.5, z + 0.8), (x + 0.5, y + 0.9, z + 1.8), WX), sq(y + 0.5, y + 0.6, 0.9, WX, x, z + 1.3)]
            else:
                rack += K.candle(x, y + 0.5, z + 1.3, hts[k][i], 0.9)
    block("votive_rack", "Votive Candle Rack", [rack], shape=(0.5, 0, 1.5, 15.5, 14, 14.5), light=11)

    # ---- the standing candle: a great beeswax candle on a turned stick of iron and dull gold, three claws under it
    stand = [rnd(0, 1, 4.4, DK), [B((x - 1, 0, z - 1), (x + 1, 1.8, z + 1), IR) for x, z in (K.polar(4.6, 0), K.polar(4.6, 120), K.polar(4.6, 240))],
             lathe(8, 8, [(1, 2, 3.4, GO), (2, 3.4, 2.3), (3.4, 9, 1.1), (9, 10.4, 2.1, GO), (10.4, 16, 1.1), (16, 17.4, 2.1, GO), (17.4, 20.4, 1.1), (20.4, 21.2, 2.6),
                           (21.2, 21.8, 3.8, GO)], IR),
             K.candle(8, 21.8, 8, 8, 2.6), B((8.9, 25, 6.5), (9.5, 29.4, 6.9), WX), B((6.4, 27, 8.6), (6.9, 29.6, 9.2), WX)]      # runs of wax down it
    block("standing_candle", "Standing Candle", K.tall(stand), "tall", shape=(4.5, 0, 4.5, 11.5, 16, 11.5), light=13)

    # ---- the candelabrum: an iron herse, two hoops of candles one over the other on a stem
    herse = [rnd(0, 1.2, 4.6, DK), lathe(8, 8, [(1.2, 2.4, 3.2), (2.4, 3.6, 2), (3.6, 12, 1), (12, 13.2, 1.9, GO), (13.2, 18, 1), (18, 19, 1.6), (19, 24, 0.8), (24, 25, 1.5, GO), (25, 27.4, 0.7)], IR),
             K.ring(18, 19, 6.6, 0.7, IR), B((1.6, 18.2, 7.6), (14.4, 18.8, 8.4), IR), B((7.6, 18.2, 1.6), (8.4, 18.8, 14.4), IR),
             K.ring(23.4, 24.2, 3.6, 0.6, IR), B((4.6, 23.5, 7.7), (11.4, 24.1, 8.3), IR), B((7.7, 23.5, 4.6), (8.3, 24.1, 11.4), IR)]
    for a in range(0, 360, 45):
        x, z = K.polar(6.3, a)
        herse += [sq(19, 19.5, 1, GO, x, z), K.candle(x, 19.5, z, 3 + (a // 45) % 3 * 0.5, 0.9)]
    for a in range(45, 360, 90):
        x, z = K.polar(3.4, a)
        herse += [sq(24.2, 24.6, 0.9, GO, x, z), K.candle(x, 24.6, z, 3, 0.9)]
    herse += [sq(27.4, 28, 1.3, GO), K.candle(8, 28, 8, 3.6, 1.3)]
    block("candelabrum", "Candelabrum", K.tall(herse), "tall", shape=(4, 0, 4, 12, 16, 12), light=14)

    # ---- the candle stand: a small iron pricket stand on three legs, a fat candle and two thin ones, wax run over its pan
    small = [[turn(B((7.5, 0, 7.5), (8.5, 7.4, 8.5), IR), ax, an, (8, 7, 8)) for ax, an in (("x", 22.5), ("x", -22.5), ("z", 22.5), ("z", -22.5))],
             lathe(8, 8, [(5.6, 6.6, 1.7), (6.6, 9, 0.9), (9, 9.6, 1.6, GO), (9.6, 10.6, 0.8), (10.6, 11.2, 4.6), (11.2, 11.8, 5)], IR),
             K.candle(8, 11.8, 8, 4.6, 2), K.candle(5, 11.8, 9.4, 2.6, 0.9), K.candle(10.6, 11.8, 5.6, 3.4, 0.9),
             sq(11.8, 12.1, 1.5, WX, 8.4, 8.3), B((10.2, 11.8, 9.6), (11.4, 12.2, 10.8), WX), B((12.4, 9.8, 8), (12.9, 11.8, 8.6), WX)]
    block("candle_stand", "Candle Stand", [small], shape=(4, 0, 4, 12, 14, 12), light=12)

    # ---- the corona: a great ring of iron and dull gold hung flat on four rods, sixteen candles on its rim between small
    # gold turrets, a lesser ring of eight inside it. It is three cells wide and hangs in the middle one.
    side = [B((-0.3, 2, -12), (16.3, 5, -11.2), IR), B((-0.5, 1.5, -12.3), (16.5, 2, -10.9), GO), B((-0.5, 5, -12.3), (16.5, 5.5, -10.9), GO),
            [B((x, 5.5, -12.1), (x + 1.4, 6.4, -11.1), IR) for x in (1.2, 7.3, 13.4)],                                  # the cresting
            [bit((x, 3, -12.1), (x + 1, 4, -12), 0, faces=("north",)) for x in (3.6, 11.4)], bit((7.3, 2.8, -12.15), (8.7, 4.2, -12), 2, faces=("north",)),
            B((4.2, 8, 3.7), (11.8, 9.4, 4.4), IR), B((4, 7.6, 3.5), (12, 8, 4.6), GO)]                                  # the inner ring's side
    corona = [K.octo(side, 2)]
    for k in range(8):
        a = 45 * k
        x, z = K.polar(21.4, a + 22.5)
        corona += [sq(1, 6.4, 1.1, GO, x, z), sq(6.4, 7, 1.4, IR, x, z), sq(7, 8.2, 0.8, GO, x, z), sq(8.2, 9, 0.35, GO, x, z), sq(0.2, 1, 0.6, GO, x, z)]   # a turret at each corner
        for off in (-4.2, 4.2):
            x, z = K.polar(19.6, a, off)
            corona += [sq(5.5, 6, 1.1, GO, x, z), K.candle(x, 6, z, 3.4 + (k + (off > 0)) % 3 * 0.4, 1.1)]
        x, z = K.polar(4.1, a)
        corona += [sq(9.4, 9.8, 0.9, GO, x, z), K.candle(x, 9.8, z, 2.6, 0.9)]
    corona += [B((8, 13.1, 7.7), (29.6, 13.7, 8.3), IR, rot=("z", -22.5, (8, 13.4, 8))), B((-13.6, 13.1, 7.7), (8, 13.7, 8.3), IR, rot=("z", 22.5, (8, 13.4, 8))),
               B((7.7, 13.1, 8), (8.3, 13.7, 29.6), IR, rot=("x", 22.5, (8, 13.4, 8))), B((7.7, 13.1, -13.6), (8.3, 13.7, 8), IR, rot=("x", -22.5, (8, 13.4, 8))),
               rnd(12.4, 14.2, 2, IR), sq(11.4, 12.4, 1, GO), sq(10.6, 11.4, 0.5, GO), B((7.6, 14.2, 7.6), (8.4, 16, 8.4), IR)]
    block("corona", "Corona", [corona], "hang", shape=(0, 0, 0, 16, 16, 16), light=15, collide=False)

    # ---- the chain a lamp hangs by: a length of it, and its last length with the plate in the vault
    link = [F.cross((8, 0, 8), 16, 16, "cath_chain")]
    block("chain", "Chain", [link, link + [rnd(15, 16, 2.6, IR), sq(13.6, 15, 0.8, IR)]], "variants", shape=(6, 0, 6, 10, 16, 10), collide=False)
    GROUPS["corona"] = [(PRE + "corona", 0, 0, 0, 0, 0), (PRE + "chain", 0, 1, 0, 0, 0), (PRE + "chain", 0, 2, 0, 1, 0)]

    # ---- the processional banner: crimson silk on a cross bar, carried on a pole and stood in a stone foot; the
    # sigil (the block's own texture) on both its sides
    proc = [rnd(0, 1.6, 4, DK), rnd(1.6, 2.6, 2.6, GO), B((7.5, 2.6, 8.6), (8.5, 30.2, 9.6), OV), sq(14, 14.8, 0.8, GO, 8, 9.1),
            B((1.6, 27.6, 8.5), (14.4, 28.6, 9.5), OV), [sq(27.3, 28.9, 0.8, GO, x, 9) for x in (1.2, 14.8)],
            K.P((0, 0, 8.2), (16, 16, 8.2), "cath_banner_lo", faces=NS, uv={f: (0, 0, 16, 16) for f in NS}),
            K.P((0, 16, 8.2), (16, 32, 8.2), "cath_banner_hi", faces=NS, uv={f: (0, 0, 16, 16) for f in NS}),
            K.P((4.6, 14, 8.1), (11.4, 22, 8.1), "sigil", faces=("north",), uv={"north": (2, 1, 14, 15)}),
            K.P((4.6, 14, 8.3), (11.4, 22, 8.3), "sigil", faces=("south",), uv={"south": (2, 1, 14, 15)}),
            [B((x, 28.6, 8.3), (x + 1.4, 29.2, 9.7), "cath_orphrey") for x in (3, 7.3, 11.6)],                           # the loops it hangs by
            [[bit((x, 21, 8.8), (x + 0.3, 27.4, 9.1), 0), bit((x - 0.35, 19, 8.5), (x + 0.65, 21, 9.4), 0)] for x in (1.1, 14.6)],   # cords and tassels
            lathe(8, 9.1, [(30.2, 31, 1.2), (31, 32.6, 1.6), (32.6, 33.6, 1), (33.6, 34.6, 0.45)], GO)]                   # a gilt bud on the pole
    block("banner", "Processional Banner", K.tall(proc), "tall", shape=(4, 0, 5, 12, 16, 12), extra={"sigil": SIGIL})

    # ---- the great banner: black with a crimson pale, four cells long, seen from both sides (it also hangs free)
    great = [[F.box((0, 0, 15.6), (16, 16, 15.7), f"cath_great_banner_{k}", faces=NS)] for k in range(4)]
    great[3] += [B((0.4, 13, 15), (15.6, 14, 16), IR), [B((x, 12.5, 14.9), (x + 1.6, 14.5, 16), GO) for x in (2.2, 7.2, 12.2)], [K.finial(x, 12.8, 15.5, IR, 0.6) for x in (0.2, 15.8)]]
    block("great_banner", "Great Banner", great, "tall4", True, shape=(1, 0, 14.5, 15, 16, 16), collide=False)

    # ---- the processional cross: the faith's sign in dull gold on a staff, the flame of crimson enamel standing in the
    # arch that is open below; two crimson ribbons tied under it
    def sign(y, z0=7.4, z1=8.6, m=None):
        """The arch open below with its flame, its foot at y: 7 wide, 9 high."""
        m = m or GO
        return [B((4.4, y, z0), (5.7, y + 5, z1), m), B((10.3, y, z0), (11.6, y + 5, z1), m),
                B((4.8, y + 5, z0), (6.3, y + 6.2, z1), m), B((9.7, y + 5, z0), (11.2, y + 6.2, z1), m),
                B((5.5, y + 6.2, z0), (7.2, y + 7.3, z1), m), B((8.8, y + 6.2, z0), (10.5, y + 7.3, z1), m), B((6.6, y + 7.3, z0), (9.4, y + 8.3, z1), m),
                B((7.5, y + 8.3, z0 + 0.1), (8.5, y + 9, z1 - 0.1), m)]

    def blaze(y, z0=7.6, z1=8.4):
        return [bit((7.1, y, z0), (8.9, y + 1, z1), 2), bit((6.7, y + 1, z0), (9.3, y + 3, z1), 2), bit((7.1, y + 3, z0), (8.9, y + 4.2, z1), 2),
                bit((7.5, y + 4.2, z0), (8.5, y + 5.4, z1), 2), bit((7.4, y + 0.8, z0 - 0.15), (8.6, y + 2.6, z1 + 0.15), 0), bit((7.7, y + 2.6, z0 - 0.1), (8.3, y + 3.6, z1 + 0.1), 0)]
    K.sign, K.blaze = sign, blaze
    cross = [rnd(0, 1.4, 3.8, DK), rnd(1.4, 2.4, 2.4, GO), B((7.5, 2.4, 7.5), (8.5, 20, 8.5), OV), lathe(8, 8, [(20, 20.8, 1.1), (20.8, 22.2, 1.8), (22.2, 23, 1.1)], GO),
             B((4, 23, 7.2), (12, 23.8, 8.8), GO), sign(23.8), blaze(23.8),
             turn(B((8.4, 13.4, 8.6), (9.6, 20.4, 8.9), CR), "z", 22.5, (8.6, 20.4, 8.7)), turn(B((6.4, 14.4, 8.6), (7.6, 20.4, 8.9), CRD), "z", -22.5, (7.4, 20.4, 8.7))]
    block("processional_cross", "Processional Cross", K.tall(cross), "tall", shape=(4.5, 0, 4.5, 11.5, 16, 11.5))

    # ---- the confessional: a booth of black oak two cells wide, the priest's seat behind a half door on the left, the
    # penitent's kneeling place behind a crimson curtain on the right, a pierced cresting and a small gable over it
    conf = [K.cut((0, 0, 2), (32, 1.6, 16), OH), K.cut((0.6, 1.6, 15), (31.4, 27, 16), OH),
            K.cut((0.6, 1.6, 3), (1.8, 27, 15), {"*": OV, "west": CV}), K.cut((30.2, 1.6, 3), (31.4, 27, 15), {"*": OV, "east": CV}),
            K.cut((15.3, 1.6, 3), (15.99, 27, 15), OV), K.cut((16, 1.6, 3), (16.7, 27, 15), OV),
            [K.cut((x, 1.6, 2.4), (x + w, 27, 4), OV) for x, w in ((0.4, 1.6), (14.4, 1.59), (16.01, 1.59), (30, 1.6))],
            K.cut((0, 27, 1.6), (32, 28.6, 16), OH), K.cut((0, 28.6, 2), (32, 29.4, 16), WH), K.cut((0.6, 29.4, 2.2), (31.4, 31.4, 3), K.QT),
            [B((x0, 29.4 + i * 0.65, 2), (x1, 30.05 + i * 0.65, 3.2), OH) for i in range(4) for x0, x1 in ((11 + i * 1.2, 16), (16, 21 - i * 1.2))],
            bit((15.2, 30, 1.85), (16, 31, 2), 0, faces=("north",)), bit((16, 30, 1.85), (16.8, 31, 2), 0, faces=("north",)),
            [K.pinnacle(x, 29.4, 2.8, 2.6, 0.6, OV, GO) for x in (1.2, 30.8)],
            # the priest's side
            B((2, 1.6, 2.6), (14.4, 13.4, 3.6), {"*": OH, "north": CV}), B((2, 13.4, 2.4), (14.4, 14.4, 3.8), WH),
            [B((2, y, 2.5), (5, y + 0.7, 2.6), IR, faces=("north", "up", "down", "east")) for y in (3.4, 10.6)], bit((12.6, 8, 2.3), (13.6, 9, 2.6), 1),
            K.folds(2, 7.6, 15, 26, 3, CR, CRD, n=5, drop=0.5), B((2, 26, 2.9), (14.4, 26.6, 3.5), IR),
            [B((x, 25.6, 2.7), (x + 0.5, 27, 3.7), GO) for x in (2.6, 4.2, 5.8)],
            K.P((2, 14.4, 14.9), (14.4, 27, 14.9), "soot", faces=("north",)), K.P((15.2, 14.4, 4), (15.2, 27, 15), "soot", faces=("west",)),
            B((3, 1.6, 9.6), (14, 8.4, 15), OH), B((3, 8.4, 9.4), (14, 9.6, 15), CR),                                   # his seat
            B((14.6, 16, 6), (15.3, 22, 11), "cath_grille_gold", faces=("west",)),                                     # the grille between them
            # the penitent's side
            K.folds(17.6, 26.4, 3.2, 26, 3, CR, CRD, n=7, drop=0.6), B((17.6, 26, 2.9), (30, 26.6, 3.5), IR),
            [B((x, 25.6, 2.7), (x + 0.5, 27, 3.7), GO) for x in (18.4, 20.6, 22.8, 25)],
            K.P((26.4, 1.6, 14.9), (30, 27, 14.9), "soot", faces=("north",)), K.P((30.15, 1.6, 4), (30.15, 27, 15), "soot", faces=("west",)),
            B((18, 1.6, 8), (29.6, 3.4, 14), OH), B((18.4, 3.4, 8.4), (29.2, 4.4, 13.6), CR),
            B((17.6, 0, 0.2), (30, 1.6, 2), OH), B((17.4, 1.6, 0), (30.2, 2.2, 2.2), WH)]                                # a step before it
    w, e = cells(flat(conf), 2, 0)
    block("confessional", "Confessional", cells(w, 2) + cells(e, 2), "quad", shape=(0, 0, 2, 16, 16, 16))

    # ---- the bier: a slatted bed on four turned legs with a carrying pole each side; bare, or with a coffin under the
    # black pall, a wreath laid on it
    def bier(laden):
        els = [[lathe(x, z, [(0, 1, 1.3), (1, 3.4, 0.8), (3.4, 4.4, 1.3), (4.4, 7.6, 0.8), (7.6, 8.8, 1.4)], OV, square=True) for x in (4, 28) for z in (4.5, 11.5)],
               [[B((-3.4, 8.8, z), (16, 10, z + 1.2), WH), B((16, 8.8, z), (31.99, 10, z + 1.2), WH), B((-3.6, 8.6, z - 0.2), (-1.4, 10.2, z + 1.4), OH)] for z in (3.9, 10.9)],
               [B((x, 9.1, 5.1), (x + 2.4, 9.7, 10.9), OH) for x in range(2, 30, 4)],
               [B((x, 3.4, 5.3), (x + 1, 4.4, 10.7), OH) for x in (3.5, 27.5)], B((4.5, 3.5, 7.5), (16, 4.3, 8.5), OH), B((16, 3.5, 7.5), (27.5, 4.3, 8.5), OH)]
        if laden:
            for x0, x1 in ((1, 16), (16, 31)):
                els += [B((x0, 10, 3.8), (x1, 15.4, 12.2), {"*": SA, "up": "cath_pall"}), B((x0 + (1.4 if x0 < 8 else 0), 15.4, 5), (x1 - (0 if x0 < 8 else 1.4), 16.4, 11), {"*": SA, "up": "cath_pall"}),
                        K.folds(x0, x1, 4, 10.2, 3.2, SA, "cath_crimson_d", n=6, deep=0.4, drop=0.7), K.folds(x0, x1, 4, 10.2, 11.9, SA, "cath_crimson_d", n=6, deep=0.4, drop=0.7)]
            els += [B((0.4, 4.6, 4.2), (1, 15.4, 11.8), SA), B((31, 4.6, 4.2), (31.6, 15.4, 11.8), SA),
                    K.P((4.5, 16.45, 4.5), (11.5, 16.45, 11.5), "cath_wreath", faces=("up",), uv={"up": (0, 0, 16, 16)}),
                    B((5.4, 16.4, 5.4), (10.6, 16.9, 10.6), "cath_yew", faces=SIDES)]
        return cells(flat(els), 2, 0)
    block("bier", "Bier", bier(False) + bier(True), "long2", shape=(0, 0, 3.5, 16, 10, 12.5))


def _choir(K):
    B, block, bit, sq, rnd, lathe, turn, F = K.B, K.block, K.bit, K.sq, K.rnd, K.lathe, K.turn, K.F
    OH, OV, WH, WV, ST, DK, CR, CRD, SA, LI, GO, IR, WX, CV, CVS = K.OH, K.OV, K.WH, K.WV, K.ST, K.DK, K.CR, K.CRD, K.SA, K.LI, K.GO, K.IR, K.WX, K.CV, K.CVS
    BT, QT, P = K.BT, K.QT, K.P
    ROBE = {"*": "cath_robe", "up": ST, "down": ST}

    def figure(cx, y, cz, s=1.0, kind=0):
        """A robed figure of ivory stone 21 s high, looking north, no face to it: 0 bears a light, 1 mourns with folded
        hands under a deep hood, 2 keeps a book and a staff."""
        def b(x0, y0, z0, x1, y1, z1, m=ROBE):
            return B((cx + x0 * s, y + y0 * s, cz + z0 * s), (cx + x1 * s, y + y1 * s, cz + z1 * s), m)
        els = [b(-4.2, 0, -2.8, 4.2, 1.2, 2.8, ST), b(-3.8, 1.2, -2.5, 3.8, 5, 2.5), b(-3.3, 5, -2.2, 3.3, 9, 2.2), b(-2.9, 9, -2, 2.9, 12.6, 2),      # the robe to the ground
               b(-3.6, 12.6, -2.1, 3.6, 16.4, 2.1), b(-2.4, 16.4, -1.8, 2.4, 17.2, 1.9),                                                          # the shoulders
               b(-2.1, 17.2, -1.9, 2.1, 21, 2.1), b(-1.5, 21, -1.4, 1.5, 21.8, 2.3), b(-1, 19.6, 2.1, 1, 21.4, 2.9),                                # the hood and its point
               K.bit((cx - 1.3 * s, y + 17.6 * s, cz - 1.95 * s), (cx + 1.3 * s, y + 20.2 * s, cz - 1.9 * s), 4, faces=("north",)),                    # no face in it
               b(-0.6, 9.4, -2.3, 0.6, 12.6, -2, ST), b(-2.9, 9, -2.15, 2.9, 9.6, -2, ST)]                                                           # a girdle and its end
        if kind == 0:
            els += [b(-4.5, 11.6, -3.4, -2.9, 15.6, 0.4), b(2.9, 11.6, -3.4, 4.5, 15.6, 0.4), b(-2.9, 12.2, -3.6, 2.9, 13.2, -2.6, ST), b(-1.6, 13.2, -4.2, 1.6, 14.4, -2.2, GO),
                    K.bit((cx - 0.9 * s, y + 14.4 * s, cz - 3.7 * s), (cx + 0.9 * s, y + 16.4 * s, cz - 2.7 * s), 2), K.bit((cx - 0.5 * s, y + 16.4 * s, cz - 3.5 * s), (cx + 0.5 * s, y + 17.6 * s, cz - 2.9 * s), 2),
                    K.bit((cx - 0.4 * s, y + 14.4 * s, cz - 3.8 * s), (cx + 0.4 * s, y + 15.8 * s, cz - 2.6 * s), 0)]
        elif kind == 1:
            els += [b(-4.4, 8.4, -1.6, -3.4, 15.8, 1.6), b(3.4, 8.4, -1.6, 4.4, 15.8, 1.6), b(-3.6, 11, -2.9, 3.6, 13.2, -2), b(-1, 11.4, -3.3, 1, 12.8, -2.9, ST),
                    b(-2.1, 19, -2.9, 2.1, 21.2, -1.9), b(-2.1, 17.2, -2.5, -1.5, 19, -1.9), b(1.5, 17.2, -2.5, 2.1, 19, -1.9)]
        else:
            els += [b(-4.4, 8.4, -1.6, -3.4, 15.8, 1.6), b(3.4, 10.6, -3.2, 4.6, 15.8, 1.2), b(4, 0, -3.5, 4.8, 24.4, -2.7, DK), b(3.5, 24.4, -4, 5.3, 26, -2.2, GO), b(3.9, 26, -3.6, 4.9, 27, -2.6, GO),
                    b(-3.6, 10.4, -3, -0.4, 14.4, -2, ST), b(-3.3, 10.8, -3.5, -0.7, 14, -3, DK), b(-3.1, 11, -3.55, -0.9, 13.8, -3.5, GO)]
        return els
    K.figure = figure

    # ---- the choir stall: a row of seats between elbows with broad worn arm rests, a plain panelled back, and over it
    # (the second id) a hood on posts with a pointed head and a pinnacle to every seat
    def elbow(x):
        return [B((x, 0, 3.8), (x + 1.6, 10, 13), OV), B((x - 0.5, 10, 3), (x + 2.1, 11.4, 8.4), WH), B((x - 0.3, 11.4, 3.2), (x + 1.9, 12.4, 5), WH),   # the arm rest and its knob
                B((x, 10, 8.4), (x + 1.6, 16, 13), OV), B((x - 0.3, 16, 9.4), (x + 1.9, 17, 13), WH), sq(11.4, 26, 0.6, OV, x + 0.8, 7.4)]

    def stall(left, right):
        els = [K.cut((0, 0, 13), (16, 32, 14.4), OH), K.cut((0, 0, 14.4), (16, 34, 16), OH),
               B((0, 17, 12.6), (16, 18, 13), WH), B((0, 0, 3.8), (16, 1.2, 13), OH), elbow(0),
               B((2.8, 19.2, 12.7), (14.8, 24.6, 13), WV),                                                                # one plain panel a seat
               B((1.6, 7, 4.4), (16, 8.4, 12.6), WH), B((1.6, 6.2, 4.4), (16, 7, 5.2), OH), B((1.6, 1.2, 5.4), (16, 6.2, 6.2), OH), B((3, 8.4, 5), (14.6, 9.2, 12), CR)]
        if right:
            els += elbow(14.4)
        # the canopy: a hood, a pointed head under it, a gablet edged in worn oak, a pinnacle between the seats
        els += [K.cut((0, 26, 6.4), (16, 27.4, 14.4), OH), B((0, 27.4, 6), (16, 28.2, 14.4), WH), K.arch(1.6, 16, 22.6, 26, 6.8, 7.5, OH, rows=4),
                [[B((0.8 + i * 1.5, 28.2 + i * 1.1, 6.3), (2.6 + i * 1.5, 29.3 + i * 1.1, 7.5), WH), B((15 - i * 1.5, 28.2 + i * 1.1, 6.3), (16.8 - i * 1.5, 29.3 + i * 1.1, 7.5), WH)] for i in range(5)],
                [B((2.6 + i * 1.5, 28.2, 6.7), (15 - i * 1.5, 29.3 + i * 1.1, 7.3), OH) for i in range(4)],
                B((7.9, 33.5, 6.4), (9.7, 34.6, 7.4), WH), K.finial(8.8, 34.6, 6.9, GO, 0.7),
                K.pinnacle(0.8, 28.2, 7, 8.4, 0.8, OV, GO), B((0, 34, 14), (16, 35, 16), WH)]
        if right:
            els += [K.pinnacle(15.2, 28.2, 7, 8.4, 0.8, OV, GO)]
        return els
    low, top = zip(*[cells(flat(p), 3)[:2] for p in K.run(stall)])
    tip = [cells(flat(p), 3)[2] for p in K.run(stall)]
    block("choir_stall", "Choir Stall", list(low), "run", shape=(0, 0, 4, 16, 16, 16))
    block("choir_stall_top", "Choir Stall Canopy", [a + move(b, [0, 16, 0]) for a, b in zip(top, tip)], "run", shape=(0, 0, 6.4, 16, 16, 16), collide=False)
    S, C = PRE + "choir_stall", PRE + "choir_stall_top"
    GROUPS["choir_stalls"] = [(i, x, y, 0, p, 0) for i, y in ((S, 0), (C, 1)) for x, p in ((0, 1), (1, 2), (2, 2), (3, 3))]

    # ---- the cathedra: the archbishop's seat, three cells high: a broad seat on a black step between carved arms, a
    # tall back hung with crimson, and a canopy with a gable, pinnacles and a spire
    arm = [B((1, 2, 3.4), (3, 13.4, 14), {"*": OV, "west": CV, "east": CV}), B((0.7, 13.4, 3), (3.3, 14.8, 14), WH), sq(14.8, 16.4, 1, GO, 2, 4.2), sq(16.4, 17, 0.5, GO, 2, 4.2),
           sq(2, 37, 1, OV, 2, 15), K.pinnacle(2, 39.4, 15, 7, 0.9, OV, GO), sq(34, 37, 0.5, OV, 1.6, 5.6)]
    cath = [K.cut((0, 0, 1), (16, 2, 16), DK), arm, mirror(arm),
            B((3, 2, 4), (13, 9, 14), {"*": OH, "north": CV}), B((2.8, 9, 3.6), (13.2, 9.8, 14), WH), B((3.2, 9.8, 4), (12.8, 11.2, 13.6), CR),
            B((3.2, 9.8, 3.9), (12.8, 10.3, 4), "cath_fringe", faces=("north",)),
            K.cut((1.4, 2, 14), (14.6, 37, 16), {"*": OH, "north": CV}),
            P((3.6, 11.4, 13.9), (12.4, 34, 13.9), "cath_brocade", faces=("north",)), P((3, 11.4, 13.88), (3.6, 34, 13.88), "cath_orphrey", faces=("north",)),
            P((12.4, 11.4, 13.88), (13, 34, 13.88), "cath_orphrey", faces=("north",)), P((3, 34, 13.88), (13, 34.8, 13.88), "cath_orphrey", faces=("north",)),
            B((6.4, 27, 13.5), (9.6, 30.2, 13.9), GO), bit((7.2, 27.8, 13.4), (8.8, 29.4, 13.5), 2, faces=("north",)),          # a gold boss with a red stone
            K.cut((0.4, 37, 4.6), (15.6, 39.4, 16), OH), B((0.6, 35, 5), (15.4, 37, 5.8), QT), B((0.6, 35, 5.8), (1.4, 37, 14), QT), B((14.6, 35, 5.8), (15.4, 37, 14), QT),
            K.gable(0.4, 15.6, 39.4, 6.4, 4.4, 5.8, OH, rows=7), bit((7.2, 40.4, 4.3), (8.8, 42, 4.4), 0, faces=("north",)), K.finial(8, 45.8, 5.1, GO, 0.7),
            K.pinnacle(1.2, 39.4, 5.4, 6, 0.8, OV, GO), K.pinnacle(14.8, 39.4, 5.4, 6, 0.8, OV, GO),
            lathe(8, 10.5, [(39.4, 41, 4.6), (41, 42.6, 3.6), (42.6, 44.2, 2.7), (44.2, 45.6, 1.9), (45.6, 46.4, 2.4), (46.4, 47.2, 1.1), (47.2, 48, 0.5, GO)], OV)]
    block("cathedra", "Bishop's Throne", cells(flat(cath), 3), "tall3", shape=(1, 0, 3, 15, 16, 16))

    # ---- the high altar: a table of ivory stone, its top 16 up so that the altar set stands on it; a crimson frontal with
    # gold orphreys, the sigil (the block's own texture) on its middle; a fair linen over it, hanging at the ends
    def altar(left, right):
        mid = left == right
        els = [B((0, 0, 1.6), (16, 1.4, 16), DK), B((0.6 if left else 0, 1.4, 2.6), (15.4 if right else 16, 13.6, 15.4), {"*": ST, "west": CVS, "east": CVS, "south": CVS}),
               B((0, 13.6, 1.2), (16, 15.7, 16), ST), B((0, 13, 1.6), (16, 13.6, 16), DK), B((0, 15.7, 1.2), (16, 16, 16), LI),
               P((0.6 if left else 0, 1.4, 2.5), (15.4 if right else 16, 10.4, 2.5), "cath_brocade", faces=("north",)),
               P((0.6 if left else 0, 10.4, 2.4), (15.4 if right else 16, 13, 2.4), "cath_orphrey", faces=("north",)),
               P((0.6 if left else 0, 9.4, 2.38), (15.4 if right else 16, 10.4, 2.38), "cath_fringe", faces=("north",))]
        for on, x in ((left, 2), (right, 12)):
            if on:
                els.append(P((x, 1.4, 2.42), (x + 2, 9.6, 2.42), "cath_orphrey", faces=("north",)))
        if mid:
            els.append(P((4, 1.6, 2.4), (12, 9.4, 2.4), "sigil", faces=("north",), uv={"north": (1, 1, 15, 15)}))
        for on, x in ((left, 0), (right, 15.4)):
            if on:
                els += [B((x, 8, 1.6), (x + 0.6, 15.7, 15.6), LI), B((x, 7.4, 1.6), (x + 0.6, 8, 15.6), "cath_fringe", faces=WE)]
        return els
    block("altar", "High Altar", K.run(altar), "run", shape=(0, 0, 1, 16, 16, 16), extra={"sigil": SIGIL})

    # ---- the altar set, on the altar: two gold candlesticks; a chalice under its veil and a candle; the missal on its
    # stand and a candle
    def stick(x, z, h=6.0):
        return [lathe(x, z, [(0, 0.8, 2.2), (0.8, 1.6, 1.4), (1.6, 3.4, 0.7), (3.4, 4.4, 1.3), (4.4, 6, 0.7), (6, 6.6, 1.8)], GO), K.candle(x, 6.6, z, h, 1.3)]
    chalice = [lathe(6, 8, [(0, 0.6, 1.7), (0.6, 2, 0.6), (2, 2.8, 1.1), (2.8, 3.4, 0.6), (3.4, 5, 1.5)], GO), sq(5, 5.3, 1.9, GO, 6, 8),
               B((3.8, 5.3, 5.8), (8.2, 5.7, 10.2), CR), B((3.8, 2.6, 5.6), (8.2, 5.5, 5.8), "cath_brocade"), B((3.8, 3, 10.2), (8.2, 5.5, 10.4), CR),
               B((9.6, 0, 6.4), (11.6, 0.3, 9.4), LI), sq(0, 2.4, 0.8, BT, 2.6, 6, uv=K.pat(12)), sq(2.4, 3.2, 0.4, BT, 2.6, 6, uv=K.pat(12))]
    missal = [B((2.4, 0, 6.6), (9.6, 0.8, 11.4), OH), turn([B((2, 1.6, 5.6), (10, 2.4, 11.6), WH), B((2, 2.4, 5.6), (10, 3, 6.2), OH), K.book(2.6, 6.2, 9.4, 11.2, 2.4, CRD, open_=True)], "x", -22.5, (6, 1.6, 8.6)),
              B((5.2, 0.8, 8.4), (6.8, 2.6, 10), OV), bit((5.6, 3.6, 6.2), (6.2, 3.7, 9), 2, faces=("up",))]
    block("altar_set", "Altar Set", [stick(3.6, 10) + stick(12.4, 10), chalice + stick(12.6, 10), missal + stick(13, 10)], "variants",
          shape=(2, 0, 4, 14, 10, 13), light=12, collide=False)

    # ---- the reredos: a screen of ivory stone behind the altar, three cells high: a carved base, a niche under a pointed
    # arch and a gable, between buttresses with pinnacles. The middle piece is higher, a gilt sun of the first light in its
    # niche; each wing has a robed figure in its.
    def reredos(mid):
        t = 4 if mid else 0
        els = [K.cut((0, 0, 9.6), (16, 9.6, 16), {"*": ST, "north": CVS}), B((0, 9.6, 9), (16, 11, 16), DK), B((0, 0, 9.2), (16, 1.2, 9.6), DK),
               K.cut((1.6, 11, 14.4), (14.4, 30 + t, 16), DK), K.cut((0, 11, 9.4), (1.6, 34 + t, 16), ST), K.cut((14.4, 11, 9.4), (16, 34 + t, 16), ST),
               K.pinnacle(0.8, 34 + t, 10.6, 8, 0.8, ST, GO), K.pinnacle(15.2, 34 + t, 10.6, 8, 0.8, ST, GO),
               P((1.6, 11, 14.35), (14.4, 30 + t, 14.35), "cath_brocade", faces=("north",)),
               K.arch(1.6, 14.4, 22 + t, 29.6 + t, 10.6, 12, ST, rows=8, top=1.6), B((1.6, 11, 10.6), (2.6, 22 + t, 12), DK), B((13.4, 11, 10.6), (14.4, 22 + t, 12), DK),
               K.cut((0, 31.2 + t, 9.6), (16, 32.2 + t, 16), ST), K.gable(0.6, 15.4, 32.2 + t, 6.6, 10, 11.4, ST, rows=7),
               B((1.6, 31.2 + t, 11.4), (14.4, 34 + t, 16), ST), bit((7.3, 33.6 + t, 9.85), (8.7, 35 + t, 10), 0, faces=("north",)),
               K.finial(8, 38.8 + t, 10.7, GO, 0.9), B((1.6, 11, 12), (14.4, 12.6, 14.4), ST)]
        if mid:
            els += [B((5.6, 18.4, 13.8), (10.4, 23.2, 14.3), GO), B((6.4, 17.6, 13.9), (9.6, 24, 14.3), GO), B((4.8, 19.2, 13.9), (11.2, 22.4, 14.3), GO),
                    bit((7.2, 20, 13.7), (8.8, 21.6, 13.8), 3, faces=("north",)),
                    [turn(B((7.7, 24.4, 14), (8.3, 28, 14.3), GO), "z", a, (8, 20.8, 14.15)) for a in (0, 45, -45, 22.5, -22.5)],
                    [turn(B((7.7, 13.6, 14), (8.3, 17.2, 14.3), GO), "z", a, (8, 20.8, 14.15)) for a in (0, 45, -45, 22.5, -22.5)],
                    B((2.6, 20.5, 14), (4.4, 21.1, 14.3), GO), B((11.6, 20.5, 14), (13.4, 21.1, 14.3), GO),
                    lathe(8, 12.6, [(42.8, 45, 1.2), (45, 46, 1.7), (46, 47.4, 0.8), (47.4, 48, 0.4)], GO)]
        else:
            els += figure(8, 12.6, 13, 0.6, 1)
        return cells(flat(els), 3)
    block("reredos", "Reredos", reredos(True), "tall3", shape=(0, 0, 9, 16, 16, 16))
    block("reredos_wing", "Reredos Wing", reredos(False), "tall3", shape=(0, 0, 9, 16, 16, 16))
    R, W, A, AS = (PRE + n for n in ("reredos", "reredos_wing", "altar", "altar_set"))
    GROUPS["high_altar"] = ([(W, x, y, 1, y, 0) for x in (0, 2) for y in range(3)] + [(R, 1, y, 1, y, 0) for y in range(3)]
                            + [(A, 0, 0, 0, 1, 0), (A, 1, 0, 0, 2, 0), (A, 2, 0, 0, 3, 0), (AS, 0, 1, 0, 0, 0), (AS, 1, 1, 0, 1, 0), (AS, 2, 1, 0, 2, 0)])

    # ---- the tabernacle: a sacrament house, a small gabled shrine of ivory stone with a gilt grille for its door, on a
    # carved shaft, a spirelet over it
    tab = [rnd(0, 1.6, 5.4, DK), rnd(1.6, 2.6, 4.2, ST), B((5.2, 2.6, 5.2), (10.8, 11.4, 10.8), {"*": CVS, "up": ST, "down": ST}),
           [sq(2.6, 11.4, 0.6, DK, x, z) for x in (4.8, 11.2) for z in (4.8, 11.2)], rnd(11.4, 12.4, 5, ST), rnd(12.4, 13.6, 6.4, DK),
           B((3.6, 13.6, 4.4), (12.4, 23.6, 12.4), ST), B((5, 14.6, 4.3), (11, 22, 4.4), DK, faces=("north",)), P((5, 14.6, 4.2), (11, 22, 4.2), "cath_grille_gold", faces=("north",)),
           K.arch(5, 11, 19.6, 22, 4, 4.4, GO, rows=4), B((4.4, 14.2, 4), (5, 22.6, 4.6), GO), B((11, 14.2, 4), (11.6, 22.6, 4.6), GO), B((4.4, 14, 4), (11.6, 14.6, 4.6), GO),
           bit((10.2, 17.6, 3.9), (10.8, 18.6, 4), 4, faces=("north",)),
           [sq(13.6, 25, 0.7, DK, x, z) for x in (3.6, 12.4) for z in (4.4, 12.4)], [K.pinnacle(x, 25, z, 4.4, 0.7, ST, GO) for x in (3.6, 12.4) for z in (4.4, 12.4)],
           B((3, 23.6, 3.8), (13, 24.6, 13), DK), [B((3.4 + i * 0.9, 24.6 + i * 0.9, 4), (12.6 - i * 0.9, 25.5 + i * 0.9, 12.8), K.DK if i % 2 else ST) for i in range(5)],
           lathe(8, 8.4, [(29, 30, 1.2), (30, 31, 1.6), (31, 32, 0.6)], GO)]
    block("tabernacle", "Tabernacle", K.tall(tab), "tall", shape=(2.5, 0, 2.5, 13.5, 16, 13.5))

    # ---- the sanctuary lamp: the light that is never let go out, in ruby glass in a gold bowl hung on three chains
    lamp = [sq(15, 16, 1, IR), sq(14, 15, 0.5, IR), [turn(B((7.75, 8.4, 7.75), (8.25, 14.4, 8.25), IR), ax, an, (8, 14.4, 8)) for ax, an in (("x", 22.5), ("x", -22.5), ("z", 22.5), ("z", -22.5))],
            lathe(8, 8, [(1.4, 2.2, 0.7), (2.2, 3.2, 1.5), (3.2, 4.4, 2.5), (4.4, 5.2, 3.1)], GO), K.ring(5.2, 5.8, 3.1, 0.5, GO),
            K.glow((6.2, 5.2, 6.2), (9.8, 8.6, 9.8), "cath_redglass"), K.ring(8.6, 9.1, 2.2, 0.5, GO), F.cross((8, 8.4, 8), 1.8, 2.6, "flame"),
            sq(0.6, 1.4, 0.4, GO), bit((7.5, -1, 7.5), (8.5, 0.6, 8.5), 2)]
    block("sanctuary_lamp", "Sanctuary Lamp", [lamp], "hang", shape=(4.5, 0, 4.5, 11.5, 16, 11.5), light=10, collide=False)

    # ---- the credence: a small table by the altar under a linen cloth: cruets, the ewer and its basin, a towel, a bell
    cred = [[lathe(x, z, [(0, 1, 1), (1, 4, 0.7), (4, 5, 1.1), (5, 10, 0.7), (10, 11.4, 1.1)], OV, square=True) for x in (3, 13) for z in (5, 12)],
            B((3, 3, 4.6), (13, 4, 5.4), OH), B((3, 3, 11.6), (13, 4, 12.4), OH), B((1.6, 11.4, 3.6), (14.4, 12.8, 13.4), WH),
            B((1.4, 12.8, 3.4), (14.6, 13.1, 13.6), LI), B((1.4, 8.6, 3.4), (1.7, 12.8, 13.6), LI), B((14.3, 8.6, 3.4), (14.6, 12.8, 13.6), LI),
            B((1.4, 8, 3.4), (1.7, 8.6, 13.6), "cath_fringe", faces=WE), B((14.3, 8, 3.4), (14.6, 8.6, 13.6), "cath_fringe", faces=WE),
            rnd(13.1, 14.6, 2.6, BT, 5, 9.6, uv=K.pat(12)), sq(14.6, 14.62, 1.7, "cath_water", 5, 9.6, faces=("up",)),                      # the basin
            [sq(13.1 + a, 13.1 + b, r, BT, 9.6, 10, uv=K.pat(12)) for a, b, r in ((0, 0.5, 1.1), (0.5, 2.9, 1.5), (2.9, 3.9, 0.8), (3.9, 4.5, 1.1))], B((10.9, 14.4, 9.7), (11.7, 16.6, 10.3), BT, uv=K.pat(12)),   # the ewer
            [[sq(13.1, 15, 0.8, BT, x, 5.6, uv=K.pat(c)), sq(15, 15.8, 0.4, BT, x, 5.6, uv=K.pat(12)), sq(15.8, 16.2, 0.6, BT, x, 5.6, uv=K.pat(12))] for x, c in ((4, 7), (6.4, 13))],   # wine and water
            B((11, 13.1, 4.4), (13.6, 13.9, 7.6), LI), B((11, 13.9, 4.4), (13.6, 14.3, 6), LI),                                              # a towel, folded
            lathe(12.6, 11.4, [(13.1, 14.4, 1.2), (14.4, 15, 0.8), (15, 16.6, 0.3)], GO)]                                                    # the bell
    block("credence", "Credence Table", [cred], shape=(1.5, 0, 3.5, 14.5, 13, 13.5))

    # ---- the sedilia: the seats of the priest and his two servers, niches of ivory stone with crimson cushions, a
    # pointed arch and a gable over each between black shafts
    def sedile(left, right):
        els = [B((0, 0, 5), (16, 6.6, 16), {"*": ST, "north": CVS}), B((0, 6.6, 4.6), (16, 7.4, 16), DK), B((1.8, 7.4, 5.2), (14.2, 8.8, 13.4), CR),
               B((1.8, 7.4, 5.1), (14.2, 7.9, 5.2), "cath_fringe", faces=("north",)),
               B((0, 7.4, 14.4), (16, 30, 16), ST),
               B((1.2, 7.4, 13.8), (14.8, 21, 14.4), DK),
               K.arch(1.2, 14.8, 20, 26, 5.4, 6.8, ST, rows=6, top=1.4), B((1.2, 27.4, 6.8), (14.8, 28.4, 14.4), ST),
               B((0, 27.4, 5), (16, 28.4, 14.4), DK), K.gable(1, 15, 28.4, 3.6, 5.2, 6.4, ST, rows=4)]
        for on, x in ((True, 0), (right, 14.8)):
            if on:
                els += [B((x, 7.4, 5.2), (x + 1.2, 27.4, 6.8), DK), B((x - (0 if x < 8 else 0.2), 19, 5), (x + 1.4 - (0 if x < 8 else 0.2), 20, 7), ST), K.pinnacle(x + 0.6, 28.4, 6, 3.4, 0.6, ST, GO),
                        B((x, 7.4, 6.8), (x + 1.2, 16, 14.4), ST)]
        return els
    block("sedilia", "Sedilia", K.run(sedile), "run", shape=(0, 0, 5, 16, 16, 16))

    # ---- the altar rail: a worn oak rail on turned balusters, a padded step to kneel on before it
    def rail(left, right):
        els = [B((0, 10.6, 10), (16, 12, 13.4), WH), B((0, 10, 10.6), (16, 10.6, 12.8), OH), B((0, 0.8, 10.6), (16, 2, 12.8), OH),
               B((0, 0, 3), (16, 1.4, 9), OH), B((0, 1.4, 3.6), (16, 2.6, 8.4), CR), B((0, 1.4, 3.5), (16, 1.9, 3.6), "cath_fringe", faces=("north",)),
               [lathe(x, 11.7, [(2, 3.2, 1.1), (3.2, 5.6, 0.7), (5.6, 7, 1.2), (7, 9.2, 0.6), (9.2, 10, 1)], OV, square=True) for x in (2.67, 8, 13.33)]]
        for on, x in ((left, 0), (right, 14)):
            if on:
                els += [B((x, 0, 9.8), (x + 2, 12.6, 13.6), {"*": OV, "west": CV, "east": CV}), B((x - 0.2 if x else 0, 12.6, 9.6), (x + 2.2 if x < 8 else 16, 13.4, 13.8), WH), K.finial(x + 1, 13.4, 11.7, OV, 0.9)]
        return els
    block("altar_rail", "Altar Rail", K.run(rail), "run", shape=(0, 0, 10, 16, 12, 13.4))

    # ---- the choir screen, three cells high and three ids: a carved dado; open lights between thin mullions under
    # traceried heads; and the loft: a pierced band, the beam, and a rail of balusters each side of the loft's floor
    def screen(left, right):
        lights = ((1.2, 5.4), (6.2, 10.4), (11.2, 16))
        els = [B((0, 0, 6.2), (16, 1.4, 9.8), OH), B((0, 1.4, 7.4), (16, 10, 8.6), {"*": OH, "north": CV, "south": CV}), B((0, 10, 6.8), (16, 11.2, 9.2), WH),
               [K.cut((x, 11.2, 7.6), (x + 0.8, 31, 8.4), OV) for x in (5.4, 10.4)], K.cut((0, 1.4, 7), (1.2, 33.6, 9), OV),
               [[K.arch(x0, x1, 24.6, 30, 7.7, 8.3, OH, rows=6), B(((x0 + x1) / 2 - 0.25, 28.6, 7.6), ((x0 + x1) / 2 + 0.25, 31, 8.4), OV)] for x0, x1 in lights],
               [bit(((x0 + x1) / 2 - 0.5, 29.4, z), ((x0 + x1) / 2 + 0.5, 30.4, z + 0.1), 0, faces=(f,)) for x0, x1 in lights for z, f in ((7.5, "north"), (8.4, "south"))],
               B((0, 30, 7.6), (16, 31, 8.4), OH), K.cut((0, 31, 7.6), (16, 33.6, 8.4), QT),
               B((0, 33.6, 5.6), (16, 35.8, 10.4), OH), B((0, 35.8, 4.6), (16, 36.8, 11.4), WH),                              # the beam, the loft's floor
               [bit((x, 34.2, z), (x + 1, 35.2, z + 0.1), 0, faces=(f,)) for x in (3.5, 11.5) for z, f in ((5.5, "north"), (10.4, "south"))]]
        for z in (4.8, 10.4):                                                                                           # the loft rail, north and south
            els += [B((0, 36.8, z), (16, 37.6, z + 0.8), OH), [B((x, 37.6, z + 0.1), (x + 0.7, 43.4, z + 0.7), OV) for x in (2.9, 5.4, 7.9, 10.4, 12.9)],
                    B((0, 43.4, z - 0.2), (16, 44.4, z + 1), WH), sq(36.8, 45.6, 0.7, OV, 0.7, z + 0.4), sq(45.6, 46.4, 0.4, GO, 0.7, z + 0.4)]
            if right:
                els += [sq(36.8, 45.6, 0.7, OV, 15.3, z + 0.4), sq(45.6, 46.4, 0.4, GO, 15.3, z + 0.4)]
        if right:
            els += K.cut((14.8, 1.4, 7), (16, 33.6, 9), OV)
        return cells(flat(els), 3)
    parts = K.run(screen)
    block("screen", "Choir Screen", [p[0] for p in parts], "run", shape=(0, 0, 6.5, 16, 16, 9.5))
    block("screen_mid", "Choir Screen Lights", [p[1] for p in parts], "run", shape=(0, 0, 6.5, 16, 16, 9.5))
    block("screen_top", "Choir Screen Loft", [p[2] for p in parts], "run", shape=(0, 0, 4.6, 16, 13, 11.4))
    S, M, T = PRE + "screen", PRE + "screen_mid", PRE + "screen_top"
    GROUPS["screen"] = ([(i, x, y, 0, p, 0) for i, y in ((S, 0), (M, 1)) for x, p in ((0, 1), (1, 3), (3, 1), (4, 3))]
                        + [(T, x, 2, 0, p, 0) for x, p in enumerate((1, 2, 2, 2, 3))])

    # ---- the organ. The console: two manuals between cheeks, the stops in rows each side of the music desk, the pedals
    # under it, a candle each side. Its pipes stand behind and beside it in cases four cells high: a flat of tin pipes
    # (organ_pipes), and a round tower of the great ones (organ_tower), set side by side.
    PIPE = {"*": "cath_pipe", "up": "soot", "down": "soot"}

    def pipe(x, z, w, y0, y1):
        uv = {f: (0, 0, 4, 16) for f in SIDES}
        return [B((x - w / 2, y0 + 2.4, z - w / 2), (x + w / 2, y1, z + w / 2), PIPE, uv=uv), B((x - w / 3, y0, z - w / 3), (x + w / 3, y0 + 2.4, z + w / 3), PIPE, uv=uv),
                bit((x - w / 3, y0 + 3.4, z - w / 2 - 0.05), (x + w / 3, y0 + 4.4, z - w / 2), 4, faces=("north",)), bit((x - w / 3, y0 + 4.4, z - w / 2 - 0.1), (x + w / 3, y0 + 4.8, z - w / 2), 0, faces=("north",))]
    console = [B((0, 0, 7), (16, 12, 16), {"*": OH, "north": CV, "west": CV, "east": CV}), B((0, 0, 6.6), (16, 1.2, 7), OH),
               B((1, 11.4, 2.6), (15, 12.4, 7.4), {"*": OH, "up": "cath_keys"}, uv={"up": (1, 0, 15, 8)}), B((1, 13, 5.6), (15, 14, 9), {"*": OH, "up": "cath_keys"}, uv={"up": (1, 8, 15, 16)}),
               B((0, 9, 2.2), (1, 15.4, 9), OV), B((15, 9, 2.2), (16, 15.4, 9), OV), B((1, 9.6, 3), (15, 11.4, 7), OH),
               K.cut((0, 12, 8.6), (16, 27, 16), {"*": OH, "west": CV, "east": CV}),
               [bit((x + 1.1 * (i % 2), 15.6 + 1.9 * (i // 2), 8.3), (x + 0.8 + 1.1 * (i % 2), 16.4 + 1.9 * (i // 2), 8.6), 3) for x in (0.7, 13.2) for i in range(10)],   # the stops
               turn([B((3.6, 15, 7.6), (12.4, 22, 8.2), WH), B((3.6, 15, 7), (12.4, 15.6, 7.6), OH), P((4.2, 15.8, 7.55), (11.8, 21.4, 7.55), "cath_page", faces=("north",))], "x", 22.5, (8, 15, 8)),
               B((0, 27, 8), (16, 28.4, 16), WH), B((0, 28.4, 8.4), (16, 30.4, 9.2), QT),
               B((2, 0, 1), (14, 0.8, 6.6), OH), [B((x, 0.8, 1.4), (x + 0.7, 1.4, 6.6), WH) for x in (2.6, 4.2, 5.8, 7.4, 9, 10.6, 12.2)],                 # the pedals
               [bit((x, 1.4, 4.4), (x + 0.7, 1.8, 6.6), 4) for x in (3.4, 5, 8.2, 9.8, 11.4)],
               [[B((x, 22, 7.4), (x + 0.6, 22.6, 8.6), IR), sq(22.6, 23, 0.9, GO, x + 0.3, 7.6), K.candle(x + 0.3, 23, 7.6, 2.8, 0.9)] for x in (1.6, 13.8)]]
    block("organ_console", "Organ Console", K.tall(console), "tall", shape=(0, 0, 2.5, 16, 16, 16), light=8)
    tops = (36, 42, 49, 42, 36)
    flatp = [K.cut((0, 0, 9), (16, 15, 16), {"*": OH, "north": CV}), B((0, 15, 8.4), (16, 17, 16), WH), B((0, 0, 8.6), (16, 1.2, 9), OH),
             K.cut((0, 17, 15), (16, 57, 16), OH), [pipe(1.8 + 3.1 * i, 10.6, 2.6, 17, tops[i]) for i in range(5)],
             [K.cut((0.2 + 3.1 * i, tops[i] - 1.5, 8.8), (3.4 + 3.1 * i, 54, 9.6), QT) for i in range(5)],                                          # the pipe shades
             K.cut((0, 54, 8.4), (16, 56, 16), OH), B((0, 56, 8), (16, 57.4, 16), WH), B((0, 57.4, 8.6), (16, 59.4, 9.4), QT),
             [[B((x, 59.4, 8.5), (x + 1.4, 60.6, 9.5), OV), B((x + 0.4, 60.6, 8.7), (x + 1, 61.4, 9.3), GO)] for x in (1.3, 7.3, 13.3)]]
    block("organ_pipes", "Organ Pipes", cells(flat(flatp), 4), "tall4", shape=(0, 0, 8.5, 16, 16, 16))
    tower = [K.cut((0, 0, 9), (16, 9, 16), {"*": OH, "north": CV}), B((0, 0, 8.6), (16, 1.2, 9), OH), K.cut((1, 9, 14), (15, 56, 16), OH),
             [B((8 - r, y, 9.6 - r * 0.9), (8 + r, y + 2, 16), OH) for y, r in ((9, 3.6), (11, 5), (13, 6.4))], B((0.4, 15, 2.4), (15.6, 17, 16), WH),
             [pipe(*K.polar(5.6, a)[:1], K.polar(5.6, a)[1] + 3, 3.2, 17, 50) for a in (-72, -36, 0, 36, 72)],
             B((0.2, 50, 2.2), (15.8, 52, 16), OH), B((0.6, 47.6, 2.6), (15.4, 50, 3.4), QT), B((0.6, 47.6, 3.4), (1.4, 50, 14), QT), B((14.6, 47.6, 3.4), (15.4, 50, 14), QT),
             B((-0.4, 52, 1.6), (16.4, 53.4, 16), WH), B((1, 53.4, 3), (15, 55, 15), OH), B((2.6, 55, 4.6), (13.4, 56.6, 13.6), OH),
             [K.pinnacle(x, 53.4, z, 5, 0.8, OV, GO) for x in (0.8, 15.2) for z in (2.8, 14.8)],
             lathe(8, 9, [(56.6, 58.4, 3.2), (58.4, 60, 2.2), (60, 61.2, 1.3), (61.2, 62, 1.8, GO), (62, 63.2, 0.8, GO), (63.2, 64, 0.35, GO)], OV)]
    block("organ_tower", "Organ Tower", cells(flat(tower), 4), "tall4", shape=(0, 0, 2.5, 16, 16, 16))
    OC, OP, OT = (PRE + n for n in ("organ_console", "organ_pipes", "organ_tower"))
    GROUPS["organ"] = ([(OT, x, y, 1, y, 0) for x in (0, 4) for y in range(4)] + [(OP, x, y, 1, y, 0) for x in (1, 2, 3) for y in range(4)] + [(OC, 2, 0, 0, 0, 0), (OC, 2, 1, 0, 1, 0)])

    # ---- the bell rope: a length of it, its end with the woollen sally and the tail, a length through a floor's boss,
    # and the ringer's box with the tail coiled on it
    rope = [B((7.5, 0, 7.5), (8.5, 16, 8.5), K.ROPE)]
    sally = [B((7.5, 13, 7.5), (8.5, 16, 8.5), K.ROPE), sq(4.6, 13, 1.2, CR), [sq(y, y + 1, 1.25, LI) for y in (6, 8.6, 11.2)], sq(13, 13.5, 0.9, K.ROPE), sq(4.1, 4.6, 0.9, K.ROPE),
             B((7.5, -4, 7.5), (8.5, 4.1, 8.5), K.ROPE), B((7.1, -5.4, 7.3), (8.9, -4, 8.7), K.ROPE), B((6.2, -8, 7.5), (7.2, -5.4, 8.5), K.ROPE), B((8.8, -8, 7.5), (9.8, -5.4, 8.5), K.ROPE),
             B((6.2, -9, 7.5), (9.8, -8, 8.5), K.ROPE)]
    boss = rope + [K.ring(13.6, 16, 3.4, 1.8, OH), K.ring(12.8, 13.6, 2.6, 1, WH)]
    box = [B((1.6, 0, 1.6), (14.4, 3, 14.4), OH), B((1.2, 3, 1.2), (14.8, 4, 14.8), WH), [B((x, 0, 1.4), (x + 1.2, 3, 14.6), IR) for x in (3, 11.8)],
           K.ring(4, 5, 4.4, 1.2, K.ROPE), K.ring(5, 6, 3.6, 1.2, K.ROPE), B((7.5, 6, 4.6), (8.5, 7, 8.5), K.ROPE), B((7.5, 7, 7.5), (8.5, 16, 8.5), K.ROPE),
           B((10.6, 4, 10.6), (13, 4.6, 13), LI), K.bit((11, 4.6, 11), (12.6, 6.4, 12.6), 12)]                                      # a mug on a rag
    block("bell_rope", "Bell Rope", [rope, sally, boss, box], "variants", shape=(5, 0, 5, 11, 16, 11), collide=False)


def _chapels(K):
    B, block, bit, sq, rnd, lathe, turn, F = K.B, K.block, K.bit, K.sq, K.rnd, K.lathe, K.turn, K.F
    OH, OV, WH, WV, ST, DK, CR, CRD, SA, LI, GO, IR, WX, CV, CVS = K.OH, K.OV, K.WH, K.WV, K.ST, K.DK, K.CR, K.CRD, K.SA, K.LI, K.GO, K.IR, K.WX, K.CV, K.CVS
    BT, QT, P, QTS = K.BT, K.QT, K.P, K.QTS

    # ---- the side altar: a chapel's small altar of ivory stone, a crimson frontal, a shelf at its back with two candles
    # and a small gabled panel of black stone between them
    side = [B((0, 0, 2.4), (16, 1.2, 16), DK), B((1.5, 1.2, 5), (14.5, 10.6, 15.4), {"*": ST, "west": CVS, "east": CVS}), B((0.8, 10.6, 4), (15.2, 12.2, 16), ST), B((1.2, 10, 4.6), (14.8, 10.6, 16), DK),
            P((1.5, 1.2, 4.9), (14.5, 8.2, 4.9), "cath_brocade", faces=("north",)), P((1.5, 8.2, 4.85), (14.5, 10, 4.85), "cath_orphrey", faces=("north",)),
            P((1.5, 7.4, 4.8), (14.5, 8.2, 4.8), "cath_fringe", faces=("north",)),
            B((0.8, 12.2, 4), (15.2, 12.4, 12), LI), B((1.5, 12.2, 12), (14.5, 14.4, 16), ST),
            B((4.4, 14.4, 14.4), (11.6, 20, 16), DK), B((3.8, 14.4, 14), (4.4, 20.6, 16), ST), B((11.6, 14.4, 14), (12.2, 20.6, 16), ST), K.gable(3.6, 12.4, 20.6, 3.2, 14, 16, ST, rows=4),
            B((6.8, 16, 14.1), (9.2, 18.4, 14.4), GO, rot=("z", 45, (8, 17.2, 14.25))), bit((7.5, 16.7, 14), (8.5, 17.7, 14.1), 2, faces=("north",)), K.finial(8, 23.6, 15, GO, 0.6),
            [[lathe(x, 13.6, [(14.4, 15, 1.4), (15, 16.6, 0.6), (16.6, 17.2, 1.2)], GO), K.candle(x, 17.2, 13.6, 4.4, 1)] for x in (2.8, 13.2)]]
    block("side_altar", "Side Altar", [side], shape=(0, 0, 4, 16, 13, 16), light=10)

    # ---- the reliquary: a casket of glass and dull gold with a gabled lid on a carved pedestal, the relic (an ember of
    # the first light, they say) glowing faintly on its cushion
    rel = [rnd(0, 1.6, 6, DK), rnd(1.6, 2.6, 4.8, ST), B((4.2, 2.6, 4.2), (11.8, 12.6, 11.8), {"*": CVS, "up": ST, "down": ST}), [sq(2.6, 12.6, 0.6, DK, x, z) for x in (3.8, 12.2) for z in (3.8, 12.2)],
           rnd(12.6, 14, 5.6, ST), rnd(14, 16, 6.8, DK),
           B((2.4, 16, 4.4), (13.6, 17.4, 11.6), GO), B((3.2, 17.4, 5.2), (12.8, 23, 10.8), "cath_glass"), [sq(17.4, 23, 0.45, GO, x, z) for x in (3.2, 12.8) for z in (5.2, 10.8)],
           [sq(17.4, 23, 0.3, GO, 8, z) for z in (5.2, 10.8)], B((2.6, 23, 4.6), (13.4, 23.8, 11.4), GO),
           [B((3 + i * 0.3, 23.8 + i * 0.9, 5 + i * 0.9), (13 - i * 0.3, 24.7 + i * 0.9, 11 - i * 0.9), "cath_orphrey" if i % 2 == 0 else GO) for i in range(3)],
           B((3.6, 26.5, 7.6), (12.4, 27.3, 8.4), GO), [K.finial(x, 27.3, 8, GO, 0.7) for x in (4.2, 8, 11.8)],
           [B((x, 15.2, z), (x + 1.2, 16, z + 1.2), GO) for x in (2.4, 12.4) for z in (4.4, 10.4)],
           B((5, 17.4, 6.4), (11, 18.4, 9.6), CR), bit((5, 17.4, 6.3), (11, 17.8, 6.4), 0, faces=("north",)),
           K.glow((7, 18.4, 7.2), (9, 20, 8.8), BT, uv=K.pat(14)), K.glow((7.5, 20, 7.6), (8.5, 21, 8.4), BT, uv=K.pat(14))]
    block("reliquary", "Reliquary", K.tall(rel), "tall", shape=(2, 0, 2, 14, 16, 14), light=6)

    # ---- the figures: a pedestal with a cut inscription, and three robed figures of ivory stone to stand on it (one
    # bears a light, one mourns, one keeps a book and a staff); and on the wall over each a small gabled canopy, a
    # black roof behind an ivory gable, a pinnacle and a pendant at each corner
    ped = [rnd(0, 1.6, 6.2, DK), rnd(1.6, 3, 5, ST), B((4, 3, 4), (12, 12.4, 12), {"*": ST, "north": "cath_inscr"}, uv={"north": (0, 0, 16, 16)}), rnd(12.4, 13.8, 5.2, ST), rnd(13.8, 16, 6.4, DK)]
    block("figure", "Figure", [ped] + [K.figure(8, 0, 8.6, 1.0, k) for k in range(3)], "variants", shape=(3, 0, 3, 13, 16, 13))
    canopy = [B((2.4, 7, 7), (13.6, 8, 16), ST), B((2, 8, 6.6), (14, 8.8, 16), DK), K.gable(2.6, 13.4, 8.8, 5.4, 7.6, 16, DK, rows=6),
              K.gable(2.2, 13.8, 8.8, 6.2, 6.6, 7.6, ST, rows=7), K.arch(3.3, 12.7, 4, 7, 6.9, 7.6, ST, rows=5),
              [[K.pinnacle(x, 8.8, 7.2, 7, 0.7, ST, GO), sq(3.4, 8.8, 0.6, ST, x, 7.2), sq(2.4, 3.4, 0.9, ST, x, 7.2)] for x in (2.7, 13.3)],
              [B((x, 3.4, 7.8), (x + 1, 7, 16), ST) for x in (2.2, 12.8)],
              K.finial(8, 15, 7.1, GO, 0.5), bit((7.3, 10, 6.5), (8.7, 11.4, 6.6), 4, faces=("north",))]
    block("figure_canopy", "Figure Canopy", [canopy], wall=True, shape=(2, 2, 6.5, 14, 16, 16), collide=False)
    FG, FC = PRE + "figure", PRE + "figure_canopy"
    GROUPS["figures"] = [(i, x, y, 0, p, 0) for x, k in ((0, 1), (2, 2), (4, 3)) for i, y, p in ((FG, 0, 0), (FG, 1, k), (FC, 2, 0))]

    # ---- the tomb: a panelled chest of ivory stone under a black slab, and on it the effigy of a robed bishop, his
    # head in its hood on a crimson cushion (west), his hands folded, his feet on a small hound
    tomb = [K.cut((0, 0, 2), (32, 1.6, 14), DK), K.cut((1, 1.6, 3), (31, 9, 13), ST), K.cut((0.6, 1.6, 2.6), (31.4, 2.6, 13.4), ST), K.cut((0.4, 9, 2.4), (31.6, 10.6, 13.6), DK),
            [[B((x, 2.6, 2.7), (x + 1.2, 9, 13.3), ST), B((x + 2, 3.6, 2.8), (x + 5, 8, 13.2), ST)]
             for x in (0.8, 6.6, 12.4, 18.4, 24.2)], B((30, 2.6, 2.7), (31.2, 9, 13.3), ST),
            B((2, 10.6, 4.6), (8.6, 12, 11.4), CR), B((2.8, 12, 5.6), (7.8, 12.6, 10.4), CRD), [bit((x, 10.8, z), (x + 0.8, 11.8, z + 0.8), 0) for x in (1.6, 8.2) for z in (4.2, 11)],
            B((3.8, 12.6, 6.6), (7, 13.4, 9.4), ST), B((3.4, 13.4, 6.3), (7.2, 15, 9.7), ST), B((3.8, 15, 6.7), (7, 15.8, 9.3), ST), B((4.4, 15.8, 7.2), (6.6, 16.2, 8.8), ST),   # the head in its hood
            B((5.2, 16.2, 7.7), (5.8, 16.5, 8.3), ST), B((7, 10.6, 5.2), (8, 14.4, 10.8), ST),
            [[B((x0, 10.6, 8 - w), (x1, h - 1.2, 8 + w), ST), B((x0, h - 1.2, 8.6 - w), (x1, h - 0.5, 7.4 + w), ST), B((x0, h - 0.5, 9.4 - w), (x1, h, 6.6 + w), ST)]             # the body, to the shins
             for x0, x1, w, h in ((8, 10, 3.5, 14.2), (10, 13, 3.4, 14.4), (13, 16, 3.2, 14.2), (16, 19, 3, 13.9), (19, 22, 2.8, 13.6), (22, 25, 2.6, 13.4))],
            [[B((8.4, 12.8, z), (12.2, 14, z + 0.8), ST), B((10.8, 13.8, min(z + 0.8, 7.4) if z < 8 else 8.6), (12.6, 14.8, 7.4 if z < 8 else z), ST)] for z in (4.3, 10.9)],     # the arms
            B((11.6, 14.4, 7.3), (13, 15.6, 8.7), ST), B((11.9, 15.6, 7.5), (12.7, 16.6, 8.5), ST),                                                                        # the hands
            [B((25, 10.6, z), (26.6, 14.8, z + 1.5), ST) for z in (6.3, 8.2)],                                                                                             # the feet
            B((26.8, 10.6, 5.4), (29.8, 13, 10.8), ST), B((27.2, 13, 6), (29.4, 13.5, 10.4), ST), B((27, 12.2, 3.8), (29.6, 14.4, 5.8), ST), B((27.6, 12.2, 3), (29, 13.3, 3.8), ST),   # the hound
            [B((x, 14.4, 4.8), (x + 0.7, 15.1, 5.6), ST) for x in (27.1, 28.8)], B((27.8, 11, 10.8), (28.6, 11.8, 12.4), ST), B((27, 10.6, 3.6), (29.6, 11.4, 5.4), ST)]
    block("tomb_effigy", "Tomb with Effigy", cells(flat(tomb), 2, 0), "long", shape=(0, 0, 2, 16, 11, 14))

    # ---- the memorials on the wall: an ivory tablet under a gable, a black slab with gilt letters between pilasters,
    # a lozenge of black and crimson hung over a small tablet
    tab_a = [B((3, 3, 15.2), (13, 12, 16), {"*": ST, "north": "cath_inscr"}, uv={"north": (1, 1, 15, 15)}), B((2.2, 2.2, 15), (13.8, 3, 16), DK), B((2.2, 12, 15), (13.8, 12.8, 16), DK),
             B((2.2, 3, 15), (3, 12, 16), DK), B((13, 3, 15), (13.8, 12, 16), DK), K.gable(2.6, 13.4, 12.8, 2.6, 15.2, 16, ST, rows=3),
             B((5, 0.8, 15.2), (11, 2.2, 16), ST), B((6.4, 0, 15.4), (9.6, 0.8, 16), ST), bit((7.4, 13.2, 15.05), (8.6, 14.4, 15.2), 0, faces=("north",))]
    tab_b = [B((3.4, 2.6, 15.3), (12.6, 12.6, 16), {"*": DK, "north": "cath_inscr_dark"}, uv={"north": (1, 1, 15, 15)}),
             B((2, 2, 14.8), (3.4, 12.6, 16), ST), B((12.6, 2, 14.8), (14, 12.6, 16), ST), B((1.6, 12.6, 14.6), (14.4, 13.8, 16), ST), B((1.6, 1, 14.6), (14.4, 2, 16), ST),
             B((2.4, 13.8, 15), (13.6, 14.4, 16), DK), lathe(8, 15.4, [(14.4, 14.8, 0.9), (14.8, 15.6, 0.5), (15.6, 16.6, 1)], ST), B((6, 0, 15.2), (10, 1, 16), ST)]
    tab_c = [[B((8 - w, 9.5 + s * (y + 0.5) - 0.5, 15.3), (8 + w, 10.5 + s * (y + 0.5) - 0.5, 16), SA) for s in (1, -1) for y, w in enumerate((5, 4, 3, 2, 1))],          # a lozenge: black,
             [B((8 - w, 9.5 + s * (y + 0.5) - 0.5, 15.15), (8 + w, 10.5 + s * (y + 0.5) - 0.5, 15.3), CR) for s in (1, -1) for y, w in enumerate((3, 2, 1))],                # crimson in it,
             bit((7, 9, 15), (9, 11, 15.15), 3, faces=("north", "up", "down", "west", "east")), bit((7.5, 9.5, 14.95), (8.5, 10.5, 15), 0, faces=("north",)),             # an ivory boss
             B((7.4, 14.5, 15.3), (8.6, 15.6, 16), IR),
             B((4, 0.6, 15.4), (12, 3.6, 16), {"*": ST, "north": "cath_inscr"}, uv={"north": (2, 3, 14, 9)}), B((3.6, 0, 15.2), (12.4, 0.6, 16), DK)]
    block("memorial", "Memorial Tablet", [tab_a, tab_b, tab_c], "variants", True, shape=(2, 0, 14.5, 14, 16, 16), collide=False)

    # ---- the ledgers: grave slabs in the floor: black with gilt letters, ivory, and an old one worn by feet
    def ledger(tex, rim):
        return [B((0.4, 0, 0.4), (15.6, 0.6, 15.6), {"*": rim, "up": tex}, uv={"up": (0, 0, 16, 16)})]
    block("ledger", "Ledger Slab", [ledger("cath_inscr_dark", DK), ledger("cath_inscr", ST), ledger("cath_inscr_old", "cath_weathered")], "variants", shape=(0, 0, 0, 16, 1, 16))

    # ---- the grille: a chapel's screen of wrought iron two cells high, bars with spear heads between rails, short dog
    # bars at its foot; and a gate leaf of the same in a heavier frame with a lock
    def grille(gate):
        els = [[B((x, 0, 7.7), (x + 0.6, 28.6, 8.3), IR) for x in (0.7, 2.7, 4.7, 6.7, 8.7, 10.7, 12.7, 14.7)],
               [[sq(28.6, 29.4, 0.6, IR, x, 8), sq(29.4, 30.8, 0.45, IR, x, 8), sq(30.8, 31.8, 0.2, IR, x, 8)] for x in (1, 3, 5, 7, 9, 11, 13, 15)],
               [[B((x, 2, 7.8), (x + 0.4, 8, 8.2), IR), sq(8, 9, 0.4, IR, x + 0.2, 8)] for x in (1.8, 3.8, 5.8, 7.8, 9.8, 11.8, 13.8)],
               [K.cut((0, y, 7.5), (16, y + 1, 8.5), IR) for y in (1, 15.5, 26.6)], [bit((x, 15.3, 7.35), (x + 1, 16.7, 8.65), 0) for x in (2.5, 6.5, 10.5)],
               [B((x, 21, 7.6), (x + 2.6, 21.5, 8.4), IR) for x in (0.7, 4.7, 8.7, 12.7)], [B((x, 22.6, 7.6), (x + 1.4, 23.1, 8.4), IR) for x in (2.7, 6.7, 10.7)]]
        if gate:
            els += [K.cut((0, 0, 7.2), (1.2, 32, 8.8), IR), K.cut((14.8, 0, 7.2), (16, 30, 8.8), IR), B((11.4, 11, 7.1), (14.8, 16, 8.9), IR), bit((12.6, 12.4, 6.95), (13.4, 13.8, 7.1), 4, faces=("north",)),
                    B((12.2, 14.2, 6.6), (14, 14.8, 7.1), IR), [B((0, y, 6.9), (2.4, y + 1.6, 9.1), IR) for y in (4, 24)],
                    [B((8 - w, 29.4 + i * 0.7, 7.5), (8 + w, 30.1 + i * 0.7, 8.5), IR) for i, w in enumerate((6.8, 5, 3))], K.finial(8, 31.5, 8, GO, 0.3)]
        return cells(flat(els), 2)
    block("grille", "Chapel Grille", grille(False) + grille(True), "quad", shape=(0, 0, 7, 16, 16, 9))
    GR = PRE + "grille"
    GROUPS["grille"] = [(GR, x, y, 0, y + (2 if x == 1 else 0), 0) for x in range(3) for y in range(2)]


def _sacristy(K):
    B, block, bit, sq, rnd, lathe, turn, F = K.B, K.block, K.bit, K.sq, K.rnd, K.lathe, K.turn, K.F
    OH, OV, WH, WV, ST, DK, CR, CRD, SA, LI, GO, IR, WX, CV, CVS = K.OH, K.OV, K.WH, K.WV, K.ST, K.DK, K.CR, K.CRD, K.SA, K.LI, K.GO, K.IR, K.WX, K.CV, K.CVS
    BT, QT, P, QTS = K.BT, K.QT, K.P, K.QTS

    # ---- the vestment press: a tall cupboard of black oak on a row of drawers, its left leaf shut, its right half open
    # shelves of folded vestments, crimson and ivory
    door = {"*": OH, "north": CV, "south": CV}

    def folded(y, cloths):
        out = []
        for i, m in enumerate(cloths):
            x0, z0 = 8.8 + 0.3 * (i % 2), 6 + 0.4 * (i % 2)
            out.append(B((x0, y + 1.3 * i, z0), (14.1 - 0.3 * (i % 2), y + 1.3 * i + 1.2, 13.4), m))
            if m != LI:
                out.append(bit((x0 + 0.8, y + 1.3 * i + 0.35, z0 - 0.05), (13.3 - 0.3 * (i % 2), y + 1.3 * i + 0.85, z0), 0, faces=("north",)))   # its orphrey's edge
        return out
    press = [B((0, 0, 4), (16, 1.6, 16), OH), K.cut((0.4, 1.6, 5), (1.6, 28, 16), {"*": OV, "west": CV}), K.cut((14.4, 1.6, 5), (15.6, 28, 16), {"*": OV, "east": CV}),
             K.cut((1.6, 1.6, 15), (14.4, 28, 16), OH), B((0.4, 1.6, 4.6), (15.6, 7, 5.4), OH), B((0.4, 7, 4.4), (15.6, 8, 16), WH),
             [[B((x, 2.4, 4.4), (x + 6.2, 6.2, 4.6), WH), bit((x + 2.6, 3.8, 4.1), (x + 3.6, 4.6, 4.4), 1)] for x in (1.4, 8.4)],
             K.cut((0.4, 8, 4.6), (7.6, 28, 5.4), door), K.cut((7.6, 8, 4.5), (8.4, 28, 16), OV), bit((6.2, 17, 4.3), (7, 19, 4.6), 1),
             [B((0.4, y, 4.45), (3.4, y + 0.8, 4.6), IR, faces=("north", "up", "down", "east")) for y in (11, 24)],
             K.P((8.4, 8, 14.9), (14.4, 28, 14.9), "soot", faces=("north",)), [B((8.4, y, 5), (14.4, y + 0.7, 15), WH) for y in (13.8, 20.3)],
             folded(8, (CR, LI, "cath_brocade", LI)), folded(14.5, (LI, CR, LI, CRD)), folded(21, ("cath_brocade", LI, CR, SA)),
             K.cut((0, 28, 3.6), (16, 29.4, 16), OH), B((0, 29.4, 4), (16, 30.2, 16), WH), B((0.6, 30.2, 4.2), (15.4, 32, 5), QT)]
    block("vestment_press", "Vestment Press", K.tall(press), "tall", shape=(0, 0, 4, 16, 16, 16))

    # ---- the vestment stand: the archbishop's cope on its stand, crimson with gold orphreys down its open front, its
    # hood on the back, the mitre on the post above it
    cope = [B((2.6, 0, 7), (13.4, 1.4, 9.4), OH), B((6.8, 0, 2.6), (9.2, 1.4, 13.4), OH), B((7.3, 1.4, 7.5), (8.7, 27.4, 8.9), OV), B((2.4, 24.6, 7.5), (13.6, 25.8, 8.9), OV),
            K.folds(1.6, 14.4, 4.4, 25.8, 9.2, "cath_brocade", CRD, n=8, deep=0.5, thick=0.7, drop=0.5),                                # the back
            B((1.2, 5, 6.2), (2, 25.8, 9.8), CR), B((14, 5, 6.2), (14.8, 25.8, 9.8), CR),
            K.folds(1.6, 5.6, 4.6, 25.8, 5.8, CR, CRD, n=3, deep=0.4, thick=0.7, drop=0.4), K.folds(10.4, 14.4, 4.6, 25.8, 5.8, CR, CRD, n=3, deep=0.4, thick=0.7, drop=0.4),
            B((5.4, 4.4, 5.6), (6.8, 25.8, 6.4), "cath_orphrey"), B((9.2, 4.4, 5.6), (10.6, 25.8, 6.4), "cath_orphrey"),
            B((1.4, 25.8, 5.8), (14.6, 26.8, 10), CR), B((6.4, 22, 5.3), (9.6, 23.6, 5.8), GO), bit((7.5, 22.3, 5.2), (8.5, 23.3, 5.3), 2, faces=("north",)),   # the morse
            [B((8 - w, 23.6 - i * 1.4, 9.9), (8 + w, 25 - i * 1.4, 10.5), "cath_orphrey") for i, w in enumerate((3.6, 3, 2.2, 1.2))],          # the hood
            bit((7.5, 17.4, 10.2), (8.5, 19.4, 10.7), 0),
            B((6, 27.4, 6.6), (10, 30, 9.8), LI), B((6, 27.4, 6.5), (10, 28.2, 9.9), "cath_orphrey"), B((7.4, 28.2, 6.5), (8.6, 31, 6.6), "cath_orphrey", faces=("north",)),
            [B((8 - w, 30 + i * 0.7, z), (8 + w, 30.7 + i * 0.7, z + 0.9), LI) for z in (6.6, 8.9) for i, w in enumerate((1.6, 1, 0.4))],     # the mitre's two horns
            [B((x, 22, 9.9), (x + 0.9, 27.4, 10.2), LI) for x in (6.2, 8.9)]]
    block("vestment_stand", "Vestment Stand", K.tall(cope), "tall", shape=(2, 0, 5, 14, 16, 11))

    # ---- the chalice cupboard: a strong aumbry bound in iron below; above it, behind a grille leaf swung open, the
    # plate on crimson: chalices, patens, a pyx, a pair of candlesticks
    def cup(x, y, z, s=1.0):
        return lathe(x, z, [(0, 0.5 * s, 1.4 * s), (0.5 * s, 1.8 * s, 0.5 * s), (1.8 * s, 2.5 * s, 0.9 * s), (2.5 * s, 3 * s, 0.5 * s), (3 * s, 4.6 * s, 1.3 * s)], GO, y=y, square=True)
    aumbry = [B((0, 0, 5), (16, 1.4, 16), OH), K.cut((0.4, 1.4, 6), (15.6, 15, 16), OH), B((0.4, 1.4, 5.6), (15.6, 15, 6), {"*": OH, "north": CV}), B((7.6, 1.4, 5.4), (8.4, 15, 6), OV),
              [B((0.4, y, 5.3), (15.6, y + 1, 5.6), IR, faces=("north", "up", "down")) for y in (3, 12)], [bit((x, y + 0.2, 5.2), (x + 0.6, y + 0.8, 5.3), 0, faces=("north",)) for y in (3, 12) for x in (1.6, 5, 10.4, 13.8)],
              B((6.6, 6.6, 5.1), (9.4, 9.4, 5.6), IR), bit((7.6, 7.2, 5), (8.4, 8.4, 5.1), 4, faces=("north",)),
              B((0, 15, 4.6), (16, 16.4, 16), WH),
              K.cut((0.4, 16.4, 6), (1.6, 29, 16), OV), K.cut((14.4, 16.4, 6), (15.6, 29, 16), OV), K.cut((1.6, 16.4, 15), (14.4, 29, 16), OH),
              K.P((1.6, 16.4, 14.9), (14.4, 29, 14.9), "cath_crimson_d", faces=("north",)), B((1.6, 22.4, 8), (14.4, 23.2, 15), OH),
              cup(4, 16.4, 10, 1.1), cup(8.4, 16.4, 11.4, 0.9), B((10.6, 16.4, 9), (13.4, 18.4, 11.8), GO), K.finial(12, 18.4, 10.4, GO, 0.6),                 # the pyx
              B((5.4, 16.4, 13.6), (9.4, 20.4, 14.2), GO), bit((6.6, 17.6, 13.5), (8.2, 19.2, 13.6), 2, faces=("north",)),                                    # a paten stood up
              cup(3.6, 23.2, 11, 0.9), [lathe(x, 11, [(23.2, 23.8, 1.3), (23.8, 26.6, 0.5), (26.6, 27.2, 1.1)], GO, square=True) for x in (8.4, 12)],
              sq(23.2, 25, 0.9, BT, 6, 13, uv=K.pat(12)), sq(25, 25.8, 0.4, BT, 6, 13, uv=K.pat(12)),
              turn([K.cut((1.6, 16.4, 5.9), (8, 29, 6.1), "cath_grille"), K.cut((1.6, 16.4, 5.7), (2.2, 29, 6.3), IR), K.cut((7.4, 16.4, 5.7), (8, 29, 6.3), IR),
                    B((1.6, 16.4, 5.7), (8, 17, 6.3), IR), K.cut((1.6, 28.4, 5.7), (8, 29, 6.3), IR)], "y", 45, (1.6, 16.4, 6)),
              K.cut((0, 29, 4.8), (16, 30.4, 16), OH), B((0, 30.4, 5.2), (16, 31.2, 16), WH), [K.finial(x, 31.2, 6, OV, 0.26) for x in (1, 15)]]
    block("chalice_cupboard", "Chalice Cupboard", K.tall(aumbry), "tall", shape=(0, 0, 5, 16, 16, 16))

    # ---- the tables: a heavy black oak board on turned legs. In the sacristy it is the vesting table (stoles folded, the
    # register, the candle box); in the refectory it is laid for the brothers' plain meal.
    def bowl(x, z, y=14):
        return [rnd(y, y + 1.2, 1.9, K.WH, x, z), sq(y + 1.2, y + 1.22, 1.2, BT, x, z, faces=("up",), uv=K.pat(5))]

    def mug(x, z, y=14):
        return [sq(y, y + 2.2, 0.9, BT, x, z, uv=K.pat(12)), B((x + 0.9, y + 0.5, z - 0.3), (x + 1.5, y + 1.8, z + 0.3), BT, uv=K.pat(12))]

    def loaf(x, z, y=14):
        return [B((x - 2.4, y, z - 1.8), (x + 2.4, y + 0.4, z + 1.8), K.WH), B((x - 1.6, y + 0.4, z - 1.2), (x + 1, y + 1.8, z + 1.2), BT, uv=K.pat(5)), bit((x + 1.2, y + 0.4, z - 0.9), (x + 1.9, y + 1.5, z + 0.9), 6)]

    def table(kits):
        def fn(left, right):
            els = [B((0, 12.4, 1.6), (16, 14, 14.4), WH), B((0, 10.6, 2.8), (16, 12.4, 3.8), OH), B((0, 10.6, 12.2), (16, 12.4, 13.2), OH), B((0, 3, 7.4), (16, 4.2, 8.6), OH)]
            for on, x in ((left, 2.2), (right, 13.8)):
                if on:
                    els += [[lathe(x, z, [(0, 1.2, 1.4), (1.2, 3, 0.9), (3, 4.4, 1.4), (4.4, 9, 1), (9, 10.6, 1.4)], OV, square=True) for z in (3.6, 12.4)],
                            B((x - 0.6, 3, 5), (x + 0.6, 4.4, 11), OH), B((x - 1.6, 10.6, 2.4), (x + 1.6, 12.4, 13.6), OH)]
            return els + kits[(left, right)]
        return fn
    vest = {(True, True): [B((2, 14, 3.4), (7, 14.6, 8), CR), B((2.2, 14.6, 3.6), (6.8, 15.2, 7.8), "cath_brocade"), B((2.4, 15.2, 4), (6.6, 15.7, 7.4), LI), B((3, 14, 8), (3.8, 14.3, 10), "cath_orphrey"),
                           K.book(8.6, 4, 14, 9, 14, CRD, open_=True), sq(14, 15.4, 0.9, IR, 12.6, 11.4), bit((12.3, 15.4, 11.1), (12.9, 15.5, 11.7), 9, faces=("up",))],
            (True, False): [[B((3 + i * 0.3, 14 + i * 0.7, 3.4 + i * 0.2), (10 - i * 0.3, 14.7 + i * 0.7, 9 - i * 0.2), (LI, CR, "cath_brocade", SA, LI)[i]) for i in range(5)],
                            B((11, 14, 9.4), (15, 14.5, 13), LI), B((11.4, 14.5, 9.8), (14.6, 15, 12.6), LI)],
            (False, False): [K.book(3, 3.6, 11, 9.4, 14, K.SA, open_=True), sq(14, 15.4, 0.9, IR, 13, 5.4), turn([bit((12.8, 15.4, 5.2), (13.2, 19.6, 5.6), 3)], "z", -22.5, (13, 15.4, 5.4)),
                             lathe(5, 11.6, [(14, 15.6, 1.3), (15.6, 16.2, 0.8), (16.2, 18, 0.35)], GO), B((9, 14, 10.6), (13.6, 14.2, 12.6), IR), B((13.6, 14, 11), (15, 15, 12.2), IR)],   # the snuffer
            (False, True): [B((2, 14, 3.6), (10, 16.4, 8), OH), [B((2.6 + i * 1.2, 16, 4), (3.5 + i * 1.2, 16.9, 7.6), K.WX) for i in range(6)], B((1.8, 14, 3.4), (10.2, 14.6, 8.2), IR),
                            lathe(12.6, 11, [(14, 14.6, 1.4), (14.6, 17.6, 0.5), (17.6, 18.2, 1.2)], GO, square=True), lathe(9.4, 11.4, [(14, 14.6, 1.4), (14.6, 17.6, 0.5), (17.6, 18.2, 1.2)], GO, square=True)]}
    meal = {(True, True): [bowl(4.6, 5.4), bowl(10.6, 10.6), mug(8, 4.6), loaf(5.4, 10.8)],
            (True, False): [bowl(5, 10.6), mug(8.6, 10), loaf(10, 5.2)],
            (False, False): [bowl(4, 5.2), bowl(12, 10.8), mug(7, 11), [sq(14 + a, 14 + b, r, BT, 9.6, 6, uv=K.pat(11)) for a, b, r in ((0, 2.6, 1.6), (2.6, 3.8, 0.9), (3.8, 4.2, 1.2))]],
            (False, True): [bowl(11, 5.4), mug(7.4, 5), mug(5, 10.4), loaf(10, 10.8)]}
    block("table", "Vesting Table", K.run(table(vest)), "run", shape=(0, 0, 1.5, 16, 14, 14.5))
    block("refectory_table", "Refectory Table", K.run(table(meal)), "run", shape=(0, 0, 1.5, 16, 14, 14.5))

    # ---- the bench: a black oak plank worn pale on slab ends, a stretcher wedged through them
    def bench(left, right):
        els = [B((0, 7, 4.6), (16, 8.6, 11.4), WH), B((0, 3, 7.4), (16, 4.4, 8.6), OH)]
        for on, x in ((left, 1.4), (right, 12.8)):
            if on:
                w = x - 0.9 if x < 8 else x + 1.8
                els += [B((x, 0, 5), (x + 1.8, 7, 6.8), OV), B((x, 0, 9.2), (x + 1.8, 7, 11), OV), B((x, 2.6, 6.8), (x + 1.8, 7, 9.2), OV), B((w, 2.6, 7.6), (w + 0.9, 4.8, 8.4), WH)]
        return els
    block("bench", "Bench", K.run(bench), "run", shape=(0, 0, 4.5, 16, 8.6, 11.5))

    # ---- the cloister bench: a slab of ivory stone on carved blocks along the cloister wall
    def stone_bench(left, right):
        els = [B((0, 6, 4), (16, 8, 13), ST), B((0, 5.4, 4.6), (16, 6, 12.4), DK)]
        for x in ((1.4,) if left else ()) + ((11.6,) if right else ()) + (() if left or right else (6.5,)):
            els += [B((x, 0, 5), (x + 3, 1.2, 12), DK), B((x + 0.3, 1.2, 5.4), (x + 2.7, 5.4, 11.6), {"*": ST, "west": CVS, "east": CVS})]
        return els
    block("cloister_bench", "Cloister Bench", K.run(stone_bench), "run", shape=(0, 0, 4, 16, 8, 13))

    # ---- the reading desk: the chained library's desk: two great books on its slope, each on a chain to the iron rod
    # along its foot, more lying on the shelf under it
    read = [[B((x, 0, 3), (x + 1.4, 13, 13), {"*": OV, "west": CV, "east": CV}) for x in (0.6, 14)], [B((x - 0.2, 0, 2.6), (x + 1.6, 1.2, 13.4), OH) for x in (0.6, 14)],
            B((2, 5, 4), (14, 6, 12.6), OH), B((2.4, 6, 4.6), (9, 9, 12), "cath_flatbooks"), B((10, 6, 5), (13.6, 8, 11.6), "cath_flatbooks"), B((2, 1.6, 12), (14, 12, 13), OH),
            turn([B((0.2, 13, 1.6), (15.8, 14.2, 13.4), WH), B((0.2, 14.2, 12.6), (15.8, 15, 13.4), OH), K.book(1.4, 5, 7.4, 12.4, 14.2, CRD, open_=True), K.book(8.8, 5.6, 14.4, 12.4, 14.2, K.SA, 1.4)],
                 "x", 22.5, (8, 13, 7.5)),
            B((0.6, 9.4, 1.8), (15.4, 10, 2.4), IR), [B((x, 2, 1.9), (x + 0.4, 9.4, 2.3), "cath_chain", uv={f: (6, 0, 10, 16) for f in SIDES}) for x in (4.2, 11.4)]]
    block("reading_desk", "Chained Book Desk", [read], shape=(0, 0, 2, 16, 15, 14))

    # ---- the scriptorium desk: a steep writing slope on a carved pedestal, a sheet half written, the exemplar open on
    # the shelf above it, horns of black and red ink, quills, a knife, a candle
    scr = [B((2, 0, 4), (14, 1.4, 14), OH), B((3.4, 1.4, 5.4), (12.6, 10, 13), {"*": OH, "north": CV, "west": CV, "east": CV}), B((2, 10, 3.6), (14, 11, 14), WH),
           turn([B((1, 11, 1), (15, 12, 10.4), WH), B((1, 12, 1), (15, 12.8, 1.8), OH),
                 K.P((3.4, 12.02, 2.6), (10.6, 12.02, 9.6), "cath_page", faces=("up",), uv={"up": (0, 0, 8, 16)}), B((3.2, 12, 2.4), (10.8, 12.01, 9.8), LI, faces=("up",)),
                 bit((11.6, 12, 3), (13, 12.5, 5), 1), B((11.6, 12, 6), (12, 12.2, 9), "cath_iron")], "x", -22.5, (8, 11, 6)),
           B((1, 11, 11), (15, 12, 15.4), OH), B((1.4, 12, 13.4), (14.6, 19, 15), OH), B((1, 19, 11.4), (15, 20, 15.4), WH),                    # the shelf over the slope
           turn([B((3, 20, 12), (11, 20.5, 15), OH), K.book(3.4, 12.2, 10.6, 14.8, 20.5, CRD, open_=True)], "x", -22.5, (7, 20, 13.5)),
           [[sq(12, 14, 0.8, BT, x, 12.2, uv=K.pat(c)), sq(14, 14.02, 0.5, BT, x, 12.2, faces=("up",), uv=K.pat(i))] for x, c, i in ((3, 4, 9), (5.2, 4, 2))],   # the ink horns
           turn([bit((7.8, 12, 12), (8.2, 17.4, 12.4), 3), bit((7.4, 14.6, 12.1), (8.6, 17, 12.3), 3)], "z", 22.5, (8, 12, 12.2)),                # a quill
           lathe(13, 13, [(20, 20.6, 1.3), (20.6, 21.6, 0.5), (21.6, 22.2, 1.1)], IR, square=True), K.candle(13, 22.2, 13, 3, 1)]
    block("scriptorium_desk", "Scriptorium Desk", [scr], shape=(1, 0, 1, 15, 16, 15.5), light=8)

    # ---- the book press: the armarium, four open shelves of great books, lying and standing, an iron bar before each
    arm = [B((0, 0, 5), (16, 1.6, 16), OH), K.cut((0.4, 1.6, 6), (1.6, 28.6, 16), {"*": OV, "west": CV}), K.cut((14.4, 1.6, 6), (15.6, 28.6, 16), {"*": OV, "east": CV}),
           K.cut((1.6, 1.6, 15), (14.4, 28.6, 16), OH), [B((1.6, y, 6.4), (14.4, y + 0.9, 15), WH) for y in (1.6, 8.4, 15.2, 22)],
           B((2, 2.5, 7), (9, 6.5, 14.6), "cath_flatbooks"), B((9.6, 2.5, 7.4), (14, 5.5, 14.6), "cath_flatbooks"), B((2.4, 9.3, 7), (13.6, 13.3, 14.6), "cath_flatbooks"),
           B((1.8, 16.1, 7.4), (11, 21.4, 14.6), {"*": OH, "north": "cath_spines", "up": LI}), turn(B((11.4, 16.1, 7.6), (13, 21, 14.4), CRD), "z", 22.5, (11.4, 16.1, 11)),
           B((1.8, 22.9, 7.4), (8, 27.6, 14.6), {"*": OH, "north": "cath_spines", "up": LI}), B((9, 22.9, 7.6), (14, 24.9, 14.4), "cath_flatbooks"),
           [K.cut((x, 1.6, 5.4), (x + 1.4, 28.6, 6.2), OV) for x in (0.2, 14.4)], [B((1.6, y, 6), (14.4, y + 0.5, 6.4), IR) for y in (4.4, 11.2, 18, 24.8)],   # a bar keeps each shelf's books in
           K.cut((0, 28.6, 4.6), (16, 30, 16), OH), B((0, 30, 5), (16, 30.8, 16), WH), B((0.6, 30.8, 5.2), (15.4, 32, 6), QT)]
    block("book_press", "Book Press", K.tall(arm), "tall", shape=(0, 0, 5, 16, 16, 16))

    # ---- the lavabo: a basin of ivory stone in a niche for the washing of hands, a bronze cistern with a tap over it, a
    # towel on a rail
    lav = [B((1, 0, 14.6), (15, 16, 16), ST), B((2, 4.6, 9), (14, 8, 14.6), {"*": ST, "north": CVS}),
           B((2.8, 8, 9.8), (13.2, 8.02, 14), "cath_water", faces=("up",)),
           B((2, 8, 9), (14, 8.7, 9.8), ST), B((2, 8, 9.8), (2.8, 8.7, 14.6), ST), B((13.2, 8, 9.8), (14, 8.7, 14.6), ST),
           B((4, 2.6, 10.6), (12, 4.6, 14.6), ST), B((6, 0.8, 12.4), (10, 2.6, 14.6), ST),
           B((1, 8.7, 13.4), (2.4, 16, 14.6), DK), B((13.6, 8.7, 13.4), (15, 16, 14.6), DK), K.arch(2.4, 13.6, 12.4, 16, 13.4, 14.6, ST, rows=4),
           B((6, 10.4, 12), (10, 14.4, 14.6), K.BZ), B((5.6, 14.4, 11.6), (10.4, 15, 14.6), K.BZ), B((7.6, 10.8, 11), (8.4, 11.6, 12), K.BZ), B((7.6, 9.8, 10.8), (8.4, 10.8, 11.4), K.BZ),
           B((10.8, 11.6, 12.6), (13.4, 12.1, 13), IR), B((11.2, 8.9, 12.4), (13, 12.1, 12.6), LI), B((11.2, 9.6, 13), (13, 12.1, 13.2), LI)]
    block("lavabo", "Lavabo", [lav], wall=True, shape=(1, 0, 9, 15, 16, 16), collide=False)

    # ---- the crypt's sarcophagus: a plain chest of ivory stone under a coped lid of black, a line of letters on its side
    sarc = [K.cut((0.5, 0, 2.5), (31.5, 1.6, 13.5), DK), K.cut((1.5, 1.6, 3.5), (30.5, 9, 12.5), ST), K.cut((1.5, 6.4, 3.4), (30.5, 7.2, 12.6), DK),
            P((3, 2.6, 3.45), (13, 5.6, 3.45), "cath_inscr", faces=("north",), uv={"north": (2, 3, 14, 9)}),
            K.cut((1, 9, 3), (31, 10.4, 13), DK), K.cut((2, 10.4, 4.2), (30, 11.6, 11.8), DK), K.cut((3.2, 11.6, 5.6), (28.8, 12.6, 10.4), DK), K.cut((4.4, 12.6, 7.2), (27.6, 13.2, 8.8), ST)]
    block("sarcophagus", "Crypt Sarcophagus", cells(flat(sarc), 2, 0), "long", shape=(0, 0, 2.5, 16, 12, 13.5))

    # ---- the bone niche: a niche in the crypt wall under a low arch, stacked with skulls, or with long bones and a
    # skull or two on them
    def skull(x, y, z):
        return [B((x, y, z), (x + 4, y + 4, z + 3.6), {"*": BT, "north": "cath_skull"}, uv={"north": (0, 0, 8, 8)} | {f: K.pat(8)[f] for f in UD + ("south", "west", "east")})]
    frame = [B((0, 0, 15), (16, 16, 16), DK), B((0, 0, 11), (2, 16, 15), ST), B((14, 0, 11), (16, 16, 15), ST), B((0, 0, 10.6), (16, 2, 15), ST),
             K.arch(2, 14, 10.5, 15, 11, 12.4, ST, rows=5, top=1), B((2, 15, 12.4), (14, 16, 15), ST)]
    skulls = frame + [P((2, 2, 14.2), (14, 15, 14.2), "cath_skull", faces=("north",), uv={"north": (0, 0, 12, 13)}),
                      skull(2.4, 2, 11.4), skull(6.6, 2, 11.8), skull(10.4, 2, 11.2), skull(4.4, 6, 12), skull(8.6, 6, 11.6)]
    bones = frame + [B((2, 2, 12.2), (14, 9, 15), "cath_bones"), B((2.6, 9, 12.6), (8, 10.4, 15), "cath_bones"), skull(9.4, 9, 11.8), skull(3.4, 10.4, 12.2)]
    block("bone_niche", "Bone Niche", [skulls, bones], "variants", True, shape=(0, 0, 10.5, 16, 16, 16), collide=False)

    # ---- the crypt lamp: a small iron cresset on a bracket in the wall, the stone black with its smoke
    lampc = [B((7.4, 6.6, 10), (8.6, 7.6, 16), IR), B((7.5, 3, 14.8), (8.5, 6.6, 15.8), IR), B((7.5, 3.6, 12), (8.5, 4.6, 15), IR, rot=("x", 45, (8, 4.1, 15))),
             lathe(8, 9.6, [(7.6, 8.4, 1), (8.4, 9.6, 1.9), (9.6, 11.4, 2.7)], IR), K.ring(11.4, 12, 2.9, 0.6, IR, cx=8, cz=9.6),
             K.glow((6.2, 11.2, 7.8), (9.8, 11.7, 11.4), BT, uv=K.pat(14)), F.cross((8, 11.4, 9.6), 3.2, 4.2, "flame"),
             P((5.4, 11, 15.95), (10.6, 16, 15.95), "soot", faces=("north",)), B((6, 6, 15.4), (10, 8.4, 16), IR)]
    block("crypt_lamp", "Crypt Lamp", [lampc], wall=True, shape=(5, 3, 7, 11, 16, 16), light=10, collide=False)


def _belfry(K):
    B, block, bit, sq, rnd, lathe, turn, F = K.B, K.block, K.bit, K.sq, K.rnd, K.lathe, K.turn, K.F
    OH, OV, WH, WV, ST, DK, CR, CRD, SA, LI, GO, IR, WX, CV, CVS = K.OH, K.OV, K.WH, K.WV, K.ST, K.DK, K.CR, K.CRD, K.SA, K.LI, K.GO, K.IR, K.WX, K.CV, K.CVS
    BT, P, BZ = K.BT, K.P, K.BZ

    # ---- the great bell: two cells every way and one block, its cell the lower north-west corner of the eight. It hangs
    # from an oak headstock that lies east-west, strapped to it with iron; a gudgeon at each end rests on the frame.
    def r(y0, y1, rad, m=BZ, **kw):
        return rnd(y0, y1, rad, m, 16, 16, **kw)
    bell = [r(2, 3.2, 13.2), r(3.2, 4.4, 12.6), r(4.4, 6, 11.6), r(6, 8, 10.6), r(8, 11, 9.8), r(11, 15, 9.2), r(15, 18, 8.8), r(18, 20, 8.2), r(20, 21.6, 7), r(21.6, 22.8, 5.4), r(22.8, 23.6, 3.6),
            r(4.8, 5.4, 12.3, "cath_gold"), r(12.4, 13, 9.7, "cath_gold"), r(17, 17.6, 9.3, "cath_gold"),                       # the moulding wires
            [B((x, 14, 6.5), (x + 1.2, 15.6, 6.8), "cath_gold", faces=("north", "west", "east", "up", "down")) for x in (11, 13, 15, 17, 19.8)],   # the founder's line of letters
            r(2, 2.02, 11.4, "soot", faces=("down",)), B((15.3, 1.4, 15.3), (16.7, 12, 16.7), IR), sq(0, 3, 1.8, IR, 16, 16),          # the clapper
            [B((x, 23.6, 14), (x + 1.4, 25.4, 18), BZ) for x in (12.6, 15.3, 18)],                                                    # the canons
            B((3, 25.4, 12.6), (29, 30.6, 19.4), {"*": OH, "west": WV, "east": WV}), B((6, 30.6, 13.6), (26, 31.8, 18.4), OH),
            [B((x, 23.2, 12.3), (x + 1.4, 32, 19.7), IR) for x in (11.4, 19.2)], [B((x, 25, 12.4), (x + 1.2, 30.8, 19.6), IR) for x in (4, 26.8)],
            [bit((x + 0.3, y, 12.2), (x + 1.1, y + 0.8, 12.3), 0, faces=("north",)) for x in (11.4, 19.2) for y in (26.6, 29)],
            B((-8, 27, 15.2), (3, 28.6, 16.8), IR), B((29, 27, 15.2), (32, 28.6, 16.8), IR), B((-7.6, 25, 14), (-2.4, 27, 18), IR)]      # the gudgeons, the west one's brass
    block("great_bell", "Great Bell", [bell], "bell", shape=(0, 0, 0, 16, 16, 16))

    # ---- the bell frame: heavy black oak a half block thick: a chamfered post strapped with iron, the stub of a brace pegged
    # to it each side; a post head with a brace each way; a beam east-west
    post = [B((4.8, 0, 4), (11.2, 16, 12), OV), B((4, 0, 4.8), (12, 16, 11.2), OV), B((3.8, 10, 4.6), (12.2, 11.6, 11.4), IR), B((4.6, 10, 3.8), (11.4, 11.6, 12.2), IR),
            [bit((x, 10.4, 3.7), (x + 0.8, 11.2, 3.8), 12, faces=("north",)) for x in (5.6, 9.6)]]
    shores = [B((3.4, 3.4, 6.8), (5.6, 9, 9.2), OV, rot=("z", -45, (4.5, 9, 8))), B((10.4, 3.4, 6.8), (12.6, 9, 9.2), OV, rot=("z", 45, (11.5, 9, 8))),   # the stubs of its braces
              [bit((x, 7.6, 6.7), (x + 0.8, 8.4, 6.8), 5, faces=("north",)) for x in (3.4, 11.8)]]
    head = post + [B((3, 2, 6), (6, 20, 10), OV, rot=("z", 45, (4.5, 2, 8))), B((10, 2, 6), (13, 20, 10), OV, rot=("z", -45, (11.5, 2, 8))), B((3.4, 14.6, 3.4), (12.6, 16, 12.6), WH)]
    beam = [B((0, 4, 4), (16, 12, 12), OH), [B((x, 3.8, 3.8), (x + 1.4, 12.2, 12.2), IR) for x in (3, 11.6)], [bit((x + 0.3, 7.5, 3.7), (x + 1.1, 8.5, 3.8), 0, faces=("north",)) for x in (3, 11.6)]]
    block("bell_frame", "Bell Frame", [post + shores, head, beam], "variants", shape=(4, 0, 4, 12, 16, 12))

    # ---- the bell wheel: the great wheel the rope runs on, on the east end of the headstock: it stands in the cell
    # two east of the bell's and one up, its hub 12 up and at the cell's south face (the bell's own axle line)
    def about(els, a):
        return turn(els, "x", a, (8, 12, 16))
    rim, cross = [B((7, 24.6, 10.3), (9, 26.2, 21.7), WH), B((7, -2.2, 10.3), (9, -0.6, 21.7), WH)], [B((7.4, -1, 15.4), (8.6, 25, 16.6), OV)]
    wheel = [rim, B((7, 6.3, 1.8), (9, 17.7, 3.4), WH), B((7, 6.3, 28.6), (9, 17.7, 30.2), WH), about(copy.deepcopy(rim), 45), about(copy.deepcopy(rim), -45),
             cross, B((7.4, 11.4, 3), (8.6, 12.6, 29), OV), about(copy.deepcopy(cross), 45), about(copy.deepcopy(cross), -45),
             B((6.4, 10, 14), (9.6, 14, 18), OH), B((0, 11.2, 15.2), (16, 12.8, 16.8), IR), B((11, 9.6, 14), (16, 11.2, 18), IR),
             B((9, -16, 2.1), (10, 12, 3.1), K.ROPE), B((9, 12, 2.1), (10, 17.6, 3.1), K.ROPE)]
    block("bell_wheel", "Bell Wheel", [wheel], "wheel", shape=(6, 0, 0, 10, 16, 16), collide=False)
    GB, BF, BW = PRE + "great_bell", PRE + "bell_frame", PRE + "bell_wheel"
    GROUPS["belfry"] = [(GB, 1, 0, 0, 0, 0), (BW, 3, 1, 0, 0, 0)] + [(BF, x, 0, z, 1, 90) for x in (0, 4) for z in (0, 1)] + [(BF, x, 1, z, 2, 90) for x in (0, 4) for z in (0, 1)]

    # ---- the gravedigger's tools on the wall: one rail and four things on it: a spade, a pick, a coil of rope, and
    # under the rope the sexton's lantern on its own hook
    def peg(x, y):
        return B((x, y, 13), (x + 0.7, y + 0.7, 15), IR)
    tools = [B((0, 26.4, 15), (16, 28.4, 16), OH), [bit((x, 27, 14.9), (x + 0.8, 27.8, 15), 1, faces=("north",)) for x in (0.8, 14.4)],
             # the spade, hung by its crutch: a worn ash handle, an iron blade
             peg(2.65, 25.4), B((1.2, 24.2, 13.8), (4.8, 25.4, 14.7), WH), B((2.55, 8.4, 13.8), (3.45, 24.2, 14.7), WV),
             B((0.8, 7.6, 13.7), (5.2, 8.6, 14.8), IR), B((1, 1.8, 13.9), (5, 7.6, 14.6), IR), bit((1.6, 0.8, 14), (4.4, 1.8, 14.5), 12),
             # the pick, hung by its head: a long iron bow, a point each end
             peg(6.3, 21), peg(9, 21), B((7.5, 2, 13.8), (8.5, 23.4, 14.7), WV), B((5.4, 21.7, 13.6), (10.6, 23.4, 14.9), IR),
             B((4.4, 20.6, 13.7), (5.8, 22.6, 14.8), IR), B((10.2, 20.6, 13.7), (11.6, 22.6, 14.8), IR), bit((3.8, 19.2, 13.9), (4.8, 20.8, 14.6), 12), bit((11.2, 19.2, 13.9), (12.2, 20.8, 14.6), 12),
             # the coil of rope on its peg
             peg(13.1, 24.6), [B((11.4 + dx, 17 + dy, 13.8), (12.8 + dx + w, 18.4 + dy + h, 15), K.ROPE) for dx, dy, w, h in ((0, 0, 2.8, 0), (0, 6.4, 2.8, 0), (0, 1.4, 0, 5), (2.8, 1.4, 0, 5))],
             B((11.2, 20.4, 13.5), (15.8, 21.6, 13.8), K.ROPE),
             # the lantern on a hook of its own
             B((12.65, 11.4, 13), (13.35, 12.1, 16), IR), B((12.7, 9.2, 13.6), (13.3, 11.4, 14.2), IR),
             B((12, 8.6, 12.9), (14, 9.2, 14.9), IR), B((11.6, 3.4, 12.4), (14.4, 4, 15.4), IR), B((11.6, 7.4, 12.4), (14.4, 8, 15.4), IR), B((12, 4, 12.8), (14, 7.4, 15), "cath_glass"),
             [B((x, 4, z), (x + 0.4, 7.4, z + 0.4), IR) for x in (11.6, 14) for z in (12.4, 15)], B((12.6, 8, 13.4), (13.4, 8.6, 14.2), IR), K.candle(13, 4, 13.9, 1.6, 0.8, lit=False)]
    block("tool_rack", "Gravedigger's Tools", K.tall(tools), "tall", True, shape=(0, 0, 12.5, 16, 16, 16), collide=False)

    # ---- the censer on its stand: a gilt thurible hung by its chains from an iron crook, the incense boat and its spoon
    # on a shelf of the stand
    cens = [[turn(B((7.5, 0, 9.5), (8.5, 6.6, 10.5), IR), ax, an, (8, 6, 10)) for ax, an in (("x", 22.5), ("x", -22.5), ("z", 22.5), ("z", -22.5))],
            lathe(8, 10, [(5, 6, 1.6), (6, 13, 0.8), (13, 14, 1.4, GO), (14, 27, 0.7)], IR, square=True), B((7.4, 27, 3.6), (8.6, 28.2, 10.7), IR), B((7.4, 25.6, 3.6), (8.6, 27, 4.6), IR),
            sq(24.8, 25.6, 0.9, GO, 8, 4.1), [B((x, 17.4, z), (x + 0.3, 24.8, z + 0.3), "cath_chain", uv={f: (6, 0, 10, 16) for f in SIDES}) for x, z in ((6.4, 3.9), (9.3, 3.9), (7.85, 2.6), (7.85, 5.4))],
            lathe(8, 4.1, [(10.6, 11.4, 1.3), (11.4, 12.4, 0.7), (12.4, 13.4, 2), (13.4, 14.8, 2.6)], GO), sq(14.8, 16.6, 2.4, "cath_grille_gold", 8, 4.1),
            sq(14.8, 16.4, 1.6, BT, 8, 4.1, uv=K.pat(14)), sq(16.6, 17.4, 1.5, GO, 8, 4.1), sq(17.4, 18.2, 0.7, GO, 8, 4.1),
            B((5.4, 11, 10.7), (10.6, 11.8, 14.6), OH), B((6, 11.8, 11.2), (9.4, 12.6, 13), GO), B((6.4, 12.6, 11.6), (9, 13.2, 12.6), GO), B((9.8, 11.8, 11.4), (10.4, 12, 14.2), GO)]
    block("censer_stand", "Censer Stand", K.tall(cens), "tall", shape=(4, 0, 3, 12, 16, 13))


def _polish(K):
    """The second round: the great organ and its gallery, the bell cage's bells, the refectory, the dormitory's cells, the
    chapter house's arcade, the ambulatory's wall tombs, the rood and the screen's doorway, the gravedigger's spoil."""
    B, block, bit, sq, rnd, lathe, turn, F = K.B, K.block, K.bit, K.sq, K.rnd, K.lathe, K.turn, K.F
    OH, OV, WH, WV, ST, DK, CR, CRD, SA, LI, GO, IR, WX, CV, CVS = K.OH, K.OV, K.WH, K.WV, K.ST, K.DK, K.CR, K.CRD, K.SA, K.LI, K.GO, K.IR, K.WX, K.CV, K.CVS
    BT, P, BZ, QT = K.BT, K.P, K.BZ, K.QT
    PIPE = {"*": "cath_pipe", "up": "soot", "down": "soot"}
    PUV = {f: (0, 0, 4, 16) for f in SIDES}

    def shaft(x, z, w, y0, y1):
        return B((x - w / 2, y0, z - w / 2), (x + w / 2, y1, z + w / 2), PIPE, uv=PUV)

    def mouth(x, z, w, y0):
        return [B((x - w / 3, y0, z - w / 3), (x + w / 3, y0 + 2.4, z + w / 3), PIPE, uv=PUV),
                bit((x - w / 3, y0 + 3.4, z - w / 2 - 0.05), (x + w / 3, y0 + 4.4, z - w / 2), 4, faces=("north",)),
                bit((x - w / 3, y0 + 4.4, z - w / 2 - 0.1), (x + w / 3, y0 + 4.8, z - w / 2), 0, faces=("north",))]

    # ---- the great organ's case, built of cells: a panelled base (a run), flats of pipes of any height (rank: 0 the feet,
    # 1 the shafts, 2 and 3 the tops under their carved shades, falling east or west), round towers of the great pipes
    # (round: 0 the corbel, 1 feet, 2 shafts, 3 its crown), and what stands on top (crown)
    def obase(left, right):
        els = [B((0, 0, 6), (16, 16, 16), {"*": OH, "north": CV}), B((0, 0, 5.4), (16, 1.6, 6), OH), B((0, 14.2, 5.2), (16, 16, 6), WH),
               [B((x, 1.6, 5.7), (x + 0.8, 14.2, 6), OV) for x in (0, 7.6, 15.2)]]
        for on, x in ((left, 0), (right, 14.6)):
            if on:
                els += [B((x, 0, 5), (x + 1.4, 16, 6.4), OV)]
        return els
    block("organ_base", "Organ Case", K.run(obase), "run", shape=(0, 0, 5.5, 16, 16, 16))
    xs = [1.8 + 3.1 * i for i in range(5)]
    back = B((0, 0, 15), (16, 16, 16), OH)
    feet = [back, B((0, 0, 8.4), (16, 1.4, 15), WH), [[mouth(x, 10.6, 2.6, 1.4), shaft(x, 10.6, 2.6, 3.8, 16)] for x in xs]]
    mid = [back, [shaft(x, 10.6, 2.6, 0, 16) for x in xs]]

    def tops(hs):
        return [back, [[shaft(x, 10.6, 2.6, 0, h), B((x - 1.6, h - 1.2, 8.8), (x + 1.6, 14, 9.6), QT)] for x, h in zip(xs, hs)],
                B((0, 14, 8.4), (16, 16, 16), OH), B((0, 14.6, 8), (16, 16, 8.4), WH)]
    block("organ_rank", "Organ Pipes Flat", [feet, mid, tops((13, 10.5, 8, 5.5, 3)), tops((3, 5.5, 8, 10.5, 13))], "variants", shape=(0, 0, 8.5, 16, 16, 16))
    ring5 = [(K.polar(5.6, a)[0], K.polar(5.6, a)[1] + 3) for a in (-72, -36, 0, 36, 72)]
    spine = B((1, 0, 14), (15, 16, 16), OH)
    corbel = [B((1, 0, 14), (15, 16, 16), OH), [B((8 - r, y, 10.6 - r * 0.9), (8 + r, y + 2.4, 16), {"*": OH, "north": CV}) for y, r in ((1, 1.6), (3.4, 2.8), (5.8, 4), (8.2, 5.2), (10.6, 6.4))],
              B((0.4, 13, 2.4), (15.6, 14.6, 16), OH), B((0.2, 14.6, 2.2), (15.8, 16, 16), WH), sq(0, 1, 1, GO, 8, 12), sq(-1.6, 0, 0.6, GO, 8, 12)]
    rfeet = [spine, [[mouth(x, z, 3.2, 0), shaft(x, z, 3.2, 2.4, 16)] for x, z in ring5]]
    rmid = [spine, [shaft(x, z, 3.2, 0, 16) for x, z in ring5]]
    rtop = [spine, [shaft(x, z, 3.2, 0, 7) for x, z in ring5], B((0.6, 4.6, 2.6), (15.4, 7, 3.4), QT), B((0.6, 4.6, 3.4), (1.4, 7, 14), QT), B((14.6, 4.6, 3.4), (15.4, 7, 14), QT),
            B((0.2, 7, 2.2), (15.8, 9, 16), OH), B((-0.4, 9, 1.6), (16.4, 10.4, 16), WH), B((1, 10.4, 3), (15, 12, 15), OH), B((2.6, 12, 4.6), (13.4, 13.6, 13.6), OH),
            [K.pinnacle(x, 10.4, z, 6, 0.8, OV, GO) for x in (0.8, 15.2) for z in (2.8, 14.8)],
            lathe(8, 9, [(13.6, 16, 3.2), (16, 18.4, 2.2), (18.4, 20, 1.3), (20, 21.2, 1.8, GO), (21.2, 23, 0.8, GO), (23, 24.4, 0.35, GO)], OV)]
    block("organ_round", "Organ Pipe Tower", [corbel, rfeet, rmid, rtop], "variants", shape=(0, 0, 2.5, 16, 16, 16))
    crest = [B((0, 0, 8), (16, 1.6, 16), WH), B((0, 1.6, 8.6), (16, 4.6, 9.4), QT), B((0, 4.6, 8.4), (16, 5.6, 9.6), OH),
             [[B((x, 5.6, 8.5), (x + 1.4, 8, 9.5), OV), B((x + 0.4, 8, 8.7), (x + 1, 9.2, 9.3), GO)] for x in (1.3, 7.3, 13.3)]]
    gab = [B((0, 0, 8), (16, 1.6, 16), WH), K.gable(0, 16, 1.6, 12, 8.6, 9.8, {"*": OH, "north": CV}, rows=8), B((0, 1.6, 9.8), (16, 3, 16), OH),
           sq(4.6, 8.6, 2, GO, 8, 8.5), sq(5.4, 7.8, 1.2, BT, 8, 8.4, uv=K.pat(14)), K.finial(8, 13.6, 9.2, GO, 1.2)]
    wing = [B((0, 0, 12), (2, 16, 14), {"*": OH, "north": CV}), [B((2 + 2.2 * i, 16 - 3 * (i + 1) - (2 if i > 3 else 0), 12.3), (4.2 + 2.2 * i, 16 - 1.6 * i, 13.7), QT) for i in range(6)],
            B((2, 13, 12.2), (9, 14.4, 13.8), OV), sq(-0.01, 2.4, 1, GO, 12.8, 13), sq(2.4, 3.6, 0.5, GO, 12.8, 13)]
    spire = [B((5, 0, 9), (11, 2, 15), WH), K.pinnacle(8, 2, 12, 26, 2.2, OV, GO), [K.pinnacle(x, 2, z, 9, 0.8, OV, GO) for x in (5.6, 10.4) for z in (9.6, 14.4)]]
    block("organ_crown", "Organ Case Crown", [crest, gab, spire], "variants", shape=(0, 0, 8, 16, 8, 16), collide=False)

    # ---- the gallery's front: a parapet of quatrefoils at the floor's edge, the floor beam under it carved, and below
    # that a hanging arcade with a pendant between the arches (the model reaches a cell down)
    def gfront(left, right):
        els = [B((0, 0, 0.4), (16, 2.4, 3.6), OH), B((0, 2.4, 0.8), (16, 3.2, 3.2), WH), B((0, 13.4, 0.6), (16, 14.6, 3.4), OH), B((0, 14.6, 0.2), (16, 16, 3.8), WH),
               [[B((x, 3.2, 1), (x + 1.4, 8.4, 3), OV), B((x - 0.3, 8.4, 0.8), (x + 1.7, 9.2, 3.2), WH)] for x in (0, 7.3, 14.6)],
               K.arch(1.4, 7.3, 9.2, 13.4, 1.2, 2.8, {"*": OH, "north": CV, "south": CV}, rows=5), K.arch(8.7, 14.6, 9.2, 13.4, 1.2, 2.8, {"*": OH, "north": CV, "south": CV}, rows=5),
               [B((x, 9.2, 1.1), (x + 1.4, 13.4, 2.9), OH) for x in (0, 7.3, 14.6)],
               B((0, -5, 0), (16, 0, 4), {"*": OH, "north": CV}), B((0, -6, -0.4), (16, -5, 4.4), WH),
               K.arch(1.4, 14.6, -14, -6.5, 0.8, 2.6, OH, rows=7), B((0, -15.6, 0.6), (1.4, -6, 2.8), OV), B((14.6, -15.6, 0.6), (16, -6, 2.8), OV),
               sq(-16, -15, 1.3, GO, 0.01 + 1.3, 1.7), sq(-16, -15, 1.3, GO, 16 - 1.31, 1.7)]
        for on, x in ((left, 0), (right, 14)):
            if on:
                els += [B((x, 0, 0), (x + 2, 17.6, 4), {"*": OV, "north": CV}), K.finial(x + 1, 17.6, 2, GO, 1)]
        return els
    block("gallery_front", "Gallery Front", K.run(gfront), "run", shape=(0, 0, 0.4, 16, 16, 3.8))

    # ---- the bourdon: three cells every way and one block, its cell the middle of the twenty-seven. And the trebles: a
    # small bell under its own headstock, one cell
    def r(y0, y1, rad, m=BZ, **kw):
        return rnd(y0, y1, rad, m, 8, 8, **kw)
    prof = [(-14, -12.4, 22), (-12.4, -10.6, 21), (-10.6, -8, 19.4), (-8, -5, 17.8), (-5, 0, 16.4), (0, 6, 15.4), (6, 10.6, 14.6), (10.6, 13.6, 13.6), (13.6, 16, 11.6), (16, 17.8, 9), (17.8, 19, 6)]
    bourdon = [[r(a, b, c) for a, b, c in prof], r(-9.8, -9, 20.4, "cath_gold"), r(1.6, 2.4, 16.1, "cath_gold"), r(8.4, 9.2, 15.4, "cath_gold"),
               r(-14, -13.98, 19, "soot", faces=("down",)), B((7, -15, 7), (9, 4, 9), IR), sq(-16, -12, 2.8, IR, 8, 8),
               [B((x, 19, 5), (x + 2, 21.6, 11), BZ) for x in (3.4, 7, 10.6)],
               B((-12, 21.6, 3), (28, 29, 13), {"*": OH, "west": WV, "east": WV}), B((-8, 29, 4.4), (24, 31, 11.6), OH),
               [B((x, 18.6, 2.6), (x + 2, 31.4, 13.4), IR) for x in (1, 13)], [B((x, 21.2, 2.7), (x + 1.8, 29.4, 13.3), IR) for x in (-10.6, 24.8)],
               B((-16, 24, 6.8), (-12, 26.4, 9.2), IR), B((28, 24, 6.8), (32, 26.4, 9.2), IR)]
    block("bourdon", "Bourdon Bell", [bourdon], shape=(0, 0, 0, 16, 16, 16))
    tprof = [(1, 1.8, 6.4), (1.8, 2.8, 5.9), (2.8, 4.4, 5.3), (4.4, 7, 4.8), (7, 9.4, 4.5), (9.4, 10.6, 3.8), (10.6, 11.4, 2.6)]
    treble = [[r(a, b, c) for a, b, c in tprof], r(2.9, 3.3, 5.7, "cath_gold"), r(7.6, 8, 4.75, "cath_gold"), B((7.5, 0.4, 7.5), (8.5, 6, 8.5), IR), sq(0, 1.6, 1, IR, 8, 8),
              B((7.2, 11.4, 6.6), (8.8, 12.4, 9.4), BZ), B((0, 12.4, 5.6), (16, 15.6, 10.4), {"*": OH, "west": WV, "east": WV}), [B((x, 11.2, 5.4), (x + 1, 16, 10.6), IR) for x in (5.6, 9.4)],
              B((1.2, 6, 4.6), (2.2, 12.4, 5.6), WV), B((1, 4.6, 4.4), (2.4, 6, 5.8), K.ROPE)]
    block("treble_bell", "Treble Bell", [treble], shape=(2, 0, 2, 14, 16, 14))

    # ---- the refectory and what else is of wood on a wall: wainscot; the brace under a beam's end, on its stone corbel;
    # the reader's pulpit, corbelled out of the wall; the hatch to the kitchen
    wains = [B((0, 0, 15), (16, 14.4, 16), {"*": OH, "north": CV}), B((0, 0, 14.4), (16, 2, 15), OH), B((0, 14.4, 13.8), (16, 16, 16), WH),
             [B((x, 2, 14.6), (x + 1.2, 14.4, 15), OV) for x in (0, 7.4, 14.8)], B((1.2, 7.6, 14.7), (14.8, 8.6, 15), OV)]
    block("wainscot", "Wainscot", [wains], wall=True, shape=(0, 0, 14, 16, 16, 16), collide=False)
    brace = [B((5, 0, 12), (11, 3, 16), ST), B((5.6, -2, 13.4), (10.4, 0, 16), ST), B((6, 3, 13.6), (10, 16, 16), OV),
             B((6.2, 4, 9.4), (9.8, 8, 14), OV, rot=("x", 45, (8, 6, 12))), B((6.2, 8, 5.6), (9.8, 12, 10.6), OV, rot=("x", 45, (8, 10, 8))),
             B((6.2, 11.6, 0.6), (9.8, 15, 7), OV, rot=("x", 22.5, (8, 13, 4))), B((6, 15, 0), (10, 16, 16), WH), bit((7.4, 9.4, 7.2), (8.6, 10.6, 7.4), 12, faces=("north",))]
    block("brace", "Beam Brace", [brace], wall=True, shape=(5, 0, 4, 11, 16, 16), collide=False)
    rp = [[B((8 - w, y, 16 - d), (8 + w, y + 2.4, 16), {"*": ST, "north": CVS}) for y, w, d in ((3, 2.4, 3), (5.4, 4, 5.4), (7.8, 5.8, 8), (10.2, 7.6, 10.4))],
          B((0, 12.6, 4.6), (16, 14, 16), DK), B((0, 14, 5), (16, 25, 6.4), {"*": ST, "north": CVS}), B((0, 14, 6.4), (1.4, 25, 8.4), ST), B((14.6, 14, 6.4), (16, 25, 16), ST),
          B((-0.4, 25, 4.6), (16.4, 26.2, 6.6), DK), B((14.4, 25, 6.6), (16.4, 26.2, 16), DK), B((-0.4, 25, 6.6), (1.6, 26.2, 8.6), DK),
          B((1.4, 30, 15), (14.6, 40, 16), {"*": OH, "north": CV}), B((-0.6, 42, 4.2), (16.6, 43.6, 16), WH), B((-0.4, 39.4, 4.4), (16.4, 42, 5.4), QT),
          B((-0.4, 39.4, 5.4), (0.6, 42, 16), QT), B((15.4, 39.4, 5.4), (16.4, 42, 16), QT), B((0.6, 40, 5.4), (15.4, 42, 16), OH),
          [K.pinnacle(x, 43.6, 5, 4, 0.7, OV, GO) for x in (0.4, 15.6)], B((3, 43.6, 6), (13, 44.6, 15), OH), K.finial(8, 44.6, 10, GO, 1.1),
          [B((x, 37.8, 4.5), (x + 1.2, 39.4, 5.3), GO) for x in (3.4, 7.4, 11.4)], turn([B((3.4, 26.2, 5), (12.6, 27, 9.4), OH), K.book(4.4, 5.6, 11.6, 9, 27, open_=True)], "x", 22.5, (8, 26.2, 5)),
          B((1.4, 14, 15.2), (14.6, 30, 16), DK), K.arch(1.4, 14.6, 26, 31.4, 14.6, 16, ST, rows=5, top=0.6),
          [B((x, 26.2, 4.9), (x + 0.6, 26.8, 5.6), IR) for x in (1, 14.4)], K.candle(1.3, 26.8, 5.3, 2.4, 0.8, lit=False)]
    block("refectory_pulpit", "Reader's Pulpit", cells(flat(rp), 3), "tall3", True, shape=(0, 12, 4.6, 16, 16, 16))
    hatch = [B((0, 0, 14.4), (16, 2, 16), ST), B((0, 2, 15), (1.6, 14, 16), ST), B((14.4, 2, 15), (16, 14, 16), ST), B((0, 14, 14.4), (16, 16, 16), ST),
             B((1.6, 2, 15.6), (14.4, 14, 16), "soot"), B((-0.4, 1.2, 9.6), (16.4, 2.2, 14.4), WH), [B((x, -1.6, 10.4), (x + 1, 1.2, 14.4), OV) for x in (1.4, 13.6)],
             B((1.6, 10, 14.6), (14.4, 14, 15.2), OV, rot=("x", -22.5, (8, 14, 15))),
             lathe(4.6, 12, [(2.2, 2.6, 1.9), (2.6, 3.6, 1.5), (3.6, 4, 2.1)], WH), lathe(8.4, 11.6, [(2.2, 2.6, 1.9), (2.6, 3.6, 1.5), (3.6, 4, 2.1)], WH),
             lathe(12.2, 12.2, [(2.2, 2.8, 1.4), (2.8, 5.4, 1.8), (5.4, 6.4, 1), (6.4, 7, 1.4)], BT), B((13.6, 3.4, 11.8), (14.6, 5.4, 12.6), BT, uv=K.pat(12))]
    block("serving_hatch", "Serving Hatch", [hatch], wall=True, shape=(0, 0, 9.6, 16, 3, 16))

    # ---- the dormitory: the partition between two cells, a brother's chest, his mat, the pegs on his wall
    def partition(left, right):
        els = [B((0, 0, 7.4), (16, 1.6, 8.6), OH), K.cut((0, 1.6, 7.7), (16, 21, 8.3), {"*": OH, "north": CV, "south": CV}), B((0, 21, 7.2), (16, 22.4, 8.8), WH),
               B((0, 11, 7.5), (16, 12, 8.5), OV)]
        for on, x in ((left, 0), (right, 14.2)):
            if on:
                els += [K.cut((x, 0, 7), (x + 1.8, 24.6, 9), OV), K.finial(x + 0.9, 24.6, 8, OV, 0.9)]
        return els
    block("cell_partition", "Cell Partition", K.run(partition), "run", shape=(0, 0, 7, 16, 16, 9))
    chest = [B((2, 0, 4.4), (14, 1, 12.6), OV), B((2.4, 1, 4.8), (13.6, 6.6, 12.2), {"*": OH, "north": CV}), B((2.2, 6.6, 4.6), (13.8, 7.6, 12.4), WH), B((2.8, 7.6, 5.2), (13.2, 8.6, 11.8), OH),
             B((3.8, 8.6, 6.2), (12.2, 9.2, 10.8), OH), [B((x, 1, 4.6), (x + 1, 8.8, 12.4), IR) for x in (4, 11)], B((7.3, 4.4, 4.5), (8.7, 6.6, 4.8), IR),
             bit((7.6, 4.8, 4.4), (8.4, 5.6, 4.5), 0, faces=("north",)), [B((x, 3.6, 5.6), (x + 0.4, 4.4, 11.4), IR) for x in (2, 13.6)]]
    block("chest", "Brother's Chest", [chest], shape=(2, 0, 4.5, 14, 9, 12.5))
    rush = (176, 150, 104)
    mat0 = [B((1.4, 0, 2), (14.6, 0.5, 14), K.ROPE), [B((x, 0.5, 2), (x + 0.5, 0.62, 14), K.ROPE) for x in (1.4, 5.5, 10, 14.1)]]
    sandals = [[B((x, 0.5, 4), (x + 1.8, 0.9, 8.4), WV), B((x + 0.2, 0.9, 5.4), (x + 1.6, 1.3, 6), K.ROPE)] for x in (4.4, 7.4)]
    blanket = [B((3, 0.5, 8.4), (11, 2.1, 13), SA), B((3.2, 2.1, 8.6), (10.8, 3.3, 12.8), LI), B((2.96, 1, 8.4), (11.04, 1.5, 13), "cath_fringe", faces=("west", "east"))]
    block("mat", "Rush Mat", [mat0, mat0 + sandals, mat0 + blanket], "variants", shape=(1, 0, 2, 15, 1, 14), collide=False)

    def pegs(n=(2.5, 8, 13.5)):
        return [B((0, 12.6, 15.2), (16, 14.4, 16), OH), [B((x - 0.35, 13, 13.6), (x + 0.35, 13.7, 15.2), IR) for x in n]]
    habit = [pegs(), K.folds(4.4, 11.6, -8, 13, 13.9, SA, K.SA, n=5, deep=0.4, thick=0.7, drop=1.4), B((5.4, 11, 13.6), (10.6, 13.4, 15), SA), B((6.6, 2, 13.5), (9.4, 3, 13.9), K.ROPE),
             B((12.6, 6, 14), (14.4, 13, 14.6), K.ROPE), B((11.6, 3, 13.4), (15.4, 7, 15), WV)]
    towel = [pegs(), B((1, 3, 14.4), (4, 13.2, 15), LI), B((0.98, 3.6, 14.38), (4.02, 4.2, 14.4), "cath_fringe", faces=("north",)), rnd(11.4, 12.2, 3.2, WV, 8, 13), rnd(12.2, 14.4, 1.8, WV, 8, 13.6),
             B((13.1, 2, 14.4), (13.9, 13, 15), K.ROPE), [bit((12.9, y, 14.2), (14.1, y + 1, 15.1), 8) for y in (3, 6, 9)]]
    cloak = [pegs(), K.folds(0.6, 6.4, -6, 13, 13.9, OH, WH, n=4, deep=0.4, thick=0.7, drop=1), K.folds(9.6, 15.4, -2, 13, 13.9, CRD, CR, n=4, deep=0.4, thick=0.7, drop=1)]
    block("peg_rail", "Peg Rail", [habit, towel, cloak], "variants", True, shape=(0, 0, 13, 16, 16, 16), collide=False)

    # ---- the blind arcade under a window: 0 its shafts, 1 its head (a pointed arch on two capitals, a string over it)
    back = B((1.2, 0, 15.4), (14.8, 16, 16), DK)
    shafts = [back, [[B((x, 0, 14), (x + 1.8, 1.4, 16), ST), B((x + 0.2, 1.4, 14.3), (x + 1.6, 16, 16), {"*": ST, "north": CVS})] for x in (-0.9, 15.1)]]
    head = [B((1.2, 0, 15.4), (14.8, 12, 16), DK), [[B((x + 0.2, 0, 14.3), (x + 1.6, 3, 16), ST), B((x - 0.2, 3, 13.8), (x + 2, 4.4, 16), ST)] for x in (-0.9, 15.1)],
            K.arch(0.7, 15.3, 4.4, 12, 14.4, 16, ST, rows=7, top=0.01), B((0, 12, 14), (16, 13.4, 16), ST), B((0, 13.4, 13.6), (16, 14.4, 16), DK), B((0, 14.4, 15), (16, 16, 16), ST),
            sq(7.2, 9.2, 1, GO, 8, 15.3)]
    block("blind_arcade", "Blind Arcade", [shafts, head], "tall", True, shape=(0, 0, 14, 16, 16, 16), collide=False)

    # ---- the wall tomb: a chest with the dead on it in a recess under a wide arch, a gable and pinnacles over it: two
    # cells long and two high (0 west below, 1 west above, 2 east below, 3 east above)
    C = K.cut
    wt = [C((0, 0, 6), (32, 2, 16), DK), C((1, 2, 7), (31, 8.6, 16), {"*": ST, "north": CVS}), C((0.4, 8.6, 6.4), (31.6, 9.8, 16), DK),
          C((5, 9.8, 9), (28, 12.4, 14), ST), C((4.6, 12.4, 9.4), (9.6, 14.6, 13.6), ST), C((9.6, 12.4, 9.2), (22, 13.8, 13.8), ST), C((22, 12.4, 9.6), (27.6, 13.4, 13.4), ST),
          B((2.4, 9.8, 9), (5, 11.4, 14), CR), B((27.4, 12.4, 10), (29, 15, 13), ST),
          bit((12, 13.8, 10.6), (16, 14.6, 12.4), 0), C((0, 2, 15), (32, 30, 16), DK),
          C((0, 2, 5.6), (2.4, 21, 8), ST), C((29.6, 2, 5.6), (32, 21, 8), ST), C((0, 2, 8), (1.6, 21, 15), ST), C((30.4, 2, 8), (32, 21, 15), ST),
          [C((x, 21, 5.2), (x + 3, 22.4, 8.4), DK) for x in (-0.3, 29.3)]]
    for i in range(9):                                                   # the arch over the recess, in steps to its point
        t = (i + 1) / 9
        half = 13.6 * math.sqrt(max(0.0, 1 - t ** 1.7))
        ya, yb = 21 + 7.6 * i / 9, 21 + 7.6 * (i + 1) / 9
        if half < 13.4:
            wt += [C((2.4, ya, 5.8), (16 - half, yb, 7.6), ST), C((16 + half, ya, 5.8), (29.6, yb, 7.6), ST)] if half > 0.3 else [C((2.4, ya, 5.8), (29.6, yb, 7.6), ST)]
    wt += [C((0, 28.6, 5.4), (32, 30, 16), DK), B((14.8, 24.6, 5.6), (17.2, 27, 5.8), GO),
           [K.pinnacle(x, 22.4, 6.8, 9.4, 0.9, ST, GO) for x in (1.2, 30.8)], B((6, 30, 6), (26, 31, 15), ST), B((11, 31, 6.4), (21, 32, 14), ST)]
    halves = cells(flat(wt), 2, axis=0)
    wparts = [p for h in halves for p in cells(h, 2)]
    block("wall_tomb", "Wall Tomb", wparts, "quad", True, shape=(0, 0, 6, 16, 16, 16))

    # ---- the rood on the screen's loft: a great cross of black oak edged with gold, the flame in a ring at its crossing,
    # on a carved foot; three cells high and wider than its cell
    rood = [B((3, 0, 5.6), (13, 2.4, 10.4), {"*": OH, "north": CV, "south": CV}), B((4.6, 2.4, 6.4), (11.4, 4, 9.6), WH),
            C((6.4, 4, 7), (9.6, 46, 9), OV), C((-7, 29, 7), (23, 32.2, 9), OV),
            [C((6.2, 4, z), (6.5, 46, z + 0.3), GO) for z in (6.9, 8.8)], [C((9.5, 4, z), (9.8, 46, z + 0.3), GO) for z in (6.9, 8.8)],
            [B((x, 28, 6.6), (x + 2, 33.2, 9.4), GO) for x in (-8, 22)], B((5.4, 45, 6.6), (10.6, 47, 9.4), GO),
            K.ring(26.6, 34.6, 5.6, 1, GO, cx=8, cz=8), ]
    rood = [e for e in flat(rood)]
    for e in rood[-8:]:                                                   # the ring stands upright: turned from lying
        pass
    halo = [B((2.6, 25.2, 7.4), (13.4, 26.4, 8.6), GO), B((2.6, 34.8, 7.4), (13.4, 36, 8.6), GO), B((2.6, 26.4, 7.4), (3.8, 34.8, 8.6), GO), B((12.2, 26.4, 7.4), (13.4, 34.8, 8.6), GO),
            B((6.6, 28.6, 6.7), (9.4, 32.6, 7), BT, uv=K.pat(14), faces=("north",)), B((6.6, 28.6, 9), (9.4, 32.6, 9.3), BT, uv=K.pat(14), faces=("south",))]
    rood = rood[:-8] + halo
    block("rood", "Rood", cells(flat(rood), 3), "tall3", shape=(6, 0, 6.5, 10, 16, 9.5))

    # ---- the screen's doorway: its head, a cell high: alone a small arch; in a run the two haunches and between them the
    # point under a crocketed gable that stands up before the loft
    def haunch(flip):
        els = [B((0, 2 * i, 7), (1.2 + 14.8 * ((i + 1) / 8) ** 1.8, 2 * i + 2, 9), {"*": OH, "north": CV, "south": CV}) for i in range(8)] + [B((0, 0, 6.6), (1.6, 16, 9.4), OV)]
        return mirror(els) if flip else els
    dhead = [B((0, 9, 7), (16, 16, 9), {"*": OH, "north": CV, "south": CV}), B((0, 7, 7.2), (3, 9, 8.8), OH), B((13, 7, 7.2), (16, 9, 8.8), OH), sq(5, 9, 1.2, GO, 8, 8), sq(3.6, 5, 0.6, GO, 8, 8),
             K.gable(0, 16, 16, 13, 3.6, 4.8, {"*": OH, "north": CV}, rows=9), K.finial(8, 29, 4.2, GO, 1), [sq(16 + 3 * i, 17.4 + 3 * i, 0.5, GO, x, 4.2) for i in range(3) for x in (2 + 1.9 * i, 14 - 1.9 * i)]]
    alone = [K.arch(1.6, 14.4, 2, 12, 7, 9, {"*": OH, "north": CV, "south": CV}, rows=8, top=4), B((0, 0, 6.6), (1.6, 16, 9.4), OV), B((14.4, 0, 6.6), (16, 16, 9.4), OV)]
    block("screen_door", "Choir Screen Doorway", [alone, haunch(False), dhead, haunch(True)], "run", shape=(0, 8, 6.5, 16, 16, 9.5), collide=False)

    # ---- the spoil beside an open grave: a long low heap of earth two cells long, the spade stuck in its east end
    E_ = "cath_earth"
    heap = [B((1 + 1.6 * i + (i % 2), 2.2 * i, 2 + 1.5 * i), (31 - 1.8 * i, 2.2 * i + 2.2, 14 - 1.4 * i - (i % 2)), E_) for i in range(4)] + \
           [B((4, 0, 0.6), (12, 1.2, 2), E_), B((19, 0, 14), (27, 1.4, 15.6), E_), B((-0.6, 0, 5), (1, 1, 11), E_), B((9, 8.8, 7.2), (17, 9.8, 10.4), E_)]
    spade = turn([B((23.55, 6, 7.55), (24.45, 24, 8.45), WV), B((22.2, 24, 7.5), (25.8, 25.2, 8.5), WH), B((21.8, 1, 7.4), (26.2, 7, 8.6), IR)], "z", -22.5, (24, 4, 8))
    block("spoil_heap", "Spoil Heap", cells(flat(heap + spade), 2, axis=0), "long", shape=(0, 0, 2, 16, 7, 14))


    # ---- the bell cage's joints (with bell_frame's post and beam: black oak a half block thick, strapped): 0 where a post
    # and beams both ways meet, 1 a brace from the foot of the cell's west side to the head of its east, 2 a post's foot
    # on its sill, 3 a post with a beam one way through it
    plates = [B((3.6, 3.2, 3.6), (12.4, 4, 12.4), IR), B((3.6, 12, 3.6), (12.4, 12.8, 12.4), IR), [bit((x, 7.5, 3.7), (x + 0.9, 8.5, 3.8), 0, faces=("north",)) for x in (5.4, 9.7)],
              [bit((x, 7.5, 12.2), (x + 0.9, 8.5, 12.3), 0, faces=("south",)) for x in (5.4, 9.7)]]
    cpost, xbeam, zbeam = B((4, 0, 4), (12, 16, 12), OV), B((0, 4, 4), (16, 12, 12), OH), B((4, 4, 0), (12, 12, 16), OH)
    cross = [cpost, xbeam, zbeam, plates]
    cbrace = [B((-2.8, 5.4, 5.6), (18.8, 10.6, 10.4), OV, rot=("z", 45, (8, 8, 8))), [B((x, 7.5, 5.4), (x + 1, 8.5, 10.6), IR, rot=("z", 45, (8, 8, 8))) for x in (0.4, 14.6)]]
    foot = [B((4, 5, 4), (12, 16, 12), OV), B((0, 0, 3.4), (16, 5, 12.6), OH), B((3.6, 5, 3.6), (12.4, 6.2, 12.4), IR), [B((x, 0, 3.2), (x + 1.2, 5.2, 12.8), IR) for x in (1.4, 13.4)]]
    tee = [cpost, copy.deepcopy(xbeam), copy.deepcopy(plates)]
    block("bell_cage", "Bell Cage Joint", [cross, cbrace, foot, tee], "variants", shape=(4, 0, 4, 12, 16, 12))

    # ---- a plain handrail of oak at a floor's edge (a run): a square post in every cell, a mid rail, a worn top rail
    def hrail(left, right):
        els = [B((0, 13, 0.8), (16, 14.8, 3.2), WH), B((0, 6.6, 1.4), (16, 7.8, 2.6), OH), B((7, 0, 1), (9, 13, 3), OV)]
        for on, x in ((left, 0), (right, 13.6)):
            if on:
                els += [B((x, 0, 0.6), (x + 2.4, 15.6, 3.4), OV), B((x - 0.2, 15.6, 0.4), (x + 2.6, 16, 3.6), WH)]
        return els
    block("handrail", "Handrail", K.run(hrail), "run", shape=(0, 0, 0.6, 16, 16, 3.4))

    # ---- a stair's rail, in the cell beside a step and one up, rising north: balusters on the step's edge, the rail a
    # hand above them: 0 on the cell's west edge, 1 on its east
    srail = [B((-1.4, 9, -3.2), (1, 11.2, 19.2), WH, rot=("x", 45, (0, 10, 8))), B((-0.9, -8, 11), (0.5, 5.6, 12.6), OV), B((-0.9, 0, 3), (0.5, 13.6, 4.6), OV),
             B((-1.2, -8, 10.7), (0.8, -6.8, 12.9), OH), B((-1.2, 0, 2.7), (0.8, 1.2, 4.9), OH)]
    block("stair_rail", "Stair Rail", [srail, mirror(srail)], "variants", shape=(0, 0, 0, 1, 16, 16), collide=False)
    BC, HR, BF2, SR, RPU = (PRE + n for n in ("bell_cage", "handrail", "bell_frame", "stair_rail", "refectory_pulpit"))
    cage = []
    for x in (0, 4):
        for z in (0, 4):
            cage += [(BC, x, 0, z, 2, 0)] + [(BF2, x, y, z, 0, 0) for y in (1, 2, 3)] + [(BC, x, 4, z, 0, 0)]
    cage += [(BF2, x, 4, z, 2, 0) for x in (1, 2, 3) for z in (0, 4)] + [(BF2, x, 4, z, 2, 90) for z in (1, 2, 3) for x in (0, 4)]
    cage += [(BC, 1, 3, 0, 1, 180), (BC, 3, 3, 0, 1, 0), (BC, 0, 3, 1, 1, 270), (BC, 0, 3, 3, 1, 90)]
    cage += [(PRE + "great_bell", 1, 2, 1, 0, 0), (PRE + "treble_bell", 3, 3, 4, 0, 0)] + [(HR, x, 0, 6, 1 if x == 0 else 3 if x == 4 else 2, 0) for x in range(5)]
    GROUPS["bell_cage"] = cage
    GROUPS["stair_rail"] = [(SR, 0, i, 2 - i, 0, 0) for i in range(3)] + [(SR, 2, i, 2 - i, 1, 0) for i in range(3)]
    GROUPS["reader"] = [(RPU, 0, k, 0, k, 0) for k in range(3)]
    R, OB, OR, OC, GF = (PRE + n for n in ("organ_rank", "organ_base", "organ_round", "organ_crown", "gallery_front"))
    g = [(GF, x, 0, 0, 1 if x == 0 else 3 if x == 8 else 2, 0) for x in range(9)]
    for x in range(9):
        tower, h = x in (0, 4, 8), (7, 4, 5, 6, 8, 6, 5, 4, 7)[x]
        g += [(OB, x, y, 3, 1 if x == 0 else 3 if x == 8 else 2, 0) for y in (0, 1)]
        g += [(OR if tower else R, x, 2 + k, 3, (0 if k == 0 else 3 if k == h - 1 else 2 if k > 1 else 1) if tower else (0 if k == 0 else (2 if x < 4 else 3) if k == h - 1 else 1), 0) for k in range(h)]
        if not tower:
            g += [(OC, x, 2 + h, 3, 0, 0)]
    GROUPS["great_organ"] = g
    WTB = PRE + "wall_tomb"
    GROUPS["wall_tomb"] = [(WTB, 0, 0, 0, 0, 0), (WTB, 0, 1, 0, 1, 0), (WTB, 1, 0, 0, 2, 0), (WTB, 1, 1, 0, 3, 0)]
    SD, SM, STP, SS, RD = (PRE + n for n in ("screen_door", "screen_mid", "screen_top", "screen", "rood"))
    GROUPS["pulpitum"] = ([(SS, x, 0, 0, 2, 0) for x in (0, 1, 5, 6)] + [(SM, x, y, 0, 2, 0) for x in (0, 1, 5, 6) for y in (1, 2)] + [(SD, 2 + i, 2, 0, 1 + i, 0) for i in range(3)]
                          + [(STP, x, 3, 0, 2, 0) for x in range(7)] + [(RD, 3, 4 + k, 0, k, 0) for k in range(3)])
    BD, TB, BFm = PRE + "bourdon", PRE + "treble_bell", PRE + "bell_frame"
    GROUPS["bourdon"] = [(BD, 1, 1, 1, 0, 0), (TB, 3, 2, 1, 0, 0)] + [(BFm, x, y, z, 0 if y < 2 else 1, 90) for x in (-1, 3) for z in (1,) for y in range(3)]


def _yard(K):
    B, block, bit, sq, rnd, lathe, turn, F = K.B, K.block, K.bit, K.sq, K.rnd, K.lathe, K.turn, K.F
    OH, OV, WH, WV, ST, DK, CR, CRD, SA, LI, GO, IR, WX, CV, CVS = K.OH, K.OV, K.WH, K.WV, K.ST, K.DK, K.CR, K.CRD, K.SA, K.LI, K.GO, K.IR, K.WX, K.CV, K.CVS
    BT, P = K.BT, K.P
    OLD, MOSS = "cath_weathered", "cath_moss"

    def face(tex, x0, x1, y0, y1):
        """A headstone's lettering, pixel for pixel, on the stone's own grain elsewhere."""
        return {"north": (8 - (x1 - x0) / 2, 13 - (y1 - y0), 8 + (x1 - x0) / 2, 13)}

    def moss(x0, x1, y0, y1, z):
        return P((x0, y0, z), (x1, y1, z), MOSS, faces=("north",), uv={"north": (x0, 5, x1, 16)})

    # ---- the headstones: a round head, a pointed one, one with shoulders, and an old one leaning and green with moss
    st0 = [B((2, 0, 5.6), (14, 1.6, 10.4), OLD), B((3, 1.6, 6.5), (13, 10.6, 9.5), {"*": ST, "north": "cath_inscr"}, uv=face("cath_inscr", 3, 13, 1.6, 10.6)),
           [B((8 - w, y0, 6.5), (8 + w, y1, 9.5), ST) for w, y0, y1 in ((4.8, 10.6, 12), (4.2, 12, 13.2), (3.2, 13.2, 14.2), (1.8, 14.2, 15))], moss(3, 13, 1.6, 5.6, 6.45)]
    st1 = [B((2, 0, 5.6), (14, 1.6, 10.4), DK), B((3.4, 1.6, 6.6), (12.6, 10, 9.4), {"*": DK, "north": "cath_inscr_dark"}, uv=face("cath_inscr_dark", 3.4, 12.6, 1.6, 10)),
           K.gable(3.4, 12.6, 10, 5, 6.6, 9.4, DK, rows=5), bit((7.4, 10.6, 6.45), (8.6, 11.8, 6.6), 0, faces=("north",))]
    st2 = [B((1.6, 0, 5.6), (14.4, 1.6, 10.4), OLD), B((2.6, 1.6, 6.5), (13.4, 9.6, 9.5), {"*": ST, "north": "cath_inscr"}, uv=face("cath_inscr", 2.6, 13.4, 1.6, 9.6)),
           B((2.6, 9.6, 6.5), (4.2, 11, 9.5), ST), B((11.8, 9.6, 6.5), (13.4, 11, 9.5), ST), B((4.6, 9.6, 6.5), (11.4, 12.4, 9.5), ST), B((5.6, 12.4, 6.5), (10.4, 13.6, 9.5), ST),
           B((6.8, 13.6, 6.5), (9.2, 14.4, 9.5), ST), B((6.8, 11.4, 6.4), (9.2, 12.4, 6.5), DK, faces=("north",))]
    st3 = turn([B((3.4, -2, 6.6), (12.6, 9.4, 9.4), {"*": OLD, "north": "cath_inscr_old"}, uv=face("cath_inscr_old", 3.4, 12.6, 0, 9.4)),
                [B((8 - w, y0, 6.6), (8 + w, y1, 9.4), OLD) for w, y0, y1 in ((4.4, 9.4, 10.8), (3.6, 10.8, 12), (2.2, 12, 12.8))],
                P((3.4, 0, 6.55), (12.6, 9, 6.55), MOSS, faces=("north",), uv={"north": (2, 1, 11.2, 12)}), B((3.2, 10.6, 6.4), (5.4, 11.2, 9.6), MOSS),
                B((3.3, 7, 9.4), (9, 9.4, 9.5), MOSS, faces=("south",))], "z", 22.5, (8, 0, 8))
    st3 += [B((4, 0, 5.8), (12, 0.5, 10.2), "cath_earth"), bit((2.4, 0, 9.6), (4.2, 1.4, 11), 10), bit((11, 0, 5), (12.6, 1, 6.2), 10)]
    block("headstone", "Headstone", [st0, st1, st2, st3], "variants", shape=(3, 0, 6, 13, 14, 10))

    # ---- the old headstones, for the graveyard's old corner: sunk to its shoulders, leaning west, leaning east (a
    # pointed one), and one broken off with its top in the grass before it; all heavy with moss
    def old(pointed=False, h=9.4):
        top = K.gable(3.4, 12.6, h, 4.4, 6.6, 9.4, OLD, rows=4) if pointed else [B((8 - w, h + a, 6.6), (8 + w, h + b, 9.4), OLD) for w, a, b in ((4.4, 0, 1.4), (3.6, 1.4, 2.6), (2.2, 2.6, 3.4))]
        return [B((3.4, -3, 6.6), (12.6, h, 9.4), {"*": OLD, "north": "cath_inscr_old"}, uv=face("cath_inscr_old", 3.4, 12.6, 0, h)), top,
                P((3.4, 0, 6.55), (12.6, h - 0.4, 6.55), MOSS, faces=("north",), uv={"north": (2, 1, 11.2, 12)}), P((3.4, 0, 9.45), (12.6, h - 2, 9.45), MOSS, faces=("south",), uv={"south": (4, 3, 13.2, 12)}),
                B((3.2, h + 0.6, 6.4), (6, h + 1.6, 9.6), MOSS), B((9.6, h - 1.4, 6.4), (12.8, h + 0.2, 9.6), MOSS)]

    def turf(*tufts):
        return [B((4, 0, 5.8), (12, 0.5, 10.2), "cath_earth")] + [bit((x, 0, z), (x + 1.6, 1.3, z + 1.3), 10) for x, z in tufts]
    o0 = move(old(), [0, -5.4, 0]) + turf((2.6, 9.8), (11.2, 5), (6.4, 4.6))
    o1 = turn(old(), "z", 22.5, (8, 0, 8)) + turf((2.4, 9.6), (11, 5))
    o2 = turn(old(True), "z", -22.5, (8, 0, 8)) + turf((11.8, 9.6), (3.2, 5))
    o3 = [B((3.4, 0, 6.6), (12.6, 5.6, 9.4), {"*": OLD, "north": "cath_inscr_old"}, uv=face("cath_inscr_old", 3.4, 12.6, 0, 5.6)),
          B((3.4, 5.6, 6.6), (8.6, 7, 9.4), OLD), B((3.4, 7, 6.6), (6, 8.2, 9.4), OLD), B((10.6, 5.6, 6.6), (12.6, 6.4, 9.4), OLD),            # the break
          P((3.4, 0, 6.55), (12.6, 5, 6.55), MOSS, faces=("north",), uv={"north": (2, 6, 11.2, 12)}), B((3.2, 7.4, 6.4), (5, 8.4, 9.6), MOSS),
          turn([B((4.6, 0, 1.4), (12.4, 1.5, 5), OLD), B((5.6, 0, 0.4), (11.4, 1.5, 1.4), OLD), B((6.4, 1.5, 1), (10.4, 1.7, 3.6), MOSS)], "y", 22.5, (8, 0, 3))] + turf((2.2, 9.8), (12.2, 2))   # its top, fallen
    block("headstone_old", "Old Headstone", [o0, o1, o2, o3], "variants", shape=(3, 0, 6, 13, 10, 10))

    # ---- the lesser markers: a poor man's board between two posts, a child's small stone with a posy, a footstone
    board = [[B((x, 0, 7.3), (x + 1.4, 8.6, 8.7), OV) for x in (2, 12.6)], [sq(8.6, 9.6, 0.9, WH, x + 0.7, 8) for x in (2, 12.6)], B((3.4, 3.6, 7.6), (12.6, 7.6, 8.4), WH),
             B((3, 7.6, 7.4), (13, 8.2, 8.6), OH), [bit((x, y, 7.5), (x + w, y + 0.5, 7.6), 4, faces=("north",)) for x, y, w in ((4.4, 6.2, 3), (8, 6.2, 3.4), (5, 4.8, 5.6))],
             B((4, 0, 4), (12, 0.8, 12.6), "cath_earth")]
    child = [B((4.4, 0, 6.4), (11.6, 1.2, 9.6), OLD), B((5.2, 1.2, 7), (10.8, 5.4, 9), {"*": ST, "north": "cath_inscr"}, uv={"north": (5, 3, 10.6, 7.2)}),
             B((5.8, 5.4, 7), (10.2, 6.4, 9), ST), B((6.8, 6.4, 7), (9.2, 7, 9), ST),
             P((5, 0.3, 1.6), (10, 0.3, 6.2), "cath_wreath", faces=("up",), uv={"up": (0, 0, 16, 16)}), bit((6.6, 0, 3), (8.4, 0.8, 4.8), 3)]
    foot = [B((5.4, 0, 6.6), (10.6, 4.6, 9.4), OLD), B((5.8, 4.6, 6.6), (10.2, 5.4, 9.4), OLD), B((6.2, 3.4, 6.5), (9.8, 3.9, 6.6), DK, faces=("north",)), P((5.4, 0, 6.55), (10.6, 2.4, 6.55), MOSS, faces=("north",), uv={"north": (3, 8, 8.2, 16)}),
            B((9.6, 4.6, 8.4), (10.6, 5.4, 9.4), MOSS)]
    block("grave_marker", "Grave Marker", [board, child, foot], "variants", shape=(3, 0, 6, 13, 9, 10))

    # ---- the grave cross of the faith: no cross, but its sign in stone on a shaft and three steps: the arch open below,
    # the flame standing in it
    y = 19
    gx = [B((1.6, 0, 1.6), (14.4, 2, 14.4), OLD), B((3.2, 2, 3.2), (12.8, 4, 12.8), ST), B((4.8, 4, 4.8), (11.2, 6, 11.2), OLD),
          B((6.4, 6, 6.6), (9.6, 13, 9.4), ST), B((6.8, 13, 6.8), (9.2, y, 9.2), ST), B((3.8, y, 6.4), (12.2, y + 1, 9.6), ST),
          K.sign(y + 1, 6.8, 9.2, ST),
          B((7.1, y + 1, 7.2), (8.9, y + 2, 8.8), OLD), B((6.7, y + 2, 7.2), (9.3, y + 4, 8.8), OLD), B((7.1, y + 4, 7.2), (8.9, y + 5.2, 8.8), OLD), B((7.5, y + 5.2, 7.2), (8.5, y + 6.4, 8.8), OLD),
          P((1.6, 0, 1.55), (14.4, 2, 1.55), MOSS, faces=("north",), uv={"north": (1, 14, 13.8, 16)}), P((6.4, 6, 6.55), (9.6, 10, 6.55), MOSS, faces=("north",), uv={"north": (4, 12, 7.2, 16)})]
    block("grave_cross", "Grave Cross", K.tall(gx), "tall", shape=(3, 0, 3, 13, 16, 13))

    # ---- the table tomb: an old slab on a low chest in the grass, its letters half gone, moss up its north side
    tt = [K.cut((0.6, 0, 3), (31.4, 1.4, 13), OLD), K.cut((2, 1.4, 4.2), (30, 8.4, 11.8), OLD), [B((x, 1.4, 3.8), (x + 2.2, 8.4, 12.2), ST) for x in (1.6, 14.9, 28.2)],
          K.cut((0.8, 8.4, 2.8), (31.2, 10, 13.2), {"*": OLD, "up": "cath_inscr_old"}), K.cut((1.6, 7.8, 3.6), (30.4, 8.4, 12.4), DK),
          [P((x0, 1.4, 4.15), (x1, 6.4, 4.15), MOSS, faces=("north",), uv={"north": (x0 % 16 * 0.5, 4, x0 % 16 * 0.5 + (x1 - x0), 16)}) for x0, x1 in ((3.8, 14.9), (17.1, 28.2))],
          bit((20, 10, 5), (22.4, 10.3, 6.8), 10), bit((9, 10, 9.6), (10.6, 10.25, 11), 10), B((24, 10, 8), (26.4, 10.4, 10.6), "cath_yew")]
    block("table_tomb", "Table Tomb", cells(flat(tt), 2, 0), "long", shape=(0, 0, 3, 16, 10, 13))

    # ---- the grave lantern: a light for the dead in a small stone house on a pillar
    lan = [rnd(0, 1.6, 4.6, OLD), rnd(1.6, 2.6, 3.4, ST), B((5.8, 2.6, 5.8), (10.2, 9, 10.2), {"*": ST, "north": K.CVS}), sq(9, 10, 3.4, ST), sq(8.4, 9, 2.8, DK),
           K.glow((5.4, 10, 5.4), (10.6, 14, 10.6)), [sq(10, 14, 0.5, ST, x, z) for x in (5.2, 10.8) for z in (5.2, 10.8)],
           sq(14, 15, 3.6, ST), sq(15, 16, 2.8, DK), sq(16, 17, 2, DK), sq(17, 18, 1.2, DK), K.finial(8, 18, 8, IR, 0.5),
           P((3.4, 0, 3.35), (12.6, 1.6, 3.35), MOSS, faces=("north",), uv={"north": (3, 14.4, 12.2, 16)})]
    block("grave_lantern", "Grave Lantern", [lan], shape=(4, 0, 4, 12, 16, 12), light=10)

    # ---- the mausoleum door: a leaf of bronze studded with iron in a frame of black stone, a grille in it to look in by,
    # a ring to pull it, the family's line of letters over it
    mdoor = [K.cut((0, 0, 6), (2, 28, 10), DK), K.cut((14, 0, 6), (16, 28, 10), DK), B((0, 28, 5.6), (16, 30.4, 10.4), DK), K.gable(0, 16, 30.4, 1.6, 5.6, 10.4, DK, rows=2),
             P((3, 28.4, 5.55), (13, 30, 5.55), "cath_inscr_dark", faces=("north",), uv={"north": (3, 3.6, 13, 5.2)}),
             K.cut((2, 0.6, 7.4), (14, 28, 8.6), K.BZ), B((2, 0, 7), (14, 0.6, 9), DK),
             [K.cut((2, y, 7.2), (14, y + 1.2, 8.8), IR) for y in (3, 13.6, 25.4)], [bit((x, y + 0.3, 7.05), (x + 0.6, y + 0.9, 7.2), 0, faces=("north",)) for y in (3, 13.6, 25.4) for x in (3, 6, 10.4, 13)],
             P((5, 17, 7.35), (11, 23, 7.35), "soot", faces=("north",)), P((5, 17, 7.3), (11, 23, 7.3), "cath_grille", faces=("north",)),
             B((4.6, 16.6, 7.1), (11.4, 17, 7.5), IR), B((4.6, 23, 7.1), (11.4, 23.4, 7.5), IR), B((4.6, 17, 7.1), (5, 23, 7.5), IR), B((11, 17, 7.1), (11.4, 23, 7.5), IR),
             B((7.6, 8, 6.9), (8.4, 28, 7.4), IR), B((10, 9.6, 6.6), (12, 10, 7.4), IR), B((10, 7.6, 6.6), (12, 8, 7), IR), B((10, 8, 6.6), (10.4, 9.6, 7), IR), B((11.6, 8, 6.6), (12, 9.6, 7), IR)]
    block("mausoleum_door", "Mausoleum Door", K.tall(mdoor), "tall", shape=(0, 0, 6, 16, 16, 10))

    # ---- yew and wreaths: a clipped yew in a tub; a wreath of yew and white flowers on a stand; a wreath laid down
    YEW = "cath_yew"
    tub = [rnd(0, 5.6, 4.6, {"*": OV, "up": "cath_earth"}), rnd(1, 1.8, 4.8, IR), rnd(4, 4.8, 4.8, IR), sq(5.6, 7.4, 0.8, OV),
           rnd(7.4, 10.4, 5.4, YEW), rnd(10.4, 14, 4.8, YEW), rnd(14, 17.4, 4, YEW), rnd(17.4, 20.4, 3, YEW), rnd(20.4, 22.6, 2, YEW), sq(22.6, 24, 0.9, YEW), rnd(6.6, 7.4, 4.4, YEW)]
    easel = [turn(B((7.5, 0, 6), (8.5, 14.6, 7), OV), "z", 22.5, (8, 14, 6.5)), turn(B((7.5, 0, 6), (8.5, 14.6, 7), OV), "z", -22.5, (8, 14, 6.5)),
             turn(B((7.5, 0, 7), (8.5, 14.6, 8), OV), "x", -22.5, (8, 14, 7.5)), B((3.6, 4.6, 5.9), (12.4, 5.4, 6.7), OV),
             turn([P((2, 3.4, 5.6), (14, 15.4, 5.6), "cath_wreath", faces=NS, uv={f: (0, 0, 16, 16) for f in NS}),
                   B((4.4, 10.8, 5.2), (6, 12.6, 5.9), YEW), B((10, 6.4, 5.2), (11.6, 8.4, 5.9), YEW), B((9.6, 11.6, 5.2), (11.2, 13, 5.9), YEW), B((4.8, 6.2, 5.2), (6.2, 7.8, 5.9), YEW),
                   bit((7.2, 13.4, 5.1), (8.6, 14.6, 5.6), 3), bit((3.2, 8.4, 5.1), (4.4, 9.6, 5.6), 3), bit((11.8, 9, 5.1), (13, 10.2, 5.6), 3)], "x", 22.5, (8, 3.4, 5.6))]
    laid = [P((2, 0.2, 2), (14, 0.2, 14), "cath_wreath", faces=("up",), uv={"up": (0, 0, 16, 16)}),
            [B((x, 0, z), (x + 1.8, 1.2, z + 1.8), YEW) for x, z in ((2.6, 6.4), (11.6, 7), (4, 3.4), (9.6, 3), (4.2, 10.6), (10.6, 10.4), (7, 2.2))],
            [bit((x, 0.6, z), (x + 1.2, 1.6, z + 1.2), 3) for x, z in ((6.2, 2.6), (2.8, 8.6), (11.8, 5), (9, 11.4))],
            sq(0, 2.4, 1.1, BT, 8, 8, uv=K.pat(7)), K.candle(8, 0.4, 8, 2.6, 0.9, lit=False)]
    block("yew", "Yew and Wreaths", [tub, easel, laid], "variants", shape=(3, 0, 3, 13, 16, 13))


# ---------------------------------------------------------------- pictures and checks

VIEWS = {"front": (-0.55, 0.5, -1.0), "right": (0.75, 0.55, -1.0), "back": (0.6, 0.6, 1.0), "above": (-0.5, 1.3, -1.0), "low": (-0.4, 0.22, -1.0)}


def _scenes(kind):
    """name -> cells (x, y, z, part, turn) of a picture of a piece of this kind."""
    if kind in ("tall", "tall3", "tall4"):
        n = {"tall": 2, "tall3": 3, "tall4": 4}[kind]
        return {"": [(0, k, 0, k, 0) for k in range(n)]}
    if kind == "run":
        return {"": [(0, 0, 0, 0, 0)], "3": [(0, 0, 0, 1, 0), (1, 0, 0, 2, 0), (2, 0, 0, 3, 0)]}
    if kind == "variants":
        return {str(i): [(0, 0, 0, i, 0)] for i in range(4)}
    if kind == "long":
        return {"": [(0, 0, 0, 0, 0), (1, 0, 0, 1, 0)]}
    if kind == "long2":
        return {"": [(0, 0, 0, 0, 0), (1, 0, 0, 1, 0)], "b": [(0, 0, 0, 2, 0), (1, 0, 0, 3, 0)]}
    if kind == "quad":
        return {"": [(0, 0, 0, 0, 0), (0, 1, 0, 1, 0), (1, 0, 0, 2, 0), (1, 1, 0, 3, 0)]}
    if kind == "hang":
        return {"": [(0, 1, 0, 0, 0)]}
    if kind == "bell":                                              # with the floor of the four cells it hangs over
        return {"": [(0, 0, 0, 0, 0), (1, 0, 0, 9, 0), (0, 0, 1, 9, 0), (1, 0, 1, 9, 0)]}
    return {"": [(0, 0, 0, 0, 0)]}


def _draw(F, rm, mats, cells_, view, wall=False, size=300):
    """cells_: (id, x, y, z, part, turn). A picture from ``view`` (the way to the camera)."""
    import numpy as np
    names, imgs, quads = [], [], []

    def tex(n, img):
        if n not in names:
            names.append(n)
            imgs.append(img)
        return names.index(n)
    floor, stone = tex("#floor", Image.new("RGBA", (2, 2), (150, 140, 120, 255))), tex("#wall", Image.new("RGBA", (2, 2), (112, 110, 112, 255)))
    for bid, cx, cy, cz, part, turn in cells_:
        b = F.blocks[bid]
        for el in b["parts"][part] if part < len(b["parts"]) else ():   # a part it has not: only the cell's floor
            for _, pos, uv, t in rm.element_faces(el, {n: n for n in F.used(b["parts"][part], b["extra"])}):
                p = np.array(pos, dtype=float).reshape(4, 3)
                for _ in range(turn // 90):
                    p = np.stack([16 - p[:, 2], p[:, 1], p[:, 0]], axis=1)
                quads.append((tex(t, mats[t]), p + np.array([cx, cy, cz]) * 16, uv))
        x, z = cx * 16, cz * 16
        if cy == 0 or wall:
            quads.append((floor, np.array([[x, -0.05, z], [x + 16, -0.05, z], [x + 16, -0.05, z + 16], [x, -0.05, z + 16]], dtype=float), [0, 0, 1, 0, 1, 1, 0, 1]))
        if wall:
            y = cy * 16
            quads.append((stone, np.array([[x, y, z + 16.05], [x + 16, y, z + 16.05], [x + 16, y + 16, z + 16.05], [x, y + 16, z + 16.05]], dtype=float), [0, 0, 1, 0, 1, 1, 0, 1]))

    def basis(cam):
        f = -np.array(cam, dtype=float) / np.linalg.norm(cam)
        r = np.cross(f, [0.0, 1.0, 0.0])
        r /= np.linalg.norm(r)
        return np.stack([r, np.cross(r, f), f])
    R = basis((-1.0, 0.85, -1.0)).T @ basis(view)                 # turns the scene so that render_thumb's own camera sees it from ``view``
    return rm.render_thumb([(t, (p @ R.T).reshape(-1).tolist(), uv) for t, p, uv in quads], imgs, size=size, ss=2)


def _load():
    import sys
    from pathlib import Path
    sys.path.insert(0, str(Path(__file__).parent))
    import gen_castle_furniture as G
    F = G.load()
    mats = dict(F.mats)
    p = G.A / "textures/block/capital/cath_sigil.png"
    mats["sigil"] = Image.open(p).convert("RGBA") if p.exists() else Image.new("RGBA", (16, 16), (226, 216, 196, 255))
    return G, F, mats, sys.modules["castle_furniture_cathedral"]


def pictures(out, only):
    """A strip a piece (front, right and back, then its other forms), a strip a group, and sheets of twelve pieces, each
    from the front and from the right. Nothing is written but into ``out``."""
    from pathlib import Path
    import registry_models as rm_
    G, F, mats, me = _load()
    rm = rm_
    out = Path(out)
    out.mkdir(parents=True, exist_ok=True)
    T = 310

    def strip(tiles, path):
        img = Image.new("RGB", (len(tiles) * T, T + 20), (58, 54, 60))
        d = ImageDraw.Draw(img)
        for n, (label, t) in enumerate(tiles):
            img.paste(t, (n * T + 5, 5), t)
            d.text((n * T + 9, T + 2), label, fill=(240, 230, 200))
        img.save(path)
    sheet = []
    for bid, (kind, wall) in me.PREVIEW.items():
        name = bid[len(PRE):]
        if only and name not in only:
            continue
        n = len(F.blocks[bid]["parts"])
        scenes = {k: [(bid, *c) for c in cs] for k, cs in _scenes(kind).items() if any(c[3] < n for c in cs)}
        first = next(iter(scenes))
        tiles = [((k + " " + v).strip(), _draw(F, rm, mats, cs, VIEWS[v], wall)) for k, cs in scenes.items()
                 for v in (("front", "right") if k == first and wall else ("front", "right", "back") if k == first else ("front",))]
        strip(tiles, out / f"{name}.png")
        big = max(scenes.values(), key=len) if kind == "run" else scenes[first]
        sheet.append((name, [_draw(F, rm, mats, big, VIEWS[v], wall) for v in ("front", "right")] if big is not scenes[first] else [tiles[0][1], tiles[1][1]]))
    for name, cs in me.GROUPS.items():
        if only and name not in only and not any(c[0][len(PRE):] in only for c in cs):
            continue
        tiles = [(name + " " + v, _draw(F, rm, mats, cs, VIEWS[v], size=460)) for v in ("front", "right", "back")]
        img = Image.new("RGB", (3 * 470, 490), (58, 54, 60))
        d = ImageDraw.Draw(img)
        for n, (label, t) in enumerate(tiles):
            img.paste(t, (n * 470 + 5, 5), t)
            d.text((n * 470 + 9, 472), label, fill=(240, 230, 200))
        img.save(out / f"group_{name}.png")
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
                d.line([(x + 2 * T - 1, y), (x + 2 * T - 1, y + T + 20)], fill=(84, 80, 88))
            img.save(out / f"sheet_{s // 12 + 1:02d}.png")
    print(f"{len(sheet)} pieces and {len(me.GROUPS)} groups drawn to {out}")


def check():
    """The models' own rules (always): boxes in bounds and the right way round, uv in the tile, every texture known, at
    most four parts, a sane shape, light only where something burns, no cath_ texture unused. And, if the generator has
    written the set: blockstates, models, textures, item, loot, lang, tag and the generated list."""
    import json
    import re
    G, F, mats, me = _load()
    ids = [b for b in F.blocks if b.startswith(PRE)]
    assert ids and set(ids) == set(me.PREVIEW), set(ids) ^ set(me.PREVIEW)
    boxes = glowing = 0
    for bid in ids:
        b = F.blocks[bid]
        assert 1 <= len(b["parts"]) <= 4, bid
        s = b["shape"]
        assert all(0 <= v <= 16 for v in s) and all(s[k] < s[k + 3] for k in range(3)), (bid, s)
        burns = False
        for i, els in enumerate(b["parts"]):
            assert els, (bid, i)
            assert len(els) <= 400, (bid, i, len(els))
            for n in F.used(els, b["extra"]):
                assert n in mats, (bid, n)
            for e in els:
                boxes += 1
                assert all(-16 <= v <= 32 for v in e["from"] + e["to"]) and all(a <= c for a, c in zip(e["from"], e["to"])), (bid, i, e)
                assert sum(a < c for a, c in zip(e["from"], e["to"])) >= 2, (bid, i, e)
                assert all(0 <= v <= 16 for f in e["faces"].values() for v in f["uv"]), (bid, i, e)
                if e.get("shade") is False and b["light"]:
                    burns = True
                    glowing += 1
        assert bool(b["light"]) == burns or not b["light"], bid + ": lit, but nothing in it burns"
    for g, cs in me.GROUPS.items():
        for c in cs:
            assert c[0] in F.blocks and c[4] < len(F.blocks[c[0]]["parts"]), (g, c)
    own = sorted(n for n in F.mats if n.startswith("cath_"))
    unused = [n for n in own if not any(n in F.used(p, F.blocks[bid]["extra"]) for bid in ids for p in F.blocks[bid]["parts"])]
    print(f"{len(ids)} pieces, {sum(len(F.blocks[b]['parts']) for b in ids)} models, {boxes} boxes, {len(own)} own textures "
          f"({len(unused)} unused: {unused}), {glowing} glowing boxes: the models are sound")
    if not (G.A / f"blockstates/{ids[0]}.json").exists():
        print("the generator has not written the set yet: no files to check")
        return
    lang = json.loads((G.A / "lang/en_us.json").read_text(encoding="utf-8"))
    axe = json.loads((G.D / "minecraft/tags/block/mineable/axe.json").read_text(encoding="utf-8"))["values"]
    java = (G.ROOT / "src/main/java/com/mechanical/capital/CapitalFurnitureList.java").read_text(encoding="utf-8")
    listed = {d[0]: d for d in re.findall(r'new Def\("(\w+)", new double\[\] \{([^}]*)\}, (\d+), (true|false), (\d)\)', java)}
    models = 0
    for bid in ids:
        b = F.blocks[bid]
        state = json.loads((G.A / f"blockstates/{bid}.json").read_text(encoding="utf-8"))
        assert len(state["variants"]) == 16, bid
        used = sorted({v["model"] for v in state["variants"].values()})
        assert len(used) == len(b["parts"]), bid
        for m in used:
            model = json.loads((G.A / f"models/{m[11:]}.json").read_text(encoding="utf-8"))
            models += 1
            for key, t in model["textures"].items():
                assert t.startswith("mechanical:block/") and (G.A / f"textures/{t[11:]}.png").exists(), (m, key, t)
            for e in model["elements"]:
                assert all(f["texture"][1:] in model["textures"] for f in e["faces"].values()), (m, e)
                assert "light_emission" not in e or e.get("shade") is False and b["light"] > 0, (m, e)
        for p in (G.A / f"items/{bid}.json", G.D / f"mechanical/loot_table/blocks/{bid}.json"):
            json.loads(p.read_text(encoding="utf-8"))
        assert lang.get(f"block.mechanical.{bid}") == b["name"], bid
        assert "mechanical:" + bid in axe, bid
        d = listed[bid]
        assert [float(v) for v in d[1].split(",")] == [float(v) for v in b["shape"]] and int(d[2]) == b["light"] and int(d[4]) == len(b["parts"]), d
        assert (d[3] == "true") == b["collide"], d
    print(f"{models} written models, their textures, items, loot, lang, tag and CapitalFurnitureList: all there")


if __name__ == "__main__":
    import sys
    if "--check" in sys.argv:
        check()
    else:
        pictures(sys.argv[1], set(sys.argv[2:]))
