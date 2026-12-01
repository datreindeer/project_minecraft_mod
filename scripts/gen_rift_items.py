"""The Rift's items (TODO #19, rift/RiftItems.java, list for the loot tables in docs/rift-items.md): materials, four
gems (rough/cut/flawed/flawless, cut on the Lapidary Wheel, set in jewellery), the metal Umbrite, and the unique weapons,
staffs and the Sunless armour. Writes textures (drawn here; the Umbrite Ingot is the library's adamant ingot recoloured,
the worn armour layers are the Steel layers recoloured), models, item definitions, tags, recipes, lang and registry notes.
Generator order: after gen_gemstones.py and gen_metals.py, before gen_unlocks.py. Run: python scripts/gen_rift_items.py
"""
import json
from pathlib import Path

from PIL import Image

from gen_staffs import DISPLAY, box
from riftitem_art import CHAR, GEM_SHAPES, GOLD, IRON, SPRITES, UMBRITE, X, ramp, rgb

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
A, D = RES / "assets/mechanical", RES / "data"
TEX = A / "textures/item"
M = "mechanical:"


def w(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def save(path, frames, time):
    """A still, or a vertical strip of frames with its .mcmeta."""
    sheet = Image.new("RGBA", (frames[0].width, frames[0].height * len(frames)), (0, 0, 0, 0))
    for i, frame in enumerate(frames):
        sheet.paste(frame, (0, i * frame.height))
    sheet.save(path)
    meta = path.with_name(path.name + ".mcmeta")
    if len(frames) > 1:
        w(meta, {"animation": {"frametime": time}})
    else:
        meta.unlink(missing_ok=True)


GEMS = {"bleedstone": "Bleedstone", "duskglass": "Duskglass", "grave_onyx": "Grave Onyx", "eyestone": "Eyestone"}
assert set(GEMS) == set(GEM_SHAPES)

# ---------------------------------------------------------------- Umbrite
lib = Path.home() / "Documents/Minecraft Modding/item/adamant_ingot.png"
ingot_path = TEX / "umbrite_ingot.png"
if lib.exists():
    src = Image.open(lib).convert("RGBA")
    lums = sorted({sum(p[:3]) for p in src.get_flattened_data() if p[3]})
    ingot = Image.new("RGBA", src.size, (0, 0, 0, 0))
    for x in range(16):
        for y in range(16):
            p = src.getpixel((x, y))
            if p[3]:
                ingot.putpixel((x, y), UMBRITE[str(1 + min(4, lums.index(sum(p[:3])) * 5 // len(lums)))])
else:  # without the library the committed texture's first frame is the base
    ingot = Image.open(ingot_path).convert("RGBA").crop((0, 0, 16, 16))
SEAM = [(4, 10), (5, 9), (6, 9), (7, 8), (8, 8), (9, 7), (10, 7), (11, 6), (8, 9), (8, 10)]  # a vein of violet light
seams = []
for step in range(14):
    frame = ingot.copy()
    for i, at in enumerate(SEAM):
        if frame.getpixel(at)[3]:
            frame.putpixel(at, {0: X["V"], 1: X["v"], 2: UMBRITE["4"]}.get(abs(i - step), UMBRITE["2"]))
    seams.append(frame)
SPRITES["umbrite_ingot"] = (seams, 3)

# the Eyepiercer in the hand: vanilla's spear_in_hand layout, head top-left, shaft to bottom-right
hand = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
for t in range(9, 30):
    hand.putpixel((t, t), X["M" if t % 3 else "m"])
    hand.putpixel((t + 1, t), X["a"])
for t in (14, 15, 16, 17):  # grip wrap
    hand.putpixel((t, t), UMBRITE["4" if t % 2 else "3"])
    hand.putpixel((t + 1, t), UMBRITE["2"])
HALF = [0, 0, 2, 3, 4, 5, 5, 4, 3, 2, 1]  # the leaf blade's half width (in x - y) along the diagonal
for x in range(32):
    for y in range(32):
        t, k = (x + y + 1) // 2, x - y
        if t < len(HALF) and abs(k) <= HALF[t]:
            hand.putpixel((x, y), UMBRITE["1" if abs(k) == HALF[t] > 1 else "5" if k < 0 else "4" if k == 0 else "2" if k > 2 else "3"])
for x, y, c in ((5, 5, "k"), (6, 6, "k"), (4, 5, "H"), (5, 4, "G"), (6, 7, "G"), (7, 6, "g"), (4, 4, "Y"), (7, 7, "y")):  # the eye
    hand.putpixel((x, y), X[c])
for x, y, c in ((11, 7, "4"), (12, 6, "3"), (13, 6, "1"), (7, 11, "2"), (6, 12, "1"), (6, 13, "1"), (30, 30, "3"), (31, 31, "4"), (30, 29, "2")):
    hand.putpixel((x, y), UMBRITE[c])  # backswept barbs and the butt spike
for x, y in ((9, 12), (8, 14), (8, 15), (7, 17), (10, 13), (10, 15)):  # a red cord hanging under the head
    hand.putpixel((x, y), X["r" if y % 2 else "q"])

# ---------------------------------------------------------------- staffs: a 3D model each (the flat icon is in riftitem_art), its UV sheet animated like the icon
STAFFS = {  # id: (name, shaft ramp, metal ramp, the head's (glow, light) per frame, frametime)
    "cinder_staff": ("Cinder Staff", CHAR, IRON, [("ee5a08", "fff0a0"), ("ff7a10", "ffffff"), ("d84404", "ffc040"), ("ff8c18", "fff29a")], 3),
    "chain_staff": ("Staff of Chains", IRON, IRON, [("248c8c", "8cf4e4"), ("40bcb4", "e4fffa"), ("5cd8cc", "ffffff"), ("40bcb4", "e4fffa")], 5),
    "sunless_staff": ("Sunless Staff", ramp("0a0610", "1c0e28", "34184c", "4e2870", "74449c"), GOLD,
                      [("e0aa28", "ffe478")] * 12 + [("a87014", "e0aa28"), ("6a400a", "6a400a"), ("a87014", "e0aa28")], 4),
}


def staff_parts(shaft, metal, glow, light):
    """UV sheet: (0,0)-(2,16) shaft, (2,0)-(4,2) end, (4,0)-(7,8) wrap, (8,0)-(12,4) head glow, (12,0)-(16,4) metal,
    (12,12)-(13,13) black."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.putpixel
    for y in range(16):  # twisted wood: the grain spirals, with knots
        px((0, y), shaft["2" if y % 6 == 4 else "5" if y % 6 == 1 else "4"])
        px((1, y), shaft["2" if y % 6 == 1 else "3"])
    for x in (2, 3):
        for y in (0, 1):
            px((x, y), shaft["2" if (x + y) % 2 else "3"])
    for x in range(4, 7):  # leather binding, wound slantwise
        for y in range(8):
            px((x, y), X["amM"[(x + y) % 3]])
    for x in range(4):
        for y in range(4):
            px((8 + x, y), rgb(light) if (x, y) in ((1, 1), (2, 1), (1, 2)) else rgb(glow))
            px((12 + x, y), metal["5" if y == 0 else "2" if y == 3 else "4" if (x + y) % 3 else "3"])
    px((12, 12), X["k"])
    return img


def staff_model(sid):
    pole, end, wrap, glow, metal = [0, 0, 2, 16], [2, 0, 4, 2], [4, 0, 7, 8], [8, 0, 12, 4], [12, 0, 16, 4]
    black = [12, 12, 13, 13]
    els = [box([7.25, -4, 7.25], [8.75, 23, 8.75], pole, end), box([6.75, 5, 6.75], [9.25, 11, 9.25], wrap),
           box([6.75, -4.5, 6.75], [9.25, -3, 9.25], metal), box([7.6, -6, 7.6], [8.4, -4.5, 8.4], metal)]
    if sid == "cinder_staff":  # a charred, iron-bound fork cupping a flame, sparks above it
        els += [box([6.9, 13, 6.9], [9.1, 14, 9.1], metal), box([6.4, 21.5, 6.4], [9.6, 23.5, 9.6], metal),
                box([8.6, 16, 7.4], [9.8, 18.4, 8.6], pole)]  # a broken-off twig
        for x, z, top in ((5.2, 7.5, 28.5), (9.8, 7.5, 27), (7.5, 5.2, 27.5), (7.5, 9.8, 26)):
            tip_x = x + (0.8 if x < 7 else -0.8 if x > 8 else 0)
            tip_z = z + (0.8 if z < 7 else -0.8 if z > 8 else 0)
            els += [box([x, 23, z], [x + 1, 26, z + 1], metal), box([tip_x, 26, tip_z], [tip_x + 1, top, tip_z + 1], metal)]
        els += [box([6.4, 23.5, 6.4], [9.6, 26.5, 9.6], glow), box([7, 26.5, 7], [9, 29, 9], glow),
                box([7.5, 29, 7.2], [8.5, 30.8, 8.2], glow), box([8.9, 30, 8.4], [9.5, 30.6, 9], glow),
                box([6.2, 31, 6.8], [6.7, 31.5, 7.3], glow)]
    elif sid == "chain_staff":  # an iron crook, a caged soul hanging from it on links
        els += [box([6.5, 22, 6.5], [9.5, 23.5, 9.5], metal), box([7.25, 23, 7.25], [8.75, 29, 8.75], metal),
                box([8, 29, 7.35], [10.5, 30.5, 8.65], metal), box([10.5, 29.5, 7.35], [13.5, 31, 8.65], metal),
                box([13.5, 27.5, 7.35], [14.8, 30, 8.65], metal), box([6, 25, 7.5], [7.25, 26.2, 8.5], metal)]
        for i in range(3):  # links, each turned a quarter from the last
            top = 28 - i * 1.5
            half_x, half_z = (0.7, 0.25) if i % 2 == 0 else (0.25, 0.7)
            els.append(box([14.1 - half_x, top - 2, 8 - half_z], [14.1 + half_x, top, 8 + half_z], metal))
        els += [box([12.6, 22.8, 6.5], [15.6, 23.6, 9.5], metal), box([12.6, 18.4, 6.5], [15.6, 19.2, 9.5], metal),
                box([13.1, 19.2, 7], [15.1, 22.8, 9], glow), box([13.8, 17.2, 7.7], [14.4, 18.4, 8.3], metal)]
        for x in (12.6, 15.1):  # the cage bars
            for z in (6.5, 9.0):
                els.append(box([x, 19.2, z], [x + 0.5, 22.8, z + 0.5], metal))
    else:  # a gold sunburst round a lidded eye
        els += [box([6.5, 22, 6.5], [9.5, 23.5, 9.5], metal), box([5, 23.5, 7], [11, 24.8, 9], metal),
                box([3.8, 24.8, 7], [5, 29.5, 9], metal), box([11, 24.8, 7], [12.2, 29.5, 9], metal),
                box([5, 29.5, 7], [11, 30.8, 9], metal), box([5, 24.8, 7.35], [11, 29.5, 8.65], glow),
                box([7.5, 25.4, 7.15], [8.5, 28.9, 8.85], black), box([5, 28.7, 7.1], [11, 29.5, 8.9], metal)]
        for frm, to in (([7.5, 30.8, 7.6], [8.5, 31.9, 8.4]), ([2.4, 26.6, 7.6], [3.8, 27.6, 8.4]),
                        ([12.2, 26.6, 7.6], [13.6, 27.6, 8.4]), ([4, 30, 7.6], [5, 31, 8.4]), ([11, 30, 7.6], [12, 31, 8.4]),
                        ([4, 23.3, 7.6], [5, 24.3, 8.4]), ([11, 23.3, 7.6], [12, 24.3, 8.4])):
            els.append(box(frm, to, metal))
    return els


# ---------------------------------------------------------------- curios: id -> (name, lore, Swedish, English)
CURIOS = {
    "wretch_fang": ("Wretch Fang", "Pulled from something that had too many", "En huggtand från en Rift Wretch.", "A fang from a Rift Wretch."),
    "ashen_hide": ("Ashen Hide", "It does not burn. It has already", "Sprucken, askgrå hud.", "A cracked, ash-grey hide."),
    "hollow_skull": ("Hollow Skull", "Empty. Mostly", "En behornad skalle med en glöd kvar i ögonhålorna.", "A horned skull with a glow left in its sockets."),
    "gallows_feather": ("Gallows Feather", "No bird has been seen here", "En svart, oljeglänsande fjäder.", "A black, oil-sheened feather."),
    "weeping_eye": ("Weeping Eye", "It still follows you", "Ett öga som fortfarande ser sig omkring.", "An eye that still looks around."),
    "ichor_vial": ("Ichor Vial", "Sealed well. Keep it that way", "Ichor i en förseglad flaska.", "Ichor in a sealed vial."),
    "bottled_whisper": ("Bottled Whisper", "Put your ear to the glass. Or do not", "En instängd viskning i en burk.", "A whisper shut in a jar."),
    "mourning_wax": ("Mourning Wax", "Lit for the ones who did not die", "Ett svart ljus vars låga aldrig slocknar.", "A black candle whose flame never dies."),
    "torn_litany": ("Torn Litany", "The last line is missing", "En utriven sida ur en bönbok.", "A page torn from a prayer book."),
    "tattered_banner": ("Tattered Banner", "They marched under the Eye once", "En trasig fana med borgens öga.", "A torn banner bearing the Keep's eye."),
    "gaol_key": ("Rusted Gaol Key", "Whatever it opened is still shut", "En rostig fängelsenyckel.", "A rusted gaol key."),
    "sunless_coin": ("Sunless Coin", "The eye on it is shut. For now", "Ett gammalt guldmynt präglat med ett slutet öga.", "An old gold coin struck with a shut eye."),
    "acolyte_mask": ("Acolyte's Mask", "The face under it was never found", "En blek, sprucken mask efter en av Ögats tjänare.", "A pale, split mask left by a servant of the Eye."),
    "cracked_bell": ("Cracked Bell", "It will not ring, but it hums", "En sprucken klocka från Bell Tower.", "A cracked bell from the Bell Tower."),
}
assert set(CURIOS) <= set(SPRITES), set(CURIOS) - set(SPRITES)

# ---------------------------------------------------------------- write items
TEX.mkdir(parents=True, exist_ok=True)
for name, (frames, time) in SPRITES.items():
    if name not in STAFFS:
        save(TEX / f"{name}.png", frames, time)
hand.save(TEX / "eyepiercer_in_hand.png")

HANDHELD = {"thirsting_blade", "gaolbreaker"}
ITEMS = sorted(set(SPRITES) - set(STAFFS))
for name in ITEMS + list(STAFFS):
    w(A / f"models/item/{name}.json", {"parent": "minecraft:item/handheld" if name in HANDHELD else "minecraft:item/generated",
                                       "textures": {"layer0": M + "item/" + name}})
    w(A / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": M + "item/" + name}})


def held(name, extra=()):
    w(A / f"items/{name}.json", {"model": {"type": "minecraft:select", "property": "minecraft:display_context",
        "cases": [{"when": ["gui", "ground", "fixed", "on_shelf"], "model": {"type": "minecraft:model", "model": M + "item/" + name}}],
        "fallback": {"type": "minecraft:model", "model": M + f"item/{name}_in_hand"}}} | dict(extra))


w(A / "models/item/eyepiercer_in_hand.json", {"parent": "minecraft:item/spear_in_hand", "textures": {"layer0": M + "item/eyepiercer_in_hand"}})
held("eyepiercer", {"swap_animation_scale": 1.95})
for sid, (title, shaft, metal_ramp, head, time) in STAFFS.items():
    save(TEX / f"{sid}.png", *SPRITES[sid])
    save(TEX / f"{sid}_parts.png", [staff_parts(shaft, metal_ramp, glow, light) for glow, light in head], time)
    elements = staff_model(sid)
    for el in elements:  # the glowing head shines in the dark
        if any(f["uv"] == [8, 0, 12, 4] for f in el["faces"].values()):
            el["light_emission"] = 12
    w(A / f"models/item/{sid}_in_hand.json", {"textures": {"parts": M + f"item/{sid}_parts", "particle": M + "item/" + sid},
                                              "elements": elements, "display": DISPLAY})
    held(sid)

# ---------------------------------------------------------------- worn armour: the Steel layers in Umbrite, with gold trim and the eye
ENT = A / "textures/entity/equipment"
for layer in ("humanoid", "humanoid_leggings"):
    src = Image.open(ENT / layer / "steel.png").convert("RGBA")
    lums = sorted({sum(p[:3]) for p in src.get_flattened_data() if p[3]})
    out = Image.new("RGBA", src.size, (0, 0, 0, 0))
    for x in range(src.width):
        for y in range(src.height):
            p = src.getpixel((x, y))
            if p[3]:
                out.putpixel((x, y), UMBRITE[str(1 + min(4, lums.index(sum(p[:3])) * 5 // len(lums)))])

    def dot(x, y, c):
        if out.getpixel((x, y))[3]:
            out.putpixel((x, y), c)

    if layer == "humanoid":
        for x in range(20, 28):  # gold collar and belt on the chest, front
            dot(x, 21, GOLD["4" if x % 3 else "3"])
            dot(x, 29, GOLD["3"])
        for x, y, ch in ((23, 23, "y"), (24, 23, "y"), (22, 24, "y"), (23, 24, "R"), (24, 24, "k"), (25, 24, "y"), (23, 25, "y"), (24, 25, "y")):
            dot(x, y, X[ch])
        for x in range(8, 16):  # the hood's gold brow
            dot(x, 10, GOLD["4"])
        dot(10, 12, X["R"])
        dot(13, 12, X["R"])
        for x in range(0, 16):  # boot cuffs
            dot(x, 26, GOLD["3"])
    else:
        for x in range(16, 40):
            dot(x, 27, GOLD["3" if x % 3 else "4"])
    (ENT / layer).mkdir(parents=True, exist_ok=True)
    out.save(ENT / layer / "sunless.png")
w(A / "equipment/sunless.json", {"layers": {k: [{"texture": M + "sunless"}] for k in ("humanoid", "humanoid_leggings")}})

# ---------------------------------------------------------------- tags
MATERIALS = ["husk_marrow", "sunless_ash", "ichor_clot", "wraith_thread", "shackle_iron", "runed_shard"]


def add_tag(path, values):
    """Adds to a tag other generators also write, keeping theirs."""
    old = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {"values": []}
    old["values"] += [v for v in values if v not in old["values"]]
    w(path, old)


w(D / "mechanical/tags/item/rift_materials.json", {"values": [M + n for n in MATERIALS]})
w(D / "mechanical/tags/item/rift_curios.json", {"values": [M + n for n in CURIOS]})
w(D / "mechanical/tags/item/rift_rough_gems.json", {"values": [M + "rough_" + g for g in GEMS]})
w(D / "mechanical/tags/item/rift_gems.json", {"values": [M + g for g in GEMS]})
w(D / "mechanical/tags/item/umbrite_repair.json", {"values": [M + "umbrite_ingot"]})
w(D / "mechanical/tags/item/rift_staffs.json", {"values": [M + s for s in STAFFS]})
HARDNESS = {"bleedstone": 2, "duskglass": 3, "grave_onyx": 4, "eyestone": 5}  # Lapidary Wheel abrasive tiers
for gem, tier in HARDNESS.items():
    add_tag(D / f"mechanical/tags/item/gem_hardness/{tier}.json", [M + "rough_" + gem])
add_tag(D / "mechanical/tags/item/rough_gemstones.json", [M + "rough_" + g for g in GEMS])
add_tag(D / "mechanical/tags/item/gemstones.json", [M + g for g in GEMS])
for tag, item in (("swords", "thirsting_blade"), ("axes", "gaolbreaker"), ("spears", "eyepiercer"), ("head_armor", "sunless_hood"),
                  ("chest_armor", "sunless_cuirass"), ("leg_armor", "sunless_greaves"), ("foot_armor", "sunless_sabatons")):
    add_tag(D / f"minecraft/tags/item/{tag}.json", [M + item])
for staff in STAFFS:
    add_tag(D / "minecraft/tags/item/enchantable/durability.json", [M + staff])

# ---------------------------------------------------------------- recipes: the Umbrite Ingot <-> 9 nuggets
w(D / "mechanical/recipe/umbrite_nugget.json", {"type": "minecraft:crafting_shapeless", "category": "misc",
    "ingredients": [M + "umbrite_ingot"], "result": {"id": M + "umbrite_nugget", "count": 9}})
w(D / "mechanical/recipe/umbrite_ingot_from_nuggets.json", {"type": "minecraft:crafting_shaped", "category": "misc",
    "pattern": ["NNN", "NNN", "NNN"], "key": {"N": M + "umbrite_nugget"}, "result": {"id": M + "umbrite_ingot"}})

# ---------------------------------------------------------------- recipes: the uniques, on the Crafting Table
# U is always the Umbrite Ingot; staffs grow from a Walking Staff, the Sunless pieces from the Steel piece in the middle.
CRAFT = {
    "thirsting_blade": (["FUF", "CUC", "VBM"], {"F": "wretch_fang", "C": "ichor_clot", "V": "ichor_vial", "B": "bleedstone", "M": "husk_marrow"}),
    "gaolbreaker": (["UUK", "USH", " S "], {"K": "gaol_key", "S": "shackle_iron", "H": "hollow_skull"}),
    "eyepiercer": (["WEU", " UW", "S  "], {"W": "weeping_eye", "E": "eyestone", "S": "shackle_iron"}),
    "cinder_staff": (["ARA", "WUW", " P "], {"A": "sunless_ash", "R": "runed_shard", "W": "mourning_wax", "P": "walking_staff"}),
    "chain_staff": (["SRS", "TUT", "BPD"], {"S": "shackle_iron", "R": "runed_shard", "T": "wraith_thread", "B": "bottled_whisper",
                                          "P": "walking_staff", "D": "duskglass"}),
    "sunless_staff": (["CEC", "LUL", "UPU"], {"C": "sunless_coin", "E": "eyestone", "L": "torn_litany", "P": "walking_staff"}),
    "sunless_hood": (["UMU", "TXT", " G "], {"M": "acolyte_mask", "T": "wraith_thread", "X": "steel_helmet", "G": "grave_onyx"}),
    "sunless_cuirass": (["UBU", "HXH", "UGU"], {"B": "tattered_banner", "H": "ashen_hide", "X": "steel_chestplate", "G": "grave_onyx"}),
    "sunless_greaves": (["UYU", "TXT", "HUH"], {"Y": "cracked_bell", "T": "wraith_thread", "X": "steel_leggings", "H": "ashen_hide"}),
    "sunless_sabatons": (["FXF", "UHU"], {"F": "gallows_feather", "X": "steel_boots", "H": "ashen_hide"}),
}
USED = {}  # ingredient -> what it goes into
for result, (pattern, key) in CRAFT.items():
    key = key | {"U": "umbrite_ingot"}
    assert set("".join(pattern)) - {" "} == set(key), result
    for item in key.values():
        USED.setdefault(item, []).append(result)
    w(D / f"mechanical/recipe/{result}.json", {"type": "minecraft:crafting_shaped", "category": "equipment",
        "pattern": pattern, "key": {k: M + v for k, v in key.items()}, "result": {"id": M + result, "count": 1}})
    # the recipe book shows it once Umbrite is carried, not as soon as a Steel Helmet or a Walking Staff is
    w(D / f"mechanical/advancement/recipes/rift/{result}.json", {"parent": "minecraft:recipes/root", "criteria": {
        "has_umbrite": {"trigger": "minecraft:inventory_changed", "conditions": {"items": [{"items": M + "umbrite_ingot"}]}},
        "has_the_recipe": {"trigger": "minecraft:recipe_unlocked", "conditions": {"recipes": M + result}}},
        "requirements": [["has_umbrite", "has_the_recipe"]], "rewards": {"recipes": [M + result]}})
unused = set(MATERIALS) | set(CURIOS) | set(GEMS)
assert unused <= set(USED), unused - set(USED)


def used_in(item, word):
    return word + ": " + ", ".join(f"[[{r}]]" for r in USED[item]) + "."


# ---------------------------------------------------------------- lang and registry notes
NAMES = {"husk_marrow": "Husk Marrow", "sunless_ash": "Sunless Ash", "ichor_clot": "Ichor Clot", "wraith_thread": "Wraith Thread",
         "shackle_iron": "Shackle Iron", "runed_shard": "Runed Shard", "umbrite_ingot": "Umbrite Ingot", "umbrite_nugget": "Umbrite Nugget",
         "thirsting_blade": "Thirsting Blade", "gaolbreaker": "Gaolbreaker", "eyepiercer": "Eyepiercer", "sunless_hood": "Sunless Hood",
         "sunless_cuirass": "Sunless Cuirass", "sunless_greaves": "Sunless Greaves", "sunless_sabatons": "Sunless Sabatons"}
NAMES |= {s: v[0] for s, v in STAFFS.items()}
for gem, title in GEMS.items():
    NAMES |= {gem: title, "rough_" + gem: "Rough " + title, "flawed_" + gem: "Flawed " + title, "flawless_" + gem: "Flawless " + title}
LORE = {"husk_marrow": "Still wet, though its owner died an age ago",
        "sunless_ash": "Warm in the hand. It has never seen a sun",
        "ichor_clot": "Hold it still and you will feel it beat",
        "wraith_thread": "It drifts toward whoever stopped breathing last",
        "shackle_iron": "Something got loose",
        "runed_shard": "The rune wakes when you look away",
        "umbrite_ingot": "Cold, heavy, and darker than the room around it",
        "thirsting_blade": "It drinks a quarter of every wound it makes", "gaolbreaker": "Its blow drags the struck one to you",
        "eyepiercer": "What it pricks cannot hide, and strikes weakly", "cinder_staff": "Use: sets what you look at ablaze",
        "chain_staff": "Use: unseen chains drag what you look at to you", "sunless_staff": "Use: the Eye's gaze burns what you look at",
        "sunless": "All four worn: no darkness, blindness or withering takes hold"}

SV = {  # id: (Swedish, English)
    "husk_marrow": ("Märg ur de döda i Rift. Magisk råvara (användning kommer senare). Finns bara i The Rift.",
                    "Marrow from the dead of the Rift. A magic material (uses come later). Only found in the Rift."),
    "sunless_ash": ("Aska som aldrig svalnar helt. Magisk råvara (användning kommer senare). Finns bara i The Rift.",
                    "Ash that never quite cools. A magic material (uses come later). Only found in the Rift."),
    "ichor_clot": ("Levrad Ichor. Magisk råvara (användning kommer senare). Finns bara i The Rift.",
                   "Clotted Ichor. A magic material (uses come later). Only found in the Rift."),
    "wraith_thread": ("Blek tråd efter kedjevålnaderna. Råvara till magi och rustning (användning kommer senare). Bara i The Rift.",
                      "Pale thread left by the chain wraiths. For magic and armour (uses come later). Only in the Rift."),
    "shackle_iron": ("En sprängd länk av svart järn. Vapenråvara (användning kommer senare). Finns bara i The Rift.",
                     "A burst link of black iron. A weapon material (uses come later). Only found in the Rift."),
    "runed_shard": ("En stenskärva med en glödande runa. Råvara till magi och stavar (användning kommer senare). Bara i The Rift.",
                    "A stone shard with a glowing rune. For magic and staffs (uses come later). Only in the Rift."),
    "umbrite_ingot": ("**Sällsynt** metall som bara finns i The Rift. Lagar [[thirsting_blade]], [[gaolbreaker]], [[eyepiercer]], stavarna "
                      "och Sunless-rustningen på smidesstädet (Anvil). Går in i alla unika recept. Kan inte smältas än. 9 [[umbrite_nugget]] ↔ 1.",
                      "A **rare** metal only found in the Rift. Repairs [[thirsting_blade]], [[gaolbreaker]], [[eyepiercer]], the staffs and "
                      "the Sunless armour on an anvil. It goes into every unique recipe. It cannot be melted yet. 9 [[umbrite_nugget]] ↔ 1."),
    "umbrite_nugget": ("En nionde del av en [[umbrite_ingot]].", "A ninth of an [[umbrite_ingot]]."),
    "thirsting_blade": ("**Unikt** svärd (8 skada). Läker dig med en fjärdedel av skadan det gör. Hållbarhet 3200, lagas med [[umbrite_ingot]].",
                        "A **unique** sword (8 damage). Heals you by a quarter of the damage it deals. Durability 3200, repaired with [[umbrite_ingot]]."),
    "gaolbreaker": ("**Unik** yxa (11 skada). Varje träff drar fienden mot dig. Hållbarhet 3200, lagas med [[umbrite_ingot]].",
                    "A **unique** axe (11 damage). Every hit drags the enemy toward you. Durability 3200, repaired with [[umbrite_ingot]]."),
    "eyepiercer": ("**Unikt** spjut. Träffade lyser genom väggar och blir försvagade i 8 s. Hållbarhet 3200, lagas med [[umbrite_ingot]].",
                   "A **unique** spear. Those it hits glow through walls and are weakened for 8 s. Durability 3200, repaired with [[umbrite_ingot]]."),
    "cinder_staff": ("**Unik** magistav. Högerklick: sätter eld på varelsen du siktar på (16 block), 5 magisk skada och 6 s eld. "
                     "Väntetid 3 s, 250 laddningar, lagas med [[umbrite_ingot]].",
                     "A **unique** magic staff. Right-click: sets the creature you look at (16 blocks) ablaze, 5 magic damage and 6 s of fire. "
                     "3 s cooldown, 250 uses, repaired with [[umbrite_ingot]]."),
    "chain_staff": ("**Unik** magistav. Högerklick: drar varelsen du siktar på (20 block) till dig och saktar ner den, 2 magisk skada. "
                    "Väntetid 5 s, 250 laddningar, lagas med [[umbrite_ingot]].",
                    "A **unique** magic staff. Right-click: drags the creature you look at (20 blocks) to you and slows it, 2 magic damage. "
                    "5 s cooldown, 250 uses, repaired with [[umbrite_ingot]]."),
    "sunless_staff": ("**Unik** magistav. Högerklick: Ögats blick bränner varelsen du siktar på (32 block), 12 magisk skada, lyser och förblindar. "
                      "Väntetid 8 s, 150 laddningar, lagas med [[umbrite_ingot]].",
                      "A **unique** magic staff. Right-click: the Eye's gaze burns the creature you look at (32 blocks), 12 magic damage, "
                      "glowing and blinded. 8 s cooldown, 150 uses, repaired with [[umbrite_ingot]]."),
}
PIECES = {"sunless_hood": 3, "sunless_cuirass": 8, "sunless_greaves": 6, "sunless_sabatons": 3}
for piece, armor in PIECES.items():
    SV[piece] = (f"**Unik** rustningsdel ({armor} rustning, seghet 3). Med alla fyra Sunless-delar på biter inte Darkness, Blindness eller "
                 f"Wither. Lagas med [[umbrite_ingot]].",
                 f"A **unique** armour piece ({armor} armour, toughness 3). With all four Sunless pieces worn, Darkness, Blindness and Wither "
                 f"take no hold. Repaired with [[umbrite_ingot]].")
GEM_BONUS = {"bleedstone": ("attackskada", "attack damage", 2, "sand", "Sand"),
             "duskglass": ("rörelsehastighet", "movement speed", 3, "[[garnet_grit]]", "[[garnet_grit]]"),
             "grave_onyx": ("rustningsseghet", "armour toughness", 4, "[[corundum_grit]]", "[[corundum_grit]]"),
             "eyestone": ("max-hälsa", "max health", 5, "[[diamond_dust]]", "[[diamond_dust]]")}
for gem, (sv_bonus, en_bonus, tier, sv_grit, en_grit) in GEM_BONUS.items():
    SV[gem] = (f"Gem som bara finns i The Rift. Slipas ur [[rough_{gem}]] och sätts i ring eller halsband: {sv_bonus} (starkare än vanliga gems).",
               f"A gem only found in the Rift. Cut from [[rough_{gem}]] and set in a ring or necklace: {en_bonus} (stronger than ordinary gems).")
    SV["rough_" + gem] = (f"Oslipad sten från The Rift. Slipas på [[lapidary_wheel]] till [[{gem}]], minst {sv_grit} (nivå {tier}).",
                          f"An uncut stone from the Rift. Cut on the [[lapidary_wheel]] into [[{gem}]], at least {en_grit} (tier {tier}).")
    SV["flawed_" + gem] = (f"En [[{gem}]] som sprack på [[lapidary_wheel]].", f"A [[{gem}]] that cracked on the [[lapidary_wheel]].")
    SV["flawless_" + gem] = (f"En felfri [[{gem}]]. Ger mycket större bonus i smycken.", f"A flawless [[{gem}]]. Gives a far larger bonus in jewellery.")
for curio, (title, lore_line, sv, en) in CURIOS.items():
    NAMES[curio], LORE[curio] = title, lore_line
    SV[curio] = (f"{sv} Finns bara i The Rift.", f"{en} Only found in the Rift.")
for item in (*MATERIALS, *CURIOS, *GEMS):
    SV[item] = (SV[item][0].replace(" (användning kommer senare)", "") + " " + used_in(item, "Används i"),
                SV[item][1].replace(" (uses come later)", "") + " " + used_in(item, "Used in"))
for result, (pattern, key) in CRAFT.items():
    names = key | {"U": "umbrite_ingot"}
    cells = {k: "".join(pattern).count(k) for k in names}
    parts = ", ".join(f"{cells[k]} [[{names[k]}]]" for k in names)
    SV[result] = (f"{SV[result][0]} Crafting Table: {parts}.", f"{SV[result][1]} Crafting Table: {parts}.")
assert set(SV) == set(NAMES), set(SV) ^ set(NAMES)

lang_path = A / "lang/en_us.json"
lang = json.loads(lang_path.read_text(encoding="utf-8"))
lang |= {f"item.mechanical.{k}": v for k, v in NAMES.items()}
lang |= {f"item.mechanical.{k}.lore": v for k, v in LORE.items()}
w(lang_path, lang)

CATEGORY = {n: "materials" for n in SV} | {n: "tools" for n in ("thirsting_blade", "gaolbreaker", "eyepiercer", *STAFFS)} | {n: "armor" for n in PIECES}
for file, i in (("registry_notes.json", 0), ("registry_notes_en.json", 1)):
    path = ROOT / "docs" / file
    text = path.read_text(encoding="utf-8")
    notes = json.loads(text)
    notes |= {k: {"text": v[i], "category": CATEGORY[k]} for k, v in SV.items()}
    path.write_text(json.dumps(notes, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
print(f"rift items: {len(NAMES)} items")
