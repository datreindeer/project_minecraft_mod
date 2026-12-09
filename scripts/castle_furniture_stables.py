"""The city stables' own pieces (docs/capital-plan.md, "Stables: bygget"): a loose box's half door, the manger, a saddle
horse with its saddle, harness on its pegs, the farrier's shoeing stocks and his board of shoes, the clock in the gate
tower, the midden kept tidy in its pen, a coach, the grooms' kit of brushes, and horse rugs on their rail.

Everything faces north (front to z = 0, its back against a wall at z = 16)."""
import math

from castle_furniture_arcane import _tex
from castle_furniture_hall import flat
from PIL import Image

NS, WE, UD = ("north", "south"), ("west", "east"), ("up", "down")


def _dial():
    """A 32 x 32 clock face: cream enamel, a ring of roman hour marks, a gilt chapter ring, the hands at ten past ten; cut
    into four 16 x 16 quarters (0 top left, 1 top right, 2 bottom left, 3 bottom right)."""
    img = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    px = img.load()
    for y in range(32):
        for x in range(32):
            dx, dy = x - 15.5, y - 15.5
            r = math.hypot(dx, dy)
            if r > 15.6:
                continue
            c = (232, 222, 192)
            if r > 14.2:
                c = (196, 150, 58)                                              # the gilt rim
            elif r > 13.4:
                c = (120, 88, 34)
            elif 10.4 < r < 13.4:
                a = (math.degrees(math.atan2(dx, -dy)) + 360) % 360
                if min(a % 30, 30 - a % 30) < 4.2:
                    c = (40, 34, 30)                                            # the hour marks
                elif min(a % 6, 6 - a % 6) < 0.9 and r > 12.6:
                    c = (110, 96, 80)
            elif r < 2.0:
                c = (196, 150, 58)
            px[x, y] = c + (255,)
    for ang, length, w in ((-60, 7.0, 1.1), (60, 10.5, 0.7)):                    # the hands: hour at ten, minute at two
        for t in range(0, 110):
            s = t / 10
            if s > length:
                break
            x = 15.5 + math.sin(math.radians(ang)) * s
            y = 15.5 - math.cos(math.radians(ang)) * s
            for ox in (-w, 0, w):
                for oy in (-w, 0, w):
                    xi, yi = int(round(x + ox)), int(round(y + oy))
                    if 0 <= xi < 32 and 0 <= yi < 32 and math.hypot(xi - 15.5, yi - 15.5) < 13.4:
                        px[xi, yi] = (22, 20, 24, 255)
    return [img.crop((qx * 16, qy * 16, qx * 16 + 16, qy * 16 + 16)) for qy in (0, 1) for qx in (0, 1)]


def _textures():
    d = _dial()
    t = {f"stables_dial_{i}": d[i] for i in range(4)}
    t["stables_dung"] = _tex(lambda x, y, r: (74, 56, 36) if (x * 3 + y * 7) % 9 > 2 else (96, 74, 44) if (x + y) % 4 else (150, 128, 70), 2301, 6)
    t["stables_rug_red"] = _tex(lambda x, y, r: (196, 150, 58) if y in (1, 14) else (128, 30, 34) if (x + y) % 5 else (110, 24, 28), 2302, 3)
    t["stables_rug_grey"] = _tex(lambda x, y, r: (52, 60, 92) if y in (2, 3, 12, 13) else (150, 144, 128) if (x * 2 + y) % 6 else (130, 124, 110), 2303, 3)
    t["stables_lacquer"] = _tex(lambda x, y, r: (34, 30, 34) if (x + y * 3) % 11 else (58, 52, 56), 2304, 2)
    t["stables_canvas"] = _tex(lambda x, y, r: (176, 160, 122) if (x + y) % 3 else (156, 140, 104), 2305, 3)
    return t


def register(F):
    F.mats.update(_textures())
    OAK, W, PINE, IR, BLK, STEEL, GOLD = "oak", "walnut", "pine", "iron", "black_steel", "steel", "gold"
    LEA, STRAW, ROPE, LAC = "leather", "straw", "keep_rope", "stables_lacquer"
    B = F.box

    def block(bid, name, parts, **kw):
        F.block("castle_stables_" + bid, name, [flat(p) for p in parts], **kw)

    # ---- the loose box's half door, in the line of the stall boards (thin across x, running along z like castle_stall):
    # the lower leaf of boards with a Z brace, its strap hinges and the bolt, an iron grille over it under the stall's top
    # rail, a hay net hung on the inside
    door = [B((7, 0, 0), (9, 1.2, 16), W), B((7.3, 1.2, 0.4), (8.7, 10.6, 15.6), OAK),
            B((7.0, 1.2, 0), (9.0, 10.6, 1.4), W), B((7.0, 1.2, 14.6), (9.0, 10.6, 16), W), B((6.8, 10.6, 0), (9.2, 12, 16), W),
            B((7.1, 2.4, 1.4), (8.9, 3.6, 14.6), W), B((7.1, 8.4, 1.4), (8.9, 9.6, 14.6), W),
            B((7.15, 5.2, 1.0), (8.85, 6.4, 15.0), W, rot=("x", 22.5, (8, 5.8, 8))),
            B((6.9, 2.6, 0.6), (9.1, 3.4, 6.0), BLK), B((6.9, 8.6, 0.6), (9.1, 9.4, 6.0), BLK),          # the strap hinges at the post end
            B((6.7, 6.2, 12.4), (7.0, 7.2, 15.2), BLK), B((6.5, 6.4, 13.0), (6.7, 7.0, 13.6), STEEL),      # the bolt and its knob
            *[B((7.7, 12, z), (8.3, 19.6, z + 0.6), IR) for z in (1.3, 4.5, 7.7, 10.9, 14.1)],
            B((7.4, 19.6, 0), (8.6, 20.6, 16), IR), B((7.5, 15.8, 0), (8.5, 16.3, 16), IR),
            B((9.0, 9.0, 5.0), (10.8, 13.0, 9.0), ROPE), B((9.1, 9.6, 5.4), (10.6, 12.6, 8.6), STRAW)]   # the hay net on the inside
    block("box_door", "Loose Box Half Door", [door], shape=(6.5, 0, 0, 9.5, 16, 16), collide=False)

    # ---- the manger: a stout oak box on two brackets along the back wall at a horse's chest, oats and chaff in it, an
    # iron tie ring on the wall over its end, a salt lick in its holder
    mang = [B((0.5, 6, 9), (15.5, 7.2, 16), OAK), B((0.5, 7.2, 9), (15.5, 11, 10.4), OAK), B((0.5, 7.2, 9), (1.8, 11, 16), W), B((14.2, 7.2, 9), (15.5, 11, 16), W),
            B((0.3, 10.6, 8.8), (15.7, 11.4, 10.6), W),                                                        # the worn rim
            B((1.8, 7.2, 10.4), (14.2, 9.8, 16), "work_grain"), B((3.0, 9.8, 11.4), (9.0, 10.2, 15.0), STRAW),
            B((2, 0, 14), (3.4, 6, 16), W), B((12.6, 0, 14), (14, 6, 16), W),
            B((2.1, 1.8, 10.6), (3.3, 3.0, 14.4), W, rot=("x", -45, (2.7, 2.4, 14))), B((12.7, 1.8, 10.6), (13.9, 3.0, 14.4), W, rot=("x", -45, (13.3, 2.4, 14))),
            B((7.4, 12.6, 15.2), (8.6, 13.8, 16), BLK), B((7.0, 10.8, 14.6), (9.0, 11.3, 15.4), IR), B((7.0, 11.3, 14.6), (7.4, 12.9, 15.4), IR),
            B((8.6, 11.3, 14.6), (9.0, 12.9, 15.4), IR), B((7.4, 12.6, 14.6), (8.6, 12.9, 15.4), IR),
            B((11.6, 11.4, 14.4), (14.0, 13.6, 16), BLK), B((12.0, 11.8, 14.0), (13.6, 13.4, 15.6), "keep_plaster")]   # the salt lick
    block("manger", "Manger", [mang], shape=(0.5, 0, 9, 15.5, 11.4, 16))

    # ---- the saddle horse: a trestle of oak (splayed legs at each end, a rounded ridge) with (0) a riding saddle on its
    # cloth, the stirrups run up, a bridle over the end; (1) a draught horse's collar and pad with the hames, traces hung
    def trestle():
        els = [B((0.8, 10, 7.2), (15.2, 12.2, 8.8), OAK), B((1.2, 12.2, 7.5), (14.8, 12.6, 8.5), OAK)]
        for x in (1.5, 13.0):
            els += [B((x, 0, 4.0), (x + 1.5, 10.6, 5.4), W, rot=("x", -22.5, (x, 10, 8))), B((x, 0, 10.6), (x + 1.5, 10.6, 12.0), W, rot=("x", 22.5, (x, 10, 8))),
                    B((x, 3.0, 5.0), (x + 1.5, 4.0, 11.0), W)]
        return els

    def stir(z):
        return [B((7.6, 4.8, z - 0.15), (8.4, 9.8, z + 0.15), LEA), B((6.8, 3.0, z - 0.4), (9.2, 3.5, z + 0.4), STEEL),
                B((6.8, 3.5, z - 0.3), (7.2, 5.0, z + 0.3), STEEL), B((8.8, 3.5, z - 0.3), (9.2, 5.0, z + 0.3), STEEL)]
    saddle = trestle() + [B((3.4, 12.2, 3.4), (12.6, 12.7, 12.6), "velvet_blue"), B((3.4, 7.6, 3.2), (12.6, 12.4, 3.7), "velvet_blue"), B((3.4, 7.6, 12.3), (12.6, 12.4, 12.8), "velvet_blue"),
                          B((3.3, 7.6, 3.1), (12.7, 8.2, 3.8), GOLD), B((3.3, 7.6, 12.2), (12.7, 8.2, 12.9), GOLD),
                          B((4.4, 12.7, 4.6), (11.6, 13.6, 11.4), LEA), B((4.0, 13.6, 5.4), (6.0, 15.6, 10.6), LEA), B((3.4, 15.0, 6.6), (4.6, 16.4, 9.4), LEA),   # seat, pommel
                          B((10.0, 13.6, 4.8), (12.4, 16.0, 11.2), LEA), B((12.0, 15.4, 4.6), (12.6, 16.4, 11.4), GOLD),                                    # the cantle
                          B((5.6, 8.6, 3.6), (10.4, 12.7, 4.1), LEA), B((5.6, 8.6, 11.9), (10.4, 12.7, 12.4), LEA),                                          # the flaps
                          *stir(4.0), *stir(12.0),
                          B((14.8, 6.0, 7.2), (15.4, 12.6, 7.6), LEA), B((14.8, 6.0, 8.4), (15.4, 12.6, 8.8), LEA), B((14.6, 5.4, 6.8), (15.6, 6.2, 9.2), STEEL)]   # a bridle over the end
    collar = trestle() + [B((5.0, 12.4, 6.2), (11.0, 13.6, 9.8), "wool_grey"),                                                        # the pad
                          B((2.6, 6.0, 5.6), (4.6, 18.0, 10.4), LEA), B((11.4, 6.0, 5.6), (13.4, 18.0, 10.4), LEA),                      # the collar's sides
                          B((2.6, 18.0, 5.6), (13.4, 20.4, 10.4), LEA), B((4.6, 6.0, 5.8), (11.4, 7.6, 10.2), LEA),
                          B((2.2, 7.0, 7.2), (2.8, 20.8, 8.8), "pine"), B((13.2, 7.0, 7.2), (13.8, 20.8, 8.8), "pine"),                  # the hames
                          B((2.0, 20.4, 7.4), (3.0, 22.0, 8.6), GOLD), B((13.0, 20.4, 7.4), (14.0, 22.0, 8.6), GOLD),
                          B((2.2, 1.0, 7.6), (2.8, 10.0, 8.4), ROPE), B((13.2, 1.0, 7.6), (13.8, 10.0, 8.4), ROPE),                      # the traces hung down
                          B((1.6, 0, 6.6), (3.4, 1.0, 10.4), ROPE), B((12.6, 0, 6.6), (14.4, 1.0, 10.4), ROPE)]
    block("saddle_horse", "Saddle Horse", [saddle, collar], shape=(1, 0, 3, 15, 15, 13))

    # ---- harness on its pegs: an oak rail of turned pegs on the wall with (0) a horse collar and its hames, (1) two
    # bridles with their bits and the reins coiled, (2) a breast harness and a lead rope coiled
    rail = [B((0, 12.6, 14.6), (16, 14.6, 16), OAK), *[B((x, 13.0, 12.2), (x + 1.2, 14.2, 14.6), W) for x in (2.4, 7.4, 12.4)],
            *[B((x - 0.2, 12.8, 11.8), (x + 1.4, 14.4, 12.4), W) for x in (2.4, 7.4, 12.4)]]
    peg0 = rail + [B((3.0, 3.0, 12.4), (5.0, 12.8, 14.4), LEA), B((11.0, 3.0, 12.4), (13.0, 12.8, 14.4), LEA), B((3.0, 12.4, 12.4), (13.0, 14.0, 14.4), LEA),
                   B((5.0, 3.0, 12.6), (11.0, 4.6, 14.2), LEA), B((4.0, 4.6, 12.8), (12.0, 12.4, 13.8), "wool_grey", faces=("north",)),
                   B((2.6, 2.4, 13.0), (3.2, 14.6, 13.8), "pine"), B((12.8, 2.4, 13.0), (13.4, 14.6, 13.8), "pine"),
                   B((2.4, 14.6, 13.0), (3.4, 15.6, 13.8), GOLD), B((12.6, 14.6, 13.0), (13.6, 15.6, 13.8), GOLD)]

    def bridle(x):
        return [B((x - 1.2, 11.8, 12.0), (x + 1.2, 12.4, 12.6), LEA), B((x - 1.3, 4.6, 12.0), (x - 0.8, 12.0, 12.6), LEA), B((x + 0.8, 4.6, 12.0), (x + 1.3, 12.0, 12.6), LEA),
                B((x - 1.3, 9.4, 11.9), (x + 1.3, 9.9, 12.5), LEA), B((x - 1.3, 6.6, 11.9), (x + 1.3, 7.1, 12.5), LEA), B((x - 0.3, 9.2, 11.7), (x + 0.3, 10.1, 11.9), GOLD),
                B((x - 1.8, 4.0, 11.9), (x + 1.8, 4.6, 12.6), STEEL), B((x - 2.0, 3.6, 11.8), (x - 1.6, 5.0, 12.7), STEEL), B((x + 1.6, 3.6, 11.8), (x + 2.0, 5.0, 12.7), STEEL)]
    peg1 = rail + bridle(3.0) + bridle(8.0) + [B((11.2, 6.0, 12.6), (14.4, 12.6, 13.4), LEA), B((11.6, 6.6, 12.2), (14.0, 12.0, 12.6), LEA, faces=("north",)),
                                              B((11.0, 5.4, 12.4), (14.6, 6.4, 13.6), LEA)]
    peg2 = rail + [B((2.0, 7.0, 12.6), (14.0, 8.4, 13.6), LEA), B((2.6, 7.4, 12.4), (13.4, 8.0, 12.6), GOLD),
                   B((2.6, 8.4, 12.8), (3.4, 12.6, 13.4), LEA), B((12.6, 8.4, 12.8), (13.4, 12.6, 13.4), LEA),
                   B((7.6, 3.0, 12.6), (8.4, 12.6, 13.4), LEA), B((6.6, 2.4, 12.4), (9.4, 3.4, 13.6), "stables_rug_red"),
                   B((11.0, 2.0, 12.4), (14.4, 9.0, 13.6), ROPE), B((11.6, 2.6, 12.2), (13.8, 8.4, 12.4), ROPE, faces=("north",))]
    block("harness_pegs", "Harness Pegs", [peg0, peg1, peg2], shape=(0, 2, 11.5, 16, 16, 16), collide=False)

    # ---- the farrier's shoeing stocks, along x a cell each end (slim posts and rails, not a box): (0) the west end with
    # its two posts, the head yoke and the halter ring; (1) the east end, two posts, the foot rest and the tail bar; the
    # side rails run between them at the horse's flank and its back, a belly band of canvas slung under
    def stocks(east):
        els = []
        x0 = 13.0 if east else 1.0
        for z in (1.0, 13.0):
            els += [B((x0, 0, z), (x0 + 2.2, 24, z + 2.2), W), B((x0 - 0.3, 0, z - 0.3), (x0 + 2.5, 1.2, z + 2.5), BLK),
                    B((x0 - 0.2, 24, z - 0.2), (x0 + 2.4, 25, z + 2.4), OAK)]
        for z in (1.2, 13.2):                                                          # the side rails at the flank and the back
            els += [B((0, 11.4, z), (16, 13.2, z + 1.8), OAK), B((0, 21.4, z), (16, 23.2, z + 1.8), OAK)]
        els += [B((x0 + 0.2, 23.0, 3.2), (x0 + 2.0, 24.6, 12.8), OAK)]                  # the cross head
        els += [B((0, 9.0, 3.2), (16, 9.4, 12.8), "stables_canvas", faces=UD), B((0, 9.0, 3.0), (16, 11.4, 3.2), "stables_canvas", faces=NS),
                B((0, 9.0, 12.8), (16, 11.4, 13.0), "stables_canvas", faces=NS)]
        if not east:
            els += [B((x0 + 0.4, 15.0, 6.0), (x0 + 1.8, 19.0, 10.0), OAK), B((x0 + 2.2, 16.4, 7.4), (x0 + 3.0, 17.6, 8.6), BLK),
                    B((x0 + 2.6, 15.0, 7.2), (x0 + 3.2, 18.0, 8.8), IR)]                 # the yoke and the halter ring
        else:
            els += [B((x0 - 4.0, 5.0, 12.4), (x0 + 0.4, 6.4, 14.6), OAK), B((x0 - 3.6, 6.4, 12.6), (x0 - 1.0, 7.2, 14.4), LEA),   # the foot rest
                    B((x0 + 0.4, 15.0, 3.2), (x0 + 1.8, 16.4, 12.8), W)]                # the tail bar
        return els
    block("shoeing_stocks", "Shoeing Stocks", [stocks(False), stocks(True)], shape=(0, 0, 1, 16, 16, 15), collide=False)

    # ---- the farrier's board: a plank on the wall with rows of shoes on their nails (big for the drays, small for the
    # ponies), the tongs and the rasp hung on hooks, the lucky shoe over it all, points up
    def shoe(x, y, s, mat=STEEL):
        return [B((x, y, 14.6), (x + 0.7 * s, y + 3.0 * s, 15.3), mat), B((x + 2.3 * s, y, 14.6), (x + 3.0 * s, y + 3.0 * s, 15.3), mat),
                B((x, y + 2.4 * s, 14.6), (x + 3.0 * s, y + 3.2 * s, 15.3), mat), B((x + 1.2 * s, y + 1.4 * s, 14.4), (x + 1.8 * s, y + 2.0 * s, 14.6), BLK)]
    board = [B((0.5, 2.0, 15.2), (15.5, 15.0, 16), PINE), B((0.5, 14.4, 14.8), (15.5, 15.4, 16), W), B((0.5, 1.6, 14.8), (15.5, 2.4, 16), W)]
    for i, x in enumerate((1.4, 5.0, 8.6)):
        board += shoe(x, 9.6, 1.0) + shoe(x + 0.4, 5.0, 0.8, IR)
    board += [B((12.4, 3.0, 14.2), (13.0, 13.0, 14.8), BLK), B((13.6, 3.0, 14.2), (14.2, 13.0, 14.8), BLK), B((12.2, 11.6, 14.0), (14.4, 12.4, 14.8), STEEL),   # the tongs
              B((1.8, 2.6, 14.4), (10.8, 3.6, 14.9), STEEL), B((10.8, 2.8, 14.4), (12.0, 3.4, 14.9), W)]                                                       # the rasp
    board += shoe(6.2, 15.4, 1.2, GOLD)
    block("horseshoe_board", "Farrier's Board", [board], shape=(0.5, 1.5, 14, 15.5, 16, 16), collide=False)

    # ---- the gate tower's clock, two by two on the wall: the enamel face quartered, a stone-grey bezel round it, the
    # boss of the hands where the four quarters meet (0 top left, 1 top right, 2 bottom left, 3 bottom right)
    def quarter(i):
        right, low = i % 2 == 1, i >= 2
        els = [B((0, 0, 15.0), (16, 16, 15.6), f"stables_dial_{i}", faces=("north",), uv={"north": (0, 0, 16, 16)}),
               B((0, 0, 15.6), (16, 16, 16), W, faces=("south",))]
        cx, cy = (16 if right else 0), (16 if low else 0)   # the dial's middle: toward the viewer's centre (a north face shows +x on the left)
        els.append(B((max(0, cx - 1.2), max(0, cy - 1.2), 14.4), (min(16, cx + 1.2), min(16, cy + 1.2), 15.0), GOLD))   # the boss
        return els
    block("clock", "Stable Clock", [quarter(i) for i in range(4)], shape=(0, 0, 15, 16, 16, 16), collide=False)

    # ---- the midden in its pen, kept tidy: boards on posts round three sides, the heap squared off and capped with clean
    # straw, (0) the fork stood in it, (1) a run of the pen with a lower heap and a broom leant on the boards
    def pen(front_board):
        els = [B((0, 0, 14.6), (16, 7.0, 16), W), *[B((x, 0, 14.0), (x + 1.6, 8.4, 16), OAK) for x in (0, 14.4)],
               B((0, 6.6, 14.2), (16, 7.4, 16), OAK)]
        if front_board:
            els += [B((0, 0, 0), (16, 3.0, 1.2), W), B((0, 2.6, 0), (16, 3.4, 1.4), OAK)]
        return els
    heap0 = pen(True) + [B((1, 0, 1.2), (15, 4.0, 14.6), "stables_dung"), B((2, 4.0, 2.4), (14, 6.6, 14.0), "stables_dung"), B((3.6, 6.6, 4.0), (12.4, 8.0, 13.0), "stables_dung"),
                         B((4.0, 8.0, 5.0), (11.0, 8.6, 11.6), STRAW), B((2.4, 6.6, 3.0), (6.0, 7.0, 6.0), STRAW),
                         B((9.6, 8.0, 7.4), (10.4, 21.0, 8.2), PINE, rot=("x", 22.5, (10, 8, 7.8))), B((8.6, 6.0, 7.2), (11.4, 8.4, 7.6), STEEL, rot=("x", 22.5, (10, 8, 7.8))),
                         *[B((x, 3.6, 7.2), (x + 0.4, 6.0, 7.6), STEEL, rot=("x", 22.5, (10, 8, 7.8))) for x in (8.6, 9.6, 10.6)]]
    heap1 = pen(True) + [B((1, 0, 1.2), (15, 3.4, 14.6), "stables_dung"), B((2.4, 3.4, 4.0), (13.6, 5.0, 14.0), "stables_dung"), B((3.0, 5.0, 6.0), (10.0, 5.6, 12.0), STRAW),
                         B((13.0, 0, 12.6), (13.8, 14.0, 13.4), PINE, rot=("x", -22.5, (13.4, 0, 13))), B((12.0, 0, 11.4), (14.8, 3.4, 13.0), STRAW, rot=("x", -22.5, (13.4, 0, 13)))]
    block("manure", "Tidy Midden", [heap0, heap1], shape=(0, 0, 0, 16, 9, 16))

    # ---- the coach, two cells long looking north: (0) the body (black lacquer panels lined in gilt, the door with its
    # window and the city's lozenge, the roof rail and a trunk, the big rear wheels, the boot); (1) the fore-carriage (the
    # small front wheels, the driver's box on its irons with a red cushion, the footboard, a lamp each side, the pole)
    def wheel(x0, cz, cy, r):
        x1 = x0 + 1.4
        els = [B((x0, cy - r, cz - 1.0), (x1, cy - r + 1.2, cz + 1.0), W), B((x0, cy + r - 1.2, cz - 1.0), (x1, cy + r, cz + 1.0), W),
               B((x0, cy - 1.0, cz - r), (x1, cy + 1.0, cz - r + 1.2), W), B((x0, cy - 1.0, cz + r - 1.2), (x1, cy + 1.0, cz + r), W)]
        k = r * 0.72
        for dy, dz in ((k, k), (k, -k), (-k, k), (-k, -k)):
            els.append(B((x0, cy + dy - 0.9, cz + dz - 0.9), (x1, cy + dy + 0.9, cz + dz + 0.9), W))
        els += [B((x0 + 0.3, cy - r + 1, cz - 0.4), (x1 - 0.3, cy + r - 1, cz + 0.4), OAK),
                B((x0 + 0.3, cy - 0.4, cz - r + 1), (x1 - 0.3, cy + 0.4, cz + r - 1), OAK),
                B((x0 + 0.3, cy - r + 1, cz - 0.4), (x1 - 0.3, cy + r - 1, cz + 0.4), OAK, rot=("x", 45, (x0, cy, cz))),
                B((x0 + 0.3, cy - r + 1, cz - 0.4), (x1 - 0.3, cy + r - 1, cz + 0.4), OAK, rot=("x", -45, (x0, cy, cz))),
                B((x0 - 0.3, cy - 1.4, cz - 1.4), (x1 + 0.3, cy + 1.4, cz + 1.4), BLK),
                B((x0 - 0.1, cy - r - 0.2, cz - 1.0), (x1 + 0.1, cy - r + 0.2, cz + 1.0), IR)]
        return els
    body = [B((2.6, 7.0, 1.0), (13.4, 24.0, 15.0), LAC),
            B((2.4, 7.0, 0.8), (13.6, 8.0, 15.2), GOLD), B((2.4, 23.6, 0.8), (13.6, 24.4, 15.2), GOLD),
            B((2.2, 24.4, 0.6), (13.8, 25.4, 15.4), LAC),                                                       # the roof
            *[B((x, 25.4, 1.0), (x + 0.6, 27.0, 15.0), BLK) for x in (2.6, 12.8)], B((2.6, 26.4, 1.0), (13.4, 27.0, 1.6), BLK), B((2.6, 26.4, 14.4), (13.4, 27.0, 15.0), BLK),
            B((4.0, 25.4, 5.0), (11.0, 28.4, 11.0), LEA), B((4.0, 28.4, 5.0), (11.0, 28.8, 11.0), BLK),          # a trunk on the roof
            B((2.2, 11.0, 5.4), (2.6, 21.6, 10.6), "velvet_red"), B((13.4, 11.0, 5.4), (13.8, 21.6, 10.6), "velvet_red"),      # the doors
            B((2.0, 16.4, 6.2), (2.6, 20.8, 9.8), "street_glass"), B((13.4, 16.4, 6.2), (14.0, 20.8, 9.8), "street_glass"),     # their windows
            B((2.0, 12.0, 7.0), (2.4, 15.0, 9.0), "velvet_blue"), B((13.6, 12.0, 7.0), (14.0, 15.0, 9.0), "velvet_blue"),      # the lozenge
            B((1.9, 13.0, 7.6), (2.2, 14.0, 8.4), GOLD), B((13.8, 13.0, 7.6), (14.1, 14.0, 8.4), GOLD),
            B((1.8, 13.8, 10.0), (2.2, 14.4, 11.2), GOLD), B((13.8, 13.8, 10.0), (14.2, 14.4, 11.2), GOLD),           # the handles
            B((2.0, 8.0, 5.2), (2.4, 21.8, 5.6), GOLD), B((2.0, 8.0, 10.4), (2.4, 21.8, 10.8), GOLD),
            B((13.6, 8.0, 5.2), (14.0, 21.8, 5.6), GOLD), B((13.6, 8.0, 10.4), (14.0, 21.8, 10.8), GOLD),
            B((3.6, 5.6, 14.8), (12.4, 11.0, 18.0), LAC), B((3.4, 10.6, 14.6), (12.6, 11.4, 18.2), GOLD),        # the boot behind
            B((4.0, 4.6, 2.0), (12.0, 6.0, 14.0), BLK),                                                         # the perch under the body
            B((1.6, 5.6, 9.6), (14.4, 6.6, 10.6), BLK)]                                                         # the rear axle
    body += wheel(0.2, 10.1, 6.4, 6.4) + wheel(14.4, 10.1, 6.4, 6.4)
    fore = [B((4.0, 4.6, 0.0), (12.0, 6.0, 16.0), BLK), B((1.8, 3.8, 9.2), (14.2, 4.8, 10.2), BLK),             # the perch, the front axle
            B((4.6, 6.0, 9.0), (5.4, 15.0, 10.0), BLK), B((10.6, 6.0, 9.0), (11.4, 15.0, 10.0), BLK),          # the box's irons
            B((3.6, 15.0, 6.4), (12.4, 16.4, 14.0), LAC), B((3.4, 16.4, 9.0), (12.6, 17.4, 13.8), "velvet_red"),
            B((3.6, 16.4, 13.0), (12.4, 21.0, 14.0), LAC), B((3.4, 20.6, 12.8), (12.6, 21.4, 14.2), GOLD),       # the seat's back
            B((3.6, 11.0, 3.6), (12.4, 12.0, 7.0), W, rot=("x", -22.5, (8, 12, 7))),                           # the footboard
            B((3.6, 12.0, 6.6), (12.4, 15.0, 7.2), LAC),
            B((2.2, 15.0, 13.4), (2.8, 19.0, 14.0), BLK), B((13.2, 15.0, 13.4), (13.8, 19.0, 14.0), BLK),
            B((1.4, 18.4, 12.6), (3.4, 21.6, 14.6), "street_glass"), B((12.6, 18.4, 12.6), (14.6, 21.6, 14.6), "street_glass"),   # the lamps
            B((1.2, 21.6, 12.4), (3.6, 22.2, 14.8), BLK), B((12.4, 21.6, 12.4), (14.8, 22.2, 14.8), BLK),
            B((7.2, 3.4, -16.0), (8.8, 4.6, 6.0), W), B((6.6, 3.0, -16.0), (9.4, 4.0, -15.0), BLK)]             # the pole, down
    fore += wheel(0.6, 9.7, 4.6, 4.6) + wheel(14.0, 9.7, 4.6, 4.6)
    block("carriage", "Coach", [body, fore], shape=(1, 0, 1, 15, 16, 16))

    # ---- the grooms' kit: a staved bucket of water with a sponge, the wooden tray of brushes beside it (the dandy brush,
    # the body brush, the curry comb, the hoof pick), a folded cloth
    kit = [B((1.5, 0, 6.5), (7.5, 6.5, 12.5), "keep_stave_v"), B((1.2, 1.0, 6.2), (7.8, 1.6, 12.8), IR), B((1.2, 5.0, 6.2), (7.8, 5.6, 12.8), IR),
           B((2.2, 5.8, 7.2), (6.8, 6.0, 11.8), "keep_water", faces=("up",)), B((3.0, 5.6, 8.2), (5.4, 7.0, 10.6), "street_hay"),
           B((1.2, 5.4, 9.2), (1.6, 9.0, 9.8), IR), B((7.4, 5.4, 9.2), (7.8, 9.0, 9.8), IR), B((1.2, 8.6, 9.2), (7.8, 9.0, 9.8), IR),
           B((8.6, 0, 3.0), (15.0, 2.6, 13.0), PINE), B((8.4, 2.6, 2.8), (15.2, 3.0, 13.2), W),
           B((11.4, 2.6, 3.4), (12.2, 6.0, 12.6), W),                                                         # the tray's handle board
           B((9.2, 2.6, 4.0), (11.0, 4.0, 8.0), W), B((9.4, 2.0, 4.2), (10.8, 2.6, 7.8), STRAW),
           B((12.6, 2.6, 4.0), (14.6, 3.8, 8.6), LEA), B((12.8, 2.0, 4.2), (14.4, 2.6, 8.4), "soot"),
           B((9.2, 2.6, 9.0), (11.0, 3.6, 12.0), STEEL), B((12.8, 2.6, 9.6), (14.2, 3.2, 12.4), STEEL),
           B((2.0, 0, 1.4), (7.0, 0.8, 5.0), "stables_rug_grey")]
    block("grooming", "Grooming Kit", [kit], shape=(1, 0, 1.5, 15, 9, 13), collide=False)

    # ---- horse rugs over a rail on the wall: an oak rail on iron brackets, (0) the royal stable's madder rug with its
    # gilt border hung over it, (1) a grey wool rug with blue bars and a sweat scraper on a hook
    def rugs(mat, scraper):
        els = [B((0, 11.0, 11.0), (16, 12.6, 12.6), OAK), *[B((x, 10.0, 11.6), (x + 1.0, 11.0, 16), BLK) for x in (1.0, 14.0)],
               *[B((x, 10.0, 14.6), (x + 1.0, 14.0, 16), BLK) for x in (1.0, 14.0)],
               B((0.4, 12.6, 10.6), (15.6, 13.2, 13.0), mat), B((0.4, 3.0, 10.4), (15.6, 12.6, 11.0), mat), B((0.4, 4.0, 12.6), (15.6, 12.6, 13.2), mat),
               B((0.6, 2.4, 10.3), (15.4, 3.0, 10.9), mat)]
        if scraper:
            els += [B((6.6, 1.0, 9.8), (9.4, 7.0, 10.3), GOLD), B((7.6, 7.0, 9.9), (8.4, 9.4, 10.3), W)]
        return els
    block("rug_rail", "Horse Rug Rail", [rugs("stables_rug_red", False), rugs("stables_rug_grey", True)], shape=(0, 2, 10, 16, 14, 16), collide=False)
