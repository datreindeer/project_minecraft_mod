"""Usable furniture: the texts, recipes and loot behind stools you sit on, sleeping benches and cots you rest in, storage
pieces, the telescope and Eldrin's readable journal, notes and books (docs/ages/01-stone-age.md, Användbara möbler).

- lang (en_us): Eldrin's journal, notes and books (lore.mechanical.*, read page by page in the book screen until a key is
  missing), the rest/telescope messages and the moon phase names. Merged; existing keys keep their place.
- recipes for the four storage pieces (Stone Age materials only).
- chest loot tables chests/lindholt_trunk, lindholt_basket, eldrin_crate, eldrin_sacks (26.x keys: modifier, condition).
Advancements are in gen_advancements.py. Run anywhere before gen_advancements.py.
Run: python scripts/gen_usable_furniture.py
"""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
LANG = RES / "assets/mechanical/lang/en_us.json"
DATA = RES / "data/mechanical"
PAGE_MAX = 230  # about what a vanilla book page holds

# ---------------------------------------------------------------- lore

JOURNAL = [
    "Thaw, the 9th.\nThe roof leaks again over the shelf with the good books. Moved them. Moved myself. The Spirit on the old "
    "platform has begun to glow at night, as the records say she did before. Someone is coming.",
    "Sowing, the 2nd.\nCopied the last of the warden rolls. The old kings of Ealdmark raised the Old Ward a thousand years "
    "past. Nobody has kept it these two hundred. The rolls end mid-sentence. Rolls usually do.",
    "Blossom, the 20th.\nThree accounts, three hands, three centuries apart, and all speak of a dragon that ate the world "
    "and was put to sleep, not slain. Sleep is not a thing that lasts. Ask anyone my age.",
    "Midsun, the 11th.\nAldric came by with a hare and would not stay. He knows the Ward better than any book I own, and says "
    "so. He is right, which is tiresome. Whoever asks me about the wall, I send to Lindholt.",
    "Haymonth, the 30th.\nKingsreach still keeps its gates shut. A King behind one wall, and we behind another. If the "
    "prophecy is true he must hear it, and no letter of mine will reach him. It wants someone with good boots.",
    "Undated.\nTo whoever reads this, and the Spirit says someone will: the roads go to the mayors, and the mayors know the "
    "way. The Watchers, the Order and the Oak can open what I cannot. Take a candle. Take two.",
]

NOTES = [  # each note: its pages
    ["Things to buy:\n- candles (tallow, not the smoky kind)\n- ink, or soot and something to mix it in\n- bread, if "
     "Lindholt has any. They will not. Berries, then.\n- a new roof"],
    ["The cold below:\nA shallow cave is warm shelter on a winter night, for under the earth only the depth counts, not the "
     "season. Go deep and it grows cold again, colder than snow. Take furs and fire down the mines."],
    ["Months, so I stop forgetting:\nThaw, Sowing, Blossom.\nMidsun, Haymonth, Reaping.\nLeaffall, Hunting, Frostfall.\n"
     "Deepwinter, Wolfmoon, Snowmelt.\nThirty days to each. Fill the cellar before Frostfall."],
    ["When the moon goes red, bar the door.\nOn such nights the dead walk thick and hungry. A red haze rings the moon a few "
     "nights before, if you look through a good glass under open sky after dark."],
    ["Copied from a milestone by a gate in the Ward, worn nearly smooth:\n\nHERE ENDS THE WARDED WOOD\nKEEP THE LIGHT\nAND "
     "THE LIGHT KEEPS YOU\n\nThe last line is half gone. I may have guessed it."],
    ["A riddle the Lindholt children sing:\n\nWe stood a thousand years in a ring,\nwe fell for want of a watching thing,\n"
     "we drink the field and keep the wood.\nWhat are we?\n\n(The Ward. They always guess it.)"],
    ["Lindholt: five houses, fifteen souls. They neither sow nor herd; they hunt and gather. Hild trades herbs and dried "
     "berries, Eadwin meat and hides, both for copper.",
     "Do not wrong them. They will not raise a hand, but a house that grieves has nothing to say to you until its dead "
     "come home."],
    ["A sketch in charcoal, smudged: a standing stone, a tall shape drifting beside it, an arrow to a waystone.\n\n"
     "Underneath: Watchers. Do not ask what they guard against. Ask what they need of you."],
]

BOOKS = [
    ["A Short History of Ealdmark\nby Brother Osgar\n\nEaldmark was old before it had a name. The first kings came up the "
     "rivers with patience and little else, and where they stopped, they built.",
     "Kingsreach was their seat, and the roads were their reach. Every road in Ealdmark, it is said, runs to the King at last. "
     "Follow one far enough and you will find a gate. Whether it opens is another matter."],
    ["The Wardens of the Old Ward\nauthor unknown\n\nThey kept the towers for eight hundred years. They cut the forest back "
     "a bowshot from the wall and burned every new shoot, so the watch could see what came.",
     "No warden left his post without his lantern. The rolls do not say why, only that it was so, and that the lanterns lay "
     "in their coffers when the last of them went home. If they went home."],
    ["Herbs of the Wood\nas a hedge-woman of Lindholt taught them\n\nYarrow for cuts. Sorrel for a sour stomach. Wild garlic "
     "in spring under the beeches, found by the smell. Thyme on dry slopes, for the pot.",
     "Nettles sting and are worth it: soup in spring, thread from the stalks. Elderberries must be cooked, never eaten raw. "
     "Mushrooms are a study for the old and the patient. I am old. I am not patient."],
    ["On the Moon and Her Moods\nby Eldrin, unfinished\n\nShe has eight faces: full, waning, the half, the sliver, the dark, "
     "and back again, one face a night. Count from a full moon and you will not lose your place.",
     "Some nights she goes red. The old calendars mark them in a careful hand and say little else. A glass under open sky "
     "shows the haze some nights ahead. I have learned to bar the door."],
    ["Peoples of the Wilds\nby a trader who came back\n\nOut in the wilds live the tribes: camps of hide and bark, a fire at "
     "the heart, elders who remember. Bring meat, keep your spear low, and you may sit at their fire.",
     "Anger them and they come in the night. Befriend them and they may stand with you. The folk of the Ancient Oak are "
     "another thing, older and quieter. They remember what was never written down."],
    ["The Mason's Primer\nfor apprentices\n\nKnow your stone. Granite holds, limestone carves, slate splits clean, sandstone "
     "wears. Lay the big stones low and the small ones high. Never trust a wall that has not seen a winter.",
     "The Old Ward was built of whatever stone lay nearest, bound with a mortar the masons never wrote down. It stood a "
     "thousand years. Ours will be lucky to stand fifty."],
    ["The World Eater\na tale for small children\n\nOnce there was a dragon so big that the mountains were its back and the "
     "rivers ran down its scales. It was always hungry, and it ate the world, a bite at a time.",
     "The first people sang it to sleep with a song that has no end, and it sleeps still. When you hear thunder with no "
     "clouds, that is the World Eater turning over. Go to sleep now, and keep singing."],
    ["On the Turning of Seasons\nby Master Ceolwin\n\nThe year has four seasons of three months, and each month thirty "
     "days. Spring wakes the land, summer fills it, autumn takes it in.",
     "Winter is long and not kind. The geese fly from Frostfall, game grows thin, and the cold creeps into every hut without "
     "a fire. Dry and smoke your meat before the snow, and you will see the Thaw."],
]

MOON = ["Full Moon", "Waning Gibbous", "Last Quarter", "Waning Crescent", "New Moon", "Waxing Crescent", "First Quarter",
        "Waxing Gibbous"]


def pages(prefix, ps):
    return {f"{prefix}.page.{i}": p for i, p in enumerate(ps, 1)}


KEYS = {
    **pages("lore.mechanical.eldrin_journal", JOURNAL),
    **{k: v for n, ps in enumerate(NOTES) for k, v in pages(f"lore.mechanical.eldrin_note.{n}", ps).items()},
    **{k: v for n, ps in enumerate(BOOKS) for k, v in pages(f"lore.mechanical.eldrin_book.{n}", ps).items()},
    "message.mechanical.furniture_rest": "You stretch out on the furs and rest.",
    "entity.mechanical.furniture_seat": "Seat",
    "message.mechanical.telescope_bright": "The sky is too bright. Come back after dark.",
    "message.mechanical.telescope_no_sky": "Nothing but ceiling. The glass needs open sky.",
    "message.mechanical.telescope_moon": "The moon is a %s.",
    **{f"moon.mechanical.phase.{i}": name for i, name in enumerate(MOON)},
    "message.mechanical.telescope_blood_now": "The moon burns red. A Blood Moon is over you tonight.",
    "message.mechanical.telescope_blood_soon": "A red haze rings the moon: a Blood Moon in %s nights.",
    "message.mechanical.telescope_blood_tomorrow": "A red haze rings the moon: a Blood Moon tomorrow night.",
    "message.mechanical.telescope_blood_none": "The stars are calm. No Blood Moon this coming week.",
}
for k, v in KEYS.items():
    assert k.startswith(("message.", "moon.")) or len(v) <= PAGE_MAX, f"{k} is {len(v)} chars, over a book page"

# ---------------------------------------------------------------- recipes (Stone Age only)

PLANKS, CORD, TWINE, HIDE = "#minecraft:planks", "mechanical:cordage", "mechanical:twine", "mechanical:scraped_hide"
RECIPES = {  # result block -> (pattern, key)
    "castle_lindholt_hide_trunk": (["HCH", "P P", "PPP"], {"H": HIDE, "C": CORD, "P": PLANKS}),
    "castle_crate": (["PCP", "P P", "PCP"], {"P": PLANKS, "C": CORD}),
    "castle_sacks": (["TCT", "T T", "TTT"], {"T": TWINE, "C": CORD}),
    # the Bark Basket's grid with berries in it
    "castle_lindholt_berry_basket": (["RCR", "BRB", "BBB"], {"R": "#mechanical:dryable_berries", "C": CORD, "B": "#mechanical:barks"}),
}

# ---------------------------------------------------------------- chest loot: item, weight, min, max

LOOT = {
    "lindholt_trunk": [("mechanical:raw_hide", 5, 1, 2), ("mechanical:scraped_hide", 4, 1, 2), ("mechanical:cordage", 6, 1, 3),
                       ("mechanical:twine", 5, 1, 4), ("minecraft:flint", 6, 1, 4), ("mechanical:flint_knife", 2, 1, 1),
                       ("mechanical:bone_arrow", 4, 2, 6), ("mechanical:copper_coin", 4, 1, 3)],
    "lindholt_basket": [("mechanical:blueberries", 6, 2, 6), ("mechanical:lingonberries", 6, 2, 6),
                        ("mechanical:raspberries", 5, 2, 5), ("mechanical:hazelnuts", 5, 2, 5), ("mechanical:beechnuts", 4, 2, 5),
                        ("mechanical:chanterelle", 4, 1, 3), ("mechanical:wild_carrot", 4, 1, 3), ("mechanical:wild_garlic", 3, 1, 3),
                        ("mechanical:yarrow_leaves", 3, 1, 3), ("mechanical:thyme", 3, 1, 3)],
    "eldrin_crate": [("minecraft:paper", 6, 2, 6), ("minecraft:candle", 5, 1, 2), ("mechanical:soot_ink", 4, 1, 2),
                     ("minecraft:charcoal", 4, 1, 3), ("minecraft:feather", 3, 1, 3), ("minecraft:book", 2, 1, 1),
                     ("mechanical:flatbread", 4, 1, 3), ("mechanical:oatcakes", 3, 1, 3)],
    "eldrin_sacks": [("mechanical:barley_grain", 6, 2, 6), ("mechanical:oat_grain", 5, 2, 6), ("mechanical:einkorn_grain", 4, 2, 5),
                     ("mechanical:flour", 5, 1, 3), ("mechanical:dried_berries", 4, 1, 4), ("mechanical:dried_mushrooms", 3, 1, 3),
                     ("mechanical:jerky", 3, 1, 3), ("mechanical:dried_fish", 3, 1, 2)],
}


def item_exists(i):
    ns, path = i.lstrip("#").split(":")
    if i.startswith("#"):
        return ns == "minecraft" or (RES / f"data/{ns}/tags/item/{path}.json").exists()
    return ns == "minecraft" or (RES / f"assets/{ns}/items/{path}.json").exists()


def entry(name, weight, lo, hi):
    e = {"type": "minecraft:item", "name": name, "weight": weight}
    if hi > 1:
        e["modifier"] = [{"type": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": lo, "max": hi}}]
    return e


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8", newline="\n")


for result, (pattern, key) in RECIPES.items():
    assert item_exists("mechanical:" + result) and all(map(item_exists, key.values())), result
    write(DATA / f"recipe/{result}.json", {"type": "minecraft:crafting_shaped", "category": "misc", "pattern": pattern,
                                           "key": key, "result": {"id": "mechanical:" + result}})

for table, entries in LOOT.items():
    for e in entries:
        assert item_exists(e[0]), e[0]
    write(DATA / f"loot_table/chests/{table}.json", {
        "type": "minecraft:chest",
        "pools": [{"rolls": {"type": "minecraft:uniform", "min": 2, "max": 4}, "entries": [entry(*e) for e in entries]}],
        "random_sequence": f"mechanical:chests/{table}"})

lang = json.loads(LANG.read_text(encoding="utf-8"))
lang.update(KEYS)
LANG.write_text(json.dumps(lang, indent=2) + "\n", encoding="utf-8", newline="\n")
print(len(KEYS), "keys,", len(RECIPES), "recipes,", len(LOOT), "loot tables")
