"""The Capital's common folk (docs/capital-plan.md, "Common folk"): men, women, boys and girls, 36 skins each.

One model layer holds four body sets (m_, w_, b_, g_ parts; the client shows the one of the entity's group), each painted in its
own UV layout of a shared 128x64 texture (the PNGs are K times that). A skin is chosen by the entity's synced variant:
group (2 bits) | skin 0..35 (6 bits) | build 0..7 | idle pose 0..7 | gait 0..3. Skin = tier * 12 + n: tier 0 poor, 1 common,
2 well-off; n 0..7 plain, 8..9 weathered (harbour: tanned, wool caps, oilskin, knit), 10..11 elders for the men and women
(grey or white hair, wrinkles, stooped by the model), plain for the children.

Writes: the skins (textures/entity/capital/commoner/<group>_<n>.png), the egg, client/capital/CapitalCommonerGeometry.java
(the boxes of the four sets), capital/CapitalCommonerLook.java (tables both sides share: builds, elders, idle poses).
--preview <dir>: crowd montage, sheets per group, close-ups of faces, idle/walk strips.
Run: python scripts/gen_capital_commoners.py   (add --preview <dir>)
"""
import colorsys
import copy
import math
import random
import sys
from pathlib import Path

from PIL import Image, ImageDraw

sys.path.insert(0, str(Path(__file__).resolve().parent))
from box_paint import Model, h, java_method, lerp, pack, paint, shade, write_java  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
A = ROOT / "src/main/resources/assets/mechanical"
JAVA = ROOT / "src/main/java/com/mechanical/client/capital"
JAVA_SERVER = ROOT / "src/main/java/com/mechanical/capital"
K = 2
SIZE = (128, 128)
GROUPS = ["man", "woman", "boy", "girl"]
PREFIX = ["m_", "w_", "b_", "g_"]
PER_TIER, TIERS = 12, 3

# ------------------------------------------------------------------------------------------------ builds and poses
# (height scale, width scale): the adult scale 0.94..1.06 of the brief; children vary a little more
BUILDS = [(1.00, 1.00), (0.96, 0.94), (1.05, 1.04), (1.02, 0.92), (0.94, 1.08), (1.06, 1.00), (0.98, 1.10), (1.03, 0.97)]
BASE_H = [1.0, 0.955, 1.0, 1.0]  # a woman is a little shorter than a man; the children's boxes are already short (21 of 32 units)

# idle poses: right arm xyz, left arm xyz (radians). A positive zRot swings the right arm out, the left arm in.
ADULT_POSES = [
    ("sides", (0.03, 0.0, 0.07), (0.03, 0.0, -0.07)),
    ("crossed", (-1.05, -0.62, 0.0), (-1.20, 0.62, 0.0)),
    ("behind", (0.50, 0.0, -0.22), (0.50, 0.0, 0.22)),
    ("hips", (0.12, 0.0, 0.62), (0.12, 0.0, -0.62)),
    ("scratch", (-2.55, 0.35, 0.25), (0.03, 0.0, -0.07)),
    ("chin", (-1.60, -0.95, 0.0), (-0.95, 0.80, 0.0)),
    ("clasped", (-0.80, -0.50, 0.0), (-0.80, 0.50, 0.0)),
    ("hip_one", (0.03, 0.0, 0.07), (0.12, 0.0, -0.62)),
]
CHILD_POSES = [
    ("behind", (0.50, 0.0, -0.22), (0.50, 0.0, 0.22)),
    ("sway", (0.10, 0.0, 0.18), (0.10, 0.0, -0.18)),
    ("hug", (-1.05, -0.62, 0.0), (-1.20, 0.62, 0.0)),
    ("hips", (0.12, 0.0, 0.62), (0.12, 0.0, -0.62)),
    ("scratch", (-2.55, 0.35, 0.25), (0.03, 0.0, -0.07)),
    ("clasped", (-0.80, -0.50, 0.0), (-0.80, 0.50, 0.0)),
    ("up", (-0.30, 0.0, 0.50), (-0.30, 0.0, -0.50)),
    ("sides", (0.03, 0.0, 0.07), (0.03, 0.0, -0.07)),
]


# ------------------------------------------------------------------------------------------------ colour tables
def C(*v):
    return tuple(v)


SKIN_TONES = [C(238, 198, 172), C(228, 182, 148), C(214, 166, 126), C(190, 136, 98), C(150, 100, 70), C(112, 72, 50), C(220, 156, 126), C(200, 144, 108)]
HAIRS = {"black": C(30, 25, 26), "dkbrown": C(54, 38, 28), "brown": C(88, 60, 40), "chestnut": C(114, 72, 40), "auburn": C(128, 58, 32),
         "ginger": C(168, 90, 38), "dkblonde": C(158, 122, 68), "blonde": C(204, 170, 100), "pale": C(224, 200, 140), "grey": C(150, 150, 156),
         "white": C(214, 214, 220), "slate": C(98, 98, 106)}
EYES = [C(70, 48, 30), C(54, 36, 24), C(60, 96, 140), C(84, 120, 92), C(110, 110, 120), C(120, 84, 44), C(40, 40, 46)]
# cloth: undyed and earthy, the dyed ones rare
CLOTH0 = [C(122, 108, 86), C(104, 94, 80), C(132, 118, 94), C(96, 88, 72), C(112, 90, 70), C(140, 130, 110), C(88, 84, 78), C(104, 106, 82), C(124, 90, 70)]
CLOTH1 = [C(172, 154, 118), C(140, 106, 72), C(106, 126, 76), C(158, 82, 56), C(184, 140, 64), C(120, 98, 78), C(92, 112, 140), C(70, 100, 88),
          C(88, 106, 70), C(146, 60, 50), C(122, 78, 100), C(98, 78, 62), C(170, 112, 60), C(76, 90, 120)]
CLOTH2 = [C(112, 34, 50), C(38, 84, 58), C(36, 58, 112), C(86, 46, 86), C(88, 54, 38), C(42, 92, 94), C(48, 48, 58), C(224, 212, 186), C(172, 126, 42),
          C(120, 60, 40), C(70, 70, 100)]
LEATHER = [C(52, 34, 22), C(76, 50, 32), C(98, 66, 40), C(120, 84, 52)]
GOLD = C(206, 160, 56)
BLUE = C(44, 66, 146)
LINEN = C(226, 218, 196)
OILSKIN = [C(176, 140, 56), C(150, 120, 60), C(96, 110, 120)]


def mul(c, f):
    return shade(c, f)


def mix(a, b, t):
    return lerp(a, b, t)


def clamp(v, a, b):
    return max(a, min(b, v))


# ------------------------------------------------------------------------------------------------ the specs
HAIR_STYLES = {
    # fr: fringe length (units down from the top), sd: side, sb: sideburn, bk: back, long: units of hair hanging behind (hair_back box)
    "crop": dict(fr=1.5, sd=2.5, sb=3.0, bk=3.5, fringe="straight"),
    "side": dict(fr=2.0, sd=3.0, sb=3.5, bk=4.5, fringe="swept"),
    "shaggy": dict(fr=2.5, sd=4.5, sb=5.5, bk=6.0, fringe="ragged"),
    "bowl": dict(fr=2.5, sd=3.5, sb=3.5, bk=4.0, fringe="straight"),
    "long": dict(fr=2.0, sd=6.5, sb=6.5, bk=8.0, fringe="parted", long=9),
    "bald": dict(fr=0.5, sd=3.0, sb=3.0, bk=4.0, fringe="straight", bald=0.62),
    "tuft": dict(fr=2.0, sd=2.0, sb=2.5, bk=3.0, fringe="ragged"),
    "bun": dict(fr=2.0, sd=4.5, sb=5.0, bk=5.5, fringe="parted", bun=True),
    "loose": dict(fr=2.0, sd=6.5, sb=7.0, bk=8.5, fringe="parted", long=11),
    "braid": dict(fr=2.0, sd=4.5, sb=5.0, bk=6.0, fringe="parted", braid=True),
    "bob": dict(fr=2.0, sd=6.0, sb=6.0, bk=7.0, fringe="straight", long=4),
    "pigtails": dict(fr=2.0, sd=4.0, sb=4.5, bk=5.0, fringe="parted", pig=True),
    "plait2": dict(fr=2.0, sd=4.0, sb=4.5, bk=5.5, fringe="parted", braid=True),
    "cloth": dict(fr=1.5, sd=3.0, sb=3.0, bk=4.0, fringe="straight"),  # a kerchief or cap covers most
}
BEARDS = ["none", "stubble", "full", "goatee", "stache", "mutton", "stache_big", "long"]
HATS_M = ["flatcap", "woolcap", "felt", "straw", "beret", "sou"]


def pick(rng, items, weights=None):
    return rng.choices(items, weights=weights, k=1)[0]


def make_spec(group, skin):
    tier, n = divmod(skin, PER_TIER)
    rng = random.Random(group * 7919 + skin * 104729 + 17)
    kid, female = group >= 2, group in (1, 3)
    elder = (not kid) and n >= 10
    weath = n in (8, 9)
    S = dict(group=group, skin_i=skin, tier=tier, n=n, kid=kid, female=female, elder=elder, weath=weath, salt=group * 977 + skin * 31 + 5)
    tone = SKIN_TONES[(n * 3 + tier * 2 + group * 5 + rng.randrange(3)) % len(SKIN_TONES)]
    if weath:
        tone = mix(tone, C(196, 120, 84), 0.35)
    if tier == 2:
        tone = mix(tone, C(240, 214, 196), 0.18)
    if elder:
        tone = mix(tone, C(200, 176, 160), 0.15)
    S["skin"] = tone
    S["blush"] = mix(tone, C(214, 96, 90), 0.38 if female or kid else 0.22)
    S["lips"] = mix(tone, C(176, 70, 72), 0.55 if female else 0.25)
    S["eye"] = rng.choice(EYES)
    # hair
    if kid:
        styles = ["crop", "shaggy", "bowl", "tuft", "side"] if group == 2 else ["pigtails", "braid", "loose", "bob", "bun", "plait2"]
    elif female:
        styles = ["bun", "loose", "braid", "bob", "bun", "braid", "plait2"]
    else:
        styles = ["crop", "side", "shaggy", "bowl", "long", "crop", "side", "shaggy"]
    style = styles[(n + tier * 3 + rng.randrange(len(styles))) % len(styles)]
    if elder and not female and rng.random() < 0.5:
        style = "bald"
    hair_names = list(HAIRS)
    wts = {"black": 3, "dkbrown": 5, "brown": 5, "chestnut": 4, "auburn": 2, "ginger": 2, "dkblonde": 4, "blonde": 3, "pale": 2, "grey": 0, "white": 0, "slate": 0}
    if group >= 2:
        wts.update(blonde=5, pale=3, ginger=3)
    hn = pick(rng, hair_names, [wts[k] for k in hair_names])
    grey = rng.choice([0, 0, 0.12, 0.2]) if not kid else 0
    if elder:
        hn, grey = rng.choice([("grey", 0.4), ("white", 0.1), ("slate", 0.5), ("white", 0.25)]), 0
        hn, grey = hn[0], hn[1]
    S.update(hair=HAIRS[hn], hair_name=hn, hair2=HAIRS["grey"] if hn not in ("white",) else HAIRS["white"], grey=grey, style=style, hp=dict(HAIR_STYLES[style]))
    S["part"] = rng.choice([-1.5, -0.5, 0, 0.5, 1.5]) if S["hp"]["fringe"] in ("parted", "swept") else 0
    S["hair_lift"] = rng.uniform(-0.05, 0.05)
    # face
    S["brow"] = rng.choice([1, 1, 2]) if not female else rng.choice([1, 1, 1, 2])
    if kid:
        S["brow"] = 1
    S["eyes"] = rng.choice(["std", "std", "wide", "narrow", "std"]) if not kid else rng.choice(["big", "big", "std"])
    S["nose"] = rng.choice(["std", "long", "wide", "narrow", "std"]) if not kid else rng.choice(["button", "button", "small"])
    if kid:
        S["expr"] = pick(rng, ["grin", "smile", "smirk", "curious", "pleasant"], [4, 3, 2, 1, 1])
    elif elder:
        S["expr"] = pick(rng, ["stern", "pleasant", "smile", "grin", "neutral"], [2, 3, 3, 1, 1])
    else:
        S["expr"] = pick(rng, ["smile", "pleasant", "grin", "smirk", "curious", "neutral", "stern"], [4, 4, 1, 2, 1, 2, 1] if tier else [3, 4, 1, 2, 1, 3, 1])
    S["mouth"] = "x"
    S["wrinkles"] = 3 if elder else (rng.choice([0, 0, 1]) if not kid and tier == 0 else 0)
    S["freckles"] = (rng.random() < (0.45 if kid else 0.12)) and hn in ("ginger", "auburn", "dkblonde", "blonde", "pale", "chestnut", "brown")
    S["mole"] = rng.choice([None, None, None, None, (11, 11), (4, 12), (13, 9)])
    S["scar"] = (not kid) and (not female) and rng.random() < 0.07
    # beard
    beard = "none"
    if not female and not kid:
        pools = [["none", "stubble", "stubble", "stache", "full", "mutton", "none"], ["none", "stache", "goatee", "full", "none", "stubble", "stache_big"],
                 ["none", "goatee", "stache_big", "stache", "full", "none"]][tier]
        beard = pools[(n + rng.randrange(len(pools))) % len(pools)]
        if beard == "full" and n % 2:
            beard = "long"
        if elder:
            beard = rng.choice(["long", "stache_big", "goatee", "full", "long"])
    S["beard"] = beard
    # hats: (name, colour, second colour)
    hat = None
    wcl = lambda: (rng.choice(CLOTH0 + CLOTH1[:4]) if tier < 2 else rng.choice(CLOTH2))
    if weath:
        hat = rng.choice(["woolcap", "sou", "woolcap", "kerchief" if female else "flatcap"]) if (not female or rng.random() < 0.7) else None
        if female:
            hat = rng.choice(["kerchief", "bonnet", None])
        if kid:
            hat = rng.choice(["woolcap", None, "kerchief" if female else "flatcap"])
    elif female and not kid:
        hat = [["kerchief", None, "kerchief", "bonnet", None, "kerchief"], [None, "bonnet", "kerchief", None, "bonnet", None], [None, "circlet", "veil", None, "circlet", None]][tier][(n + rng.randrange(3)) % 6]
    elif female and kid:
        hat = [None, "bonnet", None, "kerchief", None, None, None][rng.randrange(7)]
    elif kid:
        hat = [None, "flatcap", None, "woolcap", None, None][rng.randrange(6)]
    else:
        hat = [[None, "woolcap", "flatcap", None, "straw", None], [None, "flatcap", "felt", "straw", None, "woolcap"], ["felt", "beret", None, "flatcap", "beret", None]][tier][(n + rng.randrange(3)) % 6]
    if elder and not female:
        hat = rng.choice([None, "flatcap", "woolcap", "felt"])
    if style == "bun" and hat in ("kerchief", "bonnet"):
        pass
    S["hat"] = hat
    pal = [CLOTH0, CLOTH1, CLOTH2][tier]
    S["hatcol"] = rng.choice(pal) if hat not in ("bonnet", "veil") else (LINEN if tier < 2 else C(236, 230, 214))
    if hat == "straw":
        S["hatcol"] = C(200, 168, 96)
    if hat == "sou":
        S["hatcol"] = rng.choice(OILSKIN)
    if hat == "kerchief" and weath is False and tier == 1 and rng.random() < 0.3:
        S["hatcol"] = rng.choice([C(150, 54, 44), C(60, 80, 130), C(176, 140, 74)])
    # clothes
    shirt = mix(rng.choice([LINEN, C(206, 196, 170), C(180, 170, 148), C(214, 208, 188)]), C(150, 140, 120), [0.45, 0.1, 0.0][tier])
    S["shirt"] = shirt
    S["tunic"] = rng.choice(pal)
    S["trousers"] = rng.choice([c for c in (CLOTH0[:5] + CLOTH1[:5] if tier < 2 else CLOTH2[4:7] + CLOTH0[:3]) if c != S["tunic"]])
    S["over"] = rng.choice(pal) if tier > 0 or rng.random() < 0.25 else None
    S["trim"] = GOLD if tier == 2 and rng.random() < 0.75 else (BLUE if rng.random() < (0.35 if tier == 2 else 0.05) else None)
    if S["over"] is not None and S["over"] == S["tunic"]:
        S["over"] = mul(S["tunic"], 0.78)
    if female or group == 3:
        garment = ["dress", "dress", "bodice", "dress", "bodice", "dress"][(n + tier) % 6]
        if tier == 2:
            garment = ["gown", "gown", "gown_bodice", "gown"][n % 4]
    else:
        garment = (["tunic", "smock", "tunic", "vest", "tunic", "smock"] if tier == 0 else ["tunic", "vest", "jerkin", "tunic", "vest", "tunic"] if tier == 1
                   else ["coat", "vest_fine", "coat", "doublet", "coat", "vest_fine"])[(n + rng.randrange(2)) % 6]
        if weath:
            garment = rng.choice(["jersey", "oilskin", "jersey", "tunic"])
    S["garment"] = garment
    S["jersey_stripe"] = rng.choice([C(228, 220, 200), C(150, 60, 50), C(80, 90, 110)])
    S["belt"] = rng.choice(LEATHER) if rng.random() < (0.8 if not female else 0.5) else None
    if garment in ("coat", "doublet", "gown", "gown_bodice"):
        S["belt"] = rng.choice(LEATHER[:2]) if rng.random() < 0.6 else None
    if garment in ("jersey",):
        S["belt"] = rng.choice(LEATHER[:2])
    S["sash"] = (not female) and tier == 1 and rng.random() < 0.1
    S["pouch"] = rng.choice(LEATHER) if (rng.random() < [0.2, 0.35, 0.3][tier]) and not kid else None
    S["collar"] = None
    cs = {0: [None, None, "shawl", None, "scarf"], 1: [None, "scarf", None, "shawl", None], 2: ["fur", "ruff", "fur", None, "ruff"]}[tier]
    c = cs[(n + rng.randrange(3)) % len(cs)]
    if (c == "shawl" and not female) or (c == "scarf" and tier == 2):
        c = None
    if weath and rng.random() < 0.5:
        c = "scarf"
    S["collar"] = c
    S["collar_col"] = rng.choice([C(190, 180, 160), C(120, 90, 64), C(150, 150, 156), C(120, 40, 40)]) if c in ("shawl", "scarf") else (C(168, 150, 130) if c == "fur" else C(232, 226, 210))
    if c == "fur":
        S["collar_col"] = rng.choice([C(170, 160, 150), C(220, 214, 206), C(110, 78, 52)])
    S["patches"] = rng.sample(range(8), [4, 2, 0][tier] if not elder else [4, 3, 1][tier]) if tier < 2 else []
    S["stain"] = [0.8, 0.35, 0.0][tier] * (1.2 if group == 2 else 1.0)
    S["tatter"] = tier == 0
    S["sleeve_long"] = rng.choice([True, True, False]) if not weath else rng.choice([True, False])
    S["rolled"] = rng.choice([True, False, False]) and tier < 2
    shoes = rng.choice(["boots", "shoes", "boots", "wrap"])
    if tier == 0:
        shoes = rng.choice(["boots", "wrap", "bare", "shoes", "bare"] if kid else ["boots", "wrap", "shoes", "bare", "boots"])
    elif tier == 2:
        shoes = rng.choice(["boots", "shoes"])
    if kid and tier == 1:
        shoes = rng.choice(["shoes", "bare", "boots"])
    S["shoes"] = shoes
    S["shoe_col"] = rng.choice(LEATHER)
    S["hose"] = rng.choice(pal) if tier == 2 and not female else None
    S["stockings"] = (rng.choice([LINEN, C(160, 150, 130), C(90, 76, 66), C(120, 60, 56)]) if female and tier > 0 else None)
    S["jewel"] = None
    if tier == 2:
        S["jewel"] = rng.choice(["chain", "brooch", "pendant", "chain"]) if not kid else rng.choice([None, "ribbon"])
    elif tier == 1 and rng.random() < 0.12:
        S["jewel"] = "bead" if female else None
    S["earring"] = female and tier > 0 and rng.random() < 0.4 and not kid
    S["ribbon"] = (rng.choice([BLUE, C(170, 56, 52), GOLD]) if female and (kid or tier > 0) and rng.random() < 0.4 else None)
    S["apron_free"] = True
    S["dirt"] = [0.9, 0.35, 0.05][tier]
    if kid:
        S["dirt"] = [1.3, 0.6, 0.12][tier]
    return S


# ------------------------------------------------------------------------------------------------ geometry
def build(group, S):
    """The boxes of one set, unprefixed names. (The geometry is the same for every skin of a group.)"""
    m = Model(GROUPS[group], SIZE, K, make_colour(S, group))
    kid, girl = group >= 2, group in (1, 3)
    if group == 0:
        m.part("body", None, (0, 12, 0))
        m.box("body", "torso", -4, -12, -2, 8, 12, 4)
        m.box("body", "coat", -4.5, -12.5, -2.5, 9, 13, 5)
        m.part("tail", "body", (0, 0, 0))
        m.box("tail", "tail", -4.5, 0, -2.5, 9, 5, 5)
        m.part("collar", "body", (0, -12, 0))
        m.box("collar", "collar", -5, -1, -3, 10, 3, 6)
        m.part("pouch", "body", (0, 0, 0))
        m.box("pouch", "pouch", 2, -3.5, -3.5, 3, 3, 1.5)
        arm = (-1.5, -2, -2, 4, 12, 4)
        arm = (-3, -2, -2, 4, 12, 4)
        pivots = ((-5, -10, 0), 12)
        legs = ((-2, 12, 0), (-2, 0, -2, 4, 12, 4), (-2, 10, -3.5, 4, 2, 1.5))
        neck = -12
    elif group == 1:
        m.part("body", None, (0, 12, 0))
        m.box("body", "torso", -3.5, -12, -2, 7, 12, 4)
        m.box("body", "coat", -4, -12.5, -2.5, 8, 11, 5)
        m.part("skirt", "body", (0, 0, 0))
        m.box("skirt", "skirt1", -4.5, -1, -2.5, 9, 6, 5)
        m.part("hem", "skirt", (0, 5, 0))
        m.box("hem", "skirt2", -5.5, 0, -3, 11, 6, 6)
        m.part("collar", "body", (0, -12, 0))
        m.box("collar", "collar", -4.5, -1, -3, 9, 3, 6)
        m.part("pouch", "body", (0, 0, 0))
        m.box("pouch", "pouch", 2, -3.5, -3.5, 3, 3, 1.5)
        arm = (-1.5, -2, -2, 3, 12, 4)
        pivots = ((-5, -10, 0), 12)
        legs = ((-2, 12, 0), (-2, 0, -2, 4, 12, 4), (-2, 10, -3.5, 4, 2, 1.5))
        neck = -12
    elif group == 2:
        m.part("body", None, (0, 18, 0))
        m.box("body", "torso", -3, -7, -1.5, 6, 7, 3)
        m.box("body", "coat", -3.5, -7.5, -2, 7, 8, 4)
        m.part("tail", "body", (0, 0, 0))
        m.box("tail", "tail", -3.5, 0, -2, 7, 3, 4)
        m.part("collar", "body", (0, -7, 0))
        m.box("collar", "collar", -4, -1, -2.5, 8, 2.5, 5)
        m.part("pouch", "body", (0, 0, 0))
        m.box("pouch", "pouch", 1.5, -2.5, -2.5, 2.5, 2.5, 1)
        arm = (-1.5, -1, -1.5, 3, 7, 3)
        pivots = ((-4.5, -6, 0), 7)
        legs = ((-1.5, 18, 0), (-1.5, 0, -1.5, 3, 6, 3), (-1.5, 4.5, -3, 3, 1.5, 1.5))
        neck = -7
    else:
        m.part("body", None, (0, 18, 0))
        m.box("body", "torso", -3, -7, -1.5, 6, 7, 3)
        m.box("body", "coat", -3.5, -7.5, -2, 7, 8, 4)
        m.part("skirt", "body", (0, 0, 0))
        m.box("skirt", "skirt1", -3.5, -1, -2, 7, 3, 4)
        m.part("hem", "skirt", (0, 2, 0))
        m.box("hem", "skirt2", -4.5, 0, -2.5, 9, 3, 5)
        m.part("collar", "body", (0, -7, 0))
        m.box("collar", "collar", -4, -1, -2.5, 8, 2.5, 5)
        m.part("pouch", "body", (0, 0, 0))
        m.box("pouch", "pouch", 1.5, -2.5, -2.5, 2.5, 2.5, 1)
        arm = (-1.5, -1, -1.5, 3, 7, 3)
        pivots = ((-4.5, -6, 0), 7)
        legs = ((-1.5, 18, 0), (-1.5, 0, -1.5, 3, 6, 3), (-1.5, 4.5, -3, 3, 1.5, 1.5))
        neck = -7
    # head set
    m.part("head", "body", (0, neck, 0))
    m.box("head", "head", -4, -8, -4, 8, 8, 8)
    m.box("head", "hair", -4.5, -8.5, -4.5, 9, 9, 9)
    m.box("head", "crown", -4.75, -9.5, -4.75, 9.5, 3.5, 9.5)
    m.box("head", "brim", -6, -6.5, -6, 12, 0.5, 12)
    m.box("head", "dome", -4, -10.5, -3, 8, 1, 6)          # steps a hat's top in, so it is not a cube
    m.box("head", "volume", -3.5, -9.5, -3.5, 7, 1, 7)   # the same for a bare head of hair
    for x0 in (-5.0, 3.5):
        m.box("head", "lock", x0, -3, -3, 1.5, 6.5, 2)       # long hair falling before the shoulders
    m.box("head", "beard1", -3, -1.25, -4.9, 6, 3, 1)
    m.box("head", "beard2", -2, 1.75, -4.75, 4, 2.5, 1)
    m.part("bun", "head", (0, 0, 0))
    m.box("bun", "bun", -2, -11, 1, 4, 3, 3)
    m.part("hair_back", "body", (0, neck, 0))
    m.box("hair_back", "hairback", -4.5, 0.5, 2, 9, 4.5, 3)  # three tapering layers: from the side not one slab
    m.box("hair_back", "hairback", -4, 5, 2, 8, 3.5, 2)
    m.box("hair_back", "hairback", -3, 8.5, 2, 6, 3, 1)
    m.part("braid", "body", (0, neck - 2, 4.5))
    m.box("braid", "braid", -1, 0, 0, 2, 10, 2)
    m.box("head", "crown", -5.25, -9, -3.5, 10.5, 3, 7)  # three crossed boxes: an eight-sided hat, no square corners
    m.box("head", "dome", -3, -11, -4, 6, 1.5, 8)
    m.box("head", "scalp", -3.5, -9, -3, 7, 0.5, 6)
    m.box("head", "scalp", -2.5, -9.5, -2, 5, 0.5, 4)
    for x0 in (-5.0, 4.5):
        m.box("head", "ear", x0, -5, -0.5, 0.5, 2, 1.5)
    m.box("head", "crown", -3.5, -9.05, -5.25, 7, 3, 10.5)
    m.box("head", "dome", -3.5, -10.75, -3.5, 7, 1, 7)
    m.box("head", "brim", -7, -6.55, -4.5, 14, 0.5, 9)
    m.box("head", "brim", -4.5, -6.45, -7, 9, 0.5, 14)
    px, py = (pivots[0][0], pivots[0][1]), 0
    m.part("right_arm", "body", pivots[0])
    m.box("right_arm", "arm", *arm)
    m.part("left_arm", "body", (-pivots[0][0], pivots[0][1], 0))
    m.box("left_arm", "arm", -arm[0] - arm[3], *arm[1:], mirror=True, key="right_arm.0")
    m.part("right_pig", "head", (-5.5, -6.5, 1))
    m.box("right_pig", "pigtail", -1, 0, -1, 2, 6, 2)
    m.part("left_pig", "head", (5.5, -6.5, 1))
    m.box("left_pig", "pigtail", -1, 0, -1, 2, 6, 2, mirror=True, key="right_pig.0")
    lp, leg, foot = legs
    m.part("right_leg", None, lp)
    m.box("right_leg", "leg", *leg)
    m.box("right_leg", "foot", *foot)
    m.part("left_leg", None, (-lp[0], lp[1], lp[2]))
    m.box("left_leg", "leg", -leg[0] - leg[3], *leg[1:], mirror=True, key="right_leg.0")
    m.box("left_leg", "foot", -foot[0] - foot[3], *foot[1:], mirror=True, key="right_leg.1")
    return m


def gparts_to_java(group, m):
    """Prefix a set's part names and UV keys for the shared layer."""
    p = PREFIX[group]
    out = []
    for part in m.parts:
        q = copy.copy(part)
        q["name"] = p + part["name"]
        q["parent"] = None if part["parent"] is None else p + part["parent"]
        q["cubes"] = [dict(c, key=p + c["key"]) for c in part["cubes"]]
        out.append(q)
    return out


# ------------------------------------------------------------------------------------------------ painting
def cloth(S, q, c, amt=0.07, weave=True):
    n = h(q.tx, q.ty, S["salt"])
    f = 1.0 + (n - 0.5) * 2 * amt
    if weave and (q.tx + q.ty) % 2 == 0:
        f += 0.018
    return mul(c, f)


def strand_v(S, s, kind=0):
    return (h(s, kind, S["salt"] + 3) - 0.5) * 0.34


def hair_colour(S, q, face_dark=0.0):
    """One hair texel: strands running down (or front to back on the crown), a highlight band, grey strands, darker at the tips."""
    f = q.face
    if f == "top":
        s = q.i + (q.j // 5) * 2
        base = 0.0
    elif f == "bottom":
        return mul(S["hair"], 0.45)
    else:
        s = q.i + int(round(1.1 * math.sin(q.j * 0.45 + q.i * 0.9)))
        base = 0.0
    v = 1.0 + strand_v(S, s) + 0.14 * math.exp(-((q.y + 6.2) / 1.5) ** 2) - 0.1 * clamp((q.y + 3.0) / 6.0, 0, 1) + face_dark
    if f == "top":
        v += 0.1
    if S["grey"] and h(s, 7, S["salt"]) < S["grey"]:
        return mul(S["hair2"], v * 0.95)
    return mul(S["hair"], v)


def fringe_len(S, x, rngv):
    hp = S["hp"]
    fr = hp["fr"]
    kind = hp["fringe"]
    if kind == "swept":
        fr = fr + 1.4 * (0.5 - (x + 4.5) / 9.0) * (1 if S["part"] >= 0 else -1)
    elif kind == "parted":
        fr = fr * 0.55 + abs(x - S["part"]) * 0.28
    elif kind == "ragged":
        fr += (rngv - 0.5) * 1.6
    else:
        fr += (rngv - 0.5) * 0.5
    return fr


def hair_cover(S, q):
    """Whether hair (or the cap's hair) covers the head surface point of texel q."""
    hp = S["hp"]
    f, x, y, z = q.face, q.x, q.y, q.z
    yy = y + 8.0  # units down from the crown
    if f == "top":
        b = hp.get("bald")
        return not (b and ((x / 3.2) ** 2 + ((z - 0.5) / 3.6) ** 2) < b * 2.2)
    if f == "bottom":
        return hp["bk"] > 8.0 and z > 0
    if f == "front":
        col = int(math.floor((x + 4) * 2))
        r = h(col, 3, S["salt"])
        if yy < fringe_len(S, x, r):
            return True
        return abs(x) > 3.3 and yy < hp["sb"]
    if f == "back":
        return yy < hp["bk"] + (h(int(x * 2), 5, S["salt"]) - 0.5) * 0.8
    # sides
    if z < -2.4:
        return yy < hp["sb"]
    ear = -1.6 < z < 1.6 and 3.4 <= yy <= 5.6
    if ear and hp["sd"] < 6.0:
        return yy < 3.4 - 0.0 and True
    return yy < hp["sd"] + (0.4 if z > 0 else 0)


def beard_cover(S, q):
    b = "full" if S["beard"] == "long" else S["beard"]
    if b in ("none", "stubble"):
        return False
    f, x, y, z = q.face, q.x, q.y, q.z
    if f == "top":
        return False
    jaw = y > -3.2
    if f == "bottom":
        return b in ("full", "goatee", "mutton") and z < 3
    if f == "front":
        if b == "full":
            return (y > -3.3 + abs(x) * 0.12) and not (-1.4 < x < 1.4 and -2.2 < y < -1.4) or (y > -1.4 and abs(x) < 3.2)
        if b == "goatee":
            return (-1.5 < x < 1.5 and y > -1.4) or (-2.6 < x < 2.6 and -3.1 < y < -2.4 and not -0.6 < x < 0.6) or (-2.5 < x < 2.5 and -3.1 < y < -2.4)
        if b == "stache":
            return -2.6 < x < 2.6 and -3.1 < y < -2.3 and not (-0.5 < x < 0.5 and y > -2.6)
        if b == "stache_big":
            return (-3.1 < x < 3.1 and -3.2 < y < -2.2 and not (-0.5 < x < 0.5 and y > -2.6)) or (abs(x) > 2.3 and -2.3 < y < -1.1)
        if b == "mutton":
            return (abs(x) > 2.6 and y > -4.6) or (-2.6 < x < 2.6 and -3.1 < y < -2.4 and not (-0.5 < x < 0.5 and y > -2.6))
        return False
    # sides
    if b in ("full",):
        return z < 1.8 and y > -4.2
    if b == "mutton":
        return z < 1.5 and y > -4.8
    return False


def beard_px(S, q):
    c = S["hair"]
    if S["elder"]:
        c = mix(S["hair"], HAIRS["white"], 0.5)
    s = q.i + int(round(1.0 * math.sin(q.j * 0.7 + q.i)))
    v = 1.0 + strand_v(S, s + 11) - 0.12 * (q.y > -1.2)
    return mul(c, v)


def skin_c(S, d=0.0):
    return mul(S["skin"], 1.0 + d)


def face_px(S, q, kid):
    """The bare face, one head texel at a time: brows, lids, eyes, nose, mouth, cheeks, lines. Head front is 16 x 16 texels."""
    i = int(math.floor((q.x + 4) * 2))
    j = int(math.floor((q.y + 8) * 2))
    ey = 8 if kid else 7
    sk = lambda d=0.0: skin_c(S, d)
    et = S["eyes"]
    hair = S["hair"]
    brow = S["brow"]
    # eye geometry
    if et == "wide":
        eyes = [(2, 4), (11, 13)]
    elif et == "narrow":
        eyes = [(3, 5), (10, 12)]
    else:
        eyes = [(3, 5), (10, 12)]
    if et == "big":
        eyes = [(2, 5), (10, 13)]
    sleepy = et == "sleepy"
    # base skin shading: forehead brighter, hollows below the brow, jaw shadow
    base = sk(0.06 - 0.10 * (j / 16) + (0.04 if j < 4 else 0) + 0.018 * (h(i, j, S["salt"] + 9) - 0.5))
    px = None
    expr = S["expr"]
    for k, (a, b) in enumerate(eyes):
        left = k == 0
        inner = b if left else a  # the end of the brow nearer the nose
        width = b - a + 1
        # brow: level (or a hair raised), a clear skin row between it and the eye; curious lifts one, stern lowers the inner end
        brow_row = ey - 3
        if expr == "curious" and not left:
            brow_row -= 1
        if expr == "stern" and abs(i - inner) <= 0:
            brow_row += 1
        if a - (1 if brow == 2 else 0) <= i <= b and j == brow_row and (brow == 2 or expr != "stern" or True):
            px = mul(hair, 0.55 + 0.08 * h(i, j, 5))
        if brow == 2 and a <= i <= b and j == brow_row + 1 and expr not in ("stern",) and False:
            px = mul(hair, 0.5)
        if a <= i <= b and j == ey - 1:
            px = mul(hair, 0.5) if (S["female"] or kid) else sk(-0.22)  # lashes / the lid line
        if a - 1 <= i <= b + 1 and j == ey + 2 and S["elder"]:
            px = sk(-0.07)  # faint bags
        r = (i - a) if left else (b - i)  # 0 outer corner .. width-1 inner corner
        if a <= i <= b and j == ey:
            px = C(238, 236, 238) if r == 0 else (mix(S["eye"], C(255, 255, 255), 0.55) if r == 1 and width >= 3 else S["eye"])
            if r == width - 1 and width == 2:
                px = S["eye"]
            if expr in ("smile", "grin") and not kid and False:
                px = sk(-0.1)
        if a <= i <= b and j == ey + 1:
            px = C(226, 224, 228) if r == 0 else (S["eye"] if r == 1 else mix(S["eye"], C(14, 12, 18), 0.6))
            if r == width - 1:
                px = C(16, 14, 20)
            if width == 2 and r == 1:
                px = C(16, 14, 20)
        if kid and a <= i <= b and j == ey + 2:
            px = mix(sk(0.0), S["blush"], 0.25)  # round cheek under the big eye
        # a smile lifts the cheek and narrows the eye a touch: skin shade under it
        if expr in ("grin", "smile") and a <= i <= b and j == ey + 2 and not kid and not S["elder"]:
            px = sk(0.04)
    # nose
    nose = S["nose"]
    if nose == "button":
        if j == ey + 3 and i in (7, 8):
            px = sk(0.18)
        elif j == ey + 4 and i in (7, 8):
            px = sk(-0.16)
    elif nose == "small":
        if j == ey + 3 and i in (7, 8):
            px = sk(0.12)
        elif j == ey + 4 and i in (7, 8):
            px = sk(-0.2)
    else:
        top = ey + 1 if nose == "long" else ey + 2
        if j in range(top, ey + 3 + (1 if nose == "long" else 0)) and i in (7, 8) and px is None:
            px = sk(0.15 if i == 8 else 0.08)
        if j == ey + 3 + (1 if nose == "long" else 0):
            wide = nose == "wide"
            if (i in (6, 9) and not wide) or (i in (5, 10) and wide) or (i in (6, 9) and wide):
                px = sk(-0.28)
            elif i in (7, 8):
                px = sk(-0.12)
    # mouth: level or lifted corners by default; a grin shows teeth; smirk lifts one corner; stern is a firm level line
    my = ey + (4 if kid else 5)
    lips = S["lips"]
    lipc = mix(lips, C(120, 44, 48), 0.18)
    dark = C(96, 36, 40)
    teeth = C(236, 230, 220)
    if expr == "grin":
        wide = range(5, 11)
        if j == my - 1 and i in (4, 11):
            px = sk(-0.18)
        if j == my and i in wide:
            px = teeth if i not in (5, 10) else lipc
        if j == my + 1 and 6 <= i <= 9:
            px = lipc
    elif expr == "smile":
        if j == my - 1 and i in (5, 10):
            px = sk(-0.2)  # the corners lifted
        if j == my and 6 <= i <= 9:
            px = lipc
        if j == my + 1 and 7 <= i <= 8:
            px = mix(lips, sk(0.1), 0.5)
    elif expr == "smirk":
        if j == my - 1 and i == 10:
            px = sk(-0.2)
        if j == my and 6 <= i <= 9:
            px = lipc
        if j == my + 1 and i in (6, 7):
            px = sk(-0.06)
    elif expr == "stern":
        if j == my and 6 <= i <= 9:
            px = sk(-0.3)
    elif expr == "curious":
        if j == my and 7 <= i <= 8:
            px = dark if not kid else lipc  # a small round 'o'
        if j == my + 1 and 7 <= i <= 8 and not kid:
            px = lipc
    else:  # pleasant / neutral: level, the corners just lifted
        if j == my and 6 <= i <= 9:
            px = lipc
        if j == my - 1 and i in (5, 10) and expr == "pleasant":
            px = sk(-0.12)
        if j == my + 1 and i in (7, 8) and S["female"]:
            px = mix(lips, sk(0.1), 0.45)
    if expr in ("smile", "grin", "pleasant") and px is None and S["female"]:
        pass
    # cheeks
    if px is None and (S["female"] or kid) and ey + 2 <= j <= ey + 4 and i in (2, 3, 12, 13) and not (j == ey + 2 and i in (2, 13)):
        px = mix(sk(0.0), S["blush"], 0.45 if kid else 0.28)
    if px is None and S["freckles"] and ey + 1 <= j <= ey + 3 and (i in (3, 5, 10, 12, 6, 9)) and h(i, j, S["salt"] + 4) < 0.6:
        px = mul(S["skin"], 0.78)
    # wrinkles and lines
    if S["wrinkles"] and px is None:
        if j in (2, 3) and 3 <= i <= 12 and ((i + j) % 3 != 0) and j == 2 + (i % 2) * 0:
            px = sk(-0.12)
        if i in (1, 14) and ey <= j <= ey + 2:
            px = sk(-0.16)
        if S["wrinkles"] >= 3 and ((i == 5 and ey + 3 <= j <= my - 2) or (i == 10 and ey + 3 <= j <= my - 2)):
            px = sk(-0.10)
    if S["scar"] and px is None and ((j == ey - 3 and i == 11) or (j == ey - 2 and i == 11)):
        px = mix(S["skin"], C(240, 214, 200), 0.4)
    if S["scar"] and px is None and j in (ey, ey + 1) and i == 12 and False:
        px = C(240, 214, 200)
    if S["mole"] and (i, j) == S["mole"] and px is None and not kid:
        px = mul(S["skin"], 0.55)
    # stubble
    if S["beard"] == "stubble" and px is None and j >= my - 1 and (i * 3 + j * 5) % 5 == 0 and 2 <= i <= 13:
        px = mix(base, mul(hair, 0.5), 0.34)
    if px is None and j >= 14:
        base = mul(base, 0.92)
    return px if px is not None else base


def ear_or_skin(S, q, kid):
    # sides of the head: an ear (hair may cover it) in skin, else plain skin
    j = int(math.floor((q.y + 8) * 2))
    z = q.z
    ear = -1.5 <= z <= 1.5 and 7 <= j <= 11 if not kid else -1.5 <= z <= 1.5 and 8 <= j <= 11
    if ear:
        edge = j in (7, 11) or z in (-1.25, 1.25)
        c = skin_c(S, -0.2 if edge else -0.09)
        if S.get("earring") and j == 11 and abs(z - 0.25) < 0.1:
            return GOLD
        return c
    return skin_c(S, -0.05 + 0.02 * (h(q.tx, q.ty, 2) - 0.5))


def head_px(S, q, over):
    kid = S["kid"]
    f = q.face
    if over:
        if beard_cover(S, q) and not hat_covers(S, q):
            return beard_px(S, q)
        if S["hat"] in ("kerchief", "bonnet", "veil") and hat_cloth_cover(S, q):
            return hat_cloth_px(S, q)
        if q.face == "top" and abs(q.x) > 3.5 and abs(q.z) > 3.5:
            return None  # the shell's corners cut: the crown rounds off
        if q.face in ("front", "back", "left", "right") and q.y < -8.0 and max(abs(q.x), abs(q.z)) > 3.5 and min(abs(q.x), abs(q.z)) > 3.5:
            return None
        if hair_cover(S, q):
            if S.get("hair_hidden"):
                return None
            return hair_colour(S, q)
        return None
    # the head box itself
    if f == "front":
        c = None
        if hair_cover(S, q) and not (S["hat"] in ("kerchief", "bonnet") and hat_cloth_cover(S, q)):
            c = hair_colour(S, q)
        elif S["hat"] in ("kerchief", "bonnet", "veil") and hat_cloth_cover(S, q):
            c = hat_cloth_px(S, q)
        if c is not None and q.j < 14:
            return c
        return face_px(S, q, kid)
    if f == "top":
        return hair_colour(S, q) if hair_cover(S, q) else mul(S["skin"], 0.95)
    if f == "bottom":
        return skin_c(S, -0.3)
    if f == "back":
        return hair_colour(S, q) if hair_cover(S, q) else skin_c(S, -0.12)
    if hair_cover(S, q):
        return hair_colour(S, q)
    return ear_or_skin(S, q, kid)


def hat_covers(S, q):
    return False


def hat_cloth_cover(S, q):
    f, y, x, z = q.face, q.y, q.x, q.z
    yy = y + 8.0
    if S["hat"] == "bonnet":
        if f == "top":
            return True
        if f == "front":
            return yy < 2.0 or abs(x) > 3.5 and yy < 5
        if f == "back":
            return yy < 5.0
        return yy < 5.0 and z > -2.6 or yy < 2.5
    if S["hat"] == "veil":
        return (f == "top") or (f == "back" and yy < 7) or (f in ("left", "right") and z > 0 and yy < 5) or (f == "front" and yy < 1.5 and abs(x) > 2)
    # kerchief: over the crown and tied at the back; a band across the brow
    if f == "top":
        return True
    if f == "front":
        return yy < 1.5 + 0.35 * abs(x) * 0.3
    if f == "back":
        return yy < 5.5
    return yy < 5.5 and z > -3.3 or (yy < 2.0)


def hat_cloth_px(S, q):
    c = S["hatcol"]
    if S["hat"] == "veil":
        return mix(mul(C(236, 232, 224), 0.9 + 0.1 * h(q.tx, q.ty, 3)), S["hair"], 0.25)
    v = cloth(S, q, c, 0.05)
    if S["hat"] == "bonnet":
        if q.face in ("front", "left", "right") and q.y + 8 > 4.2:
            return mul(c, 0.78)
        if q.face == "front" and q.y + 8 < 0.7:
            return mul(c, 1.12)
        if (q.i + q.j) % 6 == 0:
            return mul(c, 0.86)
    else:
        if q.face == "front" and q.y + 8 > 0.9:
            return mul(c, 0.82)
        if q.face in ("top", "back", "left", "right") and (q.i + q.j // 3) % 5 == 0:
            return mul(c, 0.9)
    return v


def hat_px(S, q, part):
    """The crown and brim boxes: a flat cap, wool cap, felt hat, straw hat, beret, sou'wester, circlet."""
    t = S["hat"]
    c = S["hatcol"]
    if t is None or t in ("kerchief", "bonnet", "veil"):
        return None
    f = q.face
    yy = q.y + 10 if part == "crown" else 0
    if t == "circlet":
        if part == "crown" and yy >= 2.5 and f != "top" and f != "bottom":
            return GOLD if (q.i + q.j) % 4 != 3 else mul(GOLD, 0.7)
        return None
    if part == "brim":
        if t in ("felt", "straw", "sou"):
            if f == "bottom":
                return mul(c, 0.6)
            if t == "straw":
                return mul(c, 0.8 + 0.28 * (((q.i + q.j) % 3) == 0) + 0.05 * h(q.tx, q.ty, 1))
            return cloth(S, q, c, 0.05) if f == "top" else mul(c, 0.85)
        if t == "flatcap" and f in ("top", "bottom", "front", "left", "right", "back") and q.z < -1.0 and abs(q.x) < 6.5:
            return None
        return None
    # crown: yy 0 at the top .. 4 at the lower edge
    low = yy >= 2.8
    if f == "bottom":
        return None
    if t == "flatcap":
        if yy >= 2.5:
            return None
        v = cloth(S, q, c, 0.06)
        return mul(v, 0.92) if yy >= 2.0 else v
    if t == "woolcap":
        if low:
            return mul(mix(c, C(190, 180, 160), 0.25), 1.0 - 0.1 * (q.j % 2))  # the turned brim, knit rows
        s = 1.0 + (0.07 if (q.j % 2 == 0) else -0.06) + (0.05 if q.i % 2 == 0 else 0)
        return mul(c, s)
    if t == "straw":
        if low:
            return mul(BLUE if S["tier"] == 1 and S["salt"] % 3 == 0 else C(120, 80, 60), 1.0)
        return mul(c, 0.9 + 0.22 * (((q.i + q.j) % 3) == 0))
    if t == "sou":
        return mul(c, 0.9 + 0.1 * ((q.i + q.j) % 2))
    if t == "felt":
        if low:
            return mul(mix(c, C(0, 0, 0), 0.45), 1.0)
        return cloth(S, q, c, 0.05)
    if t == "beret":
        if yy >= 3.0:
            return None
        v = cloth(S, q, c, 0.05)
        if f == "top" and abs(q.x) < 0.6 and abs(q.z) < 0.6:
            return mul(c, 0.7)
        if S["tier"] == 2 and S["trim"] and f == "front" and yy > 2.0:
            return S["trim"]
        return v
    return None


def torso_px(S, q):
    """Torso: the shirt or tunic, its neckline, laces, belt, patches, trim; faces front/back/sides."""
    g = S["garment"]
    f = q.face
    fw, fh = q.fw, q.fh
    gname = g
    base = S["tunic"]
    if g in ("coat", "vest", "jerkin", "vest_fine", "doublet", "bodice", "gown_bodice"):
        base = S["shirt"] if g not in ("doublet",) else S["tunic"]
        if g in ("bodice", "gown_bodice"):
            base = S["shirt"]
    if g == "jersey":
        base = S["tunic"]
    kidh = S["kid"]
    torso_len = fh if f in ("front", "back", "left", "right") else 0
    if f in ("top", "bottom"):
        return mul(S["skin"], 0.8) if f == "top" else cloth(S, q, base)
    c = cloth(S, q, base, 0.07)
    belt_j = fh - (7 if not kidh else 5)
    if g == "jersey":
        c = cloth(S, q, S["tunic"] if (q.j // 2) % 3 else S["jersey_stripe"], 0.06)
    if g == "oilskin":
        c = mul(S["hatcol"] if S["hat"] == "sou" else OILSKIN[0], 0.85 + 0.1 * h(q.tx, q.ty, 8))
        if f == "front" and abs(q.i - fw // 2 + 0.5) < 1:
            c = mul(c, 0.7)
    # neckline and laces on the front
    if f == "front":
        mid = fw / 2.0
        d = abs(q.i + 0.5 - mid)
        if g in ("coat", "doublet", "vest_fine", "gown", "gown_bodice") and q.j < 1:
            return mul(c, 0.8)
        if g in ("tunic", "smock", "jerkin", "vest", "jersey", "oilskin") and q.j < 3 and d < 2.5 - q.j * 0.7:
            return skin_c(S, -0.25 if q.j == 0 else -0.12)
        if g in ("tunic", "smock") and 3 <= q.j <= 8 and d < 1.2:
            if (q.j + int(d > 0.5)) % 2 == 0:
                return mul(S["shoe_col"], 0.8)
            return mul(c, 0.82)
        if g in ("dress", "gown", "bodice", "gown_bodice") and q.j < 2 + (1 if not kidh else 0) and d < 3.2 - q.j * 0.5:
            return skin_c(S, -0.18 if q.j == 0 else -0.08)
        if g == "dress" and 2 <= q.j <= 8 and d < 0.6 and not kidh:
            return mul(c, 0.78 if q.j % 2 else 0.9)
    # belt / waist line
    if S["belt"] and g not in ("coat", "doublet", "vest_fine", "gown", "gown_bodice") and q.j in (belt_j, belt_j + 1):
        if f == "front" and q.j == belt_j and abs(q.i + 0.5 - fw / 2) < 1.6:
            return GOLD if S["tier"] > 0 and not S["kid"] else mul(C(150, 150, 156), 0.9)
        return mul(S["belt"], 1.08 if q.j == belt_j else 0.82)
    if S["sash"] and q.j in (belt_j, belt_j + 1, belt_j + 2):
        return mul(C(150, 54, 44), 1.0 - 0.1 * (q.j - belt_j))
    if g in ("dress", "gown") and q.j == belt_j + 1 and not kidh and f in ("front", "back", "left", "right"):
        return mul(c, 0.82)
    # trim: well-off folk have a little gold or blue at neckline and cuffs
    c = patches_and_wear(S, q, c)
    return c


def patches_and_wear(S, q, c, key="torso"):
    f = q.face
    fw, fh = q.fw, q.fh
    spots = S["patches"]
    if f in ("front", "back"):
        # patches: up to a few rectangles at hashed positions per face, with dark stitches at the corners
        for k, p in enumerate(spots):
            if p % 2 != (0 if f == "front" else 1):
                continue
            rr = random.Random(S["salt"] * 13 + p * 7 + k)
            pw, ph = rr.choice([(3, 3), (4, 3), (3, 4), (4, 4)])
            px0, py0 = rr.randrange(1, max(2, fw - pw)), rr.randrange(2, max(3, fh - ph - 2))
            if px0 <= q.i < px0 + pw and py0 <= q.j < py0 + ph:
                pc = mix(rr.choice(CLOTH0 + CLOTH1[:5]), c, 0.2)
                if (q.i in (px0, px0 + pw - 1)) and (q.j in (py0, py0 + ph - 1)):
                    return mul(pc, 0.6)
                return cloth(S, q, pc, 0.06)
    # stains and dirt: darker toward the hem
    if S["stain"] > 0:
        d = h(q.tx // 2, q.ty // 2, S["salt"] + 21)
        low = clamp((q.j - fh * 0.55) / (fh * 0.45), 0, 1)
        c = mul(c, 1.0 - S["stain"] * (0.22 * low * (0.5 + d) + (0.12 if d > 0.93 else 0.0)))
    return c


def coat_px(S, q):
    """The outer layer over the torso: a vest, jerkin, coat or doublet, a bodice with laces (else nothing)."""
    g = S["garment"]
    f = q.face
    fw, fh = q.fw, q.fh
    if g not in ("vest", "jerkin", "coat", "vest_fine", "doublet", "bodice", "gown_bodice"):
        return None
    if f in ("top", "bottom"):
        return None
    col = S["over"] if S["over"] is not None else mul(S["tunic"], 0.8)
    if g == "doublet":
        col = S["over"] if S["over"] else mul(S["tunic"], 0.85)
    mid = fw / 2.0
    d = abs(q.i + 0.5 - mid)
    y = q.j
    if g in ("bodice", "gown_bodice"):
        col = S["tunic"] if g == "bodice" else S["tunic"]
        if y > fh * 0.62:
            return None
        if f == "front":
            if d < 0.9 and y > 0:
                return mul(S["shirt"], 0.9) if y % 2 else mul(col, 0.7)  # the lacing
            if y == 0:
                return None
        c = cloth(S, q, col, 0.06, True)
        if y == int(fh * 0.62):
            c = mul(c, 0.8)
        if S["trim"] and S["tier"] == 2 and f == "front" and y == 1 and d > 1:
            return S["trim"]
        return c
    c = cloth(S, q, col, 0.06)
    if g in ("vest", "jerkin"):
        if f == "front" and d < 2.2 and y > 0:
            return None if d > 0.4 else mul(c, 0.7)  # open front: the shirt shows
        if f == "front" and d < 2.8:
            c = mul(c, 0.82)
    if g == "vest_fine" and f == "front" and d < 1.6 and y > 0:
        return None if d > 0.4 else mul(c, 0.7)
    if g in ("coat", "doublet"):
        if f == "front":
            if d < 0.5:
                return mul(c, 0.72)
            if g == "coat" and S["tier"] == 2 and d < 4.2 and y % 5 == 2 and d > 3.2 and not S["kid"]:
                return GOLD
            if g == "doublet" and (y % 3 == 1) and d < 0.9:
                return mul(GOLD, 0.9)
    tr = S["trim"]
    if tr and S["tier"] == 2 and f in ("front", "back", "left", "right") and (y == 0 or y == fh - 1):
        c = tr
    if S["belt"] and y in (fh - (7 if not S["kid"] else 5), fh - (6 if not S["kid"] else 4)) and g in ("coat", "doublet"):
        if f == "front" and y == fh - 7 and d < 1.6:
            return GOLD
        return mul(S["belt"], 1.08 if y == fh - 7 else 0.82)
    c = patches_and_wear(S, q, c, "coat")
    if y >= fh - 1 or (S["over"] is not None and S["tatter"] and y >= fh - 2 and h(q.i, q.j, S["salt"] + 3) < 0.4):
        return mul(c, 0.78) if y >= fh - 1 and not S["tatter"] else None if S["tatter"] else mul(c, 0.78)
    return c


def tail_px(S, q):
    """The tunic's skirt over the thighs (coat tails when a coat)."""
    g = S["garment"]
    if g in ("dress", "gown", "bodice", "gown_bodice") or q.face in ("top",):
        return None
    base = S["tunic"]
    if g in ("coat", "doublet") and S["over"] is not None:
        base = S["over"]
    elif g in ("vest", "jerkin", "vest_fine"):
        base = S["tunic"] if g != "vest_fine" else S["tunic"]
    c = cloth(S, q, base, 0.07)
    if g == "jersey":
        c = cloth(S, q, S["tunic"] if (q.j // 2) % 3 else S["jersey_stripe"], 0.06)
    if g == "oilskin":
        c = mul(OILSKIN[0], 0.85)
    if q.face == "bottom":
        return mul(c, 0.55)
    # the slit and the hem
    if q.face in ("front", "back") and q.fw % 2 == 0 and abs(q.i + 0.5 - q.fw / 2) < 0.6 and q.j > 2:
        c = mul(c, 0.7)
    if q.j >= q.fh - 1:
        c = mul(c, 0.8)
        if S["trim"] and S["tier"] == 2:
            c = S["trim"]
    if S["tatter"] and q.j >= q.fh - 2 and h(q.i, q.j, S["salt"] + 6) < 0.42:
        return None
    return patches_and_wear(S, q, c, "tail")


def skirt_px(S, q, hem):
    g = S["garment"]
    base = S["tunic"]
    if g == "bodice" and S["over"] is not None:
        base = mix(S["tunic"], S["over"], 0.0)
    if g in ("gown", "gown_bodice"):
        base = S["tunic"]
    if q.face == "top":
        return None
    c = cloth(S, q, base, 0.06)
    fold = math.sin(q.x * 1.45 + (0.6 if hem else 0.0))
    c = mul(c, 1.0 + 0.09 * fold)
    if q.face == "bottom":
        return mul(c, 0.5)
    if hem and q.j >= q.fh - 1:
        c = mul(c, 0.8)
        if S["trim"] and S["tier"] == 2:
            c = S["trim"] if (q.i % 4) != 3 else mul(S["trim"], 0.7)
    if hem and S["tier"] == 2 and S["trim"] and q.j == q.fh - 3 and q.face == "front" and (q.i % 3 == 0):
        c = mul(S["trim"], 0.85)
    if S["garment"] == "bodice" and hem is False and q.j <= 1 and S["over"] is not None:
        c = mul(c, 0.8)
    if S["garment"] in ("dress", "bodice") and not hem and q.face == "front" and q.fw // 2 - 1 <= q.i <= q.fw // 2 and q.j in range(0, 0):
        pass
    if S["tatter"] and hem and q.j >= q.fh - 2 and h(q.i, q.j, S["salt"] + 9) < 0.45:
        return None
    if S["stain"] > 0:
        low = clamp((q.j + (0 if not hem else q.fh)) / (q.fh * 2.0), 0, 1)
        c = mul(c, 1.0 - S["stain"] * 0.26 * low * (0.6 + h(q.tx // 2, q.ty // 2, S["salt"] + 22)))
    if q.face in ("front", "back"):
        for k, p in enumerate(S["patches"]):
            rr = random.Random(S["salt"] * 17 + p * 5)
            if hem and (p % 2) == (0 if q.face == "front" else 1):
                pw, ph = rr.choice([(3, 3), (4, 3)])
                px0, py0 = rr.randrange(1, max(2, q.fw - pw)), rr.randrange(1, max(2, q.fh - ph - 2))
                if px0 <= q.i < px0 + pw and py0 <= q.j < py0 + ph:
                    pc = mix(rr.choice(CLOTH0 + CLOTH1[:5]), c, 0.2)
                    return mul(pc, 0.6) if q.i in (px0, px0 + pw - 1) and q.j in (py0, py0 + ph - 1) else cloth(S, q, pc, 0.06)
    return c


def collar_px(S, q):
    t = S["collar"]
    if t is None or q.face == "bottom":
        return None
    c = S["collar_col"]
    if t == "fur":
        n = h(q.tx, q.ty, 9)
        return mul(c, 0.8 + 0.4 * n + (0.1 if (q.i + q.j) % 3 == 0 else -0.05))
    if t == "ruff":
        return mul(c, 1.05 if (q.i % 2 == 0) else 0.82) if q.face != "top" else mul(c, 0.9)
    if t == "shawl":
        if q.face in ("top",):
            return None
        v = cloth(S, q, c, 0.08)
        return mul(v, 1.0 + (0.1 if (q.j % 3 == 0) else 0))
    if t == "scarf":
        v = cloth(S, q, c, 0.07)
        if q.face == "front" and q.j >= q.fh - 2 and q.i % 2 == 0:
            return mul(v, 0.8)
        return mul(v, 1.0 + (0.08 if q.j % 2 == 0 else -0.04))
    return None


def sleeve_ends(S):
    return 12 if S["sleeve_long"] else 7


def arm_px(S, q, group_kid):
    """The arm: sleeve of the garment colour, the cuff, a bare forearm when rolled up, the hand."""
    f = q.face
    g = S["garment"]
    ay = q.y
    kid = group_kid
    top = -2 if not kid else -1
    length = 12 if not kid else 7
    rel = (ay - top)  # 0..length units down
    sleeve_col = S["tunic"]
    if g in ("coat", "doublet", "vest", "jerkin", "vest_fine", "bodice", "gown_bodice") and not (g in ("coat", "doublet") and False):
        sleeve_col = S["shirt"]
        if g in ("coat", "doublet", "gown_bodice") and S["over"] is not None and g != "gown_bodice":
            sleeve_col = S["over"]
    if g in ("bodice", "gown_bodice"):
        sleeve_col = S["shirt"] if g == "bodice" else S["tunic"]
    if g in ("gown",):
        sleeve_col = S["tunic"]
    if g == "jersey":
        sleeve_col = S["tunic"]
    c = cloth(S, q, sleeve_col, 0.07)
    if g == "jersey" and (q.j // 2) % 3 == 0:
        c = cloth(S, q, S["jersey_stripe"], 0.06)
    if g == "oilskin":
        c = mul(OILSKIN[0], 0.88)
    hand = 2.0 if not kid else 1.5
    sleeve_end = length - hand
    if not S["sleeve_long"] or S["rolled"]:
        sleeve_end = length * (0.58 if not S["sleeve_long"] else 0.55)
    if f == "bottom":
        return skin_c(S, -0.12)
    if f == "top":
        return mul(c, 0.7)
    if rel >= sleeve_end:
        if rel >= length - hand:
            return skin_c(S, -0.04 + 0.04 * (q.x > 0))  # the hand
        # forearm of a rolled sleeve
        return skin_c(S, -0.06) if (rel - sleeve_end) > 0.5 else mul(c, 0.78)
    if rel >= sleeve_end - 0.6 and (S["rolled"] or not S["sleeve_long"]):
        return mul(c, 0.84)  # the rolled cuff
    if S["sleeve_long"] and not S["rolled"] and rel > length - hand - 1.0:
        c = mul(c, 0.86)  # the cuff
        if S["tier"] == 2 and S["trim"]:
            c = S["trim"] if rel < length - hand - 0.4 else c
    if S["tier"] == 2 and S["trim"] and g in ("coat", "doublet", "gown", "gown_bodice") and rel < 0.6:
        c = S["trim"]
    # arm patches (the poor)
    if S["patches"] and (S["patches"][0] % 2 == 0) and 3 <= q.j <= 6 and 1 <= q.i <= 3 and f in ("front", "back", "left", "right") and rel < sleeve_end - 1:
        pc = mix(CLOTH0[S["salt"] % len(CLOTH0)], c, 0.2)
        return cloth(S, q, pc, 0.06)
    if S["stain"] > 0 and f in ("front", "left", "right", "back"):
        c = mul(c, 1.0 - S["stain"] * 0.1 * h(q.tx // 2, q.ty // 2, S["salt"] + 30))
    if S["jewel"] in ("chain", "pendant") and S["tier"] == 2 and rel >= length - hand - 0.6 and rel < length - hand and not S["kid"]:
        return GOLD
    return c


def leg_px(S, q, kid):
    f = q.face
    g = S["garment"]
    ly = q.y
    length = 12 if not kid else 6
    c = S["trousers"]
    if S["female"] or g in ("dress", "bodice", "gown", "gown_bodice"):
        c = S["stockings"] if S["stockings"] else mul(S["skin"], 0.97)
    if S["hose"] and not S["female"]:
        c = S["hose"]
    v = cloth(S, q, c, 0.06)
    if S["female"] and not S["stockings"]:
        v = mul(S["skin"], 0.96 - 0.1 * ((q.y / length)))
    if f == "bottom":
        return mul(S["shoe_col"], 0.5) if S["shoes"] != "bare" else skin_c(S, -0.2)
    # the boots: the lower 4 units (adult), or bare shins and feet
    boot = 4 if not kid else 2.5
    if S["shoes"] == "boots" and ly > length - boot:
        edge = ly < length - boot + 0.6
        return mul(S["shoe_col"], (1.15 if edge else 0.9) + 0.06 * h(q.tx, q.ty, 12))
    if S["shoes"] == "wrap" and ly > length - boot - 1:
        # wrapped cloth bindings: diagonal bands
        return mul(mix(c, LINEN, 0.35), 1.0 if (q.j + q.i) % 3 else 0.82)
    if S["shoes"] == "bare" and ly > length - (boot - 0.5):
        return skin_c(S, -0.08)
    if S["shoes"] == "shoes" and ly > length - 2:
        return skin_c(S, -0.12) if S["female"] and not S["stockings"] else mul(S["shoe_col"], 0.9)
    if S["tatter"] and not S["female"] and ly > length - boot - 2 and ly < length - boot - 0.5 and h(q.i, q.j, 4) < 0.35:
        v = mul(skin_c(S, -0.1), 1.0)
    if S["stain"] > 0:
        v = mul(v, 1.0 - S["stain"] * 0.12 * h(q.tx // 2, q.ty // 2, S["salt"] + 40) - 0.1 * S["stain"] * clamp((ly) / length, 0, 1))
    if q.face in ("front", "back") and S["patches"] and S["patches"][-1] % 2 == 1 and 8 <= q.j <= 11 and q.i in (1, 2) and not S["female"] and not kid:
        return cloth(S, q, mix(CLOTH0[S["salt"] % len(CLOTH0)], c, 0.2), 0.06)
    return v


def foot_px(S, q, kid):
    if S["shoes"] == "bare":
        return skin_c(S, -0.06 if q.face != "bottom" else -0.25)
    if S["shoes"] == "wrap":
        return mul(mix(S["trousers"], LINEN, 0.35), 1.0 if (q.j + q.i) % 3 else 0.82)
    c = S["shoe_col"]
    if S["female"] and S["shoes"] == "shoes" and False:
        pass
    v = mul(c, 0.95 + 0.1 * h(q.tx, q.ty, 14))
    if q.face == "top" and S["tier"] == 2:
        return mul(c, 1.12)
    if q.face == "bottom":
        return mul(c, 0.5)
    return v


def pouch_px(S, q):
    c = S["pouch"]
    if c is None:
        return None
    if q.face in ("front",) and q.j <= 1:
        return mul(c, 0.8)
    if q.face == "front" and q.i == q.fw // 2 and q.j == 2:
        return GOLD if S["tier"] > 0 else mul(c, 1.3)
    return mul(c, 0.95 + 0.1 * h(q.tx, q.ty, 17))


def hairback_px(S, q):
    hp = S["hp"]
    ln = hp.get("long")
    if not ln:
        return None
    if S["hat"] in ("bonnet",) and False:
        return None
    rel = q.y - 0.5  # units down from the nape
    L = ln - 1
    if rel > L + (h(q.i, 2, S["salt"]) - 0.5) * 1.6:
        return None
    if q.face == "top" or abs(q.x) > 4.6 - 0.7 * max(0.0, rel - L + 3.0):
        return None
    if q.face in ("left", "right") and rel > L - 2.5 - (q.i % 3):
        return None
    v = hair_colour(S, q)
    if rel > L - 1.2:
        v = mul(v, 0.82)
    return v


def braid_px(S, q):
    if S["hat"] == "kerchief" and not S["hp"].get("braid"):
        # the kerchief's knotted tails at the nape
        return cloth(S, q, S["hatcol"], 0.05) if q.j < 10 else None
    if not S["hp"].get("braid"):
        return None
    c = S["hair"]
    if q.face in ("top",):
        return mul(c, 0.9)
    seg = (q.j // 3) % 2
    v = 1.0 + (0.14 if seg == 0 else -0.14) + (0.08 if q.i % 2 == 0 else -0.04)
    if q.j >= q.fh - 2:
        return S["ribbon"] if S["ribbon"] else mul(c, 0.7)
    if S["grey"] and h(q.j // 3, 3, S["salt"]) < S["grey"]:
        return mul(S["hair2"], v)
    return mul(c, v)


def bun_px(S, q):
    c = S["hair"]
    if S["hat"] in ("kerchief", "bonnet"):
        return None
    if not S["hp"].get("bun"):
        return None
    v = 1.0 + 0.1 * math.sin(q.i * 1.1 + q.j * 0.8) + (h(q.i, q.j, S["salt"]) - 0.5) * 0.2
    if q.face == "top":
        v += 0.1
    if S["grey"] and h(q.i, q.j, S["salt"] + 1) < S["grey"]:
        return mul(S["hair2"], v)
    if S["ribbon"] and q.face == "front" and q.j == 1:
        return S["ribbon"]
    return mul(c, v)


def pig_px(S, q):
    if not S["hp"].get("pig"):
        return None
    if q.j >= q.fh - 2:
        return S["ribbon"] if S["ribbon"] and q.j == q.fh - 2 else mul(S["hair"], 0.8)
    if q.j < 2:
        return S["ribbon"] if S["ribbon"] else mul(S["hair"], 0.9)
    s = q.i + int(round(math.sin(q.j * 0.6)))
    return mul(S["hair"], 1.0 + strand_v(S, s))


def extra_px(S, q, mat):
    """The small boxes that break the cube outline: hat dome, hair volume, front locks, hanging beard."""
    hat, st, b = S["hat"], S["style"], S["beard"]
    if mat == "dome":
        if hat not in ("woolcap", "felt", "straw", "sou", "beret") or q.face == "bottom":
            return None
        c = S["hatcol"]
        if hat == "woolcap":
            return mul(c, 1.07 if q.i % 2 == 0 else 0.97)
        if hat == "straw":
            return mul(c, 0.92 + 0.22 * (((q.i + q.j) % 3) == 0))
        return mul(cloth(S, q, c, 0.05), 1.04)
    if mat == "volume":
        if hat not in (None, "circlet") or st in ("bald", "crop", "cloth") or q.face == "bottom":
            return None
        return hair_colour(S, q)
    if mat == "lock":
        if st not in ("long", "loose") or hat in ("bonnet", "kerchief"):
            return None
        if q.y > 2.0 + 1.5 * h(q.i, 4, S["salt"]):
            return None
        return hair_colour(S, q)
    if mat == "beard1":
        if b not in ("full", "long", "goatee"):
            return None
        if b == "goatee" and (abs(q.x) > 1.5 or q.y > 0.5):
            return None
        if q.face == "front" and q.y < -0.5 and abs(q.x) < 1.5:
            return None  # the mouth stays clear
        if b == "full" and q.y > 0.25 + 0.8 * (abs(q.x) < 2):
            return None
        if q.y > 0.75 and abs(q.x) > 2.4:
            return None
        return beard_px(S, q)
    if b != "long" or q.y > 3.25 + (abs(q.x) < 1.0):
        return None
    return beard_px(S, q)


def make_colour(S, group):
    kid = group >= 2

    def colour(mat, q):
        if mat == "head":
            return head_px(S, q, False)
        if mat == "hair":
            return head_px(S, q, True)
        if mat == "crown":
            return hat_px(S, q, "crown")
        if mat == "brim":
            return hat_px(S, q, "brim")
        if mat == "torso":
            return torso_px(S, q)
        if mat == "coat":
            return coat_px(S, q)
        if mat == "tail":
            return tail_px(S, q)
        if mat == "skirt1":
            return skirt_px(S, q, False)
        if mat == "skirt2":
            return skirt_px(S, q, True)
        if mat == "collar":
            return collar_px(S, q)
        if mat == "pouch":
            return pouch_px(S, q)
        if mat == "hairback":
            return hairback_px(S, q)
        if mat == "braid":
            return braid_px(S, q)
        if mat == "bun":
            return bun_px(S, q)
        if mat == "pigtail":
            return pig_px(S, q)
        if mat == "arm":
            return arm_px(S, q, kid)
        if mat == "leg":
            return leg_px(S, q, kid)
        if mat == "foot":
            return foot_px(S, q, kid)
        if mat in ("scalp", "ear"):
            if S["style"] != "bald" or (mat == "scalp" and (S["hat"] is not None or q.face == "bottom")):
                return None
            return skin_c(S, 0.05 if q.face == "top" else -0.08 if mat == "ear" and 0 < q.j else -0.02)
        if mat in ("dome", "volume", "lock", "beard1", "beard2"):
            return extra_px(S, q, mat)
        raise ValueError(mat)

    return colour


# ------------------------------------------------------------------------------------------------ output
def uv_for(group):
    m = build(group, make_spec(group, 0))
    return m, pack(m.parts, *SIZE)


def egg(path):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    base, spots = C(150, 112, 78), C(84, 112, 150)
    for y in range(16):
        for x in range(16):
            dx, dy = (x - 7.5) / 6.2, (y - 8.6) / 7.4
            if dx * dx + dy * dy <= 1:
                t = 0.5 - 0.5 * (dx * 0.6 + dy * 0.8)
                px[x, y] = (*lerp(shade(base, 0.6), shade(base, 1.5), t), 255)
                if h(x, y, 31) > 0.72:
                    px[x, y] = (*spots, 255)
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path)


def jf(v):
    return f"{v:.2f}F"


def write_look(elders):
    """CapitalCommonerLook: tables both sides use."""
    def arr(rows):
        return ",\n".join("        {" + ", ".join(jf(v) for v in row) + "}" for row in rows)
    adult = [[*r, *l] for _, r, l in ADULT_POSES]
    child = [[*r, *l] for _, r, l in CHILD_POSES]
    el = ",\n".join("        {" + ", ".join("true" if e else "false" for e in row) + "}" for row in elders)
    names = ", ".join(f'"{n}"' for n, _, _ in ADULT_POSES)
    src = f"""package com.mechanical.capital;

/**
 * GENERATED by scripts/gen_capital_commoners.py. Do not edit. What the server and the client share about the common folk's
 * looks: the skins per group and tier, which are elders, the builds (height and width scale) and the idle poses.
 */
public final class CapitalCommonerLook {{
    public static final int PER_TIER = {PER_TIER}, TIERS = {TIERS}, SKINS = PER_TIER * TIERS, BUILDS = {len(BUILDS)}, POSES = {len(ADULT_POSES)};
    /** Plain skins n 0..7, weathered (harbour) 8..9, elders 10..11 (men and women only; the children's are plain). */
    public static final int WEATHERED = 8, ELDERLY = 10;
    /** Per build: height scale, width scale. */
    public static final float[][] BUILD = {{
{arr([list(b) for b in BUILDS])}
    }};
    /** Per group (man, woman, boy, girl): its height factor. */
    public static final float[] BASE_H = {{{", ".join(jf(v) for v in BASE_H)}}};
    /** Per group, per skin: an elder (stoops, walks slowly). */
    public static final boolean[][] ELDER = {{
{el}
    }};
    /** Adult idle poses ({names}): right arm xyz, left arm xyz. */
    public static final float[][] ADULT_POSE = {{
{arr(adult)}
    }};
    /** The children's idle poses: right arm xyz, left arm xyz. */
    public static final float[][] CHILD_POSE = {{
{arr(child)}
    }};

    private CapitalCommonerLook() {{}}
}}
"""
    (JAVA_SERVER / "CapitalCommonerLook.java").write_text(src, encoding="utf-8")


def write_all():
    methods_parts, uv_all, elders = [], {}, []
    out_dir = A / "textures/entity/capital/commoner"
    out_dir.mkdir(parents=True, exist_ok=True)
    imgs = {}
    for g in range(4):
        row = []
        m0, uv = uv_for(g)
        for k in ("hair", "head"):
            pass
        for s in range(PER_TIER * TIERS):
            S = make_spec(g, s)
            row.append(S["elder"])
            m = build(g, S)
            img = paint(m.parts, uv, SIZE, K)
            small = img.quantize(colors=128, method=Image.Quantize.FASTOCTREE, dither=Image.Dither.NONE).convert("RGBA")  # a quarter of the bytes
            assert {a for *_, a in small.getdata()} <= {0, 255}, "quantizing made a texel half transparent"
            small.save(out_dir / f"{GROUPS[g]}_{s}.png", optimize=True)
            imgs[(g, s)] = (m, uv, img)
        elders.append(row)
        for part in gparts_to_java(g, m0):
            methods_parts.append(part)
        uv_all.update({PREFIX[g] + k: v for k, v in uv.items()})
    meth = java_method("commoner", methods_parts, uv_all, SIZE)
    write_java(JAVA / "CapitalCommonerGeometry.java", "com.mechanical.client.capital", "CapitalCommonerGeometry", "scripts/gen_capital_commoners.py", [meth])
    write_look(elders)
    egg(A / "textures/item/capital_commoner_spawn_egg.png")
    (A / "items/capital_commoner_spawn_egg.json").write_text(
        '{\n  "model": {\n    "type": "minecraft:model",\n    "model": "mechanical:item/capital_commoner_spawn_egg"\n  }\n}\n', encoding="utf-8")
    (A / "models/item/capital_commoner_spawn_egg.json").write_text(
        '{\n  "parent": "minecraft:item/generated",\n  "textures": {\n    "layer0": "mechanical:item/capital_commoner_spawn_egg"\n  }\n}\n', encoding="utf-8")
    return imgs


# ------------------------------------------------------------------------------------------------ previews
def pose_for(group, idle, phase, walk, spec, t=0.0, sit=False):
    """The preview pose (critter_paint.world: {part: (dpivot, drot)}) like CapitalCommonerModel."""
    kid = group >= 2
    pr = (CHILD_POSES if kid else ADULT_POSES)[idle]
    mv = {}
    swing = math.cos(phase) * walk
    mv["right_leg"] = ((0, 0, 0), (swing * 0.9, 0, 0))
    mv["left_leg"] = ((0, 0, 0), (-swing * 0.9, 0, 0))
    ra, la = list(pr[1]), list(pr[2])
    if walk > 0.05:
        ra = [-swing * 0.7, 0, 0.05]
        la = [swing * 0.7, 0, -0.05]
    elder = spec["elder"]
    lean = 0.28 if elder else (0.05 if walk > 0.05 else 0.0)
    mv["body"] = ((0, abs(swing) * 0.5, 0), (lean, 0, 0))
    mv["right_arm"] = ((0, 0, 0), tuple(ra))
    mv["left_arm"] = ((0, 0, 0), tuple(la))
    mv["head"] = ((0, 0, 0), (-lean * 0.7 + (0.12 if elder else 0), 0, 0))
    return mv


def preview_models(g, s_idx, pose=None, scale=True):
    S = make_spec(g, s_idx)
    m = build(g, S)
    uv = pack(m.parts, *SIZE)
    img = paint(m.parts, uv, SIZE, K)
    return S, m, uv, img


def render_person(g, s_idx, bld, yaw, pose, px=7.0, cell=(190, 300), pitch=0.12, bg=None, centre=None):
    import numpy as np
    from model_preview import texels, view
    S, m, uv, img = preview_models(g, s_idx)
    pos, nrm, col, two = texels(m.parts, uv, K, img, None, pose)
    hs, ws = BUILDS[bld]
    hs *= BASE_H[g] if g < 2 else 1.0
    feet = np.array([0.0, 24.0, 0.0])
    pos = feet + (pos - feet) * np.array([ws, hs, ws])
    centre = np.array([0.0, 8.0, 0.0]) if centre is None else centre
    return view(pos, nrm, col, two, yaw, pitch, px, cell, K, centre)


def previews(d):
    d.mkdir(parents=True, exist_ok=True)
    rng = random.Random(5)
    # a street-like crowd of 40
    people = []
    tiers_cycle = [0, 1, 1, 2, 0, 1, 2, 1]
    for k in range(40):
        g = [0, 1, 0, 1, 2, 3, 0, 1][k % 8] if k % 5 else rng.randrange(4)
        t = tiers_cycle[(k * 3) % 8]
        n = rng.randrange(12)
        people.append((g, t * PER_TIER + n, rng.randrange(8), rng.uniform(-0.6, 0.6), rng.randrange(8), rng.random() < 0.3))
    cellw, cellh = 118, 250
    px = 5.8
    cols = 20
    W, H = cols * cellw, 2 * cellh + 60
    canvas = Image.new("RGB", (W, H), (96, 90, 84))
    dr = ImageDraw.Draw(canvas)
    for r in range(2):
        y0 = r * cellh + 30
        for x in range(0, W, 60):  # cobbles
            for yy in range(y0 + cellh - 40, y0 + cellh, 20):
                dr.rectangle((x + (yy // 20 % 2) * 30, yy, x + (yy // 20 % 2) * 30 + 56, yy + 17), fill=(110 + (x * 7 + yy) % 14, 104 + (x + yy * 3) % 12, 96))
    import numpy as np
    for k, (g, sk, bld, yaw, idle, walking) in enumerate(people):
        S = make_spec(g, sk)
        pose = pose_for(g, idle, rng.uniform(0, 6), 0.6 if walking else 0.0, S)
        im = render_person(g, sk, bld, yaw, pose, px, (cellw, cellh), 0.1)
        r, c = divmod(k, cols)
        # make the dark background of the cell transparent
        arr = np.asarray(im)
        mask = (np.abs(arr.astype(int) - np.array([34, 14, 18])).sum(2) > 6)
        piece = Image.fromarray(arr)
        canvas.paste(piece, (c * cellw, r * cellh + 30), Image.fromarray((mask * 255).astype("uint8")))
        # a guard silhouette in front of person 20 and 39 for scale
    for gx, r in ((int(cols * cellw * 0.5) - 20, 0), (int(cols * cellw * 0.9), 1)):
        blk = 2.1 / 1.85 * 32 * px * 0.925  # 2.1 blocks tall in the same scale (adult 1.85 blocks = 32 units at base 1.0)
        y1 = r * cellh + 30 + cellh - 30 - 8 * px * 0 - 0
        top = y1 - int(2.1 / 1.85 * 32 * px)
        dr.rectangle((gx, top + 16, gx + int(9 * px), y1 - 0), fill=(30, 30, 44))
        dr.rectangle((gx + int(2.3 * px), top, gx + int(6.7 * px), top + 22), fill=(30, 30, 44))
        dr.rectangle((gx + int(3.5 * px), top - 8, gx + int(5.5 * px), top), fill=(44, 44, 80))
        dr.text((gx, top - 20), "guard 2.1", fill=(240, 240, 240))
    canvas.save(d / "crowd_montage.png")
    # sheets per group: 12 skins per tier, three tiers
    for g in range(4):
        cw, ch = 110, 230
        sheet = Image.new("RGB", (12 * cw, 3 * ch), (40, 36, 36))
        for s in range(36):
            S = make_spec(g, s)
            pose = pose_for(g, s % 8, 0, 0, S)
            im = render_person(g, s, (s * 3) % 8, 0.5 if s % 2 else -0.4, pose, 6.0 if g < 2 else 7.0, (cw, ch), 0.1)
            sheet.paste(im, ((s % 12) * cw, (s // 12) * ch))
        sheet.save(d / f"sheet_{GROUPS[g]}.png")
    # close-ups of faces: head only, four groups x 6
    from model_preview import texels, view
    cells = []
    for g in range(4):
        for s in (2, 5, 9, 13, 19, 22, 26, 30, 34, 35)[:8]:
            S, m, uv, img = preview_models(g, s)
            pos, nrm, col, two = texels([p for p in m.parts if p["name"] in ("head", "bun", "right_pig", "left_pig", "body")], uv, K, img, None,
                                        {"body": ((0, 0, 0), (0, 0, 0))})
            hd = [p for p in m.parts if p["name"] in ("head", "bun", "right_pig", "left_pig", "collar")]
            pos, nrm, col, two = texels(m.parts, uv, K, img, None, None)
            neck = -12 if g < 2 else -7
            body_y = 12 if g < 2 else 18
            cy = body_y + neck - 4
            keep = (pos[:, 1] < body_y + neck + 4)
            pos, nrm, col, two = pos[keep], nrm[keep], col[keep], two[keep]
            cells.append(view(pos, nrm, col, two, 0.45, 0.1, 17, (190, 190), K, np.array([0.0, cy, 0.0])))
    per = 8
    sheetf = Image.new("RGB", (per * 190, 4 * 190), (30, 20, 20))
    for i, im in enumerate(cells):
        sheetf.paste(im, ((i % per) * 190, (i // per) * 190))
    sheetf.save(d / "faces_closeup.png")
    # front-on faces: the real texels of head, hair, crown and brim, flat, enlarged
    sheetf = Image.new("RGB", (8 * 224, 4 * 192), (30, 20, 20))
    for g in range(4):
        for ci, s in enumerate((0, 7, 11, 12, 17, 23, 25, 33)):
            S, m, uv, img = preview_models(g, s)
            canvas = Image.new("RGBA", (28, 24), (60, 46, 44, 255))

            def front(key, w, hh, d, x0, y0):
                u, v = uv[key]
                tile = img.crop((round((u + d) * K), round((v + d) * K), round((u + d + w) * K), round((v + d + hh) * K)))
                canvas.alpha_composite(tile, (round((x0 + 7) * K), round((y0 + 11) * K)))
            front("head.0", 8, 8, 8, -4, -8)
            front("head.1", 9, 9, 9, -4.5, -8.5)
            front("head.2", 10, 4, 10, -5, -10)
            front("head.3", 14, 0.5, 14, -7, -6.5)
            sheetf.paste(canvas.resize((224, 192), Image.NEAREST).convert("RGB"), (ci * 224, g * 192))
    sheetf.save(d / "faces_front.png")
    # idle and walk strips
    for g in range(4):
        strip = Image.new("RGB", (8 * 150, 2 * 260), (40, 36, 36))
        sk = 5 + (g * 12 if False else 12)
        for i in range(8):
            S = make_spec(g, sk)
            im = render_person(g, sk, 0, 0.6, pose_for(g, i, 0, 0, S), 7.5 if g < 2 else 8.5, (150, 260), 0.1)
            strip.paste(im, (i * 150, 0))
            im = render_person(g, sk, 0, 0.9, pose_for(g, 0, i * math.pi / 4, 0.8, S), 7.5 if g < 2 else 8.5, (150, 260), 0.1)
            strip.paste(im, (i * 150, 260))
        strip.save(d / f"strip_{GROUPS[g]}.png")


def distinct_report(imgs):
    for g in range(4):
        seen = {}
        for s in range(36):
            seen.setdefault(imgs[(g, s)][2].tobytes(), []).append(s)
        dup = [v for v in seen.values() if len(v) > 1]
        print(f"{GROUPS[g]:6s} {len(seen)} distinct of 36 skins" + (f", duplicates {dup}" if dup else ""))


def main():
    pv = Path(sys.argv[sys.argv.index("--preview") + 1]) if "--preview" in sys.argv else None
    imgs = write_all()
    distinct_report(imgs)
    for g in range(4):
        m, uv = uv_for(g)
        print(GROUPS[g], "parts", len(m.parts), "uv rows used", max(v[1] for v in uv.values()))
    if pv:
        previews(pv)


if __name__ == "__main__":
    main()
