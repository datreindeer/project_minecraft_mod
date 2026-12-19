"""The towns' tasks (village/TownNotices, TownEscorts, TownRequests, TownDefence, TownTitles; docs/town-life-plan.md phases 8-12):
the Posted Notice, the Watch Badge (Neck slot) and the Letters Patent, their item models, and the lang lines. The Neck slot tag
lists the badge in scripts/gen_equipment.py; the advancements are rows of scripts/gen_advancements.py.
Run any time with plain python (PIL): python scripts/gen_town_quests.py"""
import json
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent / "src/main/resources"
A = ROOT / "assets/mechanical"


def w(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def rgb(h, a=255):
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)


def sprite(rows, pal):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        assert len(row) == 16, (y, row)
        for x, ch in enumerate(row):
            if ch != ".":
                img.putpixel((x, y), pal[ch])
    return img


def item(name, img):
    p = A / "textures/item" / f"{name}.png"
    p.parent.mkdir(parents=True, exist_ok=True)
    img.save(p)
    w(A / f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"mechanical:item/{name}"}})
    w(A / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"mechanical:item/{name}"}})


# ---- the Posted Notice: a sheet torn off the board, its nail hole at the top, a heading in black, lines of a clerk's hand,
# the town's red seal at its foot; the paper browned at its edges and curling at one corner
NOTICE = sprite([
    "................",
    "..oooooooooooo..",
    "..oPPPPnhPPPPo..",
    "..oPPPPPPPPPPo..",
    "..oPKKKKKKKKPo..",
    "..oPPPPPPPPPPo..",
    "..oPllllllPPPo..",
    "..oPPPPPPPPPPo..",
    "..oPlllllllPPo..",
    "..oPPPPPPPPPPo..",
    "..oPllllPPPPPo..",
    "..oPPPPPPPrRPo..",
    "..oPlllPPPrRRo..",
    "..ocPPPPPPPrPo..",
    "...occPcPPcPoo..",
    "....o.oo.o.oo...",
], {
    "o": rgb("6b5132"), "P": rgb("e6d7b0"), "c": rgb("c8b384"), "n": rgb("3a3634"), "h": rgb("8a857e"),
    "K": rgb("2b2420"), "l": rgb("8f8068"), "r": rgb("8e1d1d"), "R": rgb("c33a2e"),
})
item("posted_notice", NOTICE)

# ---- the Watch Badge: a cast brass shield worn on a red cord, a bell raised on it, its rim dark with handling, a rivet at
# each shoulder where the cord is knotted through
BADGE = sprite([
    ".c............c.",
    ".cC..........Cc.",
    "..cC........Cc..",
    "...cC......Cc...",
    "....cC....Cc....",
    ".....kbbbbk.....",
    "....byyYYYYb....",
    "....byYkkYYb....",
    "....bYkBgkYb....",
    "....bYkBgkYb....",
    "....bkBBBgkb....",
    "....bYYkkYYb....",
    ".....bYyyYb.....",
    "......bYYb......",
    ".......bb.......",
    "................",
], {
    "c": rgb("6e1a1a"), "C": rgb("a3302a"), "k": rgb("3d3328"), "b": rgb("6b4a1f"), "Y": rgb("d9a93f"), "y": rgb("f2d27a"),
    "B": rgb("5c3d17"), "g": rgb("8a6326"),
})
item("watch_badge", BADGE)

# ---- the Letters Patent: a broad sheet of vellum rolled at its head and foot, a line of gold at its heading, the clerk's hand
# beneath, and the town's great seal of red wax hanging from it on a purple cord
LETTERS = sprite([
    "................",
    ".ooooooooooooo..",
    "oWwwwwwwwwwwwWo.",
    ".ooooooooooooo..",
    "..oVVVVVVVVVVo..",
    "..oVGGGGGGGGVo..",
    "..oVVVVVVVVVVo..",
    "..oVllllllllVo..",
    "..oVVVVVVVVVVo..",
    "..oVllllllVVVo..",
    ".ooooooopoooooo.",
    "oWwwwwwwpwwwwwWo",
    ".oooooooRoooooo.",
    "......rRRRr.....",
    "......rRYRr.....",
    ".......rrr......",
], {
    "o": rgb("7a6040"), "W": rgb("b8a47c"), "w": rgb("efe4c6"), "V": rgb("f3ead2"), "G": rgb("d4a32c"), "l": rgb("8f8068"),
    "p": rgb("5b2a73"), "r": rgb("7a1616"), "R": rgb("b52a22"), "Y": rgb("e0b84a"),
})
item("letters_patent", LETTERS)

lang = {
    "item.mechanical.posted_notice": "Posted Notice",
    "container.mechanical.notice_board": "Notice Board of %s",
    "gui.mechanical.tribe_dialog.notice": "Hand in the notice",
    "gui.mechanical.tribe_dialog.request": "Can I help?",
    "gui.mechanical.tribe_dialog.watch_pay": "Report for pay",
    "notice.mechanical.bring": "Wanted: %s %s",
    "notice.mechanical.bring.text": "Bring %s %s to the one who wrote this.",
    "notice.mechanical.hunt": "Wolves at the Fold",
    "notice.mechanical.hunt.text": "A pack of %s %ss takes the sheep. Cut it down.",
    "notice.mechanical.escort": "A Cart to %2$s",
    "notice.mechanical.escort.text": "See the town's cart safe to %2$s. Paid when it is there.",
    "notice.mechanical.find": "Missing: %2$s",
    "notice.mechanical.find.text": "%2$s has not come home. Find them and bring them back.",
    "notice.mechanical.from": "From the %s of %s",
    "notice.mechanical.pay": "Pay: %s",
    "notice.mechanical.coins.gold": "%s Gold",
    "notice.mechanical.coins.silver": "%s Silver",
    "notice.mechanical.coins.copper": "%s Copper",
    "message.mechanical.notice.taken": "Notice taken: %s",
    "message.mechanical.notice.have": "You already carry that notice",
    "message.mechanical.notice.done_today": "You have done that one today",
    "message.mechanical.notice.two": "You can carry only %s notices at a time",
    "message.mechanical.notice.wolves": "Wolves of the pack: %s / %s",
    "message.mechanical.notice.none": "You carry no notice of theirs",
    "message.mechanical.notice.paid": "Notice done: %s",
    "message.mechanical.notice.failed": "Notice failed: %s. The paper goes back to the board",
    "talk.mechanical.notice.bring": "That's my notice. I asked for %s %s, and that's what I need.",
    "talk.mechanical.notice.wolves": "There are still %s of them out there. The sheep won't graze while they are.",
    "talk.mechanical.notice.thanks": "That's what I asked for. Here's your pay, and my thanks with it.",
    # phase 9: the cart and the lost
    "notice.mechanical.find.where": "Last seen to the %s, some %s blocks out.",
    "notice.mechanical.dir.north": "north", "notice.mechanical.dir.north_east": "north-east", "notice.mechanical.dir.east": "east",
    "notice.mechanical.dir.south_east": "south-east", "notice.mechanical.dir.south": "south", "notice.mechanical.dir.south_west": "south-west",
    "notice.mechanical.dir.west": "west", "notice.mechanical.dir.north_west": "north-west",
    "message.mechanical.notice.cart": "The cart for %s waits outside the wall. Stay with it on the road",
    "talk.mechanical.notice.found": "Oh, thank the stars! I lost the path and then my nerve. Take me home, I'll stay close behind you.",
    "talk.mechanical.notice.lost": "I can't find my way home. If you're going to the town, tell them where I am?",
    # phase 10: the residents' requests
    "talk.mechanical.request.none": "That's kind of you, but I've all I need just now.",
    "talk.mechanical.request.ask": "The store's run dry of what I work with. If you could bring me %s %s, I'd not forget it.",
    "talk.mechanical.request.thanks": "%s! Just what I needed. You'll find my prices kinder from now on.",
    "talk.mechanical.request.harvest": "The grain won't wait and my back's not what it was. Cut what's ripe on my fields and sow it again, %s sheaves or so. Nobody will stop you.",
    # phase 11: the defence
    "item.mechanical.watch_badge": "Watch Badge",
    "talk.mechanical.watch.nothing": "Quiet watch tonight.",
    "talk.mechanical.watch.dawn": "%s of them you cut down, I saw it. Come and see me at dawn, when the night is over, and I'll pay you.",
    "talk.mechanical.watch.paid": "%s of them, and the town still standing. Here's the watch's pay: %s.",
    "talk.mechanical.watch.badge": "%s more, and that's three nights you've stood with us. Here's %s, and wear this. You're one of the watch now.",
    "message.mechanical.watch.alarm": "The bell of %s rings: the town is attacked",
    # phase 12: the lord's chain
    "item.mechanical.letters_patent": "Letters Patent",
    "title.mechanical.baron": "%s, Baron of %s",
    "title.mechanical.baroness": "%s, Baroness of %s",
    "message.mechanical.title.taken": "%s already has a Baron. The oath is not yours to swear",
    "message.mechanical.title.locked": "The house of the Baron of %s. Its doors are shut to you",
    "message.mechanical.title.not_yours": "These letters name another",
    "message.mechanical.title.styled": "You are now styled %s",
    "quest.mechanical.mayor.barrow": "The Barrow's Master",
    "quest.mechanical.mayor.barrow.story": "\"Something keeps the dead walking in the old ruins out past our fields. A Necromancer, or one of the rune-marked Draugr. Put an end to it.\"",
    "quest.mechanical.mayor.barrow.task": "Slay a Necromancer or a Runic Draugr within 600 blocks of the town",
    "quest.mechanical.mayor.bloodmoon": "Under the Red Moon",
    "quest.mechanical.mayor.bloodmoon.story": "\"When the moon turns red the dead come to our wall in hundreds. Stand with the watch through such a night, and I will know what you are.\"",
    "quest.mechanical.mayor.bloodmoon.task": "Defend the town through a Blood Moon (three or more kills) and take the watch's pay at dawn",
    "quest.mechanical.mayor.tithe": "The Tithe",
    "quest.mechanical.mayor.tithe.story": "\"A lord's men must be paid and his walls kept. Those who would stand among the town's nobles give their tithe to the castle first.\"",
    "quest.mechanical.mayor.tithe.task": "Pay ten Gold Coins to the castle",
    "quest.mechanical.mayor.fealty": "The Oath of Fealty",
    "quest.mechanical.mayor.fealty.story": "\"Kneel, friend of this town. Swear to hold it as I do, and rise its Baron, with a house of your own by the square.\"",
    "quest.mechanical.mayor.fealty.task": "Be the town's best friend (standing 80) and swear fealty",
    "message.mechanical.request.harvested": "%s sheaves cut: the farmer thanks you",
}
for job, name in {"miller": "Miller", "baker": "Baker", "smith_help": "Smelter", "smith": "Smith", "sawyer": "Sawyer",
                  "carpenter": "Carpenter", "weaver": "Weaver", "tanner": "Tanner", "innkeeper": "Innkeeper", "fisher": "Fisher",
                  "shepherd": "Shepherd", "milker": "Dairyman", "farmer": "Farmer", "steward": "Steward", "storekeeper": "Storekeeper",
                  "stablemaster": "Stablemaster", "lord": "Lord", "lady": "Lady"}.items():
    lang["notice.mechanical.poster." + job] = name

lp = A / "lang/en_us.json"
data = json.loads(lp.read_text(encoding="utf-8"))
data.update(lang)
lp.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
print("town quests:", len(lang), "lang keys")
