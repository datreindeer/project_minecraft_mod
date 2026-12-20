# Geyser Basin (docs/fun-biomes-plan.md step 3), exec'd inside gen_world_biomes.py. Java: worldgen/fun/GeyserBasin.java,
# GeyserFeatures.java; blocks: gen_fun_geyser_basin.py.
BIOMES["geyser_basin"] = ("plains", "Geyser Basin",
                          [M + f for f in ("patch_tall_grass_2", "patch_bush", "trees_plains", "flower_plains", "patch_grass_plain",
                                           "brown_mushroom_normal", "red_mushroom_normal", "patch_pumpkin", "patch_sugar_cane",
                                           "patch_firefly_bush_near_water", "lake_lava_surface")],
                          {"temperature": 0.3, "downfall": 0.6,
                           "effects": {"grass_color": "#8fa858", "foliage_color": "#6f8a4a", "water_color": "#2cc4c0"}})

# white sinter, yellow and orange crusts, and tufts of turf where the ground is cooler
MATERIALS["geyser_basin"] = {"top": {"type": "minecraft:sequence", "sequence": [
    {"type": "minecraft:condition", "if_true": c, "then_run": plain(b)} for c, b in (
        (noise(-1e9, -0.25), M + "grass_block"), (noise(0.5, n=M + "surface_swamp"), S("orange_sinter")),
        (noise(0.22, n=M + "ice"), S("yellow_sinter")))] + [plain(S("sinter"))]},
    "under": S("sinter"), "slope": S("sinter")}


def _geyser_piece(name, rarity):
    return feature(name, {"type": S(name)}, [{"type": "minecraft:rarity_filter", "chance": rarity}, {"type": "minecraft:in_square"},
                                             {"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING_NO_LEAVES"},
                                             {"type": "minecraft:biome"}])


EXTRA["geyser_basin"] = dict(
    # set pieces before the vegetation, the big ones first so they get the flat ground
    features={SURFACE_STRUCTURES: [_geyser_piece("sinter_terraces", 12), _geyser_piece("geyser_hot_spring", 2),
                                   _geyser_piece("geyser", 4), _geyser_piece("sulfur_vents", 3)],
              VEG: [trees("geyser_basin_pines", [], S("pine_checked"), [(0, 8), (1, 1)]),
                    scatter("geyser_basin_tufts", {"state": weighted((M + "short_grass", 5), (M + "fern", 1))}, 3, 12, 5,
                            on={"type": "minecraft:matching_blocks", "offset": [0, -1, 0], "blocks": M + "grass_block"})]},
    attributes={"minecraft:visual/sky_color": "#8fb4dc", "minecraft:visual/fog_color": "#dfe6e4",
                "minecraft:visual/water_fog_color": "#147a82",
                "minecraft:visual/fog_end_distance": {"argument": 0.85, "modifier": "multiply"}},
    no_creatures=[M + "donkey", M + "pig", M + "chicken"])
