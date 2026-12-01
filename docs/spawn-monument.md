# World Spawn Monument (#21, v0.301.0)

New players arrive on a ruined platform with a pale blue spirit waiting for them.

## The ruin
- Weathered **Dolomite** (bricks, mossy and cracked bricks, chiseled bricks, polished dolomite, brick stairs and slabs).
- A **platform** (9x9, corners cut) one block over the median ground, a **terrace** (13x13, corners cut, ragged eroded rim)
  one lower, stairs up on all four sides. Founded down to solid ground (or up out of water).
- At the heart a **Spirit Sigil** (carved rune star, glowing lines pulsing outward, light 15) inside a ring of chiseled bricks, and round that a ring of eight **Spirit Runes** (small glowing runes, light 11) so the platform itself glows at night.
  The open 5x5 in the middle is where players land.
- Four **orb pillars** at the platform corners (two heights), each carrying a **Spirit Orb** (light-blue orb in a carved
  cradle, light 15, animated pulse, motes of light circling and rising).
- A **gateway arch** over the north stairs with rounded corners and an orb on the keystone; the **south arch has fallen**
  (one foot and a lintel stub stand, the pieces lie in the grass). Broken stubs flank the east and west stairs, a toppled
  column lies to the west. Vines on pillars and the terrace edge, moss carpet, loose dolomite rocks and flowers round it.
- Trees (and stumps) within 11 blocks are removed and hummocks sloped down, so it stands in a small open glade.

## The Spawn Spirit (entity `spawn_spirit`)
- Translucent, pale blue apparition: long glowing-tipped hair, circlet with a gem, glowing eyes and heart, a robe that
  thins into a swaying tail of light, three motes circling it. Full-bright (lit by its own light) with an emissive layer.
- Floats in a slow figure of eight over its post (north edge of the platform, between two orb pillars, facing south over
  the platform). Players spawn facing north, towards it.
- Cannot be harmed (only damage that bypasses invulnerability, e.g. /kill), does not attack, no knockback, not pushable.
- Every 15 s it raises its arms and draws streams of light from the orbs into its hands, then sheds a ring of light.
- Right-click: the talk screen with its welcome (`talk.mechanical.spawn_spirit.welcome`, scripts/gen_dialog.py) and the
  advancement **A Light at the Start** (Stone Age tab, under the root).
- Restored automatically: while a player is within 64 blocks and the post's entities are loaded, a missing spirit is put back.

## When it is built
- **New worlds**: `LevelEvent.CreateSpawnPosition` marks it owed (SavedData `mechanical:spawn_monument`); on server start it
  is built on the first dry, even column spiralling out from the vanilla spawn (8 blocks apart, up to 64 out), the world
  spawn is set to the platform centre (yaw 180) and `respawn_radius` to 2. Built once.
  Not in game-test servers, worlds named `*Shots` (screenshot harnesses), or with env `MECHANICAL_NOSPAWNRUIN` set.
- **Existing worlds** never build it by themselves. An op runs `/structure world_spawn` (at their position) or
  `/structure world_spawn <x> <z>`: it builds there, moves the world spawn there and sets respawn_radius 2.

## Maps
Landmark kind `world_spawn` (dashboard/Landmarks): its own icon on the in-game map (client/map/MapArt) and the web
dashboard (dashboard/app.js): a stepped platform between two pillars with orbs. Listed under Places as "World Spawn".

## Files
worldgen/SpawnMonument.java (blocks, build, record, command), people/SpawnSpirit.java, people/SpawnSpiritTest.java
(gametest `spawn_monument`), client/people/SpawnSpiritModel/Client/Geometry, scripts/gen_spawn_monument.py (orb and sigil
textures/models, spirit skins + geometry, lang). Shots: client/DeepShots.java script (`new <world> <seed>`, `tpspawn`, `talk`, `map`).
