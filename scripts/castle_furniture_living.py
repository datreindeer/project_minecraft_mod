"""The castle lived in: the bedchamber and bath, the music room and solar, the study, the chapel's organ and font, the
kitchen's tables, oven and spit, the mews and the privy. Everything faces north (front to z = 0, the wall behind
z = 16); left is west (x = 0)."""
import copy
import math
import random

from PIL import Image, ImageDraw

FACES = ("down", "up", "north", "south", "west", "east")
GOLD, GOLD_D = (228, 186, 84), (160, 116, 40)
BLUE, NAVY, SKY, CREAM = (40, 60, 138), (24, 34, 86), (96, 128, 206), (232, 222, 192)


def _tex(fn, seed, noise=4, size=(16, 16)):
    """fn(x, y, rng) -> a colour, or None for a hole."""
    rng = random.Random(seed)
    img = Image.new("RGBA", size, (0, 0, 0, 0))
    px = img.load()
    for y in range(size[1]):
        for x in range(size[0]):
            c = fn(x, y, rng)
            if c is not None:
                n = rng.randint(-noise, noise)
                px[x, y] = tuple(max(0, min(255, v + n)) for v in c) + (255,)
    return img


def _screen():
    """The folding screen's painting, 16 x 26 on a 16 x 32 sheet: a gold sun and tree, cranes, hills and a river on blue."""
    img = Image.new("RGBA", (16, 32), NAVY + (255,))
    d = ImageDraw.Draw(img)
    for y in range(26):
        t = y / 25
        d.line([(0, y), (15, y)], fill=tuple(int(a + (b - a) * t) for a, b in zip((52, 76, 160), (28, 42, 104))) + (255,))
    d.ellipse([10, 2, 14, 6], fill=GOLD + (255,))                                    # the sun
    d.point([(12, 3), (11, 4)], fill=(255, 238, 160, 255))
    d.line([(1, 3), (4, 3)], fill=SKY + (255,)); d.line([(5, 6), (8, 6)], fill=SKY + (255,))   # clouds
    d.polygon([(6, 18), (10, 12), (15, 18)], fill=(64, 92, 170, 255))                # hills
    d.polygon([(0, 18), (3, 14), (7, 18)], fill=(78, 108, 186, 255))
    d.line([(9, 13), (10, 12), (11, 13)], fill=CREAM + (255,))                       # snow
    d.line([(3, 22), (3, 12)], fill=GOLD_D + (255,)); d.line([(4, 22), (4, 15)], fill=GOLD_D + (255,))   # the tree
    for x, y in ((2, 9), (3, 8), (4, 9), (1, 11), (3, 10), (5, 11), (2, 12), (4, 12), (6, 13), (1, 13), (0, 10), (5, 9), (3, 11)):
        d.point((x, y), fill=GOLD + (255,))
    for x, y in ((7, 8), (9, 10), (13, 9)):                                          # cranes
        d.line([(x - 1, y - 1), (x, y), (x + 1, y - 1)], fill=CREAM + (255,))
    for y in (20, 22, 24):                                                           # the river
        for x in range(16):
            if (x + y // 2) % 4 < 2:
                d.point((x, y + (x // 3) % 2), fill=GOLD + (255,))
    for x in (8, 11, 14):                                                            # reeds
        d.line([(x, 19), (x, 16)], fill=GOLD_D + (255,)); d.point((x, 15), fill=GOLD + (255,))
    return img


def _flowers():
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    for x0, x1, y1 in ((8, 3, 5), (8, 6, 3), (8, 8, 1), (8, 10, 4), (8, 13, 6), (8, 5, 9), (8, 11, 9)):
        d.line([(x0, 15), (x1, y1)], fill=(58, 116, 54, 255))
    for x, y in ((4, 11), (11, 12), (6, 7), (10, 7), (12, 9)):
        d.point((x, y), fill=(104, 158, 70, 255))
    for (x, y), c in (((3, 4), (196, 48, 52)), ((6, 2), (240, 232, 214)), ((8, 1), GOLD), ((10, 3), (96, 128, 206)), ((13, 5), (196, 48, 52)),
                      ((5, 8), (96, 128, 206)), ((11, 8), (240, 232, 214))):
        d.rectangle([x - 1, y - 1, x + 1, y + 1], fill=c + (255,))
        d.point((x, y), fill=(255, 238, 160, 255) if c != GOLD else (160, 116, 40, 255))
    return img


def _larder():
    """4 x 4 patches for small boxes: 0 carrot 1 turnip 2 fish 3 pastry 4 cream 5 jam 6 dough 7 grape
    8 leek 9 onion 10 russet plumage 11 teal 12 pie lattice 13 wine 14 sponge 15 soap."""
    img = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(img)
    cols = [((226, 126, 40), (246, 164, 80)), ((150, 70, 130), (226, 200, 214)), ((158, 168, 180), (214, 222, 230)), ((214, 160, 80), (240, 198, 120)),
            ((244, 236, 214), (255, 252, 240)), ((160, 30, 44), (220, 80, 80)), ((226, 206, 164), (242, 228, 196)), ((92, 50, 120), (150, 104, 176)),
            ((176, 204, 140), (226, 236, 200)), ((204, 160, 96), (236, 204, 150)), ((146, 80, 44), (190, 120, 70)), ((36, 104, 96), (80, 160, 140)),
            ((206, 150, 70), (120, 40, 40)), ((104, 20, 40), (150, 44, 60)), ((222, 190, 110), (170, 134, 70)), ((226, 190, 196), (246, 226, 228))]
    for i, (c, hi) in enumerate(cols):
        x, y = i % 4 * 4, i // 4 * 4
        d.rectangle([x, y, x + 3, y + 3], fill=c + (255,))
        d.point([(x + 1, y + 1), (x + 2, y + 1)], fill=hi + (255,))
        d.point([(x + 3, y + 3), (x + 2, y + 3)], fill=tuple(max(0, v - 30) for v in c) + (255,))
        if i == 12:                                                                  # the lattice: jam between crossed strips
            d.point([(x + 1, y + 1), (x + 3, y + 1), (x + 1, y + 3), (x + 3, y + 3)], fill=hi + (255,))
            d.point([(x + 2, y + 1)], fill=c + (255,))
        if i == 2:                                                                   # scales
            d.point([(x, y), (x + 2, y + 2), (x + 3, y)], fill=(112, 124, 140, 255))
    return img


def _textures():
    def glass(x, y, r):
        k = (x + y) % 16
        return (238, 246, 250) if k in (3, 4) else (172, 196, 210) if k in (10, 11, 12) else (200, 218, 226)

    def water(x, y, r):
        w = math.sin(x * 0.8 + math.sin(y * 0.9) * 2.0)
        return (132, 180, 214) if w > 0.82 else (40, 86, 138) if w < -0.8 else (58, 112, 164)

    def staves(x, y, r):
        if x % 4 == 3:
            return (84, 58, 34)
        g = math.sin(y * 0.8 + (x // 4) * 2.3)
        return (170, 128, 80) if g > 0.7 and x % 4 == 1 else (128, 90, 52) if g < -0.8 else (150, 108, 64)

    def carved(x, y, r):
        """A press door, 7 wide and 26 tall: two framed panels, a lozenge with a gilt stud in each."""
        if x > 6 or y > 25:
            return (70, 46, 30)
        if x in (0, 6) or y in (0, 12, 13, 25):
            return (52, 34, 22)
        if x in (1, 5) or y in (1, 11, 14, 24):
            return (106, 74, 48)
        cy = 6 if y < 13 else 19
        dd = abs(x - 3) + abs(y - cy) * 0.6
        if dd == 0:
            return GOLD
        if dd <= 1.3:
            return (112, 80, 52)
        if dd <= 2.5:
            return (58, 38, 24)
        return (86, 58, 38) if x == 3 else (76, 50, 32)

    def chess(x, y, r):
        return (228, 210, 166) if (x + y) % 2 == 0 else (50, 34, 24)

    def weave(x, y, r):
        dd = abs(x % 8 - 3.5) + abs(y % 8 - 3.5)
        if dd < 1.5:
            return GOLD
        if dd < 2.5:
            return NAVY
        if y % 8 == 7:
            return GOLD_D if x % 2 else GOLD
        if x % 8 == 7 and y % 8 in (3, 4):
            return (160, 40, 44)
        return BLUE if y % 2 else (46, 68, 148)

    def warp(x, y, r):
        return ((230, 220, 194) if y % 5 else (200, 188, 160)) if x % 2 == 0 else None

    def brick(x, y, r):
        row = y // 4
        if y % 4 == 3 or (x + row * 4) % 8 == 7:
            return (158, 144, 126)
        b = ((x + row * 4) // 8 + row * 3) % 4
        return ((152, 80, 58), (170, 94, 64), (134, 68, 52), (160, 86, 56))[b]

    def wicker(x, y, r):
        if (x // 2 + y // 2) % 2:
            return (184, 146, 84) if x % 2 == 0 else (150, 114, 62)
        return (140, 104, 56) if y % 2 == 0 else (108, 78, 40)

    def music(x, y, r):
        if x in (0, 15) or y in (0, 15):
            return (214, 198, 160)
        if y in (3, 7, 11):
            return (120, 108, 92)
        if y in (2, 4, 6, 8, 10, 12) and (x * 7 + y * 3) % 5 == 0 and 1 < x < 14:
            return (30, 26, 24)
        if (x, y) in ((2, 2), (2, 4)):
            return (160, 40, 44)
        return (236, 224, 194)

    def page(x, y, r):
        if (x, y) in ((2, 2), (3, 2), (2, 3), (3, 3)):
            return (160, 40, 44)
        if y % 2 == 0 and 2 <= y <= 13 and 2 <= x <= 13 and (x + y * 5) % 7 != 0:
            return (96, 86, 76)
        return (238, 228, 200)

    def feather(x, y, r):
        if (y + (x // 2) % 2) % 3 == 0:
            return (70, 50, 36)
        return (132, 98, 66) if (x + y) % 5 == 0 else (110, 80, 54)

    def breast(x, y, r):
        return (104, 78, 56) if (x * 3 + y * 5) % 7 == 0 else (228, 212, 180)

    def coals(x, y, r):
        k = (x * 13 + y * 7 + (x * y) % 5) % 11
        return (255, 196, 84) if k == 0 else (236, 106, 34) if k in (1, 5) else (120, 36, 20) if k == 3 else (34, 27, 25)

    def towel(x, y, r):
        if y % 8 in (2, 4):
            return (58, 82, 160)
        if y % 8 == 3:
            return GOLD
        return (238, 232, 216) if (x + y) % 2 else (226, 220, 202)

    def china(x, y, r):
        if y % 8 in (1, 6):
            return (52, 78, 158)
        if y % 8 in (3, 4) and (x + y) % 4 == 0:
            return (84, 112, 186)
        return (240, 240, 234)

    def globe(x, y, r):
        land = math.sin(x * 0.75 + 1.0) * math.cos(y * 0.6 + 0.4) + 0.5 * math.sin((x + y) * 0.9)
        if land > 0.55:
            return (176, 160, 96) if land > 0.95 else (112, 142, 84)
        if x % 8 == 0 or y % 8 == 0:
            return (96, 138, 184)
        return (52, 96, 152)

    def limestone(x, y, r):
        if (x * 5 + y * 11) % 17 == 0:
            return (184, 174, 154)
        if (x + y * 3) % 13 == 0:
            return (232, 226, 210)
        return (216, 208, 190) if (y // 4 + x // 8) % 2 else (210, 201, 182)

    def keys(x, y, r):
        """Even rows the white keys, odd rows the black keys between them."""
        if y % 2 and x % 5 in (1, 3):
            return (26, 24, 26)
        return (244, 240, 228) if x % 2 else (224, 218, 202)

    return {"living_glass": _tex(glass, 60, 2), "living_water": _tex(water, 61, 3), "living_staves": _tex(staves, 62), "living_carved": _tex(carved, 63, 3, (16, 32)),
            "living_chess": _tex(chess, 64, 2), "living_weave": _tex(weave, 65, 3), "living_warp": _tex(warp, 66, 2), "living_brick": _tex(brick, 67, 6),
            "living_wicker": _tex(wicker, 68), "living_music": _tex(music, 69, 2), "living_page": _tex(page, 70, 2), "living_feather": _tex(feather, 71),
            "living_breast": _tex(breast, 72, 3), "living_coals": _tex(coals, 73, 3), "living_towel": _tex(towel, 74, 2), "living_china": _tex(china, 75, 2),
            "living_globe": _tex(globe, 76, 3), "living_limestone": _tex(limestone, 77, 3), "living_keys": _tex(keys, 78, 1),
            "living_screen": _screen(), "living_flowers": _flowers(), "living_larder": _larder()}


def flat(els):
    return [e for item in els for e in (flat(item) if isinstance(item, list) else [item])]


def flip(els, i=0):
    """The elements mirrored through the block's middle along axis i (0: x -> 16 - x, east-west; 2: z, north-south)."""
    pair = (("west", "east"), None, ("north", "south"))[i]
    out = []
    for e in flat(els):
        e = copy.deepcopy(e)
        a, b = e["from"][i], e["to"][i]
        e["from"][i], e["to"][i] = 16 - b, 16 - a
        f = e["faces"]
        p, q = f.pop(pair[0], None), f.pop(pair[1], None)
        if p:
            f[pair[1]] = p
        if q:
            f[pair[0]] = q
        r = e.get("rotation")
        if r:
            r["origin"][i] = 16 - r["origin"][i]
            if r["axis"] != "xyz"[i]:
                r["angle"] = -r["angle"]
        out.append(e)
    return out


def register(F):
    B = F.box
    F.mats.update(_textures())
    W, O, G, I, VB = "walnut", "oak", "gold", "iron", "velvet_blue"
    GLASS, WATER, STAVES, CARVED, CHESS, WEAVE, WARP, BRICK = ("living_" + n for n in ("glass", "water", "staves", "carved", "chess", "weave", "warp", "brick"))
    WICKER, MUSIC, PAGE, FEATHER, BREAST, COALS, TOWEL, CHINA = ("living_" + n for n in ("wicker", "music", "page", "feather", "breast", "coals", "towel", "china"))
    GLOBE, LS, KEYS, SCREEN, FLOWERS = ("living_" + n for n in ("globe", "limestone", "keys", "screen", "flowers"))

    def block(bid, name, parts, **kw):
        if parts and not (isinstance(parts[0], list) and kw.pop("multi", False)):
            parts = [parts]
        F.block(bid, name, [flat(p) for p in parts], **kw)

    def both(lo, hi, mat, **kw):
        """The box and its mirror image east of the middle."""
        e = B(lo, hi, mat, **kw)
        return [e] + flip([e])

    def patch(i):
        u = (i % 4 * 4, i // 4 * 4, i % 4 * 4 + 4, i // 4 * 4 + 4)
        return {f: u for f in FACES}
    CRUST = {f: (0, 8, 8, 16) for f in FACES}

    def food(lo, hi, i, **kw):
        """The shared food sheet: 0 bread 1 cheese 2 meat 3 red fruit 4 greens 5 white 6 brown 7 pink, 8 the crust."""
        return B(lo, hi, "food", uv=CRUST if i == 8 else patch(i), **kw)

    def lard(lo, hi, i, **kw):
        return B(lo, hi, "living_larder", uv=patch(i), **kw)

    def octa(cx, cz, r, y0, y1, mat, **kw):
        """An eight-sided slab: four boxes, two of them turned 45."""
        k, e = r * 0.4142, min(0.02, (y1 - y0) / 4)
        return [B((cx - r, y0, cz - k), (cx + r, y1, cz + k), mat, **kw), B((cx - k, y0, cz - r), (cx + k, y1, cz + r), mat, **kw),
                B((cx - r, y0 + e, cz - k), (cx + r, y1 - e, cz + k), mat, rot=("y", 45, (cx, y0, cz)), **kw),
                B((cx - r, y0 + e, cz - k), (cx + r, y1 - e, cz + k), mat, rot=("y", -45, (cx, y0, cz)), **kw)]

    def ring(axis, c, a, t, w, mat, spokes=0.0):
        """An eight-sided upright wheel about ``axis`` ("x" or "z") through c: apothem a, rim t thick and w wide."""
        cx, cy, cz = c
        s, h = a * 0.4142, w / 2

        def bar(u0, u1, v0, v1, ang=0, hh=h):
            lo, hi = ((cx + u0, cy + v0, cz - hh), (cx + u1, cy + v1, cz + hh)) if axis == "z" else ((cx - hh, cy + v0, cz + u0), (cx + hh, cy + v1, cz + u1))
            return B(lo, hi, mat, rot=(axis, ang, c) if ang else None)
        els = [bar(-a, -a + t, -s, s), bar(a - t, a, -s, s)]
        for ang in (0, 45, -45):
            els += [bar(-s, s, a - t, a, ang), bar(-s, s, -a, -a + t, ang)]
            if spokes:
                els.append(bar(-spokes / 2, spokes / 2, t - a, a - t, ang, h * 0.6))
        if spokes:
            els.append(bar(t - a, a - t, -spokes / 2, spokes / 2, 0, h * 0.6))
        return els

    def ball(c, r, mat, **kw):
        cx, cy, cz = c
        a, b, d, q = r, r * 0.78, r * 0.42, r * 0.6
        return [B((cx - x, cy - y, cz - z), (cx + x, cy + y, cz + z), mat, **kw)
                for x, y, z in ((a, d, d), (d, a, d), (d, d, a), (b, b, d), (b, d, b), (d, b, b), (q, q, q))]

    def candle(x, y, z, h=3.0, w=1.0):
        return [B((x - w / 2, y, z - w / 2), (x + w / 2, y + h, z + w / 2), "wax"), B((x - 0.1, y + h, z - 0.1), (x + 0.1, y + h + 0.4, z + 0.1), "soot"),
                F.cross((x, y + h + 0.2, z), 2.4, 3.2, "flame")]

    def stick(x, y, z):
        """A candle in a gilt pan."""
        return [octa(x, z, 1.4, y, y + 0.35, G), B((x - 0.7, y + 0.35, z - 0.7), (x + 0.7, y + 0.9, z + 0.7), G), B((x + 1.2, y + 0.1, z - 0.3), (x + 2.1, y + 0.5, z + 0.3), G)]

    # ================================================================ the bedchamber
    def wardrobe(upper):
        y0, y1 = (0, 13) if upper else (3, 16)
        v = (0, 6.5) if upper else (6.5, 13)
        els = [B((0.5, 0 if upper else 2, 5.5), (15.5, 13 if upper else 16, 16), W),
               both((1, y0, 5), (8, y1, 5.5), CARVED, uv={"north": (0, v[0], 7, v[1])}),                 # the doors
               B((7.8, y0, 4.8), (8.2, y1, 5.05), G),                                                    # the gilt astragal between them
               both((0.3, y0 + 1, 7), (0.5, y1 - 1, 14.5), O)]                                           # a panel in each side
        for h in ((3, 9.5) if upper else (5, 12)):
            els += both((0.55, h, 4.75), (2.8, h + 0.8, 5), G) + both((0.4, h - 0.2, 4.7), (1, h + 1, 5.6), G)   # strap hinges
        if upper:
            els += [B((0, 13, 4.5), (16, 14.5, 16), W), B((-0.5, 14.5, 4), (16.5, 16, 16), W), B((-0.3, 14, 4.25), (16.3, 14.5, 16), G),   # the cornice
                    B((3, 16, 4.5), (13, 17.5, 6), W), B((5, 17.5, 4.5), (11, 19, 6), W), B((6.5, 19, 4.5), (9.5, 20, 6), W),            # the crest
                    B((2.8, 17.3, 4.4), (13.2, 17.6, 6.1), G), B((4.8, 18.8, 4.4), (11.2, 19.1, 6.1), G),
                    B((6.5, 16.4, 4.15), (9.5, 19.4, 4.5), G), B((7, 15.6, 4.15), (9, 16.4, 4.5), G), B((7, 16.8, 4.05), (9, 19, 4.15), VB),      # its shield
                    B((7.6, 17.3, 3.95), (8.4, 18.5, 4.05), G),
                    B((7.25, 20, 4.75), (8.75, 21, 5.75), G), B((7.6, 21, 5), (8.4, 21.8, 5.5), G),
                    both((0, 16, 4.5), (2, 17.5, 6.5), G), both((0.5, 17.5, 5), (1.5, 18.6, 6), G)]                                      # urns on the corners
        else:
            els += [B((0, 0, 4.5), (16, 2, 16), W), B((-0.2, 2, 4.3), (16.2, 2.5, 16), G),
                    both((6.7, 12.5, 4.4), (7.4, 15.2, 5), G), both((6.75, 10.4, 4.85), (7.35, 11.6, 5), "black_steel"),                 # pulls, locks
                    B((7.7, 5, 4.55), (8.5, 9.2, 5.1), VB), B((7.6, 5, 4.5), (8.6, 5.7, 5.15), G),                                       # a sleeve caught in the doors
                    both((0.3, 0, 4.2), (2.3, 1.2, 6.2), G)]                                                                             # gilt paws
        return els
    block("castle_wardrobe", "Castle Wardrobe", [wardrobe(False), wardrobe(True)], multi=True, shape=(0, 0, 4.5, 16, 16, 16))

    washstand = [both((2, 0, 3.5), (3.5, 11, 5), W), both((2, 0, 11), (3.5, 11, 12.5), W),
                 both((1.8, 0, 3.3), (3.7, 1, 5.2), G), both((1.8, 0, 10.8), (3.7, 1, 12.7), G), both((1.85, 7.6, 3.35), (3.65, 8.2, 5.15), G),
                 B((2.5, 3.5, 4), (13.5, 4.5, 12.5), O), B((2.5, 9, 3.8), (13.5, 11, 12.7), W),
                 B((5, 9.4, 3.6), (11, 10.6, 3.8), O), B((7.5, 9.7, 3.2), (8.5, 10.3, 3.6), G),                    # the drawer
                 B((1, 11, 2.5), (15, 12, 13.5), LS), B((0.9, 11.3, 2.4), (15.1, 11.6, 13.6), G),                  # the stone top
                 B((1, 12, 12.5), (15, 17, 13.5), W), B((0.9, 17, 12.3), (15.1, 17.5, 13.6), G), B((4, 17.5, 12.5), (12, 18.6, 13.5), W),
                 B((7, 18.6, 12.6), (9, 19.6, 13.4), G), B((2.5, 13, 12.3), (13.5, 16, 12.5), CHINA),              # tiles on the splashback
                 octa(6, 7.5, 4, 12, 14.4, CHINA), octa(6, 7.5, 2.2, 12, 12.6, CHINA), octa(6, 7.5, 4.15, 14.1, 14.4, VB),   # the basin
                 octa(6, 7.5, 3.3, 14.35, 14.45, WATER, faces=("up",)),
                 B((11, 12, 4.6), (13.8, 15.6, 7.4), CHINA), B((11.6, 15.6, 5.2), (13.2, 17.6, 6.8), CHINA),       # the ewer
                 B((11.3, 17.6, 4.9), (13.5, 18.1, 7.1), CHINA), B((10.6, 17.5, 5.6), (11.3, 18.2, 6.4), CHINA),
                 B((13.8, 13.4, 5.7), (14.6, 17.2, 6.3), G), B((13.2, 16.7, 5.7), (14.6, 17.3, 6.3), G), B((10.9, 14.9, 4.5), (13.9, 15.3, 7.5), G),
                 B((10.6, 12, 9.4), (13.8, 12.4, 11.6), G), lard((11.3, 12.4, 9.9), (13, 13.1, 11.1), 15),         # the soap
                 B((4, 4.5, 5.5), (9.5, 6, 11), TOWEL), B((4.3, 6, 5.8), (9.2, 7.2, 10.7), "linen"), B((10.5, 4.5, 6), (13, 6.5, 9.5), CHINA),   # on the shelf
                 B((10.3, 6.5, 5.8), (13.2, 6.9, 9.7), CHINA),
                 B((0.5, 9.9, 4.5), (0.9, 10.3, 11.5), I), B((0.5, 9.9, 4.5), (2, 10.3, 4.9), I), B((0.5, 9.9, 11.1), (2, 10.3, 11.5), I),   # the towel rail
                 B((0.1, 5.2, 5.6), (1.3, 10.5, 10.2), TOWEL)]
    block("castle_washstand", "Castle Washstand", washstand, shape=(1, 0, 2.5, 15, 14, 13.5))

    mirror_ = [both((0.5, 0, 3), (2.5, 1.5, 13), W), both((0.3, 0, 2.5), (2.7, 1, 4.2), G), both((0.3, 0, 11.8), (2.7, 1, 13.5), G),
               both((0.75, 1.5, 7), (2.25, 21, 9), W), both((0.5, 6, 6.75), (2.5, 7, 9.25), G),
               both((0.5, 21, 6.75), (2.5, 22, 9.25), G), both((1, 22, 7.25), (2, 23.6, 8.75), G),
               both((2.25, 15.4, 7.4), (3.2, 16.6, 8.6), G),                                                      # the pivots
               B((2.25, 2.5, 7.5), (13.75, 3.6, 8.5), W),
               both((3, 4.5, 7.2), (4.5, 27.5, 8.8), G), B((3, 4.5, 7.2), (13, 6, 8.8), G), B((3, 26, 7.2), (13, 27.5, 8.8), G),   # the frame
               both((2.7, 4.2, 7), (4.8, 6.3, 9), G), both((2.7, 25.7, 7), (4.8, 27.8, 9), G),
               B((4.5, 27.5, 7.3), (11.5, 28.6, 8.7), G), B((6, 28.6, 7.3), (10, 29.6, 8.7), G), B((7.2, 29.6, 7.5), (8.8, 31, 8.5), G),
               B((7.4, 28, 7.1), (8.6, 29.2, 7.3), VB), both((3.4, 15.4, 7.05), (4.1, 16.6, 7.2), VB),
               B((4.5, 6, 7.7), (11.5, 26, 7.95), GLASS, faces=("north",)), B((4.5, 6, 7.95), (11.5, 26, 8.6), W),
               both((4.5, 6, 7.5), (4.9, 26, 7.7), W), B((4.5, 6, 7.5), (11.5, 6.4, 7.7), W), B((4.5, 25.6, 7.5), (11.5, 26, 7.7), W)]
    block("castle_mirror", "Castle Mirror", mirror_, shape=(0.5, 0, 3, 15.5, 24, 13))

    def tub(head):
        """Half a coopered tub, its closed end at z = 0; the foot is the same turned round."""
        end, cor = (14, 12.5) if head else (11, 11)
        els = [both((0, 1, 3), (1.5, 11, 16), STAVES), both((1, 1, 1), (3.5, cor, 3.5), STAVES), B((3, 1, 0), (13, end, 1.5), STAVES),
               B((1.5, 1, 1.5), (14.5, 2, 16), O), B((0.5, 0, 4), (15.5, 1, 6), W), B((0.5, 0, 12), (15.5, 1, 14), W)]
        for y in (3, 6.2):                                                                                         # iron hoops
            els += [both((-0.15, y, 2.85), (0.6, y + 0.8, 16), I), both((0.85, y, 0.85), (3.5, y + 0.8, 3.5), I), B((2.85, y, -0.15), (13.15, y + 0.8, 0.6), I)]
        for z0, z1, drop in ((3, 6.5, 2.4), (6.5, 11.5, 3.4), (11.5, 16, 2.0)):                                    # the linen lining over the rim
            els += both((-0.4, 11 - drop, z0), (1.9, 11.3, z1), "linen")
        els += [both((1.5, 2, 3), (1.75, 11, 16), "linen"), both((0.7, cor - 2.2, 0.7), (3.8, cor + 0.3, 3.8), "linen"),
                B((3, end - (4 if head else 3), -0.4), (13, end + 0.3, 1.9), "linen"), B((3, 2, 1.5), (13, end, 1.75), "linen"),
                B((1.75, 8.6, 1.75), (14.25, 8.7, 16), WATER, faces=("up",))]
        if head:
            els += [B((4.5, 14.3, -0.5), (11.5, 16.2, 2.3), TOWEL), B((4.3, 14.6, 0.2), (11.7, 15.9, 0.8), G)]      # a rolled towel for the neck
        else:
            els += [B((-0.6, 11.3, 6), (16.6, 12, 10.5), "pine"), both((-0.6, 10.2, 6.5), (-0.1, 11.3, 10), "pine"),   # the bath board
                    B((2.5, 12, 6.8), (5.5, 12.4, 9.6), G), lard((3.2, 12.4, 7.4), (4.9, 13.1, 9), 15),
                    lard((6.5, 12, 7), (9.3, 13.6, 9.6), 14),                                                       # a sponge
                    B((10.5, 12, 6.8), (13.3, 15, 9.6), "steel"), B((11.1, 15, 7.4), (12.7, 16.6, 9), "steel"), B((10.8, 16.6, 7.1), (13, 17, 9.3), "steel"),
                    B((13.3, 13, 7.9), (14.1, 16.4, 8.5), "steel"), B((10.4, 14, 6.7), (13.4, 14.4, 9.7), G)]
        return els
    # like the beds: part 1 (the head) is the block at the wall, part 0 (the foot) the one behind it (to the south)
    block("castle_bathtub", "Castle Bathtub", [flip(tub(False), 2), tub(True)], multi=True, shape=(0, 0, 0, 16, 11, 16))

    stool = [both((3.5, 0, 3.5), (5, 6, 5), W), both((3.5, 0, 11), (5, 6, 12.5), W), both((3.3, 0, 3.3), (5.2, 0.9, 5.2), G), both((3.3, 0, 10.8), (5.2, 0.9, 12.7), G),
             both((3.35, 3.6, 3.35), (5.15, 4.2, 5.15), G), both((3.35, 3.6, 10.85), (5.15, 4.2, 12.65), G),
             B((5, 2, 3.9), (11, 2.8, 4.6), W), B((5, 2, 11.4), (11, 2.8, 12.1), W), both((3.9, 2, 5), (4.6, 2.8, 11), W), B((4.6, 2.1, 7.6), (11.4, 2.7, 8.4), W),
             B((3, 6, 3), (13, 7.8, 13), W), B((2.9, 6.3, 2.9), (13.1, 6.8, 13.1), G),
             both((4.5, 6.9, 2.85), (7, 7.5, 3), O), both((4.5, 6.9, 13), (7, 7.5, 13.15), O),
             B((3.3, 7.8, 3.3), (12.7, 9.4, 12.7), VB), B((4.2, 9.4, 4.2), (11.8, 10, 11.8), VB), B((3.15, 7.8, 3.15), (12.85, 8.2, 12.85), G),
             both((2.6, 4.8, 2.6), (3.3, 6.3, 3.3), G), both((2.6, 4.8, 12.7), (3.3, 6.3, 13.4), G)]
    stool += [B((x - 0.3, 10, z - 0.3), (x + 0.3, 10.15, z + 0.3), G) for x in (6, 10) for z in (6, 10)] + [B((7.7, 10, 7.7), (8.3, 10.15, 8.3), G)]
    block("castle_stool", "Castle Stool", stool, shape=(3, 0, 3, 13, 10, 13))

    def leaf(i):
        cx, ang = (2.85, 8, 13.15)[i], (22.5, -22.5, 22.5)[i]
        r, a, b = ("y", ang, (cx, 0, 8)), cx - 2.8, cx + 2.8
        un, us = ((2 - i) * 16 / 3, 0, (3 - i) * 16 / 3, 13), (i * 16 / 3, 0, (i + 1) * 16 / 3, 13)
        els = [B((a + 0.3, 2, 7.7), (b - 0.3, 27, 8.3), SCREEN, rot=r, uv={"north": un, "south": us}, faces=("north", "south")),
               B((a, 1.2, 7.5), (a + 0.4, 27.6, 8.5), W, rot=r), B((b - 0.4, 1.2, 7.5), (b, 27.6, 8.5), W, rot=r),
               B((a, 1.2, 7.5), (b, 2.2, 8.5), W, rot=r), B((a, 26.8, 7.5), (b, 27.6, 8.5), W, rot=r),
               B((a + 0.8, 27.6, 7.6), (b - 0.8, 28.4, 8.4), G, rot=r), B((cx - 0.7, 28.4, 7.6), (cx + 0.7, 29.2, 8.4), G, rot=r),
               B((a, 0, 7.5), (a + 0.7, 1.2, 8.5), W, rot=r), B((b - 0.7, 0, 7.5), (b, 1.2, 8.5), W, rot=r),
               B((a + 0.3, 2.2, 7.6), (b - 0.3, 2.7, 8.4), G, rot=r), B((a + 0.3, 26.3, 7.6), (b - 0.3, 26.8, 8.4), G, rot=r)]
        if i == 0:                                                                                                  # a shift thrown over the west leaf
            els += [B((cx - 1.7, 19, 7.1), (cx + 1.7, 29, 7.5), "linen", rot=r), B((cx - 1.7, 23.5, 8.5), (cx + 1.7, 29, 8.9), "linen", rot=r),
                    B((cx - 1.7, 28.6, 7.1), (cx + 1.7, 29.4, 8.9), "linen", rot=r), B((cx - 1.75, 19, 7.05), (cx + 1.75, 19.6, 7.5), G, rot=r),
                    B((cx - 0.4, 21, 6.95), (cx + 0.4, 27, 7.1), VB, rot=r)]
        return els
    screen = [leaf(0), leaf(1), leaf(2)]
    for y in (6, 14, 22):                                                                                           # hinges at the folds
        screen += [B((5.1, y, 6.55), (5.75, y + 1.2, 7.3), G), B((10.25, y, 8.7), (10.9, y + 1.2, 9.45), G)]
    block("castle_screen", "Castle Screen", screen, shape=(0, 0, 6, 16, 24, 10))

    privy = [B((0, 0, 5), (16, 9, 16), O), B((0, 9, 4.5), (16, 10, 16), W), both((0.8, 1.5, 4.8), (7.4, 7.6, 5), "pine"), both((1.6, 2.3, 4.7), (6.6, 6.8, 4.8), O),
             both((0, 0, 4.6), (0.8, 9, 5), W), B((7.4, 0, 4.6), (8.6, 9, 5), W), both((1.2, 8, 4.7), (1.7, 8.5, 4.8), I), both((6.5, 8, 4.7), (7, 8.5, 4.8), I),
             B((2, 0, 1.5), (14, 1.5, 4.6), O), B((2, 1.5, 1.4), (14, 1.7, 1.9), W),                              # the step
             B((3.5, 10, 5.5), (12.5, 10.5, 13.3), "pine"), octa(8, 9.4, 2.7, 10.5, 10.56, "soot", faces=("up",)),   # the seat and its hole
             B((4, 10.5, 13.5), (12, 19, 14.3), W), B((4.5, 12, 13.3), (11.5, 12.8, 13.5), O), B((4.5, 16.6, 13.3), (11.5, 17.4, 13.5), O),   # the lid, up
             B((7.4, 14.2, 13.1), (8.6, 15.4, 13.5), G), both((5, 10.5, 13.1), (6.2, 11.4, 14.4), I),
             B((0, 10, 14.8), (16, 22, 16), O), B((0, 22, 14.4), (16, 23, 16), W), both((0, 10, 5.5), (1, 14.5, 14.8), O), both((0, 14.5, 5.2), (1.2, 15.2, 14.8), W),
             B((12.5, 10, 6), (15, 12.2, 9.5), WICKER), B((12.3, 12.2, 5.8), (15.2, 12.6, 9.7), WICKER), B((12.8, 12.4, 6.3), (14.7, 13.2, 9.2), "straw"),
             lard((1.9, 15, 14.3), (3.9, 18, 14.8), 7), food((2.4, 18, 14.4), (3.4, 20.8, 14.8), 4), B((2.2, 17.8, 14.25), (3.6, 18.3, 14.85), VB),   # lavender on a nail
             B((2.7, 20.8, 14.4), (3.1, 21.2, 14.8), I)]
    block("castle_privy", "Castle Privy", privy, shape=(0, 0, 4.5, 16, 10, 16))

    # ================================================================ the music room and the solar
    rs = ("z", -22.5, (5.75, 1.5, 8))
    harp = [B((1, 0, 5.5), (12, 1.5, 10.5), W), B((0.9, 1.5, 5.4), (12.1, 1.9, 10.6), G),
            B((0.7, 0, 5.2), (2.7, 0.8, 6.7), G), B((0.7, 0, 9.3), (2.7, 0.8, 10.8), G), B((10.3, 0, 5.2), (12.3, 0.8, 6.7), G), B((10.3, 0, 9.3), (12.3, 0.8, 10.8), G),
            B((2.2, 1.9, 7.2), (3.8, 25, 8.8), G), B((1.8, 1.9, 6.8), (4.2, 3.5, 9.2), G), B((1.9, 4.3, 6.9), (4.1, 4.9, 9.1), W),      # the column
            B((1.9, 12, 6.9), (4.1, 12.6, 9.1), W), B((1.9, 13.2, 6.9), (4.1, 13.8, 9.1), W), B((1.9, 21.5, 6.9), (4.1, 22.1, 9.1), W),
            B((1.6, 23, 6.6), (4.4, 24.2, 9.4), G), B((1.3, 24.2, 6.3), (4.7, 25.5, 9.7), G), B((1.7, 25.5, 6.7), (4.3, 27.5, 9.3), G),
            B((1.5, 27.5, 6.5), (2.3, 28.6, 7.3), G), B((3.7, 27.5, 6.5), (4.5, 28.6, 7.3), G), B((1.5, 27.5, 8.7), (2.3, 28.6, 9.5), G),
            B((3.7, 27.5, 8.7), (4.5, 28.6, 9.5), G), B((2.5, 27.5, 7.5), (3.5, 29.4, 8.5), G), B((2.2, 26, 6.55), (3.8, 27, 6.7), VB),
            B((4.5, 1.5, 6.25), (7, 24, 9.75), W, rot=rs), B((4.3, 1.5, 6.5), (4.5, 24, 9.5), "pine", rot=rs),                           # the soundbox
            B((4.25, 6, 6.15), (7.1, 6.6, 9.85), G, rot=rs), B((4.25, 14, 6.15), (7.1, 14.6, 9.85), G, rot=rs), B((4.25, 21.5, 6.15), (7.1, 22.1, 9.85), G, rot=rs),
            B((7, 9, 7.2), (7.15, 10.6, 8.8), "soot", rot=rs), B((7, 16.5, 7.4), (7.15, 17.7, 8.6), "soot", rot=rs),
            B((4, 23.5, 7.3), (8.5, 25.5, 8.7), G), B((8, 22.6, 7.3), (12, 24.6, 8.7), G), B((11.5, 22, 7.3), (15.3, 24, 8.7), G),          # the neck
            B((13.6, 21, 7.1), (15.6, 24.6, 8.9), G), B((14.1, 24.6, 7.5), (15.1, 25.6, 8.5), G)]
    for i in range(10):
        x = 4.7 + 0.8 * i
        top = 23.5 if x < 8.25 else 22.6 if x < 11.75 else 22
        harp += [B((x - 0.1, max(1.9, 2.0 + (x - 4.5) * 2.414), 7.9), (x + 0.1, top, 8.1), "velvet_red" if i % 7 == 0 else VB if i % 7 == 3 else "wax"),
                 B((x - 0.2, top + 0.6, 7.1), (x + 0.2, top + 1, 7.3), "black_steel")]
    block("castle_harp", "Castle Harp", harp, shape=(1, 0, 5.5, 15, 24, 10.5))

    rd, rl = ("x", 22.5, (8, 17, 8)), ("x", 22.5, (9.2, 0, 4))
    music = [B((7.4, 0, 8), (8.6, 1.2, 13), W), B((7.3, 0, 12.2), (8.7, 1.5, 13.4), G), B((7, 1.2, 7), (9, 2.6, 9), W), B((6.8, 2.6, 6.8), (9.2, 3.1, 9.2), G),
             B((7.5, 3.1, 7.5), (8.5, 17.5, 8.5), W), B((7.2, 9.5, 7.2), (8.8, 10.8, 8.8), G), B((8.8, 9.8, 7.7), (10, 10.4, 8.3), G), B((7.2, 16.3, 7.2), (8.8, 17.3, 8.8), G),
             B((3, 17, 7.6), (13, 27, 8.4), W, rot=rd), B((3, 17, 6.2), (13, 18, 7.6), W, rot=rd), B((2.8, 17.9, 6.1), (13.2, 18.2, 6.4), G, rot=rd),
             B((2.8, 26.6, 7.45), (13.2, 27.4, 8.55), G, rot=rd), B((6.5, 27.4, 7.6), (9.5, 28.5, 8.4), G, rot=rd), B((7.4, 28.5, 7.6), (8.6, 29.3, 8.4), G, rot=rd),
             B((4, 20, 8.4), (12, 24, 8.6), O, rot=rd),
             B((3.8, 18, 7.4), (8.2, 25.6, 7.6), MUSIC, rot=rd), B((7.9, 18, 7.2), (12.4, 26, 7.4), MUSIC, rot=rd),                        # the sheets
             B((11.6, 24.6, 7), (12.6, 26.3, 7.2), VB, rot=rd),
             # the lute, leaning back on the pole
             B((6.7, 0.8, 1.9), (11.7, 7, 4), W, rot=rl), B((7.5, 0, 2.1), (10.9, 0.8, 4), W, rot=rl), B((7.7, 7, 1.9), (10.7, 8.6, 3.8), W, rot=rl),
             B((6.9, 1, 1.6), (11.5, 6.8, 1.9), "pine", rot=rl), B((7.9, 6.8, 1.6), (10.5, 8.4, 1.9), "pine", rot=rl),
             B((8.4, 4, 1.5), (10, 5.6, 1.6), G, rot=rl), B((8.7, 4.3, 1.45), (9.7, 5.3, 1.5), "soot", rot=rl), B((7.9, 1.8, 1.35), (10.5, 2.3, 1.6), W, rot=rl),
             B((7.2, 2, 4), (11.2, 6.5, 4.4), O, rot=rl), B((8.9, 0.6, 4), (9.5, 7.5, 4.6), W, rot=rl),
             B((8.6, 8.6, 1.9), (9.8, 16, 2.9), W, rot=rl), B((8.7, 8.4, 1.65), (9.7, 16, 1.9), "soot", rot=rl),
             B((8.8, 2.3, 1.4), (9.6, 16, 1.5), WARP, rot=rl, faces=("north",)),
             B((8.5, 16, 1.9), (9.9, 17.1, 4.6), W, rot=rl), B((8, 16.3, 2.5), (10.4, 16.8, 2.9), G, rot=rl), B((8, 16.3, 3.6), (10.4, 16.8, 4), G, rot=rl),
             B((8.6, 12, 1.55), (9.8, 12.3, 1.7), G, rot=rl), B((8.6, 14, 1.55), (9.8, 14.3, 1.7), G, rot=rl)]
    for ang in (45, -45):
        music += [B((7.4, 0, 4), (8.6, 1.2, 8), W, rot=("y", ang, (8, 0, 8))), B((7.3, 0, 3.6), (8.7, 1.5, 4.8), G, rot=("y", ang, (8, 0, 8)))]
    block("castle_music_stand", "Castle Music Stand", music, shape=(3, 0, 2, 13, 24, 13.5))

    globe = [octa(8, 8, 4.6, 0, 1.2, W), octa(8, 8, 4.75, 0.4, 0.8, G), octa(8, 8, 3.1, 1.2, 2.2, W),
             B((7, 2.2, 7), (9, 8, 9), W), B((6.6, 3, 6.6), (9.4, 3.8, 9.4), G), B((6.3, 4.6, 6.3), (9.7, 6.4, 9.7), W), B((6.6, 7.2, 6.6), (9.4, 8, 9.4), G),
             B((5.5, 8, 7.3), (10.5, 9, 8.7), G), both((4.6, 8.6, 7.4), (5.6, 10.5, 8.6), G),
             ring("z", (8, 15.6, 8), 6.7, 0.8, 0.9, G), ball((8, 15.6, 8), 5, GLOBE),
             B((7.6, 20.5, 7.6), (8.4, 21.2, 8.4), G), B((7.6, 10, 7.6), (8.4, 10.7, 8.4), G), B((7.3, 22.3, 7.3), (8.7, 23.3, 8.7), G), B((7.7, 23.3, 7.7), (8.3, 24.2, 8.3), G),
             both((0.9, 15.1, 7.5), (1.6, 16.1, 8.5), G),
             B((1.8, 15.3, 1.8), (14.2, 15.9, 2.6), O), B((1.8, 15.3, 13.4), (14.2, 15.9, 14.2), O),                                       # the horizon ring
             both((1.8, 15.3, 2.6), (2.6, 15.9, 13.4), O), both((1.9, 15.9, 1.9), (2.7, 16.05, 2.7), G), both((1.9, 15.9, 13.3), (2.7, 16.05, 14.1), G)]
    block("castle_globe", "Castle Globe", globe, shape=(2, 0, 2, 14, 22, 14))

    apex = (8, 15, 8)
    rt = ("x", 45, (8, 19.6, 8))
    scope = [B((6.8, 14.3, 6.2), (9.2, 15.8, 9.2), G), B((7.4, 15.8, 7.4), (8.6, 17.6, 8.6), G), B((6.4, 16.6, 7.5), (9.6, 17.4, 8.5), G),
             both((6.3, 16.6, 7.5), (6.9, 20.6, 8.5), G), B((6.3, 19.2, 7.6), (9.7, 20, 8.4), I),                                                                                  # the yoke
             B((7.4, -1, 7.4), (8.6, 15, 8.6), W, rot=("x", -22.5, apex)), B((7.25, -1, 7.25), (8.75, 0.8, 8.75), G, rot=("x", -22.5, apex)),
             B((7.3, 7, 7.3), (8.7, 7.8, 8.7), G, rot=("x", -22.5, apex)),
             B((6.9, 18.5, 0.5), (9.1, 20.7, 11), G, rot=rt), B((6.6, 18.2, -3.2), (9.4, 21, 1), G, rot=rt), B((6.45, 18.05, -3.4), (9.55, 21.15, -2.6), G, rot=rt),
             B((7, 18.6, -3.45), (9, 20.6, -3.4), GLASS, rot=rt, faces=("north",)),
             B((6.8, 18.4, 4.5), (9.2, 20.8, 9), "leather", rot=rt), B((6.7, 18.3, 4), (9.3, 20.9, 4.6), W, rot=rt), B((6.7, 18.3, 8.9), (9.3, 20.9, 9.5), W, rot=rt),
             B((7.3, 18.9, 11), (8.7, 20.3, 14), G, rot=rt), B((7.15, 18.75, 10.8), (8.85, 20.45, 11.4), W, rot=rt),
             B((7.5, 19.1, 14), (8.5, 20.1, 15.6), "black_steel", rot=rt), B((7.3, 18.9, 15.2), (8.7, 20.3, 15.7), G, rot=rt),
             B((7.6, 21.2, -0.5), (8.4, 22, 5.5), G, rot=rt), B((7.8, 20.7, 0.3), (8.2, 21.2, 0.9), G, rot=rt), B((7.8, 20.7, 4.2), (8.2, 21.2, 4.8), G, rot=rt),
             B((9.1, 19.2, 10), (9.9, 20, 10.8), G, rot=rt)]
    for ang in (-22.5, 22.5):                                                                                                              # the side legs
        r = ("z", ang, (8, 15, 7))
        scope += [B((7.4, -1, 6.4), (8.6, 15, 7.6), W, rot=r), B((7.25, -1, 6.25), (8.75, 0.8, 7.75), G, rot=r), B((7.3, 7, 6.3), (8.7, 7.8, 7.7), G, rot=r)]
    block("castle_telescope", "Castle Telescope", scope, shape=(2, 0, 2, 14, 22, 14))

    chess = [both((2.5, 0, 2.5), (4, 11, 4), W), both((2.5, 0, 12), (4, 11, 13.5), W), both((2.3, 0, 2.3), (4.2, 1, 4.2), G), both((2.3, 0, 11.8), (4.2, 1, 13.7), G),
             both((2.35, 7.5, 2.35), (4.15, 8.1, 4.15), G), both((2.35, 7.5, 11.85), (4.15, 8.1, 13.65), G),
             B((3, 9, 3), (13, 11, 13), W), B((5.5, 9.4, 2.85), (10.5, 10.6, 3), O), B((7.5, 9.7, 2.5), (8.5, 10.3, 2.85), G),
             B((3.5, 3, 7.5), (12.5, 4, 8.5), W), B((7.5, 3, 3.5), (8.5, 4, 12.5), W), B((7, 4, 7), (9, 5, 9), G),
             B((1.5, 11, 1.5), (14.5, 12.5, 14.5), W), B((1.35, 11.5, 1.35), (14.65, 12, 14.65), G),
             B((3.6, 12.5, 3.6), (12.4, 12.56, 12.4), G), B((4, 12.5, 4), (12, 12.62, 12), CHESS, uv={"up": (0, 0, 8, 8)})]

    def man(col, row, kind, white, at=None):
        x, z = at or (4.5 + col, 4.5 + row)
        m, y = "wax" if white else "soot", 12.62 if at is None else 12.5
        w, h = {"p": (0.3, 0.9), "r": (0.38, 1.3), "n": (0.33, 1.5), "b": (0.3, 1.7), "q": (0.36, 2.0), "k": (0.36, 2.2)}[kind]
        els = [B((x - w, y, z - w), (x + w, y + h, z + w), m)]
        if kind == "p":
            els.append(B((x - 0.2, y + h, z - 0.2), (x + 0.2, y + h + 0.4, z + 0.2), m))
        elif kind == "r":
            els.append(B((x - 0.45, y + h, z - 0.45), (x + 0.45, y + h + 0.35, z + 0.45), m))
        elif kind == "n":
            els.append(B((x - 0.25, y + h - 0.5, z - 0.6 if white else z + 0.1), (x + 0.25, y + h, z - 0.1 if white else z + 0.6), m))
        elif kind == "b":
            els.append(B((x - 0.15, y + h, z - 0.15), (x + 0.15, y + h + 0.4, z + 0.15), G))
        else:
            els.append(B((x - 0.42, y + h, z - 0.42), (x + 0.42, y + h + 0.3, z + 0.42), G))
            if kind == "k":
                els.append(B((x - 0.12, y + h + 0.3, z - 0.12), (x + 0.12, y + h + 0.9, z + 0.12), G))
        return els
    for col, row, kind in ((4, 7, "k"), (5, 7, "r"), (0, 7, "r"), (3, 5, "q"), (2, 5, "b"), (5, 4, "n"), (0, 6, "p"), (1, 5, "p"), (3, 4, "p"), (5, 6, "p"), (6, 6, "p"), (7, 5, "p")):
        chess += man(col, row, kind, True)
    for col, row, kind in ((6, 0, "k"), (0, 0, "r"), (5, 0, "r"), (3, 1, "q"), (2, 2, "n"), (6, 3, "b"), (0, 1, "p"), (1, 2, "p"), (4, 3, "p"), (5, 1, "p"), (6, 1, "p"), (7, 2, "p")):
        chess += man(col, row, kind, False)
    chess += man(0, 0, "p", False, (2.6, 9)) + man(0, 0, "n", False, (2.7, 10.4)) + man(0, 0, "p", True, (13.3, 5.5)) + man(0, 0, "b", True, (13.4, 7)) \
        + man(0, 0, "p", True, (13.2, 8.3))
    block("castle_chess_table", "Castle Chess Table", chess, shape=(1.5, 0, 1.5, 14.5, 13, 14.5))

    hub = (10.5, 16, 8)
    wheel = [B((1, 7, 6), (15, 8.5, 10), W), B((0.9, 7.5, 5.9), (15.1, 7.9, 10.1), G),
             B((3, -0.7, 7.3), (4.4, 7.5, 8.7), W, rot=("z", -22.5, (3.7, 7.5, 8))),                                                       # three splayed legs
             B((12, -0.7, 6.2), (13.4, 7.5, 7.6), W, rot=("x", 22.5, (12.7, 7.5, 6.9))), B((12, -0.7, 8.4), (13.4, 7.5, 9.8), W, rot=("x", -22.5, (12.7, 7.5, 9.1))),
             B((9.9, 8.5, 5.9), (11.1, 17.6, 6.7), W), B((9.9, 8.5, 9.3), (11.1, 17.6, 10.1), W), B((9.8, 17.6, 5.8), (11.2, 18.5, 6.8), G), B((9.8, 17.6, 9.2), (11.2, 18.5, 10.2), G),
             B((10.1, 15.6, 5), (10.9, 16.4, 10.6), I), B((10.1, 13.6, 4.9), (10.9, 16.4, 5.4), I), B((10.2, 1, 4.4), (10.8, 14.2, 4.9), W),   # axle, crank, footman
             B((7, 0.3, 3.2), (13.5, 1, 9), O), B((6.5, 0, 8.6), (14, 0.9, 9.6), W),                                                       # the treadle
             ring("z", hub, 5.6, 0.9, 1.2, O, spokes=0.5), B((9.6, 15.1, 7.2), (11.4, 16.9, 8.8), G), B((9.9, 15.4, 7), (11.1, 16.6, 9), W),
             B((1.8, 8.5, 5.4), (4.2, 9.4, 10.6), W), B((2.6, 9.4, 5.6), (3.4, 14.2, 6.4), W), B((2.6, 9.4, 9.6), (3.4, 14.2, 10.4), W),     # the maidens
             B((2.5, 14.2, 5.5), (3.5, 15, 6.5), G), B((2.5, 14.2, 9.5), (3.5, 15, 10.5), G),
             B((2.2, 11.6, 6.6), (3.8, 13.2, 9), "linen"), B((1.9, 11.3, 9), (4.1, 13.5, 9.5), W), B((2.8, 12.2, 6.4), (3.2, 12.6, 9.6), I),  # the bobbin and whorl
             B((1.5, 11.9, 6.6), (1.9, 12.9, 9), W), B((4.1, 11.9, 6.6), (4.5, 12.9, 9), W),
             B((6.2, 8.5, 8.9), (6.9, 23, 9.6), W), B((5.3, 19.5, 8), (7.8, 25.5, 10.5), "linen"), B((5.7, 25.5, 8.4), (7.4, 27, 10.1), "linen"),   # the distaff
             B((5.6, 18.5, 8.3), (7.5, 19.5, 10.2), "linen"), B((5.2, 21.5, 7.9), (7.9, 22.2, 10.6), VB), B((5.2, 23.8, 7.9), (7.9, 24.3, 10.6), G),
             B((6.3, 27, 9), (6.8, 28, 9.5), G)]
    block("castle_spinning_wheel", "Castle Spinning Wheel", wheel, shape=(1, 0, 4, 15, 22, 12))

    loom = [both((0, 0, 3.5), (3, 1.5, 12.5), W), both((-0.2, 0, 3.2), (3.2, 0.9, 4.6), G), both((-0.2, 0, 11.4), (3.2, 0.9, 12.8), G),
            both((0.5, 1.5, 7), (2.5, 30, 9), W), both((0.25, 30, 6.75), (2.75, 31, 9.25), G), both((0.9, 31, 7.4), (2.1, 32, 8.6), G),
            both((0.3, 14, 6.8), (2.7, 14.8, 9.2), G),
            B((-0.5, 26, 6.6), (16.5, 28.4, 9.4), O), both((-1, 25.8, 6.4), (-0.4, 28.6, 9.6), G),                                          # the warp beam
            B((-0.5, 3.6, 6.6), (16.5, 6, 9.4), O), both((-1, 3.4, 6.4), (-0.4, 6.2, 9.6), G), B((3, 3.3, 6.3), (13, 6.3, 9.7), WEAVE),      # the cloth beam
            both((-1.6, 4.3, 7.6), (-1, 5.1, 8.4), I), B((2.5, 1.6, 7.4), (13.5, 2.6, 8.6), W),
            B((3, 6.3, 7.95), (13, 26, 8.05), WARP, faces=("north", "south")),
            B((3, 6.3, 7.7), (13, 14.5, 8), WEAVE), B((3, 14.5, 7.7), (8, 16, 8), WEAVE), B((3, 16, 7.7), (5.5, 17.2, 8), WEAVE),            # the cloth so far
            B((10.5, 14.5, 7.7), (13, 15.4, 8), WEAVE), both((2.8, 6.3, 7.65), (3.1, 14.5, 8.05), G),
            B((1.5, 20.5, 6.9), (14.5, 21.3, 7.6), W), B((3, 18.6, 7.55), (13, 20.5, 7.65), WARP, faces=("north",)),                        # the heddle rod
            B((2.6, 23, 7.6), (13.4, 23.8, 8.4), "pine"),
            B((8.5, 14.5, 7.1), (11, 15.3, 7.7), W), B((8.7, 13.7, 7.5), (10.8, 14.5, 7.7), "steel"),                                       # the comb
            B((9.5, 0, 0.5), (14.8, 2.8, 5), WICKER), B((9.3, 2.8, 0.3), (15, 3.3, 5.2), WICKER),                                           # a basket of yarn
            B((10, 3, 0.9), (12.2, 4.9, 3.1), VB), B((12.2, 3, 2.3), (14.3, 4.7, 4.5), "straw"), B((10.3, 3, 3.2), (12, 4.4, 4.7), "velvet_red"),
            B((11.3, 4.4, 1.6), (13.2, 5.9, 3.5), "linen")]
    for x, y, m in ((4.2, 12.6, VB), (6.4, 13.2, "straw"), (9, 11.8, VB), (11.8, 12.4, "velvet_red"), (7.6, 12.2, "straw")):               # bobbins hanging from the work
        loom += [B((x, y, 7.2), (x + 0.7, y + 1.7, 7.7), m), B((x + 0.25, y + 1.7, 7.5), (x + 0.45, 14.6, 7.7), m)]
    block("castle_loom", "Castle Loom", loom, shape=(0, 0, 3.5, 16, 24, 12.5))

    def side(k):
        T = 12
        els = [octa(8, 8, 3.4, 0.6, 1.6, W), B((7.2, 0, 2.6), (8.8, 1.4, 5.2), W), B((7.2, 0, 10.8), (8.8, 1.4, 13.4), W), both((2.6, 0, 7.2), (5.2, 1.4, 8.8), W),
               B((7, 0, 2.3), (9, 0.8, 3.5), G), B((7, 0, 12.5), (9, 0.8, 13.7), G), both((2.3, 0, 7), (3.5, 0.8, 9), G),
               B((7.1, 1.6, 7.1), (8.9, 10.2, 8.9), W), B((6.6, 3.6, 6.6), (9.4, 6.4, 9.4), W), B((6.8, 2.8, 6.8), (9.2, 3.4, 9.2), G), B((6.8, 6.6, 6.8), (9.2, 7.2, 9.2), G),
               octa(8, 8, 3, 9.8, 10.6, W), octa(8, 8, 5.6, 10.6, T, W), octa(8, 8, 5.75, 11, 11.5, G)]
        if k == 0:      # a wine jug and goblets on a tray
            els += [octa(8, 8, 4.3, T, T + 0.3, "steel"), octa(8, 8, 4.45, T + 0.1, T + 0.25, G),
                    B((5, T + 0.3, 6.5), (8, T + 4, 9.5), "steel"), B((5.6, T + 4, 7.1), (7.4, T + 5.8, 8.9), "steel"), B((5.3, T + 5.8, 6.8), (7.7, T + 6.3, 9.2), "steel"),
                    B((4.6, T + 5.6, 7.6), (5.3, T + 6.3, 8.4), "steel"), B((8, T + 1.5, 7.6), (8.8, T + 5.2, 8.4), "steel"), B((7.4, T + 4.7, 7.6), (8.8, T + 5.3, 8.4), "steel"),
                    B((4.9, T + 2.6, 6.4), (8.1, T + 3.1, 9.6), G), B((6, T + 6.3, 7.5), (7, T + 6.9, 8.5), G)]
            for x, z in ((10.6, 6.2), (10.2, 10.2)):
                els += [B((x - 0.8, T + 0.3, z - 0.8), (x + 0.8, T + 0.55, z + 0.8), G), B((x - 0.25, T + 0.55, z - 0.25), (x + 0.25, T + 1.7, z + 0.25), G),
                        B((x - 0.8, T + 1.7, z - 0.8), (x + 0.8, T + 3.3, z + 0.8), G), lard((x - 0.6, T + 3.3, z - 0.6), (x + 0.6, T + 3.36, z + 0.6), 13, faces=("up",)),
                        B((x - 0.85, T + 2.9, z - 0.85), (x + 0.85, T + 3.1, z + 0.85), VB)]
        elif k == 1:    # a vase of flowers
            els += [octa(8, 8, 3.8, T, T + 0.08, "linen"), B((6.5, T + 0.08, 6.5), (9.5, T + 3.4, 9.5), CHINA), B((6.9, T + 3.4, 6.9), (9.1, T + 5, 9.1), CHINA),
                    B((6.6, T + 5, 6.6), (9.4, T + 5.5, 9.4), CHINA), B((6.4, T + 2.4, 6.4), (9.6, T + 2.9, 9.6), G),
                    F.cross((8, T + 5.2, 8), 10, 10, FLOWERS), F.cross((8.6, T + 5.2, 7.6), 7, 8, FLOWERS),
                    B((11, T, 9.6), (11.7, T + 0.06, 10.3), "velvet_red", faces=("up",)), B((4.5, T + 0.08, 9.2), (5.1, T + 0.14, 9.8), "velvet_red", faces=("up",)),
                    B((10.2, T + 0.08, 5.4), (10.8, T + 0.14, 6), "wax", faces=("up",))]
        elif k == 2:    # books and a candle
            ry = ("y", 22.5, (7.5, T, 7.8))
            els += [B((4.3, T, 5.3), (10.7, T + 1.5, 10.3), VB), B((4.5, T + 0.25, 5.25), (10.75, T + 1.25, 10.1), "linen"), B((4.3, T + 0.5, 6.5), (4.5, T + 1, 7.3), G),
                    B((4.25, T, 8.6), (10.75, T + 1.5, 8.9), G),
                    B((5, T + 1.5, 5.8), (10, T + 2.7, 9.6), "velvet_red", rot=ry), B((5.2, T + 1.7, 5.75), (10.05, T + 2.5, 9.4), "linen", rot=ry),
                    B((7, T + 2.7, 7), (8, T + 2.76, 8.4), G, rot=ry, faces=("up",)),
                    B((5.8, T + 2.7, 6.4), (9, T + 3.6, 8.8), "leather"), B((5.95, T + 2.85, 6.35), (9.05, T + 3.45, 8.65), "linen"),
                    B((7.2, T + 2.9, 6.3), (7.6, T + 3.7, 8.9), G),
                    stick(11.2, T, 6.5), candle(11.2, T + 0.9, 6.5, 3.2),
                    B((9.5, T, 11), (11.5, T + 0.12, 11.3), G), B((9.3, T, 10.6), (10.1, T + 0.12, 11.6), GLASS), B((10.9, T, 10.6), (11.7, T + 0.12, 11.6), GLASS)]   # spectacles
        else:           # a bowl of fruit
            els += [octa(8, 8, 1.7, T, T + 0.7, "steel"), octa(8, 8, 3.7, T + 0.7, T + 2.2, "steel"), octa(8, 8, 3.85, T + 1.9, T + 2.3, G),
                    food((5.9, T + 2.2, 5.9), (7.9, T + 3.9, 7.9), 3), food((8.2, T + 2.2, 6.6), (9.9, T + 4.4, 8.3), 4), food((8.6, T + 4.4, 7), (9.4, T + 5.2, 7.8), 4),
                    lard((6.4, T + 2.2, 8.2), (8.3, T + 3.9, 10.1), 0), food((7.1, T + 3.8, 7.1), (8.9, T + 5.4, 8.9), 3), B((7.9, T + 5.4, 7.9), (8.1, T + 6, 8.1), W),
                    food((8.1, T + 5.5, 7.6), (9, T + 5.7, 8.2), 4),
                    lard((9.6, T + 1.8, 8.5), (11.4, T + 3.3, 10.2), 7), lard((10.6, T + 0.9, 9.3), (12.1, T + 2.3, 10.7), 7), lard((11.3, T, 9.9), (12.4, T + 1, 11), 7),
                    food((4.2, T, 5), (5.6, T + 1.3, 6.4), 3), B((4.8, T + 1.3, 5.6), (5, T + 1.7, 5.8), W), B((4, T, 8.5), (6.5, T + 0.12, 8.9), "steel"),
                    B((2.9, T, 8.4), (4, T + 0.3, 9), W)]
        return els
    block("castle_side_table", "Castle Side Table", [side(0), side(1), side(2), side(3)], multi=True, shape=(2.5, 0, 2.5, 13.5, 12, 13.5))

    # ================================================================ the study
    def maptable(left, right, k):
        T = 14
        x0, x1 = (1.6 if left else 0), (14.4 if right else 16)
        els = [B((0, 12, 1), (16, T, 15), W), B((0, 12.6, 0.85), (16, 13.3, 1), G), B((0, 12.6, 15), (16, 13.3, 15.15), G),
               B((0, 10, 2.5), (16, 12, 3.5), W), B((0, 10, 12.5), (16, 12, 13.5), W), B((0, 3.5, 7), (16, 5, 9), W),
               B((x0, T, 2.5), (x1, T + 0.08, 13.5), "parchment", faces=("up", "north", "south", "west", "east"))]
        for at, on in ((0.5, left), (12, right)):
            if on:
                els += [B((at, 0, 1.5), (at + 3.5, 2, 14.5), W), B((at + 0.75, 2, 3), (at + 2.75, 12, 5.5), W), B((at + 0.75, 2, 10.5), (at + 2.75, 12, 13), W),
                        B((at + 1, 3.5, 5.5), (at + 2.5, 5, 10.5), W), B((at + 0.5, 6.5, 2.75), (at + 3, 7.5, 5.75), G), B((at + 0.5, 6.5, 10.25), (at + 3, 7.5, 13.25), G),
                        B((at - 0.2, 0, 1.2), (at + 3.7, 1, 2.8), G), B((at - 0.2, 0, 13.2), (at + 3.7, 1, 14.8), G)]
        if left:
            els += [B((0, 12.6, 0.85), (0.15, 13.3, 15.15), G), B((0.7, T, 2.3), (1.9, T + 1.2, 13.7), "parchment"), B((0.6, T, 7.4), (2, T + 1.3, 8), "velvet_red")]
        if right:
            els += [B((15.85, 12.6, 0.85), (16, 13.3, 15.15), G), B((14.1, T, 2.3), (15.3, T + 1.2, 13.7), "parchment"), B((14, T, 7.4), (15.4, T + 1.3, 8), "velvet_red")]

        def marker(x, z, m):
            return [B((x - 0.55, T + 0.08, z - 0.55), (x + 0.55, T + 0.6, z + 0.55), m), B((x - 0.12, T + 0.6, z - 0.12), (x + 0.12, T + 2.8, z + 0.12), G),
                    B((x + 0.12, T + 1.8, z - 0.06), (x + 1.3, T + 2.8, z + 0.06), m)]

        def dividers(x, z):
            o = (x, T + 3.6, z)
            return [B((x - 0.15, T + 0.1, z - 0.15), (x + 0.15, T + 3.6, z + 0.15), G, rot=("z", 22.5, o)), B((x - 0.15, T + 0.1, z - 0.15), (x + 0.15, T + 3.6, z + 0.15), G, rot=("z", -22.5, o)),
                    B((x - 0.4, T + 3.2, z - 0.3), (x + 0.4, T + 4, z + 0.3), G), B((x - 0.15, T + 4, z - 0.15), (x + 0.15, T + 4.6, z + 0.15), G)]

        def light(x, z):
            return [stick(x, T + 0.08, z), candle(x, T + 0.98, z, 4.2)]

        def scroll(x, z, n):
            return [B((x, T + 0.08, z), (x + n, T + 1.1, z + 1.1), "parchment"), B((x + n / 2 - 0.3, T + 0.05, z - 0.05), (x + n / 2 + 0.3, T + 1.15, z + 1.15), "velvet_red")]

        def coins(x, z):
            return [B((x, T + 0.08, z), (x + 1, T + 0.8, z + 1), G), B((x + 1.2, T + 0.08, z + 0.4), (x + 2.2, T + 0.4, z + 1.4), G), B((x + 0.3, T + 0.08, z + 1.4), (x + 1.3, T + 0.25, z + 2.4), G)]
        blue, red = VB, "velvet_red"
        if k == 0:
            els += [light(4.5, 4.5), dividers(10.5, 10), marker(6.5, 7, blue), marker(8, 9.2, blue), marker(11.5, 5, red), marker(12.8, 7, red), scroll(3.5, 11.2, 4.5),
                    coins(4, 7.5)]
        elif k == 1:
            els += [light(5, 11), marker(7, 5, blue), marker(9.5, 6.5, blue), marker(12, 4.5, blue), marker(13.5, 10.5, red), scroll(8, 11.5, 5),
                    B((3.2, T + 0.08, 3.5), (6.2, T + 1.3, 7.5), "leather"), B((3.3, T + 0.3, 3.45), (6.25, T + 1.1, 7.4), "linen"), B((3.2, T + 0.08, 6.4), (6.2, T + 1.32, 6.7), G)]
        elif k == 2:
            els += [light(8, 3.8), dividers(5, 9), marker(2, 6, blue), marker(10.5, 8, red), marker(12.5, 10.5, red), marker(13.5, 6, blue), coins(8.5, 10.5),
                    B((1.5, T + 0.08, 10.5), (4, T + 0.2, 13), G), B((2.4, T + 0.2, 11.4), (3.1, T + 0.5, 12.1), "black_steel"),             # a compass
                    B((2.65, T + 0.5, 10.8), (2.85, T + 0.6, 12.7), "velvet_red", faces=("up",))]
        else:
            els += [light(11.5, 11), marker(3, 5, red), marker(5, 7.5, red), marker(8, 5.5, blue), scroll(2.5, 11.5, 5), scroll(3.2, 10.2, 3.6),
                    B((9.6, T + 0.08, 3.6), (11.4, T + 1.3, 5.4), "black_steel"), B((9.9, T + 1.3, 3.9), (11.1, T + 1.7, 5.1), G),          # ink and a quill
                    B((10.35, T + 1, 4.35), (10.65, T + 4.2, 4.65), "linen", rot=("z", -22.5, (10.5, T + 1, 4.5))),
                    B((10, T + 3, 4.4), (11, T + 6.4, 4.6), "linen", rot=("z", -22.5, (10.5, T + 1, 4.5)))]
        return els
    block("castle_map_table", "Castle Map Table", [maptable(True, True, 0), maptable(True, False, 1), maptable(False, False, 2), maptable(False, True, 3)],
          multi=True, shape=(0, 0, 1, 16, 14, 15), light=7)

    # ================================================================ the chapel
    def organ_low():
        els = [B((0, 0, 6), (16, 16, 16), W), B((-0.5, 0, 5.5), (16, 2, 16), W), B((-0.6, 2, 5.4), (16, 2.5, 16), G),
               B((0, 2.5, 5), (5.5, 16, 6), W), B((1, 3.5, 4.85), (4.5, 8, 5), O), B((1.6, 4.1, 4.75), (3.9, 7.4, 4.85), W), B((2.4, 5.3, 4.65), (3.1, 6.2, 4.75), G),
               B((-0.2, 8.4, 4.8), (5.7, 9, 6), G), B((-0.2, 15.2, 4.8), (5.7, 15.7, 6), G),
               B((1, 9.4, 4.85), (4.5, 14.9, 5), O),                                                                                        # the stop jamb
               B((5.5, 8.5, 2), (16, 9.6, 6), W), B((5.5, 9.6, 2), (6.7, 12.9, 6), W), B((5.4, 12.9, 1.9), (6.8, 13.4, 6), G),               # the keydesk and its cheek
               B((5.4, 8.9, 1.85), (16, 9.2, 2), G), B((6.2, 6.3, 3.8), (7.4, 8.5, 6), W), B((6.4, 5.3, 4.9), (7.2, 6.3, 6), W),
               B((6.7, 9.6, 2.2), (16, 10.3, 4.2), KEYS, uv={"up": (0, 0, 9.3, 2), "north": (0, 0, 9.3, 0.7)}),                             # two manuals
               B((6.7, 9.6, 4.2), (16, 10.8, 6), W),
               B((6.7, 10.8, 4), (16, 11.4, 6), KEYS, uv={"up": (0, 0, 9.3, 2), "north": (0, 0, 9.3, 0.6)}),
               B((8.5, 12.3, 5.2), (16, 15.8, 5.8), W), B((8.5, 12.3, 4.5), (16, 12.8, 5.2), G), B((8.4, 15.8, 5.1), (16, 16, 5.9), G),      # the music desk
               B((11, 12.8, 5), (16, 15.4, 5.2), MUSIC, faces=("north", "up", "west")),
               B((7.5, 2.8, 5.85), (16, 8, 6), "soot", faces=("north",)),                                                                    # the dark behind the pedals
               B((7, 0, 1), (16, 0.8, 5.6), W), B((7, 0.8, 1), (7.6, 2.4, 5.6), W),
               B((-0.15, 3.5, 7.5), (0, 14.5, 14.5), O), B((-0.25, 4.5, 8.5), (-0.15, 13.5, 13.5), W), B((-0.35, 8.5, 10.5), (-0.25, 9.5, 11.5), G)]
        for kx in (1.5, 3.1):
            for ky in (9.9, 11.2, 12.5, 13.8):
                els += [B((kx, ky, 4.3), (kx + 0.7, ky + 0.7, 4.85), G), B((kx + 0.15, ky + 0.15, 4.2), (kx + 0.55, ky + 0.55, 4.3), "wax")]
        for n, px in enumerate((8, 9.4, 10.8, 12.2, 13.6, 15)):
            els.append(B((px, 0.8, 1.3), (px + 0.9, 1.6, 5.6), O))
            if n % 3 != 2:
                els.append(B((px + 0.95, 1.2, 3.6), (px + 1.35, 2.4, 5.6), "soot"))
        return els

    def organ_up():
        els = [B((-0.5, 0, 5), (16, 1.5, 16), W), B((-0.7, 1.5, 4.8), (16, 1.9, 16), G),                                                     # the impost
               B((0, 1.9, 9), (16, 13, 16), W), B((5.7, 1.9, 8.9), (16, 13, 9), "soot", faces=("north",)),
               B((0.3, 1.9, 6.8), (5.3, 14, 9), "soot"), B((-0.3, 1.9, 5.2), (0.5, 14, 9), W), B((5, 1.9, 5.2), (5.8, 14, 9), W),            # the tower
               B((-0.8, 14, 4.6), (6.3, 15.2, 16), W), B((-1, 15.2, 4.4), (6.5, 16, 16), W), B((-0.9, 14.8, 4.5), (6.4, 15.2, 16), G),
               B((1.5, 16, 5.3), (4, 17.2, 7.8), G), B((2.2, 17.2, 6), (3.3, 18.6, 7.1), G), B((1.5, 17.2, 5.3), (2, 18, 5.8), G), B((3.5, 17.2, 5.3), (4, 18, 5.8), G),
               B((0.5, 12.9, 5.25), (2, 14, 5.4), G), B((3.5, 12.9, 5.25), (5, 14, 5.4), G), B((2, 13.6, 5.25), (3.5, 14, 5.4), G),
               B((5.8, 13, 6.5), (16, 14.5, 16), W), B((5.8, 13.9, 6.4), (16, 14.2, 16), G),                                                 # the flat's cornice
               B((11.5, 14.5, 6.5), (16, 16, 8.5), W), B((13.5, 16, 6.5), (16, 17.5, 8.5), W), B((11.3, 15.7, 6.4), (16, 16, 8.6), G),       # and the crest on it
               B((14.3, 14.8, 6.2), (16, 17.2, 6.5), G), B((14.9, 15.2, 6.1), (16, 16.8, 6.2), VB), B((15, 17.5, 6.9), (16, 18.6, 8.1), G),
               B((14.3, 17.5, 6.9), (14.8, 18.2, 8.1), G),
               B((-0.15, 3, 10), (0, 12.5, 15), O), B((-0.25, 4, 11), (-0.15, 11.5, 14), W), B((-0.35, 7.3, 12), (-0.25, 8.3, 13), G)]
        for n, x0 in enumerate((0.65, 2.1, 3.55)):                                                                                           # the tower's great pipes
            top = 13.6 if n == 1 else 12.6
            els += [B((x0 + 0.3, 1.9, 5.7), (x0 + 1, 4, 6.5), G), B((x0, 4, 5.4), (x0 + 1.3, top, 6.8), G),
                    B((x0 + 0.2, 4.6, 5.3), (x0 + 1.1, 5.2, 5.4), "soot"), B((x0 + 0.2, 5.2, 5.25), (x0 + 1.1, 5.5, 5.4), "steel")]
        for i in range(7):                                                                                                                   # the flat, falling to the middle
            x0, top = 6.05 + i * 1.44, 12.2 - i * 0.9
            els += [B((x0 + 0.3, 1.9, 7.5), (x0 + 0.95, 3.4, 8.1), G), B((x0, 3.4, 7.2), (x0 + 1.25, top, 8.4), G),
                    B((x0 + 0.2, 3.9, 7.1), (x0 + 1.05, 4.4, 7.2), "soot"), B((x0 + 0.2, 4.4, 7.05), (x0 + 1.05, 4.65, 7.2), "steel"),
                    B((x0 - 0.1, top + 0.7, 7), (x0 + 1.35, 13, 8.9), W), B((x0 - 0.1, top + 0.7, 6.9), (x0 + 1.35, top + 1.2, 7), G)]              # the carved pipe shade
        return els
    block("castle_organ", "Castle Organ", [organ_low(), flip(organ_low()), organ_up(), flip(organ_up())], multi=True, shape=(0, 0, 5, 16, 16, 16))

    font = [octa(8, 8, 6.6, 0, 1.5, LS), octa(8, 8, 5.2, 1.5, 2.6, LS), octa(8, 8, 3.2, 2.6, 9, LS), octa(8, 8, 3.5, 4.6, 5.3, G), octa(8, 8, 3.7, 8, 9, LS),
            octa(8, 8, 4.8, 9, 10, LS), octa(8, 8, 6.2, 10, 11, LS), octa(8, 8, 7, 11, 15.2, LS), octa(8, 8, 7.15, 11, 11.5, "stone"),
            octa(8, 8, 7.25, 15.2, 15.8, G), octa(8, 8, 6.1, 15.75, 15.86, WATER, faces=("up",))]
    for ang in (0, 45, -45):
        r = ("y", ang, (8, 12, 8)) if ang else None
        for z0, z1, z2 in ((0.9, 1, 0.8), (15, 15.1, 15.1)):
            font += [B((5.9, 11.9, min(z0, z1)), (10.1, 14.6, max(z0, z1)), "stone", rot=r),
                     B((7.7, 12.2, min(z1 if z0 > 8 else z2, z0 if z0 < 8 else z1 + 0.1)), (8.3, 14.3, max(z1 if z0 > 8 else z2, z0 if z0 < 8 else z1 + 0.1)), G, rot=r),
                     B((7, 13.2, min(z1 if z0 > 8 else z2, z0 if z0 < 8 else z1 + 0.1)), (9, 13.7, max(z1 if z0 > 8 else z2, z0 if z0 < 8 else z1 + 0.1)), G, rot=r)]
    font += both((0.9, 11.9, 5.9), (1, 14.6, 10.1), "stone") + both((0.8, 12.2, 7.7), (0.9, 14.3, 8.3), G) + both((0.8, 13.2, 7), (0.9, 13.7, 9), G)
    block("castle_font", "Castle Font", font, shape=(1, 0, 1, 15, 16, 15))

    re = ("x", -22.5, (8, 19.5, 8))
    lectern = [octa(8, 8, 4.6, 0, 1.2, W), octa(8, 8, 3.3, 1.2, 2.4, W), octa(8, 8, 3.5, 2.4, 2.9, G),
               B((6.8, 2.9, 6.8), (9.2, 13, 9.2), W), B((6.4, 4.6, 6.4), (9.6, 5.4, 9.6), G), B((6.3, 7.2, 6.3), (9.7, 9.4, 9.7), W), B((6.4, 11, 6.4), (9.6, 11.8, 9.6), G),
               B((6.2, 13, 6.2), (9.8, 14, 9.8), W), ball((8, 15.7, 8), 2, G),                                                               # the orb the eagle stands on
               both((6.7, 17.2, 6.6), (7.6, 17.9, 8.8), "leather"), B((6.6, 17.6, 6.8), (9.4, 20, 10), G), B((7, 19.5, 9.4), (9, 22.5, 11.4), G),   # talons, body, neck
               B((7.1, 22.2, 9.8), (8.9, 24, 12.2), G), B((7.6, 22.5, 12.2), (8.4, 23.2, 13.1), "leather"), B((7.8, 22.1, 12.6), (8.2, 22.5, 13.1), "leather"),
               both((7, 23.1, 11.2), (7.1, 23.5, 11.6), "soot"), B((7.4, 24, 10), (8.6, 24.5, 11.6), G),
               B((6.9, 16.5, 9.6), (9.1, 19.5, 10.6), G), B((7.3, 15, 9.9), (8.7, 16.5, 10.5), G),                                           # the tail
               B((1.5, 19, 3), (14.5, 20, 11), G, rot=re), both((0.4, 19, 3.6), (1.5, 19.8, 10), G, rot=re), both((-0.5, 19, 4.6), (0.4, 19.6, 9), G, rot=re),   # the wings, a desk
               B((2, 20, 2.8), (14, 21, 3.7), G, rot=re),
               B((2.9, 20, 3.9), (13.1, 20.7, 10.4), "leather", rot=re),                                                                    # the open book
               B((3.2, 20.7, 4.1), (7.9, 21.5, 10.2), PAGE, rot=re), B((8.1, 20.7, 4.1), (12.8, 21.3, 10.2), PAGE, rot=re),
               B((7.7, 21.3, 3.3), (8.3, 21.6, 10.2), "velvet_red", rot=re), B((7.7, 18.3, 3.1), (8.3, 21.5, 3.3), "velvet_red", rot=re),
               B((7.6, 17.7, 3.05), (8.4, 18.3, 3.35), G, rot=re), both((2.8, 20, 3.8), (3.6, 20.75, 4.6), G, rot=re), both((2.8, 20, 9.7), (3.6, 20.75, 10.5), G, rot=re)]
    block("castle_lectern", "Castle Lectern", lectern, shape=(3.5, 0, 3.5, 12.5, 22, 12.5))

    # ================================================================ the kitchen
    def worktable(k):
        T = 13.5
        els = [both((1, 0, 2), (3.5, 11, 4.5), O), both((1, 0, 11.5), (3.5, 11, 14), O), B((1.5, 3, 2.5), (14.5, 4, 13.5), "pine"),
               B((1.5, 8.5, 2.3), (14.5, 11, 13.7), O), B((4.5, 8.9, 2.1), (11.5, 10.6, 2.3), "pine"), B((7, 9.5, 1.6), (9, 9.9, 2.1), I),
               both((7, 9.5, 1.6), (7.4, 9.9, 2.3), I),
               B((0.5, 11, 1.5), (15.5, T, 14.5), "pine"), both((0.4, 11.4, 1.4), (1.1, 13.1, 14.6), I), both((0.6, 11.8, 1.3), (1, 12.2, 1.4), "steel"),
               B((3, 4, 4.5), (7.5, 7, 9), "black_steel"), B((2.8, 7, 4.3), (7.7, 7.5, 9.2), "black_steel"), both((2.3, 6, 6.3), (3, 6.5, 7.2), I),     # a pot below
               B((9, 4, 5), (13.5, 7.5, 10.5), "linen"), B((10.3, 7.5, 6.6), (12.2, 8.3, 8.6), "linen"), B((10, 7.3, 6.4), (12.5, 7.6, 8.8), "leather"),   # a sack
               B((15.5, 7.5, 5), (16.1, 13.2, 9.5), TOWEL), B((15.5, 12.4, 4.6), (16.3, 12.8, 9.9), I)]
        if k == 0:      # bread and dough
            ry = ("y", 22.5, (11, T, 4))
            els += [lard((1.5, T, 2.5), (9.5, T + 0.05, 9.5), 4, faces=("up",)),                                                           # flour on the boards
                    lard((3, T, 3.8), (8, T + 1.5, 8.2), 6), lard((3.7, T + 1.5, 4.5), (7.3, T + 2.2, 7.5), 6), lard((4.6, T + 2.2, 5.3), (6.4, T + 2.5, 6.7), 6),
                    B((8.6, T, 3.4), (14, T + 1.2, 4.6), O, rot=ry), B((7.5, T + 0.3, 3.7), (8.6, T + 0.9, 4.3), W, rot=ry), B((14, T + 0.3, 3.7), (15.1, T + 0.9, 4.3), W, rot=ry),
                    food((9.5, T, 7), (14.5, T + 1.9, 9.6), 8), food((10, T + 1.9, 7.4), (14, T + 2.5, 9.2), 8),
                    food((2.5, T, 10), (6.5, T + 1.8, 13.5), 0), food((3.1, T + 1.8, 10.6), (5.9, T + 2.5, 12.9), 0),
                    lard((4.3, T + 2.5, 10.8), (4.7, T + 2.6, 12.7), 4, faces=("up",)), lard((3.4, T + 2.5, 11.5), (5.6, T + 2.6, 11.9), 4, faces=("up",)),
                    octa(11.5, 12, 2.2, T, T + 1.8, O), octa(11.5, 12, 1.8, T + 1.8, T + 2.3, "living_larder", uv=patch(4)),               # a bowl of flour
                    B((12.5, T + 2, 11.4), (14.8, T + 2.4, 11.9), "pine"), food((7.5, T, 10.5), (9, T + 1.3, 12), 0)]
            els += [lard((x, T + 2.5, 7.5), (x + 0.4, T + 2.6, 9.1), 4, faces=("up",)) for x in (10.7, 11.9, 13.1)]
        elif k == 1:    # vegetables and a knife
            els += [B((2, T, 3), (11, T + 0.6, 9.5), O), B((2, T + 0.1, 2.8), (3, T + 0.5, 3), I),
                    ball((4.8, T + 2.7, 6), 2.1, "food", uv=patch(4)), food((3.6, T + 4.4, 4.8), (6, T + 5, 7.2), 4),                       # a cabbage
                    food((7.4, T + 0.6, 3.6), (8.2, T + 2.4, 5.8), 4), food((8.5, T + 0.6, 3.9), (9.2, T + 2, 5.9), 4), food((9.5, T + 0.6, 4.4), (10.5, T + 0.9, 5.6), 4),
                    B((6, T + 0.6, 7.6), (9.5, T + 0.75, 8.4), "steel"), B((9.5, T + 0.6, 7.7), (10.9, T + 1, 8.3), W), B((9.4, T + 0.55, 7.6), (9.7, T + 1.05, 8.4), G),
                    lard((11.5, T, 10.2), (13.6, T + 1.9, 12.3), 1), lard((12.1, T + 1.9, 10.8), (13, T + 2.3, 11.7), 4), food((12.3, T + 2.3, 11), (12.8, T + 3.4, 11.5), 4),
                    lard((13.4, T, 12.2), (15, T + 1.5, 13.8), 1), food((13.9, T + 1.5, 12.7), (14.4, T + 2.4, 13.2), 4),
                    lard((2.5, T, 10.8), (4.2, T + 1.5, 12.5), 9), lard((3.1, T + 1.5, 11.4), (3.6, T + 2.1, 11.9), 9), lard((4.6, T, 11.8), (6.1, T + 1.3, 13.3), 9),
                    lard((6.5, T, 10.4), (10.3, T + 0.9, 11.2), 8), food((10.3, T, 10.3), (11.1, T + 0.9, 11.3), 4),
                    lard((6.9, T, 11.5), (10.5, T + 0.9, 12.3), 8, rot=("y", 22.5, (8.5, T, 12))), food((6, T, 11.5), (6.9, T + 0.9, 12.3), 4, rot=("y", 22.5, (8.5, T, 12)))]
            for n, z in enumerate((3.2, 4.4, 5.6)):                                                                                        # carrots
                r = ("y", (22.5, 0, -22.5)[n], (13, T, z))
                els += [lard((11.6, T, z), (14.6, T + 0.8, z + 0.8), 0, rot=r), lard((11, T + 0.1, z + 0.15), (11.6, T + 0.6, z + 0.65), 0, rot=r),
                        food((14.6, T + 0.1, z - 0.1), (15.6, T + 0.7, z + 0.9), 4, rot=r)]
        elif k == 2:    # fish and game
            def fish(x, z, ang):
                r = ("y", ang, (x + 2.5, T, z + 0.8))
                return [lard((x, T + 0.3, z), (x + 5, T + 1.3, z + 1.6), 2, rot=r), B((x - 1.2, T + 0.3, z + 0.15), (x, T + 1.2, z + 1.45), "steel", rot=r),
                        B((x + 5, T + 0.35, z + 0.4), (x + 5.8, T + 1.1, z + 1.2), "steel", rot=r), B((x + 5.8, T + 0.3, z - 0.2), (x + 6.4, T + 1.2, z + 1.8), "steel", rot=r),
                        B((x - 0.8, T + 1.2, z + 0.3), (x - 0.4, T + 1.26, z + 0.7), "soot", rot=r, faces=("up",)),
                        B((x + 1.5, T + 1.3, z + 0.6), (x + 3.5, T + 1.7, z + 1), "iron", rot=r)]
            els += [octa(6, 5.5, 4.4, T, T + 0.3, O), octa(6, 5.5, 4.55, T + 0.05, T + 0.2, I), fish(3.2, 3.6, 0), fish(3.4, 5.8, 22.5),
                    food((7.5, T + 0.3, 2.6), (8.6, T + 0.8, 3.7), 4), lard((4, T + 0.3, 8), (5.2, T + 0.9, 9.2), 9),
                    lard((3, T, 10.4), (8.5, T + 2.4, 13.4), 10), B((3.8, T + 2.4, 10.8), (8, T + 2.8, 13), FEATHER),                       # a pheasant
                    lard((1.3, T, 11.2), (3, T + 1.5, 12.6), 11), B((2.8, T, 11.1), (3.2, T + 1.6, 12.7), "linen"), B((0.6, T + 0.4, 11.6), (1.3, T + 0.9, 12.2), G),
                    food((1.6, T + 1.5, 11.5), (2.4, T + 1.8, 12.1), 3),
                    B((8.5, T + 0.4, 11.4), (15, T + 0.9, 12.2), FEATHER), B((8.5, T + 0.3, 12.2), (13.5, T + 0.7, 12.9), FEATHER), B((8.5, T + 0.3, 10.7), (12.5, T + 0.7, 11.4), FEATHER),
                    B((5.5, T, 13.4), (6.1, T + 0.5, 14.3), G), B((7, T, 13.4), (7.6, T + 0.5, 14.2), G),
                    B((11.5, T, 5), (14.5, T + 0.25, 8), "steel"), B((12.7, T, 8), (13.5, T + 0.7, 10), W), B((12.6, T, 7.9), (13.6, T + 0.8, 8.3), I),   # a cleaver
                    B((11, T, 2.5), (13.4, T + 1.5, 4.5), O), lard((11.3, T + 1.5, 2.8), (13.1, T + 1.8, 4.2), 4)]                           # salt
        else:           # pastries
            els += [octa(5, 6, 3, T, T + 1.4, "food", uv=CRUST), octa(5, 6, 2.6, T + 1.4, T + 1.5, "living_larder", uv=patch(12), faces=("up",)),
                    octa(5, 6, 3.15, T + 1, T + 1.45, "living_larder", uv=patch(3)),
                    B((8.8, T, 2.6), (15.2, T + 0.3, 9), "steel"), B((8.6, T + 0.1, 5), (8.8, T + 0.4, 6.6), "steel"),
                    B((2.5, T, 10), (6.5, T + 2, 13.8), CHINA), lard((2.9, T + 2, 10.4), (6.1, T + 2.5, 13.4), 4), lard((3.8, T + 2.5, 11.2), (5.2, T + 3, 12.6), 4),   # cream
                    B((5.4, T + 2.4, 11.6), (8.4, T + 2.7, 12), W),
                    lard((9, T, 10), (14.5, T + 2, 13.5), 3), lard((8.8, T + 2, 9.8), (14.7, T + 2.5, 13.7), 4), lard((8.8, T + 1.2, 9.8), (9.6, T + 2, 10.6), 4),   # an iced cake
                    lard((13.6, T + 0.8, 12.9), (14.7, T + 2, 13.7), 4), B((7.2, T, 13), (8.4, T + 0.15, 14.2), G)]
            els += [lard((x, T + 2.5, z), (x + 0.9, T + 3.2, z + 0.9), 5) for x, z in ((9.6, 10.6), (11.3, 11.3), (13.1, 10.6), (10.4, 12.3), (12.4, 12.4))]
            for x in (9.3, 11.3, 13.3):
                for z in (3.1, 5.1, 7.1):
                    els += [lard((x, T + 0.3, z), (x + 1.4, T + 1, z + 1.4), 3), lard((x + 0.3, T + 1, z + 0.3), (x + 1.1, T + 1.1, z + 1.1), 5 if (x + z) % 4 < 2 else 4, faces=("up",))]
        return els
    block("castle_worktable", "Castle Worktable", [worktable(0), worktable(1), worktable(2), worktable(3)], multi=True, shape=(0.5, 0, 1.5, 15.5, 13.5, 14.5))

    rp = ("x", 22.5, (13.75, 0, -3.4))
    oven = [B((0, 0, 2), (16, 5, 16), LS), B((0, 5, 1), (16, 6.5, 16), LS), B((-0.1, 5.5, 0.9), (16.1, 6, 1), "stone"),
            B((5, 0.5, 1.9), (11, 4, 2), "soot", faces=("north",)), B((4.4, 0, 1.6), (5, 4.6, 2), LS), B((11, 0, 1.6), (11.6, 4.6, 2), LS), B((4.4, 4, 1.6), (11.6, 4.6, 2), LS),
            B((5.3, 0, 0.6), (7.2, 1.6, 3), O), B((7.4, 0, 0.9), (9.2, 1.5, 3), W), B((9.3, 0, 0.5), (10.8, 1.4, 3), O), B((6.2, 1.6, 0.9), (8.2, 3.1, 3), W),   # logs under the hearth
            B((8.4, 1.5, 0.7), (10.2, 3, 3), O),
            both((0.5, 6.5, 2), (4.5, 12, 16), BRICK), B((4.5, 10.5, 2), (11.5, 12, 16), BRICK), both((4.5, 9.5, 2), (5.5, 10.5, 10), BRICK),   # the dome, round the mouth
            B((4.5, 6.5, 10), (11.5, 10.5, 16), "soot"), B((4.5, 6.5, 2), (11.5, 6.56, 10), "soot", faces=("up",)),
            B((1.5, 12, 2.6), (14.5, 14.5, 16), BRICK), B((3.5, 14.5, 3.2), (12.5, 16, 16), BRICK),
            both((0.5, 6.5, 1.8), (1.3, 12, 2), LS),
            both((3.6, 6.5, 1.6), (4.5, 9.6, 2), LS), both((3.9, 9.6, 1.6), (5.5, 10.6, 2), LS), B((5.5, 10.5, 1.6), (10.5, 11.6, 2), LS),      # the stone arch
            B((7.2, 10.3, 1.4), (8.8, 12.3, 2), LS), B((6, 12, 2.5), (10, 14, 2.6), "soot", faces=("north",)), B((6.8, 14.5, 3.1), (9.2, 15.6, 3.2), "soot", faces=("north",)),
            B((5.3, 6.5, 6.8), (10.7, 7.3, 9.9), COALS), B((6, 7.3, 7.8), (9.5, 7.8, 9.7), COALS), B((7, 7.8, 8.4), (8.6, 8.1, 9.4), "ember"),   # the embers
            F.cross((6.5, 7.3, 9), 2.6, 3, "flame"), F.cross((9.3, 7.6, 8.6), 2.2, 2.6, "flame"),
            food((5.2, 6.56, 3.4), (8.2, 7.9, 5.8), 8), food((5.8, 7.9, 3.9), (7.6, 8.4, 5.3), 8), food((8.8, 6.56, 4.2), (10.8, 7.7, 6.2), 0),  # loaves at the mouth
            B((0.3, 6.5, 1.5), (3.5, 10.6, 1.8), "black_steel"), B((1.5, 8.3, 1.2), (2.3, 8.9, 1.5), I), B((0.3, 7, 1.4), (3.5, 7.4, 1.5), I), B((0.3, 9.6, 1.4), (3.5, 10, 1.5), I),   # the iron door, set aside
            B((13.4, 0, -3.7), (14.1, 8.5, -3.1), "pine", rot=rp), B((11.9, 8.5, -3.6), (15.6, 13.5, -3.2), "pine", rot=rp),                    # the peel
            B((12.8, 12.8, -3.65), (14.7, 13.5, -3.15), O, rot=rp)]
    block("castle_bread_oven", "Castle Bread Oven", oven, shape=(0, 0, 1, 16, 16, 16), light=9)

    spit = [B((1.5, 0, 9), (14.5, 0.6, 16), "soot"), both((1.5, 0, 9), (2.8, 1.6, 16), LS), B((2.8, 0, 14.7), (13.2, 1.6, 16), LS),             # the hearth
            B((2.8, 0.6, 9.5), (13.2, 2, 14.7), COALS), B((4, 2, 10.5), (12, 2.8, 14), COALS), B((5.5, 2.8, 11.2), (8.5, 3.2, 13), "ember"), B((9.5, 2.8, 11.8), (11, 3.1, 13.4), "ember"),
            F.cross((5.5, 2.6, 12), 3, 4, "flame"), F.cross((8.3, 2.9, 11.6), 3.4, 4.6, "flame"), F.cross((11, 2.6, 12.6), 2.8, 3.6, "flame"),
            both((0.2, 0, 4.5), (1.8, 0.8, 11.5), "black_steel"), both((0.5, 0.8, 7.3), (1.5, 13.4, 8.7), "black_steel"),                       # the stands
            both((0.3, 13.4, 7), (1.7, 14.2, 9), "black_steel"), both((0.7, 14.2, 7.6), (1.3, 15.2, 8.4), G),
            both((0.5, 0.8, 5.5), (1.5, 1.6, 7.3), "black_steel"), both((0.5, 0.8, 8.7), (1.5, 1.6, 10.5), "black_steel"),
            B((-1.5, 11, 7.7), (17.5, 11.6, 8.3), "steel"), B((17.5, 9.2, 7.7), (18.1, 11.6, 8.3), "steel"), B((18.1, 9.1, 7.5), (19.8, 9.9, 8.5), W),   # the spit and its crank
            B((-2.1, 10.7, 7.4), (-1.5, 11.9, 8.6), "steel"),
            food((4, 9.2, 5.9), (10, 13.4, 10.1), 2), food((3, 9.9, 6.7), (4, 12.7, 9.3), 2), food((10, 9.9, 6.7), (11, 12.7, 9.3), 6),          # the joint
            food((4.6, 13.4, 6.5), (9.4, 13.8, 9.5), 6), food((4.6, 8.8, 6.5), (9.4, 9.2, 9.5), 6), food((4.4, 9.8, 10.1), (9.6, 12.8, 10.4), 6),
            B((11, 10.7, 7.4), (13, 11.9, 8.6), "wax"), B((13, 10.3, 7), (13.9, 12.3, 9), "wax"),
            B((5.6, 9.1, 5.8), (6, 13.5, 10.2), "linen"), B((8, 9.1, 5.8), (8.4, 13.5, 10.2), "linen"),
            B((3, 0, 3.5), (13, 1.2, 8.8), "black_steel"), B((3.4, 1.2, 3.9), (12.6, 1.26, 8.4), "food", uv=patch(6), faces=("up",)),            # the drip pan
            B((2.8, 1.2, 3.3), (13.2, 1.5, 3.7), "black_steel"), B((2.8, 1.2, 8.6), (13.2, 1.5, 9), "black_steel"), both((2.8, 1.2, 3.7), (3.2, 1.5, 8.6), "black_steel"),
            B((13, 0.6, 5.6), (15, 1, 6.6), "black_steel"),
            B((5, 1.26, 4.6), (6.6, 1.9, 6.2), "steel"), B((6.4, 1.6, 5.2), (11, 1.9, 5.6), "steel", rot=("z", 22.5, (6.4, 1.7, 5.4)))]          # a basting ladle
    block("castle_spit", "Castle Spit", spit, shape=(0, 0, 3.5, 16, 14, 16), light=8)

    # ================================================================ the mews and the hounds
    perch = [B((3, 0, 7.2), (13, 1.2, 8.8), W), B((7.2, 0, 3), (8.8, 1.2, 13), W), both((2.8, 0, 7), (4, 1.5, 9), G), B((7, 0, 2.8), (9, 1.5, 4), G), B((7, 0, 12), (9, 1.5, 13.2), G),
             B((7, 1.2, 7), (9, 2.2, 9), W), B((7.3, 2.2, 7.3), (8.7, 14, 8.7), W), B((7, 3, 7), (9, 3.7, 9), G), B((7, 12.4, 7), (9, 13.2, 9), G),
             B((3.5, 14, 7.1), (12.5, 15.4, 8.9), VB), both((3, 13.8, 6.9), (3.9, 15.6, 9.1), G), B((7.4, 13.9, 7), (8.6, 15.5, 9), G),
             B((4.3, 9.6, 7.9), (11.7, 14, 8.1), "linen"), B((4.3, 9, 7.85), (11.7, 9.6, 8.15), G), B((7.2, 10.6, 7.8), (8.8, 12.4, 8.2), VB),     # the screen under the bar
             # the falcon
             B((8.6, 15.8, 6.9), (11.4, 20.6, 9.7), FEATHER), B((8.9, 16, 6.6), (11.1, 20.3, 6.9), BREAST), B((9, 20.6, 6.7), (11, 22.6, 9), "leather"),
             B((8.9, 20.6, 6.6), (11.1, 21.1, 9.1), G), B((9.7, 22.6, 7.5), (10.3, 23.2, 8.1), G), B((9.6, 23.2, 7.4), (10.4, 24.4, 8.2), VB),
             B((9.6, 21.2, 6), (10.4, 21.9, 6.7), G), B((9.8, 20.8, 6), (10.2, 21.2, 6.4), "soot"),
             B((8.1, 16.2, 7.4), (8.6, 20.2, 10.3), FEATHER), B((11.4, 16.2, 7.4), (11.9, 20.2, 10.3), FEATHER),
             B((9, 12.6, 9.4), (11, 16.6, 10.2), FEATHER), B((9.3, 11.6, 9.5), (10.7, 12.6, 10.1), BREAST),
             B((9, 15.4, 7.2), (9.7, 15.9, 8.8), G), B((10.3, 15.4, 7.2), (11, 15.9, 8.8), G),
             B((9.2, 12.8, 6.9), (9.5, 15.4, 7.1), "leather"), B((10.5, 13.4, 6.9), (10.8, 15.4, 7.1), "leather"), B((9, 12.1, 6.7), (9.7, 12.8, 7.3), G),   # jesses and a bell
             # the falconer's glove over the bar
             B((4.5, 15.4, 6.8), (6.9, 16.2, 9.2), "leather"), B((4.6, 11.8, 6.6), (6.8, 15.6, 7.1), "leather"), B((4.5, 11.8, 6.5), (6.9, 12.5, 7.2), G),
             B((4.6, 13.6, 8.9), (6.8, 15.6, 9.3), "leather"), B((6.9, 13.9, 8.9), (7.5, 15.2, 9.3), "leather")]
    block("castle_falcon_perch", "Castle Falcon Perch", perch, shape=(3, 0, 3, 13, 22, 13))

    ryb = ("y", 22.5, (10.5, 4, 9))
    dog = [B((1.5, 0, 3.5), (14.5, 1, 12.5), WICKER), both((0.5, 0, 4.5), (2, 5, 12), WICKER), B((2.5, 0, 12), (13.5, 5.6, 13.5), WICKER),
           both((1.2, 0, 11), (3.2, 5.3, 12.8), WICKER), both((1.2, 0, 3.2), (3.2, 3.6, 5), WICKER), both((2.5, 0, 2.5), (5.5, 3, 4), WICKER), B((5.5, 0, 2.5), (10.5, 1.8, 4), WICKER),
           both((0.3, 5, 4.3), (2.2, 5.6, 12.2), "straw"), B((2.3, 5.6, 11.8), (13.7, 6.2, 13.7), "straw"), both((1, 5.3, 10.8), (3.4, 5.9, 13), "straw"),   # the plaited rim
           both((1, 3.6, 3), (3.4, 4.2, 5.2), "straw"), both((2.3, 3, 2.3), (5.6, 3.6, 4.2), "straw"),
           both((-0.2, 3, 7), (0.5, 4.6, 9), "leather"),                                                                                     # handles
           B((2, 1, 4), (14, 3, 12), "linen"), B((2.5, 3, 5), (12.5, 3.8, 11.6), VB), B((3, 3.8, 8), (8, 4.7, 11.2), VB), B((8.5, 3.8, 5.4), (12, 4.3, 7.6), VB),
           B((2.5, 3.8, 6), (12.5, 3.86, 6.5), G, faces=("up",)), B((5.8, 1.8, 2.2), (10.2, 3.9, 5.2), VB), B((5.8, 1.3, 2.15), (10.2, 1.8, 2.45), G),
           B((8.6, 4.3, 8.6), (12.4, 5, 9.4), "wax", rot=ryb), B((8, 4.2, 8.3), (8.8, 5.1, 9.7), "wax", rot=ryb), B((12.2, 4.2, 8.3), (13, 5.1, 9.7), "wax", rot=ryb),   # the bone
           B((3.6, 4.7, 9), (5.2, 6.3, 10.6), "velvet_red"), B((3.5, 5.3, 8.9), (5.3, 5.7, 10.7), G)]                                           # a ball
    block("castle_dog_bed", "Castle Dog Bed", dog, shape=(0.5, 0, 2.5, 15.5, 5, 13.5))
