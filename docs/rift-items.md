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

Råvarorna går in i recepten på de unika föremålen (se "Recept").

## Vanliga: misc
Går in i recepten, och är också sparade till framtida quests och byten. Förslag: varje skrin har 35 % chans att ge 1–2 misc-föremål, dragna
ur de som passar zonen. Taggen `mechanical:rift_curios` innehåller alla.

| Id | Namn | Zoner |
|---|---|---|
| `wretch_fang` | Wretch Fang | 1–3 |
| `ashen_hide` | Ashen Hide | 1–2 |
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
smälta än, och det finns inget block.

## Ultra rare: unika föremål
Förslag: högst ett per skrin, ungefär 1 % i zon 3, 2–3 % i zon 4 och garanterat ett ur skrinen i zon 5.
Alla tål eld och har Hållbarhet 3200 (vapnen), 150–250 (stavarna) eller netherite-nivå (rustningen).

| Id | Namn | Zoner | Funktion |
|---|---|---|---|
| `thirsting_blade` | Thirsting Blade | 3–5 | Svärd, 8 skada. Läker en fjärdedel av skadan |
| `gaolbreaker` | Gaolbreaker | 3–5 | Yxa, 11 skada. Drar den träffade mot dig |
| `eyepiercer` | Eyepiercer | 4–5 | Spjut. Den träffade lyser och blir försvagad i 8 s |
| `cinder_staff` | Cinder Staff | 3–4 | 16 block: 5 magisk skada och 6 s eld. Väntetid 3 s, 250 laddningar |
| `chain_staff` | Staff of Chains | 3–5 | 20 block: 2 skada, drar målet till dig och saktar ner. Väntetid 5 s, 250 laddningar |
| `sunless_staff` | Sunless Staff | 5 | 32 block: 12 magisk skada, lyser och förblindar. Väntetid 8 s, 150 laddningar |
| `sunless_hood` | Sunless Hood | 4–5 | Rustning 3, seghet 3 |
| `sunless_cuirass` | Sunless Cuirass | 5 | Rustning 8, seghet 3 |
| `sunless_greaves` | Sunless Greaves | 4–5 | Rustning 6, seghet 3 |
| `sunless_sabatons` | Sunless Sabatons | 4–5 | Rustning 3, seghet 3 |

**Hela Sunless-setet:** Darkness, Blindness och Wither får inget fäste. Tänk på det om bossen eller monstren
bygger på de effekterna. Blicken i fas 1 bör till exempel vara skada, inte bara blindhet.

## Recept
Alla görs på det vanliga Crafting Table. Receptet dyker upp i receptboken först när spelaren bär en Umbrite Ingot.
Rustningen byggs på motsvarande Steel-del (förtrollningar på den följer inte med), stavarna på en Walking Staff.

| Föremål | Umbrite | Övrigt |
|---|---|---|
| Thirsting Blade | 2 | 2 Wretch Fang, 2 Ichor Clot, Ichor Vial, Bleedstone, Husk Marrow |
| Gaolbreaker | 3 | 3 Shackle Iron, Rusted Gaol Key, Hollow Skull |
| Eyepiercer | 2 | 2 Weeping Eye, Eyestone, Shackle Iron |
| Cinder Staff | 1 | 2 Sunless Ash, Runed Shard, 2 Mourning Wax, Walking Staff |
| Staff of Chains | 1 | 2 Shackle Iron, Runed Shard, 2 Wraith Thread, Bottled Whisper, Duskglass, Walking Staff |
| Sunless Staff | 3 | 2 Sunless Coin, Eyestone, 2 Torn Litany, Walking Staff |
| Sunless Hood | 2 | Acolyte's Mask, 2 Wraith Thread, Grave Onyx, Steel Helmet |
| Sunless Cuirass | 4 | Tattered Banner, 2 Ashen Hide, Grave Onyx, Steel Chestplate |
| Sunless Greaves | 3 | Cracked Bell, 2 Wraith Thread, 2 Ashen Hide, Steel Leggings |
| Sunless Sabatons | 2 | 2 Gallows Feather, Ashen Hide, Steel Boots |

Hela rustningen tar 11 Umbrite Ingots, och allt tillsammans 23.

**Till Rift-sessionen:** de unika föremålen kan nu både hittas och tillverkas. Då kan chansen att hitta dem färdiga
i ett skrin gärna sänkas. Varje råvara, misc-föremål och gem måste finnas i looten, annars går vissa recept inte att göra.
Cracked Bell (bara zon 3) krävs till Sunless Greaves.

## Taggar
`mechanical:rift_materials`, `rift_rough_gems`, `rift_gems`, `rift_staffs`, `umbrite_repair`.

## Advancements
Egen flik **The Rift** (`TABS["rift"]` i `gen_advancements.py`). Nya rader om ön och bossen kan läggas i samma flik.

## Reserverade namn
Questföremålen i planen (Ember Shard, Seal Fragment, The Warden's Lost Sigil) är inte gjorda här.

## Kvar
- Registret (`gen_registry.py`) byggs när hela #19 är klar. Anteckningarna finns redan på svenska och engelska.
- Staves, vapen och rustning är inte provade i den riktiga klienten (bärpose, 3D-stavar, buren rustning).
