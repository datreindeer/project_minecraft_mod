"""The second round of berry bushes (docs/fruit-visuals-plan.md, step 4): their leaf shapes, leaf and fruit colours, fruit
sprites and item pictures (used by gen_flora_textures.py), and the Prickly Pear's cactus textures and models (which is no
leafy bush; gen_flora.py writes its models with cactus_models)."""
import random


def leaf(*rows):
    """A leaf shape from rows of digits: (dx, dy, steps darker than the leaf's own tone), as LEAVES."""
    return [(x, y, int(c)) for y, row in enumerate(rows) for x, c in enumerate(row) if c != "."]


LEAVES = {
    "hawthorn": leaf("00.1.", ".0011", "00121", ".11.2", "0.123", "...3."),  # deeply cut lobes
    "saskatoon": leaf(".0.0.", "00101", ".0102", "0012.", ".1.23"),  # oval, toothed, a midrib
    "aronia": leaf(".001.", "00021", "00211", ".2112", "..23."),  # glossy, broad at the tip
    "honeyberry": leaf("000..", "01110", ".22211", "...221"),  # long soft oblong
    "salmonberry": leaf("..000..", "..011..", "00.13.00", "0113.112", ".12312.", "....3..."),  # three sharp leaflets
    "dewberry": leaf(".00..", ".013.", "01301", "112.12"),  # small trefoil
    "goji": leaf("0...", "10..", ".10.", "..21", "...2"),  # thin lance
    "mahonia": leaf("0.0.0", ".0011", "00121", ".0112", "0.2.3"),  # holly leaflet, spine points
    "nightshade": leaf("00....", "00311.", ".01311", "..1132", "..1223", "....33"),  # big pointed ovate
    "snowberry": leaf(".00.", "0011", "0112", ".12."),  # small round
}

# ---------------------------------------------------------------- fruit sprites
# h b s: highlight, body, shadow of the stage's colour; P p c: petal, petal shade, flower centre; k: dark eye; g: pale green
# calyx; t: stalk. The sprite hangs from the twig tip.
_HAWS = [".t.t.t.", "hbtthbt", "bkshbks", ".hbbks.", ".bkshb.", "....bk."]
_SPRAY = [".P...P.", "PcP.PcP", ".P.P.P.", "..PcP..", "...p.t."]
_POME = ["...t...", "hb.t.hb", "bk.thbk", ".hb.bs.", ".bkt...", "..hb...", "..bk..."]
_UMBEL = ["...t...", ".t.t.t.", "hbthbth", "bsbbsbb", ".hbthb.", ".bs.bs."]
_PAIR = ["..tt..", ".t..t.", "hb..hb", "hb..hb", "bb..bb", "bs..bs", ".s...s"]
_TUBES = ["..tt..", ".t..t.", "PP..PP", "Pp..Pp", ".p...p", ".c...c"]
_AGG = ["..g.g.", ".gggg.", ".hbhb.", "hbsbsb", "bhbhbs", ".bsbs.", "..ss.."]
_ROSE = ["..PP..", ".PPpP.", "PPccPP", "PpccPp", ".PppP.", "..pP.."]
_DEW = ["..g..", ".hbh.", "hbsbs", "bhbhs", ".sbs."]
_DEWFLOWER = [".PP..", "PPPPp", "PPcPp", ".PPp.", "..p.."]
_DROPS = ["t....t", "g.t..g", "h.g.ht", "b.h.bg", "s.b.bh", "..b..b", "..s..s"]
_STARS = [".P....", "PcP...", ".P..P.", "...PcP", "....P."]
_GRAPES = ["..t...", ".hbhb.", "hbsbsb", "bshbhs", ".bsbs.", "..hbs.", "..bs.."]
_SPIKE = ["P..P..", "Pc.Pc.", "pPPPpP", ".pPcp.", "..pP..", "..t..."]
_BLACK = ["...t...", ".gggtg.", "g.hbbg.", ".hwbbs.", ".bbbbs.", "..sss.."]
_BLACK2 = ["g.t.g", ".gtg.", ".hbg.", ".bbs.", "g...g"]
_BELL = ["..t...", ".PPp..", "PPPPp.", "PpPpp.", "P.c.p."]
_WHITES = ["..t.hhb.", ".t..hbbs", "hhbt.bsk", "hbbs.hhb", "bbss.hbs", ".ss..bs."]
_WHITEG = [".t..hb", "hbt.bs", "bs.hb.", "...bs."]
_PINKS = [".t..t.", "PP..PP", "Pc..pc", ".p...."]

LEAF_SHAPE = {}
THICKETS = {}


def kind(name, shape, leaf_cols, flower, unripe, ripe, bark, seed, sprites, **more):
    """leaf [highlight, light, mid, dark, shadow]; flower [petal, shade, centre]; unripe and ripe [shadow, body, highlight]."""
    LEAF_SHAPE[name] = shape
    THICKETS[name] = dict(leaf=leaf_cols.split(), flower=flower.split(), unripe=unripe.split(), ripe=ripe.split(), bark=bark.split(),
                          seed=seed, sprites=dict(zip((1, 2, 3), sprites)), style="sprite", fruit="sprite", soft=True,
                          **{"clump": (1.8, 2.8), "stretch": (1.0, 1.0), "coverage": 0.76, "bunches": 5, **more})


def _small(rows):
    return rows[:4]


kind("hawthorn", "hawthorn", "a8cc5c 7aa83a 588a2c 3c6a22 263f16", "fdfaf2 e2ddd0 d0607c", "5a7a22 9ab04a d4dc84",
     "5c060a b01418 f4644c", "3a2a22 5e4636 8a6e58", 163, (_SPRAY, _POME[1:6], _HAWS), thorny=True)
kind("saskatoon", "saskatoon", "b4d89a 86b470 649452 467440 2c4e2a", "ffffff dce4e8 e8c850", "7a2838 b84a5c e89aa0",
     "241846 5a3c92 b4a0e4", "3c2a24 5a4036 7c6052", 177, (_SPRAY, _POME, _POME), gap=34)
kind("aronia", "aronia", "9ed070 5c9e3a 3c7c2a 285c22 183a18", "ffffff e6dce0 d8506a", "4a6a20 84a03c c0d478",
     "0a060e 241a2a b8a8c8", "2e2422 4c3a36 9a4438", 189, (_SPRAY, _UMBEL, _UMBEL), gap=34)
kind("honeyberry", "honeyberry", "c2d4a4 98b47c 77935e 577246 394c30", "f8f0a8 d8c870 b09030", "4a7a34 8ab460 cce49c",
     "22306a 4a66b0 bcd4f4", "54402e 76604a a08a70", 201, (_TUBES, [r for r in _PAIR if r != "hb..hb"], _PAIR), bunches=6)
kind("salmonberry", "salmonberry", "c6ea82 92c84c 6ca434 4a8026 2e5618", "ee3c8c b41c60 ffd040", "6a8a26 a8c04a dce88c",
     "c04408 f88418 ffd070", "4a2c1c 784a2a a46c3c", 213, (_ROSE, _DEW, _AGG), bunches=4, gap=40, thorny=True)
kind("dewberry", "dewberry", "9cc47a 6e9e56 50803e 36602e 20401e", "ffffff dce0dc e0d060", "8a2c2a c04a3a ec9880",
     "0e1024 2e3466 98a8d8", "4a1e26 76303c 9c4c52", 225, (_DEWFLOWER, _small(_DEW), _DEW), low=True, trail=3, bunches=6,
     gap=30)
kind("goji", "goji", "c0d2b0 96b08c 74906e 556e54 384a3a", "b478e0 7c48b0 f4e070", "7a6a18 c4a824 ece070",
     "a01004 ec3c10 ffa060", "6a5a40 92805c bcaa84", 237, (_STARS, [r for r in _DROPS[:5]], _DROPS), coverage=0.62, canes=2,
     bunches=5, gap=32)
kind("mahonia", "mahonia", "86b66a 4a8440 30662e 204c24 123018", "ffe830 e0b008 c88000", "5a7a2c 90ac50 c8dc90",
     "182458 3c58a4 b0c8ee", "5a3a22 80582e a87c44", 249, (_SPIKE, _GRAPES[:5], _GRAPES), evergreen=True,
     winter="c87a50 964830 743624 52281c 301810".split(), bunches=4, gap=36, thorny=True)
kind("deadly_nightshade", "nightshade", "94b066 688a48 4e6e38 38542c 22361e", "b46488 783a60 e0dc98", "4c7420 82ac34 d4e878",
     "060408 181020 8c7ca8", "3c2838 5c3c50 7e586c", 261, (_BELL, _BLACK2, _BLACK), bunches=4, gap=42,
     calyx="a8cc64")
kind("snowberry", "snowberry", "a6cc94 7cac70 5c8e56 427040 2a4c2c", "f4a8bc d0708c fff0d0", "8ab468 c4dca0 eef8dc",
     "a8b4b8 e4ece8 ffffff", "5a3e2a 80603e a8865c", 273, (_PINKS, _WHITEG, _WHITES), bunches=5, gap=36)


def draw_sprite(px, p, x, y, stage):
    """One flower or fruit cluster with its stalk at (x, y), kept inside the tile (the two layouts share its border), with
    its shadow on the leaves below and to the right so it stands out."""
    rows = p["sprites"][stage]
    w, h = max(map(len, rows)), len(rows)
    x0, y0 = max(0, min(16 - w, x - w // 2)), max(0, min(16 - h - 1, y))
    col = p["unripe" if stage == 2 else "ripe"]
    pal = {"h": col[2], "b": col[1], "s": col[0], "P": p["flower"][0], "p": p["flower"][1], "c": p["flower"][2], "k": "2a1410",
           "g": p.get("calyx", p["leaf"][0]), "t": p["bark"][2], "w": "e4dcf4"}
    cells = {(x0 + i, y0 + j): pal[c] for j, row in enumerate(rows) for i, c in enumerate(row) if c != "."}
    for cx, cy in cells:
        for q in ((cx, cy + 1), (cx + 1, cy + 1)):
            if q not in cells and q[0] < 16 and q[1] < 16 and px.get(q) in p["leaf"]:
                px[q] = p["leaf"][4]
    px.update(cells)


# ---------------------------------------------------------------- items
def _item(pal, *rows):
    return dict(pal=dict(zip(pal.split()[::2], pal.split()[1::2])), rows=list(rows))


ITEMS = {
    "haws": _item("A f4785c B c01c1c C 901014 D 580608 k 2a1410 s 6e5038 g 588a2c G a8cc5c",
                  "................", ".........Gg.....", "........GggG....", ".......s..g.....", "......s.........",
                  "...s..s..s......", "....s.s.s.......", "..ABBCsABBC.....", "..BBBCDBBBCD....", "..CBkDABCkDBC...",
                  "...CDABBBCBBCD..", ".....BBBCDCkD...", ".....CBkD.DD....", "......CD........", "................",
                  "................"),
    "saskatoon_berries": _item("A b4a0e4 B 6a4aa4 C 46307a D 241846 E c04a6c F 8a2848 k 180c24 s 6e5044 g 649452 G b4d89a",
                               "................", "..........Gg....", ".........GggG...", "........s.g.....",
                               ".......s........", "....ssss.ss.....", "...s..s....s....", "..ABBs.....EFF..",
                               "..BBCC..ABBsFFF.", "..CkDD..BBCC....", "...DD...CkDD....", ".....ABBsDD.....",
                               ".....BBCC.......", ".....CkDD.......", "......DD........", "................"),
    "aronia_berries": _item("A b8a8c8 B 3a2c44 C 241a2a D 0c0810 s a83c30 S 701c1c g 3c7c2a G 9ed070",
                            "................", "........Gg......", ".......GggG.....", "........sg......", "........s.......",
                            ".....s..s..s....", "......s.s.s.....", "...s...sss...s..", "..ABCs.ABCs.ABC.", "..BCCD.BCCD.BCD.",
                            "..CDDD.CDDD.CDD.", "....ABCsABCs....", "....BCCDBCCD....", "....CDDDCDDD....", "................",
                            "................"),
    "honeyberries": _item("A d0e4fc B 6a86c8 C 46609c D 22306a s 76604a g 77935e G c2d4a4",
                          "................", "..GGg...........", "..gGGgs.........", "....ggs.........", ".......s...gg...",
                          "......s.s..gGg..", "....ABs..ABsgGG.", "....BBC..BBC....", "...ABBC..ABBC...", "...BBCD..BBCD...",
                          "...BBCD..BBCD...", "...BCDD..BCDD...", "....CD....CD....", ".....D.....D....", "................",
                          "................"),
    "salmonberries": _item("A ffe090 B fca028 C e06408 D a83806 g 6ca434 G c6ea82 d 4a8026 s 784a2a",
                           "................", ".......s........", "......s.........", "....Gg.sg.G.....", ".....GggggG.....",
                           "....ggABggABd...", "...ABDCDABCDAB..", "...CDABBCDAACD..", "..ABDCCDABBCDAB.", "..CDABDABCCDBCD.",
                           "...BCDCBCDABCD..", "...CDABDABBCD...", "....BCDCBCDD....", ".....CDDCDD.....", ".......DD.......",
                           "................"),
    "dewberries": _item("A b8c6ec B 4a548c C 2e3466 D 10122a g 50803e G 9cc47a t 9c4c52",
                        "................", "................", "....t.....Gg....", ".....t...Gg.....", ".....gtGgt......",
                        "....ggGt.t......", "....ABgg..Gg....", "...ABCDAB.ABg...", "...CDABCDABCDAB.", "..ABDCDABCDABCD.",
                        "..CDABDCDDCDABD.", "...CDABD...BCDD.", ".....CDD...CDD..", "................", "................",
                        "................"),
    "goji_berries": _item("A ffa060 B ee4210 C b82004 D 701000 s 92805c g 74906e G c0d2b0",
                          "................", "..........gG....", ".........sgGG...", "......sss.......", "....ss...s......",
                          "...s..s...s.....", "..gs..s...sg....", "..AB..AB..AB....", "..AB..AB..BC....", "..BC..BB..BC.g..",
                          "..BC..BC..CD.s..", "..CD..BC.....AB.", "......CD.....BC.", ".............BC.", ".............CD.",
                          "................"),
    "mahonia_berries": _item("A c4d8f8 B 5470b8 C 36488c D 182050 s 80582e g 30662e G 86b66a y c8b040",
                             "................", ".......s...G.G..", "......sgGgGggg..", ".....s..gggGg...", "....ABBsABB.....",
                             "...ABBCDBBCD....", "...BBCCDBCCDAB..", "...CCDAB.DDABBC.", "....ABBCDABBCCD.", "....BBCCDBBCDD..",
                             ".....CDDABCDD...", "......ABBCD.....", "......BBCD......", ".......CD.......", "................",
                             "................"),
    "prickly_pears": _item("A f880b0 B d42870 C a01458 D 620838 y f0d868 k 501028 g 6c9c48",
                           "................", "................", "........kkk.....", ".......BkyykC...", "......ABkkkBCD..",
                           "......ABByBBCD..", "..kkk.AyBBBByD..", ".BkykCABBBBBCD..", "ABkkBCDAyBByCD..", "ABByBCDABBBBCD..",
                           "AyBBByDCBBCCD...", "ABBBBCD.CCDD....", "AByBCCD..DD.....", ".BBBCDD.........", "..CCDD..........",
                           "................"),
    "nightshade_berries": _item("A d8d0f0 B 302040 C 1a1024 D 08040c g 90b050 G c4dc80 d 4e6e38 s 5c3c50",
                                "................", "........s.......", ".......s........", "..G....s....G...", "..gG..GsG..Gg...",
                                "...ggGgggGgg....", ".....dgggd......", "...G.BBCCD..G...", "...gBAABCCDgg...", "...dBABBCCCDd...",
                                "....BBBBCCCD....", "....CBBCCCDD....", ".....CCCCDD.....", "...g..DDDD..g...", "..G..........G..",
                                "................"),
    "snowberries": _item("A ffffff B eef4f0 C ccd8d8 D 98a8ac k 3a3228 s 80603e g 5c8e56 G a6cc94",
                         "................", ".........Gg.....", "........GggG....", ".......s.gg.....", "......s...ABB...",
                         "..ABBCs..ABBBC..", ".ABBBBCs.BBBCD..", ".ABBBCC.sCBCkD..", ".BBBCCD.ABCDD...", ".CBCCkDABBBC....",
                         "..CDDD.ABBCCD...", ".......BBCCCD...", ".......CCCkD....", "........DDD.....", "................",
                         "................"),
}

# ---------------------------------------------------------------- Prickly Pear: textures
PAD = "a8d67c 7cb45a 5c9446 447636 2c5426".split()


def cactus_images():
    """{texture name: {(x, y): hex}}: the pads' skin (areoles with pale spines on a slant grid), the spine tufts on the rim,
    the fruit ripe and green, and the yellow flower."""
    rng = random.Random(285)
    skin = {(x, y): PAD[2 if rng.random() < 0.8 else rng.choice((1, 3))] for x in range(16) for y in range(16)}
    for gy in range(4):
        for gx in range(4):
            x, y = (gx * 4 + (gy % 2) * 2 + 1) % 16, gy * 4 + 1
            skin[(x, y)] = "f4ecc0"
            skin[((x + 1) % 16, (y + 1) % 16)] = PAD[4]
            skin[(x, (y + 1) % 16)] = PAD[3]
            skin[((x - 1) % 16, (y - 1) % 16)] = PAD[0]
    rim = {k: {PAD[2]: PAD[3], PAD[1]: PAD[2], PAD[3]: PAD[4], PAD[0]: PAD[1]}.get(v, v) for k, v in skin.items()}
    spine = {}
    for bx in (3, 8, 12):
        for dx, dy, c in ((0, 0, "fffbe0"), (1, 1, "e8d890"), (2, 2, "a88c4c"), (4, 0, "fffbe0"), (3, 1, "e8d890"),
                          (2, 1, "e8d890"), (2, 0, "fffbe0")):
            spine[(min(15, bx + dx - 2), 13 + dy)] = c

    def fruit(cols):
        out = {(x, y): cols[1] for x in range(16) for y in range(16)}
        for x in range(16):
            for y in range(16):
                if x % 8 == 1:
                    out[(x, y)] = cols[2]
                if x % 8 in (5, 6):
                    out[(x, y)] = cols[0]
                if (x + 3 * y) % 7 == 0 and y % 2:
                    out[(x, y)] = "f4dc80"
        return out

    flower = {}
    for y, row in enumerate(["................"] * 6 + [
            "..PP...PP...PP..", "..PPp.PPPp.PPp..", "...PPpPPPpPPp...", "...pPPPccPPPp...", "....pPPccPPp....",
            ".....pPccPp.....", "......pppp......", ".......gg.......", "................", "................"]):
        for x, c in enumerate(row):
            if c != ".":
                flower[(x, y)] = {"P": "ffe640", "p": "eaa410", "c": "e06a10", "g": PAD[2]}[c]
    return {"pad": skin, "rim": rim, "spine": spine, "fruit": fruit(["7a0c44", "c81c68", "f4609c"]),
            "unripe": fruit(["4c7c28", "8cb43c", "c4dc68"]), "flower": flower}


# ---------------------------------------------------------------- Prickly Pear: models
def _box(f, t, tex, rim=None, rot=None):
    """A box with uv taken from the position (tinted, for the winter frost filter)."""
    (x0, y0, z0), (x1, y1, z1) = [[round(max(-0.0, min(16.0, v)), 3) for v in p] for p in (f, t)]
    v0, v1 = 16 - y1, 16 - y0
    uv = {"north": (16 - x1, v0, 16 - x0, v1), "south": (x0, v0, x1, v1), "west": (z0, v0, z1, v1),
          "east": (16 - z1, v0, 16 - z0, v1), "up": (x0, z0, x1, z1), "down": (x0, 16 - z1, x1, 16 - z0)}
    thin_x = x1 - x0 < z1 - z0
    broad = ("east", "west") if thin_x else ("north", "south")
    el = {"from": [x0, y0, z0], "to": [x1, y1, z1], "faces": {
        d: {"uv": list(u), "texture": tex if rim is None or d in broad else rim, "tintindex": 0} for d, u in uv.items()}}
    if rot:
        el["rotation"] = rot
    return el


def _plane(cx, y0, cz, w, h, along, tex, rot=None):
    a = w / 2
    f, t, faces = (([cx - a, y0, cz], [cx + a, y0 + h, cz], ("north", "south")) if along == "x"
                   else ([cx, y0, cz - a], [cx, y0 + h, cz + a], ("east", "west")))
    el = {"from": f, "to": t, "shade": False,
          "faces": {d: {"uv": [0, 0, 16, 16], "texture": tex, "tintindex": 0} for d in faces}}
    if rot:
        el["rotation"] = rot
    return el


def pad(cx, y0, cz, w, h, along="x", lean=0, fruit=(), yaw=0):
    """One paddle: rows of boxes making a flat oval, standing on (cx, y0, cz), its broad side along x or z, tipped by lean
    degrees in its own plane (or, upright, turned yaw degrees). fruit: (across -0.5..0.5, height 0..1) spots on its upper rim. Returns (elements, spots)."""
    rot = {"origin": [cx, y0, cz], "axis": "z" if along == "x" else "x", "angle": lean} if lean else None
    if yaw:
        rot = {"origin": [cx, y0, cz], "axis": "y", "angle": yaw}
    w *= 1.3

    def place(a0, a1, b0, b1, thick):
        if along == "x":
            return [cx + a0, b0, cz - thick / 2], [cx + a1, b1, cz + thick / 2]
        return [cx - thick / 2, b0, cz + a0], [cx + thick / 2, b1, cz + a1]

    els, y = [], y0
    for i, (share, tall) in enumerate(((0.45, 0.12), (0.76, 0.14), (0.96, 0.18), (1.0, 0.24), (0.84, 0.18), (0.54, 0.14))):
        top = y0 + h if i == 5 else y + h * tall
        half = w * share / 2
        els.append(_box(*place(-half, half, y, top, 2.6 + (0.4 if 1 <= i <= 4 else 0)), "#pad", "#rim", rot))
        y = top
    for a, b in ((-0.3, 0.9), (0.42, 0.62), (-0.48, 0.45)):  # spine tufts off the rim
        p = [cx + a * w, cz] if along == "x" else [cx, cz + a * w]
        els.append(_plane(p[0], min(13.5, y0 + b * h - 0.5), p[1], 3, 2.5, along, "#spine", rot))
    spots = []
    for a, b in fruit:
        p = [cx + a * w, cz] if along == "x" else [cx, cz + a * w]
        spots.append((p[0], y0 + b * h - 0.4, p[1], along, rot))
    return els, spots


def _fruit(spot, age):
    x, y, z, along, rot = spot
    if age == 1:  # a yellow flower on its green hip
        return [_box([x - 0.9, y, z - 0.9], [x + 0.9, y + 1.4, z + 0.9], "#pad", None, rot),
                _plane(x, min(12, y + 0.4), z, 5, 4, "x", "#flower", rot), _plane(x, min(12, y + 0.4), z, 5, 4, "z", "#flower", rot)]
    wide, tall, tex = (0.85, 1.9, "#unripe") if age == 2 else (1.2, 2.8, "#fruit")
    y = min(y, 15.2 - tall)
    return [_box([x - wide, y + 0.4, z - wide], [x + wide, y + tall - 0.3, z + wide], tex, None, rot),
            _box([x - wide + 0.5, y, z - wide + 0.5], [x + wide - 0.5, y + tall + 0.2, z + wide - 0.5], tex, None, rot),
            _box([x - 0.5, y + tall, z - 0.5], [x + 0.5, y + tall + 0.5, z + 0.5], "#rim", None, rot)]


# half -> variants; every lower one raises a middle pad to the block's top, where an upper block's first pad stands
CLUSTERS = {
    "lower": [
        [pad(8, 0, 8, 9, 9, fruit=[(-0.34, 0.86)], yaw=22.5), pad(8, 7, 8.1, 7.5, 9, "z", yaw=-22.5),
         pad(5, 5, 7.6, 6, 7.5, lean=22.5, fruit=[(0, 1), (-0.36, 0.84)]), pad(11.2, 4, 8.5, 5.5, 7, lean=-22.5, fruit=[(0.1, 1)]),
         pad(8.4, 0, 12, 6, 6.5, "z", fruit=[(0.2, 0.95)], yaw=22.5)],
        [pad(8, 0, 7.8, 8, 10, "z", fruit=[(0.34, 0.85)], yaw=-22.5), pad(8.1, 8, 8, 7, 8, yaw=22.5),
         pad(7.6, 4, 11, 6, 7.5, "z", lean=22.5, fruit=[(0, 1)]), pad(8.5, 5, 5, 6, 7, "z", lean=-22.5, fruit=[(0, 1), (0.3, 0.86)]),
         pad(3.6, 0, 9, 5.5, 6.5, lean=22.5, fruit=[(0, 1)])],
        [pad(8, 0, 8.2, 8.5, 8.5, yaw=-22.5), pad(7.9, 6.5, 8, 8, 9.5, "z", yaw=22.5),
         pad(11, 4.5, 7.7, 6.5, 8, lean=-45, fruit=[(0, 1), (0.36, 0.84)]), pad(5, 3.5, 9, 5.5, 7, lean=45, fruit=[(0, 1)]),
         pad(7.5, 0, 4, 6.5, 7, "z", fruit=[(-0.2, 0.95)], yaw=-22.5)],
    ],
    "upper": [
        [pad(8, 0, 8, 7, 9, fruit=[(-0.34, 0.86)], yaw=22.5), pad(5.6, 6, 8.2, 5, 6.5, "x", 22.5, [(0, 1), (0.34, 0.85)]),
         pad(10.6, 5, 7.8, 4.5, 5.5, "x", -22.5, [(0, 1)])],
        [pad(8, 0, 8, 6.5, 8.5, "z", fruit=[(0.34, 0.86), (-0.2, 0.97)], yaw=-22.5), pad(8.2, 6, 5.8, 5, 6.5, "z", -22.5, [(0, 1)]),
         pad(7.8, 4, 10.5, 4.5, 6, "z", 22.5, [(0, 1)])],
        [pad(8, 0, 8, 7.5, 10, "z", yaw=22.5), pad(8, 8, 8.1, 5.5, 7, "x", fruit=[(0, 1), (-0.36, 0.84), (0.36, 0.84)], yaw=-22.5)],
    ],
}
YOUNG = [pad(8, 0, 8, 6, 7), pad(8.3, 5.5, 8.1, 3.5, 4.5, "z")]


def cactus_models(write, assets, ns, name="prickly_pear"):
    tex = {k: ns + f"block/{name}_{k}" for k in ("pad", "rim", "spine", "fruit", "unripe", "flower")}
    tex["particle"] = tex["pad"]

    def model(file, clusters, age):
        els = [e for els, _ in clusters for e in els]
        if age:
            els += [e for _, spots in clusters for s in spots for e in _fruit(s, age)]
        write(assets / f"models/block/{file}.json", {"parent": "minecraft:block/block", "ambientocclusion": False,
                                                     "textures": tex, "elements": els})

    model(f"{name}_young", YOUNG, 0)
    parts = [{"when": {"young": "true"}, "apply": {"model": ns + f"block/{name}_young"}}]
    for half, variants in CLUSTERS.items():
        for age in range(4):
            for i, clusters in enumerate(variants):
                model(f"{name}_{half}_{i}_stage{age}", clusters, age)
            parts.append({"when": {"young": "false", "half": half, "age": str(age)}, "apply": [
                {"model": ns + f"block/{name}_{half}_{i}_stage{age}", "y": y}
                for i in range(len(variants)) for y in (0, 90, 180, 270)]})
    write(assets / f"blockstates/{name}.json", {"multipart": parts})
    model(f"{name}_item", CLUSTERS["lower"][0], 3)
