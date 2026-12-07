"""The Capital's court (capital/CapitalCourt.java, capital/CourtKind.java): the royal family and the castle's servants.
One script writes everything (docs/capital-plan.md, "Court and servants (looks and animation)"):
- client/capital/CapitalCourtGeometry.java: one LayerDefinition per kind (king, queen, prince, princess, steward, maid, footman, page),
  box models with painted skins. All kinds share one skeleton (body at the hips, head / arms with elbows as children, legs) so one
  animator (CapitalCourtModel) drives them all; props (sceptre, staff, broom, basket, tray, jug, ...) are parts that show per mode.
- client/capital/CapitalCourtPoses.java: per kind and pose (0 stand, 1 carry/walk, 2 at work): rotations of every animated part
  (the hands are placed by an IK search so they close on grips, belts and trays), props shown per pose, idle and work oscillations,
  walk amplitudes and the cloth that sways (cape, skirts, robes, braids).
- textures/entity/capital/court_<id>.png, the spawn eggs' textures, items, models and lang entries.
- --preview <dir>: lineup, per kind five-view stand / walk / work, faces of the royals, a walk strip per royal.
The Princess (about 9) and the Page (about 11) are children: the geometry itself is smaller with a bigger head.
Run: python scripts/gen_capital_court.py   (add --preview <dir>)
"""
import math
import re
import sys
from pathlib import Path
from types import SimpleNamespace as NS

import numpy as np
from PIL import Image, ImageDraw

sys.path.insert(0, str(Path(__file__).resolve().parent))
import gen_capital_guard as G  # noqa: E402  (palettes, face and hair painters, emblem, egg)
from box_paint import Model, h, java_method, lerp, pack, paint, write_java  # noqa: E402
from capital_emblem import COLOURS as EMBLEM_COLOURS, EMBLEM  # noqa: E402
from critter_paint import mv, rot_matrix, world  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
A = ROOT / "src/main/resources/assets/mechanical"
TEX = A / "textures"
JAVA = ROOT / "src/main/java/com/mechanical/client/capital"

K = 2
RIGHT, LEFT = -1, 1
at, light = G.at, G.light
BLUE, GOLD, IVORY, FUR, LEATHER, CLOTH, WOOD, SKIN = G.BLUE, G.GOLD, G.IVORY, G.FUR, G.LEATHER, G.CLOTH, G.WOOD, G.SKIN
CRIMSON, STEEL, BLADE, PEWTER = G.CRIMSON, G.STEEL, G.BLADE, G.PEWTER
HAIR_BROWN, HAIR_GOLD = G.HAIR_BROWN, G.HAIR_GOLD
HAIR_GREY = [(70, 70, 80), (118, 118, 128), (166, 166, 176), (206, 206, 214), (238, 238, 244)]
WHITE = [(120, 122, 134), (168, 170, 182), (206, 208, 218), (232, 234, 242), (252, 252, 255)]
NAVY = [(6, 8, 16), (12, 15, 30), (20, 25, 48), (30, 38, 70), (44, 56, 96)]
PALE = [(112, 134, 180), (150, 172, 214), (186, 206, 238), (214, 228, 248), (238, 244, 252)]
GREYBLUE = [(34, 44, 64), (52, 66, 92), (74, 92, 124), (100, 120, 152), (128, 148, 178)]
SAPPH = [(14, 28, 96), (30, 64, 170), (80, 130, 230), (190, 220, 255)]
RUBY = [(70, 6, 14), (140, 18, 30), (214, 48, 56), (255, 170, 170)]
STRAW = [(120, 98, 40), (158, 130, 56), (190, 162, 80), (214, 188, 106), (232, 212, 140)]
WICKER = [(70, 44, 20), (100, 66, 30), (130, 90, 44), (160, 116, 60)]
HAIR_CHEST = [(34, 20, 14), (62, 36, 22), (92, 56, 32), (122, 78, 46), (152, 102, 62)]
HAIR_WIG = [(140, 140, 152), (176, 176, 190), (208, 208, 220), (232, 232, 240), (250, 250, 254)]
HAIR_AUBURN = [(50, 22, 12), (86, 38, 18), (122, 58, 26), (156, 84, 36), (186, 112, 52)]
HAIR_LIGHT = [(150, 118, 52), (192, 156, 78), (222, 190, 110), (240, 214, 148), (252, 236, 190)]
CERAMIC = [(70, 90, 140), (110, 134, 184), (158, 178, 214), (210, 222, 240), (248, 250, 255)]


# ---------------------------------------------------------------------------------------------- materials

def fab(ramp, base=0.55, hem=None, hem_rows=0, fold=2, weave=True, edge=None, edge_w=1, top=None, top_rows=1):
    """Cloth: tone from the light, soft vertical folds, a faint weave, a trim at the hem or the top, side edges on the flat faces."""
    def f(q):
        lt = light(q)
        v = base + (lt - 0.6) * 0.65
        if fold and q.face not in ("top", "bottom"):
            s = (q.i // fold) % 3
            v += 0.07 if s == 0 else -0.09 if s == 2 else 0.0
        if weave and base < 0.66 and (q.i + q.j) % 2 == 0:
            v += 0.03
        if q.face == "bottom":
            v -= 0.2
        if q.face not in ("top", "bottom"):
            if hem and hem_rows and q.j >= q.fh - hem_rows:
                return at(hem[0], hem[1] + (lt - 0.6) * 0.5)
            if top and q.j < top_rows:
                return at(top[0], top[1] + (lt - 0.6) * 0.5)
            if edge and q.face in ("front", "back") and (q.i < edge_w or q.i >= q.fw - edge_w):
                return at(edge[0], edge[1] + (lt - 0.6) * 0.5)
        return at(ramp, v)
    return f


def gold(base=0.55, bands=True):
    def f(q):
        lt = light(q)
        v = base + (lt - 0.6) * 0.9
        if bands and q.face not in ("top", "bottom"):
            v += 0.16 if q.j == 0 else -0.22 if q.j == q.fh - 1 else 0.0
        return at(GOLD, v)
    return f


def metal(ramp, base=0.6):
    def f(q):
        lt = light(q)
        v = base + (lt - 0.6) * 0.85
        if q.face not in ("top", "bottom"):
            v += 0.15 if q.j == 0 else -0.2 if q.j == q.fh - 1 else 0.0
            v += 0.08 if q.i == 0 else 0.0
        return at(ramp, v)
    return f


def steel(ramp=BLADE, edge=GOLD):
    """Polished plate: a bright top edge, a sheen across, a gilt lower edge."""
    def f(q):
        lt = light(q)
        v = 0.3 + lt * 0.55
        flat = q.face not in ("top", "bottom")
        if flat and q.j == 0:
            return at(ramp, 0.97)
        if flat and q.j == q.fh - 1:
            return at(edge, 0.55) if edge else at(ramp, 0.25)
        if flat and (q.i == 0 or q.i == q.fw - 1):
            return at(ramp, v * 0.7)
        sheen = 1.0 - abs((q.i + 0.5) / max(1, q.fw) - 0.4) * 1.2
        return at(ramp, v * (0.7 + 0.3 * max(0.0, sheen)))
    return f


def gem(ramp):
    def f(q):
        lt = light(q)
        v = 0.45 + (lt - 0.6) * 0.8 + (0.35 if (q.i == 0 and q.j == 0) else 0.0)
        return at(ramp, v)
    return f


def wood(ramp=WOOD, along="y"):
    def f(q):
        lt = light(q)
        v = 0.45 + (lt - 0.6) * 0.5 + (0.18 if h(q.i, q.j // 3, 12) > 0.8 else 0) - (0.2 if h(q.i, q.j // 2, 13) > 0.85 else 0)
        if q.i == 0:
            v += 0.12
        return at(ramp, v)
    return f


def leather(ramp=LEATHER, base=0.5, top=None):
    return fab(ramp, base, fold=0, weave=False, hem=(CLOTH, 0.25), hem_rows=1, top=top)


def ermine(q, base=0.82):
    """White fur with black tails in staggered rows."""
    lt = light(q)
    v = base + (lt - 0.6) * 0.4
    r = q.j // 5
    x, y = (q.i + (2 if r % 2 else 0)) % 5, q.j % 5
    if q.face not in ("top", "bottom") and ((x == 2 and y in (1, 2, 3)) or (x in (1, 3) and y == 3)):
        return (24, 22, 30)
    return at(FUR, v + (0.05 if (q.i + q.j) % 2 else 0))


def brocade(ramp, base=0.35, gold_t=0.6, sc=6):
    """Cloth with a gold lattice and a dot in every diamond."""
    def f(q):
        lt = light(q)
        v = base + (lt - 0.6) * 0.6
        if q.face not in ("top", "bottom"):
            d1, d2 = (q.i + q.j) % sc, (q.i - q.j) % sc
            if d1 == 0 or d2 == 0:
                return at(GOLD, gold_t + (lt - 0.6) * 0.7)
            if d1 == sc // 2 and d2 == sc // 2:
                return at(GOLD, gold_t + 0.2 + (lt - 0.6) * 0.5)
        return at(ramp, v)
    return f


PAGE_EMB = [  # the Capital Emblem redrawn at 12 x 12 texels for the page's narrow chest (same letters as capital_emblem.EMBLEM)
    "oooooooooooo", "ogGGGGGGGGdo", "ogBGBGGBGBdo", "ogBGGGGGGBdo", "ogBBGggGBBdo", "ogBBGggGBBdo",
    "ogBBGgkGBBdo", "ogBBGgkGBBdo", ".ogBBBBBBdo.", "..ogBBBBdo..", "...ogBBdo...", "....oodo....",
]
assert all(len(r) == 12 for r in PAGE_EMB)


def PAGE_EMBLEM(x, y):
    if not (0 <= x < 12 and 0 <= y < 12) or PAGE_EMB[y][x] == ".":
        return None
    return EMBLEM_COLOURS[PAGE_EMB[y][x]]


def stamp_small(x, y, size=10):
    """The Capital Emblem shrunk to size x size texels (nearest texel), or None where it is clear."""
    if not (0 <= x < size and 0 <= y < size):
        return None
    sx, sy = int((x + 0.5) * 16 / size), int((y + 0.5) * 16 / size)
    c = EMBLEM[sy][sx]
    return None if c == "." else EMBLEM_COLOURS[c]


def cloak(outer=BLUE, lining=None, low=False, emblem=True):
    """A long cape: outside blue with folds, gold edge line, an ermine band along the sides and hem, the emblem high on the back."""
    def f(q):
        lt = light(q)
        edge = q.i < 3 or q.i >= q.fw - 3
        gold_line = q.i == 0 or q.i == q.fw - 1
        if q.face == "front":
            if lining:
                return lining(q)
            return at(IVORY, 0.55 + (lt - 0.6) * 0.3)
        if q.face == "back":
            hem_g = q.j >= q.fh - 1 and low
            hem_e = low and q.fh - 6 <= q.j < q.fh - 1
            if gold_line or hem_g:
                return at(GOLD, 0.55 + (0.2 if (q.i + q.j) % 2 else 0))
            if edge or hem_e:
                return ermine(q)
            if emblem and not low:
                e = G.stamp(q.i - (q.fw - 16) // 2, q.j - 6)
                if e:
                    return e
            fold = (q.i // 2) % 4
            return at(outer, 0.52 + (0.1 if fold == 0 else -0.1 if fold == 2 else 0.0) + 0.1 * (1 - q.j / q.fh) + (0.03 if (q.i + q.j) % 2 else 0))
        if q.face == "bottom":
            return ermine(q) if low else at(GOLD, 0.45)
        return at(outer, 0.35 + lt * 0.3)
    return f


def hair_px(q, L, base=0.7):
    """Hair in strands: streaks light and dark that break and restart, bright locks, darker toward the ends, a parting on the crown."""
    fw, fh = getattr(q, "fw", 16), getattr(q, "fh", 16)
    i, j = q.i, q.j
    strand = (0.14, 0.1, 0.0, -0.08, -0.14, -0.02)
    if q.face == "top":
        pc = int(fw * L.get("part", 0.5))
        v = base + 0.1 + strand[(i + j // 6) % 6] * 0.8 + 0.04 * math.sin(i * 1.3 + j * 0.4)
        v += 0.2 if h(i, j // 4, 5) > 0.8 else 0.0
        v -= 0.14 if h(i, j // 3, 8) < 0.18 else 0.0
        if i in (pc - 1, pc) and j > 1:
            v -= 0.3  # the parting
    else:
        v = base + strand[(i + (j // 7) * 2) % 6] * 0.9 - 0.12 * j / max(1, fh)
        v += 0.22 if h(i, j // 5, 3) > 0.82 else 0.0   # a bright lock
        v -= 0.16 if h(i, j // 6, 7) < 0.15 else 0.0   # a dark gap
        if q.face == "bottom":
            v -= 0.25
        else:
            if fh >= 6:
                v += 0.18 * math.exp(-((j - fh * 0.22 - (i % 3 == 1)) / 1.6) ** 2)  # a sheen band, broken by strands
            if fw >= 6 and i in (0, fw - 1):
                v -= 0.14
    if L["grey"] and (i * 3 + (j // 3) * 5) % 10 < L["grey"] * 10:
        return at(L["hair2"], v)
    return at(L["hair"], v)


G.hair_px = hair_px  # the guards' face painter calls it by name


def skin_m(L):
    return lambda q: at(L["skin"], L["tone"] - 0.05 + (0.03 if q.face == "top" else 0.0))


def hair_m(L, base=0.62):
    return lambda q: hair_px(q, L, base)


EXPR = {  # per kind: the face's expression (see face_front)
    "king": dict(mouth="smile", mw=6, lip=(138, 76, 70), faint=True, brow="arch", crow=True),
    "queen": dict(mouth="smile", mw=6, lip=(190, 78, 88), hl=True, brow="arch", blush=0.45, dimple=True),
    "prince": dict(mouth="smile", mw=6, lip=(156, 76, 76), hl=True, brow="arch", blush=0.15),
    "princess": dict(mouth="grin", mw=6, lip=(206, 84, 100), brow="arch", blush=0.9, gap=3, dimple=True),
    "steward": dict(mouth="smile", mw=6, lip=(134, 74, 68), faint=True, brow="level", crow=True),
    "maid": dict(mouth="smile", mw=6, lip=(174, 78, 84), hl=True, brow="level", blush=0.4),
    "footman": dict(mouth="smile", mw=6, lip=(146, 78, 76), faint=True, brow="level"),
    "page": dict(mouth="grin", mw=6, lip=(190, 80, 80), brow="arch", up_l=1, freckles=True, blush=0.35, gap=2),
}
CURK = ["king"]


def face_front(q, L, ex):
    """The front of a bare head, 16 x 16 texels, drawn for a pleasant face: level or arched brows with a clear skin row under them,
    a level upper lid, eyes with a highlight pixel, a nose, and a mouth whose corners are level or lifted (smile, smirk, grin, level)."""
    SK, t = L["skin"], L["tone"]
    i, j = q.i, q.j

    def sk(d=0.0):
        return at(SK, t + d)
    fr = L["fringe"] + (L["ragged"] if i % 3 == 0 else 0) + ((i > 8) + (i > 11) if L.get("sweep") else 0)
    if j < fr or (i in (0, 1, 14, 15) and j < L["sb"]):
        return hair_px(q, L, 0.72 - 0.04 * j)
    child = L.get("child")
    side = 0 if i <= 7 else 1
    k = i - 3 if i <= 7 else 12 - i  # 0 outer corner .. 3 inner corner of an eye or brow
    in_eye = 3 <= i <= 6 or 9 <= i <= 12
    brow_c = lerp(sk(), at(L["hair"], 0.3), 0.72)  # blended into the skin: heavy brows read stern
    # brows: level or arched (the middle higher, never the inner end), one may sit a row higher
    up = ex.get("up_l" if side == 0 else "up_r", 0)
    r = 5 - up
    if in_eye:
        rows = {0: [r], 1: [r], 2: [r], 3: [r]}
        if ex.get("brow") == "arch":
            rows = {0: [r], 1: [r - 1], 2: [r - 1], 3: [r]}
        if ex.get("thick"):
            rows = {kk: v + [v[0] - 1] for kk, v in rows.items()}
        if j in rows[k] and j >= fr:
            return brow_c if (j == rows[k][0] or not ex.get("thick")) else at(L["hair"], 0.4)
    # the upper lid, level; a lash wing for the women
    if in_eye and j == 7:
        return at(L["hair"], 0.2) if L.get("lash") else lerp(sk(), (40, 24, 22), 0.48)
    if L.get("lash") and j == 7 and i in (2, 13):
        return at(L["hair"], 0.2)
    # eyes: white, iris with a highlight, pupil, white; a lower lid; children's eyes are two rows tall
    if in_eye and j == 8:
        if k == 0:
            return (236, 236, 242)
        if k == 1:
            return lerp(L["iris"], (250, 250, 255), 0.75)  # the highlight
        if k == 2:
            return (16, 14, 20)
        return (226, 226, 234)
    if in_eye and j == 9:
        if child:
            return (236, 236, 242) if k == 0 else shade_iris(L["iris"], 0.8) if k == 1 else (16, 14, 20) if k == 2 else (226, 226, 234)
        if k == 1:
            return shade_iris(L["iris"], 0.75)
        if k == 2:
            return (22, 18, 24)
        return sk(0.1)
    # crow's feet, forehead lines
    if ex.get("crow") and ((i == 2 and j in (8, 9)) or (i == 13 and j in (8, 9)) or (i == 1 and j == 9 and False)):
        return sk(-0.28)
    if ex.get("fore") and j == 3 and 4 <= i <= 11 and i % 2 == 0:
        return sk(-0.16)
    # nose
    if j == 9 and i in (7, 8):
        return sk(0.14)
    if j == 10 and i in (6, 9):
        return sk(-0.12)
    if j == 10 and i in (7, 8):
        return sk(-0.28)
    # freckles, blush
    if ex.get("freckles") and j in (9, 10, 11) and (3 <= i <= 6 or 9 <= i <= 12) and h(i, j, 41) > 0.62:
        return lerp(sk(), (150, 84, 54), 0.7)
    bl = ex.get("blush", 0.0)
    if bl and j in (10, 11) and i in (3, 4, 11, 12) and not (j == 11 and i in (3, 12)):
        return lerp(sk(), (216, 104, 104), 0.45 * bl)
    # the mouth: w texels wide, centred, middle on row 12; the corners one row up for a smile
    w, lip = ex.get("mw", 4), ex.get("lip", (150, 70, 70))
    i0 = 8 - w // 2
    i1 = i0 + w - 1
    style = ex.get("mouth", "level")
    dark = lerp(lip, (50, 20, 24), 0.55)
    dimple = lerp(sk(), dark, 0.55 if ex.get("faint") else 0.8)
    inner = i0 < i < i1
    if style == "smile" and j == 12 and inner:
        return lerp(lip, dark, 0.45)
    if style == "smile" and j == 11 and i in (i0, i1):
        return dimple
    if style == "smile" and j == 13 and 6 <= i <= 9:
        return lerp(lip, (255, 232, 228), 0.25) if ex.get("hl") else lerp(sk(), lip, 0.35)
    if style == "smirk":
        if j == 12 and i0 <= i < i1:
            return lip
        if j == 11 and i == i1:
            return dimple
        if j == 10 and i == i1 + 1:
            return sk(-0.14)
        if j == 13 and i in (7, 8):
            return lerp(lip, (255, 232, 228), 0.3)
    if style == "grin":
        gap = ex.get("gap", 3)
        if j == 11 and i in (i0, i1):
            return dimple
        if j == 12 and inner:
            return (60, 22, 26) if i == i0 + gap else (240, 238, 232)
        if j == 12 and i in (i0, i1):
            return dark
        if j == 13 and inner:
            return lerp(lip, (255, 200, 200), 0.25) if i in (7, 8) else lip
    if style == "level":
        if j == 12 and i0 <= i <= i1:
            return lip
        if j == 13 and i in (7, 8):
            return lerp(lip, (255, 232, 228), 0.35)
    if ex.get("dimple") and j == 11 and i in (i0 - 1, i1 + 1):
        return sk(-0.2)
    # the moustache wings and the beard leave the mouth free
    if L["stache"] and ((j == 10 and 5 <= i <= 10 and i not in (7, 8)) or (j == 11 and i in (4, 5, 10, 11))):
        return hair_px(q, L, 0.78 if j == 10 else 0.7)
    if L["beard"] and ((j >= 10 and (i <= 3 or i >= 12)) or j >= 14 or (j in (12, 13) and (i <= 4 or i >= 11)) or (j == 11 and (i <= 3 or i >= 12))):
        return hair_px(q, L, 0.66)
    if L["stubble"] and j >= 11 and (i * 5 + j * 3) % 7 == 0:
        return lerp(sk(), at(L["hair"], 0.4), 0.22)
    return sk(0.12 * (0.5 - j / 16))


def shade_iris(c, f):
    return tuple(max(0, min(255, round(v * f))) for v in c)


def face_m(L):
    """A bare head: the guards' painter for the top, back and sides, face_front for the front (the expression in EXPR), a bald crown."""
    ex = EXPR.get(CURK[0], {})

    def f(q):
        SK, t = L["skin"], L["tone"]
        if L.get("bald"):
            if q.face == "top":
                return at(SK, t + 0.04 + (0.1 if (q.i * 7 + q.j * 3) % 9 == 0 else 0))
            if q.face == "back":
                return hair_px(q, L, 0.5) if 6 <= q.j <= 11 else at(SK, t - 0.2)
        if q.face == "front":
            return face_front(q, L, ex)
        return G.face_px(q, L)
    return f


def lk(**kw):
    return G.lk(**kw)


# ---------------------------------------------------------------------------------------------- skeleton

def dims(T=12, Lg=12, tw=8, td=4, aw=4, lw=4, al=None):
    al = al or T
    return NS(T=T, Lg=Lg, tw=tw, td=td, aw=aw, lw=lw, al=al, y0=24 - Lg - T, hip=24 - Lg, px=tw / 2 + 1, eb=al / 2 - 2, fl=al / 2, lx=lw / 2 - 0.05)


def std(m, D, body, upper, fore, hand, leg, boot, face, boot_h=3.0, boot_grow=0.5):
    """Body at the hips (boxes top-based via bx), head and arms (upper arm + forearm with an elbow) children of the body, legs."""
    T, aw = D.T, D.aw
    m.part("body", None, (0, D.hip, 0))
    m.box("body", body, -D.tw / 2, -T, -D.td / 2, D.tw, T, D.td, key="torso")
    m.part("head", "body", (0, -T, 0))
    m.box("head", face, -4, -8, -4, 8, 8, 8, key="head_face")
    for side, nm in ((RIGHT, "right"), (LEFT, "left")):
        arm, fa, lg = f"{nm}_arm", f"{nm}_forearm", f"{nm}_leg"
        m.part(arm, "body", (side * D.px, 2 - T, 0))
        m.limb(arm, side, (-(aw - 1), -2, -aw / 2, aw, D.al / 2, aw), mat=upper)
        m.part(fa, arm, (0, D.eb, 0))
        m.limb(fa, side, (-(aw - 1) + 0.25, -0.5, -aw / 2 + 0.25, aw - 0.5, D.fl - 1.5, aw - 0.5),
               (-(aw - 1) + 0.5, D.fl - 2, -aw / 2 + 0.5, aw - 1, 2, aw - 1), mat=[fore, hand])
        m.part(lg, None, (side * D.lx, D.hip, 0))
        lw = D.lw
        m.limb(lg, side, (-lw / 2, 0, -lw / 2, lw, D.Lg - boot_h, lw),
               (-lw / 2 - boot_grow / 2, D.Lg - boot_h, -lw / 2 - boot_grow / 2, lw + boot_grow, boot_h, lw + boot_grow), mat=[leg, boot])


def ex(m, part, side, box, mat, tag):
    """An extra box on an arm part (right-side coordinates; the left one mirrors it and shares the texels under `tag`)."""
    x, y, z, w, hh, d = box
    if side < 0:
        m.box(part, mat, x, y, z, w, hh, d, key=tag)
    else:
        m.box(part, mat, -x - w, y, z, w, hh, d, True, key=tag)


def ring(m, part, mat, y, hh, hw, hd, t, key):
    """A band round the head without a top face: four strips."""
    m.box(part, mat, -hw, y, -hd, 2 * hw, hh, t, key=key + "_f")
    m.box(part, mat, -hw, y, hd - t, 2 * hw, hh, t, key=key + "_b")
    m.box(part, mat, -hw, y, -hd + t, t, hh, 2 * hd - 2 * t, key=key + "_l")
    m.box(part, mat, hw - t, y, -hd + t, t, hh, 2 * hd - 2 * t, key=key + "_r")


def bx_of(m, D):
    def bx(mat, x, y, z, w, hh, d, key=None):
        m.box("body", mat, x, y - D.T, z, w, hh, d, key=key)
    return bx


def hand_pivot(D, side):
    """Where the hand's middle is in the forearm's frame."""
    return (side * (D.aw - 2) / 2, D.fl - 1, 0)


def prop_part(m, D, name, side):
    nm = "right" if side == RIGHT else "left"
    m.part(name, f"{nm}_forearm", hand_pivot(D, side))


# ---------------------------------------------------------------------------------------------- the kinds

def head_bits(m, L, base_hair=0.62):
    hm = hair_m(L, base_hair)
    return hm


def build_king(m, D, R):
    T = D.T
    L = lk(tone=0.6, hair=HAIR_GREY, hair2=HAIR_GREY, grey=0.0, fringe=2, ragged=1, sb=8, side=6, back=10, beard="short", stache=True,
           brow="heavy", iris=(76, 120, 150), lines=False)
    robe = fab(BLUE, 0.5, fold=2)
    gcuff = gold(0.5)
    std(m, D, brocade(BLUE, 0.3, 0.62), fab(BLUE, 0.5, fold=3, hem=(GOLD, 0.5), hem_rows=1), brocade(NAVY, 0.5, 0.5, 6), skin_m(L),
        fab(NAVY, 0.4, fold=0, edge=(NAVY, 0.15)), leather(LEATHER, 0.45, top=(GOLD, 0.55)), face_m(L), boot_h=4.0)
    bx = bx_of(m, D)
    # belt and buckle
    bx(leather(LEATHER, 0.5), -4.75, 9, -2.75, 9.5, 1.5, 5.5)
    bx(gold(0.6), -1.5, 8.75, -3.05, 3, 2.5, 0.5, key="buckle")
    bx(gem(SAPPH), -0.5, 9.5, -3.15, 1, 0.75, 0.2, key="buckle_gem")
    # robe panels over the chest, ermine along the opening
    bx(robe, -4.9, 0, -3.0, 3.4, 10, 0.75, key="robe_ur")
    bx(robe, 1.5, 0, -3.0, 3.4, 10, 0.75, key="robe_ul")
    bx(ermine, -1.75, 0, -3.3, 1.35, 10.5, 1.3, key="erm_r")
    bx(ermine, 0.4, 0, -3.3, 1.35, 10.5, 1.3, key="erm_l")
    # the ermine mantle over the shoulders
    bx(ermine, -6.0, -1.25, -3.4, 12, 2.5, 6.8, key="mantle")
    bx(ermine, -5.0, 1.25, -3.2, 10, 1, 6.4, key="mantle2")
    for k, x0 in enumerate((-5.25, -1.25, 2.75)):
        bx(gold(0.6), x0, 1.0, -3.65, 2.5, 0.5, 0.4, key=f"clasp{k}")
    bx(gem(RUBY), -0.5, 0.6, -3.7, 1, 1.2, 0.3, key="mantle_gem")
    # the long cape
    m.part("cape", "body", (0, -T + 0.2, 3.1), (0.04, 0, 0))
    m.box("cape", cloak(BLUE, lining=lambda q: ermine(q, 0.78)), -6, 0, 0, 12, 11, 1, key="cape_top")
    m.part("cape_low", "cape", (0, 11, 0), (0.05, 0, 0))
    m.box("cape_low", cloak(BLUE, lining=lambda q: ermine(q, 0.78), low=True), -6.5, 0, 0, 13, 10, 1)
    # the robe's lower front, one panel over each leg
    for nm, x0 in (("robe_r", -4.9), ("robe_l", 1.5)):
        m.part(nm, "body", (0, 0, 0))
        m.box(nm, fab(BLUE, 0.5, fold=2, hem=(GOLD, 0.55), hem_rows=2), x0, 0, -3.0, 3.4, 9.5, 1, key=f"{nm}.0")
        m.box(nm, ermine, x0 - 0.1 if nm == "robe_r" else x0 - 0.1, 6.6, -3.3, 3.6, 3, 1.4, key=f"{nm}.1")
        m.box(nm, ermine, -1.75 if nm == "robe_r" else 0.4, 0, -3.3, 1.35, 6.6, 1.3, key=f"{nm}.2")
    # arms: gold bands, cuffs, rings
    for side, nm in ((RIGHT, "right"), (LEFT, "left")):
        ex(m, f"{nm}_arm", side, (-(D.aw - 1) - 0.25, 1.25, -D.aw / 2 - 0.25, D.aw + 0.5, 1, D.aw + 0.5), gold(0.5), "x1")
        ex(m, f"{nm}_forearm", side, (-(D.aw - 1) - 0.25, D.fl - 4.0, -D.aw / 2 - 0.25, D.aw + 0.5, 2, D.aw + 0.5), ermine, "k_cuff")
        ex(m, f"{nm}_forearm", side, (-(D.aw - 1) + 0.4, D.fl - 1.5, -D.aw / 2 + 0.4, D.aw - 0.8, 0.5, D.aw - 0.8), gold(0.7), "k_ring")
    # head: grey hair, beard, crown
    hm = hair_m(L, 0.62)
    m.box("head", hm, -4.25, -8.5, -4.25, 8.5, 2.5, 8.5, key="hair_cap")
    m.box("head", hm, -4.25, -8.5, 3.5, 8.5, 8, 1.25, key="hair_back")
    m.box("head", hm, -3.0, -0.5, 3.6, 6, 1.5, 1.0, key="hair_back2")
    m.box("head", hm, -4.6, -7.0, -2.0, 0.75, 5.5, 5.5, key="hair_sr")
    m.box("head", hm, 3.85, -7.0, -2.0, 0.75, 5.5, 5.5, key="hair_sl")
    m.box("head", hair_m(L, 0.72), -3.5, -1.0, -4.85, 7, 3.5, 1, key="beard1")
    m.box("head", hair_m(L, 0.66), -2.5, 2.0, -5.0, 5, 2.5, 1, key="beard2")
    m.box("head", hair_m(L, 0.78), -2.5, -3.0, -4.75, 5, 1, 0.75, key="stache")
    cg = gold(0.6)
    ring(m, "head", cg, -9.5, 2.25, 4.75, 4.75, 1.0, "crown")
    for k, (x0, z0, hh) in enumerate(((-0.5, -4.75, 2.75), (-4.75, -0.5, 2.25), (3.75, -0.5, 2.25), (-0.5, 3.75, 2.25),
                                      (-4.75, -4.75, 2.0), (3.75, -4.75, 2.0), (-4.75, 3.75, 2.0), (3.75, 3.75, 2.0))):
        m.box("head", cg, x0, -9.5 - hh, z0, 1, hh, 1, key=f"fleuron{k}")
        m.box("head", gem(SAPPH if k else RUBY), x0 + 0.25, -9.5 - hh - 0.5, z0 + 0.25, 0.5, 0.5, 0.5, key=f"pearl{k}")
    m.box("head", fab(CRIMSON, 0.5, fold=0), -3.75, -11.5, -3.75, 7.5, 2, 7.5, key="velvet")
    m.box("head", cg, -3.5, -12.5, -0.5, 7, 1, 1, key="arch1")
    m.box("head", cg, -0.5, -12.5, -3.5, 1, 1, 7, key="arch2")
    m.box("head", cg, -1, -14.25, -1, 2, 1.75, 2, key="orb")
    m.box("head", cg, -0.25, -16.5, -0.25, 0.5, 2.25, 0.5, key="cross1")
    m.box("head", cg, -1, -16, -0.25, 2, 0.5, 0.5, key="cross2")
    m.box("head", gem(SAPPH), -0.75, -9.0, -5.0, 1.5, 1.5, 0.4, key="gem_c")
    m.box("head", gem(RUBY), -3.0, -8.75, -5.0, 1, 1, 0.4, key="gem_l")
    m.box("head", gem(RUBY), 2.0, -8.75, -5.0, 1, 1, 0.4, key="gem_r")
    # the sceptre in the right hand: gold shaft, rings, an orb with a cross
    prop_part(m, D, "sceptre", RIGHT)
    m.box("sceptre", cg, -0.5, -9, -0.5, 1, 9 + R.ground["sceptre"], 1, key="sc_shaft")
    for k, y0 in enumerate((-6.5, 2.5, R.ground["sceptre"] - 2)):
        m.box("sceptre", gold(0.75), -1, y0, -1, 2, 0.75, 2, key=f"sc_ring{k}")
    m.box("sceptre", cg, -1.5, -12, -1.5, 3, 3, 3, key="sc_orb")
    m.box("sceptre", gem(SAPPH), -0.75, -11.25, -1.75, 1.5, 1.5, 0.4, key="sc_gem")
    m.box("sceptre", cg, -0.5, -15.5, -0.5, 1, 3.5, 1, key="sc_c1")
    m.box("sceptre", cg, -1.5, -14.5, -0.5, 3, 1, 1, key="sc_c2")


def build_queen(m, D, R):
    T = D.T
    L = lk(tone=0.66, hair=HAIR_CHEST, hair2=HAIR_GREY, grey=0.0, fringe=3, ragged=1, sb=8, side=7, back=11, lash=True, lips=(150, 52, 62),
           iris=(70, 116, 130))

    def bodice(q):
        lt = light(q)
        if q.face == "front":
            i, j = q.i, q.j
            if j < 4 and 2 <= i <= q.fw - 3:
                return at(SKIN, L["tone"] - 0.05)
            if j == 4 and 2 <= i <= q.fw - 3:
                return at(IVORY, 0.85) if i % 2 else at(GOLD, 0.7)
            if 5 <= i <= q.fw - 6 and j >= 5:
                d1, d2 = (i + j) % 5, (i - j) % 5
                if d1 == 0 or d2 == 0:
                    return at(GOLD, 0.6)
                return at(IVORY, 0.7 + (lt - 0.6) * 0.3)
            if i == 4 or i == q.fw - 5:
                return at(GOLD, 0.6)
        return fab(BLUE, 0.5, fold=0)(q)
    std(m, D, bodice, fab(BLUE, 0.5, fold=3), fab(BLUE, 0.52, fold=3), skin_m(L), fab(IVORY, 0.6), leather(LEATHER, 0.45), face_m(L), boot_h=2.0)
    bx = bx_of(m, D)
    bx(gold(0.6), -3.75, 9.5, -2.2, 7.5, 1.2, 4.4, key="girdle")
    bx(gem(SAPPH), -0.75, 9.6, -2.45, 1.5, 1, 0.3, key="girdle_gem")
    # necklace: gold and pearls, a sapphire pendant
    def chain(q):
        return at(IVORY, 0.95) if q.i % 2 else at(GOLD, 0.75)
    bx(chain, -2.75, 1.25, -2.4, 5.5, 0.5, 0.45, key="neck1")
    bx(chain, -1.5, 1.75, -2.4, 3, 0.5, 0.45, key="neck2")
    bx(gem(SAPPH), -0.5, 2.25, -2.45, 1, 1.25, 0.4, key="pendant")
    # a stacked, swaying skirt: blue overskirt open over a brocade underskirt
    def skirt(tier):
        def f(q):
            lt = light(q)
            if q.face in ("top", "bottom"):
                return at(BLUE, 0.35 + lt * 0.3)
            hem_rows = 3
            if q.j >= q.fh - 1:
                return at(GOLD, 0.6 + (lt - 0.6) * 0.5)
            if q.j >= q.fh - 2 and tier == 2:
                return at(IVORY, 0.85)
            if q.j >= q.fh - 3 and tier == 2:
                return at(GOLD, 0.5)
            if q.j == 0 and tier > 0:
                return at(GOLD, 0.6)
            if q.face == "front":
                cx, half = q.fw / 2.0, 4 + tier * 2
                dx = abs(q.i + 0.5 - cx)
                if dx < half - 1:
                    d1, d2 = (q.i + q.j) % 5, (q.i - q.j) % 5
                    if d1 == 0 or d2 == 0:
                        return at(GOLD, 0.55)
                    return at(IVORY, 0.68 + (lt - 0.6) * 0.3)
                if dx < half:
                    return at(GOLD, 0.65)
            fold = (q.i // 2) % 4
            return at(BLUE, 0.5 + (lt - 0.6) * 0.5 + (0.08 if fold == 0 else -0.1 if fold == 2 else 0.0) + (0.03 if (q.i + q.j) % 2 else 0))
        return f
    m.part("skirt", "body", (0, 0, 0))
    m.box("skirt", skirt(0), -4.5, 0, -2.75, 9, 3.5, 5.5, key="sk0")
    m.part("skirt_mid", "skirt", (0, 3.5, 0))
    m.box("skirt_mid", skirt(1), -5.75, 0, -3.75, 11.5, 4, 7.5, key="sk1")
    m.part("skirt_low", "skirt_mid", (0, 4, 0))
    m.box("skirt_low", skirt(2), -7, 0, -4.5, 14, 3.0, 9, key="sk2")
    for side, nm in ((RIGHT, "right"), (LEFT, "left")):
        ex(m, f"{nm}_forearm", side, (-(D.aw - 1) - 0.4, D.fl - 4.0, -D.aw / 2 - 0.4, D.aw + 0.8, 2.5, D.aw + 0.8), fab(BLUE, 0.52, hem=(IVORY, 0.8), hem_rows=1, fold=2), "x2")
        ex(m, f"{nm}_forearm", side, (-(D.aw - 1) - 0.45, D.fl - 4.5, -D.aw / 2 - 0.45, D.aw + 0.9, 0.5, D.aw + 0.9), gold(0.6), "x3")
        ex(m, f"{nm}_arm", side, (-(D.aw - 1) - 0.25, 1.0, -D.aw / 2 - 0.25, D.aw + 0.5, 1, D.aw + 0.5), gold(0.55), "x4")
    # hair and the diadem
    hm = hair_m(L, 0.62)
    m.box("head", hm, -4.25, -8.5, -4.25, 8.5, 2.5, 8.5, key="hair_cap")
    m.box("head", hm, -4.5, -8.5, 3.5, 9, 9, 1.25, key="hair_back")
    m.box("head", hm, -3.25, 0.5, 3.6, 6.5, 1.5, 1.1, key="hair_back2")
    for k, x0 in enumerate((-4.7, 3.5)):
        m.box("head", hm, x0, -1.5, -3.0, 1.2, 4.0, 1.6, key=f"lock_f{k}")
    m.box("head", hm, -4.6, -7.5, -2.5, 0.75, 6, 6.5, key="hair_sr")
    m.box("head", hm, 3.85, -7.5, -2.5, 0.75, 6, 6.5, key="hair_sl")
    m.part("braid", "head", (0, -1.5, 4.6), (-0.18, 0, 0))
    m.box("braid", hm, -1.75, 0, -0.9, 3.5, 4.5, 1.8, key="br1")
    m.part("braid_low", "braid", (0, 4.5, 0), (0.0, 0, 0))
    m.box("braid_low", hm, -1.5, 0, -0.8, 3, 4.5, 1.6, key="br2")
    m.part("braid_end", "braid_low", (0, 4.5, 0), (0.0, 0, 0))
    m.box("braid_end", hm, -1.25, 0, -0.7, 2.5, 3.5, 1.4, key="br3")
    m.box("braid_end", gold(0.65), -1.5, 3.5, -0.95, 3, 0.5, 1.9, key="br_tie")
    m.box("braid_end", gold(0.6), -0.5, 4.0, -0.5, 1, 1.5, 1, key="br_tassel")
    m.box("braid", gem(SAPPH), -0.75, 0.0, -1.25, 1.5, 1.0, 0.5, key="br_gem")
    cg = gold(0.62)
    ring(m, "head", cg, -8.9, 1.5, 4.6, 4.6, 1.0, "diadem")
    for k, (x0, hh) in enumerate(((-0.75, 4.0), (-3.5, 3.0), (2.0, 3.0), (-5.0, 2.0), (4.0, 2.0))):
        w = 1.5 if k == 0 else 1.25
        m.box("head", cg, x0 if k < 3 else x0 + (0 if k == 3 else 0), -8.9 - hh, -4.6, w if k < 3 else 1, hh, 1, key=f"point{k}")
        m.box("head", gem(IVORY), x0 + (0.25 if k < 3 else 0), -8.9 - hh - 0.5, -4.35, 0.5, 0.5, 0.5, key=f"pearl{k}")
    m.box("head", gem(SAPPH), -0.5, -10.3, -4.85, 1, 1.75, 0.4, key="dgem")
    m.box("head", cg, -4.6, -8.9, -4.6, 1, 2.5, 1, key="side_l")
    m.box("head", cg, 3.6, -8.9, -4.6, 1, 2.5, 1, key="side_r")
    m.box("head", gem(SAPPH), -3.0, -8.6, -4.85, 1, 1, 0.4, key="dgem_l")
    m.box("head", gem(SAPPH), 2.0, -8.6, -4.85, 1, 1, 0.4, key="dgem_r")


def build_prince(m, D, R):
    T = D.T
    L = lk(tone=0.64, hair=HAIR_LIGHT, hair2=HAIR_LIGHT, grey=0.0, fringe=3, ragged=0, sb=8, side=6, back=10, iris=(66, 112, 186), part=0.3, sweep=True)
    gh, steelm = gold(0.6), steel()

    def doublet(q):
        lt = light(q)
        if q.face == "front":
            i, j = q.i, q.j
            e = G.stamp(i, j - 3)
            if e:
                return e
            if j >= q.fh - 2:
                return at(GOLD, 0.6)
            if i in (0, q.fw - 1):
                return at(GOLD, 0.45)
        return fab(BLUE, 0.5, fold=0)(q)
    std(m, D, doublet, fab(BLUE, 0.5, fold=3, hem=(GOLD, 0.5), hem_rows=1), fab(BLUE, 0.52, fold=3, hem=(GOLD, 0.6), hem_rows=3),
        skin_m(L), fab(NAVY, 0.45, fold=0, edge=(NAVY, 0.15)), leather(LEATHER, 0.55, top=(GOLD, 0.6)), face_m(L), boot_h=6.0)
    bx = bx_of(m, D)
    bx(leather(LEATHER, 0.45), -4.25, 9, -2.25, 8.5, 1.25, 4.5, key="belt")
    bx(gh, -1.25, 8.9, -2.55, 2.5, 1.45, 0.4, key="buckle")
    bx(fab(BLUE, 0.5, hem=(GOLD, 0.6), hem_rows=2), -4.25, 10.25, -2.25, 8.5, 2.25, 4.5, key="peplum")
    # gorget, gold high collar, steel pauldron on the right shoulder
    bx(steelm, -3.25, -1.25, -2.75, 6.5, 1.75, 5.5, key="gorget")
    bx(fab(BLUE, 0.5, hem=(GOLD, 0.6), hem_rows=1), -3.0, -1.5, -2.5, 6, 0.75, 5, key="collar")
    ex(m, "right_arm", RIGHT, (-(D.aw - 1) - 0.75, -2.75, -D.aw / 2 - 0.75, D.aw + 1.5, 3.25, D.aw + 1.5), steelm, "x5")
    ex(m, "right_arm", RIGHT, (-(D.aw - 1) - 0.5, 0.5, -D.aw / 2 - 0.5, D.aw + 1, 0.5, D.aw + 1), gh, "x6")
    ex(m, "right_forearm", RIGHT, (-(D.aw - 1) - 0.25, D.fl - 4.0, -D.aw / 2 - 0.25, D.aw + 0.5, 2, D.aw + 0.5), steelm, "x7")
    ex(m, "left_forearm", LEFT, (-(D.aw - 1) - 0.25, D.fl - 4.0, -D.aw / 2 - 0.25, D.aw + 0.5, 2, D.aw + 0.5), gold(0.55), "x8")
    # the short cape from the left shoulder, a mantle over it
    bx(fab(BLUE, 0.5, hem=(GOLD, 0.55), hem_rows=1), 0.25, -1.5, -2.9, 5.75, 2.25, 5.8, key="mantle")
    bx(gh, 3.6, -0.75, -3.1, 1, 1.25, 0.4, key="brooch")
    m.part("cape", "body", (0.5, -T + 0.2, 2.6), (0.08, 0, 0))
    m.box("cape", cloak(BLUE, lining=lambda q: at(GOLD, 0.5 + (light(q) - 0.6) * 0.4), emblem=False), 0, 0, 0, 7, 12, 1, key="cape_top")
    # the arming sword at the left hip: scabbard, gold locket and chape, hilt up and forward
    m.part("sword", "body", (4.9, -1.5, 0.3), (0.9, 0, 0))
    m.box("sword", leather(LEATHER, 0.35), -0.75, 0, -0.75, 1.5, 11, 1.5, key="scab")
    m.box("sword", gh, -1, 0, -1, 2, 1.5, 2, key="locket")
    m.box("sword", gh, -1, 10, -1, 2, 1.5, 2, key="chape")
    m.box("sword", leather(LEATHER, 0.5), -0.5, -3.5, -0.5, 1, 3.5, 1, key="grip")
    m.box("sword", gh, -3, -4.5, -0.5, 6, 1, 1, key="xguard")
    m.box("sword", gh, -1, -5.75, -1, 2, 1.25, 2, key="pommel")
    m.box("sword", gem(SAPPH), -0.5, -5.5, -1.15, 1, 0.75, 0.3, key="pommel_gem")
    # hair: swept back, a lock over the brow, a tied tail; a circlet with a sapphire
    hm = hair_m(L, 0.66)
    m.box("head", hm, -4.25, -8.5, -4.25, 8.5, 2.5, 8.5, key="hair_cap")
    m.box("head", hm, -4.4, -9.0, -3.5, 8.8, 1.0, 7.75, key="hair_vol")
    m.box("head", hm, -3.25, -9.5, -3.9, 6.0, 0.6, 6.5, key="sweep")
    m.box("head", hm, -4.5, -8.5, 3.25, 9, 6, 1.5, key="hair_back")
    m.box("head", hm, -3.5, -2.5, 3.4, 7, 1.0, 1.25, key="hair_back2")
    m.box("head", hm, -4.4, -8.6, -4.45, 8.8, 1.2, 0.35, key="lock")
    m.box("head", hm, -4.6, -6.5, -2.5, 0.6, 4.5, 2.5, key="burn_r")
    m.box("head", hm, 4.0, -6.5, -2.5, 0.6, 4.5, 2.5, key="burn_l")
    m.part("tail", "head", (0, -6.5, 4.4), (0.35, 0, 0))
    m.box("tail", hm, -1.25, 0, -0.75, 2.5, 6, 1.5, key="tail1")
    m.box("tail", fab(BLUE, 0.55, fold=0), -1.5, -0.25, -1.0, 3, 1, 2, key="tail_tie")
    ring(m, "head", gh, -7.6, 1.0, 4.6, 4.6, 1.0, "circlet")
    for k, x0 in enumerate((-2.25, -0.5, 1.25)):
        m.box("head", gh, x0, -8.9 if k != 1 else -9.4, -4.6, 1.0, 1.4 if k != 1 else 1.9, 1, key=f"cpoint{k}")
    m.box("head", gem(SAPPH), -0.5, -7.75, -4.85, 1, 1, 0.4, key="cgem")


def build_princess(m, D, R):
    T = D.T
    L = lk(tone=0.72, hair=HAIR_LIGHT, hair2=HAIR_LIGHT, grey=0.0, fringe=3, ragged=1, sb=7, side=6, back=11, lash=True, lips=(190, 90, 100),
           iris=(70, 124, 190), child=True)
    dress = fab(PALE, 0.62, fold=2)

    def bodice(q):
        if q.face == "front":
            if q.j == 0 and 2 <= q.i <= q.fw - 3:
                return at(IVORY, 0.9)
            if q.i == q.fw // 2 - 1 or q.i == q.fw // 2:
                if q.j % 3 == 2:
                    return at(GOLD, 0.8)
        return dress(q)
    std(m, D, bodice, fab(PALE, 0.65, fold=0, hem=(GOLD, 0.6), hem_rows=1), fab(PALE, 0.62, fold=0, hem=(IVORY, 0.9), hem_rows=2), skin_m(L),
        fab(IVORY, 0.7, fold=0), leather(LEATHER, 0.55), face_m(L), boot_h=1.5, boot_grow=0.4)
    bx = bx_of(m, D)
    bx(gold(0.62), -3.25, 5, -1.95, 6.5, 1.5, 3.9, key="sash")
    # bow behind
    bx(gold(0.7), -3.0, 4.75, 1.8, 2.5, 2, 1, key="bow_l")
    bx(gold(0.7), 0.5, 4.75, 1.8, 2.5, 2, 1, key="bow_r")
    bx(gold(0.55), -0.5, 5.25, 1.8, 1, 1, 1.2, key="bow_k")
    bx(gold(0.65), -1.5, 6.25, 1.9, 1, 3.5, 0.6, key="bow_t1")
    bx(gold(0.65), 0.5, 6.25, 1.9, 1, 3.0, 0.6, key="bow_t2")
    # puffed sleeves
    for side, nm in ((RIGHT, "right"), (LEFT, "left")):
        ex(m, f"{nm}_arm", side, (-(D.aw - 1) - 0.5, -2.25, -D.aw / 2 - 0.5, D.aw + 1, 3.25, D.aw + 1), fab(PALE, 0.7, fold=2, hem=(GOLD, 0.6), hem_rows=1), "x9")
    # the skirt in three tiers
    def sk(tier):
        def f(q):
            lt = light(q)
            if q.face in ("top", "bottom"):
                return at(PALE, 0.5 + lt * 0.3)
            if q.j >= q.fh - 1:
                return at(IVORY, 0.92) if (q.i % 2) else at(IVORY, 0.7)
            if q.j >= q.fh - 2 and tier == 2:
                return at(GOLD, 0.62)
            if q.j == 0 and tier > 0:
                return at(GOLD, 0.55)
            fold = (q.i // 2) % 3
            v = 0.62 + (lt - 0.6) * 0.5 + (0.07 if fold == 0 else -0.08 if fold == 2 else 0.0)
            if q.face == "front" and tier == 2 and q.j in (1, 2) and q.i % 4 == 2:
                return at(GOLD, 0.7)  # stitched dots above the hem
            return at(PALE, v + (0.03 if (q.i + q.j) % 2 else 0))
        return f
    m.part("skirt", "body", (0, 0, 0))
    m.box("skirt", sk(0), -3.75, 0, -2.75, 7.5, 2, 5.5, key="sk0")
    m.part("skirt_mid", "skirt", (0, 2, 0))
    m.box("skirt_mid", sk(1), -4.75, 0, -3.5, 9.5, 2, 7, key="sk1")
    m.part("skirt_low", "skirt_mid", (0, 2, 0))
    m.box("skirt_low", sk(2), -5.5, 0, -4.25, 11, 2, 8.5, key="sk2")
    # hair, a long braid with ribbons, the tiara
    hm = hair_m(L, 0.64)
    m.box("head", hm, -4.25, -8.5, -4.25, 8.5, 2.5, 8.5, key="hair_cap")
    m.box("head", hm, -4.5, -8.5, 3.4, 9, 11, 1.4, key="hair_back")
    m.box("head", hm, -4.6, -7.0, -2.5, 0.7, 5, 6.5, key="hair_sr")
    m.box("head", hm, 3.9, -7.0, -2.5, 0.7, 5, 6.5, key="hair_sl")
    for sgn, nm_ in ((-1, "r"), (1, "l")):  # ringlets beside the cheeks
        for kk in range(3):
            cx = sgn * (4.7 + 0.4 * (kk % 2))
            m.box("head", hm, cx - 0.8, -4.2 + kk * 1.8, -2.4, 1.6, 1.8, 1.6, key=f"curl_{nm_}{kk}")
    m.part("braid", "head", (0, -1.5, 4.5), (-0.12, 0, 0))
    m.box("braid", hm, -1.75, 0, -0.9, 3.5, 4, 1.8, key="br1")
    m.box("braid", fab(BLUE, 0.6, fold=0), -2.0, -0.25, -1.1, 4, 1, 2.2, key="br_rib")
    m.part("braid_low", "braid", (0, 4, 0))
    m.box("braid_low", hm, -1.5, 0, -0.8, 3, 4, 1.6, key="br2")
    m.part("braid_end", "braid_low", (0, 4, 0))
    m.box("braid_end", hm, -1.25, 0, -0.7, 2.5, 3, 1.4, key="br3")
    m.box("braid_end", fab(BLUE, 0.6, fold=0), -2.0, 2.5, -1.0, 4, 1, 2, key="br_bow")
    m.box("braid_end", fab(BLUE, 0.5, fold=0), -0.75, 3.25, -0.5, 1.5, 2, 1, key="br_tails")
    cg = gold(0.65)
    m.box("head", cg, -3.0, -9.4, -4.4, 6, 1.0, 1.0, key="tiara")
    for k, (x0, hh) in enumerate(((-0.5, 2.0), (-2.25, 1.25), (1.25, 1.25))):
        m.box("head", cg, x0, -9.4 - hh, -4.4, 1, hh, 1, key=f"tpoint{k}")
    m.box("head", gem(SAPPH), -0.5, -9.3, -4.6, 1, 1, 0.3, key="tgem")
    # the doll in the right hand
    prop_part(m, D, "doll", RIGHT)
    doll_dress = fab(CRIMSON, 0.55, fold=0, hem=(IVORY, 0.8), hem_rows=1)
    m.box("doll", doll_dress, -1.25, -2.0, -0.75, 2.5, 3.5, 1.5, key="d_body")
    m.box("doll", skin_m(L), -1.25, -4.5, -1.25, 2.5, 2.5, 2.5, key="d_head")
    m.box("doll", fab(HAIR_BROWN, 0.55, fold=0), -1.5, -5.0, -1.5, 3, 1.25, 3, key="d_hair")
    m.box("doll", doll_dress, -2.5, -1.75, -0.5, 1.25, 2.5, 1, key="d_arm_r")
    m.box("doll", doll_dress, 1.25, -1.75, -0.5, 1.25, 2.5, 1, key="d_arm_l")
    m.box("doll", fab(IVORY, 0.7, fold=0), -1.0, 1.5, -0.5, 0.9, 2.5, 1, key="d_leg_r")
    m.box("doll", fab(IVORY, 0.7, fold=0), 0.1, 1.5, -0.5, 0.9, 2.5, 1, key="d_leg_l")


def build_steward(m, D, R):
    T = D.T
    L = lk(tone=0.62, hair=HAIR_GREY, hair2=HAIR_GREY, grey=0.0, fringe=0, ragged=0, sb=0, side=0, back=0, bald=True, brow="heavy", stache=True,
           lines=True, iris=(90, 100, 110))
    coat = fab(NAVY, 0.5, fold=0)

    def front(q):
        if q.face == "front":
            i, j = q.i, q.j
            w = 3 - j // 8
            lapel = BLUE
            if 7 - w <= i <= 8 + w and j >= 2:
                if j % 6 == 5 and i % 2 == 0:
                    return at(IVORY, 0.55)
                return at(WHITE, 0.82 + (0.06 if (i + j) % 2 else 0))
            if 7 - w - 3 <= i < 7 - w or 9 + w <= i <= 8 + w + 3:
                return at(lapel, 0.5 + 0.1 * (i % 2))
            if i in (3, 12) and j % 5 == 2 and j > 3:
                return at(GOLD, 0.75)
        return coat(q)
    hose = fab(NAVY, 0.45, fold=0, edge=(NAVY, 0.15))
    std(m, D, front, fab(NAVY, 0.5, fold=3), fab(NAVY, 0.5, fold=3), fab(WHITE, 0.8, fold=0), hose,
        leather(CLOTH, 0.4, top=(GOLD, 0.6)), face_m(L), boot_h=2.5)
    bx = bx_of(m, D)
    bx(leather(CLOTH, 0.5), -4.25, 9.5, -2.25, 8.5, 1, 4.5, key="belt")
    bx(gold(0.6), -1, 9.3, -2.5, 2, 1.4, 0.4, key="buckle")
    bx(fab(WHITE, 0.82, fold=0), -2.75, -1.25, -2.25, 5.5, 1.75, 4.5, key="collar")
    bx(fab(WHITE, 0.85, hem=(WHITE, 0.6), hem_rows=1), -1.5, -0.25, -2.65, 3, 4, 0.75, key="jabot")
    # the chain of office: across the shoulders and down to a medallion
    def chain(q):
        return at(GOLD, 0.8) if (q.i + q.j) % 2 == 0 else at(GOLD, 0.45)
    for k in range(5):
        bx(chain, -3.75 + 0.75 * k, 0.75 + 0.9 * k, -2.5, 1, 1, 0.5, key=f"chain_r{k}")
        bx(chain, 2.75 - 0.75 * k, 0.75 + 0.9 * k, -2.5, 1, 1, 0.5, key=f"chain_l{k}")
    bx(chain, -3.9, -0.5, -2.45, 1.4, 1, 4.9, key="chain_sh_r")
    bx(chain, 2.5, -0.5, -2.45, 1.4, 1, 4.9, key="chain_sh_l")
    bx(gold(0.7), -1.25, 5.0, -2.6, 2.5, 2.5, 0.5, key="medal")
    bx(gem(SAPPH), -0.5, 5.75, -2.8, 1, 1, 0.3, key="medal_gem")
    # coat tails behind
    m.part("tails", "body", (0, 0, 0))
    m.box("tails", fab(NAVY, 0.48, fold=0, hem=(BLUE, 0.4), hem_rows=1), -3.9, -0.5, 1.6, 3.6, 8, 1.2, key="tail_r")
    m.box("tails", fab(NAVY, 0.48, fold=0, hem=(BLUE, 0.4), hem_rows=1), 0.3, -0.5, 1.6, 3.6, 8, 1.2, key="tail_l")
    # the keys at the left hip
    m.part("keys", "body", (3.9, -1.5, -0.8))
    for k, y0 in enumerate((0, 1.5)):
        m.box("keys", gold(0.65), -0.75, y0, -1, 1.5, 0.5, 2, key=f"ring{k}")
    m.box("keys", gold(0.6), -0.75, 0, -1, 0.5, 2, 2, key="ring_s1")
    m.box("keys", gold(0.6), 0.25, 0, -1, 0.5, 2, 2, key="ring_s2")
    for k, z0 in enumerate((-1.0, -0.25, 0.5)):
        m.box("keys", metal(PEWTER, 0.55), -0.4, 2, z0, 0.8, 5 - k * 0.5, 0.5, key=f"key{k}")
        m.box("keys", metal(PEWTER, 0.55), 0.4, 5.5 - k * 0.5, z0, 1, 1, 0.5, key=f"keyt{k}")
    # cuffs
    for side, nm in ((RIGHT, "right"), (LEFT, "left")):
        ex(m, f"{nm}_forearm", side, (-(D.aw - 1) - 0.25, D.fl - 3.5, -D.aw / 2 - 0.25, D.aw + 0.5, 1.5, D.aw + 0.5), fab(WHITE, 0.82, fold=0), "x10")
    # a bald head with side tufts and a fringe at the nape
    hm = hair_m(L, 0.66)
    m.box("head", hm, -4.6, -6.5, -1.0, 1.0, 3.0, 4.0, key="tuft_r")
    m.box("head", hm, 3.6, -6.5, -1.0, 1.0, 3.0, 4.0, key="tuft_l")
    m.box("head", hm, -4.9, -5.0, 0.0, 0.5, 2.0, 2.5, key="tuft2_r")
    m.box("head", hm, 4.4, -5.0, 0.0, 0.5, 2.0, 2.5, key="tuft2_l")
    m.box("head", hm, -4.25, -4.5, 3.75, 8.5, 3, 0.75, key="nape")
    m.box("head", hair_m(L, 0.52), -1.5, -3.25, -4.6, 3, 0.5, 0.6, key="stache_b")
    # the staff of office and a ledger
    prop_part(m, D, "staff", RIGHT)
    m.box("staff", wood(CLOTH, "y"), -0.6, -9, -0.6, 1.2, 9 + R.ground["staff"], 1.2, key="st_shaft")
    m.box("staff", gold(0.65), -0.8, R.ground["staff"] - 1.5, -0.8, 1.6, 1.5, 1.6, key="st_ferrule")
    m.box("staff", gold(0.65), -1.2, -11, -1.2, 2.4, 2, 2.4, key="st_cup")
    m.box("staff", metal(BLADE, 0.7), -1.5, -14, -1.5, 3, 3, 3, key="st_knob")
    m.box("staff", gem(SAPPH), -0.5, -12.9, -1.7, 1, 1, 0.3, key="st_gem")
    m.box("staff", gold(0.6), -1.0, -6.5, -1.0, 2, 0.75, 2, key="st_ring")
    prop_part(m, D, "ledger", LEFT)
    m.box("ledger", leather(LEATHER, 0.4), -2.5, -3.5, -0.5, 5, 7, 1.5, key="led_cover")
    m.box("ledger", fab(IVORY, 0.8, fold=0), -2.25, -3.25, -0.4, 4.5, 6.5, 1.3, key="led_pages")
    m.box("ledger", gold(0.55), -2.5, -3.5, -0.6, 0.6, 7, 1.7, key="led_spine")


def build_maid(m, D, R):
    T = D.T
    L = lk(tone=0.64, hair=HAIR_BROWN, hair2=HAIR_BROWN, grey=0.0, fringe=3, ragged=1, sb=8, side=7, back=11, lash=True, lips=(160, 80, 80),
           iris=(100, 76, 44))
    dress = fab(GREYBLUE, 0.55, fold=2)

    def bodice(q):
        if q.face == "front" and q.j < 3 and 2 <= q.i <= q.fw - 3:
            return at(WHITE, 0.8)  # a white collar
        return dress(q)
    std(m, D, bodice, fab(GREYBLUE, 0.55, fold=3), fab(GREYBLUE, 0.55, fold=3), skin_m(L), fab(CLOTH, 0.4, fold=0), leather(LEATHER, 0.4), face_m(L), boot_h=2.0)
    bx = bx_of(m, D)

    def apron(q):
        lt = light(q)
        if q.face == "front":
            if q.j >= q.fh - 2:
                return at(WHITE, 0.95) if q.i % 2 else at(WHITE, 0.7)
            if q.i == 0 or q.i == q.fw - 1:
                return at(WHITE, 0.65)
            if q.i in (3, 4, 5, q.fw - 6, q.fw - 5, q.fw - 4) and q.j in (4, 5, 6, 7, 8, 9) and q.fh > 14:
                edge = q.j in (4, 9) or q.i in (3, q.fw - 4)
                return at(WHITE, 0.62 if edge else 0.86)  # a pocket
        return at(WHITE, 0.8 + (lt - 0.6) * 0.3 + (0.03 if (q.i + q.j) % 2 else 0))
    bx(apron, -2.75, 2.0, -2.35, 5.5, 8, 0.45, key="bib")
    for side, x0 in ((RIGHT, -2.5), (LEFT, 1.5)):
        bx(fab(WHITE, 0.8, fold=0), x0, -0.4, -2.35, 1, 0.5, 4.7, key=f"strap{side}")
    bx(fab(WHITE, 0.75, fold=0), -3.25, 9.0, -2.1, 6.5, 1.3, 4.2, key="waist")
    bx(fab(WHITE, 0.82, fold=0), -0.5, 9.0, 2.0, 1, 1.1, 0.7, key="knot")
    bx(fab(WHITE, 0.82, fold=0), -2.75, 8.7, 2.0, 2.25, 1.6, 0.6, key="loop_l")
    bx(fab(WHITE, 0.82, fold=0), 0.5, 8.7, 2.0, 2.25, 1.6, 0.6, key="loop_r")
    bx(fab(WHITE, 0.78, fold=0), -1.75, 9.9, 2.0, 1, 3.2, 0.5, key="tail_l")
    bx(fab(WHITE, 0.78, fold=0), 0.75, 9.9, 2.0, 1, 2.7, 0.5, key="tail_r")
    # the skirt: two tiers with the apron on the front
    def sk(tier):
        def f(q):
            lt = light(q)
            if q.face in ("top", "bottom"):
                return at(GREYBLUE, 0.4 + lt * 0.3)
            if q.j >= q.fh - 1:
                return at(WHITE, 0.7) if tier == 1 else at(GREYBLUE, 0.3)
            fold = (q.i // 2) % 3
            return at(GREYBLUE, 0.55 + (lt - 0.6) * 0.5 + (0.07 if fold == 0 else -0.09 if fold == 2 else 0.0) + (0.03 if (q.i + q.j) % 2 else 0))
        return f
    m.part("skirt", "body", (0, 0, 0))
    m.box("skirt", sk(0), -4, 0, -2.75, 8, 4, 5.5, key="sk0")
    m.box("skirt", apron, -2.75, 0, -3.15, 5.5, 4, 0.4, key="ap0")
    m.part("skirt_low", "skirt", (0, 4, 0))
    m.box("skirt_low", sk(1), -4.75, 0, -3.5, 9.5, 5.5, 7, key="sk1")
    m.box("skirt_low", apron, -3.0, 0, -3.9, 6, 5.5, 0.4, key="ap1")
    for side, nm in ((RIGHT, "right"), (LEFT, "left")):
        ex(m, f"{nm}_forearm", side, (-(D.aw - 1) - 0.25, D.fl - 3.5, -D.aw / 2 - 0.25, D.aw + 0.5, 1.5, D.aw + 0.5), fab(WHITE, 0.82, fold=0), "x11")
    # the cap with a ribbon, hair in a bun at the back
    hm = hair_m(L, 0.6)
    cap = fab(WHITE, 0.82, fold=0)
    m.box("head", hm, -4.25, -8.5, -4.25, 8.5, 2.5, 8.5, key="hair_cap")
    m.box("head", hm, -4.5, -8.0, 3.0, 9, 8, 1.5, key="hair_back")
    m.box("head", cap, -4.6, -9.2, -4.6, 9.2, 2.2, 6.5, key="cap")
    m.box("head", fab(WHITE, 0.9, fold=0, hem=(WHITE, 0.7), hem_rows=1), -4.7, -7.8, -4.9, 9.4, 1.2, 0.5, key="cap_frill")
    m.box("head", fab(BLUE, 0.55, fold=0), -4.7, -7.6, -4.7, 9.4, 0.7, 6.8, key="cap_band")
    m.box("head", hair_m(L, 0.7), -2.25, -9.75, 1.5, 4.5, 3.5, 3.5, key="bun")
    m.box("head", fab(BLUE, 0.6, fold=0), 3.9, -8.4, -3.4, 1.0, 1.4, 2.0, key="bow_a")
    m.box("head", fab(BLUE, 0.6, fold=0), 3.9, -8.4, -1.6, 1.0, 1.4, 2.0, key="bow_b")
    m.box("head", fab(BLUE, 0.45, fold=0), 3.9, -8.0, -1.9, 1.0, 0.7, 0.6, key="bow_k")
    # the basket on the left, a broom
    prop_part(m, D, "basket", LEFT)
    wk = fab(WICKER, 0.55, fold=0)
    m.box("basket", wk, -3.25, 2.5, -2.5, 6.5, 5, 5, key="bk_body")
    m.box("basket", fab(WICKER, 0.8, fold=0), -3.5, 2.25, -2.75, 7, 1, 5.5, key="bk_rim")
    m.box("basket", fab(WHITE, 0.82, fold=1), -2.75, 1.0, -2.0, 5.5, 1.5, 4, key="bk_cloth")
    m.box("basket", fab(IVORY, 0.7, fold=0), -1.5, 0.0, -1.0, 3, 1.2, 2, key="bk_loaf")
    m.box("basket", wk, -3.0, -2.0, -0.5, 0.75, 4.5, 1, key="bk_h1")
    m.box("basket", wk, 2.25, -2.0, -0.5, 0.75, 4.5, 1, key="bk_h2")
    m.box("basket", wk, -3.0, -2.5, -0.5, 6, 0.75, 1, key="bk_h3")
    prop_part(m, D, "broom", RIGHT)
    m.box("broom", wood(WOOD), -0.6, -7, -0.6, 1.2, 7 + R.ground["broom"] - 5, 1.2, key="br_shaft")
    sb = R.ground["broom"] - 5
    m.box("broom", fab(STRAW, 0.6, fold=1), -2.5, sb, -1.5, 5, 6, 3, key="br_head")
    m.box("broom", fab(STRAW, 0.45, fold=1), -3.0, sb + 5, -1.75, 6, 2.5, 3.5, key="br_tips")
    m.box("broom", leather(LEATHER, 0.5), -2.75, sb - 0.5, -1.75, 5.5, 1.2, 3.5, key="br_bind")


def build_footman(m, D, R):
    T = D.T
    L = lk(tone=0.64, hair=G.HAIR_BROWN, hair2=HAIR_WIG, grey=0.0, fringe=2, ragged=1, sb=7, side=6, back=10, iris=(80, 110, 140))
    L["hair"] = HAIR_WIG

    def coat_front(q):
        if q.face == "front":
            i, j = q.i, q.j
            w = 2 - j // 12
            if 8 - w - 1 <= i <= 7 + w + 1 and j >= 2:
                return at(IVORY, 0.8 + (0.05 if (i + j) % 2 else 0))
            if (1 <= i <= 5 or 10 <= i <= 14) and j % 4 == 3 and 3 <= j < 18:
                return at(GOLD, 0.7) if (i in (1, 14, 5, 10) or j % 8 == 3) else at(GOLD, 0.5)
            if i in (6, 9) and j % 4 == 3 and 3 <= j < 18:
                return at(GOLD, 0.85)
            if i == 0 or i == q.fw - 1:
                return at(GOLD, 0.45)
        return fab(BLUE, 0.5, fold=0)(q)
    std(m, D, coat_front, fab(BLUE, 0.5, fold=3), fab(BLUE, 0.5, fold=3), fab(WHITE, 0.82, fold=0), fab(WHITE, 0.8, fold=0, edge=(WHITE, 0.45)),
        leather(CLOTH, 0.4, top=(GOLD, 0.55)), face_m(L), boot_h=2.5)
    bx = bx_of(m, D)
    bx(fab(BLUE, 0.48, hem=(GOLD, 0.6), hem_rows=1, fold=0), -4.25, 9.5, -2.25, 8.5, 3, 4.5, key="breeches")
    bx(leather(CLOTH, 0.45), -4.25, 9.0, -2.25, 8.5, 1, 4.5, key="belt")
    bx(gold(0.65), -3.0, -1.25, -2.25, 6, 1.5, 4.5, key="collar")
    bx(fab(WHITE, 0.85, fold=0), -1.5, -0.25, -2.6, 3, 2.5, 0.7, key="cravat")
    # braid and the epaulette
    for side, nm in ((RIGHT, "right"), (LEFT, "left")):
        ex(m, f"{nm}_arm", side, (-(D.aw - 1) - 0.25, -2.5, -D.aw / 2 - 0.25, D.aw + 0.5, 1.0, D.aw + 0.5), gold(0.38, bands=False), "x12")
        ex(m, f"{nm}_arm", side, (-(D.aw - 1) - 0.25, -1.5, -D.aw / 2 - 0.25, D.aw + 0.5, 0.5, D.aw + 0.5), gold(0.45), "x13")
        ex(m, f"{nm}_forearm", side, (-(D.aw - 1) - 0.4, D.fl - 4.0, -D.aw / 2 - 0.4, D.aw + 0.8, 2.5, D.aw + 0.8),
           fab(BLUE, 0.52, fold=0, hem=(GOLD, 0.65), hem_rows=2, top=(GOLD, 0.5)), "f_cuff")
    bx(gold(0.7), 4.3, -2.2, -1.2, 0.5, 1.8, 2.4, key="aig_post")
    m.part("tails", "body", (0, 0, 0))
    m.box("tails", fab(BLUE, 0.5, fold=0, hem=(GOLD, 0.6), hem_rows=1), -3.9, -0.5, 1.6, 3.6, 8, 1.2, key="tail_r")
    m.box("tails", fab(BLUE, 0.5, fold=0, hem=(GOLD, 0.6), hem_rows=1), 0.3, -0.5, 1.6, 3.6, 8, 1.2, key="tail_l")
    # the powdered wig: side rolls, a queue tied with black
    hm = hair_m(L, 0.7)
    m.box("head", hm, -4.4, -9.0, -4.4, 8.8, 3.0, 8.8, key="wig")
    m.box("head", hm, -4.5, -8.5, 3.6, 9, 7, 1.5, key="wig_back")
    for k, y0 in enumerate((-6.5, -4.75)):
        m.box("head", hm, -5.4, y0, -2.5, 1.5, 1.5, 4.5, key=f"roll_r{k}")
        m.box("head", hm, 3.9, y0, -2.5, 1.5, 1.5, 4.5, key=f"roll_l{k}")
    m.part("queue", "head", (0, -3.5, 4.8), (0.1, 0, 0))
    m.box("queue", hm, -1.5, 0, -0.8, 3, 6, 1.6, key="q1")
    m.box("queue", fab(CLOTH, 0.4, fold=0), -2.0, -0.5, -1.2, 4, 1.2, 2.4, key="q_bow")
    # the covered silver tray, held at the chest
    m.part("tray", "body", (0, -T + 7.0, -7.0))
    sv = metal(BLADE, 0.62)
    m.box("tray", sv, -4.0, -0.5, -4.0, 8, 0.7, 8, key="tr_plate")
    m.box("tray", metal(BLADE, 0.8), -4.0, -0.5, -4.0, 8, 0.4, 0.4, key="tr_rim")
    m.box("tray", sv, -3.0, -2.2, -2.2, 6, 1.8, 4.4, key="cl_base")
    m.box("tray", sv, -2.8, -3.7, -1.6, 5.6, 1.5, 3.2, key="cl_mid")
    m.box("tray", sv, -1.8, -4.8, -1.0, 3.6, 1.1, 2.0, key="cl_top")
    m.box("tray", gold(0.7), -0.5, -6.0, -0.5, 1, 1.2, 1, key="cl_knob")
    # the jug and the goblet
    prop_part(m, D, "jug", RIGHT)
    cj = fab(CERAMIC, 0.62, fold=0, hem=(GOLD, 0.6), hem_rows=1)
    m.box("jug", cj, -1.75, -2.0, -1.75, 3.5, 5, 3.5, key="j_body")
    m.box("jug", cj, -1.25, -3.5, -1.25, 2.5, 1.5, 2.5, key="j_neck")
    m.box("jug", gold(0.6), -1.5, -4.0, -1.5, 3, 0.5, 3, key="j_rim")
    m.box("jug", cj, 1.25, -4.0, -0.75, 1.75, 1, 1.5, key="j_spout")
    m.box("jug", cj, -2.75, -2.5, -0.5, 1, 3.5, 1, key="j_handle")
    prop_part(m, D, "goblet", LEFT)
    m.box("goblet", sv, -1.5, -3.6, -1.5, 3, 2.5, 3, key="g_bowl")
    m.box("goblet", metal(BLADE, 0.4), -1.25, -3.7, -1.25, 2.5, 0.5, 2.5, key="g_wine")
    m.box("goblet", sv, -0.4, -1.1, -0.4, 0.8, 2.6, 0.8, key="g_stem")
    m.box("goblet", gold(0.6), -1.5, 1.4, -1.5, 3, 0.6, 3, key="g_foot")


def build_page(m, D, R):
    T = D.T
    L = lk(tone=0.66, hair=HAIR_AUBURN, hair2=HAIR_AUBURN, grey=0.0, fringe=3, ragged=2, sb=8, side=5, back=9, iris=(70, 110, 80), child=True)

    def tunic(q):
        if q.face == "front":
            e = PAGE_EMBLEM(q.i - (q.fw - 12) // 2, q.j - 3)
            if e:
                return e
            if q.i in (0, q.fw - 1):
                return at(GOLD, 0.5)
        return fab(BLUE, 0.52, fold=0)(q)
    std(m, D, tunic, fab(BLUE, 0.52, fold=0, hem=(GOLD, 0.55), hem_rows=1), fab(BLUE, 0.52, fold=0, hem=(IVORY, 0.8), hem_rows=2), skin_m(L),
        fab(IVORY, 0.72, fold=0, edge=(IVORY, 0.4)), leather(LEATHER, 0.5, top=(GOLD, 0.5)), face_m(L), boot_h=3.0, boot_grow=0.4)
    bx = bx_of(m, D)
    bx(leather(LEATHER, 0.45), -3.75, 6.0, -2.0, 7.5, 1, 4, key="belt")
    bx(gold(0.65), -0.75, 5.9, -2.2, 1.5, 1.2, 0.4, key="buckle")
    m.part("tunic", "body", (0, 0, 0))
    m.box("tunic", fab(BLUE, 0.52, fold=2, hem=(GOLD, 0.6), hem_rows=2), -4.0, 0, -2.5, 8, 3.5, 5, key="tunic0")
    # a floppy cap with a gold band and a feather, tousled hair under it
    hm = hair_m(L, 0.62)
    m.box("head", hm, -4.25, -8.5, -4.25, 8.5, 2.5, 8.5, key="hair_cap")
    m.box("head", hm, -4.5, -7.5, 3.5, 9, 6, 1.25, key="hair_back")
    m.box("head", hm, -4.9, -5.5, -3.0, 1.0, 2.5, 2.5, key="tuft_r")
    m.box("head", hm, 3.9, -5.0, -2.0, 1.0, 2.5, 2.5, key="tuft_l")
    m.box("head", hm, -2.0, -8.2, -4.7, 3.0, 1.5, 0.6, key="lock")
    capm = fab(BLUE, 0.52, fold=0)
    m.box("head", capm, -4.6, -10.0, -4.6, 9.2, 2.3, 9.2, key="cap")
    m.box("head", fab(BLUE, 0.48, fold=0), 1.5, -8.0, -3.8, 3.4, 2.0, 7.6, key="cap_droop")
    m.box("head", gold(0.55), -4.7, -8.2, -4.7, 9.4, 0.8, 9.4, key="cap_band")
    m.box("head", fab(WHITE, 0.9, fold=0), 4.0, -12.5, -2.2, 0.6, 4.5, 2.2, key="feather")
    # the scroll in the right hand, a brass chamberstick with a candle on the left
    prop_part(m, D, "scroll", RIGHT)
    m.box("scroll", fab(IVORY, 0.78, fold=0, weave=False), -1.25, -5.0, -1.25, 2.5, 10, 2.5, key="sc_roll")
    m.box("scroll", gold(0.55), -1.5, -5.5, -1.5, 3, 0.6, 3, key="sc_cap1")
    m.box("scroll", gold(0.55), -1.5, 4.9, -1.5, 3, 0.6, 3, key="sc_cap2")
    m.box("scroll", fab(CRIMSON, 0.55, fold=0), -1.5, 1.5, -1.5, 3, 1.5, 3, key="sc_ribbon")
    m.box("scroll", fab(CRIMSON, 0.4, fold=0), -0.75, 1.9, -1.8, 1.5, 1.5, 0.4, key="sc_seal")
    prop_part(m, D, "candle", LEFT)
    m.box("candle", gold(0.6), -2.5, 1.5, -2.5, 5, 0.6, 5, key="c_dish")
    m.box("candle", gold(0.6), -0.75, 0.0, -0.75, 1.5, 1.6, 1.5, key="c_socket")
    m.box("candle", fab(IVORY, 0.85, fold=0, weave=False), -0.6, -3.5, -0.6, 1.2, 3.6, 1.2, key="c_wax")
    m.box("candle", lambda q: (255, 214, 96) if q.face != "bottom" else (255, 150, 40), -0.4, -5.6, -0.4, 0.8, 2.2, 0.8, key="c_flame")
    m.box("candle", gold(0.6), 2.2, -1.0, -0.4, 1.0, 2.8, 0.8, key="c_handle")


# ---------------------------------------------------------------------------------------------- poses

def H(D, x, up, z):
    """A point in model space: x across, `up` above the hips, z forward (-)."""
    return (x, D.hip - up, z)


def Rnp(x, y, z):
    cx, sx, cy, sy, cz, sz = np.cos(x), np.sin(x), np.cos(y), np.sin(y), np.cos(z), np.sin(z)
    return [[cz * cy, cz * sy * sx - sz * cx, cz * sy * cx + sz * sx], [sz * cy, sz * sy * sx + cz * cx, sz * sy * cx - cz * sx], [-sy, cy * sx, cy * cx]]


def app(R, v):
    return tuple(R[i][0] * v[0] + R[i][1] * v[1] + R[i][2] * v[2] for i in range(3))


def fk_hand(D, side, ar, fr):
    """The hand's middle in model space (the body upright) for the arm (ar) and forearm (fr) rotations; arrays allowed."""
    Ra, Rf = Rnp(*ar), Rnp(*fr)
    hp = hand_pivot(D, side)
    lf = app(Rf, hp)
    la = app(Ra, (lf[0], lf[1] + D.eb, lf[2]))
    return (la[0] + side * D.px, la[1] + D.y0 + 2, la[2])


def ik_arm(D, side, target):
    """Arm and forearm rotations whose hand is nearest the target: a grid search, then a finer one around the best. The pull toward a
    natural arm (little twist, little sideways, little swing) is dropped step by step until the hand is within 0.3 of the target."""
    def search(rx, ry, rz, fx, wgt):
        RX, RY, RZ, FX = np.meshgrid(rx, ry, rz, fx, indexing="ij")
        p = fk_hand(D, side, (RX, RY, -side * RZ), (FX, 0 * FX, 0 * FX))
        e2 = (p[0] - target[0]) ** 2 + (p[1] - target[1]) ** 2 + (p[2] - target[2]) ** 2
        d = e2 + wgt * (0.5 * RY ** 2 + 0.35 * RZ ** 2 + 0.2 * RX ** 2 + 0.03 * FX ** 2)
        i = np.unravel_index(np.argmin(d), d.shape)
        return (float(RX[i]), float(RY[i]), float(RZ[i]), float(FX[i])), float(np.sqrt(e2[i]))
    for wgt in (1.0, 0.1, 0.0):
        (a, b, c, d_), _ = search(np.arange(-2.5, 1.0, 0.1), np.arange(-1.0, 1.01, 0.1), np.arange(-0.7, 1.11, 0.1), np.arange(-2.6, 0.31, 0.1), wgt)
        (a, b, c, d_), err = search(np.arange(a - 0.1, a + 0.101, 0.02), np.arange(b - 0.1, b + 0.101, 0.02), np.arange(c - 0.1, c + 0.101, 0.02),
                                    np.arange(d_ - 0.1, d_ + 0.101, 0.02), wgt)
        if err < 0.3:
            break
    return (a, b, -side * c), (d_, 0.0, 0.0), err


def aim(D, side, ar, fr, direction):
    """The prop's rotation (in the forearm's frame) that turns its local +y to the world direction."""
    Rt = Rnp(*[float(v) for v in ar])
    Rf = Rnp(*[float(v) for v in fr])
    Rw = [[sum(Rt[i][k] * Rf[k][j] for k in range(3)) for j in range(3)] for i in range(3)]
    d = np.array(direction, float)
    d /= np.linalg.norm(d)
    dl = [sum(Rw[k][i] * d[k] for k in range(3)) for i in range(3)]  # Rw^T d
    rx = math.atan2(dl[2], math.hypot(dl[0], dl[1]))
    rz = math.atan2(-dl[0], dl[1])
    return (rx, 0.0, rz)


def unit(v):
    n = math.sqrt(sum(c * c for c in v))
    return tuple(c / n for c in v)


def reachable(D, side, tgt, report, tag):
    """Pull a target that is farther than the arm reaches toward the shoulder (the arm's hand centre reaches al - 3)."""
    S = (side * D.px, D.y0 + 2, 0.0)
    v = [tgt[a] - S[a] for a in range(3)]
    d = math.sqrt(sum(c * c for c in v))
    lim = (D.al - 3) * 0.97
    if d <= lim:
        return tgt
    report.append(f"{tag} target {d - lim:.1f} beyond reach, pulled in")
    return tuple(S[a] + v[a] * lim / d for a in range(3))


def solve_pose(D, sp, report):
    """A pose spec -> {part: (rx, ry, rz)} for the arms, forearms and props, plus the hands' world points."""
    out, hands = {}, {}
    arms = {}
    props = sp.get("props", {})
    for s, side, nm in (("r", RIGHT, "right"), ("l", LEFT, "left")):
        tgt = sp.get(s)
        if isinstance(tgt, tuple) and tgt and tgt[0] == "along":
            continue
        if tgt is None:
            arms[s] = ((-0.04, 0.0, -side * 0.07), (-0.12, 0.0, 0.0))
        elif tgt[0] == "raw":
            arms[s] = (tgt[1], tgt[2])
        else:
            tgt = reachable(D, side, tgt, report, s)
            ar, fr, err = ik_arm(D, side, tgt)
            report.append(f"{s} hand error {err:.2f}")
            arms[s] = (ar, fr)
    for s, side in (("r", RIGHT), ("l", LEFT)):  # a hand that follows a prop held by the other hand
        tgt = sp.get(s)
        if isinstance(tgt, tuple) and tgt and tgt[0] == "along":
            _, other, dist, off = tgt
            oside = RIGHT if other == "r" else LEFT
            ho = fk_hand(D, oside, *arms[other])
            dire = [v for (hnd, v) in props.values() if hnd == other][0]
            u = unit(dire)
            point = tuple(ho[i] + u[i] * dist + off[i] for i in range(3))
            point = reachable(D, side, point, report, s + " along")
            ar, fr, err = ik_arm(D, side, point)
            report.append(f"{s} hand (along) error {err:.2f}")
            arms[s] = (ar, fr)
    for s, side, nm in (("r", RIGHT, "right"), ("l", LEFT, "left")):
        ar, fr = arms[s]
        out[f"{nm}_arm"] = tuple(float(v) for v in ar)
        out[f"{nm}_forearm"] = tuple(float(v) for v in fr)
        hands[s] = fk_hand(D, side, ar, fr)
    for pn, (hnd, dire) in props.items():
        side = RIGHT if hnd == "r" else LEFT
        ar, fr = arms[hnd]
        out[pn] = aim(D, side, ar, fr, dire)
    for pn, rot in sp.get("rot", {}).items():
        out[pn] = rot
    return out, hands


# per kind: spec(D) -> three poses (stand, carry, work). Hands are targets in H(x, up, z); props: name -> (hand, direction of the prop's +y).
def poses_king(D):
    belt = H(D, 4.8, 1.8, -3.2)
    return [dict(r=H(D, -5.6, 0.2, -3.4), l=belt, props={"sceptre": ("r", (0, 1, 0))}, rot={"body": (0.05, 0, 0), "head": (0.03, 0, 0)}, show={"sceptre"}),
            dict(r=H(D, -5.4, 1.0, -4.6), l=belt, props={"sceptre": ("r", (0, 0.95, -0.55))}, rot={"body": (0.07, 0, 0), "head": (0.04, 0, 0)}, show={"sceptre"}),
            dict(r=H(D, -5.6, 0.2, -3.4), l=belt, props={"sceptre": ("r", (0, 1, 0))}, rot={"body": (0.05, 0, 0)}, show={"sceptre"})]


def poses_queen(D):
    fold = dict(r=H(D, -0.6, 1.9, -4.5), l=H(D, 0.6, 1.4, -4.3), rot={"head": (-0.03, 0, 0)})
    lift = dict(r=None, l=H(D, 4.9, 1.0, -3.0), rot={"head": (-0.05, 0, 0)})
    return [fold, lift, dict(fold)]


def poses_prince(D):
    hilt = H(D, 4.9, 2.9, -2.6)
    thumb = H(D, -4.9, 1.2, -2.8)
    return [dict(r=thumb, l=hilt, rot={"body": (0.02, 0, 0), "head": (-0.03, 0, 0)}),
            dict(r=None, l=hilt, rot={"head": (-0.03, 0, 0)}),
            dict(r=thumb, l=hilt)]


def poses_princess(D):
    skirt = H(D, 4.4, -0.5, -2.2)
    doll = {"doll": ("r", (0, 1, 0))}
    return [dict(r=None, l=skirt, props=doll, rot={"head": (0.05, 0, 0.06)}, show={"doll"}),
            dict(r=None, l=None, props=doll, rot={"head": (-0.03, 0, 0)}, show={"doll"}),
            dict(r=None, l=skirt, props=doll, show={"doll"})]


def poses_steward(D):
    stand = dict(r=H(D, -5.3, 0.4, -3.0), l=H(D, 1.6, 0.8, 3.4), props={"staff": ("r", (0, 1, 0))}, rot={"head": (-0.05, 0, 0), "body": (-0.03, 0, 0)}, show={"staff"})
    walk = dict(r=H(D, -5.3, 0.8, -4.2), l=None, props={"staff": ("r", (0, 1, -0.3))}, rot={"head": (-0.1, 0, 0), "body": (-0.02, 0, 0)}, show={"staff"})
    work = dict(r=H(D, -1.8, 5.2, -5.6), l=H(D, 3.2, 4.2, -4.8), props={"ledger": ("l", (0, 0.45, -0.9))}, rot={"head": (0.2, 0, 0), "body": (0.04, 0, 0)}, show={"ledger"})
    return [stand, walk, work]


def poses_maid(D):
    clasp = dict(r=H(D, -1.0, 2.2, -5.0), l=H(D, 1.0, 2.2, -5.0), rot={"head": (0.04, 0, 0)})
    walk = dict(r=None, l=H(D, 7.0, 1.0, -1.0), props={"basket": ("l", (0, 1, 0))}, rot={"head": (0.02, 0, 0)}, show={"basket"})
    work = dict(r=H(D, -1.8, 5.4, -4.8), l=("along", "r", -4.0, (1.3, 0, 0)), props={"broom": ("r", (0, 0.82, -0.57))}, rot={"head": (0.2, 0, 0), "body": (0.1, 0, 0)}, show={"broom"})
    return [clasp, walk, work]


def poses_footman(D):
    stand = dict(r=None, l=None, rot={"head": (-0.05, 0, 0)})
    tray = dict(r=H(D, -4.9, 4.4, -6.6), l=H(D, 4.9, 4.4, -6.6), rot={"head": (-0.04, 0, 0)}, show={"tray"})
    pour = dict(r=H(D, -1.8, 6.6, -8.4), l=H(D, 2.2, 3.4, -8.0), props={"jug": ("r", (0, 1, 0)), "goblet": ("l", (0, 1, 0))},
                rot={"head": (0.22, 0, 0), "body": (0.05, 0, 0)}, show={"jug", "goblet"})
    return [stand, tray, pour]


def poses_page(D):
    behind = dict(r=H(D, -1.8, 0.8, 2.9), l=H(D, 1.8, 0.8, 2.9), rot={"head": (0.0, 0, 0)})
    run = dict(r=H(D, -4.4, 3.6, -4.2), l=None, props={"scroll": ("r", (0, -0.2, -1.0))}, rot={"body": (0.1, 0, 0), "head": (-0.05, 0, 0)}, show={"scroll"})
    candle = dict(r=H(D, -1.8, 3.8, -4.8), l=H(D, 3.0, 4.2, -5.2), props={"candle": ("l", (0, 1, 0))}, rot={"head": (0.25, 0, 0)}, show={"candle"})
    return [behind, run, candle]


def sw(r=0.0, l=0.0):
    return (r, l)


# oscillations: {pose: dict(freq, bounce, sway, rot={part: ((sx, sy, sz), (cx, cy, cz))})}; walk: leg amplitude, stride rate, bob, hop,
# free-arm swing per pose (right, left); cloth: (part, axis 0 x / 1 y / 2 z, rest sway, lift, step, delay)
KD = {
    "king": dict(D=dims(tw=9, td=5, aw=4.5), spec=poses_king, build=build_king, ground={"sceptre": "r"},
                 osc={0: dict(freq=0.05, bounce=0.0, sway=0.15, rot={"body": ((0.012, 0, 0), (0, 0, 0)), "left_arm": ((0, 0, 0.01), (0, 0, 0))}),
                      2: dict(freq=0.05, bounce=0.0, sway=0.15, rot={"body": ((0.012, 0, 0), (0, 0, 0))})},
                 walk=dict(leg=0.8, rate=0.85, bob=0.5, hop=0.0, arm=[sw(), sw(), sw()]),
                 cloth=[("cape", 0, 0.03, 0.16, 0.0, 0.0), ("cape_low", 0, 0.04, 0.08, 0.0, 0.8),
                        ("robe_r", 0, 0.012, -0.12, 0.85, 0.0), ("robe_l", 0, 0.012, -0.12, -0.85, 0.0)]),
    "queen": dict(D=dims(tw=7, td=4, aw=3, lw=3.5), spec=poses_queen, build=build_queen, ground={},
                  osc={0: dict(freq=0.045, bounce=0.0, sway=0.1, rot={"body": ((0.01, 0, 0), (0, 0, 0)), "head": ((0, 0.02, 0), (0, 0, 0))}),
                       2: dict(freq=0.045, bounce=0.0, sway=0.1, rot={})},
                  walk=dict(leg=0.5, rate=0.9, bob=0.4, hop=0.0, arm=[sw(), sw(0.45, 0.0), sw()]),
                  cloth=[("skirt", 0, 0.01, 0.0, 0.05, 0.0), ("skirt_mid", 0, 0.012, 0.04, 0.07, 0.5), ("skirt_low", 0, 0.015, 0.08, 0.09, 1.0),
                         ("braid", 0, 0.03, 0.06, 0.05, 0.0), ("braid_low", 0, 0.04, 0.06, 0.06, 0.6), ("braid_end", 0, 0.05, 0.08, 0.07, 1.2)]),
    "prince": dict(D=dims(tw=8, td=4, aw=3.5, lw=3.5), spec=poses_prince, build=build_prince, ground={},
                   osc={0: dict(freq=0.055, bounce=0.0, sway=0.2, rot={"body": ((0.012, 0, 0), (0, 0, 0)), "right_arm": ((0.01, 0, 0.01), (0, 0, 0))}),
                        2: dict(freq=0.055, bounce=0.0, sway=0.2, rot={})},
                   walk=dict(leg=0.95, rate=1.0, bob=0.7, hop=0.0, arm=[sw(), sw(0.8, 0.0), sw()]),
                   cloth=[("cape", 0, 0.03, 0.22, 0.04, 0.0), ("tail", 0, 0.05, 0.1, 0.08, 0.5)]),
    "princess": dict(D=dims(T=7, Lg=7, tw=6, td=3.5, aw=2.5, lw=2.5, al=8), spec=poses_princess, build=build_princess, ground={},
                     osc={0: dict(freq=0.11, bounce=0.5, sway=0.5, rot={"head": ((0, 0, 0.08), (0.04, 0, 0)), "right_arm": ((0.22, 0, 0.05), (0, 0, 0)),
                                                                         "doll": ((0.25, 0, 0.12), (0, 0, 0)), "left_arm": ((0, 0, 0.06), (0, 0, 0))}),
                          2: dict(freq=0.11, bounce=0.5, sway=0.5, rot={"head": ((0, 0, 0.08), (0.04, 0, 0))})},
                     walk=dict(leg=0.95, rate=1.25, bob=0.0, hop=1.1, arm=[sw(0.7, 0.5), sw(0.8, 0.8), sw(0.7, 0.5)]),
                     cloth=[("skirt", 0, 0.015, 0.0, 0.1, 0.0), ("skirt_mid", 0, 0.02, 0.05, 0.13, 0.5), ("skirt_low", 0, 0.025, 0.1, 0.15, 1.0),
                            ("braid", 0, 0.04, 0.06, 0.08, 0.0), ("braid_low", 0, 0.05, 0.06, 0.1, 0.6), ("braid_end", 0, 0.06, 0.08, 0.1, 1.2)]),
    "steward": dict(D=dims(tw=8, td=4, aw=3.5, lw=3.5), spec=poses_steward, build=build_steward, ground={"staff": "r"},
                    osc={0: dict(freq=0.045, bounce=0.0, sway=0.0, rot={"body": ((0.008, 0, 0), (0, 0, 0))}),
                         2: dict(freq=0.09, bounce=0.0, sway=0.0, rot={"right_arm": ((0.05, 0, 0.03), (0.03, 0, 0)), "right_forearm": ((0.12, 0, 0), (0, 0, 0)),
                                                                        "head": ((0.04, 0.05, 0), (0, 0, 0))})},
                    walk=dict(leg=0.95, rate=1.15, bob=0.5, hop=0.0, arm=[sw(), sw(0.0, 0.7), sw()]),
                    cloth=[("tails", 0, 0.02, 0.12, 0.08, 0.0), ("keys", 0, 0.03, 0.1, 0.25, 0.3), ("keys", 2, 0.03, 0.0, 0.2, 0.9)]),
    "maid": dict(D=dims(tw=7, td=4, aw=3, lw=3), spec=poses_maid, build=build_maid, ground={"broom": "r"},
                 osc={0: dict(freq=0.05, bounce=0.0, sway=0.1, rot={"body": ((0.01, 0, 0), (0, 0, 0))}),
                      2: dict(freq=0.1, bounce=0.0, sway=0.0, rot={"right_arm": ((0.0, 0, 0.18), (0.1, 0, 0)), "left_arm": ((0.0, 0, 0.18), (0.1, 0, 0)),
                                                                    "body": ((0.0, 0.12, 0), (0, 0, 0)), "head": ((0.03, 0.05, 0), (0, 0, 0))})},
                 walk=dict(leg=0.7, rate=1.1, bob=0.6, hop=0.0, arm=[sw(), sw(0.5, 0.0), sw()]),
                 cloth=[("skirt", 0, 0.01, 0.0, 0.05, 0.0), ("skirt_low", 0, 0.015, 0.05, 0.1, 0.6)]),
    "footman": dict(D=dims(tw=8, td=4, aw=3.5, lw=3.5), spec=poses_footman, build=build_footman, ground={},
                    osc={0: dict(freq=0.04, bounce=0.0, sway=0.0, rot={"body": ((0.006, 0, 0), (0, 0, 0))}),
                         2: dict(freq=0.06, bounce=0.0, sway=0.0, rot={"jug": ((0.0, 0, 0.3), (0, 0, 0.0)), "right_arm": ((0.04, 0, 0), (0, 0, 0)),
                                                                        "head": ((0.0, 0.0, 0), (0.0, 0, 0))})},
                    walk=dict(leg=0.85, rate=1.0, bob=0.4, hop=0.0, arm=[sw(), sw(), sw()]),
                    cloth=[("tails", 0, 0.02, 0.12, 0.08, 0.0), ("queue", 0, 0.03, 0.1, 0.1, 0.4)]),
    "page": dict(D=dims(T=8, Lg=8, tw=7, td=3.5, aw=3, lw=3, al=9), spec=poses_page, build=build_page, ground={},
                 osc={0: dict(freq=0.04, bounce=0.0, sway=0.3, rot={"head": ((0.03, 0.55, 0), (0, 0, 0)), "right_leg": ((0.06, 0, 0), (0, 0, 0)),
                                                                     "left_leg": ((-0.06, 0, 0), (0, 0, 0))}),
                      2: dict(freq=0.13, bounce=0.0, sway=0.0, rot={"right_arm": ((0.04, 0, 0.05), (0.04, 0.03, 0)), "right_forearm": ((0.1, 0, 0), (0, 0, 0.1)),
                                                                     "head": ((0.0, 0.1, 0), (0, 0, 0))})},
                 walk=dict(leg=1.1, rate=1.35, bob=0.8, hop=0.0, arm=[sw(0.2, 0.9), sw(0.1, 1.0), sw()]),
                 cloth=[("tunic", 0, 0.02, 0.15, 0.1, 0.0)]),
}
# for the walking page the scroll arm swings little, the free arm a lot

ALWAYS = ["body", "head", "right_arm", "left_arm", "right_forearm", "left_forearm", "right_leg", "left_leg"]
BASE = {n: (0.0, 0.0, 0.0) for n in ALWAYS}


def solved(kind):
    """Everything computed for a kind: ground lengths, the three poses, the shown props."""
    kd = KD[kind]
    D = kd["D"]
    report = []
    specs = kd["spec"](D)
    out = []
    ground = {}
    for n, sp in enumerate(specs):
        rots, hands = solve_pose(D, sp, report)
        out.append((rots, hands, sp))
        for prop, hnd in kd["ground"].items():
            if prop in sp.get("show", set()) and prop not in ground:
                # the butt reaches the floor along the prop's direction from the hand
                dire = unit(sp["props"][prop][1])
                ground[prop] = round((24 - hands[hnd][1]) / max(0.3, dire[1]) * 2) / 2
    return NS(kind=kind, D=D, poses=out, ground=ground, report=report)


# ---------------------------------------------------------------------------------------------- animation (the Java model's formulas)

def smooth(x):
    return x * x * (3.0 - 2.0 * x)


def anim(R, parts_all, kind, wts, t, ph, wpos, speed):
    """The pose dict (critter_paint.world: part -> (dpivot, rotation)) and the visible part names, as CapitalCourtModel sets them."""
    kd = KD[kind]
    stand, carry, work = wts
    tot = max(1e-6, stand + carry + work)
    ws = (stand / tot, carry / tot, work / tot)
    names = animated(R)
    rot = {n: [0.0, 0.0, 0.0] for n in names}
    vis = {}
    for n in names:
        for k in range(3):
            pr, hands, sp = R.poses[k]
            r = pr.get(n, BASE.get(n, (0, 0, 0)))
            for a in range(3):
                rot[n][a] += ws[k] * r[a]
        dom = max(range(3), key=lambda k: (ws[k], -k))
        vis[n] = (n in ALWAYS) or (n in R.poses[dom][2].get("show", set()))
    dx = dy = 0.0
    for k in range(3):
        o = kd["osc"].get(k)
        if not o or ws[k] <= 0.001:
            continue
        a = t * o["freq"] + ph
        sn, cs = math.sin(a), math.cos(a)
        dy -= o["bounce"] * abs(sn) * ws[k]
        dx += o["sway"] * math.sin(a * 0.5) * ws[k]
        for n, (s_, c_) in o["rot"].items():
            for ax in range(3):
                rot[n][ax] += ws[k] * (s_[ax] * sn + c_[ax] * cs)
    w = kd["walk"]
    moving = smooth(min(1.0, max(0.0, (speed - 0.03) / 0.2)))
    stride = wpos * 0.6662 * w["rate"]
    c = math.cos(stride)
    rot["right_leg"][0] += c * w["leg"] * moving
    rot["left_leg"][0] -= c * w["leg"] * moving
    aR = sum(ws[k] * w["arm"][k][0] for k in range(3))
    aL = sum(ws[k] * w["arm"][k][1] for k in range(3))
    rot["right_arm"][0] += -c * aR * moving
    rot["left_arm"][0] += c * aL * moving
    dy += abs(c) * w["bob"] * moving * 0.5
    dy -= w["hop"] * abs(math.sin(stride)) * moving * 0.5
    pose = {n: ((0, 0, 0), tuple(rot[n])) for n in names}
    for (part, axis, rest, lift, step, delay) in kd["cloth"]:
        a = rest * math.sin(t * 0.04 + ph - delay) + moving * (lift + step * math.cos(stride - delay * 2))
        d, r_ = pose.get(part, ((0, 0, 0), (0, 0, 0)))
        r_ = list(r_)
        r_[axis] += a
        pose[part] = (d, tuple(r_))
    d, r_ = pose["body"]
    pose["body"] = ((dx, dy, 0), r_)
    return pose, {n for n, v in vis.items() if v}


def animated(R):
    names = list(ALWAYS)
    for rots, hands, sp in R.poses:
        for n in rots:
            if n not in names:
                names.append(n)
    for n in R.pose_props:
        if n not in names:
            names.append(n)
    return names


# ---------------------------------------------------------------------------------------------- build, textures

def pack_any(m):
    for w, hgt in ((128, 128), (128, 192), (128, 256), (192, 256), (256, 256), (256, 384)):
        try:
            m.size = (w, hgt)
            return pack(m.parts, w, hgt)
        except AssertionError:
            continue
    raise AssertionError("no texture size fits " + m.name)


class Snap(Model):
    """Box sizes snap to whole texels (halves), keeping each box's middle, so the table can think in quarter units."""

    def box(self, pname, mat, x, y, z, w, hh, d, mirror=False, key=None):
        sn = [max(1.0 / K, round(v * K) / K) for v in (w, hh, d)]
        Model.box(self, pname, mat, x + (w - sn[0]) / 2, y + (hh - sn[1]) / 2, z + (d - sn[2]) / 2, *sn, mirror, key)


def build(kind, R):
    kd = KD[kind]
    CURK[0] = kind
    m = Snap("capital_court", (128, 128), K, lambda mat, q: mat(q))
    kd["build"](m, R.D, R)
    bad = [(p["name"], c["key"], c["box"]) for p in m.parts for c in p["cubes"] if any(abs(a * K - round(a * K)) > 1e-6 for a in c["box"][3:])]
    assert not bad, f"{kind}: boxes not on the texel grid: {bad}"
    return m


def children_of(parts, name):
    return [p["name"] for p in parts if p["parent"] == name]


def path_of(parts, name):
    by = {p["name"]: p for p in parts}
    out = []
    while name:
        out.append(name)
        name = by[name]["parent"]
    return "/".join(reversed(out))


def visible_parts(parts, vis):
    """The parts a pose shows: a prop that is hidden takes its subtree with it."""
    by = {p["name"]: p for p in parts}
    props = set(PROP_NAMES)

    def ok(n):
        while n:
            if n in props and n not in vis:
                return False
            n = by[n]["parent"]
        return True
    return [p for p in parts if ok(p["name"])]


PROP_NAMES = ["sceptre", "staff", "ledger", "basket", "broom", "tray", "jug", "goblet", "scroll", "candle", "doll"]


def f4(v):
    return f"{v:.4f}F"


def write_poses(all_R, kinds):
    names_rows, pose_rows, osc_rows, walk_rows, cloth_rows, cparts = [], [], [], [], [], []
    for kind in kinds:
        R = all_R[kind]
        kd = KD[kind]
        m = R.model
        names = animated(R)
        names_rows.append("        {" + ", ".join(f'"{path_of(m.parts, n)}"' for n in names) + "}")
        pr = []
        for k in range(3):
            rots, hands, sp = R.poses[k]
            row = []
            for n in names:
                r = rots.get(n, BASE.get(n, (0, 0, 0)))
                v = 1.0 if (n in ALWAYS or n in sp.get("show", set())) else 0.0
                row += [v, *r]
            pr.append("            {" + ", ".join(f4(v) for v in row) + "}")
        pose_rows.append("        // " + kind + "\n        {\n" + ",\n".join(pr) + "\n        }")
        orow = []
        for k in range(3):
            o = kd["osc"].get(k)
            if not o:
                orow.append("            {}")
                continue
            vals = [o["freq"], o["bounce"], o["sway"]]
            for n, (s_, c_) in o["rot"].items():
                vals += [float(names.index(n)), *s_, *c_]
            orow.append("            {" + ", ".join(f4(v) for v in vals) + "}")
        osc_rows.append("        // " + kind + "\n        {\n" + ",\n".join(orow) + "\n        }")
        w = kd["walk"]
        vals = [w["leg"], w["rate"], w["bob"], w["hop"]] + [a for pair in w["arm"] for a in pair]
        walk_rows.append("        {" + ", ".join(f4(v) for v in vals) + "}")
        cp = []
        for (part, axis, rest, lift, step, delay) in kd["cloth"]:
            cp.append(f'"{path_of(m.parts, part)}"')
        cparts.append("        {" + ", ".join(cp) + "}")
        cloth_rows.append("        {" + ", ".join("{" + ", ".join(f4(v) for v in (axis, rest, lift, step, delay)) + "}" for (part, axis, rest, lift, step, delay) in kd["cloth"]) + "}")
    j = ",\n"
    src = f"""package com.mechanical.client.capital;

/**
 * GENERATED by scripts/gen_capital_court.py. Do not edit. Per CourtKind ordinal:
 * PARTS: the animated parts' paths in the model (body, head, arms, forearms, legs, props).
 * POSE[kind][pose][part * 4 + n]: n = 0 visible (1 / 0), 1..3 the rotation x, y, z. Poses: 0 stand, 1 carry (walk), 2 at work.
 * OSC[kind][pose]: {{frequency, body bounce, body sway, then per animated part (index, sin x, y, z, cos x, y, z)}}.
 * WALK[kind]: {{leg swing, stride rate, body dip, hop, free arm swing (right, left) for each of the three poses}}.
 * CLOTH_PARTS / CLOTH[kind]: swaying cloth {{axis 0 x / 1 y / 2 z, rest sway, lift while walking, step swing, phase delay}}.
 * The hands were solved so they close on belts, grips, hilts and trays.
 */
final class CapitalCourtPoses {{
    static final String[][] PARTS = {{
{j.join(names_rows)}
    }};

    static final float[][][] POSE = {{
{j.join(pose_rows)}
    }};

    static final float[][][] OSC = {{
{j.join(osc_rows)}
    }};

    static final float[][] WALK = {{
{j.join(walk_rows)}
    }};

    static final String[][] CLOTH_PARTS = {{
{j.join(cparts)}
    }};

    static final float[][][] CLOTH = {{
{j.join(cloth_rows)}
    }};

    private CapitalCourtPoses() {{}}
}}
"""
    (JAVA / "CapitalCourtPoses.java").write_text(src, encoding="utf-8")


EGGS = {
    "king": (GOLD[2], BLUE[3]), "queen": (BLUE[4], IVORY[3]), "prince": (BLUE[3], STEEL[5]), "princess": (PALE[2], GOLD[3]),
    "steward": (NAVY[3], GOLD[3]), "maid": (GREYBLUE[3], WHITE[3]), "footman": (BLUE[3], GOLD[2]), "page": (BLUE[4], GOLD[3]),
}
NAMES = {"king": "The King", "queen": "The Queen", "prince": "The Prince", "princess": "The Princess", "steward": "Castle Steward",
         "maid": "Castle Maid", "footman": "Castle Footman", "page": "Castle Page"}


def write_lang(kinds):
    p = A / "lang/en_us.json"
    t = p.read_text(encoding="utf-8")
    add = ""
    for k in kinds:
        eid = "capital_" + k
        if f'"entity.mechanical.{eid}"' not in t:
            add += f'  "entity.mechanical.{eid}": "{NAMES[k]}",\n'
        if f'"item.mechanical.{eid}_spawn_egg"' not in t:
            add += f'  "item.mechanical.{eid}_spawn_egg": "{NAMES[k]} Spawn Egg",\n'
    if add:
        m = re.search(r'^.*"item\.mechanical\.capital_guard_captain_spawn_egg".*\n', t, re.M)
        assert m
        p.write_text(t[:m.end()] + add + t[m.end():], encoding="utf-8")


def camel(i):
    return i


# ---------------------------------------------------------------------------------------------- previews

def preview_pose(R, m, uv, img, kind, mode, t=40.0, ph=0.7, wpos=3.0, speed=0.6):
    wts = {"stand": (1, 0, 0), "walk": (0, 1, 0), "work": (0, 0, 1)}[mode]
    pose, vis = anim(R, m.parts, kind, wts, t, ph, wpos, speed if mode == "walk" else 0.0)
    return visible_parts(m.parts, vis), pose


def view(pos, nrm, col, two, yaw, pitch, px, size, k, centre, grow=1.4):
    """model_preview.view with the splat size as a parameter: straight on, the neighbours' splats must not overwrite each other."""
    cy, sy, cp, sp = math.cos(yaw), math.sin(yaw), math.cos(pitch), math.sin(pitch)
    toward = np.array([sy * cp, -sp, -cy * cp])
    right = np.array([cy, 0, sy])
    up = np.cross(toward, right)
    up = -up if up[1] > 0 else up
    keep = two | (nrm @ toward > 0.02)
    p, c = pos[keep] - centre, col[keep]
    sx = p @ right * px + size[0] / 2
    sy_ = -(p @ up) * px + size[1] * 0.5
    depth = p @ toward
    img = np.zeros((size[1], size[0], 3)) + (34, 14, 18)
    r = max(1, int(math.ceil(px / k * grow)))
    xs, ys, ds, cs = [], [], [], []
    for dx in range(r):
        for dy in range(r):
            xs.append((sx - r / 2 + dx).astype(int))
            ys.append((sy_ - r / 2 + dy).astype(int))
            ds.append(depth)
            cs.append(c)
    xs, ys, ds, cs = (np.concatenate(v) for v in (xs, ys, ds, cs))
    ok = (xs >= 0) & (xs < size[0]) & (ys >= 0) & (ys < size[1])
    xs, ys, ds, cs = xs[ok], ys[ok], ds[ok], cs[ok]
    order = np.argsort(ds, kind="stable")
    img[ys[order], xs[order]] = cs[order]
    return Image.fromarray(img.astype(np.uint8), "RGB")


def previews(d, all_R, models, kinds):
    from model_preview import texels
    ids = kinds
    # five views per kind and pose
    for kind in ids:
        R = all_R[kind]
        m, uv, img = models[kind]
        modes = ["stand", "walk"] + (["work"] if kind in ("steward", "maid", "footman", "page") else [])
        for mode in modes:
            parts, pose = preview_pose(R, m, uv, img, kind, mode)
            pos, nrm, col, two = texels(parts, uv, K, img, None, pose)
            centre = np.array([0.0, 8.0, 0.0])
            cell = (340, 520)
            px = cell[1] * 0.9 / 40.0
            views = [("front", 0.0, 0.1), ("three-quarter", 0.75, 0.2), ("side", 1.5708, 0.05), ("back", 3.1416, 0.12), ("above", 0.5, 0.7)]
            out = Image.new("RGB", (cell[0] * 5, cell[1] + 24), (20, 10, 12))
            dr = ImageDraw.Draw(out)
            for i, (nm, yaw, pitch) in enumerate(views):
                out.paste(view(pos, nrm, col, two, yaw, pitch, px, cell, K, centre), (i * cell[0], 24))
                dr.text((i * cell[0] + 8, 6), f"{kind} {mode} {nm}", fill=(230, 210, 200))
            out.save(d / f"{kind}_{mode}.png")
    # face close-ups
    for kind in ("king", "queen", "prince", "princess", "steward", "footman", "maid", "page"):
        if kind not in ids:
            continue
        R = all_R[kind]
        m, uv, img = models[kind]
        keep = {"head"}
        for p in m.parts:
            if p["parent"] in keep:
                keep.add(p["name"])
        parts = [dict(p, cubes=p["cubes"] if p["name"] in keep else []) for p in m.parts]  # the others stay as empty parents
        pos, nrm, col, two = texels(parts, uv, K, img, None, None)
        centre = np.array([0.0, float(pos[:, 1].min() + pos[:, 1].max()) / 2, 0.0])
        cell = (420, 420)
        px = cell[0] * 0.8 / max(10.0, float(pos[:, 1].max() - pos[:, 1].min()) * 0.9)
        out = Image.new("RGB", (cell[0] * 3, cell[1]), (20, 10, 12))
        for n, (yaw, pitch) in enumerate(((0.0, 0.0), (0.7, 0.1), (-0.7, 0.1))):
            out.paste(view(pos, nrm, col, two, yaw, pitch, px, cell, K, centre, 1.05 if n == 0 else 1.4), (n * cell[0], 0))
        out.save(d / f"face_{kind}.png")
    # lineup, true relative scale, with a 2.1 block guard column beside
    cells = {}
    for kind in ids:
        R = all_R[kind]
        m, uv, img = models[kind]
        parts, pose = preview_pose(R, m, uv, img, kind, "stand")
        cells[kind] = texels(parts, uv, K, img, None, pose)
    cw, ch = 250, 640
    px = ch * 0.8 / 44.0
    sheet = Image.new("RGB", (cw * (len(ids) + 1), ch * 2 + 28), (20, 10, 12))
    dr = ImageDraw.Draw(sheet)
    for n, kind in enumerate(ids):
        pos, nrm, col, two = cells[kind]
        centre = np.array([0.0, 24 - ch * 0.5 / px * 0.93, 0.0])
        for r, (yaw, pitch) in enumerate(((0.0, 0.05), (3.1416, 0.08))):
            sheet.paste(view(pos, nrm, col, two, yaw, pitch, px, (cw, ch), K, centre), ((n + 1) * cw, 28 + r * ch))
        dr.text(((n + 1) * cw + 8, 8), kind, fill=(230, 210, 200))
    for r in range(2):  # the guard column: 0.7 wide, 2.1 blocks tall (33.6 units), feet on the ground line
        gy = 28 + r * ch + ch * 0.5 + (24 - (24 - ch * 0.5 / px * 0.93) - 0) * px * 0 + 0
        ground = 28 + r * ch + ch * 0.5 + (24 - (24 - ch * 0.5 / px * 0.93)) * px
        dr.rectangle((cw // 2 - int(5.6 * px), int(ground - 33.6 * px), cw // 2 + int(5.6 * px), int(ground)), outline=(110, 150, 220))
        dr.text((8, int(ground - 33.6 * px) - 14), "guard 2.1 x 0.7", fill=(110, 150, 220))
    sheet.save(d / "court_lineup.png")
    # walk strips for the royals
    for kind in ("king", "queen", "prince", "princess"):
        if kind not in ids:
            continue
        R = all_R[kind]
        m, uv, img = models[kind]
        cell = (260, 470)
        pxk = cell[1] * 0.9 / 42.0
        strip = Image.new("RGB", (cell[0] * 6, cell[1]), (20, 10, 12))
        for n in range(6):
            pose, vis = anim(R, m.parts, kind, (0, 1, 0), 60.0 + n * 3.0, 0.7, n * math.pi / 3 / (0.6662 * KD[kind]["walk"]["rate"]), 0.6)
            pos, nrm, col, two = texels(visible_parts(m.parts, vis), uv, K, img, None, pose)
            centre = np.array([0.0, 24 - cell[1] * 0.5 / pxk * 0.93, 0.0])
            strip.paste(view(pos, nrm, col, two, 1.5708, 0.05, pxk, cell, K, centre), (n * cell[0], 0))
        strip.save(d / f"walk_strip_{kind}.png")


# ---------------------------------------------------------------------------------------------- main

def main():
    preview_dir = Path(sys.argv[sys.argv.index("--preview") + 1]) if "--preview" in sys.argv else None
    only = sys.argv[sys.argv.index("--only") + 1].split(",") if "--only" in sys.argv else None
    text = (ROOT / "src/main/java/com/mechanical/capital/CourtKind.java").read_text()
    order = re.findall(r'[A-Z_]+\("(\w+)", (?:true|false), (?:true|false)\)', text)
    assert order == list(KD), order
    kinds = only or order
    all_R, models, methods = {}, {}, []
    for kind in order:
        R = solved(kind)
        R.pose_props = [p for p in PROP_NAMES if any(p in sp.get("show", set()) for _, _, sp in R.poses)]
        for rep in R.report:
            if "pulled" in rep or ("error" in rep and float(rep.split("error ")[1]) > 0.3):
                print(f"  {kind}: {rep}")
        m = build(kind, R)
        R.model = m
        uv = pack_any(m)
        img = paint(m.parts, uv, m.size, K)
        out = TEX / f"entity/capital/court_{kind}.png"
        out.parent.mkdir(parents=True, exist_ok=True)
        img.save(out)
        methods.append(java_method(kind, m.parts, uv, m.size))
        models[kind], all_R[kind] = (m, uv, img), R
        print(kind, m.size, len(m.parts), "parts,", sum(len(p["cubes"]) for p in m.parts), "boxes")
    write_java(JAVA / "CapitalCourtGeometry.java", "com.mechanical.client.capital", "CapitalCourtGeometry", "scripts/gen_capital_court.py", methods)
    write_poses(all_R, order)
    for kind, (base, spots) in EGGS.items():
        name = f"capital_{kind}_spawn_egg"
        G.egg(base, spots, TEX / f"item/{name}.png")
        (A / f"items/{name}.json").write_text('{\n  "model": {\n    "type": "minecraft:model",\n    "model": "mechanical:item/' + name + '"\n  }\n}\n', encoding="utf-8")
        (A / f"models/item/{name}.json").write_text('{\n  "parent": "minecraft:item/generated",\n  "textures": {\n    "layer0": "mechanical:item/' + name + '"\n  }\n}\n', encoding="utf-8")
    write_lang(order)
    if preview_dir:
        preview_dir.mkdir(parents=True, exist_ok=True)
        previews(preview_dir, all_R, models, kinds)


if __name__ == "__main__":
    main()
