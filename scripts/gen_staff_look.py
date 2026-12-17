"""The Staff looks like its parts (docs/staff-crafting-plan.md "Dynamisk textur", magic/Staffs.look, client/StaffLook).

items/mage_staff.json: a select on the display context. The GUI, ground, frame and shelf show a composite of flat 16x16
layers (item/generated); the hand shows a composite of 3D models about body height (the Walking Staff's size and hold).
Both are seven selects on the item model property mechanical:staff_part:
  log1 / log2  lower / upper shaft: every wood's own bark, sampled from its log texture (the source the rough logs use);
               held: a 1.5-wide pole wearing the log texture itself. Moonwood: its own pale blue-white shaft with glow
               flecks (the held one glows faintly).
  bench        ferrule at the joint and the foot cap: bronze (Novice bench) or silver (the Order's Arcane bench).
  element      the head setting, one design per element (HEADS: pixel grids, metal/bone/wood per element). The held head is
               the same grid built as cubes, in two crossed planes for the round settings.
  gem          the stone (StaffStats.stoneKey): every cut and flawless tier 1-4 gem in its own palette and cut; flawless
               ones are clearer, carry a sparkle and a thin rim in their second element's colour (a Flawless Opal one per
               possible second element); magic gems and the Wizard stones for the Arcane bench later.
  dust         Arcane Dust a faint violet shimmer round the stone, Superior Arcane Dust a stronger golden glow.
  rune         the rune inscribed on it (magic/Runes.look): a dark band burnt into the upper shaft with the rune's sign glowing
               on it, in its own colour; none without a rune.
Layers are drawn in that order (later ones cover earlier ones' pixels, as vanilla's layered items do).
Generator order: after gen_staff_bench.py (it no longer writes items/mage_staff.json). Textures and models are its own;
nothing later in the chain touches them. Run: python scripts/gen_staff_look.py [--sheet <png>]
"""
import io
import json
import random
import re
import sys
import zipfile
from pathlib import Path

from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parent))
from gem_table import GEMS  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
A = RES / "assets/mechanical"
TEX = A / "textures/item/staff"
MODELS = A / "models/item/staff"
M = "mechanical:"
JAR = zipfile.ZipFile(ROOT / "build/moddev/artifacts/minecraft-patched-26.3.0.95-merged.jar")
JAVA = ROOT / "src/main/java/com/mechanical"

WOODS = re.findall(r'"([a-z_]+)"', re.search(r"List<String> WOODS = List\.of\((.*?)\);", (JAVA / "Mechanical.java").read_text(encoding="utf-8"), re.S).group(1))
ELEMENTS = {k.lower(): int(c, 16) for k, c in re.findall(r"([A-Z]+)\(0x([0-9A-F]{6}), (?:true|false)\)", (JAVA / "magic/Element.java").read_text(encoding="utf-8"))}
assert len(WOODS) == 51 and "moonwood" in WOODS, WOODS
assert len(ELEMENTS) == 19, ELEMENTS
# a Flawless Opal's second element is drawn from these (StaffStats.OPAL_SECONDS)
OPAL_SECONDS = ["fire", "water", "ice", "earth", "wind", "lightning", "nature", "light", "shadow", "death", "blood"]
# the gems' table (StaffStats static block): name -> (second element or None)
TABLE = {"garnet": "blood", "carnelian": "earth", "agate": "nature", "jasper": "fire", "amber": "fire", "chalcedony": "water",
         "clear_quartz": None, "topaz": "fire", "jade": "earth", "opal": None, "turquoise": "water", "rose_quartz": "water",
         "citrine": "fire", "smoky_quartz": "earth", "aquamarine": "wind", "celestine": "light", "amethyst": "light",
         "sapphire": "ice", "peridot": "light", "fluorite": "lightning", "tourmaline": "earth", "bloodstone": "earth",
         "emerald": "water", "ruby": "blood", "diamond": "lightning", "moonstone": "arcane"}
MAGIC = ["bleedstone", "flawless_bleedstone", "duskglass", "flawless_duskglass", "grave_onyx", "flawless_grave_onyx", "eyestone",
         "flawless_eyestone", "seers_eye", "emberheart", "dawnstone", "nightglass", "starfall_shard", "phantom_eye"]

Px = tuple


def hx(h):
    h = h.lstrip("#")
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4)) + (255,)


def rgb(i):
    return ((i >> 16) & 255, (i >> 8) & 255, i & 255, 255)


def mix(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3)) + (255,)


def scale(c, f):
    return tuple(max(0, min(255, int(c[i] * f))) for i in range(3)) + (255,)


def lum(c):
    return 0.3 * c[0] + 0.59 * c[1] + 0.11 * c[2]


def blank():
    return Image.new("RGBA", (16, 16), (0, 0, 0, 0))


def put(img, x, y, c):
    if 0 <= x < 16 and 0 <= y < 16 and c:
        img.putpixel((x, y), c)


def first_frame(path):
    img = Image.open(path).convert("RGBA")
    return img.crop((0, 0, img.width, img.width))


# ---------------------------------------------------------------- geometry of the 16x16 icon
# The shaft runs bottom-left to top-right like the Rift staffs: row y holds 4 pixels from x = 14 - y (outline, lit core,
# shaded core, outline). The head sits upright at the top right round a 4x4 socket (x 9-12, y 3-6); its neck covers row 7.
SOCKET = [(x, y) for y in range(3, 7) for x in range(9, 13)]
LOWER, UPPER, FERRULE, NECK = [12, 13, 14, 15], [7, 8, 9, 10], 11, 7


def row(y):
    return [(14 - y + i, y) for i in range(4)]


# ---------------------------------------------------------------- woods
def log_texture(wood):
    path = f"assets/minecraft/textures/block/{wood}_log.png"
    if path in JAR.namelist():
        return Image.open(io.BytesIO(JAR.read(path))).convert("RGBA"), "minecraft:block/" + wood + "_log"
    return first_frame(A / f"textures/block/{wood}_log.png"), M + "block/" + wood + "_log"


def bark_palette(img):
    """dark, mid, light as gen_rough_log_textures.palette takes them (the rough logs' own colours)."""
    px = sorted({img.getpixel((x, y))[:3] for x in range(16) for y in range(16)}, key=sum)
    return [px[len(px) // 6] + (255,), px[len(px) // 2] + (255,), px[5 * len(px) // 6] + (255,)]


MOON_GLOW = [hx("bfe6ff"), hx("e8f8ff"), hx("c8b4ff")]


def shaft(wood, rows, seed):
    """The wood's stretch of the shaft. Each core pixel is the log texture's own pixel down one bark column (so birch keeps
    its black marks and cherry its bands), pushed toward the light or shade side; the outline is the bark's dark shade."""
    img = blank()
    tex, _ = log_texture(wood)
    dark, mid, light = bark_palette(tex)
    outline = scale(dark, 0.62)
    for i, y in enumerate(rows):
        t = (seed * 5 + i * 3) % 16
        a, b = tex.getpixel((5, t)), tex.getpixel((10, (t + 7) % 16))
        lit = mix(a, light, 0.35)
        shade = mix(b, dark, 0.3)
        if wood == "moonwood":  # pale blue-white with glow flecks running up the grain
            lit, shade = mix(a, hx("eef6ff"), 0.45), mix(b, hx("9cb2d4"), 0.3)
            outline = hx("5c6c8e")
        (x0, _), (x1, _), (x2, _), (x3, _) = row(y)
        put(img, x0, y, outline)
        put(img, x1, y, lit)
        put(img, x2, y, shade)
        put(img, x3, y, scale(outline, 0.9))
    if wood == "moonwood":
        fl = {LOWER[0]: (1, 0), LOWER[2]: (2, 2), UPPER[1]: (1, 1), UPPER[3]: (2, 0)}
        for y, (k, c) in fl.items():
            if y in rows:
                put(img, row(y)[k][0], y, MOON_GLOW[c])
    return img


# ---------------------------------------------------------------- bench: ferrule and foot cap
BENCH = {"novice": [hx("4e3212"), hx("8a5e22"), hx("c69440"), hx("eccb7a")],
         "arcane": [hx("3a4250"), hx("8a96a6"), hx("c8d2dc"), hx("f4f8fc")]}


def bench(metal):
    img = blank()
    (x0, y), (x1, _), (x2, _), (x3, _) = row(FERRULE)
    put(img, x0, y, metal[0])
    put(img, x1, y, metal[3])
    put(img, x2, y, metal[2])
    put(img, x3, y, metal[1])
    put(img, x3 + 1, y, metal[0])  # the band stands proud of the wood
    put(img, 0, 15, metal[2])  # the foot cap over the lowest row, cut off by the sprite's edge
    put(img, 1, 15, metal[1])
    put(img, 2, 15, metal[0])
    return img


# ---------------------------------------------------------------- heads
# 10 columns = x 6..15, rows 0..7; the socket is columns 3-6, rows 3-6 (the stone covers it; what shows at a round
# stone's corners is the setting). Legend: o outline, 1-4 the material dark -> light, a-c a second material, g/G/W glow
# (the element's colour, lighter, white-hot), k black. Row 7 also gets the neck over the shaft's top where the grid is empty.
# cross: the held head is built in two crossed planes (round settings); else one thicker plane.
HEADS = {
    "fire": dict(mat="1a1410 3a302a 5e524a 8a7a6e b0a090", glow="e8542a ffb03a fff0a0", cross=True, grid=[
        ".g..WG..g.",
        ".3g.GG.g3.",
        "o23g..g32o",
        ".o2G..G2o.",
        "..3....3..",
        "..2....2..",
        "..o3..3o..",
        "...o22o..."]),
    "water": dict(mat="123a3a 1e5c5a 2f8a84 52b4a8 9ee0d2", glow="3a78e0 9ccaff e8f4ff", cross=False, grid=[
        "....43....",
        "...3oo4...",
        "..3o..o3..",
        ".3o....o3.",
        ".2o....o2g",
        ".o2....2o.",
        "..o2..2o.G",
        "...o22o..."]),
    "ice": dict(mat="3a4250 687484 9aa6b4 c8d2dc eef4fa", glow="5a9ec8 9ed8f2 e4f8ff", sec="5a9ec8 9ed8f2 e4f8ff", cross=True, grid=[
        "....cc....",
        ".c..bc..c.",
        ".bc.ab.cb.",
        "..ba..ab..",
        "..........",
        "..3....3..",
        "..2o..o2..",
        "..o3223o.."]),
    "earth": dict(mat="2e2620 5a4a3c 7e6a56 a08a70 c0aa8a", sec="80562a c48c40 ecb86a", cross=True, grid=[
        "..........",
        "..o3443o..",
        ".o3o22o3o.",
        "o32....23o",
        "o2b....b2o",
        "o21....12o",
        ".o2b..b2o.",
        "..o2bb2o.."]),
    "wind": dict(mat="5c6670 9aa4ac c8d0d4 e6ecee ffffff", cross=False, grid=[
        "4........4",
        "34......43",
        "234....432",
        "o23....32o",
        ".o2....2o.",
        "..o....o..",
        "..o3..3o..",
        "...o22o..."]),
    "lightning": dict(mat="4a1e0e 7a3418 b0562a d8804a f0b080", glow="e0c840 f4ec8a ffffd0", cross=False, grid=[
        "......GW..",
        ".4...GG.4.",
        ".32.GW.32.",
        "..2o...2..",
        "..2....2o.",
        ".o3....3..",
        "..o2..2o..",
        "...o22o..."]),
    "nature": dict(mat="2a2010 4e3a1c 6e5428 8a6c38 a8885a", sec="2e6a22 4cae48 8edc6a", cross=False, grid=[
        "...2332...",
        "..3o..o3c.",
        ".bc....o2b",
        "..b.....2.",
        "........2c",
        "......b2..",
        "..o3..3o..",
        "...o22o..."]),
    "light": dict(mat="5a3a06 a06a10 d8a020 f4d050 fff4b0", glow="f0c040 fff0a0 fffbe6", cross=True, grid=[
        "....GG....",
        ".G..33..G.",
        "..3o22o3..",
        ".3o....o3.",
        "G32....23G",
        ".3o....o3.",
        "..3o..o3..",
        ".G.o22o.G."]),
    "shadow": dict(mat="0c0812 1c1424 2e2238 483858 6a5480", glow="5a2e78 a070d0 e0c8ff", cross=True, grid=[
        "....43....",
        ".3..32..3.",
        ".2o.21.o2.",
        ".o2o..o2o.",
        "..2....2..",
        ".G1....1G.",
        "..o1..1o..",
        "...o11o..."]),
    "death": dict(mat="4a4636 7b7e6b b0ab90 d8d3b8 f4f1e0", glow="8a9a7a c8e0b0 eef8e0", cross=True, grid=[
        "...3443...",
        "..3k44k3..",
        "...3443...",
        ".o4....4o.",
        "o43....34o",
        ".o3....3o.",
        "..o3..3o..",
        "...o33o..."]),
    "blood": dict(mat="200608 4a0e14 6e1a20 943030 b85048", glow="8e1626 e04050 ffb0b8", cross=True, grid=[
        "3........3",
        "o3......3o",
        ".o3.33.3o.",
        "..2o..o2..",
        "..2....2..",
        ".o2....2o.",
        "..o2..2og.",
        "...o22o.G."]),
    "arcane": dict(mat="3a4250 687484 9aa6b4 c8d2dc eef4fa", glow="a060e8 c8a0ff f0e4ff", cross=True, grid=[
        "...3443...",
        "..3o..o3..",
        ".3o....o3.",
        ".2......2.",
        "G2......2G",
        ".2......2.",
        ".o3....3o.",
        "..o3223o.."]),
    "rift": dict(mat="08040a 1a0c18 2c1426 44203a 603050", glow="c0306a ff6aa0 ffd0e0", cross=False, grid=[
        ".g....3...",
        "..3..43.G.",
        ".o2g.32o..",
        "G3o....3..",
        ".2.....2g.",
        ".o2....o2.",
        "..o2..2o..",
        "...o22o..."]),
    "soul": dict(mat="10161a 24303a 3a4a56 586c78 8098a4", glow="3ab8b0 7ae0d8 d8fffa", cross=True, grid=[
        "....GG....",
        "...3gg3...",
        "..32oo23..",
        "..2....2..",
        ".g2....2g.",
        "..2....2..",
        "..32..23..",
        "...o22o..."]),
    "mind": dict(mat="4a2030 8a4a5a c07888 e0a8b4 fad8e0", glow="e08ae8 f4c0f8 fff0ff", cross=False, grid=[
        "..G.GG.G..",
        "...3333...",
        ".33o..o33.",
        "3o......o3",
        "o2......2o",
        ".o3....3o.",
        "..o3333o..",
        "...o22o..."]),
    "celestial": dict(mat="4a4a6a 8a8aaa c0c8e0 e4ecff ffffff", glow="c8d8ff eef4ff ffffff", cross=True, grid=[
        "....44....",
        "W...33...W",
        "....32....",
        ".32....23.",
        "43......34",
        ".32....23.",
        "...o..o...",
        "...o44o..."]),
    "moon": dict(mat="2e3446 5a6478 8e98ac c4ccda eef2fa", glow="b4c8f0 dce8ff ffffff", cross=False, grid=[
        ".4......4.",
        ".34....43.",
        "o33....33o",
        "o3......3o",
        "o3......3o",
        ".o3....3o.",
        "..o3333o..",
        "...o22o..."]),
    "dawn": dict(mat="5a2a10 a0502a d8804a f4b070 ffe0b0", glow="ffb070 ffd8a0 fff4e0", cross=False, grid=[
        "..G.GG.G..",
        ".G......G.",
        "G..o44o..G",
        "..o....o..",
        "..........",
        "4333..3334",
        ".o2....2o.",
        "..o2222o.."]),
    "ember": dict(mat="2a1606 4e2e10 7a4a1e a8703a c89860", glow="ff7a1e ffc060 fff0a0", cross=True, grid=[
        "...g..g...",
        "..g.Gg.g..",
        "...gGWg...",
        "o3o....o3o",
        ".o3....3o.",
        "..3....3..",
        "..o3GG3o..",
        "...o22o..."]),
}
assert set(HEADS) == set(ELEMENTS), set(HEADS) ^ set(ELEMENTS)


def ramp(s):
    return [hx(c) for c in s.split()]


def legend(head):
    mat = ramp(head["mat"])
    out = {"o": mat[0], "1": mat[1], "2": mat[2], "3": mat[3], "4": mat[4], "k": hx("08080a")}
    for ch, c in zip("gGW", ramp(head["glow"]) if "glow" in head else []):
        out[ch] = c
    for ch, c in zip("abc", ramp(head["sec"]) if "sec" in head else []):
        out[ch] = c
    return out


def head_icon(element):
    h = HEADS[element]
    lg = legend(h)
    img = blank()
    for r, line in enumerate(h["grid"]):
        assert len(line) == 10, (element, line)
        for c, ch in enumerate(line):
            if ch != ".":
                put(img, 6 + c, r, lg[ch])
    mat = ramp(h["mat"])
    for (x, y), c in zip(row(NECK), (mat[0], mat[3], mat[2], mat[0])):  # the neck closing over the shaft's top
        if img.getpixel((x, y))[3] == 0:
            put(img, x, y, c)
    return img


# ---------------------------------------------------------------- stones
PAL = {g["name"]: [tuple(c) + (255,) for c in g["pal"]] for g in GEMS}
PAL |= {"diamond": [(120, 150, 160, 255), (170, 205, 212, 255), (206, 236, 240, 255), (232, 250, 252, 255), (255, 255, 255, 255)],
        "emerald": [(6, 60, 30, 255), (14, 110, 54, 255), (30, 160, 80, 255), (90, 210, 130, 255), (190, 250, 210, 255)],
        "amethyst": [(52, 26, 90, 255), (92, 50, 150, 255), (140, 90, 200, 255), (186, 140, 232, 255), (230, 206, 255, 255)]}
assert set(TABLE) <= set(PAL), set(TABLE) - set(PAL)

# 4 wide, rows from y 2 (6 rows: y 2..7; the socket is rows y 3..6); digits = palette index, '.' none
CUTS = {
    "round": ["....", ".34.", "4432", "3321", ".21.", "...."],      # brilliant: table lit top left
    "oval": [".34.", "4432", "3332", "3221", ".21.", "...."],       # taller
    "cushion": ["....", "3443", "4332", "3221", "2110", "...."],    # square with soft corners shading
    "step": ["....", "4443", "4323", "4213", "3110", "...."],       # emerald cut: concentric steps
    "trillion": ["....", "4443", "3332", ".21.", ".10.", "...."],   # triangle point down
    "drop": [".4..", ".43.", "4432", "3321", ".21.", "...."],       # pear, point up
    "marquise": [".4..", "443.", "4332", "3221", ".211", "..1."],   # long, pointed both ends, tilted with the staff
    "point": [".4..", "443.", "4332", "4321", "3321", "...."],      # a crystal point (prism), tip up
    "cabochon": ["....", ".33.", "3442", "3332", ".22.", "...."],   # dome: one big soft highlight
    "slab": ["....", "3333", "3443", "2222", "1111", "...."],       # carved disc / banded slice
    "nugget": ["....", ".33.", "3432", "2322", ".21.", "...."],     # tumbled, mottled
    "octa": [".4..", "443.", "4432", ".322", "..1.", "...."],       # octahedron
}
SHAPE = {"garnet": "round", "ruby": "oval", "sapphire": "cushion", "topaz": "step", "jade": "slab", "opal": "cabochon",
         "turquoise": "nugget", "peridot": "trillion", "amber": "drop", "clear_quartz": "point", "rose_quartz": "cushion",
         "citrine": "drop", "smoky_quartz": "marquise", "aquamarine": "step", "fluorite": "octa", "celestine": "trillion",
         "moonstone": "cabochon", "tourmaline": "point", "agate": "slab", "jasper": "nugget", "carnelian": "nugget",
         "chalcedony": "cabochon", "bloodstone": "nugget", "diamond": "round", "emerald": "step", "amethyst": "point"}
# markings drawn over the cut: (x, y) in the 4x6 cut grid -> colour
MARKS = {
    "opal": {(1, 2): hx("ff6a8a"), (2, 3): hx("5ad88a"), (1, 4): hx("6a9aff"), (2, 2): hx("ffd050")},
    "turquoise": {(1, 2): hx("2a3a30"), (2, 3): hx("3a3226"), (0, 3): hx("2a3a30")},
    "bloodstone": {(1, 2): hx("c0202a"), (2, 3): hx("e03030"), (0, 3): hx("a01820")},
    "jasper": {(1, 2): hx("e0a060"), (2, 4): hx("5a1c0c")},
    "agate": {(0, 2): hx("f0e8e0"), (1, 2): hx("f0e8e0"), (2, 2): hx("f0e8e0"), (3, 2): hx("f0e8e0")},
    "moonstone": {(1, 2): hx("9ac8ff"), (2, 2): hx("c8e0ff")},
    "tourmaline": {(0, 3): hx("3c8a4a"), (1, 3): hx("4ca85a"), (2, 3): hx("2c6a38"), (0, 4): hx("2c6a38"), (1, 4): hx("3c8a4a"),
                   (2, 4): hx("1c4a26"), (3, 4): hx("1c4a26")},
    "fluorite": {(1, 3): hx("4ae0b0"), (2, 3): hx("3ab890"), (2, 4): hx("2a9070")},
}


def magic_palette(name):
    """A magic gem's or Wizard stone's colours, from its own item texture (first frame): five shades by brightness."""
    img = first_frame(A / f"textures/item/{name}.png")
    px = sorted((p for p in img.getdata() if p[3] > 0), key=lum)
    return [px[int(len(px) * q)] for q in (0.1, 0.3, 0.55, 0.78, 0.97)]


MAGIC_SHAPE = {"bleedstone": "drop", "duskglass": "point", "grave_onyx": "slab", "eyestone": "cabochon", "seers_eye": "cabochon",
               "emberheart": "round", "dawnstone": "oval", "nightglass": "octa", "starfall_shard": "marquise", "phantom_eye": "cabochon"}
MAGIC_MARKS = {"eyestone": {(1, 2): hx("101010"), (2, 2): hx("101010"), (1, 3): hx("101010"), (2, 3): hx("f0e060")},
               "seers_eye": {(1, 2): hx("2040a0"), (2, 2): hx("2040a0"), (1, 3): hx("102060"), (2, 3): hx("ffffff")},
               "grave_onyx": {(0, 3): hx("8a8a90"), (1, 3): hx("8a8a90"), (2, 3): hx("8a8a90"), (3, 3): hx("8a8a90")},
               "emberheart": {(1, 2): hx("fff0a0"), (2, 3): hx("ffd060")},
               "nightglass": {(1, 2): hx("ffffff"), (2, 4): hx("c8d8ff")},
               "phantom_eye": {(0, 2): hx("3cb054"), (1, 2): hx("0c0a1c"), (2, 2): hx("f0ffb4"), (3, 2): hx("68ce54"), (0, 3): hx("2c8c54"),
                               (1, 3): hx("0c0a1c"), (2, 3): hx("b8f66e"), (3, 3): hx("2c8c54")}}


def stone(pal, shape, marks, flawless=False, rim=None, seed=0):
    """The stone in the socket (x 9-12): the cut's pattern in the gem's palette (0 dark .. 4 light)."""
    img = blank()
    grid = CUTS[shape]
    cells = {}
    for r, line in enumerate(grid):
        for c, ch in enumerate(line):
            if ch != ".":
                col = pal[int(ch)]
                if flawless:  # clearer and brighter
                    col = mix(col, pal[min(4, int(ch) + 1)], 0.5)
                cells[(c, r)] = col
    for (c, r), col in marks.items():
        if (c, r) in cells:
            cells[(c, r)] = col
    for (c, r), col in cells.items():
        put(img, 9 + c, 2 + r, col)
    if flawless:
        top = min(cells, key=lambda p: (p[0] + p[1], p[1]))
        put(img, 9 + top[0], 1 + top[1], hx("ffffff"))
        # a four-point sparkle off the stone's upper right
        for dx, dy, f in ((0, 0, 1.0), (1, 0, 0.55), (-1, 0, 0.55), (0, 1, 0.55), (0, -1, 0.55)):
            x, y = 14 + dx, 2 + dy
            put(img, x, y, mix(hx("fff8d0"), hx("ffffff"), f) if f == 1.0 else hx("fff2b0"))
        if rim:  # a thin rim in the second element's colour round the stone's lower edge
            edge = set()
            for (c, r) in cells:
                for dc, dr in ((1, 0), (-1, 0), (0, 1)):
                    q = (c + dc, r + dr)
                    if q not in cells and dr >= 0 and r >= 2:
                        edge.add(q)
            for c, r in edge:
                put(img, 9 + c, 2 + r, rim if (c + r) % 2 else scale(rim, 0.78))
    return img


def gem_stones():
    out = {}
    for name, second in TABLE.items():
        pal, shape, marks = PAL[name], SHAPE[name], MARKS.get(name, {})
        out[name] = stone(pal, shape, marks)
        if name == "opal":
            for e in OPAL_SECONDS:
                out[f"flawless_opal_{e}"] = stone(pal, shape, marks, True, rgb(ELEMENTS[e]))
        else:
            out["flawless_" + name] = stone(pal, shape, marks, True, rgb(ELEMENTS[second]) if second else hx("f4f8fc"))
    for name in MAGIC:
        base = name.replace("flawless_", "")
        pal = magic_palette(base)
        out[name] = stone(pal, MAGIC_SHAPE[base], MAGIC_MARKS.get(base, {}), name.startswith("flawless_"), None)
    return out


# ---------------------------------------------------------------- dust
def dust(superior):
    img = blank()
    if superior:  # a golden glow: a bright star and motes round the stone
        a, b, c = hx("ffb030"), hx("ffd870"), hx("fff6d0")
        for p, col in (((8, 2), b), ((8, 1), c), ((7, 2), a), ((14, 5), c), ((15, 6), b), ((7, 5), a), ((13, 1), b), ((10, 1), c)):
            put(img, *p, col)
    else:  # a faint violet shimmer
        a, b = hx("a060e8"), hx("e0c8ff")
        for p, col in (((8, 2), b), ((14, 6), a), ((7, 5), a)):
            put(img, *p, col)
    return img


# ---------------------------------------------------------------- runes
# D the burnt band, G the glow, c its heart (the rune items' own colours); icon: rows 8-10 of the shaft; held: the sign, 3x5
RUNES = {
    "rune_of_flame": dict(pal="4a1608 ff9628 ffe68c", icon=["DcGD", "DGcD", "DcGD"], sign=[".#.", "##.", "#.#", "#.#", ".#."]),
    "rune_of_frost": dict(pal="16324e 7ed4ff ecfaff", icon=["DcGD", "DccD", "DGcD"], sign=["#.#", ".#.", "###", ".#.", "#.#"]),
    "rune_of_light": dict(pal="4e3606 ffd454 fff0aa", icon=["DGcD", "DccD", "DcGD"], sign=[".#.", "###", "#.#", "###", ".#."]),
    "rune_of_storm": dict(pal="3a3658 f4e25c fffddc", icon=["DcGD", "DGcD", "DcGD"], sign=[".##", "##.", ".##", "##.", "#.."]),
    "rune_of_gale": dict(pal="2c4a48 b0e8d6 f6fffb", icon=["DGcD", "DcGD", "DGcD"], sign=["###", "..#", "###", "#..", "###"]),
    "rune_of_stone": dict(pal="3e2610 ce8a42 ffd696", icon=["DccD", "DGGD", "DccD"], sign=[".#.", "###", "#.#", "#.#", "###"]),
    "rune_of_growth": dict(pal="22380e 92ce30 e6fa8c", icon=["DcGD", "DccD", "DGGD"], sign=["#.#", "###", ".#.", "###", ".#."]),
    "rune_of_shade": dict(pal="1c1030 864ec4 dab8ff", icon=["DGcD", "DGGD", "DcGD"], sign=["###", "#..", "##.", "#..", "###"]),
    "rune_of_grave": dict(pal="20281c 9eb87c e8f2ce", icon=["DccD", "DccD", "DGcD"], sign=[".#.", "###", ".#.", ".#.", "###"]),
    "rune_of_blood": dict(pal="3c060c ce1e2e ff968e", icon=["DGcD", "DcGD", "DccD"], sign=[".#.", ".#.", "#.#", "#.#", ".#."]),
    "rune_of_mind": dict(pal="3a1640 e286e8 ffe6ff", icon=["DcGD", "DGGD", "DGcD"], sign=["##.", "..#", ".##", "#..", ".##"]),
    "rune_of_brood": dict(pal="1a1840 7c70e8 beff8c", icon=["DGGD", "DcGD", "DGGD"], sign=["#.#", "#.#", "###", ".#.", ".#."]),
    "rune_of_ward": dict(pal="12381c 6ee064 ccffb8", icon=["DccD", "DGcD", "DGGD"], sign=[".#.", "###", ".#.", ".#.", ".#."]),
}
RUNE_TOP = 8


def rune_icon(rune):
    img = blank()
    pal = dict(zip("DGc", ramp(rune["pal"])))
    for r, line in enumerate(rune["icon"]):
        for (x, y), ch in zip(row(RUNE_TOP + r), line):
            put(img, x, y, pal[ch])
    return img


# ---------------------------------------------------------------- held: 3D models
S = 0.85          # one icon pixel of the head, in model units
STONE_C = 27.0    # the stone's centre height
SHAFT_TOP = 23.0
DISPLAY = {
    "thirdperson_righthand": {"rotation": [72, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
    "thirdperson_lefthand": {"rotation": [72, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
    "firstperson_righthand": {"rotation": [0, -90, 8], "translation": [1.5, -2, 0], "scale": [0.6, 0.6, 0.6]},
    "firstperson_lefthand": {"rotation": [0, 90, -8], "translation": [1.5, -2, 0], "scale": [0.6, 0.6, 0.6]},
}  # gen_staffs.DISPLAY: upright in the hand, the grip at model y 8 in the fist


def box(frm, to, tex, uv, light=0, faces="nsewud", tint=False):
    names = {"n": "north", "s": "south", "e": "east", "w": "west", "u": "up", "d": "down"}
    e = {"from": [round(v, 3) for v in frm], "to": [round(v, 3) for v in to],
         "faces": {names[f]: {"uv": uv, "texture": tex} for f in faces}}
    if light:
        e["light_emission"] = light
    return e


def held_shaft(wood, lower):
    _, ref = log_texture(wood)
    y0, y1 = (-4, 10) if lower else (11, SHAFT_TOP)
    light = 0
    if wood == "moonwood":
        ref, light = M + "item/staff/moonwood_shaft", 6
    side = [6, 0, 8, 16] if lower else [3, 0, 5, 16]
    return {"textures": {"wood": ref, "particle": ref}, "elements": [box([7.25, y0, 7.25], [8.75, y1, 8.75], "#wood", side, light, "nsew"),
                                                                     box([7.25, y0, 7.25], [8.75, y1, 8.75], "#wood", [7, 7, 9, 9], light, "ud")]}


def moonwood_shaft():
    """The held Moonwood pole's texture: the moonwood log's pale bark, glow flecks along the grain."""
    tex, _ = log_texture("moonwood")
    img = tex.copy()
    rnd = random.Random(7)
    for y in range(16):
        for x in range(16):
            img.putpixel((x, y), mix(img.getpixel((x, y)), hx("e4f0ff"), 0.5))
    for _ in range(14):
        img.putpixel((rnd.randrange(16), rnd.randrange(16)), MOON_GLOW[rnd.randrange(3)])
    return img


def pixel_uv(x, y):
    return [x, y, x + 1, y + 1]


def held_bench(name):
    t = "#parts"
    ferrule = box([7, 10, 7], [9, 11, 9], t, pixel_uv(*row(FERRULE)[1]))
    ferrule_lo = box([7.05, 9.6, 7.05], [8.95, 10, 8.95], t, pixel_uv(*row(FERRULE)[0]))
    cap = box([7, -4.6, 7], [9, -3, 9], t, pixel_uv(0, 15))
    tip = box([7.5, -5.4, 7.5], [8.5, -4.6, 8.5], t, pixel_uv(2, 15))
    return {"textures": {"parts": M + f"item/staff/bench_{name}", "particle": M + f"item/staff/bench_{name}"},
            "elements": [ferrule, ferrule_lo, cap, tip]}


GLOW = set("gGW")


def runs(line):
    """Runs of one character in a grid row: (start column, length, char)."""
    out, c = [], 0
    while c < len(line):
        ch = line[c]
        n = 1
        while c + n < len(line) and line[c + n] == ch:
            n += 1
        if ch != ".":
            out.append((c, n, ch))
        c += n
    return out


def head_cols(element):
    """Which pixel of the head's icon texture shows each legend character (the model samples the icon itself)."""
    grid = HEADS[element]["grid"]
    where = {}
    for r, line in enumerate(grid):
        for c, ch in enumerate(line):
            if ch != "." and ch not in where:
                where[ch] = (6 + c, r)
    return where


def held_head(element):
    h = HEADS[element]
    where = head_cols(element)
    els = []
    socket = {(c, r) for c in range(3, 7) for r in range(3, 7)}
    planes = ("z", "x") if h["cross"] else ("z",)
    depth = S if h["cross"] else 2 * S
    for r, line in enumerate(h["grid"]):
        y1 = STONE_C + (5 - r) * S
        y0 = y1 - S
        for c0, n, ch in runs(line):
            cols = [c for c in range(c0, c0 + n) if (c, r) not in socket]  # the stone fills the socket
            if not cols:
                continue
            # split again where the socket cut the run
            parts, cur = [], [cols[0]]
            for c in cols[1:]:
                if c == cur[-1] + 1:
                    cur.append(c)
                else:
                    parts.append(cur)
                    cur = [c]
            parts.append(cur)
            for seg in parts:
                a, b = 8 + (seg[0] - 5) * S, 8 + (seg[-1] + 1 - 5) * S
                uv = pixel_uv(*where[ch])
                light = 12 if ch in GLOW else 0
                for i, plane in enumerate(planes):
                    lo, hi = 8 - depth / 2, 8 + depth / 2
                    if plane == "z":  # the main plane: faces the camera in first and third person (both look along the model's x)
                        els.append(box([lo, y0, a], [hi, y1, b], "#head", uv, light))
                    elif (seg[0] >= 3 and seg[-1] <= 6) or 3 <= r <= 6:
                        continue  # the middle columns are already there; beside the stone the turned plane would cover it
                    else:
                        els.append(box([a, y0, lo], [b, y1, hi], "#head", uv, light))
    # the collar from the shaft's top up into the setting, and the setting's floor under the stone
    bottom = STONE_C - 3 * S
    o, mid = pixel_uv(*where["o"]), pixel_uv(*where.get("2", where.get("3", where["o"])))
    els.append(box([7, SHAFT_TOP - 0.5, 7], [9, bottom, 9], "#head", mid))
    els.append(box([6.8, SHAFT_TOP - 0.5, 6.8], [9.2, SHAFT_TOP + 0.3, 9.2], "#head", o))
    return {"textures": {"head": M + f"item/staff/head_{element}", "particle": M + f"item/staff/head_{element}"}, "elements": els}


def held_stone(key, img):
    """The stone as a cube wearing the icon stone's socket pixels on every face (a round cut's corners stay open)."""
    half = 2 * S
    c = STONE_C
    els = [box([8 - half, c - half, 8 - half], [8 + half, c + half, 8 + half], "#stone", [9, 3, 13, 7], 3)]
    if key.startswith("flawless"):
        els.append(box([8.7, c + half - 0.1, 6.0], [9.2, c + half + 0.4, 6.5], "#stone", pixel_uv(14, 2), 15))  # sparkle
        rim = [(x, y) for y in range(3, 8) for x in range(8, 14) if (x, y) not in SOCKET and img.getpixel((x, y))[3]
               and y >= 5 and img.getpixel((x, y))[:3] != (255, 255, 255)]
        if rim:  # the thin rim of the second element: a band round the stone's lower half
            uv = pixel_uv(*rim[0])
            lo, hi = c - half - 0.25, c - half + 0.35
            r0, r1 = 8 - half - 0.2, 8 + half + 0.2
            els += [box([r0, lo, r0], [r1, hi, r0 + 0.3], "#stone", uv, 4), box([r0, lo, r1 - 0.3], [r1, hi, r1], "#stone", uv, 4),
                    box([r0, lo, r0], [r0 + 0.3, hi, r1], "#stone", uv, 4), box([r1 - 0.3, lo, r0], [r1, hi, r1], "#stone", uv, 4)]
    return {"textures": {"stone": M + f"item/staff/stone_{key}", "particle": M + f"item/staff/stone_{key}"}, "elements": els}


def held_dust(name, superior):
    t = "#dust"
    c = STONE_C
    if superior:
        motes = [((5.0, c + 2.6, 7.6), 0.5, (8, 1)), ((10.8, c + 1.4, 8.2), 0.5, (14, 5)), ((7.4, c + 3.4, 10.4), 0.4, (10, 1)),
                 ((8.6, c - 2.2, 5.2), 0.4, (13, 1)), ((4.8, c - 0.6, 9.0), 0.4, (7, 2)), ((11.2, c - 1.6, 6.4), 0.4, (15, 6))]
    else:
        motes = [((5.2, c + 2.2, 7.8), 0.4, (8, 2)), ((10.6, c - 1.2, 8.6), 0.35, (14, 6)), ((8.2, c + 0.4, 10.6), 0.35, (7, 5))]
    els = [box([x, y, z], [x + s, y + s, z + s], t, pixel_uv(*p), 15) for (x, y, z), s, p in motes]
    return {"textures": {"dust": M + f"item/staff/dust_{name}", "particle": M + f"item/staff/dust_{name}"}, "elements": els}


def held_rune(name):
    """The band round the upper shaft and the sign standing proud of it on all four sides, glowing."""
    rune = RUNES[name]
    at = {}
    for r, line in enumerate(rune["icon"]):
        for p, ch in zip(row(RUNE_TOP + r), line):
            at.setdefault(ch, pixel_uv(*p))
    y0, cw, ch_ = 14.6, 0.5, 0.9
    els = [box([7.15, y0 - 0.4, 7.15], [8.85, y0 + 5 * ch_ + 0.4, 8.85], "#rune", at["D"])]
    for r, line in enumerate(rune["sign"]):
        y = y0 + (4 - r) * ch_
        for c0, n, ch in runs(line):
            a, b = 7.25 + c0 * cw, 7.25 + (c0 + n) * cw
            uv = at["c" if r in (1, 2) else "G"]
            els.append(box([a, y, 7.0], [b, y + ch_, 9.0], "#rune", uv, 14, "nsewud"))
            els.append(box([7.0, y, a], [9.0, y + ch_, b], "#rune", uv, 14, "nsewud"))
    return {"textures": {"rune": M + f"item/staff/rune_{name}", "particle": M + f"item/staff/rune_{name}"}, "elements": els}


# ---------------------------------------------------------------- write
def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


def flat(name):
    return {"parent": "minecraft:item/generated", "textures": {"layer0": M + f"item/staff/{name}"}}


def held(obj):
    return {"parent": M + "item/staff/held/base", **obj}


def ref(path):
    return {"type": "minecraft:model", "model": M + "item/staff/" + path}


def select(part, cases, fallback):
    return {"type": "minecraft:select", "property": "mechanical:staff_part", "part": part,
            "cases": [{"when": k, "model": v} for k, v in cases.items()], "fallback": fallback}


def main():
    sheet = sys.argv[sys.argv.index("--sheet") + 1] if "--sheet" in sys.argv else None
    TEX.mkdir(parents=True, exist_ok=True)
    layers = {}
    for i, w in enumerate(WOODS):
        layers[f"lower_{w}"] = shaft(w, LOWER, i)
        layers[f"upper_{w}"] = shaft(w, UPPER, i + 3)
    for b, metal in BENCH.items():
        layers[f"bench_{b}"] = bench(metal)
    for e in ELEMENTS:
        layers[f"head_{e}"] = head_icon(e)
    stones = gem_stones()
    for k, img in stones.items():
        layers[f"stone_{k}"] = img
    layers["dust_arcane_dust"] = dust(False)
    layers["dust_superior_arcane_dust"] = dust(True)
    for k, rune in RUNES.items():
        layers[f"rune_{k}"] = rune_icon(rune)
    keep = {f"{k}.png" for k in layers} | {"moonwood_shaft.png"}
    for p in TEX.glob("*.png"):
        if p.name not in keep:
            p.unlink()
    for k, img in layers.items():
        img.save(TEX / f"{k}.png")
    moonwood_shaft().save(TEX / "moonwood_shaft.png")

    # models: icon/<layer>.json (flat) and held/<layer>.json (3D)
    for p in list(MODELS.glob("**/*.json")):
        p.unlink()
    for k in layers:
        write(MODELS / f"icon/{k}.json", flat(k))
    write(MODELS / "held/base.json", {"gui_light": "front", "display": DISPLAY})
    for w in WOODS:
        write(MODELS / f"held/lower_{w}.json", held(held_shaft(w, True)))
        write(MODELS / f"held/upper_{w}.json", held(held_shaft(w, False)))
    for b in BENCH:
        write(MODELS / f"held/bench_{b}.json", held(held_bench(b)))
    for e in ELEMENTS:
        write(MODELS / f"held/head_{e}.json", held(held_head(e)))
    for k, img in stones.items():
        write(MODELS / f"held/stone_{k}.json", held(held_stone(k, img)))
    write(MODELS / "held/dust_arcane_dust.json", held(held_dust("arcane_dust", False)))
    write(MODELS / "held/dust_superior_arcane_dust.json", held(held_dust("superior_arcane_dust", True)))

    for k in RUNES:
        write(MODELS / f"held/rune_{k}.json", held(held_rune(k)))

    def tree(kind):
        return {"type": "minecraft:composite", "models": [
            select("log1", {w: ref(f"{kind}/lower_{w}") for w in WOODS}, ref(f"{kind}/lower_oak")),
            select("log2", {w: ref(f"{kind}/upper_{w}") for w in WOODS}, ref(f"{kind}/upper_oak")),
            select("bench", {b: ref(f"{kind}/bench_{b}") for b in BENCH}, ref(f"{kind}/bench_novice")),
            select("element", {e: ref(f"{kind}/head_{e}") for e in ELEMENTS}, ref(f"{kind}/head_arcane")),
            select("gem", {k: ref(f"{kind}/stone_{k}") for k in stones}, ref(f"{kind}/stone_clear_quartz")),
            select("dust", {d: ref(f"{kind}/dust_{d}") for d in ("arcane_dust", "superior_arcane_dust")}, {"type": "minecraft:empty"}),
            select("rune", {k: ref(f"{kind}/rune_{k}") for k in RUNES}, {"type": "minecraft:empty"})]}

    write(A / "items/mage_staff.json", {"model": {"type": "minecraft:select", "property": "minecraft:display_context",
        "cases": [{"when": ["gui", "ground", "fixed", "on_shelf"], "model": tree("icon")}], "fallback": tree("held")}})
    print(f"staff look: {len(layers)} layers, {len(stones)} stones")
    if sheet:
        preview(layers, stones, sheet)


def compose(layers, lower, upper, b, e, g, d=None, r=None):
    img = blank()
    for k in (f"lower_{lower}", f"upper_{upper}", f"bench_{b}", f"head_{e}", f"stone_{g}") + ((f"dust_{d}",) if d else ()) + ((f"rune_{r}",) if r else ()):
        img.alpha_composite(layers[k])
    return img


def preview(layers, stones, path):
    """A sheet at 8x: every head (oak, a cut agate-like stone of its own element), every wood, every stone, sample staffs."""
    tiles = []
    ex = {"fire": "ruby", "water": "sapphire", "ice": "chalcedony", "earth": "agate", "wind": "turquoise", "lightning": "topaz",
          "nature": "emerald", "light": "diamond", "shadow": "nightglass", "death": "smoky_quartz", "blood": "bloodstone", "arcane": "amethyst",
          "rift": "bleedstone", "soul": "grave_onyx", "mind": "eyestone", "celestial": "starfall_shard", "moon": "nightglass",
          "dawn": "dawnstone", "ember": "emberheart"}
    for e in ELEMENTS:
        tiles.append(compose(layers, "oak", "oak", "novice", e, ex[e]))
    for w in WOODS:
        tiles.append(compose(layers, w, w, "novice", "arcane", "clear_quartz"))
    for k in stones:
        tiles.append(compose(layers, "spruce", "spruce", "novice", "arcane", k))
    tiles += [compose(layers, "moonwood", "moonwood", "arcane", "fire", "flawless_ruby", "superior_arcane_dust"),
              compose(layers, "oak", "moonwood", "novice", "water", "sapphire", "arcane_dust"),
              compose(layers, "birch", "spruce", "novice", "arcane", "amethyst", "arcane_dust"),
              compose(layers, "yew", "yew", "arcane", "soul", "grave_onyx", "superior_arcane_dust")]
    tiles += [compose(layers, w, w, "novice", e, g, None, r) for w in ("oak", "birch", "moonwood") for e, g, r in (
        ("fire", "ruby", "rune_of_flame"), ("ice", "chalcedony", "rune_of_frost"), ("light", "diamond", "rune_of_light"), ("arcane", "amethyst", "rune_of_ward"))]
    n = 10
    k = 8
    out = Image.new("RGBA", (n * (16 * k + 8), ((len(tiles) + n - 1) // n) * (16 * k + 8)), (139, 139, 139, 255))
    for i, t in enumerate(tiles):
        out.alpha_composite(t.resize((16 * k, 16 * k), Image.NEAREST), ((i % n) * (16 * k + 8) + 4, (i // n) * (16 * k + 8) + 4))
    out.save(path)


if __name__ == "__main__":
    main()
