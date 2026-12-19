"""Novice Staff Maker's Bench and the Staff (magic/Staffs.java, docs/staff-crafting-plan.md phase 1).

- block (facing, the worker on the north side): spruce legs and stretchers, a plank top with a rune-carved apron along the
  front and bronze corner brackets; a bronze vise holding a staff blank with its claw and ruby at the end, a stone mortar of
  glowing Arcane Dust and its pestle, a finished Moonwood staff standing in a bronze clamp at the back with a glowing amethyst
  in its crescent, a parchment with the staff's sketch, a carving knife, shavings and a leather tool roll. Every small thing is a
  patch of the parts sheet block/novice_staff_bench_parts. Blockstate, item, loot, axe tag. The screen is drawn in code
  (client/StaffBenchScreen).
- the Staff (mage_staff) looks: gen_staff_look.py.
- recipes: the bench (2 Bronze Plates, a Bronze Tool Rod, 4 Planks, Arcane Dust, Cut Clear Quartz) and mechanical:staff_repair
- lang: bench, staff, elements, tooltip and screen lines, the castle benches' refusals
Generator order: after gen_gembench.py, then gen_staff_look.py, before gen_block_items.py and gen_advancements.py. Run: python scripts/gen_staff_bench.py"""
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
# 0..16 x 0..3: the apron board, spruce with a carved rune line that glows violet
fill(parts, 0, 0, 16, 3, "#6b4a2b")
dots(parts, [(x, 0) for x in range(16)], "#7d5733")
dots(parts, [(x, 2) for x in range(16)], "#4f361f")
dots(parts, [(1, 1), (2, 1), (5, 1), (9, 1), (10, 1), (13, 1)], "#a77cf0")
dots(parts, [(3, 1), (7, 1), (11, 1), (14, 1)], "#e2ccff")
dots(parts, [(6, 0), (12, 2), (4, 2), (15, 0)], "#8a5cd0")
# bronze: lit, mid, shade rows (0..8 x 3..6)
fill(parts, 0, 3, 8, 4, "#ecb86a")
fill(parts, 0, 4, 8, 5, "#c48c40")
fill(parts, 0, 5, 8, 6, "#80562a")
dots(parts, [(2, 4), (6, 4)], "#f6d494")  # rivet glints
# 8..12 x 3..7: Arcane Dust heaped in the mortar, violet with bright motes
fill(parts, 8, 3, 12, 7, "#8a4ad8")
dots(parts, [(8, 3), (10, 4), (11, 6), (9, 6)], "#6a2eb8")
dots(parts, [(9, 4), (11, 3), (8, 5), (10, 6)], "#b886ff")
dots(parts, [(10, 5), (9, 3)], "#f0e2ff")
# 12..14 x 3..5 ruby, 14..16 x 3..5 amethyst: 2x2 facets lit top left
for x, (light, mid, dark) in ((12, ("#ffb0bc", "#d23a52", "#7c1426")), (14, ("#ecd6ff", "#a868f0", "#4a1e7a"))):
    dots(parts, [(x, 3)], light)
    dots(parts, [(x + 1, 3), (x, 4)], mid)
    dots(parts, [(x + 1, 4)], dark)
# 12..16 x 5..7: the mortar's stone
fill(parts, 12, 5, 16, 7, "#8c8a86")
dots(parts, [(12, 5), (15, 6)], "#6c6a66")
dots(parts, [(13, 5), (14, 6)], "#a8a6a0")
# 0..8 x 6..8: the staff blank, pale fresh-cut wood with grain
fill(parts, 0, 6, 8, 8, "#c9a878")
dots(parts, [(1, 6), (4, 6), (6, 7), (2, 7)], "#a8865a")
dots(parts, [(3, 6), (7, 6)], "#dcc094")
# 0..16 x 8..9: Moonwood, blue-white bark with violet flecks
fill(parts, 0, 8, 16, 9, "#d6e2f0")
dots(parts, [(2, 8), (7, 8), (12, 8)], "#aabed8")
dots(parts, [(5, 8), (14, 8)], "#c4a8ff")
# 0..6 x 9..10 steel, 6..10 x 9..10 handle wood, 10..16 x 9..12 leather roll
fill(parts, 0, 9, 6, 10, "#d8dce2")
dots(parts, [(5, 9)], "#9ea4ae")
fill(parts, 6, 9, 10, 10, "#5e4022")
fill(parts, 10, 9, 16, 12, "#6a4428")
dots(parts, [(x, 10) for x in range(10, 16) if x % 2 == 0], "#c9a26a")  # the tie
dots(parts, [(11, 11), (14, 9), (13, 11)], "#4e3220")
# 0..10 x 10..12: curled shavings
fill(parts, 0, 10, 10, 12, "#dcc290")
dots(parts, [(1, 10), (4, 11), (7, 10), (9, 11)], "#b8986a")
dots(parts, [(2, 11), (6, 11), (8, 10)], "#f0dcb0")
# 0..16 x 12..16: the parchment with the staff's sketch (shaft, claw, gem) in brown ink
fill(parts, 0, 12, 16, 16, "#e8dcb8")
dots(parts, [(x, 14) for x in range(2, 12)], "#5a4630")
dots(parts, [(12, 13), (12, 15), (13, 14)], "#5a4630")
dots(parts, [(14, 14)], "#a04050")
dots(parts, [(0, 12), (15, 15), (15, 12), (0, 15)], "#cfc098")
dots(parts, [(4, 12), (6, 12), (8, 12)], "#8a7658")  # a line of notes
parts.save(TEX / "block/novice_staff_bench_parts.png")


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
DUST, RUBY, AMETHYST, STONE = [8, 3, 12, 7], [12, 3, 14, 5], [14, 3, 16, 5], [12, 5, 16, 7]
BLANK, MOON, STEEL, HANDLE, LEATHER, SHAVINGS = [0, 6, 8, 8], [0, 8, 16, 9], [0, 9, 6, 10], [6, 9, 10, 10], [10, 9, 16, 12], [0, 10, 10, 12]

legs = [cube([x, 0, z], [x + 2, 9, z + 2], "#log", [0, 0, 2, 2], [x, 7, x + 2, 16], [z, 7, z + 2, 16]) for x in (1, 13) for z in (2, 12)]
rails = [cube([x, 2.5, 4], [x + 1, 4, 12], "#log", [4, 0, 5, 8], [0, 4, 1, 5.5], [4, 4, 12, 5.5]) for x in (1.5, 13.5)]
rails.append(cube([3, 2.5, 12.5], [13, 4, 13.5], "#log", [3, 0, 13, 1], [3, 4, 13, 5.5], [0, 4, 1, 5.5]))
rails.append(p([2, 4, 6], [14, 4.5, 10], [0, 6, 8, 8]))  # a shelf board between the stretchers, a spare blank on it
rails.append(p([3, 4.5, 7.5], [12, 5.3, 8.3], BLANK))
top = el([0, 9, 1], [16, 11, 15], {"up": ("#planks", [0, 1, 16, 15]), "down": ("#planks", [0, 1, 16, 15]),
         "north": ("#planks", [0, 5, 16, 7]), "south": ("#planks", [0, 5, 16, 7]),
         "east": ("#planks", [1, 9, 15, 11]), "west": ("#planks", [1, 9, 15, 11])})
apron = el([1.5, 7, 1.5], [14.5, 9, 2], {"north": ("#parts", [0, 0, 16, 3]), "down": ("#parts", [0, 2, 16, 3])}, light=4)
# bronze corner brackets round the front edge; one-pixel patches (the bronze rows carry rivet glints that striped them)
B_LIT, B_MID, B_DARK = [1, 3, 2, 4], [1, 4, 2, 5], [1, 5, 2, 6]
brackets = [p([x, 8, 0.6], [x + 1.5, 11.2, 1.1], B_MID) for x in (0, 14.5)]
brackets += [p([x, 10.6, 0.6], [x + 1.5, 11.2, 2.8], B_LIT) for x in (0, 14.5)]
brackets += [p([x, 8, 0.6], [x + 0.5, 11.2, 2.8], B_DARK) for x in (-0.4, 16)]
for b in brackets[:2]:  # a rivet on each front plate
    b["faces"]["north"]["uv"] = [2, 4, 3, 5]
vise = [p([11, 11, 3], [15, 12, 7], BRONZE_DARK), p([11.5, 12, 4], [12.5, 14.2, 6], BRONZE), p([13.5, 12, 4], [14.5, 14.2, 6], BRONZE),
        p([12.75, 12.75, 1], [13.25, 13.25, 4], STEEL), p([11.5, 12.6, 0.5], [14.5, 13.1, 1], STEEL)]
blank = [p([2.5, 12.6, 4.6], [15.6, 13.4, 5.4], BLANK),
         p([1, 12.2, 4.3], [2.5, 13.8, 5.7], BRONZE_MID), p([0.6, 13.2, 4.6], [1.2, 14.6, 5.4], BRONZE),  # the claw and its prong
         p([1.2, 13.8, 4.5], [2.3, 14.8, 5.5], RUBY, light=7)]
mortar = [p([2, 11, 9.5], [5.5, 12.8, 13], STONE), p([2.5, 12.5, 10], [5, 12.9, 12.5], DUST, light=10),
          p([4.2, 12.4, 10.9], [4.8, 15.4, 11.5], STONE, rot={"angle": -22.5, "axis": "z", "origin": [4.5, 12.4, 11.2]})]
upright = [p([11.8, 11, 11], [14.2, 12, 13.4], BRONZE_DARK), p([12.3, 12, 11.5], [13.7, 13, 12.9], BRONZE),
           p([12.6, 12, 11.8], [13.4, 24.5, 12.6], MOON),
           p([12.1, 24, 11.6], [12.5, 26.6, 12.8], BRONZE), p([13.5, 24, 11.6], [13.9, 26.6, 12.8], BRONZE),  # the crescent
           p([12.5, 24.5, 11.7], [13.5, 25.5, 12.7], AMETHYST, light=12)]
desk = [el([2.5, 11, 1.6], [9, 11.1, 4.2], {"up": ("#parts", [0, 12, 16, 16])}),  # the parchment
        p([5.5, 11, 6.8], [7.5, 11.6, 7.4], HANDLE), p([7.5, 11.1, 6.9], [10, 11.4, 7.3], STEEL),  # the knife
        p([6, 11, 8.4], [9.5, 11.4, 10.2], SHAVINGS), p([6.5, 11, 12], [10.5, 12, 14], LEATHER)]
ROT = {"north": 0, "east": 90, "south": 180, "west": 270}
w(A / "models/block/novice_staff_bench.json", {"parent": "minecraft:block/block", "textures": {
    "particle": "minecraft:block/spruce_planks", "planks": "minecraft:block/spruce_planks", "log": "minecraft:block/spruce_log",
    "parts": M + "block/novice_staff_bench_parts"},
    "elements": legs + rails + [top, apron] + brackets + vise + blank + mortar + upright + desk})
w(A / "blockstates/novice_staff_bench.json", {"variants": {f"facing={f}": {"model": M + "block/novice_staff_bench", **({"y": y} if y else {})}
                                                         for f, y in ROT.items()}})
w(A / "items/novice_staff_bench.json", {"model": {"type": "minecraft:model", "model": M + "block/novice_staff_bench"}})
w(D / "mechanical/loot_table/blocks/novice_staff_bench.json", {"type": "minecraft:block", "pools": [{"rolls": 1,
    "condition": {"type": "minecraft:survives_explosion"}, "entries": [{"type": "minecraft:item", "name": M + "novice_staff_bench"}]}],
    "random_sequence": "mechanical:blocks/novice_staff_bench"})
patch_tag(D / "minecraft/tags/block/mineable/axe.json", [M + "novice_staff_bench"])
w(D / "mechanical/recipe/novice_staff_bench.json", {"type": "minecraft:crafting_shaped", "category": "misc",
    "pattern": ["QRA", "BPB", "PPP"],
    "key": {"Q": M + "clear_quartz", "R": M + "bronze_tool_rod", "A": M + "arcane_dust", "B": M + "bronze_plate", "P": "#minecraft:planks"},
    "result": {"id": M + "novice_staff_bench"}})
w(D / "mechanical/recipe/staff_repair.json", {"type": M + "staff_repair"})

# the Staff's item definition, models and textures: gen_staff_look.py (run after this)

ELEMENTS = ["Fire", "Water", "Ice", "Earth", "Wind", "Lightning", "Nature", "Light", "Shadow", "Death", "Blood", "Arcane",
            "Rift", "Soul", "Mind", "Celestial", "Moon", "Dawn", "Ember"]
lang_path = A / "lang/en_us.json"
lang = json.loads(lang_path.read_text(encoding="utf-8"))
lang.update({
    "block.mechanical.novice_staff_bench": "Novice Staff Maker's Bench",
    "item.mechanical.mage_staff": "Staff", "item.mechanical.mage_staff.named": "%s %s Staff",
    **{f"element.mechanical.{e.lower()}": e for e in ELEMENTS},
    "tooltip.mechanical.staff.magic_power": "Magic Power: %s", "tooltip.mechanical.staff.max_mana": "Max Mana: %s",
    "tooltip.mechanical.staff.mana_regen": "Mana Regen: %s", "tooltip.mechanical.staff.cooldown": "Cooldown: %s",
    "tooltip.mechanical.staff.durability": "Durability: %s", "tooltip.mechanical.staff.affinity": "%s affinity %s",
    "tooltip.mechanical.staff.locked": "%s (requires Magic %s)",
    "tooltip.mechanical.staff.flawless_locked": "Flawless gem: more from Magic %s",
    "tooltip.mechanical.staff.parts": "%s and %s, %s, %s",
    "tooltip.mechanical.staff.crafted_novice": "Crafted at Magic %s, Novice bench",
    "tooltip.mechanical.staff.crafted_arcane": "Crafted at Magic %s, Arcane bench",
    "gui.mechanical.staff_bench.hint": "Put a cut or Flawless gem (top left), Arcane Dust (top right) and two Rough Logs (below). "
                                       "The staff's stats show here before you take it.",
    "gui.mechanical.staff_bench.hint_arcane": "The Order's bench: a cut or Flawless gem (magic gems and Wizard stones too), Arcane Dust and "
                                              "two Rough Logs. Its craftsmanship is far finer than a novice bench's.",
    "gui.mechanical.staff_bench.gem": "Cut or Flawless gem (tier 1-4); the Order's bench also takes magic gems", "gui.mechanical.staff_bench.dust": "Arcane Dust or Superior Arcane Dust",
    "gui.mechanical.staff_bench.log": "Rough Log (any wood)",
    # runes (magic/Runes)
    "gui.mechanical.staff_bench.runes": "Runes", "gui.mechanical.staff_bench.staff": "A finished staff, to inscribe or scrape",
    "gui.mechanical.staff_bench.rune": "A rune: its special spell goes onto the staff (the rune is used up)",
    "gui.mechanical.staff_bench.scrape": "Scrape", "gui.mechanical.staff_bench.scrape_tip": "Scrapes the rune off the staff. The rune is destroyed",
    "gui.mechanical.staff_bench.rune_locked": "Runes need Magic %s", "gui.mechanical.staff_bench.rune_hint": "Add a rune to a new or finished staff",
    "gui.mechanical.staff_bench.rune_scrape": "Scrape off its rune to put on another",
    "gui.mechanical.staff_bench.rune_arcane": "A rune: its special spell goes onto the staff for good. A Runed Core: opens a second rune slot (Magic 75)",
    "gui.mechanical.staff_bench.rune_core": "A Runed Core opens a second rune (Magic %s)", "gui.mechanical.staff_bench.rune_second": "Add a second rune",
    "gui.mechanical.staff_bench.rune_scrape_active": "Scrape takes off the active rune",
    "tooltip.mechanical.staff.rune_other": "Resting: %s", "tooltip.mechanical.staff.rune_switch": "Sneak + scroll or %s switches rune",
    "tooltip.mechanical.staff.rune_slot": "Room for a second rune", "tooltip.mechanical.staff.rune_slots": "Room for two runes",
    "tooltip.mechanical.staff.attuned": "Attuned: %s",
    "tooltip.mechanical.staff_part.core": "Castle Arcane Staff Bench: opens a second rune slot on a staff (Magic %s)",
    "message.mechanical.rune.active": "%s: %s", "key.mechanical.switch_rune": "Switch Staff Rune",
    # the skills screen's MAGIC page (skills/SkillPerks, client/skills/SkillsScreen)
    "skill.mechanical.perk.magic.power": "Spell power: +%s", "skill.mechanical.perk.magic.regen": "Mana regen: +%s",
    "skill.mechanical.perk.magic.thrift": "Novice rune not used up: %s chance",
    "gui.mechanical.skills.magic.10": "Runes on staffs", "gui.mechanical.skills.magic.25": "Magic gems, attuning",
    "gui.mechanical.skills.magic.50": "Flawless gems, high-end elements", "gui.mechanical.skills.magic.75": "A second rune",
    "gui.mechanical.skills.how.magic": "Cast spells, make staffs, cut gems and inscribe runes.",
    "tooltip.mechanical.staff.rune": "%s: %s (%s mana, %s s cooldown)",
    "tooltip.mechanical.staff.rune_health": "%s: %s (%s health, %s s cooldown)",
    "tooltip.mechanical.staff.rune_permanent": "Shift + right-click, permanent", "tooltip.mechanical.staff.rune_ammo": "Shift + right-click, uses 1 rune",
    "tooltip.mechanical.staff.rune_fits": ", fits the staff",
    "tooltip.mechanical.staff_part.rune": "Special spell: %s (inscribe at Magic %s)", "tooltip.mechanical.staff_part.rune_fits": "Fits staffs of: %s",
    "message.mechanical.rune.none_left": "No %s left to cast with",
    # what a staff ingredient gives (magic/StaffTooltips)
    **{"tooltip.mechanical.staff_part." + k: v for k, v in {
        "wood": "Staff wood:", "gem": "Staff gem: %s", "and": " and %s (Magic %s)", "more_mana": "+50% Max Mana",
        "random_element": "a random element", "power": "Magic Power %s", "mana": "Max Mana %s", "regen": "Regen %s/s",
        "cooldown": "Cooldown %s", "durability": "Durability %s", "high_end": " (Magic %s)", "tier": "Tier %s",
        "lean.power": "leans to power", "lean.mana": "leans to mana", "lean.regen": "leans to regen",
        "flawless": "Flawless: x1.5 stats in full from Magic %s", "arcane_only": "Castle Arcane Staff Bench only",
        "dust": "Staff dust: %s all staff stats"}.items()},
    "message.mechanical.order_only": "Only sworn members of the Wizard Order may work this bench."})
lang_path.write_text(json.dumps(lang, indent=2) + "\n", encoding="utf-8")
print("staff bench written")
