"""The Rift's items (TODO #19, rift/RiftItems.java, list for the loot tables in docs/rift-items.md): materials, four
gems (rough/cut/flawed/flawless, cut on the Lapidary Wheel, set in jewellery), the metal Umbrite, and the unique weapons,
staffs and the Sunless armour. Writes textures (drawn here; the Umbrite Ingot is the library's adamant ingot recoloured,
the worn armour layers are the Steel layers recoloured), models, item definitions, tags, recipes, lang and registry notes.
Generator order: after gen_gemstones.py and gen_metals.py, before gen_unlocks.py. Run: python scripts/gen_rift_items.py
"""
import json
from pathlib import Path

from PIL import Image

from gen_staffs import DISPLAY, box

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
A, D = RES / "assets/mechanical", RES / "data"
TEX = A / "textures/item"
M = "mechanical:"


def w(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def rgb(h, a=255):
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4)) + (a,)


def ramp(*hexes):
    """'1'..'5' dark -> light."""
    return {str(i + 1): rgb(h) for i, h in enumerate(hexes)}


def draw(rows, pal, size=16):
    assert len(rows) == size and all(len(r) == size for r in rows), [len(r) for r in rows]
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != ".":
                img.putpixel((x, y), pal[ch])
    return img


# ---------------------------------------------------------------- palettes
BLOOD = ramp("3c040c", "6e0a16", "a8141e", "dc3a34", "ff9a80")
DUSK = ramp("1c0c34", "36186a", "5a2ea6", "8e5ade", "d2b4ff")
ONYX = ramp("08070c", "17151e", "2a2836", "4c4a62", "a8a6c4")
EYE = ramp("4a1c02", "8c4004", "d07c0a", "f8bc24", "fff2a0")
UMBRITE = ramp("120a1c", "241438", "3c2460", "5c3c8c", "a884dc")
IRON = ramp("0c0b0e", "1e1c22", "353138", "544e56", "8a8088")
BONE = ramp("4e4438", "7e7260", "aca088", "d4c8ac", "f0e8d0")
ASH = ramp("161416", "2c282a", "484244", "6a6264", "968c8a")
THREAD = ramp("34404a", "5e7078", "8ea4a8", "c0d4d4", "f0ffff")
STONE = ramp("120e12", "262026", "3c343a", "564a50", "74666a")
GLOW = {"r": rgb("c81818"), "R": rgb("ff5a30"), "y": rgb("ffb030"), "Y": rgb("fff0a0"), "k": rgb("060406"), "w": rgb("ffffff"),
        "m": rgb("7a2a32"), "M": rgb("b04a44"), "v": rgb("b070ff"), "V": rgb("e8d0ff")}
LEATHER = {"a": rgb("1c1012"), "b": rgb("3c2226"), "c": rgb("5c3436")}

sprites = {}

# ---------------------------------------------------------------- materials
sprites["husk_marrow"] = draw([
    "................",
    "................",
    "..........22....",
    ".........2552...",
    ".........24431..",
    "........2mM4321.",
    ".......2mMm3211.",
    "......24Mm321...",
    ".....2443321....",
    "...224433211....",
    "..25544321......",
    "..244322mm......",
    "...1332.mM......",
    "....111..m......",
    "................",
    "................"], BONE | GLOW)
sprites["sunless_ash"] = draw([
    "................",
    "................",
    "................",
    "................",
    "................",
    ".......44.......",
    "......4554......",
    ".....445r43.....",
    "....344343332...",
    "....33R3332r2...",
    "...3343332y232..",
    "..2332y32232221.",
    ".22r32222222r221",
    ".11222221222111.",
    "...1111111111...",
    "................"], ASH | GLOW)
sprites["ichor_clot"] = draw([
    "................",
    "................",
    "......111.......",
    "....1123321.....",
    "...12345543 1...".replace(" ", "2"),
    "..123455433321..",
    "..124544333321..",
    ".12343333322221.",
    ".12333k33222221.",
    ".1233kkk3222211.",
    "..12k3k322k2111.",
    "..11222222kk11..",
    "....1111121 1...".replace(" ", "1"),
    "......1..11.....",
    "......21........",
    "......11........"], ramp("1c0206", "3a040a", "5e0810", "8c121a", "d85050") | GLOW)
sprites["wraith_thread"] = draw([  # a pale skein, tied in the middle, a loose end trailing off
    "................",
    "..........111...",
    ".........14541..",
    "........1453431.",
    ".......14534321.",
    "......1453432 1.".replace(" ", "1"),
    ".....1v534321...",
    "....1vVv3211....",
    "...145vv211.....",
    "..14534v21......",
    ".14534321.......",
    ".1534321........",
    ".132121.........",
    "..1111.44.......",
    "..........33....",
    "............4..."], THREAD | GLOW)
sprites["shackle_iron"] = draw([
    "................",
    "........1111....",
    "......11455421..",
    ".....145333452..",
    ".....14211 2341.".replace(" ", "1"),
    "....1431...1341.",
    "....141.....141.",
    "...1131....1431.",
    "..1451.....1321.",
    ".14531....1431..",
    ".131.141114321..",
    ".131..13333211..",
    ".141...22211....",
    ".14311.111......",
    "..143321........",
    "...1111........."], IRON | GLOW)
sprites["runed_shard"] = draw([
    "................",
    ".........11.....",
    "........1451....",
    ".......14441....",
    "......1444321...",
    "......14R4321...",
    ".....144R4321...",
    ".....14RrR3321..",
    "....144rR33r21..",
    "....1443R3r321..",
    "....143R3R3221..",
    "...1433R33R221..",
    "...14333332211..",
    "...13322222 1...".replace(" ", "1"),
    "....111111111...",
    "................"], STONE | GLOW)

# ---------------------------------------------------------------- gems: (rough, cut) shapes per gem
GEMS = {
    "bleedstone": ("Bleedstone", BLOOD,
        ["................", "................", ".......11.......", "......1541......", ".....154321.....", "....1443 221....".replace(" ", "3"),
         "....1433321 1...".replace(" ", "1"), "...143232 2341..".replace(" ", "1"), "...13322 1 4321.".replace(" ", "3"), "..1432211143221.",
         "..1322111132211.", "..122111.12211..", "...1111...111...", "................", "................", "................"],
        ["................", ".......11.......", ".......141......", "......1541......", "......15431.....", ".....155431.....",
         ".....1544321....", "....154433321...", "....144333221...", "...14433332221..", "...14333322221..", "...13333222211..",
         "....133222211...", ".....1222111....", "......11111.....", "................"]),
    "duskglass": ("Duskglass", DUSK,
        ["................", "..........11....", ".........1541...", "........15421...", "....11..14321...", "...1541143221...",
         "...145414322 1..".replace(" ", "1"), "....14314321....", "....13214321....", ".11.13214321....", ".1411321432111..", ".143132143214 1.".replace(" ", "4"),
         "..133211322132 1".replace(" ", "1"), "..1222112211221.", "...111111111111.", "................"],
        ["................", ".......11.......", "......1551......", ".....145531.....", "....14455321....", "....14455321....",
         "....14355221....", "....14355221....", "....14355221....", "....14355221....", "....14355221....", "....13344221....",
         ".....133221.....", "......1221......", ".......11.......", "................"]),
    "grave_onyx": ("Grave Onyx", ONYX,
        ["................", "................", "................", "......1111......", "....11454311....", "...14544333 1...".replace(" ", "2"),
         "..1443333222 1..".replace(" ", "1"), "..14333 32222 1.".replace(" ", "3"), ".1433322245322 1".replace(" ", "1"), ".13332222433221.",
         ".12222221322221.", "..122211.12221..", "...1111...111...", "................", "................", "................"],
        ["................", "................", "....11111111....", "...1455555441...", "..145444444321..", "..154333333221..",
         "..143222222421..", "..143211112421..", "..143211112421..", "..143222222421..", "..143444444321..", "..132222222211..",
         "...1222222111...", "....11111111....", "................", "................"]),
    "eyestone": ("Eyestone", EYE,
        ["................", "................", "................", ".......111......", ".....1145431....", "....1454333 1...".replace(" ", "2"),
         "...144333k3321..", "...14333kk3221..", "..14333 kk32221.".replace(" ", "3"), "..13332kk22221..", "..12222k222211..", "...1222222111...",
         "....11111111....", "................", "................", "................"],
        ["................", "................", ".....111111.....", "...1155544311...", "..145544444321..", "..1554 kk44321..".replace(" ", "4"),
         ".15444kkk433321.", ".15443kkk333221.", ".14433kkk332221.", ".14333kkk322221.", "..13333kk22221..", "..123332222211..",
         "...1122222111...", ".....111111.....", "................", "................"]),
}
for gem, (title, pal, rough, cut) in GEMS.items():
    sprites["rough_" + gem] = draw(rough, pal | GLOW)
    base = draw(cut, pal | GLOW)
    sprites[gem] = base
    flawed = base.copy()  # a crack from the upper right down through the stone
    for i, (x, y) in enumerate([(10, 4), (9, 5), (9, 6), (8, 7), (7, 7), (7, 8), (8, 9), (7, 10), (6, 11), (10, 8), (11, 9)]):
        if flawed.getpixel((x, y))[3]:
            flawed.putpixel((x, y), pal["1"])
            if i % 3 == 0 and flawed.getpixel((x - 1, y))[3]:
                flawed.putpixel((x - 1, y), pal["5"])
    sprites["flawed_" + gem] = flawed
    flawless = base.copy()  # two four-point glints
    for x, y, arm in ((12, 3, 2), (3, 12, 1)):
        for dx, dy in [(0, 0)] + [(s * k, 0) for k in range(1, arm + 1) for s in (1, -1)] + [(0, s * k) for k in range(1, arm + 1) for s in (1, -1)]:
            flawless.putpixel((x + dx, y + dy), GLOW["w"] if abs(dx) + abs(dy) < arm else pal["5"])
    sprites["flawless_" + gem] = flawless

# ---------------------------------------------------------------- Umbrite
lib = Path.home() / "Documents/Minecraft Modding/item/adamant_ingot.png"
ingot_path = TEX / "umbrite_ingot.png"
if lib.exists():  # without the library the committed texture stays
    src = Image.open(lib).convert("RGBA")
    lums = sorted({sum(p[:3]) for p in src.get_flattened_data() if p[3]})
    steps = [UMBRITE[str(i)] for i in range(1, 6)]
    ingot = Image.new("RGBA", src.size, (0, 0, 0, 0))
    for x in range(16):
        for y in range(16):
            p = src.getpixel((x, y))
            if p[3]:
                ingot.putpixel((x, y), steps[min(4, lums.index(sum(p[:3])) * 5 // len(lums))])
    for x, y in ((6, 8), (7, 8), (10, 6)):  # the metal's own light in the seams
        ingot.putpixel((x, y), GLOW["v"])
    sprites["umbrite_ingot"] = ingot
else:
    assert ingot_path.exists()
sprites["umbrite_nugget"] = draw([
    "................",
    "................",
    "................",
    "................",
    "................",
    "......111.......",
    ".....145411.....",
    "....14534431....",
    "....1433v3321...",
    "....13v3322 1...".replace(" ", "1"),
    ".....1222111....",
    "......1111......",
    "................",
    "................",
    "................",
    "................"], UMBRITE | GLOW)

# ---------------------------------------------------------------- weapons
W = UMBRITE | GLOW | LEATHER
sprites["thirsting_blade"] = draw([  # a narrow barbed blade with a red channel
    ".............111",
    "............1451",
    "...........14R41",
    "..........14R421",
    ".........14R421.",
    "......1.14R421..",
    ".....1514R421...",
    "......14R421....",
    "..11..4R4214....",
    "..151.R421141...",
    "...1441421.1....",
    "....14R441......",
    ".....bc1141.....",
    "....bc1..11.....",
    "..1bc...........",
    "..1r1..........."], W)
sprites["gaolbreaker"] = draw([  # a broad crescent axe, a chain hanging from the head
    "................",
    ".......1111.....",
    ".....114554 1...".replace(" ", "1"),
    "....145544421...",
    "...14544333 1c1.".replace(" ", "1"),
    "...1544332 1bb1.".replace(" ", "1"),
    "...154331.bc4421",
    "...14431.bc13321",
    "....111.bc1.1221",
    ".......bc1...11.",
    "......bc1...3...",
    ".....bc1....4...",
    "....bc1......3..",
    "...bc1.......4..",
    "..44a...........",
    "..4a............"], W | {"3": UMBRITE["3"]})
sprites["eyepiercer"] = draw([  # a long leaf blade round a red eye
    "............1111",
    "..........114551",
    ".........1455431",
    "........14554321",
    "........154yk321",
    ".......145kRy421",
    ".......14yky4321",
    "......1.1443321.",
    ".....15114 2111.".replace(" ", "3"),
    "......14411.....",
    ".....bc141......",
    "....bc1.151.....",
    "...bc1...1......",
    "..bc1...........",
    ".bc1............",
    "441............."], W)
hand = Image.new("RGBA", (32, 32), (0, 0, 0, 0))  # vanilla spear_in_hand layout: head top-left, shaft to bottom-right
for t in range(8, 30):
    hand.putpixel((t, t), LEATHER["c" if t % 3 else "b"])
    hand.putpixel((t + 1, t), LEATHER["a"])
for t in (13, 14, 15, 16, 17):  # grip wrap
    hand.putpixel((t, t), UMBRITE["4" if t % 2 else "3"])
    hand.putpixel((t + 1, t), UMBRITE["2"])
HALF = [0, 0, 2, 3, 4, 5, 5, 4, 3, 2, 1]  # the leaf blade's half width (in x - y) along the diagonal
for x in range(32):
    for y in range(32):
        t, k = (x + y + 1) // 2, x - y
        if t < len(HALF) and abs(k) <= HALF[t]:
            hand.putpixel((x, y), UMBRITE["1" if abs(k) == HALF[t] > 1 else "5" if k < 0 else "4" if k == 0 else "2" if k > 2 else "3"])
hand.putpixel((5, 5), GLOW["R"])
hand.putpixel((6, 6), GLOW["r"])
for x, y in ((10, 6), (11, 5), (6, 10), (5, 11), (30, 30), (31, 31), (30, 29)):  # side barbs and the butt spike
    hand.putpixel((x, y), UMBRITE["3"])

# ---------------------------------------------------------------- armour icons
ARMOR = UMBRITE | GLOW | {"g": rgb("8a6a24"), "G": rgb("d0a840")}
sprites["sunless_hood"] = draw([
    "................",
    "................",
    ".....111111.....",
    "...1145554411...",
    "..145544444321..",
    "..154433333321..",
    ".1543gGGGGg3221.",
    ".1543gkkkkg3221.",
    ".143gkRkkRkg221.",
    ".143gkkkkkkg221.",
    ".14321kkkk12221.",
    ".1321.1kk1.1221.",
    ".121...11...121.",
    ".11..........11.",
    "................",
    "................"], ARMOR)
sprites["sunless_cuirass"] = draw([
    "................",
    ".111........111.",
    "14541......14541",
    "15443111111 4321".replace(" ", "3"),
    "14443gGGGGg33321",
    "132123gggg321221",
    ".11.14344332111.",
    "....143ykY321...",
    "....14ykRky21...",
    "....143Yky221...",
    "....14333 3221..".replace(" ", "2")[:16],
    "....132222221...",
    "....1gGGGGGg1...",
    "....132222211...",
    ".....1111111....",
    "................"], ARMOR)
sprites["sunless_greaves"] = draw([
    "................",
    "....11111111....",
    "...1gGGRRGGg1...",
    "...14544332 1...".replace(" ", "1"),
    "...1543333221...",
    "...15431 14321..".replace(" ", "1")[:16],
    "...1gg1..1gg1...",
    "...1441..1431...",
    "...1431..1321...",
    "...1431..1321...",
    "...1321..1321...",
    "...1g31..13g1...",
    "...1321..1221...",
    "...1111..1111...",
    "................",
    "................"], ARMOR)
sprites["sunless_sabatons"] = draw([
    "................",
    "................",
    "................",
    "................",
    "................",
    "...1111..1111...",
    "...1gG1..1Gg1...",
    "...1541..1451...",
    "...1431..1341...",
    "..14R31..13R41..",
    ".145431..134541.",
    ".1gGg31..13gGg1.",
    ".132221..122231.",
    ".111111..111111.",
    "................",
    "................"], ARMOR)

# ---------------------------------------------------------------- staffs: a flat icon and a 3D model with its own UV sheet
STAFFS = {  # id: (name, shaft ramp, head glow, glow light, claw ramp)
    "cinder_staff": ("Cinder Staff", ramp("14090a", "2a1210", "441c16", "602c20", "80402c"), "ff6a10", "ffe060", IRON),
    "chain_staff": ("Staff of Chains", IRON, "5ad0c8", "d8fff8", IRON),
    "sunless_staff": ("Sunless Staff", ramp("0a0610", "160c22", "261638", "3a2454", "543874"), "f8bc24", "fff6b0", UMBRITE),
}
GOLD = ramp("4a3008", "7a540e", "a87c18", "d0a62c", "f0d058")


def staff_icon(sid, shaft, glow, light, claw):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.putpixel
    for t in range(10):
        x, y = 1 + t, 14 - t
        px((x, y), shaft["5" if t % 4 == 1 else "4"])
        px((x + 1, y), shaft["2"])
        if sid == "chain_staff" and t % 3 == 0:  # chain wound round the shaft
            px((x, y - 1), claw["5"])
            px((x + 1, y + 1), claw["3"])
    px((1, 15), shaft["1"])
    g, lt = rgb(glow), rgb(light)
    if sid == "sunless_staff":  # a lidded golden ring round an eye with a slit
        for x, y in ((11, 0), (12, 0), (13, 0), (10, 1), (14, 1), (9, 2), (15, 2), (9, 3), (15, 3), (9, 4), (15, 4), (10, 5), (14, 5), (11, 6), (12, 6), (13, 6)):
            px((x, y), GOLD["4" if y < 3 else "2"])
        for x in range(10, 15):
            for y in range(1, 6):
                if img.getpixel((x, y))[3] == 0:
                    px((x, y), g)
        for p in ((11, 2), (11, 3)):
            px(p, lt)
        for y in range(2, 5):
            px((12, y), rgb("120804"))
    else:  # claws holding a burning / pale crystal
        for x, y in ((9, 4), (9, 3), (9, 2), (10, 1), (11, 5), (12, 6), (13, 6), (14, 5), (15, 4)):
            px((x, y), claw["4" if y < 4 else "2"])
        for x, y, c in ((11, 3, g), (12, 3, lt), (13, 3, g), (11, 2, lt), (12, 2, lt), (13, 2, g), (12, 1, g), (13, 1, lt), (12, 4, g),
                        (11, 4, g), (13, 4, g), (14, 3, g), (14, 2, g), (14, 0, lt), (15, 1, g)):
            px((x, y), c)
        if sid == "chain_staff":  # a hook of links hanging free
            for x, y in ((15, 6), (15, 7), (14, 8), (14, 9), (15, 10)):
                px((x, y), claw["5" if y % 2 == 0 else "3"])
    return img


def staff_parts(shaft, glow, light, claw):
    """UV sheet: (0,0)-(2,16) shaft, (2,0)-(4,2) end, (4,0)-(7,4) wrap, (8,0)-(12,4) head glow, (12,0)-(16,4) claw metal."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.putpixel
    for y in range(16):
        px((0, y), shaft["4" if y % 5 else "3"])
        px((1, y), shaft["3" if y % 7 != 3 else "2"])
    for x in (2, 3):
        for y in (0, 1):
            px((x, y), shaft["2" if (x + y) % 2 else "3"])
    for x in range(4, 7):
        for y in range(8):
            px((x, y), claw["3" if (x + y) % 2 else "2"])
    for x in range(4):
        for y in range(4):
            px((8 + x, y), rgb(light) if (x, y) in ((1, 1), (2, 1), (1, 2)) else rgb(glow))
            px((12 + x, y), claw["5" if y == 0 else "4" if (x + y) % 3 else "3"])
    return img


def staff_model(sid):
    pole, end, wrap, glow, metal = [0, 0, 2, 16], [2, 0, 4, 2], [4, 0, 7, 4], [8, 0, 12, 4], [12, 0, 16, 4]
    els = [box([7.25, -4, 7.25], [8.75, 23, 8.75], pole, end), box([6.75, 6, 6.75], [9.25, 10, 9.25], wrap),
           box([6.75, -4.5, 6.75], [9.25, -3, 9.25], metal), box([6.5, 22, 6.5], [9.5, 23.5, 9.5], metal)]
    if sid == "sunless_staff":  # an upright ring with the eye in it
        els += [box([5, 23.5, 7], [11, 24.8, 9], metal), box([3.8, 24.8, 7], [5, 29.5, 9], metal), box([11, 24.8, 7], [12.2, 29.5, 9], metal),
                box([5, 29.5, 7], [11, 30.8, 9], metal), box([5, 24.8, 7.35], [11, 29.5, 8.65], glow),
                box([7.6, 25.3, 7.2], [8.4, 29, 8.8], [12, 12, 13, 13])]
    else:  # four prongs round a crystal
        for x, z in ((5.5, 7.5), (9.5, 7.5), (7.5, 5.5), (7.5, 9.5)):
            els += [box([x, 23.5, z], [x + 1, 27.5, z + 1], metal)]
        els += [box([6.5, 23.5, 6.5], [9.5, 28.5, 9.5], glow), box([7.2, 28.5, 7.2], [8.8, 30.5, 8.8], glow)]
        if sid == "chain_staff":
            for i in range(5):
                x0, z0 = 9.6, 8 - (0.8 if i % 2 else 0.3)
                els.append(box([x0, 20.4 - i * 1.7, z0], [x0 + (0.6 if i % 2 else 1.4), 22.4 - i * 1.7, z0 + (1.6 if i % 2 else 0.6)], metal))
    return els


# ---------------------------------------------------------------- write items
TEX.mkdir(parents=True, exist_ok=True)
for name, img in sprites.items():
    img.save(TEX / f"{name}.png")
hand.save(TEX / "eyepiercer_in_hand.png")

HANDHELD = {"thirsting_blade", "gaolbreaker"}
ITEMS = sorted(set(sprites) | {"umbrite_ingot"})
for name in ITEMS + list(STAFFS):
    w(A / f"models/item/{name}.json", {"parent": "minecraft:item/handheld" if name in HANDHELD else "minecraft:item/generated",
                                       "textures": {"layer0": M + "item/" + name}})
    w(A / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": M + "item/" + name}})


def held(name, extra=()):
    w(A / f"items/{name}.json", {"model": {"type": "minecraft:select", "property": "minecraft:display_context",
        "cases": [{"when": ["gui", "ground", "fixed", "on_shelf"], "model": {"type": "minecraft:model", "model": M + "item/" + name}}],
        "fallback": {"type": "minecraft:model", "model": M + f"item/{name}_in_hand"}}} | dict(extra))


w(A / "models/item/eyepiercer_in_hand.json", {"parent": "minecraft:item/spear_in_hand", "textures": {"layer0": M + "item/eyepiercer_in_hand"}})
held("eyepiercer", {"swap_animation_scale": 1.95})
for sid, (title, shaft, glow, light, claw) in STAFFS.items():
    staff_icon(sid, shaft, glow, light, claw).save(TEX / f"{sid}.png")
    parts = staff_parts(shaft, glow, light, claw)
    parts.putpixel((12, 12), rgb("120804"))  # the Sunless Staff's slit pupil
    parts.save(TEX / f"{sid}_parts.png")
    elements = staff_model(sid)
    for el in elements:  # the glowing head shines in the dark
        if any(f["uv"] == [8, 0, 12, 4] for f in el["faces"].values()):
            el["light_emission"] = 12
    w(A / f"models/item/{sid}_in_hand.json", {"textures": {"parts": M + f"item/{sid}_parts", "particle": M + "item/" + sid},
                                              "elements": elements, "display": DISPLAY})
    held(sid)

# ---------------------------------------------------------------- worn armour: the Steel layers in Umbrite, with gold trim and the eye
ENT = A / "textures/entity/equipment"
for layer in ("humanoid", "humanoid_leggings"):
    src = Image.open(ENT / layer / "steel.png").convert("RGBA")
    lums = sorted({sum(p[:3]) for p in src.get_flattened_data() if p[3]})
    out = Image.new("RGBA", src.size, (0, 0, 0, 0))
    for x in range(src.width):
        for y in range(src.height):
            p = src.getpixel((x, y))
            if p[3]:
                out.putpixel((x, y), UMBRITE[str(1 + min(4, lums.index(sum(p[:3])) * 5 // len(lums)))])

    def dot(x, y, c):
        if out.getpixel((x, y))[3]:
            out.putpixel((x, y), c)

    if layer == "humanoid":
        for x in range(20, 28):  # gold collar and belt on the chest, front
            dot(x, 21, GOLD["4" if x % 3 else "3"])
            dot(x, 29, GOLD["3"])
        for x, y, ch in ((23, 23, "y"), (24, 23, "y"), (22, 24, "y"), (23, 24, "R"), (24, 24, "k"), (25, 24, "y"), (23, 25, "y"), (24, 25, "y")):
            dot(x, y, GLOW[ch])
        for x in range(8, 16):  # the hood's gold brow
            dot(x, 10, GOLD["4"])
        dot(10, 12, GLOW["R"])
        dot(13, 12, GLOW["R"])
        for x in range(0, 16):  # boot cuffs
            dot(x, 26, GOLD["3"])
    else:
        for x in range(16, 40):
            dot(x, 27, GOLD["3" if x % 3 else "4"])
    (ENT / layer).mkdir(parents=True, exist_ok=True)
    out.save(ENT / layer / "sunless.png")
w(A / "equipment/sunless.json", {"layers": {k: [{"texture": M + "sunless"}] for k in ("humanoid", "humanoid_leggings")}})

# ---------------------------------------------------------------- tags
MATERIALS = ["husk_marrow", "sunless_ash", "ichor_clot", "wraith_thread", "shackle_iron", "runed_shard"]


def add_tag(path, values):
    """Adds to a tag other generators also write, keeping theirs."""
    old = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {"values": []}
    old["values"] += [v for v in values if v not in old["values"]]
    w(path, old)


w(D / "mechanical/tags/item/rift_materials.json", {"values": [M + n for n in MATERIALS]})
w(D / "mechanical/tags/item/rift_rough_gems.json", {"values": [M + "rough_" + g for g in GEMS]})
w(D / "mechanical/tags/item/rift_gems.json", {"values": [M + g for g in GEMS]})
w(D / "mechanical/tags/item/umbrite_repair.json", {"values": [M + "umbrite_ingot"]})
w(D / "mechanical/tags/item/rift_staffs.json", {"values": [M + s for s in STAFFS]})
HARDNESS = {"bleedstone": 2, "duskglass": 3, "grave_onyx": 4, "eyestone": 5}  # Lapidary Wheel abrasive tiers
for gem, tier in HARDNESS.items():
    add_tag(D / f"mechanical/tags/item/gem_hardness/{tier}.json", [M + "rough_" + gem])
add_tag(D / "mechanical/tags/item/rough_gemstones.json", [M + "rough_" + g for g in GEMS])
add_tag(D / "mechanical/tags/item/gemstones.json", [M + g for g in GEMS])
for tag, item in (("swords", "thirsting_blade"), ("axes", "gaolbreaker"), ("spears", "eyepiercer"), ("head_armor", "sunless_hood"),
                  ("chest_armor", "sunless_cuirass"), ("leg_armor", "sunless_greaves"), ("foot_armor", "sunless_sabatons")):
    add_tag(D / f"minecraft/tags/item/{tag}.json", [M + item])
for staff in STAFFS:
    add_tag(D / "minecraft/tags/item/enchantable/durability.json", [M + staff])

# ---------------------------------------------------------------- recipes: the Umbrite Ingot <-> 9 nuggets
w(D / "mechanical/recipe/umbrite_nugget.json", {"type": "minecraft:crafting_shapeless", "category": "misc",
    "ingredients": [M + "umbrite_ingot"], "result": {"id": M + "umbrite_nugget", "count": 9}})
w(D / "mechanical/recipe/umbrite_ingot_from_nuggets.json", {"type": "minecraft:crafting_shaped", "category": "misc",
    "pattern": ["NNN", "NNN", "NNN"], "key": {"N": M + "umbrite_nugget"}, "result": {"id": M + "umbrite_ingot"}})

# ---------------------------------------------------------------- lang and registry notes
NAMES = {"husk_marrow": "Husk Marrow", "sunless_ash": "Sunless Ash", "ichor_clot": "Ichor Clot", "wraith_thread": "Wraith Thread",
         "shackle_iron": "Shackle Iron", "runed_shard": "Runed Shard", "umbrite_ingot": "Umbrite Ingot", "umbrite_nugget": "Umbrite Nugget",
         "thirsting_blade": "Thirsting Blade", "gaolbreaker": "Gaolbreaker", "eyepiercer": "Eyepiercer", "sunless_hood": "Sunless Hood",
         "sunless_cuirass": "Sunless Cuirass", "sunless_greaves": "Sunless Greaves", "sunless_sabatons": "Sunless Sabatons"}
NAMES |= {s: v[0] for s, v in STAFFS.items()}
for gem, (title, *_) in GEMS.items():
    NAMES |= {gem: title, "rough_" + gem: "Rough " + title, "flawed_" + gem: "Flawed " + title, "flawless_" + gem: "Flawless " + title}
LORE = {"thirsting_blade": "It drinks a quarter of every wound it makes", "gaolbreaker": "Its blow drags the struck one to you",
        "eyepiercer": "What it pricks cannot hide, and strikes weakly", "cinder_staff": "Use: sets what you look at ablaze",
        "chain_staff": "Use: unseen chains drag what you look at to you", "sunless_staff": "Use: the Eye's gaze burns what you look at",
        "sunless": "All four worn: no darkness, blindness or withering takes hold"}

SV = {  # id: (Swedish, English)
    "husk_marrow": ("Märg ur de döda i Rift. Magisk råvara (användning kommer senare). Finns bara i The Rift.",
                    "Marrow from the dead of the Rift. A magic material (uses come later). Only found in the Rift."),
    "sunless_ash": ("Aska som aldrig svalnar helt. Magisk råvara (användning kommer senare). Finns bara i The Rift.",
                    "Ash that never quite cools. A magic material (uses come later). Only found in the Rift."),
    "ichor_clot": ("Levrad Ichor. Magisk råvara (användning kommer senare). Finns bara i The Rift.",
                   "Clotted Ichor. A magic material (uses come later). Only found in the Rift."),
    "wraith_thread": ("Blek tråd efter kedjevålnaderna. Råvara till magi och rustning (användning kommer senare). Bara i The Rift.",
                      "Pale thread left by the chain wraiths. For magic and armour (uses come later). Only in the Rift."),
    "shackle_iron": ("En sprängd länk av svart järn. Vapenråvara (användning kommer senare). Finns bara i The Rift.",
                     "A burst link of black iron. A weapon material (uses come later). Only found in the Rift."),
    "runed_shard": ("En stenskärva med en glödande runa. Råvara till magi och stavar (användning kommer senare). Bara i The Rift.",
                    "A stone shard with a glowing rune. For magic and staffs (uses come later). Only in the Rift."),
    "umbrite_ingot": ("**Sällsynt** metall som bara finns i The Rift. Lagar [[thirsting_blade]], [[gaolbreaker]], [[eyepiercer]], stavarna "
                      "och Sunless-rustningen på smidesstädet (Anvil). Kan inte smältas eller smidas än. 9 [[umbrite_nugget]] ↔ 1.",
                      "A **rare** metal only found in the Rift. Repairs [[thirsting_blade]], [[gaolbreaker]], [[eyepiercer]], the staffs and "
                      "the Sunless armour on an anvil. It cannot be melted or forged yet. 9 [[umbrite_nugget]] ↔ 1."),
    "umbrite_nugget": ("En nionde del av en [[umbrite_ingot]].", "A ninth of an [[umbrite_ingot]]."),
    "thirsting_blade": ("**Unikt** svärd (8 skada). Läker dig med en fjärdedel av skadan det gör. Hållbarhet 3200, lagas med [[umbrite_ingot]].",
                        "A **unique** sword (8 damage). Heals you by a quarter of the damage it deals. Durability 3200, repaired with [[umbrite_ingot]]."),
    "gaolbreaker": ("**Unik** yxa (11 skada). Varje träff drar fienden mot dig. Hållbarhet 3200, lagas med [[umbrite_ingot]].",
                    "A **unique** axe (11 damage). Every hit drags the enemy toward you. Durability 3200, repaired with [[umbrite_ingot]]."),
    "eyepiercer": ("**Unikt** spjut. Träffade lyser genom väggar och blir försvagade i 8 s. Hållbarhet 3200, lagas med [[umbrite_ingot]].",
                   "A **unique** spear. Those it hits glow through walls and are weakened for 8 s. Durability 3200, repaired with [[umbrite_ingot]]."),
    "cinder_staff": ("**Unik** magistav. Högerklick: sätter eld på varelsen du siktar på (16 block), 5 magisk skada och 6 s eld. "
                     "Väntetid 3 s, 250 laddningar, lagas med [[umbrite_ingot]].",
                     "A **unique** magic staff. Right-click: sets the creature you look at (16 blocks) ablaze, 5 magic damage and 6 s of fire. "
                     "3 s cooldown, 250 uses, repaired with [[umbrite_ingot]]."),
    "chain_staff": ("**Unik** magistav. Högerklick: drar varelsen du siktar på (20 block) till dig och saktar ner den, 2 magisk skada. "
                    "Väntetid 5 s, 250 laddningar, lagas med [[umbrite_ingot]].",
                    "A **unique** magic staff. Right-click: drags the creature you look at (20 blocks) to you and slows it, 2 magic damage. "
                    "5 s cooldown, 250 uses, repaired with [[umbrite_ingot]]."),
    "sunless_staff": ("**Unik** magistav. Högerklick: Ögats blick bränner varelsen du siktar på (32 block), 12 magisk skada, lyser och förblindar. "
                      "Väntetid 8 s, 150 laddningar, lagas med [[umbrite_ingot]].",
                      "A **unique** magic staff. Right-click: the Eye's gaze burns the creature you look at (32 blocks), 12 magic damage, "
                      "glowing and blinded. 8 s cooldown, 150 uses, repaired with [[umbrite_ingot]]."),
}
PIECES = {"sunless_hood": 3, "sunless_cuirass": 8, "sunless_greaves": 6, "sunless_sabatons": 3}
for piece, armor in PIECES.items():
    SV[piece] = (f"**Unik** rustningsdel ({armor} rustning, seghet 3). Med alla fyra Sunless-delar på biter inte Darkness, Blindness eller "
                 f"Wither. Lagas med [[umbrite_ingot]].",
                 f"A **unique** armour piece ({armor} armour, toughness 3). With all four Sunless pieces worn, Darkness, Blindness and Wither "
                 f"take no hold. Repaired with [[umbrite_ingot]].")
GEM_BONUS = {"bleedstone": ("attackskada", "attack damage", 2, "sand", "Sand"),
             "duskglass": ("rörelsehastighet", "movement speed", 3, "[[garnet_grit]]", "[[garnet_grit]]"),
             "grave_onyx": ("rustningsseghet", "armour toughness", 4, "[[corundum_grit]]", "[[corundum_grit]]"),
             "eyestone": ("max-hälsa", "max health", 5, "[[diamond_dust]]", "[[diamond_dust]]")}
for gem, (sv_bonus, en_bonus, tier, sv_grit, en_grit) in GEM_BONUS.items():
    SV[gem] = (f"Gem som bara finns i The Rift. Slipas ur [[rough_{gem}]] och sätts i ring eller halsband: {sv_bonus} (starkare än vanliga gems).",
               f"A gem only found in the Rift. Cut from [[rough_{gem}]] and set in a ring or necklace: {en_bonus} (stronger than ordinary gems).")
    SV["rough_" + gem] = (f"Oslipad sten från The Rift. Slipas på [[lapidary_wheel]] till [[{gem}]], minst {sv_grit} (nivå {tier}).",
                          f"An uncut stone from the Rift. Cut on the [[lapidary_wheel]] into [[{gem}]], at least {en_grit} (tier {tier}).")
    SV["flawed_" + gem] = (f"En [[{gem}]] som sprack på [[lapidary_wheel]].", f"A [[{gem}]] that cracked on the [[lapidary_wheel]].")
    SV["flawless_" + gem] = (f"En felfri [[{gem}]]. Ger mycket större bonus i smycken.", f"A flawless [[{gem}]]. Gives a far larger bonus in jewellery.")
assert set(SV) == set(NAMES), set(SV) ^ set(NAMES)

lang_path = A / "lang/en_us.json"
lang = json.loads(lang_path.read_text(encoding="utf-8"))
lang |= {f"item.mechanical.{k}": v for k, v in NAMES.items()}
lang |= {f"item.mechanical.{k}.lore": v for k, v in LORE.items()}
w(lang_path, lang)

CATEGORY = {n: "materials" for n in SV} | {n: "tools" for n in ("thirsting_blade", "gaolbreaker", "eyepiercer", *STAFFS)} | {n: "armor" for n in PIECES}
for file, i in (("registry_notes.json", 0), ("registry_notes_en.json", 1)):
    path = ROOT / "docs" / file
    text = path.read_text(encoding="utf-8")
    notes = json.loads(text)
    notes |= {k: {"text": v[i], "category": CATEGORY[k]} for k, v in SV.items()}
    path.write_text(json.dumps(notes, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
print(f"rift items: {len(NAMES)} items")
