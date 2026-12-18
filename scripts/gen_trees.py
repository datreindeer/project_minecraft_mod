"""Willow, ash, hazel, pine and yew (Trees.java): their tree features and where they grow, plus the tree extras:
Beechnuts from beech leaves, Hazelnuts from hazel leaves, Pine Resin (knife on a pine log, Trees.java) and the Resin Torch recipe.
The wood sets themselves (blockstates, models, loot, tags, recipes, stripping) come from gen_data.py's NEW_WOODS.
Every species also gets `mechanical:<tree>_checked` (the feature with only the sapling-survival check, vanilla's
`*_checked` style) for biomes to put in their own tree lists; `mechanical:<tree>` is the tree feature (saplings grow it).
Textures: scripts/gen_wood_textures.py (then gen_firewood.py, gen_rough_log_textures.py, gen_leaf_litter_textures.py).
Generator order: ... gen_soot.py, gen_phantom.py, gen_trees.py, gen_block_items.py, gen_registry.py.
Run: python scripts/gen_trees.py"""
import json
import random
from pathlib import Path
from fruit_homes import HOMES
from orchard_table import WOOD_TAIL, ORCHARD_FRUIT

ROOT = Path(__file__).resolve().parent.parent / "src/main/resources"
A, D = ROOT / "assets/mechanical", ROOT / "data"
ALL_TREES = ["aspen", "alder", "beech", "linden", "willow", "ash", "hazel", "pine", "yew", "rowan", "bird_cherry", "wild_apple", "plum", "olive",
             "date_palm", "bitter_orange"] + WOOD_TAIL


def w(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n")


def merge(path, obj):
    old = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {}
    old.update(obj)
    path.write_text(json.dumps(old, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def tag_add(path, *values):
    old = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {"values": []}
    old["values"] += [v for v in values if v not in old["values"]]
    w(path, old)


# ---- tree features (same layout as gen_data.py's tree_feature) ----
def tree_feature(x, trunk, foliage, size=None, log=None, trunk_block=None):
    w(D / f"mechanical/worldgen/feature/{x}.json", {"type": "minecraft:tree", "below_trunk_provider": "minecraft:soil_beneath_tree",
        "decorators": [], "foliage_placer": foliage, "ignore_vines": True,
        "foliage_provider": {"id": f"mechanical:{x}_leaves", "properties": {"distance": "7", "persistent": "false", "waterlogged": "false"}},
        "minimum_size": size or {"type": "minecraft:two_layers_feature_size"}, "trunk_placer": trunk,
        "trunk_provider": {"id": trunk_block} if trunk_block else {"id": f"mechanical:{log or x}_log", "properties": {"axis": "y"}}})


trunk = lambda kind, base, a, b=0: {"type": kind, "base_height": base, "height_rand_a": a, "height_rand_b": b}
FANCY_SIZE = {"type": "minecraft:two_layers_feature_size", "limit": 0, "min_clipped_height": 5, "upper_size": 0}
# willow: branched trunk, every branch end a flat leaf umbrella shedding curtains up to 3 blocks long (TreeShapes)
tree_feature("willow", trunk("minecraft:fancy_trunk_placer", 7, 3),
             {"type": "mechanical:weeping_foliage_placer", "radius": 3, "offset": 1, "height": 1, "hang_length": 3}, FANCY_SIZE)
# ash: tall straight trunk 10-15, high oval open crown
tree_feature("ash", trunk("minecraft:straight_trunk_placer", 10, 3, 2),
             {"type": "minecraft:fancy_foliage_placer", "radius": 2, "offset": 2, "height": 4})
# hazel: 3-5 thin stems from one stool, 4-6 tall, each with a small bushy crown (TreeShapes)
tree_feature("hazel", trunk("mechanical:multi_stem_trunk_placer", 3, 2, 1),
             {"type": "minecraft:blob_foliage_placer", "radius": 2, "offset": 0, "height": 2})
# pine: tall bare trunk 11-15 that may fork near the top, flat umbrella crowns (Scots pine)
tree_feature("pine", trunk("minecraft:forking_trunk_placer", 10, 3, 2),
             {"type": "minecraft:acacia_foliage_placer", "radius": 2, "offset": 0}, {"type": "minecraft:two_layers_feature_size", "upper_size": 2})
# yew: short thick (2x2) trunk with side limbs, low, broad and dense
tree_feature("yew", trunk("minecraft:dark_oak_trunk_placer", 4, 2, 1),
             {"type": "minecraft:dark_oak_foliage_placer", "radius": 0, "offset": 0},
             {"type": "minecraft:three_layers_feature_size", "upper_size": 2})
# acacia (vanilla's feature overridden, so worldgen and saplings both get it): umbrella thorn, forked or leaning limbs
# under thin flat crowns at different heights (TreeShapes)
w(D / "minecraft/worldgen/feature/acacia.json", {"type": "minecraft:tree", "below_trunk_provider": "minecraft:soil_beneath_tree",
    "decorators": [], "ignore_vines": True, "minimum_size": {"type": "minecraft:two_layers_feature_size", "upper_size": 2},
    "trunk_placer": trunk("mechanical:umbrella_trunk_placer", 7, 2),
    "foliage_placer": {"type": "mechanical:umbrella_foliage_placer", "radius": 4, "offset": 0},
    "foliage_provider": {"id": "minecraft:acacia_leaves", "properties": {"distance": "7", "persistent": "false", "waterlogged": "false"}},
    "trunk_provider": {"id": "minecraft:acacia_log", "properties": {"axis": "y"}}})

# ---- fruit trees (Trees.FRUIT_KINDS, leaves FruitLeavesBlock; docs/flora-and-food-plan.md section 4) ----
uniform = lambda lo, hi: {"type": "minecraft:uniform", "min_inclusive": lo, "max_inclusive": hi}
wl = lambda *vals: {"type": "minecraft:weighted_list", "distribution": [{"data": v, "weight": 1} for v in vals]}


def cherry_trunk(base, rand, branches, length, start, end=(-1, 0)):
    """vanilla's cherry trunk: a short bole forking into crooked side limbs that each carry a crown"""
    return {"type": "minecraft:cherry_trunk_placer", "base_height": base, "height_rand_a": rand, "height_rand_b": 0,
            "branch_count": wl(*branches), "branch_horizontal_length": uniform(*length),
            "branch_start_offset_from_top": {"min_inclusive": start[0], "max_inclusive": start[1]},
            "branch_end_offset_from_top": uniform(*end)}


def cherry_crown(radius, height, holes, hanging=0.1):
    """ragged crowns: corners and the wide bottom layer broken up, a few hanging leaves"""
    return {"type": "minecraft:cherry_foliage_placer", "radius": radius, "offset": 0, "height": height, "corner_hole_chance": holes,
            "wide_bottom_layer_hole_chance": holes, "hanging_leaves_chance": hanging, "hanging_leaves_extension_chance": 0.3}


# rowan: slim trunk with a few short limbs (fancy oak's branching), an upright airy oval crown
tree_feature("rowan", trunk("minecraft:fancy_trunk_placer", 6, 4), {"type": "minecraft:fancy_foliage_placer", "radius": 2, "offset": 3, "height": 4},
             {"type": "minecraft:two_layers_feature_size", "limit": 0, "min_clipped_height": 5, "upper_size": 0})
# bird cherry: a few leaning stems from one stool, each a loose umbrella shedding short drooping curtains (the willow's placer)
tree_feature("bird_cherry", trunk("mechanical:multi_stem_trunk_placer", 4, 2, 1),
             {"type": "mechanical:weeping_foliage_placer", "radius": 2, "offset": 1, "height": 1, "hang_length": 2})
# wild apple: a low crooked bole forking into 2-3 wide limbs, a low broad ragged crown
tree_feature("wild_apple", cherry_trunk(3, 1, (2, 3), (2, 3), (-2, -1)), cherry_crown(3, 4, 0.45, 0.12),
             {"type": "minecraft:two_layers_feature_size", "upper_size": 2})
# plum: small tree, short limbs, small rounded crown
tree_feature("plum", trunk("minecraft:fancy_trunk_placer", 4, 2), {"type": "minecraft:fancy_foliage_placer", "radius": 2, "offset": 3, "height": 3},
             {"type": "minecraft:two_layers_feature_size", "limit": 0, "min_clipped_height": 3, "upper_size": 0})
# olive: a short gnarled bole splitting into leaning stems, each with a small open crown full of holes
tree_feature("olive", trunk("mechanical:multi_stem_trunk_placer", 3, 1, 1),
             {"type": "minecraft:random_spread_foliage_placer", "radius": 2, "offset": 0, "foliage_height": 2, "leaf_placement_attempts": 22})
# date palm: a tall, slender, gently curving trunk and a crown of rising, arching and drooping fronds (DatePalm, through TreeShapes)
tree_feature("date_palm", trunk("mechanical:curved_trunk_placer", 7, 3, 1), {"type": "mechanical:palm_foliage_placer", "radius": 4, "offset": 0},
             trunk_block="mechanical:date_palm_trunk")  # the slender trunk (DatePalm); the crown's shape is fixed, radius unused
# bitter orange: a small evergreen with a short smooth bole and one dense, rounded, glossy crown down to head height
tree_feature("bitter_orange", trunk("minecraft:straight_trunk_placer", 2, 1),
             {"type": "minecraft:blob_foliage_placer", "radius": 2, "offset": 0, "height": 4})
# apple (grafted; leaves Trees.APPLE_LEAVES on wild apple wood): the wild apple's crooked limbs, a fuller, tidier crown
tree_feature("apple", cherry_trunk(3, 1, (2, 3), (2, 3), (-2, -1)), cherry_crown(3, 4, 0.25, 0.08),
             {"type": "minecraft:two_layers_feature_size", "upper_size": 2}, log="wild_apple")

# ---- the orchard (orchard_table.py; Trees.FRUIT_KINDS): crown shapes from the same vanilla/our placers ----
# (vanilla's cherry placers want a crown height of at least 4 and limbs at least 2 long)
# pear: a tall upright oval on a straight-ish bole with a few limbs
tree_feature("pear", trunk("minecraft:fancy_trunk_placer", 6, 3), {"type": "minecraft:fancy_foliage_placer", "radius": 2, "offset": 3, "height": 5},
             {"type": "minecraft:two_layers_feature_size", "limit": 0, "min_clipped_height": 5, "upper_size": 0})
# sweet cherry: taller than the wild apple, a few strong limbs, an open rounded crown
tree_feature("sweet_cherry", cherry_trunk(5, 1, (2, 3), (2, 3), (-2, -1)), cherry_crown(3, 4, 0.35, 0.1),
             {"type": "minecraft:two_layers_feature_size", "upper_size": 2})
# lemon: a small evergreen like the bitter orange, a little taller and looser
tree_feature("lemon", trunk("minecraft:straight_trunk_placer", 3, 1), {"type": "minecraft:blob_foliage_placer", "radius": 2, "offset": 0, "height": 3})
# clementine: a low dense evergreen bush-tree
tree_feature("clementine", trunk("minecraft:straight_trunk_placer", 1, 1), {"type": "minecraft:blob_foliage_placer", "radius": 2, "offset": 0, "height": 3})
# walnut: a big tree, tall bole and a broad high crown on long limbs
tree_feature("walnut", trunk("minecraft:fancy_trunk_placer", 8, 4), {"type": "minecraft:fancy_foliage_placer", "radius": 2, "offset": 4, "height": 4},
             FANCY_SIZE)
# chestnut: a massive short bole (2x2) with heavy limbs and a wide dense dome
tree_feature("chestnut", trunk("minecraft:dark_oak_trunk_placer", 6, 2, 1), {"type": "minecraft:dark_oak_foliage_placer", "radius": 0, "offset": 0},
             {"type": "minecraft:three_layers_feature_size", "upper_size": 2})
# quince: a little crooked tree, low twisting limbs, a small ragged crown
tree_feature("quince", cherry_trunk(2, 1, (2, 2), (2, 2), (-1, 0)), cherry_crown(2, 4, 0.45, 0.08),
             {"type": "minecraft:two_layers_feature_size", "upper_size": 1})
# mulberry: low and wide, spreading limbs, leaves hanging off the crown edge
tree_feature("mulberry", cherry_trunk(3, 1, (2, 3), (2, 3), (-2, -1)), cherry_crown(3, 4, 0.4, 0.25),
             {"type": "minecraft:two_layers_feature_size", "upper_size": 2})
# medlar: a few short stems from one stool, small flat-topped crowns
tree_feature("medlar", trunk("mechanical:multi_stem_trunk_placer", 3, 1, 1), {"type": "minecraft:blob_foliage_placer", "radius": 2, "offset": 0, "height": 2})
# peach: a small open bowl of a tree
tree_feature("peach", trunk("minecraft:fancy_trunk_placer", 3, 2), {"type": "minecraft:fancy_foliage_placer", "radius": 2, "offset": 2, "height": 3},
             {"type": "minecraft:two_layers_feature_size", "limit": 0, "min_clipped_height": 3, "upper_size": 0})
# apricot: short crooked limbs, a small round crown
tree_feature("apricot", cherry_trunk(3, 1, (2, 3), (2, 2), (-1, 0)), cherry_crown(2, 4, 0.45, 0.05),
             {"type": "minecraft:two_layers_feature_size", "upper_size": 1})
# almond: an airy, open crown full of gaps on a straight bole
tree_feature("almond", trunk("minecraft:straight_trunk_placer", 3, 2),
             {"type": "minecraft:random_spread_foliage_placer", "radius": 2, "offset": 0, "foliage_height": 2, "leaf_placement_attempts": 30})
# pomegranate: shrubby, several thin stems, small loose crowns
tree_feature("pomegranate", trunk("mechanical:multi_stem_trunk_placer", 2, 1, 1),
             {"type": "minecraft:random_spread_foliage_placer", "radius": 2, "offset": 0, "foliage_height": 2, "leaf_placement_attempts": 20})

# ---- the far orchard: our limbed trunk and leaf lobes (TreeShapes), each tree its own habit ----
def limbed(base, rand, limbs, length, rise, leader=0, flare=False):
    return {**trunk("mechanical:limbed_trunk_placer", base, rand), "limbs": uniform(*limbs), "length": uniform(*length), "rise": rise,
            "leader": leader, "flare": flare}


def lobe(radius, up, down, ragged, hang=0, tiers=False):
    return {"type": "mechanical:lobe_foliage_placer", "radius": radius, "offset": 0, "up": up, "down": down, "ragged": ragged,
            "hang": hang, "tiers": tiers}


ROOMY = {"type": "minecraft:two_layers_feature_size", "upper_size": 2}
# fig: splits just off the ground into long, nearly level limbs: low, wide, sprawling
tree_feature("fig", limbed(2, 1, (3, 4), (3, 3), 0.6, leader=2), lobe(2, 2, 1, 0.3), ROOMY)
# sour cherry: a short smooth bole under one small round head with drooping twigs
tree_feature("sour_cherry", trunk("minecraft:straight_trunk_placer", 3, 1), lobe(2, 2, 1, 0.25, hang=2))
# persimmon: a straight upright trunk and a tall, closed, egg-shaped crown
tree_feature("persimmon", trunk("minecraft:straight_trunk_placer", 6, 2), lobe(3, 3, 2, 0.15, hang=1))
# damson: a bole forking into two steep arms round a leader, three small crowns at different heights
tree_feature("damson", limbed(3, 1, (2, 2), (2, 2), 0.9, leader=4), lobe(2, 2, 1, 0.3))
# mango: the big one: a tall bole, four rising limbs and a leader under a deep, dense dome
tree_feature("mango", limbed(4, 2, (4, 4), (3, 3), 0.8, leader=3), lobe(3, 2, 1, 0.1, hang=1), ROOMY)
# pistachio: a short bole with two or three crooked arms carrying flat, open plates
tree_feature("pistachio", limbed(2, 1, (2, 3), (3, 4), 0.75), lobe(3, 1, 0, 0.45), ROOMY)
# avocado: tall and narrow, a column of leaf on short upward limbs
tree_feature("avocado", limbed(4, 2, (2, 3), (1, 2), 1.2, leader=4), lobe(2, 2, 2, 0.2))
# lime: a low many-limbed bush of a tree, leaves almost to the ground
tree_feature("lime", limbed(3, 0, (3, 4), (1, 2), 0.75, leader=2), lobe(2, 1, 1, 0.2))
# carob: a massive flared bole, heavy level limbs and a broad dome, flat underneath
tree_feature("carob", limbed(4, 1, (4, 5), (3, 4), 0.35, leader=2, flare=True), lobe(3, 2, 0, 0.15), ROOMY)
# cornelian cherry: a thicket-like small tree of several thin stems, rounded heads
tree_feature("cornelian_cherry", trunk("mechanical:multi_stem_trunk_placer", 3, 1, 1), lobe(2, 2, 1, 0.3))
# pawpaw: a slim straight pole with flat whorls of big leaves in tiers, narrow on top
tree_feature("pawpaw", trunk("minecraft:straight_trunk_placer", 6, 2), lobe(3, 1, 4, 0.2, tiers=True))

# moonwood (magic, Trees.MoonwoodLog/MoonwoodLeaves; shape in TreeShapes.MoonwoodTrunkPlacer/MoonwoodFoliagePlacer): a bole flared
# at the foot with roots along the ground, limbs that climb out on curves and fork, irregular rounded crowns with ragged
# undersides and trailing strands; one leaf in six blossoming (flowering_moonwood_leaves); violet litter and moonwort beneath
MOON_LITTER = {"type": "minecraft:weighted", "entries": [{"data": {"id": "mechanical:moonwood_leaf_litter",
    "properties": {"facing": f, "segment_amount": str(n)}}, "weight": 1} for f in ("north", "east", "south", "west") for n in (1, 2, 3)]}
w(D / "mechanical/worldgen/feature/moonwood.json", {"type": "minecraft:tree", "below_trunk_provider": "minecraft:soil_beneath_tree",
    "decorators": [{"type": "minecraft:place_on_ground", "block_state_provider": MOON_LITTER, "height": 2, "radius": 5, "tries": 64},
                   {"type": "minecraft:place_on_ground", "block_state_provider": {"id": "mechanical:moonwort"}, "height": 2, "radius": 4, "tries": 10}],
    "foliage_placer": {"type": "mechanical:moonwood_foliage_placer", "radius": uniform(2, 3), "offset": 0, "hang_length": 3},
    "ignore_vines": True,
    "foliage_provider": {"type": "minecraft:weighted", "entries": [{"data": "mechanical:moonwood_leaves", "weight": 5},
                                                                   {"data": "mechanical:flowering_moonwood_leaves", "weight": 1}]},
    "minimum_size": {"type": "minecraft:two_layers_feature_size", "limit": 1, "upper_size": 2},
    "trunk_placer": trunk("mechanical:moonwood_trunk_placer", 7, 3, 1),
    "trunk_provider": {"id": "mechanical:moonwood_log", "properties": {"axis": "y"}}})

# ---- placed features ----
survives = lambda x: {"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:would_survive", "state": f"mechanical:{x}_sapling"}}
for x in ALL_TREES:  # for biomes' own tree lists (random_selector etc.), like vanilla's oak_checked
    w(D / f"mechanical/worldgen/placed_feature/{x}_checked.json", {"feature": f"mechanical:{x}", "placement": [survives(x)]})

weighted = lambda *counts: {"type": "minecraft:count", "count": {"type": "minecraft:weighted_list",
                            "distribution": [{"data": n, "weight": wt} for n, wt in counts]}}
rarity = lambda chance: {"type": "minecraft:rarity_filter", "chance": chance}
# water within 3 blocks of the trunk, one block down (a lake or stream shore)
NEAR_WATER = {"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:any_of", "predicates": [
    {"type": "minecraft:matching_fluids", "fluids": "minecraft:water", "offset": [dx, -1, dz]}
    for dx in range(-3, 4) for dz in range(-3, 4) if 0 < abs(dx) + abs(dz) <= 4]}}
FOREST = ["minecraft:forest", "minecraft:flower_forest"]
TAIGA = ["minecraft:taiga", "minecraft:snowy_taiga", "minecraft:old_growth_pine_taiga"]
# placed feature -> (tree, frequency per chunk, biomes[, extra filters]); placed on the ground, under any canopy (trees grow through leaves)
TREE_PLACEMENTS = {
    "willow_waterside": ("willow", weighted((0, 1), (1, 1), (2, 1)), ["minecraft:river", "minecraft:swamp"], []),
    "willow_lakeside": ("willow", weighted((0, 1), (2, 1)), FOREST + ["minecraft:plains", "minecraft:meadow", "minecraft:birch_forest"], [NEAR_WATER]),
    "ash_forest": ("ash", weighted((0, 2), (1, 1)), FOREST),
    "ash_plains": ("ash", rarity(14), ["minecraft:plains", "minecraft:meadow"]),
    "pine_taiga": ("pine", weighted((0, 1), (1, 1)), TAIGA),
    "pine_windswept": ("pine", weighted((0, 1), (1, 1)), ["minecraft:windswept_forest", "minecraft:windswept_hills"]),
    "yew_old_growth": ("yew", rarity(4), ["minecraft:old_growth_spruce_taiga", "minecraft:old_growth_pine_taiga", "minecraft:windswept_forest"]),
    "yew_forest": ("yew", rarity(16), ["minecraft:taiga", "minecraft:dark_forest"]),
}
# moonwood: one tree in thousands of chunks, in every overworld biome, on any firm ground (sand, stone, snow, not only grass);
# never on ice, and never inside The Old Ward (TreeShapes.MoonwoodTrunkPlacer)
FIRM_GROUND = {"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": [
    {"type": "minecraft:has_sturdy_face", "offset": [0, -1, 0], "direction": "up"},
    {"type": "minecraft:not", "predicate": {"type": "minecraft:matching_block_tag", "offset": [0, -1, 0], "tag": "minecraft:ice"}}]}}
TREE_PLACEMENTS["moonwood_wild"] = ("moonwood", rarity(2500), "#minecraft:is_overworld", [FIRM_GROUND])
ANY_GROUND = {"moonwood_wild"}  # no sapling check: FIRM_GROUND instead
# fruit trees: scattered single trees, never forests of them, each in its home biomes only (fruit_homes.py)
FRUIT_PLACEMENTS = {
    "rowan_forest": ("rowan", rarity(3)), "rowan_upland": ("rowan", rarity(5)),
    "bird_cherry_waterside": ("bird_cherry", weighted((0, 2), (1, 1))),
    "wild_apple_forest": ("wild_apple", rarity(8)),
    "plum_plains": ("plum", rarity(10)),
    # the gorge is mostly bare marble cliff: most tries land on stone and fail, so many tries for the soil ledges (flora3 survey)
    "olive_gorge": ("olive", weighted((1, 1), (2, 1), (3, 1))),
    "date_palm_oasis": ("date_palm", weighted((0, 1), (1, 1)), [NEAR_WATER]),
    "date_palm_desert": ("date_palm", rarity(40)),
    # warm: the Eastern Caravan sells the citrus saplings (they grow only in a warm biome, Trees.warmEnoughForCitrus)
    "bitter_orange_savanna": ("bitter_orange", rarity(30)),
    "pear_meadow": ("pear", rarity(6)),
    "sweet_cherry_woods": ("sweet_cherry", rarity(10)),
    "walnut_plains": ("walnut", rarity(8)),
    "chestnut_forest": ("chestnut", rarity(5)),
    "quince_downs": ("quince", rarity(10)),
    "medlar_meadow": ("medlar", rarity(12)),
    "mulberry_waterside": ("mulberry", rarity(8), [NEAR_WATER]),
    "lemon_gorge": ("lemon", rarity(7)),
    "clementine_savanna": ("clementine", rarity(30)),
    "pomegranate_badlands": ("pomegranate", rarity(10), [FIRM_GROUND]),
    "almond_karst": ("almond", rarity(8)),
    "apricot_karst": ("apricot", rarity(10)),
    "peach_savanna": ("peach", rarity(30)),
    "fig_gorge": ("fig", weighted((0, 1), (1, 1))),  # like the olive: most tries land on bare marble
    "sour_cherry_woods": ("sour_cherry", rarity(14)),
    "persimmon_savanna": ("persimmon", rarity(30)),
    "damson_plains": ("damson", rarity(14)),
    "mango_jungle": ("mango", rarity(6)),
    "avocado_jungle_edge": ("avocado", rarity(5)),
    "lime_jungle": ("lime", rarity(8)),
    "pistachio_badlands": ("pistachio", rarity(10), [FIRM_GROUND]),
    "carob_gorge": ("carob", rarity(8)),
    "cornelian_cherry_karst": ("cornelian_cherry", rarity(10)),
    "pawpaw_waterside": ("pawpaw", rarity(8), [NEAR_WATER]),
}
TREE_PLACEMENTS.update({name: (x, freq, HOMES[name], *extra) for name, (x, freq, *extra) in FRUIT_PLACEMENTS.items()})
ANY_GROUND |= {"pomegranate_badlands", "pistachio_badlands"}  # badlands ground is red sand and terracotta: any firm ground
for name, (x, freq, biomes, *extra) in TREE_PLACEMENTS.items():
    extra = extra[0] if extra else []
    w(D / f"mechanical/worldgen/placed_feature/{name}.json", {"feature": f"mechanical:{x}", "placement": [
        freq, {"type": "minecraft:in_square"}, {"type": "minecraft:surface_water_depth_filter", "max_water_depth": 0},
        {"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING_NO_LEAVES"}, {"type": "minecraft:biome"}, *extra, *([] if name in ANY_GROUND else [survives(x)])]})
    w(D / f"mechanical/neoforge/biome_modifier/add_{name}.json", {"type": "neoforge:add_features", "biomes": biomes,
        "features": f"mechanical:{name}", "step": "vegetal_decoration"})

# ---- nuts from leaves: a pool on top of the leaves' sapling/stick loot (not when sheared or silk-touched) ----
NOT_SHEARED = {"type": "minecraft:inverted", "term": {"type": "minecraft:any_of", "terms": ["minecraft:tool/can_shear", "minecraft:tool/can_silk_touch"]}}
for tree, nut, chance in (("beech", "mechanical:beechnuts", 0.06), ("hazel", "mechanical:hazelnuts", 0.06), ("yew", "mechanical:yew_arils", 0.08)):
    path = D / f"mechanical/loot_table/blocks/{tree}_leaves.json"
    loot = json.loads(path.read_text(encoding="utf-8"))
    loot["pools"] = [p for p in loot["pools"] if p.get("entries", [{}])[0].get("name") != nut]  # rerunnable
    loot["pools"].append({"rolls": 1, "condition": {"type": "minecraft:all_of", "terms": [NOT_SHEARED, {"type": "minecraft:survives_explosion"},
        {"type": "minecraft:random_chance", "chance": chance}]}, "entries": [{"type": "minecraft:item", "name": nut}]})
    w(path, loot)

# ---- fruit leaves: a model per stage (leaves, blossom, unripe, ripe), fruit when broken ripe ----
FRUIT = {"rowan": "rowan_berries", "bird_cherry": "bird_cherries", "wild_apple": "crab_apple", "plum": "wild_plums", "olive": "olives",
         "date_palm": "dates", "bitter_orange": "bitter_oranges", "apple": "minecraft:apple"}  # Trees.FRUIT_KINDS, Trees.APPLE_LEAVES
FRUIT.update({t: f for t, (f, _) in ORCHARD_FRUIT.items()})
fruit_id = lambda f: f if ":" in f else f"mechanical:{f}"
LOOKS = ["", "_blossom", "_unripe", "_ripe"]
TEX = ROOT / "assets/mechanical/textures/block"


def frond(name, tex):
    """A date palm frond block: the frond seen from above (#top, a flat plane high in the block) and its leaflet tips,
    flower strands or date bunches hanging under it (#hang, two crossed planes), so a crown of these reads as thin
    drooping fronds rather than leaf cubes."""
    cross = [{"from": [0.8, 0, 8], "to": [15.2, 11, 8], "shade": False, "rotation": {"origin": [8, 8, 8], "axis": "y", "angle": ang, "rescale": True},
              "faces": {d: {"uv": [0, 5, 16, 16], "texture": "#hang"} for d in ("north", "south")}} for ang in (45, -45)]
    top = [{"from": [-2, 11, -2], "to": [18, 11, 18], "shade": False, "faces": {d: {"uv": [0, 0, 16, 16], "texture": "#top"} for d in ("up", "down")}}]
    w(A / f"models/block/{name}.json", {"ambientocclusion": False, "textures": {"particle": "mechanical:block/date_palm_leaves_top",
        "top": "mechanical:block/date_palm_leaves_top", "hang": f"mechanical:block/{tex}"}, "elements": top + cross})


# the grafted apple: its own leaves and sapling, the rest wild apple's (seedlings from its leaves come up wild again)
for src, dst in (("blockstates/wild_apple_sapling.json", "blockstates/apple_sapling.json"),
                 ("blockstates/potted_wild_apple_sapling.json", "blockstates/potted_apple_sapling.json"),
                 ("models/block/wild_apple_sapling.json", "models/block/apple_sapling.json"),
                 ("models/block/potted_wild_apple_sapling.json", "models/block/potted_apple_sapling.json"),
                 ("models/item/wild_apple_sapling.json", "models/item/apple_sapling.json"), ("items/wild_apple_sapling.json", "items/apple_sapling.json")):
    (A / dst).write_text((A / src).read_text(encoding="utf-8").replace("wild_apple_sapling", "apple_sapling"), encoding="utf-8")
for kind in ("", "potted_"):
    path = D / f"mechanical/loot_table/blocks/{kind}wild_apple_sapling.json"
    (D / f"mechanical/loot_table/blocks/{kind}apple_sapling.json").write_text(path.read_text(encoding="utf-8").replace("wild_apple_sapling", "apple_sapling"),
                                                                            encoding="utf-8")
loot = json.loads((D / "mechanical/loot_table/blocks/wild_apple_leaves.json").read_text(encoding="utf-8").replace("wild_apple_leaves", "apple_leaves"))
loot["pools"] = [p for p in loot["pools"] if p.get("entries", [{}])[0].get("name") != "mechanical:crab_apple"]
w(D / "mechanical/loot_table/blocks/apple_leaves.json", loot)
w(A / "models/block/apple_leaves.json", {"parent": "minecraft:block/leaves", "textures": {"all": "mechanical:block/apple_leaves"}})
w(A / "items/apple_leaves.json", {"model": {"type": "minecraft:model", "model": "mechanical:block/apple_leaves"}})
for kind in ("block", "item"):
    tag_add(D / f"minecraft/tags/{kind}/leaves.json", "mechanical:apple_leaves")
    tag_add(D / f"minecraft/tags/{kind}/saplings.json", "mechanical:apple_sapling")
tag_add(D / "minecraft/tags/block/mineable/hoe.json", "mechanical:apple_leaves")
tag_add(D / "minecraft/tags/block/flower_pots.json", "mechanical:potted_apple_sapling")
merge(A / "lang/en_us.json", {"block.mechanical.apple_leaves": "Apple Leaves", "block.mechanical.apple_sapling": "Apple Sapling",
                              "block.mechanical.potted_apple_sapling": "Potted Apple Sapling", "item.mechanical.apple_scion": "Apple Scion",
                              "message.mechanical.graft.no_knife": "Hold a knife in your other hand to graft the scion on"})
w(A / "models/item/apple_scion.json", {"parent": "minecraft:item/generated", "textures": {"layer0": "mechanical:item/apple_scion"}})
w(A / "items/apple_scion.json", {"model": {"type": "minecraft:model", "model": "mechanical:item/apple_scion"}})

SIDES = ("north", "east", "south", "west", "up", "down")
MIXES = 6  # models per stage


def mixed_leaves(name, texs):
    """A leaf cube with its own texture on every face (some mirrored): a y turn then changes what each side shows, which it
    does not on a cube_all, and a crown shows no grid. Every texture appears at least once per model."""
    r = random.Random(name)
    picks = texs + [r.choice(texs) for _ in range(len(SIDES) - len(texs))]
    r.shuffle(picks)
    faces = {side: {"texture": f"#{side}", "cullface": side, **({"uv": [16, 0, 0, 16]} if r.random() < 0.5 else {})} for side in SIDES}
    w(A / f"models/block/{name}.json", {"parent": "minecraft:block/block",
        "textures": {"particle": f"mechanical:block/{texs[0]}", **{side: f"mechanical:block/{t}" for side, t in zip(SIDES, picks)}},
        "elements": [{"from": [0, 0, 0], "to": [16, 16, 16], "faces": faces}]})


for tree, fruit in FRUIT.items():
    variants = {}
    for i, look in enumerate(LOOKS):
        # painted variants of each stage (where they exist), mixed over the faces and turned four ways
        texs = [f"{tree}_leaves{look}"] + [f"{tree}_leaves{look}_{k}" for k in (2, 3, 4) if (TEX / f"{tree}_leaves{look}_{k}.png").exists()]
        if tree == "date_palm":
            for t in texs:
                frond(t, t if look else "date_palm_leaves_hang")
            names = texs
        else:
            names = [f"{tree}_leaves{look}"] + [f"{tree}_leaves{look}_{k}" for k in range(2, MIXES + 1)]
            for name in names:
                if name == f"{tree}_leaves":
                    w(A / f"models/block/{name}.json", {"parent": "minecraft:block/leaves", "textures": {"all": f"mechanical:block/{name}"}})  # also the item
                else:
                    mixed_leaves(name, texs)
        models = [{"model": f"mechanical:block/{n}", **({"y": r} if r else {})} for n in names for r in (0, 90, 180, 270)]
        if tree == "date_palm" and look:  # only every third frond carries a flower strand or date bunch; the rest plain leaflets
            models = [dict(m, weight=1) for m in models] + [{"model": "mechanical:block/date_palm_leaves", **({"y": r} if r else {}), "weight": 2 * len(names)}
                                                            for r in (0, 90, 180, 270)]
        variants[f"age={i}"] = models
    w(A / f"blockstates/{tree}_leaves.json", {"variants": variants})
    path = D / f"mechanical/loot_table/blocks/{tree}_leaves.json"
    loot = json.loads(path.read_text(encoding="utf-8"))
    loot["pools"] = [p for p in loot["pools"] if p.get("entries", [{}])[0].get("name") != fruit_id(fruit)]  # rerunnable
    loot["pools"].append({"rolls": 1, "condition": {"type": "minecraft:all_of", "terms": [NOT_SHEARED, {"type": "minecraft:survives_explosion"},
        {"type": "minecraft:match_block", "blocks": f"mechanical:{tree}_leaves", "state": {"age": "3"}}]},
        "entries": [{"type": "minecraft:item", "name": fruit_id(fruit),
                     "modifier": [{"type": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": 1, "max": 2}}]}]})
    w(path, loot)

# ---- items ----
ITEMS = {"beechnuts": "Beechnuts", "roasted_beechnuts": "Roasted Beechnuts", "pine_resin": "Pine Resin", "yew_arils": "Yew Arils",
         "rowan_berries": "Rowan Berries", "bird_cherries": "Bird Cherries", "crab_apple": "Crab Apple", "wild_plums": "Wild Plums",
         "olives": "Olives", "dates": "Dates", "bitter_oranges": "Bitter Oranges", "roasted_chestnuts": "Roasted Chestnuts",
         **{f: en for f, en in ORCHARD_FRUIT.values()}}
for item in ITEMS:
    w(A / f"models/item/{item}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"mechanical:item/{item}"}})
    w(A / f"items/{item}.json", {"model": {"type": "minecraft:model", "model": f"mechanical:item/{item}"}})
merge(A / "lang/en_us.json", {f"item.mechanical.{k}": v for k, v in ITEMS.items()})
w(D / "mechanical/recipe/roasted_beechnuts.json", {"type": "minecraft:campfire_cooking", "category": "food", "cookingtime": 300,
    "experience": 0.1, "ingredient": "mechanical:beechnuts", "result": {"id": "mechanical:roasted_beechnuts"}})
# chestnuts roast on a campfire or fire pit like beechnuts
w(D / "mechanical/recipe/roasted_chestnuts.json", {"type": "minecraft:campfire_cooking", "category": "food", "cookingtime": 300,
    "experience": 0.1, "ingredient": "mechanical:chestnuts", "result": {"id": "mechanical:roasted_chestnuts"}})
# resin torch: a resin-soaked stick burns like a coal torch, before there is charcoal
w(D / "mechanical/recipe/torch_from_pine_resin.json", {"type": "minecraft:crafting_shaped", "category": "misc",
    "key": {"R": "mechanical:pine_resin", "#": "minecraft:stick"}, "pattern": ["R", "#"], "result": {"id": "minecraft:torch", "count": 2}})
w(D / "mechanical/advancement/recipes/pine_resin.json", {"parent": "minecraft:recipes/root",
    "criteria": {"has_item": {"trigger": "minecraft:inventory_changed", "conditions": {"items": [{"items": "mechanical:pine_resin"}]}}},
    "requirements": [["has_item"]], "rewards": {"recipes": ["mechanical:torch_from_pine_resin"]}})
tag_add(D / "mechanical/tags/item/basket_storable.json", "mechanical:beechnuts", "mechanical:roasted_beechnuts", "mechanical:pine_resin",
        *[fruit_id(f) for f in FRUIT.values() if ":" not in f], "mechanical:yew_arils")
tag_add(D / "mechanical/tags/item/perishes_2_days.json", "mechanical:bird_cherries", "mechanical:wild_plums", "mechanical:yew_arils")
tag_add(D / "mechanical/tags/item/perishes_3_days.json", "mechanical:rowan_berries", "mechanical:crab_apple", "mechanical:olives")
tag_add(D / "mechanical/tags/item/perishes_10_days.json", "mechanical:bitter_oranges")  # thick-skinned, they keep
# the orchard: soft fruit keeps two days, pears and medlars three, citrus, quinces and pomegranates ten; nuts keep (like hazelnuts)
tag_add(D / "mechanical/tags/item/perishes_2_days.json", "mechanical:sweet_cherries", "mechanical:mulberries", "mechanical:peaches", "mechanical:apricots")
tag_add(D / "mechanical/tags/item/perishes_3_days.json", "mechanical:pears", "mechanical:medlars")
tag_add(D / "mechanical/tags/item/perishes_10_days.json", "mechanical:lemons", "mechanical:clementines", "mechanical:quinces", "mechanical:pomegranates")
tag_add(D / "mechanical/tags/item/basket_storable.json", "mechanical:roasted_chestnuts")
# dried on the rack like dates (into Dried Berries)
tag_add(D / "mechanical/tags/item/dryable_berries.json", "mechanical:sweet_cherries", "mechanical:mulberries", "mechanical:apricots")
tag_add(D / "mechanical/tags/item/dryable_berries.json", "mechanical:rowan_berries", "mechanical:bird_cherries", "mechanical:wild_plums", "mechanical:dates")
# the far orchard: pawpaws, figs, mangoes and sour cherries are soft, damsons and cornels three days, thick skins ten; nuts and pods keep
tag_add(D / "mechanical/tags/item/perishes_2_days.json", "mechanical:figs", "mechanical:sour_cherries", "mechanical:pawpaws")
tag_add(D / "mechanical/tags/item/perishes_3_days.json", "mechanical:damsons", "mechanical:cornelian_cherries", "mechanical:persimmons", "mechanical:mangoes")
tag_add(D / "mechanical/tags/item/perishes_10_days.json", "mechanical:avocados", "mechanical:limes")
tag_add(D / "mechanical/tags/item/dryable_berries.json", "mechanical:figs", "mechanical:sour_cherries", "mechanical:persimmons", "mechanical:damsons",
        "mechanical:mangoes", "mechanical:cornelian_cherries")
# ---- flowering moonwood leaves: the moonwood leaves' blockstate, models, loot and tags under their own name ----
for rel in ("assets/mechanical/blockstates/{}.json", "assets/mechanical/items/{}.json",
            "data/mechanical/loot_table/blocks/{}.json"):
    text = (ROOT / rel.format("moonwood_leaves")).read_text(encoding="utf-8")
    text = text.replace("mechanical:block/moonwood_leaves", "mechanical:block/flowering_moonwood_leaves") \
        .replace("mechanical:moonwood_leaves", "mechanical:flowering_moonwood_leaves").replace("blocks/moonwood_leaves", "blocks/flowering_moonwood_leaves")
    w(ROOT / rel.format("flowering_moonwood_leaves"), json.loads(text))
# both moonwood leaves: the leaf cube plus a full-bright overlay of just its glints and blossoms, so they shine at night
for name in ("moonwood_leaves", "flowering_moonwood_leaves"):
    faces = lambda tex, tint: {d: {"uv": [0, 0, 16, 16], "texture": tex, "cullface": d, **({"tintindex": 0} if tint else {})} for d in ("down", "up", "north", "south", "west", "east")}
    w(A / f"models/block/{name}.json", {"parent": "minecraft:block/block",
        "textures": {"particle": f"mechanical:block/{name}", "all": f"mechanical:block/{name}", "glow": f"mechanical:block/{name}_glow"},
        "elements": [{"from": [0, 0, 0], "to": [16, 16, 16], "faces": faces("#all", False)},
                     {"from": [0, 0, 0], "to": [16, 16, 16], "shade": False, "neoforge_data": {"light_emission": 15}, "faces": faces("#glow", False)}]})
for kind in ("block", "item"):
    tag_add(D / f"minecraft/tags/{kind}/leaves.json", "mechanical:flowering_moonwood_leaves")
tag_add(D / "minecraft/tags/block/mineable/hoe.json", "mechanical:flowering_moonwood_leaves")
merge(A / "lang/en_us.json", {"block.mechanical.flowering_moonwood_leaves": "Flowering Moonwood Leaves"})
# moonwood is too hard for anything below iron (Trees.tooHard guards felling, chopping and sawing too)
tag_add(D / "minecraft/tags/block/needs_iron_tool.json", "mechanical:moonwood_log", "mechanical:moonwood_wood",
        "mechanical:stripped_moonwood_log", "mechanical:stripped_moonwood_wood")
merge(A / "lang/en_us.json", {"message.mechanical.moonwood.too_hard": "This wood is too hard for your tool: it needs an iron axe or saw"})
print("trees ok")
