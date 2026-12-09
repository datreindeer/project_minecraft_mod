"""The city guard's barracks' own pieces (docs/capital-plan.md, "Barracks: bygget"): a soldier's footlocker at a bunk's
foot (plain, or with his helmet and folded cloak on the lid), the kit pegs over it (helmet, black cloak, sword on its belt;
or a crossbow and a quiver), the duty roster on the wall of the guard room, the flag mast in the drill yard with the guard's
black flag, and the portcullis drawn up into the gate passage's vault.

Everything faces north (front to z = 0, its back against a wall at z = 16)."""
from castle_furniture_arcane import _tex
from castle_furniture_hall import flat

NS, WE, UD = ("north", "south"), ("west", "east"), ("up", "down")
BLACK, OXBLOOD, BONE = (30, 30, 34), (104, 30, 30), (222, 212, 186)


def _flag(upper):
    """The guard's flag, 16 x 16 a half: black, an oxblood border, a bone-white tower with three merlons over a gate."""
    def fn(x, y, r):
        v = (15 - y) + (16 if upper else 0)              # 0..31 up the whole flag
        if x >= 14 or v <= 1 or v >= 30:
            return OXBLOOD if (x + v) % 7 else (128, 40, 38)
        if x <= 1:
            return (60, 50, 40)                          # the hoist's sleeve
        u = x - 7.5
        if 6 <= v <= 22 and abs(u) <= 3.6:               # the tower's body
            if 6 <= v <= 11 and abs(u) <= 1.3:           # its gate
                return BLACK
            return BONE if (v + (x % 2)) % 5 else (196, 186, 160)
        if 23 <= v <= 25 and abs(u) <= 4.6 and int(u + 5) % 3 != 1:   # the merlons
            return BONE
        return BLACK if (x * 3 + v) % 11 else (40, 40, 46)
    return fn


def _roster(x, y, r):
    """The duty roster: a parchment sheet, a heading, columns of names, the watches ticked in red and black."""
    if x in (0, 15) or y in (0, 15):
        return (92, 64, 40)
    if y == 2 and 3 <= x <= 12:
        return (60, 44, 36)
    if y >= 4 and y % 2 == 0:
        if 2 <= x <= 6:
            return (88, 74, 60) if (x * 5 + y) % 4 else (214, 200, 166)
        if x in (8, 10, 12):
            return (150, 36, 32) if (x + y) % 3 == 0 else (52, 44, 38) if (x * y) % 5 else (214, 200, 166)
    return (220, 206, 170) if (x + y) % 6 else (206, 190, 154)


def _banner(upper):
    """The guard's hanging banner, 16 wide and two blocks long: black, an oxblood border both sides, the bone tower across both halves, an oxblood fringe at the foot."""
    def fn(x, y, r):
        v = (15 - y) + (16 if upper else 0)
        if v <= 1:
            return (128, 40, 38) if x % 2 else OXBLOOD           # the fringe
        if x <= 1 or x >= 14 or v >= 30:
            return OXBLOOD if (x + v) % 7 else (128, 40, 38)
        u = x - 7.5
        if 7 <= v <= 21 and abs(u) <= 3.4:
            if 7 <= v <= 11 and abs(u) <= 1.2:
                return BLACK
            return BONE if (v + (x % 2)) % 5 else (196, 186, 160)
        if 22 <= v <= 24 and abs(u) <= 4.4 and int(u + 5) % 3 != 1:
            return BONE
        return BLACK if (x * 3 + v) % 11 else (40, 40, 46)
    return fn


def _textures():
    return {"barracks_banner_lo": _tex(_banner(False), 1804, 3), "barracks_banner_hi": _tex(_banner(True), 1805, 3),
            "barracks_oxblood": _tex(lambda x, y, r: OXBLOOD if (x * 7 + y * 3) % 9 else (122, 38, 36), 1806, 3),
            "barracks_bone": _tex(lambda x, y, r: BONE if (x + y * 5) % 7 else (200, 190, 164), 1807, 3),
            "barracks_flag_lo": _tex(_flag(False), 1800, 3), "barracks_flag_hi": _tex(_flag(True), 1801, 3), "barracks_roster": _tex(_roster, 1802, 3),
            "barracks_cloak": _tex(lambda x, y, r: (34, 34, 38) if (x + y) % 5 else (46, 46, 52), 1803, 3)}


def register(F):
    F.mats.update(_textures())
    OH, OV, IR, W = "mel_oak_h", "mel_oak_v", "street_iron", "walnut"
    STEEL, LEATHER, CLOAK = "mel_steel", "mel_leather", "barracks_cloak"
    B = F.box

    def block(bid, name, parts, **kw):
        F.block("castle_barracks_" + bid, name, [flat(p) for p in parts], **kw)

    def sq(y0, y1, r, mat, cx=8, cz=8, **kw):
        return B((cx - r, y0, cz - r), (cx + r, y1, cz + r), mat, **kw)

    def helmet(cx, cz, y, s=1.0):
        """A kettle hat: a round crown and a broad brim, a rivet band."""
        return [sq(y, y + 0.6 * s, 3.4 * s, STEEL, cx, cz), sq(y + 0.6 * s, y + 3.2 * s, 2.2 * s, STEEL, cx, cz), sq(y + 3.2 * s, y + 3.8 * s, 1.4 * s, STEEL, cx, cz),
                sq(y + 1.0 * s, y + 1.5 * s, 2.3 * s, IR, cx, cz)]

    # ---- the footlocker: an oak chest bound in iron, a hasp and padlock, rope handles; on one his helmet and folded cloak
    def locker(kit):
        els = [B((2, 0, 3), (14, 7, 13), OH), B((1.8, 7, 2.8), (14.2, 8.6, 13.2), OV), B((1.6, 0, 2.6), (14.4, 1, 13.4), IR),
               B((1.7, 6.2, 2.7), (14.3, 7, 13.3), IR)] + [B((x, 0.8, 2.7), (x + 1, 8.8, 13.3), IR) for x in (3.4, 11.6)]
        els += [B((7.2, 4.4, 2.4), (8.8, 7.6, 2.8), IR), B((7.4, 3.2, 2.0), (8.6, 4.8, 2.6), "gold"),
                B((1.4, 4.2, 6.6), (1.8, 5.0, 9.4), "keep_rope"), B((14.2, 4.2, 6.6), (14.6, 5.0, 9.4), "keep_rope")]
        if kit:
            els += [B((3, 8.6, 6), (10, 9.8, 12), CLOAK), B((3.2, 9.8, 6.2), (9.8, 10.6, 11.8), CLOAK)] + helmet(10.6, 6.6, 8.6, 0.8)
        return els
    block("footlocker", "Footlocker", [locker(False), locker(True)], shape=(2, 0, 3, 14, 9, 13))

    # ---- kit pegs: an oak rail with four pegs on the wall; a helmet, the black cloak hung long, a sword in its scabbard on
    # the belt; or a crossbow and a quiver of bolts beside a cloak
    def pegs(variant):
        els = [B((0.5, 11, 15), (15.5, 13, 16), OH)] + [B((x, 11.6, 13.4), (x + 1, 12.4, 15), OV) for x in (2, 6, 10, 14 - 1)]
        els += [B((5.2, 3, 14.2), (9.2, 12.4, 15.2), CLOAK), B((4.8, 9.6, 14), (9.6, 12.6, 15.4), CLOAK), B((5.6, 12, 13.6), (8.8, 12.8, 14.4), CLOAK)]
        if variant == 0:
            els += helmet(2.5, 13.2, 9.0, 0.6) + [B((1.8, 7, 14.4), (3.2, 9.2, 15.4), LEATHER)]
            els += [B((10.4, 12, 13.8), (11.6, 12.6, 15), LEATHER), B((11.0, 2, 14.2), (12.0, 11.4, 15), LEATHER),   # the belt down and the scabbard
                    B((11.1, 11.4, 14.2), (11.9, 13.4, 15), STEEL), B((10.0, 13.4, 14.0), (13.0, 14.0, 15.2), "gold"), B((11.1, 14.0, 14.2), (11.9, 15.6, 15), LEATHER)]
        else:
            els += [B((10.4, 4, 14.4), (11.4, 12.4, 15.2), W), B((8.8, 8, 14.6), (13.0, 8.8, 15.2), STEEL), B((10.6, 12.4, 14.4), (11.2, 13.2, 15.2), IR),
                    B((1.4, 3, 13.6), (4.0, 10, 15.4), LEATHER)] + [B((x, 10, 14.2), (x + 0.5, 12.6, 14.8), OV) for x in (1.8, 2.6, 3.4)]
        return els
    block("kit_pegs", "Kit Pegs (Helmet and Sword, Crossbow and Quiver)", [pegs(0), pegs(1)], shape=(0.5, 2, 13.4, 15.5, 15.6, 16), collide=False)

    # ---- the duty roster on the guard room's wall: a framed sheet of the watches, a quill on its string, a candle bracket
    block("roster", "Duty Roster", [[B((1, 2, 15), (15, 15, 16), W, faces=("south",) + WE + UD), B((1, 2, 15), (15, 15, 15), "barracks_roster", faces=("north",), uv={"north": (0, 0, 16, 16)}),
                                     B((0.6, 1.4, 14.4), (15.4, 2.2, 16), OH), B((7.4, 15, 15.4), (8.6, 16, 16), IR), B((13.2, 4, 14.2), (13.6, 8, 14.6), "linen"),
                                     B((13.3, 8, 14.3), (13.5, 11, 14.5), "parchment")]],
          shape=(1, 1.4, 14.4, 15, 16, 16), collide=False)

    # ---- the flag mast: an iron-shod foot in a stone collar, the pole, the flag in two halves flying east, a gilt finial
    def pole(y0, y1, r=1.0):
        return sq(y0, y1, r, W)
    flag = lambda tex, y0, y1: [B((9, y0, 7.9), (31, y1, 8.1), tex, faces=NS, uv={"north": (0, 0, 16, 16), "south": (16, 0, 0, 16)}),
                                B((9, y0, 7.6), (10, y1, 8.4), "barracks_cloak")]
    block("mast", "Barracks Flag Mast", [
        [sq(0, 3, 3.4, "mel_stone"), sq(3, 4, 2.6, "mel_stone"), sq(4, 6, 1.4, IR), pole(6, 16)] + [B((8 - 0.5, 1.2, 4.4), (8 + 0.5, 2.2, 4.8), IR)],
        [pole(0, 16), B((9, 7, 7.6), (10.6, 9, 8.4), IR), B((10.4, 2, 7.8), (10.8, 9, 8.2), "keep_rope")],
        [pole(0, 16)] + flag("barracks_flag_lo", 0, 16),
        [pole(0, 12)] + flag("barracks_flag_hi", 0, 12) + [sq(12, 13, 1.6, IR), sq(13, 15.4, 0.9, "gold"), sq(15.4, 16, 0.4, "gold")]],
        shape=(7, 0, 7, 9, 16, 9))

    # ---- the portcullis drawn up into the passage's vault: its oak grille sheathed in iron, the spiked feet of its bars
    # hanging under the arch; a run across the passage (part 0 single, 1 west, 2 middle, 3 east)
    def port(left, right):
        x0, x1 = (1 if left else 0), (15 if right else 16)
        els = [B((x0, 12, 7), (x1, 13.4, 9), OH), B((x0, 15, 7.2), (x1, 16, 8.8), OH)]
        for x in (2.5, 6.5, 10.5, 14.5):
            if x0 <= x - 1 and x + 1 <= x1 + 0.01:
                els += [B((x - 1, 4.6, 7.2), (x + 1, 16, 8.8), OH), B((x - 1.1, 7, 7.1), (x + 1.1, 7.8, 8.9), IR), B((x - 0.6, 2.4, 7.6), (x + 0.6, 4.6, 8.4), IR),
                        B((x - 0.25, 1.2, 7.75), (x + 0.25, 2.4, 8.25), IR)]
        return els
    block("portcullis", "Portcullis (Raised)", [port(True, True), port(True, False), port(False, False), port(False, True)], shape=(0, 1, 7, 16, 16, 9), collide=False)

    # ---- the guard's banner hung on a house front: an iron rod on two brackets at the top, the cloth two blocks long down
    # the wall (part 0 the lower half, 1 the upper with the rod)
    cloth = lambda tex: B((2, 0, 14.6), (14, 16, 14.8), tex, faces=NS, uv={"north": (0, 0, 16, 16), "south": (16, 0, 0, 16)})
    block("banner", "Guard Banner", [[cloth("barracks_banner_lo")],
                                     [cloth("barracks_banner_hi"), B((1, 14.8, 14.2), (15, 15.6, 15.0), IR), B((1.2, 14.6, 15), (2.2, 15.8, 16), IR),
                                      B((13.8, 14.6, 15), (14.8, 15.8, 16), IR), B((0.4, 14.6, 14.0), (1.2, 15.8, 14.8), "gold"), B((14.8, 14.6, 14.0), (15.6, 15.8, 14.8), "gold")]],
          shape=(1, 0, 14, 15, 16, 16), collide=False)

    # ---- a heater shield over a door: oxblood rim, black field narrowing to the point, the bone tower, an iron boss nail
    def shield():
        els = []
        rows = [(2.0, 14.0, 6, 15), (2.6, 13.4, 4, 6), (3.6, 12.4, 2.4, 4), (5.0, 11.0, 1.2, 2.4), (6.6, 9.4, 0.4, 1.2)]
        for x0, x1, y0, y1 in rows:
            els += [B((x0, y0, 15.2), (x1, y1, 16), "barracks_oxblood"), B((x0 + 0.8, max(y0, 1.2) + 0.0, 14.8), (x1 - 0.8, y1 - (0.8 if y1 == 15 else 0), 15.2), "barracks_cloak")]
        els += [B((6.2, 6.4, 14.4), (9.8, 11.4, 14.8), "barracks_bone"), B((5.8, 11.4, 14.4), (6.8, 12.4, 14.8), "barracks_bone"),
                B((7.5, 11.4, 14.4), (8.5, 12.4, 14.8), "barracks_bone"), B((9.2, 11.4, 14.4), (10.2, 12.4, 14.8), "barracks_bone"),
                B((7.3, 6.4, 14.3), (8.7, 8.4, 14.4), "barracks_cloak")]
        return els
    block("door_shield", "Guard Shield (Over a Door)", [shield()], shape=(2, 0.4, 14.3, 14, 15, 16), collide=False)
