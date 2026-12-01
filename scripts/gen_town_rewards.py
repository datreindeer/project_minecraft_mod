"""The mayor's quest line and its rewards (village/MayorQuests, TownTabardItem, StableWritItem, TownSignetItem, TownMayor):
item sprites, the Town Tabard's worn layer and equipment asset, item models, the mayor's spawn egg, and lang. The Cloak and
Ring slot tags list the tabard and the signet in scripts/gen_equipment.py. Run with plain python (PIL)."""
import json
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent / "src/main/resources"
A, D = ROOT / "assets/mechanical", ROOT / "data"


def w(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


RED, RED_D, RED_L = (150, 32, 34, 255), (100, 20, 24, 255), (190, 60, 56, 255)
GOLD, GOLD_D, GOLD_L = (214, 170, 52, 255), (150, 110, 30, 255), (250, 222, 120, 255)
PARCH, PARCH_D, PARCH_L = (226, 206, 158, 255), (180, 152, 104, 255), (246, 234, 200, 255)
WAX, WAX_D = (170, 24, 30, 255), (110, 12, 18, 255)
OUT = (42, 22, 14, 255)


def sprite(rows, palette):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != ".":
                img.putpixel((x, y), palette[ch])
    return img


# Town Tabard: a sleeveless red surcoat with a gold border and cross
tabard = sprite([
    "................",
    "....oo....oo....",
    "...oRgoooogRo...",
    "...oRRgggRRRo...",
    "...oRRRGRRRRo...",
    "....oRRGRRRo....",
    "....gRRGRRRg....",
    "....gGGGGGGg....",
    "....gRRGRRRg....",
    "....gRRGRRRg....",
    "....gRdGRdRg....",
    "....gRRGRRRg....",
    "....gRdGdRRg....",
    "....gggggggg....",
    "....oooooooo....",
    "................"], {"o": OUT, "R": RED, "d": RED_D, "g": GOLD_D, "G": GOLD})
# Town Signet: a heavy gold ring, its bezel a red seal with a gold device
signet = sprite([
    "................",
    "......oooo......",
    ".....oWWWWo.....",
    "....oWwGGwWo....",
    "....oWGwwGWo....",
    "....oWwGGwWo....",
    ".....oWWWWo.....",
    "....oLGooGLo....",
    "...oLGo..oGLo...",
    "...oGo....oGo...",
    "...oGo....oGo...",
    "...oGo....oDo...",
    "....oGo..oDo....",
    ".....oGDDDo.....",
    "......oooo......",
    "................"], {"o": OUT, "W": WAX, "w": WAX_D, "G": GOLD, "L": GOLD_L, "D": GOLD_D})
# Writ of the Mayor's Stable: a rolled parchment tied with a red ribbon and sealed
writ = sprite([
    "................",
    "..........ooo...",
    ".........oLPPo..",
    "........oLPPPo..",
    ".......oLPPPo...",
    "......oLPPPo....",
    ".....oLPPPo.....",
    "....oLPRRo......",
    "...oLPRWWRo.....",
    "..oLPPRWwRo.....",
    "..oPPPoRRo......",
    "..oPPo.oRo......",
    "...oo..oRRo.....",
    "........oo......",
    "................",
    "................"], {"o": OUT, "P": PARCH, "L": PARCH_L, "R": RED, "W": WAX, "w": WAX_D})
# the Town Tabard takes the colour of the town that gave it (MayorQuests sets its dye): its cloth is grey on layer0 (tinted),
# the gold and the outline on layer1
GREY_OF = {RED: (205, 205, 205, 255), RED_D: (150, 150, 150, 255), RED_L: (235, 235, 235, 255)}


def split(img):
    cloth, rest = Image.new("RGBA", img.size, (0, 0, 0, 0)), Image.new("RGBA", img.size, (0, 0, 0, 0))
    for x in range(img.width):
        for y in range(img.height):
            col = img.getpixel((x, y))
            if col in GREY_OF:
                cloth.putpixel((x, y), GREY_OF[col])
            elif col[3]:
                rest.putpixel((x, y), col)
    return cloth, rest


cloth_icon, gold_icon = split(tabard)
cloth_icon.save(A / "textures/item/town_tabard.png")
gold_icon.save(A / "textures/item/town_tabard_overlay.png")
w(A / "models/item/town_tabard.json", {"parent": "minecraft:item/generated",
                                        "textures": {"layer0": "mechanical:item/town_tabard", "layer1": "mechanical:item/town_tabard_overlay"}})
w(A / "items/town_tabard.json", {"model": {"type": "minecraft:model", "model": "mechanical:item/town_tabard",
                                           "tints": [{"type": "minecraft:dye", "default": -6413790}]}})
for name, img in [("town_signet", signet), ("stable_writ", writ)]:
    img.save(A / f"textures/item/{name}.png")
    w(A / f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"mechanical:item/{name}"}})
    w(A / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"mechanical:item/{name}"}})

# the tabard as worn: the humanoid armour layer (64x32), only the body: red with a gold edge and cross, open sides
layer = Image.new("RGBA", (64, 32), (0, 0, 0, 0))


def body_face(x0, y0, wdt, hgt, front):
    for x in range(wdt):
        for y in range(hgt):
            edge = x in (0, wdt - 1) or y == hgt - 1
            cross = front and (x in (3, 4) and 1 <= y <= 10 or y == 4 and 1 <= x <= 6)
            shade = RED_D if (y >= 8 and (x + y) % 3 == 0) else (RED_L if y == 0 else RED)
            layer.putpixel((x0 + x, y0 + y), GOLD if edge or cross else shade)


body_face(20, 20, 8, 12, True)   # front
body_face(32, 20, 8, 12, False)  # back
for x in range(20, 28):          # shoulders
    for y in range(16, 20):
        layer.putpixel((x, y), RED_L if y == 16 else RED)
worn_cloth, worn_gold = split(layer)
worn_cloth.save(A / "textures/entity/equipment/humanoid/town_tabard.png")
worn_gold.save(A / "textures/entity/equipment/humanoid/town_tabard_overlay.png")
w(A / "equipment/town_tabard.json", {"layers": {"humanoid": [{"texture": "mechanical:town_tabard", "dyeable": {"color_when_undyed": -6413790}},
                                                             {"texture": "mechanical:town_tabard_overlay"}]}})
w(D / "mechanical/tags/item/repairs_town_tabard.json", {"values": ["#minecraft:wool"]})

# the mayor's spawn egg: the guard's egg in purple and gold
egg = Image.open(A / "textures/item/tribesperson_spawn_egg.png").convert("RGBA")
ep = egg.load()
for x in range(egg.width):
    for y in range(egg.height):
        r, g, b, a = ep[x, y]
        if a:
            lum = (r * 3 + g * 6 + b) // 10
            ep[x, y] = (min(255, lum // 2 + 70), lum // 4, min(255, lum // 2 + 90), a) if lum > 90 else (min(255, lum + 120), min(255, lum + 80), lum // 3, a)
egg.save(A / "textures/item/town_mayor_spawn_egg.png")
w(A / "models/item/town_mayor_spawn_egg.json", {"parent": "minecraft:item/generated", "textures": {"layer0": "mechanical:item/town_mayor_spawn_egg"}})
w(A / "items/town_mayor_spawn_egg.json", {"model": {"type": "minecraft:model", "model": "mechanical:item/town_mayor_spawn_egg"}})

lang = {
    "entity.mechanical.town_mayor": "Mayor",
    "item.mechanical.town_mayor_spawn_egg": "Mayor Spawn Egg",
    "entity.mechanical.mayors_horse": "The Mayor's Horse",
    "entity.mechanical.mayors_horse.named": "Charger of %s",
    "item.mechanical.town_tabard": "Town Tabard",
    "item.mechanical.town_signet": "Town Signet",
    "item.mechanical.stable_writ": "Writ of the Mayor's Stable",
    "item.mechanical.town_reward.from": "A gift of %s",
    "message.mechanical.mayor.refuses": "The Mayor of %s will not see you",
    "message.mechanical.mayor.friends_only": "\"Come back when %s counts you among its friends.\"",
    "message.mechanical.mayor.done": "Task done for the Mayor: %s",
    "gui.mechanical.mayor_quests.line": "THE MAYOR'S TASKS",
    "gui.mechanical.mayor_quests.standing": "The town: %s (%s)",
    "gui.mechanical.mayor_quests.done_title": "Freedom of the Town",
    "gui.mechanical.mayor_quests.all_done": "\"There is nothing left I could ask of you. The town is in your debt.\"",
    "gui.mechanical.mayor_quests.closed_title": "Not Welcome",
    "gui.mechanical.mayor_quests.closed": "\"I have nothing to say to you.\"",
    "quest.mechanical.mayor.bread": "Bread for the Winter",
    "quest.mechanical.mayor.bread.story": "\"The harvest was thin and the granary will not last until spring. Fill it, and no one in these walls goes hungry.\"",
    "quest.mechanical.mayor.roads": "Clear the Roads",
    "quest.mechanical.mayor.roads.story": "\"Carters will not come while the dead walk outside our gates. Cut them down round the town, and trade will return.\"",
    "quest.mechanical.mayor.roads.task": "Slay monsters near the town",
    "quest.mechanical.mayor.mason": "A Mason for the Wall",
    "quest.mechanical.mayor.mason.story": "\"Frost has cracked the north wall. I will not let a stranger patch it. Show me you know stone.\"",
    "quest.mechanical.mayor.mason.task": "Reach Masonry level 15",
    "quest.mechanical.mayor.mortar": "Mortar for the North Wall",
    "quest.mechanical.mayor.mortar.story": "\"You know your stone. Now bring the lime mortar to set it, before the next frost splits the wall open.\"",
    "quest.mechanical.mayor.spears": "Spears for the Gate Guard",
    "quest.mechanical.mayor.spears.story": "\"The guards at our gates hold spears worn to the haft. Six new ones, and every watch is armed again.\"",
    "quest.mechanical.mayor.captain": "Captain of the Watch",
    "quest.mechanical.mayor.captain.story": "\"My guards need a captain who can fight. Prove your arm, and you shall wear the town's colours.\"",
    "quest.mechanical.mayor.captain.task": "Reach Melee level 25",
    "quest.mechanical.mayor.charger": "The Mayor's Charger",
    "quest.mechanical.mayor.charger.story": "\"My best horse throws every rider I give her. Show me you understand animals, and she is yours.\"",
    "quest.mechanical.mayor.charger.task": "Reach Husbandry level 15",
    "quest.mechanical.mayor.signet": "A Seal of Your Own",
    "quest.mechanical.mayor.signet.story": "\"The guild lets you seal in our name. Bring a flawless ruby, and our goldsmith will set it in your signet.\"",
    "message.mechanical.mayor.slain": "Slain for the town: %s / %s",
}
lp = A / "lang/en_us.json"
data = json.loads(lp.read_text(encoding="utf-8"))
data.update(lang)
lp.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
print("town rewards: 3 items, tabard layer, mayor egg,", len(lang), "lang keys")
