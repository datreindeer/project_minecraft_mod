"""The Capital's mages (capital/CapitalMage.java, capital/MageKind.java), built on the Wizard's own boxes and painter (gen_wizards.py:
build_model, painter) so they look like the Order's wizards; their Guild Master is the old one and not made here. Writes:
- client/capital/CapitalMageGeometry.java: one layer per kind and gender.
- textures/entity/capital/mage/<kind>_<m|f>_<n>.png and ..._glow.png, the spawn egg. Lang lines are hand-kept in en_us.json.
- --preview <dir>: montages at rest and casting, side by side with the old wizards, faces.
Run: python scripts/gen_capital_mages.py   (add --preview <dir>)
"""
import math
import re
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

sys.path.insert(0, str(Path(__file__).resolve().parent))
import gen_wizards as W  # noqa: E402
from box_paint import h, java_method, lerp, pack, paint, shade, write_java  # noqa: E402
from critter_paint import mm, mv, rot_matrix, world  # noqa: E402

ROOT = W.ROOT
A, TEX = W.A, W.TEX
JAVA = ROOT / "src/main/java/com/mechanical/client/capital"
GENDERS = "mf"

GOLD = (176, 146, 84)


def pal(robe, mantle, glow, trim=GOLD):
    return dict(robe=robe, mantle=mantle, glow=glow, trim=trim)


# id: (head: hat | hood | bare, hands: staff | prop | free, palette) in MageKind's order
KINDS = {
    "pyromancer": ("bare", "free", pal((122, 46, 34), (78, 30, 28), (255, 150, 60))),
    "cryomancer": ("hood", "staff", pal((74, 94, 122), (48, 62, 90), (160, 220, 255), (150, 164, 184))),
    "stormcaller": ("hat", "staff", pal((90, 94, 104), (56, 60, 72), (255, 226, 110), (186, 164, 70))),
    "geomancer": ("hood", "staff", pal((86, 86, 54), (86, 62, 42), (204, 170, 90), (140, 116, 78))),
    "illusionist": ("hood", "free", pal((32, 84, 86), (22, 54, 64), (130, 230, 215), (96, 150, 146))),
    "enchanter": ("bare", "free", pal((94, 52, 90), (60, 34, 66), (214, 150, 240))),
    "alchemist": ("bare", "prop", pal((102, 88, 50), (70, 56, 36), (170, 220, 90), (150, 124, 76))),
    "healer": ("bare", "free", pal((188, 180, 158), (112, 130, 100), (190, 240, 160), (130, 146, 110))),
    "summoner": ("hood", "staff", pal((54, 42, 86), (34, 28, 58), (170, 130, 255), (128, 110, 160))),
    "diviner": ("hat", "staff", pal((36, 44, 84), (24, 28, 56), (170, 200, 255), (150, 156, 180))),
    "archivist": ("bare", "free", pal((104, 34, 52), (70, 24, 40), (255, 206, 130))),
    "apprentice": ("bare", "prop", pal((122, 110, 96), (96, 84, 72), (190, 210, 220), (86, 74, 62))),
    "warden": ("bare", "staff", pal((124, 130, 144), (88, 92, 108), (190, 130, 255), (122, 82, 170))),
}
BOOK = ("archivist",)  # one floating book

# (skin, hair, beard 0 none / 1 short / 2 long, iris)
PEOPLE = [((226, 182, 150), (202, 204, 210), 2, (70, 96, 124)), ((150, 104, 76), (216, 216, 220), 2, (62, 40, 28)),
          ((232, 190, 158), (104, 72, 46), 1, (68, 100, 70)), ((112, 78, 56), (46, 36, 34), 0, (52, 32, 24)),
          ((214, 166, 128), (136, 70, 38), 2, (84, 66, 40))]
TONES = (1.0, 0.92, 1.07, 0.96, 1.03)


def person(kind, g, n):
    i = list(KINDS).index(kind)
    skin, hair, beard, iris = PEOPLE[(n + i) % 5]
    if kind == "apprentice":
        hair = ((104, 72, 46), (46, 36, 34), (136, 70, 38), (188, 156, 96), (86, 58, 40))[n]
        beard = 0
    if g == 1:
        beard = 0
    return skin, hair, beard, iris


def palette(kind, g, n):
    skin, hair, _, _ = person(kind, g, n)
    p = dict(KINDS[kind][2], skin=skin, hair=hair)
    for k in ("robe", "mantle"):
        p[k] = shade(p[k], TONES[n])
    return p


# ------------------------------------------------------------------------------------------------ painting

def extra_for(kind, g, n):
    """What differs from the Wizard's painter: faces without beards, hoods, hair, props."""
    v = palette(kind, g, n)
    skin, hair, beard, iris = person(kind, g, n)
    head = KINDS[kind][0]
    R, Mn, T = W.ramp(v["robe"]), W.ramp(v["mantle"]), W.ramp(v["trim"])
    H = W.ramp(v["hair"], (0.56, 0.72, 0.86, 1.0, 1.1))
    S = W.ramp(v["skin"], (0.66, 0.78, 0.9, 1.0, 1.07))
    glow = v["glow"]
    G = [W.tone(glow, 0.7), glow, lerp(glow, (255, 255, 255), 0.45), lerp(glow, (255, 255, 255), 0.8)]
    lip = lerp(S[2], (170, 70, 70), 0.55 if g else 0.35)
    steel = W.ramp((142, 148, 162))
    paper = W.ramp((226, 214, 180))

    def mat(m, q):
        f, i, j, fw, fh = q.face, q.i, q.j, q.fw, q.fh
        if m == "pages":
            return (paper[1] if f == "top" and i in (3, 4) else paper[2] if f == "top" and j % 2 and i % 4 != 0 else paper[3]), False
        if m == "cover":
            return (T[2] if f != "bottom" and (i in (0, fw - 1)) else Mn[2]), False
        if m == "face" and f == "front":
            if j == 0 and head != "hat":
                return H[2], False
            if j == 2 and g == 1:
                return (H[1] if i in (1, 2, 5, 6) else H[3] if i in (0, 7) else S[3]), False
            if j == 3:
                if i in (0, 7):
                    return H[3], False
                if kind == "archivist" and i in (3, 4):
                    return T[1], False                                    # the bridge of the spectacles
                return {1: W.WHITE_EYE, 2: iris, 3: S[2], 4: S[2], 5: iris, 6: W.WHITE_EYE}[i], False
            if j == 4 and kind == "archivist" and i not in (3, 4):
                return T[2], False                                        # their lower rim
            if j >= 6 and beard == 0:
                if i in (0, 7):
                    return (H[2] if g else S[2]), False
                if j == 6 and i in (3, 4):
                    return lip, False
                return (S[3] if j == 6 else S[2] if i in (1, 6) else S[3]), False
            return None
        if m in ("beard1", "beard2", "beard3") and (beard == 0 or beard == 1 and m != "beard1"):
            return None, False
        if m == "beard1" and beard == 1 and j >= 3:
            return None, False
        if m == "hood":
            if f == "bottom":
                return Mn[0], False
            if f == "front":                                              # the hem round the face
                if kind == "illusionist" and (i + j) % 3 == 0:
                    return G[1], True                                     # a shimmer along the edge
                return (T[3] if i == 0 else T[2]), False
            if f == "top":
                return (Mn[4] if i < fw // 2 else Mn[3]), False
            return (Mn[3] if f == "right" else Mn[2]) if (i % 4) else Mn[2], False
        if m == "haircap":
            if f == "bottom":
                return (None, False)
            if f == "front" and j == fh - 1 and i in (3, 4, 5):
                return None, False                                        # the parting over the forehead
            return [H[3], H[2], H[4], H[3], H[2]][(i + (j if f == "top" else 0) // 3) % 5], False
        if m in ("hem_f", "hem_b"):
            if kind == "apprentice" and j < fh - 2 and f in ("front", "back"):
                return [R[1], R[4], R[3], R[2]][i % 4], False             # no runes yet
            if kind == "illusionist" and j == fh - 1 and i % 3 == 0:
                return G[1], True
            return None
        if m in ("stole", "stole_low"):
            if f != "front":
                return T[1], False
            if kind == "enchanter" and j % 3 == 1 and i == (j // 3) % 2:
                return G[1], True                                         # one line of runes
            return (T[3] if i == 0 else T[2]), False
        if m == "apron":
            L = W.LEATHER
            if f != "front":
                return L[1], False
            return (L[3] if j == 0 or i == 0 else L[1] if (i, j) in ((2, 4), (3, 4), (5, 4), (6, 4)) else L[2]), False
        if m == "plate":
            if f == "front" and i in (3, 4) and j in (1, 2):
                return (G[2], True) if (i, j) == (3, 1) else (G[1], True)
            if i in (0, fw - 1) or j in (0, fh - 1):
                return (T[3] if f in ("front", "right", "top") else T[1]), False
            return (steel[4] if i <= 2 else steel[3] if i <= 5 else steel[2]), False
        if m == "flask":
            if j == 0 and f != "top":
                return (190, 214, 214), False
            return (G[2] if (i, j) == (0, 1) else G[0]), f == "front" and (i, j) == (1, 1)
        if m == "book":
            if f in ("top", "bottom", "left"):
                return paper[3 if j % 2 else 2], False
            if f == "front" and (i, j) in ((2, 2), (2, 3)):
                return T[3], False
            return (Mn[3] if i else Mn[1]), False
        if m == "wisp":
            return (G[3] if f == "front" and (i, j) == (0, 1) else G[2] if f != "bottom" and j == 1 else G[1]), True
        if m == "wisp_tip":
            return (G[0] if j == 0 else G[1]), True
        return None

    return mat


# ------------------------------------------------------------------------------------------------ geometry

def drop(m, *names):
    m.parts[:] = [p for p in m.parts if p["name"] not in names]
    for n in names:
        m.by.pop(n, None)


def cut(m, part, *mats):
    m.by[part]["cubes"] = [c for c in m.by[part]["cubes"] if c["mname"] not in mats]


# the left hand while casting (staff-less mages), where the wisp sits
CAST_LEFT = {"left_arm": ((0, 0, 0), (-0.7, 0, -0.09)), "left_forearm": ((0, 0, 0), (-0.8, 0, 0))}


def build(kind, g, colour):
    head, hands, _ = KINDS[kind]
    m, _ = W.build_model(colour)
    old = kind not in ("apprentice",) and g == 0
    if head != "hat":
        drop(m, "hat", "hat2", "hat3", "hat4", "hat5")
    if head == "hood":
        cut(m, "head", "sidehair", "backhair")
        m.box("head", "hood", -5, -10, -5, 10, 2, 10, key="hood_top")
        m.box("head", "hood", -5, -8, -5, 1, 9, 9, key="hood_r")
        m.box("head", "hood", 4, -8, -5, 1, 9, 9, key="hood_l")
        m.box("head", "hood", -5, -8, 4, 10, 10, 1, key="hood_back")
        m.part("hood_tip", "head", (0, -9, 4), (-0.5, 0, 0))
        m.box("hood_tip", "hood", -2, -1, 0, 4, 3, 3, key="hood_tip")
    if head == "bare":
        m.box("head", "haircap", -4.5, -9, -4.5, 9, 2, 9, key="haircap")
    if g == 1 or kind == "apprentice":
        cut(m, "head", "nose", "brow")
        m.box("head", "nose", -1, -4, -5, 2, 2, 1, key="nose_small")
    if not old:
        drop(m, "beard", "beard2", "beard3")
    if g == 1 and head != "hood":
        cut(m, "head", "sidehair", "backhair")
        m.box("head", "sidehair", -5, -7, -3.5, 1, 11, 7, key="sidehair_f")
        m.box("head", "sidehair", 4, -7, -3.5, 1, 11, 7, mirror=True, key="sidehair_f")
        m.box("head", "backhair", -4, -7, 4, 8, 13, 1, key="backhair_f")
    if hands != "staff":
        drop(m, "staff", "orb", "halo")
    if hands == "free":
        m.by["right_arm"]["rot"] = (W.LEFT_ARM[0], 0, -W.LEFT_ARM[2])
        m.by["right_forearm"]["rot"] = W.LEFT_FORE
    if kind in ("healer", "enchanter"):
        for k, x in enumerate((-3.5, 1.5)):
            m.box("body", "stole", x, 3.5, -3, 2, 7, 1, mirror=k == 1, key="stole")
            m.box("robe_front", "stole_low", x, 0, -4, 2, 8, 1, mirror=k == 1, key="stole_low")
    if kind == "alchemist":
        m.box("robe_front", "apron", -4, 0, -4, 8, 8, 1, key="apron")
    if kind == "warden":
        m.box("body", "plate", -4, 3.5, -3, 8, 5, 1, key="plate")
    if hands == "prop":
        Ra, _ = world(m.parts, "right_forearm")
        m.part("prop", "right_forearm", (0, W.HAND_Y, 0), W.euler(W.transpose(Ra)))
        if kind == "alchemist":
            m.box("prop", "flask", -1.5, -4.5, -1.5, 3, 3, 3, key="flask")
            m.box("prop", "knot", -0.5, -6.5, -0.5, 1, 2, 1, key="neck")
        else:
            m.box("prop", "book", -2.5, -6, -2.5, 5, 6, 2, key="heldbook")
    if kind in BOOK:
        m.part("book", "body", (8, 6, -7), (-0.55, -0.35, 0))
        m.box("book", "cover", -4.5, 0, -3, 9, 1, 6, key="cover")
        m.box("book", "pages", -4, -1, -2.5, 8, 1, 5, key="pages")
    if hands != "staff":
        R, t = world(m.parts, "left_forearm", CAST_LEFT)
        x, y, z = (a + b for a, b in zip(mv(R, (0, W.HAND_Y, 0)), t))
        m.part("wisp", "body", (round(x + 2, 1), round(y - 1.5, 1), round(z - 2, 1)))
        m.box("wisp", "wisp", -1, -1, -1, 2, 2, 2, key="wisp")
        m.box("wisp", "wisp_tip", -0.5, -3, -0.5, 1, 2, 1, key="wisp_tip")
    return m


MODELS = {}


def pack_any(m):
    for hgt in (128, 160, 192, 256):
        try:
            m.size = (128, hgt)
            return pack(m.parts, 128, hgt)
        except AssertionError:
            continue
    raise AssertionError("no texture size fits " + m.name)


def prepare():
    java = re.findall(r'[A-Z_]+\("(\w+)"\)', (ROOT / "src/main/java/com/mechanical/capital/MageKind.java").read_text())
    assert java == list(KINDS), (java, list(KINDS))
    for kind in KINDS:
        for g in (0, 1):
            m = build(kind, g, lambda mat, q: None)
            MODELS[(kind, g)] = (m, pack_any(m))


def paint_skin(kind, g, n):
    v = palette(kind, g, n)
    skin_paint, glow_paint = W.painter(v, extra_for(kind, g, n))
    uv = MODELS[(kind, g)][1]
    out = []
    for colour in (skin_paint, glow_paint):
        m = build(kind, g, colour)
        m.size = MODELS[(kind, g)][0].size
        out.append(paint(m.parts, uv, m.size))
    return out


# ------------------------------------------------------------------------------------------------ motion (CapitalMageModel.setupAnim; keep in step)

def pose(kind, g, t=0.0, walk=0.0, wpos=0.0, cast=0.0, study=0.0):  # study: the archivist reading
    """walk 0..1 (speed), cast = the casting mode's weight, study = at the floating book. -> (pose, hidden parts)."""
    hands = KINDS[kind][1]
    parts = MODELS[(kind, g)][0].parts
    rest = {p["name"]: p["rot"] for p in parts}
    P = {}

    def add(name, dp=(0, 0, 0), dr=(0, 0, 0)):
        o = P.get(name, ((0, 0, 0), (0, 0, 0)))
        P[name] = (tuple(a + b for a, b in zip(o[0], dp)), tuple(a + b for a, b in zip(o[1], dr)))

    sw, sn, idle = math.cos(wpos) * walk, math.sin(wpos) * walk, 1 - walk
    c = cast * (0.5 + 0.2 * math.sin(t * 0.05)) if hands == "staff" else cast * (0.85 + 0.15 * math.sin(t * 0.09))
    flare = cast * max(0.0, math.sin(t * 0.07)) ** 3
    open_ = abs(sw) * 0.46
    lean = c * 0.08
    add("right_leg", dr=(sw * 0.5, 0, 0))
    add("left_leg", dr=(-sw * 0.5, 0, 0))
    add("robe_front", dr=(-open_ - lean, 0, sn * 0.03))
    add("robe_back", dr=(open_ * 0.8 - lean, 0, sn * 0.03))
    add("hem_front", dr=(-open_ * 0.25 - math.sin(t * 0.09) * 0.02 * idle, 0, 0))
    add("hem_back", dr=(open_ * 0.35 + math.sin(t * 0.09 + 1) * 0.02 * idle, 0, 0))
    add("body", dp=(0, abs(sw) * 0.7 + math.sin(t * 0.08) * 0.2 * idle, 0), dr=(lean, sn * 0.05, sn * 0.025))
    breathe = math.sin(t * 0.08) * idle
    add("head", dr=(math.sin(t * 0.05) * 0.03 * idle + study * 0.22, -study * 0.3, 0))
    if hands == "staff":
        tick = t % 150
        tap = max(0.0, math.sin(tick / 18 * math.pi)) if tick < 18 else 0.0
        add("left_arm", dr=(sw * 0.5 - c * 1.15 - study * 0.5, 0, -breathe * 0.03 - c * 0.15))
        add("left_forearm", dr=(-abs(sw) * 0.2 - c * 0.45 - study * 0.9, 0, 0))
        add("right_arm", dr=(-max(0.0, sw) * 0.42 - tap * 0.12 * idle - c * 1.45, 0, breathe * 0.03))
        add("right_forearm", dr=(c * 0.85, 0, 0))
        chain = mm(mm(rot_matrix(*P["body"][1]), rot_matrix(*(a + b for a, b in zip(rest["right_arm"], P["right_arm"][1])))),
                   rot_matrix(*(a + b for a, b in zip(rest["right_forearm"], P["right_forearm"][1]))))
        want = W.euler(mm(W.transpose(chain), rot_matrix(c * 0.6, 0, 0)))
        add("staff", dr=tuple(a - b for a, b in zip(want, rest["staff"])))
    else:
        add("left_arm", dr=(sw * 0.5 - c * 0.7 - study * 0.5, 0, -breathe * 0.03 - c * 0.09))
        add("left_forearm", dr=(-abs(sw) * 0.2 - c * 0.8 - study * 0.9, 0, 0))
        if hands == "free":
            add("right_arm", dr=(-sw * 0.5 - c * 0.7, 0, breathe * 0.03 + c * 0.09))
            add("right_forearm", dr=(-abs(sw) * 0.2 - c * 0.8 - math.sin(t * 0.13) * 0.12 * cast, 0, 0))
        else:
            add("right_arm", dr=(-c * 0.15, 0, breathe * 0.03))
    add("beard2", dr=(-abs(sw) * 0.12, 0, math.sin(t * 0.06) * 0.05 * idle + sn * 0.08))
    add("beard3", dr=(-abs(sw) * 0.12, 0, math.sin(t * 0.06 - 0.6) * 0.07 * idle + sn * 0.1))
    nod = math.sin(t * 0.07) * 0.04 + abs(sw) * 0.06
    for i, nm in enumerate(("hat3", "hat4", "hat5")):
        add(nm, dr=(nod * (1 + i * 0.6), 0, (math.sin(t * 0.05 + i * 0.5) * 0.04 + sn * 0.05) * (1 + i)))
    add("book", dp=(0, math.sin(t * 0.08) * 0.5, 0))
    hid = set()
    if flare <= 0.05:
        hid.add("halo")
    if cast <= 0.5:
        hid.add("wisp")
    return P, hid


# ------------------------------------------------------------------------------------------------ Java and assets

def camel(i):
    p = i.split("_")
    return p[0] + "".join(x.capitalize() for x in p[1:])


def write_geometry():
    methods, cases = [], []
    for ki, kind in enumerate(KINDS):
        for g in (0, 1):
            m, uv = MODELS[(kind, g)]
            name = f"{camel(kind)}{'MF'[g]}"
            methods.append(java_method(name, m.parts, uv, m.size))
            cases.append(f"            case {ki * 2 + g} -> {name}();")
    ids = ", ".join(f'"{k}"' for k in KINDS)
    methods.append(f"    static final String[] KINDS = {{{ids}}};\n")
    methods.append("    static LayerDefinition of(int kind, int gender) {\n        return switch (kind * 2 + gender) {\n" + "\n".join(cases)
                   + "\n            default -> throw new IllegalArgumentException();\n        };\n    }\n")
    write_java(JAVA / "CapitalMageGeometry.java", "com.mechanical.client.capital", "CapitalMageGeometry", "scripts/gen_capital_mages.py", methods)


def egg(path, base, light, band):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            dx, dy = (x - 7.5) / 6.2, (y - 8.6) / 7.4
            if dx * dx + dy * dy <= 1:
                c = lerp(shade(base, 0.55), shade(base, 1.45), 0.5 - 0.5 * (dx * 0.6 + dy * 0.8))
                if h(x, y, 17) > 0.9:
                    c = light
                if 9 <= y <= 10:
                    c = band
                img.putpixel((x, y), (*c, 255))
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path)


def write_all():
    for kind in KINDS:
        for g in (0, 1):
            for n in range(5):
                for img, suffix in zip(paint_skin(kind, g, n), ("", "_glow")):
                    W.save(img, TEX / f"entity/capital/mage/{kind}_{GENDERS[g]}_{n}{suffix}.png")
    write_geometry()
    for name, base, light, band in (("capital_mage", (84, 56, 104), (170, 150, 200), GOLD),):
        egg(TEX / f"item/{name}_spawn_egg.png", base, light, band)
        W.write(A / f"items/{name}_spawn_egg.json", {"model": {"type": "minecraft:model", "model": f"mechanical:item/{name}_spawn_egg"}})
        W.write(A / f"models/item/{name}_spawn_egg.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"mechanical:item/{name}_spawn_egg"}})


# ------------------------------------------------------------------------------------------------ previews

BG = (34, 18, 22)
SCALE = {"apprentice": 0.86}  # keep in step with CapitalMageClient.scale


def shot(parts, uv, imgs, P, yaw, cell, px, pitch=0.14):
    from model_preview import texels, view
    pos, nrm, col, two = texels(parts, uv, 1, imgs[0], imgs[1], P)
    centre = np.array([0.0, 24 - cell[1] / px * 0.45, -2.0])  # feet near the bottom
    return view(pos, nrm, col, two, yaw, pitch, px, cell, 1, centre)


def render(kind, g, n, yaw=0.55, cell=(220, 330), px=5.6, pitch=0.14, **kw):
    m, uv = MODELS[(kind, g)]
    P, hid = pose(kind, g, **kw)
    byname = {p["name"]: p for p in m.parts}

    def shown(p):
        return p is None or p["name"] not in hid and shown(byname.get(p["parent"]))
    return shot([p for p in m.parts if shown(p)], uv, paint_skin(kind, g, n), P, yaw, cell, px * SCALE.get(kind, 1.0), pitch)


def old_render(guild, yaw, cell, px):
    colour = W.GUILD if guild else W.VARIANTS["grey"]
    sp, gp = W.painter(colour, W.guild_extra() if guild else None)
    imgs, uv = [], None
    for c in (sp, gp):
        m, _ = (W.build_guild if guild else W.build_model)(c)
        uv = uv or pack(m.parts, 128, 128)
        imgs.append(paint(m.parts, uv, (128, 128)))
    cut(m, "orb", "halo") if "halo" not in m.by else drop(m, "halo")
    return shot(m.parts, uv, imgs, None, yaw, cell, px)


def strip(cells, labels, path, rows=1):
    cw, ch = cells[0].size
    cols = len(cells) // rows
    out = Image.new("RGB", (cw * cols, (ch + 16) * rows), BG)
    d = ImageDraw.Draw(out)
    for i, im in enumerate(cells):
        x, y = (i % cols) * cw, (i // cols) * (ch + 16)
        out.paste(im, (x, y + 16))
        if labels:
            d.text((x + 4, y + 3), labels[i % len(labels)], fill=(235, 225, 210))
    out.save(path)


def previews(d):
    d.mkdir(parents=True, exist_ok=True)
    ids = list(KINDS)
    for name, kw in (("montage_kinds", {}), ("montage_casting", dict(cast=1.0, t=22.0))):
        cells = [render(k, g, (i + 2 * g) % 5, cell=(170, 330), **kw) for g in (0, 1) for i, k in enumerate(ids)]
        strip(cells, ids, d / f"{name}.png", rows=2)
    c = (230, 360)
    cells = [old_render(True, 0.55, c, 6.0), old_render(False, 0.55, c, 6.0)]
    cells += [render(k, g, n, 0.55, c, 6.0) for k, g, n in (("pyromancer", 0, 0), ("cryomancer", 0, 1), ("healer", 1, 2), ("warden", 1, 0), ("diviner", 0, 4))]
    strip(cells, ["OLD Guild Master", "OLD grey Wizard", "pyromancer", "cryomancer", "healer", "warden", "diviner"], d / "side_by_side.png")
    faces = []
    for g in (0, 1):
        for k, n in (("pyromancer", 0), ("pyromancer", 3), ("archivist", 1), ("apprentice", 0), ("healer", 2), ("warden", 4), ("cryomancer", 1)):
            from model_preview import texels, view
            m, uv = MODELS[(k, g)]
            imgs = paint_skin(k, g, n)
            pos, nrm, col, two = texels([p for p in m.parts if p["name"] != "wisp"], uv, 1, imgs[0], imgs[1], None)
            faces.append(view(pos, nrm, col, two, 0.3, 0.08, 11.0, (170, 190), 1, np.array([0.0, -1.0, -4.0])))
    strip(faces, None, d / "closeups.png", rows=2)


def main():
    prepare()
    write_all()
    if "--preview" in sys.argv:
        previews(Path(sys.argv[sys.argv.index("--preview") + 1]))


if __name__ == "__main__":
    main()
