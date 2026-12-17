"""Spell system core (magic/Spells.java, BaseSpells.java, docs/staff-crafting-plan.md "Spell-typer").

- particles: mechanical:spell_glow (2 frames, soft stepped disc), spell_spark (4 frames, a twinkling four-point star),
  spell_shard (2 frames, an ice splinter with a lit facet). All drawn in white and grey, tinted in code.
- Nineteen base spells, one per element (Fireball, Ice Shard, Arcane Beam, Life Drain, Stone Spike, Gust, Chain Spark,
  Thorn Lash, Shade Bolt, Water Jet, Sunbeam, Blood Lance, Soul Wisp, Daze; high-end: Unmaking Beam, Starfall, Moonbeam,
  Dawnlight, Ember Stream).
- sounds.json: mechanical:spell.<name> pointing at the ElevenLabs clips in sounds/spell/ (scripts/gen_spell_sfx.py,
  standalone, costs credits), or at a vanilla placeholder where a clip is missing.
- damage types mechanical:spell and mechanical:spell_soul (through armour), their death messages; the entity tags
  mechanical:magical_creatures (double kill XP) and mechanical:fears_light (Sunbeam x2).
- lang: spell names, the no-spell message, subtitles, the bolt entity.
Advancements first_spell and channeler: gen_advancements.py. Run: python scripts/gen_spells.py"""
import json
from pathlib import Path

from PIL import Image

R = Path(__file__).resolve().parent.parent / "src/main/resources"
A, D = R / "assets/mechanical", R / "data"


def w(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


def merge(path, obj):
    old = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {}
    old.update(obj)
    w(path, old)


def png(name, rows, palette):
    """rows: strings of palette keys, '.' clear."""
    im = Image.new("RGBA", (len(rows[0]), len(rows)), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != ".":
                im.putpixel((x, y), palette[ch])
    path = A / "textures/particle" / f"{name}.png"
    path.parent.mkdir(parents=True, exist_ok=True)
    im.save(path)


# white, the alpha stepping down from the heart: a glow that reads as light, not a dot
GLOW = {"4": (255, 255, 255, 255), "3": (255, 255, 255, 190), "2": (255, 255, 255, 120), "1": (255, 255, 255, 60), "0": (255, 255, 255, 26)}
png("spell_glow_0", ["..0110..",
                     ".012210.",
                     "01233210",
                     "12344321",
                     "12344321",
                     "01233210",
                     ".012210.",
                     "..0110.."], GLOW)
png("spell_glow_1", ["........",
                     "...00...",
                     "..0110..",
                     ".012210.",
                     ".012210.",
                     "..0110..",
                     "...00...",
                     "........"], GLOW)
STAR = {"w": (255, 255, 255, 255), "s": (255, 255, 255, 170), "f": (255, 255, 255, 80)}
png("spell_spark_0", [".......", "...f...", "...s...", ".fswsf.", "...s...", "...f...", "......."], STAR)
png("spell_spark_1", ["...f...", "...s...", "...s...", "fsswssf", "...s...", "...s...", "...f..."], STAR)
png("spell_spark_2", [".......", ".f...f.", "..s.s..", "...w...", "..s.s..", ".f...f.", "......."], STAR)
png("spell_spark_3", [".......", ".......", "...f...", "..fwf..", "...f...", ".......", "......."], STAR)
# grey facets so the tint gives a pale lit side, the element colour, and a darker edge
ICE = {"w": (255, 255, 255, 255), "l": (226, 232, 236, 240), "m": (176, 186, 196, 230), "d": (120, 132, 146, 220)}
png("spell_shard_0", ["......wl",
                      ".....wlm",
                      "....wlmd",
                      "...wlmd.",
                      "..llmd..",
                      ".lmmd...",
                      "lmdd....",
                      "dd......"], ICE)
png("spell_shard_1", ["...w....",
                      "..wlm...",
                      "..wlm...",
                      ".wlmmd..",
                      ".llmmd..",
                      "..lmd...",
                      "..md....",
                      "...d...."], ICE)
w(A / "particles/spell_glow.json", {"textures": [f"mechanical:spell_glow_{i}" for i in range(2)]})
w(A / "particles/spell_spark.json", {"textures": [f"mechanical:spell_spark_{i}" for i in range(4)]})
w(A / "particles/spell_shard.json", {"textures": [f"mechanical:spell_shard_{i}" for i in range(2)]})


def snd(name, pitch=1.0, volume=1.0, weight=1):
    return {"name": name, "type": "event", "pitch": pitch, "volume": volume, "weight": weight}


SOUNDS = {
    "mana_empty": [snd("block.fire.extinguish", 1.2, 0.5), snd("block.candle.extinguish", 0.6, 0.9)],
    "interrupt": [snd("block.amethyst_block.break", 1.8, 0.8)],
    "awaken": [snd("block.amethyst_block.resonate", 1.4, 1.0)],
    "fizzle": [snd("block.fire.extinguish", 1.9, 0.35), snd("block.candle.extinguish", 0.8, 0.9)],
    "fireball.cast": [snd("entity.blaze.shoot", 1.15, 0.8), snd("item.firecharge.use", 1.2, 0.9)],
    "fireball.impact": [snd("entity.generic.explode", 1.55, 0.55), snd("item.firecharge.use", 0.7, 1.0)],
    "ice_shard.cast": [snd("block.amethyst_cluster.break", 1.6, 0.9), snd("entity.player.hurt_freeze", 1.8, 0.5)],
    "ice_shard.impact": [snd("block.glass.break", 1.5, 0.7), snd("block.amethyst_block.break", 1.4, 0.9)],
    "arcane_beam.start": [snd("block.beacon.activate", 1.7, 0.7)],
    "arcane_beam.loop": [snd("block.beacon.ambient", 1.5, 0.9), snd("block.amethyst_block.resonate", 1.8, 0.5)],
    "life_drain.start": [snd("entity.evoker.prepare_attack", 0.6, 0.6)],
    "life_drain.loop": [snd("block.sculk_catalyst.bloom", 0.6, 0.8), snd("particle.soul_escape", 0.7, 1.0, 2)],
    "stone_spike.cast": [snd("entity.evoker_fangs.attack", 0.7, 0.8)],
    "stone_spike.impact": [snd("block.dripstone_block.break", 0.6, 1.0), snd("item.mace.smash_ground", 1.2, 0.6)],
    "gust.cast": [snd("entity.breeze.wind_burst", 1.0, 0.9), snd("entity.wind_charge.wind_burst", 1.1, 0.9)],
    "chain_spark.cast": [snd("entity.lightning_bolt.impact", 1.9, 0.35), snd("block.beacon.deactivate", 2.0, 0.5)],
    "chain_spark.impact": [snd("block.copper_bulb.turn_on", 1.4, 0.9)],
    "thorn_lash.cast": [snd("entity.player.attack.sweep", 1.4, 0.7), snd("block.vine.break", 0.8, 1.0)],
    "thorn_lash.impact": [snd("enchant.thorns.hit", 1.0, 0.9), snd("block.sweet_berry_bush.break", 0.9, 0.8)],
    "shade_bolt.cast": [snd("entity.illusioner.cast_spell", 0.7, 0.7), snd("particle.soul_escape", 0.5, 1.0)],
    "shade_bolt.impact": [snd("entity.illusioner.mirror_move", 0.6, 0.8), snd("block.sculk.break", 0.7, 0.9)],
    "water_jet.start": [snd("item.bucket.empty", 1.3, 0.9), snd("entity.generic.splash", 1.4, 0.6)],
    "water_jet.loop": [snd("block.water.ambient", 1.6, 1.0), snd("entity.player.swim", 1.3, 0.6)],
    "sunbeam.start": [snd("block.beacon.power_select", 1.6, 0.7), snd("block.amethyst_block.chime", 0.9, 1.0)],
    "sunbeam.loop": [snd("block.beacon.ambient", 1.9, 0.9), snd("block.amethyst_block.chime", 1.2, 0.5)],
    "blood_lance.cast": [snd("item.trident.throw", 0.8, 0.9), snd("entity.player.hurt_sweet_berry_bush", 0.7, 0.6)],
    "blood_lance.impact": [snd("item.trident.hit", 0.8, 1.0), snd("block.honey_block.break", 0.6, 0.8)],
    "soul_wisp.cast": [snd("particle.soul_escape", 1.2, 1.0, 2), snd("block.soul_sand.break", 1.5, 0.6)],
    "soul_wisp.impact": [snd("entity.vex.hurt", 0.6, 0.7), snd("particle.soul_escape", 0.6, 1.0)],
    "daze.cast": [snd("entity.illusioner.prepare_mirror", 1.4, 0.7), snd("block.amethyst_block.resonate", 1.6, 0.6)],
    "daze.impact": [snd("entity.allay.item_given", 0.7, 0.8), snd("block.note_block.chime", 1.7, 0.4)],
    "unmaking_beam.start": [snd("block.end_portal.spawn", 1.8, 0.4), snd("entity.warden.sonic_charge", 1.4, 0.6)],
    "unmaking_beam.loop": [snd("block.respawn_anchor.ambient", 0.6, 1.0), snd("entity.warden.heartbeat", 1.6, 0.6), snd("block.sculk_shrieker.shriek", 2.0, 0.15)],
    "starfall.cast": [snd("block.beacon.power_select", 1.9, 0.7), snd("block.amethyst_block.chime", 1.5, 1.0)],
    "starfall.impact": [snd("entity.firework_rocket.large_blast", 0.7, 1.0), snd("item.mace.smash_ground_heavy", 1.3, 0.7)],
    "moonbeam.start": [snd("block.amethyst_block.resonate", 0.8, 0.7), snd("block.beacon.activate", 1.9, 0.5)],
    "moonbeam.loop": [snd("block.amethyst_block.chime", 0.6, 0.6), snd("block.beacon.ambient", 1.3, 0.6)],
    "dawnlight.start": [snd("block.beacon.activate", 1.3, 0.7), snd("block.amethyst_block.chime", 1.1, 1.0)],
    "dawnlight.loop": [snd("block.beacon.ambient", 1.1, 0.7), snd("block.amethyst_cluster.step", 1.4, 0.5)],
    "ember_stream.start": [snd("item.firecharge.use", 0.8, 1.0), snd("entity.blaze.shoot", 0.7, 0.7)],
    "ember_stream.loop": [snd("block.fire.ambient", 0.8, 1.0), snd("entity.blaze.burn", 0.7, 0.8)],
    # runes (magic/Runes, RuneSpells)
    "rune.inscribe": [snd("block.enchantment_table.use", 1.2, 0.8), snd("block.amethyst_block.resonate", 1.2, 1.0)],
    "rune.scrape": [snd("block.grindstone.use", 1.4, 0.6)],
    "flame_burst.cast": [snd("entity.blaze.shoot", 0.7, 1.0), snd("item.firecharge.use", 0.6, 1.0)],
    "frost_nova.cast": [snd("block.glass.break", 0.7, 1.0), snd("entity.player.hurt_freeze", 0.7, 0.9)],
    "dawnflare.cast": [snd("block.beacon.power_select", 1.7, 0.7)],
    "dawnflare.impact": [snd("entity.firework_rocket.blast", 1.3, 0.8), snd("block.amethyst_block.chime", 0.8, 1.0)],
    "dawnflare.end": [snd("block.candle.extinguish", 0.7, 1.0)],
    "warding.cast": [snd("block.beacon.activate", 1.4, 0.8)],
    "warding.absorb": [snd("item.shield.block", 1.4, 0.7), snd("block.amethyst_block.hit", 0.8, 1.0)],
    "warding.end": [snd("block.amethyst_block.break", 0.8, 0.9)],
    "thunderclap.cast": [snd("entity.lightning_bolt.impact")],
    "updraft.cast": [snd("entity.breeze.wind_burst")],
    "updraft.loop": [snd("entity.breeze.idle_ground")],
    "quake.cast": [snd("item.mace.smash_ground_heavy")],
    "quake.loop": [snd("block.rooted_dirt.break")],
    "bramble_field.cast": [snd("block.vine.break")],
    "bramble_field.loop": [snd("block.sweet_berry_bush.break")],
    "veil.cast": [snd("entity.illusioner.mirror_move")],
    "withering_ground.cast": [snd("entity.evoker.prepare_attack")],
    "withering_ground.loop": [snd("particle.soul_escape")],
    "blood_rite.cast": [snd("block.honey_block.break")],
    "mind_snare.cast": [snd("entity.illusioner.prepare_mirror")],
    "mind_snare.loop": [snd("block.amethyst_block.resonate")],
    "brood_call.cast": [snd("entity.phantom.ambient", 1.3, 1.0), snd("entity.phantom.swoop", 1.2, 1.0)],
    "brood_call.bite": [snd("entity.phantom.bite", 1.4, 0.9)],
    "brood_call.end": [snd("particle.soul_escape", 1.3, 1.0, 2)],
}


def files(name, vanilla):
    """The ElevenLabs clips of a sound (gen_spell_sfx.py: sounds/spell/<name>_<n>.ogg), else the vanilla placeholder."""
    made = sorted((A / "sounds/spell").glob(f"{name}_*.ogg"))
    return [{"name": f"mechanical:spell/{f.stem}", "volume": 1.0} for f in made] or vanilla


merge(A / "sounds.json", {f"spell.{k}": {"subtitle": f"subtitles.mechanical.spell.{k}", "sounds": files(k, v)} for k, v in SOUNDS.items()})

w(D / "mechanical/damage_type/spell.json", {"message_id": "mechanical.spell", "exhaustion": 0.0, "scaling": "never"})
# Soul Wisp: the same death messages, through armour
w(D / "mechanical/damage_type/spell_soul.json", {"message_id": "mechanical.spell", "exhaustion": 0.0, "scaling": "never"})
_armor = D / "minecraft/tags/damage_type/bypasses_armor.json"
_tag = json.loads(_armor.read_text(encoding="utf-8")) if _armor.exists() else {"values": []}
if "mechanical:spell_soul" not in _tag["values"]:
    _tag["values"].append("mechanical:spell_soul")
    w(_armor, _tag)
# endermen, the folklore beings and everything of the Rift: a spell kill of these pays double MAGIC XP
MAGICAL = ["minecraft:enderman", "minecraft:endermite", "minecraft:vex", "minecraft:evoker", "minecraft:allay"] + [
    "mechanical:" + n for n in ["huldra", "will_o_wisp", "jungle_spirit_mask", "tomte", "nacken", "bog_body", "frost_giant", "dune_wraith",
                                "bergsra", "ember_enderman", "ash_husk", "ashen_wretch", "chain_wraith", "bloodbound_knight", "eye_acolyte",
                                "gatewarden", "sunless_one", "free_wretch", "corrupt_watcher", "rift_wretch", "lost_watcher",
                                "necromancer", "runic_draugr", "mara", "gast"]]
w(D / "mechanical/tags/entity_type/magical_creatures.json", {"values": MAGICAL})
# Sunbeam burns these twice as hard: the undead and the creatures of the dark (bog, barrens, the Rift)
w(D / "mechanical/tags/entity_type/fears_light.json", {"values": ["#minecraft:undead"] + [
    "mechanical:" + n for n in ["bog_body", "dune_wraith", "ash_husk", "ashen_wretch", "chain_wraith", "bloodbound_knight", "eye_acolyte",
                                "gatewarden", "sunless_one", "free_wretch", "corrupt_watcher", "rift_wretch", "mara", "gast"]]})

SUBTITLES = {"mana_empty": "Magic runs dry", "interrupt": "Spell broken", "awaken": "Magic awakens", "fizzle": "Spell fizzles", "fireball.cast": "Fireball whooshes", "fireball.impact": "Fireball bursts",
             "ice_shard.cast": "Ice Shard flies", "ice_shard.impact": "Ice Shard shatters", "arcane_beam.start": "Arcane Beam ignites",
             "arcane_beam.loop": "Arcane Beam hums", "life_drain.start": "Life Drain takes hold", "life_drain.loop": "Life Drain pulls",
             "stone_spike.cast": "Stone Spike called", "stone_spike.impact": "Stone spikes burst up", "gust.cast": "Gust blasts",
             "chain_spark.cast": "Chain Spark crackles", "chain_spark.impact": "Spark jumps", "thorn_lash.cast": "Thorn Lash cracks",
             "thorn_lash.impact": "Thorns strike", "shade_bolt.cast": "Shade Bolt flies", "shade_bolt.impact": "Shade Bolt bursts",
             "water_jet.start": "Water Jet gushes", "water_jet.loop": "Water Jet rushes", "sunbeam.start": "Sunbeam shines",
             "sunbeam.loop": "Sunbeam hums", "blood_lance.cast": "Blood Lance flies", "blood_lance.impact": "Blood Lance strikes",
             "soul_wisp.cast": "Soul Wisp drifts", "soul_wisp.impact": "Soul Wisp strikes", "daze.cast": "Daze ripples", "daze.impact": "Someone is dazed",
             "unmaking_beam.start": "Unmaking Beam tears open", "unmaking_beam.loop": "Unmaking Beam grinds",
             "starfall.cast": "Starfall called", "starfall.impact": "A star strikes", "moonbeam.start": "Moonbeam shines",
             "moonbeam.loop": "Moonbeam hums", "dawnlight.start": "Dawnlight rises", "dawnlight.loop": "Dawnlight glows",
             "ember_stream.start": "Ember Stream roars", "ember_stream.loop": "Ember Stream burns", "rune.inscribe": "Rune burns into a staff", "rune.scrape": "Rune scraped off",
             "flame_burst.cast": "Flame Burst roars", "frost_nova.cast": "Frost Nova cracks", "dawnflare.cast": "Dawnflare flies",
             "dawnflare.impact": "Dawnflare opens", "dawnflare.end": "Dawnflare fades", "warding.cast": "Warding rises",
             "warding.absorb": "Ward takes a blow", "warding.end": "Ward fades",
             "thunderclap.cast": "Thunder claps",
             "updraft.cast": "Updraft rises",
             "updraft.loop": "Updraft whirls",
             "quake.cast": "Ground breaks open",
             "quake.loop": "Ground quakes",
             "bramble_field.cast": "Brambles burst up",
             "bramble_field.loop": "Brambles creep",
             "veil.cast": "Darkness rolls out",
             "withering_ground.cast": "Ground withers",
             "withering_ground.loop": "Withering Ground groans",
             "blood_rite.cast": "Blood Rite bursts",
             "mind_snare.cast": "Mind Snare opens",
             "mind_snare.loop": "Mind Snare warbles", "brood_call.cast": "Brood answers the call", "brood_call.bite": "Brood Spirit bites",
             "brood_call.end": "Brood Spirit fades"}
# Frost Nova's ice on water (magic/SpellFrostBlock): looks like vanilla's frosted ice
w(A / "blockstates/spell_frost.json", {"variants": {f"age={i}": {"model": f"minecraft:block/frosted_ice_{i}"} for i in range(4)}})
merge(A / "lang/en_us.json", {
    **{f"subtitles.mechanical.spell.{k}": v for k, v in SUBTITLES.items()},
    "spell.mechanical.fireball": "Fireball", "spell.mechanical.ice_shard": "Ice Shard",
    "spell.mechanical.arcane_beam": "Arcane Beam", "spell.mechanical.life_drain": "Life Drain",
    "spell.mechanical.stone_spike": "Stone Spike", "spell.mechanical.gust": "Gust", "spell.mechanical.chain_spark": "Chain Spark",
    "spell.mechanical.thorn_lash": "Thorn Lash", "spell.mechanical.shade_bolt": "Shade Bolt",
    "spell.mechanical.water_jet": "Water Jet", "spell.mechanical.sunbeam": "Sunbeam", "spell.mechanical.blood_lance": "Blood Lance",
    "spell.mechanical.soul_wisp": "Soul Wisp", "spell.mechanical.daze": "Daze",
    "spell.mechanical.unmaking_beam": "Unmaking Beam", "spell.mechanical.starfall": "Starfall", "spell.mechanical.moonbeam": "Moonbeam",
    "spell.mechanical.flame_burst": "Flame Burst", "spell.mechanical.frost_nova": "Frost Nova", "spell.mechanical.dawnflare": "Dawnflare",
    "spell.mechanical.thunderclap": "Thunderclap", "spell.mechanical.updraft": "Updraft", "spell.mechanical.quake": "Quake",
    "spell.mechanical.bramble_field": "Bramble Field", "spell.mechanical.veil": "Veil", "spell.mechanical.withering_ground": "Withering Ground",
    "spell.mechanical.blood_rite": "Blood Rite", "spell.mechanical.mind_snare": "Mind Snare",
    "spell.mechanical.brood_call": "Brood Call", "entity.mechanical.brood_spirit": "Brood Spirit",
    "spell.mechanical.warding": "Warding", "entity.mechanical.spell_zone": "Spell", "block.mechanical.spell_frost": "Spell Frost",
    "spell.mechanical.dawnlight": "Dawnlight", "spell.mechanical.ember_stream": "Ember Stream",
    "tooltip.mechanical.staff.spell_health": "Spell: %s (%s health, %s s cooldown)",
    "tooltip.mechanical.staff.spell_cast": "Spell: %s (%s mana, %s s cooldown)",
    "tooltip.mechanical.staff.spell_channel": "Spell: %s (hold, %s mana/s)",
    "tooltip.mechanical.staff.no_spell": "No spell for this element yet",
    "message.mechanical.spell.none": "This staff's element has no spell yet",
    "entity.mechanical.spell_bolt": "Spell",
    "death.attack.mechanical.spell": "%1$s was struck down by magic",
    "death.attack.mechanical.spell.player": "%1$s was struck down by %2$s's magic",
    "death.attack.mechanical.spell.item": "%1$s was struck down by %2$s with %3$s",
})
print("spells written")
