"""Data for the deep folk (caves-upgrade phase 4b; Java com.mechanical.deepfolk, worldgen DwarfHall / SurtLair):

- lang: Dwarf, Muspel, Surt, their spawn eggs, Muspel Ember, Shard of Surt's Sword, the dwarf's refusal
- item models (flat) for the ember, the shard and the eggs
- loot: entities/muspel (1-2 Muspel Embers), entities/surt (the shard, embers, gold), entities/dwarf (a few coins and raw
  iron), chests/dwarf_hall (the dwarves' stores) and chests/surt_hoard (the hoard beside the throne)
- worldgen: the dwarf hall (rare, in the Deep Rock band, every overworld biome: the feature checks depth and solid rock) and
  Surt's lair (every chunk of the Underworld's nether biomes tries; only its region's one chosen chunk builds), both in the
  last decoration step so nothing grows over them
- spawns: Muspels in the five nether biomes (they only exist below y -80; DeepFolk keeps them below -96)
- recipe: Muspel Ember over two sticks -> 8 Torches

Generator order: after gen_deep.py (anywhere before gen_block_items, gen_unlocks and gen_advancements).
Models, skins and icons: scripts/gen_deep_folk_textures.py (standalone). Run: python scripts/gen_deep_folk.py
"""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent / "src/main/resources"
A, D = ROOT / "assets/mechanical", ROOT / "data"
M, MC = "mechanical:", "minecraft:"


def w(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


def merge(path, obj):
    old = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {}
    old.update(obj)
    path.write_text(json.dumps(old, indent=2) + "\n", encoding="utf-8")  # the lang file is kept ASCII-escaped


def flat_item(item):
    w(A / f"models/item/{item}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"mechanical:item/{item}"}})
    w(A / f"items/{item}.json", {"model": {"type": "minecraft:model", "model": f"mechanical:item/{item}"}})


def count(lo, hi):
    return {"type": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": lo, "max": hi}}


def entry(item, weight=1, lo=1, hi=1):
    ns, path = item.split(":")
    assert ns == "minecraft" or (A / f"items/{path}.json").exists(), f"unknown item {item}"
    e = {"type": "minecraft:item", "name": item, "weight": weight}
    if hi > 1 or lo != 1:
        e["modifier"] = [count(lo, hi)]
    return e


def loot(path, kind, pools):
    w(D / f"mechanical/loot_table/{path}.json", {"type": kind, "pools": pools, "random_sequence": M + path})


def pool(*entries, rolls=1):
    return {"rolls": rolls, "entries": list(entries)}


BEINGS = {"dwarf": "Dwarf", "muspel": "Muspel", "surt": "Surt"}
ITEMS = {"muspel_ember": "Muspel Ember", "surt_sword_shard": "Shard of Surt's Sword"}
lang = {f"entity.mechanical.{k}": v for k, v in BEINGS.items()}
lang.update({f"item.mechanical.{k}_spawn_egg": f"{v} Spawn Egg" for k, v in BEINGS.items()})
lang.update({f"item.mechanical.{k}": v for k, v in ITEMS.items()})
lang["chat.mechanical.dwarf.no_trade"] = "The dwarf glowers at you and keeps his goods."
for k in ITEMS:
    flat_item(k)
for k in BEINGS:
    flat_item(f"{k}_spawn_egg")

# ---- loot
loot("entities/muspel", "minecraft:entity", [
    {"rolls": 1, "entries": [{"type": "minecraft:item", "name": M + "muspel_ember", "modifier": [
        count(1, 2), {"type": "minecraft:enchanted_count_increase", "enchantment": "minecraft:looting",
                      "count": {"type": "minecraft:uniform", "min": 0, "max": 1}}]}]}])
loot("entities/surt", "minecraft:entity", [pool(entry(M + "surt_sword_shard")), pool(entry(M + "muspel_ember", 1, 6, 12)),
                                           pool(entry(M + "gold_coin", 1, 1, 3))])
loot("entities/dwarf", "minecraft:entity", [pool(entry(M + "copper_coin", 1, 2, 6)),
                                            {"rolls": 1, "condition": {"type": "minecraft:random_chance", "chance": 0.5},
                                             "entries": [entry(MC + "raw_iron", 1, 1, 3)]}])
loot("chests/dwarf_hall", "minecraft:chest", [
    pool(entry(MC + "raw_iron", 4, 2, 6), entry(MC + "raw_copper", 4, 3, 8), entry(M + "cassiterite", 3, 2, 5),
         entry(M + "raw_galena", 3, 2, 5), entry(MC + "raw_gold", 1, 1, 3), entry(MC + "coal", 4, 3, 8),
         entry(M + "copper_coin", 4, 3, 9), entry(M + "silver_coin", 2, 1, 2), entry(MC + "lantern", 2, 1, 2),
         entry(M + "wrought_iron_ingot", 2, 1, 2), entry(M + "iron_tool_rod", 1), entry(M + "deep_rock_bricks", 2, 4, 12),
         rolls={"type": "minecraft:uniform", "min": 3, "max": 6})])
loot("chests/surt_hoard", "minecraft:chest", [
    pool(entry(M + "muspel_ember", 1, 3, 6)),
    pool(entry(M + "gold_coin", 3, 1, 3), entry(MC + "gold_ingot", 4, 2, 5), entry(MC + "raw_gold", 3, 3, 6),
         entry(M + "silver_coin", 3, 3, 8), entry(MC + "gilded_blackstone", 2, 1, 3), entry(MC + "ancient_debris", 1),
         entry(MC + "magma_cream", 2, 1, 3), rolls={"type": "minecraft:uniform", "min": 3, "max": 5})])

# ---- worldgen: the dwarf hall in the band, the lair in the Underworld
w(D / "mechanical/worldgen/feature/dwarf_hall.json", {"type": M + "dwarf_hall"})
w(D / "mechanical/worldgen/placed_feature/dwarf_hall.json", {"feature": M + "dwarf_hall", "placement": [
    {"type": "minecraft:rarity_filter", "chance": 40},
    {"type": "minecraft:height_range", "height": {"type": "minecraft:uniform", "min_inclusive": {"absolute": -75},
                                                  "max_inclusive": {"absolute": -63}}},
    {"type": "minecraft:biome"}]})
w(D / "mechanical/neoforge/biome_modifier/add_dwarf_hall.json", {"type": "neoforge:add_features", "biomes": "#minecraft:is_overworld",
    "features": M + "dwarf_hall", "step": "top_layer_modification"})
w(D / "mechanical/worldgen/feature/surt_lair.json", {"type": M + "surt_lair"})
w(D / "mechanical/worldgen/placed_feature/surt_lair.json", {"feature": M + "surt_lair", "placement": [
    {"type": "minecraft:height_range", "height": {"type": "minecraft:constant", "value": {"absolute": -200}}},
    {"type": "minecraft:biome"}]})
w(D / "mechanical/neoforge/biome_modifier/add_surt_lair.json", {"type": "neoforge:add_features", "biomes": "#minecraft:is_nether",
    "features": M + "surt_lair", "step": "top_layer_modification"})

# ---- spawns: Muspels in the Underworld's halls
w(D / "mechanical/neoforge/biome_modifier/add_muspel.json", {"type": "neoforge:add_spawns", "biomes": "#minecraft:is_nether",
    "spawners": [{"type": M + "muspel", "weight": 40, "count": {"type": "minecraft:uniform", "min_inclusive": 1, "max_inclusive": 3}}]})

# ---- recipe: the cinder lights a bundle of torches
w(D / "mechanical/recipe/torch_from_muspel_ember.json", {"type": "minecraft:crafting_shaped", "category": "misc",
    "pattern": ["E", "S", "S"], "key": {"E": M + "muspel_ember", "S": MC + "stick"}, "result": {"id": MC + "torch", "count": 8}})

merge(A / "lang/en_us.json", lang)
print("deep folk ok")
