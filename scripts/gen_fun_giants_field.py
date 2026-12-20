"""Giants' Field data (docs/fun-biomes-plan.md step 6): Giant Bone, Rusted Iron and their mossy forms (worldgen/fun/
GiantsField.java), the chest loot with the three lore books, tags and lang. Textures: gen_fun_giants_field_textures.py.
Run after gen_world_biomes.py: python scripts/gen_fun_giants_field.py"""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent / "src/main/resources"
A, D = ROOT / "assets/mechanical", ROOT / "data"
M, S = "minecraft:", "mechanical:"
FACES = ("north", "south", "east", "west", "up", "down")


def w(path, obj, ascii=False):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2, ensure_ascii=ascii) + "\n", encoding="utf-8")


def read(path, default):
    return json.loads(path.read_text(encoding="utf-8")) if path.exists() else default


def tag(path, *values):
    t = read(path, {"values": []})
    t["values"] += [v for v in values if v not in t["values"]]
    w(path, t)


def cube(textures, overlay=False):
    """A cube (end on up/down, side elsewhere); overlay adds the moss on top, tinted with the grass colour."""
    def element(end, side, tint):
        return {"from": [0, 0, 0], "to": [16, 16, 16], "faces": {
            d: {"texture": end if d in ("up", "down") else side, "cullface": d, **({"tintindex": 0} if tint else {})} for d in FACES}}
    elements = [element("#end", "#side", False)] + ([element("#moss_top", "#moss", True)] if overlay else [])
    return {"parent": M + "block/block", "textures": {**textures, "particle": textures["side"]}, "elements": elements}


def block(name, side, end, moss, pillar):
    textures = {"side": S + f"block/{side}", "end": S + f"block/{end}"}
    if moss:
        textures.update(moss=S + "block/giant_moss", moss_top=S + "block/giant_moss_top")
    w(A / f"models/block/{name}.json", cube(textures, moss))
    model = S + f"block/{name}"
    w(A / f"blockstates/{name}.json", {"variants": {
        "axis=y": {"model": model}, "axis=z": {"model": model, "x": 90}, "axis=x": {"model": model, "x": 90, "y": 90}}
        if pillar else {"": [{"model": model, **({"y": r} if r else {})} for r in (0, 90, 180, 270)]}})
    item = {"type": "minecraft:model", "model": model}
    if moss:
        item["tints"] = [{"type": "minecraft:grass", "temperature": 0.6, "downfall": 0.4}]
    w(A / f"items/{name}.json", {"model": item})
    w(D / f"mechanical/loot_table/blocks/{name}.json", {"type": "minecraft:block", "pools": [
        {"rolls": 1, "condition": {"type": "minecraft:survives_explosion"}, "entries": [{"type": "minecraft:item", "name": S + name}]}],
        "random_sequence": f"mechanical:blocks/{name}"})


block("giant_bone", "giant_bone", "giant_bone_top", False, True)
block("mossy_giant_bone", "giant_bone", "giant_bone_top", True, True)
block("rusted_iron", "rusted_iron", "rusted_iron", False, False)
block("overgrown_rusted_iron", "rusted_iron", "rusted_iron", True, False)
tag(D / "minecraft/tags/block/mineable/pickaxe.json", *(S + n for n in ("giant_bone", "mossy_giant_bone", "rusted_iron", "overgrown_rusted_iron")))

# ---------------------------------------------------------------- loot and lore
count = lambda lo, hi: {"type": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": lo, "max": hi}}
item = lambda name, weight=1, *mods: {"type": "minecraft:item", "name": name, "weight": weight, **({"modifier": list(mods)} if mods else {})}


def book(title, author, *pages):
    return item(M + "written_book", 1, {"type": "minecraft:set_components", "components": {
        "minecraft:written_book_content": {"title": title, "author": author, "pages": list(pages)}}})


BOOKS = [
    book("The Field", "A shepherd of the downs",
         "My grandmother said the hills here are not hills. Walk far enough and you find ribs a cart could pass under.",
         "She said two kinds of giant met on this field. Why, nobody remembers. She thought that by the end they did not either.",
         "The sheep graze between the bones and do not mind. I still do not sleep out here."),
    book("Of the Raised Stones", "Unsigned",
         "When the fighting was done, those still standing raised one stone for each of their captains.",
         "Seven stones. They say there were nine captains. Two were never mourned.",
         "Leave something on the low table if you take something from it. Or do not, and see how you sleep."),
    book("Rust", "A smith from the south",
         "I came for the iron. A single sword here would shoe every horse in the kingdom.",
         "It will not forge. The rust goes clean through, and the metal under my hammer rings like a bell for a funeral.",
         "I have left my tongs beside the great axe. Whoever finds them may keep them. I am going home."),
]
w(D / "mechanical/loot_table/chests/giants_field.json", {"type": "minecraft:chest", "pools": [
    {"rolls": {"type": "minecraft:uniform", "min": 3, "max": 6}, "entries": [
        item(M + "bone", 10, count(2, 6)), item(M + "bone_meal", 6, count(3, 8)), item(M + "leather", 4, count(1, 3)),
        item(S + "bronze_ingot", 6, count(1, 3)), item(S + "bronze_arrow", 4, count(4, 10)), item(M + "gold_nugget", 5, count(3, 9)),
        item(M + "gold_ingot", 2, count(1, 2)), item(M + "emerald", 1)]},
    {"rolls": 1, "entries": [item(S + "bronze_spear", 2), item(S + "bronze_axe", 2), item(S + "bronze_helmet", 2),
                             item(M + "golden_apple", 1), {"type": "minecraft:empty", "weight": 4}]},
    {"rolls": 1, "entries": BOOKS}],
    "random_sequence": "mechanical:chests/giants_field"})

lang = read(A / "lang/en_us.json", {})
lang.update({"block.mechanical.giant_bone": "Giant Bone", "block.mechanical.mossy_giant_bone": "Mossy Giant Bone",
             "block.mechanical.rusted_iron": "Rusted Iron", "block.mechanical.overgrown_rusted_iron": "Overgrown Rusted Iron"})
w(A / "lang/en_us.json", lang, ascii=True)
print("giants field ok")
