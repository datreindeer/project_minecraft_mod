"""The Archery Guild's furniture: a hunting lodge's butts and benches, racks and perches, its banner, trophies and lamps.
Oak and dark timber, forest-green cloth, bronze, tan leather, straw, pale ash and red yew, grey goose feathers with a
green or red cock feather: nothing of the castle's walnut, blue and gold or the Magic Guild's stone, violet and silver.
Everything faces north (front to z = 0, the wall of a wall piece behind z = 16); left is west (x = 0). The textures are
this file's own (``arch_``).

A piece two cells high is drawn whole (y to 32) and cut into lower (part 0) and upper (part 1) by ``tall``; a run
east-west has part 0 single, 1 west end, 2 middle, 3 east end."""
import math
import random

from PIL import Image, ImageDraw

from castle_furniture_arcane import _cloth, _halves, _metal, _patches, _tex
from castle_furniture_hall import flat, mirror
from castle_furniture_keep import split

NS, WE, UD = ("north", "south"), ("west", "east"), ("down", "up")
SIDES = NS + WE
OAK, OAK_D, OAK_L = (150, 110, 64), (104, 74, 42), (182, 140, 88)
TIM, TIM_D, TIM_L = (76, 56, 42), (46, 33, 26), (106, 82, 62)
ASH, ASH_D, ASH_L = (216, 192, 142), (170, 144, 98), (238, 220, 176)
YEW, YEW_D, YEW_L = (168, 96, 52), (116, 60, 32), (214, 164, 104)
GREEN, GREEN_D, GREEN_L = (44, 94, 56), (26, 62, 38), (78, 134, 84)
BRONZE, BRONZE_D, BRONZE_L = (178, 122, 60), (108, 68, 34), (236, 190, 114)
TAN, TAN_D, TAN_L = (178, 130, 80), (128, 86, 50), (208, 164, 110)
WHITE, GOLD = (232, 228, 212), (236, 196, 88)

# the patches of arch_bits: 0 grey feather 1 green 2 red 3 white / 4 steel 5 glue 6 bowstring 7 beeswax /
# 8 horn 9 bone 10 dark leather 11 black / 12 talon yellow 13 eye amber 14 gold 15 dark iron
BITS = [(168, 170, 178), (52, 120, 66), (186, 48, 44), (236, 232, 220), (160, 166, 180), (196, 128, 40), (226, 214, 176), (232, 190, 70),
        (62, 50, 44), (226, 214, 186), (96, 62, 38), (24, 22, 26), (226, 180, 60), (240, 150, 30), (236, 196, 88), (70, 72, 82)]


# ---------------------------------------------------------------- textures

def _wood(base, dark, light, joint=0):
    """Timber, the grain along x: long streaks, a check here and there; ``joint``: a dark seam every so many rows."""
    def fn(x, y, r):
        g = math.sin(y * 2.3 + math.sin(x * 0.5) * 1.3) + math.sin(y * 0.85 + x * 0.17)
        c = light if g > 1.15 else dark if g < -1.25 else base
        if y in (3, 10) and (x * 3 + y) % 13 < 4:
            c = tuple(v * 0.72 for v in dark)
        if joint and y % joint == joint - 1:
            c = tuple(v * 0.6 for v in dark)
        return c
    return fn


def _leather(x, y, r):
    g = math.sin(x * 0.8 + y * 0.5) + math.sin(y * 1.1 - x * 0.35)
    c = TAN_L if g > 1.2 else TAN_D if g < -1.3 else TAN
    return (104, 68, 40) if (x * 5 + y * 9) % 29 == 0 else c


def _straw(x, y, r):
    """Bound straw, the stalks along x."""
    g = math.sin(y * 2.6 + math.sin(x * 0.35 + y) * 0.8)
    c = (234, 206, 118) if g > 0.6 else (166, 130, 58) if g < -0.75 else (206, 172, 86)
    k = r.random()
    return (246, 228, 152) if k < 0.07 else (132, 100, 42) if k < 0.13 else c


def _straw_end(x, y, r):
    """The cut ends of the stalks."""
    k = r.random()
    c = (236, 210, 124) if k < 0.3 else (160, 124, 54) if k < 0.5 else (204, 170, 84)
    return (112, 84, 36) if (x * 3 + y * 5) % 7 == 0 else c


def _coil(x, y, r):
    """The back of a straw butt: the rope of straw wound from its middle, stitched across."""
    d = math.hypot(x - 7.5, y - 7.5)
    c = (222, 192, 104) if int(d / 1.3) % 2 else (188, 152, 74)
    if d % 1.3 < 0.35:
        c = (140, 106, 46)
    a = math.degrees(math.atan2(y - 7.5, x - 7.5)) % 45
    return (120, 84, 44) if a < 6 and d > 1.5 and int(d) % 2 else c


def _target(x, y, r):
    """The face of the butt: white, black, blue, red and the gold, a seam of the coil showing between rings."""
    d = math.hypot(x - 7.5, y - 7.5)
    for rad, c in ((1.6, GOLD), (3.2, (192, 52, 44)), (4.8, (58, 106, 172)), (6.4, (46, 44, 50)), (7.7, WHITE)):
        if d < rad:
            k = -22 if rad - d < 0.45 else 12 if x + y < 13 and d > 1 else 0
            return tuple(v + k for v in c)
    return (206, 172, 86) if (x + y) % 2 else (166, 130, 58)


def _roundel(x, y, r):
    """A clout roundel painted on the straw (cut-out), worn thin: white, black, red, a gold pip; its middle at (7.5, 10)."""
    d = math.hypot(x - 7.5, y - 10)
    if d > 4.9 or (x * 7 + y * 3) % 17 == 0:
        return None
    return GOLD if d < 1.1 else (188, 50, 44) if d < 2.6 else (48, 46, 52) if d < 3.7 else WHITE


def _earth(x, y, r):
    k = r.random()
    c = (112, 84, 58) if k < 0.18 else (66, 48, 34) if k < 0.42 else (88, 64, 44)
    return (196, 164, 84) if (x * 5 + y * 11) % 31 == 0 else c            # a straw in the bank


def _turf(x, y, r):
    k = r.random()
    c = (112, 150, 70) if k < 0.2 else (56, 92, 44) if k < 0.45 else (80, 122, 56)
    return (150, 140, 84) if (x * 3 + y * 7) % 23 == 0 else c


def _rope(x, y, r):
    k = (x + y) % 3
    return (212, 188, 138) if k == 0 else (128, 100, 62) if k == 2 else (176, 150, 104)


def _string(x, y, r):
    """Bowstring wound on a spool."""
    return (240, 230, 196) if y % 2 == 0 and (x + y) % 5 else (186, 168, 124) if y % 2 else (214, 200, 160)


def _sheaf(x, y, r):
    """Arrow shafts lying side by side along x."""
    if y % 2:
        return (118, 94, 58)
    return ASH_L if (y // 2) % 2 else ASH if (x * 3 + y) % 7 else ASH_D


def _plumage(x, y, r):
    """A falcon's back: slate brown, barred, a pale edge to each feather."""
    k = (y + x // 2) % 4
    return (52, 44, 44) if k == 0 else (146, 130, 116) if k == 1 else (98, 84, 78) if (x + y) % 3 else (82, 70, 66)


def _breast(x, y, r):
    c = (234, 220, 188) if (x + y) % 3 else (216, 198, 160)
    return (84, 62, 50) if y % 3 == 0 and (x + y // 3) % 3 == 0 else c


def _antler(x, y, r):
    g = math.sin(y * 1.9 + x * 0.4) + math.sin(x * 2.3)
    c = (236, 224, 196) if g > 1.0 else (146, 124, 92) if g < -1.1 else (204, 186, 148)
    return (118, 96, 70) if (x * 7 + y * 5) % 23 == 0 else c


def _bone(x, y, r):
    g = math.sin(x * 0.7 + y * 0.9) + math.sin(y * 1.7 - x * 0.3)
    c = (244, 238, 220) if g > 1.1 else (192, 180, 152) if g < -1.2 else (226, 216, 190)
    return (160, 146, 118) if (x * 3 + y * 11) % 31 == 0 else c


def _lath(x, y, r):
    """A cage's wall (cut-out): a lath every fourth column, two woven withies round them."""
    if y % 8 in (0, 1):
        return (226, 198, 138) if (x // 2 + y) % 2 else (150, 118, 70)
    if x % 4 == 0:
        return (206, 176, 116) if y % 5 else (168, 136, 84)
    return None


def _wicker(x, y, r):
    k = (x // 2 + y // 2) % 2
    if k:
        return (224, 196, 136) if x % 2 == 0 else (188, 156, 98)
    return (168, 136, 84) if y % 2 == 0 else (126, 98, 58)


def _pane(x, y, r):
    """A lantern's side (cut-out): bronze cames in lozenges, a glint of horn, the flame seen between."""
    if (x + y) % 4 == 0 or (x - y) % 4 == 0:
        return BRONZE_D
    return (255, 216, 124) if (x * 3 + y * 5) % 7 == 0 else None


def _feathers(x, y, r):
    """Feathers sorted in trays, seen from above: rows 0-4 grey goose, 5-9 green, 10-15 red."""
    base = (BITS[0], BITS[1], BITS[2])[min(2, y // 5)]
    k = (x + y * 2) % 4
    if (x * 3 + y) % 9 == 0:
        return (58, 42, 32)
    if k == 0:
        return (240, 236, 224)                                   # the quill
    return tuple(v + 26 for v in base) if k == 1 else tuple(v - 22 for v in base) if k == 3 else base


def _hide(x, y, r):
    """A deer's hide laced into its frame (cut-out): the back dark, the flanks pale, thongs to the poles."""
    ax, ay = abs(x - 7.5), abs(y - 7.5)
    thong = (104, 68, 40)
    body = ax <= 4.5 and ay <= 5.5 and ax + ay <= 8.5
    leg = abs(ax - ay) <= 1 and 4 <= ax <= 6.5 and 4 <= ay <= 6.5
    neck = ax <= 1.5 and y in (1, 2)
    tail = ax <= 0.5 and y in (13, 14)
    if not (body or leg or neck or tail):
        if (ax == ay and ax >= 6.5) or (ay <= 5 and y in (5, 10) and ax >= 4.5) or (x in (4, 11) and ay >= 5.5) or (ax <= 0.5 and y in (0, 15)):
            return thong
        return None
    if ax <= 1 and body:
        return (104, 70, 44) if (x + y) % 3 else (86, 58, 36)
    if (x * 5 + y * 7) % 13 == 0 and ax > 1.5 and body:
        return (232, 214, 180)                                   # a fallow spot
    edge = leg or neck or ax > 3.5 or ay > 4.5
    c = (204, 170, 122) if edge else (158, 112, 68)
    return tuple(v - 16 for v in c) if (x * 3 + y) % 5 == 0 else c


def _pavise(x, y, r):
    """The pavise's face, the board at x 3..12: white with green chevrons, a bronze rim with rivets, the rib down it."""
    d = abs(x - 7.5)
    if x in (3, 12) or y in (0, 15):
        return BRONZE_L if (x + y) % 4 == 1 else BRONZE if (x + y) % 2 else BRONZE_D
    c = GREEN if ((y - int(d)) // 3) % 2 == 0 else WHITE
    k = 16 if x in (7, 8) else -14 if x > 8 else 0
    return tuple(v + k for v in c)


def _pennant(x, y, r):
    """A small pennant (cut-out), its hoist at x = 0, drawn in the top left 7 x 5."""
    if x > 6 or y > 4 or abs(y - 2) > 2.4 - x * 0.36:
        return None
    if x == 0:
        return BRONZE
    edge = abs(y - 2) + 1 > 2.4 - x * 0.36
    return GOLD if (x, y) == (2, 2) else GREEN_D if edge else GREEN if (x + y) % 2 else GREEN_L


def _fletch():
    """Fletchings, 5 x 6 each, the nock at the top: grey goose, green, red, white, barred, a short grey one."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    rows = ("..S..", "VVSVV", "VVSVV", "VVSVV", ".VSV.", "..B..")
    for i, col in enumerate((BITS[0], BITS[1], BITS[2], BITS[3], (150, 116, 80), BITS[0])):
        ox, oy = i % 3 * 5, i // 3 * 8
        for y, row in enumerate(rows):
            for x, k in enumerate(row):
                if k == ".":
                    continue
                c = ASH_D if k == "S" else (60, 100, 60) if k == "B" else col
                if k == "V":
                    c = tuple(v + (24 if x in (0, 4) else -18) + (-14 if y % 2 else 0) for v in c)
                    if i == 4 and y % 2:
                        c = (84, 60, 44)
                    if i == 5 and y == 1:
                        continue
                img.putpixel((ox + x, oy + y), tuple(max(0, min(255, v)) for v in c) + (255,))
    return img


def _shavings():
    """Curls of wood shaved off a stave, strewn (cut-out)."""
    rng = random.Random(733)
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    for _ in range(11):
        x, y = rng.randint(0, 13), rng.randint(0, 13)
        c = rng.choice((ASH_L, ASH, YEW_L, (246, 232, 196)))
        kind = rng.randint(0, 2)
        pts = [(x, y), (x + 1, y), (x + 2, y + 1)] if kind == 0 else [(x, y + 1), (x + 1, y), (x + 1, y + 2)] if kind == 1 else [(x, y), (x + 1, y + 1), (x + 2, y + 1), (x + 2, y)]
        d.point(pts, fill=c + (255,))
        d.point(pts[-1], fill=ASH_D + (255,))
    return img


def _banner():
    """The guild's hanging, 16 x 32, the cloth at x 2..13, y 4..28 and a fringe under it: forest green, a bronze border,
    a drawn bow and its arrow in gold, pointing up."""
    img = Image.new("RGBA", (16, 32), (0, 0, 0, 0))
    rng = random.Random(713)
    arc = [(3, 14), (3, 15), (4, 16), (4, 17), (5, 18), (6, 19), (7, 20), (8, 20), (9, 19), (10, 18), (11, 17), (11, 16), (12, 15), (12, 14)]
    under = {(x, y - 1) for x, y in arc if 4 <= x <= 11}
    string = {(3, 13), (4, 12), (5, 11), (6, 10), (9, 10), (10, 11), (11, 12), (12, 13)}
    head = {(x, 22) for x in range(5, 11)} | {(x, 23) for x in range(6, 10)} | {(7, 24), (8, 24), (7, 25), (8, 25)}
    vanes = {(6, 6), (6, 7), (6, 8), (9, 6), (9, 7), (9, 8)}
    dots = {(4, 26), (11, 26), (4, 6), (11, 6)}
    for y in range(1, 29):
        for x in range(2, 14):
            if y < 4:
                if y < 3 and x % 2:
                    continue
                c = BRONZE_D if y == 3 else BRONZE if y == 2 else BRONZE_L
            else:
                c = GREEN if (x + y) % 4 else (56, 110, 66)
                if x in (2, 13) or y in (4, 28):
                    c = BRONZE if (x + y) % 3 else BRONZE_L
                elif x in (3, 12) and y in (5, 27):
                    c = BRONZE_D
                elif (x, y) in head:
                    c = (255, 232, 150) if x <= 7 else GOLD
                elif x in (7, 8) and 6 <= y <= 21:
                    c = GOLD if x == 7 else (176, 128, 54)
                elif (x, y) in vanes:
                    c = (236, 232, 220)
                elif (x, y) in arc:
                    c = GOLD
                elif (x, y) in under:
                    c = (176, 128, 54)
                elif (x, y) in string:
                    c = (226, 214, 176)
                elif (x, y) in dots:
                    c = BRONZE_L
                elif y in (5, 27):
                    c = GREEN_D
            n = rng.randint(-4, 4)
            img.putpixel((x, 31 - y), tuple(max(0, min(255, v + n)) for v in c) + (255,))
    return _halves(img)


def _textures():
    oak, tim, ash, yew = _tex(_wood(OAK, OAK_D, OAK_L), 701), _tex(_wood(TIM, TIM_D, TIM_L), 702), _tex(_wood(ASH, ASH_D, ASH_L), 703, 3), _tex(_wood(YEW, YEW_D, YEW_L), 704)
    ban = _banner()
    fletch = _fletch()
    return {"arch_oak_h": oak, "arch_oak_v": oak.transpose(Image.ROTATE_90), "arch_timber_h": tim, "arch_timber_v": tim.transpose(Image.ROTATE_90),
            "arch_ash": ash.transpose(Image.ROTATE_90), "arch_ash_h": ash, "arch_yew": yew.transpose(Image.ROTATE_90), "arch_yew_h": yew,
            "arch_stave": _tex(_wood(OAK, OAK_D, OAK_L, joint=4), 705).transpose(Image.ROTATE_90),
            "arch_green": _tex(_cloth(GREEN, GREEN_D, GREEN_L), 706), "arch_bronze": _tex(_metal(BRONZE, BRONZE_D, BRONZE_L), 707, 3),
            "arch_leather": _tex(_leather, 708), "arch_straw": _tex(_straw, 709), "arch_straw_end": _tex(_straw_end, 710),
            "arch_coil": _tex(_coil, 711), "arch_target": _tex(_target, 712, 3), "arch_roundel": _tex(_roundel, 714, 4),
            "arch_earth": _tex(_earth, 715, 5), "arch_turf": _tex(_turf, 716, 5), "arch_rope": _tex(_rope, 717, 3), "arch_string": _tex(_string, 718, 2),
            "arch_sheaf": _tex(_sheaf, 719, 3), "arch_plumage": _tex(_plumage, 720, 3), "arch_breast": _tex(_breast, 721, 3),
            "arch_antler": _tex(_antler, 722, 3), "arch_bone": _tex(_bone, 723, 3), "arch_lath": _tex(_lath, 724, 3), "arch_wicker": _tex(_wicker, 725, 3),
            "arch_pane": _tex(_pane, 726, 2), "arch_feathers": _tex(_feathers, 727, 3), "arch_hide": _tex(_hide, 728, 4),
            "arch_pavise": _tex(_pavise, 729, 3), "arch_pennant": _tex(_pennant, 730, 3), "arch_bits": _patches(BITS),
            "arch_fletch": fletch, "arch_fletch_h": fletch.transpose(Image.TRANSPOSE), "arch_shavings": _shavings(),
            "arch_banner_lo": ban[0], "arch_banner_hi": ban[1]}


# ---------------------------------------------------------------- the pieces

def register(F):
    F.mats.update(_textures())
    OH, OV, TH, TV, AS, ASH_H, YW, YWH = ("arch_" + n for n in ("oak_h", "oak_v", "timber_h", "timber_v", "ash", "ash_h", "yew", "yew_h"))
    GR, BZ, LE, ST, SE, ROPE, BT, ANT = ("arch_" + n for n in ("green", "bronze", "leather", "straw", "straw_end", "rope", "bits", "antler"))

    def B(lo, hi, mat, **kw):
        """F.box; the material may be a dict face -> material ("*": the rest)."""
        m = mat if isinstance(mat, str) else mat["*"]
        el = F.box(lo, hi, m, **kw)
        if not isinstance(mat, str):
            for f, face in el["faces"].items():
                face["texture"] = "#" + mat.get(f, m)
        return el

    def block(bid, name, parts, **kw):
        F.block("castle_archery_" + bid, "Archery " + name, [flat(p) for p in parts], **kw)

    def tall(els):
        return split(els, 1)

    def pat(i):
        """The uv of patch i of arch_bits, on every face."""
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

    def candle(x, y, z, h=3.0, w=1.0):
        return [B((x - w / 2, y, z - w / 2), (x + w / 2, y + h, z + w / 2), "wax"),
                B((x - 0.1, y + h, z - 0.1), (x + 0.1, y + h + 0.4, z + 0.1), "soot"),
                F.cross((x, y + h + 0.2, z), 2.4, 3.2, "flame")]

    # ---- arrows. The fletchings are flat planes cut from arch_fletch (upright: the nock at the top) and arch_fletch_h
    # (lying: the nock at the left); kinds: 0 grey 1 green 2 red 3 white 4 barred.
    def fv(i):
        return (i % 3 * 5, i // 3 * 8, i % 3 * 5 + 5, i // 3 * 8 + 6)

    def fh(i):
        return (i // 3 * 8, i % 3 * 5, i // 3 * 8 + 6, i % 3 * 5 + 5)

    def fl(uv, u=False, v=False):
        u0, v0, u1, v1 = uv
        return (u1 if u else u0, v1 if v else v0, u0 if u else u1, v0 if v else v1)

    def fletch(p, axis, s, kinds=(0, 1), w=5.0, n=6.0):
        """Two crossed vanes from the nock at p, n along ``axis`` towards the head (s: +1 or -1); kinds: the colour of
        each plane, None to leave one out."""
        x, y, z = p
        h, out = w / 2, []
        i = "xyz".index(axis)
        a0, a1 = sorted((p[i], p[i] + s * n))

        def pl(lo, hi, mat, uv):
            out.append(F.box(lo, hi, mat, faces=tuple(uv), uv=uv, shade=False))
        k0, k1 = kinds
        if axis == "y":
            if k0 is not None:
                pl((x - h, a0, z), (x + h, a1, z), "arch_fletch", {f: fl(fv(k0), v=s > 0) for f in NS})
            if k1 is not None:
                pl((x, a0, z - h), (x, a1, z + h), "arch_fletch", {f: fl(fv(k1), v=s > 0) for f in WE})
        elif axis == "z":
            if k0 is not None:
                pl((x, y - h, a0), (x, y + h, a1), "arch_fletch_h", {"west": fl(fh(k0), u=s < 0), "east": fl(fh(k0), u=s > 0)})
            if k1 is not None:
                pl((x - h, y, a0), (x + h, y, a1), "arch_fletch", {"up": fl(fv(k1), v=s < 0), "down": fl(fv(k1), v=s > 0)})
        else:
            if k0 is not None:
                pl((a0, y - h, z), (a1, y + h, z), "arch_fletch_h", {"south": fl(fh(k0), u=s < 0), "north": fl(fh(k0), u=s > 0)})
            if k1 is not None:
                pl((a0, y, z - h), (a1, y, z + h), "arch_fletch_h", {f: fl(fh(k1), u=s < 0) for f in UD})
        return out

    def arrow(p, n, axis="y", s=-1, kind=1, head=True, w=5.0, f=6.0, kinds=None):
        """An arrow from its nock at p, n long along ``axis`` (s: which way its head points): an ash shaft, the
        fletching, a steel head (left off where it is buried)."""
        i = "xyz".index(axis)
        lo, hi = [v - 0.25 for v in p], [v + 0.25 for v in p]
        lo[i], hi[i] = sorted((p[i], p[i] + s * n))
        els = [B(lo, hi, AS if axis == "y" else ASH_H)]
        if head:
            lo, hi = [v - 0.45 for v in p], [v + 0.45 for v in p]
            lo[i], hi[i] = sorted((p[i] + s * n, p[i] + s * (n + 1.5)))
            els.append(bit(lo, hi, 4))
        q = list(p)
        q[i] += s * 0.4
        return els + fletch(q, axis, s, kinds or (0, kind), w, f)

    def sheaf(x0, y, z0, s=1, kind=1, n=10.0):
        """A sheaf of arrows lying along x from x0 (s = 1: their nocks at the west), tied about the middle."""
        x1 = x0 + n
        tail, tip = (x0, x1) if s > 0 else (x1, x0)
        a0, a1 = sorted((tail + s * 0.3, tail + s * 5.3))
        m = (x0 + x1) / 2
        els = [B((x0, y, z0), (x1, y + 1, z0 + 2.4), "arch_sheaf"), B((x0 + 0.4, y + 1, z0 + 0.6), (x1 - 0.4, y + 1.5, z0 + 1.8), "arch_sheaf"),
               B((m - 0.5, y, z0 - 0.12), (m + 0.5, y + 1.62, z0 + 2.52), GR), bit((m - 0.2, y + 1.62, z0 + 0.9), (m + 0.2, y + 1.9, z0 + 1.5), 14),
               bit(sorted((tip, tip + s * 1.3))[0:1] + [y + 0.1, z0 + 0.2], sorted((tip, tip + s * 1.3))[1:2] + [y + 0.8, z0 + 2.2], 4),
               bit(sorted((tip + s * 1.3, tip + s * 1.9))[0:1] + [y + 0.25, z0 + 0.5], sorted((tip + s * 1.3, tip + s * 1.9))[1:2] + [y + 0.65, z0 + 1.9], 4)]
        for k, dz in enumerate((0.35, 1.2, 2.05)):                # a vane standing over each of three shafts
            u0, v0, u1, v1 = fh(0 if k != 1 else kind)
            uv = (u0, v0, u1, v0 + 2.5)
            els.append(F.box((a0, y + 1.0, z0 + dz), (a1, y + 3.5, z0 + dz), "arch_fletch_h", faces=NS, shade=False,
                             uv={"south": fl(uv, u=s < 0), "north": fl(uv, u=s > 0)}))
        els.append(F.box((a0, y + 1.56, z0 - 0.9), (a1, y + 1.56, z0 + 3.3), "arch_fletch_h", faces=("up",), shade=False, uv={"up": fl(fh(kind), u=s < 0)}))
        return els

    def bird(cx, y, cz, hood=True):
        """A falcon sitting, its feet at y, looking north; hooded and jessed, or bare-headed."""
        body = {"*": "arch_plumage", "north": "arch_breast"}
        els = [bit((cx - 1.1, y, cz - 1.3), (cx - 0.4, y + 0.6, cz + 0.4), 12), bit((cx + 0.4, y, cz - 1.3), (cx + 1.1, y + 0.6, cz + 0.4), 12),
               B((cx - 1.6, y + 0.6, cz - 1.2), (cx + 1.6, y + 2.6, cz + 1.3), body),                                  # the thighs
               B((cx - 2, y + 2.6, cz - 1.7), (cx + 2, y + 7, cz + 1.5), body),                                        # the breast
               B((cx - 2.6, y + 1.6, cz - 1.1), (cx - 2, y + 6.8, cz + 2), "arch_plumage"), B((cx + 2, y + 1.6, cz - 1.1), (cx + 2.6, y + 6.8, cz + 2), "arch_plumage"),
               B((cx - 1.3, y - 2.6, cz + 1.3), (cx + 1.3, y + 3, cz + 2.1), "arch_plumage"),                          # the tail, down behind the perch
               bit((cx - 1.3, y - 2.6, cz + 1.25), (cx + 1.3, y - 2, cz + 2.15), 3),                                   # its pale tip
               bit((cx - 0.5, y + 7.7, cz - 2.3), (cx + 0.5, y + 8.6, cz - 1.5), 12), bit((cx - 0.3, y + 7.1, cz - 2.3), (cx + 0.3, y + 7.7, cz - 1.9), 8)]
        if hood:
            els += [B((cx - 1.6, y + 7, cz - 1.6), (cx + 1.6, y + 9.7, cz + 1.3), LE),                                 # the hood
                    bit((cx - 1.7, y + 7, cz - 1.7), (cx + 1.7, y + 7.6, cz + 1.4), 10),                               # its brace
                    B((cx - 1.72, y + 8.3, cz - 0.9), (cx + 1.72, y + 9, cz - 0.2), BZ),                               # a stud at each eye
                    bit((cx - 0.3, y + 9.7, cz - 0.4), (cx + 0.3, y + 10.9, cz + 0.2), 1), bit((cx - 0.3, y + 10.9, cz - 0.4), (cx + 0.3, y + 11.5, cz + 0.2), 2),   # the plume
                    B((cx - 1.35, y + 0.1, cz - 0.3), (cx - 0.85, y + 0.6, cz + 0.2), BZ), B((cx + 0.85, y + 0.1, cz - 0.3), (cx + 1.35, y + 0.6, cz + 0.2), BZ),    # bells
                    bit((cx - 0.9, y - 2.9, cz - 1.5), (cx - 0.6, y + 0.2, cz - 1.3), 10), bit((cx + 0.6, y - 2.9, cz - 1.5), (cx + 0.9, y + 0.2, cz - 1.3), 10),    # jesses
                    bit((cx - 0.9, y - 3.2, cz - 1.5), (cx + 0.9, y - 2.9, cz - 1.3), 10), B((cx - 0.3, y - 3.5, cz - 1.6), (cx + 0.3, y - 2.9, cz - 1.2), BZ)]      # the swivel
        else:
            els += [B((cx - 1.5, y + 7, cz - 1.6), (cx + 1.5, y + 9.5, cz + 1.2), "arch_plumage"),
                    bit((cx - 1.55, y + 9, cz - 1.65), (cx + 1.55, y + 9.6, cz + 1.25), 8),                            # the dark cap
                    bit((cx - 1.52, y + 8.2, cz - 1.62), (cx - 0.8, y + 8.9, cz - 0.9), 13), bit((cx + 0.8, y + 8.2, cz - 1.62), (cx + 1.52, y + 8.9, cz - 0.9), 13),
                    B((cx - 1.2, y + 7, cz - 1.66), (cx + 1.2, y + 7.6, cz - 1.6), "arch_breast", faces=("north",))]
        for e in els:                                             # drawn large, set down at four fifths
            e["from"] = [o + (v - o) * 0.8 for v, o in zip(e["from"], (cx, y, cz))]
            e["to"] = [o + (v - o) * 0.8 for v, o in zip(e["to"], (cx, y, cz))]
        return els

    # ---- the target: a round straw butt, its rings painted, lashed to a crossed stand with a strut behind
    def target(shot):
        cy, els = 19, []
        face = {"*": ST, "north": "arch_target", "south": "arch_coil"}
        for a, b, hw in ((0, 2.5, 8), (2.5, 4.25, 7.25), (4.25, 5.5, 6.25), (5.5, 6.5, 5.25), (6.5, 7.25, 4), (7.25, 8, 2.5)):
            for y0, y1 in (((cy - b, cy + b),) if a == 0 else ((cy + a, cy + b), (cy - b, cy - a))):
                uv = (8 - hw, 27 - y1, 8 + hw, 27 - y0)
                els.append(B((8 - hw, y0, 2.5), (8 + hw, y1, 7), face, uv={"north": uv, "south": uv}))
        els += [B((7.2, -1.4, 7), (8.8, 26, 8.5), TV, rot=("z", 22.5, (8, 17, 7.75))), B((7.2, -1.4, 8.5), (8.8, 26, 10), TV, rot=("z", -22.5, (8, 17, 9.25))),
                B((7.3, -1, 8.7), (8.7, 14.5, 10.1), TV, rot=("x", -22.5, (8, 14, 9.4))),                              # the strut
                B((6.3, 15.2, 6.95), (9.7, 18.8, 10.25), ROPE),                                                        # the lashing
                B((3.8, 10, 4.5), (12.2, 11, 7.6), OH), B((4.4, 9.2, 6.4), (5.4, 10, 7.4), TH), B((10.6, 9.2, 6.4), (11.6, 10, 7.4), TH),   # the shelf it rests on
                B((7.6, 26.6, 4.2), (8.4, 27.2, 7.6), ROPE), B((7.6, 25, 7), (8.4, 27.2, 7.4), ROPE)]                  # tied at the top
        if shot:
            els += [arrow((9.2, 20.3, -4.5), 7.5, "z", 1, 1, head=False, w=4, f=5), arrow((5.4, 22.6, -3.6), 6.6, "z", 1, 2, head=False, w=4, f=5),
                    turn(arrow((11.3, 15.2, -4.2), 7, "z", 1, 1, head=False, w=4, f=5), "x", -22.5, (11.3, 15.2, 2.6))]
        return els
    block("target", "Target", tall(target(False)) + tall(target(True)), shape=(1, 0, 2.5, 15, 16, 10))

    # ---- the clout butt: a low bank of earth faced with bound straw, staked at its ends, a roundel painted on it
    def clout(left, right, roundel, stray):
        x0, x1 = (1 if left else 0), (15 if right else 16)
        bank = {"*": "arch_earth", "up": "arch_turf"}
        els = [B((x0, 0, 3), (x1, 11, 6), ST), B((x0, 11, 3.3), (x1, 12, 6), {"*": SE, "up": "arch_turf"}),
               B((x0, 0, 6), (x1, 9, 10), bank), B((x0, 0, 10), (x1, 6, 13), bank), B((x0, 0, 13), (x1, 3, 15), bank),
               [B((x0, y, 2.8), (x1, y + 0.9, 3), ROPE) for y in (2.4, 7.8)]]
        for at, on in ((0.2, left), (14.2, right)):
            if on:
                els += [B((at, 0, 1.4), (at + 1.6, 13, 3), TV), B((at + 0.3, 13, 1.7), (at + 1.3, 13.8, 2.7), TV),
                        B((at - 0.1, 10.4, 1.3), (at + 1.7, 11.2, 3.1), ROPE)]
        if roundel:
            els.append(F.box((0, 0, 2.7), (16, 16, 2.7), "arch_roundel", faces=("north",), uv={"north": (0, 0, 16, 16)}))
        if stray == 1:
            els.append(turn(arrow((9.5, 7, -3.6), 8, "z", 1, 2, head=False, w=4, f=5), "x", -22.5, (9.5, 7, 3.2)))
        elif stray == 2:
            els.append(turn(arrow((6.5, 17.5, 8.4), 9, "y", -1, 1, head=False, w=4, f=5), "x", 22.5, (6.5, 9, 8.4)))
        return els
    block("clout_butt", "Clout Butt", [clout(True, True, True, 0), clout(True, False, False, 1), clout(False, False, True, 0), clout(False, True, False, 2)],
          shape=(0, 0, 2.5, 16, 12, 15))

    # ---- the bow rack: three strung longbows standing in an oak rack on the wall
    def bow(x, mat, grip):
        segs = ((1.4, 4.5, 0.0), (4.5, 8, 0.9), (8, 11.5, 1.6), (11.5, 18.5, 2.0), (18.5, 22, 1.6), (22, 25.5, 0.9), (25.5, 28.6, 0.0))
        return [[B((x + o - 0.45, a, 12.6), (x + o + 0.45, b, 13.5), mat) for a, b, o in segs],
                B((x + 1.4, 13.4, 12.45), (x + 2.6, 16.6, 13.65), grip),
                bit((x - 0.35, 0.8, 12.7), (x + 0.35, 1.4, 13.4), 8), bit((x - 0.35, 28.6, 12.7), (x + 0.35, 29.2, 13.4), 8),
                bit((x - 0.75, 1.2, 12.95), (x - 0.5, 28.8, 13.2), 6)]
    rack = [B((0.5, 0, 11.5), (15.5, 1, 16), OH), B((0.5, 1, 11.5), (15.5, 1.6, 12.1), TH),
            B((0, 0, 14.8), (1.4, 30, 16), TV), B((14.6, 0, 14.8), (16, 30, 16), TV),
            [B((1.4, y, 14.2), (14.6, y + 2, 16), OH) for y in (6, 22)],
            B((0, 28.6, 14.4), (16, 30.2, 16), TH), B((0.8, 30.2, 14.8), (15.2, 31, 16), OH), B((6.8, 28.7, 14.1), (9.2, 30.1, 14.4), BZ),
            [[B((bx + d, y + 0.6, 12.2), (bx + d + 0.7, y + 1.4, 14.2), AS), B((bx + d - 0.1, y + 0.5, 11.9), (bx + d + 0.8, y + 1.5, 12.2), BZ)]
             for bx in (2.2, 7.2, 12.2) for y in (6, 22) for d in (-1.7, 1.55)],
            bow(2.2, AS, LE), bow(7.2, YW, GR), bow(12.2, AS, LE),
            [B((x, y + 0.6, 14.1), (x + 0.6, y + 1.4, 14.2), BZ, faces=("north",)) for x in (0.4, 15) for y in (6, 22)]]
    block("bow_rack", "Bow Rack", tall(rack), shape=(0, 0, 11.5, 16, 16, 16), collide=False)

    # ---- the barrel of arrows, fletchings up
    barrel = [rnd(0, 1.5, 4.7, "arch_stave"), rnd(1.5, 10.5, 5.4, "arch_stave"), rnd(10.5, 12, 4.7, "arch_stave"),
              rnd(2.2, 3.2, 5.6, BZ), rnd(8.8, 9.8, 5.6, BZ), sq(12, 12.05, 3.3, "soot", faces=("up",)),
              [arrow((8 + dx, top, 8 + dz), top - 11, "y", -1, k, head=False)
               for dx, dz, top, k in ((-2.2, -1.5, 22, 1), (0.3, -2.5, 20.5, 2), (2.4, -0.9, 23, 1), (-1.3, 0.8, 23.5, 4), (1.2, 1.3, 21, 2),
                                      (-2.7, 2.0, 20, 1), (0.1, 2.7, 22.5, 1), (2.6, 2.3, 19.5, 3), (0.0, -0.2, 24, 2))]]
    block("arrow_barrel", "Arrow Barrel", [barrel], shape=(3, 0, 3, 13, 12, 13))

    # ---- the quiver stand: a post on a cross foot, two quivers hung from its pegs
    def quiver(cx, body, band, drop, kinds):
        y = 15 - drop
        return [B((cx - 1.6, y - 10, 5), (cx + 1.6, y, 8.2), body), bit((cx - 1.3, y - 11, 5.3), (cx + 1.3, y - 10, 7.9), 10),
                bit((cx - 1.8, y - 0.9, 4.8), (cx + 1.8, y + 0.1, 8.4), 10), B((cx - 1.7, y - 5.6, 4.9), (cx + 1.7, y - 4.6, 8.3), band),
                B((cx - 0.4, y - 2, 4.7), (cx + 0.4, y - 1.2, 4.9), BZ), sq(y, y + 0.02, 1.2, "soot", cx, 6.6, faces=("up",)),
                bit((cx - 0.4, y - 2, 8.2), (cx + 0.4, 19.9, 8.5), 10), bit((cx - 0.5, 19.4, 8.2), (cx + 0.5, 19.9, 9.6), 10),   # the strap, over the peg
                [arrow((cx + dx, y + top, 6.6 + dz), top + 9, "y", -1, k, head=False, w=3.6, f=5) for (dx, dz, top), k in zip(((-0.8, -0.6, 5.2), (0.7, 0.1, 6), (-0.1, 0.8, 4.4)), kinds)]]
    stand = [B((2.5, 0, 8.2), (13.5, 1.4, 9.8), OH), B((7.2, 0, 4), (8.8, 1.4, 14), OH), B((7.2, 1.4, 8.2), (8.8, 22, 9.8), TV),
             B((9.5, 1, 8.5), (10.5, 5.4, 9.5), TV, rot=("z", 45, (10, 1.4, 9))), mirror([B((9.5, 1, 8.5), (10.5, 5.4, 9.5), TV, rot=("z", 45, (10, 1.4, 9)))]),
             sq(22, 22.6, 1.1, BZ, 8, 9), sq(22.6, 23.6, 0.7, BZ, 8, 9), sq(16.6, 17.2, 0.95, BZ, 8, 9),
             B((3.4, 18.6, 8.6), (12.6, 19.4, 9.4), AS), B((3.4, 19.4, 8.6), (4.1, 20.2, 9.4), AS), B((11.9, 19.4, 8.6), (12.6, 20.2, 9.4), AS),
             quiver(4.9, LE, GR, 0, (1, 2, 1)), quiver(11.1, GR, LE, 1.5, (2, 1, 3))]
    block("quiver_stand", "Quiver Stand", [stand], shape=(3, 0, 4.5, 13, 16, 10))

    # ---- the bowyer's bench: a heavy bench, a stave in the vice, the drawknife, shavings, the tillering stick
    def bowyer(left, right, mid):
        sx0, sx1 = (1.5 if left else 0), (14.5 if right else 16)
        els = [B((0, 10, 2), (16, 12, 14), OH), B((0, 8, 3.2), (16, 10, 4.2), TH), B((0, 8, 11.8), (16, 10, 12.8), TH), B((0, 3, 4.4), (16, 4, 11.6), OH),
               B((sx0, 4, 5), (sx1 - 2, 5.2, 6.2), YWH), B((sx0 + 1, 4, 6.9), (sx1, 5, 7.9), ASH_H), B((sx0, 4, 8.6), (sx1 - 1, 5.4, 10), YWH), B((sx0 + 2, 5.2, 5.6), (sx1, 6.2, 6.8), ASH_H),
               B((sx0, 13.2, 5), (sx1, 14.4, 6.2), YWH),                                                      # the stave being worked
               F.box((0, 12.03, 2), (16, 12.03, 14), "arch_shavings", faces=("up",), uv={"up": (0, 2, 16, 14)}),
               F.box((0, 0.03, 0), (16, 0.03, 16), "arch_shavings", faces=("up",), uv={"up": (16, 16, 0, 0)}),
               B((6, 12, 3), (7, 12.5, 3.8), AS), B((9.6, 12, 11.2), (10.3, 12.6, 12.2), YW), B((4.4, 0, 1), (5.4, 0.5, 1.8), AS)]
        for at, on in ((1, left), (12.8, right)):
            if on:
                els += [B((at, 0, 3), (at + 2.2, 10, 5.2), TV), B((at, 0, 10.8), (at + 2.2, 10, 13), TV), B((at + 0.4, 2.4, 5.2), (at + 1.8, 3.8, 10.8), TH)]
        if left:                                                                                              # the vice: two jaws and their screw
            els += [B((2.6, 12, 6.2), (5.6, 15.6, 7.6), TV), B((2.6, 12, 3.4), (5.6, 15.6, 5), TV), B((3.7, 12.4, 1.9), (4.5, 13.1, 3.4), "iron"),
                    B((3.85, 11.2, 1.9), (4.35, 14.4, 2.4), AS), B((3.5, 12.3, 3.2), (4.7, 13.2, 3.4), BZ)]
        else:
            els += [B((2.4, 12, 4.6), (3.6, 13.2, 6.6), TH)]                                                  # a block under the stave
        if mid:                                                                                               # the drawknife
            els += [bit((7.6, 12, 9.2), (13.2, 12.35, 10.1), 4), B((7.3, 12, 6.9), (8.1, 12.8, 9.4), OV), B((12.7, 12, 6.9), (13.5, 12.8, 9.4), OV),
                    bit((7.25, 12.1, 9.1), (8.15, 12.7, 9.5), 14), bit((12.65, 12.1, 9.1), (13.55, 12.7, 9.5), 14)]
        if right:                                                                                             # the tillering stick, notched
            els += [B((11.9, 12, 11.7), (14.5, 13, 13.9), TH), B((12.6, 13, 12.2), (13.8, 27, 13.4), AS),
                    [B((12.6, y, 11.8), (13.8, y + 0.5, 12.2), TH) for y in (15.5, 17.8, 20.1, 22.4, 24.7)],
                    B((12.9, 27, 12.5), (13.5, 27.6, 13.1), BZ)]
        if not left and not right:
            els += [bit((2, 12, 9.4), (4.6, 12.5, 12), 6), sq(12.5, 12.52, 0.8, "soot", 3.3, 10.7, faces=("up",)),            # a hank of bowstring
                    rnd(12, 13.4, 1.2, BZ, 12.5, 12.2), bit((11.7, 13.4, 11.4), (13.3, 13.45, 13), 7, faces=("up",))]         # a pot of wax
        if left and not right:
            els += [B((9, 12, 9), (12.4, 13.8, 11), TH), B((10.3, 12.5, 6.8), (11.1, 13.3, 9), AS)]                      # a mallet
        return els
    block("bowyer_bench", "Bowyer's Bench", [bowyer(True, True, True), bowyer(True, False, False), bowyer(False, False, True), bowyer(False, True, False)],
          shape=(0, 0, 2, 16, 12, 14))

    # ---- the fletcher's bench: shafts in a rack behind, the glue pot, feathers sorted in trays, arrowheads
    def tray(x0, z0, row):
        x1, z1 = x0 + 4.4, z0 + 4
        return [B((x0, 12, z0), (x1, 12.4, z1), TH), B((x0, 12.4, z0), (x1, 13.1, z0 + 0.4), TH), B((x0, 12.4, z1 - 0.4), (x1, 13.1, z1), TH),
                B((x0, 12.4, z0 + 0.4), (x0 + 0.4, 13.1, z1 - 0.4), TH), B((x1 - 0.4, 12.4, z0 + 0.4), (x1, 13.1, z1 - 0.4), TH),
                F.box((x0 + 0.4, 12.8, z0 + 0.4), (x1 - 0.4, 12.8, z1 - 0.4), "arch_feathers", faces=("up",), uv={"up": (int(x0) % 12, row * 5 + 1, int(x0) % 12 + 4, row * 5 + 4)}),
                [F.box((x0 + 0.5, 12.8, z0 + dz), (x0 + 3.9, 14.4, z0 + dz), "arch_fletch_h", faces=NS, shade=False,
                       uv={f: (fh(row)[0] + 1, fh(row)[1], fh(row)[0] + 5, fh(row)[1] + 2) for f in NS}) for dz in (1.0, 2.0, 3.0)]
                if row < 3 else [bit((x0 + 0.4, 12.4, z0 + 0.4), (x1 - 0.4, 12.6, z1 - 0.4), 15),
                                 [bit((x0 + dx, 12.6, z0 + dz), (x0 + dx + 0.9, 13 + (dx + dz) % 0.5, z0 + dz + 0.7), 4) for dx, dz in ((0.6, 0.7), (1.9, 0.5), (3.0, 1.1), (0.9, 2.1), (2.3, 2.4), (3.2, 2.6), (1.5, 1.4))]]]

    def glue(cx, cz):
        return [sq(12, 12.4, 1.7, "iron", cx, cz), rnd(12.4, 14.2, 1.5, BZ, cx, cz), sq(14.2, 14.25, 1.0, BT, cx, cz, faces=("up",), uv=pat(5)),
                B((cx - 0.2, 13.4, cz - 0.2), (cx + 0.2, 17, cz + 0.2), AS, rot=("z", -22.5, (cx, 13.6, cz)))]

    def fletcher(left, right, kit):
        els = [B((0, 10.5, 2), (16, 12, 14), OH), B((0, 7.5, 2.6), (16, 10.5, 3.6), OH), B((0, 7.5, 12.4), (16, 10.5, 13.4), OH), B((0, 2.6, 7.4), (16, 3.8, 8.6), TH),
               [B((0, y, 12.75), (16, y + 0.8, 13.65), TH) for y in (15.4, 20.4)],
               [B((x - 0.25, 12, 12.95), (x + 0.25, top, 13.45), AS) for x, top in ((2.2, 24), (4.5, 25.5), (6.8, 24.6), (9.1, 25.8), (11.4, 24.2), (13.7, 25))],
               fletch((9.1, 25.4, 13.2), "y", -1, (0, 2), 3.6, 5), fletch((4.5, 25.1, 13.2), "y", -1, (0, 1), 3.6, 5)]
        for x in (1.6, 9):                                                                                    # two small drawers
            els += [B((x, 8, 2.4), (x + 5.4, 10, 2.6), TH), B((x + 2.3, 8.7, 2.1), (x + 3.1, 9.3, 2.4), BZ)]
        for at, on in ((0.8, left), (13.4, right)):
            if on:
                els += [B((at, 0, 2.8), (at + 1.8, 10.5, 4.6), OV), B((at, 0, 11.4), (at + 1.8, 10.5, 13.2), OV), B((at + 0.3, 2.6, 4.6), (at + 1.5, 3.8, 11.4), TH),
                        B((at + 0.3, 12, 12.6), (at + 1.5, 22.5, 13.8), TV), B((at + 0.5, 22.5, 12.8), (at + 1.3, 23.1, 13.6), BZ)]
        if kit == 0:
            els += [glue(3.2, 8.4), tray(5.6, 6.2, 0), tray(10.4, 6.2, 1), arrow((1.6, 12.3, 4.2), 8.4, "x", 1, 1, w=3.6, f=5),
                    [bit((x, 12, z), (x + 0.9, 12.45, z + 0.7), 4) for x, z in ((12, 3.6), (13.3, 4.4), (14.2, 3.2), (12.8, 2.6))]]
        elif kit == 1:
            els += [glue(3.4, 8.4), tray(5.8, 6.2, 0), tray(10.8, 6.2, 2), arrow((2, 12.3, 4.2), 10, "x", 1, 2, w=3.6, f=5)]
        elif kit == 2:
            els += [tray(0.6, 6.2, 1), tray(5.8, 6.2, 0), tray(11, 6.2, 3), arrow((14.6, 12.3, 4), 10.4, "x", -1, 1, w=3.6, f=5),
                    arrow((1.2, 12.3, 5.1), 9, "x", 1, 2, head=False, w=3.6, f=5)]
        else:
            els += [tray(0.8, 6.2, 2), tray(6, 6.2, 3), rnd(12, 12.4, 1.3, OH, 12.6, 8.4), rnd(12.4, 14, 1.0, GR, 12.6, 8.4), rnd(14, 14.4, 1.3, OH, 12.6, 8.4),   # a spool of silk
                    arrow((13.8, 12.3, 4.2), 9.6, "x", -1, 2, w=3.6, f=5), bit((2, 12, 3.2), (5.2, 12.3, 3.9), 4), B((0.8, 12, 3.1), (2, 12.6, 4), OV)]         # a knife
        return els
    block("fletcher_bench", "Fletcher's Bench", [fletcher(True, True, 0), fletcher(True, False, 1), fletcher(False, False, 2), fletcher(False, True, 3)],
          shape=(0, 0, 2, 16, 12, 14))

    # ---- the string jig: a beam with a peg at each end, the string laid up round them; a spool, wax, a hank done
    jig = [B((2, 0, 5), (14, 1.2, 11), OH), B((1.6, 0, 4.6), (3, 0.6, 11.4), TH), B((13, 0, 4.6), (14.4, 0.6, 11.4), TH),
           B((7.2, 1.2, 8.2), (8.8, 11, 9.8), TV), B((1.5, 11, 8.3), (14.5, 12.4, 9.7), OH),
           B((6.4, 8.6, 8.5), (9.6, 11, 9.5), TV), B((1.4, 11.3, 8.2), (2, 12.1, 9.8), BZ), B((14, 11.3, 8.2), (14.6, 12.1, 9.8), BZ),
           [[B((x, 12.4, 8.6), (x + 0.8, 15.4, 9.4), AS), B((x - 0.1, 15.4, 8.5), (x + 0.9, 15.8, 9.5), BZ)] for x in (2.2, 13)],
           [[bit((2.05, y, 8.4), (13.95, y + 0.3, 8.6), 6), bit((2.05, y, 9.4), (13.95, y + 0.3, 9.6), 6),
             bit((2.05, y, 8.6), (2.2, y + 0.3, 9.4), 6), bit((13.8, y, 8.6), (13.95, y + 0.3, 9.4), 6)] for y in (13.2, 14.3)],
           bit((7.5, 12.9, 8.3), (8.6, 14.9, 9.7), 1),                                                         # the green serving at the middle
           rnd(1.2, 1.7, 2.0, OH, 4.6, 6.9), rnd(1.7, 4.6, 1.5, "arch_string", 4.6, 6.9), rnd(4.6, 5.1, 2.0, OH, 4.6, 6.9), sq(5.1, 6.2, 0.3, AS, 4.6, 6.9),
           bit((2.4, 4.6, 8.35), (2.65, 13.2, 8.6), 6),                                                        # the end of the string, down to the spool
           bit((10.4, 1.2, 5.8), (12.6, 2.2, 7.6), 7), bit((10.8, 2.2, 6.1), (12.2, 2.9, 7.3), 7),             # cakes of beeswax
           B((8.8, 8.9, 8.7), (10.6, 9.5, 9.3), AS), bit((9.6, 3.6, 8.65), (10.2, 9.7, 9.35), 6), bit((9.5, 6.6, 8.6), (10.3, 7.2, 9.4), 2)]   # a hank on its peg
    block("string_jig", "String Jig", [jig], shape=(2, 0, 5, 14, 15, 11))

    # ---- the falcon's perch: a bow perch, its top padded, a hooded falcon on it, the leash down to a ring
    perch = [B((1, 0, 6), (3.8, 0.8, 10), TH), B((12.2, 0, 6), (15, 0.8, 10), TH), B((3, 0, 7.5), (13, 0.9, 8.5), TH),
             B((1.8, 0.8, 7.4), (3, 6.5, 8.6), TV), B((13, 0.8, 7.4), (14.2, 6.5, 8.6), TV),
             B((1.8, 6, 7.4), (3, 10.4, 8.6), TV, rot=("z", -45, (2.4, 6.3, 8))), B((13, 6, 7.4), (14.2, 10.4, 8.6), TV, rot=("z", 45, (13.6, 6.3, 8))),
             B((4.8, 8.6, 7.4), (11.2, 9.8, 8.6), TV), B((5.7, 8.3, 7.1), (10.3, 10.1, 8.9), LE),
             B((5.3, 8.2, 7), (5.9, 10.2, 9), ROPE), B((10.1, 8.2, 7), (10.7, 10.2, 9), ROPE),
             B((1.6, 0.8, 7.2), (3.2, 1.6, 8.8), BZ), B((12.8, 0.8, 7.2), (14.4, 1.6, 8.8), BZ),
             bird(8, 10.1, 8),
             bit((7.85, 3, 6.7), (8.15, 7.5, 6.9), 10), bit((3, 3, 6.7), (8.15, 3.3, 6.9), 10), B((2.1, 2.6, 6.6), (2.9, 3.7, 7.4), BZ)]   # the leash
    block("falcon_perch", "Falcon Perch", [perch], shape=(2, 0, 6, 14, 16, 10))

    # ---- the mews cage: a tall cage of laths and withies on an oak foot, a hawk on its perch inside
    def wall(y0, y1):
        out = []
        for a in (2.5, 13.5):
            out += [F.box((3, y0, a), (13, y1, a), "arch_lath", faces=NS), F.box((a, y0, 3), (a, y1, 13), "arch_lath", faces=WE)]
        return out
    cage = [[B((x, 0, z), (x + 2, 1, z + 2), TH) for x in (1.8, 12.2) for z in (1.8, 12.2)], B((1.5, 1, 1.5), (14.5, 3, 14.5), {"*": OH, "up": ST}),
            [B((x, 3, z), (x + 1, 27.4, z + 1), TV) for x in (2, 13) for z in (2, 13)], wall(3, 16), wall(16, 27.4),
            sq(27.4, 28.4, 6.4, "arch_wicker"), sq(28.4, 29.6, 5, "arch_wicker"), sq(29.6, 30.6, 3.4, "arch_wicker"), sq(30.6, 31.2, 1.8, "arch_wicker"),
            sq(31.2, 31.6, 0.5, BZ), B((7, 31.6, 7.7), (9, 32, 8.3), BZ),
            B((4.8, 5, 2.1), (5.5, 20, 2.5), TV), B((10.5, 5, 2.1), (11.2, 20, 2.5), TV), B((5.5, 19.3, 2.1), (10.5, 20, 2.5), TV), B((5.5, 5, 2.1), (10.5, 5.7, 2.5), TV),
            B((10.3, 12, 1.8), (11.5, 13, 2.1), BZ), B((4.6, 8, 1.9), (5, 9, 2.1), BZ), B((4.6, 16, 1.9), (5, 17, 2.1), BZ),
            B((3, 12.2, 7.6), (13, 13, 8.4), AS), bird(8, 13, 8, hood=False),
            rnd(3, 3.9, 1.5, BZ, 5, 11.2), sq(3.9, 3.92, 0.9, BT, 5, 11.2, faces=("up",), uv=pat(15))]
    block("mews_cage", "Mews Cage", tall(cage), shape=(1.5, 0, 1.5, 14.5, 16, 14.5))

    # ---- the line post: a short post with a green pennant; ropes to its neighbours make a cordon of a row of them
    def post(west, east):
        els = [sq(0, 0.7, 1.9, "arch_earth"), B((7, 0, 7), (9, 13, 9), TV), sq(10.4, 11.4, 1.2, BZ), sq(13, 13.5, 1.25, BZ), sq(13.5, 14.2, 0.7, BZ),
               B((7.8, 14.2, 7.8), (8.2, 22.5, 8.2), AS), B((7.7, 22.5, 7.7), (8.3, 23.1, 8.3), BZ),
               F.box((8.2, 17.5, 8), (15.2, 22.5, 8), "arch_pennant", faces=NS, shade=False, uv={"south": (0, 0, 7, 5), "north": (7, 0, 0, 5)})]
        rope = [B((a, y, 7.6), (b, y + 0.8, 8.4), ROPE) for a, b, y in ((9, 11.5, 10.3), (11.5, 14, 9.4), (14, 16, 8.8))]
        return els + (rope if east else []) + (mirror(rope) if west else [])
    block("line_post", "Line Post", [post(False, False), post(False, True), post(True, True), post(True, False)], shape=(6.5, 0, 6.5, 9.5, 14, 9.5))

    # ---- the banner: the guild's drawn bow in gold on forest green, hung by loops from a bronze rod
    banner = [F.box((0, 0, 15.6), (16, 16, 15.7), "arch_banner_lo", faces=("north",), shade=False), F.box((0, 16, 15.6), (16, 32, 15.7), "arch_banner_hi", faces=("north",), shade=False),
              B((1, 28.7, 15), (15, 29.7, 15.9), BZ), [B((x, 28.4, 14.8), (x + 0.9, 30, 16), BZ) for x in (0.3, 14.8)],
              [B((x, 27.6, 14.9), (x + 1.6, 30, 15.95), GR) for x in (2.4, 7.2, 12)], [B((x, 27.6, 14.84), (x + 1.6, 28, 14.9), BZ, faces=("north",)) for x in (2.4, 7.2, 12)],
              bit((4.6, 29.7, 15.5), (4.9, 31, 15.8), 6), bit((11.1, 29.7, 15.5), (11.4, 31, 15.8), 6), bit((4.6, 30.8, 15.5), (11.4, 31.1, 15.8), 6), B((7.5, 30.5, 15.2), (8.5, 31.5, 16), "iron"),
              [[B((x, 1.2, 15.3), (x + 0.8, 3, 15.8), BZ), bit((x + 0.15, 0.3, 15.4), (x + 0.65, 1.2, 15.7), 1)] for x in (1.8, 13.4)]]
    block("banner", "Banner", tall(banner), shape=(1, 0, 14.5, 15, 16, 16), collide=False)

    # ---- the trophy: a stag's skull and antlers on an oak shield; with crossed arrows behind it; the arrows alone
    plaque = [[B((x0, y0, 15), (x1, y1, 16), TV) for y0, y1, x0, x1 in ((5, 14.5, 3, 13), (3, 5, 4, 12), (1.6, 3, 5.5, 10.5), (0.6, 1.6, 7, 9))],
              B((2.6, 14.5, 14.8), (13.4, 15.5, 16), OH), [B((x, 13.2, 14.85), (x + 0.7, 13.9, 15), BZ) for x in (3.5, 11.8)]]
    half = [B((5.9, 11.5, 12.9), (6.9, 18.5, 13.9), ANT, rot=("z", 22.5, (6.4, 12, 13.4))),                    # the beam
            B((5.45, 13.1, 10.6), (6.15, 13.8, 13), ANT), B((5.45, 13.8, 10.6), (6.15, 14.6, 11.3), ANT),       # the brow tine
            B((4.5, 15.4, 11.2), (5.2, 16.1, 13.2), ANT), B((4.5, 16.1, 11.2), (5.2, 17, 11.9), ANT),
            B((3.5, 17.6, 13), (4.3, 21, 13.8), ANT, rot=("z", 45, (3.9, 17.8, 13.4))), B((4.0, 17.8, 13), (4.7, 21.2, 13.8), ANT),
            B((6, 11.6, 12.6), (7.2, 12.4, 14.2), "arch_bone")]                                                # the burr
    skull = [B((6, 8.5, 11.6), (10, 12, 15), "arch_bone"), B((6.6, 5, 12.2), (9.4, 8.5, 15), "arch_bone"), B((7, 2.8, 12.8), (9, 5, 15), "arch_bone"),
             bit((6, 9.2, 11.55), (7.3, 10.6, 11.6), 11, faces=("north",)), bit((8.7, 9.2, 11.55), (10, 10.6, 11.6), 11, faces=("north",)),
             bit((7.5, 3.3, 12.75), (8.5, 4.6, 12.8), 11, faces=("north",)), B((7.7, 6, 12.1), (8.3, 9, 12.2), "arch_bone"),
             half, mirror(half)]
    crossed = [turn(arrow((8, 16.2, 14.6), 14.4, "y", -1, kinds=(k, None), w=3.4), "z", a, (8, 8.6, 14.6)) for a, k in ((45, 1), (-45, 2))]
    boss = [B((6.6, 7.2, 14), (9.4, 10, 14.3), BZ), B((7.3, 7.9, 13.7), (8.7, 9.3, 14), BZ), bit((7.7, 8.3, 13.5), (8.3, 8.9, 13.7), 14)]
    block("trophy", "Trophy", [plaque + skull, plaque + skull + crossed, plaque + crossed + boss], shape=(2, 0, 12, 14, 16, 16), collide=False)

    # ---- the pavise: a crossbowman's standing shield, white with green chevrons, leant on its strut
    lean = ("x", 22.5, (8, 0, 5.6))
    pav = {"*": TV, "north": "arch_pavise"}
    pavise = [B((3, 0, 5), (13, 1.5, 6.2), BZ, rot=lean), B((3, 1.5, 5), (13, 17.5, 6.2), pav, rot=lean),
              B((4, 17.5, 5), (12, 18.5, 6.2), BZ, rot=lean), B((5.5, 18.5, 5), (10.5, 19.2, 6.2), BZ, rot=lean),
              B((7.3, 1.5, 4.6), (8.7, 17.5, 5), "arch_pavise", rot=lean),                                     # the rib
              B((7.3, 17.5, 4.6), (8.7, 18.7, 5), BZ, rot=lean),
              B((4.5, 8, 6.2), (11.5, 9, 6.5), LE, rot=lean), B((4.5, 12, 6.2), (11.5, 13, 6.5), LE, rot=lean),   # the straps at its back
              B((7.3, -0.4, 13.8), (8.7, 12.8, 15.2), TV, rot=("x", -22.5, (8, 0, 14.5))), B((6.6, 0, 13.6), (9.4, 0.8, 15.6), TH)]
    block("pavise", "Pavise", [pavise], shape=(3, 0, 4.5, 13, 16, 15))

    # ---- the hide rack: a frame of lashed poles, a deer's hide laced into it, propped from behind
    hide = [B((0, 0, 8), (1.2, 21.6, 9.2), OV), B((14.8, 0, 8), (16, 21.6, 9.2), OV),
            B((0, 2.4, 6.9), (16, 3.5, 8), OH), B((0, 19.8, 6.9), (16, 20.9, 8), OH),
            [B((x, y, 6.75), (x + 1.55, y + 1.5, 9.35), ROPE) for x in (-0.15, 14.6) for y in (2.2, 19.6)],
            F.box((0, 3.65, 8.05), (16, 19.65, 8.05), "arch_hide", faces=NS, uv={f: (0, 0, 16, 16) for f in NS}),
            [B((x, -1, 8.6), (x + 1, 15, 9.8), OV, rot=("x", -22.5, (x + 0.5, 14.5, 9.2))) for x in (0.1, 14.9)],
            B((0, 4.6, 12.4), (16, 5.5, 13.3), OH),                                                            # a rail joining the props
            bit((5, 0, 5.4), (8.4, 0.5, 6.4), 9), B((8.4, 0, 5.6), (10.6, 0.7, 6.2), OV)]                      # a bone scraper left at its foot
    block("hide_rack", "Hide Rack", [hide], shape=(0, 0, 7, 16, 16, 10))

    # ---- the arrow table: a trestle table, a green runner, sheaves of arrows, bracers and a shooting glove
    def bracer(x, z):
        return [B((x, 15.6, z), (x + 3.4, 17, z + 0.4), LE), B((x, 15.6, z + 1.8), (x + 3.4, 17, z + 2.2), LE), B((x, 17, z), (x + 3.4, 17.4, z + 2.2), LE),
                [bit((x + 0.5 + i, 17.4, z + 0.3), (x + 0.8 + i, 17.5, z + 1.9), 10) for i in range(3)], B((x + 1.4, 16.2, z - 0.15), (x + 2, 16.8, z), BZ)]

    def glove(x, z):
        return [B((x, 15.6, z), (x + 2.3, 16.1, z + 2.4), LE), [bit((x + 0.1 + i * 0.75, 15.6, z - 1.7), (x + 0.6 + i * 0.75, 16.05, z), 10) for i in range(3)],
                bit((x + 0.2, 15.6, z + 2.4), (x + 2.1, 16, z + 3.2), 10), B((x + 0.9, 16, z + 2.6), (x + 1.4, 16.15, z + 3), BZ)]

    def table(left, right, kit):
        els = [B((0, 14, 1.5), (16, 15.5, 14.5), OH), B((0, 12.5, 3.5), (16, 14, 4.5), TH), B((0, 12.5, 11.5), (16, 14, 12.5), TH),
               B((0, 15.5, 5), (16, 15.6, 11), GR, faces=("up",) + SIDES), B((0, 15.5, 4.6), (16, 15.65, 5), BZ, faces=("up",) + SIDES),
               B((0, 15.5, 11), (16, 15.65, 11.4), BZ, faces=("up",) + SIDES), B((0, 5.2, 7.4), (16, 6.4, 8.6), TH)]
        for at, on in ((1.5, left), (12.5, right)):
            if on:
                els += [B((at - 0.3, 12.5, 3), (at + 2.3, 14, 13), TH), B((at + 0.4, 5, 4.6), (at + 1.6, 6.6, 11.4), TV),
                        B((at, -1, 7.3), (at + 2, 13, 8.7), TV, rot=("x", 22.5, (at + 1, 13, 8))), B((at, -1, 7.3), (at + 2, 13, 8.7), TV, rot=("x", -22.5, (at + 1, 13, 8))),
                        B((at + 0.7, 5.5, 7.1), (at + 1.3, 6.1, 7.4), AS), B((at + 0.7, 5.5, 8.6), (at + 1.3, 6.1, 8.9), AS)]
        if kit == 0:
            els += [sheaf(1.4, 15.6, 5.6, 1, 1, n=9), bracer(12.5, 5.6), glove(12.2, 9.4), arrow((3, 15.75, 13), 9.5, "x", 1, 2, w=3.6, f=5)]
        elif kit == 1:
            els += [sheaf(2.6, 15.6, 5.4, 1, 1), sheaf(4.4, 15.6, 8.4, -1, 2), arrow((4, 15.75, 13), 9.5, "x", 1, 1, w=3.6, f=5)]
        elif kit == 2:
            els += [bracer(1.4, 5.6), bracer(2, 8.6), glove(7.4, 7.6),
                    rnd(15.6, 16.2, 1.5, BT, 12.6, 8, uv=pat(6)), sq(16.2, 16.22, 0.6, "soot", 12.6, 8, faces=("up",)),         # a coiled bowstring
                    arrow((13.6, 15.75, 13.1), 10, "x", -1, 2, w=3.6, f=5), arrow((1.2, 15.75, 2.6), 9, "x", 1, 1, w=3.6, f=5)]
        else:
            els += [sheaf(3.4, 15.6, 5.5, -1, 2), glove(3.6, 10.1), bracer(8.6, 8.8), arrow((12.6, 15.75, 13.7), 9.5, "x", -1, 1, w=3.6, f=5)]
        return els
    block("arrow_table", "Arrow Table", [table(True, True, 0), table(True, False, 1), table(False, False, 2), table(False, True, 3)], shape=(0, 0, 1.5, 16, 15.5, 14.5))

    # ---- the lodge bench: plain oak on arched slab ends, a long green cushion buttoned in bronze
    def bench(left, right):
        x0, x1 = (0.6 if left else 0), (15.4 if right else 16)
        els = [B((0, 7, 4), (16, 8.5, 12), OH), B((0, 5.5, 4.8), (16, 7, 5.8), TH), B((0, 5.5, 10.2), (16, 7, 11.2), TH), B((0, 3.2, 7.5), (16, 4.2, 8.5), TH),
               B((x0, 8.5, 4.4), (x1, 9.9, 11.6), GR), B((x0, 8.5, 4.3), (x1, 8.8, 4.4), BZ, faces=("north", "up", "down")), B((x0, 8.5, 11.6), (x1, 8.8, 11.7), BZ, faces=("south", "up", "down")),
               B((x0, 9.6, 4.3), (x1, 9.9, 4.4), BZ, faces=("north", "up", "down")), B((x0, 9.6, 11.6), (x1, 9.9, 11.7), BZ, faces=("south", "up", "down")),
               [B((x, 9.9, z), (x + 0.6, 10.02, z + 0.6), BZ) for x in (3.7, 11.7) for z in (6.2, 9.2)]]
        for at, on, tx in ((1, left, x0 - 0.3), (13.4, right, x1 - 0.1)):
            if on:
                els += [B((at, 0, 4.6), (at + 1.6, 7, 6.6), OV), B((at, 0, 9.4), (at + 1.6, 7, 11.4), OV), B((at, 3.6, 6.6), (at + 1.6, 7, 9.4), OV),
                        B((at - 0.4, 3.2, 7.5), (at + 2, 4.2, 8.5), TH), B((at + (-0.3 if left and at < 8 else 1.7), 2.8, 7.8), (at + (-0.1 if left and at < 8 else 1.9), 4.6, 8.2), AS),
                        [[B((tx, 7.7, z), (tx + 0.4, 8.6, z + 0.5), BZ), B((tx + 0.05, 6.6, z + 0.05), (tx + 0.35, 7.7, z + 0.45), GR)] for z in (4.5, 11)]]
        return els
    block("lodge_bench", "Lodge Bench", [bench(True, True), bench(True, False), bench(False, False), bench(False, True)], shape=(0, 0, 4, 16, 10, 12))

    # ---- the lodge chandelier: four antlers round an oak boss, a candle at each tip, hung on a bronze chain
    def arm(ax, s):
        def P(u, y, w):
            return (8 + s * u, y, 8 + w) if ax == "x" else (8 + w, y, 8 + s * u)

        def bx(u0, y0, w0, u1, y1, w1, mat, rise=None):
            a, b = P(u0, y0, w0), P(u1, y1, w1)
            rot = None
            if rise:
                ang, o = rise
                rot = ("z", ang * s, P(*o)) if ax == "x" else ("x", -ang * s, P(*o))
            return B([min(p, q) for p, q in zip(a, b)], [max(p, q) for p, q in zip(a, b)], mat, rot=rot)
        tip = P(7.1, 0, 0)
        return [bx(1.2, 3.3, -0.55, 4.6, 4.4, 0.55, ANT), bx(4.3, 3.3, -0.5, 7.5, 4.3, 0.5, ANT, rise=(22.5, (4.4, 3.8, 0))),
                bx(6.7, 4.6, -0.45, 7.5, 7.6, 0.45, ANT), bx(6.3, 7.4, -0.8, 7.9, 7.9, 0.8, BZ),
                bx(2.4, 4.2, -0.35, 3.1, 7, 0.35, ANT, rise=(-22.5, (2.8, 4.3, 0))), bx(5.2, 4.2, -0.35, 5.9, 6.4, 0.35, ANT),
                bx(3.6, 3.5, 0.5, 4.3, 4.2, 2.4, ANT), bx(3.6, 4.2, 1.7, 4.3, 5.8, 2.4, ANT),
                bx(5.4, 3.5, -2.1, 6.1, 4.2, -0.5, ANT), bx(5.4, 4.2, -2.1, 6.1, 5.4, -1.4, ANT),
                candle(tip[0], 7.9, tip[2], 2.2)]
    spur = [B((9.2, 3.4, 7.6), (12.8, 4.3, 8.4), ANT, rot=("y", 45, (8, 4, 8))), B((12.1, 4.3, 7.7), (12.7, 6.6, 8.3), ANT, rot=("y", 45, (8, 4, 8))),
            B((10.2, 4.3, 7.7), (10.8, 5.6, 8.3), ANT, rot=("y", 45, (8, 4, 8))),
            B((9.2, 3.4, 7.6), (12.8, 4.3, 8.4), ANT, rot=("y", -45, (8, 4, 8))), B((12.1, 4.3, 7.7), (12.7, 6.6, 8.3), ANT, rot=("y", -45, (8, 4, 8))),
            B((10.2, 4.3, 7.7), (10.8, 5.6, 8.3), ANT, rot=("y", -45, (8, 4, 8)))]
    chand = [sq(15.3, 16, 1.6, BZ), [B((7.7, y, 7.4), (8.3, y + 1.5, 8.6), BZ) if i % 2 else B((7.4, y, 7.7), (8.6, y + 1.5, 8.3), BZ) for i, y in enumerate((5.6 + 1.24 * k for k in range(8)))],
             rnd(2.6, 5, 1.6, TV), rnd(3.4, 4.1, 1.75, BZ), sq(5, 5.6, 0.9, BZ), sq(1.8, 2.6, 0.9, BZ), sq(1, 1.8, 0.5, BZ),
             arm("x", 1), arm("x", -1), arm("z", 1), arm("z", -1), spur, mirror(spur)]
    block("lodge_chandelier", "Lodge Chandelier", [chand], shape=(1, 1, 1, 15, 16, 15), light=15, collide=False)

    # ---- the lodge lantern: a bronze lantern hung from a bracket on the wall
    lz = 7.8
    lantern = [B((6.4, 4, 15.3), (9.6, 14, 16), BZ), [bit((7.6, y, 15.1), (8.4, y + 0.8, 15.3), 14) for y in (4.8, 12.4)],
               B((7.5, 12.6, 7.2), (8.5, 13.6, 15.3), BZ), B((7.6, 7.5, 14.4), (8.4, 14.3, 15.2), BZ, rot=("x", -45, (8, 7.8, 14.9))),
               B((7.3, 13.6, 7), (8.7, 14, 7.6), BZ), B((7.8, 11.5, lz - 0.2), (8.2, 12.6, lz + 0.2), BZ),
               sq(10.6, 11.1, 2.4, BZ, 8, lz), sq(11.1, 11.5, 1.5, BZ, 8, lz), sq(4.6, 5.2, 2.4, BZ, 8, lz), sq(4, 4.6, 1.2, BZ, 8, lz), sq(3.3, 4, 0.5, BZ, 8, lz),
               [B((8 + dx * 1.95 - 0.25, 5.2, lz + dz * 1.95 - 0.25), (8 + dx * 1.95 + 0.25, 10.6, lz + dz * 1.95 + 0.25), BZ) for dx in (-1, 1) for dz in (-1, 1)],
               [F.box((6.1, 5.2, lz + d), (9.9, 10.6, lz + d), "arch_pane", faces=NS, shade=False, uv={f: (0, 0, 4, 5) for f in NS}) for d in (-1.95, 1.95)],
               [F.box((8 + d, 5.2, lz - 1.9), (8 + d, 10.6, lz + 1.9), "arch_pane", faces=WE, shade=False, uv={f: (0, 0, 4, 5) for f in WE}) for d in (-1.95, 1.95)],
               candle(8, 5.2, lz, 1.6, 1.0)]
    block("lodge_lantern", "Lodge Lantern", [lantern], shape=(5.5, 3, 5.5, 10.5, 14, 16), light=14, collide=False)

    # ---- the straw bale: bound with two twines, bulging between them, wisps working loose
    ends = {"*": ST, "west": SE, "east": SE}
    bale = [B((0.5, 0, 1.5), (15.5, 12, 14.5), ends),
            [[B((a, 12, 1.9), (b, 12.5, 14.1), ST), B((a, 0.6, 1.1), (b, 11.4, 1.5), ST), B((a, 0.6, 14.5), (b, 11.4, 14.9), ST)] for a, b in ((0.9, 4), (5.2, 10.8), (12, 15.1))],
            [[B((x, 12, 1.4), (x + 0.6, 12.15, 14.6), ROPE), B((x, 0, 1.35), (x + 0.6, 12.15, 1.5), ROPE), B((x, 0, 14.5), (x + 0.6, 12.15, 14.65), ROPE)] for x in (4.3, 11.1)],
            B((15.5, 3, 4), (16, 3.4, 7.5), ST), B((0, 8, 9), (0.5, 8.4, 12), ST), B((2, 12.5, 4), (5, 12.8, 4.4), ST), B((9, 12.5, 10), (9.4, 12.9, 13), ST),
            B((11.5, 0, 0.2), (14.5, 0.3, 0.6), ST), B((1, 0, 15), (1.4, 0.3, 16), ST), B((6, 0, 0.6), (6.4, 0.3, 1.5), ST)]
    block("straw_bale", "Straw Bale", [bale], shape=(0.5, 0, 1.5, 15.5, 12.5, 14.5))
