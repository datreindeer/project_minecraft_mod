"""Gem Bench data and textures (GemBench.java): a Flawless gem is chiselled into a tool.

- block (facing, the worker on the north side): oak legs and stretchers, a plank top with a leather pad of gems, a steel vise
  holding a stone, a brass-framed lens on a stand, a chisel, a mallet and a tray of gems; every small thing is a patch of the
  parts sheet block/gem_bench_parts. Blockstate, item, loot, axe tag. The screen is drawn in code (GemBenchScreen).
- tags: mechanical:gem_tools (every Tool Station tool, from gen_tool_parts.TOOLS), flawless_gems, chisels
- recipe: 2 Bronze Plates and a Bronze Chisel over Planks; lang
The tool's gem overlay layers are written by gen_tool_parts.py.
Generator order: ... gen_moldbench.py, gen_gembench.py, gen_tool_parts.py, gen_block_items.py, gen_advancements.py, gen_registry.py.
Run: python scripts/gen_gembench.py"""
import json
import sys
from pathlib import Path

from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parent))
from gen_tool_parts import TOOLS  # noqa: E402

R = Path(__file__).resolve().parent.parent / "src/main/resources"
A, D, TEX = R / "assets/mechanical", R / "data", R / "assets/mechanical/textures"
M = "mechanical:"


def w(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


def patch_tag(path, values):
    tag = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {"values": []}
    tag["values"] += [v for v in values if v not in tag["values"]]
    w(path, tag)


def hexc(h):
    return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5)) + (255,)


# ---------------------------------------------------------------- the parts sheet
def fill(im, x0, y0, x1, y1, c):
    for y in range(y0, y1):
        for x in range(x0, x1):
            im.putpixel((x, y), hexc(c))


def dots(im, pixels, c):
    for q in pixels:
        im.putpixel(q, hexc(c))


GEMS = [("#7c1426", "#d23a52", "#ffb0bc"), ("#1e3a8a", "#4f7ee8", "#c4d8ff"), ("#1c6a34", "#3fbf66", "#c4f5cf"),
        ("#4a1e7a", "#9a5ae0", "#e2c8ff"), ("#8a6410", "#f0c040", "#fff2b8"), ("#1a6a70", "#4ad0d8", "#d0fbff")]
parts = Image.new("RGBA", (16, 16))
fill(parts, 0, 0, 9, 7, "#4e3220")  # leather pad: darker grain, a pale running stitch round the edge
dots(parts, [(2, 2), (5, 3), (3, 4), (6, 1), (1, 5), (7, 4)], "#3e2618")
dots(parts, [(x, y) for x in range(9) for y in (0, 6) if x % 2 == 0] + [(x, y) for x in (0, 8) for y in range(7) if y % 2 == 0], "#c9a26a")
for i, (dark, mid, light) in enumerate(GEMS):  # 2x2 faceted gems, lit top left
    x, y = 9 + 2 * (i % 3), 2 * (i // 3)
    dots(parts, [(x, y)], light)
    dots(parts, [(x + 1, y), (x, y + 1)], mid)
    dots(parts, [(x + 1, y + 1)], dark)
fill(parts, 9, 4, 16, 5, "#d8dce2")  # steel: lit, mid, shade
fill(parts, 9, 5, 16, 6, "#9ea4ae")
fill(parts, 9, 6, 16, 7, "#5a5e66")
fill(parts, 9, 7, 16, 8, "#e8c060")  # brass
fill(parts, 0, 8, 4, 12, "#9fd2ec")  # the lens: a darker rim, a glint
dots(parts, [(x, 8) for x in range(4)] + [(x, 11) for x in range(4)] + [(0, 9), (0, 10), (3, 9), (3, 10)], "#5f97b8")
dots(parts, [(1, 9)], "#ffffff")
dots(parts, [(2, 9)], "#e4f6ff")
fill(parts, 4, 8, 16, 9, "#8a6438")  # tool handles
fill(parts, 4, 9, 16, 10, "#5e4022")
fill(parts, 4, 10, 8, 13, "#b08a58")  # the mallet head, its end grain
dots(parts, [(5, 11), (6, 11)], "#8a6840")
fill(parts, 8, 10, 14, 14, "#2e1e10")  # the tray from above: dark rim, gems in the well
fill(parts, 9, 11, 13, 13, "#1a1008")
for q, c in zip(((9, 11), (11, 11), (10, 12), (12, 12)), ("#f05a70", "#6c96f4", "#74e08c", "#f0c040")):
    dots(parts, [q], c)
fill(parts, 0, 14, 16, 15, "#4e3620")  # tray sides
fill(parts, 0, 15, 16, 16, "#3e2a16")
fill(parts, 14, 10, 16, 14, "#b8862c")  # brass, darker
parts.save(TEX / "block/gem_bench_parts.png")


# ---------------------------------------------------------------- the model
def el(f, t, faces):
    return {"from": f, "to": t, "faces": {d: {"texture": tex, **({"uv": uv} if uv else {})} for d, (tex, uv) in faces.items()}}


def cube(f, t, tex, uv_top=None, uv_side=None, uv_end=None, down=True):
    faces = {"up": (tex, uv_top), "north": (tex, uv_side), "south": (tex, uv_side), "east": (tex, uv_end), "west": (tex, uv_end)}
    if down:
        faces["down"] = (tex, uv_top)
    return el(f, t, faces)


def p(f, t, uv):
    """A small thing in one colour patch of the parts sheet."""
    return cube(f, t, "#parts", uv, uv, uv, False)


RED, BLUE, GREEN, PURPLE = [9, 0, 11, 2], [11, 0, 13, 2], [13, 0, 15, 2], [9, 2, 11, 4]
STEEL, STEEL_DARK, BRASS, BRASS_DARK, WOOD, HEAD = [9, 4, 16, 6], [9, 5, 16, 7], [9, 7, 16, 8], [14, 10, 16, 14], [4, 8, 16, 10], [4, 10, 8, 13]
legs = [cube([x, 0, z], [x + 2, 9, z + 2], "#log", [0, 0, 2, 2], [x, 7, x + 2, 16], [z, 7, z + 2, 16]) for x in (1, 13) for z in (2, 12)]
rails = [cube([x, 3, 4], [x + 1, 4.5, 12], "#log", [4, 0, 5, 8], [0, 4, 1, 5.5], [4, 4, 12, 5.5]) for x in (1.5, 13.5)]
rails.append(cube([3, 3, 12.5], [13, 4.5, 13.5], "#log", [3, 0, 13, 1], [3, 4, 13, 5.5], [0, 4, 1, 5.5]))
top = el([0, 9, 1], [16, 11, 15], {"up": ("#planks", [0, 1, 16, 15]), "down": ("#planks", [0, 1, 16, 15]),
         "north": ("#planks", [0, 5, 16, 7]), "south": ("#planks", [0, 5, 16, 7]),
         "east": ("#planks", [1, 9, 15, 11]), "west": ("#planks", [1, 9, 15, 11])})
pad = cube([3, 11, 4], [10, 11.5, 10], "#parts", [0, 0, 9, 7], [0, 6, 9, 6.5], [0, 6, 7, 6.5], down=False)
gems = [p([4, 11.5, 5], [5.5, 12.5, 6.5], RED), p([6.5, 11.5, 7.5], [8, 12.5, 9], BLUE), p([8, 11.5, 4.8], [9.5, 12.5, 6.3], GREEN),
        p([4.3, 11.5, 8], [5.5, 12.3, 9.2], PURPLE)]
vise = [p([11, 11, 2], [15, 12.5, 6], STEEL_DARK), p([11.5, 12.5, 3], [12.5, 15, 5], STEEL), p([13.5, 12.5, 3], [14.5, 15, 5], STEEL),
        p([12.5, 13.5, 3.5], [13.5, 14.5, 4.5], RED),  # the stone held in the jaws
        p([12.75, 13, 0.75], [13.25, 13.5, 3], STEEL_DARK), p([11.5, 13, 0.25], [14.5, 13.5, 0.75], STEEL)]  # the screw and its bar
lens = [p([11, 11, 10], [13.5, 11.5, 12.5], BRASS_DARK), p([12, 11.5, 11], [12.5, 13.6, 11.5], BRASS),
        el([10.75, 14, 11.05], [13.75, 17, 11.45], {"north": ("#parts", [0, 8, 4, 12]), "south": ("#parts", [0, 8, 4, 12])}),
        p([10.35, 17, 11], [14.15, 17.4, 11.5], BRASS), p([10.35, 13.6, 11], [14.15, 14, 11.5], BRASS),
        p([10.35, 14, 11], [10.75, 17, 11.5], BRASS), p([13.75, 14, 11], [14.15, 17, 11.5], BRASS)]
chisel = [p([3, 11, 1.5], [6.5, 11.8, 2.3], WOOD), p([6.5, 11.1, 1.65], [9, 11.6, 2.15], STEEL)]
mallet = [p([12, 11, 7], [15, 12.6, 9], HEAD), p([8.5, 11.3, 7.7], [12, 11.9, 8.3], WOOD)]
tray = [cube([2, 11, 11], [6.5, 12.2, 14.5], "#parts", [8, 10, 14, 14], [0, 14, 8, 16], [0, 14, 6, 16], down=False)]
ROT = {"north": 0, "east": 90, "south": 180, "west": 270}
w(A / "models/block/gem_bench.json", {"parent": "minecraft:block/block", "textures": {
    "particle": "minecraft:block/oak_planks", "planks": "minecraft:block/oak_planks", "log": "minecraft:block/oak_log",
    "parts": M + "block/gem_bench_parts"},
    "elements": legs + rails + [top, pad] + gems + vise + lens + chisel + mallet + tray})
w(A / "blockstates/gem_bench.json", {"variants": {f"facing={f}": {"model": M + "block/gem_bench", **({"y": y} if y else {})} for f, y in ROT.items()}})
w(A / "items/gem_bench.json", {"model": {"type": "minecraft:model", "model": M + "block/gem_bench"}})
for old in ("block/gem_bench_top.png", "block/gem_bench_front.png", "block/gem_bench_side.png", "gui/container/gem_bench.png"):
    (TEX / old).unlink(missing_ok=True)  # the first version's cube faces and GUI background
w(D / "mechanical/loot_table/blocks/gem_bench.json", {"type": "minecraft:block", "pools": [{"rolls": 1,
    "condition": {"type": "minecraft:survives_explosion"}, "entries": [{"type": "minecraft:item", "name": M + "gem_bench"}]}],
    "random_sequence": "mechanical:blocks/gem_bench"})
patch_tag(D / "minecraft/tags/block/mineable/axe.json", [M + "gem_bench"])
w(D / "mechanical/recipe/gem_bench.json", {"type": "minecraft:crafting_shaped", "category": "misc", "pattern": ["BCB", "PPP"],
    "key": {"B": M + "bronze_plate", "C": M + "bronze_chisel", "P": "#minecraft:planks"}, "result": {"id": M + "gem_bench"}})

w(D / "mechanical/tags/item/gem_tools.json", {"values": [f"{ns}:{n}" for ns, n, *_ in TOOLS] + ["#mechanical:ritual_uniques/weapon"]})  # the ritual weapons take one gem too (gen_ritual_items.py)
w(D / "mechanical/tags/item/gem_tools.json", {"values": [f"{ns}:{n}" for ns, n, *_ in TOOLS]})
w(D / "mechanical/tags/item/flawless_gems.json", {"values": [M + n for n in flawless]})
# magic gems fit the gem pocket but need a chisel that can work magic (none yet): the Rift's four, the Wizards' stones and the Phantom Eye
MAGIC = ["flawless_bleedstone", "flawless_duskglass", "flawless_grave_onyx", "flawless_eyestone",
         "seers_eye", "emberheart", "dawnstone", "nightglass", "starfall_shard", "phantom_eye"]
w(D / "mechanical/tags/item/magic_gems.json", {"values": [M + n for n in MAGIC]})
w(D / "mechanical/tags/item/chisels.json", {"values": [M + "bronze_chisel", M + "iron_chisel", M + "steel_chisel"]})

lang_path = A / "lang/en_us.json"
lang = json.loads(lang_path.read_text(encoding="utf-8"))
for gone in ("gui.mechanical.gem_bench.recipe", "gui.mechanical.gem_bench.gives", "gui.mechanical.gem_bench.no_use",
             "tooltip.mechanical.tool_gem.mining", "tooltip.mechanical.tool_gem.weapon", "tooltip.mechanical.tool_gem.none"):
    lang.pop(gone, None)
lang.update({
    "block.mechanical.gem_bench": "Gem Bench", "container.mechanical.gem_bench": "Gem Bench",
    "gui.mechanical.gem_bench.hint": "Put in a tool, a Flawless gem and a chisel. The tool's stats show here, with what the gem adds.",
    "gui.mechanical.gem_bench.mining_speed": "Mining Speed", "gui.mechanical.gem_bench.durability": "Durability",
    "gui.mechanical.gem_bench.set_already": "This tool already holds a gem.",
    "gui.mechanical.gem_bench.magic": "A magic gem: it needs a chisel that can work magic.",
    "gui.mechanical.gem_bench.chisel": "Needs a %s Chisel or better.",
    "gui.mechanical.gem_bench.chisel.2": "Bronze", "gui.mechanical.gem_bench.chisel.3": "Iron", "gui.mechanical.gem_bench.chisel.4": "Steel",
    "item.mechanical.tool_gem": "Set with %s",
    "tooltip.mechanical.tool_gem": "In a tool: %s", "tooltip.mechanical.tool_gem.magic": "In a tool: magic, needs a magic chisel",
    # what a gem does in a tool beyond its stats (GemBench.EFFECTS)
    **{"gui.mechanical.gem_bench.effect." + k: v for k, v in {
        "garnet": "Warm grip: keeps you a little warmer", "amber": "+10% skill XP while held",
        "turquoise": "Lucky: 10% chance of an extra drop", "rose_quartz": "Hits heal you half a heart now and then",
        "citrine": "Warm grip: keeps you warmer", "sapphire": "30% chance a use costs no durability",
        "peridot": "Harvest: 25% double drops from crops and leaves", "fluorite": "Ore sense: nearby ore glimmers",
        "bloodstone": "Kills heal you 1 heart", "emerald": "20% chance of one more ore drop",
        "ruby": "Life steal: 15% of the damage you deal heals you", "diamond": "Mines as a tool one tier higher",
        "moonstone": "Glows in your hand like a lantern"}.items()},
    "tag.item.mechanical.gem_tools": "Tool", "tag.item.mechanical.flawless_gems": "Flawless Gem", "tag.item.mechanical.chisels": "Chisel", "tag.item.mechanical.magic_gems": "Magic Gem"})
lang_path.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
print("gem bench written,", len(TOOLS), "tools,", len(flawless), "flawless gems")
