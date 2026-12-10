"""The main quest's texts (docs/main-quest-plan.md): Eldrin, the Spawn Spirit's call and the mayors' way to Kingsreach.
Merges into en_us.json; run after gen_dialog.py and gen_spawn_monument.py, whose Spawn Spirit lines it replaces.
Run: python scripts/gen_main_quest.py
"""
import json
from pathlib import Path

LANG = Path(__file__).resolve().parent.parent / "src/main/resources/assets/mechanical/lang/en_us.json"

TALE = [
    "So she called you. Sit, the fire is warm. I am Eldrin, and I have waited longer than I care to count.",
    "This world is older than it looks, and it keeps its secrets badly. The Stone Watchers guard the waystones. They will not tell you what they guard them against.",
    "The Wizard Order gathers what was once written down. The folk of the Ancient Oak remember what was never written at all.",
    "The villagers in their towns remember the least, and yet their mayors know every road.",
    "And far from here stands Kingsreach, where a King sits behind shut gates. To reach it you will need the help of those I have named.",
    "There is a myth of a great dragon that ruled this world ten thousand years ago. The World Eater. Children laugh at it.",
    "I do not. There is a prophecy, and it says the World Eater is about to wake.",
    "Find the King. Tell him what I have told you. Go, and do not take too long.",
]
# the Old Ward (docs/warded-wood-plan.md): told right after tale.1, under keys of their own so no voice clip shifts
WARD = [
    "You woke in the Warded Wood. A thousand years ago the old kings of Ealdmark raised a wall round it, the Old Ward, "
    "to keep the monsters out. It held for centuries.",
    "Then, two hundred years ago or near enough, no one kept watch any more. The stones tumbled, and the monsters came in "
    "through the gaps. That is why the nights are louder than they were. A little of its old strength still lingers in the "
    "ground, mind. Inside the Ward it is quieter than beyond it. Only a little.",
]

KEYS = {
    "entity.mechanical.eldrin": "Eldrin",
    "gui.mechanical.map.place.eldrin": "Eldrin's House",
    "gui.mechanical.map.places.eldrin": "Eldrin's House",
    **{f"talk.mechanical.eldrin.tale.{i}": line for i, line in enumerate(TALE)},
    **{f"talk.mechanical.eldrin.tale.ward.{i}": line for i, line in enumerate(WARD)},
    # the fixed names (docs/warded-wood-plan.md), the same in every world
    "place.mechanical.ealdmark": "Ealdmark",
    "place.mechanical.warded_wood": "The Warded Wood",
    "place.mechanical.kingsreach": "Kingsreach",
    "place.mechanical.old_ward": "The Old Ward",
    "talk.mechanical.eldrin.again": "The World Eater will not wait for you. Find the King in Kingsreach. "
                                    "The Watchers, the Order, the folk of the Oak and the mayors can help you get there.",
    "gui.mechanical.spawn_intro.body_1": "You wake where the world began. I called, and you came. This land is called %s. "
                                         "Within the Old Ward the Warded Wood still sleeps. Beyond it, the land is wide and not kind.",
    "gui.mechanical.spawn_intro.body_2": "Something old is stirring, and I am too weak to name it. Find Eldrin, an old man who lives not far from this light. He can tell you more.",
    "gui.mechanical.spawn_intro.body_3": "The road is long. Choose where your strength begins.",
    "talk.mechanical.spawn_spirit.welcome": "Welcome to Ealdmark. You wake where the world began, in the Warded Wood. When the dark finds you, the light here will call you home.",
    "talk.mechanical.spawn_spirit.eldrin": "Find Eldrin. He can tell you more. His house lies %s.",
    "message.mechanical.way": "%s blocks %s",
    "gui.mechanical.tribe_dialog.capital": "Kingsreach",
    "talk.mechanical.mayor.capital": "You have done much for us, so here is what every mayor knows. Kingsreach lies %s of here. "
                                     "Its gates are shut to strangers, but the road there is yours to walk.",
    "talk.mechanical.mayor.capital.unknown": "Kingsreach? No road from this land leads there, friend.",
}

lang = json.loads(LANG.read_text(encoding="utf-8"))
lang.update(KEYS)
LANG.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n", encoding="utf-8", newline="\n")
print(len(KEYS), "keys")
