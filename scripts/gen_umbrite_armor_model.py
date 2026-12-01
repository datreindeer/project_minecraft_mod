"""The worn Umbrite and Sunless armour: its own 3D models (client/RiftArmorGeometry.java), the skins painted for those
boxes (textures/entity/equipment) and the glow layers drawn full-bright (textures/entity/armor_glow). Both sets are built
on the same black plate of the Rift: horned closed helm, tiered spiked pauldrons, ribs round an ember heart, bladed
bracers, tassets, taloned boots. The Sunless set (unique) adds old gold, a sunburst crown and the Eye.
Run: python scripts/gen_umbrite_armor_model.py [--preview <png>]   (any time after gen_rift_items; needs nothing else)
"""
import math
import sys
from pathlib import Path

from PIL import Image, ImageDraw

from box_paint import Model, face_texels, h, java_method, mv, pack, paint, world, write_java
from riftitem_art import GOLD, UMBRITE

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "src/main/resources/assets/mechanical"
JAVA = ROOT / "src/main/java/com/mechanical/client/RiftArmorGeometry.java"
SIZE = {"humanoid": (128, 128), "humanoid_leggings": (64, 64)}
SLOTS = {"helmet": "humanoid", "chestplate": "humanoid", "boots": "humanoid", "leggings": "humanoid_leggings"}
PIVOTS = {"head": (0, 0, 0), "body": (0, 0, 0), "right_arm": (-5, 2, 0), "left_arm": (5, 2, 0),
          "right_leg": (-1.9, 12, 0), "left_leg": (1.9, 12, 0)}

U = [UMBRITE[str(i)][:3] for i in range(1, 6)]
G = [GOLD[str(i)][:3] for i in range(1, 6)]
HOT, EMBER, DIM = UMBRITE["V"][:3], UMBRITE["v"][:3], (122, 18, 4)

# glow drawings, read on a face: '#' hottest, '+' ember, '-' dim. Drawn centred on the face.
ART = {
    "visor": ["#+.......+#",
              ".-##...##-.",
              "....-.-....",
              ".....+.....",
              ".....-....."],
    "heart": [".-.....-.",
              "..+...+..",
              "...+.+...",
              "...###...",
              "....#....",
              "...+.....",
              "...-+....",
              "....-...."],
    "slit": ["+", "#", "+", "-"],
    "crack": ["-..", "+..", ".#.", ".+.", "..-"],
    "spine": ["+", "-", "#", "-", "+", "-", "#", "-"],
    "eye": ["..+++..",
            ".+#k#+.",
            "+##k##+",
            ".+#k#+.",
            "..+++.."],
    "jewel": ["+#+", "#k#", "+#+"],
}


def edge(q):
    """-1 on the lower and right border of a face, +1 on the upper and left one: a bevel that makes every plate read."""
    if q.fw < 2 or q.fh < 2:
        return 0
    if q.j == 0 or q.i == 0:
        return 1
    if q.j == q.fh - 1 or q.i == q.fw - 1:
        return -1
    return 0


def metal(q, shades, base, salt):
    g = h(q.tx, q.ty, salt)
    level = base + edge(q) + (1 if q.face == "top" else -1 if q.face == "bottom" else 0)
    if g > 0.9:
        level += 1
    elif g < 0.14:
        level -= 1
    return shades[max(0, min(len(shades) - 1, level))]


def drawing(name, q):
    art = ART[name]
    x, y = q.i - (q.fw - len(art[0])) // 2, q.j - (q.fh - len(art)) // 2
    return art[y][x] if 0 <= y < len(art) and 0 <= x < len(art[0]) else "."


def colour(m, q):
    """m: material, or material:drawing (the drawing shows on the front face only; ':spine' on the back)."""
    m, _, art = m.partition(":")
    sunless_gold = m == "gold"
    if art:
        face = "back" if art == "spine" else "front"
        if q.face == face:
            c = drawing(art, q)
            if c == "k":
                return (8, 0, 0)
            if c != ".":
                if sunless_gold or art == "eye":
                    return {"#": (255, 246, 176), "+": (255, 168, 34), "-": (168, 64, 8)}[c]
                return {"#": HOT, "+": EMBER, "-": DIM}[c]
    if m == "plate":  # the black metal
        return metal(q, U, 2, 11)
    if m == "dark":  # the mail and leather under it
        return U[0] if q.j % 2 and (q.i + q.j // 2) % 2 else U[1]
    if m == "ridge":  # raised edges and ribs: a step lighter
        return U[3] if edge(q) > 0 and q.face != "top" else metal(q, U, 2, 23)
    if m == "spike":  # black at the root, a dull red point
        t = 1 - q.j / max(1, q.fh - 1) if q.face not in ("top", "bottom") else (1.0 if q.face == "top" else 0.0)
        return (138, 34, 20) if t > 0.82 else U[2] if t > 0.5 else U[1]
    if m == "gold":
        return metal(q, G, 2, 37)
    if m == "ember":
        return HOT if h(q.tx, q.ty, 5) > 0.6 else EMBER
    if m == "cloth":  # the Keep's red cloth, torn at the foot, the Eye on it
        if q.face in ("front", "back"):
            if q.j >= q.fh - 2 and h(q.i, q.j, 3) > 0.45:
                return None
            if q.fw >= 4 and abs(q.i - (q.fw - 1) / 2) <= 1.5 and 1 <= q.j <= 3:  # the Eye in black thread
                return (8, 0, 0) if q.j == 2 or abs(q.i - (q.fw - 1) / 2) < 1 else (40, 2, 6)
        return (58, 4, 10) if q.i in (0, q.fw - 1) else (112, 10, 20) if h(q.tx, q.ty, 9) > 0.3 else (86, 8, 16)
    raise ValueError(m)


def glows(m, q):
    """Whether this texel shines in the dark."""
    m, _, art = m.partition(":")
    if m == "ember":
        return True
    return bool(art) and q.face == ("back" if art == "spine" else "front") and drawing(art, q) in "#+-"


class Armour(Model):
    def __init__(self, slot):
        super().__init__(slot, SIZE[SLOTS[slot]], 1, colour)
        self.slot = slot
        for name, pivot in PIVOTS.items():
            self.part(name, None, pivot)
        self.part("hat", "head", (0, 0, 0))

    def add(self, pname, mat, x, y, z, w, hh, d, only=None, mirror=False, key=None):
        """only='sunless': the box is on the Sunless model alone."""
        self.box(pname, mat, x, y, z, w, hh, d, mirror, key or f"{self.slot}.{pname}.{len(self.by[pname]['cubes'])}")
        self.by[pname]["cubes"][-1]["only"] = only

    def pair(self, base, parent, pivot, rot, boxes, only=None):
        """The same piece on both sides. boxes: (mat, x, y, z, w, h, d) for the wearer's right (-x). parent: a part name,
        or 'arm' / 'leg' for the limb of that side."""
        for side, sx in (("right", -1), ("left", 1)):
            name = f"{base}_{side}"
            owner = f"{side}_{parent}" if parent in ("arm", "leg") else (f"{parent[:-1]}_{side}" if parent.endswith("*") else parent)
            px, py, pz = pivot
            rx, ry, rz = rot
            self.part(name, owner, (px if sx < 0 else -px, py, pz), (rx, ry if sx < 0 else -ry, rz if sx < 0 else -rz))
            for i, (mat, x, y, z, w, hh, d) in enumerate(boxes):
                self.add(name, mat, x if sx < 0 else -x - w, y, z, w, hh, d, only, sx > 0, f"{self.slot}.{base}.{i}")


def helmet():
    a = Armour("helmet")
    a.add("head", "plate", -4.5, -9, -4, 9, 9, 9)                     # the closed shell
    a.add("head", "dark:visor", -5.5, -6, -5, 11, 5, 1)               # the face plate with the burning eyes
    a.add("head", "ridge", -1, -9.5, -5.5, 2, 4, 1)                   # nose ridge up the brow
    a.add("head", "ridge", -3, 0, -5, 6, 1, 2)                        # chin
    a.pair("brow", "head", (-3, -6.5, -5), (0, 0, 0.32), [("plate", -3, -0.5, -0.75, 5, 1, 1)])       # angry brow
    a.pair("cheek", "head", (-5, -3, -3.5), (0, 0, -0.12), [("plate", -1, -2, -2, 1, 6, 4), ("spike", -1, 4, -2, 1, 2, 1)])
    a.pair("fang", "head", (-2.5, 0.5, -4.75), (0.3, 0, 0.18), [("spike", -0.5, 0, -0.5, 1, 3, 1)])
    # horns: three lengths, each turned further back and up
    a.pair("horn", "head", (-4.5, -7, 0), (-0.25, 0, -1.05), [("plate", -1.5, -4, -1.5, 3, 5, 3)])
    a.pair("horn_mid", "horn*", (0, -4, 0), (-0.45, 0, 0.5), [("plate", -1, -4, -1, 2, 5, 2)])
    a.pair("horn_tip", "horn_mid*", (0, -4, 0), (-0.5, 0, 0.55), [("spike", -0.5, -4, -0.5, 1, 5, 1)])
    for i, (z, tall) in enumerate(((-3.5, 2), (-1.5, 3), (0.5, 4), (2.5, 5))):   # the crest, taller toward the back
        a.part(f"crest_{i}", "head", (0, -9, z), (-0.35 - 0.08 * i, 0, 0))
        a.add(f"crest_{i}", "spike", -0.5, -tall, 0, 1, tall + 1, 2)
    # Sunless: a crown of gold rays standing behind the helm, and the third eye
    a.add("head", "gold:jewel", -1.5, -9, -6, 3, 3, 1, only="sunless")
    a.add("head", "gold", -5, -8, -4.5, 10, 1, 10, only="sunless")
    for i, (angle, long) in enumerate(((-1.25, 9), (-0.82, 12), (-0.42, 9), (0, 14), (0.42, 9), (0.82, 12), (1.25, 9))):
        a.part(f"ray_{i}", "head", (0, -6, 5), (-0.12, 0, angle))
        a.add(f"ray_{i}", "gold", -0.5, -3 - long, 0, 1, long, 1, only="sunless")  # rooted at the helm
        a.add(f"ray_{i}", "gold", -1, -4, -0.25, 2, 4, 1, only="sunless")
    return a


def chestplate():
    a = Armour("chestplate")
    a.add("body", "plate", -4.5, -0.5, -2.75, 9, 7, 6)                # the chest
    a.add("body", "dark:heart", -4.5, -0.25, -3.5, 9, 8, 1)           # the cracked ember heart
    a.add("body", "dark", -4, 6.5, -2.5, 8, 4, 5)                     # waist mail
    a.add("body", "ridge:slit", -1.5, 7.5, -3.25, 3, 4, 1)
    a.add("body", "plate:spine", -2, 0, 3, 4, 8, 1)                   # back plate with a glowing spine
    for i, (y, long) in enumerate(((1, 3), (3.5, 2.5), (6, 2))):      # short spine thorns: room for what is worn on the back
        a.part(f"thorn_{i}", "body", (0, y, 3.75), (0.9, 0, 0))
        a.add(f"thorn_{i}", "spike", -0.5, -long, -0.5, 1, math.ceil(long), 1)
    for i, (y, angle) in enumerate(((1.6, 0.48), (4.8, 0.3))):       # ribs closing round the heart
        a.pair(f"rib_{i}", "body", (-4.6, y, -3.6), (0, -0.12, angle), [("ridge", 0, -0.5, -0.4, 4, 1, 1)])
    a.pair("gorget", "body", (-2.5, 0, 2), (-0.38, 0, -0.42), [("plate", -2, -3.5, 0, 4, 4, 1), ("spike", -2, -6.5, 0, 1, 3, 1)])
    a.pair("collar", "body", (-2.5, 0, -2.5), (0.2, 0, 0.35), [("ridge", -2.5, -1, -1, 4, 2, 1)])
    # pauldrons: three plates, each lower one further out, thorns standing from the top
    a.pair("pauldron", "arm", (-1, -2, 0), (0, 0, 0.28), [("plate", -4.5, -1.5, -3.5, 7, 3, 7), ("ridge", -5, 1.5, -3, 6, 1, 6),
                                                        ("plate", -4.5, 2.5, -2.75, 5, 2, 5), ("ember", -3.5, 1.25, -3.75, 3, 1, 1)])
    a.pair("shoulder_spike", "pauldron*", (-3, -1.5, 0), (0, 0, -0.55), [("ridge", -1, -3, -1, 2, 3, 2), ("spike", -0.5, -7, -0.5, 1, 4, 1)])
    a.pair("shoulder_fore", "pauldron*", (-1.5, -1.5, -2), (0.35, 0, -0.2), [("spike", -0.5, -4, -0.5, 1, 4, 1)])
    a.pair("shoulder_aft", "pauldron*", (-1.5, -1.5, 2), (-0.35, 0, -0.2), [("spike", -0.5, -4, -0.5, 1, 4, 1)])
    for side, sx in (("right", -1), ("left", 1)):                     # sleeves, bracers and claws
        left, x = sx > 0, (lambda x0, w: x0 if sx < 0 else -x0 - w)
        key = lambda n: f"chestplate.arm.{n}"
        a.add(f"{side}_arm", "dark", x(-3.25, 5), -2.25, -2.5, 5, 8, 5, mirror=left, key=key(0))
        a.add(f"{side}_arm", "plate:crack", x(-3.5, 5), 4, -2.75, 5, 5, 5, mirror=left, key=key(1))
        a.add(f"{side}_arm", "ridge", x(-3.75, 5), 8.5, -3, 5, 1, 6, mirror=left, key=key(2))
        a.add(f"{side}_arm", "spike", x(-3.5, 1), 9.5, -2.5, 1, 2, 1, mirror=left, key=key(3))
        a.add(f"{side}_arm", "spike", x(-3.5, 1), 9.5, -0.5, 1, 2, 1, mirror=left, key=key(4))
    a.pair("blade", "arm", (-3.5, 5.5, 0.5), (0.75, 0, 0.3), [("spike", -0.5, -5, 0, 1, 6, 2)])
    # Sunless: the Eye over the heart in a gold socket, gold edges on the shoulders
    a.add("body", "gold:eye", -3.5, 1.5, -4.5, 7, 5, 1, only="sunless")
    a.pair("eye_lash", "body", (-3.5, 4, -4.25), (0, 0, 0.45), [("gold", -2, -0.5, -0.25, 2, 1, 1)], only="sunless")
    a.add("body", "gold", -4, -0.75, -3.9, 8, 1, 1, only="sunless")
    a.pair("shoulder_gilt", "pauldron*", (0, 0, 0), (0, 0, 0), [("gold", -5, -2, -3.75, 8, 1, 1), ("gold", -5, -2, 2.75, 8, 1, 1)], only="sunless")
    return a


def boots():
    a = Armour("boots")
    for side, sx in (("right", -1), ("left", 1)):
        left, key = sx > 0, (lambda n: f"boots.leg.{n}")
        x = lambda x0, w: x0 if sx < 0 else -x0 - w
        a.add(f"{side}_leg", "plate:crack", x(-2.75, 5), 6, -2.75, 5, 6, 5, mirror=left, key=key(0))
        a.add(f"{side}_leg", "ridge", x(-3, 6), 5.5, -3, 6, 1, 6, mirror=left, key=key(1))          # flared top
        a.add(f"{side}_leg", "plate", x(-2.75, 5), 10.25, -3.75, 5, 2, 2, mirror=left, key=key(2))  # foot
        for i, tx in enumerate((-2.5, -0.75, 1)):                                                    # three talons
            a.add(f"{side}_leg", "spike", x(tx, 1), 11, -5.5, 1, 1, 2, mirror=left, key=key(3 + i))
    a.pair("spur", "leg", (-0.25, 9.5, 2.5), (0.85, 0, 0), [("spike", -0.5, -0.5, 0, 1, 1, 4)])
    a.pair("ankle_fin", "leg", (-3, 8, 0.5), (0.5, 0, -0.35), [("spike", -0.5, -4, -0.5, 1, 5, 2)])
    a.pair("boot_gilt", "leg", (0, 0, 0), (0, 0, 0), [("gold", -3.25, 6.5, -3.25, 6, 1, 1)], only="sunless")
    return a


def leggings():
    a = Armour("leggings")
    a.add("body", "plate", -4.5, 9.75, -2.75, 9, 2, 5)                # belt (inside the chest's waist when both are worn)
    a.add("body", "ridge:jewel", -1.5, 9.25, -3.75, 3, 3, 1)          # ember buckle
    a.add("body", "cloth", -2.5, 12, -3.4, 5, 7, 0)                   # torn banners, front and back
    a.add("body", "cloth", -2.5, 12, 3.1, 5, 6, 0)
    for side, sx in (("right", -1), ("left", 1)):
        left, key = sx > 0, (lambda n: f"leggings.leg.{n}")
        x = lambda x0, w: x0 if sx < 0 else -x0 - w
        a.add(f"{side}_leg", "dark", x(-2.5, 5), -0.25, -2.5, 5, 12, 5, mirror=left, key=key(0))
        a.add(f"{side}_leg", "plate:crack", x(-2.5, 5), 1, -2.75, 5, 4, 1, mirror=left, key=key(1))  # thigh plate
        a.add(f"{side}_leg", "ridge", x(-1.75, 3), 4.5, -3.5, 3, 3, 2, mirror=left, key=key(2))      # knee cop
    a.pair("knee_spike", "leg", (-0.25, 5.5, -3.25), (-0.65, 0, 0), [("spike", -0.5, -3, -0.5, 1, 3, 1)])
    # tassets: two plates hanging off each hip, riding with the leg
    a.pair("tasset", "leg", (-2, 0, 0), (0, 0, 0.22), [("plate", -1.5, -0.5, -3, 2, 5, 6), ("ridge", -1.75, 4.5, -2.5, 2, 1, 5),
                                                     ("spike", -1.5, 5.5, -0.5, 1, 2, 1)])
    a.pair("thigh_gilt", "leg", (0, 0, 0), (0, 0, 0), [("gold", -2.75, 4.25, -3.25, 5, 1, 1)], only="sunless")
    return a


MODELS = {"helmet": helmet(), "chestplate": chestplate(), "boots": boots(), "leggings": leggings()}


def parts_for(slot, kind):
    """The parts of a slot's model for 'umbrite' or 'sunless'."""
    return [{**p, "cubes": [c for c in p["cubes"] if c.get("only") in (None, kind)]} for p in MODELS[slot].parts]


def sheets(kind):
    """{layer: (uv, skin, glow)}: one atlas per equipment layer, shared by the slots drawn from it."""
    out = {}
    for layer, size in SIZE.items():
        every = [p for slot, m in MODELS.items() if SLOTS[slot] == layer for p in m.parts]
        uv = pack(every, *size)
        skin, glow = Image.new("RGBA", size, (0, 0, 0, 0)), Image.new("RGBA", size, (0, 0, 0, 0))
        for slot in MODELS:
            if SLOTS[slot] != layer:
                continue
            ps = parts_for(slot, kind)
            skin.alpha_composite(paint(ps, uv, size))
            shine = [{**p, "cubes": [{**c, "mat": (lambda q, c=c: colour(c["mname"], q) if glows(c["mname"], q) else None)} for c in p["cubes"]]}
                     for p in ps]
            glow.alpha_composite(paint(shine, uv, size))
        out[layer] = (uv, skin, glow)
    return out


# ---------------------------------------------------------------- preview: the models on a mannequin, from four sides
def quads(ps, uv, skin, glow):
    for p in ps:
        R, t = world(ps, p["name"])
        for c in p["cubes"]:
            u, v = uv[c["key"]]
            x0, y0, z0, w, hh, d = c["box"]
            for face, tx, ty, x, y, z, *_ in face_texels(u, v, x0, y0, z0, w, hh, d, 1):
                col = skin.getpixel((tx, ty))
                if not col[3]:
                    continue
                a, b = {"top": ((1, 0, 0), (0, 0, 1)), "bottom": ((1, 0, 0), (0, 0, 1)), "left": ((0, 1, 0), (0, 0, 1)),
                        "right": ((0, 1, 0), (0, 0, 1)), "front": ((1, 0, 0), (0, 1, 0)), "back": ((1, 0, 0), (0, 1, 0))}[face]
                corners = [[X + A + B for X, A, B in zip((x, y, z), (a[k] * s / 2 for k in range(3)), (b[k] * r / 2 for k in range(3)))]
                           for s, r in ((-1, -1), (1, -1), (1, 1), (-1, 1))]
                pts = [[m + o for m, o in zip(mv(R, corner), t)] for corner in corners]
                normal = mv(R, {"top": (0, -1, 0), "bottom": (0, 1, 0), "right": (-1, 0, 0), "left": (1, 0, 0), "front": (0, 0, -1),
                                "back": (0, 0, 1)}[face])
                yield pts, normal, col, glow.getpixel((tx, ty))[3] > 0


def mannequin():
    boxes = {"head": (-4, -8, -4, 8, 8, 8), "body": (-4, 0, -2, 8, 12, 4), "right_arm": (-3, -2, -2, 4, 12, 4),
             "left_arm": (-1, -2, -2, 4, 12, 4), "right_leg": (-2, 0, -2, 4, 12, 4), "left_leg": (-2, 0, -2, 4, 12, 4)}
    for name, (x0, y0, z0, w, hh, d) in boxes.items():
        R, t = world([dict(name=name, parent=None, pivot=PIVOTS[name], rot=(0, 0, 0), cubes=[])], name)
        for face, tx, ty, x, y, z, *_ in face_texels(0, 0, x0, y0, z0, w, hh, d, 1):
            axes = {"top": (0, 2), "bottom": (0, 2), "left": (1, 2), "right": (1, 2), "front": (0, 1), "back": (0, 1)}[face]
            pts = []
            for s, r in ((-1, -1), (1, -1), (1, 1), (-1, 1)):
                corner = [x, y, z]
                corner[axes[0]] += s / 2
                corner[axes[1]] += r / 2
                pts.append([m + o for m, o in zip(mv(R, corner), t)])
            normal = {"top": (0, -1, 0), "bottom": (0, 1, 0), "right": (-1, 0, 0), "left": (1, 0, 0), "front": (0, 0, -1), "back": (0, 0, 1)}[face]
            yield pts, normal, (150, 118, 96, 255), False


def render(kind, atlas, yaw, scale=13, size=(430, 640)):
    tilt = 0.16
    img = Image.new("RGBA", size, (58, 22, 16, 255))
    d = ImageDraw.Draw(img)
    polys = list(mannequin())
    for slot in MODELS:
        uv, skin, glow = atlas[SLOTS[slot]]
        polys += list(quads(parts_for(slot, kind), uv, skin, glow))

    def view(p):
        x, y, z = p[0] * math.cos(yaw) - p[2] * math.sin(yaw), p[1], p[0] * math.sin(yaw) + p[2] * math.cos(yaw)
        return x, y * math.cos(tilt) + z * math.sin(tilt), z * math.cos(tilt) - y * math.sin(tilt)

    drawn = []
    for pts, normal, col, shines in polys:
        n = view(normal)
        if n[2] > 0.02:  # facing away (the viewer looks down +z)
            continue
        v = [view(p) for p in pts]
        light = 1.0 if shines else max(0.45, min(1.25, 0.78 - 0.34 * n[2] - 0.3 * n[1] - 0.12 * n[0]))
        drawn.append((sum(p[2] for p in v) / 4, [(size[0] / 2 - p[0] * -scale, 225 + p[1] * scale) for p in v],
                      tuple(min(255, int(c * light)) for c in col[:3])))
    for _, pts, col in sorted(drawn, key=lambda q: -q[0]):
        d.polygon(pts, fill=col, outline=col)
    return img


def preview(path):
    views = (("framifrån", 0.0), ("snett framifrån", 0.65), ("från sidan", math.pi / 2), ("snett bakifrån", math.pi - 0.65))
    out = Image.new("RGBA", (430 * len(views), 1280), (20, 20, 24, 255))
    for row, kind in enumerate(("umbrite", "sunless")):
        atlas = sheets(kind)
        for i, (label, yaw) in enumerate(views):
            cell = render(kind, atlas, yaw)
            ImageDraw.Draw(cell).text((12, 10), f"{'Umbrite' if kind == 'umbrite' else 'Sunless (unik)'}, {label}", fill=(255, 235, 210, 255))
            out.paste(cell, (430 * i, 640 * row))
    out.save(path)


def build():
    for kind in ("umbrite", "sunless"):
        for layer, (uv, skin, glow) in sheets(kind).items():
            for folder, image in ((f"equipment/{layer}", skin), (f"armor_glow/{layer}", glow)):
                path = ASSETS / "textures/entity" / folder / f"{kind}.png"
                path.parent.mkdir(parents=True, exist_ok=True)
                image.save(path)
    methods = []
    for slot, layer in SLOTS.items():
        every = [p for s, m in MODELS.items() if SLOTS[s] == layer for p in m.parts]
        uv = pack(every, *SIZE[layer])
        for kind in ("umbrite", "sunless"):
            methods.append(java_method(f"{kind}{slot.title()}", parts_for(slot, kind), uv, SIZE[layer]))
    write_java(JAVA, "com.mechanical.client", "RiftArmorGeometry", "scripts/gen_umbrite_armor_model.py", methods)


if __name__ == "__main__":
    if "--preview" in sys.argv:
        preview(sys.argv[sys.argv.index("--preview") + 1])
    else:
        build()
    print("rift armour: " + ", ".join(f"{s} {sum(len(p['cubes']) for p in m.parts)} boxes" for s, m in MODELS.items()))
