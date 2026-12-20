"""Advancement tabs that show the way forward, and hide the vanilla tabs.

- data/mechanical/advancement/<tab>/<id>.json for every row in TABS: four tabs (Stone Age, Wilderness & Hunting,
  Food & Farming, Bronze Age). Each row: id, parent, icon, frame, title, description, criteria. The parent is the step
  you need first, so the tree reads as the progression. Lang keys advancements.mechanical.<tab>.<id>.title/.description.
- assets/mechanical/quests.json for the quest screen, which replaces the advancements screen (client/quests/): chapter and
  quest order, and what each criterion of a multi-criteria quest is.
- Every vanilla advancement in data/minecraft/advancement/{story,nether,end,adventure,husbandry}/ (listed from the merged
  jar) is overridden with a neoforge:never condition, so those tabs are gone. recipes/** (recipe-book unlocks) are kept.
- Every item id used must have an item model definition (assets/<ns>/items/<id>.json in the mod or the jar) and every
  tag a tag file, so a typo fails here. Parents must exist in the same tab.

EVERY NEW FEATURE ADDS ITS ROWS TO TABS (item -> where it sits in the tree and a description that says how to get it).

Generator order: ... gen_cart.py, gen_smelter.py, gen_block_items.py, gen_unlocks.py, gen_advancements.py, gen_registry.py.
Run: python scripts/gen_advancements.py
"""
import glob
import json
import shutil
import zipfile
from pathlib import Path
from orchard_table import ORCHARD, ORCHARD_FRUIT

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
D = RES / "data"
LANG = RES / "assets/mechanical/lang/en_us.json"
JAR = sorted(glob.glob(str(ROOT / "build/moddev/artifacts/minecraft-patched-*-merged.jar"))
             + glob.glob(str(ROOT.parent / "project_minecraft_mod/build/moddev/artifacts/minecraft-patched-*-merged.jar"))
             + glob.glob(str(Path.home() / "Documents/project_minecraft_mod/build/moddev/artifacts/minecraft-patched-*-merged.jar")))
assert JAR, "no merged minecraft jar (run a gradle build first)"
jar = zipfile.ZipFile(JAR[0])
JAR_NAMES = set(jar.namelist())
VANILLA_TABS = ("story", "nether", "end", "adventure", "husbandry")
M = "mechanical:"


def mid(i):
    """'x' -> 'mechanical:x', '#x' -> '#mechanical:x', namespaced ids unchanged."""
    tag, s = i.startswith("#"), i.lstrip("#")
    return ("#" if tag else "") + (s if ":" in s else M + s)


def check_item(i):
    i = mid(i)
    ns, path = i.lstrip("#").split(":")
    if i.startswith("#"):
        rel = f"data/{ns}/tags/item/{path}.json"
    else:
        rel = f"assets/{ns}/items/{path}.json"
    assert (RES / rel).exists() or rel in JAR_NAMES, f"unknown item/tag {i}"
    return i


# ---------------------------------------------------------------- criteria helpers (each returns {name: criterion})

class AllOf(dict):
    """Criteria that must ALL be met (plain dicts mean any one)."""


def has_all(*items):
    """Every one of the items in the inventory at some time (each criterion stays done once met)."""
    return AllOf({f"has_{n}": {"trigger": "minecraft:inventory_changed", "conditions": {"items": [{"items": check_item(i)}]}}
                  for n, i in enumerate(items)})


RUNE_STONES = ["rune_of_" + r for r in "flame frost light ward storm gale stone growth shade grave blood mind".split()]


def has(*items):
    """Any one of the items (or #tags) in the inventory."""
    return {f"has_{n}": {"trigger": "minecraft:inventory_changed", "conditions": {"items": [{"items": check_item(i)}]}}
            for n, i in enumerate(items)}


def ate(*items):
    """Ate any one of the items."""
    return {f"ate_{n}": {"trigger": "minecraft:consume_item", "conditions": {"item": {"items": check_item(i)}}}
            for n, i in enumerate(items)}


def placed(*blocks):
    return {f"placed_{n}": {"trigger": "minecraft:placed_block",
                            "conditions": {"location": {"type": "minecraft:match_block", "blocks": mid(b)}}}
            for n, b in enumerate(blocks)}


def used_on(tool, block=None, state=None):
    terms = [{"type": "minecraft:match_tool", "predicate": {"items": check_item(tool)}}]
    if block:
        pred = {"blocks": mid(block)}
        if state:
            pred["state"] = state
        terms.insert(0, {"type": "minecraft:location_check", "predicate": {"block": pred}})
    return {"used": {"trigger": "minecraft:item_used_on_block",
                     "conditions": {"location": {"type": "minecraft:all_of", "terms": terms}}}}


def effect(eid, amplifier=0):
    """The player under the effect at this amplifier (0 = level I) or more."""
    return {"effect": {"trigger": "minecraft:effects_changed", "conditions": {"effects": {eid: {"amplifier": {"min": amplifier}}}}}}


def by_code():
    """Granted from Java (PlayerAdvancements.award with criterion "done"), e.g. when a Smelting Furnace is complete."""
    return {"done": {"trigger": "minecraft:impossible"}}


class AllOf(dict):
    """Criteria that must ALL be met (plain dicts mean any one)."""


def visit(structure):
    return {"visit": {"trigger": "minecraft:location", "conditions": {"player": {
        "type": "minecraft:entity_properties", "entity": "this",
        "predicate": {"minecraft:location": {"structures": mid(structure)}}}}}}


def in_biome(biome):
    """The player inside the biome (checked about once a second)."""
    return {"in_biome": {"trigger": "minecraft:location", "conditions": {"player": {
        "type": "minecraft:entity_properties", "entity": "this", "predicate": {"minecraft:location": {"biomes": mid(biome)}}}}}}


def tamed(entity):
    return {"tamed": {"trigger": "minecraft:tame_animal", "conditions": {"entity": {
        "type": "minecraft:entity_properties", "entity": "this", "predicate": {"minecraft:entity_type": mid(entity)}}}}}


def stood_on(block, state=None):
    """The player standing on the block (checked about once a second)."""
    pred = {"blocks": mid(block), **({"state": state} if state else {})}
    return {"stood_on": {"trigger": "minecraft:location", "conditions": {"player": {
        "type": "minecraft:entity_properties", "entity": "this", "predicate": {"minecraft:stepping_on": {"block": pred}}}}}}


def log_bridge():
    """The player standing on a log with water two or three blocks below its feet (a log lying over a creek)."""
    water = lambda dy: {"type": "minecraft:location_check", "offsetY": dy, "predicate": {"fluid": {"fluids": "#minecraft:water"}}}
    return {"log_bridge": {"trigger": "minecraft:location", "conditions": {"player": {"type": "minecraft:all_of", "terms": [
        {"type": "minecraft:entity_properties", "entity": "this", "predicate": {"minecraft:stepping_on": {"block": {"blocks": "#minecraft:logs"}}}},
        {"type": "minecraft:any_of", "terms": [water(-2), water(-3)]}]}}}}


def stone_crossing():
    """The player on a bridge's paving (cobble, andesite or stone brick, whole or half) with water 3 to 12 blocks below."""
    water = lambda dy: {"type": "minecraft:location_check", "offsetY": dy, "predicate": {"fluid": {"fluids": "#minecraft:water"}}}
    deck = ["minecraft:cobblestone", "minecraft:cobblestone_slab", "minecraft:andesite", "minecraft:andesite_slab",
            "minecraft:stone_bricks", "minecraft:stone_brick_slab"]
    return {"stone_crossing": {"trigger": "minecraft:location", "conditions": {"player": {"type": "minecraft:all_of", "terms": [
        {"type": "minecraft:entity_properties", "entity": "this", "predicate": {"minecraft:stepping_on": {"block": {"blocks": deck}}}},
        {"type": "minecraft:any_of", "terms": [water(-dy) for dy in range(3, 13)]}]}}}}


def under_arch():
    """The player under a natural rock arch: rock 3-7 blocks over the feet, rock on both sides 2-6 blocks off, and open sky
    3 blocks ahead and behind (so not in a cave or under an overhang), the way through running east-west or north-south."""
    def rock_at(x, y, z):
        return {"type": "minecraft:any_of", "terms": [
            {"type": "minecraft:location_check", "offsetX": x, "offsetY": y, "offsetZ": z, "predicate": {"block": {"blocks": b}}}
            for b in ("#minecraft:base_stone_overworld", ["minecraft:sandstone", "minecraft:red_sandstone"], "#minecraft:terracotta")]}

    def sky(x, z):
        return {"type": "minecraft:location_check", "offsetX": x, "offsetZ": z, "predicate": {"can_see_sky": True}}

    def way(ax):  # ax: the axis the way through runs along; the legs stand across it
        at = (lambda a, y, b: rock_at(a, y, b)) if ax == "x" else (lambda a, y, b: rock_at(b, y, a))
        out = (lambda d: sky(d, 0)) if ax == "x" else (lambda d: sky(0, d))
        return {"type": "minecraft:all_of", "terms": [
            {"type": "minecraft:any_of", "terms": [at(0, y, 0) for y in (3, 4, 5, 6, 7)]},
            {"type": "minecraft:any_of", "terms": [at(0, 1, d) for d in (2, 3, 4, 5, 6)]},
            {"type": "minecraft:any_of", "terms": [at(0, 1, -d) for d in (2, 3, 4, 5, 6)]},
            out(3), out(-3)]}
    return {"under_arch": {"trigger": "minecraft:location", "conditions": {"player": {"type": "minecraft:any_of", "terms": [way("x"), way("z")]}}}}


def by_bones():
    """The player standing on or among old bones in the open: a Bone Block, Rib Cage or Mammoth Tusk at or beside their feet."""
    at = lambda x, y, z: {"type": "minecraft:location_check", "offsetX": x, "offsetY": y, "offsetZ": z,
                          "predicate": {"block": {"blocks": ["minecraft:bone_block", "mechanical:rib_cage", "mechanical:mammoth_tusk"]}}}
    return {"by_bones": {"trigger": "minecraft:location", "conditions": {"player": {"type": "minecraft:any_of", "terms": [
        at(0, -1, 0), at(0, 0, 0), at(1, 0, 0), at(-1, 0, 0), at(0, 0, 1), at(0, 0, -1)]}}}}


def below_y(y):
    """The player at or below height y (checked about once a second)."""
    return {"below": {"trigger": "minecraft:location", "conditions": {"player": {
        "type": "minecraft:entity_properties", "entity": "this",
        "predicate": {"minecraft:location": {"position": {"y": {"max": y}}}}}}}}


def in_biome(biome):
    """The player inside the biome (checked about once a second)."""
    return {"in_biome": {"trigger": "minecraft:location", "conditions": {"player": {
        "type": "minecraft:entity_properties", "entity": "this", "predicate": {"minecraft:location": {"biomes": mid(biome)}}}}}}


def above_y(y):
    """The player at or above height y (checked about once a second)."""
    return {"above": {"trigger": "minecraft:location", "conditions": {"player": {
        "type": "minecraft:entity_properties", "entity": "this",
        "predicate": {"minecraft:location": {"position": {"y": {"min": y}}}}}}}}


def in_hall():
    """The player in a great cave hall (gen_cave_landmarks.py): under ground (no sky, below y 30), with open air 6, 10 and
    14 blocks over the head and 8 blocks off to all four sides, which ordinary caves don't have."""
    air = lambda x, y, z: {"type": "minecraft:location_check", "offsetX": x, "offsetY": y, "offsetZ": z,
                           "predicate": {"block": {"blocks": "minecraft:air"}}}
    return {"in_hall": {"trigger": "minecraft:location", "conditions": {"player": {"type": "minecraft:all_of", "terms": [
        {"type": "minecraft:entity_properties", "entity": "this", "predicate": {"minecraft:location": {"position": {"y": {"max": 30}}}}},
        {"type": "minecraft:location_check", "predicate": {"can_see_sky": False}},
        air(0, 6, 0), air(0, 10, 0), air(0, 14, 0), air(8, 3, 0), air(-8, 3, 0), air(0, 3, 8), air(0, 3, -8)]}}}}


def killed(predicate):
    """The player kills an entity matching the predicate."""
    return {"killed": {"trigger": "minecraft:player_killed_entity", "conditions": {"entity": {
        "type": "minecraft:entity_properties", "entity": "this", "predicate": predicate}}}}


SCRAPS = [f"{a}_scraps" for a in ("beef", "porkchop", "mutton", "chicken", "rabbit", "game_meat", "venison")]
COOKED = [f"cooked_{s}" for s in SCRAPS] + ["cooked_haunch", "cooked_ribs", "cooked_loin"]
BERRIES = ["raspberries", "blueberries", "lingonberries", "wild_strawberries", "elderberries", "cloudberries",
           "blackberries", "chanterelle", "porcini", "morel", "oyster_mushroom", "puffball", "hazelnuts", "beechnuts",
           "juniper_berries", "minecraft:sweet_berries", "rosehips", "crowberries", "bearberries", "barberries", "capers", "red_currants",
           "black_currants", "rowan_berries", "bird_cherries", "crab_apple", "wild_plums", "olives", "dates", "yew_arils",
           "white_currants", "gooseberries", "cranberries", "grapes",
           "haws", "saskatoon_berries", "aronia_berries", "honeyberries", "salmonberries", "dewberries", "goji_berries",
           "mahonia_berries", "prickly_pears",
           "bananas", "coconut", "papaya", "kiwi", "passion_fruit", "pineapple", "dragon_fruit", "physalis"]
T, G, C = "task", "goal", "challenge"
BARK_WOODS = ["oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "pale_oak", "poplar",
              "aspen", "alder", "beech", "linden", "willow", "ash", "hazel", "pine", "yew", "rowan", "bird_cherry", "wild_apple", "plum", "olive", "date_palm", "bitter_orange"] + ORCHARD  # Mechanical.WOODS (not moonwood: far too rare to collect for this)

# (id, parent, icon, frame, title, description, criteria). The first row of a tab is its root.
TABS = {
"main_quest": ("minecraft:gui/advancements/backgrounds/stone", [
    ("root", None, "spirit_orb", T, "The Called",
     "The Spawn Spirit called you. Find Eldrin, an old man whose house stands within 500 blocks of where the world began (talk to the spirit for the way)", by_code()),
    ("eldrin", "root", "minecraft:writable_book", T, "The Old Man's Tale",
     "Find Eldrin and hear what he knows", by_code()),
    # The Ward's Curse (people/WardCurse.java, docs/wardens-clearing-plan.md §10): the lantern comes before any way out.
    ("aldric", "eldrin", "castle_lindholt_antler_skull", T, "Old Aldric's Warning",
     "Find old Aldric in Lindholt and hear the tale of The Old Ward and its curse", by_code()),
    ("wardens_lantern", "aldric", "snuffed_wardens_lantern", T, "A Light Gone Out",
     "No one leaves the Warded Wood without a warden's light. Search the ruined towers and gatehouses of The Old Ward for a "
     "Warden's Coffer and take the Snuffed Warden's Lantern inside", has("snuffed_wardens_lantern")),
    ("lantern_lit", "wardens_lantern", "wardens_lantern", T, "Rekindled",
     "A spirit might wake the lantern again, but only for one who has lived in the Wood. Reach total level 100 in your "
     "skills, then bring it to the Spawn Spirit where the world began", by_code()),
    ("beyond_the_ward", "lantern_lit", "minecraft:mossy_stone_bricks", T, "Beyond the Ward",
     "Wear the lit Warden's Lantern in your Charm slot, or hold it, and step out through The Old Ward", by_code()),
    ("the_king", "beyond_the_ward", "minecraft:golden_helmet", T, "Word for the King",
     "The World Eater is about to wake. Find the King in Kingsreach. The Stone Watchers, the Wizard Order, the folk of the Ancient Oak and the mayors can help you get there", by_code()),
    ("mayors_road", "root", "minecraft:compass", T, "Every Mayor Knows",
     "Do five of one town's mayor quests: from then on every mayor will tell you which way Kingsreach lies", by_code()),
]),
    "stone_age": ("minecraft:gui/advancements/backgrounds/stone", [
        ("root", None, "minecraft:flint", T, "Stone Age",
         "Bare hands. Pick up Loose Rocks and Loose Flint lying on the ground", has("minecraft:flint", "#rock_chunks")),
        ("light_at_the_start", "root", "spirit_orb", T, "A Light at the Start",
         "Meet the Spawn Spirit, the pale blue spirit on the ruined platform where the world begins", by_code()),
        ("first_strengths", "light_at_the_start", "gold_ring", T, "First Strengths",
         "Choose where your strength begins: when the Spawn Spirit welcomes you to a new world, spend your 10 first skill points", by_code()),
        ("plant_fibre", "root", "plant_fibre", T, "Grass Roots",
         "Break grass and ferns for Plant Fibre (a knife triples the yield)", has("plant_fibre")),
        ("twine", "plant_fibre", "twine", T, "Twisted", "Craft 3 Plant Fibre into Twine", has("twine")),
        ("flint_knife", "twine", "flint_knife", T, "Sharp Edge",
         "Craft a Flint Knife from Flint, Twine and a Stick. It stays in the grid as a tool", has("flint_knife")),
        ("flint_axe", "twine", "flint_axe", T, "First Axe",
         "Craft a Flint Axe (2x2, fits the inventory grid). Logs need an axe", has("flint_axe")),
        ("flint_pickaxe", "twine", "flint_pickaxe", T, "Hammerstone",
         "Craft a Flint Pickaxe. It also knaps rocks into stone tool heads", has("flint_pickaxe")),
        ("flint_tools", "twine", "flint_shovel", T, "Diggers", "Craft a Flint Shovel or a Flint Hoe",
         has("flint_shovel", "flint_hoe")),
        ("cordage", "twine", "cordage", T, "Strong Rope", "Craft 3 Twine into Cordage", has("cordage")),
        ("firewood", "flint_axe", "oak_firewood", T, "Firewood",
         "Chop a tree with an axe: its logs split into Firewood", has("#firewood")),
        ("timber", "firewood", "flint_axe", T, "Timber!",
         "Cut through a standing tree's trunk with an axe or a saw until it falls. It goes down away from you and lies where it strikes",
         by_code()),
        ("bark", "flint_axe", "oak_bark", T, "Bark Peeler",
         "Hold right-click with an axe on a felled tree's log to hew a block off it: its Bark comes first, one kind per wood (tinder, bast, baskets, roofs)", has("#barks")),
        ("haul_log", "firewood", "minecraft:lead", T, "Hauling Timber",
         "Right-click an end of a felled tree with an empty hand and carry it off: the other end drags, or a friend lifts it. Over 12 blocks it takes Leads at the root end",
         by_code()),
        ("bark_collector", "bark", "birch_bark", C, "Bark Collector",
         f"Collect the Bark of all {len(BARK_WOODS)} woods, from Oak to Yew: each wood's felled logs give their own",
         has_all(*[f"{w}_bark" for w in BARK_WOODS])),
        ("bark_basket", "bark", "bark_basket", T, "Gatherer's Basket",
         "Craft a Bark Basket for berries, mushrooms and hides. Food keeps longer inside", has("bark_basket")),
        ("bark_roof", "bark", "spruce_bark_roof", T, "Shingled",
         "Craft a Bark Roof from 3 Bark of one wood. Against a wall it lies as a slope, on top of a block it lies flat", has("#bark_roofs")),
        ("tool_rod", "flint_knife", "tool_rod", T, "Straight Shaft",
         "Put a knife above any Log in the crafting grid to carve a Tool Rod", has("tool_rod")),
        ("walking_staff", "tool_rod", "walking_staff", T, "Long Road",
         "Lash two Tool Rods together with Twine into a Walking Staff, like the caravan traders carry", has("walking_staff")),
        ("elders_staff", "walking_staff", "elders_staff", T, "Wisdom of Elders",
         "Crown a Walking Staff with a Bone and two Feathers: an Elder's Staff", has("elders_staff")),
        ("pine_resin", "flint_knife", "pine_resin", T, "Resin Torch",
         "Right-click a Pine Log with a knife for Pine Resin. Resin over a Stick makes 2 Torches", has("pine_resin")),
        ("stone_heads", "flint_pickaxe", "stone_pickaxe_head", T, "Knapper",
         "Knap 3 rock chunks with the Flint Pickaxe into a Stone Pickaxe Head or Stone Axe Head",
         has("stone_pickaxe_head", "stone_axe_head")),
        ("double_heads", "stone_heads", "double_stone_pickaxe_head", T, "Double-Sided",
         "Knap two heads together with the Flint Pickaxe between them",
         has("double_stone_pickaxe_head", "double_stone_axe_head")),
        ("tool_station", "flint_pickaxe", "tool_station", T, "Tool Station",
         "Build a Tool Station from Flint, Twine and Rough Logs. It joins head, binding and shaft", has("tool_station")),
        ("crude_stone", "tool_station", "crude_stone_pickaxe", T, "Crude but Stone",
         "Tool Station: stone head + Twine + Stick makes a Crude Stone Pickaxe or Axe",
         has("crude_stone_pickaxe", "crude_stone_axe")),
        ("stone_pickaxe", "crude_stone", "minecraft:stone_pickaxe", G, "Proper Stone Pickaxe",
         "Tool Station: Double Stone Pickaxe Head + Cordage + Tool Rod", has("minecraft:stone_pickaxe")),
        ("stone_axe", "crude_stone", "minecraft:stone_axe", T, "Proper Stone Axe",
         "Tool Station: Double Stone Axe Head + Cordage + Tool Rod", has("minecraft:stone_axe")),
        ("fire_drill", "twine", "fire_drill", T, "Friction", "Craft a Fire Drill from Twine and Sticks",
         has("fire_drill")),
        ("thin_air", "fire_drill", "unlit_torch", T, "Thin Air",
         "Carry a torch below y 0 until the stale air puts it out, or watch one gutter on the wall. Relight it on a fire or with a Fire Drill; an Oil Lamp lasts deeper",
         by_code()),
        ("woodpile", "firewood", "oak_firewood", T, "Woodpile",
         "Right-click the top of a solid block with Firewood to stack a pile, up to 3 blocks high. Any wood stacks on, mixed; an empty hand takes a piece back",
         by_code()),
        ("log_pile", "woodpile", "oak_rough_log", T, "Log Pile",
         "Right-click the ground with a Rough Log to start a log pile, any woods mixed. Round logs roll off a tall, narrow pile: "
         "build it wider to build it higher, or between walls", by_code()),
        ("campfire", "firewood", "minecraft:campfire", T, "Hearth",
         "Build a Campfire from Sticks and 3 Firewood. It is placed unlit", has("minecraft:campfire")),
        ("light_fire", "campfire", "fire_drill", G, "Let There Be Fire",
         "Right-click an unlit Campfire with the Fire Drill. Leaf Litter or Bark as tinder first helps it catch",
         used_on("fire_drill", "minecraft:campfire", {"lit": "true"})),
        ("broom", "light_fire", "broom", T, "Clean Sweep",
         "Fires leave soot. Tool Station: Straw + Twine + Tool Rod makes a Broom; each sweep thins soot in a 3x3 by one stage",
         by_code()),
        ("fire_pit", "light_fire", "fire_pit", G, "Bonfire",
         "Ring a Firewood with 8 rock chunks into a Fire Pit, set it on a flat 2x2 of ground and light it with the Fire Drill. "
         "Big light, big smoke, bigger raids", used_on("fire_drill", "fire_pit", {"lit": "true"})),
        ("kiln", "light_fire", "kiln", G, "Clay Kiln",
         "Craft a Clay Kiln (Clay Balls, rock chunks) and place it on a Campfire. Burn it 2 min at 500° before use",
         placed("kiln")),
        ("brick", "kiln", "minecraft:brick", T, "Fired Clay", "Bake a Clay Ball into a Brick in the kiln (600°)",
         has("minecraft:brick")),
        ("charcoal", "kiln", "minecraft:charcoal", T, "Charcoal Burner",
         "Bake a Log or 2 Firewood into Charcoal in the kiln. The hottest fuel", has("minecraft:charcoal")),
        ("clay_bucket", "kiln", "clay_bucket", T, "Clay Bucket",
         "Shape 3 Clay Balls into an Unfired Clay Bucket and fire it in the kiln. It only carries water",
         has("clay_bucket", "clay_water_bucket")),
        ("mold_bench", "kiln", "mold_bench", T, "Mold Bench",
         "Craft a Mold Bench from Flint, a Clay block and Planks. Crucibles and clay molds are shaped there from Clay Balls",
         has("mold_bench")),
        ("mold_chest", "mold_bench", "mold_chest", T, "Mold Store",
         "Craft a Mold Chest from Planks and Clay Balls: 27 slots that only take molds, from a hopper too",
         has("mold_chest")),
        ("crucible", "mold_bench", "crucible", G, "Crucible",
         "Shape an Unfired Crucible (7 Clay Balls) at the Mold Bench, fire it in the kiln at 800°: needs Charcoal or Bellows. The key to bronze",
         has("crucible")),
        ("log_raft", "cordage", "log_raft", T, "Raft", "Lash 6 logs together with 3 Cordage into a Log Raft",
         has("log_raft")),
        ("paddle", "log_raft", "paddle", T, "Paddle", "Carve a Rough Log into a Paddle with a knife", has("paddle")),
        ("dugout_canoe", "paddle", "dugout_canoe", G, "Dugout Canoe",
         "Mark a felled log with a knife, then work it: axe, fire, axe, fire, axe, knife", has("dugout_canoe")),
        ("ochre", "root", "red_ochre", T, "Earth Colours",
         "Pick up Loose Red Ochre (badlands, savanna), Yellow Ochre (desert, rivers) or Chalk (shores, hills)",
         has("red_ochre", "yellow_ochre", "chalk")),
        ("pigment", "ochre", "red_pigment", T, "Ground Colour",
         "Grind ochre, chalk or Charcoal with the Flint Pickaxe in the grid, or on a Stone Anvil",
         has("red_pigment", "yellow_pigment", "white_pigment", "black_pigment")),
        ("paint", "pigment", "red_paint", T, "Paint Pot", "Mix 2 pigment with Tallow or water in a Bowl",
         has("red_paint", "yellow_paint", "white_paint", "black_paint")),
        ("cave_painting", "paint", "paintbrush", G, "Cave Painter",
         "Paint in the off hand, right-click a wall with a Paintbrush (Stick + 2 Plant Fibre). Sneak to pick a motif",
         used_on("paintbrush")),
        ("beaten_path", "root", "trodden_path", T, "Beaten Path",
         "Walk the same way over grass a few dozen times until it wears into a Trodden Path. Paths are faster to walk on",
         stood_on("trodden_path", {"persistent": "false"})),
        ("feeding_trough", "root", "feeding_trough", T, "Fed and Watered",
         "Craft a Feeding Trough (5 Planks) and fill it with a water bucket or fodder. Penned animals with no grass to graze "
         "or no water get tired and won't breed. Troughs side by side join into one and share their water", by_code()),
        ("tame_game", "feeding_trough", "minecraft:wheat", G, "Won Over",
         "Crouch with its favourite food and feed a Wild Boar, Mouflon, Aurochs, deer, Moose, Hare or another farm-friendly "
         "wild animal until it is tame. Click one with an empty hand to see what it likes",
         {s: tamed(s)["tamed"] for s in ("wild_boar", "mouflon", "ibex", "chamois", "bighorn_sheep", "aurochs", "steppe_bison",
                                         "water_buffalo", "musk_ox", "roe_deer", "red_deer", "giant_deer", "reindeer", "moose",
                                         "gazelle", "saiga", "hare", "desert_hare")}),
        ("born_in_the_pen", "feeding_trough", "minecraft:hay_block", G, "Born in the Pen",
         "Keep two grown animals of a kind content, with water and their food in a Feeding Trough within 12 blocks, and "
         "they have young by themselves (not in winter). Be near when one is born", by_code()),
    ]),
    "wilderness": ("minecraft:gui/advancements/backgrounds/adventure", [
        ("root", None, "flint_knife", T, "Wilderness & Hunting",
         "Make a knife. Kill an animal and right-click its Carcass with the knife to butcher it", has("#knives")),
        ("butcher", "root", "venison_scraps", T, "Butcher",
         "Butcher a Carcass with a knife: hides and feathers first, then meat scraps",
         has("raw_hide", *SCRAPS)),
        ("pluck_goose", "butcher", "plucked_goose", T, "Goose Down",
         "Pluck a Greylag Goose carcass with a knife, then take the Plucked Goose with an empty hand or cut it into Raw Goose",
         has("plucked_goose", "raw_goose")),
        ("bird_nest", "pluck_goose", "bird_nest", T, "Home to Roost",
         "Build a Bird Nest from Sticks and Straw near geese, pheasants, ptarmigans, rock doves or chickens: they claim it and lay in it",
         placed("bird_nest")),
        ("scraped_hide", "butcher", "scraped_hide", T, "Hide Scraper",
         "Scrape a Raw Hide with a knife in the crafting grid", has("scraped_hide")),
        ("drying_rack", "scraped_hide", "drying_rack", T, "Drying Rack",
         "Build a Drying Rack and right-click it with a Scraped Hide", has("drying_rack")),
        ("leather", "drying_rack", "minecraft:leather", G, "Leather",
         "Take the dry Leather off the Drying Rack after about 3 minutes", has("minecraft:leather")),
        ("five_kinds_dried", "drying_rack", "dried_peat", G, "Sun and Wind",
         "Take five different dried things off a Drying Rack: leather, jerky, dried berries, Adobe Bricks, Dried Peat, Dried Reed, "
         "Dried Kelp...", by_code()),
        ("bone_needle", "root", "bone_needle", T, "Needlework",
         "Carve Fish Bones, a Bone or a Horn into a Bone Needle with a knife", has("bone_needle")),
        ("leatherworking_bench", "leather", "leatherworking_bench", T, "Leatherworker",
         "Craft a Leatherworking Bench from Leather, a Bone Needle, Planks and a Crafting Table", has("leatherworking_bench")),
        ("leather_armor", "leatherworking_bench", "minecraft:leather_chestplate", T, "Hide Clothes",
         "Sew Leather and thread (wool, nettle, linen or sinew) into Leather armor at the Leatherworking Bench",
         has("minecraft:leather_helmet", "minecraft:leather_chestplate", "minecraft:leather_leggings",
             "minecraft:leather_boots")),
        ("leather_satchel", "leatherworking_bench", "leather_satchel", T, "Satchel",
         "Sew 4 Leather into a Leather Satchel: 9 slots that go with you", has("leather_satchel")),
        ("leather_pouch", "leather_satchel", "leather_pouch", T, "Pouch",
         "Tie a Leather Pouch: Cordage over Leather. 4 slots, worn in one of the two Hip slots (B opens it)", has("leather_pouch")),
        ("two_hip_bags", "leather_pouch", "leather_pouch", T, "Belt and Braces",
         "Wear something in both Hip slots: two Leather Pouches, or a pouch beside your Quiver (never two quivers). "
         "B opens them all; tools in worn bags work from an empty hand", by_code()),
        ("worn_satchel", "leather_satchel", "leather_satchel", T, "Shoulder Bag",
         "Put the Leather Satchel in the Back slot next to your player in the inventory, then press B to open it anywhere",
         by_code()),
        ("worn_cloak", "leather_armor", "otter_fur_cape", T, "Cloaked",
         "Wear a cloak (Otter Fur Cape, Ermine Mantle or Glider Cloak) in the Cloak slot: warmth and armor over your armor",
         by_code()),
        ("travois", "scraped_hide", "travois", T, "Travois",
         "Lash 4 Tool Rods, 2 Cordage and a Scraped Hide into a Travois to drag big carcasses home", has("travois")),
        ("many_hands", "butcher", "cordage", T, "Many Hands",
         "Drag a big carcass together with a friend: both sneak + right-click it with an empty hand. Two pull faster than one",
         by_code()),
        ("moving_a_mountain", "many_hands", "mammoth_ivory", C, "Moving a Mountain",
         "Drag a Woolly Mammoth carcass home with four hunters. Fewer can only strain at it", by_code()),
        ("hanging_rack", "butcher", "hanging_rack", T, "Hanging Rack",
         "Build a Hanging Rack (5 Tool Rods, Cordage) and hang a carried carcass on it", has("hanging_rack")),
        ("prime_cuts", "hanging_rack", "raw_haunch", T, "Prime Cuts",
         "Butcher a carcass on the Hanging Rack: double meat as Haunch, Ribs and Loin",
         has("raw_haunch", "raw_ribs", "raw_loin")),
        ("snare", "root", "snare", T, "Snare",
         "Set a Snare (2 Sticks, Cordage) where small game walks. Bait it with berries or seeds", has("snare")),
        ("fishing", "root", "whole_cod", T, "Gone Fishing",
         "Fish with a Crude Fishing Rod (Tool Station: Flint + Twine + Tool Rod) or a Fish Trap", has("#whole_fish")),
        ("fish_trap", "fishing", "fish_trap", T, "Fish Trap",
         "Craft a Fish Trap (6 Sticks, 2 Twine) and place it in open water, best in rivers", has("fish_trap")),
        ("fish_bones", "fishing", "fish_bones", T, "Clean the Catch",
         "Gut a Whole fish with a knife in the crafting grid for fish and Fish Bones", has("fish_bones")),
        ("bone_hook_rod", "fish_bones", "bone_hook_fishing_rod", T, "Bone Hook",
         "Carve a Bone Fish Hook, then Tool Station: hook + Twine + Tool Rod", has("bone_hook_fishing_rod")),
        ("flint_spear", "root", "flint_spear", T, "Spear",
         "Tool Station: Flint + Cordage + Tool Rod. Sprint and hold right-click to charge", has("flint_spear")),
        ("crude_bow", "root", "crude_bow", T, "Bowyer", "Tool Station: Cordage + Twine + Tool Rod makes a Crude Bow",
         has("crude_bow")),
        ("arrows", "crude_bow", "minecraft:arrow", T, "Fletcher",
         "Right-click a Fletching Table: Flint or bone + Stick + Feather makes 4 arrows",
         has("minecraft:arrow", "bone_arrow")),
        ("custom_arrow", "arrows", "minecraft:bamboo", T, "Made to Measure",
         "Take an arrow with its own shaft or vanes from the Fletching Table: pick them under the arrow's name and watch how it flies", by_code()),
        ("sinew_bow", "arrows", "sinew_bow", G, "Sinew Bow",
         "Tool Station: Sinew + Crude Bow + Cordage. Full arrow damage", has("sinew_bow")),
        ("tallow", "butcher", "tallow", T, "Rendered Fat",
         "Cook Lard (Wild Boar) or Bear Fat on a Campfire into Tallow", has("tallow")),
        ("candle", "tallow", "minecraft:candle", T, "Candlelight",
         "Craft Twine and 2 Tallow into Candles, light them with the Fire Drill", has("minecraft:candle")),
        ("fire_arrow", "arrows", "fire_arrow", T, "Fire Arrow", "Fletching Table: Tallow + Arrow + Twine",
         has("fire_arrow")),
        ("quiver", "arrows", "quiver", T, "Quiver",
         "Sew a Quiver at the Leatherworking Bench (2 Leather, thread) and wear it in a Hip slot: bows shoot from it, picked-up arrows go in",
         by_code()),
        ("rune_pouch", "quiver", "rune_pouch", G, "Pocket Full of Runes",
         "Make a Rune Pouch (Leather, Arcane Dust, String) and wear it in a Hip slot: picked-up runes go in, and your staff takes its runes from it first",
         by_code()),
        ("tusk_dagger", "leather", "tusk_dagger", T, "Hunter's Knife",
         "Butcher a Wild Boar for a Tusk. Tool Station: Tusk + Cordage + Leather makes a Tusk Dagger",
         has("tusk_dagger")),
        ("bear", "tusk_dagger", "raw_bear_pelt", C, "Bear Hunter",
         "Kill a Brown Bear and butcher it with a Tusk Dagger (or bronze knife) for its pelt, fat and claws",
         has("raw_bear_pelt", "bear_claw", "bear_fat")),
        ("bear_pelt", "bear", "bear_pelt", T, "Bear Skin",
         "Dry the Raw Bear Pelt on a tall Drying Rack outdoors by day (it takes the whole rack)", has("bear_pelt")),
        ("fur_armor", "bear_pelt", "fur_coat", G, "Winter Furs",
         "Sew Bear Pelt and Sinew into Fur armor at the Armor Station. Each piece blocks 25 % of the cold",
         has("fur_hood", "fur_coat", "fur_leggings", "fur_boots")),
        ("deep_cold", "fur_armor", "minecraft:deepslate", G, "The Cold Deep",
         "Go below Y 0. Caves get colder the deeper you go and freeze you near the bottom: wear furs and light a fire",
         below_y(0)),
        ("bear_rug", "bear_pelt", "bear_rug", T, "Bear Rug", "Craft a Bear Pelt and a Bear Claw into a Bear Rug",
         has("bear_rug")),
        ("barbed_arrow", "bear", "barbed_arrow", T, "Barbed Arrow", "Fletching Table: Bear Claw + Stick + Feather",
         has("barbed_arrow")),
        ("raw_wolf_pelt", "butcher", "raw_wolf_pelt", T, "Wolf Pack",
         "Kill a Grey Wolf (they hunt at night and fear fire) and butcher it for a Raw Wolf Pelt",
         has("raw_wolf_pelt")),
        ("wolf_pelt", "raw_wolf_pelt", "wolf_pelt", T, "Wolf Pelt",
         "Dry the Raw Wolf Pelt on a tall Drying Rack outdoors by day", has("wolf_pelt")),
        ("wolf_hood", "wolf_pelt", "wolf_hood", G, "Wolf Hood",
         "Sew 2 Wolf Pelts and Sinew into a Wolf Hood at the Armor Station", has("wolf_hood")),
        ("wolf_fur", "wolf_pelt", "wolf_fur_coat", T, "Wolf Fur",
         "Sew Wolf Pelts and Sinew into a Wolf Fur Coat, Leggings or Boots",
         has("wolf_fur_coat", "wolf_fur_leggings", "wolf_fur_boots")),
        ("wolf_rug", "wolf_pelt", "wolf_rug", T, "Wolf Rug",
         "Craft 2 Wolf Pelts and a Bone into a Wolf Rug. A pelt on a Straw Bed makes a warm Furred Straw Bed",
         has("wolf_rug")),
        ("phantom_hide", "butcher", "raw_phantom_hide", T, "Phantom Skinner",
         "Kill a Phantom yourself and butcher it for Raw Phantom Hide", has("raw_phantom_hide")),
        ("phantom_leather", "phantom_hide", "phantom_leather", T, "Sunlit Leather",
         "Scrape the hide and dry it on a Drying Rack, in daylight only", has("phantom_leather")),
        ("glider_frame", "phantom_leather", "glider_frame", T, "Glider Frame",
         "Craft 4 Tool Rods, 2 Bones, Sinew and Cordage into a Glider Frame", has("glider_frame")),
        ("glider_cloak", "glider_frame", "glider_cloak", C, "Taking Wing",
         "Sew 6 Phantom Leather and the Glider Frame into a Glider Cloak at the Armor Station", has("glider_cloak")),
        ("ancient_oak", "root", "ancient_oak_rune_log", G, "The Ancient Oak",
         "Find the great hollow oak. Trails lead to it from the villages", visit("ancient_oak")),
        ("giant_antler", "ancient_oak", "giant_antler", C, "Giant Slayer",
         "Bring down the rare, keen-eyed Giant Deer for its Giant Antler. It charges anyone who hurts it and rams down the tree you climb",
         has("giant_antler")),
        ("mythic", "giant_antler", "thunderstone", C, "Gift of the Oak",
         "Offer the Giant Antler on the Offering Altar inside the Ancient Oak",
         has("thunderstone", "mistletoe_charm", "ancient_amber", "heart_of_the_oak", "antler_crown")),
        # the Oak Folk at the Ancient Oak (people/OakFolk.java, OakQuests.java, F4)
        ("oak_folk", "ancient_oak", "verdant_staff", T, "Children of the Oak",
         "Speak with the Keeper of the Oak Folk, crowned with giant deer antlers. Harm the tree or its people and they turn on you",
         by_code()),
        # the Keeper's six quests (docs/oak-quest-plan.md): oak_<quest id> is granted when that quest is done (OakQuests#handIn)
        ("harvest_wreath", "oak_folk", "harvest_wreath", T, "Summer in a Ring",
         "Weave a Harvest Wreath from Plant Fibre, a raspberry, a chanterelle and flowers: the Keeper's first quest asks for one",
         has("harvest_wreath")),
        ("oak_wreath", "harvest_wreath", "keepers_salve", T, "A Task for the Mother",
         "Give the Keeper the Harvest Wreath. Your whole tribe shares the quest line", by_code()),
        ("oak_idol", "oak_wreath", "sunken_idol", G, "What the Bog Keeps",
         "Follow a Will-o'-the-wisp to a Bog Grave on an autumn night and bring the Keeper the Sunken Idol buried there", by_code()),
        ("oak_comb", "oak_idol", "huldra_comb", G, "The Lost Daughter",
         "Win the Huldra's comb at dusk and give it to the Keeper", by_code()),
        ("oak_stag", "oak_comb", "ancient_ritual_knife", C, "The Wounded Stag",
         "Slay the Elkwight in the Scorched Barrens and bring the Keeper its Antler Crown, for the Ancient Ritual Knife", by_code()),
        ("mothers_acorn", "oak_stag", "mothers_acorn", G, "Seed of the Mother",
         "Craft a Mother's Acorn from Ancient Amber, an Animal Heart, Elkwight Bone and a Spirit Bloom", has("mothers_acorn")),
        ("oak_acorn", "mothers_acorn", "mothers_acorn", G, "Blessed",
         "Let the Keeper bless the Mother's Acorn", by_code()),
        ("oak_grove", "oak_acorn", "spirit_bloom", C, "Friend of the Oak",
         "Plant the blessed acorn far from any Ancient Oak, let the grove grow, and tell the Keeper. Every oak calls you friend", by_code()),
        ("verdant_staff", "oak_grove", "verdant_staff", G, "Verdant Staff",
         "Earn the Verdant Staff from the Keeper: 32 charges that grow saplings and crops. Lay it on an Offering Altar for a night to recharge",
         has("verdant_staff")),
        ("ritual_butchery", "oak_stag", "trophy_skull", G, "Nothing Wasted",
         "Butcher with the Ancient Ritual Knife: only it takes the Animal Heart, Fine Sinew and Trophy Skull",
         has("animal_heart", "fine_sinew", "trophy_skull")),
        ("undead_brute", "root", "minecraft:rotten_flesh", G, "The Bigger They Are",
         "Kill a Brute: the rare huge Draugr under a bearskin. When the great fist goes up, jump or step back",
         killed({"minecraft:entity_type": "minecraft:zombie", "minecraft:entity_tags": {"any_of": ["mechanical.zombie_brute"]}})),
        ("spear_skeleton", "flint_spear", "minecraft:skeleton_skull", T, "Broken Spear",
         "Kill a skeleton charging with a Flint Spear. Now and then it drops the spear",
         killed({"minecraft:entity_type": "minecraft:skeleton",
                 "minecraft:equipment": {"mainhand": {"items": check_item("flint_spear")}}})),
        ("tribe_village", "root", "sharpened_oak_log", T, "Palisade",
         "Find a Tribe Village. Stay on good terms: camps that burn for days draw raiders", visit("tribe_village")),
        # fauna: river
        ("beaver", "butcher", "raw_beaver_pelt", T, "Busy Beaver",
         "Hunt a Beaver by a forest stream or lake and butcher it for its pelt, tail, castoreum and teeth",
         has("raw_beaver_pelt", "castoreum", "beaver_tooth")),
        ("beaver_dam", "beaver", "beaver_dam", T, "Dam Builders",
         "Find a Beaver Dam across a forest creek and stand on it: beavers fell small trees, gnaw the logs and dam narrow streams",
         {**has("beaver_dam"), **stood_on("beaver_dam")}),
        ("log_bridge", "root", "minecraft:oak_log", T, "Over the Creek",
         "Walk across a log bridge: a tree fallen over a creek in the woods, resting on both banks", log_bridge()),
        ("pelt_hoop", "beaver", "pelt_hoop", T, "Stretched Thin",
         "Lace a Raw Beaver or Otter Pelt into a Stretching Hoop (4 Sticks, Twine) and let it cure outdoors by day",
         has("beaver_pelt", "otter_pelt")),
        ("waterproof_fur", "pelt_hoop", "beaver_fur_hat", G, "Water off a Beaver's Back",
         "Make a Beaver Fur Hat or an Otter Fur Cape: warm, and they keep off the chill of rain and water",
         has("beaver_fur_hat", "otter_fur_cape")),
        ("beaver_tooth_knife", "beaver", "beaver_tooth_knife", T, "Chisel Tooth",
         "Set a Beaver Tooth in a stick with Twine: a sharp little knife", has("beaver_tooth_knife")),
        ("castoreum_salve", "beaver", "castoreum_salve", T, "Old Remedy",
         "Mix Castoreum, Tallow and Bark into Castoreum Salve: heals and draws out poison. Castoreum also baits snares",
         has("castoreum_salve")),
        ("otter", "butcher", "raw_otter_pelt", T, "Sleek Swimmer",
         "Hunt an Otter along a river or rocky shore. Watch your drying fish: otters are thieves", has("raw_otter_pelt")),
        ("mosquito_swarm", "root", "mosquito_swarm_spawn_egg", T, "Bloodsuckers",
         "Swat a Mosquito Swarm. On warm evenings in the fens they come for you; smoke and fire drive them off",
         killed({"minecraft:entity_type": "mechanical:mosquito_swarm"})),
        # fauna: giants
        ("bison_tongue", "butcher", "bison_tongue", T, "Hunter's Share",
         "Butcher a Steppe Bison for its hide and the hunters' prize, the tongue. A panicked herd stampedes", has("bison_tongue")),
        ("pegged_hide", "butcher", "raw_bison_hide", T, "Pegged Out",
         "A big raw hide (Bison, Musk Ox, Rhino, Mammoth) is too big for a rack: place it on the ground to peg it out, let it cure in the sun",
         has("bison_hide", "musk_ox_hide", "rhino_hide", "mammoth_hide")),
        ("giant_rug", "pegged_hide", "bison_rug", T, "Hearthside Hide", "Make a Bison, Musk Ox or Mammoth Rug from its cured hide",
         has("bison_rug", "musk_ox_rug", "mammoth_rug")),
        ("qiviut", "butcher", "qiviut", T, "Ring of Horns",
         "Butcher a Musk Ox for Qiviut, its fine underwool. Threatened, the herd closes into a ring around its calves", has("qiviut")),
        ("rhino_horn", "butcher", "rhino_horn", G, "Charging Horn",
         "Hunt a Woolly Rhinoceros for its horn. Hurt it and it charges: step aside, and it may stun itself on a tree",
         has("rhino_horn")),
        ("hide_shield", "rhino_horn", "minecraft:shield", T, "Hide Shield",
         "Stretch a cured Rhino Hide over planks into a Shield", has("minecraft:shield")),
        ("rhino_horn_club", "rhino_horn", "rhino_horn_club", T, "Horn Club",
         "Lash a Rhino Horn onto a Tool Rod with Cordage: a slow, heavy club", has("rhino_horn_club")),
        ("mammoth_ivory", "butcher", "mammoth_ivory", C, "Mammoth Hunter",
         "Bring down a Woolly Mammoth and butcher it (Tusk Dagger or better) for its Ivory. The herd's matriarch warns once, then charges",
         has("mammoth_ivory")),
        ("ivory_edge", "mammoth_ivory", "ivory_knife", T, "Ivory Edge",
         "Craft an Ivory Knife from Mammoth Ivory (with Cordage and Leather) or Walrus Ivory: a skinning knife that can cut bears", has("ivory_knife")),
        ("ivory_figurine", "mammoth_ivory", "ivory_figurine", T, "Ivory Carver",
         "Carve Mammoth Ivory into an Ivory Figurine with a knife", has("ivory_figurine")),
        ("mammoth_tallow", "mammoth_ivory", "mammoth_fat", T, "Fat of the Land",
         "Render Mammoth Fat into Tallow on a Campfire (3 per piece)", has("mammoth_fat")),
        # end fauna: giants
        # fauna: forestbirds
        ("lek_hunter", "butcher", "capercaillie_tail_feather", T, "Lek Hunter",
         "Stalk a singing Capercaillie cock at dawn (step in while he grinds, he hears nothing then) and pluck him for his Tail Feathers",
         has("capercaillie_tail_feather")),
        ("great_bustard", "butcher", "plucked_bustard", T, "Wariest of All",
         "Bag a Great Bustard on the open plains: it runs from you long before you are close. Pluck it for a big bird's worth of meat",
         has("plucked_bustard", "raw_bustard")),
        ("owl_feather", "root", "owl_feather", T, "Silent Wings",
         "Bring down an Eagle-Owl as it hunts the forest at night, for its soft Owl Feathers",
         has("owl_feather")),
        ("silent_arrow", "owl_feather", "silent_arrow", G, "Whisper",
         "Fletch Silent Arrows with Owl Feathers at the Fletching Table: a miss lands without a sound and startles nothing",
         has("silent_arrow")),
        ("eagle_feather", "root", "eagle_feather", T, "King of the Mountains",
         "Bring down a Golden Eagle (it may steal your small game!) for Eagle Feathers and Talons",
         has("eagle_feather", "eagle_talon")),
        ("eagle_arrow", "eagle_feather", "eagle_fletched_arrow", T, "Flies True",
         "Fletch Eagle-Fletched Arrows: the hardest-hitting flint arrows",
         has("eagle_fletched_arrow")),
        ("raven_talisman", "root", "raven_talisman", G, "Ravens' Watch",
         "Bind three Raven Feathers to a Bone with Twine. Carried, the dark wears on your mind more slowly",
         has("raven_talisman")),
        # fauna: coast
        ("seal", "butcher", "raw_sealskin", T, "Seal Hunter",
         "Sneak up on a Seal on a cold shore before it slips into the water, and butcher it for Raw Sealskin and Blubber",
         has("raw_sealskin", "blubber")),
        ("sealskin", "seal", "sealskin", T, "Sealskin", "Dry the Raw Sealskin on a tall Drying Rack outdoors by day", has("sealskin")),
        ("sealskin_parka", "sealskin", "sealskin_parka", G, "Dry and Warm",
         "Sew Sealskin and Sinew into a Sealskin Parka or Boots at the Armor Station: warm, and they keep out the chill of the water",
         has("sealskin_parka", "sealskin_boots")),
        ("oil_lamp", "seal", "oil_lamp", T, "Lamp Oil",
         "Craft an Oil Lamp (rock chunks, Plant Fibre), fill it with Blubber and light it with the Fire Drill", placed("oil_lamp")),
        ("walrus", "tusk_dagger", "walrus_ivory", C, "Tusks and Blubber",
         "Kill a Walrus on the frozen sea (it fights back) and butcher it with a Tusk Dagger or better for Ivory, Blubber and hide",
         has("walrus_ivory", "raw_walrus_hide")),
        ("ivory_knife", "walrus", "ivory_knife", T, "Ivory Blade", "Craft Walrus Ivory, Twine and a Stick into an Ivory Knife",
         has("ivory_knife")),
        ("walrus_hide", "walrus", "walrus_hide", T, "Walrus Hide",
         "Dry the Raw Walrus Hide on a tall Drying Rack (it takes the whole rack). A knife cuts it into 6 Cordage", has("walrus_hide")),
        ("walrus_cuirass", "walrus_hide", "walrus_hide_cuirass", G, "Hide Armour",
         "Sew 2 Walrus Hide and Sinew into a Walrus Hide Cuirass at the Armor Station", has("walrus_hide_cuirass")),
        ("pike", "fishing", "whole_pike", T, "Water Wolf",
         "Catch a Pike in a river, fen or swamp: on the hook, or sneak up and spear it", has("whole_pike")),
        ("sturgeon", "pike", "whole_sturgeon", C, "King of the River",
         "Spear one of the rare giant Sturgeons in a river and butcher it, or hook a young one, for its roe and Isinglass",
         has("whole_sturgeon", "isinglass")),
        # fauna: coldhunters
        ("lemming", "snare", "lemming_pelt", T, "Lemming Year",
         "Catch a Lemming on the snowy plains, in a Snare or by hand. Every eighth day they swarm",
         has("raw_lemming", "lemming_pelt")),
        ("ermine_fur", "drying_rack", "ermine_fur", T, "Winter White",
         "Skin an Ermine and cure its Raw Ermine Pelt on a Drying Rack", has("ermine_fur")),
        ("ermine_mantle", "ermine_fur", "ermine_mantle", G, "Chieftain's Mantle",
         "Sew 6 Ermine Fur, Leather and Sinew into an Ermine Mantle: warm as fur and easy to enchant", has("ermine_mantle")),
        ("marten_fur", "drying_rack", "marten_fur", T, "Tree Weasel",
         "Hunt a Pine Marten (it runs up trees and robs bird nests) and cure its pelt on a Drying Rack", has("marten_fur")),
        ("marten_fur_cap", "marten_fur", "marten_fur_cap", T, "Marten Fur Cap",
         "Sew 5 Marten Fur and Sinew into a warm Marten Fur Cap", has("marten_fur_cap")),
        ("wolverine", "butcher", "raw_wolverine_pelt", C, "Glutton",
         "Kill a Wolverine (it stands its ground and steals carcasses and snare bait) and skin it",
         has("raw_wolverine_pelt", "wolverine_claw")),
        ("wolverine_hood", "wolverine", "wolverine_trimmed_hood", G, "Frost-Proof",
         "Trim a Fur Hood with 2 cured Wolverine Fur and Sinew: frost never clings to it, no more freezing",
         has("wolverine_trimmed_hood")),
        ("claw_flesher", "wolverine", "claw_flesher", T, "Claw Flesher",
         "Lash 2 Wolverine Claws, a Stick and Sinew into a skinning knife: more pelt and hide off every carcass",
         has("claw_flesher")),
        ("lynx", "butcher", "raw_lynx_pelt", C, "Night Stalker",
         "Kill a Lynx. It stalks lone wanderers at night: company, fire and torches keep it off", has("raw_lynx_pelt")),
        ("lynx_rug", "lynx", "lynx_rug", T, "Spotted Rug",
         "Cure 2 Lynx Pelts on a Drying Rack and craft them with a Bone into a Lynx Rug", has("lynx_rug")),
        # fauna: cold
        ("polar_bear_pelt", "drying_rack", "polar_bear_pelt", C, "White Bear",
         "Kill a Polar Bear (it stalks seals at the ice edge, and people too) and cure its pelt on a Drying Rack",
         has("polar_bear_pelt")),
        ("polar_bear_cloak", "polar_bear_pelt", "polar_bear_cloak", G, "Ice Walker",
         "Sew 2 Polar Bear Pelts, Leather and Sinew into a Polar Bear Cloak, the warmest thing you can wear", has("polar_bear_cloak")),
        ("polar_bear_rug", "polar_bear_pelt", "polar_bear_rug", T, "White Rug",
         "Craft a Polar Bear Pelt and a Bone into a Polar Bear Rug", has("polar_bear_rug")),
        ("polar_bear_liver", "butcher", "polar_bear_liver", T, "Too Much of a Good Thing",
         "Butcher a Polar Bear and keep its liver. The old hunters never ate it: it poisons", has("polar_bear_liver")),
        ("arctic_fox_fur", "drying_rack", "arctic_fox_fur", T, "Camp Follower",
         "Hunt an Arctic Fox (it trails polar bears for their leftovers) and cure its pelt on a Drying Rack", has("arctic_fox_fur")),
        ("arctic_fox_hat", "arctic_fox_fur", "arctic_fox_hat", T, "Snow-White Hat",
         "Sew 3 Arctic Fox Fur and Sinew into a warm Arctic Fox Hat", has("arctic_fox_hat")),
        ("snow_leopard_pelt", "drying_rack", "snow_leopard_pelt", C, "Grey Ghost",
         "Find the rare Snow Leopard on the highest peaks, bring it down and cure its pelt on a Drying Rack", has("snow_leopard_pelt")),
        ("snow_leopard_boots", "snow_leopard_pelt", "snow_leopard_boots", T, "Soft Landing",
         "Sew 2 Snow Leopard Pelts and Sinew onto Leather Boots: a fall of a few blocks no longer hurts", has("snow_leopard_boots")),
        ("snow_leopard_rug", "snow_leopard_pelt", "snow_leopard_rug", T, "Grey Rosettes",
         "Craft 2 Snow Leopard Pelts and a Bone into a Snow Leopard Rug", has("snow_leopard_rug")),
        ("snowy_owl_feather", "owl_feather", "snowy_owl_feather", T, "White Wings",
         "Bring down a Snowy Owl, the owl that hunts lemmings by day on the snow, for its feathers: they fletch Silent Arrows too",
         has("snowy_owl_feather")),
        ("black_grouse_feather", "lek_hunter", "black_grouse_tail_feather", T, "Lyre Tail",
         "Hunt a Black Grouse (in spring the cocks lek at dawn on the bog) for its Lyre Feathers: 6 arrows each",
         has("black_grouse_tail_feather")),
        ("bone_marrow", "eagle_feather", "bone_marrow", T, "Bone Breaker",
         "Find Bone Marrow where a Lammergeier dropped a bone on the rocks to crack it (it takes bones and Bone Piles)",
         has("bone_marrow")),
        ("lammergeier_feather", "bone_marrow", "lammergeier_feather", T, "Bearded Vulture",
         "Bring down a Lammergeier for its feathers: they fletch Eagle-Fletched Arrows", has("lammergeier_feather")),
        ("pika_hay", "root", "pika_hay", T, "Haymaker",
         "Take Pika Hay from a pika's hay pile on the high slopes (they make hay in summer and autumn): fodder, or 9 for a Hay Bale",
         has("pika_hay")),
        # fauna: meadow
        ("wild_cat", "butcher", "raw_wildcat_pelt", T, "Wildcat",
         "Hunt the shy, night-prowling Wild Cat of forest edges and meadows and skin it for its pelt", has("raw_wildcat_pelt")),
        ("wildcat_fur_cap", "wild_cat", "wildcat_fur_cap", T, "Tabby Cap",
         "Flesh the pelt with a knife, then craft 2 Wildcat Pelts and Sinew into a Wildcat Fur Cap", has("wildcat_fur_cap")),
        ("moleskin", "snare", "moleskin", T, "Velvet",
         "Catch a Mole: snare its runs, or dig up a fresh molehill to flush it out. Flesh its pelt into Moleskin",
         has("moleskin")),
        ("field_vole", "snare", "raw_vole", T, "Pest Control",
         "Catch a Field Vole, the pest that nibbles crops and raids chests by the fields at night", has("raw_vole")),
        ("snakeskin", "butcher", "snakeskin", T, "Shed Skin", "Butcher an Adder or a Grass Snake for Snakeskin", has("snakeskin")),
        ("snakeskin_boots", "snakeskin", "snakeskin_boots", G, "Watch Your Step",
         "Craft Leather Boots, 2 Snakeskin and Sinew into Snakeskin Boots: an adder can't bite through them",
         has("snakeskin_boots")),
        ("venom_gland", "snakeskin", "venom_gland", T, "Fangs",
         "Kill an Adder, the viper of heaths and sunny meadows, and butcher it for its Venom Gland", has("venom_gland")),
        ("poison_arrow", "venom_gland", "minecraft:tipped_arrow", T, "Venom Tips",
         "Craft 8 arrows around a Venom Gland into Arrows of Poison", has("minecraft:tipped_arrow")),
        ("snakebite_poultice", "venom_gland", "snakebite_poultice", T, "Antidote",
         "Bind a Venom Gland, Lard and Plant Fibre into Snakebite Poultices. Eating one cures poison", has("snakebite_poultice")),
    ]),
    "food": ("minecraft:gui/advancements/backgrounds/husbandry", [
        ("root", None, "blueberries", T, "Food & Farming",
         "Pick wild berries, mushrooms or nuts. Fresh food spoils: raw meat in 1 day, berries in 2", has(*BERRIES)),
        ("cooked", "root", "cooked_venison_scraps", T, "Cooked Meal",
         "Cook meat on a lit Campfire. Take it off with an empty hand before it burns", has(*COOKED)),
        ("burnt", "cooked", "burnt_food", T, "Overdone", "Leave food on the Campfire too long", has("burnt_food")),
        ("roasted", "root", "roasted_hazelnuts", T, "Roasted",
         "Roast mushrooms, hazelnuts or beechnuts on a Campfire",
         has("roasted_mushrooms", "roasted_hazelnuts", "roasted_beechnuts")),
        ("peeled_egg", "cooked", "peeled_egg", T, "Shell Game",
         "Boil an egg on the Campfire, then peel it in the crafting grid", has("peeled_egg")),
        ("cooked_bird", "cooked", "cooked_goose", T, "Game Bird",
         "Cook Raw Goose, Pheasant, Ptarmigan or Pigeon on a Campfire, or roast a whole Plucked bird",
         has("cooked_goose", "cooked_pheasant", "cooked_ptarmigan", "cooked_pigeon")),
        # fauna: river
        ("beaver_tail", "cooked", "roasted_beaver_tail", T, "Trapper's Treat",
         "Roast a Beaver Tail on the Campfire: fatty, rich and filling", has("roasted_beaver_tail")),
        ("nest_egg", "root", "goose_egg", T, "Nest Egg",
         "Take an egg from a wild Bird Nest (by rivers, in forests, on snow or bare rock). Leave one, or the birds may abandon it",
         has("#bird_eggs")),
        ("smoking_rack", "cooked", "smoking_rack", T, "Smokehouse",
         "Build a Smoking Rack (Sticks, Cordage) over or beside a burning Campfire", has("smoking_rack")),
        ("smoked", "smoking_rack", "smoked_meat", G, "Smoked",
         "Hang raw meat or fish on the Smoking Rack for 4 minutes. Keeps 30 days",
         has("smoked_meat", "smoked_fish", "smoked_haunch", "smoked_ribs", "smoked_loin")),
        ("dried", "root", "jerky", G, "Sun-Dried",
         "Put raw meat, fish, berries or mushrooms on a Drying Rack outdoors by day (faster in full sun). Keeps 30 days",
         has("#dried_meat", "dried_berries", "dried_mushrooms")),
        # woodmeat: each meat dries into its own thing (Preserving.DRYING, granted from RackFood)
        ("three_kinds_dried", "dried", "venison_jerky", G, "Larder of the North",
         "Take three different dried meats or fish off a Drying Rack: venison, beef, fowl, stockfish... Big cuts must be sliced into strips first",
         by_code()),
        ("spoiled", "root", "spoiled_food", T, "Gone Off",
         "Let food spoil. A Bark Basket or a sealed Storage Jar slows it down", has("spoiled_food")),
        ("wild_grain", "root", "einkorn_grain", T, "Wild Grains",
         "Cut wild grain with a knife (Einkorn, Emmer, Barley, Oats, Rice; best from a ripe stand in late summer), or pick Wild Peas",
         has("#grains", "peas")),
        ("flint_sickle", "wild_grain", "flint_sickle", T, "Sickle", "Tool Station: Flint + Twine + Stick",
         has("flint_sickle")),
        # wild grain stands (WildGrainBlock, Farming.onWildGrainDrops)
        ("wild_harvest", "flint_sickle", "wild_einkorn", T, "First Harvest",
         "Cut a ripe wild grain stand with a sickle in late summer, before the ears shatter: a grain each and Straw, a bonus grain now and then",
         by_code()),
        ("too_late", "wild_grain", "straw", T, "Too Late",
         "Cut wild grain whose ears have shattered: the seed lies on the ground, only Straw is left. Sneak-click a plant to see when it ripens",
         by_code()),
        ("all_wild_grains", "wild_harvest", "oat_grain", G, "Five Wild Grasses",
         "Gather the grain of all five wild grasses: Einkorn and Emmer of the plains, Barley of the dry savanna, Oats of the meadows "
         "and Rice from the shallow water of the marshes", has_all("einkorn_grain", "emmer_grain", "barley_grain", "oat_grain", "rice")),
        ("sow", "wild_grain", "minecraft:wooden_hoe", T, "Sower",
         "Till soil with a hoe and sow grain or peas on the farmland",
         placed("barley_crop", "einkorn_crop", "emmer_crop", "pea_crop", "minecraft:wheat")),
        ("sheaf", "sow", "einkorn_sheaf", T, "Harvest",
         "Harvest a ripe crop for a Sheaf. A sickle gives bonus sheaves and Straw", has("#sheaves")),
        ("crop_stakes", "sheaf", "crop_stakes", T, "Staked Field",
         "Craft Crop Stakes (Sticks, Twine) and put them on farmland: the crop grows 25% faster, and a right-click on it ripe harvests and replants it",
         has("crop_stakes")),
        ("flail", "sheaf", "flail", T, "Threshing",
         "Hold sheaves in the off hand and right-click a hard surface with a Flail for grain and Straw",
         has("flail")),
        ("straw_bed", "sheaf", "minecraft:straw_bed", G, "Rest Easy",
         "Craft a Straw Bed (3 Straw, 3 Planks) and right-click it to rest: sets spawn, keeps Phantoms away",
         has("minecraft:straw_bed")),
        ("slept_in_straw", "straw_bed", "minecraft:straw_bed", G, "Night Spins By",
         "Lie down in a Straw Bed at night. Once every player is lying down, the night runs fast till morning",
         by_code()),
        ("porridge", "wild_grain", "porridge", G, "Porridge",
         "Mix 2 Grain, a Clay Water Bucket and a Bowl, then cook it on a Campfire", has("porridge")),
        ("square_meal", "porridge", "minecraft:bread", T, "Square Meal",
         "Eat Porridge, Bread, Broth or a Stew. Prepared meals keep you full far longer than raw food",
         ate("porridge", "minecraft:bread", "broth", "stew")),
        ("wild_carrot", "root", "wild_carrot", T, "Wild Root",
         "Dig up a Wild Carrot (white flower umbels on meadows and plains). A knife or sickle gets the whole root",
         has("wild_carrot")),
        ("carrot", "wild_carrot", "minecraft:carrot", G, "Domesticated",
         "Sow Wild Carrots on farmland. Now and then a ripe harvest gives a real Carrot", has("minecraft:carrot")),
        ("sea_beet", "root", "minecraft:beetroot_seeds", T, "Shore Beet",
         "Cut Sea Beet on a beach or stony shore: Sea Beet Leaves and sometimes Beetroot Seeds",
         has("sea_beet_leaves", "minecraft:beetroot_seeds")),
        ("potato", "root", "minecraft:potato", G, "From Far Away",
         "Potatoes don't grow wild here. A few tribe elders trade seed potatoes for Leather and an Antler", has("minecraft:potato")),
        ("root_cellar", "spoiled", "root_cellar", T, "Root Cellar",
         "Build a Root Cellar (Planks, Straw) and dig it into the ground: roots keep 4x longer, other food 2x",
         has("root_cellar")),
        ("manure", "sow", "manure", T, "Manure",
         "Pick up Manure that livestock drop. Right-click farmland with it: fertility +2", has("manure")),
        ("compost", "manure", "compost", T, "Compost",
         "Build a Compost Heap (Sticks, Leaf Litter, a copper ingot) and fill it with plant waste", has("compost")),
        ("scarecrow", "sheaf", "scarecrow", T, "Scarecrow",
         "Build a Scarecrow (copper ingot bell, Carved Pumpkin, Straw, Raw Hide) to keep crows off the crops",
         has("scarecrow")),
        ("flour", "wild_grain", "flour", T, "Grind",
         "Build a Quern (Cobblestone, Stick, copper ingot axle) and grind Grain into Flour", has("flour")),
        ("dough", "flour", "dough", T, "Dough", "Mix 2 Flour and a Clay Water Bucket into Dough", has("dough")),
        ("bread", "dough", "minecraft:bread", G, "Daily Bread",
         "Bake Dough on a Baking Stone beside a Campfire, or in the kiln at 200°", has("minecraft:bread")),
        ("hearty_stew", "cooked", "stew", G, "Hearty Stew",
         "Simmer 4 or more ingredients in a Bronze Kettle of water over a fire, then ladle the stew out with a Bowl", by_code()),
        ("blood_sausage", "cooked", "blood_sausage", T, "Black Pudding",
         "Mix a Blood Bucket with 2 Flour and Lard into Raw Blood Sausage, then cook it on a Campfire", has("blood_sausage")),
        # fauna: giants
        ("giant_meat", "cooked", "cooked_mammoth", T, "Ice Age Feast",
         "Cook Mammoth, Rhino, Bison or Musk Ox meat on a Campfire", has("cooked_mammoth", "cooked_rhino", "cooked_bison", "cooked_musk_ox")),
        ("bison_tongue_roast", "giant_meat", "cooked_bison_tongue", T, "Delicacy",
         "Roast a Bison Tongue on a Campfire: the most filling cut of all", has("cooked_bison_tongue")),
        # end fauna: giants
        # fauna: forestbirds
        ("forest_fowl", "cooked_bird", "cooked_capercaillie", T, "Feast of the Forest",
         "Cook Raw Capercaillie or Raw Bustard on a Campfire, or roast a whole Plucked one",
         has("cooked_capercaillie", "cooked_bustard")),
        ("ground_nest", "nest_egg", "bustard_egg", T, "Ground Nest",
         "Take an egg from a Capercaillie nest on the pine-forest floor or a Great Bustard nest out in the grass",
         has("capercaillie_egg", "bustard_egg")),
        # fauna: coast
        ("sea_meat", "cooked", "cooked_seal_meat", T, "Sea Meat", "Cook Seal or Walrus meat on a Campfire",
         has("cooked_seal_meat", "cooked_walrus_meat")),
        ("caviar", "root", "sturgeon_roe", T, "Caviar", "Take the roe from a Sturgeon: little food, but very filling",
         has("sturgeon_roe")),
        # fauna: coldhunters
        ("taiga_fare", "cooked", "cooked_lynx", T, "Taiga Fare",
         "Cook the meat of a Lynx, Wolverine, Pine Marten, Ermine or Lemming on a Campfire",
         has("cooked_lynx", "cooked_wolverine", "cooked_marten", "cooked_ermine", "cooked_lemming")),
        # fauna: cold
        ("arctic_fare", "cooked", "cooked_polar_bear", T, "Arctic Fare",
         "Cook Polar Bear, Arctic Fox, Snow Leopard, Pika or Black Grouse meat on a Campfire",
         has("cooked_polar_bear", "cooked_arctic_fox", "cooked_snow_leopard", "cooked_pika", "cooked_black_grouse")),
        ("bone_marrow_eaten", "arctic_fare", "bone_marrow", T, "Marrow Feast",
         "Eat Bone Marrow, cracked out of a bone a Lammergeier dropped: rich and filling", ate("bone_marrow")),
        # fauna: meadow
        ("small_game", "cooked", "cooked_wildcat", T, "Small Game",
         "Roast Wildcat Meat, a Mole, a Vole or Snake Meat on the Campfire",
         has("cooked_wildcat", "cooked_mole", "cooked_vole", "cooked_snake")),
    ]),
    "bronze_age": ("minecraft:block/cut_copper", [
        ("root", None, "malachite", T, "Bronze Age",
         "Look for green Malachite or Native Copper among loose rocks: copper ore lies below",
         has("malachite", "native_copper", "cassiterite", "minecraft:raw_copper")),
        ("raw_copper", "root", "minecraft:raw_copper", T, "Copper Ore",
         "Mine Copper Ore with a stone pickaxe for Raw Copper", has("minecraft:raw_copper")),
        # big ore veins (worldgen/OreVeins.java, gen_ore_veins.py): granted on breaking a Raw Block
        ("mother_lode", "raw_copper", "minecraft:raw_copper_block", G, "Mother Lode",
         "Mine a Raw Block out of a big ore vein: long bands of ore in odd stone, deeper for each metal. A Miner's map can lead you to one",
         by_code()),
        ("pan", "root", "pan", T, "Prospector", "Craft a Pan from Planks and Twine", has("pan")),
        ("panning", "pan", "pan_with_gravel", T, "Panning",
         "Right-click Gravel or Sand with the Pan, then hold right-click in water for Cassiterite and copper",
         has("pan_with_gravel", "pan_with_sand")),
        ("stone_anvil", "root", "stone_anvil", T, "Stone Anvil",
         "Craft a Stone Anvil from rock chunks and Cobblestone, with the Flint Pickaxe", has("stone_anvil")),
        ("crushed", "stone_anvil", "crushed_copper_ore", T, "Crushed Ore",
         "Put ore on the Stone Anvil and strike it 4 times with a pickaxe as hammerstone",
         has("crushed_copper_ore", "crushed_tin_ore")),
        ("concentrate", "crushed", "copper_concentrate", T, "Concentrate",
         "Hold an empty Pan and crushed ore in the other hand, use it in water. Worth double in the crucible",
         has("copper_concentrate", "tin_concentrate")),
        ("tuyere", "root", "clay_tuyere", T, "Tuyere",
         "Shape 3 Clay Balls into an Unfired Clay Tuyere and fire it in the kiln (600°)", has("clay_tuyere")),
        ("bellows", "tuyere", "bellows", G, "Bellows",
         "Craft Bellows, set it facing the kiln's firebox and pump it: +40° per click", has("bellows")),
        ("molds", "root", "clay_ingot_mold", T, "Mold Maker",
         "Shape a mold from Clay Balls at the Mold Bench and fire it in the kiln (600°)",
         has("clay_ingot_mold", "clay_pickaxe_head_mold", "clay_axe_head_mold", "clay_shovel_head_mold",
             "clay_hoe_head_mold", "clay_knife_blade_mold", "clay_tool_rod_mold")),
        ("molten", "bellows", "molten_crucible", G, "Molten Copper",
         "Click copper ore onto a Crucible and melt it in the kiln: copper needs 1085°", has("molten_crucible")),
        ("copper_ingot", "molten", "minecraft:copper_ingot", T, "Pour",
         "Pour the molten crucible into a Clay Ingot Mold within 60 s", has("minecraft:copper_ingot")),
        ("rough_cast", "molten", "rough_cast_copper_pickaxe_head", T, "Cast",
         "Pour molten copper into a tool head mold and take out the Rough Cast head",
         has(*[f"rough_cast_copper_{p}" for p in ("pickaxe_head", "axe_head", "shovel_head", "hoe_head", "knife_blade", "tool_rod")])),
        ("whetstone", "rough_cast", "whetstone", T, "Whetstone",
         "Build a Whetstone from Sandstone, Sticks and Planks", has("whetstone")),
        ("sharpen", "whetstone", "copper_pickaxe_head", T, "Sharpen",
         "Right-click the Whetstone 4 times with a Rough Cast head",
         has(*[f"copper_{p}" for p in ("pickaxe_head", "axe_head", "shovel_head", "hoe_head", "knife_blade", "tool_rod")])),
        ("copper_pickaxe", "sharpen", "minecraft:copper_pickaxe", G, "Copper Pickaxe",
         "Tool Station: Copper Pickaxe Head + Cordage + Tool Rod. It mines Tin Ore", has("minecraft:copper_pickaxe")),
        ("copper_tools", "sharpen", "minecraft:copper_axe", T, "Coppersmith",
         "Assemble a Copper Axe, Shovel, Hoe or Knife at the Tool Station",
         has("minecraft:copper_axe", "minecraft:copper_shovel", "minecraft:copper_hoe", "copper_knife")),
        ("better_haft", "copper_tools", "copper_tool_rod", T, "A Better Haft",
         "Take a tool with a metal Tool Rod (copper, bronze, iron or steel) from the Tool Station: the rod lasts and hits harder", by_code()),
        ("tin", "copper_pickaxe", "cassiterite", T, "Tin",
         "Mine Tin Ore with the Copper Pickaxe and crush the Cassiterite on the Stone Anvil", has("crushed_tin_ore")),
        ("bronze", "tin", "bronze_ingot", C, "Bronze!",
         "Melt about 9 parts copper and 1 part tin in a Crucible at 950° and cast it",
         has("bronze_ingot", *[f"rough_cast_bronze_{p}" for p in ("pickaxe_head", "axe_head", "shovel_head", "hoe_head",
                                                                   "knife_blade", "saw_blade", "plate", "tool_rod")])),
        ("bronze_pickaxe", "bronze", "bronze_pickaxe", G, "Bronze Pickaxe",
         "Cast, sharpen and assemble a Bronze Pickaxe. It mines Iron Ore", has("bronze_pickaxe")),
        ("raw_iron", "bronze_pickaxe", "minecraft:raw_iron", C, "Toward Iron",
         "Mine Iron Ore with a Bronze Pickaxe. The Iron Age awaits", has("minecraft:raw_iron")),
        ("bronze_tools", "bronze", "bronze_axe", T, "Bronzesmith",
         "Assemble a Bronze Axe, Shovel, Hoe or Knife (the knife can butcher bears)",
         has("bronze_axe", "bronze_shovel", "bronze_hoe", "bronze_knife")),
        ("written_word", "bronze_tools", "minecraft:writable_book", G, "The Written Word",
         "Cut Sugar Cane into Paper with a Bronze Knife, bind a Book with Leather, and make a Book and Quill with Soot Ink "
         "(2 Soot + Tallow or Lard) and a Feather", has("minecraft:writable_book")),
        ("bronze_weapons", "bronze", "bronze_sword", G, "Bronze Blade",
         "Fire spear or sword molds, cast and sharpen, then assemble a Bronze Spear or Bronze Sword",
         has("bronze_spear", "bronze_sword")),
        ("bronze_lantern", "bronze", "bronze_lantern", T, "Horn and Bronze",
         "Craft a Bronze Lantern (3 Bronze Ingots, a Bronze Nugget, Plant Fibre) and fill it with fat. Its sheltered flame burns in the bad air below y -30",
         has("bronze_lantern")),
        ("steady_flame", "bronze_lantern", "bronze_lantern", G, "Steady Flame",
         "Hold a lit lamp below y -30, where torches choke within a minute",
         by_code()),
        ("bronze_arrows", "bronze", "bronze_arrow", T, "Bronze Tips",
         "Shape a Clay Arrowheads Mold (3 Clay Balls), cast bronze in it, grind the sprue into 4 Bronze Arrowheads and fletch Bronze Arrows: 3 damage, seldom break",
         has("bronze_arrow")),
        ("armor_station", "bronze", "armor_station", T, "Armor Station",
         "Cast and sharpen a Bronze Plate, then build an Armor Station from 2 Bronze Plates, a Bronze Ingot, Planks and a Crafting Table",
         has("armor_station")),
        ("gem_bench", "armor_station", "gem_bench", T, "Gem Bench",
         "Craft a Gem Bench from 2 Bronze Plates, a Bronze Chisel and Planks. Chisel a Flawless gem into a tool there",
         has("gem_bench")),
        ("gem_set", "gem_bench", "mechanical:flawless_topaz", G, "Set in Stone",
         "Chisel a Flawless gem into a tool at the Gem Bench: it gives its bonus in your hand, and the gem shows on the tool",
         by_code()),
        # magic/Staffs.java: the Novice Staff Maker's Bench and dynamic staffs (docs/staff-crafting-plan.md)
        ("staff_bench", "gem_bench", "novice_staff_bench", T, "Novice Staff Maker's Bench",
         "Build a Novice Staff Maker's Bench from 2 Bronze Plates, a Bronze Tool Rod, 4 Planks, Arcane Dust and Cut Clear Quartz",
         has("novice_staff_bench")),
        # magic/GemCutterMenu.java: the Novice Gem Cutter's Bench (docs/staff-crafting-plan.md, "Gem Cutter's Bench")
        ("novice_gem_bench", "gem_bench", "novice_gem_bench", T, "Novice Gem Cutter's Bench",
         "Build a Novice Gem Cutter's Bench from 2 Bronze Plates, a Bronze Ingot, 4 Planks, Smooth Stone and Arcane Dust",
         has("novice_gem_bench")),
        ("first_flawless", "novice_gem_bench", "mechanical:flawless_garnet", G, "Cut Above",
         "Cut a tier 1-2 gem to Flawless at the Novice Gem Cutter's Bench with Arcane Dust. The chance is shown first; a failed cut loses only the dust",
         by_code()),
        ("first_staff", "staff_bench", "mage_staff", G, "A Staff of Your Own",
         "Make a staff at the bench: a cut gem, Arcane Dust and two Rough Logs. The gem gives its element, the wood its power",
         by_code()),
        ("inscribed_staff", "first_staff", "rune_of_flame", G, "Written in the Wood",
         "Inscribe a rune on a staff at the bench (Magic 10). Shift + right-click casts its special spell: a Novice bench's inscription uses "
         "up one rune of its kind each time, the Order's Arcane bench makes it permanent", by_code()),
        ("moonwood_staff", "first_staff", "moonwood_rough_log", C, "Moonlit Shaft",
         "Make a staff with a Rough Moonwood Log: the best wood for magic, and Moon magic once you reach Magic 50",
         by_code()),
        ("flawless_staff", "first_staff", "mechanical:flawless_ruby", G, "Without a Flaw",
         "Make a staff with a Flawless gem. Its full power and second element wake as your Magic grows (25, then 50)",
         by_code()),
        ("special_spell", "inscribed_staff", "rune_of_frost", G, "The Second Spell",
         "Cast the special spell of the rune on your staff with Shift + right-click", by_code()),
        # magic/Spells.java: the staff's base spell (docs/staff-crafting-plan.md, "Spell-typer")
        ("first_spell", "first_staff", "minecraft:fire_charge", T, "First Spell",
         "Right-click with a staff to cast its spell: a Fire staff throws a Fireball, an Ice staff an Ice Shard. Each cast costs mana "
         "from the orb, and the staff must rest a moment before the next", by_code()),
        ("channeler", "first_spell", "mechanical:arcane_dust", G, "Channeler",
         "Hold right-click with an Arcane or Death staff for five seconds: an Arcane Beam or a Life Drain flows as long as your mana lasts. "
         "A hard blow breaks it", by_code()),
        ("bronze_armor", "armor_station", "bronze_helmet", G, "Bronze Plate",
         "Rivet Bronze Plates onto Leather with a pickaxe or hammer at the Armor Station: a Bronze Helmet or Greaves",
         has("bronze_helmet", "bronze_greaves")),
        ("furnace_bricks", "bronze", "furnace_bricks", T, "Firebrick",
         "Shape Clay Balls and Sand into Unfired Furnace Bricks, fire them in the kiln (600°) and put 4 together",
         has("furnace_brick", "furnace_bricks")),
        ("smelting_furnace", "furnace_bricks", "furnace_tap", G, "Smelting Furnace",
         "Build 3x3x3 Furnace Bricks with only the middle empty, a Furnace Chute on top, a Furnace Tap mid-bottom front. Throw ore and Charcoal onto the chute, light it",
         by_code()),
        ("tap_metal", "smelting_furnace", "clay_channel", C, "Tapped",
         "Sneak-use the tap to open it: molten metal fills Clay Channels downhill and runs into a Clay Mold. A quarter more metal per ore",
         by_code()),
        ("scoop_channel", "tap_metal", "crucible", T, "Skimming",
         "Use an empty Crucible on a Clay Channel with metal in it to scoop it out. Channels laid down a one-block step slope like rails",
         by_code()),
        ("kettle", "bronze", "bronze_kettle", G, "Kettle",
         "Shape a Clay Kettle Mold (28 Clay Balls) at the Mold Bench and fire it, pour 8 units of bronze into it and grind the casting on the Whetstone",
         has("bronze_kettle")),
        ("hide_glue", "kettle", "hide_glue", T, "Sticky Business",
         "Boil Raw Hide, Rabbit Hide or Fish Bones in the kettle. Hide Glue hafts tools in place of Cordage", has("hide_glue")),
        ("tanned", "kettle", "minecraft:leather", T, "Tanner",
         "Boil Bark with Scraped Hides in the kettle: 3 Leather from every 2 hides, rain or shine", by_code()),
        ("blood_kettle", "kettle", "bronze_blood_bucket", T, "Not a Drop Wasted",
         "Stand a Bronze Kettle under a Hanging Rack and skin the carcass on it. Scoop the full kettle with a Bronze Bucket",
         has("blood_bucket", "bronze_blood_bucket")),
        ("bronze_saw", "bronze", "bronze_saw", T, "Saw",
         "Cast a saw blade and assemble a Bronze Saw. Log + Saw makes 4 Planks", has("bronze_saw")),
        ("yew_longbow", "bronze_saw", "yew_longbow", G, "Longbowman",
         "Saw a Yew Rough Log into a Yew Stave with the Bronze Saw, then string it at the Tool Station with Sinew and Leather. Slow to draw, hits hard",
         has("yew_longbow")),
        ("potters_wheel", "bronze_saw", "potters_wheel", T, "Potter's Wheel",
         "Build a Potter's Wheel (Planks, Bronze Saw, Bronze Ingot, Cobblestone)", has("potters_wheel")),
        ("storage_jar", "potters_wheel", "storage_jar", G, "Storage Jar",
         "Throw 4 Clay Balls on the wheel and fire the jar. Sealed, food spoils 4x slower", has("storage_jar")),
        ("water_jug", "potters_wheel", "water_jug", T, "Water Jug",
         "Throw 3 Clay Balls on the wheel and fire the jug. Holds 6 pours", has("water_jug")),
        ("flower_pot", "potters_wheel", "minecraft:flower_pot", T, "Potted",
         "Throw 2 Clay Balls on the wheel into an Unfired Flower Pot and fire it in the kiln (600°)", has("minecraft:flower_pot")),
        ("decorated_pot", "potters_wheel", "minecraft:decorated_pot", T, "Potter's Pride",
         "Throw 4 Clay Balls on the wheel into an Unfired Decorated Pot and fire it in the kiln (600°)", has("minecraft:decorated_pot")),
        ("sherd_pot", "decorated_pot", "minecraft:arms_up_pottery_sherd", G, "Storyteller",
         "Press a Pottery Sherd into a finished Unfired Decorated Pot while it is still on the wheel. Fired, the pot keeps the picture",
         by_code()),
        ("wooden_wheel", "bronze_saw", "wooden_wheel", T, "Wheelwright",
         "Craft a Wooden Wheel: Planks, Tool Rods, a Bronze Ingot hub and the Bronze Saw", has("wooden_wheel")),
        ("cart", "wooden_wheel", "cart", G, "On Wheels", "Build a Wheeled Cart from 2 Wooden Wheels, Planks and Tool Rods",
         has("cart")),
        ("full_cart", "cart", "raw_haunch", T, "Two for the Road",
         "Load two carcasses onto a Wheeled Cart. It holds 6 room: a light body takes 1, a medium 2, a large 3", by_code()),
        ("livestock_cart", "cart", "minecraft:lead", T, "Market Day",
         "Lead a cow, sheep, pig or hen to a Wheeled Cart or Wagon and right-click it: it climbs on, tied by its lead", by_code()),
        ("storage_cart", "cart", "minecraft:chest", T, "Storage Cart",
         "Right-click an empty Wheeled Cart with a Chest to mount it: 54 slots on wheels (right-click to open)", by_code()),
        ("rope_halter", "bronze", "rope_halter", T, "Rope Halter",
         "Craft 3 Cordage into a Rope Halter. Sneak up to a Wild Horse and feed it grain to earn its trust",
         has("rope_halter")),
        ("tame_horse", "rope_halter", "minecraft:saddle", G, "Horse Whisperer",
         "Halter a Wild Horse that trusts you and keep feeding it until it is tame", tamed("tame_horse")),
        ("saddle_blanket", "tame_horse", "hide_saddle_blanket", T, "Bareback No More",
         "Craft a Hide Saddle Blanket (3 Leather, 2 Cordage) for full speed and jumps", has("hide_saddle_blanket")),
        ("saddlebags", "tame_horse", "leather_satchel", T, "Saddlebags",
         "Right-click a tamed horse with a Leather Satchel. Two fit, one on each side; sneak + right-click to pack them, shears take them off",
         by_code()),
        ("water_the_horse", "tame_horse", "minecraft:water_bucket", T, "Water Stop",
         "Load and distance tire a horse: it slows, and worn out it lies down. Right-click a tired horse with a Water Bucket, or let it drink in shallow water",
         by_code()),
        ("pack_horse", "tame_horse", "raw_haunch", T, "Pack Horse",
         "Carry a body on your shoulders and right-click a tamed horse: it hangs on the horse's side. Hang one on each side",
         by_code()),
        ("leather_barding", "tame_horse", "minecraft:leather_horse_armor", T, "Leather Barding",
         "Sew Leather Horse Armor at the Leatherworking Bench (7 Leather, 4 Thread) and dye it as you like", has("minecraft:leather_horse_armor")),
    ]),
}

# skills (Skills.addXp awards these)
TABS["stone_age"][1].extend([
    ("skill_level_up", "root", "minecraft:experience_bottle", T, "Practice Makes Better",
     "Raise any skill to level 2: press K to see your skills. They grow from doing things", by_code()),
    ("skill_50", "skill_level_up", "minecraft:experience_bottle", G, "Journeyman",
     "Raise any skill to level 50", by_code()),
    ("skill_100", "skill_50", "minecraft:experience_bottle", C, "Master",
     "Raise any skill to level 100", by_code()),
    ("total_level_100", "skill_level_up", "minecraft:experience_bottle", G, "Jack of All Trades",
     "Reach a total level of 100 across all your skills", by_code()),
])

# fauna: waterfowl
TABS["wilderness"][1].extend([
    ("pluck_swan", "pluck_goose", "plucked_swan", T, "Swan Song",
     "Bring down a Mute Swan and pluck it: Down, a Swan Quill and a big Plucked Swan. Keep clear of its nest", has("plucked_swan")),
    ("down_tinder", "pluck_goose", "down", T, "Light as Down",
     "Pluck Down from a Mallard or Mute Swan. Laid in an unlit campfire, Fire Pit or kiln it is the best tinder", has("down")),
    ("heron_bill", "butcher", "heron_bill", T, "Patient Fisher",
     "Butcher a Grey Heron for its Heron Bill: a knife carves it into 2 Bone Fish Hooks", has("heron_bill")),
    ("plume_headdress", "heron_bill", "plume_headdress", T, "Among the Reeds",
     "Make a Plume Headdress from Heron Plumes, Down and Leather: herons and cranes let you come close", has("plume_headdress")),
    ("bone_flute", "butcher", "bone_flute", G, "First Music",
     "Carve a Hollow Bird Bone (swan, crane) or a Vulture Wing Bone into a Bone Flute. Playing it lifts the spirits around you", has("bone_flute")),
])
TABS["food"][1].extend([
    ("cooked_waterfowl", "cooked_bird", "cooked_swan", T, "Swan Feast",
     "Cook Raw Mallard, Swan, Heron or Crane on a Campfire, or roast the whole Plucked bird",
     has("cooked_mallard", "cooked_swan", "cooked_heron", "cooked_crane")),
    ("swan_egg", "nest_egg", "swan_egg", T, "Swan's Egg", "Take an egg from a Mute Swan's nest without getting chased off",
     has("swan_egg")),
])


# fauna: mountain
TABS["wilderness"][1].extend([
    ("ibex", "butcher", "ibex_horn", T, "Lord of the Peaks",
     "Get close to an Ibex on the peaks (it flees uphill, up the rock face) and butcher it for its Horns and pelt",
     has("ibex_horn", "raw_ibex_pelt")),
    ("horn_bow", "sinew_bow", "horn_bow", G, "Composite Bow",
     "Tool Station: 2 Sinew + Sinew Bow + 2 Ibex Horns makes the Horn Bow: its arrows fly faster and hit harder", has("horn_bow")),
    ("fat_tanning", "scraped_hide", "chamois_leather", T, "Fat Tanning",
     "Work a raw Ibex, Saiga or Hyena pelt or a Raw Chamois Hide with a knife and fat (Tallow, Lard, Bear or Marmot Fat) in the grid",
     has("ibex_pelt", "saiga_pelt", "hyena_pelt", "chamois_leather")),
    ("chamois_boots", "fat_tanning", "chamois_boots", T, "Sure-Footed",
     "Sew 3 Chamois Leather and Sinew into Chamois Boots at the Armor Station: long falls hurt less", has("chamois_boots")),
    ("marmot", "snare", "marmot_pelt", T, "Sentinel",
     "Catch a Marmot before its whistle sends the colony - and every animal around - running", has("marmot_pelt", "marmot_fat")),
    ("saiga", "arrows", "saiga_horn", T, "Steppe Runner",
     "Bring down a Saiga, the most skittish game of the steppe (take a bow), and take its amber horns", has("saiga_horn", "raw_saiga_pelt")),
    ("horn_window", "saiga", "horn_window", T, "Amber Light",
     "Set Saiga Horns in a lattice of sticks: Horn Windows let the light in", has("horn_window")),
    ("cave_bear", "bear", "cave_bear_skull", C, "Cave Bear",
     "Wake a Cave Bear in its den under the mountains, survive, and butcher it with a Tusk Dagger or better: its skull is your trophy",
     has("cave_bear_skull", "raw_cave_bear_pelt")),
    ("cave_bear_pelt", "cave_bear", "cave_bear_pelt", T, "Ice Age Fur",
     "Dry the Raw Cave Bear Pelt on a tall Drying Rack outdoors by day (it takes the whole rack)", has("cave_bear_pelt")),
    ("cave_hyena", "raw_wolf_pelt", "hyena_fang", T, "Laughing Thieves",
     "Kill a Cave Hyena - they steal carcasses and harass you at night in packs - for its fangs and spotted pelt",
     has("hyena_fang", "raw_hyena_pelt")),
])
TABS["food"][1].extend([
    ("mountain_meat", "cooked", "cooked_ibex_meat", T, "Mountain Fare",
     "Cook Ibex, Chamois, Marmot, Saiga, Cave Bear or Hyena meat on a Campfire",
     has(*[f"cooked_{m}_meat" for m in ("ibex", "chamois", "marmot", "saiga", "cave_bear", "hyena")])),
    ("marmot_salve", "root", "marmot_salve", T, "Marmot Grease",
     "Mix 2 Marmot Fat with Juniper Berries into Marmot Salve: rub it on to heal", has("marmot_salve")),
])


# fauna: underground (Cave Hyena and Cave Bear are the mountain fauna's; underground they come only in total darkness)
TABS["wilderness"][1].extend([
    ("giant_centipede", "deep_cold", "centipede_fang", T, "Look Up",
     "Kill a Giant Centipede in the dark below Y 0 - it clings to cave ceilings and drops on you - and butcher it for chitin, fangs and venom",
     has("centipede_chitin", "centipede_fang")),
    ("chitin_vest", "giant_centipede", "chitin_vest", T, "Plated",
     "Sew 7 Centipede Chitin and Sinew into a Chitin Vest: a chestplate long before bronze", has("chitin_vest")),
    ("centipede_venom", "giant_centipede", "centipede_venom_sac", T, "Venom of the Deep",
     "Ring a Centipede Venom Sac with 8 Arrows for 8 Arrows of Poison, or bind it with Lard and Plant Fibre into Snakebite Poultice",
     has("centipede_venom_sac")),
])
TABS["food"][1].extend([
    ("cooked_centipede", "cooked", "cooked_centipede", T, "Crunchy", "Cook a Raw Centipede on a Campfire", has("cooked_centipede")),
    ("cooked_folk", "cooked_centipede", "cooked_troll_meat", T, "Strange Meat",
     "Cook the meat of a Vittra, a Troll or a Lindworm on a Campfire", has("cooked_vittra_meat", "cooked_troll_meat", "cooked_lindworm_meat")),
])
# the folk of the dark (Nordic folklore): Vittra, Troll, Lindworm - light is the defence
TABS["wilderness"][1].extend([
    ("vittra", "deep_cold", "vittra_eye", T, "Hush",
     "Kill a Vittra below Y 0 - it hunts by sound: mining and sprinting call it, torchlight keeps it off - and butcher it for hide and eyes",
     has("vittra_hide", "vittra_eye")),
    ("vittra_hood", "vittra", "vittra_hood", T, "Unheard", "Sew 5 Vittra Hide into a Vittra Hood: no vittra hears you through it",
     has("vittra_hood")),
    ("vittra_eyes", "vittra", "minecraft:glass_bottle", T, "Eyes of the Dark",
     "Put a Vittra Eye in a Glass Bottle: a Potion of Night Vision",
     {"crafted": {"trigger": "minecraft:recipe_crafted", "conditions": {"recipes": "mechanical:night_vision_potion_from_vittra_eye"}}}),
    ("troll", "deep_cold", "troll_tusk", G, "Troll Slayer",
     "Kill a Troll below Y -30 - it shuns torchlight - and butcher it with a tusk-grade knife for its hide, hair and tusks",
     has("troll_hide", "troll_tusk")),
    ("troll_stone", "troll", "troll_stone", C, "Sunrise", "Lure a Troll out under the open sky by day: it turns to stone. Mine a Troll Stone",
     has("troll_stone")),
    ("trollhide_coat", "troll", "trollhide_coat", T, "Thick Skinned", "Sew 7 Troll Hide and Sinew into a Trollhide Coat", has("trollhide_coat")),
    ("troll_tusk_knife", "troll", "troll_tusk_knife", T, "Tusk and Twine",
     "Bind a Troll Tusk to a stick with Twine: a skinning knife that cuts the thickest hides", has("troll_tusk_knife")),
    ("lindworm", "troll", "lindworm_scale", C, "Wyrmslayer",
     "Slay a Lindworm in the deepest dark below Y -45 - fast, armoured, venomous - and claim the hoard it lay on",
     killed({"minecraft:entity_type": "mechanical:lindworm"})),
    ("lindworm_scale_armor", "lindworm", "lindworm_scale_chestplate", G, "Dragon Scale",
     "Make armour of Lindworm Scales", has("lindworm_scale_helmet", "lindworm_scale_chestplate", "lindworm_scale_leggings", "lindworm_scale_boots")),
    ("lindworm_fang_blade", "lindworm", "lindworm_fang_blade", T, "Fang Blade", "Bind two Lindworm Fangs to a stick: the Lindworm Fang Blade",
     has("lindworm_fang_blade")),
    ("lindworm_heart", "lindworm", "lindworm_heart", T, "Heart of the Wyrm", "Eat the Lindworm Heart: its strength becomes yours",
     ate("lindworm_heart")),
])



# fauna: warm
TABS["bronze_age"][1].extend([
    ("tame_onager", "rope_halter", "pack_baskets", G, "Beast of Burden",
     "Win over a skittish Onager with feed, halter it and keep feeding it until it is tame", tamed("tame_onager")),
    ("pack_baskets", "tame_onager", "pack_baskets", T, "Pack Animal",
     "Sling Pack Baskets (2 Bark Baskets, Scraped Hide, Cordage) on a tame Onager: it carries your load", has("pack_baskets")),
])
TABS["wilderness"][1].extend([
    ("tortoise_shell", "butcher", "tortoise_shell", T, "Slow and Steady",
     "Butcher a Tortoise. Pulled into its shell it shrugs off most blows", has("tortoise_shell")),
    ("shell_rattle", "tortoise_shell", "shell_rattle", T, "Rattle",
     "Bind a Tortoise Shell with gravel inside onto a stick: held in hand it keeps predators off like a torch", has("shell_rattle")),
    ("lizard_tail", "root", "lizard_tail", T, "Left Holding the Tail",
     "Grab at a Desert Lizard: it sheds its tail and escapes", has("lizard_tail")),
    ("water_buffalo", "butcher", "buffalo_horn", C, "Herd Bull",
     "Bring down a Water Buffalo (its whole herd will charge you) and butcher it with a Tusk Dagger or better",
     has("buffalo_horn", "raw_buffalo_hide")),
    ("leopard", "butcher", "raw_leopard_pelt", C, "Tree Cat",
     "Kill a Leopard. It sleeps up in the trees by day and drops on its prey at dusk", has("raw_leopard_pelt")),
    ("leopard_rug", "leopard", "leopard_rug", T, "Rosettes",
     "Fat-tan 2 Raw Leopard Pelts with a knife and Tallow or Lard, then craft them with a Bone into a Leopard Rug",
     has("leopard_rug")),
    ("jungle_plumage", "butcher", "peacock_feather", T, "Jungle Plumage",
     "Pluck a Peacock for its eyed feathers, or a Hornbill for its casque", has("peacock_feather", "hornbill_casque")),
])
TABS["food"][1].extend([
    ("warm_fare", "cooked", "cooked_buffalo_meat", T, "Far Country Fare",
     "Cook the meat of an Onager, Tortoise, Water Buffalo, Tapir or Leopard, or a Lizard Tail, on a Campfire",
     has(*[f"cooked_{m}" for m in ("onager_meat", "tortoise_meat", "buffalo_meat", "tapir_meat", "leopard_meat", "lizard_tail")])),
    ("jungle_fowl_egg", "root", "jungle_fowl_egg", T, "First Chicken",
     "Pick up an egg a Jungle Fowl hen laid. Throw it: it may hatch a chick", has("jungle_fowl_egg")),
])
# end fauna: warm
# fauna: jungle (wildlife/jungle/JungleFauna.java, docs/fauna/jungle.md)
TABS["wilderness"][1].extend([
    ("tiger", "butcher", "raw_tiger_pelt", C, "Stripes in the Bamboo",
     "Kill a Tiger. Creeping through the thicket it can't be seen until it is almost upon you", has("raw_tiger_pelt")),
    ("tiger_rug", "tiger", "tiger_rug", T, "Tiger Skin Rug",
     "Fat-tan 2 Raw Tiger Pelts with a knife and Tallow or Lard, then craft them with a Bone into a Tiger Rug", has("tiger_rug")),
    ("tiger_mantle", "tiger", "tiger_pelt_mantle", T, "Tiger Mantle",
     "Sew 2 Tiger Pelts and 2 Sinew into a Tiger Pelt Mantle and wear it in the Cloak slot", has("tiger_pelt_mantle")),
    ("python_skin", "butcher", "python_skin", T, "Coils",
     "Butcher a Python. It drops from the branches and squeezes until someone strikes it loose", has("python_skin")),
    ("orangutan_hair", "butcher", "orangutan_hair", T, "Thief of the Canopy",
     "Butcher an Orangutan, the ape that pelts you with fruit and steals what you leave lying about", has("orangutan_hair")),
    ("saltwater_crocodile", "butcher", "raw_crocodile_hide", C, "Death Roll",
     "Kill a Saltwater Crocodile, the still log in the mangrove water, and butcher it with a Tusk Dagger or better",
     has("raw_crocodile_hide")),
    ("crocodile_armor", "saltwater_crocodile", "crocodile_hide_cuirass", T, "Scale Armour",
     "Fat-tan a Crocodile Hide and sew a piece of Crocodile Hide armour at the Leatherworking Bench",
     has("crocodile_hide_helmet", "crocodile_hide_cuirass", "crocodile_hide_leggings", "crocodile_hide_boots")),
    ("blowpipe", "root", "blowpipe", T, "Silent Darts",
     "Make a Blowpipe from 3 Bamboo and puff Darts (Bamboo and a Feather) at your quarry", has("blowpipe")),
    ("poison_dart", "blowpipe", "poison_dart", T, "Painted Poison",
     "Tip Darts with the poison of a Poison Dart Frog (or a Venom Gland). Don't touch the frog with bare hands", has("poison_dart")),
    ("mud_dwellers", "root", "mudskipper", T, "Mud Dwellers",
     "Catch a Mudskipper or a Fiddler Crab out on the mangrove mud, before it skips away or ducks into its hole",
     has("mudskipper", "raw_crab_meat")),
])
TABS["food"][1].extend([
    ("mangrove_fare", "cooked", "cooked_crocodile_meat", T, "Mangrove Fare",
     "Cook Tiger, Python, Orangutan, Monitor, Crocodile or Monkey meat, a Mudskipper or Crab Meat on a Campfire",
     has(*[f"cooked_{m}" for m in ("tiger_meat", "python_meat", "orangutan_meat", "monitor_meat", "crocodile_meat", "monkey_meat",
                                    "mudskipper", "crab_meat")])),
])
# end fauna: jungle
# fauna: deep (wildlife/deep/DeepFauna.java, docs/fauna/deep.md): the rest of the underground, and the bats at the cave mouths
TABS["wilderness"][1].extend([
    ("cave_salamander", "deep_cold", "cave_salamander", T, "Pale Dweller",
     "Catch a Cave Salamander in a dark cave lake: pale, blind and wholly aquatic. Move slowly - it feels the water stir",
     has("cave_salamander")),
    ("olm_slime", "cave_salamander", "olm_slime", T, "Slippery Cure",
     "Butcher a Cave Salamander for its Olm Slime and rub it on a wound: it heals fast (Regeneration II)", has("olm_slime")),
    ("cave_cricket", "deep_cold", "cave_cricket", T, "Chirping in the Dark",
     "Catch a Cave Cricket in the shallow caves. Where the crickets sing, the Vittra come to hunt them", has("cave_cricket")),
    ("dark_sight_broth", "cave_salamander", "dark_sight_broth", T, "Eyes for the Dark",
     "Put a Cave Salamander and Glow Lichen in a Bowl: Dark-Sight Broth, Night Vision for 3 minutes", has("dark_sight_broth")),
    ("blind_cave_fish", "deep_cold", "blind_cave_fish", T, "Fishing in the Dark",
     "Catch a Blind Cave Fish: cast a line into a lake deep in a cave, out of the sky", has("blind_cave_fish")),
    ("bat_swarm", "root", "bat_wing", T, "Out of the Hill",
     "Strike down a Bat Swarm as it pours out of a cave mouth at dusk. Where the bats come out, there is a cave",
     killed({"minecraft:entity_type": "mechanical:bat_swarm"})),
    ("cavern_spider", "deep_cold", "cavern_spider_fang", T, "Caught in the Web",
     "Kill a Cavern Spider in the shallow caves - mind its great webs across the narrow passages - and butcher it for silk and fangs",
     has("silk_gland", "cavern_spider_fang")),
    ("cave_web", "cavern_spider", "cave_web", T, "Spinner's Trap",
     "Cut a Cave Web whole with a knife or shears and set it as a trap: whatever walks in is held fast", has("cave_web")),
])
TABS["food"][1].extend([
    ("deep_fare", "cooked", "cooked_cave_fish", T, "Food from the Deep",
     "Cook a Blind Cave Fish or roast a Spider Leg or a Cave Cricket on a Campfire", has("cooked_cave_fish", "roasted_spider_leg", "roasted_cricket")),
])
# end fauna: deep
# fauna: savanna
TABS["wilderness"][1].extend([
    ("hyena_hide", "butcher", "hyena_hide", T, "Laughing Thieves",
     "Butcher a Spotted Hyena. By day the packs drag off any kill you leave lying and trail wounded animals", has("hyena_hide")),
    ("cheetah", "butcher", "raw_cheetah_pelt", C, "Five Seconds",
     "Bring down a Cheetah: the fastest sprinter of all, but it gives up after five seconds, and it shies from people", has("raw_cheetah_pelt")),
    ("cheetah_cloak", "cheetah", "cheetah_cloak", T, "Spotted Cloak",
     "Fat-tan 2 Raw Cheetah Pelts and sew them with Sinew and Leather into a Cheetah Cloak for the Cloak slot", has("cheetah_cloak")),
    ("signal_horn", "butcher", "signal_horn", T, "Sound the Horn",
     "Hollow a Gazelle Horn with a knife and bind it with Sinew: a Signal Horn heard 256 blocks away", has("signal_horn")),
    ("ostrich", "butcher", "ostrich_feather", T, "Big Bird",
     "Pluck an Ostrich, or pick up the egg an ostrich hen laid. Corner one and it kicks", has("ostrich_feather", "ostrich_egg")),
    ("termites", "root", "termites", T, "Termite Fishing", "Poke a Stick into a Termite Mound on the savanna until it comes out covered in Termites",
     has("termites")),
    ("chitin_paste", "termites", "chitin_paste", T, "Glue from Grubs", "Pound 4 Termites into Chitin Paste: a glue that does what Hide Glue does",
     has("chitin_paste")),
])
TABS["food"][1].extend([
    ("ostrich_egg_meal", "cooked", "cooked_ostrich_egg", T, "Breakfast for Six", "Roast an Ostrich Egg whole on a Campfire and eat it",
     ate("cooked_ostrich_egg")),
])
# end fauna: savanna
# fauna: desert (wildlife/desert)
TABS["bronze_age"][1].extend([
    ("tame_camel", "rope_halter", "camel_hump_fat", G, "Ship of the Desert",
     "Tame a Wild Camel like an onager: feed, halter, feed. It carries Pack Baskets and goes twice as far without water", tamed("tame_camel")),
])
TABS["wilderness"][1].extend([
    ("scorpion_venom", "butcher", "scorpion_venom", T, "Sting in the Tail",
     "Butcher a Desert Scorpion for its venom. It hides by day and stings at night; 8 arrows round the venom make Arrows of Poison",
     has("scorpion_venom")),
    ("tame_fennec", "root", "fennec_pelt", G, "Big Ears",
     "Crouch with raw meat and win over a Fennec Fox at night. Tamed, it yips and marks whatever creeps up in the dark", tamed("tame_fennec")),
    ("viper_fang", "butcher", "viper_fang", T, "Under the Sand",
     "Butcher a Sand Viper. It lies buried in the sand and bites whoever steps near it", has("viper_fang")),
    ("rattlesnake_rattle", "butcher", "rattlesnake_rattle", T, "Fair Warning",
     "Butcher a Rattlesnake for its rattle. It always rattles before it strikes: back off", has("rattlesnake_rattle")),
    ("puma", "butcher", "raw_puma_pelt", C, "Cliff Cat",
     "Kill a Puma. It lies up on the badland ledges by day and leaps down on whatever passes below", has("raw_puma_pelt")),
    ("puma_rug", "puma", "puma_rug", T, "Mountain Lion",
     "Fat-tan 2 Raw Puma Pelts with a knife and a tanning fat, then craft them with a Bone into a Puma Rug", has("puma_rug")),
    ("bighorn_horn", "butcher", "bighorn_horn", T, "Full Curl",
     "Butcher a Bighorn ram for its great horn (careful: hurt, it charges). One horn makes a Horn Bow", has("bighorn_horn")),
    ("condor_feather", "root", "condor_feather", T, "Giant of the Sky",
     "Bring down a Condor, the great carrion bird circling high over the badlands, for its flight feathers", has("condor_feather")),
])
TABS["food"][1].extend([
    ("desert_fare", "cooked", "cooked_camel_meat", T, "Desert Fare",
     "Cook Camel Meat, Bighorn Mutton, Puma Meat, a Fennec or a Scorpion on a Campfire",
     has(*[f"cooked_{m}" for m in ("camel_meat", "bighorn_mutton", "puma_meat", "fennec", "scorpion")])),
])
# end fauna: desert
# fauna: temperate
TABS["wilderness"][1].extend([
    ("fox_den", "root", "fox_den", T, "Follow the Tracks",
     "At night red foxes raid farms for eggs and hens. Follow the paw prints to the Fox Den: your eggs lie there", has("fox_den")),
    ("fox_fur", "drying_rack", "fox_fur", T, "Henhouse Thief",
     "Hunt a red fox and cure its pelt on a Drying Rack", has("fox_fur")),
    ("fox_fur_hat", "fox_fur", "fox_fur_hat", T, "Red Hat", "Sew 5 Fox Fur and Sinew into a warm Fox Fur Hat", has("fox_fur_hat")),
    ("wisent", "butcher", "raw_wisent_hide", C, "Forest Giant",
     "Bring down a Wisent, the giant of the broadleaf woods: peaceful, but any grown one fights back, and it charges if you crowd it",
     has("raw_wisent_hide")),
    ("wisent_rug", "wisent", "wisent_rug", T, "Shaggy Rug",
     "Fat-tan a Raw Wisent Hide with a knife and Tallow or Lard, with a Bone, into a Wisent Rug", has("wisent_rug")),
    ("pond_turtle_shell", "butcher", "pond_turtle_shell", T, "Basking",
     "Catch a Pond Turtle sunning itself on a log in the fen before it slips into the water. Its shell makes bowls",
     has("pond_turtle_shell")),
    ("beetle_shell", "root", "beetle_shell", T, "Antlers of a Beetle",
     "Find a Giant Stag Beetle in the dark forest. Its glossy shell grinds into brown dye and black pigment", has("beetle_shell")),
    ("grub", "root", "grub", T, "Follow the Drumming",
     "Follow a woodpecker's drumming to a rotten Grub Log and dig out the Grubs: bait for snares", has("grub")),
    ("woodpecker_feather", "grub", "woodpecker_feather", T, "Red Cap", "Get a Woodpecker's red feather", has("woodpecker_feather")),
    ("deadwood", "root", "deadwood", T, "Silver Wood",
     "Find a snag in the woods, a dead tree gone silver-grey with its bark only at the foot, and take a block of its Deadwood",
     has("deadwood")),
    ("shelf_fungus", "deadwood", "shelf_fungus", T, "Bracket", "Break a Shelf Fungus off the trunk of a dead tree", has("shelf_fungus")),
    ("wild_honey", "root", "wild_honey", T, "Bumblebee Honey",
     "Take Wild Honey from a Bumblebee Nest in the meadow in spring or summer. Sneak, or they may sting", has("wild_honey")),
    ("leech", "root", "leech", T, "Bloodsucker",
     "Wade in a fen until a leech latches on. When it drops off sated keep it: laid on the skin it draws out poison", has("leech")),
    ("whole_eel", "fish_trap", "whole_eel", T, "Slippery",
     "Leave a Fish Trap in a river or fen overnight: eels come out in the dark", has("whole_eel")),
    ("crayfish", "fish_trap", "crayfish", T, "Crayfish Party",
     "Set a Fish Trap in a river or fen in Reaping, the last month of summer, and it fills with crayfish", has("crayfish")),
])
TABS["food"][1].extend([
    ("temperate_fare", "cooked", "cooked_wisent", T, "Woodland Fare",
     "Cook Wisent, Pond Turtle, Water Vole, Eel or Crayfish on a Campfire",
     has("cooked_wisent", "cooked_pond_turtle_meat", "cooked_water_vole", "cooked_eel", "cooked_crayfish")),
    ("meadow_birds", "cooked_bird", "cooked_lapwing", T, "Larks' Tongues",
     "Cook a Skylark, a Lapwing or a Bittern on a Campfire, or roast one whole", has("cooked_skylark", "cooked_lapwing", "cooked_bittern")),
    ("meadow_nest", "nest_egg", "lapwing_egg", T, "Eggs in the Grass",
     "Take an egg from a Skylark or Lapwing nest hidden in the grass of the plains", has("skylark_egg", "lapwing_egg")),
])
# end fauna: temperate
# tribes that visit and settle (people/TribeVisits.java, Settlements.java; granted from Java)
TABS["wilderness"][1].extend([
    ("tribe_visit", "root", "minecraft:white_banner", T, "Guests at the Fire",
     "Keep your camp fire burning for 3 days and a tribe comes to see who you are. Right-click their leader to talk and trade",
     by_code()),
    ("tribe_land", "tribe_visit", "minecraft:red_banner", T, "Their Land",
     "Walk into the land of another tribe: a village, a camp or another player tribe's Fire Pit. Their name and your standing show on screen",
     by_code()),
    ("village_land", "root", "minecraft:bell", T, "Strangers in the Square",
     "Walk into a village. Every village has a name of its own, shown on screen as you arrive", by_code()),
    ("named_land", "root", "minecraft:filled_map", T, "A Land With a Name",
     "Set foot on an island or in a region and learn its name. Your tribe sees it on the map (M)", by_code()),
    ("hermit_land", "village_land", "minecraft:cauldron", T, "Far From Anyone",
     "Find a Hermit's Hut deep in the woods and learn who lives there", by_code()),
    # walled towns (village/Towns.java, TownGuard, TownMayor, MayorQuests; granted from Java)
    ("town_gate", "village_land", "minecraft:stone_bricks", T, "Within the Walls",
     "Walk through the gate of a walled town. Its folk judge you by what you do there: break nothing, steal nothing", by_code()),
    ("poor_village", "village_land", "minecraft:hay_block", T, "Thatch and Mud",
     "Find one of the poor villages between the walled towns. No wall and no watch: its folk keep their own fields, and remember who tramples them", by_code()),
    ("town_mayor", "town_gate", "minecraft:bell", T, "An Audience",
     "Speak with a town's mayor in the town hall on the square. He will not see you if the town dislikes you", by_code()),
    ("town_exchange", "town_mayor", "gold_coin", T, "Small Change",
     "Change coins with a mayor: ten Copper to a Silver, ten Silver to a Gold, or back again", by_code()),
    ("town_drover", "town_gate", "minecraft:lead", T, "Bought on the Hoof",
     "Buy a farm animal from a town's Drover. Each town sells one kind, and it costs gold", by_code()),
    ("mayor_quest", "town_mayor", "minecraft:bread", T, "In the Mayor's Service",
     "Finish a task for a mayor. Every task raises your standing with the town", by_code()),
    ("town_tabard", "mayor_quest", "town_tabard", G, "Under the Town's Colours",
     "Earn a Town Tabard from a mayor and wear it in your Cloak slot: guards near you fight at your side", by_code()),
    ("mayors_horse", "mayor_quest", "stable_writ", G, "The Mayor's Charger",
     "Fill a mayor's hay loft and use his Writ to bring the best horse in his stable", by_code()),
    ("town_signet", "town_tabard", "town_signet", C, "Freedom of the Town",
     "Become a friend of a town and bring its guild the gold for a Town Signet: better prices in every town, and the guards greet you", by_code()),
    ("town_outlaw", "town_gate", "minecraft:iron_sword", T, "Ordered Out",
     "Make a town hate you so much that its guards order you out", by_code()),
    ("capital_gates", "town_gate", "minecraft:iron_bars", T, "The Gates Are Shut",
     "Speak with the Captain of the Guard at a gate of Kingsreach. The great city is closed to travellers, for now", by_code()),
    ("town_alarm", "town_gate", "minecraft:bell", T, "To Arms!",
     "Be there when a town rings its bell and the reserve guard turns out", by_code()),
    ("town_neighbour", "town_gate", "minecraft:white_bed", T, "Neighbours",
     "Speak with one of the people who live in a walled town land. They keep to their day: at work by day, at home of an evening, asleep at night", by_code()),
    ("town_lord", "town_gate", "minecraft:golden_helmet", T, "Holding Court",
     "Speak with the lord or lady of a walled town, who holds court in the castle's great hall by day. The town's tasks and rewards are theirs to give", by_code()),
    ("town_guild", "town_gate", "minecraft:bow", T, "Guild Hall",
     "Speak with the master of a walled town's guild: magic, the bow or the blade, whichever the town has made its own", by_code()),
    # the town guilds' ranks (village/GuildRanks, GuildYard; docs/town-life-plan.md phase 5): one rank per kind of guild, good in every town
    ("guild_apprentice", "town_guild", "guild_badge_archery", T, "Taken On",
     "Reach level 10 in a town guild's skill (Magic, Archery or Melee) and pass its master's trial: spells at the targets, ten arrows at the butts, or a bout in the yard", by_code()),
    ("guild_journeyman", "guild_apprentice", "guild_badge_magic", G, "Journeyman",
     "Finish a guild's three Apprentice tasks and rise to Journeyman. The guild gives you its Badge: wear it in your Charm slot", by_code()),
    ("guild_adept", "guild_journeyman", "guild_badge_melee", G, "Adept",
     "Finish a guild's three Journeyman tasks and rise to Adept", by_code()),
    ("guild_master", "guild_adept", "guild_cloak_archery", C, "Master of the Guild",
     "Finish a guild's three Adept tasks and become a Master. The guild's Cloak is yours: worn, it adds 2 to the guild's skill", by_code()),
    # phase 6 (GuildTraining, GuildGoods)
    ("guild_training", "town_guild", "minecraft:hay_block", T, "Practice Makes Perfect",
     "Pay a guild's master for an hour in the yard and learn from the targets: blows at the straw men, arrows at the butts or spells on the targets", by_code()),
    ("guild_goods", "guild_apprentice", "guild_longbow", T, "Members Only",
     "Buy something from a guild's own goods, sold only to its members: runes and staves, Bodkin Arrows and the Guild Longbow, sword blades", by_code()),
    # phase 7 (GuildQuests)
    ("guild_quest", "guild_apprentice", "minecraft:writable_book", T, "For the Guild",
     "Finish a task for a town guild's master: something to bring, a monster to hunt, or a contest in the yard. Each rank's three tasks raise you to the next", by_code()),
    ("town_after_dark", "town_gate", "minecraft:lantern", T, "After Dark",
     "Come to a town's shut gate at night in good standing: the gatekeeper winds the portcullis up for you", by_code()),
    ("town_gate_broken", "town_gate", "minecraft:iron_bars", T, "The Gate Has Fallen",
     "Be there when monsters batter down a town's portcullis under a Blood Moon", by_code()),
    ("town_market", "town_neighbour", "copper_coin", T, "Market Day",
     "Trade with a craftsman of a walled town land at their workplace. What they sell comes from the town's own store: wheat to the mill, flour to the baker, bread to everyone", by_code()),
    # the towns' special goods (village/TownGoods, docs/town-life-plan.md phase 1)
    ("town_wares", "town_market", "journey_bread", T, "Made in Town",
     "Buy one of a town's special goods: a smith's town-forged part, a weaver's cloak or rug, Journey Bread, a draught, beads. Every town sells a few, by its trades and its climate", by_code()),
    ("town_forged", "town_wares", "iron_pickaxe_head", G, "Town Steel",
     "Put a tool together at the Tool Station from a town-forged part. It lasts and works a tenth better", by_code()),
    # the towns' services (village/TownServices, docs/town-life-plan.md phase 2)
    ("town_mended", "town_neighbour", "minecraft:anvil", T, "Good as New",
     "Have a town smith mend a worn tool for coins. The price goes by its metal and how worn it is", by_code()),
    ("town_reinforced", "town_mended", "minecraft:iron_ingot", G, "Built to Last",
     "Have a town smith reinforce a tool: a quarter more durability, once for each tool", by_code()),
    ("town_saddlebags", "town_neighbour", "saddlebags", T, "Packed for the Road",
     "Put Saddlebags from a town's saddler on your saddled horse. Sneak and right-click it with an empty hand to open them", by_code()),
    ("town_hired_horse", "town_neighbour", "minecraft:saddle", T, "A Horse for Hire",
     "Hire a horse from a town's stablemaster. Leave it with any stablemaster to get the deposit back; after three days it goes home on its own", by_code()),
    # the fair (village/TownFair, docs/town-life-plan.md phase 4)
    ("town_fair", "town_market", "mechanical:coin_purse", T, "The Fair Comes to Town",
     "Trade with the caravan from far away that sets up on a town's square on fair day, one day in four", by_code()),
    # the inn and the steward (village/TownInn, TownVault, docs/town-life-plan.md phase 3)
    ("town_inn_room", "town_neighbour", "minecraft:white_bed", T, "A Room for the Night",
     "Rent a guest bed from a town's innkeeper for a silver. For three days you wake there after a death", by_code()),
    ("town_vault", "town_neighbour", "minecraft:chest", T, "Safe Keeping",
     "Open your vault at a town's steward. It is the same vault in every town, and each deposit costs a copper", by_code()),
    ("town_map", "town_inn_room", "minecraft:filled_map", T, "The Innkeeper's Map",
     "Buy a map from an innkeeper to another town, a tribe village or an old ruin", by_code()),
    ("town_rumour", "town_inn_room", "minecraft:writable_book", T, "Word on the Street",
     "Hear a rumour from an innkeeper or a resident at rest. The place it tells of goes on your map", by_code()),
    # the notice board (village/TownNotices, docs/town-life-plan.md phase 8)
    ("town_notice", "town_neighbour", "posted_notice", T, "Posted on the Square",
     "Take a notice from the board on a town's square: goods the store is short of, wolves at the fold, a cart to see safe, someone lost", by_code()),
    ("town_notices_10", "town_notice", "minecraft:writable_book", G, "Odd Jobs",
     "Hand in ten notices from the towns' boards to the ones who wrote them", by_code()),
    # phase 9 (TownEscorts)
    ("town_escort", "town_notice", "minecraft:saddle", T, "Safe Arrival",
     "See a town's cart safe along the road to a poor village, wolves or the dead in its way", by_code()),
    ("town_missing", "town_notice", "minecraft:lantern", T, "Found and Brought Home",
     "Find someone lost out on the land around a town and bring them back inside its walls", by_code()),
    # the residents' own requests (village/TownRequests, docs/town-life-plan.md phase 10)
    ("town_request", "town_neighbour", "minecraft:bundle", T, "A Neighbour's Favour",
     "Ask a resident \"Can I help?\" when the store is short of what they work with, and bring it. Their prices are kinder to you after", by_code()),
    ("town_harvest", "town_request", "minecraft:wheat", T, "Many Hands",
     "Help a town's farmer bring in the harvest: cut and sow sixteen ripe crops on the fields", by_code()),
    # the town's defence (village/TownDefence, docs/town-life-plan.md phase 11)
    ("town_defender", "town_alarm", "minecraft:iron_sword", T, "Held the Line",
     "Cut down monsters on a town's land while its bell rings or the Blood Moon is up, and take the watch's pay at dawn", by_code()),
    ("town_watch_badge", "town_defender", "watch_badge", G, "One of the Watch",
     "Stand with a town through three nights of attack and be given the Watch Badge", by_code()),
    # the lord's chain (village/MayorQuests, TownTitles, docs/town-life-plan.md phase 12)
    ("town_baron", "town_lord", "letters_patent", C, "Baron of the Town",
     "Finish a town lord's chain: the barrow's master, a Blood Moon, the tithe and the oath of fealty. Rise its Baron or Baroness", by_code()),
    ("town_house", "town_baron", "minecraft:oak_door", G, "A House of One's Own",
     "Build something in the house a town gave you with its title", by_code()),
    ("tribe_guests", "tribe_visit", "minecraft:campfire", T, "A Night by the Fire",
     "When the leader asks at dusk, let the band stay the night. At dawn they leave you a gift", by_code()),
    ("tribe_neighbours", "tribe_guests", "hide_tent_slope", G, "Neighbours",
     "A tribe you hosted settles nearby and builds a camp of hide tents. Its traders walk over to you", by_code()),
    ("tribe_palisade", "tribe_neighbours", "sharpened_spruce_log", G, "Walls of Their Own",
     "A neighbouring camp gathers enough wood, stone and hides to grow, and raises a palisade", by_code()),
    ("tribe_big_village", "tribe_palisade", "unlit_torch", C, "A Village of Their Own",
     "A neighbouring camp grows into a village: a Fire Pit, houses and a storehouse behind an outer wall with torches", by_code()),
    ("tribe_npc_friends", "tribe_neighbours", "minecraft:campfire", T, "Friends Among Themselves",
     "Be near when two NPC tribes have visited each other so often that they become friends", by_code()),
    ("tribe_camp_trader", "tribe_neighbours", "minecraft:chest", T, "More Hands to Barter",
     "Trade with a trader of a growing camp: a camp has one for every six of its people", by_code()),
    ("tribe_own_caravan", "tribe_npc_friends", "hide_tent_slope", G, "Their Own Caravan",
     "A tribe that thinks well of you sends a caravan from its own stores to your camp", by_code()),
    ("tribe_hire", "tribe_neighbours", "flint_spear", G, "A Hunter at Your Side",
     "When a growing camp thinks very highly of you, hire one of its Hunters from the Elder", by_code()),
    ("tribe_warehouse", "tribe_neighbours", "minecraft:chest", T, "Stores of Their Own",
     "A neighbouring camp puts a chest of stores by its fire. Its people carry in the logs, stones and hides they gather, and build with what is in it", by_code()),
    ("tribe_woodcutter", "tribe_warehouse", "flint_axe", T, "Hewn by Hand",
     "Watch a woodcutter of a neighbouring camp cut up a felled tree block by block, the way you do, and gather up the chips", by_code()),
    ("tribe_clearing", "tribe_warehouse", "minecraft:oak_sapling", T, "Room to Build",
     "Watch a neighbouring camp clear its ground before it builds: a tree felled, a stone or a bush taken off the spot", by_code()),
    ("tribe_fed", "tribe_warehouse", "cooked_venison_scraps", T, "Well Fed",
     "A neighbouring camp grows once it has stored five days of food for everyone: meat, fish, berries and mushrooms", by_code()),
    ("tribe_child", "tribe_fed", "hide_canvas", T, "A New Generation",
     "A child is born in a neighbouring camp: a family with a home of its own, and food to spare", by_code()),
    ("tribe_crafts", "tribe_visit", "flint_axe", C, "Every Craft",
     "Trade with an elder for the goods their tribe is known for, from tribes of all six crafts: woodworkers, stoneworkers, hunters, fishers, gatherers and toolmakers",
     AllOf({k: {"trigger": "minecraft:impossible"} for k in ["woodworkers", "stoneworkers", "hunters", "fishers", "gatherers", "toolmakers"]})),
    ("tribe_friends", "tribe_visit", "hide_canvas", C, "Best of Friends",
     "Reach a standing of 80 with a tribe: trade with them, bring them food, let them stay by your fire", by_code()),
    ("tribe_carcass_gift", "tribe_land", "minecraft:rabbit", T, "Meat for the Pot",
     "Put a carcass down at the camp of a tribe that likes you (Neutral or better): a generous gift. Bigger game pleases them more. "
     "Below Neutral they take it as a threat", by_code()),
    # tribe roads (people/RoadBuilding.java, RoadMarkerItem.java)
    ("tribe_road", "tribe_neighbours", "road_marker", G, "Paths Between Us",
     "At Friendly or better, ask a neighbouring camp's leader or trader for a road and set the Road Marker down where it should end. "
     "Their folk walk out and build it, with steps where the ground climbs", by_code()),
    ("tribe_road_crew", "tribe_road", "flint_axe", T, "Road Crew",
     "Watch a tribe's road crew at work: one goes ahead and clears the way, grass, stones and trees, and the other lays the road behind", by_code()),
    ("tribe_trade_road", "tribe_road", "minecraft:coarse_dirt", C, "The Trade Road",
     "At a standing of 60, have a tribe widen a finished road into a broad, well-trodden trade road. Their camp then stays loaded, so their traders walk it even when nobody is near",
     by_code()),
    ("tribe_sleeping_camp", "tribe_land", "minecraft:hay_block", T, "Sleeping Camp",
     "Come upon tribespeople at night: they lay out Straw Beds round the fire and sleep while their warriors keep watch. "
     "By day they sit round the fire whittling, eating and talking", by_code()),
    # vanilla villagers, on the mod's own trade screen (client/people/VillagerTradeScreen)
    ("village_trade", "root", "copper_coin", T, "Market Day",
     "Trade with a villager. The trade screen shows what they sell and what they buy, how much is left, their level and the "
     "experience to the next one. A changed price shows the usual one struck through", {"trade": {"trigger": "minecraft:villager_trade"}}),
    # the town's seven craftsmen (village/TownProfessions.java, scripts/gen_town_trades.py); criteria granted per profession from Java
    ("town_workshop", "village_trade", "counting_table", T, "Workshops of the Town",
     "Build a town craftsman's work place: Bread Oven, Ale Keg, Herb Table, Apiary Bench, Counting Table, Goldsmith's Bench or Music Stand. "
     "A villager without a job takes it as their trade", has("bread_oven", "ale_keg", "herb_table", "apiary_bench", "counting_table",
                                                            "goldsmiths_bench", "music_stand")),
    ("town_craftsmen", "town_workshop", "music_stand", C, "Every Craft in Town",
     "Trade with all seven town craftsmen: Baker, Innkeeper, Herbalist, Beekeeper, Moneychanger, Goldsmith and Minstrel",
     AllOf({k: {"trigger": "minecraft:impossible"} for k in ("baker", "innkeeper", "herbalist", "beekeeper", "moneychanger", "goldsmith", "minstrel")})),
    # Trader Caravans (people/Caravans.java), in the Wandering Trader's place
    ("caravan", "root", "coin_purse", T, "The Caravan Has Come",
     "Talk to the old leader of a Trader Caravan: a handler with the animals, a laden cart and guards in armour, now and then near "
     "your camp as the Wandering Trader once was. Each caravan deals in one kind of goods, for coin",
     by_code()),
    ("caravan_gem", "caravan", "minecraft:diamond", G, "Treasures for Coin",
     "Sell a gemstone to a jewelry caravan: they love gems and pay in silver and gold", by_code()),
    # granted per kind from Java (people/TribeVisits.java), criteria named after the kinds (scripts/gen_traders.py)
    ("caravan_kinds", "caravan", "minecraft:map", G, "Every Road Leads Here",
     "Meet a caravan of every kind: Timber & Tools, Mining Equipment, Jewelry & Gemstones, Hunting Gear & Furs, Herbs & Remedies, Forager's Goods and the rare Eastern Caravan",
     AllOf({k: {"trigger": "minecraft:impossible"} for k in ("woodsman", "mining", "jewelry", "hunting", "herbs", "foraging", "eastern")})),
    ("caravan_wagon", "caravan", "wagon", G, "The Rich Caravan",
     "Meet a big caravan: a Wagon drawn by a pair, rarer goods at dearer prices and a fuller purse", by_code()),
    ("caravan_sold_out", "caravan", "minecraft:gold_nugget", T, "Bought Out",
     "Buy the last of something from a caravan. Their goods run out and are not restocked, and they only buy while their purse lasts",
     by_code()),
    # the Miner under ground (people/Miners.java)
    ("miner_trade", "deep_cold", "minecraft:torch", T, "Deep Trade",
     "Trade with a Miner, a rare wanderer of the caves below Y 30, hunched under his ore sack. He sells the ores missing nearby",
     by_code()),
    # granted per climate from Java (people/TribeVisits.java, ClimateZone), criteria named after the climates
    ("tribe_climates", "tribe_village", "sharpened_bamboo_block", G, "Peoples of the World",
     "Walk into a Tribe Village in each climate: turf and bone huts in the snow, bark-roofed halls in the woods, "
     "mud brick on the savanna and in the desert, stilt houses in the jungle and swamps",
     AllOf({z: {"trigger": "minecraft:impossible"} for z in ("cold", "temperate", "warm", "jungle")})),
])
# cave biomes (docs/caves.md; gen_world_biomes.py, gen_caves.py): one per biome, the deep ones after The Cold Deep
TABS["wilderness"][1].extend([
    ("cave_limestone_caverns", "root", "limestone", T, "Limestone Caverns",
     "Find Limestone Caverns at middle depth under temperate land: limestone walls, travertine pools and thin stalactites", in_biome("limestone_caverns")),
    ("cave_salt_caves", "cave_limestone_caverns", "rock_salt", T, "Salt Caves",
     "Find the Salt Caves under hot, dry land: white gypsum walls hung with Rock Salt", in_biome("salt_caves")),
    ("cave_ochre_caves", "cave_limestone_caverns", "red_ochre_block", T, "Ochre Caves",
     "Find the Ochre Caves just below warm, dry land: red and yellow ochre in chalk, and paintings older than any tribe", in_biome("ochre_caves")),
    ("cave_soapstone_grottos", "cave_limestone_caverns", "soapstone", T, "Soapstone Grottos",
     "Find the Soapstone Grottos under cold land. Someone hid tools here once: look for their chests", in_biome("soapstone_grottos")),
    ("cave_glowworm_caves", "cave_limestone_caverns", "glowworm", T, "Glowworm Caves",
     "Find the Glowworm Caves under humid woods, lit faint blue by Glowworms on the ceiling", in_biome("glowworm_caves")),
    ("cave_ice_caves", "cave_limestone_caverns", "minecraft:packed_ice", T, "Ice Caves",
     "Find the Ice Caves under the frozen lands: packed and blue ice in slate", in_biome("ice_caves")),
    ("cave_peat_hollows", "cave_limestone_caverns", "peat", T, "Peat Hollows",
     "Find the Peat Hollows just below cool, wet land, where Bog Oak roots hang from the peat", in_biome("peat_hollows")),
    ("cave_bone_caves", "cave_limestone_caverns", "bone_pile", G, "Bone Caves",
     "Find the Bone Caves, the dens of cave bears and hyenas, littered with bones. Bring a spear", in_biome("bone_caves")),
    ("cave_flooded_caves", "cave_limestone_caverns", "minecraft:clay_ball", T, "Flooded Caves",
     "Find the Flooded Caves under the coasts: clay, gravel and water everywhere", in_biome("flooded_caves")),
    ("cave_galena_seams", "deep_cold", "raw_galena", T, "Galena Seams",
     "Find the Galena Seams deep down: shale and black alum shale, rich in galena", in_biome("galena_seams")),
    ("cave_magma_vents", "deep_cold", "scoria", G, "Magma Vents",
     "Find the Magma Vents near the bottom of the world under hot lands: basalt, scoria, magma and lava", in_biome("magma_vents")),
    ("cave_crystal_geodes", "deep_cold", "rough_rose_quartz", C, "Crystal Geodes",
     "Find the rare Crystal Geodes deep in the rock: quartzite caves full of gem crystals", in_biome("crystal_geodes")),
])
# cave environment (phase 9C; Temperature.java heat, Preserving.coldRate, SmokingRackBlock.peatSmoke): granted from Java
TABS["wilderness"][1].extend([
    ("cold_store", "cave_ice_caves", "minecraft:blue_ice", G, "Cold Store",
     "Leave food in a chest or barrel in the Ice Caves (or with ice right beside it) and open it again: in near-freezing air food spoils at a quarter of the speed, in cool air at half",
     by_code()),
    ("magma_vents_cool_off", "cave_magma_vents", "minecraft:water_bucket", G, "Hot Spring",
     "The Magma Vents' air overheats you: you tire, and above 19 on the thermometer you burn. Cool off in water there",
     by_code()),
])
# cave content (docs/caves-upgrade-plan.md phase 3; Caves.java, worldgen.CaveClutter/CaveLandmarks/CaveTraces)
TABS["wilderness"][1].extend([
    ("great_hall", "cave_limestone_caverns", "limestone_speleothem", G, "Hall of the Mountain",
     "Find one of the rare great cave halls deep under ground: open dark all round you, stone pillars holding up the roof, "
     "sometimes a lake with a waterfall from the ceiling. Bring light", in_hall()),
    ("rope_bridge", "cave_limestone_caverns", "rope_bridge", T, "Over the Chasm",
     "Cross an old Rope Bridge over a chasm, or build your own: 2 Cordage over 3 wooden slabs makes 3", stood_on("rope_bridge")),
    ("cave_mushrooms", "cave_limestone_caverns", "cave_oyster", T, "Cave Forager",
     "Pick a cave mushroom: Cave Oyster is good raw, Pale Inkcap only roasted on a campfire, and the faintly glowing Ghost Cap is poison",
     has("cave_oyster", "pale_inkcap", "ghost_cap")),
    ("ammonite_fossil", "cave_limestone_caverns", "ammonite_fossil", G, "Older Than Bones",
     "Break Fossil blocks in limestone or shale cave walls: mostly bones, but now and then a whole Ammonite Fossil",
     has("ammonite_fossil")),
])
TABS["food"][1].extend([
    ("peat_smoke", "smoked", "dried_peat", T, "Peat Smoke",
     "Feed a burning Campfire Peat or Dried Peat and smoke meat or fish over it: the thick peat smoke cures twice as fast as wood",
     by_code()),
])
# NPC villages rebuilt as their tribe goes up an age (people/AgeRebuild.java; granted from Java)
TABS["bronze_age"][1].extend([
    ("tribe_village_bronze", "root", "kiln", T, "Bronze Age Neighbours",
     "Come to a tribe's village or camp rebuilt for the Bronze Age: timber halls on stone footings, thatch, pens and a clay kiln",
     by_code()),
    ("tribe_village_iron", "tribe_village_bronze", "bronze_anvil", G, "Iron Age Neighbours",
     "Come to a tribe's village rebuilt for the Iron Age: taller halls and walls, and a smith at work", by_code()),
])

# bats and the Giant Deer's charge (wildlife/VanillaGame.java, GiantDeer.java; gen_wildtweaks.py)
TABS["wilderness"][1].extend([
    ("night_eye_salve", "butcher", "night_eye_salve", T, "Eyes of the Bat",
     "Grind 2 Bat Wings with Soot and Lard into Night-Eye Salve. Rub it under your eyes to see in the dark",
     {"used": {"trigger": "minecraft:consume_item", "conditions": {"item": {"items": check_item("night_eye_salve")}}}}),
    ("giant_deer_charge", "ancient_oak", "minecraft:goat_horn", G, "Taking the Antlers",
     "Live through a Giant Deer's charge. When it lowers its head and stomps, jump aside",
     {"hurt": {"trigger": "minecraft:entity_hurt_player", "conditions": {"damage": {"source_entity": {"minecraft:entity_type": mid("giant_deer")}}}}}),
])
TABS["food"][1].extend([
    ("guano", "manure", "guano", T, "Bat Droppings",
     "Scrape Guano from under a bat roost in a cave. Right-click farmland with it: poor soil turns rich at once", has("guano")),
    ("soot_fertiliser", "manure", "soot", T, "Black Gold",
     "Scrape Soot off a sooty ceiling and right-click farmland with it: fertility +1, like Compost",
     used_on("soot", "minecraft:farmland")),
])

# thread sources (Spinning.java; gen_thread.py)
TABS["stone_age"][1].extend([
    ("nettle", "plant_fibre", "nettle_stalks", T, "Stinging Nettle",
     "Cut Stinging Nettle in forests and on riverbanks for Nettle Stalks. It stings bare legs: wear leggings or sneak through",
     has("nettle_stalks")),
    ("drop_spindle", "nettle", "drop_spindle", T, "Drop Spindle",
     "Craft a Drop Spindle: a Stick over a whorl of rock, Bone or Clay. It stays in the grid as a tool", has("drop_spindle")),
    ("spun_thread", "drop_spindle", "nettle_thread", G, "Spun Yarn",
     "Strip Nettle Stalks into Nettle Fiber with a knife, then spin it with the Drop Spindle into Nettle Thread", has("nettle_thread")),
    ("sinew_thread", "flint_knife", "sinew_thread", T, "Sinew Thread",
     "Split Sinew from a butchered animal with a knife into Sinew Thread: it sews Leather like any other thread", has("sinew_thread")),
])
# seasons (Seasons.java): granted from Java
TABS["wilderness"][1].extend([
    ("first_frost", "root", "minecraft:snowball", T, "First Frost",
     "Live to see winter. Lakes freeze, snow falls where it rained, and the cold bites: wear fur and keep a fire burning",
     by_code()),
    ("through_winter", "first_frost", "minecraft:campfire", G, "Through the Winter",
     "Be there when winter turns to spring. Stock food before the cold comes: little grows and less is found in winter",
     by_code()),
    ("full_year", "through_winter", "minecraft:clock", C, "A Full Year",
     "Be there when a new year begins (1 Thaw)", by_code()),
    ("whiteout", "first_frost", "minecraft:powder_snow_bucket", G, "Whiteout",
     "Stand out in a snowstorm: a thunderstorm in winter snows hard and drifts snow deep, even under the trees",
     by_code()),
    # animals in winter (WinterAnimals.java)
    ("rude_awakening", "first_frost", "bear_claw", G, "Rude Awakening",
     "Wake a bear from its winter sleep. Bears hibernate in a den all winter, and a woken bear is an angry one",
     by_code()),
    ("cranes_return", "through_winter", "minecraft:feather", T, "The Cranes Return",
     "See the migratory birds back in spring. Cranes, Grey Herons, Geese and Mute Swans fly south in late autumn",
     by_code()),
])
# seasons for crops and berries (Farming.Climate seasons, WildBerryBushBlock.FROZEN): granted from Java
TABS["food"][1].extend([
    ("winter_berries", "root", "lingonberries", G, "Winter Larder",
     "Pick Lingonberries or Juniper Berries in winter. Other berry bushes freeze and give nothing until spring", by_code()),
    # flora phase 1 (Flora.java, gen_flora.py): thicket berries, poisonous raw elderberries, wild flowers of the open lands
    ("thicket_berries", "root", "sloes", T, "Thorny Harvest",
     "Pick Sloes, Sea Buckthorn Berries or Jujubes from a thorny thicket. Each grows in its own climate, and ripens in autumn",
     has("sloes", "sea_buckthorn_berries", "jujubes")),
    ("cooked_elderberries", "roasted", "cooked_elderberries", T, "Cook Them First",
     "Raw Elderberries make you sick. Cook them on a Campfire into Cooked Elderberries", has("cooked_elderberries")),
    ("wildflowers", "root", "pasque_flower", T, "Wildflowers",
     "Pick a wild flower of the open lands: they bloom only in their season, and are plain leaves the rest of the year",
     has("pasque_flower", "harebell", "lady_slipper", "sea_thrift", "mountain_avens", "edelweiss", "sand_verbena", "desert_marigold",
         "great_mullein", "desert_candle", "foxglove", "yellow_adonis", "bog_asphodel", "marsh_marigold", "wood_anemone", "bluebells",
         "purple_saxifrage", "purple_loosestrife", "spiny_thrift", "cats_foot")),
    # flora phases 2-3: more bushes and the fruit trees
    ("hedgerow", "thicket_berries", "rosehips", T, "Hedgerow and Heath",
     "Pick Rosehips, Barberries, Currants, Capers, or Crowberries and Bearberries from the low mats of the heath and the tundra",
     has("rosehips", "crowberries", "bearberries", "barberries", "capers", "red_currants", "black_currants")),
    ("tree_fruit", "root", "crab_apple", T, "Fruit of the Trees",
     "Pick ripe fruit from a fruit tree: Rowan, Bird Cherry, Wild Apple, Plum, Olive or Date Palm. They blossom in spring and "
     "ripen in their season; right-click the ripe leaves. Small wild orchards hold many trees of one kind", has("rowan_berries", "bird_cherries", "crab_apple", "wild_plums", "olives", "dates")),
    ("fruit_orchard", "tree_fruit", "date_palm_sapling", G, "A Taste of Every Tree",
     "Gather fruit from all six fruit trees, from the rowans of the north to the date palms of the desert oases",
     has_all("rowan_berries", "bird_cherries", "crab_apple", "wild_plums", "olives", "dates")),
    # flora3: the rare citrus of the warm lands, and the grafted apple
    ("bitter_orange", "tree_fruit", "bitter_oranges", G, "Oranges in the South",
     "Pick Bitter Oranges. The evergreen citrus grows wild only in the warm Marble Gorge and by savanna water, and a sapling "
     "(the Eastern Caravan sells them) takes only in a warm land", has("bitter_oranges")),
    ("grafted_apple", "tree_fruit", "apple_sapling", G, "Grafted",
     "Graft an Apple Scion onto a Wild Apple sapling, a knife in your other hand: it grows into an Apple tree with real apples",
     has("apple_sapling")),
    ("cooked_rowan_berries", "cooked_elderberries", "cooked_rowan_berries", T, "Bitter Made Sweet",
     "Raw Rowan Berries upset your stomach and Yew Arils are deadly whole. Cook rowan berries on a Campfire", has("cooked_rowan_berries")),
    ("fallow_season", "root", "minecraft:wheat_seeds", T, "Out of Season",
     "Sneak-click a crop with an empty hand in winter: nothing grows in the fields until spring, so harvest and store before",
     by_code()),
])
# flora and food phases 4, 4b, 5 (Herbs.java, Kitchen.java, gen_herbs.py): wild vegetables tamed, herbs, dishes per age
TABS["food"][1].extend([
    ("wild_greens", "root", "wild_onion", T, "Wild Greens",
     "Dig up a wild vegetable: Wild Garlic, Onion, Cabbage, Leek, Parsnip, Celery, Turnip or Lettuce, each in its own climate",
     has("wild_garlic", "wild_onion", "wild_cabbage", "wild_leek", "wild_parsnip", "wild_celery", "wild_turnip", "wild_lettuce")),
    ("rapeseed", "wild_greens", "rapeseed", T, "Yellow Fields",
     "Tame the Wild Turnip: besides the Turnip it sometimes gives Rapeseed, the oil seed, which grows tall and yellow in spring",
     has("rapeseed")),
    ("tamed_vegetable", "wild_greens", "onion", G, "Tamed",
     "Sow a wild vegetable on farmland: now and then a ripe one gives the seed of the tame kind, which grows bigger and better",
     has("garlic", "onion", "cabbage", "leek", "parsnip", "celery", "turnip", "lettuce")),
    ("herb_cutter", "root", "thyme", T, "Cut, Don't Pull",
     "Cut a wild herb with a knife: it grows back. Dig the plant up and set it in a herb garden by the house",
     has("thyme", "marjoram", "yarrow_leaves", "chamomile_flowers", "mint_leaves", "sorrel_leaves", "sage_leaves", "rosemary_sprigs",
         "bog_myrtle_leaves", "meadowsweet_flowers", "hop_cones")),
])
# flora 4 (berries branch: Flora thickets, Vineyard, Maize; gen_flora.py)
TABS["food"][1].extend([
    ("bog_and_bramble", "hedgerow", "gooseberries", T, "Bog and Bramble",
     "Pick White Currants in a damp wood, Gooseberries from a thorny bush (step carefully), or Cranberries from the Peat Bog's "
     "low mats, which keep their berries into winter", has("white_currants", "gooseberries", "cranberries")),
    ("haws_and_juneberries", "hedgerow", "haws", T, "Haws and Juneberries",
     "Pick Haws from a Hawthorn hedge, Saskatoon Berries on the meadows and the steppe, or Aronia Berries in the bogs",
     has("haws", "saskatoon_berries", "aronia_berries")),
    ("northern_berries", "hedgerow", "salmonberries", T, "Early Sweetness",
     "Pick Honeyberries or Salmonberries in the taiga, or Dewberries from their trailing mats by the water",
     has("honeyberries", "salmonberries", "dewberries")),
    ("dry_country_berries", "hedgerow", "prickly_pears", T, "Fruit of Dry Country",
     "Pick Goji Berries, Mahonia Berries, or Prickly Pears (mind the spines)",
     has("goji_berries", "mahonia_berries", "prickly_pears")),
    ("poison_berries", "hedgerow", "nightshade_berries", T, "Look, Don't Taste",
     "Not every berry is food. Pick Deadly Nightshade in the dark woods or white Snowberries among the birches, and do not eat them",
     has("nightshade_berries", "snowberries")),
    ("pick_grapes", "tree_fruit", "grapes", T, "Wild Grapes",
     "Pick ripe Grapes from a wild Grape Vine climbing the trunks and rocks of warm woods in autumn. Cut a vine with a knife "
     "or shears to plant it on your own wall", by_code()),
    ("raisins", "pick_grapes", "raisins", T, "Sun-Dried",
     "Hang eight Grapes on a Drying Rack: in sun and wind they turn into Raisins, which keep a month", has("raisins")),
    ("teosinte", "wild_greens", "teosinte", T, "Wild Maize",
     "Gather Teosinte from the Wild Maize Plant of the warm savanna. Its hard little ears are no food yet: sow them", has("teosinte")),
    ("maize", "teosinte", "corn_cob", G, "Corn on the Cob",
     "Sow Teosinte on farmland: now and then it gives Maize Kernels, which grow two blocks tall in the summer heat and bear Corn Cobs",
     has("corn_cob")),
    ("roasted_corn", "maize", "roasted_corn", T, "Roasted Corn",
     "Roast a Corn Cob over a Campfire or a Fire Pit, or shell it into Maize Kernels for seed and the Quern", has("roasted_corn")),
])
TABS["stone_age"][1].extend([
    ("clay_cooking_pot", "kiln", "clay_cooking_pot", T, "Pot in the Embers",
     "Fire an Unfired Clay Cooking Pot in the Clay Kiln and set it on a Campfire. Water first, then the ingredients of a dish",
     has("clay_cooking_pot")),
    ("pot_dish", "clay_cooking_pot", "nettle_soup", T, "Pottage",
     "Cook a dish in the Clay Cooking Pot: Nettle Soup, Root Pottage, Berry Mash or Herbal Tea",
     has("nettle_soup", "root_pottage", "berry_mash", "herbal_tea")),
    ("herb_roasted_fish", "clay_cooking_pot", "herb_roasted_fish", T, "Fish with Herbs",
     "Stuff a whole fish with herbs and roast it on a Campfire", has("herb_roasted_fish")),
])
TABS["bronze_age"][1].extend([
    ("bronze_griddle", "bronze", "bronze_griddle", T, "Griddle",
     "Stand a Bronze Griddle over a Campfire and bake Flatbread from Dough, Honey Cakes, or Oatcakes (2 Oat Grain, honey)",
     has("flatbread", "honey_cake", "oatcakes")),
    ("kettle_dish", "kettle", "pea_soup", G, "Proper Dishes",
     "Cook a dish in the Bronze Kettle: Pea Soup, Onion and Garlic Stew, Spiced Porridge, Tea, Elderberry Syrup or Sloe Jam",
     has("pea_soup", "onion_garlic_stew", "spiced_porridge", "tea", "elderberry_syrup", "sloe_jam")),
    ("marmalade", "kettle", "bitter_orange_marmalade", T, "Marmalade",
     "Boil three Bitter Oranges with honey in the Bronze Kettle into Bitter Orange Marmalade", has("bitter_orange_marmalade")),
    ("bronze_ladle", "kettle", "bronze_ladle", T, "Every Last Drop",
     "Serve from a pot with a Bronze Ladle: it scrapes the pot clean for one more bowl", has("bronze_ladle")),
])
TABS["wilderness"][1].extend([
    ("spice_road", "caravan", "black_pepper", G, "The Spice Road",
     "Buy spices from the rare Eastern Caravan: Black Pepper, Cinnamon, Ginger, Saffron or Tea, from lands far to the east",
     has("black_pepper", "cinnamon_bark", "ginger_root", "saffron_corm", "tea_leaves")),
])
# the world map (map/MapNetwork.java): granted from Java the first time it is opened
TABS["stone_age"][1].append(
    ("world_map", "root", "minecraft:map", T, "Lay of the Land",
     "Press M to open the World Map. It shows what you and your tribe have explored, and where your tribe mates are", by_code()))
# player tribes (clan/Clans.java): granted from Java
TABS["stone_age"][1].extend([
    ("form_party", "root", "minecraft:bread", T, "Better Together",
     "Press G, start a party and invite a friend: you share quests, recipes and the map from the first day, no Fire Pit needed", by_code()),
    ("found_tribe", "fire_pit", "fire_pit", T, "Hearth of the Tribe",
     "Press G by a Fire Pit and found a tribe: the pit becomes its centre and can't be broken. Members share their advancements",
     by_code()),
    ("grow_tribe", "found_tribe", "fire_pit", G, "Kin",
     "Invite another player into your tribe from the tribe page (G)", by_code()),
    # downed, helped up, revived (clan/Downed.java)
    ("revive_mate", "grow_tribe", "minecraft:red_bed", G, "Not Today",
     "A tribe mate is down: sneak and hold right-click on them, carry them to a safe place and hold R to bring them back", by_code()),
    ("second_chance", "grow_tribe", "minecraft:totem_of_undying", T, "Second Chance",
     "Go down and be brought back by a tribe mate, with two hearts and everything you carried", by_code()),
    # graves and ghost form (graves/Graves.java)
    ("back_for_what_was_mine", "root", "gravestone", T, "Back for What Was Mine",
     "Die and wake as a ghost, follow the lights to your Gravestone and right-click it to take back everything you carried", by_code()),
])
TABS["bronze_age"][1].extend([
    ("flax", "root", "flax_seeds", T, "Flax",
     "Buy Flax Seeds from a village Farmer (trade level 3) and sow them on farmland", has("flax_seeds")),
    ("linen", "flax", "linen_thread", G, "Linen",
     "Ret 4 Flax Stalks in a Clay Water Bucket with a knife into Flax Fiber, then spin it on a Drop Spindle into Linen Thread",
     has("linen_thread")),
])

# field tools (FarmTools.java; gen_farm_tools.py)
TABS["bronze_age"][1].extend([
    ("seed_bag", "bronze", "seed_bag", T, "Broadcast Sowing",
     "Sew a Seed Bag (Leather, Cordage, a copper or bronze ingot ring), fill it with seed and right-click farmland: it sows 3x3",
     has("seed_bag")),
    ("bronze_ard", "bronze", "bronze_ard", T, "Breaking Ground",
     "Assemble a Bronze Ard at the Tool Station (Bronze Hoe Head, Bronze Plate, Tool Rod): it tills 3x3 at a time (sneak: one)",
     has("bronze_ard")),
])

# more bronze tools (BronzeTools.java; gen_bronzetools.py)
TABS["bronze_age"][1].extend([
    ("bronze_bucket", "bronze", "bronze_bucket", T, "Bronze Bucket",
     "Cast a bucket in a Clay Bucket Mold, grind it and fit a Cordage bail at the Tool Station. It never cracks",
     has("bronze_bucket", "bronze_water_bucket", "bronze_milk_bucket")),
    ("bronze_sickle", "bronze", "bronze_sickle", T, "Reaper",
     "Assemble a Bronze Sickle: it cuts a 3x3 swath of ripe crops or grass in one stroke (sneak to cut one)", has("bronze_sickle")),
    ("bronze_shears", "bronze", "bronze_shears", T, "Shearer",
     "Cast Bronze Shears and grind them: shear sheep and keep leaves", has("bronze_shears")),
    ("bronze_hook", "bronze", "bronze_hook_fishing_rod", T, "Bronze Hook",
     "Cast 4 Bronze Fish Hooks in one mold, grind them apart and rig a Bronze Hook Fishing Rod: faster bites, better catches",
     has("bronze_hook_fishing_rod")),
    ("bronze_needle", "bronze", "bronze_needle", T, "Fine Needlework",
     "Cast 4 Bronze Needles in one mold. They sew at the Armor Station 8 times as long as a Bone Needle", has("bronze_needle")),
    ("bronze_tongs", "bronze", "bronze_tongs", G, "Tongs",
     "Assemble Bronze Tongs. Held in either hand, molten crucibles and fresh castings don't burn you", has("bronze_tongs")),
    ("bronze_chisel", "bronze", "bronze_chisel", T, "Stonemason",
     "Assemble a Bronze Chisel and right-click Stone, Stone Bricks or Sandstone with it to carve it one step further",
     has("bronze_chisel")),
])
# the Dawn Stones (worldgen/DawnStones, DawnheartStone; gen_dawn_stones.py): a ring on a high summit, a Dawnstone at sunrise
TABS["bronze_age"][1].extend([
    ("dawn_stones", "bronze_chisel", "sun_carved_megalith", G, "Where the Sun Wakes",
     "Find the Dawn Stones: a ring of weathered standing stones on a high mountain summit, open to the east", visit("dawn_stones")),
    ("dawnstone", "dawn_stones", "dawnstone", C, "First Light",
     "Be at the Dawn Stones at sunrise (05:00-07:00), when the Dawnheart Stone glows gold, and chip a Dawnstone from it with a Bronze Chisel",
     has("dawnstone")),
])

# the Bloomery and wrought iron (Ironworking.java; gen_bloomery.py)
TABS["bronze_age"][1].extend([
    ("fire_brick", "raw_iron", "fire_brick", T, "Fire Brick",
     "Crush Brick on the Stone Anvil into Grog, mix Fire Clay from Clay Balls and Grog, and fire it in the kiln at 1100°",
     has("fire_brick")),
    ("bloomery", "fire_brick", "bloomery_hearth", G, "Bloomery",
     "Build a Bloomery: a Bloomery Hearth with two Bloomery Stacks on it and the top left open", by_code()),
    ("bog_iron", "raw_iron", "raw_bog_iron", T, "Bog Iron",
     "Dig rusty Bog Iron Ore with a shovel from the floors of fen and swamp pools (sometimes river beds)",
     has("raw_bog_iron")),
    ("iron_bloom", "bloomery", "hot_iron_bloom", G, "Iron Bloom",
     "Smelt 4 Raw Iron or 6 Raw Bog Iron with Charcoal in the Bloomery. It needs 1350°: pump the bellows into the hearth",
     has("hot_iron_bloom", "iron_bloom")),
    ("bronze_anvil", "bronze", "bronze_anvil", G, "Bronze Anvil",
     "Fire a Clay Anvil Mold (32 Clay Balls), pour a full crucible of bronze (10 units) into it and grind the casting",
     has("bronze_anvil")),
    ("copper_coin", "bronze_anvil", "copper_coin", T, "Mint",
     "Lay a Copper Ingot on a Bronze Anvil and strike it 4 times with the Bronze Smithing Hammer: 4 Copper Coins, the money villagers take",
     has("copper_coin")),
    ("fire_grate", "bronze_anvil", "bronze_fire_grate", T, "Clean Burn",
     "Strike 3 Bronze Ingots 6 times on a Bronze Anvil and lay the grate in a Fire Pit or Clay Kiln: longer burn, far less smoke, Charcoal in the pit",
     has("bronze_fire_grate")),
    ("smithing_hammer", "bronze", "bronze_smithing_hammer", T, "Smith",
     "Cast a hammer head, grind it and assemble a Bronze Smithing Hammer at the Tool Station", has("bronze_smithing_hammer")),
    ("quarry_hammer", "smithing_hammer", "bronze_quarry_hammer", T, "Quarryman",
     "Assemble a Bronze Quarry Hammer (Bronze Hammer Head, Bronze Plate, Tool Rod): it breaks stone 3x3, ores crumble to stone",
     has("bronze_quarry_hammer")),
    ("wrought_iron", "iron_bloom", "wrought_iron_ingot", C, "Wrought Iron",
     "Hammer a hot Iron Bloom 8 times on a Bronze Anvil before it cools: Wrought Iron Ingots and Slag",
     has("wrought_iron_ingot")),
])

# ---------------------------------------------------------------- Iron Age tab (docs/ages/03-iron-age.md): starts where the
# Bronze Age's Wrought Iron leaves off. Every Iron Age feature adds its rows here.
TABS["iron_age"] = ("minecraft:block/iron_block", [
    ("root", None, "wrought_iron_ingot", T, "Iron Age",
     "Work a hot Iron Bloom into Wrought Iron on a Bronze Anvil: the Iron Age begins", has("wrought_iron_ingot")),
    ("roasted_ore", "root", "roasted_iron_ore", T, "Roasted",
     "Roast Raw Iron or Raw Bog Iron on a Campfire or Fire Pit: roasted ore blooms twice as rich (2 Wrought Iron instead of 1)",
     has("roasted_iron_ore", "roasted_bog_iron")),
    ("forged", "root", "iron_plate", G, "Forged",
     "Heat a Wrought Iron Ingot to 1100° in a Bloomery or Clay Kiln, choose a pattern (hold sneak-use on the anvil with the hammer and pick on the wheel) "
     "and hammer it on a Bronze Anvil before it cools: Iron Plate, Tool Rod or a tool head", by_code()),
    ("iron_hammer", "forged", "iron_smithing_hammer", T, "Iron Hammer",
     "Forge an Iron Hammer Head and assemble an Iron Smithing Hammer (Leather, Tool Rod): it wears half as fast on hot metal",
     has("iron_smithing_hammer")),
    ("iron_tools", "forged", "minecraft:iron_pickaxe", G, "Ironsmith",
     "Assemble an iron tool at the Tool Station: forged head + Leather + Tool Rod. Iron Pickaxes mine gold, redstone and diamond",
     has("minecraft:iron_pickaxe", "minecraft:iron_axe", "minecraft:iron_shovel", "minecraft:iron_hoe", "minecraft:iron_sword",
         "minecraft:iron_spear", "iron_knife")),
    ("iron_armor", "forged", "minecraft:iron_chestplate", G, "Iron Clad",
     "Rivet Iron Plates onto leather at the Armor Station: the full iron armour, chestplate included",
     has("minecraft:iron_helmet", "minecraft:iron_chestplate", "minecraft:iron_leggings", "minecraft:iron_boots")),
    ("charcoal_clamp", "root", "minecraft:charcoal", G, "Charcoal Burner",
     "Stack wood piles, cover them with earth on every side and on top, leave one side open and light it with the Fire Drill. "
     "After 5 minutes every piece of firewood is a Charcoal (a rough log two)", by_code()),
    ("cementation", "forged", "cemented_pot", G, "Cementation",
     "Shape a Cementation Pot from Fire Clay and fire it, pack it with 3 Wrought Iron, 2 Charcoal and Soot, and hold it at 1000° "
     "in a Bloomery for 6 minutes. Break it open: 3 Blister Steel", has("cemented_pot", "blister_steel")),
    ("steel", "cementation", "steel_ingot", C, "Steel",
     "Heat Blister Steel to forging heat and fold it with 6 blows of an Iron Smithing Hammer into a Steel Ingot: the end of the Iron Age",
     has("steel_ingot")),
    ("steel_tools", "steel", "steel_pickaxe", G, "Steelsmith",
     "Forge a steel head from hot Steel Ingots and fit it on a Tool Rod, wedged with an Iron Tool Rod. Steel mines obsidian",
     has("steel_pickaxe", "steel_axe", "steel_shovel", "steel_hoe", "steel_sword", "steel_spear", "steel_knife")),
    ("flint_and_steel", "steel", "mechanical:flint_and_steel", T, "Strike a Light",
     "Flint + Steel Plate: a Flint and Steel lights a fire every time", has("mechanical:flint_and_steel")),
    ("iron_bellows", "forged", "iron_bellows", T, "Iron Lungs",
     "Plate a Bellows with 2 Iron Plates and an Iron Tool Rod: it pumps twice as hard and the heat holds for 60 s after each pump",
     has("iron_bellows")),
    ("smithing_hearth", "forged", "smithing_hearth", G, "Smithing Hearth",
     "Build a Smithing Hearth (7 Fire Brick, an Iron Plate), stock it with Charcoal and light it: iron and steel in its coals heat up "
     "and stay hot as long as it burns", by_code()),
    ("steel_quarry_hammer", "steel", "steel_quarry_hammer", T, "Mountain Breaker",
     "Forge a Steel Hammer Head and assemble a Steel Quarry Hammer (Steel Plate, Iron Tool Rod): every ore a steel pickaxe mines crumbles in its 3x3 face",
     has("steel_quarry_hammer")),
    ("steel_armor", "steel", "steel_chestplate", G, "Steel Clad",
     "Rivet Steel Plates onto leather at the Armor Station: steel armour, between iron and diamond",
     has("steel_helmet", "steel_chestplate", "steel_leggings", "steel_boots")),
    # smithing and fire pit phase (docs/living-world-plan.md F12, F9, F10): all after Steel
    ("big_fire_pit", "steel", "steel_hearth_ring", G, "Hearth of the Tribe",
     "Lay a Steel Hearth Ring on a Fire Pit: it grows to 3x3 toward the free side. Burns longer, smokes a tall column, "
     "and a tribe's big pit keeps 5x5 chunks loaded and lets two bands visit at once", by_code()),
    ("whole_roast", "big_fire_pit", "minecraft:cooked_beef", T, "Whole Roast",
     "Haul a skinned carcass to a burning big Fire Pit and hang it over the fire; take the roast when it is done", by_code()),
    ("tool_loops", "steel", "tool_loops", T, "A Place for Every Tool",
     "Sew Tool Loops (Leather, Steel Plate) at the Leatherworking Bench and drop them on a Leather Satchel: three slots that hold only tools",
     by_code()),
    ("steel_frame_pack", "tool_loops", "steel_frame_pack", G, "Pack Mule",
     "Sew a Steel-Frame Pack: a 5x5 bag with tool loops, worn on the back", has("steel_frame_pack")),
    ("gold_casting", "steel", "gold_ring_blank", T, "Goldsmith",
     "Set a Steel Casting Table beside a Clay Kiln at 1100° and lay Gold Ingots on it: they melt and set as ring blanks or a chain",
     by_code()),
    ("jeweler", "gold_casting", "gold_ring", G, "Jeweler",
     "Lay a blank and a cut gem on a Jeweler's Bench and set the stone with a chisel. Wear it in a ring or neck slot", by_code()),
    ("flawless_jewel", "jeweler", "gold_necklace", C, "Without Flaw",
     "Set a Flawless gem: its bonus is about four times a plain stone's", by_code()),
    ("silver_jeweler", "jeweler", "silver_ring", T, "Sterling Setting",
     "Cast Silver Ingots on the Steel Casting Table (silver melts at a lower heat than gold) and set a gem in silver: "
     "a Silver Ring or Necklace gives half the bonus of gold", has("silver_ring", "silver_necklace")),
])

# ---------------------------------------------------------------- Steel Age tab (docs/ages/04-steel-age.md): starts where
# the Iron Age's Steel leaves off. The steel rows written above as TABS["iron_age"] rows move here at the end of the file
# (STEEL_AGE_MOVED); new Steel Age rows go straight into this tab.
TABS["steel_age"] = ("minecraft:block/blast_furnace_top", [
    ("root", None, "steel_ingot", T, "Steel Age",
     "Fold hot Blister Steel from the Cementation Pot with 6 blows of an Iron Smithing Hammer into a Steel Ingot: the Steel Age begins",
     has("steel_ingot")),
])
# High Furnace rows (HighFurnace.java, gen_high_furnace.py) go here: TABS["steel_age"][1].extend([...])
TABS["steel_age"][1].extend([
    # Meteor Craters (worldgen/MeteorCrater, gen_meteor_crater.py): the Wizard Order's second task wants Starfall Shards
    ("meteor_crater", "steel_tools", "meteorite", G, "Where a Star Fell",
     "Find a Meteor Crater: a scorched bowl with a rim of fused black glass and a glowing Meteorite in the middle. "
     "They are rare, out on open plains, steppe, desert and tundra, far from villages", visit("meteor_crater")),
    ("starfall_shard", "meteor_crater", "starfall_shard", C, "Starfall",
     "Break a Meteorite with a Steel Pickaxe (anything less breaks it for nothing): 1-2 Starfall Shards, more with Fortune. "
     "The Wizard Order's second task wants eight; Wizards do not sell them",
     has("starfall_shard")),
])
TABS["steel_age"][1].extend([
    # Ember Vents (worldgen/EmberVent, gen_ember_vent.py): the only source of the Wizards' Emberheart
    ("ember_vent", "steel_tools", "emberheart_ore", G, "Where the Earth Smoulders",
     "Find an Ember Vent: a smoking crack in hot, dry land (desert, badlands, savanna, the Scorched Barrens), its lip glowing "
     "Ember Crust that sets you alight unless you sneak", visit("ember_vent")),
    ("emberheart", "ember_vent", "emberheart", C, "Heart of the Fire",
     "Break Emberheart Ore in the wall of an Ember Vent with a Steel Pickaxe (anything less breaks it for nothing) for an Emberheart",
     has("emberheart")),
])
# the Steel Crossbow and its bolts (Smithing.java, gen_crossbows.py)
TABS["steel_age"][1].extend([
    ("steel_crossbow", "root", "steel_crossbow", G, "Windlass",
     "Craft a Steel Crossbow Prod (2 Steel Plates either side of an Iron Tool Rod) and build a Steel Crossbow at the Tool Station: "
     "twice the durability and faster bolts, but a slower charge. Only it shoots Steel Bolts", has("steel_crossbow")),
    ("steel_bolt", "steel_crossbow", "steel_bolt", T, "Armour Piercer",
     "Forge Steel Bolt Heads on the anvil (Bolt Heads pattern, 1 hot Steel Ingot gives 4) and fletch Steel Bolts: 5 damage, "
     "through 55% of armour. Steel Crossbow only", has("steel_bolt")),
])
TABS["steel_age"][1].extend([
    ("silica_brick", "root", "silica_brick", T, "Silica Brick",
     "Crush Quartzite on the Stone Anvil, mix 2 Crushed Quartzite with Fire Clay and Quicklime into 4 Unfired Silica Bricks "
     "and fire them in the Clay Kiln at 1250° (bellows): bricks that stand any heat", has("silica_brick")),
    ("steel_hoop", "root", "steel_hoop", T, "Hooped",
     "Choose the Hoops pattern for a hot Steel Ingot on the anvil and hammer it 3 times: 8 Steel Hoops. "
     "4 Silica Bricks and a hoop make a Banded Furnace Casing", has("steel_hoop")),
    ("high_furnace", "silica_brick", "high_furnace_front", G, "High Furnace",
     "Build a High Furnace: Silica Bricks under an empty inside 2 to 3 blocks wide and deep, a ring of Banded Furnace Casing "
     "round it 5 to 8 layers high, and in the bottom ring a High Furnace Front, a Firebox per 24 inside blocks and Tapholes. Right-click the Front", by_code()),
    ("wind_of_the_river", "high_furnace", "great_bellows", C, "Wind of the River",
     "Set a Great Bellows with its nozzle at a Firebox and drive it from a Water Wheel's axle until the Firebox gets the full 16 blast "
     "(machines on one axle share its power)", by_code()),
    ("white_heat", "high_furnace", "minecraft:charcoal", G, "White Heat",
     "Bring a High Furnace to 1450°: enough blast for its size, every Firebox burning Charcoal", by_code()),
    ("layer_cake", "high_furnace", "bronze_ingot", T, "Layer Cake",
     "Throw ore and ingots in at a hot High Furnace's open top until three different melts lie in its pool at once. "
     "Copper and tin mix themselves into bronze, 9 to 1, and ore gives twice what a crucible does", by_code()),
    ("pour", "layer_cake", "pouring_spout", G, "Pour",
     "Set a Pouring Spout on a Taphole, open it and let the furnace fill a mold standing under its lip: a Clay Mold for "
     "copper and bronze, an Iron Ingot Mold (4 ingots of any metal) for the rest. Click a layer in the furnace's screen to choose what pours", by_code()),
    ("trough", "pour", "refractory_trough", T, "Down the Line",
     "Lay Refractory Troughs from under a Pouring Spout to the molds: the metal runs downhill, shares evenly at a fork and "
     "stops at a shut Trough Gate. Hot iron cracks clay channels, and it freezes if the line is longer than its heat carries it",
     has("refractory_trough")),
    ("sow_and_pigs", "trough", "pig_pattern", T, "Sow and Pigs",
     "Lay Casting Sand in front of a taphole, dig a Sand Runner with a shovel and press Pig Molds beside it with a Pig Pattern: "
     "a whole tapping runs into the pig bed", has("pig_pattern")),
    ("molding_flask", "pour", "molding_flask", T, "Sand Casting",
     "Ram a Molding Flask with 4 Casting Sand, press a Wooden Pattern from the Pattern Bench into it and pour: the casting comes out finished",
     has("molding_flask")),
    ("never_cracks", "molding_flask", "iron_ingot_mold", G, "Never Cracks",
     "Cast an Iron Ingot Mold from pig iron in a Molding Flask: 4 ingots of any metal per pour, and it never cracks", has("iron_ingot_mold")),
    ("foundry_basin", "pour", "foundry_basin", T, "Cast in Bulk",
     "Pour a whole block into a Foundry Basin: 1800 mB of metal, or 250 mB of slag", has("bronze_block", "steel_block", "lead_block", "silver_block", "pig_iron_block", "wrought_iron_block", "slag_stone")),
    ("electrum", "pour", "electrum_ingot", T, "Pale Gold",
     "Throw Silver Ingots and Raw Gold into a High Furnace at 1100°: they mix themselves, 1 to 1, into Electrum. "
     "What is left over of one stays pure, so melt them apart to pour pure gold or silver", has("electrum_ingot")),
    ("electrum_jeweler", "electrum", "electrum_ring", G, "White Gold",
     "Cast Electrum on the Steel Casting Table and set a gem in it: an Electrum Ring or Necklace gives three quarters of gold's bonus",
     has("electrum_ring", "electrum_necklace")),
    ("magma_lighting", "high_furnace", "crushed_magma", T, "Born of Fire",
     "Light a High Furnace with a handful of Crushed Magma in a fuelled Firebox: it catches every time", by_code()),
    ("walloon_forge", "white_heat", "finery_hearth", G, "Walloon Forge",
     "Build a Finery Hearth and blow it with a Great Bellows: Pig Iron Ingots and Charcoal at 1300° are fined into Wrought Iron Ingots", by_code()),
    ("glassmaker", "white_heat", "minecraft:glass", T, "Glassmaker",
     "Throw Glass Batch (4 Sand and Wood Ash) into a High Furnace at 1400° and pour the glass into a Foundry Basin", has("minecraft:glass")),
    ("sight_glass", "glassmaker", "sight_glass", T, "Window on the Melt",
     "Set a Sight Glass in a High Furnace's wall above the hearth and watch the layers inside", has("sight_glass")),
    ("bell_founder", "white_heat", "minecraft:bell", C, "Bell Founder",
     "Turn a Strickle Board in Loam, fire the Loam Mold, set it in a Foundry Basin and pour 1600 mB of bronze: a Bell", by_code()),
    ("salamander", "high_furnace", "furnace_salamander", T, "Salamander",
     "Break a High Furnace's Front with melt in it: half of it is left in a heavy Furnace Salamander, which melts back in", by_code()),
    ("coke", "white_heat", "coke", T, "Coke",
     "Bake 16 Coal in a Coke Oven for 10 minutes: 12 Coke, which burns hotter in the Fireboxes (1750°)", by_code()),
    ("hot_blast", "coke", "hot_blast_stove", C, "Hot Blast",
     "Burn Coke and set a Hot Blast Stove by a Great Bellows: bring a High Furnace to 1800°", by_code()),
    ("pig_iron", "white_heat", "pig_iron_ingot", G, "Pig Iron",
     "Throw iron ore into a High Furnace at 1450°: it comes out as molten Pig Iron, twice what a Bloomery gives, with Slag "
     "floating on top. Flux thrown in with it gives more iron and less slag", by_code()),
    ("cast_steel", "pig_iron", "steel_ingot", C, "Cast Steel",
     "Melt 1 Pig Iron with 2 Wrought Iron (or Blister Steel) at 1500°: the furnace mixes Steel by itself. Pour it into an "
     "Iron Ingot Mold and take out the steel ingots", by_code()),
])

# stone families (StoneFamilies.java; gen_stone_families.py): one per Stone Age stone
TABS["stone_age"][1].extend([
    ("slate", "flint_pickaxe", "slate_tiles", T, "Slate Roof",
     "Mine Slate with a Flint Pickaxe, mostly in cold windswept hills and peaks. Polish it, then craft Slate Bricks into Slate Tiles: a roof that doesn't burn",
     has("slate", "slate_tiles")),
    ("gneiss", "flint_pickaxe", "gneiss_bricks", T, "Old Rock",
     "Mine banded Gneiss with a Bronze Pickaxe (flint only scratches it), mostly under mountains: Smooth Gneiss, Gneiss Bricks, mossy and cracked",
     has("gneiss", "gneiss_bricks")),
    ("chalk_block", "ochre", "chalk_block", T, "White Cliffs",
     "Press 4 Chalk into a Chalk Block, or find chalk beds near the surface by beaches and plains. Broken, it crumbles back into 4 Chalk",
     has("chalk_block", "cut_chalk")),
    ("soapstone", "flint_pickaxe", "polished_soapstone", T, "Soapstone",
     "Mine soft grey-green Soapstone with a Flint Pickaxe, mostly under mountains, and craft it into Polished Soapstone and Soapstone Bricks",
     has("soapstone", "polished_soapstone")),
    ("shale", "flint_pickaxe", "shale_bricks", T, "Shale",
     "Mine dark Shale with a Flint Pickaxe, low down under plains, swamps and rivers, and craft it into Polished Shale and Shale Bricks",
     has("shale", "shale_bricks")),
    ("conglomerate", "flint_pickaxe", "conglomerate_bricks", T, "Pudding Stone",
     "Mine pebbly Conglomerate with a Flint Pickaxe in river banks, and craft it into Polished Conglomerate and Conglomerate Bricks",
     has("conglomerate", "conglomerate_bricks")),
])

# stone families, phase 6: soft stones in the Stone Age tab, hard ones (Bronze Pickaxe) in the Bronze Age tab
TABS["stone_age"][1].extend([
    ("pumice", "flint_pickaxe", "pumice", T, "Pumice",
     "Mine light, porous Pumice with a Flint Pickaxe: deep down near lava (y -30 to 20), and higher up under the badlands",
     has("pumice", "pumice_bricks")),
    ("scoria", "flint_pickaxe", "scoria", T, "Scoria",
     "Mine red-black Scoria with a Flint Pickaxe: deep down near lava (y -30 to 20), and higher up under the badlands",
     has("scoria", "polished_scoria")),
    ("jasper_stone", "flint_pickaxe", "jasper_bricks", T, "Red Rock",
     "Mine red-brown Jasper Stone with a Flint Pickaxe, mostly under badlands and deserts (y 50 to 100), and craft Jasper Bricks",
     has("jasper_stone", "jasper_bricks")),
    ("gypsum", "flint_pickaxe", "cut_gypsum", T, "Gypsum",
     "Mine chalky Gypsum with a Flint Pickaxe under deserts and badlands (y 40 to 90), and cut it into Cut Gypsum",
     has("gypsum", "cut_gypsum")),
    ("alum_shale", "flint_pickaxe", "alum_shale_bricks", T, "Black Layers",
     "Mine near-black Alum Shale with a Flint Pickaxe, deep under cold taiga and snowy lands (y -30 to 40)",
     has("alum_shale", "alum_shale_bricks")),
])
TABS["bronze_age"][1].extend([
    ("marble", "bronze_pickaxe", "marble_pillar", T, "Marble",
     "Mine white Marble with a Bronze Pickaxe, deep under mountains and warm plateaus (y -20 to 40). The Bronze Chisel carves it into Chiseled Marble and Marble Pillars",
     has("marble", "marble_pillar", "chiseled_marble")),
    ("quartzite", "bronze_pickaxe", "quartzite_bricks", T, "Quartzite",
     "Mine pale, hard Quartzite with a Bronze Pickaxe under mountains (y 0 to 120)",
     has("quartzite", "quartzite_bricks")),
    ("porphyry", "bronze_pickaxe", "polished_red_porphyry", T, "Porphyry",
     "Mine Red or Green Porphyry with a Bronze Pickaxe: rare small blobs everywhere, red more often under badlands, green under windswept hills",
     has("red_porphyry", "green_porphyry")),
    ("rapakivi_granite", "bronze_pickaxe", "rapakivi_granite_bricks", T, "Rapakivi",
     "Mine spotted Rapakivi Granite with a Bronze Pickaxe, mostly under taiga, birch forests and snowy plains (y 0 to 80)",
     has("rapakivi_granite", "rapakivi_granite_bricks")),
    ("coastal_basalt", "bronze_pickaxe", "polished_coastal_basalt", T, "Basalt Columns",
     "Mine Coastal Basalt with a Bronze Pickaxe: dark columns stand on Stony Shores, and blobs lie under beaches",
     has("coastal_basalt", "polished_coastal_basalt")),
    ("serpentine", "bronze_pickaxe", "serpentine_bricks", T, "Serpentine",
     "Mine rare, mottled green Serpentine with a Bronze Pickaxe, mostly under windswept hills and stony peaks",
     has("serpentine", "serpentine_bricks")),
    ("alabaster", "bronze_pickaxe", "alabaster_pillar", T, "Alabaster",
     "Mine creamy Alabaster with a Bronze Pickaxe: small blobs in the gypsum under deserts and badlands (y 40 to 90)",
     has("alabaster", "alabaster_bricks", "alabaster_pillar")),
])

# stone crafts (StoneCrafts.java; gen_stone_crafts.py, world-materials plan phase 9A): each stone's real use
TABS["stone_age"][1].extend([
    ("pumice_polish", "pumice", "pumice_chunk", T, "Rubbed Smooth",
     "Crush Pumice on the Stone Anvil into a Pumice Chunk and right-click rough stone with it: Soapstone, Andesite, Tuff ... come out "
     "polished, no bronze needed. A chunk polishes 16 blocks", by_code()),
])
TABS["bronze_age"][1].extend([
    ("soapstone_molds", "molds", "soapstone_ingot_mold", T, "Stone That Remembers",
     "Carve a mold from Polished Soapstone at the Mold Bench: no firing, and it never cracks however often you cast",
     has(*[f"soapstone_{s}_mold" for s in ["ingot", "pickaxe_head", "axe_head", "shovel_head", "hoe_head", "knife_blade", "saw_blade", "plate", "spear_head", "sword_blade", "kettle", "arrowheads", "bucket", "sickle_blade", "shears", "fish_hooks", "needles", "tongs", "chisel_blade", "hammer_head", "anvil"]])),
    ("rubble", "stone_anvil", "minecraft:gravel", T, "Rubble",
     "Crush Conglomerate on the Stone Anvil into 2 Gravel and a Flint, or Shale into 2 Clay Balls", by_code()),
    ("basalt_anvil", "coastal_basalt", "basalt_anvil", T, "Heavy Stone",
     "Set a Stone Anvil on 3 Coastal Basalt: the heavy Basalt Anvil crushes in 2 blows instead of 4", has("basalt_anvil")),
    ("quartzite_whetstone", "quartzite", "quartzite_whetstone", T, "Hard Grit",
     "Build a Whetstone with Quartzite instead of Sandstone: it grinds a Rough Cast head in 2 strokes instead of 4",
     has("quartzite_whetstone")),
    ("rapakivi_quern", "rapakivi_granite", "rapakivi_quern", T, "Millstone",
     "Build a Quern from Rapakivi Granite: it grinds a Grain into Flour in 2 clicks instead of 4", has("rapakivi_quern")),
    ("alabaster_lamp", "alabaster", "alabaster_lamp", T, "Glowing Stone",
     "Carve an Alabaster Lamp (5 Alabaster, Plant Fibre), fill it with Tallow or Blubber and light it: the flame shines through the "
     "stone, light 15", placed("alabaster_lamp")),
])
# the Iron Age seed bag (FarmTools.java; gen_farm_tools.py)
# flora and food phase 5: the Iron Age kitchen (Kitchen.java)
TABS["iron_age"][1].extend([
    ("iron_cauldron", "forged", "iron_cauldron", T, "Cauldron",
     "Hang an Iron Cauldron in a Tripod over a Fire Pit and cook Cabbage Soup or Vegetable Pottage for the whole tribe",
     has("cabbage_soup", "vegetable_pottage")),
    ("iron_skillet", "forged", "iron_skillet", T, "Sizzle",
     "Fry Eggs and Onion or Sausages in an Iron Skillet over a Campfire", has("fried_eggs_and_onion", "sausage")),
    ("sauerkraut", "forged", "sauerkraut", T, "Sour and Keeping",
     "Ferment Cabbage and Salt in a Fermenting Barrel into Sauerkraut, which keeps for a month", has("sauerkraut")),
    ("cheese", "forged", "cheese", G, "Cheesemaker",
     "Press Milk and Salt in a Cheese Press into Cheese", has("cheese")),
    ("sea_salt", "forged", "salt_pan", T, "Salt of the Sea",
     "Pour seawater into a Salt Pan by the coast and let the sun dry it to Salt", placed("salt_pan")),
])
# the phase 4-5 leftovers (brewing, pies, the roast) and phase 6: the Steel Age kitchen (Kitchen.java)
TABS["iron_age"][1].extend([
    ("brewer", "sauerkraut", "ale", T, "Brewer",
     "Ferment Crab Apples into Cider, or Barley with Hop Cones or Bog Myrtle into Ale, in a Fermenting Barrel", has("cider", "ale")),
    ("pie", "forged", "apple_pie", T, "Fruit Pie",
     "Fill a pie with the fruit of the Wild Apple (or a grafted Apple), Plum, Rowan or Bird Cherry and bake it in the Clay Kiln",
     has("apple_pie", "plum_pie", "rowan_pie", "bird_cherry_pie")),
    ("roast_with_herbs", "iron_skillet", "roast_with_herbs", T, "Sunday Roast",
     "Roast two pieces of meat with two herbs in an Iron Skillet", has("roast_with_herbs")),
    ("mortar", "steel", "mortar_and_pestle", T, "Ground Fine",
     "Grind the Eastern Caravan's spices (or salt and herbs) into a blend in a Mortar and Pestle",
     has("kitchen_pepper", "sweet_spice", "golden_spice", "pickling_spice", "herb_salt")),
    ("sieve", "steel", "sieve", T, "Sifted",
     "Shake Flour through a Sieve into Fine Flour, or strain Sea Buckthorn Juice", has("fine_flour", "sea_buckthorn_juice")),
    ("steel_pan", "mortar", "saffron_rice", T, "Spice Road",
     "Cook Saffron Rice or Peppered Steak in a Steel Pan with a blend of the far east's spices", has("saffron_rice", "peppered_steak")),
    ("pilaf", "mortar", "spiced_pilaf", T, "Pilaf",
     "Cook a Spiced Pilaf in the Iron Cauldron: rice, Kitchen Pepper, meat and an onion", has("spiced_pilaf")),
    ("gingerbread", "sieve", "gingerbread", T, "Gingerbread",
     "Bake Gingerbread in the Clay Kiln from Fine Flour, honey, Sweet Spice and an egg", has("gingerbread")),
    ("pickles", "mortar", "pickled_vegetables", T, "In Brine",
     "Pickle vegetables with Pickling Spice and Salt in a Fermenting Barrel", has("pickled_vegetables")),
    # flora3: oil, frying, pickled olives, and the ale's warmth
    ("pressed_oil", "cheese", "olive_oil", T, "First Pressing",
     "Press four Olives or four Rapeseed in the Cheese Press into Olive Oil or Rapeseed Oil", has("olive_oil", "rapeseed_oil")),
    ("fried_in_oil", "pressed_oil", "fried_fish", T, "Fried in Oil",
     "Fry Fish or Roots and Onion in an Iron Skillet with oil (or lard)", has("fried_fish", "fried_roots")),
    ("pickled_olives", "sauerkraut", "pickled_olives", T, "Olives in Brine",
     "Pickle Olives with Salt in a Fermenting Barrel: raw they are bitter, in brine they keep a month", has("pickled_olives")),
    ("vintner", "brewer", "wine", T, "Vintner",
     "Ferment four Grapes in a Fermenting Barrel into Wine", has("wine")),
    ("tipsy", "brewer", "cider", T, "One More Round",
     "Drink three cups of Ale, Cider, Wine or Fruit Wine in a row: a warm belly, and the world leans a little", effect("mechanical:tipsy", 2)),
    ("knife_set", "steel", "steel_knife_set", T, "A Cut Above",
     "Roll a Steel Knife and two more blades into a Steel Knife Set: it gets more meat and hide from every carcass", has("steel_knife_set")),
])
TABS["iron_age"][1].extend([
    ("linen_seed_bag", "forged", "linen_seed_bag", T, "Wide Sower",
     "Sew a Linen Seed Bag (Linen Thread, an Iron Plate rim, Leather): it sows 5x5 in one throw", has("linen_seed_bag")),
])
TABS["iron_age"][1].extend([
    ("jasper_striker", "flint_and_steel", "rough_jasper", T, "Red Spark",
     "Jasper strikes sparks off steel like flint: Rough or Polished Jasper + Steel Plate make a Flint and Steel",
     {"crafted": {"trigger": "minecraft:recipe_crafted", "conditions": {"recipes": "mechanical:flint_and_steel_from_jasper"}}}),
])

# surface biomes (world-materials plan phases 4 and 7; gen_world_biomes.py): one exploration step per biome, saying what is there
TABS["wilderness"][1].extend([
    ("chalk_downs", "root", "chalk_block", T, "White Downs",
     "Find the Chalk Downs: open grass on white Chalk near the coast, flint lying in the turf, hares and sheep", in_biome("chalk_downs")),
    ("peat_bog", "chalk_downs", "peat", T, "Into the Bog",
     "Find a Peat Bog in the cool taiga: Peat under the moss, dark pools, Bog Iron in the pool floors, buried Bog Oak, Reed and cranes", in_biome("peat_bog")),
    ("slate_highlands", "chalk_downs", "slate_tiles", T, "Slate Highlands",
     "Find the Slate Highlands: cold windswept hills with Slate on every slope, Gneiss beneath, heather, mouflon and eagles", in_biome("slate_highlands")),
    ("soapstone_valley", "chalk_downs", "soapstone", T, "Soapstone Valley",
     "Find the rare Soapstone Valley in the temperate windswept forests: grey-green Soapstone lies in the open, soft enough for flint", in_biome("soapstone_valley")),
    ("limestone_karst", "chalk_downs", "limestone", T, "Karst",
     "Find a Limestone Karst: bare limestone pavement with thin grass and flowers, dry sinkholes, Travertine in the pools", in_biome("limestone_karst")),
    ("marble_gorge", "chalk_downs", "marble", T, "Marble Gorge",
     "Find a Marble Gorge on the warm plateaus: white Marble cliffs and Limestone. Marble needs a Bronze Pickaxe", in_biome("marble_gorge")),
    ("ochre_badlands", "chalk_downs", "red_ochre_block", T, "Painted Cliffs",
     "Find the Ochre Badlands: cliffs striped with Red and Yellow Ochre, Gypsum and Mudstone. Loose ochre lies on the red sand", in_biome("ochre_badlands")),
    ("basalt_coast", "chalk_downs", "coastal_basalt", T, "Basalt Coast",
     "Find a Basalt Coast: black Coastal Basalt columns standing in the sea, Beach Pebbles between them, seals on the rocks", in_biome("basalt_coast")),
    ("shingle_beach", "chalk_downs", "beach_pebbles", T, "Shingle",
     "Find a Shingle Beach on a cool coast: Beach Pebbles over gravel, loose Fieldstone and great glacial boulders", in_biome("shingle_beach")),
    ("reed_delta", "chalk_downs", "reed", T, "Reed Delta",
     "Find a Reed Delta where swamp meets the coast: dense Reed beds, mud banks, Clay, Loess and Mudstone, ducks and swans", in_biome("reed_delta")),
    ("glacial_moraine", "chalk_downs", "fieldstone", T, "Moraine",
     "Find a Glacial Moraine in the cold taiga: gravel ridges, Conglomerate, Fieldstone and boulders of Gneiss and Granite left by the ice",
     in_biome("glacial_moraine")),
    ("gypsum_flats", "chalk_downs", "gypsum", T, "White Flats",
     "Find the Gypsum Flats in the driest desert: a white crust of Gypsum and Rock Salt, Alabaster below", in_biome("gypsum_flats")),
    ("mammoth_steppe", "chalk_downs", "mammoth_ivory", G, "Mammoth Steppe",
     "Find the Mammoth Steppe in the cold, dry north: dry grass on Loess, mammoths, rhinos, bison, wild horses and saiga, and the lions that hunt them",
     in_biome("mammoth_steppe")),
    # trodden ground (gen_road_ground.py): wind-packed flats and scoured snow; tribe trade roads are laid with it too
    ("packed_ground", "chalk_downs", "packed_sand", T, "Hard Ground",
     "Dig up Packed Sand from a wind-packed flat in the desert or on a beach, Packed Red Sand in the badlands, or Packed Snow "
     "from a scoured patch on a snowy slope. Tribe trade roads are trodden into the same ground",
     has("packed_sand", "packed_red_sand", "packed_snow", "packed_sand_slab", "packed_red_sand_slab", "packed_snow_slab")),
    ("worn_way", "packed_ground", "trodden_earth", T, "The Worn Way",
     "Dig up Trodden Earth or Trodden Mud from one of the old roads between the towns, pressed hard by feet, hooves and wheels",
     has("trodden_earth", "trodden_mud", "trodden_earth_slab", "trodden_mud_slab")),
    # Elkwight phases 1-2 (docs/elkwight-plan.md; gen_world_biomes.py, gen_elkwight.py)
    ("into_the_ashes", "chalk_downs", "charred_log", G, "Into the Ashes",
     "Travel more than 2500 blocks from the world's centre and find the rare Scorched Barrens: a burnt forest of Charred Logs and Wood Ash, ravens overhead",
     in_biome("scorched_barrens")),
    ("after_the_fire", "into_the_ashes", "fireweed", T, "After the Fire",
     "Pick Fireweed, the first flower to come up through the ash of the Scorched Barrens. Plants take root in Burnt Soil again",
     has("fireweed")),
    # terrain (docs/terrain-plan.md phase 1, gen_terrain.py): the high ranges
    ("roof_of_the_world", "chalk_downs", "minecraft:snow_block", G, "Roof of the World",
     "Climb a mountain peak above Y 250. The highest ranges far inland rise to nearly Y 290", above_y(250)),
    # small things in the landscape (docs/terrain-plan.md phase 4, gen_land_decor.py)
    ("under_the_arch", "roof_of_the_world", "minecraft:red_sandstone", T, "Under the Arch",
     "Stand beneath a natural rock arch. Wind and frost wear them out of the rock in the hills, the karst and the badlands; they are rare",
     under_arch()),
    ("old_bones", "chalk_downs", "minecraft:bone_block", T, "Old Bones",
     "Find the bones of a long-dead animal and stand among them: on the plains and the steppe, half buried in the desert sand, or mammoth tusks in the Loess",
     by_bones()),
    ("burnt_hall", "into_the_ashes", "rune_blackstone", C, "The Burnt Hall",
     "Step into an Elkwight ruin in the Scorched Barrens: a Blackstone arena with glowing Rune Blackstone, thick with dark fog while its master lives",
     visit("elkwight_ruin")),
    # Waystones (worldgen/Waystones, gen_waystone.py): linked pairs of rune stones, granted when one sends you to its twin
    ("waystone", "chalk_downs", "waystone", G, "The Old Ways",
     "Find a Waystone, a carved standing stone with glowing runes, rare in every land, and right-click it: you stand at once "
     "beside its twin, 1000 to 10000 blocks away. Right-click that one to go back", by_code()),
    # Signposts (worldgen/Signposts, gen_signpost.py): at towns, tribe villages, oaks, waystones and the world spawn
    ("signpost", "chalk_downs", "signpost", G, "Which Way?",
     "Right-click a Signpost, the weathered post with arrow-ended arms at every town, tribe village, Ancient Oak, Waystone and the "
     "World Spawn. Each arm points the true way to the nearest place of its kind and says how far; the light blue one is home", by_code()),
    ("stone_watcher", "waystone", "wayfinder_eye", G, "The Watch",
     "Speak with a Stone Watcher, the hooded keeper at every Waystone. The Watchers set very hard trials. "
     "Strike one and the whole Watch thinks less of you", by_code()),
    ("watcher_quest", "stone_watcher", "homeward_rune", G, "First Trial",
     "Pass a trial of the Stone Watchers. One line of trials for all Watchers, shared by your tribe", by_code()),
    ("waystone_amulet", "watcher_quest", "waystone_amulet", G, "Every Stone Remembered",
     "Pass the fifth trial for the Waystone Amulet: wear it round your neck and your map (M) shows every waystone and "
     "corrupt stone within a long way, whether you have been there or not", has("waystone_amulet")),
    ("watchers_heart", "watcher_quest", "watchers_heart", C, "One of the Watch",
     "Pass the ninth trial for the Watcher's Heart: right-click it to return to the last Waystone you used, again and again",
     has("watchers_heart")),
    # Large Corrupt Waystones (worldgen/CorruptWaystones, gen_corrupt_waystone.py)
    ("corrupt_waystone", "waystone", "corrupt_waystone", G, "Where the Light Goes Out",
     "Come near a Large Corrupt Waystone: a split black monolith bleeding dark magic, held by a ring of Stone Watchers. "
     "Their Warden wants you to stay back, and means it", by_code()),
    ("rift_warden", "corrupt_waystone", "corrupt_rock", C, "Keeper of the Rift",
     "Pass five trials of the Stone Watchers, then speak with the Warden of the Rift", by_code()),
    ("rift_enter", "rift_warden", "corrupt_rune", C, "No Way Back",
     "Lay your hand on a Corrupt Waystone twice and step through. Inside nothing can be broken or built, and only death lets "
     "you go: what you carried then waits in a Rift Grave by the stone", by_code()),
    ("rift_ichor", "rift_enter", "minecraft:redstone", T, "Black Blood",
     "Feel the Ichor that the Rift's islands stand in. It burns, it drags you down, and it never gives back what sinks",
     by_code()),
    ("rift_bridges", "rift_enter", "mechanical:rift_chain", T, "Over the Black Blood",
     "Pass the Ash Gate and set foot on the Chain Bridges of the Rift", by_code()),
    ("rift_reliquary", "rift_enter", "mechanical:rift_reliquary", T, "What the Eye Keeps",
     "Wake a Rift Reliquary. What lies in it is yours alone, and only once", by_code()),
    ("rift_slayer", "rift_enter", "mechanical:eye_core", C, "The Eye Is Blind",
     "Kill the Sunless One on the Throne of the Eye", by_code()),
    ("rift_victory", "rift_slayer", "mechanical:stable_waystone", C, "A Stone Made Steady",
     "Walk home through the stone that rises where the Sunless One fell, and see the Corrupt Waystone shine", by_code()),
    ("rift_wretch", "rift_enter", "mechanical:wretch_fang", T, "Clipped Wings",
     "Bring down a Rift Wretch. At a standing stone the Warden catches them; in the Rift, and round a fallen stone, "
     "nothing does", by_code()),
    ("rift_lift", "rift_bridges", "mechanical:rift_chain", G, "The Chain Runs Free",
     "Walk to the foot of the Black Keep and knock the pin out of the Chain Winch there: from then on the chain lift carries "
     "your tribe from the arrival to the Keep and back", by_code()),
    ("rift_gatewarden", "rift_bridges", "mechanical:rift_iron", G, "The Gate Is Unkept",
     "Bring down the Gatewarden on the causeway before the Black Keep. It does not rise again", by_code()),
    ("rift_keep", "rift_bridges", "mechanical:old_gilt", G, "Under the Black Keep",
     "Walk the whole of the Rift's one road: the shore, the bridges and the ruined ward, in at the gate under the Eye",
     by_code()),
    ("rift_throne", "rift_keep", "mechanical:eye_core", C, "Before the Throne",
     "Climb through the Black Keep to the Throne of the Eye, with nothing between you and what watches", by_code()),
])
TABS["wilderness"][1].extend([
    ("troll_wood", "chalk_downs", "minecraft:mossy_cobblestone", T, "Troll Wood",
     "Find the Troll Wood: crooked trees in a green gloom, stones that look like trolls, and hoards hidden under the boulders. Chop with care", in_biome("troll_wood")),
    ("geyser_basin", "chalk_downs", "minecraft:white_terracotta", T, "The Geyser Basin",
     "Find the Geyser Basin in the cool, dry plains: white crust, coloured hot pools and geysers that throw you into the air", in_biome("geyser_basin")),
    ("elder_grove", "chalk_downs", "elder_bark", T, "The Elder Grove",
     "Find the Elder Grove and climb its ancient giants: a stair of bark winds up each trunk, and the birds hoard treasure in the highest nests", in_biome("elder_grove")),
    ("sunken_forest", "chalk_downs", "minecraft:lily_pad", T, "The Drowned Wood",
     "Find the Sunken Forest in warm lowland swamps and go by boat: old ruins rest under the clear water", in_biome("sunken_forest")),
    ("giants_field", "chalk_downs", "giant_bone", T, "Where Giants Fell",
     "Find Giants' Field: windswept grass, ribs you can walk under, a skull you can walk into, raised stones and rusted weapons", in_biome("giants_field")),
    ("glowing_marsh", "chalk_downs", "marsh_glowcap", T, "Lights on the Water",
     "Find the Glowing Marsh among the warm swamps: black pools, tall Lantern Mushrooms, and at night lights that drift over the deep water", in_biome("glowing_marsh")),
    ("geyser_ride", "geyser_basin", "geyser_vent", T, "Going Up",
     "Stand on a Geyser Vent when it blows", {"done": {"trigger": "minecraft:impossible"}}),
    ("geyser_bath", "geyser_basin", "sinter", T, "Hot Bath",
     "Bathe in a hot pool: it warms you and slowly heals", {"done": {"trigger": "minecraft:impossible"}}),
    ("marsh_lanterns", "glowing_marsh", "lantern_gills", T, "Marsh Lanterns",
     "Gather Lantern Gills from under a Lantern Mushroom's cap, or a Marsh Glowcap from the marsh floor", has("lantern_gills", "marsh_glowcap")),
])
# The Warded Wood and The Old Ward (people/PlaceTitles.java, worldgen/OldWard.java, docs/warded-wood-plan.md)
TABS["stone_age"][1].extend([
    # The Ward's Curse (people/WardCurse.java): held in, then the lantern, then out
    ("the_ward_holds", "light_at_the_start", "minecraft:soul_lantern", T, "The Ward Holds",
     "Try to leave The Warded Wood without a light: the souls along The Old Ward drag you back inside", by_code()),
    ("wardens_lantern", "the_ward_holds", "snuffed_wardens_lantern", T, "A Light Gone Out",
     "Find a Snuffed Warden's Lantern in a Warden's Coffer, in the ruined watch towers and gatehouses of The Old Ward. "
     "Every coffer holds one for each wanderer, and fills again after seven days", has("snuffed_wardens_lantern")),
    ("wardens_lantern_lit", "wardens_lantern", "wardens_lantern", G, "The Warden's Light",
     "Reach total level 100 in your skills, then bring the Snuffed Warden's Lantern to the Spawn Spirit and let it light it again", by_code()),
    ("beyond_the_old_ward", "wardens_lantern_lit", "minecraft:mossy_stone_bricks", T, "Beyond the Old Ward",
     "Leave The Warded Wood for the first time: with the lit Warden's Lantern in your Charm slot or hand, walk out through "
     "the ruins of The Old Ward, the old kings' fallen wall round the spawn forest",
     by_code()),
    ("the_watch_that_failed", "light_at_the_start", "minecraft:cracked_stone_bricks", T, "The Watch That Failed",
     "Stand inside one of the ruined watch towers along The Old Ward", by_code()),
    ("echo_of_the_watch", "the_watch_that_failed", "minecraft:phantom_membrane", T, "Echo of the Watch",
     "At dusk, by The Old Ward or Highwatch, see a pale warden on his round before he fades", by_code()),
    ("all_roads_lead_to_kingsreach", "beyond_the_old_ward", "minecraft:compass", G, "All Roads Lead to Kingsreach",
     "Reach Kingsreach, the great walled city the roads of Ealdmark lead to", by_code()),
    # The Wardens' Clearing (worldgen/WardensClearing.java, WardensFinds.java, docs/wardens-clearing-plan.md)
    ("the_wardens_clearing", "beyond_the_old_ward", "parched_earth", T, "The Wardens' Clearing",
     "Walk into the dry ring outside The Old Ward, where the old kings cut the forest back and it never grew again", by_code()),
    ("nothing_takes_root", "the_wardens_clearing", "minecraft:dead_bush", T, "Nothing Takes Root",
     "Try to grow a sapling in The Wardens' Clearing, with bone meal or without. Nothing grows there", by_code()),
    ("badge_of_the_last_watch", "the_wardens_clearing", "wardens_badge", G, "Badge of the Last Watch",
     "Brush a Warden's Badge out of the Suspicious Coarse Dirt of the clearing, or find one in the wardens' barrow", has("wardens_badge")),
    ("they_kept_the_watch", "the_wardens_clearing", "minecraft:chiseled_stone_bricks", G, "They Kept the Watch",
     "Enter The Last Wardens' Barrow, the one grave mound in the clearing, and read what is written there", by_code()),
])
# Lindholt, the village in The Warded Wood (worldgen/Lindholt.java, people/Aldric.java, docs/wardens-clearing-plan.md §9)
TABS["stone_age"][1].extend([
    ("lindholt", "light_at_the_start", "minecraft:spruce_log", T, "Lindholt",
     "Find Lindholt, the old village of hunters and gatherers under the lindens of The Warded Wood", by_code()),
    # the ruins and memories of the Warded Wood (docs/warded-wood-ruins-plan.md §1, §3, §5; people/WardMemories.java)
    ("highwatch", "light_at_the_start", "carved_dolomite_bricks", T, "Highwatch",
     "Stand inside Highwatch, the fallen watch tower where you first woke", by_code()),
    ("ashes_of_ashford", "highwatch", "charred_beam", T, "Ashes of Ashford",
     "Find Ashford, the burnt town of The Warded Wood, and walk in through the gap in its broken wall", by_code()),
    # the Wardens' sites (worldgen/WardRuins.java, docs/warded-wood-ruins-plan.md §4)
    ("cold_hearths", "highwatch", "rotted_bed_frame", T, "Cold Hearths",
     "Find the Wardens' Barracks, the fallen guard huts a little inside the towers of The Old Ward, their hearths gone to ash", by_code()),
    ("the_keepers_seat", "cold_hearths", "broken_map_table", T, "The Keeper's Seat",
     "Find the Ward-Keeper's Lodge, where the wardens of the wall had their seat", by_code()),
    ("the_wall_whole", "the_keepers_seat", "minecraft:filled_map", G, "The Wall Whole",
     "Copy the whole ring of The Old Ward from the broken map table in the Ward-Keeper's Lodge", by_code()),
    ("where_the_wardens_lie", "highwatch", "graveyard_helm", T, "Where the Wardens Lie",
     "Find the Wardens' Graveyard, rows of cairns with rusted helms near Ashford or Highwatch", by_code()),
    ("let_the_dead_lie", "where_the_wardens_lie", "wardens_cairn", C, "Let the Dead Lie",
     "Dig into a warden's cairn, and be taken by the Ward's Curse for it", by_code()),
    ("before_the_fall", "ashes_of_ashford", "weathered_letter", T, "Before the Fall",
     "Find a Weathered Letter in an old chest of the Warded Wood. It is written in the old tongue", has("weathered_letter")),
    ("what_the_watch_saw", "before_the_fall", "scroll_of_experience", G, "What the Watch Saw",
     "Find all twelve Weathered Letters, then talk to Eldrin. He reads them to you", by_code()),
    ("aldric_saga", "lindholt", "minecraft:soul_lantern", G, "The Whole Saga",
     "Hear Old Aldric of Lindholt tell the whole saga of The Old Ward, chapter by chapter, to the curse at its end", by_code()),
])
# the lesser ruins' land sites (worldgen/WardLandRuins.java: The Quarry, Beacon Hills, Hollow Steadings)
TABS["stone_age"][1].extend([
    ("where_the_ward_was_cut", "highwatch", "half_cut_stone", T, "Where the Ward Was Cut",
     "Find The Quarry of The Warded Wood, the pit the stone of Highwatch and the wall towers was cut from", by_code()),
    ("hollow_steading", "ashes_of_ashford", "minecraft:mossy_cobblestone_wall", T, "Hollow Steading",
     "Find an old farmstead of The Warded Wood: a footing, a field gone wild inside its tumbled wall, and the fruit tree they planted", by_code()),
    ("the_last_watch", "where_the_ward_was_cut", "beacon_basket", G, "The Last Watch",
     "Stand by every cold signal fire on the Beacon Hills of The Warded Wood, the hills Highwatch once passed its warnings out to the wall by",
     AllOf({f"beacon_{i}": {"trigger": "minecraft:impossible"} for i in range(6)})),
])
# the roadside ruins of The Warded Wood (worldgen/WardRoadside.java, docs/warded-wood-ruins-plan.md §4)
TABS["stone_age"][1].extend([
    ("a_coin_for_the_road", "highwatch", "offering_bowl", T, "A Coin for the Road",
     "Leave a coin in the offering bowl of a Pilgrim Shrine beside the old roads of The Warded Wood. Now and then someone answers",
     by_code()),
    ("forty_leagues", "a_coin_for_the_road", "old_milestone", T, "Forty Leagues",
     "Read the old milestone of a Sunken Waystation by the roads of The Warded Wood", by_code()),
])
# usable furniture (scripts/gen_usable_furniture.py): stools, sleeping benches and cots, storage pieces, telescope, Eldrin's journal
TABS["stone_age"][1].extend([
    ("take_a_seat", "light_at_the_start", "castle_lindholt_stool", T, "Take a Seat", "Right-click a stool to sit down", by_code()),
    ("stowed_away", "cordage", "castle_lindholt_hide_trunk", T, "Stowed Away",
     "Craft a Hide Trunk, a Castle Crate, Grain Sacks or a Basket of Berries",
     has("castle_lindholt_hide_trunk", "castle_crate", "castle_sacks", "castle_lindholt_berry_basket")),
])
TABS["food"][1].extend([
    ("bench_rest", "straw_bed", "castle_lindholt_sleeping_bench", G, "Under the Sod",
     "Rest on a sleeping bench or a cot, furs and all. Sets your spawn like a bed", by_code()),
])
TABS["main_quest"][1].extend([
    ("eldrin_journal", "eldrin", "castle_eldrin_desk", T, "Dusty Pages", "Read Eldrin's journal at his writing desk", by_code()),
    ("stargazer", "eldrin", "castle_telescope", T, "Stargazer",
     "Look through a telescope at night: the moon's phase and any Blood Moon coming", by_code()),
])

# fisher family (people/FisherQuests.java, docs/fisherman-plan.md)
TABS["wilderness"][1].extend([
    ("fisher_family", "waystone", "minecraft:oak_log", T, "Fisher Folk", "Meet the family who live by the lake.", by_code()),
    ("fisher_quest", "fisher_family", "bone_hook_fishing_rod", T, "A Fish for a Few Coins", "Bring the fisherman the fish he asked for.", by_code()),
    ("fisher_friend", "fisher_family", "whole_salmon", T, "Torsten's Friend", "Finish all ten of the fisherman's errands.", by_code()),
])
# nature that changes with time (docs/terrain-plan.md phases 5-7, worldgen/NatureClock and friends)
TABS["wilderness"][1].extend([
    ("windthrow", "log_bridge", "minecraft:oak_log", T, "Windthrow",
     "See a thunderstorm bring down a tall tree. Its trunk is left lying as a fallen log, and within a week or so it has rotted "
     "into moss and podzol with a sapling beside it", by_code()),
    ("from_the_ashes", "after_the_fire", "minecraft:birch_sapling", G, "From the Ashes",
     "Stand in a young forest that grew back where a wildfire burned. Dry summer lightning lights the woods; the ash turns to "
     "soil, Fireweed comes first, then grass, flowers and birch saplings, and after a few seasons young trees stand", by_code()),
    # the road network (docs/terrain-v2-plan.md, worldgen/RoadNetwork)
    ("stone_crossing", "log_bridge", "minecraft:stone_bricks", G, "Stone Crossing",
     "Roads run from town to town without end. Follow one until it meets a river, and walk across the stone bridge",
     stone_crossing()),
    ("high_water", "log_bridge", "minecraft:clay_ball", T, "High Water",
     "Wade into a spring flood. When the snow melts, late in Snowmelt, creeks and rivers rise a block over their flat banks for a "
     "few days, and leave clay, gravel and driftwood behind when they go down", by_code()),
])
# the Elkwight boss (wildlife/elkwight, gen_elkwight_boss.py), under the Scorched Barrens' "Into the Ashes"
TABS["wilderness"][1].extend([
    ("elkwight", "into_the_ashes", "elkwight_antler_crown", C, "The Smoke Clears",
     "Far out in the Scorched Barrens, kill the Elkwight waiting in a burnt ruin. Every attack is shown first: learn the signs",
     killed({"minecraft:entity_type": "mechanical:elkwight"})),
    ("elkwight_axe_trophy", "elkwight", "minecraft:iron_axe", G, "Heavy Burden",
     "Drag the Elkwight's axe home - it takes two - and stand it up as a trophy: right-click the top of a block while you hold it",
     by_code()),
    ("elkwight_all_hands", "elkwight", "elkwight_hide", C, "All Hands",
     "Drag the Elkwight's colossal body with three others. One can't move it, two barely can",
     by_code()),
    ("elkwight_cloak", "elkwight", "elkwight_cloak", T, "Mantle of the Wight",
     "Skin the Elkwight - only a knife past steel cuts that hide - and sew 2 Elkwight Hide, 2 Sinew and Cordage into an Elkwight Cloak",
     has("elkwight_cloak")),
    ("bone_charm", "elkwight", "bone_charm", T, "Bone Charm",
     "Carve a Bone Charm from 3 Elkwight Bones, Cordage and a Gold Nugget. Worn in the Charm slot: two more hearts",
     has("bone_charm")),
    ("mother_phantom", "phantom_leather", "mother_phantom_spawn_egg", C, "Orphan Maker",
     "Kill a Mother Phantom: she hunts by day over mountains and open plains, far from where you first woke, with a brood that does not "
     "burn. Run sideways from her fangs, step aside when she dives, and strike while she lies on the ground",
     killed({"minecraft:entity_type": "mechanical:mother_phantom"})),
    ("fang_spear", "mother_phantom", "fang_spear", G, "Her Own Medicine",
     "Butcher the Mother's Fang from her body and bind it to two Tool Rods with Phantom Leather and Cordage: the Fang Spear", has("fang_spear")),
    ("phantom_eye", "mother_phantom", "phantom_eye", G, "It Still Watches",
     "Butcher the Phantom Eye from a Mother Phantom's body. A magic gem of the wind: set it in a staff at the Castle Arcane Staff Bench",
     has("phantom_eye")),
    ("brood_call", "mother_phantom", "rune_of_brood", C, "Foster Mother",
     "Inscribe a Rune of the Brood, from a Mother Phantom's body, on a staff and cast Brood Call: spirits of her brood hunt for you. "
     "One more comes to a Wind, Shadow or Soul staff", by_code()),
    ("elkwight_antler_crown", "elkwight", "elkwight_antler_crown", T, "Crowned",
     "Hang the Elkwight Antler Crown on a wall", placed("elkwight_antler_crown")),
])
TABS["stone_age"][1].extend([
    ("beach_pebbles", "root", "beach_pebbles", T, "Shingle Floor",
     "Dig Beach Pebbles with a shovel on stony shores, shingle beaches and basalt coasts, or mix 2 Gravel and 2 Loose Stones. Slabs make a pebble floor",
     has("beach_pebbles", "beach_pebble_slab")),
    ("fieldstone", "flint_pickaxe", "dry_stone_wall", T, "Dry Stone Wall",
     "Pick up Fieldstone lying on moraines and shingle (any pickaxe), or put 4 Loose Stones together. Six make 6 Dry Stone Wall: no mortar needed",
     has("fieldstone", "dry_stone_wall")),
])

# bog and earth (EarthBlocks.java; gen_earth.py, gen_stone_families.py): one per material family
TABS["stone_age"][1].extend([
    ("peat", "light_fire", "peat", T, "Peat Cutter",
     "Dig Peat with a shovel at the bottom of ponds and streams in swamps and taigas. It burns twice as long as firewood on a campfire "
     "and three minutes in the Clay Kiln; 4 Peat make 4 Peat Bricks", has("peat", "peat_bricks")),
    ("dried_peat", "peat", "dried_peat", T, "Turf Stack",
     "Cut a Peat block into 4 Cut Peat and dry them on a Drying Rack outdoors by day. Each Dried Peat burns as long as a firewood "
     "and as hot, so a block of peat gives twice the fire once dried", has("dried_peat")),
    ("bog_oak", "peat", "bog_oak_log", T, "Bog Oak",
     "Dig out a black Bog Oak trunk buried in the ground of swamps and taigas (y 55-62): a whole wood set without a tree", has("#bog_oak_logs")),
    ("turf", "root", "turf", T, "Sod Roof",
     "Bind Dirt with Plant Fibre into Turf, and cut it into slabs and stairs for a turf roof", has("turf", "turf_slab", "turf_stairs")),
    ("dirt_slab", "turf", "dirt_slab", T, "Half a Field",
     "Craft 3 Dirt into 6 Dirt Slabs. Grass grows onto them, a shovel flattens them into path slabs, and they get snow like a Grass Block",
     has("dirt_slab", "grass_slab", "dirt_path_slab")),
    ("soft_slopes", "dirt_slab", "grass_stairs", T, "Soft Slopes",
     "Dig up a half step from a natural slope: hills, beaches and snowfields now have slabs on every 1-block step, so you, "
     "animals and carts walk up without jumping. Or craft Dirt, Sand and Coarse Dirt Stairs",
     has("dirt_stairs", "coarse_dirt_slab", "coarse_dirt_stairs", "podzol_slab", "sand_slab", "sand_stairs", "red_sand_slab",
         "red_sand_stairs", "gravel_slab", "moss_slab", "mud_slab", "peat_slab", "loess_slab", "wood_ash_slab", "packed_ice_slab", "packed_ice_stairs")),
    ("stone_rocks", "root", "slate_chunk", T, "Rock Hound",
     "Pick up a loose rock of one of the new stones (Slate, Marble, Porphyry ...) where it comes up. It knaps like any rock, and 4 make its block",
     has("limestone_chunk", "slate_chunk", "gneiss_chunk", "soapstone_chunk", "shale_chunk", "conglomerate_chunk", "dolomite_chunk", "travertine_chunk", "shell_bank_chunk", "marble_chunk", "quartzite_chunk", "red_porphyry_chunk", "green_porphyry_chunk", "rapakivi_granite_chunk", "coastal_basalt_chunk", "scoria_chunk", "serpentine_chunk", "gypsum_chunk", "alabaster_chunk", "alum_shale_chunk")),
    ("reed_thatch", "root", "reed_thatch_roof", T, "Thatcher",
     "Cut Reed by rivers and swamps (it grows like sugar cane), dry it on a Drying Rack and lay the Dried Reed as Reed Thatch "
     "or a sloped Reed Thatch Roof. It burns easily",
     has("reed_thatch", "reed_thatch_roof", "reed_thatch_slab", "reed_thatch_stairs")),
    ("adobe", "root", "adobe_bricks", T, "Adobe",
     "Find Mudstone on river banks in deserts, savannas and badlands and craft it into Adobe Bricks, or mix Clay, Sand and Straw "
     "into Wet Adobe Bricks and dry them on a Drying Rack: 4 Adobe Bricks make 4 blocks",
     has("mudstone", "adobe_bricks", "adobe_brick")),
    ("loess", "root", "loess", T, "Yellow Earth",
     "Dig pale Loess under the grass of plains and savannas. Tilled with a hoe it is the richest farmland; 4 make Loess Bricks",
     has("loess", "loess_bricks")),
    ("rammed_earth", "root", "rammed_earth", T, "Rammed Earth",
     "Ram Dirt or Loess, Gravel and a Clay Ball into 2 Rammed Earth: cheap, thick walls", has("rammed_earth")),
    ("wattle_and_daub", "rammed_earth", "framed_wattle_and_daub", T, "Wattle and Daub",
     "Weave sticks into Wattle, then daub it with 2 Clay Balls, Straw or Plant Fibre and Manure. Two sticks frame it as timber",
     has("wattle_and_daub", "framed_wattle_and_daub")),
    ("ochre_block", "ochre", "red_ochre_block", T, "Red Earth, Yellow Earth",
     "Press 4 Red or Yellow Ochre into a block, or dig ochre beds in clay banks, rivers, savannas and badlands. Broken, it gives the 4 back",
     has("red_ochre_block", "yellow_ochre_block")),
])
TABS["bronze_age"][1].extend([
    ("kaolin_tiles", "bellows", "kaolin_tiles", T, "White Tiles",
     "Dig rare white Kaolin with a shovel in forests, plains and jungles (it crumbles into 4 Kaolin Clay) and fire the block in the Clay Kiln "
     "at 1000°: Charcoal and a bellows. Kaolin Tiles", has("kaolin_tiles")),
])

# the deep world (caves phases 5-6; gen_deep.py, worldgen.Deep): Deep Rock needs an Iron Pickaxe, the Underworld is under it
TABS["iron_age"][1].extend([
    ("deep_rock", "iron_tools", "deep_rock", G, "Into the Deep Rock",
     "Dig below y -60 and mine the black Deep Rock with an Iron Pickaxe: anything less won't scratch it", has("cobbled_deep_rock", "deep_rock")),
    ("deep_rock_bricks", "deep_rock", "deep_rock_bricks", T, "Black Mason",
     "Craft 4 Cobbled Deep Rock into Polished Deep Rock and that into Deep Rock Bricks, Tiles or Chiseled Deep Rock",
     has("deep_rock_bricks", "deep_rock_tiles", "chiseled_deep_rock")),
    ("underworld", "deep_rock", "minecraft:netherrack", C, "The Underworld",
     "Break through the bottom of the Deep Rock, below y -80: the Nether lies under the world now. Torches burn and the air is good again",
     below_y(-82)),
    ("underworld_fortress", "underworld", "minecraft:nether_bricks", G, "Fortress Below",
     "Find a Nether Fortress in the halls of the Underworld, above its lava sea", visit("minecraft:fortress")),
    ("underworld_bastion", "underworld", "minecraft:gilded_blackstone", G, "Bastion of the Deep",
     "Find a Bastion Remnant standing at the shore of the Underworld's lava sea", visit("minecraft:bastion_remnant")),
    # the deep folk (caves phase 4b; deepfolk.DeepFolk, gen_deep_folk.py)
    ("dwarf_trade", "deep_rock", "dwarf_spawn_egg", G, "Under the Mountain",
     "Find a lantern-lit dwarf hall in the Deep Rock and trade with a Dwarf: he buys raw ore for coin and sells lamps and iron tool heads",
     by_code()),
    ("muspel", "underworld", "muspel_ember", T, "Sons of Muspel",
     "Kill a Muspel in the Underworld's halls and take its Muspel Ember: a hot fuel, and it lights torches and lamps without going out",
     killed({"minecraft:entity_type": "mechanical:muspel"})),
    ("surt", "muspel", "surt_sword_shard", C, "Twilight of the Fire Giant",
     "Find Surt on his throne in a burnt hall by the lava sea and defeat him. The Shard of his sword keeps fire off whoever holds it",
     by_code()),
])

# the Iron Age's new ores (IronOres.java; gen_iron_ores.py)
TABS["iron_age"][1].extend([
    ("galena", "root", "raw_galena", T, "Galena",
     "Mine Galena Ore with a Bronze Pickaxe: heavy grey lead ore, with a little silver in it", has("raw_galena")),
    ("lead", "galena", "lead_ingot", T, "Lead",
     "Smelt Raw Galena in a High Furnace and cast a Lead Ingot", has("lead_ingot")),
    ("cupellation", "lead", "silver_nugget", G, "Cupellation",
     "Press a Lead Ingot into Bone Meal for a Leaded Cupel and melt it in a High Furnace at 1000°: the lead soaks away and a Silver Nugget is left",
     has("silver_nugget")),
    ("silver_coin", "cupellation", "silver_coin", T, "Sterling",
     "Strike a Silver Ingot (9 Silver Nuggets) 4 times on a Bronze Anvil: 4 Silver Coins, each worth 10 Copper", has("silver_coin")),
    ("gold", "root", "minecraft:gold_ingot", T, "Gold",
     "Melt Raw Gold, or Gold Nuggets panned from gravel and sand, in a High Furnace at 1100° and cast a Gold Ingot",
     has("minecraft:gold_ingot")),
    ("gold_coin", "gold", "gold_coin", G, "Treasury",
     "Strike a Gold Ingot 4 times on a Bronze Anvil: 4 Gold Coins, each worth 10 Silver", has("gold_coin")),
    ("flux", "root", "flux", T, "Flux",
     "Crush Limestone on the Stone Anvil into 2 Flux. Right-click the Bloomery Hearth with it: the next bloom gives one more Wrought Iron", has("flux")),
    ("limestone_bricks", "flux", "limestone_bricks", T, "Limestone Mason",
     "Carve Limestone with the Bronze Chisel, or craft 4 Polished Limestone into Limestone Bricks: slabs, stairs and walls like any stone",
     has("polished_limestone", "limestone_bricks")),
    ("salt", "root", "salt", T, "Salt of the Earth",
     "Mine Rock Salt with a Bronze Pickaxe, deep under deserts, badlands and savannas", has("salt")),
    ("salted", "salt", "salted_meat", T, "Salt Cured",
     "Salt meat or fish: it never spoils. A Scraped Hide and Salt make Leather without the drying rack",
     has("salted_meat", "salted_fish")),
])

# lime and mortar (world-materials-plan phase 2; IronOres.java, gen_lime.py, the lime stones in gen_stone_families.py)
TABS["iron_age"][1].extend([
    ("dolomite", "limestone_bricks", "dolomite_bricks", T, "Dolomite",
     "Mine Dolomite, found with Limestone and most in its cliffs, and craft it into Polished Dolomite and Dolomite Bricks. It crushes into Flux too",
     has("dolomite", "dolomite_bricks")),
    ("travertine", "limestone_bricks", "cut_travertine", T, "Travertine",
     "Mine honey-coloured Travertine under rivers, swamps and plains, and cut it into Cut Travertine",
     has("travertine", "cut_travertine")),
    ("shell_bank", "limestone_bricks", "cut_shell_bank", T, "Shell Bank",
     "Mine Shell Bank, stone of old seashells, under beaches and shores, and cut it into Cut Shell Bank",
     has("shell_bank", "cut_shell_bank")),
    ("quicklime", "limestone_bricks", "quicklime", T, "Quicklime",
     "Burn Limestone, Dolomite, a Chalk Block, Travertine or Shell Bank in the Clay Kiln at 900° (bellows): Quicklime",
     has("quicklime")),
    ("lime_mortar", "quicklime", "lime_mortar", G, "Lime Mortar",
     "Slake Quicklime with a bucket of water, mix it with Sand and Gravel: 4 Lime Mortar. 4 bricks' worth of stone and a Mortar lay 8 bricks",
     has("lime_mortar")),
    ("lime_plaster", "quicklime", "lime_plaster", T, "Lime Plaster",
     "Mix Slaked Lime, 2 Sand and Straw into 4 Lime Plaster. 8 around a pigment dye it white, black, red or yellow",
     has("lime_plaster")),
])

# fauna: night (the Gloson and the Mushroom Man, in the creeper's place)
TABS["wilderness"][1].extend([
    ("gloson", "butcher", "razor_ridge", C, "Razorback",
     "Kill a Gloson - the grey sow that circles you in the dark with glowing eyes and charges - and cut the Razor Ridge off its back",
     has("razor_ridge")),
    ("razor_knife", "gloson", "razor_knife", T, "Razor's Edge", "Lash a Razor Ridge to a Stick with Sinew: a Razor Knife",
     has("razor_knife")),
    ("bristle_brush", "gloson", "gloson_bristles", T, "Bristle Brush", "Bind Gloson Bristles to a Stick: a Paintbrush",
     {"crafted": {"trigger": "minecraft:recipe_crafted", "conditions": {"recipes": "mechanical:paintbrush_from_gloson_bristles"}}}),
    ("spore_sac", "butcher", "spore_sac", T, "Before It Bursts",
     "Kill a Mushroom Man before it swells and bursts into spores, and take its Spore Sac", has("spore_sac")),
    ("spore_bomb", "spore_sac", "spore_bomb", T, "Spore Bomb", "Wrap a Spore Sac in a Puffball: a Spore Bomb to throw", has("spore_bomb")),
    ("fungal_tinder", "spore_sac", "mushroom_flesh", T, "Fungal Tinder",
     "Lay Mushroom Flesh as tinder in an unlit fire: it catches like dry bark", has("mushroom_flesh")),
])
TABS["food"][1].extend([
    ("cooked_gloson", "cooked", "cooked_gloson", T, "Ghost Pork", "Cook Raw Gloson on a Campfire", has("cooked_gloson")),
])

# stone chemistry, writing and plaster (world-materials-plan phase 9B; Chemistry.java, gen_chemistry.py)
def crafted(*recipes):
    return {"crafted": {"trigger": "minecraft:recipe_crafted", "conditions": {"recipes": [f"mechanical:{r}" for r in recipes]}}}


TABS["iron_age"][1].extend([
    ("alum", "root", "alum", T, "Alum",
     "Roast Alum Shale in the Clay Kiln at 800° and leach it with a bucket of water: 2 Alum", has("alum")),
    ("mordant", "alum", "minecraft:red_dye", T, "Mordant",
     "Mix 2 pigment with an Alum: 4 dye, twice what the pigment gives alone",
     crafted(*(f"{c}_dye_from_{c}_pigment_with_alum" for c in ("black", "red", "yellow", "white")))),
    ("tawed", "alum", "minecraft:leather", T, "Tawed",
     "Taw 2 Scraped Hides with one Alum: 2 Leather", crafted("leather_from_alum")),
])
TABS["bronze_age"][1].extend([
    ("plaster_of_paris", "stone_anvil", "plaster_of_paris", T, "Plaster of Paris",
     "Crush Gypsum on the Stone Anvil and burn the powder in the Clay Kiln at 300°. With 2 Sand and Straw it makes 4 Lime Plaster, no bellows needed",
     has("plaster_of_paris")),
    ("slate_tablet", "bronze_tools", "slate_tablet", T, "Slate and Chalk",
     "Frame Polished Slate with 2 Sticks into a Slate Tablet. Write on it with Chalk in your other hand; sneak-use wipes it clean",
     has("slate_tablet")),
])

# weathering, mosaics and roof tiles (world-materials-plan phase 10; Masonry.java, gen_masonry.py)
TABS["bronze_age"][1].extend([
    ("weathered", "rubble", "mossy_limestone_bricks", T, "Weathered",
     "Bricks left out in the weather age: wet with rain or water they grow Mossy, through frosty winters they turn Cracked. "
     "Scrub the moss off with a Pumice Chunk", by_code()),
    ("mosaic", "marble", "warm_mosaic_tiles", T, "Mosaic",
     "Set four different polished stones together: 4 Mosaic Tiles. Warm (Jasper, Quartzite, Travertine, Yellow Ochre), cool "
     "(Slate, Serpentine, Marble, Soapstone) or checkered (Marble, Alabaster, Alum Shale, Coastal Basalt)",
     has("warm_mosaic_tiles", "cool_mosaic_tiles", "checkered_mosaic_tiles")),
    ("tiled_roof", "kaolin_tiles", "tiled_roof", T, "Tiled Roof",
     "Shape 2 Clay Balls into an Unfired Roof Tile and fire it in the Clay Kiln at 800°. 3 Fired Roof Tiles lay 4 Tiled Roof, "
     "a roof that never burns; pigment colours it", has(*[f"{c}tiled_roof" for c in ("", "red_", "black_", "yellow_", "white_")])),
])
TABS["iron_age"][1].extend([
    ("repointed", "lime_mortar", "cracked_limestone_bricks", T, "Repointed",
     "Right-click cracked bricks with Lime Mortar: the cracks are filled and the bricks are whole again", by_code()),
])

# the Wagon (WagonEntity.java, gen_wagon.py; docs/wagon-plan.md)
TABS["iron_age"][1].extend([
    ("iron_rimmed_wheel", "forged", "iron_rimmed_wheel", T, "Iron Shod",
     "Craft a Wooden Wheel with 2 Iron Plates: an Iron-Rimmed Wheel", has("iron_rimmed_wheel")),
    ("wagon", "iron_rimmed_wheel", "wagon", G, "Wagoner",
     "Build a Wagon: 4 Iron-Rimmed Wheels, 3 Planks, an Iron Plate and an Iron Tool Rod for the pole", has("wagon")),
    ("wagon_team", "wagon", "minecraft:lead", T, "A Pair in the Yoke",
     "Ride or lead tamed horses to the Wagon and press the grab key (H) looking at it: two go in the yoke. One alone barely moves it; sneak + right-click a horse to unhitch it",
     by_code()),
    ("full_wagon", "wagon_team", "raw_haunch", G, "Heavy Haul",
     "Load 12 room of carcasses on a Wagon with all six cells empty: four large bodies, six medium or twelve light", by_code()),
    ("wagon_chests", "wagon", "minecraft:chest", T, "Freight",
     "Fill all six cells of a Wagon's bed with Chests: 162 slots on wheels, in one screen. Hay Bales feed the team, wooden slabs make seats",
     by_code()),
    ("log_wagon", "wagon_team", "minecraft:oak_log", G, "Timber Wagon",
     "Carry a felled log of up to 4 blocks to a Wagon and right-click the Wagon: it rides on the empty bed. Sneak + right-click to roll it off",
     by_code()),
    ("wagon_trailer", "wagon_team", "cart", T, "Road Train",
     "Stand a Wheeled Cart close behind a Wagon and press the grab key (H) looking at it: it rolls along as a trailer. Its load weighs on the team",
     by_code()),
])

# water power and the Sawmill (WaterPower.java, Sawmill.java, gen_waterpower.py)
TABS["iron_age"][1].extend([
    ("water_wheel", "forged", "water_wheel", T, "Water at Work",
     "Build a Water Wheel where water runs under it or falls down one side of it, and watch it turn. Right-click the hub for its power",
     by_code()),
    ("full_power", "water_wheel", "gearbox", C, "Mill Race",
     "Get a Water Wheel to its full 16 power: water falling down a whole side of the wheel, or running under it and falling on it at once",
     by_code()),
    ("twin_wheels", "water_wheel", "water_wheel", T, "Two Wheels, One Axle",
     "Set two Water Wheels on one axle, both with water to turn them: their power adds up (to at most 16)", by_code()),
    ("power_climbs", "water_wheel", "wooden_shaft", T, "Up the Shaft",
     "Stand Wooden Shafts up from a Gearbox and send a Water Wheel's turn up them, to a mill or loft above", by_code()),
    ("sawmill", "water_wheel", "saw_bench", G, "Up and Down",
     "Build a Sawmill: a Saw Bench with a Steel Saw Blade between 3 Log Flumes on each side, water running toward the saw, "
     "8 power from a Water Wheel's shaft. Lay a log in the flume and let the saw take it", by_code()),
])

# the Mouldboard Plough (PloughEntity.java, gen_plough.py)
TABS["iron_age"][1].extend([
    ("mouldboard_plough", "forged", "mouldboard_plough", T, "Iron in the Soil",
     "Build a Mouldboard Plough: 2 Sticks for the handles, 3 Logs for the beam, an Iron Tool Rod and 2 Iron Plates", has("mouldboard_plough")),
    ("first_furrow", "mouldboard_plough", "minecraft:wheat", G, "Furrow by Horse",
     "Hitch a tamed horse to the Mouldboard Plough with the grab key (H), press it again to lower the share and drive on: a 5-wide strip of rich farmland",
     by_code()),
])

# weaving and the Cloth Bed (Weaving.java, gen_weaving.py)
TABS["iron_age"][1].extend([
    ("warp_weighted_loom", "forged", "warp_weighted_loom", T, "Warp and Weft",
     "Build a Warp-weighted Loom: 4 Logs for the frame, an Iron Tool Rod for the heddle and 3 Clay Balls for the weights",
     has("warp_weighted_loom")),
    ("woven_cloth", "warp_weighted_loom", "wool_cloth", T, "Off the Loom",
     "Right-click the loom with 3 Wool, Linen or Silk Thread: a Cloth", has("#cloth")),
    ("cloth_bed", "woven_cloth", "cloth_bed", G, "A Proper Bed",
     "Make a Cloth Bed: 3 Cloth over 3 Straw and 3 Planks. It rests like a furred bed and, unlike straw, lasts", has("cloth_bed")),
    ("silk_cloth", "woven_cloth", "silk_cloth", C, "Silk from Afar",
     "Buy Silk Thread from a Trader Caravan and weave it into Silk Cloth", has("silk_cloth")),
])

# forged saws, the crossbow and Iron Bolts (Smithing.java, gen_iron_age.py)
TABS["iron_age"][1].extend([
    ("iron_saw", "forged", "iron_saw", T, "Sharper Teeth",
     "Forge a Saw Blade on the anvil (1 hot ingot) and assemble an Iron Saw (Leather, Stick): 900 uses and it saws a log faster. "
     "In steel, the Steel Saw: 1600 uses, faster still", has("iron_saw", "steel_saw")),
    ("crossbow", "forged", "minecraft:crossbow", G, "Crossbowman",
     "Craft an Iron Crossbow Prod (2 Iron Plates either side of an Iron Tool Rod trigger) and build a Crossbow at the Tool Station: "
     "the prod, a string (Sinew) and a stock (Tool Rod). Other strings and stocks change its charge, bolt speed and durability",
     has("minecraft:crossbow")),
    ("iron_bolt", "crossbow", "iron_bolt", T, "Bodkin",
     "Forge Bolt Heads on the anvil (1 hot ingot gives 4) and fletch Iron Bolts: 4 damage, they punch through 40% of armour. Crossbow only",
     has("iron_bolt")),
    ("bronze_bolt", "crossbow", "bronze_bolt", T, "Cheap Shot",
     "Cast Bronze Bolt Heads in a Clay Bolt Heads Mold (2 units), grind them apart on the Whetstone and fletch Bronze Bolts: "
     "3 damage, through 25% of armour. Any crossbow loads them", has("bronze_bolt")),
])

# forged versions of the bronze tools (Smithing.java, gen_iron_age.py)
TABS["iron_age"][1].extend([
    ("iron_sickle", "forged", "iron_sickle", T, "Iron Harvest",
     "Forge a Sickle Blade on the anvil (1 hot ingot) and assemble an Iron Sickle (Leather, Stick): 900 uses, it reaps 3x3 "
     "and ripe grain gives an extra Sheaf 90% of the time", has("iron_sickle")),
    ("steel_sickle", "steel", "steel_sickle", G, "Reaper",
     "Forge a Steel Sickle Blade and assemble a Steel Sickle (Leather, Stick): 1600 uses, it reaps a 5x5 swath "
     "and every ripe grain crop gives an extra Sheaf", has("steel_sickle")),
    ("iron_tongs", "forged", "iron_tongs", T, "Firm Grip",
     "Forge Tong Arms and rivet them with an Iron Tool Rod and a leather grip: Iron Tongs, 700 uses, hold hot metal as the bronze ones do",
     has("iron_tongs")),
    ("iron_small_tools", "forged", "iron_chisel", T, "Fine Ironwork",
     "Forge the small tools: a Chisel Blade for an Iron Chisel (or Steel Chisel), 4 Iron Needles from one ingot, "
     "or 4 Iron Fish Hooks for an Iron Hook Fishing Rod (bites 15 s sooner, Luck of the Sea II)",
     has("iron_chisel", "steel_chisel", "iron_needle", "iron_hook_fishing_rod")),
    ("iron_quarry_hammer", "forged", "iron_quarry_hammer", T, "Iron Breaker",
     "Assemble an Iron Quarry Hammer from an Iron Hammer Head, an Iron Plate and a Tool Rod: its 3x3 face takes the ores an iron pickaxe mines",
     has("iron_quarry_hammer")),
    ("steel_hammer", "steel", "steel_smithing_hammer", T, "Steel Hammer",
     "Forge a Steel Hammer Head and assemble a Steel Smithing Hammer (Iron Tool Rod, Tool Rod): 1200 uses, a quicker blow",
     has("steel_smithing_hammer")),
])

# ---------------------------------------------------------------- Hunting tab: built from the butchering yields in the Java
# code (Butchery's table and every Butchery.register(...) call), so new animals show up by themselves. One advancement per
# animal that needs every product its carcass gives (meat, hide/pelt/feathers, special parts), grouped under a few nodes.

JAVA = ROOT / "src/main/java"
VANILLA_LANG = json.loads(jar.read("assets/minecraft/lang/en_us.json").decode("utf-8")) \
    if "assets/minecraft/lang/en_us.json" in JAR_NAMES else {}
HELPERS = {"hide(": "raw_hide", "feathers(": "minecraft:feather", "FEATHERS": "minecraft:feather"}
HUNT_GROUPS = {  # entity id -> group; animals not listed land in "more_game" (birds by their feathers)
    "small_game": ["hare", "desert_hare", "squirrel", "hedgehog", "badger", "minecraft:rabbit", "ermine", "lemming", "pine_marten", "arctic_fox", "pika", "marmot", "wild_cat", "mole", "field_vole", "adder", "grass_snake", "desert_lizard", "tortoise", "python", "monitor_lizard", "proboscis_monkey", "minecraft:bat", "minecraft:fox", "minecraft:ocelot", "minecraft:armadillo", "minecraft:frog", "water_vole", "pond_turtle"],
    "deer": ["roe_deer", "red_deer", "reindeer", "moose", "giant_deer"],
    "big_game": ["aurochs", "wild_horse", "mouflon", "wild_boar", "minecraft:cow", "minecraft:mooshroom", "minecraft:pig", "minecraft:sheep", "steppe_bison", "musk_ox", "ibex", "chamois", "saiga", "onager", "water_buffalo", "tapir", "orangutan", "gazelle", "ostrich", "aardvark", "minecraft:camel", "minecraft:llama", "minecraft:trader_llama", "minecraft:goat", "minecraft:hoglin", "wild_camel", "bighorn_sheep", "wisent"],
    "ice_age": ["woolly_mammoth", "woolly_rhino"],
    "predators": ["elkwight", "mother_phantom", "grey_wolf", "cave_lion", "brown_bear", "minecraft:phantom", "wolverine", "lynx", "gloson", "cave_bear", "cave_hyena", "leopard", "tiger", "saltwater_crocodile", "cheetah", "spotted_hyena", "pine_marten", "marmot", "wild_cat", "mole", "field_vole", "adder", "grass_snake", "desert_lizard", "tortoise", "desert_scorpion", "fennec_fox", "sand_viper", "rattlesnake", "minecraft:bat", "minecraft:fox", "minecraft:ocelot", "minecraft:armadillo", "minecraft:frog", "puma", "minecraft:polar_bear", "minecraft:panda", "minecraft:wolf", "polar_bear", "snow_leopard", "siberian_tiger"],
    "waters": ["seal", "walrus", "pike", "sturgeon", "beaver", "otter", "minecraft:turtle"],
    "underground": ["giant_centipede", "vittra", "troll", "lindworm", "cavern_spider", "cave_salamander"],
}
GROUP_INFO = {  # id -> (icon, title, description)
    "small_game": ("rabbit_scraps", "Small Game", "Butcher hares, squirrels and other small animals"),
    "deer": ("venison_scraps", "Deer and Elk", "Butcher the deer of the woods and the tundra"),
    "big_game": ("beef_scraps", "Big Game", "Butcher aurochs, wild horses, boars and wild sheep"),
    "predators": ("bear_claw", "Predators", "Butcher the hunters that hunt you"),
    "ice_age": ("mammoth_ivory", "Ice Age Giants", "Bring down the mammoth and the woolly rhinoceros"),
    "waters": ("blubber", "Shore and River", "Butcher seals, walruses and the great river fish"),
    "underground": ("centipede_chitin", "The Deep", "Butcher the creatures that breed in the dark under the earth"),
    "birds": ("minecraft:feather", "Fowl", "Pluck and butcher game birds"),
    "more_game": ("game_meat_scraps", "More Game", "Butcher the rest of the wild"),
}
CHALLENGE = {"ember_enderman", "mother_phantom", "elkwight", "tiger", "saltwater_crocodile", "giant_deer", "cave_lion", "brown_bear", "polar_bear", "snow_leopard", "siberian_tiger", "woolly_mammoth", "woolly_rhino", "walrus", "cave_bear", "troll", "lindworm", "wisent"}


def _args(src, start):
    """The text between the parenthesis at src[start] and its match."""
    depth = 0
    for i in range(start, len(src)):
        if src[i] == "(":
            depth += 1
        elif src[i] == ")":
            depth -= 1
            if depth == 0:
                return src[start + 1:i]
    return ""


FIELD_IDS = {}  # (ClassName, FIELD) and FIELD -> registered id (from `NAME = X.register...("id"` lines)


def _field_ids():
    import re
    if not FIELD_IDS:
        for f in sorted(JAVA.rglob("*.java")):
            for m in re.finditer(r'\b([A-Z][A-Z0-9_]+)\s*=\s*[\w.]+\.register\w*\(\s*"([a-z0-9_]+)"', f.read_text(encoding="utf-8")):
                FIELD_IDS[(f.stem, m.group(1))] = m.group(2)
                FIELD_IDS.setdefault(m.group(1), m.group(2))
    return FIELD_IDS


def _item(ref, here=""):
    """'Wildlife.SINEW' / 'SINEW' (a field of class `here`) / 'Items.BONE' -> item id if it exists, else None."""
    owner, _, field = ref.rpartition(".")
    if owner == "Items":
        cands = ["minecraft:" + field.lower()]
    else:
        ids = _field_ids()
        cands = [M + i for i in (ids.get((owner or here, field)), ids.get(field), field.lower()) if i]
    for i in cands:
        try:
            return check_item(i)
        except AssertionError:
            pass
    return None


def hunting_yields():
    """{entity id: [item ids]} from every Yield in the Java sources."""
    import re
    out = {}
    for f in sorted(JAVA.rglob("*.java")):
        src = f.read_text(encoding="utf-8")
        for m in re.finditer(r"(?:Map\.entry|Butchery\.register)\(", src):
            body = _args(src, m.end() - 1)
            if "Yield(" not in body:
                continue
            head, _, rest = body.partition("Yield(")
            ent = re.search(r"EntityTypes\.([A-Z_]+)|(?:(\w+)\.)?([A-Z][A-Z0-9_]+)(?:\.get\(\)|::get)", head)
            if not ent:
                continue
            if ent.group(1):
                eid = "minecraft:" + ent.group(1).lower()
            else:
                ids = _field_ids()
                eid = ids.get((ent.group(2) or f.stem, ent.group(3))) or ids.get(ent.group(3)) or ent.group(3).lower()
            items = []
            for h, i in HELPERS.items():
                if h in rest:
                    items.append(mid(i))
            for ref in re.findall(r"(?<![\w.])((?:[A-Z][A-Za-z]+\.)?[A-Z][A-Z0-9_]+)\b(?!\s*\()", rest):
                i = _item(ref, f.stem)
                if i and i not in items:
                    items.append(i)
            if items:
                out[eid] = items  # Butchery.register (later files) overrides the table, like in the game
    return out


def name_of(i, kind):
    ns, path = mid(i).split(":")
    key = f"{kind}.{ns}.{path}"
    old = json.loads(LANG.read_text(encoding="utf-8")) | json.loads((LANG.parents[2] / "minecraft/lang/en_us.json").read_text(encoding="utf-8"))
    return old.get(key) or VANILLA_LANG.get(key) or path.replace("_", " ").title()


def hunting_rows():
    rows = [("root", None, "flint_spear", T, "Hunting",
             "Every animal gives its own meat, hide and parts: butcher one of each kind and collect them all",
             has(*[s for s in SCRAPS if s != "chicken_scraps"]))]
    yields = hunting_yields()
    group_of = {e: g for g, es in HUNT_GROUPS.items() for e in es}
    animals = {}
    for eid, items in sorted(yields.items()):
        g = group_of.get(eid) or ("birds" if mid("minecraft:feather") in items else "more_game")
        animals.setdefault(g, []).append((eid, items))
    for g in GROUP_INFO:
        if g not in animals:
            continue
        icon, title, desc = GROUP_INFO[g]
        rows.append((g, "root", icon, T, title, desc, has(*sorted({i for _, its in animals[g] for i in its[:1]}))))
        for eid, items in animals[g]:
            ns, path = mid(eid).split(":")
            egg = f"{ns}:{path}_spawn_egg"
            try:
                icon = check_item(egg)
            except AssertionError:
                icon = items[0]
            animal = name_of(eid, "entity")
            names = ", ".join(name_of(i, "item") for i in items)
            crit = AllOf({f"has_{n}": {"trigger": "minecraft:inventory_changed", "conditions": {"items": [{"items": i}]}}
                          for n, i in enumerate(items)})
            # products are shared between animals: Butchery.awardButchered grants this one when this very animal is cut up
            crit["butchered"] = {"trigger": "minecraft:impossible"}
            rows.append((path, g, icon, C if path in CHALLENGE else T, animal, f"Butcher a {animal}: {names}", crit))
    return rows


TABS["hunting"] = ("minecraft:gui/advancements/backgrounds/husbandry", hunting_rows())


def gemstone_rows():
    """Gemstones tab from gem_table.py: a group per kind, one advancement per gem telling where its rough stone is found,
    then the Lapidary Wheel and its abrasives, hardest last."""
    from gem_table import GEMS, HARDNESS, VANILLA
    groups = {"ore": ("ore_gems", "rough_garnet", "Veins of Colour", "Mine a gem ore: each gem has its own depth and biome"),
              "crystal": ("crystal_gems", "rough_clear_quartz", "Crystal Caves", "Break a crystal growing on a cave floor or ceiling"),
              "pebble": ("pebble_gems", "rough_agate", "Lucky Pebbles", "Pick up a loose gem pebble from a cave floor")}
    rows = [("root", None, "rough_garnet", T, "Gemstones",
             "Find any Rough gem underground: gem ores, crystals in caves, or loose pebbles", has("#rough_gemstones"))]
    for kind, (gid, icon, title, desc) in groups.items():
        gems = [g for g in GEMS if g["kind"] == kind]
        rows.append((gid, "root", icon, T, title, desc, has(*[f"rough_{g['name']}" for g in gems])))
        rows += [(g["name"], gid, f"rough_{g['name']}", G if g.get("tier") or g["name"] == "moonstone" else T, g["title"], g["en"],
                  has(f"rough_{g['name']}")) for g in gems]
    rows.append(("old_favourites", "root", "rough_diamond", T, "Old Favourites",
                 "Diamond Ore, Emerald Ore and Amethyst Clusters now give Rough gems: cut them on a Lapidary Wheel",
                 has(*[f"rough_{v}" for v in VANILLA])))
    names = {"diamond": "Diamond Dust", "emerald": "Garnet Grit", "amethyst": "Flint Grit"}
    rows += [(f"cut_{v}", "old_favourites", item, G if v == "diamond" else T, f"Cut {t}", f"Cut a Rough {t} on the Lapidary Wheel with {names[v]}",
              has(item)) for v, (t, item, _) in VANILLA.items()]
    rows += [
        ("lapidary_wheel", "root", "lapidary_wheel", T, "Lapidary",
         "Build a Lapidary Wheel (Sandstone, Twine, a Tool Rod and planks). Right-click it with Sand, then 4 times with a soft Rough gem",
         has("lapidary_wheel")),
        ("first_cut", "lapidary_wheel", "amber", T, "First Facet", "Cut a gem: an abrasive at least as hard as the stone (Mohs) is needed",
         has("#gemstones")),
        ("flawed", "first_cut", "flawed_garnet", T, "Hairline Crack",
         "An abrasive only just hard enough can crack the stone into a Flawed gem. A harder one never does",
         has(*[f"flawed_{n}" for n in [g["name"] for g in GEMS] + list(VANILLA)])),
        ("flawless", "first_cut", "flawless_garnet", C, "Flawless",
         "Cut a Flawless gem: only a harder abrasive than the stone needs can, and fine rough stones from Large Crystals double the odds",
         has(*[f"flawless_{n}" for n in [g["name"] for g in GEMS] + list(VANILLA)])),
        ("flint_grit", "first_cut", "flint_grit", T, "Harder Than Sand",
         "Crush Flint on the Stone Anvil into Flint Grit: it cuts quartz, jade, peridot and the pebble gems", has("flint_grit")),
        ("garnet_grit", "flint_grit", "garnet_grit", T, "Garnet Paper",
         "Crush Rough Garnet on the Stone Anvil into Garnet Grit: it cuts garnet, topaz, tourmaline, aquamarine and emerald", has("garnet_grit")),
        ("corundum_grit", "garnet_grit", "corundum_grit", G, "Corundum",
         "Crush Rough Ruby or Sapphire into Corundum Grit: the only grit hard enough for ruby and sapphire", has("corundum_grit")),
        ("diamond_dust", "corundum_grit", "diamond_dust", G, "Diamond Cuts Diamond",
         "Crush a Rough Diamond into Diamond Dust: nothing else is hard enough to cut a diamond", has("diamond_dust")),
    ]
    rows.append(("all_gems", "first_cut", "opal", C, "Treasure Hoard", "Cut every kind of gemstone",
                 has_all(*[g["name"] for g in GEMS], *[item for _, item, _ in VANILLA.values()])))
    assert all(HARDNESS[g["name"]] for g in GEMS)
    return rows


TABS["gemstones"] = ("minecraft:gui/advancements/backgrounds/stone", gemstone_rows())


# ---------------------------------------------------------------- Folklore tab (docs/folklore-plan.md): Faith, Second Sight and
# the beings only believers see. Small Folk and Above the Clouds are granted from Java (folklore.Faith).
TABS["folklore"] = ("minecraft:block/moss_block", [
    ("root", None, "fly_agaric", T, "Folklore",
     "Eat a Fly Agaric, raw or boiled on a Campfire (Boiled Fly Agaric, no poison): Second Sight shows what is hidden",
     ate("fly_agaric", "boiled_fly_agaric")),
    ("small_folk", "root", "glimmering_stump", T, "Small Folk",
     "Find a Glimmering Stump in an old or dark forest and right-click it with berries or nuts. Come back the next morning", by_code()),
    ("above_the_clouds", "root", "mountain_watcher_spawn_egg", G, "Above the Clouds",
     "See a Mountain Watcher circling the peaks above height 150 on a clear day. Only believers (or Second Sight) see it", by_code()),
    ("gift_of_the_peaks", "above_the_clouds", "watcher_feather", C, "Gift of the Peaks",
     "Come close to a Mountain Watcher you can see: once a year it lets a Watcher Feather fall", has("watcher_feather")),
    ("wizard", "root", "wizard_spawn_egg", G, "A Wanderer in Grey",
     "See a Wizard of the Wizard Order, a lone robed wanderer with a glowing staff who burns monsters with fireballs. They are rare, in every land but the desert", by_code()),
    ("wizard_home", "wizard", "minecraft:compass", G, "Carried by Magic",
     "Ask a Wizard to take you home: he carries you to a waystone by your tribe's Fire Pit. He needs a rest between rides", by_code()),
    ("wizard_talk", "wizard", "minecraft:book", G, "Words with a Wizard",
     "Talk to a Wizard of the Wizard Order. He sets the Order's five tasks (magic found in the world, ending in the Mage Guild), sells runes "
     "and buys magic goods and rare finds", by_code()),
    ("wizard_quest", "wizard_talk", "rune_of_light", G, "A Task for the Order",
     "Finish a task for the Wizard Order: bring the magic goods he asks for", by_code()),
    ("wizard_sale", "wizard_talk", "minecraft:gold_nugget", G, "Fair Price, Fair Dealing",
     "Sell something to a Wizard: he buys magic goods, flawless gems and finds from the Rift", by_code()),
    ("arcane_dust", "wizard", "arcane_dust", G, "A Pinch of Magic",
     "Hold Arcane Dust or a Starfall Shard, the first raw stuff of magic. Butcher an Enderman or a Runic Draugr for the dust, or break a fallen "
     "Meteorite with a Steel Pickaxe for the shards", has("arcane_dust", "starfall_shard")),
    ("runic_draugr", "arcane_dust", "runic_draugr_spawn_egg", G, "Cut in Stone and Skin",
     "Kill a Runic Draugr: antlered, with runes alight in its skin. When one burns in its raised hand, move. Arcane Dust is in the body",
     killed({"minecraft:entity_type": "mechanical:runic_draugr"})),
    ("gast", "arcane_dust", "gast_spawn_egg", G, "Let It Rest",
     "Kill a Gast: a restless dead that comes through walls. Get away from it before it screams, or you will not get away at all. Fire keeps it off",
     killed({"minecraft:entity_type": "mechanical:gast"})),
    ("mara", "arcane_dust", "mara_spawn_egg", G, "Bad Dreams",
     "Kill a Mara, the nightmare that sits on sleepers and wears the mind thin. Struck, she stands behind you. She never comes to a bed by a fire",
     killed({"minecraft:entity_type": "mechanical:mara"})),
    ("necromancer", "runic_draugr", "necromancer_spawn_egg", C, "Let the Dead Lie",
     "Kill a Necromancer. A hard blow while it calls keeps the dead in the ground, and when it falls, those it raised fall too",
     killed({"minecraft:entity_type": "mechanical:necromancer"})),
    ("ember_enderman", "arcane_dust", "ember_enderman_spawn_egg", C, "Embers in the Dark",
     "Kill an Ember Enderman: a rare horned Enderman with burning eyes that walks the Overworld on open ground at night. It growls before it strikes",
     killed({"minecraft:entity_type": "mechanical:ember_enderman"})),
    ("superior_arcane_dust", "ember_enderman", "superior_arcane_dust", G, "Embers of Magic",
     "Hold Superior Arcane Dust, the ember-orange dust you butcher from an Ember Enderman's body", has("superior_arcane_dust")),
    ("seers_eye_cut", "ember_enderman", "seers_eye", G, "The Eye Opens",
     "Butcher an Uncut Seer's Eye from an Ember Enderman and cut it on a Lapidary Wheel: four passes, no grit needed", has("seers_eye")),
    ("runed_core", "superior_arcane_dust", "runed_core", C, "Heart of Runes",
     "Craft a Runed Core: a Runed Shard from the Rift in the middle, Arcane Dust above and below, Superior Arcane Dust left and right", has("runed_core")),
    ("atlas_charm", "runed_core", "atlas_charm", G, "The Whole Map in Your Pocket",
     "Wear the Atlas Charm in the Charm slot: your map (M) and minimap fill in twice as far round you", by_code()),
    ("mage_guild", "atlas_charm", "guild_master_spawn_egg", C, "One of Us",
     "Finish the Wizard Order's last task: travel to Kingsreach, speak to the Guild Master of the Mage Guild and pay him twenty gold. "
     "You are a member of the Mage Guild", by_code()),
    # magic/GemCutterMenu.java: the Castle Arcane Gem Cutter's Bench and the Arcane Staff Bench
    ("first_magic_cut", "mage_guild", "bleedstone", G, "The Magic Chisel",
     "Cut a rough magic gem (Bleedstone, Duskglass, Grave Onyx, Eyestone or an Uncut Seer's Eye) at the Castle Arcane Gem Cutter's Bench in "
     "Kingsreach. It needs Magic 25 and Arcane Dust, and never fails", by_code()),
    ("high_end_staff", "first_magic_cut", "mage_staff", C, "Beyond the Elements",
     "Make a staff of a high-end element (Rift, Soul, Mind, Celestial, Moon, Dawn or Ember) at the Castle Arcane Staff Bench. "
     "Its element wakes from Magic 50", by_code()),
    ("attuned_gem", "first_magic_cut", "rune_of_frost", G, "Another Nature",
     "Attune a cut gem at the Castle Arcane Gem Cutter's Bench: a rune gives it the rune's element (Magic 25). A staff made of it follows", by_code()),
    ("second_rune", "mage_guild", "runed_core", C, "Two Voices",
     "Open a second rune slot on a staff with a Runed Core at the Castle Arcane Staff Bench (Magic 75) and inscribe a second rune. "
     "Sneak + scroll with the staff in hand switches between them", by_code()),
    ("archery_guild", "atlas_charm", "horn_bow", C, "On the Roll",
     "Reach Archery level 50 and join the Archery Guild: speak to its Guildmaster", by_code()),
    ("magic_gem", "arcane_dust", "seers_eye", G, "Eye of the Seer",
     "Hold a magic gem: Seer's Eye, Emberheart, Dawnstone, Nightglass or Phantom Eye", has("seers_eye", "emberheart", "dawnstone", "nightglass", "phantom_eye")),
    # Fulgurite (worldgen/Fulgurite): lightning on sand at night, or the old ones in desert, badlands and beach sand
    ("nightglass", "magic_gem", "nightglass", C, "Glass of the Night Storm",
     "Find Nightglass in a Fulgurite: sand fused to black glass where lightning struck it at night (a lightning rod on sand works too). "
     "Old ones lie in deserts, badlands and beaches. Each block you break has a small chance", has("nightglass")),
    ("magic_rune", "arcane_dust", "rune_of_flame", G, "Written in Stone",
     "Hold a rune. Wizards sell all twelve, and creatures of their kind sometimes carry one. A staff bench inscribes it on a staff", has(*RUNE_STONES)),
    ("all_runes", "magic_rune", "rune_of_storm", C, "The Whole Alphabet",
     "Hold each of the twelve runes: Flame, Frost, Light, Ward, Storm, Gale, Stone, Growth, Shade, Grave, Blood and Mind", has_all(*RUNE_STONES)),
    # the folklore beings (folklore.Beings, docs/fauna/folklore.md); "seen" rows are granted from Java (Spirit, Faith.seen)
    ("huldra", "root", "huldra_spawn_egg", T, "Fair Is the Forest",
     "See a Huldra at the forest edge at night. Only believers see her, and her back is hollow like a rotten tree", by_code()),
    ("huldra_gift", "huldra", "huldra_comb", G, "Her Gift",
     "Follow the Huldra among the trees until she stops, then right-click her to take her gift. Walk away and you are Lost", by_code()),
    ("will_o_wisp", "root", "will_o_wisp_spawn_egg", T, "A Light in the Bog",
     "See a Will-o'-the-wisp over a bog or in a dark forest at night", by_code()),
    ("follow_the_light", "will_o_wisp", "wisp_ember", G, "Follow the Light",
     "Follow a light (or a Jungle Spirit Mask) to the end of its trail and find treasure there instead of losing your way", by_code()),
    ("jungle_spirit_mask", "will_o_wisp", "jungle_spirit_mask_spawn_egg", T, "Faces in the Leaves",
     "See a Jungle Spirit Mask floating between the jungle trees at night", by_code()),
    ("spirit_mask", "jungle_spirit_mask", "spirit_mask", C, "Wear the Face",
     "Find the Spirit Mask a Jungle Spirit Mask sometimes leads to. Worn, it sharpens your sight for the hidden", has("spirit_mask")),
    ("tomte", "small_folk", "tomte_spawn_egg", T, "The Farm's Own",
     "See the Tomte that has moved in by your farm (farm 8 or more Farmland and look about at night)", by_code()),
    ("yule_porridge", "tomte", "straw_yule_goat", G, "Porridge for the Tomte",
     "Right-click the Tomte with a bowl of Porridge in the Yule month (Deepwinter). Forget it, and the animals suffer", by_code()),
    ("heard_the_fiddle", "root", "nacken_spawn_egg", T, "Heard the Fiddle",
     "Hear Näcken play by the rapids on a moonlit night. Do not listen for too long", by_code()),
    ("nacken", "heard_the_fiddle", "nacken_spawn_egg", G, "The Fiddler in the Rapids",
     "See Näcken himself, sitting in the water with his fiddle", by_code()),
    ("nacken_lesson", "nacken", "nacken_string", C, "The Nix's Lesson",
     "Give Näcken a coin or meat: once a year he teaches you (Fiddler's Blessing, more luck for three days)", by_code()),
    ("bog_body", "root", "bog_torc", T, "Out of the Peat",
     "Kill a Bog Body that has risen from the peat of a Peat Bog at night",
     killed({"minecraft:entity_type": "mechanical:bog_body"})),
    ("troll_in_the_woods", "root", "mossy_troll_stone", G, "A Troll in the Woods",
     "Wake a sleeping troll: chop a tree near a mossy stone in the taiga that is not a stone at all", by_code()),
    ("frost_giant", "root", "frost_giant_spawn_egg", C, "Rimthurs",
     "Kill a Frost Giant. It only walks in snowstorms and leaves with them",
     killed({"minecraft:entity_type": "mechanical:frost_giant"})),
    ("frost_heart", "frost_giant", "frost_heart", G, "Heart of Winter",
     "Take the Frost Heart from a Frost Giant. Placed, the ice around it never thaws", has("frost_heart")),
    ("bergtagen", "root", "vittra_silver", C, "Taken by the Mountain",
     "Sleep alone high in the mountains and wake inside the mountain among the Vittra", by_code()),
    ("bergsra", "root", "bergsra_spawn_egg", T, "Song in the Deep",
     "See a Bergsrå deep in the caves, below height 0. You hear her sing long before; only believers see her", by_code()),
    ("bergsra_astray", "bergsra", "minecraft:lantern", G, "Led Into the Mountain",
     "Follow the Bergsrå deeper and deeper until she is gone. Then find your own way back", by_code()),
    ("dune_wraith", "root", "dune_wraith_spawn_egg", T, "Shape in the Sand",
     "See a Dune Wraith in a desert sandstorm. It is after your water", by_code()),
    ("dune_glass", "dune_wraith", "dune_glass", G, "Glass from the Storm",
     "Strike a Dune Wraith before it steals your water: it scatters into Dune Glass", has("dune_glass")),
])


# Caplings (people.Capling, docs/caplings-and-wizards-plan.md); "seen", "friend" and "spore" rows are granted from Java
TABS["folklore"][1].extend([
    ("capling", "root", "capling_spawn_egg", T, "Little Folk Under Caps",
     "Meet a Capling: a knee-high forest scout in a toadstool cap. They live in bands of three to five in the woods", by_code()),
    ("capling_friend", "capling", "minecraft:poppy", T, "A Flower for a Friend",
     "Right-click a Capling with a flower. It hops for joy and hearts rise from its cap", by_code()),
    ("spore_cap", "capling", "spore_cap", G, "Mind the Toadstool",
     "Step on, poke or break a violet Spore Cap that a Capling sowed. It bursts into a cloud of Poison (Caplings are immune)", by_code()),
    ("capling_eat", "capling", "chanterelle", T, "Fungus Feast",
     "Watch a Capling walk to a wild mushroom, pick it and eat it. Then it sows a Spore Cap nearby", by_code()),
    ("capling_trade", "capling_friend", "copper_coin", G, "Berries for Coins",
     "Trade with a Capling: they buy berries, mushrooms and fruit for copper and sell their own. Hit them and they will not talk to you", by_code()),
])


# Ritual Circles (ritual/, docs/ritual-circles-plan.md); start, win, Level V and solo are granted from RitualAltarBlockEntity.
# Boss rows only for bosses registered in this build (Rootmother, Sun-Scoured King, Drowned Mother, Stonehewn join on merge).
TABS["folklore"][1].extend([
    ("ritual_start", "root", "ritual_altar", T, "The Circle Wakes",
     "Start a ritual: stand in the ring of a Ritual Circle, right-click its altar and press Start. The wall rises and nobody leaves until it is done",
     by_code()),
    ("ritual_win", "ritual_start", "ritual_cache", G, "Rite Complete",
     "Win a ritual: live through every wave and kill its boss. Your share waits in the Ritual Cache by the altar", by_code()),
    ("ritual_true_form", "ritual_win", "ritual_obelisk", C, "True Form",
     "Win a Level V ritual, far out beyond 4000 blocks past the Old Ward wall, against the boss in its true form", by_code()),
    ("ritual_solo", "ritual_win", "ritual_rune_stone", C, "Bound to None",
     "Win a ritual you started alone", by_code()),
    ("hoarwight", "ritual_win", "hoarwight_spawn_egg", C, "Thaw the Frozen King",
     "Kill the Hoarwight, the frozen king in chains who rises at the end of a ritual in the cold lands",
     killed({"minecraft:entity_type": "mechanical:hoarwight"})),
    ("barrow_king", "ritual_win", "barrow_king_spawn_egg", C, "Back Into the Mound",
     "Kill the Barrow King, lord of the Draugr, who rises at the end of a ritual on the plains and downs",
     killed({"minecraft:entity_type": "mechanical:barrow_king"})),
    ("sun_scoured_king", "ritual_win", "sun_scoured_king_spawn_egg", C, "Dust to Dust",
     "Kill the Sun-Scoured King, the mummified king who rises at the end of a ritual in the sand lands",
     killed({"minecraft:entity_type": "mechanical:sun_scoured_king"})),
    ("rootmother", "ritual_win", "rootmother_spawn_egg", C, "Felled",
     "Kill the Rootmother, the blighted mother of the wood who rises at the end of a ritual in the forests",
     killed({"minecraft:entity_type": "mechanical:rootmother"})),
    ("drowned_mother", "ritual_win", "drowned_mother_spawn_egg", C, "Back to the Deep",
     "Kill the Drowned Mother, who rises out of the mire at the end of a ritual in the swamps",
     killed({"minecraft:entity_type": "mechanical:drowned_mother"})),
    ("stonehewn", "ritual_win", "stonehewn_spawn_egg", C, "Broken Stone",
     "Kill the Stonehewn, the living statue who rises at the end of a ritual in the mountains",
     killed({"minecraft:entity_type": "mechanical:stonehewn"})),
    # the six signature uniques: Level V rituals only, the rarest of each boss's three
    ("heart_of_winter", "ritual_true_form", "heart_of_winter", C, "Winter Carried Close",
     "Win the Heart of Winter from the Hoarwight in a Level V ritual: enemies near you slow, and you never freeze", has("heart_of_winter")),
    ("scarab_signet", "ritual_true_form", "scarab_signet", C, "Sealed by the Scarab",
     "Win the Scarab Signet from the Sun-Scoured King in a Level V ritual: a shell takes the next hit, again and again", has("scarab_signet")),
    ("heartwood_charm", "ritual_true_form", "heartwood_charm", C, "Heart of the Wood",
     "Win the Heartwood Charm from the Rootmother in a Level V ritual: it heals you and your friends around you", has("heartwood_charm")),
    ("lantern_of_the_drowned", "ritual_true_form", "lantern_of_the_drowned", C, "A Light Below",
     "Win the Lantern of the Drowned from the Drowned Mother in a Level V ritual: long breath, clear sight under water, a light that follows",
     has("lantern_of_the_drowned")),
    ("heartstone_amulet", "ritual_true_form", "heartstone_amulet", C, "Unmoved",
     "Win the Heartstone Amulet from the Stonehewn in a Level V ritual: nothing knocks you back", has("heartstone_amulet")),
    ("crown_of_the_mound", "ritual_true_form", "crown_of_the_mound", C, "Crown Under Earth",
     "Win the Crown of the Mound from the Barrow King in a Level V ritual: near death, two skeleton guards rise to help you",
     has("crown_of_the_mound")),
])


# the magic flowers (Flora.java): only picked in bloom do they give themselves
TABS["folklore"][1].extend([
    ("fern_flower", "root", "fern_flower", C, "Midsummer Night",
     "Pick a Fern Flower in bloom. The fern opens its golden flower only on summer nights, deep in old forests, and brings luck",
     has("fern_flower")),
    ("frost_lily", "root", "frost_lily", C, "Winter Bloom",
     "Pick a Frost Lily in bloom. It flowers only in winter, in the snow of cold highlands, and shines faintly", has("frost_lily")),
    ("will_o_wisp_lily", "root", "will_o_wisp_lily", C, "Lights on the Bog",
     "Pick a Will-o'-Wisp Lily in bloom. It opens only at night, out on the Peat Bog, and glows like the lights that lead travellers astray",
     has("will_o_wisp_lily")),
    ("moonwort", "root", "moonwort", C, "Key Under the Full Moon",
     "Pick Moonwort in bloom. The little fern of the Limestone Karst shines silver only on full-moon nights", has("moonwort")),
    # flora3: what the magic flowers are good for (Flora.java, Kitchen.FROST_LILY_TEA, folklore.Wisp)
    ("fern_flower_charm", "fern_flower", "fern_flower_charm", G, "Luck on a String",
     "Bind a Fern Flower with Twine into a Fern Flower Charm and wear it in the Charm slot: a little luck goes with you", has("fern_flower_charm")),
    ("frost_lily_tea", "frost_lily", "frost_lily_tea", G, "Warm from Within",
     "Brew a Frost Lily in the Clay Cooking Pot into Frost Lily Tea: for ten minutes the cold bites far less", has("frost_lily_tea")),
    ("wisp_lily_true", "will_o_wisp_lily", "will_o_wisp_lily", C, "Light Calls to Light",
     "Follow a Will-o'-Wisp with a Will-o'-Wisp Lily in your hand: the lily answers its light, and it leads you true", by_code()),
    ("moonwort_lock", "moonwort", "minecraft:iron_door", G, "The Key-Herb",
     "Hold Moonwort to an Iron Door or Iron Trapdoor: it springs open without redstone, and the herb is spent", by_code()),
    # Trees.java moonwood: one tree in thousands of chunks, in any overworld land
    ("moonwood", "root", "moonwood_log", C, "Silver Bark, Violet Light",
     "Find a Moonwood, the rarest tree in the world: silver bark and violet leaves shedding motes of light. Fell it for Moonwood Logs "
     "and Rough Moonwood Logs, and keep them well", has("moonwood_log", "moonwood_rough_log")),
    # magic.Mana: the first magical item (#mechanical:magical) in the inventory wakes the mana orb; granted from Java
    ("spark_within", "root", "arcane_dust", T, "A Spark Within",
     "Touch something magical: carry Arcane Dust or anything of Moonwood, a log, a sapling or a plank. A mana orb wakes beside "
     "your hotbar, and it fills again slowly", by_code()),
])


# the orchard (orchard_table.py, Trees.FRUIT_KINDS; Kitchen orchard dishes)
ORCHARD_FRUITS = [f for f, _ in ORCHARD_FRUIT.values()]
TABS["food"][1].extend([
    ("orchard_fruit", "tree_fruit", "pears", T, "The Orchard",
     "Pick fruit from an orchard tree: Pear, Sweet Cherry, Walnut, Chestnut, Quince, Medlar or Mulberry in the temperate woods and "
     "meadows; Peach, Apricot, Almond, Lemon, Clementine or Pomegranate in the warm south. Sour Cherry, Damson, Cornelian Cherry, "
     "Pawpaw, Persimmon, Fig, Carob, Pistachio, Mango, Avocado and Lime grow wild too", has(*ORCHARD_FRUITS)),
    ("orchard_all", "orchard_fruit", "pomegranates", C, "Every Tree in the Orchard",
     "Gather the fruit of all twenty-four orchard trees. Citrus, Pomegranate, Fig, Mango, Avocado and Carob saplings take only in a warm land",
     has_all(*ORCHARD_FRUITS)),
    ("roasted_chestnuts", "orchard_fruit", "roasted_chestnuts", T, "Chestnuts Roasting",
     "Roast Chestnuts on a Campfire or a Fire Pit: raw they are hard and dry, roasted sweet and filling", has("roasted_chestnuts")),
])
TABS["bronze_age"][1].extend([
    ("orchard_preserves", "marmalade", "quince_paste", T, "Paste and Jam",
     "Boil three Quinces or three Sweet Cherries with honey in the Bronze Kettle into Quince Paste or Cherry Jam", has("quince_paste", "cherry_jam")),
])
TABS["iron_age"][1].extend([
    ("nut_oil", "pressed_oil", "walnut_oil", T, "Nut Oil",
     "Press four Walnuts or four Almonds in the Cheese Press into Walnut Oil or Almond Oil", has("walnut_oil", "almond_oil")),
    ("pickled_lemons", "pickled_olives", "pickled_lemons", T, "Lemons in Salt",
     "Pack three Lemons with Salt in a Fermenting Barrel into Pickled Lemons", has("pickled_lemons")),
    ("orchard_pie", "pie", "pear_pie", T, "Orchard Pie", "Bake a Pear Pie or a Peach Pie in the Clay Kiln", has("pear_pie", "peach_pie")),
])


# the fruit plants with their own shapes (Tropics.java, gen_tropics.py)
TABS["food"][1].extend([
    ("jungle_fruit", "tree_fruit", "bananas", T, "Fruit of the Jungle",
     "Pick a hand of Bananas or a Papaya in the jungle, or a Coconut from a palm on a warm shore. Right-click the trunk under ripe fruit",
     has("bananas", "papaya", "coconut")),
    ("island_feast", "jungle_fruit", "coconut", G, "Island Feast",
     "Gather Bananas, Papaya and Coconut. Each plant gives a new one to set out in a warm land", has_all("bananas", "papaya", "coconut")),
    ("climbing_fruit", "tree_fruit", "kiwi", T, "Climbing Fruit",
     "Pick Kiwi from the vines of the flowering woods, or Passion Fruit from the jungle's. Cut a vine with a knife or shears to plant it",
     has("kiwi", "passion_fruit")),
    ("sweet_ground", "tree_fruit", "pineapple", T, "Sweet Ground",
     "Pick a Pineapple or a Dragon Fruit in the warm lands, or the little Physalis on the downs. The plants can be moved to a garden",
     has("pineapple", "dragon_fruit", "physalis")),
])


# uses for the far orchard, the newer berries and the tropics (Kitchen.java, gen_herbs.py)
TABS["stone_age"][1].extend([
    ("pemmican", "clay_cooking_pot", "pemmican", T, "Trail Food",
     "Pound dried meat with Saskatoon, Aronia or Cornelian berries (or Dried Berries) and Lard or Tallow into Pemmican: it keeps a month",
     has("pemmican")),
    ("fruit_salad", "clay_cooking_pot", "fruit_salad", T, "Southern Bowl",
     "Fill a Bowl with three fruits of the far lands: Banana, Mango, Papaya, Pineapple, Kiwi, Passion Fruit, Dragon Fruit, "
     "Physalis, Coconut, Fig or Persimmon", has("fruit_salad")),
])
TABS["bronze_age"][1].extend([
    ("hedgerow_jam", "marmalade", "hedgerow_jam", T, "Hedgerow Jam",
     "Boil three hedge berries (Haws, Saskatoon, Aronia, Honeyberry, Salmonberry, Dewberry, Goji, Mahonia, Prickly Pear or "
     "Cornelian Cherry, mixed as you like) with honey in the Bronze Kettle", has("hedgerow_jam")),
    ("griddle_fruit", "bronze_griddle", "fig_bread", T, "Sweet Griddle",
     "Bake Fig Bread (Dough, two Figs, nuts) or Carob Cake (Flour, two Carob Pods, honey) on a Bronze Griddle",
     has("fig_bread", "carob_cake")),
])
TABS["iron_age"][1].extend([
    ("fruit_pudding", "cheese", "fruit_pudding", T, "Pudding",
     "Cook Persimmons, Pawpaws or Bananas with Flour and an egg in the Iron Cauldron into Fruit Pudding", has("fruit_pudding")),
    ("coconut_rice", "fruit_pudding", "coconut_rice", T, "Rice of the Islands",
     "Cook Rice with a Coconut and Mango, Papaya or Pineapple in the Iron Cauldron", has("coconut_rice")),
    ("fruit_wine", "brewer", "fruit_wine", T, "Fruit Wine",
     "Ferment four Damsons, Sour or Cornelian Cherries, Saskatoons, Pineapples or Passion Fruit in a Fermenting Barrel",
     has("fruit_wine")),
])
TABS["steel_age"][1].extend([
    ("avocado_flatbread", "mortar", "avocado_flatbread", T, "Green Bread",
     "Mash two Avocados with a Lime or Lemon onto Flatbread in the Mortar and Pestle", has("avocado_flatbread")),
])

# ---------------------------------------------------------------- the Steel Age's rows that were Iron Age rows before it got
# its own tab. They keep their ids, files and lang keys (data/mechanical/advancement/iron_age/<id>.json, the "iron_age/..."
# constants in the Java code), so players keep what they earned: a tab is decided by the root an advancement hangs from.
STEEL_AGE_MOVED = {
    "steel_tools", "flint_and_steel", "jasper_striker", "steel_quarry_hammer", "steel_armor", "steel_sickle", "steel_hammer",
    "big_fire_pit", "whole_roast", "tool_loops", "steel_frame_pack", "gold_casting", "jeweler", "flawless_jewel", "silver_jeweler",
    "mortar", "sieve", "steel_pan", "pilaf", "gingerbread", "pickles", "knife_set", "sawmill",
}


# the Magma Block (Magma.java): found at ruined portals and under the sea
TABS["bronze_age"][1].extend([
    ("magma_heat", "root", "minecraft:magma_block", T, "Captive Heat",
     "Take a Magma Block (ruined portals, the sea floor) with a pickaxe. It warms you against cold, keeps snow off the ground round it, "
     "and under a Baking Stone, Clay Kiln or Smelting Furnace it is a 600° heat that never runs out", has("minecraft:magma_block")),
    ("crushed_magma", "magma_heat", "crushed_magma", T, "Cinder Grit",
     "Crush a Magma Block on the Stone Anvil into 4 Crushed Magma: it lights a High Furnace without fail, and goes into Fire Clay "
     "(instead of Grog) and the Silica Brick mix (instead of Quicklime)", has("crushed_magma")),
])


def move_to_steel_age():
    """Moves the STEEL_AGE_MOVED rows (in order) from the Iron Age tab to just after the Steel Age root; a parent left
    in the Iron Age (steel, water_wheel) becomes the Steel Age root."""
    iron = TABS["iron_age"][1]
    moved = [r for r in iron if r[0] in STEEL_AGE_MOVED]
    assert {r[0] for r in moved} == STEEL_AGE_MOVED, STEEL_AGE_MOVED - {r[0] for r in moved}
    iron[:] = [r for r in iron if r[0] not in STEEL_AGE_MOVED]
    TABS["steel_age"][1][1:1] = [(r[0], r[1] if r[1] in STEEL_AGE_MOVED else "root", *r[2:]) for r in moved]


move_to_steel_age()


# ---------------------------------------------------------------- the quest screen (client.quests.QuestScreen)
# assets/mechanical/quests.json: chapter order, quest order (siblings are drawn in this order) and, for quests with several
# criteria, what each criterion is: the client is never sent criteria, only their names. A spec is an item id, "#tag",
# or "@translation.key".

QUESTS = RES / "assets/mechanical/quests.json"
# criteria granted from Java, by name: their checklist text
CODE_CRITERIA = {
    # The Last Watch: a world has 4-6 Beacon Hills; the criteria past its count are given with the first one visited
    **{f"beacon_{i}": f"Stand by the {n} cold signal fire" + ("" if i < 4 else " (if the Ward has one)")
       for i, n in enumerate(["first", "second", "third", "fourth", "fifth", "sixth"])},
    "butchered": "Butcher the animal itself",
    "woodworkers": "Trade with Woodworkers for their goods", "stoneworkers": "Trade with Stoneworkers for their goods",
    "hunters": "Trade with Hunters for their goods", "fishers": "Trade with Fishers for their goods",
    "gatherers": "Trade with Gatherers for their goods", "toolmakers": "Trade with Toolmakers for their goods",
    "cold": "Meet a tribe of the cold lands", "temperate": "Meet a tribe of the temperate lands",
    "warm": "Meet a tribe of the warm lands", "eastern": "Meet a tribe of the eastern lands",
    "jungle": "Meet a tribe of the jungle",
    "herbs": "Trade with a Herb Caravan", "hunting": "Trade with a Hunters' Caravan", "mining": "Trade with a Miners' Caravan",
    "jewelry": "Trade with a Jewellers' Caravan", "foraging": "Trade with a Foragers' Caravan",
    "woodsman": "Trade with a Woodsmen's Caravan",
    "baker": "Trade with a Baker", "innkeeper": "Trade with an Innkeeper", "herbalist": "Trade with a Herbalist",
    "beekeeper": "Trade with a Beekeeper", "moneychanger": "Trade with a Moneychanger", "goldsmith": "Trade with a Goldsmith",
    "minstrel": "Trade with a Minstrel",
}
QUEST_UI = {
    "title": "Quests", "done": "Done", "ready": "Ready", "locked": "Locked", "ready_now": "Ready to do now",
    "state.done": "Completed", "state.ready": "Ready to do", "state.progress": "In progress", "state.locked": "Locked",
    "what": "What to do", "progress": "Progress", "any_of": "Any one of these", "all_of": "Collect them all",
    "first": "Do first", "follows": "Follows", "leads_to": "Leads to", "next": "Next quest", "chapter_done": "Chapter complete!",
    "nothing_ready": "Nothing is ready here yet", "chapter_count": "%s / %s done", "ready_count": "%s ready",
    "total": "All chapters", "fit": "Show whole chapter", "zoom_in": "Zoom in", "zoom_out": "Zoom out", "close": "Close", "back": "Back",
    "any_tag": "Any %s", "frame.task": "Task", "frame.goal": "Goal", "frame.challenge": "Challenge",
    "hint": "Drag to move, scroll to zoom, click a quest",
    "npc.oak": "Oak Folk", "npc.watcher": "Stone Watchers", "npc.wizard": "Wizard Order",
}


def criterion_spec(tab, aid, name, c):
    trigger, cond = c["trigger"], c.get("conditions", {})
    if trigger == "minecraft:inventory_changed":
        items = cond["items"][0]["items"]
        return items
    if trigger == "minecraft:consume_item":
        return cond["item"]["items"]
    if trigger == "minecraft:placed_block":
        return cond["location"]["blocks"]
    if trigger == "minecraft:tame_animal":
        return "@entity." + cond["entity"]["predicate"]["minecraft:entity_type"].replace(":", ".")
    if name == "stood_on":
        return cond["player"]["predicate"]["minecraft:stepping_on"]["block"]["blocks"]
    assert name in CODE_CRITERIA,f"{tab}/{aid}: no checklist text for criterion {name} ({trigger})"
    return "@quests.mechanical.criterion." + name


# ---------------------------------------------------------------- The Rift tab (TODO #19): the items found only there
TABS["rift"] = ("minecraft:block/blackstone", [
    ("root", None, "runed_shard", T, "The Rift",
     "Whatever you carry out of the Rift is found nowhere else. Bring home any of its materials", has("#rift_materials")),
    ("all_materials", "root", "wraith_thread", G, "Spoils of the Rift",
     "Gather all six Rift materials: Husk Marrow, Sunless Ash, Ichor Clot, Wraith Thread, Shackle Iron and a Runed Shard",
     has_all("husk_marrow", "sunless_ash", "ichor_clot", "wraith_thread", "shackle_iron", "runed_shard")),
    ("curios", "root", "hollow_skull", T, "Grim Keepsakes",
     "The Rift is full of odd remains: fangs, masks, keys and stranger things. No one knows yet what they are for",
     has("#rift_curios")),
    ("rough_gem", "root", "rough_bleedstone", T, "Stones That Bleed",
     "Find a rough gem in the Rift: Bleedstone, Duskglass, Grave Onyx or Eyestone", has("#rift_rough_gems")),
    ("cut_gem", "rough_gem", "duskglass", G, "Dark Facets",
     "Cut a Rift gem on the Lapidary Wheel: the further in it was found, the harder the abrasive. Set it in jewellery",
     has("#rift_gems")),
    ("eyestone", "cut_gem", "eyestone", C, "It Looks Back", "Cut an Eyestone with Diamond Dust", has("eyestone")),
    ("umbrite", "root", "umbrite_ingot", G, "Umbrite", "Find the Rift's own metal: rare. It mends what else you may find there",
     has("umbrite_ingot", "umbrite_nugget")),
    ("forged_umbrite", "umbrite", "umbrite_plate", G, "Darker Than Steel",
     "Forge Umbrite with a Steel Smithing Hammer. No fire you can build yet is hot enough for it",
     has("umbrite_plate", "umbrite_tool_rod", "umbrite_pickaxe_head", "umbrite_axe_head", "umbrite_shovel_head", "umbrite_hoe_head",
         "umbrite_knife_blade", "umbrite_sword_blade", "umbrite_spear_head")),
    ("umbrite_tool", "forged_umbrite", "umbrite_pickaxe", G, "Nightforged",
     "Put an Umbrite head together with a binding and a rod at the Tool Station",
     has("umbrite_pickaxe", "umbrite_axe", "umbrite_shovel", "umbrite_hoe", "umbrite_sword", "umbrite_knife", "umbrite_spear")),
    ("hide", "root", "ashen_hide", T, "Skin and Ash",
     "Take the cracked hide off an Ashen Wretch, down on the Rift's shore or among the chain bridges", has("ashen_hide")),
    ("harness", "all_materials", "umbrite_harness", T, "Bones of the Armour",
     "Tie an Umbrite Harness from Shackle Iron, Wraith Thread and Ashen Hide: the frame Umbrite armour is built on",
     has("umbrite_harness")),
    ("umbrite_armor", "forged_umbrite", "umbrite_chestplate", C, "Clad in the Dark",
     "Rivet all four pieces of Umbrite armour onto their harnesses at the Armor Station",
     has_all("umbrite_helmet", "umbrite_chestplate", "umbrite_leggings", "umbrite_boots")),
    ("weapon", "umbrite", "thirsting_blade", C, "Armed by the Dark",
     "Find one of the unique weapons: the Thirsting Blade, Gaolbreaker or Eyepiercer. Very rare",
     has("thirsting_blade", "gaolbreaker", "eyepiercer")),
    ("staff", "umbrite", "sunless_staff", C, "Borrowed Power",
     "Find a magic staff of the Rift and right-click while looking at a foe. Very rare", has("#rift_staffs")),
    ("sunless_set", "umbrite", "sunless_hood", C, "Sunless",
     "Gather the whole Sunless armour. Worn together, no darkness, blindness or withering takes hold",
     has_all("sunless_hood", "sunless_cuirass", "sunless_greaves", "sunless_sabatons")),
])


def build():
    chapters = []
    out_root = D / "mechanical/advancement"
    lang = {}
    count = {}
    # moved Steel Age rows are written into iron_age/, so that folder must be cleared before steel_age writes them
    assert list(TABS).index("iron_age") < list(TABS).index("steel_age")
    for tab, (background, rows) in TABS.items():
        out = out_root / tab
        if out.exists():
            shutil.rmtree(out)
        out.mkdir(parents=True)
        ids = set()
        quests = []
        for n, (aid, parent, icon, frame, title, desc, crit) in enumerate(rows):
            assert aid not in ids, f"duplicate {tab}/{aid}"
            assert (parent is None) == (n == 0), f"{tab}/{aid}: only the first row is the root"
            assert parent is None or parent in ids, f"{tab}/{aid}: parent {parent} must come earlier in the tab"
            assert frame in (T, G, C) and crit
            ids.add(aid)
            folder = "iron_age" if tab == "steel_age" and aid in STEEL_AGE_MOVED else tab
            key = f"advancements.mechanical.{folder}.{aid}"
            lang[key + ".title"], lang[key + ".description"] = title, desc
            display = {"icon": {"id": check_item(icon)}, "title": {"translate": key + ".title"},
                       "description": {"translate": key + ".description"}, "frame": frame,
                       "show_toast": parent is not None, "announce_to_chat": False, "hidden": False}
            if parent is None:
                display["background"] = background
            parent_folder = "iron_age" if tab == "steel_age" and parent in STEEL_AGE_MOVED else tab
            adv = {"parent": f"mechanical:{parent_folder}/{parent}"} if parent else {}
            adv |= {"criteria": dict(crit), "requirements": [[c] for c in crit] if isinstance(crit, AllOf) else [list(crit)],
                    "display": display}
            quests.append([f"mechanical:{folder}/{aid}",
                           {n: criterion_spec(tab, aid, n, c) for n, c in crit.items()} if len(crit) > 1 else {}])
            (out_root / folder / f"{aid}.json").write_text(json.dumps(adv, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
        chapters.append({"id": tab, "quests": quests})
        count[tab] = len(rows)
    QUESTS.write_text(json.dumps({"chapters": chapters}, separators=(",", ":")), encoding="utf-8")

    # hide the vanilla tabs (keep recipes/**)
    hidden = 0
    for name in sorted(JAR_NAMES):
        parts = name.split("/")
        if len(parts) == 5 and parts[:3] == ["data", "minecraft", "advancement"] and parts[3] in VANILLA_TABS \
                and name.endswith(".json"):
            p = D / "minecraft/advancement" / parts[3] / parts[4]
            p.parent.mkdir(parents=True, exist_ok=True)
            p.write_text(json.dumps({"neoforge:conditions": [{"type": "neoforge:never"}]}, indent=2) + "\n")
            hidden += 1
    assert hidden > 100, hidden

    old = json.loads(LANG.read_text(encoding="utf-8"))
    lang |= {"quests.mechanical.criterion." + k: v for k, v in CODE_CRITERIA.items()}
    lang |= {"gui.mechanical.quests." + k: v for k, v in QUEST_UI.items()}
    old = {k: v for k, v in old.items()
           if not k.startswith(("advancements.mechanical.", "quests.mechanical.", "gui.mechanical.quests."))} | lang
    LANG.write_text(json.dumps(old, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(f"advancements: {count} ({sum(count.values())}), vanilla hidden: {hidden}")


if __name__ == "__main__":
    build()
