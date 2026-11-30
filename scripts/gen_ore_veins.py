"""Big ore veins and coal seams (docs/caves-upgrade-plan.md, fas 2), all data: in 26.3 vanilla's own big veins are
material rules (minecraft:ore_vein with a density function), so ours are too, and vanilla's two (copper, iron) are
dropped from minecraft:overworld in favour of mechanical:ore_veins.

Each metal has its own depth band, its own noises and a filler stone. A vein is where two winding noise sheets cross
(one mostly flat, one mostly upright): a long, thick band that wanders through the rock. A low-frequency region noise
lets veins through only in rare patches, and the band thins out at the edges of its patch and its depth band.
Inside a vein, a fine clump noise makes lumps of the Raw X Block; the rest is ore and filler. Coal gets flat seams in
shale instead: 2-4 blocks thick, spread wide, gently rolling. Ores switch to their deepslate twin exactly where the
rock does (the same vertical_gradient random as vanilla's deepslate rule). Nothing is placed above the preliminary
surface, so veins never break through the soil.

Also writes Raw Tin Block (9 Cassiterite) and Raw Galena Block (9 Raw Galena): models, blockstates, loot (drops
itself), tags, recipes both ways, lang, the Ore Vein Map names, and the block tag mechanical:raw_ore_blocks.
Java: worldgen/OreVeins.java samples the same density functions (Miner's Ore Vein Map, OreIndicators).
Textures: gen_ore_vein_textures.py.
Generator order: right after gen_caves.py (any time after gen_world_biomes.py, which rewrites minecraft:overworld that
this script then patches; before gen_block_items.py). Run: python scripts/gen_ore_veins.py"""
import json
from pathlib import Path

R = Path(__file__).resolve().parent.parent / "src/main/resources"
A, D = R / "assets/mechanical", R / "data"
M, V = "mechanical:", "minecraft:"
WG = D / "mechanical/worldgen"


def w(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


def tag_add(path, *values):
    tag = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {"values": []}
    tag["values"] += [v for v in values if v not in tag["values"]]
    w(path, tag)


# id, y band (lo, hi), stone ore, deepslate ore (None: the band stays above deepslate), raw block, filler stone,
# region threshold (higher = rarer). Bands follow the age order: tin and copper shallow, galena middle, iron deeper,
# gold at the bottom. Fillers: tin in pale greisen (diorite), copper in granite, galena in limestone, iron in tuff,
# gold in white quartz reefs (quartzite).
VEINS = [
    ("tin", 8, 56, M + "tin_ore", None, M + "raw_tin_block", V + "diorite", 0.50),
    ("copper", -8, 48, V + "copper_ore", V + "deepslate_copper_ore", V + "raw_copper_block", V + "granite", 0.50),
    ("galena", -32, 16, M + "galena_ore", M + "deepslate_galena_ore", M + "raw_galena_block", M + "limestone", 0.50),
    ("iron", -48, -8, V + "iron_ore", V + "deepslate_iron_ore", V + "raw_iron_block", V + "tuff", 0.50),
    ("gold", -62, -36, V + "gold_ore", V + "deepslate_gold_ore", V + "raw_gold_block", M + "quartzite", 0.50),
]
WIDTH = 0.16       # how far from both sheets still counts as vein (noise units): the band's thickness
FILL = 0.75        # share of vein blocks that are vein (the rest stays country rock)
RICHNESS = 0.45    # share of the vein that is ore (rest filler)
CLUMP = 0.72       # clump noise above this inside a vein: Raw Block lumps
COAL = dict(lo=10, hi=60, centre=34, swing=14, region=0.35)


def noise(name, octave, amp=1.0):
    w(WG / f"noise/ore_vein/{name}.json", {"base_amplitude": amp, "base_octave": octave})
    return M + f"ore_vein/{name}"


def n(name, xz, y):
    """A noise, interpolated over 4x8x4 cells like vanilla's vein noises (much cheaper per block)."""
    return {"type": V + "interpolated", "cell_size_xz": 4, "cell_size_y": 8,
            "input": {"type": V + "noise", "noise": name, "xz_scale": xz, "y_scale": y}}


def op(kind, a, b):
    return {"type": V + kind, "left": a, "right": b}


def clamp(x, lo, hi):
    return {"type": V + "clamp", "input": x, "min": lo, "max": hi}


def absf(x):
    return {"type": V + "abs", "input": x}


def choice(x, lo, hi, inside, outside):
    return {"type": V + "range_choice", "input": x, "min_inclusive": lo, "max_exclusive": hi,
            "when_in_range": inside, "when_out_of_range": outside}


def band_taper(lo, hi, over):
    """0 at the band's edges, 1 from `over` blocks inside."""
    return clamp(op("mul", op("min", op("sub", float(hi), V + "y"), op("sub", V + "y", float(lo))), 1.0 / over), 0.0, 1.0)


def region_taper(region, threshold):
    return clamp(op("mul", op("sub", region, threshold), 8.0), 0.0, 1.0)


BIG = 1000000.0
rules = []
deep = {"type": V + "vertical_gradient", "random_name": V + "deepslate",
        "true_at_and_below": {"absolute": 0}, "false_at_and_above": {"absolute": 8}}
for vid, lo, hi, ore, deep_ore, raw, filler, threshold in VEINS:
    region = n(noise(f"{vid}_region", -8), 1.0, 0.5)
    flat = n(noise(f"{vid}_a", -7), 0.6, 3.0)      # mostly a level sheet that rolls up and down
    upright = n(noise(f"{vid}_b", -7), 1.6, 0.4)   # mostly an upright sheet that winds sideways
    clump = n(noise(f"{vid}_clump", -4), 1.0, 1.0)
    tube = op("sub", op("mul", op("mul", band_taper(lo, hi, 8), region_taper(region, threshold)), WIDTH),
              op("max", absf(flat), absf(upright)))
    vein = choice(V + "y", float(lo), float(hi + 1), choice(tube, 0.0, BIG, FILL, -1.0), -1.0)
    w(WG / f"density_function/ore_vein/{vid}.json", vein)
    w(WG / f"density_function/ore_vein/{vid}_clump.json",
      choice(M + f"ore_vein/{vid}", 0.0, BIG, choice(clump, CLUMP, BIG, 0.9, -1.0), -1.0))

    def rule(o, chance, density, richness, gap):
        return {"type": V + "ore_vein", "ore_block": o, "raw_ore_block": raw, "filler_block": filler if o != raw else raw,
                "raw_ore_chance": chance, "density": density, "richness": richness, "filler_gap": gap}
    rules.append(rule(raw, 1.0, M + f"ore_vein/{vid}_clump", 1.0, -1.0))
    main = lambda o: rule(o, 0.02, M + f"ore_vein/{vid}", RICHNESS, V + "overworld/ore_vein/gap")
    if deep_ore:
        rules.append({"type": V + "condition", "if_true": deep, "then_run": main(deep_ore)})
    rules.append(main(ore))

# coal: flat seams, the centre rolling gently over hundreds of blocks, 2-4 thick
c = COAL
centre = op("add", float(c["centre"]), op("mul", n(noise("coal_centre", -8), 1.0, 0.0), float(c["swing"])))
half = op("add", 1.0, clamp(op("add", n(noise("coal_thickness", -5), 1.0, 0.0), 0.5), 0.0, 1.0))
coal_region = n(noise("coal_region", -8), 1.0, 0.0)
seam = op("sub", op("mul", half, region_taper(coal_region, c["region"])), absf(op("sub", V + "y", centre)))
w(WG / "density_function/ore_vein/coal_seam.json", choice(V + "y", float(c["lo"]), float(c["hi"]), choice(seam, 0.0, BIG, 1.0, -1.0), -1.0))
rules.append({"type": V + "ore_vein", "ore_block": V + "coal_ore", "raw_ore_block": V + "coal_block", "filler_block": M + "shale",
              "raw_ore_chance": 0.01, "density": M + "ore_vein/coal_seam", "richness": 0.7, "filler_gap": -1.0})

w(WG / "material_rule/ore_veins.json", {"type": V + "condition", "if_true": {"type": V + "not", "invert": {"type": V + "above_preliminary_surface"}},
                                        "then_run": {"type": V + "sequence", "sequence": rules}})

# vanilla's copper and iron veins out, ours in their place (gen_world_biomes.py wrote this file from vanilla's)
root_path = D / "minecraft/worldgen/material_rule/overworld.json"
root = json.loads(root_path.read_text(encoding="utf-8"))
s = root["sequence"]
if M + "ore_veins" not in s:
    at = s.index(V + "overworld/copper_ore_vein")
    s[at:at] = [M + "ore_veins"]
root["sequence"] = [r for r in s if r not in (V + "overworld/copper_ore_vein", V + "overworld/iron_ore_vein")]
w(root_path, root)

# ---- Raw Tin Block, Raw Galena Block ----
RAW = {"raw_tin_block": (M + "cassiterite", "Raw Tin Block", "needs_copper_tool"),
       "raw_galena_block": (M + "raw_galena", "Raw Galena Block", "needs_bronze_tool")}
lang_path = A / "lang/en_us.json"
lang = json.loads(lang_path.read_text(encoding="utf-8"))
for b, (item, title, tier) in RAW.items():
    w(A / f"models/block/{b}.json", {"parent": "minecraft:block/cube_all", "textures": {"all": f"mechanical:block/{b}"}})
    w(A / f"blockstates/{b}.json", {"variants": {"": {"model": f"mechanical:block/{b}"}}})
    w(A / f"items/{b}.json", {"model": {"type": "minecraft:model", "model": f"mechanical:block/{b}"}})
    w(D / f"mechanical/loot_table/blocks/{b}.json", {"type": "minecraft:block", "pools": [{"rolls": 1,
        "condition": {"type": "minecraft:survives_explosion"}, "entries": [{"type": "minecraft:item", "name": M + b}]}],
        "random_sequence": f"mechanical:blocks/{b}"})
    w(D / f"mechanical/recipe/{b}.json", {"type": "minecraft:crafting_shaped", "category": "building",
        "pattern": ["###", "###", "###"], "key": {"#": item}, "result": {"id": M + b}})
    w(D / f"mechanical/recipe/{item.split(':')[1]}_from_{b}.json", {"type": "minecraft:crafting_shapeless", "category": "misc",
        "ingredients": [M + b], "result": {"id": item, "count": 9}})
    tag_add(D / "minecraft/tags/block/mineable/pickaxe.json", M + b)
    tag_add(D / f"mechanical/tags/block/{tier}.json", M + b)
    lang[f"block.mechanical.{b}"] = title
w(D / "mechanical/tags/block/raw_ore_blocks.json", {"values": [r for *_, r, _f, _t in VEINS]})
for vid, title in (("tin", "Tin"), ("copper", "Copper"), ("galena", "Galena"), ("iron", "Iron"), ("gold", "Gold")):
    lang[f"filled_map.mechanical.ore_vein.{vid}"] = f"{title} Vein Map, Y %s"
lang_path.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")  # keeps ° etc. as they are
print("ore veins ok")
