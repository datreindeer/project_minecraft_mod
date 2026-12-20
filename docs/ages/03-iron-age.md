# Järnåldern

> Status: **byggs** (2026-11-21). Byggt: **Bog Iron** (v0.80.0), **rostning och flux**, **smide, järnverktyg och järnrustning**, **kolmila**, **stål** (åldersslutet; det som görs av stål står i [04-steel-age.md](04-steel-age.md)),
> **de nya malmerna** Galena, guld, Limestone och Rock Salt, **vagnen** (Wagon), **hästplogen** (Mouldboard Plough). Resten är förslag.

Tredje åldern. Bronsåldern lämnar över: **Bloomery** (Fire Brick, 1×1×3-schakt, 1350° med Bellows), **Bronze Anvil**,
**Bronze Smithing Hammer**, **Wrought Iron Ingot**, Bronze Pickaxe (bryter Iron, Coal och Lapis Ore) och Charcoal.
Se *Bloomery* i [02-bronze-age.md](02-bronze-age.md).

Fortfarande spärrat i början av järnåldern: järnverktyg och järnrustning, vanillas Iron Ingot, och Gold, Redstone,
Diamond och Emerald Ore (taggen `#minecraft:needs_iron_tool`).

Åldern slutar med **Steel**: cementeringen i Bloomery och en vikt Steel Ingot. Stålet öppnar **stålåldern**
([04-steel-age.md](04-steel-age.md)): stålverktyg, stålrustning, sågverket, stålets kök och High Furnace.

## Starkt rekommenderat

### 1. Bog Iron (myrmalm) (byggd, v0.80.0)

Den nordiska järnålderns huvudsakliga järnkälla, och järnålderns huvudväg till järn. Iron Ore (Bronze Pickaxe) är den
rikare uppgraderingen. Kod: `Ironworking` (block, item, gametest), `BloomeryBlockEntity` (receptet). Data:
`scripts/gen_bog_iron.py` (efter gen_bloomery.py), texturer: `scripts/gen_bog_iron_textures.py`.

| Vad | Hur |
|---|---|
| **Bog Iron Ore** | Block. Rostbruna klumpar i mörk lera. Hårdhet 0,8, ljud som Mud. **Grävs med vilken spade som helst** (Flint Shovel räcker); hacka eller händer ger inget (taggen `minecraft:mineable/shovel` + requiresCorrectToolForDrops). Silk Touch ger blocket. |
| **Raw Bog Iron** | 1 st per block (Fortune hjälper, vanillas ore_drops). Smälts **bara i Bloomery**: **6 Raw Bog Iron → Hot Iron Bloom** vid 1350° (Raw Iron: 4). Går inte i Clay Kiln, Crucible eller vanillaugnar. |

**Var den finns** (feature `mechanical:bog_iron`, en `minecraft:disk` med radie 1–2 och half_height 1):

- Centrum 2 block under botten (heightmap `OCEAN_FLOOR_WG`), så skivan täcker de **översta 3 lagren**, och bara där
  **vatten står ovanför**. Den ersätter Mud, Clay, Dirt, Grass Block, Coarse Dirt, Sand och Gravel. Syns alltså som
  rostfläckar i botten av gölar.
- **Willow Fen, Swamp, Mangrove Swamp** (taggen `mechanical:has_bog_iron`): 2 försök per chunk (testat: ~300–450 block på 81×81) (`bog_iron_fen`).
- **River** (taggen `mechanical:has_river_bog_iron`): 2 försök i var 6:e chunk (`bog_iron_river`).
- Läggs i steget `underground_ores`, efter Willow Fens lerfläckar (`willow_fen_mud`), så den kan ligga i leran.

**Advancement:** *Bog Iron* (Bronze Age-fliken, efter *Toward Iron*): "Dig rusty Bog Iron Ore with a shovel from the
floors of fen and swamp pools". *Iron Bloom* nämner nu "4 Raw Iron or 6 Raw Bog Iron".

### 2. Rostning före Bloomery (byggd)

Rostningen driver ut vatten och svavel ur malmen. Kod: `Ironworking`, `BloomeryBlockEntity`, `BronzeAnvilBlockEntity`.
Data: `scripts/gen_iron_age.py`. Test: `IronAgeTest`.

| Vad | Hur |
|---|---|
| **Roasted Iron Ore** | Raw Iron rostad på **Campfire eller Fire Pit** (campfire-recept, 30 s). |
| **Roasted Bog Iron** | Raw Bog Iron rostad likadant. |

- En lupp är **3 delar** järn och slagg. **Rostad malm** (4 Roasted Iron Ore eller 6 Roasted Bog Iron) ger en full lupp:
  **2 Wrought Iron + 1 Slag**. **Orostad malm** fungerar fortfarande men ger en fattig lupp: **1 Wrought Iron + 2 Slag**
  (beslut 2026-11-21: sämre, inte oanvändbar). Luppens tooltip visar vad den kommer att ge.
- **Flux:** högerklicka på Bloomery Hearth med flux (item-taggen `mechanical:flux`, krossad Limestone) för att lägga i
  en laddning, högst **4**. Varje lupp som smälts av malm tar en laddning och ger **en Wrought Iron mer och en Slag
  mindre** (rostad malm + flux = 3 Wrought Iron, ingen slagg).
- Luppar från före rostningen räknas som rostade (2 + 1).
- Advancement **Roasted** (Iron Age-fliken).

### Järnbälg och Smithing Hearth (byggd)

Två block som gör smidet mindre stressigt. Kod: `BellowsBlock` (iron), `KilnBlockEntity` / `BloomeryBlockEntity` /
`FurnaceTapBlockEntity` (pump och värmehållning), `SmithingHearthBlock`, `SmithingHearthBlockEntity`,
client/`SmithingHearthRenderer`. Data: `scripts/gen_iron_age.py`. Test: `IronAgeTest`.

| Block | Recept | Vad det gör |
|---|---|---|
| **Iron Bellows** | Bellows + 2 Iron Plate + Iron Tool Rod (formlöst) | Pumpar **dubbelt så hårt** (+80° mot +40°) i Clay Kiln, Bloomery och Smelting Furnace, och **håller värmen** över ugnens naturliga max i **60 s** efter varje pump (annars sjunker den 2°/s). Ungefär en pump i minuten räcker. |
| **Smithing Hearth** | 7 Fire Brick + 1 Iron Plate (B B / BPB / BBB) | En liten härd vid städet. Högerklicka med **Charcoal** (högst 16 i förråd, 1 min per Charcoal), tänd med Fire Drill eller Flint and Steel. Fyra platser i glöden: kalla luppar och tackor av järn eller stål blir **heta på 10 s**, heta **hålls heta** så länge den brinner. Tom hand tar ut den senast ilagda. |

- Med härden bredvid städet hinner man lägga tre heta tackor på städet till ett hackhuvud utan att springa till Bloomery.
- Advancements: **Iron Lungs** (Iron Bellows), **Smithing Hearth**.

### Smide av järn (byggd)

Iron Tool Rod är nivå 3 som skaft (×1,5 hållbarhet, +0,5 skada) och kan även vara bindning; se *Delar och nivåer* i 01-stone-age.md.

Järn smids, det gjuts inte (beslut 2026-11-20). Kod: `Smithing` (items, mönster, stålverktyg), `HotMetalItem` (het
metall), `BronzeAnvilBlockEntity` (smidet), `BloomeryBlockEntity` / `KilnBlockEntity` (värmning),
`ToolStationRecipes`, `ArmorStationRecipes`. Data: `scripts/gen_iron_age.py`. Test: `IronAgeTest`.

- **Värm:** en Wrought Iron Ingot i **Bloomery eller Clay Kiln** vid **1100°** (10 s) blir en **Hot Wrought Iron Ingot**.
  Den håller hettan **30 s** (stapeln visar hur mycket som är kvar; den hålls varm så länge den ligger kvar i en het
  ugn), bränner en bar hand som en het lupp (Bronze Tongs i andra handen) och blir sedan en kall tacka igen. Slagen som
  hunnits sitter kvar, så den kan värmas igen och smidas klart.
- **Välj mönster:** håll smyg + högerklick på städet med en smideshammare. Ett **hjul** öppnas runt hårkorset med en ikon
  för varje del metallen på städet kan bli (stål visar bara delarna som finns av stål). Peka på en och släpp (eller klicka);
  släpp i mitten för att behålla den nuvarande (grön ram). Servern kontrollerar valet (hammare i handen, nära städet, delen
  finns för metallen). Mönstret står kvar på städet och visas när en tacka läggs på. Kod: `client/AnvilWheel`,
  `Smithing.ChoosePattern`, `BronzeAnvilBlockEntity.choosePattern`.
- **Smid:** hamra den heta tackan på **Bronze Anvil** (vänster- eller högerklick med Bronze eller Iron Smithing Hammer):

| Mönster | Tackor | Slag | Av järn | Av stål |
|---|---|---|---|---|
| Plate | 1 | 4 | Iron Plate | Steel Plate |
| Tool Rod | 1 | 3 | Iron Tool Rod | Steel Tool Rod |
| Pickaxe / Axe Head | 3 | 6 | Iron Pickaxe / Axe Head | Steel Pickaxe / Axe Head |
| Shovel Head | 1 | 5 | Iron Shovel Head | Steel Shovel Head |
| Hoe Head | 2 | 5 | Iron Hoe Head | Steel Hoe Head |
| Knife Blade | 1 | 5 | Iron Knife Blade | Steel Knife Blade |
| Sword Blade | 2 | 7 | Iron Sword Blade | Steel Sword Blade |
| Spear Head | 1 | 6 | Iron Spear Head | Steel Spear Head |
| Hammer Head | 2 | 6 | Iron Hammer Head | Steel Hammer Head |
| Saw Blade | 1 | 6 | Iron Saw Blade | Steel Saw Blade |
| Bolt Heads | 1 | 4 | 4 Iron Bolt Head | 4 Steel Bolt Head |
| Sickle Blade | 1 | 5 | Iron Sickle Blade | Steel Sickle Blade |
| Chisel Blade | 1 | 4 | Iron Chisel Blade | Steel Chisel Blade |
| Tong Arms | 1 | 5 | Iron Tong Arms | – |
| Needles | 1 | 3 | 4 Iron Needle | – |
| Fish Hooks | 1 | 3 | 4 Iron Fish Hook | – |

- **Fler tackor:** stora delar kräver flera heta tackor av samma metall. Lägg den första på städet och högerklicka med
  fler heta tackor (högst 3); högen ritas tacka för tacka. Den första håller hettan och slagen. För få tackor: inga slag,
  meddelandet säger hur många som behövs. Blir det tackor över ligger de kvar på städet, heta och obearbetade; tom hand
  tar en i taget. (En järnhacka kostar därmed 3 tackor = 6 rostad Raw Iron, mot bronshackans 6 enheter ≈ 3 Raw Copper.)
- **Det syns på städet** (allt som görs där, även krossning, lupp, mynt och galler): varje slag trycker ihop biten som
  sedan fjädrar tillbaka, och ju längre arbetet kommit desto plattare och bredare ligger den. Bronze Smithing Hammer nöts 2 per slag på het metall, **Iron Smithing Hammer** (Iron Hammer Head +
  Leather + Tool Rod, 500 i hållbarhet) bara 1.

**Järnverktyg och rustning** (vanillas items, deras Iron Ingot-recept går inte att göra):

| Vad | Hur |
|---|---|
| Iron Pickaxe / Axe / Shovel / Hoe | Tool Station: huvud + Leather + Tool Rod |
| Iron Knife | Tool Station: Iron Knife Blade + Leather + Stick |
| Iron Sword | Tool Station: Iron Sword Blade + Cordage + Leather |
| Iron Spear | Tool Station: Iron Spear Head + Cordage + Tool Rod |
| Iron Helmet / Chestplate / Leggings / Boots | Armor Station: 3 / 6 / 5 / 2 Iron Plate + 2 / 4 / 3 / 2 Leather + hammare |
| Bucket | 3 Iron Plate (V) |
| Shears | 2 Iron Plate (diagonalt) |
| Iron Saw / Steel Saw | Tool Station: Iron / Steel Saw Blade + Leather + Stick |
| Iron Crossbow Prod / Steel Crossbow Prod | `[Iron Plate][Iron Tool Rod][Iron Plate]` / `[Steel Plate][Iron Tool Rod][Steel Plate]` |
| Crossbow / Steel Crossbow | Tool Station: prod + sträng (Sinew) + stock (Tool Rod) |
| Iron Bolt ×4 / Steel Bolt ×4 | Fletching Table: 4 Iron / Steel Bolt Head + Stick + Feather |
| Bronze Bolt ×4 | Fletching Table: 4 Bronze Bolt Head (gjutna, Clay Bolt Heads Mold) + Stick + Feather |

- Smitt järn håller längre än brons: järnverktygen har **600** i hållbarhet (vanilla 250, brons 460) och Iron Pickaxe
  bryter guld, redstone, diamant och smaragd. Full järnrustning, bröstplåten som bronsåldern saknade.
- Fler vanilla-järnsaker av smidda delar: **Iron Bars** (6 Iron Tool Rod → 16), **Iron Chain** (3 Iron Tool Rod i rad
  → 3), **Cauldron** (7 Iron Plate), **Iron Door** (6 Iron Plate → 3), **Iron Trapdoor** (4 Iron Plate). Rail, Hopper,
  Anvil och andra redstone- och järnvägssaker kräver fortfarande Iron Ingot (ångåldern).
- Advancements: **Forged**, **Iron Hammer**, **Ironsmith**, **Iron Clad** (Iron Age-fliken).

**Smidda sågar (byggda, v0.129.0).** Bladet smids på städet (mönstret Saw Blade, 1 tacka, 6 slag) och sätts ihop i Tool
Station som andra verktyg. De gör allt Bronze Saw gör (Log + Saw → 4 Planks, såga fallna stockar, Wooden Wheel, Potter's
Wheel), bara längre och fortare:

| Såg | Hållbarhet | Ett drag | En stock (8 drag) |
|---|---|---|---|
| Bronze Saw | 480 | 10 ticks | 4 s |
| Iron Saw | 900 | 8 ticks | 3,2 s |
| Steel Saw | 1600 | 6 ticks | 2,4 s |

Recepten som ville ha Bronze Saw tar nu vilken såg som helst (taggen `mechanical:saws`: Sawn Planks, Wooden Wheel,
Potter's Wheel). Advancement **Sharper Teeth** (efter *Forged*).

**Armborst och Iron Bolts (byggda, v0.129.0).** Vanillas **Crossbow** görs av smidda delar i crafting grid: två Iron
Plate till bågen, en Iron Tool Rod som avtryckare och stigbygel, två Sinew som sträng och två Tool Rod som stock (vanillas
recept med Iron Ingot och Tripwire Hook går inte att göra). Det skjuter **bara Iron Bolts** (inga pilar, inga fyrverkerier; monster
med armborst skjuter pilar som förut): korta pilar med
fyrkantig bodkinspets. En het tacka smids till **4 Iron Bolt Head** (mönstret Bolt Heads, 4 slag), och 4 spetsar + Stick +
Feather blir 4 Iron Bolts på Fletching Table. En bolt gör **4** i grundskada (Bronze Arrow 3, vanlig pil 2) och går igenom
**40 %** av rustningens skydd. Bara armborst kan skjuta dem (de är inte `#minecraft:arrows` utan `mechanical:bolts`; bågar
tar dem inte), de går i Quiver och plockas upp dit, och de går sällan sönder i ett byte (10 %). I luften ritas de som en
vanlig pil. Monster med armborst (plundrare) tappar det först när världen nått järnåldern (`LaterAgeGear`). Kod:
`Smithing` (items, mönster, rustningsgenomslaget), `mixin/CrossbowItemMixin` (armborstet laddar bolts),
`FletchingRecipes`. Advancements **Crossbowman** (mål, efter *Forged*) och **Bodkin** (efter *Crossbowman*).
*Ändrat i v0.226.0: armborstet byggs i Tool Station och fler bultar finns, se nästa stycke.*
Tooltip på alla bågar och armborstet: **Damage multiplier** (pilens skada × detta är vad ett fullt draget skott gör:
pilens fart, vanlig båge ×3.0, Crude Bow ×2.1, Horn Bow ×3.6, Yew Longbow ×3.9, armborst ×3.15) och **Draw time** (båge 1 s,
Yew Longbow 1,5 s, armborst 1,25 s, kortare med Quick Charge). Crude Bow ger nu 70 % av vilken pils skada som helst (förut
alltid en vanlig pils).

**Dynamiska armborst (byggda, v0.226.0;** `docs/superpowers/specs/2026-11-26-crossbows-design.md`**).** Armborstet byggs i
**Tool Station** av **prod + sträng + stock**; avtryckaren sitter i proddens recept. **Iron Crossbow Prod** = 2 Iron Plate
med en Iron Tool Rod emellan (crafting, ersätter det gamla armborstreceptet); **Steel Crossbow Prod** = 2 Steel Plate + Iron
Tool Rod. Proden låser upp receptet. Iron Crossbow Prod + Sinew + Tool Rod blir vanillas **Crossbow** med exakt dagens stats
(465, 1,25 s, ×3.15); gamla armborst i världen är oförändrade. **Steel Crossbow** (eget item, stålbåge och vev på stocken):
**930** i hållbarhet, laddning **35 ticks** (1,75 s), bulten flyger **×1,15** fortare (skada ×3.62). Strängen tas ur bågarnas
strängtabell (Twine, Cordage, String, Sinew: hållbarhet, laddning och bultfart som på bågar), stocken ur skafttabellen upp
till proddens nivå (Stick … Iron Tool Rod, Steel Tool Rod bara på stålproden; skaftets fart blir laddningstiden, så en
metallstock håller längre men laddar lite tyngre). Stock och sträng syns på armborstet i alla lägen (oladdat, spänns,
laddat). **Bultar:** Bronze Bolt **3** skada, **25 %** genom rustning (Bronze Bolt Head gjuts 4 åt gången i **Clay Bolt
Heads Mold**, 3 Clay Balls, 2 enheter brons, slipas på Whetstone; Poor Bronze ger svagare bultar, −0,5); Iron Bolt 4 / 40 %;
Steel Bolt **5** / **55 %** (mönstret Bolt Heads med en het Steel Ingot ger 4 spetsar). Alla armborst laddar brons- och
järnbultar, **bara Steel Crossbow** laddar stålbultar. Monster spawnar aldrig med Steel Crossbow (`LaterAgeGear`);
plundrare har vanillas armborst som förut. Kod: `Smithing` (items, `loads`, `chargeFactor`, `powerFactor`),
`mixin/CrossbowItemMixin` (bultar, laddningstid, bultfart), `mixin/FirstPersonHandsAndItemsMixin` och `client/HoldPoses`
(stålarmborstet hålls som vanillas), `ToolParts.Kind.CROSSBOW`. Data och texturer: `scripts/gen_crossbows.py`,
`scripts/gen_tool_parts.py`. Advancements **Cheap Shot** (Bronze Bolt, efter *Crossbowman*), **Windlass** och **Armour
Piercer** (Steel Age-fliken). Test: `ToolsTest`, `IronAgeTest`.

**Smidda versioner av bronsverktygen (byggda, v0.130.0).** Varje bronsverktyg har nu sin järn- (och ofta stål-)version.
Delarna smids på städet (mönstren ovan) och sätts ihop i Tool Station; de gör allt bronsverktyget gör, och lite till:

| Verktyg | Tool Station | Hållbarhet | Vad det gör |
|---|---|---|---|
| Iron Sickle | Iron Sickle Blade + Leather + Stick | 900 | Skär **3×3** mogna grödor eller gräs (smyg: ett), **90 %** chans på extra kärve |
| Steel Sickle | Steel Sickle Blade + Leather + Stick | 1600 | Skär **5×5** (smyg: ett), **100 %**: alltid en extra kärve |
| Iron Chisel | Iron Chisel Blade + Leather + Stick | 700 | Som Bronze Chisel (sten → slät → tegel → mönstrad; på Whetstone 2 slipdrag per drag) |
| Steel Chisel | Steel Chisel Blade + Leather + Stick | 1400 | Som ovan, men **3** slipdrag per drag på Whetstone |
| Iron Tongs | Iron Tong Arms + Iron Tool Rod + Leather | 700 | Som Bronze Tongs: het metall och smälta degler bränner inte |
| Iron Needle | direkt från städet (4 per tacka) | 600 | Syr som Bone/Bronze Needle (`mechanical:needles`) |
| Iron Hook Fishing Rod | Iron Fish Hook + Twine + Tool Rod | 256 | Napp 15 s tidigare (som Lure III) och Luck of the Sea II (brons: 10 s, I) |
| Iron Quarry Hammer | Iron Hammer Head + Iron Plate + Tool Rod | 900 | 3×3 sten; malmer en järnhacka bryter smulas (guld, redstone, diamant) |
| Steel Smithing Hammer | Steel Hammer Head + Iron Tool Rod + Tool Rod | 1200 | Smider stål, nöts 1 per slag, slår var 7:e tick (andra hamrar var 10:e) |

Verktygen känns igen via taggar och klasser i stället för bronsitemet: `mechanical:tongs` (håller het metall, båda tängerna),
`mechanical:sickles`, `mechanical:needles`, alla `ChiselItem` på Whetstone och quarry hammers på sin egen nivå
(`isCorrectToolForDrops`). Fiskespöet är ett eget mod-item som bronsspöet (vanillas Fishing Rod förblir avstängt).
Kod: `Smithing` (items, mönster), `BronzeTools.sweepRadius` (skärans svep), `Farming.sickleBonus`.
Advancements **Iron Harvest**, **Firm Grip**, **Fine Ironwork**, **Iron Breaker** (efter *Forged*). Stålverktygens **Reaper** och
**Steel Hammer** ligger i Steel Age-fliken (se [04-steel-age.md](04-steel-age.md)).

### 3. Kolmila (charcoal clamp) (byggd)

Bloomery slukar kol, och Clay Kiln ger bara 1 Charcoal per 2 Firewood. Kolmilan ger dubbelt så mycket. Kod:
`CharcoalClamp` (milan, sparas i världsdata), `CharcoalHeapBlock`, `FireDrillItem`. Data: `scripts/gen_iron_age.py`.

- **Bygg:** stapla vedtravar (Firewood Pile och/eller Rough Log Pile, högst 64 block som rör varandra) och
  **täck dem** på alla sidor och ovanpå med jord (taggen `mechanical:clamp_cover`: all dirt, gräs och lera, sand,
  grus, Clay, Packed Mud) eller fast block som inte brinner (sten). Underlaget ska vara fast. **En sida lämnas öppen:
  rökhålet.**
- **Tänd:** högerklicka rökhålet (den öppna sidan av en trave) med **Fire Drill**. Den tar som en Campfire utan tinder
  (en gång på tre) och nöts 1 per försök. Är milan inte täckt säger den hur många sidor som är öppna.
- **Pyr i 5 minuter**, med rök ur rökhålet. Öppnas en sida (jorden grävs bort) brinner den traven upp på några
  sekunder och är borta. Milan väntar om chunken laddas ur, och den finns kvar efter omstart.
- **Kolhögar:** varje trave blir en **Charcoal Heap** i travens form (förkolnade vedträn): **1 Charcoal per Firewood,
  2 per Rough Log** (en full trave = 8). Bryt den med spade (släpper allt) eller ta en i taget med tom hand.
- Advancement **Charcoal Burner** (Iron Age-fliken). Test: `IronAgeTest`.

### 4. Steel (åldersslutet) (byggd)

Cementering (kol och sot vandrar in i järnet). Kod: `Smithing`, `BloomeryBlockEntity` (receptet; Clay Kiln bränner bara krukan).
Data: `scripts/gen_iron_age.py`. Test: `IronAgeTest`.

| Steg | Hur |
|---|---|
| **Unfired Cementation Pot** | 5 Fire Clay (F F / FFF) |
| **Cementation Pot** | Bränd i Clay Kiln vid 1100° |
| **Packed Cementation Pot** | Cementation Pot + 3 Wrought Iron Ingot + 2 Charcoal + 1 Soot (formlöst) |
| **Cemented Pot** | Packed pot **bara i Bloomery** vid **1000°** i 6 min (snabbare hetare). Bloomery sjunker mot 800° utan bälg, så pumpa (Iron Bellows: en pump i minuten) |
| **Blister Steel** | Cemented Pot (formlöst) → **3 Blister Steel** (krukan går sönder) |
| **Steel Ingot** | Blister Steel värmd till 1100° (Hot Blister Steel), **6 slag** på städet med **Iron Smithing Hammer** |

- Heta Steel Ingots smids efter städets mönster till **Steel Plate** och stålets huvuden och blad (se *Smide*; ingen
  Tool Rod eller Hammer Head av stål).
- **Stål kräver Iron Smithing Hammer:** Bronze Smithing Hammer biter inte på stål (Blister Steel eller Steel Ingot).
- Advancements: **Cementation** och **Steel** (Iron Age-fliken). Steel är järnålderns sista steg och öppnar
  **stålåldern**: stålverktyg, stålrustning och allt annat som görs av Steel Ingot och Steel Plate står i
  [04-steel-age.md](04-steel-age.md).

## Nya malmer (byggda, 2026-11-21)

Alla fyra hör till järnåldern. Kod: `IronOres` (block, items, gametest `iron_ores`), kilnrecepten i
`KilnBlockEntity.RECIPES`, prägling i `Coins.minted`, krossning av kalksten via `BronzeOres.crushed`. Data:
`scripts/gen_iron_ores.py` (efter gen_gemstones.py, före gen_block_items.py), texturer:
`scripts/gen_iron_ores_textures.py` (Galena-, bly- och silvertexturerna är silvret ur texturbiblioteket, omfärgat).

**Advancements** (Iron Age-fliken, under *Iron Age*): *Galena* → *Lead* → *Cupellation* → *Sterling* (Silver Coin);
*Gold* → *Treasury* (Gold Coin); *Flux*; *Salt of the Earth* → *Salt Cured*.

### 5. Galena (blyglans): bly och silver

| Vad | Hur |
|---|---|
| **Galena Ore**, **Deepslate Galena Ore** | Ådror (storlek 8) i sten och deepslate i hela Overworld: 8 försök per chunk, y −48 till 80 (trapets, flest kring y 16). Lite ovanligare än järn. **Kräver Bronze Pickaxe** (`mechanical:needs_bronze_tool`, som Iron Ore). Hårdhet 3 / 4,5. |
| **Raw Galena** | 1 per block (Fortune hjälper), blocket med Silk Touch. |
| **Stora galenaådror** | y −32 till 16, i Limestone, med klumpar av **Raw Galena Block** (9 Raw Galena ↔ 1 block, kräver Bronze Pickaxe, ger sig själv). Järnådror ligger i Tuff (y −48 till −8), guldådror i Quartzite (y −62 till −36). Se `02-bronze-age.md` "Stora malmådror". |
| **Lead Ingot** | Raw Galena smälts i **High Furnace** (300 mB Lead) och gjuts i Iron Ingot Mold (inte i Clay Kiln). |
| **Leaded Cupel** | Lead Ingot + Bone Meal (formlöst): en kupell av benaska med blyet i. |
| **Silver** | Leaded Cupel smälts i **High Furnace vid 1000°** → 22 mB Silver (gjuts till nugget/tacka). **Kupellering**: blyet sugs upp av benaskan och går åt. |
| **Silver Ingot** | 9 Silver Nugget (3×3), och tillbaka till 9. |
| **Lead Nugget** | 9 ↔ 1 Lead Ingot; rest under en tacka ur tråg, 18 ur Iron Nugget Mold, 22 mB i High Furnace (v0.209.0). |
| **Silver Block** | 9 Silver Ingot ↔ 1 block, eller gjutet i Foundry Basin (1800 mB) (v0.209.0). |

Ett block Galena ger alltså ett bly *eller* en niondels silvertacka: blyet sparas till ång- och elåldern eller offras
för silver. Inte i Bloomery (den kod-delen lämnades orörd).

### 6. Guld

| Vad | Hur |
|---|---|
| **Gold Ore** | Oförändrad: kräver fortfarande järnhacka (`#minecraft:needs_iron_tool`). Ger vanillas Raw Gold. |
| **Vaskning** | Gold Nugget i Pan-tabellerna (`gameplay/panning/gravel` och `sand`): vikt 1 i grundpoolen (ungefär 1 på 85 vaskningar i grus, 1 på 75 i sand) och vikt 1 i extrapoolen vid River, Beach, Stony Shore m.fl. (ungefär 1 på 13 där). |
| **Gold Ingot** | **Raw Gold** (300 mB) eller Gold Nugget smälts i **High Furnace vid 1100°** och gjuts i Iron Ingot Mold (inte i Clay Kiln). |
| **Avstängt** | Vanillas guldsmältning i ugn och masugn (Raw Gold, Gold Ore, Deepslate och Nether Gold Ore) och receptet 9 Gold Nugget → Gold Ingot. Gold Ingot → 9 Nugget finns kvar. |

### 7. Limestone (kalksten) och Flux

| Vad | Hur |
|---|---|
| **Limestone** | Stenblock, krämvit. Stora klumpar (storlek 64) som granit: 2 per chunk på y 0–60, en i var 6:e chunk på y 64–128 (syns i sluttningar), och 2 extra per chunk på y 56–160 i Stony Shore, Windswept Hills/Gravelly Hills/Forest, Meadow och Savanna Plateau (`mechanical:has_limestone_cliffs`). **Vilken hacka som helst**, ger sig själv. Ligger i `base_stone_overworld` och `stone_ore_replaceables`, så grottor skär igenom den och malm (även Galena) kan ligga i den. |
| **Flux** | Limestone krossad på **Stone Anvil** → **2 Flux**. Item-taggen **`mechanical:flux`**. |

**I Bloomery:** högerklicka på Bloomery Hearth med Flux (högst 4 laddningar): nästa lupp ger en Wrought Iron mer och en
Slag mindre (se *Rostning*).

**Byggblock av Limestone** (som Tuff i vanilla, samma recept och former):

| Block | Hur |
|---|---|
| **Polished Limestone** | 2×2 Limestone → 4. Eller **Bronze Chisel** på Limestone. |
| **Limestone Bricks** | 2×2 Polished Limestone → 4. Eller Bronze Chisel på Polished Limestone. |
| **Chiseled Limestone Bricks** | 2 Polished Limestone Slab på varandra. Eller Bronze Chisel på Limestone Bricks. |
| **Chiseled Limestone** | 2 Limestone Slab på varandra. |
| **Slab / Stairs / Wall** | Av Limestone, Polished Limestone och Limestone Bricks (Limestone Brick Slab/Stairs/Wall), vanliga vanilla-mönster: 3 i rad → 6 slabs, trappmönster av 6 → 4 stairs, 2×3 → 6 walls. |

Stonecutter-recepten finns också, men Stonecutter är låst tills en senare ålder. Advancement: *Limestone Mason* (efter Flux).
Familjen kommer från `scripts/gen_stone_families.py` / `StoneFamilies.java` (en rad per sten, samma som stenålderns
bergarter) och ligger i creative-fliken **Building Blocks**.

### 8. Salt

| Vad | Hur |
|---|---|
| **Rock Salt** | Block, rosavitt. Linser (storlek 24) i berget under torra biomer: Desert, Badlands, Eroded och Wooded Badlands, Savanna, Savanna Plateau och Windswept Savanna (`mechanical:has_rock_salt`), 4 per chunk, y 0–72. **Kräver Bronze Pickaxe** (mjuk sten, men så hamnar saltet i järnåldern). Ger **2–3 Salt** (Fortune hjälper), blocket med Silk Touch. |
| **Salted Meat** | Rått kött (taggen `mechanical:smokable_meat`) + Salt, formlöst → 1. **Ruttnar aldrig** (ingen `perishes_*`-tagg). 3 mat, mättnad 0,6 (rökt kött 3 / 0,8 men 30 dagar). |
| **Salted Fish** | Rå fisk (`mechanical:smokable_fish`) + Salt → 1. Ruttnar aldrig. 2 mat, mättnad 0,6. |
| **Saltad hud** | Scraped Hide + Salt, formlöst → **Leather** direkt, utan Drying Rack eller Bronze Kettle. |

Valt så: saltet är en snabbväg som kostar en resurs (ett salt per kött eller hud), medan rökning och torkning är
gratis men tar tid och plats. Stora styckningsdelar ger bara 1 Salted Meat; skär dem till strimlor först. Saltsjöar
och saltskorpa vid stränder byggdes inte (bara bergsalt).

### 9. Kalk och murbruk (byggd, world-materials-plan fas 2)

Kalksten får en riktig användning: bränd i kilnen blir den bränd kalk, släckt med vatten blir den släckt kalk, och av
den blir murbruk och puts. Kod: `IronOres` (items, putsblocken, gametest `iron_ores`), kilnrecepten i
`KilnBlockEntity.RECIPES`. Data: `scripts/gen_lime.py` (direkt efter `gen_stone_families.py`); de tre nya bergarterna är
rader i `gen_stone_families.py` / `StoneFamilies.java`, och murbruksrecepten för tegel skrivs av `gen_stone_families.py`.

**Nya bergarter** (vilken hacka som helst, ger sig själva, familjerna i creative-fliken Building Blocks):

| Block | Var | Familj |
|---|---|---|
| **Dolomite** | Klumpar (storlek 48) i hela världen på y 0–60, och 2 extra per chunk på y 56–160 där Limestone har sina klippor (`mechanical:has_dolomite` = `#mechanical:has_limestone_cliffs`). Krossas på **Stone Anvil** till **2 Flux** som Limestone. | Tuff: Polished Dolomite, Dolomite Bricks, Chiseled Dolomite (Bricks) + slab/stairs/wall |
| **Travertine** | Honungsfärgad källkalk, y 40–90 under River, Swamp, Mangrove Swamp, Plains och Sunflower Plains (`mechanical:has_travertine`; Limestone Karst läggs till senare). | Sandstone: Cut, Smooth, Chiseled Travertine + slab/stairs/wall |
| **Shell Bank** | Snäckskalssten (coquina) med rosa skalränder, y 40–70 under stränder, Stony Shore, Ocean, Lukewarm och Warm Ocean (`mechanical:has_shell_bank`). | Sandstone: Cut, Smooth, Chiseled Shell Bank + slab/stairs/wall |

**Kalkkedjan:**

| Vad | Hur |
|---|---|
| **Quicklime** | **Limestone, Dolomite, Chalk Block, Travertine eller Shell Bank** (1 block) eller **4 Chalk** i **Clay Kiln vid 900°**, 20 s → 1 Quicklime. 900° är över Charcoals 800°, så det krävs **Bellows**. |
| **Slaked Lime** | Quicklime + Water Bucket (eller Clay/Bronze Water Bucket), formlöst → 1. Hinken kommer tillbaka. |
| **Lime Mortar** | Slaked Lime + Sand + Gravel, formlöst → **4**. |
| **Tegel med murbruk** | 4 av det teglet läggs av + 1 Lime Mortar, formlöst → **dubbelt så många**: 4 Polished Limestone + Mortar → **8** Limestone Bricks, likadant för varje stenfamiljs Bricks (Dolomite, Slate, Gneiss, Soapstone, Shale, Conglomerate ...) och vanillas Stone Bricks, Deepslate Bricks och Mud Bricks; 4 Brick + Mortar → 2 Bricks. Murbruket **krävs inte**, de vanliga recepten finns kvar. |
| **Lime Plaster** | Slaked Lime + 2 Sand + Straw, formlöst → **4** (block, gräddvitt). |
| **Färgad puts** | 8 Lime Plaster runt ett pigment (3×3) → 8: **White** (White Pigment), **Black**, **Red**, **Yellow Lime Plaster**. |
| **Kalkad hud** | Scraped Hide + Slaked Lime, formlöst → **Leather**, som saltad hud. |

Putsen bryts snabbast med hacka men vad som helst ger blocket. Bara block, inga slab/stairs/wall för putsen.

**Advancements** (Iron Age-fliken, under *Limestone Mason*): *Dolomite*, *Travertine*, *Shell Bank*, *Quicklime* →
*Lime Mortar* och *Lime Plaster*.

### 10. Alun (byggd, world-materials-plan fas 9B)

Alum Shale (svart skiffer, Galena Seams och kalla biomer) ger alun: ett betningsmedel som får färgen att fästa och ett
garvsalt. Kod: `Chemistry` (gametest `chemistry`), kilnreceptet i `KilnBlockEntity.RECIPES`. Data: `scripts/gen_chemistry.py`.

| Vad | Hur |
|---|---|
| **Roasted Alum Shale** | 1 **Alum Shale** (block) i **Clay Kiln vid 800°**, 20 s → 1. 800° är Charcoals egen värme, ingen Bellows. |
| **Alum** | Roasted Alum Shale + Water Bucket (eller Clay/Bronze Water Bucket), formlöst → **2**. Hinken kommer tillbaka (lakning). |
| **Färg med alun** | 2 pigment (Black, Red, Yellow eller White Pigment) + Alum, formlöst → **4 Dye**. Utan alun ger 1 pigment 1 dye, så alunet dubblar färgen. |
| **Alungarvning** | 2 Scraped Hide + Alum, formlöst → **2 Leather**. Salt och Slaked Lime garvar en hud var. |

**Advancements** (Iron Age): *Alum* → *Mordant* och *Tawed*.

### 11. Deep Rock och Underjorden (byggd, grottplanen fas 5–7)

Världen går nu ned till **y −256** (`docs/caves-upgrade-plan.md`). Under grottorna ligger ett band av svart, mycket hårt
berg, och under det **Underjorden**, som ersätter Nether-dimensionen. Kod: `worldgen/Deep.java` och dess mixiner; data:
`scripts/gen_deep.py` (efter `gen_terrain.py` och `gen_ore_veins.py`), textur `scripts/gen_deep_textures.py`, familjen är
en rad i `gen_stone_families.py` / `StoneFamilies.java`.

| y | Lager |
|---|---|
| 0 till −56 | Sten och deepslate med grottor, som förut |
| −56 till −64 | Deep Rock tar över från deepslate, blandat |
| −64 till ca −80 | Massiv **Deep Rock** med några få trånga gångar. Undre kanten är ojämn (ca −72 till −92), inte ett platt golv |
| −80 till ca −115 | Underjordens tak: netherrack, lava som droppar och rinner ur taket |
| ca −115 till −205 | Stora salar med tak och golv, väggar och pelare mellan dem, mycket få svävande öar. Nether-biomerna (Nether Wastes, Crimson och Warped Forest, Soul Sand Valley, Basalt Deltas) i Netherns egna storlekar |
| −220 | Lavahav, där golvet går under det |
| −256 | Bedrock |

**Deep Rock** kräver en **Iron Pickaxe** (taggen `needs_iron_tool`, hela familjen) och är långsamt att bryta. Det ger
**Cobbled Deep Rock** (Silk Touch: sig själv). Familjen är vanilla-deepslates:

| Vad | Hur |
|---|---|
| **Deep Rock** | Cobbled Deep Rock smälts → Deep Rock |
| **Polished Deep Rock** | 2×2 Cobbled Deep Rock → 4 |
| **Deep Rock Bricks** | 2×2 Polished Deep Rock → 4, eller 4 Polished Deep Rock + Lime Mortar → 8. Smält → **Cracked Deep Rock Bricks**; med Moss Block eller Vine → **Mossy Deep Rock Bricks** |
| **Deep Rock Tiles** | 2×2 Deep Rock Bricks → 4. Smält → **Cracked Deep Rock Tiles** |
| **Chiseled Deep Rock** | 2 Cobbled Deep Rock Slab ovanpå varandra → 1 |
| Slab, stairs, wall | För Cobbled, Polished, Bricks, Tiles och Mossy Bricks, som andra stenar; allt går också i Stonecutter |

```
[C][C]      C = Cobbled Deep Rock          [P][P]      P = Polished Deep Rock
[C][C]  ->  4 Polished Deep Rock           [P][P]  ->  4 Deep Rock Bricks
```

**Underjorden:** den dåliga luften slutar vid Deep Rock-bandets botten, så under −80 brinner facklor och eldar och
andningen är som vanligt igen. Salarna är inte beckmörka: de har ett svagt rött sken (biomens egen ljusfärg) och en
mildare dimma än Netherns. **Nether-portaler tänds inte längre** (spelaren får veta att Nether ligger under världen), och
**Nether Fortress** och **Bastion Remnant** genereras i Underjorden i stället (fästningen strax ovanför lavahavet,
bastionerna vid dess strand). Glowstone, svampar, rötter, Nether Wart i fästningarna och Ancient Debris finns som i Nether.

**Advancements** (Iron Age, under *Ironsmith*): *Into the Deep Rock* → *Black Mason* och *The Underworld* →
*Fortress Below* och *Bastion of the Deep*.

### 12. Djupets folk: dvärgar, Muspels och Surt (byggd, grottplanen fas 4b)

Kod: `deepfolk/DeepFolk.java`, `Dwarf`, `Muspel`, `Surt`, världen `worldgen/DwarfHall.java` och `worldgen/SurtLair.java`.
Data: `scripts/gen_deep_folk.py` (efter `gen_deep.py`); modeller, skinn och ikoner: `scripts/gen_deep_folk_textures.py`.
Test: `DeepFolkTest` (`deepfolk_*`).

**Dvärgar** bor i sällsynta **dvärgsalar** som är uthuggna i det massiva Deep Rock-bandet (y −63 till −75, ungefär en på
25 chunks där berget är helt fast). Salen är 9×7 block och 4 hög, murad i Deep Rock Bricks med golv av Polished Deep Rock
och Deep Rock Tiles, Chiseled Deep Rock-pelare i hörnen och ett valv av trappsteg. Den lyses upp av **Lanterns** (de brinner
i den dåliga luften där facklor slocknar), har dvärgarnas arbetsbänk (Crafting Table, Smithing Table, Anvil, Blast Furnace),
tunnor med förråd (en med loot `chests/dwarf_hall`), högar av Raw Iron och kol, och en upplyst gång 6–12 block ut i berget.
En eller två dvärgar bor där och håller sig inom 10 block.

Högerklicka på en dvärg för att handla (mynt, som i järnåldern):

| Han köper | För | | Han säljer | För |
|---|---|---|---|---|
| 8 Raw Copper | 5 Copper Coin | | 2 Lantern | 1 Silver Coin |
| 6 Cassiterite | 6 Copper Coin | | Bronze Lantern (fylld) | 8 Copper Coin |
| 6 Raw Galena | 7 Copper Coin | | Iron Pickaxe Head | 3 Silver Coin |
| 6 Raw Iron | 8 Copper Coin | | Iron Shovel Head | 2 Silver Coin |
| 3 Raw Gold | 1 Silver Coin | | Iron Tool Rod | 1 Silver Coin |
| Raw Copper Block | 7 Copper Coin | | 16 Deep Rock Bricks | 4 Copper Coin |
| Raw Tin Block | 11 Copper Coin | | 4 Chiseled Deep Rock | 3 Copper Coin |
| Raw Galena Block | 12 Copper Coin | | Gold Vein Map (var tredje dvärg) | 2 Silver Coin |
| Raw Iron Block | 14 Copper Coin | | | |
| Raw Gold Block | 4 Silver Coin | | | |

Inget från stålåldern: järnhuvudena sätts på spelarens egna skaft i Tool Station. Erbjudandena fylls på varje morgon.
Dvärgar är fredliga, men slår man en slåss han (och dvärgarna runt honom) tillbaka med hackan och vägrar handla med en i
5 minuter.

**Muspels** (eldjättarnas småfolk) lever i **Underjordens salar**, i alla fem nether-biomerna men bara under y −96, aldrig
i bandet. De är fientliga och eldfasta, klorna sätter eld på det de träffar, och på 4–18 blocks håll lyfter de en flammande
hand och kastar en eldkula (handen som lyfts är varningen). Vatten skadar dem. De ger 1–2 **Muspel Ember**:

| Muspel Ember | Hur |
|---|---|
| Bränsle i Clay Kiln | 3 min, 1000° utan bälg, 1400° med |
| Bränsle i Bloomery | 1,5 min, 1100° utan bälg |
| Tänder | Unlit Torch, Bronze Lantern och andra lampor (i andra handen), utan att ta slut |
| 8 Torch | Muspel Ember över 2 Stick |

```
[E]       E = Muspel Ember
[S]       S = Stick
[S]  ->  8 Torch
```

**Surt**, eldjätten, sitter på sin tron i en **bränd sal vid lavahavet**, en per region på 48×48 chunks (ungefär 770 block
i fyrkant). Salen är en rund plattform av sprucken blackstone på basaltpelare, med en ring av rasade murar och en port,
basaltpelare med eldskålar, en gång mellan magmablock upp till en tronpall och tronen av blackstone och gilded blackstone.
Bredvid tronen står hans skattkista (`chests/surt_hoard`: Muspel Ember, guld, silvermynt, ibland Ancient Debris).

Surt (600 liv, boss-bar) vaknar när man kommer inom 16 block och han ser en, eller när man slår honom. Alla attacker syns och
hörs i förväg:
- **Hugg:** svärdet dras bakåt (nästan en sekund), sedan träffas allt framför honom inom 5,5 block.
- **Eldvåg:** svärdet lyfts över huvudet och linjen vågen ska gå längs pyr redan; kliv av linjen. Vågen går 18 block och
  lämnar eld efter sig.
- Vid **halva livet** vrålar han (kan inte skadas under vrålet), svärdet börjar brinna och två Muspels kliver ur elden.
  Sedan sätter hans hugg eld, han anfaller oftare, och han lägger till **Eldringen**: svärdet stöts ned och en ring av rök
  visar sig 7 block ut. Spring ut ur ringen innan den brinner.

Eldvågen och eldringen är eldskada, så Fire Resistance hjälper mot dem (svärdets egg bryr sig inte). Går alla därifrån går
han tillbaka och sätter sig på tronen igen, men såren finns kvar. Han ger **Shard of Surt's Sword** (håll den i någon hand:
Fire Resistance så länge), 6–12 Muspel Ember och 1–3 Gold Coin.

**Advancements** (Iron Age): *Into the Deep Rock* → *Under the Mountain* (handla med en dvärg); *The Underworld* →
*Sons of Muspel* (döda en Muspel) → *Twilight of the Fire Giant* (besegra Surt; alla spelare inom 32 block får den).

## Vänta med

- **Zinc** (mässing), **Nickel**, **Redstone**, **Sulfur**: ång- och elåldern.
- **Coal → Coked Coal**: ångåldern (texturer `coked_coal`, `coal_dust` finns). Undantag: Coke Oven som sista fas av High Furnace
  i stålåldern (användarens beslut 2026-11-24).
- **Allt som görs av Steel Ingot och Steel Plate**: stålåldern, [04-steel-age.md](04-steel-age.md).

## Mynt: Silver Coin och Gold Coin

Pengarna finns redan (`Coins.java`): **Copper Coin**, **Silver Coin** och **Gold Coin**, 1 Silver = 10 Copper,
1 Gold = 10 Silver. I bronsåldern går bara Copper Coin att prägla (Copper Ingot, 4 slag på Bronze Anvil → 4 Copper Coin).

- **Silver Coin (byggd):** en kall **Silver Ingot**, 4 slag på Bronze Anvil → 4 Silver Coin.
- **Gold Coin (byggd):** en kall **Gold Ingot**, 4 slag → 4 Gold Coin.
- Samma regler som kopparmyntet (`Coins.MINT_HITS`, `Coins.COINS_PER_INGOT`); vilket mynt en tacka ger avgör
  `Coins.minted`. `BronzeAnvilBlockEntity.mint` släpper nu `Coins.minted(item)` i stället för fasta Copper Coin.
- Handelsnivå 5 (tom nu) kan använda Silver Coin.

## Beslut (2026-11-20)

1. **Bog Iron är huvudvägen** till järn i början av åldern. Iron Ore (Bronze Pickaxe) är uppgraderingen: rikare men
   djupare och svårare.
2. **Inget görs direkt av en järntacka.** Som med bronset ska allt gå genom egna steg. Wrought Iron Ingot förblir
   ett eget item, och vanillas Iron Ingot används inte i några recept.
   - **Järn smids, det gjuts inte.** Brons gjuts i lerformar, men järn går inte att smälta med den här tekniken.
     Därför värms tackan till smideshetta (1100°, Clay Kiln eller Bloomery) och hamras på **Bronze Anvil** med
     Bronze Smithing Hammer medan den är het, på samma sätt som luppen.
   - Hamrad till **delar**: Iron Plate, Iron Tool Rod, verktygshuvuden (texturer finns: `iron_plate`,
     `crude_iron_plate`, `iron_tool_rod`). Delarna sätts sedan ihop i Tool Station och Armor Station.
   - Vanillas järnsaker (hink, sax, städ, kittel, räls m.m.) får egna recept av dessa delar, och vanillas
     Iron Ingot-recept stängs av.

## Öppna beslut

Inga öppna beslut just nu: rostning (sämre, inte oanvändbar), malmerna (alla fyra) och smidet (kallnar, få slag) beslutades 2026-11-21.

## Items och block (planerade)

| Namn | Typ | Kommentar |
|---|---|---|
| Bog Iron Ore | Block | **Byggd.** Grävs med spade i Willow Fen, Swamp, vid åar |
| Raw Bog Iron | Item | **Byggd.** 6 per lupp i Bloomery |
| Roasted Iron Ore | Item | Rostad Raw Iron / Raw Bog Iron, går i Bloomery |
| Charcoal Pile (kolmila) | Struktur/block | Ved + jord → mycket Charcoal |
| Hot Wrought Iron Ingot | Item | Tackan vid smideshetta, hamras på Bronze Anvil |
| Iron Plate, Iron Tool Rod, järnhuvuden | Items | Smidda delar till verktyg, rustning och vanillas järnsaker |
| Iron Saw Blade, Steel Saw Blade, Iron Saw, Steel Saw | Items | **Byggd.** Smitt blad, Tool Station |
| Iron Bolt Head, Iron Bolt | Items | **Byggd.** 4 spetsar per tacka, armborstets ammunition |
| Bronze Bolt Head, Bronze Bolt, Clay Bolt Heads Mold | Items | **Byggd (v0.226.0).** Gjutna spetsar, 3 skada, 25 % genom rustning |
| Iron Crossbow Prod | Item | **Byggd (v0.226.0).** 2 Iron Plate + Iron Tool Rod |
| Crossbow (vanilla) | Item | **Byggd.** Tool Station: Iron Crossbow Prod + sträng + stock |
| Steel Ingot | Item | Wrought Iron + Charcoal, cementering |
| Galena Ore, Deepslate Galena Ore | Block | **Byggd.** Bronze Pickaxe, ger Raw Galena |
| Raw Galena, Lead Ingot | Items | **Byggd.** High Furnace |
| Leaded Cupel, Silver Nugget, Silver Ingot | Items | **Byggd.** Kupellering vid 1000°, 9 nuggets = 1 tacka |
| Limestone, Flux | Block/Item | **Byggd.** Stone Anvil: 1 → 2 Flux, taggen `mechanical:flux` |
| Polished Limestone, Limestone Bricks, Chiseled Limestone (Bricks), slabs/stairs/walls | Block | **Byggd.** Vanilla Tuff-recept, Bronze Chisel |
| Rock Salt, Salt | Block/Item | **Byggd.** Bronze Pickaxe, 2–3 Salt |
| Salted Meat, Salted Fish | Items | **Byggd.** Ruttnar aldrig |
| Deep Rock, Cobbled/Polished Deep Rock, Deep Rock Bricks/Tiles, Chiseled, Cracked, Mossy, slabs/stairs/walls | Block | **Byggd.** Iron Pickaxe, bandet −56 till −80 över Underjorden |

## Borttaget eller spärrat från vanilla

Vanillas guldsmältning i ugn och masugn och receptet 9 Gold Nugget → Gold Ingot (guld smälts i High Furnace vid 1100°, inte i Clay Kiln).
Vanillas guldverktyg (Golden Pickaxe, Axe, Shovel, Hoe, Sword, Spear) är spärrade för alltid, som alla andra vanilla-verktyg
(F8, se `docs/vanilla-recipe-review.md`).
Spärrat sedan tidigare: järnverktyg, järnrustning, vanillas järnugnsrecept (Raw Iron smälts bara i
Bloomery), Gold/Redstone/Diamond/Emerald Ore (kräver järnhacka).
Nether-dimensionen: portalerna tänds inte, Underjorden under världen har tagit dess plats.

## NPC-byar i järnåldern (byggd)

Järnålderns material är för tunna för en egen byggstil, så NPC-byar i järnåldern är bronsålderns med små uppgraderingar
(`people/AgeRebuild.java`, `TribeVillageStructure` med ålder 2): långhuset en kurs till (två skift sten i foten),
palissaden en stock högre, och en smedja med Bronze Anvil och Furnace Bricks bredvid Clay Kiln och Quern. Lägren vid
spelarläger är desamma som i bronsåldern. Advancement **Iron Age Neighbours** (i bronsålderns flik, där Wrought Iron ligger).

## Omfogning med kalkbruk (byggt, fas 10 av världsmaterialplanen)

Tegel som spruckit av frost (Cracked Bricks av alla bergarter, se bronsålderns "Åldrande tegel") lagas med **Lime Mortar**:
högerklicka det spruckna blocket, så blir det helt igen och ett murbruk går åt (inget i creative). Gäller också vanillas
Cracked Stone Bricks, Cracked Deepslate Bricks/Tiles och de andra spruckna vanilla-blocken. Advancement *Repointed* (efter
*Lime Mortar*).

## Linen Seed Bag (byggd, v0.131.0)

Bronsålderns Seed Bag i större format (docs/farming.md "Fältredskap"): sår **5×5** tom farmland per högerklick, ett frö
per block, samma 3×3-meny för utsäde.

```
[Linen Thread][Iron Plate  ][Linen Thread]
[Linen Thread][            ][Linen Thread]
[Linen Thread][  Leather   ][Linen Thread]
```
Görs från grunden och inte av en Seed Bag (fröna i den hade annars försvunnit i receptet). Advancement **Wide Sower**
(Iron Age-fliken, efter *Forged*). Den dragna plogen är ett eget bygge.

## Vagnen (Wagon) (byggd)

Järnålderns transport: kärrans storebror, logistik på väg. Fyra hjul med järnringar, en lång plankbädd och en dragstång
för **ett par tama hästar**. Bronsålderns Wheeled Cart finns kvar oförändrad. Kod: `WagonEntity` (bygger på
`TravoisEntity`), `Carting` (registrering), klient: `client/WagonModel`, `client/WagonRenderer`. Data:
`scripts/gen_wagon.py` (efter gen_iron_age.py, före gen_block_items.py), texturer: `scripts/gen_wagon_textures.py`. Test: `WagonTest`.
Plan: [wagon-plan.md](../wagon-plan.md).

### Items och recept

| Sak | Recept | Låses upp av |
|---|---|---|
| **Iron-Rimmed Wheel** | formlöst: Wooden Wheel + 2 Iron Plate (ringen krymps på het runt fälgen) | Iron Plate |
| **Wagon** | `[Iron-Rimmed Wheel][Iron Tool Rod][Iron-Rimmed Wheel]` / `[Planks][Iron Plate][Planks]` / `[Iron-Rimmed Wheel][Planks][Iron-Rimmed Wheel]` | Iron-Rimmed Wheel |

### Spannet

- **Spelare kan inte dra vagnen.** Den dras av tama, vuxna hästar (inte föl).
- **Spänn för:** rid en tam häst eller led den i koppel (inom 10 block) till vagnen, titta på vagnen och tryck på greppnyckeln (**H**, kan ändras):
  den låses i spannets **första plats**. Gör likadant med en andra häst: den hamnar bredvid. Rider och leder du båda på en
  gång går båda in med ett tryck. Den häst du rider tar alltid första platsen, så att du styr spannet. Kopplet tas av:
  hästarna sitter **fast** i dragstången och inget kan slitas loss. **Från sadeln:** rid fram (högst 4 block, eller titta
  på vagnen), rutan visar **H Attach horse**, och greppnyckeln spänner för hästen du rider.
- **Svänger lugnt:** en förspänd häst vänder högst 40° i sekunden stillastående och 70° i gång, och går riden högst
  ungefär 7 block i sekunden, så att vagnen inte slungas runt när ryttaren vänder.
- **Spänna från:** **smyg + högerklicka en spänd häst**. Tar du från den första hästen flyttar den andra upp till första
  platsen. Greppnyckeln på ett fullt spann spänner inte från. Den andra hästen går i på den sida den stod på när
  den spändes för, och byter inte sida om ryttaren byter häst.
- **Spannet är en enhet:** andra hästen står exakt bredvid den första (paret 1,45 block isär, mitten 2,8 block framför
  vagnen) och svänger med den, i samma steg. Dragstången sitter fast i framaxeln och går rakt bakåt längs hästarna;
  flaket följer framaxeln som ett släp och dras runt av hästarna om de svänger mer än 55° mot det. Backar hästarna skjuts
  vagnen bakåt. Hästarna, oket och dragstången sitter ihop i alla farter, även i galopp och svängar (på ryttarens klient
  flyttas den andra hästen och vagnen med den ridna hästen varje tick, efter att allt annat rört sig). Kommer vagnen för
  långt efter dras den upp bakom spannet. Ett spann utan ryttare **står stilla** i skaklarna: ingen strövande, inget
  betande eller tittande runt, båda hästarna lugna. Sätter du dig på den andra hästen byter de plats, så att den du rider
  leder; men den andra hästen går inte att sitta upp på medan någon kör den första.
- **Ork:** varje häst i spannet har sin ork (se *Den tama hästen* i bronsåldern). Vagnen och lasten tynger, delat på
  paret, och spannet går i den tröttare hästens takt. Är en av dem helt slut står spannet still tills den har vilat.
- **En häst:** med tom vagn kryper den fram (vagnen sluter 30 % av avståndet, hästen går 75 % långsammare). Lastad (kroppar
  eller något i kistorna) rör den sig inte alls.
- **Ett par:** drar vagnen; lasten tar lite fart och tömmer orken fortare (HorseWork, upp till 10 % långsammare).
- Framaxeln svänger mot dragstången och hjulen rullar med farten. Fastnar vagnen håller den hästarna kvar, men spannet
  lossnar inte. Vagnen fastnar i tät skog: det är meningen.
- **Spannet sparas** när världen laddas om (hästarna med UUID). Vagnar sparade före den här ändringen laddas utan spann,
  som förut: spänn för igen.

### Flaket: sex celler

Bädden är ett rutnät om **6 celler**, 2 breda x 3 djupa (cell = rad*2 + sida, 0 = främre vänster). Varje cell är tom eller har en modul:

| Cell | Vad den gör |
|---|---|
| tom | **2 rum** kroppar (stort djur 3 rum = 1,5 cell, medel 2, litet 1). Helt tomt flak = **12 rum**: 4 stora, 6 mellanstora eller 12 lätta (kärran 6). Jättar går aldrig. |
| **Chest** | **27 platser** per kista. Två kistor i samma rad ritas och öppnas som en **dubbelkista** (som i vanilla, 54 platser, vänstra kistan först); en ensam kista öppnar sina 27. **Högerklick med vad som helst i handen** öppnar just den kista du tittar på (att sätta i en modul eller lasta en kropp du släpar går före; smyg öppnar inte). Sex kistor = 162 platser. |
| **Hay Bale** | **9 tuggor**. En skadad häst i spannet äter en tugga var 5:e sekund och läker 2 hälsa. Uppäten försvinner balen. |
| **säte** | valfri trä-slab (taggen `#minecraft:wooden_slabs`). Högerklicka sätet med tom hand för att sitta (när du inte rider). Du kliver av vid sidan av flaket, bredvid sätet. Kommer tillbaka som en Oak Slab. |

- **Tama djur:** som på kärran. Led kor, får, grisar eller höns i koppel och högerklicka vagnen med tom hand. De står
  på de tomma cellerna (höna/unge 1 rum, gris/får 2, ko 3; ett helt tomt flak tar till exempel fyra kor), och kopplet
  knyts i vagnen. Smyg + högerklicka ett djur för att leda av det.
- **Sätt i en modul:** högerklicka vagnen med blocket. En Chest tar första lediga cellen framifrån (främre vänster, främre höger, sedan raden bakom), Hay Bale och trä-slab tar sista lediga cellen bakifrån. Finns ingen ledig cell ("No free cell left on the bed"), eller får lasten inte plats i de tomma cellerna som blir kvar ("Unload a carcass first"), sätts den inte i. Med fyra kistor är sista raden fri: där får ett medelstort djur, en eller två Hay Bales eller ett eller två säten plats.
- **Ta ur en modul:** slå på den. Kistan och allt innehåll faller ut; en påbörjad Hay Bale ger tillbaka sin återstående
  Wheat (en orörd ger en Hay Bale).
- **Plocka upp vagnen:** slå på vagnen där det inte sitter någon modul. Allt faller ut: kroppar, moduler och kistornas innehåll.
- **Last:** som på kärran: högerklicka vagnen med kroppen du bär eller släpar. **Ta av** den sista kroppen: smyg +
  högerklicka en tom plats.
- Säte för spelare än så länge; stamfolk åker inte med.

### Släpvagn (Wheeled Cart bakom vagnen, v0.134.0)

- **Koppla på:** ställ en Wheeled Cart bakom vagnen, högst **4 block** från mitten av vagnens bakgavel, titta på
  kärran och tryck på greppnyckeln (**H**, kan ändras): den kopplas efter vagnen ("The cart is hitched behind the wagon"). Det går före att dra kärran själv.
  Tryck på greppnyckeln igen för att koppla loss ("The cart is unhitched from the wagon").
- **En släpvagn per vagn** ("That wagon already tows a cart"). En kärra som dras av en häst eller spelare kopplas först
  loss av klicket; en kopplad kärra kan inte samtidigt dras av en häst eller spelare (ett fordon per dragare).
- **Följer** vagnens bakgavel **2,3 block** bakom med skaklarna vilande på bakgaveln (skaklarnas spetsar når lite in över
  gaveln), svänger med vagnen. Fastnar den och vagnen drar vidare lossnar den mer än 6,5 block från vagnens mitt
  ("The cart came loose from the shafts"); drar ryttaren på ledhästen bort från en fastkörd släpvagn i 3 sekunder
  lossnar den också.
- **Lasten tynger spannet:** kärrans fyllnadsgrad räknas som halv vagn (6 platser mot vagnens 12) och läggs på vagnens:
  en ensam häst rör inte vagnen alls om släpvagnen har last, och paret saktas av den sammanlagda lasten (upp till 15 %).
  Kroppar, tama djur och kistans varor ligger kvar på kärran.
- Kopplingen sparas inte när världen laddas om (som spannet): koppla på igen.

### Stockar på vagnen (Felled Log)

- Bär en fälld stock (Felled Log, se 01-stone-age.md *Fällda träd*) fram till vagnen och **högerklicka vagnen**
  medan du lyfter den (det klicket går före allt annat på vagnen, som att spänna för): stocken läggs på flaket med rotänden
  mot framgaveln. Vagnen tar **upp till 3 stockar på högst 4 block**: två bredvid varandra i botten och den tredje ovanpå
  mellan dem. På flaket ritas stockarna i 70 % storlek så att de får plats, och **bakgaveln tas bort** i modellen. Ni som
  bar stocken släpper den.
- Flaket måste vara utan moduler, kroppar och djur: annars *"Logs need an empty bed"*. För lång: *"Too long for this bed:
  cut it to 4 blocks or less"*; en fjärde stock: *"No room for another log"*. En grenig stock rätas ut när den lastas.
- Med stockar på flaket går inga moduler eller kroppar att lägga i. Tre stockar är **full last** (en ensam häst rör den
  inte, paret går 15 % långsammare); en eller två räknas som en tredjedel eller två tredjedelar.
- **Fler stockar:** högerklicka vagnen, eller en stock som redan ligger på flaket, medan du lyfter nästa stock: den läggs
  bredvid (upp till 3). Ett klick på en lastad stock räknas som ett klick på vagnen.
- **Lasta av:** smyg + högerklicka vagnen med tom hand: den sista stocken rullar av bakåt och blir liggande bakom vagnen.
  Eller smyg + högerklicka en stock på flaket med tom hand: just den rullar av. (Ett vanligt klick lastar aldrig av.)
- En **Cart** (bronsåldern) tar på samma sätt **en stock på högst 2 block** (inte med en kista monterad).
- Stocken sparas med vagnen (den åker som passagerare).

### Advancements (Iron Age-fliken, efter *Forged*)

- **Iron Shod**: gör en Iron-Rimmed Wheel.
- **Wagoner** (mål): bygg en Wagon.
- **A Pair in the Yoke**: spänn för två hästar.
- **Heavy Haul** (mål): 12 rum kroppar på en vagn med alla sex celler tomma.
- **Freight**: en Chest i alla sex cellerna (162 platser).
- **Road Train**: koppla en Wheeled Cart efter vagnen.
- **Timber Wagon** (mål): lasta en fälld stock på vagnen (efter *A Pair in the Yoke*).

## Plogen (Mouldboard Plough) (byggd, v0.132.0)

Järnålderns hästplog: en lång bom av hugget trä som vilar på ett litet framhjul, ett svängel framtill för hästens
draglinor, och under bommen en kniv (coulter), en järnbill (share), en landsida och ett vridet järnplogblad (mouldboard)
som vänder tiltan. Två handtag med en pinne emellan. Plogen dras av **en tam häst** och plöjer en **5 block bred** remsa
till åker med högre bördighet. Kod: `PloughEntity` (bygger på `TravoisEntity`, som kärran och vagnen), `Carting`
(registrering), klient: `client/PloughModel`, `client/PloughRenderer`. Data: `scripts/gen_plough.py` (efter
gen_wagon.py), texturer: `scripts/gen_plough_textures.py`. Test: `PloughTest`.

### Recept

| Sak | Recept | Låses upp av |
|---|---|---|
| **Mouldboard Plough** | `[Stick][ ][Stick]` / `[Log][Log][Log]` / `[Iron Tool Rod][Iron Plate][Iron Plate]` (valfria stockar, `#minecraft:logs`) | Iron Plate |

### Så plöjer man

- **Ställ ut plogen:** högerklicka marken med den. Billen är uppe när den ställs ut.
- **Spänn för:** rid en tam, vuxen häst eller led en i koppel (inom 10 block) titta på plogen och tryck på greppnyckeln (**H**, kan ändras).
  Spelare kan inte dra den. Plogen följer 3 block bakom hästen, som kärran.
- **Sänk/höj billen:** tryck på greppnyckeln när en häst är förspänd (går från hästryggen). Billen nere: plogen
  tippar framåt och billen går ner i jorden. Billen uppe: den lyfts fri och plogen kan köras utan att plöja.
- **Spänn från:** smyg + högerklicka plogen med tom hand (till fots). Billen åker upp.
- **Plöjningen:** varje tick plogen rör sig med billen nere blir en **5 block bred** remsa tvärs över billen (2 block åt var
  sida) åker: Grass Block, Dirt, Dirt Path, Podzol och Loess. Åkern får **bördighet 3** (för hand: 2, se "Bördighet" i
  [farming.md](../farming.md)). Bara block med luft ovanför plöjs: grödor, snö, block ovanpå och allt som inte går att
  plöja lämnas i fred. Befintlig åker ändras inte (en sådd eller utarmad åker får ingen bördighet av att plöjas om).
- Fastnar plogen lossnar hästen ("The plough is stuck. The horse came loose"), som på kärran. Selen sparas inte när
  världen laddas om: spänn för igen. Slå på plogen för att plocka upp den.

### Advancements (Iron Age-fliken, efter *Forged*)

- **Iron in the Soil**: bygg en Mouldboard Plough.
- **Furrow by Horse** (mål): plöj med plogen efter en häst.

## Vävstol och Cloth Bed (byggd, v0.135.0)

Järnålderns textil: en **Warp-weighted Loom** (vävstol med vikter) väver tråd till tyg, och tyget blir en säng som håller.
Kod: `Weaving.java` (block, items, gametest `weaving`), vilan i `StrawBedRest.java`, silket i `people/Caravans.java`.
Data: `scripts/gen_weaving.py` (efter gen_plough.py), texturer: `scripts/gen_weaving_textures.py`.

| Vad | Hur |
|---|---|
| **Warp-weighted Loom** | Block. `[Log][Iron Tool Rod][Log]` / `[Log][ ][Log]` / `[Clay Ball][Clay Ball][Clay Ball]` (valfria logs). Två stolpar och en tygbom, varpen hänger ner och hålls sträckt av lerviktor. Yxa. Receptet låses upp av en Iron Tool Rod. |
| **Wool Cloth** | Högerklicka vävstolen med **3 Wool Thread**. |
| **Linen Cloth** | Högerklicka vävstolen med **3 Linen Thread**. |
| **Silk Cloth** | Högerklicka vävstolen med **3 Silk Thread**. |
| **Silk Thread** | Säljs **bara av Trader Caravans**: 4 st för 3 Silver Coin (järnålderns varor, tier 2, så karavaner för bronsålders- och järnåldersspelare kan ha det). Räknas som tråd (`mechanical:threads`). |
| **Cloth Bed** | `[Cloth][Cloth][Cloth]` / `[Straw][Straw][Straw]` / `[Planks][Planks][Planks]`. Cloth = valfritt tyg (taggen `mechanical:cloth`: Wool, Linen eller Silk Cloth). Låses upp av valfritt tyg. Staplas 1. |

- **Vävningen:** vävstolen tar 3 tråd ur handen och ger 1 tyg (till inventoryt, annars ploppar det upp ur blocket). Med
  färre än 3 tråd händer inget ("Weaving takes 3 thread"). Tom hand visar hur man gör.
- **Cloth Bed** vilar som en **Furred Straw Bed**: respawnpunkt, mer sanity (+35), lite läkning, värme en stund efteråt och
  natten spolas fram på ~23 s när alla ligger (se *Straw Bed (vila)* i [01-stone-age.md](01-stone-age.md)). Skillnaden:
  **den går inte sönder** när man kliver ur den. Straw Bed (och Furred Straw Bed) följer vanillas halmsängsregel
  (`straw_bed_rule`: förstörs när man går ur); Cloth Bed använder vanlig sängs regel (`bed_rule`). Bryts den ger den sig
  själv tillbaka. Utseende: halmsängens form med en madrass av linne och en rödbrun ullfilt.

**Advancements (Iron Age-fliken, efter *Forged*):** **Warp and Weft** (bygg vävstolen) → **Off the Loom** (väv ett tyg) →
**A Proper Bed** (mål: Cloth Bed) och **Silk from Afar** (utmaning: Silk Cloth av karavanens silke).

**Beslut (2026-11-22):** sängen vilar som Straw Bed (framspolad natt, inte vanillas svarta skärm), bara att den håller.
Ett block (vävstolen), ingen spinnrock: Drop Spindle spinner fortfarande. Silke är en importvara och kommer bara från
karavaner. Alla tre tygerna duger i sängen; tyg har inga andra användningar än.

## Vattenkraft och sågverk (byggd, v0.191.0, flora-and-food-plan fas 5a/5b)

Kod: `WaterPower`, `WaterWheelBlock(Entity)`, `RotorBlockEntity`, `ShaftBlock`, `GearboxBlock`, `Sawmill`, `LogFlumeBlock`,
`SawBenchBlock(Entity)`, `WaterWheelHitbox` (hjulets kropp), klient `WaterPowerRenderers`, `SawBenchRenderer`. Data: `scripts/gen_waterpower.py`, texturer
`scripts/gen_waterpower_textures.py`. Test: `WaterPowerTest` (waterpower_wheel, waterpower_two_wheels, waterpower_body, sawmill_barked, sawmill_stripped,
sawmill_no_power, sawmill_wrong_flow). Bildharness: `WaterShots` (`watershots.flag`).

**Vattenhjulet (järn)**

| Vad | Hur |
|---|---|
| **Water Wheel** | 6 plankor, 2 Iron Plate, en Wooden Shaft (`PPP`/`IRI`/`PPP`). 5 block i diameter: nav med järnband, 8 dubbla ekrar, inre ring, fälgar och 16 skovlar med järnbeslag; bara navet är ett block. Sätts med axeln mot spelaren och bara där de 24 rutorna runt navet är fria (luft, vatten, gräs). Hjulet är fast att gå emot och stå på: två osynliga lådor i kors (5×3 och 3×5, hjulets tjocklek) som vattnet rinner igenom och som inga block kan sättas i |
| **Kraft** | Varje sekund räknas de 20 skovelrutorna (inte de fyra närmast navet). Vatten som rinner runt hjulet ger 1, fallande vatten 2; vatten rakt mot eller från axeln, och stillastående vatten, ger inget. Vatten som rinner åt samma håll överst och nederst tar ut varandra (riktningen räknas). Högst **16**. Undershot ger högst 7, overshot längs en sida 10, båda tillsammans 16. Står något fast i hjulet står det still |
| **Flera hjul** | Hjul på samma axel (axlar, nav och växellådor emellan) lägger ihop sin kraft, med tecken: hjul som går emot varandra tar ut varandra. Högst 16. Står ett hjul fast står hela axeln. Alla hjul och delar på axeln går i samma takt |
| **Delad kraft** | Maskinerna på en axellinje (Saw Bench, Great Bellows) **delar** linjens kraft lika (avrundat nedåt): två maskiner på 16 kraft får 8 var. En maskin ensam på linjen får allt. Axlar och växellådor visar hela linjens kraft (sedan v0.200.0, beslut 2026-11-24) |
| **Fart** | 0,25° per tick och kraftpoäng (16 kraft: ett varv på 4,5 s), åt det håll vattnet driver. Stänk där skovlarna går i vattnet, knarr och porl |
| **Wooden Shaft** | 2 Rough Logs + Iron Tool Rod → 4. Ligger längs X eller Z, för rörelsen upp till 24 block. **Står upp** när den sätts på eller under en Gearbox eller en stående axel: så når kraften en kvarn eller ett loft ovanför |
| **Gearbox** | 4 plankor, 4 Wooden Shaft, 1 Iron Plate. För rörelsen rakt fram och runt hörnet åt alla håll, även upp och ner; hjulet på andra ledden går åt andra hållet. Ett tredje kugghjul syns när en axel står på eller hänger under lådan |
| **Högerklick** | Navet: kraften ("12 / 16"), med axelns kraft när fler hjul delar den, eller vad som står i vägen och var. Axel/Gearbox: kraften den bär. Att titta på nav, axel eller Gearbox visar kraften ovanför snabbknapparna |

**Sågverket** behöver ett Steel Saw Blade och hör till stålåldern: se *Sågverket* i [04-steel-age.md](04-steel-age.md).

- Advancements (Iron Age-fliken, under *Forged*): **Water at Work** (ett hjul snurrar) → **Mill Race** (16 kraft,
  utmaning), **Two Wheels, One Axle** och **Up the Shaft**. Sågverkets **Up and Down** ligger i Steel Age-fliken.
- Inte gjort än: kvarn, bälgar och hammare på vattenkraft; hjulet har ingen kollision (man går igenom skovlarna).

## Elkwight: bossen i Scorched Barrens (byggd, 2026-11-23)

Plan och beslut: [elkwight-plan.md](../elkwight-plan.md). En jätte med älghuvud och en 4 block bred skovelhornskrona väntar
sovande i en nedbrunnen ruin, minst 2500 block från 0,0. Han är tänkt för stålåldern och framåt: huden kräver en
kniv över stål.

- **Striden**: vaknar när en spelare kommer inom 20 block i synhåll, kliver in i ruinen eller slår honom. Boss-mätare. 400 liv, +60 % liv
  och +10 % skada för varje extra spelare inom 32 block när han vaknar. Rustning 12, immun mot knockback och fallskada.
  Försvinner aldrig och behåller skadan om man flyr och kommer tillbaka.
- **Attackerna förvarnas alltid** med pose och ljud:
  - **Hugg**: yxan lyfts över huvudet.
  - **Snurr**: drar yxan bakåt och stampar, sedan två varv som träffar alla inom 4 block.
  - **Hornsvep**: sänker kronan, skrapar med hoven och rusar. Rusar han in i en vägg vacklar han 1 sekund.
  - **Yxkast**: yxan snurrar ut och tillbaka. Fastnar den i ett block går han och hämtar den, och då kan man slå till.
  - **Markvåg**: yxan i marken, en spricklinje mot spelaren som kastar upp och skadar. Naturlig sten blir kullersten
    eller grus och naturliga träd fälls, men byggda block klarar sig.
  - Flyr man längre än 24 block rusar och kastar han dubbelt så ofta.
- **Fastnar aldrig**: hoppar upp på torn och ner i gropar, slår sig igenom naturliga block och löv, annars avståndsattacker.
- **Äter de döda**: dör en spelare inom 16 block går han dit, knäböjer och äter i 3 sekunder och får tillbaka 25 % liv.
  Under måltiden tar han 1,5x skada, och en hård träff avbryter den. Föremålen ligger kvar på marken.
- **Kroppen** är kolossal: 1 spelare kan inte rubba den, 2 drar den extremt långsamt och 3–4 i normal takt (sneak +
  högerklick med tom hand). Den får plats på Travois, Cart och Wagon (3 platser) men inte på Hanging Rack.
  **Slaktas bara med kniv av nivå 4** (Ancient Ritual Knife). Med sämre knivar: "This hide is too tough for your knife".
  Ger 2 Elkwight Hide, 10–14 Game Meat Scraps, 1 Elkwight Antler Crown, 3–4 Elkwight Bone och Sinew.
- **Yxan** landar bredvid som ett tungt föremål: minst 2 spelare drar den, och den går på Travois, Cart och Wagon (2
  platser). Högerklicka ovansidan av ett block medan ni drar den, så ställs den upp som trofé (**Elkwight's Axe**, lyser
  svagt grönt). Bryts trofén ligger yxan på marken igen.

| Item / block | Hur |
|---|---|
| **Elkwight Cloak** | Shapeless: 2 Elkwight Hide + 2 Sinew + Cordage. Cloak-platsen: 4 rustning, 1 seghet, varm som päls (25 %). Lagas med Elkwight Hide. |
| **Bone Charm** | `[ ][Cordage][ ]` / `[Elkwight Bone][Gold Nugget][Elkwight Bone]` / `[ ][Elkwight Bone][ ]`. Charm-platsen: +2 hjärtan, 10 % knockback-motstånd. |
| **Elkwight Antler Crown** | Från slakten. Väggtrofé: sätts mot sidan av ett block, 3 block bred. |
| **Elkwight's Axe** (trofé) | Dra yxan och högerklicka ovansidan av ett block. Inget föremål. |

**Advancements (Wilderness-fliken, efter *Into the Ashes*):** **The Smoke Clears** (döda honom, utmaning) → **Heavy Burden**
(ställ upp yxan), **All Hands** (dra kroppen med tre andra), **Mantle of the Wight**, **Bone Charm** och **Crowned** (häng
upp hornkronan). I Hunting-fliken: Elkwight under Predators.

## Ritual Circles: vågor och bossar (byggd, TODO #51, 2026-12-19)

Plan och beslut: [ritual-circles-plan.md](../ritual-circles-plan.md). Sällsynta cirklar av svart sten och blodsten (ungefär
en per 40x40 chunks) med ett altare i mitten. Biomen ger gruppen (Cold, Sand, Forest, Swamp, Mountain, Plains/Downs),
avståndet ger nivån, räknat utåt från Old Ward-muren (från 0,0 i världar utan mur): I under 800 block, II 800–1600,
III 1600–2600, IV 2600–4000, V bortom 4000. Aldrig inne i Old Ward, Capital, städernas land eller vid World Spawn. Nivå I–II
går att klara redan i stenåldern; IV–V är tänkta för järn- och stålåldern. Op-kommandon: `/ritual place <nivå> <grupp>`
bygger en cirkel där du står, `/ritual regen [radie]` bygger cirklar som saknas och gör om gamla små, `/ritual generate [radie]` bygger en i närheten efter världsgenereringens regler (nivå och
grupp från platsen), `/ritual find` visar närmaste genererade cirkel (med nivå, grupp och block när den är laddad).
Varje grupp blandar två egna golvstenar i den svarta stenen (en femtedel och en tiondel) och kanten får landets egen mark
(snö, sand, rotjord, lera, grus, kalcit).

- **Start**: högerklicka **Ritual Altar** och tryck Start. Alla inom den inre ringen (radie 6,5) är med, 3 s nedräkning,
  sedan stänger en osynlig vägg arenan. Inga pärlor, teleporter eller ridjur ut; inga block bryts eller sätts inne.
- **Vågor**: 3/4/5/6/8 för nivå I–V, monstren kommer ut vid de fyra obeliskerna med en glödvarning. Elitmonster på IV–V.
  Vågornas monster tappar inget. Sista vågen är bossen: liv 120/180/260/360/500, +60 % per extra deltagare.
- **Bossar**: alla sex är byggda, samma gestalt på alla nivåer men större och med fler drag för varje nivå (fas 2 på III,
  uppvaknad på IV, sann form med ett samarbetsdrag på V; ensam räcker en spelare men fönstret är kortare). Varje drag har
  en varning och går att gå undan. Bossen tappar inget själv, allt ligger i Ritual Cache.

| Boss (grupp) | I | II | III (fas 2 vid halva livet) | IV (uppvaknad) | V (sann form, samarbete) |
|---|---|---|---|---|---|
| **The Hoarwight** (Cold) | Ice Spikes, kedjad | + Frost Breath, Frost Draugr | halt isgolv, Ice Walls | kedjorna brister: Shatter Leap | Whiteout (stå nära en annan spelare eller en lysande runa) |
| **The Sun-Scoured King** (Sand) | Sand Burst, i sarkofagen | + Glass Shards, skarabéer | sandvirvlar, sega dyner | går: Burial (en annan slår loss den begravde), Mummy-eliter | Sunfall vid 1/3 (en andra spelare tar halva strålen) |
| **The Rootmother** (Forest) | Root Lash, rotbunden | + Root Traps, Thorn Spirits | rotväggar (Blighted Root Wall), Blight Spores | uppryckt: Bramble Slam, Thornwarden-eliter | Bloom vid 1/3 (två Root-Hearts slås inom 1 s); eld biter dubbelt |
| **The Drowned Mother** (Swamp) | Poison Pools, Claw Swipe, på tronen | + Mire Pull, iglar | ankeldjup dy, irrbloss | reser sig: Drowning Grasp, Drowned Thralls | Tide of Mire vid 1/3 (två lyktor tänds inom 2,5 s) |
| **The Stonehewn** (Mountain) | Stomp, nedgrävd | går: Boulder Throw, Stone Imps | kastar rustningen, fallande stenar | vingar: Dive Slam, Gargoyle-eliter | Heartstone under 40 % (två pelare fälls på den inom 6 s); hackor +50 % |
| **The Barrow King** (Plains/Downs) | Raise Dead, på gravtronen | + Chalk Dust, kall dimma | drar svärdet: Bursting Graves | skeletthäst: Charge, Barrow Knights | Call of the Mound vid 1/3 (två gravhällar samtidigt) |

- **Vinst**: varje överlevare får sin egen del i en **Ritual Cache** två block norr om altaret (bara ägaren öppnar den)
  och cirkeln är förbrukad för honom. Alla döda: inget förlorat, cirkeln kan göras om.
- **Belöning per vinnare**: Scroll of Experience (Greater på III–IV, Superior på V), 2–4 gems (råa på I–III, Flawless
  på IV–V, ibland en magisk gem på V), metaller (tenn och bly på I upp till stål på IV–V), biomens material, bossens två
  material (40–60 %), två kuriosa (25–35 %), en trofé (10 %) och kanske ett unikt föremål (10/15/25/35/50 %).

| Boss | Unika (1:a / 2:a / **signatur**, bara nivå V) | Material | Kuriosa | Trofé |
|---|---|---|---|---|
| Hoarwight | Rime Edge / Hoarfrost Mantle / **Heart of Winter** | Hoar Shard, Rimed Bone | Frozen Tear, Wolf-Fang of the North | The Hoarwight's Crown |
| Sun-Scoured King | Glasswind Blade / Mirage Cloak / **Scarab Signet** | Fused Glass Shard, Sun-Dried Linen | Scarab Husk, Salt Crown Fragment | Death Mask of the Sun-Scoured King |
| Rootmother | Rootbite Axe / Sapling Cloak / **Heartwood Charm** | Blighted Sap, Heartwood Splinter | Thorn Bundle, Rotleaf Wreath | The Rootmother's Heartknot |
| Drowned Mother | Bogbound Dagger / Mire Cloak / **Lantern of the Drowned** | Bog Pearl, Mire Moss | Leech Heart, Drowned Coin | The Drowned Mother's Veil |
| Stonehewn | Colossus Maul / Miner's Oath / **Heartstone Amulet** | Rubble Core, Chiselled Rune Stone | Gargoyle Wing Scrap, Old Quarry Chisel | The Stonehewn's Face |
| Barrow King | Barrowblade / Chalk-Pale Shroud / **Crown of the Mound** | Grave Iron, Barrow Chalk | Burial Coin, Bone Hairpin | The Barrow King's Skull |

De unika minns ritualnivån (I–V): effekter x0,6–1,5, skada och rustning x0,8–1,2 (nivå V ungefär stål +15 %). Vapnen
har en gem-plats. Allt lagas med bossens två material. Effekterna står i planen och i registry.html.

Block: Ritual Stone, Ritual Bloodstone, Ritual Fissure (lyser), Ritual Rune Stone, Ritual Ash, Ritual Obelisk, Ritual
Brazier, Ritual Altar, Ritual Cache, och gruppernas golvstenar: Cold **Rimed Ritual Stone** / **Ice-Cracked Ritual Stone**,
Sand **Sand-Drifted Ritual Stone** / **Glassy Ritual Fissure** (lyser), Forest **Mossy Ritual Stone** / **Fungal Ritual Stone**,
Swamp **Mud-Stained Ritual Stone** / **Puddled Ritual Stone**, Mountain **Ritual Slate** / **Mossy Ritual Slate**,
Plains/Downs **Chalk-Dusted Ritual Stone** / **Bone-Strewn Ritual Stone** (tappar inget). **Blighted Root Wall** är Rootmotherns
labyrintvägg och vissnar efter 12 s. Inga recept: cirklarna finns bara i världen.

**Advancements (Folklore-fliken):** **The Circle Wakes** (starta en ritual) → **Rite Complete** (vinn en) → **True Form**
(vinn på nivå V), **Bound to None** (vinn en ritual du startade ensam), en per boss (**Thaw the Frozen King**, **Back Into
the Mound**, **Dust to Dust**, **Felled**, **Back to the Deep**, **Broken Stone**) och en per signaturföremål efter True Form: **Winter Carried Close**,
**Sealed by the Scarab**, **Heart of the Wood**, **A Light Below**, **Unmoved**, **Crown Under Earth**.

## Järnålderns kök (flora och mat, fas 5, byggt)

| Redskap | Recept | Används |
|---|---|---|
| **Iron Cauldron** | `[P][ ][P]` / `[P][ ][P]` / `[P][R][P]` (P Iron Plate, R Wrought Iron Ingot) | Hängs i en Tripod **över en Fire Pit** (för tung för en Campfire). Rymmer 12, upp till 10 skålar; kokar allt kitteln kan plus **Cabbage Soup** (Cabbage + Leek + Celery + rått kött → 6 à 9) och **Vegetable Pottage** (Turnip + Parsnip + Onion + Celery → 6 à 8) |
| **Iron Skillet** | `[P][ ][ ]` / `[ ][R][R]` | Stekpanna på ben över en Campfire: **Raw Sausage → Sausage**, **2 ägg + lök → Fried Eggs and Onion**, och allt hällen kan |
| **Fermenting Barrel** | `[W][P][W]` / `[W][ ][W]` / `[W][W][W]` (W plankor) | 2 Cabbage + Salt → efter 10 min (ingen eld) **3 Sauerkraut** (håller 30 dagar). Locket på medan det jäser |
| **Cheese Press** | `[L][R][L]` / `[S][ ][S]` / `[W][W][W]` (L stockar, S pinnar) | 2 mjölkhinkar (hinkarna tillbaka) + Salt → efter 8 min **4 Cheese** (håller 30 dagar) |
| **Salt Pan** | `[B][ ][B]` / `[B][B][B]` (Brick) | Vid havet: fyll med en vattenhink, solen torkar den i fyra steg (dag, öppen himmel, inte regn) till en saltskorpa; tom hand skrapar upp 2–3 **Salt**. Sötvatten inåt landet ger inget |

**Raw Sausage:** 2 rått kött + Lard + Salt + Garlic eller Wild Garlic → 3. Tom hand på redskapet: tid kvar medan det arbetar,
rätten när den är klar; smyg tar tillbaka det råa. Advancements (Iron Age, efter *Forged*): *Cauldron*, *Sizzle*, *Sour and
Keeping*, *Cheesemaker*, *Salt of the Sea*.

**Mer i järnålderns kök (v0.193.0):** **Roast with Herbs** (Iron Skillet: 2 rått kött + 2 köksörter → 2 à 10), **Cider** (Fermenting
Barrel: 4 Crab Apple → 3), **Ale** (Fermenting Barrel: 3 Barley Grain + Hop Cones eller Bog Myrtle Leaves → 3; porsen som i gammalt
porsöl), **pajer** av fruktträdens frukt: 2 Flour + Lard + 3 Crab Apple / Wild Plums eller Damsons / Rowan Berries / Bird Cherries → en rå paj som
bakas i Clay Kiln (200°) till **Apple Pie**, **Plum Pie**, **Rowan Pie**, **Bird Cherry Pie** (8 hunger). Cider och öl dricks (3 och 4
hunger, håller 30 dagar). Advancements: *Brewer*, *Fruit Pie*, *Sunday Roast*.

**Olja, stekning och berusning (flora3):**
- **Olja i Cheese Press:** 4 Olives → **Olive Oil**, 4 Rapeseed → **Rapeseed Oil** (8 min, ingen eld; håller 30 dagar). Rapeseed är
  rovans oljefrösyster: en mogen Wild Turnip ger ibland ett tämjt frö, hälften av gångerna Rapeseed (`docs/farming.md`).
- **Stekt i olja** (Iron Skillet, olja **eller Lard**): **Fried Fish** (2 råa fiskar + fett → 2 à 7), **Fried Roots** (2 potatis,
  rovor eller palsternackor + fett + lök → 2 à 7). Fruktpajerna kan göras med olja i stället för ister. *First Pressing*, *Fried in Oil*.
- **Pickled Olives** (Fermenting Barrel: 3 Olives + Salt → 3, håller 30 dagar): råa är de beska. *Olives in Brine*.

**Fruktträdgården (v0.211.0):**
- **Nötolja i Cheese Press:** 4 Walnuts → **Walnut Oil**, 4 Almonds → **Almond Oil** (håller 30 dagar). Steker som de andra oljorna
  och går i fruktpajerna. *Nut Oil*.
- **Pickled Lemons** (Fermenting Barrel: 3 Lemons + Salt → 3 à 2, håller 30 dagar). *Lemons in Salt*.
- **Pear Pie** och **Peach Pie**: 2 Flour + Lard (eller olja) + 3 Pears / Peaches → rå paj som bakas i Clay Kiln (8 hunger). *Orchard Pie*.
- **Tipsy** (Ale, Cider och Wine): varje drick inom 2 minuter höjer effekten ett steg (högst IV) och tiden börjar om. Varm i magen (+0,1
  isolering mot kyla). Från tredje i rad lutar världen sakta lite åt sidorna (en grad eller två), mycket mjukare än Nausea; inget
  annat. Cider går också av ympade äpplen. *One More Round*.
- **Wine** (flora 4): Fermenting Barrel, 4 Grapes (från vild Grape Vine) → 2 Wine (3 hunger). Ger Tipsy som Ale och Cider. *Vintner*.

**Frukt i järnålderns kök:**
- **Fruit Pudding** (Iron Cauldron: 2 av Persimmons, Pawpaws eller Bananas + Flour + ägg → 4 skålar à 8, 1 dag). *Pudding*.
- **Coconut Rice** (Iron Cauldron: 2 Rice + Coconut + Mango, Papaya eller Pineapple → 3 skålar à 9, 1 dag). *Rice of the Islands*.
- **Fruit Wine** (Fermenting Barrel: 4 av Damsons, Sour Cherries, Cornelian Cherries, Saskatoon, Pineapple eller Passion Fruit,
  blandat fritt → 2, 3 hunger, håller 30 dagar). Ger Tipsy. *Fruit Wine* (efter *Brewer*).

## Stadens hantverkare: sju nya yrken (byggt)

De murade medeltidsstäderna (`docs/villages-plan.md`) får sju nya villager-yrken som handlar, vart och ett med ett eget
arbetsblock. En villager utan yrke tar blocket som jobb, precis som vanillas arbetsblock (blocken ligger i
`#minecraft:acquirable_job_site`). Blocken är dekorativa (Bread Oven ryker ur skorstenen och glöder, Goldsmith's Bench glöder),
och spelare kan bygga dem för att ge egna villagers yrket. Kod: `village/TownProfessions.java` (listan `JOBS` med block och
sällsynthet, som stadsgeneratorn möblerar husen från), `village/JobSiteBlock.java`; data: `scripts/gen_town_trades.py`
(handel, recept, loot, lang), modeller `scripts/gen_town_jobsite_models.py`, kläder `scripts/gen_town_profession_textures.py`.
Test: `TownProfessionsTest` (`town_professions`).
Advancements (vildmarksfliken, efter *Market Day*): **Workshops of the Town** (ha ett av de sju blocken) och **Every Craft in
Town** (handla med alla sju hantverkarna, ett kriterium per yrke som delas ut från Java).

| Yrke | Hur vanlig | Arbetsblock | Recept |
|---|---|---|---|
| **Baker** | vanlig | **Bread Oven** | `[Fire Brick ×3]` / `[Fire Brick][ ][Fire Brick]` / `[Stone Bricks][Iron Plate][Stone Bricks]` |
| **Innkeeper** | vanlig | **Ale Keg** | `[Planks][Iron Plate][Planks]` / `[Planks][ ][Stick]` / `[Planks][Iron Plate][Planks]` |
| **Herbalist** | ovanlig | **Herb Table** | `[Yarrow Leaves][Storage Jar][Sage Leaves]` / `[Planks ×3]` / `[Planks][ ][Planks]` |
| **Beekeeper** | ovanlig | **Apiary Bench** | `[Straw][Honeycomb][Straw]` / `[Planks ×3]` / `[Planks][ ][Planks]` |
| **Moneychanger** | sällsynt | **Counting Table** | `[Iron Plate][Silver Coin][Iron Plate]` / `[Linen Cloth][Planks][Linen Cloth]` / `[Planks][ ][Planks]` |
| **Goldsmith** | sällsynt | **Goldsmith's Bench** | `[Fire Brick][Wrought Iron Ingot][Gold Ingot]` / `[Planks ×3]` / `[Planks][ ][Planks]` |
| **Minstrel** | sällsynt | **Music Stand** | `[Wooden Slab][Book][Wooden Slab]` / `[ ][Stick][ ]` / `[Stick][ ][Stick]` |

Apiary Bench är inte vanillas Beehive: bin bor inte i den. Goldsmith's Bench (fältässja med degel, städ) är något annat än
Jeweler's Bench, där spelaren själv fattar stenar.

### Handel

Allt är varor mot mynt som hos de andra yrkena (1 Silver = 10 Copper, 1 Gold = 10 Silver). Nivå 1–4 har tre byten var, och
varje villager får två av dem (två bagare säljer inte exakt samma sak); mästaren (nivå 5) visar hela sitt särskilda lager.
**Borgmästaren** (sedan v0.361.0) växlar mynt utan avgift i varje stad, knappen Trade i hans samtal: 10 Copper Coin → 1 Silver Coin,
10 Silver Coin → 1 Gold Coin, och tillbaka (1 Gold → 10 Silver, 1 Silver → 10 Copper). Advancement: *Small Change*.

**Drover** (sedan v0.361.0): en stadsarbetare per stad som säljer tamdjur, **ett slag per stad** (bestäms av staden och ändras aldrig):
Chicken 1 Gold Coin, Pig 2, Sheep 2, Cow 3. Knappen Buy i hans samtal; djuret ställs bredvid köparen och försvinner aldrig.
Städer som ogillar dig säljer inget. Det är enda sättet att få tamdjur: hagen med fyra gratisdjur vid byklockan är borttagen
(`VillageAnimals.java` raderad). Advancement: *Bought on the Hoof*. Kod: `village/TownWorker.java` (Role.DROVER), `village/TownMayor.java`.

Moneychanger växlar också mynt mot mynt, men det kostar: 12 Copper för en Silver, en Silver tillbaka ger 9 Copper (12 Silver
för en Gold, en Gold ger 9 Silver).

| Yrke | Nivå 1 | Nivå 2 | Nivå 3 | Nivå 4 | Nivå 5 (mästare) |
|---|---|---|---|---|---|
| Baker | köper Wheat; säljer Bread, Flatbread | köper Flour, Egg; säljer Oatcakes | köper Sugar; säljer Honey Cake, Apple Pie | köper Fine Flour; säljer Gingerbread, Plum Pie | säljer Cake, Pear Pie; köper Cinnamon Bark |
| Innkeeper | köper Barley Grain; säljer Ale, Stew | köper Crab Apple; säljer Cider, Sausage | köper Hop Cones; säljer Cheese, Roast with Herbs | köper Grapes; säljer Wine, Cloth Bed (ett rum för natten) | köper Salt; säljer Peppered Steak, Wine |
| Herbalist | köper Yarrow Leaves, Chamomile Flowers; säljer Herbal Tea | köper Mint, Sage Leaves; säljer Snakebite Poultice | köper Meadowsweet Flowers; säljer Marmot Salve, Herb Salt | köper Rosemary Sprigs; säljer Castoreum Salve, Tea | säljer Night Eye Salve, Frost Lily Tea; köper Morel |
| Beekeeper | köper Dandelion; säljer Wild Honey, Honeycomb | köper Glass Bottle; säljer Honey Bottle, Candle | köper Straw; säljer Honey Cake, Yellow Candle | köper Cornflower; säljer Honey Block, Honeycomb Block | säljer Beehive (1 Gold), Honey Bottle; köper Allium |
| Moneychanger | växlar Copper ↔ Silver; köper Silver Nugget | köper Amber, Lead Ingot; säljer Coin Purse | växlar Silver ↔ Gold; köper Silver Ingot (3 Silver) | köper Gold Ingot (3 Gold), Gold Nugget, Ruby | säljer Flawless Sapphire, Flawless Ruby (2 Gold); köper Diamond (2 Gold), Emerald (1 Gold) |
| Goldsmith | köper Silver Nugget, Rough Garnet; säljer Silver Ring | köper Rough Amber; säljer Silver Chain, Silver Ring Blank | köper Silver Ingot; säljer Gold Ring, Silver Necklace | köper Gold Ingot; säljer Gold Chain, Electrum Ring | säljer **Gold Ring med Flawless Ruby** (4 Gold), **Gold Necklace med Flawless Sapphire** (6 Gold), Electrum Necklace |
| Minstrel | köper Sinew, Horn; säljer Bone Flute | köper Feather; säljer Signal Horn, Note Block | köper Swan Quill; säljer skivorna *cat*, *13* | köper Näckens sträng (Nacken String); säljer *mellohi*, *far* | säljer Jukebox (1 Gold), skivorna *otherside*, *wait* (2 Gold) |

### Storage Barrel (stadens tunna)

Städerna är möblerade med **Storage Barrel** i stället för vanliga Barrel, eftersom vanliga Barrel är fiskarens arbetsblock och gjorde alla till fiskare. Den ser ut och fungerar som en Barrel, men ger inget yrke. Recept (formlöst): 1 Barrel → 1 Storage Barrel, och 1 Storage Barrel → 1 Barrel.

### Borgmästarens uppgifter

| # | Uppgift | Krav | Belöning |
|---|---------|------|----------|
| 1 | Bread for the Winter | 64 Bread | 8 Silver Coins |
| 2 | Clear the Roads | döda 30 monster inom 128 block från staden | 2 Gold Coins |
| 3 | A Mason for the Wall | Masonry nivå 15 | 2 Gold Coins |
| 4 | Mortar for the North Wall | 48 Lime Mortar | 3 Gold Coins |
| 5 | Spears for the Gate Guard | 6 Iron Spears | 4 Gold Coins |
| 6 | Captain of the Watch | Melee nivå 25 | Town Tabard |
| 7 | The Mayor's Charger | Husbandry nivå 15 | Writ of the Mayor's Stable |
| 8 | A Seal of Your Own | 1 Flawless Ruby, och staden räknar dig som vän | Town Signet |

Skill-nivåerna räknas utan bonus från smycken. Varje stad har sin egen rad. Raden börjar om från början sedan v0.267.0.

## Stadens specialvaror (byggt, town-life-plan fas 1)

Varje stadsland säljer högst 3 sorters varor som inte finns någon annanstans: inte hos karavaner, stammar eller vanliga villagers. Vilka väljs ur stadens seed bland de yrken staden har, klimatets egna först (`village/TownGoods.java`, data `scripts/gen_town_goods.py`, handelslistorna `trade_set/town_goods/<sort>`). De säljs av hantverkaren själv, ur stadens lager.

| Sort | Säljs av | Klimat | Varor |
|---|---|---|---|
| smith | smeden | alla | **Town-forged** verktygsdelar: Bronze Pickaxe/Axe Head (3 Silver), Bronze Sword Blade (4), Iron Pickaxe/Axe Head (6), Iron Sword Blade (8), Iron Tool Rod (3), Steel Pickaxe Head, Steel Sword Blade (2 Gold). Bara metaller spelaren har nått (åldersfliken root) visas |
| baker | bagaren | alla | **Journey Bread** ×4 (6 Copper) |
| weaver | väveren | tempererat | **Fine Wool Cloak** (4 Silver), i stadens fältfärg |
| herbalist | örtkvinnan | tempererat | **Warming Draught** (1 Silver) |
| desert | väveren | öken | **Woven Rug** i tre mönster (3 Silver) |
| desert_market | månglarna | öken | Dried Dates, Sweet Spice, Golden Spice, Pickling Spice |
| savanna | månglarna | savann | **Beaded Necklace** (5 Silver), Jerky |
| hot_herbalist | örtkvinnan | öken, savann | **Cooling Draught** (1 Silver) |

- **Town-forged:** ett verktyg som sätts ihop vid Tool Station av en town-forged del blir town-forged: +10 % hållbarhet och brytfart (raden "Town-forged" i tooltipen).
- **Fine Wool Cloak:** Cloak-platsen, värmer som päls (`#mechanical:fur_insulation`), armor 1.
- **Beaded Necklace:** Neck-platsen, +1 Trading.
- **Journey Bread:** 8 mat, 0,9 mättnad, äts på 0,8 s.
- **Warming Draught / Cooling Draught:** effekten Warmed / Cooled i 10 minuter: kylan respektive hettan når dig inte (Cooled håller kroppen på högst 14).
- **Woven Rug:** två block lång, som en säng. Den del man sätter är huvudet, foten hamnar dit man tittar.

Advancements (vildmarksfliken, efter *Market Day*): **Made in Town** (köp en specialvara) och **Town Steel** (sätt ihop ett verktyg av en town-forged del). Test: `town_goods_unique`, `town_goods_climate`, `town_goods_store`.

## Stadens tjänster (byggt, town-life-plan fas 2 och 3)

Tjänsterna nås som knappar i samtalet med den som har yrket, när den står på sin arbetsplats (`village/TownServices.java`, `TownInn.java`, `TownVault.java`).

| Vem | Knapp | Vad |
|---|---|---|
| smeden (och verktygs-, rustnings- och vapensmeden) | **Mend this** | lagar verktyget i handen helt. Pris: metallens värde (10 + 10 per metallsteg, Copper) gånger hur slitet det är |
| smeden | **Reinforce this** | +25 % hållbarhet, en gång per verktyg (raden "Reinforced" i tooltipen). Pris: 2 × metallvärdet + 20 |
| sadelmakaren (ny post i stallet) | handel | Saddle (3 Silver), **Saddlebags** (4 Silver), Leather Horse Armor (5 Silver), Lead ×2 (4 Copper) |
| stallmästaren (ny post i stallet) | **Hire a horse** | en sadlad häst för 3 Silver + 2 Gold i deposition, i 3 dagar. Lämnas den oberiden hos en stallmästare (vilken stad som helst) kommer depositionen tillbaka; går tiden ut går hästen hem och depositionen är borta |
| värdshusvärden | **Rent a bed** | en gästsäng (ingen invånares) för 1 Silver: man vaknar där efter döden i 3 dagar |
| värdshusvärden | handel | kartor (2 Silver) till närmaste andra stad, fattiga by och Elkwight-ruin |
| värdshusvärden, tapparna, alla på rast | **Any news?** | ett rykte om dagen per person: en plats som hamnar blek på kartan tills man varit där |
| förvaltaren | **My vault** | 27 fack, samma i alla städer, kvar efter döden. 1 Copper per insättning |
| förvaltaren | **Change coins** | myntväxling utan avgift |

- **Saddlebags:** högerklicka på en tämjd, sadlad häst för att spänna på dem. Smyg och högerklicka med tom hand för att öppna de nio facken. Faller av med allt i om hästen dör.

Advancements (vildmarksfliken): **Good as New**, **Built to Last**, **Packed for the Road**, **A Horse for Hire**, **A Room for the Night**, **Safe Keeping**, **The Innkeeper's Map**, **Word on the Street**. Test: `town_smith_mend`, `town_smith_reinforce`, `town_saddlebags`, `town_stable_hire`, `town_inn_rent`, `town_vault`, `town_maps`, `town_rumour`.

## Marknadsdag (byggt, town-life-plan fas 4)

Var 4:e dag (förskjutet efter stadens seed) ställer en stor karavan upp sig på torget 08–18 (`village/TownFair.java`). Varannan gång kommer frön och plantor från det andra klimatet, annars kartor eller smycken. Sorterna kommer bara till marknader.

| Sort | Till | Säljer |
|---|---|---|
| Seeds & Saplings of the South | tempererade städer | Almond, Peach, Apricot, Date Palm, Olive, Fig, Carob, Pistachio, Persimmon Sapling, Sesame Seeds, Saffron Corm, Dates, Olives; sällsynt Mango, Avocado, Lime Sapling |
| Seeds & Saplings of the North | öken och savann | Apple, Pear, Plum, Sweet/Sour Cherry, Walnut, Chestnut, Quince, Rowan, Beech, Linden Sapling, Wheat/Beetroot Seeds, Potato, Carrot, Flax/Mustard/Dill Seeds; sällsynt Medlar, Mulberry Sapling |
| Maps & Charts | alla | Map, Compass, Paper, Book, Book and Quill, Swan Quill, Soot Ink, Clock, Spyglass, Item Frame; sällsynt Recovery Compass, Lodestone |
| Jewelry & Gemstones | alla utom öken | som karavanen |

Värdshusvärden, tapparna och månglarna säger när nästa marknad är. Advancement: **The Fair Comes to Town** (handla med marknadens karavan). Test: `town_fair_day`, `town_fair_goods`.

### Stadens gillen: grader (byggt, v0.480.0)

Varje stadsland har ett gille av en sort: magi (**Guild of the Circle**), båge (**Guild of the Bow**) eller närstrid
(**Guild of the Blade**). Gillesmästaren tar in den som har **nivå 10** i gillets skill (Magic, Archery, Melee) och klarar
ett **prov** (knappen *Take the trial*):

| Gille | Prov | Tid |
|---|---|---|
| Magi | träffa gårdens mål (Arcane Target, övningsdocka) med 6 besvärjelser | 60 s |
| Båge | 10 pilar mot drivorna, minst 60 poäng: målets mitt 10, ringarna 8, 6, 4; halmbal och clout butt 2 | 120 s |
| Närstrid | sparra mot en av gillet tills en av er är nere på halv hälsa (ingen dör, man måste ha minst 3/4 hälsa när det börjar) | 90 s |

Graderna är **Apprentice, Journeyman, Adept, Master**, en per gillessort, och gäller i alla städer med samma sorts gille.
Man kan vara med i alla tre. Journeyman ger gillets **Badge** (Charm-platsen: Badge of the Circle / Bow / Blade, raden visar
graden), Master gillets **Cloak** (Cloak-platsen: Cloak of the Circle / Bow / Blade, **+2 i gillets skill** när den bärs,
lagas med ull). Advancements i Wilderness-fliken efter *Guild Hall*: *Taken On*, *Journeyman*, *Adept*, *Master of the Guild*.
Kod: `village/GuildRanks.java`, `GuildYard.java`, `TownGuild.java`. Gametester `town_guild_trial_melee`, `_archery`,
`_magic`, `town_guild_rank`.

### Stadens gillen: träning och gillesvaror (byggt, v0.480.1)

**Träning:** knappen *Train an hour* hos gillesmästaren. En timme (3000 ticks) kostar **5 Copper**, en mindre för varje grad
över Apprentice och en mindre med gillets Badge på (aldrig under 1). Under timmen ger varje träff vid gårdens mål nära mästaren
XP i gillets skill: ett slag med vapen mot halmdocka eller pell **4**, en besvärjelse på ett mål **6**, en pil sina poäng
(mitten 10). Högst **300 XP per dag** och skill, och ingenting över **nivå 30** (då tar mästaren inte betalt).

**Gillesvaror** (knappen *Shop*, bara medlemmar, upp till ens grad och ålder):

| Gille | Grad | Vara | Pris | Ålder |
|---|---|---|---|---|
| Magi | Apprentice | Rune of Flame, Rune of Frost | 4 Gold | |
| Magi | Journeyman | Rune of Light, Rune of Ward; novisstav (ek + granat, björk + kalcedon) | 4 / 3 Gold | |
| Magi | Adept | Rune of Storm, Gale, Stone, Growth; novisstav (idegran + bergkristall) | 6 / 5 Gold | |
| Magi | Master | Rune of Shade, Rune of Mind | 6 Gold | |
| Båge | Apprentice / Journeyman / Master | **Bodkin Arrow** x4 / x8 / x16 | 8 C / 15 C / 2 S | järn |
| Båge | Adept | **Guild Longbow** (se bronsåldern) | 4 Gold | brons |
| Närstrid | Apprentice / Journeyman / Adept | Bronze / Iron / Steel Sword Blade | 6 S / 12 S / 3 G | brons / järn / järn |

Gillets Badge på ger en tiondel av alla priser.

**Bodkin Arrow:** en pil med lång, smal fyrkantig järnspets, bara från gillet. Skada 2,5 (vanlig pil 2) och spetsen går igenom
**hälften av rustningen** den träffar. Ritas av `scripts/gen_town_guild.py`, spetsen på strängen av `gen_arrow_parts.py`.

Advancements: *Practice Makes Perfect* (träna en timme, efter *Guild Hall*), *Members Only* (köp av gillet, efter *Taken On*).
Kod: `village/GuildTraining.java`, `GuildGoods.java`. Gametester `town_guild_training`, `town_guild_training_cap`, `town_guild_goods`.

### Stadens gillen: gillesuppdrag (byggt, v0.480.2)

Medlemmar får knappen *Quest* hos gillesmästaren: nio uppdrag per gillessort, tre per grad (Apprentice, Journeyman, Adept),
i samma skärm som borgmästarens. Varje grads tre: något att lämna (BRING), ett monster att jaga (**HUNT**: bara den sorten räknas,
var som helst) och en **tävling** (**CONTEST**: *Hand in* startar den i gården, ett svårare prov). Det tredje uppdraget i en grad
ger nästa grad (Journeyman ger Badge, Master ger Cloak). Lön: 5 Silver (Apprentice), 1 Gold (Journeyman), 2 Gold (Adept).

| Gille | Apprentice | Journeyman | Adept |
|---|---|---|---|
| Magi | 8 Arcane Dust; 10 Draugr; 10 träffar på 60 s | 4 Moonwood Rough Log; 3 Mara; 14 träffar | 1 Flawless Amethyst; 1 Necromancer; 18 träffar |
| Båge | 32 Feather; 10 Draugr; 68 poäng | 8 Eagle Feather; 3 Gast; 76 poäng | 4 Yew Stave; Mother Phantom; 84 poäng |
| Närstrid | 16 Leather; 15 Draugr; sparring (hårdare slag) | 3 Runic Draugr; 3 Mara; sparring | 1 Necromancer; Mother Phantom; sparring |

Uppdragen följer spelaren till alla städer med samma sorts gille. Advancement *For the Guild* (efter *Taken On*).
Kod: `village/GuildQuests.java`, `people/OakQuests.java` (Task `HUNT`, `CONTEST`). Gametester `town_guild_quest_hunt`,
`town_guild_quest_contest`, `town_guild_quest_rank`.

### Anslagstavlan (byggt, v0.490.1, town-life-plan fas 8–9)

På torget i varje stadsland står en **Notice Board** (Capitals gatutavla) vid norra bänken. Högerklicka den för dagens lappar:
3–4 (4–5 i en stor stad), nya varje gryning, samma för alla. Klicka på en lapp för att ta en **Posted Notice** (högst 2 åt gången).

| Sort | Vad | Lämnas | Lön |
|---|---|---|---|
| Leverans | det lagret har minst av: 16 Wheat, 8 Raw Iron, 16 Charcoal, 16 Oak Log, 32 Oak Planks, 12 White Wool, 8 Leather, 10 Cod, 12 Egg, 4 Honey Bottle, 6 Iron Ingot | hos den som behöver varan (mjölnaren, smeden …), varan går in i lagret | 10–40 Copper |
| Vargar vid fållan | 3–4 Grey Wolves som sätts ut 24–32 block från herden; bara de räknas | hos herden | 85–100 Copper |
| Eskort | stadens kärra till närmaste fattiga by (inom 900 block), anfall halvvägs | betalas när kärran är framme | 60 Copper + 1 per 5 block |
| Försvunnen | någon 120–300 block ut, lappen säger åt vilket håll; prata med hen så följer hen med | betalas när hen är hemma | 90 Copper + 1 per 4 block |

Varje lapp ger också +2 rykte med staden. Lappen kan inte tillverkas. Advancements (vildmarksfliken, efter *Neighbours*):
*Posted on the Square* (ta en lapp), *Odd Jobs* (lämna in 10), *Safe Arrival* (eskort), *Found and Brought Home* (den försvunna).
Kod: `village/TownNotices.java`, `TownEscorts.java`. Gametester `town_board_daily`, `town_board_deliver`, `town_board_cull`,
`town_board_escort`, `town_board_missing`.

### Folkets egna önskemål (byggt, v0.490.2, town-life-plan fas 10)

När lagret har under 8 av det en invånare arbetar med får hen knappen **Can I help?**: mjölnaren vill ha 16 Wheat, bagaren 12 Wheat,
smeden 6 Raw Iron, smältaren 12 Charcoal, väveren 8 White Wool, garvaren 6 Leather, sågaren 12 Oak Log och snickaren 24 Oak Planks.
Det man lämnar går in i lagret och ger +1 rykte och **gunst** hos personen: 5 % lägre priser hos just hen per gång, högst 25 %.
Bonden ber om hjälp med skörden: i 5 minuter får man skörda och så på åkrarna runt hen, och efter 16 mogna grödor tackar hen.
Advancements: *A Neighbour's Favour*, *Many Hands*. Kod: `village/TownRequests.java`. Gametester `town_request_baker`,
`town_request_favour`, `town_request_harvest`.

### Stadens försvar (byggt, v0.490.3, town-life-plan fas 11)

Monster man dödar på en stads mark medan klockan larmar eller under Blood Moon räknas. Från gryningen betalar stadens vakter:
4 copper per monster och 30 copper till för en Blood Moon-natt. Efter tre nätter med minst tre dödade monster ger vakten
**Watch Badge** (Neck-plats, inget recept): vakterna hjälper bäraren som med Town Tabard, och bäraren hör när en stad inom
400 block larmar. Advancements: *Held the Line*, *One of the Watch*. Kod: `village/TownDefence.java`. Gametester
`town_defence_reward`, `town_watch_badge`.

### Lordens kedja (byggt, v0.490.4, town-life-plan fas 12)

Efter Town Signet har en stads lord eller lady fyra steg till: döda en Necromancer eller Runic Draugr inom 600 block (5 Gold),
försvara staden en Blood Moon-natt (4 Gold), betala 10 Gold i tionde (stadens banderoll tillbaka) och svära trohet som stadens
bästa vän (rykte 80). Eden ger **Letters Patent** (inget recept) och titeln *Baron/Baroness of <stad>* i namnet, en titel per
stad. Letters Patent växlar Baron och Baroness och vilken stad man kallas efter. Med titeln kommer ett hus vid torget: ägaren
får bygga och bryta där, andra spelare kommer inte in genom dörrarna, och ingen invånare flyttar in. Advancements:
*Baron of the Town*, *A House of One's Own*. Kod: `village/MayorQuests.java`, `village/TownTitles.java`. Gametester
`town_lord_chain`, `town_lord_title`, `town_lord_house`.
