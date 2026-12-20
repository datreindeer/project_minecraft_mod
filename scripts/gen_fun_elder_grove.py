"""Elder Grove (worldgen/fun/ElderGrove.java): the Elder Bark blocks, the giant trees' structure placement and their nest
chest. Run after gen_world_biomes.py: python scripts/gen_fun_elder_grove.py"""
import json
from pathlib import Path

R = Path(__file__).resolve().parent.parent / "src/main/resources"
A, D = R / "assets/mechanical", R / "data"
M = "mechanical:"


def w(path, obj, ascii=False):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2, ensure_ascii=ascii) + "\n", encoding="utf-8")


def read(path, default):
    return json.loads(path.read_text(encoding="utf-8")) if path.exists() else default


lang = read(A / "lang/en_us.json", {})
for name, title in (("elder_bark", "Elder Bark"), ("mossy_elder_bark", "Mossy Elder Bark")):
    model = M + "block/" + name
    w(A / f"models/block/{name}.json", {"parent": "minecraft:block/cube_all", "textures": {"all": model}})
    w(A / f"blockstates/{name}.json", {"variants": {"axis=y": {"model": model}, "axis=x": {"model": model, "x": 90, "y": 90},
                                                    "axis=z": {"model": model, "x": 90}}})
    w(A / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": model}})
    # the block with silk touch, otherwise ordinary spruce logs: a giant is a lot of wood, but no new wood family
    w(D / f"mechanical/loot_table/blocks/{name}.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [
        {"type": "minecraft:alternatives", "children": [
            {"type": "minecraft:item", "condition": "minecraft:tool/can_silk_touch", "name": M + name},
            {"type": "minecraft:item", "condition": {"type": "minecraft:survives_explosion"}, "name": "minecraft:spruce_log"}]}]}],
        "random_sequence": f"mechanical:blocks/{name}"})
    lang[f"block.mechanical.{name}"] = title
w(A / "lang/en_us.json", lang, ascii=True)

tag = D / "minecraft/tags/block/mineable/axe.json"
t = read(tag, {"values": []})
t["values"] += [v for v in (M + "elder_bark", M + "mossy_elder_bark") if v not in t["values"]]
w(tag, t)


def item(name, weight, lo=1, hi=1):
    e = {"type": "minecraft:item", "name": name, "weight": weight}
    if hi > 1:
        e["modifier"] = [{"type": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": lo, "max": hi}}]
    return e


# what the birds carried home: shiny things, seeds and the odd treasure
w(D / "mechanical/loot_table/chests/elder_nest.json", {"type": "minecraft:chest", "pools": [
    {"rolls": {"type": "minecraft:uniform", "min": 4, "max": 7}, "entries": [
        item("minecraft:feather", 10, 2, 7), item("minecraft:stick", 8, 2, 6), item("minecraft:egg", 6, 1, 3),
        item("minecraft:gold_nugget", 8, 3, 9), item("minecraft:iron_nugget", 8, 3, 9), item("minecraft:emerald", 4, 1, 3),
        item("minecraft:amethyst_shard", 5, 1, 4), item("minecraft:spruce_sapling", 4, 1, 3), item("minecraft:golden_apple", 2),
        item("minecraft:name_tag", 2), item("minecraft:spyglass", 1), item("minecraft:diamond", 1)]}],
    "random_sequence": "mechanical:chests/elder_nest"})

w(D / "mechanical/tags/worldgen/biome/has_structure/elder_tree.json", {"values": [M + "elder_grove"]})
# before vegetal_decoration, so the biome's own trees find the giant already standing and keep out of it
w(D / "mechanical/worldgen/structure/elder_tree.json", {"type": M + "elder_tree", "biomes": "#mechanical:has_structure/elder_tree",
                                                        "spawn_overrides": {}, "step": "surface_structures"})
w(D / "mechanical/worldgen/structure_set/elder_tree.json", {"structures": [{"structure": M + "elder_tree", "weight": 1}],
    "placement": {"type": "minecraft:random_spread", "spacing": 4, "separation": 3, "salt": 713204981}})
print("elder grove ok")
