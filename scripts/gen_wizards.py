"""The Wizard (people/Wizard.java, people/Wizards.java): a wandering robed mage, six robe colours. Writes:
- client/people/WizardGeometry.java: the boxes (long robe in two flared pieces, pointed hat bent back in four pieces,
  long beard, big nose, staff with a glowing orb held in the right hand)
- textures/entity/wizard/<variant>.png and <variant>_glow.png (the orb, the runes on the hem and the star on the hat)
- spawn egg texture and models, spawn modifier, lang
Run after gen_folklore_textures (needs its tomte egg), any time before gen_block_items / gen_advancements.
Run: python scripts/gen_wizards.py            (add --preview <dir> for five-side pictures of each variant)
"""
import json
import sys
from pathlib import Path

from PIL import Image

from box_paint import Model, h, java_method, lerp, lit, pack, paint, shade, write_java

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
A, D = RES / "assets/mechanical", RES / "data"
TEX = A / "textures"
M = "mechanical:"

# keep in step with people/Wizard.java VARIANTS
# robe, mantle (shoulder cape), hair and beard, skin, glow (orb, runes)
VARIANTS = {
    "grey":  dict(robe=(120, 124, 132), mantle=(92, 96, 106), hair=(176, 178, 182), skin=(226, 186, 156), glow=(140, 220, 255), trim=(70, 72, 82)),
    "white": dict(robe=(226, 228, 232), mantle=(190, 196, 208), hair=(246, 246, 248), skin=(232, 194, 164), glow=(255, 226, 130), trim=(196, 160, 70)),
    "blue":  dict(robe=(52, 84, 170), mantle=(34, 54, 124), hair=(70, 70, 82), skin=(206, 160, 124), glow=(120, 190, 255), trim=(214, 190, 96)),
    "brown": dict(robe=(120, 88, 56), mantle=(86, 110, 58), hair=(138, 96, 56), skin=(224, 178, 146), glow=(170, 255, 120), trim=(70, 52, 34)),
    "red":   dict(robe=(168, 44, 40), mantle=(110, 26, 30), hair=(186, 84, 44), skin=(190, 142, 110), glow=(255, 160, 60), trim=(230, 190, 80)),
    "green": dict(robe=(52, 120, 72), mantle=(34, 82, 52), hair=(186, 188, 176), skin=(228, 190, 160), glow=(190, 255, 130), trim=(190, 170, 90)),
}
WOOD, WOOD_DARK, GOLD = (112, 80, 48), (74, 52, 32), (222, 184, 70)


def save(img, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path)


def painter(v):
    robe, mantle, hair, skin, glow, trim = (v[k] for k in ("robe", "mantle", "hair", "skin", "glow", "trim"))

    def noise(q, salt, amt=0.08):
        return 1.0 + (h(q.tx, q.ty, salt) - 0.5) * 2 * amt

    def fold(q):
        return 0.88 if q.i % 3 == 0 and q.face not in ("top", "bottom") else 1.0

    def cloth(c, q, salt=1):
        return tuple(round(x) for x in shade(c, fold(q) * noise(q, salt)))

    def material(m, q):
        """(rgba or None, glows)."""
        side = q.face not in ("top", "bottom")
        if m == "robe":
            return cloth(robe, q), False
        if m == "hem":
            if side and q.j == q.fh - 1:
                return trim, False
            if side and q.j == q.fh - 3 and q.i % 2 == 0:
                return trim, False
            # a glowing rune on every other fold of the hem's front and sides
            if side and q.fh - 6 <= q.j <= q.fh - 4 and q.i % 3 == 1 and q.face in ("front", "left", "right"):
                return glow, True
            return cloth(shade(robe, 0.9), q, 2), False
        if m == "mantle":
            if side and q.j == q.fh - 1:
                return trim, False
            return cloth(mantle, q, 3), False
        if m == "sleeve":
            return cloth(robe, q, 4), False
        if m == "cuff":
            if side and q.j == q.fh - 1:
                return trim, False
            return cloth(mantle, q, 5), False
        if m == "hand":
            return tuple(round(x) for x in shade(skin, noise(q, 6, 0.04))), False
        if m == "belt":
            if q.face == "front" and abs(q.i - (q.fw - 1) / 2) < 1.1:
                return (GOLD if q.j == 0 or q.j == q.fh - 1 or abs(q.i - (q.fw - 1) / 2) > 0.6 else WOOD_DARK), False  # the buckle
            return tuple(round(x) for x in shade(WOOD_DARK, noise(q, 7))), False
        if m == "boot":
            return tuple(round(x) for x in shade(WOOD_DARK, noise(q, 8) * (0.8 if q.face == "bottom" else 1.0))), False
        if m == "hat":
            c = cloth(robe, q, 9)
            if side and q.j == q.fh - 1:
                return tuple(round(x) for x in shade(mantle, 0.9)), False  # a band round the crown
            return c, False
        if m == "hatstar":
            return glow, True
        if m == "brim":
            c = shade(robe, 0.85 if q.face == "bottom" else 1.0)
            if side and q.j == 0:
                c = shade(c, 0.88)
            return tuple(round(x) for x in shade(c, noise(q, 10))), False
        if m == "face":
            if q.face == "front":
                brow, eyes = shade(hair, 0.85), (46, 70, 110)
                if q.j == 3 and (1 <= q.i <= 2 or 5 <= q.i <= 6):
                    return brow, False  # bushy brows
                if q.j == 4 and q.i in (1, 6):
                    return (240, 240, 240), False
                if q.j == 4 and q.i in (2, 5):
                    return eyes, False
                if q.j == 5 and q.i in (2, 5):
                    return shade(skin, 0.86), False  # bags under the eyes
                if q.j >= 5 and q.i in (0, 7):
                    return hair, False  # sideburns
                return tuple(round(x) for x in shade(skin, noise(q, 11, 0.04))), False
            if side:
                return hair if q.j >= 2 and q.i in (0, q.fw - 1) else tuple(round(x) for x in shade(skin, noise(q, 12, 0.04))), False
            return tuple(round(x) for x in shade(hair, noise(q, 13))), False
        if m == "nose":
            return tuple(round(x) for x in shade(skin, 0.94 if q.face == "front" else 0.82)), False
        if m == "hair":
            return tuple(round(x) for x in shade(hair, noise(q, 14, 0.07) * (0.9 if q.i % 2 else 1.0))), False
        if m == "beard":
            c = shade(hair, noise(q, 15, 0.07) * (0.88 if q.i % 2 else 1.0))
            if q.face == "front" and q.j == 0:
                c = shade(hair, 0.78)  # the moustache
            return tuple(round(x) for x in c), False
        if m == "pole":
            return tuple(round(x) for x in shade(WOOD, noise(q, 16, 0.1) * (0.85 if q.i % 2 else 1.0))), False
        if m == "knot":
            return tuple(round(x) for x in shade(WOOD_DARK, noise(q, 17))), False
        if m == "orb":
            d = abs(q.i - (q.fw - 1) / 2) + abs(q.j - (q.fh - 1) / 2)
            return (tuple(round(x) for x in lerp(glow, (255, 255, 255), 0.7 if d < 1 else 0.25))), True
        raise KeyError(m)

    def skin_paint(m, q):
        c, _ = material(m, q)
        return lit(c, q, -20.0, 24.0, 0.18) if m not in ("orb", "hatstar") else c

    def glow_paint(m, q):
        c, glows = material(m, q)
        return tuple(c[:3]) + (255,) if glows else None

    return skin_paint, glow_paint


def build_model(colour):
    m = Model("wizard", (128, 128), 1, colour)
    m.part("body", None, (0, 0, 0))
    m.box("body", "robe", -4, 0, -2, 8, 12, 4)
    m.box("body", "belt", -4.5, 8, -2.5, 9, 2, 5)
    m.box("body", "mantle", -5, -0.5, -3, 10, 3, 6)
    # the robe flares to the ground in two pieces that sway
    m.part("skirt1", "body", (0, 10, 0))
    m.box("skirt1", "robe", -5, 0, -3, 10, 7, 6)
    m.part("skirt2", "skirt1", (0, 7, 0))
    m.box("skirt2", "hem", -5.5, 0, -3.5, 11, 7, 7)
    for name, x in (("right_leg", -2), ("left_leg", 2)):
        m.part(name, "body", (x, 21, 0))
        m.box(name, "boot", -1.5, 0, -5, 3, 3, 4, key="boot")

    m.part("head", "body", (0, 0, 0))
    m.box("head", "face", -4, -8, -4, 8, 8, 8)
    m.box("head", "nose", -1, -4, -5, 2, 3, 1)
    m.box("head", "hair", -5, -6, -3, 1, 9, 8)        # long hair down both sides and behind
    m.box("head", "hair", 4, -6, -3, 1, 9, 8)
    m.box("head", "hair", -4, -6, 4, 8, 10, 1)
    m.box("head", "beard", -3, -3, -5, 6, 6, 2)       # the long beard in three tiers
    m.box("head", "beard", -2, 3, -4.5, 4, 5, 1)
    m.box("head", "beard", -1, 8, -4.5, 2, 3, 1)
    m.part("hat", "head", (0, -8, 0))
    m.box("hat", "brim", -6, -1, -6, 12, 1, 12)
    m.box("hat", "hat", -4.5, -4, -4.5, 9, 3, 9)
    m.box("hat", "hatstar", -0.5, -3, -4.6, 1, 1, 1)
    m.part("hat2", "hat", (0, -4, 0), (-0.12, 0, 0))
    m.box("hat2", "hat", -3, -4, -3, 6, 4, 6)
    m.part("hat3", "hat2", (0, -4, 0), (-0.3, 0, 0))
    m.box("hat3", "hat", -2, -4, -2, 4, 4, 4)
    m.part("hat4", "hat3", (0, -4, 0), (-0.55, 0, 0))
    m.box("hat4", "hat", -1, -4, -1, 2, 4, 2)

    for name, side in (("right_arm", -1), ("left_arm", 1)):
        m.part(name, "body", (5.5 * side, 2, 0))
        m.limb(name, side, (-3, -2, -2, 4, 8, 4), (-3.5, 6, -2.5, 5, 4, 5), (-2.5, 10, -1.5, 3, 2, 3), mat=["sleeve", "cuff", "hand"])
    # the staff, held upright in the right hand (pivot in the hand); the orb glows
    m.part("staff", "right_arm", (-1, 11, 0))
    m.box("staff", "pole", -0.5, -26, -0.5, 1, 37, 1)
    m.box("staff", "knot", -1, -27, -1, 2, 3, 2)
    m.box("staff", "orb", -1.5, -31, -1.5, 3, 3, 3)
    m.box("staff", "knot", -2.5, -30, -0.5, 1, 3, 1, key="claw.r")
    m.box("staff", "knot", 1.5, -30, -0.5, 1, 3, 1, key="claw.l")
    m.box("staff", "knot", -0.5, -30, -2.5, 1, 3, 1, key="claw.f")
    m.box("staff", "knot", -0.5, -30, 1.5, 1, 3, 1, key="claw.b")
    return m


def wizards(preview_dir=None):
    uv = None
    for name, v in VARIANTS.items():
        skin_paint, glow_paint = painter(v)
        images = {}
        for suffix, colour in (("", skin_paint), ("_glow", glow_paint)):
            m = build_model(colour)
            if uv is None:
                uv = pack(m.parts, 128, 128)
                write_java(ROOT / "src/main/java/com/mechanical/client/people/WizardGeometry.java", "com.mechanical.client.people",
                           "WizardGeometry", "scripts/gen_wizards.py", [java_method("wizard", m.parts, uv, m.size)])
            img = paint(m.parts, uv, m.size)
            images[suffix] = img
            save(img, TEX / f"entity/wizard/{name}{suffix}.png")
        if preview_dir:
            from model_preview import preview
            preview(build_model(skin_paint), uv, (128, 128), images[""], images["_glow"], Path(preview_dir) / f"wizard_{name}.png", title=f"Wizard {name}")


# ---------------------------------------------------------------- the town Wizard: a villager in wizard's clothes
# (people/TownWizard.java, client/village/TownWizardRenderer.java). The villager model draws the body, long robe, sleeves and a
# round brim from overlays painted to the villager layout (OVERLAY below); what the villager has no box for, the pointed hat's
# cone, the beard and the staff with its orb, is a small model of its own (EXTRAS), the staff held in the right hand.
OUT = TEX / "entity/town"


def faces(u, v, w, hh, d):
    return [("top", u + d, v, w, d), ("bottom", u + d + w, v, w, d), ("right", u, v + d, d, hh), ("front", u + d, v + d, w, hh),
            ("left", u + d + w, v + d, d, hh), ("back", u + d + w + d, v + d, w, hh)]


def overlay(v):
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    px = img.load()
    robe, mantle, hair, trim = v["robe"], v["mantle"], v["hair"], v["trim"]

    def paint(u, vv, w, hh, d, f):
        for name, x0, y0, fw, fh in faces(u, vv, w, hh, d):
            for x in range(fw):
                for y in range(fh):
                    c = f(name, x, y, fw, fh)
                    if c is not None:
                        px[x0 + x, y0 + y] = (*c, 255)

    def cloth(c, x, y):
        t = h(x, y, 21)
        return shade(c, 0.86 if (x * 3 + y * 5) % 11 == 0 else (1.08 if (x * 5 + y * 7) % 13 == 0 else 1.0) * (0.97 + 0.06 * t))

    paint(44, 22, 4, 8, 4, lambda n, x, y, fw, fh: cloth(robe, x, y))                                   # upper arms
    paint(40, 38, 8, 4, 4, lambda n, x, y, fw, fh: cloth(mantle, x, y) if n != "bottom" else shade(mantle, 0.8))   # forearms and cuffs
    for x in range(48, 52):
        for y in range(38, 42):
            px[x, y] = (*shade(mantle, 0.8), 255)
    paint(0, 22, 4, 12, 4, lambda n, x, y, fw, fh: shade(WOOD_DARK, 0.9) if n == "bottom" or (n != "top" and y >= 9) else cloth(robe, x, y))
    paint(16, 20, 8, 12, 6, lambda n, x, y, fw, fh: cloth(robe, x, y))

    def long_robe(n, x, y, fw, fh):
        if n == "top":
            return cloth(mantle, x, y)  # the shoulder cape
        if n == "bottom":
            return shade(robe, 0.7)
        if y <= 2 and n != "bottom":
            return cloth(mantle, x, y)
        if y == 11 or y == 12 and n == "front":
            return WOOD_DARK if not (n == "front" and x in (3, 4)) else GOLD  # the belt and its buckle
        if y >= fh - 1:
            return trim
        if y == fh - 3 and x % 2 == 0:
            return trim
        return cloth(shade(robe, 0.95), x, y)
    paint(0, 38, 8, 20, 6, long_robe)
    # the crown under the pointed hat, and the round brim
    paint(32, 0, 8, 10, 8, lambda n, x, y, fw, fh: cloth(robe, x, y) if n != "bottom" else None if y else None)
    for i in range(16):
        for j in range(16):
            dx, dy = i - 7.5, j - 7.5
            if dx * dx + dy * dy > 64:
                continue
            edge = dx * dx + dy * dy > 49
            px[31 + i, 48 + j] = (*shade(robe, 0.8 if edge else 1.0), 255)
            if 48 + i < 64:
                px[48 + i, 48 + j] = (*shade(robe, 0.7), 255)
    # an old man's face: bushy brows (the unibrow row is 13), and hair low round the back and sides of the head
    for x in range(9, 15):
        px[x, 13] = (*shade(hair, 0.9 if x % 2 else 0.75), 255)
    for x in (9, 10, 13, 14):
        px[x, 12] = (*shade(hair, 0.8), 255)
    for u0, skip in ((0, (6, 7)), (16, (0, 1)), (24, ())):
        for x in range(8):
            if x in skip:
                continue
            for y in range(1, 10):
                if y < 3 and (x * 5 + y) % 3 == 0:
                    continue
                px[u0 + x, 8 + y] = (*shade(hair, 0.85 + 0.15 * ((x * 3 + y) % 3) / 2), 255)
    return img


def town_extras(colour):
    m = Model("town_wizard", (128, 128), 1, colour)
    m.part("head", None, (0, 0, 0))
    m.part("hat", "head", (0, -10.5, 0))
    m.part("hat2", "hat", (0, 0, 0), (-0.12, 0, 0))
    m.box("hat2", "hat", -3, -4, -3, 6, 4, 6)
    m.part("hat3", "hat2", (0, -4, 0), (-0.3, 0, 0))
    m.box("hat3", "hat", -2, -4, -2, 4, 4, 4)
    m.part("hat4", "hat3", (0, -4, 0), (-0.55, 0, 0))
    m.box("hat4", "hat", -1, -4, -1, 2, 4, 2)
    m.box("hat", "hatstar", -0.5, 0.5, -4.6, 1, 1, 1)
    m.box("head", "beard", -3, 1, -5, 6, 5, 2)            # under the nose, in three tiers
    m.box("head", "beard", -2, 6, -4.5, 4, 5, 1)
    m.box("head", "beard", -1, 11, -4.5, 2, 3, 1)
    m.part("staff", None, (-1, 10.5, 0))                  # moved to the right hand by the renderer
    m.box("staff", "pole", -0.5, -26, -0.5, 1, 37, 1)
    m.box("staff", "knot", -1, -27, -1, 2, 3, 2)
    m.box("staff", "orb", -1.5, -31, -1.5, 3, 3, 3)
    for k, (x, z) in {"r": (-2.5, -0.5), "l": (1.5, -0.5), "f": (-0.5, -2.5), "b": (-0.5, 1.5)}.items():
        m.box("staff", "knot", x, -30, z, 1, 3, 1, key="claw." + k)
    return m


def town_wizards():
    uv = None
    for name, v in VARIANTS.items():
        OUT.mkdir(parents=True, exist_ok=True)
        overlay(v).save(OUT / f"wizard_{name}.png")
        skin_paint, glow_paint = painter(v)
        for suffix, colour in (("", skin_paint), ("_glow", glow_paint)):
            m = town_extras(colour)
            if uv is None:
                uv = pack(m.parts, 128, 128)
                write_java(ROOT / "src/main/java/com/mechanical/client/village/TownWizardGeometry.java", "com.mechanical.client.village",
                           "TownWizardGeometry", "scripts/gen_wizards.py", [java_method("extras", m.parts, uv, m.size)])
            paint(m.parts, uv, m.size).save(OUT / f"wizard_{name}_extras{suffix}.png")


def egg():
    """The Tomte egg recoloured: indigo shell, silver-blue light, gold stars."""
    src = Image.open(TEX / "item/tomte_spawn_egg.png").convert("RGBA")
    out = src.copy()
    for y in range(src.height):
        for x in range(src.width):
            r, g, b, a = src.getpixel((x, y))
            if a == 0:
                continue
            t = (0.299 * r + 0.587 * g + 0.114 * b) / 255
            c = lerp((28, 30, 84), (150, 190, 255), t)
            if h(x, y, 77) > 0.9:
                c = (255, 230, 120)
            out.putpixel((x, y), (*c, a))
    save(out, TEX / "item/wizard_spawn_egg.png")


def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


def data():
    write(A / "models/item/wizard_spawn_egg.json", {"parent": "minecraft:item/generated", "textures": {"layer0": M + "item/wizard_spawn_egg"}})
    write(A / "items/wizard_spawn_egg.json", {"model": {"type": "minecraft:model", "model": M + "item/wizard_spawn_egg"}})
    # rare, alone: one at a time, at chunk generation (creature spawns), in every kind of land but the desert
    write(D / "mechanical/neoforge/biome_modifier/add_wizard.json", {"type": "neoforge:add_spawns", "biomes": [
        "minecraft:plains", "minecraft:sunflower_plains", "minecraft:meadow", "minecraft:forest", "minecraft:flower_forest",
        "minecraft:birch_forest", "minecraft:dark_forest", "minecraft:taiga", "minecraft:old_growth_pine_taiga", "minecraft:snowy_plains",
        "minecraft:windswept_hills", "minecraft:savanna", "minecraft:cherry_grove", "minecraft:swamp", "minecraft:grove", M + "deciduous_forest"],
        "spawners": [{"type": M + "wizard", "weight": 1, "count": {"type": "minecraft:uniform", "min_inclusive": 1, "max_inclusive": 1}}]})
    path = A / "lang/en_us.json"
    lang = json.loads(path.read_text(encoding="utf-8"))
    lang.update({
        "entity.mechanical.wizard": "Wizard",
        "entity.mechanical.town_wizard": "Town Wizard",
        "item.mechanical.wizard_spawn_egg": "Wizard Spawn Egg",
        "tribe.mechanical.wizards": "Wizard Order",
        "talk.mechanical.wizard.greet.0": "Well met, traveller. The road is long and the stars are patient. Is there something you need?",
        "talk.mechanical.wizard.greet.1": "Hm? Oh. You. Do not stand so near the staff, it has opinions. What is it?",
        "talk.mechanical.wizard.greet.2": "A wise wanderer asks before he walks into the dark. I sell what little magic the world has left.",
        "talk.mechanical.wizard.refuse": "Not now. I have enemies to deal with, or you have wronged the Order. Either way, go.",
        "gui.mechanical.tribe_dialog.teleport": "Take me home",
        "gui.mechanical.tribe_dialog.guild": "Mage Guild",
        "talk.mechanical.wizard.not_worthy": "You are not worthy.",
        "message.mechanical.wizard.cooldown": "The wizard cannot carry you again for %s more minutes",
        "message.mechanical.wizard.no_home": "You have no tribe land to be carried to",
        "message.mechanical.wizard_quest.done": "The Order is pleased: %s is done.",
        "talk.mechanical.wizard.mood.hostile": "The Order has no use for you.",
        "talk.mechanical.wizard.mood.unfriendly": "The Order remembers you, and not kindly.",
        "talk.mechanical.wizard.mood.neutral": "A stranger. The Order is curious, as it is of all things.",
        "talk.mechanical.wizard.mood.friendly": "Ah, a friend of the Order.",
        "talk.mechanical.wizard.mood.honoured": "Welcome, brother of the Order. The stars speak well of you.",
        "talk.mechanical.wizard.quest.first": "Gather magic for the Order, and we shall see what you are worth. First: %s.",
        "talk.mechanical.wizard.quest.next": "One task is behind you. The next is %s.",
        "talk.mechanical.wizard.quest.progress": "Your task is not over: %s.",
        "talk.mechanical.wizard.quest.ready": "You have what I asked for. Hand it over: %s.",
        "talk.mechanical.wizard.quest.finished": "The Order asks no more of you. Few bring so much.",
        "talk.mechanical.wizard.quest.closed": "The Order's tasks are closed to you.",
        "gui.mechanical.wizard_quests.hand_in": "Hand in",
        "gui.mechanical.wizard_quests.standing": "Wizard Order: %s (%s)",
        "gui.mechanical.wizard_quests.hidden": "A task yet to come",
        "gui.mechanical.wizard_quests.closed": "\"The Order has turned from you.\"",
        "gui.mechanical.wizard_quests.all_done": "\"Every task is done. The Order knows your name.\"",
        "gui.mechanical.wizard_quests.bring": "Bring",
        "gui.mechanical.wizard_quests.reward": "Reward",
        "gui.mechanical.wizard_quests.reward_later": "Not yet known",
        "gui.mechanical.wizard_quests.task": "Task",
        "gui.mechanical.wizard_quests.number": "TASK %s OF %s",
        "gui.mechanical.wizard_quests.in_progress": "In progress",
        "gui.mechanical.wizard_quests.completed": "Completed",
        "gui.mechanical.wizard_quests.received": "✔ Received",
        "gui.mechanical.wizard_quests.line": "THE ORDER'S TASKS",
        "gui.mechanical.wizard_quests.done_title": "Brother of the Order",
        "gui.mechanical.wizard_quests.closed_title": "The Order Turns Away",
        "gui.mechanical.wizard_quests.gifts": "Gifts of the Order",
        "gui.mechanical.wizard_quests.no_gifts": "None yet",
    })
    lang.update({
        "quest.mechanical.wizard.dust": "Arcane Dust",
        "quest.mechanical.wizard.dust.story": "The Order's work begins with dust. Sweep up twelve pinches of it, wherever it settles.",
        "quest.mechanical.wizard.shards": "Starfall Shards",
        "quest.mechanical.wizard.shards.story": "Stars fall, and what they leave behind is ours. Bring eight shards.",
        "quest.mechanical.wizard.eye": "A Seer's Eye",
        "quest.mechanical.wizard.eye.story": "A gem that looks back. Bring one, and you will see why we prize it.",
        "quest.mechanical.wizard.flame": "Two Runes of Flame",
        "quest.mechanical.wizard.flame.story": "Fire written in stone. Bring two Runes of Flame, and mind your fingers.",
        "quest.mechanical.wizard.runed": "Runed Shards",
        "quest.mechanical.wizard.runed.story": "The deep places keep the old runes. Bring three Runed Shards from the Rift.",
    })
    path.write_text(json.dumps(lang, indent=2, ensure_ascii=True) + "\n", encoding="utf-8")


if __name__ == "__main__":
    wizards(sys.argv[sys.argv.index("--preview") + 1] if "--preview" in sys.argv else None)
    town_wizards()
    egg()
    data()
    print("wizards ok")
