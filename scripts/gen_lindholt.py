"""Lindholt's texts (docs/wardens-clearing-plan.md §9): the folk, Old Aldric's saga of the Old Ward, the clearing (§8) and the
curse (§10), Eldrin's word sending you to him, and the village's place, map and loading names.
Merges into en_us.json; run after gen_main_quest.py, whose Old Ward lines (Eldrin's tale.ward.*) moved here to Aldric.
Run: python scripts/gen_lindholt.py
"""
import json
from pathlib import Path

LANG = Path(__file__).resolve().parent.parent / "src/main/resources/assets/mechanical/lang/en_us.json"

NAMES = ["aldric", "hild", "tova", "osric", "wenna", "alf", "eadwin", "sige", "brun", "elfa", "leofric", "aelfrun",
         "brand", "ytha", "odd"]

FOLK = {
    "hunter": ["Mind the deer trails. We want them fat and calm when the frost comes.",
               "The wood gives what it gives. A man learns to wait.",
               "Wolves were close last night. Keep a fire if you sleep out."],
    "gatherer": ["The thyme by the stream is good this year. The yarrow less so.",
                 "Leave a few berries on every bush, or there will be none next summer.",
                 "Sit by the fire, stranger. The smoke keeps the flies off the meat."],
    "child": ["Can you catch a frog? I can catch two!",
              "Grandfather Aldric says the wall used to go all the way round. All the way!",
              "I'm not supposed to go past the big oak. Are you?"],
}
SAD = {
    "hunter": ["Leave us be. We have a grave to keep.", "Not today. Go."],
    "gatherer": ["We are mourning. There is nothing for you here today.", "Please. Just go."],
    "child": ["Why did you do that?", "Mother says I can't talk to you."],
    "elder": ["Not now. An old man has no tales left while his kin is in the ground.",
              "The saga can wait. Grief cannot."],
}

# The saga, chapter by chapter (people.Aldric.CHAPTERS); the first two are Eldrin's old tale.ward.0/1, told in full
ALDRIC = {
    "greet": "Sit, sit. Eldrin sent you? Hah. He tells it short. I tell it whole.",
    "raised.0": "You woke in the Warded Wood. A thousand years ago the old kings of Ealdmark raised a wall round it, the Old Ward, "
                "to keep the monsters out.",
    "raised.1": "Stone on stone, with towers along it and gates where the roads ran through. And on the wall walked the wardens, "
                "night and day, each with a lantern in his hand.",
    "raised.2": "It held for centuries. My grandfather's grandfather was born inside it, and so were we all. Lindholt has stood "
                "under these lindens for as long as anyone remembers.",
    "fallen.0": "Then, two hundred years ago or near enough, no one kept watch any more. The last wardens grew old, and no one "
                "took up their lanterns.",
    "fallen.1": "The stones tumbled, and the monsters came in through the gaps. That is why the nights are louder than they were.",
    "fallen.2": "A little of its old strength still lingers in the ground, mind. Inside the Ward it is quieter than beyond it. "
                "Only a little.",
    "clearing.0": "Beyond the Ward the old kings cut the forest back, so the watch could see what came. It never grew again. "
                  "Some say the Ward drinks from the land outside it, to keep the inside quiet. I say the wardens salted it. "
                  "Nobody knows.",
    "clearing.1": "Go and look, if you like. Dry grass, cracked earth and old stumps, a long way round. Not even a weed takes root there.",
    "curse.0": "And here is the last of it, the part Eldrin does not tell. What keeps the monsters out also keeps us in.",
    "curse.1": "We have tried. My own father walked out past the stones once, to see the world. The dark came up round him full of "
               "hands and faces, and he woke at the gate with his face to the wood. He never tried again.",
    "curse.2": "The wardens could pass. They carried their lanterns, and the dark gave way to that light. That is all we know.",
    "curse.3": "If any lanterns are left, they lie in the fallen towers along the wall. Cold now, surely. Perhaps a spirit could "
               "wake one again. If you find one, child... go further than we ever could.",
    "more": "But my throat is dry. Come back and I will tell you more.",
    "again.0": "That is the whole saga. I have nothing more, only old bones.",
    "again.1": "Have you been to the towers yet? Mind the dark past the stones.",
    "again.2": "Tell it to your own children one day. Tell it whole.",
}

KEYS = {
    "entity.mechanical.lindholt_folk": "Lindholt Folk",
    **{f"name.mechanical.lindholt.{n}": n.capitalize() if n != "aldric" else "Old Aldric" for n in NAMES},
    **{f"talk.mechanical.lindholt.{k}.{i}": line for k, lines in FOLK.items() for i, line in enumerate(lines)},
    **{f"talk.mechanical.lindholt.sad.{k}.{i}": line for k, lines in SAD.items() for i, line in enumerate(lines)},
    "talk.mechanical.lindholt.trade.hild": "I have herbs and dried berries, if you have coin.",
    "talk.mechanical.lindholt.trade.eadwin": "Meat and hides, smoked and scraped. Coin, or a raw hide or two.",
    **{f"talk.mechanical.aldric.{k}": line for k, line in ALDRIC.items()},
    "talk.mechanical.eldrin.tale.aldric": "Of the Old Ward and the bare land beyond it I know only the half. Ask old Aldric in "
                                          "Lindholt, he knows it better than I.",
    "talk.mechanical.eldrin.aldric_way": "His village lies %s.",
    "place.mechanical.lindholt": "Lindholt",
    "gui.mechanical.map.lindholt": "Old Aldric's village",
    "gui.mechanical.map.place.lindholt": "Lindholt",
    "gui.mechanical.map.places.lindholt": "Lindholt",
    "gui.mechanical.loading.lindholt": "Lighting the fires of Lindholt",
}

lang = json.loads(LANG.read_text(encoding="utf-8"))
for old in [k for k in lang if k.startswith("talk.mechanical.eldrin.tale.ward.")]:
    del lang[old]
lang.update(KEYS)
LANG.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n", encoding="utf-8", newline="\n")
print(len(KEYS), "keys")
