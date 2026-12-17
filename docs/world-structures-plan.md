# World structures plan (TODO #34)

Goal: make the world more fun to explore and the roads more interesting. Many small, varied things to stumble on, each with a reason to stop (loot, a person, a view, a story).

## What exists (reuse, don't rebuild)
- Free-standing features: `StoneAgeFeature` subclasses (AbandonedCampsite, HermitsHut, Cairn, BurialMound, MinerCamp, ...) = Feature + placed_feature + biome_modifier + chest loot table (see `hermits_hut`). Cheapest way to add a scattered structure.
- Roads: `RoadNetwork` (towns, gates, roads from the seed), `RoadMap`, `RoadsideRuins`/`WardRoadside` (sites planned from roads, built by the chunk holding the middle, not on the road). Pattern for anything road-bound.
- People: `CapitalGuard`/`GuardKind`, `StoneWatcher(s)`, villagers with professions (HermitsHut already spawns one).
- Rule: every new structure also gets an op regenerate command (structure-regen-command), advancements, registry notes.

## Catalogue (examples from the wishlist + additions)

### A. Scattered (biome-modifier features, no roads)
1. **Ruins with loot** — 4 sizes: broken wall + chest, collapsed tower stump, ruined farmhouse, small ruined chapel. Biome-tinted stone, moss/snow/sand per climate, vines.
2. **Watchtower** — wood/stone tower on a rise, 1-2 guards on top, bell, chest on the lower floor. Hostile-free ring.
3. **Hamlet house** — lone house with a villager of a random job (smith, fletcher, cartographer, shepherd, beekeeper, herbalist...), matching workbench + garden + animals. Sometimes a family.
4. **Shepherd/logger/charcoal camps** — workers + job-site props, fire, huts.
5. **Standing stones / wayshrines / dead-man's camp / overturned wagon / bandit-looted campsite / hunter's blind** — tiny finds, 1 chest or 1 story prop.
6. **Wells, mills, lone bridge-keeper hut, ferry landing, lighthouse/beacon on coast, hermit cave.**

### B. Road-bound (planned from the road network, built beside/across the road)
1. **Stone road gate** — arch across the road, 6-10 block wall stub each side (ends in a small tower or tapers to rubble), 2 guards, bell. Sits on long straight stretches between towns; one per road section, far from towns.
2. **Waystation/inn** — stable, well, bench, fire, traveller NPC who trades or tells rumours (caravans stop here).
3. **Milestones and signposts** — cheap, every N blocks, name next town + distance (signposts.md exists).
4. **Toll bridge house**, **crossroads shrine/gallows/market stall**, **burnt cart ambush site** (loot + monsters, danger variety), **roadside well + trough**.
5. **Guard patrol** — 2 guards walking a road section between a gate and a tower.

### C. Hooks that make them matter
- Loot tiers by distance from spawn (0,0): near = bread/tools, far = rarer, ruins deeper = Rarity-framed items.
- Each structure type gets a small note/advancement ("Found a hamlet"), plus 1-2 are quest givers (capital-quests-plan).
- Guards/villagers react to monsters; nights show lit windows/lanterns.

## Phases (each: own worktree, one gametest per structure, regen command, registry notes, advancement)
1. **Framework**: one shared `Scatter` helper (min spacing, biome list, flat check, loot by distance), `/structure regen`-style command. Then A1 ruins (4 types) + A5 small finds. *Smallest visible win.*
2. **Watchtower + hamlet houses** (A2, A3): people spawning, jobs, persistent.
3. **Road sites framework**: `RoadSites.sites(net)` modelled on `WardRoadside.sites`, spacing and avoidance of towns/other sites; first user = **road gate** (B1) with wall stubs + guards.
4. **Waystation, milestones, burnt cart, bridge house** (B2-B5).
5. **Camps and coast/water pieces** (A4, A6).
6. Playtest pass: density tuning (target: something new every ~150-250 blocks of travel on a road, every ~300-500 off road).

## Decisions (2026-12-15)
- Guards get their own rougher **road warden** look (not the Capital guard skin).
- Gates may be locked/closed, but are never a hard block: you can always walk around them (wall stubs are short).
- Density as proposed: ~1 new thing per 150-250 blocks along a road, ~300-500 off road.
