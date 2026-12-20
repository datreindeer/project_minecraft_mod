# Troll Wood (docs/fun-biomes-plan.md step 2): a dim, mossy Nordic troll forest. Run by gen_world_biomes.py.
# Crooked trees, mossy boulders (some troll-shaped) and hidden hollows are worldgen/fun/TrollWood.java.
BIOMES["troll_wood"] = ("dark_forest", "Troll Wood",
                        [M + f for f in ("dark_forest_vegetation", "forest_flowers", "flower_default", "patch_pumpkin")],
                        {"temperature": 0.35, "downfall": 0.8,
                         "effects": {"grass_color": "#5c7644", "foliage_color": "#4a6838", "dry_foliage_color": "#6b5334", "water_color": "#33524e"}})
MATERIALS["troll_wood"] = {"top": pick((0.2, M + "moss_block"), (0.02, M + "podzol")),
                           "slope": patches((noise(0.0), M + "mossy_cobblestone"), default=M + "stone")}
EXTRA["troll_wood"] = dict(
    features={
        SURFACE_STRUCTURES: [
            feature("troll_wood_rocks", {"type": "mechanical:troll_wood_rocks"},
                    [{"type": "minecraft:rarity_filter", "chance": 3}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
                     {"type": "minecraft:biome"}]),
            feature("troll_wood_hollow", {"type": "mechanical:troll_hollow"},
                    [{"type": "minecraft:rarity_filter", "chance": 20}, {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"},
                     {"type": "minecraft:biome"}])],
        VEG: [
            feature("troll_wood_trees", {"type": "mechanical:troll_wood_tree"},
                    [{"type": "minecraft:count", "count": 5}, {"type": "minecraft:in_square"},
                     {"type": "minecraft:surface_water_depth_filter", "max_water_depth": 0},
                     {"type": "minecraft:heightmap", "heightmap": "OCEAN_FLOOR"}, {"type": "minecraft:biome"}]),
            trees("troll_wood_spruces", [], M + "spruce_checked", [(0, 2), (1, 2), (2, 1)]),
            once("troll_wood_huge_mushroom", M + "huge_brown_mushroom", 6, heightmap="OCEAN_FLOOR"),
            once("troll_wood_fallen_log", M + "fallen_oak_tree", 3, heightmap="OCEAN_FLOOR"),
            scatter("troll_wood_undergrowth", {"state": weighted((M + "fern", 6), (M + "large_fern", 2), (M + "moss_carpet", 5),
                                                                 (M + "brown_mushroom", 1), (M + "red_mushroom", 1))}, 5, 18, 5)]},
    attributes={"minecraft:visual/sky_color": "#8497a0", "minecraft:visual/fog_color": "#687a70", "minecraft:visual/water_fog_color": "#16241f",
                "minecraft:visual/fog_end_distance": {"argument": 0.45, "modifier": "multiply"},
                "minecraft:visual/ambient_particles": {"argument": [{"particle": {"type": M + "mycelium"}, "probability": 0.002}],
                                                       "modifier": "append"}},
    join=["troll_stone_sleeper"])  # folklore.TrollStone: the sleeping troll that wakes when you chop wood

_count = lambda lo, hi: [{"type": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": lo, "max": hi}}]
_item = lambda name, weight, lo=1, hi=1: {"type": "minecraft:item", "name": name, "weight": weight, "modifier": _count(lo, hi)}
w(D / "mechanical/loot_table/chests/troll_hollow.json", {"type": "minecraft:chest", "pools": [
    {"rolls": {"type": "minecraft:uniform", "min": 3, "max": 5}, "entries": [
        _item("mechanical:copper_coin", 10, 3, 12), _item("mechanical:silver_coin", 3, 1, 3), _item("mechanical:troll_hair", 4, 1, 3),
        _item("minecraft:bone", 8, 1, 4), _item("mechanical:twine", 6, 1, 3), _item("minecraft:glow_berries", 5, 2, 5),
        _item("minecraft:brown_mushroom", 6, 1, 4), _item("mechanical:amber", 2), _item("minecraft:emerald", 1, 1, 2)]}],
    "random_sequence": "mechanical:chests/troll_hollow"})
