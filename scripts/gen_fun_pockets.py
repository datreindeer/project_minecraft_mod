"""Small finds between the big things (worldgen/fun/Pockets, docs/fun-biomes-plan.md): flower glade, still tarn, old cairn,
giant grove, fairy ring, hollow log. Writes their features, placements, biome modifiers and the cairn's loot."""
import json
from pathlib import Path

D = Path(__file__).resolve().parent.parent / "src/main/resources/data/mechanical"


def w(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8", newline="\n")


def mc(*names):
    return [f"minecraft:{n}" for n in names]


def mod(*names):
    return [f"mechanical:{n}" for n in names]


def wood(tree):
    ns = "minecraft" if tree in ("oak", "spruce", "birch") else "mechanical"
    return {"log": f"{ns}:{tree}_log", "leaves": f"{ns}:{tree}_leaves"}


FOREST = mc("forest", "flower_forest")
BIRCH = mc("birch_forest", "old_growth_birch_forest")
TAIGA = mc("taiga", "snowy_taiga", "old_growth_pine_taiga", "old_growth_spruce_taiga")

# name: (kind, rarity in chunks, step, biomes, wood). underground_decoration runs before the trees, so they keep off what
# already stands; the glade comes after them (vegetal_decoration) and takes away the ones in its way.
POCKETS = {
    "flower_glade": ("flower_glade", 700, "vegetal_decoration",
                     FOREST + BIRCH + mc("dark_forest") + mod("deciduous_forest", "hazel_meadow"), None),
    "still_tarn": ("still_tarn", 700, "underground_decoration",
                   TAIGA + mc("windswept_forest") + mod("pine_heath", "peat_bog", "glacial_moraine", "slate_highlands"), None),
    "old_cairn": ("old_cairn", 600, "underground_decoration",
                  mc("plains", "meadow", "snowy_plains", "windswept_hills", "windswept_gravelly_hills")
                  + mod("chalk_downs", "slate_highlands", "mammoth_steppe", "limestone_karst"), None),
    "giant_grove_oak": ("giant_grove", 1500, "underground_decoration", mc("forest", "flower_forest"), "oak"),
    "giant_grove_beech": ("giant_grove", 1500, "underground_decoration", mod("deciduous_forest"), "beech"),
    "giant_grove_spruce": ("giant_grove", 1500, "underground_decoration", TAIGA, "spruce"),
    "fairy_ring": ("fairy_ring", 900, "vegetal_decoration",
                   BIRCH + mc("dark_forest") + mod("deciduous_forest", "hazel_meadow", "willow_fen"), None),
    "hollow_log_oak": ("hollow_log", 800, "underground_decoration", FOREST + mc("dark_forest") + mc("swamp"), "oak"),
    "hollow_log_beech": ("hollow_log", 800, "underground_decoration", mod("deciduous_forest"), "beech"),
    "hollow_log_spruce": ("hollow_log", 800, "underground_decoration", TAIGA, "spruce"),
}

for name, (kind, chance, step, biomes, tree) in POCKETS.items():
    missing = [b for b in biomes if b.startswith("mechanical:") and not (D / f"worldgen/biome/{b.split(':')[1]}.json").exists()]
    assert not missing, f"{name}: no such biomes {missing}"
    w(D / f"worldgen/feature/{name}.json", {"type": "mechanical:pocket", "kind": kind, **(wood(tree) if tree else {})})
    w(D / f"worldgen/placed_feature/{name}.json", {"feature": f"mechanical:{name}", "placement": [
        {"type": "minecraft:rarity_filter", "chance": chance}, {"type": "minecraft:in_square"},
        {"type": "minecraft:surface_water_depth_filter", "max_water_depth": 0},
        {"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING_NO_LEAVES"}, {"type": "minecraft:biome"}]})
    w(D / f"neoforge/biome_modifier/add_{name}.json", {"type": "neoforge:add_features", "biomes": biomes,
      "features": f"mechanical:{name}", "step": step})


def item(name, weight, low=1, high=1):
    entry = {"type": "minecraft:item", "name": name, "weight": weight}
    if high > 1:
        entry["modifier"] = [{"type": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": low, "max": high}}]
    return entry


w(D / "loot_table/chests/old_cairn.json", {"type": "minecraft:chest", "pools": [
    {"rolls": {"type": "minecraft:uniform", "min": 3, "max": 5}, "entries": [
        item("mechanical:copper_coin", 10, 3, 9), item("mechanical:silver_coin", 3, 1, 3), item("mechanical:amber", 3, 1, 3),
        item("mechanical:garnet", 1), item("mechanical:bone_arrow", 5, 3, 7), item("minecraft:flint", 5, 2, 5),
        item("minecraft:bone", 4, 1, 4), item("mechanical:antler", 2)]},
    {"rolls": 1, "entries": [item("mechanical:gold_coin", 1, 1, 2), {"type": "minecraft:empty", "weight": 5}]}],
    "random_sequence": "mechanical:chests/old_cairn"})
print(len(POCKETS), "pockets ok")
