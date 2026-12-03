"""The deep world (docs/caves-upgrade-plan.md, fas 5-7): the overworld goes down to y -256.

| y            | layer                                                                                    |
| -56 .. -64   | Deep Rock takes over from deepslate (vertical gradient)                                 |
| -64 .. -80   | solid Deep Rock with a few tight tunnels; its lower edge is ragged (about -72 .. -92)    |
| -80 .. ~-116 | the Underworld's ceiling (netherrack)                                                    |
| ~-116..~-205 | cavern halls: a roof and a floor that rise and fall, walls between halls, pillars        |
| -220         | lava sea (DeepFluidPickerMixin: the global fluid below -80); floor dips under it = lakes |
| -256         | bedrock floor (vanilla's bedrock_floor rule, relative to the bottom)                     |

Writes (vanilla JSON from the jar, patched):
- dimension_type/overworld: min_y -256, height and logical_height 576.
- noise_settings/overworld: noise min_y/height to match. Biomes: the router's depth (used only to pick biomes) becomes
  mechanical:deep/biome_depth = overworld/depth + a jump of 10 between y -72 and -90, so the Underworld rows of
  ModBiomes.CAVES (nether biomes at depth 6..30) win from about -80 down and nowhere above -72; below -76 the router's
  temperature and vegetation are the Nether's own noises, so the Underworld's biomes are Nether-sized (a few hundred
  blocks), not the surface climate's. Aquifers: no floodedness below -80, so no lava pools hang in the caverns (only the
  global lava sea under -220 is left).
- final_density (written by gen_terrain.py): under the bottom slide (y < -64) the Underworld's caverns
  (mechanical:deep/caverns, below); above -64 it is exactly the old value, so terrain there is unchanged (old and new
  chunks match). The noodle caves get a sparse twin in the Deep Rock band (mechanical:deep/band_tunnels).
- material_rule minecraft:overworld (written by gen_world_biomes.py, patched by gen_ore_veins.py): below a ragged edge
  around -80 vanilla's nether rules (mechanical:deep/underworld, absolute heights moved by nether_y), then the Deep Rock
  band after the ore veins.
- Placements anchored to the bottom (above_bottom) would follow the new bottom down 192 blocks (diamonds would vanish,
  caves thin out). Overworld ones are pinned to the old absolute heights; nether-only ones (they now place in the Underworld,
  which replaces the Nether) are all moved into Underworld heights by nether_y, and those that counted ground layers
  from the top (count_on_every_layer: fungi, roots, deltas, basalt columns) scan down onto the cavern floor instead.
- Nether biomes: fog you can see 40-60 blocks through, colours toned down, a sky in the fog's colour, a faint warm
  ambient light (the glow CaveDark leaves on below -80), water evaporates, piglins don't zombify.
- Bastion Remnant starts at the lava sea of the Underworld (the Fortress: NetherFortressDepthMixin).
- Flat worlds (the gametest world too) keep their layers at the old bottom: FlatLevelSourceDepthMixin.
- Deep Rock: blockstate, model (texture: gen_deep_textures.py), loot (Cobbled Deep Rock, itself with Silk Touch), tags
  (the whole family, from gen_stone_families.py, needs an Iron Pickaxe), lang.

Generator order: after gen_stone_families.py, gen_terrain.py and gen_ore_veins.py (it patches files they write).
Run: python scripts/gen_deep.py"""
import json
import zipfile
from pathlib import Path

BASE = Path(__file__).resolve().parent.parent
R = BASE / "src/main/resources"
D, A = R / "data", R / "assets/mechanical"
jar = zipfile.ZipFile(BASE / "build/moddev/artifacts/minecraft-patched-26.3.0.95-merged.jar")
V, M = "minecraft:", "mechanical:"
BOTTOM, HEIGHT, OLD_BOTTOM = -256, 576, -64
DEEP_ROCK_TOP, UNDERWORLD_TOP, LAVA = -56, -80, -220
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


def op(kind, a, b):
    return {"type": V + kind, "left": a, "right": b}


def add(*xs):
    out = xs[0]
    for x in xs[1:]:
        out = op("add", out, x)
    return out


def mx(*xs):
    out = xs[0]
    for x in xs[1:]:
        out = op("max", out, x)
    return out


def mul(a, b):
    return op("mul", a, b)


def clamp(x, lo, hi):
    return {"type": V + "clamp", "input": x, "min": lo, "max": hi}


def below(y, then, other):
    """then below y (exclusive), other at and above."""
    return {"type": V + "range_choice", "input": V + "y", "min_inclusive": -1e6, "max_exclusive": y, "when_in_range": then,
            "when_out_of_range": other}


def noise(name, xz=1.0, y=0.0):
    return {"type": V + "noise", "noise": M + "deep/" + name, "xz_scale": xz, "y_scale": y}


def nether_y(y):
    """A nether height (0..128, lava sea at 32) in the Underworld: the lava sea lands on -220, the roof (128) on -96."""
    return y - 252 if y <= 32 else round(-220 + (y - 32) * 124 / 96)


# ---- dimension and noise settings
dim = vanilla("dimension_type/overworld.json")
dim.update(min_y=BOTTOM, height=HEIGHT, logical_height=HEIGHT)
w(D / "minecraft/dimension_type/overworld.json", dim)

# patched on top of the file if an earlier generator wrote one (gen_terrain.py), else vanilla's; every patch is idempotent
ns_path = D / "minecraft/worldgen/noise_settings/overworld.json"
ns = json.loads(ns_path.read_text(encoding="utf-8")) if ns_path.exists() else vanilla("worldgen/noise_settings/overworld.json")
ns["noise"] = {"min_y": BOTTOM, "height": HEIGHT}
router = ns["noise_router"]
router["depth"] = M + "deep/biome_depth"


def under_once(y, then, other):
    """below(y, then, other) unless other already is that switch (a rerun)."""
    return other if isinstance(other, dict) and other.get("type") == V + "range_choice" and other.get("max_exclusive") == y else below(y, then, other)


# the Underworld's own climate (vanilla's Nether noises): its biomes come in Nether sizes, not the surface's huge belts
for k in ("temperature", "vegetation"):
    router[k] = under_once(-76, {"type": V + "noise", "noise": V + "nether/" + k, "xz_scale": 0.25, "y_scale": 0.0}, router[k])
# no aquifer flooding below -80: Aquifer.computeSurfaceLevel then gives no local fluid, so only the lava sea is left
ns["aquifers"]["fluid_level_floodedness"] = under_once(UNDERWORLD_TOP, -1.0, ns["aquifers"]["fluid_level_floodedness"])
w(ns_path, ns)
w(ns_path.with_name("large_biomes.json"), ns)  # Large Biomes gets the same world (docs/region-engine-plan.md decision 13)
w(D / "mechanical/worldgen/density_function/deep/biome_depth.json",
  add(V + "overworld/depth", grad(UNDERWORLD_TOP - 10, UNDERWORLD_TOP + 8, 10.0, 0.0)))

# ---- nether biomes: they now sit under the overworld's sky, which would show through the caverns' far ends (the
# overworld dimension renders its sky). Each gets a sky the colour of its own fog, fog you can see 40-60 blocks into,
# the fog colour toned towards a dark warm grey (the Nether's are one saturated wash at this distance), and the Nether
# dimension's rules that matter where you stand. (The Nether dimension is switched off, so its biomes are ours.)
GLOW = {"nether_wastes": "#3a2216", "crimson_forest": "#3c1e16", "warped_forest": "#262230", "soul_sand_valley": "#1e2a2a",
        "basalt_deltas": "#302a2c"}


def tone(hex_colour, keep=0.4, grey=(38, 33, 30)):
    c = [int(hex_colour[i:i + 2], 16) for i in (1, 3, 5)]
    return "#" + "".join(f"{round(keep * a + (1 - keep) * g):02x}" for a, g in zip(c, grey))


for name in NETHER_BIOMES:
    b = vanilla(f"worldgen/biome/{name}.json")
    at = b.setdefault("attributes", {})
    fog = tone(at.get(V + "visual/fog_color", "#330808"))
    at.update({V + "visual/fog_color": fog, V + "visual/sky_color": fog,
               V + "visual/fog_start_distance": 28.0, V + "visual/fog_end_distance": 80.0,
               V + "visual/sky_fog_end_distance": 0.0, V + "visual/cloud_color": "#00000000",
               V + "visual/sunrise_sunset_color": "#00000000", V + "visual/star_brightness": 0.0,
               V + "visual/ambient_light_color": GLOW[name],
               V + "visual/default_dripstone_particle": {"type": V + "dripping_dripstone_lava"},
               V + "gameplay/water_evaporates": True,
               V + "gameplay/piglins_zombify": False, V + "gameplay/respawn_anchor_works": True})
    w(D / f"minecraft/worldgen/biome/{name}.json", b)

# ---- terrain: the caverns. Positive = rock (the value is then *0.64 and squeezed with the rest of final_density).
# A roof and a floor height that rise and fall over the land (2D noises), walls along the zero lines of a large noise
# that split the Underworld into halls (with gates through them), pillars where a fine noise peaks (thicker where they
# meet roof and floor), a few floating islands in the middle of the tallest halls, and rough 3D noise over all of it.
NOISES = {  # name: (base_octave, amplitudes)
    "floor": (-7, [1.0, 0.5, 0.25]), "roof": (-7, [1.0, 0.5, 0.25]), "wall": (-8, [1.0, 0.4]), "gate": (-6, [1.0]),
    "pillar": (-5, [1.0, 0.35]), "pillar_mask": (-7, [1.0]), "island": (-5, [1.0, 0.5]), "rough": (-4, [1.0, 0.5, 0.25]),
    "edge": (-5, [1.0, 0.5]), "sea": (-9, [1.0, 0.5]),
}
for n, (octave, amps) in NOISES.items():
    w(D / f"mechanical/worldgen/noise/deep/{n}.json", {"base_amplitude": 1.0, "base_octave": octave, "octave_count": len(amps),
                                                       "amplitude_modifiers": amps})
Y = V + "y"
neg_y = mul(Y, -1.0)
# the floor: about -235 .. -185 (under -220 it is a lava lake), and where the broad sea noise is high it sinks up to 30
# more, so some regions are a wide lava sea and others dry floor for hundreds of blocks
floor_h = add(-207.0, mul(noise("floor"), 28.0), mul(clamp(mul(add(noise("sea"), 0.05), 1.6), 0.0, 1.0), -45.0))
roof_h = add(-118.0, mul(noise("roof"), 26.0))  # about -142 .. -96
floor_t = mul(add(floor_h, neg_y), 0.1)  # +1 ten blocks into the floor
roof_t = mul(add(Y, mul(roof_h, -1.0)), 0.1)
# 0 in the middle of a hall, 1 at the roof or floor (within 20 blocks): pillars and islands read it
near = clamp(mx(add(1.0, mul(add(floor_h, neg_y), 0.05)), add(1.0, mul(add(Y, mul(roof_h, -1.0)), 0.05))), 0.0, 1.0)
pillar_t = mul(add(noise("pillar"), -0.5, mul(near, 0.4), mul(noise("pillar_mask"), 0.2)), 5.0)
wall_t = add(mul(add(0.04, mul(near, 0.06), mul({"type": V + "abs", "input": noise("wall")}, -1.0)), 16.0),
             mul(clamp(add(noise("gate"), -0.2), 0.0, 1.0), -6.0))
island_t = add(mul(add(noise("island", 1.0, 1.6), -0.62), 6.0), mul(near, -4.0))
caverns = add(mx(floor_t, roof_t, pillar_t, wall_t, island_t), mul(noise("rough", 1.0, 1.4), 0.6))
w(D / "mechanical/worldgen/density_function/deep/caverns.json", caverns)
fd_path = D / "minecraft/worldgen/density_function/overworld/final_density.json"
fd = json.loads(fd_path.read_text(encoding="utf-8"))


def find_slide(node):
    """The bottom slide: the lerp whose alpha is a y gradient from the old bottom (searched, so terms other generators
    wrap around it, like gen_terrain's landmarks, are kept)."""
    if isinstance(node, dict):
        a = node.get("alpha")
        if node.get("type") == V + "lerp" and isinstance(a, dict) and a.get("type") == V + "gradient" and a.get("from_coordinate") == OLD_BOTTOM:
            return node
        node = list(node.values())
    if isinstance(node, list):
        for v in node:
            found = find_slide(v)
            if found:
                return found
    return None


slide = find_slide(fd)
assert slide, "no bottom slide (gradient from y -64) in final_density"
# the caverns up to -72, exactly the old 0.1171875 from -64 up (gen_terrain.py rewrites the file from vanilla each run)
slide["first"] = lerp(grad(-72, OLD_BOTTOM, 0.0, 1.0), M + "deep/caverns", 0.1171875)

# a few tight tunnels through the Deep Rock band: vanilla's noodle caves (interpolated like them), only where their
# toggle noise is well above zero, between -79 and -61
noodle = vanilla("worldgen/density_function/overworld/caves/noodle.json")


def band(node):
    if isinstance(node, dict):
        if node.get("type") == V + "range_choice" and node.get("input") == V + "y":
            node["min_inclusive"], node["max_exclusive"] = -79.0, -61.0
        for v in node.values():
            band(v)


band(noodle)
noodle["max_exclusive"] = 0.3  # toggle below 0.3 = no tunnel (vanilla: below 0)
noodle["when_out_of_range"]["left"]["input"]["when_in_range"]["right"] = -0.06  # a little thinner than vanilla's -0.075
w(D / "mechanical/worldgen/density_function/deep/band_tunnels.json", noodle)
if fd["left"]["right"] == V + "overworld/caves/noodle":
    fd["left"]["right"] = op("min", V + "overworld/caves/noodle", M + "deep/band_tunnels")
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


def under(y, depth=1):
    """Below y, raised per column by the surface depth (a few blocks of noise) so the line is never straight."""
    return {"type": V + "not", "invert": {"type": V + "y_above", "anchor": {"absolute": y}, "surface_depth_multiplier": depth,
                                          "add_stone_depth": False}}


# the ragged edge between Deep Rock and the Underworld: a broad noise sets it in steps (surface depth adds 3-6 blocks per
# column on top), so the netherrack bulges up into the black rock and down again
EDGE = [(None if i == 0 else -0.7 + 0.2 * i, None if i == 7 else -0.5 + 0.2 * i, -94 + 2.5 * i) for i in range(8)]
edge_rules = [{"type": V + "condition", "if_true": {"type": V + "noise_threshold", "noise": M + "deep/edge",
                                                    "min_threshold": -10.0 if lo is None else lo, "max_threshold": 10.0 if hi is None else hi},
               "then_run": {"type": V + "condition", "if_true": under(round(y), 2), "then_run": M + "deep/underworld"}} for lo, hi, y in EDGE]
w(D / "mechanical/worldgen/material_rule/deep/edge.json", {"type": V + "sequence", "sequence": edge_rules})
root_path = D / "minecraft/worldgen/material_rule/overworld.json"
root = json.loads(root_path.read_text(encoding="utf-8"))
s = root["sequence"]
s[:] = [r for r in s if not (isinstance(r, dict) and r.get("then_run") == M + "deep/underworld")]  # the spike's flat edge
if M + "deep/edge" not in s:
    s.insert(s.index(V + "bedrock_floor") + 1, M + "deep/edge")
if M + "deep/deep_rock" not in s:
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


def on_cavern_floor(count):
    """Instead of count_on_every_layer (layers counted from the surface: the Underworld's floor is never reached):
    random spots in the lower caverns, each dropped onto the ground below it."""
    return [{"type": V + "count", "count": count}, {"type": V + "in_square"},
            {"type": V + "height_range", "height": {"type": V + "uniform", "min_inclusive": {"absolute": LAVA - 2},
                                                    "max_inclusive": {"absolute": -150}}},  # floors, not island tops
            {"type": V + "environment_scan", "direction_of_search": "down", "max_steps": 32, "target_condition": {"type": V + "solid"},
             "allowed_search_condition": {"type": V + "matching_block_tag", "tag": V + "air"}},
            {"type": V + "offset", "x": 0, "y": 1, "z": 0}]


pinned, layered = [], []
for n in jar.namelist():
    for kind in ("placed_feature", "carver", "feature"):
        prefix = f"data/minecraft/worldgen/{kind}/"
        if n.startswith(prefix) and n.endswith(".json") and n.count("/") == 4:
            name = n[len(prefix):-5]
            text = jar.read(n).decode()
            nether = (kind == "placed_feature" and name in nether_only) or (kind == "feature" and "basalt_columns" in name)
            if "above_bottom" not in text and not nether:
                continue
            out = D / "minecraft/worldgen" / kind / f"{name}.json"
            doc = json.loads(text)  # always from vanilla's (no other generator overrides these), so reruns don't move twice
            changed = pin(doc, nether)
            if nether and kind == "placed_feature" and doc["placement"][0]["type"] == V + "count_on_every_layer":
                # about a third of the random spots land in open cavern, so three times the layer count
                doc["placement"][:1] = on_cavern_floor(3 * doc["placement"][0]["count"])
                layered.append(name)
                changed += 1
            if name == "spring_open":  # lavafalls: lava out of the roof and the upper walls (4 rock round it, 1 side open)
                assert doc["placement"][0]["type"] == V + "count" and doc["placement"][2]["type"] == V + "height_range", doc
                doc["placement"][0]["count"] = 8
                doc["placement"][2]["height"] = {"type": V + "uniform", "min_inclusive": {"absolute": -145}, "max_inclusive": {"absolute": -96}}
            if changed:
                w(out, doc)
                pinned.append(f"{kind}/{name}{' (nether)' if nether else ''}")

# ---- structures: the Bastion stands at the lava sea, like in the Nether (y 33 there); the Fortress: NetherFortressDepthMixin
bastion = vanilla("worldgen/structure/bastion_remnant.json")
assert bastion["start_height"] == {"absolute": 33}, bastion["start_height"]
bastion["start_height"] = {"absolute": nether_y(33) + 3}
w(D / "minecraft/worldgen/structure/bastion_remnant.json", bastion)

# ---- Deep Rock block (its family: gen_stone_families.py row "deep_rock"; texture: gen_deep_textures.py)
w(A / "blockstates/deep_rock.json", {"variants": {"": [{"model": M + "block/deep_rock"}, {"model": M + "block/deep_rock", "y": 180},
                                                      {"model": M + "block/deep_rock_mirrored"}, {"model": M + "block/deep_rock_mirrored", "y": 180}]}})
w(A / "models/block/deep_rock.json", {"parent": V + "block/cube_all", "textures": {"all": M + "block/deep_rock"}})
w(A / "models/block/deep_rock_mirrored.json", {"parent": V + "block/cube_mirrored_all", "textures": {"all": M + "block/deep_rock"}})
w(A / "models/item/deep_rock.json", {"parent": M + "block/deep_rock"})
w(D / "mechanical/loot_table/blocks/deep_rock.json", {  # like deepslate: Cobbled, itself with Silk Touch
    "type": V + "block", "random_sequence": M + "blocks/deep_rock",
    "pools": [{"rolls": 1, "condition": {"type": V + "survives_explosion"}, "entries": [{"type": V + "alternatives", "children": [
        {"type": V + "item", "condition": V + "tool/can_silk_touch", "name": M + "deep_rock"},
        {"type": V + "item", "name": M + "cobbled_deep_rock"}]}]}]})


def tag_add(path, *values):
    tag = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {"values": []}
    tag["values"] += [v for v in values if v not in tag["values"]]
    w(path, tag)


family = sorted(M + p.stem for p in (A / "blockstates").glob("*deep_rock*.json"))
assert M + "cobbled_deep_rock" in family and M + "deep_rock_bricks" in family, "run gen_stone_families.py first"
tag_add(D / "minecraft/tags/block/mineable/pickaxe.json", *family)
tag_add(D / "minecraft/tags/block/needs_iron_tool.json", *family)
lang_path = A / "lang/en_us.json"
text = lang_path.read_text(encoding="utf-8")
LANG = {"block.mechanical.deep_rock": "Deep Rock",
        "message.mechanical.dimension.underworld": "The portal stays dark. The Nether lies below now: dig down through the Deep Rock"}
for k, v in LANG.items():  # by text: the file mixes escaped and plain non-ASCII, keep it as it is
    if f'"{k}"' not in text:
        text = text.replace("{\n", f'{{\n  "{k}": "{v}",\n', 1)
lang_path.write_text(text, encoding="utf-8")

print(f"gen_deep: world {BOTTOM}..{BOTTOM + HEIGHT - 1}; {len(family)} Deep Rock blocks; onto the cavern floor: {', '.join(layered)}; "
      f"pinned {len(pinned)} placements:", ", ".join(pinned))
