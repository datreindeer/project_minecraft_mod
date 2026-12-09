"""The Library's furniture, the hall's share: its lights, the reading hall, the open timber stairs and the doors.
A scholar's house: dark oak, brass, green leather and baize, parchment, honey stone. No blue, no crimson, no purple.
Everything faces north (front to z = 0, the wall of a wall piece behind z = 16); left is west (x = 0). The textures are
this file's own (``lib_``); the kit of boxes is the Cathedral's.

  python scripts/castle_furniture_library.py <dir> [name ...]   pictures of the set: a strip a piece, sheet_NN.png
  python scripts/castle_furniture_library.py --check            the models' own rules

Forms: single part 0 . tall n: part k the k-th cell from the floor . run east-west: part 0 alone, 1 west end, 2 middle,
3 east end . long: part 0 west, 1 east . variants: each part another piece.

The pieces (id without ``castle_library_``; * = lit; w = wants a wall behind; h = hangs):
  lights      chandelier* tall h (lit part 0, the lower) . chain h . hanging_lamp* h . pier_lamp* w . wall_lantern* w .
              lamp_standard* tall 3 (lit part 2; 0 and 2 alone are a short lamp)
  hall        reading_table run . reading_table_lamp* (a middle of the table) . reading_bench run . alcove_desk* w .
              stool . chair (the sitter faces north) . armchair . ladder tall 3 w . librarian_desk* run (lit 2 and 0;
              the public stands north) . catalogue tall . card_index . book_trolley . book_pile variants 4 . lectern .
              globe . great_globe tall . clock tall w . bust variants 3 . runner run . rug variants 3 (0 field, 1 the
              border north, 2 north and west) . window_seat run w . notice_board long w
  stairs      stair_string variants 3 (under a stair block: 0 both sides, 1 west, 2 east) . stair_rail variants 3
              (over one, the same) . newel
  doors       door tall 3 . strongroom_door tall 3 . gate tall (all open: a leaf flat against the east side, z -4..20,
              the same front to back, so that turned half round it is the other leaf)
"""
import math

from PIL import Image, ImageDraw

import castle_furniture_cathedral as C
from castle_furniture_arcane import _cloth, _patches, _tex
from castle_furniture_hall import flat
from castle_furniture_melee import _wood

PRE = "castle_library_"
NS, WE, UD = ("north", "south"), ("west", "east"), ("down", "up")
SIDES = NS + WE
_mix = C._mix
OAK = [(30, 21, 13), (42, 29, 18), (55, 38, 23), (69, 48, 29), (84, 59, 36), (100, 71, 44)]
BRS = [(92, 66, 22), (134, 100, 34), (176, 140, 54), (214, 182, 88), (240, 220, 140)]
LEA = [(28, 58, 40), (44, 84, 58), (66, 110, 78)]
PAR = [(190, 168, 124), (226, 208, 166), (240, 228, 196)]
INK_C, OXB_C = (58, 44, 36), (124, 38, 30)
IRO = [(36, 36, 42), (62, 62, 68), (104, 104, 114)]
HON = [(150, 118, 70), (174, 141, 88), (194, 162, 106), (210, 180, 124), (223, 196, 143), (234, 210, 162)]

# the patches of lib_bits: 0 gilt 1 dark brass 2 oxblood 3 bottle green / 4 tan 5 ochre 6 black-brown 7 vellum /
# 8 ink 9 parchment 10 iron 11 dark oak / 12 copper 13 feather 14 shadow 15 green glass
BITS = [(214, 182, 88), (134, 100, 34), (124, 38, 30), (42, 74, 54), (110, 78, 40), (150, 124, 70), (70, 60, 46), (196, 182, 150),
        (58, 44, 36), (226, 208, 166), (62, 62, 68), (42, 29, 18), (154, 106, 70), (236, 232, 220), (22, 16, 12), (70, 150, 100)]
GILT, DBR, OXB, BGR, TAN, OCH, BLK, VEL, INK, PCH, IRN, DOK, COP, WHT, SHD, GLS = range(16)
COVERS = (OXB, BGR, TAN, OCH, BLK, VEL)


# ---------------------------------------------------------------- textures

def _metal(base, dark, light):
    """Cast and polished metal: smooth, faint rings from its turning."""
    def fn(x, y, r):
        g = math.sin(y * 0.8 + math.sin(x * 0.4) * 0.8)
        return _mix(base, light, 0.5) if g > 0.86 else _mix(base, dark, 0.4) if g < -0.9 else base
    return fn


def _plate(x, y, r):
    """Iron plates, eight across: a dark seam, a rivet in each corner."""
    u, v = x % 8, y % 8
    if u == 0 or v == 0:
        return IRO[0]
    if u in (2, 6) and v in (2, 6):
        return IRO[2]
    if u in (3, 7) and v in (3, 7):
        return _mix(IRO[0], IRO[1], 0.4)
    return _mix(IRO[1], IRO[2], 0.25) if (x * 3 + y * 5) % 7 == 0 else IRO[1]


def _leather(x, y, r):
    """Green hide: even, a crease here and there, a worn shine."""
    k = (x * 7 + y * 13) % 31
    return LEA[0] if k == 0 else _mix(LEA[1], LEA[2], 0.5) if k in (11, 12) else LEA[1]


def _button(x, y, r):
    """Buttoned leather: a button every four across and down by turns, the hide drawn in to each."""
    u, v = x % 8, y % 8
    if (u, v) in ((0, 0), (4, 4)):
        return (18, 40, 28)
    if (u, v) in ((1, 1), (7, 7), (1, 7), (7, 1), (3, 3), (5, 5), (3, 5), (5, 3)):
        return LEA[0]
    return _mix(LEA[1], LEA[2], 0.6) if (u, v) in ((2, 6), (6, 2), (1, 0), (5, 4)) else LEA[1]


def _parch(x, y, r):
    k = (x * 7 + y * 11 + (x ^ y)) % 19
    return PAR[0] if k < 2 else PAR[2] if k > 15 else PAR[1]


def _page(x, y, r):
    """An open book's two leaves: lines of writing, a red initial, the gutter between them."""
    if x in (7, 8):
        return PAR[0]
    if (x, y) in ((1, 2), (2, 2), (1, 3), (2, 3)):
        return OXB_C
    if y % 2 == 0 and 2 <= y <= 13 and x not in (0, 6, 9, 15) and (x * 7 + y * 3) % 11:
        return _mix(PAR[1], INK_C, 0.62)
    return PAR[2] if (x + y) % 5 == 0 else PAR[1]


def _note(x, y, r):
    """A written notice: a heading, lines under it, a mark at its foot."""
    if y == 2 and 3 <= x <= 12:
        return INK_C
    if y in (5, 7, 9, 11) and 2 <= x <= 13 and (x * 5 + y * 3) % 7:
        return _mix(PAR[1], INK_C, 0.6)
    if y == 13 and 9 <= x <= 12:
        return OXB_C
    return PAR[0] if x in (0, 15) or y in (0, 15) else PAR[2] if (x + y * 3) % 7 == 0 else PAR[1]


def _glow(x, y, r):
    return _mix((255, 246, 214), (255, 226, 150), min(1.0, math.hypot(x - 7.5, y - 7.5) / 9))


def _glass(x, y, r):
    """A green glass shade: a sheen across it, a glint."""
    if (x * 7 + y * 13) % 37 == 0:
        return (112, 184, 134)
    return (70, 150, 100) if (x + y) % 8 == 0 else _mix((40, 110, 72), (70, 150, 100), 0.35) if (x + y) % 8 == 1 else (40, 110, 72)


def _stone(base, dark, light):
    def fn(x, y, r):
        g = math.sin(x * 0.8 + y * 0.45) + math.sin(y * 1.2 - x * 0.5)
        c = light if g > 1.3 else _mix(base, dark, 0.5) if g < -1.4 else base
        return dark if (x * 7 + y * 13) % 43 == 0 else c
    return fn


def _map(x, y, r):
    """A terrestrial globe's gores: broad sepia lands with a darker coast on parchment seas."""
    t = math.pi / 8
    g = math.sin((x + 2) * t) * math.cos(y * t) + 0.5 * math.sin((x + y) * t + 1)
    return (176, 138, 88) if g > 0.62 else (132, 96, 58) if g > 0.45 else PAR[1]


def _dial(x, y, r):
    """The clock's dial: brass spandrels, a pale chapter ring with twelve ticks, two hands."""
    px, py = x + 0.5, y + 0.5
    d, a = math.hypot(px - 8, py - 8), math.atan2(px - 8, 8 - py)
    if d > 7.4:
        return BRS[1] if (x + y) % 3 else BRS[0]
    if d < 1.1 or x == 8 and 3 <= y <= 8 or (x, y) in ((9, 9), (10, 9), (10, 10), (11, 10)):
        return INK_C
    if d > 5.2:
        return INK_C if abs(a / (math.pi / 6) - round(a / (math.pi / 6))) < 0.17 and d < 6.9 else BRS[4]
    return BRS[3] if d > 4.5 else BRS[2] if (x * 3 + y * 5) % 7 == 0 else BRS[3]


def _cards(x, y, r):
    """Index cards on edge, seen from over them: a tan guide card every so many."""
    if y % 6 == 2:
        return (110, 78, 40) if 3 <= x <= 7 or y % 12 == 2 and x >= 10 else (150, 124, 70)
    return PAR[1] if y % 2 else PAR[0]


def _cork(x, y, r):
    k = (x * 7 + y * 13 + (x ^ y) * 3) % 17
    return (112, 80, 48) if k < 3 else (168, 128, 82) if k > 14 else (142, 104, 64)


def _field(x, y):
    """The carpet's field: a small lozenge every eight, an oxblood eye in each, a knot of ochre between four."""
    u, v = abs(x % 8 - 3.5), abs(y % 8 - 3.5)
    if u + v == 3:
        return LEA[2]
    if u + v == 1:
        return OXB_C
    if u == 3.5 and v == 3.5:
        return (150, 124, 70)
    return LEA[0] if (x + y) % 2 else (33, 64, 44)


def _carpet(dist, border):
    """The carpet with its border where ``dist(x, y)`` (how far from the edge) is small."""
    def fn(x, y, r):
        d = dist(x, y)
        return border[max(0, d)] if d < len(border) else _field(x, y)
    return fn


RUGB = [(18, 40, 28), PAR[1], OXB_C, (96, 28, 22), PAR[0]]             # a rug's border from its edge inwards
RUNB = [(18, 40, 28), PAR[1], OXB_C, PAR[0]]                           # the runner's, narrower


def _textures():
    oak, worn = _tex(_wood(OAK[2], OAK[0], OAK[3]), 1101, 2), _tex(_wood(OAK[4], OAK[2], OAK[5]), 1102, 2)
    return {"lib_oak_h": oak, "lib_oak_v": oak.transpose(Image.ROTATE_90), "lib_worn_h": worn, "lib_worn_v": worn.transpose(Image.ROTATE_90),
            "lib_board_v": _tex(_wood(OAK[3], OAK[0], OAK[4], 4), 1103, 2).transpose(Image.ROTATE_90),
            "lib_brass": _tex(_metal(BRS[2], BRS[1], BRS[3]), 1104, 2), "lib_iron": _tex(_metal(IRO[1], IRO[0], IRO[2]), 1105, 2),
            "lib_plate": _tex(_plate, 1106, 2), "lib_leather": _tex(_leather, 1107, 3), "lib_button": _tex(_button, 1108, 2),
            "lib_baize": _tex(_cloth((52, 100, 62), (38, 78, 48), (70, 122, 80)), 1109, 3), "lib_felt": _tex(_cloth(LEA[0], (18, 40, 28), LEA[1]), 1110, 3),
            "lib_parch": _tex(_parch, 1111, 3), "lib_page": _tex(_page, 1112, 2), "lib_note": _tex(_note, 1113, 2),
            "lib_glow": _tex(_glow, 1114, 0), "lib_glass": _tex(_glass, 1115, 2),
            "lib_stone": _tex(_stone(HON[2], HON[1], HON[3]), 1116, 3), "lib_stone_d": _tex(_stone(HON[1], HON[0], HON[2]), 1117, 3),
            "lib_map": _tex(_map, 1118, 1), "lib_dial": _tex(_dial, 1119, 1), "lib_cards": _tex(_cards, 1120, 2), "lib_cork": _tex(_cork, 1121, 3),
            "lib_rug": _tex(_carpet(lambda x, y: 99, RUGB), 1122, 2), "lib_rug_n": _tex(_carpet(lambda x, y: y, RUGB), 1122, 2),
            "lib_rug_nw": _tex(_carpet(lambda x, y: min(x, y), RUGB), 1122, 2),
            "lib_runner": _tex(_carpet(lambda x, y: min(y - 1, 14 - y), RUNB), 1123, 2),
            "lib_runner_w": _tex(_carpet(lambda x, y: min(y - 1, 14 - y, x - 1), RUNB), 1123, 2),
            "lib_fringe": _tex(lambda x, y, r: (PAR[1] if y % 4 else PAR[0]) if y % 2 else None, 1124, 2), "lib_bits": _patches(BITS)}


# ---------------------------------------------------------------- the kit

PREVIEW = {}        # id -> (kind, wall): how the pictures show the piece
GROUPS = {}         # name -> cells (id, x, y, z, part, turn): pieces shown together, as they are set
OH, OV, WH, WV, BD = "lib_oak_h", "lib_oak_v", "lib_worn_h", "lib_worn_v", "lib_board_v"
BR, IR, PL = "lib_brass", "lib_iron", "lib_plate"
LE, BU, BA, FE = "lib_leather", "lib_button", "lib_baize", "lib_felt"
SN, SD, GS, GL = "lib_stone", "lib_stone_d", "lib_glass", "lib_glow"
PA, PG, NO = "lib_parch", "lib_page", "lib_note"


def _kit(F):
    K = C._kit(F)
    B, rnd, sq = K.B, K.rnd, K.sq

    def block(bid, name, parts, kind="single", wall=False, **kw):
        PREVIEW[PRE + bid] = (kind, wall)
        F.block(PRE + bid, "Library " + name, [flat(p) for p in parts], **kw)

    def bit(lo, hi, i, **kw):
        return B(lo, hi, "lib_bits", uv=K.pat(i), **kw)

    def brnd(y0, y1, r, i, cx=8, cz=8, **kw):
        """A round of a patch of lib_bits."""
        return rnd(y0, y1, r, "lib_bits", cx, cz, uv=K.pat(i), **kw)

    def glow(lo, hi):
        return B(lo, hi, GL, shade=False)

    def about(axis):
        """A round lying along x (or z): (a0, a1, the middle's two other coordinates, r, material)."""
        def fn(a0, a1, p, q, r, mat, **kw):
            h = r * 0.4142

            def bx(dp, dq, rot):
                lo, hi = ((a0, p - dp, q - dq), (a1, p + dp, q + dq)) if axis == "x" else ((p - dp, q - dq, a0), (p + dp, q + dq, a1))
                return B(lo, hi, mat, rot=rot, **kw)
            o = (a0, p, q) if axis == "x" else (p, q, a0)
            return [bx(h, r, None), bx(r, h, None), bx(h, r, (axis, 45, o)), bx(r, h, (axis, 45, o))]
        return fn

    def leg(cx, cz, h, y=0.0, r=1.0, mat=OV):
        """A turned leg: a foot, a ball, a neck, a long swell, a ring, a square block for the rails."""
        prof = [(0, 0.08, 0.75, 0), (0.08, 0.18, 1.15, 1), (0.18, 0.25, 0.65, 0), (0.25, 0.6, 1.08, 1), (0.6, 0.66, 0.65, 0), (0.66, 0.74, 1.15, 0), (0.74, 1, 1.0, 0)]
        return [(rnd if round_ else sq)(y + a * h, y + b * h, k * r, mat, cx, cz) for a, b, k, round_ in prof]

    def panel(face, a0, a1, y0, y1, p, fw=1.0, d=0.4, field=OV):
        """A raised and fielded panel on the face ``face`` (n, s, w, e) of a carcase whose surface there is at p: a frame
        of stiles and rails d proud of it, a field raised within; a0..a1 along the face."""
        s = -1 if face in "nw" else 1

        def bx(aa, ab, ya, yb, t, m):
            q0, q1 = sorted((p, p + s * t))
            return B((aa, ya, q0), (ab, yb, q1), m) if face in "ns" else B((q0, ya, aa), (q1, yb, ab), m)
        return [bx(a0, a1, y0, y0 + fw, d, OH), bx(a0, a1, y1 - fw, y1, d, OH), bx(a0, a0 + fw, y0 + fw, y1 - fw, d, OV), bx(a1 - fw, a1, y0 + fw, y1 - fw, d, OV),
                bx(a0 + fw + 0.5, a1 - fw - 0.5, y0 + fw + 0.5, y1 - fw - 0.5, d * 0.7, field)]

    def links(cx, cz, y0, y1, mat=BR):
        """A chain hanging from y1 to y0: links by turns across x and across z."""
        n = max(1, round((y1 - y0) / 2))
        p, out = (y1 - y0) / n, []
        for i in range(n):
            a, b = max(y0, y0 + i * p - 0.3), min(y1, y0 + (i + 1) * p + 0.3)
            for (u0, u1), (v0, v1), (w0, w1) in (((-0.8, -0.4), (a, b), (-0.2, 0.2)), ((0.4, 0.8), (a, b), (-0.2, 0.2)),
                                                 ((-0.4, 0.4), (a, a + 0.4), (-0.2, 0.2)), ((-0.4, 0.4), (b - 0.4, b), (-0.2, 0.2))):
                out.append(B((cx + u0, v0, cz + w0), (cx + u1, v1, cz + w1), mat) if i % 2 else B((cx + w0, v0, cz + u0), (cx + w1, v1, cz + u1), mat))
        return out

    def book(x0, z0, x1, z1, y, i, h=1.2, a=0, spine="w"):
        """A book lying at y: two boards, its spine on the side named, the leaves' edges within; ``a``: turned so much."""
        t = 0.2
        k, far = {"w": (0, 0), "e": (0, 1), "n": (2, 0), "s": (2, 1)}[spine]
        lo, hi, slo, shi = [x0 + 0.2, y + t, z0 + 0.2], [x1 - 0.2, y + h - t, z1 - 0.2], [x0, y, z0], [x1, y + h, z1]
        if far:
            slo[k] = shi[k] - 0.3
        else:
            shi[k] = slo[k] + 0.3
        els = [bit((x0, y, z0), (x1, y + t, z1), i), bit((x0, y + h - t, z0), (x1, y + h, z1), i), bit(slo, shi, i), bit(lo, hi, VEL)]
        return K.turn(els, "y", a, ((x0 + x1) / 2, y, (z0 + z1) / 2)) if a else els

    def open_book(x0, z0, x1, z1, y, i=OXB, ribbon=False, corners=False):
        """A book lying open at y, its head to the south: the boards, two blocks of leaves, the writing on them."""
        mx = (x0 + x1) / 2

        def leaves(xa, xb, h, u):
            return B((xa, y + 0.25, z0 + 0.3), (xb, y + h, z1 - 0.3), {"*": "lib_bits", "up": PG}, uv=dict(K.pat(VEL), up=(u, 0, u + 8, 16)))
        els = [bit((x0, y, z0), (x1, y + 0.25, z1), i), leaves(x0 + 0.3, mx, 0.8, 0), leaves(mx, x1 - 0.3, 0.7, 8)]
        if ribbon:
            els += [bit((mx - 0.3, y + 0.8, z0 + 1.5), (mx + 0.3, y + 0.84, z1 - 0.3), OXB, faces=("up",) + SIDES),
                    bit((mx - 0.3, y + 0.1, z0 - 1.2), (mx + 0.3, y + 0.2, z0 + 0.4), OXB)]
        if corners:
            els += [B((x, y - 0.02, z), (x + 0.9, y + 0.3, z + 0.9), BR) for x in (x0 - 0.1, x1 - 0.8) for z in (z0 - 0.1, z1 - 0.8)]
        return els

    def quill(x, y, z, a=22.5):
        """A quill lying at y, its nib to the north."""
        return K.turn([bit((x - 0.1, y, z), (x + 0.1, y + 0.15, z + 1.4), INK), bit((x - 0.35, y, z + 1.4), (x + 0.35, y + 0.2, z + 5), WHT)], "y", a, (x, y, z + 2.5))

    def oil_lamp(cx, y, cz, h=3.2):
        """A brass oil lamp: its font, the burner, a glowing glass chimney."""
        return [rnd(y, y + 0.9, 1.5, BR, cx, cz), sq(y + 0.9, y + 1.5, 0.7, BR, cx, cz), rnd(y + 1.5, y + 1.5 + h, 1.0, GL, cx, cz, shade=False),
                sq(y + 1.2 + h, y + 1.5 + h, 0.9, BR, cx, cz, faces=SIDES)]

    def desk_lamp(cx, y, cz, h=7.0):
        """A small brass lamp under a green glass shade, the glow under it."""
        return [rnd(y, y + 0.6, 1.8, BR, cx, cz), rnd(y + 0.6, y + 1.2, 1.0, BR, cx, cz), sq(y + 1.2, y + h - 2.6, 0.4, BR, cx, cz),
                rnd(y + h - 3.6, y + h - 2, 1.1, GL, cx, cz, shade=False), rnd(y + h - 2.4, y + h - 1.5, 3.0, GS, cx, cz), rnd(y + h - 1.5, y + h - 0.7, 2.2, GS, cx, cz),
                rnd(y + h - 0.7, y + h - 0.2, 1.2, BR, cx, cz), sq(y + h - 0.2, y + h, 0.4, BR, cx, cz)]

    def cards(lo, hi):
        """A block of index cards on edge."""
        return B(lo, hi, {"*": "lib_bits", "up": "lib_cards"}, uv={k: v for k, v in K.pat(VEL).items() if k != "up"})

    def ball(cx, cy, cz, r, mat, n=8):
        """A sphere turned on the lathe: n eight-sided slices."""
        h = 2 * r / n
        return [rnd(cy - r + i * h, cy - r + (i + 1) * h, max(1.9, math.sqrt(r * r - (-r + (i + 0.5) * h) ** 2)), mat, cx, cz) for i in range(n)]

    def dark(lo, hi, **kw):
        """A flat shadow: a hole, what is behind glass."""
        return B(lo, hi, "lib_bits", uv={f: (10, 12, 12, 14) for f in UD + SIDES}, **kw)

    def vring(cx, cy, cz, r, t, w, mat=BR):
        """An upright eight-sided ring across x (a globe's meridian): radius r to its outside, t thick, w half as wide."""
        a = r * 0.4142
        bars = [((cx - a, cy + r - t, cz - w), (cx + a, cy + r, cz + w)), ((cx - a, cy - r, cz - w), (cx + a, cy - r + t, cz + w)),
                ((cx - r, cy - a, cz - w), (cx - r + t, cy + a, cz + w)), ((cx + r - t, cy - a, cz - w), (cx + r, cy + a, cz + w))]
        return [B(lo, hi, mat, rot=rot) for lo, hi in bars for rot in (None, ("z", 45, (cx, cy, cz)))]

    K.__dict__.update(block=block, bit=bit, brnd=brnd, cards=cards, ball=ball, dark=dark, vring=vring, glow=glow, xrnd=about("x"), zrnd=about("z"), leg=leg, panel=panel, links=links, book=book,
                      open_book=open_book, quill=quill, oil_lamp=oil_lamp, desk_lamp=desk_lamp)
    return K


def register(F):
    F.mats.update(_textures())
    K = _kit(F)
    _lights(K)
    _hall(K)
    _seats(K)
    _work(K)
    _show(K)
    _stairs(K)
    _doors(K)


# ---------------------------------------------------------------- the lights

def _lights(K):
    B, block, bit, rnd, sq = K.B, K.block, K.bit, K.rnd, K.sq

    # ---- the chandelier: a broad brass ring on four spokes from a turned boss, eight oil lamps on it; four chains
    # from the spokes to a collar, a stem and a rose at the ceiling
    ch = [K.ring(4.6, 6.6, 13, 1.4, BR), K.ring(6.6, 7, 13.4, 2.4, BR), K.ring(4.2, 4.6, 13.4, 2.0, BR),
          [B(lo, hi, BR, rot=rot) for lo, hi in (((-4.6, 5.2, 7.5), (20.6, 6.2, 8.5)), ((7.5, 5.2, -4.6), (8.5, 6.2, 20.6))) for rot in (None, ("y", 45, (8, 5.2, 8)))],
          [K.oil_lamp(x, 7, z) for x, z in (K.polar(12.2, 45 * k) for k in range(8))],
          K.lathe(8, 8, [(1.2, 2, 0.6), (2, 2.8, 1.2), (2.8, 4.4, 2.2), (4.4, 5.2, 1.4), (5.2, 6.2, 2.8), (6.2, 7.2, 1.6), (7.2, 8.4, 2.2), (8.4, 9, 1.2), (9, 9.8, 0.7)], BR),
          [sq(6.2, 7.2, 0.6, BR, x, z) for x, z in ((8, -1.5), (8, 17.5), (-1.5, 8), (17.5, 8))],
          K.turn(K.links(8, -1.5, 7, 27.5), "x", 22.5, (8, 7, -1.5)), K.turn(K.links(8, 17.5, 7, 27.5), "x", -22.5, (8, 7, 17.5)),
          K.turn(K.links(-1.5, 8, 7, 27.5), "z", -22.5, (-1.5, 7, 8)), K.turn(K.links(17.5, 8, 7, 27.5), "z", 22.5, (17.5, 7, 8)),
          rnd(25.2, 27.2, 2.3, BR), rnd(27.2, 27.8, 1.4, BR), sq(27.8, 30.4, 0.45, BR), rnd(30.4, 31, 1.2, BR), rnd(31, 32, 2.6, BR)]
    block("chandelier", "Chandelier", K.tall(ch), "tall", shape=(2, 0, 2, 14, 16, 14), light=15, collide=False)

    # ---- the chain: a length of the chandelier's, a cell long
    block("chain", "Chain", [K.links(8, 8, 0, 16)], "hang", shape=(6.5, 0, 6.5, 9.5, 16, 9.5), collide=False)

    # ---- the hanging lamp: a rose and a short chain, a brass cap, a green glass shade, an opal globe glowing under
    # it, a turned drop
    lamp = [rnd(15.4, 16, 1.7, BR), K.links(8, 8, 11.4, 15.4), rnd(10.6, 11.4, 1.2, BR), rnd(9.8, 10.6, 2.3, GS), rnd(8.8, 9.8, 3.7, GS), rnd(7.8, 8.8, 5.1, GS),
            rnd(7.4, 7.8, 5.4, BR), rnd(4.6, 7.4, 2.5, GL, shade=False), rnd(3.8, 4.6, 1.7, GL, shade=False),
            rnd(3.2, 3.8, 1.2, BR), sq(2.6, 3.2, 0.45, BR), rnd(1.6, 2.6, 0.9, BR), sq(1, 1.6, 0.3, BR)]
    block("hanging_lamp", "Hanging Lamp", [lamp], "hang", shape=(3, 1, 3, 13, 16, 13), light=14, collide=False)

    # ---- the pier lamp: a brass back plate, a swan-neck arm out to the middle of the cell, an oil lamp under a
    # small green shade
    pier = [B((6, 3.6, 15.3), (10, 13.4, 16), BR), B((6.6, 3, 15.6), (9.4, 14, 16), BR), B((7, 6.6, 14.8), (9, 11.4, 15.3), BR),
            B((7.6, 8.6, 12.4), (8.4, 9.4, 14.8), BR), B((7.6, 8.6, 9.57), (8.4, 9.4, 12.4), BR, rot=("x", -45, (8, 9, 12.4))),
            B((7.6, 6.6, 7.4), (8.4, 7.4, 10.8), BR), B((7.7, 5.8, 9.8), (8.3, 6.6, 10.6), BR), B((7.7, 9.4, 12.6), (8.3, 10.2, 13.4), BR),
            rnd(7.4, 8.6, 1.7, BR), sq(8.6, 9.2, 0.7, BR), rnd(9.2, 12.4, 1.0, GL, shade=False),
            rnd(12.2, 13, 3.3, GS), rnd(13, 13.8, 2.3, GS), rnd(13.8, 14.3, 1.2, BR), sq(14.3, 14.8, 0.4, BR)]
    block("pier_lamp", "Pier Lamp", [pier], wall=True, shape=(5, 3, 5, 11, 14.8, 16), light=14, collide=False)

    # ---- the wall lantern, for out of doors: a black iron cage with a brass cap, hung from a scrolled iron bracket
    c = 6.5
    lan = [B((6.4, 2.5, 15.4), (9.6, 14, 16), IR), B((7, 2, 15.7), (9, 14.6, 16), IR), B((7.6, 12.4, c - 0.6), (8.4, 13.2, 15.4), IR),
           B((7.7, 7, 8.33), (8.3, 7.8, 15.4), IR, rot=("x", 45, (8, 7.4, 15.4))),
           B((7.7, 5.6, 14.2), (8.3, 7, 15.4), IR), B((7.7, 5.6, 13.2), (8.3, 6.3, 14.2), IR), B((7.7, 6.3, 13.2), (8.3, 6.9, 13.8), IR),      # the scroll's curls
           B((7.7, 11.2, 9.6), (8.3, 12.4, 10.3), IR), B((7.7, 11.2, 10.3), (8.3, 11.8, 11), IR), B((7.7, 13.2, c - 0.6), (8.3, 13.9, c + 0.2), IR),
           sq(11.5, 12.4, 0.3, IR, 8, c), sq(10.9, 11.5, 1.1, BR, 8, c), sq(10.3, 10.9, 2.0, BR, 8, c), sq(9.7, 10.3, 2.9, BR, 8, c),
           K.glow((6, 4.4, c - 2), (10, 9.7, c + 2)),
           [B((x, 4.4, z), (x + 0.5, 9.7, z + 0.5), IR) for x in (5.6, 9.9) for z in (c - 2.4, c + 1.9)],
           [B((5.6, y, c - 2.4), (10.4, y + 0.5, c + 2.4), IR, faces=SIDES + UD) for y in (4.4, 9.2)],
           B((7.75, 4.9, c - 2.4), (8.25, 9.2, c - 2.1), IR), B((7.75, 4.9, c + 2.1), (8.25, 9.2, c + 2.4), IR),
           B((5.6, 4.9, c - 0.25), (5.9, 9.2, c + 0.25), IR), B((10.1, 4.9, c - 0.25), (10.4, 9.2, c + 0.25), IR),
           sq(3.8, 4.4, 2.7, IR, 8, c), sq(3.2, 3.8, 1.5, IR, 8, c), sq(2.4, 3.2, 0.5, BR, 8, c)]
    block("wall_lantern", "Wall Lantern", [lan], wall=True, shape=(5, 2, 4, 11, 14.6, 16), light=14, collide=False)

    # ---- the lamp standard: a moulded stone foot, a dark iron shaft (the same at every cell's edge, so that foot and
    # head alone are a short lamp), a four-sided lantern under a brass roof
    foot = [sq(0, 1.6, 3, SN), sq(1.6, 2.4, 2.6, SD), rnd(2.4, 4.4, 2.3, SN), sq(4.4, 5.2, 2.6, SN), sq(5.2, 6, 1.8, SD),
            rnd(6, 16, 1.0, IR), rnd(6, 6.8, 1.5, IR), rnd(8.6, 9.8, 1.6, BR), rnd(9.8, 10.3, 1.3, BR)]
    mid = [rnd(0, 16, 1.0, IR), rnd(7.2, 8.8, 1.6, BR), rnd(6.7, 7.2, 1.3, BR), rnd(8.8, 9.3, 1.3, BR)]
    head = [rnd(0, 3.2, 1.0, IR), rnd(2.2, 3.2, 1.5, IR), sq(3.2, 3.9, 2.0, IR), sq(3.9, 4.6, 3.0, IR), K.glow((5.5, 4.6, 5.5), (10.5, 11.4, 10.5)),
            [B((x, 4.6, z), (x + 0.6, 11.4, z + 0.6), IR) for x in (5, 10.4) for z in (5, 10.4)],
            [K.spin([B((7.75, 4.6, 5.1), (8.25, 11.4, 5.4), IR), B((5.6, 8.6, 5.1), (10.4, 9, 5.4), IR)], q) for q in range(4)],
            sq(11.4, 12, 3.2, IR), sq(12, 12.7, 3.8, BR), sq(12.7, 13.5, 2.8, BR), sq(13.5, 14.3, 1.7, BR), sq(14.3, 14.8, 0.5, BR), rnd(14.8, 15.8, 0.9, BR), sq(15.8, 16.4, 0.3, BR)]
    block("lamp_standard", "Lamp Standard", [foot, mid, head], "tall3", shape=(5, 0, 5, 11, 16, 11), light=14)


# ---------------------------------------------------------------- the reading hall: tables, benches, the carrel

def _hall(K):
    B, block, bit, rnd, sq = K.B, K.block, K.bit, K.rnd, K.sq
    T = 15.04                                                                # what lies on the baize lies here

    # ---- the reading table: a thick dark oak top with a green baize field let into it within a brass strip, a
    # moulded apron, turned legs at its ends, a foot stretcher from end to end
    def table(left, right):
        a, b = (2.4 if left else 0), (13.6 if right else 16)
        els = [B((0, 13.5, 1), (16, 15, 15), WH), B((0, 13, 1.5), (16, 13.5, 14.5), OH),
               [[B((0, 10.6, z), (16, 13, z + 0.7), OH), B((0, 10.2, z - 0.2), (16, 10.6, z + 0.9), OH)] for z in (2.5, 12.8)],
               B((a, 15, 3.4), (b, T, 12.6), BA, faces=("up",)), B((a, 15, 3.1), (b, 15.08, 3.4), BR), B((a, 15, 12.6), (b, 15.08, 12.9), BR),
               B((2.2 if left else 0, 2.6, 7.4), (13.8 if right else 16, 3.8, 8.6), OH)]
        for on, x, e in ((left, 2.2, a - 0.3), (right, 13.8, b)):
            if on:
                els += [K.leg(x, 3.6, 13), K.leg(x, 12.4, 13), B((x - 0.35, 10.6, 3.6), (x + 0.35, 13, 12.4), OH), B((x - 0.55, 2.6, 3.6), (x + 0.55, 3.8, 12.4), OH),
                        B((e, 15, 3.1), (e + 0.3, 15.08, 12.9), BR)]
        return els

    def inkwell(x, z):
        return [K.brnd(T, T + 1.1, 0.9, INK, x, z), rnd(T + 1.1, T + 1.3, 1.0, BR, x, z)]
    sheet = K.turn([B((4.5, T, 4.6), (10.5, T + 0.05, 11.6), PA, faces=("up",) + SIDES)], "y", 22.5, (7.5, T, 8))
    pile = [K.book(4.6, 4.8, 11, 9.6, T, OXB, 1.3), K.book(5, 5, 10.8, 9.4, T + 1.3, BGR, 1.1), K.book(5.4, 5.2, 10.6, 9.2, T + 2.4, OCH, 1.0, 22.5)]
    reading = [K.open_book(3.6, 4.4, 11, 9.8, T, BGR), K.quill(12.6, T, 5.4), inkwell(13, 11.4)]
    block("reading_table", "Reading Table", [table(True, True) + [K.open_book(4.4, 5, 11.6, 10.4, T, TAN, ribbon=True)], table(True, False) + reading,
                                             table(False, False) + [sheet], table(False, True) + pile], "run", shape=(0, 0, 1, 16, 15, 15))

    # ---- the table's lamp: a middle of the table with a brass reading lamp, two green glass troughs on its arms and
    # the glow under each, an inkstand at its foot
    def shade(z):
        return [B((3.6, 25.2, z - 1.1), (12.4, 26, z + 1.1), GS), B((3.6, 23.6, z - 2.2), (12.4, 25.4, z - 1.1), GS), B((3.6, 23.6, z + 1.1), (12.4, 25.4, z + 2.2), GS),
                B((3.3, 23.4, z - 2.3), (3.6, 26.1, z + 2.3), BR), B((12.4, 23.4, z - 2.3), (12.7, 26.1, z + 2.3), BR),
                K.glow((4.2, 23.9, z - 1), (11.8, 24.9, z + 1)), B((7.6, 26, z - 0.5), (8.4, 26.5, z + 0.5), BR)]
    lamp = [rnd(15, 15.7, 2.4, BR), rnd(15.7, 16.5, 1.4, BR), sq(16.5, 26.6, 0.45, BR), rnd(19.6, 20.6, 1.0, BR), rnd(26.6, 27.2, 0.9, BR),
            B((7.6, 26.1, 4.6), (8.4, 26.7, 11.4), BR), shade(4.4), shade(11.6),
            B((10.6, 15, 6.2), (14.6, 15.5, 9.8), BR), B((10.3, 15, 5.9), (14.9, 15.2, 10.1), BR),                    # the inkstand
            K.brnd(15.5, 16.6, 0.8, INK, 11.7, 8), rnd(16.6, 16.8, 0.9, BR, 11.7, 8), K.brnd(15.5, 16.6, 0.8, OXB, 13.5, 8), rnd(16.6, 16.8, 0.9, BR, 13.5, 8),
            K.turn([bit((12.5, 16.2, 3.6), (12.7, 16.35, 9.4), WHT)], "x", 22.5, (12.6, 15.6, 6.4))]
    block("reading_table_lamp", "Reading Table Lamp", [table(False, False) + lamp], shape=(0, 0, 1, 16, 15, 15), light=14)

    # ---- the reading bench: no back, a thick seat, shaped ends with an arch cut out of them, a stretcher tenoned
    # through each end and pegged
    def bench(left, right):
        els = [B((0, 6.6, 3), (16, 8, 13), WH), B((0, 5.4, 4.3), (16, 6.6, 5), OH), B((0, 5.4, 11), (16, 6.6, 11.7), OH),
               B((0.2 if left else 0, 3, 7.4), (15.8 if right else 16, 4.2, 8.6), OH)]
        for on, x, o in ((left, 1.7, 0.45), (right, 14.3, 15.55)):
            if on:
                els += [B((x - 0.7, 0, 3.4), (x + 0.7, 1.8, 6.4), OV), B((x - 0.7, 0, 9.6), (x + 0.7, 1.8, 12.6), OV), B((x - 0.7, 1.8, 3.8), (x + 0.7, 2.6, 7), OV),
                        B((x - 0.7, 1.8, 9), (x + 0.7, 2.6, 12.2), OV), B((x - 0.7, 2.6, 4.2), (x + 0.7, 5.2, 11.8), OV), B((x - 0.7, 5.2, 3.6), (x + 0.7, 6.6, 12.4), OV),
                        bit((o - 0.2, 2.4, 7.8), (o + 0.2, 4.8, 8.2), DOK)]
        return els
    block("reading_bench", "Reading Bench", K.run(bench), "run", shape=(0, 0, 3, 16, 8, 13))

    # ---- the alcove desk, a reader's carrel against the wall: a writing slope on panelled ends, a ledge at its back
    # with five books between two cheeks, an open book on the slope, a small lamp that stands up into the window
    o = (8, 13, 4)
    slope = K.turn([B((0.4, 12.2, 4), (15.6, 13, 11.9), WH), B((0.4, 13, 4), (15.6, 13.5, 4.5), OH), K.open_book(3.4, 5.4, 10.6, 10.8, 13, OXB, ribbon=True),
                    B((11.6, 13, 6), (14.4, 13.05, 10), PA, faces=("up",) + SIDES)], "x", -22.5, o)
    spines = [(2.4, 1.2, 4.2, OXB), (3.7, 1.0, 3.8, TAN), (4.8, 1.4, 4.4, BGR), (6.3, 1.1, 4.0, OCH), (7.5, 1.3, 4.3, BLK)]
    desk = [slope, [[B((x, 0, 4.8), (x + 1, 12.4, 16), OV), B((x, 12.4, 8), (x + 1, 14, 16), OV), B((x, 14, 11.4), (x + 1, 16, 16), OV)] for x in (0.4, 14.6)],
            K.panel("w", 5.6, 15.4, 1, 11.8, 0.4), K.panel("e", 5.6, 15.4, 1, 11.8, 15.6),
            B((1.4, 15.2, 11.2), (14.6, 16, 16), OH), B((1.4, 2, 14.4), (14.6, 15.2, 15.2), OV), B((1.4, 3, 9), (14.6, 4, 10), OH),     # the ledge, the back, a foot rail
            B((0.4, 16, 15.2), (15.6, 21, 16), OV), B((0.4, 21, 14.8), (15.6, 21.6, 16), OH), B((0.4, 16, 11.8), (1.4, 20, 15.2), OV), B((14.6, 16, 11.8), (15.6, 18, 15.2), OV),
            [[bit((x, 16, 12.4), (x + w, 16 + h, 15.2), i), bit((x - 0.02, 16 + h - 1.2, 12.38), (x + w + 0.02, 16 + h - 0.9, 13), GILT)] for x, w, h, i in spines],
            K.turn([bit((8.9, 16, 12.5), (10, 20, 15.2), VEL)], "z", -22.5, (8.9, 16, 14)), K.desk_lamp(12.4, 16, 13.4, 11)]
    block("alcove_desk", "Alcove Desk", [desk], wall=True, shape=(0, 0, 4, 16, 16, 16), light=13)


# ---------------------------------------------------------------- seats

def _seats(K):
    B, block, bit, rnd, sq = K.B, K.block, K.bit, K.rnd, K.sq

    # ---- the stool: three turned legs, a ring of stretchers, a round seat with a green leather pad
    stool = [rnd(6.2, 7.3, 5, OH), rnd(5.6, 6.2, 4.2, OH), rnd(7.3, 8, 4.3, LE), K.ring(2.4, 3.2, 3.6, 0.7, OH),
             [K.leg(x, z, 5.8, r=0.95) for x, z in (K.polar(3.4, 0), K.polar(3.4, 135), K.polar(3.4, 225))]]
    block("stool", "Stool", [stool], shape=(3, 0, 3, 13, 8, 13))

    # ---- the chair (its sitter faces north): turned front legs, a green leather seat nailed with brass, two back posts
    # with a rail and a leather pad between them
    studs = [bit((x, 6.7, 2.38), (x + 0.4, 7.1, 2.5), GILT, faces=("north",) + WE + UD) for x in (3.2, 4.8, 6.4, 8, 9.6, 11.2, 12.4)]
    chair = [B((2.5, 6.4, 2.5), (13.5, 7.4, 13.4), OH), B((3, 7.4, 2.9), (13, 8, 12.9), LE), studs, K.leg(3.5, 3.5, 6.4), K.leg(12.5, 3.5, 6.4),
             [[sq(0, 19.6, 1, OV, x, 14), sq(19.6, 20.2, 1.2, OH, x, 14), sq(20.2, 21, 0.8, OV, x, 14)] for x in (3.5, 12.5)],
             B((4.5, 17.6, 13.3), (11.5, 19.4, 14.7), OH), B((5.5, 19.4, 13.5), (10.5, 20, 14.5), OH), B((4.5, 10.6, 13.4), (11.5, 12, 14.6), OH),
             B((4.5, 12, 13.2), (11.5, 17.6, 14.2), LE),
             [bit((x, y, 13.08), (x + 0.4, y + 0.4, 13.2), GILT, faces=("north",) + WE + UD) for x in (4.8, 10.8) for y in (12.4, 14.6, 16.8)],
             B((3.2, 2.4, 3.5), (3.8, 3.2, 14), OH), B((12.2, 2.4, 3.5), (12.8, 3.2, 14), OH), B((3.5, 3.6, 3.2), (12.5, 4.4, 3.8), OH), B((3.5, 2.4, 13.7), (12.5, 3.2, 14.3), OH)]
    block("chair", "Chair", [chair], shape=(2, 0, 2, 14, 10, 15))

    # ---- the armchair: a deep club chair in green leather, its back and seat buttoned, rolled arms nailed with
    # brass down their fronts, short turned oak feet on brass castors
    def foot(x, z):
        return [K.brnd(0, 0.8, 0.6, GILT, x, z), sq(0.8, 1.3, 0.5, BR, x, z), rnd(1.3, 2.6, 1.0, OV, x, z)]
    arm = [B((1, 2.6, 1.8), (4.2, 10.4, 12.2), LE), K.zrnd(1.6, 12.2, 2.6, 11, 1.9, LE), K.zrnd(1.3, 1.6, 2.6, 11, 1.5, LE),
           [bit((x, y, 1.68), (x + 0.4, y + 0.4, 1.8), GILT, faces=("north",) + WE + UD) for x, y in ((1.4, 3.4), (1.4, 5.4), (1.4, 7.4), (3.4, 3.4), (3.4, 5.4), (3.4, 7.4), (2.4, 10.8))]]
    club = [arm, C.mirror(arm), B((4.2, 2.6, 2.2), (11.8, 6.2, 12.2), LE), B((4.2, 6.2, 1.8), (11.8, 9.4, 11.8), BU), B((4, 5.8, 1.7), (12, 6.2, 1.9), LE),
            B((1, 2.6, 12.2), (15, 16.8, 15), LE), B((2.4, 9.4, 11.4), (13.6, 16.8, 12.2), BU), K.xrnd(1, 15, 17, 13.2, 2.0, LE),
            B((1.2, 2.2, 2), (14.8, 2.6, 14.8), OH), [foot(x, z) for x in (2.4, 13.6) for z in (3, 13.6)]]
    block("armchair", "Armchair", [club], shape=(1, 0, 1, 15, 10, 15))


# ---------------------------------------------------------------- the librarian's side: ladder, desk, catalogue

def _work(K):
    B, block, bit, rnd, sq = K.B, K.block, K.bit, K.rnd, K.sq
    T = 15.04

    # ---- the rolling ladder: two oak rails leaning back as they rise, nine rungs, two brass wheels at the foot, two
    # brass hooks over a brass rail on the bookcase's face
    n, st = 22, (45 - 1.4) / 22
    lad = [[B((x, 1.4 + i * st, 3 + i * 0.5), (x + 1.1, 1.4 + (i + 1) * st, 4.3 + i * 0.5), OV) for i in range(n)] for x in (2.9, 12)]
    lad += [[B((4, y, 3.2 + (y - 1.4) / st * 0.5), (12, y + 0.7, 4.1 + (y - 1.4) / st * 0.5), WH) for y in (5.2 + 4.4 * k for k in range(9))],
            K.xrnd(2.1, 2.9, 1.1, 3.5, 1.1, BR), K.xrnd(13.1, 13.9, 1.1, 3.5, 1.1, BR), B((1.9, 0.8, 3.2), (14.1, 1.4, 3.8), IR),
            B((2.8, 1.4, 2.8), (4.1, 2.6, 4.5), BR), B((11.9, 1.4, 2.8), (13.2, 2.6, 4.5), BR),
            K.xrnd(0, 16, 44.5, 15.1, 0.5, BR), B((1.2, 44.2, 15.1), (1.8, 44.8, 16), BR), B((14.2, 44.2, 15.1), (14.8, 44.8, 16), BR),
            [[B((x, 45, 14), (x + 1.3, 45.5, 15.9), BR), B((x, 43.8, 15.65), (x + 1.3, 45, 15.95), BR), B((x, 42.6, 13.7), (x + 1.3, 45, 14.1), BR)] for x in (2.8, 11.9)]]
    block("ladder", "Ladder", K.tall(lad, 3), "tall3", True, shape=(2, 0, 2, 14, 16, 16), collide=False)

    # ---- the librarian's desk, the issue counter: panelled oak the full cell deep, a moulded top with a green leather
    # field; raised panels to the public (north), drawers with brass pulls to the librarian; its ends panelled
    def counter(left, right, plaque=False):
        a, b = (0.8 if left else 0), (15.2 if right else 16)
        els = [B((0, 13.5, 0), (16, 15, 16), WH), B((0, 13, 0.3), (16, 13.5, 15.7), OH), B((a, 1.6, 0.8), (b, 13, 15.2), OV),
               B((a - 0.4 if left else 0, 0, 0.4), (b + 0.4 if right else 16, 1.6, 15.6), OH),
               K.panel("n", a, 8, 2.2, 12.6, 0.8), K.panel("n", 8, b, 2.2, 12.6, 0.8),
               B((1.6 if left else 0, 15, 2.6), (14.4 if right else 16, T, 13.4), LE, faces=("up",)),
               [B((1.6 if left else 0, 15, z), (14.4 if right else 16, 15.08, z + 0.3), BR) for z in (2.3, 13.4)]]
        for xa, xb in ((a + 0.4, 7.7), (8.3, b - 0.4)):
            for y in (2.2, 5.8, 9.4):
                els += [B((xa, y, 15.2), (xb, y + 3.2, 15.6), OH), B(((xa + xb) / 2 - 0.9, y + 1.4, 15.6), ((xa + xb) / 2 + 0.9, y + 1.8, 15.95), BR),
                        [B((x, y + 1.2, 15.6), (x + 0.3, y + 2, 15.8), BR) for x in ((xa + xb) / 2 - 1.1, (xa + xb) / 2 + 0.8)]]
        for on, f, p, e in ((left, "w", 0.8, 1.3), (right, "e", 15.2, 14.4)):
            if on:
                els += [K.panel(f, 1.2, 14.8, 2.2, 12.6, p), B((e, 15, 2.3), (e + 0.3, 15.08, 13.7), BR)]
        if plaque:                                                           # the open book, in brass
            els += [B((5.4, 5.2, 0.22), (10.6, 10, 0.4), BR), bit((5.9, 6.4, 0.1), (7.85, 9, 0.22), GILT), bit((8.15, 6.4, 0.1), (10.1, 9, 0.22), GILT),
                    bit((7.85, 6.1, 0.04), (8.15, 9.3, 0.22), DBR), [bit((x, y, 0.07), (x + 1.2, y + 0.2, 0.1), DBR, faces=("north",)) for x in (6.3, 8.5) for y in (7, 7.6, 8.2)]]
        return els

    def issue():
        return [K.desk_lamp(12.6, 15, 11.4, 8.6), K.open_book(2.2, 2.8, 10.2, 8.8, T, BLK, ribbon=True, corners=True),
                bit((11.2, T, 5.6), (14.2, T + 0.4, 7.8), BLK), bit((11.5, T + 0.4, 5.9), (13.9, T + 0.45, 7.5), OXB, faces=("up",) + SIDES),          # the ink pad, the stamp
                sq(T, T + 0.5, 0.8, BR, 12.7, 3.6), rnd(T + 0.5, T + 1.5, 0.5, OV, 12.7, 3.6), rnd(T + 1.5, T + 2.3, 0.85, OV, 12.7, 3.6)]
    tray = [B((2.6, T, 3), (8.6, T + 0.4, 10.4), OH), B((2.6, T + 0.4, 3), (8.6, T + 1.7, 3.4), OH), B((2.6, T + 0.4, 10), (8.6, T + 1.7, 10.4), OH),
            B((2.6, T + 0.4, 3.4), (3, T + 1.7, 10), OH), B((8.2, T + 0.4, 3.4), (8.6, T + 1.7, 10), OH), K.cards((3, T + 0.4, 3.6), (8.2, T + 2.3, 9.2)),
            bit((4.8, T + 0.5, 2.88), (6.4, T + 1.3, 3), GILT, faces=("north",) + WE + UD),
            rnd(T, T + 0.4, 1.9, BR, 12, 6), rnd(T + 0.4, T + 1.4, 1.5, BR, 12, 6), rnd(T + 1.4, T + 1.9, 0.9, BR, 12, 6), sq(T + 1.9, T + 2.5, 0.3, BR, 12, 6)]
    back = [K.book(3.4, 3.4, 10.6, 9, T, BGR, 1.4), K.book(3.8, 3.6, 10.4, 8.8, T + 1.4, OXB, 1.1, spine="e"), K.book(4, 3.8, 10, 8.6, T + 2.5, TAN, 1.2),
            K.book(4.4, 4, 10, 8.4, T + 3.7, BLK, 1.0, 22.5)]
    block("librarian_desk", "Librarian Desk", [counter(True, True, True) + issue(), counter(True, False) + tray, counter(False, False, True) + issue(), counter(False, True) + back],
          "run", shape=(0, 0, 0, 16, 15, 16), light=14)

    # ---- the card catalogue: a cabinet of small drawers, four across and three a cell, each with a brass label frame
    # and a round brass pull; a moulded plinth, a cornice, panelled sides and back
    def cabinet(k):
        y0, ya, yb = (2.5, 3, 15.6) if k == 0 else (0, 0.4, 13)
        els = [B((0.8, 0, 1.2), (15.2, 16 if k == 0 else 13.5, 15.2), OV), K.panel("w", 1.6, 14.8, ya, yb, 0.8), K.panel("e", 1.6, 14.8, ya, yb, 15.2),
               K.panel("s", 1.2, 8, ya, yb, 15.2), K.panel("s", 8, 14.8, ya, yb, 15.2)]
        els += [B((0.2, 0, 0.6), (15.8, 1.8, 15.8), OH), B((0.5, 1.8, 0.9), (15.5, 2.5, 15.5), OH)] if k == 0 else \
            [B((0.5, 13.5, 0.9), (15.5, 14.3, 15.5), OH), B((0.2, 14.3, 0.5), (15.8, 15.3, 15.8), OH), B((0, 15.3, 0.3), (16, 16, 16), OH)]
        for r in range(3):
            for c in range(4):
                x, y = 1.3 + c * 3.4, y0 + 0.25 + r * 4.5
                els += [B((x, y, 0.7), (x + 3, y + 4, 1.2), OH), bit((x + 0.55, y + 2.1, 0.55), (x + 2.45, y + 3.4, 0.7), GILT),
                        bit((x + 0.8, y + 2.35, 0.5), (x + 2.2, y + 3.15, 0.55), PCH, faces=("north",) + WE + UD),
                        bit((x + 1.1, y + 0.6, 0.4), (x + 1.9, y + 1.4, 0.7), GILT), bit((x + 1.3, y + 0.8, 0.3), (x + 1.7, y + 1.2, 0.4), DBR)]
        return els
    block("catalogue", "Catalogue", [cabinet(0), cabinet(1)], "tall", shape=(0, 0, 0, 16, 16, 16))

    # ---- the card index: a low bank of six drawers on turned legs, one drawer drawn half out and full of cards, a
    # brass tray of cards on its top
    ci = [[K.leg(x, z, 7, r=0.9) for x in (2.6, 13.4) for z in (3.6, 12.4)], B((1.6, 7, 2.6), (14.4, 14, 13.4), OV), B((1.3, 6.4, 2.3), (14.7, 7, 13.7), OH),
          B((1, 14, 2), (15, 15, 14), WH), B((1.3, 13.6, 2.3), (14.7, 14, 13.7), OH), K.panel("w", 3.2, 12.8, 7.4, 13.4, 1.6, 0.7, 0.3), K.panel("e", 3.2, 12.8, 7.4, 13.4, 14.4, 0.7, 0.3),
          K.panel("s", 2, 14, 7.4, 13.4, 13.4, 0.7, 0.3)]
    for r, y in enumerate((7.4, 10.6)):
        for c in range(3):
            x, z = 2.2 + c * 4, (-1.4 if (r, c) == (1, 0) else 2.6)
            ci += [B((x, y, z - 0.5), (x + 3.6, y + 2.8, z), OH), bit((x + 0.9, y + 1.5, z - 0.62), (x + 2.7, y + 2.4, z - 0.5), GILT),
                   bit((x + 1.1, y + 1.7, z - 0.66), (x + 2.5, y + 2.2, z - 0.62), PCH, faces=("north",) + WE + UD), bit((x + 1.5, y + 0.4, z - 0.9), (x + 2.1, y + 1, z - 0.5), GILT)]
            if z < 0:
                ci += [B((x + 0.1, y + 0.1, z), (x + 0.4, y + 2.4, 2.6), OH), B((x + 3.2, y + 0.1, z), (x + 3.5, y + 2.4, 2.6), OH), B((x + 0.4, y + 0.1, z), (x + 3.2, y + 0.4, 2.6), OH),
                       K.cards((x + 0.4, y + 0.4, z), (x + 3.2, y + 2.6, 2.6)), K.dark((x + 0.1, y + 0.1, 2.5), (x + 3.5, y + 2.7, 2.6), faces=("north",))]
    ci += [B((7.6, 15, 4.6), (13.4, 15.3, 11), BR), B((7.6, 15.3, 4.6), (13.4, 15.9, 4.9), BR), B((7.6, 15.3, 10.7), (13.4, 15.9, 11), BR), B((7.6, 15.3, 4.9), (7.9, 15.9, 10.7), BR),
           B((13.1, 15.3, 4.9), (13.4, 15.9, 10.7), BR), bit((8.4, 15.3, 5.6), (12.4, 15.5, 8.6), PCH), K.turn([bit((8.6, 15.5, 6.4), (12.6, 15.65, 9.4), VEL)], "y", 22.5, (10.6, 15.5, 7.9)),
           K.book(2.4, 5, 6.2, 10.6, 15, OCH, 1.1, spine="n")]
    block("card_index", "Card Index", [ci], shape=(1, 0, 2, 15, 15, 14))

    # ---- the book trolley: two shelves in a shallow V between two end boards with a hand-hole, the books on them
    # spines up, four brass castors, a brass push rail at the west end
    def books(x0, x1, z0, y, k):
        out, x = [], x0
        while x < x1 - 0.8:
            w, h = (1.2, 0.9, 1.5, 1.1, 1.3, 1.0)[k % 6], (3.0, 2.6, 3.2, 2.8, 2.4, 3.1, 2.7)[k % 7]
            if k % 5 != 4:                                                   # a gap now and then
                out.append(bit((x, y, z0), (min(x + w, x1), y + h, z0 + 2.4), COVERS[k * 5 % 6]))
            x, k = x + w, k + 1
        return out

    def shelf(y, k):
        return K.turn([B((3, y, 3.9), (13, y + 0.6, 8), OH), books(3.2, 12.8, 4.1, y + 0.6, k)], "x", 22.5, (8, y, 8)) + \
            K.turn([B((3, y, 8), (13, y + 0.6, 12.1), OH), books(3.2, 12.8, 9.5, y + 0.6, k + 3)], "x", -22.5, (8, y, 8))
    trolley = [shelf(3, 0), shelf(8.6, 2), B((3, 1.6, 7.3), (13, 2.8, 8.7), OH), B((3, 8, 7.6), (13, 8.7, 8.4), OH),
               [[B((x, 1.6, 3.4), (x + 1, 12.2, 12.6), OV), B((x, 12.2, 3.4), (x + 1, 13.5, 6.4), OV), B((x, 12.2, 9.6), (x + 1, 13.5, 12.6), OV), B((x, 13.5, 3.8), (x + 1, 15, 12.2), OV)] for x in (2, 13)],
               [[rnd(0, 1.2, 0.7, BR, x, z), sq(1.2, 1.6, 0.45, BR, x, z)] for x in (2.6, 13.4) for z in (4.2, 11.8)],
               K.zrnd(4, 12, 0.9, 13.4, 0.42, BR), B((0.7, 13.1, 4.8), (2, 13.7, 5.4), BR), B((0.7, 13.1, 10.6), (2, 13.7, 11.2), BR)]
    block("book_trolley", "Book Trolley", [trolley], shape=(2, 0, 3, 14, 15, 13))

    # ---- piles of books for floors and table ends: a neat pile . two stacks and an open book . a crate with two
    # scrolls across it . a great folio open on a book rest
    neat = [K.book(3.6, 4.4, 12.2, 11.4, 0, BLK, 1.4), K.book(4, 4.8, 11.8, 11, 1.4, OXB, 1.2), K.book(4.4, 5, 11.4, 10.6, 2.6, OCH, 1.0, spine="e"),
            K.book(4.2, 5.2, 11, 10.4, 3.6, BGR, 1.2), K.book(4.6, 5.2, 11, 10, 4.8, TAN, 1.0, 22.5)]

    def standing(x, w, h, i):
        return [bit((x, 0, 5), (x + 0.2, h, 10.6), i), bit((x + w - 0.2, 0, 5), (x + w, h, 10.6), i), bit((x + 0.2, 0, 10.3), (x + w - 0.2, h, 10.6), i),
                bit((x + 0.2, 0.2, 5.2), (x + w - 0.2, h - 0.2, 10.3), VEL)]
    two = [K.book(3.4, 4.6, 9.4, 11, 0, TAN, 1.3), K.book(3.6, 4.8, 9.2, 10.8, 1.3, BGR, 1.2), K.book(3.8, 5, 9, 10.6, 2.5, BLK, 1.1), K.open_book(3.2, 5.4, 9.6, 10.2, 3.6, OXB),
           K.turn(standing(10.2, 1.3, 5.2, OXB) + standing(11.5, 1.1, 4.8, OCH), "z", 22.5, (10.2, 0, 8))]
    crate = [B((3.4, 0, 4), (12.6, 0.6, 12), OH), [[B((3.4, 0.6, z), (12.6, 2, z + 0.6), OH), B((3.4, 2.6, z), (12.6, 4, z + 0.6), OH)] for z in (4, 11.4)],
             B((3.4, 0.6, 4.6), (4, 4, 11.4), OV), B((12, 0.6, 4.6), (12.6, 4, 11.4), OV), [B((x, 0.6, z), (x + 0.7, 4.3, z + 0.7), OV) for x in (3.3, 12) for z in (3.9, 11.4)],
             [bit((x, 0.6, 4.9), (x + w, h, 11.1), i) for x, w, h, i in ((4.2, 1.3, 4.2, OXB), (5.5, 1.1, 3.8, VEL), (6.6, 1.5, 4.4, BGR), (8.1, 1.2, 4.0, TAN), (9.3, 1.4, 4.4, BLK), (10.7, 1.1, 3.6, OCH))],
             K.xrnd(3, 13, 5.2, 6.4, 0.8, PA), K.xrnd(4.4, 12.4, 5.15, 9.4, 0.75, PA), bit((7.5, 4.3, 5.5), (8.3, 6.1, 7.3), OXB), bit((9, 4.3, 8.55), (9.7, 6, 10.25), BGR)]
    o = (8, 0.6, 4.6)
    folio = [B((3.6, 0, 4), (12.4, 0.6, 12), OH), B((5, 0.6, 9.8), (11, 3, 11), OV), B((3.4, 0.6, 4), (12.6, 1.9, 4.7), OH),
             K.turn([B((3.4, 0.6, 4.6), (12.6, 1.2, 12), WH), K.open_book(3.7, 5, 12.3, 11.6, 1.2, OXB, ribbon=True, corners=True)], "x", -22.5, o)]
    block("book_pile", "Book Pile", [neat, two, crate, folio], "variants", shape=(3, 0, 3, 13, 6, 13), collide=False)


# ---------------------------------------------------------------- what stands about the hall

def _show(K):
    B, block, bit, rnd, sq = K.B, K.block, K.bit, K.rnd, K.sq

    # ---- the lectern: a moulded foot, an eight-sided post with a brass ring, a sloped desk with a lip, a great open
    # book with brass corners and a ribbon
    o = (8, 20, 8)
    lect = [sq(0, 1, 4.6, OH), sq(1, 1.8, 3.8, OH), rnd(1.8, 3, 3.0, OV), rnd(3, 3.6, 2.3, OH), rnd(3.6, 15.6, 1.9, OV), rnd(9, 10, 2.3, BR), rnd(15.6, 16.4, 2.5, OH),
            sq(16.4, 17.4, 3, OH), B((6.4, 17.4, 6), (9.6, 19.2, 10.6), OV), B((6.8, 19.2, 8), (9.2, 20.4, 11), OV),
            K.turn([B((2.6, 19.6, 3.2), (13.4, 20.6, 12.8), WH), B((2.6, 20.6, 3.2), (13.4, 21.4, 3.9), OH), K.open_book(3.4, 4.4, 12.6, 11.8, 20.6, BLK, ribbon=True, corners=True)], "x", -22.5, o)]
    block("lectern", "Lectern", [lect], shape=(3, 0, 3, 13, 16, 13))

    # ---- the globe: a terrestrial globe tilted in a brass meridian, on a turned oak tripod
    def foot():
        return [B((7.4, 2.8, 5.2), (8.6, 4.4, 7.4), OH), B((7.4, 1.4, 3.6), (8.6, 3.2, 5.6), OH), B((7.3, 0, 2.9), (8.7, 1.6, 4.4), OH)]
    globe = [foot(), K.turn(K.spin(foot(), 2), "y", 45, (8, 0, 8)), K.turn(K.spin(foot(), 2), "y", -45, (8, 0, 8)),
             K.lathe(8, 8, [(2.4, 3.2, 1.9), (3.2, 4.6, 1.5), (4.6, 5.4, 1.0), (5.4, 8, 1.5), (8, 8.8, 0.9), (8.8, 10, 1.4), (10, 10.8, 0.8), (10.8, 11.4, 1.6, BR), (11.4, 12.3, 2.3, BR)], OV),
             K.ball(8, 18, 8, 5, "lib_map"), K.vring(8, 18, 8, 6.2, 0.6, 0.4),
             K.turn([B((7.6, 23, 7.6), (8.4, 24, 8.4), BR), B((7.6, 12, 7.6), (8.4, 13, 8.4), BR)], "z", 22.5, (8, 18, 8))]
    block("globe", "Globe", [globe], shape=(3, 0, 3, 13, 16, 13))

    # ---- the great globe: a floor globe in its cradle, four turned legs with a cross stretcher, a broad horizon ring
    # of oak banded with brass, a brass meridian
    great = [[K.leg(x, z, 15.4, r=1.2) for x, z in (K.polar(11.3, 45 + 90 * q) for q in range(4))],
             [B((-3.2, 4, 7.3), (19.2, 5.4, 8.7), OH, rot=("y", a, (8, 4, 8))) for a in (45, -45)], K.lathe(8, 8, [(3.4, 5.9, 2.4), (5.9, 6.5, 1.5), (6.5, 7.6, 2.3, BR)], OV),
             K.ring(15.4, 16.6, 12.8, 2.6, OH), K.ring(16.6, 16.85, 12.4, 1.0, BR), K.ring(14.8, 15.4, 12.2, 1.4, OH),
             K.ball(8, 17, 8, 10, "lib_map", 10), K.vring(8, 17, 8, 11, 0.7, 0.5),
             K.turn([B((7.5, 27, 7.5), (8.5, 28, 8.5), BR)], "z", 22.5, (8, 17, 8))]
    block("great_globe", "Great Globe", K.tall(great), "tall", shape=(0, 0, 0, 16, 16, 16))

    # ---- the long-case clock: a plinth, a trunk whose glazed door shows the pendulum and two weights, a hood with a
    # brass dial between two small columns, a moulded top
    clock = [B((3, 0, 7), (13, 1.4, 16), OH), B((3.4, 1.4, 7.4), (12.6, 6.2, 16), OV), K.panel("n", 4, 12, 1.8, 5.8, 7.4, 0.7, 0.3), B((3, 6.2, 7), (13, 7, 16), OH),
             B((3.6, 7, 7.6), (12.4, 7.6, 16), OH), K.cut((4.4, 7.6, 8.4), (11.6, 21, 16), OV),
             K.cut((4.8, 7.9, 8), (5.9, 20.7, 8.4), OV), K.cut((10.1, 7.9, 8), (11.2, 20.7, 8.4), OV), B((5.9, 7.9, 8), (10.1, 9, 8.4), OH), B((5.9, 19.6, 8), (10.1, 20.7, 8.4), OH),
             [K.dark((5.9, y0, 8.38), (10.1, y1, 8.4), faces=("north",)) for y0, y1 in ((9, 16), (16, 19.6))],
             bit((7.85, 11.4, 8.2), (8.15, 19.6, 8.3), GILT), B((7, 9.7, 8.1), (9, 11.5, 8.32), BR), B((7.3, 9.4, 8.12), (8.7, 11.8, 8.3), BR),
             B((6.2, 12, 8.1), (7, 15, 8.34), BR), bit((6.5, 15, 8.2), (6.7, 19.6, 8.3), DBR), B((9, 13.2, 8.1), (9.8, 16.2, 8.34), BR), bit((9.3, 16.2, 8.2), (9.5, 19.6, 8.3), DBR),
             bit((10.4, 13.6, 7.85), (10.9, 14.6, 8), GILT),
             B((3.6, 21, 7.6), (12.4, 21.7, 16), OH), B((3.2, 21.7, 7.2), (12.8, 22.4, 16), OH), B((4, 22.4, 8), (12, 29.4, 16), OV),
             B((5, 22.9, 7.8), (11, 28.9, 8), {"*": BR, "north": "lib_dial"}, uv={"north": (0, 0, 16, 16)}),
             [[sq(22.4, 23, 0.6, BR, x, 7.75), sq(23, 28.8, 0.42, OV, x, 7.75), sq(28.8, 29.4, 0.6, BR, x, 7.75)] for x in (4.3, 11.7)],
             B((3.6, 29.4, 7.6), (12.4, 30.2, 16), OH), B((3.2, 30.2, 7.2), (12.8, 31, 16), OH), B((3, 31, 7), (13, 31.5, 16), OH), B((5.4, 31.5, 7.8), (10.6, 32, 16), OH)]
    block("clock", "Clock", K.tall(clock), "tall", True, shape=(3, 0, 6, 13, 16, 16))

    # ---- the busts: honey stone heads on tall panelled oak pedestals, a brass name plate on each: a bearded old
    # sage . a woman with her hair up . a bald man with a cap
    def bust(kind):
        els = [sq(0, 1.2, 4, OH), sq(1.2, 2, 3.5, OH), sq(2, 13.4, 3, OV), [K.panel(f, 5.3, 10.7, 2.6, 12.8, p, 0.7, 0.3) for f, p in (("n", 5), ("s", 11), ("w", 5), ("e", 11))],
               sq(13.4, 14.2, 3.5, OH), sq(14.2, 15.2, 4, OH), sq(15.2, 16, 3.6, OH), B((6.2, 9.6, 4.5), (9.8, 11.2, 4.75), BR),
               [bit((6.7, y, 4.46), (9.3, y + 0.2, 4.5), DBR, faces=("north",)) for y in (10, 10.6)],
               rnd(16, 16.8, 2.3, SD), sq(16.8, 17.6, 1.6, SN), B((4.4, 17.6, 6.2), (11.6, 20.4, 10.2), SN), B((5.2, 20.4, 6.5), (10.8, 21.6, 10), SN), B((6.9, 21.6, 7), (9.1, 23, 9.4), SN),
               B((6.2, 23, 6.3), (9.8, 27.8, 10), SN), B((7.6, 24.6, 5.6), (8.4, 26.2, 6.3), SN), B((6.3, 26.2, 6), (9.7, 26.8, 6.3), SN),
               [B((x, 25.5, 6.2), (x + 0.9, 26.2, 6.3), SD, faces=("north",)) for x in (6.6, 8.5)], B((7.5, 17.6, 5.9), (8.5, 20, 6.2), SD)]
        if kind == 0:
            els += [B((6.3, 22.4, 5.8), (9.7, 24.6, 6.6), SD), B((6.8, 21, 5.9), (9.2, 22.4, 6.6), SD), B((7.4, 19.9, 6), (8.6, 21, 6.5), SD), B((5.8, 22.6, 7.4), (6.2, 27, 10.3), SD),
                    B((9.8, 22.6, 7.4), (10.2, 27, 10.3), SD), B((6.2, 22.6, 10), (9.8, 27.4, 10.4), SD), B((5.9, 21.6, 9.2), (10.1, 22.6, 10.5), SD), B((6.5, 27.8, 6.8), (9.5, 28.2, 9.6), SN)]
        elif kind == 1:
            els += [B((5.9, 26.5, 6.2), (10.1, 28.5, 10.3), SD), B((5.9, 24.2, 7.8), (6.2, 26.5, 10.3), SD), B((9.8, 24.2, 7.8), (10.1, 26.5, 10.3), SD), B((6.2, 23.4, 10), (9.8, 26.5, 10.3), SD),
                    B((6.9, 27.6, 9.4), (9.1, 29.6, 11.4), SD), B((7.3, 29.6, 9.8), (8.7, 30, 11), SD), B((7.3, 23.9, 6.24), (8.7, 24.2, 6.3), SD, faces=("north",)),
                    B((6.2, 21.6, 6.4), (9.8, 22, 9.8), SD)]
        else:
            els += [B((6, 27.2, 6.1), (10, 28.6, 10.2), SD), B((5.9, 26.8, 6), (10.1, 27.4, 10.3), SD), sq(28.6, 29, 0.5, SD, 8, 8.1), B((5.8, 24.8, 7.8), (6.2, 26.2, 8.8), SN),
                    B((9.8, 24.8, 7.8), (10.2, 26.2, 8.8), SN), B((7.2, 23.9, 6.24), (8.8, 24.2, 6.3), SD, faces=("north",)), B((6.4, 23, 6.1), (9.6, 23.7, 6.4), SN),
                    B((5.4, 20.4, 6.3), (10.6, 21.3, 10.2), SD)]
        return els
    block("bust", "Bust", [bust(0), bust(1), bust(2)], "variants", shape=(4, 0, 4, 12, 16, 12))

    # ---- the carpets: a runner for the aisles (its ends fringed) and the same carpet as a great rug's field, edge
    # and corner
    def carpet(lo, hi, tex, uv=None):
        return B(lo, hi, {"*": FE, "up": tex}, uv={"up": uv} if uv else None)

    def runner(left, right):
        return [carpet((1, 0, 1), (8, 1, 15), "lib_runner_w") if left else carpet((0, 0, 1), (8, 1, 15), "lib_runner"),
                carpet((8, 0, 1), (15, 1, 15), "lib_runner_w", (8, 1, 1, 15)) if right else carpet((8, 0, 1), (16, 1, 15), "lib_runner"),
                [B((x, 0.3, 1), (x + 1, 0.5, 15), "lib_fringe", faces=UD) for on, x in ((left, 0), (right, 15)) if on]]
    block("runner", "Runner", K.run(runner), "run", shape=(0, 0, 1, 16, 1, 15), collide=False)
    block("rug", "Rug", [[carpet((0, 0, 0), (16, 1, 16), t)] for t in ("lib_rug", "lib_rug_n", "lib_rug_nw")], "variants", shape=(0, 0, 0, 16, 1, 16), collide=False)

    # ---- the window seat: a panelled oak box under a window, a buttoned green leather cushion, a low panelled back
    def wseat(left, right):
        a, b = (0.4 if left else 0), (15.6 if right else 16)
        els = [B((0, 0, 2), (16, 1.2, 14.4), OH), B((a, 1.2, 2.5), (b, 7.6, 14.4), OV), K.panel("n", a, 8, 1.5, 7.3, 2.5, 0.8, 0.3), K.panel("n", 8, b, 1.5, 7.3, 2.5, 0.8, 0.3),
               B((0, 7.6, 2), (16, 8.4, 14.4), OH), B((0.4 if left else 0, 8.4, 2.3), (15.6 if right else 16, 10, 14.4), {"*": LE, "up": BU}),
               B((0, 1.2, 14.4), (16, 15, 16), OV), K.panel("n", 0, 8, 10.2, 14.8, 14.4, 0.8, 0.3), K.panel("n", 8, 16, 10.2, 14.8, 14.4, 0.8, 0.3), B((0, 15, 14), (16, 16, 16), OH)]
        for on, f, p in ((left, "w", 0.4), (right, "e", 15.6)):
            if on:
                els += K.panel(f, 2.8, 14.2, 1.5, 7.3, p, 0.8, 0.3)
        return els
    block("window_seat", "Window Seat", K.run(wseat), "run", True, shape=(0, 0, 2, 16, 10, 16))

    # ---- the notice board: an oak frame two cells wide, cork, pinned notices, a brass title plate on its top rail
    def note(x, y, w, h, uv, layer=0, pin=GILT):
        z = 15.3 - 0.08 * layer
        return [B((x, y, z - 0.08), (x + w, y + h, z), NO, faces=("north",) + WE + UD, uv={"north": uv}),
                bit((x + w / 2 - 0.25, y + h - 1, z - 0.3), (x + w / 2 + 0.25, y + h - 0.5, z - 0.08), pin)]
    nb = [K.cut((1.5, 3.5, 15.3), (30.5, 24.5, 16), "lib_cork"), K.cut((0, 2, 14.6), (32, 3.5, 16), OH), K.cut((0, 24.5, 14.6), (32, 26, 16), OH),
          K.cut((0, 3.5, 14.6), (1.5, 24.5, 16), OV), K.cut((30.5, 3.5, 14.6), (32, 24.5, 16), OV), K.cut((11, 24.8, 14.42), (21, 25.7, 14.6), BR),
          [bit((x, 25.1, 14.38), (x + 1.6, 25.4, 14.42), DBR, faces=("north",)) for x in (12, 14, 18.4)],
          note(2.6, 14.5, 5, 8.5, (0, 0, 16, 16)), note(9, 17, 4.4, 6.4, (1, 0, 15, 12), pin=OXB), note(6.6, 12.4, 4.2, 4.6, (0, 3, 16, 14), 1), note(2.4, 4.6, 6.6, 6.6, (0, 0, 16, 13), pin=OXB),
          note(10.2, 5, 4.6, 8.6, (0, 0, 16, 16)), note(17.4, 14.6, 6, 8.6, (0, 0, 16, 16), pin=OXB), note(24.6, 17.4, 4.8, 5.8, (0, 1, 16, 12)),
          note(22.4, 12.6, 4.4, 5, (2, 4, 14, 15), 1), note(17.8, 4.8, 5, 8, (0, 0, 16, 15)), note(24, 5.6, 5.6, 5.6, (0, 0, 16, 12), pin=OXB),
          bit((25.2, 3.9, 15.1), (25.9, 6.4, 15.22), OXB), bit((27, 4.3, 15.1), (27.7, 6.4, 15.22), OXB), bit((25.6, 5.6, 15), (27.2, 7, 15.1), OXB)]
    block("notice_board", "Notice Board", C.cells(flat(nb), 2, 0), "long", True, shape=(0, 2, 14, 16, 16, 16), collide=False)


# ---------------------------------------------------------------- the stairs' timber and the doors

def _stairs(K):
    B, block, bit, rnd, sq = K.B, K.block, K.bit, K.rnd, K.sq
    L = 16 * math.sqrt(2)

    # ---- the string: a raking oak board under the stair, a bead along its lower edge; cell after cell it is one beam
    def string(x0, x1, b0, b1):
        r = ("x", -45, (8, 8, 0))
        return [B((x0, 3.8, 0), (x1, 8, L), OH, rot=r), B((b0, 3.2, 0), (b1, 3.8, L), OH, rot=r)]
    block("stair_string", "Stair String", [string(0.3, 2, 0, 2) + string(14, 15.7, 14, 16), string(0.3, 2, 0, 2), string(14, 15.7, 14, 16)], "variants",
          shape=(0, 0, 0, 16, 16, 16), collide=False)

    # ---- the handrail: a moulded raking rail on two square-turned balusters a cell, over the stair
    def baluster(cx, z, y0, y1):
        return [sq(y0, y0 + 2.4, 0.8, OV, cx, z), rnd(y0 + 2.4, y0 + 3.2, 1.05, OH, cx, z), sq(y0 + 3.2, y0 + 4, 0.5, OV, cx, z), rnd(y0 + 4, y0 + 9.4, 0.9, OV, cx, z),
                sq(y0 + 9.4, y0 + 10.2, 0.5, OV, cx, z), rnd(y0 + 10.2, y0 + 11, 1.05, OH, cx, z), sq(y0 + 11, y1, 0.8, OV, cx, z)]

    def rail(x0):
        r = ("x", -45, (8, 6, 0))
        return [B((x0, 4.9, 0), (x0 + 2.5, 5.6, L), OH, rot=r), B((x0 + 0.5, 4.3, 0), (x0 + 2, 4.9, L), OH, rot=r), B((x0 + 0.35, 5.6, 0), (x0 + 2.15, 6, L), WH, rot=r),
                baluster(x0 + 1.25, 4, -8, 8.6), baluster(x0 + 1.25, 12, 0, 16.6)]
    block("stair_rail", "Stair Rail", [rail(0) + rail(13.5), rail(0), rail(13.5)], "variants", shape=(0, 0, 0, 16, 16, 16), collide=False)

    # ---- the same rail level, along a landing's side (the landing's floor is the cell's foot)
    def level(x0):
        return [B((x0, 12.9, 0), (x0 + 2.5, 13.6, 16), OH), B((x0 + 0.5, 12.3, 0), (x0 + 2, 12.9, 16), OH), B((x0 + 0.35, 13.6, 0), (x0 + 2.15, 14, 16), WH),
                baluster(x0 + 1.25, 4, 0, 12.6), baluster(x0 + 1.25, 12, 0, 12.6)]
    block("landing_rail", "Landing Rail", [level(0) + level(13.5), level(0), level(13.5)], "variants", shape=(0, 0, 0, 16, 16, 16), collide=False)

    # ---- the newel: a square post, chamfered between its blocks, a moulded cap and a ball
    # alone in its cell's middle, or on the rail's line at the foot of a flight: at the cell's west or east side, hard against the first tread behind it
    def newel(x, z):
        return [sq(0, 2.6, 3, OH, x, z), sq(2.6, 3.2, 2.7, OH, x, z), sq(3.2, 6.4, 2.5, OV, x, z), rnd(6.4, 14, 2.5, OV, x, z), sq(14, 17, 2.5, OV, x, z), sq(17, 17.8, 3, OH, x, z),
                sq(17.8, 18.6, 3.4, OH, x, z), sq(18.6, 19.2, 2.6, OH, x, z), rnd(19.2, 19.8, 1.2, OV, x, z), rnd(19.8, 20.5, 1.6, OV, x, z), rnd(20.5, 22, 2.0, OV, x, z),
                rnd(22, 22.6, 1.5, OV, x, z)]
    block("newel", "Newel", [newel(8, 8), newel(1.25, 12.6), newel(14.75, 12.6)], "variants", shape=(5, 0, 5, 11, 16, 11), collide=False)

    # ---- the landing post: a slim turned post two cells high under a landing's corner; its head runs up through the half cell to the landing's slab
    block("landing_post", "Landing Post", [[sq(0, 2, 3.4, OH, 8, 8), sq(2, 3, 2.9, OH, 8, 8), sq(3, 6, 2.4, OV, 8, 8), rnd(6, 16, 2.2, OV, 8, 8)],
                                           [rnd(0, 13, 2.2, OV, 8, 8), sq(13, 20, 2.4, OV, 8, 8), sq(20, 21.5, 2.9, OH, 8, 8), sq(21.5, 24, 3.4, OH, 8, 8)]],
          "variants", shape=(5, 0, 5, 11, 16, 11), collide=False)


def _doors(K):
    B, block, bit, rnd, sq = K.B, K.block, K.bit, K.rnd, K.sq

    # ---- the door: a heavy oak leaf standing open against the east side, framed and panelled to the opening (west),
    # boarded behind, an iron strap across each cell, a brass ring and lock plate; each cell is whole in itself
    def leaf(k):
        lo, hi, b, t = (0.3 if k == 0 else 0), (15.7 if k == 2 else 16), (3 if k == 0 else 1.5), (13 if k == 2 else 14.5)
        els = [B((13.6, lo, -4), (16, hi, 20), BD), B((13, lo, -4), (13.6, hi, -1.6), OV), B((13, lo, 17.6), (13.6, hi, 20), OV), B((13, lo, -1.6), (13.6, b, 17.6), OH),
               B((13, t, -1.6), (13.6, hi, 17.6), OH), B((13, b, 7), (13.6, t, 9), OV),
               [B((13.25, b + 0.9, z), (13.6, t - 0.9, z + 6.8), WV) for z in (-0.7, 9.9)],
               B((12.8, 7, -3.5), (13, 8.4, 19.5), IR), [B((12.75, 6.5, z), (13, 8.9, z + 1.2), IR) for z in (-3.8, 18.6)],
               [bit((12.7, 7.4, z), (12.8, 8, z + 0.6), IRN) for z in (-2.9, 0.2, 3.3, 12.1, 15.2, 18.3)]]
        if k == 0:
            els += [B((12.75, 11.2, 6.9), (13, 15.6, 9.1), BR), B((12.4, 13.9, 7.7), (12.75, 14.5, 8.3), BR), B((12.3, 13.5, 6.9), (12.6, 13.9, 9.1), BR),
                    B((12.3, 11.6, 6.9), (12.6, 12, 9.1), BR), B((12.3, 12, 6.9), (12.6, 13.5, 7.3), BR), B((12.3, 12, 8.7), (12.6, 13.5, 9.1), BR),
                    K.dark((12.72, 14.7, 7.8), (12.75, 15.3, 8.2), faces=("west",))]
        return els
    block("door", "Door", [leaf(0), leaf(1), leaf(2)], "tall3", shape=(13, 0, 0, 16, 16, 16), collide=False)

    # ---- the strongroom door: iron plates riveted on oak, a heavy hinge strap a cell, a brass lock wheel with spokes
    # and two draw bolts
    def strong(k):
        lo, hi, y = (0.3 if k == 0 else 0), (15.7 if k == 2 else 16), (11.7 if k == 2 else 1.5)
        els = [B((13.8, lo, -4), (16, hi, 20), BD), B((13.2, lo, -4), (13.8, hi, 20), {"*": IR, "west": PL}, uv={"west": (0, 0, 16, 16)}),
               B((12.7, y, -4), (13.2, y + 2.8, 20), IR), [bit((12.5, y + 1.1, z), (12.7, y + 1.7, z + 0.6), IRN) for z in (-3.3, -0.3, 2.7, 5.7, 9.7, 12.7, 15.7, 18.7)],
               B((12.9, lo, -4), (13.2, hi, -2.8), IR), B((12.9, lo, 18.8), (13.2, hi, 20), IR)]
        if k == 0:
            R, a, o = 3.6, 3.6 * 0.4142, (12.3, 10.5, 8)
            ring = [((12, 10.5 + R - 0.6, 8 - a), (12.6, 10.5 + R, 8 + a)), ((12, 10.5 - R, 8 - a), (12.6, 10.5 - R + 0.6, 8 + a)),
                    ((12, 10.5 - a, 8 - R), (12.6, 10.5 + a, 8 - R + 0.6)), ((12, 10.5 - a, 8 + R - 0.6), (12.6, 10.5 + a, 8 + R)),
                    ((12.1, 10.2, 4.6), (12.5, 10.8, 11.4)), ((12.1, 7.1, 7.7), (12.5, 13.9, 8.3))]
            els += [B(p, q, BR, rot=rot) for p, q in ring for rot in (None, ("x", 45, o))]
            els += [B((11.7, 9.6, 7.1), (12.9, 11.4, 8.9), BR), B((11.4, 10, 7.5), (11.7, 11, 8.5), BR), B((12.9, 9.9, 7.4), (13.2, 11.1, 8.6), IR),
                    B((12.75, 10, -3.8), (13.2, 11, 3.8), IR), B((12.75, 10, 12.2), (13.2, 11, 19.8), IR),
                    [B((12.55, 9.6, z), (13.2, 11.4, z + 0.8), BR) for z in (-2.4, 1.6, 13.6, 17.6)]]
        else:
            els += [bit((12.95, 16 - y - 1.6, z), (13.2, 16 - y - 0.8, z + 0.8), IRN) for z in (-1.4, 3.6, 7.6, 11.6, 16.6)]
        return els
    block("strongroom_door", "Strongroom Door", [strong(0), strong(1), strong(2)], "tall3", shape=(13, 0, 0, 16, 16, 16), collide=False)

    # ---- the garden gate: square iron bars with brass spear heads, a bottom rail, two mid rails with a band of
    # lozenges between them, an arched top rail
    def top(z):
        return 22.4 + 4.4 * (1 - ((z - 8) / 11.4) ** 2)
    ups = [-3.4, -1, 2, 5, 8, 11, 14, 17, 19.4]
    gate = [[K.cut((14.3, 0.5, z - 0.6), (15.7, 24, z + 0.6), IR), sq(24, 24.5, 0.5, BR, 15, z), rnd(24.5, 25.7, 0.95, BR, 15, z)] for z in (-3.4, 19.4)]
    for z in ups[1:-1]:
        t = top(z)
        gate += [K.cut((14.6, 2, z - 0.4), (15.4, t + 1.2, z + 0.4), IR), B((14.45, t + 1.2, z - 0.55), (15.55, t + 1.6, z + 0.55), BR),
                 B((14.7, t + 1.5, z - 0.6), (15.3, t + 2.7, z + 0.6), BR, rot=("x", 45, (15, t + 2.1, z)))]
    gate += [B((14.4, (top(a) + top(b)) / 2 - 0.6, a), (15.6, (top(a) + top(b)) / 2 + 0.5, b), IR) for a, b in zip(ups, ups[1:])]
    gate += [B((14.4, y, -2.8), (15.6, y + 1.1, 18.8), IR) for y in (1.4, 8.8, 13.6)]
    gate += [[B((14.7, 10.8, z - 0.95), (15.3, 12.7, z + 0.95), IR, rot=("x", 45, (15, 11.75, z))), bit((14.5, 11.4, z - 0.35), (15.5, 12.1, z + 0.35), GILT)] for z in (0.5, 3.5, 6.5, 9.5, 12.5, 15.5)]
    block("gate", "Gate", K.tall(gate), "tall", shape=(14, 0, 0, 16, 16, 16), collide=False)

    P = PRE
    GROUPS["hall"] = [(P + "reading_table", 0, 0, 0, 1, 0), (P + "reading_table_lamp", 1, 0, 0, 0, 0), (P + "reading_table", 2, 0, 0, 3, 0)] + \
        [(P + "reading_bench", x, 0, z, x + 1, 0) for x in range(3) for z in (-1, 1)] + [(P + "runner", x, 0, 2, x + 1, 0) for x in range(3)]
    GROUPS["desk"] = [(P + "librarian_desk", x, 0, 0, x + 1, 0) for x in range(3)] + [(P + "book_trolley", 1, 0, 1, 0, 0), (P + "stool", 2, 0, 1, 0, 0), (P + "card_index", 0, 0, 1, 0, 180)]
    GROUPS["stairs"] = [c for i in (1, 2, 3) for c in (("stair", 0, i, i, 0, 0), (P + "stair_string", 0, i - 1, i, 0, 0), (P + "stair_rail", 0, i + 1, i, 0, 0))] + [(P + "newel", 0, 0, 0, 0, 0)]
    GROUPS["rug"] = [(P + "rug", x, 0, z, (x != 1) + (z != 1), {(0, 0): 0, (1, 0): 0, (2, 0): 90, (2, 1): 90, (2, 2): 180, (1, 2): 180, (0, 2): 270, (0, 1): 270, (1, 1): 0}[(x, z)])
                     for x in range(3) for z in range(3)]
    GROUPS["short"] = [(P + "door", 0, 0, 0, 0, 0), (P + "door", 0, 1, 0, 2, 0), (P + "door", 2, 0, 0, 0, 180), (P + "door", 2, 1, 0, 2, 180),
                       (P + "strongroom_door", 4, 0, 0, 0, 0), (P + "strongroom_door", 4, 1, 0, 2, 0), (P + "lamp_standard", 6, 0, 0, 0, 0), (P + "lamp_standard", 6, 1, 0, 2, 0)]


# ---------------------------------------------------------------- pictures and checks

def _stair(F):
    """A plain stair block, for the pictures only: the strings and rails are shown about it."""
    return {"name": "", "parts": [[F.box((0, 0, 0), (16, 8, 16), "oak"), F.box((0, 8, 8), (16, 16, 16), "oak")]], "shape": (0, 0, 0, 16, 16, 16), "light": 0, "collide": True, "extra": {}}


def _load():
    """Only this file's pieces: it stands on its own."""
    import sys
    from pathlib import Path
    sys.path.insert(0, str(Path(__file__).parent))
    import gen_castle_furniture as G
    F = G.Furniture()
    me = sys.modules[__name__]
    me.register(F)
    return G, F, me


def pictures(out, only):
    """A strip a piece (front, right and back, then its other forms), a strip a group, and sheets of twelve pieces, each
    from the front and from the right. Nothing is written but into ``out``."""
    from pathlib import Path
    import registry_models as rm
    G, F, me = _load()
    F.blocks["stair"] = _stair(F)
    mats = dict(F.mats)
    out = Path(out)
    out.mkdir(parents=True, exist_ok=True)
    T = 400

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
        tiles = [((k + " " + v).strip(), C._draw(F, rm, mats, cs, C.VIEWS[v], wall, size=T - 10)) for k, cs in scenes.items()
                 for v in (("front", "right") if wall else ("front", "right", "back") if k == first else ("front",))]
        strip(tiles, out / f"{name}.png")
        big = max(scenes.values(), key=len) if kind == "run" else scenes[first]
        sheet.append((name, [C._draw(F, rm, mats, big, C.VIEWS[v], wall) for v in ("front", "right")]))
    for name, cs in me.GROUPS.items():
        if not only or name in only:
            strip([(name + " " + v, C._draw(F, rm, mats, cs, C.VIEWS[v], size=560)) for v in ("front", "right", "back", "above")], out / f"group_{name}.png", 570)
    if not only:
        S = 310
        for s in range(0, len(sheet), 12):
            page = sheet[s:s + 12]
            img = Image.new("RGB", (6 * S, ((len(page) + 2) // 3) * (S + 20)), (58, 54, 60))
            d = ImageDraw.Draw(img)
            for n, (label, (a, b)) in enumerate(page):
                x, y = n % 3 * 2 * S, n // 3 * (S + 20)
                img.paste(a, (x + 5, y + 5), a)
                img.paste(b, (x + S + 5, y + 5), b)
                d.text((x + 9, y + S + 2), label, fill=(240, 230, 200))
            img.save(out / f"sheet_{s // 12 + 1:02d}.png")
    print(f"{len(sheet)} pieces and {len(me.GROUPS)} groups drawn to {out}")


def check():
    """The models' own rules: boxes in bounds and the right way round, uv in the tile, at most four parts, a sane shape,
    light only where something glows, no lib_ texture of this file unused, no other file's texture used."""
    G, F, me = _load()
    ids = [b for b in F.blocks if b.startswith(PRE)]
    assert ids and set(ids) == set(me.PREVIEW), set(ids) ^ set(me.PREVIEW)
    boxes = 0
    for bid in ids:
        b, s = F.blocks[bid], F.blocks[bid]["shape"]
        assert all(0 <= v <= 16 for v in s) and all(s[k] < s[k + 3] for k in range(3)), (bid, s)
        assert len(b["parts"]) == {"tall": 2, "tall3": 3, "run": 4, "long": 2}.get(me.PREVIEW[bid][0], len(b["parts"])), bid
        for i, els in enumerate(b["parts"]):
            assert els and len(els) <= 400, (bid, i, len(els))
            for e in els:
                boxes += 1
                assert all(-16 <= v <= 32 for v in e["from"] + e["to"]) and all(a <= c for a, c in zip(e["from"], e["to"])), (bid, i, e)
                assert sum(a < c for a, c in zip(e["from"], e["to"])) >= 2, (bid, i, e)
                assert all(0 <= v <= 16 for f in e["faces"].values() for v in f["uv"]), (bid, i, e)
                assert e.get("rotation", {}).get("angle", 0) in (-45, -22.5, 0, 22.5, 45), (bid, i, e)
        assert bool(b["light"]) == any(e.get("shade") is False for els in b["parts"] for e in els), bid + ": light and what glows do not agree"
    own = sorted(_textures())
    unused = [n for n in own if not any(n in F.used(p, F.blocks[bid]["extra"]) for bid in ids for p in F.blocks[bid]["parts"])]
    assert not unused, unused
    print(f"{len(ids)} pieces, {sum(len(F.blocks[b]['parts']) for b in ids)} models, {boxes} boxes, {len(own)} own textures: the models are sound")
    for bid in ids:
        print(f"  {bid[len(PRE):]:20} {me.PREVIEW[bid][0]:8} parts {len(F.blocks[bid]['parts'])} boxes {[len(p) for p in F.blocks[bid]['parts']]}")


if __name__ == "__main__":
    import sys
    if "--check" in sys.argv:
        check()
    else:
        pictures(sys.argv[1], set(sys.argv[2:]))
