"""The clergy of the Capital's Cathedral and Temple (capital/CapitalCleric.java, capital/ClericKind.java), on the workers' jointed body,
face painter and arm solver (gen_capital_workers.py). Writes:
- client/capital/CapitalClericGeometry.java: one layer per kind and gender, with the props of all its activities (parts named *_a<N>
  show only for activity N).
- client/capital/CapitalClericPoses.java: FRAMES[gender][kind][activity][mode][frame][field], the workers' fields plus kneel, cross, mouth.
- textures/entity/capital/cleric/<kind>_<m|f>_<n>.png, the spawn egg, and the lang lines (added once, then hand-kept).
- --preview <dir>: montage, a sheet per kind, work strips, face close-ups.
Run: python scripts/gen_capital_clerics.py   (add --preview <dir>)
"""
import json
import math
import re
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

sys.path.insert(0, str(Path(__file__).resolve().parent))
import gen_capital_workers as W  # noqa: E402
from box_paint import face_texels, h, java_method, lerp, paint, shade, write_java  # noqa: E402
from critter_paint import NORMALS, mv, world  # noqa: E402

ROOT, A, TEX, JAVA, K = W.ROOT, W.A, W.TEX, W.JAVA, W.K
SKINS = 5
at, ramp, light, F = W.at, W.ramp, W.light, W.F

# ------------------------------------------------------------------------------------------------ colours: muted, little gold
BLACK, IVORY, CRIMSON = (36, 33, 38), (214, 206, 186), (108, 28, 36)
GOLD, SILVER, STEEL = (166, 134, 72), (170, 172, 180), (138, 142, 154)
LINEN, MOSS, SAGE, BRONZE = (196, 182, 150), (74, 92, 56), (128, 140, 108), (140, 100, 62)
HABIT, UNDYED, SLATE, MOURN = (92, 66, 46), (128, 112, 92), (70, 70, 78), (44, 40, 52)

# ------------------------------------------------------------------------------------------------ kinds
# id: (genders 1 m | 2 f | 3 both, activities, scale, head scale)
KINDS = {
    "archbishop": (3, ("bless",), 1.0, 1.0),
    "priest": (3, ("read", "bless", "censer"), 1.0, 1.0),
    "monk": (1, ("pray", "read"), 1.0, 1.0),
    "sister": (2, ("pray", "read"), 1.0, 1.0),
    "chorister": (3, ("sing",), 1.0, 1.0),
    "choirchild": (3, ("sing",), 0.70, 1.22),
    "bellringer": (3, ("ring",), 1.0, 1.0),
    "gravedigger": (3, ("dig",), 1.0, 1.0),
    "gravekeeper": (3, ("sweep", "lantern"), 1.0, 1.0),
    "mourner": (3, ("stand", "kneel"), 1.0, 1.0),
    "pilgrim": (3, ("kneel", "staff"), 1.0, 1.0),
    "paladin": (3, ("guard", "vigil"), 1.05, 1.0),
    "elder": (3, ("meditate", "bless"), 1.0, 1.0),
    "temple_priest": (3, ("bless", "meditate", "read"), 1.0, 1.0),
    "acolyte": (3, ("meditate", "offering"), 0.84, 1.12),
    "shrinekeeper": (3, ("shrine", "censer"), 1.0, 1.0),
}
IDS = list(KINDS)
CHURCH = IDS[:12]
for i, k in enumerate(IDS):
    W.JOB_INDEX["cleric_" + k] = 40 + i
VEILED = ("sister",)
LEGGED = ("bellringer", "gravedigger", "paladin")  # trousers or greaves; the rest wear a long robe

LINES = {
    "archbishop": ("Be welcome, child. The doors of the Capital are shut for now; the Light does not ask who may pass them.", "We tend the candles because we remember a first light. What it was, even I only half know."),
    "priest": ("Peace on your road. The Capital is closed for now, but there is always time for a blessing.", "I read the old words aloud so they are not only ink."),
    "monk": ("Work with the hands, quiet with the mouth. Forgive me if I keep to both.", "We rise before the bell. It is the best hour: the city has not yet remembered itself."),
    "sister": ("Sit a moment, if you are weary. The Capital is closed for now, but this bench is not.", "I pray for those on the roads. Today that is you."),
    "chorister": ("Hush a moment, the last note is still in the stones.", "We sing the dawn office even when the nave is empty."),
    "choirchild": ("I only know the first two verses so far.", "If you stand under the tower you can hear us twice."),
    "bellringer": ("Mind your ears. When she speaks, the whole district listens.", "One pull for the hour, three for a birth, nine slow ones for a farewell."),
    "gravedigger": ("Softly here. They have earned their rest.", "Deep and square. It is the last thing anyone can do for them, so I do it well."),
    "gravekeeper": ("I keep the names readable. Someone should.", "The lamp is for whoever visits late. Some do."),
    "mourner": ("Forgive me. I came to be with them a while.", "They loved the sound of the bells."),
    "pilgrim": ("I have walked a long way to stand before these doors. I can wait until they open.", "Far to the west there is a ring of old stones. Some say the first light still burns there."),
    "paladin": ("Walk in peace. This is a house of rest, and I keep it so.", "My oath is to the door and to those behind it."),
    "elder": ("Sit, if you like. Nothing here is in a hurry.", "The grove was old before the first wall was raised. We only keep it company."),
    "temple_priest": ("Leaf, root and water. Be well among them.", "We ask nothing of the trees. We try to learn how they wait."),
    "acolyte": ("I am meant to be sitting still. I am nearly good at it.", "The elder says to listen until I stop waiting to hear something."),
    "shrinekeeper": ("An acorn, a heel of bread, a smooth stone. Any offering will do, if it is meant.", "The smoke rises as it will. We do not read it; we only watch."),
}
assert list(LINES) == IDS


# ------------------------------------------------------------------------------------------------ variants

def job_of(kind):
    p = [W.pal("white", "brown", None, "brown", "brown")]
    return W.Job("cleric_" + kind, kind, p, None, {}, [])


def variant(kind, g, n):
    S = W.variant(job_of(kind), g, n)
    S.kind = kind
    S.skirt = False
    S.hat_on = False
    S.scarf = False
    S.glasses = kind in ("priest", "monk", "temple_priest") and n == 3
    S.scar = False
    if S.hair in (W.HAIRS["ginger"], W.HAIRS["copper"], W.HAIRS["auburn"], W.HAIRS["chestnut"]):  # no loud hair in a house of rest
        S.hair = (84, 62, 52) if n % 2 else W.HAIRS["ash"]  # a dull russet brown
    if S.hair_style == "curly":
        S.hair_style = "short" if g == 0 else "long"
    S.expr = ("content", "smile", "content", "focus", "content")[n]
    if kind in ("paladin", "gravedigger", "bellringer"):
        S.expr = ("focus", "content", "focus", "content", "focus")[n]
    if kind == "mourner":
        S.expr = "focus"
    if kind in ("archbishop", "elder"):
        S.age = 2
        S.hair = W.HAIRS["white" if n % 2 == 0 else "grey"]
    elif kind in ("choirchild", "acolyte"):
        S.age = 0
        if S.hair_style in ("bald", "shaved", "scarf"):
            S.hair_style, S.fringe, S.sb, S.side, S.back = "short", 3, 7, 6, 9
        S.beard, S.stache, S.stubble = "none", False, False
        S.expr = ("content", "smile", "content", "smile", "content")[n]
    if g == 1 and S.hair_style == "scarf":
        S.hair_style, S.fringe, S.sb, S.side, S.back = "bun", 3, 6, 6, 8
    if kind == "elder" and g == 0:
        S.beard, S.stache = ("full", "full", "short", "full", "full")[n], True
        if n < 2:
            S.hair_style, S.fringe, S.sb, S.side, S.back = "long", 2, 10, 8, 16
    if kind == "archbishop" and g == 0:
        S.beard = ("full", "short", "none", "full", "none")[n]
    if kind == "elder" and g == 1:
        S.hair_style, S.fringe, S.sb, S.side, S.back = ("long", "braid", "long", "bun", "braid")[n], 2, 8, 8, 14
    if kind == "monk":  # tonsure: a ring of hair, a bare crown
        S.hair_style, S.fringe, S.sb, S.side, S.back = "cropped", 2, 6, 5, 9
        if S.beard == "none" and n % 2:
            S.beard = "short"
    if kind in VEILED:
        S.hair_style, S.fringe, S.sb, S.side, S.back = "bald", 0, 0, 0, 0
        S.beard = "none"
    S.hairr = S.greyr = ramp(S.hair, 5)
    return S


def colours(S):
    k, n = S.kind, S.idx
    tone = (1.0, 0.92, 1.07, 0.96, 1.03)[n]
    c = dict(
        archbishop=(IVORY, CRIMSON, GOLD), priest=(BLACK, IVORY, CRIMSON), monk=(HABIT, HABIT, (150, 128, 90)),
        sister=(BLACK, BLACK, IVORY), chorister=(CRIMSON, IVORY, CRIMSON), choirchild=(CRIMSON, IVORY, IVORY),
        bellringer=((82, 68, 56), (96, 66, 42), (60, 48, 40)), gravedigger=((86, 74, 60), (66, 56, 46), (44, 38, 34)),
        gravekeeper=(SLATE, (52, 50, 56), (110, 104, 94)), mourner=(MOURN, (44, 40, 46), (66, 60, 68)),
        pilgrim=(UNDYED, (102, 84, 66), (70, 54, 40)), paladin=((60, 56, 62), IVORY, CRIMSON),
        elder=(LINEN, MOSS, BRONZE), temple_priest=(LINEN, SAGE, MOSS), acolyte=((184, 170, 140), SAGE, MOSS),
        shrinekeeper=((84, 98, 66), LINEN, BRONZE))[k]
    return [shade(c[0], tone), shade(c[1], tone), c[2]]


# ------------------------------------------------------------------------------------------------ painting

def folds(base, q, deep=1.0):
    """Hanging cloth: broad vertical folds that deepen towards the hem, a faint weave, light from above."""
    u = q.i if q.face in ("front", "back") else q.i + 2
    fold = (1.10, 1.02, 0.92, 0.78, 0.90, 1.0)[(u + u // 7) % 6]
    t = min(1.0, max(0.2, (q.y - q.box[1]) / max(1.0, q.box[4])))
    v = light(q, 0.8) * (1.0 + (fold - 1.0) * deep * (0.45 + 0.65 * t)) * (1.025 if (q.i + q.j) % 2 == 0 else 0.98)
    return shade(base, v)


# the Church's sigil (a flame standing in an arch open below) and the Temple's (a leaf in a ring); # frame, f flame/leaf, o heart
FLAME = ["..###..", ".#...#.", "#..f..#", "#..f..#", "#.fff.#", "#.fof.#", "#..f..#", "#.....#", "#.....#"]
LEAF = [".###.", "#.f.#", "#fff#", "#ffo#", "#.o.#", ".###."]


def sigil(q, art, frame, flame, heart, top=2):
    i, j = q.i - (q.fw - len(art[0])) // 2, q.j - top
    if 0 <= j < len(art) and 0 <= i < len(art[0]):
        return {"#": frame, "f": flame, "o": heart}.get(art[j][i])
    return None


def metal(base, q, shine=True):
    v = light(q, 0.72) + (0.22 if shine and q.i == 1 else 0) - (0.2 if q.i == q.fw - 1 or q.j == q.fh - 1 else 0)
    return shade(base, v)


def make_painter(S):
    base = W.make_painter(S)
    k, fem = S.kind, S.gender == 1
    robe, over, trim = colours(S)
    B = W.BODY[S.gender]
    bh = B["bh"]
    sk = S.sk
    plate = k == "paladin"

    def torso(q):
        t = q.y + bh  # px below the shoulders
        f, x = q.face, q.x
        if plate:
            if t > bh - 1.5:
                return at(W.LEATHER, 0.2 + 0.3 * light(q))
            px = metal(STEEL, q)
            if f in ("front", "back") and (int(t * 2) in (13, 17) or abs(x) < 0.3 and t < 3):
                px = shade(px, 0.72)  # lames and the breast's ridge
            return px
        if f == "front" and t < 1.0 and abs(x) < 1.6:
            return sk(-0.14) if k not in ("choirchild", "chorister", "priest") else IVORY
        px = folds(robe, q, 0.55)
        if k == "archbishop":  # the chasuble over the alb, with a broad orphrey
            if f in ("front", "back", "top"):
                px = folds(over, q, 0.7)
                ax = abs(x)
                if f != "top" and (ax < 1.0 or abs(ax - (3.6 - t * 0.42)) < 0.55 and t < 6):
                    px = shade(trim, light(q) * (0.78 if (q.i + q.j) % 3 == 0 else 1.05))  # embroidery in a Y
                if f == "front" and ax < 1.0 and int(t) in (3, 5, 7):
                    px = IVORY if (q.i + q.j) % 2 else CRIMSON
        elif k in ("chorister", "choirchild"):
            px = folds(over, q, 0.7)
            if t < 1.0:
                px = shade(IVORY, 1.08 if q.i % 2 else 0.82)  # a ruffled collar
            elif f == "front" and abs(x) < 0.5:
                px = shade(over, 0.8)
        elif k == "priest":
            if f == "front" and t > 0.8:
                if abs(x) > 3.0 or t > 7:
                    px = folds(over, q, 0.6)  # the surplice
                else:
                    px = folds(over, q, 0.5)
                if 1.2 < abs(x) < 2.8:
                    px = folds(trim, q, 0.4)  # the stole
            elif t > 6.5 or f == "top":
                px = folds(over, q, 0.6)
        elif k in ("monk", "pilgrim", "acolyte"):
            if bh - t < 2.0 and f not in ("top", "bottom"):
                px = at(W.ROPE if k != "acolyte" else ramp(MOSS), 0.35 + 0.35 * light(q) + (0.2 if (q.i + q.j) % 2 == 0 else 0))
            if k == "pilgrim" and f == "front" and abs(x - t * 0.8 + 4) < 0.6:
                px = at(W.LEATHER, 0.45)  # the satchel's strap
        elif k in ("elder", "temple_priest", "shrinekeeper"):
            if f == "front" and 1.6 < abs(x) < 3.4:
                px = folds(over, q, 0.5)  # the mantle's two falls
                if abs(abs(x) - 1.85) < 0.3:
                    px = shade(trim, light(q))
            if bh - t < 2.2 and f not in ("top", "bottom"):
                px = folds(MOSS if k != "shrinekeeper" else LINEN, q, 0.3)
                if f == "front" and abs(x) < 0.7:
                    px = metal(BRONZE, q)
            if k == "elder" and f == "front" and t < 5 and abs(abs(x) - (1.4 - t * 0.25)) < 0.4:
                px = at(W.WOOD, 0.75 if q.j % 2 else 0.3)  # wooden beads
        elif k == "sister":
            if f == "front" and t < 6.0 and abs(x) < 3.4 - max(0.0, t - 3.0) * 0.8:
                px = folds(IVORY, q, 0.35)  # the wimple over the breast
            elif bh - t < 1.5 and f not in ("top", "bottom"):
                px = shade(HABIT, light(q))
        elif k == "mourner":
            if f == "front" and t < 2.5 and abs(x) < 3.0 - t:
                px = folds((150, 144, 152), q, 0.35)  # a grey kerchief at the neck
            elif f == "front" and abs(x) < 0.45:
                px = shade(over, 1.1)
        elif k == "gravekeeper":
            if f == "front" and abs(x) < 0.5:
                px = at(W.BRASS, 0.55) if q.j % 4 == 0 else shade(robe, 0.6)
            if bh - t < 1.8 and f not in ("top", "bottom"):
                px = at(W.LEATHER, 0.3 + 0.2 * light(q))
        else:  # bell ringer, gravedigger: shirt, jerkin, belt
            if f in ("front", "back") and abs(x) < 2.6 and t > 1:
                px = folds(over, q, 0.35)
            if bh - t < 1.8 and f not in ("top", "bottom"):
                px = at(W.LEATHER, 0.2 + 0.2 * light(q))
        return px

    def sleeve(q, fore):
        if plate:
            px = metal(STEEL, q)
            return shade(px, 0.7) if (fore and q.j in (0, 1)) or (not fore and q.j % 4 == 3) else px
        if k == "bellringer" and fore and q.y > 1.5:
            return shade(sk(-0.02), light(q, 0.85))  # rolled up for the rope
        c = over if k in ("chorister", "choirchild", "priest") else over if k == "archbishop" and not fore else robe
        px = folds(c, q, 0.5)
        if q.face == "front" and q.i == 0:
            px = shade(px, 1.3)  # an edge of light parts the arm from the body
        if fore and q.y > B["b"] - 2.5:
            if k in ("archbishop",):
                return shade(trim, light(q))
            if k in ("elder", "temple_priest"):
                return shade(MOSS, light(q))
        return px

    def leg(q, low):
        if plate:
            px = metal(STEEL, q)
            if low and q.y > B["l"] / 2 - 2:
                px = shade(px, 0.8)
            return shade(px, 0.65) if q.j == 0 else px
        y = q.y + (math.floor(B["l"]) / 2 if low else 0)
        if y > B["l"] - 2.5:
            if k in ("monk", "pilgrim", "acolyte"):
                return at(W.LEATHER, 0.4) if q.j % 2 == 0 else shade(sk(-0.1), light(q))  # sandals
            return shade((58, 42, 32), light(q))
        return folds(robe if k not in LEGGED else (72, 62, 52), q, 0.35)

    def garment(q):
        """The long skirt of a robe, habit or cassock."""
        f, x = q.face, q.x
        if f == "top":
            return shade(robe, 0.8)
        px = folds(robe, q)
        hem = q.key.startswith("robe_low") and q.y > q.box[1] + q.box[4] - 1.0
        if k == "archbishop":
            if hem:
                px = shade(trim, light(q))
            elif f in ("front", "back") and q.key.startswith("robe_top") and abs(x) < 2.4:
                px = folds(over, q, 0.6)
                if abs(x) < 1.0:
                    px = shade(trim, light(q) * (0.8 if (q.i + q.j) % 3 == 0 else 1.05))
        elif k == "priest":
            if q.key.startswith("robe_top") and q.y < 3.5:
                px = folds(over, q)
                if f == "front" and 1.2 < abs(x) < 2.8:
                    px = folds(trim, q, 0.4)
            elif q.key.startswith("robe_top") and q.y < 4.0:
                px = shade(over, 0.8)
            if f == "front" and 1.2 < abs(x) < 2.8 and q.key.startswith("robe_top"):
                px = shade(GOLD, light(q)) if q.y > q.box[1] + q.box[4] - 1.0 else folds(trim, q, 0.4)
        elif k in ("chorister", "choirchild"):
            if q.key.startswith("robe_top") and q.y < 4.5:
                px = folds(over, q, 1.2)
                if q.y > 3.4:
                    px = shade(over, 0.86 if q.i % 3 else 1.06)
        elif k in ("elder", "temple_priest", "shrinekeeper"):
            if hem:
                px = shade(MOSS if k != "shrinekeeper" else BRONZE, light(q))
            elif f == "front" and (abs(x) < 1.1 and k != "temple_priest" or 1.5 < abs(x) < 3.0 and k == "elder"):
                px = folds(over, q, 0.5)
        elif k == "paladin":
            return None
        elif k in LEGGED:
            return None
        elif hem:
            px = shade(px, 0.82)
        if k in ("pilgrim", "gravekeeper", "monk") and hem and h(q.i, q.j, 91) < 0.3:
            px = shade(px, 0.75)  # the road's dirt
        return px

    def face(q):
        px = base("face", q)
        f, i, j = q.face, q.i, q.j
        if k == "monk" and f == "top":
            ring = min(i, 15 - i, j, 15 - j)
            return W.hair_px(q, S, 0.6) if ring < 3 else sk(0.06 if ring > 4 else -0.02)
        if k == "mourner" and f == "front":  # inner brows lifted, the corners of the mouth down, wet lower lids
            if j == 3 and i in (5, 6, 9, 10):
                return at(S.hairr, 0.3)
            if j == 4 and i in (5, 6, 9, 10):
                return sk(0.02)
            if j == 8 and i in (4, 11):
                return lerp(sk(), (170, 196, 224), 0.55)
            if j in (11, 12, 13) and 4 <= i <= 11:
                if j == 12 and 6 <= i <= 9:
                    return (140, 78, 78)
                if j == 13 and i in (5, 10):
                    return (104, 56, 56)
                return sk(0.12 * (0.5 - j / 16)) if S.beard == "none" else W.hair_px(q, S, 0.5)
        return px

    def colour(mat, q):
        f = light(q, 0.8)
        if mat == "face":
            return face(q)
        if mat == "page":  # old parchment with lines of writing
            if q.face == "top" and q.j % 2 == 1 and 0 < q.i < q.fw - 1 and (q.i + q.j) % 5:
                return (116, 98, 78)
            return shade((188, 174, 140), 0.8 + 0.2 * f)
        if mat == "hair" and k == "monk":
            if q.key == "hair_cap":
                if q.face == "top" and min(q.i, q.fw - 1 - q.i, q.j, q.fh - 1 - q.j) >= 3:
                    return None
                if q.face == "bottom" or q.face != "top" and q.j >= q.fh - 1 and q.face == "front":
                    return None
            return base(mat, q)
        if mat == "torso":
            return torso(q)
        if mat == "bust":
            return None if plate else torso(q)
        if mat in ("arm", "fore"):
            return sleeve(q, mat == "fore")
        if mat in ("leg", "shin"):
            return leg(q, mat == "shin")
        if mat == "hand" and plate:
            return metal(shade(STEEL, 0.85), q)
        if mat == "garment":
            return garment(q)
        if mat == "pool" and "pool_knee" in q.key and (q.face == "front" and q.j == 0 or q.face == "top"):
            return shade(folds(robe, q, 0.6), 1.5 if q.face == "front" else 1.3)  # the knees catch the light
        if mat == "pool":
            return shade(folds(robe, q, 1.2), (1.1 if "pool_knee" in q.key else 0.78) if q.face == "top" else 0.92)  # the knees catch the light if q.face != "bottom" else shade(robe, 0.5)
        if mat == "cuff":
            if q.face == "top":
                return None
            c = over if k in ("chorister", "choirchild", "priest") else robe
            px = folds(c, q, 0.8)
            if q.y > q.box[1] + q.box[4] - 0.75:
                if k in ("sister", "mourner"):
                    return shade((176, 170, 166), light(q))  # the linen sleeve under
                return shade(trim, 0.9) if k in ("archbishop", "elder") else shade(c, 1.3)
            if q.face == "front" and q.i in (0, q.fw - 1):
                return shade(px, 1.28)
            return px
        if mat == "mantle":  # hoods, capes, shawls
            px = folds(over, q, 0.7)
            if q.key.startswith("cape") and q.y > q.box[1] + q.box[4] - 0.75:
                px = shade(trim, f)
            return px
        if mat == "cope":
            px = folds(CRIMSON, q, 1.0)
            if q.face == "back" and abs(q.x) < 4:
                s = sigil(q, FLAME, shade(GOLD, f), IVORY, GOLD, 6)
                if s:
                    return s
            if q.y > q.box[1] + q.box[4] - 1.0 or q.face == "back" and (q.i == 0 or q.i == q.fw - 1):
                return shade(GOLD, f * 0.95)
            return px
        if mat in ("tabard", "tabard_b"):
            px = folds(IVORY, q, 0.4)
            if q.i in (0, q.fw - 1) or q.y > q.box[1] + q.box[4] - 1.0:
                return shade(CRIMSON, f)
            return sigil(q, FLAME, shade(CRIMSON, f), shade(GOLD, f * 1.1), CRIMSON, 3 if mat == "tabard" else 4) or px
        if mat == "clasp":
            return sigil(q, LEAF, shade(BRONZE, 1.15), (110, 150, 76), (86, 112, 58), 0) or shade((70, 52, 34), f)
        if mat in ("mitre", "mitre_top"):
            px = folds(IVORY, q, 0.15)
            if mat == "mitre" and q.j >= q.fh - 2:
                return shade(GOLD, f * (1.1 if q.i % 3 else 0.8))
            if q.face in ("front", "back"):
                if mat == "mitre" and q.j < q.fh - 2:
                    s = sigil(q, ["..f..", ".fff.", ".fof.", "..f..", "..f.."], 0, shade(CRIMSON, f), shade(GOLD, f), 1)
                    return s or px
                if mat == "mitre_top" and abs(q.x) < 0.5:
                    return shade(CRIMSON, f)
            return px
        if mat == "mitre_fill":
            return folds(CRIMSON, q, 0.5)
        if mat == "lappet":
            return shade(GOLD, f) if q.j >= q.fh - 2 else folds(IVORY, q, 0.3)
        if mat == "wimple":
            return folds(IVORY, q, 0.25)
        if mat == "veil":
            c = MOURN if k == "mourner" else BLACK if k in ("sister", "archbishop") else over
            return folds(c, q, 0.6)
        if mat == "circlet":
            return metal(BRONZE, q)
        if mat == "leafgreen":
            return shade((92, 122, 62), f * (1.15 if (q.i + q.j) % 3 == 0 else 0.95))
        if mat == "felt":
            return folds((78, 62, 46) if k != "bellringer" else (62, 54, 50), q, 0.25)
        if mat == "badge":
            return sigil(q, ["f", "f"], 0, (206, 192, 150), 0, 0) or (206, 192, 150)
        if mat == "helm":
            px = metal(shade(STEEL, 1.05), q)
            return shade(GOLD, f) if q.key == "helm_ridge" else px
        if mat == "gorget":
            return metal(shade(STEEL, 0.9), q)
        if mat == "gilt":
            return metal(GOLD, q)
        if mat == "silver":
            return metal(SILVER, q)
        if mat == "bronze":
            return metal(BRONZE, q)
        if mat == "smoke":
            return (170, 168, 172, 255) if h(q.i, q.j, 93) < 0.5 else None
        if mat == "mouth":
            if q.face != "front":
                return None
            if q.j in (0, q.fh - 1) or q.i in (0, q.fw - 1):
                return None if q.i in (0, q.fw - 1) and q.j in (0, q.fh - 1) else (146, 80, 76)
            return (232, 224, 214) if q.j == 1 else (52, 20, 24)
        if mat == "grave":  # a weathered headstone with two cut lines
            if q.face == "front" and q.j in (3, 5) and 2 <= q.i < q.fw - 2:
                return at(W.STONE, 0.22)
            px = at(W.STONE, 0.4 + 0.4 * f + (0.12 if h(q.i, q.j, 94) > 0.8 else 0) - (0.14 if h(q.i, q.j, 95) > 0.85 else 0))
            return lerp(px, MOSS, 0.5) if q.j > q.fh - 4 and h(q.i, q.j, 96) < 0.4 else px
        if mat == "pit":
            return (30, 22, 18) if q.face == "top" and 1 < q.i < q.fw - 2 and 1 < q.j < q.fh - 2 else at(ramp((96, 68, 44)), 0.35 + 0.3 * f)
        if mat == "petal":
            return shade(IVORY, 1.1 * f)
        if mat == "glow":
            if q.face in ("top", "bottom") or q.i in (0, q.fw - 1) or q.j == 0:
                return at(W.IRON, 0.3 + 0.4 * f)
            return (240, 190, 100) if (q.i + q.j) % 3 else (252, 220, 140)
        if mat == "bellm":
            return metal(BRONZE if q.j < q.fh - 1 else shade(BRONZE, 1.2), q)
        if mat == "sally":
            return shade(CRIMSON if (q.j // 2) % 2 == 0 else IVORY, f)
        return base(mat, q)

    return colour


# ------------------------------------------------------------------------------------------------ geometry

def ub(m, mat, x, base, z, w, hh, d, key, part="site"):
    m.box(part, mat, x, -(base + hh), z, w, hh, d, key=key)


def sub(m, name, parent, pivot=(0, 0, 0), rot=(0, 0, 0)):
    if name not in m.by:
        m.part(name, parent, pivot, rot)
    return name


def act(m, kind, parent, name):
    """The part under `parent` that shows only in activity `name`."""
    return sub(m, f"{parent}_a{KINDS[kind][1].index(name)}", parent)


def long_robe(m, g, wide=0.0):
    L, bw = W.BODY[g]["l"], W.BODY[g]["bw"]
    m.part("robe", "body", (0, 0, 0))
    w = bw + 0.5 + wide
    m.box("robe", "garment", -w / 2, -0.5, -2.5, w, 6.0, 5.0, key="robe_top")
    m.part("robe_low", "robe", (0, 5.5, 0))
    m.box("robe_low", "garment", -(w + 1) / 2, 0.0, -3.0, w + 1, math.floor((L - 6.25) * 2) / 2, 6.0, key="robe_low")
    m.part("pool", None, (0, 24, 0))
    m.box("pool", "pool", -6.0, -1.0, -3.5, 12.0, 1.0, 8.0, key="pool")  # the hem spread round on the ground
    for i, x in enumerate((-4.5, 0.5)):
        m.box("pool", "pool", x, -2.5, -6.5, 4.0, 2.5, 4.0, key=f"pool_knee{i}")  # the folded knees under the cloth
        m.box("pool", "pool", x + 0.5, -3.0, -5.5, 3.0, 0.5, 2.5, key=f"pool_kneetop{i}")
    m.part("lap", None, (0, 24, 0))  # the robe over crossed legs: low tiers that round off, never one block
    m.box("lap", "pool", -6.5, -1.0, -5.5, 13.0, 1.0, 9.0, key="lap")
    m.box("lap", "pool", -5.0, -2.0, -4.5, 10.0, 1.0, 7.0, key="lap_top")
    for nm, x in (("r", -7.5), ("l", 4.5)):
        m.box("lap", "pool", x, -2.0, -4.0, 3.0, 1.0, 4.0, key=f"lap_knee_{nm}")
        m.box("lap", "pool", x + 0.5, -2.5, -3.5, 2.0, 0.5, 3.0, key=f"lap_kneetop_{nm}")
    m.box("lap", "pool", -3.5, -2.0, -6.5, 7.0, 2.0, 1.5, key="lap_ankles")

def cuffs(m, g, drop=3.5):
    for nm in ("right", "left"):
        m.box(f"{nm}_fore", "cuff", -2.0, 0.0, -1.5, 4.0, drop, 4.0, key=f"cuff_{nm}")


def shoulders(m, g, drop=2.5, key="mantle"):
    bw, bh = W.BODY[g]["bw"], W.BODY[g]["bh"]
    m.box("body", "mantle", -bw / 2 - 1.5, -bh - 0.5, -2.5, bw + 3, drop, 5.0, key=key)


def veil(m, long=10.0):
    m.box("head", "veil", -4.5, -9.0, -3.5, 9.0, 2.0, 8.5, key="veil_top")
    m.box("head", "veil", -5.0, -8.0, 0.0, 1.0, long - 1, 5.0, key="veil_r")
    m.box("head", "veil", 4.0, -8.0, 0.0, 1.0, long - 1, 5.0, key="veil_l")
    m.box("head", "veil", -4.5, -8.5, 4.0, 9.0, long, 1.5, key="veil_back")


def hood_down(m, g):
    bw, bh = W.BODY[g]["bw"], W.BODY[g]["bh"]
    shoulders(m, g)
    m.box("body", "mantle", -3.0, -bh, 2.0, 6.0, 5.0, 2.0, key="hood_bag")


def hood_up(m, g):
    m.box("head", "mantle", -4.5, -9.5, -4.5, 9.0, 2.0, 9.5, key="hood_top")
    m.box("head", "mantle", -5.0, -8.5, -4.0, 1.0, 9.0, 9.0, key="hood_r")
    m.box("head", "mantle", 4.0, -8.5, -4.0, 1.0, 9.0, 9.0, key="hood_l")
    m.box("head", "mantle", -4.5, -8.5, 4.0, 9.0, 9.5, 1.5, key="hood_back")
    shoulders(m, g, 3.0)


def brim_hat(m, wide=6.0):
    m.box("head", "felt", -4.5, -10.5, -4.5, 9.0, 3.0, 9.0, key="hat_crown")
    m.box("head", "felt", -wide, -8.0, -wide, wide * 2, 0.5, wide * 2, key="hat_brim")


def book_held(m, kind, name):
    p = act(m, kind, "aux", name)
    sub(m, "hymn_" + name, p, (0, -1.0, -4.0), (0.75, 0, 0))
    m.box("hymn_" + name, "leather", -4.5, 0.0, -3.0, 9.0, 0.5, 5.5, key=f"bk_cover_{name}")
    m.box("hymn_" + name, "page", -4.0, -0.5, -2.5, 3.5, 0.5, 4.5, key=f"bk_l_{name}")
    m.box("hymn_" + name, "page", 0.5, -0.5, -2.5, 3.5, 0.5, 4.5, key=f"bk_r_{name}")


def lectern(m, kind, name):
    p = act(m, kind, "site", name)
    ub(m, "dwood", -4.0, 0, -13.0, 8.0, 1.0, 6.0, "lec_foot", p)
    ub(m, "dwood", -1.5, 1.0, -11.5, 3.0, 13.0, 3.0, "lec_post", p)
    sub(m, "lec_top", p, (0, -15.0, -10.0), (0.5, 0, 0))
    m.box("lec_top", "plank", -6.0, -1.0, -4.0, 12.0, 1.0, 8.0, key="lec_board")
    m.box("lec_top", "dwood", -6.0, -2.0, 3.0, 12.0, 1.0, 1.0, key="lec_lip")
    m.box("lec_top", "page", -5.0, -2.0, -3.0, 4.5, 1.0, 6.0, key="lec_page_l")
    m.box("lec_top", "page", 0.5, -2.0, -3.0, 4.5, 1.0, 6.0, key="lec_page_r")
    m.box("lec_top", "cloth_b" if False else "gilt", -0.5, -2.0, -3.0, 1.0, 0.5, 6.0, key="lec_ribbon")


def headstone(m, p, z=-15.0, flowers=True):
    t = p[p.rindex("_"):]  # one UV rectangle per activity's stone
    ub(m, "stone", -4.5, 0, z - 1.0, 9.0, 1.5, 4.0, "hs_base" + t, p)
    ub(m, "grave", -3.5, 1.5, z, 7.0, 9.0, 2.0, "hs_slab" + t, p)
    ub(m, "grave", -2.5, 10.5, z, 5.0, 1.5, 2.0, "hs_crown" + t, p)
    if flowers:
        for i, x in enumerate((-3.0, -1.0, 1.5)):
            ub(m, "herb", x, 0, z + 4.0 + (i % 2), 0.5, 2.0, 0.5, f"fl_stem{i}{t}", p)
            ub(m, "petal", x - 0.5, 2.0, z + 3.5 + (i % 2), 1.5, 1.0, 1.5, f"fl_head{i}{t}", p)


def censer(m, kind, name):
    p = act(m, kind, "tool_r", name)
    m.box(p, "silver", -1.0, -0.5, -1.0, 2.0, 1.0, 2.0, key="cen_ring")
    m.box(p, "silver", -0.5, 0.5, -0.5, 1.0, 6.0, 1.0, key="cen_chain")
    mat = "silver" if kind in CHURCH else "bronze"
    m.box(p, mat, -1.0, 6.0, -1.0, 2.0, 1.0, 2.0, key="cen_cap")
    m.box(p, mat, -2.0, 7.0, -2.0, 4.0, 2.5, 4.0, key="cen_bowl")
    m.box(p, "ember", -1.0, 6.5, 1.0, 1.0, 0.5, 1.0, key="cen_coal")
    m.box(p, mat, -1.0, 9.5, -1.0, 2.0, 0.5, 2.0, key="cen_foot")


def planted(g, hand_y):
    """Length from a hand at body height hand_y down to the ground."""
    return math.floor((W.BODY[g]["l"] - hand_y * (0.96 if g else 1.0)) * 2) / 2


def build_kind(m, g, kind):
    B = W.BODY[g]
    bw, bh, L = B["bw"], B["bh"], B["l"]
    acts = KINDS[kind][1]
    m.part("site", None, (0, 24, 0))
    if kind not in LEGGED:
        long_robe(m, g, 0.5 if kind in ("archbishop", "elder", "monk", "sister") else 0.0)
    if kind in ("archbishop", "priest", "monk", "sister", "elder", "temple_priest", "chorister", "choirchild", "shrinekeeper"):
        cuffs(m, g, 4.0 if kind in ("archbishop", "elder") else 2.5 if kind in ("monk", "sister") else 3.0)

    if kind == "archbishop":
        if g == 1:
            veil(m, 9.0)
        m.box("head", "mitre", -4.5, -11.5, -4.5, 9.0, 4.0, 9.0, key="mitre_band")
        for i, (w, y) in enumerate(((7.0, -13.5), (5.0, -15.0), (3.0, -16.5), (1.0, -17.5))):
            for j, z in enumerate((-4.0, 2.0)):
                m.box("head", "mitre_top", -w / 2, y, z, w, 2.0 if i == 0 else 1.5 if i < 3 else 1.0, 2.0, key=f"mitre_{i}_{j}")
        m.box("head", "mitre_fill", -3.0, -13.0, -2.0, 6.0, 1.5, 4.0, key="mitre_fill")
        for i, x in enumerate((-3.0, 1.0)):
            m.box("head", "lappet", x, -8.0, 5.5, 2.0, 11.0, 0.5, key=f"lappet{i}")
        m.box("body", "gilt", -1.0, -bh + 1.0, -3.5 if g else -3.0, 2.0, 2.0, 1.0, key="morse")
        m.part("cape", "body", (0, -bh, 2.0), (0.06, 0, 0))
        m.box("cape", "cope", -bw / 2 - 1.5, -0.5, 0.0, bw + 3, bh + L - 3.0, 1.0, key="cape")
        shoulders(m, g, 1.5)
        n = planted(g, -7.0)
        p = act(m, kind, "tool_l", "bless")
        m.box(p, "dwood", -0.5, -13.0, -0.5, 1.0, 13.0 + n, 1.0, key="crz_shaft")
        m.box(p, "gilt", -1.0, -14.0, -1.0, 2.0, 1.0, 2.0, key="crz_knop")
        m.box(p, "silver", -0.5, -18.0, -0.5, 1.0, 4.0, 1.0, key="crz_neck")
        m.box(p, "silver", -0.5, -19.0, -3.5, 1.0, 1.0, 4.0, key="crz_top")
        m.box(p, "silver", -0.5, -18.0, -4.5, 1.0, 3.0, 1.0, key="crz_front")
        m.box(p, "gilt", -0.5, -16.0, -3.5, 1.0, 1.0, 2.0, key="crz_curl")
    elif kind == "priest":
        if g == 1:
            veil(m, 7.0)
        lectern(m, kind, "read")
        censer(m, kind, "censer")
    elif kind == "monk":
        hood_down(m, g)
        m.box("robe", "rope", 1.0, 0.5, -3.0, 1.0, 5.0, 0.5, key="cord_end")
        lectern(m, kind, "read")
    elif kind == "sister":
        veil(m, 12.0)
        m.box("head", "wimple", -4.5, -8.5, -4.5, 9.0, 1.5, 1.0, key="wim_brow")
        m.box("head", "wimple", -4.5, -7.0, -4.5, 1.0, 7.0, 4.5, key="wim_r")
        m.box("head", "wimple", 3.5, -7.0, -4.5, 1.0, 7.0, 4.5, key="wim_l")
        m.box("head", "wimple", -3.5, -0.5, -4.5, 7.0, 1.0, 4.5, key="wim_chin")
        shoulders(m, g, 2.0)
        book_held(m, kind, "read")
    elif kind in ("chorister", "choirchild"):
        book_held(m, kind, "sing")
        m.part("mouth", "head", (0, 0, 0))
        m.box("mouth", "mouth", -1.5, -2.5, -4.5, 3.0, 2.0, 0.5, key="mouth")
    elif kind == "bellringer":
        if g == 0:
            m.box("head", "felt", -4.5, -9.5, -4.5, 9.0, 3.0, 9.0, key="cap")
        W.apron(m, g, 3.0)
        p = act(m, kind, "site", "ring")
        for i, x in enumerate((-12.0, 10.0)):
            ub(m, "dwood", x, 0, -8.0, 2.0, 46.0, 2.0, f"frame_post{i}", p)
            ub(m, "dwood", x - 0.5, 0, -12.0, 3.0, 1.5, 10.0, f"frame_foot{i}", p)
        ub(m, "dwood", -13.0, 46.0, -9.0, 26.0, 2.5, 4.0, "frame_beam", p)
        ub(m, "iron", -5.5, 44.0, -8.0, 2.0, 2.0, 2.0, "bell_yoke", p)
        ub(m, "bellm", -7.0, 41.0, -9.5, 5.0, 3.0, 5.0, "bell_crown", p)
        ub(m, "bellm", -8.0, 37.0, -10.5, 7.0, 4.0, 7.0, "bell_waist", p)
        ub(m, "bellm", -9.0, 35.0, -11.5, 9.0, 2.0, 9.0, "bell_lip", p)
        ub(m, "rope", -5.0, 2.0, -5.5, 1.0, 39.0, 1.0, "rope", p)
        ub(m, "rope", -5.0, 41.0, -6.5, 1.0, 1.0, 2.0, "rope_tie", p)
        sub(m, "sally", p)
        ub(m, "sally", -5.5, 13.0, -6.0, 2.0, 6.0, 2.0, "sally", "sally")
    elif kind == "gravedigger":
        brim_hat(m, 5.5)
        W.apron(m, g, 2.5, 5.0, False)
        p = act(m, kind, "tool_r", "dig")
        n = planted(g, -7.0)
        m.box(p, "wood", -0.5, -7.0, -0.5, 1.0, 7.0 + n - 4.0, 1.0, key="spade_shaft")
        m.box(p, "dwood", -1.5, -8.0, -0.5, 3.0, 1.0, 1.0, key="spade_grip")
        m.box(p, "iron", -2.0, n - 4.0, -0.5, 4.0, 4.0, 1.0, key="spade_blade")
        s = act(m, kind, "site", "dig")
        ub(m, "pit", -5.0, 0, -19.0, 10.0, 0.5, 10.0, "pit", s)
        ub(m, "soil", 6.0, 0, -17.0, 7.0, 2.5, 9.0, "mound_a", s)
        ub(m, "soil", 7.0, 2.5, -15.5, 5.0, 2.0, 6.0, "mound_b", s)
        ub(m, "soil", 8.0, 4.5, -14.0, 3.0, 1.0, 3.0, "mound_c", s)
        headstone(m, s, -22.0, False)
    elif kind == "gravekeeper":
        hood_up(m, g)
        m.box("robe", "iron", -bw / 2 - 1.0, 0.5, -1.0, 0.5, 3.0, 2.0, key="keys")
        sw = act(m, kind, "tool_r", "sweep")
        n = planted(g, -4.0)
        m.box(sw, "wood", -0.5, -8.0, -0.5, 1.0, 8.0 + n - 3.0, 1.0, key="broom_shaft")
        m.box(sw, "leather", -1.0, n - 4.0, -1.0, 2.0, 1.0, 2.0, key="broom_tie")
        m.box(sw, "bristle", -2.5, n - 3.0, -1.0, 5.0, 3.0, 2.0, key="broom_head")
        s = act(m, kind, "site", "sweep")
        headstone(m, s, -17.0)
        ub(m, "iron", -11.0, 0, -9.0, 4.0, 1.0, 4.0, "lan_ground_foot", s)
        ub(m, "glow", -10.5, 1.0, -8.5, 3.0, 4.0, 3.0, "lan_ground", s)
        ub(m, "iron", -10.0, 5.0, -8.0, 2.0, 1.0, 2.0, "lan_ground_cap", s)
        lt = act(m, kind, "tool_l", "lantern")
        m.box(lt, "iron", -0.5, -0.5, -0.5, 1.0, 2.0, 1.0, key="lan_hook")
        m.box(lt, "iron", -1.5, 1.5, -1.5, 3.0, 1.0, 3.0, key="lan_cap")
        m.box(lt, "glow", -2.0, 2.5, -2.0, 4.0, 4.0, 4.0, key="lan_glass")
        m.box(lt, "iron", -1.5, 6.5, -1.5, 3.0, 0.5, 3.0, key="lan_base")
        headstone(m, act(m, kind, "site", "lantern"), -17.0, False)
    elif kind == "mourner":
        shoulders(m, g, 3.0)
        if g == 1:
            veil(m, 11.0)
        m.part("cape", "body", (0, -bh, 2.0), (0.05, 0, 0))
        m.box("cape", "mantle", -bw / 2 - 0.5, -0.5, 0.0, bw + 1, bh + 4.0, 1.0, key="cape")
        for a in acts:
            headstone(m, act(m, kind, "site", a), -16.0)
        fl = act(m, kind, "tool_r", "kneel")
        m.box(fl, "herb", -0.5, -0.5, -4.0, 0.5, 0.5, 4.0, key="held_stem")
        m.box(fl, "petal", -1.0, -1.0, -5.5, 1.5, 1.5, 1.5, key="held_head")
    elif kind == "pilgrim":
        shoulders(m, g, 3.0)
        m.part("cape", "body", (0, -bh, 2.0), (0.08, 0, 0))
        m.box("cape", "mantle", -bw / 2 - 0.5, -0.5, 0.0, bw + 1, bh + 3.0, 1.0, key="cape")
        m.box("body", "leather", bw / 2 - 0.5, -3.0, -2.0, 2.0, 4.0, 4.0, key="satchel")
        m.box("body", "linen", -bw / 2 - 0.5, -bh - 1.5, 2.5, bw + 1, 2.5, 2.5, key="bedroll")
        brim_hat(m, 6.0)
        m.box("head", "badge", -1.0, -9.5, -5.0, 2.0, 1.5, 0.5, key="badge")
        n = planted(g, -7.0)
        p = act(m, kind, "tool_r", "staff")
        m.box(p, "wood", -0.5, -10.0, -0.5, 1.0, 10.0 + n, 1.0, key="staff_shaft")
        m.box(p, "dwood", -1.0, -11.5, -1.0, 2.0, 2.0, 2.0, key="staff_knob")
        s = act(m, kind, "site", "kneel")
        ub(m, "wood", -11.0, 0, -16.0, 1.0, 1.0, 24.0, "staff_lying", s)
        ub(m, "dwood", -11.5, 0, -18.0, 2.0, 2.0, 2.0, "staff_lying_knob", s)
    elif kind == "paladin":
        for i, x in enumerate((-2.25, -1.75)):
            m.box("right_arm" if i == 0 else "left_arm", "gorget", x, -2.5, -2.0, 4.0, 2.0, 4.0, key=f"pauldron{i}")
        m.box("body", "gorget", -3.0, -bh - 0.5, -2.5, 6.0, 1.5, 5.0, key="gorget")
        m.box("body", "tabard", -3.0, -bh + 0.5, -3.5 if g else -3.0, 6.0, bh - 0.5, 1.0, key="tab_front")
        m.box("body", "tabard_b", -3.0, -bh + 0.5, 2.0, 6.0, bh - 0.5, 0.5, key="tab_back")
        m.part("robe", "body", (0, 0, 0))
        m.box("robe", "tabard", -3.0, 0.0, -3.0, 6.0, 5.5, 0.5, key="tab_low")
        m.box("robe", "tabard_b", -3.0, 0.0, 2.5, 6.0, 5.5, 0.5, key="tab_low_b")
        m.part("cape", "body", (0, -bh, 2.5), (0.08, 0, 0))
        m.box("cape", "mantle", -bw / 2, 0.0, 0.0, bw, bh + 5.0, 0.5, key="cape")
        m.part("helm", "head", (0, 0, 0))
        m.box("helm", "helm", -4.5, -10.0, -4.5, 9.0, 3.5, 9.0, key="helm_dome")
        m.box("helm", "helm", -5.0, -6.5, -1.5, 1.0, 6.0, 6.5, key="helm_r")
        m.box("helm", "helm", 4.0, -6.5, -1.5, 1.0, 6.0, 6.5, key="helm_l")
        m.box("helm", "helm", -4.0, -6.5, 4.0, 8.0, 6.5, 1.0, key="helm_back")
        m.box("helm", "helm", -0.5, -11.0, -4.5, 1.0, 1.0, 9.0, key="helm_ridge")
        for a, hand in (("guard", -3.0), ("vigil", -5.0)):
            p = act(m, kind, "tool_r", a)
            n = planted(g, hand) - (0.0 if a == "guard" else 7.0)
            n = math.floor(n * 2) / 2
            m.box(p, "leather", -0.5, -2.5, -0.5, 1.0, 3.5, 1.0, key=f"sw_grip_{a}")
            m.box(p, "gilt", -1.0, -4.0, -1.0, 2.0, 1.5, 2.0, key=f"sw_pommel_{a}")
            m.box(p, "silver", -3.5, 1.0, -0.5, 7.0, 1.0, 1.0, key=f"sw_guard_{a}")
            m.box(p, "blade", -1.0, 2.0, -0.5, 2.0, n - 2.0, 0.5, key=f"sw_blade_{a}")
    elif kind == "elder":
        shoulders(m, g, 3.0)
        m.part("cape", "body", (0, -bh, 2.0), (0.06, 0, 0))
        m.box("cape", "mantle", -bw / 2 - 1.0, -0.5, 0.0, bw + 2, bh + L - 4.0, 1.0, key="cape")
        m.box("body", "clasp", -1.5, -bh + 0.5, -3.5, 2.5, 3.0, 0.5, key="clasp")
        m.box("head", "circlet", -4.5, -7.5, -4.5, 9.0, 1.0, 9.0, key="circlet")
        for i, x in enumerate((-4.0, -2.0, 1.0, 3.0)):  # a wreath of small leaves lying on the band
            m.box("head", "leafgreen", x, -8.0 + 0.5 * (i % 2), -5.0, 1.0, 1.0, 0.5, key=f"leaf{i}")
        if g == 0:
            m.part("long_beard", "head", (0, 0, 0))
            m.box("long_beard", "beard", -2.5, 0.5, -4.5, 5.0, 3.0, 0.5, key="beard_long")
            m.box("long_beard", "beard", -1.5, 3.5, -4.5, 3.0, 2.0, 0.5, key="beard_tip")

        def staff(part, tag, foot, x=0.0, z=0.0):
            m.box(part, "wood", x - 0.5, foot - 31.0, z - 0.5, 1.0, 31.0, 1.0, key=f"{tag}_shaft")
            for i, (dx, dy, w, hh) in enumerate(((-2.0, -35.0, 4.0, 1.0), (-2.0, -34.0, 1.0, 3.0), (1.0, -34.0, 1.0, 3.0), (-1.0, -31.5, 2.0, 1.0))):
                m.box(part, "bronze", x + dx, foot + dy, z - 0.5, w, hh, 1.0, key=f"{tag}_ring{i}")
            m.box(part, "leafgreen", x - 0.5, foot - 34.0, z - 0.25, 1.0, 2.0, 0.5, key=f"{tag}_leaf")

        staff(act(m, kind, "tool_l", "bless"), "stf", planted(g, -7.0))
        s = act(m, kind, "site", "meditate")
        staff(s, "stf_g", 0.0, 9.0, 2.0)
        ub(m, "stone", 7.5, 0, 0.5, 3.0, 1.0, 3.0, "stf_g_socket", s)
    elif kind == "temple_priest":
        shoulders(m, g, 2.0)
        m.box("body", "clasp", -1.5, -bh + 0.5, -3.5, 2.5, 3.0, 0.5, key="clasp")
        if g == 1:
            m.box("head", "circlet", -4.5, -7.5, -4.5, 9.0, 0.5, 9.0, key="circlet")
        book_held(m, kind, "read")
    elif kind == "acolyte":
        m.box("robe", "rope", -2.0, 0.0, -3.0, 1.0, 4.0, 0.5, key="cord_end")
        bowl = act(m, kind, "aux", "offering")
        m.box(bowl, "wood", -3.0, 0.5, -5.5, 6.0, 1.5, 4.0, key="of_bowl")
        m.box(bowl, "fruit", -2.0, -0.5, -4.5, 1.5, 1.0, 1.5, key="of_apple")
        m.box(bowl, "bread", 0.0, -0.5, -5.0, 2.5, 1.0, 2.0, key="of_bread")
    elif kind == "shrinekeeper":
        shoulders(m, g, 2.0)
        m.box("body", "clasp", -1.5, -bh + 0.5, -3.5, 2.5, 3.0, 0.5, key="clasp")
        censer(m, kind, "censer")
        s = act(m, kind, "site", "shrine")
        ub(m, "stone", -6.0, 0, -15.0, 12.0, 1.5, 8.0, "sh_step", s)
        ub(m, "stone", -3.0, 1.5, -13.0, 6.0, 7.5, 4.0, "sh_pillar", s)
        ub(m, "plank", -7.0, 9.0, -14.0, 14.0, 1.5, 6.5, "sh_table", s)
        ub(m, "dwood", -7.0, 10.5, -15.0, 1.5, 8.0, 1.5, "sh_post_r", s)
        ub(m, "dwood", 5.5, 10.5, -15.0, 1.5, 8.0, 1.5, "sh_post_l", s)
        ub(m, "dwood", -9.0, 18.5, -16.0, 18.0, 1.5, 4.0, "sh_lintel", s)
        ub(m, "clasp", -2.5, 12.5, -15.0, 5.0, 6.0, 1.0, "sh_sign", s)
        ub(m, "bronze", -5.5, 10.5, -11.5, 4.0, 1.5, 3.0, "sh_bowl", s)
        ub(m, "fruit", -5.0, 12.0, -11.0, 1.5, 1.0, 1.5, "sh_apple", s)
        ub(m, "bread", -3.5, 12.0, -10.5, 1.5, 0.5, 1.5, "sh_bread", s)
        ub(m, "clay", 2.0, 10.5, -11.5, 3.0, 2.0, 3.0, "sh_pot", s)
        for i, x in enumerate((2.5, 3.5, 4.0)):
            ub(m, "dwood", x, 12.5, -10.5 + (i % 2) * 0.5, 0.5, 3.0, 0.5, f"sh_stick{i}", s)
            ub(m, "ember", x, 15.5, -10.5 + (i % 2) * 0.5, 0.5, 0.5, 0.5, f"sh_tip{i}", s)


def build(kind, g):
    m = W.QModel(f"{kind}_{'mf'[g]}", (128, 128), K, lambda mat, q: m.painter(mat, q))
    W.build_body(m, g)
    build_kind(m, g, kind)
    return m


# ------------------------------------------------------------------------------------------------ the work: key frames

FIELDS = W.FIELDS + ("kneel", "cross", "mouth")
EXTRA = len(W.FIELDS)


def H(rh, lh, **kw):
    return dict(rh=rh, lh=lh, **kw)


CLASP = H((-0.9, -6.0, -4.6), (0.9, -6.0, -4.6), wr=-0.3, wl=-0.3)
PRAY = H((-1.0, -7.0, -5.4), (1.0, -7.0, -5.4), wr=1.8, wl=1.8, pr=(-0.5, 1.0, 0.1), pl=(0.5, 1.0, 0.1))  # elbows in
SIDES = H((-6.4, -1.4, -0.3), (6.4, -1.4, -0.3))
BOOKH = H((-3.8, -5.5, -6.2), (3.8, -5.5, -6.2))
LAP = H((-2.0, -2.0, -5.0), (2.0, -2.0, -5.0), wr=-0.4, wl=-0.4)
ST = W.ST


def f_(dur, pose, **kw):
    return F(dur, **dict(pose, **kw))


def seq(pose, *steps):
    return [f_(d, pose, **kw) for d, kw in steps]


def pray_kneel(**kw):
    return seq(dict(PRAY, kneel=1, **kw), (50, dict(hx=0.42)), (30, dict(hx=0.5, lean=0.08)), (50, dict(hx=0.42)), (40, dict(hx=0.0)))


def meditate():
    return seq(dict(LAP, cross=1), (60, dict(hx=0.12)), (50, dict(hx=0.18, dy=0.25)), (60, dict(hx=0.08, dy=0.0)), (50, dict(hx=0.15, dy=0.25)))


def bless(lh, tl=(0, 0), **kw):
    """The right hand drawn slowly in an arch over those before: up the left side, over, down."""
    def p(rh, **k):
        return H(rh, lh, tl=tl, **dict(kw, **k))
    return [f_(22, p((-2.0, -8.0, -6.0)), hx=0.1), f_(16, p((-7.0, -12.0, -6.5), wr=-0.8), hx=0.0), f_(16, p((-4.5, -17.0, -6.5), wr=-0.9), hx=-0.08),
            f_(16, p((-0.5, -13.0, -7.0), wr=-0.8), hx=0.0), f_(30, p((-3.0, -11.0, -7.0), wr=-0.8), hx=0.12, lean=0.06),
            f_(40, p((-5.0, -4.0, -3.5)), hx=0.05)]


def read(pose, lean=0.08):
    """At a book: head down over it, a page turned, now and then a look up to whoever listens."""
    turn = dict(pose, rh=(-1.0, pose["rh"][1] - 3.0, pose["rh"][2] - 1.0))
    return [f_(60, pose, hx=0.45, lean=lean, hy=-0.1), f_(50, pose, hx=0.45, lean=lean, hy=0.15), f_(12, turn, hx=0.45, lean=lean),
            f_(10, pose, hx=0.45, lean=lean), f_(40, pose, hx=-0.05, lean=0.0, hy=0.0)]


def swing(lh=(0.9, -9.0, -4.6)):
    def p(rh, pitch):
        return H(rh, lh, tr=(pitch, 0), wl=-0.6)
    return [f_(14, p((-3.0, -9.0, -7.5), 0.75), hx=0.1), f_(14, p((-3.0, -8.0, -6.5), -0.75), hx=0.15, lean=0.05),
            f_(14, p((-3.0, -9.0, -7.5), 0.75), hx=0.1), f_(14, p((-3.0, -8.0, -6.5), -0.75), hx=0.15, lean=0.05),
            f_(26, p((-3.5, -11.0, -7.0), 0.0), hx=-0.15, lean=-0.03)]


def sing():
    def p(mouth, hx, dy=0.0, yaw=0.0, d=16):
        return f_(d, BOOKH, mouth=mouth, hx=hx, dy=dy, yaw=yaw)
    return [p(1, -0.2, 0.0, 0.03, 30), p(1, -0.3, -0.2, 0.03, 20), p(0, 0.15, 0.2, 0.0, 8), p(1, -0.15, 0.0, -0.03, 26), p(0, 0.05, 0.0, -0.03, 8),
            p(1, -0.25, -0.2, 0.0, 34), p(0, 0.2, 0.2, 0.0, 14)]


def two(rh, pitch, d, **kw):
    return W.two(rh, pitch, d, **kw)


# (kind, activity) -> (rest pose, work frames, tool_r mode, tool_l mode)
def acts_of(kind):
    out = {}
    if kind == "archbishop":
        rest = H((-1.5, -7.0, -4.8), (8.2, -7.0, -2.0), tl=(0, 0))
        out["bless"] = (rest, bless((8.2, -7.0, -2.0)), "arm", "up")
    elif kind == "priest":
        out["read"] = (CLASP, read(H((-4.5, -4.5, -6.5), (4.5, -4.5, -6.5))), "arm", "arm")
        out["bless"] = (CLASP, bless((1.0, -7.0, -4.6)), "arm", "arm")
        rest = H((-4.5, -7.0, -5.5), (0.9, -8.0, -4.6), tr=(0, 0))
        out["censer"] = (rest, swing(), "up", "arm")
    elif kind == "monk":
        out["pray"] = (CLASP, pray_kneel(), "arm", "arm")
        out["read"] = (CLASP, read(H((-4.5, -4.5, -6.5), (4.5, -4.5, -6.5))), "arm", "arm")
    elif kind == "sister":
        out["pray"] = (CLASP, pray_kneel(), "arm", "arm")
        out["read"] = (BOOKH, read(BOOKH, 0.04), "arm", "arm")
    elif kind in ("chorister", "choirchild"):
        out["sing"] = (BOOKH, sing(), "arm", "arm")
    elif kind == "bellringer":
        def pull(y, **kw):
            return H((-5.0, y, -5.8), (-3.8, y + 3.0, -5.8), tr=(0, 0), aux=(y + 8.0, 0, 0), **kw)
        out["ring"] = (SIDES, [F(14, **pull(-17.0, hx=-0.4, lean=-0.06, legs=ST)), F(10, **pull(-9.0, hx=0.0, lean=0.14, dy=0.6, legs=ST)),
                               F(8, **pull(-5.0, hx=0.25, lean=0.3, dy=1.4, legs=ST)), F(14, **pull(-10.0, hx=0.0, lean=0.1, dy=0.4, legs=ST))], "arm", "arm")
    elif kind == "gravedigger":
        rest = H((-4.0, -7.0, -6.0), (-1.0, -9.0, -5.5), tr=(0.05, 0))

        def d(dur, rh, lh, **kw):
            return F(dur, **H(rh, lh, legs=ST, **kw))
        out["dig"] = (rest, [d(11, (-1.6, -7.0, -6.5), (1.8, -8.0, -6.0), tr=(0.1, 0), lean=0.25, hx=0.3),
                             d(8, (-1.6, -4.5, -9.0), (1.8, -7.5, -8.5), tr=(0.12, 0), lean=0.42, dy=0.8, hx=0.45),
                             d(10, (-1.6, -9.5, -6.0), (1.8, -10.0, -5.5), tr=(-0.4, 0), lean=0.1, hx=0.15),
                             d(10, (0.5, -9.0, -6.0), (4.0, -9.0, -5.0), tr=(-0.7, 0), lean=0.1, yaw=-0.35, hx=0.2),
                             d(24, (-1.6, -7.0, -6.5), (1.8, -9.0, -5.5), tr=(0.05, 0), lean=0.0, hx=0.0)], "up", "arm")
    elif kind == "gravekeeper":
        brush = [f_(16, two((-2.4, -3.5, -5.5), -0.4, 7.0), lean=0.2, yaw=0.3, hx=0.35, legs=ST),
                 f_(16, two((-0.4, -3.5, -5.5), -0.4, 7.0), lean=0.2, yaw=-0.3, hx=0.35, legs=ST)]
        out["sweep"] = (two((-1.4, -4.5, -5.0), -0.1, 7.0), brush, "up", "arm")
        rest = H((-6.4, -1.4, -0.3), (6.0, -7.0, -4.0), tl=(0, 0))
        look = [f_(30, H((-1.5, -7.0, -4.8), (5.0, -9.0, -6.5)), tl=(0, 0), hx=0.3, lean=0.1),
                f_(40, H((-1.5, -7.0, -4.8), (2.5, -12.0, -7.5)), tl=(0, 0), hx=0.2, lean=0.14),
                f_(40, H((-1.5, -7.0, -4.8), (3.0, -11.0, -7.5)), tl=(0, 0), hx=0.35, lean=0.16, hy=-0.15),
                f_(40, rest, hy=0.4)]
        out["lantern"] = (rest, look, "arm", "up")
    elif kind == "mourner":
        out["stand"] = (CLASP, seq(CLASP, (70, dict(hx=0.42, lean=0.06)), (16, dict(rh=(-1.0, -13.5, -5.5), hx=0.5, lean=0.08)),
                                   (20, dict(rh=(-0.5, -13.5, -5.5), hx=0.52, lean=0.08)), (50, dict(hx=0.35)), (40, dict(hx=0.1))), "arm", "arm")
        rest = H((-2.0, -6.0, -5.0), (1.0, -6.0, -4.6))
        down = H((-1.5, 1.0, -8.5), (1.0, -7.0, -4.8))
        out["kneel"] = (rest, seq(rest, (40, dict(kneel=1, hx=0.35)), (30, dict(down, kneel=1, lean=0.5, hx=0.3)),
                                  (20, dict(down, kneel=1, lean=0.52, hx=0.32)), (30, dict(kneel=1, hx=0.4)), (60, dict(PRAY, kneel=1, hx=0.5))), "arm", "arm")
    elif kind == "pilgrim":
        out["kneel"] = (CLASP, pray_kneel(), "arm", "arm")
        rest = H((-8.0, -7.0, -2.0), (6.4, -1.4, -0.3), tr=(0, 0))
        out["staff"] = (rest, seq(rest, (60, dict(hx=-0.2)), (40, dict(hx=0.4, lh=(1.5, -9.0, -4.8))), (60, dict(hx=0.45, lh=(1.5, -9.0, -4.8))),
                                  (40, dict(hx=-0.25, hy=0.2))), "up", "arm")
    elif kind == "paladin":
        guard = H((-0.6, -3.0, -5.4), (0.6, -4.4, -5.4), tr=(0, 0), wr=-0.2, wl=-0.2)
        out["guard"] = (guard, seq(guard, (80, dict()), (30, dict(hy=0.5)), (40, dict()), (30, dict(hy=-0.5)), (40, dict())), "up", "arm")
        vig = H((-0.6, -5.0, -5.4), (0.6, -6.4, -5.4), tr=(0, 0), kneel=1)
        stand = H((-0.6, -5.0, -5.4), (0.6, -6.4, -5.4), tr=(0, 0))
        out["vigil"] = (stand, seq(vig, (60, dict(hx=0.4)), (40, dict(hx=0.5)), (60, dict(hx=0.4)), (40, dict(hx=0.1))), "up", "arm")
    elif kind == "elder":
        rest = H((-1.5, -7.0, -4.8), (8.2, -7.0, -2.0), tl=(0, 0))
        out["meditate"] = (CLASP, meditate(), "arm", "arm")
        out["bless"] = (rest, bless((8.2, -7.0, -2.0)), "arm", "up")
    elif kind == "temple_priest":
        out["bless"] = (CLASP, [f_(30, H((-5.0, -9.0, -7.0), (5.0, -9.0, -7.0)), wr=-0.9, wl=-0.9, hx=0.0),
                                f_(30, H((-6.5, -15.0, -5.0), (6.5, -15.0, -5.0)), wr=-1.0, wl=-1.0, hx=-0.3, lean=-0.05),
                                f_(30, H((-6.5, -15.5, -5.0), (6.5, -15.5, -5.0)), wr=-1.0, wl=-1.0, hx=-0.35, lean=-0.05),
                                f_(30, CLASP, hx=0.25, lean=0.08), f_(30, CLASP, hx=0.1)], "arm", "arm")
        out["meditate"] = (CLASP, meditate(), "arm", "arm")
        out["read"] = (BOOKH, read(BOOKH, 0.04), "arm", "arm")
    elif kind == "acolyte":
        out["meditate"] = (CLASP, meditate(), "arm", "arm")
        hold = H((-3.2, -4.5, -6.0), (3.2, -4.5, -6.0), wr=-0.6, wl=-0.6)
        up_ = H((-3.2, -8.5, -6.5), (3.2, -8.5, -6.5), wr=-0.6, wl=-0.6)
        out["offering"] = (hold, [f_(50, hold, hx=0.2), f_(24, up_, aux=(-4.0, -0.5, 0), hx=-0.2), f_(40, up_, aux=(-4.0, -0.5, 0), hx=0.25, lean=0.12),
                                  f_(24, hold, hx=0.2)], "arm", "arm")
    elif kind == "shrinekeeper":
        rest = CLASP
        tend = [f_(24, H((-3.5, -3.0, -8.5), (2.0, -4.0, -6.0)), hx=0.35, lean=0.2),
                f_(20, H((3.0, -5.5, -9.0), (1.0, -5.0, -6.0)), hx=0.3, lean=0.25),
                f_(30, H((3.2, -6.0, -9.0), (1.0, -5.0, -6.0)), hx=0.3, lean=0.25),
                f_(20, CLASP, hx=0.1), f_(50, PRAY, hx=0.45, lean=0.2), f_(24, PRAY, hx=0.1)]
        out["shrine"] = (rest, tend, "arm", "arm")
        out["censer"] = (H((-4.5, -7.0, -5.5), (0.9, -8.0, -4.6), tr=(0, 0)), swing(), "up", "arm")
    assert tuple(out) == KINDS[kind][1], (kind, tuple(out))
    return out


def solve(g, rest, work, tool_r, tool_l):
    job = W.Job("x", "x", [], None, rest, work, tool_r=tool_r, tool_l=tool_l)
    base = dict(rh=W.HANG_R, lh=W.HANG_L, lean=0.0, dy=0.0)

    def one(fr):
        k = dict(base, **fr)
        return W.solve_frame(job, g, fr, base) + [float(k.get("kneel", 0)), float(k.get("cross", 0)), float(k.get("mouth", 0))]
    calm = dict(rest)
    calm.pop("kneel", None)
    idle = [f_(80, calm, hx=0.04), f_(50, calm, hy=0.35, dy=0.25), f_(40, calm), f_(50, calm, hy=-0.35, hx=-0.06)]
    return [[one(f) for f in idle], [one(f_(20, calm))], [one(f) for f in work]]


MODELS, ALL = {}, {}


def genders(kind):
    return [g for g in (0, 1) if KINDS[kind][0] >> g & 1]


def prepare():
    src = (ROOT / "src/main/java/com/mechanical/capital/ClericKind.java").read_text(encoding="utf-8")
    java = re.findall(r'[A-Z_]+\("(\w+)", (\d), (\d)', src)
    assert [(a, int(b), int(c)) for a, b, c in java] == [(k, v[0], len(v[1])) for k, v in KINDS.items()], java
    for kind in KINDS:
        for g in genders(kind):
            m = build(kind, g)
            keys = [c["key"] for p in m.parts for c in p["cubes"]]
            assert len(keys) == len(set(keys)), (kind, [k for k in keys if keys.count(k) > 1])
            MODELS[(kind, g)] = (m, W.pack_any(m))
            ALL[(kind, g)] = [solve(g, *v) for v in acts_of(kind).values()]


def helmed(kind, n):
    return kind == "paladin" and n in (0, 2, 4)


def paint_skin(kind, g, n):
    m, uv = MODELS[(kind, g)]
    S = variant(kind, g, n)
    if helmed(kind, n):
        S.hair_style, S.fringe, S.sb, S.side, S.back = "bald", 0, 0, 0, 0
    S.covered = W.covered(m, S)
    inner = make_painter(S)
    if kind == "paladin":  # helmets on three skins, bare heads on two
        m.painter = lambda mat, q: None if mat == "helm" and not helmed(kind, n) else inner(mat, q)
    else:
        m.painter = inner
    return paint(m.parts, uv, m.size, K)


# ------------------------------------------------------------------------------------------------ Java and assets

def write_geometry():
    methods, cases = [], []
    for ki, kind in enumerate(KINDS):
        for g in genders(kind):
            m, uv = MODELS[(kind, g)]
            name = f"{W.camel(kind)}{'MF'[g]}"
            methods.append(java_method(name, m.parts, uv, m.size))
            cases.append(f"            case {ki * 2 + g} -> {name}();")
    methods.append("    static LayerDefinition of(int kind, int gender) {\n        return switch (kind * 2 + gender) {\n" + "\n".join(cases)
                   + "\n            default -> throw new IllegalArgumentException();\n        };\n    }\n")
    write_java(JAVA / "CapitalClericGeometry.java", "com.mechanical.client.capital", "CapitalClericGeometry", "scripts/gen_capital_clerics.py", methods)


def write_poses():
    out = [f"""package com.mechanical.client.capital;

/**
 * GENERATED by scripts/gen_capital_clerics.py. Do not edit. FRAMES[kind * 2 + gender][activity][mode][frame][field]: mode 0 rest, 1 walking,
 * 2 at work; null where the kind has no such gender. Fields: {', '.join(FIELDS)}.
 */
final class CapitalClericPoses {{
    static final int FIELDS = {len(FIELDS)};
    static final float[][][][][] FRAMES = {{"""]
    for kind in KINDS:
        for g in (0, 1):
            if g not in genders(kind):
                out.append(f"        null, // {kind} {'mf'[g]}")
                continue
            acts = []
            for modes in ALL[(kind, g)]:
                strs = ['"' + ";".join(",".join(f"{v:.4f}".replace(".0000", "") for v in fr) for fr in md) + '"' for md in modes]
                acts.append("modes(" + ",\n                ".join(strs) + ")")
            out.append(f"        {{ // {kind} {'mf'[g]}\n            " + ",\n            ".join(acts) + "},")
    out.append("""    };

    private static float[][][] modes(String... modes) {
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

    private CapitalClericPoses() {}
}
""")
    (JAVA / "CapitalClericPoses.java").write_text("\n".join(out), encoding="utf-8")


def egg():
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            dx, dy = (x - 7.5) / 6.2, (y - 8.6) / 7.4
            if dx * dx + dy * dy <= 1:
                c = lerp(shade(IVORY, 0.55), shade(IVORY, 1.15), 0.5 - 0.5 * (dx * 0.6 + dy * 0.8))
                if 9 <= y <= 10:
                    c = CRIMSON
                if h(x, y, 17) > 0.85:
                    c = MOSS
                img.putpixel((x, y), (*c, 255))
    img.save(TEX / "item/capital_cleric_spawn_egg.png")
    for path, data in ((A / "items/capital_cleric_spawn_egg.json", {"model": {"type": "minecraft:model", "model": "mechanical:item/capital_cleric_spawn_egg"}}),
                       (A / "models/item/capital_cleric_spawn_egg.json", {"parent": "minecraft:item/generated", "textures": {"layer0": "mechanical:item/capital_cleric_spawn_egg"}})):
        path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")


def write_lang():
    p = A / "lang/en_us.json"
    t = p.read_bytes().decode("utf-8")
    if '"entity.mechanical.capital_cleric"' in t:
        return
    nl = "\r\n" if "\r\n" in t else "\n"
    new = {"entity.mechanical.capital_cleric": "Capital Cleric", "item.mechanical.capital_cleric_spawn_egg": "Capital Cleric Spawn Egg"}
    for kind, (a, b) in LINES.items():
        new[f"entity.mechanical.capital_cleric.{kind}.line.a"] = a
        new[f"entity.mechanical.capital_cleric.{kind}.line.b"] = b
    at_ = t.index('"entity.mechanical.capital_mage"')
    at_ = t.rindex("\n", 0, at_) + 1
    t = t[:at_] + "".join(f"  {json.dumps(k)}: {json.dumps(v)},{nl}" for k, v in new.items()) + t[at_:]
    json.loads(t)
    p.write_bytes(t.encode("utf-8"))


def write_all():
    for kind in KINDS:
        for g in genders(kind):
            for n in range(SKINS):
                p = TEX / f"entity/capital/cleric/{kind}_{'mf'[g]}_{n}.png"
                p.parent.mkdir(parents=True, exist_ok=True)
                paint_skin(kind, g, n).save(p, optimize=True)
    write_geometry()
    write_poses()
    egg()
    write_lang()


# ------------------------------------------------------------------------------------------------ previews (keep posed() in step with CapitalClericModel)

BG = (62, 62, 66)


def pose_at(kind, g, a, mode, t):
    fr = ALL[(kind, g)][a][mode]
    t = t % sum(f[0] for f in fr)
    for i, f in enumerate(fr):
        if t < f[0] or i == len(fr) - 1:
            nxt = fr[(i + 1) % len(fr)]
            s = t / f[0]
            s = s * s * (3 - 2 * s)
            return dict(zip(FIELDS, [f[j] + (nxt[j] - f[j]) * s for j in range(len(f))]))
        t -= f[0]


def posed(kind, g, a, mode, t):
    s = pose_at(kind, g, a, mode, t)
    L = W.BODY[g]["l"]
    kn, cr = s["kneel"], s["cross"]
    P, _ = {}, None
    sink = max(0.0, s["dy"])
    drop = sink + 7.0 * kn + (L - 2.0) * cr
    hr, kr = W.knees(sink, s["legr"], L)
    hl, kl = W.knees(sink, s["legl"], L)
    mix = lambda a0, kv, cv: a0 * (1 - kn - cr) + kv * kn + cv * cr
    w = tuple(0.4 * s[p + "x"] if abs(s[p + "y"]) + abs(s[p + "z"]) < 0.01 else 0.0 for p in ("tr", "tl"))
    dy = s["dy"] + 7.0 * kn + (L - 2.0) * cr
    robed = kind not in LEGGED
    P["body"] = ((0, dy, 0), (s["lean"], s["yaw"], 0))
    P["head"] = ((0, 0, 0), (s["hx"], s["hy"], 0))
    for side, p in (("right", "r"), ("left", "l")):
        P[side + "_arm"] = ((0, 0, 0), (s[p + "ax"], s[p + "ay"], s[p + "az"]))
        P[side + "_fore"] = ((0, 0, 0), (s[p + "fx"], s[p + "fy"], s[p + "fz"]))
    P["right_hand"], P["left_hand"] = ((0, 0, 0), (w[0], 0, 0)), ((0, 0, 0), (w[1], 0, 0))
    P["tool_r"] = ((0, 0, 0), (s["trx"] - w[0], s["try"], s["trz"]))
    P["tool_l"] = ((0, 0, 0), (s["tlx"] - w[1], s["tly"], s["tlz"]))
    P["aux"] = ((0, s["auxy"] if kind != "bellringer" else 0, s["auxz"] if kind != "bellringer" else 0), (s["auxrx"], 0, 0))
    P["sally"] = ((0, s["auxy"] if kind == "bellringer" else 0, 0), (0, 0, 0))
    for side, hip, knee, sg in (("right", hr, kr, 1.0), ("left", hl, kl, -1.0)):
        P[side + "_leg"] = ((0, drop, 0), (mix(hip, -0.95, -1.5), sg * 0.7 * cr, 0))
        P[side + "_shin"] = ((0, 0, 0), (mix(knee, 2.5, 0.1), 0, -sg * 2.2 * cr))
    P["robe"] = ((0, 0, 0), (-s["lean"] * 0.85 - 0.18 * kn, 0, 0))
    P["cape"] = ((0, 0, 0), (s["lean"] * -0.8 + 0.5 * cr + 0.2 * kn, 0, 0))
    P["apron_low"] = ((0, 0, 0), (-s["lean"] * 0.7, 0, 0))
    P["long_beard"] = ((0, 0, 0), (-s["hx"] * 0.7, 0, 0))
    scales, hidden = {}, set()
    avail = L - drop - 0.25
    if robed:
        scales["robe"] = min(1.0, max(0.2, avail / 5.5))
        low = (avail - 5.5) / (L - 6.25)
        if low < 0.05:
            hidden.add("robe_low")
        else:
            scales["robe_low"] = min(1.0, low)
        if kn < 0.5:
            hidden.add("pool")
        if cr < 0.5:
            hidden.add("lap")
    if kind == "paladin":
        scales["robe"] = min(1.0, max(0.3, (L - drop) / 5.5))
    if "cape" in [p["name"] for p in MODELS[(kind, g)][0].parts]:
        scales["cape"] = 1.0 - 0.35 * cr - 0.15 * kn
    if s["mouth"] < 0.5:
        hidden.add("mouth")
    if mode == 1:
        hidden.add("site")
    return P, scales, hidden


def texels(kind, g, a, parts, uv, img, P, scales, hidden):
    """model_preview.texels with a y scale per part (a head scale too) and hidden parts."""
    sk = np.asarray(img.convert("RGBA"))
    byname = {p["name"]: p for p in parts}
    head_s = KINDS[kind][3]
    pos, nrm, col, two = [], [], [], []

    def shown(p):
        while p is not None:
            m_ = re.search(r"_a(\d)$", p["name"])
            if m_ and int(m_.group(1)) != a or p["name"] in hidden:
                return False
            p = byname.get(p["parent"]) if p["parent"] else None
        return True

    def under_head(p):
        while p is not None:
            if p["name"] == "head":
                return True
            p = byname.get(p["parent"]) if p["parent"] else None
        return False
    for p in parts:
        if not shown(p):
            continue
        R, t = world(parts, p["name"], P)
        hs = head_s if under_head(p) else 1.0
        ys = scales.get(p["name"], 1.0)
        for c in p["cubes"]:
            u, v = uv[c["key"]]
            x0, y0, z0, w, hh, d = c["box"]
            for face, tx, ty, x, y, z, *_ in face_texels(u, v, x0, y0, z0, w, hh, d, K):
                rgba = sk[ty, tx]
                if rgba[3] < 128:
                    continue
                if c["mirror"]:
                    x = 2 * x0 + w - x
                pos.append([a0 + b0 for a0, b0 in zip(mv(R, (x * hs, y * ys * hs, z * hs)), t)])
                nrm.append(mv(R, NORMALS[face]))
                col.append([min(255, ch * {"top": 1.0, "bottom": 0.5, "front": 0.86, "back": 0.8, "left": 0.66, "right": 0.66}[face]) for ch in rgba[:3]])
                two.append(0 in (w, hh, d))
    return np.array(pos), np.array(nrm), np.array(col), np.array(two)


_IMG = {}


def img_of(kind, g, n):
    if (kind, g, n) not in _IMG:
        _IMG[(kind, g, n)] = paint_skin(kind, g, n)
    return _IMG[(kind, g, n)]


def render(kind, g, n, a=0, mode=2, t=0, yaw=0.5, cell=(220, 340), px=None, centre=(0.0, 6.0, -3.0), pitch=0.14, scaled=True):
    from model_preview import view
    m, uv = MODELS[(kind, g)]
    P, scales, hidden = posed(kind, g, a, mode, t)
    pos, nrm, col, two = texels(kind, g, a, m.parts, uv, img_of(kind, g, n), P, scales, hidden)
    s = KINDS[kind][2] if scaled else 1.0
    pos = (pos - (0, 24, 0)) * s + (0, 24, 0)
    return view(pos, nrm, col, two, yaw, pitch, px or cell[1] / 45.0, cell, K, np.array(centre))


def sheet(cells, labels, cols, path, title=""):
    cw, ch = cells[0].size
    rows = (len(cells) + cols - 1) // cols
    out = Image.new("RGB", (cw * cols, rows * (ch + 14) + 18), (30, 28, 30))
    d = ImageDraw.Draw(out)
    d.text((6, 4), title, fill=(240, 230, 214))
    for i, im in enumerate(cells):
        x, y = (i % cols) * cw, 18 + (i // cols) * (ch + 14)
        out.paste(im.point(lambda v: v), (x, y + 14))
        if labels:
            d.text((x + 4, y + 2), labels[i], fill=(220, 212, 200))
    out.save(path)


def previews(d):
    d.mkdir(parents=True, exist_ok=True)
    for name, ids in (("montage_cathedral", CHURCH), ("montage_temple", IDS[12:])):
        cells, labels = [], []
        for g in (0, 1):
            for i, k in enumerate(ids):
                gg = g if g in genders(k) else genders(k)[0]
                a = len(KINDS[k][1]) - 1 if k in ("pilgrim", "elder") else 0
                cells.append(render(k, gg, (i + 2 * g) % SKINS, a, 0, 0, 0.45, (190, 330), px=7.4, centre=(0.0, 6.0, 0.0)))
                labels.append(f"{k} {'mf'[gg]}")
        sheet(cells, labels, len(ids) if len(ids) < 8 else 6, d / f"{name}.png", name)
    for kind in IDS:
        gs = genders(kind)
        cells = [render(kind, g, n, 0, 0, 0, 0.45, (200, 340), px=7.0) for g in gs for n in range(SKINS)]
        sheet(cells, None, SKINS, d / f"sheet_{kind}.png", f"{kind}: skins 0..4 ({'/'.join('mf'[g] for g in gs)})")
        cells, labels = [], []
        for a, name in enumerate(KINDS[kind][1]):
            frames = ALL[(kind, gs[0])][a][2]
            starts = np.cumsum([0] + [f[0] for f in frames])[:-1]
            pick = [starts[int(i)] for i in np.linspace(0, len(starts) - 1, 4)]
            for i, t in enumerate(pick):
                cells.append(render(kind, gs[i % len(gs)], 1, a, 2, t, 0.85 if i < 3 else 0.2, (250, 370), px=6.8, centre=(0.0, 6.0, -5.0)))
                labels.append(f"{name} t={int(t)}")
        sheet(cells, labels, 4, d / f"work_{kind}.png", f"{kind}: work loop")
    faces, labels = [], []
    for kind in IDS:
        for n in range(SKINS):
            g = genders(kind)[n % len(genders(kind))]
            faces.append(render(kind, g, n, 0, 0, 0, 0.22, (170, 190), px=11.0, centre=(0.0, -1.5, -4.0), pitch=0.05, scaled=False))
            labels.append(f"{kind} {'mf'[g]}{n}")
    sheet(faces[:40], labels[:40], 5, d / "faces_a.png")
    sheet(faces[40:], labels[40:], 5, d / "faces_b.png")
    for kind in ("archbishop", "elder"):
        cells = [render(kind, g, n, len(KINDS[kind][1]) - 1, 2, 0, yaw, (300, 520), px=11.0, centre=(0.0, 4.0, 0.0))
                 for g, n in ((0, 0), (1, 1)) for yaw in (0.0, 0.7, 1.57, 3.14)]
        cells += [render(kind, g, n, 0, 0, 0, 0.2, (300, 300), px=22.0, centre=(0.0, -3.0, -4.0), pitch=0.05)
                  for g, n in ((0, 0), (0, 1), (1, 1), (1, 2))]
        sheet(cells[:8], None, 4, d / f"{kind}_sheet.png", f"{kind}: front, three-quarter, side, back (m, f)")
        sheet(cells[8:], None, 4, d / f"{kind}_faces.png", f"{kind}: faces")


def main():
    prepare()
    write_all()
    if "--preview" in sys.argv:
        previews(Path(sys.argv[sys.argv.index("--preview") + 1]))


if __name__ == "__main__":
    main()
