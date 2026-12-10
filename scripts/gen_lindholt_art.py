"""The folk of Lindholt (people/LindholtFolk.java, docs/wardens-clearing-plan.md §9): hunter-gatherers of The Warded Wood, a
people who have lived in the old forest for generations. One layer with four body sets (parts prefixed h_ the hunter, g_ the
gatherer, k_ the child, e_ Old Aldric) and a few skins per kind (hair, cloth and fur differ from family to family). Writes
client/people/LindholtGeometry.java and textures/entity/lindholt/<kind>_<look>.png; the motion is client/people/LindholtModel.java.
Built like gen_fisher_art.py. Their look: undyed wool and hide, fur at the collar and the boots, bark-brown, moss and
lingonberry red, bone and flint; nothing a town would sell.
Run: python scripts/gen_lindholt_art.py   (add --preview <png> for pictures of every skin)
"""
import sys
from pathlib import Path

from box_paint import Model, h, java_method, lit, pack, paint, shade, write_java

ROOT = Path(__file__).resolve().parent.parent
SIZE = (128, 128)
PAL = {}          # the palette being painted (one look of one kind)


def noisy(c, q, amt=0.09):
    return shade(c, 1 + (h(q.tx, q.ty, 7) - 0.5) * amt)


def D(c, q, amt=0.09, top=-6.0):
    return lit(noisy(c, q, amt), q, top=top)


def depth_t(q):
    if q.face == "right":
        return 1 - q.i / max(1, q.fw - 1)
    return q.i / max(1, q.fw - 1)


def fur(q, base, dark, light):
    """Short tufted fur: dark roots in a broken pattern, light tips."""
    n = h(q.tx * 3, q.ty * 2, 41)
    c = light if n > 0.78 else dark if n < 0.3 else base
    return D(c, q, 0.06)


BONE, FLINT, FLINT_L = (226, 214, 184), (70, 66, 72), (124, 118, 126)
WOOD, WOOD_D, WOOD_L = (120, 84, 50), (84, 58, 34), (156, 116, 72)
SINEW = (196, 170, 120)
EYE_W = (240, 236, 226)


def face(q, skin, skin_d, rose, eye, hair, brow, top_hair=True, beard=None, scarf=None, kid=False):
    """A face front with real eyes (white, iris, a darker lid above), brows, cheeks and a mouth; hair round the sides and back."""
    f, i, j, fw, fh = q.face, q.i, q.j, q.fw, q.fh
    d = lambda c, a=0.09: D(c, q, a)
    if f == "front":
        top = 1 if not kid else 3
        if scarf and j == 0:
            return d(scarf)
        if j < top:
            return d(hair if top_hair else skin_d)
        ex = (1, 2, 5, 6) if not kid else (1, 2, 6, 7)
        if j == top + (0 if not kid else 0) and not kid:
            return d(brow) if i in (1, 2, 5, 6) else d(skin)
        if kid and j == 3:
            return d(hair) if i in (1, 2, 6, 7) else d(skin)
        row = top + 2 if not kid else 4
        if j == row - 1 and not kid:
            return d(shade(skin_d, 0.9) if i in ex else skin)        # the lids
        if j == row or (kid and j == row + 1):
            inner = {ex[0]: 0, ex[1]: 1, ex[2]: 1, ex[3]: 0}.get(i)
            if inner is not None:
                if inner == 0:
                    return EYE_W
                return eye if (not kid or j == row) else (34, 38, 54)
            return d(skin_d if i in (0, fw - 1) else skin)
        mouth = row + 2 if not kid else 7
        if beard and j >= row + 1:
            # whiskers on the cheeks and jaw, the mouth a dark line in them
            if j == mouth and 3 <= i <= fw - 4:
                return d(shade(beard, 0.55))
            if j > row + 1 or i in (0, 1, fw - 2, fw - 1):
                return d(beard if h(q.tx, q.ty, 5) > 0.2 else shade(beard, 0.85), 0.05)
            return d(rose if i in (1, fw - 2) else skin)
        if j == mouth:
            return d((170, 84, 74)) if 3 <= i <= fw - 4 else d(skin)
        if j == row + 1:
            return d(rose if i in (1, fw - 2) else skin)
        return d(skin_d if i in (0, fw - 1) else skin)
    if f == "top":
        return d(hair if top_hair else skin)
    if f == "bottom":
        return d(beard or skin_d)
    t = depth_t(q) if f in ("left", "right") else 1.0
    if scarf and j <= 2:
        return d(scarf)
    if beard and j >= 4 and f != "back" and t < 0.55:
        return d(beard)
    if f == "back" or t > 0.45 or j <= 1:
        return d(hair if h(q.tx, q.ty, 3) < 0.75 else shade(hair, 0.8))
    return d(skin)


# ============================================================ the hunter
HUNTERS = [
    dict(skin=(198, 146, 108), skin_d=(160, 110, 80), rose=(186, 112, 90), eye=(78, 104, 70), hair=(86, 56, 34), beard=(98, 64, 38),
         hide=(150, 112, 74), hide_d=(112, 80, 50), fur=(110, 78, 50), fur_d=(70, 48, 30), fur_l=(160, 124, 86), wool=(122, 110, 88)),
    dict(skin=(214, 166, 128), skin_d=(176, 128, 96), rose=(200, 124, 100), eye=(70, 98, 128), hair=(196, 160, 96), beard=(184, 146, 84),
         hide=(128, 96, 66), hide_d=(94, 68, 44), fur=(128, 126, 122), fur_d=(84, 82, 80), fur_l=(186, 184, 178), wool=(86, 96, 70)),
    dict(skin=(190, 138, 102), skin_d=(150, 104, 74), rose=(176, 104, 84), eye=(92, 72, 50), hair=(140, 66, 36), beard=(150, 74, 40),
         hide=(166, 128, 86), hide_d=(126, 92, 58), fur=(170, 92, 46), fur_d=(110, 56, 28), fur_l=(226, 206, 180), wool=(132, 62, 50)),
]


def col_h(m, q):
    P = PAL
    f, i, j, fw, fh = q.face, q.i, q.j, q.fw, q.fh
    front, side = f == "front", f in ("left", "right")
    d = lambda c, a=0.09: D(c, q, a)
    if m == "torso":   # a hide tunic, laced at the neck, a seam down each side
        if front and i in (3, 4) and j <= 3:
            return d(SINEW if j % 2 == 0 else shade(P["hide_d"], 0.8))
        if side and q.i == 0:
            return d(P["hide_d"])
        return d(P["hide_d"] if h(q.tx // 2, q.ty // 3, 31) < 0.12 else P["hide"], 0.1)
    if m == "hem":
        if j == fh - 1:
            return d(P["hide_d"]) if (i % 2) else None          # a fringed hem
        return d(P["hide"], 0.12)
    if m == "belt":
        if front and i == 4:
            return d(BONE)                                        # a bone toggle
        return d((76, 50, 30) if (i + j) % 2 else (62, 40, 24))
    if m == "pouch":
        return d((98, 68, 40) if j else (122, 88, 54))
    if m == "knife":
        return d(BONE if j < 2 else WOOD_D)
    if m == "mantle":
        if f in ("front", "back", "left", "right") and j == fh - 1:
            return d(P["fur_l"]) if (i % 2) else d(P["fur"])   # the tufted lower edge
        return fur(q, P["fur"], P["fur_d"], P["fur_l"])
    if m == "leg":     # wool trousers bound with criss-crossed leather straps
        if (i + j) % 4 == 0 and j > 2:
            return d((84, 58, 36))
        return d(P["wool"], 0.12)
    if m == "boot":
        if j <= 1 and f not in ("top", "bottom"):
            return fur(q, P["fur"], P["fur_d"], P["fur_l"])       # the fur cuff
        return d((92, 64, 40) if f != "bottom" else (50, 36, 24), 0.12)
    if m == "toe":
        return d((100, 70, 44), 0.12)
    if m == "sleeve":
        return d(P["hide_d"] if h(q.tx // 2, q.ty // 3, 33) < 0.12 else P["hide"], 0.1)
    if m == "bracer":
        if f in ("front", "back", "left", "right") and j in (0, fh - 1):
            return d(SINEW)
        return d((96, 66, 40), 0.1)
    if m == "hand":
        return d(P["skin_d"] if f == "bottom" else P["skin"])
    if m == "face":
        return face(q, P["skin"], P["skin_d"], P["rose"], P["eye"], P["hair"], shade(P["hair"], 0.8), beard=P["beard"])
    if m == "ear":
        return d(P["skin_d"] if side and i == 1 else P["skin"])
    if m == "nose":
        return d(P["rose"] if (front and j == fh - 1) else P["skin"])
    if m in ("beard1", "beard2"):
        if side and j == fh - 1 and h(q.tx, 5, 13) < 0.4:
            return None
        if m == "beard1" and front and j == 0 and 1 <= i <= fw - 2:
            return d(shade(P["beard"], 1.08 if i % 2 else 0.92))   # the moustache
        if m == "beard1" and front and j == 1 and 3 <= i <= fw - 4:
            return d(shade(P["beard"], 0.5))                        # the mouth in the hair
        return d(P["beard"] if (i + j // 2) % 3 else shade(P["beard"], 0.84), 0.06)
    if m == "hair":
        return d(P["hair"] if (i + j) % 3 else shade(P["hair"], 0.78), 0.14)
    if m == "hood":    # a fur hood thrown back on the shoulders
        if f == "front" and j < 2:
            return d(shade(P["hide_d"], 0.8))
        return fur(q, P["fur"], P["fur_d"], P["fur_l"])
    if m == "shaft":
        return d(WOOD if (i + j) % 4 else WOOD_D)
    if m == "binding":
        return d(SINEW if (j + i) % 2 else shade(SINEW, 0.8))
    if m == "blade":   # knapped flint: dark with pale flake scars
        return d(FLINT_L if h(q.tx, q.ty, 19) > 0.62 else FLINT, 0.05)
    if m == "teeth":   # a string of teeth round the neck
        return d(BONE if (i + j) % 2 else (150, 120, 90))
    raise KeyError(m)


def build_h():
    m, P, B, L = kit("h_", col_h)
    for name, x in (("right_leg", -2), ("left_leg", 2)):
        P(name, None, (x, 12, 0))
        L(name, -1 if x < 0 else 1, (-2, 0, -2, 4, 12, 4), (-2.5, 7, -2.5, 5, 5, 5), (-2.5, 10, -4.5, 5, 2, 2), mat=["leg", "boot", "toe"])
    P("body", None, (0, 12, 0))
    B("body", "torso", -4, -12, -2, 8, 12, 4)
    B("body", "hem", -4.5, -3, -2.5, 9, 4, 5)
    B("body", "belt", -4.5, -4, -2.5, 9, 1, 5)
    B("body", "pouch", 2.5, -3.5, -3.2, 2, 3, 1)
    B("body", "knife", -3.5, -4.5, -3.3, 1, 4, 1)
    B("body", "mantle", -5, -12.8, -3, 10, 3, 6)
    B("body", "teeth", -2.5, -10, -3.1, 5, 1, 1)
    P("head", "body", (0, -12.5, 0))
    B("head", "face", -4, -8, -4, 8, 8, 8)
    B("head", "hair", -4.5, -8.5, -3.5, 9, 3, 8)
    B("head", "nose", -1, -4.5, -5, 2, 2, 1)
    B("head", "ear", -5, -5, -1, 1, 2, 2, key="ear")
    B("head", "ear", 4, -5, -1, 1, 2, 2, mirror=True, key="ear")
    P("beard", "head", (0, -3, -4), (-0.08, 0, 0))
    B("beard", "beard1", -4.5, 0, -0.5, 9, 4, 3)
    P("beard2", "beard", (0, 4, 1.0))
    B("beard2", "beard2", -3, 0, -1.5, 6, 3, 2)
    P("hood", "head", (0, -2, 3.5), (0.35, 0, 0))
    B("hood", "hood", -4.5, -1, 0, 9, 7, 3)
    for sd, arm, fore in ((-1, "right_arm", "right_forearm"), (1, "left_arm", "left_forearm")):
        P(arm, "body", (5.5 * sd, -10, 0))
        L(arm, sd, (-2, -2, -2, 4, 6, 4), mat=["sleeve"])
        P(fore, arm, (0, 4, 0))
        L(fore, sd, (-2, 0, -2, 4, 4, 4), (-2.5, 1, -2.5, 5, 2, 5), (-1.5, 4, -1.5, 3, 3, 3), mat=["sleeve", "bracer", "hand"])
    # the spear, held at the middle of its shaft: a flint head lashed on with sinew
    P("spear", "right_forearm", (0, 5.5, 0))
    B("spear", "shaft", -0.5, -0.5, -20, 1, 1, 31)
    B("spear", "binding", -1, -1, -21, 2, 2, 3)
    B("spear", "blade", -1, -0.5, -26, 2, 1, 5)
    B("spear", "blade", -0.5, -0.5, -28, 1, 1, 2, key="tip")
    return m


# ============================================================ the gatherer
GATHERERS = [
    dict(skin=(222, 176, 142), skin_d=(186, 136, 106), rose=(214, 132, 112), eye=(84, 112, 78), hair=(120, 76, 46),
         dress=(118, 132, 84), dress_d=(84, 96, 58), scarf=(214, 196, 150), scarf_d=(170, 150, 108), trim=(164, 48, 52)),
    dict(skin=(232, 190, 156), skin_d=(196, 150, 120), rose=(222, 140, 120), eye=(72, 106, 140), hair=(206, 172, 110),
         dress=(150, 104, 70), dress_d=(112, 74, 46), scarf=(126, 140, 96), scarf_d=(92, 104, 68), trim=(214, 186, 96)),
    dict(skin=(206, 156, 120), skin_d=(168, 120, 90), rose=(196, 118, 98), eye=(96, 74, 52), hair=(64, 42, 30),
         dress=(156, 138, 110), dress_d=(120, 104, 80), scarf=(168, 64, 60), scarf_d=(124, 44, 42), trim=(86, 110, 64)),
]
WICKER, WICKER_D = (178, 132, 66), (122, 86, 40)
BERRY, BERRY_D, MUSH, MUSH_D = (184, 34, 46), (120, 20, 34), (196, 150, 102), (150, 100, 62)
LEAF = (86, 120, 58)


def col_g(m, q):
    P = PAL
    f, i, j, fw, fh = q.face, q.i, q.j, q.fw, q.fh
    front, side = f == "front", f in ("left", "right")
    d = lambda c, a=0.09: D(c, q, a)
    if m == "torso":   # a wool dress with a woven band at the neck
        if j == 0 or (front and j == 1 and 2 <= i <= 5):
            return d(P["trim"])
        return d(P["dress_d"] if h(q.tx // 2, q.ty // 2, 35) < 0.1 else P["dress"], 0.1)
    if m == "belt":
        return d((92, 62, 38) if (i + j) % 2 else (76, 50, 30))
    if m in ("skirt", "hem"):
        if m == "hem" and f != "top" and j == fh - 1:
            return d(P["trim"]) if i % 3 else d(shade(P["trim"], 0.8))
        if f == "bottom":
            return d(P["dress_d"])
        return d(P["dress"] if (i + j // 2) % 4 else shade(P["dress"], 0.9), 0.12)
    if m == "shawl":   # a shawl of undyed wool over the shoulders
        if j == fh - 1 and h(q.tx, 3, 9) < 0.5:
            return None
        return d((200, 188, 164) if (i + j) % 4 else (176, 164, 140), 0.1)
    if m == "leg":
        return d((170, 150, 120) if (i + j) % 2 else (150, 130, 104))
    if m == "boot":
        return d((96, 66, 40) if j else (126, 92, 56))
    if m == "toe":
        return d((110, 76, 46))
    if m == "sleeve":
        return d(P["dress"], 0.1)
    if m == "cuff":
        return d(P["trim"] if j == 0 else P["dress_d"])
    if m == "arm":
        return d(P["skin"])
    if m == "hand":
        return d(P["skin_d"] if f == "bottom" else P["skin"])
    if m == "face":
        return face(q, P["skin"], P["skin_d"], P["rose"], P["eye"], P["hair"], shade(P["hair"], 0.8), scarf=P["scarf"])
    if m == "ear":
        return d(P["skin_d"] if side and i == 1 else P["skin"])
    if m == "nose":
        return d(P["rose"] if (front and j == fh - 1) else P["skin"])
    if m == "scarf":   # a headscarf tied back, its edge woven
        if f != "top" and j == fh - 1:
            return d(P["scarf_d"])
        return d(P["scarf"] if (i + j) % 4 else P["scarf_d"], 0.12)
    if m == "hair":
        return d(P["hair"] if (i + j) % 3 else shade(P["hair"], 0.75), 0.16)
    if m in ("braid1", "braid2", "braid3"):
        if m == "braid3" and j == fh - 1:
            return d(P["trim"])
        return d(P["hair"] if (j + (i % 2)) % 2 else shade(P["hair"], 0.7), 0.1)
    if m == "basket":
        if f == "top":
            return d(WICKER_D, 0.2)
        return d(WICKER if (i + j) % 2 else WICKER_D, 0.12)
    if m == "rim":
        return d(shade(WICKER, 1.15 if (i + j) % 2 else 0.9), 0.1)
    if m == "handle":
        return d(WICKER_D if (i + j) % 2 else shade(WICKER_D, 0.8))
    if m == "berries":  # lingonberries and a few leaves heaped in the basket
        n = h(q.tx, q.ty, 23)
        return d(LEAF if n > 0.8 else BERRY if n > 0.3 else BERRY_D, 0.05)
    if m == "cap":
        return d(MUSH if f == "top" or j == 0 else MUSH_D, 0.08)
    if m == "stem":
        return d((226, 214, 190))
    raise KeyError(m)


def build_g():
    m, P, B, L = kit("g_", col_g)
    for name, x in (("right_leg", -1.5), ("left_leg", 1.5)):
        P(name, None, (x, 12, 0))
        L(name, -1 if x < 0 else 1, (-1.5, 0, -1.5, 3, 12, 3), (-2, 8, -2, 4, 4, 4), (-2, 10, -3.5, 4, 2, 2), mat=["leg", "boot", "toe"])
    P("body", None, (0, 12, 0))
    B("body", "torso", -3.5, -12, -2, 7, 12, 4)
    B("body", "belt", -4, -2, -2.5, 8, 2, 5)
    B("body", "shawl", -4.5, -12.5, -2.5, 9, 4, 5)
    P("skirt", "body", (0, 0, 0))
    B("skirt", "skirt", -4.5, 0, -2.5, 9, 5, 5)
    P("hem", "skirt", (0, 5, 0))
    B("hem", "hem", -5.5, 0, -3.5, 11, 6, 7)
    P("head", "body", (0, -12.5, 0))
    B("head", "face", -4, -8, -4, 8, 8, 8)
    B("head", "nose", -1, -3.5, -5, 2, 2, 1)
    B("head", "ear", -5, -4, -1, 1, 2, 2, key="ear")
    B("head", "ear", 4, -4, -1, 1, 2, 2, mirror=True, key="ear")
    B("head", "scarf", -4.5, -8.5, -4.5, 9, 3, 9)
    B("head", "hair", -4, -5.5, 4, 8, 6, 1, key="hairb")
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
    # the basket on her right hip, heaped with berries, two mushrooms on top
    P("basket", "body", (-8, 3, 0), (0, 0, -0.05))
    B("basket", "basket", -2.5, 0, -3.5, 5, 5, 7)
    B("basket", "rim", -3, -0.5, -4, 6, 1, 8)
    B("basket", "berries", -2, -1, -3, 4, 1, 6)
    B("basket", "handle", -2.5, -6, -0.5, 1, 6, 1, key="post")
    B("basket", "handle", 1.5, -6, -0.5, 1, 6, 1, key="post")
    B("basket", "handle", -2.5, -7, -0.5, 5, 1, 1, key="arc")
    B("basket", "cap", -1.5, -3, -2.5, 3, 1, 3, key="cap1")
    B("basket", "stem", -0.5, -2, -1.5, 1, 1, 1, key="stem1")
    B("basket", "cap", 0, -2.5, 1, 2, 1, 2, key="cap2")
    return m


# ============================================================ the child
CHILDREN = [
    dict(skin=(234, 188, 152), skin_d=(206, 152, 122), rose=(232, 142, 120), eye=(84, 126, 168), hair=(146, 96, 54),
         tunic=(150, 120, 84), tunic_d=(116, 90, 60), trim=(170, 60, 54)),
    dict(skin=(226, 178, 140), skin_d=(196, 144, 112), rose=(224, 134, 112), eye=(96, 126, 80), hair=(214, 184, 120),
         tunic=(108, 124, 80), tunic_d=(80, 94, 56), trim=(210, 180, 96)),
]


def col_k(m, q):
    P = PAL
    f, i, j, fw, fh = q.face, q.i, q.j, q.fw, q.fh
    front, side = f == "front", f in ("left", "right")
    d = lambda c, a=0.09: D(c, q, a)
    if m == "torso":
        if j == 0:
            return d(P["trim"])
        if j == fh - 1:
            return d((120, 86, 52))                            # a cord belt
        return d(P["tunic_d"] if h(q.tx // 2, q.ty // 2, 37) < 0.1 else P["tunic"], 0.1)
    if m == "hemt":
        if j == fh - 1:
            return d(P["tunic_d"]) if i % 2 else None
        return d(P["tunic"], 0.14)
    if m == "leg":
        return d(P["skin"] if not (front and j == 3 and i == 1) else P["skin_d"], 0.1)
    if m == "shorts":
        return d((110, 78, 50) if (i + j) % 5 else (80, 56, 36), 0.14)
    if m == "foot":       # soft hide shoes
        return d((120, 86, 54) if f != "bottom" else (80, 56, 36))
    if m == "sleeve":
        return d(P["tunic"], 0.1)
    if m in ("arm", "hand"):
        return d(P["skin_d"] if f == "bottom" else P["skin"])
    if m == "face":
        return face(q, P["skin"], P["skin_d"], P["rose"], P["eye"], P["hair"], P["hair"], kid=True)
    if m == "ear":
        return d(P["skin_d"] if side and i == 1 else P["skin"])
    if m == "nose":
        return d(P["rose"] if (front and j == fh - 1) else P["skin"])
    if m in ("hair", "fringe", "tuft"):
        return d(P["hair"] if (i + j) % 3 else shade(P["hair"], 0.78), 0.16)
    raise KeyError(m)


def build_k():
    m, P, B, L = kit("k_", col_k)
    for name, x in (("right_leg", -1.75), ("left_leg", 1.75)):
        P(name, None, (x, 19, 0))
        L(name, -1 if x < 0 else 1, (-1.5, 0, -1.5, 3, 5, 3), (-2, 0, -2, 4, 3, 4), (-1.5, 4, -2.5, 3, 1, 4), mat=["leg", "shorts", "foot"])
    P("body", None, (0, 19, 0))
    B("body", "torso", -3, -6, -1.5, 6, 6, 3)
    B("body", "hemt", -3.5, -1, -2, 7, 2, 4)
    P("head", "body", (0, -6, 0), (0.04, 0, 0))
    B("head", "face", -4.5, -9, -4.5, 9, 9, 9)
    B("head", "nose", -1, -4, -5.5, 2, 2, 1)
    B("head", "ear", -5.5, -5, -1, 1, 2, 2, key="ear")
    B("head", "ear", 4.5, -5, -1, 1, 2, 2, mirror=True, key="ear")
    B("head", "hair", -5, -9.5, -3, 10, 5, 8)
    B("head", "fringe", -4.5, -9.5, -5, 9, 2, 1)
    P("tuft", "head", (0, -9.5, 0), (-0.2, 0, 0.15))
    B("tuft", "tuft", -1, -2, -1, 2, 2, 3)
    for sd, arm, fore in ((-1, "right_arm", "right_forearm"), (1, "left_arm", "left_forearm")):
        P(arm, "body", (4.5 * sd, -5, 0))
        L(arm, sd, (-1.5, -1, -1.5, 3, 3, 3), mat=["sleeve"])
        P(fore, arm, (0, 2, 0))
        L(fore, sd, (-1.5, 0, -1.5, 3, 4, 3), mat=["arm"])
    return m


# ============================================================ Old Aldric
ELDERS = [
    dict(skin=(204, 160, 130), skin_d=(166, 122, 96), rose=(196, 120, 104), eye=(110, 130, 150), hair=(222, 220, 212), beard=(232, 230, 222),
         robe=(96, 82, 66), robe_d=(68, 58, 46), cloak=(64, 84, 58), cloak_d=(44, 60, 40), trim=(170, 140, 80)),
]


def col_e(m, q):
    P = PAL
    f, i, j, fw, fh = q.face, q.i, q.j, q.fw, q.fh
    front, side = f == "front", f in ("left", "right")
    d = lambda c, a=0.09: D(c, q, a)
    if m == "torso":
        if front and 3 <= i <= 4:
            return d(P["trim"] if j % 3 == 0 else P["robe_d"])     # a closed front with bone toggles
        return d(P["robe"] if (i + j) % 5 else P["robe_d"], 0.12)
    if m == "belt":
        return d((70, 48, 30) if (i + j) % 2 else (56, 38, 24))
    if m in ("skirt", "hem"):
        if m == "hem" and f != "top" and j == fh - 1:
            return d(P["robe_d"])
        if f == "bottom":
            return d(P["robe_d"])
        return d(P["robe"] if (i + j // 2) % 4 else shade(P["robe"], 0.9), 0.12)
    if m == "leg":
        return d(shade(P["robe_d"], 0.9))
    if m == "boot":
        return fur(q, (110, 80, 54), (74, 52, 34), (150, 120, 90)) if j <= 1 and f not in ("top", "bottom") else d((80, 58, 38))
    if m == "toe":
        return d((88, 64, 42))
    if m == "sleeve":
        return d(P["robe"] if (i + j) % 5 else P["robe_d"], 0.12)
    if m == "cuff":
        return d(P["robe_d"])
    if m == "hand":
        return d(P["skin_d"] if f == "bottom" else P["skin"])
    if m == "face":
        return face(q, P["skin"], P["skin_d"], P["rose"], P["eye"], P["hair"], (200, 198, 190), beard=P["beard"], top_hair=False)
    if m == "ear":
        return d(P["skin_d"] if side and i == 1 else P["skin"])
    if m == "nose":
        return d(P["rose"] if (front and j == fh - 1) else P["skin"])
    if m == "brow":
        return d((236, 234, 228) if (i + j) % 2 else (200, 198, 190), 0.16)
    if m in ("beard1", "beard2", "beard3"):
        if side and j == fh - 1 and h(q.tx, 5, 13) < 0.4:
            return None
        if m == "beard1" and front and j == 0 and 1 <= i <= fw - 2:
            return d(shade(P["beard"], 1.0 if i % 2 else 0.88))
        if m == "beard1" and front and j == 1 and 3 <= i <= fw - 4:
            return d((150, 110, 96))
        if m == "beard3" and j == fh - 1 and i in (0, fw - 1):
            return None
        return d(P["beard"] if (i + j // 3) % 3 else shade(P["beard"], 0.86), 0.05)
    if m == "hood":    # the cloak's hood up over his head: open at the front, its rim turned back
        if f == "front":
            return d(P["cloak_d"]) if i in (0, fw - 1) or j == 0 else None
        if f == "bottom":
            return None
        return d(P["cloak"] if (i + j) % 4 else P["cloak_d"], 0.12)
    if m in ("cape", "cape2"):
        if m == "cape2" and j == fh - 1 and h(q.tx, 3, 17) < 0.45:
            return None                                        # a worn, ragged hem
        if f in ("front",):
            return d(P["cloak_d"])
        return d(P["cloak"] if (i + j // 2) % 5 else P["cloak_d"], 0.12)
    if m == "clasp":
        return d(BONE)
    if m == "staff":   # a gnarled ash staff, darker where his hand has held it for sixty years
        if 10 <= j <= 18 or (f in ("top", "bottom")):
            return d(shade(WOOD_D, 0.85))
        return d(WOOD_L if h(q.tx, q.ty, 29) > 0.7 else WOOD, 0.1)
    if m == "knob":
        return d(WOOD_D if (i + j) % 2 else WOOD, 0.12)
    if m == "charm":   # a lime-wood charm tied to the staff: a carved leaf
        return d((214, 196, 130) if j else SINEW)
    raise KeyError(m)


def build_e():
    m, P, B, L = kit("e_", col_e)
    for name, x in (("right_leg", -2), ("left_leg", 2)):
        P(name, None, (x, 12, 0))
        L(name, -1 if x < 0 else 1, (-2, 0, -2, 4, 12, 4), (-2.5, 8, -2.5, 5, 4, 5), (-2.5, 10, -4.5, 5, 2, 2), mat=["leg", "boot", "toe"])
    P("body", None, (0, 12, 0), (0.22, 0, 0))
    B("body", "torso", -4, -12, -2, 8, 12, 4)
    B("body", "belt", -4.5, -4, -2.5, 9, 1, 5)
    P("skirt", "body", (0, 0, 0))
    B("skirt", "skirt", -4.5, -0.5, -2.5, 9, 4, 5)
    P("hem", "skirt", (0, 3.5, 0))
    B("hem", "hem", -5, 0, -3, 10, 5, 6)
    P("cape", "body", (0, -12, 2.2))
    B("cape", "cape", -5, 0, 0, 10, 9, 1)
    B("cape", "clasp", -1, 0, -4.8, 2, 2, 1)
    P("cape2", "cape", (0, 9, 0.2))
    B("cape2", "cape2", -5, 0, -0.2, 10, 9, 1)
    P("head", "body", (0, -12.5, -0.5), (-0.1, 0, 0))
    B("head", "face", -4, -8, -4, 8, 8, 8)
    B("head", "nose", -1, -4.5, -5.5, 2, 2, 2)
    B("head", "brow", -4, -6.5, -4.6, 3, 1, 1, key="brow")
    B("head", "brow", 1, -6.5, -4.6, 3, 1, 1, mirror=True, key="brow")
    B("head", "ear", -5, -5, -1, 1, 3, 2, key="ear")
    B("head", "ear", 4, -5, -1, 1, 3, 2, mirror=True, key="ear")
    P("hood", "head", (0, 0, 0))
    B("hood", "hood", -5, -9, -4.5, 10, 9, 9)
    P("beard", "head", (0, -3, -4), (-0.06, 0, 0))
    B("beard", "beard1", -4.5, 0, -0.5, 9, 5, 3)
    P("beard2", "beard", (0, 5, 1.0))
    B("beard2", "beard2", -3.5, 0, -1.5, 7, 5, 2)
    P("beard3", "beard2", (0, 5, 0))
    B("beard3", "beard3", -2.5, 0, -1, 5, 4, 1)
    for sd, arm, fore in ((-1, "right_arm", "right_forearm"), (1, "left_arm", "left_forearm")):
        P(arm, "body", (5.5 * sd, -10, 0))
        L(arm, sd, (-2, -2, -2, 4, 6, 4), mat=["sleeve"])
        P(fore, arm, (0, 4, 0))
        L(fore, sd, (-2, 0, -2, 4, 4, 4), (-2.5, 2, -2.5, 5, 2, 5), (-1.5, 4, -1.5, 3, 3, 3), mat=["sleeve", "cuff", "hand"])
    # the staff, held a third of the way down, its knotted head over his own
    P("staff", "left_forearm", (0, 5.5, 0))
    B("staff", "staff", -1, -1, -16, 2, 2, 30)
    B("staff", "knob", -1.5, -1.5, -20, 3, 3, 4)
    B("staff", "charm", 1, 0, -15, 1, 2, 1)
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


KINDS = ((build_h, "hunter", HUNTERS), (build_g, "gatherer", GATHERERS), (build_k, "child", CHILDREN), (build_e, "elder", ELDERS))


def main():
    models, uvs, sheets = [], {}, []
    out = ROOT / "src/main/resources/assets/mechanical/textures/entity/lindholt"
    out.mkdir(parents=True, exist_ok=True)
    for build, name, looks in KINDS:
        m = build()
        uv = pack(m.parts, *SIZE)
        models.append(m)
        uvs.update(uv)
        for v, pal in enumerate(looks):
            PAL.clear()
            PAL.update(pal)
            img = paint(m.parts, uv, SIZE)
            img.save(out / f"{name}_{v}.png")
            sheets.append((m, uv, img, f"{name} {v}"))
    parts = [p for m in models for p in m.parts]
    write_java(ROOT / "src/main/java/com/mechanical/client/people/LindholtGeometry.java", "com.mechanical.client.people", "LindholtGeometry",
               "scripts/gen_lindholt_art.py", [java_method("lindholtFolk", parts, uvs, SIZE)])
    if "--preview" in sys.argv:
        from PIL import Image
        from model_preview import preview
        path = Path(sys.argv[sys.argv.index("--preview") + 1])
        rows = []
        for n, (m, uv, img, title) in enumerate(sheets):
            p = path.with_name(f"{path.stem}_{n}.png")
            preview(m.parts, uv, SIZE, img, Image.new("RGBA", SIZE), p, title=title, cell=(420, 560))
            rows.append(Image.open(p))
        sheet = Image.new("RGB", (rows[0].width, sum(r.height for r in rows)))
        y = 0
        for r in rows:
            sheet.paste(r, (0, y))
            y += r.height
        sheet.save(path)


main()
