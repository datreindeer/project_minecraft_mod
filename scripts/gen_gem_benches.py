"""Novice Gem Cutter's Bench and the Gem Cutter's benches' texts (magic/GemCutterMenu.java, docs/staff-crafting-plan.md phase 5).

- block (facing, the worker on the north side): spruce bench with a rune-and-facet apron and bronze corner brackets; a hand-
  cranked grinding wheel in a frame (grey stone disc, bronze axle and crank), a bowl of water beside it, a felt tray of four
  cut gems, a bronze-ringed loupe, a jar of Arcane Dust, a sketch of a brilliant cut on parchment and a pinch of grit. Every
  small thing is a patch of the parts sheet block/novice_gem_bench_parts. Blockstate, item, loot, axe tag, recipe. The screen
  is drawn in code (client/GemCutterScreen).
- lang: bench, screen lines, the Castle Arcane Gem Bench's title and advancements' texts live in gen_advancements.py
Generator order: right after gen_staff_bench.py (it adds to the same lang file), before gen_block_items.py and gen_advancements.py.
Run: python scripts/gen_gem_benches.py"""
import json
from pathlib import Path

from PIL import Image
from model_zfix import defight_model  # noqa: E402

R = Path(__file__).resolve().parent.parent / "src/main/resources"
A, D, TEX = R / "assets/mechanical", R / "data", R / "assets/mechanical/textures"
M = "mechanical:"


def w(path, obj):
    obj = defight_model(obj)
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


def patch_tag(path, values):
    tag = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {"values": []}
    tag["values"] += [v for v in values if v not in tag["values"]]
    w(path, tag)


def hexc(h):
    return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5)) + (255,)


def fill(im, x0, y0, x1, y1, c):
    for y in range(y0, y1):
        for x in range(x0, x1):
            im.putpixel((x, y), hexc(c))


def dots(im, pixels, c):
    for q in pixels:
        im.putpixel(q, hexc(c))


# ---------------------------------------------------------------- the parts sheet (16x16)
parts = Image.new("RGBA", (16, 16))
# 0..16 x 0..3: the apron board, spruce with a carved row of facets that glows teal
fill(parts, 0, 0, 16, 3, "#6b4a2b")
dots(parts, [(x, 0) for x in range(16)], "#7d5733")
dots(parts, [(x, 2) for x in range(16)], "#4f361f")
for x in (1, 5, 9, 13):  # four little diamonds
    dots(parts, [(x, 1), (x + 2, 1)], "#5fd0c0")
    dots(parts, [(x + 1, 1)], "#c8fff4")
dots(parts, [(3, 1), (7, 1), (11, 1)], "#3a8f86")
# bronze: lit, mid, shade rows (0..8 x 3..6)
fill(parts, 0, 3, 8, 4, "#ecb86a")
fill(parts, 0, 4, 8, 5, "#c48c40")
fill(parts, 0, 5, 8, 6, "#80562a")
dots(parts, [(2, 4), (6, 4)], "#f6d494")
# 8..16 x 3..5: four cut gems in 2x2 facets (ruby, emerald, sapphire, citrine), lit top left
for x, (light, mid, dark) in ((8, ("#ffb0bc", "#d23a52", "#7c1426")), (10, ("#b8f0b8", "#3aa850", "#16602a")),
                              (12, ("#b8d4ff", "#3a6ae0", "#162a7c")), (14, ("#fff0a0", "#e8b830", "#9a6c10"))):
    dots(parts, [(x, 3)], light)
    dots(parts, [(x + 1, 3), (x, 4)], mid)
    dots(parts, [(x + 1, 4)], dark)
# 8..12 x 5..8: the wheel's stone, grey with grit flecks; 12..16 x 5..8: Arcane Dust, violet with bright motes
fill(parts, 8, 5, 12, 8, "#8c8a86")
dots(parts, [(8, 5), (11, 6), (9, 7), (10, 5)], "#6c6a66")
dots(parts, [(9, 6), (11, 7), (8, 7)], "#a8a6a0")
fill(parts, 12, 5, 16, 8, "#8a4ad8")
dots(parts, [(12, 5), (14, 6), (15, 7), (13, 7)], "#6a2eb8")
dots(parts, [(13, 5), (15, 5), (12, 6), (14, 7)], "#b886ff")
dots(parts, [(14, 5), (13, 6)], "#f0e2ff")
# 0..8 x 6..8: the gem tray's felt, deep blue-green; 0..8 x 8..10: the bowl's water
fill(parts, 0, 6, 8, 8, "#1f4a52")
dots(parts, [(1, 6), (4, 7), (6, 6), (2, 7)], "#183a42")
dots(parts, [(3, 6), (7, 7)], "#2c6670")
fill(parts, 0, 8, 8, 10, "#3a78c8")
dots(parts, [(1, 8), (5, 9), (3, 9)], "#6aa4e8")
dots(parts, [(6, 8), (2, 9)], "#2a5aa0")
# 8..14 x 8..10: the loupe's glass, pale and bright; 14..16 x 8..10 handle wood
fill(parts, 8, 8, 14, 10, "#c8e8f4")
dots(parts, [(9, 8), (10, 9)], "#ffffff")
dots(parts, [(12, 9), (13, 8)], "#98c4d8")
fill(parts, 14, 8, 16, 10, "#5e4022")
# 0..8 x 10..12 grit (sandy), 8..16 x 10..12 spruce plank offcut for the frame
fill(parts, 0, 10, 8, 12, "#d8c090")
dots(parts, [(1, 10), (4, 11), (6, 10), (2, 11)], "#a88c5c")
dots(parts, [(3, 10), (5, 11), (7, 11)], "#efe0b8")
fill(parts, 8, 10, 16, 12, "#6b4a2b")
dots(parts, [(9, 10), (12, 11), (14, 10)], "#4f361f")
dots(parts, [(10, 11), (13, 10)], "#85603a")
# 0..16 x 12..16: the parchment with a brilliant cut in brown ink and a small teal gem
fill(parts, 0, 12, 16, 16, "#e8dcb8")
dots(parts, [(5, 13), (6, 13), (7, 13), (8, 13), (9, 13), (10, 13), (4, 14), (11, 14), (5, 15), (10, 15), (6, 15), (9, 15), (7, 15), (8, 15)], "#5a4630")
dots(parts, [(7, 14), (8, 14)], "#2f9a90")
dots(parts, [(0, 12), (15, 15), (15, 12), (0, 15)], "#cfc098")
dots(parts, [(1, 14), (13, 14), (14, 14)], "#8a7658")
parts.save(TEX / "block/novice_gem_bench_parts.png")


# ---------------------------------------------------------------- the model
def el(f, t, faces, light=0, rot=None):
    e = {"from": f, "to": t, "faces": {d: {"texture": tex, **({"uv": uv} if uv else {})} for d, (tex, uv) in faces.items()}}
    if light:
        e["light_emission"] = light
    if rot:
        e["rotation"] = rot
    return e


def cube(f, t, tex, uv_top=None, uv_side=None, uv_end=None, down=True):
    faces = {"up": (tex, uv_top), "north": (tex, uv_side), "south": (tex, uv_side), "east": (tex, uv_end), "west": (tex, uv_end)}
    if down:
        faces["down"] = (tex, uv_top)
    return el(f, t, faces)


def p(f, t, uv, light=0, rot=None):
    """A small thing in one colour patch of the parts sheet."""
    e = cube(f, t, "#parts", uv, uv, uv, True)
    if light:
        e["light_emission"] = light
    if rot:
        e["rotation"] = rot
    return e


BRONZE, BRONZE_MID, BRONZE_DARK = [0, 3, 8, 4], [0, 4, 8, 5], [0, 5, 8, 6]
RUBY, EMERALD, SAPPHIRE, CITRINE = [8, 3, 10, 5], [10, 3, 12, 5], [12, 3, 14, 5], [14, 3, 16, 5]
STONE, DUST, FELT, WATER, GLASS, HANDLE, GRIT, PLANK = [8, 5, 12, 8], [12, 5, 16, 8], [0, 6, 8, 8], [0, 8, 8, 10], [8, 8, 14, 10], [14, 8, 16, 10], [0, 10, 8, 12], [8, 10, 16, 12]

legs = [cube([x, 0, z], [x + 2, 9, z + 2], "#log", [0, 0, 2, 2], [x, 7, x + 2, 16], [z, 7, z + 2, 16]) for x in (1, 13) for z in (2, 12)]
rails = [cube([x, 2.5, 4], [x + 1, 4, 12], "#log", [4, 0, 5, 8], [0, 4, 1, 5.5], [4, 4, 12, 5.5]) for x in (1.5, 13.5)]
rails.append(cube([3, 2.5, 12.5], [13, 4, 13.5], "#log", [3, 0, 13, 1], [3, 4, 13, 5.5], [0, 4, 1, 5.5]))
rails.append(p([2, 4, 6], [14, 4.5, 10], PLANK))  # a shelf between the stretchers with spare grit on it
rails.append(p([3, 4.5, 7.5], [8, 5.3, 8.5], GRIT))
top = el([0, 9, 1], [16, 11, 15], {"up": ("#planks", [0, 1, 16, 15]), "down": ("#planks", [0, 1, 16, 15]),
         "north": ("#planks", [0, 5, 16, 7]), "south": ("#planks", [0, 5, 16, 7]),
         "east": ("#planks", [1, 9, 15, 11]), "west": ("#planks", [1, 9, 15, 11])})
apron = el([1.5, 7, 1.5], [14.5, 9, 2], {"north": ("#parts", [0, 0, 16, 3]), "down": ("#parts", [0, 2, 16, 3])}, light=4)
B_LIT, B_MID, B_DARK = [1, 3, 2, 4], [1, 4, 2, 5], [1, 5, 2, 6]
brackets = [p([x, 8, 0.6], [x + 1.5, 11.2, 1.1], B_MID) for x in (0, 14.5)]
brackets += [p([x, 10.6, 0.6], [x + 1.5, 11.2, 2.8], B_LIT) for x in (0, 14.5)]
brackets += [p([x, 8, 0.6], [x + 0.5, 11.2, 2.8], B_DARK) for x in (-0.4, 16)]
for b in brackets[:2]:
    b["faces"]["north"]["uv"] = [2, 4, 3, 5]
# the grinding wheel (left, its axle along the bench's depth so the worker faces the stone): two frame uprights, an octagonal
# stone disc between them, a bronze hub and axle, a crank on the worker's side
wheel = [p([4.4, 11, 4.2], [7.6, 16.4, 5.4], PLANK), p([4.4, 11, 9.8], [7.6, 16.4, 11], PLANK),  # uprights
         p([3, 12, 6], [9, 16, 9], STONE), p([4, 11, 6], [8, 17, 9], STONE),  # the disc, corners cut
         p([5.3, 13.3, 5.7], [6.7, 14.7, 9.3], BRONZE),  # hub
         p([5.55, 13.55, 3.4], [6.45, 14.45, 10.6], BRONZE_MID),  # axle
         p([5.6, 11.8, 2.9], [6.4, 14.2, 3.6], BRONZE), p([5.3, 11.6, 1.5], [6.7, 12.3, 3.4], BRONZE_DARK)]  # crank arm and handle
water = [p([1, 11, 10.6], [4.2, 12.4, 13.8], BRONZE_DARK), p([1.5, 12.2, 11.1], [3.7, 12.5, 13.3], WATER)]  # the bowl, filled to the brim
tray = [p([9.5, 11, 3], [15, 11.6, 8.5], BRONZE_DARK), p([10, 11.6, 3.5], [14.5, 11.8, 8], FELT)]
gems = [p([10.4, 11.8, 4.2], [11.6, 12.8, 5.4], RUBY, light=7), p([12.2, 11.8, 4.4], [13.4, 12.7, 5.6], EMERALD, light=6),
        p([10.8, 11.8, 6.4], [12, 12.9, 7.6], SAPPHIRE, light=6), p([12.6, 11.8, 6.5], [13.8, 12.7, 7.7], CITRINE, light=7)]
loupe = [p([9.8, 11, 11], [12.6, 11.3, 11.6], HANDLE), p([12.4, 11, 10.7], [14.4, 11.3, 12.7], GLASS)]
jar = [p([12, 11, 12.2], [14.4, 12.8, 14.2], STONE), p([12.4, 12.8, 12.6], [14, 13.1, 13.8], DUST, light=10)]
pinch = [p([8.4, 11, 8.9], [9.6, 11.3, 10.1], GRIT, rot=None), p([7.6, 11, 12.6], [9, 11.4, 13.8], GRIT)]
sketch = [el([6.8, 11, 1.6], [11, 11.1, 3], {"up": ("#parts", [0, 12, 16, 16])})]
ROT = {"north": 0, "east": 90, "south": 180, "west": 270}
w(A / "models/block/novice_gem_bench.json", {"parent": "minecraft:block/block", "textures": {
    "particle": "minecraft:block/spruce_planks", "planks": "minecraft:block/spruce_planks", "log": "minecraft:block/spruce_log",
    "parts": M + "block/novice_gem_bench_parts"},
    "elements": legs + rails + [top, apron] + brackets + wheel + water + tray + gems + loupe + jar + pinch + sketch})
w(A / "blockstates/novice_gem_bench.json", {"variants": {f"facing={f}": {"model": M + "block/novice_gem_bench", **({"y": y} if y else {})}
                                                       for f, y in ROT.items()}})
w(A / "items/novice_gem_bench.json", {"model": {"type": "minecraft:model", "model": M + "block/novice_gem_bench"}})
w(D / "mechanical/loot_table/blocks/novice_gem_bench.json", {"type": "minecraft:block", "pools": [{"rolls": 1,
    "condition": {"type": "minecraft:survives_explosion"}, "entries": [{"type": "minecraft:item", "name": M + "novice_gem_bench"}]}],
    "random_sequence": "mechanical:blocks/novice_gem_bench"})
axe = D / "minecraft/tags/block/mineable/axe.json"  # edited as text: the file is CRLF and other generators write it their way
text = axe.read_text(encoding="utf-8", newline="")
if M + "novice_gem_bench" not in text:
    nl = "\r\n" if "\r\n" in text else "\n"
    axe.write_text(text.replace('"mechanical:novice_staff_bench"', '"mechanical:novice_gem_bench",' + nl + '    "mechanical:novice_staff_bench"'), encoding="utf-8", newline="")
w(D / "mechanical/recipe/novice_gem_bench.json", {"type": "minecraft:crafting_shaped", "category": "misc",
    "pattern": ["BIB", "PSP", "PAP"],
    "key": {"B": M + "bronze_plate", "I": M + "bronze_ingot", "P": "#minecraft:planks", "S": "minecraft:smooth_stone", "A": M + "arcane_dust"},
    "result": {"id": M + "novice_gem_bench"}})

lang_path = A / "lang/en_us.json"
lang = json.loads(lang_path.read_text(encoding="utf-8"))
lang.pop("message.mechanical.gem_bench_later", None)  # the Castle Arcane Gem Bench works now
lang.update({
    "block.mechanical.novice_gem_bench": "Novice Gem Cutter's Bench",
    "gui.mechanical.gem_cutter.gem": "Cut gem to improve, or a rough magic gem (Arcane bench)",
    "gui.mechanical.gem_cutter.dust": "Arcane Dust or Superior Arcane Dust",
    "gui.mechanical.gem_cutter.rune": "A rune: gives a cut gem its element (the rune is used up)",
    "gui.mechanical.gem_cutter.hint": "A cut gem of tier 1-2 and Arcane Dust. Chance of a Flawless cut shown here. A failed cut loses the dust only.",
    "gui.mechanical.gem_cutter.hint_arcane": "Gem and dust: cut it finer. Cut gem and rune: it takes the rune's element.",
    "gui.mechanical.gem_cutter.need_dust": "Add Arcane Dust.",
    "gui.mechanical.gem_cutter.nothing": "Nothing to improve here. The Novice bench works tier 1-2 gems that have a Flawless form.",
    "gui.mechanical.gem_cutter.chance": "Flawless: %s",
    "gui.mechanical.gem_cutter.always": "Cut: sure",
    "gui.mechanical.gem_cutter.attune": "Attune: %s",
    "gui.mechanical.gem_cutter.attune_click": "The gem takes the rune's element. Click it.",
    "gui.mechanical.gem_cutter.no_attune": "A rune turns only cut gems of tier 1-4, of another element.",
    "gui.mechanical.gem_cutter.click": "Click the gem to cut.",
    "gui.mechanical.gem_cutter.magic_cut": "The magic chisel. Click to cut.",
    "gui.mechanical.gem_cutter.needs_line": "Needs Magic %s (you: %s)",
    "gui.mechanical.gem_cutter.needs": "You need Magic %s to work this stone.",
    "gui.mechanical.gem_cutter.failed": "The cut failed. The dust is lost, the gem is whole."})
lang_path.write_text(json.dumps(lang, indent=2) + "\n", encoding="utf-8")
print("gem benches written")
