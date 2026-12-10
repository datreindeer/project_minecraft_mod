"""Lindholt's own pieces (worldgen/Lindholt.java, docs/wardens-clearing-plan.md §9): the household goods of a hunter-gatherer
people of The Warded Wood. A hide laced into its stretching frame, bundles of herbs hung from the roof to dry, a pelt pinned to
the wall, spears in a rack, a split-log bench, a wicker basket of berries, a stump stool and a deer skull with its antlers.
Bark, raw wood, hide, fur, sinew, bone and flint; nothing sawn, nothing bought.

Everything faces north (front to z = 0, a wall piece's wall behind z = 16); a run east-west has part 1 its west end, 2 the
middle, 3 its east end."""
import math

from castle_furniture_arcane import _tex


def _bark(x, y, r):
    """Rough bark in vertical ridges."""
    g = math.sin(x * 1.9 + math.sin(y * 0.5) * 1.2) + 0.5 * math.sin(y * 0.3 + x)
    return (104, 80, 56) if g > 0.9 else (58, 44, 32) if g < -0.8 else (82, 62, 44)


def _split(x, y, r):
    """The pale split face of a log, grain along x."""
    g = math.sin(y * 2.2 + math.sin(x * 0.4) * 1.1)
    return (196, 160, 112) if g > 0.6 else (160, 124, 82) if g < -0.7 else (180, 144, 98)


def _rings(x, y, r):
    d = math.hypot(x - 7.5, y - 7.5)
    if d > 7.2:
        return (82, 62, 44)
    return (150, 114, 74) if int(d * 1.2) % 2 else (186, 150, 104)


def _hide(x, y, r):
    """Scraped deer hide: pale and patchy, darker toward its edges."""
    e = min(x, y, 15 - x, 15 - y)
    base = (214, 186, 140) if e > 2 else (186, 152, 106) if e > 0 else (150, 116, 76)
    return tuple(v - 12 for v in base) if math.sin(x * 0.9 + y * 0.5) + math.sin(y * 0.7) > 1.3 else base


def _fur(base, dark, light):
    def fn(x, y, r):
        g = math.sin(x * 1.3 + y * 0.4) + math.sin(y * 0.9 - x * 0.6)    # tufts that lie the same way
        return light if g > 1.25 else dark if g < -1.1 or r.random() < 0.08 else base
    return fn


def _sinew(x, y, r):
    return (206, 182, 132) if (x + y) % 2 else (176, 150, 104)


def _herb(base, flower):
    def fn(x, y, r):
        if flower and y < 5 and r.random() < 0.5:
            return flower
        return tuple(min(255, int(v * (0.75 + r.random() * 0.5))) for v in base)
    return fn


def _wicker(x, y, r):
    over = (x // 2 + y) % 2 == 0
    return (186, 140, 72) if over else (128, 90, 44)


def _berries(x, y, r):
    n = r.random()
    return (86, 120, 58) if n > 0.85 else (196, 38, 50) if n > 0.4 else (132, 22, 36)


def _bone(x, y, r):
    return (232, 222, 196) if (x * 3 + y) % 5 else (204, 192, 164)


def _flint(x, y, r):
    return (120, 114, 122) if r.random() > 0.65 else (66, 62, 70)


def _meat(x, y, r):
    """Dried meat in strips: dark red-brown, a pale line of fat here and there."""
    if (y * 3 + x) % 11 == 0:
        return (196, 160, 130)
    return (110, 40, 30) if math.sin(y * 1.1 + x * 0.3) > 0.4 else (84, 30, 24) if r.random() > 0.2 else (132, 56, 40)


def _cord(x, y, r):
    """Twisted plant-fibre cord."""
    return (150, 128, 82) if (x + y) % 3 else (112, 92, 56)


def _sod_top(x, y, r):
    """Living turf seen from above: grass of uneven shade with no pattern to it, a dry blade or a speck of moss here and there."""
    n = r.random()
    if n < 0.04:
        return (152, 140, 80)
    if n < 0.07:
        return (60, 92, 44)
    return (98, 138, 58) if n < 0.45 else (86, 124, 52) if n < 0.8 else (110, 150, 64)


def _sod_cut(x, y, r):
    """The cut edge of a thick turf: grass and roots on top, dark earth threaded with roots below."""
    if y < 2:
        return (84, 122, 50) if r.random() > 0.3 else (66, 98, 40)
    if y < 4:
        return (92, 74, 44) if (x + y) % 3 else (120, 102, 62)
    return (112, 90, 60) if math.sin(x * 1.7 + y * 0.4) > 0.85 else (62, 46, 32) if r.random() > 0.25 else (78, 58, 40)


def _board(x, y, r):
    """Split boards under the roof, smoked dark, a seam every four."""
    if x % 4 == 0:
        return (40, 28, 20)
    return (96, 70, 46) if math.sin(y * 0.8 + x * 2.1) > 0.7 else (78, 56, 38)


def _blades(flower):
    """Grass blades of uneven height on a clear ground, some with a flower head."""
    heights = [11, 7, 14, 9, 5, 12, 8, 15, 10, 6, 13, 9, 7, 12, 10, 8]
    def fn(x, y, r):
        h = heights[x]
        if 15 - y > h:
            if flower and h > 10 and 15 - y <= h + 2 and x % 3 == 1:
                return flower
            return None
        return (82, 128, 48) if (x + y) % 3 else (60, 98, 36) if y > 10 else (108, 150, 64)
    return fn


def _clay(x, y, r):
    """A fired pot, soot-black at its foot."""
    return (40, 32, 28) if y > 12 and r.random() > 0.3 else (156, 92, 60) if math.sin(y * 1.4) > 0.6 else (134, 76, 50)


def _blanket(x, y, r):
    """A woven wool blanket: red and ochre stripes on brown."""
    band = y % 6
    return (150, 46, 34) if band < 2 else (196, 146, 60) if band == 3 else (96, 66, 42)


def _flag(x, y, r):
    """Flat hearth stones, warm grey, the fire's soot on them."""
    return (82, 70, 58) if r.random() < 0.04 else (146, 126, 100) if math.sin(x * 0.7 + y * 1.1) > 0.5 else (126, 108, 86)


def _daub(x, y, r):
    """Daub of clay and straw."""
    return (196, 176, 120) if r.random() < 0.1 else (160, 132, 96) if math.sin(x + y * 0.5) > 0.6 else (144, 118, 84)


def register(F):
    F.mats["lh_bark"] = _tex(_bark, 701)
    F.mats["lh_split"] = _tex(_split, 702)
    F.mats["lh_rings"] = _tex(_rings, 703, 3)
    F.mats["lh_hide"] = _tex(_hide, 704, 4)
    F.mats["lh_wolf"] = _tex(_fur((120, 118, 114), (80, 78, 76), (184, 182, 176)), 705)
    F.mats["lh_fox"] = _tex(_fur((182, 96, 44), (120, 56, 26), (232, 212, 184)), 706)
    F.mats["lh_deer"] = _tex(_fur((150, 110, 70), (110, 78, 48), (196, 164, 120)), 707)
    F.mats["lh_sinew"] = _tex(_sinew, 708, 2)
    F.mats["lh_sage"] = _tex(_herb((110, 132, 90), None), 709)
    F.mats["lh_yarrow"] = _tex(_herb((92, 120, 60), (236, 230, 210)), 710)
    F.mats["lh_tansy"] = _tex(_herb((84, 112, 52), (226, 186, 40)), 711)
    F.mats["lh_wicker"] = _tex(_wicker, 712, 3)
    F.mats["lh_berries"] = _tex(_berries, 713, 2)
    F.mats["lh_bone"] = _tex(_bone, 714, 3)
    F.mats["lh_flint"] = _tex(_flint, 715, 2)
    F.mats["lh_bear"] = _tex(_fur((98, 70, 46), (82, 57, 38), (118, 86, 58)), 716)
    F.mats["lh_meat"] = _tex(_meat, 717, 3)
    F.mats["lh_cord"] = _tex(_cord, 718, 2)
    F.mats["lh_sodtop"] = _tex(_sod_top, 719, 3)
    F.mats["lh_sodcut"] = _tex(_sod_cut, 720, 3)
    F.mats["lh_board"] = _tex(_board, 721, 3)
    F.mats["lh_tuft"] = _tex(_blades(None), 722, 3)
    F.mats["lh_tufty"] = _tex(_blades((232, 196, 52)), 723, 3)
    F.mats["lh_tuftw"] = _tex(_blades((236, 232, 220)), 724, 3)
    F.mats["lh_clay"] = _tex(_clay, 725, 3)
    F.mats["lh_blanket"] = _tex(_blanket, 726, 3)
    F.mats["lh_flag"] = _tex(_flag, 727, 3)
    F.mats["lh_daub"] = _tex(_daub, 728, 3)
    B = F.box

    # ---- a hide laced into its stretching frame: two peeled poles driven in, a cross pole top and bottom, the hide tied in with sinew
    def frame(skin):
        els = [B((1, 0, 7), (2.5, 24, 8.5), "lh_bark"), B((13.5, 0, 7), (15, 23, 8.5), "lh_bark"),
               B((0, 21, 7.2), (16, 22.5, 8.7), "lh_bark"), B((1.5, 3, 7.3), (14.5, 4.2, 8.5), "lh_bark")]
        els.append(B((3.5, 5.5, 7.6), (12.5, 19.5, 8.1), skin, uv={"north": (0, 0, 16, 16), "south": (0, 0, 16, 16)}))
        for y in (6.5, 9.5, 12.5, 15.5, 18.5):            # the lacing to each pole
            els.append(B((2.5, y, 7.7), (3.5, y + 0.5, 8.0), "lh_sinew"))
            els.append(B((12.5, y, 7.7), (13.5, y + 0.5, 8.0), "lh_sinew"))
        for x in (5, 8, 11):
            els.append(B((x, 19.5, 7.7), (x + 0.5, 21, 8.0), "lh_sinew"))
            els.append(B((x, 4.2, 7.7), (x + 0.5, 5.5, 8.0), "lh_sinew"))
        els.append(B((6, 1, 6.5), (10, 1.6, 9.5), "lh_split"))   # a scraper lying at its foot
        return els
    F.block("castle_lindholt_hide_frame", "Hide Stretching Frame", [frame("lh_hide"), frame("lh_wolf")], shape=(1, 0, 6.5, 15, 16, 9))

    # ---- bundles of herbs hung head down from the roof to dry, on a cord
    def bundles(kinds):
        els = [B((0, 15, 7.2), (16, 21, 8.8), "lh_bark")]       # a purlin, its top set into the roof above
        for n, (x, mat) in enumerate(zip((3.5, 8, 12.5), kinds)):
            drop = 1.5 + n % 2 * 1.5
            els.append(B((x - 0.25, 15 - drop, 7.6), (x + 0.25, 15, 8.0), "lh_sinew"))
            top = 15 - drop
            els.append(B((x - 1, top - 1, 7), (x + 1, top, 8.6), "lh_sinew"))           # the tie
            els.append(B((x - 1.5, top - 6, 6.6), (x + 1.5, top - 1, 9), mat))           # the bunch, heads down
            els.append(B((x - 1, top - 7.5, 7), (x + 1, top - 6, 8.6), mat))
        return els
    F.block("castle_lindholt_herb_bundle", "Drying Herbs", [bundles(("lh_yarrow", "lh_sage", "lh_tansy")), bundles(("lh_tansy", "lh_yarrow", "lh_sage"))],
            shape=(1, 4, 6.5, 15, 16, 9.5), collide=False)

    # ---- a hide laced into a hoop of bent hazel, hung on the wall to dry: rim, lacing, the hide bellied a little, its fur edge
    def hoop(mat, edge):
        els = [B((2, 1, 14.4), (14, 2.2, 15.6), "lh_bark"), B((2, 13.8, 14.4), (14, 15, 15.6), "lh_bark"),     # the rim, top and bottom
               B((1, 2, 14.4), (2.2, 14, 15.6), "lh_bark"), B((13.8, 2, 14.4), (15, 14, 15.6), "lh_bark"),
               B((1.4, 1.4, 14.5), (3.2, 3.2, 15.5), "lh_bark", rot=("z", 45, (2.3, 2.3, 15))),                # the bent corners
               B((12.8, 1.4, 14.5), (14.6, 3.2, 15.5), "lh_bark", rot=("z", 45, (13.7, 2.3, 15))),
               B((1.4, 12.8, 14.5), (3.2, 14.6, 15.5), "lh_bark", rot=("z", 45, (2.3, 13.7, 15))),
               B((12.8, 12.8, 14.5), (14.6, 14.6, 15.5), "lh_bark", rot=("z", 45, (13.7, 13.7, 15))),
               B((4, 4, 14.2), (12, 12, 14.9), mat, uv={"north": (2, 2, 14, 14)}),                              # the belly of the hide
               B((3.2, 3.2, 14.6), (12.8, 12.8, 15.2), mat, uv={"north": (0, 0, 16, 16)}),
               B((3.2, 3.2, 14.5), (5, 12.8, 14.7), edge), B((11, 3.2, 14.5), (12.8, 12.8, 14.7), edge),       # the darker edge
               B((7.3, 15, 15.2), (8.7, 16, 15.8), "lh_cord"), B((7.6, 15.6, 15.6), (8.4, 16, 16), "lh_bone")]    # hung from a bone peg
        for t in (4.5, 7, 9.5, 12):                                                                              # the lacing to the rim
            els += [B((t, 2.2, 14.7), (t + 0.5, 3.4, 14.9), "lh_cord"), B((t, 12.6, 14.7), (t + 0.5, 13.8, 14.9), "lh_cord"),
                    B((2.2, t, 14.7), (3.4, t + 0.5, 14.9), "lh_cord"), B((12.6, t, 14.7), (13.8, t + 0.5, 14.9), "lh_cord")]
        return els
    F.block("castle_lindholt_wall_hide", "Hide on a Hoop", [hoop("lh_hide", "lh_deer"), hoop("lh_deer", "lh_hide"), hoop("lh_fox", "lh_hide")],
            shape=(1, 1, 14, 15, 16, 16), collide=False)

    # ---- spears in a rack against the wall: two pegged rails, three spears leaning, flint heads up
    def spear(x, lean):
        mid = (x + 0.5, 0, 14)
        return [B((x, 0, 13.5), (x + 1, 26, 14.5), "lh_split", rot=("z", lean, mid)),
                B((x - 0.5, 26, 13), (x + 1.5, 28, 15), "lh_sinew", rot=("z", lean, mid)),
                B((x - 0.5, 28, 13.5), (x + 1.5, 31.5, 14.5), "lh_flint", rot=("z", lean, mid))]
    rack = [B((0, 6, 15), (16, 7.5, 16), "lh_bark"), B((0, 18, 15), (16, 19.5, 16), "lh_bark"),
            B((2, 0, 15.2), (3, 20, 16), "lh_bark"), B((13, 0, 15.2), (14, 20, 16), "lh_bark")]
    rack += spear(4, 0) + spear(8, 0) + spear(11.5, -22.5)
    F.block("castle_lindholt_spear_rack", "Spear Rack", rack, shape=(0, 0, 12, 16, 16, 16), collide=False)

    # ---- a bench: a split log, flat side up, on two short stumps; runs join into one long log
    def bench(left, right):
        els = [B((0, 3.5, 4.5), (16, 6, 11.5), "lh_split", faces=("up",)),
               B((0, 2, 4), (16, 5.8, 12), "lh_bark", faces=("north", "south", "down")),
               B((0, 2.5, 4.5), (16, 5.5, 11.5), "lh_bark", faces=("up",), uv={"up": (0, 0, 16, 7)})]
        if left:
            els.append(B((0, 2, 4), (0.2, 6, 12), "lh_rings", faces=("west",), uv={"west": (2, 4, 14, 12)}))
        if right:
            els.append(B((15.8, 2, 4), (16, 6, 12), "lh_rings", faces=("east",), uv={"east": (2, 4, 14, 12)}))
        for at, on in ((2, left), (11, right)):
            if on:
                els += [B((at, 0, 5.5), (at + 3, 2.5, 10.5), "lh_bark"), B((at, 2.4, 5.5), (at + 3, 2.5, 10.5), "lh_rings", faces=("up",))]
        if not left and not right:
            els.append(B((6.5, 0, 5.5), (9.5, 2.5, 10.5), "lh_bark"))
        return els
    F.block("castle_lindholt_log_bench", "Log Bench", [bench(True, True), bench(True, False), bench(False, False), bench(False, True)],
            shape=(0, 0, 4, 16, 6, 12), collide=False)

    # ---- a wicker basket heaped with lingonberries, a few leaves, a mushroom on top
    basket = [B((3, 0, 3), (13, 7, 13), "lh_wicker", faces=("north", "south", "west", "east", "down")),
              B((2.5, 6.5, 2.5), (13.5, 7.5, 13.5), "lh_wicker"),
              B((3.5, 5, 3.5), (12.5, 7.8, 12.5), "lh_berries", faces=("up",), uv={"up": (0, 0, 9, 9)}),
              B((5, 7.8, 5), (11, 8.6, 11), "lh_berries"),
              B((7, 8.6, 6), (10, 9.6, 9), "lh_hide"), B((8, 7.8, 7), (9, 8.6, 8), "lh_bone")]
    F.block("castle_lindholt_berry_basket", "Basket of Berries", basket, shape=(2.5, 0, 2.5, 13.5, 9.6, 13.5))

    # ---- a stool: a round of a log on three stout legs, a pelt thrown over it
    stool = [B((3, 5, 3), (13, 9, 13), "lh_bark", faces=("north", "south", "west", "east", "down")),
             B((3, 9, 3), (13, 9.01, 13), "lh_rings", faces=("up",), uv={"up": (1, 1, 15, 15)}),
             B((4, 0, 4), (6, 5, 6), "lh_bark"), B((10, 0, 4.5), (12, 5, 6.5), "lh_bark"), B((7, 0, 10), (9, 5, 12), "lh_bark"),
             B((2.5, 9, 4), (13.5, 9.6, 12), "lh_deer"), B((2.5, 7, 4), (3.1, 9.6, 12), "lh_deer"), B((12.9, 7, 4), (13.5, 9.6, 12), "lh_deer")]
    F.block("castle_lindholt_stool", "Stump Stool", stool, shape=(3, 0, 3, 13, 9.6, 13))

    # ---- a red deer's skull on the wall, its antlers spread, hung from a peg
    skull = [B((6.5, 6, 13), (9.5, 11, 16), "lh_bone"), B((7, 3, 12), (9, 6, 15), "lh_bone"),        # the brain case, the snout
             B((6.5, 8.5, 12.9), (7.5, 9.5, 13), "lh_flint", faces=("north",)), B((8.5, 8.5, 12.9), (9.5, 9.5, 13), "lh_flint", faces=("north",))]
    for sd in (-1, 1):
        x0 = 8 + sd * 1.5
        beam = (x0, 11, 14)
        skull += [B((x0 - 0.5, 11, 13.5), (x0 + 0.5, 18, 14.5), "lh_bone", rot=("z", -22.5 * sd, beam)),
                  B((x0 - 0.5 + sd * 3, 15, 13.5), (x0 + 0.5 + sd * 3, 21, 14.5), "lh_bone", rot=("z", -45 * sd, (x0 + sd * 3, 15, 14))),
                  B((x0 - 0.5 + sd * 2, 12, 13.5), (x0 + 0.5 + sd * 2, 15.5, 14.5), "lh_bone", rot=("z", 22.5 * sd, (x0 + sd * 2, 12, 14)))]
    F.block("castle_lindholt_antler_skull", "Antlered Skull", skull, shape=(2, 3, 12, 14, 16, 16), collide=False)

    # ---- a raised sleeping bench along the wall: split planks on a log frame, a bearskin over it hanging off the edge, a rolled
    # wolf pelt for a pillow at the left end; runs join into one long bench
    def sleeper(left, right):
        els = [B((0, 7, 1), (16, 8.5, 16), "lh_split", faces=("up", "down")),
               B((0, 4, 0.5), (16, 8, 2), "lh_bark", faces=("north", "up", "down")),                  # the front rail
               B((0, 8.5, 1.5), (16, 9.5, 16), "lh_bear"),                                            # the bearskin
               B((0, 4.5, 0), (16, 9.5, 1.5), "lh_bear", faces=("north", "up"))]                     # hanging over the edge
        for at, on in ((1, left), (13, right)):
            if on:
                els += [B((at, 0, 1), (at + 2, 7, 3), "lh_bark"), B((at, 0, 13), (at + 2, 7, 15), "lh_bark")]
        if not left and not right:
            els.append(B((7, 0, 1), (9, 7, 3), "lh_bark"))
        if left:
            els += [B((1, 9.5, 3), (6, 12.5, 14), "lh_deer"), B((1.5, 10, 2.7), (5.5, 12, 3), "lh_hide", faces=("north",)),
                    B((6.5, 9.5, 9), (15.5, 10.3, 15.5), "lh_wolf")]                                 # a wolf pelt over the bearskin
        if right:
            els += [B((10, 9.5, 3), (15, 10.5, 14), "lh_fox"), B((10.5, 10.5, 4), (14.5, 11.2, 13), "lh_hide"),   # a fox fur, a folded hide
                    B((2, 9.5, 11), (9, 12.5, 14), "lh_blanket")]                                     # a blanket rolled against the wall
        if not left and not right:
            els += [B((1, 9.5, 2), (9, 10.2, 12), "lh_wolf"), B((9, 9.5, 5), (16, 10, 15), "lh_deer"),
                    B((3, 9.5, 12.5), (13, 12, 15), "lh_blanket")]
        return els
    F.block("castle_lindholt_sleeping_bench", "Sleeping Bench", [sleeper(True, True), sleeper(True, False), sleeper(False, False), sleeper(False, True)],
            shape=(0, 0, 0, 16, 10, 16))

    # ---- strips of meat hung from a cord under the roof to dry in the smoke
    def strips(n0):
        els = [B((0, 15, 7.2), (16, 21, 8.8), "lh_bark")]       # a purlin, its top set into the roof above
        for k, x in enumerate((2, 5, 8, 11, 13.5)):
            ln = 6 + (k * 3 + n0) % 4 * 1.5
            els += [B((x, 15 - ln, 7.2), (x + 1.6, 15, 8.4), "lh_meat"), B((x + 0.3, 14.4, 7.1), (x + 1.3, 15.2, 8.5), "lh_cord")]
        return els
    F.block("castle_lindholt_meat_hang", "Drying Meat", [strips(0), strips(2)], shape=(0.5, 5, 7, 15.5, 16, 8.6), collide=False)

    # ---- a hunting bow and a hide quiver of arrows hung on wall pegs
    bow = [B((3.5, 1, 14), (4.7, 6, 15), "lh_split", rot=("z", 22.5, (4, 6, 14.5))),               # lower limb
           B((3.6, 6, 13.8), (5, 10, 15.2), "lh_hide"),                                            # the grip, wrapped
           B((3.5, 10, 14), (4.7, 15, 15), "lh_split", rot=("z", -22.5, (4, 10, 14.5))),           # upper limb
           B((2, 1.5, 14.6), (2.3, 14.5, 14.9), "lh_sinew"),                                        # the string
           B((4.4, 12, 15), (5.6, 13, 16), "lh_bone"),                                              # its peg
           B((9, 2, 13.5), (13, 11, 15.5), "lh_hide", rot=("z", -22.5, (11, 6, 14.5))),             # the quiver
           B((9.2, 9, 13.3), (12.8, 9.8, 15.7), "lh_fox", rot=("z", -22.5, (11, 6, 14.5)))]
    for k, x in enumerate((9.8, 11, 12.2)):                                                         # the arrows' fletching
        bow += [B((x, 11, 14), (x + 0.4, 15 - k, 14.6), "lh_split", rot=("z", -22.5, (11, 6, 14.5))),
                B((x - 0.4, 13 - k, 14.1), (x + 0.8, 15 - k, 14.5), "lh_bone", rot=("z", -22.5, (11, 6, 14.5)))]
    bow.append(B((10.5, 11.5, 15), (11.5, 12.5, 16), "lh_bone"))
    F.block("castle_lindholt_wall_bow", "Bow and Quiver", bow, shape=(1, 1, 13, 15, 16, 16), collide=False)

    # ---- tools on the wall: a flint axe and a knife on pegs, a coil of cord
    tools = [B((2, 2, 14.5), (3.2, 13, 15.5), "lh_split"), B((1, 10, 14), (5, 13, 15.6), "lh_flint"), B((2.6, 10.5, 13.8), (3.6, 12.5, 14),
             "lh_sinew", faces=("north",)),
             B((7, 5, 14.6), (8, 10, 15.4), "lh_bark"), B((7, 10, 14.6), (8, 14, 15.2), "lh_flint"),
             B((10, 5, 14.6), (15, 11, 15.6), "lh_cord", uv={"north": (0, 0, 5, 6)}), B((11.5, 6.5, 14.4), (13.5, 9.5, 14.6), "lh_bark", faces=("north",)),
             B((2.2, 13, 15), (3, 14, 16), "lh_bone"), B((7.1, 14, 15), (7.9, 15, 16), "lh_bone"), B((12, 11, 15), (13, 12, 16), "lh_bone")]
    F.block("castle_lindholt_wall_tools", "Tools on the Wall", tools, shape=(1, 2, 13.8, 15, 15, 16), collide=False)

    # ---- a work bench: a split log on two stumps, a hide half scraped on it, a flint scraper and a bark bowl of fat
    work = [B((0.5, 8, 3), (15.5, 10.5, 13), "lh_split", faces=("up",)), B((0.5, 7, 2.5), (15.5, 10.3, 13.5), "lh_bark", faces=("north", "south", "west", "east", "down")),
            B((1.5, 0, 4.5), (5, 7, 11.5), "lh_bark"), B((11, 0, 4.5), (14.5, 7, 11.5), "lh_bark"),
            B((2, 10.5, 4), (9, 11, 12), "lh_hide"), B((1.5, 9.8, 4), (2.2, 11, 12), "lh_deer"),
            B((10, 10.5, 6), (12.5, 11.2, 8), "lh_flint"), B((12, 10.5, 9), (15, 12.5, 12), "lh_bark"), B((12.5, 12.4, 9.5), (14.5, 12.5, 11.5), "lh_hide", faces=("up",))]
    F.block("castle_lindholt_workbench", "Work Bench", work, shape=(0.5, 0, 2.5, 15.5, 12.5, 13.5))

    # ---- the sod roof: a thick turf laid on boards over rafters, from the eaves (z = 16, low) up to the ridge (z = 0, high),
    # corner to corner of its block and out past it so the slopes meet. Grass on top, the cut turf showing at its ends and
    # edges, smoked boards and two rafters seen from inside. Tufts of grass and flowers grow on it; at the eaves a ragged lip.
    SLOPE = ("x", 45, (8, 8, 8))

    def slab():
        lo, hi = (0, 5.5, -3.3), (16, 10.5, 19.3)
        return [B(lo, hi, "lh_sodtop", rot=SLOPE, faces=("up",), uv={"up": (0, 0, 16, 16)}),
                B(lo, hi, "lh_board", rot=SLOPE, faces=("down",), uv={"down": (0, 0, 16, 16)}),
                B(lo, hi, "lh_sodcut", rot=SLOPE, faces=("north", "south"), uv={"north": (0, 0, 16, 5), "south": (0, 0, 16, 5)}),
                B(lo, hi, "lh_sodcut", rot=SLOPE, faces=("west", "east"), uv={"west": (0, 0, 16, 5), "east": (0, 0, 16, 5)}),
                B((2.5, 3.5, -3.3), (4, 5.5, 19.3), "lh_bark", rot=SLOPE), B((12, 3.5, -3.3), (13.5, 5.5, 19.3), "lh_bark", rot=SLOPE)]

    def top(z):
        """The height of the turf's top over z (the slope falls one for one toward z = 16)."""
        return 19 - z

    def tufts(spots):
        els = []
        for x, z, mat, h in spots:
            els += F.cross((x, top(z) - 0.5, z), 7, h, mat)
        return els

    def lip():
        """The eave: the turf's edge torn and hanging, roots and grass drooping over it."""
        els = []
        for k, x in enumerate((1, 3.5, 6, 9, 11.5, 14)):
            ln = 2 + (k * 5) % 4
            els.append(B((x, -0.5 - ln, 17.5), (x + 1.5, 0.5, 19), "lh_sodcut" if k % 2 else "lh_tuft",
                         uv={"south": (0, 16 - ln, 2, 16), "north": (0, 16 - ln, 2, 16)}))
        return els + tufts([(4, 13, "lh_tuft", 4), (12, 14, "lh_tuft", 5)])

    few = tufts([(4, 4, "lh_tuft", 8), (11, 9, "lh_tuft", 7), (6, 13, "lh_tuft", 6)])
    many = tufts([(3, 3, "lh_tuft", 8), (9, 5, "lh_tufty", 9), (13, 10, "lh_tuft", 7), (5, 11, "lh_tuftw", 8), (11, 14, "lh_tuft", 6)])
    F.block("castle_lindholt_sod_slope", "Sod Roof", [slab(), slab() + few, slab() + many, slab() + lip()])

    def infill():
        """A gable's daub under the slope, so no light shows between the roof and the wall."""
        return [B((4, 0, 0), (12, 12.5, 4), "lh_daub"), B((4, 0, 4), (12, 8.5, 8), "lh_daub"), B((4, 0, 8), (12, 4.5, 12), "lh_daub")]
    F.block("castle_lindholt_sod_gable", "Sod Roof over a Gable", [slab() + infill(), slab() + infill() + few])

    def ridge(tufted, filled):
        els = [B((0, 5, 5), (16, 11, 11), "lh_bark"),                                                   # the ridge pole
               B((0, 12, -1), (16, 20, 17), "lh_sodcut", faces=("west", "east")),                         # the turf folded over it,
               B((0, 12, -1), (16, 20, 17), "lh_sodtop", faces=("north", "south")),                      # grass down its sides
               B((0, 12, -1), (16, 20, 17), "lh_board", faces=("down",)),
               B((0, 20, 2), (16, 21.5, 14), "lh_sodcut", faces=("west", "east")),
               B((0, 20, 2), (16, 21.5, 14), "lh_sodtop", faces=("north", "south")),
               B((0, 21.5, 5), (16, 22.5, 11), "lh_sodcut", faces=("west", "east")),
               B((0, 21.5, 5), (16, 22.5, 11), "lh_sodtop", faces=("north", "south")),
               B((0, 19.99, -1), (16, 20, 17), "lh_sodtop", faces=("up",)), B((0, 21.49, 2), (16, 21.5, 14), "lh_sodtop", faces=("up",)),
               B((0, 22.49, 5), (16, 22.5, 11), "lh_sodtop", faces=("up",))]
        if tufted:
            els += F.cross((5, 22.5, 8), 6, 5, "lh_tuft") + F.cross((12, 21.5, 4), 5, 4, "lh_tufty")
        if filled:
            els.append(B((4, 0, 2), (12, 5, 14), "lh_daub"))
        return els
    F.block("castle_lindholt_sod_ridge", "Sod Ridge", [ridge(False, False), ridge(True, False), ridge(False, True), ridge(True, True)])

    # ---- flat stones laid flush round the hearth, fitted with earth between them, sooted
    def flags(seed):
        rr = __import__("random").Random(seed)
        els = []
        for x0, z0, x1, z1 in ((0.5, 0.5, 7, 6), (7.5, 0.5, 15.5, 5), (0.5, 6.5, 5, 15.5), (5.5, 6.5, 11, 11), (11.5, 5.5, 15.5, 12), (5.5, 11.5, 15.5, 15.5)):
            j = rr.uniform(-0.4, 0.4)
            els.append(B((x0 + j, 0, z0 - j), (x1 + j, 0.6 + rr.random() * 0.4, z1 - j), "lh_flag"))
        return els
    F.block("castle_lindholt_hearth_stones", "Hearth Stones", [flags(1), flags(2), flags(3), flags(4)], shape=(0, 0, 0, 16, 1, 16), collide=False)

    # ---- a pot hung from a tripod over the fire below: three poles lashed at the top, a cord, a sooted clay pot in the flames
    legs = [B((7.4, -16, 7.4), (8.6, 9, 8.6), "lh_bark", rot=(ax, ang, (8, 8, 8))) for ax, ang in (("x", 22.5), ("z", 22.5), ("z", -22.5))]
    pot = [B((5, -9, 5), (11, -3.5, 11), "lh_clay"), B((4.5, -4, 4.5), (11.5, -3, 11.5), "lh_clay"),
           B((7.7, -3, 7.7), (8.3, 8, 8.3), "lh_cord"), B((7, 7, 7), (9, 10, 9), "lh_cord")]
    F.block("castle_lindholt_pot_tripod", "Pot on a Tripod", legs + pot, shape=(3, 0, 3, 13, 10, 13), collide=False)

    # ---- a shelf on the wall on two pegs: jars, a bowl, a small basket
    def shelf(v):
        els = [B((0.5, 6, 9), (15.5, 7.5, 16), "lh_split"), B((2, 3, 14), (3.5, 6, 16), "lh_bark"), B((12.5, 3, 14), (14, 6, 16), "lh_bark")]
        if v == 0:
            els += [B((1.5, 7.5, 10.5), (5, 12, 14.5), "lh_clay"), B((2, 12, 11), (4.5, 13, 14), "lh_cord"),
                    B((6, 7.5, 10), (10.5, 10.5, 15), "lh_wicker"), B((11.5, 7.5, 11), (14.5, 10, 14.5), "lh_clay")]
        else:
            els += [B((1.5, 7.5, 11), (4.5, 10.5, 14.5), "lh_clay"), B((5.5, 7.5, 10.5), (9, 13, 14.5), "lh_clay"),
                    B((6, 13, 11), (8.5, 13.8, 14), "lh_hide"), B((10, 7.5, 10), (14.5, 9, 15), "lh_split"), B((10.5, 9, 10.5), (14, 9.6, 14.5), "lh_berries")]
        return els
    F.block("castle_lindholt_wall_shelf", "Wall Shelf", [shelf(0), shelf(1)], shape=(0.5, 3, 9, 15.5, 13.8, 16), collide=False)

    # ---- a trunk of boards with a hide lid lashed on, a fur over one end
    trunk = [B((1.5, 0, 3), (14.5, 8, 13), "lh_board"), B((1, 8, 2.5), (15, 9.5, 13.5), "lh_hide"),
             B((4, 0, 2.8), (5, 9.6, 13.2), "lh_cord"), B((11, 0, 2.8), (12, 9.6, 13.2), "lh_cord"),
             B((9, 9.5, 2.5), (15.2, 10.3, 13.5), "lh_wolf"), B((14.4, 5, 2.5), (15.2, 10.3, 13.5), "lh_wolf")]
    F.block("castle_lindholt_hide_trunk", "Hide Trunk", trunk, shape=(1, 0, 2.5, 15.2, 10.3, 13.5))

