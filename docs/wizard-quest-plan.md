# Wizard Order quest line, rework (plan, 2026-12-02)

Status: ALL FIVE PHASES BUILT (phase 5, quest rewrite + Guild Master: v0.323.0, branch wizard-p5). The line in `WizardGoods.QUESTS`
is the table below; step 5 has task type FEE (paid to the Guild Master, never handed in to a Wizard). Old per-tribe progress is
moved once from `wizard_quests` to `wizard_quests_v2` (`OakQuests.fromOldWizardLine`: steps 1-3 kept, anything further -> step 4).
Membership: player attachment `mechanical:mage_guild` (`Wizards.guildMember(player)`), kept through death. Step 2's gem: Flawless
Sapphire; step 3's gold: 2 Gold Coins. The Guild Master (`people.GuildMaster`) exists with a spawn egg only: place him in the
capital's guild hall when the capital is built. Emberheart, Dawnstone and Nightglass are no longer sold; each has its own source since v0.324.0: Emberheart Ore in Ember Vents, the Dawnheart Stone in the Dawn Stones at sunrise, Fulgurite from night lightning on sand.

## Decisions (user)
- Wizards sell **only runes** (drop Arcane Dust, Starfall Shard, gems from `WizardGoods.SELL`); turn-in goods must be obtainable in the world.
- Runes have no use yet, so quest rewards must be something real.
- **Amulet of Atlas becomes a Charm** (charm slot), name contains "Atlas" (e.g. **Atlas Charm**). Effect: world map (M) and minimap explore/show a wider radius around the player (the minimap itself is everyone's from the start since v0.427.x; the charm no longer unlocks it).
- Atlas Charm = reward of **step 4**.
- **Step 5** = the Town Wizard sends you to the **Wizard Guild in the capital** (capital not built yet: placeholder, stored in memory/plan only).

## Steps (updated 2026-12-02, second round)
| # | Hand in | Source | Reward |
|---|---|---|---|
| 1 | Arcane Dust x12 | Enderman drop (purple, ordinary) | Rune of Light |
| 2 | Starfall Shard x8 | Meteor Crater, Steel Pickaxe | Rune of Ward + gem |
| 3 | A **cut** Seer's Eye | Drop from the **Ember Enderman** mini boss, then cut at the Lapidary Wheel (no grit needed) | 2 Rune of Frost + gold |
| 4 | One **Runed Core** (working name, new magic item, see below) | Crafted by the player | **Atlas Charm** |
| 5 | Go to the capital, talk to the **Guild Master** of the Mage Guild, pay **20 gold** | Capital unbuilt: placeholder | Member of the Mage Guild |

Step 5 is only the journey + the fee. Paying 20 gold completes it and makes you a guild member. The Guild then has its own, more end-game quest line (later work, separate plan).
Town Wizard: Mage Guild button tells you where the capital is / sends you there (placeholder until the capital exists).

## Ember Enderman (mini boss)
New rarer Enderman variant: more epic, **orange** eyes/particles instead of purple. Rare spawn. Drops (each a chance): **Seer's Eye** (uncut) and **Superior Arcane Dust** (orange version of Arcane Dust).
Superior Arcane Dust has no use yet: can serve as a Guild-quest item / rune ingredient later. Entity look follows [[entity-style]] (saturated hue, glow on head/hands/edges).

## Runed Core (new magic item, step 4)
Crafted in a plain **crafting table**. Recipe: **1 Runed Shard** (Rift) in the middle, **2 Arcane Dust** and **2 Superior Arcane Dust** around it (cross shape, dust on opposite sides, superior on the other pair). Name is a working title, change freely. Hand-in item for step 4; it should also get a later use (Guild quests / magic crafting) so it is not a dead item.
Needs all three drops: Rift (shard), Enderman (dust), Ember Enderman (superior dust), so the step spans the whole world.

## Seer's Eye
Drops uncut; must be cut at the Lapidary Wheel (recipe with no grit item). Quest 3 asks for the cut eye.

## Build checklist (when started)
Charm item + models/textures, minimap client HUD, map radius, Enderman drop, meteor structure + Starfall block, step texts in lang, `WizardGoods` rework, docs/ages + registry, advancements, version bump, tests.

## Final decisions (2026-12-02, user)
- Atlas Charm minimap: fixed box top-right (zoom to be tuned later), fog applies. Map (M) radius 6 -> **12 chunks**.
- Ember Enderman: Overworld, night, very rare, own sound + short warning effect, ~3x Enderman health.
- Meteor Crater: one per few thousand blocks, open biomes, never near villages. Shows on the world map once the player has been / is within ~100-200 blocks.
- Cut Seer's Eye is its own item (Lapidary Wheel, no grit); quest 3 asks for it.
- Wizards sell **only runes**; the player can **sell magic items** to the wizard (buy list stays).
- Guild Master: build entity + dialogue (20 gold fee, joins guild) now, **do not place him** anywhere (capital unbuilt). Cooler look than normal wizards: cape etc.
- Build order: 1) Enderman drops + Runed Core, 2) Meteor Crater, 3) Ember Enderman + eye cutting, 4) Atlas Charm + minimap, 5) quest rewrite + Guild Master.
