"""The King's great throne: three blocks wide and four tall, in two models (the lower on the dais, the upper two blocks
above it; they meet at the lower's y = 32). Faces north. A stepped marble plinth, the seat between lion-headed arms, a
black stone wall with walnut panels and the velvet field of the tower and crown, four fluted posts carrying a canopy."""
import random

from PIL import Image

FACES = ("down", "up", "north", "south", "west", "east")

GOLD, GOLD_D, GOLD_L = (228, 186, 84), (160, 116, 40), (255, 238, 160)
BLUE, NAVY, SKY = (40, 60, 142), (24, 34, 92), (72, 98, 184)
RED = (168, 34, 44)
ZMID = 10  # the plinth and canopy run z -4..24


def _tex(w, h, f, seed, noise=4):
    rng = random.Random(seed)
    img = Image.new("RGBA", (w, h))
    px = img.load()
    for y in range(h):
        for x in range(w):
            n = rng.randint(-noise, noise)
            px[x, y] = tuple(max(0, min(255, v + n)) for v in f(x, y)) + (255,)
    return img


def _marble():
    rng = random.Random(71)
    img = _tex(16, 16, lambda x, y: (234, 228, 216) if (x * 3 + y * 5) % 7 else (224, 217, 204), 70, 3)
    px = img.load()
    for c, n in (((188, 184, 180), 4), ((206, 200, 192), 3), ((214, 192, 140), 2)):   # grey veins, a few of gold
        for _ in range(n):
            x, y = rng.randint(0, 15), rng.randint(0, 15)
            for _ in range(rng.randint(6, 12)):
                px[x % 16, y % 16] = c + (255,)
                x += rng.choice((1, 1, 0))
                y += rng.choice((1, 0, -1, 1))
    return img


def _stone():
    """Black ashlar: two courses, their joints staggered, each block lit along its top and left."""
    def f(x, y):
        yy, xx = y % 8, (x + (4 if y >= 8 else 0)) % 8
        if yy == 7 or xx == 7:
            return (16, 16, 22)
        if yy == 0 or xx == 0:
            return (66, 68, 82)
        return (40, 40, 50) if (xx + yy) % 5 else (32, 32, 42)
    return _tex(16, 16, f, 72)


def _flute():
    return _tex(16, 16, lambda x, y: ((24, 24, 32), (44, 46, 58), (78, 80, 98), (46, 48, 60))[x % 4], 73, 3)


def _velvet():
    """Buttoned velvet: a trellis of creases, a gold button where they cross, each lozenge lit from the top left."""
    def f(x, y):
        a, b = (x + y) % 8, (x - y) % 8
        if a == 0 and b == 0:
            return GOLD
        if a == 0 or b == 0:
            return NAVY
        return SKY if a in (1, 2) and b in (5, 6, 7) else BLUE
    return _tex(16, 16, f, 74)


def _panel():
    """Two carved walnut panels, each 8 x 16: lozenges with gilt studs, and a pointed arch over a gilt trefoil."""
    base, hi, lo = (88, 56, 36), (128, 88, 56), (48, 30, 20)

    def f(x, y):
        p, lx = x // 8, x % 8
        if lx == 0 or y == 0:
            return hi
        if lx == 7 or y == 15:
            return lo
        if p == 0:
            d = abs(lx - 3.5) + abs(y % 7 - 3.5 + (0.5 if y % 7 > 3 else -0.5))
            cy = (y - 1) % 7
            d = abs(lx - 3.5) + abs(cy - 3)
            return GOLD if d < 1 else lo if d < 2.6 else hi if d < 3.6 else base
        d = abs(lx - 3.5)
        top = 2 + d * 1.6                                   # the arch's line
        if y < top - 1:
            return base if (lx + y) % 3 else lo
        if y < top:
            return hi
        if d > 2.4:
            return hi if lx < 4 else lo                      # its jambs
        if y in (5, 6) and d < 1:
            return GOLD
        if y == 7 and d < 2:
            return GOLD_D
        return lo if y % 4 == 1 else (66, 42, 28)
    return _tex(16, 16, f, 75, 3)


def _frieze():
    """Four bands, four pixels high, each repeating every four: gilt egg and dart, black stone inlaid with gold lozenges,
    a gilt rope, blue sewn with gold."""
    def f(x, y):
        band, r, c = y // 4, y % 4, x % 4
        if band == 0:
            return GOLD_D if r in (0, 3) else GOLD_L if c in (1, 2) and r in (1, 2) else GOLD_D if c == 3 else GOLD
        if band == 1:
            d = abs(c - 1.5) + abs(r - 1.5)
            return GOLD if d <= 1 else (66, 68, 82) if d <= 2 else (22, 22, 30)
        if band == 2:
            return (GOLD_L, GOLD, GOLD_D, GOLD)[(x + y) % 4]
        return GOLD if (c, r) in ((1, 1), (2, 2), (1, 2), (2, 1)) else NAVY if r == 0 else BLUE
    return _tex(16, 16, f, 76, 3)


def _valance():
    """The canopy's hangings: a gold braid along the top, soft folds, a gold sprig on every lappet (four wide)."""
    def f(x, y):
        if y == 0:
            return GOLD
        if y == 1:
            return GOLD_D
        c = x % 4
        if (y % 5 == 3 and c in (1, 2)) or (y % 5 == 4 and c in (1, 2)) or (y % 5 == 2 and c == 1):
            return GOLD if c == 1 else GOLD_L
        return (NAVY, BLUE, SKY, BLUE)[c]
    return _tex(16, 16, f, 77)


def _device():
    """The velvet field of the back, 16 x 32: the crown over the tower in gold, a border, sprigs below."""
    img = _tex(16, 32, lambda x, y: BLUE if (x + y) % 4 else SKY if (x - y) % 4 == 0 else (46, 68, 152), 78, 3)
    px = img.load()
    for y in range(32):
        for x in range(16):
            e = min(x, y, 15 - x, 31 - y)
            if e < 2:
                px[x, y] = ((GOLD if (x + y) % 3 else GOLD_L) if e == 0 else NAVY) + (255,)
    pal = {"G": GOLD, "g": GOLD_D, "Y": GOLD_L, "n": (14, 20, 56), "r": RED, "w": SKY}
    rows = ["............",
            "..G..YY..G..",   # the crown
            "..GG.GG.GG..",
            "..GGGGGGGGg.",
            "..GrGYYGrGg.",
            "..gggggggg..",
            "............",
            ".YG.YGGg.Gg.",   # the tower
            ".YG.YGGg.Gg.",
            ".YGGGGGGGGg.",
            "..YGGGGGGg..",
            "..YGGnnGGg..",
            "..YGGnnGGg..",
            "..YGGGGGGg..",
            "..YGGGGGGg..",
            "..YGnGGnGg..",
            "..YGGGGGGg..",
            "..YGGGGGGg..",
            "..YGGnnGGg..",
            "..YGnnnnGg..",
            "..YGnnnnGg..",
            ".YGGnnnnGGg.",
            "YGGGGGGGGGGg",
            "............",
            "G....YY....G",   # sprigs behind the King's shoulders
            "....YGGY....",
            "G....YY....G",
            "............"]
    for dy, row in enumerate(rows):
        for dx, ch in enumerate(row):
            if ch != ".":
                px[2 + dx, 2 + dy] = pal[ch] + (255,)
    return img


def register(F):
    F.mats.update({"throne_marble": _marble(), "throne_stone": _stone(), "throne_flute": _flute(), "throne_velvet": _velvet(),
                   "throne_panel": _panel(), "throne_frieze": _frieze(), "throne_valance": _valance(), "throne_device": _device()})
    SWAP = {"west": "east", "east": "west"}
    SIDES = {"x": ("west", "east"), "y": ("down", "up"), "z": ("north", "south")}

    def B(lo, hi, mat, band=None, **kw):
        """F.box, but a box longer than a block is cut at the block lines, so its texture repeats instead of stretching
        (the faces at the cuts left out). band: the frieze's row (0, 4, 8, 12) to run round its sides."""
        if "rot" in kw or "uv" in kw:
            return [F.box(lo, hi, mat, **kw)]
        cuts = [[lo[a]] + [c for c in (0, 16) if lo[a] < c < hi[a] and hi[a] - lo[a] > 16] + [hi[a]] for a in range(3)]
        out = []
        for i in range(len(cuts[0]) - 1):
            for j in range(len(cuts[1]) - 1):
                for k in range(len(cuts[2]) - 1):
                    at = (i, j, k)
                    a, b = tuple(cuts[n][at[n]] for n in range(3)), tuple(cuts[n][at[n] + 1] for n in range(3))
                    faces = [f for f in kw.get("faces", FACES)
                             if not any((f == SIDES[ax][0] and at[n] > 0) or (f == SIDES[ax][1] and at[n] < len(cuts[n]) - 2) for n, ax in enumerate("xyz"))]
                    uv = None
                    if band is not None:
                        uv = {f: (F._uv(a, b, f)[0], band, F._uv(a, b, f)[2], band + min(4, b[1] - a[1])) for f in faces if f not in ("up", "down")}
                    if faces:
                        out.append(F.box(a, b, mat, **{**kw, "faces": tuple(faces), "uv": uv}))
        return out

    def M(lo, hi, mat, **kw):
        """The box and its mirror image east of the middle (x -> 16 - x); west and east faces change places."""
        k2 = dict(kw)
        if "faces" in kw:
            k2["faces"] = tuple(SWAP.get(f, f) for f in kw["faces"])
        if "uv" in kw:
            k2["uv"] = {SWAP.get(f, f): v for f, v in kw["uv"].items()}
        if "rot" in kw:
            ax, ang, o = kw["rot"]
            k2["rot"] = (ax, ang if ax == "x" else -ang, (16 - o[0], o[1], o[2]))
        return B(lo, hi, mat, **kw) + B((16 - hi[0], lo[1], lo[2]), (16 - lo[0], hi[1], hi[2]), mat, **k2)

    def Q(lo, hi, mat):
        """The box at all four corners: mirrored east-west and front-back (z -> 20 - z)."""
        back = ((lo[0], lo[1], 2 * ZMID - hi[2]), (hi[0], hi[1], 2 * ZMID - lo[2]))
        return M(lo, hi, mat) + M(back[0], back[1], mat)

    def tier(x0, z0, y0):
        """A step of the plinth, 2 high, back to z 24: a marble body, a gold fillet, a marble nosing."""
        return [B((x0 + 0.5, y0, z0 + 0.5), (15.5 - x0, y0 + 0.9, 24), "throne_marble"),
                B((x0 + 0.25, y0 + 0.9, z0 + 0.25), (15.75 - x0, y0 + 1.4, 24), "gold"),
                B((x0, y0 + 1.4, z0), (16 - x0, y0 + 2, 24), "throne_marble")]

    def post(y0, y1, bands):
        """A corner post's fluted shaft with its gold bands (front-west corner given, the others follow)."""
        return Q((-14.75, y0, -2.75), (-12.25, y1, -0.25), "throne_flute") + [e for y in bands for e in Q((-15, y, -3), (-12, y + 1, 0), "gold")]

    # ================================================================ the lower part: plinth, seat, arms, the wall's foot
    lo = tier(-16, -4, 0) + tier(-11, -2, 2) + tier(-8.5, 0, 4)
    for y0, z0, z1 in ((0, -4, -2), (2, -2, 0), (4, 0, 4.5)):                       # the blue runner up the steps, gold-edged
        lo += B((3, y0, z0 - 0.1), (13, y0 + 2.1, z1), "velvet_blue", faces=("north", "up", "west", "east"))
        lo += M((2, y0, z0 - 0.14), (3, y0 + 2.14, z1), "gold", faces=("north", "up", "west", "east"))
        lo += M((3.75, y0, z0 - 0.13), (4.25, y0 + 2.13, z1), "gold", faces=("north", "up"))

    lo += Q((-16, 2, -4), (-11, 3.5, 1), "throne_stone")                            # the posts' pedestals
    lo += Q((-15.5, 3.5, -3.5), (-11.5, 8.5, 0.5), "throne_stone")
    lo += Q((-15.75, 3.5, -3.75), (-11.25, 4.25, 0.75), "gold")
    lo += Q((-14.5, 5.25, -3.7), (-12.5, 7.25, -3.5), "gold") + Q((-15.7, 5.25, -2.5), (-15.5, 7.25, -0.5), "gold")   # a boss on each outer face
    lo += Q((-14, 5.75, -3.8), (-13, 6.75, -3.7), "velvet_blue") + Q((-15.8, 5.75, -2), (-15.7, 6.75, -1), "velvet_blue")
    lo += Q((-16, 8.5, -4), (-11, 9.5, 1), "gold")
    lo += Q((-15.25, 9.5, -3.25), (-11.75, 11, 0.25), "throne_stone") + Q((-15, 11, -3), (-12, 11.75, 0), "gold")
    lo += post(11.75, 32, (20, 28))

    lo += [B((-11.5, 4, 20.5), (27.5, 32, 23.5), "throne_stone"),                    # the wall behind the seat
           B((-11.5, 6, 19.75), (27.5, 8.5, 23.75), "throne_marble"), B((-11.5, 8.5, 20), (27.5, 9.25, 23.65), "gold"),
           B((0, 16, 20.2), (16, 32, 20.5), "throne_device", faces=("north",), uv={"north": (0, 8, 16, 16)}),   # the field's lower half
           B((-0.25, 15, 20), (16.25, 16, 20.5), "gold"),
           B((-11.5, 26, 23.5), (27.5, 30, 23.7), "throne_frieze", band=4, faces=("south", "up", "down")),      # the back: an inlaid band, gold lines
           B((-11.5, 25.25, 23.5), (27.5, 26, 23.75), "gold"), B((-11.5, 30, 23.5), (27.5, 30.75, 23.75), "gold"),
           B((4, 11, 23.5), (12, 23, 23.75), "gold"), B((5, 12, 23.75), (11, 22, 23.85), "velvet_blue"),         # and a gold shield
           B((7, 13.5, 23.85), (9, 19, 23.95), "gold"), B((6.25, 19, 23.85), (9.75, 20.5, 23.95), "gold")]
    lo += M((-2.5, 9.25, 23.5), (0, 25.25, 24), "throne_flute") + M((-11.5, 9.25, 23.5), (-9, 25.25, 24), "throne_flute")
    lo += M((-11, 10, 20.2), (-3, 26, 20.5), "throne_panel", faces=("north",), uv={"north": (0, 0, 8, 16)})          # a walnut panel either side
    lo += M((-11, 30, 20.2), (-3, 32, 20.5), "throne_panel", faces=("north",), uv={"north": (8, 14, 16, 16)})        # and the foot of the next
    for x0, x1 in ((-11.5, -11), (-3, -2.5)):                                       # their gold frames
        lo += M((x0, 9.25, 20.1), (x1, 26.75, 20.5), "gold") + M((x0, 29.25, 20.1), (x1, 32, 20.5), "gold")
    for y in (9.25, 26, 29.25):
        lo += M((-11, y, 20.1), (-3, y + 0.75, 20.5), "gold")
    for x in (-9.5, -7, -4.5):                                                      # studs between the panels
        lo += M((x - 0.5, 27.5, 20.3), (x + 0.5, 28.5, 20.5), "gold", rot=("z", 45, (x, 28, 20.4)))
    lo += M((-2.5, 6, 19.5), (0, 32, 20.5), "throne_flute")                          # the pilasters beside the field
    lo += M((-2.75, 19, 19.25), (0.25, 20.5, 20.5), "gold") + M((-2.75, 27, 19.25), (0.25, 28, 20.5), "gold")

    lo += [B((-1, 6, 4.5), (17, 10.5, 20.5), "throne_stone"),                        # the seat
           B((-1.25, 10.5, 4.25), (17.25, 11.5, 20.5), "gold"),
           B((0, 6.25, 4.3), (16, 10.25, 4.5), "throne_frieze", faces=("north",), uv={"north": (0, 4, 16, 8)}),
           B((6, 6.5, 4.1), (10, 10, 4.3), "gold"), B((6.75, 7.25, 3.95), (9.25, 9.25, 4.1), "velvet_blue"),    # the apron's boss: a tower
           B((7.5, 7.25, 3.85), (8.5, 8.75, 3.95), "gold"), B((7.1, 8.75, 3.85), (8.9, 9.1, 3.95), "gold"),
           B((0, 11.5, 5), (16, 14, 19.5), "throne_velvet"),                         # the cushion, piped in gold
           B((-0.15, 11.5, 4.85), (16.15, 12, 19.5), "gold"),
           B((0.5, 14, 5.5), (15.5, 14.5, 19), "throne_velvet")]
    lo += M((-0.5, 10.25, 4.4), (0.6, 12.25, 5.5), "gold") + M((-0.3, 9.25, 4.6), (0.4, 10.25, 5.3), "gold")   # its tassels

    for a, b, m in [                                                                # an arm, and the lion at its end
            ((-6.5, 6, 4), (-1, 8, 20.5), "throne_stone"), ((-6.6, 8, 3.9), (-0.9, 8.6, 20.5), "gold"),
            ((-6, 8.6, 4.5), (-1.5, 17, 20.5), "throne_stone"),
            ((-6.25, 10, 5.5), (-6, 10.5, 19.5), "gold"), ((-6.25, 14.5, 5.5), (-6, 15, 19.5), "gold"),
            ((-7, 17, 3.5), (-0.5, 18, 20.5), "gold"), ((-6, 18, 7), (-1.5, 19, 20), "throne_velvet"),
            ((-6.2, 18, 6.8), (-1.3, 18.4, 20), "gold"),
            ((-5.5, 8.6, 3.25), (-2, 13.5, 4.5), "throne_flute"),                    # the leg under the lion, on its paw
            ((-6.25, 6, 2.25), (-1.25, 8, 4.5), "gold"),
            ((-6.1, 6, 1.5), (-4.9, 7.25, 2.25), "gold"), ((-4.35, 6, 1.5), (-3.15, 7.25, 2.25), "gold"), ((-2.6, 6, 1.5), (-1.4, 7.25, 2.25), "gold"),
            ((-7.25, 13.5, 2.5), (-0.25, 20.5, 4.5), "gold"),                        # the mane
            ((-6.25, 14.5, 0.5), (-1.25, 19.5, 2.5), "gold"),                        # the head
            ((-6.25, 18.3, 0.2), (-1.25, 19, 0.5), "gold"),                          # the brow
            ((-5, 14.5, -0.75), (-2.5, 16.75, 0.5), "gold"),                         # the muzzle
            ((-4.75, 13.5, -0.25), (-2.75, 14.5, 1.5), "gold"),                      # the beard
            ((-4.35, 16.1, -0.95), (-3.15, 16.75, -0.75), "soot"),                   # the nose
            ((-4.75, 14.9, -0.85), (-2.75, 15.3, -0.75), "soot"),                    # the mouth
            ((-5.6, 17.4, 0.3), (-4.8, 18.2, 0.5), "velvet_red"), ((-2.7, 17.4, 0.3), (-1.9, 18.2, 0.5), "velvet_red"),   # ruby eyes
            ((-6.75, 19.5, 1.5), (-5.25, 20.75, 2.5), "gold"), ((-2.25, 19.5, 1.5), (-0.75, 20.75, 2.5), "gold")]:        # the ears
        lo += M(a, b, m)
    lo += M((-6.75, 14, 2.9), (-0.75, 20, 3.6), "gold", rot=("z", 45, (-3.75, 17, 3.25)))                                  # the mane's points
    lo += M((-6.2, 10.5, 6), (-6, 14.5, 19), "throne_frieze", faces=("west",), uv={"west": (0, 4, 13, 8)})                 # the arm's inlaid side
    lo += M((-1.5, 12, 6), (-1.3, 16, 19), "throne_frieze", faces=("east",), uv={"east": (0, 12, 13, 16)})                 # blue and gold within

    # ================================================================ the upper part: the wall's head, capitals, the canopy
    up = post(0, 12, (4,))
    up += Q((-15, 12, -3), (-12, 12.75, 0), "gold") + Q((-15.5, 12.75, -3.5), (-11.5, 15, 0.5), "gold")    # the capitals
    up += Q((-16, 15, -4), (-11, 16, 1), "gold")
    up += Q((-15.7, 13.25, -3.7), (-11.3, 14.25, 0.7), "throne_frieze")                                    # a rope round each
    up += [B((-11.5, 0, 20.5), (27.5, 16, 23.5), "throne_stone"),                                           # the wall
           B((0, 0, 20.2), (16, 16, 20.5), "throne_device", faces=("north",), uv={"north": (0, 0, 16, 8)}),
           B((-11.5, 10, 23.5), (27.5, 14, 23.7), "throne_frieze", band=4, faces=("south", "up", "down")),
           B((-11.5, 9.25, 23.5), (27.5, 10, 23.75), "gold"), B((-11.5, 14, 23.5), (27.5, 14.75, 23.75), "gold")]
    up += M((-2.5, 0, 23.5), (0, 9.25, 24), "throne_flute") + M((-11.5, 0, 23.5), (-9, 9.25, 24), "throne_flute")
    up += M((-11, 0, 20.2), (-3, 14, 20.5), "throne_panel", faces=("north",), uv={"north": (8, 0, 16, 14)})
    for x0, x1 in ((-11.5, -11), (-3, -2.5)):
        up += M((x0, 0, 20.1), (x1, 14.75, 20.5), "gold")
    up += M((-11, 14, 20.1), (-3, 14.75, 20.5), "gold")
    up += M((-2.5, 0, 19.5), (0, 12.5, 20.5), "throne_flute") + M((-2.75, 5, 19.25), (0.25, 6, 20.5), "gold")
    up += M((-2.75, 12.5, 19.25), (0.25, 13.5, 20.5), "gold") + M((-3, 13.5, 19), (0.5, 16, 20.5), "gold")

    up += [B((-15.5, 16, -3.5), (31.5, 17.5, 23.5), "throne_frieze", band=0),                               # the entablature: architrave,
           B((-15.25, 17.5, -3.25), (31.25, 20.5, 23.25), "throne_velvet"),                                 # a blue frieze,
           B((-16, 20.5, -4), (32, 22, 24), "gold"),                                                        # the cornice
           B((-11, 15.95, 1), (27, 16, 20.5), "throne_velvet", faces=("down",)),                            # the canopy's ceiling
           B((4, 15.4, 6), (12, 15.95, 14), "gold"), B((6, 14.9, 8), (10, 15.4, 12), "gold"),               # and the sun at its middle
           B((3, 15.6, 9.25), (13, 15.95, 10.75), "gold"), B((7.25, 15.6, 5), (8.75, 15.95, 15), "gold"),
           B((-13, 22, -1), (29, 24, 21), "throne_velvet"), B((-13.25, 22, -1.25), (29.25, 22.5, 21.25), "gold"),   # the roof, stepped
           B((-9, 24, 3), (25, 26, 17), "throne_velvet"), B((-9.25, 24, 2.75), (25.25, 24.5, 17.25), "gold"),
           B((-3, 26, 5), (19, 27.5, 15), "throne_stone"), B((-3.25, 26, 4.75), (19.25, 26.5, 15.25), "gold"),
           B((3.5, 27.5, 5.5), (12.5, 29.25, 14.5), "gold"),                                                # the crown on it
           B((4.5, 29.25, 6.5), (11.5, 30.5, 13.5), "velvet_red"),
           B((6.75, 30.5, 8.75), (9.25, 31.25, 11.25), "gold"), B((7.4, 31.25, 9.4), (8.6, 32, 10.6), "gold")]
    for x, z in ((3.5, 5.5), (11, 5.5), (3.5, 13), (11, 13), (7.25, 5.5), (7.25, 13), (3.5, 9.25), (11, 9.25)):   # its points
        tall = (x, z) in ((7.25, 5.5), (7.25, 13), (3.5, 9.25), (11, 9.25))
        up += B((x, 29.25, z), (x + 1.5, 31.25 if tall else 30.5, z + 1.5), "gold")
    for x, m in ((4.75, "velvet_red"), (7.5, "velvet_blue"), (10.25, "velvet_red")):                              # its jewels
        up += [B((x, 28, 5.35), (x + 1, 28.75, 5.5), m), B((x, 28, 14.5), (x + 1, 28.75, 14.65), m),
               B((3.35, 28, x + 2), (3.5, 28.75, x + 3), m), B((12.5, 28, x + 2), (12.65, 28.75, x + 3), m)]

    up += Q((-15.5, 22, -3.5), (-11.5, 23, 0.5), "gold") + Q((-15, 23, -3), (-12, 26.5, 0), "throne_flute")       # a pinnacle on each corner
    up += Q((-15.25, 26.5, -3.25), (-11.75, 27.25, 0.25), "gold") + Q((-14.5, 27.25, -2.5), (-12.5, 29.5, -0.5), "throne_stone")
    up += Q((-14.25, 29.5, -2.25), (-12.75, 31, -0.75), "gold") + Q((-13.9, 31, -1.9), (-13.1, 32, -1.1), "gold")
    for x in (-8, -4, 0, 16, 20, 24):                                                                             # the cresting, front and back
        for z in (-3.5, 22.5):
            up += [B((x - 0.75, 22, z), (x + 0.75, 23.5, z + 1), "gold"), B((x - 0.35, 23.5, z + 0.15), (x + 0.35, 24.25, z + 0.85), "gold")]
    for z in (3, 6.5, 10, 13.5, 17):                                                                              # and along the sides
        up += M((-15.5, 22, z - 0.75), (-14.5, 23.5, z + 0.75), "gold") + M((-15.35, 23.5, z - 0.35), (-14.65, 24.25, z + 0.35), "gold")
    up += [B((4.5, 16.5, -4.4), (11.5, 24, -3.5), "gold"), B((5.5, 15.5, -4.4), (10.5, 16.5, -3.5), "gold"),     # the arms over the front
           B((5.5, 17.5, -4.55), (10.5, 23, -4.4), "velvet_blue"),
           B((7, 18.25, -4.7), (9, 21, -4.55), "gold"), B((6.5, 21, -4.7), (9.5, 21.5, -4.55), "gold"),          # their tower
           B((6.5, 21.5, -4.7), (7.2, 22.25, -4.55), "gold"), B((7.65, 21.5, -4.7), (8.35, 22.25, -4.55), "gold"), B((8.8, 21.5, -4.7), (9.5, 22.25, -4.55), "gold"),
           B((7.6, 18.25, -4.75), (8.4, 19.5, -4.7), "soot"),
           B((5, 24, -4.3), (11, 25, -3.6), "gold"), B((5.5, 24.3, -4.4), (10.5, 24.7, -4.3), "velvet_red"),     # and the crown over them
           B((5, 25, -4.3), (6, 26, -3.6), "gold"), B((7.5, 25, -4.3), (8.5, 26.5, -3.6), "gold"), B((10, 25, -4.3), (11, 26, -3.6), "gold")]

    # the hangings: a band under the architrave between the posts, lappets long and short, each fringed, a tassel on the long
    up += B((-11, 13.5, -3.25), (27, 16, -2.75), "throne_valance")
    for i in range(9):
        x, y = -10 + i * 4, 11 if i % 2 == 0 else 12.25
        up += [B((x, y, -3.25), (x + 4, 13.5, -2.75), "throne_valance"), B((x, y - 0.5, -3.3), (x + 4, y, -2.7), "gold")]
        if i % 2 == 0:
            up += [B((x + 1.6, y - 1.25, -3.3), (x + 2.4, y - 0.5, -2.7), "gold"), B((x + 1.4, y - 2.25, -3.4), (x + 2.6, y - 1.25, -2.6), "gold")]
    up += M((-15.25, 13.5, 1), (-14.75, 16, 19), "throne_valance")
    for i in range(5):
        z, y = 1 + i * 3.6, 11 if i % 2 == 0 else 12.25
        up += M((-15.25, y, z), (-14.75, 13.5, z + 3.6), "throne_valance") + M((-15.3, y - 0.5, z), (-14.7, y, z + 3.6), "gold")
        if i % 2 == 0:
            up += M((-15.3, y - 1.25, z + 1.4), (-14.7, y - 0.5, z + 2.2), "gold") + M((-15.4, y - 2.25, z + 1.2), (-14.6, y - 1.25, z + 2.4), "gold")

    def flat(els):
        return [e for item in els for e in (flat(item) if isinstance(item, list) else [item])]
    F.block("castle_great_throne", "Great Throne", [flat(lo), flat(up)], shape=(0, 0, 2, 16, 16, 16), light=0)
