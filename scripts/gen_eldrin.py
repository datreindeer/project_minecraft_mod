"""Eldrin (people/Eldrin.java): a poor, wise old scholar, not a wizard. Bald crown in a fringe of white hair, bushy brows,
round wire spectacles, a long beard, a quill behind his ear; a patched long coat under a frayed shawl, a rope belt, a
satchel of rolled papers; stooped over the book he holds. Writes client/people/EldrinGeometry.java and
textures/entity/eldrin.png; the motion is client/people/EldrinModel.java.
Run: python scripts/gen_eldrin.py   (add --preview <png> for five-side pictures)
"""
import sys
from pathlib import Path

from box_paint import Model, h, java_method, lit, pack, paint, shade, write_java

ROOT = Path(__file__).resolve().parent.parent

COAT, COAT_D, SHAWL = (112, 86, 62), (80, 60, 44), (110, 112, 94)
PATCH_A, PATCH_B = (148, 116, 72), (88, 94, 82)
SKIN, SKIN_D, HAIR, HAIR_D = (216, 170, 136), (178, 130, 102), (226, 224, 216), (180, 178, 172)
LEATHER, TROUSER, BOOT = (104, 66, 38), (76, 66, 56), (62, 44, 30)
PAPER, INK, ROPE, WIRE = (230, 214, 172), (66, 46, 34), (186, 160, 104), (150, 122, 70)
CAP = (92, 70, 88)


def weave(c, q, amt=0.09):
    return shade(c, 1 + (h(q.tx, q.ty, 7) - 0.5) * amt)


def colour(m, q):
    f, i, j, fw, fh = q.face, q.i, q.j, q.fw, q.fh
    front, side = f == "front", f not in ("top", "bottom")

    def done(c, amt=0.09):
        return lit(weave(c, q, amt), q, top=-6.0)

    if m == "torso":
        if front and i in (fw // 2 - 1, fw // 2):
            return done((206, 192, 160) if j < 4 else (COAT_D if i == fw // 2 else (196, 160, 90) if j % 3 == 1 else COAT_D))
        if front and 1 <= i <= 2 and 6 <= j <= 8:                     # a patch, stitched round
            return done(PATCH_A if (i, j) != (1, 6) else INK)
        if front and i + 1 == j - 2:                                  # the satchel's strap across him
            return done(LEATHER)
        return done(COAT if (i + 1) % 4 else COAT_D)
    if m in ("skirt", "sleeve"):
        if m == "skirt" and front and i in (fw // 2 - 1, fw // 2):
            return done(COAT_D)
        if m == "skirt" and side and j == fh - 1 and h(q.tx, 3, 11) < 0.35:
            return None                                              # a ragged hem
        if m == "skirt" and front and 1 <= i <= 3 and 2 <= j <= 4:
            return done(PATCH_B if (i + j) % 4 else INK)
        if m == "skirt" and f == "back" and 4 <= i <= 6 and 1 <= j <= 3:
            return done(PATCH_A)
        if m == "sleeve" and f in ("back", "right") and 1 <= j <= 2 and 1 <= i <= 2:
            return done(PATCH_A)                                     # elbow patches
        return done(COAT if (i + 2) % 3 else COAT_D)
    if m == "cuff":
        return done(COAT_D if j else PATCH_B)
    if m == "shawl":
        if side and j == fh - 1:
            return done(SHAWL, 0.3) if i % 2 else None                # fringe
        if front and i in (fw // 2 - 1, fw // 2) and j > 0:
            return done(shade(SHAWL, 0.6))
        return done(shade(SHAWL, 1.15) if (i + j) % 3 == 0 else SHAWL)
    if m == "belt":
        return done(ROPE if (i + j) % 2 else shade(ROPE, 0.75))
    if m == "tassel":
        return done(ROPE if j % 3 else shade(ROPE, 0.7))
    if m == "key":
        return done((176, 140, 62))
    if m == "leg":
        return done(TROUSER if not (front and 3 <= j <= 4 and i < 2) else PATCH_B)
    if m == "boot":
        return done(BOOT if j or f == "top" else shade(BOOT, 1.35))
    if m == "satchel":
        if side and j == 2:
            return done(shade(LEATHER, 0.65))                         # the flap's edge
        if f == "left" and j == 3 and i == fw // 2:
            return done((196, 160, 90))                              # buckle
        return done(shade(LEATHER, 1.2) if j < 2 else LEATHER)
    if m == "scroll":
        if f == "top":
            return done(shade(PAPER, 0.7 if (i + j) % 2 else 1.0))
        return done((140, 44, 36) if j == 2 else PAPER)
    if m == "hand":
        if f == "bottom" or (front and j == fh - 1 and i == 0):
            return done((70, 60, 90))                                # ink on the fingers
        return done(SKIN)
    if m == "face":
        if f == "front":
            if j <= 2:
                return done(SKIN_D if j == 1 and 2 <= i <= 5 else SKIN)     # a wrinkled brow
            if j == 3:
                return {1: (240, 236, 228), 2: (70, 96, 118), 5: (70, 96, 118), 6: (240, 236, 228)}.get(i) or done(SKIN)
            if j == 4:
                return done(SKIN_D if i in (1, 2, 5, 6) else SKIN)
            if j == 5:
                return done((206, 140, 116) if i in (1, 6) else SKIN)
            return done(HAIR_D)
        if f == "top":
            return done(shade(SKIN, 1.08) if 1 <= i <= 4 and 2 <= j <= 4 else SKIN, 0.04)    # the bald crown's shine
        if f == "bottom":
            return done(SKIN_D)
        ring = j >= (2 if f == "back" else 3)
        if f != "back" and (i == (0 if f == "left" else fw - 1)):
            ring = j >= 6
        return done((HAIR if h(q.tx, q.ty, 3) < 0.6 else HAIR_D) if ring else SKIN)
    if m == "ear":
        return done(SKIN_D if f in ("right", "left") and i == 1 and j == 1 else SKIN)
    if m == "nose":
        return done((210, 144, 118) if j == fh - 1 else SKIN)
    if m in ("brow", "hair", "beard1", "beard2", "beard3"):
        if m != "brow" and side and j == fh - 1 and h(q.tx, 5, 13) < 0.4:
            return None
        if m == "beard1" and front and j == 1 and 2 <= i <= fw - 3:
            return done(HAIR_D)                                      # under the moustache
        return done(HAIR if (i + (j // 3)) % 3 else HAIR_D, 0.14)
    if m == "cap":
        if side and j == fh - 1:
            return done(shade(CAP, 0.7))
        if f == "top" and 5 <= i <= 6 and 4 <= j <= 5:
            return done(PATCH_B)
        return done(CAP, 0.16)
    if m == "specs":                                                 # half-moon reading glasses low on the nose
        if f not in ("front", "back"):
            return None
        k = i if f == "front" else fw - 1 - i
        rim = j == 1 and k in (1, 2, 6, 7) or j == 0 and k in (0, 3, 4, 5, 8)
        return WIRE if rim else None
    if m == "quill":
        return done((236, 236, 240) if j < fh - 2 else (60, 50, 44), 0.2)
    if m == "cover":
        if front or f == "back":
            if i in (0, fw - 1) and j in (0, fh - 1):
                return done((196, 160, 90))                          # brass corners
            return done((104, 40, 34))
        return done(PAPER if (i + j) % 2 else shade(PAPER, 0.85))
    if m == "page":
        if f == "back":
            return done(INK if j % 2 and 0 < i < fw - 1 and h(q.tx, q.ty, 17) < 0.75 else PAPER, 0.05)
        return done(PAPER, 0.05)
    raise KeyError(m)


def build():
    m = Model("eldrin", (64, 128), 1, colour)
    for name, x in (("right_leg", -2), ("left_leg", 2)):
        m.part(name, None, (x, 12, 0))
        m.limb(name, -1 if x < 0 else 1, (-1.5, 0, -1.5, 3, 12, 3), (-2, 10, -3, 4, 2, 5), mat=["leg", "boot"])
    # the body hinges at the hips and stoops forward
    m.part("body", None, (0, 12, 0), (0.14, 0, 0))
    m.box("body", "torso", -4, -11, -2, 8, 11, 4)
    m.box("body", "belt", -4.5, -2, -2.5, 9, 1, 5)
    m.box("body", "tassel", -3, -1, -3, 1, 5, 1)
    m.box("body", "key", -2, 1, -3, 1, 2, 1)
    m.box("body", "shawl", -5, -11.5, -3, 10, 4, 6)
    m.box("body", "satchel", 4, -3, -2, 3, 6, 5)
    m.part("scroll1", "body", (5.5, -3, 0), (0.25, 0, 0.2))
    m.box("scroll1", "scroll", -1, -4, -1, 2, 4, 2, key="scroll")
    m.part("scroll2", "body", (5.5, -3, 2), (-0.3, 0, 0.35))
    m.box("scroll2", "scroll", -1, -3, -1, 2, 4, 2, key="scroll")
    m.part("skirt", "body", (0, 0, 0), (-0.14, 0, 0))
    m.box("skirt", "skirt", -4.5, -1, -2.5, 9, 8, 5)

    m.part("head", "body", (0, -11, -0.5), (-0.08, 0, 0))
    m.box("head", "face", -4, -8, -4, 8, 8, 8)
    m.box("head", "nose", -1, -4, -6, 2, 3, 2)
    m.box("head", "brow", -3.5, -6, -4.6, 3, 1, 1, key="brow")
    m.box("head", "brow", 0.5, -6, -4.6, 3, 1, 1, mirror=True, key="brow")
    m.box("head", "specs", -4.5, -4.5, -4.8, 9, 2, 0)
    m.box("head", "cap", -4.5, -9, -3.5, 9, 2, 8)
    m.box("head", "ear", -5, -5, -1, 1, 3, 2, key="ear")
    m.box("head", "ear", 4, -5, -1, 1, 3, 2, mirror=True, key="ear")
    m.box("head", "hair", -4.5, -4, 1, 1, 7, 4, key="sidehair")
    m.box("head", "hair", 3.5, -4, 1, 1, 7, 4, mirror=True, key="sidehair")
    m.box("head", "hair", -4, -4, 4, 8, 8, 1)
    m.part("quill", "head", (-5, -4, 0), (-0.7, 0, -0.15))
    m.box("quill", "quill", -0.5, -6, -0.5, 1, 8, 1)
    m.part("beard", "head", (0, -2, -4), (-0.1, 0, 0))
    m.box("beard", "beard1", -3.5, 0, -1, 7, 5, 2)
    m.part("beard2", "beard", (0, 5, 0))
    m.box("beard2", "beard2", -2.5, 0, -1, 5, 5, 2)
    m.part("beard3", "beard2", (0, 5, 0))
    m.box("beard3", "beard3", -1.5, 0, -0.5, 3, 3, 1)

    for side, arm, fore in ((-1, "right_arm", "right_forearm"), (1, "left_arm", "left_forearm")):
        m.part(arm, "body", (5 * side, -9, 0), (-0.35, 0, -0.04 * side))
        m.limb(arm, side, (-2.5, -1.5, -2, 3, 7, 4), mat=["sleeve"])
        m.part(fore, arm, (-1 * side, 5, 0), (-1.05, 0, 0.32 * side))
        m.limb(fore, side, (-1.5, 0, -1.5, 3, 5, 3), (-2, 2, -2, 4, 3, 4), (-1.5, 5, -1.5, 3, 2, 3), mat=["sleeve", "cuff", "hand"])
    # the open book, held up between the hands and tipped to his eyes: written pages toward him
    m.part("book", "body", (0, -3, -8), (0.6, 0, 0))
    for side in (-1, 1):
        half = f"book_{'r' if side < 0 else 'l'}"
        m.part(half, "book", (0, 0, 0), (0, 0.25 * side, 0))
        x = -4 if side < 0 else 0
        m.box(half, "cover", x, -3, -1, 4, 6, 1, key="cover", mirror=side > 0)
        m.box(half, "page", -3.5 if side < 0 else 0.5, -2.5, 0, 3, 5, 1, key="page")
    return m


def main():
    m = build()
    uv = pack(m.parts, *m.size)
    write_java(ROOT / "src/main/java/com/mechanical/client/people/EldrinGeometry.java", "com.mechanical.client.people", "EldrinGeometry",
               "scripts/gen_eldrin.py", [java_method("eldrin", m.parts, uv, m.size)])
    img = paint(m.parts, uv, m.size)
    img.save(ROOT / "src/main/resources/assets/mechanical/textures/entity/eldrin.png")
    if "--preview" in sys.argv:
        from PIL import Image
        from model_preview import preview
        preview(m, uv, m.size, img, Image.new("RGBA", img.size), Path(sys.argv[sys.argv.index("--preview") + 1]), title="Eldrin")


main()
