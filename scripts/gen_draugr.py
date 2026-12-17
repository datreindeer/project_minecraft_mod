"""The Draugr (Undead.ZombieLook; docs/hostile-mobs-plan.md): the barrow dead that stand in for vanilla's zombie.
One body of its own per look: boxes (client/hostile/DraugrGeometry.java), skin and glow layer (textures/entity/undead/draugr_*).

Every body has the parts HumanoidModel wants (head/hat, body, arms, legs; armour and held items follow them) and more:
jaw, forearms, shins, feet, and loose things that swing (beard, braids, skirt, cape): DraugrModel moves whatever is there.
Facing -z, y down, feet at y 24. Glow: the cold light in the eye sockets and, in the Ribbed, behind the ribs.

Run: python scripts/gen_draugr.py [--preview out.png]
"""
import math
import sys
from pathlib import Path

from PIL import Image

from box_paint import Model, h, java_method, lerp, lit, pack, paint, shade, write_java

ROOT = Path(__file__).resolve().parent.parent
TEX = ROOT / "src/main/resources/assets/mechanical/textures/entity/undead"
SIZE = (128, 128)


def c(s):
    return tuple(int(s[i:i + 2], 16) for i in (0, 2, 4))


COLD, COLD_DIM = c("6fd0ff"), c("1f5f92")
BONE, BONE_DARK = c("b9ad92"), c("6e6350")
IRON, RUST, RUST_DARK = c("6a6460"), c("8a4e2c"), c("4f2a1a")
RUNE, RUNE_DIM = c("c48cff"), c("6a35b0")                              # what the Runic one is carved with
CARVED = ["#.##.#.##.#.#.#", ".#.###.#..#..#.", "##.#.###.#..#..", "#.#.#..#..#.#.#", "#..##.#.##..#.."]
STAVE = ["#..#..#", ".#.#.#.", "..###..", "...#...", ".#.#.#.", "#.###.#", "...#...", "...#...", "...#..."]   # one great sign over chest and belly
SLAB = ["......", ".#....", ".##...", ".#.#..", ".##...", ".#..#.", ".##.#.", ".#.##.", ".#..#.", "......"]
BRONZE, DARK, ROPE = c("a8813c"), c("120e10"), c("8d7850")

# flesh, flesh shadow, cloth, cloth 2 (trim, trousers), leather, hair, fur
LOOKS = {
    "thrall": ("77806c", "474d45", "6a5a45", "4b4338", "4a3424", "4b4236", "5b4a38"),
    "bearded": ("7b7a78", "47454c", "55392c", "3d3a3c", "5a3b24", "a39a86", "5e5346"),
    "warrior": ("6d7378", "3a3e46", "5c2a26", "38322f", "4a3020", "3a2a1c", "3f3630"),
    "brute": ("80705f", "43373a", "4a3a2c", "3a302a", "4a2f1e", "2f2622", "4f3b2b"),
    "gaunt": ("a0988a", "57504d", "4a4440", "3c3836", "3a2c20", "8c8478", "4e4234"),
    "husk": ("8c6c48", "4a3524", "bfa878", "9a865e", "6a4628", "5a4630", "7a6040"),
    "drowned": ("628a84", "2c4a4c", "34525a", "28393f", "3c3a2c", "36663f", "4a7a44"),
    "villager": ("7d8a6a", "464f3c", "5d4737", "3e332a", "4a3424", "4a4030", "6a5a45"),
    "ribbed": ("6a6450", "3a352c", "4c5148", "3c3a33", "46301f", "3a3028", "4e4234"),
    "helmed": ("6c7780", "3e454e", "43506a", "3a3536", "4d3322", "6e5238", "4c4038"),
    "runic": ("7d8496", "3c4054", "3a3048", "2e2a38", "3c2c2a", "c9c4cc", "4a4454"),
    "shieldmaiden": ("848a82", "4d5156", "6c2f2c", "8c7b5e", "4f3626", "8a5a2e", "8b7a63"),
}


def blot(q, salt, n=2):
    return h(q.tx // n, q.ty // n, salt)


def painter(look):
    """colour(material, q) -> (rgb(a) or None, shines)"""
    flesh, deep, cloth, trim, leather, hair, fur = (c(v) for v in LOOKS[look])
    seed = sum(map(ord, look))

    def dead(q, base=flesh, sinew=True):
        """Dried flesh: sinews down the limb, dark stains, the odd wound."""
        col = lerp(deep, base, .62 + .34 * h(q.tx, q.ty, seed) + .12 * blot(q, seed + 1))
        if sinew and q.face in ("front", "back", "left", "right"):
            col = shade(col, (1.06, .9, 1.0)[(q.i + (q.j // 3)) % 3])
        b = blot(q, seed + 3)
        if b > .84:
            col = lerp(col, c("33202a"), .5)
        elif b < .1:
            col = lerp(col, c("4c5a34"), .45)
        if h(q.tx, q.ty, seed + 5) > .98:
            col = lerp(col, c("4a1712"), .75)
        return col

    def woven(q, base, torn=0.0):
        col = shade(base, (.93, 1.06)[(q.i + q.j) % 2] * (.88 + .24 * h(q.tx, q.ty, seed + 9)))
        if q.face in ("front", "back") and q.i % 4 == (q.j // 5) % 4:
            col = shade(col, .78)                                  # the folds
        if blot(q, seed + 13) > .86:
            col = lerp(col, c("2c211a"), .5)                       # old earth and blood
        return col

    def strands(q, base):
        lift = (.72, 1.0, 1.2, .88)[(q.i + (q.j // 2) * 3 + int(h(q.i, seed, 4) * 3)) % 4]
        return shade(base, lift * (.9 + .2 * h(q.tx, q.ty, seed + 17)))

    def carved(q):
        """One great stave on the chest, a sign on the stone, a row of runes down the arms: sparse, it must read as writing."""
        if q.key == "slab":
            return q.face == "back" and SLAB[q.j][q.i] == "#"
        if q.key == "tablet":
            return q.face == "front" and q.j == 1
        if q.fw > 4:                                               # the chest, and the belly under it
            j = q.j if q.fh == 7 else q.j + 7
            return q.face == "front" and q.fh in (3, 7) and q.i < 7 and j < 9 and STAVE[j][q.i] == "#"
        if "leg" in q.key or "shin" in q.key or q.face in ("front", "back"):
            return False
        i, j = q.i % 4, (q.j - 1) % 7
        n = CARVED[(q.i // 4 * 2 + q.j // 7 + len(q.key) + (q.face in ("back", "left"))) % len(CARVED)]
        return i < 3 and j < 5 and n[j * 3 + i] == "#"

    def colour(m, q):
        side = q.face in ("front", "back", "left", "right")
        last = q.fh - 1 - q.j
        if look == "runic" and m in ("torso", "flesh") and side and carved(q):
            return (RUNE if q.fw <= 4 or abs(q.i - 3) < 2 else lerp(RUNE_DIM, RUNE, .4)), True
        if look == "runic" and m == "skull" and q.face == "front" and q.j == 3 and q.i in (1, 2, 4, 5):
            return (RUNE if q.i in (2, 4) else RUNE_DIM), True
        if m == "stone":                                           # the rune stone on its back and the one in its hand
            if side and carved(q):
                return RUNE, True
            return shade(c("5c5f68"), .75 + .45 * h(q.tx // 2, q.ty // 2, 113)), False
        if m == "antler":
            return shade(lerp(c("8a7558"), c("d8c8a4"), 1 - q.j / max(1, q.fh - 1) if side else .5), .85 + .25 * h(q.tx, q.ty, 115)), False
        if m == "skull":                                           # the cranium: skin dried on the bone
            if q.face == "front":
                if q.j == 3 and q.i in (1, 2, 4, 5):               # the eyes, cold, deep under the brow
                    return (COLD if q.i in (2, 4) else COLD_DIM), True
                if q.j == 4 and q.i in (1, 2, 4, 5):
                    return c("0f1c28"), False
                if q.j in (3, 4) and q.i == 3 or q.j == 2:
                    return shade(deep, .55), False
                if q.j == 5 and q.i == 3:
                    return DARK, False                             # the nose is gone
            if q.face == "bottom":
                return c("2a0f10"), False
            if q.face == "top" and look == "ribbed" or blot(q, seed + 21) > .9:
                return shade(BONE, .8 + .3 * h(q.tx, q.ty, 2)), False
            return dead(q, sinew=False), False
        if m == "brow":
            return (shade(deep, .5) if q.face == "bottom" else shade(dead(q, sinew=False), 1.08)), False
        if m == "cheek":
            return (shade(deep, .6) if q.face == "bottom" else dead(q, sinew=False)), False
        if m == "teeth":
            if q.face == "bottom":
                return c("2a0f10"), False
            return (shade(BONE, 1.05 if q.i % 2 else .62) if side else deep), False
        if m == "jaw":
            if q.face == "top":
                edge = q.i in (0, q.fw - 1) or q.j == q.fh - 1
                return (shade(BONE, .95 if (q.i + q.j) % 2 else .6) if edge else c("3a1214")), False
            return dead(q, sinew=False), False
        if m == "flesh":
            return dead(q), False
        if m == "neck":
            return shade(dead(q), .8), False
        if m == "hand":
            return shade(dead(q), .82), False
        if m == "claw":
            return (shade(BONE_DARK, .8) if side and last < 1 else shade(dead(q, sinew=False), .72)), False
        if m == "torso":                                           # bare chest: collarbones, ribs, sunken belly
            col = dead(q, sinew=False)
            if q.face in ("front", "back", "left", "right"):
                if q.j in (1, 3, 5) and 0 < q.i < q.fw - 1 and abs(q.i - (q.fw - 1) / 2) > .6:
                    col = shade(col, 1.18)
                elif q.j in (2, 4):
                    col = shade(col, .62)
            return col, False
        if m == "cloth":
            col = woven(q, cloth)
            if side and blot(q, seed + 29) > .87:
                col = shade(dead(q), .7)                           # a hole, and what is under it
            return col, False
        if m == "trousers":
            col = woven(q, trim)
            if side and last < 3 and h(q.tx, q.ty // 2, seed + 31) > .45 + .16 * last:
                col = shade(dead(q), .8)
            return col, False
        if m == "wraps":                                           # cloth strips wound round the shin
            return shade(trim, (1.15, .95, .6)[(q.j + (q.i // 2)) % 3] * (.9 + .2 * h(q.tx, q.ty, 8))), False
        if m in ("skirt", "hem"):                                  # a torn edge: each thread its own length
            if side and last < int(5 * h(q.i // 1, seed, 37 + (q.face == "back"))) or h(q.tx, q.ty, seed + 41) > .97:
                return None, False
            col = woven(q, cloth if m == "skirt" else trim)
            if side and q.j == 0:
                col = shade(col, .7)
            return col, False
        if m == "belt":
            if q.face == "front" and abs(q.i - (q.fw - 1) / 2) < 1.2:
                return shade(BRONZE, .85 + .4 * h(q.tx, q.ty, 6)), False
            return shade(leather, .85 + .3 * h(q.tx, q.ty, 6)), False
        if m == "leather":
            col = shade(leather, .82 + .36 * h(q.tx, q.ty, seed + 43))
            if side and (q.j == 0 or last == 0):
                col = shade(col, .7)
            if side and q.j % 4 == 2 and q.i % 3 == 1:
                col = shade(BRONZE, .8)                            # studs
            return col, False
        if m == "shoe":
            return shade(leather, (.6 if q.j == q.fh - 1 and side else .85) + .25 * h(q.tx, q.ty, 12)), False
        if m == "rope":
            return shade(ROPE, (1.12, .7)[(q.i + q.j) % 2]), False
        if m == "ring":
            return shade(BRONZE, (1.2, .85, .65)[(q.j + q.i) % 3]), False
        if m == "bone":
            return shade(BONE if h(q.tx, q.ty, 51) > .25 else BONE_DARK, .85 + .25 * h(q.tx, q.ty, 52)), False
        if m == "rib":
            return shade(BONE, .72 + .4 * h(q.tx, q.ty, 53) if q.face != "bottom" else .5), False
        if m == "hollow":                                          # inside the open chest: dark, with a cold light deep in it
            if q.face == "front":
                d = math.hypot(q.i - (q.fw - 1) / 2, (q.j - (q.fh - 1) / 2) * .8)
                if d < 1.7:
                    return COLD, True
                if d < 2.9:
                    return COLD_DIM, True
                return c("14181f"), False
            return shade(dead(q), .75), False
        if m == "hair":
            return strands(q, hair), False
        if m in ("lock", "beard"):                                 # hair ending in points
            if side and last < int(4 * h(q.i, seed, 61)):
                return None, False
            return strands(q, hair), False
        if m == "braid":
            return shade(hair, (1.15, .85, .6)[(q.j + (q.i % 2)) % 3]), False
        if m in ("fur", "fringe"):
            if m == "fringe" and side and last < int(3.4 * h(q.i, seed, 67)):
                return None, False
            return strands(q, fur), False
        if m == "iron":                                            # more rust than iron
            b = blot(q, seed + 71)
            col = RUST if b > .6 else RUST_DARK if b < .14 else IRON
            return shade(col, .8 + .4 * h(q.tx, q.ty, 72)), False
        if m == "ridge":
            return shade(BRONZE, .8 + .4 * h(q.tx, q.ty, 73)), False
        if m in ("mail", "mailhem"):                               # rings, row by row, gone in places
            if m == "mailhem" and side and last < int(3.6 * h(q.i, seed, 77)):
                return None, False
            if m == "mail" and side and blot(q, seed + 79) > .88:
                return woven(q, cloth), False
            col = lerp(IRON, RUST, .55 if blot(q, 81, 3) > .74 else .1)
            return shade(col, (1.08 if (q.i + q.j) % 2 else .74) * (.9 + .2 * h(q.tx, q.ty, 83))), False
        if m == "shield":                                          # round, painted in quarters, the rim rusted, planks split
            if q.face in ("front", "back"):
                x, y = q.i - (q.fw - 1) / 2, q.j - (q.fh - 1) / 2
                d = math.hypot(x, y)
                if d > 6.1 or d > 5 and h(q.i, q.j, 91) > .82:
                    return None, False
                if d > 5:
                    return shade(RUST, .8 + .4 * h(q.tx, q.ty, 92)), False
                if q.face == "back" or q.i % 3 == 0 and h(q.i, q.j // 3, 93) > .25:
                    return shade(c("4a3626"), .75 + .4 * h(q.tx, q.ty, 94)), False
                return shade(c("8a3a2c") if (x > 0) == (y > 0) else c("b0a284"), .7 + .35 * h(q.tx, q.ty, 95)), False
            return (None if abs(q.i - (max(q.fw, q.fh) - 1) / 2) > 2 and q.face in ("top", "bottom") or abs(q.j - (q.fh - 1) / 2) > 2 and side else RUST_DARK), False
        if m == "blade":                                           # notched along the edge
            if q.face in ("left", "right") and q.j == q.fh - 1 and h(q.i, 1, 96) > .72:
                return None, False
            return shade(lerp(IRON, RUST, .7 if blot(q, 97) > .55 else .1), .8 + .5 * h(q.tx, q.ty, 98)), False
        if m == "linen":                                           # bandages, wound and slipping
            return shade(cloth, (1.12, .95, .62)[(q.j * 2 + q.i // 2) % 3] * (.88 + .2 * h(q.tx, q.ty, 99))), False
        if m == "weed":                                            # wet weed ending in strings
            if side and last < int(5 * h(q.i, seed, 101)) or side and h(q.i, q.j // 3, 102) > .9:
                return None, False
            return strands(q, hair), False
        raise KeyError(m)
    return colour


def skull(P, B, y=0, z=0):
    P("head", None, (0, y, z))
    P("hat", "head", (0, 0, 0))
    B("head", "skull", -3.5, -8, -3.5, 7, 6, 7)
    B("head", "brow", -3.5, -6, -4.5, 7, 1, 1)
    B("head", "cheek", -3.5, -3.5, -4.2, 2, 2, 1, key="cheek")
    B("head", "cheek", 1.5, -3.5, -4.2, 2, 2, 1, True, key="cheek")
    B("head", "teeth", -2.5, -2, -3.8, 5, 1, 5)
    P("jaw", "head", (0, -1.4, .6), (.14, 0, 0))
    B("jaw", "jaw", -3, 0, -4.8, 6, 2, 5)


def brute(P, B, L):
    """The big one: a heap of shoulders under a bear's skin, one arm grown far too large, a chain round the chest."""
    skull(P, B, 1, -2)
    P("body", None, (0, 0, 0))
    B("body", "neck", -2.5, -1.5, -4, 5, 4, 4)
    B("body", "torso", -6.5, -1, -4, 13, 8, 8, key="chest")
    P("hump", "body", (0, 0, 3), (-.2, 0, 0))
    B("hump", "fur", -6, -2.5, -2, 12, 7, 4)
    B("body", "flesh", -5, 7, -3.5, 10, 3, 7, key="belly")
    B("body", "trousers", -4.5, 10, -2.5, 9, 2, 5, key="hips")
    B("body", "belt", -5.5, 9, -4, 11, 1, 8)
    P("strap", "body", (0, 3, -4.4), (0, 0, .62))
    B("strap", "iron", -8, -.5, -.4, 16, 1, 1)
    P("strap2", "body", (0, 3, 4.6), (0, 0, -.62))
    B("strap2", "iron", -8, -.5, -.4, 16, 1, 1, key="strap2")
    # the right arm
    P("right_arm", None, (-8, 2, 0))
    B("right_arm", "flesh", -3.5, -3, -2.5, 5, 9, 5)
    B("right_arm", "fur", -4, -4, -3, 6, 4, 6, key="shoulderfur")
    P("right_forearm", "right_arm", (-1, 5.6, 0), (-.2, 0, 0))
    B("right_forearm", "flesh", -3, 0, -3, 6, 8, 6)
    B("right_forearm", "iron", -3.5, 1, -3.5, 7, 1, 7, key="shackle")
    B("right_forearm", "ring", -3.5, 4, -3.5, 7, 1, 7, key="shackle2")
    B("right_forearm", "hand", -3, 8, -3.5, 6, 4, 7, key="fist")
    for i, z in enumerate((-3.4, -1.1, 1.2)):
        P(f"right_finger{i}", "right_forearm", (-.5, 11.4, z + 1), (0, 0, -.5))
        B(f"right_finger{i}", "claw", -1, 0, -1, 2, 3, 2, key="bigfinger")
    P("left_arm", None, (7.5, 2, 0))
    L("left_arm", 1, (-2.5, -2.5, -2, 4, 8, 4), mat="flesh")
    P("left_forearm", "left_arm", (.5, 5, 0), (-.2, 0, 0))
    L("left_forearm", 1, (-2, 0, -2, 4, 7, 4), (-1.5, 7, -2, 3, 3, 4), mat=["wraps", "hand"])
    for n, s in (("right", -1), ("left", 1)):
        P(f"{n}_leg", None, (s * 2.8, 12, 0))
        L(f"{n}_leg", s, (-2.5, -.5, -2.5, 5, 7, 5), mat="trousers")
        P(f"{n}_shin", f"{n}_leg", (0, 6, 0))
        L(f"{n}_shin", s, (-2, 0, -2, 4, 5, 4), mat="wraps")
        P(f"{n}_foot", f"{n}_shin", (0, 4.6, 0))
        L(f"{n}_foot", s, (-2, -.8, -4, 4, 2, 6), mat="shoe")
    P("skirt_front", "body", (0, 10, -4))
    B("skirt_front", "fringe", -5, 0, 0, 10, 6, 0)
    P("skirt_back", "body", (0, 10, 3.4))
    B("skirt_back", "fringe", -5, 0, 0, 10, 6, 0)
    # the bear: its mask pulled over the brow, the hide down the back
    B("head", "fur", -4.5, -9, -4, 9, 4, 9, key="hood")
    B("head", "fur", -2.5, -8, -7.5, 5, 2, 4, key="muzzle")
    B("head", "claw", -1, -8.4, -8, 2, 1, 1, key="bearnose")
    for x, f in ((-2.4, False), (1.4, True)):
        B("head", "bone", x, -6, -7.2, 1, 2, 1, f, key="bearfang")
    for x, f in ((-5, False), (2, True)):
        B("head", "fur", x, -11, -1, 3, 2, 1, f, key="ear")
    P("mantle_back", "body", (0, 0, 5.2), (.08, 0, 0))
    B("mantle_back", "fringe", -7, 0, 0, 14, 18, 0)


def gaunt(P, B, L):
    """Starved and drawn out: a spine, a cage of ribs, arms that reach the ground. It hunts on all fours."""
    skull(P, B, 0, -1)
    P("body", None, (0, 0, 0))
    B("body", "neck", -1, -3, -2, 2, 5, 2)
    B("body", "torso", -3, 0, -2, 6, 7, 4, key="chest")
    B("body", "flesh", -1.5, 7, -1, 3, 4, 2, key="waist")
    B("body", "flesh", -3, 10, -1.5, 6, 2, 3, key="hips")
    for i in range(5):                                             # the spine stands out of the back
        P(f"spine{i}", "body", (0, .5 + 2.3 * i, 1.6 - (.8 if i > 2 else 0)), (-.5, 0, 0))
        B(f"spine{i}", "bone", -.5, -.5, 0, 1, 1, 2, key="knob")
    for n, s in (("right", -1), ("left", 1)):
        P(f"{n}_arm", None, (s * 3.8, 1.5, 0))
        L(f"{n}_arm", s, (-1.5, -1, -1, 2, 9, 2), mat="flesh")
        P(f"{n}_forearm", f"{n}_arm", (s * .5, 7.6, 0), (-.2, 0, 0))
        L(f"{n}_forearm", s, (-1, 0, -1, 2, 9, 2), (-1.5, 8.6, -1.5, 3, 2, 3), mat=["flesh", "hand"])
        for i, (z, rx) in enumerate(((-1.3, -.3), (0, -.05), (1.3, .2))):
            P(f"{n}_finger{i}", f"{n}_forearm", (0, 10.2, z), (rx, 0, s * -.1))
            L(f"{n}_finger{i}", s, (-.5, 0, -.5, 1, 5, 1), mat="claw")
        P(f"{n}_leg", None, (s * 1.8, 12, 0))
        L(f"{n}_leg", s, (-1, -.5, -1.5, 2, 7, 3), mat="flesh")
        P(f"{n}_shin", f"{n}_leg", (0, 6, 0))
        L(f"{n}_shin", s, (-1, 0, -1, 2, 5, 2), mat="flesh")
        P(f"{n}_foot", f"{n}_shin", (0, 4.6, 0))
        L(f"{n}_foot", s, (-1.5, 0, -4, 3, 1, 5), mat="claw")
    P("skirt_front", "body", (0, 10.5, -1.7))
    B("skirt_front", "skirt", -2.5, 0, 0, 5, 7, 0)
    P("skirt_back", "body", (0, 10.5, 1.7))
    B("skirt_back", "skirt", -2.5, 0, 0, 5, 6, 0)
    P("hair_back", "head", (0, -7.6, 3.6), (.06, 0, 0))
    B("hair_back", "lock", -3.5, 0, 0, 7, 11, 0)
    P("hair_right", "head", (-3.8, -7.6, 0))
    B("hair_right", "lock", 0, 0, -1, 0, 10, 4)


def build(look):
    paintit = painter(look)

    def skin(m, q):
        col, shines = paintit(m, q)
        return col if col is None else shade(col, .28) if shines else lit(col, q)     # dark under the glow: that goes out when it dies
    M = Model(look, SIZE, 1, skin)
    P, B, L = M.part, M.box, M.limb
    if look in ("brute", "gaunt"):
        (brute if look == "brute" else gaunt)(P, B, L)
        return M, paintit
    bare = {"runic": "torso", "warrior": "mail", "husk": "linen", "drowned": "cloth", "villager": "cloth", "thrall": "cloth", "bearded": "leather", "ribbed": "torso", "helmed": "mail", "shieldmaiden": "cloth"}[look]
    sleeve = {"runic": "flesh", "warrior": "mail", "husk": "linen", "drowned": "cloth", "villager": "cloth", "thrall": "cloth", "bearded": "flesh", "ribbed": "flesh", "helmed": "mail", "shieldmaiden": "hem_"}[look]

    # ---- head: a narrow skull with a heavy brow and a jaw that hangs
    skull(P, B)

    # ---- body: broad shoulder blades, thin waist, hips
    P("body", None, (0, 0, 0))
    B("body", "neck", -1.5, -2.5, -1.5, 3, 4, 3)
    if look == "ribbed":                                           # the chest lies open: spine, a lit hollow, ribs round it
        B("body", "hollow", -3.5, .5, .2, 7, 6, 2)
        B("body", "torso", -4, 0, 1, 8, 7, 2)
        B("body", "flesh", -4, 0, -2, 8, 1, 3)
        for i, (y, w) in enumerate(((1.2, 4), (3.2, 4), (5.2, 3))):
            P(f"rib{i}", "body", (0, y, 0), (0, 0, 0))
            for s in (-1, 1):
                x = -4 if s < 0 else 3
                B(f"rib{i}", "rib", x, 0, -2.4, 1, 1, 4, s > 0, key="ribside")
                B(f"rib{i}", "rib", -4 if s < 0 else 4 - (w - 1), 0, -2.6, w - 1, 1, 1, s > 0, key=f"ribfront{w}")
        B("body", "bone", -.5, 1, -2.8, 1, 5, 1)
    else:
        B("body", bare, -4, 0, -2.5, 8, 7, 5)
    P("hump", "body", (0, 1, 2), (-.22, 0, 0))
    B("hump", "torso" if look == "ribbed" else bare, -3.5, -1, -1, 7, 5, 2)
    B("body", "linen" if look == "husk" else "cloth" if look in ("thrall", "shieldmaiden", "drowned", "villager") else "flesh" if look in ("ribbed", "runic") else "leather" if look == "bearded" else "mail",
      -3.5, 7, -2, 7, 3, 4)
    B("body", "trousers", -4, 10, -2, 8, 2, 4, key="hips")
    if look != "thrall":
        B("body", "belt", -4.5, 9, -2.5, 9, 1, 5)

    # ---- arms: long, the elbows knobbed, the fingers long and dark
    for n, s in (("right", -1), ("left", 1)):
        stump = look == "ribbed" and s > 0
        arm, fore = f"{n}_arm", f"{n}_forearm"
        up = "cloth" if sleeve == "hem_" else sleeve
        P(arm, None, (s * 5, 2, 0))
        L(arm, s, (-2.5, -2, -1.5, 3, 7, 3), mat=up)
        if stump:                                                  # the left arm ends at the elbow
            B(arm, "bone", -.5, 5, -.5, 1, 3, 1, key="stump")
            B(arm, "flesh", -1, 4.6, -1, 2, 1, 2, key="stumpflesh")
            continue
        P(fore, arm, (s * .5 * 2, 4.6, 0), (-.2, 0, 0))
        L(fore, s, (-1.5, 0, -1.4, 3, 6, 3), (-1, 5.6, -1.2, 2, 2, 2), mat=["flesh", "hand"])
        for i, (z, r) in enumerate(((-1.4, -.2), (-.3, -.05), (.8, .12))):
            P(f"{n}_finger{i}", fore, (0, 7.4, z + .2), (r, 0, s * -.08))
            L(f"{n}_finger{i}", s, (-.5, 0, -.5, 1, 3, 1), mat="claw")
        P(f"{n}_thumb", fore, (s * -1, 6, -.8), (-.5, 0, s * .35))
        L(f"{n}_thumb", s, (-.5, 0, -.5, 1, 2, 1), mat="claw")

    # ---- legs: thigh, shin, foot
    for n, s in (("right", -1), ("left", 1)):
        leg, shin, foot = f"{n}_leg", f"{n}_shin", f"{n}_foot"
        P(leg, None, (s * 2, 12, 0))
        L(leg, s, (-2, -.5, -2, 4, 7, 4), mat="trousers")
        P(shin, leg, (0, 6, 0))
        L(shin, s, (-1.5, 0, -1.4, 3, 5, 3), mat="linen" if look == "husk" else "flesh" if look in ("ribbed", "drowned", "runic") or look == "thrall" and s > 0 else "wraps")
        P(foot, shin, (0, 4.6, 0))
        L(foot, s, (-1.5, 0, -3.5, 3, 1, 5), (-1.5, -.8, -1.8, 3, 1, 3), mat=["hand", "flesh"] if look in ("ribbed", "thrall", "husk", "drowned") else ["shoe", "shoe"])

    def skirt(m, length, w=9):
        P("skirt_front", "body", (0, 10, -2.6))
        B("skirt_front", m, -w / 2, 0, 0, w, length, 0)
        P("skirt_back", "body", (0, 10, 2.6))
        B("skirt_back", m, -w / 2, 0, 0, w, length, 0)
        for n, s in (("right", -1), ("left", 1)):
            P(f"skirt_{n}", "body", (s * 4.4, 10, 0))
            B(f"skirt_{n}", m, 0, 0, -2.5, 0, length - 1, 5, s > 0, key="skirt_side")

    if look == "thrall":                                           # a bog-dead thrall: tunic, rope belt, the noose still on
        skirt("skirt", 6)
        B("body", "rope", -4, 9, -2.5, 8, 1, 5, key="ropebelt")
        P("noose", "body", (0, -.6, 0), (.12, 0, .06))
        B("noose", "rope", -2.5, 0, -2.5, 5, 1, 5)
        P("noose_end", "noose", (1, .8, -2.8), (-.06, 0, -.08))
        B("noose_end", "rope", -.5, 0, -.5, 1, 7, 1)
    if look == "bearded":                                          # an old karl: a beard to the belt, bronze rings, leather
        skirt("hem", 6)
        B("head", "hair", -4, -6.5, 0, 8, 5, 4, key="backhair")
        P("beard", "jaw", (0, .6, -4.6), (-.1, 0, 0))
        B("beard", "beard", -3, 0, -.6, 6, 7, 2)
        P("beard_end", "beard", (0, 6, .4), (0, 0, 0))
        B("beard_end", "braid", -1, 0, -1, 2, 6, 2)
        B("beard_end", "ring", -1.5, 3, -1.5, 3, 1, 3)
        B("head", "beard", -3.5, -2.3, -4.6, 7, 2, 1, key="moustache")
        B("right_arm", "ring", -3, 2, -2, 4, 1, 4, key="armring")
        B("left_arm", "ring", -1, 2, -2, 4, 1, 4, True, key="armring")
        P("strap", "body", (0, 3.5, -2.7), (0, 0, .7))
        B("strap", "belt", -5, -.5, -.3, 10, 1, 1)
    if look == "ribbed":                                           # hardly more than bones; a rag over one shoulder
        skirt("skirt", 7)
        B("head", "lock", -3.8, -7.5, 1.5, 3, 8, 2, key="lastlock")
        P("rag", "body", (-3.6, -.4, 0), (0, 0, .1))
        B("rag", "skirt", -1.5, 0, -2.9, 3, 5, 0, key="rag_front")
        B("rag", "cloth", -1.5, -.3, -3, 3, 1, 6, key="rag_top")
        B("rag", "skirt", -1.5, 0, 3.2, 3, 9, 0, key="rag_back")
    if look == "helmed":                                           # a warrior of the barrow: spectacle helm, mail, a fur collar
        skirt("mailhem", 5)
        B("head", "iron", -4, -9, -4, 8, 3, 8, key="dome")
        B("head", "iron", -2.5, -10, -2.5, 5, 1, 5, key="crown")
        B("head", "ridge", -.5, -10.5, -4.5, 1, 2, 9, key="crest")
        B("head", "iron", -.5, -6, -5, 1, 3, 1, key="nasal")
        B("head", "iron", -4, -6.2, -4.8, 4, 1, 1, key="spectacle")
        B("head", "iron", 0, -6.2, -4.8, 4, 1, 1, True, key="spectacle")
        P("aventail", "head", (0, -5, 3.6), (.08, 0, 0))
        B("aventail", "mailhem", -4, 0, 0, 8, 6, 0)
        B("head", "mailhem", -4, -5, -2, 0, 5, 6, key="aventail_side")
        B("head", "mailhem", 4, -5, -2, 0, 5, 6, True, key="aventail_side")
        P("collar", "body", (0, -.4, .3), (.12, 0, 0))
        B("collar", "fur", -5, -1, -2.8, 10, 2, 6)
        B("right_arm", "iron", -3, -2.8, -2, 4, 3, 4, key="pauldron")
    if look == "shieldmaiden":                                     # long hair over a ruined face, brooches, a fur mantle
        skirt("skirt", 9, 8)
        B("head", "hair", -4, -8.5, -3.4, 8, 3, 8, key="crownhair")
        P("hair_back", "head", (0, -6, 3.8), (.06, 0, 0))
        B("hair_back", "lock", -4, 0, -.8, 8, 13, 1)
        P("hair_right", "head", (-3.8, -6, -1.4), (0, 0, .04))
        B("hair_right", "lock", -.5, 0, -2.2, 1, 11, 4)
        P("braid", "head", (3.4, -4.5, -2.6), (-.08, 0, -.06))
        B("braid", "braid", -1, 0, -1, 2, 11, 2)
        B("braid", "ring", -1.5, 8, -1.5, 3, 1, 3)
        P("mantle", "body", (0, -.6, .2), (.06, 0, 0))
        B("mantle", "fur", -6, -.6, -3, 12, 2, 6)
        P("mantle_back", "mantle", (0, 1, 3.2), (.08, 0, 0))
        B("mantle_back", "fringe", -6, 0, 0, 12, 10, 0)
        B("mantle", "fringe", -6, 1.4, -3, 4, 3, 0, key="mantle_front")
        B("mantle", "fringe", 2, 1.4, -3, 4, 3, 0, True, key="mantle_front")
        B("body", "ring", -3, 1.8, -3.2, 2, 2, 1, key="brooch")
        B("body", "ring", 1, 1.8, -3.2, 2, 2, 1, True, key="brooch")
    if look == "warrior":                                          # one of the king's own: closed helm, cloak, sword and shield
        skirt("mailhem", 6)
        B("head", "iron", -4, -9, -4, 8, 4, 8, key="dome")
        B("head", "iron", -3, -10, -3, 6, 1, 6, key="crown")
        B("head", "ridge", -1, -11, -5, 2, 3, 2, key="boar")       # the boar on the crest
        B("head", "ridge", -.5, -10.8, -3, 1, 2, 8, key="crest")
        B("head", "iron", -.5, -6, -5, 1, 4, 1, key="nasal")
        B("head", "ridge", -4, -6, -4.8, 8, 1, 1, key="browridge")
        for x, f in ((-4.2, False), (3.2, True)):
            B("head", "iron", x, -5, -4.2, 1, 5, 4, f, key="cheekplate")
            B("head", "iron", x if x < 0 else 2.2, -3, -4.8, 2, 3, 1, f, key="cheekfront")
        P("aventail", "head", (0, -5, 3.9), (.08, 0, 0))
        B("aventail", "mailhem", -4, 0, 0, 8, 6, 0)
        for x, n in ((-3, "right_arm"), (-1, "left_arm")):
            B(n, "iron", x, -2.8, -2, 4, 2, 4, x == -1, key="pauldron")
            B(n, "leather", x + .5 if x == -3 else x - .5 + 1, -.8, -2, 3, 3, 4, x == -1, key="pauldron2")
        P("mantle_back", "body", (0, -.4, 3), (.08, 0, 0))
        B("mantle_back", "skirt", -5, 0, 0, 10, 18, 0, key="cloak")
        B("body", "fur", -5, -1, -2.6, 10, 2, 6, key="collar")
        P("blade", "right_forearm", (0, 7.4, -.2), (.12, 0, 0))
        B("blade", "leather", -.5, -.5, -1, 1, 1, 4, key="grip")
        B("blade", "ridge", -.5, -1, 3, 1, 2, 1, key="pommel")
        B("blade", "ridge", -.5, -2, -2, 1, 4, 1, key="guard")
        B("blade", "blade", -.5, -1, -14, 1, 2, 12)
        P("shield", "body", (6.5, 6, 0), (0, -1.4, 0))
        B("shield", "shield", -6, -6, 0, 12, 12, 1)
        B("shield", "iron", -1.5, -1.5, -1, 3, 3, 1, key="boss")
    if look == "runic":                                            # the one who cut the runes for the others: stag's antlers, a stone on his back
        skirt("skirt", 10, 8)
        B("head", "hair", -4, -8.5, -1, 8, 4, 5, key="backhair")
        P("hair_back", "head", (0, -5, 4.2), (.06, 0, 0))
        B("hair_back", "lock", -3.5, 0, 0, 7, 12, 0)
        for n, s in (("right", -1), ("left", 1)):                  # broken on one side
            P(f"{n}_antler", "head", (s * 2.4, -8, -.5), (-.2, 0, s * .55))
            L(f"{n}_antler", s, (-.5, -6, -.5, 1, 6, 1), mat="antler")
            P(f"{n}_tine", f"{n}_antler", (0, -2.6, 0), (.9, 0, s * .2))
            L(f"{n}_tine", s, (-.5, -3, -.5, 1, 3, 1), mat="antler")
            if s > 0:
                continue
            P(f"{n}_antler2", f"{n}_antler", (0, -5.6, 0), (.1, 0, s * -.75))
            L(f"{n}_antler2", s, (-.5, -5, -.5, 1, 5, 1), mat="antler")
            P(f"{n}_tine2", f"{n}_antler2", (0, -2, 0), (.2, 0, s * .9))
            L(f"{n}_tine2", s, (-.5, -3, -.5, 1, 3, 1), mat="antler")
        P("slab", "body", (0, 1, 4), (-.1, 0, .08))
        B("slab", "stone", -3, -2, -.6, 6, 10, 2, key="slab")
        B("right_forearm", "rope", -2, 3.8, -2, 4, 1, 4, key="cord")
        P("noose_end", "body", (2.5, 10, -2.9), (0, 0, 0))
        B("noose_end", "stone", -1, 0, -.5, 2, 3, 1, key="tablet")
    if look == "husk":                                             # dried out in the sand: linen round and round, a shawl, gold
        skirt("skirt", 9, 8)
        B("head", "linen", -4, -8.5, -4, 8, 3, 8, key="shawl")
        B("head", "linen", -4, -5.5, -2, 8, 6, 6, key="shawl2")
        P("hair_back", "head", (0, -2, 4.2), (.06, 0, 0))
        B("hair_back", "skirt", -3.5, 0, 0, 7, 9, 0, key="shawlend")
        B("body", "ring", -4.5, .5, -3, 9, 1, 6, key="torc")
        B("body", "ring", -1, 1.5, -3.2, 2, 2, 1, key="amulet")
        P("noose_end", "body", (2.2, 7, -2.6), (0, 0, 0))
        B("noose_end", "skirt", -1, 0, 0, 2, 9, 0, key="strip")
        B("right_arm", "ring", -3, 3, -2, 4, 1, 4, key="armring")
    if look == "drowned":                                          # the draug: weed for hair, shells grown on, weed over the shoulder
        skirt("skirt", 8)
        B("head", "hair", -4, -8.5, -3.8, 8, 2, 8, key="weedcap")
        P("hair_back", "head", (0, -7, 4.2), (.06, 0, 0))
        B("hair_back", "weed", -4, 0, 0, 8, 14, 0)
        P("hair_right", "head", (-4.1, -7, -1.4), (0, 0, .04))
        B("hair_right", "weed", 0, 0, -2.2, 0, 11, 6)
        P("braid", "head", (4.1, -7, -1.4), (0, 0, -.04))
        B("braid", "weed", 0, 0, -2.2, 0, 10, 6, key="weedleft")
        B("head", "bone", 1.5, -8.9, -1, 2, 1, 2, key="shell")
        B("right_arm", "bone", -3, -.5, -1, 1, 2, 2, key="shell2")
        B("body", "bone", 1.5, 4, -3, 2, 2, 1, key="shell3")
        P("mantle_back", "body", (0, 0, 2.9), (.08, 0, 0))
        B("mantle_back", "weed", -5, 0, 0, 10, 12, 0, key="weedback")
        P("noose_end", "body", (-2.4, .4, -2.8), (0, 0, 0))
        B("noose_end", "weed", -1.5, 0, 0, 3, 11, 0, key="weedfront")
    if look == "villager":                                         # someone's neighbour, not long dead: the robe, the nose
        skirt("skirt", 11)
        B("head", "cheek", -1, -4.6, -5.6, 2, 4, 2, key="nose")
        B("head", "hair", -4, -8.5, .5, 8, 6, 4, key="backhair")
        B("head", "hair", -3, -6.2, -4.7, 6, 1, 1, key="onebrow")
        P("noose_end", "body", (0, 1, -2.8), (0, 0, 0))
        B("noose_end", "hem", -3, 0, 0, 6, 9, 0, key="apron")
    return M, paintit


def main():
    methods, shown = [], []
    TEX.mkdir(parents=True, exist_ok=True)
    for look in LOOKS:
        M, paintit = build(look)
        uv = pack(M.parts, *SIZE)
        skin = paint(M.parts, uv, SIZE)
        M.colour = lambda m, q, p=paintit: (lambda r: r[0] if r[1] else None)(p(m, q))
        glow = paint(M.parts, uv, SIZE)
        skin.save(TEX / f"draugr_{look}.png")
        glow.save(TEX / f"draugr_{look}_glow.png")
        methods.append(java_method(look, M.parts, uv, SIZE))
        shown.append((look, M, uv, Image.alpha_composite(skin, glow), glow))
    write_java(ROOT / "src/main/java/com/mechanical/client/hostile/DraugrGeometry.java", "com.mechanical.client.hostile", "DraugrGeometry",
               "scripts/gen_draugr.py", methods)
    if "--preview" in sys.argv:
        from model_preview import preview
        out = sys.argv[sys.argv.index("--preview") + 1]
        pose = {"right_arm": ((0, 0, 0), (-.7, 0, .1)), "left_arm": ((0, 0, 0), (-.15, 0, -.08)), "right_leg": ((0, 0, 0), (-.25, 0, 0)), "right_shin": ((0, 0, 0), (.2, 0, 0))}
        rows = [preview(M.parts, uv, SIZE, s, g, out, pose, title=look, cell=(330, 400)) for look, M, uv, s, g in shown]
        sheet = Image.new("RGB", (rows[0].width, sum(r.height for r in rows)))
        for i, r in enumerate(rows):
            sheet.paste(r, (0, i * r.height))
        sheet.save(out)
    print("draugr ok")


if __name__ == "__main__":
    main()
