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
PEWTER = [(70, 72, 80), (104, 106, 116), (140, 142, 152), (178, 180, 190)]
CLOTH = [(10, 10, 14), (18, 17, 23), (27, 25, 33), (38, 35, 46)]
CRIMSON = [(60, 8, 14), (98, 16, 24), (140, 26, 34), (176, 44, 48), (206, 80, 74)]
LEATHER = [(34, 22, 16), (52, 34, 24), (74, 50, 34), (96, 68, 46)]
BLADE = [(96, 102, 116), (138, 146, 160), (178, 186, 198), (214, 220, 230), (240, 244, 248)]
IVORY = [(120, 116, 108), (160, 156, 146), (200, 196, 184), (228, 224, 212), (246, 242, 232)]
FUR = [(132, 134, 146), (172, 174, 186), (206, 208, 218), (232, 234, 242), (250, 251, 255)]
WOOD = [(36, 24, 14), (58, 40, 24), (86, 60, 36), (114, 82, 50)]
GAMB = [(58, 44, 32), (86, 66, 46), (116, 92, 64), (148, 120, 84)]
SKIN = [(96, 60, 44), (138, 88, 62), (176, 120, 88), (204, 150, 112), (226, 176, 136), (240, 198, 160)]
HAIR_BROWN = [(24, 16, 12), (46, 30, 20), (74, 48, 30), (104, 70, 42), (136, 98, 60)]
HAIR_GREY = [(30, 30, 34), (64, 64, 70), (104, 104, 112), (150, 150, 158), (200, 200, 208)]
HAIR_DARK = [(14, 13, 16), (26, 24, 28), (44, 41, 46), (68, 64, 70), (98, 93, 98)]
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
                stache=False, brow="normal", iris=(84, 108, 150), scar=False, stubble=False, lines=False)
    base.update(kw)
    return base


def style(**kw):
    base = dict(plate=STEEL, trim=PEWTER, gold_edge=False, tab=BLUE, tab_edge=0.45, scale=1.0, head="guard", gamb=False, cloak=None,
                mantle=False, tassets=False, sash=False, mail=False, look=None, gold_w=False, back_shield=False, buckler=0,
                quiver=False, fur=False, big_pauldron=False)
    base.update(kw)
    return NS(**base)


CAPE_BLUE = NS(outer=BLUE, lining=BLUE, trim=GOLD, fur=False, emblem=True, long=True)
STYLES = {
    "guard": style(head="guard", back_shield=True),
    "spearman": style(head="kettle", buckler=5, look=lk(tone=0.5, hair=HAIR_BROWN, back=6, side=3, sb=4, fringe=2)),
    "halberdier": style(head="sallet", look=lk(tone=0.62, hair=HAIR_DARK, back=12, side=3, sb=4, fringe=2, stubble=True)),
    "crossbowman": style(head="brim", gamb=True, quiver=True, look=lk(tone=0.66, hair=HAIR_GOLD, back=12, side=5, sb=6, fringe=3)),
    "sergeant": style(head="bare", trim=GOLD, gold_edge=True, mail=True, sash=True, buckler=3.5, gold_w=True,
                      look=lk(tone=0.52, hair=HAIR_BROWN, beard=None, stache=True, back=9, side=6, sb=8, iris=(92, 62, 36))),
    "captain": style(head="bare", trim=GOLD, gold_edge=True, mantle=True, gold_w=True, cloak=CAPE_BLUE,
                     look=lk(tone=0.55, hair=HAIR_DARK, hair2=HAIR_GREY, grey=0.42, beard="short", stache=True, back=9, side=6, sb=9,
                             brow="heavy", iris=(96, 112, 120))),
    "royal_guard": style(head="royal_guard", plate=GILT, trim=GOLD, gold_edge=True, tab=IVORY, tab_edge=0.6, tassets=True, gold_w=True,
                         cloak=NS(outer=BLUE, lining=IVORY, trim=GOLD, fur=False, emblem=True, long=False)),
    "royal_shield": style(head="royal_shield", plate=GILT, trim=GOLD, gold_edge=True, tab=IVORY, tab_edge=0.6, tassets=True, gold_w=True),
    "royal_champion": style(head="bare", plate=GILT, trim=GOLD, gold_edge=True, tab=IVORY, tab_edge=0.6, tassets=True, gold_w=True,
                            mantle=True, fur=True, cloak=NS(outer=IVORY, lining=BLUE, trim=FUR, fur=True, emblem=True, long=True),
                            look=lk(tone=0.74, hair=HAIR_GOLD, hair2=HAIR_GREY, grey=0.0, fringe=3, back=16, side=8, sb=12,
                                    iris=(70, 118, 190), long=True, circlet=True)),
    "general": style(head="bare", plate=DARK, trim=GOLD, gold_edge=True, tab=BLUE, tab_edge=0.55, scale=1.25, mantle=True, gold_w=True,
                     tassets=True, big_pauldron=True,
                     cloak=NS(outer=CLOTH, lining=BLUE, trim=GOLD, fur=False, emblem=True, long=True),
                     look=lk(tone=0.46, hair=HAIR_DARK, hair2=HAIR_GREY, grey=0.5, fringe=2, back=6, side=4, sb=6, beard=None,
                             stubble=True, brow="heavy", scar=True, lines=True, iris=(88, 100, 112))),
}
KINDS = re.findall(r'\b[A-Z_]+\("(\w+)"', (ROOT / "src/main/java/com/mechanical/capital/GuardKind.java").read_text())
assert KINDS == list(STYLES), KINDS


def camel(i):
    p = i.split("_")
    return p[0] + "".join(w.title() for w in p[1:])


# ---------------------------------------------------------------------------------------------- the painter

def hair_px(q, L, base=0.7):
    r = L["hair"]
    stripe = (q.i * 5 + q.j // 3 * 3) % 7
    v = base + (0.18 if stripe in (0, 1) else -0.12 if stripe in (3, 4) else 0.0)
    if q.face == "top":
        v += 0.08
    elif q.face == "bottom":
        v -= 0.25
    if L["grey"] and (q.i * 3 + (q.j // 3) * 5) % 10 < L["grey"] * 10:
        return at(L["hair2"], v)
    return at(r, v)


def face_px(q, L):
    """The bare head: hair, brows, eyes, nose, mouth, and per look a moustache, beard, stubble, lines or a scar (16 x 16 texels a face)."""
    SK, t = L["skin"], L["tone"]
    i, j, fc = q.i, q.j, q.face

    def skin(d=0.0):
        return at(SK, t + d)

    if fc == "top":
        return hair_px(q, L, 0.75)
    if fc == "bottom":
        return skin(-0.3)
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
    # the front
    fr = L["fringe"] + (L["ragged"] if i % 3 == 0 else 0)
    if j < fr or ((i in (0, 1, 14, 15)) and j < L["sb"]):
        return hair_px(q, L, 0.72 - 0.04 * j)
    px = None
    heavy = L["brow"] == "heavy"
    eye_l, eye_r = 3 <= i <= 5, 10 <= i <= 12
    if j == 5 and (3 <= i <= 6 or 9 <= i <= 12):
        px = at(L["hair"], 0.3)
    elif j == 6 and heavy and (i in (4, 5, 6, 9, 10, 11)):
        px = at(L["hair"], 0.25)
    elif j == 6 and not heavy and (i in (3, 4, 11, 12)):
        px = skin(-0.2)
    elif j == 7 and (eye_l or eye_r):
        px = skin(-0.34)  # the lid
    elif j == 8 and (eye_l or eye_r):
        k = i - 3 if eye_l else 12 - i  # 0 outer corner .. 2 inner corner
        px = (236, 236, 240) if k == 0 else L["iris"] if k == 1 else (14, 12, 16)
    elif j == 9 and i in (7, 8):
        px = skin(0.14)
    elif j == 10 and i in (6, 9):
        px = skin(-0.1)
    elif j == 10 and i in (7, 8):
        px = skin(-0.26)  # under the nose
    if px is None and L["stache"] and ((j == 10 and 5 <= i <= 10 and i not in (7, 8)) or (j == 11 and 4 <= i <= 11)):
        px = hair_px(q, L, 0.5 if j == 11 else 0.6)
    if px is None and j == 12 and 6 <= i <= 9:
        px = (112, 54, 52) if L["beard"] or True else None
    if px is None and j == 13 and i in (7, 8) and not L["beard"]:
        px = skin(-0.12)  # the lower lip's shadow
    if px is None and L["beard"] and ((j >= 10 and (i <= 3 or i >= 12)) or j >= 13 or (j == 12 and (i <= 5 or i >= 10)) or (j == 11 and (i <= 3 or i >= 12))):
        px = hair_px(q, L, 0.55)
    if px is None and L["stubble"] and j >= 11 and (i * 5 + j * 3) % 7 == 0:
        px = lerp(skin(), at(L["hair"], 0.4), 0.22)
    if px is None and L["lines"]:
        if (j in (10, 11) and i in (5, 10)) or (j == 3 and 3 <= i <= 12 and i % 2 == 0):
            px = skin(-0.2)
    if L["scar"]:  # the General's scar: across his left eye as seen from the front, the eye under it dull
        if j == 8 and eye_l:
            px = (196, 204, 212) if i == 3 else (178, 190, 206) if i == 4 else (122, 128, 140)
        scar = {3: 6, 4: 6, 5: 5, 6: 5, 7: 5, 8: 4, 9: 4, 10: 4, 11: 3}
        if scar.get(j) == i:
            px = (238, 214, 200)
        elif scar.get(j) is not None and abs(scar[j] - i) == 1 and j in range(5, 10):
            px = (150, 92, 84) if i > scar[j] else (200, 156, 140)  # the raised edges
    return px if px is not None else skin(0.12 * (0.5 - j / 16))


def painter(st):
    P, trim, L = st.plate, st.trim, st.look
    gold_w = st.gold_w

    def plate(q, lames=0, rivets=True):
        """A steel plate: light along the face's top edge, a dark lower edge, lame lines every `lames` rows."""
        f = light(q)
        top_edge, low_edge = q.j == 0, q.j == q.fh - 1
        side_edge = q.i == 0 or q.i == q.fw - 1
        if q.face in ("top", "bottom"):
            top_edge = low_edge = False
            side_edge = q.i == 0 or q.i == q.fw - 1 or q.j == 0 or q.j == q.fh - 1
        if lames and q.face not in ("top", "bottom") and q.j % lames == lames - 1 and not low_edge:
            return at(P, f * 0.35)
        if lames and lames > 2 and q.face not in ("top", "bottom") and q.j % lames == 0 and q.j > 0:
            return at(P, f * 0.8 + 0.05)
        if top_edge:
            return at(trim, 0.55 + f * 0.4) if st.gold_edge and q.face == "front" else at(P, f * 0.9 + 0.2)
        if low_edge:
            return at(P, f * 0.3)
        if side_edge:
            return at(P, f * 0.62)
        mid = 1.0 - abs((q.i + 0.5) / q.fw - 0.4) * 1.4  # a sheen across the middle of the plate
        return at(P, f * (0.55 + 0.25 * max(0.0, mid)))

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
        edge = q.i < 2 or q.i >= q.fw - 2
        trimr = cl.trim
        if q.face == "front":  # the lining, against his back
            if edge:
                return at(trimr, 0.45 if not cl.fur else 0.65)
            return at(cl.lining, 0.12 + 0.12 * (1 - q.j / q.fh)) if cl.lining is BLUE else at(cl.lining, 0.5 + 0.1 * (1 - q.j / q.fh))
        if q.face == "back":
            hem = (not top or not cl.long) and q.j >= q.fh - 2
            if edge or hem:
                return at(trimr, 0.7 + (0.2 if (q.i + q.j) % 2 else 0) if cl.fur else 0.55)
            if cl.fur and (not top or not cl.long) and q.j >= q.fh - 5:
                return at(FUR, 0.7 + 0.25 * h(q.i, q.j, 4))
            if not top and cl.long and not cl.fur and q.fh - 6 <= q.j < q.fh - 4 and 3 < q.i < q.fw - 4:
                return at(GOLD, 0.4)  # a band above the hem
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
            return at(cl.outer, fold * (0.75 + 0.35 * (1 - depth)) + 0.05 + (0.15 if cl.outer is IVORY else 0))
        if q.face == "bottom":
            return at(trimr, 0.5)
        return at(cl.outer, q.i % 2 * 0.1 + light(q) * 0.5)

    def colour(mat, q):
        f = light(q)
        if mat not in ("tabard", "shield", "cape", "face", "hair", "mail", "quilt", "skin", "buckler", "tower", "horsehair", "sash", "pennon") \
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
                return (70, 120, 220) if q.j == 1 else (36, 66, 150)  # a blue gem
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
        if mat == "mask":  # the gilt face mask: brow ridge, eye slits, a nose ridge, a mouth slit
            if q.face == "front":
                if q.j == 2 and q.i in (1, 2, 4, 5):
                    return CLOTH[0]
                if q.j == 1 and 1 <= q.i <= q.fw - 2:
                    return at(GOLD, 0.95)
                if q.i == q.fw // 2 and 2 <= q.j <= 4:
                    return at(GOLD, 0.98)
                if q.j == q.fh - 1 and 2 <= q.i <= 4:
                    return CLOTH[1]
                return at(GOLD, 0.45 + 0.3 * (1 - abs(q.i - 3) / 3))
            return at(GOLD, 0.35 + f * 0.4)
        if mat == "greathelm":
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
            return at(BLUE, f * (0.7 if streak else 0.95) + 0.1)
        if mat == "horsehair":
            streak = (q.i + q.j // 2) % 3 == 0 or h(q.i, q.j, 3) > 0.72
            tip = q.face != "top" and q.j >= q.fh - 2 and q.fh > 6
            return at(BLUE, f * (0.5 if streak else 0.9) + 0.18 + (0.12 if tip else 0))
        if mat == "mail":
            return at(P if P is not STEEL else STEEL, 0.28 + 0.3 * ((q.i + q.j) % 2) + f * 0.22)
        if mat == "quilt":
            seam = (q.i + q.j) % 5 == 0 or (q.i - q.j) % 5 == 0
            return at(GAMB, f * 0.45 + (0.0 if seam else 0.38))
        # ---- body
        if mat == "gorget":
            return plate(q, lames=1)
        if mat == "cuirass":
            if q.face == "front" and q.j in (q.fh - 3,):
                return at(P, f * 0.4)
            return plate(q)
        if mat == "breast":
            if q.face == "front" and q.i == q.fw // 2:
                return at(P, 0.95)  # the keel of the breastplate
            if q.face == "front" and q.j == 0:
                return at(trim, 0.6 + f * 0.3) if st.gold_edge else at(P, f + 0.1)
            return plate(q)
        if mat == "fauld":
            return plate(q, lames=2)
        if mat == "tasset":
            return plate(q, lames=3)
        if mat == "belt":
            if q.face == "front" and q.fw // 2 - 1 <= q.i <= q.fw // 2:
                return at(GOLD, 0.7 if q.i == q.fw // 2 - 1 else 0.5)  # the buckle
            return at(LEATHER, f * 0.8)
        if mat == "tabard":  # texels: the emblem on its breast, a gold edge and hem
            if q.face not in ("front", "back"):
                return at(st.tab, f * 0.6)
            if q.i in (0, q.fw - 1) or q.j >= q.fh - 2:
                return at(GOLD, st.tab_edge)
            e = stamp(q.i - (q.fw - 16) // 2, q.j - 1)
            if e:
                return e
            fold = 0.5 if (q.i // 2) % 3 == 1 else 0.6
            if st.tab is IVORY:
                return at(IVORY, 0.55 + 0.12 * (1 - q.j / q.fh) - (0.1 if (q.i // 2) % 3 == 1 else 0))
            return at(BLUE, fold * (0.75 + 0.3 * (1 - q.j / q.fh)))
        if mat == "sash":  # the sergeant's sash: crimson with a gold fringe along its lower edge
            if q.face != "front" and q.face != "back":
                return at(CRIMSON, f * 0.6)
            if q.j >= q.fh - 1:
                return at(GOLD, 0.5 + (0.3 if q.i % 2 else 0))
            return at(CRIMSON, 0.5 + 0.25 * (1 - q.j / q.fh) + (0.08 if (q.i // 2) % 2 else 0))
        if mat == "pauldron":
            if st.big_pauldron and q.face == "top" and q.i == q.fw // 2:
                return at(trim, 0.8)
            return plate(q, lames=2)
        if mat == "spike":
            return at(trim, 0.4 + f * 0.55)
        if mat == "arm":
            if q.face != "top" and q.j in (4, 5):
                return plate(q) if q.j == 4 else at(P, f * 0.35)  # the elbow
            return plate(q, lames=3)
        if mat == "cuff":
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
            e = stamp(int((q.x + 7.5) * K + 1) // 1, int((q.y + 12) * K), 2)
            if e:
                return e
            return at(BLUE, 0.5 + 0.2 * (0.5 - q.y / 28) - (0.1 if int(q.x * K) // 2 % 4 == 1 else 0))
        if mat == "cape":
            return cape(q, q.key)
        if mat == "collar":
            if q.j == 0 and q.face not in ("top", "bottom") or q.face == "top" and q.j == 0:
                return at(st.cloak.trim, 0.6 + f * 0.3) if not st.fur else at(FUR, 0.7 + 0.25 * h(q.i, q.j, 2))  # the gilt edge / the fur
            if st.fur:
                return at(FUR, 0.5 + 0.2 * f + 0.25 * h(q.i, q.j, 6))
            if q.face == "front":
                return at(GOLD, 0.2)  # the lining, seen behind the head
            return at(BLUE, f * 0.75 + (0.1 if q.i % 2 == 0 else 0))
        if mat == "drape":
            if st.fur:
                return at(FUR, 0.45 + 0.2 * f + 0.3 * h(q.i, q.j, 8))
            if q.face in ("front", "back", "left", "right") and q.j == q.fh - 1:
                return at(GOLD, 0.55)
            return at(BLUE if st.cloak.outer is not CLOTH else CLOTH, f * 0.8 + 0.1) if st.cloak.outer is not CLOTH else at(BLUE, f * 0.6 + 0.05)
        if mat == "clasp":
            return at(GOLD, 0.45 + f * 0.5) if q.face != "bottom" else GOLD[0]
        if mat == "chain":
            return at(GOLD, 0.7 if q.i % 2 == 0 else 0.4)
        # ---- weapons
        if mat == "blade":
            if q.face in ("front", "back") and q.i == q.fw // 2:
                return at(BLADE, 0.45)  # the fuller
            return at(BLADE, f + 0.1)
        if mat == "guard":
            return at(trim if gold_w else STEEL, 0.4 + f * 0.5)
        if mat == "grip":
            return at(LEATHER, 0.3 + (0.4 if q.j % 2 == 0 else 0.1))
        if mat == "pommel":
            return at(GOLD if gold_w else PEWTER, 0.4 + f * 0.5)
        if mat == "w_wood":
            base = 0.42 + (0.22 if q.i == 0 else -0.1 if q.i == q.fw - 1 else 0.0)
            return at(WOOD, base + (0.3 if h(q.i, q.j, 12) > 0.8 else 0) - (0.25 if h(q.i, q.j // 3, 13) > 0.85 else 0) + (f - 0.6) * 0.3)
        if mat == "w_iron":
            e = q.i in (0, q.fw - 1) or q.j in (0, q.fh - 1)
            return at(STEEL, 0.3 + f * 0.55 + (0.12 if q.j == 0 else 0) - (0.1 if e and q.j != 0 else 0))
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
                return at(BLADE, 0.55 + 0.25 * (q.i / max(1, q.fw)) + (0.08 if q.j == 0 else 0))
            return at(BLADE, 0.45 + f * 0.4)
        if mat == "w_gold":
            return at(GOLD, 0.4 + f * 0.55 - (0.25 if q.j == q.fh - 1 and q.face not in ("top", "bottom") else 0))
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
    b("body", "belt", -4.5, 9, -2.5, 9, 1, 5)
    b("body", "fauld", -4.5, 10, -2.5, 9, 3, 5)
    b("body", "tabard", -4.5, 10, -3.1, 9, 10, 0, key="tabard_front")
    if st.sash:  # across the chest from the right shoulder to the left hip, a knot and two tails
        for k in range(5):
            b("body", "sash", -3.5 + 1.8 * k, 0.2 + 2.0 * k, -3.5 - 0.0, 2.5, 3, 0.5, key=f"sash{k}")
        b("body", "sash", 2.5, 8.8, -3.7, 2, 5, 0.5, key="sash_tail")
    if st.mail:
        b("body", "mail", -4.5, -3, -3, 9, 3, 6)
    if st.head == "royal_shield" or st.head == "royal_guard" and False:
        pass
    # arms
    for side, name in ((RIGHT, "right_arm"), (LEFT, "left_arm")):
        m.part(name, None, (5 * side, 2, 0), (0, 0, 0))
        arm_mat = "quilt" if st.gamb else "arm"
        if st.big_pauldron:
            m.limb(name, side, (-3, -2, -2, 4, 12, 4), (-5, -4.5, -3.5, 7, 4, 7), (-5.5, -0.5, -3, 6, 2, 6), (-3.5, 8, -2.5, 5, 3, 5),
                   (-2.5, -7, -1, 1.5, 3, 2), mat=[arm_mat, "pauldron", "pauldron", "cuff", "spike"])
        else:
            m.limb(name, side, (-3, -2, -2, 4, 12, 4), (-4, -3, -3, 5, 4, 6), (-4, 0, -2.5, 5, 2, 5), (-3.5, 8, -2.5, 5, 3, 5),
                   mat=[arm_mat, "pauldron", "pauldron", "cuff"])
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
            b("head", "hair", -4.5, -8.5, 4.25, 9, 15, 1.5, key="hair_long")
            b("head", "hair", -4.75, -8, -2, 1, 9, 6.5, key="hair_side_r")
            b("head", "hair", 3.75, -8, -2, 1, 9, 6.5, key="hair_side_l")
        elif hd == "bare" and L["back"] >= 9:
            b("head", "hair", -4.25, -8.5, 3.25, 8.5, 5.5, 1.25, key="hair_back")
        if L["stache"]:
            b("head", "beard", -2.5, -3, -4.5, 5, 1, 0.5, key="stache")
        if L["beard"]:
            b("head", "beard", -3.5, -1.5, -4.5, 7, 3, 0.75, key="beard")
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
        b("mantle", "drape", -6.5, -1.6, -3.2, 13, 2, 7)
        b("mantle", "collar", -5.5, -4.6 if st.head != "bare" else -3.6, 4.6, 11, 3, 1)
        b("mantle", "collar", -5.5, -4.6 if st.head != "bare" else -3.6, -1.4, 1, 3, 6, key="collar_r")
        b("mantle", "collar", 4.5, -4.6 if st.head != "bare" else -3.6, -1.4, 1, 3, 6, key="collar_l")
        b("mantle", "clasp", -4.5, -0.4, -3.8, 2, 2, 1)
        b("mantle", "clasp", 2.5, -0.4, -3.8, 2, 2, 1)
        b("mantle", "chain", -2.5, 0.6, -3.6, 5, 1, 0)
    cl = st.cloak
    if cl and cl.long:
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
        m.part("buckler", "left_arm", (4.25, 5.5 if R >= 5 else 5, 0))
        b("buckler", "buckler", 0, -R, -R * 0.6, 0.5, 2 * R, R * 1.2, key="b0")
        b("buckler", "buckler", 0, -R * 0.6, -R, 0.5, R * 1.2, 2 * R, key="b1")
        b("buckler", "buckler", 0, -R * 0.8, -R * 0.8, 0.5, R * 1.6, R * 1.6, key="b2")
        b("buckler", "w_gold", 0.5, -1, -1, 1, 2, 2, key="boss")
        b("buckler", "w_leather", -1.25, -1, -1, 1.25, 2, 2, key="strap")


# ---- weapons: boxes in the weapon's own frame (origin where the main hand holds it; -y toward the head of a polearm).

def w_sword(m, st, G, blade=12, gold=False):
    b = m.box
    b("weapon", "pommel", -1, -6, -1, 2, 2, 2)
    b("weapon", "grip", -0.5, -4, -0.5, 1, 4, 1)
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
    b = m.box
    b("weapon", "w_wood", -0.5, -26, -0.5, 1, 26 + G - 1.5, 1)
    b("weapon", "w_gold", -1.25, -29, -1.25, 2.5, 3.5, 2.5)
    for x0, y0, w, hh in ((-1, -33, 2.5, 4), (-0.5, -37, 3, 4), (0, -41, 3, 4), (0.5, -44, 3, 3), (1.5, -47, 2, 3), (2, -49, 1.5, 2)):
        b("weapon", "w_blade", x0, y0, -0.5, w, hh, 1)
    b("weapon", "w_gold", -1.25, -25, -1.25, 2.5, 1, 2.5)
    b("weapon", "pennon", 0.5, -25, -0.25, 6, 3, 0.5, key="penA")
    b("weapon", "pennon", 6.5, -24, -0.25, 3, 1.5, 0.5, key="penB")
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
    b("weapon", "grip", -0.75, -3.5, -0.75, 1.5, 8, 1.5)
    b("weapon", "guard", -5.5, -5, -1, 11, 1.5, 2)
    b("weapon", "guard", -6.5, -6.5, -1, 1, 2, 2, key="q_r")
    b("weapon", "guard", 5.5, -6.5, -1, 1, 2, 2, key="q_l")
    b("weapon", "blade", -1.5, -36, -0.5, 3, 31, 1)
    b("weapon", "blade", -1, -38, -0.5, 2, 2, 1)
    b("weapon", "blade", -0.5, -39, -0.5, 1, 1, 1)


def w_hammer(m, st, G):
    b = m.box
    b("weapon", "w_wood", -1, -21, -1, 2, 30, 2)
    b("weapon", "w_leather", -1.25, -2, -1.25, 2.5, 8, 2.5)
    b("weapon", "w_gold", -1.5, -17, -1.5, 3, 1, 3)
    b("weapon", "w_gold", -1.5, -9, -1.5, 3, 1, 3, key="band2")
    b("weapon", "w_gold", -1.25, 8, -1.25, 2.5, 1, 2.5, key="butt")
    b("weapon", "w_hammer", -3, -30, -3, 6, 9, 6)
    b("weapon", "w_hammer", -3.5, -31, -8, 7, 11, 5, key="face")
    b("weapon", "w_hammer", -2, -29, 3, 4, 6, 3, key="peen1")
    b("weapon", "w_hammer", -1.5, -28.5, 6, 3, 5, 3, key="peen2")
    b("weapon", "w_hammer", -1, -28, 9, 2, 4, 3, key="peen3")
    b("weapon", "w_hammer", -0.75, -35, -0.75, 1.5, 5, 1.5, key="topspike")


def w_tower(m, st):
    b = m.box
    b("shield", "tower", -7.5, -13, -3.5, 15, 19, 1, key="t0")
    for k, (x0, y0, w, hh) in enumerate(((-6.5, 6, 13, 3), (-5, 9, 10, 3), (-3, 12, 6, 2), (-1.5, 14, 3, 1))):
        b("shield", "tower", x0, y0, -3.5, w, hh, 1, key=f"t{k + 1}")
    b("shield", "w_gold", -7.5, -13, -4, 15, 1, 0.5, key="rim_top")
    b("shield", "w_gold", -7.5, -12, -4, 1, 18, 0.5, key="rim_l")
    b("shield", "w_gold", 6.5, -12, -4, 1, 18, 0.5, key="rim_r")


WEAPONS = {
    "guard": (w_sword, True),  # (builder, ground reaching)
    "spearman": (w_spear, True), "halberdier": (w_halberd, True), "crossbowman": (w_crossbow, False), "sergeant": (w_mace, False),
    "captain": (w_sword, True), "royal_guard": (w_glaive, True), "royal_shield": (w_sword, False),
    "royal_champion": (w_greatsword, False), "general": (w_hammer, False),
}

# ---------------------------------------------------------------------------------------------- the poses

HANG = {"r": (-0.06, 0.0, 0.10), "l": (-0.06, 0.0, -0.10)}  # a free arm hanging a little away from the body
SW2 = {"r": (-1.2, -2, -0.5), "l": (1.2, -2, -0.5)}  # both hands round the sword's grip, one each side
G1 = {"r": (0, -2, 0)}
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
    "crossbowman": [P((-0.12, -0.85, 0), ("r", (-1, 9, -4)), g={"r": (0, 0, 0), "l": (0, 1, -4.5)}),
                    P((-0.25, -0.85, 0), ("r", (-1, 8.5, -4)), g={"r": (0, 0, 0), "l": (0, 1, -4.5)}),
                    P((-0.35, -0.85, 0), ("r", (-1, 8.0, -4)), g={"r": (0, 0, 0), "l": (0, 1, -4.5)})],
    "sergeant": [P((0, 0, 0), ("r", (-6, 8, -5.5)), g={"r": (0, -3, 0)}), P((-0.35, 0, 0), ("r", (-6.5, 9, -5)), g={"r": (0, -3, 0)}),
                 P((-0.45, 0, 0), ("r", (-6.5, 8.5, -5.5)), g={"r": (0, -3, 0)})],
    "royal_guard": [P((0, 0, 0), pivot=(-3.2, 10, -5), g={"r": (-1.2, 2, -0.5), "l": (1.2, -1.5, -0.5)}), P((-0.35, 0, 0), ("r", (-6.5, 10, -5)), g={"r": (0, 0, 0)}),
                    P((-0.45, 0, 0), ("r", (-6.5, 9, -5.5)), g={"r": (0, 0, 0)})],
    "royal_shield": [P((math.pi, 0, 0), ("r", (-6, 7, -6.5)), g=G1, fixed={"l": (-0.9, 0, 0.12)}),
                     P((2.95, 0, 0), ("r", (-6, 7, -6.5)), g=G1, fixed={"l": (-0.9, 0, 0.12)}),
                     P((2.9, 0, 0), ("r", (-6, 7, -6.5)), g=G1, fixed={"l": (-0.9, 0, 0.12)})],
    "royal_champion": [P((-0.5, 0, 0), ("r", (-6.5, 8, -5)), g={"r": (0, 0, 0)}), P((-0.5, 0, 0), ("r", (-6.5, 8, -5)), g={"r": (0, 0, 0)}),
                       P((-0.55, 0, 0), ("r", (-6.5, 8, -5)), g={"r": (0, 0, 0)})],
    "general": [P((-0.5, 0, 0), ("r", (-6.5, 10, -5)), g={"r": (0, -4, 0)}), P((-0.5, 0, 0), ("r", (-6.5, 10, -5)), g={"r": (0, -4, 0)}),
                P((-0.55, 0, 0), ("r", (-6.5, 9.5, -5)), g={"r": (0, -4, 0)})],
}

_AX = np.arange(-2.6, 0.61, 0.04)
_AY = np.arange(-0.8, 0.81, 0.1)
_AZ = np.arange(-1.6, 1.61, 0.04)


def hand_at(side, rot, s):
    """The middle of the hand (the cuff's palm) in model space for an arm with rotation rot (xr, yr, zr); arrays allowed."""
    xr, yr, zr = rot
    hx, hy = side * 1.0 * s, 10.5 * s
    cx, sx, cy, sy, cz, sz = np.cos(xr), np.sin(xr), np.cos(yr), np.sin(yr), np.cos(zr), np.sin(zr)
    y1, z1 = hy * cx, hy * sx  # Rx on (hx, hy, 0)
    x2, z2 = cy * hx + sy * z1, -sy * hx + cy * z1  # Ry
    x3, y3 = cz * x2 - sz * y1, sz * x2 + cz * y1  # Rz
    return x3 + 5 * side * s, y3 + 2 * s - 24 * (s - 1), z2


def solve_arm(side, target, s):
    """The arm rotation whose hand is nearest the target (a small pull toward yr = 0 and a modest swing keeps it natural)."""
    X, Y, Z = np.meshgrid(_AX, _AY, _AZ, indexing="ij")
    hx, hy, hz = hand_at(side, (X, Y, Z), s)
    d = (hx - target[0]) ** 2 + (hy - target[1]) ** 2 + (hz - target[2]) ** 2 + 0.3 * Y ** 2
    i = np.unravel_index(np.argmin(d), d.shape)
    best = (float(X[i]), float(Y[i]), float(Z[i]))
    ax, ay, az = (np.arange(c - 0.05, c + 0.0501, 0.01) for c in best)
    X, Y, Z = np.meshgrid(ax, ay, az, indexing="ij")
    hx, hy, hz = hand_at(side, (X, Y, Z), s)
    d = (hx - target[0]) ** 2 + (hy - target[1]) ** 2 + (hz - target[2]) ** 2 + 0.3 * Y ** 2
    i = np.unravel_index(np.argmin(d), d.shape)
    rot = (float(X[i]), float(Y[i]), float(Z[i]))
    p = [float(v) for v in hand_at(side, rot, s)]
    return rot, p, math.dist(p, target)


def conv(p, s):
    """Design coordinates (unscaled model) to the scaled model."""
    return (p[0] * s, p[1] * s - 24 * (s - 1), p[2] * s)


def solve_kind(kind):
    """Three solved poses: dict(w=(px,py,pz,rx,ry,rz), r=(rot), l=(rot), hold=mask, res=worst residual)."""
    st, out = STYLES[kind], []
    s = st.scale
    for sp in POSE_SPECS[kind]:
        R = rot_matrix(*sp["rot"])
        g = {k: tuple(c * s for c in v) for k, v in sp["g"].items()}
        arms, res = {}, 0.0
        if sp["pivot"]:
            pivot = conv(sp["pivot"], s)
        else:
            side, tgt = sp["main"]
            rot, hand, r = solve_arm(RIGHT if side == "r" else LEFT, conv(tgt, s), s)
            arms[side] = rot
            gl = mv(R, g[side])
            pivot = tuple(hand[i] - gl[i] for i in range(3))
        for side, gp in g.items():
            if side in arms:
                continue
            gw = mv(R, gp)
            tgt = tuple(pivot[i] + gw[i] for i in range(3))
            rot, hand, r = solve_arm(RIGHT if side == "r" else LEFT, tgt, s)
            arms[side] = rot
            res = max(res, r)
        hold = 0
        for side, rot in sp["fixed"].items():
            arms[side] = rot
        for side in ("r", "l"):
            if side in g or side in sp["fixed"]:
                hold |= 1 if side == "r" else 2
            if side not in arms:
                arms[side] = sp["free"].get(side, HANG[side])
        out.append(dict(w=(*pivot, *sp["rot"]), r=arms["r"], l=arms["l"], hold=hold, res=res))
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
            part["rot"] = tuple(pose["r"])
        elif part["name"] == "left_arm":
            part["rot"] = tuple(pose["l"])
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
    "royal_guard": (GOLD[2], BLUE[3], "capital_guard_royal_guard_spawn_egg"), "royal_shield": (GOLD[3], STEEL[5], "capital_guard_royal_shield_spawn_egg"),
    "royal_champion": (IVORY[3], GOLD[3], "capital_guard_royal_champion_spawn_egg"), "general": (DARK[4], GOLD[3], "capital_guard_general_spawn_egg"),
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
    holds = ",\n".join(f"        {{{', '.join(str(p['hold']) for p in all_poses[k])}}}" for k in KINDS)
    src = f"""package com.mechanical.client.capital;

/**
 * GENERATED by scripts/gen_capital_guard.py. Do not edit. Per GuardKind ordinal, three poses (0 stand at his post, 1 carry on a patrol,
 * 2 march in a squad), each 12 floats: the weapon part's pivot x, y, z and rotation x, y, z; the right arm's rotation x, y, z; the
 * left arm's rotation x, y, z. The arms were solved so that both hands close on the weapon's grips in every pose.
 * HOLD: per kind and pose, bit 0 = the right arm holds (no free swing), bit 1 = the left arm holds.
 */
final class CapitalGuardPoses {{
    static final float[][][] POSE = {{
{(","+chr(10)).join(rows)}
    }};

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
    pose["right_leg"] = ((0, 0, 0), (c * 0.9, 0, 0))
    pose["left_leg"] = ((0, 0, 0), (s_ * 0.9, 0, 0))
    if not hold & 1:
        pose["right_arm"] = ((0, dy, 0), (s_ * 0.6, 0, 0))
    if not hold & 2:
        pose["left_arm"] = ((0, dy, 0), (c * 0.6, 0, 0))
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
        for n, (yaw, pitch) in enumerate(((0.0, 0.0), (0.7, 0.1), (-0.7, 0.1))):
            out.paste(view(pos, nrm, col, two, yaw, pitch, px, cell, K, centre), (n * cell[0], 0))
        out.save(d / f"face_{kind}.png")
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
        for r, (yaw, pitch) in enumerate(((0.0, 0.08), (3.1416, 0.1))):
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
