"""Textures of the fruit plants with their own shapes (Tropics.java): stems, the great leaves and fronds, fruit skins,
vine faces, ground plant parts and the items. Standalone (not in the generator chain): python scripts/gen_tropics_textures.py"""
import math
import random
from pathlib import Path

from PIL import Image

TEX = Path(__file__).resolve().parent.parent / "src/main/resources/assets/mechanical/textures"


def rgb(h):
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), 255)


def save(img, path):
    (TEX / path).parent.mkdir(parents=True, exist_ok=True)
    img.save(TEX / f"{path}.png")


def new(w=16, h=16):
    return Image.new("RGBA", (w, h))


def put(img, x, y, c):
    if 0 <= x < img.width and 0 <= y < img.height:
        img.putpixel((int(x), int(y)), rgb(c) if isinstance(c, str) else c)


def rows_img(rows, pal, w=16, h=16):
    img = new(w, h)
    assert len(rows) <= h and all(len(r) <= w for r in rows), rows
    pal = dict(zip(pal.split()[::2], pal.split()[1::2]))
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c != ".":
                put(img, x, y, pal[c])
    return img


def noise(seed, cols, weights, w=16, h=16):
    r, img = random.Random(seed), new(w, h)
    for y in range(h):
        for x in range(w):
            put(img, x, y, r.choices(cols, weights)[0])
    return img


# ---------------------------------------------------------------- stems
def stems():
    r = random.Random("banana_stem")
    # banana pseudostem: tall overlapping leaf sheaths, fresh green with brown papery edges
    img = new()
    cols = [r.choice("6f8c34 7a9a3c 86a644 789838".split()) for _ in range(16)]
    for x in range(16):
        for y in range(16):
            put(img, x, y, cols[x] if r.random() < 0.85 else "90b04c")
    for x0, y0, length in ((1, 0, 13), (6, 5, 14), (11, 9, 12), (14, 2, 8), (4, 12, 9)):
        for i in range(length):  # a sheath's edge: a slanting dark seam with a dry brown lip
            x, y = (x0 + i // 4) % 16, (y0 + i) % 16
            put(img, x, y, "4c6424")
            put(img, (x + 1) % 16, y, "8a6a34" if i < length // 2 else "a8bc60")
    save(img, "block/banana_stem")
    # coconut palm: grey-brown, ringed with old leaf scars
    img = noise("coco_trunk", ["8a7458", "7c684e", "96805f", "6e5a44"], [5, 4, 2, 2])
    r = random.Random("coco_rings")
    for y0 in (1, 5, 9, 13):
        for x in range(16):
            y = y0 + (1 if (x + y0) % 7 in (3, 4) else 0)
            put(img, x, y, "4a3a2c" if r.random() < 0.85 else "5c4a38")
            put(img, x, y + 1, "a8926c" if r.random() < 0.7 else "96805f")
    save(img, "block/coconut_trunk")
    # papaya: soft grey-green stem with rows of big leaf scars
    img = noise("papaya_trunk", ["9a9c74", "8e906a", "a6a880", "868862"], [5, 4, 2, 2])
    for row, y0 in enumerate((1, 6, 11)):
        for x0 in (1 + row * 2, 9 + row * 2):
            for dx, dy, c in ((1, 0, "5c5a40"), (2, 0, "5c5a40"), (0, 1, "5c5a40"), (3, 1, "5c5a40"), (1, 1, "c8c4a0"),
                              (2, 1, "c8c4a0"), (1, 2, "b0ac88"), (2, 2, "706e50")):
                put(img, (x0 + dx) % 16, y0 + dy, c)
    save(img, "block/papaya_trunk")
    for name, ring, core in (("banana_stem", "5c7830", "d8e4a0"), ("coconut_trunk", "5a4634", "d0b488"), ("papaya_trunk", "70724e", "e4e0bc")):
        img = noise(name + "top", [core, ring], [6, 1])
        for i in range(16):
            for p in ((i, 0), (i, 15), (0, i), (15, i)):
                put(img, *p, ring)
        for a in range(0, 360, 12):
            put(img, 7.5 + 4 * math.cos(math.radians(a)), 7.5 + 4 * math.sin(math.radians(a)), ring)
        save(img, f"block/{name}_top")
    fibre = noise("crownshaft", ["9a7a46", "7e6234", "b4945a", "62481f"], [4, 4, 2, 2])
    for x in range(0, 16, 3):
        for y in range(16):
            put(img=fibre, x=(x + y // 5) % 16, y=y, c="5a4220")
    save(fibre, "block/coconut_fibre")


# ---------------------------------------------------------------- the great leaves (32x32: two 16x32 leaves side by side,
# the base at the bottom, the tip at the top)
def banana_blade(img, x0, seed, tears, pal):
    mid, light, body, dark, edge, rib = pal
    r = random.Random(seed)
    splits = {(r.choice((-1, 1)), r.randrange(5, 27)) for _ in range(tears)}
    for y in range(32):
        t = (31 - y) / 31  # 0 base .. 1 tip
        half = 0.6 if t < 0.06 else min(7.6, 7.8 * math.sin(math.pi * min(0.97, 0.16 + t * 0.8)) ** 0.55)
        for x in range(16):
            d = x - 7.5
            if abs(d) > half:
                continue
            side = 1 if d > 0 else -1
            vein = (y - int(abs(d) * 0.55)) % 4  # side veins climb from the midrib toward the edge
            c = light if vein == 0 else dark if vein == 2 and d > 0 else body
            if d < -1 and vein == 1:
                c = light
            if abs(d) > half - 1:
                c = edge if r.random() < 0.7 else dark
            if abs(d) <= 0.5:
                c = rib
            elif abs(d) <= 1.5 and d > 0:
                c = mid
            # a tear: a slit running from the edge in along a vein, browned at its lips
            gap = [(abs(d) - 2) for s, ty in splits if s == side and y - int(abs(d) * 0.55) == ty]
            if gap and abs(d) > 2:
                continue
            if any(s == side and y - int(abs(d) * 0.55) in (ty - 1, ty + 1) for s, ty in splits) and abs(d) > half - 2:
                c = "a89040"
            put(img, x0 + x, y, c)


def frond_blade(img, x0, seed, pal):
    """A pinnate palm frond: a yellow-green rib and slanting leaflets with sky between them."""
    rib, light, body, dark = pal
    r = random.Random(seed)
    for k in range(0, 30, 2):  # leaflet pairs, from the base up
        y = 30 - k
        t = k / 29
        reach = max(2, round(7.5 * math.sin(math.pi * min(0.95, 0.2 + t * 0.75))))
        for side in (-1, 1):
            n = reach + r.choice((0, 0, -1))
            for i in range(1, n + 1):
                x = (7 if side < 0 else 8) + side * i
                yy = y - (i * 2) // 3 - (1 if side > 0 else 0)
                c = light if side < 0 else body
                if i > n - 2:
                    c = dark if r.random() < 0.6 else "8a8a30"
                put(img, x0 + x, yy, c)
                if i < n - 1:
                    put(img, x0 + x, yy + 1, dark if i % 3 else body)
    for y in range(1, 32):
        put(img, x0 + 7, y, rib)
        if y > 12:
            put(img, x0 + 8, y, "8c8434")


def leaves():
    img = new(32, 32)
    banana_blade(img, 0, "banana_a", 3, ("7cb040", "8cc24a", "5c9a32", "477c28", "3c6a22", "d2e48c"))
    banana_blade(img, 16, "banana_b", 9, ("78a83c", "86b844", "56902e", "417224", "375f20", "c8d880"))
    save(img, "block/banana_leaf")
    img = new(32, 32)  # the dry dead leaf that hangs down the stem
    banana_blade(img, 0, "banana_dead", 12, ("9a7a3c", "a8884a", "8a6a32", "6e5226", "5a4220", "c4a860"))
    banana_blade(img, 16, "banana_heart", 0, ("a4d050", "b4dc60", "8cc040", "74a834", "64942c", "e4f0a0"))  # the young rolled leaf
    save(img, "block/banana_leaf_old")
    img = new(32, 32)
    frond_blade(img, 0, "coco_a", ("d0c050", "78ac38", "4e8a2c", "305c20"))
    frond_blade(img, 16, "coco_dead", ("a8884a", "b09050", "8a6a32", "5a4220"))
    save(img, "block/coconut_frond")
    # papaya: a big leaf split into seven pointed lobes, pale veins from the stalk at the bottom middle
    img = new(32, 32)
    cx, cy = 15.5, 19.0
    lobes = [(-168, 11), (-133, 15), (-90, 18), (-47, 15), (-12, 11), (162, 8), (18, 8)]
    for y in range(32):
        for x in range(32):
            d, a = math.hypot(x - cx, y - cy), math.degrees(math.atan2(y - cy, x - cx))
            best = 0
            for ang, length in lobes:
                off = abs((a - ang + 180) % 360 - 180)
                width = 19 - 13 * (d / length) if d < length else 0
                width += 5 if length * 0.5 < d < length * 0.7 else 0  # side points on each lobe
                if off < width:
                    best = max(best, 1)
            if best or d < 6:
                put(img, x, y, "4c8c34" if (x + y * 3) % 7 else "5ea03c")
    for y in range(32):  # outline one shade darker where a lobe meets the sky
        for x in range(32):
            if img.getpixel((x, y))[3] and any(not (0 <= x + dx < 32 and 0 <= y + dy < 32 and img.getpixel((x + dx, y + dy))[3])
                                               for dx, dy in ((1, 0), (0, 1))):
                put(img, x, y, "356a26")
    for ang, length in lobes:
        for i in range(int(length) - 2):
            x, y = cx + i * math.cos(math.radians(ang)), cy + i * math.sin(math.radians(ang))
            put(img, x, y, "c4d880" if i < length * 0.55 else "94bc58")
            if i in (6, 10):
                for turn in (-40, 40):
                    for j in (1, 2, 3):
                        put(img, x + j * math.cos(math.radians(ang + turn)), y + j * math.sin(math.radians(ang + turn)), "7cac4a")
    for y in range(int(cy), 32):
        put(img, 15, y, "c4d880")
        put(img, 16, y, "94bc58")
    save(img, "block/papaya_leaf")
    img = noise("stalk", ["b4c470", "a2b25e", "c2d080"], [4, 3, 2])
    save(img, "block/papaya_stalk")


# ---------------------------------------------------------------- fruit skins (used by box faces)
def skin(name, base, light, dark, fleck=None, ridges=0, n=0.12):
    r = random.Random(name)
    img = new()
    for y in range(16):
        for x in range(16):
            c = base
            if ridges and x % ridges == 0:
                c = light
            elif ridges and x % ridges == ridges - 1:
                c = dark
            if r.random() < n:
                c = r.choice((light, dark))
            if fleck and r.random() < 0.05:
                c = fleck
            put(img, x, y, c)
    save(img, f"block/{name}")


def fruit_skins():
    skin("banana_green", "7ca82c", "a4c844", "567c1c", ridges=4, n=0.05)
    skin("banana_ripe", "f0cc28", "fce468", "c89818", fleck="7a5410", ridges=4, n=0.05)
    skin("banana_bud", "7a2450", "a04468", "54163a", ridges=4)
    skin("banana_floret", "f4ecc0", "fffbe0", "d8c880")
    skin("coconut_green", "8ca830", "b4c84c", "647c20", fleck="c8a030", ridges=5, n=0.08)
    skin("coconut_ripe", "8a5c30", "ac7c44", "62401e", fleck="3c2410", ridges=3, n=0.3)
    skin("papaya_green", "5c8c2c", "80ac40", "406c1c", fleck="a8c060", ridges=5, n=0.06)
    skin("papaya_ripe", "f09820", "fcc038", "c86c10", fleck="98a828", ridges=5, n=0.08)
    skin("dragon_green", "6ca040", "90c05c", "4a7c28", ridges=4)
    skin("dragon_ripe", "d8246c", "f4548c", "a0104c", fleck="f880ac", n=0.1)
    for name, base, light, dark, eye in (("pineapple_green", "6c8c28", "90ac3c", "46601a", "9a5c70"),
                                         ("pineapple_ripe", "e8a820", "fcd040", "9c6410", "6c4410")):
        img = new()
        for y in range(16):
            for x in range(16):
                i, j = (x + (y // 3 % 2) * 2) % 4, y % 3  # staggered rows of eyes: a lit upper lip, a dark eye, gold between
                put(img, x, y, light if j == 0 and i in (1, 2) else eye if j == 1 and i == 1 else dark if j == 1 and i == 2 or j == 2 and i in (0, 3) else base)
        save(img, f"block/{name}")
    # strands of small cream flowers (coconut, papaya)
    r = random.Random("strands")
    img = new()
    for x0 in (2, 6, 9, 13):
        x = x0
        for y in range(r.randrange(10, 16)):
            x += r.choice((-1, 0, 0, 1))
            put(img, x, y, "b8a850")
            if y % 2:
                put(img, x + r.choice((-1, 1)), y, r.choice(("fff4c4", "f4e490")))
    save(img, "block/palm_blossom")


# ---------------------------------------------------------------- vines: kiwi and passion fruit (as the grape vine's faces)
KIWI_LEAF = [".hll.", "hllmm", "llvmm", "lmvmd", ".mmd."]  # round, heart-based
PASSION_LEAF = ["..h..", ".hlm.", "hlvmm", "h.v.m", "l.d.d"]  # three lobes


def stamp(img, x, y, rows, pal, flip=False):
    for j, row in enumerate(rows):
        for i, c in enumerate(row[::-1] if flip else row):
            if c != ".":
                put(img, (x + i) % 16, (y + j) % 16, pal[c])


def vine_leaves(seed, leaf, pal, cane, count):
    r = random.Random(seed)
    img = new()
    for x0 in (3, 11):
        x = x0
        for y in range(16):
            x += r.choice((-1, 0, 0, 0, 1))
            put(img, x % 16, y, cane)
    spots = [(x, y) for y in (0, 4, 8, 12) for x in (0, 4, 8, 12)]
    r.shuffle(spots)
    for i, (x, y) in enumerate(spots[:count]):
        stamp(img, x + r.randrange(-1, 2) + (y // 4 % 2) * 2, y + r.randrange(-1, 2), leaf, pal, i % 2 == 0)
    return img


def vines():
    pals = {
        "kiwi_vine": (KIWI_LEAF, dict(h="a4c468", l="7ca048", m="5c8434", d="3c6024", v="b4bc80"), "8a5c38", "5c3c24"),
        "passion_fruit_vine": (PASSION_LEAF, dict(h="7cd058", l="4cac3c", m="348c30", d="206424", v="c4e890"), "6c8c34", "8a7a4c"),
    }
    # flowers, unripe fruit, ripe fruit: rows and colours, and where they hang
    fruit = {
        "kiwi_vine": (([".W.", "WyW", ".W."], "W fffbe4 y e8b820"),
                      ([".s..", "hbb.", "bbbd", "bbbd", ".dd."], "s 5c3c24 h b4bc70 b 8c9c48 d 64742c"),
                      ([".s..", "hbb.", "bbbd", "bfbd", ".dd."], "s 5c3c24 h b8905c b 8c6434 d 604020 f c8a878")),
        "passion_fruit_vine": ((["..W..", "WpppW", ".pyp.", "WpppW", "..W.."], "W ffffff p 8c44b4 y f0e080"),
                               ([".s..", "hhb.", "hbbd", "bbbd", ".dd."], "s 6c8c34 h b4e070 b 7cb438 d 548424"),
                               ([".s..", "hhb.", "hbbd", "bfbd", ".dd."], "s 6c8c34 h a86cb8 b 6c2c7c d 44164c f e8c0f0")),
    }
    spots = {"kiwi_vine": [(1, 3), (4, 6), (10, 1), (8, 9), (12, 11)],
             "passion_fruit_vine": [(2, 1), (9, 6), (3, 10)]}
    for name, (leaf, pal, cane, barecane) in pals.items():
        green = vine_leaves(name, leaf, pal, cane, 13)
        for stage in range(4):
            save(green, f"block/{name}_stage{stage}")
        bare = new()  # winter: two twisting canes and short side shoots
        r = random.Random(name + "twigs")
        for x in (4, 11):
            for y in range(16):
                x += r.choice((-1, 0, 1)) if y % 3 == 0 else 0
                put(bare, x % 16, y, barecane)
                if r.random() < 0.3:
                    d = r.choice((-1, 1))
                    for i in range(1, r.randrange(2, 6)):
                        put(bare, (x + d * i) % 16, (y - i * 2 // 3) % 16, barecane)
        save(bare, f"block/{name}_bare")
        for stage, (rows, cols) in enumerate(fruit[name], start=1):
            img = new()
            pos = spots[name] if stage > 1 else spots[name][::2] + spots[name][1:2]
            for x, y in pos:
                stamp(img, x, y, rows, dict(zip(cols.split()[::2], cols.split()[1::2])))
            save(img, f"block/{name}_stage{stage}_fruit")


# ---------------------------------------------------------------- ground plants
def ground_plants():
    # pineapple leaf: a stiff grey-green sword with saw teeth, base at the bottom
    img = new()
    for y in range(16):
        half = min(5.6, 0.6 + y * 0.45)
        for x in range(16):
            d = x - 7.5
            if abs(d) <= half:
                put(img, x, y, "a8bc84" if abs(d) <= 0.5 else "6c8c58" if d < 0 else "567448")
        if y % 3 == 1 and y > 2:
            for s in (-1, 1):
                put(img, 7.5 + s * (half + 0.7), y - 1, "a08048")
    put(img, 7, 0, "b06848")
    put(img, 7, 1, "8c7c4c")
    save(img, "block/pineapple_leaf")
    img = new()  # dragon fruit stem: a three-winged cactus rib seen flat, scalloped edges with spine tufts
    for y in range(16):
        half = 4.5 - (1.2 if y % 5 in (2, 3) else 0)
        for x in range(16):
            d = x - 7.5
            if abs(d) <= half + 2:
                if abs(d) > half:
                    continue
                put(img, x, y, "8cc070" if abs(d) <= 0.5 else "3c7434" if abs(d) > half - 1 else "5c9c48" if d < 0 else "4c8a3c")
        if y % 5 == 0:
            for s in (-1, 1):
                put(img, 7.5 + s * (half - 0.2), y, "e8dca8")
    save(img, "block/dragon_fruit_stem")
    save(rows_img(["................", "......W..W......", "...W..WW.W..W...", "...WW.WWWW.WW...", "....WWWccWWW....",
                   ".WWWWccyyccWWWW.", "...WWcyyyycWW...", "..WWWWcyycWWWW..", ".....WWccWW.....", "....gWWWWWWg....",
                   ".....ggWWgg.....", "......gggg......", ".......gg.......", "................", "................",
                   "................"], "W fdfbee c f4e8a0 y e8b820 g 6ca040"), "block/dragon_fruit_flower")
    img = noise("stake", ["8a6438", "76522c", "9c764a", "5e4020"], [4, 4, 2, 1])
    for x in (3, 9, 13):
        for y in range(16):
            put(img, x, y, "5a3c1e")
    save(img, "block/dragon_fruit_stake")
    save(rows_img([".......d........", ".......d........", "......dld.......", ".....dlvld......", "....dllvlld.....", "..d.dhlvlhld.d..",
                   "..dddlhvhlldd...", "...dhllvllhd....", "..dlllhvhllld...", ".ddllllvlllldd..", "..dhhllvllhhd...", "..dlllhvhllld...",
                   "...dllhvhlld....", "....dddvddd.....", ".......s........", ".......s........"],
                  "d 3c6428 l 6c9c44 h 8cb45c v b4d080 s 8a9c48"), "block/physalis_leaf")
    lantern = [".......s........", ".......s........", "......lml.......", "....llhmmll.....", "...lhhlmlmmm....", "..lhhmlmlmmmd...",
               "..lhmmlmlmmmd...", "..lhmmlmlmmmd...", "..llmmlmlmmdd...", "...lmmlmlmdd....", "....lmlmlmd.....", ".....lmmmd......",
               "......lmd.......", ".......d........", "................", "................"]
    save(rows_img(lantern, "s 6c7c30 l e4ec9c h f4f8c0 m b0c858 d 80983c"), "block/physalis_lantern_green")
    save(rows_img(lantern, "s 6c7c30 l f8b848 h fce088 m e87c18 d b0500c"), "block/physalis_lantern_ripe")
    save(rows_img(["................"] * 4 + [".......yy.......", "....yyyyyyyy....", "...yyyykkyyyy...", "...yykkookkyy...",
                                              "....yyokkoyy....", "....yyyyyyyy....", "......yyyy......"], "y f8e450 k 5c2c10 o c89018"),
         "block/physalis_flower")
    save(noise("stem", ["7c9440", "6a8034", "90a850"], [4, 3, 2]), "block/physalis_stem")
    save(noise("purple", ["a85c94", "8c447c", "c484b0", "f0d0e4"], [4, 3, 2, 1]), "block/pineapple_flower")


# ---------------------------------------------------------------- saplings (cross models and their item pictures)
def saplings():
    save(rows_img(["................", "..........ll....", ".........llhl...", "..lll....lhhl...", ".lhhll..lhvl....", ".lhvhl..lhvl....",
                   "..lhvhl.hvd.....", "...lhvhlhv......", "....ddvhhv..ll..", "......dvhv.lhl..", ".......shslhvd..", ".......shsvvd...",
                   ".......shs......", "......bshsb.....", ".....bbsssbb....", ".....bbbbbbb...."],
                  "l 5c9a32 h 8cc24a v d2e48c d 3c6a22 s 7a9a3c b 6c4c28"), "block/banana_sucker")
    save(rows_img(["................", ".......g........", "......gg...gg...", "..gg..gl..gld...", "...glg.gl.gl....", "....glgglggd....",
                   "..ggg.glgld.gg..", ".....gglglgggd..", "........r.ld....", ".......rr.......", ".....NNNrNN.....", "....NnnnnnNN....",
                   "...NnnhnnnnnN...", "...NnhhnnnnnN...", "....NnnnnnNN....", ".....NNNNNN....."],
                  "g 6ca838 l 4e8a2c d 305c20 r d0c050 N 5a3a1c n 8a5c30 h ac7c44"), "block/coconut_sapling")
    save(rows_img(["................", "....g.....g.....", "..g.gg...gg.g...", "..ggggg.ggggg...", "...gllgglllg....", ".gggglllllgggg..",
                   "..gllllvlllllg..", "...ggllsllggg...", ".....g.s.g......", "..g....s....g...", "..gggg.s.gggg...", "...gllgsglllg...",
                   "....gglsslgg....", "......gss.......", ".......ss.......", "......bssb......"],
                  "g 356a26 l 4c8c34 v c4d880 s b4c470 b 6c4c28"), "block/papaya_sapling")


# ---------------------------------------------------------------- items
ITEMS = {
    "bananas": (["................", ".........kk.....", "........kkk.....", ".......ysYk.....", "......yYsYYo....", ".....yYosYYYo...",
                 "....yYo.sYyYo...", "...yYo..sY.yYo..", "...yYo.sYo.yYo..", "..yYo..sYo.yYo..", "..yYo.sYo..yYo..", "..yYo.sYo.yYo...",
                 "...ko..Yo.yko...", "......sko.......", "................", "................"],
                "y fce468 Y f0cc28 o c89818 s a8780c k 5a3c10"),
    "coconut": (["................", "................", "......DDDD......", "....DDmmmmDD....", "...DmlhhmmmmD...", "..DmlhhlmmfmmD..",
                 "..DlhlmfmmmmmD..", ".DmlhmmmmfmmfdD.", ".DmmlmfmmmmmmdD.", ".DmfmmmmmmfmddD.", ".DmmmmfkmmmmddD.", "..DmmkmmmkmddD..",
                 "..DmmfmmmmdddD..", "...DddmkddddD...", "....DDddddDD....", "......DDDD......"],
                "D 3c240e m 8a5c30 l ac7c44 h c89c60 f 6c441c k 2c1808 d 5a3818"),
    "papaya": (["................", "..........ss....", ".........gsg....", "........gGGgo...", ".......GYYGOo...", "......yYYYOOo...",
                "......yYYYYOOo..", ".....yYYppppOo..", "....yYYpPPPPpO..", "...yYYpPkPkPpOo.", "...yYpPPPkPPPpo.", "...yYpPkPPPkpOo.",
                "...yYppPPkPppOo.", "....yYYpppppOo..", ".....ooOOOOoo...", "................"],
               "s 6c7c28 g 5c8c2c G 80ac40 y fcc038 Y f8ac28 O e88818 o a85408 p fc7c30 P f45c28 k 20140c"),
    "kiwi": (["................", "................", "....kkkk........", "..kkbbbbkk......", ".kbhbbbbbbk.....", ".kbbbbhbbbk.....",
              ".kbbhbbbbdk.....", ".kdbbbbbkkkkkk..", "..kdbbdkWggGGWk.", "...kkkkWgGwwGgWk", "......kgGwwwwGgk", "......kgwkwwkwgk",
              "......kgGwwwwGgk", "......kWgGkkGgWk", ".......kWggggWk.", "........kkkkkk.."],
             "k 4c2c14 b 94682c h b88c4c d 6c4418 W c8d860 g 8cb830 G a8d040 w f4f4d0"),
    "passion_fruit": (["................", ".........ss.....", "........s.......", "....DDDsDDD.....", "..DDpphpppDD....", "..DphhppppdD....",
                       ".DphppppppddD...", ".Dphppfppppdd...", ".DpppppppDDDDD..", ".DppfpppDwyyywD.", ".DdppppDwyOkOyD.", "..DdppdDwyyOyyD.",
                       "..DDddDDwkOyOkD.", "....DDD.DwyyywD.", ".........DDDDD..", "................"],
                      "D 2c0c34 s 6c8c34 p 6c2c7c h a468b4 d 481858 f b48cc0 w f4e4d8 y f8b820 O f09010 k 241808"),
    "pineapple": (["......g.g.......", ".....gGgg.g.....", "...g.gGGgGg.....", "....ggGGGg......", ".....ggGg.......", "....ooYyoo......",
                   "...oYyoyYoo.....", "...oyoYyoyOo....", "...oYyoyYoOo....", "...oyoYyoyOo....", "...oYyoyYoOo....", "...oyoYyoyOo....",
                   "...oOyoyOoOo....", "....oOoOoOo.....", ".....ooooo......", "................"],
                  "g 3c6c28 G 6ca440 o 7c4808 Y fcd848 y e8a820 O b87810"),
    "dragon_fruit": (["................", ".......g........", "......gG...g....", "...g..gPpp.Gg...", "...GgPPhPPpGg...", "....PhhPPPPp....",
                      ".gg.PhPPPgPpd...", "..GgPPPgPGPPd.g.", "...PPgPGPPPPpGg.", "...PPGPPPPgPpg..", "...pPPPPPPGPd...", "....pPPgPPPpd...",
                      ".....pPGPPpd....", "......ppppd.....", ".......dd.......", "................"],
                     "g 4a7c28 G 90c05c P e0307c p b8185c h f878a8 d 780838"),
    "physalis": (["................", "........s.......", ".......s........", ".....llslmm.....", "...llhhlmlmmm...", "..lhhmlmlmmmmd..",
                  "..lhmmlmllmmmd..", "..lhmmlmlmlmmd..", "..lmmmloollmdd..", "...lmloOOolmd...", "...lmoOhhOOdd...", "....loOhOOod....",
                  ".....ooOOod.....", "......dood......", ".......d........", "................"],
                 "s 6c7c30 l f4c468 h fcecb0 m e8a040 d b06818 o d87008 O fca018"),
    "kiwi_vine": (["................", "..lll.......ll..", ".lhhml....llhml.", ".lhvmmd..lhvmmd.", ".lmvmmd...mvmd..", "..mmdd..s..d....",
                   "...d.s.s........", ".....ss.ll......", "......slhhml....", "......slhvmmd...", ".....s..mvmd....", ".....s...md.....",
                   "....sc..........", "...scc..........", "...cc...........", "................"],
                  "l 7ca048 h a4c468 v b4bc80 m 5c8434 d 3c6024 s 8a5c38 c 6c4428"),
    "passion_fruit_vine": (["................", ".......h........", "......hlm...t...", ".....hlvmm...t..", ".....l.v.m...t..", ".....d.s.d..t...",
                            "..h....s...tt...", ".hlm...s..t.....", "hlvmm..s.t......", "l.v.m.ssst......", "d.s.d.s.........", "..ssss..........",
                            ".....s..........", ".....c..........", "....cc..........", "................"],
                           "l 4cac3c h 7cd058 v c4e890 m 348c30 d 206424 s 6c8c34 c 6c5c34 t 8cbc4c"),
    "pineapple_top": (["................", ".......g........", "...g...G...g....", "...gg..Gg.gg....", "....Gg.Gg.G.....", ".g..Gg.Gg.Gg.g..",
                       ".gg..G.GGGg.gg..", "..gGgGgGGgGGg...", "....gGGGGGGg....", ".....gGGGGg.....", "......GGGg......", "......oYyo......",
                       ".....oYyoyo.....", "......oooo......", "................", "................"],
                      "g 4c7440 G 7ca464 o 7c4808 Y fcd848 y e8a820"),
    "dragon_fruit_cutting": (["................", ".........ss.....", "........sGGs....", ".......wsGgGs...", "........sGgGs...", ".......sGgGs....",
                              "......sGgGsw....", ".....wsGgGs.....", "......sGgGs.....", ".....sGgGs......", "....sGgGsw......", "....sGgGs.......",
                              "....sGGs........", ".....bb.........", "................", "................"],
                             "s 2c5c24 G 5c9c48 g 8cc070 w e8dca8 b a89060"),
    "physalis_plant": (["................", "......ll........", ".....lhhl..ll...", ".....lhvl.lhl...", "......lv.lvl....", "...ll..s.s......",
                        "..lhhl.sss..oo..", "..lhvl..s..oOOo.", "...lvsssss.oOOo.", "........s.s.oo..", ".....oo.ss......", "....oOOos.......",
                        "....oOOos.......", ".....oobsb......", "......bbbb......", "................"],
                       "l 5c8c3c h 8cb45c v b4d080 s 6c8434 o d87008 O fca018 b 6c4c28"),
}


def items():
    for name, (rows, pal) in ITEMS.items():
        save(rows_img(rows, pal), f"item/{name}")


if __name__ == "__main__":
    stems(); leaves(); fruit_skins(); vines(); ground_plants(); saplings(); items()
    print("tropics textures ok")
