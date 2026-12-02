# Signposts (TODO #23)

A weathered wooden post two blocks high with up to **three** plank arms. Each arm ends in an arrowhead, points the true
compass way to one place and has its name and distance burned into both faces ("Ashford" / "412 m", "1.4 km"). Weathered
wood with moss, nails and a carved cap; arms come in three lengths (the shortest that holds the text at full size, a very
long name shrinks to fit the longest). Text colour by kind: Town oxblood, Village olive, Tribe Camp burnt umber, Ancient Oak
deep green, Waystone slate, **World Spawn light blue**.

## Where they stand (one each, placed by the structure, never more)
| Structure | Spot |
|---|---|
| Medieval Town | beside the road outside the main gate: gate + (7, -9) |
| Tribe Village | beside the path just outside the gate: 6 blocks along the arc from the path, radius WALL_R + 3 (part of the village layout, so Age rebuilds keep it) |
| Ancient Oak | past the roots at the way in: radius 24, a little off the door line |
| Waystone | just outside the steps, at a random corner of the 9 x 9 round the stone |
| World Spawn Monument | by the south stairs, x + 3, z + TERRACE + 2 (outside the platform and its 5 x 5 landing) |

`Signposts.place(level, box, x, z)` finds the ground (past leaves, logs and plants), refuses water and ground that cannot carry
it, and (given a structure piece's chunk box) places only in the chunk that holds the column. Old chunks do not get them
(no retrogen); a player can place one anywhere. Not in structures off this list.

## What the arms point at
Worldgen only places the post. The arms are chosen when the post has loaded and ticks (every 40 ticks it checks), on a
background thread, never in worldgen:
- **Known at once**: the world spawn monument (`SpawnMonument.centre`) and every Waystone within 3000 blocks (`Waystones.all`: the
  world's pairs, built yet or not, and hand-set ones).
- **Searched**: towns, tribe villages, Ancient Oaks and vanilla villages from the road network's place search
  (`RoadNetwork.found`, structure placement maths and the structure's own generation point check: no chunk is loaded or
  generated, so it works in unexplored land and shares the road planner's cache). First 1500 blocks, then 3000 if fewer than
  three places turn up. A post never points at its own place.
- **Choice** (`Signposts.choose`): the nearest of each kind first (so a town's post does not show three villages), then the
  nearest overall, at most three, nearest on top. The spawn always gets an arm when within 4000 blocks.
- Town and village names are the map's (`Villages.name`); the other kinds use their kind's name ("Tribe Camp", "Ancient Oak",
  "Waystone", "World Spawn"). The tribe's own name is not shown.
- At most four searches run at once, one thread; the result is applied on the server tick. A post searches again when it ticks
  after 72000 ticks (three days) without one; a failed search is retried after five minutes.

Block entity `SignpostBlockEntity` keeps the arms (kind, name, x, z) and the time of the search, saved and sent to the client.
The client draws the arms (`client/SignpostRenderer`): each arm is one of the `arm_*` states of the block (never placed),
drawn as a moving block, turned about the post by `Signposts.yaw(dx, dz)` (the game test `signpost_math` checks it against
the vector), with the text on both faces (the far face reads the right way round).

## Behaviour
- Breaks with an axe (or by hand), drops itself (either half drops one post, the other half goes without a drop), can be placed
  by players (creative tab; no recipe: it belongs to the places where it stands).
- Right-click lists the arms in chat: "To Ashford: 412 m east (x 220, z -94)" and gives the advancement **Which Way?**
  (Wilderness tab, under Chalk Downs).
- Arms are cosmetic: no collision beyond the post.

## Files
worldgen/Signposts.java (blocks, block entity, search, placing), worldgen/SignpostTest.java (game tests `signpost_math`,
`signpost_post`, `signpost_search`, `signpost_structures`), client/SignpostRenderer.java, scripts/gen_signpost.py (textures,
models, blockstate, item, lang, loot table, axe tag). Chain position: after gen_waystone, before gen_block_items / gen_heightmap /
gen_advancements. The advancement is in scripts/gen_advancements.py. Small edits elsewhere: `RoadNetwork.found` (places with their
start chunk), `Villages.name/kind` public, one call each in TribeVillageStructure (layout), AncientOakStructure,
MedievalTownStructure, Waystones.build and SpawnMonument.build.
