"""The Capital's guards (capital/CapitalGuard.java, capital/GuardKind.java): ten kinds of knight in the Capital's blue, gold and
black plate (docs/capital-plan.md, "Guard kinds"). One script writes everything:
- client/capital/CapitalGuardGeometry.java: one LayerDefinition per kind (guard, spearman, halberdier, crossbowman, sergeant,
  captain, royalGuard, royalShield, royalChampion, general), built from one body (cuirass with a raised breastplate, gorget,
  fauld, tabard with the Capital Emblem, stepped pauldrons, vambraces, cuffed gauntlets, knee cops, sabatons) plus per-kind
  helm or bare head with a painted face, back gear and a weapon.
- client/capital/CapitalGuardPoses.java: per kind and pose (stand, carry, march) where the weapon sits and how both arms hang. The
  arms are solved here (an IK-style search, like the old solve_arm) so the hands close on the weapon's grips in every pose.
- textures/entity/capital/<id>.png and the spawn eggs' textures.
- --preview <dir>: pictures from five sides in the stand and carry poses, face close-ups, a lineup of every kind and walk strips.
Every texel is a picked tone of a small ramp: plates catch the light along their top edge and darken toward the bottom, lames
show as lines, rivets as dots; no noise.
Run: python scripts/gen_capital_guard.py   (add --preview <dir>)
"""
import math
import re
import sys
from types import SimpleNamespace as NS
from pathlib import Path

import numpy as np
from PIL import Image

from box_paint import Model, h, java_method, lerp, pack, paint, shade, write_java
from critter_paint import mv, rot_matrix

ROOT = Path(__file__).resolve().parent.parent
A = ROOT / "src/main/resources/assets/mechanical"
TEX = A / "textures"
JAVA = ROOT / "src/main/java/com/mechanical/client/capital"

STEEL = [(18, 19, 24), (30, 32, 40), (44, 47, 58), (62, 66, 80), (92, 98, 116), (130, 138, 158)]
DARK = [(6, 6, 10), (13, 13, 19), (22, 23, 31), (35, 37, 49), (56, 59, 76), (88, 93, 114)]  # the General's black plate
GILT = [(104, 70, 22), (150, 104, 30), (200, 150, 48), (236, 194, 80), (252, 226, 130), (255, 246, 196)]  # royal gilt plate
# the Capital's colours, the pennant's (draw_capital_blocks.pennant_cloth): deep blue and gold
GOLD = [(110, 74, 20), (150, 104, 28), (196, 146, 44), (232, 190, 74), (250, 224, 128)]
BLUE = [(12, 18, 48), (18, 28, 70), (26, 40, 96), (34, 52, 122), (46, 68, 148), (64, 90, 176)]
SILVER = [(46, 54, 76), (84, 96, 124), (132, 146, 174), (184, 196, 216), (222, 230, 242), (248, 251, 255)]  # the royal guards' bright plate, cool shadows
PEARL = [(80, 80, 96), (134, 132, 148), (186, 184, 198), (222, 220, 230), (244, 242, 248), (255, 253, 252)]  # the champion's pearl-white plate
WHITE = [(146, 154, 176), (192, 200, 218), (226, 232, 244), (245, 248, 253), (255, 255, 255)]  # tabards
BRONZE = [(26, 16, 12), (50, 34, 24), (80, 56, 34), (116, 84, 48), (152, 114, 64)]  # the General's blackened bronze
OXBLOOD = [(22, 5, 9), (40, 9, 15), (62, 13, 21), (86, 20, 28), (112, 30, 38)]  # dried blood, deep wine
GEMDIM = [(36, 4, 9), (70, 8, 16), (102, 14, 24), (134, 24, 34), (178, 80, 86)]
RUST = [(24, 15, 12), (40, 24, 17), (62, 36, 22), (84, 50, 28)]
RUBY = [(84, 6, 16), (146, 16, 30), (204, 34, 50), (240, 88, 98), (255, 190, 192)]
PEWTER = [(70, 72, 80), (104, 106, 116), (140, 142, 152), (178, 180, 190)]
CLOTH = [(10, 10, 14), (18, 17, 23), (27, 25, 33), (38, 35, 46)]
CRIMSON = [(60, 8, 14), (98, 16, 24), (140, 26, 34), (176, 44, 48), (206, 80, 74)]
LEATHER = [(34, 22, 16), (52, 34, 24), (74, 50, 34), (96, 68, 46)]
BLADE = [(96, 102, 116), (138, 146, 160), (178, 186, 198), (214, 220, 230), (240, 244, 248)]
IVORY = [(120, 116, 108), (160, 156, 146), (200, 196, 184), (228, 224, 212), (246, 242, 232)]
FUR_DARK = [(28, 28, 31), (48, 48, 52), (72, 72, 78), (98, 98, 104), (126, 126, 132)]
FUR = [(132, 134, 146), (172, 174, 186), (206, 208, 218), (232, 234, 242), (250, 251, 255)]
WOOD = [(36, 24, 14), (58, 40, 24), (86, 60, 36), (114, 82, 50)]
GAMB = [(58, 44, 32), (86, 66, 46), (116, 92, 64), (148, 120, 84)]
SKIN = [(96, 60, 44), (138, 88, 62), (176, 120, 88), (204, 150, 112), (226, 176, 136), (240, 198, 160)]
HAIR_BROWN = [(24, 16, 12), (46, 30, 20), (74, 48, 30), (104, 70, 42), (136, 98, 60)]
HAIR_GREY = [(30, 30, 34), (64, 64, 70), (104, 104, 112), (150, 150, 158), (200, 200, 208)]
HAIR_IRON = [(8, 8, 10), (20, 20, 24), (38, 38, 44), (62, 62, 70), (90, 90, 98)]  # the General's cropped iron-grey hair, streaked black
HAIR_DARK = [(14, 13, 16), (26, 24, 28), (44, 41, 46), (68, 64, 70), (98, 93, 98)]
HAIR_AUBURN = [(36, 16, 12), (74, 32, 20), (116, 54, 30), (156, 84, 44), (192, 116, 64)]
HAIR_GOLD = [(120, 84, 34), (166, 122, 52), (206, 164, 84), (232, 198, 118), (248, 224, 160)]

from capital_emblem import COLOURS as EMBLEM_COLOURS, EMBLEM  # the Capital Emblem, laid on as it is (16 x 16)

K = 2  # texels per model unit: the cloth wears the emblem at full detail; the plate is painted a unit at a time
RIGHT, LEFT = -1, 1  # arm sides (x sign): the creature's right is -x


def at(ramp, f):
    """Tone f in 0..1 along the ramp."""
    f = max(0.0, min(1.0, f))
    return ramp[min(len(ramp) - 1, int(f * (len(ramp) - 1) + 0.5))]


def light(q):
    """How much light a face catches, 0..1: tops bright, fronts and sides less, undersides dark."""
    return {"top": 0.95, "front": 0.7, "back": 0.6, "left": 0.55, "right": 0.55, "bottom": 0.25}[q.face]


def coarse(q):
    """The texel seen a model unit at a time (the plate's look does not depend on K)."""
    r = NS(**vars(q))
    r.i, r.j, r.fw, r.fh = q.i // q.k, q.j // q.k, max(1, q.fw // q.k), max(1, q.fh // q.k)
    return r


def stamp(x, y, scale=1):
    """The emblem's colour at its texel x, y (each drawn scale x scale), or None where it is clear (or off it)."""
    x, y = x // scale, y // scale
    if not (0 <= x < 16 and 0 <= y < 16) or EMBLEM[y][x] == ".":
        return None
    return EMBLEM_COLOURS[EMBLEM[y][x]]


# ---------------------------------------------------------------------------------------------- the kinds

def lk(**kw):
    base = dict(skin=SKIN, tone=0.58, hair=HAIR_BROWN, hair2=HAIR_GREY, grey=0.0, fringe=3, ragged=1, sb=7, side=6, back=10, beard=None,
                stache=False, brow="normal", iris=(84, 108, 150), scar=False, stubble=False, lines=False, mouth="level")
    base.update(kw)
    return base


def style(**kw):
    base = dict(plate=STEEL, trim=PEWTER, gold_edge=False, tab=BLUE, tab_edge=0.45, scale=1.0, head="guard", gamb=False, cloak=None,
                mantle=False, tassets=False, sash=False, mail=False, look=None, gold_w=False, back_shield=False, buckler=0,
                quiver=False, fur=False, furc=FUR, big_pauldron=False, royal=False, rich=False, accent=BLUE, gem=False, ruby=False, metal=GOLD, baldric=False, gemr=RUBY)
    base.update(kw)
    return NS(**base)


CAPE_BLUE = NS(outer=BLUE, lining=BLUE, trim=GOLD, fur=False, emblem=True, long=True)
STYLES = {
    "guard": style(head="guard", back_shield=True),
    "spearman": style(head="kettle", buckler=5, look=lk(tone=0.5, hair=HAIR_BROWN, back=6, side=3, sb=4, fringe=2)),
    "halberdier": style(head="sallet", look=lk(tone=0.62, hair=HAIR_DARK, back=12, side=3, sb=4, fringe=2, stubble=True)),
    "crossbowman": style(head="brim", gamb=True, quiver=True, look=lk(tone=0.66, hair=HAIR_GOLD, back=12, side=5, sb=6, fringe=3)),
    "sergeant": style(head="bare", trim=GOLD, gold_edge=True, mail=True, sash=True, buckler=3.5, gold_w=True,
                      look=lk(tone=0.52, hair=HAIR_BROWN, beard=None, stache=True, back=9, side=6, sb=8, iris=(92, 62, 36), mouth="grin")),
    "captain": style(head="bare", trim=GOLD, gold_edge=True, mantle=True, gold_w=True, cloak=CAPE_BLUE,
                     look=lk(tone=0.55, hair=HAIR_DARK, hair2=HAIR_GREY, grey=0.42, beard="short", stache=True, back=9, side=6, sb=9,
                             brow="heavy", iris=(96, 112, 120), mouth="firm")),
    "royal_guard": style(head="royal_guard", plate=SILVER, trim=GOLD, gold_edge=True, tab=WHITE, tab_edge=0.6, tassets=True, gold_w=True,
                         royal=True, accent=CRIMSON,
                         cloak=NS(outer=CRIMSON, lining=CRIMSON, trim=GOLD, fur=False, emblem=False, long=False)),
    "royal_shield": style(head="royal_shield", plate=SILVER, trim=GOLD, gold_edge=True, tab=WHITE, tab_edge=0.6, tassets=True, gold_w=True,
                          royal=True, accent=CRIMSON),
    "royal_champion": style(head="bare", plate=PEARL, trim=GOLD, gold_edge=True, tab=WHITE, tab_edge=0.6, tassets=True, gold_w=True,
                            royal=True, rich=True, accent=CRIMSON,
                            mantle=True, fur=True, cloak=NS(outer=CRIMSON, lining=CRIMSON, trim=FUR, fur=True, emblem=False, long=True),
                            look=lk(tone=0.74, hair=HAIR_AUBURN, hair2=HAIR_GREY, grey=0.0, fringe=3, back=16, side=8, sb=12,
                                    iris=(70, 118, 190), long=True, circlet=True, mouth="serene")),
    "general": style(head="bare", plate=DARK, gem=True, ruby=True, metal=BRONZE, gemr=GEMDIM, baldric=True, trim=OXBLOOD, gold_edge=False, tab=OXBLOOD,
                     tab_edge=0.55, scale=1.25, mantle=True, gold_w=True, fur=True, furc=FUR_DARK,
                     tassets=True, big_pauldron=True,
                     cloak=NS(outer=CLOTH, lining=OXBLOOD, trim=OXBLOOD, fur=False, emblem=False, long=True),
                     look=lk(tone=0.46, hair=HAIR_IRON, hair2=[(24, 24, 28), (46, 46, 52), (72, 72, 80), (100, 100, 108), (126, 126, 134)], grey=0.35, fringe=2, back=6, side=4, sb=6, beard=None,
                             stubble=True, brow="heavy", scar=True, lines=True, iris=(88, 100, 112), mouth="stern")),
}
KINDS = re.findall(r'\b[A-Z_]+\("(\w+)"', (ROOT / "src/main/java/com/mechanical/capital/GuardKind.java").read_text())
assert KINDS == list(STYLES), KINDS


def camel(i):
    p = i.split("_")
    return p[0] + "".join(w.title() for w in p[1:])


# ---------------------------------------------------------------------------------------------- the painter

def hair_px(q, L, base=0.7):
    """Hair in downward strands one or two texels wide: each strand its own tone, a lighter streak sliding down it, darker at the root."""
    r = L["hair"]
    i, j = q.i, q.j
    strand = [0.0, 0.09, -0.06, 0.12, -0.1, 0.05, -0.12][((i // 2) * 3 + i // 6) % 7]
    streak = 0.1 if (j // 2 + i) % 11 == 0 else 0.0
    v = base + strand + streak
    if q.face == "top":
        v = base + 0.1 + strand * 0.8 + (-0.2 if i == q.fw // 2 else 0.0)  # strands run front to back; a parting down the middle
    elif q.face == "bottom":
        v -= 0.25
    if L["grey"] and ((i // 2) * 7 + i // 5 + (j // 7) * 3) % 10 < L["grey"] * 10:
        return at(L["hair2"], v)
    return at(r, v)


def face_px(q, L):
    """The bare head: hair, brows, eyes, nose, mouth, and per look a moustache, beard, stubble, lines or a scar (16 x 16 texels a face)."""
    SK, t = L["skin"], L["tone"]
    i, j, fc = q.i, q.j, q.face

    def skin(d=0.0):
        f = max(0.0, min(1.0, t + d)) * (len(SK) - 1)  # continuous: soft shading, no banding blotches
        k = min(len(SK) - 2, int(f))
        return lerp(SK[k], SK[k + 1], f - k)

    if fc == "top":
        return hair_px(q, L, 0.75)
    if fc == "bottom":
        return skin(-0.3)
    if fc != "front" and fc != "top" and fc != "bottom":
        j = max(0, q.j - (q.fh - 16) // 2)
        q = NS(**{**vars(q), "j": j})
    if fc == "back":
        return hair_px(q, L, 0.55 + 0.2 * (1 - j / 16)) if j < L["back"] else skin(-0.25)
    if fc in ("left", "right"):
        z = q.z
        if L["beard"] and j >= 9 and z < 0.5:
            return hair_px(q, L, 0.5)
        if j < L["side"] and z > -3.2:
            return hair_px(q, L, 0.6)
        if j < L["sb"] and z <= -3.2:
            return hair_px(q, L, 0.5)
        if 8 <= j <= 11 and -0.5 <= z <= 1.5:
            return skin(-0.32 if (j in (8, 11) or z < -0.25) else -0.18)  # the ear
        return skin(-0.08)
    # the front, painted on a 16 x 16 grid whatever the head's size
    i, j = q.i - (q.fw - 16) // 2, q.j - (q.fh - 16) // 2  # a bigger head (the General) keeps the face's own scale, with a margin
    hq0 = NS(i=q.i, j=q.j, face="front")
    if j < 0 or (i < 0 or i > 15) and j < L["sb"] + (q.fh - 16) // 2:
        return hair_px(hq0, L, 0.72)
    i, j = max(0, min(15, i)), max(0, min(15, j))
    fr = L["fringe"] + (L["ragged"] if i % 3 == 0 else 0)
    if j < fr or ((i in (0, 1, 14, 15)) and j < L["sb"]):
        return hair_px(NS(i=i, j=j, face="front"), L, 0.72 - 0.04 * j)
    hq = NS(i=i, j=j, face="front")
    heavy = L["brow"] == "heavy"
    scar = L["scar"]
    # the scar: a pale diagonal from the forehead across the left brow and eye to the cheek, with raised pink edges
    on_scar = None
    if scar and 3 <= j <= 12:
        ci = 6.7 - (j - 3) * 0.52
        d = i + 0.5 - ci
        on_scar = 0 if abs(d) < 0.55 else (-1 if -1.5 < d < 0 else 1 if 0 < d < 1.5 else None)
        if on_scar not in (0,) and not (4 <= j <= 11):
            on_scar = None
    px = None
    eye_l, eye_r = 3 <= i <= 5, 10 <= i <= 12
    # jaw and cheek structure first, so features lie on top of it
    base = t + 0.12 * (0.5 - j / 16)
    if i in (0, 15) and j >= 8:
        base -= 0.1
    if i in (1, 14) and j >= 12:
        base -= 0.08
    if j >= 14:
        base -= 0.1 + (0.06 if j == 15 else 0)  # the chin turning under
    if (j in (9, 10)) and (i in (2, 3, 12, 13)):
        base += 0.07  # cheekbones
    if j in (9, 10) and i in (4, 11):
        base -= 0.05
    if j == 11 and i in (3, 12):
        base -= 0.07  # the hollow under the bone
    px = skin(base - t)
    # brows: level and clear of the eyes, a skin row between (the General's far brow is cocked a little higher)
    brow_c = at(L["hair"], 0.28 if heavy else 0.4)
    if heavy:
        if j == 5 and (2 <= i <= 6 or 9 <= i <= 13):
            px = brow_c
        if scar and j == 6 and i in (5, 6, 9, 10):
            px = brow_c  # heavy, a little lowered over the nose
    else:
        if j == 5 and (3 <= i <= 6 or 9 <= i <= 12):
            px = brow_c
    if j == 6 and (eye_l or eye_r):
        px = skin(base - t + 0.04)  # a clear lid row
    # eyes: two rows. row 7: lash line over white + iris; row 8: white, iris, pupil. k: 0 outer corner .. 2 inner corner
    if (eye_l or eye_r) and j in (7, 8):
        k = i - 3 if eye_l else 12 - i
        iris = L["iris"]
        ir_d = tuple(int(c * 0.55) for c in iris)
        if j == 7:
            px = [skin(-0.38), tuple(int(c * 0.8) for c in iris), skin(-0.38)][k] if k != 0 else (206, 204, 206)
            px = (46, 34, 36) if k == 2 and False else px
            if k == 0:
                px = (214, 212, 214)
            elif k == 1:
                px = ir_d
            else:
                px = iris
        else:
            px = [(238, 238, 242), (12, 10, 14), iris][k]
            if k == 2:
                px = (226, 224, 230)
        if j == 7 and k == 1:
            px = (244, 246, 255)  # the catchlight
    if (eye_l or eye_r) and j == 9:
        px = skin(-0.2 + (0.0 if i in (3, 12) else -0.05))  # the bag under the eye
    if j == 9 and i in (7, 8):
        px = skin(0.2 if i == 7 else 0.06)  # the nose bridge catching light
    if j == 10 and i in (6, 9):
        px = skin(-0.2)
    if j == 10 and i in (7, 8):
        px = skin(0.1 if i == 7 else -0.04)
    if j == 11 and i in (7, 8):
        px = skin(-0.3)  # under the nose
    if j == 10 and i in (6, 9) or (j == 11 and i in (6, 9) and False):
        px = skin(-0.24)
    if L["stache"] and ((j == 11 and 5 <= i <= 10 and i not in (7, 8)) or (j == 12 and 4 <= i <= 11 and i not in (7, 8))):
        px = hair_px(hq, L, 0.55 if j == 12 else 0.65)
    if L["stache"] and j == 11 and i in (7, 8):
        px = hair_px(hq, L, 0.45)
    # the mouth: stern, never sad; the mood sets the corners
    mood = L["mouth"]
    mc, ms = (122, 56, 54), (150, 84, 78)
    if j == 13 and 6 <= i <= 9:
        px = mc if i in (7, 8) else ms
    if mood == "firm":
        if j == 13 and 5 <= i <= 10:
            px = mc if i in (7, 8) else (136, 70, 66)  # a calm straight line
    elif mood == "grin":  # a confident half-grin on one side
        if j == 13 and i in (10, 11):
            px = ms
        if j == 12 and i == 12:
            px = skin(-0.3)
        if j == 13 and i == 5:
            px = skin(-0.12)
    elif mood == "smirk":  # a thin dry smirk on the scarred side
        if j == 13 and i == 5:
            px = ms
        if j == 12 and i == 4:
            px = skin(-0.3)
        if j == 13 and i == 10:
            px = skin(-0.1)
    elif mood == "stern":  # a hard, level, unamused line with a tight jaw
        if j == 13 and 5 <= i <= 10:
            px = (96, 48, 46)
        if j == 13 and i in (4, 11):
            px = skin(-0.26)
        if j == 12 and 5 <= i <= 10 and i not in (7, 8):
            px = skin(-0.1)
        if j in (12, 13, 14) and i in (2, 13):
            px = skin(-0.24)  # the jaw drawn tight
    elif mood == "serene":
        if j == 13 and i in (5, 10):
            px = ms
        if j == 12 and i in (4, 11):
            px = skin(-0.2)
    else:
        if j == 13 and i in (5, 10):
            px = skin(-0.12)
    if j == 14 and i in (7, 8) and not L["beard"] and mood not in ("firm", "stern"):
        px = skin(0.06)  # the lower lip's light
    if j == 15 and i in (6, 7, 8, 9) and not L["beard"]:
        px = skin(-0.24)  # chin shadow
    if L["beard"] and ((j >= 11 and (i <= 3 or i >= 12)) or j >= 14 or (j == 13 and (i <= 4 or i >= 11)) or (j == 12 and (i <= 3 or i >= 12))):
        px = hair_px(hq, L, 0.55 + (0.08 if j % 2 else 0))
    if L["beard"] and j == 14 and 4 <= i <= 11:
        px = hair_px(hq, L, 0.5)
    if L["stubble"] and j >= 11 and (i * 5 + j * 3) % 11 in (0, 4) and i not in (7, 8) and not (j == 13 and 5 <= i <= 10):
        px = lerp(px, at(L["hair"], 0.35), 0.22)
    if L["lines"] and mood == "stern":
        if j in (7, 8, 9) and i in (2, 13) and (j + i) % 2 == 0:
            px = skin(-0.26)  # crow's feet
        if j == 10 and i in (3, 12):
            px = skin(-0.2)
    if L["lines"]:
        if (j in (10, 11) and i in (4, 11)) or (j == 4 and 3 <= i <= 12 and i % 2 == 1) or (j in (9, 10) and i in (5, 10) and False):
            px = skin(-0.24)
        if j == 12 and i in (2, 13):
            px = skin(-0.2)
    if scar:  # old marks: a nick through the far brow, one on the jaw, dull not pale
        if j == 5 and i == 11:
            px = skin(base - t + 0.04)
        if (j, i) in ((13, 11), (14, 12), (12, 10)):
            px = (128, 78, 70)
    if scar:  # the clouded eye under the scar and the scar itself, over everything else
        if eye_l and j in (7, 8):
            px = (150, 162, 176) if j == 7 else (176, 186, 198) if i != 4 else (128, 140, 156)
            if j == 7 and i == 3:
                px = (206, 208, 214)
        if on_scar == 0:
            px = (240, 214, 202) if (j + i) % 3 else (222, 190, 182)
        elif on_scar == -1:
            px = (176, 98, 92) if j in range(5, 11) else px
        elif on_scar == 1:
            px = (196, 124, 112) if j in range(5, 11) else px
        if j in (7, 8) and on_scar == 0 and eye_l:
            px = (250, 226, 214)
    return px


_STAMP = stamp


def ruby_emblem(c):
    """The emblem for the royal kinds: its blue field turned ruby, the gold tower as it is."""
    if c is None:
        return None
    if c == EMBLEM_COLOURS["B"]:
        return RUBY[3]
    if c == EMBLEM_COLOURS["b"]:
        return RUBY[1]
    return c


def black_emblem(c):
    """The General's emblem: a black tower on ruby, a thin dark-gold outline."""
    if c is None:
        return None
    for key, new in (("B", RUBY[2]), ("b", RUBY[1]), ("G", (26, 26, 34)), ("g", (16, 16, 22)), ("d", (9, 9, 13)), ("o", BRONZE[3]), ("k", BRONZE[1])):
        if c == EMBLEM_COLOURS[key]:
            return new
    return c


MAT = [None]  # the material being painted
FINE = [None]  # the texel being painted before it is coarsened (for rivets and scuffs)


def painter(st):
    P, trim, L = st.plate, st.trim, st.look
    gold_w = st.gold_w

    def stamp(x, y, scale=1, _s=_STAMP):
        e = _s(x, y, scale)
        return ruby_emblem(e) if st.royal else black_emblem(e) if st.ruby else e

    def plate(q, lames=0, rivets=True):
        """A steel plate: light along the face's top edge, a dark lower edge, lame lines every `lames` rows, rivets under the top edge, a few scuffs."""
        f = light(q)
        fi = FINE[0]
        if fi is not None and q.face in ("front", "back", "left", "right") and not st.gamb:
            if rivets and q.j == 1 and q.fw >= 5 and q.fh >= 3 and fi.j % 2 == 0 and fi.i % 4 == 1 and q.i % 2 == 0:
                return at(st.metal, 0.6) if st.ruby else at(st.metal if st.gold_edge else P, 0.95)  # a rivet
            if q.fh >= 3 and q.j > 1 and q.j < q.fh - 1:
                hh = h(fi.i, fi.j, 21)
                if st.ruby:  # a veteran's plate: rust-dark patches low down, dents, scratches, scuffed joints
                    low = MAT[0] in ("leg", "foot", "tasset", "fauld", "knee", "forearm", "cuff")
                    if low and h(fi.i // 4, fi.j // 4, 33) > 0.78 and h(fi.i, fi.j, 34) > 0.15:
                        return RUST[1] if h(fi.i // 4, fi.j // 4, 36) > 0.5 else RUST[2]  # a muted brown patch of rust
                    if MAT[0] in ("knee", "elbow", "cuff", "pauldron") and hh > 0.9:
                        return at(P, f * 0.9 + 0.38)  # scuffed bare metal
                    if hh > 0.975:
                        return at(P, f * 0.95 + 0.35)
                    if hh < 0.025:
                        return at(P, f * 0.25)
                    if (fi.i * 3 + fi.j * 2) % 13 == 0 and h(fi.j, fi.i // 4, 36) > 0.6:
                        return at(P, f * 0.9 + 0.3)  # a long scratch
                elif hh > 0.982:
                    return at(P, f * 0.95 + 0.32)  # a bright scratch
                elif hh < 0.012:
                    return at(P, f * 0.3)  # a dent

        top_edge, low_edge = q.j == 0, q.j == q.fh - 1
        side_edge = q.i == 0 or q.i == q.fw - 1
        if q.face in ("top", "bottom"):
            top_edge = low_edge = False
            side_edge = q.i == 0 or q.i == q.fw - 1 or q.j == 0 or q.j == q.fh - 1
        if lames and q.face not in ("top", "bottom") and q.j % lames == lames - 1 and not low_edge:
            return at(P, f * 0.35)
        if lames and lames > 2 and q.face not in ("top", "bottom") and q.j % lames == 0 and q.j > 0:
            return at(P, f * 0.8 + 0.05)
        if st.royal and q.face in ("front", "back", "left", "right") and q.fh >= 3 and q.fw >= 3:
            if top_edge and (q.fh >= 4 or st.rich):
                return at(trim, 0.7 + f * 0.3)  # the plates are edged in gold along their lit top
            if low_edge and q.fh >= 6 and st.rich:
                return at(trim, 0.28 + f * 0.25)
            if side_edge and st.rich and q.fw >= 5:
                return at(trim, 0.45 + f * 0.35)
            if st.rich and lames > 2 and q.j % lames == 0 and q.j > 0:
                return at(trim, 0.6 + f * 0.3)
        if top_edge:
            return at(trim, 0.55 + f * 0.4) if st.gold_edge and q.face == "front" else at(P, f * 0.9 + 0.2)
        if low_edge:
            return at(P, f * 0.3)
        if side_edge:
            return at(P, f * 0.62)
        mid = 1.0 - abs((q.i + 0.5) / q.fw - 0.4) * 1.4  # a sheen across the middle of the plate
        return at(P, f * (0.55 + 0.25 * max(0.0, mid)) + (0.12 if st.rich else 0.0))

    def round_face(q, R, emblem):
        """A round shield's outward face (local y, z about its centre): gold rim, blue field, the emblem on it."""
        d = math.hypot(q.y, q.z)
        if d >= R - 0.75:
            return at(GOLD, 0.55 + 0.35 * (0.5 - q.y / (2 * R)))
        if emblem:
            e = stamp(int((q.z + 4) * K), int((q.y + 4) * K))
            if e:
                return e
        return at(BLUE, 0.55 + 0.25 * (0.5 - q.y / (2 * R)) - (0.12 if (int(q.z * K) // 2) % 3 == 1 else 0))

    def cape(q, key):
        cl = st.cloak
        top = key == "cape_top"
        rag = key.startswith("rag")
        edge = (q.i < 2 or q.i >= q.fw - 2) and not rag
        trimr = cl.trim
        if q.face == "front":  # the lining, against his back
            if edge:
                return at(trimr, 0.45 if not cl.fur else 0.65)
            if q.j >= q.fh - 1:
                return at(trimr, 0.5)  # the hem's trim
            if cl.lining is CRIMSON or cl.lining is OXBLOOD:  # folds, darker toward the body and the hem
                fold = 0.15 if (q.i // 2) % 3 == 1 else 0.0
                return at(cl.lining, 0.38 + 0.12 * (1 - q.j / q.fh) - fold - 0.06 * (q.j / q.fh))
            return at(cl.lining, 0.12 + 0.12 * (1 - q.j / q.fh)) if cl.lining is BLUE else at(cl.lining, 0.5 + 0.1 * (1 - q.j / q.fh))
        if q.face == "back":
            hem = (not top or not cl.long) and q.j >= q.fh - (1 if rag else 2)
            if cl.fur and hem and not edge:
                return at(GOLD, 0.55 + (0.2 if q.i % 2 else 0.0))  # a gold hem under the fur
            if edge or hem:
                return at(trimr, 0.7 + (0.2 if (q.i + q.j) % 2 else 0) if cl.fur else 0.55)
            if cl.fur and (not top or not cl.long) and q.j >= q.fh - 5:
                return at(FUR, 0.7 + 0.25 * h(q.i, q.j, 4))
            if not top and cl.long and not cl.fur and not st.ruby and q.fh - 6 <= q.j < q.fh - 4 and 3 < q.i < q.fw - 4:
                return at(st.metal, 0.4)  # a band above the hem
            if top and cl.emblem and cl.long:
                e = stamp(q.i - (q.fw - 16) // 2, q.j - 5)
                if e:
                    return e
            if top and not cl.long and cl.emblem:
                e = stamp(q.i - (q.fw - 16) // 2, q.j - 4)
                if e:
                    return e
            fold = 0.25 if (q.i // 2) % 3 == 1 else 0.55
            depth = (q.j + (0 if top else 24)) / 46
            wear = (h(q.i // 2, q.j // 2, 66) - 0.5) * 0.3 + (0.15 if h(q.j, q.i, 67) > 0.95 else 0.0) if st.ruby else 0.0
            return at(cl.outer, fold * (0.75 + 0.35 * (1 - depth)) + 0.05 + (0.15 if cl.outer is IVORY else 0) + wear)
        if q.face == "bottom":
            return at(trimr, 0.5)
        return at(cl.outer, q.i % 2 * 0.1 + light(q) * 0.5)

    def worn_tabard(q):
        """The General's tabard: dark oxblood gone dull and stained, creased, with a black frayed hem and a black stripe."""
        cx = q.fw // 2
        if q.j >= q.fh - 3:
            r = h(q.i, 7, 91)
            if q.j == q.fh - 1:
                return CLOTH[0] if r < 0.5 else at(OXBLOOD, 0.15)
            if q.j == q.fh - 2:
                return CLOTH[0] if r > 0.3 else CLOTH[1]
            return lerp(CLOTH[1], at(OXBLOOD, 0.3), 0.4 + 0.3 * r)
        if q.i in (0, q.fw - 1):
            return at(OXBLOOD, 0.12)
        hv = heraldry(q)
        if hv:
            return hv
        v = 0.64 + 0.1 * (1 - q.j / q.fh) - 0.14 * (q.j / q.fh) - (0.12 if (q.i // 2) % 3 == 1 else 0.0)
        if cx - 6 < q.i < cx + 5 and q.j < q.fh * 0.5:
            v += 0.05  # faded where the sun reaches
        if h(q.i // 2, q.j // 2, 77) > 0.82:
            v -= 0.2  # a stain
        if h(q.i, q.j, 78) > 0.96:
            v += 0.12  # a worn thread
        return at(OXBLOOD, v)

    def heraldry(q):
        """Plain heraldry in place of the city's emblem: the royals' double gold stripe (the champion's with a ruby band and a diamond), the
        General's black stripe between thin bronze lines."""
        cx = q.fw // 2
        if st.royal:
            if st.rich and abs(2 * q.i + 1 - 2 * cx) + 2 * abs(q.j - 7) <= 5:
                return at(GOLD, 0.7 if abs(2 * q.i + 1 - 2 * cx) + 2 * abs(q.j - 7) < 5 else 0.5)
            if 2 <= q.j <= q.fh - 4:
                if q.i in (cx - 3, cx + 2):
                    return at(GOLD, 0.62)
                if st.rich and cx - 3 < q.i < cx + 2:
                    return at(RUBY, 0.55 - (0.12 if q.i % 2 else 0.0))
        elif st.ruby and q.j <= q.fh - 3:
            if cx - 2 <= q.i <= cx + 1:
                return CLOTH[1] if q.i in (cx - 1, cx) else CLOTH[2]  # a wide black stripe
            if q.i in (cx - 3, cx + 2):
                return at(st.metal, 0.6)  # edged in tarnished bronze
        return None

    def bev(q):
        """An edge bevel as a tone shift: lit on the top and left edges of a side face, dark on the bottom and right."""
        if q.face in ("top", "bottom"):
            return 0.12 if (q.i in (0, q.fw - 1) or q.j in (0, q.fh - 1)) else 0.0
        return (0.2 if q.j == 0 or q.i == 0 else 0.0) - (0.14 if q.j == q.fh - 1 or q.i == q.fw - 1 else 0.0)

    def forged(q, seed, lo=0.2, span=0.42):
        """Forged steel: tone from the light, hammered variation in patches, pits and scratches picked tones, bevelled edges."""
        f = light(q)
        v = lo + f * span + (h(q.i // 2, q.j // 2, seed) - 0.5) * 0.14 + bev(q)
        hh = h(q.i, q.j, seed + 1)
        if hh > 0.965:
            v -= 0.16  # a pit
        elif hh < 0.02:
            v += 0.2  # a bright nick
        if (q.i * 3 + q.j) % 11 == 0 and h(q.j, q.i // 5, seed + 2) > 0.8:
            v += 0.15  # a scratch
        return at(STEEL, v)

    TOWER = ("X.X.X", "XXXXX", ".XXX.", ".X.X.", ".XXX.", ".XXX.", "XXXXX")

    def colour(mat, q):
        f = light(q)
        FINE[0] = q
        MAT[0] = mat
        if mat not in ("tabard", "shield", "cape", "face", "hair", "mail", "quilt", "skin", "buckler", "tower", "horsehair", "sash", "sash_tail", "knot", "pennon", "blade", "clasp", "baldric") \
                and not mat.startswith("w_"):
            q = coarse(q)
        # ---- heads
        if mat == "face":
            return face_px(q, L)
        if mat in ("hair", "beard"):
            return hair_px(q, L, 0.62 if mat == "hair" else 0.5)
        if mat == "skin":
            return at(L["skin"], L["tone"] - 0.05)
        if mat == "circlet":
            if q.face in ("top", "bottom"):
                return None
            if q.face == "front" and q.fw // 2 - 1 <= q.i <= q.fw // 2 and 1 <= q.j <= 2:
                return RUBY[3] if q.j == 1 else RUBY[1]  # a ruby
            return at(GOLD, 0.55 + f * 0.4 - (0.3 if q.j == q.fh - 1 else 0))
        if mat == "prong":
            return at(GOLD, 0.5 + f * 0.45)
        if mat == "helm":
            if q.face == "front":
                if q.j == 3 and 1 <= q.i <= q.fw - 2:  # the eye slit
                    return CLOTH[0]
                if q.j == 2 and 1 <= q.i <= q.fw - 2:
                    return at(P, 0.85)  # the brow over it
                if q.j >= 5 and q.i >= q.fw // 2 + 1 and (q.i + q.j) % 2 == 0 and q.j < q.fh - 1:  # breaths
                    return CLOTH[1]
                if q.i == q.fw // 2 and q.j > 3:
                    return at(P, 0.8)  # the ridge down the face
            if q.face == "top" and q.i == q.fw // 2:
                return at(P, 0.9)
            if q.j == q.fh - 1 and q.face in ("front", "left", "right", "back"):
                return at(trim, 0.5 + f * 0.3)  # the helm's rim
            if q.face in ("left", "right") and q.j == q.fh - 3 and q.i % 2 == 0:
                return at(trim, 0.7)  # rivets of the rim band
            return plate(q, rivets=False)
        if mat == "beak":
            if q.face == "front" and q.j in (1, 2) and q.i not in (0, q.fw - 1) and q.i % 2 == 1:
                return CLOTH[0]  # breathing holes
            return plate(q)
        if mat == "comb":
            return at(trim, 0.4 + f * 0.5) if q.face in ("top", "front") else at(P, f * 0.8)
        if mat == "dome":  # kettle / sallet skull
            if q.face == "top" and q.i == q.fw // 2:
                return at(P, 0.95)
            if q.face in ("front", "left", "right", "back") and q.j == q.fh - 1:
                return at(trim, 0.5 + f * 0.3)
            return plate(q)
        if mat == "brim":
            if q.face == "top":
                return at(P, 0.55 + 0.3 * (1 - abs(q.i / q.fw - 0.5)) + (0.1 if (q.i + q.j) % 5 == 0 else 0))
            if q.face == "bottom":
                return at(P, 0.2)
            return at(trim, 0.45 + f * 0.4)
        if mat == "visor":
            if q.face == "front" and q.j == 1 and 1 <= q.i <= q.fw - 2:
                return CLOTH[0]
            if q.face == "front" and q.j == 2 and q.i % 2 == 0 and 0 < q.i < q.fw - 1:
                return CLOTH[1]  # breaths under the slit
            return plate(q)
        if mat == "mask":  # the face mask in the plate's silver: a gilt brow ridge, eye slits, a nose ridge, a mouth slit
            if q.face == "front":
                if q.j == 2 and q.i in (1, 2, 4, 5):
                    return CLOTH[0]
                if q.j == 1 and 1 <= q.i <= q.fw - 2:
                    return at(GOLD, 0.95)
                if q.i == q.fw // 2 and 2 <= q.j <= 4:
                    return at(P, 1.0)
                if q.j == q.fh - 1 and 2 <= q.i <= 4:
                    return CLOTH[1]
                if q.i in (0, q.fw - 1):
                    return at(GOLD, 0.6)
                return at(P, 0.55 + 0.35 * (1 - abs(q.i - 3) / 3))
            return at(GOLD, 0.5) if q.i in (0, q.fw - 1) else at(P, 0.4 + f * 0.45)
        if mat == "greathelm":
            if st.royal and q.face == "front" and q.j in (1, 2) and abs(q.i - q.fw // 2) <= 1:
                if q.i == q.fw // 2:
                    return at(RUBY, 0.95 if q.j == 1 else 0.65)  # a ruby set in gold in the brow, two units tall
                return at(GOLD, 0.85)
            if q.face == "front":
                if q.j == 3 and 1 <= q.i <= q.fw - 2:
                    return CLOTH[0]  # the visor's slit
                if q.i == q.fw // 2 and 3 < q.j <= 6:
                    return CLOTH[0]  # and its stem: a cross
                if q.i == q.fw // 2 and q.j < 3:
                    return at(trim, 0.85)
                if q.j >= 6 and q.i >= q.fw // 2 + 2 and (q.i + q.j) % 2 == 0 and q.j < q.fh - 1:
                    return CLOTH[1]
            if q.j == q.fh - 1 and q.face in ("front", "left", "right", "back"):
                return at(trim, 0.55 + f * 0.3)
            if q.face in ("left", "right", "back") and q.j == 3:
                return at(trim, 0.6)  # a gilt band around the brow
            return plate(q)
        if mat == "crest":
            return at(GOLD, 0.5 + f * 0.45 - (0.2 if q.j == q.fh - 1 else 0))
        if mat == "plume":
            streak = h(q.i, q.j, 7) > 0.6
            if q.key.startswith("plume2") and q.face in ("left", "right", "top") and q.i >= q.fw - 2:
                return at(GOLD, 0.6 + f * 0.3)  # gold tips
            return at(st.accent, f * (0.7 if streak else 0.95) + 0.1)
        if mat == "horsehair":
            streak = (q.i + q.j // 2) % 3 == 0 or h(q.i, q.j, 3) > 0.72
            tip = q.face != "top" and q.j >= q.fh - 2 and q.fh > 6
            return at(st.accent, f * (0.5 if streak else 0.9) + 0.18 + (0.12 if tip else 0))
        if mat == "mail":
            return at(P if P is not STEEL else STEEL, 0.28 + 0.3 * ((q.i + q.j) % 2) + f * 0.22)
        if mat == "quilt":
            seam = (q.i + q.j) % 5 == 0 or (q.i - q.j) % 5 == 0
            return at(GAMB, f * 0.45 + (0.0 if seam else 0.38))
        # ---- body
        if mat == "gorget":
            if st.ruby and q.face in ("front", "left", "right", "back") and q.j == 0:
                return at(STEEL, 0.7 + f * 0.25)  # a worn bright rim
            return plate(q, lames=1)
        if mat == "cuirass":
            if q.face == "front" and q.j in (q.fh - 3,):
                return at(P, f * 0.4)
            return plate(q)
        if mat == "breast":
            if q.face == "front" and q.i == q.fw // 2:
                return at(STEEL, 0.78) if st.ruby else at(P, 0.95)  # the keel of the breastplate
            if st.ruby and q.face == "front" and q.j == q.fh - 1:
                return at(st.metal, 0.75)  # a tarnished band across the chest
            if q.face == "front" and q.j == 0:
                return at(trim, 0.6 + f * 0.3) if st.gold_edge else at(P, f + 0.1)
            return plate(q)
        if mat == "fauld":
            return plate(q, lames=2)
        if mat == "tasset":
            return plate(q, lames=3)
        if mat == "belt":
            if q.face == "front" and q.fw // 2 - 1 <= q.i <= q.fw // 2:
                return at(st.metal, 0.7 if q.i == q.fw // 2 - 1 else 0.5)  # the buckle
            return at(LEATHER, f * 0.8)
        if mat == "tabard":  # texels: the emblem on its breast, a gold edge and hem
            if q.face not in ("front", "back"):
                return at(st.tab, f * 0.6)
            if st.ruby:
                return worn_tabard(q)
            if st.royal:  # white, a ruby border and hem with a gold line inside
                if q.i in (0, q.fw - 1) or q.j >= q.fh - 2:
                    return at(RUBY, 0.6 + 0.2 * (q.j == q.fh - 1) - 0.15 * (q.i % 2))
                if q.j == q.fh - 3 or q.i in (1, q.fw - 2):
                    return at(GOLD, 0.62)
            elif q.i in (0, q.fw - 1) or q.j >= q.fh - 2:
                return CLOTH[1] if (st.ruby and q.j >= q.fh - 2) else at(st.metal, st.tab_edge)
            if st.royal or st.ruby:
                hv = heraldry(q)
                if hv:
                    return hv
            else:
                e = stamp(q.i - (q.fw - 16) // 2, q.j - 1)
                if e:
                    return e
            fold = 0.5 if (q.i // 2) % 3 == 1 else 0.6
            if st.tab is WHITE:
                return at(WHITE, 0.62 + 0.14 * (1 - q.j / q.fh) - (0.14 if (q.i // 2) % 3 == 1 else 0))
            return at(st.tab, fold * (0.75 + 0.3 * (1 - q.j / q.fh)) + (0.12 if st.ruby else 0) + (0.05 if st.ruby and (q.i // 2) % 3 == 1 else 0))
        if mat == "baldric":  # worn leather, cracked, edge-stitched, a stud now and then
            if q.face not in ("front", "back"):
                return at(LEATHER, f * 0.5)
            if q.i in (0, q.fw - 1):
                return at(LEATHER, 0.08)
            if q.i in (1, q.fw - 2) and q.j % 3 == 0:
                return at(LEATHER, 0.85)  # a stitch
            if q.i == q.fw // 2 and q.j % 8 == 4:
                return at(st.metal, 0.7)  # a stud
            v = 0.32 + 0.12 * h(q.i // 2, q.j // 3, 41) + (0.0 if q.face == "front" else -0.08)
            if h(q.i, q.j, 42) > 0.94:
                v -= 0.22  # a crack
            return at(LEATHER, v)
        if mat in ("sash", "sash_tail"):  # the sergeant's sash: crimson silk with a gold stitched edge, a gold fringe on the tails
            if q.face not in ("front", "back"):
                return at(CRIMSON, f * 0.6)
            if mat == "sash_tail" and q.j >= q.fh - 2:
                return at(GOLD, 0.35 + (0.4 if q.i % 2 else 0.1) + (0.15 if q.j == q.fh - 1 else 0))
            if q.i in (0, q.fw - 1):
                return at(GOLD, 0.5 if q.face == "front" else 0.35)
            fold = 0.1 if (q.j // 3) % 4 == 2 else 0.0
            return at(CRIMSON, 0.55 + 0.2 * (1 - q.i / max(1, q.fw)) - fold + (0.06 if q.i == 1 else 0)) if q.face == "front" else at(CRIMSON, 0.3)
        if mat == "knot":
            if q.face in ("top", "bottom"):
                return at(CRIMSON, 0.25)
            return at(CRIMSON, 0.7 - 0.2 * ((q.i + q.j) % 3 == 0) + 0.2 * (q.j == 0)) if q.j != q.fh - 1 else at(CRIMSON, 0.3)
        if mat == "pauldron":
            if st.ruby and q.key.endswith((".1", ".5")) and (q.face == "top" and (q.i in (0, q.fw - 1) or q.j in (0, q.fh - 1)) or q.face in ("front", "left", "right") and q.j == 0):
                return at(STEEL, 0.62 + f * 0.25)  # lit along the upper edge, cool worn steel
            if st.royal and q.face == "top" and q.key.endswith(".1") and q.fw >= 4 and q.fh >= 4:
                gi, gj = q.i - (q.fw // 2 - 1), q.j - (q.fh // 2 - 1)
                if 0 <= gi < 2 and 0 <= gj < 2:
                    return at(RUBY, 0.95 if (gi, gj) == (0, 0) else 0.7 - 0.1 * gj)  # a ruby on the shoulder, two units
                if -1 <= gi <= 2 and -1 <= gj <= 2 and not (gi in (-1, 2) and gj in (-1, 2)):
                    return at(GOLD, 0.8)  # its setting
            if st.big_pauldron and q.face == "top" and q.i == q.fw // 2:
                return at(trim, 0.8)
            return plate(q, lames=2)
        if mat == "spike":
            return at(trim, 0.4 + f * 0.55)
        if mat in ("arm", "forearm"):
            return plate(q, lames=3)
        if mat == "elbow":  # the elbow cop: a rounded plate with a boss
            if q.face == "front" and q.i == q.fw // 2 and q.j == 1:
                return at(trim, 0.9)
            return plate(q)
        if mat == "cuff":
            if st.ruby and q.face != "bottom" and h(q.i, q.j, 17) > 0.8:
                return at(P, f * 0.9 + 0.3)  # scuffed bare metal
            if q.j == 0 and q.face != "bottom":
                return at(trim, 0.45 + f * 0.4)
            return plate(q, lames=2)
        if mat == "leg":
            return plate(q, lames=6)
        if mat == "knee":
            if q.face == "front" and q.i == q.fw // 2 and q.j == 1:
                return at(trim, 0.85)  # the knee cop's boss
            return plate(q)
        if mat == "foot":
            return plate(q, lames=1)
        if mat == "shield":  # the guard's kite shield on his back: the emblem itself, its outline the shield's
            if q.face == "back":  # the face shown to the world (the shield hangs facing back)
                x0, y0, w, _ = SHIELD[int(q.key.rsplit(".", 1)[1])]
                e = stamp(1 + q.i + round((3.5 - (x0 + w)) * K), 1 + q.j + round(y0 * K))
                return e or EMBLEM_COLOURS["o"]
            if q.face == "front":
                return at(LEATHER, f * 0.6)  # the inside, against his back
            return at(P, f * 0.45)
        if mat == "buckler":  # a round shield strapped to the left arm, facing outward (+x)
            if q.face == "left":
                return round_face(q, st.buckler, st.buckler >= 5)
            if q.face == "right":
                return at(LEATHER, f * 0.7)
            return at(GOLD, 0.35 + f * 0.4)
        if mat == "tower":  # the royal shield: gilt rim, the crowned tower large on a blue field
            if q.face == "back":
                return at(LEATHER, 0.3 + f * 0.4)
            if q.face != "front":
                return at(GOLD, 0.3 + f * 0.45)
            hw = 7.5 if q.y < 6 else 6.5 if q.y < 9 else 5 if q.y < 12 else 3 if q.y < 14 else 1.5
            if abs(q.x) >= hw - 1 or q.y < -12:
                return at(GOLD, 0.55 + 0.35 * (0.5 - q.x / 15))
            if abs(q.x) < 0.5 or abs(q.y + 1) < 0.5:
                return at(GOLD, 0.6)  # the gilt lines parting the field
            ruby_q = (q.x < 0) != (q.y > -1)  # quarterly, white and ruby
            fold = int(q.x * K) // 2 % 4 == 1
            if ruby_q:
                return at(RUBY, 0.55 + 0.1 * (0.5 - q.y / 28) - (0.1 if fold else 0))
            return at(WHITE, 0.72 + 0.1 * (0.5 - q.y / 28) - (0.12 if fold else 0))
        if mat == "cape":
            return cape(q, q.key)
        if mat == "collar":
            if q.j == 0 and q.face not in ("top", "bottom") or q.face == "top" and q.j == 0:
                if st.ruby:
                    return at(st.furc, 0.3 + 0.3 * h(q.i, q.j, 2))  # rough fur
                return at(st.cloak.trim, 0.6 + f * 0.3) if not st.fur else at(st.furc, 0.7 + 0.25 * h(q.i, q.j, 2))  # the gilt edge / the fur
            if st.fur:
                return at(st.furc, 0.5 + 0.2 * f + 0.25 * h(q.i, q.j, 6))
            if q.face == "front":
                return at(OXBLOOD if st.ruby else GOLD, 0.2)  # the lining, seen behind the head
            return at(BLUE, f * 0.75 + (0.1 if q.i % 2 == 0 else 0))
        if mat == "drape":
            if st.fur:
                return at(st.furc, (0.12 if st.ruby else 0.35) + 0.15 * f + (0.4 if st.ruby else 0.3) * h(q.i, q.j, 8) + (0.15 if st.ruby and h(q.j, q.i, 9) > 0.93 else 0))
            if q.face in ("front", "back", "left", "right") and q.j == q.fh - 1:
                return at(GOLD, 0.55)
            return at(BLUE if st.cloak.outer is not CLOTH else CLOTH, f * 0.8 + 0.1) if st.cloak.outer is not CLOTH else at(BLUE, f * 0.6 + 0.05)
        if mat == "clasp":
            if (st.royal or st.gem) and q.face == "front" and 1 <= q.i <= q.fw - 2 and 1 <= q.j <= q.fh - 2:
                return at(st.gemr, 0.95 if (q.i, q.j) == (1, 1) else 0.62)  # a ruby set in the clasp
            return at(GOLD, 0.45 + f * 0.5) if q.face != "bottom" else GOLD[0]
        if mat == "chain":
            return at(st.metal, 0.7 if q.i % 2 == 0 else 0.4)
        # ---- weapons
        if mat == "blade":  # a sword blade: a fuller down the middle, a bright edge, a few fine scratches
            if q.face in ("front", "back"):
                if q.i in (q.fw // 2 - 1, q.fw // 2) and q.j > 1 and q.fw >= 6:
                    return at(BLADE, 0.12 if q.i == q.fw // 2 - 1 else 0.85)  # the fuller: a groove, shadowed then lit
                if q.i == 0 or q.i == q.fw - 1:
                    return at(BLADE, 1.0 if q.i == q.fw - 1 else 0.7)  # the edge
                v = 0.46 + 0.22 * (q.i / q.fw) + (0.08 if q.j < 2 else 0)
                if (q.i * 5 + q.j) % 17 == 0 and h(q.j, q.i, 91) > 0.5:
                    v -= 0.2
                return at(BLADE, v)
            return at(BLADE, 0.4 + f * 0.5)
        if mat == "guard":
            if st.royal and abs(q.i + 0.5 - q.fw / 2) < q.fw * 0.3:
                return at(SILVER, 0.55 + f * 0.45)  # a silver crossguard, gilt at the ends
            return at(trim if gold_w else STEEL, 0.4 + f * 0.5)
        if mat == "grip":
            return at(LEATHER, 0.3 + (0.4 if q.j % 2 == 0 else 0.1))
        if mat == "pommel":
            return at(GOLD if gold_w else PEWTER, 0.4 + f * 0.5)
        if mat == "w_wood":
            base = 0.42 + (0.22 if q.i == 0 else -0.1 if q.i == q.fw - 1 else 0.0)
            return at(WOOD, base + (0.3 if h(q.i, q.j, 12) > 0.8 else 0) - (0.25 if h(q.i, q.j // 3, 13) > 0.85 else 0) + (f - 0.6) * 0.3)
        if mat == "w_iron":
            hh = h(q.i, q.j, 81)
            v = 0.28 + f * 0.5 + bev(q) + (h(q.i // 2, q.j // 2, 82) - 0.5) * 0.1
            if hh > 0.97:
                v += 0.2  # a bright nick
            elif hh < 0.02:
                v -= 0.15
            return at(STEEL, v)
        if mat == "w_blade":  # a blade: the cutting edge bright on the +x side, the spine darker, a fuller down the middle
            if q.face in ("front", "back"):
                edge = q.i == q.fw - 1 if q.face == "front" else q.i == 0
                spine = q.i == 0 if q.face == "front" else q.i == q.fw - 1
                if edge:
                    return at(BLADE, 0.98)
                if spine:
                    return at(BLADE, 0.28)
                if q.i == q.fw // 2 and q.fw > 3:
                    return at(BLADE, 0.4)
                v = 0.55 + 0.25 * (q.i / max(1, q.fw)) + (0.08 if q.j == 0 else 0)
                if (q.i * 3 + q.j * 2) % 13 == 0 and h(q.j, q.i, 92) > 0.45:
                    v -= 0.22  # a scratch
                if q.fh >= 6 and q.j == q.fh - 1:
                    v -= 0.12
                return at(BLADE, v)
            return at(BLADE, 0.45 + f * 0.4)
        if mat == "w_glaive":  # the glaive's broad blade: edge bright on +x, the spine dark, a fuller groove, gilt etched border
            if q.face in ("front", "back"):
                edge = q.i == q.fw - 1 if q.face == "front" else q.i == 0
                spine = q.i == 0 if q.face == "front" else q.i == q.fw - 1
                if edge:
                    return at(BLADE, 1.0)
                if spine:
                    return at(BLADE, 0.3)
                fx = q.i if q.face == "front" else q.fw - 1 - q.i
                if fx == 2 or (fx == 3 and q.fw > 8):
                    return at(BLADE, 0.32)  # the fuller's shadow
                if fx == 1:
                    return at(BLADE, 0.88)  # the ridge beside it
                if q.i % 2 == 0 and q.j % 5 == 0 and q.fw > 8 and 3 < fx < q.fw - 3:
                    return at(GOLD, 0.7)  # etched gilt ticks
                return at(BLADE, 0.58 + 0.3 * fx / max(1, q.fw) + (0.1 if q.j == 0 else 0))
            return at(BLADE, 0.4 + f * 0.5)
        if mat == "w_tassel":
            if q.j < 2:
                return at(GOLD, 0.75 - 0.2 * (q.j == 1))
            return at(st.accent, (0.9 if q.i % 2 else 0.5) * (1.0 - 0.25 * q.j / q.fh) + 0.12) if q.j < q.fh - 1 else at(GOLD, 0.6)
        if mat == "w_ruby":
            if q.face in ("top", "bottom"):
                return at(st.gemr, 0.4)
            if (q.i, q.j) == (0, 0):
                return st.gemr[4]  # a glint
            return at(st.gemr, 0.45 + f * 0.5 + (0.1 if q.i == 0 else 0))
        if mat == "w_gold":
            return at(st.metal, 0.4 + f * 0.55 - (0.25 if q.j == q.fh - 1 and q.face not in ("top", "bottom") else 0))
        if mat == "w_leather":
            return at(LEATHER, 0.25 + (0.5 if q.j % 3 == 0 else 0.0) + f * 0.2)
        if mat == "w_cord":  # the tassel under a spearhead: blue strands tied in gold
            if q.j < 2:
                return at(GOLD, 0.65)
            return at(BLUE, (0.85 if q.i % 2 else 0.55) * (1.0 - 0.2 * q.j / q.fh) + 0.1)
        if mat == "w_string":
            return at(PEWTER, 0.8)
        if mat == "w_bolt":
            return at(WOOD, 0.8) if q.face not in ("top", "bottom") else at(PEWTER, 0.7)
        if mat == "w_hammer":  # the war hammer's head: dark steel bevelled bright, a gilt band
            if q.face in ("front", "back") and (q.i in (0, q.fw - 1) or q.j in (0, q.fh - 1)):
                return at(STEEL, 0.98 if q.j == 0 or q.i == 0 else 0.6)
            if q.face in ("front", "back") and q.i == q.fw // 2 and q.j == q.fh // 2:
                return at(STEEL, 0.25)  # a nail head
            return at(STEEL, f * 0.95 + 0.22 + (0.12 if q.i == 0 else 0))
        if mat == "w_hblock":  # the hammer's head: dark forged steel, gilt inlay lines, the Capital's tower inlaid on each side
            if q.face in ("front", "back") and q.fw > 6 and q.fh > 6:
                if q.j in (2, q.fh - 3) and 2 <= q.i <= q.fw - 3 and q.i % 4 != 3:
                    return at(OXBLOOD, 0.8)  # engraved lines gone dark with dried blood
            if q.face in ("left", "right") and q.fw >= 8 and q.fh >= 12:
                i0, j0 = (q.fw - 5) // 2, (q.fh - 7) // 2
                if 0 <= q.i - i0 < 5 and 0 <= q.j - j0 < 7 and TOWER[q.j - j0][q.i - i0] == "X":
                    return at(OXBLOOD, 0.55 + 0.3 * (1 - (q.j - j0) / 7))
                if q.i in (2, q.fw - 3) and 2 <= q.j <= q.fh - 3 or q.j in (2, q.fh - 3) and 2 <= q.i <= q.fw - 3:
                    return at(OXBLOOD, 0.45)  # the inlaid frame
            if q.face in ("front", "back", "left", "right") and (q.j == 0 or q.i == 0):
                return at(STEEL, 0.82)  # the one controlled highlight: a thin worn bright edge
            return forged(q, 31, 0.3, 0.42)
        if mat == "w_hface":  # the striking face: polished and scuffed, bluish heat at the rim
            if q.face == "front":
                d = max(abs(q.i + 0.5 - q.fw / 2) / (q.fw / 2), abs(q.j + 0.5 - q.fh / 2) / (q.fh / 2))
                if q.i in (0, q.fw - 1) or q.j in (0, q.fh - 1):
                    return at(STEEL, 0.98 if q.i == 0 or q.j == 0 else 0.55)  # the rim's bevel
                if d > 0.78:
                    return lerp(at(STEEL, 0.5), (74, 86, 150), 0.55 + 0.3 * h(q.i, q.j, 41))  # heat tint
                di = math.hypot((q.i + 0.5 - q.fw * 0.5) / (q.fw * 0.5), (q.j + 0.5 - q.fh * 0.55) / (q.fh * 0.5))  # the worn spot, a little low of centre
                if di < 0.36 or (di < 0.46 and (q.i + q.j) % 2 == 0):
                    v = 0.58 - 0.25 * di + (h(q.i // 2, q.j // 2, 42) - 0.5) * 0.14
                    if (q.i + q.j * 2) % 9 == 0 and h(q.j, q.i, 43) > 0.4:
                        v -= 0.3  # a worn scratch
                    return at(STEEL, v)
                v = 0.2 + 0.16 * (1 - d) + (h(q.i // 2, q.j // 2, 47) - 0.5) * 0.12  # blackened steel around it
                if (q.i - q.j) % 7 == 0 and h(q.i, q.j // 3, 44) > 0.78:
                    v += 0.14
                if h(q.i, q.j, 45) > 0.975:
                    v -= 0.1
                return at(STEEL, v)
            return forged(q, 46, 0.18, 0.4)
        if mat == "w_hpeen":  # peen and spike: dark body, polished contrasting tip
            if q.key in ("peen3", "topspike"):
                return at(STEEL, 0.6 + f * 0.3 + bev(q) * 0.5)
            return forged(q, 51, 0.16, 0.38)
        if mat == "w_langet":  # riveted steel straps down the haft
            if q.face in ("front", "back", "left", "right") and q.j % 6 == 2 and q.i == q.fw // 2:
                return at(STEEL, 1.0)  # a rivet
            if q.face in ("front", "back", "left", "right") and q.j % 6 == 3 and q.i == q.fw // 2:
                return at(STEEL, 0.15)  # its shadow
            return at(STEEL, 0.32 + f * 0.5 + bev(q) * 0.6)
        if mat == "w_hgrip":  # leather wound in a spiral, stitched along the turns
            u = q.i + q.j
            if u % 6 == 5:
                return at(LEATHER, 0.0)  # the seam between turns
            if u % 6 == 0:
                return at(LEATHER, 0.95) if q.j % 4 == 0 else at(LEATHER, 0.78)  # the turn's lit edge, a stitch every fourth row
            return at(LEATHER, 0.34 + 0.12 * ((u // 6) % 2) + 0.14 * f + (h(q.i, q.j, 61) - 0.5) * 0.1)
        if mat == "w_haft":  # wood with a grain, a knot or two, a lit edge
            col = (q.i * 7 + q.j // 6 * 3) % 5
            v = 0.5 + [0.0, 0.1, -0.08, 0.16, 0.04][col] + (f - 0.6) * 0.3
            if h(q.i, q.j // 2, 71) > 0.93:
                v += 0.16
            if h(q.i // 2, q.j // 9, 72) > 0.95 and q.j % 9 < 3:
                v -= 0.2  # a knot
            return at(WOOD, v + (0.12 if q.i == 0 else -0.08 if q.i == q.fw - 1 else 0))
        if mat == "pennon":
            if q.i == 0 or q.j == q.fh - 1 or q.j == 0:
                return at(GOLD, 0.6)
            return at(BLUE, 0.55 + 0.1 * (q.i % 2))
        raise ValueError(mat)

    return colour


# the kite shield: the emblem's own outline in boxes (x, y, width, height), one emblem texel to a texel, narrowing to the point
SHIELD = [(-3.5, 0, 7, 5), (-3, 5, 6, 1), (-2.5, 6, 5, 0.5), (-1.5, 6.5, 3, 0.5), (-0.5, 7, 1, 0.5)]


# ---------------------------------------------------------------------------------------------- the model

class SM(Model):
    """Model drawn s times bigger (the General): sizes stay whole texels (halves), root parts are lowered so the feet stay on the ground."""

    def __init__(self, s, *a):
        super().__init__(*a)
        self.s = s

    def part(self, name, parent, pivot, rot=(0, 0, 0)):
        s = self.s
        px, py, pz = pivot
        Model.part(self, name, parent, (px * s, py * s - (24 * (s - 1) if parent is None else 0), pz * s), rot)

    def part_abs(self, name, parent, pivot, rot):
        Model.part(self, name, parent, pivot, rot)

    def sz(self, v):
        return v if v == 0 else max(0.5, round(v * self.s * 2) / 2)

    def box(self, pname, mat, x, y, z, w, hh, d, mirror=False, key=None):
        s = self.s
        Model.box(self, pname, mat, x * s, y * s, z * s, self.sz(w), self.sz(hh), self.sz(d), mirror, key)

    def limb(self, name, side, *boxes, mat):
        s = self.s
        for i, (x, y, z, w, hh, d) in enumerate(boxes):
            m = mat[i] if isinstance(mat, (list, tuple)) else mat
            key = f"{name.replace('left_', 'right_')}.{i}"
            W = self.sz(w)
            if side < 0:
                Model.box(self, name, m, x * s, y * s, z * s, W, self.sz(hh), self.sz(d), key=key)
            else:
                Model.box(self, name, m, -x * s - W, y * s, z * s, W, self.sz(hh), self.sz(d), True, key=key)


def build_body(m, st):
    """Torso, legs, arms (rest pose of the arms is set by the caller through ARMS)."""
    b = m.box
    quilt = "quilt" if st.gamb else "cuirass"
    m.part("body", None, (0, 0, 0))
    b("body", quilt, -4, 0, -2, 8, 12, 4)
    b("body", "breast", -3, 1, -3, 6, 6, 1)
    b("body", "gorget", -3, -1, -2.5, 6, 1, 5)
    if st.big_pauldron:
        b("body", "gorget", -4.2, -2.6, -3.2, 8.4, 2.4, 6.4, key="gorget2")  # a thick neck gorget
    b("body", "belt", -4.5, 9, -2.5, 9, 1, 5)
    b("body", "fauld", -4.5, 10, -2.5, 9, 3, 5)
    b("body", "tabard", -4.5, 10, -3.1, 9, 10, 0, key="tabard_front")
    if st.sash:  # a clean diagonal band from the right shoulder to a knot at the left hip, tails over the tabard, the same band round the back
        ang = -0.585
        m.part("sash", "body", (-3.4, -0.4, -3.0), (0, 0, ang))
        b("sash", "sash", -1.3, 0, -0.5, 2.6, 11.4, 0.5)
        m.part("sash_back", "body", (-3.4, -0.4, 2.0), (0, 0, ang))
        b("sash_back", "sash", -1.3, 0, 0, 2.6, 11.4, 0.5, key="sash_back")
        b("body", "knot", 1.6, 8.2, -3.9, 3, 3, 1.2, key="knot")
        m.part("tail_a", "body", (2.4, 10.8, -3.5), (0, 0, 0.1))
        b("tail_a", "sash_tail", -0.8, 0, -0.5, 1.8, 6.5, 0.5, key="tail_a")
        m.part("tail_b", "body", (3.6, 10.6, -3.6), (0, 0, -0.16))
        b("tail_b", "sash_tail", -0.8, 0, -0.5, 1.8, 5.0, 0.5, key="tail_b")
    if st.baldric:  # a worn leather baldric from the left shoulder to the right hip, the other way to the hammer's haft
        ang = 0.585
        m.part("baldric", "body", (3.4, -0.2, -3.0), (0, 0, ang))
        b("baldric", "baldric", -1.2, 0, -0.5, 2.4, 11.2, 0.5)
        m.part("baldric_back", "body", (3.4, -0.2, 2.0), (0, 0, ang))
        b("baldric_back", "baldric", -1.2, 0, 0, 2.4, 11.2, 0.5, key="baldric_back")
        b("body", "w_gold", -4.4, 8.6, -3.7, 2, 2, 0.8, key="bbuckle")  # a dull bronze buckle at the hip
    if st.mail:
        b("body", "mail", -4.5, -3, -3, 9, 3, 6)
    if st.head == "royal_shield" or st.head == "royal_guard" and False:
        pass
    # arms
    for side, name in ((RIGHT, "right_arm"), (LEFT, "left_arm")):
        m.part(name, None, (5 * side, 2, 0), (0, 0, 0))
        arm_mat = "quilt" if st.gamb else "arm"
        fore = name.replace("_arm", "_forearm")
        if st.big_pauldron:
            m.limb(name, side, (-3, -2, -2, 4, 7.5, 4), (-6, -5, -4, 8.5, 4, 8), (-6.5, -1, -3.5, 7.5, 2.5, 7),
                   (-6, 1.5, -3.2, 7, 2, 6.4), (-5.5, 3.5, -2.9, 6, 1.5, 5.8),
                   (-6.5, -5.8, -4.6, 9.5, 1, 9.2), (-3, -6.8, -3.5, 2, 1, 7),
                   mat=[arm_mat, "pauldron", "pauldron", "pauldron", "pauldron", "pauldron", "pauldron"])  # a heavy brow plate and a ridge on top
        else:
            m.limb(name, side, (-3, -2, -2, 4, 7.5, 4), (-4, -3, -3, 5, 4, 6), (-4, 0, -2.5, 5, 2, 5), mat=[arm_mat, "pauldron", "pauldron"])
        # the elbow: the forearm hangs from a joint, so a hand can come in close to the body
        m.part(fore, name, (0, 5.5, 0), (0, 0, 0))
        m.limb(fore, side, (-3, 0, -2, 4, 4.5, 4), (-3.5, 2.5, -2.5, 5, 3, 5), (-3.5, -1.5, -2.5, 5, 2.5, 5),
               mat=[arm_mat if st.gamb else "forearm", "cuff", "quilt" if st.gamb else "elbow"])
    for side, name in ((RIGHT, "right_leg"), (LEFT, "left_leg")):
        m.part(name, None, (1.9 * side, 12, 0))
        if st.gamb:
            m.limb(name, side, (-2, 0, -2, 4, 12, 4), (-2.5, 4, -2.6, 5, 3, 1), (-2.5, 10, -3, 5, 2, 1), mat=["quilt", "knee", "foot"])
        elif st.tassets:
            m.limb(name, side, (-2, 0, -2, 4, 12, 4), (-2.5, 4, -2.6, 5, 3, 1), (-2.5, 10, -3, 5, 2, 1), (-2.5, -0.5, -2.7, 5, 4, 1),
                   mat=["leg", "knee", "foot", "tasset"])
        else:
            m.limb(name, side, (-2, 0, -2, 4, 12, 4), (-2.5, 4, -2.6, 5, 3, 1), (-2.5, 10, -3, 5, 2, 1), mat=["leg", "knee", "foot"])


def kind_is_captain(st):
    return st is STYLES["captain"]


def build_head(m, st):
    b = m.box
    m.part("head", None, (0, 0, 0))
    hd = st.head
    if hd == "guard":
        b("head", "helm", -4.5, -9, -4.5, 9, 9, 9)
        b("head", "beak", -3, -5, -5.5, 6, 4, 1)
        m.part("comb", "head", (0, -9, 0))
        b("comb", "comb", -0.5, -2, -4, 1, 2, 8)
        return
    if hd in ("royal_guard", "royal_shield"):
        b("head", "greathelm", -4.5, -9, -4.5, 9, 9, 9)
        if hd == "royal_guard":
            b("head", "mask", -3.5, -6, -5.5, 7, 6, 1)
            b("head", "crest", -0.5, -11.5, -4.5, 1, 2.5, 9)
            m.part("plume", "head", (0, -11.5, -3.5))
            b("plume", "horsehair", -1.5, -3.5, 0, 3, 3.5, 8)
            m.part("plume_tail", "plume", (0, -1, 8), (0.35, 0, 0))
            b("plume_tail", "horsehair", -1.5, 0, 0, 3, 10, 2)
        else:
            b("head", "greathelm", -3.5, -10.5, -3.5, 7, 1.5, 7, key="head_cap")
            b("head", "crest", -0.5, -13, -4, 1, 2.5, 8)
            m.part("plume", "head", (0, -13, -3))
            b("plume", "horsehair", -1.5, -2.5, 0, 3, 2.5, 6)
            m.part("plume_tail", "plume", (0, -0.5, 6), (0.3, 0, 0))
            b("plume_tail", "horsehair", -1.5, 0, 0, 3, 6, 2)
        return
    b("head", "face", -4, -8, -4, 8, 8, 8, key="head_face")
    L = st.look
    if hd == "kettle":
        b("head", "dome", -4.5, -9.5, -4.5, 9, 4.5, 9)
        b("head", "brim", -5.5, -5.5, -5.5, 11, 0.5, 11)
        b("head", "dome", -0.5, -5, -4.75, 1, 4, 0.5, key="nasal")
        b("head", "mail", -4.5, -5, 4, 9, 4, 0.5)
    elif hd == "sallet":
        b("head", "dome", -4.5, -9.5, -4.5, 9, 5, 9)
        b("head", "visor", -4.5, -5.5, -5.5, 9, 3, 1)
        b("head", "dome", -4.5, -5.5, 4, 9, 3, 1.5, key="tail1")
        b("head", "dome", -4, -2.5, 4.5, 8, 2.5, 1.5, key="tail2")
        b("head", "dome", -4.75, -4.5, -3, 0.5, 3.5, 7, key="cheek_r")
        b("head", "dome", 4.25, -4.5, -3, 0.5, 3.5, 7, key="cheek_l")
    elif hd == "brim":
        b("head", "dome", -4.5, -9.5, -4.5, 9, 4.5, 9)
        b("head", "brim", -6.5, -5.5, -6.5, 13, 0.5, 13)
        b("head", "dome", -4.75, -5.5, -4.75, 9.5, 1, 9.5, key="band")
    else:  # bare
        b("head", "hair", -4.25, -8.5, -4.25, 8.5, 2.5, 8.5, key="hair_cap")
        if L.get("long"):
            b("head", "hair", -4.5, -8.5, 4.25, 9, 7 if st.royal else 15, 1.5, key="hair_long")  # the champion wears it tied back, so his cloak shows
            b("head", "hair", -4.75, -8, -2, 1, 7 if st.royal else 9, 6.5, key="hair_side_r")
            b("head", "hair", 3.75, -8, -2, 1, 7 if st.royal else 9, 6.5, key="hair_side_l")
        elif hd == "bare" and L["back"] >= 9:
            b("head", "hair", -4.25, -8.5, 3.25, 8.5, 5.5, 1.25, key="hair_back")
        if L["beard"]:
            b("head", "beard", -2.5, -0.5, -4.5, 5, 1.75, 0.75, key="beard")  # a small chin; the rest of the beard is painted on the face
        if L.get("circlet"):
            b("head", "circlet", -4.75, -8.25, -4.75, 9.5, 1.5, 9.5, key="circlet")
            for k, px in enumerate((-3, -1.5, 0, 1.5, 3)):
                b("head", "prong", px - 0.25, -10 if k == 2 else -9.5, -4.75, 0.5, 1.75 if k == 2 else 1.25, 0.5, key=f"prong{k}")
        elif kind_is_captain(st):
            b("head", "circlet", -4.5, -7.25, -4.5, 9, 1, 9, key="circlet")  # the captain's and the general's thin gold band
    if hd == "bare" and st.look.get("circlet") is None and not st.mantle and L["stache"]:
        pass


def build_back(m, st):
    """Cape, mantle, shield, quiver: everything on the body that is not a weapon."""
    b = m.box
    if st.back_shield:
        m.part("shield", "body", (0, 1.5, 2.7), (0.06, 0, 0))
        for x0, y0, w, hh in SHIELD:
            b("shield", "shield", x0, y0, 0, w, hh, 1)
    if st.mantle:
        m.part("mantle", "body", (0, 0, 0))
        b("mantle", "drape", -7.5 if st.big_pauldron else -6.5, -2.0 if st.big_pauldron else -1.6, -3.6 if st.big_pauldron else -3.2, 15 if st.big_pauldron else 13, 2.5 if st.big_pauldron else 2, 8 if st.big_pauldron else 7)
        b("mantle", "collar", -5.5, -4.6 if st.head != "bare" else -3.6, 4.6, 11, 3, 1)
        b("mantle", "collar", -5.5, -4.6 if st.head != "bare" else -3.6, -1.4, 1, 3, 6, key="collar_r")
        b("mantle", "collar", 4.5, -4.6 if st.head != "bare" else -3.6, -1.4, 1, 3, 6, key="collar_l")
        b("mantle", "clasp", -4.5, -0.4, -3.8, 2, 2, 1)
        b("mantle", "clasp", 2.5, -0.4, -3.8, 2, 2, 1)
        b("mantle", "chain", -2.5, 0.6, -3.6, 5, 1, 0)
    cl = st.cloak
    if cl and cl.long and st.ruby:  # the General's cape hangs close to the body and tapers
        m.part("cape", "body", (0, -0.8, 2.7), (0.06, 0, 0))
        b("cape", "cape", -6, 0, 0, 12, 12, 1, key="cape_top")
        m.part("cape_low", "cape", (0, 12, 0), (0.07, 0, 0))
        for k, (x0, ln) in enumerate(((-5.0, 11), (-3.0, 8.5), (-1.0, 10), (1.0, 7.5), (3.0, 10.5))):  # a torn, ragged hem, each strip its own part
            m.part(f"rag{k}", "cape_low", (x0 + 1.0, 0, 0))
            b(f"rag{k}", "cape", -1, 0, 0, 2, ln, 1, key=f"rag{k}")
    elif cl and cl.long:
        m.part("cape", "body", (0, -0.8, 3.0), (0.1, 0, 0))
        b("cape", "cape", -6, 0, 0, 12, 12, 1, key="cape_top")
        m.part("cape_low", "cape", (0, 12, 0), (0.12, 0, 0))
        b("cape_low", "cape", -7, 0, 0, 14, 11, 1)
    elif cl:  # the royal guard's short cape
        m.part("cape", "body", (0, -0.8, 3.0), (0.08, 0, 0))
        b("cape", "cape", -5.5, 0, 0, 11, 8, 1, key="cape_top")
        m.part("cape_low", "cape", (0, 8, 0), (0.1, 0, 0))
        b("cape_low", "cape", -6, 0, 0, 12, 7, 1)
    if st.quiver:
        m.part("quiver", "body", (-3.0, 3.0, 2.4), (0.0, 0, 0.35))
        b("quiver", "w_leather", -1.5, 0, 0, 3, 10, 3)
        b("quiver", "w_gold", -1.75, -0.5, -0.25, 3.5, 1, 3.5)
        for k, (px, hgt) in enumerate(((-1, 2), (0, 2.5), (-0.5, 1.5))):
            b("quiver", "w_cord", px - 0.25, -hgt - 0.5, 0.5 + k * 0.75, 0.5, hgt, 0.5, key=f"fletch{k}")
        m.part("sheath", "body", (4.6, 10.5, 0.5), (-0.25, 0, -0.18))
        b("sheath", "w_leather", -0.75, 0, -0.75, 1.5, 9, 1.5)
        b("sheath", "w_gold", -1, -0.5, -1, 2, 1, 2)
        b("sheath", "w_leather", -0.5, -3.5, -0.5, 1, 3, 1, key="hilt")
        b("sheath", "w_gold", -2, -4, -0.5, 4, 0.5, 1, key="xguard")
        b("sheath", "w_gold", -0.75, -4.5, -0.75, 1.5, 0.5, 1.5, key="spom")
    if st.buckler:
        R = st.buckler
        m.part("buckler", "left_forearm", (4.25, 0.5 if R >= 5 else 0, 0))
        b("buckler", "buckler", 0, -R, -R * 0.6, 0.5, 2 * R, R * 1.2, key="b0")
        b("buckler", "buckler", 0, -R * 0.6, -R, 0.5, R * 1.2, 2 * R, key="b1")
        b("buckler", "buckler", 0, -R * 0.8, -R * 0.8, 0.5, R * 1.6, R * 1.6, key="b2")
        b("buckler", "w_gold", 0.5, -1, -1, 1, 2, 2, key="boss")
        b("buckler", "w_leather", -1.25, -1, -1, 1.25, 2, 2, key="strap")


# ---- weapons: boxes in the weapon's own frame (origin where the main hand holds it; -y toward the head of a polearm).

def w_sword(m, st, G, blade=12, gold=False):
    b = m.box
    b("weapon", "pommel", -1, -9, -1, 2, 2, 2)
    if st.royal:
        b("weapon", "w_ruby", -0.5, -9.75, -0.5, 1, 0.75, 1, key="gem")
    b("weapon", "grip", -0.5, -7, -0.5, 1, 7, 1)
    b("weapon", "guard", -3.5, 0, -0.5, 7, 1, 1)
    b("weapon", "blade", -1, 1, -0.5, 2, blade, 1)
    b("weapon", "blade", -0.5, 1 + blade, -0.5, 1, 1, 1)


def w_spear(m, st, G):
    b = m.box
    b("weapon", "w_wood", -0.5, -26, -0.5, 1, 26 + G - 1.5, 1)
    b("weapon", "w_iron", -1, -29, -1, 2, 3, 2)
    for x0, y0, w, hh in ((-2, -32, 4, 3), (-1.5, -35, 3, 3), (-1, -37, 2, 2), (-0.5, -38.5, 1, 1.5)):
        b("weapon", "w_blade", x0, y0, -0.5, w, hh, 1)
    b("weapon", "w_gold", -1.5, -26, -1.5, 3, 1, 3)
    b("weapon", "w_cord", -1.25, -25, -1.25, 2.5, 3.5, 2.5)
    b("weapon", "w_iron", -0.75, G - 1.5, -0.75, 1.5, 1.5, 1.5)


def w_halberd(m, st, G):
    b = m.box
    b("weapon", "w_wood", -0.5, -26, -0.5, 1, 26 + G - 1.5, 1)
    b("weapon", "w_iron", -0.75, -30, -0.75, 1.5, 6, 1.5)
    b("weapon", "w_iron", -1, -34, -1, 2, 4, 2)
    b("weapon", "w_blade", -0.5, -38.5, -0.5, 1, 4.5, 1)
    for x0, y0, w, hh in ((-2.5, -31, 2, 6), (-4.5, -32.5, 2, 9), (-6, -34, 1.5, 12)):  # the axe blade, outward (-x), widening to its edge
        b("weapon", "w_blade", x0, y0, -0.5, w, hh, 1)
    for x0, y0, w, hh in ((0.5, -29, 2.5, 1.5), (3, -30.5, 1.5, 1.5), (4, -32.5, 1, 2)):  # the hook behind
        b("weapon", "w_iron", x0, y0, -0.5, w, hh, 1)
    b("weapon", "w_gold", -1.25, -25, -1.25, 2.5, 1, 2.5)
    b("weapon", "w_iron", -0.75, G - 1.5, -0.75, 1.5, 1.5, 1.5)


def w_glaive(m, st, G):
    """A long haft, a gilt socket, a broad single-edged blade that widens and sweeps back to its tip, a mid-rib, and a blue-and-gold tassel."""
    b = m.box
    b("weapon", "w_wood", -0.5, -26, -0.5, 1, 26 + G - 1.5, 1)
    b("weapon", "w_gold", -1.25, -29, -1.25, 2.5, 3.5, 2.5)
    b("weapon", "w_gold", -1.0, -30, -1.0, 2, 1, 2, key="ring")
    # (top y, height, spine x, width): the spine stays near the haft, the edge swells then the tip sweeps to +x
    slices = ((-32.5, 2.5, -1.0, 3.0), (-35, 2.5, -1.0, 4.0), (-37.5, 2.5, -1.0, 4.8), (-40, 2.5, -0.8, 5.2), (-42.5, 2.5, -0.5, 5.2),
              (-45, 2.5, -0.1, 4.8), (-47.5, 2.5, 0.5, 4.2), (-50, 2.0, 1.3, 3.2), (-52, 1.5, 2.3, 2.0), (-53.5, 1.0, 3.2, 1.0))
    for k, (y0, hh, x0, w) in enumerate(slices):
        b("weapon", "w_glaive", x0, y0, -0.25, w, hh, 0.5, key=f"bl{k}")
        if k < 8:
            b("weapon", "w_glaive", x0 + 0.5, y0, -0.5, 1.5, hh, 1, key=f"rib{k}")  # the mid-rib, proud of the blade
    b("weapon", "w_gold", -1.25, -25, -1.25, 2.5, 1, 2.5)
    m.part("tassel", "weapon", (0.0, -24.0, -1.8))
    b("tassel", "w_gold", -1.0, -1.0, -1.0, 2, 2, 2, key="tknot")
    for k, (x0, hh) in enumerate(((-1.5, 6), (-0.5, 8), (0.5, 7))):
        b("tassel", "w_tassel", x0, 1, -0.5 + 0 * k, 1, hh, 1, key=f"ts{k}")
    b("weapon", "w_gold", -0.75, G - 1.5, -0.75, 1.5, 1.5, 1.5)


def w_mace(m, st, G):
    b = m.box
    b("weapon", "w_wood", -0.5, -13, -0.5, 1, 17, 1)
    b("weapon", "w_leather", -0.75, -5, -0.75, 1.5, 6, 1.5)
    b("weapon", "w_gold", -1, 4, -1, 2, 1.5, 2)
    b("weapon", "w_iron", -1.5, -19, -1.5, 3, 5.5, 3)
    b("weapon", "w_iron", -3, -18.5, -0.5, 6, 4, 1, key="fl_x")
    b("weapon", "w_iron", -0.5, -18.5, -3, 1, 4, 6, key="fl_z")
    b("weapon", "w_iron", -0.5, -21, -0.5, 1, 2, 1)
    b("weapon", "w_gold", -1.25, -14.5, -1.25, 2.5, 1, 2.5)


def w_crossbow(m, st, G):
    """Lying along -z (forward) from the rear grip at the origin."""
    b = m.box
    b("weapon", "w_wood", -1, -1, -14, 2, 2, 16)
    b("weapon", "w_wood", -1.5, -1.5, 0, 3, 2.5, 3, key="butt")
    b("weapon", "w_iron", -0.5, -2.5, -3, 1, 1, 2)  # the nut
    b("weapon", "w_iron", -1.5, -2, -15.5, 3, 0.5, 1.5, key="stirrup_top")
    b("weapon", "w_iron", -2, -1.5, -16, 0.5, 3, 1.5, key="stirrup_l")
    b("weapon", "w_iron", 1.5, -1.5, -16, 0.5, 3, 1.5, key="stirrup_r")
    for x0, z0, w, d in ((-5, -14.5, 10, 1.5), (-8, -14, 3, 1.5), (5, -14, 3, 1.5), (-10, -12.5, 2.5, 1.5), (7.5, -12.5, 2.5, 1.5)):  # the prod, swept back
        b("weapon", "w_wood", x0, -0.5, z0, w, 1, d, key=f"prod_{x0}")
    b("weapon", "w_string", -9.75, -0.25, -11, 19.5, 0.5, 0.5)
    b("weapon", "w_bolt", -0.25, -1.75, -13, 0.5, 0.75, 10)
    b("weapon", "w_iron", -0.5, -2, -14.5, 1, 1, 1.5, key="bolt_tip")


def w_greatsword(m, st, G):
    b = m.box
    b("weapon", "pommel", -1.5, 4.5, -1.5, 3, 2, 3)
    b("weapon", "w_ruby", -1, 6.5, -1, 2, 1, 2, key="gem")  # the pommel's ruby
    b("weapon", "w_ruby", -0.5, -4.9, -1.4, 1, 1, 0.5, key="gem2")  # and one in the cross
    b("weapon", "grip", -0.75, -3.5, -0.75, 1.5, 8, 1.5)
    b("weapon", "guard", -5.5, -5, -1, 11, 1.5, 2)
    b("weapon", "guard", -6.5, -6.5, -1, 1, 2, 2, key="q_r")
    b("weapon", "guard", 5.5, -6.5, -1, 1, 2, 2, key="q_l")
    b("weapon", "blade", -1.5, -36, -0.5, 3, 31, 1)
    b("weapon", "blade", -1, -38, -0.5, 2, 2, 1)
    b("weapon", "blade", -0.5, -39, -0.5, 1, 1, 1)


def w_hammer(m, st, G):
    """A great warhammer, kept short enough to rest on a shoulder: a gilt-bound haft with riveted langets, a stitched leather grip, a pommel cap,
    a dark forged head with a polished face in front, a peen behind and a spike on top."""
    b = m.box
    b("weapon", "w_haft", -1, -19, -1, 2, 28, 2)
    for k, (x0, z0, w, d) in enumerate(((-1.5, -0.75, 0.5, 1.5), (1.0, -0.75, 0.5, 1.5), (-0.75, -1.5, 1.5, 0.5), (-0.75, 1.0, 1.5, 0.5))):
        b("weapon", "w_langet", x0, -19, z0, w, 7, d, key=f"langet{k}")
    b("weapon", "w_hgrip", -1.25, -5, -1.25, 2.5, 11, 2.5)
    b("weapon", "w_gold", -1.5, -6.5, -1.5, 3, 1.25, 3, key="band2")
    b("weapon", "w_gold", -1.5, 6, -1.5, 3, 1, 3, key="band3")
    b("weapon", "w_gold", -1.5, 7.5, -1.5, 3, 2, 3, key="butt")
    b("weapon", "w_gold", -1.75, -20, -1.75, 3.5, 1.25, 3.5, key="socket")
    b("weapon", "w_ruby", -0.75, -19.8, -2.3, 1.5, 0.9, 0.6, key="gem")  # a ruby in the gold setting
    b("weapon", "w_hblock", -2, -27, -2, 4, 7, 4)
    b("weapon", "w_hface", -2.5, -27.5, -6, 5, 8, 2.5, key="face")
    b("weapon", "w_hpeen", -1.75, -26, 2, 3.5, 5, 2, key="peen1")
    b("weapon", "w_hpeen", -1.25, -25.5, 4, 2.5, 4, 1.5, key="peen2")
    b("weapon", "w_hpeen", -0.75, -25, 5.5, 1.5, 3, 1.5, key="peen3")
    b("weapon", "w_gold", -1.25, -27.75, -1.25, 2.5, 0.75, 2.5, key="cap")
    b("weapon", "w_hpeen", -0.6, -32, -0.6, 1.2, 4.25, 1.2, key="topspike")


def w_tower(m, st):
    b = m.box
    b("shield", "tower", -7.5, -13, -3.5, 15, 19, 1, key="t0")
    for k, (x0, y0, w, hh) in enumerate(((-6.5, 6, 13, 3), (-5, 9, 10, 3), (-3, 12, 6, 2), (-1.5, 14, 3, 1))):
        b("shield", "tower", x0, y0, -3.5, w, hh, 1, key=f"t{k + 1}")
    b("shield", "w_gold", -7.5, -13, -4, 15, 1, 0.5, key="rim_top")
    b("shield", "w_gold", -7.5, -12, -4, 1, 18, 0.5, key="rim_l")
    b("shield", "w_gold", 6.5, -12, -4, 1, 18, 0.5, key="rim_r")
    b("shield", "w_gold", -2, -2.5, -4.5, 4, 3, 1, key="boss0")  # a gold boss at the centre
    b("shield", "w_gold", -1.5, -3.5, -4.5, 3, 5, 1, key="boss1")
    b("shield", "w_gold", -1, -4, -5, 2, 6, 0.5, key="boss2")


WEAPONS = {
    "guard": (w_sword, True),  # (builder, ground reaching)
    "spearman": (w_spear, True), "halberdier": (w_halberd, True), "crossbowman": (w_crossbow, False), "sergeant": (w_mace, False),
    "captain": (w_sword, True), "royal_guard": (w_glaive, True), "royal_shield": (w_sword, False),
    "royal_champion": (w_greatsword, False), "general": (w_hammer, False),
}

# ---------------------------------------------------------------------------------------------- the poses

HANG = {"r": (-0.06, 0.0, 0.10, -0.12), "l": (-0.06, 0.0, -0.10, -0.12)}  # a free arm hanging a little away from the body
SW2 = {"r": (-0.4, -5.2, -0.5), "l": (0.4, -2.0, -0.5)}  # both hands round the sword's grip, one each side
XB2 = {"r": (0, 0, 0), "l": (0.4, 1, -8)}  # rear grip, fore-grip along the stock
G1 = {"r": (0, -2, 0)}
HAMMER2 = {"r": (0, -3.5, 0), "l": (0, 4, 0)}  # upper hand on the haft, lower hand on the leather grip
TWO_POLE = {"r": (-1.2, 2, -0.5), "l": (1.2, -2, -0.5)}


def P(rot, main=None, pivot=None, g=None, free=None, fixed=None):
    return dict(rot=rot, main=main, pivot=pivot, g=g, free=free or {}, fixed=fixed or {})


def spear_poses(lean_c, lean_m, tgt):
    return [P((0, 0, 0), ("r", tgt), g={"r": (0, 0, 0)}), P((-lean_c, 0, 0), ("r", (tgt[0], tgt[1] - 1, tgt[2])), g={"r": (0, 0, 0)}),
            P((-lean_m, 0, 0), ("r", (tgt[0], tgt[1] - 2, tgt[2] - 0.5)), g={"r": (0, 0, 0)})]


POSE_SPECS = {
    "guard": [P((0, 0, 0), pivot=(0, 10, -4.5), g=SW2), P((2.9, 0, 0), ("r", (-6.5, 8.5, -5)), g=G1), P((3.0, 0, 0), ("r", (-6.5, 7.5, -5.5)), g=G1)],
    "captain": [P((0, 0, 0), pivot=(0, 10, -4.5), g=SW2), P((2.9, 0, 0), ("r", (-6.5, 8.5, -5)), g=G1), P((3.0, 0, 0), ("r", (-6.5, 7.5, -5.5)), g=G1)],
    "spearman": spear_poses(0.30, 0.42, (-6.5, 11, -5)),
    "halberdier": spear_poses(0.30, 0.42, (-6.5, 11, -5)),
    "crossbowman": [P((-0.1, -0.25, 0), pivot=(-3.0, 5.5, -6.0), g=XB2), P((-0.06, -0.25, 0), pivot=(-3.0, 7.0, -6.0), g=XB2),
                    P((0.0, -0.25, 0), pivot=(-3.0, 8.0, -6.0), g=XB2)],
    "sergeant": [P((0, 0, 0), ("r", (-6, 8, -5.5)), g={"r": (0, -3, 0)}), P((-0.35, 0, 0), ("r", (-6.5, 9, -5)), g={"r": (0, -3, 0)}),
                 P((-0.45, 0, 0), ("r", (-6.5, 8.5, -5.5)), g={"r": (0, -3, 0)})],
    "royal_guard": [P((0, 0, 0), pivot=(-3.2, 10, -5), g={"r": (-1.2, 2, -0.5), "l": (1.2, -1.5, -0.5)}), P((-0.35, 0, 0), ("r", (-6.5, 10, -5)), g={"r": (0, 0, 0)}),
                    P((-0.45, 0, 0), ("r", (-6.5, 9, -5.5)), g={"r": (0, 0, 0)})],
    "royal_shield": [P((math.pi, 0, 0), ("r", (-6, 7, -6.5)), g=G1, fixed={"l": (-0.9, 0, 0.12, -0.5)}),
                     P((2.95, 0, 0), ("r", (-6, 7, -6.5)), g=G1, fixed={"l": (-0.9, 0, 0.12, -0.5)}),
                     P((2.9, 0, 0), ("r", (-6, 7, -6.5)), g=G1, fixed={"l": (-0.9, 0, 0.12, -0.5)})],
    "royal_champion": [P((-0.5, 0, 0), ("r", (-6.5, 8, -5)), g={"r": (0, 0, 0)}), P((-0.5, 0, 0), ("r", (-6.5, 8, -5)), g={"r": (0, 0, 0)}),
                       P((-0.55, 0, 0), ("r", (-6.5, 8, -5)), g={"r": (0, 0, 0)})],
    "general": [P((-0.55, 0, -0.32), pivot=(-2.0, 8.0, -6.2), g=HAMMER2), P((-0.58, 0, -0.32), pivot=(-2.0, 8.0, -6.2), g=HAMMER2),
                P((-0.62, 0, -0.32), pivot=(-2.0, 8.0, -6.2), g=HAMMER2)],
}



ELB = 5.5  # the elbow's distance below the shoulder pivot
_LO = np.array([-2.6, -0.8, -1.6, -2.4])
_HI = np.array([0.6, 0.8, 1.6, 0.0])
_GRID = None


def hand_at(side, rot, s):
    """The middle of the hand (the cuff's palm) in model space for an arm with rotation rot (xr, yr, zr[, elbow]); arrays allowed."""
    xr, yr, zr = rot[:3]
    e = rot[3] if len(rot) > 3 else 0.0
    hx = side * 1.0 * s
    vy, vz = ELB * s + (10.5 - ELB) * s * np.cos(e), (10.5 - ELB) * s * np.sin(e)
    cx, sx, cy, sy, cz, sz = np.cos(xr), np.sin(xr), np.cos(yr), np.sin(yr), np.cos(zr), np.sin(zr)
    y1, z1 = vy * cx - vz * sx, vy * sx + vz * cx  # Rx
    x2, z2 = cy * hx + sy * z1, -sy * hx + cy * z1  # Ry
    x3, y3 = cz * x2 - sz * y1, sz * x2 + cz * y1  # Rz
    return x3 + 5 * side * s, y3 + 2 * s - 24 * (s - 1), z2


def _grid(side, s):
    global _GRID
    key = (side, s)
    if _GRID is None:
        _GRID = {}
    if key not in _GRID:
        X, Y, Z = np.meshgrid(np.arange(-2.6, 0.61, 0.1), np.arange(-0.8, 0.81, 0.2), np.arange(-1.6, 1.61, 0.1), indexing="ij")
        H = np.stack(hand_at(side, (X, Y, Z), s), -1).reshape(-1, 3)
        _GRID[key] = (np.stack([X, Y, Z], -1).reshape(-1, 3), H)
    return _GRID[key]


def _hand(side, q, s):
    return np.array([float(v) for v in hand_at(side, tuple(q), s)])


def solve_arm(side, target, s, start=None):
    """The arm rotation (shoulder x, y, z and the elbow's bend) whose hand is nearest the target: a coarse straight-arm grid for a start
    (or the caller's), then damped Gauss-Newton with small pulls toward yr = 0 and a straight elbow, and the joint limits."""
    target = np.asarray(target, float)
    if start is None:
        R, H = _grid(side, s)
        d = ((H - target) ** 2).sum(1) + 0.3 * R[:, 1] ** 2
        start = np.append(R[int(np.argmin(d))], -0.05)
    q = np.clip(np.asarray(start, float), _LO, _HI)
    lam = 1e-2
    w, we = math.sqrt(0.3), 0.35

    def res(q):
        return np.concatenate([_hand(side, q, s) - target, [w * q[1], we * q[3]]])

    r = res(q)
    for _ in range(80):
        J = np.zeros((5, 4))
        for k in range(4):
            dq = np.zeros(4)
            dq[k] = 1e-4
            J[:, k] = (res(q + dq) - r) / 1e-4
        step = np.linalg.solve(J.T @ J + lam * np.eye(4), -J.T @ r)
        q2 = np.clip(q + step, _LO, _HI)
        r2 = res(q2)
        if r2 @ r2 < r @ r:
            q, r, lam = q2, r2, lam * 0.5
        else:
            lam *= 4
        if np.abs(step).max() < 1e-6:
            break
    rot = tuple(float(v) for v in q)
    p = [float(v) for v in hand_at(side, rot, s)]
    return rot, p, math.dist(p, tuple(target))


def conv(p, s):
    """Design coordinates (unscaled model) to the scaled model."""
    return (p[0] * s, p[1] * s - 24 * (s - 1), p[2] * s)


def _two_hand(s, sp, g, pivot0, rot0, rng):
    """Both hands on the weapon: the weapon's pivot and its rotation are solved together with the arms (a hill climb on the worst hand miss)."""
    sides = {"r": RIGHT, "l": LEFT}
    starts = {}

    def evaluate(v):
        rot = tuple(rot0[i] + v[3 + i] for i in range(3))
        R = rot_matrix(*rot)
        pv = tuple(pivot0[i] + v[i] for i in range(3))
        arms, cost, worst = {}, 0.0, 0.0
        for side, gp in g.items():
            gw = mv(R, gp)
            tgt = tuple(pv[i] + gw[i] for i in range(3))
            r_, hand, d = solve_arm(sides[side], tgt, s, starts.get(side))
            starts[side] = r_
            arms[side] = r_
            cost += d * d
            worst = max(worst, d)
        cost += 0.004 * sum(c * c for c in v[:3]) + 0.4 * v[0] ** 2 + 0.4 * sum(c * c for c in v[3:])
        return cost, pv, rot, arms, worst

    v = np.zeros(6)
    best = evaluate(v)
    step = np.array([1.0, 1.0, 1.0, 0.12, 0.12, 0.12])
    for it in range(220):
        cand = v + rng.normal(size=6) * step
        cand[3:] = np.clip(cand[3:], -0.4, 0.4)
        c = evaluate(cand)
        if c[0] < best[0]:
            v, best = cand, c
        if it % 55 == 54:
            step *= 0.5
    return best


def solve_kind(kind):
    """Three solved poses: dict(w=(px,py,pz,rx,ry,rz), r=(rot), l=(rot), hold=mask, res=worst residual)."""
    st, out = STYLES[kind], []
    s = st.scale
    rng = np.random.default_rng(7)
    for sp in POSE_SPECS[kind]:
        R = rot_matrix(*sp["rot"])
        g = {k: tuple(c * s for c in v) for k, v in sp["g"].items()}
        arms, res = {}, 0.0
        rot = tuple(sp["rot"])
        if sp["pivot"]:
            pivot = conv(sp["pivot"], s)
        else:
            side, tgt = sp["main"]
            r0, hand, r = solve_arm(RIGHT if side == "r" else LEFT, conv(tgt, s), s)
            arms[side] = r0
            gl = mv(R, g[side])
            pivot = tuple(hand[i] - gl[i] for i in range(3))
        if len(g) == 2 and not sp["fixed"]:
            _, pivot, rot, arms, res = _two_hand(s, sp, g, pivot, rot, rng)
        else:
            for side, gp in g.items():
                if side in arms:
                    continue
                gw = mv(R, gp)
                tgt = tuple(pivot[i] + gw[i] for i in range(3))
                rr, hand, r = solve_arm(RIGHT if side == "r" else LEFT, tgt, s)
                arms[side] = rr
                res = max(res, r)
        hold = 0
        for side, rot_ in sp["fixed"].items():
            arms[side] = rot_
        for side in ("r", "l"):
            if side in g or side in sp["fixed"]:
                hold |= 1 if side == "r" else 2
            if side not in arms:
                arms[side] = sp["free"].get(side, HANG[side])
        out.append(dict(w=(*pivot, *rot), r=arms["r"], l=arms["l"], hold=hold, res=res))
    return out


def ground_of(kind, poses):
    """How far below the grip the floor lies (for the polearm's butt)."""
    return 24 - poses[0]["w"][1]


def build(kind, poses, which=0):
    st = STYLES[kind]
    s = st.scale
    m = SM(s, "capital_guard", (128, 128), K, painter(st))
    pose = poses[which]
    build_body(m, st)
    for part in m.parts:
        if part["name"] == "right_arm":
            part["rot"] = tuple(pose["r"][:3])
        elif part["name"] == "left_arm":
            part["rot"] = tuple(pose["l"][:3])
        elif part["name"] == "right_forearm":
            part["rot"] = (pose["r"][3], 0.0, 0.0)
        elif part["name"] == "left_forearm":
            part["rot"] = (pose["l"][3], 0.0, 0.0)
    build_head(m, st)
    build_back(m, st)
    if kind == "royal_shield":  # the tower shield stays where the left hand holds it, in every pose
        hand = hand_at(LEFT, poses[0]["l"], s)
        m.part_abs("shield", None, tuple(float(v) for v in hand), (0.0, 0.0, 0.0))
        w_tower(m, st)
    wb, grounded = WEAPONS[kind]
    m.part_abs("weapon", None, tuple(float(v) for v in pose["w"][:3]), tuple(float(v) for v in pose["w"][3:]))
    wb(m, st, round(ground_of(kind, poses) * 2) / 2 if grounded else 12)
    return m


# ---------------------------------------------------------------------------------------------- eggs, output

def egg(base, spots, path):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    for y in range(16):
        for x in range(16):
            dx, dy = (x - 7.5) / 6.2, (y - 8.6) / 7.4
            if dx * dx + dy * dy <= 1:
                t = 0.5 - 0.5 * (dx * 0.6 + dy * 0.8)
                px[x, y] = (*lerp(shade(base, 0.6), shade(base, 1.5), t), 255)
                if h(x, y, 11) > 0.72:
                    px[x, y] = (*spots, 255)
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path)


EGGS = {
    "guard": (STEEL[2], BLUE[4], "capital_guard_spawn_egg"), "captain": (BLUE[3], GOLD[3], "capital_guard_captain_spawn_egg"),
    "spearman": (BLUE[2], STEEL[5], "capital_guard_spearman_spawn_egg"), "halberdier": (STEEL[1], GOLD[2], "capital_guard_halberdier_spawn_egg"),
    "crossbowman": (LEATHER[2], BLUE[4], "capital_guard_crossbowman_spawn_egg"), "sergeant": (BLUE[3], CRIMSON[3], "capital_guard_sergeant_spawn_egg"),
    "royal_guard": (SILVER[4], CRIMSON[3], "capital_guard_royal_guard_spawn_egg"), "royal_shield": (SILVER[3], GOLD[3], "capital_guard_royal_shield_spawn_egg"),
    "royal_champion": (PEARL[4], CRIMSON[3], "capital_guard_royal_champion_spawn_egg"), "general": (DARK[2], OXBLOOD[4], "capital_guard_general_spawn_egg"),
}
NAMES = {"spearman": "Capital Spearman", "halberdier": "Capital Halberdier", "crossbowman": "Capital Crossbowman", "sergeant": "Capital Sergeant",
         "royal_guard": "Royal Guard", "royal_shield": "Royal Shieldbearer", "royal_champion": "Royal Champion", "general": "General of the Capital"}


def f4(v):
    return f"{v:.4f}F"


def write_poses(all_poses):
    rows = []
    for kind in KINDS:
        ps = all_poses[kind]
        rows.append(f"        // {kind}\n        {{\n" + ",\n".join(
            "            {" + ", ".join(f4(v) for v in (*p["w"], *p["r"], *p["l"])) + "}" for p in ps) + "\n        }")
    ground = ", ".join("true" if WEAPONS[k][1] else "false" for k in KINDS)
    holds = ",\n".join(f"        {{{', '.join(str(p['hold']) for p in all_poses[k])}}}" for k in KINDS)
    src = f"""package com.mechanical.client.capital;

/**
 * GENERATED by scripts/gen_capital_guard.py. Do not edit. Per GuardKind ordinal, three poses (0 stand at his post, 1 carry on a patrol,
 * 2 march in a squad), each 14 floats: the weapon part's pivot x, y, z and rotation x, y, z; the right arm's rotation x, y, z and its elbow's bend
 * (the forearm's x rotation), then the same four numbers for the left arm (indices 6-9 right, 10-13 left). The arms were solved so that both hands close on the weapon's grips in every pose.
 * HOLD: per kind and pose, bit 0 = the right arm holds (no free swing), bit 1 = the left arm holds.
 */
final class CapitalGuardPoses {{
    static final float[][][] POSE = {{
{(","+chr(10)).join(rows)}
    }};

    /** Per kind: the weapon's foot reaches the ground (a polearm or a point-down sword), so it can tap the floor at his post. */
    static final boolean[] GROUND = {{{ground}}};

    static final int[][] HOLD = {{
{holds}
    }};

    private CapitalGuardPoses() {{}}
}}
"""
    (JAVA / "CapitalGuardPoses.java").write_text(src, encoding="utf-8")


def pack_any(m):
    for hgt in (128, 192, 256):
        try:
            m.size = (128, hgt)
            return pack(m.parts, 128, hgt)
        except AssertionError:
            continue
    raise AssertionError("no texture size fits " + m.name)


def walk_pose(kind, poses, phase):
    """A preview pose (critter_paint.world): the carry pose mid-stride, like CapitalGuardModel."""
    hold = poses[1]["hold"]
    c, s_ = math.cos(phase), math.cos(phase + math.pi)
    dy = abs(c) * 0.9
    pose = {n: ((0, dy, 0), (0, 0, 0)) for n in ("body", "head", "right_arm", "left_arm", "weapon", "shield")}
    pose["cape"] = ((0, 0, 0), (0.45, 0, 0))
    pose["cape_low"] = ((0, 0, 0), (0.25, 0, 0))
    for k in range(5):
        pose[f"rag{k}"] = ((0, 0, 0), (0.1 + 0.08 * k % 3 * 0.5, 0, 0))
    pose["right_leg"] = ((0, 0, 0), (c * 0.9, 0, 0))
    pose["left_leg"] = ((0, 0, 0), (s_ * 0.9, 0, 0))
    if not hold & 1:
        pose["right_arm"] = ((0, dy, 0), (s_ * 0.6, 0, 0))
        pose["right_forearm"] = ((0, 0, 0), (-0.15 - 0.5 * max(0.0, -s_), 0, 0))
    if not hold & 2:
        pose["left_arm"] = ((0, dy, 0), (c * 0.6, 0, 0))
        pose["left_forearm"] = ((0, 0, 0), (-0.15 - 0.5 * max(0.0, -c), 0, 0))
    return pose


def main():
    preview_dir = Path(sys.argv[sys.argv.index("--preview") + 1]) if "--preview" in sys.argv else None
    all_poses = {k: solve_kind(k) for k in KINDS}
    for k in KINDS:
        print(f"{k:15s} residual per pose: " + ", ".join(f"{p['res']:.2f}" for p in all_poses[k]))
    methods, models = [], {}
    for kind in KINDS:
        m = build(kind, all_poses[kind], 0)
        uv = pack_any(m)
        img = paint(m.parts, uv, m.size, K)
        out = TEX / f"entity/capital/{kind}.png"
        out.parent.mkdir(parents=True, exist_ok=True)
        img.save(out)
        methods.append(java_method(camel(kind), m.parts, uv, m.size))
        models[kind] = (m, uv, img)
        print(kind, m.size, len(m.parts), "parts")
    write_java(JAVA / "CapitalGuardGeometry.java", "com.mechanical.client.capital", "CapitalGuardGeometry", "scripts/gen_capital_guard.py", methods)
    write_poses(all_poses)
    for kind, (base, spots, name) in EGGS.items():
        egg(base, spots, TEX / f"item/{name}.png")
        if kind not in ("guard", "captain"):
            (A / f"items/{name[:-10]}_spawn_egg.json").write_text(
                '{\n  "model": {\n    "type": "minecraft:model",\n    "model": "mechanical:item/' + name + '"\n  }\n}\n', encoding="utf-8")
            (A / f"models/item/{name}.json").write_text(
                '{\n  "parent": "minecraft:item/generated",\n  "textures": {\n    "layer0": "mechanical:item/' + name + '"\n  }\n}\n', encoding="utf-8")
    write_lang()
    if preview_dir:
        preview_dir.mkdir(parents=True, exist_ok=True)
        previews(preview_dir, all_poses, models)


def write_lang():
    p = A / "lang/en_us.json"
    t = p.read_text(encoding="utf-8")
    add = ""
    for kind, nm in NAMES.items():
        eid = "capital_guard_" + kind
        if f'"entity.mechanical.{eid}"' not in t:
            add += f'  "entity.mechanical.{eid}": "{nm}",\n'
        if f'"item.mechanical.{eid}_spawn_egg"' not in t:
            add += f'  "item.mechanical.{eid}_spawn_egg": "{nm} Spawn Egg",\n'
    if add:
        anchor = '  "item.mechanical.capital_guard_captain_spawn_egg": "Capital Guard Captain Spawn Egg",\n'
        assert anchor in t
        p.write_text(t.replace(anchor, anchor + add), encoding="utf-8")


def previews(d, all_poses, models):
    from model_preview import preview, texels, view
    from PIL import ImageDraw
    for kind in KINDS:
        m, uv, img = models[kind]
        for which, nm in ((0, "stand"), (1, "carry")):
            pm = build(kind, all_poses[kind], which)
            preview(pm, uv, m.size, img, None, d / f"{kind}_{nm}.png", k=K, title=f"{kind} {nm}", cell=(380, 520))
    # face close-ups of the bare heads
    for kind in KINDS:
        st = STYLES[kind]
        if st.head != "bare":
            continue
        m, uv, img = models[kind]
        pm = build(kind, all_poses[kind], 0)
        pm.parts = [p for p in pm.parts if p["name"] == "head"]
        pos, nrm, col, two = texels(pm, uv, K, img, None, None)
        centre = (pos.min(0) + pos.max(0)) / 2
        cell = (420, 420)
        px = cell[0] * 0.8 / (pos[:, 0].max() - pos[:, 0].min() + 1e-3)
        out = Image.new("RGB", (cell[0] * 3, cell[1]), (20, 10, 12))
        for n, (yaw, pitch) in enumerate(((0.03, 0.02), (0.7, 0.1), (-0.7, 0.1))):
            out.paste(view(pos, nrm, col, two, yaw, pitch, px, cell, K, centre), (n * cell[0], 0))
        out.save(d / f"face_{kind}.png")
    # the General close up from three angles, stand and carry; and every kind's upper body close up (front, three-quarter, side)
    def closeup(kind, which, name, yaws, focus_y, span, w=420, hgt=520):
        m, uv, img = models[kind]
        pos, nrm, col, two = texels(build(kind, all_poses[kind], which), uv, K, img, None, None)
        pxz = hgt / span
        out = Image.new("RGB", (w * len(yaws), hgt), (20, 10, 12))
        for n, yaw in enumerate(yaws):
            centre = np.array([float(pos[:, 0].min() + pos[:, 0].max()) / 2 if kind != "general" else -2.0, focus_y, float(pos[:, 2].min() + pos[:, 2].max()) / 2])
            out.paste(view(pos, nrm, col, two, yaw, 0.1, pxz, (w, hgt), K, centre), (n * w, 0))
        out.save(d / name)
    for which, nm in ((0, "stand"), (1, "carry")):
        closeup("general", which, f"closeup_general_{nm}.png", (0.03, 0.8, -0.8), 4.0, 46)
    for kind in ("crossbowman", "captain", "guard"):
        closeup(kind, 1, f"closeup_{kind}_carry.png", (0.03, 0.7, 1.5708), 6.0, 30, 340, 420)
    for kind in KINDS:
        closeup(kind, 0, f"closeup_{kind}.png", (0.03, 0.7, 1.5708), 6.0 if kind != "general" else 4.0, 30 if kind != "general" else 38, 340, 420)
    # side by side: a city guard next to the royal kinds and the General
    sb = ("guard", "royal_guard", "royal_shield", "royal_champion", "general")
    cells = {k: texels(build(k, all_poses[k], 0), models[k][1], K, models[k][2], None, None) for k in sb}
    span = max(float(c[0][:, 1].max() - c[0][:, 1].min()) for c in cells.values())
    cw, ch = 380, 640
    pxs = ch * 0.9 / span
    sheet = Image.new("RGB", (cw * len(sb), ch), (20, 10, 12))
    for n, k in enumerate(sb):
        pos, nrm, col, two = cells[k]
        ground = pos[:, 1].max()
        centre = np.array([(pos[:, 0].min() + pos[:, 0].max()) / 2, ground - ch * 0.5 / pxs * 0.95, (pos[:, 2].min() + pos[:, 2].max()) / 2])
        sheet.paste(view(pos, nrm, col, two, 0.45, 0.08, pxs, (cw, ch), K, centre), (n * cw, 0))
    sheet.save(d / "side_by_side.png")
    sheet.resize((int(sheet.width * 0.4), int(sheet.height * 0.4)), Image.NEAREST).save(d / "side_by_side_small.png")
    for which, nm in ((0, "stand"), (1, "carry")):
        for kind in ("royal_guard", "royal_shield", "royal_champion"):
            closeup(kind, which, f"closeup_{kind}_{nm}.png", (0.03, 0.7, 1.5708), 6.0, 30, 340, 420)
    for kind in ("royal_guard", "royal_shield", "royal_champion", "general"):
        closeup(kind, 0, f"closeup_{kind}_back.png", (3.17, 3.85, 2.4), 6.0 if kind != "general" else 4.0, 30 if kind != "general" else 38, 340, 420)
    # weapons alone, upright: the General's hammer from three angles large, the others on one sheet
    def weapon_view(kind, yaws, w, hgt, name, span=None):
        m, uv, img = models[kind]
        pm = build(kind, all_poses[kind], 0)
        pm.parts = [p for p in pm.parts if p["name"] in ("weapon", "tassel")]
        for p_ in pm.parts:
            if p_["name"] == "weapon":
                p_["pivot"], p_["rot"] = (0.0, 0.0, 0.0), (0.0, 0.0, 0.0)
        if kind == "crossbowman":
            for p_ in pm.parts:
                if p_["name"] == "weapon":
                    p_["rot"] = (-0.5, 0.0, 0.0)
        pos, nrm, col, two = texels(pm, uv, K, img, None, None)
        cen = (pos.min(0) + pos.max(0)) / 2
        ext = float(max(pos[:, 1].max() - pos[:, 1].min(), pos[:, 0].max() - pos[:, 0].min(), pos[:, 2].max() - pos[:, 2].min()))
        pxw = hgt * 0.9 / (span or ext)
        out = Image.new("RGB", (w * len(yaws), hgt), (20, 10, 12))
        for n, yaw in enumerate(yaws):
            out.paste(view(pos, nrm, col, two, yaw, 0.12, pxw, (w, hgt), K, cen), (n * w, 0))
        out.save(d / name)
    weapon_view("general", (0.03, 0.7, 1.5708), 420, 640, "weapon_general_hammer.png")
    # the head of the hammer big
    m_, uv_, img_ = models["general"]
    pmh = build("general", all_poses["general"], 0)
    pmh.parts = [p for p in pmh.parts if p["name"] == "weapon"]
    for p_ in pmh.parts:
        p_["pivot"], p_["rot"] = (0.0, 0.0, 0.0), (0.0, 0.0, 0.0)
    posh, nrmh, colh, twoh = texels(pmh, uv_, K, img_, None, None)
    keep = posh[:, 1] < -14
    outh = Image.new("RGB", (3 * 420, 520), (20, 10, 12))
    for n, yaw in enumerate((0.03, 0.8, 1.5708)):
        outh.paste(view(posh[keep], nrmh[keep], colh[keep], twoh[keep], yaw, 0.15, 520 / 17.0, (420, 520), K, np.array([0.0, -23.0, -1.0])), (n * 420, 0))
    outh.save(d / "weapon_general_hammerhead.png")
    sheet = Image.new("RGB", (7 * 300, 600), (20, 10, 12))
    for n, kind in enumerate(("guard", "spearman", "halberdier", "crossbowman", "sergeant", "royal_guard", "royal_champion")):
        weapon_view(kind, (0.5,), 300, 600, "_tmp.png", span=64 if kind in ("royal_guard", "spearman", "halberdier") else 44 if kind != "crossbowman" else 22)
        sheet.paste(Image.open(d / "_tmp.png"), (n * 300, 0))
    sheet.save(d / "weapons_sheet.png")
    (d / "_tmp.png").unlink()
    # the lineup: every kind, front and back, stand pose, one scale
    cells = {}
    rad = 0
    for kind in KINDS:
        m, uv, img = models[kind]
        cells[kind] = (texels(build(kind, all_poses[kind], 0), uv, K, img, None, None))
        pos = cells[kind][0]
        rad = max(rad, float(np.linalg.norm(pos - (pos.min(0) + pos.max(0)) / 2, axis=1).max()))
    cw, ch = 300, 520
    span = max(float(c[0][:, 1].max() - c[0][:, 1].min()) for c in cells.values())
    px = ch * 0.88 / span
    sheet = Image.new("RGB", (cw * len(KINDS), ch * 2 + 28), (20, 10, 12))
    dr = ImageDraw.Draw(sheet)
    for n, kind in enumerate(KINDS):
        pos, nrm, col, two = cells[kind]
        ground = pos[:, 1].max()
        for r, (yaw, pitch) in enumerate(((0.03, 0.08), (3.1416, 0.1))):
            centre = np.array([(pos[:, 0].min() + pos[:, 0].max()) / 2, ground - ch * 0.5 / px * 0.95, (pos[:, 2].min() + pos[:, 2].max()) / 2])
            sheet.paste(view(pos, nrm, col, two, yaw, pitch, px, (cw, ch), K, centre), (n * cw, 28 + r * ch))
        dr.text((n * cw + 8, 8), kind, fill=(230, 210, 200))
    sheet.save(d / "lineup.png")
    # walk strips: the carry pose mid-stride, side view
    for kind in ("general", "spearman", "guard", "royal_guard"):
        m, uv, img = models[kind]
        pm = build(kind, all_poses[kind], 1)
        frames = []
        pos0 = texels(pm, uv, K, img, None, walk_pose(kind, all_poses[kind], 0.0))[0]
        radk = float(np.linalg.norm(pos0 - (pos0.min(0) + pos0.max(0)) / 2, axis=1).max())
        cell = (260, 470)
        pxk = cell[1] * 0.9 / (2 * radk) * 0.7
        for n in range(6):
            ph = n * math.pi / 3
            pos, nrm, col, two = texels(pm, uv, K, img, None, walk_pose(kind, all_poses[kind], ph))
            centre = np.array([0.0, 24 - cell[1] * 0.5 / pxk * 0.9 + 1.5, 0.0])
            frames.append(view(pos, nrm, col, two, 1.5708, 0.05, pxk, cell, K, centre))
        strip = Image.new("RGB", (cell[0] * 6, cell[1]), (20, 10, 12))
        for n, f in enumerate(frames):
            strip.paste(f, (n * cell[0], 0))
        strip.save(d / f"walk_strip_{kind}.png")


if __name__ == "__main__":
    main()
