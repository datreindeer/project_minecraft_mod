"""The catacombs' own pieces (docs/capital-plan.md, "Catacombs: bygget"): the loculus (a burial niche cut in the gallery
wall, sealed with its carved slab or open on a body wrapped in linen), the broken loculus (a slab cracked or fallen, the
niche emptied but for a skull, a clay lamp left burning), the skull shelf (bones and skulls laid in courses in a recess of
the wall), the bone stack (long bones stacked end-on under a band of skulls, a pyramid of skulls, a drum of a bone
column), the bone chandelier, the weathered effigy on its chest tomb, the sexton's horn lantern, mourners' offerings,
the faded fresco of the rock chapel, the rock-cut altar, the iron gate of a family crypt standing open, a little punt
moored on still water, and rubble where the rock has come down.

Everything faces north (front to z = 0, its back against a wall at z = 16). Old and quiet, never gory: yellowed bone,
grey-green tuff, linen, candle wax, the warm light of a few flames."""
from castle_furniture_arcane import _tex
from castle_furniture_hall import flat

NS, WE, UD = ("north", "south"), ("west", "east"), ("up", "down")
FULL = {f: (0, 0, 16, 16) for f in ("north", "south", "west", "east", "up", "down")}


def _bone(base, seed):
    def f(x, y, r):
        t = (x * 7 + y * 3) % 11
        c = tuple(v + (t - 5) for v in base)
        return tuple(v - 22 for v in c) if (x * 5 + y * 9) % 37 == 0 else c
    return _tex(f, seed, 6)


def _rock(seed, base=(104, 108, 96)):
    """Grey-green tuff, soft and pitted."""
    def f(x, y, r):
        if r.random() < 0.07:
            return tuple(v - 26 for v in base)
        if r.random() < 0.08:
            return tuple(v + 14 for v in base)
        return base
    return _tex(f, seed, 7)


def _slab(seed):
    """A sealing slab's dressed face, pale and worn, its edge chamfered."""
    def f(x, y, r):
        if x in (0, 15) or y in (0, 15):
            return (128, 124, 108)
        return (178, 172, 152) if (x * 3 + y * 5) % 13 else (162, 156, 136)
    return _tex(f, seed, 5)


def _shroud(seed):
    """Linen wound round and round: pale bands, a darker edge to each turn."""
    def f(x, y, r):
        u = (x + y * 2) % 6
        return (156, 142, 116) if u == 0 else (212, 200, 172) if u in (2, 3) else (194, 182, 152)
    return _tex(f, seed, 5)


def _moss(seed):
    def f(x, y, r):
        return (70, 96, 44) if r.random() < 0.55 else (52, 76, 34) if r.random() < 0.6 else (96, 120, 58)
    return _tex(f, seed, 6)


def _flowers(seed):
    """A posy: white and madder heads on green, a dried brown one here and there."""
    def f(x, y, r):
        k = (x * 5 + y * 7) % 9
        return (236, 232, 220) if k == 0 else (176, 52, 56) if k == 3 else (132, 96, 58) if k == 6 else (72, 104, 50)
    return _tex(f, seed, 6)


def _horn(seed):
    """Horn panes with the candle behind them: amber, brighter in the middle."""
    def f(x, y, r):
        d = abs(x - 7.5) + abs(y - 8)
        return (255, 214, 130) if d < 5 else (236, 174, 88) if d < 9 else (196, 132, 64)
    return _tex(f, seed, 4)


# ---------------------------------------------------------------- the fresco: one faded picture over four parts

def _fresco():
    """The First Light: a saint in a pale robe under an arch holds up a lamp, its rays gilt, two souls kneel either side;
    a red ochre border round it. Faded toward the plaster, with patches where the paint has fallen and a crack across.
    32 x 32, cut in four (0 lower left, 1 lower right, 2 upper left, 3 upper right as seen from the front)."""
    import random
    from PIL import Image
    r = random.Random(2701)
    img = Image.new("RGBA", (32, 32))
    px = img.load()
    plaster, ground, border = (214, 204, 182), (150, 168, 160), (160, 82, 60)
    for y in range(32):
        for x in range(32):
            c = ground
            if x < 2 or x > 29 or y < 2 or y > 29:
                c = border
            elif x < 3 or x > 28 or y < 3 or y > 28:
                c = (196, 170, 116)
            else:
                dx, dy = x - 15.5, y - 11
                if (dx * dx) / 64 + (dy * dy) / 100 <= 1 and y < 12 or abs(dx) <= 8 and 11 <= y <= 27:   # the arch's field
                    c = (176, 186, 196)
                if abs(dx) in (8.5, 9.5) and y >= 11 or (8.5 <= ((dx * dx) / 64 + (dy * dy) / 100) ** 0.5 * 8 <= 9.5 and y < 12):
                    c = (128, 104, 80)
                # the saint: a pale robe widening to the foot, the head, a gilt halo, the lamp held up in the right hand
                w = 2 + (y - 13) * 0.28
                if 13 <= y <= 27 and abs(dx) <= w:
                    c = (226, 220, 204) if abs(dx) < w - 1 else (170, 150, 120)
                if (dx * dx + (y - 10.5) ** 2) <= 3.2:
                    c = (210, 168, 128)
                if 3.2 < (dx * dx + (y - 10.5) ** 2) <= 7.5 and y <= 11:
                    c = (228, 190, 92)
                if 20 <= x <= 22 and 6 <= y <= 13:
                    c = (226, 220, 204) if x == 21 and y >= 9 else c
                if 19 <= x <= 23 and 4 <= y <= 7:
                    c = (250, 222, 120) if (x - 21) ** 2 + (y - 5.5) ** 2 <= 2.5 else c
                for k in range(8):                                                                      # the lamp's rays
                    import math
                    a = k * math.pi / 4
                    for t in (3.0, 4.0):
                        if round(21 + math.cos(a) * t) == x and round(5.5 + math.sin(a) * t) == y and y < 13:
                            c = (236, 204, 110)
                # the kneeling souls, small and dark-robed, either side of the arch's foot
                for cx in (6, 25):
                    if 21 <= y <= 27 and abs(x - cx) <= (1 if y < 23 else 2):
                        c = (96, 74, 92) if cx == 6 else (78, 92, 110)
                    if (x - cx) ** 2 + (y - 19.5) ** 2 <= 1.4:
                        c = (204, 162, 124)
                if y >= 27 and 3 <= x <= 28:
                    c = (124, 116, 96)
            px[x, y] = c + (255,)
    # fade toward the plaster, lose patches, a crack
    for y in range(32):
        for x in range(32):
            c = px[x, y][:3]
            f = 0.42 + 0.12 * r.random()
            c = tuple(int(a * (1 - f) + b * f) for a, b in zip(c, plaster))
            if ((x - 27) ** 2 + (y - 24) ** 2 < 14 + r.random() * 6) or ((x - 4) ** 2 + (y - 7) ** 2 < 9 + r.random() * 5) or ((x - 12) ** 2 + (y - 29) ** 2 < 7):
                c = (206, 198, 180) if r.random() < 0.8 else (180, 172, 154)
            if (x + 2 * y) % 41 == 17 or (abs(y - (x * 0.55 + 6)) < 0.5 and x > 14):
                c = (112, 104, 92)
            n = r.randint(-5, 5)
            px[x, y] = tuple(max(0, min(255, v + n)) for v in c) + (255,)
    return {"cata_fresco_0": img.crop((0, 16, 16, 32)), "cata_fresco_1": img.crop((16, 16, 32, 32)),
            "cata_fresco_2": img.crop((0, 0, 16, 16)), "cata_fresco_3": img.crop((16, 0, 32, 16))}


def _textures():
    t = {"cata_bone": _bone((214, 200, 166), 2701), "cata_bone_old": _bone((180, 164, 128), 2702), "cata_skull": _bone((222, 210, 178), 2703),
         "cata_rock": _rock(2704), "cata_pale": _rock(2713, (170, 166, 150)), "cata_rock_dark": _rock(2705, (78, 82, 74)), "cata_slab": _slab(2706), "cata_shroud": _shroud(2707),
         "cata_moss": _moss(2708), "cata_flowers": _flowers(2709), "cata_horn": _horn(2710),
         "cata_clay": _tex(lambda x, y, r: (156, 92, 58) if (x + y) % 5 else (132, 76, 48), 2711, 5),
         "cata_hull": _tex(lambda x, y, r: (60, 44, 30) if y % 4 == 3 else (92, 68, 44) if (x // 5 + y // 4) % 2 else (100, 74, 48), 2712, 5)}
    t.update(_fresco())
    return t


def register(F):
    F.mats.update(_textures())
    B = F.box
    BONE, OLD, SK, ROCK, DARK, SLAB, SHROUD = "cata_bone", "cata_bone_old", "cata_skull", "cata_rock", "cata_rock_dark", "cata_slab", "cata_shroud"
    IR, BLK, WAX, SOOT, OAK, W = "iron", "black_steel", "wax", "soot", "oak", "walnut"

    def block(bid, name, parts, **kw):
        F.block("castle_catacombs_" + bid, name, [flat(p) for p in parts], **kw)

    def skull(x, y, z, k=1.0, mat=SK):
        """A skull looking north, its face at z, its foot at y, k its size (1: four pixels wide)."""
        return [B((x - 2 * k, y + 1.4 * k, z + 0.2 * k), (x + 2 * k, y + 4.4 * k, z + 4.2 * k), mat),
                B((x - 1.5 * k, y, z + 0.5 * k), (x + 1.5 * k, y + 1.6 * k, z + 3.2 * k), mat),
                B((x - 1.6 * k, y + 1.8 * k, z + 0.1 * k), (x - 0.35 * k, y + 2.9 * k, z + 0.5 * k), SOOT),
                B((x + 0.35 * k, y + 1.8 * k, z + 0.1 * k), (x + 1.6 * k, y + 2.9 * k, z + 0.5 * k), SOOT),
                B((x - 0.3 * k, y + 1.1 * k, z + 0.4 * k), (x + 0.3 * k, y + 1.7 * k, z + 0.8 * k), SOOT),
                B((x - 1.1 * k, y + 0.5 * k, z + 0.4 * k), (x + 1.1 * k, y + 0.7 * k, z + 0.6 * k), OLD)]

    def end(x, y, z, depth, r=0.9, mat=BONE):
        """A long bone seen end-on: its knob at the front, the shaft going back."""
        return [B((x - r * 0.7, y - r * 0.7, z + 1.0), (x + r * 0.7, y + r * 0.7, z + depth), mat),
                B((x - r, y - r, z), (x + r, y + r, z + 1.2), mat)]

    def long_x(x0, x1, y, z, r=0.6, mat=BONE):
        """A long bone lying along x, a knob at each end."""
        return [B((x0 + 0.8, y, z - r), (x1 - 0.8, y + 2 * r, z + r), mat),
                B((x0, y - 0.2, z - r - 0.3), (x0 + 1.2, y + 2 * r + 0.2, z + r + 0.3), mat),
                B((x1 - 1.2, y - 0.2, z - r - 0.3), (x1, y + 2 * r + 0.2, z + r + 0.3), mat)]

    def flame(x, y, z, w=1.6, h=2.2):
        return F.cross((x, y, z), w, h)

    def candle(x, y, z, h=3.0, r=0.6):
        return [B((x - r, y, z - r), (x + r, y + h, z + r), WAX), B((x - 0.12, y + h, z - 0.12), (x + 0.12, y + h + 0.5, z + 0.12), SOOT),
                *flame(x, y + h + 0.2, z, 1.4, 2.0)]

    # ---- the loculus: a niche cut into the wall, the rock round it, in pairs along a gallery (part 0 left, 1 right,
    # sealed with a slab: the left half carries the name, the right the light's sign; parts 2, 3 open on a body wrapped
    # in linen, head to the left, a sprig laid by it)
    def niche(right):
        jamb = (14, 4, 0) if right else (0, 4, 0)
        return [B((0, 0, 13), (16, 16, 16), ROCK, faces=("north",) + UD + WE), B((0, 0, 0), (16, 4, 13), ROCK, faces=("north", "up") + WE),
                B((0, 12, 0), (16, 16, 13), ROCK, faces=("north", "down") + WE), B(jamb, (jamb[0] + 2, 12, 13), ROCK),
                B((0, 3.5, -0.4), (16, 4.2, 1.2), OLD, faces=("north", "up", "down"))]                          # the sill's worn lip

    def sealed(right):
        x0, x1 = (0.2, 13.6) if right else (2.4, 15.8)
        els = niche(right) + [B((x0, 4.2, 1.0), (x1, 11.8, 2.6), SLAB), B((x0, 11.8, 1.4), (x1, 12.0, 2.6), SOOT, faces=("north",)),
                              B((x0 - 0.2, 4.0, 1.6), (x1 + 0.2, 12.0, 2.8), "cata_rock_dark", faces=("north",))]
        if not right:                                                                                           # the name, incised
            for i, (a, b) in enumerate(((4.4, 13.6), (4.0, 14.0), (5.2, 12.4))):
                y = 9.6 - i * 1.8
                els.append(B((a, y, 0.85), (b, y + 0.6, 1.0), SOOT))
            els.append(B((3.4, 5.0, 0.85), (14.8, 5.3, 1.0), "cata_rock_dark"))
        else:                                                                                                   # a lamp with rays, a palm
            els += [B((5.2, 7.0, 0.85), (8.8, 8.2, 1.0), SOOT), B((6.4, 8.2, 0.85), (7.6, 9.0, 1.0), SOOT)]
            for dx, dy in ((-2.4, 2.6), (0, 3.4), (2.4, 2.6), (-3.0, 0.8), (3.0, 0.8)):
                els.append(B((7.0 + dx - 0.25, 8.6 + dy - 0.25, 0.85), (7.0 + dx + 0.25, 8.6 + dy + 0.25, 1.0), SOOT))
            els += [B((11.0, 5.2, 0.85), (11.4, 10.6, 1.0), SOOT), B((9.8, 8.8, 0.85), (12.6, 9.2, 1.0), SOOT, rot=("z", 22.5, (11.2, 9, 0.9))),
                    B((9.8, 7.4, 0.85), (12.6, 7.8, 1.0), SOOT, rot=("z", -22.5, (11.2, 7.6, 0.9)))]
        return els

    def opened(right):
        els = niche(right) + [B((0, 4.0, 1.2), (16, 4.3, 12.8), "cata_rock_dark", faces=("up",))]
        if not right:                                                                                           # the head end
            els += [B((4.6, 4.2, 4.2), (16, 7.0, 10.2), SHROUD), B((2.4, 4.3, 4.8), (5.0, 7.0, 9.6), SHROUD), B((2.0, 4.6, 5.4), (2.8, 6.6, 9.0), SHROUD),
                    B((7.0, 4.1, 4.0), (7.6, 7.2, 10.4), "cata_bone_old"), B((11.0, 4.1, 4.0), (11.6, 7.2, 10.4), "cata_bone_old"),
                    B((3.4, 7.0, 6.0), (6.4, 7.3, 8.4), "cata_shroud", rot=("x", 22.5, (5, 7, 7))),
                    B((8.0, 7.0, 3.6), (12.4, 7.6, 4.6), "cata_flowers", rot=("y", 22.5, (10, 7, 4)))]
        else:                                                                                                   # the feet, tapering
            els += [B((0, 4.2, 4.2), (9.4, 6.8, 10.2), SHROUD), B((9.4, 4.2, 4.8), (12.6, 6.2, 9.6), SHROUD), B((12.6, 4.2, 5.6), (13.4, 5.4, 8.8), SHROUD),
                    B((3.0, 4.1, 4.0), (3.6, 7.0, 10.4), "cata_bone_old"), B((8.0, 4.1, 4.6), (8.6, 6.4, 9.8), "cata_bone_old"),
                    B((1.0, 4.2, 1.8), (3.4, 5.6, 4.2), "cata_clay"), B((1.6, 5.6, 2.4), (2.8, 6.0, 3.6), SOOT)]       # a little pot left at the sill
        return els
    block("loculus", "Loculus", [sealed(False), sealed(True), opened(False), opened(True)], shape=(0, 0, 0, 16, 16, 16))

    # ---- the broken loculus: (0) the left half of a slab broken off at a slant, the dark niche over it; (1) the right half
    # fallen forward, leaning on the sill, a skull looking out over it; (2) an emptied niche, a skull and two long bones;
    # (3) the niche with a clay lamp left burning and a jar
    def broken(part):
        right = part in (1, 3)
        els = niche(right) + [B((0, 4.0, 1.2), (16, 4.3, 12.8), "cata_rock_dark", faces=("up",))]
        if part == 0:
            for i, top in enumerate((8.6, 8.0, 7.2, 6.6, 6.0, 5.6)):
                x = 2.4 + i * 2.2
                els.append(B((x, 4.2, 1.0), (x + 2.2, top, 2.6), SLAB))
            els += [B((8.0, 4.2, 4.0), (13.0, 5.4, 6.4), "cata_bone_old"), *long_x(4.0, 12.0, 4.3, 8.0, 0.5, OLD)]
        elif part == 1:
            els += [B((0.4, 4.2, 0.2), (12.0, 11.4, 1.8), SLAB, rot=("x", -22.5, (6, 4.2, 1))), B((5.0, 6.0, -1.6), (7.0, 6.4, -1.2), SOOT, rot=("x", -22.5, (6, 4.2, 1))),
                    *skull(8.0, 4.3, 5.0, 0.9)]
        elif part == 2:
            els += [*skull(7.0, 4.3, 4.0, 1.0, OLD), *long_x(9.0, 15.6, 4.3, 7.4, 0.55), *long_x(3.0, 9.4, 4.3, 10.0, 0.55, OLD)]
        else:
            els += [B((4.6, 4.3, 3.6), (8.4, 5.4, 6.8), "cata_clay"), B((3.6, 4.6, 4.6), (4.6, 5.2, 5.8), "cata_clay"), B((5.8, 5.4, 4.6), (7.0, 5.8, 5.8), SOOT),
                    *flame(4.1, 5.0, 5.2, 1.4, 2.0), B((9.6, 4.3, 6.0), (12.4, 8.6, 9.0), "cata_clay"), B((10.0, 8.6, 6.4), (12.0, 9.2, 8.6), "cata_clay"),
                    B((10.4, 9.2, 6.8), (11.6, 9.6, 8.2), SOOT)]
        return els
    block("loculus_broken", "Broken Loculus", [broken(0), broken(1), broken(2), broken(3)], shape=(0, 0, 0, 16, 16, 16), light=8)

    # ---- the skull shelf, in a recess of the wall nine pixels deep: (0) two courses of skulls between courses of long
    # bones seen end-on; (1) a skull over two crossed long bones on a field of bone ends; (2) the crowning course: a row
    # of small skulls under an arch of bones, bone ends below
    def ends_row(y, z, n=8, x0=1.0, step=2.0, depth=6.0, mat=BONE):
        out = []
        for i in range(n):
            out += end(x0 + i * step, y + (0.3 if i % 2 else 0), z, depth, 0.9, mat if i % 3 else OLD)
        return out

    back = lambda: [B((0, 0, 15), (16, 16, 16), DARK, faces=("north",))]
    shelf0 = back() + ends_row(1.0, 9.6) + ends_row(2.9, 9.8, x0=2.0, mat=OLD)[:-2] + ends_row(9.2, 9.6) + ends_row(11.1, 9.8, x0=2.0)[:-2]
    for i, x in enumerate((2.2, 6.1, 10.0, 13.9)):
        shelf0 += skull(x, 4.0, 10.0, 0.9, SK if i % 2 else OLD)
    shelf0 += skull(4.1, 12.2, 10.6, 0.8) + skull(11.9, 12.2, 10.6, 0.8, OLD) + ends_row(14.6, 10.6, n=8, x0=1.0, depth=5.0)
    shelf1 = back() + ends_row(1.0, 10.2) + ends_row(14.8, 10.2)
    for y in (3.0, 5.0, 7.0, 9.0, 11.0, 13.0):
        for x in (1.0, 15.0):
            shelf1 += end(x, y, 10.4, 5.0)
    shelf1 += skull(8.0, 5.8, 9.4, 1.15) + [B((1.6, 6.4, 11.0), (14.4, 7.6, 12.2), BONE, rot=("z", 45, (8, 7, 11.6))), B((1.6, 6.4, 11.2), (14.4, 7.6, 12.4), OLD, rot=("z", -45, (8, 7, 11.8)))]
    shelf1 += [B((3.0, 2.6, 13.0), (13.0, 13.6, 15.0), "cata_bone_old", faces=("north",))]
    shelf2 = back() + ends_row(0.8, 9.8) + ends_row(2.7, 10.0, x0=2.0, mat=OLD)[:-2]
    for i, x in enumerate((1.9, 4.6, 7.3, 10.0, 12.7, 14.3)[:5]):
        shelf2 += skull(x + 0.7, 4.0, 10.4, 0.62, SK if i % 2 else OLD)
    for k, (x, y) in enumerate(((1.0, 8.4), (2.4, 10.6), (4.4, 12.2), (6.8, 13.0), (9.2, 13.0), (11.6, 12.2), (13.6, 10.6), (15.0, 8.4))):
        shelf2 += end(x, y, 10.6, 5.0, 0.8, BONE if k % 2 else OLD)
    shelf2 += skull(8.0, 8.6, 10.8, 0.75) + [B((0, 15.0, 9.0), (16, 16, 16), "cata_rock", faces=("down", "north"))]
    block("skull_shelf", "Skull Shelf", [shelf0, shelf1, shelf2], shape=(0, 0, 9, 16, 16, 16))

    # ---- the bone stack: (0) long bones stacked end-on into a low wall, a band of skulls along its top; (1) a pyramid
    # of skulls on a low stack; (2) a drum of a bone column: bone ends round it, a ring of skulls (stack them)
    st0 = []
    for row, y in enumerate((1.0, 2.9, 4.8, 6.7)):
        st0 += ends_row(y, 4.0 + row * 0.2, n=8, x0=1.0 + (row % 2) * 0.5, depth=11.0, mat=OLD if row % 2 else BONE)
    for i, x in enumerate((2.0, 6.0, 10.0, 14.0)):
        st0 += skull(x, 7.8, 4.6, 0.95, SK if i % 2 == 0 else OLD)
    st0 += [B((0.4, 7.6, 9.0), (15.6, 11.0, 16.0), OLD, faces=("up",) + WE)]
    st1 = []
    for row, y in enumerate((1.0, 2.9)):
        st1 += ends_row(y, 2.0, n=8, x0=1.0, depth=12.0, mat=OLD if row else BONE)
    st1 += [B((0.2, 0, 2.4), (15.8, 3.8, 15.0), OLD, faces=("up", "south") + WE)]
    for x, z in ((3.0, 2.4), (8.0, 2.4), (13.0, 2.4), (3.0, 8.4), (8.0, 8.4), (13.0, 8.4)):
        st1 += skull(x, 3.8, z, 1.05, SK if (x + z) % 2 else OLD)
    for x, z in ((5.5, 4.6), (10.5, 4.6)):
        st1 += skull(x, 8.2, z, 1.0)
    st1 += skull(8.0, 12.4, 6.0, 0.85, OLD)
    st2 = [B((3.0, 0, 3.0), (13.0, 16, 13.0), OLD, faces=UD)]
    for y in (1.0, 2.9, 11.2, 13.1, 15.0):
        for x in (3.8, 6.0, 8.0, 10.0, 12.2):
            st2 += end(x, y if y < 15 else 14.8, 2.2, 3.0, 0.9, BONE if (x + y) % 2 else OLD)
        for z in (3.8, 6.0, 8.0, 10.0, 12.2):
            st2 += [B((2.2, y - 0.9, z - 0.9), (3.4, y + 0.9, z + 0.9), BONE), B((12.6, y - 0.9, z - 0.9), (13.8, y + 0.9, z + 0.9), OLD),
                    B((z - 0.9, y - 0.9, 12.6), (z + 0.9, y + 0.9, 13.8), BONE)]
    for x in (5.0, 11.0):
        st2 += skull(x, 4.4, 1.6, 1.0)
    st2 += skull(8.0, 4.4, 1.4, 1.05, OLD) + [B((2.0, 4.0, 4.0), (3.0, 10.0, 12.0), SK), B((13.0, 4.0, 4.0), (14.0, 10.0, 12.0), SK), B((4.0, 4.0, 13.0), (12.0, 10.0, 14.0), SK)]
    block("bone_stack", "Bone Stack", [st0, st1, st2], shape=(1, 0, 2, 15, 13, 16))

    # ---- the bone column, slim, in two drums: (0) the shaft: femurs stood on end in two courses round a core, a ring of
    # bone ends at the joint; (1) the head: one course of femurs, a band of four skulls looking out, a moulded capital
    # under the candle stand
    def femur(cx, cz, y0, y1, r=0.85, mat=BONE):
        """A long bone stood on end, a knob at each end."""
        return [B((cx - r * 0.65, y0 + 0.9, cz - r * 0.65), (cx + r * 0.65, y1 - 0.9, cz + r * 0.65), mat),
                B((cx - r, y0, cz - r), (cx + r, y0 + 1.1, cz + r), mat), B((cx - r, y1 - 1.1, cz - r), (cx + r, y1, cz + r), mat)]

    RING = ((8.0, 4.9), (10.2, 5.8), (11.1, 8.0), (10.2, 10.2), (8.0, 11.1), (5.8, 10.2), (4.9, 8.0), (5.8, 5.8))

    def ring_femurs(y0, y1, salt):
        out = []
        for i, (x, z) in enumerate(RING):
            out += femur(x, z, y0, y1, 0.85, BONE if (i + salt) % 3 else OLD)
        return out

    def skull_out(dx, dz, y):
        """A small skull on the column's ring looking out along (dx, dz), its sockets on the outer face."""
        cx, cz = 8 + dx * 2.6, 8 + dz * 2.6
        els = [B((cx - 1.7, y, cz - 1.7), (cx + 1.7, y + 3.2, cz + 1.7), SK), B((cx - 1.2, y - 0.9, cz - 1.2), (cx + 1.2, y, cz + 1.2), SK)]
        fx, fz = cx + dx * 1.7, cz + dz * 1.7
        for o in (-0.85, 0.85):
            ex, ez = (fx, cz + o) if dx else (cx + o, fz)
            els.append(B((ex - (0.15 if dx else 0.5), y + 1.3, ez - (0.5 if dx else 0.15)), (ex + (0.15 if dx else 0.5), y + 2.3, ez + (0.5 if dx else 0.15)), SOOT))
        return els

    core = lambda y0, y1: [B((6.0, y0, 6.0), (10.0, y1, 10.0), OLD, faces=WE + NS)]
    col0 = core(0, 16) + ring_femurs(0.0, 7.8, 0) + ring_femurs(8.2, 16.0, 1)
    col0 += [B((4.0, 0, 4.0), (12.0, 0.8, 12.0), "cata_rock_dark")]                                                     # the footing
    for i, (x, z) in enumerate(RING):
        col0 += [B((x - 0.7, 7.4, z - 0.7), (x + 0.7, 8.6, z + 0.7), OLD if i % 2 else BONE)]                           # the joint
    col1 = core(0, 13.0) + ring_femurs(0.0, 7.4, 2)
    for dx, dz in ((0, -1), (1, 0), (0, 1), (-1, 0)):
        col1 += skull_out(dx, dz, 8.6)
    col1 += [B((5.0, 7.4, 5.0), (11.0, 8.2, 11.0), OLD), B((5.2, 11.8, 5.2), (10.8, 12.6, 10.8), OLD),                   # bands either side of the skulls
             B((4.6, 12.6, 4.6), (11.4, 13.8, 11.4), BONE), B((3.6, 13.8, 3.6), (12.4, 15.0, 12.4), OLD),                 # the capital, moulded out
             B((3.2, 15.0, 3.2), (12.8, 16.0, 12.8), "cata_rock_dark")]                                                 # its abacus
    block("bone_column", "Bone Column", [col0, col1], shape=(3.2, 0, 3.2, 12.8, 16, 12.8))

    # ---- the bone chandelier: (0) its body: a cluster of skulls hung downward, four long bones crossing as eight arms,
    # a cup and a candle on each, small skulls between, a tassel of vertebrae under it; (1) its chain of vertebrae
    ch = skull(8.0, 3.0, 6.0, 1.1) + [B((6.4, 7.4, 6.4), (9.6, 8.6, 9.6), BONE), B((7.2, 1.2, 7.2), (8.8, 3.0, 8.8), OLD), B((7.6, -1.4, 7.6), (8.4, 1.2, 8.4), BONE),
                                      B((7.0, -2.2, 7.0), (9.0, -1.4, 9.0), OLD)]
    for rot in (0, 90):
        if rot == 0:
            ch += long_x(-3.0, 19.0, 7.6, 8.0, 0.55)
        else:
            ch += [B((7.45, 7.6, -2.2), (8.55, 8.7, 18.2), BONE), B((7.2, 7.4, -3.0), (8.8, 8.9, -1.8), BONE), B((7.2, 7.4, 17.8), (8.8, 8.9, 19.0), BONE)]
    ch += [B((-1.6, 7.6, 7.45), (17.6, 8.7, 8.55), OLD, rot=("y", 45, (8, 8, 8))), B((-1.6, 7.6, 7.45), (17.6, 8.7, 8.55), OLD, rot=("y", -45, (8, 8, 8)))]
    for cx, cz in ((-2.0, 8.0), (18.0, 8.0), (8.0, -2.0), (8.0, 18.0), (1.0, 1.0), (15.0, 1.0), (1.0, 15.0), (15.0, 15.0)):
        ch += [B((cx - 1.0, 8.7, cz - 1.0), (cx + 1.0, 9.5, cz + 1.0), OLD), *candle(cx, 9.5, cz, 2.4, 0.5)]
    for cx, cz in ((3.5, 8.0), (12.5, 8.0)):
        ch += skull(cx, 8.7, cz - 1.6, 0.6)
    ch += [B((7.2, 8.6, 7.2), (8.8, 16.0, 8.8), BONE)]
    chain = []
    for i, y in enumerate((0.0, 2.7, 5.4, 8.1, 10.8, 13.5)):
        chain += [B((7.0, y, 7.0), (9.0, y + 1.6, 9.0), BONE if i % 2 else OLD), B((6.2, y + 0.5, 7.6), (9.8, y + 1.1, 8.4), OLD), B((7.5, y + 1.6, 7.5), (8.5, y + 2.7, 8.5), BONE)]
    chain += [B((6.0, 15.4, 6.0), (10.0, 16.0, 10.0), BLK)]
    block("bone_chandelier", "Bone Chandelier", [ch, chain], shape=(4, 0, 4, 12, 16, 12), light=12, collide=False)

    # ---- the effigy on its chest tomb, weathered grey with moss in the folds (part 0 the head end, 1 the foot): a
    # knight in a long gown, hands joined in prayer, his head on a cushion, a hound at his feet; quatrefoils on the chest
    G, GD, MOSS, P = "cata_rock", "cata_rock_dark", "cata_moss", "cata_pale"

    def tomb(foot):
        els = [B((0, 0, 1.6), (16, 1.6, 14.4), GD), B((0, 1.6, 2.4), (16, 8.4, 13.6), G), B((0, 8.4, 1.8), (16, 9.6, 14.2), GD)]
        for qx in ((4.0, 12.0) if True else ()):
            els += [B((qx - 2.0, 3.4, 2.1), (qx + 2.0, 6.6, 2.4), GD), B((qx - 1.0, 2.6, 2.1), (qx + 1.0, 7.4, 2.4), GD),
                    B((qx - 0.8, 4.2, 2.0), (qx + 0.8, 5.8, 2.1), MOSS)]
        els += [B((0, 1.6, 2.2), (16, 2.2, 2.4), MOSS, faces=("north", "up"))]
        if not foot:
            els += [B((0.6, 9.6, 4.4), (5.4, 11.4, 11.6), P), B((1.2, 11.4, 5.0), (4.6, 11.8, 11.0), GD),             # the cushion
                    B((3.0, 10.8, 6.0), (6.8, 13.8, 10.0), P), B((3.4, 13.6, 6.6), (6.4, 14.2, 9.4), GD),             # the head, a fillet
                    B((6.4, 9.6, 4.8), (16, 12.6, 11.2), P), B((10.0, 12.6, 7.2), (12.0, 15.6, 8.8), P),             # the body, the joined hands
                    B((9.6, 12.4, 6.6), (12.4, 13.4, 9.4), GD), B((6.8, 12.4, 5.2), (15.4, 12.8, 10.8), MOSS, faces=("up",))]
        else:
            els += [B((0, 9.6, 5.0), (9.0, 12.0, 11.0), P), B((0, 12.0, 6.4), (8.0, 12.4, 9.6), GD),                   # the gown's skirts
                    B((7.4, 9.6, 5.6), (10.0, 12.6, 7.6), P), B((7.4, 9.6, 8.4), (10.0, 12.6, 10.4), P),              # the feet
                    B((10.2, 9.6, 5.0), (15.2, 11.6, 11.0), P), B((13.4, 11.0, 6.4), (15.8, 13.0, 9.6), P),           # the hound curled, its head
                    B((14.8, 12.6, 6.8), (15.4, 13.6, 7.4), GD), B((14.8, 12.6, 8.6), (15.4, 13.6, 9.2), GD), B((1.0, 12.0, 6.0), (6.0, 12.3, 10.0), MOSS, faces=("up",))]
        return els
    block("effigy", "Weathered Effigy", [tomb(False), tomb(True)], shape=(0, 0, 1.5, 16, 14, 14.5))

    # ---- the sexton's horn lantern: (0) set down on the floor, a ring to carry it; (1) hung from an iron arm out of the wall
    def lantern(y0, z0):
        x0 = 4.6
        els = [B((x0, y0, z0), (16 - x0, y0 + 0.8, z0 + 6.8), BLK), B((x0 + 0.4, y0 + 7.4, z0 + 0.4), (16 - x0 - 0.4, y0 + 8.2, z0 + 6.4), BLK),
               B((6.0, y0 + 8.2, z0 + 1.6), (10.0, y0 + 9.2, z0 + 5.2), BLK), B((7.4, y0 + 9.2, z0 + 3.0), (8.6, y0 + 9.8, z0 + 3.8), IR)]
        for px, pz in ((x0, z0), (16 - x0 - 0.8, z0), (x0, z0 + 6.0), (16 - x0 - 0.8, z0 + 6.0)):
            els.append(B((px, y0 + 0.8, pz), (px + 0.8, y0 + 7.4, pz + 0.8), BLK))
        els += [B((x0 + 0.3, y0 + 0.8, z0 + 0.3), (16 - x0 - 0.3, y0 + 7.4, z0 + 6.5), "cata_horn", shade=False, faces=NS + WE),
                B((7.2, y0 + 0.8, z0 + 2.6), (8.8, y0 + 3.6, z0 + 4.2), WAX), *flame(8.0, y0 + 3.7, z0 + 3.4, 1.6, 2.2)]
        return els
    ring = [B((7.6, 10.0, 4.4), (8.4, 13.0, 5.0), IR), B((7.6, 10.0, 7.6), (8.4, 13.0, 8.2), IR), B((7.6, 12.6, 4.4), (8.4, 13.2, 8.2), IR)]
    lan0 = lantern(0, 3.4) + ring
    lan1 = lantern(3.0, 3.0) + [B((7.4, 13.8, 6.0), (8.6, 14.6, 16.0), BLK), B((6.6, 11.6, 15.0), (9.4, 15.8, 16.0), BLK),
                                B((7.6, 12.2, 6.0), (8.4, 13.8, 6.8), IR), B((7.6, 12.6, 9.6), (8.4, 14.0, 14.6), BLK, rot=("x", -45, (8, 13.2, 12)))]
    block("lantern", "Sexton's Lantern", [lan0, lan1], shape=(4.5, 0, 3, 11.5, 13, 13), light=13, collide=False)

    # ---- mourners' offerings: (0) three candles in their own drippings and a posy laid by them; (1) a bowl of bread,
    # a few coins, a clay lamp burning; (2) a wreath of dried flowers leaning on the wall, a candle before it
    off0 = [B((3.0, 0, 4.0), (11.0, 0.4, 11.0), WAX), *candle(5.0, 0.4, 7.0, 4.2), *candle(8.4, 0.4, 5.6, 2.8, 0.55), *candle(7.6, 0.4, 9.4, 1.8, 0.7),
            B((9.6, 0, 9.0), (14.4, 1.0, 11.2), "cata_flowers", rot=("y", 22.5, (12, 0.5, 10))), B((8.4, 0.2, 9.6), (10.0, 0.6, 10.4), "keep_rope")]
    off1 = [B((2.6, 0, 3.6), (8.6, 1.8, 9.6), "cata_clay"), B((3.2, 1.8, 4.2), (8.0, 2.0, 9.0), SOOT, faces=("up",)), B((3.8, 1.6, 4.8), (7.4, 3.4, 8.4), "food"),
            B((10.0, 0, 9.0), (11.4, 0.3, 10.4), "gold"), B((11.6, 0, 8.4), (12.8, 0.3, 9.6), "gold"), B((10.8, 0.3, 9.4), (12.0, 0.6, 10.6), "gold"),
            B((9.6, 0, 3.6), (13.4, 1.2, 6.6), "cata_clay"), B((8.6, 0.3, 4.6), (9.6, 0.9, 5.6), "cata_clay"), *flame(9.1, 0.9, 5.1, 1.4, 2.0),
            *candle(4.0, 0, 12.0, 2.6)]
    wreath = []
    import math
    for k in range(12):
        a = k * math.pi / 6
        wreath.append(B((8 + math.cos(a) * 4.6 - 1.4, 7 + math.sin(a) * 4.6 - 1.4, 13.6), (8 + math.cos(a) * 4.6 + 1.4, 7 + math.sin(a) * 4.6 + 1.4, 15.4),
                        "cata_flowers" if k % 3 else "cata_moss"))
    off2 = wreath + [B((7.0, 1.8, 13.8), (9.0, 3.0, 15.6), "keep_rope"), *candle(8.0, 0, 9.0, 3.4, 0.7), B((6.6, 0, 7.6), (9.4, 0.4, 10.4), WAX)]
    block("offering", "Mourners' Offering", [off0, off1, off2], shape=(2, 0, 3, 14, 7, 16), light=10, collide=False)

    # ---- the faded fresco on the rock chapel's plaster: a thin skin of paint on the wall, four parts make the picture
    def fresco(i):
        return [B((0, 0, 15.7), (16, 16, 16), "cata_fresco_%d" % i, faces=("north",), uv={"north": (0, 0, 16, 16)})]
    block("fresco", "Faded Fresco", [fresco(0), fresco(1), fresco(2), fresco(3)], shape=(0, 0, 15.5, 16, 16, 16), collide=False)

    # ---- the rock-cut altar (part 0 left, 1 right): a block of the living rock squared, its top a dressed slab, a worn
    # linen runner, the light's disc carved in the front; a candlestick on each, a little book on the left, a box of relics on the right
    def altar(right):
        els = [B((0, 0, 3.0), (16, 1.4, 16), GD), B((0, 1.4, 4.0), (16, 12.0, 15.6), G), B((0, 12.0, 3.2), (16, 13.4, 16), "cata_slab"),
               B((0, 13.4, 5.0), (16, 13.6, 13.0), "linen"), B((0, 9.4, 3.0), (16, 13.4, 3.2), "linen", faces=("north",))]
        if not right:
            els += [B((12.0, 3.6, 3.8), (16, 8.4, 4.0), GD), B((13.6, 2.6, 3.8), (16, 9.4, 4.0), GD), *candle(4.0, 13.6, 9.0, 3.6, 0.8),
                    B((3.0, 13.6, 7.8), (5.0, 14.2, 10.2), "gold"), B((8.0, 13.6, 7.0), (12.6, 14.6, 10.6), "leather"), B((8.2, 14.6, 7.2), (12.4, 14.8, 10.4), "parchment")]
        else:
            els += [B((0, 3.6, 3.8), (4.0, 8.4, 4.0), GD), B((0, 2.6, 3.8), (2.4, 9.4, 4.0), GD), B((0, 5.4, 3.7), (1.4, 6.6, 3.8), "gold"),
                    *candle(12.0, 13.6, 9.0, 3.6, 0.8), B((11.0, 13.6, 7.8), (13.0, 14.2, 10.2), "gold"),
                    B((3.0, 13.6, 7.0), (8.0, 16.6, 11.0), W), B((2.8, 16.6, 6.8), (8.2, 17.2, 11.2), "gold"), B((4.6, 15.0, 6.9), (6.4, 16.0, 7.0), "gold")]
        return els
    block("altar", "Rock-cut Altar", [altar(False), altar(True)], shape=(0, 0, 3, 16, 14, 16), light=11)

    # ---- the iron gate of a family crypt, standing open (0 the leaf swung in on its hinges between two posts, 1 the
    # head: a rail with spear points and a scroll, the family's ring in it)
    leaf = [B((0, 0, 7.2), (1.2, 16, 8.8), BLK), B((14.8, 0, 7.2), (16, 16, 8.8), BLK)]
    for y in (1.0, 7.4, 14.2):
        leaf.append(B((1.2, y, 7.4), (14.0, y + 0.9, 8.4), BLK, rot=("y", -45, (1.2, 8, 8))))
    for x in (2.6, 4.6, 6.6, 8.6, 10.6, 12.6):
        leaf.append(B((x, 0.6, 7.5), (x + 0.6, 15.6, 8.1), IR, rot=("y", -45, (1.2, 8, 8))))
    leaf += [B((1.2, 3.2, 7.2), (2.0, 4.8, 8.8), BLK), B((1.2, 11.2, 7.2), (2.0, 12.8, 8.8), BLK)]   # the hinge pins
    head = [B((0, 0, 7.2), (1.2, 10, 8.8), BLK), B((14.8, 0, 7.2), (16, 10, 8.8), BLK), B((0, 9.0, 7.2), (16, 10.2, 8.8), BLK), B((0, 2.0, 7.4), (16, 2.8, 8.6), BLK)]
    for x in (2.2, 4.4, 6.6, 9.4, 11.6, 13.8):
        head += [B((x - 0.3, 2.8, 7.7), (x + 0.3, 9.0, 8.3), IR), B((x - 0.6, 10.2, 7.6), (x + 0.6, 11.4, 8.4), IR), B((x - 0.25, 11.4, 7.75), (x + 0.25, 12.6, 8.25), IR)]
    head += [B((5.6, 3.6, 7.6), (10.4, 4.2, 8.4), "gold"), B((5.6, 7.4, 7.6), (10.4, 8.0, 8.4), "gold"), B((5.6, 4.2, 7.6), (6.2, 7.4, 8.4), "gold"),
             B((9.8, 4.2, 7.6), (10.4, 7.4, 8.4), "gold"), B((7.4, 5.2, 7.7), (8.6, 6.4, 8.3), "gold")]
    block("gate", "Crypt Gate (Open)", [leaf, head], shape=(0, 0, 7, 16, 16, 9), collide=False)

    # ---- the punt moored on still water, set in the cell over the water so its hull sinks into it (part 0 the bow, 1 the stern):
    # tarred planks, ribs, a thwart, a pole laid in it, a lantern hook, a painter rope to the ledge
    HULL = "cata_hull"
    bow = [B((4.0, -4.0, 3.6), (16, -2.6, 12.4), HULL), B((2.0, -3.4, 5.6), (4.0, -2.0, 10.4), HULL),
           B((4.0, -2.6, 2.6), (16, 3.0, 3.6), HULL), B((4.0, -2.6, 12.4), (16, 3.0, 13.4), HULL),
           B((0.6, -2.2, 6.0), (4.0, 3.4, 7.0), HULL, rot=("y", -22.5, (4, 0, 3))), B((0.6, -2.2, 9.0), (4.0, 3.4, 10.0), HULL, rot=("y", 22.5, (4, 0, 13))),
           B((0.0, -1.4, 7.0), (2.2, 3.8, 9.0), W), B((4.0, 3.0, 2.4), (16, 3.6, 3.8), W), B((4.0, 3.0, 12.2), (16, 3.6, 13.6), W),
           B((9.0, -2.6, 3.4), (10.0, 2.6, 12.6), W, faces=("up", "north", "south")), B((0.4, 3.0, 7.6), (1.2, 4.6, 8.4), IR),
           B((-6.0, 3.6, 7.8), (0.4, 4.2, 8.4), "keep_rope", rot=("z", -22.5, (0.4, 3.9, 8.1)))]
    stern = [B((0, -4.0, 3.6), (13.0, -2.6, 12.4), HULL), B((0, -2.6, 2.6), (13.0, 3.0, 3.6), HULL), B((0, -2.6, 12.4), (13.0, 3.0, 13.4), HULL),
             B((13.0, -3.6, 2.6), (14.2, 3.2, 13.4), HULL), B((0, 3.0, 2.4), (14.4, 3.6, 3.8), W), B((0, 3.0, 12.2), (14.4, 3.6, 13.6), W),
             B((5.0, 0.6, 3.6), (8.0, 1.4, 12.4), W), B((3.0, -2.6, 3.4), (4.0, 2.6, 12.6), W, faces=("up", "north", "south")),
             B((-12.0, -2.2, 6.6), (12.0, -1.4, 7.4), "pine"), B((10.6, -2.6, 9.0), (12.6, -1.2, 11.4), "cata_clay")]
    block("boat", "Catacomb Punt", [bow, stern], shape=(0, 0, 2.5, 16, 4, 13.5), collide=False)

    # ---- rubble where the rock came down: (0) a scatter of stones and a broken long bone, (1) a heap of tuff blocks,
    # (2) a heap with a split slab and a skull rolled out of it
    rub0 = [B((1.0, 0, 2.0), (4.6, 2.0, 5.2), G, rot=("y", 22.5, (3, 0, 3.6))), B((9.0, 0, 3.0), (11.6, 1.4, 5.4), GD), B((5.0, 0, 9.0), (8.6, 2.4, 12.2), G, rot=("y", -22.5, (7, 0, 10))),
            B((11.4, 0, 10.4), (14.2, 1.6, 13.0), G), B((2.6, 0, 12.4), (4.4, 0.9, 14.0), GD), B((7.0, 0, 5.6), (9.0, 0.7, 7.2), G), *long_x(6.0, 12.4, 0.0, 8.0, 0.5, OLD)]
    rub1 = [B((0.4, 0, 0.8), (9.0, 4.6, 8.0), G, rot=("y", 22.5, (4.6, 0, 4.4))), B((6.6, 0, 6.4), (15.6, 5.6, 15.6), GD), B((1.6, 0, 8.6), (7.6, 3.4, 14.6), G),
            B((9.6, 0, 1.0), (14.6, 2.6, 6.0), G, rot=("y", -22.5, (12, 0, 3.4))), B((4.0, 4.6, 4.0), (10.6, 8.6, 11.0), G, rot=("y", 22.5, (7, 4, 7.4))),
            B((8.6, 5.6, 9.0), (13.6, 8.0, 14.0), GD), B((5.0, 8.4, 6.0), (8.4, 10.2, 9.0), G), B((12.4, 0, 0.2), (14.4, 1.2, 2.2), GD)]
    rub2 = [B((0.6, 0, 6.0), (10.6, 4.0, 15.4), G), B((8.0, 0, 9.0), (15.6, 3.0, 15.6), GD), B((2.0, 4.0, 8.0), (8.0, 6.6, 14.0), G, rot=("y", 22.5, (5, 4, 11))),
            B((1.0, 2.0, 1.4), (12.0, 3.4, 7.4), "cata_slab", rot=("x", 22.5, (6, 2, 4.4))), B((10.0, 0, 1.4), (11.4, 0.6, 2.8), G)] + skull(12.6, 0, 2.6, 0.8, OLD)
    block("rubble", "Fallen Rubble", [rub0, rub1, rub2], shape=(0, 0, 0, 16, 6, 16), collide=False)
