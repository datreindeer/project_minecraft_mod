# HP bars (TODO #29)

Code: `HpBars` (server: tiers as tags, damage/heal number payload), `client/HpBarsClient` (bars over heads, floating numbers,
boss bar hook), `client/BossBarArt` (hand-drawn boss bars). All drawing is plain GUI fills projected from the world, no textures.

## Tiers (entity type tags, `data/mechanical/tags/entity_type/`)
- **Normal** (everything else): 28x3 bar over the head, green to amber to red, a pale chunk where the health just was. Shows when a creature
  is hurt, stays 3.5 s, fades the last 0.75 s. Not shown on yourself, armor stands, invisible, dead or spectating creatures, or without line of sight; range 32.
- **Mini-boss** (`hp_miniboss`): 48x7 bar with gold frame, studs, diamond end-caps, ember-red fill and the name in gold above it. Stays 6 s, range 56.
  Mechanical: troll, vittra, giant centipede, cave bear, cave lion, polar bear, brown bear, woolly rhino, saltwater crocodile, siberian tiger, tiger,
  bloodbound knight, muspel, bog body, dune wraith, stone/corrupt/lost watcher. Vanilla: warden, ravager, iron golem, elder guardian, evoker, piglin brute, hoglin, zoglin.
- **Boss** (`hp_boss`): no bar over the head; the bar at the top of the screen (vanilla `ServerBossEvent` is still the transport; vanilla's rendering is cancelled
  via `CustomizeGuiOverlayEvent.BossEventProgress`). Style is chosen from the bar's name translation key, other bosses (Ender Dragon, Wither) get a plain bar in the vanilla colour.

Add a creature to a tier by adding its id to the tag (a datapack can too).

## Boss styles
| Boss | Look |
|---|---|
| Surt | black-red back, ember frame, yellow-to-red fill, flame tongues licking over the filled part, rising embers, tall flames at both ends |
| Frost Giant | icy blue, facet strokes and a glint across the fill, icicles under the bar, lens-shaped ice crystals at the ends |
| Sunless One | void black and violet, dark bands drifting through the fill, a black sun with rotating corona at each end |
| Gatewarden | iron frame with rivets, hot ember fill with glowing cracks, crenellated towers with a pulsing red slit |
| Elkwight | bone frame, moss green fill with wood grain, branching bone antlers with pulsing green lights |
| Giant Deer | gold frame and fill, larger antlers (five tines) and a crest stud |
| Woolly Mammoth | fur white to brown fill with shaggy tufts, curved ivory tusks at the ends |
| Lindworm | venom green, slithering highlight and scale seams, fangs and slit-pupil eyes that blink |

## Damage numbers
`LivingDamageEvent.Post` (health lost) and `LivingHealEvent` (capped to missing health) are gathered per creature and flushed every 4 ticks
(max 128 gathered, 48 numbers per flush), sent only to players within 48 blocks (optional payload `hp_number`). The client shows red damage and green `+heal`
numbers rising and fading over 1.3 s, larger for bigger hits, at most 64 at once. The payload also starts the bar timer.
