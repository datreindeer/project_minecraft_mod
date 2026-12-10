"""The forecourt's own pieces (docs/capital-plan.md, "Forecourt: bygget"): the toll barrier across the road with its
counterweight and rest post, the tariff board, the caravan's wedge tents (plain and striped), campfires with a pot or a
spit, log seats and bedrolls round them, the picket line, the tannery's vats, hide racks and bark heaps, a freestanding
wayside shrine by the road and the milestones.

Everything faces north (front to z = 0). Country things, out in the weather: grey oak, canvas gone the colour of the road,
iron rust, moss on the stones, the reek of the tan pits."""
from castle_furniture_arcane import _tex
from castle_furniture_hall import flat

NS, WE, UD = ("north", "south"), ("west", "east"), ("up", "down")
FULL = (0, 0, 16, 16)


def _canvas(base, dark, seam, seed, stripe=None):
    """Canvas gone grey and brown at the hem: a weave, a stitched seam every eight, stains low down; stripes if given."""
    def f(x, y, r):
        c = base
        if stripe and (x // 4) % 2 == 1:
            c = stripe
        if x % 8 == 7:
            return seam
        if (x + y) % 3 == 0:
            c = tuple(v - 8 for v in c)
        if y >= 12 and (x * 5 + y) % 4 == 0:
            c = tuple((a + b) // 2 for a, b in zip(c, dark))
        return c
    return _tex(f, seed, 4)


def _pole():
    """The barrier pole: painted red and white bands, the paint worn through to grey wood."""
    def f(x, y, r):
        red = (x // 4) % 2 == 0
        c = (168, 40, 34) if red else (226, 220, 204)
        if (x * 7 + y * 3) % 17 == 0:
            c = (128, 116, 100)
        if y in (0, 15):
            c = tuple(v - 30 for v in c)
        return c
    return _tex(f, 4101, 4)


def _tariff():
    """The tariff board: rows of black script on whitewash, a red seal, the city's arms in the corner."""
    def f(x, y, r):
        if x in (0, 15) or y in (0, 15):
            return (88, 64, 40)
        if 2 <= x <= 5 and 2 <= y <= 5:
            return (60, 70, 128) if (x + y) % 3 else (230, 190, 70)
        if y in (3, 6, 9, 12) and 7 <= x <= 13 - (y % 3):
            return (40, 34, 30) if (x * 3 + y) % 5 else (90, 80, 70)
        if y in (8, 11) and 2 <= x <= 5:
            return (40, 34, 30)
        if (x - 12) ** 2 + (y - 13) ** 2 <= 2:
            return (160, 30, 30)
        return (214, 204, 180)
    return _tex(f, 4102, 5)


def _milestone_face():
    """A milestone's face: weathered limestone, the city's mark and a number cut in, lichen creeping up."""
    def f(x, y, r):
        c = (178, 170, 150) if (x // 3 + y // 4) % 2 else (164, 156, 136)
        if y >= 12 and (x * 3 + y * 5) % 4 == 0 or y >= 14 and (x + y) % 3 == 0:
            return (92, 116, 60)
        if 6 <= x <= 9 and y == 3 or x in (6, 9) and 2 <= y <= 4 or x in (7, 8) and y == 1:   # a crown
            return (96, 90, 78)
        if y in (6, 7, 8, 9, 10) and x in (4, 6, 9, 11):        # I I X I: the miles cut deep
            return (90, 84, 72)
        if y in (6, 10) and x in (8, 10) or y == 8 and x in (9,):
            return (90, 84, 72)
        if (x * 11 + y * 7) % 23 == 0:
            return (206, 200, 180)
        return c
    return _tex(f, 4103, 5)


def _textures():
    return {"fc_canvas": _canvas((204, 192, 160), (120, 104, 80), (170, 156, 124), 4111),
            "fc_canvas_striped": _canvas((214, 202, 168), (120, 96, 72), (150, 120, 96), 4112, stripe=(150, 52, 44)),
            "fc_canvas_dark": _tex(lambda x, y, r: (70, 60, 48) if (x + y) % 3 else (54, 46, 38), 4113, 3),
            "fc_pole": _pole(), "fc_tariff": _tariff(), "fc_milestone_face": _milestone_face(),
            "fc_milestone": _tex(lambda x, y, r: (92, 116, 60) if y >= 13 and (x * 3 + y) % 3 == 0 else (172, 164, 144) if (x // 4 + y // 3) % 2 else (158, 150, 130), 4114, 6),
            "fc_figure": _tex(lambda x, y, r: (222, 214, 194) if (x * 3 + y * 5) % 7 else (196, 188, 168) if (x + y) % 2 else (236, 230, 214), 4125, 5),
            "fc_moss": _tex(lambda x, y, r: (86, 112, 54) if (x * 3 + y * 5) % 4 else (110, 138, 70), 4115, 6),
            "fc_liquor": _tex(lambda x, y, r: (66, 44, 26) if (x * 5 + y * 3) % 7 else (96, 64, 36) if (x + y) % 2 else (52, 34, 20), 4116, 4),
            "fc_hide": _tex(lambda x, y, r: (150, 98, 56) if (x * 3 + y * 2) % 7 else (176, 122, 74) if (x + y) % 3 else (124, 78, 42), 4117, 6),
            "fc_hide_raw": _tex(lambda x, y, r: (214, 178, 150) if (x * 3 + y) % 6 else (190, 140, 116) if (x + y) % 2 else (230, 204, 178), 4118, 6),
            "fc_hide_dark": _tex(lambda x, y, r: (96, 62, 38) if (x * 2 + y * 5) % 6 else (120, 82, 50), 4119, 5),
            "fc_bark": _tex(lambda x, y, r: (112, 72, 44) if (x * 7 + y * 3) % 5 else (150, 98, 58) if (x + 2 * y) % 3 else (80, 52, 32), 4120, 7),
            "fc_log_end": _tex(lambda x, y, r: (96, 64, 40) if x in (0, 15) or y in (0, 15) else (196, 158, 104) if ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5 % 3 < 1.5 else (170, 132, 84), 4121, 4),
            "fc_bark_log": _tex(lambda x, y, r: (78, 60, 44) if (x + (y // 2) * 3) % 5 else (52, 40, 30), 4122, 6),
            "fc_blanket": _tex(lambda x, y, r: (134, 44, 38) if (y // 2) % 4 else (210, 180, 120) if y % 2 else (60, 50, 44), 4123, 4),
            "fc_blanket_b": _tex(lambda x, y, r: (62, 84, 110) if (x // 2) % 4 else (200, 190, 160), 4124, 4)}


def register(F):
    F.mats.update(_textures())
    OAK, W, PINE, IR, BLK, STRAW, LINEN, ROPE = "oak", "walnut", "pine", "iron", "black_steel", "straw", "linen", "keep_rope"
    STONE, ASH, SOOT, MOSS = "slum_stone", "slum_ash", "slum_soot_iron", "fc_moss"
    B = F.box

    def block(bid, name, parts, **kw):
        F.block("castle_forecourt_" + bid, name, [flat(p) for p in parts], **kw)

    # ---- the toll barrier: (0) the heavy pivot post, a fork at its head, the pole's butt on its pin and the counterweight
    # of lashed stones on the short end; (1) the pole, red and white; (2) the rest post, forked, the pole's tip in it with a
    # chain and padlock. The pole runs along x at shoulder height.
    pole_y0, pole_y1 = 14.0, 16.6
    pivot = [B((5.6, 0, 5.6), (10.4, 1.6, 10.4), STONE), B((6.4, 1.6, 6.4), (9.6, 19.0, 9.6), OAK),
             B((6.0, 19.0, 6.0), (10.0, 20.0, 10.0), OAK), B((6.4, 13.0, 5.4), (9.6, 18.0, 6.4), OAK), B((6.4, 13.0, 9.6), (9.6, 18.0, 10.6), OAK),
             B((7.4, 14.8, 5.0), (8.6, 16.0, 11.0), IR),
             B((8.0, pole_y0, 6.7), (16, pole_y1, 9.3), "fc_pole"),
             B((0.5, pole_y0 + 0.2, 7.0), (8.0, pole_y1 - 0.2, 9.0), OAK),
             B((0.4, 9.0, 5.4), (5.4, 14.2, 10.6), STONE), B((1.2, 8.4, 6.0), (4.6, 9.0, 10.0), STONE),
             B((0.2, 11.2, 5.2), (5.6, 11.8, 10.8), ROPE), B((2.6, 9.0, 5.2), (3.2, 14.4, 10.8), ROPE),
             B((10.4, 2.0, 7.4), (11.0, 6.0, 8.6), IR)]
    pole = [B((0, pole_y0, 6.7), (16, pole_y1, 9.3), "fc_pole"), B((7.6, pole_y0 - 3.6, 6.5), (8.4, pole_y0, 9.5), IR),
            B((6.0, pole_y0 - 3.8, 6.3), (10.0, pole_y0 - 3.2, 9.7), IR)]
    rest = [B((5.6, 0, 5.6), (10.4, 1.2, 10.4), STONE), B((6.6, 1.2, 6.6), (9.4, 13.4, 9.4), OAK),
            B((6.6, 13.4, 5.2), (9.4, 18.4, 6.4), OAK), B((6.6, 13.4, 9.6), (9.4, 18.4, 10.8), OAK),
            B((0, pole_y0, 6.7), (8.6, pole_y1, 9.3), "fc_pole"), B((8.6, pole_y0 - 0.2, 6.5), (9.6, pole_y1 + 0.2, 9.5), IR),
            B((7.8, 11.6, 5.0), (8.4, 14.2, 5.6), IR), B((7.6, 10.4, 4.6), (8.8, 11.8, 5.2), BLK)]
    block("toll_barrier", "Toll Barrier", [pivot, pole, rest], shape=(5.6, 0, 5.6, 10.4, 16, 10.4), collide=False)

    # ---- the tariff board on its two legs, under a little pent roof: (0) the legs, (1) the board
    legs = [B((1.6, 0, 7.0), (3.4, 16, 9.0), OAK), B((12.6, 0, 7.0), (14.4, 16, 9.0), OAK), B((1.0, 0, 6.4), (4.0, 1.0, 9.6), STONE), B((12.0, 0, 6.4), (15.0, 1.0, 9.6), STONE),
            B((3.4, 6.0, 7.6), (12.6, 7.0, 8.4), OAK)]
    board = [B((1.6, 0, 7.0), (3.4, 13, 9.0), OAK), B((12.6, 0, 7.0), (14.4, 13, 9.0), OAK),
             B((1.0, 1.0, 6.6), (15.0, 12.0, 7.6), "fc_tariff", uv={"north": FULL, "south": FULL}), B((0.6, 0.4, 6.2), (15.4, 1.2, 8.0), OAK), B((0.6, 11.8, 6.2), (15.4, 12.6, 8.0), OAK),
             B((-0.4, 13.0, 3.6), (16.4, 13.8, 10.4), PINE, rot=("x", -22.5, (8, 13.4, 7))), B((7.4, 13.4, 9.0), (8.6, 14.6, 10.0), IR)]
    block("toll_board", "Tariff Board", [legs, board], shape=(1, 0, 6.2, 15, 16, 9.6))

    # ---- the wedge tent: two steep canvas sides meeting at a ridge, the ends closed by stepped canvas, a door flap tied back
    # on one end, ridge poles poking out, guy ropes to pegs. Its sides reach half a cell out either way. Parts as a run along
    # x: (0) a lone small tent, (1) the west end, (2) a middle length, (3) the east end.
    def tent(mat):
        def sides(x0, x1):
            # the sides: upright panels leaned out 22.5 degrees from the ridge (y 30), foot at the ground; the ridge cap
            return [B((x0, -2.4, 7.6), (x1, 30, 8.2), mat, rot=("x", 22.5, (8, 30, 8))), B((x0, -2.4, 7.8), (x1, 30, 8.4), mat, rot=("x", -22.5, (8, 30, 8))),
                    B((x0, 29.4, 7.0), (x1, 30.4, 9.0), mat), B((x0, 0, -3.6), (x1, 0.6, 19.6), "slum_mud", faces=("up",)),
                    B((x0, 0.6, -4.2), (x1, 1.4, -3.4), "fc_canvas_dark", rot=("x", 22.5, (8, 1, -3.8))), B((x0, 0.6, 19.4), (x1, 1.4, 20.2), "fc_canvas_dark", rot=("x", -22.5, (8, 1, 19.8)))]

        def cap(x, door):
            # a stepped end: rows narrowing to the ridge; a doorway with its flap tied back on a door end
            els = []
            for i, (y0, y1) in enumerate(((0, 6), (6, 12), (12, 18), (18, 24), (24, 30))):
                half = 12.2 - i * 2.5
                if door and i < 3:
                    els += [B((x, y0, 8 - half), (x + 0.5, y1, 6.0), mat), B((x, y0, 10.0), (x + 0.5, y1, 8 + half), mat)]
                else:
                    els.append(B((x, y0, 8 - half), (x + 0.5, y1, 8 + half), mat))
            if door:
                els += [B((x + 0.6, 0, 6.0), (x + 1.0, 18, 10.0), "fc_canvas_dark"), B((x - 0.8, 1.0, 10.0), (x - 0.2, 17.0, 12.6), mat, rot=("y", 22.5, (x, 9, 10))),
                        B((x - 1.0, 9.0, 12.0), (x - 0.4, 10.0, 13.0), ROPE)]
            return els

        def pole(x, out):
            # the upright pole at an end, its tip over the ridge; a guy rope down to a peg out past the end
            return [B((x - 0.6, 0, 7.4), (x + 0.6, 32, 8.6), OAK), B((min(x, x + out), 0, 7.6), (max(x, x + out), 0.6, 8.4), ROPE),
                    B((x + out - 0.6, 0, 7.4), (x + out + 0.6, 2.4, 8.6), OAK),
                    B((min(x, x + out * 0.5), 14.6, 7.8), (max(x, x + out * 0.5), 15.2, 8.2), ROPE, rot=("z", 45 if out > 0 else -45, (x, 15, 8)))]
        lone = sides(2, 14) + cap(2, True) + cap(13.5, False) + pole(2, -5) + pole(14, 5)
        west = sides(0, 16) + cap(1, True) + pole(1, -6) + [B((6, 0.6, 18.6), (10, 6, 19.4), STRAW, rot=("x", -22.5, (8, 0, 19)))]
        mid = sides(0, 16) + [B((0, 0.4, 2.0), (16, 1.0, 3.0), "slum_sacking", faces=("up",))]
        east = sides(0, 16) + cap(14.5, False) + pole(15, 6) + [B((4, 0.6, -3.4), (8, 3.4, -1.0), "slum_sacking")]
        return [lone, west, mid, east]
    block("tent", "Wedge Tent", tent("fc_canvas"), shape=(0, 0, 1, 16, 16, 15))
    block("tent_striped", "Merchant's Tent", tent("fc_canvas_striped"), shape=(0, 0, 1, 16, 16, 15))

    # ---- a campfire in its ring of stones: (0) a pot hung from an iron tripod over it; (1) a joint turning on a spit between forked sticks
    def ring():
        els = [B((3.0, 0, 3.0), (13.0, 0.8, 13.0), ASH, faces=("up", "north", "south", "east", "west"))]
        for x, z, s in ((1.0, 6.0, 3.0), (2.4, 2.4, 2.8), (6.4, 0.8, 3.0), (11.0, 1.6, 3.0), (12.6, 6.4, 2.8), (12.0, 11.0, 3.0), (7.0, 12.6, 2.8), (2.2, 11.0, 3.0)):
            els.append(B((x, 0, z), (x + s, 2.2 + (x * 3 % 1.2), z + s), STONE))
        els += [B((4.0, 0.8, 7.0), (12.0, 2.6, 8.8), "fc_bark_log", rot=("y", 45, (8, 1.7, 8))), B((4.0, 0.8, 7.2), (12.0, 2.6, 9.0), "fc_bark_log", rot=("y", -45, (8, 1.7, 8))),
                B((6.0, 2.4, 7.2), (10.0, 4.0, 8.8), "fc_bark_log"), B((5.2, 0.8, 5.2), (10.8, 1.4, 10.8), "ember"),
                *F.cross((8, 1.4, 8), 5.0, 7.0), *F.cross((6.6, 1.4, 9.2), 3.0, 4.6), *F.cross((9.6, 1.4, 6.8), 3.0, 5.0)]
        return els
    tripod = ring() + [B((7.6, 0, 1.4), (8.4, 15.6, 2.2), BLK, rot=("x", 22.5, (8, 0, 1.8))), B((1.4, 0, 7.6), (2.2, 15.6, 8.4), BLK, rot=("z", -22.5, (1.8, 0, 8))),
                       B((13.8, 0, 7.6), (14.6, 15.6, 8.4), BLK, rot=("z", 22.5, (14.2, 0, 8))), B((7.2, 14.2, 7.2), (8.8, 15.4, 8.8), BLK),
                       B((7.8, 10.6, 7.8), (8.2, 14.2, 8.2), BLK), B((5.4, 6.0, 5.4), (10.6, 10.6, 10.6), SOOT), B((5.0, 10.0, 5.0), (11.0, 10.8, 11.0), SOOT),
                       B((5.8, 10.2, 5.8), (10.2, 10.4, 10.2), "slum_soup", faces=("up",))]
    spit = ring() + [B((1.0, 0, 7.4), (2.2, 11.0, 8.6), OAK), B((13.8, 0, 7.4), (15.0, 11.0, 8.6), OAK), B((0.4, 9.0, 7.4), (1.4, 12.0, 8.6), OAK, rot=("z", 22.5, (1, 10, 8))),
                     B((14.6, 9.0, 7.4), (15.6, 12.0, 8.6), OAK, rot=("z", -22.5, (15, 10, 8))), B((0.0, 9.6, 7.7), (16.0, 10.2, 8.3), IR),
                     B((5.0, 8.0, 6.4), (11.0, 11.8, 9.6), "fc_hide_dark"), B((5.6, 8.4, 6.0), (10.4, 11.4, 10.0), "fc_hide"),
                     B((15.0, 8.6, 7.6), (16.0, 12.4, 8.4), IR)]
    block("campfire", "Campfire", [tripod, spit], shape=(1, 0, 1, 15, 4, 15), light=15, collide=False)

    # ---- a log to sit on by the fire: (0) a bare log, (1) a log with a folded blanket and a waterskin
    def log(extra):
        return [B((0.4, 0, 4.4), (15.6, 6.4, 11.6), "fc_bark_log", faces=NS + UD), B((0.4, 0, 4.4), (0.8, 6.4, 11.6), "fc_log_end", faces=("west",), uv={"west": FULL}),
                B((15.2, 0, 4.4), (15.6, 6.4, 11.6), "fc_log_end", faces=("east",), uv={"east": FULL}), B((2.0, 6.4, 6.0), (14.0, 6.8, 10.0), "oak", faces=("up",)),
                B((10.0, 0, 3.2), (12.6, 3.0, 4.4), "fc_bark_log"), *extra]
    block("log_seat", "Log Seat", [log([]), log([B((3.0, 6.4, 5.0), (8.0, 7.8, 11.0), "fc_blanket"), B((10.6, 6.4, 6.0), (13.4, 9.6, 9.0), "leather"), B((11.4, 9.6, 7.0), (12.6, 10.6, 8.0), "leather")])],
          shape=(0.4, 0, 4.4, 15.6, 7, 11.6))

    # ---- a bedroll: (0) spread out, a saddle for a pillow; (1) rolled and strapped beside a pack
    spread = [B((2.0, 0, 0.6), (14.0, 1.0, 15.4), "fc_blanket"), B((2.6, 1.0, 1.0), (13.4, 1.6, 9.0), "fc_blanket_b"),
              B((3.0, 0, 11.0), (13.0, 4.4, 15.0), "leather"), B((4.0, 4.4, 11.6), (12.0, 5.0, 14.4), "leather"), B((7.0, 1.0, 15.0), (9.0, 4.0, 15.8), IR)]
    rolled = [B((2.0, 0, 6.0), (14.0, 4.6, 10.6), "fc_blanket"), B((1.6, 0.6, 6.4), (2.0, 4.0, 10.2), "fc_blanket_b"), B((14.0, 0.6, 6.4), (14.4, 4.0, 10.2), "fc_blanket_b"),
              *[B((x, 0, 5.8), (x + 0.8, 4.8, 10.8), "leather") for x in (4.6, 10.6)],
              B((5.0, 0, 11.4), (11.0, 7.0, 15.4), "slum_sacking"), B((5.4, 7.0, 11.8), (10.6, 7.8, 15.0), ROPE), B((7.6, 2.0, 11.0), (8.4, 6.0, 11.4), "leather")]
    block("bedroll", "Bedroll", [spread, rolled], shape=(1.6, 0, 0.6, 14.4, 2, 15.4), collide=False)

    # ---- the picket line: (0) an iron-ringed stake, the line running on from it, a hay net hung at it; (1) the line
    # sagging between stakes, a halter knotted on it, a bucket below
    stake = [B((6.8, 0, 6.8), (9.2, 14.0, 9.2), OAK), B((6.4, 13.4, 6.4), (9.6, 14.2, 9.6), OAK), B((6.6, 11.0, 6.6), (9.4, 11.8, 9.4), IR),
             B((9.2, 11.0, 7.7), (16.0, 11.6, 8.3), ROPE), B((9.4, 4.8, 9.2), (14.0, 11.0, 13.0), "keep_rope", faces=NS + WE),
             B((9.8, 5.2, 9.6), (13.6, 10.4, 12.6), STRAW), B((10.0, 3.4, 10.4), (12.0, 5.0, 12.0), STRAW)]
    line = [B((0, 10.4, 7.7), (16, 11.0, 8.3), ROPE),
            B((7.0, 7.4, 7.4), (9.0, 10.6, 8.6), "leather"), B((7.4, 6.6, 7.2), (8.6, 7.6, 8.8), IR),
            B((3.0, 0, 9.0), (8.0, 4.4, 14.0), "keep_stave_v", faces=NS + WE), B((3.4, 3.8, 9.4), (7.6, 4.0, 13.6), "slum_water", faces=("up",)),
            B((2.8, 2.6, 8.8), (8.2, 3.2, 14.2), IR)]
    block("picket_line", "Picket Line", [stake, line], shape=(6.4, 0, 6.4, 9.6, 14.2, 9.6), collide=False)

    # ---- the tannery's vats: a square tub of thick boards banded with iron, brown tan liquor to near the brim; (0) hides
    # folded under it, a plunging pole leaning in; (1) bark floating, a hide hung over the rim to drip
    def vat(extra):
        els = [B((1.0, 0, 1.0), (15.0, 9.0, 15.0), "keep_stave_v", faces=NS + WE + ("down",)), B((0.6, 1.4, 0.6), (15.4, 2.2, 15.4), IR), B((0.6, 6.6, 0.6), (15.4, 7.4, 15.4), IR),
               B((0.6, 9.0, 0.6), (15.4, 9.8, 2.0), OAK), B((0.6, 9.0, 14.0), (15.4, 9.8, 15.4), OAK), B((0.6, 9.0, 2.0), (2.0, 9.8, 14.0), OAK), B((14.0, 9.0, 2.0), (15.4, 9.8, 14.0), OAK),
               B((2.0, 8.0, 2.0), (14.0, 8.4, 14.0), "fc_liquor", faces=("up",))]
        return els + extra
    soaking = vat([B((3.0, 8.0, 4.0), (9.0, 8.8, 9.0), "fc_hide_dark"), B((7.0, 8.0, 8.0), (13.0, 9.0, 12.0), "fc_hide"),
                   B((7.4, 6.0, 2.6), (8.6, 22.0, 3.8), W, rot=("x", 22.5, (8, 8, 3))), B((6.4, 21.0, 2.0), (9.6, 22.0, 4.4), W, rot=("x", 22.5, (8, 8, 3)))])
    dripping = vat([B((3.0, 8.4, 3.0), (6.0, 8.8, 5.0), "fc_bark"), B((9.0, 8.4, 10.0), (12.0, 8.8, 12.4), "fc_bark"), B((5.0, 8.4, 9.0), (7.0, 8.8, 10.4), "fc_bark"),
                    B((2.0, 9.8, 0.2), (14.0, 10.6, 3.0), "fc_hide"), B((2.4, 3.0, 0.0), (13.6, 9.8, 0.6), "fc_hide"), B((3.0, 1.6, 0.0), (6.0, 3.0, 0.6), "fc_hide")])
    block("tan_vat", "Tan Vat", [soaking, dripping], shape=(0.6, 0, 0.6, 15.4, 10, 15.4))

    # ---- a rack of hides drying: two tall poles and rails, hides flung over the rails to hang both sides; (0) the lower cell
    # with raw hides at the bottom rail, (1) the upper cell with tanned hides on the top rail
    def hides(y, mat, mat2):
        return [B((2.6, y - 9.0, 6.6), (7.6, y, 7.4), mat), B((2.8, y - 7.0, 8.6), (7.4, y, 9.4), mat), B((8.4, y - 10.0, 6.4), (13.4, y, 7.2), mat2),
                B((8.6, y - 8.0, 8.8), (13.2, y, 9.6), mat2), B((2.6, y - 0.2, 6.6), (7.6, y + 0.6, 9.4), mat), B((8.4, y - 0.2, 6.4), (13.4, y + 0.6, 9.6), mat2),
                B((3.6, y - 10.4, 6.8), (5.0, y - 9.0, 7.2), mat), B((10.2, y - 11.2, 6.6), (11.6, y - 10.0, 7.0), mat2)]
    lower = [B((0.8, 0, 7.2), (2.4, 16, 8.8), OAK), B((13.6, 0, 7.2), (15.2, 16, 8.8), OAK), B((0.4, 0, 6.8), (2.8, 1.0, 9.2), STONE), B((13.2, 0, 6.8), (15.6, 1.0, 9.2), STONE),
             B((2.4, 12.4, 7.5), (13.6, 13.4, 8.5), OAK)] + hides(12.4, "fc_hide_raw", "fc_hide_raw") + [B((4.0, 0, 9.6), (9.0, 0.6, 13.0), "fc_liquor", faces=("up",))]
    upper = [B((0.8, 0, 7.2), (2.4, 15.0, 8.8), OAK), B((13.6, 0, 7.2), (15.2, 15.0, 8.8), OAK), B((0.4, 15.0, 6.8), (15.6, 16.0, 9.2), OAK),
             B((2.4, 11.0, 7.5), (13.6, 12.0, 8.5), OAK)] + hides(11.0, "fc_hide", "fc_hide_dark")
    block("hide_rack", "Hide Drying Rack", [lower, upper], shape=(0.4, 0, 6.4, 15.6, 16, 9.6), collide=False)

    # ---- the tanner's bark: (0) a heap of shredded oak bark with a fork stuck in it; (1) bark slabs stacked and corded
    heap = [B((1.0, 0, 1.0), (15.0, 3.0, 15.0), "fc_bark"), B((2.4, 3.0, 2.0), (13.0, 6.0, 13.6), "fc_bark"), B((4.0, 6.0, 4.0), (11.6, 8.6, 11.0), "fc_bark"),
            B((5.6, 8.6, 5.6), (9.6, 10.0, 9.0), "fc_bark"), B((10.0, 0, 12.0), (14.0, 1.4, 15.6), "fc_bark"),
            B((9.0, 6.0, 8.0), (9.8, 20.0, 8.8), W, rot=("z", -22.5, (9.4, 6, 8.4))), B((8.4, 4.2, 7.6), (11.0, 6.4, 9.2), IR, rot=("z", -22.5, (9.4, 6, 8.4)))]
    slabs = [*[B((1.4, y, 3.0 + (k % 2)), (14.6, y + 2.2, 13.0 + (k % 2)), "fc_bark", faces=NS + UD) for k, y in enumerate((0, 2.2, 4.4, 6.6))],
             B((1.4, 0, 3.0), (1.8, 8.8, 14.0), "fc_log_end", faces=("west",)), B((14.2, 0, 3.0), (14.6, 8.8, 14.0), "fc_log_end", faces=("east",)),
             *[B((x, 0, 2.6), (x + 0.8, 9.4, 14.4), ROPE, faces=NS + UD) for x in (4.0, 11.0)]]
    block("bark_heap", "Tan Bark", [heap, slabs], shape=(1, 0, 1, 15, 10, 15), collide=False)

    # ---- a wayside shrine by the road, three cells tall: (0) a stepped stone plinth, candles, a jar of flowers, a bowl of
    # bread and a heap of pebbles left on its steps; (1) the niche on it: wooden posts and back, a carved saint in pale stone
    # on a little pedestal, hands folded, a candle burning either side; (2) the gabled shingle roof over it, barge boards,
    # a ridge board and an iron cross on the front gable
    FIG = "fc_figure"
    def flame(x, y, z, h=1.4, w=2.0):
        return [B((x - 0.14, y, z - 0.14), (x + 0.14, y + 0.6, z + 0.14), SOOT), *F.cross((x, y + 0.3, z), w * 0.7, h)]
    plinth = [B((1.0, 0, 1.0), (15.0, 2.4, 15.0), "fc_milestone"), B((1.0, 0, 1.0), (15.0, 0.6, 15.0), MOSS, faces=("up",)),
              B((2.4, 2.4, 2.4), (13.6, 5.0, 13.6), "fc_milestone"), B((3.8, 5.0, 3.8), (12.2, 16, 12.2), "fc_milestone"),
              B((3.2, 14.4, 3.2), (12.8, 16, 12.8), "fc_milestone"), B((3.8, 8.0, 3.7), (12.2, 8.6, 3.8), MOSS, faces=("north",)),
              B((1.6, 2.4, 1.6), (3.0, 4.6, 3.0), "wax"), *flame(2.3, 4.6, 2.3), B((12.8, 2.4, 1.8), (14.0, 4.0, 3.0), "wax"), *flame(13.4, 4.0, 2.4),
              B((4.4, 5.0, 2.8), (5.8, 6.8, 3.6), "wax"), *flame(5.1, 6.8, 3.2, 1.2, 1.6),
              B((9.0, 2.4, 1.4), (11.4, 4.6, 3.6), "slum_glass"), *F.cross((10.2, 4.4, 2.5), 2.6, 3.6, "fc_moss"), B((9.6, 6.6, 2.0), (10.8, 7.6, 3.0), "velvet_red"),
              B((5.4, 2.4, 1.4), (8.4, 3.4, 3.4), OAK), B((5.8, 3.4, 1.8), (8.0, 4.2, 3.0), "food", uv={"up": (0, 0, 3, 2), "north": (0, 0, 3, 1)}),
              B((11.8, 5.0, 2.8), (12.8, 5.6, 3.8), "fc_milestone"), B((12.0, 5.6, 3.0), (12.6, 6.0, 3.6), "fc_milestone"),
              *F.cross((0.8, 0.4, 13.0), 3.0, 4.0, "fc_moss"), *F.cross((14.6, 0.4, 8.0), 2.6, 3.4, "fc_moss")]
    niche = [B((2.0, 0, 2.0), (14.0, 1.4, 14.0), "fc_milestone"),
             B((2.6, 1.4, 12.4), (13.4, 16, 13.8), W), B((2.6, 1.4, 2.6), (4.0, 16, 4.0), W), B((12.0, 1.4, 2.6), (13.4, 16, 4.0), W),
             B((2.6, 1.4, 4.0), (3.4, 16, 12.4), W), B((12.6, 1.4, 4.0), (13.4, 16, 12.4), W), B((2.6, 14.6, 2.6), (13.4, 16, 4.0), W),
             B((3.4, 1.4, 12.2), (12.6, 14.6, 12.4), "velvet_red", faces=("north",)),
             B((5.8, 1.4, 6.8), (10.2, 3.0, 10.6), FIG), B((6.2, 3.0, 7.2), (9.8, 10.4, 10.0), FIG), B((5.8, 3.0, 7.0), (10.2, 4.4, 10.4), FIG),
             B((6.8, 7.4, 6.6), (9.2, 8.8, 7.2), FIG), B((6.6, 10.4, 7.4), (9.4, 13.2, 9.8), FIG), B((6.4, 11.6, 7.8), (9.6, 13.6, 10.2), FIG),
             B((6.0, 13.2, 9.6), (10.0, 14.2, 10.0), "gold"),
             B((4.0, 1.4, 4.4), (5.2, 4.2, 5.6), "wax"), *flame(4.6, 4.2, 5.0), B((10.8, 1.4, 4.4), (12.0, 3.6, 5.6), "wax"), *flame(11.4, 3.6, 5.0)]
    roof = [B((-1.4, 6.0, 0.4), (8.6, 7.2, 15.6), PINE, rot=("z", 45, (8, 6.6, 8))), B((7.4, 6.0, 0.4), (17.4, 7.2, 15.6), PINE, rot=("z", -45, (8, 6.6, 8))),
            B((-1.4, 7.2, 0.4), (8.6, 7.6, 15.6), "keep_shingle", faces=("up",), rot=("z", 45, (8, 6.6, 8))),
            B((7.4, 7.2, 0.4), (17.4, 7.6, 15.6), "keep_shingle", faces=("up",), rot=("z", -45, (8, 6.6, 8))),
            B((-1.0, 5.6, 0.0), (8.6, 6.4, 1.0), W, rot=("z", 45, (8, 6.6, 8))), B((7.4, 5.6, 0.0), (17.0, 6.4, 1.0), W, rot=("z", -45, (8, 6.6, 8))),
            B((7.0, 6.8, 0.0), (9.0, 8.0, 16.0), W),
            B((2.6, 0, 1.2), (13.4, 1.6, 2.0), W), B((4.2, 1.6, 1.2), (11.8, 3.2, 2.0), W), B((5.8, 3.2, 1.2), (10.2, 4.8, 2.0), W),
            B((7.4, 8.0, 0.2), (8.6, 12.6, 1.0), IR), B((6.0, 10.4, 0.2), (10.0, 11.4, 1.0), IR)]
    block("wayside_shrine", "Wayside Shrine", [plinth, niche, roof], shape=(1, 0, 1, 15, 16, 15), light=11)

    # ---- a kneeling bench before the shrine: a low plank on two feet worn pale where knees go, a rail in front to rest the
    # hands on, a folded sack for a cushion
    kneeler = [B((1.6, 0, 5.0), (3.0, 3.0, 11.0), OAK), B((13.0, 0, 5.0), (14.4, 3.0, 11.0), OAK), B((1.0, 3.0, 6.0), (15.0, 4.2, 11.0), OAK),
               B((4.0, 4.2, 7.0), (12.0, 4.8, 10.4), "slum_sacking"), B((1.6, 0, 1.4), (2.8, 10.0, 2.6), OAK), B((13.2, 0, 1.4), (14.4, 10.0, 2.6), OAK),
               B((1.0, 10.0, 0.8), (15.0, 11.2, 3.2), OAK), B((2.8, 3.0, 1.6), (13.2, 3.8, 2.4), OAK)]
    block("kneeler", "Kneeling Bench", [kneeler], shape=(1, 0, 1, 15, 11, 11), collide=False)

    # ---- a lantern on a tent pole: (0) the pole's foot, staked and roped; (1) its head with a crook and a lantern hung from it
    pfoot = [B((7.2, 0, 7.2), (8.8, 16, 8.8), OAK), B((6.6, 0, 6.6), (9.4, 1.0, 9.4), "slum_mud"), B((7.0, 9.0, 7.0), (9.0, 9.8, 9.0), ROPE),
             B((8.8, 0, 7.7), (14.0, 0.6, 8.3), ROPE), B((13.4, 0, 7.4), (14.6, 2.0, 8.6), OAK)]
    phead = [B((7.2, 0, 7.2), (8.8, 14.0, 8.8), OAK), B((7.4, 12.6, 3.0), (8.6, 13.6, 8.8), IR), B((7.8, 10.4, 3.4), (8.2, 12.6, 3.8), IR),
             B((6.0, 5.4, 2.0), (10.0, 6.0, 5.2), BLK), B((6.4, 6.0, 2.4), (9.6, 9.4, 4.8), "slum_glass"), B((7.0, 6.2, 3.0), (9.0, 8.8, 4.2), "ember"),
             B((6.0, 9.4, 2.0), (10.0, 10.0, 5.2), BLK), B((7.2, 10.0, 3.0), (8.8, 10.6, 4.2), BLK)]
    block("pole_lantern", "Tent Pole Lantern", [pfoot, phead], shape=(7.2, 0, 7.2, 8.8, 16, 8.8), light=14, collide=False)

    # ---- milestones: (0) a squat rounded stone, the city's crown and the miles cut in its face, moss at its foot; (1) an
    # older one leaning, its face worn, lichen up it
    def stone(tilt):
        r = ("x", tilt, (8, 0, 8)) if tilt else None
        return [B((4.0, 0, 5.4), (12.0, 9.0, 10.6), "fc_milestone", rot=r),
                B((4.0, 0.6, 5.3), (12.0, 9.0, 5.4), "fc_milestone_face", faces=("north",), rot=r, uv={"north": (0, 2, 16, 16)}),
                B((4.6, 9.0, 5.6), (11.4, 11.0, 10.4), "fc_milestone", rot=r), B((5.6, 11.0, 5.8), (10.4, 12.2, 10.2), "fc_milestone", rot=r),
                B((6.8, 12.2, 6.2), (9.2, 12.8, 9.8), "fc_milestone", rot=r)]
    plain = stone(0) + [B((3.0, 0, 4.4), (13.0, 0.8, 11.6), MOSS), B((3.6, 0.8, 9.6), (6.0, 2.6, 11.2), MOSS), *F.cross((3.2, 0.4, 4.0), 3.0, 3.6, "fc_moss"),
                        *F.cross((12.6, 0.4, 11.6), 2.6, 3.0, "fc_moss")]
    old = stone(22.5) + [B((2.6, 0, 3.6), (13.4, 1.0, 12.4), MOSS), B((9.0, 1.0, 4.2), (12.4, 2.4, 6.4), MOSS), *F.cross((4.0, 0.6, 3.6), 3.0, 4.4, "fc_moss")]
    block("milestone", "Milestone", [plain, old], shape=(4, 0, 5, 12, 13, 11))
