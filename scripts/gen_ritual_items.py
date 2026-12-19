"""The Ritual Circles' boss loot (com.mechanical.ritual.items.RitualItems; docs/ritual-circles-plan.md phase 6):

- 16x16 item sprites for the 18 uniques and the 30 boss drops (2 materials, 2 curios, 1 trophy per boss), drawn in the
  pixel style of scripts/riftitem_art.py (outline '1', ramp '1'..'5' dark to light, light from the upper left), one theme
  per boss: ice (Hoarwight), gold and sand (Sun-Scoured King), heartwood and rot (Rootmother), bog (Drowned Mother),
  stone and molten core (Stonehewn), bone and chalk (Barrow King)
- the five cloaks' cape (textures/entity/cloak/<id>.png) and humanoid equipment layer, recoloured from the Otter Fur Cape's
- models (weapons handheld), item definitions, equipment assets, lang (en_us), tags: mechanical:ritual_boss_drops/<group>
  (+ <group>_material, what the boss's uniques are repaired with), mechanical:ritual_uniques/<slot>, and the uniques added to
  the slot tags (equipment/*), mechanical:gem_tools (weapons, one gem), minecraft:swords/axes/chest_armor
- a contact sheet of every sprite, x8, in build/ritual_items_sheet.png

Usage: python scripts/gen_ritual_items.py. Deterministic.
"""
import json
import sys
from pathlib import Path

from PIL import Image, ImageDraw

sys.path.insert(0, str(Path(__file__).resolve().parent))
from riftitem_art import X, ramp, rgb, GOLD, BONE  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
A, D = RES / "assets/mechanical", RES / "data"
TEX = A / "textures"
M = "mechanical:"

# ---------------------------------------------------------------- palettes
ICE = ramp("0c1e36", "1c4670", "3a80b4", "8acaee", "eefcff")
GLASS = ramp("3a1c06", "86460e", "cc8424", "f2c45c", "fff4c8")
HEARTWOOD = ramp("1a0e08", "3c2214", "6a3e22", "9c6436", "d09a5a")
BOGSTEEL = ramp("07120c", "182c20", "365242", "66886c", "b2d0ac")
BOG = ramp("0a160e", "1a3020", "2e4e30", "52784a", "94b878")
STONE = ramp("121216", "2a2a32", "4a4a54", "787882", "b4b4be")
GRAVE = ramp("0e120e", "2a322c", "525c54", "8a9488", "c6cebe")
CHALK = ramp("38342e", "6c665a", "a6a090", "d6d2c4", "f8f6ee")
BRONZE = ramp("2a1608", "5a3414", "8a5a28", "b8843c", "e8c070")
LINEN = ramp("3a2a18", "7a6040", "b49c74", "dccaa0", "f6ecd2")
RUST = ramp("1e0c06", "4a2210", "7a3e1c", "a86030", "d49058")
FLESH = ramp("1a0408", "400a14", "6e1420", "9e2a30", "d0605a")
SALT = ramp("3a3a40", "7a7c84", "b8bcc4", "e2e6ec", "ffffff")
LEAF = ramp("1a1006", "3e2a10", "6a4a1c", "9a6e2a", "c89a48")

EXTRA = {k: rgb(v) for k, v in {
    "d": "2c5c8c", "f": "a8dcf4", "F": "e8fbff",          # ice
    "e": "3e6e26", "E": "86b848",                          # moss and leaf
    "o": "4e321c", "O": "8a5e34",                          # haft wood
    "s": "b8904a", "S": "ecd496",                          # sand wrap
    "p": "4a9a36", "P": "b8f070", "u": "16302a",           # bog glow, deep bog glass
    "n": "3a342a", "N": "6a5a44",                          # rusted iron
    "x": "8a4a1e", "c": "e6e0cc", "z": "5a1a10",           # rust, chalk, dried blood
}.items()}

BAD = []
SPRITES = {}


def draw(name, rows, pal, mirror=False):
    """Rows of 16 (or 8 mirrored to 16) letters; '.' is clear. Wrong lengths are padded and reported."""
    pal = X | EXTRA | pal
    if mirror:
        rows = [r + r[::-1] for r in rows]
    if len(rows) != 16 or any(len(r) != 16 for r in rows):
        BAD.append((name, len(rows), [(i, len(r)) for i, r in enumerate(rows) if len(r) != 16]))
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(rows[:16]):
        for x, ch in enumerate(row.ljust(16, ".")[:16]):
            if ch != ".":
                img.putpixel((x, y), pal[ch])
    SPRITES[name] = img
    return img


def dots(name, pts, pal=None):
    """Single pixels laid over a sprite: (x, y, letter)."""
    pal = X | EXTRA | (pal or {})
    for x, y, ch in pts:
        SPRITES[name].putpixel((x, y), pal[ch])


# ================================================================ uniques: weapons
draw("rime_edge", [  # a long blade of blue ice, rime on its edge, a frost crystal for a pommel
    "..............11",
    ".............151",
    "............1541",
    "...........15431",
    "..........1F431.",
    ".........15w31..",
    "..w.....15431...",
    ".......1F431....",
    "..11..15431.....",
    "..1J11F431...w..",
    "...1JJ431.......",
    "....1aJJ1.......",
    "...1aM1JJ1......",
    "..1aM1..1J1.....",
    ".1fM1....11.....",
    ".1F1............"], ICE)

draw("glasswind_blade", [  # a slim blade of wind-fused amber glass, a gold guard, a sand-wrapped grip
    "................",
    "...........1111.",
    "..........155541",
    ".........1544311",
    "........1Y44331.",
    ".......1544331..",
    "......1544y31...",
    ".....1544331....",
    "....1544311..w..",
    "..1G1544311.....",
    "..1HG4311.......",
    "...1GHG1........",
    "...1s1GG1.......",
    "..1sS1.11.......",
    ".1sS1...........",
    ".1H1............"], GLASS)

draw("rootbite_axe", [  # a bearded head of dark heartwood, moss on it, roots trailing from the haft
    ".....111........",
    "...115441.......",
    "..15443321..11..",
    ".154333221.1Oo1.",
    ".14332221.1Oo1..",
    "1543222111Oo1...",
    "14322e11Oo1.....",
    ".1321E1Oo1......",
    "..11.1Oo1.......",
    "....1Oo1........",
    "...1Oo1.........",
    "..1Oo1..........",
    ".1Oo1...........",
    "1Oo1............",
    "1o1.............",
    ".1.e............"], HEARTWOOD)
dots("rootbite_axe", [(2, 2, "B"), (1, 4, "C"), (0, 6, "B"), (6, 2, "e"), (7, 3, "E")])

draw("bogbound_dagger", [  # a short black-green blade sweating poison, a reed-bound grip, a bog pearl pommel
    "................",
    "................",
    "...........11...",
    "..........1541..",
    ".........15431..",
    "........15P31...",
    ".......15431....",
    "......1543P1....",
    "...11.15431.....",
    "...1J1531P......",
    "....1JJ1....p...",
    "...1u1JJ1...P...",
    "..1ue1.11.......",
    ".1ue1.......p...",
    ".1P1............",
    "..1............."], BOGSTEEL)

def maul_rows():
    """A great block of stone across the top of a long haft (head along (1,1), haft along (1,-1)), molten down its middle."""
    def head(x, y):
        a, b = (x - 10) + (y - 5), (x - 10) - (y - 5)
        return abs(a) <= 7 and -3 <= b <= 3

    def haft(x, y):
        a, b = (x - 10) + (y - 5), (x - 10) - (y - 5)
        return a in (-1, 0) and -24 <= b <= -3

    g = [["."] * 16 for _ in range(16)]
    for y in range(16):
        for x in range(16):
            a, b = (x - 10) + (y - 5), (x - 10) - (y - 5)
            if head(x, y):
                edge = any(not head(x + dx, y + dy) for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
                if edge:
                    g[y][x] = "1"
                elif b in (0, -1) and abs(a) <= 4:
                    g[y][x] = "Y" if abs(a) <= 1 else "y" if abs(a) <= 3 else "R"
                elif abs(a) >= 6:  # the iron bands at both ends
                    g[y][x] = "J" if b > 0 else "I"
                else:
                    g[y][x] = "5" if b >= 2 and a < 0 else "4" if b >= 1 else "3" if b >= -1 else "2"
            elif haft(x, y):
                grip = b <= -16
                g[y][x] = ("M" if a == 0 else "m") if grip else ("O" if a == -1 else "o")
            elif any(head(x + dx, y + dy) or haft(x + dx, y + dy) for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                g[y][x] = "1"
    return ["".join(r) for r in g]


draw("colossus_maul", maul_rows(), STONE)  # a great block of stone cracked to its molten heart, on a long leather-bound haft

draw("barrowblade", [  # a pitted grave sword, chalk runes on the blade, a bone hilt
    "..............11",
    ".............151",
    "............1541",
    "...........15x31",
    "..........15431.",
    ".........1c431..",
    "........15431...",
    ".......154x1....",
    "..11..1c431.....",
    "..1C11541.......",
    "...1CB41........",
    "....1aCB1.......",
    "...1aM1BC1......",
    "..1aM1..1B1.....",
    ".1CB1....11.....",
    ".1C1............"], GRAVE)

# ================================================================ uniques: cloaks (one shape, mirrored, each its own cloth and trim)
CLOAK = [
    "........",
    "....1111",
    "...1544H",
    "...1433H",
    "..143321",
    "..143321",
    "..143322",
    ".1433232",
    ".1432232",
    ".1432322",
    "14322322",
    "14323222",
    "14323223",
    "13223223",
    "12112112",
    ".1..1..1"]

draw("hoarfrost_mantle", CLOAK, ICE | {"H": rgb("eefcff")}, mirror=True)  # ice-blue fur, a white frost rim
dots("hoarfrost_mantle", [(x, 14, "F") for x in (1, 3, 4, 6, 9, 11, 12, 14)] + [(4, 2, "w"), (11, 2, "w"), (2, 7, "F"), (13, 9, "f"), (5, 11, "f")])

draw("mirage_cloak", CLOAK, GLASS | {"H": rgb("2ab0c8")}, mirror=True)  # sun-gold cloth with a turquoise clasp and hem
dots("mirage_cloak", [(x, 14, "t") for x in (1, 3, 4, 6, 9, 11, 12, 14)] + [(5, 8, "S"), (10, 6, "S"), (7, 11, "w"), (3, 12, "S")])

draw("sapling_cloak", CLOAK, BOG | {"H": rgb("c89a48")}, mirror=True)  # living green with leaves sprouting along it
dots("sapling_cloak", [(x, 14, "E") for x in (1, 4, 6, 9, 11, 14)] + [(3, 7, "E"), (12, 8, "E"), (5, 10, "E"), (10, 12, "E"), (4, 5, "O"), (11, 5, "O"), (2, 11, "e")])

draw("mire_cloak", CLOAK, ramp("08120c", "142418", "243a24", "3a5434", "6a8450") | {"H": rgb("b8f070")}, mirror=True)  # black-green, a bog-glow clasp, moss on the hem
dots("mire_cloak", [(x, 14, "p") for x in (1, 3, 6, 9, 12, 14)] + [(4, 9, "u"), (11, 11, "u"), (6, 13, "e"), (9, 13, "e"), (2, 12, "e")])

draw("chalk_pale_shroud", CLOAK, CHALK | {"H": rgb("6a400a")}, mirror=True)  # a burial shroud of chalk-white linen, old gold pin
dots("chalk_pale_shroud", [(5, 9, "b"), (10, 7, "b"), (7, 12, "B"), (8, 4, "b"), (3, 13, "b")])

# ================================================================ uniques: charms, ring, neck
draw("heart_of_winter", [  # a heart of clear ice with a cold light in it, on a silver loop
    "........",
    ".......J",
    "..1111.J",
    ".155441.",
    "15544331",
    "1544f333",
    "1443fF33",
    "14333f32",
    ".1433322",
    "..143222",
    "...14322",
    "....1432",
    ".....142",
    "......14",
    ".......1",
    "........"], ICE, mirror=True)
dots("heart_of_winter", [(3, 4, "w"), (4, 3, "F"), (11, 5, "d"), (9, 9, "d"), (7, 1, "I"), (8, 1, "I")])

draw("scarab_signet", [  # a gold signet with a turquoise scarab for its seal
    "................",
    ".......11.......",
    "......1HH1......",
    ".....1tT1Tt1....",
    "....1tTt1tTt1...",
    "....1ttt1ttt1...",
    "...11utt1ttu11..",
    "..1GG1111111GG1.",
    ".1G41.......14G1",
    "1G41........14G1",
    "1G31........13G1",
    "1G31........13G1",
    ".1G31......13G1.",
    "..1GG311113GG1..",
    "...11GGGGGG11...",
    ".....111111....."], GOLD)

draw("heartwood_charm", [  # a knot of heartwood with a warm amber heart, moss and loose roots, on a cord
    "......1JJ1......",
    ".......11.......",
    ".....111111.....",
    "....15544331....",
    "...1544yy4321...",
    "..154yYYy43321..",
    "..14yYwYy33221..",
    "..143yYYy32221..",
    "..1433yy332e21..",
    "..1e3333322221..",
    "...1E322222e1...",
    "....112222111...",
    "....1o1111.1o...",
    "....o.....1o....",
    "...........o....",
    "................"], HEARTWOOD)

draw("lantern_of_the_drowned", [  # a rusted lantern from the deep, a green will-o-wisp in its glass, weed on it
    "......1111......",
    ".....1n..n1.....",
    "......1111......",
    ".....1NNNN1.....",
    "....1NnnnnN1....",
    "....1n1pp1n1....",
    "....1nuPPun1....",
    "....1nPTTPn1....",
    "....1nPTTPn1....",
    "....1nuPPun1....",
    "....1n1uu1n1....",
    "....1NnnnnN1....",
    ".....1NNNN1e....",
    "......1111.e....",
    "..........e.....",
    "................"], RUST | {"1": rgb("1a1410")})
dots("lantern_of_the_drowned", [(5, 5, "e"), (10, 9, "e"), (6, 12, "x")])

draw("miners_oath", [  # a bronze miner's token, two crossed picks, a gold fleck, on a leather thong
    "................",
    "....m......m....",
    ".....m....m.....",
    "......m..m......",
    ".....111111.....",
    "....15544431....",
    "...154J33J431...",
    "...1433JJ3331...",
    "...1433JJ3321...",
    "...143J33J321...",
    "...14J3333J21...",
    "....1322y221....",
    ".....122221.....",
    "......1111......",
    "................",
    "................"], BRONZE)
dots("miners_oath", [(5, 6, "I"), (10, 6, "I"), (8, 11, "Y")])

draw("heartstone_amulet", [  # a molten heartstone in a setting of grey stone, on an iron chain
    "..I..........I..",
    "...J........J...",
    "....I......I....",
    ".....J....J.....",
    "......1111......",
    ".....1NNNN1.....",
    "....1N3RR3N1....",
    "...1N3RyyR3N1...",
    "...13RyYYyR31...",
    "...13RyYYyR21...",
    "...1N3RyyR2N1...",
    "....1N2RR2N1....",
    ".....1N22N1.....",
    "......1111......",
    "................",
    "................"], STONE | {"N": rgb("4a4a54")})

draw("crown_of_the_mound", [  # a circlet of bone tines on an old gold band, soul-light stones
    "........",
    "........",
    "...1...1",
    "..1C1.1C",
    "..1B1.1B",
    ".1BCB1BC",
    ".1bBb1bB",
    "11111111",
    "1GHGGGGt",
    "1gGHGGtT",
    "1ggGGGGt",
    "1ggggggg",
    ".1111111",
    "..b..b..",
    "........",
    "........"], GOLD, mirror=True)

# ================================================================ boss drops
# ---- Cold: the Hoarwight
draw("hoar_shard", [
    "................",
    "..........11....",
    ".........1F41...",
    "........1F431...",
    ".......1F4331...",
    "......1F43321...",
    ".....154w3221...",
    "....15443221....",
    "...1544322 1....".replace(" ", "1"),
    "...1443221......",
    "..1F43221.......",
    "..14332 1.......".replace(" ", "1"),
    ".1433211........",
    ".13221..........",
    "..111...........",
    "................"], ICE)
draw("rimed_bone", [
    "................",
    "...........11...",
    "..........1551..",
    ".........15F41..",
    ".........14Fw1..",
    "........14431...",
    ".......14331....",
    "......14331.....",
    ".....14F31......",
    "....14331.......",
    "..11431.........",
    ".1F441..........",
    ".1w4F1..........",
    "..1541..........",
    "...11...........",
    "................"], BONE)
draw("frozen_tear", [
    "........",
    ".......1",
    "......15",
    "......14",
    ".....154",
    ".....144",
    "....154F",
    "....14Fw",
    "...1544F",
    "...14433",
    "...14333",
    "...13332",
    "....1322",
    ".....122",
    "......11",
    "........"], ICE, mirror=True)
dots("frozen_tear", [(9, 9, "d"), (10, 10, "d"), (6, 8, "w")])
draw("wolf_fang_of_the_north", [
    "................",
    "....111.........",
    "...1aMa1........",
    "...1MaM1........",
    "....1551........",
    "....15541.......",
    ".....15441......",
    ".....154F41.....",
    "......154F41....",
    "......1544F1....",
    ".......15441....",
    ".......14431....",
    "........1431....",
    "........1321....",
    ".........11.....",
    "................"], BONE)
dots("wolf_fang_of_the_north", [(9, 8, "f"), (10, 9, "f"), (11, 7, "w")])
draw("hoarwights_crown", [  # jagged spikes of ice grown through an iron band
    "........",
    "...1....",
    "..151..1",
    "..141.15",
    ".1F41.14",
    ".1431154",
    "1F43114F",
    "14331443",
    "11111111",
    "1JIJIJdJ",
    "1IiIiIIt",
    "11111111",
    ".1f.1F..",
    "..1..1..",
    "........",
    "........"], ICE, mirror=True)

# ---- Sand: the Sun-Scoured King
draw("fused_glass_shard", [
    "................",
    "................",
    "......111.......",
    ".....15541......",
    "....154Y431.....",
    "...15443y31.....",
    "...144y33321....",
    "..1543333y21....",
    "..14y3332221....",
    "..13332y2221....",
    "...1332221 1....".replace(" ", "1"),
    "....1222211.....",
    ".....1111.......",
    "....s..S........",
    "...S.s....s.....",
    "................"], GLASS)
draw("sun_dried_linen", [  # grave wrappings folded in a stack, bound with twine, a frayed end hanging
    "................",
    "................",
    "................",
    "..111111111111..",
    ".15554m5544441..",
    ".1444m433333321.",
    ".111m1111111111.",
    ".1554m55444441..",
    "..1433m3333321..",
    ".111m11111111111",
    ".15544m544444431",
    ".1433333m3333221",
    ".1222222m2222221",
    "..1111111m1111..",
    ".........m.4.3..",
    "..........3.4..."], LINEN | {"m": rgb("7a4a22")})
draw("scarab_husk", [
    "........",
    "........",
    "......1.",
    ".....1H1",
    "....1Hg1",
    "...1sSs1",
    "..1sS4s1",
    "..1s44s1",
    "..134431",
    "..133331",
    "..123321",
    "...1221 ".replace(" ", "1"),
    "...1.111",
    "..1.....",
    "........",
    "........"], GLASS | {"4": rgb("4a3014"), "3": rgb("3a2410"), "2": rgb("2a180a"), "s": rgb("2a8aa0"), "S": rgb("7ad8e0")}, mirror=True)
draw("salt_crown_fragment", [
    "................",
    "....1...........",
    "...151...1......",
    "...141..151.....",
    "..15411.141.....",
    "..1543111441....",
    "..15433114431...",
    "..143333333321..",
    "..1111111111111.",
    "..1G5GHG5GH4G1..",
    "..1GgGGgGGgG1...",
    "...111111111....",
    "................",
    "................",
    "................",
    "................"], SALT)
draw("sun_scoured_death_mask", [  # beaten gold, the sun's rays on the brow, empty eyes
    "...H....",
    "....H.H.",
    "..1111H1",
    ".155554 ".replace(" ", "4"),
    ".1544444",
    "1543k1k4",
    "154k.1k4",
    "1543k1k4",
    "14433343",
    "14333332",
    ".1433333",
    ".14322z2",
    "..142222",
    "...14322",
    "....1111",
    "........"], GOLD, mirror=True)

# ---- Forest: the Rootmother
draw("blighted_sap", [
    "................",
    "........1.......",
    ".......1E1......",
    "......1EP1......",
    ".....1e3E31.....",
    "....1e33332 1...".replace(" ", "1"),
    "...1e3P333221...",
    "...1333332221...",
    "..1e33P3322221..",
    "..13333322e221..",
    "..1322222222 1..".replace(" ", "1"),
    "...112222211....",
    "....e.111..e....",
    "..e.......e.....",
    "................",
    "................"], ramp("0e0a04", "2a1e0a", "4a3a14", "7a6a24", "b0a040"))
draw("heartwood_splinter", [
    "...............1",
    "..............15",
    ".............154",
    "............1y41",
    "...........1y431",
    "..........15y31.",
    ".........154y1..",
    "........1543 1..".replace(" ", "1"),
    ".......15y31....",
    "......154y1.....",
    ".....1543 1.....".replace(" ", "1"),
    "....15y31.......",
    "...1543 1.......".replace(" ", "1"),
    "..1431..........",
    ".1321...........",
    ".11............."], HEARTWOOD)
draw("thorn_bundle", [  # thorny twigs tied with a strip of bark
    "................",
    "..1........1....",
    "...1..1...1.....",
    "..1O1.1O.1O1....",
    "...1O1.O1O1.....",
    "....1OoO1O......",
    "..B.1oOoO1.B....",
    "....1OmMo1......",
    "....1mMmM1......",
    "...1oO1oO1......",
    "..1O1.1O.1O.....",
    ".1O1B.1o..1O1...",
    "1o1...1O...1o1..",
    "1.....1.....1...",
    "................",
    "................"], HEARTWOOD)
draw("rotleaf_wreath", [
    "................",
    ".....1E11e1.....",
    "...1e4E44E4e1...",
    "..1E441111e4E1..",
    "..14e1....1E41..",
    ".1E41......14e1.",
    ".14e1......1E41.",
    ".1E41......14e1.",
    ".14E1......1e41.",
    "..1e41....14E1..",
    "..1E4e1111e4e1..",
    "...1e4E44e4E1...",
    ".....1e11E1.....",
    "................",
    "................",
    "................"], LEAF | {"e": rgb("5a4a1a"), "E": rgb("8a6a28")})
draw("rootmothers_heartknot", [  # a knot of roots wound round a beating heart of green-gold light
    "..1.......1.....",
    "...1o...o1......",
    "....1O.O1...o...",
    "..o111O1111o....",
    "...1O54433O1....",
    "..1O54PPE33O1...",
    "..154PEEP331o...",
    ".1O4PEwEP321....",
    "..14EPEEP321....",
    "..1O3PEEP2O1....",
    "...1O3PP22O1....",
    "....1O3322O1....",
    "..o.1OOOOO1..o..",
    "...o1o1.1o1.o...",
    "....o.....o.....",
    "................"], HEARTWOOD)

# ---- Swamp: the Drowned Mother
draw("bog_pearl", [
    "........",
    "........",
    "........",
    ".....111",
    "....1544",
    "...15F44",
    "...154w3",
    "..154433",
    "..143333",
    "..143332",
    "...13322",
    "...13222",
    "....1122",
    ".....111",
    "........",
    "........"], BOG, mirror=True)
dots("bog_pearl", [(9, 8, "p"), (10, 9, "p"), (8, 10, "P")])
draw("mire_moss", [
    "................",
    "................",
    "................",
    "......1..1......",
    "....1.e1.e1.1...",
    "...1e1Ee1E1e1...",
    "..1eEeEEeEeEe1..",
    "..1E5E4E45E4e1..",
    ".1e4E4e4E44E4e1.",
    ".1e3e3e3e3e3e31.",
    ".1323232323232 1".replace(" ", "1"),
    "..1222222222221.",
    "...1111111111...",
    "....e..e...e....",
    "................",
    "................"], BOG)
draw("leech_heart", [
    "................",
    "......1.........",
    ".....1z1..11....",
    "....111111551...",
    "...1554433441...",
    "..155443333331..",
    "..1543333r3321..",
    "..14333rRr3221..",
    "..143333r32221..",
    "..13333322221...",
    "...1322222211...",
    "....12222211....",
    ".....111211.....",
    ".........1z.....",
    "..........z.....",
    "................"], FLESH)
draw("drowned_coin", [
    "........",
    "........",
    "....1111",
    "...15544",
    "..1544p4",
    ".1544p33",
    ".1543p13",
    ".1543313",
    ".143p333",
    ".1433p32",
    ".1433322",
    "..143222",
    "...1p222",
    "....1111",
    "........",
    "........"], BRONZE | {"p": rgb("3a8a6a")}, mirror=True)
draw("drowned_mothers_veil", [  # a torn veil of green gauze, weed-tangled, a pearl sewn at the brow
    "................",
    ".....111111.....",
    "....15544441....",
    "...1544PP4441...",
    "...154431 4431..".replace(" ", "4"),
    "..15433333 341..".replace(" ", "3"),
    "..14333e333331..",
    "..1433333e3321..",
    ".14333e3333321..",
    ".13333332e33221.",
    ".1323323e322321.",
    "..1213213213 1..".replace(" ", "2"),
    "..1.1.1.1..1....",
    "...e.....e......",
    "................",
    "................"], ramp("0e1a14", "24402e", "3e6448", "6a9074", "aac8b0"))

# ---- Mountain: the Stonehewn
draw("rubble_core", [
    "................",
    "................",
    ".....1111.......",
    "....154431......",
    "...15443321.....",
    "..1544yR3321....",
    "..143yYYR3221...",
    "..1543RYy33221..",
    "..14433R332221..",
    "...143333222 1..".replace(" ", "1"),
    "...1n33322211...",
    "....1122221.....",
    "......1111......",
    "................",
    "................",
    "................"], STONE)
draw("chiselled_rune_stone", [
    "................",
    "....11111111....",
    "...1554444431...",
    "...1543333321...",
    "...143tt33t21...",
    "...1433t3t321...",
    "...14333t3321...",
    "...1433t3t321...",
    "...143t333t21...",
    "...1433333321...",
    "...143tttt321...",
    "...1433333221...",
    "...1322222221...",
    "....11111111....",
    "................",
    "................"], STONE | {"t": rgb("e89a3a")})
draw("gargoyle_wing_scrap", [  # a broken stone wing, ribbed like a bat's
    "................",
    ".1..............",
    ".151............",
    ".14511..........",
    ".1435511........",
    "..143545511.....",
    "..1433435451....",
    "...14334335441..",
    "...1433343343 1.".replace(" ", "4"),
    "....1433343332 1".replace(" ", "1"),
    "....14332332221.",
    ".....1322 2121..".replace(" ", "1"),
    "......1211.11...",
    ".......11.......",
    "................",
    "................"], STONE)
draw("old_quarry_chisel", [
    "................",
    "...........111..",
    "..........15541.",
    ".........154431.",
    "........1543 31.".replace(" ", "3"),
    ".......15433 1..".replace(" ", "1"),
    "......1J4311....",
    ".....1JI11......",
    "....1JI1........",
    "...1JI1.........",
    "..1JI1..........",
    ".1nN1...........",
    ".1Nn1...........",
    "1Nn1............",
    "1n1.............",
    ".1.............."], STONE)
draw("stonehewns_face", [  # a slab of stone hewn into a face, the eyes still glowing
    "....1111",
    "..115544",
    ".1544444",
    ".1543333",
    "154n1n33",
    "143nyY13",
    "143n1n33",
    "14333333",
    "1433n333",
    "1433n333",
    ".14n3333",
    ".143n111",
    ".1433333",
    "..143222",
    "...11111",
    "........"], STONE, mirror=True)

# ---- Plains: the Barrow King
draw("grave_iron", [  # a rusted bar of old grave iron
    "................",
    "................",
    "................",
    "........1111....",
    "......115544 1..".replace(" ", "1"),
    "....11544x4331..",
    "...154x4333321..",
    "..15443x332221..",
    "..1433332x2221..",
    "..1x3332222211..",
    "..13222x22111...",
    "...1222211......",
    "....1111........",
    "................",
    "................",
    "................"], GRAVE)
draw("barrow_chalk", [
    "................",
    "................",
    ".....111........",
    "....15541.......",
    "...1544441......",
    "..15444443111...",
    "..154444433451..",
    "..144433333441..",
    "..143333333331..",
    "...13333b33321..",
    "...1333333322 1.".replace(" ", "1"),
    "....1322222221..",
    ".....11111111...",
    "...c....c.......",
    "................",
    "................"], CHALK)
draw("burial_coin", [
    "........",
    "........",
    "....1111",
    "...15544",
    "..154444",
    ".1544443",
    ".1543332",
    ".1542222",
    ".1433332",
    ".1433333",
    ".1433332",
    "..143322",
    "...13222",
    "....1111",
    "........",
    "........"], SALT, mirror=True)
draw("bone_hairpin", [
    "...111..........",
    "..1GHG1.........",
    "..1HtH1.........",
    "..1GHG1.........",
    "...1551.........",
    "....1541........",
    ".....1541.......",
    "......1431......",
    ".......1431.....",
    "........1431....",
    ".........1431...",
    "..........1321..",
    "...........121..",
    "............11..",
    "................",
    "................"], BONE)
draw("barrow_kings_skull", [  # a skull that still wears its crown, chalk in the eye holes
    "...1...1",
    "..1G1.1H",
    "..1H111G",
    "..1ggggg",
    "..115554",
    ".1544444",
    ".1543333",
    "1544kk43",
    "143kkk43",
    "14333334",
    ".143331k",
    "..143333",
    "...14k4k",
    "...13434",
    "....1111",
    "........"], BONE, mirror=True)
dots("barrow_kings_skull", [(5, 8, "t"), (10, 8, "t")])

# ================================================================ data
WEAPONS = ["rime_edge", "glasswind_blade", "rootbite_axe", "bogbound_dagger", "colossus_maul", "barrowblade"]
CLOAKS = {  # cloak -> 5-stop ramp for its cape and body layer
    "hoarfrost_mantle": [(14, 34, 60), (40, 90, 140), (90, 160, 210), (170, 220, 245), (238, 250, 255)],
    "mirage_cloak": [(70, 36, 10), (140, 84, 24), (204, 140, 48), (240, 200, 104), (255, 240, 196)],
    "sapling_cloak": [(16, 34, 16), (34, 64, 30), (60, 104, 44), (100, 150, 64), (160, 200, 110)],
    "mire_cloak": [(8, 18, 12), (20, 38, 26), (36, 60, 38), (60, 90, 56), (100, 130, 80)],
    "chalk_pale_shroud": [(80, 76, 68), (140, 134, 120), (190, 186, 172), (222, 218, 206), (248, 246, 238)],
}
CHARMS, RINGS, NECKS = ["heart_of_winter", "heartwood_charm", "lantern_of_the_drowned", "miners_oath", "crown_of_the_mound"], ["scarab_signet"], ["heartstone_amulet"]
GROUPS = {  # group -> materials, curios, trophy
    "cold": (["hoar_shard", "rimed_bone"], ["frozen_tear", "wolf_fang_of_the_north"], "hoarwights_crown"),
    "sand": (["fused_glass_shard", "sun_dried_linen"], ["scarab_husk", "salt_crown_fragment"], "sun_scoured_death_mask"),
    "forest": (["blighted_sap", "heartwood_splinter"], ["thorn_bundle", "rotleaf_wreath"], "rootmothers_heartknot"),
    "swamp": (["bog_pearl", "mire_moss"], ["leech_heart", "drowned_coin"], "drowned_mothers_veil"),
    "mountain": (["rubble_core", "chiselled_rune_stone"], ["gargoyle_wing_scrap", "old_quarry_chisel"], "stonehewns_face"),
    "plains": (["grave_iron", "barrow_chalk"], ["burial_coin", "bone_hairpin"], "barrow_kings_skull"),
}

NAMES = {
    "rime_edge": "Rime Edge", "hoarfrost_mantle": "Hoarfrost Mantle", "heart_of_winter": "Heart of Winter",
    "glasswind_blade": "Glasswind Blade", "mirage_cloak": "Mirage Cloak", "scarab_signet": "Scarab Signet",
    "rootbite_axe": "Rootbite Axe", "sapling_cloak": "Sapling Cloak", "heartwood_charm": "Heartwood Charm",
    "bogbound_dagger": "Bogbound Dagger", "mire_cloak": "Mire Cloak", "lantern_of_the_drowned": "Lantern of the Drowned",
    "colossus_maul": "Colossus Maul", "miners_oath": "Miner's Oath", "heartstone_amulet": "Heartstone Amulet",
    "barrowblade": "Barrowblade", "chalk_pale_shroud": "Chalk-Pale Shroud", "crown_of_the_mound": "Crown of the Mound",
    "hoar_shard": "Hoar Shard", "rimed_bone": "Rimed Bone", "frozen_tear": "Frozen Tear", "wolf_fang_of_the_north": "Wolf-Fang of the North",
    "hoarwights_crown": "The Hoarwight's Crown",
    "fused_glass_shard": "Fused Glass Shard", "sun_dried_linen": "Sun-Dried Linen", "scarab_husk": "Scarab Husk",
    "salt_crown_fragment": "Salt Crown Fragment", "sun_scoured_death_mask": "Death Mask of the Sun-Scoured King",
    "blighted_sap": "Blighted Sap", "heartwood_splinter": "Heartwood Splinter", "thorn_bundle": "Thorn Bundle",
    "rotleaf_wreath": "Rotleaf Wreath", "rootmothers_heartknot": "The Rootmother's Heartknot",
    "bog_pearl": "Bog Pearl", "mire_moss": "Mire Moss", "leech_heart": "Leech Heart", "drowned_coin": "Drowned Coin",
    "drowned_mothers_veil": "The Drowned Mother's Veil",
    "rubble_core": "Rubble Core", "chiselled_rune_stone": "Chiselled Rune Stone", "gargoyle_wing_scrap": "Gargoyle Wing Scrap",
    "old_quarry_chisel": "Old Quarry Chisel", "stonehewns_face": "The Stonehewn's Face",
    "grave_iron": "Grave Iron", "barrow_chalk": "Barrow Chalk", "burial_coin": "Burial Coin", "bone_hairpin": "Bone Hairpin",
    "barrow_kings_skull": "The Barrow King's Skull",
}
# effect lines: the %s are filled by RitualEffects#args, scaled to the item's ritual level
EFFECTS = {
    "rime_edge": "%s chance to slow the target (Slowness II, %s s)",
    "hoarfrost_mantle": "Keeps out %s of the cold. Whoever strikes you is slowed for %s s",
    "heart_of_winter": "Enemies within %s blocks move slower. You never freeze",
    "glasswind_blade": "Hits cut deep: bleeding for %s s",
    "mirage_cloak": "%s chance to dodge a blow. Keeps the desert heat off",
    "scarab_signet": "A scarab shell takes the next blow, renewed every %s s",
    "rootbite_axe": "Fells trees half as fast again. Every %s. hit roots the target for %s s",
    "sapling_cloak": "Heals %s hearts every %s s on grass or in a forest",
    "heartwood_charm": "Heals %s hearts to you and every friend within %s blocks, every %s s",
    "bogbound_dagger": "Stacking poison for %s s. %s more damage against the poisoned",
    "mire_cloak": "Poison cannot touch you. Water does not slow you",
    "lantern_of_the_drowned": "Breath lasts %sx as long, sight under water, a will-o-wisp lights the way",
    "colossus_maul": "A critical hit stuns for %s s and throws the foe back",
    "miners_oath": "Cave cold does not reach you. Ore shimmers within %s blocks",
    "heartstone_amulet": "No knockback. %s less damage while standing still",
    "barrowblade": "%s more damage against the undead",
    "chalk_pale_shroud": "Undead notice you only from %s of the distance",
    "crown_of_the_mound": "Below half health two skeleton guards fight for you for %s s. Once every %s s",
}
DRAWBACKS = {"heart_of_winter": "Drawback: the cold follows you everywhere", "colossus_maul": "Drawback: a slow, two-handed swing"}
LORE = {
    "hoarwights_crown": "It still frosts the hand that holds it.",
    "sun_scoured_death_mask": "The sun burned his name off it long ago.",
    "rootmothers_heartknot": "Something in it beats, slow as a season.",
    "drowned_mothers_veil": "Wet, though it has not seen water in days.",
    "stonehewns_face": "Its eyes follow you about the room.",
    "barrow_kings_skull": "The crown will not come off.",
}


def w(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def tag_add(path, *values):
    old = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {"replace": False, "values": []}
    old["values"] += [v for v in values if v not in old["values"]]
    w(path, old)


def lum(c):
    return (0.3 * c[0] + 0.59 * c[1] + 0.11 * c[2]) / 255


def recolour(img, stops, lo=0.05, hi=0.9):
    """Every pixel's lightness (stretched lo..hi) onto the colour ramp, alpha kept."""
    out = img.copy()
    px = out.load()
    n = len(stops) - 1
    for x in range(img.width):
        for y in range(img.height):
            c = px[x, y]
            if c[3] == 0:
                continue
            t = max(0.0, min(1.0, (lum(c) - lo) / (hi - lo)))
            k = min(int(t * n), n - 1)
            f = t * n - k
            px[x, y] = (*(round(a + (b - a) * f) for a, b in zip(stops[k], stops[k + 1])), c[3])
    return out


def main():
    if BAD:
        print("rows of the wrong length:", BAD)
    uniques = WEAPONS + list(CLOAKS) + CHARMS + RINGS + NECKS
    drops = [n for g in GROUPS.values() for n in g[0] + g[1] + [g[2]]]
    assert set(SPRITES) == set(uniques + drops), set(SPRITES) ^ set(uniques + drops)
    for name, img in SPRITES.items():
        img.save(TEX / f"item/{name}.png")
        parent = "minecraft:item/handheld" if name in WEAPONS else "minecraft:item/generated"
        w(A / f"models/item/{name}.json", {"parent": parent, "textures": {"layer0": M + "item/" + name}})
        w(A / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": M + "item/" + name}})

    cape, body = Image.open(TEX / "entity/cloak/otter_fur_cape.png").convert("RGBA"), Image.open(TEX / "entity/equipment/humanoid/otter_fur.png").convert("RGBA")
    for name, stops in CLOAKS.items():
        recolour(cape, stops).save(TEX / f"entity/cloak/{name}.png")
        recolour(body, stops).save(TEX / f"entity/equipment/humanoid/{name}.png")
        w(A / f"equipment/{name}.json", {"layers": {"humanoid": [{"texture": M + name}]}})

    # tags
    T = D / "mechanical/tags/item"
    w(T / "ritual_uniques/weapon.json", {"values": [M + n for n in WEAPONS]})
    w(T / "ritual_uniques/cloak.json", {"values": [M + n for n in CLOAKS]})
    w(T / "ritual_uniques/charm.json", {"values": [M + n for n in CHARMS]})
    w(T / "ritual_uniques/ring.json", {"values": [M + n for n in RINGS]})
    w(T / "ritual_uniques/neck.json", {"values": [M + n for n in NECKS]})
    for group, (materials, curios, trophy) in GROUPS.items():
        w(T / f"ritual_boss_drops/{group}.json", {"values": [M + n for n in materials + curios + [trophy]]})
        w(T / f"ritual_boss_drops/{group}_material.json", {"values": [M + n for n in materials]})
    for slot in ("cloak", "charm", "ring", "neck"):  # also listed in gen_equipment.py, which rewrites these
        tag_add(T / f"equipment/{slot}.json", f"#{M}ritual_uniques/{slot}")
    tag_add(T / "gem_tools.json", f"#{M}ritual_uniques/weapon")  # also in gen_gembench.py
    MT = D / "minecraft/tags/item"
    tag_add(MT / "chest_armor.json", f"#{M}ritual_uniques/cloak")
    tag_add(MT / "swords.json", *[M + n for n in WEAPONS if n != "rootbite_axe"])
    tag_add(MT / "axes.json", M + "rootbite_axe")

    lang_path = A / "lang/en_us.json"
    lang = json.loads(lang_path.read_text(encoding="utf-8"))
    lang |= {f"item.mechanical.{k}": v for k, v in NAMES.items()}
    lang |= {f"item.mechanical.{k}.effect": v for k, v in EFFECTS.items()}
    lang |= {f"item.mechanical.{k}.drawback": v for k, v in DRAWBACKS.items()}
    lang |= {f"item.mechanical.{k}.lore": v for k, v in LORE.items()}
    lang |= {"tooltip.mechanical.ritual_level": "Ritual Level %s", "entity.mechanical.crown_guard": "Mound Guard"}
    lang |= {f"tag.item.mechanical.ritual_boss_drops.{g}": f"Ritual Boss Drop ({g.title()})" for g in GROUPS}
    lang |= {f"tag.item.mechanical.ritual_boss_drops.{g}_material": f"Ritual Boss Material ({g.title()})" for g in GROUPS}
    lang |= {f"tag.item.mechanical.ritual_uniques.{s}": f"Ritual Unique ({s.title()})" for s in ("weapon", "cloak", "charm", "ring", "neck")}
    w(lang_path, lang)

    # contact sheet: every sprite x8 on a mid grey, named rows by boss
    order = WEAPONS + list(CLOAKS) + CHARMS + RINGS + NECKS + drops
    cols, s = 10, 8 * 16 + 8
    sheet = Image.new("RGBA", (cols * s, ((len(order) + cols - 1) // cols) * (s + 12)), (78, 78, 84, 255))
    d = ImageDraw.Draw(sheet)
    for i, name in enumerate(order):
        x, y = (i % cols) * s, (i // cols) * (s + 12)
        sheet.alpha_composite(SPRITES[name].resize((128, 128), Image.NEAREST), (x + 4, y + 4))
        d.text((x + 4, y + s - 2), name[:22], fill=(230, 230, 230, 255))
    out = ROOT / "build/ritual_items_sheet.png"
    out.parent.mkdir(exist_ok=True)
    sheet.save(out)
    print(f"ritual items ok: {len(SPRITES)} sprites, sheet {out}")


if __name__ == "__main__":
    main()
