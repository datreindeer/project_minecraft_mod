"""The Capital's workers (capital/CapitalWorker.java): people with jobs doing visible work. One script writes everything:
- client/capital/CapitalWorkerGeometry.java: one LayerDefinition per job and gender (18 jobs x male/female): a jointed body
  (torso that leans from the hips, head, upper arm + forearm so the elbows bend, legs, a skirt on the women), hair volumes,
  the job's hat, apron and tools as boxes fixed to the hands (tool_r / tool_l) or the belly (aux).
- client/capital/CapitalWorkerPoses.java: per gender, job and mode (0 break, 1 carrying on the move, 2 work loop) keyframes
  (duration, both arms' joints, lean, bob, head, tool wrist, aux) that the model plays. The arms are solved here by a two-bone
  IK from hand targets, so hands close on the work (the anvil, the dough bowl, the page) in every key frame.
- textures/entity/capital/worker/<job>_<m|f>_<n>.png (n = 0..5 skins: face, hair, skin tone, clothes, age differ) and the egg.
- --preview <dir>: sheets per job (both genders, all skins), work-pose strips, face close-ups and a montage of every job.
Run: python scripts/gen_capital_workers.py   (add --preview <dir>, --only <job> to limit the previews)
"""
import math
import re
import sys
from types import SimpleNamespace as NS
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

from box_paint import Model, h, java_method, lerp, pack, paint, shade, write_java
from critter_paint import mv, rot_matrix, mm, world

ROOT = Path(__file__).resolve().parent.parent
A = ROOT / "src/main/resources/assets/mechanical"
TEX = A / "textures"
JAVA = ROOT / "src/main/java/com/mechanical/client/capital"
K = 2  # texels per model unit
SKINS_PER = 5  # skins per job and gender
GENDERS = ("m", "f")


def at(ramp, f):
    f = max(0.0, min(1.0, f))
    return ramp[min(len(ramp) - 1, int(f * (len(ramp) - 1) + 0.5))]


def ramp(base, n=6):
    """A ramp of n tones from dark to light around a base colour."""
    fs = [0.42, 0.60, 0.80, 1.0, 1.18, 1.38][:n] if n == 6 else [0.5, 0.75, 1.0, 1.25, 1.5][:n]
    return [shade(base, f) for f in fs]


def light(q, lo=0.78):
    return {"top": 1.0, "front": 0.94, "back": 0.86, "left": lo, "right": lo, "bottom": 0.6}[q.face]


# ------------------------------------------------------------------------------------------------ colours
C = dict(white=(226, 220, 205), cream=(212, 198, 160), flax=(188, 168, 118), tan=(168, 134, 92), brown=(112, 80, 52), dbrown=(72, 50, 36),
         grey=(120, 120, 126), charcoal=(58, 58, 64), slate=(76, 88, 104), blue=(62, 92, 144), navy=(38, 52, 94), sky=(104, 140, 178),
         green=(72, 112, 66), olive=(104, 112, 62), moss=(72, 88, 52), red=(152, 54, 50), rust=(164, 88, 46), mustard=(192, 152, 54),
         purple=(98, 62, 112), plum=(84, 44, 72), teal=(52, 112, 114), rose=(176, 96, 100), oat=(200, 180, 140), black=(34, 32, 36),
         yellow=(214, 178, 56), crimson=(120, 28, 40), sand=(190, 166, 120), leather=(96, 64, 40), bark=(82, 62, 44))
TONES = [(236, 196, 164), (222, 176, 140), (200, 150, 108), (170, 118, 80), (130, 86, 58), (92, 58, 40)]  # pale .. dark
HAIRS = {"copper": (142, 84, 54), "ash": (128, 114, 100), "black": (30, 26, 28), "dark": (54, 38, 30), "brown": (96, 64, 40), "chestnut": (120, 72, 40), "auburn": (112, 62, 44), "blond": (170, 138, 90),
         "fair": (188, 164, 118), "grey": (134, 132, 134), "white": (186, 183, 180), "ginger": (138, 78, 46)}
EYES = [(84, 108, 150), (92, 62, 36), (70, 108, 80), (110, 110, 104), (60, 44, 32), (96, 120, 130)]
LEATHER = ramp(C["leather"])
WOOD = ramp((120, 84, 52))
DWOOD = ramp((84, 58, 38))
IRON = ramp((92, 96, 108))
STEEL = ramp((150, 156, 170))
BRASS = ramp((190, 150, 60))
STRAW = ramp((166, 144, 94))
ROPE = ramp((176, 150, 100))
LINEN = ramp(C["white"])
PAPER = ramp((230, 218, 184))
STONE = ramp((150, 148, 142))
CLAY = ramp((170, 96, 62))
DOUGH = ramp((228, 206, 160))
BREAD = ramp((178, 112, 52))
MEAT = ramp((170, 56, 60))
FISH = ramp((150, 168, 178))
GLASS = ramp((120, 170, 160))
EMBER = ramp((220, 96, 28))
COAL = ramp((46, 44, 48))
INK = ramp((24, 26, 40))
FEATHER = ramp((196, 60, 52))

# ------------------------------------------------------------------------------------------------ variants

HAIR_STYLES_M = ["short", "cropped", "curly", "tail", "shaved", "long", "bald"]
HAIR_STYLES_F = ["long", "bun", "curly", "braid", "tail", "short", "scarf"]


def variant(job, gi, idx):
    """The skin's parameters: deterministic, and different from its siblings in face, hair, tone, clothes and age."""
    jn = JOB_INDEX[job.id]
    rng = np.random.default_rng(jn * 7919 + gi * 104729 + idx * 1299709 + 11)
    tone = TONES[(idx * 5 + jn * 2 + gi * 3 + int(rng.integers(0, 2))) % 6]
    age = 2 if (idx + jn + gi) % 5 == 3 else 1 if (idx + jn + gi) % 5 == 1 else 0  # one skin in five is an elder, one a little weathered
    styles = HAIR_STYLES_M if gi == 0 else HAIR_STYLES_F
    style = styles[(idx + jn * 2 + gi) % 7]
    if style == "scarf" and job.hat_always:
        style = "long"
    names = ["black", "dark", "brown", "chestnut", "auburn", "blond", "fair", "ginger", "copper", "ash"]
    hname = names[(idx * 3 + jn * 5 + gi * 2 + int(rng.integers(0, 3))) % 10]
    if age == 2:
        hname = ["grey", "white"][(idx + jn) % 2]
    pal = job.palettes[(idx + gi * 2) % len(job.palettes)]
    s = NS(job=job, gender=gi, idx=idx, tone=tone, age=age, hair_style=style, hair=HAIRS[hname], grey=0.0, scarf=style == "scarf",
           eye=EYES[(idx * 2 + jn + gi) % 6], pal=pal)
    s.freckles = idx in (2, 5) and tone[0] > 200 and gi == 1 or idx == 3 and tone[0] > 210
    s.beard = "none"
    s.stache = False
    s.stubble = False
    if gi == 0:
        s.beard = ["none", "short", "none", "full", "none", "short"][(idx + jn) % 6]
        s.stache = [False, False, True, True, False, True][(idx + jn * 3) % 6] and s.beard != "full"
        s.stubble = s.beard == "none" and (idx + jn) % 3 == 0
        if style == "bald" and s.beard == "none":
            s.beard = "short"
        if age == 0 and s.beard == "full":
            s.beard = "short"
    s.expr = ["smile", "grin", "focus", "content", "smirk", "grumpy"][(idx + jn * 2 + gi * 3) % 6]
    s.scar = idx == 4 and gi == 0 and jn % 3 == 0
    s.glasses = job.glasses and idx % 2 == 1
    s.shirt = C[pal["shirt"]]
    s.trousers = C[pal["trousers"]]
    s.apron = C[pal["apron"]] if pal.get("apron") else None
    s.hat_c = C[pal["hat"]]
    s.accent = C[pal["accent"]]
    s.boots = C["dbrown"] if idx % 2 == 0 else C["brown"]
    s.hat_on = job.hat_always or (idx not in (1, 4) and style != "scarf")  # most wear it, a couple go bare-headed or in a headscarf
    s.skirt = gi == 1 and ((idx + jn) % 3 != 2)
    s.rolled = job.rolled
    s.gloves = job.gloves and idx % 3 != 2
    s.soot = job.soot * (0.6 + 0.2 * (idx % 3))
    s.flour = job.flour
    s.sk = lambda d=0.0, t=tone: shade(t, 1.0 + d)
    fr = {"short": (3, 7, 6, 9), "cropped": (2, 4, 3, 6), "long": (3, 10, 8, 16), "bun": (3, 6, 6, 8), "tail": (3, 6, 5, 9), "braid": (3, 8, 7, 12),
          "curly": (3, 7, 6, 9), "shaved": (1, 3, 2, 4), "scarf": (0, 0, 0, 0), "bald": (0, 0, 0, 0)}[style]
    s.fringe, s.sb, s.side, s.back = fr
    s.hairr = ramp(s.hair, 5)
    s.greyr = s.hairr
    return s


# ------------------------------------------------------------------------------------------------ painting

def hair_px(q, S, base=0.62):
    """Hair: wavy locks that shift every few rows (front to back on top), curls as uneven clumps, shaved as a stubble. Pale hair is quieter."""
    if S.hair_style == "shaved":
        return lerp(S.sk(-0.04), at(S.hairr, 0.2), 0.4 + 0.35 * h(q.i, q.j, 23))  # stubble
    c = S.hairr[2]
    soft = 0.65 if sum(c) > 330 else 1.0
    if S.hair_style == "curly":
        v = (h((q.i + q.j // 2 % 2) // 2, q.j // 2, 21) - 0.5) * 0.34 - (0.07 if q.j % 2 else 0.0)
    elif q.face == "top":
        v = (0.08, 0.02, -0.03, -0.11, 0.05, -0.05)[(q.j + q.i // 5) % 6]
    else:
        v = (0.10, 0.03, -0.02, -0.14, 0.05, -0.06)[(q.i + q.j // 4) % 6]
    f = 1.0 + (base - 0.62) * 0.8 + v * soft + (0.06 if q.face == "top" else -0.2 if q.face == "bottom" else 0.0)
    return shade(c, f)


RAG = (0, 1, 3, 2, 0, 2, 4, 1)  # texels cut from the lower edge, column by column


def ragged(q, deep=1.0, off=0):
    """True where a hanging piece of hair is cut away, so that it ends in locks and not in a straight edge."""
    return q.face == "bottom" or q.face != "top" and q.j >= q.fh - int(RAG[(q.i + off) % 8] * deep)


def covered(m, S):
    """Is the crown of the head under a hat, hood, veil or helm (then the loose locks and bald crown stay away)?"""
    bare = ("face", "hair", "scalp", "ear", "horseshoe", "beard", "scarf", "skin", "mouth")
    return S.scarf or any(c["box"][1] <= -8.25 and (S.hat_on if c["mname"].startswith("hat") else not c["mname"].startswith(bare))
                          for c in m.by["head"]["cubes"])


def face_px(q, S):
    """The head's texels (16 x 16 a face): hair, brows, eyes, nose, mouth; per skin freckles, lines, stubble, glasses, a scar."""
    sk = S.sk
    i, j, fc = q.i, q.j, q.face
    fem = S.gender == 1
    if fc == "top":
        return hair_px(q, S, 0.75) if S.hair_style != "bald" else sk(-0.04)
    if fc == "bottom":
        return sk(-0.3)
    if fc == "back":
        if S.hair_style == "bald" and 5 <= j <= 11 - (i % 3 == 0):
            return hair_px(q, S, 0.6)
        return hair_px(q, S, 0.55 + 0.2 * (1 - j / 16)) if j < S.back else sk(-0.25 if S.hair_style != "bald" else -0.1)
    if fc in ("left", "right"):
        z = q.z
        if S.hair_style == "bald" and 6 <= j <= 10 and z > 1.5 - (j % 2):
            return hair_px(q, S, 0.6)
        if S.beard == "full" and j >= 9 and z < 0.5:
            return hair_px(q, S, 0.5)
        if j < S.side and z > -3.2:
            return hair_px(q, S, 0.6)
        if j < S.sb and z <= -3.2:
            return hair_px(q, S, 0.5)
        if 8 <= j <= 11 and -0.5 <= z <= 1.5:
            return sk(-0.32 if (j in (8, 11) or z < -0.25) else -0.18)  # the ear
        return sk(-0.08)
    # the front: level or lifted brows, a clear skin row, bright eyes with a highlight, a mouth whose corners never droop
    fr = S.fringe + (1 if (i % 3 == 0 and 0 < S.fringe <= 2) else 0)
    if fem and S.hair_style in ("long", "braid") and S.fringe and i < 5:
        fr = max(fr, 3)  # a side-swept fringe
    if j < fr or ((i in (0, 1, 14, 15)) and j < S.sb):
        return hair_px(q, S, 0.72 - 0.04 * j)
    px = None
    ex = S.expr
    old = S.age == 2
    hr = S.greyr if S.grey > 0.5 else S.hairr
    lip = (178, 86, 92) if fem else (150, 82, 76)
    dark = (96, 44, 46)
    eye_l, eye_r = 3 <= i <= 5, 10 <= i <= 12
    # brows (row 4): level; the inner ends dip a row when concentrating or gruff, never rise
    inner = i in (6, 9)
    bl, br = (4 if fem else 3) <= i <= 6, 9 <= i <= (11 if fem else 12)
    if (bl or br) and j == 4:
        px = at(hr, 0.3)
    elif inner and j == 5 and ex in ("focus", "grumpy"):
        px = at(hr, 0.3)
    elif (bl or br) and j == 3 and ex == "grumpy" and not fem and i in (4, 5, 10, 11):
        px = at(hr, 0.3)
    # lashes (women): a flick at each outer corner
    if fem and j == 5 and i in (3, 12):
        px = (34, 26, 30)
    # eyes: two rows, white outer, an iris with a highlight, a dark inner pupil
    if (eye_l or eye_r) and j in (6, 7):
        k = i - 3 if eye_l else 12 - i
        if j == 6:
            px = (240, 238, 240) if k == 0 else (252, 252, 252) if k == 1 else (22, 18, 24)
            if k == 1:
                px = lerp(S.eye, (255, 255, 255), 0.75)
        else:
            px = (214, 212, 216) if k == 0 else S.eye if k == 1 else (22, 18, 24)
        if ex in ("smile", "grin") and j == 7:
            px = lerp(px, sk(-0.06), 0.35)  # cheeks push the lower lid up
    if (eye_l or eye_r) and j == 8 and (old or S.idx % 3 == 2) and i in (3, 4, 11, 12):
        px = sk(-0.14)  # bags under the eyes
    if j == 8 and i in (7, 8):
        px = sk(0.08)
    elif j == 9 and i in (7, 8):
        px = sk(0.14)
    elif j == 10 and i in (6, 9):
        px = sk(-0.1)
    elif j == 10 and i in (7, 8):
        px = sk(-0.24)  # under the nose
    if px is None and j in (9, 10) and i in (3, 4, 11, 12) and ex in ("smile", "grin", "content"):
        px = lerp(sk(), (226, 112, 108), 0.30 if fem else 0.18)  # a flush of cheek
    if px is None and S.stache and ((j == 10 and 5 <= i <= 10 and i not in (7, 8)) or (j == 11 and 4 <= i <= 11)):
        px = hair_px(q, S, 0.5 if j == 11 else 0.6)
    if px is None and S.beard != "none" and ((j >= 10 and (i <= 3 or i >= 12)) or j >= 13 or (j == 12 and (i <= 5 or i >= 10)) or (j == 11 and (i <= 3 or i >= 12))):
        px = hair_px(q, S, 0.52 - 0.03 * (j - 10))
        if S.beard == "short":
            px = lerp(sk(-0.1), px, 0.5 if j < 12 else 0.68 if j < 14 else 0.82)  # thin on the cheeks, thick on the chin
    if px is None and S.stubble and j >= 11 and (i * 5 + j * 3) % 7 == 0:
        px = lerp(sk(), at(S.hairr, 0.4), 0.22)
    # the mouth, over any beard
    teeth = (244, 240, 232)
    mouth = {
        "smile": {(5, 11): dark, (10, 11): dark, (6, 12): lip, (7, 12): lip, (8, 12): lip, (9, 12): lip},
        "grin": {(4, 11): dark, (11, 11): dark, (5, 12): dark, (10, 12): dark, (6, 11): lip, (7, 11): lip, (8, 11): lip, (9, 11): lip,
                 (6, 12): teeth, (7, 12): teeth, (8, 12): teeth, (9, 12): teeth, (6, 13): lip, (7, 13): lip, (8, 13): lip, (9, 13): lip},
        "content": {(5, 12): dark, (10, 12): dark, (6, 12): lip, (9, 12): lip, (7, 13): lip, (8, 13): lip},
        "focus": {(6, 12): lip, (7, 12): lip, (8, 12): lip, (9, 12): lip},
        "smirk": {(6, 12): lip, (7, 12): lip, (8, 12): lip, (9, 12): lip, (10, 11): dark, (10, 12): dark},
        "grumpy": {(5, 12): dark, (6, 12): lip, (7, 12): lip, (8, 12): lip, (9, 12): lip, (10, 12): dark},
    }[ex]
    if (i, j) in mouth:
        px = mouth[(i, j)]
    elif px is None and j == 13 and i in (7, 8) and ex in ("focus", "smirk", "grumpy") and S.beard == "none":
        px = sk(-0.1)
    if S.glasses and ((j in (5, 8) and (3 <= i <= 6 or 9 <= i <= 12)) or (j in (6, 7) and i in (3, 6, 9, 12)) or (j == 6 and i in (7, 8))):
        px = (62, 54, 46)
    if px is None and S.freckles and j in (8, 9, 10) and (i, j) in ((2, 9), (4, 10), (6, 9), (9, 10), (11, 9), (13, 10), (5, 9), (12, 10)):
        px = sk(-0.2)
    if px is None and (old or S.age == 1):
        if (j in (10, 11) and i in (3, 12) and old) or (S.age == 1 and j == 7 and i in (2, 13)) or (old and j == 7 and i in (2, 13)):
            px = sk(-0.16)  # laugh lines at the corners of eyes and cheeks
    if S.scar:
        scar = {5: 4, 6: 4, 7: 5, 8: 5, 9: 6, 10: 6}
        if scar.get(j) == i:
            px = (232, 206, 192)
        elif scar.get(j) is not None and abs(scar[j] - i) == 1 and j in range(5, 10):
            px = lerp(sk(), (150, 90, 84), 0.5)
    if S.soot and S.job.id in ("blacksmith", "stonemason", "sweeper", "cleaner", "woodcutter") and (i + j * 2) % 5 == 0 and 4 <= j <= 13 and px is None and h(i, j, 5) < S.soot * 0.7:
        px = shade(sk(), 0.62)
    if S.flour and px is None and (h(i, j, 9) < 0.12 and j < 12):
        px = lerp(sk(), (240, 236, 226), 0.55)
    return px if px is not None else sk(0.12 * (0.5 - j / 16))


def cloth(base, q, f=None, weave=True, fold=True, lo=0.78):
    """A woven cloth: a faint weave, vertical folds, light from above."""
    f = light(q, lo) if f is None else f
    v = f
    if weave and (q.i + q.j) % 2 == 0:
        v *= 1.04
    elif weave:
        v *= 0.97
    if fold and q.face in ("front", "back") and (q.i // 2) % 4 == 1:
        v *= 0.92
    return shade(base, v)


def make_painter(S):
    sk = S.sk
    fem = S.gender == 1
    job = S.job
    bh = BODY[S.gender]["bh"]

    def torso(q):
        t = q.y + bh  # px below the shoulders' top
        v = bh - t
        shirt = S.shirt
        fc = q.face
        if v < 2.0 and fc not in ("top", "bottom"):  # the belt
            if fc == "front" and abs(q.x) < 0.75:
                return shade(C["mustard"], 1.0) if v < 1.0 else at(BRASS, 0.7)
            return shade(S.accent if job.sash else C["dbrown"], 0.8 + 0.2 * light(q))
        if fc == "front" and t < 1.5 and abs(q.x) < 1.8:
            return sk(-0.1 - 0.1 * (t / 1.5))  # the neck opening
        if fc == "top":
            return shade(shirt, 0.95)
        if fc == "bottom":
            return shade(S.trousers, 0.5)
        style = job.shirt_style
        if style == "jerkin" and fc == "front":
            if abs(q.x) < 0.6 and q.j % 2 == 0:
                return at(LEATHER, 0.15)
            if t < 1.5 or abs(q.x) < 0.6:
                return cloth(S.accent, q)
            return at(ramp(S.accent), 0.62 * light(q) + 0.14)
        if style == "jerkin" and fc in ("left", "right", "back"):
            return at(ramp(S.accent), 0.58 * light(q) + 0.12)
        if style == "stripes" and fc in ("front", "back", "left", "right") and (q.j // 2) % 3 == 0:
            return cloth(shade(S.accent, 1.0), q)
        if style == "vest" and fc == "front":
            if abs(q.x) < 0.5:
                return at(LEATHER, 0.1)
            if abs(q.x) > 2.0:
                return cloth(shirt, q)
            return cloth(S.accent, q)
        if style == "vest" and fc == "back":
            return cloth(S.accent, q)
        px = cloth(shirt, q)
        if S.flour and h(q.i, q.j, 4) < 0.1:
            px = lerp(px, (240, 236, 228), 0.6)
        if S.soot and h(q.i, q.j, 3) < 0.08 * S.soot * 3:
            px = shade(px, 0.7)
        return px

    def bust(q):
        return cloth(S.shirt, q, fold=False)

    def sleeve(q, forearm):
        y = q.y
        fc = q.face
        if forearm:
            ln = BODY[S.gender]["b"] - 1.0  # the forearm ends at the wrist; the hand is its own part
            if S.rolled:
                if y < 1.25:
                    return cloth(shade(S.shirt, 1.12), q, weave=False)  # the rolled cuff
                px = shade(sk(-0.02), light(q, 0.85))
                if S.soot and h(q.i, q.j, 6) < S.soot * 0.5:
                    px = shade(px, 0.55)
                return px
            if y > ln - 1.75:
                return shade(S.accent if job.cuffs else S.shirt, 0.7 + 0.3 * light(q))
            px = cloth(S.shirt, q)
            if S.flour and h(q.i, q.j, 7) < 0.12:
                px = lerp(px, (240, 236, 228), 0.6)
            return px
        if S.job.sleeveless and y > 0.5:
            return shade(sk(-0.02), light(q, 0.85)) if y < 4.5 else cloth(S.shirt, q)
        if fc == "top":
            return cloth(S.shirt, q, f=0.9, weave=False)
        return cloth(S.shirt, q)

    def hand(q):
        if S.gloves:
            if q.y < 0.5 and q.face != "top":
                return shade(C["leather"], 0.55 + 0.25 * light(q))  # the cuff of the glove
            return shade(C["leather"], 0.7 + 0.3 * light(q))
        if q.face == "front" and q.j == 3:
            return sk(-0.2)  # the fingers' gap
        if q.y < 0.5 and q.face != "top":
            return sk(-0.12)
        return shade(sk(), light(q, 0.85))

    def leg(q, off=0.0):
        ln = BODY[S.gender]["l"]
        y = q.y + off
        fc = q.face
        boot = ln - 4.0
        if y > boot:
            if y < boot + 1.0 and fc != "bottom":
                return shade(S.boots, 1.4 * light(q))  # the boot's cuff
            if fc == "bottom":
                return shade(C["black"], 0.9)
            return shade(S.boots, light(q, 0.8))
        if S.skirt:
            base = (222, 214, 196) if S.idx % 2 == 0 else C["grey"]  # stockings
            return cloth(base, q, weave=True)
        if fc == "front" and 4 <= y < 7 and abs(q.x) < 1.2 and job.patches:
            return cloth(shade(S.accent, 0.9), q)
        px = cloth(S.trousers, q)
        if S.flour and h(q.i, q.j, 8) < 0.08:
            px = lerp(px, (240, 236, 228), 0.6)
        return px

    def skirt(q):
        if not S.skirt:
            return None
        fc = q.face
        if fc == "top":
            return None
        if q.y > q.box[1] + q.box[4] - 1.0 and fc != "bottom":
            return shade(S.accent, 0.7 + 0.35 * light(q))
        px = cloth(S.trousers, q, lo=0.74)
        return px

    def apron(q):
        if S.apron is None:
            return None
        fc = q.face
        edge = q.i == 0 or q.i == q.fw - 1
        low = q.key == "apron_low"
        if low and fc == "front" and q.j == q.fh - 1:
            return shade(S.apron, 0.62)  # the hem
        if fc in ("front",):
            if q.j == 0 and not low:
                return shade(S.apron, 0.7)
            if edge:
                return shade(S.apron, 0.78)
            if job.apron_pocket and 5 <= q.j <= 8 and 2 <= q.i <= q.fw - 3:
                return shade(S.apron, 0.88 if q.j > 5 else 1.1)
            px = cloth(S.apron, q, weave=job.apron_cloth, fold=True)
            if job.apron_stain and h(q.i, q.j, 11) < 0.07:
                px = shade(px, 0.7)
            if S.flour and h(q.i, q.j, 14) < 0.12:
                px = lerp(px, (244, 240, 232), 0.5)
            return px
        return shade(S.apron, 0.65 * light(q))

    def hair(q):
        st = S.hair_style
        k = q.key
        under = getattr(S, "covered", S.hat_on or S.scarf)
        if st == "shaved":
            return None  # the stubble is on the head itself
        if st == "bald":
            return None  # the horseshoe is painted on the head itself
        if st == "scarf" and k not in ("hair_cap", "hair_back"):
            return None
        if k in ("hair_top", "hair_lock_a", "hair_lock_b"):
            if under or st == "cropped" and (k != "hair_top" or "monk" in S.job.id):
                return None
            if k != "hair_top" and ragged(q, 1.0, 0 if k.endswith("a") else 3):
                return None
            if k == "hair_top" and q.face == "top" and q.i == q.fw // 2 - 3:
                return hair_px(q, S, 0.36)  # the parting
            return hair_px(q, S, 0.74 if k == "hair_top" else 0.68 - 0.03 * q.j)
        if k.startswith("hair_curl"):
            if st != "curly" or under and k != "hair_curl_back":
                return None
            if k in ("hair_curl", "hair_curl_back", "hair_curl_r", "hair_curl_l") and ragged(q, 0.5, 2):
                return None
            return hair_px(q, S, 0.72 if k == "hair_curl_top" else 0.64)
        if k.startswith("hair_long"):
            if st != "long" or under and k == "hair_long2" or k in ("hair_long_tip", "hair_long2") and ragged(q, 1.0, 5 if k == "hair_long2" else 0):
                return None
            if q.face in ("left", "right") and k == "hair_long_low" and q.j > q.fh - 2 - q.i % 3:
                return None
            return hair_px(q, S, {"hair_long2": 0.74 - 0.014 * q.j, "hair_long": 0.52, "hair_long_low": 0.6 - 0.012 * q.j, "hair_long_tip": 0.5}[k])
        if k.startswith("hair_front"):
            if st != "long" or ragged(q, 1.0, 1 if k.endswith("r") else 6):
                return None
            return hair_px(q, S, 0.64)
        if k.startswith("hair_side"):
            if st not in ("long", "braid", "bun") or ragged(q, 0.6, 2):
                return None
            if q.face in ("left", "right"):
                front = q.z - q.box[2]  # units back from the front edge
                if q.y > -3.5 + front * 1.4 or front < 1.0 and q.y > -5.5:
                    return None  # swept back off the cheek: a curved edge, not a rectangle
                return hair_px(q, S, 0.7 if -6.5 < q.y < -5.0 else 0.55 - 0.02 * max(0.0, q.y + 4.0))
            return hair_px(q, S, 0.55)
        if k.startswith("hair_bun"):
            if st != "bun" or under:
                return None
            return hair_px(q, S, 0.38 if k == "hair_bun_band" else 0.78 if k == "hair_bun_top" else 0.66 - 0.12 * (q.j % 3 == 2))
        if k == "hair_nape":
            return hair_px(q, S, 0.62 - 0.14 * (q.j % 3 == 2)) if st == "bun" and under else None
        if k == "hair_tail":
            return hair_px(q, S, 0.55) if st == "tail" and not ragged(q, 0.8) else None
        if k.startswith("hair_braid"):
            if st != "braid":
                return None
            if k == "hair_braid_tie":
                return shade(S.accent, 0.8 + 0.3 * light(q))
            return hair_px(q, S, 0.76 if (q.j + abs(q.i - q.fw // 2)) % 4 < 2 else 0.4)  # the plait's chevrons
        if k == "hair_tie":
            return shade(S.accent, 0.7 + 0.3 * light(q)) if st == "tail" else None
        if k == "hair_back" and st in ("cropped",):
            return None
        if k == "hair_back" and ragged(q, 0.5, 4):
            return None
        return hair_px(q, S, 0.62)

    def beard(q):
        k = q.key
        if k == "stache":
            if not S.stache or q.face == "top" or q.face == "front" and (q.j == 0 and not 3 <= q.i <= 6 or q.j and q.i not in (1, 2, 7, 8)):
                return None  # drooping ends, the lips stay free
            return hair_px(q, S, 0.48 - 0.06 * q.j)
        if S.beard == "none" or k == "beard" and S.beard != "full":
            return None
        if k == "beard":
            side = min(q.i, q.fw - 1 - q.i)
            if q.face in ("front", "back"):
                if q.j < 2 and 4 <= q.i <= q.fw - 5 or q.j == 2 and 5 <= q.i <= q.fw - 6:
                    return None  # the mouth shows
                if side < (0, 0, 0, 0, 1, 2, 4)[min(q.j, 6)] or q.j == q.fh - 1 and q.i % 3 == 0:
                    return None  # a rounded, uneven lower edge
                if q.j == 2 and 3 <= q.i <= q.fw - 4 or q.j == 3 and 5 <= q.i <= q.fw - 6:
                    return hair_px(q, S, 0.3)  # shadow under the lip
            elif q.face == "bottom" and (side < 4 or q.j > 0):
                return None
            elif q.face in ("left", "right") and q.j > 3:
                return None
            return hair_px(q, S, 0.62 - 0.04 * q.j)
        return hair_px(q, S, 0.55)

    def hat_col(q, base=None, tex=True):
        b = base or S.hat_c
        return cloth(b, q, weave=tex, fold=False)

    def crease(px, q):
        """What keeps a hat from reading as a box: a turned hem, a soft crown, slanting folds."""
        if q.face == "top":
            return shade(px, 0.86) if q.i in (0, q.fw - 1) or q.j in (0, q.fh - 1) else px
        if q.face != "bottom" and q.fh > 1 and q.j == q.fh - 1:
            return shade(px, 0.76)
        if q.face != "bottom" and (q.i + q.j * 2) % 11 == 0:
            return shade(px, 0.86)
        return px

    def colour(mat, q):
        fc = q.face
        if mat == "face":
            return face_px(q, S)
        if mat == "hair":
            return hair(q)
        if mat == "beard":
            return beard(q)
        if mat == "torso":
            return torso(q)
        if mat == "bust":
            return bust(q)
        if mat == "arm":
            return sleeve(q, False)
        if mat == "fore":
            return sleeve(q, True)
        if mat == "leg":
            return leg(q)
        if mat == "shin":
            return leg(q, math.floor(BODY[S.gender]["l"]) / 2)
        if mat == "hand":
            return hand(q)
        if mat == "skirt":
            return skirt(q)
        if mat == "apron":
            return apron(q)
        if mat == "skin":
            return shade(sk(), light(q, 0.85))
        if mat in ("scalp", "ear", "horseshoe"):
            st = S.hair_style
            under = getattr(S, "covered", S.hat_on or S.scarf)
            if mat == "ear":
                return shade(sk(-0.08 if q.face in ("left", "right") and 0 < q.i < q.fw - 1 and q.j > 0 else 0.0), light(q, 0.85)) if st in ("bald", "shaved", "cropped") else None
            if mat == "horseshoe":
                cut = q.face == "top" or ragged(q, 0.5, 3) or q.j == 0 and q.i % 3 == 0
                return hair_px(q, S, 0.6 - 0.03 * q.j) if st == "bald" and not cut else None
            if st not in ("bald", "shaved") or under or q.face == "bottom":
                return None
            if st == "shaved":
                return shade(hair_px(q, S), light(q, 0.9))
            return shade(sk(0.04 if q.face == "top" else -0.02), light(q, 0.85))
        # ---- hats
        if mat.startswith("hat"):
            if not S.hat_on:
                return None
            if mat == "hat":
                return crease(hat_col(q), q)
            if mat == "hat2":
                return crease(hat_col(q, S.accent), q)
            if mat == "hat_white":
                px = cloth(C["white"], q, weave=True, fold=False)
                if q.face not in ("top", "bottom") and q.i % 4 == 3:
                    px = shade(px, 0.86)  # pleats
                return crease(px, q)
            if mat == "hat_straw":
                v = 0.5 + 0.25 * light(q) + (0.12 if (q.i + q.j) % 4 < 2 else -0.06)
                if q.key == "hat_brim" and q.face in ("top", "bottom"):
                    ring = min(q.i, q.fw - 1 - q.i, q.j, q.fh - 1 - q.j)
                    v += -0.22 if ring == 0 or ring % 3 == 2 else 0.0  # the plaited rings
                return crease(at(STRAW, v), q)
            if mat == "hat_felt":
                px = hat_col(q, shade(S.hat_c, 0.85))
                if q.key == "hat_crown2" and q.face == "top" and abs(q.i - q.fw // 2) < 2 and 1 < q.j < q.fh - 2:
                    px = shade(px, 0.76)  # the dent in the crown
                return crease(px, q)
            if mat == "hat_band":
                return shade(C["dbrown"], 0.8 + 0.3 * light(q))
            if mat == "hat_oil":
                return crease(shade((164, 136, 62), 0.62 + 0.4 * light(q)), q)
            if mat == "hat_feather":
                return at(FEATHER, 0.3 + 0.55 * light(q) + (0.2 if q.i == 0 else 0))
            if mat == "hat_soot":
                return shade(S.hat_c, 0.5 + 0.4 * light(q))
        # ---- props
        f = light(q, 0.8)
        lit = lambda r, a=0.3, b=0.7: at(r, a + b * f)
        if mat == "wood":
            base = 0.42 + (0.22 if q.i == 0 else -0.1 if q.i == q.fw - 1 else 0.0)
            return at(WOOD, base + (0.25 if h(q.i, q.j, 12) > 0.84 else 0) - (0.22 if h(q.i, q.j // 3, 13) > 0.85 else 0) + (f - 0.7) * 0.4)
        if mat == "dwood":
            return at(DWOOD, 0.45 + (f - 0.7) * 0.5 + (0.16 if h(q.i, q.j, 15) > 0.85 else 0) - (0.2 if q.i == q.fw - 1 else 0))
        if mat == "plank":  # a board: grain lines along its length (y), a darker edge
            e = q.i in (0, q.fw - 1)
            return at(WOOD, 0.55 + 0.3 * f - (0.22 if e else 0) + (0.12 if (q.i % 3 == 1) else 0))
        if mat == "iron":
            e = q.i in (0, q.fw - 1) or q.j in (0, q.fh - 1)
            return at(IRON, 0.3 + f * 0.55 + (0.14 if q.j == 0 else 0) - (0.1 if e and q.j != 0 else 0))
        if mat == "steel":
            e = q.i == q.fw - 1 or q.j == q.fh - 1
            return at(STEEL, 0.5 + f * 0.45 - (0.2 if e else 0) + (0.2 if q.i == 0 or q.j == 0 else 0))
        if mat == "blade":
            if q.face in ("front", "back") and q.i == q.fw - 1:
                return at(STEEL, 0.98)
            return at(STEEL, 0.5 + 0.3 * f)
        if mat == "brass":
            return at(BRASS, 0.4 + f * 0.55 - (0.2 if q.j == q.fh - 1 and q.face not in ("top", "bottom") else 0))
        if mat == "leather":
            return at(LEATHER, 0.25 + (0.5 if q.j % 3 == 0 else 0.0) + f * 0.2)
        if mat == "rope":
            return at(ROPE, 0.45 + 0.35 * f + (0.15 if (q.i + q.j) % 2 == 0 else -0.1))
        if mat == "straw":
            return at(STRAW, 0.5 + 0.4 * f + (0.1 if (q.i + q.j) % 3 == 0 else 0))
        if mat == "paper":
            return at(PAPER, 0.6 + 0.35 * f - (0.12 if q.j % 4 == 3 else 0))
        if mat == "page":  # a page with lines of writing on the front face
            if q.face in ("front", "back") and q.j % 2 == 1 and 1 <= q.i < q.fw - 1 and (q.i + q.j) % 5 != 0:
                return at(INK, 0.35)
            return at(PAPER, 0.6 + 0.3 * f)
        if mat == "ink":
            return at(INK, 0.3 + 0.4 * f)
        if mat == "stone":
            return at(STONE, 0.4 + f * 0.5 + (0.15 if h(q.i, q.j, 21) > 0.8 else 0) - (0.15 if h(q.i, q.j, 22) > 0.85 else 0))
        if mat == "stone_worked":
            if q.face == "front" and (q.i % 4 == 0 or q.j % 4 == 0) and q.fw > 3:
                return at(STONE, 0.3)  # chisel marks
            return at(STONE, 0.5 + f * 0.5)
        if mat == "clay":
            return at(CLAY, 0.4 + 0.5 * f + (0.1 if q.j % 3 == 0 else 0))
        if mat == "dough":
            return at(DOUGH, 0.5 + 0.45 * f + (0.08 if (q.i + q.j) % 4 == 0 else 0))
        if mat == "bread":
            return at(BREAD, 0.4 + 0.5 * f + (0.18 if q.face == "top" else 0) - (0.2 if (q.i % 3 == 1 and q.face == "top") else 0))
        if mat == "meat":
            return at(MEAT, 0.35 + 0.55 * f + (0.15 if h(q.i, q.j, 31) > 0.8 else 0))
        if mat == "fish":
            return at(FISH, 0.35 + 0.55 * f + (0.15 if q.j % 2 == 0 else 0))
        if mat == "glass":
            return at(GLASS, 0.4 + 0.5 * f)
        if mat == "ember":
            return at(EMBER, 0.65 + 0.35 * f + (0.15 if h(q.i, q.j, 41) > 0.6 else 0))
        if mat == "coal":
            return at(COAL, 0.3 + 0.5 * f + (0.12 if h(q.i, q.j, 43) > 0.85 else 0))
        if mat == "net":  # mesh: a dark lattice, transparent holes
            if q.face in ("top", "bottom", "left", "right") or (q.i + q.j) % 6 == 0 or (q.i - q.j) % 6 == 0:  # a diamond mesh with open holes
                return at(ROPE, 0.35 + 0.35 * f)
            return None
        if mat == "linen":
            return cloth(C["white"], q)
        if mat == "cloth_a":
            return cloth(S.apron or S.accent, q, weave=True)
        if mat == "cloth_b":
            return cloth(S.accent, q)
        if mat == "cloth_c":
            return cloth(S.hat_c, q)
        if mat == "cloth_s":
            return cloth(S.shirt, q)
        if mat == "bucket":
            if q.face in ("front", "back", "left", "right") and (q.j in (1, q.fh - 2)):
                return at(IRON, 0.35 + 0.4 * f)  # the hoops
            return at(WOOD, 0.4 + 0.4 * f + (0.15 if q.i % 2 == 0 else 0))
        if mat == "water":
            return (66, 114, 176) if f > 0.7 else (54, 98, 160)
        if mat == "crate":
            if q.i in (0, q.fw - 1) or q.j in (0, q.fh - 1):
                return at(DWOOD, 0.4 + 0.4 * f)
            return at(WOOD, 0.45 + 0.3 * f + (0.12 if q.i % 2 == 0 else 0))
        if mat == "barrel":
            if q.j in (1, 2, q.fh - 3, q.fh - 2) and q.face not in ("top", "bottom"):
                return at(IRON, 0.35 + 0.4 * f)
            return at(DWOOD, 0.5 + 0.4 * f + (0.15 if q.i % 2 == 0 else -0.05))
        if mat == "sack":
            return cloth(C["sand"], q, weave=True, fold=True, lo=0.7)
        if mat == "fruit":
            return at(ramp(S.accent if S.idx % 2 else (176, 52, 44)), 0.4 + 0.5 * f)
        if mat == "veg":
            return at(ramp((86, 140, 56)), 0.4 + 0.5 * f)
        if mat == "bristle":
            return at(STRAW, 0.45 + 0.35 * f + (0.18 if q.i % 2 == 0 else -0.12))
        if mat == "flame":
            return at(EMBER, 0.85 + 0.15 * f)
        if mat == "bell":
            return at(BRASS, 0.5 + f * 0.5)
        if mat == "scroll":
            return at(PAPER, 0.7 + 0.25 * f - (0.25 if q.face in ("left", "right") and q.i % 2 == 0 else 0))
        if mat == "herb":
            return at(ramp((84, 124, 60)), 0.35 + 0.5 * f + (0.15 if h(q.i, q.j, 51) > 0.7 else 0))
        if mat == "bowl":
            return at(CLAY, 0.55 + 0.35 * f) if q.face != "top" else at(DOUGH, 0.7 + 0.3 * f)
        if mat == "mortar":
            return at(STONE, 0.45 + 0.5 * f) if q.face != "top" else at(STONE, 0.15)
        if mat == "bark":
            return at(DWOOD, 0.35 + 0.4 * f + (0.2 if q.face in ("front", "back") and q.j == 0 and False else 0)) if q.face in ("left", "right", "top", "bottom") and q.fw > 0 and (q.i + q.j) % 3 else at(WOOD, 0.55 + 0.3 * f)
        if mat == "wax":
            return at(ramp((226, 214, 176)), 0.5 + 0.45 * f)
        if mat == "scarf":
            if not S.scarf or q.key == "scarf_tail" and ragged(q, 0.5):
                return None
            if q.key == "scarf_fold":
                return shade(S.accent if S.accent != S.shirt else S.hat_c, 0.7)
            if q.i % 5 == 0 and q.face != "top":
                return cloth(shade(S.accent, 1.35), q)
            return cloth(S.accent if S.accent != S.shirt else S.hat_c, q)
        if mat == "horse":
            col = [(150, 98, 60), (96, 70, 50), (176, 168, 156), (58, 46, 40), (190, 130, 70)][S.idx % 5]
            return at(ramp(col), 0.45 + 0.3 * f + (0.1 if q.face in ("front", "back") and q.i % 3 == 0 else -0.04 if q.i % 5 == 1 else 0)
                      + (0.12 if h(q.i, q.j, 61) > 0.9 else 0))
        if mat == "mane":
            return at(ramp((40, 32, 30) if S.idx % 5 not in (2,) else (90, 84, 76)), 0.35 + 0.35 * f + (0.15 if q.i % 2 == 0 else 0))
        if mat == "hoof":
            return at(COAL, 0.4 + 0.3 * f)
        if mat == "soil":
            return at(ramp((96, 68, 44)), 0.35 + 0.4 * f + (0.18 if h(q.i, q.j, 71) > 0.8 else 0) - (0.15 if h(q.i, q.j, 72) > 0.85 else 0))
        if mat == "flower":
            col = [(210, 60, 70), (240, 200, 70), (230, 130, 190), (140, 110, 220), (245, 245, 240)][(q.i // 2 + q.j // 2 + S.idx) % 5]
            return shade(col, 0.75 + 0.3 * light(q))
        if mat == "brick":
            if q.face not in ("top", "bottom") and (q.j % 3 == 0 or (q.i + (q.j // 3) * 2) % 4 == 0):
                return at(STONE, 0.28)
            return at(STONE, 0.45 + f * 0.4 + (0.1 if h(q.i, q.j, 81) > 0.8 else 0))
        if mat == "cleaver":
            return at(STEEL, 0.5 + 0.4 * f + (0.2 if q.i == q.fw - 1 else 0))
        raise ValueError(mat)

    return colour


# ------------------------------------------------------------------------------------------------ body geometry

BODY = {0: dict(bw=8, bh=11, l=11, aw=4, a=4.75, b=5.25, hip=2.0, lw=4),
        1: dict(bw=7, bh=10.5, l=10.5, aw=3.5, a=4.5, b=5.0, hip=1.75, lw=3.5)}


def build_body(m, g):
    """body (pivot at the hips; leans), head, arms (upper + forearm + a tool part at the hand), legs, aux, skirt."""
    B = BODY[g]
    bw, bh, L, aw, a, b = B["bw"], B["bh"], B["l"], B["aw"], B["a"], B["b"]
    y0 = 24 - L
    m.part("body", None, (0, y0, 0))
    m.box("body", "torso", -bw / 2, -bh, -2, bw, bh, 4, key="torso")
    if g == 1:
        m.box("body", "bust", -2.75, -bh + 2.0, -3.0, 5.5, 2.5, 1.0, key="bust")
    m.part("head", "body", (0, -bh, 0))
    m.box("head", "face", -4, -8, -4, 8, 8, 8, key="head_face")
    m.box("head", "hair", -4.25, -8.5, -4.25, 8.5, 2.5, 8.5, key="hair_cap")
    m.box("head", "hair", -4.25, -8.25, 3.0, 8.5, 5.5, 1.5, key="hair_back")
    m.box("head", "hair", -4.25, -8.0, 3.35, 8.5, 8, 1.5, key="hair_long")
    m.box("head", "hair", -3.5, 0.0, 2.5, 7.0, 4.5, 2.0, key="hair_long_low")  # turns in to the back, so the side is not one slab
    m.box("head", "hair", -2.5, 4.5, 2.25, 5.0, 2.5, 1.5, key="hair_long_tip")
    m.box("head", "hair", -4.4, -8.0, -2.0, 1.0, 8, 6.0, key="hair_side_r")  # inside the 9 px hats, or they flicker
    m.box("head", "hair", 3.4, -8.0, -2.0, 1.0, 8, 6.0, key="hair_side_l")
    m.box("head", "hair", -2, -10.5, 1.0, 4, 3, 3.5, key="hair_bun")
    m.box("head", "hair", -1.25, -7.5, 4.0, 2.5, 8, 2.0, key="hair_tail")
    m.box("head", "hair", -4.75, -8.75, -4.75, 9.5, 3.5, 9.5, key="hair_curl")
    m.box("head", "hair", -4.25, -8.5, 3.1, 8.5, 6.0, 2.0, key="hair_curl_back")
    for key, x, y, z, w, hh, d in (("hair_top", -3.5, -9.0, -3.0, 7.0, 0.5, 6.5), ("hair_lock_a", -4.5, -8.5, -4.75, 4.0, 3.0, 0.5),
                                   ("hair_lock_b", 0.0, -8.5, -4.75, 4.5, 2.5, 0.5), ("hair_front_r", -4.65, -6.0, -4.5, 1.0, 8.0, 1.0),
                                   ("hair_front_l", 3.65, -6.0, -4.5, 1.0, 8.0, 1.0), ("hair_long2", -3.5, -6.5, 4.75, 7.0, 7.0, 1.5),
                                   ("hair_bun_band", -2.5, -9.25, 0.5, 5.0, 0.5, 4.5), ("hair_bun_top", -1.5, -11.5, 1.5, 3.0, 1.0, 2.5),
                                   ("hair_nape", -2.5, -3.5, 4.0, 5.0, 3.5, 2.0), ("hair_tie", -1.5, -6.0, 3.9, 3.0, 1.0, 2.5),
                                   ("hair_braid_1", -1.5, -4.0, 4.5, 3.0, 3.0, 2.0), ("hair_braid_2", -1.0, -1.0, 4.75, 2.0, 3.0, 1.5),
                                   ("hair_braid_3", -1.5, 2.0, 4.75, 3.0, 3.0, 1.5), ("hair_braid_tie", -1.0, 5.0, 4.75, 2.0, 1.0, 1.5),
                                   ("hair_curl_top", -3.5, -9.5, -3.5, 7.0, 1.0, 7.0), ("hair_curl_r", -5.25, -7.5, -1.5, 1.0, 5.0, 4.5),
                                   ("hair_curl_l", 4.25, -7.5, -1.5, 1.0, 5.0, 4.5)):
        m.box("head", "hair", x, y, z, w, hh, d, key=key)
    m.box("head", "scarf", -3.5, -9.75, -3.5, 7.0, 1.0, 7.5, key="scarf_dome")
    m.box("head", "scarf", -5.0, -7.25, -5.0, 10.0, 1.0, 1.0, key="scarf_fold")
    m.box("head", "scarf", -1.0, 0.0, 5.0, 2.0, 4.0, 1.0, key="scarf_tail")
    m.box("head", "scarf", -4.75, -9.0, -4.75, 9.5, 2.0, 9.5, key="scarf_top")
    m.box("head", "scarf", -4.75, -9.0, 2.75, 9.5, 10.0, 2.0, key="scarf_back")
    m.box("head", "scarf", -4.75, -7.0, -4.75, 1.0, 6.0, 8.0, key="scarf_side_r")
    m.box("head", "scarf", 3.75, -7.0, -4.75, 1.0, 6.0, 8.0, key="scarf_side_l")
    m.box("head", "scarf", -1.5, -3.5, 4.5, 3.0, 3.5, 1.5, key="scarf_knot")
    # a head without hair is still not a cube: a rounded crown, ears, and the ring of hair of a bald man
    m.box("head", "scalp", -3.0, -8.5, -2.5, 6.0, 0.5, 5.0, key="scalp_a")
    for key, x in (("ear_r", -4.5), ("ear_l", 4.0)):
        m.box("head", "ear", x, -5.0, -0.5, 0.5, 2.0, 1.5, key=key)
    for key, x in (("horseshoe_r", -4.5), ("horseshoe_l", 4.0)):
        m.box("head", "horseshoe", x, -5.5, 1.0, 0.5, 4.0, 3.5, key=key)
    m.box("head", "horseshoe", -4.0, -5.5, 4.0, 8.0, 5.0, 0.5, key="horseshoe_back")
    m.box("head", "beard", -3.5, -2.5, -4.5, 7, 3.5, 0.75, key="beard")
    m.box("head", "beard", -2.5, -3.25, -4.5, 5, 1, 0.5, key="stache")
    for side, nm in ((-1, "right"), (1, "left")):
        m.part(f"{nm}_arm", "body", (side * (bw / 2 + aw / 2), -bh + 2, 0))
        x0 = -aw / 2
        m.box(f"{nm}_arm", "arm", x0, -2, -2 if g == 0 else -1.75, aw, a + 2.5, 4 if g == 0 else 3.5, key=f"{nm}_arm", mirror=False)
        m.part(f"{nm}_fore", f"{nm}_arm", (0, a, 0))
        fw = aw - 0.5
        m.box(f"{nm}_fore", "fore", -fw / 2, -0.5, -(fw / 2), fw, b - 0.5, fw, key=f"{nm}_fore")
        m.part(f"{nm}_hand", f"{nm}_fore", (0, b - 1.0, 0))
        hw = aw - 1.0
        m.box(f"{nm}_hand", "hand", -hw / 2, -0.5, -hw / 2, hw, 2.5, hw, key=f"{nm}_hand")
        m.part(f"tool_{nm[0]}", f"{nm}_hand", (0, 0.75, 0), (0, 0, 0))
    for side, nm in ((-1, "right"), (1, "left")):
        lw = B["lw"]
        th = math.floor(L) / 2  # thigh; the shin hangs from the knee
        dz = 2 if g == 0 else 1.75
        m.part(f"{nm}_leg", None, (side * lw / 2, y0, 0))
        m.box(f"{nm}_leg", "leg", -lw / 2, 0, -dz, lw, th, 2 * dz, key=f"{nm}_leg")
        m.part(f"{nm}_shin", f"{nm}_leg", (0, th, 0))
        m.box(f"{nm}_shin", "shin", -lw / 2 + 0.25, -0.5, -dz + 0.25, lw - 0.5, L - th + 0.5, 2 * dz - 0.5, key=f"{nm}_shin")
    m.part("aux", "body", (0, -bh / 2, -3.5))
    if g == 1:
        m.part("skirt", "body", (0, 0, 0))
        m.box("skirt", "skirt", -3.75, -0.5, -2.5, 7.5, 3.5, 5.0, key="skirt_top")
        m.box("skirt", "skirt", -4.25, 3.0, -3.0, 8.5, 4.5, 6.0, key="skirt_low")


def tool_rot(m, side, rot):
    """The rest rotation of the right/left tool part (pi/2: a tool that stands up when the forearm points forward)."""
    m.by[f"tool_{side}"]["rot"] = (rot, 0, 0)

# ------------------------------------------------------------------------------------------------ IK and key frames

def _dir_angles(u):
    """A part's (x, z) rotation (y = 0) that turns its +y axis onto the unit vector u (Rz Rx order, as ModelPart)."""
    ax = math.asin(max(-1.0, min(1.0, u[2])))
    return ax, math.atan2(-u[0], u[1])


def _euler_zyx(R):
    """(x, y, z) rotations with R = Rz(z) Ry(y) Rx(x)."""
    y = -math.asin(max(-1.0, min(1.0, R[2][0])))
    return math.atan2(R[2][1], R[2][2]), y, math.atan2(R[1][0], R[0][0])


def transpose(R):
    return [[R[j][i] for j in range(3)] for i in range(3)]


def solve_arm(g, side, target, pole=None):
    """Two-bone IK in body space (origin at the hips, y down, -z front): the upper arm's rotation, the forearm's rotation relative to
    it, the forearm's rotation in body space and the hand reached. side -1 right, +1 left."""
    B = BODY[g]
    sc = 0.96 if g else 1.0
    S = np.array([side * (B["bw"] / 2 + B["aw"] / 2), -B["bh"] + 2.0, 0.0])
    a, b = B["a"], B["b"] - 0.25
    T = np.array(target, float) * np.array([1, sc, sc])
    v = T - S
    d = float(np.linalg.norm(v))
    dd = min(max(d, abs(a - b) + 0.05), a + b - 0.02)
    u = v / max(d, 1e-6)
    cosA = (a * a + dd * dd - b * b) / (2 * a * dd)
    sinA = math.sqrt(max(0.0, 1 - cosA * cosA))
    p = np.array(pole if pole is not None else (side * 0.7, 1.0, 0.45), float)
    n = p - u * float(p @ u)
    n = n / max(float(np.linalg.norm(n)), 1e-6)
    Tr = S + u * dd
    E = S + u * (a * cosA) + n * (a * sinA)
    d1, d2 = (E - S) / a, (Tr - E) / b
    ux, uz = _dir_angles(d1)[0], _dir_angles(d1)[1]
    Ru = rot_matrix(ux, 0.0, uz)
    fx, fz = _dir_angles(d2)
    Rf = rot_matrix(fx, 0.0, fz)
    rel = _euler_zyx(mm(transpose(Ru), Rf))
    return (ux, 0.0, uz), rel, Rf, Tr


def tool_angles(Rf, tr, mode, wrist=0.0):
    """The tool part's rotation relative to the forearm. 'up': the tool stands in body space tilted forward by tr[0] and sideways by
    tr[1] whatever the forearm does; 'arm': it follows the forearm, turned by wrist about x."""
    if mode == "arm":
        return (wrist, 0.0, 0.0)
    pitch, roll = tr
    want = mm(rot_matrix(0.0, 0.0, roll), rot_matrix(pitch, 0.0, 0.0))
    return _euler_zyx(mm(transpose(Rf), want))


def up(rh, pitch, dist, roll=0.0):
    """A point `dist` px up the shaft of an 'up' tool whose hand is at rh, tilted forward by pitch (so the other hand can grip it)."""
    return (rh[0] + math.sin(roll) * dist * math.cos(pitch), rh[1] - math.cos(roll) * math.cos(pitch) * dist, rh[2] - math.sin(pitch) * dist)


FIELDS = ("dur", "rax", "ray", "raz", "rfx", "rfy", "rfz", "lax", "lay", "laz", "lfx", "lfy", "lfz", "lean", "dy", "yaw", "hx", "hy",
          "trx", "try", "trz", "tlx", "tly", "tlz", "auxy", "auxz", "auxrx", "legr", "legl", "task")


def F(dur, **kw):
    return dict(dur=dur, **kw)


def solve_frame(job, g, fr, base):
    """One key frame (dict of hand targets, tilts, ...) to the 29 floats. `base` supplies what the frame leaves out."""
    k = dict(base)
    k.update(fr)
    ra = solve_arm(g, -1, k["rh"], k.get("pr"))
    la = solve_arm(g, 1, k["lh"], k.get("pl"))
    tr = tool_angles(ra[2], k.get("tr", (0, 0)), job.tool_r, k.get("wr", 0.0))
    tl = tool_angles(la[2], k.get("tl", (0, 0)), job.tool_l, k.get("wl", 0.0))
    aux = k.get("aux", (0, 0, 0))
    legs = k.get("legs", (0, 0))
    k["hx"] = k.get("hx", 0.0) * 0.8 - 0.5 * max(0.0, k.get("lean", 0.0))  # the neck takes up half the lean: look at the work, not into the ground
    vec = [float(k["dur"]), *ra[0], *ra[1], *la[0], *la[1], k.get("lean", 0.0), k.get("dy", 0.0), k.get("yaw", 0.0), k.get("hx", 0.0), k.get("hy", 0.0),
           *tr, *tl, *aux, *legs, float(k.get("task", 0))]
    assert len(vec) == len(FIELDS)
    return vec


HANG_R, HANG_L = (-6.9, -1.2, 0.0), (6.9, -1.2, 0.0)


def idle_frames(job):
    """The break: stands at rest, then wipes the brow / stretches / rests a hand on the hip / looks about, per job."""
    st, fh = job.idle, job.free
    rest = dict(job.rest)
    side = -1 if fh == "r" else 1
    key = "rh" if fh == "r" else "lh"
    frs = [F(60, **dict(rest, hx=0.05, dy=0.0))]
    if st == "wipe":
        frs += [F(14, **dict(rest, **{key: (side * 2.5, -17.5, -5.5), "hx": 0.2, "lean": -0.06})),
                F(12, **dict(rest, **{key: (side * -1.5, -17.5, -5.5), "hx": 0.25, "lean": -0.06})),
                F(40, **dict(rest, hy=0.0, dy=0.3))]
    elif st == "stretch":
        frs += [F(18, **dict(rest, **{key: (side * 4.2, -18.5, 1.5), "hx": -0.25, "lean": -0.18, "pr" if fh == "r" else "pl": (side * 1.0, 0.3, 0.0)})),
                F(26, **dict(rest, **{key: (side * 4.4, -18.8, 1.5), "hx": -0.3, "lean": -0.2, "pr" if fh == "r" else "pl": (side * 1.0, 0.3, 0.0)})),
                F(40, **dict(rest, dy=0.4))]
    elif st == "hip":
        frs += [F(20, **dict(rest, **{key: (side * 6.0, -3.5, 1.0), "pr" if fh == "r" else "pl": (side * 1.0, 0.2, 0.9), "lean": -0.05, "legs": (0.1, -0.1)})),
                F(36, **dict(rest, **{key: (side * 6.0, -3.5, 1.0), "pr" if fh == "r" else "pl": (side * 1.0, 0.2, 0.9), "hy": 0.5, "lean": -0.05, "legs": (0.1, -0.1)})),
                F(24, **dict(rest, **{key: (side * 6.0, -3.5, 1.0), "pr" if fh == "r" else "pl": (side * 1.0, 0.2, 0.9), "hy": -0.5, "lean": -0.05, "legs": (0.1, -0.1)}))]
    else:  # look: weight shifts, the head turns, a sigh
        frs += [F(26, **dict(rest, hy=0.55, hx=-0.05, lean=-0.04, dy=0.35, legs=(0.07, -0.07))),
                F(26, **dict(rest, hy=-0.5, hx=0.05, lean=0.0, dy=0.0, legs=(-0.07, 0.07))),
                F(20, **dict(rest, hy=0.0, hx=-0.2, lean=-0.1, dy=0.5))]
    return frs


STRIKERS = {"blacksmith", "butcher", "stonemason", "woodcutter", "farmer", "gardener"}


def twisted(job, frames):
    """Strikes turn the torso into the blow (the striking shoulder forward) and wind it back on the lift."""
    out = []
    for f in frames:
        f = dict(f)
        if job.id in STRIKERS and "yaw" not in f:
            if f.get("dy", 0.0) >= 0.3:
                f["yaw"] = -0.16
            elif f.get("lean", 0.0) <= 0.12 and f.get("rh", (0, 0, 0))[1] < -10:
                f["yaw"] = 0.1
        out.append(f)
    return out


def solve_job(job, g):
    base = dict(rh=HANG_R, lh=HANG_L, lean=0.0, dy=0.0)
    out = {}
    out[2] = [solve_frame(job, g, f, base) for f in twisted(job, job.work)]
    out[0] = [solve_frame(job, g, f, base) for f in idle_frames(job)]
    carry = dict(job.rest)
    carry.update(job.carry)
    cf = F(20, **carry)
    out[1] = [solve_frame(job, g, cf, base)]
    return out


def pose_at(job, g, mode, t):
    """The keyframe state at time t of mode's loop, as a dict of FIELDS -> value."""
    fr = ALL[g][job.id][mode]
    total = sum(f[0] for f in fr)
    t = t % total
    for i, f in enumerate(fr):
        if t < f[0] or i == len(fr) - 1:
            nxt = fr[(i + 1) % len(fr)]
            s = t / f[0]
            s = s * s * (3 - 2 * s)
            v = [f[j] + (nxt[j] - f[j]) * s for j in range(len(f))]
            return dict(zip(FIELDS, v))
        t -= f[0]


# ------------------------------------------------------------------------------------------------ jobs

class Job:
    def __init__(self, id, label, palettes, build, rest, work, carry=None, free="l", idle="wipe", tool_r="up", tool_l="arm", **kw):
        self.id, self.label, self.palettes, self.build = id, label, palettes, build
        self.rest, self.work, self.carry, self.free, self.idle = rest, work, carry or {}, free, idle
        self.tool_r, self.tool_l = tool_r, tool_l
        d = dict(glasses=False, hat_always=False, rolled=False, gloves=False, soot=0.0, flour=False, shirt_style="plain", sash=False, cuffs=False,
                 patches=False, sleeveless=False, apron_pocket=False, apron_cloth=True, apron_stain=False)
        d.update(kw)
        self.__dict__.update(d)


def pal(shirt, trousers, apron, hat, accent):
    return dict(shirt=shirt, trousers=trousers, apron=apron, hat=hat, accent=accent)


def box(m, part, mat, x, y, z, w, hh, d, key=None):
    m.box(part, mat, x, y, z, w, hh, d, key=key)


def apron(m, g, drop=3.0, top=2.5, strap=True):
    """The bib on the body, the hanging cloth as its own part (apron_low) so it can swing with the legs and hang straight when bending."""
    B = BODY[g]
    bh, bw = B["bh"], B["bw"]
    w = bw - 1.5
    m.box("body", "apron", -w / 2, -bh + top, -2.75, w, bh - top, 0.75, key="apron")
    m.part("apron_low", "body", (0, 0, 0))
    m.box("apron_low", "apron", -w / 2, 0, -3.5 if g == 1 else -2.75, w, drop, 0.75, key="apron_low")
    if strap:
        m.box("body", "apron", -w / 2 + 0.25, -bh - 0.01, -2.6, 0.75, top + 0.01, 0.6, key="strap_r")
        m.box("body", "apron", w / 2 - 1.0, -bh - 0.01, -2.6, 0.75, top + 0.01, 0.6, key="strap_l")


def hat_cap(m, mat="hat", rise=1.5, brim=False):
    box(m, "head", mat, -4.5, -8.75, -4.5, 9, 2.25, 9, key="hat_cap")
    box(m, "head", "hat_band" if mat == "hat" else mat, -4.75, -7.25, -4.75, 9.5, 1.0, 9.5, key="hatc_band")
    top = -8.75 - max(1.0, rise)
    box(m, "head", mat, -4.0, top, -3.5, 8, -8.75 - top, 8, key="hatc_mid")
    box(m, "head", mat, -3.0, top - 0.5, -2.0, 6, 0.5, 5.5, key="hatc_top")
    if brim:
        box(m, "head", mat, -4.5, -7.0, -6.25, 9, 0.5, 2.0, key="hat_peak")
        box(m, "head", mat, -3.0, -7.0, -7.25, 6, 0.5, 1.0, key="hatc_peak")


def hat_straw(m):
    box(m, "head", "hat_straw", -4.75, -9.75, -4.75, 9.5, 2.5, 9.5, key="hat_crown")
    box(m, "head", "hat_straw", -3.75, -11.25, -3.75, 7.5, 1.5, 7.5, key="hat_crown2")
    box(m, "head", "hat_straw", -7.0, -7.75, -7.0, 14, 0.5, 14, key="hat_brim")
    for key, x in (("hat_lip_r", -7.0), ("hat_lip_l", 6.5)):
        box(m, "head", "hat_straw", x, -8.25, -4.5, 0.5, 0.5, 9.0, key=key)
    box(m, "head", "hat_band", -4.9, -8.75, -4.9, 9.8, 1.0, 9.8, key="hat_band")


def hat_band(m):
    box(m, "head", "hat2", -4.5, -6.75, -4.5, 9, 1.25, 9, key="hat_head")
    box(m, "head", "hat2", -1.25, -7.0, 4.25, 2.5, 2.0, 1.25, key="hat_head_knot")
    box(m, "head", "hat2", -1.75, -5.25, 4.5, 1.0, 3.5, 0.5, key="hat_head_tail")


def hat_knit(m):
    box(m, "head", "hat", -4.5, -9.25, -4.5, 9, 3.5, 9, key="hat_cap")
    box(m, "head", "hat", -3.75, -10.5, -3.5, 7.5, 1.25, 7.5, key="hat_knit2")
    box(m, "head", "hat2", -4.75, -7.25, -4.75, 9.5, 1.5, 9.5, key="hat_roll")
    box(m, "head", "hat", -1.5, -11.75, -0.5, 3, 1.5, 3, key="hat_bob")


def hat_toque(m):
    box(m, "head", "hat_white", -4.5, -9.0, -4.5, 9.0, 2.5, 9.0, key="hat_band")
    box(m, "head", "hat_white", -4.75, -11.75, -4.75, 9.5, 3.0, 9.5, key="hat_puff")
    box(m, "head", "hat_white", -5.25, -13.0, -4.0, 10.0, 1.5, 8.5, key="hat_puff2")
    box(m, "head", "hat_white", -3.5, -14.0, -3.0, 7, 1.0, 6.5, key="hat_top")


def hat_hood(m, bh=11):
    box(m, "head", "hat", -4.75, -9.25, -4.75, 9.5, 2.0, 9.5, key="hood_top")
    box(m, "head", "hat", -3.75, -10.25, -3.0, 7.5, 1.0, 7.5, key="hood_crown")
    box(m, "head", "hat", -2.0, -8.75, 4.5, 4.0, 5.0, 1.5, key="hood_point")
    box(m, "head", "hat", -4.75, -9.25, 3.0, 9.5, 11.5, 1.75, key="hood_back")
    box(m, "head", "hat", -4.75, -7.5, -4.75, 1.0, 7.5, 8.5, key="hood_r")
    box(m, "head", "hat", 3.75, -7.5, -4.75, 1.0, 7.5, 8.5, key="hood_l")
    box(m, "head", "hat2", -4.75, -7.5, -5.25, 9.5, 0.75, 0.5, key="hood_lip")
    box(m, "body", "hat", -5.25, -bh, -3.0, 10.5, 3.0, 6.0, key="hood_mantle")


def hat_oilskin(m):
    box(m, "head", "hat_oil", -4.75, -9.25, -4.75, 9.5, 3.0, 9.5, key="hat_cap")
    box(m, "head", "hat_oil", -3.75, -10.5, -3.5, 7.5, 1.25, 7.5, key="hat_oil2")
    box(m, "head", "hat_band", -4.9, -7.5, -4.9, 9.8, 0.75, 9.8, key="hat_band")
    box(m, "head", "hat_oil", -4.75, -6.75, -6.75, 9.5, 0.6, 2.25, key="hat_peak")
    box(m, "head", "hat_oil", -4.75, -6.5, 4.0, 9.5, 5.5, 0.75, key="hat_flap")
    box(m, "head", "hat_oil", -4.9, -6.5, 1.5, 0.6, 3.5, 3.0, key="hat_flap_r")
    box(m, "head", "hat_oil", 4.3, -6.5, 1.5, 0.6, 3.5, 3.0, key="hat_flap_l")


def hat_felt_brim(m, plume=False):
    box(m, "head", "hat_felt", -4.75, -9.75, -4.75, 9.5, 2.25, 9.5, key="hat_crown")
    box(m, "head", "hat_felt", -4.0, -11.25, -4.0, 8.0, 1.5, 8.0, key="hat_crown2")
    box(m, "head", "hat_felt", -6.0, -7.75, -6.0, 12, 0.5, 12, key="hat_brim")
    for key, x in (("hat_curl_r", -6.5), ("hat_curl_l", 6.0)):
        box(m, "head", "hat_felt", x, -8.5, -4.0, 0.5, 1.0, 8.5, key=key)
    box(m, "head", "hat_band", -4.9, -8.75, -4.9, 9.8, 1.0, 9.8, key="hat_band")
    if plume:
        m.part("plume", "head", (3.5, -10.0, 0.0), (0.0, 0.0, 0.55))
        box(m, "plume", "hat_feather", -0.5, -7.0, -0.5, 1.0, 7.5, 1.0, key="plume_a")
        box(m, "plume", "hat_feather", -1.25, -5.5, -0.25, 1.25, 4.0, 0.5, key="plume_b")
        box(m, "plume", "hat_feather", 0.5, -5.0, -0.25, 1.0, 3.5, 0.5, key="plume_c")


def hat_beret(m):
    box(m, "head", "hat", -5.5, -9.5, -4.75, 10.5, 1.5, 9.5, key="hat_cap")
    box(m, "head", "hat", -4.75, -10.5, -3.5, 7.5, 1.0, 7.0, key="hat_beret2")
    box(m, "head", "hat_band", -4.5, -8.25, -4.5, 9.0, 1.5, 9.0, key="hat_beret_band")
    box(m, "head", "hat", -5.75, -8.25, -3.0, 1.5, 2.0, 6.5, key="hat_side")
    box(m, "head", "hat", -2.0, -11.0, -0.75, 1.0, 0.5, 1.0, key="hat_nub")


def hat_bandana(m):
    box(m, "head", "hat2", -4.5, -8.75, -4.5, 9, 2.5, 9, key="hat_cap")
    box(m, "head", "hat2", -3.5, -9.5, -3.0, 7, 0.75, 7.0, key="hat_dome")
    box(m, "head", "hat2", -4.75, -7.0, -4.75, 9.5, 1.0, 9.5, key="hat_fold")
    box(m, "head", "hat2", -1.5, -7.25, 4.25, 3.0, 2.0, 1.5, key="hat_knot")
    box(m, "head", "hat2", -2.0, -5.5, 4.75, 1.5, 3.5, 0.5, key="hat_tail_a")
    box(m, "head", "hat2", 0.5, -5.5, 4.75, 1.5, 2.5, 0.5, key="hat_tail_b")


def hat_kerchief(m):
    box(m, "head", "hat2", -4.5, -8.75, -4.5, 9, 2.25, 9, key="hat_cap")
    box(m, "head", "hat2", -3.5, -9.75, -2.5, 7, 1.0, 7.0, key="hat_dome")
    box(m, "head", "hat2", -4.75, -7.25, -5.0, 9.5, 1.0, 1.0, key="hat_fold")
    for key, x in (("hat_ear_r", -4.75), ("hat_ear_l", 4.25)):
        box(m, "head", "hat2", x, -6.75, 0.0, 0.5, 3.0, 4.5, key=key)
    box(m, "head", "hat2", -4.5, -8.0, 3.0, 9, 4.5, 1.5, key="hat_back")
    box(m, "head", "hat2", -1.75, -4.0, 4.25, 3.5, 2.0, 1.5, key="hat_tie")
    box(m, "head", "hat2", -1.25, -2.0, 4.5, 2.5, 3.0, 0.5, key="hat_tail_a")


# -- the tools (hand at the origin; 'up' tools stand along -y with their head at the top, 'arm' tools run along +y from the hand)

def t_hammer(m):
    box(m, "tool_r", "wood", -0.5, -6.5, -0.5, 1, 9.5, 1, key="ham_shaft")
    box(m, "tool_r", "iron", -1.25, -9.5, -2.75, 2.5, 3.0, 5.5, key="ham_head")
    box(m, "tool_r", "steel", -1.0, -9.25, -3.25, 2.0, 2.5, 0.5, key="ham_face")


def t_tongs(m):
    box(m, "tool_l", "iron", -1.1, -1.0, -0.4, 0.7, 8.0, 0.8, key="tong_a")
    box(m, "tool_l", "iron", 0.4, -1.0, -0.4, 0.7, 8.0, 0.8, key="tong_b")
    box(m, "tool_l", "iron", -0.8, 7.0, -0.4, 0.5, 3.0, 0.8, key="tong_ja")
    box(m, "tool_l", "iron", 0.3, 7.0, -0.4, 0.5, 3.0, 0.8, key="tong_jb")
    box(m, "tool_l", "ember", -0.7, 9.5, -0.7, 1.4, 6.0, 1.4, key="tong_iron")


def smith_body(m, g):
    apron(m, g, drop=5.0, top=2.0)
    hat_band(m)
    B = BODY[g]
    box(m, "body", "leather", B["bw"] / 2 - 0.5, -3.5, -1.0, 2.0, 3.5, 2.0, key="hip_pouch")


def b_blacksmith(m, g):
    smith_body(m, g)
    t_hammer(m)
    t_tongs(m)


def b_baker(m, g):
    apron(m, g, drop=6.0, top=2.5)
    hat_toque(m)
    # a tray with shaped loaves and a lump of dough, held out on the left forearm
    box(m, "tool_l", "plank", -3.75, 1.0, -0.25, 7.5, 9.5, 0.5, key="tray")
    box(m, "tool_l", "bread", -3.0, 1.5, -2.75, 2.0, 4.0, 2.5, key="loaf_a")
    box(m, "tool_l", "bread", -0.75, 1.5, -2.75, 2.0, 4.0, 2.5, key="loaf_b")
    box(m, "tool_l", "dough", -2.0, 6.0, -3.25, 4.0, 3.5, 3.0, key="dough")
    box(m, "tool_r", "dough", -1.0, 0.0, -1.0, 2.0, 2.0, 2.0, key="dough_hand")


def b_butcher(m, g):
    apron(m, g, drop=7.0, top=2.0)
    hat_cap(m, "hat_white", rise=1.0, brim=False)
    # the cleaver, and the block with a joint on it
    box(m, "tool_r", "wood", -0.5, -3.0, -0.5, 1.0, 5.5, 1.0, key="cl_handle")
    box(m, "tool_r", "cleaver", -0.4, -9.0, -4.75, 0.8, 5.5, 5.0, key="cl_blade")
    box(m, "tool_r", "iron", -0.5, -3.6, -0.6, 1.0, 0.6, 1.2, key="cl_bolster")


def b_fisher(m, g):
    hat_oilskin(m)
    # a net across the chest between both hands, cork floats along its top edge, a needle
    m.by["aux"]["pivot"] = (0, -BODY[g]["bh"] + 2.5, -4.5)
    box(m, "aux", "net", -6.0, 0.0, -0.25, 12, 14, 0.5, key="net_a")
    box(m, "aux", "net", -5.0, 0.0, -0.75, 10, 10, 0.5, key="net_b")
    for i in range(5):
        box(m, "aux", "wood", -5.0 + i * 2.4, -0.75, -0.75, 1.2, 1.0, 1.2, key=f"cork{i}")
    box(m, "aux", "rope", -6.5, -0.4, -0.5, 13, 0.6, 0.6, key="net_rope")
    box(m, "tool_r", "wood", -0.4, -1.0, -0.4, 0.8, 5.5, 0.8, key="needle")
    box(m, "tool_l", "rope", -1.2, -0.5, -1.2, 2.4, 2.0, 2.4, key="line_coil")


def b_docker(m, g):
    hat_knit(m)
    B = BODY[g]
    box(m, "body", "rope", -B["bw"] / 2 - 0.5, -3.5, -1.5, 1.0, 3.5, 3.0, key="coil_hip")
    box(m, "body", "rope", B["bw"] / 2 - 0.5, -3.5, -1.5, 1.0, 3.5, 3.0, key="coil_hip2")
    box(m, "body", "iron", -1.0, -5.5, 1.6, 2.0, 2.0, 1.0, key="hook")
    m.by["aux"]["pivot"] = (0, -B["bh"] / 2 + 1.5, -5.5)
    box(m, "aux", "crate", -5.0, -4.0, -4.0, 10, 8, 8, key="crate")
    box(m, "aux", "dwood", -5.1, -3.0, -4.1, 10.2, 1.0, 8.2, key="crate_band")
    box(m, "aux", "rope", -0.5, -4.2, -4.2, 1.0, 8.4, 0.5, key="crate_rope")


def b_shipwright(m, g):
    apron(m, g, drop=4.0, top=2.5)
    hat_cap(m, "hat", rise=1.5, brim=True)
    box(m, "tool_r", "wood", -0.75, -2.0, -0.75, 1.5, 4.5, 1.5, key="saw_handle")
    box(m, "tool_r", "steel", -0.2, 2.0, -2.5, 0.4, 12.0, 5.0, key="saw_blade")
    box(m, "tool_r", "iron", -0.3, 13.0, -2.5, 0.6, 1.0, 5.0, key="saw_teeth")
    box(m, "tool_l", "wood", -0.5, 0.0, -0.5, 1.0, 1.0, 1.0, key="grip_l")


def b_stonemason(m, g):
    apron(m, g, drop=5.0, top=2.0)
    hat_cap(m, "hat", rise=1.25, brim=False)
    box(m, "tool_r", "wood", -0.5, -6.0, -0.5, 1.0, 8.0, 1.0, key="mal_shaft")
    box(m, "tool_r", "dwood", -1.5, -9.5, -1.75, 3.0, 3.5, 3.5, key="mal_head")
    box(m, "tool_l", "iron", -0.5, -1.5, -0.5, 1.0, 8.0, 1.0, key="chisel")
    box(m, "tool_l", "steel", -0.5, 6.5, -0.5, 1.0, 2.0, 1.0, key="chisel_tip")
    box(m, "tool_l", "iron", -0.8, -2.0, -0.8, 1.6, 0.6, 1.6, key="chisel_head")


def b_tailor(m, g):
    hat_cap(m, "hat", rise=1.0, brim=False)
    B = BODY[g]
    box(m, "body", "cloth_b", -2.9, -B["bh"] - 0.5, -2.7, 0.8, 7.0, 0.6, key="tape_r")
    box(m, "body", "cloth_b", 2.1, -B["bh"] - 0.5, -2.7, 0.8, 7.0, 0.6, key="tape_l")
    box(m, "body", "cloth_b", -2.9, -B["bh"] - 0.5, -2.5, 5.8, 0.8, 0.6, key="tape_n")
    box(m, "body", "iron", B["bw"] / 2 - 0.5, -3.0, 0.0, 1.5, 3.0, 1.0, key="shears")
    box(m, "tool_r", "iron", -0.2, -0.5, -0.2, 0.4, 5.0, 0.4, key="needle")
    box(m, "tool_r", "linen", -0.1, 4.5, -0.1, 0.2, 5.0, 0.2, key="thread")


def b_seller(m, g):
    apron(m, g, drop=5.0, top=2.5)
    hat_straw(m)
    box(m, "tool_l", "straw", -3.5, 1.5, -3.5, 7, 4.5, 7, key="basket")
    box(m, "tool_l", "straw", -3.8, 1.0, -3.8, 7.6, 0.8, 7.6, key="basket_rim")
    box(m, "tool_l", "fruit", -3.0, 0.2, -3.0, 2.5, 2.5, 2.5, key="fruit_a")
    box(m, "tool_l", "fruit", 0.0, 0.0, -2.0, 2.5, 2.5, 2.5, key="fruit_b")
    box(m, "tool_l", "veg", -1.5, 0.0, 0.3, 3.0, 2.5, 2.5, key="veg_a")
    box(m, "tool_r", "fruit", -1.3, 0.8, -1.3, 2.6, 2.6, 2.6, key="held_fruit")


def b_innkeeper(m, g):
    apron(m, g, drop=8.0, top=3.0)
    box(m, "tool_r", "wood", -1.75, -4.0, -1.75, 3.5, 4.0, 3.5, key="mug")
    box(m, "tool_r", "iron", -1.9, -3.2, -1.9, 3.8, 0.5, 3.8, key="mug_band")
    box(m, "tool_r", "linen", -1.5, -4.5, -1.5, 3.0, 0.6, 3.0, key="mug_foam")
    box(m, "tool_r", "wood", 1.75, -3.2, -0.5, 1.0, 2.5, 1.0, key="mug_handle")
    box(m, "tool_l", "linen", -1.5, 0.0, -2.0, 3.0, 6.0, 4.0, key="rag")
    box(m, "body", "linen", -4.25, 3.0, 1.0, 1.5, 7.0, 1.0, key="towel")


def b_scribe(m, g):
    hat_beret(m)
    box(m, "tool_r", "dwood", -0.3, -7.0, -0.3, 0.6, 8.0, 0.6, key="quill_shaft")
    box(m, "tool_r", "hat_feather", -1.0, -11.5, -0.25, 1.4, 5.0, 0.5, key="quill_vane")
    box(m, "tool_l", "leather", -0.75, 0.0, -0.75, 1.5, 1.5, 1.5, key="inkhand")
    box(m, "body", "ink", BODY[g]["bw"] / 2 - 0.5, -4.5, -1.0, 2.0, 3.0, 2.0, key="inkpot")
    box(m, "body", "paper", -BODY[g]["bw"] / 2 - 0.4, -4.5, -1.0, 1.5, 4.0, 2.0, key="scrolls")


def b_apothecary(m, g):
    hat_hood(m, BODY[g]["bh"])
    B = BODY[g]
    box(m, "body", "glass", -3.5, -2.5, -2.9, 1.5, 2.5, 1.5, key="vial_a")
    box(m, "body", "herb", -1.5, -2.5, -2.9, 1.5, 2.5, 1.5, key="vial_b")
    box(m, "body", "leather", 1.5, -3.5, -3.0, 2.5, 3.5, 1.5, key="pouch")
    box(m, "body", "herb", -B["bw"] / 2 - 0.5, -4.0, -1.0, 1.0, 4.0, 2.0, key="herb_bundle")
    box(m, "tool_r", "stone", -0.6, -2.0, -0.6, 1.2, 8.0, 1.2, key="pestle")
    box(m, "tool_r", "stone", -1.0, 5.5, -1.0, 2.0, 1.8, 2.0, key="pestle_head")


def b_farmer(m, g):
    hat_straw(m)
    box(m, "tool_r", "wood", -0.5, -11.0, -0.5, 1.0, 20.0, 1.0, key="hoe_shaft")
    box(m, "tool_r", "iron", -0.5, -13.0, -0.5, 1.0, 2.2, 1.0, key="hoe_socket")
    box(m, "tool_r", "iron", -0.4, -13.0, -5.5, 0.8, 2.0, 5.5, key="hoe_blade")
    box(m, "tool_l", "straw", -3.25, 1.5, -3.25, 6.5, 4.5, 6.5, key="basket")
    box(m, "tool_l", "straw", -3.5, 1.0, -3.5, 7, 0.8, 7, key="basket_rim")
    box(m, "tool_l", "veg", -2.5, 0.0, -2.5, 2.5, 2.5, 2.5, key="veg_a")
    box(m, "tool_l", "fruit", 0.0, -0.3, -1.0, 2.5, 2.5, 2.5, key="veg_b")
    box(m, "body", "straw", -BODY[g]["bw"] / 2 - 0.5, -4.0, -1.0, 1.0, 4.0, 2.0, key="twine")


def b_watercarrier(m, g):
    B = BODY[g]
    hat_kerchief(m)
    m.by["aux"]["pivot"] = (0, -B["bh"] - 0.5, 0.0)
    box(m, "aux", "wood", -9.5, -1.0, -1.25, 19, 1.8, 2.5, key="yoke")
    box(m, "aux", "wood", -3.0, -0.4, -1.75, 6, 1.2, 3.5, key="yoke_pad")
    for sgn, nm in ((-1, "r"), (1, "l")):
        x = sgn * 9.0
        box(m, "aux", "rope", x - 0.25, 0.8, -0.25, 0.5, 7.0, 0.5, key=f"rope_{nm}")
        box(m, "aux", "bucket", x - 2.75, 7.8, -2.75, 5.5, 5.0, 5.5, key=f"bucket_{nm}")
        box(m, "aux", "water", x - 2.25, 7.7, -2.25, 4.5, 0.4, 4.5, key=f"water_{nm}")
        box(m, "aux", "iron", x - 2.9, 7.5, -0.5, 5.8, 0.5, 1.0, key=f"handle_{nm}")
    box(m, "tool_r", "wood", -0.4, -5.5, -0.4, 0.8, 8.0, 0.8, key="ladle_shaft")
    box(m, "tool_r", "bucket", -1.5, -8.0, -1.5, 3.0, 2.5, 3.0, key="ladle_bowl")


def b_sweeper(m, g):
    hat_kerchief(m)
    apron(m, g, drop=5.0, top=2.5)
    box(m, "tool_r", "wood", -0.5, -10.0, -0.5, 1.0, 20.0, 1.0, key="broom_handle")
    box(m, "tool_r", "rope", -1.2, 5.5, -1.2, 2.4, 1.0, 2.4, key="broom_bind")
    box(m, "tool_r", "bristle", -3.0, 6.5, -2.0, 6.0, 7.0, 4.0, key="broom_head")
    box(m, "tool_r", "straw", -2.2, 13.0, -1.5, 4.4, 1.5, 3.0, key="broom_tip")
    box(m, "body", "cloth_c", -BODY[g]["bw"] / 2 - 0.5, -5.0, -1.5, 1.0, 5.0, 3.0, key="rag_belt")


def b_lamplighter(m, g):
    hat_felt_brim(m)
    box(m, "tool_r", "dwood", -0.4, -20.0, -0.4, 0.8, 34.0, 0.8, key="pole")
    box(m, "tool_r", "iron", -0.5, -22.0, -0.5, 1.0, 2.5, 1.0, key="pole_collar")
    box(m, "tool_r", "iron", -0.4, -24.0, -3.0, 0.8, 0.8, 3.5, key="pole_hook")
    box(m, "tool_r", "flame", -0.6, -25.5, -3.6, 1.2, 1.8, 1.2, key="pole_flame")
    box(m, "tool_l", "iron", -1.5, 0.0, -1.5, 3.0, 4.0, 3.0, key="lamp_oil")
    box(m, "tool_l", "brass", -1.2, -0.8, -1.2, 2.4, 0.8, 2.4, key="lamp_oil_cap")
    box(m, "body", "brass", BODY[g]["bw"] / 2 - 0.5, -4.5, 0.0, 1.5, 4.5, 2.5, key="lantern_hip")


def b_crier(m, g):
    hat_felt_brim(m, plume=True)
    apron(m, g, drop=9.0, top=1.5)
    box(m, "body", "hat2", -3.0, -BODY[g]["bh"] + 5.0, -3.0, 6.0, 1.2, 0.5, key="tabard_trim")
    box(m, "tool_r", "wood", -0.5, -2.5, -0.5, 1.0, 4.5, 1.0, key="bell_handle")
    box(m, "tool_r", "bell", -2.0, -8.5, -2.0, 4.0, 5.5, 4.0, key="bell")
    box(m, "tool_r", "iron", -0.5, -3.0, -0.5, 1.0, 1.2, 1.0, key="bell_clapper")
    box(m, "tool_l", "scroll", -5.0, -2.75, -1.75, 10.0, 3.5, 3.5, key="scroll_a")
    box(m, "tool_l", "brass", -5.4, -3.0, -2.0, 0.6, 4.0, 4.0, key="scroll_end_r")
    box(m, "tool_l", "brass", 4.8, -3.0, -2.0, 0.6, 4.0, 4.0, key="scroll_end_l")


def b_carter(m, g):
    hat_felt_brim(m)
    apron(m, g, drop=2.0, top=2.5, strap=False)
    box(m, "tool_r", "wood", -0.5, -6.0, -0.5, 1.0, 10.0, 1.0, key="whip_stock")
    box(m, "tool_r", "leather", -0.3, -8.0, -0.3, 0.6, 2.5, 0.6, key="whip_a")
    box(m, "tool_r", "rope", -0.25, -11.0, -0.25, 0.5, 3.0, 0.5, key="whip_b")
    box(m, "tool_l", "rope", -0.3, 0.0, -0.3, 0.6, 14.0, 0.6, key="rein")
    box(m, "tool_l", "leather", -1.0, 13.0, -1.0, 2.0, 2.0, 2.0, key="rein_knot")


# ---- the work

def R(x, y, z):
    return (x, y, z)


def hands(rh, lh, **kw):
    return dict(rh=rh, lh=lh, **kw)


PALS = {
    "blacksmith": [pal("tan", "charcoal", "leather", "brown", "dbrown"), pal("grey", "dbrown", "bark", "charcoal", "dbrown"), pal("rust", "slate", "leather", "red", "leather"),
                   pal("cream", "dbrown", "leather", "navy", "dbrown"), pal("oat", "charcoal", "bark", "grey", "brown"), pal("brown", "slate", "leather", "olive", "dbrown")],
    "baker": [pal("white", "tan", "white", "white", "rose"), pal("cream", "brown", "cream", "white", "tan"), pal("sky", "slate", "white", "white", "blue"),
              pal("oat", "dbrown", "oat", "white", "mustard"), pal("white", "olive", "cream", "white", "rust"), pal("rose", "grey", "white", "white", "plum")],
    "butcher": [pal("white", "dbrown", "white", "white", "red"), pal("cream", "slate", "cream", "white", "crimson"), pal("rose", "brown", "white", "white", "red"),
                pal("oat", "charcoal", "white", "white", "dbrown"), pal("sky", "dbrown", "cream", "white", "navy"), pal("tan", "olive", "white", "white", "rust")],
    "fisher": [pal("navy", "dbrown", None, "yellow", "white"), pal("white", "slate", None, "yellow", "blue"), pal("sky", "brown", None, "mustard", "navy"),
               pal("cream", "navy", None, "yellow", "red"), pal("teal", "dbrown", None, "mustard", "cream"), pal("grey", "charcoal", None, "yellow", "white")],
    "docker": [pal("tan", "brown", None, "navy", "dbrown"), pal("oat", "slate", None, "red", "brown"), pal("grey", "dbrown", None, "olive", "charcoal"),
               pal("rust", "charcoal", None, "mustard", "dbrown"), pal("cream", "navy", None, "grey", "brown"), pal("green", "brown", None, "dbrown", "dbrown")],
    "shipwright": [pal("cream", "brown", "leather", "navy", "tan"), pal("sky", "dbrown", "bark", "brown", "tan"), pal("oat", "slate", "leather", "olive", "leather"),
                   pal("white", "charcoal", "tan", "grey", "brown"), pal("tan", "navy", "leather", "red", "dbrown"), pal("green", "dbrown", "bark", "dbrown", "leather")],
    "stonemason": [pal("grey", "dbrown", "leather", "sand", "dbrown"), pal("cream", "slate", "tan", "grey", "brown"), pal("oat", "charcoal", "leather", "brown", "tan"),
                   pal("tan", "grey", "bark", "sand", "dbrown"), pal("sky", "dbrown", "leather", "grey", "brown"), pal("white", "slate", "leather", "olive", "tan")],
    "tailor": [pal("purple", "charcoal", None, "plum", "mustard"), pal("blue", "slate", None, "navy", "cream"), pal("rose", "dbrown", None, "crimson", "white"),
               pal("teal", "grey", None, "slate", "oat"), pal("mustard", "dbrown", None, "brown", "rust"), pal("white", "navy", None, "charcoal", "red")],
    "seller": [pal("cream", "brown", "red", "tan", "white"), pal("white", "slate", "blue", "sand", "yellow"), pal("oat", "dbrown", "green", "tan", "white"),
               pal("rose", "olive", "mustard", "sand", "cream"), pal("sky", "brown", "plum", "tan", "white"), pal("yellow", "dbrown", "teal", "sand", "oat")],
    "innkeeper": [pal("cream", "dbrown", "white", "tan", "red"), pal("white", "slate", "oat", "tan", "navy"), pal("rose", "brown", "white", "tan", "plum"),
                  pal("sky", "charcoal", "cream", "tan", "mustard"), pal("oat", "navy", "white", "tan", "green"), pal("tan", "dbrown", "oat", "tan", "crimson")],
    "scribe": [pal("navy", "charcoal", None, "crimson", "cream"), pal("plum", "dbrown", None, "navy", "oat"), pal("slate", "charcoal", None, "green", "white"),
               pal("green", "dbrown", None, "plum", "cream"), pal("grey", "navy", None, "red", "white"), pal("brown", "charcoal", None, "slate", "oat")],
    "apothecary": [pal("green", "dbrown", None, "moss", "tan"), pal("teal", "charcoal", None, "green", "oat"), pal("olive", "brown", None, "dbrown", "cream"),
                   pal("plum", "dbrown", None, "purple", "tan"), pal("slate", "charcoal", None, "teal", "oat"), pal("cream", "olive", None, "moss", "brown")],
    "farmer": [pal("oat", "brown", None, "sand", "dbrown"), pal("cream", "olive", None, "sand", "leather"), pal("sky", "dbrown", None, "sand", "brown"),
               pal("rust", "slate", None, "sand", "dbrown"), pal("white", "moss", None, "sand", "tan"), pal("tan", "navy", None, "sand", "brown")],
    "watercarrier": [pal("sky", "dbrown", None, "white", "red"), pal("cream", "slate", None, "rose", "blue"), pal("oat", "brown", None, "cream", "teal"),
                     pal("rose", "olive", None, "white", "mustard"), pal("white", "navy", None, "sky", "red"), pal("mustard", "dbrown", None, "cream", "green")],
    "sweeper": [pal("grey", "dbrown", "tan", "brown", "charcoal"), pal("oat", "slate", "cream", "grey", "brown"), pal("tan", "charcoal", "bark", "oat", "dbrown"),
                pal("brown", "grey", "tan", "rust", "dbrown"), pal("cream", "brown", "oat", "slate", "tan"), pal("olive", "dbrown", "leather", "sand", "brown")],
    "lamplighter": [pal("navy", "charcoal", None, "charcoal", "brass" if False else "mustard"), pal("slate", "dbrown", None, "navy", "cream"), pal("brown", "charcoal", None, "dbrown", "tan"),
                    pal("green", "dbrown", None, "olive", "oat"), pal("grey", "navy", None, "black", "mustard"), pal("plum", "charcoal", None, "plum", "cream")],
    "crier": [pal("blue", "navy", "crimson", "crimson", "yellow"), pal("white", "navy", "blue", "navy", "yellow"), pal("cream", "charcoal", "crimson", "blue", "mustard"),
              pal("sky", "navy", "navy", "crimson", "yellow"), pal("white", "charcoal", "blue", "green", "mustard"), pal("cream", "navy", "crimson", "navy", "yellow")],
    "carter": [pal("oat", "dbrown", "leather", "brown", "tan"), pal("tan", "slate", "bark", "dbrown", "brown"), pal("sky", "brown", "leather", "olive", "dbrown"),
               pal("rust", "charcoal", "leather", "brown", "tan"), pal("cream", "olive", "bark", "tan", "brown"), pal("grey", "dbrown", "leather", "charcoal", "brown")],
}


# ---- castle and garden jobs: builders

def b_caretaker(m, g):
    B = BODY[g]
    hat_cap(m, "hat", rise=1.25, brim=True)
    box(m, "body", "brass", B["bw"] / 2 - 0.5, -3.5, -1.0, 1.0, 3.5, 2.0, key="key_hook")
    for i in range(4):
        box(m, "body", "brass", B["bw"] / 2 + 0.2, -3.0 + i * 0.6, -0.5 + (i % 2) * 0.6, 0.7, 2.0, 0.6, key=f"belt_key{i}")
    box(m, "tool_r", "dwood", -0.6, -2.0, -0.6, 1.2, 4.0, 1.2, key="mall_handle")
    box(m, "tool_r", "iron", -1.25, -5.0, -1.5, 2.5, 3.0, 3.0, key="mall_head")
    box(m, "tool_l", "brass", -1.8, -0.5, -0.3, 3.6, 3.6, 0.6, key="ring_a")
    box(m, "tool_l", "brass", -1.0, 3.1, -0.4, 0.8, 4.0, 0.8, key="key_a")
    box(m, "tool_l", "brass", 0.4, 3.1, -0.4, 0.8, 5.0, 0.8, key="key_b")
    box(m, "tool_l", "brass", -0.3, 3.1, -0.4, 0.6, 3.0, 0.8, key="key_c")
    m.by["aux"]["pivot"] = (-B["bw"] / 2 - 0.5, -2.0, 0.0)
    box(m, "aux", "iron", -1.4, 0.0, -1.4, 2.8, 4.0, 2.8, key="lantern")
    box(m, "aux", "flame", -0.7, 0.8, -0.7, 1.4, 2.0, 1.4, key="lantern_flame")
    box(m, "aux", "brass", -1.6, -0.6, -1.6, 3.2, 0.6, 3.2, key="lantern_cap")


def b_cleaner(m, g):
    B = BODY[g]
    hat_kerchief(m)
    apron(m, g, drop=7.0, top=2.5)
    box(m, "tool_r", "wood", -0.5, -7.5, -0.5, 1.0, 17.5, 1.0, key="mop_handle")
    box(m, "tool_r", "linen", -3.0, 7.0, -2.0, 6.0, 7.0, 4.0, key="mop_head")
    box(m, "tool_r", "cloth_b", -2.6, 6.5, -1.6, 5.2, 1.0, 3.2, key="mop_band")


def b_cook(m, g):
    B = BODY[g]
    hat_toque(m)
    apron(m, g, drop=8.0, top=2.0)
    box(m, "body", "linen", B["bw"] / 2 - 0.5, 1.0, -2.0, 1.2, 8.0, 3.5, key="hip_cloth")
    box(m, "tool_r", "wood", -0.5, -2.0, -0.5, 1.0, 10.0, 1.0, key="spoon_shaft")
    box(m, "tool_r", "wood", -1.25, 7.5, -1.5, 2.5, 3.0, 3.0, key="spoon_bowl")
    box(m, "tool_l", "iron", -0.5, -1.0, -0.5, 1.0, 5.0, 1.0, key="pot_grip")


def b_stablehand(m, g):
    B = BODY[g]
    hat_cap(m, "hat", rise=1.0, brim=True)
    box(m, "body", "leather", -B["bw"] / 2 - 0.5, -4.0, -1.5, 1.0, 5.0, 3.0, key="curry_pouch")
    for t in range(2):
        m.part(f"tool_r_t{t}", "tool_r", (0, 0, 0))
        m.part(f"tool_l_t{t}", "tool_l", (0, 0, 0))
    # task 0: the pitchfork and an armful of hay; task 1: the brush and the curry comb on the horse
    box(m, "tool_r_t0", "wood", -0.5, -14.0, -0.5, 1.0, 26.0, 1.0, key="fork_shaft")
    box(m, "tool_r_t0", "iron", -2.0, -17.0, -0.5, 4.0, 0.9, 1.0, key="fork_bar")
    for i, x in enumerate((-2.0, -0.5, 1.0)):
        box(m, "tool_r_t0", "iron", x, -23.0, -0.5, 1.0, 6.5, 1.0, key=f"fork_tine{i}")
    box(m, "tool_l_t0", "straw", -3.5, 1.0, -3.0, 7.0, 4.0, 6.0, key="hay")
    box(m, "tool_l_t0", "straw", -2.5, -0.5, -2.0, 5.0, 2.0, 4.0, key="hay_top")
    box(m, "tool_r_t1", "wood", -1.5, -3.5, -2.5, 3.0, 1.5, 5.0, key="brush_back")
    box(m, "tool_r_t1", "bristle", -1.25, -6.5, -2.25, 2.5, 3.0, 4.5, key="brush_bristles")
    box(m, "tool_r_t1", "leather", -1.6, -3.0, -0.6, 3.2, 0.8, 1.2, key="brush_strap")
    box(m, "tool_l_t1", "iron", -1.5, 0.0, -2.0, 3.0, 0.8, 4.0, key="comb_back")
    box(m, "tool_l_t1", "iron", -1.5, 0.8, -2.0, 3.0, 1.5, 0.6, key="comb_teeth")


def b_gardener(m, g):
    B = BODY[g]
    hat_straw(m)
    apron(m, g, drop=4.0, top=2.5)
    box(m, "body", "leather", B["bw"] / 2 - 0.5, -3.5, -1.0, 2.0, 3.5, 2.0, key="pouch")
    for t in range(4):
        m.part(f"tool_r_t{t}", "tool_r", (0, 0, 0))
        m.part(f"tool_l_t{t}", "tool_l", (0, 0, 0))
    # t0 spade (blade down), t1 rake, t2 shears, t3 watering can (right hand on its handle)
    box(m, "tool_r_t0", "wood", -0.5, -3.0, -0.5, 1.0, 17.0, 1.0, key="spade_shaft")
    box(m, "tool_r_t0", "wood", -2.0, -3.6, -0.5, 4.0, 0.9, 1.0, key="spade_grip")
    box(m, "tool_r_t0", "steel", -2.0, 14.0, -0.4, 4.0, 5.5, 0.8, key="spade_blade")
    box(m, "tool_r_t1", "wood", -0.5, -9.0, -0.5, 1.0, 22.0, 1.0, key="rake_shaft")
    box(m, "tool_r_t1", "iron", -4.0, 12.5, -0.5, 8.0, 1.0, 1.0, key="rake_bar")
    for i in range(5):
        box(m, "tool_r_t1", "iron", -3.8 + i * 1.9, 13.5, -0.4, 0.6, 3.0, 0.8, key=f"rake_tine{i}")
    box(m, "tool_r_t2", "iron", -0.5, 0.0, -0.4, 1.0, 5.5, 0.8, key="shear_a")
    box(m, "tool_r_t2", "steel", -0.2, 5.5, -0.4, 0.5, 3.5, 0.8, key="shear_blade")
    box(m, "tool_r_t2", "red", -0.5, 0.0, -0.6, 1.0, 0.1, 0.1, key="shear_x") if False else None
    box(m, "tool_r_t3", "iron", -0.5, -1.0, -0.5, 1.0, 2.0, 1.0, key="can_hold")
    box(m, "tool_l_t3", "iron", -2.5, 0.0, -3.0, 5.0, 5.0, 6.0, key="can_body")
    box(m, "tool_l_t3", "iron", -0.5, -0.5, -0.5, 1.0, 1.0, 1.0, key="can_bit") if False else None
    box(m, "tool_l_t3", "iron", -0.4, 0.8, -9.5, 0.8, 0.8, 7.0, key="can_spout")
    box(m, "tool_l_t3", "steel", -1.2, 0.4, -10.5, 2.4, 1.0, 1.0, key="can_rose")


def b_laundress(m, g):
    B = BODY[g]
    hat_kerchief(m)
    apron(m, g, drop=7.0, top=2.5)
    box(m, "body", "straw", B["bw"] / 2 - 0.5, -2.5, -2.5, 3.0, 3.5, 5.0, key="basket_hip")
    box(m, "body", "linen", B["bw"] / 2 - 0.2, -3.5, -1.8, 2.5, 1.5, 3.6, key="basket_linen")
    box(m, "tool_r", "linen", -1.2, 0.0, -1.2, 2.4, 3.0, 2.4, key="cloth_r")
    box(m, "tool_l", "linen", -1.2, 0.0, -1.2, 2.4, 3.0, 2.4, key="cloth_l")


def b_candlekeeper(m, g):
    B = BODY[g]
    hat_beret(m)
    apron(m, g, drop=10.0, top=1.5)
    box(m, "tool_r", "dwood", -0.4, -22.0, -0.4, 0.8, 34.0, 0.8, key="pole")
    box(m, "tool_r", "brass", -1.3, -26.0, -1.3, 2.6, 4.5, 2.6, key="snuffer")
    box(m, "tool_r", "brass", -0.6, -27.0, -0.6, 1.2, 1.2, 1.2, key="snuffer_tip")
    box(m, "tool_l", "wax", -0.7, -1.0, -0.7, 1.4, 6.0, 1.4, key="candle")
    box(m, "tool_l", "flame", -0.4, -2.8, -0.4, 0.8, 1.8, 0.8, key="candle_flame")
    box(m, "tool_l", "brass", -1.5, 5.0, -1.5, 3.0, 0.6, 3.0, key="candle_dish")
    box(m, "body", "wax", -B["bw"] / 2 - 0.5, -4.0, -1.0, 1.0, 5.0, 1.0, key="spare_a")
    box(m, "body", "wax", -B["bw"] / 2 - 0.5, -4.0, 0.5, 1.0, 5.0, 1.0, key="spare_b")


def b_woodcutter(m, g):
    B = BODY[g]
    hat_knit(m)
    m.part("aux_t1", "aux", (0, 0, 0))
    m.by["aux"]["pivot"] = (0, -B["bh"] / 2 + 2.0, -5.0)
    for i, (x, y) in enumerate(((-5.0, -2.5), (-1.0, -2.5), (3.0, -2.5), (-3.0, 1.0), (1.0, 1.0))):
        box(m, "aux_t1", "bark", x, y, -4.0, 4.0, 3.5, 8.0, key=f"log{i}")
    box(m, "tool_r", "wood", -0.5, -6.0, -0.5, 1.0, 10.0, 1.0, key="axe_shaft")
    box(m, "tool_r", "iron", -0.7, -8.5, -2.5, 1.4, 3.0, 3.5, key="axe_head")
    box(m, "tool_r", "steel", -0.5, -8.2, -3.5, 1.0, 2.5, 1.0, key="axe_edge")
    box(m, "body", "rope", -B["bw"] / 2 - 0.5, -4.0, -1.5, 1.0, 4.0, 3.0, key="rope_belt")


# ---- worksites: solid props standing on the ground in front of the worker (part "site", pivot at the feet). Shown while the worker is at
# its post (break and work), grown out of the ground when it settles and sunk back when it walks off. Children named site_t<N> belong to
# one task; site_w (the laundress's washing line) is shown at work only.

def site(m):
    m.part("site", None, (0, 24, 0))


def ub(m, mat, x, base, z, w, hh, d, key, part="site"):
    """A box standing `base` px above the ground."""
    m.box(part, mat, x, -(base + hh), z, w, hh, d, key=key)


def table(m, x0, x1, z0, z1, top, tag, part="site", topmat="plank"):
    ub(m, topmat, x0, top - 1.5, z0, x1 - x0, 1.5, z1 - z0, tag + "_top", part)
    for i, (lx, lz) in enumerate(((x0 + 0.5, z0 + 0.5), (x1 - 1.5, z0 + 0.5), (x0 + 0.5, z1 - 1.5), (x1 - 1.5, z1 - 1.5))):
        ub(m, "dwood", lx, 0, lz, 1.0, top - 1.5, 1.0, f"{tag}_leg{i}", part)
    ub(m, "dwood", x0 + 0.5, 3.0, z0 + 1.5, 0.5, 1.0, z1 - z0 - 3.0, tag + "_rail_a", part)
    ub(m, "dwood", x1 - 1.0, 3.0, z0 + 1.5, 0.5, 1.0, z1 - z0 - 3.0, tag + "_rail_b", part)


def s_blacksmith(m, g):
    site(m)
    ub(m, "bark", -4, 0, -20, 8, 9.5, 8, "stump")
    ub(m, "iron", -5, 9.5, -19, 10, 1.5, 6, "anvil_foot")
    ub(m, "iron", -3, 11, -18, 6, 2.0, 4, "anvil_waist")
    ub(m, "steel", -7, 13, -19, 14, 1.5, 6, "anvil_face")
    ub(m, "iron", 7, 13, -18, 3.5, 1.5, 4, "anvil_horn")
    ub(m, "iron", -9, 13, -17.5, 2.0, 1.5, 3, "anvil_heel")
    ub(m, "coal", 6.5, 0, -12, 5, 4, 5, "coal_heap")
    ub(m, "ember", 7.5, 4, -11, 2, 1, 2, "coal_glow")


def s_baker(m, g):
    site(m)
    table(m, -10, 10, -15, -4, 14.5, "tbl")
    ub(m, "linen", -9, 14.5, -14, 18, 0.5, 9, "cloth")
    ub(m, "dough", -5, 15, -12, 6, 2.5, 5, "dough_table")
    ub(m, "wood", 2, 15, -9.5, 8, 1.5, 1.5, "rolling_pin")
    ub(m, "linen", 6, 15, -14, 3.5, 1.0, 3.5, "flour")
    ub(m, "sack", 12, 0, -9, 5, 7, 4, "flour_sack")
    ub(m, "bread", -8, 15, -7, 4, 2, 2.5, "loaf_done")


def s_innkeeper(m, g):
    site(m)
    ub(m, "dwood", -13, 0, -13, 26, 14.5, 8, "counter")
    ub(m, "plank", -13.5, 14.5, -13.5, 27, 1.5, 9, "counter_top")
    ub(m, "iron", -13.1, 4, -13.1, 26.2, 1.0, 8.2, "counter_band")
    ub(m, "wood", 6, 16, -11, 3.5, 4, 3.5, "keg_mug")
    ub(m, "linen", -10, 16, -11, 4, 0.5, 4, "towel_pile")


def s_butcher(m, g):
    site(m)
    ub(m, "dwood", -5, 0, -21, 10, 13, 10, "block")
    ub(m, "dwood", -5.1, 3, -21.1, 10.2, 1, 10.2, "block_band")
    ub(m, "meat", -3, 13, -19, 6, 2.5, 5.5, "joint")
    ub(m, "linen", -1, 15.5, -17.5, 2, 0.5, 2, "joint_fat")
    ub(m, "bucket", 8, 0, -12, 5, 5, 5, "scrap_pail")
    ub(m, "meat", 8.5, 5, -11.5, 4, 0.5, 4, "scraps")


def s_shipwright(m, g):
    site(m)
    ub(m, "plank", -3, 12, -26, 6, 1.5, 22, "plank")
    ub(m, "plank", -3, 13.5, -25, 6, 1.0, 20, "plank_b")
    ub(m, "linen", -0.5, 14.5, -25, 1, 0.5, 20, "chalk_line")
    for i, zc in enumerate((-10.0, -22.0)):
        ub(m, "dwood", -4.5, 10.5, zc - 1, 9, 1.5, 2, f"horse_bar{i}")
        for j, lx in enumerate((-4.0, 3.0)):
            ub(m, "dwood", lx, 0, zc - 0.5, 1, 10.5, 1, f"horse_leg{i}{j}")
    ub(m, "wood", 9, 0, -14, 6, 2.5, 5, "shavings")


def s_stonemason(m, g):
    site(m)
    table(m, -8, 8, -21, -11, 6.5, "bench", topmat="dwood")
    ub(m, "stone_worked", -4.5, 6.5, -19, 9, 7, 7, "blk")
    ub(m, "stone", -4.5, 6.5, -19, 9, 1.5, 7, "blk_base")
    ub(m, "stone", 9, 0, -14, 4, 3, 4, "chip_a")
    ub(m, "stone", -12, 0, -10, 3, 2, 3, "chip_b")


def s_tailor(m, g):
    site(m)
    table(m, -9, 9, -15, -4, 14, "tbl")
    ub(m, "cloth_a", -6, 14, -14, 12, 0.5, 9, "cloth")
    ub(m, "cloth_c", -5, 14.5, -13, 10, 0.5, 5.5, "cloth_b")
    ub(m, "linen", 5, 14.5, -8, 3, 0.5, 2.5, "chalk")
    ub(m, "cloth_b", 6, 14.5, -14, 2.5, 1.5, 2.5, "pincushion")


def s_scribe(m, g):
    site(m)
    ub(m, "dwood", -1.5, 0, -10.5, 3, 14, 3, "post")
    ub(m, "dwood", -4, 0, -13, 8, 1.0, 8, "foot")
    ub(m, "plank", -7, 14, -14, 14, 1.5, 10, "desk")
    ub(m, "leather", -4.5, 15.5, -13, 9, 1.0, 7, "book_cover")
    ub(m, "page", -4, 16.5, -12.5, 8, 0.5, 6, "book_page")
    ub(m, "ink", 5, 15.5, -10, 1.5, 2, 1.5, "ink_well")
    ub(m, "paper", -6.5, 15.5, -9, 3, 0.5, 3, "loose_sheet")


def s_apothecary(m, g):
    site(m)
    table(m, -8, 8, -14, -4, 12.5, "tbl")
    ub(m, "mortar", -3, 12.5, -11, 6, 4.5, 6, "mortar")
    ub(m, "herb", -2.2, 16.6, -10.2, 4.4, 0.6, 4.4, "mortar_herb")
    ub(m, "glass", -7, 12.5, -13, 1.5, 3, 1.5, "sv_a")
    ub(m, "herb", -5, 12.5, -13, 1.5, 3, 1.5, "sv_b")
    ub(m, "glass", 5.5, 12.5, -12, 1.5, 3, 1.5, "vial_c")
    ub(m, "herb", 3.5, 12.5, -6, 3, 0.5, 2, "herb_sprig")


def s_cook(m, g):
    site(m)
    ub(m, "brick", -6, 0, -14, 12, 11.5, 11, "hearth")
    ub(m, "coal", -3, 3, -14.2, 6, 3, 0.4, "hearth_mouth")
    ub(m, "ember", -2, 3.5, -14.4, 4, 1.5, 0.4, "hearth_fire")
    ub(m, "iron", -5, 11.5, -13, 10, 6, 10, "pot")
    ub(m, "iron", -5.5, 17, -13.5, 11, 1, 11, "pot_rim")
    ub(m, "meat", -4.2, 17, -12.2, 8.4, 0.5, 8.4, "stew")
    ub(m, "wood", 8, 0, -9, 4, 4, 3, "log_a")


def s_laundress(m, g):
    site(m)
    ub(m, "dwood", -7.5, 0, -14, 1, 10, 1, "tr_leg0")
    ub(m, "dwood", 6.5, 0, -14, 1, 10, 1, "tr_leg1")
    ub(m, "dwood", -7.5, 0, -4.5, 1, 10, 1, "tr_leg2")
    ub(m, "dwood", 6.5, 0, -4.5, 1, 10, 1, "tr_leg3")
    ub(m, "dwood", -7.5, 4, -13, 15, 1, 8, "tr_shelf")
    ub(m, "dwood", -7, 10, -14, 14, 4, 10, "trough")
    ub(m, "water", -6.2, 13.5, -13.2, 12.4, 0.5, 8.4, "trough_water")
    ub(m, "linen", -3.5, 14, -12, 7, 1.0, 5, "trough_linen")
    ub(m, "straw", -14, 0, -11, 6, 5, 6, "basket")
    ub(m, "linen", -13.5, 5, -10.5, 5, 1.5, 5, "basket_cloth")
    # the washing line (work only)
    m.part("site_w", "site", (0, 0, 0))
    ub(m, "wood", 14, 0, -9, 1.5, 27, 1.5, "post_a", "site_w")
    ub(m, "wood", 14, 0, 7, 1.5, 27, 1.5, "post_b", "site_w")
    ub(m, "rope", 14.5, 25, -9, 0.5, 0.5, 17, "line", "site_w")
    for i, (zc, mat) in enumerate(((-7.0, "linen"), (-2.5, "cloth_a"), (2.0, "linen"), (5.0, "cloth_b"))):
        ub(m, mat, 14.0, 16.5 if i % 2 == 0 else 17.5, zc, 1.0, 8.5 if i % 2 == 0 else 7.5, 3.5, f"wash{i}", "site_w")
    ub(m, "bucket", 9, 0, 3, 5.5, 5, 5.5, "wash_pail", "site_w")


def s_cleaner(m, g):
    site(m)
    ub(m, "water", -7, 0, -17, 14, 0.5, 12, "puddle")
    ub(m, "bucket", 8, 0, -13, 6, 6, 6, "bucket")
    ub(m, "water", 8.5, 6, -12.5, 5, 0.5, 5, "bucket_water")
    ub(m, "iron", 8, 6, -10.5, 6, 0.5, 0.5, "bucket_handle")


def s_woodcutter(m, g):
    site(m)
    ub(m, "bark", -4.5, 0, -22, 9, 9.5, 9, "stump")
    ub(m, "wood", -1.5, 9.5, -19, 3, 5, 3, "split_log")
    ub(m, "wood", 8, 0, -16, 3, 3, 2, "chip_a")
    ub(m, "wood", 11, 0, -9, 2.5, 2, 3, "chip_b")
    for i, (x, y) in enumerate(((-16, 0), (-16, 3.5), (-13, 0))):
        ub(m, "bark", x, y, -12, 3.5, 3.5, 8, f"pile{i}")
    ub(m, "iron", -2.5, 9.5, -24, 5, 0.5, 0.5, "wedge") if False else None


def s_farmer(m, g):
    site(m)
    ub(m, "soil", -12, 0, -26, 24, 1.5, 18, "bed")
    for i in range(4):
        ub(m, "soil", -11.5 + i * 6, 1.5, -26, 3, 1.5, 18, f"ridge{i}")
    for i in range(4):
        for j in range(2):
            ub(m, "veg", -10.5 + i * 6, 3.0, -23 + j * 8, 1.5, 3, 1.5, f"shoot{i}{j}")


def s_gardener(m, g):
    site(m)
    for t in range(4):
        m.part(f"site_t{t}", "site", (0, 0, 0))
    # t0 dug bed with a pit, t1 raked bed, t2 a rose hedge, t3 a flower bed
    ub(m, "soil", -12, 0, -24, 24, 2, 18, "dig_bed", "site_t0")
    ub(m, "soil", -3, 2, -19, 6, 0.5, 5, "dig_heap", "site_t0")
    ub(m, "soil", -12, 0, -24, 24, 2, 18, "rake_bed", "site_t1")
    for i in range(5):
        ub(m, "soil", -11 + i * 4.5, 2, -24, 1.5, 0.5, 18, f"rake_line{i}", "site_t1")
    ub(m, "soil", -9, 0, -20, 18, 2, 8, "hedge_bed", "site_t2")
    ub(m, "herb", -8, 2, -19.5, 16, 21, 7, "hedge", "site_t2")
    for i, (x, y) in enumerate(((-5, 17), (0, 21), (4, 15), (-2, 11), (6, 19))):
        ub(m, "flower", x, y, -20.2, 2, 2, 1.0, f"rose{i}", "site_t2")
    ub(m, "soil", -12, 0, -24, 24, 2, 16, "flower_bed", "site_t3")
    for i in range(6):
        ub(m, "herb", -10 + i * 4, 2, -21 + (i % 2) * 6, 1, 4, 1, f"stem{i}", "site_t3")
        ub(m, "flower", -11 + i * 4, 6, -21.5 + (i % 2) * 6, 3, 2, 3, f"bloom{i}", "site_t3")


def s_stablehand(m, g):
    site(m)
    m.part("site_t0", "site", (0, 0, 0))
    m.part("site_t1", "site", (0, 0, 0))
    ub(m, "straw", -9, 0, -21, 18, 5, 11, "hay_pile", "site_t0")
    ub(m, "straw", -6, 5, -19, 12, 2, 7, "pile_top", "site_t0")
    ub(m, "wood", 10, 0, -13, 5, 6, 5, "feed_tub", "site_t0")
    # the horse stands side-on, head to the left; its flank is what gets brushed
    P = "site_t1"
    ub(m, "horse", -16, 14, -27, 32, 12, 12, "h_body", P)
    ub(m, "horse", -15, 13, -26.5, 8, 1.5, 11, "h_belly", P) if False else None
    for i, (x, z) in enumerate(((-15, -26.5), (-15, -16), (11.5, -26.5), (11.5, -16))):
        ub(m, "horse", x, 1.5, z, 3.5, 12.5, 3.5, f"h_leg{i}", P)
        ub(m, "hoof", x - 0.25, 0, z - 0.25, 4, 1.5, 4, f"h_hoof{i}", P)
    m.part("horse_neck", P, (14, -25, -21), (0, 0, 0.75))
    m.box("horse_neck", "horse", -2.5, -12, -3, 5, 14, 6, key="h_neck")
    m.box("horse_neck", "mane", -3.5, -11, -1, 1.0, 11, 2, key="h_mane")
    m.part("horse_head", "horse_neck", (0, -12, 0), (0, 0, 1.55))
    m.box("horse_head", "horse", -2.5, -9, -2.5, 5, 10, 5, key="h_head")
    m.box("horse_head", "horse", -2.0, -12, -2.0, 4, 3, 4, key="h_muzzle")
    m.box("horse_head", "mane", -1.0, -1.5, -3.5, 2.0, 2.5, 1.0, key="h_ear_r")
    m.box("horse_head", "mane", -1.0, -1.5, 2.5, 2.0, 2.5, 1.0, key="h_ear_l")
    m.part("horse_tail", P, (-16, -25, -21), (0, 0, -0.15))
    m.box("horse_tail", "mane", -1.0, 0, -1.0, 2, 14, 2, key="h_tail")


SITES = dict(baker=s_baker, innkeeper=s_innkeeper, blacksmith=s_blacksmith, butcher=s_butcher, shipwright=s_shipwright, stonemason=s_stonemason, tailor=s_tailor, scribe=s_scribe,
             apothecary=s_apothecary, cook=s_cook, laundress=s_laundress, cleaner=s_cleaner, woodcutter=s_woodcutter, farmer=s_farmer,
             gardener=s_gardener, stablehand=s_stablehand)


# ---- the work: key frames in body space (origin at the hips, y down, -z front, right hand x < 0)

def two(rh, pitch, d, roll=0.0, **kw):
    """Both hands on a long 'up' tool tilted forward by pitch: the right at rh, the left d px up the shaft."""
    lh = up(rh, pitch, d, roll)
    return dict(rh=rh, lh=(lh[0] + 2.4, lh[1], lh[2]), tr=(pitch, roll), **kw)


def mk(**kw):
    return kw


ST = (0.12, -0.12)  # legs apart: one foot forward
J = []


def add(*a, **k):
    J.append(Job(*a, **k))


add("blacksmith", "Blacksmith", PALS["blacksmith"], b_blacksmith,
    rest=hands((-6.2, -4.0, -3.5), (5.5, -3.5, -3.5), tr=(0.15, 0)),
    work=[F(10, **hands((-5, -16, -3), (3.5, -6, -8.5), tr=(-0.5, 0), lean=0.05, hx=0.2, legs=ST)),
          F(4, **hands((-3.5, -6, -9), (3.5, -5.5, -8.5), tr=(1.45, 0), lean=0.3, dy=0.6, hx=0.35, legs=ST)),
          F(3, **hands((-4, -9, -8), (3.5, -6, -8.5), tr=(0.9, 0), lean=0.2, dy=0.2, hx=0.3, legs=ST)),
          F(9, **hands((-4.5, -13, -5), (3.5, -6, -8.5), tr=(0.1, 0), lean=0.1, hx=0.25, legs=ST))],
    tool_l="arm", idle="wipe", free="l", rolled=True, gloves=True, soot=1.0, shirt_style="plain", apron_stain=True, patches=True)

add("baker", "Baker", PALS["baker"], b_baker,
    rest=hands((-5.5, -3.5, -2.5), (4.5, -5.5, -6.5), wl=-0.6),
    work=[F(14, **hands((-3.0, -6.5, -8.0), (4.0, -6.0, -7.5), wl=-0.7, lean=0.15, hx=0.35, pr=(-0.4, 1, 0.2))),
          F(8, **hands((-2.2, -5.5, -7.2), (4.0, -6.0, -7.5), wl=-0.7, lean=0.25, hx=0.4, dy=0.4)),
          F(14, **hands((-3.2, -6.0, -6.4), (4.0, -6.0, -7.5), wl=-0.7, lean=0.15, hx=0.35, dy=0.0)),
          F(10, **hands((-0.8, -7.0, -8.0), (4.0, -6.0, -7.5), wl=-0.7, lean=0.2, hx=0.35, dy=0.3))],
    tool_r="arm", tool_l="arm", idle="wipe", free="r", flour=True, sleeveless=False, apron_pocket=True, rolled=True)

add("butcher", "Butcher", PALS["butcher"], b_butcher,
    rest=hands((-6.0, -4.0, -3.5), (5.5, -2.5, -2.5), tr=(0.2, 0)),
    work=[F(9, **hands((-5, -14, -4), (4.0, -4.0, -7.5), tr=(-0.4, 0), lean=0.05, hx=0.3, legs=ST)),
          F(3, **hands((-4.0, -6.0, -9), (4.0, -4.0, -7.5), tr=(1.3, 0), lean=0.35, dy=0.7, hx=0.45, legs=ST)),
          F(8, **hands((-4.0, -9.0, -6.5), (4.0, -4.0, -7.5), tr=(0.4, 0), lean=0.15, hx=0.35, legs=ST))],
    idle="stretch", free="l", rolled=True, apron_stain=True, apron_cloth=True, shirt_style="plain")

add("fisher", "Fisher", PALS["fisher"], b_fisher,
    rest=hands((-6.0, -4.5, -3.0), (6.0, -4.5, -3.0)),
    work=[F(12, **hands((-5.2, -9.5, -6.5), (5.2, -9.5, -6.5), wr=-0.4, lean=0.12, hx=0.4)),
          F(8, **hands((-3.0, -7.0, -7.5), (5.2, -9.0, -6.5), wr=0.2, lean=0.15, hx=0.45, dy=0.2)),
          F(10, **hands((-1.0, -6.0, -7.5), (5.2, -9.0, -6.5), wr=0.4, lean=0.15, hx=0.45)),
          F(10, **hands((-5.0, -9.0, -6.5), (3.0, -8.0, -7.0), wr=-0.2, lean=0.12, hx=0.4))],
    tool_r="arm", tool_l="arm", idle="look", free=None, shirt_style="stripes")

add("docker", "Docker", PALS["docker"], b_docker,
    rest=hands((-5.6, -5.0, -6.0), (5.6, -5.0, -6.0), aux=(0, 0, 0)),
    carry=dict(aux=(0, 0, 0)),
    work=[F(14, **hands((-5.8, -2.5, -7.0), (5.8, -2.5, -7.0), aux=(5.5, -1.0, 0), lean=0.55, hx=0.2, legs=ST)),
          F(16, **hands((-5.8, -8.5, -7.5), (5.8, -8.5, -7.5), aux=(-0.5, 0, 0), lean=0.05, hx=-0.1, dy=0.0, legs=ST)),
          F(14, **hands((-5.8, -10.5, -5.5), (5.8, -10.5, -5.5), aux=(-3.0, 1.5, 0), lean=-0.12, hx=-0.1, legs=ST)),
          F(14, **hands((-5.8, -6.0, -7.5), (5.8, -6.0, -7.5), aux=(2.0, -1.0, 0), lean=0.2, hx=0.1, legs=ST))],
    tool_r="arm", tool_l="arm", idle="stretch", free=None, rolled=True, sleeveless=True, shirt_style="vest", gloves=True)

add("shipwright", "Shipwright", PALS["shipwright"], b_shipwright,
    rest=hands((-6.0, -4.0, -3.5), (5.5, -4.5, -4.0), tr=(-0.7, 0)),
    work=[F(7, **hands((-2.5, -8.0, -5.5), (6.0, -4.5, -8.0), lean=0.28, hx=0.1, tr=(-0.9, 0), legs=ST)),
          F(7, **hands((-2.5, -7.5, -9.0), (6.0, -4.5, -8.0), lean=0.34, hx=0.12, tr=(-0.9, 0), legs=ST)),
          F(7, **hands((-2.5, -8.0, -5.5), (6.0, -4.5, -8.0), lean=0.28, hx=0.1, tr=(-0.9, 0), legs=ST)),
          F(7, **hands((-2.5, -7.5, -9.0), (6.0, -4.5, -8.0), lean=0.34, hx=0.12, tr=(-0.9, 0), legs=ST))],
    tool_r="up", tool_l="arm", idle="wipe", free="l", rolled=True, apron_cloth=True, patches=True)

add("stonemason", "Stonemason", PALS["stonemason"], b_stonemason,
    rest=hands((-6.0, -4.0, -3.5), (5.5, -4.0, -3.5), tr=(0.2, 0)),
    work=[F(7, **hands((-7.0, -11.5, -5.5), (3.2, -7.5, -8.0), tr=(-0.3, 0), lean=0.1, hx=0.08, legs=ST, wl=0.1)),
          F(3, **hands((-3.4, -7.8, -8.6), (3.2, -7.5, -8.0), tr=(0.4, 0), lean=0.2, dy=0.35, hx=0.12, legs=ST, wl=0.1)),
          F(4, **hands((-6.0, -9.5, -7.0), (3.2, -7.5, -8.0), tr=(-0.1, 0), lean=0.12, hx=0.08, legs=ST, wl=0.1)),
          F(3, **hands((-3.4, -7.8, -8.6), (3.2, -7.5, -8.0), tr=(0.4, 0), lean=0.2, dy=0.35, hx=0.12, legs=ST, wl=0.1))],
    tool_r="up", tool_l="arm", idle="wipe", free="r", rolled=True, soot=0.9, apron_cloth=True, gloves=True)

add("tailor", "Tailor", PALS["tailor"], b_tailor,
    rest=hands((-5.5, -5.0, -4.0), (5.5, -5.0, -4.0)),
    work=[F(12, **hands((-3.0, -6.5, -7.5), (4.5, -4.5, -6.5), wr=0.0, lean=0.12, hx=0.5)),
          F(6, **hands((-2.0, -4.5, -7.0), (4.5, -4.5, -6.5), wr=0.2, lean=0.14, hx=0.52)),
          F(12, **hands((-3.0, -6.8, -7.8), (4.5, -4.5, -6.5), wr=0.0, lean=0.12, hx=0.5)),
          F(6, **hands((-4.4, -8.0, -7.0), (4.5, -4.5, -6.5), wr=-0.2, lean=0.1, hx=0.45))],
    tool_r="arm", tool_l="arm", idle="look", free=None, glasses=True, shirt_style="vest", cuffs=True)

add("seller", "Market seller", PALS["seller"], b_seller,
    rest=hands((-5.5, -5.0, -4.0), (6.2, -4.0, -4.5), wl=-0.8, wr=-0.2),
    work=[F(14, **hands((-5.0, -15.0, -5.0), (6.2, -4.0, -4.5), wl=-0.8, lean=-0.06, hx=-0.15, hy=0.3)),
          F(10, **hands((-2.5, -9.0, -8.5), (6.2, -4.0, -4.5), wl=-0.8, lean=0.08, hx=0.1, hy=-0.2)),
          F(12, **hands((-5.0, -14.0, -5.5), (6.2, -4.0, -4.5), wl=-0.8, lean=-0.04, hx=-0.2, hy=-0.3)),
          F(16, **hands((-3.0, -6.5, -8.0), (5.0, -6.0, -7.5), wl=-0.8, lean=0.1, hx=0.2, hy=0.0))],
    tool_r="arm", tool_l="arm", idle="hip", free="r", shirt_style="vest", apron_pocket=True, apron_cloth=True)

add("innkeeper", "Innkeeper", PALS["innkeeper"], b_innkeeper,
    rest=hands((-5.0, -5.0, -5.0), (4.5, -4.5, -5.0), tr=(0.0, 0)),
    work=[F(8, **hands((-3.0, -7.0, -7.5), (2.0, -7.5, -7.5), tr=(0.0, 0), hx=0.25, lean=0.05)),
          F(8, **hands((-3.0, -7.0, -7.5), (0.5, -9.0, -7.0), tr=(0.0, 0), hx=0.2, lean=0.05)),
          F(8, **hands((-3.0, -7.0, -7.5), (-1.0, -7.5, -7.8), tr=(0.0, 0), hx=0.25, lean=0.05)),
          F(8, **hands((-3.0, -7.0, -7.5), (0.8, -6.0, -7.5), tr=(0.0, 0), hx=0.3, lean=0.05)),
          F(26, **hands((-5.5, -11.0, -6.5), (4.5, -4.5, -5.0), tr=(-0.2, 0), hx=-0.1, hy=0.3, lean=-0.05))],
    tool_r="up", tool_l="arm", idle="hip", free="l", rolled=True, shirt_style="vest", cuffs=False, apron_cloth=True)

add("scribe", "Scribe", PALS["scribe"], b_scribe,
    rest=hands((-5.0, -5.5, -4.0), (5.0, -5.0, -5.5), tr=(0.2, 0)),
    work=[F(10, **hands((-2.5, -8.0, -7.4), (4.8, -4.5, -6.8), tr=(0.9, 0), hx=0.45, lean=0.1, aux=(0, 0, -0.25))),
          F(8, **hands((-1.0, -7.8, -7.6), (4.8, -4.5, -6.8), tr=(0.9, 0), hx=0.5, lean=0.1, aux=(0, 0, -0.25))),
          F(8, **hands((-2.0, -7.2, -7.6), (4.8, -4.5, -6.8), tr=(0.8, 0), hx=0.5, lean=0.1, aux=(0, 0, -0.25))),
          F(14, **hands((-4.0, -10.5, -6.5), (4.8, -4.5, -6.8), tr=(0.3, 0), hx=0.15, hy=0.25, lean=0.05, aux=(0, 0, -0.25)))],
    tool_r="up", tool_l="arm", idle="look", free=None, glasses=True, shirt_style="vest", hat_always=False, cuffs=True)

add("apothecary", "Apothecary", PALS["apothecary"], b_apothecary,
    rest=hands((-5.0, -5.0, -4.0), (5.0, -5.0, -6.0), tr=(0.1, 0)),
    work=[F(7, **hands((-2.0, -9.0, -7.0), (5.0, -4.5, -8.0), tr=(0.15, 0.15), hx=0.4, lean=0.12)),
          F(7, **hands((-0.3, -8.0, -8.0), (5.0, -4.5, -8.0), tr=(0.15, 0.0), hx=0.4, lean=0.12)),
          F(7, **hands((-2.0, -7.0, -7.0), (5.0, -4.5, -8.0), tr=(0.15, -0.15), hx=0.4, lean=0.12)),
          F(7, **hands((-3.4, -8.0, -6.2), (5.0, -4.5, -8.0), tr=(0.15, 0.0), hx=0.4, lean=0.12)),
          F(24, **hands((-3.0, -12.5, -6.5), (5.0, -4.5, -8.0), tr=(0.4, 0), hx=0.1, hy=-0.3, lean=0.05))],
    tool_r="up", tool_l="arm", idle="look", free=None, cuffs=True, shirt_style="plain", hat_always=True)

add("farmer", "Farmer", PALS["farmer"], b_farmer,
    rest=two((-1.4, -4.0, -4.5), 0.25, 8.0),
    work=[F(11, **two((-1.4, -12.0, -3.0), -0.7, 8.0, hx=0.0, lean=-0.1, legs=ST)),
          F(5, **two((-1.4, -6.0, -8.5), 1.45, 8.0, lean=0.45, dy=0.5, hx=0.4, legs=ST)),
          F(6, **two((-1.4, -5.0, -7.0), 1.75, 8.0, lean=0.5, dy=0.4, hx=0.4, legs=ST)),
          F(10, **two((-1.4, -9.0, -5.0), 0.6, 8.0, lean=0.2, legs=ST))],
    tool_r="up", tool_l="arm", idle="stretch", free=None, rolled=True, gloves=False, shirt_style="plain", patches=True, sleeveless=False)

add("watercarrier", "Water carrier", PALS["watercarrier"], b_watercarrier,
    rest=hands((-7.6, -10.0, -1.0), (7.6, -10.0, -1.0), tr=(0.0, 0)),
    work=[F(30, **hands((-7.6, -10.0, -1.0), (7.6, -10.0, -1.0), tr=(0.0, 0), hy=0.3, legs=(0.0, 0.0))),
          F(14, **hands((-6.0, -6.0, -6.5), (7.6, -10.0, -1.0), tr=(0.6, 0), hx=0.25, lean=0.1, hy=0.0)),
          F(12, **hands((-2.5, -5.5, -8.0), (7.6, -10.0, -1.0), tr=(1.0, 0), hx=0.35, lean=0.14, hy=0.0)),
          F(14, **hands((-5.5, -9.0, -5.5), (7.6, -10.0, -1.0), tr=(0.4, 0), hx=0.2, lean=0.08, hy=-0.2))],
    carry=hands((-7.6, -10.0, -1.0), (7.6, -10.0, -1.0), tr=(0.0, 0)),
    tool_r="up", tool_l="arm", idle="look", free=None, rolled=True, shirt_style="plain")

add("sweeper", "Street sweeper", PALS["sweeper"], b_sweeper,
    rest=two((-1.4, -4.5, -5.0), -0.1, 8.0),
    carry=two((-6.0, -6.0, -2.0), 0.0, 8.0),
    work=[F(14, **two((-2.4, -3.5, -5.5), -0.4, 8.0, lean=0.18, yaw=0.3, hx=0.1, legs=ST)),
          F(14, **two((-0.4, -3.5, -5.5), -0.4, 8.0, lean=0.18, yaw=-0.3, hx=0.1, legs=ST))],
    tool_r="up", tool_l="arm", idle="stretch", free=None, rolled=True, shirt_style="plain", patches=True, apron_stain=True)

add("lamplighter", "Lamplighter", PALS["lamplighter"], b_lamplighter,
    rest=hands((-6.2, -5.0, -3.0), (5.8, -4.0, -3.5), tr=(0.12, 0)),
    work=[F(14, **hands((-4.0, -9.0, -6.5), (5.5, -4.5, -3.5), tr=(0.15, 0), hx=-0.1, lean=0.0)),
          F(16, **hands((-3.0, -15.0, -5.5), (5.5, -4.5, -3.5), tr=(0.25, 0), hx=-0.6, lean=-0.1)),
          F(18, **hands((-3.0, -16.5, -5.5), (5.5, -4.5, -3.5), tr=(0.3, 0), hx=-0.65, lean=-0.12)),
          F(12, **hands((-4.0, -9.0, -6.5), (5.5, -4.5, -3.5), tr=(0.15, 0), hx=-0.1))],
    tool_r="up", tool_l="arm", idle="wipe", free="l", cuffs=True, shirt_style="vest")

add("crier", "Town crier", PALS["crier"], b_crier,
    rest=hands((-5.5, -5.5, -4.5), (5.0, -3.5, -6.0), tr=(0.2, 0), tl=(0.5, 0)),
    work=[F(12, **hands((-5.5, -14.0, -4.5), (4.5, -3.5, -7.0), tr=(-0.5, -0.1), tl=(0.8, 0), hx=-0.15, lean=-0.06)),
          F(3, **hands((-5.5, -14.5, -4.5), (4.5, -3.5, -7.0), tr=(0.5, 0.1), tl=(0.8, 0), hx=-0.15, lean=-0.06)),
          F(3, **hands((-5.5, -14.0, -4.5), (4.5, -3.5, -7.0), tr=(-0.5, -0.1), tl=(0.8, 0), hx=-0.15, lean=-0.06)),
          F(3, **hands((-5.5, -14.5, -4.5), (4.5, -3.5, -7.0), tr=(0.5, 0.1), tl=(0.8, 0), hx=-0.15, lean=-0.06)),
          F(14, **hands((-5.5, -9.0, -5.5), (3.5, -5.0, -7.0), tr=(0.3, 0), tl=(0.9, 0), hx=0.35, lean=0.05)),
          F(26, **hands((-5.5, -9.0, -5.5), (3.5, -5.0, -7.0), tr=(0.3, 0), tl=(0.9, 0), hx=0.35, lean=0.05))],
    tool_r="up", tool_l="up", idle="look", free=None, cuffs=True, shirt_style="vest", sash=True)

add("carter", "Carter", PALS["carter"], b_carter,
    rest=hands((-6.0, -4.5, -3.5), (5.5, -5.0, -5.0), tr=(0.2, 0)),
    work=[F(30, **hands((-6.0, -4.5, -3.5), (5.5, -5.5, -6.5), tr=(0.2, 0), hy=0.3, lean=-0.1, legs=(0.12, -0.12))),
          F(7, **hands((-5.0, -14.0, -4.5), (5.5, -5.5, -6.5), tr=(-0.6, 0), hx=-0.1, lean=-0.1)),
          F(4, **hands((-3.5, -8.5, -9.0), (5.5, -5.5, -6.5), tr=(1.5, 0), hx=0.2, lean=0.15)),
          F(14, **hands((-6.0, -4.5, -3.5), (5.0, -3.5, -7.0), tr=(0.2, 0), hy=-0.3, lean=-0.05, legs=(0.12, -0.12)))],
    tool_r="up", tool_l="arm", idle="hip", free="l", rolled=False, shirt_style="jerkin", gloves=True, patches=True, apron_stain=True)

add("caretaker", "Caretaker", PALS["lamplighter"], b_caretaker,
    rest=hands((-6.0, -4.0, -3.0), (5.8, -6.0, -4.5), tr=(0.2, 0), wl=-0.3),
    work=[F(14, **hands((-5.0, -8.0, -6.5), (4.0, -8.5, -7.0), tr=(0.6, 0), wl=-0.3, hx=0.1, lean=0.05)),
          F(5, **hands((-2.8, -8.2, -8.8), (4.0, -8.5, -7.0), tr=(1.2, 0), wl=-0.3, hx=0.15, lean=0.12)),
          F(5, **hands((-4.0, -8.5, -7.5), (4.0, -9.5, -7.0), tr=(0.7, 0), wl=0.0, hx=0.15, lean=0.08)),
          F(5, **hands((-2.8, -8.2, -8.8), (4.0, -8.5, -7.0), tr=(1.2, 0), wl=-0.3, hx=0.15, lean=0.12)),
          F(26, **hands((-6.0, -4.0, -3.0), (4.0, -12.0, -6.5), tr=(0.2, 0), wl=0.3, hx=-0.1, hy=0.4, lean=0.0))],
    tool_r="up", tool_l="arm", idle="look", free=None, cuffs=True, shirt_style="vest", sash=True)

add("cleaner", "Scrubber", PALS["sweeper"], b_cleaner,
    rest=two((-1.4, -4.5, -5.0), -0.1, 5.5),
    carry=two((-6.0, -6.0, -2.0), 0.0, 5.5),
    work=[F(12, **two((-2.4, -3.0, -7.0), -0.5, 5.5, lean=0.32, dy=0.3, yaw=0.25, hx=0.05, legs=ST)),
          F(12, **two((-0.4, -3.0, -7.0), -0.5, 5.5, lean=0.32, dy=0.3, yaw=-0.25, hx=0.05, legs=ST))],
    tool_r="up", tool_l="arm", idle="stretch", free=None, rolled=True, shirt_style="plain", apron_stain=True, patches=True)

add("cook", "Cook", PALS["baker"], b_cook,
    rest=hands((-5.0, -6.0, -5.0), (5.0, -5.0, -5.5), tr=(0.4, 0)),
    work=[F(7, **hands((-3.0, -9.0, -7.0), (5.0, -4.5, -7.5), tr=(0.5, 0.2), hx=0.4, lean=0.1)),
          F(7, **hands((-1.0, -8.5, -8.5), (5.0, -4.5, -7.5), tr=(0.5, 0.0), hx=0.4, lean=0.1)),
          F(7, **hands((-2.0, -9.0, -7.0), (5.0, -4.5, -7.5), tr=(0.5, -0.2), hx=0.4, lean=0.1)),
          F(7, **hands((-4.0, -8.5, -6.0), (5.0, -4.5, -7.5), tr=(0.5, 0.0), hx=0.4, lean=0.1)),
          F(30, **hands((-5.5, -12.0, -6.0), (5.0, -4.5, -7.5), tr=(0.3, 0), hx=0.0, hy=0.3, lean=0.0))],
    tool_r="up", tool_l="arm", idle="wipe", free="l", rolled=True, flour=False, apron_pocket=True, apron_stain=True, shirt_style="plain")

add("stablehand", "Stable hand", PALS["farmer"], b_stablehand,
    rest=two((-1.4, -4.0, -4.5), 0.25, 8.0, task=0),
    work=[F(10, task=0, **two((-1.4, -5.0, -9.0), 0.2, 9.0, lean=0.4, dy=0.3, hx=0.35, legs=ST)),
          F(8, task=0, **two((-1.4, -10.5, -6.0), -0.4, 9.0, lean=0.1, hx=0.1, legs=ST)),
          F(10, task=0, **two((-1.4, -13.0, -4.5), -1.2, 9.0, lean=-0.15, hx=-0.2, legs=ST)),
          F(7, task=0, **two((-1.4, -8.0, -7.0), 0.1, 9.0, lean=0.25, hx=0.2, legs=ST)),
          # task 1: brushing the horse's flank in long strokes, the left hand on its withers
          F(11, task=1, **hands((-7.0, -9.0, -9.0), (3.0, -13.0, -8.0), tr=(1.45, 0), tl=(0, 0), wl=0.2, lean=0.18, hx=0.25, yaw=0.12, legs=ST)),
          F(11, task=1, **hands((-3.0, -13.0, -9.0), (3.0, -13.0, -8.0), tr=(1.45, 0), tl=(0, 0), wl=0.2, lean=0.2, hx=0.2, yaw=-0.12, dy=0.2, legs=ST)),
          F(11, task=1, **hands((-7.0, -11.0, -9.0), (3.0, -13.0, -8.0), tr=(1.45, 0), tl=(0, 0), wl=0.2, lean=0.18, hx=0.25, yaw=0.12, legs=ST)),
          F(11, task=1, **hands((-2.5, -12.0, -9.0), (3.0, -13.0, -8.0), tr=(1.45, 0), tl=(0, 0), wl=0.2, lean=0.2, hx=0.2, yaw=-0.12, dy=0.2, legs=ST))],
    tool_r="up", tool_l="arm", idle="stretch", free=None, rolled=True, shirt_style="vest", patches=True, gloves=True)

add("gardener", "Gardener", PALS["farmer"], b_gardener,
    rest=hands((-6.0, -4.5, -3.5), (5.6, -5.0, -4.5), tr=(0.2, 0)),
    work=[  # task 0: digging with the spade
          F(9, task=0, **hands((-1.6, -7.0, -6.5), (1.8, -7.0, -6.0), tr=(0.1, 0), lean=0.25, hx=0.3, legs=ST)),
          F(6, task=0, **hands((-1.6, -4.5, -9.0), (1.8, -7.5, -8.5), tr=(0.12, 0), lean=0.4, dy=0.7, hx=0.45, legs=ST)),
          F(8, task=0, **hands((-1.6, -9.5, -6.0), (1.8, -10.0, -5.5), tr=(-0.4, 0), lean=0.1, hx=0.15, legs=ST)),
          F(8, task=0, **hands((-1.6, -7.0, -6.5), (1.8, -7.0, -6.0), tr=(0.1, 0), lean=0.25, hx=0.3, legs=ST)),
          # task 1: raking, both hands on the shaft, pulling back and forward
          F(12, task=1, **two((-1.4, -4.5, -7.0), -0.6, 9.0, lean=0.3, hx=0.35, legs=ST)),
          F(12, task=1, **two((-1.4, -4.0, -4.5), -0.8, 9.0, lean=0.22, hx=0.35, legs=ST)),
          F(12, task=1, **two((-1.4, -4.5, -7.0), -0.6, 9.0, lean=0.3, hx=0.35, legs=ST)),
          # task 2: pruning with shears, the left hand holding the branch
          F(10, task=2, **hands((-3.5, -13.5, -6.5), (3.0, -14.5, -6.0), wr=0.2, hx=-0.35, lean=-0.05)),
          F(3, task=2, **hands((-3.5, -13.5, -6.5), (3.0, -14.5, -6.0), wr=0.9, hx=-0.35, lean=-0.05)),
          F(10, task=2, **hands((-3.5, -13.5, -6.5), (3.0, -14.5, -6.0), wr=0.2, hx=-0.4, lean=-0.05)),
          F(3, task=2, **hands((-3.0, -12.5, -7.0), (3.0, -14.5, -6.0), wr=0.9, hx=-0.35, lean=-0.05)),
          # task 3: watering, the can tipped over the beds
          F(14, task=3, **hands((-2.5, -6.5, -5.0), (3.5, -6.0, -6.5), wl=-0.3, lean=0.1, hx=0.3, legs=ST)),
          F(20, task=3, **hands((-2.5, -7.0, -6.0), (3.5, -8.0, -8.5), wl=0.5, lean=0.18, hx=0.45, legs=ST)),
          F(12, task=3, **hands((-2.5, -6.5, -5.0), (3.5, -6.0, -6.5), wl=-0.3, lean=0.1, hx=0.3, legs=ST))],
    carry=dict(task=0, **hands((-6.0, -4.5, -3.5), (5.0, -5.0, -5.5), tr=(0.2, 0))),
    tool_r="up", tool_l="arm", idle="wipe", free="l", rolled=True, gloves=True, shirt_style="plain", patches=True)

add("laundress", "Laundress", PALS["watercarrier"], b_laundress,
    rest=hands((-5.0, -4.5, -4.0), (5.0, -4.5, -4.0)),
    work=[F(8, **hands((-3.0, -3.0, -8.0), (3.0, -3.0, -8.0), wr=0.3, wl=0.3, lean=0.3, hx=0.4)),
          F(8, **hands((-2.0, -3.4, -7.0), (4.0, -3.0, -8.5), wr=0.3, wl=0.3, lean=0.3, hx=0.4, dy=0.3)),
          F(8, **hands((-4.0, -3.0, -8.5), (2.0, -3.4, -7.0), wr=0.3, wl=0.3, lean=0.3, hx=0.4, dy=0.3)),
          F(14, **hands((-3.5, -9.0, -6.5), (3.5, -9.0, -6.5), wr=-0.2, wl=-0.2, lean=0.05, hx=0.1))],
    tool_r="arm", tool_l="arm", idle="stretch", free=None, rolled=True, apron_cloth=True)

add("candlekeeper", "Candle keeper", PALS["scribe"], b_candlekeeper,
    rest=hands((-6.0, -4.5, -3.5), (5.5, -6.5, -5.5), tr=(0.15, 0), tl=(0.0, 0)),
    work=[F(14, **hands((-3.5, -9.0, -6.5), (4.0, -8.0, -6.5), tr=(0.2, 0), tl=(0.0, 0), hx=-0.1)),
          F(16, **hands((-3.0, -16.5, -5.5), (4.0, -8.0, -6.5), tr=(0.2, 0), tl=(0.0, 0), hx=-0.6, lean=-0.1)),
          F(10, **hands((-3.5, -9.0, -6.5), (4.0, -8.0, -6.5), tr=(0.2, 0), tl=(0.0, 0), hx=0.1)),
          F(10, **hands((-5.0, -8.0, -5.5), (3.0, -14.0, -6.5), tr=(0.2, 0), tl=(0.0, 0), hx=-0.4, lean=-0.06)),
          F(14, **hands((-5.0, -8.0, -5.5), (3.0, -14.0, -6.5), tr=(0.2, 0), tl=(0.0, 0), hx=-0.4, lean=-0.06))],
    tool_r="up", tool_l="up", idle="look", free=None, cuffs=True, shirt_style="plain")

add("woodcutter", "Woodcutter", PALS["carter"], b_woodcutter,
    rest=hands((-6.0, -4.5, -3.5), (5.5, -3.5, -3.5), tr=(0.3, 0)),
    carry=dict(task=1, **hands((-5.4, -5.0, -7.0), (5.4, -5.0, -7.0), tr=(0.3, 0))),
    work=[F(10, task=0, **hands((-5, -15, -4), (4.5, -3.5, -7.5), tr=(-0.5, 0), lean=0.05, hx=0.25, legs=ST)),
          F(3, task=0, **hands((-3.5, -6.0, -9), (4.5, -3.5, -7.5), tr=(1.45, 0), lean=0.38, dy=0.7, hx=0.45, legs=ST)),
          F(8, task=0, **hands((-4.0, -9.5, -7), (4.5, -3.5, -7.5), tr=(0.6, 0), lean=0.15, hx=0.3, legs=ST)),
          F(8, task=0, **hands((-4.5, -13.0, -5), (4.5, -3.5, -7.5), tr=(0.1, 0), lean=0.1, hx=0.25, legs=ST))],
    tool_r="up", tool_l="arm", idle="wipe", free="l", rolled=True, gloves=True, shirt_style="jerkin", patches=True)

JOBS = J
JOB_INDEX = {j.id: i for i, j in enumerate(JOBS)}
BY_ID = {j.id: j for j in JOBS}


# ------------------------------------------------------------------------------------------------ build, paint, output

LINES = {
    "blacksmith": ("The hearth never goes cold, even if the gates are shut. Iron doesn't care who is let in.", "Mind the sparks. The Capital is closed for now, but the smith still has to eat."),
    "baker": ("Loaves for the Capital, and nobody to buy them past the gates. I bake anyway.", "Flour on your sleeve? Welcome to my trade. The city is closed for now, but bread keeps."),
    "butcher": ("Fresh today. The Capital is closed to strangers, but my regulars still want their cuts.", "Don't lean on the block. This cleaver is sharper than the gate guards' tempers."),
    "fisher": ("Mending nets while the harbour waits. The Capital is closed for now, the sea isn't.", "The catch was thin, and the quay is quiet. Closed gates mean fewer ships."),
    "docker": ("Crates up, crates down. With the Capital closed there's less coming in, but my back doesn't notice.", "Watch your feet! Heavy load. The harbour keeps working, whatever the gate says."),
    "shipwright": ("Good oak, good ships. Mind the sawdust. The Capital is closed for now, but hulls still need building.", "A plank cut true saves a ship. Come back when the city opens, and I'll show you the slip."),
    "stonemason": ("Every stone in these walls was dressed by hand. The Capital is closed for now, so I keep chiselling.", "Tap, tap, tap. A mason's patience is what holds the city up."),
    "tailor": ("Silk for the nobles, wool for the rest. The Capital is closed for now, so I mend what I can.", "Hold still, I'm only measuring. Everybody in the city needs a hem let down sooner or later."),
    "seller": ("Fresh apples, sweet and crisp! The Capital is closed for now, but the market is open to you.", "Come closer, come closer! Best prices in the city, and there is nobody else to buy."),
    "innkeeper": ("A mug is waiting for you. The Capital is closed for now, but a good inn never is.", "Mind the floor, I've just wiped it. Ale, stew, a bed: come back when the gates open."),
    "scribe": ("Hush, the ledger needs finishing. The Capital is closed for now, and every scroll says so.", "Names, dates, quantities. The city runs on ink. Please don't jog my elbow."),
    "apothecary": ("Feverfew, yarrow, a pinch of salt. The Capital is closed for now, but ailments aren't.", "Don't touch the green jar. The Capital is closed, but the sick still come knocking."),
    "farmer": ("The soil here is good, if the weather holds. The Capital is closed for now, but the crops still grow.", "Row by row, that's how it's done. Everyone in the city eats because someone hoes."),
    "watercarrier": ("Fresh from the well! The Capital is closed for now, but everyone is still thirsty.", "Mind the buckets, they slosh. Two at a time, up and down these streets, every day."),
    "sweeper": ("Sweep, sweep. The Capital is closed for now, but the dust doesn't care.", "Streets don't clean themselves. Watch your boots, friend."),
    "lamplighter": ("When dusk falls, I'm the one who lights the city. The Capital is closed for now, but the lamps burn.", "Lamp after lamp, all along the street. A dark city is a poor one."),
    "crier": ("Hear ye! The Capital is closed for now, by order of the crown! Hear ye!", "Hear ye, hear ye! Open the gates, close the gates: the crier only reads what's written."),
    "carter": ("Easy, boy, easy. The Capital is closed for now, but cargo still has to roll.", "Mind the wheels. This road has seen a thousand carts and not one of them on time."),
    "caretaker": ("Keys, locks, torches, hinges: all in order. The Capital is closed for now, and I keep the castle ready.", "Every door in this castle squeaks eventually. I'm the one who hears it first."),
    "cleaner": ("Scrub, scrub. The Capital is closed for now, so the floors are mine alone.", "Careful, the stones are wet. The castle doesn't clean itself."),
    "cook": ("Stew for the household, and nobody to taste it. The Capital is closed for now.", "Out of my kitchen unless you're carrying onions. The royal table waits for no one."),
    "stablehand": ("The horses are fed and brushed. The Capital is closed for now, but they still need their hay.", "Easy now. Hay by the forkful, that's the whole of my work. Mind the hooves."),
    "gardener": ("Roses want pruning, beds want digging. The Capital is closed for now, but spring isn't.", "Mind the flower beds, please. Every bloom here is the queen's favourite."),
    "laundress": ("Linen for the whole castle, washed by my hands. The Capital is closed for now.", "Don't splash me! The royal sheets are due by noon."),
    "candlekeeper": ("Not a candle burns out in this castle without my knowing. The Capital is closed for now.", "A flame at each hall, a spare in each sconce. The castle never sleeps in the dark."),
    "woodcutter": ("Firewood for the great hall, one log at a time. The Capital is closed for now.", "Chop, stack, carry. The castle burns a forest every winter."),
}
assert set(LINES) == set(JOB_INDEX), set(JOB_INDEX) ^ set(LINES)

class QModel(Model):
    """Box sizes snap to whole texels (halves of a unit at k = 2)."""

    def box(self, pname, mat, x, y, z, w, hh, d, mirror=False, key=None):
        q = lambda v: v if v == 0 else max(0.5, round(v * 2) / 2)
        Model.box(self, pname, mat, x, y, z, q(w), q(hh), q(d), mirror, key)


def build(job, g):
    m = QModel(f"{job.id}_{GENDERS[g]}", (128, 128), K, lambda mat, q: m.painter(mat, q))
    build_body(m, g)
    job.build(m, g)
    if job.id in SITES:
        SITES[job.id](m, g)
    return m


def pack_any(m):
    for hgt in (128, 160, 192, 256, 320, 384):
        try:
            m.size = (128, hgt)
            return pack(m.parts, 128, hgt)
        except AssertionError:
            continue
    raise AssertionError("no texture size fits " + m.name)


def camel(i):
    return i


def skin_path(job, g, n):
    return TEX / f"entity/capital/worker/{job.id}_{GENDERS[g]}_{n}.png"


ALL = {0: {}, 1: {}}
MODELS = {}


def prepare():
    java_jobs = re.findall(r'[A-Z_]+\("(\w+)"\)', (ROOT / "src/main/java/com/mechanical/capital/WorkerJob.java").read_text())
    assert java_jobs == [j.id for j in JOBS], (java_jobs, [j.id for j in JOBS])
    for job in JOBS:
        for g in (0, 1):
            m = build(job, g)
            keys = [c["key"] for p in m.parts for c in p["cubes"]]
            assert len(keys) == len(set(keys)), (job.id, [k for k in keys if keys.count(k) > 1])  # one UV rectangle per key
            MODELS[(job.id, g)] = (m, pack_any(m))
            ALL[g][job.id] = solve_job(job, g)


def paint_skin(job, g, n):
    m, uv = MODELS[(job.id, g)]
    S = variant(job, g, n)
    S.covered = covered(m, S)
    m.painter = make_painter(S)
    return paint(m.parts, uv, m.size, K), S


def f5(v):
    return f"{v:.4f}F".replace("-0.0000F", "0.0F")


NL = chr(10)


def write_poses():
    jobs_s = ", ".join(f'"{j.id}"' for j in JOBS)
    out = [f"""package com.mechanical.client.capital;

/**
 * GENERATED by scripts/gen_capital_workers.py. Do not edit. FRAMES[gender][job][mode][frame][field]: mode 0 break, 1 carrying on the
 * move, 2 work loop; fields: {', '.join(FIELDS)}
 * (dur ticks; right arm upper x y z, forearm x y z; left the same; lean (body x), dy (px), yaw (body), head x, y; tool right x y z,
 * tool left x y z; aux dy, dz, rot x; legs right x, left x; task = which gardener's/woodcutter's tool set shows).
 * Kept as strings (parsed once) because a float array this size would not fit a method's bytecode.
 */
final class CapitalWorkerPoses {{
    static final String[] JOBS = {{{jobs_s}}};
    static final int FIELDS = {len(FIELDS)};
    static final float[][][][][] FRAMES = {{"""]
    for g in (0, 1):
        out.append("        { // " + ("male" if g == 0 else "female"))
        for job in JOBS:
            modes = []
            for md in (0, 1, 2):
                modes.append('"' + ";".join(",".join(f"{v:.4f}" for v in fr) for fr in ALL[g][job.id][md]) + '"')
            out.append("            job( // " + job.id + NL + "                " + ("," + NL + "                ").join(modes) + "),")
        out.append("        },")
    out.append("""    };

    private static float[][][] job(String... modes) {
        float[][][] out = new float[modes.length][][];
        for (int i = 0; i < modes.length; i++) {
            String[] frames = modes[i].split(";");
            out[i] = new float[frames.length][];
            for (int j = 0; j < frames.length; j++) {
                String[] vs = frames[j].split(",");
                out[i][j] = new float[vs.length];
                for (int k = 0; k < vs.length; k++) out[i][j][k] = Float.parseFloat(vs[k]);
            }
        }
        return out;
    }

    private CapitalWorkerPoses() {}
}
""")
    (JAVA / "CapitalWorkerPoses.java").write_text(NL.join(out), encoding="utf-8")


def egg(path):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    base, spots = C["tan"], C["blue"]
    for y in range(16):
        for x in range(16):
            dx, dy = (x - 7.5) / 6.2, (y - 8.6) / 7.4
            if dx * dx + dy * dy <= 1:
                t = 0.5 - 0.5 * (dx * 0.6 + dy * 0.8)
                px[x, y] = (*lerp(shade(base, 0.6), shade(base, 1.5), t), 255)
                if h(x, y, 17) > 0.72:
                    px[x, y] = (*spots, 255)
                if 9 <= y <= 11 and h(x, y, 3) > 0.2:
                    px[x, y] = (*C["rust"], 255)
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path)


def write_lang():
    p = A / "lang/en_us.json"
    t = p.read_text(encoding="utf-8")
    anchor_key = '"item.mechanical.capital_guard_captain_spawn_egg"'
    lines = []
    if '"entity.mechanical.capital_worker"' not in t:
        lines.append('  "entity.mechanical.capital_worker": "Capital Worker",')
        lines.append('  "item.mechanical.capital_worker_spawn_egg": "Capital Worker Spawn Egg",')
        for j in JOBS:
            a, b = LINES[j.id]
            lines.append(f'  "entity.mechanical.capital_worker.{j.id}.line.a": {json_s(a)},')
            lines.append(f'  "entity.mechanical.capital_worker.{j.id}.line.b": {json_s(b)},')
    if lines:
        idx = t.index(anchor_key)
        eol = t.index("\n", idx) + 1
        t = t[:eol] + "\n".join(lines) + "\n" + t[eol:]
        p.write_text(t, encoding="utf-8")


def json_s(s):
    import json
    return json.dumps(s, ensure_ascii=False)


def write_geometry():
    methods, cases = [], []
    for ji, job in enumerate(JOBS):
        for g in (0, 1):
            m, uv = MODELS[(job.id, g)]
            name = f"{job.id}{'MF'[g]}"
            methods.append(java_method(name, m.parts, uv, m.size))
            cases.append(f"            case {ji * 2 + g} -> {name}();")
    methods.append("    static LayerDefinition of(int job, int gender) {\n        return switch (job * 2 + gender) {\n" + "\n".join(cases)
                   + "\n            default -> throw new IllegalArgumentException();\n        };\n    }\n")
    write_java(JAVA / "CapitalWorkerGeometry.java", "com.mechanical.client.capital", "CapitalWorkerGeometry", "scripts/gen_capital_workers.py", methods)


def write_all():
    for job in JOBS:
        for g in (0, 1):
            for n in range(SKINS_PER):
                img, _ = paint_skin(job, g, n)
                p = skin_path(job, g, n)
                p.parent.mkdir(parents=True, exist_ok=True)
                img.save(p, optimize=True)
    write_geometry()
    write_poses()
    egg(TEX / "item/capital_worker_spawn_egg.png")
    (A / "items/capital_worker_spawn_egg.json").write_text(
        '{\n  "model": {\n    "type": "minecraft:model",\n    "model": "mechanical:item/capital_worker_spawn_egg"\n  }\n}\n', encoding="utf-8")
    (A / "models/item/capital_worker_spawn_egg.json").write_text(
        '{\n  "parent": "minecraft:item/generated",\n  "textures": {\n    "layer0": "mechanical:item/capital_worker_spawn_egg"\n  }\n}\n', encoding="utf-8")
    write_lang()


# ------------------------------------------------------------------------------------------------ previews

def knees(dy, hip, ln):
    """The same rule as CapitalWorkerModel: the body sinks by dy, the knees bend so the feet stay put."""
    a = math.acos(max(0.0, min(1.0, 1.0 - dy / ln))) if dy > 0 else 0.0
    return hip - a, max(0.0, hip) * 1.2 + 0.1 + 2 * a


def posed(job, g, mode, t):
    """pose dict for model_preview.texels and the visible parts for the keyframe state at t."""
    s = pose_at(job, g, mode, t)
    ln = BODY[g]["l"]
    w = 0.4 * s["trx"], 0.4 * s["tlx"]
    hr, kr = knees(max(0.0, s["dy"]), s["legr"], ln)
    hl, kl = knees(max(0.0, s["dy"]), s["legl"], ln)
    dy = s["dy"]
    P = {"body": ((0, dy, 0), (s["lean"], s["yaw"], 0)), "head": ((0, 0, 0), (s["hx"], s["hy"], 0)),
         "right_arm": ((0, 0, 0), (s["rax"], s["ray"], s["raz"])), "right_fore": ((0, 0, 0), (s["rfx"], s["rfy"], s["rfz"])),
         "left_arm": ((0, 0, 0), (s["lax"], s["lay"], s["laz"])), "left_fore": ((0, 0, 0), (s["lfx"], s["lfy"], s["lfz"])),
         "right_hand": ((0, 0, 0), (w[0], 0, 0)), "left_hand": ((0, 0, 0), (w[1], 0, 0)),
         "tool_r": ((0, 0, 0), (s["trx"] - w[0], s["try"], s["trz"])), "tool_l": ((0, 0, 0), (s["tlx"] - w[1], s["tly"], s["tlz"])),
         "aux": ((0, s["auxy"], s["auxz"]), (s["auxrx"], 0, 0)),
         "right_leg": ((0, dy, 0), (hr, 0, 0)), "left_leg": ((0, dy, 0), (hl, 0, 0)),
         "right_shin": ((0, 0, 0), (kr, 0, 0)), "left_shin": ((0, 0, 0), (kl, 0, 0)),
         "apron_low": ((0, 0, 0), (-s["lean"] * 0.7, 0, 0)), "skirt": ((0, 0, 0), (-s["lean"] * 0.6, 0, 0))}
    return P, int(round(s["task"]))


def visible_parts(m, task, mode=2):
    """The parts shown: a task's parts only in its task, the site only at the post (break, work), the washing line only at work."""
    byname = {p["name"]: p for p in m.parts}

    def shown(p):
        while p is not None:
            mm_ = re.search(r"_t(\d)$", p["name"])
            if mm_ and int(mm_.group(1)) != task:
                return False
            if p["name"] == "site" and mode == 1:
                return False
            if p["name"] == "site_w" and mode != 2:
                return False
            p = byname.get(p["parent"]) if p["parent"] else None
        return True
    return [p for p in m.parts if shown(p)]


def render(job, g, n, mode, t, yaw, cell=(210, 330), imgs={}, pitch=0.12):
    from model_preview import texels, view
    m, uv = MODELS[(job.id, g)]
    key = (job.id, g, n)
    if key not in imgs:
        imgs[key] = paint_skin(job, g, n)[0]
    P, task = posed(job, g, mode, t)
    pos, nrm, col, two = texels(visible_parts(m, task, mode), uv, K, imgs[key], None, P)
    centre = np.array([0.0, 6.0, -3.0])
    return view(pos, nrm, col, two, yaw, pitch, cell[1] / 42.0, cell, K, centre)


def previews(d, only=None):
    d.mkdir(parents=True, exist_ok=True)
    sel = [j for j in JOBS if not only or j.id in only]
    cw, ch = 190, 320
    for job in sel:
        sheet = Image.new("RGB", (cw * SKINS_PER, ch * 2 + 24), (34, 28, 30))
        dr = ImageDraw.Draw(sheet)
        for g in (0, 1):
            for n in range(SKINS_PER):
                sheet.paste(render(job, g, n, 0, 0, 0.45, (cw, ch)), (n * cw, 24 + g * ch))
        dr.text((6, 6), f"{job.label}: male above, female below, skins 0..{SKINS_PER - 1}", fill=(235, 225, 210))
        sheet.save(d / f"sheet_{job.id}.png")
        # work strips: 4 key moments of the loop, both genders, 3/4 view
        total = sum(f[0] for f in ALL[0][job.id][2])
        times = [total * q / 4 for q in range(4)] if job.id != "gardener" else [total * q / 16 for q in (0, 1, 5, 7, 9, 12, 13, 15)]
        cwk = 200
        strip = Image.new("RGB", (cwk * len(times), ch * 2 + 24), (34, 28, 30))
        dr = ImageDraw.Draw(strip)
        for g in (0, 1):
            for i, t in enumerate(times):
                strip.paste(render(job, g, 1 + g, 2, t, 0.8, (cwk, ch)), (i * cwk, 24 + g * ch))
        dr.text((6, 6), f"{job.label}: work loop key frames (male, female)", fill=(235, 225, 210))
        strip.save(d / f"work_{job.id}.png")
        # idle and carry
        row = Image.new("RGB", (cwk * 5, ch + 24), (34, 28, 30))
        dr = ImageDraw.Draw(row)
        for i, (md, t) in enumerate(((0, 0), (0, 75), (0, 95), (1, 0), (1, 0))):
            row.paste(render(job, 0, 0, md, t, 0.8 if i < 4 else -0.8, (cwk, ch)), (i * cwk, 24))
        dr.text((6, 6), f"{job.label}: break (rest, wipe, wipe), carry (3/4, other side)", fill=(235, 225, 210))
        row.save(d / f"break_{job.id}.png")
    # faces: close-ups, 6 skins x both genders for a few jobs
    from model_preview import texels, view
    for job in sel:
        cell = (200, 200)
        out = Image.new("RGB", (cell[0] * SKINS_PER, cell[1] * 2), (34, 28, 30))
        for g in (0, 1):
            m, uv = MODELS[(job.id, g)]
            for n in range(SKINS_PER):
                img = paint_skin(job, g, n)[0]
                hp = [p for p in m.parts if p["name"] == "head"]
                hp[0]["parent"] = None
                pos, nrm, col, two = texels(hp, uv, K, img, None, None)
                hp[0]["parent"] = "body"
                centre = (pos.min(0) + pos.max(0)) / 2
                out.paste(view(pos, nrm, col, two, 0.25, 0.05, cell[0] / 15.0, cell, K, centre), (n * cell[0], g * cell[1]))
        out.save(d / f"faces_{job.id}.png")
    # montages of every job
    half = (len(JOBS) + 1) // 2
    for part, group in enumerate((JOBS[:half], JOBS[half:])):
        cw2, ch2 = 150, 260
        mont = Image.new("RGB", (cw2 * len(group) * 2 // 2, ch2 * 2), (34, 28, 30))
        mont = Image.new("RGB", (cw2 * len(group), ch2 * 2), (34, 28, 30))
        dr = ImageDraw.Draw(mont)
        for i, job in enumerate(group):
            for g in (0, 1):
                mont.paste(render(job, g, (i + g) % SKINS_PER, 2, 0, 0.5, (cw2, ch2)), (i * cw2, g * ch2))
            dr.text((i * cw2 + 4, 4), job.id, fill=(235, 225, 210))
        mont.save(d / f"montage_{part + 1}.png")


def main():
    prepare()
    write_all()
    if "--preview" in sys.argv:
        only = sys.argv[sys.argv.index("--only") + 1].split(",") if "--only" in sys.argv else None
        previews(Path(sys.argv[sys.argv.index("--preview") + 1]), only)


if __name__ == "__main__":
    main()
