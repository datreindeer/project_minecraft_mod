"""The city gaol's own pieces (docs/capital-plan.md, "Prison: bygget"): the great gate's iron-studded leaf standing open
against the passage wall (three cells high), straw strewn on a cell floor, the slop bucket, chains on a dungeon wall, the
gaoler's ledger desk, the caged rushlight on a cell wall, the oubliette's grate in the floor, and a prisoner's tally
scratched on the wall.

Everything faces north (front to z = 0, its back against a wall at z = 16)."""
from castle_furniture_arcane import _tex
from castle_furniture_hall import flat

NS, WE, UD = ("north", "south"), ("west", "east"), ("up", "down")


def _studded(x, y, r):
    """Oak boards on end, dark with age and grime, the joints black."""
    if x % 4 == 3:
        return (44, 30, 20)
    base = (82, 58, 36) if (x // 4) % 2 else (90, 64, 40)
    return tuple(v - 10 for v in base) if r.random() < 0.18 else base


def _textures():
    return {"prison_boards": _tex(_studded, 2201, 3),
            "prison_old_straw": _tex(lambda x, y, r: (150, 128, 72) if (x * 2 + y * 5) % 7 > 1 else (118, 98, 56) if (x + y) % 3 else (176, 154, 92), 2205, 6),
            "prison_slops": _tex(lambda x, y, r: (78, 70, 44) if (x * 3 + y) % 7 else (96, 86, 52), 2203, 4),
            "prison_tallow": _tex(lambda x, y, r: (226, 214, 176) if (x + y) % 6 else (204, 190, 150), 2204, 3)}


def register(F):
    F.mats.update(_textures())
    OAK, W, IR, BLK, STEEL, STRAW, PARCH = "oak", "walnut", "iron", "black_steel", "steel", "straw", "parchment"
    BOARDS, ROPE, RUST = "prison_boards", "keep_rope", "keep_rust"
    B = F.box

    def block(bid, name, parts, **kw):
        F.block("castle_prison_" + bid, name, [flat(p) for p in parts], **kw)

    def links(x, y0, y1, z, mat=IR, w=0.6):
        """Links hanging from y1 down to y0, every other one turned."""
        out, y, k = [], y1, 0
        while y - 1.4 >= y0 - 0.01:
            a, b = (w, w * 0.32) if k % 2 else (w * 0.32, w)
            out.append(B((x - a, y - 1.4, z - b), (x + a, y, z + b), mat))
            y -= 1.15
            k += 1
        return out

    # ---- the gate's leaf swung open flat against the passage wall: oak boards on end behind a grid of iron straps and
    # studs, a heavy ring handle and a lock plate in the middle cell, the great strap hinges at the wall end, a wicket's
    # outline in the foot; three cells high (part 0 the foot, 1 the middle, 2 the head under the arch)
    def leaf(part):
        els = [B((0, 0, 13), (16, 16, 15.2), BOARDS, faces=("north", "west", "east") + UD), B((0, 0, 15.2), (16, 16, 16), W, faces=("south",))]
        for y in (2.5, 13.5):                                                        # straps across
            els.append(B((0, y, 12.6), (16, y + 1.2, 13), BLK))
        for x in (0.2, 15.0):                                                        # the stiles bound in iron
            els.append(B((x, 0, 12.7), (x + 0.8, 16, 13), BLK))
        for y in (5.0, 8.0, 11.0):
            for x in (2.5, 5.5, 8.5, 11.5):
                els.append(B((x, y, 12.3), (x + 0.9, y + 0.9, 13), STEEL))            # the studs, a grid of them
        if part == 0:
            els += [B((2.6, 0.6, 12.8), (13.4, 1.2, 13), BLK), B((2.6, 1.2, 12.8), (3.2, 15.4, 13), BLK), B((12.8, 1.2, 12.8), (13.4, 15.4, 13), BLK),   # the wicket's frame
                    B((0, 0, 12.4), (16, 0.6, 13), RUST)]
        if part == 1:
            els += [B((6.0, 5.0, 12.2), (10.0, 10.0, 12.7), BLK), B((7.4, 6.4, 12.0), (8.6, 7.8, 12.2), "soot"),     # the lock plate and keyhole
                    B((11.8, 8.4, 11.4), (12.6, 9.2, 12.4), IR), B((11.2, 4.0, 11.6), (13.2, 4.8, 12.2), IR),       # the ring handle on its staple
                    B((11.0, 4.8, 11.6), (11.8, 8.4, 12.2), IR), B((12.6, 4.8, 11.6), (13.4, 8.4, 12.2), IR)]
        if part in (0, 2):                                                           # the strap hinges, out from the wall end
            y = 7.0 if part == 0 else 8.0
            els += [B((0, y, 12.4), (10, y + 1.8, 13), BLK), B((9.2, y - 0.4, 12.3), (10.8, y + 2.2, 13), BLK), B((-0.6, y - 0.6, 12.4), (0.8, y + 2.4, 16), IR)]
        if part == 2:
            els += [B((0, 14.6, 12.6), (16, 16, 13), BLK)]
        return els
    block("gate_leaf", "Gaol Gate Leaf (Open)", [leaf(0), leaf(1), leaf(2)], shape=(0, 0, 12, 16, 16, 16), collide=False)

    # ---- straw strewn on a cell's floor: thin uneven drifts, stalks lying loose (three ways it lies)
    def straw(v):
        drifts = [((1, 2, 9, 12), 1.2), ((7, 6, 15, 15), 0.9), ((3, 10, 11, 15), 0.6)] if v == 0 else \
                 [((2, 1, 14, 8), 1.0), ((0, 6, 7, 14), 0.8)] if v == 1 else [((3, 3, 13, 13), 1.4), ((1, 9, 6, 15), 0.5), ((10, 0, 16, 5), 0.5)]
        els = [B((x0, 0, z0), (x1, h, z1), "prison_old_straw") for (x0, z0, x1, z1), h in drifts]
        for i, (x, z) in enumerate(((2, 1), (12, 3), (5, 14), (14, 11), (8, 7))):
            els.append(B((x, 0, z), (x + 3.5, 0.3, z + 0.4), STRAW if i % 2 else "prison_old_straw", rot=("y", 22.5 if i % 2 else -22.5, (x, 0, z))))
        return els
    block("straw", "Strewn Straw", [straw(0), straw(1), straw(2)], shape=(0, 0, 0, 16, 1.5, 16), collide=False)

    # ---- the slop bucket: staves bound with two iron hoops, a rope bail, its lid of boards set crooked on top
    bucket = [B((4, 0, 4), (12, 8, 12), "keep_stave_v"), B((3.6, 1.2, 3.6), (12.4, 2.0, 12.4), IR), B((3.6, 6.0, 3.6), (12.4, 6.8, 12.4), IR),
              B((4.6, 7.2, 4.6), (11.4, 7.6, 11.4), "prison_slops", faces=("up",)),
              B((3.4, 6.4, 7.4), (4, 7.6, 8.6), IR), B((12, 6.4, 7.4), (12.6, 7.6, 8.6), IR),
              B((3.6, 7.6, 7.7), (4.0, 11.0, 8.3), ROPE), B((12.0, 7.6, 7.7), (12.4, 11.0, 8.3), ROPE), B((4.0, 10.6, 7.7), (12.0, 11.0, 8.3), ROPE),
              B((5, 8, 3.4), (13, 8.8, 9.4), OAK, rot=("x", -22.5, (9, 8, 6))), B((6, 8.8, 5), (12, 9.2, 5.8), W, rot=("x", -22.5, (9, 8, 6)))]
    block("bucket", "Slop Bucket", [bucket], shape=(3.5, 0, 3.5, 12.5, 9, 12.5))

    # ---- chains on a dungeon wall: (0) a long chain hung in a sagging loop between two wall rings, a collar on it;
    # (1) a chain down from a ring high on the wall to manacles lying on the floor
    def ring(x, y):
        return [B((x - 1.2, y - 1.2, 15.2), (x + 1.2, y + 1.2, 16), BLK), B((x - 1.0, y - 2.4, 14.4), (x + 1.0, y - 2.0, 15.4), RUST),
                B((x - 1.0, y - 0.6, 14.4), (x + 1.0, y - 0.2, 15.4), RUST), B((x - 1.0, y - 2.4, 14.4), (x - 0.6, y - 0.2, 15.4), RUST),
                B((x + 0.6, y - 2.4, 14.4), (x + 1.0, y - 0.2, 15.4), RUST)]
    loop = ring(2.5, 14) + ring(13.5, 14)
    for x, y in ((3.2, 10.8), (4.6, 8.6), (6.2, 7.2), (8.0, 6.7), (9.8, 7.2), (11.4, 8.6), (12.8, 10.8)):
        loop.append(B((x - 0.7, y - 0.25, 14.6), (x + 0.7, y + 0.25, 15.0), IR))
        loop.append(B((x - 0.25, y - 0.7, 14.5), (x + 0.25, y + 0.7, 15.1), IR))
    loop += [B((6.6, 3.2, 14.2), (9.4, 3.8, 15.2), STEEL), B((6.6, 5.8, 14.2), (9.4, 6.4, 15.2), STEEL), B((6.6, 3.8, 14.2), (7.2, 5.8, 15.2), STEEL),
             B((8.8, 3.8, 14.2), (9.4, 5.8, 15.2), STEEL), B((7.6, 2.6, 14.0), (8.4, 3.4, 14.6), BLK)]               # the collar under the loop's foot
    drop = ring(8, 15) + links(8, 1.6, 12.6, 14.9) + [B((5.2, 0, 10.4), (8.2, 1.0, 13.2), STEEL), B((5.8, 0.2, 11.0), (7.6, 1.2, 12.6), "soot"),
                                                     B((8.8, 0, 11.6), (11.8, 1.0, 14.4), STEEL), B((9.4, 0.2, 12.2), (11.2, 1.2, 13.8), "soot"),
                                                     B((7.4, 0, 12.6), (9.2, 0.6, 13.6), IR)]
    block("chains", "Wall Chains", [loop, drop], shape=(1, 0, 13, 15, 16, 16), collide=False)

    # ---- the gaoler's ledger desk: a sloped oak desk on stout legs, the great ledger open on it, an inkwell and a quill, a
    # candle stub in its dish, a ring of keys on a nail at the side, the day's warrants under a stone
    ledger = [B((1.5, 0, 3), (3, 10, 4.5), OAK), B((13, 0, 3), (14.5, 10, 4.5), OAK), B((1.5, 0, 12), (3, 12, 13.5), OAK), B((13, 0, 12), (14.5, 12, 13.5), OAK),
              B((2.4, 2.4, 3.6), (13.6, 3.2, 13), W),                                                                     # the footrail shelf
              B((1, 10, 2.5), (15, 11.2, 14), OAK, rot=("x", -22.5, (8, 11, 8))), B((1, 11.6, 11), (15, 12.6, 14), W),   # the sloped top, its ledge at the back
              B((3.2, 11.0, 4.4), (8.0, 11.6, 11.6), PARCH, rot=("x", -22.5, (8, 11, 8))),                               # the ledger open, its two pages
              B((8.0, 11.0, 4.4), (12.8, 11.6, 11.6), PARCH, rot=("x", -22.5, (8, 11, 8))),
              B((7.7, 11.0, 4.2), (8.3, 11.8, 11.8), "leather", rot=("x", -22.5, (8, 11, 8))),
              B((3.0, 10.6, 4.0), (13.0, 11.1, 12.0), "leather", rot=("x", -22.5, (8, 11, 8))),
              B((12.2, 12.6, 11.6), (13.8, 14.0, 13.2), BLK), B((12.8, 13.6, 12.2), (13.2, 17.0, 12.6), "linen", rot=("z", 22.5, (13, 14, 12.4))),   # inkwell and quill
              B((2.2, 12.6, 11.4), (4.6, 13.0, 13.6), IR), B((2.9, 13.0, 12.0), (3.9, 15.0, 13.0), "prison_tallow"),
              B((3.25, 15.0, 12.35), (3.55, 15.6, 12.65), "soot"), F.cross((3.4, 15.4, 12.5), 1.4, 2.0)[0], F.cross((3.4, 15.4, 12.5), 1.4, 2.0)[1],
              B((14.5, 7.0, 7.4), (15.0, 7.6, 8.0), IR),                                                                # the key ring on its nail
              B((14.6, 4.6, 6.4), (15.2, 7.2, 6.8), IR), B((14.6, 4.6, 8.6), (15.2, 7.2, 9.0), IR), B((14.6, 4.4, 6.4), (15.2, 4.8, 9.0), IR),
              B((14.7, 2.4, 7.0), (15.1, 5.0, 7.4), STEEL), B((14.7, 2.0, 8.0), (15.1, 4.8, 8.4), STEEL), B((14.7, 1.8, 6.8), (15.3, 2.6, 7.6), STEEL),
              B((4, 3.2, 5), (11, 3.6, 11), PARCH), B((6.5, 3.6, 7), (8.5, 5.0, 9), "stone")]
    block("ledger", "Gaoler's Ledger Desk", [ledger], shape=(1, 0, 2.5, 15, 14, 14), light=8)

    # ---- the rushlight: an iron bracket out from the wall holding a little cage, a tallow candle burning in it
    rush = [B((7, 6, 14.6), (9, 10, 16), BLK), B((7.6, 7.4, 9.6), (8.4, 8.2, 14.6), BLK),                                 # the plate and the arm
            B((5.4, 6.4, 6.4), (10.6, 7.0, 11.6), IR),                                                                  # the cage's floor, its bars, its cap
            *[B((x, 7.0, z), (x + 0.5, 13.0, z + 0.5), IR) for x, z in ((5.4, 6.4), (10.1, 6.4), (5.4, 11.1), (10.1, 11.1), (7.75, 6.4), (7.75, 11.1), (5.4, 8.75), (10.1, 8.75))],
            B((5.4, 13.0, 6.4), (10.6, 13.6, 11.6), IR), B((7.0, 13.6, 8.0), (9.0, 14.4, 10.0), BLK), B((7.6, 14.4, 8.6), (8.4, 16, 9.4), IR),
            B((7.2, 7.0, 8.2), (8.8, 10.2, 9.8), "prison_tallow"), B((7.4, 10.2, 8.4), (8.6, 10.5, 9.6), "prison_tallow"),
            B((7.85, 10.5, 8.85), (8.15, 11.0, 9.15), "soot"), *F.cross((8, 10.6, 9), 2.0, 2.4)]
    block("rushlight", "Caged Rushlight", [rush], shape=(5, 6, 6, 11, 16, 16), light=14, collide=False)

    # ---- the oubliette's grate: square iron bars let into a dressed stone frame flush with the floor, rust in the joints
    grate = [B((0, 13, 0), (16, 16, 2.5), "keep_ashlar"), B((0, 13, 13.5), (16, 16, 16), "keep_ashlar"), B((0, 13, 2.5), (2.5, 16, 13.5), "keep_ashlar"),
             B((13.5, 13, 2.5), (16, 16, 13.5), "keep_ashlar")]
    for i in range(4):
        a = 3.6 + i * 2.6
        grate += [B((a, 13.6, 2.5), (a + 1.2, 15.8, 13.5), BLK), B((2.5, 13.2, a), (13.5, 15.4, a + 1.2), IR)]
    grate += [B((2.5, 15.8, 2.5), (3.5, 16, 13.5), RUST), B((12.5, 15.8, 2.5), (13.5, 16, 13.5), RUST), B((7.2, 15.8, 0.8), (8.8, 16.2, 2.4), BLK)]
    block("grate", "Oubliette Grate", [grate], shape=(0, 13, 0, 16, 16, 16))

    # ---- a tally scratched on the wall: strokes in fives, each five struck through, the last week unfinished
    tally = []
    for g in range(3):
        for k in range(4 if g < 2 else 3):
            x = 2 + g * 4.6 + k * 0.9
            tally.append(B((x, 5, 15.85), (x + 0.4, 10, 15.95), "soot"))
        if g < 2:
            tally.append(B((1.6 + g * 4.6, 7.2, 15.8), (5.6 + g * 4.6, 7.7, 15.9), "soot", rot=("z", 22.5, (3.6 + g * 4.6, 7.5, 15.85))))
    tally += [B((2, 11.4, 15.85), (14, 11.8, 15.95), "soot"), B((3, 12.4, 15.85), (6, 13.6, 15.95), "soot")]   # a line under a name begun
    block("tally", "Scratched Tally", [tally], shape=(1, 4, 15, 15, 14, 16), collide=False)

    # ---- the gallows, slim on its scaffold (frame along x, facing north): (0) a post's foot in its iron shoe, (1) the
    # post, (2) the post's head with the crossbeam going east and a brace under it, (3) the beam's middle with the iron
    # ring (no rope), (4) the trap in the scaffold's floor, two leaves on strap hinges, the drop bolt under its lever
    OAKD = "walnut"
    post = lambda y1: B((6.5, 0, 6.5), (9.5, y1, 9.5), OAKD)
    gal0 = [post(16), B((5.6, 0, 5.6), (10.4, 1.6, 10.4), BLK), B((5.6, 1.6, 7.6), (10.4, 2.0, 8.4), IR)]
    gal1 = [post(16), B((6.3, 9, 6.3), (9.7, 9.6, 9.7), BLK)]
    gal2 = [post(15.5), B((6.0, 12.2, 6.2), (16, 15.5, 9.8), OAKD), B((6.0, 15.5, 6.0), (10.0, 16, 10.0), BLK),
            B((8.15, 8.15, 7.2), (17.35, 9.35, 8.8), OAKD, rot=("z", 45, (12.75, 8.75, 8))),
            B((9.4, 12.0, 6.0), (11.0, 15.7, 10.0), BLK)]
    gal3 = [B((0, 12.2, 6.2), (16, 15.5, 9.8), OAKD), B((5.6, 11.8, 6.0), (10.4, 12.2, 10.0), BLK),
            B((7.4, 10.0, 7.4), (8.6, 11.8, 8.6), IR), B((6.6, 8.6, 7.6), (9.4, 9.2, 8.4), IR), B((6.6, 9.2, 7.6), (7.2, 10.2, 8.4), IR), B((8.8, 9.2, 7.6), (9.4, 10.2, 8.4), IR)]
    gal4 = [B((0, 0, 0), (16, 1.0, 16), BOARDS, faces=("up", "down") + NS + WE), B((2, 1.0, 2), (14, 1.05, 14), "soot", faces=("up",)),
            B((2.4, 1.0, 2.4), (7.8, 1.1, 13.6), BOARDS, faces=("up",)), B((8.2, 1.0, 2.4), (13.6, 1.1, 13.6), BOARDS, faces=("up",)),
            B((2.6, 1.0, 4.0), (6.0, 1.3, 5.0), BLK), B((2.6, 1.0, 11.0), (6.0, 1.3, 12.0), BLK), B((10.0, 1.0, 4.0), (13.4, 1.3, 5.0), BLK), B((10.0, 1.0, 11.0), (13.4, 1.3, 12.0), BLK),
            B((14.4, 1.0, 7.2), (15.6, 6.0, 8.8), IR, rot=("z", -22.5, (15, 1, 8))), B((14.2, 5.6, 7.0), (15.8, 6.6, 9.0), BLK)]
    block("gallows", "Gallows", [gal0, gal1, gal2, gal3], shape=(6.5, 0, 6.5, 9.5, 16, 9.5), collide=False)
    block("gallows_trap", "Gallows Trap", [gal4], shape=(0, 0, 0, 16, 1, 16))

    # ---- the pillory: a stout post on crossed feet, (0) its foot, (1) its head with the hinged board, three holes for the
    # neck and the wrists where the two halves meet, the strap hinge on one side, the hasp and a padlock on the other
    pil0 = [B((6.5, 0, 8.6), (9.5, 16, 11.6), OAKD), B((1.5, 0, 9.1), (14.5, 2.0, 11.1), OAKD), B((7.0, 0, 3.0), (9.0, 2.0, 15.5), OAKD),
            B((6.3, 2.0, 8.4), (9.7, 2.6, 11.8), BLK)]
    board = [B((1, 2.6, 6.4), (15, 5.4, 8.6), OAK), B((1, 6.6, 6.4), (15, 9.6, 8.6), OAK), B((1, 9.6, 6.2), (15, 10.0, 8.8), W)]
    holes = [(3.0, 4.9), (6.8, 9.2), (11.1, 13.0)]
    xs = [1] + [v for h in holes for v in h] + [15]
    for i in range(0, len(xs), 2):
        board.append(B((xs[i], 5.4, 6.4), (xs[i + 1], 6.6, 8.6), OAK))
    board += [B((h0, 5.3, 6.3), (h1, 5.4, 8.7), "soot") for h0, h1 in holes]
    pil1 = [B((6.5, 0, 8.6), (9.5, 13.0, 11.6), OAKD), B((6.0, 13.0, 8.1), (10.0, 14.0, 12.1), W)] + board + \
           [B((1.4, 4.2, 6.0), (4.0, 4.8, 6.4), BLK), B((1.4, 7.4, 6.0), (4.0, 8.0, 6.4), BLK), B((1.0, 4.0, 5.8), (1.8, 8.2, 6.4), IR),
            B((12.4, 5.0, 6.0), (14.6, 7.2, 6.4), BLK), B((12.9, 3.4, 5.4), (14.1, 4.8, 6.0), IR), B((13.1, 4.8, 5.6), (13.9, 5.6, 5.9), STEEL)]
    block("pillory", "Gaol Pillory", [pil0, pil1], shape=(1, 0, 3, 15, 16, 15.5))
