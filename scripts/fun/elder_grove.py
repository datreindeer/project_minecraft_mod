# Elder Grove (docs/fun-biomes-plan.md step 4): exec'd by gen_world_biomes.py. The giants are a structure
# (worldgen/fun/ElderGrove); here the biome round them: deep moss and podzol, ferns, mushrooms and a few lesser trees.
BIOMES["elder_grove"] = ("old_growth_spruce_taiga", "Elder Grove", [M + "trees_old_growth_spruce_taiga", M + "patch_pumpkin"],
                         {"temperature": 0.35, "downfall": 0.8,
                          "effects": {"grass_color": "#6f9a55", "foliage_color": "#4f7f3a", "dry_foliage_color": "#7b5334", "water_color": "#3a6e78"}})
MATERIALS["elder_grove"] = {"top": pick((0.2, M + "podzol"), (0.05, M + "moss_block"), (-0.02, M + "coarse_dirt"))}
EXTRA["elder_grove"] = dict(
    # young trees between the giants, sparse so the old crowns are seen
    features={VEG: [trees("elder_grove_trees", [(M + "spruce_checked", 0.5)], M + "fancy_oak_checked", [(0, 3), (1, 3), (2, 1)])]},
    attributes={"minecraft:visual/sky_color": "#7fa6d8", "minecraft:visual/fog_color": "#b4c8b0",
                "minecraft:visual/fog_end_distance": {"argument": 0.85, "modifier": "multiply"},
                "minecraft:visual/ambient_particles": {"argument": [{"particle": {"type": M + "spore_blossom_air"}, "probability": 0.002}],
                                                       "modifier": "append"}})
