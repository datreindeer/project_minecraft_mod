# Gems in tools: plan (built v0.314.0, 2026-12-02)

Rule from the user: **every Flawless gem fits every tool** at the Gem Bench and gives a bonus, a stat or something unique.
The rarer the gem, the better. **Magic gems** need a chisel that can work magic (it does not exist yet), so until then they
cannot be set.

Built in v0.314.0 as proposed below (table with exact values in docs/ages/02-bronze-age.md). Citrine has no "never freezes" part: tools do not freeze. Still open: the magic chisel and what the magic gems do.

## Rarity (from worldgen, scripts/gem_table.py)

| Tier | Gems | Why |
|---|---|---|
| 1 Common | Garnet, Agate, Clear Quartz, Amber, Jasper, Carnelian, Chalcedony | the whole Overworld or a common biome, pebbles |
| 2 Uncommon | Topaz, Jade, Opal, Turquoise, Rose Quartz, Citrine, Smoky Quartz, Aquamarine, Celestine, Amethyst | one biome or cave type |
| 3 Rare | Sapphire, Peridot, Fluorite, Tourmaline, Bloodstone, Emerald | narrow biome or deep (y < 0), Bronze Pickaxe |
| 4 Very rare | Ruby, Diamond, Moonstone | deep deepslate / deep dark |
| Magic | Bleedstone, Duskglass, Grave Onyx, Eyestone (the Rift); the Wizards' stones Seer's Eye, Emberheart, Dawnstone, Nightglass (from Fulgurite), Starfall Shard (MagicGoods) | need the magic chisel; Starfall Shards come from Meteor Craters, Emberhearts from Ember Vents (both steel pickaxe) |

Strength by tier: tier 1 a small stat, tier 2 a bigger stat, tier 3 a stat plus a small effect or a clear unique effect,
tier 4 a strong unique effect.

## Proposal per gem (works on any tool, active while held in the main hand)

| Gem | Tier | Bonus in a tool |
|---|---|---|
| Garnet | 1 | Warm grip: keeps you a little warmer while held (temperature system) |
| Agate | 1 | +15 % durability |
| Clear Quartz | 1 | +0.5 block reach |
| Amber | 1 | +10 % skill XP for what the tool does (mining, woodcutting, combat ...) |
| Jasper | 1 | +0.5 attack damage |
| Carnelian | 1 | +5 % movement speed |
| Chalcedony | 1 | +10 % mining speed |
| Topaz | 2 | +25 % mining speed |
| Jade | 2 | +30 % durability |
| Opal | 2 | +1 block and entity reach |
| Turquoise | 2 | Lucky: small chance of an extra drop from blocks |
| Rose Quartz | 2 | Hits heal you 0.5 heart now and then (10 %) |
| Citrine | 2 | Warmer than Garnet, and the tool never freezes / slows in cold |
| Smoky Quartz | 2 | Fire: you burn half as long while held |
| Aquamarine | 2 | Full mining speed underwater |
| Celestine | 2 | +0.4 attack speed |
| Amethyst | 2 | +1 attack damage, +10 % mining speed |
| Sapphire | 3 | Unbreaking: 30 % chance a use costs no durability |
| Peridot | 3 | Harvest: double drops from crops and leaves (sickle, hoe, axe) 25 % |
| Fluorite | 3 | Ore sense: faint glow on ore within 8 blocks while held, now and then |
| Tourmaline | 3 | +0.6 attack speed, +1 attack damage |
| Bloodstone | 3 | Kills heal you 1 heart |
| Emerald | 3 | Fortune-like: +1 drop from ore 20 % |
| Ruby | 4 | Life steal: 15 % of the damage dealt heals you |
| Diamond | 4 | Mines as one tier higher, +50 % durability |
| Moonstone | 4 | Light: the tool glows (light 10) while held, a lantern in hand |
| Bleedstone | Magic | (with the magic chisel) bleeding wounds on hit |
| Duskglass | Magic | (with the magic chisel) |
| Grave Onyx | Magic | (with the magic chisel) |
| Eyestone | Magic | (with the magic chisel) |
| Seer's Eye | Magic (Wizard) | (with the magic chisel) e.g. shows ores / hidden things near the tool |
| Emberheart | Magic (Wizard; source: Emberheart Ore in Ember Vents, steel pickaxe, v0.324.0) | (with the magic chisel) e.g. sets mobs alight on hit, smelts mined ore |
| Dawnstone | Magic (Dawnheart Stone at sunrise, Bronze Chisel) | (with the magic chisel) e.g. strong light, harms undead and darkness beings. Source: chipped with a Bronze Chisel from the Dawnheart Stone in the Dawn Stones (mountain summits), only at sunrise 05:00-07:00, one per three dawns |
| Nightglass | Magic (Fulgurite: lightning on sand at night, 10 % per block) | (with the magic chisel) e.g. night vision in caves while held |
| Starfall Shard | Magic (Wizard) | (with the magic chisel) e.g. small chance of a falling-star strike on hit |

## Open for the user
- Keep / change each row; is the rarity order right?
- Which gems count as magic: the four Rift gems and the five Wizard stones; also Moonstone? The Wizard stones are not Flawless gems: they go in as they are.
- The magic chisel: what is it made of, which age? (later; until then the four cannot be set)
- Should a tool's bonus show as stats in the Gem Bench box (as now) and unique effects as an extra line (gold): yes, as you asked.
