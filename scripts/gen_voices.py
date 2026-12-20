"""NPC voices from ElevenLabs. A clip is named after the lang key it is spoken for: sound event
mechanical:voice.<key>, played by client.people.Voices when a dialog shows that key.

Not part of the generator chain: it costs characters. Existing clips are kept; delete an .ogg to make it again.
Needs ffmpeg and an API key in ~/.elevenlabs_key.
"""
import json, subprocess, tempfile, urllib.request
from pathlib import Path

A = Path(__file__).resolve().parent.parent / "src/main/resources/assets/mechanical"
LANG = json.loads((A / "lang/en_us.json").read_text(encoding="utf-8"))

SARAH, DANIEL, BRIAN = "EXAVITQu4vr4xnSDxMaL", "htZQqY7WtacRNV7s62Iy", "nPczCjzI2devNBz1zQrb"
# the ghost: a swell before each word, a doubled voice and a long tail
GHOST = ("apad=pad_dur=2.5,highpass=f=180,areverse,aecho=0.8:0.6:90|180:0.3|0.18,areverse,"
         "chorus=0.6:0.9:50|70:0.45|0.4:0.3|0.45:2.3|1.9,aecho=0.8:0.8:110|230|410|620:0.45|0.35|0.25|0.15,treble=g=3,loudnorm")
# the Watch: low, with a short echo off stone
STONE = "apad=pad_dur=1,asetrate=44100*0.88,aresample=44100,atempo=1.04,bass=g=4,aecho=0.8:0.7:40|75:0.35|0.22,loudnorm"
# a Watcher: a second voice an octave below; the Warden: a great stone hall; the one lost in the Rift: thin and far off
WATCHER = STONE + (",asplit[a][b];[b]asetrate=44100*0.5,aresample=44100,atempo=2.0,lowpass=f=900,volume=0.8[low];"
                   "[a][low]amix=inputs=2:duration=first:normalize=0,loudnorm")
WARDEN = STONE + ",apad=pad_dur=2,aecho=0.8:0.75:120|260|430:0.4|0.28|0.18,lowpass=f=5500,loudnorm"
LOST = ("apad=pad_dur=1,asetrate=44100*0.86,aresample=44100,atempo=0.97,aecho=0.8:0.7:180|340:0.3|0.18,"
        "highpass=f=200,lowpass=f=3500,loudnorm=I=-21")
# who speaks: voice, ElevenLabs settings, ffmpeg effect
SPIRIT = (SARAH, {"stability": 0.65, "similarity_boost": 0.75, "speed": 0.85}, GHOST)
ELDRIN = (DANIEL, {"stability": 0.45, "similarity_boost": 0.75, "style": 0.25, "speed": 0.85}, "loudnorm")

# The way to Eldrin differs per world, so that sentence is shown but not spoken. The world is always Ealdmark (place.mechanical.ealdmark).
LINES = {
    "talk.mechanical.spawn_spirit.welcome": LANG["talk.mechanical.spawn_spirit.welcome"],
    "talk.mechanical.spawn_spirit.welcome_plain": LANG["talk.mechanical.spawn_spirit.welcome_plain"],
    "talk.mechanical.spawn_spirit.eldrin": LANG["talk.mechanical.spawn_spirit.eldrin"].split(" His house")[0],
    # one clip per welcome, under its first line's key (SpawnIntroScreen)
    "gui.mechanical.spawn_intro.body_1": "\n\n".join(LANG[f"gui.mechanical.spawn_intro.body_{i}"] for i in (1, 2, 3)),
    "gui.mechanical.spawn_intro.plain_1": "\n\n".join(LANG[f"gui.mechanical.spawn_intro.plain_{i}"] for i in (1, 2)),
    # the Warden's Lantern (WardensLantern): lit, still burning, and not yet (how far you have come is shown, not spoken)
    "talk.mechanical.spawn_spirit.lantern": LANG["talk.mechanical.spawn_spirit.lantern"],
    "talk.mechanical.spawn_spirit.lantern_lit": LANG["talk.mechanical.spawn_spirit.lantern_lit"],
    "talk.mechanical.spawn_spirit.lantern_not_yet": LANG["talk.mechanical.spawn_spirit.lantern_not_yet"].split(" I feel")[0],
    "talk.mechanical.spawn_spirit.lantern_how": LANG["talk.mechanical.spawn_spirit.lantern_how"],
}


ELDRIN_LINES = {k: LANG[k] for k in [f"talk.mechanical.eldrin.tale.{i}" for i in range(8)] + ["talk.mechanical.eldrin.tale.aldric", "talk.mechanical.eldrin.again"]}
# what he mutters to himself: not lang keys, one sound event with a random pick
IDLE = ["Hmm...", "Now where did I put that page?", "Ten thousand years...", "No, no. That cannot be right.",
        "Ahh... my old bones.", "The stars... they were not there before."]


STONE_SETTINGS = {"stability": 0.7, "similarity_boost": 0.75, "speed": 0.8}


def lines_of(*prefixes):
    return {k: v for k, v in LANG.items() if k.startswith(prefixes)}


# a quest's name is the %s that ends a line, so it has a clip of its own that follows
WATCHER_LINES = {k: v.replace(": %s.", ".").replace(" %s.", "...") for k, v in
                 lines_of("talk.mechanical.watcher.", "chat.mechanical.stone_watcher.").items()}
WATCHER_LINES |= {k: v + "." for k, v in lines_of("quest.mechanical.watcher.").items() if k.count(".") == 3}
# the quest screen: each trial's story, and the last words when the line is over
WATCHER_LINES |= {k: v for k, v in lines_of("quest.mechanical.watcher.").items() if k.endswith(".story")}
WATCHER_LINES |= {k: LANG[k] for k in ("gui.mechanical.watcher_quests.all_done", "gui.mechanical.watcher_quests.closed")}
WARDEN_LINES = lines_of("chat.mechanical.warden.")
WARDEN_LINES["chat.mechanical.warden.cannot_hold"] = WARDEN_LINES["chat.mechanical.warden.cannot_hold"].removeprefix("Warden: ")
LOST_LINES = lines_of("chat.mechanical.lost_watcher.")


def speak(text, ogg, who):
    voice, settings, effect = who
    if ogg.exists():
        return
    ogg.parent.mkdir(parents=True, exist_ok=True)
    key = (Path.home() / ".elevenlabs_key").read_text(encoding="utf-8-sig").strip()
    body = {"text": text, "model_id": "eleven_multilingual_v2", "voice_settings": settings}
    request = urllib.request.Request(f"https://api.elevenlabs.io/v1/text-to-speech/{voice}", json.dumps(body).encode(),
                                     {"xi-api-key": key, "Content-Type": "application/json"})
    with tempfile.TemporaryDirectory() as tmp:
        mp3 = Path(tmp) / "raw.mp3"
        with urllib.request.urlopen(request, timeout=120) as response:
            mp3.write_bytes(response.read())
        out = Path(tmp) / "out.ogg"
        subprocess.run(["ffmpeg", "-v", "error", "-i", mp3, "-af", effect, "-ac", "1", "-ar", "44100", "-c:a", "libvorbis", "-q:a", "4", out], check=True)
        ogg.write_bytes(out.read_bytes())
    print(len(text), "characters:", ogg.name)


# the tribes (not the Oak Folk): the same words in a man's and a woman's voice, voice.man.<key> and voice.woman.<key>
TRIBE_SETTINGS = {"stability": 0.4, "similarity_boost": 0.75, "style": 0.35, "speed": 0.92}
TRIBE = {"man": ("q1h5HGdnfVxp4TXTJRNN", TRIBE_SETTINGS, "loudnorm"),  # Gideon
         "woman": ("lUCNYQh2kqW2wiie85Qk", TRIBE_SETTINGS, "loudnorm")}  # Charmion
TRIBE_LINES = {k: v for k, v in lines_of("chat.mechanical.tribesperson.", "talk.mechanical.tribe.", "dialog.mechanical.tribe.",
                                         "chat.mechanical.visit.", "chat.mechanical.road.", "chat.mechanical.settlement.trader").items()
               if "oak" not in k and k not in ("chat.mechanical.tribesperson.says", "dialog.mechanical.tribe.no_trade")}
# what changes from time to time (a way, a place, a sum) is shown but not spoken
for key, cut in (("chat.mechanical.visit.settle", ", to the %s"), ("chat.mechanical.tribesperson.palisade_gap", ", at %s"),
                 ("dialog.mechanical.tribe.trader", ", %s of here")):
    TRIBE_LINES[key] = TRIBE_LINES[key].replace(cut, "")
TRIBE_LINES["chat.mechanical.visit.ask"] = TRIBE_LINES["chat.mechanical.visit.ask"].split(" (")[0]
TRIBE_LINES["dialog.mechanical.tribe.standing"] = TRIBE_LINES["dialog.mechanical.tribe.standing"].replace(": %2$s", "...")
TRIBE_LINES["chat.mechanical.road.marker"] = ("Set this marker down where you want the road to end, not too far from our camp. "
                                              "A short road we build for nothing; a longer one costs silver.")
TRIBE_LINES["chat.mechanical.road.need_silver"] = "A trade road that long costs silver. Come back with the coin."
TRIBE_LINES |= {k: v + "." for k, v in lines_of("tribe.mechanical.standing.").items()}  # how they think of you ends that line

sounds = json.loads((A / "sounds.json").read_text(encoding="utf-8"))
for who, voice in TRIBE.items():
    for lang_key, text in TRIBE_LINES.items():
        assert "%" not in text, lang_key
        speak(text, A / "sounds/voice" / who / f"{lang_key}.ogg", voice)
        sounds[f"voice.{who}.{lang_key}"] = {"sounds": [{"name": f"mechanical:voice/{who}/{lang_key}", "stream": True}]}
for lines, who in ((LINES, SPIRIT), (ELDRIN_LINES, ELDRIN), (WATCHER_LINES, (BRIAN, STONE_SETTINGS, WATCHER)),
                   (WARDEN_LINES, (BRIAN, STONE_SETTINGS, WARDEN)), (LOST_LINES, (BRIAN, STONE_SETTINGS, LOST))):
    for lang_key, text in lines.items():
        speak(text, A / "sounds/voice" / f"{lang_key}.ogg", who)
        sounds["voice." + lang_key] = {"sounds": [{"name": "mechanical:voice/" + lang_key, "stream": True}]}
for i, text in enumerate(IDLE):
    speak(text, A / "sounds/voice/eldrin_idle" / f"{i}.ogg", ELDRIN)
sounds["eldrin.idle"] = {"subtitle": "subtitles.mechanical.eldrin.idle",
                         "sounds": [f"mechanical:voice/eldrin_idle/{i}" for i in range(len(IDLE))]}
# the Oak Folk, under a light echo of leaves; the Keeper has a voice of their own (Tribesperson.voiceName())
LEAVES = "apad=pad_dur=1.2,aecho=0.8:0.8:90|170|280:0.22|0.16|0.1,highpass=f=90,loudnorm"
OAK_SETTINGS = {"stability": 0.55, "similarity_boost": 0.75, "style": 0.2, "speed": 0.85}
OAK = {"oak_woman": "KgpMz2JyZKU4VJVx35Pl",  # Ava
       "oak_man": "N8jsIhEtPnj3PWFmH8hZ",  # Rowan
       "oak_keeper": "5GM4aByyJu1ecbL4rKms"}  # Aldric
# their own greetings and the shouts and moods they share with the tribes (not the other roles' greetings)
OAK_LINES = {k: v for k, v in TRIBE_LINES.items() if k.startswith(("chat.mechanical.tribesperson.", "talk.mechanical.tribe.mood."))
             and ("greet." not in k or k.endswith((".friend", ".night"))) and "specialty" not in k}
OAK_LINES |= lines_of("chat.mechanical.tribesperson.greet.oak_", "chat.mechanical.oak_folk.", "talk.mechanical.oak.")
OAK_LINES |= {k: v for k, v in lines_of("quest.mechanical.oak.").items() if k.endswith(".story")}
OAK_LINES |= {k: v + "." for k, v in lines_of("quest.mechanical.oak.").items() if k.count(".") == 3}
OAK_LINES |= {k: LANG[k].strip('"') for k in ("gui.mechanical.oak_quests.all_done", "gui.mechanical.oak_quests.friend")}
OAK_LINES["gui.mechanical.oak_quests.closed"] = LANG["gui.mechanical.oak_quests.closed"].split('"')[1]
# a quest's name follows its line as a clip of its own, so each line is worded to end where the name goes
for state, text in (("first", "The Oak has a first task for those who listen..."), ("next", "You have done well. The Oak asks something new of you..."),
                    ("progress", "The forest has not yet had all it asked for. Still unfinished is..."),
                    ("ready", "I can feel it. Give it to the forest: you have what is needed for...")):
    OAK_LINES["talk.mechanical.oak.quest." + state] = text
for who, voice in OAK.items():
    for lang_key, text in OAK_LINES.items():
        assert "%" not in text, lang_key
        speak(text, A / "sounds/voice" / who / f"{lang_key}.ogg", (voice, OAK_SETTINGS, LEAVES))
        sounds[f"voice.{who}.{lang_key}"] = {"sounds": [{"name": f"mechanical:voice/{who}/{lang_key}", "stream": True}]}

# the Keeper alone turns a snuffed Warden's Lantern away (OakQuests.talk)
for lang_key in ("talk.mechanical.oak_keeper.lantern",):
    speak(LANG[lang_key], A / "sounds/voice/oak_keeper" / f"{lang_key}.ogg", (OAK["oak_keeper"], OAK_SETTINGS, LEAVES))
    sounds[f"voice.oak_keeper.{lang_key}"] = {"sounds": [{"name": f"mechanical:voice/oak_keeper/{lang_key}", "stream": True}]}

# the Caplings: pitched up and tiny. Which of the three a Capling has is Capling.voiceName()
TINY = "asetrate=44100*1.22,aresample=44100,atempo=0.9,loudnorm"
TINY_SETTINGS = {"stability": 0.35, "similarity_boost": 0.75, "style": 0.45, "speed": 1.0}
CAPLING = {"capling_gnome": "ouL9IsyrSnUkCmfnD02u", "capling_elf": "o7bn7T3k6h58H9hn9j3y", "capling_girl": "WUyjxM8OTY6l8LhTmdkq"}
CAPLING_IDLE = ["Ooh!", "Tee-hee!", "Hmm, hm-hm, hmm...", "Berries?", "Psst!", "So round! So sweet!"]
for who, voice in CAPLING.items():
    for lang_key, text in lines_of("talk.mechanical.capling.").items():
        speak(text, A / "sounds/voice" / who / f"{lang_key}.ogg", (voice, TINY_SETTINGS, TINY))
        sounds[f"voice.{who}.{lang_key}"] = {"sounds": [{"name": f"mechanical:voice/{who}/{lang_key}", "stream": True}]}
    for i, text in enumerate(CAPLING_IDLE):
        speak(text, A / "sounds/voice" / who / f"idle_{i}.ogg", (voice, TINY_SETTINGS, TINY))
    sounds[f"{who}.idle"] = {"subtitle": "subtitles.mechanical.capling.idle",
                             "sounds": [f"mechanical:voice/{who}/idle_{i}" for i in range(len(CAPLING_IDLE))]}
# the wandering Wizard (Myrrdin), voice.wizard.<key>; the town wizard and the Guild Master are not him
WIZARD = ("oR4uRy4fHDUGGISL0Rev", {"stability": 0.4, "similarity_boost": 0.75, "style": 0.35, "speed": 0.9}, "loudnorm")
WIZARD_LINES = {k: v.replace(": %s.", ".").replace(" %s.", "...") for k, v in
                lines_of("talk.mechanical.wizard.greet.", "talk.mechanical.wizard.refuse", "talk.mechanical.wizard.mood.",
                         "talk.mechanical.wizard.quest.", "talk.mechanical.wizard.seek_town",
                         "talk.mechanical.wizard.no_lantern").items()}
WIZARD_LINES["talk.mechanical.wizard.quest.fee"] = WIZARD_LINES["talk.mechanical.wizard.quest.fee"].split(" Bring %s")[0]
WIZARD_LINES |= {k: v + "." for k, v in lines_of("quest.mechanical.wizard.").items() if k.count(".") == 3}
WIZARD_LINES |= {k: v for k, v in lines_of("quest.mechanical.wizard.").items() if k.endswith(".story")}
WIZARD_LINES |= {k: LANG[k].strip('"') for k in ("gui.mechanical.wizard_quests.closed", "gui.mechanical.wizard_quests.all_done")}
for lang_key, text in WIZARD_LINES.items():
    assert "%" not in text, lang_key
    speak(text, A / "sounds/voice/wizard" / f"{lang_key}.ogg", WIZARD)
    sounds["voice.wizard." + lang_key] = {"sounds": [{"name": "mechanical:voice/wizard/" + lang_key, "stream": True}]}
WIZARD_IDLE = ["Hmm...", "The stars are patient.", "Now, where did I leave that rune?", "Hush. I was not talking to you, staff.",
               "Curious... very curious.", "Mm. The wind smells of magic."]
for i, text in enumerate(WIZARD_IDLE):
    speak(text, A / "sounds/voice/wizard" / f"idle_{i}.ogg", WIZARD)
sounds["wizard.idle"] = {"subtitle": "subtitles.mechanical.wizard.idle",
                         "sounds": [f"mechanical:voice/wizard/idle_{i}" for i in range(len(WIZARD_IDLE))]}
# the Watch when nobody speaks to it: at its post, straining in the ring round a corrupt waystone, and the Warden
STRAIN_SETTINGS = {"stability": 0.3, "similarity_boost": 0.75, "style": 0.55, "speed": 0.8}
for name, lines, who in (
        ("watcher", ["Hmmm...", "Stone remembers.", "The watch holds.", "I see you.", "So long... so long.", "The road remains."],
         (BRIAN, STONE_SETTINGS, WATCHER)),
        ("watcher_strain", ["Hhhnngh...", "Hold...", "Hold it!", "Nnngh... not yet!", "It pushes back...", "Aahh... hold fast!"],
         (BRIAN, STRAIN_SETTINGS, WATCHER)),
        ("warden", ["Hold fast.", "It still hungers...", "Not while I stand.", "The stone strains.", "Steady, all of you.", "Hmmm..."],
         (BRIAN, STONE_SETTINGS, WARDEN))):
    for i, text in enumerate(lines):
        speak(text, A / "sounds/voice" / f"{name}_idle" / f"{i}.ogg", who)
    sounds[f"{name}.idle"] = {"subtitle": f"subtitles.mechanical.{name}.idle",
                              "sounds": [f"mechanical:voice/{name}_idle/{i}" for i in range(len(lines))]}
# Lindholt (worldgen.Lindholt): voice.lindholt_<hunter|gatherer|child|elder>.<key>; Old Aldric is the elder and tells the saga
LINDHOLT_SETTINGS = {"stability": 0.45, "similarity_boost": 0.75, "style": 0.3, "speed": 0.9}
LINDHOLT = {"hunter": ("q1h5HGdnfVxp4TXTJRNN", LINDHOLT_SETTINGS, "loudnorm"),  # Gideon
            "gatherer": ("lUCNYQh2kqW2wiie85Qk", LINDHOLT_SETTINGS, "loudnorm"),  # Charmion
            "child": ("WUyjxM8OTY6l8LhTmdkq", {"stability": 0.4, "similarity_boost": 0.75, "style": 0.4, "speed": 1.0},
                      "asetrate=44100*1.08,aresample=44100,atempo=0.93,loudnorm"),
            "elder": ("6sFKzaJr574YWVu4UuJF", {"stability": 0.5, "similarity_boost": 0.75, "style": 0.3, "speed": 0.85}, "loudnorm")}  # Cornelius: Old Aldric's own voice, not the Oak Keeper's
for kind, voice in LINDHOLT.items():
    lines = lines_of(f"talk.mechanical.lindholt.{kind}.", f"talk.mechanical.lindholt.sad.{kind}.")
    if kind == "elder":
        lines |= lines_of("talk.mechanical.aldric.")
    if kind in ("hunter", "gatherer"):  # the traders: Eadwin hunts, Hild gathers
        lines |= lines_of("talk.mechanical.lindholt.trade." + ("eadwin" if kind == "hunter" else "hild"))
    for lang_key, text in lines.items():
        assert "%" not in text, lang_key
        speak(text, A / "sounds/voice" / f"lindholt_{kind}" / f"{lang_key}.ogg", voice)
        sounds[f"voice.lindholt_{kind}.{lang_key}"] = {"sounds": [{"name": f"mechanical:voice/lindholt_{kind}/{lang_key}", "stream": True}]}
# the Guard Captain at the gates of Kingsreach (Jacob L.); the key is his alone, so no prefix
CAPTAIN = ("qQ6yw8h6WDUGtFoZPHRq", {"stability": 0.5, "similarity_boost": 0.75, "style": 0.3, "speed": 0.95}, "loudnorm")
CAPTAIN_KEY = "entity.mechanical.capital_guard_captain.closed"
speak(LANG[CAPTAIN_KEY], A / "sounds/voice" / f"{CAPTAIN_KEY}.ogg", CAPTAIN)
sounds["voice." + CAPTAIN_KEY] = {"sounds": [{"name": "mechanical:voice/" + CAPTAIN_KEY, "stream": True}]}
# the two keepers of the castle's outer gate (Callum): their talk, a word for those with a pass, and what they mutter at their post
GATE = ("N2lVS1w4EtoT3dr4eOWO", {"stability": 0.45, "similarity_boost": 0.75, "style": 0.35, "speed": 0.95},
        "highpass=f=70,acompressor=threshold=-20dB:ratio=2.5:attack=5:release=80,loudnorm")
for lang_key in ("halt", "paper", "pass"):
    key = "entity.mechanical.capital_guard.gate." + lang_key
    speak(LANG[key], A / "sounds/voice" / f"{key}.ogg", GATE)
    sounds["voice." + key] = {"sounds": [{"name": "mechanical:voice/" + key, "stream": True}]}
for name, lines in (("greet", ["Welcome, friend.", "Good day to you.", "The King's gate is open to you.", "Pass, and mind your manners.", "Go on in."]),
                    ("idle", ["Eyes front.", "Papers, please.", "Quiet today.", "The gate stands.", "State your business.", "Hmph."])):
    for i, text in enumerate(lines):
        speak(text, A / "sounds/voice" / f"gate_guard_{name}" / f"{i}.ogg", GATE)
    sounds[f"gate_guard.{name}"] = {"subtitle": f"subtitles.mechanical.gate_guard.{name}",
                                    "sounds": [f"mechanical:voice/gate_guard_{name}/{i}" for i in range(len(lines))]}
# the Fisher Folk at the Landing: the fisherman Torsten (Bjorn), his wife Signe (Kaisa) and the child Lill (Emma, pitched up).
# Errands name a count and a fish, shown but not spoken. Which of them is speaking is FisherFolk.kind(): voice.fisher_<man|wife|child>.<key>
FISHER_SETTINGS = {"stability": 0.5, "similarity_boost": 0.75, "style": 0.3, "speed": 0.92}
FISHER_FX = "highpass=f=70,acompressor=threshold=-20dB:ratio=2.5:attack=5:release=80,loudnorm"
FISHER = {"fisher_man": ("72W7QSsY6RzGSUhdueKs", FISHER_SETTINGS, FISHER_FX),
          "fisher_wife": ("2Yg0KQ858zsEJOsoPmT2", FISHER_SETTINGS, FISHER_FX),
          "fisher_child": ("oClOrzqamOXmtcB8iqTj", {"stability": 0.35, "similarity_boost": 0.75, "style": 0.5, "speed": 1.0},
                           "asetrate=44100*1.15,aresample=44100,atempo=0.95,highpass=f=100,loudnorm")}
ANGRY = "talk.mechanical.fisher.angry"
FISHER_LINES = {
    "fisher_man": {k: v for k, v in lines_of("talk.mechanical.fisher.", "message.mechanical.fisher.leave", "message.mechanical.fisher.thrown").items()
                   if not k.startswith(("talk.mechanical.fisher.wife.", "talk.mechanical.fisher.child."))},
    "fisher_wife": lines_of("talk.mechanical.fisher.wife.", ANGRY),
    "fisher_child": lines_of("talk.mechanical.fisher.child.", ANGRY)}
FISHER_LINES["fisher_man"] |= {
    "talk.mechanical.fisher.ask.0": "Could you bring me some fish? I will pay you in copper.",
    "talk.mechanical.fisher.ask.1": "The racks are empty. Some fish would help us, and I will pay you in copper.",
    "talk.mechanical.fisher.ask.2": "My lines are poor this week. Some fish, and I will give you copper.",
    "talk.mechanical.fisher.thanks": "Good fish. Here, some copper for the trouble. I will think of something else soon."}
for who, lines in FISHER_LINES.items():
    for lang_key, text in lines.items():
        text = text.strip('"')
        assert "%" not in text, lang_key
        speak(text, A / "sounds/voice" / who / f"{lang_key}.ogg", FISHER[who])
        sounds[f"voice.{who}.{lang_key}"] = {"sounds": [{"name": f"mechanical:voice/{who}/{lang_key}", "stream": True}]}
(A / "sounds.json").write_text(json.dumps(sounds, indent=2) + "\n", encoding="utf-8")
