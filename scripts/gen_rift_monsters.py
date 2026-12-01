"""The Rift's creatures, its quest things and its reliquaries' loot (rift/RiftMonster, rift/RiftQuests):
models and skins (client/people/RiftMonsterGeometry.java), the three quest items, loot tables, lang.
Loot follows the proposal in docs/rift-items.md. Run after gen_rift_blocks.py and gen_rift_items.py.
Run: python scripts/gen_rift_monsters.py
"""
import json
import math
import random
from pathlib import Path

from PIL import Image

from box_paint import Model, h, java_method, lit, pack, paint, shade, write_java

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
A, D = RES / "assets/mechanical", RES / "data/mechanical"
S = "mechanical:"
SIZE = (128, 128)
EMBER, HOT, BLOOD = (214, 62, 10), (255, 176, 64), (150, 8, 8)


def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


# ---------------------------------------------------------------- what the skins are made of: (rgb or None, shines)

def grain(q, base, spread=0.3, salt=7):
    return shade(base, 1 - spread / 2 + spread * h(q.tx, q.ty, salt))


def cracks(q, base, density, colour=EMBER, salt=11):
    """Dark crust split by glowing seams that wander across the faces."""
    wave = (q.i + int(2.4 * math.sin(q.j * 0.9 + salt + q.tx * 0.13))) % 7
    if wave == 3 and h(q.tx // 2, q.ty // 2, salt) < density:
        return (HOT if h(q.tx, q.ty, salt + 1) > 0.75 else colour), True
    return grain(q, base), False


def material(m, q):
    g = h(q.tx, q.ty, 3)
    if m == "ash":  # the husk's burnt hide
        return cracks(q, (52, 42, 40), 0.62)
    if m == "ash_dim":
        return cracks(q, (44, 35, 34), 0.28)
    if m == "ash_face":
        if q.face == "front":
            if q.j == 2 and q.i in (1, 2, q.fw - 3, q.fw - 2):
                return (HOT if q.i in (2, q.fw - 3) else EMBER), True
            if q.j == q.fh - 2 and 1 < q.i < q.fw - 2:
                return (198, 180, 156) if q.i % 2 else (20, 8, 8), False
        return cracks(q, (58, 47, 44), 0.3, salt=19)
    if m == "ash_bone":
        return grain(q, (120, 104, 92), 0.35), False
    if m in ("shroud", "shroud_end"):  # the wraith's rags, torn at the lower edge
        if m == "shroud_end":
            edge = q.fh - 1 - (0, 2, 4, 1, 3, 5, 2, 0, 3, 1, 4, 2)[(q.i + q.tx) % 12]
            if q.face in ("front", "back", "left", "right") and q.j > edge:
                return None, False
            if q.face == "bottom":
                return None, False
        fold = 0.82 + 0.3 * ((q.i % 4) in (1, 2))
        return shade((46, 38, 48), fold * (0.9 + 0.2 * g)), False
    if m == "hood":
        if q.face == "front":
            if abs(q.i - (q.fw - 1) / 2) <= q.fw / 2 - 2 and 1 <= q.j <= q.fh - 2:
                if q.j == 3 and q.i in (2, q.fw - 3):
                    return (206, 236, 255), True
                return (5, 3, 7), False
        return grain(q, (40, 32, 44), 0.25), False
    if m == "pale":
        return grain(q, (132, 126, 138), 0.3), False
    if m == "iron":
        rust = h(q.tx // 2, q.ty // 2, 23) > 0.78
        return grain(q, (92, 52, 36) if rust else (62, 58, 66), 0.4), False
    if m == "link":  # a chain painted on a flat plane: ring, gap, ring
        ring = q.j % 4
        mid = (q.fw - 1) / 2
        if ring == 3 and abs(q.i - mid) > 0.6:
            return None, False
        if ring in (1,) and abs(q.i - mid) < 0.6:
            return None, False
        return grain(q, (86, 80, 90), 0.4), False
    if m == "plate":  # the knights' black armour, edged and veined
        if q.j == 0 or q.i == 0:
            return grain(q, (74, 62, 70), 0.2), False
        if q.j == q.fh - 1 or q.i == q.fw - 1:
            return (12, 8, 11), False
        return cracks(q, (36, 28, 34), 0.2, BLOOD, 29)
    if m == "helm":
        if q.face == "front":
            if q.j == 3 and 1 <= q.i <= q.fw - 2:
                return ((255, 60, 24) if abs(q.i - (q.fw - 1) / 2) > 0.6 else (30, 6, 6)), abs(q.i - (q.fw - 1) / 2) > 0.6
            if q.j > 3 and abs(q.i - (q.fw - 1) / 2) < 0.6:
                return (14, 9, 12), False
        return material("plate", q)
    if m == "horn":
        return shade((150, 128, 110), 1.2 - 0.1 * q.j + 0.12 * g), False
    if m == "tabard":
        if q.face == "front":
            dx, dy = q.i - (q.fw - 1) / 2, q.j - 3
            if (dx / 2.2) ** 2 + (dy / 1.4) ** 2 <= 1:
                return ((12, 4, 4) if abs(dx) < 0.7 else (198, 134, 44)), False
        return shade((104, 10, 14), 0.78 + 0.34 * ((q.i % 3) == 1) + 0.12 * g), False
    if m == "blade":
        if q.face in ("left", "right") and abs(q.i - (q.fw - 1) / 2) < 0.6 and q.j % 5 != 4:
            return (255, 50, 18), True
        return grain(q, (44, 40, 48), 0.3), False
    if m == "edge":
        return grain(q, (150, 140, 148), 0.25), False
    if m == "robe":
        if q.j >= q.fh - 2:
            return grain(q, (164, 108, 40), 0.25), False  # the gold hem
        return shade((96, 8, 14), 0.74 + 0.4 * ((q.i % 4) in (1, 2)) + 0.12 * g), False
    if m == "robe_dark":
        return grain(q, (54, 6, 10), 0.3), False
    if m == "gold":
        return grain(q, (176, 118, 46), 0.35), False
    if m == "mask":  # one great eye for a face
        if q.face == "front":
            dx, dy = q.i - (q.fw - 1) / 2, q.j - (q.fh - 1) / 2
            r = (dx / (q.fw * 0.42)) ** 2 + (dy / (q.fh * 0.32)) ** 2
            if r <= 1:
                if abs(dx) < 0.7 and abs(dy) < q.fh * 0.26:
                    return (14, 3, 3), False
                return (HOT if r < 0.3 else EMBER), True
            return grain(q, (176, 118, 46), 0.3), False
        return grain(q, (60, 8, 12), 0.25), False
    if m == "orb":
        return (HOT if g > 0.7 else EMBER), True
    if m in ("wretch_hide", "wretch_flap"):  # grey skin cracked like burnt earth, embers in the deepest splits
        if m == "wretch_flap":
            if q.face == "bottom":
                return None, False
            if q.face in ("front", "back", "left", "right") and q.j > q.fh - 1 - (0, 2, 1, 3, 0, 2, 3, 1)[(q.i + q.tx) % 8]:
                return None, False
        split = (q.i * 2 + int(2.2 * math.sin(q.j * 1.3 + q.tx * 0.21))) % 9 == 0 or (q.j * 3 + q.i) % 11 == 0
        if split:
            return ((EMBER, True) if h(q.tx, q.ty, 53) > 0.95 else ((30, 20, 20), False))
        return grain(q, (118, 104, 100) if m == "wretch_flap" else (92, 78, 76), 0.28), False
    if m == "wretch_face":
        if q.face == "front":
            if q.j == 1 and q.i in (0, q.fw - 1):
                return HOT, True
            if q.j == q.fh - 1:
                return (206, 190, 164) if q.i % 2 == 0 else (24, 6, 6), False
        return material("wretch_hide", q)
    if m == "skin":
        return grain(q, (112, 92, 90), 0.2), False
    if m == "warden":
        return cracks(q, (30, 24, 30), 0.34, BLOOD, 41) if q.j and q.i else (grain(q, (82, 68, 76)), False)
    if m == "warden_helm":  # a cage over a furnace
        if q.face == "front" and 2 <= q.j <= q.fh - 3 and 1 <= q.i <= q.fw - 2:
            if q.i % 2 == 0:
                return grain(q, (90, 84, 92), 0.3), False
            return (HOT if q.j % 3 == 0 else EMBER), True
        return material("plate", q)
    raise KeyError(m)


# ---------------------------------------------------------------- the five

def both(m):
    return (("right", -1), ("left", 1))


def mirrored(sx, x, w):
    return x if sx > 0 else -x - w


def ash_husk(m):
    """A burnt husk of a man, bent forward, arms too long, ribs and spine standing out of the cracked ash."""
    m.part("body", None, (0, 12, 0), (0.32, 0, 0))
    m.box("body", "ash", -4, -10, -2.5, 8, 7, 5)
    m.box("body", "ash_dim", -3, -3, -2, 6, 4, 4)
    for y in (-10, -7.5, -5):
        m.box("body", "ash_bone", -1, y, 2.5, 2, 1, 1)
    m.box("body", "ash_dim", -5, -11, -2, 4, 3, 4)  # the lopsided shoulder hump
    m.part("head", "body", (0, -10, -2), (-0.3, 0, 0))
    m.box("head", "ash_face", -3, -6, -4, 6, 6, 6)
    m.box("head", "ash_dim", -2, 0, -4, 4, 2, 4)
    m.box("head", "ash_bone", -3, -8, -1, 1, 2, 1)
    m.box("head", "ash_bone", 1, -7, 0, 1, 1, 1)
    for side, sx in both(m):
        m.part(f"{side}_arm", "body", (5 * sx, -9, 0))
        m.box(f"{side}_arm", "ash_dim", -1.5, -1, -1.5, 3, 9, 3)
        m.box(f"{side}_arm", "ash", -1, 8, -1, 2, 7, 2)
        for fx in (-1.5, 0.5):
            m.box(f"{side}_arm", "ash_bone", fx, 15, -1.5, 1, 3, 1)
        m.part(f"{side}_leg", None, (2.2 * sx, 12, 0.5))
        m.box(f"{side}_leg", "ash_dim", -1.5, 0, -1.5, 3, 7, 3)
        m.box(f"{side}_leg", "ash", -1, 7, -1, 2, 5, 2)
        m.box(f"{side}_leg", "ash_dim", -1.5, 11, -3, 3, 1, 3)


def ashen_wretch(m):
    """A starved scavenger of the shore: hunched almost double, knuckles in the ash, its own cracked hide hanging off
    its back in loose flaps."""
    m.part("body", None, (0, 15, 1), (0.75, 0, 0))
    m.box("body", "wretch_hide", -3, -9, -2, 6, 6, 4)                 # chest
    m.box("body", "ash_dim", -2, -3, -1.5, 4, 4, 3)                   # sunken belly
    for y in (-9, -6.5, -4, -1.5):
        m.box("body", "ash_bone", -0.5, y, 2, 1, 1, 2)                # the spine standing out
    m.part("mantle", "body", (0, -8.5, 2.25), (0.12, 0, 0))
    m.box("mantle", "wretch_flap", -4.5, 0, 0, 9, 9, 1)               # the loose hide over its back
    for side, sx in both(m):
        m.part(f"{side}_flap", "body", (3 * sx, -9, 0.5), (0.2, 0, -0.42 * sx))
        m.box(f"{side}_flap", "wretch_flap", mirrored(sx, 0, 3), 0, -1, 3, 7, 3)
    m.part("head", "body", (0, -9, -2), (-0.75, 0, 0))
    m.box("head", "wretch_hide", -2.5, -4, -4, 5, 5, 5)
    m.box("head", "wretch_face", -2, -2, -7, 4, 3, 3)                 # the long snout
    m.box("head", "ash_dim", -1.5, 1, -6, 3, 1, 4)                    # hanging jaw
    for side, sx in both(m):
        m.box("head", "wretch_flap", mirrored(sx, 2.5, 1), -6, -1, 1, 5, 2)  # torn ears
    for side, sx in both(m):
        m.part(f"{side}_arm", "body", (4 * sx, -8, -0.5), (-0.55, 0, -0.08 * sx))
        m.box(f"{side}_arm", "wretch_hide", -1, -1, -1, 2, 8, 2)
        m.box(f"{side}_arm", "ash_dim", -1.5, 7, -1.5, 3, 7, 3)
        for fx in (-1.5, 0.5):
            m.box(f"{side}_arm", "ash_bone", fx, 13, -2.5, 1, 1, 3)   # claws along the ground
        m.part(f"{side}_leg", None, (2 * sx, 16, 2))
        m.box(f"{side}_leg", "wretch_hide", -1.5, -1, -2.5, 3, 5, 4)  # folded thigh
        m.box(f"{side}_leg", "ash_dim", -1, 3, 0, 2, 5, 2)
        m.box(f"{side}_leg", "ash_dim", -1.5, 7, -2, 3, 1, 3)


def chain_wraith(m):
    """A gaoler's ghost: hood and rags hanging in the air over nothing, a collar of iron, chains from both wrists."""
    m.part("body", None, (0, 8, 0), (0.1, 0, 0))
    m.box("body", "shroud", -4, -8, -2, 8, 9, 4)
    m.box("body", "iron", -4.5, -8.5, -2.5, 9, 2, 5)
    m.box("body", "pale", -1, -6, -3, 2, 5, 1)
    m.part("skirt", "body", (0, 1, 0), (0.12, 0, 0))
    m.box("skirt", "shroud", -3.5, 0, -2, 7, 6, 4)
    m.part("tatter", "skirt", (0, 6, 0), (0.18, 0, 0))
    m.box("tatter", "shroud_end", -3, 0, -1.5, 6, 9, 3)
    m.part("head", "body", (0, -8, 0))
    m.box("head", "hood", -4, -8, -4, 8, 8, 8)
    m.box("head", "shroud", -3, -10, -1, 6, 2, 5)
    for side, sx in both(m):
        m.part(f"{side}_arm", "body", (5.2 * sx, -7, 0), (0, 0, -0.18 * sx))
        m.box(f"{side}_arm", "shroud", -1.5, -1, -1.5, 3, 8, 3)
        m.box(f"{side}_arm", "pale", -1, 7, -1, 2, 4, 2)
        m.box(f"{side}_arm", "iron", -1.5, 9, -1.5, 3, 2, 3)
        m.part(f"{side}_chain", f"{side}_arm", (0, 11, 0))
        m.box(f"{side}_chain", "link", -1.5, 0, 0, 3, 14, 0)
        m.box(f"{side}_chain", "iron", -1, 14, -1, 2, 3, 2)
        m.box(f"{side}_chain", "iron", 0.5 if sx > 0 else -3.5, 16, -0.5, 3, 1, 1)


def armoured(m, plate, wide, shoulder):
    m.part("body", None, (0, 12, 0))
    m.box("body", plate, -wide, -12, -3, wide * 2, 9, 6)
    m.box("body", plate, -wide + 1, -3, -2.5, wide * 2 - 2, 3, 5)
    for side, sx in both(m):
        m.part(f"{side}_arm", "body", ((wide + 2) * sx, -10, 0))
        m.box(f"{side}_arm", plate, mirrored(sx, -2.5, shoulder), -3, -3, shoulder, 5, 6)
        m.box(f"{side}_arm", "plate", -1.5, 2, -1.5, 3, 6, 3)
        m.box(f"{side}_arm", plate, -2, 8, -2, 4, 5, 4)
        m.part(f"{side}_leg", None, (2.8 * sx, 12, 0))
        m.box(f"{side}_leg", "plate", -2, 0, -2, 4, 6, 4)
        m.box(f"{side}_leg", plate, -2.5, 6, -2.5, 5, 5, 5)
        m.box(f"{side}_leg", "plate", -2.5, 11, -3.5, 5, 1, 6)


def bloodbound_knight(m):
    """A knight in black plate that weeps red: horned helm with a burning slit, the Eye on its tabard, a great blade."""
    armoured(m, "plate", 5, 6)
    m.box("body", "tabard", -3, -10, -3.6, 6, 10, 1)
    m.part("cloth", "body", (0, 0, -3))
    m.box("cloth", "tabard", -3, 0, -0.6, 6, 7, 1)
    m.part("head", "body", (0, -12, 0))
    m.box("head", "helm", -3.5, -7, -3.5, 7, 7, 7)
    m.box("head", "plate", -0.5, -9, -3, 1, 2, 6)
    for side, sx in both(m):
        m.box("head", "horn", mirrored(sx, 3.5, 3), -6, -1, 3, 2, 2)
        m.box("head", "horn", mirrored(sx, 5.5, 1), -10, -0.5, 1, 4, 1)
        for k, tall in ((0, 3), (3, 2)):
            m.box(f"{side}_arm", "horn", mirrored(sx, k - 1, 1), -3 - tall, -0.5, 1, tall, 1)
    m.part("weapon", "right_arm", (0, 12, 0), (1.4, 0, 0))
    m.box("weapon", "iron", -0.5, -3, -0.5, 1, 6, 1)
    m.box("weapon", "gold", -0.5, 3, -3.5, 1, 1, 7)
    m.box("weapon", "blade", -0.5, 4, -2, 1, 17, 4)
    m.box("weapon", "blade", -0.5, 21, -1, 1, 3, 2)


def eye_acolyte(m):
    """A tall priest in blood red whose face is one burning eye, an ember turning over its open hand."""
    m.part("body", None, (0, 9, 0))
    m.box("body", "robe_dark", -4, -10, -2, 8, 11, 4)
    m.box("body", "gold", -4.5, -10.5, -2.5, 9, 2, 5)
    m.box("body", "gold", -1, -8, -2.6, 2, 9, 1)
    m.part("skirt", "body", (0, 1, 0))
    m.box("skirt", "robe", -4.5, 0, -2.5, 9, 7, 5)
    m.part("tatter", "skirt", (0, 7, 0))
    m.box("tatter", "robe", -5.5, 0, -3.5, 11, 7, 7)
    m.part("head", "body", (0, -10, 0))
    m.box("head", "mask", -3.5, -8, -3.5, 7, 8, 7)
    m.box("head", "robe", -4.5, -9, -2.5, 9, 2, 7)
    m.box("head", "robe", -4.5, -7, 3.5, 9, 7, 1)
    m.box("head", "gold", -0.5, -13, -0.5, 1, 4, 1)
    m.box("head", "orb", -1.5, -15, -0.5, 3, 2, 1)
    for side, sx in both(m):
        m.part(f"{side}_arm", "body", (5.5 * sx, -9, 0), (0, 0, -0.1 * sx))
        m.box(f"{side}_arm", "robe_dark", -1.5, -1, -1.5, 3, 6, 3)
        m.box(f"{side}_arm", "robe", -2.5, 5, -2.5, 5, 5, 5)
        m.box(f"{side}_arm", "skin", -1, 10, -1, 2, 3, 2)
    m.part("orb", "right_arm", (0, 16, -1))
    m.box("orb", "orb", -1.5, -1.5, -1.5, 3, 3, 3)


def gatewarden(m):
    """The keeper of the Keep's gate: a walking siege of black iron, a furnace caged where a face should be, its keys at
    its belt, and a flail on a chain as thick as a man's arm."""
    armoured(m, "warden", 8, 9)
    m.box("body", "iron", -9, -5, -4, 18, 2, 8)
    m.box("body", "warden", -6, -15, -1, 12, 3, 6)
    for k, x in enumerate((-6, -2, 2, 5)):
        m.box("body", "horn", x, -20 - (k % 2) * 2, 3, 2, 8, 2)
    m.box("body", "gold", 3, -3, -4.6, 1, 6, 1)
    m.box("body", "gold", 4, 1, -4.6, 2, 1, 1)
    m.box("body", "gold", 5, -3, -4.6, 1, 4, 1)
    m.part("head", "body", (0, -12, -2.5))
    m.box("head", "warden_helm", -4, -7, -4, 8, 8, 7)
    for side, sx in both(m):
        m.box("head", "horn", mirrored(sx, 4, 4), -5, -1, 4, 2, 2)
        m.box("head", "horn", mirrored(sx, 7, 2), -9, -1, 2, 5, 2)
        for k, tall in ((0, 5), (4, 3)):
            m.box(f"{side}_arm", "horn", mirrored(sx, k - 1, 2), -3 - tall, -1, 2, tall, 2)
    m.part("weapon", "right_arm", (0, 12, 0))
    m.box("weapon", "link", -2, 0, 0, 4, 12, 0)
    m.part("ball", "weapon", (0, 12, 0))
    m.box("ball", "warden", -4, 0, -4, 8, 8, 8)
    for x, y, z, w, hh, d in ((-1, 8, -1, 2, 4, 2), (-8, 3, -1, 4, 2, 2), (4, 3, -1, 4, 2, 2), (-1, 3, -8, 2, 2, 4),
                              (-1, 3, 4, 2, 2, 4)):
        m.box("ball", "horn", x, y, z, w, hh, d)


CREATURES = {"ash_husk": ("Ash Husk", ash_husk), "ashen_wretch": ("Ashen Wretch", ashen_wretch),
             "chain_wraith": ("Chain Wraith", chain_wraith),
             "bloodbound_knight": ("Bloodbound Knight", bloodbound_knight),
             "eye_acolyte": ("Eye Acolyte", eye_acolyte), "gatewarden": ("The Gatewarden", gatewarden)}


def creatures():
    methods = []
    tex = A / "textures/entity/rift"
    tex.mkdir(parents=True, exist_ok=True)
    for cid, (_name, shape) in CREATURES.items():
        uv = None
        for suffix in ("", "_glow"):
            def colour(m, q, glow=suffix):
                c, shines = material(m, q)
                if c is None:
                    return None
                if glow:
                    return tuple(c) if shines else None
                return tuple(c) if shines else lit(tuple(c), q, -12.0, 24.0)

            model = Model(cid, SIZE, 1, colour)
            shape(model)
            if uv is None:
                uv = pack(model.parts, *SIZE)
                java = "".join(w.capitalize() for w in cid.split("_"))
                methods.append(java_method(java[0].lower() + java[1:], model.parts, uv, SIZE))
            paint(model.parts, uv, SIZE).save(tex / f"{cid}{suffix}.png")
    write_java(ROOT / "src/main/java/com/mechanical/client/people/RiftMonsterGeometry.java", "com.mechanical.client.people",
               "RiftMonsterGeometry", "scripts/gen_rift_monsters.py", methods)


# ---------------------------------------------------------------- the quest things

def sprite(rows, palette):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != ".":
                img.putpixel((x, y), (*palette[ch], 255))
    return img


ITEMS = {
    "ember_shard": ("Ember Shard", [
        "................", "..........kk....", ".........kHhk...", "........kHhek...", "........khhek...",
        ".......kHhedk...", "......kHhheedk..", "......khheeddk..", ".....kHhheddk...", ".....khheeddk...",
        "....kHheeddk....", "....kheeddk.....", "...kheeddk......", "...keeddk.......", "....kkkk........",
        "................"], {"k": (28, 6, 4), "H": (255, 232, 150), "h": (255, 150, 40), "e": (214, 56, 12), "d": (122, 16, 8)}),
    "seal_fragment": ("Seal Fragment", [
        "................", "................", "....kkkkkk......", "...kssSSSsk.....", "..ksSgggSSsk....",
        "..kSgGGGgSSkk...", ".ksSgGrrrGgSsk..", ".kSgGrrkrrGgk...", ".kSgGrrkrrk.....", ".ksSgGrrrkk.....",
        "..kSSgGGgk......", "..ksSSgggk......", "...kssSSsk......", "....kkkkkk......", "................",
        "................"], {"k": (18, 10, 12), "s": (70, 54, 58), "S": (98, 78, 82), "g": (128, 88, 34), "G": (206, 154, 66), "r": (196, 30, 14)}),
    "warden_sigil": ("The Warden's Lost Sigil", [
        "......kkkk......", ".....kWWWWk.....", "....kWk..kWk....", "....kWk..kWk....", ".....kWWWWk.....",
        "...kkkkWWkkkk...", "..kWWWWwwWWWWk..", "..kWwwgggggwWk..", ".kWwgGGeeGGgwWk.", ".kWwgGeekeeGwWk.",
        "..kWwgGeeGgwWk..", "...kWwgggggWk...", "....kWwwwwWk....", ".....kWWWWk.....", "......kkkk......",
        "................"], {"k": (12, 22, 20), "W": (214, 236, 228), "w": (148, 186, 176), "g": (62, 120, 92), "G": (112, 190, 142), "e": (190, 255, 214)}),
}


def quest_items():
    for iid, (_name, rows, palette) in ITEMS.items():
        sprite(rows, palette).save(A / f"textures/item/{iid}.png")
        write(A / f"models/item/{iid}.json", {"parent": "minecraft:item/generated",
                                             "textures": {"layer0": f"{S}item/{iid}"}})
        write(A / f"items/{iid}.json", {"model": {"type": "minecraft:model", "model": f"{S}item/{iid}"}})


# ---------------------------------------------------------------- loot

def entry(item, chance=None, lo=1, hi=1):
    pool = {"rolls": 1, "entries": [{"type": "minecraft:item", "name": item}]}
    if chance is not None and chance < 1:
        pool["condition"] = {"type": "minecraft:random_chance", "chance": chance}
    if (lo, hi) != (1, 1):
        count = lo if lo == hi else {"type": "minecraft:uniform", "min": lo, "max": hi}
        pool["entries"][0]["modifier"] = [{"type": "minecraft:set_count", "count": count}]
    return pool


def one_of(chance, items, rolls=1):
    pool = {"rolls": rolls, "entries": [{"type": "minecraft:item", "name": S + i} for i in items]}
    if chance < 1:
        pool["condition"] = {"type": "minecraft:random_chance", "chance": chance}
    return pool


RAW = [("sunless_ash", range(1, 6), 0.6, 2, 6), ("husk_marrow", range(1, 4), 0.5, 1, 4),
       ("ichor_clot", range(1, 4), 0.45, 1, 4), ("shackle_iron", range(2, 5), 0.4, 1, 3),
       ("wraith_thread", range(2, 4), 0.35, 1, 3), ("runed_shard", range(3, 6), 0.3, 1, 3),
       ("rough_bleedstone", range(1, 4), 0.25, 1, 2), ("rough_duskglass", range(2, 5), 0.2, 1, 2),
       ("rough_grave_onyx", range(3, 6), 0.15, 1, 1), ("rough_eyestone", range(4, 6), 0.08, 1, 1)]
CURIOS = {"wretch_fang": (1, 3), "gallows_feather": (1, 3), "ichor_vial": (1, 5),
          "hollow_skull": (1, 4), "weeping_eye": (2, 5), "bottled_whisper": (2, 4), "gaol_key": (2, 4),
          "cracked_bell": (3, 3), "mourning_wax": (3, 4), "tattered_banner": (3, 4), "sunless_coin": (3, 5),
          "acolyte_mask": (3, 5), "torn_litany": (4, 5)}
UNIQUE = {"thirsting_blade": (3, 5), "gaolbreaker": (3, 5), "eyepiercer": (4, 5), "cinder_staff": (3, 4),
          "chain_staff": (3, 5), "sunless_staff": (5, 5), "sunless_hood": (4, 5), "sunless_cuirass": (5, 5),
          "sunless_greaves": (4, 5), "sunless_sabatons": (4, 5)}
UNIQUE_CHANCE = {3: 0.01, 4: 0.025, 5: 1.0}


def loot():
    for zone in range(1, 6):
        pools = [entry(S + i, p, lo, hi) for i, zones, p, lo, hi in RAW if zone in zones]
        pools.append(one_of(0.35, [i for i, (a, b) in CURIOS.items() if a <= zone <= b], {"type": "minecraft:uniform", "min": 1, "max": 2}))
        if zone in (2, 3):
            pools.append(entry(S + "umbrite_nugget", 0.10, 1, 4))
        if zone >= 3:
            pools.append(entry(S + "umbrite_ingot", {3: 0.04, 4: 0.08, 5: 0.15}[zone]))
            pools.append(one_of(UNIQUE_CHANCE[zone], [i for i, (a, b) in UNIQUE.items() if a <= zone <= b]))
        write(D / f"loot_table/chests/rift/zone{zone}.json", {"type": "minecraft:chest", "pools": pools,
                                                             "random_sequence": f"{S}chests/rift/zone{zone}"})
    # what the creatures leave: the husks carry the embers quest 6 asks for
    drops = {"ash_husk": [entry(S + "ember_shard"), entry(S + "husk_marrow", 0.5, 1, 2), entry(S + "sunless_ash", 0.5, 1, 2)],
             "ashen_wretch": [entry(S + "ashen_hide", 0.5), entry(S + "wretch_fang", 0.15)],
             "chain_wraith": [entry(S + "wraith_thread", 0.6, 1, 2), entry(S + "shackle_iron", 0.4)],
             "bloodbound_knight": [entry(S + "shackle_iron", 0.5, 1, 2), entry(S + "ichor_clot", 0.4)],
             "eye_acolyte": [entry(S + "runed_shard", 0.5), entry(S + "acolyte_mask", 0.08)],
             "gatewarden": [entry(S + "umbrite_ingot", None, 1, 2), entry(S + "gaol_key"),
                            entry(S + "runed_shard", None, 2, 4)]}
    for cid, pools in drops.items():
        write(D / f"loot_table/entities/{cid}.json", {"type": "minecraft:entity", "pools": pools,
                                                     "random_sequence": f"{S}entities/{cid}"})


LANG = {
    **{f"entity.mechanical.{k}": v[0] for k, v in CREATURES.items()},
    **{f"item.mechanical.{k}": v[0] for k, v in ITEMS.items()},
    "entity.mechanical.lost_watcher": "The Lost Watcher",
    "chat.mechanical.lost_watcher.way": "...another one. Listen. There is no way back through the stone. The only way "
                                        "out lies at the end of the road.",
    "chat.mechanical.lost_watcher.eye": "Each time the Eye takes one of you, the stone outside grows stronger. I could "
                                        "not stop it. Perhaps you can.",
    "message.mechanical.rift.beacon": "The Watch Beacon answers: %s of %s",
    "message.mechanical.rift.beacon_lit": "This beacon already burns for you",
    "message.mechanical.rift.reliquary_empty": "The eye is shut. There is nothing more here for you",
    "message.mechanical.rift.gate_opens": "Somewhere ahead, iron groans and a way stands open",
    "message.mechanical.rift.gate_shut": "A black grate bars the way. The Lost Watcher knows what opens it",
}


def lang():
    path = A / "lang/en_us.json"
    data = json.loads(path.read_text(encoding="utf-8"))
    data.update(LANG)
    path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


if __name__ == "__main__":
    creatures()
    quest_items()
    loot()
    lang()
    print("rift monsters ok")
