# Glowing Marsh (docs/fun-biomes-plan.md step 7), exec'd inside gen_world_biomes.py. A dim swamp: no trees, black-green
# water, mud and moss. The pools, tussocks, lantern mushrooms and glowing plants are one Java feature (worldgen/fun/
# GlowingMarsh), once per chunk; it comes first in its step so vanilla's lily pads and seagrass land in its pools.
BIOMES["glowing_marsh"] = ("swamp", "Glowing Marsh",
    [M + f for f in ("lake_lava_surface", "trees_swamp", "flower_swamp", "patch_dead_bush", "patch_pumpkin")],
    {"temperature": 0.7, "downfall": 0.9,
     "effects": {"grass_color": "#4d6e4a", "foliage_color": "#466640", "dry_foliage_color": "#6a5438", "water_color": "#1f3a38"}})
MATERIALS["glowing_marsh"] = {"top": pick((0.25, M + "mud"), (0.08, M + "moss_block")), "wet": M + "mud", "under": M + "dirt"}
EXTRA["glowing_marsh"] = dict(
    features={VEG: [feature("glowing_marsh_ground", {"type": "mechanical:glowing_marsh"}, [])]},
    attributes={**music(M + "music.overworld.swamp"), "minecraft:visual/sky_color": "#7394b8", "minecraft:visual/fog_color": "#8fa6a0",
                "minecraft:visual/fog_end_distance": {"argument": 0.65, "modifier": "multiply"},
                "minecraft:visual/water_fog_color": "#0a1614"})
