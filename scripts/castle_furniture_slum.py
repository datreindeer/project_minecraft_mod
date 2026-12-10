"""The slum's own pieces (docs/capital-plan.md, "Slum: bygget"): washing strung across a lane between the jetties, the
crate table, the cradle, a patched curtain, the soup kitchen's great cauldron, rag and bone heaps, the pawnbroker's
shelves, window board and the slum's hanging signs, a chicken coop, a raking shore propping a wall, the straw pallet, a
poor hearth, tallow candles and a rushlight stand, the washerwoman's tub, wattle hurdles, a sleeping pig, the
rat-catcher's cages and pole, and a wayside shrine.

Everything faces north (front to z = 0, its back against a wall at z = 16). Poor and patched, but warm: earth browns,
greys, faded madder and ochre, the candlelight."""
from castle_furniture_arcane import _tex
from castle_furniture_hall import flat

NS, WE, UD = ("north", "south"), ("west", "east"), ("up", "down")
FULL = (0, 0, 16, 16)


def _boards(base, dark, seed, vertical=False):
    """Rough boards, grey and split, a black gap between, nail heads here and there."""
    def f(x, y, r):
        u, v = (y, x) if vertical else (x, y)
        if v % 4 == 3:
            return dark
        if (u * 7 + v * 3) % 23 == 0:
            return (40, 38, 36)
        t = (u * 5 + (v // 4) * 11) % 9
        return tuple(c + (t - 4) * 2 for c in base)
    return _tex(f, seed, 5)


def _cloth(base, dark, light, seed, holes=False):
    def f(x, y, r):
        if holes and (x * 13 + y * 7) % 41 == 0:
            return dark
        if (x + y) % 4 == 0:
            return light
        if (x - y) % 5 == 2:
            return dark
        return base
    return _tex(f, seed, 6)


def _patchwork(seed):
    """A quilt of mismatched patches, the stitches dark between them."""
    cols = [(132, 58, 52), (150, 128, 82), (88, 96, 110), (120, 100, 72), (92, 112, 78), (168, 150, 120), (110, 70, 88)]

    def f(x, y, r):
        if x % 5 == 4 or y % 6 == 5:
            return (54, 42, 34)
        return cols[((x // 5) * 3 + (y // 6) * 5 + seed) % len(cols)]
    return _tex(f, seed, 5)


def _sign(kind):
    """A painted sign board's face: a pawnbroker's balls, a gin bottle and glass, a rat, a bowl under the temple's sun."""
    ground = [(46, 60, 52), (108, 34, 30), (60, 52, 40), (196, 176, 130)][kind]

    def f(x, y, r):
        if x in (0, 15) or y in (0, 15):
            return (70, 50, 32)
        if kind == 0 and any((x - cx) ** 2 + (y - cy) ** 2 <= 5 for cx, cy in ((5, 5), (10, 5), (8, 10))):
            return (232, 194, 92) if x + y < 14 else (176, 136, 52)
        if kind == 1:
            if 4 <= x <= 7 and 3 <= y <= 12 and (y >= 6 or 5 <= x <= 6):
                return (86, 128, 96) if y > 4 else (150, 110, 70)
            if 9 <= x <= 12 and 8 <= y <= 12 and not (x in (10, 11) and y <= 9):
                return (220, 220, 200)
        if kind == 2:
            if 3 <= x <= 10 and 7 <= y <= 10 and not (x == 3 and y in (7, 10)):
                return (92, 82, 76)
            if 10 <= x <= 12 and 7 <= y <= 9:
                return (110, 98, 90)
            if x == 12 and y == 8:
                return (20, 20, 20)
            if 11 <= x <= 14 and y == 11 or x == 2 and 9 <= y <= 12:
                return (190, 150, 140)
        if kind == 3:
            if 4 <= x <= 11 and 9 <= y <= 12 and (y < 12 or 5 <= x <= 10):
                return (120, 78, 44)
            if (x - 8) ** 2 + (y - 4) ** 2 <= 4:
                return (236, 196, 80)
            if y == 4 and x in (3, 13) or x == 8 and y == 1 or (x, y) in ((4, 1), (12, 1)):
                return (236, 196, 80)
        return ground
    return _tex(f, 3100 + kind, 4)


def _textures():
    t = {"slum_board": _boards((112, 104, 92), (52, 46, 40), 3001), "slum_board_v": _boards((112, 104, 92), (52, 46, 40), 3002, True),
         "slum_crate": _boards((150, 120, 82), (78, 58, 38), 3003), "slum_crate_v": _boards((150, 120, 82), (78, 58, 38), 3004, True),
         "slum_rag_grey": _cloth((108, 106, 100), (78, 76, 72), (134, 130, 122), 3005, True), "slum_rag_brown": _cloth((112, 84, 58), (80, 58, 40), (138, 108, 76), 3006),
         "slum_rag_blue": _cloth((74, 86, 104), (52, 60, 76), (98, 110, 126), 3007, True), "slum_rag_red": _cloth((140, 68, 56), (100, 46, 40), (164, 96, 80), 3008),
         "slum_rag_cream": _cloth((206, 196, 170), (170, 160, 136), (226, 218, 196), 3009, True), "slum_rag_green": _cloth((96, 108, 72), (70, 80, 52), (122, 134, 92), 3010),
         "slum_patch": _patchwork(3011), "slum_patch_b": _patchwork(3012),
         "slum_tick": _tex(lambda x, y, r: (206, 194, 164) if x % 5 not in (0, 1) else (120, 128, 140) if x % 5 == 0 else (176, 168, 146), 3013, 3),
         "slum_sacking": _tex(lambda x, y, r: (150, 126, 88) if (x + y) % 2 else (128, 106, 74), 3014, 6),
         "slum_soot_iron": _tex(lambda x, y, r: (40, 38, 38) if (x * 3 + y) % 7 else (64, 58, 54), 3015, 4),
         "slum_soup": _tex(lambda x, y, r: (150, 104, 54) if (x * 5 + y * 3) % 7 else (196, 150, 80) if (x + y) % 3 else (98, 128, 60), 3016, 5),
         "slum_pig": _tex(lambda x, y, r: (224, 160, 152) if (x + y * 3) % 9 else (196, 132, 124), 3017, 4),
         "slum_pig_mud": _tex(lambda x, y, r: (112, 84, 60) if (x * 7 + y) % 5 else (200, 146, 136), 3018, 5),
         "slum_hen": _tex(lambda x, y, r: (232, 226, 210) if (x + y) % 5 else (196, 186, 166), 3019, 4),
         "slum_hen_brown": _tex(lambda x, y, r: (150, 92, 50) if (x * 2 + y) % 5 else (112, 64, 34), 3020, 4),
         "slum_wattle": _tex(lambda x, y, r: (104, 82, 52) if ((x // 2 + y // 3) % 2 == 0) == (x % 2 == 0) else (136, 108, 70), 3021, 5),
         "slum_mud": _tex(lambda x, y, r: (82, 66, 48) if (x * 3 + y * 5) % 7 else (60, 48, 36), 3022, 6),
         "slum_rat": _tex(lambda x, y, r: (96, 86, 78) if (x + y) % 3 else (70, 62, 56), 3023, 5),
         "slum_bone": _tex(lambda x, y, r: (222, 214, 190) if (x + y) % 4 else (190, 180, 154), 3024, 4),
         "slum_water": _tex(lambda x, y, r: (150, 170, 176) if (x * 3 + y) % 5 else (210, 222, 220), 3025, 4),
         "slum_tallow": _tex(lambda x, y, r: (222, 206, 160) if (x + y) % 5 else (196, 178, 128), 3026, 3),
         "slum_glass": _tex(lambda x, y, r: (78, 110, 82) if (x + 2 * y) % 6 else (130, 168, 120), 3027, 4),
         "slum_pewter": _tex(lambda x, y, r: (150, 152, 150) if (x + y) % 4 else (190, 192, 190), 3028, 4),
         "slum_saint": _tex(lambda x, y, r: (60, 70, 120) if x in (0, 15) or y in (0, 15) else (236, 196, 80) if (x - 8) ** 2 + (y - 4) ** 2 <= 5 else
                            (230, 210, 180) if 6 <= x <= 9 and 6 <= y <= 7 else (150, 40, 40) if 5 <= x <= 10 and 8 <= y <= 14 else (96, 120, 170), 3029, 3),
         "slum_stone": _tex(lambda x, y, r: (120, 114, 104) if (x // 4 + y // 3) % 2 else (100, 94, 86), 3030, 6),
         "slum_ash": _tex(lambda x, y, r: (70, 66, 62) if (x * 5 + y) % 4 else (120, 54, 30), 3031, 6)}
    for k in range(4):
        t[f"slum_sign_{k}"] = _sign(k)
    return t


def register(F):
    F.mats.update(_textures())
    OAK, W, IR, BLK, STEEL, STRAW, LINEN = "oak", "walnut", "iron", "black_steel", "steel", "straw", "linen"
    BOARD, BOARDV, CRATE, CRATEV, ROPE, SOOT, TAL = "slum_board", "slum_board_v", "slum_crate", "slum_crate_v", "keep_rope", "slum_soot_iron", "slum_tallow"
    B = F.box

    def block(bid, name, parts, **kw):
        F.block("castle_slum_" + bid, name, [flat(p) for p in parts], **kw)

    def flame(x, y, z, w=1.6, h=2.2):
        return F.cross((x, y, z), w, h)

    def candle(x, y, z, h=3.0):
        """A tallow stub burning: the stub, its wick, the flame."""
        return [B((x - 0.7, y, z - 0.7), (x + 0.7, y + h, z + 0.7), TAL), B((x - 0.12, y + h, z - 0.12), (x + 0.12, y + h + 0.5, z + 0.12), SOOT), flame(x, y + h + 0.2, z, 1.4, 2.0)]

    # ---- washing strung across a lane between the jetties: a sagging rope with pegged shirts, smocks, a blanket, stockings
    def garment(x0, x1, mat, drop, kind):
        out = []
        if kind == "shirt":   # a body with two sleeves hanging slack
            out += [B((x0 + 1.2, 14.6 - drop, 7.85), (x1 - 1.2, 14.6, 8.15), mat, uv={"north": FULL, "south": FULL}),
                    B((x0, 14.6 - drop * 0.55, 7.8), (x0 + 1.2, 14.6, 8.2), mat), B((x1 - 1.2, 14.6 - drop * 0.55, 7.8), (x1, 14.6, 8.2), mat)]
        elif kind == "legs":  # breeches or stockings: two legs
            mid = (x0 + x1) / 2
            out += [B((x0, 14.6 - drop * 0.3, 7.85), (x1, 14.6, 8.15), mat), B((x0, 14.6 - drop, 7.85), (mid - 0.3, 14.6 - drop * 0.3, 8.15), mat),
                    B((mid + 0.3, 14.6 - drop, 7.85), (x1, 14.6 - drop * 0.3, 8.15), mat)]
        else:                 # a sheet or blanket, its hem uneven
            out += [B((x0, 14.6 - drop, 7.9), (x1, 14.6, 8.1), mat, uv={"north": FULL, "south": FULL}), B((x0 + 1, 14.6 - drop - 1, 7.9), (x0 + 3, 14.6 - drop, 8.1), mat)]
        out += [B((x0 + 0.3, 14.2, 7.6), (x0 + 0.9, 15.4, 8.4), OAK), B((x1 - 0.9, 14.2, 7.6), (x1 - 0.3, 15.4, 8.4), OAK)]   # the pegs
        return out
    rope = [B((0, 14.8, 7.8), (16, 15.2, 8.2), ROPE)]
    block("laundry_line", "Slum Washing", [rope + garment(0.5, 7, "slum_rag_cream", 7, "shirt") + garment(8.5, 15, "slum_rag_blue", 9, "legs"),
                                           rope + garment(0.5, 15.5, "slum_patch", 11, "sheet"),
                                           rope + garment(1, 5, "slum_rag_red", 6, "legs") + garment(6, 11, "slum_rag_grey", 8, "shirt") + garment(12, 15.5, LINEN, 4, "sheet"),
                                           rope + garment(0.5, 9, "slum_rag_brown", 10, "sheet") + garment(10, 15, "slum_rag_green", 6, "shirt")],
          shape=(0, 3, 7, 16, 16, 9), collide=False)

    # ---- the crate table: an upturned crate, a rag over it; (0) a wooden bowl, a spoon and a crust, (1) a tallow candle burning
    # on a chipped saucer, a jug
    crate = [B((1, 0, 1), (15, 11, 15), CRATE, faces=NS + WE), B((0.6, 10.4, 0.6), (15.4, 11, 15.4), CRATE), B((1.2, 0, 1.2), (14.8, 10.4, 14.8), "soot", faces=("up",)),
             *[B((0.6, y, 0.6), (15.4, y + 0.8, 1.0), CRATEV) for y in (1.5, 6.0)], *[B((0.6, y, 15.0), (15.4, y + 0.8, 15.4), CRATEV) for y in (1.5, 6.0)],
             B((2, 11, 2), (11, 11.2, 13), "slum_rag_cream"), B((2, 7, 12.8), (4, 11.2, 13.2), "slum_rag_cream")]
    table0 = crate + [B((8, 11.2, 5), (12.5, 13, 9.5), OAK), B((8.6, 12.4, 5.6), (11.9, 13.1, 8.9), "slum_soup", faces=("up",)), B((4, 11.2, 9), (8, 11.6, 9.6), W),
                      B((3, 11.2, 4), (6, 13, 6.5), "food", uv={"up": (0, 0, 3, 3), "north": (0, 0, 3, 2), "south": (0, 0, 3, 2), "east": (0, 0, 3, 2), "west": (0, 0, 3, 2)})]
    table1 = crate + [B((5, 11.2, 6), (10, 11.6, 11), "stone"), candle(7.5, 11.6, 8.5), B((10.5, 11.2, 3), (13.5, 15, 6), "slum_pewter"), B((13.5, 13, 4), (14.5, 14.5, 5), "slum_pewter")]
    block("crate_table", "Crate Table", [table0, table1], shape=(0.6, 0, 0.6, 15.4, 12, 15.4), light=12)

    # ---- the cradle: rough boards on two rockers, a hood at its head, a patchwork quilt
    cradle = [B((3, 2, 3), (13, 8, 13), BOARD, faces=NS + WE), B((3.6, 2, 3.6), (12.4, 2.4, 12.4), BOARD, faces=("up",)), B((3.6, 2.4, 3.6), (12.4, 6.2, 12.4), "slum_patch", faces=("up",)),
              B((4.4, 6.2, 4.6), (7.4, 7.0, 7.4), LINEN), B((2.4, 0, 2.6), (13.6, 1.6, 4.0), OAK, rot=("x", -22.5, (8, 0.8, 3.3))), B((2.4, 0, 12.0), (13.6, 1.6, 13.4), OAK, rot=("x", 22.5, (8, 0.8, 12.7))),
              B((3, 8, 3), (13, 12, 6), BOARD, faces=NS + WE + ("up",)), B((3.4, 7.8, 5.6), (12.6, 11.6, 6.0), "soot", faces=("south",))]
    block("cradle", "Cradle", [cradle], shape=(2.4, 0, 2.6, 13.6, 12, 13.4))

    # ---- a patched curtain on a sagging cord: (0) its foot, folds touching the floor, (1) its head gathered on the cord
    def folds(y0, y1):
        out = []
        for i, x in enumerate(range(0, 16, 2)):
            z = 7.4 if i % 2 else 8.0
            mat = "slum_patch" if i in (2, 3) else "slum_rag_brown" if i in (5,) else "slum_rag_grey"
            out.append(B((x, y0, z), (x + 2, y1, z + 0.6), mat))
        return out
    block("curtain", "Patched Curtain", [folds(0, 16) + [B((5, 0, 7.2), (7, 0.6, 8.8), "slum_rag_grey")], folds(0, 13) + [B((0, 13.4, 7.8), (16, 13.8, 8.2), ROPE), *[B((x, 12.8, 7.3), (x + 0.6, 14.0, 8.7), IR) for x in (1, 5, 9, 13)]]],
          shape=(0, 0, 7.2, 16, 16, 8.8), collide=False)

    # ---- the soup kitchen's great pot: an iron cauldron on a ring of stones over the fire, soup in it, a ladle, embers
    pot = [B((1, 0, 1), (15, 2.6, 15), "slum_stone", faces=NS + WE + ("up",)), B((3, 0.4, 3), (13, 2.8, 13), "slum_ash", faces=("up",)), flame(4.4, 1.6, 6, 3, 3.6), flame(11, 1.6, 10, 3, 3.8),
           *[B((x, 1.4, z), (x + 1.4, 4.4, z + 1.4), SOOT) for x, z in ((3, 3), (11.6, 3), (3, 11.6), (11.6, 11.6))],
           B((4, 3.4, 4), (12, 4.6, 12), SOOT), B((2.8, 4.6, 2.8), (13.2, 6.4, 13.2), SOOT), B((2.2, 6.4, 2.2), (13.8, 10.2, 13.8), SOOT), B((2.8, 10.2, 2.8), (13.2, 11.2, 13.2), SOOT, faces=NS + WE),
           B((3.4, 10.4, 3.4), (12.6, 10.6, 12.6), "slum_soup", faces=("up",)),
           B((2.2, 11.2, 2.2), (13.8, 12.2, 3.4), SOOT), B((2.2, 11.2, 12.6), (13.8, 12.2, 13.8), SOOT), B((2.2, 11.2, 3.4), (3.4, 12.2, 12.6), SOOT), B((12.6, 11.2, 3.4), (13.8, 12.2, 12.6), SOOT),
           B((0.8, 8.8, 7.3), (2.2, 10.4, 8.7), SOOT), B((13.8, 8.8, 7.3), (15.2, 10.4, 8.7), SOOT),
           B((9, 10.6, 9), (9.8, 16.6, 9.8), W, rot=("z", -22.5, (9.4, 10.6, 9.4))), B((8.4, 10.4, 8.4), (10.4, 11.0, 10.4), "slum_pewter"),
           B((5, 10.6, 5), (6.6, 11.0, 6.6), "slum_soup"), B((7, 10.6, 10), (8.4, 11.0, 11.4), "slum_soup")]
    block("soup_cauldron", "Soup Kitchen Cauldron", [pot], shape=(1, 0, 1, 15, 13, 15), light=13)

    # ---- heaps: (0) rags in every faded colour, (1) rags, a bundle tied with rope, an old boot, (2) bones and scrap
    rag = [B((1, 0, 2), (9, 4, 10), "slum_rag_grey"), B((6, 0, 5), (14, 5, 13), "slum_rag_brown"), B((3, 3, 6), (10, 7, 12), "slum_rag_red"),
           B((8, 4, 7), (13, 7.5, 11), "slum_patch"), B((2, 0, 11), (7, 2.5, 15), "slum_rag_blue"), B((10, 0, 1), (15, 2, 5), "slum_rag_cream"), B((5, 6.5, 8), (8, 8.5, 10), "slum_rag_green")]
    bundle = [B((1, 0, 1), (10, 3.5, 9), "slum_rag_blue"), B((3, 0, 6), (12, 4.5, 14), "slum_rag_grey"), B((7, 3, 3), (14, 9, 10), "slum_sacking"),
              B((7, 6.2, 2.9), (14.1, 6.8, 10.1), ROPE), B((10.2, 3, 2.9), (10.8, 9.1, 10.1), ROPE), B((9.6, 9, 5.6), (11.4, 10.6, 7.4), ROPE),
              B((1.5, 0, 10.5), (4.5, 5, 13.5), "leather"), B((1.5, 0, 13.5), (4.5, 2, 15.5), "leather")]
    bones = [B((1, 0, 3), (12, 2.4, 13), "slum_mud"), B((2, 2, 4), (11, 2.8, 5.2), "slum_bone", rot=("y", 22.5, (6, 2, 5))), B((4, 2, 8), (13, 2.8, 9.2), "slum_bone", rot=("y", -22.5, (8, 2, 8))),
             B((3, 2.4, 6), (4.6, 4.0, 7.6), "slum_bone"), B((9, 2.4, 10), (10.6, 4.0, 11.6), "slum_bone"), B((6, 2.4, 10), (9.4, 5.0, 13.4), "slum_bone"),
             B((11, 0, 11), (15, 4, 15), "keep_rust"), B((12, 0, 2), (15, 6, 5), IR), B((1.5, 0, 12), (5, 1.6, 15), "slum_rag_grey")]
    block("rag_pile", "Rag Heap", [rag, bundle, bones], shape=(1, 0, 1, 15, 8, 15), collide=False)

    # ---- the pawnbroker's shelves against the wall, every pledge tagged: (0) boots, a folded coat, a fiddle, a jug;
    # (1) a mantel clock, brass candlesticks, a short sword, a birdcage
    def shelf(top):
        els = [B((0.4, 0, 11), (1.6, 16, 16), W), B((14.4, 0, 11), (15.6, 16, 16), W), B((0.4, 0, 15.2), (15.6, 16, 16), BOARD, faces=("north",))]
        for y in ((0.6, 7.4, 14.4) if not top else (5.0, 11.6)):
            els.append(B((0.4, y, 10.6), (15.6, y + 0.8, 16), W))
        return els
    tag = lambda x, y, z: B((x, y, z), (x + 1.2, y + 1.6, z + 0.2), "parchment")
    shelf0 = shelf(False) + [B((2, 1.4, 12), (4.5, 5.5, 15), "leather"), B((4.6, 1.4, 12), (7, 5.0, 15), "leather"), B((8, 1.4, 11.5), (14, 3.6, 15.5), "slum_rag_blue"), B((8.4, 3.6, 11.8), (13.6, 5.2, 15.2), "slum_rag_brown"),
                             tag(3, 3, 11.8), tag(10, 2, 11.3),
                             B((2.4, 8.2, 12.6), (9.0, 9.8, 14.2), OAK), B((2.0, 8.2, 12.4), (5.4, 11.6, 14.4), OAK, rot=("y", 22.5, (4, 8, 13))), B((8.8, 8.6, 13.0), (12.6, 9.2, 13.6), W),
                             B((11, 8.2, 11.6), (14, 13, 14.6), "slum_pewter"), B((14, 10, 12.6), (14.6, 12.4, 13.4), "slum_pewter"), tag(6, 10, 12.4)]
    shelf1 = shelf(True) + [B((2, 5.8, 12), (6, 10.4, 15), W), B((2.6, 7.2, 11.9), (5.4, 9.8, 12.0), "stone"), B((3.8, 8.4, 11.8), (4.2, 9.6, 11.9), BLK), B((3.4, 10.4, 12.6), (4.6, 11.4, 14.4), "gold"),
                            B((7, 5.8, 13), (8, 11, 14), "gold"), B((6.6, 5.8, 12.6), (8.4, 6.4, 14.4), "gold"), B((9, 5.8, 13), (10, 10, 14), "gold"), B((8.6, 5.8, 12.6), (10.4, 6.4, 14.4), "gold"),
                            B((10.8, 12.4, 13.2), (15.2, 13.0, 13.8), STEEL), B((10.4, 12.0, 12.8), (11.0, 13.4, 14.2), "gold"),
                            B((11, 5.8, 11.6), (14.4, 6.4, 15), IR), *[B((x, 6.4, z), (x + 0.3, 10.4, z + 0.3), IR) for x, z in ((11.2, 11.8), (14.0, 11.8), (11.2, 14.6), (14.0, 14.6))],
                            B((11, 10.4, 11.6), (14.4, 11.0, 15), IR), B((12.2, 11.0, 12.8), (13.2, 12.6, 13.8), IR), B((12.2, 7.2, 13), (13.4, 8.6, 14.2), "slum_hen_brown"), tag(2.4, 12.4, 11.8), tag(12, 7, 11.4)]
    block("pawn_shelf", "Pawnbroker's Shelves", [shelf0, shelf1], shape=(0.4, 0, 10.6, 15.6, 16, 16))

    # ---- the pawnbroker's window board: a sloping board on trestles inside the window, a watch, rings, spectacles, a doll, a snuffbox
    display = [B((1, 0, 4), (2.4, 8, 5.4), OAK), B((13.6, 0, 4), (15, 8, 5.4), OAK), B((1, 0, 10.6), (2.4, 10, 12), OAK), B((13.6, 0, 10.6), (15, 10, 12), OAK),
               B((0.5, 8.6, 3), (15.5, 9.6, 13), "velvet_red", rot=("x", 22.5, (8, 9, 8))), B((0.5, 8.0, 3), (15.5, 8.6, 13), W, rot=("x", 22.5, (8, 9, 8))),
               B((3, 9.6, 5), (5.6, 10.2, 7.6), "gold", rot=("x", 22.5, (8, 9, 8))), B((3.8, 10.2, 5.8), (4.8, 10.4, 6.8), "linen", rot=("x", 22.5, (8, 9, 8))),
               B((7, 9.6, 5.4), (8, 10.4, 6.4), "gold", rot=("x", 22.5, (8, 9, 8))), B((8.6, 9.6, 5.8), (9.6, 10.4, 6.8), STEEL, rot=("x", 22.5, (8, 9, 8))),
               B((10.6, 9.6, 5), (14, 10.0, 6.0), STEEL, rot=("x", 22.5, (8, 9, 8))), B((4, 9.6, 9), (6.6, 10.8, 11), "slum_pewter", rot=("x", 22.5, (8, 9, 8))),
               B((9.6, 9.6, 8.6), (12, 14.6, 10.6), "slum_rag_red", rot=("x", 22.5, (8, 9, 8))), B((10, 14.6, 9), (11.6, 16, 10.4), "slum_pig", rot=("x", 22.5, (8, 9, 8))),
               tag(2, 9.8, 4.2), tag(12.6, 9.8, 4.2)]
    block("pawn_display", "Pawnbroker's Window Board", [display], shape=(0.5, 0, 3, 15.5, 12, 13))

    # ---- the slum's signs, on a wrought bracket out from the wall: (0) the pawnbroker's three golden balls, (1) the gin
    # shop's bottle and glass, (2) the rat-catcher's rat with a trap hung under it, (3) the soup kitchen's bowl and sun
    def bracket():
        return [B((7.2, 10, 14.4), (8.8, 15, 16), BLK), B((7.4, 13.6, 2), (8.6, 14.4, 16), BLK), B((7.6, 10.6, 9), (8.4, 11.4, 15), BLK, rot=("x", -45, (8, 11, 15))),
                B((7.5, 13.4, 3.6), (8.5, 14.6, 4.4), IR)]
    balls = bracket() + [B((7.7, 8.0, 3.7), (8.3, 13.6, 4.3), IR), B((5.6, 7.6, 3.6), (10.4, 8.2, 4.4), IR),
                         B((4.0, 4.2, 2.4), (7.2, 7.4, 5.6), "gold"), B((8.8, 4.2, 2.4), (12.0, 7.4, 5.6), "gold"), B((6.4, 0.6, 2.4), (9.6, 3.8, 5.6), "gold"),
                         B((5.4, 7.0, 3.8), (5.8, 7.6, 4.2), IR), B((10.2, 7.0, 3.8), (10.6, 7.6, 4.2), IR), B((7.8, 3.8, 3.8), (8.2, 7.6, 4.2), IR)]

    def board(k, extra=()):
        return bracket() + [B((4.4, 12.6, 3.8), (4.8, 13.6, 4.2), IR), B((11.2, 12.6, 3.8), (11.6, 13.6, 4.2), IR),
                            B((2, 3.6, 3.6), (14, 12.6, 4.4), f"slum_sign_{k}", uv={"north": FULL, "south": FULL}), *extra]
    trap = [B((7.8, 1.6, 3.8), (8.2, 3.6, 4.2), IR), B((5.6, 0.2, 2.6), (10.4, 1.6, 5.4), W), B((6, 1.6, 3.6), (10, 2.0, 4.4), STEEL)]
    block("shop_sign", "Slum Shop Sign", [balls, board(1), board(2, trap), board(3)], shape=(2, 0, 2, 14, 16, 16), collide=False)

    # ---- a chicken coop: (0) a little house of boards on legs, a ramp to its door, a hen on the ramp and one on the roof;
    # (1) a nesting crate with straw, a hen sitting, an egg
    def hen(x, y, z, mat="slum_hen", turn=0):
        r = ("y", turn, (x, y, z)) if turn else None
        return [B((x - 1.6, y, z - 2.2), (x + 1.6, y + 2.8, z + 2.0), mat, rot=r), B((x - 1.0, y + 2.0, z - 3.4), (x + 1.0, y + 4.2, z - 1.4), mat, rot=r),
                B((x - 0.4, y + 2.6, z - 4.2), (x + 0.4, y + 3.2, z - 3.4), "gold", rot=r), B((x - 0.3, y + 4.2, z - 3.0), (x + 0.3, y + 4.8, z - 1.8), "velvet_red", rot=r),
                B((x - 1.2, y + 1.4, z + 1.8), (x + 1.2, y + 3.6, z + 2.8), mat, rot=r)]
    coop = [*[B((x, 0, z), (x + 1.4, 5, z + 1.4), OAK) for x, z in ((2, 4), (12.6, 4), (2, 13.6), (12.6, 13.6))],
            B((1.6, 5, 3.6), (14.4, 12, 15.6), BOARD, faces=NS + WE + ("down",)), B((1.0, 11.4, 2.8), (15.0, 12.4, 16.0), "slum_board", rot=("x", -22.5, (8, 12, 9))),
            B((6, 5.6, 3.5), (10, 10, 3.7), "soot", faces=("north",)), B((6, 0, 0), (10, 0.6, 7), BOARD, rot=("x", -22.5, (8, 3, 3))),
            hen(8, 0.2, 2.0), hen(5, 12.6, 9, "slum_hen_brown", 22.5), B((3, 5, 3.4), (5, 6, 3.6), STRAW)]
    nest = [B((1, 0, 3), (15, 7, 15), CRATE, faces=NS + WE), B((1.4, 0, 3.4), (14.6, 6.4, 14.6), STRAW, faces=("up",)), B((0.6, 6.4, 2.6), (15.4, 7.2, 3.6), CRATEV),
            hen(6, 5.4, 10, "slum_hen_brown"), B((11, 6.4, 6), (12.4, 8.0, 7.6), "slum_hen"), B((10, 6.4, 11), (13, 7.0, 13), STRAW)]
    block("chicken_coop", "Chicken Coop", [coop, nest], shape=(1, 0, 1, 15, 14, 15.6))

    # ---- a raking shore: a rough timber leaned against a sagging wall, a wedge at its foot, a cleat on the wall at its head;
    # (0) the lower cell, (1) the upper (the timber continues to the wall)
    prop0 = [B((6.6, 0, 1.6), (9.4, 17.3, 4.4), W, rot=("x", 22.5, (8, 0, 3))), B((5.0, 0, 0.4), (11.0, 1.4, 6.0), OAK), B((6.2, 1.4, 0.6), (9.8, 3.0, 2.6), OAK)]
    prop1 = [B((6.6, 0, 1.6), (9.4, 17.3, 4.4), W, rot=("x", 22.5, (8, -16, 3))),
             B((5.2, 11.6, 14.6), (10.8, 15.6, 16), OAK), B((6.8, 12.6, 14.2), (7.6, 13.4, 14.6), BLK), B((8.4, 13.8, 14.2), (9.2, 14.6, 14.6), BLK)]
    block("prop_beam", "Raking Shore", [prop0, prop1], shape=(5.6, 0, 2, 10.4, 16, 16), collide=False)

    # ---- the straw pallet: a ticking sack stuffed with straw on the boards; (0) a grey blanket and a rolled coat for a
    # pillow, (1) the blanket kicked back, (2) a bare tick, straw poking out
    def tick():
        return [B((1.5, 0, 1), (14.5, 2.2, 15), "slum_tick"), B((2.2, 2.2, 1.8), (13.8, 2.8, 14.2), "slum_tick"), B((1.0, 0, 2), (1.5, 1.6, 14), "slum_tick"), B((14.5, 0, 2), (15.0, 1.6, 14), "slum_tick"),
                B((2, 0, 0.6), (5, 0.4, 2), STRAW), B((12, 0, 14), (15, 0.4, 15.6), STRAW), B((0.6, 0, 9), (2, 0.4, 12), STRAW)]
    pal0 = tick() + [B((1.2, 2.4, 1.2), (14.8, 3.2, 11), "slum_rag_grey"), B((1.0, 0.8, 1.2), (1.6, 3.2, 11), "slum_rag_grey"), B((14.4, 0.8, 1.2), (15.0, 3.2, 11), "slum_rag_grey"),
                     B((3, 2.6, 11.4), (13, 5.0, 14.4), "slum_rag_brown")]
    pal1 = tick() + [B((1.2, 2.4, 1.2), (14.8, 3.6, 5), "slum_patch"), B((1.4, 3.2, 4.6), (14.6, 4.0, 6.4), "slum_patch"), B((4, 2.6, 11), (12, 4.0, 14), "slum_rag_cream")]
    pal2 = tick() + [B((3, 2.6, 4), (6, 3.2, 7), STRAW), B((9, 2.6, 9), (13, 3.0, 12), STRAW), B((10, 2.4, 2), (13, 3.4, 3), "slum_sacking")]
    block("pallet", "Straw Pallet", [pal0, pal1, pal2], shape=(1, 0, 0.6, 15, 3, 15.6), collide=False)

    # ---- a poor hearth against the wall: a hob of rough stones, the fire, a kettle on a trivet, a pot from a crane, the soot
    hearth = [B((0.5, 0, 6), (15.5, 3, 16), "slum_stone", faces=NS + WE + ("up",)), B((2, 3, 8), (14, 3.2, 15), "slum_ash", faces=("up",)), flame(6, 3, 11, 3, 4), flame(10, 3, 12, 2.6, 3.4),
              B((0.5, 3, 12), (3, 14, 16), "slum_stone"), B((13, 3, 12), (15.5, 14, 16), "slum_stone"), B((0.5, 14, 11), (15.5, 16, 16), "slum_stone"),
              B((3, 3, 15.6), (13, 14, 16), "soot", faces=("north",)), B((2.2, 13, 13), (2.8, 13.6, 7), IR), B((2.0, 3, 6.8), (3.0, 13.6, 7.6), IR),
              B((7.6, 9, 9.6), (8.0, 13.6, 10.0), IR), B((2.8, 13.0, 9.6), (8.0, 13.6, 10.0), IR),
              B((5.6, 5.6, 7.6), (10.0, 9.0, 12.0), SOOT), B((5.2, 8.6, 7.2), (10.4, 9.2, 12.4), SOOT),
              B((9.8, 3.2, 8.0), (13.4, 6.2, 11.4), SOOT), B((10.8, 6.2, 9.0), (12.4, 6.8, 10.4), SOOT), B((13.4, 4.6, 9.4), (14.6, 5.4, 10.0), SOOT)]
    block("hearth", "Poor Hearth", [hearth], shape=(0.5, 0, 6, 15.5, 16, 16), light=13)

    # ---- lights: (0) a tallow candle stuck in a bottle's neck, wax run down it; (1) a rushlight nipped in its iron stand on a block of wood
    bottle = [B((6, 0, 6), (10, 5, 10), "slum_glass"), B((7, 5, 7), (9, 7.6, 9), "slum_glass"), B((6.6, 7.2, 6.6), (9.4, 7.8, 9.4), TAL), candle(8, 7.8, 8, 3.2),
              B((9.2, 3, 8.6), (9.8, 7.8, 9.2), TAL)]
    nip = [B((5, 0, 5), (11, 3, 11), OAK), B((7.6, 3, 7.6), (8.4, 11, 8.4), IR), B((7.0, 11, 7.6), (9.0, 11.6, 8.4), IR), B((8.6, 11.0, 7.7), (9.4, 13.6, 8.3), "slum_rag_cream", rot=("z", 22.5, (8.6, 11, 8))),
           flame(9.6, 13.0, 8, 1.4, 2.4), B((6.4, 11, 7.7), (7.0, 12.6, 8.3), IR)]
    block("candle", "Tallow Candle", [bottle, nip], shape=(5, 0, 5, 11, 14, 11), light=12, collide=False)

    # ---- the washerwoman's tub: a half-barrel of grey suds, the washboard leaning in it; (1) a basket of wet washing beside it
    tub = [B((2, 0, 2), (14, 7, 14), "keep_stave_v", faces=NS + WE + ("down",)), B((1.6, 1.2, 1.6), (14.4, 2.0, 14.4), IR), B((1.6, 5.2, 1.6), (14.4, 6.0, 14.4), IR),
           B((2.8, 6.0, 2.8), (13.2, 6.4, 13.2), "slum_water", faces=("up",)), B((4, 4, 9), (12, 15, 10.4), OAK, rot=("x", -22.5, (8, 6, 9.6))),
           *[B((4.6, y, 8.6), (11.4, y + 0.6, 9.0), "slum_pewter", rot=("x", -22.5, (8, 6, 9.6))) for y in (7, 8.4, 9.8, 11.2)], B((2.4, 6.2, 4), (6, 6.8, 7), "slum_rag_cream")]
    basket = [B((2, 0, 2), (14, 5, 14), "slum_wattle", faces=NS + WE + ("down",)), B((2.4, 4.4, 2.4), (13.6, 6.4, 13.6), LINEN), B((4, 6.4, 4), (9, 7.6, 8), "slum_rag_blue"),
              B((8, 6.0, 7), (12.4, 7.0, 12), "slum_rag_cream"), B((1.4, 4.4, 7.4), (2, 6.4, 8.6), "slum_wattle"), B((14, 4.4, 7.4), (14.6, 6.4, 8.6), "slum_wattle")]
    block("wash_tub", "Wash Tub", [tub, basket], shape=(1.4, 0, 1.6, 14.6, 10, 14.4))

    # ---- wattle hurdles for the sties and yards: (0) a panel, (1) the panel's gate tied to its stake with rope
    def hurdle(gate):
        els = [B((0.2, 0, 7.2), (1.6, 14, 8.8), OAK), B((14.4, 0, 7.2), (15.8, 14, 8.8), OAK), B((1.6, 1, 7.5), (14.4, 12.6, 8.5), "slum_wattle", uv={"north": (0, 2, 13, 14), "south": (0, 2, 13, 14)}),
               B((1.6, 12.4, 7.3), (14.4, 13.4, 8.7), "slum_wattle")]
        els += [B((x, 1, 7.4), (x + 0.8, 12.6, 8.6), OAK) for x in (4.6, 8.0, 11.4)]
        if gate:
            els += [B((14.2, 3, 7.0), (16, 4.2, 9.0), ROPE), B((14.2, 9.6, 7.0), (16, 10.8, 9.0), ROPE)]
        return els
    block("hurdle", "Wattle Hurdle", [hurdle(False), hurdle(True)], shape=(0, 0, 7.2, 16, 14, 8.8))

    # ---- a pig asleep in its muck: (0) a fat hog on its side, (1) a sow with two piglets at her belly
    def pig(x, z, s, mat="slum_pig"):
        return [B((x - 4 * s, 0, z - 3 * s), (x + 4 * s, 5 * s, z + 3.4 * s), mat), B((x + 4 * s, 0.5 * s, z - 2 * s), (x + 7 * s, 4 * s, z + 2 * s), mat),
                B((x + 7 * s, 1.2 * s, z - 1.2 * s), (x + 8 * s, 3 * s, z + 1.2 * s), "slum_pig_mud"), B((x + 5 * s, 3.6 * s, z - 2.2 * s), (x + 6 * s, 5 * s, z - 0.8 * s), mat),
                B((x + 5 * s, 3.6 * s, z + 0.8 * s), (x + 6 * s, 5 * s, z + 2.2 * s), mat), B((x - 3 * s, 0, z + 3.4 * s), (x - 1.6 * s, 1.4 * s, z + 6 * s), mat),
                B((x + 1.4 * s, 0, z + 3.4 * s), (x + 2.8 * s, 1.4 * s, z + 6 * s), mat), B((x - 4.6 * s, 3 * s, z - 0.3), (x - 4 * s, 4 * s, z + 0.3), "slum_pig_mud"),
                B((x - 4 * s, 0, z - 3 * s), (x + 4 * s, 2 * s, z + 3.4 * s), "slum_pig_mud", faces=("north",))]
    hog = [B((0, 0, 0), (16, 0.5, 16), "slum_mud", faces=("up",))] + pig(7, 7, 1.0)
    sow = [B((0, 0, 0), (16, 0.5, 16), "slum_mud", faces=("up",))] + pig(6, 5, 0.9) + pig(5, 12, 0.45) + pig(10, 12.6, 0.45)
    block("pig", "Sleeping Pig", [hog, sow], shape=(0, 0, 0, 16, 5, 16))

    # ---- the rat-catcher's: (0) wire cages of rats stacked on a crate, (1) his pole against the wall, traps and a string of rats on it
    def cage(x0, y0, z0, n):
        els = [B((x0, y0, z0), (x0 + 6, y0 + 0.6, z0 + 6), W), B((x0, y0 + 4.4, z0), (x0 + 6, y0 + 5.0, z0 + 6), W)]
        els += [B((x0 + i, y0 + 0.6, z0), (x0 + i + 0.25, y0 + 4.4, z0 + 0.25), IR) for i in (0, 1.5, 3, 4.5, 5.75)]
        els += [B((x0, y0 + 0.6, z0 + i), (x0 + 0.25, y0 + 4.4, z0 + i + 0.25), IR) for i in (1.5, 3, 4.5, 5.75)]
        els += [B((x0 + 5.75, y0 + 0.6, z0 + i), (x0 + 6, y0 + 4.4, z0 + i + 0.25), IR) for i in (1.5, 3, 4.5)]
        for k in range(n):
            rx, rz = x0 + 1.4 + k * 2.2, z0 + 2 + (k % 2) * 1.6
            els += [B((rx, y0 + 0.6, rz), (rx + 1.6, y0 + 1.8, rz + 2.6), "slum_rat"), B((rx + 0.6, y0 + 0.6, rz + 2.6), (rx + 0.9, y0 + 0.9, rz + 4.4), "slum_pig")]
        return els
    cages = [B((1, 0, 3), (15, 6, 15), CRATE, faces=NS + WE + ("up",))] + cage(1.6, 6, 4, 2) + cage(8.2, 6, 6, 1) + cage(4, 11, 7, 2)
    pole = [B((7.2, 0, 13.6), (8.8, 16, 15.2), W, rot=("z", 22.5, (8, 0, 14))), B((4, 14.2, 13.8), (9, 14.8, 14.4), IR),
            *[B((x, y, 13.6), (x + 1.4, y + 3.0, 14.6), "slum_rat") for x, y in ((4.2, 10.6), (5.8, 10.0), (11.6, 7.6))],
            *[B((x + 0.5, y - 1.6, 13.9), (x + 0.8, y, 14.3), "slum_pig") for x, y in ((4.2, 10.6), (5.8, 10.0), (11.6, 7.6))],
            B((10, 3, 14.6), (15, 4.4, 16), W), B((10.4, 4.4, 14.8), (14.6, 4.8, 15.8), STEEL), B((1.2, 4, 14.6), (5.4, 5.2, 16), W), B((1.6, 5.2, 14.8), (5.0, 7.2, 15.8), IR, faces=("north",)),
            B((12.6, 10, 15.2), (13.6, 11, 16), IR), B((12.8, 8.2, 14.6), (13.4, 10, 15.2), ROPE)]
    block("rat_cage", "Rat-Catcher's Cages", [cages, pole], shape=(1, 0, 3, 15, 16, 16))

    # ---- a wayside shrine on the wall: a little gabled box, the painted saint, two candles burning, a sprig in a jar
    shrine = [B((3, 4, 11), (13, 14, 16), W, faces=NS + WE + UD), B((3.6, 4.6, 11.4), (12.4, 13.4, 15.6), "slum_saint", faces=("north",), uv={"north": FULL}),
              B((2.4, 13.6, 10.4), (8.4, 14.6, 16), BOARD, rot=("z", 22.5, (8, 14, 13))), B((7.6, 13.6, 10.4), (13.6, 14.6, 16), BOARD, rot=("z", -22.5, (8, 14, 13))),
              B((7.6, 14.6, 10.4), (8.4, 17.4, 11.2), W), B((6.6, 16.2, 10.4), (9.4, 16.8, 11.2), W),
              B((2, 3, 8), (14, 4, 16), W), candle(4.4, 4, 9.6, 2.4), candle(11.6, 4, 9.6, 2.0),
              B((7, 4, 9), (9, 6.4, 11), "slum_glass"), B((7.6, 6.4, 9.8), (8.0, 9, 10.2), "slum_rag_green"), B((7.2, 8.4, 9.4), (9.0, 9.6, 10.6), "velvet_red")]
    block("shrine", "Wayside Shrine", [shrine], shape=(2, 3, 8, 14, 16, 16), light=11, collide=False)
