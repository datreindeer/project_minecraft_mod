"""What is forged from Umbrite (rift/UmbriteGear.java): the hot ingot, plate, tool rod, tool heads, the dynamic tools and
the armour. Textures are the Steel ones with their metal in the Umbrite Ingot's colours and its ember seam; wood is kept.
Writes textures, models, item definitions (not the dynamic tools': gen_tool_parts.py writes those), tags, lang and
registry notes. Generator order: after gen_iron_age.py and gen_rift_items.py, before gen_tool_parts.py.
Run: python scripts/gen_umbrite_gear.py
"""
import colorsys
import json
from pathlib import Path

from PIL import Image

from riftitem_art import ASH, BAD, UMBRITE, draw, rgb

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
A, D = RES / "assets/mechanical", RES / "data"
TEX = A / "textures/item"
M = "mechanical:"

PARTS = {"plate": "Umbrite Plate", "tool_rod": "Umbrite Tool Rod", "pickaxe_head": "Umbrite Pickaxe Head",
         "axe_head": "Umbrite Axe Head", "shovel_head": "Umbrite Shovel Head", "hoe_head": "Umbrite Hoe Head",
         "knife_blade": "Umbrite Knife Blade", "sword_blade": "Umbrite Sword Blade", "spear_head": "Umbrite Spear Head"}
TOOLS = {"pickaxe": "pickaxes", "axe": "axes", "shovel": "shovels", "hoe": "hoes", "sword": "swords", "knife": "swords",
         "spear": "spears"}  # tool -> vanilla item tag
ARMOR = {"helmet": "head_armor", "chestplate": "chest_armor", "leggings": "leg_armor", "boots": "foot_armor"}


def w(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def read(path):
    return json.loads(path.read_text(encoding="utf-8"))


def vein(inside, length=7):
    """One unbroken crack along the middle of a part: the longest shortest path through its inside pixels (8-connected),
    cut to {length} round its middle."""
    def walk(start):
        back, todo = {start: None}, [start]
        for p in todo:
            for dx, dy in ((1, -1), (1, 0), (0, -1), (-1, 1), (-1, 0), (0, 1), (1, 1), (-1, -1)):
                q = (p[0] + dx, p[1] + dy)
                if q in inside and q not in back:
                    back[q] = p
                    todo.append(q)
        path = [todo[-1]]
        while back[path[-1]]:
            path.append(back[path[-1]])
        return path

    best = max((walk(walk(p)[0]) for p in sorted(inside)), key=len, default=[])
    cut = max(0, len(best) - length) // 2
    return best[cut:cut + length]


def umbrite(img, seam=True):
    """The grey-blue metal in the Umbrite ramp, by brightness rank; browns (wood, leather) stay. An ember seam runs along
    the lit side."""
    out = img.convert("RGBA").copy()
    px = out.load()
    steel = [(x, y) for y in range(out.height) for x in range(out.width) if px[x, y][3] and px[x, y][2] >= px[x, y][0] - 6]
    assert steel, "no metal found"
    lums = sorted({sum(px[p][:3]) for p in steel})
    rank = {p: 1 + min(4, lums.index(sum(px[p][:3])) * 5 // len(lums)) for p in steel}
    for p in steel:
        px[p] = UMBRITE[str(rank[p])]
    if seam:
        crack = vein({p for p in steel if all((p[0] + dx, p[1] + dy) in rank for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))})
        for i, p in enumerate(crack):  # dim at both ends, hottest in the middle
            heat = min(i, len(crack) - 1 - i)
            px[p] = rgb("7a1204") if heat == 0 else UMBRITE["v"] if heat == 1 or i % 2 else UMBRITE["V"]
    return out


def glowing(img):
    """Metal at forging heat (as gen_iron_age.glowing): dark to deep red, light to orange-yellow."""
    out = img.copy()
    px = out.load()
    for y in range(out.height):
        for x in range(out.width):
            r, g, b, a = px[x, y]
            if a:
                light = colorsys.rgb_to_hls(r / 255, g / 255, b / 255)[1]
                px[x, y] = (*(round(c * 255) for c in colorsys.hls_to_rgb(0.01 + 0.1 * light, 0.28 + 0.55 * light, 0.95)), a)
    return out


def simple(name, parent="minecraft:item/generated"):
    w(A / f"models/item/{name}.json", {"parent": parent, "textures": {"layer0": M + "item/" + name}})


def definition(name):
    w(A / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": M + "item/" + name}})


for part in PARTS:
    umbrite(Image.open(TEX / f"steel_{part}.png")).save(TEX / f"umbrite_{part}.png")
    simple("umbrite_" + part)
    definition("umbrite_" + part)

# the hot ingot: the cold one's first frame at forging heat
glowing(Image.open(TEX / "umbrite_ingot.png").convert("RGBA").crop((0, 0, 16, 16))).save(TEX / "hot_umbrite_ingot.png")
simple("hot_umbrite_ingot")
definition("hot_umbrite_ingot")

for tool in TOOLS:
    umbrite(Image.open(TEX / f"steel_{tool}.png")).save(TEX / f"umbrite_{tool}.png")
    # the Steel tool's own model says how it sits in the hand
    model = read(A / f"models/item/steel_{tool}.json") if (A / f"models/item/steel_{tool}.json").exists() else {
        "parent": "minecraft:item/generated"}
    w(A / f"models/item/umbrite_{tool}.json", {**model, "textures": {"layer0": M + f"item/umbrite_{tool}"}})
umbrite(Image.open(TEX / "steel_spear_in_hand.png")).save(TEX / "umbrite_spear_in_hand.png")
w(A / "models/item/umbrite_spear_in_hand.json",
  {"parent": "minecraft:item/spear_in_hand", "textures": {"layer0": M + "item/umbrite_spear_in_hand"}})

for piece in ARMOR:
    umbrite(Image.open(TEX / f"steel_{piece}.png")).save(TEX / f"umbrite_{piece}.png")
    simple("umbrite_" + piece)
    definition("umbrite_" + piece)

# worn: skins and models by gen_umbrite_armor_model.py
w(A / "equipment/umbrite.json", {"layers": {k: [{"texture": M + "umbrite"}] for k in ("humanoid", "humanoid_leggings")}})


def add_tag(path, values):
    old = read(path) if path.exists() else {"values": []}
    old["values"] += [v for v in values if v not in old["values"]]
    w(path, old)


for item, tag in (TOOLS | ARMOR).items():
    add_tag(D / f"minecraft/tags/item/{tag}.json", [M + "umbrite_" + item])
add_tag(D / "mechanical/tags/item/knives.json", [M + "umbrite_knife"])

# ---------------------------------------------------------------- the harness: hide straps crossed through an iron ring,
# sewn with Wraith Thread whose pale light wanders along the stitches (t / u / v: three stitches taking turns)
HARNESS = [
    "................",
    ".111........111.",
    ".1541......1431.",
    ".15t41....14u31.",
    "..14441..14431..",
    "...14v4114t31...",
    "....144JJ431....",
    ".....1JiiJ1.....",
    ".....JikkiJ.....",
    ".....1JiiJ1.....",
    "....14uJJv31....",
    "...144114 4431..".replace(" ", "1"),
    "..14t31..14u31..",
    ".154441..144431.",
    ".1v2221..12t221.",
    ".11111....11111."]
DARK, LIT = rgb("5c8c94"), rgb("e4fffa")
frames = [draw(HARNESS, ASH | {"J": rgb("a49cac"), "i": rgb("57505c"), "k": rgb("0a080c")}
               | {c: LIT if n == step else DARK for n, c in enumerate("tuv")}, "umbrite_harness") for step in range(3)]
assert not BAD, BAD
sheet = Image.new("RGBA", (16, 48), (0, 0, 0, 0))
for i, frame in enumerate(frames):
    sheet.paste(frame, (0, i * 16))
sheet.save(TEX / "umbrite_harness.png")
w(TEX / "umbrite_harness.png.mcmeta", {"animation": {"frametime": 6}})
simple("umbrite_harness")
definition("umbrite_harness")
w(D / "mechanical/recipe/umbrite_harness.json", {"type": "minecraft:crafting_shaped", "category": "equipment",
    "pattern": ["S S", "THT"], "key": {"S": M + "shackle_iron", "T": M + "wraith_thread", "H": M + "ashen_hide"},
    "result": {"id": M + "umbrite_harness", "count": 1}})

# ---------------------------------------------------------------- lang and registry notes
NAMES = {"hot_umbrite_ingot": "Hot Umbrite Ingot", "umbrite_harness": "Umbrite Harness"} | {"umbrite_" + k: v for k, v in PARTS.items()}
NAMES |= {f"umbrite_{k}": f"Umbrite {k.title()}" for k in (*TOOLS, *ARMOR)}
lang_path = A / "lang/en_us.json"
lang = read(lang_path)
lang |= {f"item.mechanical.{k}": v for k, v in NAMES.items()}
lang["item.mechanical.umbrite_harness.lore"] = "The stitches pull tight on their own"
lang["message.mechanical.hearth.umbrite"] = "Umbrite needs %s°: no fire you can build gets that hot"
lang["message.mechanical.forge.umbrite_hammer"] = "Umbrite is harder than steel: work it with a Steel Smithing Hammer"
w(lang_path, lang)

FORGE_SV = "Smids ur [[hot_umbrite_ingot]] på [[bronze_anvil]] med [[steel_smithing_hammer]]."
FORGE_EN = "Forged from a [[hot_umbrite_ingot]] on the [[bronze_anvil]] with the [[steel_smithing_hammer]]."
SV = {"hot_umbrite_ingot": ("En [[umbrite_ingot]] vid smidesvärme, 2000°. Ingen eld i spelet blir så het än (det kommer med framtida "
                            "Rift-innehåll). Bara [[steel_smithing_hammer]] biter på den.",
                            "An [[umbrite_ingot]] at forging heat, 2000°. No fire in the game gets that hot yet (it will come with later "
                            "Rift content). Only the [[steel_smithing_hammer]] can work it."),
      "umbrite_plate": (f"{FORGE_SV} Till Umbrite-rustningen (Armor Station) eller som binding på Umbrite-verktyg: håller 30 % längre.",
                        f"{FORGE_EN} For Umbrite armour (Armor Station), or as the binding of an Umbrite tool: it lasts 30% longer."),
      "umbrite_tool_rod": (f"{FORGE_SV} Det starkaste skaftet, bara till Umbrite-verktyg: dubbel hållbarhet och +1,5 skada.",
                           f"{FORGE_EN} The strongest haft, for Umbrite tools only: twice the durability and +1.5 damage.")}
for part in PARTS:
    if part not in ("plate", "tool_rod"):
        tool = "umbrite_" + part.rsplit("_", 1)[0]
        SV["umbrite_" + part] = (f"{FORGE_SV} Blir [[{tool}]] i Tool Station.", f"{FORGE_EN} Becomes the [[{tool}]] at the Tool Station.")
for tool in TOOLS:
    head = "umbrite_" + tool + {"sword": "_blade", "knife": "_blade"}.get(tool, "_head")
    SV["umbrite_" + tool] = (f"Dynamiskt verktyg ur [[{head}]] med valfri binding och skaft (Tool Station). Bättre än netherite och brinner inte, "
                             f"lagas med [[umbrite_ingot]].",
                             f"A dynamic tool: [[{head}]] with a binding and rod of your choice (Tool Station). Better than netherite and unburnt by lava, "
                             f"repaired with [[umbrite_ingot]].")
SV["umbrite_harness"] = ("Stommen till Umbrite-rustningen. Crafting Table: 2 [[shackle_iron]], 2 [[wraith_thread]] och 1 [[ashen_hide]].",
                         "The frame of Umbrite armour. Crafting Table: 2 [[shackle_iron]], 2 [[wraith_thread]] and 1 [[ashen_hide]].")
for piece, (plates, harness, armor) in {"helmet": (2, 1, 3), "chestplate": (4, 2, 8), "leggings": (3, 1, 6), "boots": (2, 1, 3)}.items():
    SV["umbrite_" + piece] = (f"{plates} [[umbrite_plate]] nitade på {harness} [[umbrite_harness]] i Armor Station. {armor} rustning, seghet 3 och lite knockback-motstånd. Brinner inte.",
                              f"{plates} [[umbrite_plate]] riveted onto {harness} [[umbrite_harness]] at the Armor Station. {armor} armour, "
                              f"toughness 3 and a little knockback resistance. Lava does not burn it.")
assert set(SV) == set(NAMES), set(SV) ^ set(NAMES)
CATEGORY = {n: "materials" for n in NAMES} | {"umbrite_" + n: "tools" for n in TOOLS} | {"umbrite_" + n: "armor" for n in ARMOR}
for file, i in (("registry_notes.json", 0), ("registry_notes_en.json", 1)):
    path = ROOT / "docs" / file
    notes = read(path)
    notes |= {k: {"text": v[i], "category": CATEGORY[k]} for k, v in SV.items()}
    w(path, notes)
print(f"umbrite gear: {len(NAMES)} items")
