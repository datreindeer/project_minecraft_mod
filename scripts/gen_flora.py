"""Flora phase 1 data (docs/flora-and-food-plan.md; Java: Flora, WildFlowerBlock, TallWildFlowerBlock, ThicketBushBlock,
worldgen/ThicketFeature): wild flowers (bloom / leaves models, item pictures, loot, worldgen patches), the magic Fern
Flower and Frost Lily, and the thorny thicket bushes (Blackthorn, Sea Buckthorn, Jujube: multipart models that join
to their neighbours and grow a top block, berries, loot, worldgen clumps), Cooked Elderberries, tags and lang.

Climate windows: each plant lists a range of biome base temperature (vanilla scale) and downfall; the biomes are worked
out here from every overworld land biome (vanilla's read from the patched jar, the mod's from their json), so a plant
lands only where its climate is. Specialists (ground or coast) list their biomes instead. The chosen biomes are printed.
Textures: the standalone scripts/gen_flora_textures.py.

Generator order: ... gen_writing.py, gen_flora.py, gen_winter_plants.py (tints the flowers' models) ...
Run: python scripts/gen_flora.py"""
import glob
import json
import zipfile
from pathlib import Path
from fruit_homes import HOMES
from flora_berries import cactus_models

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
A, D = RES / "assets/mechanical", RES / "data"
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


# ---------------------------------------------------------------- climate of every land biome
jar = zipfile.ZipFile(sorted(glob.glob(str(ROOT / "build/moddev/artifacts/minecraft-patched-*-merged.jar")))[0])
NOT_LAND = ("ocean", "river", "caves", "deep_dark", "mushroom", "peaks", "ice_spikes", "beach")
CLIMATE = {}
for b in json.loads(jar.read("data/minecraft/tags/worldgen/biome/is_overworld.json"))["values"]:
    if any(n in b for n in NOT_LAND):
        continue
    j = json.loads(jar.read(f"data/minecraft/worldgen/biome/{b.split(':')[1]}.json"))
    CLIMATE[b] = (j["temperature"], j["downfall"])
MOD_SURFACE = ["deciduous_forest", "hazel_meadow", "willow_fen", "pine_heath", "chalk_downs", "peat_bog", "slate_highlands",
               "soapstone_valley", "limestone_karst", "marble_gorge", "ochre_badlands", "basalt_coast", "shingle_beach", "reed_delta",
               "glacial_moraine", "gypsum_flats", "mammoth_steppe"]  # not the Scorched Barrens: burnt ground, its own plants
for b in MOD_SURFACE:
    j = read(D / f"mechanical/worldgen/biome/{b}.json", None)
    CLIMATE[S + b] = (j["temperature"], j["downfall"])


def climate(tmin, tmax, dmin=0.0, dmax=1.0, minus=()):
    return sorted(b for b, (t, d) in CLIMATE.items() if tmin <= t <= tmax and dmin <= d <= dmax and b.split(":")[1] not in minus)


def homes(name, tmin, tmax, dmin, dmax):
    """HOMES[name], checked against the plant's climate window."""
    off = set(HOMES[name]) - set(climate(tmin, tmax, dmin, dmax))
    assert not off, f"{name}: outside its climate window: {sorted(off)}"
    return HOMES[name]


# ---------------------------------------------------------------- placement
def ground(dry):
    tags = ["minecraft:substrate_overworld"] + (["minecraft:sand", "minecraft:supports_dry_vegetation"] if dry else [])
    preds = [{"type": "minecraft:matching_block_tag", "tag": t, "offset": [0, -1, 0]} for t in tags]
    if dry:  # Flora.dryGround: gravel and shingle too
        preds.append({"type": "minecraft:matching_blocks", "blocks": [M + "gravel", S + "beach_pebbles"], "offset": [0, -1, 0]})
    return {"type": "minecraft:any_of", "predicates": preds}


tri = lambda m: {"type": "minecraft:trapezoid", "min": -m, "max": m, "plateau": 0}


def patch(name, state, biomes, rarity, count, spread, dry):
    """A patch of a plant: as the forage patches in gen_data.py, on natural ground (sand and terracotta too for dry kinds)."""
    w(D / f"mechanical/worldgen/feature/{name}.json", {"type": "minecraft:simple_block", "to_place": state})
    placement = [{"type": "minecraft:rarity_filter", "chance": rarity}, {"type": "minecraft:in_square"},
                 {"type": "minecraft:count", "count": count}]
    if spread:
        placement.append({"type": "minecraft:offset", "x": tri(spread), "y": 0, "z": tri(spread)})
    placement += [{"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING_NO_LEAVES"}, {"type": "minecraft:biome"},
                  {"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:all_of", "predicates": [
                      {"type": "minecraft:replaceable"}, ground(dry)]}}]
    w(D / f"mechanical/worldgen/placed_feature/{name}.json", {"feature": S + name, "placement": placement})
    w(D / f"mechanical/neoforge/biome_modifier/add_{name}.json", {"type": "neoforge:add_features", "biomes": biomes,
                                                                   "features": S + name, "step": "vegetal_decoration"})


lang = read(A / "lang/en_us.json", {})
TAGS_B, TAGS_I = D / "minecraft/tags/block", D / "minecraft/tags/item"

# ---------------------------------------------------------------- flowers
FORESTS = [M + b for b in ("forest", "birch_forest", "old_growth_birch_forest", "dark_forest", "flower_forest", "old_growth_pine_taiga",
                           "old_growth_spruce_taiga", "dappled_forest")] + [S + "deciduous_forest"]
# name: English, tall, dry ground, blooms in spring (worldgen state), biomes, (rarity, tries, spread)
FLOWERS = {
    "pasque_flower": ("Pasque Flower", False, False, True, climate(0.25, 0.8, 0.0, 0.5, minus=("shingle_beach",)), (3, 12, 4)),
    "harebell": ("Harebell", False, False, False, climate(0.1, 0.75, 0.3, 0.7), (3, 12, 4)),
    "lady_slipper": ("Lady's Slipper", False, False, True, [S + "limestone_karst", S + "chalk_downs"], (5, 8, 3)),
    "sea_thrift": ("Sea Thrift", False, True, True, [S + "shingle_beach", S + "basalt_coast", M + "stony_shore", M + "beach"], (2, 14, 4)),
    "mountain_avens": ("Mountain Avens", False, False, False, climate(-0.5, 0.4, 0.2, 0.7), (3, 12, 4)),
    "edelweiss": ("Edelweiss", False, False, False, [S + "slate_highlands", S + "mammoth_steppe", M + "windswept_hills",
                                                     M + "windswept_gravelly_hills"], (5, 8, 3)),
    "sand_verbena": ("Sand Verbena", False, True, True, [M + "desert", S + "gypsum_flats", M + "badlands", M + "eroded_badlands",
                                                         S + "ochre_badlands"], (4, 10, 4)),
    "desert_marigold": ("Desert Marigold", False, True, True, climate(1.0, 2.0, 0.0, 0.2), (3, 10, 4)),
    "great_mullein": ("Great Mullein", True, True, False, climate(0.3, 1.2, 0.0, 0.5, minus=("shingle_beach",)), (5, 6, 5)),
    "desert_candle": ("Desert Candle", True, True, True, climate(0.3, 2.0, 0.0, 0.1), (5, 6, 4)),
    # phase 2
    "foxglove": ("Foxglove", True, False, False, climate(0.5, 0.8, 0.5, 0.9, minus=("pale_garden", "cherry_grove", "willow_fen", "reed_delta", "swamp", "mangrove_swamp")),
                 (5, 8, 4)),
    "yellow_adonis": ("Yellow Adonis", False, False, True, climate(0.3, 0.9, 0.0, 0.45, minus=("shingle_beach",)), (4, 10, 4)),
    "bog_asphodel": ("Bog Asphodel", False, False, False, [S + "peat_bog"], (2, 16, 5)),
    "marsh_marigold": ("Marsh Marigold", False, False, True, [S + "willow_fen", S + "reed_delta", M + "swamp"], (3, 12, 4)),
    "wood_anemone": ("Wood Anemone", False, False, True, [S + "deciduous_forest", M + "forest", M + "birch_forest", M + "old_growth_birch_forest",
                                                          M + "flower_forest", M + "dappled_forest"], (4, 28, 5)),  # spring carpets
    "bluebells": ("Bluebells", False, False, True, [S + "deciduous_forest", M + "forest", M + "dark_forest"], (5, 28, 5)),
    "purple_saxifrage": ("Purple Saxifrage", False, False, True, [S + "slate_highlands", S + "glacial_moraine", M + "windswept_hills",
                                                                  M + "windswept_gravelly_hills", M + "stony_shore"], (3, 10, 3)),
    "purple_loosestrife": ("Purple Loosestrife", True, False, False, [S + "reed_delta", S + "willow_fen", M + "swamp", M + "river"], (3, 10, 4)),
    "spiny_thrift": ("Spiny Thrift", False, True, True, [S + "gypsum_flats", S + "ochre_badlands", S + "marble_gorge"], (4, 8, 4)),
    "cats_foot": ("Cat's Foot", False, False, False, [S + "pine_heath", S + "slate_highlands", M + "meadow"], (3, 10, 3)),
}
MAGIC = {
    "fern_flower": ("Fern Flower", FORESTS, (400, 1, 0)),
    "frost_lily": ("Frost Lily", [S + "slate_highlands", S + "glacial_moraine", M + "snowy_plains", M + "snowy_taiga", M + "grove",
                                  M + "snowy_slopes"], (250, 2, 2)),
    # phase 3: glow only at night (the lily) or on full-moon nights (moonwort)
    "will_o_wisp_lily": ("Will-o'-Wisp Lily", [S + "peat_bog"], (60, 2, 3)),
    "moonwort": ("Moonwort", [S + "limestone_karst"], (90, 2, 2)),
}


def cross(name, tex):
    w(A / f"models/block/{name}.json", {"parent": M + "block/cross", "textures": {"cross": S + f"block/{tex}"}})


def flat_item(name, tex):
    w(A / f"models/item/{name}.json", {"parent": M + "item/generated", "textures": {"layer0": S + f"block/{tex}"}})
    w(A / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": S + f"item/{name}"}})


for name, (en, tall, dry, spring, biomes, (rarity, tries, spread)) in FLOWERS.items():
    if tall:
        for half in ("bottom", "top"):
            cross(f"{name}_{half}", f"{name}_{half}")
            cross(f"{name}_{half}_leaves", f"{name}_{half}_leaves")
        w(A / f"blockstates/{name}.json", {"variants": {
            f"blooming={b},half={h}": {"model": S + f"block/{name}_{'bottom' if h == 'lower' else 'top'}{'' if b == 'true' else '_leaves'}"}
            for b in ("true", "false") for h in ("lower", "upper")}})
        flat_item(name, f"{name}_top")
        loot = {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": S + name,
            "condition": {"type": "minecraft:match_block", "blocks": S + name, "state": {"half": "lower"}}}],
            "condition": {"type": "minecraft:survives_explosion"}}], "random_sequence": f"mechanical:blocks/{name}"}
    else:
        cross(name, name)
        cross(f"{name}_leaves", f"{name}_leaves")
        w(A / f"blockstates/{name}.json", {"variants": {"blooming=true": {"model": S + f"block/{name}"},
                                                         "blooming=false": {"model": S + f"block/{name}_leaves"}}})
        flat_item(name, name)
        loot = {"type": "minecraft:block", "pools": [{"rolls": 1, "condition": {"type": "minecraft:survives_explosion"},
                                                      "entries": [{"type": "minecraft:item", "name": S + name}]}],
                "random_sequence": f"mechanical:blocks/{name}"}
    w(D / f"mechanical/loot_table/blocks/{name}.json", loot)
    lang[f"block.mechanical.{name}"] = en
    patch(name, {"id": S + name, "properties": {"blooming": str(spring).lower()}}, biomes, rarity, tries, spread, dry)
    tag(TAGS_B / "flowers.json", S + name)
    tag(TAGS_I / "flowers.json", S + name)
    tag(TAGS_B / "replaceable_by_trees.json", S + name)
    tag(D / "mechanical/tags/item/compostable.json", S + name)
    print(f"{name}: {', '.join(b.split(':')[1] for b in biomes)}")

def glow_cross(name):
    """The plant as a cross, and its blossom again on top, drawn full-bright (light_emission) so it shines in the dark."""
    def planes(tex, light):
        out = []
        for f, t, faces in (([0.8, 0, 8], [15.2, 16, 8], ("north", "south")), ([8, 0, 0.8], [8, 16, 15.2], ("east", "west"))):
            e = {"from": f, "to": t, "shade": False, "rotation": {"origin": [8, 8, 8], "axis": "y", "angle": 45, "rescale": True},
                 "faces": {d: {"uv": [0, 0, 16, 16], "texture": tex} for d in faces}}
            if light:
                e["light_emission"] = 15
            out.append(e)
        return out
    w(A / f"models/block/{name}.json", {"ambientocclusion": False, "textures": {"particle": S + f"block/{name}", "cross": S + f"block/{name}",
                                                                              "glow": S + f"block/{name}_glow"},
                                        "elements": planes("#cross", False) + planes("#glow", True)})


def fern_flower_models():
    """Fern Flower: a rosette of eight arching fronds (four leaning out, four upright on the diagonals), a slim stalk, and in
    bloom one five-petalled flower on top (seen from above, its cup from the side), drawn full-bright; out of bloom the
    stalk ends in a curled bud."""
    def plane(f, t, axis_faces, uv, tex, rot=None, light=False):
        e = {"from": f, "to": t, "shade": False, "faces": {d: {"uv": uv, "texture": tex} for d in axis_faces}}
        if rot:
            e["rotation"] = rot
        if light:
            e["light_emission"] = 15
        return e
    NS, EW = ("north", "south"), ("east", "west")
    fronds = [
        plane([8, 0, 8], [18, 13, 8], NS, [0, 0, 16, 16], "#frond", {"origin": [8, 0, 8], "axis": "z", "angle": -22.5}),
        plane([-2, 0, 8], [8, 13, 8], NS, [16, 0, 0, 16], "#frond", {"origin": [8, 0, 8], "axis": "z", "angle": 22.5}),
        plane([8, 0, 8], [8, 13, 18], EW, [16, 0, 0, 16], "#frond", {"origin": [8, 0, 8], "axis": "x", "angle": 22.5}),
        plane([8, 0, -2], [8, 13, 8], EW, [0, 0, 16, 16], "#frond", {"origin": [8, 0, 8], "axis": "x", "angle": -22.5}),
        plane([8, 0, 8], [15, 9, 8], NS, [0, 0, 16, 16], "#frond", {"origin": [8, 0, 8], "axis": "y", "angle": 45}),
        plane([1, 0, 8], [8, 9, 8], NS, [16, 0, 0, 16], "#frond", {"origin": [8, 0, 8], "axis": "y", "angle": 45}),
        plane([8, 0, 8], [15, 9, 8], NS, [0, 0, 16, 16], "#frond", {"origin": [8, 0, 8], "axis": "y", "angle": -45}),
        plane([1, 0, 8], [8, 9, 8], NS, [16, 0, 0, 16], "#frond", {"origin": [8, 0, 8], "axis": "y", "angle": -45}),
    ]
    stalk = [plane([4, 0, 8], [12, 10, 8], NS, [4, 6, 12, 16], "#stalk", {"origin": [8, 8, 8], "axis": "y", "angle": a}) for a in (45, -45)]
    flower = [{"from": [4, 10.5, 4], "to": [12, 10.5, 12], "shade": False, "light_emission": 15,
               "faces": {"up": {"uv": [4, 4, 12, 12], "texture": "#top"}, "down": {"uv": [4, 4, 12, 12], "texture": "#top"}}}]
    flower += [plane([4, 6, 8], [12, 12, 8], NS, [4, 10, 12, 16], "#side", {"origin": [8, 8, 8], "axis": "y", "angle": a}, True)
               for a in (45, -45)]
    bud = [plane([4, 0, 8], [12, 10, 8], NS, [4, 6, 12, 16], "#bud", {"origin": [8, 8, 8], "axis": "y", "angle": a}) for a in (45, -45)]
    T = {"particle": S + "block/fern_flower_frond", "frond": S + "block/fern_flower_frond", "stalk": S + "block/fern_flower_stalk",
         "top": S + "block/fern_flower_top", "side": S + "block/fern_flower_side", "bud": S + "block/fern_flower_bud"}
    w(A / "models/block/fern_flower.json", {"ambientocclusion": False, "textures": T, "elements": fronds + stalk + flower})
    w(A / "models/block/fern_flower_leaves.json", {"ambientocclusion": False, "textures": T, "elements": fronds + bud})


for name, (en, biomes, (rarity, tries, spread)) in MAGIC.items():
    if name == "fern_flower":
        fern_flower_models()
    else:
        glow_cross(name)
        cross(f"{name}_leaves", f"{name}_leaves")
    w(A / f"blockstates/{name}.json", {"variants": {"blooming=true": {"model": S + f"block/{name}"},
                                                     "blooming=false": {"model": S + f"block/{name}_leaves"}}})
    flat_item(name, name)
    # only picked in bloom does it give itself; out of bloom the fern gives a little fibre, the lily nothing
    entries = [{"type": "minecraft:item", "name": S + name, "condition": {"type": "minecraft:match_block", "blocks": S + name,
                                                                          "state": {"blooming": "true"}}}]
    if name == "fern_flower":
        entries.append({"type": "minecraft:item", "name": S + "plant_fibre"})
    w(D / f"mechanical/loot_table/blocks/{name}.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [
        {"type": "minecraft:alternatives", "children": entries}]}], "random_sequence": f"mechanical:blocks/{name}"})
    lang[f"block.mechanical.{name}"] = en
    patch(name, {"id": S + name, "properties": {"blooming": "false"}}, biomes, rarity, tries, spread, False)
    print(f"{name}: {', '.join(b.split(':')[1] for b in biomes)}")

# ---------------------------------------------------------------- thicket bushes
# name: English, berries id, berries English, (temp min, max, downfall min, max) = Flora.THICKET_KINDS, worldgen rarity
THICKETS = {
    "blackthorn": ("Blackthorn", "sloes", "Sloes", (0.5, 0.9, 0.3, 0.8), 9),
    "sea_buckthorn": ("Sea Buckthorn", "sea_buckthorn_berries", "Sea Buckthorn Berries", (0.0, 0.5, 0.0, 0.6), 6),
    "jujube": ("Jujube", "jujubes", "Jujubes", (1.0, 2.0, 0.0, 0.5), 6),
    # phase 2 (Flora.THICKET_KINDS; low ones are mats/mounds)
    "rosehip": ("Dog Rose", "rosehips", "Rosehips", (0.4, 0.8, 0.3, 0.6), 7),
    "crowberry": ("Crowberry", "crowberries", "Crowberries", (-0.5, 0.4, 0.3, 0.9), 5),
    "bearberry": ("Bearberry", "bearberries", "Bearberries", (0.15, 0.45, 0.1, 0.6), 5),
    "barberry": ("Barberry", "barberries", "Barberries", (0.6, 1.3, 0.0, 0.5), 7),
    "caper": ("Caper Bush", "capers", "Capers", (1.0, 1.6, 0.0, 0.3), 3),
    "red_currant": ("Red Currant", "red_currants", "Red Currants", (0.6, 0.8, 0.8, 1.0), 8),
    "black_currant": ("Black Currant", "black_currants", "Black Currants", (0.25, 0.6, 0.8, 1.0), 7),
    # flora 4 (berries): the pale currant of damp woods, the thorny gooseberry of woodland edges, the bog's cranberry mat
    "white_currant": ("White Currant", "white_currants", "White Currants", (0.5, 0.75, 0.75, 1.0), 10),
    "gooseberry": ("Gooseberry", "gooseberries", "Gooseberries", (0.4, 0.8, 0.4, 0.8), 9),
    "cranberry": ("Cranberry", "cranberries", "Cranberries", (0.0, 0.45, 0.8, 1.0), 3),
    # the second round (docs/fruit-visuals-plan.md; scripts/flora_berries.py)
    "hawthorn": ("Hawthorn", "haws", "Haws", (0.5, 0.8, 0.4, 0.9), 8),
    "saskatoon": ("Saskatoon", "saskatoon_berries", "Saskatoon Berries", (0.25, 0.6, 0.1, 0.8), 7),
    "aronia": ("Aronia", "aronia_berries", "Aronia Berries", (0.25, 0.65, 0.6, 1.0), 6),
    "honeyberry": ("Honeyberry", "honeyberries", "Honeyberries", (0.0, 0.35, 0.3, 0.9), 7),
    "salmonberry": ("Salmonberry", "salmonberries", "Salmonberries", (0.2, 0.5, 0.6, 1.0), 6),
    "dewberry": ("Dewberry", "dewberries", "Dewberries", (0.25, 0.8, 0.4, 0.9), 7),
    "goji": ("Goji", "goji_berries", "Goji Berries", (1.0, 2.0, 0.0, 0.3), 7),
    "mahonia": ("Mahonia", "mahonia_berries", "Mahonia Berries", (0.2, 0.6, 0.3, 0.7), 7),
    "prickly_pear": ("Prickly Pear", "prickly_pears", "Prickly Pears", (1.0, 2.0, 0.0, 0.1), 9),
    "deadly_nightshade": ("Deadly Nightshade", "nightshade_berries", "Deadly Nightshade Berries", (0.55, 0.75, 0.3, 0.85), 9),
    "snowberry": ("Snowberry", "snowberries", "Snowberries", (0.4, 0.65, 0.5, 0.7), 8),
}
LOW = {"crowberry", "bearberry", "caper", "cranberry", "dewberry"}
POISONOUS = {"deadly_nightshade", "snowberry"}  # Flora.THICKET_KINDS: never dried, never bait, tribes leave them
LOOKS = ["stage0", "stage1", "stage2", "stage3", "bare", "bare_ripe"]
LOOK_WHEN = {"stage0": {"leafless": "false", "age": "0"}, "stage1": {"leafless": "false", "age": "1"},
             "stage2": {"leafless": "false", "age": "2"}, "stage3": {"leafless": "false", "age": "3"},
             "bare": {"leafless": "true", "age": "0|1|2"}, "bare_ripe": {"leafless": "true", "age": "3"}}


def face(u0, v0, u1, v1, tex="#leaves"):
    return {"uv": [u0, v0, u1, v1], "texture": tex, "tintindex": 0}


def leaf_box(f, t, faces=("north", "south", "east", "west", "up"), tex="#leaves"):
    """A box of leaves; each face shows the part of the texture under it, so neighbouring boxes run on."""
    (x0, y0, z0), (x1, y1, z1) = f, t
    v0, v1 = max(0, 16 - y1), 16 - y0
    uv = {"north": (16 - x1, v0, 16 - x0, v1), "south": (x0, v0, x1, v1), "west": (z0, v0, z1, v1), "east": (16 - z1, v0, 16 - z0, v1),
          "up": (x0, z0, x1, z1), "down": (x0, 16 - z1, x1, 16 - z0)}
    return {"from": list(f), "to": list(t), "faces": {d: face(*uv[d], tex) for d in faces}}


def stems(x0, x1, top):
    """Two crossed planes of branches inside the leaves (as vanilla's cross)."""
    return [{"from": [x0, 0, 8], "to": [x1, top, 8], "shade": False,
             "rotation": {"origin": [8, 8, 8], "axis": "y", "angle": a, "rescale": True},
             "faces": {d: {"uv": [x0, max(0, 16 - top), x1, 16], "texture": "#stems", "tintindex": 0} for d in ("north", "south")}}
            for a in (45, -45)]


# A grown bush is put together from parts (multipart), so joined bushes are one mass of leaves out to the block edge.
# Seen from above the block is a centre square, four edge strips and four corners, G px wide. A joined side is only the top
# going on to the block edge (no face there: the neighbour carries on); a free side is the bush's outline in bands
# (inset from the edge, from y, to y): a narrow foot, a full body, a rounded shoulder. A second shell of dark leaves deeper
# in (#inner) keeps the gaps from showing daylight. No face has a uv: the game takes it from the position, and the
# blockstate's uvlock keeps it there when a part is turned, so the leaves run on over the block seam.
PROFILES = {  # shell bands, inner shell bands, G
    "lower": ([(3.0, 0, 3), (1.25, 3, 11.5), (3.0, 11.5, 14)], [(4.5, 0, 11)], 5.0),
    "upper": ([(2.5, -2, 4), (3.25, 4, 8), (5.0, 8, 10.5)], [(5.75, -2, 7.5)], 6.5),  # reaches down onto the lower half's top
    "low": ([(1.0, 0, 4), (2.75, 4, 6)], [(3.75, 0, 3.5)], 4.5),
}


def quad(face, f, t, tex="#leaves", **more):
    """One face of a box; uv only where the game's own would leave the texture (below y 0, the lower half's top rows)."""
    out = {"texture": tex, "tintindex": 0}
    if f[1] < 0 and face not in ("up", "down"):
        u = {"north": (16 - t[0], 16 - f[0]), "south": (f[0], t[0]), "west": (f[2], t[2]), "east": (16 - t[2], 16 - f[2])}[face]
        out["uv"] = [u[0], -t[1], u[1], -f[1]]
    return {"from": list(f), "to": list(t), "faces": {face: out}, **more}


def split0(y0, y1):
    return [(y0, 0), (0, y1)] if y0 < 0 < y1 else [(y0, y1)]


def edge(bands, x0, x1, tex):
    """The free north side from x0 to x1: the faces of the outline and its ledges."""
    els = []
    for i, (z, y0, y1) in enumerate(bands):
        for a, b in split0(y0, y1):
            els.append(quad("north", (x0, a, z), (x1, b, z), tex))
        if i + 1 < len(bands) and bands[i + 1][0] > z:  # stepping in: the ledge's top
            els.append(quad("up", (x0, y1, z), (x1, y1, bands[i + 1][0]), tex))
    return els


def shell(profile, part):
    """Both shells of one part, drawn for the north side (join, out, out ends) or the north-east corner."""
    outer, inner, g = PROFILES[profile]
    els = []
    for bands, tex in ((outer, "#leaves"), (inner, "#inner")):
        top, ztop = bands[-1][2], bands[-1][0]
        cap = lambda x0, z0, x1, z1: quad("up", (x0, top, z0), (x1, top, z1), tex)
        if part == "center":
            els.append(cap(g, g, 16 - g, 16 - g))
        elif part == "join":
            els.append(cap(g, 0, 16 - g, g))
        elif part == "corner_join":
            els.append(cap(16 - g, 0, 16, g))
        elif part in ("out", "end_l", "end_r"):
            x0, x1 = {"out": (g, 16 - g), "end_l": (0, g), "end_r": (16 - g, 16)}[part]
            els += edge(bands, x0, x1, tex) + [cap(x0, ztop, x1, g)]
        else:  # corner_out: the corner cut slantwise between the two free sides
            for z, y0, y1 in bands:
                d = g - z
                cx, cz, half = 16 - g + d / 2, z + d / 2, round(d * 0.7071, 3)
                for a, b in split0(y0, y1):
                    els.append(quad("north", (cx - half, a, cz), (cx + half, b, cz), tex,
                                    rotation={"origin": [cx, 8, cz], "axis": "y", "angle": -45}))
            cut = round(ztop + (g - ztop) * 0.3, 2)
            els.append(cap(16 - g, cut, 16 - cut, g))
    return els


def turn_element(el, quarters):
    """An element turned clockwise (seen from above) in quarter turns, for the one-model item."""
    f, t, faces, rot = el["from"], el["to"], el["faces"], el.get("rotation")
    names = ("north", "east", "south", "west")
    for _ in range(quarters):
        f, t = [16 - t[2], f[1], f[0]], [16 - f[2], t[1], t[0]]
        faces = {(names[(names.index(k) + 1) % 4] if k in names else k): v for k, v in faces.items()}
        if rot:
            o = rot["origin"]
            rot = {**rot, "origin": [16 - o[2], o[1], o[0]]}
    return {**el, "from": f, "to": t, "faces": faces, **({"rotation": rot} if rot else {})}


def tuft(x, y, z, width, height, along):
    """An upright leafy sprig (#sprig) standing on y, its plane along x or z."""
    h = width / 2
    e = 0.031 + int(x * 4 + z * 12 + width * 28) % 7 * 0.004  # off the shell's planes, so nothing z-fights
    x, z = (x, round(z + e, 3)) if along == "x" else (round(x + e, 3), z)
    f, t, faces = (((x - h, y, z), (x + h, y + height, z), ("north", "south")) if along == "x"
                   else ((x, y, z - h), (x, y + height, z + h), ("east", "west")))
    return {"from": list(f), "to": list(t), "shade": False,
            "faces": {d: {"uv": [1, 1, 15, 16], "texture": "#sprig", "tintindex": 0} for d in faces}}


def knot(x0, y0, z0, x1, y1, z1):
    """A small knot of leaves sticking out of the outline or the top."""
    el = leaf_box((x0, y0, z0), (x1, y1, z1), ("north", "south", "east", "west", "up", "down"))
    e = 0.012 + int(x0 * 4 + y0 * 12 + z0 * 28 + x1 * 36) % 31 * 0.003  # a hair bigger, each its own: no two faces z-fight
    el["from"], el["to"] = [round(v - e, 3) for v in el["from"]], [round(v + e, 3) for v in el["to"]]
    return el


DECOR = {  # part -> variants of loose leaves, so no two bushes look alike; "out" hangs over the free north side
    "lower": {
        "center": [[knot(5, 13, 6, 10, 15.5, 11), tuft(10, 12.5, 6, 8, 6, "z"), tuft(6, 12.5, 11, 7, 5, "x")],
                   [knot(8, 13, 4, 12, 15, 8), tuft(6, 12.5, 7, 9, 6.5, "x"), tuft(11, 12.5, 10, 7, 4.5, "z")],
                   [knot(4, 13, 8, 8, 15, 12), knot(9, 13, 5, 12.5, 16, 9), tuft(8, 13, 9, 7, 5, "z")]],
        "out": [[knot(5, 5.5, 0, 9.5, 9.5, 1.25), knot(9, 11, 1.5, 13, 15, 5), knot(3.5, 0, 1.75, 8, 3.5, 3),
                 tuft(10.5, 7, 0.5, 8, 8, "x"), tuft(6, 11, 2.5, 7, 7, "x"), tuft(6.5, 2, 1.5, 6, 6, "z")],
                [knot(8, 2, 0.25, 12.5, 6.5, 1.25), knot(3.5, 9, 0, 8, 13, 2.5), knot(6, 12.5, 2, 9, 15.5, 5),
                 tuft(10, 0, 1.25, 7, 7, "x"), tuft(6, 8, 0.25, 8, 8.5, "x"), tuft(11, 10, 3, 6, 7, "z")],
                [knot(6, 8, 0.5, 11.5, 12, 1.5), knot(10, 3, 0.5, 13, 6, 1.5), knot(3, 11.5, 2, 6.5, 14.75, 5.5),
                 tuft(5, 1, 1, 7, 8, "x"), tuft(11, 9, 1.25, 8, 8, "x"), tuft(8, 5, 2, 5, 7, "z")]],
        "end_l": [[knot(1, 11.5, 2, 4.5, 14.75, 5), tuft(3, 5, 0.75, 6, 7, "x")], [knot(0.75, 4, 0.5, 4, 7.5, 1.5)],
                  [tuft(3, 10.5, 2.5, 6, 7, "x")]],
        "end_r": [[knot(12, 7, 0.25, 15, 11, 1.5)], [knot(11, 12, 2, 14.5, 15.25, 5.5), tuft(13, 1, 1, 6, 7, "x")],
                  [tuft(12.5, 8, 0.5, 7, 8, "x")]],
        "corner_out": [[tuft(13, 6, 3, 6, 8, "x"), tuft(13, 3, 3, 6, 7, "z")]],
    },
    "upper": {
        "center": [[knot(6, 9, 6, 10, 12, 10), tuft(8, 8.5, 8, 9, 7, "x"), tuft(9, 8.5, 7, 7, 5.5, "z")],
                   [knot(5, 9, 7, 9, 11.5, 11), tuft(9, 8.5, 8, 8, 6.5, "z"), tuft(7, 8.5, 6, 7, 5, "x")],
                   [knot(7, 9, 5, 11, 11, 9), tuft(7, 8.5, 9, 9, 7.5, "x")]],
        "out": [[knot(6, 1.5, 1.25, 10.5, 5.5, 3), knot(8, 8, 3, 11, 11.5, 6), tuft(9, 4, 2.25, 8, 8, "x")],
                [knot(6, 0, 1.5, 11, 2.5, 3), knot(5, 6, 2.25, 8.5, 9, 4), tuft(7, 3, 2.5, 7, 9, "x"),
                 tuft(10, 1, 3.5, 6, 7, "z")],
                [knot(8, 3.5, 1.5, 11.5, 7.5, 3), tuft(7.5, 6, 3.5, 8, 8, "x"), tuft(8, 0, 2, 6, 7, "x")]],
        "end_l": [[knot(1.5, 3, 1.5, 5, 6.5, 3)], [tuft(4, 4, 3, 6, 8, "x")]],
        "end_r": [[tuft(12, 2, 2.5, 6, 8, "x")], [knot(11, 6.5, 2.25, 14.5, 10, 4)]],
        "corner_out": [[tuft(12, 1, 4, 6, 8, "x"), tuft(12, 1, 4, 5, 6, "z")]],
    },
    "low": {
        "center": [[knot(4, 6, 5, 10, 8, 11), knot(9, 6, 9, 12.5, 7, 13), tuft(10, 4.5, 6, 7, 4.5, "z")],
                   [knot(8, 5, 4, 12, 7.5, 8), tuft(6, 4.5, 10, 7, 4, "x")],
                   [knot(4, 5, 4, 8, 6.5, 8), knot(9, 5, 8, 12, 7, 12)]],
        "out": [[knot(6, 1, 0.25, 10, 3.5, 1), tuft(9, 0, 0.5, 7, 5, "x")],
                [knot(8, 0, 0.25, 12, 2.5, 1), tuft(6, 1, 1.5, 6, 5.5, "z")],
                [knot(5, 3, 1.5, 9, 6.75, 4), tuft(10, 0, 0.25, 6, 5, "x")]],
        "end_l": [[knot(1, 3.5, 1.5, 4, 6.5, 4)], [tuft(3, 0, 0.5, 5, 4.5, "x")]],
        "end_r": [[tuft(13, 0, 0.75, 5, 5, "x")], [knot(11, 3, 1, 14.5, 6.25, 3.5)]],
        "corner_out": [[tuft(13.5, 0, 2.5, 5, 5, "x")]],
    },
}
# part -> its variants (picked by position); the _b ones wear the second fruit layout of the leaves
SHAPE_PARTS = {"center": ["center_a", "center_b", "center_c"], "join": ["join"], "out": ["out_a", "out_b", "out_c"],
               "corner_out": ["corner_out"], "corner_join": ["corner_join"], "end_l": ["end_l_a", "end_l_b"], "end_r": ["end_r_a", "end_r_b"]}
B_LOOK = {"center_b", "out_b"}
SIDE_Y = (("north", "east", 0), ("east", "south", 90), ("south", "west", 180), ("west", "north", 270))


def templates():
    """models/block/thicket/<profile>_<variant>: the geometry, shared by all kinds and looks."""
    for profile in PROFILES:
        for part, variants in SHAPE_PARTS.items():
            for i, v in enumerate(variants):
                els = shell(profile, part)
                if part in DECOR[profile]:
                    els += DECOR[profile][part][i]
                if part == "center" and profile != "low":
                    els += stems(3, 13, 11 if profile == "lower" else 7)
                w(A / f"models/block/thicket/{profile}_{v}.json", {"ambientocclusion": False, "elements": els})


def lone_bush(profile):
    """All sides free, as one model (the item)."""
    round_ = shell(profile, "out") + shell(profile, "corner_out") + DECOR[profile]["out"][0] + DECOR[profile]["corner_out"][0]
    return (shell(profile, "center") + DECOR[profile]["center"][0] + (stems(3, 13, 11) if profile != "low" else [])
            + [turn_element(e, i) for i in range(4) for e in round_])


def turned(name, profile, look, part, y):
    return [{"model": S + f"block/{name}_{profile}_{v}_{look}", "y": (y + extra) % 360, "uvlock": True}
            for v in SHAPE_PARTS[part] for extra in ((0, 90, 180, 270) if part == "center" else (0,))]


YOUNG = [leaf_box((4.5, 0, 4.5), (11.5, 6, 11.5)), leaf_box((5.5, 6, 5.5), (10.5, 8.5, 10.5))] + stems(3, 13, 11)
LOW_YOUNG = [leaf_box((4.5, 0, 4.5), (11.5, 3, 11.5)), leaf_box((6, 3, 6), (10, 4, 10))]

templates()

def leafy_bush(name, low):
    def tex(look, b=False):
        bare = look.startswith("bare")  # winter: the heart is bare twigs too
        leaves = S + f"block/{name}_{look}" + ("_b" if b and look not in ("stage0", "bare") else "")
        return {"particle": leaves, "leaves": leaves, "inner": S + f"block/{name}_{'bare' if bare else 'inner'}",
                "stems": S + f"block/{name}_stems", "sprig": S + f"block/{name}_sprig{'_bare' if bare or (name, look) == ('blackthorn', 'stage1') else ''}"}
    for look in ("stage0", "bare"):
        suffix = "" if look == "stage0" else f"_{look}"
        w(A / f"models/block/{name}_young{suffix}.json", {"parent": M + "block/block", "ambientocclusion": False,
                                                          "textures": tex(look), "elements": LOW_YOUNG if low else YOUNG})
    parts = [{"when": {"young": "true", "leafless": "false"}, "apply": {"model": S + f"block/{name}_young"}},
             {"when": {"young": "true", "leafless": "true"}, "apply": {"model": S + f"block/{name}_young_bare"}}]
    for profile in (["low"] if low else ["lower", "upper"]):
        for look in LOOKS:
            for variants in SHAPE_PARTS.values():
                for v in variants:
                    w(A / f"models/block/{name}_{profile}_{v}_{look}.json",
                      {"parent": S + f"block/thicket/{profile}_{v}", "textures": tex(look, v in B_LOOK)})
            # low kinds never grow a top block (ThicketBushBlock), so they need no half
            when = {"young": "false", **({} if low else {"half": profile}), **LOOK_WHEN[look]}
            parts.append({"when": when, "apply": turned(name, profile, look, "center", 0)})
            for side, next_side, y in SIDE_Y:  # each side, and the corner clockwise from it
                for on, part in (("true", "join"), ("false", "out")):
                    parts.append({"when": {**when, side: on}, "apply": turned(name, profile, look, part, y)})
                # end_l turned a quarter is the north side's outline carried down the east corner, end_r runs it on east
                for a_on, b_on, part, turn in (("true", "true", "corner_join", 0), ("false", "false", "corner_out", 0),
                                               ("true", "false", "end_l", 90), ("false", "true", "end_r", 0)):
                    parts.append({"when": {**when, side: a_on, next_side: b_on},
                                  "apply": turned(name, profile, look, part, y + turn)})
    w(A / f"blockstates/{name}.json", {"multipart": parts})
    w(A / f"models/block/{name}_item.json", {"parent": M + "block/block", "ambientocclusion": False,
                                             "textures": tex("stage3"), "elements": lone_bush("low" if low else "lower")})


for name, (en, berries, berries_en, (tmin, tmax, dmin, dmax), rarity) in THICKETS.items():
    low = name in LOW
    if name == "prickly_pear":
        cactus_models(w, A, S)
    else:
        leafy_bush(name, low)
    w(A / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": S + f"block/{name}_item"}})
    w(D / f"mechanical/loot_table/blocks/{name}.json", {"type": "minecraft:block", "pools": ([] if name == "prickly_pear" else [  # no sticks in a cactus
        {"rolls": 1, "entries": [{"type": "minecraft:item", "name": M + "stick",
            "modifier": [{"type": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": 1, "max": 2}}]}]}]) + [
        {"rolls": 1, "entries": [{"type": "minecraft:item", "name": S + "plant_fibre",
            "modifier": [{"type": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": 1, "max": 2}}]}]}],
        "random_sequence": f"mechanical:blocks/{name}"})
    lang[f"block.mechanical.{name}"] = en
    flat = {"parent": M + "item/generated", "textures": {"layer0": S + f"item/{berries}"}}
    w(A / f"models/item/{berries}.json", flat)
    w(A / f"items/{berries}.json", {"model": {"type": "minecraft:model", "model": S + f"item/{berries}"}})
    lang[f"item.mechanical.{berries}"] = berries_en
    biomes = homes(f"{name}_thicket", tmin, tmax, dmin, dmax)
    w(D / f"mechanical/worldgen/feature/{name}_thicket.json", {"type": S + f"{name}_thicket"})
    w(D / f"mechanical/worldgen/placed_feature/{name}_thicket.json", {"feature": S + f"{name}_thicket", "placement": [
        {"type": "minecraft:rarity_filter", "chance": rarity}, {"type": "minecraft:in_square"},
        {"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING_NO_LEAVES"}, {"type": "minecraft:biome"}]})
    w(D / f"mechanical/neoforge/biome_modifier/add_{name}_thicket.json", {"type": "neoforge:add_features", "biomes": biomes,
                                                                           "features": S + f"{name}_thicket", "step": "vegetal_decoration"})
    tag(D / "mechanical/tags/block/wild_berry_bushes.json", S + name)
    if name in POISONOUS:
        tag(D / "mechanical/tags/block/poisonous_bushes.json", S + name)
    for t in ("basket_storable", "perishes_2_days") + (() if name in POISONOUS else ("dryable_berries", "snare_bait")):
        tag(D / f"mechanical/tags/item/{t}.json", S + berries)
    print(f"{name}_thicket: {', '.join(b.split(':')[1] for b in biomes)}")

# ---------------------------------------------------------------- the old berry bushes: home biomes within their climate window
# temp min, max, downfall min, max (plan section 2); ripening seasons are Foraging.RIPE_SEASONS
BUSH_CLIMATE = {"raspberry": (0.5, 0.8, 0.5, 0.9), "blueberry": (0.2, 0.7, 0.6, 1.0), "lingonberry": (-0.5, 0.4, 0.4, 0.9),
                "wild_strawberry": (0.5, 0.9, 0.3, 0.8), "elderberry": (0.5, 0.9, 0.5, 1.0), "cloudberry": (-0.5, 0.3, 0.6, 1.0),
                "blackberry": (0.2, 0.9, 0.4, 0.9)}
for bush, window in BUSH_CLIMATE.items():
    biomes = homes(f"{bush}_bush", *window)
    path = D / f"mechanical/neoforge/biome_modifier/add_{bush}_bush.json"
    mod = read(path, None)
    mod["biomes"] = biomes
    w(path, mod)
    print(f"{bush}_bush: {', '.join(b.split(':')[1] for b in biomes)}")

# ---------------------------------------------------------------- Cooked Rowan Berries (raw ones upset the stomach: Flora.rawRowanBerries)
w(A / "models/item/cooked_rowan_berries.json", {"parent": M + "item/generated", "textures": {"layer0": S + "item/cooked_rowan_berries"}})
w(A / "items/cooked_rowan_berries.json", {"model": {"type": "minecraft:model", "model": S + "item/cooked_rowan_berries"}})
lang["item.mechanical.cooked_rowan_berries"] = "Cooked Rowan Berries"
w(D / "mechanical/recipe/cooked_rowan_berries.json", {"type": "minecraft:campfire_cooking", "category": "food", "cookingtime": 300,
    "experience": 0.1, "ingredient": S + "rowan_berries", "result": {"id": S + "cooked_rowan_berries"}})
for t in ("basket_storable", "perishes_3_days"):
    tag(D / f"mechanical/tags/item/{t}.json", S + "cooked_rowan_berries")

# ---------------------------------------------------------------- Cooked Elderberries (raw ones are poisonous: Flora.rawElderberries)
w(A / "models/item/cooked_elderberries.json", {"parent": M + "item/generated", "textures": {"layer0": S + "item/cooked_elderberries"}})
w(A / "items/cooked_elderberries.json", {"model": {"type": "minecraft:model", "model": S + "item/cooked_elderberries"}})
lang["item.mechanical.cooked_elderberries"] = "Cooked Elderberries"
w(D / "mechanical/recipe/cooked_elderberries.json", {"type": "minecraft:campfire_cooking", "category": "food", "cookingtime": 300,
    "experience": 0.1, "ingredient": S + "elderberries", "result": {"id": S + "cooked_elderberries"}})
for t in ("basket_storable", "perishes_3_days"):
    tag(D / f"mechanical/tags/item/{t}.json", S + "cooked_elderberries")

# ---------------------------------------------------------------- uses of the magic flowers (flora3; Flora.java, Kitchen, folklore.Wisp)
# Fern Flower Charm (Charm slot, +1 Luck); Frost Lily Tea is a clay pot dish (gen_herbs lang); Moonwort springs iron doors and
# a carried Will-o'-Wisp Lily makes a wisp lead true (code only)
w(A / "models/item/fern_flower_charm.json", {"parent": M + "item/generated", "textures": {"layer0": S + "item/fern_flower_charm"}})
w(A / "items/fern_flower_charm.json", {"model": {"type": "minecraft:model", "model": S + "item/fern_flower_charm"}})
lang["item.mechanical.fern_flower_charm"] = "Fern Flower Charm"
w(D / "mechanical/recipe/fern_flower_charm.json", {"type": "minecraft:crafting_shapeless", "category": "misc",
    "ingredients": [S + "fern_flower", S + "twine"], "result": {"id": S + "fern_flower_charm"}})

# ---------------------------------------------------------------- flora 4: the wild grape vine (Vineyard, GrapeVineBlock, worldgen/GrapeVineFeature)
# Each face is a leaf plane just off the wall (as vanilla's vine) with a second plane further out carrying only the flowers or
# grape clusters, so they hang out of the leaves. Looks: stage0 leaves, stage1 flowers, stage2 green clusters, stage3 ripe grapes
# among the turning leaves, bare (winter: the woody vine). Every face tintindex 0 (the winter frost filter, SeasonalFoliage).
VINE_LOOKS = {"stage0": {"age": "0", "leafless": "false"}, "stage1": {"age": "1", "leafless": "false"},
              "stage2": {"age": "2", "leafless": "false"}, "stage3": {"age": "3", "leafless": "false"}, "bare": {"leafless": "true"}}


def vine_plane(f, t, faces, tex, uv=(0, 0, 16, 16)):
    return {"from": f, "to": t, "shade": False, "faces": {d: {"uv": list(uv), "texture": tex, "tintindex": 0} for d in faces}}


for look in VINE_LOOKS:
    tex = {"particle": S + f"block/grape_vine_{look}", "vine": S + f"block/grape_vine_{look}"}
    side = [vine_plane([0, 0, 0.8], [16, 16, 0.8], ("north", "south"), "#vine")]
    up = [vine_plane([0, 15.2, 0], [16, 15.2, 16], ("up", "down"), "#vine")]
    if look in ("stage1", "stage2", "stage3"):
        tex["fruit"] = S + f"block/grape_vine_{look}_fruit"
        side.append(vine_plane([0, 0, 2.4], [16, 16, 2.4], ("north", "south"), "#fruit"))
        up.append(vine_plane([0, 13.6, 0], [16, 13.6, 16], ("down",), "#fruit"))  # clusters hanging from a vine over a gap
    w(A / f"models/block/grape_vine_{look}.json", {"ambientocclusion": False, "textures": tex, "elements": side})
    w(A / f"models/block/grape_vine_up_{look}.json", {"ambientocclusion": False, "textures": tex, "elements": up})
vine_parts = []
for look, when in VINE_LOOKS.items():
    for side, rot in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
        vine_parts.append({"when": {side: "true", **when}, "apply": {"model": S + f"block/grape_vine_{look}", "y": rot}})
    vine_parts.append({"when": {"up": "true", **when}, "apply": {"model": S + f"block/grape_vine_up_{look}"}})
w(A / "blockstates/grape_vine.json", {"multipart": vine_parts})
lang["block.mechanical.grape_vine"] = "Grape Vine"
w(A / "models/item/grape_vine.json", {"parent": M + "item/generated", "textures": {"layer0": S + "item/grape_vine"}})
w(A / "items/grape_vine.json", {"model": {"type": "minecraft:model", "model": S + "item/grape_vine"}})
CUT = {"type": "minecraft:any_of", "terms": [{"type": "minecraft:match_tool", "predicate": {"items": "#mechanical:knives"}},
                                             {"type": "minecraft:match_tool", "predicate": {"items": M + "shears"}}]}
w(D / "mechanical/loot_table/blocks/grape_vine.json", {"type": "minecraft:block", "pools": [
    {"rolls": 1, "condition": CUT, "entries": [{"type": "minecraft:item", "name": S + "grape_vine"}]},  # a cutting to plant
    {"rolls": 1, "condition": {"type": "minecraft:match_block", "blocks": S + "grape_vine", "state": {"age": "3", "leafless": "false"}},
     "entries": [{"type": "minecraft:item", "name": S + "grapes",
                  "modifier": [{"type": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": 1, "max": 2}}]}]}],
    "random_sequence": "mechanical:blocks/grape_vine"})
tag(TAGS_B / "climbable.json", S + "grape_vine")
tag(TAGS_B / "replaceable_by_trees.json", S + "grape_vine")
tag(D / "minecraft/tags/block/mineable/axe.json", S + "grape_vine")
tag(D / "mechanical/tags/item/compostable.json", S + "grape_vine")
# wild grapes climb the trunks and rocks of warm, fairly dry country (GrapeVineBlock.MIN_TEMP..MAX_TEMP)
vine_biomes = homes("grape_vine", 0.6, 1.3, 0.0, 0.9)
w(D / "mechanical/worldgen/feature/grape_vine.json", {"type": S + "grape_vine"})
w(D / "mechanical/worldgen/placed_feature/grape_vine.json", {"feature": S + "grape_vine", "placement": [
    {"type": "minecraft:rarity_filter", "chance": 6}, {"type": "minecraft:in_square"},
    {"type": "minecraft:heightmap", "heightmap": "MOTION_BLOCKING_NO_LEAVES"}, {"type": "minecraft:biome"}]})
w(D / "mechanical/neoforge/biome_modifier/add_grape_vine.json", {"type": "neoforge:add_features", "biomes": vine_biomes,
                                                                 "features": S + "grape_vine", "step": "vegetal_decoration"})
print(f"grape_vine: {', '.join(b.split(':')[1] for b in vine_biomes)}")

# ---------------------------------------------------------------- flora 4: teosinte and maize (Maize, MaizeCropBlock; docs/farming.md "Majs")
MAIZE_LOWER = [0, 0, 1, 2, 3, 4, 5, 6]  # 8 ages drawn in 7 looks; the top (ages 4-7) in 4
MAIZE_TOP = {4: 3, 5: 4, 6: 5, 7: 6}
for s in range(7):
    w(A / f"models/block/maize_stage{s}.json", {"parent": M + "block/crop", "textures": {"crop": S + f"block/maize_stage{s}"}})
for s in range(3, 7):
    w(A / f"models/block/maize_stage{s}_top.json", {"parent": M + "block/crop", "textures": {"crop": S + f"block/maize_stage{s}_top"}})
w(A / "blockstates/maize_crop.json", {"variants": {
    **{f"age={a},half=lower": {"model": S + f"block/maize_stage{MAIZE_LOWER[a]}"} for a in range(8)},
    **{f"age={a},half=upper": {"model": S + f"block/maize_stage{MAIZE_TOP.get(a, 3)}_top"} for a in range(8)}}})
for s in range(4):
    w(A / f"models/block/wild_maize_stage{s}.json", {"parent": M + "block/crop", "textures": {"crop": S + f"block/wild_maize_stage{s}"}})
w(A / "blockstates/wild_maize_crop.json", {"variants": {f"age={a}": {"model": S + f"block/wild_maize_stage{[0, 0, 1, 1, 2, 2, 2, 3][a]}"}
                                                        for a in range(8)}})
w(A / "models/block/wild_maize_plant.json", {"parent": M + "block/cross", "textures": {"cross": S + "block/wild_maize_plant"}})
w(A / "blockstates/wild_maize_plant.json", {"variants": {"": {"model": S + "block/wild_maize_plant"}}})
lang.update({"block.mechanical.maize_crop": "Maize", "block.mechanical.wild_maize_crop": "Teosinte",
             "block.mechanical.wild_maize_plant": "Wild Maize Plant"})
for crop in ("maize_crop", "wild_maize_crop"):
    tag(TAGS_B / "crops.json", S + crop)
    tag(TAGS_B / "maintains_farmland.json", S + crop)
    tag(D / "mechanical/tags/block/mineable/sickle.json", S + crop)
tag(D / "mechanical/tags/block/mineable/sickle.json", S + "wild_maize_plant")


def count(item, lo, hi):
    return {"type": "minecraft:item", "name": item, "modifier": [{"type": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": lo, "max": hi}}]}


RIPE_LOW = {"type": "minecraft:match_block", "blocks": S + "maize_crop", "state": {"age": "7", "half": "lower"}}
w(D / "mechanical/loot_table/blocks/maize_crop.json", {"type": "minecraft:block", "pools": [
    {"rolls": 1, "condition": RIPE_LOW, "entries": [count(S + "corn_cob", 1, 3)]}], "random_sequence": "mechanical:blocks/maize_crop"})
w(D / "mechanical/loot_table/blocks/wild_maize_crop.json", {"type": "minecraft:block", "pools": [
    {"rolls": 1, "condition": {"type": "minecraft:match_block", "blocks": S + "wild_maize_crop", "state": {"age": "7"}},
     "entries": [count(S + "teosinte", 1, 2)]}], "random_sequence": "mechanical:blocks/wild_maize_crop"})
KNIFE = {"type": "minecraft:match_tool", "predicate": {"items": "#mechanical:knives"}}
SICKLE = {"type": "minecraft:match_tool", "predicate": {"items": "#mechanical:sickles"}}
w(D / "mechanical/loot_table/blocks/wild_maize_plant.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [
    {"type": "minecraft:alternatives", "children": [dict(count(S + "teosinte", 1, 2), condition=KNIFE), dict(count(S + "teosinte", 1, 2), condition=SICKLE),
                                                    {"type": "minecraft:item", "name": S + "teosinte", "condition": {"type": "minecraft:random_chance", "chance": 0.5}}]}]}],
    "random_sequence": "mechanical:blocks/wild_maize_plant"})
# teosinte: warm, open grassland (Maize.CLIMATE: needs summer heat)
patch("wild_maize_patch", {"id": S + "wild_maize_plant"}, [M + "savanna", M + "savanna_plateau", M + "windswept_savanna", M + "sparse_jungle"],
      10, 6, 3, False)
print("wild_maize_patch: savanna, savanna_plateau, windswept_savanna, sparse_jungle")
w(D / "mechanical/recipe/maize_kernels.json", {"type": "minecraft:crafting_shapeless", "category": "misc",
    "ingredients": [S + "corn_cob"], "result": {"id": S + "maize_kernels", "count": 3}})
w(D / "mechanical/recipe/roasted_corn.json", {"type": "minecraft:campfire_cooking", "category": "food", "cookingtime": 400,
    "experience": 0.1, "ingredient": S + "corn_cob", "result": {"id": S + "roasted_corn"}})
tag(D / "mechanical/tags/item/grains.json", S + "maize_kernels")
tag(D / "mechanical/tags/item/compostable.json", S + "corn_cob")
for t, items in (("basket_storable", ["corn_cob", "roasted_corn", "maize_kernels", "teosinte", "grapes", "raisins"]),
                 ("perishes_10_days", ["corn_cob"]), ("perishes_3_days", ["roasted_corn", "grapes"]), ("perishes_30_days", ["raisins"]),
                 ("snare_bait", ["maize_kernels", "grapes"])):
    for i in items:
        tag(D / f"mechanical/tags/item/{t}.json", S + i)

# ---------------------------------------------------------------- flora 4 items
for item, en in {"grapes": "Grapes", "raisins": "Raisins", "wine": "Wine", "teosinte": "Teosinte", "maize_kernels": "Maize Kernels",
                 "corn_cob": "Corn Cob", "roasted_corn": "Roasted Corn"}.items():
    w(A / f"models/item/{item}.json", {"parent": M + "item/generated", "textures": {"layer0": S + f"item/{item}"}})
    w(A / f"items/{item}.json", {"model": {"type": "minecraft:model", "model": S + f"item/{item}"}})
    lang[f"item.mechanical.{item}"] = en

w(A / "lang/en_us.json", lang, ascii=True)
print("flora ok")
