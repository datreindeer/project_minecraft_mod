"""The fisher family (people/FisherFolk.java): the Fisherman, his Wife and the Child, one layer with three body sets (parts
prefixed f_, w_, c_) and three skins. Writes client/people/FisherGeometry.java and textures/entity/fisher_folk_0|1|2.png;
the motion is client/people/FisherModel.java.
Run: python scripts/gen_fisher_art.py   (add --preview <png> for pictures of the three, --bare to leave out rod, line and net)
"""
import sys
from pathlib import Path

from box_paint import Model, h, java_method, lerp, lit, pack, paint, shade, write_java

ROOT = Path(__file__).resolve().parent.parent
SIZE = (128, 128)


def noisy(c, q, amt=0.09):
    return shade(c, 1 + (h(q.tx, q.ty, 7) - 0.5) * amt)


def D(c, q, amt=0.09, top=-6.0):
    return lit(noisy(c, q, amt), q, top=top)


def depth_t(q):
    """0 at the front of a side face, 1 at the back."""
    if q.face == "right":
        return 1 - q.i / max(1, q.fw - 1)
    return q.i / max(1, q.fw - 1)


# ============================================================ the fisherman
F_SKIN, F_SKIN_D, F_RED = (206, 150, 114), (166, 112, 84), (190, 104, 84)
GREY, GREY_D = (206, 204, 198), (146, 144, 142)
SWEAT, SWEAT_D, CREAM = (56, 90, 136), (40, 66, 104), (214, 204, 172)
OLIVE, OLIVE_D = (92, 100, 62), (66, 74, 44)
LEATH, BRASS = (88, 58, 34), (196, 160, 84)
RUBBER = (48, 40, 36)
OCHRE, OCHRE_D = (192, 146, 48), (140, 100, 32)
WOOD, WOOD_L = (124, 86, 50), (170, 130, 80)


def col_f(m, q):
    f, i, j, fw, fh = q.face, q.i, q.j, q.fw, q.fh
    front, side = f == "front", f in ("left", "right")
    d = lambda c, a=0.09: D(c, q, a)
    if m == "torso":
        if j in (2, 4):
            return d(CREAM)
        if j == 3:
            return d(CREAM if i % 4 in (1, 2) else SWEAT)
        return d(shade(SWEAT, 1.06 if (i + j) % 2 else 0.95), 0.1)
    if m == "bib":
        if j == 0:
            return d(shade(OLIVE, 1.25))
        if front and 2 <= i <= 6 and 2 <= j <= 4:
            return d(OLIVE_D if j > 2 else shade(OLIVE_D, 0.8))
        if front and i == 4 and j == 5:
            return d(BRASS)
        return d(OLIVE if (i + j) % 5 else OLIVE_D, 0.14)
    if m == "brace":
        return d(BRASS) if front and j == fh - 1 and fw > 1 else d(LEATH)
    if m == "collar":
        return d(shade(SWEAT, 1.25 if j == 0 else 1.1), 0.12)
    if m == "leg":
        if front and 4 <= j <= 6 and 1 <= i <= 2:
            return d(OLIVE_D)                                     # a patched knee
        return d(OLIVE if i % 3 else OLIVE_D, 0.14)
    if m == "boot":
        if j == 0 and not f in ("top", "bottom"):
            return d(shade(OLIVE, 1.2))                           # the folded wader top
        if f == "bottom":
            return d((30, 26, 24))
        return d(shade(RUBBER, 1.5) if (j == 1 and side) else RUBBER, 0.14)
    if m == "toe":
        return d(shade(RUBBER, 1.3), 0.14)
    if m == "sleeve":
        return d(shade(SWEAT, 1.1 if (i + j) % 2 else 0.92), 0.12)
    if m == "cuff":
        return d(SWEAT_D if j else CREAM)
    if m == "hand":
        if f == "bottom" or (front and j == fh - 1):
            return d(F_SKIN_D)
        return d(F_SKIN_D if (front and j == 0) else F_SKIN)
    if m == "face":
        if f == "front":
            if j == 0:
                return d(F_SKIN_D)                                # under the hat brim
            if j == 1:
                return d(F_SKIN_D if i in (2, 3, 4, 5) and i != 3 else F_SKIN)
            if j == 3:
                return {0: F_SKIN_D, 1: (236, 232, 222), 2: (70, 100, 128), 5: (70, 100, 128), 6: (236, 232, 222), 7: F_SKIN_D}.get(i) or d(F_SKIN)
            if j == 4:
                return d(F_RED if i in (1, 6) else F_SKIN_D if i in (0, 7) else F_SKIN)
            if j == 2:
                return d(F_SKIN_D if i in (0, 7) else F_SKIN)
            return d(GREY_D)
        if f == "top":
            return d(F_SKIN)
        if f == "bottom":
            return d(GREY_D)
        t = depth_t(q) if side else 1.0
        if j >= 4 and f != "back":
            return d(GREY if t < 0.5 else GREY_D)                  # whiskers along the jaw
        if f == "back" or t > 0.55:
            return d(GREY if h(q.tx, q.ty, 3) < 0.6 else GREY_D) if j >= 3 else d(F_SKIN_D)
        return d(F_SKIN)
    if m == "ear":
        return d(F_SKIN_D if f in ("right", "left") and i == 1 else F_SKIN)
    if m == "nose":
        return d(F_RED if (f == "front" and j == fh - 1) else F_SKIN)
    if m == "brow":
        return d(GREY_D if (i + j) % 2 else GREY, 0.16)
    if m in ("beard1", "beard2", "beard3"):
        if side and j == fh - 1 and h(q.tx, 5, 13) < 0.4:
            return None
        if m == "beard1" and front and j == 0 and 1 <= i <= fw - 2:
            return d(shade(GREY, 1.05 if i % 2 else 0.9))          # the moustache
        if m == "beard1" and front and j == 1 and 3 <= i <= 5:
            return d(F_RED if i == 4 else GREY_D)                 # the mouth in the hair
        return d(GREY if (i + j // 3) % 3 else shade(GREY, 0.86), 0.05)
    if m == "crown":
        if f == "top":
            return d(shade(OCHRE, 1.12), 0.12)
        return d(OCHRE if i % 3 else shade(OCHRE, 0.88), 0.12)
    if m == "band":
        return d(LEATH)
    if m == "brim":
        if f == "bottom":
            return d(shade(OCHRE_D, 0.85), 0.1)
        if side and h(q.tx, 1, 9) < 0.1:
            return None
        return d(shade(OCHRE, 1.06 if f == "top" else 0.95), 0.14)
    if m == "flap":
        return d(OCHRE if j < fh - 1 else OCHRE_D, 0.12)
    if m == "rod":
        return d(WOOD if (i + j) % 3 else shade(WOOD, 0.8))
    if m == "rod2":
        return d(WOOD_L)
    if m == "ring":
        return d(BRASS)
    if m == "reel":
        return d((150, 152, 158) if j else (90, 92, 98))
    if m == "line":
        return (226, 226, 216)
    if m == "bob":
        return (200, 50, 44) if j == 0 or f == "top" else (236, 232, 222)
    raise KeyError(m)


def build_f():
    m, P, B, L = kit("f_", col_f)
    for name, x in (("right_leg", -2), ("left_leg", 2)):
        P(name, None, (x, 12, 0))
        L(name, -1 if x < 0 else 1, (-2, 0, -2, 4, 12, 4), (-2.5, 7, -2.5, 5, 5, 5), (-2.5, 10, -4.5, 5, 2, 3), mat=["leg", "boot", "toe"])
    P("body", None, (0, 12, 0), (0.14, 0, 0))
    B("body", "torso", -4, -12, -2, 8, 12, 4)
    B("body", "bib", -4.5, -6, -2.5, 9, 6, 5)
    B("body", "collar", -3.5, -12.5, -3, 7, 2, 6)
    for sd in (-1, 1):                                          # braces over the shoulders, front and back
        x = -3.5 if sd < 0 else 2.5
        B("body", "brace", x, -12.5, -2.5, 1, 7, 1, mirror=sd > 0, key="brace_f")
        B("body", "brace", x, -12.5, 1.5, 1, 7, 1, mirror=sd > 0, key="brace_b")
        B("body", "brace", x, -12.5, -2.5, 1, 1, 5, mirror=sd > 0, key="brace_s")
    P("head", "body", (0, -12, -0.5), (-0.1, 0, 0))
    B("head", "face", -4, -8, -4, 8, 8, 8)
    B("head", "nose", -1, -4.5, -5.5, 2, 2, 2)
    B("head", "brow", -4, -6.5, -4.6, 3, 1, 1, key="brow")
    B("head", "brow", 1, -6.5, -4.6, 3, 1, 1, mirror=True, key="brow")
    B("head", "ear", -5, -5, -1, 1, 3, 2, key="ear")
    B("head", "ear", 4, -5, -1, 1, 3, 2, mirror=True, key="ear")
    P("beard", "head", (0, -3, -4), (-0.06, 0, 0))
    B("beard", "beard1", -4.5, 0, -0.5, 9, 5, 3)
    P("beard2", "beard", (0, 5, 1.0))
    B("beard2", "beard2", -3, 0, -1.5, 6, 4, 2)
    P("beard3", "beard2", (0, 4, 0))
    B("beard3", "beard3", -2, 0, -1, 4, 3, 1)
    P("hat", "head", (0, -8.2, 0), (-0.12, 0, 0.03))
    B("hat", "brim", -6, -0.5, -6, 12, 1, 12)
    B("hat", "crown", -4.5, -3.5, -4.5, 9, 3, 9)
    B("hat", "crown", -3.5, -4.5, -3.5, 7, 1, 7, key="crown2")
    B("hat", "band", -5, -1.5, -5, 10, 1, 10)
    P("flap", "hat", (0, 0.5, 5.5), (0.5, 0, 0))
    B("flap", "flap", -5, 0, -0.5, 10, 5, 1)
    for sd, arm, fore in ((-1, "right_arm", "right_forearm"), (1, "left_arm", "left_forearm")):
        P(arm, "body", (5.5 * sd, -10, 0))
        L(arm, sd, (-2, -2, -2, 4, 6, 4), mat=["sleeve"])
        P(fore, arm, (0, 4, 0))
        L(fore, sd, (-2, 0, -2, 4, 4, 4), (-2.5, 2, -2.5, 5, 2, 5), (-1.5, 4, -1.5, 3, 3, 3), mat=["sleeve", "cuff", "hand"])
    P("rod", "right_forearm", (0, 5.5, 0))
    B("rod", "rod", -0.5, -0.5, -11, 1, 1, 15)
    B("rod", "rod2", -0.5, -0.5, -27, 1, 1, 16)
    B("rod", "ring", -1, -1, -11.5, 2, 2, 1)
    B("rod", "reel", -1.5, 0.5, -4, 3, 2, 3)
    P("line", "rod", (0, 0, -27))
    B("line", "line", -0.5, 0, 0, 1, 24, 0)
    B("line", "line", 0, 0, -0.5, 0, 24, 1, key="line2")
    B("line", "bob", -1, 24, -1, 2, 2, 2)
    return m


# ============================================================ the wife
W_SKIN, W_SKIN_D, W_ROSE = (224, 180, 148), (190, 140, 112), (222, 138, 118)
RUST, RUST_D = (176, 90, 56), (134, 64, 40)
TEAL, TEAL_D = (46, 126, 124), (30, 92, 92)
LINEN, LINEN_D = (228, 216, 186), (190, 176, 146)
HAIR_W = (122, 78, 48)
WICKER, WICKER_D = (178, 132, 66), (122, 86, 40)
FISH, FISH_D = (150, 176, 190), (96, 124, 142)


def col_w(m, q):
    f, i, j, fw, fh = q.face, q.i, q.j, q.fw, q.fh
    front, side = f == "front", f in ("left", "right")
    d = lambda c, a=0.09: D(c, q, a)
    if m == "torso":
        if front and i in (3, 4):
            return d(LINEN if j % 2 == 0 else RUST_D)           # lacing
        return d(RUST if (i + j) % 6 else RUST_D, 0.12)
    if m == "belt":
        return d(LEATH if (i + j) % 2 else shade(LEATH, 0.8))
    if m in ("skirt", "hem"):
        if m == "hem" and f not in ("top",) and j == fh - 1:
            return d(RUST_D) if i % 2 else d(shade(RUST_D, 0.8))
        if f == "bottom":
            return d(RUST_D)
        return d(RUST if (i + j // 2) % 4 else shade(RUST, 0.9), 0.12)
    if m in ("apron", "apron2"):
        if front and m == "apron2" and 1 <= i <= 5 and j == 2:
            return d(LINEN_D)                                   # a stitched line
        if m == "apron2" and j == fh - 1:
            return d(TEAL) if front else d(LINEN_D)             # a teal hem
        return d(LINEN if (i * 3 + j) % 7 else LINEN_D, 0.12)
    if m == "strap":
        return d(LINEN)
    if m == "knot":
        return d(LINEN)
    if m == "leg":
        return d((196, 184, 160) if (i + j) % 2 else (176, 164, 140))
    if m == "boot":
        return d(LEATH if j else shade(LEATH, 1.3))
    if m == "toe":
        return d(shade(LEATH, 1.2))
    if m == "sleeve":
        return d(RUST if (i + j) % 5 else RUST_D, 0.12)
    if m == "cuff":
        return d(shade(RUST, 1.15) if j else RUST_D)            # sleeves rolled to the elbow
    if m == "arm":
        return d(W_SKIN)
    if m == "hand":
        return d(W_SKIN_D if f == "bottom" else W_SKIN)
    if m == "face":
        if f == "front":
            if j == 0:
                return d(TEAL_D)                                  # the scarf's edge
            if j == 1:
                return d(W_SKIN_D if i in (0, 7) else W_SKIN)
            if j == 2:
                return d(HAIR_W) if i in (1, 2, 5, 6) else d(W_SKIN)       # brows
            if j == 3:
                return {1: (252, 248, 240), 2: (70, 110, 92), 5: (70, 110, 92), 6: (252, 248, 240)}.get(i) or d(W_SKIN)
            if j == 4:
                return d(W_ROSE if i in (1, 6) else W_SKIN)
            if j == 5:
                return d(W_ROSE if i in (1, 6) else W_SKIN, 0.05)
            if j == 6:
                return d((200, 90, 84)) if i in (3, 4) else d(W_SKIN_D if i in (2, 5) else W_SKIN)
            return d(W_SKIN)
        if f == "top":
            return d(TEAL)
        if f == "bottom":
            return d(W_SKIN_D)
        return d(HAIR_W if (f == "back" and j >= 5) else TEAL if j <= 2 else W_SKIN)
    if m == "ear":
        return d(W_SKIN_D if f in ("right", "left") and i == 1 else W_SKIN)
    if m == "nose":
        return d(W_ROSE if (f == "front" and j == fh - 1) else W_SKIN)
    if m == "scarf":
        if side and j == fh - 1 and h(q.tx, 5, 13) < 0.3:
            return None
        return d(TEAL if (i + j) % 4 else TEAL_D, 0.14)
    if m == "lappet":
        return d(TEAL if (i + j) % 3 else TEAL_D, 0.14)
    if m == "scarfknot":
        return d(TEAL_D)
    if m == "tail":
        return d(TEAL, 0.14)
    if m == "hair":
        return d(HAIR_W if (i + j) % 3 else shade(HAIR_W, 0.75), 0.16)
    if m in ("braid1", "braid2", "braid3"):
        return d(HAIR_W if (j + (i % 2)) % 2 else shade(HAIR_W, 0.7), 0.1) if m != "braid3" or j < fh - 1 else d(TEAL)
    if m == "basket":
        if f == "top":
            return d(WICKER_D, 0.2)
        return d(WICKER if (i + j) % 2 else WICKER_D, 0.12)
    if m == "rim":
        return d(shade(WICKER, 1.15 if (i + j) % 2 else 0.9), 0.1)
    if m == "handle":
        return d(WICKER_D if (i + j) % 2 else shade(WICKER_D, 0.8))
    if m == "fish":
        if f == "front" and j == 0 and i == 0:
            return (20, 20, 24)                                  # the eye
        return d(FISH if j < fh - 2 else shade(FISH_D, 1.2) if f in ("front", "back") else FISH_D)
    if m == "fintail":
        return d(FISH_D)
    raise KeyError(m)


def build_w():
    m, P, B, L = kit("w_", col_w)
    for name, x in (("right_leg", -1.5), ("left_leg", 1.5)):
        P(name, None, (x, 12, 0))
        L(name, -1 if x < 0 else 1, (-1.5, 0, -1.5, 3, 12, 3), (-2, 8, -2, 4, 4, 4), (-2, 10, -3.5, 4, 2, 2), mat=["leg", "boot", "toe"])
    P("body", None, (0, 12, 0))
    B("body", "torso", -3.5, -12, -2, 7, 12, 4)
    B("body", "belt", -4, -2, -2.5, 8, 2, 5)
    B("body", "apron", -3, -9, -2.5, 6, 7, 1, key="bib")
    B("body", "strap", -2.5, -12.5, -2.5, 1, 4, 1, key="strap")
    B("body", "strap", 1.5, -12.5, -2.5, 1, 4, 1, key="strap", mirror=True)
    B("body", "knot", -1, -2.5, 2, 2, 2, 1, key="bow")
    P("skirt", "body", (0, 0, 0))
    B("skirt", "skirt", -4.5, 0, -2.5, 9, 5, 5)
    B("skirt", "apron", -3.5, 0, -3, 7, 5, 1, key="apr1")
    P("hem", "skirt", (0, 5, 0))
    B("hem", "hem", -5.5, 0, -3.5, 11, 6, 7)
    B("hem", "apron2", -3.5, 0, -4, 7, 5, 1, key="apr2")
    P("head", "body", (0, -12, 0))
    B("head", "face", -4, -8, -4, 8, 8, 8)
    B("head", "nose", -1, -3.5, -5, 2, 2, 1)
    B("head", "ear", -5, -4, -1, 1, 2, 2, key="ear")
    B("head", "ear", 4, -4, -1, 1, 2, 2, mirror=True, key="ear")
    B("head", "scarf", -4.5, -8.5, -4.5, 9, 3, 9)
    B("head", "lappet", -4.5, -5.5, 0.5, 1, 4, 4, key="lap")
    B("head", "lappet", 3.5, -5.5, 0.5, 1, 4, 4, mirror=True, key="lap")
    B("head", "hair", -4, -5.5, 4, 8, 6, 1, key="hairb")
    P("knot", "head", (0, -7, 4.5))
    B("knot", "scarfknot", -2, -1.5, 0, 4, 3, 2)
    P("tail1", "knot", (-1, 0, 1.5), (0.3, 0, 0.3))
    B("tail1", "tail", -1, 0, -0.5, 2, 5, 1, key="tail")
    P("tail2", "knot", (1, 0, 1.5), (0.4, 0, -0.35))
    B("tail2", "tail", -1, 0, -0.5, 2, 4, 1, key="tail")
    P("braid", "body", (0, -7.5, 2.5), (0.05, 0, 0))
    B("braid", "braid1", -1.5, 0, 0, 3, 4, 2)
    P("braid2", "braid", (0, 4, 1))
    B("braid2", "braid2", -1.5, 0, -1, 3, 4, 2)
    P("braid3", "braid2", (0, 4, 0))
    B("braid3", "braid3", -1, 0, -0.5, 2, 4, 1)
    for sd, arm, fore in ((-1, "right_arm", "right_forearm"), (1, "left_arm", "left_forearm")):
        P(arm, "body", (5 * sd, -10, 0))
        L(arm, sd, (-1.5, -2, -1.5, 3, 6, 3), mat=["sleeve"])
        P(fore, arm, (0, 4, 0))
        L(fore, sd, (-1.5, 0, -1.5, 3, 4, 3), (-2, -0.5, -2, 4, 2, 4), (-1, 4, -1, 2, 3, 2), mat=["arm", "cuff", "hand"])
    # the basket on her right hip, her hand through the handle
    P("basket", "body", (-8, 3, 0), (0, 0, -0.05))
    B("basket", "basket", -2.5, 0, -3.5, 5, 5, 7)
    B("basket", "rim", -3, -0.5, -4, 6, 1, 8)
    B("basket", "handle", -2.5, -5.5, -0.5, 1, 5, 1, key="post")
    B("basket", "handle", 1.5, -5.5, -0.5, 1, 5, 1, key="post")
    B("basket", "handle", -2.5, -6.5, -0.5, 5, 1, 1, key="arc")
    P("fishA", "basket", (-1, 0, -1.5), (0.1, 0, 0.35))
    B("fishA", "fish", -1, -5, -0.5, 2, 5, 1)
    B("fishA", "fintail", -1.5, -7, -0.5, 3, 2, 1, key="fin")
    P("fishB", "basket", (1, 0, 1.5), (-0.15, 0, -0.3))
    B("fishB", "fish", -1, -5, -0.5, 2, 5, 1, key="fish2")
    B("fishB", "fintail", -1.5, -7, -0.5, 3, 2, 1, key="fin2")
    return m


# ============================================================ the child
C_SKIN, C_SKIN_D, C_ROSE = (234, 188, 152), (206, 152, 122), (232, 142, 120)
TUNIC, TUNIC_D = (104, 138, 66), (76, 106, 48)
SHORTS, SHORTS_D = (110, 78, 50), (80, 56, 36)
STRAW, STRAW_D, RED = (230, 198, 108), (190, 154, 70), (180, 46, 42)
HAIR_C = (146, 96, 54)
THREAD = (158, 138, 96)


def col_c(m, q):
    f, i, j, fw, fh = q.face, q.i, q.j, q.fw, q.fh
    front, side = f == "front", f in ("left", "right")
    d = lambda c, a=0.09: D(c, q, a)
    if m == "torso":
        if j == fh - 1:
            return d(ROPE)
        return d(TUNIC if (i + j) % 4 else TUNIC_D, 0.14)
    if m == "hemt":
        return d(TUNIC_D if j == fh - 1 and i % 2 else TUNIC, 0.14)
    if m == "leg":
        return d(C_SKIN if not (front and j == 3 and i == 1) else C_SKIN_D, 0.1)   # a scraped knee
    if m == "shorts":
        return d(SHORTS if (i + j) % 5 else SHORTS_D, 0.14)
    if m == "foot":
        return d(C_SKIN_D if f == "bottom" else C_SKIN)
    if m == "sleeve":
        return d(TUNIC if (i + j) % 3 else TUNIC_D, 0.14)
    if m in ("arm", "hand"):
        return d(C_SKIN_D if f == "bottom" else C_SKIN)
    if m == "face":
        if f == "front":
            if j == 0:
                return d(C_SKIN_D)
            if j == 3:
                return d(HAIR_C) if i in (1, 2, 6, 7) else d(C_SKIN)
            if j in (4, 5):                                       # big eyes, 2 wide, with a glint
                eye = {1: 0, 2: 1, 6: 1, 7: 0}.get(i)          # 1 = the inner column, with the pupil
                if eye is not None:
                    if eye == 0:
                        return (250, 250, 246)
                    return (84, 126, 168) if j == 4 else (34, 38, 54)
                return d(C_ROSE if (j == 5 and i in (0, 8)) else C_SKIN)
            if j == 6:
                return d(C_SKIN_D if h(q.tx, q.ty, 21) < 0.25 and i in (2, 3, 5, 6) else C_SKIN, 0.12)      # freckles
            if j == 7:
                return d((200, 88, 80)) if i in (3, 4, 5) else d(C_ROSE if i in (1, 7) else C_SKIN)
            return d(C_SKIN)
        if f == "top":
            return d(HAIR_C)
        if f == "bottom":
            return d(C_SKIN_D)
        return d(HAIR_C if (f == "back" and j <= 4) else C_SKIN)
    if m == "ear":
        return d(C_SKIN_D if f in ("right", "left") and i == 1 else C_SKIN)
    if m == "nose":
        return d(C_ROSE if (f == "front" and j == fh - 1) else C_SKIN)
    if m in ("hair", "fringe", "tuft"):
        return d(HAIR_C if (i + j) % 3 else shade(HAIR_C, 0.78), 0.16)
    if m == "crown":
        return d(STRAW if (i + j) % 2 else shade(STRAW, 0.93), 0.08)
    if m == "band":
        return d(RED)
    if m == "brim":
        if side and h(q.tx, 2, 5) < 0.15:
            return None
        return d(STRAW if (i + j) % 2 else shade(STRAW, 0.93), 0.08) if f != "bottom" else d(STRAW_D, 0.12)
    if m == "pole":
        return d(WOOD if (i + j) % 3 else shade(WOOD, 0.8))
    if m == "frame":
        return d(WOOD_L)
    if m == "mesh":
        return d(THREAD) if f != "top" and (i % 2 == 0 or j % 2 == 0) else None
    raise KeyError(m)


ROPE = (188, 160, 104)


def build_c():
    m, P, B, L = kit("c_", col_c)
    for name, x in (("right_leg", -1.75), ("left_leg", 1.75)):
        P(name, None, (x, 19, 0))
        L(name, -1 if x < 0 else 1, (-1.5, 0, -1.5, 3, 5, 3), (-2, 0, -2, 4, 3, 4), (-1.5, 4, -3, 3, 1, 5), mat=["leg", "shorts", "foot"])
    P("body", None, (0, 19, 0))
    B("body", "torso", -3, -6, -1.5, 6, 6, 3)
    B("body", "hemt", -3.5, -0.5, -2, 7, 2, 4)
    P("head", "body", (0, -6, 0), (0.04, 0, 0))
    B("head", "face", -4.5, -9, -4.5, 9, 9, 9)
    B("head", "nose", -1, -4, -5.5, 2, 2, 1)
    B("head", "ear", -5.5, -5, -1, 1, 2, 2, key="ear")
    B("head", "ear", 4.5, -5, -1, 1, 2, 2, mirror=True, key="ear")
    B("head", "hair", -5, -8, -3, 10, 4, 8)
    B("head", "fringe", -4.5, -9.5, -5, 9, 2, 1)
    B("head", "tuft", -2, -4, 4.5, 4, 3, 1)
    P("hat", "head", (0, -8.5, 0), (-0.03, 0, 0.06))
    B("hat", "brim", -7, -0.5, -7, 14, 1, 14)
    B("hat", "crown", -5, -4.5, -5, 10, 4, 10)
    B("hat", "band", -5.5, -2.5, -5.5, 11, 1, 11)
    for sd, arm, fore in ((-1, "right_arm", "right_forearm"), (1, "left_arm", "left_forearm")):
        P(arm, "body", (4.5 * sd, -5, 0))
        L(arm, sd, (-1.5, -1, -1.5, 3, 3, 3), mat=["sleeve"])
        P(fore, arm, (0, 2, 0))
        L(fore, sd, (-1.5, 0, -1.5, 3, 4, 3), mat=["arm"])
    # the hand net: a pole with a hoop on its end and a bag of mesh
    P("net", "left_forearm", (0, 3.5, 0))
    B("net", "pole", -0.5, -0.5, -14, 1, 1, 17)
    B("net", "frame", -3.5, -0.5, -21, 7, 1, 1, key="fr1")
    B("net", "frame", -3.5, -0.5, -15, 7, 1, 1, key="fr2")
    B("net", "frame", -3.5, -0.5, -21, 1, 1, 7, key="fr3")
    B("net", "frame", 2.5, -0.5, -21, 1, 1, 7, key="fr4")
    B("net", "mesh", -2.5, 0.5, -20, 5, 4, 5)
    return m


def kit(prefix, colour):
    m = Model(prefix, SIZE, 1, colour)

    def P(n, par, piv, rot=(0, 0, 0)):
        m.part(prefix + n, prefix + par if par else None, piv, rot)

    def B(pn, mat, *a, key=None, **kw):
        m.box(prefix + pn, mat, *a, key=prefix + key if key else None, **kw)

    def L(n, side, *boxes, mat):
        m.limb(prefix + n, side, *boxes, mat=mat)

    return m, P, B, L


KINDS = ((build_f, "Fisherman"), (build_w, "Wife"), (build_c, "Child"))


def main():
    models, uvs, imgs = [], {}, []
    for build, _ in KINDS:
        m = build()
        uv = pack(m.parts, *SIZE)
        models.append(m)
        uvs.update(uv)
        imgs.append(paint(m.parts, uv, SIZE))
    parts = [p for m in models for p in m.parts]
    write_java(ROOT / "src/main/java/com/mechanical/client/people/FisherGeometry.java", "com.mechanical.client.people", "FisherGeometry",
               "scripts/gen_fisher_art.py", [java_method("fisherFolk", parts, uvs, SIZE)])
    out = ROOT / "src/main/resources/assets/mechanical/textures/entity"
    for k, img in enumerate(imgs):
        img.save(out / f"fisher_folk_{k}.png")
    if "--preview" in sys.argv:
        from PIL import Image
        from model_preview import preview
        path = Path(sys.argv[sys.argv.index("--preview") + 1])
        rows = []
        for k, (m, (_, title)) in enumerate(zip(models, KINDS)):
            keep = [p for p in m.parts if p["name"][2:] not in ("rod", "line", "net")] if "--bare" in sys.argv else m.parts
            preview(keep, uvs, SIZE, imgs[k], Image.new("RGBA", SIZE), path.with_name(f"{path.stem}_{k}.png"), title=title, cell=(520, 700))
            rows.append(Image.open(path.with_name(f"{path.stem}_{k}.png")))
        sheet = Image.new("RGB", (rows[0].width, sum(r.height for r in rows)))
        y = 0
        for r in rows:
            sheet.paste(r, (0, y))
            y += r.height
        sheet.save(path)

main()
