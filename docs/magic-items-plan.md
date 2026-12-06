# Magic items plan (draft, 2026-12-02)

Only magic / useful-magic items. Already exist (do not duplicate): Mistletoe Charm, Raven Talisman, Bone Charm (+2 hearts), Fern Flower Charm (+1 Luck), Waystone Amulet, Homeward Rune, gold/silver/electrum gem rings, Nacken's string, Warden Sigil.

## 1. Give the four Wizard runes their magic (they exist, effect "still to be learned")
Slot: Charm, or used up from hotbar. Cooldown shown on the item.
- **Rune of Flame**: used up, ignites target block/mob in a short cone; worn, fire resistance while standing next to a lit fire/forge.
- **Rune of Frost**: used up, freezes water/lava surface 5x5 for 20 s; worn, +cold resistance (works with the temperature system).
- **Rune of Light**: placed on a block, glows (light 12) for the whole night; worn, a faint light around the player in caves and keeps darkness-sanity drain down.
- **Rune of Ward**: used up, draws a ward circle (radius 6, 3 min) where Folklore/darkness monsters will not enter.

## 2. New wearable items (slot in brackets)
| Item | Slot | Effect | Source |
|---|---|---|---|
| Warmth Charm | Charm | Slow body-heat loss in winter/depth cold | Rune of Flame + Wool + Twine (Bronze) |
| Night-sight Amulet | Neck | Faint night vision, only below light 4 | Cat/owl feather + silver (Iron) |
| Featherfall Ring | Ring | -50 % fall damage, no frost-fall crack | Raven feather + gold ring blank |
| Hunter's Fetish | Charm | Shows nearby animals as faint particles (radius 24) | Elk/wolf bone + Rune of Light |
| Tide Pearl Pendant | Neck | Longer breath, faster swim | Pearl from coast fauna |
| Mourning Veil | Cloak | Halves Blood Moon effects | Spider silk + Raven feather |
| Stone Watcher's Token | Charm | Watcher trials give a hint where the next waystone is | Watcher trial reward |
| Miner's Luck Stone | Charm | Small chance of extra ore drop, Deep Rock warmth | Runed Shard + Rune of Light |

## 3. Used / placed magic items
- **Rune Chalk** (stack of 16): draw a small ward sigil on the ground; weak, 1 min (cheap Rune of Ward).
- **Echo Whistle** (Bone/Bronze): calls your tamed horse/wagon horses; 5 min cooldown.
- **Waystone Shard**: one use, returns to the nearest *stable* waystone (Homeward Rune is last-used; this is nearest).
- **Seed of the Oak Folk**: plant on grass, grows a small glade with an Oak Folk sapling.
- **Rift Lantern**: Rift only, deferred until Umbrite can be forged (2000 degrees).

## Rules
- Every item: recipe, advancement in the right age tab, texture (own library first), entry in `docs/ages/<age>.md`, regenerate `docs/registry.html` and notes, bump `mod_version`.
- Slots via tag `mechanical:equipment/<slot>` in `gen_equipment.py`; attributes use slot group ARMOR.
- Build in a worktree; one gametest per effect; full suite once at the end.

## Open for the user
Keep/cut/add in tables above; build order (suggest: section 1 first, since the items already exist).
