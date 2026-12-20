"""Small wild orchards (worldgen/OrchardFeature, docs/fun-biomes-plan.md step 1): one per fruit tree of fruit_homes.py, in that
tree's home biomes. Run any time after gen_trees."""
import json
from pathlib import Path

from fruit_homes import HOMES

D = Path("src/main/resources/data/mechanical")
FEATURES = D / "worldgen/feature"


def w(path, data):
    path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8", newline="\n")


# home key "<tree>_<place>" -> the tree feature; a tree with two homes (rowan, date palm) gets one orchard in both
trees = sorted((p.stem for p in FEATURES.glob("*.json") if not p.stem.startswith("orchard_")), key=len, reverse=True)
orchards = {}
for key, biomes in HOMES.items():
    if key.endswith(("_bush", "_thicket", "_plants", "_vine", "_patch", "_shrub", "_palms")):
        continue
    tree = next(t for t in trees if key.startswith(t + "_"))
    orchards.setdefault(tree, []).extend(b for b in biomes if b not in orchards.get(tree, []))

for tree, biomes in orchards.items():
    name = f"orchard_{tree}"
    w(FEATURES / f"{name}.json", {"type": "mechanical:orchard", "tree": f"mechanical:{tree}"})
    w(D / f"worldgen/placed_feature/{name}.json", {"feature": f"mechanical:{name}", "placement": [
        {"type": "minecraft:rarity_filter", "chance": 300}, {"type": "minecraft:in_square"},
        {"type": "minecraft:surface_water_depth_filter", "max_water_depth": 0},
        {"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING_NO_LEAVES"}, {"type": "minecraft:biome"}]})
    # before vegetal_decoration, so the orchard stands first and the biome's own trees find no open sky over it
    w(D / f"neoforge/biome_modifier/add_{name}.json", {"type": "neoforge:add_features", "biomes": biomes,
      "features": f"mechanical:{name}", "step": "underground_decoration"})
print(len(orchards), "orchards:", " ".join(sorted(orchards)))
assert len(orchards) >= 30, "a fruit tree lost its orchard"
