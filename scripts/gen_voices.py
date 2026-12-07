"""NPC voices from ElevenLabs. A clip is named after the lang key it is spoken for: sound event
mechanical:voice.<key>, played by client.people.Voices when a dialog shows that key.

Not part of the generator chain: it costs characters. Existing clips are kept; delete an .ogg to make it again.
Needs ffmpeg and an API key in ~/.elevenlabs_key.
"""
import json, subprocess, tempfile, urllib.request
from pathlib import Path

A = Path(__file__).resolve().parent.parent / "src/main/resources/assets/mechanical"
LANG = json.loads((A / "lang/en_us.json").read_text(encoding="utf-8"))

SARAH = "EXAVITQu4vr4xnSDxMaL"
# the ghost: a swell before each word, a doubled voice and a long tail
GHOST = ("apad=pad_dur=2.5,highpass=f=180,areverse,aecho=0.8:0.6:90|180:0.3|0.18,areverse,"
         "chorus=0.6:0.9:50|70:0.45|0.4:0.3|0.45:2.3|1.9,aecho=0.8:0.8:110|230|410|620:0.45|0.35|0.25|0.15,treble=g=3,loudnorm")

welcome = LANG["talk.mechanical.spawn_spirit.welcome"]
# The world's name and the way to Eldrin differ per world, so those sentences are shown but not spoken.
LINES = {
    "talk.mechanical.spawn_spirit.welcome": welcome,
    "talk.mechanical.spawn_spirit.eldrin": welcome + "\n\n" + LANG["talk.mechanical.spawn_spirit.eldrin"].split(" His house")[0],
    "gui.mechanical.spawn_intro.body_1": "\n\n".join([
        LANG["gui.mechanical.spawn_intro.body_1"].split(" This land")[0],
        LANG["gui.mechanical.spawn_intro.body_2"], LANG["gui.mechanical.spawn_intro.body_3"]]),
}


def speak(text, ogg):
    key = (Path.home() / ".elevenlabs_key").read_text(encoding="utf-8-sig").strip()
    body = {"text": text, "model_id": "eleven_multilingual_v2",
            "voice_settings": {"stability": 0.65, "similarity_boost": 0.75, "speed": 0.85}}
    request = urllib.request.Request(f"https://api.elevenlabs.io/v1/text-to-speech/{SARAH}", json.dumps(body).encode(),
                                     {"xi-api-key": key, "Content-Type": "application/json"})
    with tempfile.TemporaryDirectory() as tmp:
        mp3 = Path(tmp) / "raw.mp3"
        with urllib.request.urlopen(request, timeout=120) as response:
            mp3.write_bytes(response.read())
        out = Path(tmp) / "out.ogg"
        subprocess.run(["ffmpeg", "-v", "error", "-i", mp3, "-af", GHOST, "-ac", "1", "-ar", "44100", "-c:a", "libvorbis", "-q:a", "4", out], check=True)
        ogg.write_bytes(out.read_bytes())


sounds = json.loads((A / "sounds.json").read_text(encoding="utf-8"))
for lang_key, text in LINES.items():
    ogg = A / "sounds/voice" / f"{lang_key}.ogg"
    ogg.parent.mkdir(parents=True, exist_ok=True)
    if not ogg.exists():
        speak(text, ogg)
        print(len(text), "characters:", ogg.name)
    sounds["voice." + lang_key] = {"sounds": [{"name": "mechanical:voice/" + lang_key, "stream": True}]}
(A / "sounds.json").write_text(json.dumps(sounds, indent=2) + "\n", encoding="utf-8")
