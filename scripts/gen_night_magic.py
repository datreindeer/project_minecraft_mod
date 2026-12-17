"""The magic of the night (hostile.Necromancer, Mara, Gast; docs/hostile-mobs-plan.md section 6): boxes (client/hostile/
NightMagicGeometry.java), skins and glow layers (textures/entity/hostile/), spawn eggs, loot tables and lang, also for the
Runic Draugr (its body: gen_draugr.py).

Necromancer: a robed man under a ram's skull, raven feathers over the shoulders, a staff with a burning skull, dead souls
circling him; violet cloth, green light. Mara: a nightmare of black smoke with a pale mask for a face, hair and claws,
crimson light, fading away below. Gast: a restless dead in its torn shroud, the jaw hanging, broken chains on its wrists,
icy light. Facing -z, y down, feet at y 24. Mara and Gast are drawn translucent: the skins carry their alpha.

Needs the merged Minecraft jar (vanilla eggs). Run: python scripts/gen_night_magic.py [--preview out.png]
Order: after gen_spells (magical_creatures, fears_light), before gen_block_items / gen_advancements.
"""
import glob
import io
import json
import math
import sys
import zipfile
from pathlib import Path

from PIL import Image

from box_paint import Model, h, java_method, lerp, lit, pack, paint, shade, write_java

ROOT = Path(__file__).resolve().parent.parent
A = ROOT / "src/main/resources/assets/mechanical"
D = ROOT / "src/main/resources/data/mechanical"
TEX = A / "textures/entity/hostile"
SIZE = (128, 128)


def c(s):
    return tuple(int(s[i:i + 2], 16) for i in (0, 2, 4))


BONE, BONE_DARK, DARK = c("d6cbaa"), c("7c6f58"), c("0d0a12")


def grain(q, salt, lo=.86, hi=1.14):
    return lo + (hi - lo) * h(q.tx, q.ty, salt)


def side(q):
    return q.face in ("front", "back", "left", "right")


# small runes, 3 wide and 5 high, sewn or carved in rows
RUNES = ["#.##.#.##.#.#.#", ".#.###.#..#..#.", "##.#.###.#..#..", "#.#.#..#..#.#.#", "#..##.#.##..#..", "#.####.##.##.##"]


def rune(i, j, n):
    """Whether the texel (i, j) of the n:th rune is part of its stroke."""
    return 0 <= i < 3 and 0 <= j < 5 and RUNES[n % len(RUNES)][j * 3 + i] == "#"


# ------------------------------------------------------------------------------------------------ Necromancer
ROBE, ROBE_DARK, TRIM = c("46306a"), c("1d1430"), c("8a6f3e")
FEATHER, GREEN, GREEN_DIM, WOOD = c("1c2030"), c("7dff5e"), c("2f8a3c"), c("4a3a2c")


def necro_paint(m, q):
    last = q.fh - 1 - q.j
    if m in ("robe", "hem", "cape", "sleeve", "hood"):
        if m in ("hem", "cape") and side(q) and last < int((4 if m == "hem" else 7) * h(q.i // 1, 3, 11 + (q.key == "cape"))):
            return None, False
        col = lerp(ROBE_DARK, ROBE, .45 + .4 * h(q.tx // 2, q.ty // 5, 5))
        if side(q):
            col = shade(col, (1.12, .96, .74, .92)[(q.i + q.j // 7) % 4])          # folds
        col = shade(col, grain(q, 7))
        if m == "robe" and q.face == "front" and q.key == "chest" and abs(q.i - (q.fw - 1) / 2) < 1:
            return shade(TRIM, grain(q, 8)), False                                   # the gold band down the front
        if q.key == "skirt2" and side(q) and 1 <= q.j <= 5:                          # a row of runes round the hem, smouldering
            if rune(q.i % 5 - 1, q.j - 1, q.i // 5 + len(q.face)):
                return GREEN_DIM, True
        if m == "hood" and q.face == "front":
            col = shade(col, 1.15)
        if m == "sleeve" and q.face == "bottom" or q.key == "hoodtop" and q.face == "bottom":
            return DARK, False
        if m == "sleeve" and side(q) and last == 0:
            return shade(TRIM, grain(q, 8)), False
        return col, False
    if m == "belt":
        return shade(BONE if q.i % 3 else BONE_DARK, grain(q, 12)), False            # finger bones on a cord
    if m in ("feather", "featherfringe"):
        if m == "featherfringe" and side(q) and last < (2, 1, 0, 1)[q.i % 4] + int(2 * h(q.i // 4, 1, 14)):
            return None, False
        barb = (.7, 1.25, 1.05, .8)[q.i % 4]
        col = shade(FEATHER, barb * (1.25 if (q.j + (q.i // 4) * 2) % 5 == 0 else .95) * grain(q, 15))
        return lerp(col, c("3f4f8a"), .25 if q.i % 4 == 1 else 0), False             # the blue sheen of a raven
    if m == "mask":                                                                  # the ram's skull, worn low
        if q.face == "front":
            x = abs(q.i - (q.fw - 1) / 2)
            if q.j in (2, 3) and 1 < x < 3:
                return (GREEN if q.j == 2 and x < 2 else GREEN_DIM), True
            if q.j in (1, 2, 3) and x > .9:
                return DARK, False
        crack = q.face in ("front", "top") and h(q.i // 2, q.j // 2, 17) > .86
        return shade(BONE_DARK if crack else BONE, grain(q, 18)), False
    if m == "snout":
        if q.face == "front":
            return (DARK if q.j >= 1 else BONE), False
        if q.face in ("left", "right") and q.j == 1 and q.i < 2:
            return DARK, False
        return shade(BONE, grain(q, 19) * (.8 if q.face == "bottom" else 1)), False
    if m == "teeth":
        return shade(BONE if q.i % 2 else BONE_DARK, grain(q, 20)), False
    if m == "horn":
        return shade(lerp(BONE_DARK, c("3a3028"), .5 + .3 * math.sin((q.j if side(q) else q.i) * 3.1)), (1.2 if int(q.z * 1.0) % 2 else .78) * grain(q, 21)), False
    if m == "bone":
        return shade(BONE, grain(q, 22) * (.72 if q.i % 2 and side(q) else 1)), False
    if m == "claw":
        return shade(BONE_DARK if last < 1 else BONE, grain(q, 23)), False
    if m == "wood":
        return shade(WOOD, (1.2 if (q.i + q.j) % 3 == 0 else .85) * grain(q, 24)), False
    if m == "skulllet":                                                              # small skulls: on the shoulders, the staff
        if q.face == "front" and q.j == 1 and q.i in (0, q.fw - 1):
            return GREEN, True
        if q.face == "front" and q.j == q.fh - 1:
            return (DARK if q.i % 2 else BONE), False
        return shade(BONE, grain(q, 25)), False
    if m == "flame":                                                                 # planes: a ragged tongue, white-green at the root
        x = abs(q.i - (q.fw - 1) / 2) / (q.fw / 2)
        u = last / (q.fh - 1)                                                        # 0 at the root
        if x > 1.05 - u * .9 - .25 * h(q.i, q.j, 26):
            return None, False
        return lerp(c("e6ffd0"), lerp(GREEN, GREEN_DIM, u), min(1, u * 1.5 + x * .5)), True
    if m == "soul":
        if q.face == "front" and (q.j == 1 and q.i != 1):
            return c("eaffda"), True
        return lerp(GREEN_DIM, GREEN, .25 + .4 * h(q.tx, q.ty, 27)), True
    if m == "soultail":
        if last < int(5 * h(q.i, 2, 28)):
            return None, False
        return shade(GREEN_DIM, .9 * last / q.fh + .1), True
    if m == "cord":
        return (None if q.i % 2 and last < 2 else shade(TRIM, grain(q, 29))), False
    raise KeyError(m)


def necromancer():
    M = Model("necromancer", SIZE, 1, None)
    P, B, L = M.part, M.box, M.limb
    P("body", None, (0, 1, 0))
    B("body", "robe", -4, 0, -2.5, 8, 9, 5, key="chest")
    B("body", "robe", -3.5, 9, -2.5, 7, 3, 5, key="waist")
    B("body", "belt", -4, 10, -3, 8, 1, 6)
    for i, x in enumerate((-2.6, 2.2)):                              # what hangs from it: a skull, a pouch of cords
        P(f"charm{i}", "body", (x, 11, -3.1))
        B(f"charm{i}", "skulllet" if i == 0 else "cord", -1.5 if i == 0 else -1, 0, -1.5 if i == 0 else 0, 3, 3 if i == 0 else 7, 2 if i == 0 else 0)
    P("skirt1", "body", (0, 12, 0))
    B("skirt1", "robe", -4.5, 0, -3, 9, 5, 6, key="skirt1")
    P("skirt2", "skirt1", (0, 4.6, 0))
    B("skirt2", "robe", -5.5, 0, -4, 11, 6, 8, key="skirt2")
    for n, (x, z, w, d) in {"front": (-5.5, -4, 11, 0), "back": (-5.5, 4, 11, 0), "right": (-5.5, -4, 0, 8), "left": (5.5, -4, 0, 8)}.items():
        B("skirt2", "hem", x, 5.6, z, w, 4, d, key="hem_" + ("long" if d == 0 else "short"))
    P("cape", "body", (0, 1.5, 3.6), (.1, 0, 0))
    B("cape", "cape", -6, 0, 0, 12, 22, 0, key="cape")
    # raven feathers over the shoulders
    P("mantle", "body", (0, 0, 0))
    B("mantle", "feather", -6.5, -1.6, -3.5, 13, 3, 7, key="mantle")
    P("mantle_back", "mantle", (0, 1, 3.7), (.14, 0, 0))
    B("mantle_back", "featherfringe", -7, 0, 0, 14, 9, 0, key="mfb")
    P("mantle_back2", "mantle", (0, -1, 3.9), (.2, 0, 0))
    B("mantle_back2", "featherfringe", -6, 0, 0, 12, 6, 0, key="mfb2")
    for n, s in (("right", -1), ("left", 1)):
        P(f"mantle_{n}", "mantle", (s * 4, 1, -3.7), (-.1, 0, s * -.12))
        L(f"mantle_{n}", s, (-2.5, 0, 0, 5, 6, 0), mat="featherfringe")
        P(f"mantle_side_{n}", "mantle", (s * 6.6, .6, 0), (0, 0, s * -.2))
        B(f"mantle_side_{n}", "featherfringe", 0, 0, -3.5, 0, 6, 7, s > 0, key="mfs")
    # the head: hood, the ram's skull, its horns
    P("head", None, (0, 0, -1))
    B("head", "mask", -3, -7, -3.5, 6, 5, 5, key="mask")
    B("head", "hood", -3.5, -8.6, -3, 7, 2, 7, key="hoodtop")
    B("head", "hood", -4, -8, 1, 8, 8, 3, key="hoodback")
    for x, f in ((-4, False), (3, True)):
        B("head", "hood", x, -7.6, -2.8, 1, 7, 4, f, key="hoodside")
    P("hoodpeak", "head", (0, -7.6, 2.6), (-.35, 0, 0))
    B("hoodpeak", "hood", -2.5, -1, 0, 5, 4, 4, key="hoodpeak")
    P("snout", "head", (0, -4.6, -3.4), (.22, 0, 0))
    B("snout", "snout", -1.5, 0, -3.6, 3, 2, 4, key="snout")
    B("snout", "teeth", -1.5, 2, -3, 3, 1, 3, key="snoutteeth")
    P("jaw", "head", (0, -2, 0), (.1, 0, 0))
    B("jaw", "bone", -2, 0, -3.2, 4, 2, 4, key="jaw")
    for n, s in (("right", -1), ("left", 1)):
        P(f"{n}_horn", "head", (s * 2.4, -7, -1.4), (.75, s * 1.05, 0))
        L(f"{n}_horn", s, (-1, -1, 0, 2, 2, 5), mat="horn")
        for i, (w, d, a) in enumerate(((2, 5, -.8), (2, 4, -1.0), (1, 4, -.95), (1, 3, -.5))):
            par = f"{n}_horn" + (str(i) if i else "")
            P(f"{n}_horn{i + 1}", par, (0, 0, (4.7, 4.6, 3.7, 3.6)[i]), (a, s * .16, 0))
            L(f"{n}_horn{i + 1}", s, (-w / 2, -w / 2, 0, w, w, d), mat="horn")
    # arms: hanging sleeves, hands of hardly more than bone
    for n, s in (("right", -1), ("left", 1)):
        P(f"{n}_arm", None, (s * 5, 3, 0))
        L(f"{n}_arm", s, (-2.5, -1.5, -2, 4, 7, 4), mat="robe")
        B(f"{n}_arm", "skulllet", -2 - (.5 if s < 0 else -.5) , -4, -2, 4, 3, 4, s > 0, key="pauldron")
        P(f"{n}_forearm", f"{n}_arm", (s * .5, 5, 0), (-.3, 0, 0))
        L(f"{n}_forearm", s, (-2.5, 0, -2.5, 5, 5, 5), (-1, 5, -1, 2, 2, 2), mat=["sleeve", "bone"])
        P(f"{n}_sleeve", f"{n}_forearm", (0, 4.6, 2.5))
        L(f"{n}_sleeve", s, (-2.5, 0, 0, 5, 6, 0), mat="hem")
        for i, (z, r) in enumerate(((-1.2, -.25), (-.1, -.05), (1, .15))):
            P(f"{n}_finger{i}", f"{n}_forearm", (0, 6.8, z), (r, 0, s * -.1))
            L(f"{n}_finger{i}", s, (-.5, 0, -.5, 1, 3, 1), mat="claw")
    # the staff across the right hand: up when the arm is held out
    P("staff", "right_forearm", (0, 7.2, -.4))
    B("staff", "wood", -.5, -.5, -17, 1, 1, 30, key="shaft")
    B("staff", "horn", -1, -1, -8, 2, 2, 2, key="knot")
    P("staffskull", "staff", (0, 0, -17), (1.57, 0, 0))             # upright on the staff's end
    B("staffskull", "skulllet", -2, -4, -2, 4, 4, 4, key="staffskull")
    for x, f in ((-3, False), (2, True)):
        B("staffskull", "bone", x, -6, -.5, 1, 4, 1, f, key="prong")
    P("flame", "staffskull", (0, -3.8, 0))
    B("flame", "flame", -3, -8, 0, 6, 8, 0, key="flame")
    P("flame2", "flame", (0, 0, 0), (0, 1.57, 0))
    B("flame2", "flame", -3, -8, 0, 6, 8, 0, key="flame")
    P("palmflame", "left_forearm", (0, 8.6, -2.4), (1.4, 0, 0))     # and a little in the other palm when he casts
    B("palmflame", "flame", -2.5, -6, 0, 5, 6, 0, key="palmflame")
    for i in range(3):
        P(f"soul{i}", None, (9, 4, 0))
        B(f"soul{i}", "soul", -1.5, -1.5, -1.5, 3, 3, 3, key="soul")
        P(f"soultail{i}", f"soul{i}", (0, 0, 1.4), (1.2, 0, 0))
        B(f"soultail{i}", "soultail", -1.5, 0, 0, 3, 7, 0, key="soultail")
    return M, necro_paint


# ------------------------------------------------------------------------------------------------ Mara
SMOKE, SMOKE_EDGE, SKIN, SKIN_DARK = c("150f1e"), c("4a2a5e"), c("cfc3c8"), c("6f5a6c")
CRIMSON, CRIMSON_DIM = c("ff3048"), c("7a1028")


def mara_paint(m, q):
    last = q.fh - 1 - q.j
    if m in ("smoke", "smoke2", "smoke3"):                           # each lower piece thinner than the one above
        a = {"smoke": 250, "smoke2": 215, "smoke3": 150}[m]
        n = h(q.tx // 2, q.ty // 3, 31) * .6 + h(q.tx, q.ty, 32) * .4
        edge = side(q) and q.i in (0, q.fw - 1)
        col = lerp(SMOKE, SMOKE_EDGE, (.65 if edge else .1) + .3 * n)
        if m != "smoke" and side(q):
            a -= 110 * q.j / q.fh + 60 * (n > .7)
        return (*col, max(0, int(a))), False
    if m == "rib":                                                   # something like ribs in the smoke, lit from inside
        if q.face == "front" and q.j % 2 == 1 and 0 < q.i < q.fw - 1 and abs(q.i - (q.fw - 1) / 2) > .6:
            return CRIMSON_DIM, True
        return mara_paint("smoke", q)
    if m in ("wisp", "plume"):                                       # planes: torn, thinning to nothing
        u = q.j / q.fh if m == "wisp" else last / q.fh               # 0 at the root
        x = abs(q.i - (q.fw - 1) / 2) / (q.fw / 2)
        if x > 1.15 - u * .75 - .35 * h(q.i, q.j // 2, 33):
            return None, False
        return (*lerp(SMOKE, SMOKE_EDGE, .25 + .7 * x + .2 * u), int(235 * (1 - u) ** 1.1)), False
    if m == "face":                                                  # a mask of a face, white as a candle
        if q.face == "front":
            x = abs(q.i - (q.fw - 1) / 2)                            # .5, 1.5, 2.5 from the middle
            if q.j in (2, 3, 4) and 1 <= x < 3:
                if q.j == 3 and x < 2:
                    return CRIMSON, True
                return c("12060e"), False                            # sockets, running down the cheeks
            if q.j == 5 and 1 <= x < 2:
                return c("3a1020"), False
            if q.j == 6:
                return (CRIMSON_DIM, True) if x < 2 else (c("1a0810"), False)   # the smile is too wide
            if q.j == 5 and x > 2:
                return c("1a0810"), False
            return shade(lerp(SKIN, SKIN_DARK, .12 * q.j), grain(q, 35, .94, 1.05)), False
        if q.face in ("left", "right") and (q.i < 2 if q.face == "left" else q.i >= q.fw - 2):
            return shade(SKIN_DARK, grain(q, 36)), False
        return mara_paint("smoke", q)
    if m in ("hair", "lock"):
        if m == "lock":
            if last < int(6 * h(q.i, 4, 37)):
                return None, False
            a = int(255 - 140 * max(0, q.j / q.fh - .45) / .55)
        else:
            a = 255
        return (*shade(c("241a30"), (1.5, .8, 1.15, .65)[(q.i + (q.j // 5)) % 4] * grain(q, 38)), a), False
    if m == "arm":
        col = lerp(SMOKE, SMOKE_EDGE, .15 + .5 * h(q.tx, q.ty // 3, 39) + (.25 if q.i == 0 else 0))
        return col, False
    if m == "hand":
        return lerp(SMOKE_EDGE, SKIN_DARK, .55 + .3 * h(q.tx, q.ty, 40)), False
    if m == "claw":
        u = q.j / max(1, q.fh - 1)
        if side(q) and u > .5 or q.face == "bottom":
            return lerp(CRIMSON_DIM, CRIMSON, u), True
        return lerp(SKIN_DARK, CRIMSON_DIM, u), False
    raise KeyError(m)


def mara():
    M = Model("mara", SIZE, 1, None)
    P, B, L = M.part, M.box, M.limb
    P("body", None, (0, 0, 0), (.3, 0, 0))
    B("body", "rib", -3, 0, -2, 6, 7, 4, key="chest")
    B("body", "smoke", -1, -2, -1.5, 2, 3, 2, key="neck")
    P("waist", "body", (0, 6.6, 0), (-.2, 0, 0))
    B("waist", "smoke", -2, 0, -1.5, 4, 5, 3, key="waist")
    P("low1", "waist", (0, 4.6, 0), (-.05, 0, 0))
    B("low1", "smoke2", -3, 0, -2.5, 6, 6, 5, key="low1")
    P("low2", "low1", (0, 5.4, 0), (.1, 0, 0))
    B("low2", "smoke3", -2.5, 0, -2, 5, 6, 4, key="low2")
    for i in range(6):                                               # strips of it trailing round the hips
        a = i * math.tau / 6
        P(f"wisp{i}", "low1", (round(3.1 * math.sin(a), 2), .5, round(2.6 * math.cos(a), 2)), (.15 * math.cos(a), a, 0))
        B(f"wisp{i}", "wisp", -2, 0, 0, 4, 15, 0, key=f"wisp{i % 3}")
    for i, (x, rx, rz) in enumerate(((-2.2, -.7, -.45), (-.4, -.9, -.1), (1.2, -.75, .2), (2.6, -.6, .5))):   # and rising off the back
        P(f"plume{i}", "body", (x, 1.5, 1.9), (rx, 0, rz))
        B(f"plume{i}", "plume", -2, -11, 0, 4, 11, 0, key=f"plume{i % 2}")
    P("head", "body", (0, -1.2, -.8), (-.2, 0, .1))
    B("head", "face", -3, -7, -3, 6, 7, 5, key="face")
    B("head", "hair", -3.5, -8, -2.5, 7, 3, 6, key="cap")
    P("hair_back", "head", (0, -6, 3), (.1, 0, 0))
    B("hair_back", "hair", -3.5, 0, -1, 7, 6, 2, key="hairback")
    P("hair_back2", "hair_back", (0, 5.6, 0))
    B("hair_back2", "lock", -4, 0, 0, 8, 14, 0, key="hairback2")
    for n, s in (("right", -1), ("left", 1)):
        P(f"hair_{n}", "head", (s * 3.3, -7, -2.2), (0, 0, s * -.05))
        B(f"hair_{n}", "lock", 0, 0, -.8, 0, 15, 5, s > 0, key="hairside")
        P(f"hair_front_{n}", "head", (s * 2.9, -7.4, -3.2), (-.05, 0, s * -.03))
        L(f"hair_front_{n}", s, (-1.2, 0, 0, 2, 13, 0), mat="lock")
        P(f"{n}_arm", "body", (s * 3.4, 1.2, 0))
        L(f"{n}_arm", s, (-1, -1, -1, 2, 10, 2), mat="arm")
        P(f"{n}_forearm", f"{n}_arm", (0, 8.6, 0), (-.5, 0, 0))
        L(f"{n}_forearm", s, (-1, 0, -1, 2, 9, 2), (-1, 8.6, -1.5, 2, 2, 3), mat=["arm", "hand"])
        for i, (z, r) in enumerate(((-1.5, -.35), (-.5, -.12), (.5, .1), (1.5, .32))):
            P(f"{n}_claw{i}", f"{n}_forearm", (0, 10.4, z), (r, 0, s * .08))
            L(f"{n}_claw{i}", s, (-.5, 0, -.5, 1, 6, 1), mat="claw")
    return M, mara_paint


# ------------------------------------------------------------------------------------------------ Gast
SHROUD, SHROUD_DARK, ICE, ICE_DIM = c("b4d6de"), c("3f6c86"), c("a8f2ff"), c("2f86b4")


def gast_paint(m, q):
    last = q.fh - 1 - q.j
    if m in ("shroud", "shroud2", "shroud3", "shroud4", "strip", "hood"):
        n = h(q.tx, q.ty // 3, 51)
        col = lerp(SHROUD, SHROUD_DARK, .1 + .28 * n + ((.35, 0, .12)[q.i % 3] if side(q) else 0))
        a = {"shroud": 235, "hood": 240, "shroud2": 205, "shroud3": 160, "shroud4": 105, "strip": 215}[m]
        if m == "strip":
            if last < int(6 * h(q.i, 6, 52)) or h(q.i, q.j // 2, 53) > .93:
                return None, False
            a = int(a * (1 - q.j / q.fh) + 25)
        elif side(q) and m != "hood" and h(q.tx // 2, q.ty // 2, 54) > .9:
            return (*shade(SHROUD_DARK, .5), a), False               # holes in the cloth, and dark inside
        if m == "hood" and (q.face == "bottom" or q.key == "hoodfront" and q.face == "front" and q.j == q.fh - 1):
            return (*shade(SHROUD_DARK, .4), 255), False
        if q.key == "chest" and q.face == "front":                   # torn open over the ribs: dark in there, a cold light behind the bone
            x = abs(q.i - (q.fw - 1) / 2)
            if 1 <= q.j <= 6 and x < (2.6, 3.1, 3.1, 2.6, 2.1, 1.1)[q.j - 1]:
                if x < 1 or q.j % 2 == 1 and x < 3 - (q.j == 5):
                    return shade(c("c8dcdc"), grain(q, 62) * (1 if x < 1 else .85)), False
                return (shade(ICE_DIM, .75), True) if x < 2 and q.j in (2, 4) else (c("0e2634"), False)
        return (*col, a), False
    if m == "skull":
        if q.face == "front":
            x = abs(q.i - (q.fw - 1) / 2)
            if q.j == 2 and x >= 1:                                  # a slit of light in a great socket, and what runs from it
                return (c("d8fbff") if x < 2 else ICE), True
            if q.j == 3 and x >= 2:
                return ICE_DIM, True
            if q.j in (1, 3) and x >= 1 or q.j == 4 and x < 1:
                return c("081824"), False
        if q.face == "bottom":
            return c("081824"), False
        return shade(lerp(c("dcecea"), SHROUD_DARK, .15 * h(q.tx // 2, q.ty // 2, 55)), grain(q, 56, .9, 1.06) * (.55 if q.j == 0 or q.face == "top" else 1)), False   # the hood's shadow
    if m == "maw":                                                   # what the jaw hangs open on: light from down the throat
        x = abs(q.i - (q.fw - 1) / 2) / (q.fw / 2)
        if x > .6 or q.j == 0:
            return c("081824"), False
        return lerp(ICE_DIM, c("0c2c40"), .25 * q.j), True
    if m == "jaw":
        if q.face == "top":
            return c("081824"), False
        if side(q) and q.j == 0:
            return (c("e6f2ee") if q.i % 2 else c("27485c")), False
        return shade(c("c2d6d6"), grain(q, 57)), False
    if m == "arm":
        return (*shade(lerp(SHROUD, SHROUD_DARK, .25), (1.1 if q.i % 2 else .8) * grain(q, 58)), 235), False
    if m == "finger":
        u = q.j / max(1, q.fh - 1)
        return lerp(ICE_DIM, ICE, u), True
    if m == "iron":
        return shade(lerp(c("55585e"), c("7a4a30"), .6 if h(q.tx // 2, q.ty // 2, 59) > .6 else .1), grain(q, 60, .75, 1.2)), False
    if m == "link":                                                  # planes: the chain, link by link
        j = q.j % 4
        on = q.i == 1 if j == 3 else q.i != 1 or j == 0 or j == 2
        return (shade(c("6a6c72"), grain(q, 61, .7, 1.2)) if on else None), False
    raise KeyError(m)


def gast():
    M = Model("gast", SIZE, 1, None)
    P, B, L = M.part, M.box, M.limb
    P("body", None, (0, 4, 0), (.25, 0, 0))
    B("body", "shroud", -3.5, 0, -2.5, 7, 7, 5, key="chest")
    B("body", "shroud", -4.5, -.8, -3, 9, 2, 6, key="shoulders")
    for i, (w, hh, d, m) in enumerate(((7, 5, 5, "shroud2"), (5, 5, 4, "shroud3"), (3, 6, 2, "shroud4"))):
        P(f"tail{i}", "body" if i == 0 else f"tail{i - 1}", (0, 6.6 if i == 0 else 4.6, 0), (.12, 0, 0))
        B(f"tail{i}", m, -w / 2, 0, -d / 2, w, hh, d, key=f"tail{i}")
    for i, (x, z, ry, par) in enumerate(((-2.5, -2.6, 0, "body"), (2.2, -2.6, 0, "body"), (-3.6, 0, 1.57, "tail0"), (3.6, 0, 1.57, "tail0"), (0, 2.8, 0, "tail0"), (-1, -2.6, 0, "tail0"))):
        P(f"strip{i}", par, (x, 5.5 if par == "body" else 1, z), (.06, ry, 0))
        B(f"strip{i}", "strip", -2, 0, 0, 4, 12, 0, key=f"strip{i % 3}")
    P("veil", "body", (0, -.6, 3), (.16, 0, 0))                      # the shroud's end streaming behind
    B("veil", "strip", -5, 0, 0, 10, 20, 0, key="veil")
    P("head", "body", (0, -.6, -1), (-.15, 0, 0))
    B("head", "skull", -3, -7, -3.5, 6, 5, 6, key="skull")
    B("head", "hood", -3.5, -8, -2.8, 7, 2, 6, key="hoodfront")
    B("head", "hood", -4, -7.5, -.5, 8, 8, 4, key="hoodback")
    for x, f in ((-4, False), (3, True)):
        B("head", "hood", x, -7, -1.6, 1, 7, 2, f, key="hoodside")      # the skull looks out, also from the side
    P("hoodtail", "head", (0, -7, 3.2), (.5, 0, 0))
    B("hoodtail", "strip", -3, 0, 0, 6, 10, 0, key="hoodtail")
    P("maw", "head", (0, -2.2, -1.2))
    B("maw", "maw", -2, 0, 0, 4, 4, 0, key="maw")
    P("jaw", "head", (0, -2, .6), (.35, 0, 0))
    B("jaw", "jaw", -2.5, 0, -4, 5, 2, 4, key="jaw")
    for n, s in (("right", -1), ("left", 1)):
        P(f"{n}_arm", "body", (s * 4.4, .6, 0), (-1.0, 0, 0))
        L(f"{n}_arm", s, (-1.5, -1, -1.5, 3, 7, 3), mat="arm")
        P(f"{n}_drape", f"{n}_arm", (s * .2, 2, 1.4), (.6, 0, 0))
        L(f"{n}_drape", s, (-2, 0, 0, 4, 11, 0), mat="strip")
        P(f"{n}_forearm", f"{n}_arm", (0, 5.6, 0), (-.3, 0, 0))
        L(f"{n}_forearm", s, (-1, 0, -1, 2, 7, 2), (-1, 6.8, -1.5, 2, 2, 3), mat="arm")
        B(f"{n}_forearm", "iron", -1.5, 4, -1.5, 3, 2, 3, s > 0, key="shackle")
        for i, (z, r) in enumerate(((-1.2, -.25), (0, 0), (1.2, .25))):
            P(f"{n}_finger{i}", f"{n}_forearm", (0, 8.6, z), (r, 0, s * .06))
            L(f"{n}_finger{i}", s, (-.5, 0, -.5, 1, 4, 1), mat="finger")
        P(f"{n}_chain", f"{n}_forearm", (0, 5.4, 1.4), (1.3, 0, 0))
        B(f"{n}_chain", "link", -1.5, 0, 0, 3, 8 if s < 0 else 5, 0, key=f"chain{n}")
    return M, gast_paint


# ------------------------------------------------------------------------------------------------ eggs, loot, lang
def egg(van, ramps):
    """Vanilla's egg with its picture, recoloured: dark to light through {@code ramps}."""
    jar = zipfile.ZipFile(sorted(glob.glob(str(ROOT / "build/moddev/artifacts/minecraft-patched-*-merged.jar")))[-1])
    im = Image.open(io.BytesIO(jar.read(f"assets/minecraft/textures/item/{van}_spawn_egg.png"))).convert("RGBA")
    px = [p for p in im.get_flattened_data()] if hasattr(im, "get_flattened_data") else list(im.getdata())
    lum = [sum(p[:3]) for p in px if p[3]]
    lo, hi = min(lum), max(lum)
    cols = [c(r) for r in ramps]
    out = []
    for p in px:
        t = (sum(p[:3]) - lo) / max(1, hi - lo) * (len(cols) - 1)
        i = min(len(cols) - 2, int(t))
        out.append((*lerp(cols[i], cols[i + 1], t - i), 255) if p[3] else (0, 0, 0, 0))
    im.putdata(out)
    return im


EGGS = {"necromancer": ("evoker", ["150d24", "3a2758", "6a4a96", "8fd070", "d8ffb8"]),
        "runic_draugr": ("zombie", ["1a1c26", "3c4456", "6a7488", "9a6ae0", "e2c8ff"]),
        "mara": ("enderman", ["08060c", "1e1428", "4a2a5e", "b02040", "ffd0d4"]),
        "gast": ("vex", ["1c3a50", "3f6c86", "84b4c4", "b8e6ee", "f4ffff"])}


def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def data():
    for n, (van, ramps) in EGGS.items():
        egg(van, ramps).save(A / f"textures/item/{n}_spawn_egg.png")
        write(A / f"models/item/{n}_spawn_egg.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"mechanical:item/{n}_spawn_egg"}})
        write(A / f"items/{n}_spawn_egg.json", {"model": {"type": "minecraft:model", "model": f"mechanical:item/{n}_spawn_egg"}})
    for n, (lo, hi) in {"necromancer": (2, 4), "mara": (1, 2), "gast": (1, 2)}.items():      # no body is left of these; runes: magic.RuneDrops
        write(D / f"loot_table/entities/{n}.json", {"type": "minecraft:entity", "pools": [{"rolls": 1, "entries": [{
            "type": "minecraft:item", "name": "mechanical:arcane_dust",
            "modifier": [{"type": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": lo, "max": hi}}]}]}],
            "random_sequence": f"mechanical:entities/{n}"})
    path = A / "lang/en_us.json"
    text = path.read_text(encoding="utf-8")
    lang = json.loads(text)
    new = {}
    for n in EGGS:
        name = n.replace("_", " ").title()
        new[f"entity.mechanical.{n}"] = name
        new[f"item.mechanical.{n}_spawn_egg"] = name + " Spawn Egg"
    new["message.mechanical.mara.sleep"] = "Something was sitting on your chest."
    add = {k: v for k, v in new.items() if lang.get(k) != v}
    if add:                                                          # appended as text: the file's own escapes stay as they are
        body = text.rstrip().removesuffix("}").rstrip()
        path.write_text(body + "".join(f",\n  {json.dumps(k)}: {json.dumps(v)}" for k, v in add.items()) + "\n}\n", encoding="utf-8")


def main():
    methods, shown = [], []
    for build in (necromancer, mara, gast):
        M, paintit = build()

        def skin(m, q, p=paintit):
            col, shines = p(m, q)
            return col if col is None else shade(col, .35) if shines else lit(col, q)
        M.colour = skin
        uv = pack(M.parts, *SIZE)
        img = paint(M.parts, uv, SIZE)
        M.colour = lambda m, q, p=paintit: (lambda r: r[0] if r[1] else None)(p(m, q))
        glow = paint(M.parts, uv, SIZE)
        img.save(TEX / f"{M.name}.png")
        glow.save(TEX / f"{M.name}_glow.png")
        methods.append(java_method(M.name, M.parts, uv, SIZE))
        shown.append((M, uv, Image.alpha_composite(img, glow), glow))
    write_java(ROOT / "src/main/java/com/mechanical/client/hostile/NightMagicGeometry.java", "com.mechanical.client.hostile", "NightMagicGeometry",
               "scripts/gen_night_magic.py", methods)
    data()
    if "--preview" in sys.argv:
        from model_preview import preview
        out = sys.argv[sys.argv.index("--preview") + 1]
        poses = {"necromancer": {"right_arm": ((0, 0, 0), (-.9, 0, .15)), "left_arm": ((0, 0, 0), (-.5, 0, -.2))},
                 "mara": {"right_arm": ((0, 0, 0), (-.8, 0, .2)), "left_arm": ((0, 0, 0), (-.4, 0, -.2))}, "gast": {}}
        rows = [preview(M.parts, uv, SIZE, s, g, out, poses[M.name], title=M.name, cell=(400, 500)) for M, uv, s, g in shown]
        sheet = Image.new("RGB", (max(r.width for r in rows), sum(r.height for r in rows)))
        y = 0
        for r in rows:
            sheet.paste(r, (0, y))
            y += r.height
        sheet.save(out)
    print("night magic ok")


if __name__ == "__main__":
    main()
