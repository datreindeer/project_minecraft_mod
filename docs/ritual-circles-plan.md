# Ritual Circles plan (TODO #51)

Inspired by Path of Exile 2 rituals. Decided with the user 2026-12-19. Not built yet.

## Idea
Random Ritual Circles in the world, themed by biome. Right-click the central altar to open a screen (level, waves, reward, Start / Leave). Start seals the arena with an invisible wall and runs waves of themed monsters ending in a unique boss. Win = rewards. Each circle is used up per party/player.

## Decisions
- **Placement:** random worldgen structure, themed by biome (blocks AND monsters).
- **Levels:** 5 (Level 1 near spawn, Level 5 far out), set by distance from 0,0. Biome sets the theme, not the level.
- **Waves:** 3 / 4 / 5 / 6 / 8 per level. The last wave is always the boss. Mobs per wave grow with wave number and level.
- **Monsters:** existing hostile mobs (Draugr, Necromancer, Mara, Gast, ...) picked to fit the biome theme, plus unique ones that unlock per level. Boss: one unique per **biome group** (see below), level only scales it.
- **Arena wall:** only players standing inside the circle at Start take part. An invisible wall around the circle blocks everything, in and out. Ender pearls, teleport and commands out are blocked inside. It breaks only when the boss is dead or all participants are dead. Logging out mid-fight = dead. Nobody can join late.
- **Death:** a dead participant becomes ghost/gravestone (see graves-plan) and gets no reward (or a small one).
- **Scaling:** no hard player cap; monster count and boss HP scale with participant count.
- **Reward:** per surviving player, own reward (no shared chest). Unique drops + materials by level: gems, metals, sometimes unique items. **Always at least one Experience Scroll** (existing items, `people/ExperienceScrolls.java`: Scroll of Experience 5 points, Greater 10, Superior 15; Greater and Superior have no source yet). Proposal: Level 1-2 = Experience, 3-4 = Greater, 5 = Superior.
- **Used up:** per player/party. After a clear the circle looks "burnt out" for that player, others can still run it. (Alternative if per-player state looks bad: dead for everyone.) Look of the burnt-out state to be decided by what looks best.
- **Look:** custom blocks per biome group (frosted stone for cold, scorched glass for sand, ...), altar in the middle, with a magic touch (floating runes, glow, particles, which flare during waves).

## Look (mockup approved 2026-12-19)
Mockup: https://claude.ai/artifact/2KT4tps55iApzjcbjCe4DJ. Rift-inspired, NOT friendly: black stone + bloodstone, glowing ember fissures radiating from the altar, blood/soot decals, jagged rubble spikes, spiked obelisks with slit eyes at the four diagonals, four braziers, blood bowl on the altar with an **Eye** above it. States: waiting (Eye shut, faint glow), running (Eye open, beam, barrier wall, enemies with red eyes), used up (dark, cracked, Eye shut and broken). Each biome group tints this base (frost rime, glass/sand, rot/fungus, ...). Big chains need a renderer, skipped.

**Look pass (2026-12-19, after the first in-game shots):** the edge no longer reads square: past the band the circle frays
into the land (Ritual Drift: ash/soot plus the land's snow, sand, mud, scree or chalk in ragged 1-3 layer patches that thin
out to a reach wandering with the angle; floor fragments out in the ground). A broken outer ring of standing stones at 12.1
(Ritual Ruin: tall leaning, stub, fallen, shard; in the land's stone, a fifth Rift-black) replaces the loose wall cubes.
The altar is a wide octagonal blood basin on a pillar with an ember slot, on a two-step dais with rounded corners and an
ember groove (Ritual Dais blocks). The shut Eye is a heavy veined lid with lashes and light leaking from its seam, tied to
the bowl by a haze and rising embers; the spent Eye is grey, cracked through, sunk and askew, shedding ash. Each group has
crusted obelisks (LOOK) and one big relic that reads from far off (Ritual Relic): cold ice spires, sand a half-buried beast
(row of giant ribs and skull) plus bones and sarcophagus lids, forest blighted root arches over the rim and pale fungus,
swamp drowned snags hung with moss, black pools and reeds, mountain slate spires, slate shards and fallen gargoyles,
plains two barrows with dolmen doors and grave slabs. Art: scripts/gen_ritual_blocks.py polish().

**Glow pass (2026-12-19, user: "does the circle match its boss/biome?" and "make the blocks sit together, connected
textures"):** every glowing part burns in its boss's colour (blockstate `look` 0-6, RitualProps.GLOW, 0 the Rift's ember
then Ritual.Group order): cold Hoarwight ice blue, sand Sun-Scoured King amber-gold, forest Rootmother sickly yellow-green,
swamp Drowned Mother drowned green (black-green bog blood in the bowl), mountain Stonehewn forge orange, plains Barrow
King grave-green. It reaches the floor's cracks and glyphs, the obelisks' rune line and slit eye, the brazier flames and
their particles (soul fire for cold, copper-green for forest/swamp/plains), the bowl's ember slot, the dais groove, and
while a ritual runs the barrier, the open Eye, its beam and the tether (RitualAltarRenderer.GLOW). The floor inside the
band is one block, Ritual Floor, whose PX/PZ pick its part of one carved 15 x 15 block picture per group (connected by
position like the Capital's paving): flagstones laid in rings with radial joints, the glyph band as twenty carved panels,
nine cracks running out from the dais into the seam ring, the bloodstone band as its own ring of slabs going ragged into
ash; the land's touch (frost, sand, moss, mud and black water, cool slate, chalk) is painted into it. The twelve variant
floor stones of phase 8 are no longer placed. The obelisk's sides read one 16 x 64 picture over its four blocks (a carved
channel with a burning rune line rising into the eye); the dais has seamless courses. Ritual Ash frays over the ground it
lies on (edge blending). Art: scripts/gen_ritual_blocks.py floor_pictures(), obelisk_tall(), dais_look(), glow_looks().

**Eye and floor per group (v0.493.1):** the open Eye is drawn on the shut one's outline (64 x 32, two blocks wide like
the shut and spent): the lid pulled back into a thick fold, a wet veined ball, the caruncle in the low inner corner, a big
striated iris in the group's colour with a dark limbal ring, a slit pupil the beam rises out of, a highlight, a soft rim
light on the lid margins (ritual_eye_open solid + ritual_eye_open_glow per look). Each group's floor is its own carving on
the same layout: cold frost-fern cracks round a double hexagon, hexagonal crystal glyphs, rime; sand a sun disc with
straight rays and a sawtooth cut, sun/scarab/pyramid glyphs, sand-filled cuts; forest forking roots with moss along them,
leaf/knot/tree-rune glyphs; swamp waving cracks and broken ripple rings, carved drip ripples, drowned-lantern and wave
glyphs, black water and algae in the joints; mountain hard angular faults with spurs, chisel tooling, claw/hammer/chisel
glyphs; plains burial-spiral and barrow-mound glyphs, chalk spirals in the outer course, chalk-white joints.

**Built as models (v0.498.0, 2026-12-20; the user approved the prototype pictures: "Ser jättebra ut"):** the circle's
own pieces are box models, not block models. scripts/gen_ritual_model.py makes them (run it AFTER gen_ritual_blocks.py:
it writes RitualGeometry.java, textures/entity/ritual/<piece>_<look>[_glow].png in the seven looks, and the floor
block's picture floor_<look>[_glow].png; `--shots <dir>` only draws pictures, no client). One shape throughout, the
talon: obelisks as fangs hooked in over the circle, claws cupping the blood bowl, braziers on talon legs, outer stones
leaning in like teeth, four chains from the obelisks binding a 3D Eye (stepped almond lids that part like jaws, a crown
of spines). Floor: four rings of flags each turned to its place on the ring (some heaved or gone) plus a kerb of
bloodstone teeth, carved from one polar picture (cracks, four channels to the obelisks, a glyph on every flag of the
second ring).
- **Who draws it:** RitualAltarRenderer, from the altar's block entity: floor, altar, four obelisks, four braziers, the
  Eye, and a stone on every Ritual Ruin block within 15 blocks (found by a scan every 100 ticks; tall -> fang or twin,
  stub, fallen, shard -> small twin). The glow layer is dimmed and breathing while the circle waits, full while a ritual
  runs, off for a player who has won it.
- **Blocks stay, unseen:** altar, obelisk, brazier, dais and Ritual Ruin blocks keep their collision, light, particles
  and loot but have RenderShape.INVISIBLE. Their old block models and the flat Eye textures are unused. Layout,
  RitualCircle and `/ritual regen` are unchanged; the biome relics are still blocks.
- **The floor block** still draws one picture across the circle, now the ground under the flags: a black crust that
  burns in its cracks. The flags stand about 1.5 px over its collision, so feet sink that much into them (raising the
  collision risks mobs spawned at floor level starting inside the block).
- **Different from the prototype pictures:** the game's layout rules: braziers at 7 on the axes, obelisks at (+-4, +-4),
  no gate of two tall stones, outer stones where the Ruin blocks are.
- **Learned from the client:** daylight shows every texel raw. The land's touch (rime, chalk...) must be thin and
  blended, bloodstone dark, and the ground's glow only in cracks; brazier flames are glow-only texels so nothing is left
  of them when the circle is dead.
- **Not verified in game:** the spent look, z-fighting, cost with many circles in view, view distance 160.

## Materials per level (agreed 2026-12-19; amounts are starting guesses, tune in play)
Per surviving player. Rift materials and Umbrite are NOT used here.

| Level | Waves | Scroll | Gems | Metals |
|---|---|---|---|---|
| I | 3 | Experience | 2-3 tier 1 (rough) | Tin, Lead (nuggets + ingots) |
| II | 4 | Experience | 2 tier 1 + 1-2 tier 2 (rough) | Bronze, Silver |
| III | 5 | Greater | 2-3 tier 2 + 1 tier 3 (rough) | Silver, Electrum, Wrought Iron |
| IV | 6 | Greater | 2 tier 3 + small chance tier 4 (Flawless) | Wrought Iron, Steel |
| V | 8 | Superior | 1-2 tier 3 + 1 tier 4 (Flawless) + chance of a magic gem | Steel (something new later) |

- Gems are rough (must be cut) on Levels I-III, Flawless on IV-V.
- Steel on IV-V is fine even though Steel Age is its own age (far-out circles need Iron Age to reach anyway).
- Magic gems (Seer's Eye, Emberheart, Dawnstone, Nightglass, Starfall Shard) can drop on Level V now, even though they cannot be set until the magic chisel exists.
- Every level also has a chance of a unique item (list still to do), one **biome-theme material** per biome group (e.g. cold pelts), and a bonus from the boss.
- Before building: check how common gems/metals already are in normal mining and tune against that.

## Bosses (draft 2026-12-19; names are placeholders)
One boss per biome group, **the same figure on every level but it grows (option B, decided)**. All new moves have a tell and can be dodged (see hostile-mobs-plan rules).

| Level | Form | What is new |
|---|---|---|
| I | Lesser (bound) | base moves only, chained and slow |
| II | same, faster | one extra move, its adds start helping |
| III | Phase 2 at half health | new attack, the arena changes (ice on the floor / dunes / ...) |
| IV | Awakened | breaks its chains: new body with extras, a 4th move, elites among the waves |
| V | True form | 3rd phase, a co-op move (e.g. a big attack two players must stand apart for), new look: larger, glowing |

Option C (a separate Level V finale boss per group) can be added later for a group that earns it.

| Biome | Boss | Look / moves | Unique items |
|---|---|---|---|
| Cold | The Hoarwight (frozen king in chains) | ice spikes from the floor, frost breath cone, ice walls | Rime Edge (weapon, slow), Hoarfrost Mantle (cloak, cold resist), Heart of Winter (charm) |
| Sand | The Sun-Scoured King (mummified, sand swirls) | buries players in sand, glass shards, sand whirls | Glasswind Blade, Mirage Cloak (dodge chance), Scarab Signet (ring) |
| Forest | The Rootmother (rotten tree-beast) | root lashes, thorn spirits as adds, root traps | Rootbite Axe, Heartwood Charm (regen), Sapling Cloak |
| Swamp | The Drowned Mother (bloated, leeches) | pulls players in, poison pools, leeches | Bogbound Dagger (poison), Mire Cloak, Lantern of the Drowned (charm) |
| Mountain | The Stonehewn (living statue, gargoyle lord) | stomps, throws blocks, sheds stone shards | Colossus Maul, Heartstone Amulet (knockback resist), Miner's Oath |
| Plains/Downs | The Barrow King (gravemound king, lord of the Draugr) | raises a skeleton army from mounds, chalk dust blinds, cold fog, bursting gravestones | Barrowblade (weapon, extra damage to undead), Chalk-Pale Shroud (cloak), Crown of the Mound (charm) |

- 3 uniques per boss (18 total). The 3rd is the **signature**, Level V only and rarest. Level I-II: small chance of the 1st; III-IV: the first two; V: all three.
- **Decided 2026-12-19:** a unique remembers the ritual level it came from (I-V) and its bonus scales with it. 18 uniques (3 per boss) is the count. The Rootmother fits the Warded Wood / Oak Folk lore.
- Per boss: 2 materials (40-60 %, more on high levels; recipes later), 1-2 misc (25-35 %, no use yet), 1 trophy (about 10 %, boss kill only, decoration/achievement).
- Existing accessories to stay clear of: Raven Talisman, Waystone Amulet, Atlas Charm, Silver/Gold/Electrum rings and necklaces, Elkwight Cloak, Polar Bear/Cheetah cloaks.

## Boss details (draft 2026-12-19; template approved with the Hoarwight)
Format per boss: moves per level, unique items (levels I-II / III-IV / V = the signature), materials (2, 40-60 %, more on high levels),
misc (1-2, 25-35 %, no use yet), trophy (1, about 10 %, boss kill only). Exact damage/HP/stat numbers come when it is built.

### Cold: The Hoarwight
| Level | Moves |
|---|---|
| I | **Ice Spikes** (tell: floor turns white 1.2 s). Chained, does not move. |
| II | + **Frost Breath** (cone, tell: chest glows). Frost Draugr adds help. |
| III | Phase 2 at half health: **Ice Wall** closes part of the arena, slippery ice floor. |
| IV | Awakened: breaks its chains and walks. **Shatter Leap**. Elites among the waves. |
| V | True form: larger, glowing blue. 3rd phase **Whiteout** (blizzard, survive by two players standing together/apart). |
Uniques: Rime Edge / Hoarfrost Mantle / **Heart of Winter**. Materials: Hoar Shard, Rimed Bone. Misc: Frozen Tear, Wolf-Fang of the North. Trophy: The Hoarwight's Crown.

### Sand: The Sun-Scoured King
| Level | Moves |
|---|---|
| I | **Sand Burst** (tell: sand is sucked in toward him). Bound in a sarcophagus. |
| II | + **Glass Shards** (cone). Scarab swarms as adds. |
| III | Phase 2: **Sand Whirls** roam the arena, the floor turns to slowing dunes. |
| IV | Awakened: unwraps and walks. **Burial** (pulls one player under the sand, the others free them by hitting). Elites: Mummies. |
| V | True form: larger, golden-white glow. 3rd phase **Sunfall** (a beam locks on one player; another must step in front to split it). |
Uniques: Glasswind Blade / Mirage Cloak / **Scarab Signet**. Materials: Fused Glass Shard, Sun-Dried Linen. Misc: Scarab Husk, Salt Crown Fragment. Trophy: Death Mask of the Sun-Scoured King.

### Forest: The Rootmother
| Level | Moves |
|---|---|
| I | **Root Lash** (tell: roots twitch). Bound by roots, does not move. |
| II | + **Root Traps** (snare) and Thorn Spirits as adds. |
| III | Phase 2: roots rise as maze walls, **Blight Spores** cloud. |
| IV | Awakened: uproots and walks. **Bramble Slam**. Elites: Thornwardens. |
| V | True form: huge, glowing heartwood. 3rd phase **Bloom** (spores heal her unless two players cut two root-hearts at the same moment). |
Uniques: Rootbite Axe / Sapling Cloak / **Heartwood Charm**. Materials: Blighted Sap, Heartwood Splinter. Misc: Thorn Bundle, Rotleaf Wreath. Trophy: The Rootmother's Heartknot.
**Built (feat/ritual-rootmother):** ritual.boss.Rootmother (+ RootmotherRoot lash/snare, RootmotherHeart, RootmotherThornSpirit = vex, RootmotherThornwarden = zombie, Blighted Root Wall block), client.ritual.boss.RootmotherClient, scripts/gen_rootmother.py. Numbers: lash 5+L (1 s tell), snare holds 2 s (1.5 s tell), slam ring 7+2L (1 s tell, jump it), spores poison cloud (1.5 s tell), walls 12 s, Bloom heals 2 %/s; Root-Hearts are entities (arena blocks can't be broken): co-op two hearts open 3 s of 5, struck within 1 s; solo one heart open 1 s of 4. Wired by `RitualBosses.register("forest", Rootmother::spawnForRitual)` at the merge.

### Swamp: The Drowned Mother
| Level | Moves |
|---|---|
| I | **Poison Pools** (tell: bubbles). Bound to a sunken throne. |
| II | + **Mire Pull** (tendril drags a player in) and Leeches as adds. |
| III | Phase 2: the arena floods ankle-deep (slow), will-o-wisps. |
| IV | Awakened: rises out of the water. **Drowning Grasp** (holds one player, the others free them). Elites: Drowned. |
| V | True form: swollen, glowing green. 3rd phase **Tide of Mire** (the water keeps rising; two players must light lanterns on opposite sides to push it back). |
Uniques: Bogbound Dagger / Mire Cloak / **Lantern of the Drowned**. Materials: Bog Pearl, Mire Moss. Misc: Leech Heart, Drowned Coin. Trophy: The Drowned Mother's Veil.

### Mountain: The Stonehewn
| Level | Moves |
|---|---|
| I | **Stomp** (tell: raises a foot, shockwave ring). Half-buried statue, does not walk. |
| II | + **Boulder Throw**, Stone Imps as adds. |
| III | Phase 2: sheds stone armor and gets faster; rocks fall in marked circles. |
| IV | Awakened: gargoyle wings, **Dive Slam**. Elites: Gargoyles. |
| V | True form: huge, glowing core. 3rd phase **Heartstone** (the core is only exposed when two pillars are toppled onto him at once). |
Uniques: Colossus Maul / Miner's Oath / **Heartstone Amulet**. Materials: Rubble Core, Chiselled Rune Stone. Misc: Gargoyle Wing Scrap, Old Quarry Chisel. Trophy: The Stonehewn's Face.

### Plains/Downs: The Barrow King
| Level | Moves |
|---|---|
| I | **Raise Dead** (3 skeletons from the mounds, tell: mound shakes). Sits on a barrow throne. |
| II | + **Chalk Dust** (blinds) and cold fog. |
| III | Phase 2: gravestones burst in marked areas, more mounds open. |
| IV | Awakened: rides a skeletal horse, **Charge**. Elites: Barrow Knights (armored Draugr). |
| V | True form: crown flares. 3rd phase **Call of the Mound** (a ring of dead; two players must stand on two grave slabs on opposite sides to seal the mounds). |
Uniques: Barrowblade / Chalk-Pale Shroud / **Crown of the Mound**. Materials: Grave Iron, Barrow Chalk. Misc: Burial Coin, Bone Hairpin. Trophy: The Barrow King's Skull.

**Built (7b, feat/ritual-barrow):** `ritual.boss.BarrowKing` (+ `BarrowKingMobs`, `BarrowKingTest`), client `client.ritual.boss.BarrowKingClient`, art `scripts/gen_barrow_king.py`. Scale 1.3/1.6/1.9/2.2/2.5. Throne, sword and horse are model parts shown by level (no blocks placed). Tells: Raise Dead 1.5 s (ground cracks, arms up), swat 0.7 s (arm up), Chalk Dust inhale 1.3 s then a 32-degree cone (Blindness 4 s), Bursting Graves 1.2 s rings, Charge rear 1 s then a straight line (on foot at V). III rises from the throne at half health. Call of the Mound at V below a third: slabs 4.5 from his start, hold 1 s together (solo: one slab, 8 s window instead of 15 s); an unsealed window surges and moves the slabs; sealing fells the ring, costs him 8 % health and stuns him 5 s. His dead never burn in the sun and crumble with him. In a ritual the altar's boss bar is used (his own only outside one).

## Unique items: effects (decided 2026-12-19, user handed the decisions to Claude)
Values are Level III (x1.0), starting guesses to tune in play. A unique remembers its ritual level: values x0.6 / 0.8 / 1.0 / 1.2 / 1.5 for Level I-V (cooldowns shortened the same way). Tooltip shows the level (Roman numeral). Rarity: EPIC on every level (gold frame, see rarity-tooltip-frames). **Bold** = signature (Level V only).

| Boss | Item | Type | Effect |
|---|---|---|---|
| Cold | Rime Edge | Sword | 7 damage. 25 % chance to slow the target (Slowness II, 3 s) |
| Cold | Hoarfrost Mantle | Cloak | 5 armor, 2 toughness, halves cold from the temperature system. Whoever hits you is slowed 1 s |
| Cold | **Heart of Winter** | Charm | Enemies within 5 blocks move 15 % slower, you never freeze. Drawback: slightly colder everywhere |
| Sand | Glasswind Blade | Sword | 6 damage, fast. Hits cause bleeding (3 s) |
| Sand | Mirage Cloak | Cloak | 4 armor, 10 % chance to dodge a hit completely, heat protection in desert |
| Sand | **Scarab Signet** | Ring | A scarab shell absorbs the next hit, renewed every 40 s |
| Forest | Rootbite Axe | Axe | 6 damage, +50 % tree felling. Every 10th hit roots the target 1 s |
| Forest | Sapling Cloak | Cloak | 4 armor, slow regen while standing on grass or in forest |
| Forest | **Heartwood Charm** | Charm | Every 30 s heals you and friends within 8 blocks 4 hearts (co-op) |
| Swamp | Bogbound Dagger | Dagger | 4 damage, fast. Stacking poison, +damage against poisoned |
| Swamp | Mire Cloak | Cloak | 4 armor, poison immune, no slowdown in water or mud |
| Swamp | **Lantern of the Drowned** | Charm | Double breath, sight underwater, a will-o-wisp lights the way (light 12) |
| Mountain | Colossus Maul | Hammer (two-handed) | 12 damage, slow. A critical hit stuns and knocks enemies back |
| Mountain | Miner's Oath | Charm | +15 % mining speed, immune to cave cold (Deep Rock warmth), ore shimmers nearby |
| Mountain | **Heartstone Amulet** | Neck | No knockback, 10 % less damage while standing still |
| Plains | Barrowblade | Sword | 7 damage, +50 % against undead |
| Plains | Chalk-Pale Shroud | Cloak | 4 armor, undead notice you from half the distance |
| Plains | **Crown of the Mound** | Charm | Below half health, once per 3 min: two skeleton guards help for 20 s |

Rules decided:
- Weapon types as listed (sword/axe/dagger/hammer), one per boss, not interchangeable.
- Drawbacks only where they are part of the item's story (Heart of Winter cold, Maul slow). No others.
- Weapons/tools have **1 gem slot** (not the usual number); cloaks, charms, rings, necks take no gems. A Ruby in a Level V weapon should stay stronger than a crafted one but not break the game.
- Calibration target (verify against Tools data when building, steel is +2.5 damage on a 2200-durability tool): Level III weapon about Iron level, Level V about Steel +15 %. Weapons are fixed items, not tool-part crafts, and are not repairable with crafting materials except the boss's own material.
- Advancements per item and per boss kill, in the age tabs (advancements-for-everything).
- **Built (phase 6, com.mechanical.ritual.items, art scripts/gen_ritual_items.py):** calibrated against Tools data, the weapons' damage at Level III is Rime Edge 6.5, Glasswind Blade 5.5 (speed 2.0), Rootbite Axe 8 (speed 1.0), Bogbound Dagger 4 (speed 2.4), Colossus Maul 12 (speed 0.6), Barrowblade 6.5 (iron sword 6, steel sword 6.5). Damage, armour and toughness scale on a gentler curve x0.8/0.9/1.0/1.1/1.2 so Level V lands at Steel +15 %; every effect (chances, durations, heals, radii, cooldowns) uses the full x0.6..1.5. `RitualItems.makeUnique(item, level)` makes the stack for the rewards. Repairs: the boss's two materials (tag `ritual_boss_drops/<group>_material`). Gems: the weapons are in `mechanical:gem_tools` (one gem, Gem Bench), but the set gem does not show on their sprite. Look pass (polish): every sprite redrawn or refinished (tinted outlines, grain, no loose pixels on the weapons so nothing floats in the hand); animated: Rime Edge and Glasswind Blade (a glint runs up the blade), Heart of Winter (frost glint), Heartwood Charm (sap pulse), Lantern of the Drowned (wisp flicker), Heartstone Amulet (ember pulse), Crown of the Mound (soul stones), the six trophies (eye glow, heartbeat, gold or frost glint) and the Chiselled Rune Stone.

## Biome groups (decided)
Cold, Sand/Desert, Forest, Swamp, Mountain/Stone, Plains/Downs (Scorched Barrens dropped 2026-12-19, Elkwight lives there). One boss and one block set each.

## Rules decided by Claude (2026-12-19, user: "answer your own questions")
- **Start:** everyone standing inside the inner ring (radius 6.5) when someone presses Start takes part. A 3-second countdown with the Eye opening; leaving the ring during it drops you out.
- **Barrier:** a cylinder at radius 11 (8.6 until v0.498.1) and 6.5 blocks high above the floor (plus a lid). Participants are pushed back if they reach it; non-participants are pushed out. Ender pearls, chorus fruit, `/tp`-like teleports by non-ops, Waystone/Homeward runes and mounts leaving are cancelled for participants while it stands. Blocks inside cannot be broken or placed by anyone (protects the arena).
- **Death:** normal death and graves rules (gravestone + ghost form, see graves-plan), but the gravestone appears just outside the barrier. The dead player is out of the ritual. Logging out = dead (on next login you are moved outside).
- **Fail:** all participants dead or out. Monsters despawn in ember smoke, the barrier falls, the circle stays **unused** (you may try again, nothing lost but your gear trip).
- **Win:** boss dead. Barrier falls, the Eye cracks, each surviving participant gets their reward in a personal **Ritual Cache** (opens only for that player, like a loot chest per UUID) on the altar; the circle is marked used for them.
- **Waves:** enemies spawn on the open ash behind the four obelisks with a 1.5 s ember tell. Count per wave = 3 + 2 x level + wave number, x (1 + 0.5 per extra participant). Next wave starts 5 s after the last enemy dies. Wave enemies drop **no items** (only XP), so circles cannot be farmed; rewards come from the cache.
- **Boss HP** = base(level) x (1 + 0.6 per extra participant). Base 120 / 180 / 260 / 360 / 500 for Level I-V (Mother Phantom has 150).
- **Solo:** the co-op moves (Level V) still work alone: the second action is not needed, but the window is shorter (e.g. one rune slab instead of two, half the time).
- **Peaceful:** circles stay asleep (screen shows "The circle sleeps").
- **Group size:** no cap. Each circle runs one ritual at a time; others see "A ritual is under way".
- **Used up** is stored per player UUID in the altar's block entity and synced to clients so each player sees their own look (eye shut / cracked).
- **Distance to level:** counted outward from the Old Ward wall (from 0,0 in worlds without one): Level I under 800 blocks, II 800-1600, III 1600-2600, IV 2600-4000, V beyond 4000. Never inside the Old Ward, Capital, towns or World Spawn. (Changed at merge 2026-12-19: from 0,0 most of Levels I-III lay inside the Ward.)
- **Frequency:** about one circle per 40x40 chunks (rare, a landmark), placed on flat-ish ground, biome group from the biome tag `mechanical:ritual_<group>`.
- **Advancements** go in the Folklore tab: "The Circle Wakes" (first start), one per boss kill, "True Form" (any Level V win), "Bound to None" (all six bosses), one per signature item.

## Phases (build order, each ends with its own gametests)
1. **Blocks + altar:** ritual block set (Rift base: black stone, bloodstone, fissure glow, obelisk segments, brazier, altar, the Eye block entity) as one set, biome tints later. `RitualAltarBlockEntity` with level, biome group, used-by UUIDs, running state. Op command `/ritual place <level> <group>` builds a circle at your feet (also the regen command for old/test worlds).
2. **Screen:** right-click the altar opens the info screen (pattern: `client.people.ExperienceScrollScreen` + payloads): level pips, waves, finale, players inside, reward preview, Start/Leave; server validates (not used, not running, inside ring, not Peaceful).
3. **Arena:** participants, countdown, barrier (server push + event cancels + client renderer for the wall), break/place lock, death/logout/fail/win flow, HUD (wave counter, enemies left, boss bar). Tested with a dummy wave.
4. **Waves:** spawn tables per biome group and level from existing mobs (Draugr, Necromancer, Mara, Gast, Runic Draugr, vanilla stand-ins where a themed mob does not exist yet), elites on IV-V, scaling by participants, no item drops.
5. **Rewards:** Ritual Cache per player, loot tables per level (26.x loot format: condition/type/modifier), Experience Scrolls, rough/Flawless gems, metals, biome-theme materials.
   - **Built (phases 4-5, feat/ritual-circles):** `RitualWaves` (spawn tables per group: Cold stray/Draugr/Runic Draugr/Mara, Sand husk/parched/cave spider/Necromancer, Forest spider/Draugr/cave spider/Mara, Swamp bogged/Draugr/witch/Mara, Mountain skeleton/silverfish/vindicator/Runic Draugr, Plains Draugr/skeleton/Runic Draugr/Necromancer; later kinds unlock on Levels II-III; elites 1 in 5 on IV, 1 in 3 on V: x2.5 health, x1.5 damage, glowing, "Elite ..."; every level +15 % health). Drowned and Gast left out (Drowned won't leave water by day, the Gast flees the braziers). Monsters raised or summoned inside a sealed arena join the ritual. `RitualBosses.register(group, factory)`: groups without a real boss get a named, scaled vanilla stand-in (Stray King, Dust King, Brood Mother, Bog King, Quarry Lord, Draugr Lord). Rewards rolled in Java (`RitualRewards`, tables in the class, not loot tables), into a `ritual_cache` two blocks north of the altar: a share per winner (27 slots, only its owner opens it, others hear the lock); emptied shares go on close, the cache with the last. Hook for uniques/boss loot: `RitualRewards.extraRolls`. Theme materials: Cold furs/polar bear pelt, Sand salt/fennec pelt/fulgurite, Forest pine resin/oak bark/ancient amber, Swamp dried peat/raw bog iron, Mountain slate/raw iron, Plains chalk/flint.
6. **Unique items + boss materials:** the 18 uniques with a `ritual_level` data component (I-V scaling, rarity, tooltip), 1 gem slot on weapons, boss materials/misc/trophies, art via a `scripts/gen_ritual_items.py`.
7. **Bosses**, one at a time, each its own sub-phase with model, animations, the per-level move set (B), sounds, advancement and gametest: 7a Hoarwight, 7b Barrow King, 7c Stonehewn, 7d Sun-Scoured King, 7e Rootmother, 7f Drowned Mother. Visual references: the boss mockups in the artifact.
8. **Worldgen:** the circle as a structure (placement, flat ground, distance -> level, biome group tags), per-group block tints/variants (frost rime, glass/sand, rot, moss, chalk, slate), the used-up look.
   *Built (feat/ritual-worldgen):* `ritual.worldgen.RitualCircleStructure` (structure + set `mechanical:ritual_circle`, random_spread 40/16, step top_layer_modification so it clears the trees; dry ground within 3 blocks under the circle and 5 at radius 15; ground filled under it and eased into a skirt to radius 15; never within 400 of 0,0 or 24 of the Old Ward line; Capital and town lands via StructureCapitalMixin). Biome tags `mechanical:ritual_<group>` (vanilla + mod surface biomes, no Scorched Barrens, oceans or rivers). `RitualTints`: two variant floor stones per group (~20 % / 10 % of the black stone) and the ash edge partly the land's own ground (snow, sand, rooted dirt, mud, gravel, calcite) with snow layers (cold) or moss (forest); `/ritual place` gets them too. Commands: `/ritual regen [radius]` (op, default 2000: builds every missing circle of the worldgen grid in explored land round you and builds old small ones anew, by the worldgen rules; unexplored land is left to worldgen), `/ritual generate [radius]` (op, builds one near you by the worldgen rules), `/ritual find` (nearest generated one, with level/group/block count when loaded). The used-up look stays the per-player cracked Eye of phase 3.
9. **Wrap-up:** advancements, registry.html + notes, docs/ages, progression.json guide, version bump, full gametest suite, push.

- **Client run 2 fixes (v0.493.0):** ritual monsters, bosses and adds never burn in sunlight (`MobSunBurnMixin` + `Ritual.MOB_TAG`); the shut Eye is a closed almond eye 2 blocks wide, 2 blocks over the bowl, light only from the seam; ritual blocks are in `minecraft:cannot_support_snow_layer`; calmer floor grain; Plains barrows are low domes, relics never on one-block pillars, one-block pits filled; `/ritual place` and `/ritual generate` add map marks; the map hover card shows one set of coordinates. Still open: the open Eye is old 32x16 art, coarser than the shut one.

## Open
- Boss mockups: Hoarwight and Barrow King done, the other four being drawn (artifact above). Final boss models follow these.
- Overlap check while building: Barrow King vs Wardens' Barrow lore (keep separate, the name is generic), Rootmother vs Warded Wood (she is a blighted thing, not an Oak Folk).
- **Playtest fixes (v0.498.1):** the arena is larger (barrier 8.6 -> 11, level ash out to 11, stones and relics moved out 2.5 blocks); the wall now holds a boss's own adds in and every other creature out (only the waves' monsters and players met it before; pets, mounts and Crown of the Mound guards of a participant pass); waves come out on open floor behind the obelisks and the boss clear of the dais, and any ritual monster found standing in a block is moved to the nearest free spot (`RitualAltarBlockEntity.free`, as it comes in and once a second); the bosses' arena middle is the altar.
