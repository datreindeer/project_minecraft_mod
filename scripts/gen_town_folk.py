"""Clothes of the mayor and the town workers (village/TownMayor, TownWorker; client/village/TownFolkRenderers): overlays in the
vanilla villager texture layout, drawn over villager.png and type/plains.png on client/village/VillagerArmsModel (the
regions are those of scripts/gen_town_guard.py: upper arm 44,22 4x8x4; forearm and cuff inside the bridge 40,38; legs 0,22;
body 16,20; robe 0,38 8x20x6; hat 32,0 8x10x8; hat rim 30,47 16x16x1). Usage: python scripts/gen_town_folk.py.
Also the worker's spawn egg."""
import random
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent / "src/main/resources"
A = ROOT / "assets/mechanical"
OUT = A / "textures/entity/town"


def faces(u, v, w, h, d):
    return [("top", u + d, v, w, d), ("bottom", u + d + w, v, w, d), ("right", u, v + d, d, h), ("front", u + d, v + d, w, h),
            ("left", u + d + w, v + d, d, h), ("back", u + d + w + d, v + d, w, h)]


class Sheet:
    def __init__(self, seed):
        self.img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
        self.px = self.img.load()
        self.rand = random.Random(seed)

    def paint(self, u, v, w, h, d, f):
        for name, x0, y0, fw, fh in faces(u, v, w, h, d):
            for x in range(fw):
                for y in range(fh):
                    c = f(name, x, y, fw, fh)
                    if c is not None:
                        self.px[x0 + x, y0 + y] = c

    def cloth(self, base, dark, light, x, y, weave=3):
        """A woven cloth: a faint twill of darker and lighter threads."""
        if (x * 3 + y * 5) % 11 == 0:
            return dark
        return light if (x * 5 + y * 7) % 13 == 0 else base

    def sleeves(self, cloth, cuff, cuff_dark):
        """Upper arms of one cloth; the forearm in the bridge the same cloth with a cuff on its last row."""
        self.paint(44, 22, 4, 8, 4, lambda n, x, y, fw, fh: cloth(x, y))
        self.paint(40, 38, 8, 4, 4, lambda n, x, y, fw, fh: cloth(x, y) if n == "top" else (cuff_dark if n == "bottom" else (cuff if y >= 2 else cloth(x, y))))
        for x in range(48, 52):
            for y in range(38, 42):
                self.px[x, y] = cuff_dark

    def legs(self, trousers, boot, boot_light, from_row=8):
        self.paint(0, 22, 4, 12, 4, lambda n, x, y, fw, fh: (boot_light if y == from_row else boot) if n == "bottom" or (n != "top" and y >= from_row) else trousers)

    def body(self, f):
        self.paint(16, 20, 8, 12, 6, f)

    def robe(self, f):
        self.paint(0, 38, 8, 20, 6, f)

    def hat(self, f):
        self.paint(32, 0, 8, 10, 8, f)

    def brim(self, colour, dark, under, radius=8):
        """A round brim on the hat rim, {@code radius} pixels from the middle."""
        for i in range(16):
            for j in range(16):
                dx, dy = i - 7.5, j - 7.5
                if dx * dx + dy * dy > radius * radius:
                    continue
                edge = dx * dx + dy * dy > (radius - 1) ** 2
                self.px[31 + i, 48 + j] = dark if edge else colour
                if 48 + i < 64:
                    self.px[48 + i, 48 + j] = under

    def save(self, name):
        OUT.mkdir(parents=True, exist_ok=True)
        self.img.save(OUT / f"{name}.png")


def rgb(h):
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), 255)


# ---------------------------------------------------------------- the mayor
s = Sheet(1)
CRIMSON, CRIMSON_D, CRIMSON_L = rgb("8a1f2c"), rgb("5e121c"), rgb("a8323c")
FUR, FUR_D, FUR_SPOT = rgb("eae4d6"), rgb("c8c0ae"), rgb("2a2420")
GOLD, GOLD_D, GOLD_L = rgb("d8aa36"), rgb("9a7420"), rgb("f6dc84")
VELVET, VELVET_L = rgb("1e1a24"), rgb("3a3244")


def mayor_cloth(x, y):
    return s.cloth(CRIMSON, CRIMSON_D, CRIMSON_L, x, y)


def fur(x, y):
    return FUR_SPOT if (x * 7 + y * 5) % 11 == 0 else (FUR_D if (x + y) % 3 == 0 else FUR)


s.sleeves(mayor_cloth, FUR, FUR_D)
s.legs(rgb("2e2430"), rgb("1c1614"), rgb("33281f"), 9)
s.body(lambda n, x, y, fw, fh: mayor_cloth(x, y))


def mayor_robe(n, x, y, fw, fh):
    if n == "top":
        return fur(x, y)  # the fur collar over the shoulders
    if n == "bottom":
        return CRIMSON_D
    if y >= 18:
        return None
    if y == 0 or y >= 16 and n == "front":
        return fur(x, y)  # collar, and the hem where it shows in front of the cape
    if n == "front":
        if x in (3, 4) and y >= 9:
            return fur(x, y)  # the robe opens over a fur-lined front
        # the chain of office: a V of gold links from the shoulders down to a medallion
        for side in (0, 1):
            cx = 1 + (y - 1) // 2 if side == 0 else 6 - (y - 1) // 2
            if 1 <= y <= 5 and x == cx:
                return GOLD_L if y % 2 else GOLD_D
        if y in (6, 7) and x in (3, 4):
            return GOLD_L if y == 6 else GOLD
        if y == 8 and x in (3, 4):
            return GOLD_D
    if n == "back" and y == 1:
        return GOLD_D if x % 2 else GOLD  # the chain round the back of the neck
    return mayor_cloth(x, y)


s.robe(mayor_robe)


def velvet_cap(n, x, y, fw, fh):
    if n == "top":
        return VELVET_L if (x + y) % 6 == 0 else VELVET
    if n == "bottom":
        return None
    if y < 2:
        return VELVET
    if y == 2:
        return GOLD if x % 2 else GOLD_D  # a gold band
    return None


s.hat(velvet_cap)
# an old man's face: bushy white brows over the eyes (the unibrow row is 13), a furrowed brow, white hair round a bald crown
WHITE, WHITE_D, WRINKLE = rgb("e8e4dc"), rgb("bdb8ae"), rgb("9c6a52")
for x in range(9, 15):
    s.px[x, 13] = WHITE if x % 2 else WHITE_D
for x in (9, 10, 13, 14):
    s.px[x, 12] = WHITE_D
for x in range(10, 14):
    s.px[x, 10] = WRINKLE
for x in (9, 14):
    s.px[x, 15] = WRINKLE  # creases beside the nose
for u0, skip in ((0, (6, 7)), (16, (0, 1)), (24, ())):  # right side, left side, back of the head
    for x in range(8):
        if x in skip:
            continue
        for y in range(6, 10):  # a fringe of grey hair low round the back of the head, thinning upward
            if y == 6 and (x * 5) % 3 == 0:
                continue
            s.px[u0 + x, 8 + y] = rgb("c9c4ba") if (x * 3 + y) % 4 else rgb("a8a398")
# his robe's velvet takes the town's colour (client/village/TownFolkRenderers tints it with the arms' field): it goes grey on a
# layer of its own, the fur, chain, cap and face stay
GREYS = {CRIMSON: (190, 190, 190, 255), CRIMSON_D: (140, 140, 140, 255), CRIMSON_L: (225, 225, 225, 255)}
robe_cloth = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
for x in range(64):
    for y in range(64):
        col = s.px[x, y]
        if col in GREYS:
            robe_cloth.putpixel((x, y), GREYS[col])
            s.px[x, y] = (0, 0, 0, 0)
robe_cloth.save(OUT / "mayor_cloth.png")
s.save("mayor")

# the mayor's state cape and beard (client/village/MayorCapeLayer): 64x32, box UVs of that layer
c = Sheet(7)
c.img = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
c.px = c.img.load()
VEL, VEL_D, VEL_L = rgb("8c1a28"), rgb("5c0e18"), rgb("b02e3a")
ERM, ERM_D, ERM_TAIL = rgb("f2eee4"), rgb("d4cebe"), rgb("1a1612")


def ermine(x, y):
    return ERM_TAIL if (x % 4 == 1 and y % 3 == 1) or (x % 4 == 3 and y % 3 == 2 and x % 8 == 3) else (ERM_D if (x + y) % 5 == 0 else ERM)


def velvet(x, y):
    return VEL_L if (x * 3 + y) % 7 == 0 else (VEL_D if (x + y * 2) % 9 == 0 else VEL)


def box(u, v, w, h, d, f):
    for name, x0, y0, fw, fh in faces(u, v, w, h, d):
        for x in range(fw):
            for y in range(fh):
                col = f(name, x, y, fw, fh)
                if col is not None:
                    c.px[x0 + x, y0 + y] = col


box(0, 0, 10, 3, 7, lambda n, x, y, fw, fh: ermine(x, y))  # the fur mantle
box(34, 0, 2, 2, 1, lambda n, x, y, fw, fh: GOLD_L if (x + y) % 2 == 0 else GOLD)  # the clasp


def length(crest, hem_row):
    """A length of the cape: the outside (back face) crimson with a gold edge, the lining (front face, toward him) ermine."""
    def f(n, x, y, fw, fh):
        if n == "front":
            return ermine(x, y)
        if n in ("top", "bottom"):
            return GOLD_D if n == "bottom" and hem_row else VEL_D
        if n in ("right", "left"):
            return GOLD_D
        # the outside
        if x in (0, fw - 1) or (hem_row and y >= fh - 2):
            return GOLD if (x + y) % 2 else GOLD_D
        if crest:
            m = fw // 2  # 5 on the 11 wide length
            # the town's crest in gold thread: a shield with a pointed foot, on it a tower with two merlons and a door
            half = 2 if y <= 4 else 1 if y == 5 else 0
            if abs(x - m) == half + 1 and y <= 6 or y == 0 and abs(x - m) <= 3:
                return GOLD_D
            if abs(x - m) <= half and 1 <= y <= 6:
                return VEL_D  # the shield's field: the town's charge is laid on it in the metal (below)
        return velvet(x, y)
    return f


box(0, 12, 10, 7, 1, length(False, False))  # top length
box(0, 22, 11, 7, 1, length(True, False))   # middle length, with the crest between the shoulder blades
box(24, 12, 12, 6, 1, length(False, True))  # the hem
# the beard: white, a little greyer in its depths, the point and the side whiskers
BEARD, BEARD_D, BEARD_L = rgb("ece8e0"), rgb("bcb6aa"), rgb("fbfaf6")


def beard(n, x, y, fw, fh):
    return BEARD_L if (x * 2 + y) % 5 == 0 else (BEARD_D if (x + y * 3) % 7 == 0 else BEARD)


box(36, 3, 6, 5, 1, beard)
box(50, 3, 4, 3, 1, beard)
box(36, 10, 1, 4, 3, beard)
# the velvet takes the arms' field and the gold work their metal (MayorCapeLayer tints each layer): split them off
VGREYS = {VEL: (190, 190, 190, 255), VEL_D: (140, 140, 140, 255), VEL_L: (225, 225, 225, 255)}
MGREYS = {GOLD: (225, 225, 225, 255), GOLD_D: (170, 170, 170, 255), GOLD_L: (255, 255, 255, 255)}
cape_cloth = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
cape_metal = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
for x in range(64):
    for y in range(32):
        col = c.px[x, y]
        if col in VGREYS:
            cape_cloth.putpixel((x, y), VGREYS[col])
            c.px[x, y] = (0, 0, 0, 0)
        elif col in MGREYS:
            cape_metal.putpixel((x, y), MGREYS[col])
            c.px[x, y] = (0, 0, 0, 0)
c.img.save(OUT / "mayor_cape.png")
cape_cloth.save(OUT / "mayor_cape_cloth.png")


def crest(name, dx, y):
    """The town's charge on the crest shield (middle length, back face at 13,23; shield middle x 5, rows 1..6)."""
    cy = y - 3
    return {"cross": dx == 0 or cy == 0 and abs(dx) <= 2,
            "saltire": abs(abs(dx) - abs(y - 3.5)) < 0.6 and y <= 5,
            "fleur": dx == 0 and 1 <= y <= 5 or y == 3 and abs(dx) == 1 or y == 2 and abs(dx) == 2,
            "roundel": dx * dx + cy * cy <= 2,
            "lozenge": abs(dx) + abs(cy) <= 2 and not (abs(dx) + abs(cy) == 0),
            "chevron": y == 4 - abs(dx) or y == 5 - abs(dx) and abs(dx) == 2,
            "bend": dx == cy or dx == cy + 1,
            "pale": dx == 0}[name]


for name in ["cross", "saltire", "fleur", "roundel", "lozenge", "chevron", "bend", "pale"]:
    im = cape_metal.copy()
    for x in range(11):
        for y in range(1, 7):
            half = 2 if y <= 4 else 1 if y == 5 else 0
            if abs(x - 5) <= half and crest(name, x - 5, y):
                im.putpixel((13 + x, 23 + y), (255, 255, 255, 255))
    im.save(OUT / f"mayor_cape_metal_{name}.png")

# ---------------------------------------------------------------- the workers
ROLES = {}

# woodcutter: a green wool tunic, a leather apron and bracers, a green cowl
s = Sheet(2)
G, G_D, G_L = rgb("4a5e2c"), rgb("33421d"), rgb("627a3c")
LEATHER, LEATHER_D, LEATHER_L = rgb("6b4a2c"), rgb("4a321c"), rgb("85603a")
s.sleeves(lambda x, y: s.cloth(G, G_D, G_L, x, y), LEATHER, LEATHER_D)
s.legs(rgb("4a3c2e"), rgb("2e2218"), rgb("443224"))
s.body(lambda n, x, y, fw, fh: s.cloth(G, G_D, G_L, x, y))


def woodcutter(n, x, y, fw, fh):
    if n in ("top", "bottom"):
        return G if n == "top" else G_D
    if y >= 15:
        return None
    if y == 7:
        return LEATHER_D  # belt
    if n == "front" and y >= 3 and 1 <= x <= 6:
        if y == 3:
            return LEATHER_D  # the apron's bib top
        return LEATHER_L if (x + y) % 5 == 0 else (rgb("8a6a40") if (x * 3 + y) % 13 == 0 else LEATHER)  # sawdust specks
    return s.cloth(G, G_D, G_L, x, y)


s.robe(woodcutter)


def cowl(n, x, y, fw, fh):
    if n == "top":
        return G_D if (x + y) % 4 == 0 else G
    if n == "bottom":
        return None
    if n == "back" and y < 7:
        return G if y < 6 else G_D  # the hood falls down the back of the head
    if n in ("right", "left") and y < 5 and not (n == "right" and x == 0 or n == "left" and x == fw - 1):
        return G
    if y < 2:
        return G
    if y == 2:
        return G_D
    return None


s.hat(cowl)
ROLES["woodcutter"] = s

# miner: a soot-stained leather jerkin over a grey shirt, knee pads, a leather skullcap
s = Sheet(3)
GREY, GREY_D, GREY_L = rgb("6a665e"), rgb("4c4944"), rgb("85817a")
JERKIN, JERKIN_D = rgb("5c3e26"), rgb("3e2918")
SOOT = rgb("2a2622")


def sooty(c, x, y):
    return SOOT if s.rand.random() < 0.12 else c


s.sleeves(lambda x, y: sooty(s.cloth(GREY, GREY_D, GREY_L, x, y), x, y), JERKIN, JERKIN_D)
s.legs(rgb("3e3832"), rgb("24201c"), rgb("3a322a"), 7)
s.body(lambda n, x, y, fw, fh: s.cloth(GREY, GREY_D, GREY_L, x, y))


def miner(n, x, y, fw, fh):
    if n in ("top", "bottom"):
        return JERKIN if n == "top" else JERKIN_D
    if y >= 14:
        return None
    if y == 8:
        return rgb("a08a50") if n == "front" and x in (3, 4) else JERKIN_D  # belt and buckle
    if n == "front" and x in (3, 4) and y < 8:
        return GREY_D  # laced front
    return sooty(JERKIN if (x + y) % 4 else JERKIN_D, x, y)


s.robe(miner)


def skullcap(n, x, y, fw, fh):
    if n == "top":
        return JERKIN_D if (x * y) % 5 == 0 else JERKIN
    if n == "bottom":
        return None
    if y < 2:
        return JERKIN
    if y == 2:
        return JERKIN_D
    return None


s.hat(skullcap)
ROLES["miner"] = s

# lamplighter: a long navy coat with brass buttons, a black tall hat with a narrow brim
s = Sheet(4)
NAVY, NAVY_D, NAVY_L = rgb("232c48"), rgb("161c30"), rgb("34406a")
BRASS = rgb("c49a3c")
BLACK, BLACK_L = rgb("16141a"), rgb("2c2a34")
s.sleeves(lambda x, y: s.cloth(NAVY, NAVY_D, NAVY_L, x, y), NAVY_D, BLACK)
s.legs(rgb("26242a"), rgb("141216"), rgb("26222a"), 10)
s.body(lambda n, x, y, fw, fh: s.cloth(NAVY, NAVY_D, NAVY_L, x, y))


def lamplighter(n, x, y, fw, fh):
    if n in ("top", "bottom"):
        return NAVY_L if n == "top" else NAVY_D
    if y >= 19:
        return None
    if n == "front":
        if x in (3, 4):
            return NAVY_D  # where the coat closes
        if x in (2, 5) and y in (2, 5, 8, 11):
            return BRASS
    if y == 9:
        return BLACK
    return s.cloth(NAVY, NAVY_D, NAVY_L, x, y)


s.robe(lamplighter)


def tall_hat(n, x, y, fw, fh):
    if n == "top":
        return BLACK_L if (x + y) % 5 == 0 else BLACK
    if n == "bottom":
        return None
    if y < 3:
        return BLACK
    if y == 3:
        return rgb("4a3a2a")  # a leather band
    return None


s.hat(tall_hat)
s.brim(BLACK, BLACK_L, BLACK, radius=6)
ROLES["lamplighter"] = s

# sweeper: a patched grey smock, an off-white apron, a cloth cap
s = Sheet(5)
SMOCK, SMOCK_D, SMOCK_L = rgb("7c7a72"), rgb("5c5a54"), rgb("96948c")
APRON, APRON_D = rgb("d6ceb8"), rgb("aaa28c")
PATCH = rgb("6e5a3e")
s.sleeves(lambda x, y: s.cloth(SMOCK, SMOCK_D, SMOCK_L, x, y), SMOCK_D, rgb("44423e"))
s.legs(rgb("4e4a44"), rgb("2c2a26"), rgb("403c36"))
s.body(lambda n, x, y, fw, fh: s.cloth(SMOCK, SMOCK_D, SMOCK_L, x, y))


def sweeper(n, x, y, fw, fh):
    if n in ("top", "bottom"):
        return SMOCK if n == "top" else SMOCK_D
    if y >= 16:
        return None
    if n == "front" and y >= 6 and 1 <= x <= 6:
        return APRON_D if y == 6 or (x + y) % 6 == 0 else APRON
    if n == "back" and 9 <= y <= 11 and 2 <= x <= 4:
        return PATCH  # a patch on the back
    if y == 6:
        return APRON_D  # the apron string
    return s.cloth(SMOCK, SMOCK_D, SMOCK_L, x, y)


s.robe(sweeper)


def flat_cap(n, x, y, fw, fh):
    if n == "top":
        return SMOCK_D if (x + y) % 3 == 0 else SMOCK
    if n == "bottom":
        return None
    if y < 2:
        return SMOCK
    return None


s.hat(flat_cap)
ROLES["sweeper"] = s

# messenger: a blue tunic quartered with the town's red, a satchel strap across the chest, a cap with a feather
s = Sheet(6)
BLUE, BLUE_D, BLUE_L = rgb("2e4c86"), rgb("1e3462"), rgb("44649e")
RED, RED_D = rgb("8e1e20"), rgb("62141a")
STRAP, STRAP_D = rgb("6b4a2c"), rgb("4a321c")
s.sleeves(lambda x, y: s.cloth(RED, RED_D, rgb("a83234"), x, y) if x < 2 else s.cloth(BLUE, BLUE_D, BLUE_L, x, y), STRAP, STRAP_D)
s.legs(rgb("3a3442"), rgb("2a1e16"), rgb("44301e"), 7)
s.body(lambda n, x, y, fw, fh: s.cloth(BLUE, BLUE_D, BLUE_L, x, y))


def messenger(n, x, y, fw, fh):
    if n in ("top", "bottom"):
        return BLUE if n == "top" else BLUE_D
    if y >= 13:
        return None
    if n == "front" and (x + y == 8 or x + y == 9) and y < 9:
        return STRAP if x + y == 8 else STRAP_D  # the strap from shoulder to hip
    if n == "back" and (x - y == -1 or x - y == 0) and y < 9:
        return STRAP
    if y == 9:
        return STRAP_D
    if n in ("front", "back") and (x < 4) == (y < 5):
        return s.cloth(RED, RED_D, rgb("a83234"), x, y)  # quartered with the town's red
    return s.cloth(BLUE, BLUE_D, BLUE_L, x, y)


s.robe(messenger)
FEATHER, FEATHER_D = rgb("e8e2d0"), rgb("b8b09a")


def feathered_cap(n, x, y, fw, fh):
    if n == "top":
        return RED_D if (x + y) % 4 == 0 else RED
    if n == "bottom":
        return None
    if y < 2:
        return RED
    if n == "left" and x in (5, 6) and y < 4:
        return FEATHER if x == 5 else FEATHER_D  # a feather stuck in the band
    if y == 2:
        return RED_D
    return None


s.hat(feathered_cap)
ROLES["messenger"] = s

# drover: an undyed russet wool coat with a rope belt, muddy boots, a wide straw hat
s = Sheet(7)
RUSSET, RUSSET_D, RUSSET_L = rgb("8a5a34"), rgb("633e22"), rgb("a67244")
ROPE, ROPE_D = rgb("c8b07a"), rgb("94804e")
STRAW, STRAW_D, STRAW_L = rgb("d8c070"), rgb("a8904a"), rgb("ecd88e")
s.sleeves(lambda x, y: s.cloth(RUSSET, RUSSET_D, RUSSET_L, x, y), RUSSET_D, rgb("3e2614"))
s.legs(rgb("5a5040"), rgb("3a2c1c"), rgb("5c4a30"), 7)
s.body(lambda n, x, y, fw, fh: s.cloth(RUSSET, RUSSET_D, RUSSET_L, x, y))


def drover(n, x, y, fw, fh):
    if n in ("top", "bottom"):
        return RUSSET if n == "top" else RUSSET_D
    if y >= 15:
        return None
    if y == 8:
        return ROPE_D if x % 2 else ROPE  # the rope belt
    if n == "front" and x == 5 and 9 <= y <= 11:
        return ROPE  # its end hanging
    if y == 14:
        return RUSSET_D  # the hem
    return s.cloth(RUSSET, RUSSET_D, RUSSET_L, x, y)


s.robe(drover)


def straw_hat(n, x, y, fw, fh):
    if n == "top":
        return STRAW_D if (x + y) % 3 == 0 else STRAW
    if n == "bottom":
        return None
    if y < 3:
        return STRAW_L if (x + y) % 2 else STRAW
    if y == 3:
        return RUSSET_D  # a band
    return None


s.hat(straw_hat)
s.brim(STRAW, STRAW_D, STRAW_D, radius=7)
ROLES["drover"] = s

# the messenger wears his town's arms: the blue of his tunic takes the field, the red quarters the metal
msg = ROLES["messenger"]
field_im, metal_im = Image.new("RGBA", (64, 64), (0, 0, 0, 0)), Image.new("RGBA", (64, 64), (0, 0, 0, 0))
F_GREY = {BLUE: (190, 190, 190, 255), BLUE_D: (140, 140, 140, 255), BLUE_L: (225, 225, 225, 255)}
M_GREY = {RED: (225, 225, 225, 255), RED_D: (170, 170, 170, 255), rgb("a83234"): (250, 250, 250, 255)}
for x in range(64):
    for y in range(64):
        col = msg.px[x, y]
        if col in F_GREY:
            field_im.putpixel((x, y), F_GREY[col])
            msg.px[x, y] = (0, 0, 0, 0)
        elif col in M_GREY:
            metal_im.putpixel((x, y), M_GREY[col])
            msg.px[x, y] = (0, 0, 0, 0)
field_im.save(OUT / "worker_messenger_field.png")
metal_im.save(OUT / "worker_messenger_metal.png")
for role, sheet in ROLES.items():
    sheet.save("worker_" + role)

# spawn egg: the tribesperson's egg in leather brown and green
egg = Image.open(A / "textures/item/tribesperson_spawn_egg.png").convert("RGBA")
ep = egg.load()
for x in range(egg.width):
    for y in range(egg.height):
        r, g, b, a = ep[x, y]
        if a:
            lum = (r * 3 + g * 6 + b) // 10
            ep[x, y] = (min(255, lum // 2 + 60), min(255, lum // 3 + 40), lum // 5, a) if lum > 90 else (lum // 3, min(255, lum + 60), lum // 3, a)
egg.save(A / "textures/item/town_worker_spawn_egg.png")
for n in ("town_worker_spawn_egg",):
    (A / f"models/item/{n}.json").write_text('{\n  "parent": "minecraft:item/generated",\n  "textures": {\n    "layer0": "mechanical:item/' + n + '"\n  }\n}\n', encoding="utf-8")
    (A / f"items/{n}.json").write_text('{\n  "model": {\n    "type": "minecraft:model",\n    "model": "mechanical:item/' + n + '"\n  }\n}\n', encoding="utf-8")
print("town folk: mayor and", len(ROLES), "workers")
