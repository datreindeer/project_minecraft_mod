# The Rift: items till loot-tabellerna (TODO #19)

Alla items finns i moden, men inget i spelet ger dem ännu. Rift Reliquary och dess loot byggs av Rift-sessionen.
Id har namespace `mechanical:`. Zoner: 1 Ashen Shore, 2 Chain Bridges, 3 Outer Ward, 4 The Black Keep,
5 Throne of the Eye.

Pixelkonsten finns i `scripts/riftitem_art.py`. Mycket av den rör sig (blod, glöd, själar och ögon som blinkar), och
varje stav och vapen har egna partiklar och ljud.

Kod: `rift/RiftItems.java` (gemmen registreras i `Gemstones.RIFT`). Data och texturer: `scripts/gen_rift_items.py`,
körs efter `gen_gemstones.py` och `gen_metals.py` och före `gen_unlocks.py`. Test: `rift_items`.

**Sällsynthet och antal nedan är förslag.** Procenten är chansen att ett skrin ger föremålet.

## Vanliga: råvaror
| Id | Namn | Zoner | Förslag per skrin | Tänkt till |
|---|---|---|---|---|
| `sunless_ash` | Sunless Ash | 1–5 | 60 %, 2–6 | magi |
| `husk_marrow` | Husk Marrow | 1–3 | 50 %, 1–4 | magi |
| `ichor_clot` | Ichor Clot | 1–3 | 45 %, 1–4 | magi |
| `shackle_iron` | Shackle Iron | 2–4 | 40 %, 1–3 | vapen |
| `wraith_thread` | Wraith Thread | 2–3 | 35 %, 1–3 | magi, rustning |
| `runed_shard` | Runed Shard | 3–5 | 30 %, 1–3 | magi, stavar |

Råvarorna har inga recept ännu.

## Vanliga: misc (ingen användning än)
Sparade till framtida recept, quests och byten. Förslag: varje skrin har 35 % chans att ge 1–2 misc-föremål, dragna
ur de som passar zonen. Taggen `mechanical:rift_curios` innehåller alla.

| Id | Namn | Zoner |
|---|---|---|
| `wretch_fang` | Wretch Fang | 1–3 |
| `ashen_hide` | Ashen Hide | 1–2, **bara från Ashen Wretch** (inte i skrin) |
| `gallows_feather` | Gallows Feather | 1–3 |
| `ichor_vial` | Ichor Vial | 1–5 |
| `hollow_skull` | Hollow Skull | 1–4 |
| `weeping_eye` | Weeping Eye | 2–5 |
| `bottled_whisper` | Bottled Whisper | 2–4 |
| `gaol_key` | Rusted Gaol Key | 2–4 |
| `cracked_bell` | Cracked Bell | 3 |
| `mourning_wax` | Mourning Wax | 3–4 |
| `tattered_banner` | Tattered Banner | 3–4 |
| `sunless_coin` | Sunless Coin | 3–5 |
| `acolyte_mask` | Acolyte's Mask | 3–5 |
| `torn_litany` | Torn Litany | 4–5 |

## Vanliga: gemstones (som råstenar)
Lägg bara råstenen i looten. Spelaren slipar den själv på Lapidary Wheel till slipad, Flawed eller Flawless.

| Id i loot | Slipas till | Zoner | Förslag per skrin | Slipmedel | I smycken (vanlig / Flawless) |
|---|---|---|---|---|---|
| `rough_bleedstone` | Bleedstone | 1–3 | 25 %, 1–2 | Sand (nivå 2) | attackskada +0,5 / +1,5 |
| `rough_duskglass` | Duskglass | 2–4 | 20 %, 1–2 | Garnet Grit (3) | rörelsehastighet +4 % / +15 % |
| `rough_grave_onyx` | Grave Onyx | 3–5 | 15 %, 1 | Corundum Grit (4) | rustningsseghet +1 / +3 |
| `rough_eyestone` | Eyestone | 4–5 | 8 %, 1 | Diamond Dust (5) | max-hälsa +2 / +6 |

## Sällsynt: Umbrite
| Id | Namn | Zoner | Förslag per skrin |
|---|---|---|---|
| `umbrite_nugget` | Umbrite Nugget | 2–3 | 10 %, 1–4 |
| `umbrite_ingot` | Umbrite Ingot | 3–5 | zon 3: 4 %, zon 4: 8 %, zon 5: 15 %, 1 |

9 nuggets blir 1 ingot och tvärtom. Umbrite lagar alla unika föremål nedan på ett vanligt Anvil. Det går inte att
smälta, och det finns inget block. Det går att smida, se "Smide".

## Ultra rare: unika föremål
Förslag: högst ett per skrin, ungefär 1 % i zon 3, 2–3 % i zon 4 och garanterat ett ur skrinen i zon 5.
Alla tål eld och har Hållbarhet 4500 (vapnen) eller 150–250 (stavarna). Rustningen har seghet 4, 15 % knockback-motstånd och håller längre än Umbrite-rustningen.

| Id | Namn | Zoner | Funktion |
|---|---|---|---|
| `thirsting_blade` | Thirsting Blade | 3–5 | Svärd, 11 skada. Läker en fjärdedel av skadan |
| `gaolbreaker` | Gaolbreaker | 3–5 | Yxa, 14 skada. Drar den träffade mot dig |
| `eyepiercer` | Eyepiercer | 4–5 | Spjut. Den träffade lyser och blir försvagad i 8 s |
| `cinder_staff` | Cinder Staff | 3–4 | 16 block: 5 magisk skada och 6 s eld. Väntetid 3 s, 250 laddningar |
| `chain_staff` | Staff of Chains | 3–5 | 20 block: 2 skada, drar målet till dig och saktar ner. Väntetid 5 s, 250 laddningar |
| `sunless_staff` | Sunless Staff | 5 | 32 block: 12 magisk skada, lyser och förblindar. Väntetid 8 s, 150 laddningar |
| `sunless_hood` | Sunless Hood | 4–5 | Rustning 3, seghet 4 |
| `sunless_cuirass` | Sunless Cuirass | 5 | Rustning 8, seghet 4 |
| `sunless_greaves` | Sunless Greaves | 4–5 | Rustning 6, seghet 4 |
| `sunless_sabatons` | Sunless Sabatons | 4–5 | Rustning 3, seghet 4 |

**Hela Sunless-setet:** Darkness, Blindness och Wither får inget fäste. Tänk på det om bossen eller monstren
bygger på de effekterna. Blicken i fas 1 bör till exempel vara skada, inte bara blindhet.

## Smide: Umbrite-verktyg och rustning
Kod: `rift/UmbriteGear.java`. Data: `scripts/gen_umbrite_gear.py` (efter `gen_iron_age.py` och `gen_rift_items.py`,
före `gen_tool_parts.py`).

1. Hetta en Umbrite Ingot till **2000°**. **Det går inte än:** High Furnace når 1800°, bloomery 1500° och Clay Kiln
   1300°, och Smithing Hearth tar inte emot den. Värmen är ett framtida Rift-projekt. Det behöver bara göra
   `hot_umbrite_ingot` (värmegränsen är `Smithing.UMBRITE_FORGE_TEMP`). Resten av kedjan finns redan.
2. Smid den på Bronze Anvil. Bara **Steel Smithing Hammer** biter.
3. Delarna: Plate, Tool Rod, och huvud eller blad till pickaxe, axe, shovel, hoe, knife, sword och spear. Samma antal
   tackor och slag som för järn och stål.
4. Verktyg sätts ihop i **Tool Station**. De är dynamiska, nivå 5. Standarddelar som för stål.
5. Rustning nitas i **Armor Station**: Umbrite Plate på en **Umbrite Harness**.

| Del | Umbrite Plate | Umbrite Harness |
|---|---|---|
| Helmet | 2 | 1 |
| Chestplate | 4 | 2 |
| Leggings | 3 | 1 |
| Boots | 2 | 1 |

**Umbrite Harness** görs på Crafting Table: 2 Shackle Iron, 2 Wraith Thread och 1 Ashen Hide. Hela rustningen tar
5 stommar, alltså 10 Shackle Iron, 10 Wraith Thread och 5 Ashen Hide.

**Ashen Wretch** (`ashen_wretch`) står på 7 poster i zon 1 och 2. 18 hälsa, 3 skada, snabb, hoppar på sitt byte.
Släpper Ashen Hide (50 %) och Wretch Fang (15 %). Den kommer tillbaka vid varje nytt besök på ön.

| Del | Hållbarhet | Fart | Skada |
|---|---|---|---|
| Umbrite Tool Rod (skaft) | ×2,0 | ×0,95 | +1,5 |
| Umbrite Plate (binding) | ×1,3 | ×0,96 | |

Delarna går bara på Umbrite-huvuden. Umbrite är svårt att få tag på och är därför bättre än netherite. Inget av det brinner i lava.

| | Umbrite (smitt) | Netherite | Stål | Unika |
|---|---|---|---|---|
| Hållbarhet | 3500 | 2031 | 2200 | 4500 |
| Brytfart | 10 | 9 | 7,5 | 11 |
| Svärdsskada, standarddelar | 8,5 | 8 | 6,5 | 11 |

Med Umbrite Tool Rod blir svärdet 10 i skada, och med skaft och plate håller verktygen ungefär dubbelt så länge.
Rustningen: 3/8/6/3, seghet 3, 10 % knockback-motstånd. De unika föremålen har **inga recept** och finns bara som loot.

## Taggar
`mechanical:rift_materials`, `rift_rough_gems`, `rift_gems`, `rift_staffs`, `umbrite_repair`.

## Advancements
Egen flik **The Rift** (`TABS["rift"]` i `gen_advancements.py`). Nya rader om ön och bossen kan läggas i samma flik.

## Reserverade namn
Questföremålen i planen (Ember Shard, Seal Fragment, The Warden's Lost Sigil) är inte gjorda här.

## Kvar
- Registret (`gen_registry.py`) byggs när hela #19 är klar. Anteckningarna finns redan på svenska och engelska.
- Staves, vapen och rustning är inte provade i den riktiga klienten (bärpose, 3D-stavar, buren rustning).
