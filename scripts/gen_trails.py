"""Data for the roads between structures (com.mechanical.worldgen.Trails, RoadNetwork). Run: python scripts/gen_trails.py
Structures listed in the tag mechanical:trail_connected get roads (random_spread sets only)."""
import json
from pathlib import Path

D = Path(__file__).resolve().parent.parent / "src/main/resources/data/mechanical"


def w(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n")


# every structure a road leads to: add a line to connect a new one. It must be a visitable surface structure placed by a
# random_spread set. Left out on purpose: the Elkwight ruin (hidden), ocean and underground structures, ruined portals
# (often buried or sunk) and shipwrecks
CONNECTED = [
    "#minecraft:village",  # the medieval towns
    "mechanical:ancient_oak",
    "mechanical:tribe_village",
    "minecraft:pillager_outpost",
    "minecraft:desert_pyramid",
    "minecraft:jungle_pyramid",
    "minecraft:swamp_hut",
    "minecraft:igloo",
    "minecraft:mansion",
] + [f"minecraft:abandoned_camp_{biome}" for biome in (
    "bamboo_jungle", "birch_forest", "cherry_grove", "dappled_forest", "flower_forest", "forest", "meadow",
    "old_growth_pine_taiga", "old_growth_birch_forest", "old_growth_spruce_taiga", "pale_garden", "savanna",
    "snowy_taiga", "sparse_jungle", "swamp", "taiga", "windswept_forest", "wooded_badlands")]

w(D / "tags/worldgen/structure/trail_connected.json", {"replace": False, "values": CONNECTED})
w(D / "worldgen/feature/trail.json", {"type": "mechanical:trail"})
# no placement modifiers: runs once per chunk at its corner, the feature finds its own trail columns
w(D / "worldgen/placed_feature/trail.json", {"feature": "mechanical:trail", "placement": []})
# modifiers apply in name order: "roads" comes after every add_* decoration (so nothing lands on a road or a bridge
# afterwards) and before smooth_ground
(D / "neoforge/biome_modifier/add_trails.json").unlink(missing_ok=True)
w(D / "neoforge/biome_modifier/roads.json", {"type": "neoforge:add_features", "biomes": "#minecraft:is_overworld",
    "features": "mechanical:trail", "step": "top_layer_modification"})
print("trails ok")
