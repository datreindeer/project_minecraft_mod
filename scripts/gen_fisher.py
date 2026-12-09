"""The Fisherman's Landing's texts (docs/fisherman-plan.md): the family's names, their talk and the fisherman's quests.
Merges into en_us.json. Run: python scripts/gen_fisher.py
"""
import json
from pathlib import Path

LANG = Path(__file__).resolve().parent.parent / "src/main/resources/assets/mechanical/lang/en_us.json"

KEYS = {
    "entity.mechanical.fisher_folk": "Fisher Folk",
    "entity.mechanical.fisher_folk.0": "Torsten the Fisherman",
    "entity.mechanical.fisher_folk.1": "Signe",
    "entity.mechanical.fisher_folk.2": "Lill",
    "advancements.mechanical.wilderness.fisher_family.title": "Fisher Folk",
    "advancements.mechanical.wilderness.fisher_family.description": "Meet the family who live by the lake.",
    "advancements.mechanical.wilderness.fisher_quest.title": "A Fish for a Few Coins",
    "advancements.mechanical.wilderness.fisher_quest.description": "Bring the fisherman the fish he asked for.",
    "advancements.mechanical.wilderness.fisher_friend.title": "Torsten's Friend",
    "advancements.mechanical.wilderness.fisher_friend.description": "Finish all ten of the fisherman's errands.",
    "message.mechanical.fisher.leave": "\"It is night. Please go now, we want to sleep.\"",
    "message.mechanical.fisher.thrown": "\"Out! Come back in a few days, when I have forgotten this.\"",
    "message.mechanical.fisher.locked": "The door is bolted for the night.",
    "talk.mechanical.fisher.angry": "\"I asked you nicely. Go away. We will talk when I have cooled off.\"",
    "talk.mechanical.fisher.wait": "\"Nothing more today. Come back in a few days. The lake gives what it gives.\"",
    "talk.mechanical.fisher.thanks": "\"Good fish. Here, %s copper for the trouble. I will think of something else soon.\"",
    "talk.mechanical.fisher.last": "\"Ten times you have fed us. Take this, and fish well.\"",
    "talk.mechanical.fisher.done": "\"You have done more for us than anyone. The lake is yours as much as mine.\"",
    "talk.mechanical.fisher.ask.0": "\"Could you bring me %1$s %2$s? I pay %3$s copper.\"",
    "talk.mechanical.fisher.ask.1": "\"The racks are empty. %1$s %2$s would help us, and I pay %3$s copper.\"",
    "talk.mechanical.fisher.ask.2": "\"My lines are poor this week. %1$s %2$s, and I give %3$s copper.\"",
    "talk.mechanical.fisher.wife.0": "\"Mind the racks, please. Nothing there is for sale.\"",
    "talk.mechanical.fisher.wife.1": "\"Torsten talks to the fish more than to me. They listen better.\"",
    "talk.mechanical.fisher.wife.2": "\"The winters are long here, but the smoke keeps the fish through them.\"",
    "talk.mechanical.fisher.child.0": "\"I caught a frog! It got away.\"",
    "talk.mechanical.fisher.child.1": "\"Father says I can have a boat when I am big.\"",
    "talk.mechanical.fisher.child.2": "\"Are you a fisher too? Do you have a rod?\"",
    "message.mechanical.fisher.rumour.north": "\"I hear a fisher family lives by the water, about %s blocks north of here.\"",
    "message.mechanical.fisher.rumour.south": "\"I hear a fisher family lives by the water, about %s blocks south of here.\"",
    "message.mechanical.fisher.rumour.east": "\"I hear a fisher family lives by the water, about %s blocks east of here.\"",
    "message.mechanical.fisher.rumour.west": "\"I hear a fisher family lives by the water, about %s blocks west of here.\"",
}

lang = json.loads(LANG.read_text(encoding="utf-8"))
lang.update(KEYS)
LANG.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n", encoding="utf-8", newline="\n")
print(len(KEYS), "keys")
