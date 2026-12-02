"""Caplings (people/Capling.java, people/Caplings.java; docs/caplings-and-wizards-plan.md phases 1 and 2). Writes:
- client/people/CaplingGeometry.java: the Capling's boxes, which the skins are painted for
- textures/entity/capling_<0-5>.png + capling_<0-5>_glow.png: six cap colours (cap edge, spots and eye sparks glow)
- textures: Spore Cap (block cross + item) and the Capling spawn egg
- block/item models and blockstate, Spore Cap loot table, biome modifier (forest groups of 3 to 5), lang
Generator order: any time before gen_block_items / gen_advancements (after gen_birds, whose lang it only adds to).
Run: python scripts/gen_caplings.py            (add --preview <dir> for five-side pictures of each cap colour)
"""
import json
import sys
from pathlib import Path

from PIL import Image

from box_paint import Model, java_method, lerp, lit, pack, paint, write_java

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
A, D = RES / "assets/mechanical", RES / "data"
TEX = A / "textures"
M = "mechanical:"

# cap colours: (base, light, dark, spots, glow) -- Capling.VARIANTS of them
CAPS = [
    ((206, 40, 44), (240, 90, 72), (136, 20, 36), (255, 244, 220), (255, 170, 120)),   # fly agaric red
    ((52, 104, 224), (104, 164, 255), (28, 56, 150), (255, 248, 210), (130, 222, 255)),  # blue
    ((240, 176, 30), (255, 216, 84), (186, 116, 16), (255, 248, 226), (255, 240, 120)),  # golden
    ((142, 62, 204), (192, 114, 242), (82, 30, 140), (255, 228, 124), (232, 152, 255)),  # violet
    ((36, 168, 118), (94, 222, 160), (18, 100, 76), (252, 252, 204), (140, 255, 202)),   # green
    ((232, 90, 160), (255, 152, 204), (168, 44, 108), (255, 250, 244), (255, 192, 232)),  # pink
]
SKIN, SKIN_D, BLUSH = (248, 216, 178), (214, 170, 130), (240, 140, 140)
TUNIC, TUNIC_D, TROUSERS, BOOT, BELT, GOLD = (92, 134, 70), (62, 98, 52), (104, 72, 46), (62, 42, 30), (84, 56, 32), (240, 200, 70)
DARK = (34, 24, 44)
PACK, PACK_D, PACK_L = (150, 98, 56), (104, 64, 36), (186, 130, 80)  # the little leather backpack
STICK, STICK_D = (132, 96, 58), (88, 60, 36)
# foraged mushrooms poking out of the pack: (cap, cap dark, stem)
SHROOMS = {"porcini": ((150, 92, 52), (106, 62, 34), (236, 222, 190)), "chanterelle": ((246, 170, 46), (206, 124, 26), (250, 206, 110)),
           "agaric": ((214, 46, 40), (150, 24, 30), (244, 234, 214))}


def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


def hsh(*v):
    n = 0
    for x in v:
        n = (n * 374761393 + int(x) * 668265263 + 1442695041) & 0xFFFFFFFF
        n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) % 1000) / 1000.0


def spot(q):
    """True on a 2 x 2 spot in a 3 x 3 grid laid over the cap, in model space so spots run on across the boxes."""
    if q.face in ("top", "bottom"):
        u, v = int(q.X + 40), int(q.Z + 40)
    else:
        u, v = int((q.X if q.face in ("front", "back") else q.Z * 1.5 + 7 * (q.face == "left")) + 40), int(q.Y + 40)
    return hsh(u // 3, v // 3, 5) < 0.6 and u % 3 < 2 and v % 3 < 2


def painter(cap):
    base, light, dark, spots, glow = cap

    def material(m, q):
        """(rgba or None, glow): glow is True (full), a number (soft alpha) or False."""
        side = q.face not in ("top", "bottom")
        if m.startswith("cap"):
            if q.face == "bottom" and m == "cap_brim":  # the gills under the brim
                return ((*lerp((246, 228, 214), dark, 0.25 + 0.3 * (q.i % 2)), 255) if q.fw > 2 else (*dark, 255)), False
            if side and m == "cap_brim" and q.j == q.fh - 1:
                return (*lerp(glow, light, 0.35), 255), True  # the glowing edge of the cap
            if spot(q):
                return (*spots, 255), 120
            c = lerp(base, light, 0.5 * (hsh(q.tx, q.ty, 3) - 0.3) + (0.3 if q.face == "top" else 0))
            if side and q.j == 0 and m != "cap_top":
                c = lerp(c, dark, 0.35)
            return (*c, 255), False
        if m == "face":
            if q.face == "front":
                a = q.i in (1, 5)
                if q.i in (1, 2, 5, 6) and q.j in (2, 3, 4):
                    hi = (q.i == 1 if q.i < 4 else q.i == 5)
                    if q.j == 2 and hi:
                        return (255, 255, 255, 255), True  # the spark in each eye
                    if q.j == 4 and hi:
                        return (*lerp(glow, (255, 255, 255), 0.2), 255), True
                    return (*DARK, 255), False
                if q.j >= 4 and q.i in (0, 7):
                    return (*BLUSH, 255), 60
                if q.j == 5 and q.i in (3, 4):
                    return (150, 60, 70, 255), False
                if q.j == 0:
                    return (*lerp(SKIN, dark, 0.35), 255), False  # shaded under the cap
            return (*[round(v * (0.94 + 0.08 * hsh(q.tx, q.ty, 6))) for v in SKIN], 255), False
        if m == "ear":
            return (*SKIN_D, 255), False
        if m == "tunic":
            if q.face != "top" and q.j == 0:
                return (*lerp(base, light, 0.3), 255), 90  # a collar in the cap colour
            if q.j == q.fh - 2:
                return ((*GOLD, 255), 50) if q.face == "front" and q.i in (2, 3) else ((*BELT, 255), False)
            if q.face in ("front", "top") and q.i in (1, q.fw - 2):
                return (*PACK_D, 255), False  # the backpack straps over the shoulders
            return (*lerp(TUNIC, TUNIC_D, 0.5 * hsh(q.tx, q.ty, 8) + (0.3 if q.i % 3 == 0 else 0)), 255), False
        if m == "pack":
            if q.face == "top" or q.j == 0:
                return (*PACK_L, 255), False  # the flap
            if q.face == "back" and q.i in (1, q.fw - 2) and q.j >= 1:
                return (*PACK_D, 255), False  # the two flap straps
            if q.face == "back" and q.i == q.fw // 2 and q.j == 2:
                return (*GOLD, 255), 40  # the buckle
            c = lerp(PACK, PACK_D, 0.45 * hsh(q.tx, q.ty, 11) + (0.25 if q.j == q.fh - 1 else 0))
            return (*c, 255), False
        if m == "stick":
            if q.face in ("top", "bottom"):
                return (*lerp(STICK, (200, 170, 120), 0.4), 255), False
            return (*(STICK_D if hsh(q.tx, q.ty, 12) < 0.22 else STICK), 255), False
        if m == "stick_knob":
            return (*lerp(STICK, STICK_D, 0.3 + 0.4 * hsh(q.tx, q.ty, 13)), 255), False
        if m.startswith("shroom_"):
            kind, part = m.split("_")[1], m.split("_")[2]
            cap_c, cap_d, stem = SHROOMS[kind]
            if part == "stem":
                return (*lerp(stem, (180, 160, 130), 0.25 * (q.j > 0)), 255), False
            if q.face == "bottom":
                return (*lerp(stem, cap_d, 0.4), 255), False
            if kind == "agaric" and q.face == "top" and (q.i + q.j) % 2 == 0 and q.i % 2 == 0:
                return (255, 248, 230, 255), False  # white flecks
            return (*(cap_c if q.face == "top" else cap_d), 255), False
        if m == "sleeve":
            if q.j == q.fh - 1:
                return (*SKIN, 255), False
            return (*lerp(TUNIC, TUNIC_D, 0.4 * hsh(q.tx, q.ty, 9)), 255), False
        if m == "leg":
            if q.j >= q.fh - 2:
                return (*BOOT, 255), False
            return (*lerp(TROUSERS, (70, 48, 30), 0.5 * hsh(q.tx, q.ty, 10)), 255), False
        raise KeyError(m)

    def skin(m, q):
        c, _ = material(m, q)
        return None if c is None else lit(c, q, 3.0, 24.0, 0.16)

    def glow_only(m, q):
        c, g = material(m, q)
        return None if c is None or g is False else tuple(c[:3]) + (255 if g is True else g,)

    return skin, glow_only


def build_model(colour):
    """Feet at y = 24 (vanilla), 21 units tall; the renderer scales it to about 0.65 block."""
    m = Model("capling", (64, 64), 1, colour)
    m.part("body", None, (0, 20, 0))
    m.box("body", "tunic", -3, -6, -2, 6, 6, 4)
    m.part("head", None, (0, 14, 0))
    m.box("head", "face", -4, -6, -4, 8, 6, 8)
    m.box("head", "ear", -5, -4, -1, 1, 2, 2)
    m.box("head", "ear", 4, -4, -1, 1, 2, 2)
    m.part("cap", "head", (0, -5, 0))
    m.box("cap", "cap_brim", -5, -2, -5, 10, 2, 10)  # a little over the head's width; the first cap (11 wide, 6 tall) was huge
    m.box("cap", "cap_dome", -4, -3, -4, 8, 1, 8)
    m.box("cap", "cap_top", -2, -4, -2, 4, 1, 4)
    # a little backpack with foraged mushrooms sticking out of it
    m.box("body", "pack", -2.5, -5.5, 2, 5, 4, 3)
    for name, pivot, rot, (sw, sh, cw) in (("shroom_porcini", (-1.3, -5.5, 4), (-0.55, 0, -0.35), (1, 3, 3)),
                                           ("shroom_chanterelle", (1.4, -5.5, 4.1), (-0.45, 0, 0.45), (1, 2, 2)),
                                           ("shroom_agaric", (0.1, -5.5, 3.8), (-0.8, 0, 0.05), (1, 4, 3))):
        m.part(name, "body", pivot, rot)
        m.box(name, name + "_stem", -sw / 2, -sh, -sw / 2, sw, sh, sw)
        m.box(name, name + "_cap", -cw / 2, -sh - 1, -cw / 2, cw, 1, cw)
    for name, side in (("right_arm", -1), ("left_arm", 1)):
        m.part(name, None, (4 * side, 15, 0))
        m.limb(name, side, (-1, -1, -1, 2, 5, 2), mat=["sleeve"])
    # a waist-high walking stick held in front of the right fist, its foot on the ground (9 below the shoulder pivot)
    m.box("right_arm", "stick", -0.5, 2, -2, 1, 7, 1, key="stick")
    m.box("right_arm", "stick_knob", -1, 0, -2.5, 2, 2, 2, key="stick_knob")
    for name, side in (("right_leg", -1), ("left_leg", 1)):
        m.part(name, None, (1.5 * side, 20, 0))
        m.limb(name, side, (-1.5, 0, -1.5, 3, 4, 3), mat=["leg"])
    return m


def entity(preview_dir=None):
    uv = None
    for v, cap in enumerate(CAPS):
        skin, glow_only = painter(cap)
        images = {}
        for suffix, colour in (("", skin), ("_glow", glow_only)):
            m = build_model(colour)
            if uv is None:
                uv = pack(m.parts, 64, 64)
                write_java(ROOT / "src/main/java/com/mechanical/client/people/CaplingGeometry.java", "com.mechanical.client.people",
                           "CaplingGeometry", "scripts/gen_caplings.py", [java_method("capling", m.parts, uv, m.size)])
            images[suffix] = paint(m.parts, uv, m.size)
            (TEX / "entity").mkdir(parents=True, exist_ok=True)
            images[suffix].save(TEX / f"entity/capling_{v}{suffix}.png")
        if preview_dir:
            from model_preview import preview
            preview(build_model(skin), uv, (64, 64), images[""], images["_glow"], Path(preview_dir) / f"capling_{v}.png", title=f"Capling {v}")


# ---------------------------------------------------------------- the Spore Cap and the egg

PAL = {"P": (150, 70, 212), "p": (200, 124, 246), "d": (92, 38, 140), "Y": (255, 226, 110), "s": (240, 228, 200), "S": (196, 180, 150),
       "g": (232, 184, 232), "G": (170, 120, 190), "t": (86, 150, 70)}
SPORE_CAP = [  # about vanilla mushroom size, standing on the bottom row (the first one filled the whole block)
    ".....dddddd.....",
    "....dPPYpPPd....",
    "...dPYYPPPYPd...",
    "...dPYPPpPPPd...",
    "...dPPPPPYYPd...",
    "...dgGgGgGgGd...",
    ".......sS.......",
    ".......sS.......",
    "......tsS.t.....",
    ".......sS.......",
    "....t..sS..t....",
]


def spore_cap_texture():
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(SPORE_CAP):
        assert len(row) == 16, row
        for x, ch in enumerate(row):
            if ch != ".":
                img.putpixel((x, y + 16 - len(SPORE_CAP)), (*PAL[ch], 255))
    img.save(TEX / "block/spore_cap.png")
    img.save(TEX / "item/spore_cap.png")


def egg_texture():
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    base, light, dark, spots, _ = CAPS[0]
    for y in range(16):
        for x in range(16):
            dx, dy = (x - 7.5) / 5.6, (y - 8.5) / 7.2
            d = dx * dx + dy * dy
            if d > 1:
                continue
            if d > 0.78:
                c = DARK
            elif y < 7 + int(hsh(x, 1) * 1):  # the red cap half
                c = lerp(base, light, 0.5 - dx * 0.4 - dy * 0.3)
            else:
                c = lerp((236, 214, 170), (190, 160, 120), 0.4 + dx * 0.3 + dy * 0.3)
            img.putpixel((x, y), (*c, 255))
    for sx, sy in ((5, 4), (9, 3), (8, 6), (5, 7)):
        for ox, oy in ((0, 0), (1, 0), (0, 1), (1, 1)):
            if img.getpixel((sx + ox, sy + oy))[3] and img.getpixel((sx + ox, sy + oy))[:3] != DARK:
                img.putpixel((sx + ox, sy + oy), (*spots, 255))
    img.save(TEX / "item/capling_spawn_egg.png")


def data():
    write(A / "models/block/spore_cap.json", {"parent": "minecraft:block/cross", "textures": {"cross": f"{M}block/spore_cap"}})
    write(A / "blockstates/spore_cap.json", {"variants": {"": {"model": f"{M}block/spore_cap"}}})
    for item in ("spore_cap", "capling_spawn_egg"):
        write(A / f"models/item/{item}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"{M}item/{item}"}})
        write(A / f"items/{item}.json", {"model": {"type": "minecraft:model", "model": f"{M}item/{item}"}})
    write(D / "mechanical/loot_table/blocks/spore_cap.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [
        {"type": "minecraft:item", "name": f"{M}spore_cap"}]}], "random_sequence": f"{M}blocks/spore_cap"})
    write(D / "mechanical/neoforge/biome_modifier/add_capling.json", {"type": "neoforge:add_spawns", "biomes": "#minecraft:is_forest",
        "spawners": [{"type": f"{M}capling", "weight": 6, "count": {"type": "minecraft:uniform", "min_inclusive": 1, "max_inclusive": 1}}]})


LANG = {
    "entity.mechanical.capling": "Capling",
    "item.mechanical.capling_spawn_egg": "Capling Spawn Egg",
    "block.mechanical.spore_cap": "Spore Cap",
    "item.mechanical.spore_cap": "Spore Cap",
    "tribe.mechanical.caplings": "Caplings",
    "talk.mechanical.capling.greet.0": "Hello, tall one! Careful where you step, we have planted things. Have you berries? Mushrooms? Anything round and sweet?",
    "talk.mechanical.capling.greet.1": "The forest is ours to watch and yours to walk through. We buy berries and fruit, and sell what grows under the trees.",
    "talk.mechanical.capling.greet.2": "Psst. Do not step on the purple ones. Do you want to trade?",
    "talk.mechanical.capling.refuse": "No. You hurt us. We will not trade with you. A flower would be a start.",
}


def lang():
    path = A / "lang/en_us.json"
    d = json.loads(path.read_text(encoding="utf-8"))
    d.update(LANG)
    path.write_text(json.dumps(d, indent=2, ensure_ascii=True) + "\n", encoding="utf-8")


if __name__ == "__main__":
    entity(sys.argv[sys.argv.index("--preview") + 1] if "--preview" in sys.argv else None)
    spore_cap_texture()
    egg_texture()
    data()
    lang()
    print("caplings ok")
