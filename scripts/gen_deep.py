"""The deep world (docs/caves-upgrade-plan.md, fas 5-6; spike): the overworld goes down to y -256.

| y            | layer                                                                |
| -56 .. -64   | Deep Rock takes over from deepslate (vertical gradient)             |
| -64 .. -80   | solid Deep Rock (the old bedrock floor at -64 is gone)               |
| -80 .. -104  | the Underworld's ceiling (netherrack), sliding into ...              |
| -104 .. -224 | open nether caverns (vanilla's nether base_3d_noise), nether biomes  |
| -220         | lava sea (DeepFluidPickerMixin: the global fluid below -80)          |
| -256         | bedrock floor (vanilla's bedrock_floor rule, relative to the bottom) |

Writes (vanilla JSON from the jar, patched):
- dimension_type/overworld: min_y -256, height and logical_height 576.
- noise_settings/overworld: noise min_y/height to match; the router's depth (used only to pick biomes) becomes
  mechanical:deep/biome_depth = overworld/depth + a jump of 10 between y -72 and -90, so the Underworld rows of
  ModBiomes.CAVES (nether biomes at depth 6..30) win from about -80 down and nowhere above -72.
- final_density (written by gen_terrain.py): the solid value under the bottom slide (y < -64) becomes the Underworld density;
  above -64 it is exactly the old value, so terrain above the old bottom is unchanged (old and new chunks match).
- material_rule minecraft:overworld (written by gen_world_biomes.py, patched by gen_ore_veins.py): below -80 vanilla's
  nether rules (mechanical:deep/underworld, absolute heights moved by NETHER_Y), then the Deep Rock band after the ore veins.
- Placements anchored to the bottom (above_bottom) would follow the new bottom down 192 blocks (diamonds would vanish,
  caves thin out). Overworld ones are pinned to the old absolute heights; nether-only ones (they now place in the Underworld,
  which replaces the Nether) are moved into Underworld heights by NETHER_Y.
- Nether biomes: the Nether's close fog, and a sky in the fog's colour (the overworld renders its sky down there).
- world_preset flat_all_dimensions (the gametest world): 192 more sandstone, so its ground stays at y 4.
- Deep Rock: blockstate, model (placeholder texture: blackstone), loot, tags, lang.

Generator order: after gen_terrain.py and gen_ore_veins.py (it patches files both write). Run: python scripts/gen_deep.py"""
import json
import zipfile
from pathlib import Path

BASE = Path(__file__).resolve().parent.parent
R = BASE / "src/main/resources"
D, A = R / "data", R / "assets/mechanical"
jar = zipfile.ZipFile(BASE / "build/moddev/artifacts/minecraft-patched-26.3.0.95-merged.jar")
V, M = "minecraft:", "mechanical:"
BOTTOM, HEIGHT, OLD_BOTTOM = -256, 576, -64
DEEP_ROCK_TOP, UNDERWORLD_TOP = -56, -80
CEILING = (-104, -80)  # caverns slide into solid ceiling between these
FLOOR = (-256, -224)  # ... and into solid floor here (lava fills the low pockets below -220)
NETHER_BIOMES = ("nether_wastes", "crimson_forest", "warped_forest", "soul_sand_valley", "basalt_deltas")


def w(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


def vanilla(path):
    return json.loads(jar.read("data/minecraft/" + path))


def grad(lo, hi, a, b):
    return {"type": V + "gradient", "axis": "y", "from_coordinate": lo, "from_value": a, "to_coordinate": hi, "to_value": b}


def lerp(alpha, first, second):
    return {"type": V + "lerp", "alpha": alpha, "first": first, "second": second}


def nether_y(y):
    """A nether height (0..128, lava sea at 32) in the Underworld: the lava sea lands on -220, the roof (128) on -96."""
    return y - 252 if y <= 32 else round(-220 + (y - 32) * 124 / 96)


# ---- dimension and noise settings
dim = vanilla("dimension_type/overworld.json")
dim.update(min_y=BOTTOM, height=HEIGHT, logical_height=HEIGHT)
w(D / "minecraft/dimension_type/overworld.json", dim)

ns = vanilla("worldgen/noise_settings/overworld.json")
ns["noise"] = {"min_y": BOTTOM, "height": HEIGHT}
ns["noise_router"]["depth"] = M + "deep/biome_depth"
w(D / "minecraft/worldgen/noise_settings/overworld.json", ns)
w(D / "mechanical/worldgen/density_function/deep/biome_depth.json",
  {"type": V + "add", "left": V + "overworld/depth", "right": grad(UNDERWORLD_TOP - 10, UNDERWORLD_TOP + 8, 10.0, 0.0)})

# ---- nether biomes: they now sit under the overworld's sky, which would show through the caverns' far ends (the
# overworld dimension renders its sky). Each gets the Nether's close fog and a sky the colour of its own fog, so the sky
# melts into the fog. (The Nether dimension itself is to be switched off, so its biomes are ours to change.)
for name in NETHER_BIOMES:
    b = vanilla(f"worldgen/biome/{name}.json")
    at = b.setdefault("attributes", {})
    fog = at.get(V + "visual/fog_color", "#330808")
    at.update({V + "visual/sky_color": fog, V + "visual/fog_start_distance": 10.0, V + "visual/fog_end_distance": 96.0,
               V + "visual/sky_fog_end_distance": 0.0, V + "visual/cloud_color": "#00000000",
               V + "visual/sunrise_sunset_color": "#00000000", V + "visual/star_brightness": 0.0})
    w(D / f"minecraft/worldgen/biome/{name}.json", b)

# the gametest world (flat_all_dimensions): its ground stays at y 4 (tests rely on it beyond their own floors)
preset = vanilla("worldgen/world_preset/flat_all_dimensions.json")
layers = preset["dimensions"][V + "overworld"]["generator"]["settings"]["layers"]
assert layers[1] == {"block": V + "sandstone", "height": 67}, layers
layers[1]["height"] += OLD_BOTTOM - BOTTOM
w(D / "minecraft/worldgen/world_preset/flat_all_dimensions.json", preset)

# ---- terrain: the Underworld under the bottom slide
# vanilla's nether: lerp(bottom slide, 2.5, lerp(top slide, 0.9375, base_3d_noise)), then *0.64 and squeezed like ours
underworld = lerp(grad(*FLOOR, 0.0, 1.0), 2.5, lerp(grad(*CEILING, 1.0, 0.0), 0.9375, V + "nether/base_3d_noise"))
fd_path = D / "minecraft/worldgen/density_function/overworld/final_density.json"
fd = json.loads(fd_path.read_text(encoding="utf-8"))
slide = fd["left"]["left"]["input"]["input"]["left"]["input"]
assert slide["alpha"]["from_coordinate"] == OLD_BOTTOM, slide["alpha"]
if slide["first"] == 0.1171875:  # gen_terrain.py rewrites the file from vanilla each run
    # solid between the ceiling and -72, exactly the old 0.1171875 from -64 up
    slide["first"] = lerp(grad(-72, OLD_BOTTOM, 0.0, 1.0), underworld, 0.1171875)
w(fd_path, fd)

# ---- material rules
nether = vanilla("worldgen/material_rule/nether.json")
seq = nether["sequence"]
assert seq[:2] == [V + "bedrock_floor", V + "bedrock_roof"] and "below_top" in json.dumps(seq[2]), seq[:3]


def move(node):
    if isinstance(node, dict):
        if set(node) == {"absolute"}:
            node["absolute"] = nether_y(node["absolute"])
        for v in node.values():
            move(v)
    elif isinstance(node, list):
        for v in node:
            move(v)


body = seq[3:]  # without its own bedrock floor and roof and the netherrack under the roof
move(body)
w(D / "mechanical/worldgen/material_rule/deep/underworld.json", {"type": V + "sequence", "sequence": body})
w(D / "mechanical/worldgen/material_rule/deep/deep_rock.json", {
    "type": V + "condition",
    "if_true": {"type": V + "vertical_gradient", "random_name": M + "deep_rock",
                "true_at_and_below": {"absolute": OLD_BOTTOM}, "false_at_and_above": {"absolute": DEEP_ROCK_TOP}},
    "then_run": {"type": V + "block", "result_state": M + "deep_rock"}})
root_path = D / "minecraft/worldgen/material_rule/overworld.json"
root = json.loads(root_path.read_text(encoding="utf-8"))
s = root["sequence"]
below = {"type": V + "condition",
         "if_true": {"type": V + "not", "invert": {"type": V + "y_above", "anchor": {"absolute": UNDERWORLD_TOP},
                                                     "surface_depth_multiplier": 0, "add_stone_depth": False}},
         "then_run": M + "deep/underworld"}
if M + "deep/deep_rock" not in s:
    s.insert(s.index(V + "bedrock_floor") + 1, below)
    s.insert(s.index(M + "ore_veins") + 1, M + "deep/deep_rock")
w(root_path, root)

# ---- placements anchored to the bottom
END_BIOMES = ("the_end", "end_highlands", "end_midlands", "small_end_islands", "end_barrens", "the_void")
used = {"nether": set(), "overworld": set()}
for n in jar.namelist():
    if n.startswith("data/minecraft/worldgen/biome/") and n.endswith(".json"):
        name = n.rsplit("/", 1)[1][:-5]
        if name in END_BIOMES:
            continue
        feats = {f for step in json.loads(jar.read(n)).get("features", []) for f in step}
        used["nether" if name in NETHER_BIOMES else "overworld"] |= feats
nether_only = {f.split(":")[1] for f in used["nether"] - used["overworld"]}


def pin(node, nether):
    """above_bottom (and, for nether features, every anchor) to absolute heights; returns how many anchors changed."""
    n = 0
    if isinstance(node, dict):
        if len(node) == 1 and next(iter(node)) in ("above_bottom", "below_top", "absolute"):
            (k, v), = node.items()
            if nether:
                y = 127 - v if k == "below_top" else v
                node.clear()
                node["absolute"] = nether_y(y)
                return 1
            if k == "above_bottom":
                node.clear()
                node["absolute"] = OLD_BOTTOM + v
                return 1
            return 0
        for v in node.values():
            n += pin(v, nether)
    elif isinstance(node, list):
        for v in node:
            n += pin(v, nether)
    return n


pinned = []
for n in jar.namelist():
    for kind in ("placed_feature", "carver", "feature"):
        prefix = f"data/minecraft/worldgen/{kind}/"
        if n.startswith(prefix) and n.endswith(".json") and n.count("/") == 4:
            name = n[len(prefix):-5]
            text = jar.read(n).decode()
            if "above_bottom" not in text:
                continue
            nether = name in nether_only or (kind == "feature" and "basalt_columns" in name)
            out = D / "minecraft/worldgen" / kind / f"{name}.json"
            doc = json.loads(text)  # always from vanilla's (no other generator overrides these), so reruns don't move twice
            if pin(doc, nether):
                w(out, doc)
                pinned.append(f"{kind}/{name}{' (nether)' if nether else ''}")

# ---- Deep Rock block
w(A / "blockstates/deep_rock.json", {"variants": {"": {"model": M + "block/deep_rock"}}})
# shortcut: vanilla blackstone as a placeholder texture, until the real Deep Rock pixel art (fas 5)
w(A / "models/block/deep_rock.json", {"parent": V + "block/cube_all", "textures": {"all": V + "block/blackstone"}})
w(A / "models/item/deep_rock.json", {"parent": M + "block/deep_rock"})
w(D / "mechanical/loot_table/blocks/deep_rock.json", {
    "type": V + "block", "random_sequence": M + "blocks/deep_rock",
    "pools": [{"rolls": 1, "condition": {"type": V + "survives_explosion"}, "entries": [{"type": V + "item", "name": M + "deep_rock"}]}]})


def tag_add(path, *values):
    tag = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {"values": []}
    tag["values"] += [v for v in values if v not in tag["values"]]
    w(path, tag)


tag_add(D / "minecraft/tags/block/mineable/pickaxe.json", M + "deep_rock")
tag_add(D / "minecraft/tags/block/needs_iron_tool.json", M + "deep_rock")
lang_path = A / "lang/en_us.json"
text = lang_path.read_text(encoding="utf-8")
if '"block.mechanical.deep_rock"' not in text:  # by text: the file mixes escaped and plain non-ASCII, keep it as it is
    lang_path.write_text(text.replace("{\n", '{\n  "block.mechanical.deep_rock": "Deep Rock",\n', 1), encoding="utf-8")

print(f"gen_deep: world {BOTTOM}..{BOTTOM + HEIGHT - 1}; pinned {len(pinned)} bottom-anchored placements:", ", ".join(pinned))
