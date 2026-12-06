"""The royal pieces: throne, beds, tapestries, rugs and the castle's lights. Everything faces north (front at z = 0)."""
import random

from PIL import Image

GOLD, GOLD_D, GOLD_L = (228, 186, 84), (160, 116, 40), (255, 238, 160)
BLUE, NAVY, SKY = (46, 68, 148), (24, 34, 86), (96, 128, 206)
RED, RED_D = (150, 36, 42), (96, 20, 28)
CREAM, GREEN, GREEN_D, GREEN_L, BARK = (226, 214, 180), (58, 116, 54), (34, 78, 40), (104, 158, 70), (96, 62, 36)
PAL = {"G": GOLD, "g": GOLD_D, "Y": GOLD_L, "b": BLUE, "n": NAVY, "w": SKY, "r": RED, "c": CREAM}


def _weave(img, seed):
    """Cloth: every other row a touch darker, soft upright folds, a little noise."""
    rng = random.Random(seed)
    px = img.load()
    for y in range(img.height):
        for x in range(img.width):
            k = (0.95 if y % 2 else 1.0) * (0.93, 1.0, 1.04, 1.0)[(x + 1) % 4] + rng.uniform(-0.02, 0.02)
            px[x, y] = tuple(max(0, min(255, int(v * k))) for v in px[x, y][:3]) + (255,)
    return img


def _stamp(px, rows, at, pal=PAL):
    for dy, row in enumerate(rows):
        for dx, ch in enumerate(row):
            if ch != ".":
                px[at[0] + dx, at[1] + dy] = pal[ch] + (255,)


def _banner(field, outer, inner):
    """A 16 x 32 cloth: a field inside a two-pixel border."""
    img = Image.new("RGBA", (16, 32), field + (255,))
    px = img.load()
    for y in range(32):
        for x in range(16):
            e = min(x, y, 15 - x, 31 - y)
            if e < 2:
                px[x, y] = (outer if e == 0 else inner) + (255,)
    return img, px


def _tapestry_tower():
    img, px = _banner(BLUE, GOLD, NAVY)
    _stamp(px, ["............",
                "...G.GG.G...",   # the crown
                "...GGGGGG...",
                "G..GrGGrG..G",
                "...GGGGGG...",
                "............",
                "..GG.GG.GG..",   # the tower
                "..GG.GG.GG..",
                "..GGGGGGGG..",
                "...YGGGGg...",
                "...YGnnGg...",
                "...YGnnGg...",
                "...YGGGGg...",
                "G..YGGGGg..G",
                "...YGGGGg...",
                "...YGGGGg...",
                "...YGnnGg...",
                "...YnnnnG...",
                "...YnnnnG...",
                "..GYnnnnGg..",
                ".GGGGGGGGGG.",
                "............",
                ".w..w..w..w.",   # the sea under it
                "w.ww.ww.ww.w",
                "............",
                ".w..w..w..w.",
                "w.ww.ww.ww.w",
                "............"], (2, 2))
    return _weave(img, 31)


def _tapestry_lozenges():
    img, px = _banner(RED, GOLD, RED_D)
    for y in range(2, 30):
        for x in range(2, 14):
            a, b = (x + y) % 6, (x - y) % 6
            if a == 0 or b == 0:
                px[x, y] = GOLD + (255,)              # the trellis
            elif a == 3 and b == 3:
                px[x, y] = GOLD_L + (255,)            # a stud in every lozenge
            elif a in (2, 3, 4) and b in (2, 3, 4):
                px[x, y] = RED_D + (255,)
    return _weave(img, 32)


def _tapestry_quartered():
    img, px = _banner(BLUE, GOLD, NAVY)
    crown = ["G.GG.G", "GGGGGG", "GrGGrG", "GGGGGG", "......", "......", ".GGGG.", "GGYYGG", "GGYYGG", ".GGGG."]
    tower = ["b.bb.b", "bbbbbb", ".bbbb.", ".bnnb.", ".bbbb.", ".bbbb.", ".bnnb.", ".bnnb.", "bbbbbb"]
    for qx, qy in ((0, 0), (1, 0), (0, 1), (1, 1)):
        gold = qx != qy
        for y in range(14):
            for x in range(6):
                px[2 + qx * 6 + x, 2 + qy * 14 + y] = (GOLD if gold else BLUE) + (255,)
        _stamp(px, tower if gold else crown, (2 + qx * 6, 4 + qy * 14))
    return _weave(img, 33)


def _tapestry_oak():
    img, px = _banner(CREAM, BLUE, GOLD)
    for y in range(26, 29):                           # the mound
        for x in range(3 + (28 - y), 13 - (28 - y)):
            px[x, y] = (GREEN_D if (x + y) % 3 else GREEN) + (255,)
    for y in range(13, 27):                           # the trunk, wider at the foot, a root either side
        for x in range((6 if y > 23 else 7), (10 if y > 23 else 9)):
            px[x, y] = (BARK if x < 8 else (70, 44, 26)) + (255,)
    px[5, 26] = px[10, 26] = BARK + (255,)
    for cx, cy, r in ((7.5, 8.5, 5.4), (4.6, 11.5, 2.8), (10.4, 11.5, 2.8), (7.5, 13.5, 3.2), (5.2, 6.0, 2.6), (9.8, 6.0, 2.6)):
        for y in range(2, 30):
            for x in range(2, 14):
                if (x - cx) ** 2 + (y - cy) ** 2 <= r * r:
                    lit = (x - 7.5) + (y - 9) * 1.2
                    px[x, y] = (GREEN_L if lit < -3.5 else GREEN_D if lit > 3.5 or (x * 7 + y * 13) % 5 == 0 else GREEN) + (255,)
    for x, y in ((4, 9), (10, 8), (7, 5), (8, 12), (5, 13), (11, 12), (7, 15)):   # acorns
        px[x, y] = GOLD + (255,)
    return _weave(img, 34)


def _rug(north, west, east):
    """A deep blue field, a gold lozenge at its middle and a pale knot at each corner (so it tiles); gold bands at the
    sides named. Image top = north, left = west."""
    rng = random.Random(40)
    field, dark = (34, 50, 118), (24, 36, 90)
    img = Image.new("RGBA", (16, 16), field + (255,))
    px = img.load()
    for y in range(16):
        for x in range(16):
            c = field
            if (x + y) % 8 == 0 or (x - y) % 8 == 0:
                c = dark                                                   # a faint trellis through the lozenges
            d = abs(x - 8) + abs(y - 8)
            if d <= 2:
                c = GOLD if d == 2 else RED if d == 0 else GOLD_D
            if (x in (0, 15)) and (y in (0, 15)):
                c = GOLD_D
            n = rng.randint(-4, 4)
            px[x, y] = tuple(max(0, min(255, v + n)) for v in c) + (255,)
    def band(e, along):
        if e > 4:
            return None
        return (GOLD_D, GOLD, NAVY if along % 4 else GOLD, GOLD, NAVY)[e]
    for y in range(16):
        for x in range(16):
            hits = [(e, a) for on, e, a in ((north, y, x), (west, x, y), (east, 15 - x, y)) if on and e <= 4]
            if hits:
                e, a = min(hits)
                px[x, y] = band(e, a) + (255,)
    return img


def _lamp_glow():
    """A lantern's pane: warm light, brightest at the middle, behind dark leading."""
    img = Image.new("RGBA", (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            d = ((x - 7.5) ** 2 + (y - 8.5) ** 2) ** 0.5 / 9
            c = tuple(int(a + (b - a) * min(1, d)) for a, b in zip((255, 246, 190), (236, 128, 40)))
            if x in (0, 15, 7, 8) or y in (0, 15) or y == 5:
                c = (92, 58, 26)                                            # the leading
            px[x, y] = c + (255,)
    return img


def _chain():
    img = Image.new("RGBA", (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            px[x, y] = ((132, 136, 146) if (x // 2 + y // 2) % 2 else (44, 46, 54)) + (255,)
    return img


def register(F):
    B = F.box
    F.mats.update({"tapestry_tower": _tapestry_tower(), "tapestry_lozenges": _tapestry_lozenges(), "tapestry_quartered": _tapestry_quartered(),
                   "tapestry_oak": _tapestry_oak(), "rug_field": _rug(0, 0, 0), "rug_edge": _rug(1, 0, 0), "rug_corner": _rug(1, 1, 0),
                   "rug_runner": _rug(0, 1, 1), "lamp_glow": _lamp_glow(), "chain": _chain()})

    def both(lo, hi, mat, **kw):
        """The box and its mirror image east of the middle (x -> 16 - x)."""
        return [B(lo, hi, mat, **kw), B((16 - hi[0], lo[1], lo[2]), (16 - lo[0], hi[1], hi[2]), mat, **kw)]

    def T(k, lo, hi, mat, **kw):
        """The box turned k quarter turns about the block's middle (a "y" rotation in kw goes with it unchanged)."""
        def p(x, z):
            return ((x, z), (16 - z, x), (16 - x, 16 - z), (z, 16 - x))[k]
        (xa, za), (xb, zb) = p(lo[0], lo[2]), p(hi[0], hi[2])
        return B((min(xa, xb), lo[1], min(za, zb)), (max(xa, xb), hi[1], max(za, zb)), mat, **kw)

    def tp(k, x, z):
        return ((x, z), (16 - z, x), (16 - x, 16 - z), (z, 16 - x))[k]

    # ---------------------------------------------------------------- the throne
    throne = [B((-3, 0, 0), (19, 1.5, 16), "stone"), B((-1.5, 1.5, 1.5), (17.5, 3, 16), "stone"),              # the stepped plinth
              B((-1.6, 2.3, 1.4), (17.6, 2.7, 1.5), "gold", faces=("north", "up", "down", "west", "east")),
              B((4.5, 3, 1.5), (11.5, 3.15, 12.5), "velvet_blue", faces=("up", "north")),                        # a carpet up to the seat
              B((4.5, 1.5, 0), (11.5, 1.65, 1.5), "velvet_blue", faces=("up", "north")),
              B((0, 8, 2), (16, 10, 13.5), "walnut"),                                                              # the seat
              B((-0.1, 8.6, 1.8), (16.1, 9.4, 2.2), "gold"),
              B((2.75, 5.5, 2.5), (13.25, 8, 3.5), "walnut"), B((6.75, 5.75, 2.2), (9.25, 7.75, 2.5), "gold"),    # the apron and its boss
              B((2.75, 10, 2.5), (13.25, 11.75, 13), "velvet_blue"),                                               # the cushion
              B((2.6, 10, 2.35), (13.4, 10.5, 2.5), "gold"),
              B((2.5, 6, 13.75), (13.5, 27.5, 15.25), "walnut"),                                                   # the back
              B((3.75, 12.5, 13.1), (12.25, 25.5, 13.75), "velvet_blue"),
              B((3, 11.5, 13), (13, 12.5, 13.75), "gold"), B((3, 25.5, 13), (13, 26.5, 13.75), "gold"),
              B((2.5, 27.5, 13.25), (13.5, 29, 15.5), "walnut"), B((4, 29, 13.5), (12, 29.75, 15.25), "walnut"),
              B((4.5, 29.75, 13.25), (11.5, 30.75, 15.25), "gold"),                                                # the crown on it
              B((7.25, 30.75, 13.5), (8.75, 32, 15), "gold"),
              B((7.5, 29.95, 13.1), (8.5, 30.55, 13.25), "velvet_red"),
              B((7.5, 17.5, 12.9), (8.5, 20.5, 13.1), "gold"), B((6.5, 18.5, 12.9), (9.5, 19.5, 13.1), "gold")]    # a gold cross on the pad
    throne += [e for lo, hi, m in [
        ((-0.25, 3, 1.75), (3.25, 4.25, 5.25), "gold"), ((0.25, 4.25, 2.25), (2.75, 8, 4.75), "walnut"),          # a front leg on its paw
        ((0, 10, 2.25), (2.75, 15, 4.75), "walnut"), ((-0.15, 12, 2.1), (2.9, 13, 4.9), "gold"),                  # the arm's post
        ((0.5, 10, 4.75), (2, 15, 12.5), "walnut"),
        ((-0.5, 15, 2.5), (3, 16.5, 12.5), "gold"), ((0, 16.5, 5), (2.5, 17.1, 12.5), "velvet_blue"),             # the arm and its pad
        ((-1, 14.75, 0.75), (3.5, 17.75, 3.5), "gold"), ((0.25, 15.5, 0.25), (2.25, 17, 0.75), "gold"),           # its knob
        ((-0.5, 3, 12.5), (2.5, 29, 15.5), "walnut"),                                                              # a back post
        ((-0.75, 9.5, 12.25), (2.75, 10.5, 15.75), "gold"), ((-0.75, 18, 12.25), (2.75, 19, 15.75), "gold"),
        ((-0.75, 27, 12.25), (2.75, 28, 15.75), "gold"),
        ((-0.75, 29, 12.25), (2.75, 30, 15.75), "gold"), ((0, 30, 13), (2, 31.5, 15), "gold"),
        ((3, 12.5, 13), (3.75, 25.5, 13.75), "gold"),                                                              # the pad's frame
        ((4.5, 30.75, 13.5), (5.75, 31.75, 15), "gold"),                                                           # the crown's outer points
        ((5.25, 29.95, 13.1), (6.25, 30.55, 13.25), "velvet_blue"),
        ((5.25, 15, 12.9), (5.85, 15.6, 13.1), "gold"), ((5.25, 22.4, 12.9), (5.85, 23, 13.1), "gold")] for e in both(lo, hi, m)]
    F.block("castle_throne", "Royal Throne", throne, shape=(1, 0, 1, 15, 16, 15))

    # ---------------------------------------------------------------- the royal bed: two blocks wide, a four-poster
    def royal(head):
        pz = (0, 3) if head else (13, 16)            # the posts
        cz = (-0.5, 16) if head else (0, 16.5)       # the canopy
        rz = (3, 16) if head else (0, 13)            # the side rails
        els = [B((-8.5, 28.5, cz[0]), (24.5, 30, cz[1]), "velvet_blue"),                                           # the canopy
               B((-5, 30, 3 if head else 0), (21, 31, 16 if head else 13), "velvet_blue"),
               B((-5.5, 4, 2 if head else 0), (21.5, 8.5, 16 if head else 14.25), "linen")]                         # the mattress
        vz = (0, 16)
        for lo, hi, m in [((-8, 0, pz[0]), (-5, 28.5, pz[1]), "walnut"),
                          ((-8.5, 0, pz[0] - 0.5), (-4.5, 3, pz[1] + 0.5), "walnut"),
                          ((-8.25, 10, pz[0] - 0.25), (-4.75, 11, pz[1] + 0.25), "gold"),
                          ((-8.25, 20, pz[0] - 0.25), (-4.75, 21, pz[1] + 0.25), "gold"),
                          ((-7.5, 30, pz[0] + 0.5), (-5.5, 31, pz[1] - 0.5), "gold"),
                          ((-7, 31, pz[0] + 1), (-6, 32, pz[1] - 1), "gold"),                                      # the finial over the canopy
                          ((-7.5, 3, rz[0]), (-5.5, 6.5, rz[1]), "walnut"),                                        # a side rail
                          ((-8.5, 26, vz[0]), (-8, 28.5, vz[1]), "velvet_blue"),                                   # the valance, its fringe
                          ((-8.5, 25.25, vz[0]), (-8, 26, vz[1]), "gold")]:
            els += both(lo, hi, m)
        for z in (1.5, 5.5, 9.5, 13.5):
            els += both((-8.6, 24.25, z), (-7.9, 25.25, z + 1), "gold")                                            # tassels
        ez = (-0.5, 0) if head else (16, 16.5)       # the valance across the end
        els += [B((-8.5, 26, ez[0]), (24.5, 28.5, ez[1]), "velvet_blue"), B((-8.5, 25.25, ez[0]), (24.5, 26, ez[1]), "gold")]
        els += [B((x, 24.25, ez[0] - 0.1), (x + 1, 25.25, ez[1] + 0.1), "gold") for x in range(-6, 23, 4)]
        if head:
            els += [B((-5, 3, 0.5), (21, 19, 2), "walnut"), B((-2, 19, 0.5), (18, 21.5, 2), "walnut"), B((2, 21.5, 0.5), (14, 23.5, 2), "walnut"),   # the headboard
                    B((-5.25, 18.4, 0.25), (21.25, 19, 2.25), "gold"), B((1.75, 23.5, 0.25), (14.25, 24, 2.25), "gold"),
                    B((5, 24, 0.5), (11, 25, 2), "gold"), B((7.25, 25, 0.75), (8.75, 26.25, 1.75), "gold"),        # its crown
                    B((7.5, 24.2, 2), (8.5, 24.8, 2.15), "velvet_red"), B((7.5, 24.2, 0.35), (8.5, 24.8, 0.5), "velvet_red"),
                    B((5.5, 13, 2), (10.5, 19.5, 2.4), "gold"), B((6.5, 11.5, 2), (9.5, 13, 2.4), "gold"),         # a shield over the pillows
                    B((6.5, 14, 2.4), (9.5, 18.5, 2.55), "velvet_blue"),
                    B((5.5, 9, 0.1), (10.5, 17.5, 0.5), "gold"), B((6.5, 7.5, 0.1), (9.5, 9, 0.5), "gold"),        # and one behind
                    B((6.5, 10, -0.05), (9.5, 16.5, 0.1), "velvet_blue"),
                    B((-3.5, 8.5, 3.5), (7, 10.75, 8.5), "linen"), B((9, 8.5, 3.5), (19.5, 10.75, 8.5), "linen"),  # the pillows
                    B((-7.75, 3.5, 11.25), (23.75, 9.25, 16), "velvet_blue"),                                      # the blanket
                    B((-7.85, 6.5, 9), (23.85, 9.45, 11.25), "linen"),                                             # the sheet folded back over it
                    B((-7.8, 3.5, 12), (23.8, 9.3, 13), "gold", faces=("up", "west", "east"))]
            for lo, hi, m in [((5, 25, 0.75), (6, 25.75, 1.75), "gold"),
                              ((-3.5, 9.5, 2), (3.5, 17, 2.2), "oak"), ((-3.5, 5, 0.3), (3.5, 17, 0.5), "oak"),    # panels, front and back
                              ((-8.3, 16, 3), (-7.5, 26, 8.5), "velvet_blue"),                                     # a curtain tied back at the post
                              ((-8.45, 15, 2.9), (-7.35, 16, 6.6), "gold"), ((-8.3, 4, 3), (-7.5, 15, 6), "velvet_blue")]:
                els += both(lo, hi, m)
        else:
            els += [B((-7.75, 3.5, 0), (23.75, 9.25, 13), "velvet_blue"),
                    B((-7.8, 3.5, 9), (23.8, 9.3, 10), "gold", faces=("up", "west", "east")),
                    B((-7.8, 3.5, 11), (23.8, 9.3, 11.5), "gold", faces=("up", "west", "east")),
                    B((5.5, 9.25, 6.5), (10.5, 9.4, 7.5), "gold"), B((6.5, 9.25, 3.5), (9.5, 9.4, 6.5), "gold"),   # the tower sewn on it
                    B((6, 9.25, 2), (7, 9.4, 3.5), "gold"), B((7.5, 9.25, 2), (8.5, 9.4, 3.5), "gold"), B((9, 9.25, 2), (10, 9.4, 3.5), "gold"),
                    B((7.5, 9.4, 5), (8.5, 9.45, 6.5), "velvet_blue", faces=("up",)),
                    B((-5, 3, 14.25), (21, 12, 15.75), "walnut"),                                                  # the footboard
                    B((-5.5, 12, 14), (21.5, 13.5, 16), "walnut"), B((-5.25, 11.5, 14.05), (21.25, 12, 15.95), "gold"),
                    B((4, 5, 14.05), (12, 10.5, 14.25), "oak"), B((4, 5, 15.75), (12, 10.5, 15.95), "oak"),
                    B((6.75, 6.5, 13.9), (9.25, 9, 14.05), "gold"), B((6.75, 6.5, 15.95), (9.25, 9, 16.1), "gold")]
            for lo, hi, m in [((-4, 5, 14.05), (3, 10.5, 14.25), "oak"), ((-4, 5, 15.75), (3, 10.5, 15.95), "oak")]:
                els += both(lo, hi, m)
        return els
    F.block("castle_bed_royal", "Royal Bed", [royal(False), royal(True)], shape=(0, 0, 0, 16, 9, 16))

    # ---------------------------------------------------------------- the castle bed
    def bed(head):
        els = both((1.25, 3, 2 if head else 0), (2.5, 6, 16 if head else 14), "walnut")
        els.append(B((2.5, 4, 2 if head else 0), (13.5, 8, 16 if head else 14), "linen"))
        if head:
            els += both((1, 0, 0), (3, 17, 2), "walnut") + both((1.25, 17, 0.25), (2.75, 18, 1.75), "gold")
            els += [B((3, 4, 0.25), (13, 15, 1.75), "walnut"), B((2.5, 15, 0), (13.5, 16.5, 2), "walnut"), B((5, 16.5, 0.25), (11, 17.5, 1.75), "walnut"),
                    B((4.5, 9, 1.75), (11.5, 14, 1.95), "oak"), B((4.5, 6, 0.05), (11.5, 14, 0.25), "oak"),
                    B((7, 10.5, 1.95), (9, 12.5, 2.1), "gold"), B((7, 9, -0.1), (9, 11, 0.05), "gold"),
                    B((3.5, 8, 3), (12.5, 10, 7.5), "linen"),                                                      # the pillow
                    B((1, 3.5, 11), (15, 9, 16), "velvet_red"), B((1, 6.5, 9), (15, 9.3, 11), "linen")]
        else:
            els += both((1, 0, 14), (3, 11, 16), "walnut") + both((1.25, 11, 14.25), (2.75, 12, 15.75), "gold")
            els += [B((3, 3, 14.25), (13, 9.5, 15.75), "walnut"), B((2.5, 9.5, 14), (13.5, 10.5, 16), "walnut"),
                    B((4.5, 4.5, 14.05), (11.5, 8.5, 14.25), "oak"), B((4.5, 4.5, 15.75), (11.5, 8.5, 15.95), "oak"),
                    B((1, 3.5, 0), (15, 9, 13.5), "velvet_red"),
                    B((0.95, 3.5, 10), (15.05, 9.05, 11), "gold", faces=("up", "west", "east")),
                    B((0.95, 3.5, 12), (15.05, 9.05, 12.5), "gold", faces=("up", "west", "east"))]
        return els
    F.block("castle_bed", "Castle Bed", [bed(False), bed(True)], shape=(1, 0, 0, 15, 9, 16))

    # ---------------------------------------------------------------- the soldier's cot
    def cot(head):
        els = both((1, 3, 2 if head else 0), (2.5, 5.5, 16 if head else 14), "pine")
        els.append(B((2.5, 3.5, 2 if head else 0), (13.5, 6, 16 if head else 14), "linen"))                        # the straw tick
        els += both((4, 2.5, 3 if head else 1), (5, 3.5, 16 if head else 13), "pine")                             # slats seen from under
        if head:
            els += both((1, 0, 0), (3, 8.5, 2), "pine")
            els += [B((3, 4, 0.5), (13, 8, 1.5), "pine"), B((3, 1.5, 0.5), (13, 2.5, 1.5), "pine"),
                    B((3.5, 6, 2.5), (12.5, 7.5, 7), "straw"),                                                     # the pillow
                    B((1.5, 5.5, 9), (14.5, 6.6, 16), "wool_grey"), B((1.5, 6.6, 9), (14.5, 7, 11), "wool_grey")]
        else:
            els += both((1, 0, 14), (3, 6.5, 16), "pine")
            els += [B((3, 3.5, 14.5), (13, 6.5, 15.5), "pine"), B((3, 1.5, 14.5), (13, 2.5, 15.5), "pine"),
                    B((1.5, 5.5, 0), (14.5, 6.6, 13.5), "wool_grey"),
                    B((3, 6.6, 8), (13, 7.6, 12.5), "wool_grey"), B((7.25, 6.5, 7.9), (8.75, 7.7, 12.6), "leather")]   # a spare blanket, strapped
        return els
    F.block("castle_cot", "Soldier's Cot", [cot(False), cot(True)], shape=(1, 0, 0, 15, 7, 16))

    # ---------------------------------------------------------------- tapestries: four cloths on a gilt rod
    def tapestry(art):
        full = (0, 0, 16, 16)
        els = [B((1, -13, 15.1), (15, 14.5, 15.6), art, faces=("north", "west", "east", "down"),
                 uv={"north": full, "west": (0, 0, 0.5, 16), "east": (15.5, 0, 16, 16), "down": (0, 15.5, 16, 16)}),
               B((1, 14.4, 14.7), (15, 15.2, 15.5), "gold"),                                                       # the rod, its knobs
               B((0.25, 14, 14.35), (1.25, 15.6, 15.85), "gold"), B((14.75, 14, 14.35), (15.75, 15.6, 15.85), "gold"),
               B((2.25, 14.4, 15.5), (3.25, 15.2, 16), "iron"), B((12.75, 14.4, 15.5), (13.75, 15.2, 16), "iron"),  # brackets into the wall
               B((1, -13.5, 15.05), (15, -13, 15.65), "gold")]                                                     # the hem
        els += [B((x, 14.2, 14.55), (x + 1.5, 15.4, 15.65), art, uv={f: (0, 0, 1, 1) for f in ("up", "down", "north", "south", "west", "east")})
                for x in (1.5, 4.25, 7.25, 10.25, 13)]                                                             # the loops over the rod
        els += [B((x, -14.5, 15.15), (x + 1, -13.5, 15.55), "gold") for x in range(1, 15, 2)]                      # the fringe
        return els
    F.block("castle_tapestry", "Castle Tapestry", [tapestry("tapestry_" + n) for n in ("tower", "lozenges", "quartered", "oak")],
            shape=(1, 0, 15, 15, 16, 16), collide=False)

    # ---------------------------------------------------------------- rugs
    def rug(tex):
        return [B((0, 0, 0), (16, 0.6, 16), tex, faces=("up", "north", "south", "west", "east"),
                  uv={"up": (0, 0, 16, 16), "north": (0, 0, 16, 0.6), "south": (0, 15.4, 16, 16), "west": (0, 0, 0.6, 16), "east": (15.4, 0, 16, 16)})]
    F.block("castle_rug", "Castle Rug", [rug("rug_" + n) for n in ("field", "edge", "corner", "runner")], shape=(0, 0, 0, 16, 1, 16), collide=False)

    # the same carpet as the floor block itself, so furniture stands on it instead of cutting holes in it
    def carpet(tex):
        return [B((0, 0, 0), (16, 16, 16), tex, faces=("up",), uv={"up": (0, 0, 16, 16)}),
                B((0, 0, 0), (16, 16, 16), "walnut", faces=("down", "north", "south", "west", "east"))]
    F.block("castle_carpet", "Castle Carpet", [carpet("rug_" + n) for n in ("field", "edge", "corner", "runner")], shape=(0, 0, 0, 16, 16, 16))

    # ---------------------------------------------------------------- the candelabra: five candles on a tripod
    cand = [B((7.25, 0, 1.5), (8.75, 1, 6), "iron"), B((7.35, 0.9, 4.5), (8.65, 2.2, 7.5), "iron"), B((6.9, 0, 1), (9.1, 1.4, 2.6), "gold")]   # the leg to the front
    for a in (45, -45):                                                                                            # and two behind
        r = ("y", a, (8, 0, 8))
        cand += [B((7.25, 0, 10), (8.75, 1, 14.5), "iron", rot=r), B((7.35, 0.9, 8.5), (8.65, 2.2, 11.5), "iron", rot=r), B((6.9, 0, 13.4), (9.1, 1.4, 15), "gold", rot=r)]
    cand += [B((6.5, 1.5, 6.5), (9.5, 3.5, 9.5), "black_steel"), B((6.9, 3.5, 6.9), (9.1, 4.2, 9.1), "gold"),
             B((7.3, 4.2, 7.3), (8.7, 17, 8.7), "iron"),                                                           # the stem
             B((6.9, 6, 6.9), (9.1, 6.6, 9.1), "gold"),
             B((6.8, 9.25, 6.8), (9.2, 9.75, 9.2), "iron"), B((6.4, 9.75, 6.4), (9.6, 11.75, 9.6), "gold"), B((6.8, 11.75, 6.8), (9.2, 12.25, 9.2), "iron"),   # its knop
             B((6.9, 14.4, 6.9), (9.1, 15, 9.1), "gold"),
             B((6.5, 17, 6.5), (9.5, 18.5, 9.5), "black_steel"),                                                   # the head the arms spring from
             B((7.4, 18.5, 7.4), (8.6, 21.5, 8.6), "iron"), B((6.5, 21.5, 6.5), (9.5, 22.1, 9.5), "gold"),
             B((7.2, 22.1, 7.2), (8.8, 25.5, 8.8), "wax"), F.cross((8, 25.5, 8), 3, 3.5),
             B((7.6, 14.35, 3.5), (8.4, 15.15, 7.3), "iron", rot=("x", 45, (8, 14.75, 7.3))),                      # a stay under each arm
             B((7.6, 14.35, 8.7), (8.4, 15.15, 12.5), "iron", rot=("x", -45, (8, 14.75, 8.7))),
             B((8.7, 14.35, 7.6), (12.5, 15.15, 8.4), "iron", rot=("z", 45, (8.7, 14.75, 8))),
             B((3.5, 14.35, 7.6), (7.3, 15.15, 8.4), "iron", rot=("z", -45, (7.3, 14.75, 8)))]
    for k in range(4):
        x, z = tp(k, 8, 2.5)
        cand += [T(k, (7.4, 17.25, 2), (8.6, 18.25, 6.5), "iron"), T(k, (7.4, 18.25, 2), (8.6, 19.75, 3.2), "iron"),
                 T(k, (6.6, 19.75, 1.1), (9.4, 20.35, 3.9), "gold"), T(k, (7.25, 20.35, 1.75), (8.75, 24, 3.25), "wax"), F.cross((x, 24, z), 3, 3.5)]
    F.block("castle_candelabra", "Castle Candelabra", cand, shape=(5, 0, 5, 11, 16, 11), light=14)

    # ---------------------------------------------------------------- the chandelier: a wheel of iron three blocks across
    D = 13.435                                                                                                     # 19 along a diagonal
    ch = [B((6, 15.25, 6), (10, 16, 10), "black_steel"), B((6.75, 14.75, 6.75), (9.25, 15.25, 9.25), "gold"),      # the ceiling rose
          B((7.25, 12.75, 7.7), (8.75, 14.75, 8.3), "chain"), B((7.7, 11.25, 7.25), (8.3, 13.25, 8.75), "chain"), B((7.25, 9.75, 7.7), (8.75, 11.75, 8.3), "chain"),
          B((6.75, 8.75, 6.75), (9.25, 10.25, 9.25), "gold"),                                                      # the ring the four chains hang from
          B((8, 9.1, 7.6), (28.6, 9.9, 8.4), "chain", rot=("z", -22.5, (8, 9.5, 8))),
          B((-12.6, 9.1, 7.6), (8, 9.9, 8.4), "chain", rot=("z", 22.5, (8, 9.5, 8))),
          B((7.6, 9.1, 8), (8.4, 9.9, 28.6), "chain", rot=("x", 22.5, (8, 9.5, 8))),
          B((7.6, 9.1, -12.6), (8.4, 9.9, 8), "chain", rot=("x", -22.5, (8, 9.5, 8))),
          B((7.5, 1.25, 7.5), (8.5, 8.75, 8.5), "iron"),                                                           # the king rod
          B((5.5, -2.5, 5.5), (10.5, 0.5, 10.5), "black_steel"), B((6.5, 0.5, 6.5), (9.5, 1.25, 9.5), "gold"),     # the hub, its boss and drop
          B((6.5, -3.5, 6.5), (9.5, -2.5, 9.5), "gold"), B((7.25, -5, 7.25), (8.75, -3.5, 8.75), "iron"), B((7.6, -6, 7.6), (8.4, -5, 8.4), "gold"),
          B((7.25, -1.75, -10), (8.75, -0.25, 26), "iron"), B((-10, -1.75, 7.25), (26, -0.25, 8.75), "iron")]      # spokes
    ch += [B((7.25, -1.75, -10), (8.75, -0.25, 26), "iron", rot=("y", a, (8, -1, 8))) for a in (45, -45)]
    for k in range(4):
        ch += [T(k, (0.54, -2, -12), (15.46, 0, -10), "black_steel"),                                               # the rim, a boss at each bend
               T(k, (-1.2, -2.4, -12.3), (1.4, 0.4, -9.7), "gold"), T(k, (14.6, -2.4, -12.3), (17.2, 0.4, -9.7), "gold"),
               T(k, (7, 0, -12), (9, 1.8, -10), "gold"),                                                            # where a chain takes hold
               T(k, (5, -2, 0), (11, 0, 1.5), "black_steel"),                                                       # the inner ring
               T(k, (6.75, 0, -0.5), (9.25, 0.5, 2), "gold"), T(k, (7.2, 0.5, -0.05), (8.8, 5, 1.55), "wax")]
        x, z = tp(k, 8, 0.75)
        ch.append(F.cross((x, 5, z), 3, 3.5))
        for cx in (3, 13):                                                                                         # two candles on each straight side
            x, z = tp(k, cx, -11)
            ch += [T(k, (cx - 1.5, 0, -12.5), (cx + 1.5, 0.6, -9.5), "gold"), T(k, (cx - 0.9, 0.6, -11.9), (cx + 0.9, 4.5, -10.1), "wax"), F.cross((x, 4.5, z), 3, 3.5)]
    for k, a in ((0, 45), (0, -45), (2, 45), (2, -45)):                                                            # the four slanting sides, a candle on each
        r = ("y", a, (8, 0, 8))
        ch += [T(k, (0.54, -2, -12), (15.46, 0, -10), "black_steel", rot=r), T(k, (5, -2, 0), (11, 0, 1.5), "black_steel", rot=r),
               T(k, (6.5, 0, -12.5), (9.5, 0.6, -9.5), "gold", rot=r), T(k, (7.1, 0.6, -11.9), (8.9, 4.5, -10.1), "wax", rot=r)]
    for sx in (-D, D):
        for sz in (-D, D):
            ch.append(F.cross((8 + sx, 4.5, 8 + sz), 3, 3.5))
    F.block("castle_chandelier", "Castle Chandelier", ch, shape=(4, 0, 4, 12, 16, 12), light=15, collide=False)

    # ---------------------------------------------------------------- the lantern
    glow = {f: (0, 0, 16, 16) for f in ("north", "south", "west", "east")}
    lan = [B((7, 15.5, 7), (9, 16, 9), "iron"),
           B((7.25, 14.5, 7.75), (8.75, 15.5, 8.25), "chain"), B((7.75, 13.75, 7.25), (8.25, 15, 8.75), "chain"),      # the chain
           B((7.4, 13.25, 7.4), (8.6, 14, 8.6), "gold"),                                                            # the cap: a ring, a stepped roof
           B((6.75, 12.5, 6.75), (9.25, 13.25, 9.25), "black_steel"), B((5.75, 11.75, 5.75), (10.25, 12.5, 10.25), "black_steel"),
           B((5, 11.25, 5), (11, 11.75, 11), "gold"),
           B((6, 7, 6), (10, 11.25, 10), "lamp_glow", faces=("north", "south", "west", "east"), uv=glow, shade=False),   # the panes
           B((5, 6.5, 5), (11, 7, 11), "gold"), B((6, 6, 6), (10, 6.5, 10), "black_steel"),                         # the foot and its finial
           B((7.25, 5.5, 7.25), (8.75, 6, 8.75), "gold"), B((7.6, 5, 7.6), (8.4, 5.5, 8.4), "iron")]
    for k in range(4):
        lan += [T(k, (5.4, 7, 5.4), (6.2, 11.25, 6.2), "gold"),                                                     # a corner post
                T(k, (4.75, 11.75, 4.75), (5.75, 12.4, 5.75), "gold")]                                              # the roof's turned-up corner
    F.block("castle_lantern", "Castle Lantern", lan, shape=(5, 5, 5, 11, 16, 11), light=14, collide=False)
