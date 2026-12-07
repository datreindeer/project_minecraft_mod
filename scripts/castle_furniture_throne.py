"""The King's great throne: seven blocks wide, some ten tall and three deep, tiled from ten models in three blocks (see
LAYOUT: each model reaches a block before and two beyond its own cell, a block below and two above). Faces north. A
flight of marble steps with a runner, the seat between lion-headed arms on its own plinth, clustered columns carrying a
deep canopy with a fringed valance, a black stone wall with the velvet field of the tower and crown, a wing either side
with a brazier's niche and a gold lion before it, pinnacles, and a great crown over all.

The whole is written in one frame, in 1/16 blocks: x 8 the middle (-48..64), y 0 the floor the steps stand on,
z -16 (front) to 32; every box is cut at the models' edges and handed to the model it lies in."""
import random

from PIL import Image

FACES = ("down", "up", "north", "south", "west", "east")

GOLD, GOLD_D, GOLD_L = (228, 186, 84), (160, 116, 40), (255, 238, 160)
BLUE, NAVY, SKY = (40, 60, 142), (24, 34, 92), (72, 98, 184)
RED = (168, 34, 44)
ZMID = 8  # everything runs z -16..32

# (block, part) -> where its block stands, in blocks from the bottom-centre one, for a throne facing north.
# The floor under the steps is ONE BLOCK BELOW the bottom row (their models hang a block down).
LAYOUT = {("castle_great_throne", 0): (0, 0, 0), ("castle_great_throne", 1): (-3, 0, 0), ("castle_great_throne", 2): (3, 0, 0),
          ("castle_great_throne_mid", 0): (0, 3, 0), ("castle_great_throne_mid", 1): (-3, 3, 0), ("castle_great_throne_mid", 2): (3, 3, 0),
          ("castle_great_throne_top", 0): (0, 6, 0), ("castle_great_throne_top", 1): (-3, 6, 0), ("castle_great_throne_top", 2): (3, 6, 0),
          ("castle_great_throne_top", 3): (0, 9, 0)}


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
    """The velvet field of the back: a trellis on blue, a gold sprig in every lozenge (the tower and crown are carved on it)."""
    def f(x, y):
        a, b = (x + y) % 8, (x - y) % 8
        cx, cy = (x - 4) % 8, y % 8
        if (cx, cy) in ((0, 0), (1, 0), (7, 0), (0, 1), (0, 7)) or ((x % 8, (y - 4) % 8) in ((0, 0), (1, 0), (7, 0), (0, 1), (0, 7))):
            return GOLD_L if (cx, cy) == (0, 0) or (x % 8, (y - 4) % 8) == (0, 0) else GOLD
        if a == 0 or b == 0:
            return NAVY
        return SKY if a == 1 and b == 7 else BLUE if (x + y) % 3 else (46, 68, 152)
    return _tex(16, 16, f, 78, 3)


def register(F):
    F.mats.update({"throne_marble": _marble(), "throne_stone": _stone(), "throne_flute": _flute(), "throne_velvet": _velvet(),
                   "throne_panel": _panel(), "throne_frieze": _frieze(), "throne_valance": _valance(), "throne_device": _device()})
    SWAP = {"west": "east", "east": "west"}
    SIDES = {"x": ("west", "east"), "y": ("down", "up"), "z": ("north", "south")}
    EDGES = ((-16, 32), (48, 96, 144), ())                 # the models' edges on x and y
    parts = {k: [] for k in LAYOUT}

    def home(lo, hi):
        """The model a box lies in, and that model's origin."""
        for key, (dx, dy, _) in LAYOUT.items():
            ox, oy = dx * 16, 16 + dy * 16
            if ox - 16 <= lo[0] and hi[0] <= ox + 32 and oy - 16 <= lo[1] and hi[1] <= oy + 32:
                return key, ox, oy
        raise AssertionError(("in no model", lo, hi))

    def put(lo, hi, mat, **kw):
        key, ox, oy = home(lo, hi)
        if kw.get("rot"):
            ax, ang, o = kw["rot"]
            kw["rot"] = (ax, ang, (o[0] - ox, o[1] - oy, o[2]))
        parts[key].append(F.box((lo[0] - ox, lo[1] - oy, lo[2]), (hi[0] - ox, hi[1] - oy, hi[2]), mat, **kw))

    def B(lo, hi, mat, band=None, **kw):
        """A box: cut at the models' edges, and at every block line if it is longer than a block, so its texture repeats
        instead of stretching (the faces at the cuts left out). band: the frieze's row (0, 4, 8, 12) to run round its sides."""
        if "rot" in kw or "uv" in kw:
            return put(lo, hi, mat, **kw)
        cuts = [[lo[a]] + sorted(c for c in set(EDGES[a]) | (set(range(-64, 208, 16)) if hi[a] - lo[a] > 16 else set()) if lo[a] < c < hi[a])
                + [hi[a]] for a in range(3)]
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
                        put(a, b, mat, **{**kw, "faces": tuple(faces), "uv": uv})

    def flip(c, lo, hi, kw):
        """The box's mirror image in the plane x = c; west and east faces change places."""
        k2 = dict(kw)
        if "faces" in kw:
            k2["faces"] = tuple(SWAP.get(f, f) for f in kw["faces"])
        if "uv" in kw:
            k2["uv"] = {SWAP.get(f, f): v for f, v in kw["uv"].items()}
        if "rot" in kw:
            ax, ang, o = kw["rot"]
            k2["rot"] = (ax, ang if ax == "x" else -ang, (2 * c - o[0], o[1], o[2]))
        return (2 * c - hi[0], lo[1], lo[2]), (2 * c - lo[0], hi[1], hi[2]), k2

    def M(lo, hi, mat, **kw):
        """The box and its mirror image east of the middle (x -> 16 - x)."""
        a, b, k2 = flip(8, lo, hi, kw)
        B(lo, hi, mat, **kw)
        B(a, b, mat, **k2)

    def MM(c, lo, hi, mat, **kw):
        """M of the box and of its mirror image about x = c: a thing symmetric in itself, on both sides of the throne."""
        a, b, k2 = flip(c, lo, hi, kw)
        M(lo, hi, mat, **kw)
        M(a, b, mat, **k2)

    def Q(lo, hi, mat, **kw):
        """The box at all four corners: mirrored east-west and front-back (z -> 16 - z)."""
        M(lo, hi, mat, **kw)
        M((lo[0], lo[1], 2 * ZMID - hi[2]), (hi[0], hi[1], 2 * ZMID - lo[2]), mat, **kw)

    def flame(x, y, z, w, h):
        for cx in (x, 16 - x):
            key, ox, oy = home((cx - w / 2, y, z), (cx + w / 2, y + h, z))
            parts[key].extend(F.cross((cx - ox, y - oy, z), w, h))

    def tier(x0, z0, y0, z1):
        """A step, 2 high, x0 to its mirror, z0 back to z1: a marble body, a gold fillet, a marble nosing."""
        B((x0 + 0.5, y0, z0 + 0.5), (15.5 - x0, y0 + 0.9, z1), "throne_marble")
        B((x0 + 0.25, y0 + 0.9, z0 + 0.25), (15.75 - x0, y0 + 1.4, z1), "gold")
        B((x0, y0 + 1.4, z0), (16 - x0, y0 + 2, z1), "throne_marble")

    def boss(c, y, z, r=1.25):
        """A gold lozenge on a north face at z, its middle at x c, height y (and its twin east)."""
        M((c - r, y - r, z - 0.2), (c + r, y + r, z), "gold", rot=("z", 45, (c, y, z - 0.1)))

    # ================================================================ the dais: five steps, the runner
    B((-29.5, 0, -4), (45.5, 8, 31), "throne_marble", faces=("north", "south", "west", "east"))
    B((-29.6, 5, 30.9), (45.6, 5.75, 31.1), "gold", faces=("south",))
    ZS = (-15.8, -13, -10, -7, -4, 0)                       # the steps' fronts (the runner lies a hair proud of them)
    for i in range(4):
        tier(-19, ZS[i], 2 * i, -4)
    tier(-29.5, -4, 8, 31)
    for i in range(5):
        y0, z0, z1 = 2 * i, ZS[i], ZS[i + 1]
        B((0, y0, z0 - 0.1), (16, y0 + 2.1, z1), "velvet_blue", faces=("north", "up", "west", "east"))
        M((-2, y0, z0 - 0.14), (0, y0 + 2.14, z1), "gold", faces=("north", "up", "west", "east"))
        M((1, y0, z0 - 0.13), (1.5, y0 + 2.13, z1), "gold", faces=("north", "up"))

    # ================================================================ the columns: four shafts round a core, banded in gold
    for a, b, m in [((-30, 0, -16), (-18, 2.5, -4), "throne_marble"), ((-29.75, 2.5, -15.75), (-18.25, 3.25, -4.25), "gold"),   # the front pair's pedestals
                    ((-29.5, 3.25, -15.5), (-18.5, 15, -4.5), "throne_stone"),
                    ((-30, 15, -16), (-18, 16.5, -4), "gold"), ((-29.5, 16.5, -15.5), (-18.5, 18, -4.5), "throne_marble")]:
        M(a, b, m)
    M((-27.5, 5.5, -15.7), (-20.5, 13, -15.5), "gold")                                     # a panel on each face that shows
    M((-26.5, 6.5, -15.8), (-21.5, 12, -15.7), "velvet_blue")
    boss(-24, 9.25, -15.8, 1.4)
    M((-29.7, 5.5, -13.5), (-29.5, 13, -6.5), "gold")
    M((-29.8, 6.5, -12.5), (-29.7, 12, -7.5), "velvet_blue")
    M((-18.5, 5.5, -13.5), (-18.3, 13, -6.5), "gold")
    M((-18.3, 6.5, -12.5), (-18.2, 12, -7.5), "velvet_blue")

    def column(cz, yb):
        c = -24
        for r, y0, y1, m in ((5.5, 0, 2, "throne_stone"), (5, 2, 3, "gold"), (4.6, 3, 4.5, "throne_stone"), (4.9, 4.5, 5.25, "gold")):
            M((c - r, yb + y0, cz - r), (c + r, yb + y1, cz + r), m)
        M((c - 3, yb + 5.25, cz - 3), (c + 3, 92, cz + 3), "throne_flute")
        for sx in (-1, 1):
            for sz in (-1, 1):
                x, z = c + sx * 3.5, cz + sz * 3.5
                M((x - 1, yb + 5.25, z - 1), (x + 1, 92, z + 1), "throne_flute")
        for y in (40, 58, 76):
            M((c - 5, y, cz - 5), (c + 5, y + 1, cz + 5), "gold")
            M((c - 4.8, y + 1, cz - 4.8), (c + 4.8, y + 3, cz + 4.8), "throne_frieze", band=8)
            M((c - 5, y + 3, cz - 5), (c + 5, y + 4, cz + 5), "gold")
        for r, y0, y1, m, band in ((5, 92, 93.5, "gold", None), (4.7, 93.5, 96, "throne_frieze", 12), (5.2, 96, 97.5, "gold", None),
                                   (5.6, 97.5, 100, "throne_frieze", 0), (6, 100, 102, "gold", None)):
            M((c - r, y0, cz - r), (c + r, y1, cz + r), m, band=band)
    column(-10, 18)
    column(24.5, 10)                                        # the back pair stand half in the wall

    # ================================================================ the wall behind, the velvet field, the tower and crown
    B((-30, 10, 26), (46, 102, 31), "throne_stone")
    B((-29.5, 10, 25.5), (45.5, 13.5, 26), "throne_marble")
    B((-29.5, 13.5, 25.6), (45.5, 14.25, 26), "gold")
    B((-18, 15.5, 25.7), (34, 19.5, 26), "throne_frieze", band=4, faces=("north",))
    B((-16, 22, 25.6), (32, 38, 26), "throne_panel", faces=("north",))
    B((-16, 40, 25.6), (32, 98, 26), "throne_device", faces=("north",))
    M((-18, 20.5, 25.2), (-16, 100, 26), "gold")                                            # the field's frame
    for y in (20.5, 38, 98):
        B((-16, y, 25.2), (32, y + 2, 26), "gold")
    M((-17.5, 38.5, 25), (-16.5, 39.5, 25.2), "velvet_red")
    M((-17.5, 98.5, 25), (-16.5, 99.5, 25.2), "velvet_red")
    for a, b, m in [((-2, 66, 24.8), (18, 68, 25.6), "gold"), ((0, 68, 25), (16, 70, 25.6), "gold"),     # the tower, carved in gold
                    ((1, 70, 25.1), (15, 82, 25.6), "gold"), ((-1, 82, 24.8), (17, 84, 25.6), "gold"),
                    ((-1, 84, 24.8), (3, 87.5, 25.6), "gold"), ((6, 84, 24.8), (10, 87.5, 25.6), "gold"), ((13, 84, 24.8), (17, 87.5, 25.6), "gold"),
                    ((5.5, 68, 24.9), (10.5, 74, 25), "soot"), ((6.5, 74, 24.9), (9.5, 75.5, 25), "soot"),   # its gate
                    ((7.25, 77.5, 25), (8.75, 81, 25.1), "soot"), ((3, 77.5, 25), (4.25, 80, 25.1), "soot"), ((11.75, 77.5, 25), (13, 80, 25.1), "soot"),
                    ((1, 76, 24.95), (15, 76.75, 25.1), "gold"),
                    ((0, 89.5, 25), (16, 92, 25.6), "gold"),                                # the crown over it
                    ((0, 92, 25), (2, 95, 25.6), "gold"), ((3.5, 92, 25), (5.5, 94, 25.6), "gold"), ((7, 92, 25), (9, 96.5, 25.6), "gold"),
                    ((10.5, 92, 25), (12.5, 94, 25.6), "gold"), ((14, 92, 25), (16, 95, 25.6), "gold"),
                    ((2, 90.25, 24.9), (3.5, 91.25, 25), "velvet_red"), ((7.25, 90.25, 24.9), (8.75, 91.25, 25), "velvet_blue"),
                    ((12.5, 90.25, 24.9), (14, 91.25, 25), "velvet_red")]:
        B(a, b, m)
    for y in (52, 72, 90):                                                                  # stars in the field
        boss(-9.5, y, 25.6, 1.5)
    boss(-4, 61, 25.6, 1)
    for y, x1 in ((28, 63), (58, 63), (92, 46)):                                            # the back: inlaid bands, gold lines
        x0 = 16 - x1
        B((x0, y, 31), (x1, y + 4, 31.2), "throne_frieze", band=4, faces=("south", "up", "down", "west", "east"))
        B((x0, y - 0.75, 31), (x1, y, 31.25), "gold")
        B((x0, y + 4, 31), (x1, y + 4.75, 31.25), "gold")
    for x in (-27, -9):
        for y0, y1 in ((10, 27.25), (32.75, 57.25), (62.75, 91.25)):
            M((x, y0, 31), (x + 3, y1, 31.5), "throne_flute")
    B((2, 36, 31), (14, 54, 31.25), "gold")                                                 # and a gold shield
    B((3.5, 37.5, 31.25), (12.5, 52.5, 31.35), "velvet_blue")
    B((6, 40, 31.35), (10, 47, 31.45), "gold")
    B((5, 47, 31.35), (11, 49, 31.45), "gold")

    # ================================================================ the wings: a brazier's niche, carved panels, a pinnacle
    for a, b, m in [((-48, 0, 2), (-29, 3, 32), "throne_marble"), ((-47.75, 3, 2.25), (-29.25, 3.75, 31.75), "gold"),
                    ((-47.5, 3.75, 2.5), (-29.5, 14, 31.5), "throne_stone"),
                    ((-48, 14, 2), (-29, 15.5, 32), "gold"), ((-47.5, 15.5, 2.5), (-29.5, 17, 31.5), "throne_marble"),
                    ((-47, 17, 11), (-31, 72, 31), "throne_stone"), ((-47, 17, 5), (-31, 20, 11), "throne_stone"),   # the body, hollowed for the niche
                    ((-47, 50, 5), (-31, 72, 11), "throne_stone"),
                    ((-44, 20, 10.7), (-34, 50, 11), "throne_velvet"),
                    ((-46, 5.5, 2.3), (-32, 12.5, 2.5), "gold"), ((-45, 6.5, 2.2), (-33, 11.5, 2.3), "velvet_blue"),
                    ((-47.3, 72, 4.7), (-30.7, 76, 31.3), "throne_frieze"), ((-48, 76, 4), (-30, 78, 32), "gold"),
                    ((-46, 78, 6), (-32, 82, 30), "throne_velvet"), ((-46.25, 78, 5.75), (-31.75, 78.6, 30.25), "gold"),
                    ((-44, 82, 10), (-34, 85, 26), "throne_stone"), ((-44.25, 82, 9.75), (-33.75, 82.6, 26.25), "gold"),
                    ((-42, 85, 15), (-36, 86.5, 21), "gold"), ((-41.5, 86.5, 15.5), (-36.5, 100, 20.5), "throne_flute"),   # its pinnacle
                    ((-42, 100, 15), (-36, 101.5, 21), "gold"), ((-41, 101.5, 16), (-37, 108, 20), "throne_stone"),
                    ((-41.25, 108, 15.75), (-36.75, 109, 20.25), "gold"), ((-40.25, 109, 16.75), (-37.75, 114, 19.25), "throne_stone"),
                    ((-40, 114, 17), (-38, 116, 19), "gold"), ((-39.4, 116, 17.6), (-38.6, 118.5, 18.4), "gold"),
                    ((-41, 20, 6), (-37, 21, 10), "gold"), ((-39.75, 21, 7.25), (-38.25, 27, 8.75), "gold"),            # the brazier
                    ((-40.25, 23.5, 6.75), (-37.75, 24.5, 9.25), "gold"),
                    ((-42, 27, 5.5), (-36, 29.5, 10.5), "gold"), ((-42.5, 29.5, 5.25), (-35.5, 30.5, 10.6), "gold"),
                    ((-41.5, 30.5, 6), (-36.5, 31, 10), "ember"),
                    ((-47, 53, 4.7), (-31, 69, 5), "throne_panel")]:                                                    # the carved panels over the niche
        kw = {"band": 4} if m == "throne_frieze" else {"faces": ("north",)} if m in ("throne_panel", "throne_velvet") and b[2] - a[2] < 1 else {}
        M(a, b, m, **kw)
    boss(-39, 9, 2.2, 1.5)
    flame(-39, 31, 8, 6, 9)
    for a, b, m in [((-47, 20, 5), (-44, 50, 11), "throne_stone"),                          # the niche's jambs and arch (and their twins)
                    ((-44, 44, 5), (-43, 46, 10.7), "throne_stone"), ((-44, 46, 5), (-42, 48, 10.7), "throne_stone"),
                    ((-44, 48, 5), (-40.5, 50, 10.7), "throne_stone"),
                    ((-44.75, 20, 4.6), (-44, 44, 5), "gold"), ((-44, 43.25, 4.6), (-43, 44, 5), "gold"), ((-43.75, 44, 4.6), (-43, 46, 5), "gold"),
                    ((-43, 45.25, 4.6), (-42, 46, 5), "gold"), ((-42.75, 46, 4.6), (-42, 48, 5), "gold"), ((-42, 47.25, 4.6), (-40.5, 48, 5), "gold"),
                    ((-41.25, 48, 4.6), (-40.5, 50, 5), "gold"), ((-40.5, 49.25, 4.6), (-39, 50, 5), "gold"),
                    ((-47, 51, 4.6), (-39, 52.5, 5), "gold"), ((-47, 69.5, 4.6), (-39, 71, 5), "gold"),
                    ((-47.75, 17, 4.25), (-45, 72, 7), "throne_flute"),                     # a pilaster on each corner
                    ((-48, 17, 4), (-44.75, 19, 7.25), "gold"), ((-48, 50.5, 4), (-44.75, 52.5, 7.25), "gold"), ((-48, 70, 4), (-44.75, 72, 7.25), "gold"),
                    ((-47.6, 17, 28), (-47, 72, 31.4), "throne_flute"),
                    ((-47.3, 23.25, 8.75), (-47, 64.75, 9.5), "gold"), ((-47.3, 23.25, 25.5), (-47, 64.75, 26.25), "gold"),   # the side's panels
                    ((-47.3, 23.25, 9.5), (-47, 24, 25.5), "gold"), ((-47.3, 40, 9.5), (-47, 40.75, 25.5), "gold"),
                    ((-47.3, 47.25, 9.5), (-47, 48, 25.5), "gold"), ((-47.3, 64, 9.5), (-47, 64.75, 25.5), "gold")]:
        MM(-39, a, b, m)
    MM(-39, (-47.2, 24, 9.5), (-47, 40, 25.5), "throne_panel", faces=("west",), uv={"west": (0, 0, 16, 16)})
    MM(-39, (-47.2, 48, 9.5), (-47, 64, 25.5), "throne_panel", faces=("west",), uv={"west": (0, 0, 16, 16)})
    MM(-39, (-47.2, 42, 9.5), (-47, 46, 25.5), "throne_frieze", faces=("west",), uv={"west": (0, 4, 16, 8)})
    for x in (-46.5, -42.5, -35.5, -31.5):                                                  # cresting on the wing's cornice
        M((x - 1, 78, 4.25), (x + 1, 80.5, 5.5), "gold")
        M((x - 0.5, 80.5, 4.5), (x + 0.5, 81.75, 5.25), "gold")
    M((-40.25, 78, 4.25), (-37.75, 81.5, 5.5), "gold")
    M((-39.6, 81.5, 4.5), (-38.4, 83.5, 5.25), "gold")

    # the lion before each wing, seated on a pedestal
    for a, b, m in [((-46, 0, -12), (-34, 2, 0), "throne_marble"), ((-45.75, 2, -11.75), (-34.25, 2.75, -0.25), "gold"),
                    ((-45, 2.75, -11), (-35, 12, -1), "throne_stone"), ((-46, 12, -12), (-34, 13.5, 0), "gold"),
                    ((-45.5, 13.5, -11.5), (-34.5, 15, -0.5), "throne_marble"),
                    ((-43, 4.5, -11.2), (-37, 10.5, -11), "gold"), ((-42, 5.5, -11.3), (-38, 9.5, -11.2), "velvet_blue"),
                    ((-43.5, 15, -6.5), (-36.5, 21, -1.5), "gold"),                         # the haunches
                    ((-43, 15, -9.5), (-37, 26, -5), "gold"),                               # the chest
                    ((-44.5, 22.5, -9), (-35.5, 32, -4.5), "gold"),                         # the mane
                    ((-43, 24.5, -11), (-37, 31, -9), "gold"),                              # the head
                    ((-43, 29.8, -11.3), (-37, 30.5, -11), "gold"),
                    ((-41.5, 24.5, -12.25), (-38.5, 27.5, -11), "gold"), ((-41, 23.25, -11.5), (-39, 24.5, -9.5), "gold"),
                    ((-40.6, 26.8, -12.45), (-39.4, 27.5, -12.25), "soot"), ((-41, 25.2, -12.35), (-39, 25.6, -12.25), "soot"),
                    ((-40.5, 15, -1.5), (-39.5, 23, -0.6), "gold"), ((-41, 23, -2), (-39, 25, -0.4), "gold")]:   # the tail up its back
        M(a, b, m)
    for a, b, m in [((-43.25, 15, -10.5), (-41, 23, -8.5), "gold"), ((-43.5, 15, -11.6), (-40.75, 16.5, -8.5), "gold"),   # a foreleg and paw
                    ((-44.25, 15, -7.5), (-43, 17, -3.5), "gold"),                          # a hind paw
                    ((-42.4, 28.4, -11.2), (-41.5, 29.3, -11), "velvet_red"),               # a ruby eye
                    ((-43.75, 31, -10), (-42.25, 32.75, -8.75), "gold")]:                   # an ear
        MM(-40, a, b, m)
    M((-44, 23.25, -8.6), (-36, 31.25, -7.9), "gold", rot=("z", 45, (-40, 27.25, -8.25)))
    boss(-40, 7.5, -11.3, 1.2)

    # ================================================================ the seat on its plinth, the arms, the lions (as the old throne's)
    B((-8.5, 10, 0), (24.5, 14, 22.5), "throne_marble")
    B((-8.25, 14, 0.25), (24.25, 14.6, 22.5), "gold")
    B((-9, 14.6, -0.5), (25, 15.5, 22.5), "throne_marble")

    def sh(p):
        return (p[0], p[1] + 9.5, p[2] - 1)

    def C(lo, hi, mat, both=True, **kw):
        if "rot" in kw:
            kw["rot"] = (kw["rot"][0], kw["rot"][1], sh(kw["rot"][2]))
        (M if both else B)(sh(lo), sh(hi), mat, **kw)

    for a, b, m in [((-1, 6, 4.5), (17, 10.5, 20.5), "throne_stone"), ((-1.25, 10.5, 4.25), (17.25, 11.5, 20.5), "gold"),
                    ((6, 6.5, 4.1), (10, 10, 4.3), "gold"), ((6.75, 7.25, 3.95), (9.25, 9.25, 4.1), "velvet_blue"),    # the apron's boss: a tower
                    ((7.5, 7.25, 3.85), (8.5, 8.75, 3.95), "gold"), ((7.1, 8.75, 3.85), (8.9, 9.1, 3.95), "gold"),
                    ((0, 11.5, 5), (16, 14, 19.5), "throne_velvet"),                         # the cushion, piped in gold
                    ((-0.15, 11.5, 4.85), (16.15, 12, 19.5), "gold"), ((0.5, 14, 5.5), (15.5, 14.5, 19), "throne_velvet")]:
        C(a, b, m, both=False)
    C((0, 6.25, 4.3), (16, 10.25, 4.5), "throne_frieze", both=False, faces=("north",), uv={"north": (0, 4, 16, 8)})
    for a, b, m in [((-0.5, 10.25, 4.4), (0.6, 12.25, 5.5), "gold"), ((-0.3, 9.25, 4.6), (0.4, 10.25, 5.3), "gold"),   # its tassels
                    ((-6.5, 6, 4), (-1, 8, 20.5), "throne_stone"), ((-6.6, 8, 3.9), (-0.9, 8.6, 20.5), "gold"),       # an arm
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
        C(a, b, m)
    C((-6.75, 14, 2.9), (-0.75, 20, 3.6), "gold", rot=("z", 45, (-3.75, 17, 3.25)))                                                # the mane's points
    C((-6.2, 10.5, 6), (-6, 14.5, 19), "throne_frieze", faces=("west",), uv={"west": (0, 4, 13, 8)})                               # the arm's inlaid side
    C((-1.5, 12, 6), (-1.3, 16, 19), "throne_frieze", faces=("east",), uv={"east": (0, 12, 13, 16)})                               # blue and gold within

    B((-3, 15.5, 19.5), (19, 52, 22.5), "throne_stone")                                     # the seat's own high back, gabled
    B((-1, 25.5, 19.2), (17, 50, 19.5), "throne_velvet", faces=("north",))
    M((-3.25, 24, 19), (-1, 52, 19.5), "gold")
    B((-1, 50, 19), (17, 52, 19.5), "gold")
    for x0, y in ((-1, 52), (2, 55), (5, 58)):
        B((x0, y, 19.5), (16 - x0, y + 3, 22.5), "throne_stone")
        B((x0 - 0.25, y + 2.25, 19.25), (16.25 - x0, y + 3, 22.75), "gold")
        B((x0 + 0.5, y + 0.5, 19.3), (15.5 - x0, y + 2.25, 19.5), "throne_frieze", band=12, faces=("north",))
    B((6, 61, 19.5), (10, 62.5, 22.5), "gold")
    M((6, 62.5, 19.5), (7, 64, 22.5), "gold")
    B((7.5, 62.5, 20.25), (8.5, 65, 21.75), "gold")
    for a, b, m in [((-6.5, 15.5, 19), (-3, 54, 23), "throne_flute"), ((-6.75, 30, 18.75), (-2.75, 31.5, 23.25), "gold"),   # its posts
                    ((-6.75, 43, 18.75), (-2.75, 44.5, 23.25), "gold"), ((-7, 54, 18.5), (-2.5, 55.5, 23.5), "gold"),
                    ((-6, 55.5, 19.5), (-3.5, 58, 22.5), "throne_stone"), ((-5.75, 58, 20), (-3.75, 60, 22), "gold"),
                    ((-5.15, 60, 20.6), (-4.35, 61.5, 21.4), "gold")]:
        M(a, b, m)

    B((3, 10, -3.6), (13, 12.5, -1), "throne_stone")                                        # a footstool
    B((3, 10.75, -3.7), (13, 11.75, -3.6), "throne_frieze", band=8, faces=("north",))
    B((2.75, 12.5, -3.85), (13.25, 13.1, -0.75), "gold")
    B((3.25, 13.1, -3.4), (12.75, 14.2, -1.2), "throne_velvet")
    M((2.6, 10, -3.9), (3.9, 11, -2.9), "gold")

    # ================================================================ the canopy: entablature, ceiling, valance, the arms over the front
    B((-30.5, 102, -14), (46.5, 105, 30), "throne_frieze", band=0, faces=("north", "south", "west", "east"))
    B((-30.25, 105, -13.75), (46.25, 111, 29.75), "throne_velvet", faces=("north", "south", "west", "east"))
    B((-31, 111, -14.5), (47, 112.5, 30.5), "throne_frieze", band=8)
    B((-32, 112.5, -15), (48, 115, 31), "gold")
    for i in range(19):                                                                     # gold studs along the blue frieze
        x = -28 + i * 4
        for z0, z1 in ((-14, -13.75), (29.75, 30)):
            B((x - 0.75, 107.25, z0), (x + 0.75, 108.75, z1), "gold")
    for i in range(11):
        z = -12 + i * 4
        M((-30.5, 107.25, z - 0.75), (-30.25, 108.75, z + 0.75), "gold")
    B((-30.5, 101.9, -14), (46.5, 102, 30), "throne_velvet", faces=("down",))               # the ceiling, ribbed, a sun at its middle
    for z in (-2.75, 7.25, 17.25):
        B((-18, 101.2, z), (34, 101.9, z + 1.5), "gold")
    M((-12.75, 101.2, -14), (-11.25, 101.9, 30), "gold")
    B((0, 100.8, 0), (16, 101.9, 16), "gold")
    B((4, 99.8, 4), (12, 100.8, 12), "gold")
    B((6, 99.2, 6), (10, 99.8, 10), "velvet_red")
    B((0, 101.2, 7), (16, 101.9, 9), "gold", rot=("y", 45, (8, 101.5, 8)))
    B((0, 101.2, 7), (16, 101.9, 9), "gold", rot=("y", -45, (8, 101.5, 8)))

    B((-18, 97, -12.5), (34, 102, -12), "throne_valance")                                   # the hangings: lappets long and short, fringed
    B((-18, 97, -12.6), (34, 97.6, -11.9), "gold")
    for i in range(13):
        x, y = -18 + i * 4, 91 if i % 2 == 0 else 93.5
        B((x, y, -12.5), (x + 4, 97, -12), "throne_valance")
        B((x, y - 0.6, -12.6), (x + 4, y, -11.9), "gold")
        if i % 2 == 0:
            B((x + 1.6, y - 1.5, -12.6), (x + 2.4, y - 0.6, -11.9), "gold")
            B((x + 1.3, y - 3, -12.75), (x + 2.7, y - 1.5, -11.75), "gold")
    M((-24.25, 97, -4), (-23.75, 102, 20), "throne_valance")
    M((-24.35, 97, -4), (-23.65, 97.6, 20), "gold")
    for i in range(6):
        z, y = -4 + i * 4, 91 if i % 2 == 0 else 93.5
        M((-24.25, y, z), (-23.75, 97, z + 4), "throne_valance")
        M((-24.35, y - 0.6, z), (-23.65, y, z + 4), "gold")
        if i % 2 == 0:
            M((-24.35, y - 1.5, z + 1.6), (-23.65, y - 0.6, z + 2.4), "gold")
            M((-24.5, y - 3, z + 1.3), (-23.5, y - 1.5, z + 2.7), "gold")

    for a, b, m in [((1, 100, -15.6), (15, 114, -14), "gold"), ((3, 98, -15.6), (13, 100, -14), "gold"), ((5.5, 96.5, -15.6), (10.5, 98, -14), "gold"),
                    ((2.5, 101, -15.8), (13.5, 112.75, -15.6), "velvet_blue"), ((4.5, 99.25, -15.8), (11.5, 101, -15.6), "velvet_blue"),
                    ((5.5, 102, -15.95), (10.5, 108, -15.8), "gold"), ((4.5, 108, -15.95), (11.5, 109, -15.8), "gold"),   # their tower
                    ((4.5, 109, -15.95), (5.9, 110.75, -15.8), "gold"), ((7.3, 109, -15.95), (8.7, 110.75, -15.8), "gold"),
                    ((10.1, 109, -15.95), (11.5, 110.75, -15.8), "gold"), ((7.25, 102, -16), (8.75, 104.5, -15.95), "soot"),
                    ((1.5, 114, -15.75), (14.5, 117, -14), "gold"), ((2.5, 115, -15.9), (13.5, 116, -15.75), "velvet_red"),   # and the crown over them
                    ((1.5, 117, -15.75), (3.5, 119, -14), "gold"), ((7, 117, -15.75), (9, 120.5, -14), "gold"),
                    ((12.5, 117, -15.75), (14.5, 119, -14), "gold"), ((4.5, 117, -15.75), (5.75, 118, -14), "gold"),
                    ((10.25, 117, -15.75), (11.5, 118, -14), "gold")]:
        B(a, b, m)

    # ================================================================ the roof: three tiers, a drum, pinnacles, the great crown
    for x0, z0, y, m in ((-28, -11, 115, "throne_velvet"), (-21, -6, 120, "throne_velvet"), (-14, -1, 125, "throne_stone")):
        B((x0, y, z0), (16 - x0, y + 5, 16 - z0), m)
        B((x0 - 0.25, y, z0 - 0.25), (16.25 - x0, y + 0.75, 16.25 - z0), "gold")
        B((x0 - 0.25, y + 4.25, z0 - 0.25), (16.25 - x0, y + 5, 16.25 - z0), "gold")
    B((-14.2, 126.25, -1.2), (30.2, 128.75, 17.2), "throne_frieze", band=4, faces=("north", "south", "west", "east"))
    B((-8, 130, 0), (24, 131.5, 16), "gold")
    B((-7, 131.5, 1), (23, 136.5, 15), "throne_velvet")
    B((-7.2, 132.5, 0.8), (23.2, 135.5, 15.2), "throne_frieze", band=12, faces=("north", "south", "west", "east"))
    B((-8, 136.5, 0), (24, 138, 16), "gold")

    for a, b, m in [((-31, 115, -14.5), (-24, 116.5, -7.5), "gold"), ((-30, 116.5, -13.5), (-25, 126, -8.5), "throne_flute"),   # a pinnacle on each corner
                    ((-30.5, 121, -14), (-24.5, 122, -8), "gold"),
                    ((-30.5, 126, -14), (-24.5, 127.5, -8), "gold"), ((-29.5, 127.5, -13), (-25.5, 132, -9), "throne_stone"),
                    ((-29.75, 132, -13.25), (-25.25, 133, -8.75), "gold"), ((-28.75, 133, -12.25), (-26.25, 137, -9.75), "throne_stone"),
                    ((-28.5, 137, -12), (-26.5, 139, -10), "gold"), ((-27.9, 139, -11.4), (-27.1, 141.5, -10.6), "gold"),
                    ((-13, 115, -14), (-8, 116, -9), "gold"), ((-12.25, 116, -13.25), (-8.75, 122, -9.75), "throne_flute"),     # a lesser one between
                    ((-12.75, 122, -13.75), (-8.25, 123, -9.25), "gold"), ((-11.75, 123, -12.75), (-9.25, 126, -10.25), "throne_stone"),
                    ((-11.5, 126, -12.5), (-9.5, 127.5, -10.5), "gold"), ((-10.9, 127.5, -11.9), (-10.1, 129.5, -11.1), "gold")]:
        Q(a, b, m)
    for x in (-21, -17, -5, -1):                                                            # the cresting, front and back
        Q((x - 1, 115, -14.75), (x + 1, 117.5, -13.5), "gold")
        Q((x - 0.5, 117.5, -14.5), (x + 0.5, 118.75, -13.75), "gold")
    for z in (-3, 1, 5):                                                                    # and along the sides
        Q((-31.75, 115, z - 1), (-30.5, 117.5, z + 1), "gold")
        Q((-31.5, 117.5, z - 0.5), (-30.75, 118.75, z + 0.5), "gold")
    M((-31.75, 115, 7), (-30.5, 118.5, 9), "gold")
    M((-31.5, 118.5, 7.4), (-30.75, 120.5, 8.6), "gold")

    B((-4, 138, -4), (20, 139.5, 20), "gold")                                               # the great crown
    B((-3.5, 139.5, -3.5), (19.5, 145, 19.5), "gold")
    B((-4, 145, -4), (20, 146.5, 20), "gold")
    B((-2.5, 146.5, -2.5), (18.5, 152, 18.5), "velvet_red")
    B((0, 152, 0), (16, 155, 16), "velvet_red")
    for i, m in enumerate(("velvet_red", "velvet_blue", "velvet_red", "velvet_blue", "velvet_red")):   # its jewels
        p = -1.5 + i * 4.25
        B((p, 141, -3.8), (p + 2, 143.5, -3.5), m)
        B((p, 141, 19.5), (p + 2, 143.5, 19.8), m)
        B((-3.8, 141, p), (-3.5, 143.5, p + 2), m)
        B((19.5, 141, p), (19.8, 143.5, p + 2), m)
    for x in (-4, 6.5, 17):                                                                 # its points, the middle ones tall
        for z in (-4, 6.5, 17):
            if (x, z) == (6.5, 6.5):
                continue
            tall = 6.5 in (x, z)
            B((x, 146.5, z), (x + 3, 152.5 if tall else 150.5, z + 3), "gold")
            B((x + 0.75, 152.5 if tall else 150.5, z + 0.75), (x + 2.25, 154.5 if tall else 152, z + 2.25), "gold")
    B((7, 154.5, -1), (9, 156.5, 17), "gold")                                               # its arches, the orb and cross
    B((-1, 154.5, 7), (17, 156.5, 9), "gold")
    for a, b in (((7, 152.5, -3.5), (9, 156.5, -1)), ((7, 152.5, 17), (9, 156.5, 19.5)), ((-3.5, 152.5, 7), (-1, 156.5, 9)), ((17, 152.5, 7), (19.5, 156.5, 9))):
        B(a, b, "gold")
    B((5.5, 156.5, 5.5), (10.5, 161, 10.5), "gold")
    B((5.3, 158.25, 5.3), (10.7, 159.25, 10.7), "velvet_blue")
    B((7.25, 161, 7.25), (8.75, 166, 8.75), "gold")
    B((5.5, 163, 7.25), (10.5, 164.5, 8.75), "gold")

    for bid in dict.fromkeys(k[0] for k in LAYOUT):
        models = [parts[k] for k in sorted(k for k in LAYOUT if k[0] == bid)]
        assert all(models), bid
        seat = bid == "castle_great_throne"                 # the bottom-centre block's cell holds the seat (its top at y 8)
        F.block(bid, "Great Throne", models, shape=(0, 0, 3, 16, 8, 16) if seat else (4, 4, 4, 12, 12, 12), light=13)  # the niches' fires and the gold: the throne stands in its own light
