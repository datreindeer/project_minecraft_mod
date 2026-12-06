"""The hall, library, chapel and council pieces: bookcase, cabinet, coffer, writing desk, tableware, the great
fireplace, pew, altar, and three full-cube surfaces (panelling, parquet, marble). Everything faces north."""
import copy
import random

from PIL import Image


def flat(els):
    """Nested lists of elements (a candle holds a flame's two planes) as one list."""
    return [e for item in els for e in (flat(item) if isinstance(item, list) else [item])]


def mirror(els):
    """The same elements mirrored east-west (x -> 16 - x): a right end from a left end."""
    out = []
    for e in flat(els):
        e = copy.deepcopy(e)
        a, b = e["from"][0], e["to"][0]
        e["from"][0], e["to"][0] = 16 - b, 16 - a
        f = e["faces"]
        w, ea = f.pop("west", None), f.pop("east", None)
        if w:
            f["east"] = w
        if ea:
            f["west"] = ea
        r = e.get("rotation")
        if r:
            r["origin"][0] = 16 - r["origin"][0]
            if r["axis"] in ("y", "z"):
                r["angle"] = -r["angle"]
        out.append(e)
    return out


def _clamp(c):
    return tuple(max(0, min(255, int(v))) for v in c)


def _panelling():
    """A framed raised panel in dark walnut, a gold line under the top rail; tiles sideways and upwards."""
    rng = random.Random(41)
    img = Image.new("RGBA", (16, 16))
    base, dark, light, groove = (70, 46, 30), (46, 30, 20), (104, 72, 46), (28, 18, 12)
    for y in range(16):
        for x in range(16):
            c = base
            if x in (0, 15) or y in (0, 15):
                c = groove if (x == 15 or y == 15) else dark             # the joint between panels
            elif y == 2:
                c = (214, 170, 72) if x % 5 else (250, 226, 140)          # the gold line
            elif 4 <= y <= 13 and 2 <= x <= 13:
                if y == 4 or x == 2:
                    c = groove                                            # the sunk moulding round the field
                elif y == 13 or x == 13:
                    c = light
                elif y == 5 or x == 3:
                    c = light                                             # the raised field's lit edge
                elif y == 12 or x == 12:
                    c = dark
                else:
                    c = (82, 54, 34) if (x * 7 + y // 3) % 4 else (72, 47, 30)   # the field: upright grain
                    if (x in (7, 8) and y in (7, 10)) or (x in (6, 9) and y in (8, 9)):
                        c = light if y < 9 else dark                      # a small carved lozenge
            elif (x + y * 3) % 7 == 0:
                c = (62, 40, 26)
            n = rng.randint(-4, 4)
            img.putpixel((x, y), _clamp(v + n for v in c) + (255,))
    return img


def _parquet():
    """Herringbone: 4 x 8 oak staves, every stave its own shade, a dark joint; tiles seamlessly."""
    rng = random.Random(42)
    img = Image.new("RGBA", (16, 16))
    shades = {}

    def stave(x, y):
        i, j = (x % 16) // 4, (y % 16) // 4
        k = (i - j) % 4
        if k == 1:
            i -= 1
        elif k == 3:
            j += 1
        return (i % 4, j % 4, k >= 2)

    for y in range(16):
        for x in range(16):
            s = stave(x, y)
            if s not in shades:
                shades[s] = rng.choice([(168, 122, 70), (150, 106, 60), (182, 136, 82), (158, 114, 66), (174, 128, 74), (142, 98, 56)])
            c = shades[s]
            along = x if not s[2] else y
            across = y if not s[2] else x
            if (along * 3 + across * 5 + s[0] * 2 + s[1]) % 9 == 0:
                c = tuple(v - 16 for v in c)                              # grain
            if across % 4 == 0:
                c = tuple(v + 10 for v in c)                              # the lit edge
            if stave(x + 1, y) != s or stave(x, y + 1) != s:
                c = (112, 78, 44)                                          # the joint
            n = rng.randint(-4, 4)
            img.putpixel((x, y), _clamp(v + n for v in c) + (255,))
    return img


def _marble():
    """Four 8 x 8 tiles, black and white, veined, a thin joint; tiles seamlessly."""
    rng = random.Random(43)
    img = Image.new("RGBA", (16, 16))
    for ty in range(2):
        for tx in range(2):
            white = (tx + ty) % 2 == 0
            base = (232, 228, 220) if white else (30, 30, 38)
            vein = (182, 178, 178) if white else (74, 76, 90)
            cells = {}
            for _ in range(1 if not white else 2):                        # veins wandering across the tile
                x, y = rng.randint(0, 6), 0
                while y < 7:
                    cells[(x, y)] = vein
                    if rng.random() < 0.55:
                        x = max(0, min(6, x + rng.choice((-1, 1))))
                        cells[(x, y)] = tuple((a + b) // 2 for a, b in zip(vein, base))
                    y += 1
            for y in range(8):
                for x in range(8):
                    c = cells.get((x, y), base)
                    if x == 7 or y == 7:
                        c = (120, 116, 110)                               # the joint
                    elif (x, y) in ((0, 0), (1, 0), (0, 1)):
                        c = tuple(v + (18 if white else 40) for v in c)   # the polish
                    n = rng.randint(-3, 3)
                    img.putpixel((tx * 8 + x, ty * 8 + y), _clamp(v + n for v in c) + (255,))
    return img


def register(F):
    B = F.box

    def block(bid, name, parts, **kw):
        F.block(bid, name, [flat(p) for p in parts], **kw)

    F.mats["panelling"], F.mats["parquet"], F.mats["marble"] = _panelling(), _parquet(), _marble()

    def food(lo, hi, i, **kw):
        """A box in one of the food sheet's 4 x 4 patches (0 bread, 1 cheese, 2 meat, 3 red fruit, 4 greens, 5 white,
        6 brown, 7 pink); 8 = the crust."""
        u = (0, 8, 8, 16) if i == 8 else (i % 4 * 4, i // 4 * 4, i % 4 * 4 + 4, i // 4 * 4 + 4)
        return B(lo, hi, "food", uv={f: u for f in ("down", "up", "north", "south", "west", "east")}, **kw)

    def candle(x, y, z, h=3.0, w=1.0):
        return [B((x - w / 2, y, z - w / 2), (x + w / 2, y + h, z + w / 2), "wax"),
                B((x - 0.1, y + h, z - 0.1), (x + 0.1, y + h + 0.4, z + 0.1), "soot"),
                F.cross((x, y + h + 0.2, z), 2.4, 3.2, "flame")]

    def quill(x, y, z):
        """An inkwell with a quill leaning out of it; (x, z) its middle, y its foot."""
        rot = ("z", -22.5, (x, y + 1, z))
        return [B((x - 0.9, y, z - 0.9), (x + 0.9, y + 1.2, z + 0.9), "black_steel"), B((x - 0.6, y + 1.2, z - 0.6), (x + 0.6, y + 1.6, z + 0.6), "gold"),
                B((x - 0.15, y + 1, z - 0.15), (x + 0.15, y + 4, z + 0.15), "linen", rot=rot),
                B((x - 0.5, y + 3, z - 0.1), (x + 0.5, y + 6.5, z + 0.1), "linen", rot=rot)]

    # ---- the bookcase: three shelves a block, so cases stack; the top block carries the cornice
    def bookcase(top):
        els = [B((0, 0, 15), (16, 16, 16), "walnut"),
               B((0, 0, 4), (1.5, 16, 15), "walnut"), B((14.5, 0, 4), (16, 16, 15), "walnut"),          # the stiles
               B((1.5, 0, 6), (14.5, 11 if top else 16, 15), "books", faces=("north",)),
               B((1.5, 15, 6), (14.5, 16, 15), "walnut", faces=("up",))]                                 # closed above, if nothing is stacked on it
        for x in (0.35, 14.85):                                                                          # their carving: a reeded strip, studs
            els += [B((x, 0, 3.6), (x + 0.8, 16, 4), "walnut"),
                    B((x - 0.1, 7.25, 3.4), (x + 0.9, 8.75, 3.6), "gold"), B((x - 0.1, 2.5, 3.45), (x + 0.9, 3.5, 3.6), "walnut"),
                    B((x - 0.1, 12.5, 3.45), (x + 0.9, 13.5, 3.6), "walnut")]
        for y in (0, 5, 10):
            els += [B((1.5, y, 4.5), (14.5, y + 1, 15), "walnut"), B((1.5, y + 0.25, 4.3), (14.5, y + 0.75, 4.5), "oak", faces=("north", "up", "down"))]
        if not top:
            els += [B((3, 1, 4.7), (7.5, 1.9, 6), "velvet_red"), B((3.2, 1.2, 4.6), (7.3, 1.7, 4.7), "linen", faces=("north",)),   # two books lying
                    B((3.4, 1.9, 4.9), (7, 2.7, 6), "leather"), B((3.6, 2.1, 4.8), (6.8, 2.5, 4.9), "linen", faces=("north",)),
                    B((11, 1, 4.8), (12, 4.6, 6), "velvet_blue"), B((11, 3.4, 4.7), (12, 3.7, 4.8), "gold", faces=("north",)),
                    B((9, 6, 4.9), (10, 9.6, 6), "velvet_blue", rot=("z", -22.5, (10, 6, 5.5))),                                    # one leaning
                    B((10.1, 6, 4.8), (11.2, 9.8, 6), "leather"), B((10.1, 8.4, 4.7), (11.2, 8.7, 4.8), "gold", faces=("north",)),
                    B((11.2, 6, 5), (12.1, 9.3, 6), "velvet_red"),
                    B((2.2, 11, 4.8), (3.2, 14.7, 6), "velvet_red"), B((2.2, 13.5, 4.7), (3.2, 13.8, 4.8), "gold", faces=("north",)),
                    B((3.2, 11, 5), (4, 14.2, 6), "leather"), B((4, 11, 4.9), (5, 14.5, 6), "velvet_blue"),
                    B((9.5, 11, 4.9), (13, 11.6, 6), "parchment", uv={"up": (0, 0, 16, 16)}), B((9.3, 11.6, 5), (12.6, 12.1, 6), "linen")]   # loose sheets
        else:
            els += [B((4, 1, 4.8), (5, 4.7, 6), "leather"), B((4, 3.4, 4.7), (5, 3.7, 4.8), "gold", faces=("north",)),
                    B((5, 1, 5), (5.9, 4.3, 6), "velvet_blue"),
                    B((6.2, 1, 4.9), (7.2, 4.6, 6), "velvet_red", rot=("z", 22.5, (6.2, 1, 5.5))),
                    B((9, 6, 4.7), (13, 6.9, 6), "velvet_blue"), B((9.2, 6.2, 4.6), (12.8, 6.7, 4.7), "linen", faces=("north",)),
                    B((9.4, 6.9, 4.9), (12.6, 7.6, 6), "velvet_red"),
                    B((0, 11, 4), (16, 13, 15), "walnut"),                                                # the frieze
                    B((0, 13, 3.4), (16, 13.5, 15), "gold"),                                              # the gold fillet
                    B((0, 13.5, 3), (16, 15, 16), "walnut"), B((0, 15, 2.4), (16, 16, 16), "walnut"),     # the cornice
                    B((7, 11.3, 3.6), (9, 12.7, 4), "gold"), B((7.5, 10.9, 3.7), (8.5, 13.1, 3.95), "gold")]   # a boss on the frieze
            for x in (1.5, 3.5, 11.5, 13.5):
                els.append(B((x, 11.5, 3.6), (x + 1, 12.5, 4), "walnut"))                                 # dentils
            for x in range(0, 16, 2):
                els.append(B((x + 0.5, 13.5, 2.6), (x + 1.5, 15, 3), "walnut"))
        return els
    block("castle_bookcase", "Castle Bookcase", [bookcase(False), bookcase(True)], shape=(0, 0, 4, 16, 16, 16))

    # ---- the cabinet: panelled double doors on strap hinges, ring handles, a crested cornice
    cab = [B((0.5, 2, 4.5), (15.5, 4, 16), "walnut"),                                                    # plinth
           B((1, 4, 5.5), (15, 22, 16), "walnut"),                                                       # carcass
           B((7.75, 4, 5.1), (8.25, 22, 5.5), "walnut"),                                                 # the meeting stile
           B((0.5, 22, 5), (15.5, 23, 16), "walnut"), B((0.25, 23, 4.6), (15.75, 23.5, 16), "gold"),     # cornice, gold fillet
           B((0, 23.5, 4), (16, 25, 16), "walnut"),
           B((5, 25, 4.5), (11, 26, 7), "walnut"), B((6.5, 26, 4.75), (9.5, 27, 6.5), "walnut"),         # the crest
           B((7.25, 25.3, 4.2), (8.75, 26.7, 4.5), "gold"), B((6.6, 25.7, 4.3), (9.4, 26.3, 4.5), "gold")]
    for x, z in ((0.5, 4.5), (13, 4.5), (0.5, 13.5), (13, 13.5)):
        cab += [B((x, 0, z), (x + 2.5, 1, z + 2.5), "walnut"), B((x + 0.4, 1, z + 0.4), (x + 2.1, 2, z + 2.1), "walnut")]     # bun feet
    for x in range(1, 15, 2):
        cab.append(B((x + 0.25, 23.5, 3.6), (x + 1.25, 24.5, 4), "walnut"))                              # dentils
    door = [B((1.5, 4.5, 5), (7.75, 21.5, 5.5), "walnut"),
            B((2.75, 13.75, 4.7), (6.5, 20.25, 5), "walnut"), B((3.5, 14.5, 4.45), (5.75, 19.5, 4.7), "oak"),          # upper panel, its field
            B((2.75, 5.75, 4.7), (6.5, 12.25, 5), "walnut"), B((3.5, 6.5, 4.45), (5.75, 11.5, 4.7), "oak"),
            B((6.75, 11.75, 4.6), (7.5, 14.25, 5), "black_steel"),                                                     # handle plate
            B((6.65, 11.4, 4.2), (7.6, 11.9, 4.6), "iron"), B((6.65, 11.4, 4.2), (6.95, 13, 4.5), "iron"),             # the ring
            B((7.3, 11.4, 4.2), (7.6, 13, 4.5), "iron"), B((6.65, 12.7, 4.2), (7.6, 13.2, 4.5), "iron"),
            B((6.9, 13.2, 4.3), (7.35, 13.8, 4.6), "iron")]
    for y in (5, 12.6, 20.4):                                                                            # strap hinges, round the corner
        door += [B((0.8, y, 4.6), (5.5, y + 0.8, 5), "black_steel"), B((5.5, y + 0.2, 4.6), (6.3, y + 0.6, 5), "black_steel"),
                 B((0.8, y - 0.2, 4.6), (1.5, y + 1, 6.5), "black_steel"),
                 B((2.2, y + 0.2, 4.45), (2.6, y + 0.6, 4.6), "steel"), B((4.2, y + 0.2, 4.45), (4.6, y + 0.6, 4.6), "steel")]
    block("castle_cabinet", "Castle Cabinet", [cab + door + mirror(door)], shape=(1, 0, 5, 15, 16, 16))

    # ---- the coffer: iron-bound, a domed lid, a gilt lock
    cof = [B((1.5, 1.5, 3.5), (14.5, 7, 12.5), "walnut"),
           B((1.25, 1.2, 3.25), (14.75, 2.2, 12.75), "walnut"),                                          # the base moulding
           B((1.25, 7, 3.25), (14.75, 8.4, 12.75), "walnut"),                                            # the lid, in three steps
           B((1.75, 8.4, 4), (14.25, 9.3, 12), "walnut"), B((2.25, 9.3, 5.25), (13.75, 10, 10.75), "walnut"),
           B((1.2, 6.8, 3.2), (14.8, 7.2, 12.8), "black_steel"),                                         # the lid's iron lip
           B((6.75, 4.6, 3.1), (9.25, 7.6, 3.5), "gold"), B((7.25, 4, 3.15), (8.75, 4.6, 3.5), "gold"),  # lock plate
           B((7.7, 5.2, 3), (8.3, 6.2, 3.1), "soot"),                                                    # keyhole
           B((7.5, 6.6, 2.8), (8.5, 8.6, 3.1), "black_steel")]                                           # hasp
    for x in (0.75, 12.75):
        for z in (2.75, 10.75):
            cof.append(B((x, 0, z), (x + 2.5, 1.5, z + 2.5), "walnut"))                                  # feet
    for x in (3.5, 11):                                                                                  # two iron bands over body and lid
        cof += [B((x, 1.5, 3.3), (x + 1.5, 7, 12.7), "black_steel"), B((x, 7, 3.05), (x + 1.5, 8.6, 12.95), "black_steel"),
                B((x, 8.4, 3.8), (x + 1.5, 9.5, 12.2), "black_steel"), B((x, 9.3, 5.05), (x + 1.5, 10.2, 10.95), "black_steel")]
        for y in (2.6, 5.2):
            cof.append(B((x + 0.45, y, 3.1), (x + 1.05, y + 0.6, 3.3), "steel"))                         # studs
    for x in (1.3, 13.5):                                                                                # corner straps
        for z in (3.3, 11.5):
            cof += [B((x, 2.2, z), (x + 1.2, 6.8, z + 1.2), "black_steel")]
    for x in (0.9, 14.5):                                                                                # drop handles at the ends
        cof += [B((x, 5, 6.5), (x + 0.6, 5.8, 7.2), "iron"), B((x, 5, 8.8), (x + 0.6, 5.8, 9.5), "iron"), B((x - 0.1, 3.6, 6.5), (x + 0.7, 4.3, 9.5), "iron"),
                B((x, 4.3, 6.5), (x + 0.6, 5, 6.9), "iron"), B((x, 4.3, 9.1), (x + 0.6, 5, 9.5), "iron")]
    block("castle_coffer", "Castle Coffer", [cof], shape=(1, 0, 3, 15, 10, 13))

    # ---- the writing desk: a slanted top over two drawers, on turned legs
    slope = ("x", -22.5, (8, 10.5, 2.5))
    desk = [B((0.5, 7.5, 3.5), (15.5, 10.5, 16), "walnut"),                                              # the drawer case
            B((0.5, 10.5, 7), (15.5, 12, 16), "walnut"), B((0.5, 12, 10), (15.5, 13.5, 16), "walnut"),   # the wedge under the slope
            B((0, 13.5, 10.3), (16, 14.5, 16), "oak"),                                                   # the level ledge behind
            B((0, 14.5, 15), (16, 16, 16), "walnut"), B((0, 15.4, 14.8), (16, 15.8, 15), "gold", faces=("north", "up", "down")),   # its gallery
            B((0, 14.5, 12), (0.8, 15.5, 15), "walnut"), B((15.2, 14.5, 12), (16, 15.5, 15), "walnut"),
            B((0, 10.5, 2.5), (16, 11.3, 11.5), "oak", rot=slope),                                       # the slanted top
            B((0, 11.3, 2.5), (16, 11.9, 3.1), "walnut", rot=slope),                                     # its lip
            B((3.2, 11.3, 3.5), (10.8, 11.5, 9), "leather", rot=slope),                                  # an open book
            B((3.5, 11.5, 3.7), (6.9, 11.9, 8.8), "linen", rot=slope), B((7.1, 11.5, 3.7), (10.5, 11.9, 8.8), "linen", rot=slope),
            B((6.9, 11.5, 3.7), (7.1, 11.75, 8.8), "leather", rot=slope),
            B((8.6, 11.9, 3.2), (9, 11.95, 6), "velvet_red", rot=slope, faces=("up", "north")),          # its ribbon
            B((11.6, 11.3, 4), (15, 11.4, 9.5), "parchment", rot=slope, uv={"up": (0, 0, 16, 16)}),      # a sheet
            B((2, 2.5, 14), (14, 3.5, 15), "walnut"), B((1.5, 2.5, 5), (2.5, 3.5, 14), "walnut"), B((13.5, 2.5, 5), (14.5, 3.5, 14), "walnut")]   # stretchers
    for x in (1, 13):
        for z in (4, 13.5):
            desk += [B((x, 0, z), (x + 2, 1, z + 2), "walnut"), B((x + 0.4, 1, z + 0.4), (x + 1.6, 2.2, z + 1.6), "walnut"),
                     B((x, 2.2, z), (x + 2, 3.8, z + 2), "walnut"), B((x + 0.4, 3.8, z + 0.4), (x + 1.6, 6, z + 1.6), "walnut"),
                     B((x, 6, z), (x + 2, 7.5, z + 2), "walnut")]
    for x in (1.25, 8.25):                                                                               # drawers
        desk += [B((x, 8, 3.2), (x + 6.5, 10, 3.5), "walnut"), B((x + 0.6, 8.4, 3.05), (x + 5.9, 9.6, 3.2), "oak"),
                 B((x + 2.75, 8.6, 2.5), (x + 3.75, 9.4, 3.05), "gold")]
    desk += [quill(3, 14.5, 12.7), B((11.5, 14.5, 11.5), (14.5, 14.9, 14.5), "gold"), B((12.3, 14.9, 12.3), (13.7, 15.3, 13.7), "gold"),
             candle(13, 15.3, 13, h=2.4)]
    block("castle_desk", "Writing Desk", [desk], shape=(0, 0, 3, 16, 14, 16), light=8)

    # ---- tableware: four settings that stand on a table
    def plate(x0, z0, x1, z1, mat="steel"):
        return [B((x0, 0, z0 + 1), (x1, 0.5, z1 - 1), mat), B((x0 + 1, 0, z0), (x1 - 1, 0.5, z1), mat),
                B((x0 + 1, 0.5, z0 + 1), (x1 - 1, 0.6, z1 - 1), "iron", faces=("up",))]
    setting = plate(4, 4, 12, 12) + [
        food((5.5, 0.6, 6), (8.5, 1.7, 8.8), 2), food((6, 1.7, 6.4), (8, 2.2, 8.2), 2),                  # meat
        food((9, 0.6, 6.5), (10.5, 1.3, 8), 4), food((8.6, 0.6, 8.6), (9.6, 1.2, 9.6), 3),               # greens, a fruit
        food((5.8, 0.6, 9.2), (8.2, 1.4, 10.6), 8),                                                      # bread
        B((12.4, 0, 2.4), (14.6, 0.4, 4.6), "gold"), B((13.1, 0.4, 3.1), (13.9, 2, 3.9), "gold"),        # the goblet
        B((12.8, 1, 2.8), (14.2, 1.4, 4.2), "gold"), B((12.5, 2, 2.5), (14.5, 4.6, 4.5), "gold"),
        B((12.8, 4.3, 2.8), (14.2, 4.65, 4.2), "velvet_red", faces=("up",)),                             # wine
        B((2, 0, 5), (2.8, 0.2, 9.5), "steel"), B((1.9, 0, 9.5), (2.9, 0.5, 12), "walnut"),              # the knife
        B((1.9, 0.1, 9.4), (2.9, 0.6, 9.8), "gold"),
        B((12.8, 0, 7.5), (14.8, 0.35, 12), "linen"), B((13.1, 0.35, 8), (14.5, 0.6, 11), "linen")]      # a napkin
    feast = plate(2, 4, 10, 11.5) + [
        food((3.5, 0.6, 5.8), (8.5, 2.8, 9.8), 2), food((4.2, 2.8, 6.3), (7.8, 3.7, 9.3), 6),            # the roast
        food((4.8, 3.7, 6.9), (7.2, 4.1, 8.7), 6),
        B((8.5, 1.6, 6.6), (9.9, 2.1, 7.1), "linen"), B((8.5, 1.6, 8.5), (9.9, 2.1, 9), "linen"),        # its bones
        food((2.6, 0.6, 5), (3.6, 1.2, 6), 4), food((8.4, 0.6, 10), (9.4, 1.2, 11), 4), food((3, 0.6, 10), (4, 1.3, 10.9), 3),
        B((10.2, 0, 9.8), (15, 0.4, 14.5), "oak"),                                                       # the bread board
        food((10.8, 0.4, 10.4), (14.4, 2.2, 13.4), 8), food((11.3, 2.2, 10.9), (13.9, 2.9, 12.9), 0),    # the loaf
        B((11.3, 0.3, 13.6), (14, 0.6, 14), "steel"),                                                    # a bread knife
        B((11.5, 0, 2.5), (13.5, 0.6, 4.5), "gold"), B((10.5, 0.6, 1.5), (14.5, 2, 5.5), "gold"),        # the fruit bowl
        food((11, 2, 2), (12.6, 3.2, 3.6), 3), food((12.6, 2, 2.4), (14, 3, 3.9), 4), food((11.4, 2, 3.7), (12.8, 3, 5), 1),
        food((12.9, 2, 3.9), (14, 2.8, 5), 3), food((11.9, 3, 2.9), (13.2, 3.9, 4.2), 3),
        B((1.5, 0, 12.3), (4.5, 3, 15), "steel"), B((1.8, 3, 12.6), (4.2, 3.6, 14.7), "steel"),          # the jug
        B((2.2, 3.6, 13), (3.8, 5, 14.3), "steel"), B((1.6, 4.4, 13.3), (2.2, 5, 14), "steel"),
        B((3.8, 4.2, 13.3), (5.4, 4.8, 14), "steel"), B((4.8, 1.5, 13.3), (5.4, 4.2, 14), "steel"), B((4.5, 1.5, 13.3), (4.8, 2.1, 14), "steel")]
    sticks = [B((5.75, 0, 5.75), (10.25, 0.6, 10.25), "gold"), B((6.5, 0.6, 6.5), (9.5, 1.3, 9.5), "gold"),
              B((7.5, 1.3, 7.5), (8.5, 8.4, 8.5), "gold"), B((7, 2.6, 7), (9, 3.6, 9), "gold"), B((7.2, 5, 7.2), (8.8, 5.6, 8.8), "gold"),
              B((2.5, 5.6, 7.6), (13.5, 6.4, 8.4), "gold"),                                               # the arms
              B((4.6, 4.8, 7.7), (5.4, 5.6, 8.3), "gold"), B((10.6, 4.8, 7.7), (11.4, 5.6, 8.3), "gold"),
              B((6.8, 8.4, 6.8), (9.2, 8.9, 9.2), "gold"), candle(8, 8.9, 8, h=3.6)]
    for x in (3, 13):
        sticks += [B((x - 0.5, 6.4, 7.5), (x + 0.5, 7.6, 8.5), "gold"), B((x - 1.1, 7.6, 6.9), (x + 1.1, 8.1, 9.1), "gold"), candle(x, 8.1, 8, h=3)]
    council = [B((2.5, 0, 3), (12.5, 0.15, 10.5), "parchment", uv={"up": (0, 0, 16, 16)}),              # the map
               B((1.6, 0, 3), (2.6, 0.9, 10.5), "parchment"), B((12.4, 0, 3), (13.4, 0.9, 10.5), "parchment"),   # its rolled ends
               B((3.2, 0.15, 3.5), (4.4, 1, 4.7), "gold"), B((10.8, 0.15, 9), (12, 1, 10.2), "iron"),   # weights
               B((6, 0.15, 5.5), (6.8, 1.1, 6.3), "velvet_blue"), B((9, 0.15, 7.2), (9.8, 1.1, 8), "velvet_red"),   # markers
               B((7.5, 0.15, 4), (8.1, 0.9, 4.6), "velvet_red"),
               B((9, 0, 11.6), (14.5, 1.3, 15), "velvet_blue"), B((9.2, 0.25, 11.5), (14.3, 1.05, 11.6), "linen", faces=("north",)),   # two books
               B((9.4, 0.5, 11.5), (9.9, 0.8, 11.6), "gold", faces=("north",)),
               B((9.6, 1.3, 12), (13.6, 2.3, 14.6), "leather", rot=("y", 22.5, (11.6, 1.3, 13.3))),
               B((9.8, 1.5, 11.9), (13.4, 2.1, 12), "linen", rot=("y", 22.5, (11.6, 1.3, 13.3)), faces=("north",)),
               quill(3, 0, 13), B((5.5, 0, 12), (7.9, 0.4, 14.4), "gold"), candle(6.7, 0.4, 13.2, h=2)]
    block("castle_tableware", "Castle Tableware", [setting, feast, sticks, council], shape=(2, 0, 2, 14, 5, 14), light=9, collide=False)

    # ---- the great fireplace: left jamb | hearth | right jamb, a mantel over each
    jamb = [B((0, 0, 4), (14, 16, 16), "stone"), B((14, 0, 6), (15, 16, 16), "stone"), B((15, 0, 6.5), (16, 16, 16), "soot"),   # the pier, its sooty reveal
            B((0.5, 0, 2), (13.5, 1.5, 4), "stone"), B((1, 1.5, 2.3), (13, 2.5, 4), "stone"), B((1.5, 2.5, 2.6), (12.5, 3.2, 4), "stone"),   # the base
            B((2, 3.2, 3), (12, 12.5, 4), "stone"),                                                      # the pilaster
            B((3, 4, 2.7), (4.5, 11.7, 3), "stone"), B((9.5, 4, 2.7), (11, 11.7, 3), "stone"),           # its fillets
            B((1.5, 12.5, 2.6), (12.5, 13.3, 4), "stone"), B((1, 13.3, 2.3), (13, 14.5, 4), "stone"),    # the capital
            B((0, 14.5, 2), (14, 16, 4), "stone"),
            B((2, 13.6, 2.1), (12, 14.1, 2.3), "gold", faces=("north", "up", "down", "west", "east")),
            B((5.25, 6.5, 2.5), (8.75, 10.5, 3), "gold"), B((5.75, 5.6, 2.5), (8.25, 6.5, 3), "gold"),   # the shield
            B((6.5, 4.9, 2.5), (7.5, 5.6, 3), "gold"),
            B((5.9, 7, 2.35), (8.1, 9.9, 2.5), "velvet_blue"), B((6.4, 6.2, 2.35), (7.6, 7, 2.5), "velvet_blue"),
            B((6.75, 7.2, 2.25), (7.25, 9.7, 2.35), "gold"), B((6.1, 8.4, 2.25), (7.9, 8.9, 2.35), "gold")]
    hearth = [B((0, 0, 15), (16, 16, 16), "soot"), B((0, 0, 3.5), (16, 1, 15), "soot"),
              B((0, 0, 2), (16, 2, 3.5), "stone"), B((0, 2, 2.3), (16, 2.5, 3.2), "stone"),              # the kerb
              B((4, 1, 14.4), (12, 10.5, 15), "black_steel"), B((5, 10.5, 14.4), (11, 12, 15), "black_steel"),   # the fireback
              B((6.5, 12, 14.4), (9.5, 13, 15), "black_steel"),
              B((7, 6, 14.2), (9, 8, 14.4), "gold"), B((7.6, 5, 14.25), (8.4, 9, 14.4), "gold"), B((6, 6.6, 14.25), (10, 7.4, 14.4), "gold"),
              B((2, 1, 6), (14, 1.8, 13), "ember"),                                                      # the embers
              B((5, 1.8, 7), (7, 2.7, 8.6), "ember"), B((9, 1.8, 9.5), (11.2, 2.9, 11.5), "ember"), B((7, 1.8, 10.5), (8.5, 2.5, 12), "ember"),
              B((1.5, 3.2, 6.6), (14.5, 5.4, 8.8), "walnut"), B((1.5, 3.2, 9.8), (14.5, 5.4, 12), "walnut"),   # the logs
              B((2.5, 5.2, 7.9), (13.5, 7.3, 10.1), "walnut", rot=("y", 22.5, (8, 5.2, 9))),
              B((5.5, 5.4, 6.8), (6.3, 5.7, 8.6), "ember"), B((9.5, 5.4, 10), (10.6, 5.7, 11.8), "ember"),     # where they glow
              F.cross((8, 6.8, 9), 8, 9), F.cross((4.5, 5.2, 8), 5, 6.5), F.cross((11.5, 5.2, 10.6), 5.5, 7),
              F.cross((7, 1.8, 5.6), 3.5, 4), F.cross((10.5, 5.3, 7.4), 4, 5), F.cross((5, 5.3, 11), 4, 5.5)]
    for z in (6.6, 9.8):
        for x in (1.3, 14.5):
            hearth.append(B((x, 3.4, z + 0.2), (x + 0.2, 5.2, z + 2), "oak"))                            # the cut ends
    for x in (3, 12):                                                                                    # the firedogs
        hearth += [B((x - 1, 1, 4.6), (x + 2, 1.7, 5.6), "iron"), B((x, 1, 4.6), (x + 1, 7, 5.6), "iron"),
                   B((x - 0.3, 4, 4.3), (x + 1.3, 4.7, 5.9), "iron"),
                   B((x - 0.35, 7, 4.25), (x + 1.35, 8.6, 5.95), "gold"), B((x + 0.1, 8.6, 4.7), (x + 0.9, 9.3, 5.5), "gold"),
                   B((x + 0.15, 2.5, 5.6), (x + 0.85, 3.2, 13.5), "iron"), B((x, 1, 12.6), (x + 1, 2.5, 13.6), "iron")]
    mantel = [B((0, 0, 2), (16, 3, 16), "stone"),                                                        # the lintel
              B((1, 0.6, 1.7), (15, 2.4, 2), "stone"), B((7, 0.9, 1.5), (9, 2.1, 1.7), "gold"),          # its panel, a boss
              B((0, 3, 1.6), (16, 3.5, 16), "gold"),                                                     # the gold fillet
              B((0, 3.5, 1.2), (16, 4.5, 16), "stone"), B((0, 4.5, 0.4), (16, 5.6, 16), "stone"),        # the shelf
              B((0, 5.6, 3.5), (16, 6.4, 16), "stone"),                                                  # the hood, stepping back
              B((0, 6.4, 4.5), (16, 9.5, 16), "stone"), B((0, 9.5, 6.5), (16, 10, 16), "gold"),
              B((0, 10, 7.5), (16, 13, 16), "stone"), B((0, 13, 10), (16, 16, 16), "stone"), B((0, 15.2, 9.5), (16, 16, 10), "stone")]
    for x in range(0, 16, 4):
        mantel += [B((x + 1, 3.5, 0.7), (x + 3, 4.5, 1.2), "stone"),                                     # dentils
                   B((x + 1.5, 6.9, 4.2), (x + 2.5, 9, 4.5), "stone")]                                   # flutes on the hood
    block("castle_fireplace", "Castle Fireplace", [jamb, hearth, mirror(jamb), mantel], shape=(0, 0, 2, 16, 16, 16), light=13)

    # ---- the chapel pew
    pew_run = [B((0, 7.5, 3.5), (16, 9, 12), "oak"), B((0, 6, 4), (16, 7.5, 5), "walnut"),              # seat, apron
               B((0, 0, 12), (16, 19, 13.5), "walnut"),                                                  # the back, down to the floor
               B((0, 0, 11.5), (16, 1.5, 14), "walnut"),
               B((0, 19, 11.5), (16, 20.5, 14), "walnut"),                                               # its rail
               B((0, 18.4, 11.7), (16, 18.8, 12), "gold", faces=("north", "up", "down")),
               B((0, 13, 13.5), (16, 14, 16), "walnut"), B((0, 14, 15.4), (16, 14.8, 16), "walnut"),     # the book ledge behind
               B((3, 14, 13.8), (7, 14.8, 15.3), "velvet_blue"), B((3.2, 14.2, 15.3), (6.8, 14.6, 15.4), "linen", faces=("south",))]   # a prayer book
    for x in (1, 8.5):
        pew_run += [B((x, 10, 11.6), (x + 6.5, 17.5, 12), "walnut"), B((x + 1, 11, 11.3), (x + 5.5, 16.5, 11.6), "walnut"),   # raised panels
                    B((x + 2.75, 13, 11.15), (x + 3.75, 14.5, 11.3), "walnut")]
    pew_end = [B((0, 0, 3), (1.5, 12, 14.5), "walnut"), B((0, 12, 4.5), (1.5, 13.5, 14.5), "walnut"),   # the shaped bench end
               B((0, 13.5, 7), (1.5, 16, 14.5), "walnut"), B((0, 16, 9.5), (1.5, 21.5, 14.5), "walnut"),
               B((-0.3, 0, 2.7), (1.8, 1.5, 14.8), "walnut"),                                            # its foot
               B((-0.3, 3, 4.5), (0, 10.5, 13), "walnut"), B((-0.5, 5.5, 7.5), (-0.3, 8, 10), "gold"),   # a carved panel, a gilt lozenge
               B((-0.5, 6.25, 6.75), (-0.3, 7.25, 10.75), "gold"),
               B((-0.2, 12, 4.2), (1.7, 12.8, 5.4), "walnut"),                                           # the arm's scroll
               B((0.2, 21.5, 11), (1.3, 22.5, 13), "walnut"),                                            # the poppyhead
               B((-0.25, 22.5, 10.5), (1.75, 24.5, 13.5), "gold"), B((0.1, 24.5, 11), (1.4, 25.5, 13), "gold"),
               B((0.4, 25.5, 11.5), (1.1, 26.3, 12.5), "gold"),
               B((1.5, 0, 5), (3, 7.5, 11), "walnut")]                                                   # the seat's bearer
    block("castle_pew", "Chapel Pew", [pew_run + pew_end + mirror(pew_end), pew_run + pew_end, pew_run, pew_run + mirror(pew_end)],
            shape=(0, 0, 3, 16, 9, 14))

    # ---- the altar: its top at y = 16, so tableware in the block above stands on it
    def altar(left, device):
        """One block of altar whose west end is finished if ``left``; mirrored for a right end."""
        x0 = 1 if left else 0
        els = [B((x0, 2.5, 3), (16, 14, 16), "stone"),
               B((0, 0, 2), (16, 1.5, 16), "stone"), B((x0 / 2, 1.5, 2.5), (16, 2.5, 16), "stone"),     # the base
               B((x0 / 2, 14, 2.5), (16, 15.6, 16), "stone"),                                            # the table
               B((0, 15.6, 2), (16, 16, 16), "linen"), B((0, 13.6, 2), (16, 15.6, 2.3), "linen"),        # the cloth, its front lappet
               B((0, 13.9, 1.9), (16, 14.3, 2), "gold", faces=("north", "up", "down")),                  # its gold hem
               B((x0, 3.5, 2.5), (16, 14, 3), "velvet_blue"),                                          # the frontal
               B((x0, 3.5, 2.3), (16, 4.5, 2.5), "gold"), B((x0, 12.8, 2.35), (16, 13.3, 2.5), "gold"),  # its borders
               B((x0, 3, 2.4), (16, 3.5, 2.9), "gold")]                                                  # the fringe
        if left:
            els += [B((0, 10, 2), (0.5, 15.6, 16), "linen"), B((0, 10, 2.1), (0.5, 10.5, 16), "gold", faces=("west", "down", "north")),   # the cloth over the end
                    B((1, 4.5, 2.3), (2, 12.8, 2.5), "gold")]                                            # the frontal's end border
        if device:                                                                                       # a gold sun and cross
            c = (8, 8.6, 2.4)
            els += [B((7.3, 5, 2.2), (8.7, 12.2, 2.5), "gold"), B((4.4, 7.9, 2.2), (11.6, 9.3, 2.5), "gold"),
                    B((7.6, 5.4, 2.3), (8.4, 11.8, 2.5), "gold", rot=("z", 45, c)), B((7.6, 5.4, 2.3), (8.4, 11.8, 2.5), "gold", rot=("z", -45, c)),
                    B((6.6, 7.2, 2.05), (9.4, 10, 2.2), "gold"), B((7.4, 8, 1.95), (8.6, 9.2, 2.05), "velvet_red")]
        else:
            els += [B((7.25, 7.2, 2.3), (8.75, 10, 2.5), "gold"), B((6.6, 7.9, 2.3), (9.4, 9.3, 2.5), "gold")]   # a small lozenge
        return els
    # the single altar: both ends finished; the left half's boxes cut at the middle and mirrored
    one = []
    for e in altar(True, True):
        e = copy.deepcopy(e)
        if not e.get("rotation") and e["to"][0] == 16:
            e["to"][0] = 8.0
            for f in ("down", "up", "north", "south"):
                if f in e["faces"]:
                    e["faces"][f]["uv"] = F._uv(e["from"], e["to"], f)
            e["faces"].pop("east", None)
        one.append(e)
    half = [e for e in one if e["to"][0] <= 8.0]
    mid = [e for e in one if e["to"][0] > 8.0]                                                           # the device, astride the middle
    block("castle_altar", "Castle Altar", [half + mirror(half) + mid, altar(True, False), altar(False, True), mirror(altar(True, False))],
            shape=(0, 0, 2, 16, 16, 16))

    # ---- three full cubes
    sides = ("north", "south", "west", "east")
    block("castle_panelling", "Castle Panelling", [[B((0, 0, 0), (16, 16, 16), "panelling", faces=sides), B((0, 0, 0), (16, 16, 16), "walnut", faces=("up", "down"))]])
    block("castle_parquet", "Castle Parquet", [[B((0, 0, 0), (16, 16, 16), "parquet")]])
    block("castle_marble", "Castle Marble Floor", [[B((0, 0, 0), (16, 16, 16), "marble")]])
