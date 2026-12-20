"""Sunken Forest data beside the biome (scripts/fun/sunken_forest.py): the loot of its drowned ruins' chests.

Run after gen_world_biomes.py: python scripts/gen_fun_sunken_forest.py"""
import json
from pathlib import Path

D = Path(__file__).resolve().parent.parent / "src/main/resources/data/mechanical"


def item(name, weight, lo=1, hi=1):
    entry = {"type": "minecraft:item", "name": name, "weight": weight}
    if hi > 1:
        entry["modifier"] = [{"type": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": lo, "max": hi}}]
    return entry


def pool(lo, hi, *entries):
    return {"rolls": {"type": "minecraft:uniform", "min": lo, "max": hi}, "entries": list(entries)}


path = D / "loot_table/chests/sunken_forest_ruin.json"
path.parent.mkdir(parents=True, exist_ok=True)
path.write_text(json.dumps({"type": "minecraft:chest", "pools": [
    pool(3, 5, item("mechanical:copper_coin", 10, 3, 9), item("mechanical:silver_coin", 6, 1, 4), item("mechanical:gold_coin", 1),
         item("minecraft:prismarine_shard", 5, 1, 4), item("minecraft:iron_ingot", 5, 1, 3), item("minecraft:lapis_lazuli", 4, 2, 5),
         item("minecraft:clay_ball", 4, 3, 8), item("minecraft:string", 3, 2, 5)),
    pool(1, 1, item("minecraft:nautilus_shell", 8), item("minecraft:name_tag", 3), item("minecraft:heart_of_the_sea", 1))],
    "random_sequence": "mechanical:chests/sunken_forest_ruin"}, indent=2) + "\n", encoding="utf-8")
print("sunken forest ok")
