"""The thieves' market's own pieces (docs/capital-plan.md, "Thieves' market: bygget"): the fence's stall (a trestle under
a cloth, laid with stolen silver, jewellery, blades or good clothes), the forger's desk (seals, wax, a candle; papers,
a sealed warrant, his lens), the lockpick maker's board (picks, rakes, keys and a cut-open lock on pegs), the poisoner's
shelf (vials and stoppered bottles over a cupboard, dried herbs hung under a top shelf), the guild master's curtain (heavy
red velvet on rings, drawn or tied back), the dice table (a barrel head with dice and cups, or cards and coin, a candle
stuck in its own wax), hanging cloths strung between the pillars, and the guild master's chair (scavenged, carved, furred).

Everything faces north (front to z = 0, its back against a wall at z = 16). Shadowy but warm: dark oak, worn cloth,
tarnished silver and the light of tallow."""
from castle_furniture_arcane import _tex
from castle_furniture_hall import flat, mirror

NS, WE, UD = ("north", "south"), ("west", "east"), ("up", "down")
FULL = {f: (0, 0, 16, 16) for f in ("north", "south", "west", "east", "up", "down")}


def _cloth(base, dark, seed, rag=False):
    """A worn cloth: a weave, darker folds down it; ragged: a few holes at the hem rows."""
    def f(x, y, r):
        if rag and y >= 14 and r.random() < 0.35:
            return None
        c = dark if x % 5 == 2 else base
        return tuple(v - 10 for v in c) if (x + y) % 2 else c
    return _tex(f, seed, 4)


def _papers(seed):
    def f(x, y, r):
        if y % 3 == 1 and 2 <= x <= 13 and r.random() < 0.8:
            return (92, 78, 60)
        return (228, 214, 180) if (x + y) % 7 else (210, 196, 160)
    return _tex(f, seed, 3)


def _vials(seed):
    """Rows of little bottles seen from the front: green, violet, amber, a blood-red one, corks over them."""
    cols = ((70, 150, 70), (130, 70, 160), (210, 150, 50), (150, 30, 40), (60, 120, 140))
    def f(x, y, r):
        k = x // 3
        if x % 3 == 2:
            return (52, 40, 30)
        if y % 8 in (0, 1):
            return (150, 118, 78) if y % 8 == 1 else (52, 40, 30)
        c = cols[(k + y // 8 * 2) % len(cols)]
        return tuple(min(255, v + 50) for v in c) if x % 3 == 0 and y % 8 == 3 else c
    return _tex(f, seed, 3)


def _textures():
    return {"th_red": _cloth((128, 34, 36), (98, 24, 28), 3001), "th_green": _cloth((50, 86, 52), (36, 64, 40), 3002),
            "th_ochre": _cloth((176, 128, 52), (140, 98, 36), 3003), "th_blue": _cloth((52, 66, 108), (38, 48, 84), 3004),
            "th_rag_red": _cloth((140, 46, 40), (104, 30, 28), 3005, True), "th_rag_ochre": _cloth((170, 124, 56), (132, 92, 40), 3006, True),
            "th_rag_green": _cloth((60, 92, 60), (42, 68, 44), 3007, True), "th_rag_blue": _cloth((60, 74, 112), (42, 52, 86), 3008, True),
            "th_papers": _papers(3009), "th_vials": _vials(3010),
            "th_silver": _tex(lambda x, y, r: (196, 200, 206) if (x + y) % 4 else (150, 154, 162), 3011, 6),
            "th_wood": _tex(lambda x, y, r: (62, 44, 30) if y % 4 == 3 else (84, 60, 40) if (x * 3 + y) % 9 else (74, 52, 34), 3012, 4)}


def register(F):
    F.mats.update(_textures())
    B = F.box
    IR, BLK, SOOT, OAK, W, WAX, GOLD, LEATHER = "iron", "black_steel", "soot", "oak", "th_wood", "wax", "gold", "leather"
    SIL, RED, VEL, FRINGE, TAL = "th_silver", "th_red", "velvet_red", "cath_fringe", "slum_tallow"

    def block(bid, name, parts, **kw):
        F.block("castle_thieves_" + bid, name, [flat(p) for p in parts], **kw)

    def flame(x, y, z, w=1.6, h=2.2):
        return F.cross((x, y, z), w, h)

    def candle(x, y, z, h=3.0, r=0.7):
        return [B((x - r, y, z - r), (x + r, y + h, z + r), TAL), B((x - r - 0.5, y, z - r - 0.5), (x + r + 0.5, y + 0.5, z + r + 0.5), TAL),
                B((x - 0.12, y + h, z - 0.12), (x + 0.12, y + h + 0.5, z + 0.12), SOOT), *flame(x, y + h + 0.2, z, 1.4, 2.0)]

    # ---- the fence's stall: a dark trestle, a cloth over it falling in front, the goods on top
    def trestle(cloth):
        return [B((0.4, 0, 2.4), (1.6, 11.0, 3.6), W), B((14.4, 0, 2.4), (15.6, 11.0, 3.6), W), B((0.4, 0, 12.4), (1.6, 11.0, 13.6), W), B((14.4, 0, 12.4), (15.6, 11.0, 13.6), W),
                B((0, 11.0, 1.6), (16, 12.0, 14.4), W), B((-0.2, 12.0, 1.4), (16.2, 12.3, 14.6), cloth, faces=("up",)),
                B((-0.2, 6.4, 1.2), (16.2, 12.3, 1.5), cloth, uv={"north": (0, 2, 16, 8)}), B((1.6, 3.0, 2.8), (14.4, 3.8, 3.4), W)]

    def stick(x, z, h=5.0):
        """A silver candlestick."""
        return [B((x - 1.2, 12.3, z - 1.2), (x + 1.2, 12.8, z + 1.2), SIL), B((x - 0.4, 12.8, z - 0.4), (x + 0.4, 12.3 + h, z + 0.4), SIL),
                B((x - 0.9, 12.3 + h, z - 0.9), (x + 0.9, 12.8 + h, z + 0.9), SIL), B((x - 0.5, 12.8 + h, z - 0.5), (x + 0.5, 14.6 + h, z + 0.5), WAX)]

    def goblet(x, z):
        return [B((x - 0.9, 12.3, z - 0.9), (x + 0.9, 12.6, z + 0.9), SIL), B((x - 0.25, 12.6, z - 0.25), (x + 0.25, 14.0, z + 0.25), SIL),
                B((x - 1.0, 14.0, z - 1.0), (x + 1.0, 16.0, z + 1.0), SIL)]
    silver = trestle(RED) + stick(3.0, 6.0) + stick(5.4, 10.4, 3.6) + goblet(8.0, 5.0) + goblet(10.0, 7.4) + [
        B((9.6, 12.3, 9.6), (15.0, 12.7, 13.8), SIL), B((10.4, 12.7, 10.4), (14.2, 12.9, 13.0), "cath_gold", faces=("up",)),        # a salver
        B((11.0, 12.3, 3.0), (15.2, 13.0, 4.6), SIL, rot=("x", 45, (13, 12.3, 3.8))), B((2.0, 12.3, 12.2), (5.0, 15.0, 14.0), SIL)]      # a plate stood up, a jug
    jewels = trestle("th_blue") + [B((1.6, 12.3, 3.0), (9.4, 13.3, 9.0), "th_wood"), B((2.0, 13.3, 3.4), (9.0, 13.5, 8.6), VEL, faces=("up",))]
    for x, z in ((3.0, 4.4), (5.0, 4.4), (7.0, 4.4), (3.0, 6.4), (5.0, 6.4), (7.0, 6.4)):
        jewels += [B((x - 0.5, 13.5, z - 0.5), (x + 0.5, 14.2, z + 0.5), GOLD if (x + z) % 3 else SIL)]
    jewels += [B((10.6, 12.3, 5.0), (15.0, 15.4, 9.0), "th_wood"), B((10.6, 15.4, 9.0), (15.0, 18.6, 9.6), "th_wood", rot=("x", -22.5, (12.8, 15.4, 9.0))),
               B((11.2, 15.0, 5.6), (14.4, 15.5, 8.4), GOLD, faces=("up",)), B((2.6, 12.3, 10.4), (9.0, 12.6, 11.0), GOLD), B((5.4, 12.3, 11.0), (6.2, 12.6, 13.0), GOLD),
               B((5.0, 12.3, 12.8), (6.6, 13.1, 13.8), "arc_agate_blue"), B((10.2, 12.3, 11.0), (12.0, 13.6, 12.8), SIL), B((12.6, 12.3, 11.4), (14.6, 12.8, 13.4), GOLD)]
    blades = trestle("th_green")
    for z, rot in ((4.0, 0), (7.0, 22.5), (10.0, -22.5)):
        r = ("y", rot, (8, 12.5, z)) if rot else None
        blades += [B((2.0, 12.3, z - 0.5), (11.0, 12.7, z + 0.5), "steel", rot=r), B((11.0, 12.3, z - 1.4), (11.6, 13.1, z + 1.4), GOLD, rot=r),
                   B((11.6, 12.4, z - 0.45), (14.0, 12.9, z + 0.45), LEATHER, rot=r), B((14.0, 12.3, z - 0.7), (14.8, 13.0, z + 0.7), GOLD, rot=r)]
    blades += [B((1.4, 12.3, 12.0), (14.6, 13.0, 13.4), LEATHER), B((1.0, 12.3, 11.6), (2.0, 13.2, 13.8), "steel"),                   # a sword in its scabbard
               B((13.0, 12.3, 1.8), (15.0, 15.6, 3.2), "steel", rot=("z", 22.5, (14, 12.3, 2.5)))]
    clothes = trestle(RED) + [B((1.4, 12.3, 2.6), (8.0, 14.0, 9.0), "th_blue"), B((1.6, 14.0, 3.0), (7.8, 15.4, 8.6), "th_ochre"), B((2.0, 15.4, 3.4), (7.4, 16.4, 8.2), "eastmarket_fur_brown"),
                              B((9.0, 12.3, 3.0), (11.4, 17.0, 6.0), LEATHER), B((9.0, 12.3, 1.6), (11.4, 13.8, 3.0), LEATHER), B((12.0, 12.3, 3.0), (14.4, 17.0, 6.0), LEATHER),
                              B((12.0, 12.3, 1.6), (14.4, 13.8, 3.0), LEATHER), B((8.6, 12.3, 8.6), (15.0, 13.4, 13.6), "th_green"), B((9.6, 13.4, 9.6), (14.0, 15.6, 12.6), "wool_grey"),
                              B((9.0, 15.6, 9.0), (14.6, 16.0, 13.2), "wool_grey")]
    block("fence_stall", "Fence's Stall", [silver, jewels, blades, clothes], shape=(0, 0, 1, 16, 14, 15))

    # ---- the forger's desk: a slope desk on stout legs; 0 the left (candle, seals, wax, ink), 1 the right (papers, a warrant, the lens)
    def desk():
        return [B((0.6, 0, 3.0), (2.2, 11.0, 4.6), W), B((13.8, 0, 3.0), (15.4, 11.0, 4.6), W), B((0.6, 0, 12.4), (2.2, 12.0, 14.0), W), B((13.8, 0, 12.4), (15.4, 12.0, 14.0), W),
                B((0, 11.0, 2.0), (16, 12.0, 15.0), W), B((0.2, 12.0, 4.0), (15.8, 13.0, 14.6), W, rot=("x", -22.5, (8, 12, 14.6))), B((1.0, 4.0, 13.0), (15.0, 9.0, 14.4), W)]
    left = desk() + candle(3.0, 13.6, 11.0, 2.6) + [B((5.6, 13.6, 10.4), (7.4, 15.6, 12.2), BLK), B((5.9, 15.6, 10.7), (7.1, 16.0, 11.9), SOOT),        # the inkwell, its pen
                                                   B((6.3, 15.6, 11.0), (6.7, 19.0, 11.4), "white_feather" if False else "linen", rot=("z", 22.5, (6.5, 15.6, 11.2))),
                                                   B((9.0, 13.6, 10.6), (10.4, 16.0, 12.0), "keep_bronze"), B((8.6, 13.6, 10.2), (10.8, 14.2, 12.4), "keep_bronze"),   # a seal
                                                   B((11.4, 13.6, 10.8), (12.6, 15.6, 12.0), "keep_bronze"), B((11.0, 13.6, 10.4), (13.0, 14.2, 12.4), "keep_bronze"),
                                                   B((2.0, 13.0, 4.6), (13.0, 13.4, 9.6), "th_papers", rot=("x", -22.5, (8, 12, 14.6))),
                                                   B((13.4, 13.6, 10.6), (15.4, 14.4, 11.4), RED), B((12.6, 13.6, 4.0), (14.6, 14.0, 6.0), RED, rot=("x", -22.5, (8, 12, 14.6)))]
    right = desk() + [B((1.0, 13.6, 10.0), (8.0, 15.4, 13.8), "th_papers"), B((1.4, 15.4, 10.4), (7.4, 15.8, 13.4), "parchment"),
                      B((2.0, 13.0, 4.2), (10.0, 13.5, 9.8), "parchment", rot=("x", -22.5, (8, 12, 14.6))), B((5.0, 13.5, 6.0), (7.0, 13.9, 8.0), RED, rot=("x", -22.5, (8, 12, 14.6))),
                      B((5.6, 13.0, 4.6), (6.4, 13.6, 5.6), RED, rot=("x", -22.5, (8, 12, 14.6))),                            # the warrant, its red seal and ribbon
                      B((11.6, 13.6, 10.6), (13.0, 14.0, 12.0), "keep_bronze"), B((12.0, 14.0, 11.0), (12.6, 17.0, 11.6), "keep_bronze"),
                      B((10.6, 17.0, 10.0), (14.0, 20.4, 10.8), "keep_bronze"), B((11.2, 17.6, 9.9), (13.4, 19.8, 10.0), "arc_glass", shade=False)]   # the lens on its stand
    block("forger_desk", "Forger's Desk", [left, right], shape=(0, 0, 2, 16, 15, 15), light=10)

    # ---- the lockpick maker's board: a board on the wall with pegs; 0 picks, rakes, tension irons, keys; 1 cut-open locks, a padlock, a roll of tools
    board = [B((1.0, 1.0, 15.0), (15.0, 15.0, 16.0), W), B((1.0, 1.0, 14.4), (15.0, 2.0, 15.0), W), B((1.0, 14.0, 14.4), (15.0, 15.0, 15.0), W)]
    picks = board[:]
    for i, x in enumerate((2.6, 4.2, 5.8, 7.4, 9.0)):
        picks += [B((x - 0.2, 6.0, 14.7), (x + 0.2, 12.6, 15.0), "steel"), B((x - 0.5, 12.6, 14.4), (x + 0.5, 13.6, 15.0), W),
                  B((x - 0.2, 5.4 + (i % 3) * 0.4, 14.7), (x + 0.8, 6.0 + (i % 3) * 0.4, 15.0), "steel")]
    for x, y, big in ((11.6, 11.0, True), (13.2, 11.6, False), (11.0, 6.0, False), (13.0, 5.0, True)):
        k = 1.4 if big else 1.0
        picks += [B((x - 0.8 * k, y, 14.5), (x + 0.8 * k, y + 1.6 * k, 15.0), "keep_bronze" if big else IR), B((x - 0.25 * k, y - 3.2 * k, 14.6), (x + 0.25 * k, y, 14.9), "keep_bronze" if big else IR),
                  B((x, y - 3.2 * k, 14.6), (x + 0.9 * k, y - 2.4 * k, 14.9), "keep_bronze" if big else IR)]
    picks += [B((2.0, 2.6, 14.4), (9.6, 3.4, 15.0), LEATHER), B((2.4, 3.4, 14.6), (9.2, 4.6, 14.9), "steel", faces=("north",))]
    locks = board[:] + [B((2.0, 8.0, 13.4), (7.0, 13.0, 15.0), "keep_bronze"), B((2.6, 8.6, 13.3), (6.4, 12.4, 13.4), BLK, faces=("north",)),
                        B((3.2, 9.4, 13.2), (3.8, 11.8, 13.3), GOLD, faces=("north",)), B((4.4, 9.0, 13.2), (5.0, 11.4, 13.3), GOLD, faces=("north",)),
                        B((5.6, 9.6, 13.2), (6.0, 11.8, 13.3), GOLD, faces=("north",)),                                  # a lock cut open: its pins
                        B((9.6, 7.6, 13.6), (13.6, 11.6, 15.0), IR), B((10.2, 11.6, 14.0), (10.8, 14.0, 14.6), IR), B((12.4, 11.6, 14.0), (13.0, 14.0, 14.6), IR),
                        B((10.8, 13.4, 14.0), (12.4, 14.0, 14.6), IR), B((11.2, 8.4, 13.5), (12.0, 9.6, 13.6), SOOT, faces=("north",)),
                        B((2.0, 2.6, 13.0), (14.0, 5.0, 15.0), LEATHER), B((2.6, 3.0, 12.8), (13.4, 4.6, 13.0), "steel", faces=("north",))]
    block("lockpick_board", "Lockpick Board", [picks, locks], shape=(1, 1, 13, 15, 15, 16), collide=False)

    # ---- the poisoner's shelf: 0 a cupboard with shelves of vials over it, a mortar on top; 1 a top shelf of jars over bunches of herbs
    cup = [B((0.4, 0, 10.0), (15.6, 7.0, 16.0), W), B((1.0, 1.0, 9.6), (7.8, 6.4, 10.0), "th_wood"), B((8.2, 1.0, 9.6), (15.0, 6.4, 10.0), "th_wood"),
           B((6.8, 3.2, 9.2), (7.4, 4.4, 9.6), "keep_bronze"), B((8.6, 3.2, 9.2), (9.2, 4.4, 9.6), "keep_bronze"),
           B((0, 7.0, 9.6), (16, 7.8, 16.0), W), B((0.4, 7.8, 15.0), (15.6, 16.0, 16.0), W), B((0.4, 7.8, 10.4), (1.2, 16.0, 15.0), W), B((14.8, 7.8, 10.4), (15.6, 16.0, 15.0), W),
           B((1.2, 11.6, 10.4), (14.8, 12.2, 15.0), W), B((1.2, 7.8, 13.4), (14.8, 11.6, 14.0), "th_vials", uv={"north": (0, 4, 16, 8)}),
           B((1.2, 12.2, 13.4), (14.8, 15.6, 14.0), "th_vials", uv={"north": (0, 12, 16, 16)})]
    for x, z, h, m in ((2.6, 11.8, 2.6, "arc_brew"), (5.0, 11.4, 3.0, "craft_glass_green"), (12.4, 11.6, 2.4, "craft_glass_amber")):
        cup += [B((x - 0.9, 12.2, z - 0.9), (x + 0.9, 12.2 + h, z + 0.9), m), B((x - 0.4, 12.2 + h, z - 0.4), (x + 0.4, 12.6 + h, z + 0.4), "eastmarket_cork")]
    cup += [B((8.4, 12.2, 11.0), (10.6, 15.0, 13.0), "slum_bone"), B((8.8, 15.0, 11.4), (10.2, 15.4, 12.6), SOOT),                          # a bottle with a skull cut on it
            B((8.9, 13.2, 10.9), (9.4, 13.8, 11.0), SOOT, faces=("north",)), B((9.6, 13.2, 10.9), (10.1, 13.8, 11.0), SOOT, faces=("north",))]
    top = [B((0, 13.0, 9.0), (16, 14.0, 16.0), W), B((1.0, 9.0, 15.2), (2.0, 13.0, 16.0), W), B((14.0, 9.0, 15.2), (15.0, 13.0, 16.0), W)]
    for x, h, m in ((2.0, 2.4, "cata_clay"), (5.0, 1.8, "craft_glass_green"), (8.0, 2.8, "inn_stoneware"), (11.0, 2.0, "arc_brew"), (13.8, 1.6, "cata_clay")):
        top += [B((x - 1.0, 14.0, 11.0), (x + 1.0, 14.0 + h, 13.0), m), B((x - 0.5, 14.0 + h, 11.5), (x + 0.5, 14.4 + h, 12.5), "eastmarket_cork")]
    top += [B((1.0, 12.4, 10.0), (15.0, 12.8, 10.6), "keep_rope")]
    for i, x in enumerate((2.4, 5.0, 7.6, 10.2, 12.8)):
        top += [B((x - 1.0, 6.6 + (i % 2), 9.4), (x + 1.0, 12.4, 11.2), "arc_herb_%d" % (i % 4)), B((x - 0.6, 5.6 + (i % 2), 9.6), (x + 0.6, 6.6 + (i % 2), 11.0), "arc_herb_%d" % ((i + 1) % 4))]
    block("poison_shelf", "Poisoner's Shelf", [cup, top], shape=(0, 0, 9, 16, 16, 16))

    # ---- the curtain: heavy red velvet in deep folds hung from rings on an iron rail; 0/1 drawn, 2/3 tied back to the left
    def folds(x0, x1, y0, y1, step=2.0):
        out = []
        x, k = x0, 0
        while x < x1 - 0.01:
            xe = min(x1, x + step)
            out.append(B((x, y0, 7.0 if k % 2 else 7.8), (xe, y1, 8.6 if k % 2 else 9.4), VEL))
            x, k = xe, k + 1
        return out
    low0 = folds(0, 16, 0.4, 16) + [B((0, 0, 7.0), (16, 0.6, 9.4), FRINGE)]
    up0 = folds(0, 16, 0, 14.0) + [B((-0.2, 14.6, 7.8), (16.2, 15.4, 8.6), BLK)] + [B((x, 13.8, 7.6), (x + 1.2, 15.8, 8.8), "keep_bronze") for x in (1.0, 5.0, 9.0, 13.0)]
    low2 = folds(0, 4.4, 0.4, 16, 1.4) + [B((0, 0, 7.0), (4.4, 0.6, 9.4), FRINGE), B((-0.2, 8.0, 6.6), (5.0, 9.4, 9.8), "cath_gold"), B((3.8, 4.0, 7.6), (5.0, 8.0, 8.6), "cath_gold")]
    up2 = folds(0, 5.0, 0, 14.0, 1.6) + [B((-0.2, 14.6, 7.8), (16.2, 15.4, 8.6), BLK)] + [B((x, 13.8, 7.6), (x + 1.2, 15.8, 8.8), "keep_bronze") for x in (1.0, 3.4, 9.0, 13.0)]
    block("curtain", "Guild Curtain", [low0, up0, low2, up2], shape=(0, 0, 6.5, 16, 16, 9.5), collide=False)

    # ---- the dice table: a barrel stood on end with a round head for a table; 0 dice and cups and coin, 1 cards fanned, coin, a knife
    def barrel():
        out = [B((3.0, 0, 3.0), (13.0, 10.0, 13.0), W), B((2.6, 1.4, 2.6), (13.4, 2.4, 13.4), IR), B((2.6, 7.6, 2.6), (13.4, 8.6, 13.4), IR),
               B((1.6, 10.0, 1.6), (14.4, 11.4, 14.4), OAK), B((2.4, 10.0, 1.0), (13.6, 11.4, 15.0), OAK), B((1.0, 10.0, 2.4), (15.0, 11.4, 13.6), OAK)]
        return out
    dice = barrel() + candle(12.4, 11.4, 12.4, 2.0) + [B((4.0, 11.4, 4.0), (5.4, 12.8, 5.4), "linen"), B((6.6, 11.4, 5.0), (8.0, 12.8, 6.4), "linen", rot=("y", 22.5, (7.3, 11.4, 5.7))),
                                                       B((4.3, 12.8, 4.5), (4.7, 12.81, 4.9), SOOT, faces=("up",)), B((7.0, 12.8, 5.4), (7.6, 12.81, 6.0), SOOT, faces=("up",)),
                                                       B((9.0, 11.4, 3.6), (11.0, 14.4, 5.6), LEATHER), B((3.4, 11.4, 9.0), (5.4, 13.4, 11.0), LEATHER, rot=("z", 45, (4.4, 11.4, 10))),
                                                       B((7.0, 11.4, 9.4), (9.6, 12.4, 11.6), "work_coins"), B((10.0, 11.4, 7.6), (11.4, 12.0, 9.0), GOLD), B((5.6, 11.4, 12.0), (7.0, 11.8, 13.4), "th_silver")]
    cards = barrel() + candle(3.4, 11.4, 12.6, 2.4) + [B((4.0, 11.4, 3.6), (7.0, 11.6, 7.4), "inn_card", rot=("y", 22.5, (5.5, 11.4, 5.5))),
                                                       B((6.0, 11.5, 4.0), (9.0, 11.7, 7.8), "inn_card", rot=("y", -22.5, (7.5, 11.5, 5.9))), B((9.4, 11.4, 9.0), (12.4, 12.6, 12.0), "inn_card"),
                                                       B((10.0, 11.4, 3.6), (12.6, 12.8, 6.0), "work_coins"), B((6.4, 11.4, 9.6), (8.0, 12.0, 11.2), GOLD),
                                                       B((7.8, 11.4, 7.6), (8.4, 14.6, 8.2), "steel", rot=("z", 22.5, (8.1, 11.4, 7.9))), B((7.7, 14.2, 7.5), (8.5, 16.0, 8.3), LEATHER, rot=("z", 22.5, (8.1, 11.4, 7.9)))]
    block("dice_table", "Dice Table", [dice, cards], shape=(1, 0, 1, 15, 13, 15), light=9)

    # ---- hanging cloths on a rope between the pillars: ragged hems, four colours, pegged
    def hang(mat, drop):
        return [B((0, 15.0, 7.8), (16, 15.4, 8.2), "keep_rope"), B((0.4, 15.0 - drop, 7.85), (15.6, 15.2, 8.15), mat, uv={"north": FULL["north"], "south": FULL["south"]}),
                B((1.0, 14.6, 7.6), (1.6, 15.8, 8.4), OAK), B((14.4, 14.6, 7.6), (15.0, 15.8, 8.4), OAK), B((7.6, 14.6, 7.6), (8.2, 15.8, 8.4), OAK)]
    block("hanging_cloth", "Hanging Cloth", [hang("th_rag_red", 13.0), hang("th_rag_ochre", 11.0), hang("th_rag_green", 12.4), hang("th_rag_blue", 10.4)],
          shape=(0, 2, 7, 16, 16, 9), collide=False)

    # ---- the guild master's chair: 0 the seat (carved legs, arms, a fur thrown over it), 1 the tall back with its crest (a dagger crossed with a key)
    seat = [B((2.0, 0, 2.0), (4.0, 9.0, 4.0), W), B((12.0, 0, 2.0), (14.0, 9.0, 4.0), W), B((2.0, 0, 12.0), (4.0, 16.0, 14.0), W), B((12.0, 0, 12.0), (14.0, 16.0, 14.0), W),
            B((1.6, 7.0, 1.6), (14.4, 9.0, 14.4), W), B((2.4, 9.0, 2.4), (13.6, 10.2, 13.0), VEL), B((1.0, 9.0, 2.0), (3.0, 14.0, 13.0), W), B((13.0, 9.0, 2.0), (15.0, 14.0, 13.0), W),
            B((0.6, 13.6, 1.2), (3.4, 15.0, 4.4), W), B((12.6, 13.6, 1.2), (15.4, 15.0, 4.4), W),
            B((3.0, 10.2, 3.0), (13.0, 11.0, 13.0), "eastmarket_fur_grey"), B((4.0, 4.0, 1.0), (12.0, 10.2, 1.6), "eastmarket_fur_grey"),
            B((2.4, 1.0, 1.6), (13.6, 2.0, 2.4), W), B((2.0, 9.0, 13.0), (14.0, 16.0, 14.0), W)]
    back = [B((2.0, 0, 12.0), (4.0, 14.0, 14.0), W), B((12.0, 0, 12.0), (14.0, 14.0, 14.0), W), B((2.0, 0, 13.0), (14.0, 12.0, 14.0), VEL, faces=("north",) + WE),
            B((2.4, 0, 13.2), (13.6, 12.0, 14.0), W, faces=("south", "up")), B((1.4, 12.0, 11.6), (14.6, 14.0, 14.4), W), B((4.0, 14.0, 12.0), (12.0, 15.6, 14.0), W),
            B((6.0, 15.6, 12.0), (10.0, 16.8, 14.0), W), B((1.6, 14.0, 12.2), (3.0, 16.4, 13.8), W), B((13.0, 14.0, 12.2), (14.4, 16.4, 13.8), W),
            B((3.6, 4.0, 12.6), (12.4, 4.6, 13.0), GOLD, rot=("z", 45, (8, 6.4, 12.8))), B((7.6, 2.2, 12.6), (8.4, 10.8, 13.0), "steel", rot=("z", -45, (8, 6.4, 12.8))),
            B((5.4, 7.6, 12.5), (7.0, 9.2, 12.9), GOLD, rot=("z", 45, (8, 6.4, 12.8))), B((9.0, 3.6, 12.5), (10.6, 5.2, 12.9), "steel", rot=("z", -45, (8, 6.4, 12.8)))]
    block("master_chair", "Guild Master's Chair", [seat, back], shape=(1, 0, 1, 15, 16, 15))
