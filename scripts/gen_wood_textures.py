# Textures for the mod's own tree species (aspen, alder, beech, linden, willow, ash, hazel, pine, yew): logs, stripped logs, planks,
# leaves (pre-coloured, no biome tint), saplings, doors and trapdoors.
# Planks and ring ends reuse vanilla's shared plank/ring layout recoloured (vanilla does the same per wood);
# bark, leaves, saplings, doors and trapdoors are drawn per species. Also Beechnuts, Roasted Beechnuts and Pine Resin.
# usage: python gen_wood_textures.py <vanilla block texture dir> [preview png]
import math, os, random, sys
from PIL import Image
import fruit_leaves

src = sys.argv[1]
prev = sys.argv[2] if len(sys.argv) > 2 else None
out = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src/main/resources/assets/mechanical/textures")

def van(name): return Image.open(f"{src}/{name}.png").convert("RGBA").crop((0, 0, 16, 16))
def shade(c, f): return tuple(max(0, min(255, int(round(v * f)))) for v in c[:3])
def mix(a, b, t): return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3))
def ramp_at(ramp, t):
    """t in [0, len-1], linear between ramp colours"""
    t = max(0.0, min(len(ramp) - 1.0, t)); i = min(int(t), len(ramp) - 2)
    return mix(ramp[i], ramp[i + 1], t - i)

def noise(seed, px, py=None):
    """tileable 16x16 value noise with px x py random lattice, smooth-interpolated, 0..1"""
    py = py or px
    r = random.Random(seed); g = [[r.random() for _ in range(px)] for _ in range(py)]
    def sm(t): return t * t * (3 - 2 * t)
    res = [[0.0] * 16 for _ in range(16)]
    for y in range(16):
        for x in range(16):
            fx, fy = x * px / 16, y * py / 16
            x0, y0 = int(fx), int(fy); tx, ty = sm(fx - x0), sm(fy - y0)
            a = g[y0 % py][x0 % px]; b = g[y0 % py][(x0 + 1) % px]
            c = g[(y0 + 1) % py][x0 % px]; d = g[(y0 + 1) % py][(x0 + 1) % px]
            res[y][x] = (a * (1 - tx) + b * tx) * (1 - ty) + (c * (1 - tx) + d * tx) * ty
    return res

def new(): return Image.new("RGBA", (16, 16), (0, 0, 0, 0))
def put(img, x, y, c): img.putpixel((x % 16, y % 16), tuple(c[:3]) + (255,))

def stamp(img, sprite, x0, y0, cols, wrap=True):
    for j, row in enumerate(sprite):
        for i, ch in enumerate(row):
            if ch == "." or ch == " ": continue
            x, y = x0 + i, y0 + j
            if not wrap and not (0 <= x < img.width and 0 <= y < img.height): continue
            img.putpixel((x % img.width, y % img.height), cols[ch][:3] + (255,))

# ------------------------------------------------------------------ species palettes
# planks: 7 tones dark -> light, slotted into vanilla's plank layout
SPECIES = {
    "aspen": dict(
        wood=[(158, 148, 120), (172, 162, 133), (186, 176, 146), (198, 189, 158), (210, 202, 171), (220, 213, 183), (230, 224, 196)],
        stripped_base="stripped_birch_log", stripped_range=(1.6, 6.3),
        leaf=dict(D=(66, 98, 26), S=(92, 130, 32), M=(122, 162, 42), L=(156, 190, 58), H=(194, 218, 96)),
        bark=[(112, 122, 104), (148, 158, 136), (172, 182, 160), (192, 200, 180), (208, 214, 196), (224, 228, 212)],
        metal=((58, 60, 58), (150, 154, 150))),
    "alder": dict(
        wood=[(132, 74, 42), (150, 87, 50), (165, 99, 57), (178, 111, 65), (191, 123, 73), (202, 134, 82), (212, 146, 93)],
        stripped_base="stripped_acacia_log", stripped_range=(1.2, 6.2),
        leaf=dict(D=(20, 50, 22), S=(30, 66, 28), M=(42, 86, 36), L=(58, 108, 46), H=(82, 132, 60),
                  x=(62, 40, 26), y=(98, 66, 40)),
        bark=[(36, 31, 28), (52, 45, 40), (67, 59, 52), (82, 73, 64), (98, 88, 77), (114, 104, 91)],
        metal=((44, 44, 46), (128, 128, 132))),
    "beech": dict(
        wood=[(152, 112, 92), (167, 126, 104), (181, 140, 115), (193, 152, 125), (204, 164, 135), (214, 175, 145), (223, 187, 157)],
        stripped_base="stripped_cherry_log", stripped_range=(1.4, 6.2),
        leaf=dict(D=(34, 88, 24), S=(50, 116, 32), M=(70, 146, 42), L=(98, 174, 56), H=(160, 216, 108)),
        bark=[(100, 103, 101), (124, 127, 124), (143, 146, 142), (159, 162, 157), (174, 176, 170), (189, 190, 185)],
        metal=((150, 110, 40), (214, 174, 76))),
    "linden": dict(
        wood=[(194, 178, 128), (205, 190, 140), (216, 202, 152), (225, 212, 163), (233, 222, 174), (240, 231, 185), (247, 240, 198)],
        stripped_base="stripped_pale_oak_log", stripped_range=(1.8, 6.4),
        leaf=dict(D=(34, 72, 30), S=(48, 94, 38), M=(66, 118, 48), L=(88, 142, 60), H=(118, 166, 76),
                  f=(232, 220, 132), F=(194, 180, 92)),
        bark=[(70, 64, 56), (90, 83, 73), (108, 100, 88), (124, 116, 102), (140, 131, 116), (157, 148, 131)],
        metal=((50, 50, 52), (140, 140, 144))),
}

# ------------------------------------------------------------------ bark (log side)
# Rough barks take a vanilla bark's structure and repaint it with the species ramp by brightness rank, so they sit
# next to vanilla logs without hand-stamped patterns repeating in a grid. Smooth barks get soft noise plus a few
# lenticels/scars scattered at random (never on a grid).
def lum(c): return 0.299 * c[0] + 0.587 * c[1] + 0.114 * c[2]
def desat(c, s):
    g = lum(c); return tuple(max(0, min(255, int(round(g + (v - g) * s)))) for v in c[:3])

def remap(pattern, ramp, lo, hi, sat=1.0):
    """pattern's k-th darkest opaque pixel -> ramp at quantile lo..hi (transparent pixels stay transparent)"""
    px = sorted(((i, c) for i, c in enumerate(pattern.get_flattened_data()) if c[3] > 0), key=lambda t: lum(t[1]))
    img = new(); n = len(px)
    for k, (i, _) in enumerate(px):
        put(img, i % 16, i // 16, desat(ramp_at(ramp, (lo + (hi - lo) * k / max(1, n - 1)) * (len(ramp) - 1)), sat))
    return img

def scatter(img, seed, n, cols, shapes, min_d, opaque_only=False):
    """n marks at random spots at least min_d apart (measured across the tile seam)"""
    r = random.Random(seed); pts = []
    def d2(a, b): return min((a[0] - b[0]) % 16, (b[0] - a[0]) % 16) ** 2 + min((a[1] - b[1]) % 16, (b[1] - a[1]) % 16) ** 2
    for _ in range(2000):
        if len(pts) == n: break
        q = (r.randrange(16), r.randrange(16))
        if all(d2(q, o) >= min_d * min_d for o in pts): pts.append(q)
    for x, y in pts:
        for dx, dy, k in r.choice(shapes):
            if not opaque_only or img.getpixel(((x + dx) % 16, (y + dy) % 16))[3]: put(img, x + dx, y + dy, cols[k])
    return img

def smooth_bark(seed, b, lo, hi):
    n1, n2 = noise(seed, 4), noise(seed + "f", 8); r = random.Random(seed); img = new()
    for y in range(16):
        for x in range(16):
            v = 0.7 * n1[y][x] + 0.18 * n2[y][x] + 0.12 * r.random()
            put(img, x, y, ramp_at(b, (lo + (hi - lo) * v) * (len(b) - 1)))
    return img

def bark_aspen(p):
    b = p["bark"]; img = smooth_bark("aspen", b, 0.45, 0.95)
    dark, mid = (40, 42, 38), (92, 96, 86)
    scatter(img, "aspen_l", 5, {1: dark, 2: mid}, [[(0, 0, 1), (1, 0, 1), (-1, 0, 2), (2, 0, 2), (0, 1, 2)],
            [(0, 0, 1), (1, 0, 2)], [(0, 0, 1), (1, 0, 1), (0, -1, 2), (1, 1, 2)]], 6)
    # a few big dark diamond lenticels, aspen's signature
    return scatter(img, "aspen_d", 3, {1: dark, 2: (70, 72, 66)},
                   [[(0, 0, 1), (1, 0, 1), (-1, 0, 2), (2, 0, 2), (0, 1, 2), (1, 1, 2), (0, -1, 2), (1, -1, 2)]], 7)

def bark_beech(p):
    b = p["bark"]; img = smooth_bark("beech", b, 0.3, 0.85)
    return scatter(img, "beech_l", 4, {1: shade(b[0], 1.1), 2: b[1]},
                   [[(0, 0, 1), (1, 0, 1), (2, 0, 2)], [(-1, 0, 2), (0, 0, 1), (1, 0, 2)]], 6)

# species: (vanilla bark to borrow, ramp quantile lo, hi, saturation)
ROUGH = {"alder": ("dark_oak_log", 0.05, 0.9, 0.85), "linden": ("oak_log", 0.05, 0.95, 0.9),
         "willow": ("dark_oak_log", 0.05, 0.95, 0.85), "ash": ("spruce_log", 0.15, 0.95, 0.8),
         "hazel": ("oak_log", 0.1, 0.95, 0.8), "pine": ("dark_oak_log", 0.05, 0.95, 0.7),
         "yew": ("spruce_log", 0.0, 0.9, 0.7)}
BARK = {"aspen": bark_aspen, "beech": bark_beech}
BARK.update({k: (lambda p, v=v: remap(van(v[0]), p["bark"], v[1], v[2], v[3])) for k, v in ROUGH.items()})


# ------------------------------------------------------------------ planks, ends, stripped
OAK_PLANKS = sorted({c[:3] for c in van("oak_planks").get_flattened_data()}, key=sum)

def recolour_planks(name, base, p):
    img = new(); v = van(base)
    for y in range(16):
        for x in range(16):
            c = v.getpixel((x, y))[:3]
            if c in OAK_PLANKS: put(img, x, y, p["wood"][OAK_PLANKS.index(c)])
            else: put(img, x, y, rim(name, x, y))
    return img

def flecks(img, p, seed, n):
    r = random.Random(seed)
    for _ in range(n):
        x, y = r.randrange(16), r.randrange(16)
        put(img, x, y, shade(img.getpixel((x, y)), 0.86))

def stripped_side(p):
    v = van(p["stripped_base"]).transpose(Image.FLIP_LEFT_RIGHT)
    ls = [sum(v.getpixel((x, y))[:3]) for y in range(16) for x in range(16)]
    lo, hi = min(ls), max(ls); a, b = p["stripped_range"]
    img = new()
    for y in range(16):
        for x in range(16):
            t = (sum(v.getpixel((x, y))[:3]) - lo) / (hi - lo)
            put(img, x, y, ramp_at(p["wood"], a + t * (b - a)))
    return img

# ------------------------------------------------------------------ leaves
LEAF_SPRITES = {
    "aspen": [[".LL.", "LHMS", "LMMS", ".SS."], ["LH.", "MMS", ".S."], [".L.", "LMS", ".S."]],
    "alder": [[".L.L.", "LHMMS", "LMMMS", ".MMS.", "..S.."], [".LM.", "LHMS", "MMMS", ".SS."]],
    "beech": [[".L.", "LHM", "LHM", "MMS", ".S."], [".LLM.", "LHHMS", ".MSS."], [".L.", "LHM", "MMS", ".S."]],
    "linden": [["LL.LM", "LHMMS", "LMMMS", ".MMS.", "..S.."], [".LM.", "LHMS", "MMMS", ".SS."]],
}

# vanilla's per-pixel leaf noise in the species greens, ~45% of the holes filled with the darkest tone for a denser
# crown; berries/flowers/catkins scattered sparsely at random spots
LEAF_BASE = {"beech": "birch_leaves", "willow": "birch_leaves", "pine": "spruce_leaves", "yew": "spruce_leaves"}
LEAF_ACCENTS = {  # (count, shapes using the species' leaf colour keys, min distance)
    "alder": (3, [[(0, 0, "y")], [(0, 0, "x"), (0, 1, "x")]], 7),                  # last year's cones
    "linden": (3, [[(0, 0, "f"), (1, 0, "F")], [(0, 0, "f"), (0, 1, "F")]], 7),    # pale flowers
    "hazel": (3, [[(0, 0, "C"), (0, 1, "c")]], 7),                                 # hanging catkins
    "yew": (4, [[(0, 0, "r"), (1, 0, "R")], [(0, 0, "r"), (0, 1, "R")]], 6),       # red arils
}

def leaves(name, p):
    c = p["leaf"]
    img = remap(van(LEAF_BASE.get(name, "oak_leaves")), [c[k] for k in "DSMLH"], 0.0, 1.0)
    # keep vanilla's holes: filling them made our trees look solid next to vanilla ones
    if name in LEAF_ACCENTS:
        n, shapes, d = LEAF_ACCENTS[name]
        scatter(img, name + "acc", n, c, shapes, d, opaque_only=True)
    return img


# ------------------------------------------------------------------ saplings: twigs + leaf sprites placed by hand
def line(img, x0, y0, x1, y1, col):
    n = max(abs(x1 - x0), abs(y1 - y0)) or 1
    for i in range(n + 1):
        put(img, round(x0 + (x1 - x0) * i / n), round(y0 + (y1 - y0) * i / n), col)

SAPLINGS = {
    # (twigs [(x0,y0,x1,y1,tone)], leaves [(sprite idx, x, y)], trunk top y, base 2px from y)
    "aspen": ([(7, 9, 4, 6, 2), (7, 7, 10, 4, 2), (7, 11, 10, 9, 2)],
              [(2, 6, 0), (0, 5, 2), (1, 2, 5), (0, 9, 2), (1, 9, 7), (2, 3, 7), (1, 6, 10)], 2, 12),
    "alder": ([(7, 10, 3, 7, 1), (8, 8, 12, 5, 1), (7, 6, 5, 3, 1)],
              [(0, 5, 0), (1, 0, 4), (0, 10, 2), (1, 2, 8), (1, 10, 7), (0, 6, 4)], 3, 11),
    "beech": ([(7, 10, 3, 8, 2), (8, 8, 12, 6, 2), (7, 6, 4, 3, 2), (7, 12, 10, 10, 2)],
              [(1, 5, 0), (0, 1, 2), (1, 0, 7), (0, 11, 3), (1, 10, 6), (2, 7, 3), (2, 3, 9), (2, 9, 8), (1, 2, 11)], 2, 12),
    "linden": ([(7, 10, 3, 7, 1), (8, 9, 12, 7, 1), (7, 6, 10, 3, 1)],
               [(0, 5, 0), (0, 0, 3), (0, 10, 2), (1, 1, 7), (0, 10, 7), (1, 6, 4)], 3, 11),
}

def sapling(name, p):
    img = new(); b = p["bark"]; c = p["leaf"]
    twigs, lv, top, base = SAPLINGS[name]
    for x0, y0, x1, y1, t in twigs: line(img, x0, y0, x1, y1, b[t])
    for y in range(top, 16):
        put(img, 7, y, b[4] if name == "aspen" else b[3])
        if y >= base: put(img, 8, y, b[2] if name == "aspen" else b[1])
    if name == "aspen":
        for y in (6, 10, 13): put(img, 7, y, (60, 60, 52))     # dark lenticels on the white stem
    sp = LEAF_SPRITES[name]
    for i, x, y in lv: stamp(img, sp[i], x, y, c, wrap=False)
    if name == "alder": stamp(img, ["y", "x", "x"], 12, 10, c, wrap=False); stamp(img, ["y", "x"], 3, 12, c, wrap=False)
    return img

# ------------------------------------------------------------------ doors and trapdoors
# 0-6 wood tones, p/q vertical/horizontal plank grain, l lighter horizontal grain (raised panels),
# d darker grain, '.' hole (rim auto-shaded: top/left edge dark, bottom/right light), k/K handle metal
DOORS = {
    "aspen": ([
        "2222222222222222", "2555555555555532", "25pppppppppppp32", "25pppppppppppp32",
        "25ppppp..ppppp32", "25pppp....pppp32", "25ppp......ppp32", "25pp........pp32",
        "25pp........pp32", "25ppp......ppp32", "25pppp....pppp32", "25ppppp..ppppp32",
        "25pppppppppppp32", "25pppppppppppp32", "2544444444444432", "2533333333333332"], [
        "25pppppppppppkK2", "25pppppppppppk32", "25ppppppppp15332", "25pppppppp153p32",
        "25ppppppp153pp32", "25pppppp153ppp32", "25ppppp153pppp32", "25pppp153ppppp32",
        "25ppp153pppppp32", "25pp153ppppppp32", "25p153pppppppp32", "25153ppppppppp32",
        "2553pppppppppp32", "25pppppppppppp32", "2544444444444432", "2222222222222222"]),
    "alder": ([
        "2222222222222222", "2555555555555532", "25pppppppppppp32", "25pppppppppppp32",
        "25pppp.43.pppp32", "25ppp..43..ppp32", "25pp...43...pp32", "25pp44444444pp32",
        "25pp33343333pp32", "25pp...43...pp32", "25ppp..43..ppp32", "25pppp.43.pppp32",
        "25pppppppppppp32", "25pppppppppppp32", "2544444444444432", "2533333333333332"], [
        "25pppppppppppkK2", "25p5553pp5553k32", "25p5ll2pp5ll2p32", "25p5ll2pp5ll2p32",
        "25p5ll2pp5ll2p32", "25p5ll2pp5ll2p32", "25p5ll2pp5ll2p32", "25p5ll2pp5ll2p32",
        "25p5ll2pp5ll2p32", "25p5ll2pp5ll2p32", "25p5ll2pp5ll2p32", "25p5ll2pp5ll2p32",
        "25p3222pp3222p32", "25pppppppppppp32", "2544444444444432", "2222222222222222"]),
    "beech": ([
        "2222222222222222", "2555555555555532", "25pppppppppppp32", "25pppp....pppp32",
        "25pppp....pppp32", "25pppp....pppp32", "25pppp4444pppp32", "25pppp....pppp32",
        "25pppp....pppp32", "25pppp4444pppp32", "25pppp....pppp32", "25pppp....pppp32",
        "25pppppppppppp32", "25pppppppppppp32", "2544444444444432", "2533333333333332"], [
        "25pppppppppppkK2", "25p5555555553k32", "25p5hhhhhhhh2p32", "25p5hhhhhhhh2p32",
        "25p3222222222p32", "25pppppppppppp32", "25p5555555553p32", "25p5hhhhhhhh2p32",
        "25p5hhhhhhhh2p32", "25p3222222222p32", "25pppppppppppp32", "25p5555555553p32",
        "25p5hhhhhhhh2p32", "25p3222222222p32", "25pppppppppppp32", "2222222222222222"]),
    "linden": ([
        "2222222222222222", "2555555555555532", "25pppppppppppp32", "25pppppppppppp32",
        "25ppp..pp..ppp32", "25pp........pp32", "25pp........pp32", "25pp........pp32",
        "25ppp......ppp32", "25pppp....pppp32", "25ppppp..ppppp32", "25pppppppppppp32",
        "25pppppppppppp32", "25pppppppppppp32", "2544444444444432", "2533333333333332"], [
        "25pppppppppppkK2", "25p5555555553k32", "25p5hhhhhhhh2p32", "25p5hcchhcch2p32",
        "25p5chhcchhc2p32", "25p5chhhhhhc2p32", "25p5hchhhhch2p32", "25p5hhchhchh2p32",
        "25p5hhhcchhh2p32", "25p5hhhhhhhh2p32", "25p5hhhhhhhh2p32", "25p5hhhhhhhh2p32",
        "25p3222222222p32", "25pppppppppppp32", "2544444444444432", "2222222222222222"]),
}

TRAPDOORS = {  # inner 12x12, framed automatically
    "aspen": ["pppppppppppp", "pppppppppppp", "ppppp..ppppp", "pppp....pppp", "ppp......ppp", "pp........pp",
              "pp........pp", "ppp......ppp", "pppp....pppp", "ppppp..ppppp", "pppppppppppp", "pppppppppppp"],
    "alder": ["qqqqqqqqqqqq", "qqqq.43.qqqq", "qqq..43..qqq", "qq...43...qq", "qq...43...qq", "qq44444444qq",
              "qq33343333qq", "qq...43...qq", "qq...43...qq", "qqq..43..qqq", "qqqq.43.qqqq", "qqqqqqqqqqqq"],
    "beech": ["pppppppppppp", "pppppppppppp", "pp..p..p..pp", "pp..p..p..pp", "pppppppppppp", "pp..p..p..pp",
              "pp..p..p..pp", "pppppppppppp", "pp..p..p..pp", "pp..p..p..pp", "pppppppppppp", "pppppppppppp"],
    "linden": ["pppppppppppp", "pppppppppppp", "ppp..pp..ppp", "pp........pp", "pp........pp", "pp........pp",
               "ppp......ppp", "pppp....pppp", "ppppp..ppppp", "pppppppppppp", "pppppppppppp", "pppppppppppp"],
}

ITEM_DOORS = {  # 10x14, placed at (3, 2) like vanilla
    "aspen": ["5555555552", "54pppppp32", "54pp..pp32", "54p....p32", "54p....p32", "54pp..pp32", "54pppppp32",
              "544444kK32", "54ppp15332", "54pp153p32", "54p153pp32", "54153ppp32", "5453pppp32", "3222222222"],
    "alder": ["5555555552", "54pppppp32", "54p.43.p32", "54p4444p32", "54p.43.p32", "54pppppp32", "5444444432",
              "54pppppk32", "5455355332", "545l25l232", "545l25l232", "545l25l232", "5432232232", "3222222222"],
    "beech": ["5555555552", "54pppppp32", "54pp..pp32", "54pp44pp32", "54pp..pp32", "54pp44pp32", "54pp..pp32",
              "544444kK32", "5455555332", "545hhhh232", "5432222232", "5455555332", "5432222232", "3222222222"],
    "linden": ["5555555552", "54pppppp32", "54p.pp.p32", "54......32", "54p....p32", "54pp..pp32", "54pppppp32",
               "544444kK32", "5455555332", "545hhhh232", "545hcch232", "545hhhh232", "5432222232", "3222222222"],
}

def paint(rows, p, planks, x0=0, y0=0, img=None):
    """paint an ASCII design; grain chars sample the species planks (rotated for vertical boards)"""
    h, w = len(rows), len(rows[0])
    img = img or Image.new("RGBA", (w, h), (0, 0, 0, 0))
    vert = planks.rotate(90)
    wd = p["wood"]; m0, m1 = p["metal"]
    wood = [shade(wd[0], 0.7), shade(wd[0], 0.84), wd[0], wd[2], wd[3], wd[5], wd[6]]  # frame tones, darker than planks
    for y, row in enumerate(rows):
        assert len(row) == w, (row, len(row))
        for x, ch in enumerate(row):
            X, Y = x0 + x, y0 + y
            if ch == ".": continue
            if ch in "0123456": c = wood[int(ch)]
            # grain is pulled halfway to a flat tone so frames and holes read clearly, like vanilla doors
            elif ch == "p": c = mix(vert.getpixel((X % 16, Y % 16)), wd[3], 0.5)
            elif ch == "q": c = mix(planks.getpixel((X % 16, Y % 16)), wd[3], 0.5)
            elif ch == "l": c = mix(vert.getpixel(((X + 5) % 16, Y % 16)), wd[5], 0.55)
            elif ch == "h": c = mix(planks.getpixel((X % 16, (Y + 5) % 16)), wd[5], 0.55)
            elif ch == "d": c = shade(mix(vert.getpixel((X % 16, Y % 16)), wd[3], 0.5), 0.8)
            elif ch == "c": c = shade(planks.getpixel((X % 16, Y % 16)), 0.72)
            elif ch == "k": c = m0
            elif ch == "K": c = m1
            else: raise ValueError(ch)
            # rim around holes
            if ch in "pqlhd":
                def hole(dx, dy):
                    i, j = x + dx, y + dy
                    return 0 <= j < h and 0 <= i < w and rows[j][i] == "."
                if hole(0, 1) or hole(1, 0): c = wood[1]
                elif hole(0, -1) or hole(-1, 0): c = wood[5]
                elif hole(1, 1): c = wood[2]
            img.putpixel((X, Y), tuple(c[:3]) + (255,))
    return img

def trapdoor(name, p, planks):
    inner = TRAPDOORS[name]
    rows = ["5" * 15 + "2", "5" + "4" * 13 + "32"]
    rows += ["54" + r + "32" for r in inner]
    rows += ["5" + "3" * 14 + "2", "3" + "2" * 15]
    return paint(rows, p, planks)

def item_door(name, p, planks):
    img = new()
    return paint(ITEM_DOORS[name], p, planks, 3, 2, img)

# ------------------------------------------------------------------ willow, ash, hazel, pine, yew (gen_trees.py)
SPECIES.update({
    "willow": dict(   # pale creamy wood, grey furrowed bark, narrow light silvery-green leaves
        wood=[(170, 156, 120), (183, 169, 132), (195, 181, 144), (206, 193, 156), (216, 204, 168), (225, 214, 180), (234, 224, 192)],
        stripped_base="stripped_birch_log", stripped_range=(1.4, 6.2),
        leaf=dict(D=(62, 92, 40), S=(88, 122, 52), M=(118, 152, 68), L=(152, 182, 92), H=(196, 216, 144)),
        bark=[(48, 48, 44), (70, 70, 64), (92, 91, 84), (112, 111, 102), (132, 130, 120), (152, 150, 140)],
        metal=((54, 54, 54), (146, 146, 146))),
    "ash": dict(      # very pale, almost white strong wood, light grey diamond-ridged bark, mid-green leaflets
        wood=[(196, 186, 160), (207, 198, 173), (217, 209, 185), (226, 219, 196), (234, 228, 206), (241, 236, 216), (248, 244, 227)],
        stripped_base="stripped_birch_log", stripped_range=(1.8, 6.5),
        leaf=dict(D=(36, 76, 28), S=(52, 100, 36), M=(72, 128, 46), L=(98, 154, 60), H=(140, 186, 88)),
        bark=[(84, 86, 82), (108, 110, 105), (130, 132, 126), (150, 152, 145), (168, 170, 162), (186, 188, 180)],
        metal=((40, 40, 42), (120, 120, 124))),
    "hazel": dict(    # pinkish-pale wood, smooth glossy copper-brown bark with pale lenticels, round leaves and catkins
        wood=[(170, 128, 106), (183, 141, 118), (195, 153, 129), (205, 164, 139), (214, 175, 150), (222, 186, 161), (230, 197, 173)],
        stripped_base="stripped_cherry_log", stripped_range=(1.6, 6.3),
        leaf=dict(D=(40, 80, 26), S=(56, 106, 34), M=(78, 134, 44), L=(106, 160, 58), H=(146, 192, 86),
                  c=(214, 196, 98), C=(160, 138, 62)),
        bark=[(56, 40, 32), (78, 56, 42), (100, 72, 52), (122, 88, 62), (142, 104, 74), (164, 124, 92)],
        metal=((48, 48, 50), (136, 136, 140))),
    "pine": dict(     # yellowish resinous wood, orange flaky bark plates, blue-green needles
        wood=[(166, 120, 70), (180, 133, 80), (193, 146, 90), (204, 158, 100), (214, 170, 110), (223, 181, 121), (231, 192, 132)],
        stripped_base="stripped_spruce_log", stripped_range=(1.6, 6.4),
        leaf=dict(D=(24, 52, 40), S=(34, 70, 52), M=(48, 92, 66), L=(68, 116, 84), H=(104, 148, 112)),
        bark=[(58, 38, 30), (90, 56, 38), (136, 76, 44), (170, 98, 54), (196, 122, 68), (220, 150, 90)],
        metal=((44, 44, 46), (128, 128, 132))),
    "yew": dict(      # red-orange heartwood, reddish peeling bark, very dark flat needles with red arils
        wood=[(132, 54, 32), (150, 66, 38), (166, 78, 44), (180, 90, 52), (193, 102, 60), (205, 115, 70), (216, 128, 82)],
        stripped_base="stripped_acacia_log", stripped_range=(1.2, 6.2),
        leaf=dict(D=(12, 34, 20), S=(18, 46, 26), M=(26, 60, 34), L=(38, 78, 44), H=(58, 100, 60),
                  r=(204, 44, 40), R=(140, 22, 26)),
        bark=[(44, 24, 24), (68, 36, 32), (94, 50, 40), (120, 64, 48), (150, 84, 60), (184, 106, 74)],
        metal=((150, 110, 40), (214, 174, 76))),
})

LEAF_SPRITES.update({
    "willow": [["L.", "LH", "MM", ".S"], [".L", "LM", "MS", "S."], ["L", "M", "M", "S"]],   # narrow, drooping
    "ash": [["L.L", "MLM", ".S."], ["LL.", ".MS"], [".L", "LM", "MS"]],                   # paired leaflets
    "hazel": [[".LL.", "LHMM", "LMMS", ".MS."], ["LL.", "LMS", ".S."]],                    # round, toothed
    "pine": [["L.L", ".M.", "S.S"], ["L.L.L", ".MMM.", "..S.."], ["L..", ".M.", "..S"]],   # needle tufts
    "yew": [["L.L", "MMM", "S.S"], [".L.", "LMS", ".S."], ["LMS"]],                       # flat needles along twigs
})

SAPLINGS.update({
    "willow": ([(7, 9, 4, 7, 2), (8, 7, 11, 5, 2)],
               [(2, 3, 5), (0, 2, 7), (1, 10, 4), (2, 12, 6), (0, 6, 1), (1, 8, 1), (2, 4, 10), (1, 10, 9)], 2, 12),
    "ash": ([(7, 9, 4, 6, 3), (8, 7, 11, 4, 3)],
            [(0, 2, 3), (0, 10, 1), (1, 5, 0), (2, 3, 7), (2, 11, 6), (1, 8, 3)], 1, 12),
    "hazel": ([(7, 12, 4, 6, 2), (8, 12, 11, 5, 2), (7, 9, 6, 3, 2)],
              [(0, 2, 3), (0, 9, 2), (1, 4, 0), (1, 11, 6), (1, 1, 7)], 5, 13),
    "pine": ([(7, 6, 4, 8, 1), (8, 6, 11, 8, 1), (7, 10, 3, 12, 1), (8, 10, 12, 12, 1)],
             [(0, 6, 0), (1, 5, 3), (1, 1, 6), (1, 9, 6), (2, 2, 9), (2, 10, 9), (0, 6, 7)], 1, 12),
    "yew": ([(7, 10, 3, 9, 1), (8, 9, 12, 8, 1), (7, 6, 4, 5, 1), (8, 5, 11, 4, 1)],
            [(0, 2, 7), (0, 10, 6), (0, 3, 3), (0, 9, 2), (1, 6, 0), (2, 5, 9), (2, 1, 5), (2, 11, 4)], 2, 12),
})

def _door(top_inner, bottom_head, bottom_inner):
    """inner 12x12 designs framed like the doors above; bottom_head = the two 11-wide rows beside the handle"""
    top = ["2222222222222222", "2555555555555532"] + ["25" + r + "32" for r in top_inner] + ["2544444444444432", "2533333333333332"]
    bottom = ["25" + bottom_head[0] + "kK2", "25" + bottom_head[1] + "k32"] + ["25" + r + "32" for r in bottom_inner] \
        + ["2544444444444432", "2222222222222222"]
    return top, bottom

def _item_door(top6, bottom5):
    return ["5555555552"] + ["54" + r + "32" for r in top6] + ["544444kK32"] + ["54" + r + "32" for r in bottom5] + ["3222222222"]

P12 = "pppppppppppp"
CROSS = ["pp...44...pp"] * 3 + ["pp44444444pp"] * 2 + ["pp...44...pp"] * 3
ARCH = ["pppp....pppp", "ppp......ppp", "pp........pp", "pp........pp", "pp........pp", "pp44444444pp"]
DOORS.update({
    "willow": _door([P12] + ["pp..pppp..pp"] * 7 + [P12] * 4, ("ppppppppppp", "pppdppppdpp"), ["pppdppppdppp"] * 12),
    "ash": _door([P12] + CROSS + [P12] * 3, ("ppppppppppp", "p553p553p55"), ["p5l2p5l2p5l2"] * 11 + ["p322p322p322"]),
    "hazel": _door([P12] + ["pp..p..p..pp", "pp..p..p..pp", P12] * 3 + [P12] * 2, ("qqqqqqqqqqq", "ccccccccccc"),
                   ["qqqqqqqqqqqq", "qqqqqqqqqqqq", "cccccccccccc"] * 4),
    "pine": _door([P12] + ARCH + [P12] * 5, ("ppppppppppp", "44444444444"),
                  ["pppdppppdppp"] * 4 + ["444444444444", "333333333333"] + ["pppdppppdppp"] * 4 + ["444444444444", "333333333333"]),
    "yew": _door([P12, "ppp..44..ppp", "pp...44...pp", "pp...44...pp", "pp44444444pp", "pp...44...pp", "pp...44...pp", "ppp..44..ppp"] + [P12] * 4,
                 ("ppppppppppp", "p5553pp5553"), ["p5dd2pp5dd2p"] * 11 + ["p3222pp3222p"]),
})
TRAPDOORS.update({
    "willow": [P12] + ["pp..pppp..pp"] * 8 + [P12] * 3,
    "ash": [P12, P12] + ["pp...44...pp"] * 3 + ["pp44444444pp"] * 2 + ["pp...44...pp"] * 3 + [P12, P12],
    "hazel": ["qqqqqqqqqqqq", "qqqqqqqqqqqq", "cccccccccccc"] * 4,
    "pine": [P12] + ARCH[:5] + ["pp44444444pp", "pp........pp", "pp........pp", "ppp......ppp", "pppp....pppp", P12],
    "yew": [P12, "ppp..44..ppp"] + ["pp...44...pp"] * 3 + ["pp44444444pp"] * 2 + ["pp...44...pp"] * 3 + ["ppp..44..ppp", P12],
})
ITEM_DOORS.update({
    "willow": _item_door(["pppppp", "p.pp.p", "p.pp.p", "p.pp.p", "p.pp.p", "pppppp"], ["pdppdp"] * 5),
    "ash": _item_door(["pppppp", "p.44.p", "p4444p", "p.44.p", "p.44.p", "pppppp"], ["5l25l2"] * 4 + ["322322"]),
    "hazel": _item_door(["pppppp", "p.pp.p", "pppppp", "p.pp.p", "pppppp", "pppppp"], ["qqqqqq", "cccccc", "qqqqqq", "cccccc", "qqqqqq"]),
    "pine": _item_door(["pp..pp", "p....p", "p....p", "p4444p", "pppppp", "pppppp"], ["pdppdp", "444444", "pdppdp", "pdppdp", "444444"]),
    "yew": _item_door(["pp44pp", "p.44.p", "444444", "p.44.p", "pp44pp", "pppppp"], ["5d25d2"] * 4 + ["322322"]),
})

# ------------------------------------------------------------------ fruit trees: rowan, bird cherry, wild apple, plum, olive, date palm
# Same set as above plus three fruit-stage leaves (<w>_leaves_blossom/_unripe/_ripe): one sprite per tree, stamped on the
# same spots in every stage with its letters recoloured (flower -> green fruit -> ripe fruit), so the fruit grows where
# the flowers were.
SPECIES.update({
    "rowan": dict(        # pale pinkish-brown wood, smooth silver-grey bark with lenticel dashes, airy pinnate leaves
        wood=[(160, 118, 100), (174, 131, 111), (187, 143, 122), (198, 154, 132), (208, 165, 143), (217, 176, 154), (226, 188, 166)],
        stripped_base="stripped_cherry_log", stripped_range=(1.6, 6.3),
        leaf=dict(D=(30, 66, 24), S=(46, 92, 32), M=(68, 122, 42), L=(98, 152, 58), H=(142, 186, 86)),
        bark=[(66, 66, 64), (96, 96, 92), (122, 121, 116), (144, 143, 137), (165, 164, 157), (186, 185, 178)],
        metal=((46, 46, 48), (132, 132, 136))),
    "bird_cherry": dict(  # light yellowish-brown wood, dark rough bark with pale lenticels, dark elliptic leaves
        wood=[(170, 136, 86), (183, 149, 97), (195, 161, 108), (205, 172, 118), (214, 183, 129), (222, 193, 140), (230, 203, 152)],
        stripped_base="stripped_oak_log", stripped_range=(1.4, 6.3),
        leaf=dict(D=(20, 50, 22), S=(30, 70, 30), M=(44, 92, 40), L=(62, 118, 52), H=(92, 146, 70)),
        bark=[(34, 30, 28), (50, 45, 41), (66, 59, 54), (82, 74, 67), (98, 89, 80), (116, 106, 96)],
        metal=((44, 44, 46), (128, 128, 132))),
    "wild_apple": dict(   # pinkish-tan wood with a darker heart, grey-brown scaly bark, dull oval leaves
        wood=[(146, 100, 80), (162, 114, 92), (177, 128, 103), (190, 141, 114), (201, 153, 125), (211, 165, 137), (220, 177, 149)],
        stripped_base="stripped_cherry_log", stripped_range=(1.2, 6.2),
        leaf=dict(D=(38, 64, 30), S=(54, 84, 38), M=(74, 108, 50), L=(98, 132, 64), H=(132, 160, 88)),
        bark=[(44, 38, 34), (64, 56, 49), (86, 76, 66), (106, 95, 83), (126, 114, 100), (148, 136, 120)],
        metal=((48, 48, 50), (136, 136, 140))),
    "plum": dict(         # warm reddish-brown wood, glossy dark purplish bark with lenticels, small fresh green leaves
        wood=[(128, 62, 44), (144, 74, 52), (158, 86, 60), (171, 97, 68), (183, 108, 77), (194, 120, 87), (205, 132, 98)],
        stripped_base="stripped_acacia_log", stripped_range=(1.3, 6.2),
        leaf=dict(D=(34, 80, 24), S=(50, 106, 32), M=(72, 136, 42), L=(100, 164, 56), H=(144, 198, 86)),
        bark=[(34, 22, 26), (52, 34, 38), (70, 46, 50), (88, 60, 62), (108, 76, 76), (134, 98, 96)],
        metal=((150, 110, 40), (214, 174, 76))),
    "olive": dict(        # cream wood with a dark wavy figure, pale grey gnarled bark, silvery grey-green lance leaves
        wood=[(176, 150, 100), (189, 163, 111), (201, 175, 122), (211, 186, 133), (220, 196, 144), (228, 206, 156), (236, 216, 168)],
        stripped_base="stripped_birch_log", stripped_range=(1.4, 6.4),
        leaf=dict(D=(62, 76, 62), S=(94, 110, 90), M=(136, 150, 128), L=(172, 184, 164), H=(212, 218, 204)),
        bark=[(60, 58, 52), (84, 82, 74), (108, 106, 96), (132, 129, 118), (154, 151, 139), (176, 173, 160)],
        metal=((44, 44, 46), (120, 120, 124))),
    "date_palm": dict(    # light tan fibrous wood, brown trunk of old leaf bases, grey-green fronds
        wood=[(168, 138, 94), (180, 150, 104), (192, 162, 114), (202, 173, 124), (211, 183, 134), (219, 193, 145), (227, 203, 156)],
        stripped_base="stripped_birch_log", stripped_range=(1.4, 6.4),
        leaf=dict(D=(38, 60, 42), S=(58, 84, 56), M=(82, 110, 72), L=(110, 138, 92), H=(150, 170, 120), r=(128, 126, 74)),
        bark=[(52, 36, 24), (76, 54, 34), (100, 72, 46), (124, 92, 60), (148, 114, 76), (172, 138, 96)],
        metal=((44, 44, 46), (128, 128, 132))),
    "bitter_orange": dict(  # pale lemony fine-grained wood, smooth grey-green bark with thorns, dark glossy evergreen leaves
        wood=[(176, 152, 96), (189, 165, 106), (201, 177, 116), (212, 189, 127), (222, 200, 138), (231, 211, 150), (240, 222, 164)],
        stripped_base="stripped_birch_log", stripped_range=(1.5, 6.4),
        leaf=dict(D=(14, 40, 20), S=(24, 62, 28), M=(38, 88, 38), L=(62, 120, 50), H=(150, 196, 104)),
        bark=[(52, 56, 44), (74, 80, 62), (96, 102, 80), (116, 122, 98), (136, 142, 116), (158, 164, 138)],
        metal=((40, 40, 42), (120, 120, 124))),
})

def dashes(img, seed, n, cols, min_d=5):
    """horizontal lenticel dashes (light top, dark under) scattered at random"""
    return scatter(img, seed, n, cols, [[(0, 0, 1), (1, 0, 1), (2, 0, 1), (0, 1, 2), (1, 1, 2), (2, 1, 2)],
                                         [(0, 0, 1), (1, 0, 1), (0, 1, 2), (1, 1, 2)],
                                         [(0, 0, 1), (1, 0, 1), (2, 0, 1), (3, 0, 1), (1, 1, 2), (2, 1, 2)]], min_d)

def bark_rowan(p):
    b = p["bark"]; img = smooth_bark("rowan", b, 0.35, 0.9)
    return dashes(img, "rowan_l", 7, {1: (64, 62, 58), 2: b[1]})

def bark_bird_cherry(p):
    img = remap(van("dark_oak_log"), p["bark"], 0.05, 0.9, 0.85)
    return dashes(img, "bcherry_l", 6, {1: (156, 146, 128), 2: p["bark"][1]}, 6)

def bark_plum(p):
    b = p["bark"]; img = smooth_bark("plum", b, 0.2, 0.75)
    for y in range(16):  # glossy sheen running down the stem
        for x in (3, 4, 11):
            put(img, x, y, mix(img.getpixel((x, y)), b[5], 0.55 if x == 4 else 0.35))
    return dashes(img, "plum_l", 7, {1: (168, 136, 120), 2: b[0]})

def bark_wild_apple(p):
    """scaly bark: tall plates (wrapped Voronoi cells), each lit at the top, shaded at the bottom, dark cracks between"""
    b = p["bark"]; r = random.Random("apple_plates")
    pts = [(r.uniform(0, 16), r.uniform(0, 16), r.uniform(0.3, 0.9)) for _ in range(15)]
    img = new()
    for y in range(16):
        for x in range(16):
            ds = []
            for px, py, t in pts:
                dx = min(abs(x - px), 16 - abs(x - px)); dy = min(abs(y - py), 16 - abs(y - py)) * 0.45
                ds.append((dx * dx + dy * dy, py, t))
            ds.sort(); (d0, py, t), d1 = ds[0], ds[1][0]
            gap = math.sqrt(d1) - math.sqrt(d0)
            if gap < 0.42: put(img, x, y, b[0] if gap < 0.2 else b[1]); continue
            up = (py - y + 8) % 16 - 8  # >0 above the plate centre
            put(img, x, y, ramp_at(b, 1.6 + 2.6 * t + 0.3 * up))
    # a few plates flaking off: a light freshly exposed patch
    return scatter(img, "apple_flake", 3, {1: (150, 120, 94), 2: (126, 98, 76)},
                   [[(0, 0, 1), (1, 0, 1), (0, 1, 2)], [(0, 0, 1), (0, 1, 2), (1, 1, 2)]], 7, opaque_only=True)

def bark_olive(p):
    """gnarled: pale smooth bark split by deep fissures that wind round the trunk, a lit ridge left of each"""
    b = p["bark"]; img = smooth_bark("olive", b, 0.45, 0.95)
    for x0, amp, ph, step in ((2, 1.6, 0.0, 1), (7, 2.2, 2.0, 1), (12, 1.4, 4.0, 1)):
        for y in range(16):
            x = x0 + round(amp * math.sin(2 * math.pi * y / 16 + ph))
            put(img, x, y, b[0]); put(img, x + 1, y, b[1]); put(img, x - 1, y, b[5])
    # a knot where a branch once grew
    return scatter(img, "olive_knot", 1, {1: b[0], 2: b[2], 3: b[4]},
                   [[(0, 0, 1), (1, 0, 1), (-1, 0, 2), (2, 0, 2), (0, -1, 3), (1, -1, 3), (0, 1, 2), (1, 1, 2)]], 8)

def bark_date_palm(p):
    """old leaf bases: stacked crescents, each lit along its top edge and shading down to a dark curved lower rim;
    every row shifted half a base so the rims interlock into a diamond net"""
    b = p["bark"]; img = new()
    for y in range(16):
        for x in range(16):
            row = y // 4; u = (x + (4 if row % 2 else 0)) % 8; v = y % 4
            rim = (1, 2, 3, 3, 3, 3, 2, 1)[u]                      # the lower rim curves up at the sides
            if v > rim: c = b[1] if (x + y) % 2 else b[0]          # fibre showing between neighbouring bases
            elif v == rim: c = b[0]
            elif v == 0: c = b[5] if 1 <= u <= 6 else b[3]
            else: c = b[4 - v] if 1 <= u <= 6 else b[2 - min(v, 1)]
            put(img, x, y, c)
    return img

def bark_bitter_orange(p):
    """smooth grey-green citrus bark: soft mottling, fine pale streaks running down the stem (broken, wavering), a few
    lichen-green flecks and short pale thorns, each with a shadow under it"""
    b = p["bark"]; img = smooth_bark("bitter_orange", b, 0.12, 0.88); r = random.Random("orange_streak")
    for x0 in (1, 5, 9, 13):
        ph, y = r.uniform(0, 6.28), 0
        while y < 16:
            n = r.randint(3, 7)
            for k in range(n):
                yy = (y + k) % 16; x = x0 + round(0.6 * math.sin(ph + yy * 0.5))
                put(img, x, yy, mix(img.getpixel((x % 16, yy)), b[5], 0.5))
                put(img, x + 1, yy, mix(img.getpixel(((x + 1) % 16, yy)), b[0], 0.3))
            y += n + r.randint(1, 3)
    scatter(img, "orange_lichen", 4, {1: (118, 136, 92), 2: (96, 112, 76)}, [[(0, 0, 1), (1, 0, 2)], [(0, 0, 1), (0, 1, 2), (1, 1, 2)]], 5)
    return scatter(img, "orange_thorn", 3, {1: (196, 190, 150), 2: (148, 146, 112), 3: (40, 40, 32)},
                   [[(0, 0, 2), (1, 0, 1), (0, 1, 3), (1, 1, 3)], [(0, 0, 2), (-1, 0, 1), (0, 1, 3), (-1, 1, 3)]], 7)

BARK.update({"bitter_orange": bark_bitter_orange})
BARK.update({"rowan": bark_rowan, "bird_cherry": bark_bird_cherry, "wild_apple": bark_wild_apple,
             "plum": bark_plum, "olive": bark_olive, "date_palm": bark_date_palm})

def palm_top(p):
    """palm trunks have no growth rings: scattered fibre bundles in a soft pith, a ring of leaf-base bark round it"""
    w, b = p["wood"], p["bark"]; img = new(); r = random.Random("palmtop")
    for y in range(16):
        for x in range(16):
            d = max(abs(x - 7.5), abs(y - 7.5))
            if d > 7: c = b[2] if (x + y) % 2 else b[1]
            elif d > 6: c = w[0]
            else: c = w[4] if r.random() < 0.7 else w[5]
            put(img, x, y, c)
    for _ in range(26):
        x, y = r.randrange(2, 14), r.randrange(2, 14)
        put(img, x, y, w[1]); put(img, x + 1, y, w[2])
    return img

def figure(img, p, seed, rows):
    """olive's dark wavy figure: a few meandering streaks along the grain"""
    r = random.Random(seed)
    for y0 in rows:
        ph = r.uniform(0, 6.28)
        for x in range(16):
            y = y0 + round(1.2 * math.sin(ph + x * 0.7))
            put(img, x, y, mix(img.getpixel((x % 16, y % 16)), (96, 72, 44), 0.6))

def fibres(img, seed, vertical):
    """long fibre streaks along the grain"""
    n = noise(seed, 2, 8) if vertical else noise(seed, 8, 2)
    for y in range(16):
        for x in range(16):
            put(img, x, y, shade(img.getpixel((x, y)), 0.9 + 0.16 * n[y][x]))

# ------------------------------------------------------------------ date palm crown (frond model, not leaf cubes)
# _top: a frond seen from above on the flat plane at the top of the block; _hang: drooping leaflet tips on the crossed
# planes under it (only rows 4-15 show); _blossom/_unripe/_ripe: the same with flower strands / a date bunch.
def palm_frond_top(p):
    """one frond corner to corner: a pale midrib, long thin leaflets every other pixel on both sides, swept toward the
    base (top left), lit on the upper side"""
    c = p["leaf"]; img = new()
    for i in range(1, 16, 2):
        for sx, sy, f in ((1, -1, 1.0), (-1, 1, 0.82)):
            ex, ey = i + sx * 5 - 2, i + sy * 5 - 2           # leaflet tip
            for k in range(1, 8):
                x, y = round(i + (ex - i) * k / 7), round(i + (ey - i) * k / 7)
                if 0 <= x < 16 and 0 <= y < 16: put(img, x, y, shade([c["H"], c["L"], c["L"], c["M"], c["M"], c["S"], c["S"]][k - 1], f))
    for i in range(16): put(img, i, i, c["r"])
    return img

def palm_hang(p, seed="hang"):
    c = p["leaf"]; img = new(); r = random.Random(seed)
    tones = [c["L"], c["M"], c["M"], c["S"], c["S"], c["D"], c["D"], c["D"]]
    for x in range(0, 16, 2):
        x0 = x + r.choice((0, 1)); n = r.randint(3, 8); lean = r.choice((-1, 1))
        for i in range(n): put(img, x0 + (lean if i > n * 0.6 else 0), 4 + i, tones[i])
    return img

# widths of a date bunch row by row: one heavy bunch, or a slimmer one for hanging in pairs
BUNCH = [4, 6, 7, 7, 7, 6, 6, 5, 3]
BUNCH_SMALL = [3, 4, 5, 5, 5, 4, 3]
# per variant: bunches (centre x, top y, shape)
PALM_VARIANTS = [[(8, 6, BUNCH)], [(4, 6, BUNCH_SMALL), (11, 8, BUNCH_SMALL)], [(6, 7, BUNCH), (13, 5, BUNCH_SMALL)],
                 [(10, 6, BUNCH), (3, 8, BUNCH_SMALL)]]

def palm_bunch(img, st, bunches):
    """A date bunch on its crossed planes. 1: a split leathery spathe with a short broom of cream flowers; 2: khalal, a
    bunch of small oval yellow-orange dates; 3: ripe, amber to dark red-brown dates. Each bunch hangs from a thick orange
    stalk and spreads into strands; the dates sit in staggered pairs of pixels down the strands, so each reads as one
    small oval and the bunch as many."""
    r = random.Random(f"bunch{st}{bunches}")
    stalk, strand = {1: ((150, 132, 70), (150, 132, 70)), 2: ((222, 150, 48), (236, 176, 70)), 3: ((206, 128, 44), (222, 150, 62))}[st]
    dates = {2: [((252, 214, 86), (236, 168, 42), (178, 104, 22)), ((250, 190, 60), (226, 138, 34), (162, 84, 20))],
             3: [((216, 132, 54), (178, 92, 36), (114, 54, 24)), ((190, 90, 46), (148, 58, 32), (90, 32, 20)),
                 ((160, 78, 40), (118, 46, 26), (70, 26, 16))]}
    for cx, top, shape in bunches:
        for y in range(3, top): put(img, cx + (1 if y >= top - 2 and cx < 8 else 0), y, stalk)
        if st == 1:
            for j, (dx, c) in enumerate(((0, (120, 86, 48)), (0, (134, 120, 64)), (-1, (112, 80, 44)), (1, (140, 126, 70)))):
                put(img, cx + dx, top + j - 1, c)        # the spathe split open, brown and green
            for k, x in enumerate(range(cx - 2, cx + 3)):
                n = 3 + (2 - abs(x - cx)) + r.randint(0, 1)
                for i in range(n):
                    yy = top + 1 + i
                    put(img, x, yy, (246, 240, 212) if (i + k) % 2 == 0 else (232, 220, 160) if i < n - 1 else (214, 196, 120))
            continue
        half = len(shape) // 2
        for x in range(cx - half, cx + half + 1):  # the stalk spreads into strands that arch out and down
            put(img, x, top + abs(x - cx) // 2, strand)
        for j, w in enumerate(shape):
            y = top + 1 + j
            if y > 15: break
            for x in range(cx - w // 2, cx - w // 2 + w):
                if not 0 <= x < 16 or y <= top + abs(x - cx) // 2: continue
                if (x == cx - w // 2 or x == cx - w // 2 + w - 1) and r.random() < 0.35:
                    put(img, x, y, strand); continue       # a bare strand at the edge
                pal = dates[st][(x * 7 + (j + x) // 2 * 3) % len(dates[st])] if st == 3 else dates[2][(x + (j + x) // 2) % 2]
                part = (j + x) % 2                             # top or bottom half of a date
                put(img, x, y, pal[0] if part == 0 and (x + j) % 3 else pal[1] if part == 0 else pal[2] if x == cx + w // 2 - 1 or r.random() < 0.3 else pal[1])
    return img

def palm_crown(p):
    hang = palm_hang(p)
    out = {"_top": palm_frond_top(p), "_hang": hang}
    for st, key in ((1, "_blossom"), (2, "_unripe"), (3, "_ripe")):
        for v, bunches in enumerate(PALM_VARIANTS):
            out[key + (f"_{v + 1}" if v else "")] = palm_bunch(palm_hang(p, f"hang{v}"), st, bunches)
    return out


def palm_frond(p):
    """three arching fronds across the tile: a midrib with long drooping leaflets, alternately left and right"""
    c = p["leaf"]; img = new()
    for k, (y0, ph) in enumerate(((1, 0.0), (6, 2.1), (11, 4.2))):
        for x in range(16):
            y = y0 + round(1.5 * math.sin(2 * math.pi * x / 16 + ph))
            lit = (x // 2 + k) % 2
            if x % 2 == 0:
                for i in range(1, 5): put(img, x - i // 2, y + i, [c["H"] if lit else c["L"], c["L"], c["M"], c["S"]][i - 1])
            else:
                for i in range(1, 4): put(img, x + i // 2, y + i, [c["L"] if lit else c["M"], c["M"], c["S"]][i - 1])
        for x in range(16): put(img, x, y0 + round(1.5 * math.sin(2 * math.pi * x / 16 + ph)), c["r"])
    return img

LEAF_SPRITES.update({
    "rowan": [["L.L.L", "MHMHM", ".S.S."], ["L.L", "HMH", "S.S"]],                     # rows of paired leaflets
    "bird_cherry": [[".L.", "LHM", "LMS", ".S."], ["LL.", "MMS", ".S."]],
    "wild_apple": [[".LL.", "LHMS", "LMMS", ".SS."], ["LL.", "LMS", ".S."]],
    "plum": [[".L.", "LHS", ".S."], ["LM", "MS"]],
    "olive": [["HL.", ".MS"], [".L", "HM", "S."], ["LL", ".S"]],                   # narrow silvery lances
    "bitter_orange": [[".L.", "LHM", "MMS", ".S."], ["LH", "MS"], [".L.", "LHS", ".S."]],  # glossy ovals
})
LEAF_SPRITES["apple"] = LEAF_SPRITES["wild_apple"]
SAPLINGS.update({
    "rowan": ([(7, 10, 4, 7, 2), (8, 8, 11, 5, 2)], [(0, 1, 5), (0, 9, 3), (1, 5, 0), (1, 2, 1), (1, 10, 0), (0, 5, 3)], 2, 12),
    "bird_cherry": ([(7, 10, 3, 7, 1), (8, 8, 12, 5, 1), (7, 6, 5, 3, 1)],
                    [(0, 1, 4), (0, 10, 2), (1, 4, 0), (0, 6, 4), (1, 10, 6)], 3, 12),
    "wild_apple": ([(7, 9, 3, 7, 1), (8, 8, 12, 6, 1), (7, 6, 6, 3, 1)],
                   [(0, 0, 4), (0, 10, 3), (1, 5, 0), (1, 2, 8), (1, 11, 7)], 3, 12),
    "plum": ([(7, 10, 4, 7, 1), (8, 8, 11, 5, 1), (7, 6, 6, 3, 1)],
             [(0, 2, 5), (0, 10, 3), (1, 5, 1), (0, 7, 2), (1, 11, 6), (1, 3, 8)], 3, 12),
    "bitter_orange": ([(7, 10, 4, 7, 1), (8, 9, 11, 6, 1), (7, 6, 6, 3, 1)],
                      [(0, 2, 5), (0, 10, 3), (1, 5, 1), (2, 7, 2), (1, 11, 7), (0, 3, 8), (2, 9, 9)], 3, 12),
    "olive": ([(7, 11, 4, 8, 3), (4, 8, 3, 5, 3), (8, 9, 11, 6, 3), (11, 6, 12, 3, 3)],
              [(0, 1, 4), (1, 2, 6), (2, 3, 2), (0, 11, 2), (1, 12, 4), (2, 10, 1), (0, 6, 4), (1, 8, 4), (2, 5, 1)], 6, 13),
})

def palm_sapling(p):
    """a little fan of fronds out of a fibrous stump: each frond a pale midrib with leaflets hanging off it"""
    c, b = p["leaf"], p["bark"]; img = new()
    fronds = ((7, 10, 1, 8), (8, 10, 14, 8), (7, 9, 2, 3), (8, 9, 13, 3), (7, 9, 6, 1), (8, 9, 10, 1))
    for x0, y0, x1, y1 in fronds:
        n = max(abs(x1 - x0), abs(y1 - y0)); sx = 1 if x1 > x0 else -1
        for i in range(1, n + 1):
            x = round(x0 + (x1 - x0) * i / n); y = round(y0 + (y1 - y0) * i / n + 0.06 * i * i)  # tips droop
            if 0 <= y < 16:
                if i > 1 and 0 <= y + 1 < 16: put(img, x, y + 1, c["S"] if i % 2 else c["M"])
                if i > 2 and 0 <= y - 1 < 16 and i % 2 == 0: put(img, x - sx, y - 1, c["L"])
                put(img, x, y, c["r"] if i < n else c["L"])
    for y in range(10, 16):
        put(img, 7, y, b[4] if y % 2 else b[2]); put(img, 8, y, b[2] if y % 2 else b[1])
    return img

SAPLING_FN = {"date_palm": lambda name, p: palm_sapling(p)}
SAPLINGS["apple"] = SAPLINGS["wild_apple"]

WEAVE = ["llcc", "llcc", "ccll", "ccll"]
def weave(w, h): return ["".join(WEAVE[y % 4][x % 4] for x in range(w)) for y in range(h)]
DOORS.update({
    # rowan: two arched windows, boards with a Z brace below
    "rowan": _door([P12, "ppp.pppp.ppp", "pp..pppp..pp", "pp..pppp..pp", "pp..pppp..pp", "pp..pppp..pp", "pp..pppp..pp",
                    "pp44pppp44pp", P12, P12, P12, P12],
                   ("ppppppppppp", "44444444444"),
                   ["pppdppppdppp"] * 4 + ["444444444444", "333333333333"] + ["pppdppppdppp"] * 4
                   + ["444444444444", "333333333333"]),
    # bird cherry: a round window with a cross, two raised panels below
    "bird_cherry": _door([P12, "pppp....pppp", "ppp..44..ppp", "pp...44...pp", "pp44444444pp", "pp...44...pp", "ppp..44..ppp",
                          "pppp....pppp", P12, P12, P12, P12],
                         ("ppppppppppp", "p5553pp5553"), ["p5ll2pp5ll2p"] * 4 + ["p3222pp3222p", P12, "p5553pp5553p"]
                         + ["p5ll2pp5ll2p"] * 4 + ["p3222pp3222p"]),
    # wild apple: cottage door, four-pane window, horizontal boards below
    "wild_apple": _door([P12, "pp...44...pp", "pp...44...pp", "pp...44...pp", "pp44444444pp", "pp...44...pp", "pp...44...pp",
                         "pp...44...pp", P12, P12, "qqqqqqqqqqqq", "cccccccccccc"],
                        ("qqqqqqqqqqq", "ccccccccccc"), ["qqqqqqqqqqqq", "qqqqqqqqqqqq", "cccccccccccc"] * 4),
    # plum: three slit windows, one big raised panel
    "plum": _door([P12, "pp.pp..pp.pp", "pp.pp..pp.pp", "pp.pp..pp.pp", "pp.pp..pp.pp", "pp.pp..pp.pp", P12,
                   "444444444444", P12, P12, P12, P12],
                  ("ppppppppppp", "p5555555553"), ["p5llllllll2p"] * 11 + ["p3222222222p"]),
    # olive: rustic uneven boards with dark gaps, iron straps, a small peep window
    "olive": _door([P12, "ppdpp..ppdpp", "ppdpp..ppdpp", "ppdppppppdpp", "kkkkkkkkkkkk", "ppdpppdppdpp", "ppdpppdppdpp",
                    "ppdpppdppdpp", "ppdpppdppdpp", "ppdpppdppdpp", "ppdpppdppdpp", "ppdpppdppdpp"],
                   ("ppdpppdppdp", "ppdpppdppdp"),
                   ["ppdpppdppdpp"] * 3 + ["kkkkkkkkkkkk"] + ["ppdpppdppdpp"] * 6 + ["kkkkkkkkkkkk", "ppdpppdppdpp"]),
    # bitter orange: southern door, an arched window behind an iron grille, studded boards below
    "bitter_orange": _door([P12, "pppp....pppp", "ppp.k..k.ppp", "pp..k..k..pp", "pp.kkkkkk.pp", "pp..k..k..pp", "pp..k..k..pp",
                            "pp44444444pp", P12, "pkppkppkppkp", P12, "ppdppdppdppd"],
                           ("ppdppdppdpp", "pkppkppkppk"),
                           ["ppdppdppdppd"] * 3 + ["pkppkppkppkp"] + ["ppdppdppdppd"] * 4 + ["pkppkppkppkp"] + ["ppdppdppdppd"] * 3),
    # date palm: frame of palm wood with woven fibre panels
    "date_palm": _door([P12, "pp........pp", "pp........pp", "pp........pp", "pp44444444pp"] + ["pp" + r + "pp" for r in weave(8, 6)]
                       + [P12],
                       ("ppppppppppp", "p5555555553"), ["p5" + r + "2p" for r in weave(8, 10)] + ["p3222222222p"]),
})
TRAPDOORS.update({
    "rowan": ["pppdppppdppp"] * 3 + ["444444444444", "333333333333"] + ["pppdppppdppp"] * 2
             + ["444444444444", "333333333333"] + ["pppdppppdppp"] * 3,
    "bird_cherry": [P12, "pppp....pppp", "ppp..44..ppp", "pp...44...pp", "pp...44...pp", "pp44444444pp", "pp44444444pp",
                    "pp...44...pp", "pp...44...pp", "ppp..44..ppp", "pppp....pppp", P12],
    "wild_apple": ["qqqqqqqqqqqq", "qqqqqqqqqqqq", "cccccccccccc"] * 4,
    "plum": [P12] + ["pp.pp..pp.pp"] * 10 + [P12],
    "olive": ["ppdpppdppdpp"] * 2 + ["kkkkkkkkkkkk"] + ["ppdpppdppdpp"] * 6 + ["kkkkkkkkkkkk"] + ["ppdpppdppdpp"] * 2,
    "date_palm": ["p" + r + "p" for r in weave(10, 12)],
    "bitter_orange": [P12, "pkppkppkppkp", "ppp......ppp", "pp.k.kk.k.pp", "pp.k.kk.k.pp", "ppkkkkkkkkpp", "pp.k.kk.k.pp",
                      "pp.k.kk.k.pp", "ppp......ppp", "pkppkppkppkp", P12, P12],
})
ITEM_DOORS.update({
    "rowan": _item_door(["pppppp", "p.pp.p", "p.pp.p", "p.pp.p", "p4pp4p", "pppppp"], ["pdppdp", "444444", "pdppdp", "pdppdp", "444444"]),
    "bird_cherry": _item_door(["pp..pp", "p.44.p", "p4444p", "p.44.p", "pp..pp", "pppppp"], ["5l25l2"] * 4 + ["322322"]),
    "wild_apple": _item_door(["pppppp", "p.4..p", "p4444p", "p.4..p", "pppppp", "cccccc"], ["qqqqqq", "cccccc", "qqqqqq", "cccccc", "qqqqqq"]),
    "plum": _item_door(["pppppp", "p.p.p.", "p.p.p.", "p.p.p.", "pppppp", "444444"], ["5llll2"] * 4 + ["322222"]),
    "olive": _item_door(["pdp..p", "pdpppp", "kkkkkk", "pdpdpd", "pdpdpd", "pdpdpd"], ["pdpdpd", "kkkkkk", "pdpdpd", "pdpdpd", "pdpdpd"]),
    "date_palm": _item_door(["p....p", "p....p", "p4444p", "pllccp", "pccllp", "pllccp"], ["5" + r + "2" for r in weave(4, 4)] + ["322222"]),
    "bitter_orange": _item_door(["pp..pp", "p.kk.p", "pkkkkp", "p.kk.p", "pppppp", "pkpkpk"], ["pdpdpd", "pkpkpk", "pdpdpd", "pdpdpd", "pkpkpk"]),
})

# ------------------------------------------------------------------ the orchard (orchard_table.py): 13 more fruit and nut trees
# Same recipe as the fruit trees above: a palette per species, a bark painter, a vanilla leaf structure remapped, one fruit
# sprite per tree recoloured through blossom -> unripe -> ripe, a sapling, a door, a trapdoor and an item door.
SPECIES.update({
    "pear": dict(          # fine pinkish-brown pearwood, dark grey bark broken into small square plates, glossy dark leaves
        wood=[(150, 104, 86), (164, 117, 97), (177, 129, 108), (189, 141, 118), (200, 152, 129), (210, 163, 140), (219, 175, 152)],
        stripped_base="stripped_cherry_log", stripped_range=(1.4, 6.3),
        leaf=dict(D=(20, 52, 24), S=(30, 74, 32), M=(44, 100, 42), L=(64, 128, 54), H=(110, 168, 82)),
        bark=[(30, 28, 26), (46, 43, 40), (64, 60, 55), (82, 77, 70), (100, 94, 86), (120, 113, 103)],
        metal=((44, 44, 46), (128, 128, 132))),
    "sweet_cherry": dict(  # warm red-brown cherrywood, glossy mahogany bark ringed with pale lenticel bands, fresh green leaves
        wood=[(130, 64, 46), (146, 76, 54), (160, 88, 62), (173, 99, 70), (185, 111, 80), (196, 123, 90), (207, 136, 102)],
        stripped_base="stripped_cherry_log", stripped_range=(1.2, 6.2),
        leaf=dict(D=(28, 70, 22), S=(42, 96, 30), M=(62, 126, 40), L=(88, 156, 54), H=(136, 194, 86)),
        bark=[(40, 18, 18), (62, 28, 26), (86, 42, 36), (110, 58, 46), (136, 78, 60), (166, 104, 82)],
        metal=((150, 110, 40), (214, 174, 76))),
    "lemon": dict(         # pale primrose wood, smooth grey-brown bark with thorns, glossy mid-green evergreen leaves
        wood=[(186, 168, 108), (198, 180, 118), (209, 192, 129), (219, 203, 140), (228, 213, 151), (236, 223, 163), (244, 233, 176)],
        stripped_base="stripped_birch_log", stripped_range=(1.5, 6.4),
        leaf=dict(D=(20, 52, 22), S=(32, 76, 30), M=(50, 104, 40), L=(78, 136, 54), H=(160, 204, 110)),
        bark=[(60, 56, 46), (84, 78, 64), (106, 100, 82), (126, 119, 99), (146, 139, 117), (168, 161, 139)],
        metal=((40, 40, 42), (120, 120, 124))),
    "clementine": dict(    # honey-pale wood, smooth olive-grey bark, small dense very dark glossy leaves
        wood=[(180, 150, 96), (192, 162, 106), (203, 174, 116), (213, 185, 127), (222, 196, 138), (231, 207, 150), (240, 218, 163)],
        stripped_base="stripped_birch_log", stripped_range=(1.5, 6.4),
        leaf=dict(D=(10, 34, 18), S=(18, 54, 26), M=(30, 78, 34), L=(52, 108, 46), H=(134, 184, 96)),
        bark=[(48, 52, 40), (70, 74, 58), (92, 96, 76), (112, 116, 94), (132, 136, 112), (154, 158, 134)],
        metal=((40, 40, 42), (120, 120, 124))),
    "walnut": dict(        # deep chocolate walnut wood, pale silver-grey bark in a net of dark diamond furrows, big pinnate leaves
        wood=[(66, 42, 30), (80, 52, 37), (94, 63, 44), (108, 74, 52), (122, 86, 61), (136, 99, 71), (151, 113, 83)],
        stripped_base="stripped_dark_oak_log", stripped_range=(1.0, 6.2),
        leaf=dict(D=(26, 58, 24), S=(38, 80, 32), M=(56, 108, 42), L=(80, 136, 56), H=(124, 172, 82)),
        bark=[(52, 50, 48), (78, 76, 72), (106, 104, 98), (132, 130, 123), (154, 152, 145), (176, 174, 167)],
        metal=((150, 110, 40), (214, 174, 76))),
    "chestnut": dict(      # golden-brown chestnut wood, grey-brown bark with deep furrows twisting round the trunk, long glossy leaves
        wood=[(136, 92, 52), (151, 104, 60), (165, 116, 68), (178, 128, 77), (190, 140, 86), (201, 152, 96), (212, 164, 107)],
        stripped_base="stripped_oak_log", stripped_range=(1.3, 6.3),
        leaf=dict(D=(22, 56, 22), S=(34, 80, 30), M=(50, 108, 40), L=(74, 138, 52), H=(120, 178, 76)),
        bark=[(36, 30, 26), (56, 48, 41), (78, 68, 58), (100, 88, 75), (122, 109, 93), (146, 132, 113)],
        metal=((44, 44, 46), (128, 128, 132))),
    "quince": dict(        # pinkish-yellow wood, bark flaking in patches of grey, fawn and fresh orange, dull grey-green felted leaves
        wood=[(166, 126, 92), (179, 138, 102), (191, 150, 112), (202, 161, 122), (212, 172, 133), (221, 183, 144), (230, 195, 156)],
        stripped_base="stripped_cherry_log", stripped_range=(1.4, 6.3),
        leaf=dict(D=(40, 62, 36), S=(58, 84, 50), M=(80, 110, 66), L=(108, 136, 86), H=(152, 172, 122)),
        bark=[(52, 46, 40), (74, 66, 57), (98, 88, 76), (122, 110, 95), (146, 133, 115), (170, 157, 137)],
        metal=((48, 48, 50), (136, 136, 140))),
    "mulberry": dict(      # golden yellow mulberry wood, orange-brown furrowed bark, big glossy heart leaves
        wood=[(156, 120, 50), (170, 133, 58), (183, 145, 66), (195, 157, 75), (206, 168, 84), (216, 179, 94), (226, 191, 106)],
        stripped_base="stripped_oak_log", stripped_range=(1.4, 6.3),
        leaf=dict(D=(30, 72, 22), S=(46, 98, 30), M=(68, 128, 40), L=(96, 158, 54), H=(150, 200, 90)),
        bark=[(52, 32, 20), (78, 48, 28), (104, 66, 38), (130, 84, 48), (156, 104, 62), (182, 128, 80)],
        metal=((44, 44, 46), (128, 128, 132))),
    "medlar": dict(        # pinkish-brown dense wood, grey-brown finely fissured bark, long dull leaves going yellow-green
        wood=[(146, 104, 82), (160, 116, 92), (173, 128, 102), (185, 139, 112), (196, 150, 122), (206, 161, 133), (216, 173, 145)],
        stripped_base="stripped_cherry_log", stripped_range=(1.3, 6.2),
        leaf=dict(D=(40, 66, 26), S=(58, 88, 34), M=(80, 114, 44), L=(108, 140, 58), H=(150, 174, 84)),
        bark=[(40, 34, 30), (60, 52, 46), (82, 72, 63), (104, 92, 80), (126, 113, 98), (150, 136, 118)],
        metal=((48, 48, 50), (136, 136, 140))),
    "peach": dict(         # rosy red-brown wood, dark glossy reddish bark with lenticels and amber gum, long narrow leaves
        wood=[(138, 72, 54), (153, 84, 62), (167, 96, 71), (180, 108, 80), (192, 120, 90), (203, 132, 100), (214, 145, 112)],
        stripped_base="stripped_acacia_log", stripped_range=(1.3, 6.2),
        leaf=dict(D=(30, 74, 22), S=(46, 100, 30), M=(68, 132, 40), L=(98, 164, 54), H=(150, 204, 88)),
        bark=[(38, 20, 20), (58, 32, 30), (78, 46, 40), (98, 60, 50), (120, 78, 64), (146, 100, 82)],
        metal=((150, 110, 40), (214, 174, 76))),
    "apricot": dict(       # warm orange-brown wood, reddish-brown bark cracking into long strips, broad round bright leaves
        wood=[(150, 88, 50), (165, 100, 58), (178, 112, 66), (190, 123, 75), (201, 135, 84), (211, 147, 94), (221, 159, 106)],
        stripped_base="stripped_acacia_log", stripped_range=(1.4, 6.2),
        leaf=dict(D=(32, 76, 24), S=(48, 102, 32), M=(70, 134, 42), L=(100, 164, 56), H=(152, 204, 90)),
        bark=[(42, 26, 22), (64, 40, 32), (86, 56, 44), (108, 72, 56), (130, 90, 70), (156, 112, 88)],
        metal=((48, 48, 50), (136, 136, 140))),
    "almond": dict(        # pale tan wood, very dark bark cracked into small blocks, narrow light grey-green leaves
        wood=[(176, 148, 112), (188, 160, 123), (199, 172, 134), (209, 182, 144), (218, 192, 154), (227, 202, 165), (236, 213, 177)],
        stripped_base="stripped_birch_log", stripped_range=(1.4, 6.4),
        leaf=dict(D=(42, 70, 40), S=(62, 94, 56), M=(88, 122, 76), L=(120, 152, 102), H=(170, 194, 148)),
        bark=[(20, 18, 18), (32, 29, 28), (46, 42, 40), (62, 57, 53), (80, 74, 68), (102, 95, 88)],
        metal=((44, 44, 46), (120, 120, 124))),
    "pomegranate": dict(   # yellowish fine wood, grey-brown twisted fluted bark, small glossy bright leaves
        wood=[(172, 140, 88), (184, 152, 98), (196, 164, 108), (206, 175, 118), (215, 185, 129), (224, 195, 140), (233, 206, 152)],
        stripped_base="stripped_birch_log", stripped_range=(1.4, 6.3),
        leaf=dict(D=(24, 60, 22), S=(36, 86, 30), M=(54, 116, 40), L=(80, 148, 54), H=(140, 196, 90)),
        bark=[(46, 40, 34), (68, 60, 51), (92, 82, 70), (114, 103, 89), (136, 124, 108), (160, 148, 130)],
        metal=((150, 110, 40), (214, 174, 76))),
})


def plates(seed, b, n, squash, crack=0.42, lit=(1.6, 2.6)):
    """bark broken into plates (wrapped Voronoi cells, squash < 1 makes them tall), lit at the top, dark cracks between"""
    r = random.Random(seed)
    pts = [(r.uniform(0, 16), r.uniform(0, 16), r.uniform(0.3, 0.9)) for _ in range(n)]
    img = new()
    for y in range(16):
        for x in range(16):
            ds = []
            for px, py, t in pts:
                dx = min(abs(x - px), 16 - abs(x - px)); dy = min(abs(y - py), 16 - abs(y - py)) * squash
                ds.append((dx * dx + dy * dy, py, t))
            ds.sort(); (d0, py, t), d1 = ds[0], ds[1][0]
            gap = math.sqrt(d1) - math.sqrt(d0)
            if gap < crack: put(img, x, y, b[0] if gap < crack / 2 else b[1]); continue
            up = (py - y + 8) % 16 - 8
            put(img, x, y, ramp_at(b, lit[0] + lit[1] * t + 0.3 * up))
    return img


def bark_pear(p):
    """pear's checkered bark: many small near-square plates, a few pale lichen spots"""
    img = plates("pear_plates", p["bark"], 26, 0.85, 0.5, (1.4, 2.8))
    return scatter(img, "pear_lichen", 3, {1: (128, 134, 112), 2: (100, 106, 88)}, [[(0, 0, 1), (1, 0, 2)], [(0, 0, 1)]], 6, opaque_only=True)


def bark_sweet_cherry(p):
    """glossy mahogany bark: soft noise, horizontal bands of pale lenticels, a sheen running down, a strip peeling sideways"""
    b = p["bark"]; img = smooth_bark("sweet_cherry", b, 0.2, 0.8); r = random.Random("scherry_band")
    for x in (2, 3, 10):
        for y in range(16): put(img, x, y, mix(img.getpixel((x, y)), b[5], 0.4 if x == 3 else 0.25))
    for y0 in (1, 6, 11):          # lenticel bands: broken pale dashes all round the trunk, shadow under them
        x = r.randrange(16)
        while x < 32:
            n = r.randint(2, 4)
            for k in range(n):
                put(img, x + k, y0, (190, 150, 130)); put(img, x + k, y0 + 1, b[0])
            x += n + r.randint(1, 3)
    for x in range(6, 10): put(img, x, 14, b[5]); put(img, x, 15, b[1])   # a peeling ribbon of bark
    return img


def citrus_bark(name, p, thorns):
    """smooth citrus bark: soft mottling, fine pale streaks wavering down the stem, a few lichen flecks and pale thorns"""
    b = p["bark"]; img = smooth_bark(name, b, 0.15, 0.9); r = random.Random(name + "_streak")
    for x0 in (2, 7, 12):
        ph, y = r.uniform(0, 6.28), 0
        while y < 16:
            n = r.randint(3, 6)
            for k in range(n):
                yy = (y + k) % 16; x = x0 + round(0.6 * math.sin(ph + yy * 0.5))
                put(img, x, yy, mix(img.getpixel((x % 16, yy)), b[5], 0.45))
                put(img, x + 1, yy, mix(img.getpixel(((x + 1) % 16, yy)), b[0], 0.3))
            y += n + r.randint(1, 3)
    scatter(img, name + "_lichen", 3, {1: (126, 140, 100), 2: (100, 114, 80)}, [[(0, 0, 1), (1, 0, 2)], [(0, 0, 1), (0, 1, 2)]], 5)
    if thorns:
        scatter(img, name + "_thorn", thorns, {1: (200, 194, 156), 2: (150, 146, 114), 3: (40, 38, 30)},
                [[(0, 0, 2), (1, 0, 1), (0, 1, 3), (1, 1, 3)], [(0, 0, 2), (-1, 0, 1), (0, 1, 3), (-1, 1, 3)]], 7)
    return img


def bark_walnut(p):
    """pale silver bark in long interlacing ridges (tall plates), dark narrow furrows between, a few fresh cracks"""
    img = plates("walnut_ridges", p["bark"], 11, 0.32, 0.55, (2.0, 2.6))
    return scatter(img, "walnut_crack", 3, {1: p["bark"][0], 2: p["bark"][5]}, [[(0, 0, 1), (0, 1, 1), (1, 0, 2)]], 6, opaque_only=True)


def bark_chestnut(p):
    """deep furrows twisting round the trunk: steep diagonal fissures, the ridge between lit on its upper side"""
    b = p["bark"]; img = smooth_bark("chestnut", b, 0.35, 0.9); r = random.Random("chestnut_twist")
    for x0 in (0, 4, 8, 12):
        wob = r.uniform(0, 6.28)
        for y in range(16):
            x = x0 + y // 3 + round(0.5 * math.sin(wob + y * 0.8))       # leans right as it climbs: the spiral grain
            put(img, x, y, b[0]); put(img, x + 1, y, b[1]); put(img, x - 1, y, b[4])
    return scatter(img, "chestnut_knot", 1, {1: b[0], 2: b[2], 3: b[5]},
                   [[(0, 0, 1), (1, 0, 1), (-1, 0, 2), (2, 0, 2), (0, -1, 3), (1, -1, 3), (0, 1, 2), (1, 1, 2)]], 8)


def bark_quince(p):
    """flaking bark: grey plates with fallen-away patches in fawn and fresh orange-brown, like a plane tree's"""
    img = plates("quince_plates", p["bark"], 12, 0.6, 0.36, (1.8, 2.6))
    return scatter(img, "quince_flake", 6, {1: (196, 140, 86), 2: (168, 112, 64), 3: (214, 176, 126)},
                   [[(0, 0, 1), (1, 0, 3), (0, 1, 2), (1, 1, 1)], [(0, 0, 3), (1, 0, 1), (2, 0, 2)], [(0, 0, 1), (0, 1, 2)]], 5, opaque_only=True)


def bark_peach(p):
    """dark glossy reddish bark like the plum's, rough at the seams, with drops of amber gum oozing from it"""
    b = p["bark"]; img = smooth_bark("peach", b, 0.15, 0.75)
    for y in range(16):
        for x in (5, 6, 13): put(img, x, y, mix(img.getpixel((x, y)), b[5], 0.5 if x == 6 else 0.3))
    dashes(img, "peach_l", 6, {1: (170, 128, 108), 2: b[0]})
    return scatter(img, "peach_gum", 2, {1: (250, 190, 80), 2: (200, 120, 30), 3: (130, 66, 14)},
                   [[(0, 0, 1), (1, 0, 2), (0, 1, 2), (1, 1, 3)], [(0, 0, 1), (0, 1, 2), (0, 2, 3)]], 8)


def bark_apricot(p):
    """reddish bark cracking into long vertical strips, a lenticel here and there"""
    img = plates("apricot_strips", p["bark"], 9, 0.3, 0.4, (1.5, 2.8))
    return dashes(img, "apricot_l", 4, {1: (176, 132, 108), 2: p["bark"][0]}, 6)


def bark_almond(p):
    """almost black bark split into small blocks, the odd block catching the light"""
    img = plates("almond_blocks", p["bark"], 22, 0.7, 0.55, (1.2, 3.2))
    return scatter(img, "almond_lit", 4, {1: p["bark"][5]}, [[(0, 0, 1), (1, 0, 1)], [(0, 0, 1)]], 5, opaque_only=True)


def bark_pomegranate(p):
    """twisted fluting: smooth grey-brown bark with soft ridges spiralling gently up, lit on one flank"""
    b = p["bark"]; img = smooth_bark("pomegranate", b, 0.3, 0.85)
    for y in range(16):
        for x in range(16):
            t = math.sin(2 * math.pi * (x + y * 0.25) / 5.33)
            if t > 0.75: put(img, x, y, mix(img.getpixel((x, y)), b[5], 0.45))
            elif t < -0.7: put(img, x, y, mix(img.getpixel((x, y)), b[0], 0.5))
    return img


BARK.update({"pear": bark_pear, "sweet_cherry": bark_sweet_cherry, "lemon": lambda p: citrus_bark("lemon", p, 3),
             "clementine": lambda p: citrus_bark("clementine", p, 1), "walnut": bark_walnut, "chestnut": bark_chestnut,
             "quince": bark_quince, "peach": bark_peach, "apricot": bark_apricot, "almond": bark_almond, "pomegranate": bark_pomegranate,
             "mulberry": lambda p: remap(van("oak_log"), p["bark"], 0.05, 0.95, 0.9),
             "medlar": lambda p: dashes(remap(van("spruce_log"), p["bark"], 0.05, 0.95, 0.8), "medlar_l", 3, {1: (150, 136, 118), 2: p["bark"][0]}, 7)})

LEAF_SPRITES.update({
    "pear": [[".L.", "LHM", "LMS", ".S."], ["LL.", "LMS", ".S."]],                     # glossy ovals
    "sweet_cherry": [[".L.", "LHM", "LHM", "MMS", ".S."], ["LM.", "LMS", ".SS"]],     # long, drooping, toothed
    "lemon": [[".L.", "LHM", "MMS", "MS.", ".S."], ["LH", "MS"], [".L.", "LHS", ".S."]],
    "clementine": [["LH", "MS"], [".L.", "LHS", ".S."], ["L.", "MS"]],                # small and dense
    "walnut": [["L.L.L", "MHMHM", ".S.S."], ["L.L", "HMH", "S.S"]],                    # leaflets in pairs
    "chestnut": [["L..", "LH.", ".MM", "..S"], ["..L", ".HM", "MS.", "S.."]],          # long, slanting, serrated
    "quince": [[".LL.", "LHMS", "LMMS", ".SS."], ["LL.", "LMS", ".S."]],              # round, felty
    "mulberry": [["L.L.", "LHMM", "LMMS", ".MS.", "..S."], [".L.", "LHM", "MMS", ".S."]],  # big hearts
    "medlar": [["L.", "LH", "MM", "MS", ".S"], [".L", "LM", "MS"]],                    # long narrow
    "peach": [["L.", "LH", "MM", ".S"], [".L", "LM", "MS", "S."], ["L", "M", "S"]],    # narrow lances, drooping
    "apricot": [[".LL.", "LHMS", "LMMS", ".SS."], [".L.", "LMS", ".S."]],             # broad rounds
    "almond": [["L.", "HM", ".S"], [".L", "LM", "S."], ["L", "M", "S"]],               # slim
    "pomegranate": [["LH", "MS"], [".L", "LM", "S."], ["L", "S"]],                     # small glossy
})

SAPLINGS.update({
    "pear": ([(7, 9, 5, 5, 2), (8, 8, 10, 4, 2), (7, 11, 10, 9, 2)],
             [(0, 4, 2), (0, 9, 1), (1, 6, 0), (1, 1, 6), (0, 10, 6), (1, 7, 4)], 2, 12),
    "sweet_cherry": ([(7, 10, 3, 7, 2), (8, 9, 12, 6, 2), (7, 6, 5, 3, 2)],
                     [(0, 1, 4), (0, 10, 3), (1, 4, 0), (1, 2, 8), (0, 11, 6), (1, 7, 2)], 3, 12),
    "lemon": ([(7, 10, 4, 7, 1), (8, 9, 11, 6, 1), (7, 6, 6, 3, 1)],
              [(0, 2, 4), (0, 10, 3), (1, 5, 1), (2, 7, 2), (1, 11, 7), (0, 3, 8), (2, 9, 9)], 3, 12),
    "clementine": ([(7, 11, 4, 8, 1), (8, 10, 11, 7, 1), (7, 8, 7, 4, 1)],
                   [(0, 3, 6), (1, 5, 4), (2, 10, 5), (0, 9, 3), (1, 6, 2), (2, 3, 9), (0, 11, 8), (1, 8, 7)], 4, 12),
    "walnut": ([(7, 10, 4, 7, 2), (8, 8, 11, 5, 2)], [(0, 1, 5), (0, 9, 3), (1, 5, 0), (1, 2, 1), (1, 10, 0), (0, 5, 3)], 2, 12),
    "chestnut": ([(7, 10, 3, 8, 1), (8, 9, 12, 7, 1), (7, 6, 4, 3, 1), (8, 5, 11, 2, 1)],
                 [(0, 1, 5), (1, 11, 4), (0, 3, 1), (1, 9, 0), (0, 6, 2), (1, 12, 8)], 2, 12),
    "quince": ([(7, 10, 3, 7, 1), (8, 8, 12, 6, 1), (7, 6, 6, 3, 1)],
               [(0, 0, 4), (0, 10, 3), (1, 5, 0), (1, 2, 8), (1, 11, 7)], 3, 12),
    "mulberry": ([(7, 10, 3, 8, 1), (8, 9, 12, 7, 1), (7, 7, 7, 4, 1)],
                 [(0, 0, 4), (0, 11, 3), (1, 5, 0), (1, 2, 9), (1, 11, 8)], 4, 12),
    "medlar": ([(7, 11, 4, 8, 2), (4, 8, 3, 5, 2), (8, 9, 11, 6, 2)],
               [(0, 2, 3), (1, 4, 5), (0, 10, 3), (1, 12, 5), (0, 6, 1), (1, 8, 4)], 6, 13),
    "peach": ([(7, 9, 4, 7, 2), (8, 7, 11, 5, 2)],
              [(2, 3, 5), (0, 2, 7), (1, 10, 4), (2, 12, 6), (0, 6, 1), (1, 8, 1), (2, 4, 10), (1, 10, 9)], 2, 12),
    "apricot": ([(7, 10, 4, 7, 1), (8, 8, 11, 5, 1), (7, 6, 6, 3, 1)],
                [(0, 2, 5), (0, 10, 3), (1, 5, 1), (0, 7, 2), (1, 11, 6), (1, 3, 8)], 3, 12),
    "almond": ([(7, 9, 4, 6, 3), (8, 7, 11, 4, 3), (7, 11, 10, 9, 3)],
               [(0, 2, 3), (0, 10, 1), (1, 5, 0), (2, 3, 7), (2, 11, 6), (1, 8, 3), (0, 11, 8)], 1, 12),
    "pomegranate": ([(7, 12, 4, 7, 2), (8, 12, 11, 6, 2), (7, 9, 6, 3, 2)],
                    [(0, 2, 5), (0, 9, 4), (1, 4, 1), (1, 11, 6), (2, 6, 3), (0, 5, 8), (2, 12, 9)], 5, 13),
})


def _diag(n=12):
    """a diagonal brace across an n x n panel (light edge, face, shadow), the rest boards"""
    return ["".join("153"[x - (n - 2 - y)] if 0 <= x - (n - 2 - y) < 3 else "p" for x in range(n)) for y in range(n)]


SLATS = ["pdppdppdppdp"]
PANEL = ["p5llllllll2p"]
DOORS.update({
    # pear: two arched windows over a long raised panel
    "pear": _door([P12, "ppp.pppp.ppp"] + ["pp...pp...pp"] * 4 + ["pp44pppp44pp", P12, "p5555555553p", "p5llllllll2p", "p3222222222p", P12],
                  ("ppppppppppp", "p5555555553"), PANEL * 5 + ["p3222222222p", "p5555555553p"] + PANEL * 4 + ["p3222222222p"]),
    # sweet cherry: a diamond window, slatted boards
    "sweet_cherry": _door([P12, "ppppp..ppppp", "pppp....pppp", "ppp......ppp", "pp........pp", "ppp......ppp", "pppp....pppp",
                           "ppppp..ppppp", P12, "pdpdpdpdpdpd", P12, P12], ("ppppppppppp", "pdppdppdppd"), SLATS * 12),
    # lemon: an arched window with a light grille, a framed panel under it
    "lemon": _door([P12, "pppp....pppp", "ppp......ppp"] + ["pp..k..k..pp"] * 4 + ["pp44444444pp", P12, "pp55555553pp", "pp5llllll2pp", "pp32222222pp"],
                   ("ppppppppppp", "pp555555553"), ["pp5llllll2pp"] * 11 + ["pp32222222pp"]),
    # clementine: shutters, louvres all the way down
    "clementine": _door([P12] + ["pp44444444pp", "pp........pp"] * 4 + [P12] * 3, ("qqqqqqqqqqq", "ccccccccccc"),
                        ["qqqqqqqqqqqq", "cccccccccccc"] * 6),
    # walnut: a rich door of raised panels, two small panes at the top
    "walnut": _door([P12, "p5553pp5553p", "p5..2pp5..2p", "p5..2pp5..2p", "p5ll2pp5ll2p", "p3222pp3222p", P12, "p5553pp5553p",
                     "p5ll2pp5ll2p", "p5ll2pp5ll2p", "p3222pp3222p", P12],
                    ("ppppppppppp", "p5553pp5553"), ["p5ll2pp5ll2p"] * 4 + ["p3222pp3222p", P12, "p5553pp5553p"] + ["p5ll2pp5ll2p"] * 4
                    + ["p3222pp3222p"]),
    # chestnut: heavy boards, iron strap hinges, a peep window
    "chestnut": _door([P12, "kkkkkkkppdpp", "pdppdppdppdp", "pdpp....pdpp", "pdpp....pdpp", "pdppdppdppdp", "pdppdppdppdp", "kkkkkkkppdpp"]
                      + SLATS * 4, ("pdppdppdppd", "pdppdppdppd"), SLATS * 3 + ["kkkkkkkppdpp"] + SLATS * 6 + ["kkkkkkkppdpp", "pdppdppdppdp"]),
    # quince: a round window with a cross, horizontal boards below
    "quince": _door([P12, "pppp....pppp", "ppp......ppp", "pp...44...pp", "pp..4444..pp", "pp...44...pp", "ppp......ppp", "pppp....pppp",
                     P12, "qqqqqqqqqqqq", "cccccccccccc", P12],
                    ("qqqqqqqqqqq", "ccccccccccc"), ["qqqqqqqqqqqq", "qqqqqqqqqqqq", "cccccccccccc"] * 4),
    # mulberry: woven panels in a mulberry frame
    "mulberry": _door([P12, "pp........pp", "pp........pp", "pp44444444pp"] + ["pp" + r + "pp" for r in weave(8, 7)] + [P12],
                      ("ppppppppppp", "pp555555553"), ["pp5" + r + "2pp" for r in weave(6, 11)] + ["pp32222222pp"]),
    # medlar: a cottage door, two small panes, a diagonal brace below
    "medlar": _door([P12] + ["pp..pppp..pp"] * 3 + [P12, "444444444444", "333333333333"] + SLATS * 5,
                    ("ppppppppppp", "44444444444"), _diag()),
    # peach: two wide arched windows, studded boards
    "peach": _door([P12, "ppp..pp..ppp", "pp...pp...pp", "pp...pp...pp", "pp...pp...pp", "pp444pp444pp", P12, "pkppppppppkp"] + [P12] * 4,
                   ("ppppppppppp", "pkppppppppk"), [P12] * 4 + ["pkppppppppkp"] + [P12] * 6 + ["pkppppppppkp"]),
    # apricot: a stable door: an open upper half framed in rails, a cross-braced lower half
    "apricot": _door([P12] + ["pp........pp"] * 6 + ["444444444444", "333333333333"] + [P12] * 3,
                     ("ppppppppppp", "44444444444"), ["ppp4pppp4ppp"] * 5 + ["444444444444"] + ["ppp4pppp4ppp"] * 5
                     + ["444444444444"]),
    # almond: dark-seamed boards with a little diamond window
    "almond": _door([P12, "pdpdp..pdpdp", "pdpd....dpdp", "pdpdp..pdpdp"] + ["pdpdpdpdpdpd"] * 8, ("pdpdpdpdpdp", "pdpdpdpdpdp"),
                    ["pdpdpdpdpdpd"] * 12),
    # pomegranate: a keyhole arch behind an iron grille, studded boards
    "pomegranate": _door([P12, "ppppp..ppppp", "pppp....pppp", "ppp..kk..ppp", "ppp..kk..ppp", "ppp.kkkk.ppp", "ppp..kk..ppp", "ppp......ppp",
                          "pp44444444pp", P12, "pkpkpkpkpkpk", P12],
                         ("pkppkppkppk", "ppppppppppp"), SLATS * 5 + ["pkppkppkppkp"] + SLATS * 5 + ["pkppkppkppkp"]),
})
TRAPDOORS.update({
    "pear": [P12, "p5555555553p"] + PANEL * 3 + ["p3222222222p", "p5555555553p"] + PANEL * 3 + ["p3222222222p", P12],
    "sweet_cherry": [P12, "ppppp..ppppp", "pppp....pppp", "ppp......ppp", "pp........pp", "pp........pp", "ppp......ppp", "pppp....pppp",
                     "ppppp..ppppp", P12, P12, P12],
    "lemon": [P12, "pppp....pppp", "ppp......ppp"] + ["pp..k..k..pp"] * 6 + ["ppp......ppp", "pppp....pppp", P12],
    "clementine": ["pp44444444pp", "pp........pp"] * 6,
    "walnut": [P12, "p5553pp5553p", "p5ll2pp5ll2p", "p5ll2pp5ll2p", "p3222pp3222p", P12, P12, "p5553pp5553p", "p5ll2pp5ll2p", "p5ll2pp5ll2p",
               "p3222pp3222p", P12],
    "chestnut": ["kkkkkkkppdpp"] + SLATS * 4 + ["pdpp....pdpp"] * 2 + SLATS * 4 + ["kkkkkkkppdpp"],
    "quince": ["qqqqqqqqqqqq", "qqqqqqqqqqqq", "cccccccccccc"] * 4,
    "mulberry": ["p" + r + "p" for r in weave(10, 12)],
    "medlar": _diag(),
    "peach": [P12, "pkppppppppkp", P12, "ppp..pp..ppp", "pp...pp...pp", "pp...pp...pp", "pp...pp...pp", "pp...pp...pp", "ppp..pp..ppp", P12,
              "pkppppppppkp", P12],
    "apricot": ["ppp4pppp4ppp"] * 5 + ["444444444444", "333333333333"] + ["ppp4pppp4ppp"] * 5,
    "almond": ["pdpdpdpdpdpd"] * 3 + ["pdpdp..pdpdp", "pdpd....dpdp", "pdp......pdp", "pdp......pdp", "pdpd....dpdp", "pdpdp..pdpdp"]
              + ["pdpdpdpdpdpd"] * 3,
    "pomegranate": [P12, "pkppkppkppkp", "ppppp..ppppp", "pppp.kk.pppp", "ppp..kk..ppp", "ppp.kkkk.ppp", "ppp..kk..ppp", "ppp......ppp",
                    "pppp....pppp", "pkppkppkppkp", P12, P12],
})
ITEM_DOORS.update({
    "pear": _item_door(["pppppp", "p.pp.p", "p.pp.p", "p.pp.p", "p4pp4p", "pppppp"], ["5llll2"] * 4 + ["322222"]),
    "sweet_cherry": _item_door(["pp..pp", "p....p", "p....p", "pp..pp", "pppppp", "pdpdpd"], ["pdpdpd"] * 5),
    "lemon": _item_door(["pp..pp", "p.kk.p", "p.kk.p", "p4444p", "pppppp", "p5ll2p"], ["p5ll2p"] * 4 + ["p3222p"]),
    "clementine": _item_door(["444444", "p....p", "444444", "p....p", "444444", "pppppp"], ["qqqqqq", "cccccc", "qqqqqq", "cccccc", "qqqqqq"]),
    "walnut": _item_door(["pppppp", "5.25.2", "5l25l2", "322322", "pppppp", "5l25l2"], ["5l25l2"] * 4 + ["322322"]),
    "chestnut": _item_door(["kkkkpp", "pdpdpd", "pd..pd", "pdpdpd", "kkkkpp", "pdpdpd"], ["pdpdpd", "kkkkpp", "pdpdpd", "pdpdpd", "kkkkpp"]),
    "quince": _item_door(["pp..pp", "p.44.p", "p4444p", "p.44.p", "pp..pp", "cccccc"], ["qqqqqq", "cccccc", "qqqqqq", "cccccc", "qqqqqq"]),
    "mulberry": _item_door(["p....p", "p....p", "p4444p", "pllccp", "pccllp", "pllccp"], ["5" + r + "2" for r in weave(4, 4)] + ["322222"]),
    "medlar": _item_door(["pppppp", "p.pp.p", "p.pp.p", "pppppp", "444444", "pdpdpd"], ["pppp15", "pp153p", "p153pp", "153ppp", "53pppp"]),
    "peach": _item_door(["pppppp", "p.pp.p", "p.pp.p", "p.pp.p", "pppppp", "pkppkp"], ["pppppp", "pppppp", "pkppkp", "pppppp", "pppppp"]),
    "apricot": _item_door(["pppppp", "p....p", "p....p", "p....p", "444444", "pppppp"], ["p4pp4p", "p4pp4p", "444444", "p4pp4p", "p4pp4p"]),
    "almond": _item_door(["pdpdpd", "pd..pd", "p....d", "pd..pd", "pdpdpd", "pdpdpd"], ["pdpdpd"] * 5),
    "pomegranate": _item_door(["pp..pp", "p.kk.p", "pkkkkp", "p.kk.p", "p4444p", "pkpkpk"], ["pdpdpd", "pdpdpd", "pkpkpk", "pdpdpd", "pdpdpd"]),
})


# ---- orchard fruit items: painted at 16x16, lit from the upper left like the berry and orange items ----
def body(img, cx, cy, rx, ry, pal, seed=0, speckle=0.0, taper=0.0):
    """a rounded fruit: pal = highlight, light, body, shade, dark rim; taper narrows the top (pears); speckle = pits/fuzz"""
    rnd = random.Random(seed)
    for y in range(16):
        for x in range(16):
            dy = (y + 0.5 - cy) / ry
            w = rx * (1 - taper * max(0.0, -dy)) if taper else rx
            dx = (x + 0.5 - cx) / max(0.5, w)
            d = math.hypot(dx, dy)
            if d > 1: continue
            t = 0.55 * d + 0.3 * (dx + dy) / 2 + 0.25
            k = 0 if t < 0.14 else 1 if t < 0.34 else 2 if t < 0.64 else 3 if d < 0.86 else 4
            if speckle and 0 < k < 4 and rnd.random() < speckle: k += 1
            put(img, x, y, pal[k])


def px(img, pts, col):
    for x, y in pts: put(img, x, y, col)


STALK, STALK_D = (104, 76, 44), (66, 46, 26)


def ellipse(cx, cy, rx, ry):
    return [(x, y) for y in range(16) for x in range(16) if ((x + 0.5 - cx) / rx) ** 2 + ((y + 0.5 - cy) / ry) ** 2 <= 1]


LEAF_UP = ["..HL", ".LMS", "LMS.", "s..."]   # a small leaf rising to the right from its stalk end (bottom left)


def leaf(img, x, y, dx, dy, n, lit, dark, mid=None):
    """a small filled leaf whose stalk end is (x, y), leaning right (dx 1) or left (dx -1); lit tip, shaded underside"""
    cols = {"H": tuple(min(255, v + 40) for v in lit), "L": lit, "M": mid or lit, "S": dark, "s": STALK}
    for j, row in enumerate(LEAF_UP):
        for i, ch in enumerate(row):
            if ch != ".": put(img, x + dx * i, y - 3 + j, cols[ch])


def orchard_items():
    out = {}
    G = ((150, 200, 90), (60, 110, 40), (90, 150, 56))  # leaf lit, dark, mid
    # pears: one big pear and a smaller one behind, a stalk and a leaf
    img = new()
    PEAR = ((252, 244, 168), (226, 214, 96), (196, 184, 64), (150, 128, 44), (92, 70, 26))
    body(img, 11.2, 8.0, 3.0, 4.6, PEAR, 31, 0.05, 0.45)
    body(img, 6.6, 10.0, 3.8, 5.2, PEAR, 32, 0.05, 0.5)
    px(img, [(6, 3), (6, 4), (7, 2)], STALK); put(img, 7, 3, STALK_D)
    px(img, [(7, 12), (8, 11), (9, 12)], (206, 120, 62))    # russet blush
    leaf(img, 8, 3, 1, -1, 4, *G)
    put(img, 4, 7, (255, 252, 214))
    out["pears"] = img
    # sweet cherries: two pairs on joined stalks
    img = new()
    CH = ((255, 168, 168), (226, 46, 56), (186, 18, 34), (120, 8, 22), (64, 4, 14))
    for cx, cy, sx in ((4.6, 12.0, 7), (9.2, 12.6, 7), (10.6, 8.0, 11), (14.0, 9.6, 11)):
        body(img, cx, cy, 2.3, 2.3, CH, int(cx * 10))
    for (x0, y0), (x1, y1) in (((5, 10), (7, 3)), ((9, 10), (7, 3)), ((10, 6), (11, 1)), ((13, 8), (11, 1))):
        line(img, x0, y0, x1, y1, STALK)
    put(img, 7, 3, STALK_D); put(img, 11, 1, STALK_D)
    leaf(img, 6, 3, -1, -1, 4, *G)
    px(img, [(3, 11), (8, 11), (9, 7), (13, 8)], (255, 230, 230))
    out["sweet_cherries"] = img
    # lemons: two pointed ovals, a glossy leaf
    img = new()
    LEM = ((255, 252, 196), (250, 232, 80), (232, 204, 34), (184, 152, 16), (112, 88, 8))
    body(img, 10.4, 6.8, 4.2, 3.0, LEM, 41, 0.08)
    px(img, [(14, 7), (15, 7)], LEM[3])
    body(img, 6.2, 10.6, 5.0, 3.6, LEM, 42, 0.08)
    px(img, [(1, 11), (0, 11)], LEM[3]); put(img, 11, 10, LEM[3])
    leaf(img, 4, 6, 1, -1, 5, *G)
    put(img, 3, 9, (255, 255, 230))
    out["lemons"] = img
    # clementines: three little flat oranges, one with a leaf on its stalk
    img = new()
    CL = ((255, 206, 120), (250, 140, 30), (234, 106, 12), (176, 62, 6), (104, 30, 4))
    body(img, 11.0, 6.0, 3.4, 3.0, CL, 51, 0.08)
    body(img, 4.6, 8.6, 3.6, 3.2, CL, 52, 0.08)
    body(img, 9.2, 11.6, 3.9, 3.4, CL, 53, 0.08)
    px(img, [(9, 8), (10, 8)], STALK_D)
    leaf(img, 10, 7, 1, -1, 5, (60, 120, 44), (24, 60, 22), (40, 90, 32))
    px(img, [(3, 7), (8, 10)], (255, 236, 180))
    out["clementines"] = img
    # walnuts: a whole nut, round, ridged seam and deep wrinkles; a half shell beside it with the folded kernel
    img = new()
    SH = ((224, 192, 140), (194, 156, 102), (160, 120, 72), (118, 82, 46), (66, 44, 22))
    body(img, 6.0, 7.2, 4.6, 4.8, SH, 61, 0.1)
    rnd = random.Random("walnut_wrinkle")
    for _ in range(9):   # short dark wrinkles
        x, y = rnd.randint(3, 9), rnd.randint(4, 11)
        if img.getpixel((x, y))[3] and img.getpixel((x + 1, y + 1))[3]:
            put(img, x, y, SH[3]); put(img, x + rnd.choice((-1, 1)), y + 1, SH[4] if rnd.random() < 0.4 else SH[3])
    for y in range(3, 12): put(img, 6 + (1 if 5 <= y <= 9 else 0), y, SH[4]); put(img, 5 + (1 if 5 <= y <= 9 else 0), y, SH[1])  # the seam ridge
    for x, y in ellipse(11.4, 11.2, 3.8, 3.4): put(img, x, y, SH[3] if math.hypot(x + 0.5 - 11.4, y + 0.5 - 11.2) > 2.6 else SH[2])
    for x, y in ((10, 10), (11, 10), (12, 10), (10, 11), (12, 11), (11, 12), (10, 12), (12, 12), (11, 11), (13, 11)):   # the kernel
        put(img, x, y, (238, 214, 160) if (x * 3 + y) % 4 else (186, 148, 92))
    put(img, 3, 5, (246, 226, 186))
    out["walnuts"] = img
    # chestnuts: two glossy nuts with pale bases and a little tuft, a piece of spiny burr
    img = new()
    CN = ((240, 170, 120), (170, 92, 48), (130, 64, 32), (88, 40, 18), (46, 20, 8))
    body(img, 6.0, 9.6, 4.4, 4.0, CN, 71)
    body(img, 11.4, 7.2, 3.4, 3.4, CN, 72)
    for x in range(3, 10): put(img, x, 12 + (x in (3, 9)), (214, 188, 140))   # the pale scar at the base
    for x in range(9, 14): put(img, x, 10, (214, 188, 140))
    px(img, [(6, 5), (11, 3)], (230, 220, 190))   # tufts
    burr = (150, 190, 80)
    for x, y in ((12, 13), (14, 12), (13, 14), (15, 14), (14, 15), (11, 15), (12, 15)):
        put(img, x, y, burr if (x + y) % 2 else (100, 140, 50))
    out["chestnuts"] = img
    # quinces: one big golden lumpy quince with downy grey on its shoulder, a felted leaf
    img = new()
    QU = ((255, 246, 170), (240, 210, 70), (214, 176, 40), (160, 120, 20), (96, 68, 10))
    body(img, 8.0, 9.4, 5.6, 5.2, QU, 81, 0.04, 0.15)
    px(img, [(6, 5), (7, 5), (5, 6)], (220, 220, 196))   # down
    px(img, [(8, 14), (7, 14)], QU[4]); put(img, 8, 13, (120, 96, 40))  # the calyx dimple
    px(img, [(8, 4), (8, 3)], STALK)
    leaf(img, 9, 3, 1, -1, 5, (170, 190, 140), (90, 110, 70), (130, 150, 100))
    put(img, 5, 7, (255, 255, 220))
    out["quinces"] = img
    # mulberries: elongated drupelet clusters, dark, with highlights on each bead
    img = new()
    MU = [(40, 10, 34), (70, 20, 56), (110, 50, 90), (180, 140, 190)]
    for bx, by in ((4, 5), (9, 7), (6, 10)):
        put(img, bx + 1, by - 1, (110, 150, 60)); put(img, bx + 1, by - 2, (80, 110, 40))
        for j in range(5):
            for i in range(3):
                if (i, j) in ((0, 4), (2, 4)): continue
                put(img, bx + i, by + j, MU[(i + j) % 2 + (1 if i == 0 else 0)])
            put(img, bx + (j % 2), by + j, MU[3] if j < 3 else MU[2])
    out["mulberries"] = img
    # medlars: russet fruits, the big one seen end-on with its open eye ringed by five leafy sepals
    img = new()
    ME = ((214, 160, 108), (170, 110, 64), (136, 84, 44), (96, 56, 28), (56, 32, 16))
    body(img, 11.0, 5.8, 3.4, 3.2, ME, 91, 0.12)
    px(img, [(11, 9), (10, 9), (12, 9)], (120, 110, 60))
    body(img, 6.4, 10.0, 4.8, 4.6, ME, 92, 0.12)
    SEP, SEPD = (150, 140, 80), (96, 90, 46)
    for dx, dy in ((0, -2), (2, -1), (2, 1), (-2, 1), (-2, -1)):   # sepals round the open eye
        put(img, 6 + dx, 10 + dy, SEP); put(img, 6 + dx + (dx > 0) - (dx < 0), 10 + dy + (dy > 0) - (dy < 0), SEPD)
    for x, y in ((6, 10), (5, 10), (6, 11), (7, 10)): put(img, x, y, (44, 26, 12))
    put(img, 3, 7, (240, 200, 150)); put(img, 9, 4, (240, 200, 150))
    out["medlars"] = img
    # peaches: two fuzzy peaches, red blush over gold, a crease, a narrow leaf
    img = new()
    for cx, cy, r, s in ((10.8, 7.0, 3.6, 101), (6.2, 10.6, 4.8, 102)):
        PE = ((255, 220, 170), (250, 184, 96), (236, 112, 72), (176, 64, 48), (100, 30, 24))
        body(img, cx, cy, r, r, PE, s, 0.1)
    for y in range(7, 15): put(img, 7 + (y > 11), y, (190, 70, 50))   # the crease
    leaf(img, 6, 5, 1, -1, 5, *G)
    put(img, 4, 8, (255, 236, 200))
    out["peaches"] = img
    # apricots: three small orange fruits, one halved showing its stone
    img = new()
    AP = ((255, 226, 140), (250, 172, 60), (236, 134, 34), (186, 88, 24), (110, 50, 14))
    body(img, 11.0, 6.4, 3.0, 3.0, AP, 111)
    body(img, 5.0, 8.0, 3.2, 3.2, AP, 112)
    body(img, 9.6, 11.4, 3.6, 3.4, AP, 113)
    for x, y in ((9, 11), (10, 11), (9, 12), (10, 12)): put(img, x, y, (140, 76, 36))   # the stone in the cut half
    px(img, [(8, 10), (11, 10)], (255, 200, 110))
    put(img, 4, 6, (255, 246, 210)); put(img, 10, 5, (255, 246, 210))
    out["apricots"] = img
    # almonds: three pointed teardrop nuts in pitted tan shells, tips up
    img = new()
    AL = ((236, 212, 166), (210, 174, 120), (176, 136, 86), (128, 94, 56), (78, 54, 30))
    for cx, cy, s_ in ((4.6, 7.0, 121), (10.4, 6.2, 122), (7.6, 11.6, 123)):
        body(img, cx, cy, 2.4, 3.6, AL, s_, 0.0, 0.85)
        x0, y0 = int(cx), int(cy - 3.6)
        put(img, x0, y0, AL[3])                              # the pointed tip
        rnd = random.Random(s_)
        for _ in range(4):                                   # pits in the shell
            x, y = int(cx + rnd.uniform(-1.4, 1.2)), int(cy + rnd.uniform(-1.6, 2.2))
            if img.getpixel((x, y))[3]: put(img, x, y, AL[3])
        put(img, int(cx - 1), int(cy - 1), AL[0])
    out["almonds"] = img
    # pomegranates: a whole red fruit with its crown, and a split one full of ruby seeds
    img = new()
    PO = ((255, 160, 130), (220, 60, 50), (186, 30, 38), (120, 12, 24), (70, 6, 14))
    body(img, 10.4, 7.0, 4.4, 4.4, PO, 131)
    px(img, [(9, 2), (11, 2), (10, 3)], (150, 46, 34)); put(img, 10, 2, (110, 30, 20))   # the crown
    body(img, 5.6, 11.0, 4.6, 4.2, PO, 132)
    for y in range(9, 14):
        for x in range(4, 9):
            if math.hypot(x + 0.5 - 6.2, y + 0.5 - 11.2) < 2.4:
                put(img, x, y, (250, 90, 110) if (x + y) % 2 else (200, 20, 60))   # the arils
    px(img, [(5, 10), (7, 12)], (255, 210, 220)); px(img, [(6, 9), (4, 11)], (240, 220, 170))   # glints, pith
    put(img, 8, 5, (255, 220, 210))
    out["pomegranates"] = img
    # roasted chestnuts: shells split open in a cross, golden flesh showing, scorched
    img = new()
    RC = ((180, 110, 70), (110, 54, 28), (78, 34, 16), (48, 20, 8), (24, 10, 4))
    body(img, 5.6, 8.4, 4.2, 4.0, RC, 141)
    body(img, 11.0, 10.6, 3.8, 3.6, RC, 142)
    for cx, cy in ((5, 8), (11, 10)):
        for d in (-1, 0, 1):
            put(img, cx + d, cy, (240, 206, 120)); put(img, cx, cy + d, (240, 206, 120))
        put(img, cx, cy, (255, 236, 170)); put(img, cx + 1, cy + 1, (200, 156, 80))
    px(img, [(3, 6), (12, 13)], (30, 14, 6))   # char
    out["roasted_chestnuts"] = img
    for name, im in out.items(): save(im, f"item/{name}.png")


# ------------------------------------------------------------------ tree extras: beechnuts, roasted beechnuts, pine resin
def item_sprite(rows, cols):
    assert len(rows) == 16 and all(len(r) == 16 for r in rows), [len(r) for r in rows]
    img = new()
    stamp(img, rows, 0, 0, cols, wrap=False)
    return img

NUTS = ["................", "................", "................", "......d.........", ".....dld........",
        "....dlhmd.......", "....dlmmd...d...", "...dlmmmmd.dld..", "...dmmmmmddlhmd.", "...dmmmmd.dlmmd.",
        "....dddd.dlmmmmd", "..........dmmmmd", "..........dmmmd.", "...........ddd..", "................", "................"]
RESIN = ["................", "................", "......oo........", ".....oaao.......", "....oabbao......",
         "....oabyba......", "...oabyybao.....", "...oabbbbbao....", "..oaabbbbbao....", "..oaabbbbbbao...",
         "..oaaabbbbbao...", "...oaaaabbao....", "....oaaaaao.....", ".....ooooo......", "................", "................"]

SCION = ["................", "................", "...........gG...", "..........gLGg..", "..........LGg...", ".........bg.....",
         "........bk......", ".......bk.gG....", "......bk.gLGg...", ".....bk...Gg....", "....bk..........", "...bk...........",
         "..bk............", ".ck.............", ".c..............", "................"]

def extras():
    raw = dict(d=(70, 40, 22), m=(132, 84, 44), l=(178, 124, 70), h=(214, 168, 112))
    roast = dict(d=(42, 24, 14), m=(98, 58, 28), l=(140, 90, 46), h=(186, 136, 80))
    save(item_sprite(NUTS, raw), "item/beechnuts.png")
    save(item_sprite(NUTS, roast), "item/roasted_beechnuts.png")
    save(item_sprite(RESIN, dict(o=(116, 58, 12), a=(186, 112, 22), b=(228, 162, 44), y=(255, 228, 140))), "item/pine_resin.png")
    # apple scion: a slim twig cut slanting at the foot (pale wood showing), leaf buds breaking along it
    a = SPECIES["wild_apple"]
    save(item_sprite(SCION, dict(b=a["bark"][4], k=a["bark"][1], c=(226, 206, 160), g=(70, 112, 46), G=(116, 160, 70), L=(170, 206, 110))),
         "item/apple_scion.png")

# ------------------------------------------------------------------ moonwood (magic, very rare; gen_trees.py)
# silver bark in upright plates with violet light in the seams, pale lilac-silver wood, violet leaves with glints,
# and the flowering leaves (flowering_moonwood_leaves) with pale gold star blossoms; palette after the Mage Guild's moonwood
MOON_GLOW = [(150, 104, 220), (184, 142, 240), (216, 190, 252)]
SPECIES["moonwood"] = dict(
    wood=[(146, 142, 168), (160, 156, 182), (174, 170, 194), (187, 184, 205), (199, 196, 215), (211, 209, 225), (223, 222, 235)],
    stripped_base="stripped_birch_log", stripped_range=(1.6, 6.4),
    leaf=dict(D=(48, 26, 94), S=(70, 38, 130), M=(94, 54, 164), L=(120, 76, 194), H=(150, 104, 220), g=(216, 190, 252)),
    bark=[(92, 88, 114), (120, 116, 144), (148, 145, 170), (176, 174, 196), (202, 200, 218), (224, 223, 236)],
    metal=((92, 88, 114), (216, 190, 252)))

def bark_moonwood(p):
    b = p["bark"]; img = smooth_bark("moonwood", b, 0.45, 1.0)
    r = random.Random("moonwood_seams"); lean = [r.choice((-1, 0, 0, 1)) for _ in range(16)]
    for y in range(16):
        shift = sum(lean[:y]) // 4
        for col in (2, 7, 12):           # dark seams between the long plates, each plate's edge catching light
            put(img, col - shift, y, b[0] if (y + col) % 5 == 0 else b[1])
            if (y + col) % 3: put(img, col + 1 - shift, y, b[4])
    for col, start, length in ((7, 2, 9), (12, 9, 10)):   # veins of violet light climbing the seams
        for k in range(length):
            y = (start + k) % 16
            put(img, col - sum(lean[:y]) // 4, y, MOON_GLOW[2] if k % 4 == 1 else MOON_GLOW[1] if k % 2 else MOON_GLOW[0])
    return img
BARK["moonwood"] = bark_moonwood

LEAF_SPRITES["moonwood"] = [[".L.", "LHM", "MMS", ".S."], ["LL.", "LHS", ".S."], [".L", "LM", "S."]]   # small pointed leaves
LEAF_ACCENTS["moonwood"] = (7, [[(0, 0, "g")], [(0, 0, "g"), (1, 1, "H")]], 4)                     # glints of light
SAPLINGS["moonwood"] = ([(7, 10, 3, 7, 3), (8, 8, 12, 5, 3), (7, 6, 5, 3, 3)],
                        [(0, 5, 0), (1, 0, 4), (0, 10, 2), (1, 2, 8), (1, 10, 7), (2, 6, 4), (2, 12, 10)], 3, 12)
CRESCENT = ["pppppppppppp", "ppppp...pppp", "pppp..pppppp", "ppp..ppppppp", "ppp.pppppppp", "ppp.pppppppp",
            "ppp..ppppppp", "pppp..pppppp", "ppppp...pppp", "pppppppppppp", "pppppppppppp", "pppppppppppp"]
DOORS["moonwood"] = _door(CRESCENT, ("ppppppppppp", "p5553pp5553"), ["p5ll2pp5ll2p"] * 11 + ["p3222pp3222p"])
TRAPDOORS["moonwood"] = CRESCENT[:10] + ["pppppppppppp"] * 2
ITEM_DOORS["moonwood"] = _item_door(["pppppp", "pp..pp", "p.pppp", "p.pppp", "pp..pp", "pppppp"], ["5l25l2"] * 4 + ["322322"])

def flowering_moonwood_leaves(p):
    img = leaves("moonwood", p)
    for cx, cy in ((3, 3), (11, 7), (6, 13), (13, 14)):   # pale gold star blossoms, a lit centre
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)): put(img, cx + dx, cy + dy, (255, 236, 190))
        put(img, cx, cy, (255, 255, 250)); put(img, cx + 1, cy + 1, MOON_GLOW[2])
    return img

# ------------------------------------------------------------------ the far orchard: fig, sour cherry, persimmon, damson, mango,
# pistachio, avocado, lime, carob, cornelian cherry, pawpaw (orchard_table.py). "wood" comes from MUTED below.
def far(stripped, lo, hi, leaf, bark, metal):
    D, S, M, L, H = leaf
    return dict(wood=None, stripped_base=f"stripped_{stripped}_log", stripped_range=(lo, hi), leaf=dict(D=D, S=S, M=M, L=L, H=H),
                bark=bark, metal=metal)

BRASS, IRON = ((150, 110, 40), (214, 174, 76)), ((46, 46, 48), (132, 132, 136))
SPECIES.update({
    "fig": far("birch", 1.5, 6.4, [(30, 58, 24), (44, 80, 30), (62, 104, 38), (86, 128, 48), (124, 164, 66)],
               [(92, 90, 84), (112, 110, 102), (132, 129, 120), (148, 145, 136), (164, 161, 152), (182, 179, 170)], IRON),
    "sour_cherry": far("cherry", 1.3, 6.2, [(24, 54, 24), (34, 72, 28), (48, 94, 34), (68, 116, 42), (100, 146, 60)],
                       [(38, 28, 28), (56, 42, 40), (76, 58, 54), (98, 76, 68), (120, 96, 84), (146, 120, 104)], BRASS),
    "persimmon": far("dark_oak", 1.4, 6.4, [(26, 54, 26), (40, 76, 30), (58, 100, 38), (82, 124, 46), (120, 156, 62)],
                     [(44, 37, 33), (62, 54, 48), (82, 72, 64), (100, 89, 79), (120, 107, 95), (142, 128, 114)], BRASS),
    "damson": far("cherry", 1.2, 6.0, [(30, 50, 32), (44, 68, 40), (58, 88, 48), (78, 108, 60), (110, 136, 80)],
                  [(32, 28, 36), (48, 42, 52), (66, 58, 68), (84, 75, 84), (104, 93, 100), (128, 116, 120)], IRON),
    "mango": far("jungle", 1.3, 6.3, [(14, 44, 26), (22, 62, 32), (34, 84, 38), (52, 108, 46), (100, 146, 62)],
                 [(30, 24, 20), (48, 39, 32), (68, 56, 46), (88, 74, 61), (108, 92, 76), (132, 114, 95)], BRASS),
    "pistachio": far("oak", 1.4, 6.3, [(44, 62, 34), (62, 84, 44), (82, 106, 54), (106, 130, 66), (142, 162, 90)],
                     [(58, 56, 52), (80, 77, 71), (102, 98, 90), (122, 117, 108), (142, 137, 126), (164, 158, 146)], IRON),
    "avocado": far("birch", 1.3, 6.2, [(18, 46, 22), (28, 66, 28), (42, 88, 34), (62, 112, 40), (104, 150, 58)],
                   [(46, 46, 36), (64, 64, 50), (84, 83, 66), (102, 101, 82), (120, 118, 98), (142, 139, 118)], IRON),
    "lime": far("birch", 1.5, 6.4, [(16, 42, 22), (26, 62, 28), (40, 84, 34), (60, 108, 44), (110, 152, 66)],
                [(58, 62, 42), (80, 85, 60), (102, 108, 78), (122, 128, 96), (142, 147, 114), (166, 170, 136)], IRON),
    "carob": far("dark_oak", 1.5, 6.5, [(24, 46, 24), (36, 64, 30), (50, 84, 36), (70, 104, 44), (102, 130, 58)],
                 [(34, 26, 22), (52, 40, 33), (72, 57, 46), (92, 74, 60), (112, 92, 75), (136, 114, 94)], BRASS),
    "cornelian_cherry": far("acacia", 1.3, 6.2, [(40, 66, 30), (54, 88, 36), (72, 110, 42), (96, 134, 50), (132, 164, 68)],
                            [(62, 52, 34), (86, 73, 48), (110, 95, 62), (132, 116, 78), (154, 138, 96), (178, 164, 118)], IRON),
    "pawpaw": far("oak", 1.5, 6.4, [(34, 62, 28), (50, 86, 34), (70, 112, 40), (96, 138, 50), (136, 170, 68)],
                  [(54, 46, 40), (74, 64, 55), (94, 82, 71), (112, 99, 86), (130, 116, 101), (150, 136, 119)], BRASS),
})

def bark_fig(p):
    """smooth pale elephant-grey bark, creased into short wrinkles round the trunk, a few round knobs"""
    b = p["bark"]; img = smooth_bark("fig", b, 0.35, 0.85); r = random.Random("fig_wrinkle")
    for y0 in (2, 6, 9, 13):
        x = r.randrange(16)
        for seg in range(3):
            n = r.randint(3, 6)
            for k in range(n):
                y = y0 + (1 if 0 < k < n - 1 else 0)          # a crease sags in its middle
                put(img, x + k, y, b[0] if k % 4 == 1 else b[1]); put(img, x + k, y + 1, b[5])
            x += n + r.randint(2, 4)
    return scatter(img, "fig_knob", 2, {1: b[5], 2: b[3], 3: b[0]},
                   [[(0, 0, 1), (1, 0, 2), (0, 1, 2), (1, 1, 3), (0, 2, 3), (1, 2, 3)]], 7)

def bark_sour_cherry(p):
    """greyer and duller than the sweet cherry: short broken lenticel bars and splits showing rusty inner bark"""
    b = p["bark"]; img = smooth_bark("sour_cherry", b, 0.25, 0.8)
    dashes(img, "scherry_l", 9, {1: (168, 146, 128), 2: b[0]}, 4)
    return scatter(img, "scherry_split", 3, {1: (146, 76, 48), 2: b[0]}, [[(0, 0, 1), (0, 1, 1), (0, 2, 1), (1, 0, 2), (1, 1, 2), (1, 2, 2)]], 6)

def bark_persimmon(p):
    """the persimmon's alligator hide: small dark grey-brown square blocks, each lit on top, black cracks between"""
    return plates("persimmon_blocks", p["bark"], 20, 0.95, 0.75, (2.0, 2.4))

def bark_damson(p):
    """dark purplish-grey bark with fine upright cracks and pale lichen specks"""
    b = p["bark"]; img = smooth_bark("damson", b, 0.25, 0.85)
    scatter(img, "damson_crack", 9, {1: b[0], 2: b[5]}, [[(0, 0, 1), (0, 1, 1), (0, 2, 1), (1, 1, 2), (1, 2, 2)], [(0, 0, 1), (0, 1, 1), (1, 0, 2)]], 4)
    return scatter(img, "damson_lichen", 3, {1: (150, 158, 120), 2: (112, 122, 92)}, [[(0, 0, 1), (1, 0, 2)], [(0, 0, 2)]], 6)

def bark_pistachio(p):
    """rough ash-grey bark in small tilted scales"""
    img = plates("pistachio_scales", calm(p["bark"], 0.15), 17, 0.55, 0.5, (1.6, 2.8))
    return scatter(img, "pistachio_knot", 2, {1: p["bark"][0], 2: p["bark"][5]},
                   [[(0, 0, 1), (1, 0, 1), (0, -1, 2), (1, -1, 2)]], 8)

def bark_avocado(p):
    """grey-green bark, finely split by short corky cracks"""
    b = p["bark"]; img = smooth_bark("avocado", b, 0.35, 0.8)
    scatter(img, "avocado_cork", 14, {1: b[0], 2: (150, 132, 100), 3: b[5]},
            [[(0, 0, 1), (0, 1, 1), (1, 0, 2), (0, -1, 3)], [(0, 0, 1), (1, 0, 3)], [(0, 0, 1), (0, 1, 1), (0, 2, 1), (1, 1, 2)]], 3)
    return img

def bark_carob(p):
    """an old carob's thick bark: a few big rounded slabs with deep cracks between, rusty where a slab came away"""
    img = plates("carob_slabs", p["bark"], 7, 0.65, 0.8, (1.6, 2.8))
    return scatter(img, "carob_rust", 4, {1: (142, 82, 52), 2: (114, 62, 40)}, [[(0, 0, 1), (1, 0, 1), (0, 1, 2), (1, 1, 2)], [(0, 0, 1), (0, 1, 2)]], 5,
                   opaque_only=True)

def bark_cornelian_cherry(p):
    """yellow-grey bark flaking off in small curls, fawn underneath"""
    img = plates("cornel_flakes", calm(p["bark"], 0.3), 15, 0.8, 0.4, (2.0, 2.4))
    return scatter(img, "cornel_curl", 7, {1: (214, 188, 138), 2: (160, 120, 82), 3: (62, 50, 34)},
                   [[(0, 0, 1), (1, 0, 1), (0, 1, 3), (1, 1, 2)], [(0, 0, 1), (0, 1, 2), (0, 2, 3)]], 4)

def bark_pawpaw(p):
    """smooth thin grey-brown bark with pale blotches and little warts"""
    b = p["bark"]; img = smooth_bark("pawpaw", b, 0.35, 0.75)
    scatter(img, "pawpaw_blotch", 4, {1: (170, 164, 140), 2: (150, 142, 120)},
            [[(0, 0, 1), (1, 0, 1), (2, 0, 2), (0, 1, 2), (1, 1, 1), (1, 2, 2)], [(0, 0, 2), (1, 0, 1), (1, 1, 2)]], 6)
    return scatter(img, "pawpaw_wart", 8, {1: (176, 156, 128), 2: b[0]}, [[(0, 0, 1), (0, 1, 2)]], 4)

BARK.update({"fig": bark_fig, "sour_cherry": bark_sour_cherry, "persimmon": bark_persimmon, "damson": bark_damson,
             "mango": lambda p: furrowed("mango", calm(p["bark"], 0.2), 4, 0, 1.4), "pistachio": bark_pistachio,
             "avocado": bark_avocado, "lime": lambda p: citrus_bark("lime", p, 4), "carob": bark_carob,
             "cornelian_cherry": bark_cornelian_cherry, "pawpaw": bark_pawpaw})

LEAF_SPRITES.update({
    "fig": [["L.L.L", "LHLHM", ".MMM.", "..S.."], [".L.", "LHM", ".S."]],               # lobed hands
    "sour_cherry": [[".L.", "LHM", "MMS"], ["LM", "MS"]],
    "persimmon": [[".LL.", "LHMM", "LMMS", ".SS."], [".L.", "LHM", ".S."]],             # broad and glossy
    "damson": [[".L.", "LHS", ".S."], ["LM", "MS"]],
    "mango": [["L...", "LH..", ".MM.", "..MS", "...S"], ["...L", "..HL", ".MM.", "SM..", "S..."]],  # long blades
    "pistachio": [["LH.LM", "MS.MS", "..S.."], [".L.", "LHM", ".S."]],
    "avocado": [["..LL", ".LHM", "LMMS", "MSS."], ["LL.", "LHM", ".MS"]],
    "lime": [[".L.", "LHM", ".S."], ["LH", "MS"]],
    "carob": [["LM.LM", "MS.MS", "..S..", "LM.LM", "MS.MS"], ["LM.LM", "MS.MS"]],     # paired round leaflets
    "cornelian_cherry": [[".L.", "LHM", "LMS", ".S."], ["LM.", "LHS", ".S."]],
    "pawpaw": [["LLLL.", "LHHMS", ".LMMS", "..MS.", "...S."], [".LL", "LHM", ".MS"]],   # big, widest at the tip
})

SAPLINGS.update({
    "fig": ([(7, 11, 3, 8, 2), (8, 10, 13, 7, 2), (7, 9, 7, 5, 2)], [(0, 0, 5), (0, 11, 4), (0, 5, 1), (1, 3, 9)], 5, 12),
    "sour_cherry": ([(7, 10, 4, 6, 1), (8, 9, 11, 5, 1), (7, 8, 8, 4, 1)],
                    [(0, 3, 4), (0, 9, 3), (0, 6, 1), (1, 2, 7), (1, 12, 6), (1, 9, 7)], 4, 12),
    "persimmon": ([(7, 10, 4, 8, 2), (8, 8, 11, 6, 2)], [(0, 1, 6), (0, 10, 4), (0, 5, 0), (1, 9, 1), (1, 2, 3)], 3, 12),
    "damson": ([(7, 10, 4, 4, 1), (8, 10, 11, 3, 1)], [(0, 2, 2), (0, 10, 1), (1, 4, 6), (1, 10, 5), (0, 6, 4), (1, 3, 9)], 4, 12),
    "mango": ([(7, 9, 4, 6, 1), (8, 8, 11, 5, 1)], [(0, 1, 4), (1, 10, 3), (0, 4, 0), (1, 7, 0), (0, 2, 8), (1, 11, 8)], 3, 12),
    "pistachio": ([(7, 11, 3, 7, 2), (8, 10, 12, 6, 2), (7, 7, 6, 4, 2)], [(0, 0, 4), (0, 10, 3), (0, 4, 1), (1, 9, 1), (1, 1, 8)], 3, 12),
    "avocado": ([(7, 9, 5, 6, 1), (8, 7, 10, 4, 1)], [(0, 2, 4), (0, 9, 2), (1, 5, 0), (1, 10, 6), (1, 4, 8), (0, 7, 1)], 2, 12),
    "lime": ([(7, 11, 4, 9, 1), (8, 10, 11, 8, 1), (7, 9, 6, 6, 1)],
             [(0, 2, 7), (1, 4, 4), (0, 9, 6), (1, 10, 4), (0, 6, 3), (1, 12, 9), (0, 4, 9)], 5, 12),
    "carob": ([(7, 10, 3, 6, 2), (8, 9, 12, 5, 2)], [(0, 0, 2), (0, 10, 1), (1, 5, 6), (0, 5, 2)], 4, 11),
    "cornelian_cherry": ([(6, 14, 3, 6, 2), (9, 14, 12, 5, 2), (7, 9, 7, 4, 2)],
                         [(0, 2, 4), (0, 10, 3), (0, 6, 1), (1, 3, 8), (1, 10, 8)], 4, 12),
    "pawpaw": ([(7, 6, 6, 4, 2)], [(0, 1, 3), (0, 9, 2), (0, 3, 7), (0, 8, 7), (1, 6, 1)], 3, 12),
})

DOORS.update({
    # fig: a window cut like a fig leaf, plain boards below
    "fig": _door([P12, "pppp.pp.pppp", "ppp..pp..ppp", "p..p....p..p", "p..........p", "pp........pp", "p..........p",
                  "ppp......ppp", "pppppp.ppppp", P12, "qqqqqqqqqqqq", "cccccccccccc"],
                 ("qqqqqqqqqqq", "ccccccccccc"), ["qqqqqqqqqqqq", "qqqqqqqqqqqq", "cccccccccccc"] * 4),
    # sour cherry: two round peeps like a pair of cherries, crossed braces below
    "sour_cherry": _door([P12, "ppppp44ppppp", "pppp4pp4pppp", "ppp4pppp4ppp", "p..4pppp4..p", "....pppppp..", "....pppp....",
                          "p..pppppp..p", P12, P12, "444444444444", "333333333333"],
                         ("ppppppppppp", "44444444444"),
                         ["5ppppppppp5p", "p5pppppppp5p", "pp5pppppp5pp", "ppp5pppp5ppp", "pppp5pp5pppp", "ppppp55ppppp",
                          "pppp5pp5pppp", "ppp5pppp5ppp", "pp5pppppp5pp", "p5pppppppp5p", "444444444444", "333333333333"]),
    # persimmon: a lattice of nine square panes over two framed panels
    "persimmon": _door([P12] + ["pp..p..p..pp", "pp..p..p..pp", "pppppppppppp"] * 3 + [P12] * 2,
                       ("ppppppppppp", "p5553pp5553"), ["p5ll2pp5ll2p"] * 4 + ["p3222pp3222p", P12, "p5553pp5553p"]
                       + ["p5ll2pp5ll2p"] * 4 + ["p3222pp3222p"]),
    # damson: two pointed lancets
    "damson": _door([P12, "pp.pppppp.pp", "p...pppp...p", "p...pppp...p", "p...pppp...p", "p...pppp...p", "p...pppp...p",
                     "pp44pppp44pp", P12, "pdpdpdpdpdpd", P12, P12],
                    ("ppppppppppp", "pdpdpdpdpdp"), ["pdpdpddpdpdp"] * 5 + ["444444444444", "333333333333"] + ["pdpdpddpdpdp"] * 5),
    # mango: a rising sun fan, then deep raised panel
    "mango": _door([P12, "pppp....pppp", "pp..p..p..pp", "p...p..p...p", "p.p..pp..p.p", "p..p.pp.p..p", "444444444444",
                    "333333333333", P12, "p5555555553p", "p5llllllll2p", "p5llllllll2p"],
                   ("p5llllllll2", "p3222222222"), [P12, "p5555555553p"] + PANEL * 8 + ["p3222222222p", P12]),
    # pistachio: three small ovals stepping down the door
    "pistachio": _door([P12, "pp..pppppppp", "p....ppppppp", "pp..pppppppp", P12, "ppppp..ppppp", "pppp....pppp", "ppppp..ppppp", P12,
                        "pppppppp..pp", "ppppppp....p", "pppppppp..pp"],
                       ("ppppppppppp", "44444444444"), ["pppdppppdppp"] * 12),
    # avocado: one tall oval light
    "avocado": _door([P12, "ppppp..ppppp", "pppp....pppp", "ppp......ppp", "ppp......ppp", "ppp......ppp", "ppp......ppp",
                      "pppp....pppp", "ppppp..ppppp", P12, "qqqqqqqqqqqq", "cccccccccccc"],
                     ("qqqqqqqqqqq", "ccccccccccc"), ["qqqqqqqqqqqq", "qqqqqqqqqqqq", "cccccccccccc"] * 4),
    # lime: a garden trellis of diagonal laths
    "lime": _door([P12, "pp.p.pp.p.pp", "ppp.pppp.ppp", "pp.p.pp.p.pp", "p.ppp..ppp.p", "pp.p.pp.p.pp", "ppp.pppp.ppp", "pp.p.pp.p.pp",
                   "444444444444", P12, P12, P12],
                  ("ppppppppppp", "p5555555553"), ["p5llllllll2p"] * 11 + ["p3222222222p"]),
    # carob: a heavy farm door, two cross rails and a little square peep
    "carob": _door([P12, "555555555555", "333333333333", "pppppppppppp", "pppp....pppp", "pppp....pppp", "pppp....pppp", "pppppppppppp",
                    "pppppppppppp", "555555555555", "333333333333", P12],
                   ("qqqqqqqqqqq", "ccccccccccc"), ["pdpppdpppdpp"] * 4 + ["555555555555", "333333333333"] + ["pdpppdpppdpp"] * 6),
    # cornelian cherry: two diamonds one above the other
    "cornelian_cherry": _door([P12, "ppppp..ppppp", "pppp....pppp", "ppp......ppp", "pppp....pppp", "ppppp..ppppp", "ppppp..ppppp",
                               "pppp....pppp", "ppp......ppp", "pppp....pppp", "ppppp..ppppp", P12],
                              ("ppppppppppp", "44444444444"), ["ppp4pppp4ppp"] * 12),
    # pawpaw: stepped lights widening downwards, like the tree's tiers
    "pawpaw": _door([P12, "ppppp..ppppp", "ppppp..ppppp", P12, "pppp....pppp", "pppp....pppp", P12, "pp........pp", "pp........pp",
                     P12, "444444444444", "333333333333"],
                    ("ppppppppppp", "p5553pp5553"), ["p5dd2pp5dd2p"] * 11 + ["p3222pp3222p"]),
})
TRAPDOORS.update({
    "fig": [P12, "pppp.pp.pppp", "ppp..pp..ppp", "p..p....p..p", "p..........p", "pp........pp", "pp........pp", "p..........p",
            "ppp......ppp", "pppp....pppp", "pppppp.ppppp", P12],
    "sour_cherry": [P12, "p..pppppp..p", "....pppp....", "....pppp....", "p..pppppp..p", P12, P12, "p..pppppp..p", "....pppp....",
                    "....pppp....", "p..pppppp..p", P12],
    "persimmon": [P12] + ["pp..p..p..pp", "pp..p..p..pp", P12] * 3 + [P12] * 2,
    "damson": ["pp.pppppp.pp", "p...pppp...p", "p...pppp...p", "p...pppp...p", "p...pppp...p", "pppppppppppp"] * 2,
    "mango": [P12, "pppp....pppp", "pp..p..p..pp", "p...p..p...p", "p.p..pp..p.p", "p..p.pp.p..p", "p..p.pp.p..p", "p.p..pp..p.p",
              "p...p..p...p", "pp..p..p..pp", "pppp....pppp", P12],
    "pistachio": ["pp..pppppppp", "p....pp..ppp", "pp..pp....pp", "pppppppp..pp", "ppp..ppppppp", "pp....pp..pp", "ppp..pp....p",
                  "pppppppp..pp", "pp..pppppppp", "p....pp..ppp", "pp..pp....pp", "pppppppp..pp"],
    "avocado": [P12, "pppp....pppp", "ppp......ppp", "pp........pp", "pp........pp", "pp........pp", "pp........pp", "pp........pp",
                "pp........pp", "ppp......ppp", "pppp....pppp", P12],
    "lime": ["pp.p.pp.p.pp", "ppp.pppp.ppp", "pp.p.pp.p.pp", "p.ppp..ppp.p"] * 3,
    "carob": ["pdpppdpppdpp", "555555555555", "333333333333", "pdpppdpppdpp", "pppp....pppp", "pppp....pppp", "pppp....pppp",
              "pppp....pppp", "pdpppdpppdpp", "555555555555", "333333333333", "pdpppdpppdpp"],
    "cornelian_cherry": [P12, "pp.pppppp.pp", "p...pppp...p", ".....pp.....", "p...pppp...p", "pp.pppppp.pp", "pp.pppppp.pp",
                         "p...pppp...p", ".....pp.....", "p...pppp...p", "pp.pppppp.pp", P12],
    "pawpaw": [P12, "ppppp..ppppp", "ppppp..ppppp", P12, "pppp....pppp", "pppp....pppp", P12, "pp........pp", "pp........pp", P12,
               "444444444444", "333333333333"],
}
)
ITEM_DOORS.update({
    "fig": _item_door(["pp..pp", "p....p", "......", "p....p", "pp.ppp", "cccccc"], ["qqqqqq", "cccccc", "qqqqqq", "cccccc", "qqqqqq"]),
    "sour_cherry": _item_door(["pppppp", ".pppp.", ".p44p.", "pppppp", "pppppp", "444444"], ["5pppp5", "p5pp5p", "pp55pp", "p5pp5p", "5pppp5"]),
    "persimmon": _item_door(["pppppp", "p.p.p.", "pppppp", "p.p.p.", "pppppp", "p.p.p."], ["5l25l2"] * 4 + ["322322"]),
    "damson": _item_door(["pppppp", "p.pp.p", "p.pp.p", "p.pp.p", "p4pp4p", "pdpdpd"], ["pdppdp", "444444", "pdppdp", "pdppdp", "pdppdp"]),
    "mango": _item_door(["pp..pp", "p.pp.p", ".pppp.", "444444", "pppppp", "5llll2"], ["5llll2"] * 4 + ["322222"]),
    "pistachio": _item_door(["p..ppp", "pppppp", "pp..pp", "pppppp", "ppp..p", "pppppp"], ["pdppdp"] * 5),
    "avocado": _item_door(["pp..pp", "p....p", "p....p", "p....p", "pp..pp", "cccccc"], ["qqqqqq", "cccccc", "qqqqqq", "cccccc", "qqqqqq"]),
    "lime": _item_door(["p.pp.p", "pp..pp", "pp..pp", "p.pp.p", "444444", "pppppp"], ["5llll2"] * 4 + ["322222"]),
    "carob": _item_door(["555555", "pppppp", "pp..pp", "pp..pp", "pppppp", "555555"], ["pdppdp", "555555", "pdppdp", "pdppdp", "pdppdp"]),
    "cornelian_cherry": _item_door(["pp..pp", "p....p", "pp..pp", "pp..pp", "p....p", "pp..pp"], ["p4pp4p"] * 5),
    "pawpaw": _item_door(["pp..pp", "pppppp", "p....p", "pppppp", "......", "444444"], ["5l25l2"] * 4 + ["322322"]),
})


def far_orchard_items():
    """the far orchard's fruit at 16x16: one bold shape each, lit from the upper left, so none is mistaken for another"""
    out = {}
    G, GD = ((150, 200, 90), (60, 110, 40), (90, 150, 56)), ((96, 150, 60), (30, 70, 28), (56, 108, 40))
    # figs: a whole purple fig with its neck and stalk, and a half showing the rosy seeded flesh
    img = new()
    FG = ((204, 152, 190), (146, 80, 132), (106, 50, 104), (68, 28, 72), (38, 14, 44))
    body(img, 10.4, 8.4, 4.2, 5.2, FG, 201, 0.06, 0.65)
    px(img, [(10, 2), (10, 3), (11, 1)], (112, 134, 62))
    for y in (7, 8, 9, 10, 11): put(img, 12 - (y > 9), y, FG[0 if y < 9 else 1])       # a rib down the skin
    body(img, 5.4, 10.8, 4.4, 4.4, FG, 202, 0.0, 0.5)
    for x, y in ellipse(5.4, 11.3, 3.3, 3.3): put(img, x, y, (238, 222, 190))          # pale pith
    for x, y in ellipse(5.4, 11.4, 2.4, 2.4): put(img, x, y, (206, 72, 90) if (x + y) % 2 else (238, 130, 126))
    px(img, [(5, 11), (4, 12), (6, 12)], (250, 206, 130))                                 # seeds
    out["figs"] = img
    # sour cherries: bright translucent red, a trio on long stalks (lighter and longer-stalked than the sweet)
    img = new()
    SC = ((255, 214, 200), (250, 88, 66), (220, 30, 34), (160, 10, 30), (92, 4, 22))
    for x0, y0 in ((3, 10), (8, 12), (13, 9)): line(img, x0, y0, 8, 2, (128, 148, 62))
    for cx, cy, sd in ((3.4, 11.0, 211), (12.8, 10.2, 212), (8.0, 12.8, 213)):
        body(img, cx, cy, 2.7, 2.5, SC, sd)
        put(img, int(cx - 1), int(cy - 1), (255, 238, 232))
    leaf(img, 9, 3, 1, -1, 4, *G)
    out["sour_cherries"] = img
    # persimmon: one big flat-round orange fruit under its four-lobed leathery calyx
    img = new()
    PS = ((255, 220, 140), (250, 154, 36), (232, 112, 16), (176, 72, 10), (104, 38, 6))
    body(img, 8.0, 9.6, 6.6, 5.4, PS, 221)
    for x, y in ((4, 4), (5, 4), (5, 5), (6, 5), (7, 4), (8, 4), (7, 5), (8, 5), (9, 5), (10, 4), (11, 4), (10, 5), (7, 6), (8, 6), (6, 6), (12, 3), (3, 3)):
        put(img, x, y, (128, 138, 62) if y < 5 else (90, 100, 44))
    px(img, [(8, 3), (8, 2)], STALK)
    px(img, [(4, 8), (5, 7), (4, 9)], (255, 232, 170))
    out["persimmons"] = img
    # damsons: three small oval blue-black plums with a pale bloom on the shoulder
    img = new()
    DM = ((190, 200, 236), (104, 100, 166), (64, 52, 116), (38, 26, 76), (18, 12, 42))
    for cx, cy, sd in ((11.0, 6.4, 231), (4.8, 8.8, 232), (10.0, 11.8, 233)):
        body(img, cx, cy, 2.8, 3.6, DM, sd)
        px(img, [(int(cx - 2), int(cy - 1)), (int(cx - 1), int(cy - 2))], (150, 162, 210))
    line(img, 5, 5, 8, 1, STALK); line(img, 11, 3, 8, 1, STALK)
    leaf(img, 8, 2, -1, -1, 4, *GD)
    out["damsons"] = img
    # mango: a big leaning kidney, green at the stalk through gold to a red cheek
    img = new()
    MG = ((255, 240, 150), (254, 200, 50), (240, 160, 30), (180, 104, 20), (108, 56, 12))
    body(img, 8.4, 8.2, 5.0, 5.4, MG, 241)
    body(img, 6.6, 10.6, 4.4, 4.0, MG, 242)
    for x, y in ellipse(10.8, 8.4, 3.2, 4.2):   # the red cheek, in two soft rings
        if img.getpixel((x, y))[:3] in MG[1:3]:
            put(img, x, y, (222, 70, 40) if math.hypot(x + 0.5 - 11.6, y + 0.5 - 8.4) < 2.4 else (242, 124, 36))
    for x, y in ellipse(7.0, 4.6, 2.2, 1.8):
        if img.getpixel((x, y))[:3] in MG[1:3]: put(img, x, y, (152, 178, 56))
    px(img, [(8, 2), (8, 1)], STALK)
    leaf(img, 9, 3, 1, -1, 5, *GD)
    px(img, [(5, 8), (5, 9), (6, 7)], (255, 250, 200))
    out["mangoes"] = img
    # pistachios: two tan shells gaping along their length, the green kernel showing, and one nut in its rosy husk
    img = new()
    P = dict(o=(92, 70, 44), d=(170, 138, 94), t=(214, 188, 140), h=(248, 232, 196), g=(130, 170, 54), G=(182, 210, 90),
             v=(120, 70, 100), r=(188, 92, 84), R=(232, 146, 122), W=(252, 204, 180), k=(104, 44, 44), s=STALK)
    stamp(img, ["................", "...........ss...", "..........ks....", ".........kRRk...", "....oo..kRWRrk..", "...ohto.kRRRrk..",
                "..ohtGgokrRrrk..", "..ohtGgdokrrk...", ".ohtGggtdokk....", ".ohtGgvtdo.oo...", ".ohtGvtddoohto..", ".ohttttddohtGto.",
                "..ottddddohtGgdo", "...oddddohtGgtdo", "....oooo.ohtttdo", "..........oddoo."], 0, 0, P, wrap=False)
    out["pistachios"] = img
    # avocado: a halved one, pale green-gold flesh round the big brown stone, and a whole dark pear behind
    img = new()
    SK = ((132, 150, 80), (84, 100, 46), (60, 74, 34), (38, 48, 24), (20, 28, 12))
    body(img, 11.0, 7.4, 3.8, 5.6, SK, 261, 0.25, 0.55)
    body(img, 6.2, 9.2, 5.2, 6.2, SK, 262, 0.1, 0.55)
    for x, y in ellipse(6.2, 9.4, 4.0, 5.0):
        if y < 6 and abs(x + 0.5 - 6.2) > 1.6 + (y - 4) * 0.8: continue
        d = math.hypot((x + 0.5 - 6.2) / 4.0, (y + 0.5 - 9.4) / 5.0)
        put(img, x, y, (236, 236, 150) if d < 0.6 else (198, 214, 100) if d < 0.85 else (132, 168, 62))
    body(img, 6.2, 10.8, 2.3, 2.4, ((214, 162, 112), (168, 112, 70), (130, 80, 46), (96, 56, 32), (70, 40, 22)), 263)
    put(img, 5, 9, (242, 208, 166))
    px(img, [(11, 1), (11, 2)], STALK)
    out["avocados"] = img
    # limes: a whole lime and a slice with its wheel of segments
    img = new()
    LM = ((240, 252, 164), (180, 218, 56), (140, 186, 34), (98, 142, 22), (58, 92, 12))
    body(img, 10.2, 6.6, 4.6, 4.4, LM, 271, 0.1)
    px(img, [(14, 4), (15, 4)], LM[3])
    for x, y in ellipse(6.0, 10.6, 5.2, 5.0): put(img, x, y, (96, 144, 26))
    for x, y in ellipse(6.0, 10.6, 4.2, 4.0): put(img, x, y, (240, 250, 206))
    for x, y in ellipse(6.0, 10.6, 3.2, 3.0): put(img, x, y, (188, 224, 82))
    for x, y in ((6, 8), (6, 9), (6, 11), (6, 12), (6, 13), (3, 10), (4, 10), (5, 10), (7, 10), (8, 10), (6, 10)): put(img, x, y, (240, 250, 206))
    put(img, 8, 4, (255, 255, 220))
    out["limes"] = img
    # carob pods: two long flat dark-brown pods, curved, each seed a swelling
    img = new()
    C = dict(o=(36, 16, 8), d=(72, 38, 22), m=(112, 64, 36), l=(154, 98, 56), h=(200, 146, 92), s=(110, 130, 56))
    rows = ["................", ".........ss.....", "........os......", "......oolhoo....", ".....ohlmddo....", "....olmmdooo....",
            "...ohlmdooolhoo.", "...olmdo.ohlmddo", "..ohlmo.olmmdoo.", "..olmdo.ohmddo..", ".ohlmo..olmdo...", ".olmdo.ohlmo....",
            ".ohmdo.olmdo....", "..omdoohlmo.....", "...oo.oldo......", ".......oo......."]
    stamp(img, rows, 0, 0, C, wrap=False)
    out["carobs"] = img
    # cornelian cherries: glossy scarlet long drops in a bunch on short stalks
    img = new()
    CN = ((255, 196, 180), (240, 56, 48), (196, 14, 34), (128, 4, 32), (70, 0, 22))
    for x0, y0 in ((4, 6), (8, 8), (12, 6)): line(img, x0, y0, 8, 2, (112, 122, 52))
    for cx, cy, sd in ((3.8, 9.0, 281), (12.0, 9.2, 282), (8.0, 11.6, 283)):
        body(img, cx, cy, 2.4, 3.6, CN, sd)
        px(img, [(int(cx - 1), int(cy - 2)), (int(cx - 1), int(cy - 1))], (255, 206, 196))
        put(img, int(cx), int(cy + 3), (90, 40, 20))
    leaf(img, 8, 3, 1, -1, 4, *G)
    leaf(img, 7, 3, -1, -1, 4, *G)
    out["cornelian_cherries"] = img
    # pawpaws: two fat yellow-green oblong fruits freckled brown, one cut to the custard and black seeds
    img = new()
    PW = ((244, 244, 168), (198, 204, 88), (164, 172, 64), (112, 116, 42), (68, 70, 24))
    body(img, 10.8, 7.2, 3.6, 5.6, PW, 291, 0.12)
    body(img, 6.0, 9.8, 4.6, 5.6, PW, 292, 0.04)
    for x, y in ellipse(6.0, 9.9, 3.4, 4.4):
        put(img, x, y, (255, 224, 122) if math.hypot(x + 0.5 - 6.0, y + 0.5 - 9.9) < 2.6 else (250, 240, 170))
    for x, y in ((5, 8), (7, 9), (5, 11), (6, 12)):
        put(img, x, y, (58, 30, 16)); put(img, x, y - 1, (140, 88, 46))
    px(img, [(12, 9), (11, 11), (10, 4)], (120, 90, 40))
    px(img, [(9, 2), (9, 1), (10, 0)], STALK)
    out["pawpaws"] = img
    for name, im in out.items(): save(im, f"item/{name}.png")


# ------------------------------------------------------------------ assemble
_rims = {}
def rim(name, x, y): return _rims[name].getpixel((x, y))[:3]

written = []
def save(img, rel):
    path = os.path.join(out, rel); img.save(path); written.append((rel, img))

# ------------------------------------------------------------------ muted wood style (chestnut was the approved model)
# middle plank tone per wood, close to vanilla in strength and far enough apart to tell them from each other
MUTED = dict(
    aspen=(188, 178, 148), alder=(158, 104, 72), beech=(178, 142, 112), linden=(200, 184, 140), willow=(176, 164, 134),
    ash=(206, 196, 170), hazel=(168, 128, 100), pine=(184, 142, 92), yew=(156, 88, 60), wild_apple=(156, 114, 90),
    pear=(184, 138, 116), medlar=(134, 96, 76), sweet_cherry=(152, 90, 66), plum=(132, 80, 70), lemon=(204, 186, 128),
    clementine=(196, 162, 106), bitter_orange=(184, 166, 118), walnut=(108, 80, 60), chestnut=(146, 118, 79),
    quince=(188, 154, 118), peach=(170, 112, 88), apricot=(178, 122, 78), almond=(188, 162, 128),
    pomegranate=(170, 140, 98), mulberry=(164, 128, 70), rowan=(182, 148, 128), bird_cherry=(170, 142, 102),
    olive=(168, 146, 104), date_palm=(174, 146, 102), fig=(180, 164, 126), sour_cherry=(162, 112, 98), persimmon=(112, 86, 82),
    damson=(122, 80, 96), mango=(178, 134, 78), pistachio=(160, 140, 80), avocado=(182, 132, 112), lime=(196, 194, 132),
    carob=(124, 76, 62), cornelian_cherry=(186, 132, 108), pawpaw=(148, 148, 108))
for _n, _c in MUTED.items():
    SPECIES[_n]["wood"] = [shade(_c, f) for f in (0.51, 0.65, 0.79, 0.9, 1.0, 1.09, 1.18)]
# these had black iron bars or studs on their doors: wood instead
for _n in ("chestnut", "olive", "bitter_orange", "pomegranate", "peach"):
    SPECIES[_n]["metal"] = (SPECIES[_n]["wood"][1], SPECIES[_n]["wood"][2])

# board heights (gap included) per wood: what tells planks apart besides the colour
NARROW, WIDE, MIXED = (4, 4, 4, 4), (8, 8), (5, 3, 5, 3)
BOARDS = {n: WIDE for n in ("walnut", "ash", "linden", "yew", "mulberry", "beech", "plum", "fig", "carob", "pawpaw")}
BOARDS.update({n: MIXED for n in ("pine", "wild_apple", "pear", "quince", "willow", "apricot", "almond", "olive", "alder", "persimmon", "pistachio", "mango")})
KNOTTY = ("pine", "yew", "wild_apple", "walnut", "olive", "fig", "carob", "cornelian_cherry")

def muted_planks(name, p):
    W = p["wood"]; r = random.Random(name + "_planks"); img = new(); y = 0
    joints = [11, 4, 14, 7] if name == "chestnut" else [(r.randrange(16) + 7 * i) % 16 for i in range(4)]
    for k, h in enumerate(BOARDS.get(name, NARROW)):
        for a in range(h - 1):
            base, tone, left = 3 + (k + len(name)) % 2, 0, 0
            for x in range(16):
                if not left: tone, left = base + r.choice((-1, 0, 0, 0, 1)), r.randint(2, 5)
                left -= 1
                put(img, x, y + a, W[tone])
        for x in range(16): put(img, x, y + h - 1, W[1])
        for d in range(h - 1): put(img, joints[k], y + d, W[1]); put(img, joints[k] + 1, y + d, W[5])
        if name in KNOTTY and k % 2 == 0:
            x = joints[k] + 7
            put(img, x, y + 1, W[1]); put(img, x + 1, y + 1, W[2]); put(img, x - 1, y + 1, W[5])
        y += h
    return img

def muted_log_top(name, p):
    W = p["wood"]; img = new()
    for y in range(16):
        for x in range(16):
            dx, dy = x - 7.5, y - 7.5
            d = math.hypot(dx, dy) * 0.45 + max(abs(dx), abs(dy)) * 0.55
            put(img, x, y, rim(name, x, y) if max(abs(dx), abs(dy)) > 6.6 else W[3 if int(d) % 2 else 5])
    for x, y in ((8, 8), (7, 7), (8, 7), (7, 8)): put(img, x, y, W[2])
    if name == "chestnut":     # its drying check, as approved
        for x, y in ((9, 6), (10, 5), (11, 4), (6, 9), (5, 10)): put(img, x, y, W[1])
    return img

def furrowed(seed, b, ridges, slant, wob):
    """thick ridges between deep furrows; slant = ridge widths moved sideways per tile, so it still tiles"""
    r = random.Random(seed); img = new(); period = 16 / ridges
    for y in range(16):
        for x in range(16):
            u = (x - y * slant * period / 16 + wob * math.sin(y * math.pi / 8 + x // 5)) % period / period
            tone = 0 if u < 0.17 else 1 if u < 0.3 else 5 if u < 0.45 else 4 if u < 0.68 else 3 if u < 0.86 else 2
            if tone > 1: tone = max(2, min(5, tone + r.choice((-1, 0, 0, 0, 0, 1))))
            put(img, x, y, b[tone])
    return img

def calm(b, k=0.4):
    """the same bark ramp with less contrast"""
    mean = tuple(sum(c[i] for c in b) // len(b) for i in range(3))
    return [mix(c, mean, k) for c in b]

def calm_cherry(name, p):
    b = calm(p["bark"], 0.3); img = smooth_bark(name, b, 0.2, 0.85)
    return dashes(img, name + "_calm", 6, {1: b[5], 2: b[0]}, 5)

def calm_olive(p):
    b = calm(p["bark"], 0.25); img = smooth_bark("olive", b, 0.4, 0.95)
    for x0, amp, ph in ((3, 1.2, 0.0), (11, 1.6, 2.5)):
        for y in range(16):
            x = x0 + round(amp * math.sin(2 * math.pi * y / 16 + ph))
            put(img, x, y, b[0]); put(img, x + 1, y, b[1]); put(img, x - 1, y, b[5])
    return img

BARK.update({
    "chestnut": lambda p: furrowed("chestnut", p["bark"], 3, 1, 0.6),
    "walnut": lambda p: furrowed("walnut", calm(p["bark"], 0.25), 4, 0, 0.9),
    "peach": lambda p: calm_cherry("peach", p), "sweet_cherry": lambda p: calm_cherry("sweet_cherry", p),
    "olive": calm_olive,
    "quince": lambda p: plates("quince_calm", calm(p["bark"]), 10, 0.6, 0.36, (1.8, 2.6)),
    "date_palm": lambda p: bark_date_palm(dict(p, bark=calm(p["bark"], 0.3))),
})

# chestnut's door and trapdoor as approved: framed boards with wooden pegs
def _framed(p):
    W = p["wood"]; r = random.Random("chestnut_frame"); img = new()
    for x in range(16):
        base, tone, left = r.choice((3, 4, 4)), 0, 0
        for y in range(16):
            if not left: tone, left = base + r.choice((-1, 0, 0, 0, 1)), r.randint(2, 5)
            left -= 1
            put(img, x, y, W[tone])
    for x in (5, 10, 0, 15):
        for y in range(16): put(img, x, y, W[1 if x in (5, 10) else 2])
    return img

def _rail(img, W, y):
    for x in range(1, 15): put(img, x, y, W[5]); put(img, x, y + 1, W[3]); put(img, x, y + 2, W[1])
    for x in (2, 13): put(img, x, y + 1, W[0])

def chestnut_joinery(p):
    W = p["wood"]; top, bot, trap = _framed(p), _framed(p), _framed(p)
    for x in range(16): put(top, x, 0, W[2]); put(bot, x, 15, W[2]); put(trap, x, 0, W[2]); put(trap, x, 15, W[2])
    for img, y in ((top, 1), (top, 12), (bot, 0), (bot, 11), (trap, 1), (trap, 12)): _rail(img, W, y)
    for y in range(3, 12):
        for x in range(5, 11):
            put(top, x, y, W[1] if x == 5 or y == 3 else W[6])
    for y in range(4, 11):
        for x in range(6, 10): top.putpixel((x, y), (0, 0, 0, 0))
    for y in range(5, 11):
        for x in (2, 3, 12, 13): trap.putpixel((x, y), (0, 0, 0, 0))
    return top, bot, trap

for name, p in SPECIES.items():
    bark = BARK[name](p); _rims[name] = bark
    save(bark, f"block/{name}_log.png")
    save(palm_top(p) if name == "date_palm" else muted_log_top(name, p) if name in MUTED else recolour_planks(name, "oak_log_top", p), f"block/{name}_log_top.png")
    strip = stripped_side(p)
    if name == "beech": flecks(strip, p, "beechs", 14)
    if name == "olive": figure(strip, p, "olives", (3, 10))
    if name == "date_palm": fibres(strip, "palms", True)
    save(strip, f"block/stripped_{name}_log.png")
    _rims[name] = strip
    save(muted_log_top(name, p) if name in MUTED else recolour_planks(name, "stripped_oak_log_top", p), f"block/stripped_{name}_log_top.png")
    planks = muted_planks(name, p) if name in MUTED else recolour_planks(name, "oak_planks", p)
    if name == "beech": flecks(planks, p, "beechp", 10)
    if name == "olive": figure(planks, p, "olivep", (2, 6, 13))
    if name == "date_palm": fibres(planks, "palmp", False)
    save(planks, f"block/{name}_planks.png")
    if name in fruit_leaves.SPECIES:   # fruit trees: scripts/fruit_leaves.py
        for key, img in fruit_leaves.textures(name).items(): save(img, f"block/{name}_leaves{key}.png")
    elif name == "date_palm":
        save(palm_frond(p), f"block/{name}_leaves.png")
        for key, img in palm_crown(p).items(): save(img, f"block/{name}_leaves{key}.png")
    else: save(leaves(name, p), f"block/{name}_leaves.png")
    save(SAPLING_FN.get(name, sapling)(name, p), f"block/{name}_sapling.png")
    top_rows, bottom_rows = DOORS[name]
    top, bot, trap = chestnut_joinery(p) if name == "chestnut" else (paint(top_rows, p, planks), paint(bottom_rows, p, planks), trapdoor(name, p, planks))
    save(top, f"block/{name}_door_top.png")
    save(bot, f"block/{name}_door_bottom.png")
    save(trap, f"block/{name}_trapdoor.png")
    save(item_door(name, p, planks), f"item/{name}_door.png")
# the grafted apple (Trees.APPLE_LEAVES / APPLE_SAPLING): wild apple wood, fresher leaves, red apples, a raffia graft tie on the sapling
apple = dict(SPECIES["wild_apple"], leaf=dict(D=(34, 66, 26), S=(50, 90, 34), M=(70, 118, 46), L=(96, 146, 60), H=(140, 180, 90)))
for key, img in fruit_leaves.textures("apple").items(): save(img, f"block/apple_leaves{key}.png")
img = sapling("apple", apple)
for x, y, c in ((7, 11, (222, 196, 120)), (8, 11, (176, 150, 92)), (7, 12, (196, 170, 104))): put(img, x, y, c)
save(img, "block/apple_sapling.png")
save(flowering_moonwood_leaves(SPECIES["moonwood"]), "block/flowering_moonwood_leaves.png")
# their full-bright overlays (gen_trees.py models): only the glints and blossoms, so those shine at night
GLOW_PX = {SPECIES["moonwood"]["leaf"]["g"], (255, 236, 190), (255, 255, 250)}
for nm in ("moonwood_leaves", "flowering_moonwood_leaves"):
    src_img = Image.open(os.path.join(out, f"block/{nm}.png")).convert("RGBA"); glow = new()
    for yy in range(16):
        for xx in range(16):
            c = src_img.getpixel((xx, yy))
            if c[3] and c[:3] in GLOW_PX: glow.putpixel((xx, yy), c)
    save(glow, f"block/{nm}_glow.png")
extras()
orchard_items()
far_orchard_items()

if prev:
    S, per = 8, 11
    sheet = Image.new("RGBA", (per * (16 * S + 8) + 8, -(-len(written) // per) * (16 * S + 8) + 8), (118, 118, 118, 255))
    for i, (rel, img) in enumerate(written):
        big = img.resize((16 * S, 16 * S), Image.NEAREST)
        sheet.paste(big, (8 + (i % per) * (16 * S + 8), 8 + (i // per) * (16 * S + 8)), big)
    sheet.save(prev)
print(f"ok, {len(written)} textures")
