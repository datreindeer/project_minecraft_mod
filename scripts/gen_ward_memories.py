"""Memories of the Warded Wood (people/WardMemories.java, docs/warded-wood-ruins-plan.md §5). Draws the Weathered Letter, the three
Old Ward Insignia (badge, shield fragment, rusted helm) and the two carved wall stones (Stone Bricks for The Old Ward, Dolomite
Bricks for Highwatch, scratched with tally marks, a heart and letters); writes their models, item definitions, blockstates,
block loot, pickaxe and blocks_motion tags, Highwatch's chest loot (chests/highwatch), and the lang: the twelve letters' pages,
the sixteen carvings, Eldrin's translation and both elders' insignia stories. Needs the patched jar (vanilla stone_bricks.png).
Chain: after gen_scrolls, before gen_block_items.
Run: python scripts/gen_ward_memories.py
"""
import glob
import io
import json
import zipfile
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
A, D = RES / "assets/mechanical", RES / "data"
M = "mechanical:"


def w(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8", newline="\n")


def sprite(rows, palette):
    assert len(rows) == 16 and all(len(r) == 16 for r in rows), rows
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != ".":
                im.putpixel((x, y), (*palette[ch], 255))
    return im


# ---------------------------------------------------------------- items
# a folded sheet gone brown at the edges, lines of runes, a broken red seal
LETTER = [
    "................",
    "................",
    "..oooooooooooo..",
    ".oppppqpppppprro",
    ".opiipiiipippqro",
    ".oppppppppppqrro",
    ".opiiipiipiiqqro",
    ".opppppppppppqro",
    ".opiipiiippdsdro",
    ".oqpppppppdSssdo",
    ".oqiiipiiqdsssdo",
    ".orqqqpqqqqdsd.o",
    ".orrrrqqqqqrrd.o",
    "..oooooooooooo..",
    "................",
    "................",
]
LETTER_COLOURS = {"o": (78, 58, 36), "p": (222, 204, 160), "q": (196, 172, 124), "r": (160, 130, 86), "i": (92, 74, 54),
                  "d": (98, 24, 22), "s": (160, 40, 34), "S": (214, 96, 78)}
# a round badge of tarnished bronze: the tower over the line of the Ward, green in the hollows
BADGE = [
    "................",
    ".....oooooo.....",
    "...ooHhhhhhoo...",
    "..oHhhhgghhhbo..",
    "..ohhhhTThhhbo..",
    ".oHhhhTTTThhhbo.",
    ".ohhhhTggThhhbo.",
    ".ohhhhTTTThhgbo.",
    ".ohghhTTTThhhbo.",
    ".ohhLLLLLLLLhbo.",
    ".ohhhhhhhhhhhbo.",
    "..ohhhgghhhhbo..",
    "..obhhhhhhhbbo..",
    "...oobbbbbboo...",
    ".....oooooo.....",
    "................",
]
BADGE_COLOURS = {"o": (54, 40, 26), "H": (214, 170, 104), "h": (168, 124, 66), "b": (116, 82, 44), "g": (88, 132, 106),
                 "T": (232, 196, 128), "L": (232, 196, 128)}
# a broken corner of a linden shield: the iron rim and its rivets, the red band, splintered edge
SHIELD = [
    "................",
    ".kkkkkkkkkkkk...",
    ".kRwwwwwwwwRk...",
    ".kwwwWwwwwwwk...",
    ".kwrrrrrrrrrk...",
    ".kwrRrrrrrrrk...",
    ".kwwwwwwwwwk....",
    ".kwWwwwwwwk.....",
    ".kwwwwwwWw......",
    ".kRwwwwwww......",
    ".kwwwwww.w......",
    ".kwwwWw.........",
    ".kwwww..........",
    ".kRww...........",
    ".kww............",
    "................",
]
SHIELD_COLOURS = {"k": (70, 52, 44), "R": (180, 110, 62), "w": (150, 112, 70), "W": (118, 86, 52), "r": (150, 46, 38)}
# a nasal helm on its side, rust over iron
HELM = [
    "................",
    "................",
    "......oooo......",
    "....ooiiiiio....",
    "...oiiIirriio...",
    "..oiIiirriiiio..",
    "..oiiirriiRiio..",
    ".oiiiriiiiiiiio.",
    ".oRRRRRRRRRRRRo.",
    ".oiiio.ii.oiiio.",
    ".oiio..ii..oiio.",
    "..oo...ii...oo..",
    ".......io.......",
    "........o.......",
    "................",
    "................",
]
HELM_COLOURS = {"o": (40, 30, 28), "i": (98, 88, 84), "I": (150, 140, 132), "r": (148, 74, 36), "R": (118, 60, 32)}

ITEMS = {
    "weathered_letter": ("Weathered Letter", LETTER, LETTER_COLOURS),
    "old_ward_insignia": ("Old Ward Insignia", BADGE, BADGE_COLOURS),
    "ward_shield_fragment": ("Ward Shield Fragment", SHIELD, SHIELD_COLOURS),
    "rusted_warden_helm": ("Rusted Warden's Helm", HELM, HELM_COLOURS),
}


# ---------------------------------------------------------------- carved stones
# scratches: '#' cut (dark), '+' its lit lower lip; tally marks on the top course, a heart and two letters below
CARVE = [
    "................",
    "..#.#.#.#.#.....",
    "..#.#.#.#.#.....",
    "..+.+.+.+.+.....",
    "................",
    "................",
    "..........#..#..",
    ".#.#......##.#..",
    "#.#.#.....#.##..",
    "#...#.....#..#..",
    ".#.#............",
    "..#...........#.",
    "..+..........#..",
    ".......#.#..#...",
    "........#..#....",
    "........+.+.....",
]


def carved(base):
    im = base.convert("RGBA").copy()
    for y, row in enumerate(CARVE):
        for x, ch in enumerate(row):
            r, g, b, a = im.getpixel((x, y))
            k = 0.58 if ch == "#" else 1.18 if ch == "+" else None
            if k:
                im.putpixel((x, y), (min(255, round(r * k)), min(255, round(g * k)), min(255, round(b * k)), a))
    return im


def vanilla(path):
    jar = sorted(glob.glob(str(ROOT / "build/moddev/artifacts/minecraft-patched-*-merged.jar")))[-1]
    with zipfile.ZipFile(jar) as z:
        return Image.open(io.BytesIO(z.read(path)))


CARVED = {  # block: (name, base texture id, base image)
    "carved_stone_bricks": ("Carved Stone Bricks", "minecraft:block/stone_bricks", lambda: vanilla("assets/minecraft/textures/block/stone_bricks.png")),
    "carved_dolomite_bricks": ("Carved Dolomite Bricks", M + "block/dolomite_bricks", lambda: Image.open(A / "textures/block/dolomite_bricks.png")),
}


# ---------------------------------------------------------------- text
LETTERS = [
    ["To my sister Elsa in Kingsreach,\n\nThe harvest is in and the barns are full, thank the gods. Wilm has the east tower this month. "
     "He writes that the men are quiet up there, which is not like them. They have stopped singing at the change of watch.",
     "Hob the smith asks after your husband's debt. I told him you would pay at Midwinter. Do not make a liar of me.\n\n"
     "Your loving sister,\nMaud of Ashford"],
    ["Mother,\n\nDo not worry for me. The wall is the wall and it has stood a thousand years. But Osric saw something out past the "
     "cleared ground at dusk, and he will not say what. He sat by the fire all night with his back to the stones.",
     "The captain says it was a bear. Osric has hunted bears since he could walk.\n\nSend wool if you can. The nights are cold on the "
     "wall.\n\nYour son,\nTam"],
    ["Highwatch. The watch book.\n\nHarvestmoon, the 3rd. Fire on the east hills at the second bell. Answered. No cause sent. Basket "
     "kept lit till dawn.\n\nThe 4th. The same. Answered.\n\nThe 5th. The same. Answered."],
    ["To the Ward-Keeper, from Hob, smith at Ashford.\n\nYou ask for forty spearheads by the new moon and bars for the east gate. "
     "I have not the iron for half of it. I have told your man so twice. He says to melt down the ploughshares.",
     "If I melt the ploughshares, who ploughs in spring?\n\nI will do it. But I want it written that I asked.\n\nHob"],
    ["Papa,\n\nMama says you can not come home for Midwinter. I am being good. I fed the goat. Last night the beacon horn blew and "
     "blew and Mama let me sleep in her bed.\n\nIs the wall very high? Is it higher than the big oak?\n\nCome home soon.\nYour Ilse"],
    ["Highwatch. The watch book.\n\nEleven nights now the beacons have burned, every hill from here to the east wall. Oil short. "
     "Sent to Ashford for tallow.",
     "Between the fourth and fifth bell the ground shook. Not long. The basket chains rang by themselves.\n\nThe dogs will not come "
     "out from under the stair."],
    ["To the Ward-Keeper, from the east tower.\n\nAt first light we went out past the cleared ground, six of us. The trees beyond "
     "it are broken. Not felled. Broken, high up, three times the height of a man, the tops all lying one way.",
     "There is no track that any of us can name. Aldwin went on further than I told him. He has come back, and he will not eat.\n\n"
     "We ask for more men. We ask for more oil.\n\nBrand, sergeant of the watch"],
    ["From the chapel at Ashford.\n\nThe people come every night now with candles, more than at any feast. Old Gerda says it is the "
     "end of things. I told her the Ward has stood a thousand years.",
     "At evening prayer the ground moved, and the bell rang once by itself, and nobody spoke after.\n\nI have tied up the bell rope. "
     "It did not help.\n\nFather Anselm"],
    ["Brother,\n\nWe are going west to Kingsreach with the cart, the cow and the children. Do not try to talk me out of it. I went up "
     "on the wall with the Keeper's levy and looked over. The forest out there is grey.",
     "Grey where it walked. Leaves down at midsummer, and no birds. Not one. Forty years I have lived by this forest and never heard "
     "it so quiet.\n\nCome with us. Bring the boys.\n\nEdric"],
    ["Margit,\n\nI put the forge out tonight, the first time in thirty years. The Keeper's men took the last of the iron. Jory has "
     "gone up to the wall with them. He is sixteen. He took my old hammer and I let him.",
     "If you can still get through to your father's, go, and take the little ones. Do not wait for me.\n\nHob"],
    ["Elsa, if this reaches you,\n\nWilm came home for one night. He did not speak. He held the children until morning and then went "
     "back up. The beacons have not been dark for a month. At night the ground shakes and the cups walk across the shelf.",
     "Half the town has gone west. We stay because Wilm stays.\n\nPray for us, and do not come here.\n\nMaud"],
    ["Highwatch. The watch book.\n\nNight. Every beacon lit, east to south. No answer from the east tower since dusk. The ground has "
     "not stopped. The trees past the clearing go down one after another, each one closer than the last.",
     "The men are on the stair. I have told them to keep the basket burning whatever comes.\n\nIt is at the wall now. I can see it "
     "over the"],
]

CARVINGS = [
    "OSRIC ♥ MAI",
    "IIII IIII IIII IIII IIII II",
    "Tam was here. Cold.",
    "Forty nights. Still nothing.",
    "A heart, and in it: W + M",
    "Come home, Jory",
    "The Keeper snores",
    "HOLD THE WALL",
    "Brand of the east tower, his watch",
    "IIII IIII IIII IIII IIII IIII IIII IIII",
    "Edda, born the spring the bridge was mended",
    "Third watch. No fire. No sleep.",
    "Little Ilse drew a goat here",
    "Aldwin owes me a sausage",
    "We saw it too",
    "Remember us",
]

TALK = {
    "talk.mechanical.eldrin.letters.some":
        "Letters in the old tongue. %s of them, by the look of it. I would rather not read them in pieces: a letter half understood is "
        "worse than none. They are numbered, twelve in all. Bring me every one and I will read them to you.",
    "talk.mechanical.eldrin.letters.translate.0":
        "Twelve. You found all twelve. Sit, then, and let an old man read. The old tongue is slow going, but I have had the practice.",
    "talk.mechanical.eldrin.letters.translate.1":
        "Letters, most of them. A wife in Ashford writing to her sister. A smith who had not the iron. A child who wanted to know if the "
        "wall was higher than the big oak. And the watch book of Highwatch, night after night.",
    "talk.mechanical.eldrin.letters.translate.2":
        "They were all afraid, and not one of them says of what. Something had been seen outside the wall. The beacons were lit night "
        "after night, on every hill. The ground shook in the dark. Out past the cleared ground the trees broke, high up, and the forest "
        "went grey where it walked.",
    "talk.mechanical.eldrin.letters.translate.3":
        "The last page is the watch at Highwatch. Every beacon lit, no answer from the east tower. The man says he can see it over "
        "the... and there it stops. Mid-sentence. They usually do.",
    "talk.mechanical.eldrin.letters.translate.4":
        "There. Now they will read for you as plain as they read for me. Take this as well. It was written by someone who knew more "
        "than I do, and it is better used than kept on my shelf.",
    "talk.mechanical.eldrin.insignia.old_ward_insignia":
        "A warden's insignia. The tower, and the line under it: that is the Ward itself. They wore these over the heart, so the dead "
        "could be told apart. I will keep it with the rolls. Thank you.",
    "talk.mechanical.eldrin.insignia.ward_shield_fragment":
        "Linden wood, an iron rim, and a band of red that was bright once. Every shield of the Ward was painted alike, so that from "
        "the towers a line of them looked like the wall itself had come down to fight. This one did not come home.",
    "talk.mechanical.eldrin.insignia.rusted_warden_helm":
        "A warden's helm, the nose guard bent. See how the rust is worse on the left? He stood the same post for years, with the wind "
        "on that side. Somebody knew him once.",
    "talk.mechanical.aldric.insignia.old_ward_insignia":
        "The tower and the line. My grandfather's grandfather wore one like it, or so we tell it. Leave it with me, it goes on the post "
        "by the fire with the others.",
    "talk.mechanical.aldric.insignia.ward_shield_fragment":
        "Linden. They cut the Ward's shields from our lindens. That's why the trees by the water are so old: each one was planted for "
        "a shield that went to the wall. Thank you for bringing it back.",
    "talk.mechanical.aldric.insignia.rusted_warden_helm":
        "We don't take these from the barrows, and you didn't, I can see. Out of the leaves, then. I'll set it where the wardens can "
        "find it. Go well, and keep your own head.",
}

LANG = {
    "tooltip.mechanical.weathered_letter.number": "Letter %s of %s",
    "tooltip.mechanical.weathered_letter.use": "Right-click to read",
}


def chest_loot():
    """Highwatch's chest: a few things the watch left (the letter and insignia come from WardMemories.stock)."""
    def item(name, weight, lo, hi):
        return {"type": "minecraft:item", "name": name, "weight": weight,
                "modifier": [{"type": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": lo, "max": hi}}]}
    return {"type": "minecraft:chest", "pools": [{"rolls": {"type": "minecraft:uniform", "min": 1, "max": 3}, "entries": [
        item("mechanical:plant_fibre", 6, 2, 5), item("minecraft:flint", 5, 1, 2), item("minecraft:stick", 5, 2, 4),
        item("minecraft:candle", 2, 1, 2), item("minecraft:charcoal", 3, 1, 3)]}],
        "random_sequence": M + "chests/highwatch"}


def main():
    lang_path = A / "lang/en_us.json"
    lang = json.loads(lang_path.read_text(encoding="utf-8"))
    for name, (title, rows, colours) in ITEMS.items():
        sprite(rows, colours).save(A / f"textures/item/{name}.png")
        w(A / f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": M + "item/" + name}})
        w(A / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": M + "item/" + name}})
        lang[f"item.mechanical.{name}"] = title
    for name, (title, base_id, base) in CARVED.items():
        carved(base()).save(A / f"textures/block/{name}.png")
        w(A / f"models/block/{name}.json", {"parent": "minecraft:block/cube_column", "textures": {"end": base_id, "side": M + "block/" + name}})
        w(A / f"blockstates/{name}.json", {"variants": {"": {"model": M + "block/" + name}}})
        w(A / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": M + "block/" + name}})
        w(D / f"mechanical/loot_table/blocks/{name}.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [
            {"type": "minecraft:item", "name": M + name}], "condition": {"type": "minecraft:survives_explosion"}}],
            "random_sequence": M + f"blocks/{name}"})
        lang[f"block.mechanical.{name}"] = title
    for tag in ("mineable/pickaxe", "blocks_motion_no_leaves"):
        p = D / f"minecraft/tags/block/{tag}.json"
        t = json.loads(p.read_text(encoding="utf-8"))
        t["values"] += [M + n for n in CARVED if M + n not in t["values"]]
        w(p, t)
    w(D / "mechanical/loot_table/chests/highwatch.json", chest_loot())
    assert len(LETTERS) == 12 and len(CARVINGS) == 16  # WardMemories.LETTERS, CARVINGS
    for n, pages in enumerate(LETTERS, 1):
        for k, page in enumerate(pages, 1):
            assert len(page) <= 300, (n, k, len(page))
            lang[f"lore.mechanical.ward_letter.{n}.page.{k}"] = page
    for n, line in enumerate(CARVINGS):
        lang[f"carving.mechanical.{n}"] = line
    lang.update(TALK)
    lang.update(LANG)
    lang_path.write_text(json.dumps(lang, indent=2, ensure_ascii=True) + "\n", encoding="utf-8", newline="\n")
    print("ward memories ok")


if __name__ == "__main__":
    main()
