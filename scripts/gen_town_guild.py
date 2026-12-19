"""The town guilds' membership, training, goods and tasks (village/GuildRanks, GuildYard, GuildTraining, GuildGoods, GuildQuests;
docs/town-life-plan.md phases 5-7): the Guild Badges (Charm slot) and Guild Cloaks (Cloak slot: item sprite, worn mantle layer,
cape, equipment asset), their item models, the cloak repair tag and the lang lines. The Charm and Cloak slot tags list them in
scripts/gen_equipment.py. Run any time with plain python (PIL): python scripts/gen_town_guild.py"""
import json
import math
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent / "src/main/resources"
A, D = ROOT / "assets/mechanical", ROOT / "data"
TEX = A / "textures"


def w(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def rgb(h, a=255):
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)


OUT = rgb("24160e")
# per guild: cloth dark/mid/light, trim dark/mid/light (the badge's metal too), emblem
KINDS = {
    "magic": dict(cloth=[rgb("2a2058"), rgb("3f3086"), rgb("5a47b0"), rgb("7a66d0")], trim=[rgb("7d8296"), rgb("b8bdd0"), rgb("eef0fa")],
                  emblem=[rgb("8a5cf0"), rgb("c8a8ff"), rgb("fff4ff")]),
    "archery": dict(cloth=[rgb("1e3d1e"), rgb("2f5a2c"), rgb("46793c"), rgb("62985a")], trim=[rgb("8a5a22"), rgb("c88e3a"), rgb("f2cc78")],
                    emblem=[rgb("6e4a26"), rgb("d8d2c0"), rgb("ffffff")]),
    "melee": dict(cloth=[rgb("4e0f14"), rgb("7a1a1e"), rgb("a52a2a"), rgb("c84a42")], trim=[rgb("5c626e"), rgb("9aa2b0"), rgb("dfe5ee")],
                  emblem=[rgb("6a6f7a"), rgb("d0d6e0"), rgb("ffffff")]),
}
# each guild's mark, 7 by 7: e dark, E mid, L light
MARKS = {
    "magic": ["...L...",
              "...E...",
              "..eEe..",
              "LEELEEL",
              "..eEe..",
              "...E...",
              "...L..."],
    "archery": ["....LLL",
                ".....EL",
                "....E.L",
                "...E...",
                "..E....",
                "ee.....",
                "ee....."],
    "melee": ["...L...",
              "...L...",
              "...E...",
              "...E...",
              ".eEEEe.",
              "...e...",
              "...e..."],
}


def mark(img, kind, x0, y0, pal=None):
    pal = pal or KINDS[kind]["emblem"]
    for y, row in enumerate(MARKS[kind]):
        for x, ch in enumerate(row):
            if ch != ".":
                img.putpixel((x0 + x, y0 + y), {"e": pal[0], "E": pal[1], "L": pal[2]}[ch])


# ---------------------------------------------------------------- the badges: a ribboned medal, the guild's metal round its field
RIBBON = ["................",
          "....oo....oo....",
          "...oabo..obao...",
          "...oabbooabbo...",
          "....oabbbbao....",
          ".....oaccao.....",
          "......oMMo......"]


def badge(kind):
    k = KINDS[kind]
    img = Image.new("RGBA", (16, 16))
    pal = {"o": OUT, "a": k["cloth"][1], "b": k["cloth"][2], "c": k["cloth"][3], "M": k["trim"][1]}
    for y, row in enumerate(RIBBON):
        for x, ch in enumerate(row):
            if ch != ".":
                img.putpixel((x, y), pal[ch])
    cx, cy = 7.5, 10.5
    for y in range(5, 16):
        for x in range(16):
            d = math.hypot(x - cx, y - cy)
            if d > 5.3:
                continue
            if d > 4.5:
                img.putpixel((x, y), OUT)
            elif d > 3.6:  # the rim, lit from the top left
                lit = (x - cx) + (y - cy)
                img.putpixel((x, y), k["trim"][2] if lit < -2.0 else k["trim"][0] if lit > 2.0 else k["trim"][1])
            else:
                img.putpixel((x, y), k["cloth"][0] if d > 2.8 else k["cloth"][1])
    small = {"magic": ["..L..", ".eEe.", "LEEEL", ".eEe.", "..L.."],
             "archery": ["..L..", ".LEL.", "..E..", "..E..", ".eEe."],
             "melee": ["..L..", "..L..", "..E..", "LEEEL", "..e.."]}[kind]
    for y, row in enumerate(small):
        for x, ch in enumerate(row):
            if ch != ".":
                img.putpixel((5 + x, 8 + y), {"e": k["trim"][0], "E": k["trim"][1], "L": k["trim"][2]}[ch])
    img.putpixel((5, 7), (255, 255, 255, 200))  # a glint on the rim
    return img


# ---------------------------------------------------------------- the cloaks: a hooded mantle clasped at the throat
CLOAK = ["................",
         "......oooo......",
         ".....oHHHHo.....",
         "....oHHssHHo....",
         "....oHskksHo....",
         "....oHskksHo....",
         "...ocHHTTHHco...",
         "..occcbTTbccco..",
         "..occcbllbccco..",
         "..occbcllcbcco..",
         ".occcbcllcbccco.",
         ".occbccllccbcco.",
         ".ocbcccllcccbco.",
         "occbcccllcccbcco",
         "odddddddLddddddo",
         ".oooooooooooooo."]


def cloak_icon(kind):
    k = KINDS[kind]
    img = Image.new("RGBA", (16, 16))
    dark = tuple(max(0, v - 22) for v in k["cloth"][0][:3]) + (255,)
    pal = {"o": OUT, "H": k["cloth"][2], "s": k["cloth"][1], "k": dark, "c": k["cloth"][1], "b": k["cloth"][0], "l": dark,
           "T": k["trim"][2], "d": k["trim"][1], "L": k["trim"][2]}
    for y, row in enumerate(CLOAK):
        assert len(row) == 16, row
        for x, ch in enumerate(row):
            if ch != ".":
                img.putpixel((x, y), pal[ch])
    for y in range(7, 14):  # light on the cloth just right of each fold
        for x in range(1, 15):
            if CLOAK[y][x] == "c" and CLOAK[y][x - 1] == "b":
                img.putpixel((x, y), k["cloth"][2])
    return img


def cape(kind):
    """The cape (64 by 32, the vanilla cape's faces): outer face at 1,1 with folds, the guild's mark and a trimmed hem; lining at 12,1."""
    k = KINDS[kind]
    img = Image.new("RGBA", (64, 32))
    for x in range(10):
        for y in range(16):
            fold = (x + (y // 6)) % 3
            c = k["cloth"][2] if fold == 0 and y < 13 else k["cloth"][0] if fold == 2 else k["cloth"][1]
            if y >= 14:
                c = k["trim"][1] if y == 14 else k["trim"][0]
            if x in (0, 9) and y < 14:
                c = k["trim"][1]
            img.putpixel((1 + x, 1 + y), c)
            img.putpixel((12 + x, 1 + y), k["cloth"][0] if y < 14 else k["trim"][0])  # the lining
        img.putpixel((1 + x, 0), k["trim"][1])
        img.putpixel((11 + x, 0), k["trim"][0])
    for y in range(16):
        img.putpixel((0, 1 + y), k["trim"][1] if y < 14 else k["trim"][0])
        img.putpixel((11, 1 + y), k["trim"][1] if y < 14 else k["trim"][0])
    # the mark on a field of the trim, between the shoulders
    for x in range(1, 10):
        for y in range(3, 12):
            if 1 < x < 9 and 3 < y < 12:
                img.putpixel((x + 1, y), k["cloth"][0])
    mark(img, kind, 3, 4, [k["trim"][0], k["trim"][1], k["trim"][2]])
    return img


def mantle(kind):
    """The worn layer (64 by 32): the mantle over the shoulders and the top of the arms, its edges down the front, the clasp."""
    k = KINDS[kind]
    img = Image.new("RGBA", (64, 32))
    c0, c1, c2 = k["cloth"][0], k["cloth"][1], k["cloth"][2]
    for x in range(20, 28):  # the top of the body: the shoulders
        for y in range(16, 20):
            img.putpixel((x, y), c2 if y == 16 else c1)
    for face, front in ((20, True), (32, False)):  # body front and back
        for x in range(8):
            for y in range(12):
                edge = x in (0, 7)
                if y < 3 or (front and edge) or (not front and y < 12):
                    shade = c2 if y == 0 else c0 if (edge and y > 3) else c1
                    if y == 2 or (not front and y == 11):
                        shade = k["trim"][1]
                    img.putpixel((face + x, 20 + y), shade)
        if front:
            img.putpixel((face + 3, 22), k["trim"][2])
            img.putpixel((face + 4, 22), k["trim"][1])
            img.putpixel((face + 3, 23), k["trim"][0])
            img.putpixel((face + 4, 23), k["trim"][0])
    for ax in (40, 32):  # both arms (right at 40,16, left at 32,48 is past this 32-high layer: the right arm's is mirrored)
        if ax != 40:
            continue
        for x in range(4, 8):
            for y in range(16, 20):
                img.putpixel((ax + x, y), c2)
        for x in range(16):
            for y in range(20, 24):
                img.putpixel((ax + x, y), k["trim"][1] if y == 23 else c1 if y < 22 else c0)
    return img


for kind in KINDS:
    badge(kind).save(TEX / f"item/guild_badge_{kind}.png")
    cloak_icon(kind).save(TEX / f"item/guild_cloak_{kind}.png")
    cape(kind).save(TEX / f"entity/cloak/guild_cloak_{kind}.png")
    mantle(kind).save(TEX / f"entity/equipment/humanoid/guild_cloak_{kind}.png")
    for item in (f"guild_badge_{kind}", f"guild_cloak_{kind}"):
        w(A / f"models/item/{item}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"mechanical:item/{item}"}})
        w(A / f"items/{item}.json", {"model": {"type": "minecraft:model", "model": f"mechanical:item/{item}"}})
    w(A / f"equipment/guild_cloak_{kind}.json", {"layers": {"humanoid": [{"texture": f"mechanical:guild_cloak_{kind}"}]}})
w(D / "mechanical/tags/item/repairs_guild_cloak.json", {"values": ["#minecraft:wool"]})


def tag_add(path, ids):
    """Adds ids to a tag other generators write too (gen_data.py writes these whole, so this runs after it)."""
    data = json.loads(path.read_text(encoding="utf-8"))
    data["values"] += [i for i in ids if i not in data["values"]]
    w(path, data)


tag_add(D / "minecraft/tags/item/arrows.json", ["mechanical:bodkin_arrow"])
tag_add(D / "minecraft/tags/item/enchantable/bow.json", ["mechanical:guild_longbow"])
tag_add(D / "minecraft/tags/item/enchantable/durability.json", ["mechanical:guild_longbow"])


# ---------------------------------------------------------------- the guild of the bow's goods
def bodkin():
    """The Bodkin Arrow: the Bronze Arrow's shaft and vanes under a long, narrow, square iron point and its socket."""
    img = Image.open(TEX / "item/bronze_arrow.png").convert("RGBA")
    for x in range(10, 16):
        for y in range(0, 7):
            if (x, y) != (10, 6):
                img.putpixel((x, y), (0, 0, 0, 0))
    L, M, Dk, S = rgb("dfe3ea"), rgb("969ca6"), rgb("464a54"), rgb("34302c")
    for xy, c in {(10, 5): S, (11, 5): S, (11, 4): M, (12, 4): Dk, (12, 3): M, (13, 3): Dk, (13, 2): L, (14, 2): Dk, (14, 1): L}.items():
        img.putpixel(xy, c)
    return img


YEW = {rgb("ce6c3e"): rgb("a8492c"), rgb("a2502c"): rgb("7e321e"), rgb("8a4124"): rgb("6a2a1a"), rgb("68301b"): rgb("461a10"),
       rgb("c06338"): rgb("98402a"), rgb("9b4c2a"): rgb("74301e"), rgb("602c19"): rgb("401810"), rgb("bc6137"): rgb("923e28"),
       rgb("604228"): rgb("23421f"), rgb("967046"): rgb("3f6e36")}  # the grip wrapped in the guild's green
BRASS, BRASS_D = rgb("e8c060"), rgb("a07a2c")


def longbow(frame):
    """The Guild Longbow: the Yew Longbow's frames in dark heartwood, its grip wrapped green, brass on the nocks and above the grip."""
    img = Image.open(TEX / f"item/yew_longbow{frame}.png").convert("RGBA")
    wood = []
    for x in range(16):
        for y in range(16):
            c = img.getpixel((x, y))
            if c in YEW:
                img.putpixel((x, y), YEW[c])
                if c not in (rgb("604228"), rgb("967046")):
                    wood.append((x, y))
    top = max(wood, key=lambda p: (p[0] - p[1], -p[1]))
    low = min(wood, key=lambda p: (p[0] - p[1], p[1]))
    img.putpixel(top, BRASS)
    img.putpixel(low, BRASS)
    grip = [p for p in wood if any(img.getpixel((p[0] + dx, p[1] + dy)) == rgb("3f6e36") for dx, dy in ((1, 0), (0, 1), (-1, 0), (0, -1))
                                   if 0 <= p[0] + dx < 16 and 0 <= p[1] + dy < 16)]
    if grip:
        img.putpixel(min(grip, key=lambda p: p[1]), BRASS_D)
    return img


bodkin().save(TEX / "item/bodkin_arrow.png")
w(A / "models/item/bodkin_arrow.json", {"parent": "minecraft:item/generated", "textures": {"layer0": "mechanical:item/bodkin_arrow"}})
for frame in ("", "_pulling_0", "_pulling_1", "_pulling_2"):
    longbow(frame).save(TEX / f"item/guild_longbow{frame}.png")
    w(A / f"models/item/guild_longbow{frame}.json", {"parent": "minecraft:item/bow", "textures": {"layer0": f"mechanical:item/guild_longbow{frame}"}})
# the item definitions are the plain ones; gen_arrow_parts.py (run after this) lays the nocked arrow's parts into the pulling frames
w(A / "items/bodkin_arrow.json", {"model": {"type": "minecraft:model", "model": "mechanical:item/bodkin_arrow"}})
pull = lambda n: {"type": "minecraft:model", "model": f"mechanical:item/guild_longbow_pulling_{n}"}
w(A / "items/guild_longbow.json", {"model": {"type": "minecraft:condition", "property": "minecraft:using_item",
                                             "on_false": {"type": "minecraft:model", "model": "mechanical:item/guild_longbow"},
                                             "on_true": {"type": "minecraft:range_dispatch", "property": "minecraft:use_duration", "scale": 1 / 30,
                                                         "entries": [{"threshold": 0.65, "model": pull(1)}, {"threshold": 0.9, "model": pull(2)}],
                                                         "fallback": pull(0)}}})

GUILD = {"magic": "Guild of the Circle", "archery": "Guild of the Bow", "melee": "Guild of the Blade"}
lang = {
    "guild.mechanical.kind.magic": GUILD["magic"],
    "guild.mechanical.kind.archery": GUILD["archery"],
    "guild.mechanical.kind.melee": GUILD["melee"],
    "guild.mechanical.rank.none": "Stranger",
    "guild.mechanical.rank.apprentice": "Apprentice",
    "guild.mechanical.rank.journeyman": "Journeyman",
    "guild.mechanical.rank.adept": "Adept",
    "guild.mechanical.rank.master": "Master",
    "guild.mechanical.title": "%s of the %s",
    "item.mechanical.guild_badge_magic": "Badge of the Circle",
    "item.mechanical.guild_badge_archery": "Badge of the Bow",
    "item.mechanical.guild_badge_melee": "Badge of the Blade",
    "item.mechanical.guild_cloak_magic": "Cloak of the Circle",
    "item.mechanical.guild_cloak_archery": "Cloak of the Bow",
    "item.mechanical.guild_cloak_melee": "Cloak of the Blade",
    "item.mechanical.bodkin_arrow": "Bodkin Arrow",
    "item.mechanical.guild_longbow": "Guild Longbow",
    "gui.mechanical.tribe_dialog.trial": "Take the trial",
    "gui.mechanical.tribe_dialog.train": "Train an hour",
    "message.mechanical.guild.rank": "You are now %s",
    "message.mechanical.guild.trial.magic": "The trial: strike the yard's targets with %s spells within %s seconds",
    "message.mechanical.guild.trial.archery": "The trial: ten arrows at the butts, %s points or more, within %s seconds",
    "message.mechanical.guild.trial.melee": "The trial: spar until one of you is down to half (their blows: %s tenths of a heart), within %s seconds",
    "message.mechanical.guild.trial.magic.contest": "The contest: %s spells on the targets within %s seconds",
    "message.mechanical.guild.trial.archery.contest": "The contest: ten arrows, %s points or more, within %s seconds",
    "message.mechanical.guild.trial.melee.contest": "The contest: a hard bout (their blows: %s tenths of a heart), within %s seconds",
    "message.mechanical.guild.trial.score.magic": "Struck! (%s) %s / %s",
    "message.mechanical.guild.trial.score.archery": "%s points: %s / %s",
    "message.mechanical.guild.trial.passed": "Passed! (%s of %s)",
    "message.mechanical.guild.trial.failed": "Not this time (%s of %s)",
    "talk.mechanical.town_guild.magic.master.train": "We open our circle only to those who already know a little of the art. Come back when your Magic is at level %s, and I will test you.",
    "talk.mechanical.town_guild.magic.master.invite": "I can feel it on you: you have cast before. Take the trial, then. Strike our targets %s times with your spells inside a minute.",
    "talk.mechanical.town_guild.magic.master.trial": "Go on. The targets will not strike themselves.",
    "talk.mechanical.town_guild.magic.master.member": "Welcome back, %s. The circle remembers you.",
    "talk.mechanical.town_guild.magic.master.welcome": "\"Your name goes in our book. Welcome to the circle, Apprentice.\"",
    "talk.mechanical.town_guild.archery.master.train": "We take on those who can already draw a bow. Come back when your Archery is at level %s, and I will test you.",
    "talk.mechanical.town_guild.archery.master.invite": "That is a steady hand. Take the trial: ten arrows at the butts, and %s points or better. The middle is worth ten.",
    "talk.mechanical.town_guild.archery.master.trial": "Ten arrows. Breathe out before you loose.",
    "talk.mechanical.town_guild.archery.master.member": "Welcome back, %s. Your lane is free.",
    "talk.mechanical.town_guild.archery.master.welcome": "\"Your name is on the roll. Welcome to the guild, Apprentice.\"",
    "talk.mechanical.town_guild.melee.master.train": "The yard is no place to learn which end of the blade to hold. Come back when your Melee is at level %s, and I will test you.",
    "talk.mechanical.town_guild.melee.master.invite": "You carry yourself like someone who has fought. Take the trial: spar in the yard until one of you is down to half. Nobody dies here.",
    "talk.mechanical.town_guild.melee.master.trial": "Keep your guard up. They will not go easy on you.",
    "talk.mechanical.town_guild.melee.master.member": "Welcome back, %s. The yard is yours.",
    "talk.mechanical.town_guild.melee.master.welcome": "\"Good. You stood your ground. Welcome to the guild, Apprentice.\"",
    "talk.mechanical.town_guild.melee.master.rest": "\"You are hurt already. Rest, then come back for your bout.\"",
    "message.mechanical.guild.train.poor": "An hour in the yard costs %s copper",
    "message.mechanical.guild.train.capped": "The yard has nothing more to teach you past level %s: the rest you learn out in the world",
    "message.mechanical.guild.train.tired": "Enough for today: the yard has taught you all it can until tomorrow (%s XP)",
    "message.mechanical.guild.train.begun.magic": "An hour at the targets (%s copper): every spell that strikes them teaches you",
    "message.mechanical.guild.train.begun.archery": "An hour at the butts (%s copper): every arrow teaches you, the nearer the middle the more",
    "message.mechanical.guild.train.begun.melee": "An hour at the straw men (%s copper): every blow with a weapon teaches you",
    "message.mechanical.guild.shop.empty": "The guild has nothing for your rank and age yet",
}
# the guilds' tasks (village/GuildQuests.java): name, story, and for hunts and contests what to do
QUESTS = {
    "magic": [
        ("dust", "Dust for the Circle", "Our wards eat Arcane Dust faster than we can grind it. Bring me eight measures, Apprentice.", None),
        ("draugr", "Laying the Dead", "The dead walk the roads at night. A mage must look on them without fear. Lay ten Draugr to rest.", "Slay 10 Draugr"),
        ("contest_1", "The Apprentice's Contest", "Show the circle what you have learned: strike the yard's targets ten times with your spells inside a minute.", "Hand in to begin, then strike the targets 10 times in 60 s"),
        ("moonwood", "Moonwood", "The wild trees hold the moon in their grain. Bring four rough logs of Moonwood for the circle's staves.", None),
        ("mara", "The Night Riders", "Mara sit on sleepers' chests and drink their dreams. Put three of them out of the world.", "Slay 3 Mara"),
        ("contest_2", "The Journeyman's Contest", "Fourteen strikes on the targets inside a minute. Journeymen have done it with their eyes closed. Almost.", "Hand in to begin, then strike the targets 14 times in 60 s"),
        ("flawless", "A Flawless Stone", "The master's staff wants a stone without a single flaw. Bring one Flawless Amethyst.", None),
        ("necromancer", "The Necromancer", "Someone has learned our art and turned it to raising the dead. End them, and the circle's name is clean again.", "Slay a Necromancer"),
        ("contest_3", "The Adept's Contest", "Eighteen strikes inside a minute. Do it, and you sit with the masters of the circle.", "Hand in to begin, then strike the targets 18 times in 60 s"),
    ],
    "archery": [
        ("feathers", "Fletching", "The fletchers never have enough. Bring thirty-two feathers to the guild's bench.", None),
        ("draugr", "Arrows for the Dead", "Draugr walk too near the roads. Ten of them, and mind you hit the head.", "Slay 10 Draugr"),
        ("contest_1", "The Apprentice's Contest", "Ten arrows at the butts, sixty-eight points or better. The middle is worth ten.", "Hand in to begin, then 10 arrows for 68 points"),
        ("eagle", "Eagle Feathers", "A master's arrows fly true on nothing less. Bring eight eagle feathers.", None),
        ("gast", "Shooting Shadows", "A Gast is hard to see and harder to hit. Bring down three of them.", "Slay 3 Gasts"),
        ("contest_2", "The Journeyman's Contest", "Ten arrows, seventy-six points. The wind does not care that you are nervous.", "Hand in to begin, then 10 arrows for 76 points"),
        ("staves", "Yew for the Bowyer", "The guild's bowyer needs good yew. Bring four Yew Staves.", None),
        ("mother", "The Mother Phantom", "The Mother of the phantoms flies over the land at night. Bring her down, and every archer in the guild will know your name.", "Slay the Mother Phantom"),
        ("contest_3", "The Adept's Contest", "Ten arrows, eighty-four points. A master's score.", "Hand in to begin, then 10 arrows for 84 points"),
    ],
    "melee": [
        ("leather", "Leather for the Yard", "The straw men need new harness, the grips new wraps. Bring sixteen leather.", None),
        ("draugr", "Fifteen Draugr", "Blades are for the dead that walk, not for each other. Put down fifteen Draugr.", "Slay 15 Draugr"),
        ("contest_1", "The Apprentice's Contest", "A bout in the yard, and this time they hit harder. Bring your partner down to half before you fall to half.", "Hand in to begin, then win the bout"),
        ("runic", "Runic Draugr", "Some of the dead wear runes cut into their armour. Three of those.", "Slay 3 Runic Draugr"),
        ("mara", "The Night Riders", "The Mara trouble the town's sleep. Three of them, and the town will sleep better.", "Slay 3 Mara"),
        ("contest_2", "The Journeyman's Contest", "Another bout, a harder partner. Keep your guard up.", "Hand in to begin, then win the bout"),
        ("necromancer", "The Necromancer", "The one who raises the dead hides behind them. Cut through, and end it.", "Slay a Necromancer"),
        ("mother", "The Mother Phantom", "Even a blade can reach the Mother of the phantoms, when she comes down to feed. Bring her down.", "Slay the Mother Phantom"),
        ("contest_3", "The Adept's Contest", "The hardest bout the yard can give. Win it, and you are one of the masters of the blade.", "Hand in to begin, then win the bout"),
    ],
}
for kind, quests in QUESTS.items():
    for qid, name, story, task in quests:
        lang[f"quest.mechanical.guild_{kind}.{qid}"] = name
        lang[f"quest.mechanical.guild_{kind}.{qid}.story"] = story
        if task:
            lang[f"quest.mechanical.guild_{kind}.{qid}.task"] = task
    words = f"gui.mechanical.guild_{kind}_quests."
    lang[words + "line"] = "THE GUILD'S TASKS"
    lang[words + "done_title"] = "Master of the " + GUILD[kind].split(" of the ")[1]
    lang[words + "all_done"] = "\"There is nothing left the guild can ask of you. Your name stands with the masters.\""
    lang[words + "closed_title"] = "Not a Member"
    lang[words + "closed"] = "\"Pass the trial first.\""
    lang[words + "standing"] = "Rank %2$s of 4"
lang["message.mechanical.guild.quest.done"] = "Guild task done: %s"
lang["message.mechanical.guild.quest.contest"] = "Contest won! Hand it in to the guild's master"
lang["message.mechanical.guild.quest.hunt"] = "Guild hunt: %s / %s"

lp = A / "lang/en_us.json"
data = json.loads(lp.read_text(encoding="utf-8"))
data.update(lang)
lp.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
print("town guild: badges, cloaks,", len(lang), "lang keys")
