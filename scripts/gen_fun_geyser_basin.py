"""Geyser Basin blocks (worldgen/fun/GeyserBasin.java): models, blockstates, items, loot, pickaxe tag and lang.
Textures: gen_fun_geyser_basin_textures.py. Run after gen_world_biomes.py: python scripts/gen_fun_geyser_basin.py"""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent / "src/main/resources"
A, D = ROOT / "assets/mechanical", ROOT / "data"
M, S = "minecraft:", "mechanical:"
NAMES = {"sinter": "Sinter", "yellow_sinter": "Yellow Sinter", "orange_sinter": "Orange Sinter", "rust_sinter": "Rust Sinter",
         "green_sinter": "Green Sinter", "blue_sinter": "Blue Sinter", "geyser_vent": "Geyser Vent"}


def w(path, obj, ascii=False):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2, ensure_ascii=ascii) + "\n", encoding="utf-8")


def read(path, default):
    return json.loads(path.read_text(encoding="utf-8")) if path.exists() else default


for name in NAMES:
    if name == "geyser_vent":
        w(A / f"models/block/{name}.json", {"parent": M + "block/cube_bottom_top",
          "textures": {"top": S + "block/geyser_vent_top", "side": S + "block/geyser_vent_side", "bottom": S + "block/sinter"}})
        w(A / f"blockstates/{name}.json", {"variants": {"": {"model": S + f"block/{name}"}}})
    else:  # three looks, turned at random, so the flats never tile
        variants = [name, name + "_2", name + "_3"]
        for v in variants:
            w(A / f"models/block/{v}.json", {"parent": M + "block/cube_all", "textures": {"all": S + f"block/{v}"}})
        w(A / f"blockstates/{name}.json", {"variants": {"": [{"model": S + f"block/{v}", **({"y": r} if r else {})}
                                                             for v in variants for r in (0, 90, 180, 270)]}})
    w(A / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": S + f"block/{name}"}})
    w(D / f"mechanical/loot_table/blocks/{name}.json", {"type": "minecraft:block", "pools": [{"rolls": 1,
      "condition": {"type": "minecraft:survives_explosion"}, "entries": [{"type": "minecraft:item", "name": S + name}]}],
      "random_sequence": f"mechanical:blocks/{name}"})

path = D / "minecraft/tags/block/mineable/pickaxe.json"
tag = read(path, {"values": []})
tag["values"] += [S + n for n in NAMES if S + n not in tag["values"]]
w(path, tag)

lang = read(A / "lang/en_us.json", {})
lang.update({f"block.mechanical.{n}": title for n, title in NAMES.items()})
w(A / "lang/en_us.json", lang, ascii=True)
print("geyser basin ok")
