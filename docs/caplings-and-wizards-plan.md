# Caplings and Wizards (TODO BIG #3, new creature types)

Two new NPC kinds. Both get their own faction. Built in separate worktrees, phase by phase.
Code paths are under `src/main/java/com/mechanical/`.

## Capling (the "Teemo-like" scouts)

Small, cute forest folk that live and move in groups. Scouts. Own faction `Tribe.CAPLINGS` (future use).

- Look: tiny (about 0.6 block), mushroom-cap hat, big eyes, saturated colour, glow on cap edge ([[entity-style]]). Several cap colours.
- Lives in forests (biome modifier spawn, groups of 3-4 (one spawn brings its band), `FollowBandLeaderGoal`).
- Picks and eats mushrooms (`GatherGoal`/`OakFolkGoal` already pick `WildMushroomBlock`), plants a new mushroom.
- **Spore Cap** (new block, subclass of `WildMushroomBlock`): walking on it or hitting it bursts a poison cloud
  (`NightFauna.sporeBurst`, `AreaEffectCloud`) that hurts every mob except Caplings. Planted by Caplings only for now.
- Gift flowers (right-click with any flower): they get happy (hearts, jump, standing up).
- Trading: buys/sells berries, mushrooms, fruit. Needs `CaravanTrade` widened from `Tribesperson` to a small interface
  (or the simpler `MerchantOffer` path used by `village/TownWorker`).
- Flee `FleeThreatGoal` from monsters (typed to `Tribesperson`, needs the same widening).

## Wizard

Wanderer, many skins (think Gandalf: robes, hats, staffs, beards). Own faction `Tribe.WIZARDS` = **Wizard Order**.

- Travels alone. Shoots fireballs at monsters (`TownGuard` target goal + `Muspel` fireball code, `LargeFireball`/`SmallFireball`).
- Sells magic goods for gold-level prices: raw materials, magic gems, runes. Magic content is thin today, so phase 3 adds a
  small first set (arcane dust, 3-4 gems, a few runes) before the shop.
- Own quest line (none planned yet): add `OakQuests.Line.WIZARDS` as an empty line for now, magic quests when magic items exist.
- **Home teleport:** takes you to your tribe's land (`Neighbours` settlement centre / player tribe home, then `Waystones.teleport`), with cooldown.
- **Town wizard:** every medieval town gets one resident Wizard (like `TownFolk.MAYOR`, own seat, refilled by `onLevelTick`).
  Has a "Mage Guild" teleport button. For now it only answers "You are not worthy." (lang key, `TribeDialog.open`).
  Future: works with a high enough Wizard Order standing, destination is the future capital's Mage Guild.

## Phases

1. **Capling base**: entity, model, skins, spawn in forests, groups, spawn egg, lang, sounds, test, advancement, news. Gift flowers.
2. **Spore Cap**: block, poison cloud, Caplings plant it and eat mushrooms.
3. **Capling trading + faction**: widen trade/flee to a shared interface; reputation; berries/mushrooms/fruit offers.
4. **Wizard base**: entity, skins (5+), fireballs at monsters, wandering spawn, spawn egg, test.
5. **Magic goods**: first magic raw materials, gems, runes (items, recipes docs, registry).
6. **Wizard trading + home teleport + empty quest line.**
7. **Town Wizard** and the Mage Guild "not worthy" button.

Every phase also updates: `scripts/gen_*.py` chain, advancements ([[advancements-for-everything]]),
`docs/registry_notes*.json` + `gen_registry.py`, `news.txt`, `mod_version`.

## Decisions made

- Teemo is named **Capling** (own name, only the style comes from the description).
- Wizard keeps its name; faction is "Wizard Order".
- No Stone-Watcher-style quest rewards are decided yet ([[stone-watchers]]): rewards are reviewed with the user.
