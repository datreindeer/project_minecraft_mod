# Sunken Forest (docs/fun-biomes-plan.md), run by gen_world_biomes.py. worldgen/fun/SunkenForest floods the land, plants
# the drowned trees and builds the ruins; here: the biome (from vanilla's mangrove swamp) and its clear turquoise water.
BIOMES["sunken_forest"] = ("mangrove_swamp", "Sunken Forest", [M + f for f in ("trees_mangrove", "patch_waterlily", "patch_dead_bush")],
                           # effects are replaced whole, so the template's murky "swamp" grass colouring goes too
                           {"effects": {"grass_color": "#7cbc58", "foliage_color": "#5cb044", "dry_foliage_color": "#7b5334",
                                        "water_color": "#38cfc0"}})
EXTRA["sunken_forest"] = dict(
    # no biome filter: it runs in every chunk the biome reaches and checks column by column
    features={VEG: [feature("sunken_forest_flood", {"type": "mechanical:sunken_forest"}, [])]},
    attributes={"minecraft:visual/sky_color": "#80bcff", "minecraft:visual/water_fog_color": "#1f8f8c",
                "minecraft:visual/water_fog_end_distance": {"argument": 1.8, "modifier": "multiply"}},
    join=["mallard", "mute_swan"])
