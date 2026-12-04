"""The Capital's guards (capital/CapitalGuard.java): black knights in full dark plate (docs/capital-plan.md). Writes:
- client/capital/CapitalGuardGeometry.java: the boxes. A great helm with a beaked visor, gorget, cuirass with a raised
  breastplate, a fauld of hip lames over the belt, a blue tabard with the Capital Emblem's crowned tower (capital_emblem.py),
  stepped pauldrons, vambraces and cuffed gauntlets, cuisses with knee cops and pointed sabatons. The guard stands at
  his post with a longsword planted point down before him, both hands on its grip (the rest pose here IS that pose; the
  model adds a breath and the head's look), a kite shield slung on his back and a short comb on the helm. The captain
  wears the same plate edged in gold, a blue plume tipped in gold and a mantle in place of the shield: a drape over the shoulders with a
  standing collar, gold clasps and chain, and a great blue cape lined in gold flaring to his ankles, the emblem on its back.
- textures/entity/capital/guard.png, captain.png (one layout, both skins)
- the spawn eggs' textures
Every texel is a picked tone of a small ramp: plates catch the light along their top edge and darken toward the bottom,
lames show as lines, rivets as dots; no noise.
Run: python scripts/gen_capital_guard.py   (add --preview <dir> for pictures from five sides)
"""
import math
import sys
from types import SimpleNamespace
from pathlib import Path

from PIL import Image

from box_paint import Model, h, java_method, lerp, pack, paint, shade, write_java
from critter_paint import mv, rot_matrix

ROOT = Path(__file__).resolve().parent.parent
A = ROOT / "src/main/resources/assets/mechanical"
TEX = A / "textures"

STEEL = [(18, 19, 24), (30, 32, 40), (44, 47, 58), (62, 66, 80), (92, 98, 116), (130, 138, 158)]
# the Capital's colours, the pennant's (draw_capital_blocks.pennant_cloth): deep blue and gold
GOLD = [(110, 74, 20), (150, 104, 28), (196, 146, 44), (232, 190, 74), (250, 224, 128)]
BLUE = [(12, 18, 48), (18, 28, 70), (26, 40, 96), (34, 52, 122), (46, 68, 148), (64, 90, 176)]
PEWTER = [(70, 72, 80), (104, 106, 116), (140, 142, 152), (178, 180, 190)]
CLOTH = [(10, 10, 14), (18, 17, 23), (27, 25, 33), (38, 35, 46)]
CRIMSON = [(60, 8, 14), (98, 16, 24), (140, 26, 34), (176, 44, 48), (206, 80, 74)]
LEATHER = [(34, 22, 16), (52, 34, 24), (74, 50, 34), (96, 68, 46)]
BLADE = [(96, 102, 116), (138, 146, 160), (178, 186, 198), (214, 220, 230), (240, 244, 248)]

from capital_emblem import COLOURS as EMBLEM_COLOURS, EMBLEM  # the Capital Emblem, laid on as it is (16 x 16)

K = 2  # texels per model unit: the cloth wears the emblem at full detail; the plate is painted a unit at a time


def at(ramp, f):
    """Tone f in 0..1 along the ramp."""
    f = max(0.0, min(1.0, f))
    return ramp[min(len(ramp) - 1, int(f * (len(ramp) - 1) + 0.5))]


def light(q):
    """How much light a face catches, 0..1: tops bright, fronts and sides less, undersides dark."""
    return {"top": 0.95, "front": 0.7, "back": 0.6, "left": 0.55, "right": 0.55, "bottom": 0.25}[q.face]


def emblem(pattern, q, cx, cy):
    """True where the pattern (centred on texel cx, cy of this face) is gold."""
    w, hh = len(pattern[0]), len(pattern)
    x, y = q.i - (cx - w // 2), q.j - (cy - hh // 2)
    return 0 <= x < w and 0 <= y < hh and pattern[y][x] == "#"


def coarse(q):
    """The texel seen a model unit at a time (the plate's look does not depend on K)."""
    r = SimpleNamespace(**vars(q))
    r.i, r.j, r.fw, r.fh = q.i // q.k, q.j // q.k, max(1, q.fw // q.k), max(1, q.fh // q.k)
    return r


def stamp(x, y):
    """The emblem's colour at its texel x, y, or None where it is clear (or off it)."""
    if not (0 <= x < 16 and 0 <= y < 16) or EMBLEM[y][x] == ".":
        return None
    return EMBLEM_COLOURS[EMBLEM[y][x]]


def painter(captain):
    trim = GOLD if captain else PEWTER

    def plate(q, lames=0, rivets=True):
        """A steel plate: light along the face's top edge, a dark lower edge, lame lines every `lames` rows."""
        f = light(q)
        top_edge, low_edge = q.j == 0, q.j == q.fh - 1
        side_edge = q.i == 0 or q.i == q.fw - 1
        if q.face in ("top", "bottom"):
            top_edge = low_edge = False
            side_edge = q.i == 0 or q.i == q.fw - 1 or q.j == 0 or q.j == q.fh - 1
        if lames and q.face not in ("top", "bottom") and q.j % lames == lames - 1 and not low_edge:
            return at(STEEL, f * 0.35)
        if lames and lames > 2 and q.face not in ("top", "bottom") and q.j % lames == 0 and q.j > 0:
            return at(STEEL, f * 0.8 + 0.05)
        if top_edge:
            return at(trim, 0.55 + f * 0.4) if captain and q.face == "front" else at(STEEL, f * 0.9 + 0.2)
        if low_edge:
            return at(STEEL, f * 0.3)
        if side_edge:
            return at(STEEL, f * 0.62)
        # a sheen across the middle of the plate
        mid = 1.0 - abs((q.i + 0.5) / q.fw - 0.4) * 1.4
        return at(STEEL, f * (0.55 + 0.25 * max(0.0, mid)))

    def colour(mat, q):
        f = light(q)
        if mat not in ("tabard", "shield", "cape"):
            q = coarse(q)
        if mat == "helm":
            if q.face == "front":
                if q.j == 3 and 1 <= q.i <= q.fw - 2:  # the eye slit
                    return CLOTH[0]
                if q.j == 2 and 1 <= q.i <= q.fw - 2:
                    return at(STEEL, 0.85)  # the brow over it
                if q.j >= 5 and q.i >= q.fw // 2 + 1 and (q.i + q.j) % 2 == 0 and q.j < q.fh - 1:  # breaths
                    return CLOTH[1]
                if q.i == q.fw // 2 and q.j > 3:
                    return at(STEEL, 0.8)  # the ridge down the face
            if q.face == "top" and q.i == q.fw // 2:
                return at(STEEL, 0.9)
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
            return at(trim, 0.4 + f * 0.5) if q.face in ("top", "front") else at(STEEL, f * 0.8)
        if mat == "plume":
            streak = h(q.i, q.j, 7) > 0.6
            if q.key.startswith("plume2") and q.face in ("left", "right", "top") and q.i >= q.fw - 2:
                return at(GOLD, 0.6 + f * 0.3)  # gold tips
            return at(BLUE, f * (0.7 if streak else 0.95) + 0.1)
        if mat == "gorget":
            return plate(q, lames=1)
        if mat == "cuirass":
            if q.face == "front" and q.j in (q.fh - 3,):
                return at(STEEL, f * 0.4)
            return plate(q)
        if mat == "breast":
            if q.face == "front" and q.i == q.fw // 2:
                return at(STEEL, 0.95)  # the keel of the breastplate
            if q.face == "front" and q.j == 0:
                return at(trim, 0.6 + f * 0.3) if captain else at(STEEL, f + 0.1)
            return plate(q)
        if mat == "fauld":
            return plate(q, lames=2)
        if mat == "belt":
            if q.face == "front" and q.fw // 2 - 1 <= q.i <= q.fw // 2:
                return at(GOLD, 0.7 if q.i == q.fw // 2 - 1 else 0.5)  # the buckle
            return at(LEATHER, f * 0.8)
        if mat == "tabard":  # texels: the emblem on its breast, a gold edge and hem
            if q.face not in ("front", "back"):
                return at(BLUE, f * 0.6)
            if q.i in (0, q.fw - 1) or q.j >= q.fh - 2:
                return at(GOLD, 0.45 + (0.2 if captain else 0.0))
            e = stamp(q.i - (q.fw - 16) // 2, q.j - 1)
            if e:
                return e
            fold = 0.5 if (q.i // 2) % 3 == 1 else 0.6
            return at(BLUE, fold * (0.75 + 0.3 * (1 - q.j / q.fh)))
        if mat == "pauldron":
            return plate(q, lames=2)
        if mat == "arm":
            if q.face != "top" and q.j in (4, 5):
                return plate(q) if q.j == 4 else at(STEEL, f * 0.35)  # the elbow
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
        if mat == "shield":  # the emblem itself, its outline the shield's
            if q.face == "back":  # the face shown to the world (the shield hangs facing back)
                x0, y0, w, _ = SHIELD[int(q.key.rsplit(".", 1)[1])]
                e = stamp(1 + q.i + round((3.5 - (x0 + w)) * K), 1 + q.j + round(y0 * K))
                return e or EMBLEM_COLOURS["o"]
            if q.face == "front":
                return at(LEATHER, f * 0.6)  # the inside, against his back
            return at(STEEL, f * 0.45)
        if mat == "cape":  # texels: the emblem large between the shoulders, a gold hem, a dark blue lining
            top = q.key == "cape_top"
            edge = q.i < 2 or q.i >= q.fw - 2
            if q.face == "front":
                return at(GOLD, 0.45) if edge else at(BLUE, 0.12 + 0.12 * (1 - q.j / q.fh))
            if q.face == "back":
                if edge or not top and q.j >= q.fh - 2:
                    return at(GOLD, 0.55)
                if not top and q.fh - 6 <= q.j < q.fh - 4 and 3 < q.i < q.fw - 4:
                    return at(GOLD, 0.4)  # a band above the hem
                if top:
                    e = stamp(q.i - (q.fw - 16) // 2, q.j - 5)
                    if e:
                        return e
                fold = 0.25 if (q.i // 2) % 3 == 1 else 0.55
                depth = (q.j + (0 if top else 24)) / 46
                return at(BLUE, fold * (0.75 + 0.35 * (1 - depth)) + 0.05)
            if q.face == "bottom":
                return at(GOLD, 0.5)
            return at(BLUE, f * 0.5)
        if mat == "collar":
            if q.j == 0 and q.face not in ("top", "bottom") or q.face == "top" and q.j == 0:
                return at(GOLD, 0.6 + f * 0.3)  # the gilt edge
            if q.face == "front":
                return at(GOLD, 0.2)  # the lining, seen behind the head
            return at(BLUE, f * 0.75 + (0.1 if q.i % 2 == 0 else 0))
        if mat == "drape":
            if q.face in ("front", "back", "left", "right") and q.j == q.fh - 1:
                return at(GOLD, 0.55)
            return at(BLUE, f * 0.8 + 0.1)
        if mat == "clasp":
            return at(GOLD, 0.45 + f * 0.5) if q.face != "bottom" else GOLD[0]
        if mat == "chain":
            return at(GOLD, 0.7 if q.i % 2 == 0 else 0.4)
        if mat == "blade":
            if q.face in ("front", "back") and q.i == q.fw // 2:
                return at(BLADE, 0.45)  # the fuller
            return at(BLADE, f + 0.1)
        if mat == "guard":
            return at(trim if captain else STEEL, 0.4 + f * 0.5)
        if mat == "grip":
            return at(LEATHER, 0.3 + (0.4 if q.j % 2 == 0 else 0.1))
        if mat == "pommel":
            return at(GOLD if captain else PEWTER, 0.4 + f * 0.5)
        raise ValueError(mat)

    return colour


# the shield: the emblem's own outline in boxes (x, y, width, height), one emblem texel to a texel, narrowing to the point
SHIELD = [(-3.5, 0, 7, 5), (-3, 5, 6, 1), (-2.5, 6, 5, 0.5), (-1.5, 6.5, 3, 0.5), (-0.5, 7, 1, 0.5)]


def build(colour):
    m = Model("capital_guard", (128, 128), K, colour)
    m.part("body", None, (0, 0, 0))
    m.box("body", "cuirass", -4, 0, -2, 8, 12, 4)
    m.box("body", "breast", -3, 1, -3, 6, 6, 1)
    m.box("body", "gorget", -3, -1, -2.5, 6, 1, 5)
    m.box("body", "belt", -4.5, 9, -2.5, 9, 1, 5)
    m.box("body", "fauld", -4.5, 10, -2.5, 9, 3, 5)
    m.box("body", "tabard", -4.5, 10, -3.1, 9, 10, 0, key="tabard_front")
    m.part("shield", "body", (0, 1.5, 2.7), (0.06, 0, 0))
    for x0, y0, w, hh in SHIELD:
        m.box("shield", "shield", x0, y0, 0, w, hh, 1)
    # the captain's mantle: a drape over the shoulders, a standing collar, clasps with a chain across the chest, and a
    # great cape falling from the shoulders in two lengths, the lower wider and swung out further, to his ankles
    m.part("mantle", "body", (0, 0, 0))
    m.box("mantle", "drape", -6.5, -1.6, -3.2, 13, 2, 7)
    m.box("mantle", "collar", -5.5, -4.6, 4.6, 11, 3, 1)
    m.box("mantle", "collar", -5.5, -4.6, -1.4, 1, 3, 6, key="collar_r")
    m.box("mantle", "collar", 4.5, -4.6, -1.4, 1, 3, 6, key="collar_l")
    m.box("mantle", "clasp", -4.5, -0.4, -3.8, 2, 2, 1)
    m.box("mantle", "clasp", 2.5, -0.4, -3.8, 2, 2, 1)
    m.box("mantle", "chain", -2.5, 0.6, -3.6, 5, 1, 0)
    m.part("cape", "body", (0, -0.8, 3.0), (0.1, 0, 0))
    m.box("cape", "cape", -6, 0, 0, 12, 12, 1, key="cape_top")
    m.part("cape_low", "cape", (0, 12, 0), (0.12, 0, 0))
    m.box("cape_low", "cape", -7, 0, 0, 14, 11, 1)
    m.part("head", None, (0, 0, 0))
    m.box("head", "helm", -4.5, -9, -4.5, 9, 9, 9)
    m.box("head", "beak", -3, -5, -5.5, 6, 4, 1)
    m.part("comb", "head", (0, -9, 0))
    m.box("comb", "comb", -0.5, -2, -4, 1, 2, 8)
    m.part("plume", "head", (0, -9, 1), (-0.55, 0, 0))
    m.box("plume", "plume", -1, -3, -1, 2, 3, 2)
    m.part("plume2", "plume", (0, -2, 1), (1.2, 0, 0))
    m.box("plume2", "plume", -1.5, -1, 0, 3, 2, 7)
    for side, name in ((-1, "right_arm"), (1, "left_arm")):
        m.part(name, None, (5 * side, 2, 0), ARM_REST[name])
        m.limb(name, side, (-3, -2, -2, 4, 12, 4), (-4, -3, -3, 5, 4, 6), (-4, 0, -2.5, 5, 2, 5), (-3.5, 8, -2.5, 5, 3, 5),
               mat=["arm", "pauldron", "pauldron", "cuff"])
    for side, name in ((-1, "right_leg"), (1, "left_leg")):
        m.part(name, None, (1.9 * side, 12, 0))
        m.limb(name, side, (-2, 0, -2, 4, 12, 4), (-2.5, 4, -2.6, 5, 3, 1), (-2.5, 10, -3, 5, 2, 1), mat=["leg", "knee", "foot"])
    m.part("sword", None, SWORD_PIVOT)
    m.box("sword", "pommel", -1, -6, -1, 2, 2, 2)
    m.box("sword", "grip", -0.5, -4, -0.5, 1, 4, 1)
    m.box("sword", "guard", -3.5, 0, -0.5, 7, 1, 1)
    m.box("sword", "blade", -1, 1, -0.5, 2, 12, 1)
    m.box("sword", "blade", -0.5, 13, -0.5, 1, 1, 1)
    return m


# where the hands close on the grip: the sword stands on its point before him, the grip at the hands
SWORD_PIVOT = (0.0, 10.0, -4.5)


def hand(rest, side):
    """The middle of the hand (the cuff's palm) in model space for an arm in rest pose (xr, yr, zr)."""
    R = rot_matrix(*rest)
    p = mv(R, (-1.0 * -side if side > 0 else -1.0, 10.5, 0.0))
    return (5 * side + p[0], 2 + p[1], p[2])


def solve_arm(side):
    """The rest rotation that puts the hand on the grip (a little above the guard, each side of the middle)."""
    target = (1.2 * side, SWORD_PIVOT[1] - 2.0, SWORD_PIVOT[2] - 0.5)
    best = None
    for xi in range(-120, 1):
        for zi in range(-60, 61):
            rest = (xi / 100.0, 0.0, zi / 100.0)
            p = hand(rest, side)
            d = sum((a - b) ** 2 for a, b in zip(p, target))
            if best is None or d < best[0]:
                best = (d, rest)
    return best[1]


ARM_REST = {"right_arm": solve_arm(-1), "left_arm": solve_arm(1)}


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


def main():
    preview_dir = sys.argv[sys.argv.index("--preview") + 1] if "--preview" in sys.argv else None
    uv = None
    for name, captain in (("guard", False), ("captain", True)):
        m = build(painter(captain))
        if uv is None:
            uv = pack(m.parts, *m.size)
            write_java(ROOT / "src/main/java/com/mechanical/client/capital/CapitalGuardGeometry.java", "com.mechanical.client.capital",
                       "CapitalGuardGeometry", "scripts/gen_capital_guard.py", [java_method("guard", m.parts, uv, m.size)])
        img = paint(m.parts, uv, m.size, K)
        out = TEX / f"entity/capital/{name}.png"
        out.parent.mkdir(parents=True, exist_ok=True)
        img.save(out)
        if preview_dir:
            from model_preview import preview
            hide = {"cape", "cape_low", "mantle", "plume", "plume2"} if not captain else {"shield", "comb"}
            pm = build(painter(captain))
            pm.parts = [p for p in pm.parts if p["name"] not in hide]
            preview(pm, uv, m.size, img, None, Path(preview_dir) / f"capital_{name}.png", k=K, title=f"Capital {name}")
    egg(STEEL[2], BLUE[4], TEX / "item/capital_guard_spawn_egg.png")
    egg(BLUE[3], GOLD[3], TEX / "item/capital_guard_captain_spawn_egg.png")
    print("arms", ARM_REST)


if __name__ == "__main__":
    main()
