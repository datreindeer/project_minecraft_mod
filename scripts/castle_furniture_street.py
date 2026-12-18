"""The Capital's street furniture: lamp posts and wall lanterns, benches, the well and the pump, troughs and hitching
rails, sign and notice boards, the goods standing about (crates, barrels, sacks, a hand cart, firewood), market stalls,
bollards, cellar hatches and rain barrels. An old walled trading city: dark wrought iron, weathered oak, grey stone
feet, warm lantern glass, red and umber tiles. Everything faces north (front to z = 0, the wall of a wall piece behind
z = 16); left is west (x = 0). The textures are this file's own (``street_``).

A piece two cells high is drawn whole (y to 32) and cut into lower (part 0) and upper (part 1) by ``tall``; a run
east-west has part 0 single, 1 west end, 2 middle, 3 east end."""
import math
import random

from PIL import Image, ImageDraw

from castle_furniture_arcane import _cloth, _metal, _patches, _tex
from castle_furniture_archery import _rope, _straw, _straw_end, _wood
from castle_furniture_hall import flat, mirror
from castle_furniture_keep import split

NS, WE, UD = ("north", "south"), ("west", "east"), ("down", "up")
SIDES = NS + WE
OAK, OAK_D, OAK_L = (112, 90, 68), (72, 56, 42), (146, 122, 94)
PINE, PINE_D, PINE_L = (176, 146, 104), (128, 102, 68), (204, 178, 136)
RED, CREAM = (176, 50, 44), (234, 222, 192)

# the patches of street_bits: 0 crust 1 crumb 2 cheese 3 apple / 4 greens 5 carrot 6 terracotta 7 glazed blue /
# 8 red cloth 9 blue cloth 10 ochre cloth 11 green cloth / 12 grain 13 paper 14 iron 15 plum
BITS = [(170, 112, 56), (222, 188, 120), (232, 196, 88), (186, 44, 40), (84, 138, 62), (226, 128, 44), (176, 96, 62), (78, 110, 140),
        (164, 44, 44), (52, 78, 150), (204, 160, 70), (62, 110, 70), (222, 190, 110), (232, 224, 200), (44, 46, 54), (110, 60, 120)]


# ---------------------------------------------------------------- textures

def _stone(x, y, r):
    """Grey street stone, worn: soft mottling, a pit here and there."""
    g = math.sin(x * 0.9 + y * 0.5) + math.sin(y * 1.2 - x * 0.45)
    c = (168, 166, 160) if g > 1.15 else (112, 110, 108) if g < -1.25 else (140, 138, 134)
    return (92, 90, 90) if (x * 7 + y * 13) % 37 == 0 else c


def _ashlar(x, y, r):
    """The same stone laid in courses four high, the joints dark, the upper edge of each stone catching the light."""
    c = _stone(x, y, r)
    if y % 4 == 3 or (x + (y // 4) * 5) % 8 == 0:
        return (84, 82, 84)
    return tuple(v + 16 for v in c) if y % 4 == 0 else c


def _tile(x, y, r):
    """Roof tiles, red and umber, each course lapped over the next, the tiles of a course breaking joint."""
    row, col = y // 4, (x + (y // 4) * 2) // 4
    base = ((170, 76, 50), (148, 62, 44), (186, 94, 58), (132, 70, 48))[(row * 3 + col * 5) % 4]
    if y % 4 == 3:
        return tuple(v * 0.55 for v in base)
    if (x + row * 2) % 4 == 0:
        return tuple(v * 0.72 for v in base)
    return tuple(v + 18 for v in base) if y % 4 == 0 else base


def _water(x, y, r):
    w = math.sin(x * 0.8 + math.sin(y * 0.7) * 1.6) + math.sin(y * 1.1 - x * 0.3)
    return (150, 196, 214) if w > 1.3 else (38, 76, 108) if w < -1.2 else (62, 110, 140)


def _sack(x, y, r):
    c = (196, 168, 118) if (x + y) % 2 else (172, 144, 98)
    if (x * 3 + y * 7) % 19 == 0:
        c = (128, 104, 68)
    return tuple(v + 14 for v in c) if (x - y) % 7 == 0 else c


def _glass(x, y, r):
    """A lantern's side, 5 x 6 at the top left (cut-out): warm glass round the edge, the flame seen through the middle."""
    if x > 4 or y > 5:
        return (250, 196, 96)
    if 1 <= x <= 3 and 1 <= y <= 4:
        return None
    return (255, 226, 140) if (x + y) % 2 else (246, 184, 84)


def _letters(x, y, r):
    """A finger board's paint: cream, a line of worn black lettering along it (three rows, repeated)."""
    if y % 4 == 3:
        return (120, 100, 76)
    if y % 4 in (1, 2) and x % 16 not in (0, 15) and (x * 5 + y * 3 + x // 3) % 3 == 0:
        return (40, 36, 34)
    return (230, 218, 186) if (x + y) % 3 else (212, 198, 164)


def _notices():
    """Notices pinned to a board (cut-out), the sheet 16 x 16 over the board: three papers, their lines, a red seal."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    for (x0, y0, x1, y1), paper in (((3, 2, 7, 8), (236, 228, 202)), ((9, 3, 12, 7), (222, 208, 170)), ((6, 10, 11, 13), (240, 234, 214)), ((3, 10, 4, 12), (206, 190, 150))):
        d.rectangle([x0, y0, x1, y1], fill=paper + (255,))
        for y in range(y0 + 1, y1, 2):
            d.line([(x0 + 1, y), (x1 - 1 - (y % 3 == 0), y)], fill=(70, 62, 58, 255))
        d.point((x0 + (x1 - x0) // 2, y0), fill=(52, 54, 62, 255))            # its nail
        d.point((x1, y1), fill=tuple(v - 40 for v in paper) + (255,))
    d.point([(10, 12), (11, 12)], fill=(176, 40, 36, 255))                    # a seal
    return img


def _flowers(bloom, heart, seed, leaf=(74, 128, 60)):
    """Flowers seen from the side (cut-out): stalks and leaves, a head on each."""
    rng = random.Random(seed)
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    for i, x in enumerate((2, 5, 8, 11, 13)):
        top = 3 + (i * 5) % 6
        d.line([(7 + i % 3, 15), (x, top + 2)], fill=(52, 96, 46, 255))
        for k in range(2):
            d.point((x + (1 if (i + k) % 2 else -1), top + 5 + k * 3), fill=leaf + (255,))
            d.point((x + (2 if (i + k) % 2 else -2), top + 4 + k * 3), fill=tuple(v + 30 for v in leaf) + (255,))
        c = bloom[rng.randrange(len(bloom))]
        d.rectangle([x - 1, top, x + 1, top + 2], fill=c + (255,))
        d.point([(x - 1, top), (x + 1, top + 2)], fill=tuple(max(0, v - 44) for v in c) + (255,))
        d.point((x, top + 1), fill=heart + (255,))
    return img


def _leaves(x, y, r):
    k = r.random()
    c = (96, 146, 66) if k < 0.22 else (40, 78, 40) if k < 0.48 else (64, 110, 50)
    return (30, 58, 32) if (x * 3 + y * 5) % 11 == 0 else c


def _earth(x, y, r):
    k = r.random()
    return (104, 78, 56) if k < 0.2 else (58, 42, 32) if k < 0.45 else (80, 58, 42)


def _awning(x, y, r):
    """Awning cloth, red and cream in stripes two wide, running down the slope."""
    c = RED if x % 4 < 2 else CREAM
    k = 10 if x % 2 == 0 else -8
    return tuple(v + k - (10 if (x + y * 3) % 7 == 0 else 0) for v in c)


def _valance(x, y, r):
    """The awning's hanging edge (cut-out), three rows at the top: the stripes, scalloped below."""
    if y > 2 or (y == 2 and x % 4 in (0, 3)):
        return None
    c = RED if (x + 1) % 4 < 2 else CREAM
    return tuple(v - (26 if y == 2 else 0) for v in c)


def _logs(x, y, r):
    """The ends of stacked firewood, 4 x 4 a billet: pale split faces of four shades, the heart a little darker, dark gaps."""
    cx, cy = x % 4, y % 4
    k = (x // 4 * 3 + y // 4 * 5) % 4
    if cy == 3 or cx == 3:
        return (44, 32, 24)
    c = ((214, 180, 128), (190, 154, 104), (226, 196, 146), (176, 138, 90))[k]
    return tuple(v - 26 for v in c) if (cx, cy) == (1, 1) else tuple(v + 12 for v in c) if cy == 0 else c


def _bark(x, y, r):
    g = math.sin(y * 2.1 + math.sin(x * 0.6) * 1.4)
    c = (96, 72, 52) if g > 0.6 else (52, 38, 28) if g < -0.7 else (72, 54, 40)
    return (198, 164, 112) if y % 4 == 0 and (x + y) % 9 < 3 else c       # a split face showing


def _textures():
    oak, pine = _tex(_wood(OAK, OAK_D, OAK_L), 801), _tex(_wood(PINE, PINE_D, PINE_L), 802)
    stave = _tex(_wood((128, 98, 66), (82, 60, 40), (160, 128, 90), joint=4), 803)
    return {"street_oak_h": oak, "street_oak_v": oak.transpose(Image.ROTATE_90), "street_pine_h": pine, "street_pine_v": pine.transpose(Image.ROTATE_90),
            "street_stave": stave.transpose(Image.ROTATE_90), "street_stave_h": stave,
            "street_iron": _tex(_metal((50, 52, 60), (24, 25, 30), (98, 102, 116)), 804, 3),
            "street_stone": _tex(_stone, 805, 5), "street_ashlar": _tex(_ashlar, 806, 5), "street_tile": _tex(_tile, 807, 5),
            "street_water": _tex(_water, 808, 3), "street_sack": _tex(_sack, 809, 4), "street_rope": _tex(_rope, 810, 3),
            "street_glass": _tex(_glass, 811, 2), "street_letters": _tex(_letters, 812, 3), "street_notices": _notices(),
            "street_flowers_red": _flowers(((204, 44, 48), (226, 84, 70)), (250, 216, 90), 813),
            "street_flowers_yellow": _flowers(((244, 204, 60), (250, 228, 120)), (176, 96, 30), 814),
            "street_flowers_blue": _flowers(((84, 110, 214), (240, 240, 246), (120, 150, 236)), (250, 220, 110), 815),
            "street_leaves": _tex(_leaves, 816, 5), "street_earth": _tex(_earth, 817, 5),
            "street_awning": _tex(_awning, 818, 3), "street_valance": _tex(_valance, 819, 3),
            "street_logs": _tex(_logs, 820, 4), "street_bark": _tex(_bark, 821, 4),
            "street_hay": _tex(_straw, 822), "street_hay_end": _tex(_straw_end, 823),
            "street_cloth_red": _tex(_cloth((164, 44, 44), (110, 24, 28), (204, 80, 72)), 824),
            "street_bits": _patches(BITS)}


# ---------------------------------------------------------------- the pieces

def register(F):
    F.mats.update(_textures())
    OH, OV, PH, PV, ST, STH, IR, STO, ASHL, TILE = ("street_" + n for n in ("oak_h", "oak_v", "pine_h", "pine_v", "stave", "stave_h", "iron", "stone", "ashlar", "tile"))
    WATER, SACK, ROPE, BT, HAY, HAYE = ("street_" + n for n in ("water", "sack", "rope", "bits", "hay", "hay_end"))

    def B(lo, hi, mat, **kw):
        """F.box; the material may be a dict face -> material ("*": the rest)."""
        m = mat if isinstance(mat, str) else mat["*"]
        el = F.box(lo, hi, m, **kw)
        if not isinstance(mat, str):
            for f, face in el["faces"].items():
                face["texture"] = "#" + mat.get(f, m)
        return el

    def block(bid, name, parts, **kw):
        F.block("castle_street_" + bid, "Street " + name, [flat(p) for p in parts], **kw)

    def tall(els):
        return split(els, 1)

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
        """A round of radius r, near enough: a square and the same square turned an eighth."""
        a = r * 0.82
        return [sq(y0, y1, a, mat, cx, cz, **kw), sq(y0, y1, a, mat, cx, cz, rot=("y", 45, (cx, y0, cz)), **kw)]

    def ring(y0, y1, r, t, mat, cx=8, cz=8):
        """A flat square ring: outer half-width r, t thick."""
        return [B((cx - r, y0, cz - r), (cx + r, y1, cz - r + t), mat), B((cx - r, y0, cz + r - t), (cx + r, y1, cz + r), mat),
                B((cx - r, y0, cz - r + t), (cx - r + t, y1, cz + r - t), mat), B((cx + r - t, y0, cz - r + t), (cx + r, y1, cz + r - t), mat)]

    def hoop(cx, cy, z0, z1, r=1.3, t=0.4):
        """An iron ring hanging flat against a face, in the x-y plane."""
        return [B((cx - r, cy + r - t, z0), (cx + r, cy + r, z1), IR), B((cx - r, cy - r, z0), (cx + r, cy - r + t, z1), IR),
                B((cx - r, cy - r + t, z0), (cx - r + t, cy + r - t, z1), IR), B((cx + r - t, cy - r + t, z0), (cx + r, cy + r - t, z1), IR)]

    def lantern(cx, y0, cz, r=2.5, h=6.0):
        """A four-sided lantern standing on y0: an iron foot, glass between corner bars, a stepped roof and finial, its flame."""
        a, t = r - 0.3, y0 + 0.7 + h
        g = (0, 0, 5, 6)
        return [sq(y0, y0 + 0.7, r, IR, cx, cz), sq(y0 - 0.5, y0, r - 1.1, IR, cx, cz),
                [B((cx + dx * a - 0.3, y0 + 0.7, cz + dz * a - 0.3), (cx + dx * a + 0.3, t, cz + dz * a + 0.3), IR) for dx in (-1, 1) for dz in (-1, 1)],
                [F.box((cx - a, y0 + 0.7, cz + d), (cx + a, t, cz + d), "street_glass", faces=NS, shade=False, uv={f: g for f in NS}) for d in (-a, a)],
                [F.box((cx + d, y0 + 0.7, cz - a), (cx + d, t, cz + a), "street_glass", faces=WE, shade=False, uv={f: g for f in WE}) for d in (-a, a)],
                sq(t, t + 0.6, r + 0.7, IR, cx, cz), sq(t + 0.6, t + 1.4, r - 0.2, IR, cx, cz), sq(t + 1.4, t + 2.1, r - 1.2, IR, cx, cz),
                sq(t + 2.1, t + 2.9, 0.3, IR, cx, cz), sq(t + 2.9, t + 3.6, 0.55, IR, cx, cz),
                B((cx - 0.5, y0 + 0.7, cz - 0.5), (cx + 0.5, y0 + 1.9, cz + 0.5), "wax"), F.cross((cx, y0 + 1.9, cz), 3.4, 4.2, "flame")]

    def scroll(x, y, s, z=8.0, n=4.4):
        """A scrolled stay: a bar rising outward at 45 degrees from (x, y), a curl at each end; s: +1 east, -1 west."""
        o = (x, y, z)
        return [B((x - 0.3, y, z - 0.3), (x + 0.3, y + n, z + 0.3), IR, rot=("z", -45 * s, o)),
                B((x - 0.3 - 0.9 * s if s < 0 else x - 0.3, y + n - 0.6, z - 0.3), (x + 0.3 if s < 0 else x + 1.2, y + n, z + 0.3), IR, rot=("z", -45 * s, o)),
                B((x - 1.2 if s > 0 else x - 0.3, y, z - 0.3), (x + 0.3 if s > 0 else x + 1.2, y + 0.6, z + 0.3), IR, rot=("z", -45 * s, o))]

    # ---- the lamp post, three cells high: the stone foot, the shaft with its ladder bar, the head; or a head of two lanterns
    foot = [sq(0, 2, 4.6, STO), sq(2, 4, 3.6, "street_ashlar"), sq(4, 5, 2.7, STO), sq(5, 6, 2, IR), sq(6, 8.5, 1.5, IR), sq(8.5, 9.2, 1.8, IR), sq(9.2, 16, 1.1, IR)]
    shaft = [sq(0, 16, 1.1, IR), sq(8.6, 9.6, 1.5, IR), sq(10, 10.5, 1.3, IR), B((3.6, 12, 7.6), (12.4, 12.8, 8.4), IR),
             B((3, 11.8, 7.4), (3.8, 13, 8.6), IR), B((12.2, 11.8, 7.4), (13, 13, 8.6), IR), sq(11.6, 13.2, 1.4, IR), sq(3, 3.6, 1.3, IR)]
    head = [sq(0, 3.6, 1.1, IR), sq(3.6, 4.4, 1.7, IR), sq(1.2, 1.8, 1.4, IR), scroll(8.6, 0.4, 1), scroll(7.4, 0.4, -1),
            turn(B((7.7, 0.4, 8.6), (8.3, 4.8, 9.2), IR), "x", 45, (8, 0.4, 8.6)), turn(B((7.7, 0.4, 6.8), (8.3, 4.8, 7.4), IR), "x", -45, (8, 0.4, 7.4)),
            lantern(8, 4.9, 8, 2.6, 6.2)]
    pair = [sq(0, 8.4, 1.1, IR), sq(5.4, 7.6, 1.5, IR), sq(8.4, 9.2, 1.6, IR), sq(9.2, 11.4, 0.4, IR), sq(11.4, 12.4, 0.7, IR), sq(1.2, 1.8, 1.4, IR),
            B((0.8, 6, 7.5), (15.2, 7, 8.5), IR), scroll(9, 1.6, 1, n=5.6), scroll(7, 1.6, -1, n=5.6),
            lantern(3.2, 7.5, 8, 2.1, 5.2), lantern(12.8, 7.5, 8, 2.1, 5.2)]
    block("lamp_post", "Lamp Post", [foot, shaft, head, pair], shape=(5, 0, 5, 11, 16, 11), light=15)

    # ---- the wall lantern: a lantern hung from a scrolled iron bracket on a house wall
    wl = [B((6.6, 3, 15.3), (9.4, 15, 16), IR), [bit((7.6, y, 15.1), (8.4, y + 0.8, 15.3), 14) for y in (3.8, 13.4)],
          B((7.5, 13.2, 5.6), (8.5, 14.2, 15.3), IR), B((7.6, 5.6, 14.4), (8.4, 14.8, 15.2), IR, rot=("x", -45, (8, 6, 14.9))),
          B((7.6, 12.2, 5.2), (8.4, 14.2, 5.8), IR), B((7.6, 12.2, 5.8), (8.4, 12.8, 6.6), IR),                       # the arm's curled end
          B((7.8, 12, 7.8), (8.2, 13.2, 8.2), IR), lantern(8, 2.2, 8, 2.4, 5.6)]
    block("wall_lantern", "Wall Lantern", [wl], shape=(5, 1.5, 5, 11, 15, 16), light=14, collide=False)

    # ---- the bench: oak slats on wrought-iron ends, a slatted back
    def bench(left, right):
        els = [[B((0, 7, z), (16, 7.8, z + 2), PH) for z in (4, 6.4, 8.8)], B((0, 10, 10.9), (16, 12, 11.6), PH), B((0, 12.6, 10.9), (16, 14.6, 11.6), PH)]
        ends = [(0.6, True)] * left + [(14.6, True)] * right + ([] if left or right else [(7.6, False)])
        if left and not right:
            ends.append((15.6, False))
        for at, arm in ends:
            w = 0.8 if arm else 0.4
            els += [B((at, 0, 4.2), (at + w, 7, 5), IR), B((at, 0, 11.6), (at + w, 15.4, 12.4), IR), B((at, 0.8, 5), (at + w, 1.5, 11.6), IR), B((at, 6.2, 5), (at + w, 7, 11.6), IR)]
            if arm:
                els += [B((at - 0.2, 10.6, 3.8), (at + 1, 11.3, 11.8), IR), B((at, 7, 4.2), (at + w, 10.6, 5), IR), B((at, 9.4, 3.2), (at + w, 10.6, 3.9), IR),
                        B((at, 15.4, 11.4), (at + w, 16, 12.6), IR),
                        B((at + 0.1, 1.5, 7.9), (at + 0.7, 6.4, 8.5), IR, rot=("x", 45, (at + 0.4, 3.8, 8.2))), B((at + 0.1, 1.5, 7.9), (at + 0.7, 6.4, 8.5), IR, rot=("x", -45, (at + 0.4, 3.8, 8.2)))]
        return els
    block("bench", "Bench", [bench(True, True), bench(True, False), bench(False, False), bench(False, True)], shape=(0, 0, 4, 16, 8, 12.4))

    # ---- the well: a round stone head, a windlass between two posts, a bucket on its rope, a little tiled roof
    well = [ring(0, 9, 5.7, 1.7, ASHL), turn(ring(0, 9, 5.7, 1.7, ASHL), "y", 45, (8, 0, 8)), ring(9, 10, 6, 2.1, STO), turn(ring(9, 10, 6, 2.1, STO), "y", 45, (8, 9, 8)),
            sq(6, 6.02, 4.3, WATER, faces=("up",)), sq(6, 6.02, 4.3, WATER, faces=("up",), rot=("y", 45, (8, 6, 8))),
            B((0.4, 0, 7.2), (2, 26, 8.8), OV), B((14, 0, 7.2), (15.6, 26, 8.8), OV), B((0.4, 23.4, 7.3), (15.6, 24.6, 8.7), OH),
            [B((x, 21.2, 7.6), (x + 0.6, 24.6, 8.4), OV, rot=("z", a, (x + 0.3, 24, 8))) for x, a in ((3.2, -45), (12.2, 45))],
            B((2, 17.6, 7.2), (14, 19.2, 8.8), PH), B((2, 17.6, 7.2), (14, 19.2, 8.8), PH, rot=("x", 45, (8, 18.4, 8))),
            B((6.4, 17.2, 6.8), (9.6, 19.6, 9.2), ROPE), B((6.4, 17.2, 6.8), (9.6, 19.6, 9.2), ROPE, rot=("x", 45, (8, 18.4, 8))),
            B((15.6, 18.1, 7.7), (16, 18.7, 8.3), IR), B((15.7, 15.4, 7.7), (16.2, 18.7, 8.3), IR), B((15.7, 15.4, 7.7), (16.8, 16, 8.3), PH),   # the crank
            B((7.85, 13.6, 7.05), (8.15, 17.4, 7.35), ROPE),
            rnd(10.6, 13, 1.6, "street_stave", 8, 7.2), rnd(11, 11.5, 1.75, IR, 8, 7.2), sq(13, 13.02, 0.9, WATER, 8, 7.2, faces=("up",)),
            B((6.5, 12.6, 7), (6.8, 14, 7.4), IR), B((9.2, 12.6, 7), (9.5, 14, 7.4), IR), B((6.5, 13.7, 7), (9.5, 14, 7.4), IR),               # the bucket's bail
            B((0, 27.6, 0.4), (16, 28.6, 8), {"*": OH, "up": TILE}, rot=("x", -22.5, (8, 28.6, 8))), B((0, 27.6, 8), (16, 28.6, 15.6), {"*": OH, "up": TILE}, rot=("x", 22.5, (8, 28.6, 8))),
            B((0, 28.4, 7.3), (16, 29.3, 8.7), TILE), [[B((x, 26, 4.2), (x + 1.6, 26.9, 11.8), OH), B((x, 26.9, 6), (x + 1.6, 27.8, 10), OH)] for x in (0.4, 14)]]
    block("well", "Well", tall(well), shape=(1, 0, 1, 15, 16, 15))

    # ---- the pump: a cast-iron hand pump on a stone slab, a stone basin under its spout
    lever = ("x", -22.5, (8, 14.2, 12.6))
    pump = [B((1, 0, 1), (15, 1.5, 15), STO), sq(1.5, 2.4, 2.4, IR, 8, 11), sq(2.4, 11.5, 1.6, IR, 8, 11), sq(6, 6.8, 1.9, IR, 8, 11),
            sq(11.5, 14.4, 2.1, IR, 8, 11), sq(14.4, 15.1, 1.5, IR, 8, 11), sq(15.1, 16.3, 0.5, IR, 8, 11), sq(16.3, 17, 0.8, IR, 8, 11),
            B((7.2, 11.8, 5.6), (8.8, 13.2, 8.9), IR), B((7.2, 10.6, 5.6), (8.8, 11.8, 6.8), IR), bit((7.7, 6, 5.95), (8.3, 10.6, 6.45), 7),      # the spout and its water
            B((7.6, 13.6, 12.8), (8.4, 14.8, 13.4), IR), B((7.6, 4.6, 12.4), (8.4, 15.4, 13.2), IR, rot=lever), B((7.3, 3.2, 12.1), (8.7, 4.6, 13.5), IR, rot=lever),
            B((4, 1.5, 2), (12, 2.6, 8), STO), [B((4, 2.6, z), (12, 6, z + 1.2), "street_ashlar") for z in (2, 6.8)], [B((x, 2.6, 3.2), (x + 1.2, 6, 6.8), "street_ashlar") for x in (4, 10.8)],
            B((5.2, 5, 3.2), (10.8, 5.02, 6.8), WATER, faces=("up",))]
    block("pump", "Pump", [pump], shape=(1, 0, 1, 15, 15, 15))

    # ---- the trough: a long stone horse trough, water in it
    def trough(left, right):
        x0, x1 = (0.6 if left else 0), (15.4 if right else 16)
        els = [B((x0, 0, 3.4), (x1, 3, 12.6), STO), B((x0, 3, 3), (x1, 8, 4.6), ASHL), B((x0, 3, 11.4), (x1, 8, 13), ASHL),
               B((x0, 8, 2.8), (x1, 8.8, 4.8), STO), B((x0, 8, 11.2), (x1, 8.8, 13.2), STO),
               B((x0, 7, 4.6), (x1, 7.02, 11.4), WATER, faces=("up",))]
        for at, on in ((x0, left), (x1 - 1.6, right)):
            if on:
                els += [B((at, 3, 4.6), (at + 1.6, 8, 11.4), ASHL), B((at - 0.2, 8, 4.8), (at + 1.8, 8.8, 11.2), STO)]
        if left:
            els += hoop(4.5, 5.2, 2.6, 3)
        if right and not left:
            els += hoop(11.5, 5.2, 2.6, 3)
        return els
    block("trough", "Trough", [trough(True, True), trough(True, False), trough(False, False), trough(False, True)], shape=(0, 0, 3, 16, 8.8, 13))

    # ---- the hitching rail: oak posts with an iron ring, a rail between them
    def hitch(posts, ringed):
        els = [B((0, 10.6, 7.2), (16, 12.2, 8.8), OH)]
        for x in posts:
            els += [sq(0, 1.4, 2, STO, x, 8), B((x - 1.3, 1.4, 6.7), (x + 1.3, 14, 9.3), OV), sq(14, 14.6, 1, OV, x, 8), sq(12.6, 13.4, 1.5, IR, x, 8),
                    hoop(x, 7.2, 6.1, 6.5, 1.4), B((x - 0.3, 8.2, 6.2), (x + 0.3, 9, 6.7), IR)]
        if ringed:
            els += [hoop(8, 9.2, 6.6, 7, 1.3), B((7.7, 10.2, 6.6), (8.3, 10.8, 7.2), IR)]
        return els
    block("hitching_post", "Hitching Post", [hitch((3.2, 12.8), False), hitch((2.5,), False), hitch((), True), hitch((13.5,), False)], shape=(0, 0, 6.7, 16, 13, 9.3))

    # ---- the signpost: a finger post, three boards pointing east, west and north
    def finger(lo, hi, tip, axis):
        """A board and its pointed end (two steps), lettered on both faces; tip: +1 or -1 along ``axis``."""
        i = "xz".index(axis) * 2
        faces = NS if axis == "x" else WE
        n = int(hi[i] - lo[i])
        mat = {"*": PH, **{f: "street_letters" for f in faces}}
        els = [B(lo, hi, mat, uv={f: (0, 0, n, 4) for f in faces})]
        for k, cut in ((1, 0.7), (2, 1.3)):
            a, b = list(lo), list(hi)
            a[i], b[i] = (hi[i] + k - 1, hi[i] + k) if tip > 0 else (lo[i] - k, lo[i] - k + 1)
            a[1], b[1] = lo[1] + cut, hi[1] - cut
            els.append(B(a, b, PH))
        return els
    sign = [sq(0, 1.6, 2.4, STO), sq(1.6, 2.6, 1.7, STO), B((7, 2.6, 7), (9, 29, 9), OV), sq(29, 29.6, 1.3, OV), sq(29.6, 30.6, 0.8, IR), sq(12, 12.8, 1.2, IR),
            finger((9, 24, 7.5), (14, 28, 8.5), 1, "x"), finger((2, 19.2, 7.5), (7, 23.2, 8.5), -1, "x"), finger((7.5, 16.4, 2), (8.5, 20.4, 7), -1, "z"),
            B((8.6, 25.6, 7.3), (9.6, 26.4, 8.7), IR), B((6.4, 20.8, 7.3), (7.4, 21.6, 8.7), IR), B((7.3, 18, 6.4), (8.7, 18.8, 7.4), IR)]
    block("signpost", "Signpost", tall(sign), shape=(6, 0, 6, 10, 16, 10))

    # ---- the notice board: two posts, a boarded panel with notices pinned to it, a small tiled roof
    board = [[[sq(0, 1.2, 1.5, STO, x, 8.8), B((x - 0.8, 1.2, 8), (x + 0.8, 27.4, 9.6), OV)] for x in (1.8, 14.2)],
             B((2.6, 9, 8.4), (13.4, 23, 9.2), PH), B((2.2, 8.2, 8.2), (13.8, 9, 9.4), OH), B((2.2, 23, 8.2), (13.8, 23.8, 9.4), OH),
             F.box((0, 8, 8.35), (16, 16, 8.35), "street_notices", faces=("north",), uv={"north": (0, 8, 16, 16)}),
             F.box((0, 16, 8.35), (16, 24, 8.35), "street_notices", faces=("north",), uv={"north": (0, 0, 16, 8)}),
             B((0, 28.6, 4), (16, 29.5, 8.8), {"*": OH, "up": TILE}, rot=("x", -22.5, (8, 29.5, 8.8))), B((0, 28.6, 8.8), (16, 29.5, 13.6), {"*": OH, "up": TILE}, rot=("x", 22.5, (8, 29.5, 8.8))),
             B((0, 29.3, 8.2), (16, 30.1, 9.4), TILE), B((1, 26.6, 8.1), (15, 27.6, 9.5), OH)]
    block("notice_board", "Notice Board", tall(board), shape=(1, 0, 7.5, 15, 16, 10))

    # ---- crates: one; two stacked; one with sacks against it; one open, apples in straw, its lid leaning
    def crate(x0, y0, z0, s, h=None, lid=True, brace=True):
        h = h or s
        x1, y1, z1 = x0 + s, y0 + h, z0 + s
        els = [B((x0 + 0.4, y0 + 0.2, z0 + 0.4), (x1 - 0.4, y1 - 0.4, z1 - 0.4), PH),
               [B((x, y0, z), (x + 1, y1, z + 1), OV) for x in (x0, x1 - 1) for z in (z0, z1 - 1)],
               [[B((x0 + 1, y, z0 + 0.1), (x1 - 1, y + 1, z0 + 0.6), OH), B((x0 + 1, y, z1 - 0.6), (x1 - 1, y + 1, z1 - 0.1), OH),
                 B((x0 + 0.1, y, z0 + 1), (x0 + 0.6, y + 1, z1 - 1), OH), B((x1 - 0.6, y, z0 + 1), (x1 - 0.1, y + 1, z1 - 1), OH)] for y in (y0, y1 - 1)]]
        if lid:
            els.append(B((x0 + 0.5, y1 - 0.4, z0 + 0.5), (x1 - 0.5, y1 - 0.1, z1 - 0.5), PH))
        if brace and h == s:
            c = (x0 + s / 2, y0 + h / 2)
            els += [B((c[0] - 0.4, c[1] - s * 0.58, z0 + 0.1), (c[0] + 0.4, c[1] + s * 0.58, z0 + 0.4), OH, rot=("z", 45, (c[0], c[1], z0 + 0.25))),
                    B((x1 - 0.4, c[1] - s * 0.58, z0 + s / 2 - 0.4), (x1 - 0.1, c[1] + s * 0.58, z0 + s / 2 + 0.4), OH, rot=("x", 45, (x1 - 0.25, c[1], z0 + s / 2)))]
        return els

    def sack(cx, cz, y0=0, w=5.0, h=7.5, d=4.0, tie=6):
        """A full sack standing, its neck tied."""
        return [B((cx - w / 2, y0, cz - d / 2), (cx + w / 2, y0 + h * 0.68, cz + d / 2), SACK),
                B((cx - w / 2 + 0.5, y0 + h * 0.68, cz - d / 2 + 0.4), (cx + w / 2 - 0.5, y0 + h * 0.88, cz + d / 2 - 0.4), SACK),
                B((cx - 0.8, y0 + h * 0.88, cz - 0.7), (cx + 0.8, y0 + h + 0.2, cz + 0.7), SACK), B((cx - 1.3, y0 + h + 0.2, cz - 0.4), (cx + 1.3, y0 + h + 0.8, cz + 0.4), SACK),
                B((cx - 0.9, y0 + h * 0.9, cz - 0.8), (cx + 0.9, y0 + h * 0.9 + 0.4, cz + 0.8), ROPE)]

    def lying(x0, y0, z0, x1, z1, h=2.8, along="x"):
        """A full sack lying, its tied end to the east (or south)."""
        els = [B((x0, y0, z0), (x1, y0 + h * 0.7, z1), SACK), B((x0 + 0.6, y0 + h * 0.7, z0 + 0.5), (x1 - 0.6, y0 + h, z1 - 0.5), SACK)]
        if along == "x":
            m = (z0 + z1) / 2
            els += [B((x1, y0 + 0.5, m - 0.8), (x1 + 0.9, y0 + 1.9, m + 0.8), SACK), B((x1 - 0.1, y0 + 0.3, m - 1), (x1 + 0.3, y0 + 2.1, m + 1), ROPE)]
        else:
            m = (x0 + x1) / 2
            els += [B((m - 0.8, y0 + 0.5, z1), (m + 0.8, y0 + 1.9, z1 + 0.9), SACK), B((m - 1, y0 + 0.3, z1 - 0.1), (m + 1, y0 + 2.1, z1 + 0.3), ROPE)]
        return els
    lid = ("z", -22.5, (13.4, 0, 8))
    crates = [crate(3, 0, 3, 10),
              crate(2.4, 0, 2.6, 11) + turn(crate(4.2, 11, 4.4, 7.6, brace=False), "y", 22.5, (8, 11, 8.2)),
              crate(1.6, 0, 5.4, 9) + sack(12.6, 6.4, 0, 4.6, 7.2) + lying(8.4, 0, 1.4, 14.2, 4.8, along="z")[:2] + sack(4.4, 2.8, 0, 4.4, 6),
              crate(2, 0, 3, 10, 9, lid=False, brace=False) + [B((3, 8.6, 4), (11, 9, 12), HAY), [bit((x, 9, z), (x + 1.7, 10.4 + (x + z) % 0.5, z + 1.7), 3) for x, z in ((3.4, 4.3), (5.7, 4.6), (8.2, 4.2), (4.2, 6.8), (6.6, 7), (8.8, 6.6), (3.5, 9.4), (5.9, 9.6), (8.4, 9.2))],
                                                               bit((6.2, 10.9, 6.2), (7.7, 12, 7.7), 3), bit((4.6, 10.9, 8.6), (6, 11.9, 10), 4),
                                                               B((13.4, 0, 3.5), (13.9, 9.4, 12.5), PH, rot=lid), B((13.2, 1, 3.5), (13.4, 2, 12.5), OH, rot=lid), B((13.2, 7, 3.5), (13.4, 8, 12.5), OH, rot=lid)]]
    block("crates", "Crates", crates, shape=(2, 0, 2, 14, 11, 14))

    # ---- barrels: one upright; two; one lying on chocks; three stacked
    def barrel(cx, cz, y0, h, r, top=None):
        els = [rnd(y0, y0 + h * 0.14, r * 0.88, ST, cx, cz), rnd(y0 + h * 0.14, y0 + h * 0.86, r, ST, cx, cz), rnd(y0 + h * 0.86, y0 + h, r * 0.88, ST, cx, cz),
               rnd(y0 + h * 0.2, y0 + h * 0.2 + 0.8, r + 0.2, IR, cx, cz), rnd(y0 + h * 0.72, y0 + h * 0.72 + 0.8, r + 0.2, IR, cx, cz)]
        if top:
            els += [sq(y0 + h, y0 + h + 0.03, r * 0.6, top, cx, cz, faces=("up",)), sq(y0 + h, y0 + h + 0.03, r * 0.6, top, cx, cz, faces=("up",), rot=("y", 45, (cx, y0 + h, cz)))]
        else:
            els.append(bit((cx - 0.5, y0 + h, cz - r * 0.4), (cx + 0.5, y0 + h + 0.4, cz - r * 0.4 + 1), 14))        # the bung
        return els

    def keg(x0, x1, cy, cz, r):
        """A barrel lying along x."""
        n, a, els = x1 - x0, r * 0.82, []
        for p0, p1, k, mat in ((0, 0.14, 0.88, STH), (0.14, 0.86, 1, STH), (0.86, 1, 0.88, STH), (0.2, 0.2 + 0.8 / n, 1.04, IR), (0.72, 0.72 + 0.8 / n, 1.04, IR)):
            for rot in (None, ("x", 45, (8, cy, cz))):
                els.append(B((x0 + n * p0, cy - a * k, cz - a * k), (x0 + n * p1, cy + a * k, cz + a * k), mat, rot=rot))
        return els + [bit((x0 + n / 2 - 0.5, cy + a, cz - 0.5), (x0 + n / 2 + 0.5, cy + a + 0.4, cz + 0.5), 14)]
    barrels = [barrel(8, 8, 0, 13, 5.2),
               barrel(5, 5.6, 0, 12.5, 4.3) + barrel(11.2, 10.6, 0, 11, 4.2),
               keg(2, 14, 5.6, 8, 5) + [B((3, 0, z), (5, 1.6, z + 2), OH) for z in (2.6, 11.4)] + [B((11, 0, z), (13, 1.6, z + 2), OH) for z in (2.6, 11.4)]
               + [B((2.6, 0, 4), (5.4, 0.8, 12), OH), B((10.6, 0, 4), (13.4, 0.8, 12), OH)],
               barrel(4.6, 5, 0, 11, 4) + barrel(11.4, 5.4, 0, 11, 4) + barrel(8, 11.4, 0, 11, 4) + barrel(8, 7.2, 11, 9, 3.4)]
    block("barrels", "Barrels", barrels, shape=(1, 0, 1, 15, 13, 15))

    # ---- sacks: a pile lying; standing and leaning; one open, grain in it and a scoop
    sacks = [lying(1.4, 0, 2, 9.4, 6.6) + lying(1.8, 0, 7.4, 9.8, 12.4) + lying(10.6, 0, 3, 14.6, 12, along="z") + lying(2.6, 2.8, 4.4, 10, 9.6) + lying(4.6, 5.6, 5, 10.6, 9.2, 2.4),
             sack(4.6, 10.4, 0, 5.4, 8.4, 4.4) + sack(10.8, 9.6, 0, 5, 7.6) + lying(2, 0, 2, 9.6, 6.4) + turn(sack(11.6, 4.6, 0, 4.4, 6.6), "x", 22.5, (11.6, 0, 6.6)),
             sack(4.4, 10.6, 0, 5.2, 8) + lying(1.6, 0, 2, 7.4, 6.6, along="x")
             + [B((8.6, 0, 4.6), (14.2, 5.4, 10.2), SACK), ring(5.4, 6.6, 3, 0.5, SACK, 11.4, 7.4), bit((8.9, 5.4, 4.9), (13.9, 5.9, 9.9), 12),
                bit((10, 5.9, 6), (12.6, 6.4, 8.6), 12), B((10.6, 5.9, 6.6), (12.4, 7.2, 8.2), PH, rot=("z", 22.5, (11.5, 6, 7.4))), B((11.2, 7, 7.1), (11.8, 10.2, 7.7), PH, rot=("z", 22.5, (11.5, 6, 7.4)))]]
    block("sacks", "Sacks", sacks, shape=(1, 0, 1, 15, 8, 15))

    # ---- the planter: a half barrel of earth, planted red, yellow, blue and white, or with a clipped shrub
    tub = [rnd(0, 1, 5, ST), rnd(1, 7, 5.8, ST), rnd(1.6, 2.4, 6, IR), rnd(5.2, 6, 6, IR), sq(7, 7.03, 4.2, "street_earth", faces=("up",)),
           sq(7, 7.03, 4.2, "street_earth", faces=("up",), rot=("y", 45, (8, 7, 8)))]

    def bed(mat):
        return [F.cross((8 + dx, 7, 8 + dz), 9, 9, mat) for dx, dz in ((-2.2, -1.6), (2.2, -1.2), (-1.4, 2.2), (2, 2.4), (0, 0))] + \
               [sq(7, 8.2, 3.6, "street_leaves"), sq(7, 8.6, 2.6, "street_leaves", rot=("y", 45, (8, 7, 8)))]
    shrub = [B((7.5, 7, 7.5), (8.5, 9.4, 8.5), OV)] + [e for y0, y1, r in ((9, 10.2, 2.6), (10.2, 12, 4), (12, 15, 4.6), (15, 16.8, 4), (16.8, 18, 2.6))
                                                      for e in [sq(y0, y1, r, "street_leaves"), sq(y0, y1, r * 0.86, "street_leaves", rot=("y", 45, (8, y0, 8)))]]
    block("planter", "Planter", [tub + bed("street_flowers_red"), tub + bed("street_flowers_yellow"), tub + bed("street_flowers_blue"), tub + shrub], shape=(2, 0, 2, 14, 8, 14))

    # ---- the hand cart, two cells long (west: the shafts and prop; east: the bed and wheels, loaded with hay or sacks),
    # and a wheelbarrow in one cell
    def wheel(cx, cy, z0, z1, r, mat=OH):
        a, t, zm = r * 0.42, 0.9, (z0 + z1) / 2
        rim = [B((cx - a, cy - r, z0), (cx + a, cy - r + t, z1), mat), B((cx - a, cy + r - t, z0), (cx + a, cy + r, z1), mat)]
        spoke = B((cx - r + t, cy - 0.35, z0 + 0.15), (cx + r - t, cy + 0.35, z1 - 0.15), PH)
        return [rim, B((cx - r, cy - a, z0), (cx - r + t, cy + a, z1), mat), B((cx + r - t, cy - a, z0), (cx + r, cy + a, z1), mat),
                [B(e["from"], e["to"], mat, rot=("z", ang, (cx, cy, zm))) for e in rim for ang in (45, -45)],
                spoke, B((cx - 0.35, cy - r + t, z0 + 0.15), (cx + 0.35, cy + r - t, z1 - 0.15), PH),
                [B(spoke["from"], spoke["to"], PH, rot=("z", ang, (cx, cy, zm))) for ang in (45, -45)],
                B((cx - 1, cy - 1, z0 - 0.3), (cx + 1, cy + 1, z1 + 0.3), IR)]

    def cart(load):
        els = [B((12, 7, 3.4), (31, 8, 12.6), PH), [B((12, y, z), (31, y + 1.2, z + 0.6), OH) for z in (3.4, 12) for y in (8.6, 10.6)],
               [B((x, 8, z), (x + 0.8, 12.4, z + 0.8), OV) for z in (3.3, 11.9) for x in (12, 18.2, 24.4, 30.2)],
               B((30.4, 8, 4.2), (31, 11.8, 11.8), PH), B((12, 8, 4.2), (12.6, 10.4, 11.8), PH),
               B((1, 7.2, 3.5), (13, 8.2, 4.5), OH), B((1, 7.2, 11.5), (13, 8.2, 12.5), OH), B((1.6, 7.4, 4.5), (2.4, 8, 11.5), PH),                     # the shafts and their bar
               B((10.6, 0, 3.6), (11.4, 7.2, 4.4), OV), B((10.6, 0, 11.6), (11.4, 7.2, 12.4), OV), B((10.7, 3, 4.4), (11.3, 3.8, 11.6), OH),            # the prop
               B((21.5, 5.6, 1.4), (22.5, 6.4, 14.6), IR), wheel(22, 6, 1.6, 2.6, 6), wheel(22, 6, 13.4, 14.4, 6)]
        if load == "hay":
            els += [B((13, 8, 4.2), (30, 13, 11.8), {"*": HAY, "west": HAYE, "east": HAYE}), B((14.5, 13, 5), (28.5, 15, 11), HAY), B((17, 15, 5.8), (26, 16.2, 10.2), HAY),
                    B((12.2, 9, 5), (13, 9.4, 8), HAY), B((20, 13, 4), (24, 13.4, 5), HAY), B((27, 12, 11.8), (30, 12.4, 12.5), HAY),
                    B((20.6, 8, 3), (21.2, 16.4, 3.4), ROPE), B((20.6, 16.2, 3), (21.2, 16.5, 13), ROPE), B((20.6, 8, 12.6), (21.2, 16.4, 13), ROPE)]
        else:
            els += [lying(13.4, 8, 4.4, 20.6, 11.6, 3), lying(21.6, 8, 4.4, 28.8, 8, 3), lying(21.8, 8, 8.2, 29, 11.6, 3), lying(15, 11, 5, 22.6, 11, 3), lying(23.4, 11, 5.4, 29, 10.4, 2.6)]
        return els
    barrow = [wheel(12.6, 3.4, 7.4, 8.6, 3.4), B((12, 3, 6.4), (13.2, 3.8, 9.6), IR),
              B((0.4, 5.4, 4.4), (13.6, 6.4, 5.4), OH), B((0.4, 5.4, 10.6), (13.6, 6.4, 11.6), OH),                            # the handles, on to the wheel
              B((3, 0, 4.5), (3.9, 5.4, 5.3), OV), B((3, 0, 10.7), (3.9, 5.4, 11.5), OV), B((3.1, 2, 5.3), (3.8, 2.7, 10.7), OH),
              B((2.6, 6.4, 4), (11, 7.2, 12), PH), B((2.6, 7.2, 4), (11, 10.4, 4.7), PH), B((2.6, 7.2, 11.3), (11, 10.4, 12), PH),
              B((2.6, 7.2, 4.7), (3.3, 10.4, 11.3), PH), B((10.3, 7.2, 4.7), (11, 11.6, 11.3), PH),
              [B((x, 7.2, z), (x + 0.5, 10.8, z + 0.5), OV) for x in (2.4, 10.7) for z in (3.8, 11.7)], B((3.3, 7.2, 4.7), (10.3, 7.6, 11.3), HAY)]
    west, east = split(cart("hay"), 0)
    block("handcart", "Hand Cart", [barrow, west, east, split(cart("sacks"), 0)[1]], shape=(0, 0, 3.4, 16, 12, 12.6))

    # ---- the woodpile: split firewood stacked under a lean-to of boards and tiles
    def pile(left, right):
        x0, x1 = (1.8 if left else 0), (14.2 if right else 16)
        wood = {"*": "street_bark", "north": "street_logs", "south": "street_logs"}
        slope = ("x", -22.5, (8, 15, 15))
        els = [B((x0, 0, 4), (x1, 8, 12.6), wood), B((x0 + 0.5 if left else 0, 8, 7), (x1 - 0.5 if right else 16, 10.4, 12.6), wood),
               [B((x, y, 3.4), (x + 2, y + 2, 4), {"*": "street_bark", "north": "street_logs"}, uv={"north": (u, 0, u + 4, 4)}) for x, y, u in ((3, 1, 0), (7.5, 5, 8), (11, 2, 4), (5, 6, 12), (12, 5, 0)) if x0 <= x and x + 2 <= x1],
               B((0, 14.2, -0.4), (16, 15, 15), {"*": OH, "up": TILE}, rot=slope), B((0, 13.6, 2.6), (16, 14.2, 3.6), OH, rot=slope), B((0, 13.6, 13.4), (16, 14.2, 14.4), OH, rot=slope)]
        for at, on in ((0.3, left), (14.3, right)):
            if on:
                els += [B((at, 0, 2.6), (at + 1.4, 8.8, 4), OV), B((at, 0, 13), (at + 1.4, 13.6, 14.4), OV), B((at + 0.3, 5, 4), (at + 1.1, 6, 13), OH)]
        return els
    block("woodpile", "Woodpile", [pile(True, True), pile(True, False), pile(False, False), pile(False, True)], shape=(0, 0, 2.6, 16, 14, 14.4))

    # ---- the stall counter: a boarded counter, its wares laid out: bread, fruit and greens, cloth, pots
    def tray(x0, z0, x1, z1, fill, h=1.4):
        return [B((x0, 13.5, z0), (x1, 13.9, z1), PH), B((x0, 13.9, z0), (x1, 13.5 + h, z0 + 0.4), PH), B((x0, 13.9, z1 - 0.4), (x1, 13.5 + h, z1), PH),
                B((x0, 13.9, z0 + 0.4), (x0 + 0.4, 13.5 + h, z1 - 0.4), PH), B((x1 - 0.4, 13.9, z0 + 0.4), (x1, 13.5 + h, z1 - 0.4), PH),
                [bit((x, 13.9, z), (x + 1.5, 15.2 + (x * 3 + z) % 0.6, z + 1.5), fill[(int(x * 2) + int(z)) % len(fill)])
                 for x in [x0 + 0.5 + 1.6 * i for i in range(int((x1 - x0 - 0.8) / 1.6))] for z in [z0 + 0.5 + 1.6 * j for j in range(int((z1 - z0 - 0.8) / 1.6))]]]

    def pot(cx, cz, r, h, i=6):
        return [rnd(13.5, 13.5 + h * 0.2, r * 0.7, BT, cx, cz, uv=pat(i)), rnd(13.5 + h * 0.2, 13.5 + h * 0.75, r, BT, cx, cz, uv=pat(i)),
                rnd(13.5 + h * 0.75, 13.5 + h, r * 0.6, BT, cx, cz, uv=pat(i)), sq(13.5 + h, 13.5 + h + 0.03, r * 0.3, "soot", cx, cz, faces=("up",))]

    def bolt(x0, z0, i, n=8.0, y=13.5):
        return [bit((x0, y, z0), (x0 + n, y + 2, z0 + 2), i), B((x0 - 0.4, y + 0.6, z0 + 0.6), (x0 + n + 0.4, y + 1.4, z0 + 1.4), PH)]
    wares = [
        [bit((x, 13.5, z), (x + w, 15.3, z + d), 0) for x, z, w, d in ((1.6, 3, 4.6, 2.6), (1.4, 6.2, 4.4, 2.6), (6.8, 3.4, 2.8, 2.8), (2, 9.4, 4.8, 2.4))]
        + [bit((x + 0.5, 15.3, z + 0.4), (x + w - 0.5, 15.9, z + d - 0.4), 1) for x, z, w, d in ((1.6, 3, 4.6, 2.6), (1.4, 6.2, 4.4, 2.6), (6.8, 3.4, 2.8, 2.8), (2, 9.4, 4.8, 2.4))]
        + [rnd(13.5, 16, 2.6, "street_stave", 11.6, 9.4), [bit((x, 15, z), (x + 1.2, 19.4, z + 1.2), 0, rot=("z", a, (x + 0.6, 15, z + 0.6))) for x, z, a in ((10.2, 8.4, 22.5), (11.6, 9.6, -22.5), (10.6, 10.2, 0))],
           bit((10.6, 13.5, 3.2), (14, 15.4, 6), 2), bit((7.4, 13.5, 7.4), (9, 14.5, 9), 1)],
        tray(1.2, 3, 7.6, 8, (3, 3, 15)) + tray(8.4, 3, 14.8, 8, (4, 5, 4)) + tray(1.2, 8.6, 7.6, 12.8, (5, 12)) + [bit((9.4, 13.5, 9), (13.4, 16.4, 12.4), 5), bit((10.8, 16.4, 10.2), (12, 17.2, 11.4), 4)],
        bolt(1.4, 3, 8) + bolt(1.4, 5.4, 9) + bolt(1.4, 7.8, 10) + bolt(2.4, 4.2, 11, 6, 15.5) + bolt(2.6, 6.6, 8, 6, 15.5)
        + [bit((10.6, 13.5 + 0.7 * k, 3.4), (14.6, 14.2 + 0.7 * k, 7.4), (9, 10, 8, 11, 13)[k]) for k in range(5)] + [bit((10.4, 13.5, 9), (14.8, 13.8, 13), 13), bit((3, 13.5, 10.6), (8, 14.6, 12.6), 10)],
        pot(3.6, 5, 2.2, 5, 6) + pot(8.2, 4.6, 1.6, 3.4, 7) + pot(12.4, 5.4, 2, 4.4, 6) + pot(4.4, 10.4, 1.7, 2.4, 7) + pot(8.6, 10, 2.3, 3, 6) + pot(12.6, 10.8, 1.5, 3.6, 7)
        + [B((14.3, 16, 5.1), (14.9, 17.4, 5.7), BT, uv=pat(6)), B((14.3, 14.6, 5.1), (14.9, 15.2, 5.7), BT, uv=pat(6))]]
    counter = [B((0, 12, 2), (16, 13.5, 14), OH), B((0.6, 0, 3), (15.4, 12, 3.8), PV), B((0.6, 10, 2.7), (15.4, 11, 3), OH), B((0.6, 1, 2.7), (15.4, 2, 3), OH),
               [B((x, 0, z), (x + 1.4, 12, z + 1.4), OV) for x in (0.4, 14.2) for z in (2.6, 12.2)], B((0.8, 5, 4), (1.4, 6, 12.2), OH), B((14.6, 5, 4), (15.2, 6, 12.2), OH),
               B((1.8, 5.4, 4.4), (14.2, 6.2, 12.4), PH)]
    block("stall_counter", "Stall Counter", [counter + w for w in wares], shape=(0, 0, 2, 16, 13.5, 14))

    # ---- the stall awning: red and cream cloth sloping to the street over the counter, poles at the ends of the run
    def awning(left, right):
        up = 12  # the cloth high enough that the keeper standing behind the counter (hat and all) fits under it
        slope = ("x", -22.5, (8, 14.6 + up, 16))
        cloth = {"*": "street_awning"}
        els = [B((0, 14.3 + up, -1), (16, 14.6 + up, 16), cloth, rot=slope),
               F.box((0, 11.9 + up, -0.9), (16, 14.9 + up, -0.9), "street_valance", faces=NS, uv={f: (0, 0, 16, 3) for f in NS}, rot=slope),
               B((0, 13.6 + up, -0.6), (16, 14.3 + up, 0.2), OH, rot=slope), B((0, 13.6 + up, 14.8), (16, 14.3 + up, 15.6), OH, rot=slope)]
        for at, on in ((0.3, left), (14.9, right)):
            if on:
                els += [B((at, 0, 1.2), (at + 0.8, 8 + up, 2), OV), B((at, 0, 14.6), (at + 0.8, 14 + up, 15.4), OV),
                        B((at, 13.6 + up, 0), (at + 0.8, 14.3 + up, 15.6), OH, rot=slope), B((at - 0.1, 7.2 + up, 1.1), (at + 0.9, 7.8 + up, 2.1), IR)]
        return els
    block("stall_awning", "Stall Awning", [awning(True, True), awning(True, False), awning(False, False), awning(False, True)], shape=(0, 7, 0, 16, 16, 16), collide=False)

    # ---- the bollard: a short stone post with an iron ring; in a run, a chain swung from each to the next
    def bollard(west, east):
        els = [sq(0, 1.4, 3.2, STO), rnd(1.4, 9.6, 2.5, STO), sq(9.6, 10.4, 1.9, STO), rnd(10.4, 12.8, 2.7, STO), sq(12.8, 13.6, 1.7, STO), sq(4, 4.8, 2.3, IR),
               hoop(8, 6.8, 5.2, 5.6, 1.3), B((7.7, 7.8, 5.3), (8.3, 8.4, 6), IR)]
        chain = [[B((a, y, 7.7), (a + 1.3, y + 0.6, 8.3), IR) if i % 2 else B((a, y - 0.2, 7.85), (a + 1.3, y + 0.8, 8.15), IR)]
                 for i, (a, y) in enumerate(((10.2, 9.3), (11.2, 8.7), (12.2, 8.2), (13.2, 7.8), (14.2, 7.5), (15.1, 7.4)))]
        chain.append(B((9.6, 8.9, 7.6), (10.4, 10, 8.4), IR))
        return els + (chain if east else []) + (mirror(chain) if west else [])
    block("bollard", "Bollard", [bollard(False, False), bollard(False, True), bollard(True, True), bollard(True, False)], shape=(5.5, 0, 5.5, 10.5, 13.6, 10.5))

    # ---- the cellar hatch: two slanted oak leaves between stone cheeks, against the house wall
    slant = ("x", -22.5, (8, 8.4, 16))
    hatch = [B((0, 0, 2.6), (16, 2.6, 4.2), STO),
             [[B((x, 0, 4.2), (x + 1.6, 4.4, 8), ASHL), B((x, 0, 8), (x + 1.6, 6, 12), ASHL), B((x, 0, 12), (x + 1.6, 7.8, 16), ASHL)] for x in (0, 14.4)],
             B((1.6, 7.4, 3), (7.9, 8.4, 16), {"*": OH, "up": PV, "down": PV}, rot=slant), B((8.1, 7.4, 3), (14.4, 8.4, 16), {"*": OH, "up": PV, "down": PV}, rot=slant),
             [[B((x0, 8.4, z), (x1, 8.6, z + 0.9), IR, rot=slant) for z in (5, 12.4)] for x0, x1 in ((1.6, 6), (10, 14.4))],
             [B((x, 8.4, 8), (x + 0.5, 9, 10.2), IR, rot=slant) for x in (6.6, 8.9)],
             B((1.6, 0, 15), (14.4, 8, 16), "soot")]
    block("cellar_hatch", "Cellar Hatch", [hatch], shape=(0, 0, 2.6, 16, 8, 16))

    # ---- the gutter barrel: a rain barrel on a slab, a boarded downspout coming down the wall into it
    gutter = [B((2.4, 0, 3.6), (13.6, 1, 14.8), STO), barrel(8, 9.2, 1, 12.5, 5, top=WATER),
              B((7, 19, 14), (9, 32, 16), PV), B((6.8, 23, 13.8), (9.2, 24, 16), IR), B((6.8, 30, 13.8), (9.2, 31, 16), IR),
              B((7, 14.4, 14), (9, 20.4, 16), PV, rot=("x", 45, (8, 19.4, 15))), B((7.1, 14.2, 10.6), (8.9, 15.6, 12.4), PV),
              bit((7.7, 13.6, 11.2), (8.3, 14.4, 11.8), 7)]
    block("gutter_barrel", "Gutter Barrel", tall(gutter), shape=(2.5, 0, 4, 13.5, 16, 16))
