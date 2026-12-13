"""Home biomes of every wild fruit and berry (docs/fruit-visuals-plan.md "Uppdelning per biom"): the one table behind their biome
modifiers. Keys are biome modifier names without "add_". gen_world_biomes.py and gen_biomes.py must not add biomes to these.
gen_flora.py checks the bushes and vines against their climate windows. Juniper (cold uplands, gen_earth.py) is not here."""


def mc(*names):
    return [f"minecraft:{n}" for n in names]


def mod(*names):
    return [f"mechanical:{n}" for n in names]


DECIDUOUS = mod("deciduous_forest")  # the spawn forest
BIRCH = mc("birch_forest", "old_growth_birch_forest", "dappled_forest")
WOODS = mc("forest", "flower_forest", "cherry_grove")
DARK = mc("dark_forest")
HAZEL = mod("hazel_meadow")
PLAINS = mc("plains", "sunflower_plains", "meadow")
CHALK = mod("chalk_downs")
FEN = mod("willow_fen", "reed_delta") + mc("swamp")
BOG = mod("peat_bog")
TAIGA = mc("taiga", "old_growth_pine_taiga", "old_growth_spruce_taiga", "snowy_taiga")
MOUNTAIN = mc("windswept_hills", "windswept_forest", "windswept_gravelly_hills")
UPLAND = mod("pine_heath", "slate_highlands", "glacial_moraine")
MARBLE = mod("marble_gorge")
KARST = mod("limestone_karst")
SAVANNA = mc("savanna", "savanna_plateau", "windswept_savanna")
BADLANDS = mc("badlands", "eroded_badlands", "wooded_badlands") + mod("ochre_badlands")
DESERT = mc("desert") + mod("gypsum_flats")
JUNGLE = mc("jungle", "bamboo_jungle", "sparse_jungle")
STEPPE, SOAPSTONE, BASALT = mod("mammoth_steppe"), mod("soapstone_valley"), mod("basalt_coast")
COAST = mod("shingle_beach", "basalt_coast") + mc("stony_shore")

HOMES = {
    # fruit trees (gen_trees.py)
    "wild_apple_forest": DECIDUOUS,
    "rowan_forest": BIRCH,
    "rowan_upland": TAIGA + UPLAND,
    "sweet_cherry_woods": WOODS,
    "chestnut_forest": DARK,
    "medlar_meadow": HAZEL,
    "pear_meadow": HAZEL,
    "plum_plains": PLAINS,
    "walnut_plains": CHALK,
    "quince_downs": CHALK,
    "bird_cherry_waterside": FEN,
    "mulberry_waterside": FEN,
    "olive_gorge": MARBLE,
    "lemon_gorge": MARBLE,
    "almond_karst": KARST,
    "apricot_karst": KARST,
    "peach_savanna": SAVANNA,
    "bitter_orange_savanna": SAVANNA,
    "clementine_savanna": SAVANNA,
    "pomegranate_badlands": BADLANDS,
    "date_palm_oasis": DESERT,
    "date_palm_desert": DESERT,
    "fig_gorge": MARBLE,
    "sour_cherry_woods": WOODS,
    "persimmon_savanna": SAVANNA,
    "damson_plains": PLAINS,
    "mango_jungle": mc("jungle", "bamboo_jungle"),
    "avocado_jungle_edge": mc("sparse_jungle"),
    "lime_jungle": mc("sparse_jungle", "bamboo_jungle"),
    "pistachio_badlands": BADLANDS,
    "carob_gorge": MARBLE + mc("windswept_savanna"),
    "cornelian_cherry_karst": KARST + HAZEL,
    "pawpaw_waterside": FEN,
    # hazel (tree and shrub; Hazel Meadow's clumps are its own feature in gen_biomes.py)
    "hazel_shrub": HAZEL,
    # berry bushes (gen_data.py, gen_flora.py)
    "blackberry_bush": DECIDUOUS + DARK,
    "raspberry_bush": DECIDUOUS + BIRCH,
    "wild_strawberry_bush": DECIDUOUS + WOODS,
    "blueberry_bush": BIRCH + TAIGA[:3],  # snowy taiga is too cold
    "lingonberry_bush": TAIGA + UPLAND,
    "cloudberry_bush": BOG + mc("snowy_slopes", "grove"),
    "elderberry_bush": FEN,
    # thicket bushes and the grape vine (gen_flora.py)
    "white_currant_thicket": WOODS,
    "red_currant_thicket": DARK,
    "black_currant_thicket": mod("willow_fen"),  # reed delta and swamp are too warm
    "gooseberry_thicket": HAZEL + SOAPSTONE,
    "blackthorn_thicket": PLAINS,
    "rosehip_thicket": PLAINS[:2] + BASALT + SOAPSTONE,  # meadow is too wet, the other shores too dry
    "barberry_thicket": CHALK + KARST,
    "cranberry_thicket": BOG,
    "crowberry_thicket": mc("snowy_plains", "snowy_slopes", "grove") + MOUNTAIN,
    "bearberry_thicket": MOUNTAIN + UPLAND + SOAPSTONE + STEPPE,
    "sea_buckthorn_thicket": COAST + SOAPSTONE + STEPPE,
    "caper_thicket": MARBLE,
    "jujube_thicket": SAVANNA + BADLANDS + DESERT,
    "grape_vine": CHALK + MARBLE,
    "hawthorn_thicket": HAZEL + CHALK + PLAINS[2:],
    "saskatoon_thicket": STEPPE + SOAPSTONE + PLAINS[2:],
    "aronia_thicket": BOG + mod("willow_fen"),
    "honeyberry_thicket": TAIGA[:3],
    "salmonberry_thicket": TAIGA[1:3],
    "dewberry_thicket": mod("shingle_beach", "reed_delta") + PLAINS[2:],
    "goji_thicket": mod("gypsum_flats", "ochre_badlands", "marble_gorge"),
    "mahonia_thicket": mod("pine_heath") + mc("windswept_forest"),
    "prickly_pear_thicket": mc("desert", "badlands", "eroded_badlands", "wooded_badlands"),
    "deadly_nightshade_thicket": KARST + DARK,
    "snowberry_thicket": BIRCH,
    # the plants with their own shapes (gen_tropics.py)
    "banana_plants": JUNGLE,
    "papaya_plants": JUNGLE[::2],
    "coconut_palms": mc("beach"),  # only where the land behind is warm (TropicPlantFeature)
    "kiwi_vine": mc("cherry_grove", "flower_forest"),
    "passion_fruit_vine": JUNGLE,
    "pineapple_patch": mc("sparse_jungle") + SAVANNA[:2],
    "dragon_fruit_patch": mc("wooded_badlands", "windswept_savanna"),
    "physalis_patch": CHALK + mc("sunflower_plains"),
}
