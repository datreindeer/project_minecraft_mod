"""The towns' and villages' own furniture (village/Medieval.java: households, town hall, guildhall, inn, almshouse, watch):
what ordinary townsfolk own, so a baker's house does not look like the King's. Sawn planks gone grey and smooth with use,
dark iron straps, rope, rush, homespun wool, clay crocks and green-glazed jugs, tallow and fieldstone. No gold, no velvet,
no carving: everything is plain, but made with care and mended.

Everything faces north (front to z = 0, a wall piece's wall behind z = 16); a run east-west has part 1 its west end, 2 the
middle, 3 its east end."""
import math

from PIL import Image

from castle_furniture_arcane import _tex


def _plank(base, dark, light, seam):
    """Sawn boards along x, four to the block: a seam between them, long grain, a nail at the board ends."""
    def fn(x, y, r):
        if y % 4 == 0:
            return seam
        if x == 1 and y % 8 == 2:                     # a nail head, rubbed dull
            return tuple(v - 34 for v in base)
        g = math.sin(x * 0.55 + (y // 4) * 2.1 + math.sin(y * 1.7) * 0.8)
        return dark if g > 0.8 else light if g < -0.85 else base
    return fn


def _post(x, y, r):
    """Darker, handled wood for legs and frames, grain upright."""
    g = math.sin(x * 2.3 + math.sin(y * 0.4) * 0.9)
    return (82, 58, 38) if g > 0.75 else (124, 92, 60) if g < -0.8 else (104, 76, 50)


def _iron(x, y, r):
    """Black smith's iron, hammered: dull, a lighter rivet every few pixels."""
    if x % 5 == 2 and y % 5 == 2:
        return (120, 116, 110)
    return (74, 70, 68) if (x * 7 + y * 3) % 9 == 0 else (52, 50, 50) if r.random() > 0.3 else (62, 60, 60)


def _rush(x, y, r):
    """A seat of woven rush: over and under on the diagonal."""
    over = ((x + y) // 2) % 2 == 0
    if (x - y) % 4 == 0:
        return (110, 98, 52)
    return (184, 164, 96) if over else (150, 132, 72)


def _weave(base, dark, light):
    """Homespun wool: a plain weave, a darker thread every fifth row."""
    def fn(x, y, r):
        if y % 5 == 4:
            return dark
        return light if (x + y) % 2 == 0 and r.random() < 0.35 else base
    return fn


def _glaze(base, dark, light):
    """A glazed pot: bands round it, a run of shine down one side."""
    def fn(x, y, r):
        if x in (4, 5) and 3 < y < 12:
            return light
        return dark if y in (1, 13) or r.random() < 0.08 else base
    return fn


def _turned(x, y, r):
    """Turned wood (a bowl, a cup): pale beech, rings from the lathe."""
    d = math.hypot(x - 7.5, y - 7.5)
    return (232, 204, 150) if int(d) % 3 == 0 else (210, 178, 122)


def _pottage(x, y, r):
    """Pottage: brown broth, peas and a bit of green in it."""
    n = r.random()
    return (120, 140, 60) if n < 0.15 else (200, 160, 80) if n < 0.25 else (132, 92, 52)


def _bread(x, y, r):
    """A loaf's crust, scored."""
    if (x + y) % 6 == 0 and 2 < x < 14:
        return (222, 180, 110)
    return (172, 104, 48) if r.random() > 0.25 else (146, 82, 36)


def _cheese(x, y, r):
    return (196, 146, 60) if y == 0 or y == 15 else (232, 198, 104) if r.random() > 0.1 else (210, 172, 80)


COURSES = ((5, (6, 4, 6)), (4, (3, 7, 6)), (4, (5, 5, 6)), (3, (7, 4, 5)))   # each course's height and its stones' widths
SHADES = ((136, 130, 120), (118, 112, 104), (150, 142, 126), (126, 116, 100), (110, 108, 104), (142, 128, 108))


def _stone(x, y, r):
    """Fieldstone laid in rough courses: stones of uneven size and shade, their corners knocked round, dark mortar between."""
    y0 = 0
    for row, (h, widths) in enumerate(COURSES):
        if y < y0 + h:
            break
        y0 += h
    x0 = 0
    for k, w in enumerate(widths):
        if x < x0 + w:
            break
        x0 += w
    lx, ly = x - x0, y - y0
    if lx == w - 1 or ly == h - 1:
        return (76, 70, 62)
    shade = SHADES[(k * 3 + row * 2 + row * k) % len(SHADES)]
    if (lx in (0, w - 2)) and (ly in (0, h - 2)):
        return tuple(v - 22 for v in shade)                # the rounded corner, in shadow
    return tuple(v + 14 for v in shade) if ly == 0 else shade


def _sooty(x, y, r):
    """Fieldstone blackened by the fire."""
    c = _stone(x, y, r)
    return tuple(int(v * 0.42) for v in c) if r.random() > 0.15 else tuple(int(v * 0.6) for v in c)


def _tallow(x, y, r):
    """Tallow: creamy, a drip down it."""
    return (206, 190, 140) if x in (3, 11) and y > 4 else (236, 224, 184)


def _water(x, y, r):
    return (196, 214, 214) if (x * 5 + y * 3) % 23 == 0 else (88, 110, 116) if math.sin(x * 0.8 + y * 0.3) > 0.3 else (74, 96, 104)


def _pages(x, y, r):
    """A ledger's page edges, or a page of a clerk's hand."""
    return (150, 128, 96) if y % 2 == 0 and 1 < x < 15 and r.random() > 0.3 else (226, 210, 170)


def _scroll(x, y, r):
    """Rolled parchment seen from the end: the spiral of its turns."""
    d = math.hypot(x - 7.5, y - 7.5)
    return (176, 148, 104) if int(d * 1.3) % 2 else (230, 214, 172)


def _ink(x, y, r):
    return (30, 28, 34) if r.random() > 0.2 else (60, 56, 70)


def _soot_fire(x, y, r):
    return (22, 18, 16) if r.random() > 0.2 else (44, 36, 30)


def register(F):
    oak = _plank((148, 116, 78), (122, 92, 60), (168, 136, 94), (96, 70, 46))
    old = _plank((128, 110, 86), (104, 88, 68), (146, 128, 102), (78, 64, 50))    # older boards, gone grey
    F.mats["vl_plank"] = _tex(oak, 801, 3)
    F.mats["vl_plank_v"] = _tex(oak, 801, 3).transpose(Image.Transpose.ROTATE_90)
    F.mats["vl_old"] = _tex(old, 802, 3)
    F.mats["vl_old_v"] = _tex(old, 802, 3).transpose(Image.Transpose.ROTATE_90)
    F.mats["vl_post"] = _tex(_post, 803, 3)
    F.mats["vl_iron"] = _tex(_iron, 804, 2)
    F.mats["vl_rush"] = _tex(_rush, 805, 3)
    F.mats["vl_brown"] = _tex(_weave((112, 84, 56), (86, 62, 40), (128, 98, 66)), 806, 3)
    F.mats["vl_russet"] = _tex(_weave((150, 76, 48), (116, 56, 34), (170, 92, 58)), 807, 3)
    F.mats["vl_moss"] = _tex(_weave((106, 114, 66), (82, 90, 50), (124, 132, 80)), 808, 3)
    F.mats["vl_oat"] = _tex(_weave((210, 196, 164), (176, 162, 130), (226, 214, 186)), 809, 3)
    F.mats["vl_crock"] = _tex(_glaze((122, 76, 42), (84, 50, 28), (176, 124, 74)), 810, 3)
    F.mats["vl_jug"] = _tex(_glaze((118, 128, 64), (84, 94, 44), (164, 172, 98)), 811, 3)
    F.mats["vl_pot"] = _tex(_glaze((176, 100, 64), (140, 76, 46), (196, 124, 84)), 812, 3)
    F.mats["vl_turned"] = _tex(_turned, 813, 3)
    F.mats["vl_pottage"] = _tex(_pottage, 824, 2)
    F.mats["vl_bread"] = _tex(_bread, 814, 3)
    F.mats["vl_cheese"] = _tex(_cheese, 815, 3)
    F.mats["vl_stone"] = _tex(_stone, 816, 4)
    F.mats["vl_sooty"] = _tex(_sooty, 817, 3)
    F.mats["vl_tallow"] = _tex(_tallow, 818, 2)
    F.mats["vl_water"] = _tex(_water, 819, 2)
    F.mats["vl_pages"] = _tex(_pages, 820, 2)
    F.mats["vl_scroll"] = _tex(_scroll, 821, 2)
    F.mats["vl_ink"] = _tex(_ink, 822, 2)
    F.mats["vl_soot"] = _tex(_soot_fire, 823, 3)
    B = F.box

    # ---- shared small goods -------------------------------------------------------------------------------------
    def bowl(x, z, y, spoon=False):
        """A turned wooden bowl, a spoon in it."""
        els = [B((x - 2, y, z - 2), (x + 2, y + 1.5, z + 2), "vl_turned"), B((x - 1.5, y + 1.5, z - 1.5), (x + 1.5, y + 2, z + 1.5), "vl_turned"),
               B((x - 1.1, y + 2, z - 1.1), (x + 1.1, y + 2.05, z + 1.1), "vl_pottage", faces=("up",))]
        if spoon:
            els.append(B((x + 0.5, y + 1.8, z - 0.3), (x + 3.5, y + 2.3, z + 0.3), "vl_post", rot=("z", 22.5, (x + 0.5, y + 1.8, z))))
        return els

    def cup(x, z, y):
        return [B((x - 1, y, z - 1), (x + 1, y + 2.5, z + 1), "vl_turned"), B((x - 0.7, y + 2.4, z - 0.7), (x + 0.7, y + 2.5, z + 0.7), "vl_post", faces=("up",))]

    def jug(x, z, y, mat="vl_jug"):
        """A pot-bellied jug: a broad body, a narrow neck, a lip and a handle."""
        return [B((x - 2, y, z - 2), (x + 2, y + 4, z + 2), mat), B((x - 1.5, y + 4, z - 1.5), (x + 1.5, y + 5, z + 1.5), mat),
                B((x - 1, y + 5, z - 1), (x + 1, y + 6.5, z + 1), mat), B((x - 1.3, y + 6.5, z - 1.3), (x + 1.3, y + 7, z + 1.3), mat),
                B((x + 2, y + 2, z - 0.4), (x + 3, y + 6, z + 0.4), mat), B((x + 1, y + 5.5, z - 0.4), (x + 2.5, y + 6.2, z + 0.4), mat)]

    def crock(x, z, y, w=2, h=4, mat="vl_crock", cloth=None):
        """A squat crock, its mouth tied over with a cloth or stopped with a wooden lid."""
        els = [B((x - w, y, z - w), (x + w, y + h, z + w), mat), B((x - w + 0.5, y + h, z - w + 0.5), (x + w - 0.5, y + h + 0.6, z + w - 0.5), mat)]
        if cloth:
            els += [B((x - w + 0.3, y + h + 0.6, z - w + 0.3), (x + w - 0.3, y + h + 1.1, z + w - 0.3), cloth),
                    B((x - w + 0.2, y + h - 0.6, z - w + 0.2), (x + w - 0.2, y + h + 0.1, z + w - 0.2), "lh_cord")]
        else:
            els.append(B((x - w + 0.8, y + h + 0.6, z - w + 0.8), (x + w - 0.8, y + h + 1, z + w - 0.8), "vl_turned"))
        return els

    def loaf(x, z, y):
        return [B((x - 2.5, y, z - 1.5), (x + 2.5, y + 2, z + 1.5), "vl_bread"), B((x - 2, y + 2, z - 1), (x + 2, y + 2.6, z + 1), "vl_bread")]

    def candle(x, z, y, lit=False, h=3):
        els = [B((x - 1.5, y, z - 1.5), (x + 1.5, y + 0.6, z + 1.5), "vl_pot"), B((x - 0.6, y + 0.6, z - 0.6), (x + 0.6, y + 0.6 + h, z + 0.6), "vl_tallow")]
        if lit:
            els += F.cross((x, y + 0.6 + h, z), 2, 3)
        return els

    # ---- a trestle table: thick boards on two trestles, a stretcher between them wedged through; a run joins into one
    # long board, a trestle at each end. What is on it: bowls and spoons, cups, a loaf, the green jug
    def table(left, right, goods):
        els = [B((0, 12.5, 1.5), (16, 14, 14.5), "vl_plank"),
               B((0, 11.5, 2.5), (16, 12.5, 3.5), "vl_post", faces=("north", "down")), B((0, 11.5, 12.5), (16, 12.5, 13.5), "vl_post", faces=("south", "down"))]
        for at, on in ((2, left), (12, right)):
            if on:
                els += [B((at, 0, 3), (at + 2, 1.5, 13), "vl_post"),                              # its foot
                        B((at + 0.25, 1.5, 6), (at + 1.75, 11.5, 10), "vl_post"),                 # the leg, a plank on edge
                        B((at, 10, 3), (at + 2, 11.5, 13), "vl_post")]                            # the bearer under the top
        x0 = 0 if not left else 3.5
        x1 = 16 if not right else 12.5
        if left and right:
            x0, x1 = 1, 15
        els.append(B((x0, 4.5, 7.25), (x1, 6, 8.75), "vl_post"))                                    # the stretcher, through both legs
        if left:
            els.append(B((0.6 if not right else 1, 3.6, 7.6), (1.6 if not right else 2, 6.9, 8.4), "vl_old"))   # its wedge
        if right:
            els.append(B((14 if not left else 14, 3.6, 7.6), (15 if not left else 15, 6.9, 8.4), "vl_old"))
        return els + goods

    T = 14
    F.block("castle_village_table", "Trestle Table", [
        table(True, True, bowl(5, 6, T, True) + loaf(10.5, 9, T) + cup(11, 4.5, T)),
        table(True, False, bowl(8, 5.5, T, True) + cup(12, 6, T) + bowl(7, 10.5, T)),
        table(False, False, jug(6, 8, T) + loaf(11, 6, T) + cup(12, 11, T)),
        table(False, True, bowl(8, 10.5, T) + cup(4.5, 10, T) + bowl(7.5, 5, T, True))],
        shape=(0, 0, 1.5, 16, 14, 14.5))

    # ---- a bench: a thick plank on splayed stake legs, the legs' ends showing through the seat; runs join into one
    def stake(x, front):
        """A leg leaning out to the front or the back, its foot on the floor."""
        z, ang = (5.5, 22.5) if front else (9, -22.5)
        return [B((x, -0.4, z), (x + 1.6, 7.6, z + 1.5), "vl_post", rot=("x", ang, (x + 0.8, 7.5, z + 0.75)))]

    def bench(left, right, mid):
        els = [B((0, 7, 4.5), (16, 8.5, 11.5), "vl_old")]
        for at, on in ((1.5, left), (12.9, right), (7.2, mid)):
            if on:
                els += stake(at, True) + stake(at, False)
                els += [B((at, 8.5, 5.5), (at + 1.6, 8.55, 7), "vl_post", faces=("up",)), B((at, 8.5, 9), (at + 1.6, 8.55, 10.5), "vl_post", faces=("up",))]
        return els
    F.block("castle_village_bench", "Plank Bench", [bench(True, True, False), bench(True, False, False), bench(False, False, True), bench(False, True, False)],
            shape=(0, 0, 4.5, 16, 8.5, 11.5))

    # ---- a chair: four square legs, a seat of woven rush in its frame, a ladder back of two plain slats
    chair = [B((3, 0, 3), (4.5, 8, 4.5), "vl_post"), B((11.5, 0, 3), (13, 8, 4.5), "vl_post"),
             B((3, 0, 11.5), (4.5, 20, 13), "vl_post"), B((11.5, 0, 11.5), (13, 20, 13), "vl_post"),        # back legs run up as the back
             B((4.5, 6.8, 3.2), (11.5, 8, 4.3), "vl_post"), B((4.5, 6.8, 11.7), (11.5, 8, 12.8), "vl_post"),
             B((3.2, 6.8, 4.5), (4.3, 8, 11.5), "vl_post"), B((11.7, 6.8, 4.5), (12.8, 8, 11.5), "vl_post"),
             B((4.3, 7.6, 4.3), (11.7, 8.3, 11.7), "vl_rush"),
             B((4.5, 2.5, 3.4), (11.5, 3.5, 4.1), "vl_post"), B((3.4, 2, 4.5), (4.1, 3, 11.5), "vl_post"), B((11.9, 2, 4.5), (12.6, 3, 11.5), "vl_post"),
             B((4.5, 12, 11.8), (11.5, 14, 12.7), "vl_plank"), B((4.5, 16.5, 11.8), (11.5, 18.5, 12.7), "vl_plank"),
             B((2.9, 20, 11.4), (4.6, 20.6, 13.1), "vl_old"), B((11.4, 20, 11.4), (13.1, 20.6, 13.1), "vl_old")]       # the posts' worn caps
    F.block("castle_village_chair", "Plank Chair", chair, shape=(3, 0, 3, 13, 8.3, 13))

    # ---- a stool: a thick round of plank on three splayed legs, their wedged ends through the top
    stool = [B((4, 8, 3), (12, 9.5, 13), "vl_plank"), B((3, 8, 4), (13, 9.5, 12), "vl_plank"),
             B((3.5, 8, 3.5), (12.5, 9.5, 12.5), "vl_plank"),
             B((4.5, -0.3, 4.2), (6, 8.2, 5.7), "vl_post", rot=("z", -22.5, (5.25, 8, 5))),
             B((10, -0.3, 4.2), (11.5, 8.2, 5.7), "vl_post", rot=("z", 22.5, (10.75, 8, 5))),
             B((7.25, -0.3, 10), (8.75, 8.2, 11.5), "vl_post", rot=("x", -22.5, (8, 8, 10.75))),
             B((4.6, 9.5, 4.3), (5.9, 9.55, 5.6), "vl_post", faces=("up",)), B((10.1, 9.5, 4.3), (11.4, 9.55, 5.6), "vl_post", faces=("up",)),
             B((7.35, 9.5, 10.1), (8.65, 9.55, 11.4), "vl_post", faces=("up",))]
    F.block("castle_village_stool", "Plank Stool", stool, shape=(3, 0, 3, 13, 9.5, 13))

    # ---- a chest of boards on two runners, bound in black iron straps over the lid, a hasp and staple, iron rings to lift it
    chest = [B((1.5, 1, 3), (14.5, 9, 13), "vl_plank"), B((1, 9, 2.5), (15, 10.5, 13.5), "vl_old"),
             B((2, 0, 3.5), (4, 1, 12.5), "vl_post"), B((12, 0, 3.5), (14, 1, 12.5), "vl_post")]
    for x in (3.5, 11):                                                                               # the straps, round front, lid and back
        chest += [B((x, 1, 2.6), (x + 1.5, 10.6, 3), "vl_iron"), B((x, 10.5, 2.4), (x + 1.5, 10.8, 13.6), "vl_iron"),
                  B((x, 1, 13), (x + 1.5, 10.6, 13.4), "vl_iron")]
    chest += [B((7.2, 6.5, 2.2), (8.8, 10.4, 2.6), "vl_iron"), B((7.5, 5.5, 2), (8.5, 7, 2.6), "vl_iron"),     # hasp over the staple
              B((1.1, 5, 6.5), (1.5, 7.5, 9.5), "vl_iron"), B((0.6, 4.5, 7.4), (1.1, 6.5, 8.6), "vl_iron"),        # a ring each end
              B((14.5, 5, 6.5), (14.9, 7.5, 9.5), "vl_iron"), B((14.9, 4.5, 7.4), (15.4, 6.5, 8.6), "vl_iron")]
    F.block("castle_village_chest", "Plank Chest", chest, shape=(1, 0, 2.5, 15, 10.8, 13.5))

    # ---- a dresser: a cupboard of two plank doors below (strap hinges, a wooden turn-button), open shelves above with
    # what the household has of crockery, or its stores
    def dresser(goods):
        els = [B((1, 0, 5), (2.5, 15, 16), "vl_post"), B((13.5, 0, 5), (15, 15, 16), "vl_post"),          # the sides
               B((0.5, 15, 4.5), (15.5, 16, 16), "vl_plank"),                                              # its top
               B((2.5, 0.5, 15), (13.5, 15, 16), "vl_old_v", faces=("north",)),                           # the back boards
               B((2.5, 7.5, 5), (13.5, 8.5, 16), "vl_plank"), B((2.5, 11.5, 9), (13.5, 12.3, 16), "vl_plank"),
               B((2.5, 0, 6), (7.9, 7.5, 6.6), "vl_plank_v"), B((8.1, 0, 6), (13.5, 7.5, 6.6), "vl_plank_v"),   # the doors
               B((2.5, 7.4, 5.2), (13.5, 7.6, 5.8), "vl_post"),
               B((2.5, 1.5, 5.6), (5.5, 2.5, 6), "vl_iron"), B((2.5, 5, 5.6), (5.5, 6, 6), "vl_iron"),         # strap hinges
               B((10.5, 1.5, 5.6), (13.5, 2.5, 6), "vl_iron"), B((10.5, 5, 5.6), (13.5, 6, 6), "vl_iron"),
               B((7.5, 3, 5.4), (8.5, 5, 6), "vl_post"), B((7.2, 3.6, 5.2), (8.8, 4.4, 5.4), "vl_old")]      # the turn-button
        return els + goods
    crockery = (sum([[B((x - 1.6, 12.3, 13.4), (x + 1.6, 15, 14.2), "vl_pot", rot=("x", -22.5, (x, 12.3, 14)))]
                     for x in (4.5, 8, 11.5)], [])                                                    # plates on edge
                + jug(4.5, 10.5, 8.5) + crock(11, 10.5, 8.5, 1.8, 2.5) + cup(8, 9.5, 8.5))
    stores = loaf(5, 12, 12.3) + crock(10.5, 12.5, 12.3, 1.5, 2, "vl_crock", "vl_oat") \
        + [B((3, 8.5, 9), (8, 10.5, 14), "vl_cheese"), B((3.5, 10.5, 9.5), (7.5, 10.7, 13.5), "vl_cheese")] \
        + crock(10.5, 11, 8.5, 2, 2.6, "vl_pot", "vl_russet")
    F.block("castle_village_dresser", "Plank Dresser", [dresser(crockery), dresser(stores)], shape=(0.5, 0, 4.5, 15.5, 16, 16))

    # ---- open shelves against the wall: two plank sides, three boards; crocks and jugs, or a household's stores
    def shelves(goods):
        return [B((1, 0, 9), (2.5, 16, 16), "vl_post"), B((13.5, 0, 9), (15, 16, 16), "vl_post"),
                B((2.5, 1, 9.5), (13.5, 2, 16), "vl_plank"), B((2.5, 6.5, 9.5), (13.5, 7.5, 16), "vl_plank"),
                B((2.5, 12, 9.5), (13.5, 13, 16), "vl_plank"), B((1, 15, 9.5), (15, 16, 16), "vl_plank", faces=("up", "north", "down"))] + goods
    pots = crock(5, 12.5, 2, 2, 3.5) + jug(10.5, 12.5, 2, "vl_pot") + crock(5, 12.5, 7.5, 1.5, 2.5, "vl_pot", "vl_oat") \
        + bowl(10.5, 12.5, 7.5) + [B((8, 7.5, 11.5), (13, 8, 15), "vl_turned")] + crock(4.5, 12.5, 13, 1.5, 2) + cup(8, 12, 13) + cup(11, 13, 13)
    goods = [B((3, 2, 10), (8, 5, 15.5), "vl_brown"), B((3.3, 5, 10.3), (7.7, 6, 15.2), "vl_moss"),          # folded cloth
             B((9, 2, 10.5), (13, 6, 15), "lh_wicker"), B((9.5, 6, 11), (12.5, 6.3, 14.5), "lh_berries"),
             B((3, 7.5, 10), (8, 10, 15), "vl_cheese"), B((3.4, 10, 10.4), (7.6, 10.2, 14.6), "vl_cheese")] \
        + loaf(10.5, 12.5, 7.5) + [B((3.5, 13, 11), (7.5, 15.5, 15), "vl_oat"), B((4.5, 15.5, 12), (6.5, 16, 14), "lh_cord")] \
        + crock(10.5, 12.5, 13, 1.6, 2.2, "vl_crock", "vl_russet")
    F.block("castle_village_shelf", "Plank Shelves", [shelves(pots), shelves(goods)], shape=(1, 0, 9, 15, 16, 16))

    # ---- the clerk's shelves: ledgers in leather, rolled parchments, tally sticks in a crock, the ink and the sand
    def ledger(x, y, w, h, tilt=False):
        rot = ("z", -22.5, (x, y, 12.5)) if tilt else None
        return [B((x, y, 10), (x + w, y + h, 15.5), "leather", rot=rot), B((x + 0.2, y + 0.3, 9.9), (x + w - 0.2, y + h - 0.3, 10), "vl_pages", faces=("north",), rot=rot)]

    def rolls(x0, y, n):
        return [B((x0 + k * 1.8, y + (k % 2) * 1.6, 9.8), (x0 + k * 1.8 + 1.7, y + (k % 2) * 1.6 + 1.7, 15.5), "vl_scroll",
                  uv={"north": (0, 0, 16, 16)}) for k in range(n)]
    records0 = ledger(3, 2, 1.6, 4.5) + ledger(4.7, 2, 1.8, 4) + ledger(6.6, 2, 1.5, 4.5) + ledger(8.5, 2, 1.6, 3.8, True) \
        + rolls(3, 7.5, 5) + [B((11, 7.5, 11), (13, 11, 14), "vl_crock")] \
        + [B((11.2 + k * 0.6, 11, 12 + (k % 2)), (11.6 + k * 0.6, 13.5 - k * 0.3, 12.5 + (k % 2)), "lh_split") for k in range(3)] \
        + [B((3, 13, 10.5), (9, 13.4, 15.5), "vl_pages"), B((10, 13, 11), (11.5, 14.5, 12.5), "vl_ink"), B((12, 13, 11), (13.2, 14, 12.2), "vl_pot")]
    records1 = rolls(3, 2, 6) + ledger(3, 7.5, 1.8, 4.2) + ledger(5, 7.5, 1.6, 4.5) + [B((7.5, 7.5, 10.5), (12.5, 9, 15.5), "leather"),
                B((7.7, 9, 10.7), (12.3, 10, 15.3), "vl_pages")] \
        + ledger(3, 13, 1.7, 2.8) + ledger(4.9, 13, 1.6, 2.6) + [B((8, 13, 11), (10, 15, 13), "vl_crock"), B((10.5, 13, 10.5), (13, 13.5, 15), "vl_pages")]
    F.block("castle_village_records", "Record Shelves", [shelves(records0), shelves(records1)], shape=(1, 0, 9, 15, 16, 16))

    # ---- a peg rail on the wall: a board with three turned pegs; a hooded cloak, a straw hat and a bag hung from them
    def rail(kind):
        els = [B((1, 11, 15), (15, 13, 16), "vl_old")]
        for x in (3, 8, 13):
            els += [B((x - 0.5, 11.5, 13.5), (x + 0.5, 12.5, 15), "vl_post")]
        if kind == 0:
            els += [B((0.8, 2, 13.8), (5.2, 11.5, 15), "vl_russet"), B((1.5, 9.5, 13.2), (4.5, 12.8, 14.6), "vl_russet"),   # cloak, its hood
                    B((1.4, 1.5, 13.9), (4.6, 2, 14.9), "vl_russet"),
                    B((5.5, 9.5, 13.3), (10.5, 10.1, 15.5), "vl_brown"), B((6.5, 10.1, 13.7), (9.5, 12.5, 15.2), "vl_brown"),   # a felt hat
                    B((6.4, 10.1, 13.6), (9.6, 10.8, 15.3), "vl_russet"),
                    B((11.5, 5, 14), (14.5, 9.5, 15.2), "vl_oat"), B((12.7, 9.5, 14.4), (13.3, 12.2, 14.8), "lh_cord")]   # a bag
        else:
            els += [B((1.5, 3, 14), (4.5, 11.5, 15), "vl_oat"), B((1.2, 6.5, 13.8), (4.8, 7.2, 15.1), "vl_brown"),       # a smock, belted
                    B((4, 4.5, 13.6), (5.2, 6.5, 14.4), "leather"),
                    B((6.5, 6.5, 13.8), (9.5, 11.8, 14.8), "vl_moss"), B((7, 6, 13.9), (9, 6.5, 14.7), "vl_moss"),         # a hood on its own
                    B((12, 4.5, 14.2), (14, 11.6, 14.8), "lh_cord", uv={"north": (0, 0, 2, 7)}), B((11.5, 4, 14), (14.5, 5.5, 15), "lh_cord")]  # a coil
        return els
    F.block("castle_village_peg_rail", "Peg Rail", [rail(0), rail(1)], shape=(0.8, 1.5, 13.2, 15.2, 13, 16), collide=False)

    # ---- a wash tub of staves in two iron hoops, grey water, a washboard in it, a wet cloth over the rim; a bucket by it
    SIDES = ("north", "south", "west", "east", "down")
    tub = [B((2, 0, 3), (11, 6, 12), "vl_old_v", faces=SIDES), B((1.5, 0, 4), (11.5, 6, 11), "vl_old_v", faces=SIDES),
           B((3, 0, 2.5), (10, 6, 12.5), "vl_old_v", faces=SIDES),
           B((2.5, 5.5, 3.5), (10.5, 5.6, 11.5), "vl_water", faces=("up",)),
           B((1.5, 5.99, 4), (2.5, 6, 11), "vl_old", faces=("up",)), B((10.5, 5.99, 4), (11.5, 6, 11), "vl_old", faces=("up",)),     # the rim
           B((3, 5.99, 2.5), (10, 6, 3.5), "vl_old", faces=("up",)), B((3, 5.99, 11.5), (10, 6, 12.5), "vl_old", faces=("up",)),
           B((2, 5.99, 3), (3, 6, 4), "vl_old", faces=("up",)), B((10, 5.99, 3), (11, 6, 4), "vl_old", faces=("up",)),
           B((2, 5.99, 11), (3, 6, 12), "vl_old", faces=("up",)), B((10, 5.99, 11), (11, 6, 12), "vl_old", faces=("up",)),
           B((1.3, 1, 3.8), (11.7, 2, 11.2), "vl_iron", faces=("north", "south", "west", "east")), B((1.8, 1, 2.8), (11.2, 2, 12.2), "vl_iron", faces=("north", "south", "west", "east")),
           B((2.8, 1, 2.3), (10.2, 2, 12.7), "vl_iron", faces=("north", "south", "west", "east")),
           B((1.3, 4, 3.8), (11.7, 5, 11.2), "vl_iron", faces=("north", "south", "west", "east")), B((1.8, 4, 2.8), (11.2, 5, 12.2), "vl_iron", faces=("north", "south", "west", "east")),
           B((2.8, 4, 2.3), (10.2, 5, 12.7), "vl_iron", faces=("north", "south", "west", "east")),
           B((6.5, 6, 4), (7.5, 8, 5), "vl_old_v"), B((6.5, 6, 10), (7.5, 8, 11), "vl_old_v"),                  # two staves stand up as lugs
           B((4, 2, 9), (9, 11, 10), "vl_plank", rot=("x", -22.5, (6.5, 6, 9.5))),                             # the washboard, leaning
           B((4.3, 3, 8.6), (8.7, 10, 9.1), "vl_old", rot=("x", -22.5, (6.5, 6, 9.5)), uv={"north": (0, 0, 4, 4)}),
           B((1, 3, 6), (2, 6.4, 9.5), "vl_oat"), B((1, 6, 6), (4, 6.5, 9.5), "vl_oat"),                         # a wet shirt over the rim
           # the bucket: staves, a hoop, a rope bail
           B((12, 0, 11), (15, 4.5, 14), "vl_old_v", faces=SIDES),
           B((12, 4.49, 11), (12.5, 4.5, 14), "vl_old", faces=("up",)), B((14.5, 4.49, 11), (15, 4.5, 14), "vl_old", faces=("up",)),
           B((12.5, 4.49, 11), (14.5, 4.5, 11.5), "vl_old", faces=("up",)), B((12.5, 4.49, 13.5), (14.5, 4.5, 14), "vl_old", faces=("up",)), B((11.8, 1, 10.8), (15.2, 1.6, 14.2), "vl_iron", faces=("north", "south", "west", "east")),
           B((12.5, 4.2, 11.5), (14.5, 4.3, 13.5), "vl_water", faces=("up",)),
           B((13.3, 4.5, 11), (13.7, 7, 11.4), "lh_cord"), B((13.3, 4.5, 13.6), (13.7, 7, 14), "lh_cord"), B((13.3, 6.6, 11), (13.7, 7, 14), "lh_cord")]
    F.block("castle_village_washtub", "Washing Tub", tub, shape=(1.5, 0, 2.5, 15.2, 7, 14.2))

    # ---- a hearth of fieldstone: rough jambs either side (their inner faces blackened), the fire on the flags between on
    # two firedogs of iron, a trammel hook hanging in the throat; above, an oak lintel and the stone of the chimney breast.
    # Parts: 0 one jamb, 1 the opening, 2 the other jamb, 3 over all three a block up.
    def jamb(inner_x):
        els = [B((0, 0, 3), (16, 6, 16), "vl_stone"), B((0.5, 6, 2.5), (16, 11, 16), "vl_stone"), B((0, 11, 3), (16, 16, 16), "vl_stone"),
               B((-0.01 if inner_x == 0 else 15.99, 0, 2.5), (0.01 if inner_x == 0 else 16.01, 16, 16), "vl_sooty", faces=("west" if inner_x == 0 else "east",))]
        return els
    opening = [B((0, 0, 2), (16, 1, 16), "lh_flag"), B((0, 0, 13), (16, 16, 16), "vl_sooty"),
               B((3, 1, 4), (4.5, 3.5, 12), "vl_iron"), B((11.5, 1, 4), (13, 3.5, 12), "vl_iron"),                # the firedogs
               B((2.8, 3.5, 4), (4.7, 5, 5), "vl_iron"), B((11.3, 3.5, 4), (13.2, 5, 5), "vl_iron"),
               B((2, 3.5, 7), (14, 5.5, 9), "lh_bark"), B((1.99, 3.5, 7), (2, 5.5, 9), "lh_rings", faces=("west",)),       # a log across
               B((3, 3.5, 9.5), (13, 5, 11), "lh_bark", rot=("y", 22.5, (8, 4, 10))),
               B((5, 1, 6), (11, 1.6, 12), "ember", shade=False),
               B((7.5, 6, 10.5), (8.5, 16, 11.5), "vl_iron"), B((6.5, 12, 10.6), (7.5, 13, 11.4), "vl_iron"),          # the trammel
               B((7.2, 5, 10.6), (8.8, 6.2, 11.4), "vl_iron")]
    opening += F.cross((6.5, 4.5, 8), 5, 6) + F.cross((10, 4.5, 8.5), 4, 5)
    above = [B((0, 0, 1), (16, 4, 16), "vl_post"), B((0, 4, 2.5), (16, 16, 16), "vl_stone"),
             B((0, 3.99, 1), (16, 4, 2.5), "vl_old", faces=("up",)),
             B((3.5, 1.5, 0.9), (4.5, 2.5, 1), "vl_iron", faces=("north",)), B((11.5, 1.5, 0.9), (12.5, 2.5, 1), "vl_iron", faces=("north",))]  # pegs
    F.block("castle_village_hearth", "Stone Hearth", [jamb(16), opening, jamb(0), above], shape=(0, 0, 2, 16, 16, 16), light=13)

    # ---- a candle stand: a post on a cross of two feet, an iron pricket dish at the top, one tallow candle burning
    stand = [B((2.5, 0, 7), (13.5, 1.5, 9), "vl_post"), B((7, 0, 2.5), (9, 1.5, 13.5), "vl_post"),
             B((7.1, 1.5, 7.1), (8.9, 13, 8.9), "vl_post"), B((6.6, 1.5, 6.6), (9.4, 3, 9.4), "vl_old"),
             B((6, 13, 6), (10, 13.6, 10), "vl_iron"), B((5.6, 13.6, 6), (6, 14.4, 10), "vl_iron"), B((10, 13.6, 6), (10.4, 14.4, 10), "vl_iron"),
             B((6, 13.6, 5.6), (10, 14.4, 6), "vl_iron"), B((6, 13.6, 10), (10, 14.4, 10.4), "vl_iron"),
             B((7.2, 13.6, 7.2), (8.8, 17, 8.8), "vl_tallow"), B((6.9, 13.6, 7.6), (7.2, 15.2, 8.2), "vl_tallow")]   # a drip down its side
    stand += F.cross((8, 17, 8), 3, 4)
    F.block("castle_village_candle_stand", "Candle Stand", stand, shape=(5.5, 0, 5.5, 10.5, 16, 10.5), light=12)

    # ---- a little stand by the bed: a plank top on four legs, a shelf under it; a candle (not lit) and a cup, or a bowl
    def bedside(goods):
        return [B((3, 9, 3), (13, 10.5, 13), "vl_plank"), B((3.5, 0, 3.5), (5, 9, 5), "vl_post"), B((11, 0, 3.5), (12.5, 9, 5), "vl_post"),
                B((3.5, 0, 11), (5, 9, 12.5), "vl_post"), B((11, 0, 11), (12.5, 9, 12.5), "vl_post"),
                B((4, 3, 4), (12, 4, 12), "vl_old")] + goods
    F.block("castle_village_bedside", "Bedside Stand", [
        bedside(candle(6, 8, 10.5) + cup(10, 6, 10.5) + [B((5, 4, 5), (11, 5.5, 11), "vl_oat")]),
        bedside(bowl(8, 7, 10.5) + crock(11, 10.5, 10.5, 1.2, 2, "vl_jug") + [B((5, 4, 5), (10, 6, 11), "lh_wicker")])],
        shape=(3, 0, 3, 13, 10.5, 13))

    # ---- firewood split and stacked against the wall, the ends of the billets to the front; a hatchet, or a kindling basket
    def billets(rows, seed):
        rr = __import__("random").Random(seed)
        els = []
        for row in range(rows):
            y = row * 3
            for k in range(4):
                x = 1.5 + k * 3.2 + (1.6 if row % 2 else 0)
                if x > 12.5:
                    continue
                d = rr.uniform(-0.6, 0.6)
                els += [B((x, y, 4 + d), (x + 3, y + 3, 15), "lh_bark", faces=("up", "west", "east", "south")),
                        B((x, y, 4 + d), (x + 3, y + 3, 15), "lh_rings", faces=("north",), uv={"north": (2, 2, 14, 14)})]
        return els
    wood0 = billets(4, 3) + [B((13.5, 0, 4), (14.5, 8, 5), "vl_post", rot=("z", -22.5, (14, 0, 4.5))), B((13.4, 6.5, 3.6), (16, 8.5, 5.4), "vl_iron", rot=("z", -22.5, (14, 0, 4.5)))]
    wood1 = billets(2, 7) + [B((3, 6, 7), (9, 11, 13), "lh_wicker"), B((3.5, 11, 7.5), (8.5, 12, 12.5), "lh_split")] \
        + [B((4 + k, 11, 8 + k), (4.6 + k, 13.5, 8.6 + k), "lh_bark") for k in range(3)]
    F.block("castle_village_firewood", "Stacked Firewood", [wood0, wood1], shape=(1, 0, 3.4, 15, 12, 15))

    # ---- the dog's basket by the fire: low wicker, straw in it, an old blanket, a gnawed bone
    dog = [B((2, 0, 3), (14, 1, 13), "lh_wicker"), B((2, 1, 3), (3.2, 4, 13), "lh_wicker"), B((12.8, 1, 3), (14, 4, 13), "lh_wicker"),
           B((3.2, 1, 3), (12.8, 3, 4.2), "lh_wicker"), B((3.2, 1, 11.8), (12.8, 4, 13), "lh_wicker"),         # low at the front, to step in
           B((1.5, 3.6, 2.5), (3.4, 4.6, 13.5), "lh_wicker"), B((12.6, 3.6, 2.5), (14.5, 4.6, 13.5), "lh_wicker"),
           B((3.4, 3.6, 11.6), (12.6, 4.6, 13.5), "lh_wicker"), B((3.4, 2.6, 2.5), (12.6, 3.4, 4.4), "lh_wicker"),
           B((3.2, 1, 4.2), (12.8, 2, 11.8), "straw"),
           B((4, 2, 5), (12, 2.6, 11.5), "vl_russet"), B((3.3, 2, 8.5), (7, 4, 11.6), "vl_russet"),             # an old blanket, rucked up
           B((8, 2.6, 6), (11, 3.2, 7), "lh_bone"), B((7.6, 2.5, 5.8), (8.4, 3.4, 7.2), "lh_bone"), B((10.6, 2.5, 5.8), (11.4, 3.4, 7.2), "lh_bone")]
    F.block("castle_village_dog_basket", "Dog's Basket", dog, shape=(1.5, 0, 2.5, 14.5, 4.6, 13.5), collide=False)
