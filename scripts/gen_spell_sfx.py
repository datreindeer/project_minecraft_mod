"""Spell sound effects from ElevenLabs sound generation: mechanical:spell.<name> -> sounds/spell/<name>_1.ogg, <name>_2.ogg
(two variants, Minecraft picks one; gen_spells.py lists whichever exist and falls back to the vanilla placeholder).

Not part of the generator chain: it costs ElevenLabs credits (about 40 per generated second). Existing clips are kept;
delete an .ogg to make it again. Needs ffmpeg/ffprobe and an API key in ~/.elevenlabs_key. Run: python scripts/gen_spell_sfx.py
Run gen_spells.py afterwards (it reads the files to write sounds.json).

Kinds: cast/impact/start/shared are one-shots (silence trimmed, soft fade out). A loop is played again every 20 ticks
(BaseSpells: tick % 20 == 10), so it is cut to exactly 1.0 s and its tail is crossfaded into its head: one clip's end
runs straight into the next one's start. All clips: mono 44.1 kHz ogg vorbis, about -18 LUFS.
"""
import json, re, subprocess, sys, tempfile, urllib.error, urllib.request
from pathlib import Path

OUT = Path(__file__).resolve().parent.parent / "src/main/resources/assets/mechanical/sounds/spell"
VARIANTS = 2
BUDGET = 25000          # credits this run may spend at most
PER_SECOND = 40         # estimate: credits per requested second of sound
LOOP_LEN, LOOP_FADE = 1.0, 0.15
API = "https://api.elevenlabs.io/v1"

# name: (prompt, seconds asked for). Names ending .loop are loops. Ordered by importance.
S = {
    "awaken": ("A soft magical awakening: a gentle rising chime of glass bells and a warm shimmering swell, wonder, fantasy game, no voice", 1.8),
    "fizzle": ("A failed spell: a dry weak crackle and a small puff of air, a magic spark sputtering out, short", 0.7),
    "fireball.cast": ("A fireball being cast: a roaring fiery whoosh that rushes away, crackling flames, fantasy spell", 1.0),
    "fireball.impact": ("A fireball explosion: a deep fiery boom with a crackling burst of flames and embers, short", 0.9),
    "ice_shard.cast": ("An ice shard cast: a sharp crystalline whoosh with a bright glassy chime, icy, fantasy spell", 0.8),
    "ice_shard.impact": ("Ice shattering: a crisp crystalline crack and tinkling glass shards, frozen impact", 0.8),
    "stone_spike.cast": ("Earth magic summoned: a low rumble with grinding stone, rock rising from the ground", 1.0),
    "stone_spike.impact": ("Stone spikes bursting out of the ground: a heavy rock crack and rumble, debris falling", 0.9),
    "gust.cast": ("A powerful gust of wind: a strong airy whoosh blast, rushing air, fantasy spell", 1.0),
    "chain_spark.cast": ("A lightning spell: a sharp electric zap and crackle, buzzing arc of electricity", 0.8),
    "chain_spark.impact": ("An electric spark hitting a target: a short crackling zap with a sizzle", 0.6),
    "thorn_lash.cast": ("A whip of thorny vines: a creaking wooden snap and a leafy rustle, whip crack, nature magic", 0.9),
    "thorn_lash.impact": ("Thorns lashing a target: a snapping vine crack with a wet leafy rustle", 0.7),
    "shade_bolt.cast": ("A dark shadow spell: a low whispering hiss and a dark airy whoosh, sinister, fantasy", 1.0),
    "shade_bolt.impact": ("A shadow bolt bursting: a dull dark thump with a hissing whisper fading out", 0.8),
    "blood_lance.cast": ("A blood magic spear thrown: a wet visceral pulse and a sharp whoosh, dark fantasy", 0.9),
    "blood_lance.impact": ("A wet visceral stab: a squelching thud with a dark throbbing pulse, dark fantasy", 0.8),
    "soul_wisp.cast": ("A ghostly spirit released: a faint eerie wail and a whispering airy drift, haunting, fantasy", 1.1),
    "soul_wisp.impact": ("A ghost striking: a short hollow ghostly wail and cold whispering breath", 0.9),
    "daze.cast": ("A psychic spell: a warbling wobbling ripple of strange sound, dreamy and dizzy, fantasy", 1.0),
    "daze.impact": ("A mind being dazed: a woozy warbling chime that wobbles down, psychic ripple", 0.9),
    "starfall.cast": ("A celestial spell called: a deep rising whoosh with a shimmering starry chime, epic fantasy", 1.2),
    "starfall.impact": ("A star crashing down: a huge deep boom with a bell-like ringing shimmer, epic fantasy impact", 1.0),
    "mana_empty": ("A magic channel running dry: a fading fluttering hum that gutters out with a soft sad pop", 0.9),
    "interrupt": ("A spell broken by a blow: a sudden glassy crackle snap as magic energy shatters, short", 0.6),
    "arcane_beam.start": ("An arcane energy beam igniting: a resonant humming charge-up that swells quickly, magical", 0.7),
    "life_drain.start": ("A death magic spell taking hold: a hollow rattling rasp with a dark draining pull", 0.7),
    "water_jet.start": ("A jet of water bursting out: a gushing splash and rush of a stream starting", 0.6),
    "sunbeam.start": ("A beam of holy light starting: a bright shimmering chime with a choir-like glow", 0.7),
    "unmaking_beam.start": ("A dimensional rift tearing open: a dissonant grinding tear, unsettling and wrong, dark fantasy", 0.8),
    "moonbeam.start": ("A moonlight beam starting: a soft ethereal humming glow, gentle and mystical", 0.7),
    "dawnlight.start": ("A warm golden light rising: a gentle rising chime of bells, hopeful and warm", 0.7),
    "ember_stream.start": ("A stream of embers igniting: a crackling roaring burst of flame starting", 0.6),
    "arcane_beam.loop": ("Continuous arcane energy beam: a steady resonant magical hum with gentle pulsing, seamless loop", 2.0),
    "life_drain.loop": ("Continuous life draining: a hollow rattling rasp with a slow dark pulling drone, seamless loop", 2.0),
    "water_jet.loop": ("A continuous jet of water: a steady rushing stream of splashing water, seamless loop", 2.0),
    "sunbeam.loop": ("Continuous holy light: a bright warm shimmering chime drone with a faint choir, seamless loop", 2.0),
    "unmaking_beam.loop": ("A continuous dissonant tearing drone: unsettling grinding and warbling, dark fantasy, seamless loop", 2.0),
    "moonbeam.loop": ("Continuous moonlight: a soft ethereal humming with faint twinkling, calm and mystical, seamless loop", 2.0),
    "dawnlight.loop": ("Continuous golden light: a warm gentle rising shimmer of soft bells, hopeful, seamless loop", 2.0),
    "ember_stream.loop": ("A continuous stream of fire: a steady crackling roaring flame, seamless loop", 2.0),
    # runes (magic/Runes, RuneSpells); the zones' loops play again every 20 ticks (SpellZone)
    "rune.inscribe": ("A magic rune being burned into wood: a sizzling hiss with a glowing resonant chime settling, fantasy crafting", 1.2),
    "rune.scrape": ("Scraping a carved rune off a wooden staff with a blade: dry wood scraping and a small magic spark dying, short", 0.8),
    "flame_burst.cast": ("A dragon breath burst of fire: a short roaring cone of flame blasting out, fierce and hot, fantasy spell", 1.2),
    "frost_nova.cast": ("A frost nova: a sharp burst of cold air and ice cracking outward in a ring, crystals forming, fantasy spell", 1.1),
    "dawnflare.cast": ("A small ball of sunlight launched: a bright warm shimmering whoosh, holy magic", 0.8),
    "dawnflare.impact": ("A magical light bursting open and staying: a soft radiant bloom with a bright choir-like chime", 1.2),
    "dawnflare.end": ("A magic light going out: a gentle descending chime fading into a soft puff", 0.9),
    "warding.cast": ("A magic shield rising: a deep warm resonant hum with a glassy shimmer closing around, protective spell", 1.2),
    "warding.absorb": ("A blow striking a magic shield: a dull glassy thud with a resonant ring, short", 0.7),
    "warding.end": ("A magic shield dissolving: a soft glassy crumble and a fading shimmer", 0.9),
    "thunderclap.cast": ("A thunderclap right beside you: a huge sharp crack of thunder with a short rolling boom and electric sizzle", 1.4),
    "quake.cast": ("The ground splitting open: a heavy deep rock crack with stones tumbling and a rumble", 1.3),
    "updraft.cast": ("A whirlwind rising from the ground: a swelling rush of air spiralling upward, fantasy wind spell", 1.2),
    "bramble_field.cast": ("Thorny vines bursting out of the soil: creaking stretching wood, snapping twigs and rustling leaves, nature magic", 1.2),
    "veil.cast": ("A wave of magical darkness rolling out: a deep breathy dark whoosh with faint whispers, sinister", 1.4),
    "withering_ground.cast": ("Cursed ground spreading: a hollow groan from below with rattling bones and a dark hiss, necromancy", 1.3),
    "blood_rite.cast": ("A blood ritual: a heavy heartbeat thump, then a wet burst of liquid magic outward, dark fantasy", 1.3),
    "mind_snare.cast": ("A hypnotic spell opening: a strange warbling swell with reversed chimes, dizzying, psychic magic", 1.2),
    "updraft.loop": ("Continuous whirlwind: steady rushing spiralling wind, seamless loop", 2.0),
    "quake.loop": ("Continuous earthquake: a steady deep rumble with grinding and rattling stones, seamless loop", 2.0),
    "bramble_field.loop": ("Continuous creeping thorny vines: steady creaking wood and rustling leaves, seamless loop", 2.0),
    "withering_ground.loop": ("Continuous cursed ground: a low hollow groaning drone with a faint rattle and hiss, seamless loop", 2.0),
    "mind_snare.loop": ("Continuous hypnotic spell: a steady wobbling warbling hum, dreamy and dizzy, seamless loop", 2.0),
    "brood_call.cast": ("Ghostly flying creatures summoned: a hollow airy swell with three distant eerie screeches and a rush of spectral wings, fantasy spell", 1.8),
    "brood_call.bite": ("A ghost creature swooping and biting: a quick airy whoosh ending in a soft spectral snap, short", 0.7),
    "brood_call.end": ("A small ghost dissolving: a soft breathy sigh fading into a faint shimmer, quiet", 1.0),
}
# vanilla-less test hook: python gen_spell_sfx.py name [name...] only makes those


def key():
    return (Path.home() / ".elevenlabs_key").read_text(encoding="utf-8-sig").strip()


def call(path, body=None):
    request = urllib.request.Request(API + path, json.dumps(body).encode() if body else None,
                                     {"xi-api-key": key(), "Content-Type": "application/json"})
    with urllib.request.urlopen(request, timeout=120) as response:
        return response.read()


def used():
    sub = json.loads(call("/user/subscription"))
    return sub["character_count"], sub["character_limit"]


def generate(prompt, seconds, loop):
    body = {"text": prompt, "duration_seconds": seconds, "prompt_influence": 0.6}
    for attempt in (1, 2):
        try:
            return call("/sound-generation?output_format=mp3_44100_128", body | ({"loop": True} if loop else {}))
        except urllib.error.HTTPError as e:  # status only: never the headers
            print("  API error", e.code, "(retrying)" if attempt == 1 else "")
            if e.code == 422 and loop:
                loop = False
        except OSError as e:
            print("  network error", type(e).__name__, "(retrying)" if attempt == 1 else "")
    raise RuntimeError("generation failed")


def ff(*args):
    subprocess.run(["ffmpeg", "-v", "error", "-y", *map(str, args)], check=True)


def length(path):
    return float(subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", path],
                                capture_output=True, text=True, check=True).stdout)


SIL = "silenceremove=start_periods=1:start_threshold=-50dB:start_silence=0.02"
FINAL = ["loudnorm=I=-18:TP=-1.5:LRA=11", "-ac", "1", "-ar", "44100", "-c:a", "libvorbis", "-q:a", "4"]


def convert(mp3, ogg, loop, tmp):
    trimmed = Path(tmp) / "trim.wav"
    if loop:  # one second plus the crossfade overlap, the overlap faded from the tail into the head
        ff("-i", mp3, "-af", f"{SIL},apad=pad_dur=2", "-t", LOOP_LEN + LOOP_FADE, "-ac", 1, "-ar", 44100, trimmed)
        ff("-i", trimmed, "-filter_complex",
           f"[0]atrim=0:{LOOP_LEN},asetpts=PTS-STARTPTS[a];[0]atrim={LOOP_LEN}:{LOOP_LEN + LOOP_FADE},asetpts=PTS-STARTPTS[t];"
           f"[t][a]acrossfade=d={LOOP_FADE}:c1=tri:c2=tri,{FINAL[0]}[o]", "-map", "[o]", *FINAL[1:], ogg)
        return
    ff("-i", mp3, "-af", f"{SIL},areverse,{SIL},areverse", "-ac", 1, "-ar", 44100, trimmed)
    d = length(trimmed)
    ff("-i", trimmed, "-af", f"afade=t=out:st={max(d - 0.1, 0):.3f}:d=0.1,{FINAL[0]}", *FINAL[1:], ogg)
    lift(ogg, tmp)


def lift(ogg, tmp):
    """loudnorm stops at the peak, so a sharp crack with a soft body ends up too quiet: raise it and hold the peaks down."""
    log = subprocess.run(["ffmpeg", "-hide_banner", "-i", str(ogg), "-af", "apad=pad_dur=1,ebur128", "-f", "null", "-"],
                         capture_output=True, text=True, check=True).stderr
    loudest = max(float(m) for m in re.findall(r"M:\s*(-?[\d.]+)", log))
    if loudest > -19:
        return
    wav = Path(tmp) / "lift.wav"
    ff("-i", ogg, wav)
    ff("-i", wav, "-af", f"volume={-17 - loudest:.1f}dB,alimiter=limit=0.8:level=0:latency=1", *FINAL[1:], ogg)


def main():
    only = sys.argv[1:]
    todo = [(n, v) for n, v in S.items() if (not only or n in only) for v in range(1, VARIANTS + 1) if not (OUT / f"{n}_{v}.ogg").exists()]
    est = sum(S[n][1] * PER_SECOND for n, _ in todo)
    before, limit = used()
    print(f"{len(todo)} clips to make, estimated {est:.0f} credits (cap {BUDGET}); used {before} of {limit}")
    OUT.mkdir(parents=True, exist_ok=True)
    for n, v in todo:
        spent = used()[0] - before if v == 1 else None
        if spent is not None and spent > BUDGET:
            print("budget cap passed, stopping"); break
        prompt, seconds = S[n]
        loop = n.endswith(".loop")
        with tempfile.TemporaryDirectory() as tmp:
            mp3 = Path(tmp) / "raw.mp3"
            try:
                mp3.write_bytes(generate(prompt, seconds, loop))
                convert(mp3, OUT / f"{n}_{v}.ogg", loop, tmp)
            except (RuntimeError, subprocess.CalledProcessError) as e:
                print("  failed:", n, v, type(e).__name__); continue
        print(n, v)
    after = used()[0]
    print(f"used {before} -> {after} (spent {after - before})")


if __name__ == "__main__":
    main()
