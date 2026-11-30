"""Bronze Lantern (caves-upgrade plan phase 1, Air.java; Bronze.BRONZE_LANTERN): an OilLampBlock in vanilla's lantern
shape that copes with bad air down to y -80. Models (lit / unlit on vanilla's template_lantern), blockstate, item (shows
the flame when the carried lantern is lit), loot that keeps fuel and flame, the recipe, the pickaxe tag and lang.
Textures: standalone gen_bronze_lantern_textures.py. Run after gen_stone_crafts: python scripts/gen_bronze_lantern.py"""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent / "src/main/resources"
A, D = ROOT / "assets/mechanical", ROOT / "data"
M = "mechanical:"


def w(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


def r(path):
    return json.loads(path.read_text(encoding="utf-8"))


for model, tex in (("bronze_lantern", "bronze_lantern"), ("bronze_lantern_unlit", "bronze_lantern_unlit")):
    w(A / f"models/block/{model}.json", {"parent": "minecraft:block/template_lantern", "textures": {"lantern": M + "block/" + tex}})
    w(A / f"models/item/{model}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": M + "item/" + tex}})
w(A / "blockstates/bronze_lantern.json", {"variants": {f"fuel={f},lit={str(lit).lower()}":
    {"model": M + "block/" + ("bronze_lantern" if lit and f > 0 else "bronze_lantern_unlit")} for f in range(5) for lit in (False, True)}})
w(A / "items/bronze_lantern.json", {"model": {"type": "minecraft:select", "property": "minecraft:block_state", "block_state_property": "lit",
    "cases": [{"when": "true", "model": {"type": "minecraft:model", "model": M + "item/bronze_lantern"}}],
    "fallback": {"type": "minecraft:model", "model": M + "item/bronze_lantern_unlit"}}})
w(D / "mechanical/loot_table/blocks/bronze_lantern.json", {"type": "minecraft:block", "pools": [{"rolls": 1,
    "condition": {"type": "minecraft:survives_explosion"}, "entries": [{"type": "minecraft:item", "name": M + "bronze_lantern",
        "modifier": [{"type": "minecraft:copy_state", "block": M + "bronze_lantern", "properties": ["fuel", "lit"]}]}]}],
    "random_sequence": "mechanical:blocks/bronze_lantern"})
w(D / "mechanical/recipe/bronze_lantern.json", {"type": "minecraft:crafting_shaped", "category": "building",
    "pattern": [" N ", "BWB", " B "], "key": {"N": M + "bronze_nugget", "B": M + "bronze_ingot", "W": M + "plant_fibre"},
    "result": {"id": M + "bronze_lantern"}})
tag = D / "minecraft/tags/block/mineable/pickaxe.json"
t = r(tag)
if M + "bronze_lantern" not in t["values"]:
    t["values"].append(M + "bronze_lantern")
    w(tag, t)
lang_path = A / "lang/en_us.json"
lang = r(lang_path)
lang["block.mechanical.bronze_lantern"] = "Bronze Lantern"
lang_path.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
print("bronze lantern ok")
