"""Glowing Marsh blocks (Java: worldgen/fun/GlowingMarsh.java): models, blockstates, items, loot, tags, particle and lang.
The biome itself is scripts/fun/glowing_marsh.py; textures come from gen_fun_glowing_marsh_textures.py.
Run after gen_world_biomes.py: python scripts/gen_fun_glowing_marsh.py"""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent / "src/main/resources"
A, D = ROOT / "assets/mechanical", ROOT / "data"
M, S = "minecraft:", "mechanical:"


def w(path, obj, ascii=False):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2, ensure_ascii=ascii) + "\n", encoding="utf-8")


def read(path, default):
    return json.loads(path.read_text(encoding="utf-8")) if path.exists() else default


def tag(path, *values):
    t = read(path, {"values": []})
    for v in values:
        if v not in t["values"]:
            t["values"].append(v)
    w(path, t)


def block(name, model, item_model=None):
    w(A / f"blockstates/{name}.json", {"variants": {"": {"model": S + f"block/{name}"}}})
    w(A / f"models/block/{name}.json", model)
    w(A / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": item_model or S + f"block/{name}"}})
    w(D / f"mechanical/loot_table/blocks/{name}.json", {"type": "minecraft:block", "pools": [{"rolls": 1,
        "condition": {"type": "minecraft:survives_explosion"}, "entries": [{"type": "minecraft:item", "name": S + name}]}],
        "random_sequence": f"mechanical:blocks/{name}"})


def flat_item(name, texture):
    w(A / f"models/item/{name}.json", {"parent": M + "item/generated", "textures": {"layer0": S + f"block/{texture}"}})
    return S + f"item/{name}"


SIDES = ("north", "south", "east", "west")

# the stem: a post 8 px thick
side = {"texture": "#side", "uv": [4, 0, 12, 16]}
end = {"texture": "#end", "uv": [4, 4, 12, 12]}
block("lantern_mushroom_stem", {"parent": M + "block/block", "textures": {
    "particle": S + "block/lantern_mushroom_stem", "side": S + "block/lantern_mushroom_stem", "end": S + "block/lantern_mushroom_stem_top"},
    "elements": [{"from": [4, 0, 4], "to": [12, 16, 12], "faces": {**{d: side for d in SIDES},
                  "up": {**end, "cullface": "up"}, "down": {**end, "cullface": "down"}}}]})

# the cap: violet flesh with a full-bright layer of spots a hair outside every face (like Rune Blackstone)
faces = {d: {"uv": [0, 0, 16, 16], "texture": "#all", "cullface": d} for d in SIDES + ("up", "down")}
block("lantern_mushroom_cap", {"parent": M + "block/block", "textures": {
    "particle": S + "block/lantern_mushroom_cap", "all": S + "block/lantern_mushroom_cap", "glow": S + "block/lantern_mushroom_cap_glow"},
    "elements": [{"from": [0, 0, 0], "to": [16, 16, 16], "faces": faces},
                 {"from": [-0.01, -0.01, -0.01], "to": [16.01, 16.01, 16.01], "light_emission": 15, "shade": False,
                  "faces": {d: {**f, "texture": "#glow"} for d, f in faces.items()}}]})


def cross(layers):
    """Two diagonal planes per (texture, extra element fields, tint) layer."""
    elements = []
    for tex, extra, tinted in layers:
        face = {"uv": [0, 0, 16, 16], "texture": tex, **({"tintindex": 0} if tinted else {})}
        for lo, hi, faces_ in (([0.8, 0, 8], [15.2, 16, 8], ("north", "south")), ([8, 0, 0.8], [8, 16, 15.2], ("west", "east"))):
            elements.append({"from": lo, "to": hi, "rotation": {"origin": [8, 8, 8], "axis": "y", "angle": 45, "rescale": True},
                             "shade": False, "faces": {d: face for d in faces_}, **extra})
    return elements


GLOW = {"light_emission": 15}
for name, texture in (("lantern_gills", "lantern_gills"), ("marsh_glowcap", "marsh_glowcap")):
    block(name, {"ambientocclusion": False, "textures": {"particle": S + f"block/{texture}", "cross": S + f"block/{texture}"},
                 "elements": cross([("#cross", GLOW, False)])}, flat_item(name, texture))
# Glow Sedge: the blades follow the season (grass tint), the seed tips glow their own colour
block("glow_sedge", {"ambientocclusion": False, "textures": {"particle": S + "block/glow_sedge", "grass": S + "block/glow_sedge",
                     "tips": S + "block/glow_sedge_tips"}, "elements": cross([("#grass", {}, True), ("#tips", GLOW, False)])},
      flat_item("glow_sedge", "glow_sedge_item"))

w(A / "particles/will_o_wisp.json", {"textures": [S + "will_o_wisp"]})

NAMES = {"lantern_mushroom_stem": "Lantern Mushroom Stem", "lantern_mushroom_cap": "Lantern Mushroom Cap", "lantern_gills": "Lantern Gills",
         "marsh_glowcap": "Marsh Glowcap", "glow_sedge": "Glow Sedge"}
TAGS = D / "minecraft/tags/block"
tag(TAGS / "mineable/axe.json", S + "lantern_mushroom_stem", S + "lantern_mushroom_cap")
tag(TAGS / "replaceable_by_trees.json", S + "marsh_glowcap", S + "glow_sedge")
tag(D / "mechanical/tags/item/compostable.json", *[S + n for n in ("lantern_gills", "marsh_glowcap", "glow_sedge")])
# the swamp sounds (client.BiomeAmbience) and whatever else asks for swamps
tag(D / "c/tags/worldgen/biome/is_swamp.json", S + "glowing_marsh")

lang = read(A / "lang/en_us.json", {})
lang.update({f"block.mechanical.{k}": v for k, v in NAMES.items()})
w(A / "lang/en_us.json", lang, ascii=True)
print("glowing marsh ok")
