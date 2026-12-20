# World Spawn Monument (#21, v0.301.0; Highwatch since v0.420.0)

New players arrive inside Highwatch, the Ward's fallen watch tower, with a pale blue spirit waiting for them.

## The ruin: Highwatch (`worldgen/Highwatch.java`, docs/warded-wood-ruins-plan.md §1)
- Weathered **Dolomite**: a roofless round tower, inner diameter 15, wall two thick and 12-19 high, leaning toward its high
  side, one five-wide round **arch** (an orb in a niche over its keystone). Joist holes, corbels and two rotten beam ends where
  the floors were, four **Spirit Orbs** in wall niches, a broken spiral stair of 13 treads ending in mid-air by the breach.
- At the heart the **Spirit Sigil** inside a ring of chiseled bricks and eight **Spirit Runes**; the open 5x5 round it is
  where players land. Old paving with grass and moss toward the wall.
- The top toppled out from the high side: a 22-30 block line of rubble, three long wall sections on their side, crown stones
  (Fallen Crown Stone) and the beacon's wreck (Broken Beacon Basket, Rusted Grates, a chain) at the far end.
- Whole trees are cleared round it (trunk, roots, their own leaves; old root plates too), with now and then a stump; the
  cut's steps are eased with Grass Stairs and Grass Slabs. A signpost stands beside the arch.
- In a world with The Old Ward the arch faces the road to Eldrin's house and all three main roads start in front of it
  (RoadNetwork.planInner); they go round the tower, never over the rubble, and their columns are kept clear of stones.
  Elsewhere (no wall, game tests, old worlds) the arch faces south and the fall comes from the seed.

cks sloped down, so it stands in a small open glade.

## The Spawn Spirit (entity `spawn_spirit`)
- Translucent, pale blue apparition: a nimbus of light behind the head, long hair down the back, a circlet with a star
  gem, eyes of light, a shawl and a glowing heart, bell sleeves with hanging tails, two ribbons from the sash, a robe in
  torn tiers (a band of runes on the second) thinning into a swaying tail of light. A tilted wheel of runes turns round
  its hips with three stars riding on it. Full-bright (lit by its own light) with an emissive layer.
- Model, both skins and SpawnSpiritGeometry.java come from one table in scripts/gen_spawn_monument.py;
  `--shots <dir>` only draws pictures of it (scripts/model_scene.py, no client) and writes nothing to the mod.
- Floats in a slow figure of eight over its post (three north of the sigil, inside the tower, facing south). Players
  spawn facing north, towards it.
- Cannot be harmed (only damage that bypasses invulnerability, e.g. /kill), does not attack, no knockback, not pushable.
- Every 15 s it raises its arms and draws streams of light from the orbs into its hands, then sheds a ring of light.
- Right-click: the talk screen with its welcome (`talk.mechanical.spawn_spirit.welcome`, scripts/gen_dialog.py) and the
  advancement **A Light at the Start** (Stone Age tab, under the root).
- Restored automatically: while a player is within 64 blocks and the post's entities are loaded, a missing spirit is put back.

## When it is built
- **New worlds**: `LevelEvent.CreateSpawnPosition` marks it owed (SavedData `mechanical:spawn_monument`); on server start it
  is built at the seed's spawn anchor (WardAnchors) in a world with The Old Ward, else on a dry, even forest column near the
  origin; the world spawn is set to the sigil (yaw 180) and `respawn_radius` to 2. Built once.
  Not in game-test servers, worlds named `*Shots` (screenshot harnesses), or with env `MECHANICAL_NOSPAWNRUIN` set.
- **Existing worlds** never build it by themselves. An op runs `/structure world_spawn` (at their position) or
  `/structure world_spawn <x> <z>`: it builds there, moves the world spawn there and sets respawn_radius 2.

## Maps
Landmark kind `world_spawn` (dashboard/Landmarks): its own icon on the in-game map (client/map/MapArt) and the web
dashboard (dashboard/app.js): a broken round tower with its arch, an orb over it and fallen stones. Listed under Places as "Highwatch".
**World Spawn ground**: the 3 x 3 chunks round the monument's chunk (the monument in the middle one) are washed in the
spirit's light blue (159,232,255) with a thin bright edge, under every other land: in-game as `MapMarks.Kind.SPAWN` (made
from the landmark in `MapMarks.parse`, hover readout "World Spawn ground") and on the dashboard by `spawnGround()` in app.js.

## The protected ground (`worldgen/SpawnGround`)
The World Spawn ground (the same 3 x 3 chunks the maps mark; `SpawnMonument.isProtected(level, pos)` is two integer compares
against the stored monument chunk, overworld only) is held by old magic:
- **No hostile mob appears**: anything that is a Monster by category or an Enemy (the mod's Rift, deep folk and folklore
  monsters, night dangers, hordes) is refused by `EntityJoinLevelEvent` whatever spawned it (natural, spawner, event, the
  mod's own spawners that bypass FinalizeSpawn, NightDangers included). Mobs loaded from disk are left to the spirit.
- **The spirit's magic**: every 10 ticks the Spawn Spirit looks over the ground (at most 3 mobs a look); a hostile mob in it is hit by
  a beam of light from the spirit, turns to light-blue dust (particles, a soft crystal sound) and is `discard()`ed, never killed:
  no drops, no XP, no carcass or butchery item, no death event. Never people, animals, pets, players, Stone Watchers or other NPCs.
  The spirit itself stays invulnerable and passive.
- **Nothing can be broken or placed over** by anyone but creative players and ops (level 2, to repair the ruin): block breaking
  (cancelled, and mining speed 0 so nothing cracks), block placing, flint and steel, fire charges and buckets. A survivor
  who tries sees "The ground here is bound by old magic" in the action bar.
- **Explosions** (creeper, TNT, wither) lose every block in the ground from their list; **mob griefing** (enderman pickup etc.)
  is off there; **lightning** is stopped; **pistons** whose 13 blocks of reach touch the ground do not move.
- **Not covered** (no event to hook): fire that spreads by itself (only vines, moss carpet and leaves burn; lightning, flint
  and fire charges are refused) and fluid flowing over loose blocks such as carpets.
- Gametest `spawn_ground`.

## New worlds begin in a forest
`SpawnMonument.onStarted` first looks for the nearest forest-type biome to the origin (`forestNear`, `ServerLevel#findClosestBiome3d`,
32 blocks apart, radius 3200): `isForest` = the tag `minecraft:is_forest` (vanilla forest, flower forest, birch, old growth
birch, dark forest, and the mod's Deciduous Forest, data/minecraft/tags/worldgen/biome/is_forest.json). The usual site search
(`site`, dry and even ground, spiralling out 8 apart, up to 64) then only accepts columns whose biome is a forest, so the
glade clearing leaves the monument in a clearing of the forest. Nothing found (or no even forest ground): the old behaviour,
near vanilla's spawn.

**Placed from the seed (v0.417.0, docs/warded-wood-ruins-plan.md §2).** In a world with The Old Ward the monument, Eldrin's
house and Lindholt no longer probe the generated ground: `WardAnchors` works all their places (and Ashford's site) out from
the seed alone, before any chunk exists, so the roads inside the wall can be planned to them (`RoadNetwork.planInner`). The
same rules, judged on the noise's base heights (`ChunkGenerator#getBaseHeight`, water where the surface stands over the
floor or a region engine river runs) and the biome source instead of loaded chunks: the monument on the first dry column
even within 2 spiralling out from the nearest forest, forest 20 blocks round it; Eldrin on the flattest of up to 40 seeded
chunk middles 150-450 out; Lindholt on the flattest of `Lindholt.sites`, now at least 100° round from Eldrin's bearing where
the seed allows. All of them keep 24-40 blocks clear of the road network's structures (Tribe Villages, Ancient Oaks, towns).
`onStarted` then builds each exactly there; worlds without a wall, and the `/structure` commands in old worlds, keep the
old ground probing. The three roads leave by the monument's stairs (one per side).

## The world's name
Always **Ealdmark** (`SpawnMonument.worldName()`, lang key `place.mechanical.ealdmark`; `docs/warded-wood-plan.md`). The
random per-seed names (`nameFor`) are gone; a name an old world stored in the `mechanical:spawn_monument` record is ignored.
Shown in the welcome, and the intro's whole first page is now spoken (no per-world sentence left out).

## The first arrival (`people/SpawnIntro`, client `SpawnIntroScreen`)
- **Who**: per player, saved on the player (attachment `spawn_intro`: 0 never seen, 1 pending, 2 done). On join a player with
  state 0 gets it only if the monument stands within 32 blocks, they have under a minute of play time and not a single skill XP;
  every other state-0 player is marked done silently, so everyone already in an old world (AmandaTest) never gets it.
  State 1 (left mid-intro) restarts it on the next join. `/spawnintro <player>` (op) replays it.
- **Frozen**: while the session lasts the player is put back at their anchor every tick, movement zeroed, all incoming
  damage and attacks cancelled. The screen cannot be closed (Escape does nothing); the server re-sends it every 2 s, so a
  closed screen comes straight back. Disconnecting ends the session; state stays pending.
- **Screen**: page one, the Spawn Spirit's portrait and "Welcome to <world name>" with its words; page two, "Choose where your
  strength begins": 10 points, + and - on each of the 21 skills (also the mouse wheel), a row of glowing pips for the points left,
  Reset, and Confirm when all 10 are given. Light-blue pixel-art frame with a halo.
- **A point** is one level in that skill (XP up to the next level, so +3 is level 4; max 10 on one skill, level 11). Toasts and the
  skill-level advancements fire as usual.
- **Server checks** (never trusts the packet): the player is in the intro, the list is exactly one number per skill, none
  negative, none above 10, sum at most 10. A refused answer asks again.
- **Timeout**: after 5 minutes without an answer every skill gets an even share (47 XP, a bit under half a level each) and the player is freed.
- Advancement **First Strengths** (Stone Age tab, under A Light at the Start) when the points are given.

## Files
worldgen/SpawnMonument.java (blocks, build, record, command), people/SpawnSpirit.java, people/SpawnSpiritTest.java
(gametest `spawn_monument`), people/SpawnIntro.java and SpawnIntroTest.java (gametests `spawn_intro`, `spawn_forest`), client/people/SpawnIntroScreen, SpawnSpiritModel/Client/Geometry, scripts/gen_spawn_monument.py (orb and sigil
textures/models, spirit skins + geometry, lang). Shots: client/DeepShots.java script (`new <world> <seed>`, `tpspawn`, `talk`, `map`, `intro next|pts A=1,B=2|confirm`).
