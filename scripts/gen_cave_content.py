"""Cave content data (docs/caves-upgrade-plan.md phase 3; Java: Caves, SpeleothemBlock, RopeBridgeBlock and
worldgen.CaveClutter / CaveLandmarks / CaveTraces; textures: standalone gen_cave_content_textures.py).

Writes blockstates, models, item definitions, loot tables, lang lines, tags and the Rope Bridge recipe for the
speleothems (<stone>_speleothem), Limestone/Shale Fossil, Ammonite Fossil, the cave mushrooms and the Rope Bridge; the
loot table chests/cave_offering; and the placed features of the clutter, landmark and trace features that go into every
overworld biome (neoforge biome modifiers add_cave_*). The cave-biome-only ones (speleothems, fossils) are rows in
gen_caves.FEATURES.

Generator order: after gen_caves.py (and gen_cave_landmarks.py), before gen_block_items, gen_unlocks, gen_heightmap,
gen_advancements and gen_loot_format. Idempotent. Run: python scripts/gen_cave_content.py
"""
import json
import math
from pathlib import Path
from model_zfix import defight_model  # noqa: E402

BASE = Path(__file__).resolve().parent.parent
ROOT = BASE / "src/main/resources"
A, D, MC = ROOT / "assets/mechanical", ROOT / "data/mechanical", ROOT / "data/minecraft"
M, MOD = "minecraft:", "mechanical:"

SPELEOTHEMS = {"limestone": "Limestone", "rock_salt": "Rock Salt", "chalk": "Chalk", "soapstone": "Soapstone", "shale": "Shale",
               "basalt": "Basalt"}
THICK = ["tip_merge", "tip", "frustum", "middle", "base"]
MUSHROOMS = {"cave_oyster": "Cave Oyster", "pale_inkcap": "Pale Inkcap", "ghost_cap": "Ghost Cap"}
EDIBLE = ["cave_oyster", "pale_inkcap"]  # roast into Roasted Mushrooms; Ghost Cap stays poison


def w(path, obj, ascii=False):
    obj = defight_model(obj)
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2, ensure_ascii=ascii) + "\n", encoding="utf-8")


def read(path, default):
    return json.loads(path.read_text(encoding="utf-8")) if path.exists() else default


def tag_add(path, values):
    t = read(path, {"values": []})
    t["values"] += [v for v in values if v not in t["values"]]
    w(path, t)


def item_model(name, texture):
    w(A / f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": texture}})
    w(A / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"{MOD}item/{name}"}})


def block_item(name):
    w(A / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"{MOD}block/{name}"}})


def self_drop(name):
    w(D / f"loot_table/blocks/{name}.json", {"type": M + "block", "pools": [{"rolls": 1, "entries": [{"type": M + "item", "name": MOD + name}],
                                                                             "condition": {"type": M + "survives_explosion"}}],
                                             "random_sequence": f"{MOD}blocks/{name}"})


# ---------------------------------------------------------------- rope bridge model
def box(f, t, tex, faces="nsewud"):
    names = {"n": "north", "s": "south", "e": "east", "w": "west", "u": "up", "d": "down"}
    return {"from": f, "to": t, "faces": {names[c]: {"texture": tex} for c in faces}}


def bridge_model(sag, end):
    """Along x. The deck sits sag px lower; end 1/2 puts the posts on the -x/+x edge."""
    s = sag
    el = []
    for i in range(4):  # slats across the way, 1 px apart
        x0 = i * 4 + 0.5
        el.append(box([x0, 3 - s, 1], [x0 + 3, 4.5 - s, 15], "#planks"))
    for z in (2, 13):  # the two cords the slats are tied on
        el.append(box([0, 2 - s, z], [16, 3 - s, z + 1], "#rope"))
    for z in (0.5, 14.5):  # hand lines and the hangers down to the deck
        el.append(box([0, 12 - s, z], [16, 13 - s, z + 1], "#rope"))
        el.append(box([7.5, 4.5 - s, z], [8.5, 12 - s, z + 1], "#rope", "nsew"))
    if end:
        x0 = 0 if end == 1 else 13.5
        for z in (0, 13.5):
            el.append(box([x0, 0, z], [x0 + 2.5, 18, z + 2.5], "#post", "nsewu"))
            el.append(box([x0 - 0.25, 11.5, z - 0.25], [x0 + 2.75, 13.5, z + 2.75], "#rope", "nsewud"))  # the lashing
    for e in el:
        for fname, face in e["faces"].items():
            if fname in ("up", "down") and face["texture"] == "#post":
                face["texture"] = "#post_top"
    return {"parent": "minecraft:block/block", "ambientocclusion": False,
            "textures": {"particle": f"{MOD}block/rope_bridge_planks", "planks": f"{MOD}block/rope_bridge_planks",
                         "rope": f"{MOD}block/rope_bridge_rope", "post": "minecraft:block/stripped_spruce_log",
                         "post_top": "minecraft:block/stripped_spruce_log_top"},
            "elements": el}


# Cave Oyster brackets on a wall (rock at z 16, model facing north), shingled like a real cluster: (centre x, radius,
# bottom y).
OYSTER_BRACKETS = [(3, 4, 3), (12, 4, 4), (7, 6, 7), (3, 3, 10), (12, 3, 11)]


def oyster_bands(r):
    """A semicircle of radius r against the wall at z 16, in whole pixels: (depth from the wall d0, d1, half width) bands,
    neighbouring rows of the same width merged."""
    bands = []
    for d in range(r):
        hw = round(math.sqrt(r * r - (d + 0.5) ** 2))
        if bands and bands[-1][2] == hw:
            bands[-1][1] = d + 1
        else:
            bands.append([d, d + 1, hw])
    return bands


def oyster_model():
    """Cave Oyster: semicircular brackets fanning out of a wall at different heights, overlapping like a real shelf
    fungus. Each is a low dome in steps: up to 3 px thick and grey-brown by the rock, thinning to a 1 px cream lip; the
    underside is flat. cave_oyster_top holds the cap in strips (rows 0-5 heart, 6-10 middle, 11-15 lip), cave_oyster_rim
    the side faces (rows 0-2 heart, 3-4 middle, 5 lip)."""
    el = []
    for cx, r, y0 in OYSTER_BRACKETS:
        bands = oyster_bands(r)
        for n, (d0, d1, hw) in enumerate(bands):
            x0, x1, z0, z1 = max(cx - hw, 0), min(cx + hw, 16), 16 - d1, 16 - d0
            t = max(1, min(r // 2 + 1, 3) - n)
            part = 2 if n == len(bands) - 1 else min(n, 1) if t > 1 else 1  # 0 heart, 1 middle, 2 lip
            v = (0, 6, 11)[part]
            rim = {0: (3 - t, 3), 1: (3, 3 + t), 2: (5, 6)}[part]
            el.append({"from": [x0, y0, z0], "to": [x1, y0 + t, z1], "faces": {
                "up": {"uv": [x0, v, x1, v + d1 - d0], "texture": "#top"}, "down": {"uv": [x0, z0, x1, z1], "texture": "#gills"},
                **{f: {"uv": [x0 if f == "north" else z0, rim[0], x1 if f == "north" else z1, rim[1]], "texture": "#rim"}
                   for f in ("north", "east", "west")}}})
    return {"parent": "minecraft:block/block", "ambientocclusion": False,
            "textures": {"particle": f"{MOD}block/cave_oyster_top", **{k: f"{MOD}block/cave_oyster_{k}" for k in ("top", "gills", "rim")}},
            "elements": el}


# ---------------------------------------------------------------- features
def count_place(n, lo, hi):
    return [{"type": M + "count", "count": n}, {"type": M + "in_square"},
            {"type": M + "height_range", "height": {"type": M + "uniform", "min_inclusive": {"absolute": lo}, "max_inclusive": {"absolute": hi}}}]


def rare_place(chance, lo, hi):
    return [{"type": M + "rarity_filter", "chance": chance}, {"type": M + "in_square"},
            {"type": M + "height_range", "height": {"type": M + "uniform", "min_inclusive": {"absolute": lo}, "max_inclusive": {"absolute": hi}}}]


# name: (feature type, placement, step). Every overworld biome (the Java features find their own cave surface).
OVERWORLD = {
    "cave_rubble": ("cave_rubble", count_place(2, -55, 60), "underground_decoration"),
    "cave_mushrooms": ("cave_mushrooms", count_place(1, -55, 60), "vegetal_decoration"),
    "cave_roots": ("cave_roots", count_place(6, 20, 120), "vegetal_decoration"),
    "hall_lake": ("hall_lake", rare_place(8, -50, 5), "local_modifications"),
    "rope_bridge": ("rope_bridge", [{"type": M + "rarity_filter", "chance": 3}] + count_place(12, -50, 70), "underground_decoration"),
    "old_mine": ("old_mine", rare_place(28, -40, 40), "underground_structures"),
    "collapsed_miner_camp": ("collapsed_miner_camp", rare_place(48, -50, 30), "underground_structures"),
    "cave_offering": ("cave_offering", rare_place(36, -55, -10), "underground_structures"),
}


def main():
    lang = read(A / "lang/en_us.json", {})
    pickaxe, axe = [], []
    # speleothems
    for stone, title in SPELEOTHEMS.items():
        name = f"{stone}_speleothem"
        variants = {}
        for d in ("down", "up"):
            for t in THICK:
                model = f"{name}_{d}_{t}"
                w(A / f"models/block/{model}.json", {"parent": "minecraft:block/pointed_dripstone", "textures": {"cross": f"{MOD}block/{model}"}})
                variants[f"thickness={t},vertical_direction={d}"] = {"model": f"{MOD}block/{model}"}
        w(A / f"blockstates/{name}.json", {"variants": variants})
        item_model(name, f"{MOD}block/{name}_up_frustum")
        self_drop(name)
        lang[f"block.mechanical.{name}"] = f"{title} Speleothem"
        pickaxe.append(MOD + name)
    # fossils: two looks each, picked at random per block
    for stone, title in (("limestone", "Limestone"), ("shale", "Shale")):
        name = f"{stone}_fossil"
        for v in ("", "_2"):
            w(A / f"models/block/{name}{v}.json", {"parent": "minecraft:block/cube_all", "textures": {"all": f"{MOD}block/{name}{v}"}})
        w(A / f"blockstates/{name}.json", {"variants": {"": [{"model": f"{MOD}block/{name}"}, {"model": f"{MOD}block/{name}_2"},
                                                             {"model": f"{MOD}block/{name}", "y": 180}, {"model": f"{MOD}block/{name}_2", "y": 180}]}})
        block_item(name)
        silk = "minecraft:tool/can_silk_touch"
        w(D / f"loot_table/blocks/{name}.json", {"type": M + "block", "random_sequence": f"{MOD}blocks/{name}", "pools": [
            {"rolls": 1, "entries": [{"type": M + "item", "name": MOD + name}], "condition": silk},
            {"rolls": 1, "condition": {"type": M + "inverted", "term": silk}, "entries": [{"type": M + "item", "name": M + "bone", "modifier": [
                {"type": M + "set_count", "count": {"type": M + "uniform", "min": 1, "max": 3}}]}]},
            {"rolls": 1, "condition": {"type": M + "inverted", "term": silk}, "entries": [{"type": M + "item", "name": M + "bone_meal", "modifier": [
                {"type": M + "set_count", "count": {"type": M + "uniform", "min": 0, "max": 2}}]}]},
            {"rolls": 1, "condition": {"type": M + "all_of", "terms": [{"type": M + "inverted", "term": silk},
                                                                        {"type": M + "random_chance", "chance": 0.08}]},
             "entries": [{"type": M + "item", "name": MOD + "ammonite_fossil"}]}]})
        lang[f"block.mechanical.{name}"] = f"{title} Fossil"
        pickaxe.append(MOD + name)
    item_model("ammonite_fossil", f"{MOD}item/ammonite_fossil")
    lang["item.mechanical.ammonite_fossil"] = "Ammonite Fossil"
    # mushrooms: like the forest ones (gen_data.py): a cross, picked with a knife always, by hand half the time
    for name, title in MUSHROOMS.items():
        w(A / f"models/block/{name}.json", oyster_model() if name == "cave_oyster" else
          {"parent": "minecraft:block/cross", "textures": {"cross": f"{MOD}block/{name}"}})
        if name == "cave_oyster":  # on a wall, FACING away from the rock
            w(A / f"blockstates/{name}.json", {"variants": {f"facing={f}": {"model": f"{MOD}block/{name}", **({"y": r} if r else {})}
                                                            for f, r in (("north", 0), ("east", 90), ("south", 180), ("west", 270))}})
        else:
            w(A / f"blockstates/{name}.json", {"variants": {"": {"model": f"{MOD}block/{name}"}}})
        item_model(name, f"{MOD}item/{name}")
        w(D / f"loot_table/blocks/{name}.json", {"type": M + "block", "random_sequence": f"{MOD}blocks/{name}", "pools": [{"rolls": 1, "entries": [
            {"type": M + "alternatives", "children": [
                {"type": M + "item", "name": MOD + name, "condition": {"type": M + "match_tool", "predicate": {"items": "#mechanical:knives"}}},
                {"type": M + "item", "name": MOD + name, "condition": {"type": M + "random_chance", "chance": 0.5}}]}]}]})
        lang[f"block.mechanical.{name}"] = title
        lang[f"item.mechanical.{name}"] = title
    tag_add(D / "tags/item/edible_mushrooms.json", [MOD + n for n in EDIBLE])
    tag_add(D / "tags/item/dryable_mushrooms.json", [MOD + n for n in EDIBLE])
    tag_add(D / "tags/item/basket_storable.json", [MOD + n for n in MUSHROOMS])
    tag_add(D / "tags/item/perishes_2_days.json", [MOD + n for n in MUSHROOMS])
    # rope bridge
    variants = {}
    for sag in range(4):
        for end in range(3):
            model = f"rope_bridge_sag{sag}" + (f"_end{end}" if end else "")
            w(A / f"models/block/{model}.json", bridge_model(sag, end))
            for axis, rot in (("x", 0), ("z", 90)):
                variants[f"axis={axis},end={end},sag={sag}"] = {"model": f"{MOD}block/{model}", **({"y": rot} if rot else {})}
    w(A / "blockstates/rope_bridge.json", {"variants": variants})
    item_model("rope_bridge", f"{MOD}item/rope_bridge")
    self_drop("rope_bridge")
    lang["block.mechanical.rope_bridge"] = "Rope Bridge"
    axe.append(MOD + "rope_bridge")
    w(D / "recipe/rope_bridge.json", {"type": M + "crafting_shaped", "category": "building", "pattern": ["C C", "SSS"],
                                      "key": {"C": MOD + "cordage", "S": "#minecraft:wooden_slabs"}, "result": {"id": MOD + "rope_bridge", "count": 3}})
    tag_add(MC / "tags/block/mineable/pickaxe.json", pickaxe)
    tag_add(MC / "tags/block/mineable/axe.json", axe)
    # an offering left deep in the caves (CaveTraces.offering)
    item = lambda name, weight, lo=1, hi=1: {"type": M + "item", "name": name, "weight": weight,
                                             **({"modifier": [{"type": M + "set_count", "count": {"type": M + "uniform", "min": lo, "max": hi}}]} if hi > 1 else {})}
    w(D / "loot_table/chests/cave_offering.json", {"type": M + "chest", "random_sequence": MOD + "chests/cave_offering", "pools": [
        {"rolls": {"type": M + "uniform", "min": 2, "max": 4}, "entries": [
            item(MOD + "red_ochre", 8, 1, 3), item(MOD + "yellow_ochre", 6, 1, 3), item(M + "bone", 8, 1, 4), item(MOD + "bone_needle", 4),
            item(MOD + "amber", 3), item(M + "gold_nugget", 4, 1, 4), item(MOD + "flint_knife", 3), item(M + "amethyst_shard", 3, 1, 2),
            item(MOD + "antler", 3), item(MOD + "ammonite_fossil", 1)]}]})
    # the cave-biome features (placed in gen_caves.FEATURES) by id too, so /place feature finds them
    for name in ("cave_speleothems", "cave_fossils"):
        w(D / f"worldgen/feature/{name}.json", {"type": MOD + name})
    # placed features into every overworld biome
    for name, (ftype, placement, step) in OVERWORLD.items():
        w(D / f"worldgen/feature/{name}.json", {"type": MOD + ftype})  # by id, so /place feature works
        w(D / f"worldgen/placed_feature/{name}.json", {"feature": MOD + name, "placement": placement})
        w(D / f"neoforge/biome_modifier/add_{name}.json", {"type": "neoforge:add_features", "biomes": "#minecraft:is_overworld",
                                                         "features": MOD + name, "step": step})
    w(A / "lang/en_us.json", lang, ascii=True)  # as gen_caves.py writes it
    print("cave content ok")


if __name__ == "__main__":
    main()
