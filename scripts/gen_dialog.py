"""The lines of the talk screen (people/NpcTalk.java): lang keys talk.mechanical.*, which this script owns."""
import json
from pathlib import Path

LANG = Path(__file__).resolve().parent.parent / "src/main/resources/assets/mechanical/lang/en_us.json"
TIERS = ["hostile", "unfriendly", "neutral", "friendly", "honoured"]

# greetings after the standing, in TIERS order
MOODS = {
    "tribe": ["You dare show your face here? Speak quickly.",
              "You again. We have not forgotten what you did.",
              "Greetings, stranger.",
              "It is good to see you, friend.",
              "You honour our fire. What is ours is yours to share."],
    "oak": ["The roots remember your harm. Leave this place.",
            "The Mother is uneasy when you come near.",
            "Welcome beneath the boughs, traveller.",
            "The Mother knows your step, friend.",
            "Child of the Oak, you are home."],
    "watcher": ["The Watch has nothing for you. Lay gold in my hand, and we may forget.",
                "The stones have not forgotten you. Tread with care.",
                "You stand before the Watch, wanderer.",
                "The stones speak well of you.",
                "Keeper of the paths. The Watch greets you as its own."],
    "town": ["You have some nerve walking these streets.",
             "I have heard about you. Make it quick.",
             "Good day, traveller.",
             "Good to see you again, friend!",
             "It is an honour! The whole town speaks your name."],
    "mayor": ["I have nothing to say to you. Mind yourself while you are in this town.",
              "My people are wary of you, and so am I.",
              "Welcome to our town. I am the one who answers for it.",
              "Ah, a friend of the town! Come in, come in.",
              "Our most honoured guest. My door is always open to you."],
}

# what a quest giver says of the quest at hand (%s: its name)
QUESTS = {
    "oak": {
        "first": "The Oak has a first task for those who listen: %s.",
        "next": "You have done well. The Oak asks something new of you: %s.",
        "progress": "The forest has not yet had all it asked for. %s is still unfinished.",
        "ready": "I can feel it: you have what is needed for %s. Give it to the forest.",
        "finished": "You have done all the Oak asked. Rest beneath her whenever you wish.",
        "closed": "There are no more tasks for you here. There never will be again.",
    },
    "watcher": {
        "first": "Will you be tried? The first trial is %s.",
        "next": "One trial lies behind you. The next is %s.",
        "progress": "Your trial is not over: %s.",
        "ready": "It is done, then. Show the Watch: %s.",
        "finished": "No trials remain. You have seen what lies behind them all.",
        "closed": "The trials are closed to you.",
    },
    "mayor": {
        "first": "Since you ask, the town does need help. %s, to begin with.",
        "next": "You have served us well. Now we need help with this: %s.",
        "progress": "How goes it with %s? We are still waiting.",
        "ready": "Is that what I think it is? Then %s is as good as done!",
        "finished": "The town has all it could ask of you. Thank you, truly.",
        "friends": "There is one thing more, %s, but I only ask it of a friend of the town.",
    },
}

LINES = {
    "button.quest": "Quest",
    "town.refuse": "The people of %s want nothing to do with you. Come back when tempers have cooled.",
    "dwarf.greet.0": "Surface folk. Hm. If you have silver, we can talk.",
    "dwarf.greet.1": "Good stone down here. Better iron. What do you want?",
    "dwarf.greet.2": "Watch your head, and keep your hands off my tools.",
    "dwarf.refuse": "The dwarf glowers at you and keeps his goods.",
    "villager.none": "I have not found my calling yet.",
    "villager.nitwit": "Work? No, no. The weather is far too good for that.",
    "villager.child": "I am not supposed to talk to strangers!",
    "villager.armorer": "A dented breastplate is better than a dented chest. Remember that.",
    "spawn_spirit.welcome": "Welcome, wanderer. You wake where the world began, beneath the old lights. The land is wide and "
                            "the roads are long, and not one of them has known your step. Go and find them. When the dark "
                            "finds you, the light here will call you home.",
    "villager.butcher": "Fresh cuts this morning. The smoke house never rests.",
    "villager.cartographer": "Every road leads somewhere. I like to know where.",
    "villager.cleric": "May the lamps keep burning for you.",
    "villager.farmer": "The soil gives what you put into it.",
    "villager.fisherman": "Early boat, full net. That is the whole secret.",
    "villager.fletcher": "A straight shaft and a good feather, that is all an arrow asks.",
    "villager.leatherworker": "Good hides are hard to come by. Mind the smell.",
    "villager.librarian": "Quietly, please. Some of these pages are older than the town.",
    "villager.mason": "Stone by stone, a town stands.",
    "villager.shepherd": "Wool is warm and sheep are stubborn.",
    "villager.toolsmith": "Blunt tools make long days. Let me see to that.",
    "villager.weaponsmith": "I make them sharp. What you do with them is your own affair.",
    "villager.baker": "Smell that? The first loaves are just out of the oven.",
    "villager.innkeeper": "Sit down, you look like you have walked all day.",
    "villager.herbalist": "There is a leaf for most troubles, if you know where it grows.",
    "villager.beekeeper": "Speak softly, the bees are listening.",
    "villager.moneychanger": "Copper, silver, gold. I count them all, and I count them twice.",
    "villager.goldsmith": "Gold is soft. Working it well is the hard part.",
    "villager.minstrel": "A song for the road? I know a hundred, and half of them are true.",
}
for who, lines in MOODS.items():
    LINES |= {f"{who}.mood.{tier}": line for tier, line in zip(TIERS, lines, strict=True)}
for who, states in QUESTS.items():
    LINES |= {f"{who}.quest.{state}": line for state, line in states.items()}

lang = json.loads(LANG.read_text(encoding="utf-8"))
lang = {k: v for k, v in lang.items() if not k.startswith("talk.mechanical.")}
lang |= {"talk.mechanical." + k: v for k, v in LINES.items()}
LANG.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
print(f"dialog lines: {len(LINES)}")
