# Giants' Field (docs/fun-biomes-plan.md step 6): open windswept grassland with what the giants left. Run by exec inside
# gen_world_biomes.py. Blocks, loot and lang: gen_fun_giants_field.py; the monuments: worldgen/fun/GiantsField.java.
BIOMES["giants_field"] = ("plains", "Giants' Field",
                          [M + f for f in ("trees_plains", "flower_plains", "patch_pumpkin", "patch_sugar_cane")],
                          {"temperature": 0.6, "downfall": 0.4,
                           "effects": {"grass_color": "#a4ab5c", "foliage_color": "#8c9a48", "dry_foliage_color": "#8a6f42", "water_color": "#40688c"}})
# thin turf, bare coarse patches and old bone-white diorite gravel where the noise is high
MATERIALS["giants_field"] = {"top": pick((0.34, M + "coarse_dirt"))}
EXTRA["giants_field"] = dict(
    # one monument in every fifth chunk or so (never two in one), then the long grass, heather and the odd boulder
    features={SURFACE_STRUCTURES: [feature("giants_field_remains", {"type": "mechanical:giants_field"},
                                           [{"type": "minecraft:rarity_filter", "chance": 5}, {"type": "minecraft:in_square"},
                                            {"type": "minecraft:heightmap", "heightmap": "WORLD_SURFACE_WG"}, {"type": "minecraft:biome"}])],
              VEG: [scatter("giants_field_grass", {"state": weighted((M + "short_grass", 5), (M + "tall_grass", 4), (M + "fern", 1))}, 7, 24, 7),
                    scatter("giants_field_heather", {"state": {"id": S("heather")}}, 2, 24, 5, rarity=3),
                    outcrops("giants_field_boulders", M + "mossy_cobblestone", 1, 6)]},
    attributes={"minecraft:visual/sky_color": "#8fb0d8", "minecraft:visual/fog_color": "#ccd4cc"},
    join=["crow"],
    skip=["linden_plains", "ash_plains", "willow_lakeside"]  # no trees, and no plains orchards
         + [p.stem.removeprefix("add_") for p in (D / "mechanical/neoforge/biome_modifier").glob("add_orchard_*.json")],
    skip_tags=["has_structure/village_plains", "has_structure/pillager_outpost"])
