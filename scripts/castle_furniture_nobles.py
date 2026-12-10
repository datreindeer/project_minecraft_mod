"""The noble quarter's own pieces (docs/capital-plan.md, "Noble quarter: bygget"): the four families' arms carved over
their gates and their banners, canopy beds hung in each family's colour, a harpsichord, a sedan chair, a little orange
tree in its tub for the orangeries, the conical caps of the corner turrets, clipped box hedges for the knot gardens, a
pergola, wrought-iron carriage gates and railings, dining chairs in the families' colours, and topiary planted in the
ground.

The families: Varne (crimson and gold, a stag), Ashcombe (green and silver, an oak), Morlaix (black and gold, a tower),
Sorel (violet and silver, a rose). Everything faces north (front to z = 0, its back against a wall at z = 16)."""
import math

from castle_furniture_arcane import _tex
from castle_furniture_hall import flat

# the families' fields and charges
FIELD = {"varne": (138, 24, 34), "ashcombe": (38, 92, 52), "morlaix": (30, 28, 34), "sorel": (94, 50, 128)}
CHARGE = {"varne": (214, 172, 66), "ashcombe": (212, 216, 222), "morlaix": (214, 172, 66), "sorel": (222, 222, 230)}
ORDER = ("varne", "ashcombe", "morlaix", "sorel")

# 12 x 12 charges, '#' the charge, drawn into the middle of a shield
MOTIF = {
    "varne": ["#....##....#", "#.#..##..#.#", ".##..##..##.", "..##....##..", "...######...", "....####....",
              "...######...", "..########..", "..##.##.##..", "..#..##..#..", "..#......#..", "............"],
    "ashcombe": ["....####....", "..########..", ".##########.", "############", "############", ".##########.",
                 "..########..", ".....##.....", ".....##.....", "....####....", "...##..##...", "............"],
    "morlaix": ["#.#.#..#.#.#", "############", ".##########.", ".####..####.", ".####..####.", ".##########.",
                ".##########.", ".####..####.", ".###....###.", ".###....###.", "############", "............"],
    "sorel": ["....#..#....", "..#.####.#..", ".##########.", "#####..#####", "####.##.####", "####.##.####",
              "#####..#####", ".##########.", "..#.####.#..", ".....##.....", "....#..#....", "...#....#..."],
}


def _shield(fam):
    """A 16 x 16 heater shield: the field, a thin gilt edge, the charge; transparent round it."""
    f, ch = FIELD[fam], CHARGE[fam]
    rows = MOTIF[fam]

    def px(x, y, r):
        half = 7.5 if y < 9 else 7.5 - (y - 8) * 0.95       # the shield's outline narrows to its point
        if abs(x - 7.5) > half or y > 15:
            return None
        if abs(x - 7.5) > half - 1 or y == 0 or y == 15:
            return (196, 150, 58)
        if 2 <= x <= 13 and 1 <= y <= 12 and rows[y - 1][x - 2] == "#":
            return ch
        return f
    return _tex(px, 4100 + ORDER.index(fam), 3)


def _cloth(base, seed, stripe=None):
    def px(x, y, r):
        c = base
        if (x + y * 2) % 7 == 0:
            c = tuple(max(0, v - 18) for v in base)
        elif (x * 3 + y) % 9 == 0:
            c = tuple(min(255, v + 14) for v in base)
        if stripe and y in (1, 14):
            c = stripe
        return c
    return _tex(px, seed, 3)


def _textures():
    t = {}
    for fam in ORDER:
        t[f"nobles_shield_{fam}"] = _shield(fam)
        t[f"nobles_cloth_{fam}"] = _cloth(FIELD[fam], 4110 + ORDER.index(fam))
        t[f"nobles_hem_{fam}"] = _cloth(FIELD[fam], 4120 + ORDER.index(fam), CHARGE[fam])
    t["nobles_slate"] = _tex(lambda x, y, r: (60, 66, 66) if y % 4 == 3 else (92, 100, 98) if (x + (y // 4) * 3) % 6 else (76, 84, 84), 4131, 4)
    t["nobles_copper"] = _tex(lambda x, y, r: (96, 156, 132) if (x * 5 + y * 3) % 11 < 3 else (70, 128, 108) if y % 4 == 3 else (110, 172, 146), 4132, 5)
    t["nobles_box"] = _tex(lambda x, y, r: (40, 78, 34) if (x * 7 + y * 5) % 9 < 2 else (58, 104, 44) if (x + y) % 3 else (78, 128, 56), 4133, 6)
    t["nobles_orange"] = _tex(lambda x, y, r: (232, 128, 30) if (x + y) % 5 else (250, 176, 70), 4134, 6)
    t["nobles_keys"] = _tex(lambda x, y, r: (232, 226, 210) if x % 3 else (30, 26, 28), 4135, 2)
    t["nobles_vine"] = _tex(lambda x, y, r: None if (x * 5 + y * 3) % 7 == 0 else (64, 118, 46) if (x + y) % 4 else (150, 70, 120) if (x * y) % 13 == 1 else (86, 140, 58), 4136, 6)
    t["nobles_lacquer"] = _tex(lambda x, y, r: (58, 30, 26) if (x + y * 3) % 11 else (84, 46, 38), 4137, 2)
    return t


def register(F):
    F.mats.update(_textures())
    OAK, W, IR, BLK, GOLD = "oak", "walnut", "garden_iron", "black_steel", "gold"
    ST, ASH, LEAF, SOIL, MARB = "garden_stone", "garden_ashlar", "nobles_box", "garden_soil", "marble"
    B = F.box

    def block(bid, name, parts, **kw):
        F.block("castle_nobles_" + bid, name, [flat(p) for p in parts], **kw)

    # ---- the arms over a gate or a chimneypiece: a carved cartouche of pale stone, scrolled at its corners, the shield
    # painted in the family's tinctures in the middle, a helm and crest over it, mantling either side
    def arms(fam):
        sh = f"nobles_shield_{fam}"
        return [B((1.5, 1.0, 14.6), (14.5, 15.0, 16), ASH),                                     # the cartouche's slab
                B((0.6, 2.0, 14.2), (2.4, 13.0, 16), ST), B((13.6, 2.0, 14.2), (15.4, 13.0, 16), ST),   # its scrolled sides
                B((0.4, 12.0, 14.0), (2.8, 14.6, 16), ST), B((13.2, 12.0, 14.0), (15.6, 14.6, 16), ST),
                B((0.4, 0.6, 14.0), (2.8, 3.0, 16), ST), B((13.2, 0.6, 14.0), (15.6, 3.0, 16), ST),
                B((3.5, 1.5, 13.8), (12.5, 11.5, 14.6), sh, faces=("north",), uv={"north": (0, 0, 16, 16)}),                     # the shield
                B((3.5, 1.5, 13.8), (12.5, 11.5, 14.6), ST, faces=("east", "west", "up", "down")),
                B((6.0, 11.5, 13.6), (10.0, 14.2, 14.8), "steel"), B((7.4, 14.2, 13.8), (8.6, 15.6, 14.6), GOLD),   # the helm, its crest
                B((2.6, 6.0, 13.8), (3.6, 12.6, 14.6), f"nobles_cloth_{fam}"), B((12.4, 6.0, 13.8), (13.4, 12.6, 14.6), f"nobles_cloth_{fam}"),
                B((2.4, 3.0, 13.9), (3.4, 6.0, 14.6), GOLD), B((12.6, 3.0, 13.9), (13.6, 6.0, 14.6), GOLD)]
    block("arms", "Noble Arms", [arms(f) for f in ORDER], shape=(0.5, 0.5, 13.5, 15.5, 15.5, 16), collide=False)

    # ---- a family's banner hung from an iron bracket on the wall: the cloth falls a cell and a half, hemmed in the
    # charge's tincture, swallow-tailed, the arms sewn on it, the bar's gilt knobs
    def banner(fam):
        cl, hem = f"nobles_cloth_{fam}", f"nobles_hem_{fam}"
        return [B((1.0, 14.0, 12.0), (15.0, 15.0, 13.0), BLK), B((0.4, 13.6, 11.6), (1.4, 15.4, 13.4), GOLD), B((14.6, 13.6, 11.6), (15.6, 15.4, 13.4), GOLD),
                B((7.4, 13.0, 12.4), (8.6, 16.0, 16.0), BLK),                                    # the bracket into the wall
                B((2.0, -8.0, 12.2), (14.0, 14.0, 12.8), cl),
                B((2.0, -12.0, 12.2), (7.0, -8.0, 12.8), cl), B((9.0, -12.0, 12.2), (14.0, -8.0, 12.8), cl),   # the swallow tail
                B((2.0, -12.0, 12.1), (2.8, 14.0, 12.9), hem), B((13.2, -12.0, 12.1), (14.0, 14.0, 12.9), hem),
                B((4.0, -2.0, 12.0), (12.0, 8.0, 12.2), f"nobles_shield_{fam}", faces=("north",), uv={"north": (0, 0, 16, 16)})]
    block("banner", "Noble Banner", [banner(f) for f in ORDER], shape=(1, 0, 11, 15, 16, 16), collide=False)

    # ---- a canopy bed, two cells long: (head) the carved headboard, the posts up to the tester, the curtains drawn back to
    # the posts, the bolster and pillows; (foot) the coverlet in the family's colour, the foot posts, the tester's valance
    def bed(fam, head):
        cl, hem = f"nobles_cloth_{fam}", f"nobles_hem_{fam}"
        els = [B((1.0, 3.0, 0.0), (15.0, 6.0, 16.0), W),                                       # the frame
               B((1.4, 6.0, 0.0), (14.6, 8.4, 16.0), "linen"),                                  # the mattress
               B((0.6, 0.0, 0.0 if not head else 14.0), (15.4, 3.0, 2.0 if not head else 16.0), W)]
        if head:
            els += [B((1.0, 6.0, 14.0), (15.0, 20.0, 16.0), W), B((2.0, 8.0, 13.6), (14.0, 18.0, 14.0), cl),   # the headboard and its panel
                    B((6.0, 16.0, 13.4), (10.0, 20.0, 14.0), f"nobles_shield_{fam}", faces=("north",), uv={"north": (0, 0, 16, 16)}),
                    B((1.6, 8.4, 9.0), (14.4, 10.4, 13.6), "linen"), B((2.6, 10.4, 10.0), (7.6, 11.8, 13.4), "linen"), B((8.4, 10.4, 10.0), (13.4, 11.8, 13.4), "linen"),
                    B((1.4, 8.4, 0.0), (14.6, 9.2, 8.6), cl)]                                  # the coverlet turned back
            posts = [(0.0, 14.0), (14.0, 14.0)]
        else:
            els += [B((1.2, 8.4, 0.0), (14.8, 9.6, 16.0), cl), B((1.0, 3.0, 0.0), (1.4, 9.4, 16.0), hem), B((14.6, 3.0, 0.0), (15.0, 9.4, 16.0), hem),
                    B((1.0, 3.0, 0.0), (15.0, 9.4, 0.4), hem), B((0.0, 6.0, 0.4), (16.0, 8.0, 1.6), W)]
            posts = [(0.0, 0.0), (14.0, 0.0)]
        for px_, pz in posts:
            els += [B((px_, 0.0, pz), (px_ + 2.0, 30.0, pz + 2.0), W), B((px_ + 0.4, 30.0, pz + 0.4), (px_ + 1.6, 31.4, pz + 1.6), GOLD)]
        els += [B((0.0, 28.0, 0.0), (16.0, 29.0, 16.0), cl, faces=("down", "up")),                # the tester
                B((0.0, 25.0, 0.0 if not head else 15.6), (16.0, 29.0, 0.4 if not head else 16.0), hem),
                B((-0.2, 25.0, 0.0), (0.2, 29.0, 16.0), hem), B((15.8, 25.0, 0.0), (16.2, 29.0, 16.0), hem)]
        for x0 in (0.2, 13.0):                                                                  # the curtains gathered at the posts
            z0 = 12.4 if head else 1.6
            els += [B((x0, 8.0, z0), (x0 + 2.8, 25.0, z0 + 2.0), cl), B((x0 - 0.1, 14.0, z0 - 0.1), (x0 + 2.9, 15.0, z0 + 2.1), GOLD)]
        return els
    block("canopy_bed", "Canopy Bed", [bed("varne", True), bed("varne", False), bed("ashcombe", True), bed("ashcombe", False)], shape=(0, 0, 0, 16, 9.6, 16))
    block("canopy_bed_b", "Canopy Bed", [bed("morlaix", True), bed("morlaix", False), bed("sorel", True), bed("sorel", False)], shape=(0, 0, 0, 16, 9.6, 16))

    # ---- a harpsichord, two cells long looking north (the player sits on the north side): (0) the keyboard end, the
    # two manuals of ivory keys in their well, the lid propped open over the case, the music desk; (1) the case's tail
    # tapering to the bent side, on turned legs, the lid's painted inside
    case, lid = "nobles_lacquer", "nobles_cloth_varne"
    hk = [B((1.0, 9.0, 2.0), (15.0, 13.0, 16.0), case), B((1.4, 13.0, 4.0), (14.6, 13.4, 16.0), "gold", faces=("up",)),
          B((2.0, 11.0, 0.6), (14.0, 12.0, 2.6), "nobles_keys"), B((2.0, 12.0, 1.6), (14.0, 12.8, 3.4), "nobles_keys"),   # two manuals
          B((1.0, 9.0, 0.4), (2.0, 13.4, 3.0), case), B((14.0, 9.0, 0.4), (15.0, 13.4, 3.0), case),
          B((3.0, 13.0, 5.0), (13.0, 17.0, 5.6), W, rot=("x", -22.5, (8, 13, 5.3))),                         # the music desk
          B((5.0, 14.4, 4.6), (11.0, 16.4, 5.0), "parchment", rot=("x", -22.5, (8, 13, 5.3))),
          B((1.2, 13.0, 15.0), (1.8, 21.0, 15.6), W),                                                         # the lid's prop
          *[B((x, 0.0, z), (x + 1.6, 9.0, z + 1.6), W) for x, z in ((1.6, 2.4), (12.8, 2.4))]]
    tail = [B((1.0, 9.0, 0.0), (15.0, 13.0, 6.0), case), B((1.0, 9.0, 6.0), (12.0, 13.0, 11.0), case), B((1.0, 9.0, 11.0), (8.0, 13.0, 15.0), case),
            B((1.4, 13.0, 0.0), (14.6, 13.4, 6.0), "gold", faces=("up",)),
            B((1.0, 13.0, -10.0), (2.0, 20.0, 12.0), lid, rot=("z", -22.5, (1, 13, 0))),                       # the lid, open
            *[B((x, 0.0, z), (x + 1.6, 9.0, z + 1.6), W) for x, z in ((1.6, 12.0), (10.0, 8.0))]]
    block("harpsichord", "Harpsichord", [hk, tail], shape=(1, 0, 0, 15, 13.4, 16))

    # ---- a sedan chair set down on the square: the box of black lacquer lined in gilt, its domed roof, the door with a
    # glazed window and the Varne arms, the poles out front and back resting on the stones
    sedan = [B((3.0, 2.0, 3.0), (13.0, 22.0, 13.0), "nobles_lacquer"), B((2.6, 22.0, 2.6), (13.4, 23.4, 13.4), GOLD),
             B((3.4, 23.4, 3.4), (12.6, 25.4, 12.6), BLK), B((5.0, 25.4, 5.0), (11.0, 26.6, 11.0), BLK), B((7.4, 26.6, 7.4), (8.6, 28.0, 8.6), GOLD),
             B((4.0, 13.0, 2.6), (12.0, 20.0, 3.0), "street_glass"), B((4.0, 4.0, 2.6), (12.0, 12.0, 3.0), "nobles_cloth_varne"),
             B((6.0, 6.0, 2.4), (10.0, 10.0, 2.6), "nobles_shield_varne", faces=("north",), uv={"north": (0, 0, 16, 16)}),
             B((2.6, 2.0, 2.6), (3.0, 22.0, 13.4), GOLD), B((13.0, 2.0, 2.6), (13.4, 22.0, 13.4), GOLD),
             B((2.8, 13.0, 5.0), (3.2, 19.0, 11.0), "street_glass"), B((12.8, 13.0, 5.0), (13.2, 19.0, 11.0), "street_glass"),
             *[B((x, 7.0, -12.0), (x + 1.2, 8.2, 28.0), W) for x in (1.4, 13.4)],                             # the poles
             *[B((x, 0.0, z), (x + 1.6, 7.0, z + 1.6), W) for x in (1.2, 13.2) for z in (-11.0, 25.4)]]        # set down on trestles
    block("sedan_chair", "Sedan Chair", [sedan], shape=(1, 0, 2, 15, 16, 14))

    # ---- an orange tree in a white tub on feet, iron bands round it; a clipped standard with oranges in the leaves
    tub = [B((3.0, 0.0, 3.0), (13.0, 1.0, 13.0), ST), B((3.4, 1.0, 3.4), (12.6, 9.0, 12.6), "marble"),
           B((3.2, 2.0, 3.2), (12.8, 2.8, 12.8), IR), B((3.2, 7.4, 3.2), (12.8, 8.2, 12.8), IR),
           *[B((x, 9.0, z), (x + 1.4, 10.0, z + 1.4), GOLD) for x in (3.2, 11.4) for z in (3.2, 11.4)],
           B((4.0, 8.4, 4.0), (12.0, 9.0, 12.0), SOIL), B((7.2, 9.0, 7.2), (8.8, 18.0, 8.8), "oak"),
           B((3.0, 17.0, 3.0), (13.0, 27.0, 13.0), "garden_leaf"), B((4.0, 16.0, 4.0), (12.0, 28.4, 12.0), "garden_leaf"),
           B((2.4, 19.0, 4.6), (13.6, 25.0, 11.4), "garden_leaf")]
    for x, y, z in ((2.2, 21, 6), (12.8, 19, 8), (6, 24, 2.4), (9, 18, 12.8), (5, 27.6, 7), (10.6, 23, 2.6), (3, 18, 10), (13, 24, 5)):
        tub.append(B((x, y, z), (x + 1.4, y + 1.4, z + 1.4), "nobles_orange"))
    block("orange_tub", "Orange Tree in a Tub", [tub], shape=(3, 0, 3, 13, 16, 13))

    # ---- the conical cap of a corner turret three cells across, centred on the turret's middle cell: (0/2) the lower
    # cone, flaring at its foot over the cornice, (1/3) the upper cone and its gilt finial; slate or copper. Octagonal,
    # each course a square and a square turned an eighth
    def cone(mat, tier):
        els = []
        for y in range(0, 16, 2):
            Y = tier * 16 + y
            r = 23.6 * (1 - Y / 46.0) ** 1.12
            if r < 0.8:
                break
            els.append(B((8 - r, y, 8 - r), (8 + r, y + 2, 8 + r), mat))
            els.append(B((8 - r * 0.98, y, 8 - r * 0.98), (8 + r * 0.98, y + 2, 8 + r * 0.98), mat, rot=("y", 45, (8, y, 8))))
        if tier == 0:
            els.append(B((-16, 0, -16), (32, 0.6, 32), mat, faces=("down",)))
        if tier == 2:
            els += [B((7.3, 12, 7.3), (8.7, 22, 8.7), BLK), B((6.6, 16, 6.6), (9.4, 18.4, 9.4), GOLD), B((7.6, 22, 7.6), (8.4, 27, 8.4), GOLD),
                    B((5.0, 24.0, 7.7), (11.0, 24.6, 8.3), GOLD)]
        return els
    block("cone", "Turret Cap", [cone("nobles_slate", t) for t in range(3)], shape=(0, 0, 0, 16, 16, 16))
    block("cone_b", "Copper Turret Cap", [cone("nobles_copper", t) for t in range(3)], shape=(0, 0, 0, 16, 16, 16))

    # ---- clipped box for the knot gardens: (0) a straight run east-west, (1) a corner turning south, (2) a tee, (3) a
    # run's end with a clipped ball on it
    def hedge(kind):
        h, lo, hi = 8.0, 4.5, 11.5
        if kind == 0:
            els = [B((0, 0, lo), (16, h, hi), LEAF)]
        elif kind == 1:
            els = [B((lo, 0, lo), (16, h, hi), LEAF), B((lo, 0, hi), (hi, h, 16), LEAF)]
        elif kind == 2:
            els = [B((0, 0, lo), (16, h, hi), LEAF), B((lo, 0, hi), (hi, h, 16), LEAF)]
        else:
            els = [B((8, 0, lo), (16, h, hi), LEAF), B((3.5, 0, 3.5), (12.5, 10.0, 12.5), LEAF), B((4.5, 10.0, 4.5), (11.5, 12.6, 11.5), LEAF)]
        return els + [B((0, -0.01, 3.5), (16, 0.2, 12.5), SOIL, faces=("up",))] if kind == 0 else els
    block("hedge", "Clipped Box Hedge", [hedge(k) for k in range(4)], shape=(0, 0, 3.5, 16, 8, 12.5))

    # ---- a pergola: (0) a dressed stone pier with a vine climbing it, its cap; (1) the timber over it, beams east-west
    # and rafters north-south with the vine hung through them
    post = [B((5.0, 0.0, 5.0), (11.0, 1.4, 11.0), ASH), B((5.6, 1.4, 5.6), (10.4, 14.4, 10.4), ST), B((5.0, 14.4, 5.0), (11.0, 16.0, 11.0), ASH),
            B((5.2, 0.0, 4.8), (10.8, 12.0, 5.6), "nobles_vine"), B((10.4, 3.0, 5.2), (11.2, 15.0, 10.8), "nobles_vine")]
    beams = [B((0.0, 0.0, 5.0), (16.0, 3.0, 7.0), OAK), B((0.0, 0.0, 9.0), (16.0, 3.0, 11.0), OAK),
             *[B((x, 3.0, -2.0), (x + 1.6, 5.0, 18.0), OAK) for x in (1.0, 7.2, 13.4)],
             B((0.0, 2.6, 0.0), (16.0, 5.4, 16.0), "nobles_vine", faces=("up", "down")),
             B((2.0, -5.0, 6.8), (3.0, 0.0, 7.2), "nobles_vine"), B((12.0, -3.0, 9.0), (13.0, 0.0, 9.4), "nobles_vine")]
    block("pergola", "Pergola", [post, beams], shape=(5, 0, 5, 11, 16, 11))

    # ---- a wrought-iron carriage gate's leaf, two cells high (lower, upper; left leaf, right leaf): a frame of flat
    # bar, uprights every three pixels, a dog bar of short spikes, scrolls in the upper rail, gilt spear heads
    def leaf(right, upper):
        els = []
        x0, x1 = 0.0, 16.0
        if not upper:
            els += [B((x0, 0.6, 7.2), (x1, 2.0, 8.8), IR), B((x0, 8.0, 7.2), (x1, 9.4, 8.8), IR),
                    B((15.0 if right else 0.0, 0.0, 6.8), (16.0 if right else 1.0, 16.0, 9.2), IR)]       # the hanging stile
            els += [B((x, 0.6, 7.6), (x + 0.8, 16.0, 8.4), IR) for x in range(1, 16, 3)]
            els += [B((x + 1.4, 2.0, 7.7), (x + 2.0, 5.0, 8.3), IR) for x in range(1, 15, 3)]
        else:
            els += [B((15.0 if right else 0.0, 0.0, 6.8), (16.0 if right else 1.0, 10.0, 9.2), IR), B((x0, 8.6, 7.2), (x1, 10.0, 8.8), IR)]
            els += [B((x, 0.0, 7.6), (x + 0.8, 12.0, 8.4), IR) for x in range(1, 16, 3)]
            els += [B((x - 0.2, 12.0, 7.4), (x + 1.0, 14.0, 8.6), GOLD) for x in range(1, 16, 3)]
            for cx in (4.0, 11.0):                                                               # the scrolls under the top rail
                els += [B((cx - 2.6, 3.0, 7.6), (cx + 2.6, 3.8, 8.4), IR), B((cx - 2.6, 3.0, 7.6), (cx - 1.8, 7.0, 8.4), IR),
                        B((cx + 1.8, 3.0, 7.6), (cx + 2.6, 7.0, 8.4), IR), B((cx - 0.8, 4.8, 7.5), (cx + 0.8, 6.4, 8.5), GOLD)]
        return els
    block("gate", "Wrought Iron Carriage Gate", [leaf(False, False), leaf(False, True), leaf(True, False), leaf(True, True)], shape=(0, 0, 6.8, 16, 16, 9.2), collide=False)

    # ---- a wrought-iron railing on a wall top or a balcony's edge, east-west: (0) the run, (1) the run with a square
    # standard topped by an urn finial
    def rail(post_):
        els = [B((0, 0.0, 7.2), (16, 1.4, 8.8), IR), B((0, 12.6, 7.0), (16, 14.0, 9.0), IR)]
        els += [B((x, 1.4, 7.6), (x + 0.8, 12.6, 8.4), IR) for x in (1.2, 4.4, 7.6, 10.8, 14.0)]
        els += [B((x - 0.6, 5.4, 7.6), (x + 1.4, 7.4, 8.4), IR) for x in (2.8, 9.2)]
        if post_:
            els += [B((6.4, 0.0, 6.4), (9.6, 15.0, 9.6), IR), B((6.0, 15.0, 6.0), (10.0, 16.0, 10.0), IR), B((6.8, 16.0, 6.8), (9.2, 18.4, 9.2), GOLD)]
        return els
    block("railing", "Wrought Iron Railing", [rail(False), rail(True)], shape=(0, 0, 6.8, 16, 16, 9.2))

    # ---- a dining chair in a family's colour: carved walnut, a stuffed seat and back, gilt finials
    def chair(fam):
        cl = f"nobles_cloth_{fam}"
        return [B((3, 0, 3), (4.6, 8, 4.6), W), B((11.4, 0, 3), (13, 8, 4.6), W), B((3, 0, 11.4), (4.6, 8, 13), W), B((11.4, 0, 11.4), (13, 8, 13), W),
                B((2.6, 8, 2.6), (13.4, 9.4, 13.4), W), B((3.2, 9.4, 3.2), (12.8, 10.8, 12.0), cl),
                B((3, 9.4, 12), (4.8, 24, 13.8), W), B((11.2, 9.4, 12), (13, 24, 13.8), W), B((4.8, 12, 12.4), (11.2, 22, 13.4), cl),
                B((4.4, 22, 12), (11.6, 24.4, 13.8), W), B((7, 24.4, 12.4), (9, 26, 13.4), GOLD),
                B((3.3, 24, 12.3), (4.5, 25.2, 13.5), GOLD), B((11.5, 24, 12.3), (12.7, 25.2, 13.5), GOLD)]
    block("chair", "Noble Dining Chair", [chair(f) for f in ORDER], shape=(2.6, 0, 2.6, 13.4, 10.8, 13.4))

    # ---- topiary clipped in the ground: (0) a cone, (1) a ball on a clean stem, (2) three tiers, (3) a spiral
    def topiary(kind):
        els = [B((5.0, 0.0, 5.0), (11.0, 0.4, 11.0), SOIL)]
        if kind == 0:
            for i, (y, r) in enumerate(((0.4, 6.0), (6, 5.0), (12, 4.0), (18, 3.0), (24, 1.8))):
                els.append(B((8 - r, y, 8 - r), (8 + r, y + 6.2, 8 + r), LEAF))
        elif kind == 1:
            els += [B((7.2, 0.4, 7.2), (8.8, 16.0, 8.8), "oak"), B((3.0, 16.0, 3.0), (13.0, 26.0, 13.0), LEAF), B((4.2, 14.8, 4.2), (11.8, 27.2, 11.8), LEAF),
                    B((2.0, 17.4, 4.4), (14.0, 24.6, 11.6), LEAF), B((4.4, 17.4, 2.0), (11.6, 24.6, 14.0), LEAF)]
        elif kind == 2:
            els += [B((7.2, 0.4, 7.2), (8.8, 28.0, 8.8), "oak"), B((2.5, 1.0, 2.5), (13.5, 8.0, 13.5), LEAF), B((4.0, 11.0, 4.0), (12.0, 17.0, 12.0), LEAF),
                    B((5.5, 20.0, 5.5), (10.5, 25.0, 10.5), LEAF), B((6.6, 25.0, 6.6), (9.4, 28.0, 9.4), LEAF)]
        else:
            els.append(B((6.4, 0.4, 6.4), (9.6, 30.0, 9.6), LEAF))
            for i in range(10):
                a = i * 0.9
                r = 5.4 - i * 0.42
                cx, cz = 8 + math.cos(a) * r * 0.55, 8 + math.sin(a) * r * 0.55
                y = 1.0 + i * 2.8
                els.append(B((cx - r * 0.5, y, cz - r * 0.5), (cx + r * 0.5, y + 2.6, cz + r * 0.5), LEAF))
        return els
    block("topiary", "Clipped Topiary", [topiary(k) for k in range(4)], shape=(4, 0, 4, 12, 16, 12))

    # ---- a tall slim gate pier of dressed stone, three cells: (0) the moulded base and the shaft, (1) the shaft with a
    # sunk panel, (2) the capital, a cornice and a ball finial on a neck
    def pier(k):
        if k == 0:
            return [B((3.0, 0.0, 3.0), (13.0, 3.0, 13.0), ASH), B((3.6, 3.0, 3.6), (12.4, 4.0, 12.4), ST), B((4.4, 4.0, 4.4), (11.6, 16.0, 11.6), ASH)]
        if k == 1:
            return [B((4.4, 0.0, 4.4), (11.6, 16.0, 11.6), ASH),
                    B((5.4, 2.0, 4.0), (10.6, 14.0, 4.4), ST), B((5.4, 2.0, 11.6), (10.6, 14.0, 12.0), ST),
                    B((4.0, 2.0, 5.4), (4.4, 14.0, 10.6), ST), B((11.6, 2.0, 5.4), (12.0, 14.0, 10.6), ST)]
        return [B((4.4, 0.0, 4.4), (11.6, 3.0, 11.6), ASH), B((3.4, 3.0, 3.4), (12.6, 5.0, 12.6), ST), B((2.8, 5.0, 2.8), (13.2, 6.4, 13.2), ASH),
                B((6.4, 6.4, 6.4), (9.6, 8.0, 9.6), ST), B((5.0, 8.0, 5.0), (11.0, 14.0, 11.0), ASH), B((7.2, 14.0, 7.2), (8.8, 15.6, 8.8), ST)]
    block("gate_pier", "Gate Pier", [pier(k) for k in range(3)], shape=(3, 0, 3, 13, 16, 13))

    # ---- the wrought-iron overthrow over a carriage gate, a cell high on the gate's three cells, east-west: (overthrow 0) the left
    # end scrolled down onto its pier, (1) the right end, (overthrow_arms 0..3) the middle, an arched top rail with C-scrolls and the
    # family's shield in a gilt wreath under a crest
    def overthrow(part):
        els = [B((0, 0.0, 7.2), (16, 1.2, 8.8), IR)]
        if part < 2:
            right = part == 1
            lo, hi = (0.0, 9.0) if not right else (7.0, 16.0)
            els += [B((lo, 1.2, 7.4), (hi, 2.2, 8.6), IR)]
            for i, x in enumerate((1.0, 4.0, 7.0, 10.0, 13.0)):
                h = 4.0 + (i if right else 4 - i) * 2.0
                els.append(B((x, 1.2, 7.6), (x + 0.8, 1.2 + h, 8.4), IR))
                els.append(B((x - 0.2, 1.2 + h, 7.4), (x + 1.0, 2.4 + h, 8.6), GOLD))
            cx = 3.0 if right else 13.0
            els += [B((cx - 2.4, 3.0, 7.6), (cx + 2.4, 3.8, 8.4), IR), B((cx - 2.4, 3.0, 7.6), (cx - 1.6, 7.0, 8.4), IR), B((cx + 1.6, 3.0, 7.6), (cx + 2.4, 7.0, 8.4), IR)]
        else:
            fam = ORDER[part - 2]
            els += [B((x, 1.2, 7.6), (x + 0.8, 4.0, 8.4), IR) for x in (1.0, 13.8)]
            els += [B((0.0, 4.0, 7.4), (4.0, 5.0, 8.6), IR), B((12.0, 4.0, 7.4), (16.0, 5.0, 8.6), IR)]
            els += [B((2.0, 5.0, 7.6), (3.0, 9.0, 8.4), IR), B((13.0, 5.0, 7.6), (14.0, 9.0, 8.4), IR), B((3.0, 9.0, 7.6), (13.0, 10.0, 8.4), IR)]
            els += [B((3.5, 2.0, 7.3), (12.5, 12.0, 8.0), f"nobles_shield_{fam}", faces=("north", "south"), uv={"north": (0, 0, 16, 16), "south": (0, 0, 16, 16)}),
                    B((3.0, 1.6, 7.4), (13.0, 2.2, 8.6), GOLD), B((2.6, 2.0, 7.4), (3.4, 11.0, 8.6), GOLD), B((12.6, 2.0, 7.4), (13.4, 11.0, 8.6), GOLD),
                    B((6.4, 12.0, 7.4), (9.6, 14.0, 8.6), GOLD), B((7.4, 14.0, 7.6), (8.6, 16.0, 8.4), GOLD)]
        return els
    block("overthrow", "Gate Overthrow", [overthrow(0), overthrow(1)], shape=(0, 0, 6.8, 16, 16, 9.2), collide=False)
    block("overthrow_arms", "Gate Overthrow with Arms", [overthrow(p) for p in range(2, 6)], shape=(0, 0, 6.8, 16, 16, 9.2), collide=False)
