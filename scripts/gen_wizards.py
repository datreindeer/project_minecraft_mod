"""The Wizard (people/Wizard.java, people/Wizards.java): a wandering robed mage, six robe colours. Writes:
- client/people/WizardGeometry.java: the boxes. Robe skirt in a front and a back panel (each with a wider hem that bends a
  little further) so the robe opens over the stepping legs instead of the legs poking through; a dark lining fills the gap.
  Pointed hat in five pieces bent back, beard in three tiers that sway, brows, nose and hair framing the face. Arms with an
  elbow; the right hand closes round a walking staff (the shaft runs through the fist, the foot on the ground, the clawed
  orb above the head). The rest pose here IS the holding pose; WizardModel adds the motion on top of it.
- textures/entity/wizard/<variant>.png and <variant>_glow.png (orb, flare halo, hem runes, hat crescent, mantle clasp)
- spawn egg texture and models, spawn modifier, lang
- the town Wizard's robe overlay (villager layout) and extras (hat, beard, staff), see below
Every pixel is a hand-picked tone of a small per-variant ramp (no noise): highlight top-left, shade bottom-right, darker folds.
Run after gen_folklore_textures (needs its tomte egg), any time before gen_block_items / gen_advancements.
Run: python scripts/gen_wizards.py   (add --preview <dir> for five-side pictures of each variant and of the poses)
"""
import json
import math
import sys
from pathlib import Path

from PIL import Image

from box_paint import Model, h, java_method, lerp, pack, paint, shade, write_java
from critter_paint import mm, mv, rot_matrix, world

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
A, D = RES / "assets/mechanical", RES / "data"
TEX = A / "textures"
M = "mechanical:"

# keep in step with people/Wizard.java VARIANTS
# robe, mantle (shoulder cape, cuffs, hat band), hair and beard, skin, glow (orb, runes, eyes), trim (gold or dark edging)
VARIANTS = {
    "grey":  dict(robe=(116, 122, 138), mantle=(78, 84, 104), hair=(208, 210, 216), skin=(226, 182, 150), glow=(130, 214, 255), trim=(176, 186, 204)),
    "white": dict(robe=(222, 224, 232), mantle=(176, 186, 210), hair=(244, 244, 248), skin=(232, 190, 158), glow=(255, 218, 110), trim=(214, 170, 64)),
    "blue":  dict(robe=(46, 78, 176), mantle=(30, 44, 116), hair=(196, 198, 212), skin=(214, 166, 128), glow=(110, 196, 255), trim=(226, 190, 82)),
    "brown": dict(robe=(122, 84, 50), mantle=(70, 100, 50), hair=(204, 190, 160), skin=(226, 178, 144), glow=(160, 255, 110), trim=(196, 158, 84)),
    "red":   dict(robe=(170, 40, 40), mantle=(104, 22, 34), hair=(214, 112, 52), skin=(204, 150, 114), glow=(255, 156, 52), trim=(236, 192, 76)),
    "green": dict(robe=(44, 124, 74), mantle=(26, 78, 54), hair=(212, 214, 200), skin=(228, 188, 156), glow=(186, 255, 120), trim=(214, 186, 86)),
}
WOOD = [(52, 34, 22), (76, 52, 32), (102, 70, 42), (128, 90, 54), (154, 112, 70)]
LEATHER = [(44, 28, 20), (66, 44, 30), (90, 62, 40), (114, 82, 54)]
IRON = [(58, 58, 66), (92, 92, 102), (132, 132, 142)]
WHITE_EYE = (240, 236, 228)


def save(img, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path)


def tone(c, f):
    """Darker tones get a little more saturated (shadows of a colour, not grey); f > 1 lifts toward a warm white."""
    if f >= 1:
        return lerp(c, (255, 250, 236), f - 1)
    d = shade(c, f)
    g = sum(d) / 3
    return tuple(max(0, min(255, round(g + (v - g) * (1 + (1 - f) * 0.35)))) for v in d)


def ramp(c, fs=(0.5, 0.68, 0.84, 1.0, 1.16)):
    return [tone(c, f) for f in fs]


# ---------------------------------------------------------------- the wandering Wizard
HAND_Y = 6.5          # the hand's centre down the forearm, where the staff runs through the fist
ORB_UP = 20           # orb centre above the hand
POLE_UP = 16          # the shaft's top above the hand (the claws hold the orb above it)


def painter(v, extra=None):
    """skin_paint, glow_paint for one palette. extra(m, q) -> (rgb, glows) or None paints materials of its own (or
    repaints ours) first: the Guild Master's cape, collar and stole."""
    robe, mantle, hair, skin, glow, trim = (v[k] for k in ("robe", "mantle", "hair", "skin", "glow", "trim"))
    R, Mn, H, S, T = ramp(robe), ramp(mantle), ramp(hair, (0.56, 0.72, 0.86, 1.0, 1.1)), ramp(skin, (0.66, 0.78, 0.9, 1.0, 1.07)), ramp(trim)
    G = [tone(glow, 0.7), glow, lerp(glow, (255, 255, 255), 0.45), lerp(glow, (255, 255, 255), 0.8)]
    rosy = lerp(S[3], (214, 96, 86), 0.28)
    pleat = [R[4], R[3], R[2]]          # one fold: lit side, middle, shaded side

    def sides(q, light, mid, dark):
        """The usual box shading: -x side and front-left lit, +x side and back darker."""
        return {"top": light, "right": light, "front": mid, "left": dark, "back": dark, "bottom": dark}[q.face]

    def mat(m, q):
        """(rgb or None, glows)."""
        if extra:
            r = extra(m, q)
            if r is not None:
                return r
        f, i, j, fw, fh = q.face, q.i, q.j, q.fw, q.fh
        side = f not in ("top", "bottom")
        if m == "torso":
            if f == "front":
                if i in (3, 4):
                    return (T[3] if i == 3 else T[1]), False      # the gold placket down the front
                return [R[2], R[4], R[3], None, None, R[4], R[3], R[1]][i], False
            if f == "back":
                return (R[2] if i in (0, 3, 7) else R[3]), False
            return sides(q, R[3], R[3], R[2]), False
        if m in ("skirt_f", "skirt_b"):
            if f == "bottom":
                return R[0], False
            if f == "top":
                return R[2], False
            outer = (f == "front") == (m == "skirt_f")
            if f in ("front", "back") and not outer:
                return R[1], False
            if f in ("front", "back"):
                if m == "skirt_f" and i in (4, 5):
                    return (T[3] if i == 4 else T[1]), False
                c = [R[2], R[4], R[3], R[2], None, None, R[4], R[3], R[2], R[1]][i] if m == "skirt_f" else \
                    [R[1], R[4], R[3], R[2], R[4], R[3], R[2], R[4], R[3], R[1]][i]
                if j == 0:
                    c = tone(c, 0.86)              # in the belt's shadow
                if (m, i, j) in (("skirt_f", 1, 5), ("skirt_f", 7, 2), ("skirt_b", 2, 3), ("skirt_b", 6, 6), ("skirt_b", 8, 1)):
                    c = T[3]                       # a few small gold stars on the cloth
                return c, False
            return (R[3] if f == "right" else R[2]) if j else R[2], False
        if m in ("hem_f", "hem_b"):
            if f == "bottom":
                return R[0], False
            if f == "top":
                return R[2], False
            outer = (f == "front") == (m == "hem_f")
            if f in ("front", "back") and not outer:
                return R[1], False
            if j == fh - 1:
                return T[1], False
            if j == fh - 2:
                return T[3] if f in ("front", "back", "right") else T[2], False
            if f in ("front", "back"):
                if m == "hem_f" and i in (5, 6):
                    return (T[3] if i == 5 else T[1]), False
                # glowing runes along the front hem, three little glyphs each side of the placket
                runes = {(2, 0), (2, 1), (2, 2), (3, 0), (9, 0), (9, 1), (9, 2), (8, 1)}
                if m == "hem_f" and (i, j) in runes:
                    return G[1] if (i + j) % 2 else G[2], True
                return [R[1], R[4], R[3], R[2], R[4], R[3], R[2], R[4], R[3], R[2], R[3], R[1]][i], False
            return (R[3] if f == "right" else R[2]) if (i + j) % 4 else R[2], False
        if m == "lining":
            return R[0] if f != "top" else R[1], False
        if m == "mantle":
            if f == "top":
                return (Mn[4] if q.X < -1 else Mn[3]), False
            if f == "bottom":
                return Mn[0], False
            if j == fh - 1:
                return T[2] if f in ("front", "right") else T[1], False
            if f == "front" and i == 4 and j in (1, 2):
                return (T[4], False) if j == 1 else (G[2], True)            # the clasp and its stone
            if f == "front":
                return Mn[3], False                                          # one calm tone between beard and hair
            if j == 0:
                return Mn[4] if f in ("front", "right") else Mn[3], False
            return sides(q, Mn[3], Mn[3] if j == 1 else Mn[2], Mn[2]), False
        if m == "pauldron":
            if f == "top":
                return Mn[4], False
            if f == "bottom":
                return Mn[0], False
            if j == fh - 1:
                return T[2] if f in ("front", "right") else T[1], False
            return sides(q, Mn[4] if j == 0 else Mn[3], Mn[3], Mn[2]), False
        if m == "belt":
            if f == "front" and 3 <= i <= 5:
                return (LEATHER[1] if i == 4 else T[3 if j == 0 else 1]), False   # the buckle's frame
            return (LEATHER[3] if j == 0 else LEATHER[2]) if side else LEATHER[1], False
        if m == "leg":
            if j >= fh - 3:
                return (LEATHER[2] if j == fh - 3 else LEATHER[1]) if side else LEATHER[0], False
            return tone(robe, 0.4) if f in ("front", "right") else tone(robe, 0.34), False
        if m == "boot":
            if f == "bottom":
                return LEATHER[0], False
            if f == "top":
                return LEATHER[3], False
            return (LEATHER[3] if j == 0 else LEATHER[2]) if f in ("front", "right") else LEATHER[1], False
        if m == "sleeve":
            if f == "front":
                return [R[4], R[3], R[3], R[2]][i], False
            return sides(q, R[3], R[3], R[2]), False
        if m == "cuff":
            if f == "bottom":
                return Mn[0], False                                    # the dark mouth of the sleeve
            if f == "top":
                return Mn[2], False
            if j == fh - 1:
                return T[2] if f in ("front", "right") else T[1], False
            if j == 0:
                return Mn[4] if f in ("front", "right") else Mn[3], False
            return sides(q, Mn[3], Mn[3], Mn[2]), False
        if m == "hand":
            if f == "front" and j == 0:
                return S[2], False
            if f == "bottom":
                return (S[2] if q.i in (0, q.fw - 1) else S[3]), False           # the knuckles of the fist
            return sides(q, S[4], S[3], S[2]), False
        if m == "face":
            if f == "front":
                if j == 0:
                    return (H[2] if i in (0, 7) else S[1]), False             # in the shade of the brim
                if i in (0, 7) and j >= 1:
                    return (H[3] if j < 4 else H[2]), False                    # hair at the temples
                if j == 1:
                    return (S[4] if i in (1, 2) else S[3]), False
                if j == 2:
                    return (S[2] if i in (3, 4) else H[3]), False             # brows (boxes too), a furrow between
                if j == 3:
                    return {1: WHITE_EYE, 2: G[1], 3: S[2], 4: S[2], 5: G[1], 6: WHITE_EYE}[i], False
                if j == 4:
                    return (S[2] if i in (1, 2, 5, 6) else S[3]), False       # the lower lids
                if j == 5:
                    return (rosy if i in (1, 6) else S[3]), False
                return H[2], False
            if f in ("right", "left"):
                if j <= 1:
                    return H[2], False
                return (S[2] if j < 6 else H[2]) if i == 0 and f == "right" or i == fw - 1 and f == "left" else H[2], False
            if f == "top":
                return H[2], False
            if f == "bottom":
                return S[0], False
            return H[3], False
        if m == "nose":
            if f == "front":
                return (S[4] if j == 0 else rosy if j == 2 else S[3]), False
            return (S[1] if f == "bottom" else S[2]), False
        if m == "brow":
            return (H[1] if f == "bottom" else H[4] if f in ("front", "top") else H[3]), False
        if m == "sidehair":
            if f in ("top",):
                return H[3], False
            if f == "bottom":
                return H[1], False
            if f in ("front", "back"):
                return H[3], False
            if j == fh - 1:
                return (H[2] if i % 2 else H[1]), False                      # the ends, darker
            return ([H[3], H[2], H[4], H[3], H[2], H[3], H[2]][i % 7] if j > 0 else H[4]), False
        if m == "backhair":
            if f == "back":
                if j == fh - 1 and i % 3 != 1 or j == fh - 2 and i % 3 == 0:
                    return None, False
                return [H[3], H[4], H[3], H[2], H[3], H[4], H[2], H[3]][i], False
            return (H[2] if f != "top" else H[3]), False
        if m in ("beard1", "beard2", "beard3"):
            if f == "top":
                return H[2], False
            if f == "bottom":
                return H[1], False
            if f != "front":
                return (H[3] if f == "right" else H[2]), False
            if m == "beard1":
                if j == 0:
                    return (H[2] if i in (0, 5) else H[1]), False            # the moustache
                if j == 1 and i in (2, 3):
                    return H[1], False                                       # the mouth in its shadow
                if j == fh - 1 and i in (0, 5):
                    return None, False
                return [H[2], H[3], H[4], H[4], H[3], H[2]][i], False
            if m == "beard2":
                if j == fh - 1 and i in (0, 3):
                    return None, False
                return [H[2], H[4], H[3], H[2]][i], False
            if j == fh - 1 and i == 1:
                return None, False
            return [H[3], H[2]][i], False
        if m == "brim":
            if f == "bottom":
                return R[0], False
            if f == "top":
                edge = min(i, j, fw - 1 - i, fh - 1 - j) == 0
                return (R[2] if edge else R[3]), False
            return (T[3] if f in ("front", "right") else T[1]), False         # a gold edge round the brim
        if m == "crown":
            if f in ("top", "bottom"):
                return R[2], False
            if j == fh - 1:
                if f == "front" and i == 4:
                    return T[4], False                                       # the band's buckle
                return (Mn[3] if f in ("front", "right") else Mn[2]), False
            if f == "front":
                return (R[4] if i <= 1 else R[2] if i >= fw - 2 else R[3]), False
            return sides(q, R[3], R[3], R[2]), False
        if m in ("cone", "cone_moon"):
            if m == "cone_moon" and f == "front" and (i, j) in {(3, 0), (4, 0), (2, 1), (2, 2), (3, 3), (4, 3), (5, 1)}:
                return (G[2] if (i, j) == (5, 1) else G[1]), True             # the crescent moon and a star
            if f in ("top", "bottom"):
                return R[3] if f == "top" else R[1], False
            if f == "front":
                return (R[4] if i == 0 else R[2] if i == fw - 1 and fw > 1 else R[3]), False
            return sides(q, R[3], R[3], R[2]), False
        if m == "pole":
            if j >= fh - 2:
                return (IRON[2] if f in ("front", "right") else IRON[1]) if f != "bottom" else IRON[0], False   # the iron ferrule
            if f in ("top", "bottom"):
                return WOOD[2], False
            ring = j % 7 == 3
            c = sides(q, WOOD[3], [WOOD[3], WOOD[2]][i % 2], WOOD[2])
            if ring:
                c = WOOD[1]                                                  # knots in the wood
            elif j % 7 == 2 and f in ("front", "right"):
                c = WOOD[4]
            return c, False
        if m == "knot":
            return sides(q, WOOD[2], WOOD[1], WOOD[0]), False
        if m == "orb":
            if f == "bottom":
                return G[0], True
            if f in ("front", "right", "top"):
                c = G[3] if (i, j) == (1, 1) else G[2] if (i, j) in ((2, 1), (1, 2)) else G[0] if i == fw - 1 or j == fh - 1 else G[1]
                return c, True
            return (G[1] if (i, j) == (1, 1) else G[0]), True
        if m == "halo":
            return "halo", True
        raise KeyError(m)

    def skin_paint(m, q):
        c, _ = mat(m, q)
        return None if c == "halo" else c

    def glow_paint(m, q):
        c, glows = mat(m, q)
        if c == "halo":
            # a soft shell of light round the orb, only shown as it flares: brighter in the middle of each face
            d = abs(q.i - (q.fw - 1) / 2) + abs(q.j - (q.fh - 1) / 2)
            return (*shade(glow, 0.55 if d < 2 else 0.32), 255)
        return (*c, 255) if glows and c is not None else None

    return skin_paint, glow_paint


def euler(Rm):
    """Rotation angles (x, y, z) of a ModelPart whose rotation matrix (Rz * Ry * Rx) is Rm."""
    return (math.atan2(Rm[2][1], Rm[2][2]), math.asin(max(-1.0, min(1.0, -Rm[2][0]))), math.atan2(Rm[1][0], Rm[0][0]))


def transpose(Rm):
    return [[Rm[j][i] for j in range(3)] for i in range(3)]


# rest pose angles (radians): the holding pose
RIGHT_ARM, RIGHT_FORE = (-0.22, 0.0, 0.26), (-1.12, 0.0, -0.14)
LEFT_ARM, LEFT_FORE = (-0.05, 0.0, -0.07), (-0.22, 0.0, 0.0)
FLARE = 0.05          # the skirt panels stand off the legs a little at rest, the hems a little more


def build_model(colour):
    m = Model("wizard", (128, 128), 1, colour)
    m.part("body", None, (0, 0, 0))
    m.box("body", "torso", -4, 0, -2, 8, 10, 4)
    m.box("body", "belt", -4.5, 8, -2.5, 9, 2, 5)
    m.box("body", "mantle", -4.5, -0.5, -3, 9, 4, 6)
    m.box("body", "lining", -4.5, 10, -2.5, 9, 13, 5)
    # the skirt: a front and a back panel hinged at the belt; each swings out over the leg stepping its way
    m.part("robe_front", "body", (0, 10, 0), (-FLARE, 0, 0))
    m.box("robe_front", "skirt_f", -5, 0, -3, 10, 8, 3)
    m.part("hem_front", "robe_front", (0, 8, 0), (-FLARE * 1.2, 0, 0))
    m.box("hem_front", "hem_f", -6, 0, -4, 12, 5, 4)
    m.part("robe_back", "body", (0, 10, 0), (FLARE, 0, 0))
    m.box("robe_back", "skirt_b", -5, 0, 0, 10, 8, 3)
    m.part("hem_back", "robe_back", (0, 8, 0), (FLARE * 1.2, 0, 0))
    m.box("hem_back", "hem_b", -6, 0, 0, 12, 5, 4)
    for name, x in (("right_leg", -2), ("left_leg", 2)):
        m.part(name, None, (x, 12, 0))
        m.limb(name, -1 if x < 0 else 1, (-2, 0, -2, 4, 12, 4), (-2, 10, -4, 4, 2, 2), mat=["leg", "boot"])

    m.part("head", "body", (0, 0, 0))
    m.box("head", "face", -4, -8, -4, 8, 8, 8)
    m.box("head", "nose", -1, -4, -6, 2, 3, 2)
    m.box("head", "brow", -4, -6, -4.6, 3, 1, 1, key="brow")
    m.box("head", "brow", 1, -6, -4.6, 3, 1, 1, mirror=True, key="brow")
    m.box("head", "sidehair", -5, -7, -3.5, 1, 9, 7, key="sidehair")
    m.box("head", "sidehair", 4, -7, -3.5, 1, 9, 7, mirror=True, key="sidehair")
    m.box("head", "backhair", -4, -7, 4, 8, 11, 1)
    m.part("beard", "head", (0, -2, -4))
    m.box("beard", "beard1", -3, 0, -1, 6, 5, 2)
    m.part("beard2", "beard", (0, 5, 0))
    m.box("beard2", "beard2", -2, 0, -1, 4, 5, 2)
    m.part("beard3", "beard2", (0, 5, 0))
    m.box("beard3", "beard3", -1, 0, -1, 2, 4, 1)
    m.part("hat", "head", (0, -8, 0))
    m.box("hat", "brim", -6, -1, -6, 12, 1, 12)
    m.box("hat", "crown", -4.5, -4, -4.5, 9, 3, 9)
    m.part("hat2", "hat", (0, -4, 0), (-0.1, 0, 0))
    m.box("hat2", "cone_moon", -3.5, -4, -3.5, 7, 4, 7)
    m.part("hat3", "hat2", (0, -4, 0), (-0.24, 0, 0))
    m.box("hat3", "cone", -2.5, -3, -2.5, 5, 3, 5)
    m.part("hat4", "hat3", (0, -3, 0), (-0.38, 0, 0))
    m.box("hat4", "cone", -1.5, -3, -1.5, 3, 3, 3)
    m.part("hat5", "hat4", (0, -3, 0), (-0.55, 0, 0))
    m.box("hat5", "cone", -0.5, -2, -0.5, 1, 2, 1)

    for side, arm, fore in ((-1, RIGHT_ARM, RIGHT_FORE), (1, LEFT_ARM, LEFT_FORE)):
        a, fa = ("right_arm", "right_forearm") if side < 0 else ("left_arm", "left_forearm")
        m.part(a, "body", (5 * side, 2, 0), arm)
        m.limb(a, side, (-3, -2, -2, 4, 7, 4), (-3.5, -2.5, -2.5, 5, 3, 5), mat=["sleeve", "pauldron"])
        m.part(fa, a, (-1 * side, 5, 0), fore)
        m.limb(fa, side, (-2, 0, -2, 4, 3, 4), (-2.5, 2, -2.5, 5, 4, 5), (-1.5, 5, -1.5, 3, 3, 3), mat=["sleeve", "cuff", "hand"])

    # the staff, upright through the right fist: its pivot is the hand's centre, turned back against the arm so it stands
    # straight; the shaft reaches the ground at y 24
    Ra, ta = world(m.parts, "right_forearm")
    hand = [a + b for a, b in zip(mv(Ra, (0, HAND_Y, 0)), ta)]
    down = 24 - hand[1]
    length = math.ceil(down + POLE_UP)
    m.part("staff", "right_forearm", (0, HAND_Y, 0), euler(transpose(Ra)))
    m.box("staff", "pole", -1, down - length, -1, 2, length, 2)
    top = down - length
    m.box("staff", "knot", -1.5, top - 1, -1.5, 3, 2, 3)
    m.part("orb", "staff", (0, -ORB_UP, 0))
    m.box("orb", "orb", -2, -2, -2, 4, 4, 4)
    m.part("halo", "orb", (0, 0, 0))                     # shown only while the orb flares (WizardModel)
    m.box("halo", "halo", -3, -3, -3, 6, 6, 6)
    # four claws round the orb, their tips curled over it
    claws(m, top)
    return m, hand


def claws(m, top):
    """Four prongs rising from the knot just outside the orb, cupping its lower half; the top half shines free."""
    hgt = math.ceil(top - 1 - (-ORB_UP)) + 1
    for k, (x, z) in {"r": (-3, -0.5), "l": (2, -0.5), "f": (-0.5, -3), "b": (-0.5, 2)}.items():
        m.box("staff", "knot", x, -ORB_UP, z, 1, hgt, 1, key="claw." + k)


def wizard_pose(kind, speed=1.0, phase=0.0, t=0.0, cast=0.0, flare=0.0, recoil=0.0, hurt=0.0):
    """WizardModel.setupAnim in Python, for the preview: {part: (dpivot, drot)} on top of the rest pose. Keep in step."""
    p = {}

    def add(name, dp=(0, 0, 0), dr=(0, 0, 0)):
        o = p.get(name, ((0, 0, 0), (0, 0, 0)))
        p[name] = (tuple(a + b for a, b in zip(o[0], dp)), tuple(a + b for a, b in zip(o[1], dr)))

    sw, sn = math.cos(phase) * speed, math.sin(phase) * speed
    idle = 1 - speed
    leg = sw * 0.5
    add("right_leg", dr=(leg, 0, 0))
    add("left_leg", dr=(-leg, 0, 0))
    open_ = abs(sw) * 0.46
    add("robe_front", dr=(-open_, 0, sn * 0.03))
    add("robe_back", dr=(open_ * 0.8, 0, sn * 0.03))
    add("hem_front", dr=(-open_ * 0.25 - math.sin(t * 0.09) * 0.02 * idle, 0, 0))
    add("hem_back", dr=(open_ * 0.35 + math.sin(t * 0.09 + 1) * 0.02 * idle, 0, 0))
    bob = abs(sw) * 0.7 + math.sin(t * 0.08) * 0.2 * idle
    lean = cast * 0.1 - recoil * 0.06 - hurt * 0.14
    add("body", dp=(0, bob, 0), dr=(lean, sn * 0.05, sn * 0.025))
    add("robe_front", dr=(-lean, 0, 0))     # the robe hangs plumb when he leans, never cutting into the legs
    add("robe_back", dr=(-lean, 0, 0))
    breathe = math.sin(t * 0.08) * idle
    # the left arm swings opposite the left leg; the right walks the staff: forward, lifted, then planted again
    add("left_arm", dr=(sw * 0.5 - cast * 1.15 - hurt * 0.3, 0, -breathe * 0.03 - cast * 0.15 - hurt * 0.25))
    add("left_forearm", dr=(-abs(sw) * 0.2 - cast * 0.45, 0, 0))
    tap = max(0.0, math.sin((t % 150) / 18 * math.pi)) if (t % 150) < 18 else 0.0
    stride = max(0.0, sw) * 0.42
    ra = -stride - tap * 0.12 * idle - cast * 1.45 + recoil * 0.4 - hurt * 0.15
    rf = cast * 0.85
    add("right_arm", dr=(ra, 0, breathe * 0.03 + hurt * 0.2))
    add("right_forearm", dr=(rf, 0, 0))
    # the staff is solved, not stacked: whatever the body and arm do, it stands upright, or tips forward as he casts
    body_r = p["body"][1]
    arm_r = tuple(a + b for a, b in zip(RIGHT_ARM, p["right_arm"][1]))
    fore_r = tuple(a + b for a, b in zip(RIGHT_FORE, p["right_forearm"][1]))
    chain = mm(mm(rot_matrix(*body_r), rot_matrix(*arm_r)), rot_matrix(*fore_r))
    want = euler(mm(transpose(chain), rot_matrix(cast * 0.95 - recoil * 0.35, 0, 0)))
    rest = euler(transpose(mm(rot_matrix(*RIGHT_ARM), rot_matrix(*RIGHT_FORE))))
    add("staff", dr=tuple(a - b for a, b in zip(want, rest)))
    sc = 1 + flare * 0.45
    add("head", dr=(math.sin(t * 0.05) * 0.03 * idle - hurt * 0.25, 0, 0))
    add("beard2", dr=(-abs(sw) * 0.12, 0, math.sin(t * 0.06) * 0.05 * idle + sn * 0.08))
    add("beard3", dr=(-abs(sw) * 0.12, 0, math.sin(t * 0.06 - 0.6) * 0.07 * idle + sn * 0.1))
    nod = math.sin(t * 0.07) * 0.04 + abs(sw) * 0.06
    for i, n in enumerate(("hat3", "hat4", "hat5")):
        add(n, dr=(nod * (1 + i * 0.6), 0, math.sin(t * 0.05 + i * 0.5) * 0.04 * (1 + i) + sn * 0.05 * (1 + i)))
    return p, sc


def wizards(preview_dir=None):
    uv = None
    for name, v in VARIANTS.items():
        skin_paint, glow_paint = painter(v)
        images = {}
        for suffix, colour in (("", skin_paint), ("_glow", glow_paint)):
            m, hand = build_model(colour)
            if uv is None:
                uv = pack(m.parts, 128, 128)
                write_java(ROOT / "src/main/java/com/mechanical/client/people/WizardGeometry.java", "com.mechanical.client.people",
                           "WizardGeometry", "scripts/gen_wizards.py", [java_method("wizard", m.parts, uv, m.size)])
            img = paint(m.parts, uv, m.size)
            images[suffix] = img
            save(img, TEX / f"entity/wizard/{name}{suffix}.png")
        if preview_dir:
            from model_preview import preview
            pm, hand = build_model(skin_paint)
            pm.parts = [p for p in pm.parts if p["name"] != "orb"] + [dict(p, cubes=[c for c in p["cubes"] if c["mname"] != "halo"])
                                                                      for p in pm.parts if p["name"] == "orb"]
            preview(pm, uv, (128, 128), images[""], images["_glow"], Path(preview_dir) / f"wizard_{name}.png", title=f"Wizard {name}")
            if name == "blue":
                poses = {"walk": dict(speed=1.0, phase=0.0), "walk_mid": dict(speed=1.0, phase=math.pi / 2), "idle_tap": dict(speed=0.0, t=9.0),
                         "cast_peak": dict(speed=0.0, cast=1.0, flare=1.0), "recoil": dict(speed=0.0, cast=0.7, recoil=1.0), "hurt": dict(speed=0.0, hurt=1.0)}
                for pn, kw in poses.items():
                    pose, sc = wizard_pose(pn, **kw)
                    keep_halo = kw.get("flare", 0) > 0.05
                    mm_ = build_model(skin_paint)[0]
                    if not keep_halo:
                        for p in mm_.parts:
                            p["cubes"] = [c for c in p["cubes"] if c["mname"] != "halo"]
                    preview(mm_, uv, (128, 128), images[""], images["_glow"], Path(preview_dir) / f"wizard_pose_{pn}.png", pose=pose,
                            title=f"Wizard {pn}")
    return uv


# ---------------------------------------------------------------- the Guild Master of the Mage Guild
# (people/GuildMaster.java, client/people/GuildMasterModel.java): the Wizard's boxes and motion, in a royal violet robe with
# gold trim, plus what makes him the master: a high collar standing behind his head, a gold stole with glowing runes down
# the front, and a long midnight cape from a yoke on his shoulders in three hinged lengths (each a little wider), starred in
# gold, lined in bright violet, its hem a band of glowing runes that frays into motes of light (GuildMaster sends particles
# from it too). Eyes, cuffs and the edges of collar and hem glow.
GUILD = dict(robe=(84, 36, 156), mantle=(34, 22, 78), hair=(236, 236, 244), skin=(226, 184, 152), glow=(196, 120, 255), trim=(236, 190, 70))
CAPE_OUT, CAPE_LINING = (50, 26, 110), (150, 70, 220)
CAPE = (0.1, 0.04, 0.03)        # rest bend of the three lengths (GuildMasterModel adds the sway and the walk)


def guild_extra():
    v = GUILD
    Cp, L, T = ramp(CAPE_OUT), ramp(CAPE_LINING), ramp(v["trim"])
    Mn, R = ramp(v["mantle"]), ramp(v["robe"])
    glow = v["glow"]
    G = [tone(glow, 0.7), glow, lerp(glow, (255, 255, 255), 0.45), lerp(glow, (255, 255, 255), 0.8)]

    def frayed(q):
        """The last row of the hem: every third pixel gone, the ones beside it burning out as light (by model x, so the
        front and back faces agree)."""
        k = math.floor(q.X + 0.5) % 3
        return (None, False) if k == 1 else (G[1], True) if k == 0 else (G[0], True)

    def extra(m, q):
        f, i, j, fw, fh = q.face, q.i, q.j, q.fw, q.fh
        if m in ("cape1", "cape2", "cape3"):
            last = m == "cape3"
            if last and j == fh - 1 and f != "top":
                return frayed(q)
            if f in ("left", "right"):
                return (T[2] if f == "right" else T[1]), False                   # a gold edge down both sides
            if f == "top":
                return Cp[3], False
            if f == "bottom":
                return L[1], False
            if last and j == fh - 2:
                return (T[3] if f == "back" else T[2]), False                    # the gold band above the frayed edge
            if last and j == fh - 3 and f == "back":
                # a band of runes, three lit, one dark, glyph by glyph
                return (G[2] if i % 4 == 1 else G[1], True) if i % 4 in (0, 1, 2) and 0 < i < fw - 1 else (Cp[1], False)
            if f == "front":                                                     # the lining, folds in a brighter violet
                return [L[3], L[4], L[3], L[2]][i % 4], False
            if i in (0, fw - 1):
                return (T[3] if i == 0 else T[1]), False                         # the outer face: gold border, folds, stars
            star = h(i, j + {"cape1": 0, "cape2": 20, "cape3": 40}[m], 913)
            if star > 0.95:
                return T[4], False
            if star > 0.925:
                return G[2], True
            c = [Cp[3], Cp[4], Cp[3], Cp[2]][i % 4]
            if m == "cape1" and j == 0:
                c = tone(c, 0.82)                                                # in the collar's shadow
            return c, False
        if m in ("collar", "collar_wing"):
            if f == "top":
                return T[3], False
            if f in ("left", "right"):
                return T[2], False
            if f == "bottom":
                return Mn[1], False
            if f == "front":                                                     # the inside, seen round his head
                if j == 0:
                    return T[3], False
                if j == 1 and 0 < i < fw - 1:
                    return (G[2] if i % 2 else G[1]), True                       # a lit edge of runes
                return [L[2], L[3]][i % 2] if j < fh - 1 else L[1], False
            if j == 0 or (m == "collar" and i in (0, fw - 1)) or (m == "collar_wing" and i == 0):
                return T[1], False
            if m == "collar" and (i, j) in ((3, 2), (4, 2), (3, 3), (4, 3)):
                return (G[2] if (i + j) % 2 else G[1]), True                     # the guild's sigil, lit, between his shoulders
            if m == "collar" and (i, j) in ((3, 1), (4, 4), (2, 2), (5, 3)):
                return T[3], False
            return [Mn[4], Mn[3]][i % 2] if j < 3 else [Mn[3], Mn[2]][i % 2], False
        if m == "yoke":
            if f == "top":
                return (T[3] if j == fh - 1 else Mn[3]), False
            return Mn[2], False
        if m in ("stole", "stole_low"):
            if f == "front":
                if m == "stole_low" and j == fh - 1:
                    return (T[1] if i % 2 else T[2]), False                      # the fringe
                if j % 3 == 1 and i == (j // 3) % 2:
                    return G[2], True                                            # runes stitched down the stole
                return (T[3] if i == 0 else T[2]), False
            return T[1], False
        # no gold placket down his front: the two stoles are the gold there
        if m == "torso" and f == "front" and i in (3, 4):
            return R[3], False
        if f == "front" and (m, i) in (("skirt_f", 4), ("skirt_f", 5), ("hem_f", 5), ("hem_f", 6)) and (m != "hem_f" or j < fh - 2):
            return (R[3] if i % 2 == 0 else R[2]) if m == "skirt_f" else (R[3] if i == 5 else R[2]), False
        if m == "face" and f == "front" and j == 3 and i in (2, 5):
            return G[2], True                                                    # the eyes, lit
        if m == "cuff" and f not in ("top", "bottom") and j == fh - 2 and i % 2 == 0:
            return G[1], True                                                    # a ring of light round each cuff
        return None

    return extra


def build_guild(colour):
    m, hand = build_model(colour)
    m.part("cape_yoke", "body", (0, 0, 0))
    m.box("cape_yoke", "yoke", -5.5, -1, 3, 11, 2, 2)
    # the high collar: a back panel leaning out behind the head and two wings turned forward round it, all reaching down
    # over the yoke so no gap shows above the cape
    m.part("collar", "body", (0, -1, 5), (-0.3, 0, 0))
    m.box("collar", "collar", -4, -7, 0, 8, 8, 1)
    m.part("collar_right", "collar", (-4, 0, 0), (0, -0.6, 0))
    m.box("collar_right", "collar_wing", -4, -6, 0, 4, 7, 1, key="collar_wing")
    m.part("collar_left", "collar", (4, 0, 0), (0, 0.6, 0))
    m.box("collar_left", "collar_wing", 0, -6, 0, 4, 7, 1, mirror=True, key="collar_wing")
    m.part("cape_top", "body", (0, 0, 5), (CAPE[0], 0, 0))
    m.box("cape_top", "cape1", -5.5, 0, 0, 11, 9, 1)
    m.part("cape_mid", "cape_top", (0, 9, 0), (CAPE[1], 0, 0))
    m.box("cape_mid", "cape2", -6, 0, 0, 12, 8, 1)
    m.part("cape_hem", "cape_mid", (0, 8, 0), (CAPE[2], 0, 0))
    m.box("cape_hem", "cape3", -6.5, 0, 0, 13, 6, 1)
    m.box("body", "stole", -3.5, 3.5, -3, 2, 7, 1, key="stole")
    m.box("body", "stole", 1.5, 3.5, -3, 2, 7, 1, mirror=True, key="stole")
    m.box("robe_front", "stole_low", -3.5, 0, -4, 2, 8, 1, key="stole_low")
    m.box("robe_front", "stole_low", 1.5, 0, -4, 2, 8, 1, mirror=True, key="stole_low")
    return m, hand


def guild_pose(speed=0.0, phase=0.0, t=0.0, **kw):
    """GuildMasterModel.setupAnim in Python: the Wizard's motion and the cape on top. Keep in step."""
    p, sc = wizard_pose("guild", speed=speed, phase=phase, t=t, **kw)
    walk = min(1.0, speed * 1.6)
    sway = math.sin(t * 0.07) * 0.03
    flutter = math.sin(phase) * 0.06 * walk
    lean = kw.get("cast", 0) * 0.1 - kw.get("recoil", 0) * 0.06 - kw.get("hurt", 0) * 0.14
    p["cape_top"] = ((0, 0, 0), (0.4 * walk + sway - lean, 0, 0))
    p["cape_mid"] = ((0, 0, 0), (0.18 * walk + sway * 1.5 + flutter, 0, 0))
    p["cape_hem"] = ((0, 0, 0), (0.14 * walk + sway * 2 + flutter * 1.5, 0, 0))
    return p, sc


GUILD_SIZE = (128, 128)


def guild_master(preview_dir=None):
    skin_paint, glow_paint = painter(GUILD, guild_extra())
    images, uv = {}, None
    for suffix, colour in (("", skin_paint), ("_glow", glow_paint)):
        m, hand = build_guild(colour)
        if uv is None:
            uv = pack(m.parts, *GUILD_SIZE)
            write_java(ROOT / "src/main/java/com/mechanical/client/people/GuildMasterGeometry.java", "com.mechanical.client.people",
                       "GuildMasterGeometry", "scripts/gen_wizards.py", [java_method("guildMaster", m.parts, uv, GUILD_SIZE)])
        images[suffix] = paint(m.parts, uv, GUILD_SIZE)
        save(images[suffix], TEX / f"entity/wizard/guild_master{suffix}.png")
    if preview_dir:
        from model_preview import preview
        for pn, kw in {"rest": dict(), "walk": dict(speed=1.0, phase=0.0), "walk_mid": dict(speed=1.0, phase=math.pi / 2),
                       "cast_peak": dict(cast=1.0, flare=1.0)}.items():
            pose, sc = guild_pose(**kw)
            pm = build_guild(skin_paint)[0]
            if kw.get("flare", 0) <= 0.05:
                for p in pm.parts:
                    p["cubes"] = [c for c in p["cubes"] if c["mname"] != "halo"]
            preview(pm, uv, GUILD_SIZE, images[""], images["_glow"], Path(preview_dir) / f"guild_master_{pn}.png", pose=pose,
                    title=f"Guild Master {pn}")


# ---------------------------------------------------------------- the town Wizard: a villager in wizard's clothes
# (people/TownWizard.java, client/village/TownWizardRenderer.java, TownWizardModel.java). The villager model (VillagerArmsModel:
# free arms) draws the body, long robe, sleeves and a face with white brows and bright eyes from an overlay painted to the
# villager layout (overlay below; the head's hat layer and the vanilla hat rim stay bare so the face shows). What the
# villager has no box for, the brimmed pointed hat, the beard and the staff, is a small model of its own (town_extras): the
# head part follows the villager head, the staff is put through the right hand and turned back upright by the renderer.
OUT = TEX / "entity/town"
# keep in step with TownWizardModel: the right arm's rest pose holding the staff (x, z), the hand's centre in the arm
TOWN_ARM = (-0.62, 0.14)
TOWN_HAND = (-1.0, 9.5, 0.0)


def town_hand():
    Rm = rot_matrix(TOWN_ARM[0], 0, TOWN_ARM[1])
    return [a + b for a, b in zip(mv(Rm, TOWN_HAND), (-5, 2, 0))]


def faces(u, v, w, hh, d):
    return [("top", u + d, v, w, d), ("bottom", u + d + w, v, w, d), ("right", u, v + d, d, hh), ("front", u + d, v + d, w, hh),
            ("left", u + d + w, v + d, d, hh), ("back", u + d + w + d, v + d, w, hh)]


def overlay(v):
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    px = img.load()
    robe, mantle, hair, skin, glow, trim = (v[k] for k in ("robe", "mantle", "hair", "skin", "glow", "trim"))
    R, Mn, H, T = ramp(robe), ramp(mantle), ramp(hair, (0.56, 0.72, 0.86, 1.0, 1.1)), ramp(trim)

    def paint_box(u, vv, w, hh, d, f):
        for name, x0, y0, fw, fh in faces(u, vv, w, hh, d):
            for x in range(fw):
                for y in range(fh):
                    c = f(name, x, y, fw, fh)
                    if c is not None:
                        px[x0 + x, y0 + y] = (*c, 255)

    def lit(n, light, mid, dark):
        return {"top": light, "right": light, "front": mid, "left": dark, "back": dark, "bottom": dark}[n]

    def sleeve(n, x, y, fw, fh):
        if n == "front":
            return [R[4], R[3], R[3], R[2]][x]
        return lit(n, R[3], R[3], R[2])

    def cuff(n, x, y, fw, fh):
        if n == "bottom":
            return Mn[0]
        if n == "top":
            return Mn[2]
        return (T[2] if n in ("front", "right") else T[1]) if y == fh - 1 else lit(n, Mn[4], Mn[3], Mn[2])

    def leg(n, x, y, fw, fh):
        if y >= 9 or n == "bottom":
            return (LEATHER[2] if y == 9 else LEATHER[1]) if n not in ("top", "bottom") else LEATHER[0]
        return tone(robe, 0.4)

    def torso(n, x, y, fw, fh):
        if n == "front" and x in (3, 4):
            return T[3] if x == 3 else T[1]
        if n == "front":
            return [R[2], R[4], R[3], None, None, R[4], R[3], R[1]][x]
        return lit(n, R[3], R[3], R[2])

    pleats = [R[2], R[4], R[3], None, None, R[4], R[3], R[1]]

    def long_robe(n, x, y, fw, fh):
        if n == "top":
            return Mn[4] if x < fw // 2 else Mn[3]          # the shoulder cape
        if n == "bottom":
            return R[0]
        if y <= 3:
            if y == 3:
                return T[2] if n in ("front", "right") else T[1]
            if n == "front" and x in (3, 4) and y in (1, 2):
                return (T[4] if x == 3 else T[3]) if y == 1 else glow   # the clasp and its stone
            return lit(n, Mn[4] if y == 0 else Mn[3], Mn[3], Mn[2])
        if y in (10, 11):
            if n == "front" and 2 <= x <= 5:
                return LEATHER[1] if x in (3, 4) and y == 11 else T[3] if y == 10 else T[1]   # the belt's buckle
            return LEATHER[3] if y == 10 else LEATHER[2]
        if y == fh - 1:
            return T[1]
        if y == fh - 2:
            return T[3] if n in ("front", "back", "right") else T[2]
        if n == "front" and x in (3, 4):
            return T[3] if x == 3 else T[1]
        if n == "front" and y in (15, 16) and (x, y) in {(1, 15), (2, 16), (6, 15), (5, 16), (6, 16)}:
            return T[4]                                      # runes stitched in gold along the hem
        if n == "front":
            return pleats[x] if y > 4 else tone(pleats[x], 0.86)
        if n == "back":
            return [R[1], R[4], R[3], R[2], R[4], R[3], R[2], R[1]][x]
        return (R[3] if n == "right" else R[2]) if (x + y) % 5 else R[2]

    paint_box(44, 22, 4, 8, 4, sleeve)                      # upper arms
    paint_box(40, 38, 4, 3, 4, cuff)                        # forearms: the wide cuff
    paint_box(0, 22, 4, 12, 4, leg)
    paint_box(16, 20, 8, 12, 6, torso)
    paint_box(0, 38, 8, 20, 6, long_robe)
    # the face (base head, villager layout): bushy white brows over bright eyes, a moustache beside the long nose, and long
    # hair round the sides and back of the head
    for x in range(9, 15):
        px[x, 13] = (*(H[4] if x in (9, 10, 13, 14) else H[2]), 255)
    for x in (8, 9, 14, 15):
        px[x, 12] = (*H[3], 255)
    for x in (10, 13):
        px[x, 14] = (*glow, 255)
    for x, y in ((9, 15), (10, 15), (13, 15), (14, 15)):
        px[x, y] = (*tone(skin, 0.8), 255)                   # the lower lids
    for x in range(8, 16):
        for y in (16, 17):
            if x not in (11, 12) or y == 17:
                px[x, y] = (*(H[2] if x in (8, 15) else H[3]), 255)
    strands = [H[3], H[2], H[4], H[3], H[2], H[3], H[4], H[2]]
    for u0 in (0, 16, 24):                                   # right side, left side, back of the head
        for x in range(8):
            if u0 == 0 and x == 7 or u0 == 16 and x == 0:
                continue                                     # the ear-side column next to the face stays skin
            for y in range(8, 18):
                px[u0 + x, y] = (*(strands[x] if y > 8 else H[4]), 255)
    return img


def town_extras(colour):
    """Hat, beard (on the villager head; its pivot is the head's) and the staff (pivot in the hand's centre, upright)."""
    m = Model("town_wizard", (128, 64), 1, colour)
    m.part("head", None, (0, 0, 0))
    m.part("beard", "head", (0, -1, -4))
    m.box("beard", "beard1", -3, 0, -1, 6, 5, 2)
    m.part("beard2", "beard", (0, 5, 0))
    m.box("beard2", "beard2", -2, 0, -1, 4, 5, 2)
    m.part("beard3", "beard2", (0, 5, 0))
    m.box("beard3", "beard3", -1, 0, -1, 2, 4, 1)
    m.part("hat", "head", (0, -10, 0))
    m.box("hat", "brim", -6, -1, -6, 12, 1, 12)
    m.box("hat", "crown", -4.5, -4, -4.5, 9, 3, 9)
    m.part("hat2", "hat", (0, -4, 0), (-0.1, 0, 0))
    m.box("hat2", "cone_moon", -3.5, -4, -3.5, 7, 4, 7)
    m.part("hat3", "hat2", (0, -4, 0), (-0.24, 0, 0))
    m.box("hat3", "cone", -2.5, -3, -2.5, 5, 3, 5)
    m.part("hat4", "hat3", (0, -3, 0), (-0.38, 0, 0))
    m.box("hat4", "cone", -1.5, -3, -1.5, 3, 3, 3)
    m.part("hat5", "hat4", (0, -3, 0), (-0.55, 0, 0))
    m.box("hat5", "cone", -0.5, -2, -0.5, 1, 2, 1)
    down = 24 - town_hand()[1]
    length = math.ceil(down + POLE_UP)
    top = down - length
    m.part("staff", None, (0, 0, 0))
    m.box("staff", "pole", -1, top, -1, 2, length, 2)
    m.box("staff", "knot", -1.5, top - 1, -1.5, 3, 2, 3)
    m.part("orb", "staff", (0, -ORB_UP, 0))
    m.box("orb", "orb", -2, -2, -2, 4, 4, 4)
    m.part("halo", "orb", (0, 0, 0))                     # shown only while the orb flares (WizardModel)
    m.box("halo", "halo", -3, -3, -3, 6, 6, 6)
    claws(m, top)
    return m


def villager_parts(arm=TOWN_ARM):
    """VillagerArmsModel's adult boxes (64x64 villager layout) at the town Wizard's rest pose, for the preview."""
    from critter_paint import cube, part
    P = []
    P.append(part("head", None, (0, 0, 0), (0, 0, 0), [cube("head", -4, -10, -4, 8, 10, 8, None)]))
    P.append(part("nose", "head", (0, -2, 0), (0, 0, 0), [cube("nose", -1, -1, -6, 2, 4, 2, None)]))
    P.append(part("body", None, (0, 0, 0), (0, 0, 0), [cube("body", -4, 0, -3, 8, 12, 6, None), cube("jacket", -4, 0, -3, 8, 20, 6, None)]))
    P.append(part("right_arm", None, (-5, 2, 0), (arm[0], 0, arm[1]),
                  [cube("sleeve", -3, -2, -2, 4, 8, 4, None), cube("cuff", -3, 6, -2, 4, 3, 4, None), cube("hand", -2.5, 8, -1.5, 3, 3, 3, None)]))
    P.append(part("left_arm", None, (5, 2, 0), (-0.1, 0, -0.08),
                  [cube("sleeve", -1, -2, -2, 4, 8, 4, None, True), cube("cuff", -1, 6, -2, 4, 3, 4, None, True),
                   cube("hand", -0.5, 8, -1.5, 3, 3, 3, None, True)]))
    P.append(part("right_leg", None, (-2, 12, 0), (0, 0, 0), [cube("leg", -2, 0, -2, 4, 12, 4, None)]))
    P.append(part("left_leg", None, (2, 12, 0), (0, 0, 0), [cube("leg", -2, 0, -2, 4, 12, 4, None, True)]))
    uv = {"head": (0, 0), "nose": (24, 0), "body": (16, 20), "jacket": (0, 38), "sleeve": (44, 22), "cuff": (40, 38), "hand": (16, 12), "leg": (0, 22)}
    grow = {"jacket": 0.5}
    return P, uv, grow


def town_wizards(preview_dir=None):
    uv = None
    hand = town_hand()
    for name, v in VARIANTS.items():
        OUT.mkdir(parents=True, exist_ok=True)
        ov = overlay(v)
        ov.save(OUT / f"wizard_{name}.png")
        skin_paint, glow_paint = painter(v)
        imgs = {}
        for suffix, colour in (("", skin_paint), ("_glow", glow_paint)):
            m = town_extras(colour)
            if uv is None:
                uv = pack(m.parts, 128, 64)
                write_java(ROOT / "src/main/java/com/mechanical/client/village/TownWizardGeometry.java", "com.mechanical.client.village",
                           "TownWizardGeometry", "scripts/gen_wizards.py", [java_method("extras", m.parts, uv, m.size)])
            imgs[suffix] = paint(m.parts, uv, m.size)
            imgs[suffix].save(OUT / f"wizard_{name}_extras{suffix}.png")
        if preview_dir:
            from model_preview import multi_preview
            base = Image.open(ROOT / "build/vanilla/assets/minecraft/textures/entity/villager/villager.png").convert("RGBA")
            plains = ROOT / "build/vanilla/assets/minecraft/textures/entity/villager/type/plains.png"
            skin = base.copy()
            if plains.exists():
                skin.alpha_composite(Image.open(plains).convert("RGBA"))
            skin.alpha_composite(ov)
            vp, vuv, grow = villager_parts()
            em = town_extras(skin_paint)
            for p in em.parts:
                p["cubes"] = [c for c in p["cubes"] if c["mname"] != "halo"]
            # the extras: head parts ride on the villager head; the staff sits in the right hand, turned back upright
            Ra = rot_matrix(TOWN_ARM[0], 0, TOWN_ARM[1])
            em.parts[0]["pivot"] = (0, 0, 0)
            staff = next(p for p in em.parts if p["name"] == "staff")
            staff["pivot"] = tuple(hand)
            multi_preview([(vp, vuv, skin, None, grow), (em.parts, uv, imgs[""], imgs["_glow"], {})], Path(preview_dir) / f"town_wizard_{name}.png",
                          title=f"Town Wizard {name}")
    return uv


def egg():
    """The Tomte egg recoloured. Wizard: indigo shell, silver-blue light, gold stars. Guild Master: midnight violet, bright
    violet light, more gold stars."""
    src = Image.open(TEX / "item/tomte_spawn_egg.png").convert("RGBA")
    for name, dark, light, stars in (("wizard", (28, 30, 84), (150, 190, 255), 0.9), ("guild_master", (36, 14, 70), (206, 140, 255), 0.84)):
        out = src.copy()
        for y in range(src.height):
            for x in range(src.width):
                r, g, b, a = src.getpixel((x, y))
                if a == 0:
                    continue
                t = (0.299 * r + 0.587 * g + 0.114 * b) / 255
                c = lerp(dark, light, t)
                if h(x, y, 77) > stars:
                    c = (255, 230, 120)
                out.putpixel((x, y), (*c, a))
        save(out, TEX / f"item/{name}_spawn_egg.png")


def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


def data():
    write(A / "models/item/wizard_spawn_egg.json", {"parent": "minecraft:item/generated", "textures": {"layer0": M + "item/wizard_spawn_egg"}})
    write(A / "items/wizard_spawn_egg.json", {"model": {"type": "minecraft:model", "model": M + "item/wizard_spawn_egg"}})
    write(A / "models/item/guild_master_spawn_egg.json", {"parent": "minecraft:item/generated", "textures": {"layer0": M + "item/guild_master_spawn_egg"}})
    write(A / "items/guild_master_spawn_egg.json", {"model": {"type": "minecraft:model", "model": M + "item/guild_master_spawn_egg"}})
    # rare, alone: one at a time, at chunk generation (creature spawns), in every kind of land but the desert
    write(D / "mechanical/neoforge/biome_modifier/add_wizard.json", {"type": "neoforge:add_spawns", "biomes": [
        "minecraft:plains", "minecraft:sunflower_plains", "minecraft:meadow", "minecraft:forest", "minecraft:flower_forest",
        "minecraft:birch_forest", "minecraft:dark_forest", "minecraft:taiga", "minecraft:old_growth_pine_taiga", "minecraft:snowy_plains",
        "minecraft:windswept_hills", "minecraft:savanna", "minecraft:cherry_grove", "minecraft:swamp", "minecraft:grove", M + "deciduous_forest"],
        "spawners": [{"type": M + "wizard", "weight": 1, "count": {"type": "minecraft:uniform", "min_inclusive": 1, "max_inclusive": 1}}]})
    path = A / "lang/en_us.json"
    lang = json.loads(path.read_text(encoding="utf-8"))
    lang.update({
        "entity.mechanical.wizard": "Wizard",
        "entity.mechanical.town_wizard": "Town Wizard",
        "item.mechanical.wizard_spawn_egg": "Wizard Spawn Egg",
        "tribe.mechanical.wizards": "Wizard Order",
        "talk.mechanical.wizard.greet.0": "Well met, traveller. The road is long and the stars are patient. Is there something you need?",
        "talk.mechanical.wizard.greet.1": "Hm? Oh. You. Do not stand so near the staff, it has opinions. What is it?",
        "talk.mechanical.wizard.greet.2": "A wise wanderer asks before he walks into the dark. I sell runes, and I pay for what magic you find.",
        "talk.mechanical.wizard.seek_town": "If you would know more of magic, seek out a Town Wizard. They keep their halls in the towns.",
        "talk.mechanical.wizard.refuse": "Not now. I have enemies to deal with, or you have wronged the Order. Either way, go.",
        "gui.mechanical.tribe_dialog.teleport": "Take me home",
        "gui.mechanical.tribe_dialog.guild": "Mage Guild",
        "talk.mechanical.wizard.not_worthy": "You are not worthy.",
        "talk.mechanical.wizard.guild.capital": "So, the Order has sent you on. The Guild Master waits in the capital, far from here. Go to him, and bring twenty gold: the Mage Guild does not open its doors for nothing.",
        "talk.mechanical.wizard.guild.member": "You are one of us now. The Guild remembers its own.",
        "talk.mechanical.wizard.quest.fee": "The Order has asked all it can of you. Travel to the capital and speak to the Guild Master of the Mage Guild. Bring %s gold.",
        "entity.mechanical.guild_master": "Guild Master",
        "item.mechanical.guild_master_spawn_egg": "Guild Master Spawn Egg",
        "talk.mechanical.guild_master.refuse": "The Guild does not speak to those who wrong the Order. Leave.",
        "talk.mechanical.guild_master.not_yet": "The Mage Guild is no inn for wanderers. When the Order sends you, we shall talk.",
        "talk.mechanical.guild_master.fee": "The Order speaks well of you. Twenty years I have kept this book, and a name goes in it for %s gold. Will you pay?",
        "talk.mechanical.guild_master.poor": "%s gold, I said. The Guild does not haggle. Come back when your purse is heavier.",
        "talk.mechanical.guild_master.welcome": "It is written. Welcome to the Mage Guild. Our own work will find you soon enough.",
        "talk.mechanical.guild_master.member": "Ah, one of ours. The Guild remembers you.",
        "gui.mechanical.tribe_dialog.join": "Pay 20 gold",
        "message.mechanical.wizard.cooldown": "The wizard cannot carry you again for %s more minutes",
        "message.mechanical.wizard.no_home": "You have no tribe land to be carried to",
        "message.mechanical.wizard_quest.done": "The Order is pleased: %s is done.",
        "talk.mechanical.wizard.mood.hostile": "The Order has no use for you.",
        "talk.mechanical.wizard.mood.unfriendly": "The Order remembers you, and not kindly.",
        "talk.mechanical.wizard.mood.neutral": "A stranger. The Order is curious, as it is of all things.",
        "talk.mechanical.wizard.mood.friendly": "Ah, a friend of the Order.",
        "talk.mechanical.wizard.mood.honoured": "Welcome, brother of the Order. The stars speak well of you.",
        "talk.mechanical.wizard.quest.first": "Gather magic for the Order, and we shall see what you are worth. First: %s.",
        "talk.mechanical.wizard.quest.next": "One task is behind you. The next is %s.",
        "talk.mechanical.wizard.quest.progress": "Your task is not over: %s.",
        "talk.mechanical.wizard.quest.ready": "You have what I asked for. Hand it over: %s.",
        "talk.mechanical.wizard.quest.finished": "The Order asks no more of you. Few bring so much.",
        "talk.mechanical.wizard.quest.closed": "The Order's tasks are closed to you.",
        "gui.mechanical.wizard_quests.hand_in": "Hand in",
        "gui.mechanical.wizard_quests.standing": "Wizard Order: %s (%s)",
        "gui.mechanical.wizard_quests.hidden": "A task yet to come",
        "gui.mechanical.wizard_quests.closed": "\"The Order has turned from you.\"",
        "gui.mechanical.wizard_quests.all_done": "\"Every task is done. The Order knows your name.\"",
        "gui.mechanical.wizard_quests.bring": "Bring",
        "gui.mechanical.wizard_quests.reward": "Reward",
        "gui.mechanical.wizard_quests.reward_later": "A place in the Mage Guild",
        "gui.mechanical.wizard_quests.task": "Task",
        "gui.mechanical.wizard_quests.number": "TASK %s OF %s",
        "gui.mechanical.wizard_quests.in_progress": "In progress",
        "gui.mechanical.wizard_quests.completed": "Completed",
        "gui.mechanical.wizard_quests.received": "✔ Received",
        "gui.mechanical.wizard_quests.line": "THE ORDER'S TASKS",
        "gui.mechanical.wizard_quests.done_title": "Brother of the Order",
        "gui.mechanical.wizard_quests.closed_title": "The Order Turns Away",
        "gui.mechanical.wizard_quests.gifts": "Gifts of the Order",
        "gui.mechanical.wizard_quests.no_gifts": "None yet",
    })
    lang.update({
        "quest.mechanical.wizard.dust": "Arcane Dust",
        "quest.mechanical.wizard.dust.story": "Every spell begins with dust. The Endermen carry it in their bodies: hunt them, butcher them, and bring the Order twelve pinches.",
        "quest.mechanical.wizard.shards": "Starfall Shards",
        "quest.mechanical.wizard.shards.story": "Stars fall, and where they strike the ground lies a crater. Only steel bites the fallen stone. Bring eight shards of it.",
        "quest.mechanical.wizard.eye": "A Seer's Eye",
        "quest.mechanical.wizard.eye.story": "The Ember Enderman burns in the night with an eye that sees too much. Take it, cut it at a Lapidary Wheel, and bring it to us.",
        "quest.mechanical.wizard.core": "A Runed Core",
        "quest.mechanical.wizard.core.story": "Bind a Runed Shard of the Rift with both kinds of dust, and a core of runes is born. Bring one, and the Order shows you the world.",
        "quest.mechanical.wizard.guild": "The Mage Guild",
        "quest.mechanical.wizard.guild.story": "You have done all the road can teach. Travel to the capital, speak to the Guild Master of the Mage Guild, and pay what he asks.",
        "quest.mechanical.wizard.guild.task": "Pay the Guild Master of the Mage Guild 20 gold, in the capital",
    })
    path.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


if __name__ == "__main__":
    prev = sys.argv[sys.argv.index("--preview") + 1] if "--preview" in sys.argv else None
    if prev:
        Path(prev).mkdir(parents=True, exist_ok=True)
    wizards(prev)
    guild_master(prev)
    town_wizards(prev)
    egg()
    data()
    print("wizards ok")
