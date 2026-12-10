"""The Warded Wood and The Old Ward (docs/warded-wood-plan.md): worldgen data for the wall (OldWard), its watch towers'
chest loot, and the place-title lang keys (PlaceTitles, client/PlaceTitleOverlay, the gate milestones).
Merges into en_us.json. Run: python scripts/gen_warded_wood.py (any time after gen_trails; before gen_loot_format).
The advancements are in gen_advancements.py."""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
D = ROOT / "src/main/resources/data/mechanical"
LANG = ROOT / "src/main/resources/assets/mechanical/lang/en_us.json"


def w(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8", newline="\n")


w(D / "worldgen/feature/old_ward.json", {"type": "mechanical:old_ward"})
# no placement modifiers: once per chunk, the feature finds its own columns along the line
w(D / "worldgen/placed_feature/old_ward.json", {"feature": "mechanical:old_ward", "placement": []})
# before the trees (vegetal_decoration), so they grow round the wall, not through it; roads (top_layer_modification) come
# later but the wall reads their planned columns (Trails.cover) and leaves them free
w(D / "neoforge/biome_modifier/ward.json", {"type": "neoforge:add_features", "biomes": "#minecraft:is_overworld",
    "features": "mechanical:old_ward", "step": "surface_structures"})


def item(name, weight, lo=1, hi=1):
    e = {"type": "minecraft:item", "name": name, "weight": weight}
    if hi > 1:
        e["modifier"] = [{"type": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": lo, "max": hi}}]
    return e


# a forgotten watchman's things: rusted iron, a few coins, arrows, a little food gone hard
w(D / "loot_table/chests/old_ward_tower.json", {"type": "minecraft:chest", "pools": [
    {"rolls": {"type": "minecraft:uniform", "min": 2, "max": 4}, "entries": [
        item("minecraft:iron_nugget", 10, 2, 6),
        item("mechanical:copper_coin", 8, 2, 7),
        item("mechanical:silver_coin", 2, 1, 2),
        item("minecraft:arrow", 6, 2, 6),
        item("minecraft:bread", 4, 1, 2),
        item("minecraft:bone", 5, 1, 3),
        item("minecraft:string", 4, 1, 3),
        item("minecraft:iron_chain", 2),
        item("minecraft:flint", 4, 1, 3),
    ]}], "random_sequence": "mechanical:chests/old_ward_tower"})

lang = json.loads(LANG.read_text(encoding="utf-8"))
lang.update({
    "place.mechanical.ealdmark": "Ealdmark",
    "place.mechanical.warded_wood": "The Warded Wood",
    "place.mechanical.kingsreach": "Kingsreach",
    "gui.mechanical.place.entering": "You are now entering",
    "gui.mechanical.place.leaving": "You are now leaving",
})
LANG.write_text(json.dumps(lang, indent=2) + "\n", encoding="utf-8", newline="\n")
print("warded wood ok")
