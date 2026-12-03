# Children of the Oak quest line, rework (plan, 2026-12-03)

Status: BUILDING. Phase 3 (quest line, `oak_quests_v2`, Friend of the Oak, texts, advancements, docs) built on
feat/oak-line; phase 1 (items) and phase 2 (grove, `PLANT`, staff) on their own branches. Replaces the 12-step line in `OakQuests.QUESTS` (current table: *Ekens folk* in
`docs/ages/01-stone-age.md`). Built like the Wizard Order rework (`docs/wizard-quest-plan.md`).

## Why
The old steps were grinding (16 berries, 8 iron) and the rewards weak (coins, plain items). The line repeated the altar
(Giant Antler, Mistletoe Charm), and the Verdant Staff was far too strong (unlimited bone meal every 5 s).

## Decisions (user)
- **6 steps.** Each one sends the player to a different place or event in the world. Nothing handed in can be bought.
  One step is a crafted item (like Runed Core). Rewards must have a real use. No coins.
- Story: the Mother Oak is old and failing. The Elkwight (the twisted stag) is her enemy. The line ends with the player
  planting a new sacred grove.
- Giant Antler stays only as the altar offering, and Mistletoe Charm only as an altar gift.
- **Old progress is reset**: everyone starts at step 1 in a new save file (`oak_quests_v2`). Items already given are kept.
- Elkwight as step 4: keep (the big trial).
- Step 6 grows a **small sacred grove** (a smaller rune tree with Glowcap, Spirit Bloom and Glow Moss), not a full
  Ancient Oak, and with no Oak Folk of its own.

## Steps
| # | Quest | Task | Source | Reward |
|---|---|---|---|---|
| 1 | The Summer Wreath | Hand in 1 **Harvest Wreath** (new, crafted: Plant Fibre + raspberry + chanterelle + flowers) | Stone Age gathering | 4 **Keeper's Salve** (new): stops bleeding and arrow wounds at once |
| 2 | What the Bog Keeps | Hand in 1 **Sunken Idol** (new, only in `chests/bog_grave`) | Follow a Wisp to a Bog Grave (bog, autumn nights) | **Light-Bearer's Candle** (new): a candle that never burns out, lights the area when held |
| 3 | The Huldra's Comb | Hand in 1 **Huldra Comb** | The Huldra encounter (rare, dusk) | **Sprite Glass** (new, charm slot): +10 Sight, so beings and Oak Sprites show sooner |
| 4 | The Wounded Stag | Hand in 1 `elkwight_antler_crown` | Elkwight boss, ruins in the Scorched Barrens 2500+ blocks out | **Ancient Ritual Knife** (unchanged, knife tier 4) |
| 5 | Seed of the Mother | Hand in 1 **Mother's Acorn** (new, crafted: Ancient Amber + Animal Heart + Elkwight Bone + Spirit Bloom) | The altar, the ritual knife and the Elkwight together | (none: the Keeper blesses the acorn for step 6) |
| 6 | A New Grove | Plant the Mother's Acorn at least ~1000 blocks from any Ancient Oak; it grows into a small sacred grove over a few calendar days. New task `PLANT` | Travel + waiting | **Friend of the Oak** (status, kept through death): Oak Folk at every oak greet you. Also the **Verdant Staff** |

Order: the knife (step 4) is needed for the Animal Heart in step 5.

## Verdant Staff (nerf)
- **32 charges.** Recharges by lying one night on an Offering Altar.
- Works only on **saplings and crops**: no grass or flower spread.
- Given in step 6 instead of old quest 7. Existing staffs follow the new rules.
- Later: an upgrade at the Mage Guild (more charges or something else), with the guild's own quest line.

## Open (decide while building)
- Exact Harvest Wreath recipe and flower kinds; Mother's Acorn recipe shape.
- Sunken Idol chance in `bog_grave`; Keeper's Salve effect length; Light-Bearer's Candle light level.
- Grove growth time and look; what "Friend of the Oak" gives beyond the greeting and the staff.

## Build checklist
New items (models/textures, lang), recipes, bog_grave loot, Task `PLANT` + grove feature, staff charges + altar recharge,
`OakQuests.QUESTS` rewrite + new save type, Keeper story/dialogue texts, docs/ages + registry + progression.json,
advancements, version bump, tests.
