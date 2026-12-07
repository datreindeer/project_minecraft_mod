"""The castle's yards: the timber rail of the tilt yard and the paddock with its corner, gate and end post, the banner
mast, hay, the horse trough, the quintain and the stand of practice weapons. Everything faces north (front to z = 0);
left is west (x = 0). The textures are this file's own (``yard_``): timber with its grain along (``_h``) or up (``_v``)
a beam, so a beam is made by ``beam`` with the grain following it and end grain on its ends."""
import math
import random

from PIL import Image

from castle_furniture_hall import flat, mirror

NS, WE, UD = ("north", "south"), ("west", "east"), ("down", "up")
SIDES = NS + WE


# ---------------------------------------------------------------- textures

def _tex(fn, seed, noise=4):
    """fn(x, y, rng) -> a colour."""
    rng = random.Random(seed)
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            n = rng.randint(-noise, noise)
            img.putpixel((x, y), tuple(max(0, min(255, int(v) + n)) for v in fn(x, y, rng)) + (255,))
    return img


def _grain(base, dark, light, crack):
    """Weathered timber, the grain along x: long streaks, a check here and there, a knot."""
    def fn(x, y, r):
        g = math.sin(y * 2.4 + math.sin(x * 0.45) * 1.3) + math.sin(y * 0.9 + x * 0.15)
        c = light if g > 1.1 else dark if g < -1.2 else base
        if y in (5, 12) and (x + y * 3) % 11 < 5:
            c = crack
        if (x - 11) ** 2 + (y - 8) ** 2 <= 1:
            c = crack if (x, y) == (11, 8) else dark
        return c
    return fn


def _rings(base, dark, light):
    def fn(x, y, r):
        d = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5
        c = (light, base, dark, base)[int(d * 1.4) % 4]
        if x == 8 and y < 7 or (x in (0, 15) or y in (0, 15)):
            c = dark
        return c
    return fn


def _iron(x, y, r):
    c = (34, 36, 46)
    if y % 4 == 0:
        c = (66, 70, 86)
    elif y % 4 == 3:
        c = (16, 17, 22)
    if x % 4 == 2 and y % 4 == 1:
        c = (104, 110, 128)               # a rivet
    if (x * 3 + y * 5) % 19 == 0:
        c = (88, 62, 46)                  # rust
    return c


def _stone(x, y, r):
    g = math.sin(x * 0.9 + y * 0.4) + math.sin(y * 1.3 - x * 0.5)
    c = (220, 213, 196) if g > 1.2 else (190, 182, 164) if g < -1.3 else (206, 198, 180)
    if (x * 7 + y * 13) % 41 == 0:
        c = (168, 160, 144)
    return c


def _ashlar(x, y, r):
    c = _stone(x, y, r)
    if y % 4 == 3 or (x + (y // 4) * 5) % 8 == 0:
        c = (144, 136, 120)
    elif y % 4 == 0:
        c = (232, 227, 214)
    return c


def _gilt(x, y, r):
    t = (x + y * 0.7) % 8
    c = (255, 238, 160) if t < 1.2 else (228, 186, 84) if t < 5 else (176, 130, 46)
    if y % 8 == 7:
        c = (140, 98, 34)
    return c


def _blue(x, y, r):
    c = (40, 62, 148) if (x + y // 3) % 5 else (58, 86, 180)
    if (x * 5 + y * 3) % 23 == 0:
        c = (96, 80, 62)                  # the paint chipped to the wood
    elif y % 8 == 7:
        c = (26, 40, 104)
    return c


STRAW = ((214, 180, 88), (190, 152, 66), (236, 208, 122), (158, 122, 50), (120, 90, 38))


def _bale(x, y, r):
    """Pressed straw, the stalks lying along x: each row its own run of shades, broken stalks, dark gaps."""
    row = random.Random(y * 131 + (x + y * 5) // 6)
    c = STRAW[row.choice((0, 0, 1, 1, 2, 3))]
    if (x * 7 + y * 11) % 29 == 0:
        c = STRAW[4]
    return c


def _stubs(x, y, r):
    """The cut ends of the stalks: a stipple of pale ends and dark hollows."""
    return STRAW[4] if (x * 3 + y * 7) % 5 == 0 else r.choice(STRAW[:4])


def _loose(x, y, r):
    """Straw thrown anyhow: short stalks every way."""
    cell = (x // 4) * 7 + (y // 4) * 13
    lay = random.Random(cell).randrange(3)                 # a patch of stalks lying along, up or aslant
    stalk = (y, x, x + y)[lay]
    return random.Random(cell * 31 + stalk).choice(STRAW if (x + y * 3) % 7 else STRAW[3:])


def _ears(x, y, r):
    """Heads of corn standing up: chevrons of grain, awns between."""
    k = (y + abs(x % 4 - 1) * 2) % 4
    c = ((236, 202, 104), (204, 160, 62), (166, 122, 44), (248, 226, 150))[k]
    if x % 4 == 3:
        c = (132, 98, 40)
    return c


def _twine(x, y, r):
    return ((150, 108, 66), (112, 78, 46), (182, 140, 90))[(x + y) % 3]


def _rope(x, y, r):
    return ((212, 184, 130), (170, 138, 90), (120, 94, 60))[(x + y * 2) % 3]


def _water(x, y, r):
    g = math.sin(x * 0.8 + math.sin(y * 0.9) * 1.6) + math.sin(y * 1.3 + x * 0.3)
    c = (190, 220, 240) if g > 1.5 else (104, 156, 206) if g > 0.7 else (30, 70, 132) if g < -1.2 else (50, 100, 166)
    if (x, y) in ((3, 4), (4, 4), (11, 10), (12, 11)):
        c = (206, 180, 96)                # a straw afloat
    return c


def _sack(x, y, r):
    c = (176, 148, 100) if (x + y) % 2 else (148, 120, 78)
    if x % 4 == 0 and y % 4 == 0:
        c = (204, 180, 132)
    if x == 9 and y % 3:
        c = (90, 66, 40)                  # the seam
    if 2 <= x <= 5 and 9 <= y <= 12:
        c = (128, 102, 70) if (x in (2, 5) or y in (9, 12)) else (196, 168, 120)   # a patch
    return c


def _shield(x, y, r):
    """The quintain's heater: quartered blue and gold, a gold border, a boss, a tower and a chevron in the quarters."""
    blue, gold, lite, deep, dgold = (40, 62, 150), (232, 190, 80), (255, 238, 160), (22, 34, 92), (160, 116, 40)
    if x in (0, 15) or y in (0, 15):
        return dgold
    if x in (1, 14) or y == 1:
        return lite
    if (x - 7.5) ** 2 + (y - 7.5) ** 2 < 5:
        return (70, 74, 90) if (x - 7.5) ** 2 + (y - 7.5) ** 2 > 1.5 else (150, 156, 170)
    lx, ly = x % 8, y % 8
    if (x < 8) == (y < 8):                # blue, a gold cross-let
        if (lx, ly) in ((4, 3), (3, 4), (4, 4), (5, 4), (4, 5), (4, 6)):
            return gold
        return deep if x in (7, 8) or y in (7, 8) or (x + y * 2) % 7 == 0 else blue
    return dgold if (x - y) % 4 == 0 else gold   # gold, hatched


def _round(x, y, r):
    """The round practice shield: boards, a blue field with a gold cross, an iron rim and boss."""
    d = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5
    if d > 6.6:
        return (30, 32, 40) if (x + y) % 3 else (78, 82, 98)
    if d < 1.6:
        return (160, 166, 180)
    if d < 2.6:
        return (58, 62, 76)
    if abs(x - 7.5) < 1.5 or abs(y - 7.5) < 1.5:
        return (232, 190, 80) if (x + y) % 4 else (176, 130, 46)
    return (26, 40, 104) if x % 4 == 0 else (40, 62, 150)


def _textures():
    dk = _tex(_grain((80, 58, 42), (52, 37, 28), (106, 80, 58), (30, 22, 18)), 201)
    ash = _tex(_grain((198, 168, 120), (160, 128, 86), (222, 196, 150), (118, 90, 58)), 202)
    tar = _tex(_grain((44, 34, 30), (28, 22, 20), (62, 50, 44), (16, 12, 12)), 203)
    bale = _tex(_bale, 204, 5)
    return {"yard_timber_h": dk, "yard_timber_v": dk.transpose(Image.ROTATE_90), "yard_timber_end": _tex(_rings((96, 72, 52), (56, 40, 30), (128, 100, 74)), 205),
            "yard_ash_h": ash, "yard_ash_v": ash.transpose(Image.ROTATE_90), "yard_ash_end": _tex(_rings((206, 176, 128), (150, 118, 78), (232, 208, 164)), 206),
            "yard_tar": tar.transpose(Image.ROTATE_90), "yard_iron": _tex(_iron, 207, 3), "yard_stone": _tex(_stone, 208), "yard_ashlar": _tex(_ashlar, 209),
            "yard_shadow": _tex(lambda x, y, r: tuple(v * 0.62 for v in _stone(x, y, r)), 210), "yard_gilt": _tex(_gilt, 211, 3), "yard_blue": _tex(_blue, 212),
            "yard_bale": bale, "yard_sheaf": bale.transpose(Image.ROTATE_90), "yard_stubs": _tex(_stubs, 213, 6), "yard_loose": _tex(_loose, 214, 6),
            "yard_ears": _tex(_ears, 215), "yard_twine": _tex(_twine, 216), "yard_rope": _tex(_rope, 217), "yard_water": _tex(_water, 218, 3),
            "yard_sack": _tex(_sack, 219), "yard_shield": _tex(_shield, 220, 3), "yard_round": _tex(_round, 221, 3)}


# ---------------------------------------------------------------- the pieces

def register(F):
    B = F.box
    F.mats.update(_textures())
    IRON, ST, GILT, ROPE, TAR, BLUE, TWINE = "yard_iron", "yard_stone", "yard_gilt", "yard_rope", "yard_tar", "yard_blue", "yard_twine"

    def block(bid, name, parts, **kw):
        F.block(bid, name, [flat(p) for p in parts], **kw)

    def beam(lo, hi, axis, wood="timber"):
        """A timber along an axis: the grain runs with it, end grain on its two ends."""
        h, v, end = (f"yard_{wood}_{s}" for s in ("h", "v", "end"))
        if axis == "x":
            return [B(lo, hi, h, faces=UD + NS), B(lo, hi, end, faces=WE)]
        if axis == "z":
            return [B(lo, hi, v, faces=UD), B(lo, hi, h, faces=WE), B(lo, hi, end, faces=NS)]
        return [B(lo, hi, v, faces=SIDES), B(lo, hi, end, faces=UD)]

    def turn(els, axis, angle, origin):
        """The elements turned as one about a line through origin."""
        els = flat(els if isinstance(els, list) else [els])
        for e in els:
            e["rotation"] = {"origin": [float(v) for v in origin], "axis": axis, "angle": angle}
        return els

    def sq(y0, y1, r, mat, c=8, **kw):
        return B((c - r, y0, c - r), (c + r, y1, c + r), mat, **kw)

    def painted(lo, hi, tex, rect, edge):
        """A board whose north and south faces show rect = (x0, y0, x1, y1) of the model mapped onto the whole texture."""
        x0, y0, x1, y1 = rect
        uv = [(lo[0] - x0) / (x1 - x0) * 16, (y1 - hi[1]) / (y1 - y0) * 16, (hi[0] - x0) / (x1 - x0) * 16, (y1 - lo[1]) / (y1 - y0) * 16]
        return [B(lo, hi, tex, faces=NS, uv={"north": uv, "south": uv}), B(lo, hi, edge, faces=UD + WE)]

    def ring(x, y0, y1, z, t=0.5, w=3, mat=IRON):
        """A ring hanging flat against a north face at z: w wide, from y0 to y1."""
        return [B((x - w / 2, y1 - t, z - t), (x + w / 2, y1, z), mat), B((x - w / 2, y0, z - t), (x + w / 2, y0 + t, z), mat),
                B((x - w / 2, y0 + t, z - t), (x - w / 2 + t, y1 - t, z), mat), B((x + w / 2 - t, y0 + t, z - t), (x + w / 2, y1 - t, z), mat)]

    # ---------------------------------------------------------------- the rail (runs east-west)
    def post(x, z, w=3, h=13, peg=()):
        """A square post: a tarred foot, an iron band under a chamfered cap; a peg through it at each height in peg."""
        els = [beam((x, 0, z), (x + w, h, z + w), "y"),
               B((x - 0.25, 0, z - 0.25), (x + w + 0.25, 2, z + w + 0.25), TAR), B((x - 0.1, 2, z - 0.1), (x + w + 0.1, 2.75, z + w + 0.1), TAR),
               beam((x + 0.5, h, z + 0.5), (x + w - 0.5, h + 0.75, z + w - 0.5), "y"), beam((x + 1, h + 0.75, z + 1), (x + w - 1, h + 1.25, z + w - 1), "y"),
               B((x - 0.25, h - 1.5, z - 0.25), (x + w + 0.25, h - 0.5, z + w + 0.25), IRON),
               B((x + w / 2 - 0.3, h - 1.3, z - 0.4), (x + w / 2 + 0.3, h - 0.7, z + w + 0.4), "iron"),           # the band's bolt
               B((x - 0.4, h - 1.3, z + w / 2 - 0.3), (x + w + 0.4, h - 0.7, z + w / 2 + 0.3), "iron")]
        els += [beam((x + w / 2 - 0.4, y - 0.4, z - 0.35), (x + w / 2 + 0.4, y + 0.4, z + w + 0.35), "z", "ash") for y in peg]
        return els

    def bars(x0, x1):
        return [beam((x0, 8.5, 7.25), (x1, 11, 8.75), "x"), beam((x0, 11, 7.6), (x1, 11.4, 8.4), "x"),             # the top bar, its back rounded
                beam((x0, 3.5, 7.25), (x1, 6, 8.75), "x")]

    def rail(left, right):
        xs = (1, 12) if left and right else (1,) if left else (12,) if right else (6.5,)
        els = bars(0, 16) + [post(x, 6.5, peg=(9.75, 4.75)) for x in xs]
        if not (left or right):                                                                                    # the bars scarfed over the post
            els += [B((5.5, 8.4, 7.15), (6.25, 11.1, 8.85), IRON), B((9.75, 3.4, 7.15), (10.5, 6.1, 8.85), IRON)]
        return els
    block("castle_rail", "Castle Rail", [rail(True, True), rail(True, False), rail(False, False), rail(False, True)], shape=(0, 0, 6, 16, 16, 10))

    # ---------------------------------------------------------------- the rail's corner, gate and end post
    corner = [post(6, 6, w=4, h=14, peg=()),
              beam((0, 8.5, 7.25), (6, 11, 8.75), "x"), beam((0, 11, 7.6), (6, 11.4, 8.4), "x"), beam((0, 3.5, 7.25), (6, 6, 8.75), "x"),      # the rail west
              beam((7.25, 8.5, 10), (8.75, 11, 16), "z"), beam((7.6, 11, 10), (8.4, 11.4, 16), "z"), beam((7.25, 3.5, 10), (8.75, 6, 16), "z"),  # the rail south
              [beam((5.65, y - 0.4, 7.6), (10.35, y + 0.4, 8.4), "x", "ash") for y in (4.75,)],                      # the pegs through the tenons
              [beam((7.6, y - 0.4, 5.65), (8.4, y + 0.4, 10.35), "z", "ash") for y in (9.75,)],
              B((5.75, 5.75, 5.75), (10.25, 6.75, 10.25), IRON),                                                   # a second band, an iron cap
              B((6.75, 15.25, 6.75), (9.25, 15.75, 9.25), IRON), B((7.5, 15.75, 7.5), (8.5, 16.5, 8.5), IRON)]

    def gate(swung):
        """The field gate in its own measures (u along it from the hinge, y, w through it; north is -w), hung shut across
        the block or swung open to the north about the hinge post."""
        def put(u0, y0, w0, u1, y1, w1):
            return ((1.5 + w0, y0, 6 - u1), (1.5 + w1, y1, 6 - u0)) if swung else ((3.25 + u0, y0, 8 + w0), (3.25 + u1, y1, 8 + w1))

        def g(u0, y0, w0, u1, y1, w1, mat):
            lo, hi = put(u0, y0, w0, u1, y1, w1)
            if mat in ("x", "y"):
                return beam(lo, hi, ("z" if swung else "x") if mat == "x" else "y")
            return B(lo, hi, mat)
        els = [post(0, 6.5, h=14), post(14, 7, w=2, h=12),                                                         # the hanging post, the clapping post
               B((14.25, 8.4, 6.5), (15.75, 10.4, 7), IRON), B((14.6, 9, 6.2), (15.4, 9.8, 6.5), "steel"),         # the keeper on it
               g(0, 1.5, -0.75, 1.5, 14, 0.75, "y"), g(9, 1.5, -0.75, 10.5, 13, 0.75, "y"),                        # the stiles
               g(1.5, 11, -0.6, 9, 12.75, 0.6, "x"), g(1.5, 6.75, -0.5, 9, 8, 0.5, "x"), g(1.5, 2.5, -0.6, 9, 4.25, 0.6, "x")]
        lo, hi = put(0.1, 7.05, -0.45, 9.65, 8.2, 0.45)                                                            # the brace, hinge foot to latch head
        mid = put(4.875, 7.625, 0, 4.875, 7.625, 0)[0]
        els += turn(beam(lo, hi, "z" if swung else "x"), "x" if swung else "z", 45, mid)
        for y in (11.45, 2.95):                                                                                    # strap hinges, their knuckles on the post
            els += [g(-0.6, y, -0.9, 5, y + 0.85, -0.75, IRON), g(5, y - 0.25, -0.9, 5.7, y + 1.1, -0.75, IRON), g(-0.7, y - 0.2, -1, 0.1, y + 1.05, 1, IRON),
                    g(1.2, y + 0.15, -1.05, 1.8, y + 0.7, -0.9, "steel"), g(3.6, y + 0.15, -1.05, 4.2, y + 0.7, -0.9, "steel")]
        els += [g(7.2, 9, -1.15, 11.3, 9.65, -0.75, IRON), g(8.9, 8.5, -1.25, 9.4, 10.15, -0.75, IRON), g(7.4, 8.5, -1.25, 7.9, 10.15, -0.75, IRON),   # the latch
                g(7.9, 9.65, -1.15, 8.5, 10.6, -0.85, IRON)]
        els += [g(u, y, -0.85, u + 0.6, y + 0.6, 0.85, "yard_ash_end") for u, y in ((0.45, 11.6), (0.45, 3.1), (9.45, 11.6), (9.45, 3.1), (9.45, 7.1))]   # pegs
        return els
    end_post = [post(5.5, 5.5, w=5, h=14), B((4.5, 0, 4.5), (11.5, 1, 11.5), ST), B((5.25, 5, 5.25), (10.75, 6, 10.75), IRON),
                B((7.5, 9.6, 4.6), (8.5, 10.6, 5.5), IRON), ring(8, 6.4, 10, 5.1, w=3.5),                          # a staple, the ring hanging in it
                B((6.5, 15.25, 6.5), (9.5, 15.75, 9.5), IRON), B((7.4, 15.75, 7.4), (8.6, 16.75, 8.6), GILT)]
    block("castle_rail_corner", "Castle Rail Corner", [corner, gate(False), gate(True), end_post], shape=(0, 0, 6, 16, 16, 10))

    # ---------------------------------------------------------------- the mast: foot, shaft, banded shaft, top
    def pole(y0, y1, r):
        return beam((8 - r, y0, 8 - r), (8 + r, y1, 8 + r), "y")

    def rope(y0, y1):
        return B((7.65, y0, 4.7), (8.35, y1, 5.3), ROPE)

    def faces4(a, y0, b, y1, depth, r, mat):
        """A panel a..b wide on each of the four faces of a square of half-width r, standing out by depth."""
        return [B((a, y0, 8 - r - depth), (b, y1, 8 - r), mat), B((a, y0, 8 + r), (b, y1, 8 + r + depth), mat),
                B((8 - r - depth, y0, a), (8 - r, y1, b), mat), B((8 + r, y0, a), (8 + r + depth, y1, b), mat)]
    mast_foot = [sq(0, 1.5, 7, ST), sq(1.5, 5, 6, "yard_ashlar"), sq(5, 6, 5, ST), sq(6, 7, 4, ST),
                 faces4(5.5, 2.25, 10.5, 4.25, 0.25, 6, "yard_shadow"), faces4(7, 2.75, 9, 3.75, 0.4, 6, GILT),   # a sunk field, a gilt boss
                 sq(7, 9, 3.25, IRON), sq(9, 9.6, 2.85, IRON), faces4(7.4, 7.6, 8.6, 8.4, 0.2, 3.25, GILT),        # the collar, its studs
                 pole(9.6, 12, 2.5), sq(12, 13, 2.75, IRON), pole(13, 16, 2),
                 rope(10.4, 16), B((7.3, 9.8, 4.45), (8.7, 10.9, 5.45), ROPE),                                     # the halyard made fast
                 B((7.5, 9.9, 4), (8.5, 10.5, 4.75), IRON), ring(8, 6.9, 10.1, 4.5, t=0.6, w=3, mat=ROPE)]         # on a hook: the spare coiled
    mast_shaft = [pole(0, 16, 2), rope(0, 16), sq(3.5, 4.25, 2.2, IRON),
                  B((7.2, 11, 4.5), (8.8, 11.7, 6), IRON), B((7.2, 3.6, 4.5), (8.8, 4.2, 6), IRON)]                # eyes the halyard runs in
    mast_band = [pole(0, 16, 2), rope(0, 16),
                 sq(11.5, 12, 2.3, GILT), sq(12, 14.5, 2.5, BLUE), sq(14.5, 15, 2.3, GILT), sq(12.9, 13.6, 2.7, GILT),   # the band: blue between gilt
                 faces4(7.4, 12.2, 8.6, 14.3, 0.3, 2.5, GILT),
                 B((7.5, 5.5, 5.3), (8.5, 6.6, 6), IRON), B((7.4, 3.8, 3.9), (8.6, 8.3, 4.6), IRON),               # the cleat: a stem, its horns
                 B((7, 5.3, 3.7), (9, 6, 5.5), ROPE), B((7.1, 6.1, 3.75), (8.9, 6.7, 5.45), ROPE),                 # turns of the halyard on it
                 ring(8, 0.6, 5.4, 3.7, t=0.6, w=3, mat=ROPE)]
    mast_top = [pole(0, 5, 2), sq(5, 6, 2.4, GILT), pole(6, 12, 1.5), rope(0, 10.5),
                beam((2, 8, 7.4), (14, 9.2, 8.6), "x"), sq(7.8, 9.4, 1.8, IRON),                                   # the crossarm, strapped to the pole
                B((1.4, 7.7, 7.1), (2.3, 9.5, 8.9), GILT), B((13.7, 7.7, 7.1), (14.6, 9.5, 8.9), GILT),
                B((3.6, 7.2, 7.7), (4.2, 8, 8.3), IRON), B((11.8, 7.2, 7.7), (12.4, 8, 8.3), IRON),                # eyes for a banner's lashings
                B((7.6, 11, 5.6), (8.4, 11.6, 6.5), IRON), B((7.3, 9.8, 4.3), (8.7, 12, 5.7), IRON),               # the pulley: bracket, block, sheave
                B((7.1, 10.4, 4.6), (8.9, 11.4, 5.4), GILT),
                sq(12, 12.75, 2, GILT), sq(12.75, 13.5, 1.25, GILT),                                               # the finial: a ball
                sq(13.5, 14.25, 1.5, GILT), sq(14.25, 15, 2.25, GILT), sq(15, 16.75, 2.75, GILT), sq(16.75, 17.5, 2.25, GILT), sq(17.5, 18.25, 1.5, GILT),
                sq(18.25, 19, 0.75, GILT), B((6, 19, 7.5), (10, 19.75, 8.5), GILT),                                # and a spear
                B((6.75, 19.75, 7.6), (9.25, 22, 8.4), GILT), B((7.25, 22, 7.6), (8.75, 23.25, 8.4), GILT), B((7.7, 23.25, 7.7), (8.3, 24.5, 8.3), GILT),
                B((7.6, 19.75, 7.4), (8.4, 22.5, 8.6), GILT)]
    block("castle_mast", "Castle Mast", [mast_foot, mast_shaft, mast_band, mast_top], shape=(5, 0, 5, 11, 16, 11))

    # ---------------------------------------------------------------- hay
    def bale(y):
        def s(lo, hi):
            return [B(lo, hi, "yard_bale", faces=UD + NS), B(lo, hi, "yard_stubs", faces=WE)]
        els = [s((1.5, y, 3.5), (14.5, y + 7.5, 12.5)), s((2.5, y + 7.5, 4.5), (13.5, y + 8, 11.5)),               # the bale, its crown
               s((2, y + 1, 3.1), (14, y + 6.5, 3.5)), s((2, y + 1, 12.5), (14, y + 6.5, 12.9)),                   # bulging between the bands
               s((1, y + 1.5, 4.5), (1.5, y + 6, 11.5)), s((14.5, y + 1.5, 4.5), (15, y + 6, 11.5))]
        els += [B((x, y, 2.95), (x + 0.5, y + 8.15, 13.05), TWINE) for x in (4.5, 11)]                             # two bands of twine
        els += [B((4.3, y + 5, 2.75), (5.2, y + 5.8, 3.1), TWINE)]                                                 # a knot
        els += [s((0.3, y + 3, 6), (1, y + 3.5, 9)), s((15, y + 4.5, 7.5), (15.8, y + 5, 10.5)), s((6, y + 8, 6), (9.5, y + 8.4, 6.6)),   # stalks working loose
                s((0.5, y + 5, 9.5), (1, y + 5.4, 11)), s((15, y + 2, 5), (15.5, y + 2.4, 7))]
        return els

    def litter(spots):
        return [B((x, 0, z), (x + w, 0.2, z + d), "yard_loose", faces=("up",) + SIDES) for x, z, w, d in spots]
    hay1 = bale(0) + litter(((0, 0.5, 5, 2), (9, 13.5, 6, 2), (12, 1, 3.5, 1.5)))
    hay2 = bale(0) + turn(bale(8), "y", 22.5, (8, 8, 8)) + litter(((0, 0.5, 5, 2), (10, 14, 5, 1.5)))
    heap = [B(lo, hi, "yard_loose") for lo, hi in (((1, 0, 1.5), (15, 3, 14.5)), ((2, 3, 2.5), (14, 5.5, 13.5)), ((3.5, 5.5, 3.5), (12.5, 7.5, 12)), ((5, 7.5, 5), (11, 9, 10.5)),
                                                   ((6.5, 9, 6.5), (9.5, 10, 9.5)), ((0, 0, 4), (1, 1.5, 11)), ((4, 0, 0.5), (12, 1.5, 1.5)), ((15, 0, 5.5), (16, 2, 12)),
                                                   ((5, 0, 14.5), (13, 1.5, 15.5)), ((1.5, 3, 5), (2, 4.5, 10)), ((4, 3, 1.9), (11, 4.5, 2.5)), ((12.5, 5.5, 6), (13.2, 6.5, 10)))]
    heap += [turn(B(lo, hi, "yard_bale"), "y", a, o) for lo, hi, a, o in (                                         # stalks sticking out every way
        ((0.5, 5.5, 6), (5, 5.9, 6.5), 22.5, (3.5, 5.5, 6.25)), ((9, 7.5, 9), (14, 7.9, 9.5), -22.5, (11, 7.5, 9.25)), ((9, 3, 1.6), (15.5, 3.4, 2.1), 22.5, (12, 3, 2)),
        ((3.8, 9, 6), (8, 9.4, 6.5), 45, (6.5, 9, 6.25)), ((-0.5, 0, 12), (3, 0.4, 12.5), 45, (1.5, 0, 12)), ((4, 3, 12.6), (10, 3.4, 13.1), -22.5, (7, 3, 13)))]
    fork = turn([beam((8.6, 11, 7.6), (9.4, 26, 8.4), "y", "ash"), beam((8.3, 23.5, 7.5), (9.7, 24.2, 8.5), "y", "ash"),   # the pitchfork: shaft, a grip's swell
                 B((8.35, 10, 7.4), (9.65, 11.6, 8.6), IRON), B((6.6, 9.4, 7.6), (11.4, 10.1, 8.4), "steel"),      # the socket, the head
                 [B((x, 4.5, 7.7), (x + 0.6, 9.4, 8.3), "steel") for x in (6.6, 8.7, 10.8)]], "z", 22.5, (9, 6, 8))
    def sheaf(k):
        """A sheaf standing at the north side and leaning in to the middle, turned k quarter turns."""
        def b(lo, hi, mat):
            def p(x, z):
                return ((x, z), (16 - z, x), (16 - x, 16 - z), (z, 16 - x))[k]
            (xa, za), (xb, zb) = p(lo[0], lo[2]), p(hi[0], hi[2])
            return B((min(xa, xb), lo[1], min(za, zb)), (max(xa, xb), hi[1], max(za, zb)), mat)
        els = [b((6.25, 0, 1), (9.75, 11, 4), "yard_sheaf"), b((5.9, 0, 0.65), (10.1, 1.5, 4.35), "yard_stubs"),   # the stalks, the butt spread
               b((6.1, 6.25, 0.85), (9.9, 7, 4.15), TWINE), b((7.5, 5.9, 0.6), (8.5, 6.6, 0.85), TWINE),           # the band and its knot
               b((5.75, 11, 0.5), (10.25, 13.25, 4.5), "yard_ears"), b((6.5, 13.25, 1.25), (9.5, 15, 3.75), "yard_ears"),   # the ears
               b((5.25, 12, 1.5), (5.75, 14, 3.5), "yard_ears"), b((10.25, 11.5, 1.5), (10.75, 13.75, 3.5), "yard_ears")]
        return turn(els, "xzxz"[k], (22.5, 22.5, -22.5, -22.5)[k], ((8, 0, 2.5), (13.5, 0, 8), (8, 0, 13.5), (2.5, 0, 8))[k])
    stook = [sheaf(k) for k in range(4)] + [B((6.5, 0, 6.5), (9.5, 9, 9.5), "yard_sheaf"), B((6.25, 9, 6.25), (9.75, 11, 9.75), "yard_ears")]
    stook += litter(((0, 12, 3, 3), (12.5, 0.5, 3, 2.5), (0.5, 1, 2.5, 2), (13, 13, 2.5, 2.5)))
    block("castle_hay", "Castle Hay", [hay1, hay2, heap + fork, stook], shape=(1, 0, 1, 15, 12, 15))

    # ---------------------------------------------------------------- the horse trough (runs east-west)
    def foot(x):
        return [B((x, 0, 2.75), (x + 3, 2, 13.25), ST), B((x + 0.25, 2, 5), (x + 2.75, 3, 11), ST),                # a stone cradle
                B((x + 0.25, 2, 3), (x + 2.75, 4.4, 4), ST), B((x + 0.25, 2, 12), (x + 2.75, 4.4, 13), ST),
                B((x + 0.9, 0.5, 2.6), (x + 2.1, 1.5, 2.75), "yard_shadow"), B((x + 0.9, 0.5, 13.25), (x + 2.1, 1.5, 13.4), "yard_shadow")]

    def trough_end():
        """The east end: the log's butt left solid, hooped with iron against splitting, a bung."""
        return [beam((14, 4.5, 5), (15.5, 10, 11), "x"),
                B((13, 2.85, 3.35), (13.75, 3, 12.65), IRON), B((13, 3, 3.35), (13.75, 10, 3.5), IRON), B((13, 3, 12.5), (13.75, 10, 12.65), IRON),
                B((13, 10, 3.35), (13.75, 10.15, 5.1), IRON), B((13, 10, 10.9), (13.75, 10.15, 12.65), IRON), B((13, 3, 4), (13.75, 4.5, 4.5), IRON, faces=NS + UD),
                beam((15.5, 5.5, 7.5), (16.2, 6.5, 8.5), "x", "ash"), foot(9.5)]

    def bucket():
        """A staved bucket hung by its bail from a hook over the rim."""
        return [B((10.25, 2.5, 0.4), (13.75, 6.5, 3.3), "yard_ash_v", faces=SIDES + ("down",)), B((10.25, 2.5, 0.4), (13.75, 6.5, 3.3), "yard_ash_end", faces=("up",)),
                B((10.75, 6.3, 0.9), (13.25, 6.52, 2.8), "yard_water", faces=("up",)),
                B((10.1, 3, 0.25), (13.9, 3.5, 3.45), IRON), B((10.1, 5.4, 0.25), (13.9, 5.9, 3.45), IRON),        # its hoops
                B((9.9, 5.5, 1.55), (10.3, 8.8, 2.15), IRON), B((13.7, 5.5, 1.55), (14.1, 8.8, 2.15), IRON), B((9.9, 8.4, 1.55), (14.1, 8.8, 2.15), IRON),   # the bail
                B((11.6, 10, 1.5), (12.4, 10.5, 5.2), IRON), B((11.6, 8.8, 1.5), (12.4, 10, 2.2), IRON), B((11.6, 8.3, 4.6), (12.4, 10, 5.2), IRON)]        # the hook

    def trough(left, right):
        x0, x1 = (0.5 if left else 0), (15.5 if right else 16)
        els = [beam((x0, 3, 4.5), (x1, 5, 11.5), "x"), beam((x0, 3.5, 4), (x1, 4.5, 4.5), "x"), beam((x0, 3.5, 11.5), (x1, 4.5, 12), "x"),   # the log's belly
               beam((x0, 4.5, 3.5), (x1, 10, 5), "x"), beam((x0, 4.5, 11), (x1, 10, 12.5), "x"),                   # its walls
               B((x0, 5, 5), (x1, 8.75, 11), "yard_water", faces=("up",)),
               B((x0, 8.75, 5), (x1, 9.1, 5.2), TAR, faces=("up", "south")), B((x0, 8.75, 10.8), (x1, 9.1, 11), TAR, faces=("up", "north"))]   # the wet line
        if right:
            els += trough_end()
        if left:
            els += mirror(trough_end())
        if not (left or right):
            els += foot(6.5)
        if right:
            els += bucket()
        return els
    block("castle_trough", "Castle Trough", [trough(True, True), trough(True, False), trough(False, False), trough(False, True)], shape=(0, 0, 3, 16, 10, 13))

    # ---------------------------------------------------------------- the quintain: two blocks tall
    q_low = [beam((0, 0, 6.5), (16, 2.5, 9.5), "x"), beam((6.5, 0, 0), (9.5, 2.3, 16), "z"),                       # the cross foot, halved together
             beam((6, 0, 6), (10, 16, 10), "y"),
             turn(beam((-0.2, 4.4, 7.25), (7.2, 5.6, 8.75), "x"), "z", 45, (3.5, 5, 8)), turn(beam((8.8, 4.4, 7.25), (16.2, 5.6, 8.75), "x"), "z", -45, (12.5, 5, 8)),   # the struts
             turn(beam((7.25, 4.4, -0.2), (8.75, 5.6, 7.2), "z"), "x", -45, (8, 5, 3.5)), turn(beam((7.25, 4.4, 8.8), (8.75, 5.6, 16.2), "z"), "x", 45, (8, 5, 12.5)),
             [B((x, 0, 6.35), (x + 0.9, 2.65, 9.65), IRON) for x in (0.6, 14.5)], [B((6.35, 0, z), (9.65, 2.45, z + 0.9), IRON) for z in (0.6, 14.5)],   # straps on the feet
             B((5.75, 9.5, 5.75), (10.25, 10.5, 10.25), IRON), B((5.75, 2.5, 5.75), (10.25, 3.25, 10.25), IRON),
             [beam((x, 7.1, 7.6), (x + 0.5, 7.9, 8.4), "x", "ash") for x in (5.5, 10)], [beam((7.6, 7.1, z), (8.4, 7.9, z + 0.5), "z", "ash") for z in (5.5, 10)]]
    SH = (-15, 1, -6, 12.5)
    q_high = [beam((6, 0, 6), (10, 6.5, 10), "y"), B((5.75, 2, 5.75), (10.25, 3, 10.25), IRON),
              sq(6.5, 7, 2.75, IRON), sq(9.5, 10, 1.75, IRON), sq(10, 11.5, 1, GILT), sq(11.5, 12.25, 0.5, GILT),  # the pivot: plate, washer, the pin's head
              beam((-13, 7, 7), (28, 9.5, 9), "x"), beam((3, 6.9, 6.75), (13, 9.6, 9.25), "x"),                     # the arm, thickened at the pin
              B((3.5, 6.75, 6.6), (4.5, 9.75, 9.4), IRON), B((11.5, 6.75, 6.6), (12.5, 9.75, 9.4), IRON),
              B((-13.6, 6.75, 6.75), (-12.8, 9.75, 9.25), GILT), B((27.8, 6.75, 6.75), (28.6, 9.75, 9.25), GILT),
              B((16, 6.85, 6.85), (19.5, 9.65, 9.15), BLUE), B((15.5, 6.8, 6.8), (16, 9.7, 9.2), GILT), B((19.5, 6.8, 6.8), (20, 9.7, 9.2), GILT),
              painted((-15, 5, 6.2), (-6, 12.5, 7), "yard_shield", SH, BLUE), painted((-14, 3.5, 6.2), (-7, 5, 7), "yard_shield", SH, BLUE),     # the shield
              painted((-12.5, 2, 6.2), (-8.5, 3.5, 7), "yard_shield", SH, BLUE), painted((-11.25, 1, 6.2), (-9.75, 2, 7), "yard_shield", SH, BLUE),
              B((-11.4, 6.8, 5.7), (-9.6, 8.6, 6.2), "steel"), B((-10.9, 7.3, 5.4), (-10.1, 8.1, 5.7), GILT),      # its boss
              B((-13.5, 9.9, 6.9), (-12.5, 10.5, 9.2), IRON), B((-8.5, 9.9, 6.9), (-7.5, 10.5, 9.2), IRON),        # straps holding it to the arm
              B((-13.5, 9.5, 8.9), (-12.5, 10.5, 9.2), IRON), B((-8.5, 9.5, 8.9), (-7.5, 10.5, 9.2), IRON),
              B((24.4, 6.6, 6.7), (25.6, 9.9, 9.3), IRON), B((24.6, 2.5, 7.6), (25.4, 6.6, 8.4), ROPE),            # the sandbag on its rope
              B((23.75, 1.5, 6.75), (26.25, 2.5, 9.25), TWINE), B((23.25, 2.5, 6.25), (26.75, 3.25, 9.75), "yard_sack"),
              B((23, -0.5, 6), (27, 1.5, 10), "yard_sack"), B((22.25, -5.5, 5.25), (27.75, -0.5, 10.75), "yard_sack"), B((23, -6.5, 6), (27, -5.5, 10), "yard_sack")]
    block("castle_quintain", "Castle Quintain", [q_low, q_high], shape=(5.5, 0, 5.5, 10.5, 16, 10.5))

    # ---------------------------------------------------------------- the weapon stand
    def lean(els, side):
        """Stood on the ground outside the frame's north (0) or south (1) rail and leant against it."""
        return turn(els, "x", -22.5 if side else 22.5, (8, 0, 15.4 if side else 0.6))

    def sword(x, side):
        z = 15.4 if side else 0.6
        return lean([beam((x - 0.6, 0.4, z - 0.3), (x + 0.6, 9, z + 0.3), "y", "ash"), beam((x - 0.35, 0, z - 0.25), (x + 0.35, 0.4, z + 0.25), "y", "ash"),   # a waster
                     beam((x - 1.25, 9, z - 0.4), (x + 1.25, 9.8, z + 0.4), "x"),
                     B((x - 0.45, 9.8, z - 0.35), (x + 0.45, 12.2, z + 0.35), "leather"), B((x - 0.5, 10.5, z - 0.4), (x + 0.5, 10.8, z + 0.4), TWINE),
                     B((x - 0.7, 12.2, z - 0.45), (x + 0.7, 13.2, z + 0.45), IRON)], side)

    def a_end(x):
        return [turn(beam((x, 0, 1.75), (x + 1.25, 14.6, 3.25), "y"), "x", 22.5, (8, 0, 2.5)), turn(beam((x, 0, 12.75), (x + 1.25, 14.6, 14.25), "y"), "x", -22.5, (8, 0, 13.5)),
                beam((x + 0.1, 3, 5), (x + 1.15, 4.2, 11), "z"),                                                   # the tie between the legs
                B((x - 0.15, 12.4, 6.9), (x + 1.4, 14.7, 9.1), IRON)]                                              # an iron saddle at the head
    cx, cy, zr = 9.75, 3.45, 0.9
    RS = (cx - 3.25, cy - 3.25, cx + 3.25, cy + 3.25)
    rshield = [painted((cx - a, cy - h, zr - 0.3), (cx + b, cy + h, zr + 0.3), "yard_round", RS, IRON)
               for a, b, h in ((1.5, 1.5, 3.25), (2.5, -1.5, 2.5), (-1.5, 2.5, 2.5), (3.25, -2.5, 1.5), (-2.5, 3.25, 1.5))]
    rshield += [B((cx - 0.9, cy - 0.9, zr - 0.8), (cx + 0.9, cy + 0.9, zr - 0.3), "steel"), B((cx - 0.4, cy - 0.4, zr - 1.05), (cx + 0.4, cy + 0.4, zr - 0.8), GILT)]
    spear = [beam((13.2, 0, 0.25), (13.9, 21.5, 0.95), "y", "ash"), B((13.1, 21.5, 0.15), (14, 22.5, 1.05), IRON),   # the spear: shaft, socket, head
             B((12.9, 22.5, 0.35), (14.2, 24.5, 0.85), "steel"), B((13.2, 24.5, 0.4), (13.9, 25.75, 0.8), "steel"), B((13.4, 25.75, 0.45), (13.7, 26.6, 0.75), "steel"),
             B((13.05, 14, 0.1), (14.05, 14.5, 1.1), BLUE), B((13.05, 14.5, 0.1), (14.05, 14.9, 1.1), GILT)]        # a band of the King's colours
    stand = [a_end(0.25), a_end(14.5),
             beam((0, 12.8, 7.25), (16, 14.3, 8.75), "x"),                                                         # the ridge
             beam((0, 6, 3.4), (16, 7.25, 4.4), "x"), beam((0, 6, 11.6), (16, 7.25, 12.6), "x"),                   # the rails the weapons lean on
             [beam((x, 7.25, 3.6), (x + 0.6, 8.25, 4.2), "y", "ash") for x in (1.4, 3.6, 6.5, 12.8, 14.2)],        # pegs keeping them apart
             [beam((x, 7.25, 11.8), (x + 0.6, 8.25, 12.4), "y", "ash") for x in (4.2, 7.7, 11.2)],
             sword(2.6, 0), sword(5.25, 0), lean(rshield, 0), lean(spear, 0),
             sword(6, 1), sword(9.5, 1),
             lean([beam((12.4, 0, 15.1), (13.1, 12, 15.7), "y", "ash"), B((12.2, 9, 14.95), (13.3, 12.5, 15.85), IRON),   # a blunt practice mace
                   B((11.9, 9.8, 14.7), (13.6, 11.7, 16), IRON)], 1)]
    block("castle_weapon_stand", "Castle Weapon Stand", [stand], shape=(0, 0, 1, 16, 15, 15))
