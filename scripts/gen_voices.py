"""NPC voices from ElevenLabs. A clip is named after the lang key it is spoken for: sound event
mechanical:voice.<key>, played by client.people.Voices when a dialog shows that key.

Not part of the generator chain: it costs characters. Existing clips are kept; delete an .ogg to make it again.
Needs ffmpeg and an API key in ~/.elevenlabs_key.
"""
import json, subprocess, tempfile, urllib.request
from pathlib import Path

A = Path(__file__).resolve().parent.parent / "src/main/resources/assets/mechanical"
LANG = json.loads((A / "lang/en_us.json").read_text(encoding="utf-8"))

SARAH, BILL = "EXAVITQu4vr4xnSDxMaL", "pqHfZKP75CvOlQylNhV4"
# the ghost: a swell before each word, a doubled voice and a long tail
GHOST = ("apad=pad_dur=2.5,highpass=f=180,areverse,aecho=0.8:0.6:90|180:0.3|0.18,areverse,"
         "chorus=0.6:0.9:50|70:0.45|0.4:0.3|0.45:2.3|1.9,aecho=0.8:0.8:110|230|410|620:0.45|0.35|0.25|0.15,treble=g=3,loudnorm")
# the old man: a little lower, with a tremble
OLD = "asetrate=44100*0.93,aresample=44100,atempo=1.02,vibrato=f=5.5:d=0.12,lowpass=f=6500,loudnorm"
# who speaks: voice, ElevenLabs settings, ffmpeg effect
SPIRIT = (SARAH, {"stability": 0.65, "similarity_boost": 0.75, "speed": 0.85}, GHOST)
ELDRIN = (BILL, {"stability": 0.4, "similarity_boost": 0.75, "style": 0.3, "speed": 0.82}, OLD)

# The world's name and the way to Eldrin differ per world, so those sentences are shown but not spoken.
LINES = {
    "talk.mechanical.spawn_spirit.welcome": LANG["talk.mechanical.spawn_spirit.welcome"],
    "talk.mechanical.spawn_spirit.eldrin": LANG["talk.mechanical.spawn_spirit.eldrin"].split(" His house")[0],
    "gui.mechanical.spawn_intro.body_1": "\n\n".join([
        LANG["gui.mechanical.spawn_intro.body_1"].split(" This land")[0],
        LANG["gui.mechanical.spawn_intro.body_2"], LANG["gui.mechanical.spawn_intro.body_3"]]),
}


ELDRIN_LINES = {k: LANG[k] for k in [f"talk.mechanical.eldrin.tale.{i}" for i in range(8)] + ["talk.mechanical.eldrin.again"]}
# what he mutters to himself: not lang keys, one sound event with a random pick
IDLE = ["Hmm...", "Now where did I put that page?", "Ten thousand years...", "No, no. That cannot be right.",
        "Ahh... my old bones.", "The stars... they were not there before."]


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


sounds = json.loads((A / "sounds.json").read_text(encoding="utf-8"))
for lines, who in ((LINES, SPIRIT), (ELDRIN_LINES, ELDRIN)):
    for lang_key, text in lines.items():
        speak(text, A / "sounds/voice" / f"{lang_key}.ogg", who)
        sounds["voice." + lang_key] = {"sounds": [{"name": "mechanical:voice/" + lang_key, "stream": True}]}
for i, text in enumerate(IDLE):
    speak(text, A / "sounds/voice/eldrin_idle" / f"{i}.ogg", ELDRIN)
sounds["eldrin.idle"] = {"subtitle": "subtitles.mechanical.eldrin.idle",
                         "sounds": [f"mechanical:voice/eldrin_idle/{i}" for i in range(len(IDLE))]}
(A / "sounds.json").write_text(json.dumps(sounds, indent=2) + "\n", encoding="utf-8")
