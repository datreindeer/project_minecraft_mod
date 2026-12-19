"""The Stonehewn (ritual/boss/Stonehewn, Mountain ritual boss, docs/ritual-circles-plan.md) and its brood: boxes
(client/ritual/boss/StonehewnGeometry.java), skins with their glow sheets, the spawn egg, lang.

A colossal living statue: dark basalt body split by molten-orange cracks, light grey granite plates on the shoulders,
head and fists, moss on the tops, carved runes glowing on the chest plate, a stern carved face with a V-brow, glowing
eyes and a cracked jaw. Parts the renderer shows per ritual level: rubble (I, buried to the waist), the armour (chest
plate, pauldrons: until phase 2), wings (IV-V); the core behind the chest plate shows once the plate is gone.
Also: the Stone Imp / Gargoyle (one model, wings for the gargoyle), the Heartstone Pillar and the boulder.

Run: python scripts/gen_stonehewn.py [--preview out.png]
"""
import glob
import io
import json
import math
import random
import sys
import zipfile
from pathlib import Path

from PIL import Image

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
from box_paint import Model, h, java_method, pack, paint, shade, write_java  # noqa: E402

ROOT = HERE.parent
A = ROOT / "src/main/resources/assets/mechanical"
M = "mechanical:"

GLOW, HOT, CORE = (255, 122, 18), (255, 195, 90), (255, 240, 192)
BASALT, DARK = (78, 79, 86), (52, 51, 55)
GRANITE, RIM, GRANITE_DARK = (168, 162, 150), (222, 212, 196), (120, 114, 106)
MOSS, LICHEN = (78, 106, 42), (163, 173, 92)
SLATE, BONE = (88, 90, 97), (214, 206, 190)
RUBBLE = (84, 78, 72)

# ---------------------------------------------------------------- crack walks, cached per box face
_cracks = {}


def crack_set(q, count, salt):
    """Texels on this face that a few wandering cracks pass through (2 = the hot core of a crack, 1 = its edge)."""
    key = (q.key, q.face, salt)
    if key in _cracks:
        return _cracks[key]
    r = random.Random(f"{q.key}{q.face}{salt}")
    out = {}
    n = round(count * q.fw * q.fh / 80)
    for _ in range(n):
        i, j = r.randrange(q.fw), 0 if r.random() < 0.6 else r.randrange(q.fh)
        steps = r.randrange(q.fh // 2 + 2, q.fh + 5)
        for _ in range(steps):
            out[(i, j)] = 2
            if r.random() < 0.35:  # a scorched lip here and there, not a thick band
                out.setdefault((i + r.choice((-1, 1)), j), 1)
            j += 1
            i += r.choice((-1, 0, 0, 1))
            if r.random() < 0.08:  # a branch kicks off sideways for a few texels
                bi, bj = i, j
                d = r.choice((-1, 1))
                for _ in range(r.randrange(2, 5)):
                    bi += d
                    bj += r.choice((0, 1))
                    out[(bi, bj)] = 2
            if not (0 <= i < q.fw and 0 <= j < q.fh):
                break
    _cracks[key] = out
    return out


def grain(q, base, spread=0.12, salt=7):
    return shade(base, 1 - spread / 2 + spread * h(q.tx, q.ty, salt))


def basalt(q, density=1.0, base=BASALT):
    """Dark basalt with blocky shading and molten cracks: (rgb, shines)."""
    c = crack_set(q, density, 1).get((q.i, q.j))
    if c == 2:
        return (HOT if h(q.tx, q.ty, 5) > 0.7 else GLOW), True
    if c == 1:
        return (74, 46, 36), False  # the scorched lip of the crack
    col = grain(q, base, 0.16)
    # big chiselled blocks: a darker seam every few texels
    if (q.j % 6 == 5 and h(q.i // 5, q.j // 6, 3) > 0.35) or (q.i % 7 == 6 and h(q.i // 7, q.j // 6, 4) > 0.55):
        col = shade(col, 0.72)
    return col, False


def granite(q, moss=0.0, base=GRANITE):
    """Light granite plate: speckles, a bright chiselled rim, dark hairline cracks, moss on the tops."""
    g = h(q.tx, q.ty, 11)
    col = grain(q, base, 0.1)
    if g > 0.93:
        col = shade(col, 0.72)
    elif g < 0.06:
        col = shade(col, 1.12)
    edge_top, edge_bottom = q.j == 0, q.j == q.fh - 1
    edge_side = q.i in (0, q.fw - 1)
    if q.face == "top" or edge_top:
        col = tuple(min(255, round(a * 0.5 + b * 0.5)) for a, b in zip(col, RIM))
    elif edge_bottom:
        col = shade(col, 0.74)
    elif edge_side:
        col = shade(col, 0.9)
    if crack_set(q, 0.35, 9).get((q.i, q.j)) == 2 and not edge_top:
        col = shade(col, 0.55)
    if moss:
        m = h(q.tx // 2, q.ty // 2, 17)
        if q.face == "top" and m < moss:
            col = grain(q, LICHEN if h(q.tx, q.ty, 19) > 0.7 else MOSS, 0.2)
        elif q.face not in ("top", "bottom") and q.j < (2 if m < moss * 0.8 else 1) and m < moss:
            col = grain(q, MOSS, 0.2)
    return col, False


GLYPHS = {"M": ["X.X", "XXX", "XXX", "X.X", "X.X"], "A": ["XX.", "X.X", "XX.", "X.X", "X.."],
          "R": ["XX.", "X.X", "XX.", "X.X", "X.X"], "V": ["X.X", "X.X", "X.X", ".X.", ".X."],
          "T": ["XXX", ".X.", ".X.", ".X.", ".X."]}


def glyph_at(word, i, j, fw, top):
    """True where the carved word lies on a face fw wide, rows top..top+4."""
    width = len(word) * 4 - 1
    x0 = (fw - width) // 2
    if not (top <= j < top + 5) or not (x0 <= i < x0 + width):
        return False
    k, col = divmod(i - x0, 4)
    return col < 3 and GLYPHS[word[k]][j - top][col] == "X"


def own(m, q):
    """(rgb or None, shines) for every material."""
    g = h(q.tx, q.ty, 23)
    if m == "basalt":
        return basalt(q)
    if m == "basalt_dim":
        return basalt(q, 0.45, DARK)
    if m == "granite":
        return granite(q)
    if m == "granite_moss":
        return granite(q, 0.5)
    if m == "spike":
        return granite(q, 0.15, (150, 145, 135))
    if m == "plate":  # the chest plate: runes carved in its face, lit from inside
        if q.face == "front":
            if glyph_at("MAR", q.i, q.j, q.fw, 2):
                return (HOT if q.j == 2 else GLOW), True
            if glyph_at("MAR", q.i - 1, q.j - 1, q.fw, 2):  # the carved groove's shadow
                return shade(GRANITE, 0.55), False
        return granite(q, 0.25) if q.face == "top" else (grain(q, (160, 154, 143), 0.08), False)
    if m == "face":  # the head: a stern carved face (deep dark sockets, a molten slit in each), moss on the crown
        if q.face == "front":
            eye_l = 1 <= q.i <= 4
            eye_r = q.fw - 5 <= q.i <= q.fw - 2
            if (eye_l or eye_r) and 3 <= q.j <= 6:
                slit = q.j == 4 and (2 <= q.i <= 3 or q.fw - 4 <= q.i <= q.fw - 3)
                ember = q.j == 5 and (q.i in (2, q.fw - 3))
                if slit:
                    return (CORE if q.i in (3, q.fw - 4) else HOT), True
                if ember:
                    return GLOW, True
                return ((22, 18, 18) if 4 <= q.j <= 5 else (44, 40, 40)), False  # deep sockets, darkest round the glow
            if q.i == 2 and 6 < q.j < q.fh and g > 0.2:  # a burning crack runs down from the left eye
                return GLOW, True
            if q.i in (q.fw - 2,) and 7 < q.j < q.fh and g > 0.5:  # a dark split on the right cheek
                return (52, 48, 46), False
            # the cheeks under the sockets lie in shadow: the face reads carved, not flat
            if 6 <= q.j and (q.i < 2 or q.i > q.fw - 3):
                return shade(granite(q)[0], 0.78), False
            return shade(granite(q, 0.0, (150, 144, 134))[0], 1.0), False
        return granite(q, 0.55 if q.face == "top" else 0.2)
    if m == "band":  # the chest plate's heavy lip: plain dark stone
        return grain(q, GRANITE_DARK, 0.1), False
    if m == "brow":
        return granite(q, 0.0, (138, 132, 122))
    if m == "jaw":  # cracked jaw: a grim straight seam of a mouth with heat behind it, a split down the chin
        if q.face == "top":  # in the shadow of the head
            return grain(q, (40, 36, 34), 0.2), False
        if q.face == "front":
            if q.j == 0:
                ember = q.i in (q.fw // 2 - 1, q.fw // 2, 3, q.fw - 4)
                return ((210, 90, 20) if ember else (24, 18, 18)), ember
            if q.i == q.fw // 2 - 1 + (q.j % 2) and q.j > 0:
                return GLOW, True
            if q.j == q.fh - 1:
                return shade(GRANITE_DARK, 0.9), False
        return granite(q, 0.0, (134, 128, 119))
    if m == "core":  # the Heartstone: white-hot in the middle
        dx, dy = (q.i - (q.fw - 1) / 2) / max(1, q.fw / 2), (q.j - (q.fh - 1) / 2) / max(1, q.fh / 2)
        r = math.hypot(dx, dy)
        return (CORE if r < 0.45 else HOT if r < 0.85 else GLOW), True
    if m == "core_rim":  # the jagged black lip round the core
        return grain(q, (34, 30, 30), 0.2), q.face == "front" and g > 0.8
    if m == "bone":  # the wings' spars
        return grain(q, BONE, 0.1) if q.j else grain(q, (238, 232, 218), 0.06), False
    if m == "membrane":  # stone bat-wing: slate with dark veins, a scalloped trailing edge
        if q.face in ("front", "back"):
            bays = 3
            t = (q.i + 0.5) / q.fw * bays
            cut = round(q.fh * 0.28 * abs(math.sin(math.pi * t)))
            if q.j >= q.fh - cut:
                return None, False
            vein = abs(((q.i + q.j * 0.45) % (q.fw / bays)) - 1) < 0.6
            col = grain(q, SLATE, 0.14)
            if vein:
                col = shade(col, 0.66)
            if crack_set(q, 0.25, 31).get((q.i, q.j)) == 2:
                return GLOW, True
            return col, False
        return grain(q, SLATE, 0.1), False
    if m == "rubble":  # the mound it is buried in: broken stone, gravel, moss
        col = grain(q, RUBBLE, 0.3)
        b = h(q.tx // 3, q.ty // 3, 41)
        if b > 0.72:
            col = grain(q, (128, 122, 113), 0.2)
        if q.face == "top" and h(q.tx // 2, q.ty // 2, 43) < 0.22:
            col = grain(q, MOSS, 0.25)
        if crack_set(q, 0.3, 45).get((q.i, q.j)) == 2:
            return GLOW, True
        return col, False
    if m == "pillar":  # Heartstone pillar block: granite, a glowing rune in each face, a crack
        if q.face not in ("top", "bottom") and glyph_at("V", q.i, q.j, q.fw, q.fh // 2 - 2):
            return (HOT if q.j == q.fh // 2 - 2 else GLOW), True
        if q.face not in ("top", "bottom") and crack_set(q, 0.25, 51).get((q.i, q.j)) == 2:
            return GLOW, True
        return granite(q, 0.1)
    if m == "pillar_cap":
        return granite(q, 0.6)
    if m == "imp":  # Stone Imp: weathered grey, darker below
        col = grain(q, (122, 119, 115), 0.18)
        if q.face == "bottom" or q.j == q.fh - 1:
            col = shade(col, 0.7)
        if crack_set(q, 0.9, 61).get((q.i, q.j)) == 2:
            return GLOW, True
        return col, False
    if m == "imp_face":
        if q.face == "front":
            if q.j == 2 and q.i in (1, q.fw - 2):
                return HOT, True
            if q.j == 3 and 1 < q.i < q.fw - 2:
                return (36, 30, 30), False
        return own("imp", q)
    if m == "imp_wing":
        if q.face in ("front", "back"):
            t = (q.i + 0.5) / q.fw * 2
            if q.j >= q.fh - round(q.fh * 0.35 * abs(math.sin(math.pi * t))):
                return None, False
        return grain(q, (96, 96, 102), 0.15), False
    if m == "rock":
        return granite(q, 0.3, (140, 134, 124)) if h(q.tx // 3, q.ty // 3, 71) > 0.25 else basalt(q, 0.8)
    raise ValueError(m)


def mirrored(sx, x, w):
    return x if sx > 0 else -x - w


# ---------------------------------------------------------------- the boxes (pixels, y down, ground at y = 24, -z front)

def stonehewn(m):
    """About 2.2 blocks at scale 1 (the ritual level sets its scale): short thick basalt legs, a huge torso, granite
    fists hanging to the knees."""
    m.part("body", None, (0, 13, 0))
    m.box("body", "basalt_dim", -8, -3, -4.5, 16, 5, 9)
    m.box("body", "basalt", -9.5, -15, -5.5, 19, 12, 11)
    m.box("body", "basalt", -10.5, -19, -6, 21, 5, 12)
    m.part("core", "body", (0, -12, -5.5))
    m.box("core", "core", -2.5, -2.5, -1, 5, 5, 1)
    for x, y, w, hh in ((-3.5, -3.5, 7, 1), (-3.5, 2.5, 7, 1), (-3.5, -2.5, 1, 5), (2.5, -2.5, 1, 5)):
        m.box("core", "core_rim", x, y, -1.3, w, hh, 1)
    m.part("chest_plate", "body", (0, -10, -6))
    m.box("chest_plate", "plate", -7, -6, -1, 14, 10, 1)
    m.box("chest_plate", "band", -8, -7, -1.5, 16, 1, 2)
    # head: a granite block, a heavy V-brow, a nose, a jaw that opens
    m.part("head", "body", (0, -18, -1))
    m.box("head", "face", -6, -10, -5.5, 12, 10, 11)
    m.box("head", "brow", -1, -7, -6.5, 2, 3, 1)
    for side, sx in (("left", 1), ("right", -1)):
        m.part(f"{side}_brow", "head", (3.0 * sx, -7.6, -5.7), (0, 0, 0.36 * sx))
        m.limb(f"{side}_brow", sx, (-3.5, -1, -1.6, 7, 2, 3), mat="brow")
    m.part("jaw", "head", (0, 0, -1))
    m.box("jaw", "jaw", -5.5, 0, -5, 11, 3, 10)
    # arms: pauldron (armour, moss and spikes), basalt upper arm, forearm, a granite fist like a boulder
    for side, sx in (("left", 1), ("right", -1)):
        arm = f"{side}_arm"
        m.part(arm, "body", (13 * sx, -16, 0), (0, 0, -0.08 * sx))
        m.limb(arm, sx, (-3.5, 0, -3.5, 7, 9, 7), mat="basalt")
        m.part(f"{side}_pauldron", arm, (0, 0, 0))
        m.limb(f"{side}_pauldron", sx, (-5.5, -4, -6, 11, 7, 12), (-3.5, -8, -2.5, 3, 4, 3), (-2.5, -10, -1.5, 1, 2, 1),
               (0.5, -7, -0.5, 3, 3, 3), (1.5, -9, 0.5, 1, 2, 1), mat=["granite_moss", "spike", "spike", "spike", "spike"])
        m.part(f"{side}_fore", arm, (0, 9, 0))
        m.limb(f"{side}_fore", sx, (-3, 0, -3, 6, 5, 6), (-5, 4, -5, 10, 9, 10), mat=["basalt", "granite_moss"])
    # legs
    for side, sx in (("left", 1), ("right", -1)):
        m.part(f"{side}_leg", None, (5 * sx, 15, 0))
        m.limb(f"{side}_leg", sx, (-4, 0, -4, 8, 7, 8), (-4.5, 6, -5, 9, 3, 10), mat=["basalt", "granite"])
    # gargoyle wings (IV-V): bone spars with stone membranes, folded up and out behind the shoulders
    for side, sx in (("left", 1), ("right", -1)):
        w = f"{side}_wing"
        m.part(w, "body", (5 * sx, -17, 5.5), (0, -0.35 * sx, -0.75 * sx))
        m.limb(w, sx, (-16, -1, -1, 16, 2, 2), (-16, 1, 0, 16, 14, 0), mat=["bone", "membrane"])
        m.part(f"{side}_wing_tip", w, (16 * sx, 0, 0), (0, 0, -0.45 * sx))
        m.limb(f"{side}_wing_tip", sx, (-14, -1, -1, 14, 2, 2), (-14, 1, 0, 14, 12, 0), (-15, -3, -1, 2, 3, 2), mat=["bone", "membrane", "bone"])
    # the rubble it is buried in at Level I (shown by the renderer only then)
    m.part("rubble", None, (0, 24, 0))
    m.box("rubble", "rubble", -15, -6, -12, 30, 6, 24)
    m.box("rubble", "rubble", -11, -9, -9, 22, 3, 18)
    for k in range(9):
        a = k / 9 * math.tau + 0.3
        r = 15 + (k % 3) * 2
        s = 4 + (k * 5) % 4
        m.box("rubble", "granite_moss" if k % 2 else "rubble", round(math.cos(a) * r - s / 2), -s - (k % 2) * 2,
              round(math.sin(a) * r - s / 2), s, s + (k % 2) * 2, s)


def pillar(m):
    """A Heartstone pillar: five rough granite drums with runes, a mossy cap; about 5.4 blocks."""
    m.part("pillar", None, (0, 24, 0))
    r = random.Random(7)
    for k in range(5):
        dx, dz = r.choice((-0.5, 0, 0.5)), r.choice((-0.5, 0, 0.5))
        m.box("pillar", "pillar", -7 + dx, -16 * (k + 1), -7 + dz, 14, 16, 14, key="pillar.drum")
    m.box("pillar", "pillar_cap", -8, -86, -8, 16, 6, 16)
    m.box("pillar", "granite_moss", -9, -4, -9, 18, 4, 18)


def imp(m):
    """The Stone Imp (0.6 blocks): a squat stone thing with horns and glowing eyes; the Gargoyle is one with wings."""
    m.part("body", None, (0, 19, 0), (0.2, 0, 0))
    m.box("body", "imp", -3.5, -3, -3.5, 7, 6, 7)
    m.part("head", "body", (0, -2, -3))
    m.box("head", "imp_face", -3, -4, -4, 6, 5, 5)
    for sx in (1, -1):
        m.box("head", "imp", mirrored(sx, 2, 1), -6, -2, 1, 2, 1)
    for side, sx in (("left", 1), ("right", -1)):
        m.part(f"{side}_wing", "body", (2.5 * sx, -2.5, 2.5), (0, -0.5 * sx, -0.5 * sx))
        m.limb(f"{side}_wing", sx, (0, 0, 0, 9, 7, 0), mat="imp_wing")
    for name, x, z in (("left_front", 2, -2), ("right_front", -2, -2), ("left_hind", 2, 2), ("right_hind", -2, 2)):
        m.part(f"{name}_leg", None, (x, 21, z))
        m.box(f"{name}_leg", "imp", -1.5, 0, -1.5, 3, 3, 3, key="imp.leg")


def boulder(m):
    m.part("rock", None, (0, 0, 0))
    m.box("rock", "rock", -6, -6, -6, 12, 12, 12)
    m.box("rock", "rock", -4, -8, -3, 8, 2, 7)
    m.box("rock", "rock", -8, -3, -4, 2, 7, 8)
    m.box("rock", "rock", 2, 6, -3, 3, 2, 5)


MODELS = [("stonehewn", stonehewn, (256, 256)), ("stonehewn_pillar", pillar, (128, 64)),
          ("stonehewn_imp", imp, (64, 32)), ("stonehewn_boulder", boulder, (64, 64))]


def egg():
    jar = zipfile.ZipFile(sorted(glob.glob(str(ROOT / "build/moddev/artifacts/minecraft-patched-*-merged.jar")))[-1])
    van = Image.open(io.BytesIO(jar.read("assets/minecraft/textures/item/silverfish_spawn_egg.png"))).convert("RGBA")
    out = van.copy()
    for y in range(van.height):
        for x in range(van.width):
            r, g, b, a = van.getpixel((x, y))
            if a:
                t = (r + g + b) / 765
                spot = (x * 7 + y * 5) % 11 == 0 and 0.3 < t < 0.85
                out.putpixel((x, y), (*(GLOW if spot else shade(GRANITE if t > 0.55 else BASALT, 0.6 + t * 0.7)), a))
    return out


LANG = {
    "entity.mechanical.stonehewn": "The Stonehewn",
    "entity.mechanical.stonehewn_imp": "Stone Imp",
    "entity.mechanical.stonehewn_pillar": "Heartstone Pillar",
    "entity.mechanical.stonehewn_boulder": "Boulder",
    "item.mechanical.stonehewn_spawn_egg": "The Stonehewn Spawn Egg",
    "item.mechanical.stonehewn_imp_spawn_egg": "Stone Imp Spawn Egg",
    "entity.mechanical.stonehewn_gargoyle": "Gargoyle",
    "message.mechanical.stonehewn.shed": "The Stonehewn sheds its stone armour",
    "message.mechanical.stonehewn.heartstone": "Its Heartstone hardens. Topple the pillars onto it",
    "message.mechanical.stonehewn.heartstone_solo": "Its Heartstone hardens. Topple the pillar onto it",
    "message.mechanical.stonehewn.exposed": "The Heartstone cracks open: strike it now",
    "message.mechanical.stonehewn.one_pillar": "One pillar is not enough: bring down the other, quickly",
}


def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def data():
    for n in ("stonehewn_spawn_egg", "stonehewn_imp_spawn_egg"):
        write(A / f"models/item/{n}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"mechanical:item/{n}"}})
        write(A / f"items/{n}.json", {"model": {"type": "minecraft:model", "model": f"mechanical:item/{n}"}})
    egg().save(A / "textures/item/stonehewn_spawn_egg.png")
    small = egg()
    small = small.point(lambda v: v)  # the imp's egg: the same stone, a little lighter
    small = Image.blend(small, Image.new("RGBA", small.size, (200, 196, 188, 0)), 0.2)
    small.putalpha(egg().getchannel("A"))
    small.save(A / "textures/item/stonehewn_imp_spawn_egg.png")
    path = A / "lang/en_us.json"
    text = path.read_text(encoding="utf-8")
    lang = json.loads(text)
    add = {k: v for k, v in LANG.items() if lang.get(k) != v}
    if add:  # appended as text: the file's own escapes stay as they are
        body = text.rstrip().removesuffix("}").rstrip()
        path.write_text(body + "".join(f",\n  {json.dumps(k)}: {json.dumps(v)}" for k, v in add.items()) + "\n}\n", encoding="utf-8")


def build(preview=None):
    tex = A / "textures/entity/ritual"
    tex.mkdir(parents=True, exist_ok=True)
    methods, shown = [], []
    for name, shape, size in MODELS:
        uv, imgs = None, {}
        for suffix in ("", "_glow"):
            def colour(mat, q, glow=suffix):
                c, shines = own(mat, q)
                if c is None:
                    return None
                if glow:
                    return tuple(c) if shines else None
                return tuple(c)
            model = Model(name, size, 1, colour)
            shape(model)
            if uv is None:
                uv = pack(model.parts, *size)
                methods.append(java_method(name.replace("stonehewn_", "") if name != "stonehewn" else "stonehewn", model.parts, uv, size))
            imgs[suffix] = paint(model.parts, uv, size)
            imgs[suffix].save(tex / f"{name}{suffix}.png")
        shown.append((name, model.parts, uv, size, imgs))
    write_java(ROOT / "src/main/java/com/mechanical/client/ritual/boss/StonehewnGeometry.java", "com.mechanical.client.ritual.boss",
               "StonehewnGeometry", "scripts/gen_stonehewn.py", methods)
    data()
    if preview:
        from model_preview import preview as pv
        for name, parts, uv, size, imgs in shown:
            skin = imgs[""].copy()
            skin.alpha_composite(imgs["_glow"])
            if name == "stonehewn":
                hide = {"rubble"}
                for lvl, drop in ((1, {"left_wing", "right_wing", "left_wing_tip", "right_wing_tip", "left_leg", "right_leg"}),
                                  (3, {"rubble", "chest_plate", "left_pauldron", "right_pauldron", "left_wing", "right_wing", "left_wing_tip", "right_wing_tip"}),
                                  (5, hide)):
                    keep = [p for p in parts if p["name"] not in drop]
                    pose = {"body": ((0, 11, 0), (0, 0, 0))} if lvl == 1 else None
                    pv(keep, uv, size, skin, imgs["_glow"], preview.replace(".png", f"_{name}_{lvl}.png"), pose=pose, cell=(420, 460), title=f"Stonehewn {lvl}")
            else:
                pv(parts, uv, size, skin, imgs["_glow"], preview.replace(".png", f"_{name}.png"), cell=(300, 360), title=name)


if __name__ == "__main__":
    build(sys.argv[sys.argv.index("--preview") + 1] if "--preview" in sys.argv else None)
    print("stonehewn ok")
