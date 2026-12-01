# Uppgradera grottor: plan

TODO BIG #10. Bygger vidare på [underground-plan.md](underground-plan.md) (kyla, Miner, mörkrets väsen, kolsvarta grottor,
smådjur) och [caves.md](caves.md) (tolv grottbiomer). Fas 1 och 2 är klara (se respektive fas). Faserna byggs i ordning, en i taget.

Det som redan finns och ska återanvändas:
- `UnlitTorchBlock` + `Wind.torchTick` (facklor som vinden släcker, tänds igen med fackla/Fire Drill/Flint and Steel).
- `DynamicLights` (ljus i handen), `CaveDark` (regeln för "under jord").
- `Underground.canSpawn` / `addBand` (spawn per djupband i mörker).
- `ModBiomes.CAVES` + `gen_world_biomes.py` / `gen_caves.py` (grottbiomer och deras features).
- `OreIndicators`, Ore Vein Map från Miner.

---

## Fas 1: Dålig luft, facklor slocknar på djupet (klart)
Snabbast att bygga och störst effekt: mörkret blir en riktig resurs att hantera.

**Byggt (branch feat/caves-air):** `Air.java` (zonerna som ren regel `Air.zone(y)` + `Air.quality(level, pos)`, med
biomflytt och regeln "minst 8 block mark ovanför"; spelarens sekundtick för fackla/lampa i handen och tröttheten).
Placerade facklor (Torch, Copper, Soul; vägg och stående) slocknar via `TorchBlockMixin` (random tick + en schemalagd
"stubin" på 10–50 s när de placeras i dålig luft). Ny item **Unlit Torch** (`UnlitTorchItem`), som de släckta blocken
nu också släpper. Campfires och Fire Pits släcks i dålig luft (`Wind.campfireTick`/`firePitTick` frågar `Air` först).
**Oil Lamp fick rollen som Tallow Lamp** (den fanns redan: permanent, fylls med Tallow/Lard/Bear Fat/Blubber, 4 nivåer
bränsle): klarar tunn luft, slocknar i dålig. Lamporna (Oil, Alabaster, nya **Bronze Lantern**) är nu `LampItem`, som
behåller bränsle och låga när de plockas upp, visar bränslet som mätare och lyser i handen via `DynamicLights`. Bronze
Lantern klarar dålig luft. Advancements Thin Air (stone_age) och Horn and Bronze + Steady Flame (bronze_age).
Gametest `mechanical:bad_air`. Inte gjort: ljus (candles) slocknar inte, ingen hängande Bronze Lantern.

- **Luftzoner** (ren funktion `Air.quality(level, pos)`, testbar): bra luft ovanför y 0, **tunn luft** y 0 till −30,
  **dålig luft** under −30. Grottbiomer kan flytta gränsen (Flooded/Ice Caves friskare, Magma Vents sämre).
- **Placerade facklor:** samma random tick som vinden (`Wind.torchTick`). I tunn luft slocknar de ibland (minuter),
  i dålig luft snabbt (en halv minut). De blir `UnlitTorchBlock`, som redan finns.
- **Fackla i handen:** brinner ner efter en tid under y 0 (snabbare djupare) och blir en **Unlit Torch** (item). Fladdrar
  och fräser innan den slocknar, så att man hinner reagera. `DynamicLights` slutar lysa direkt.
- **Ljus som klarar djupet**, en stege genom åldrarna:
  | Ljus | Ålder | Klarar |
  |---|---|---|
  | Torch | Stone | ovanför y 0 |
  | **Tallow Lamp** (lerskål + talg, ny) | Stone | ned till −30, drar talg |
  | **Bronze Lantern** (ny, se `02-bronze-age.md` "Lantern / ljus") | Bronze | ned till deep rock-gränsen |
  | Lantern / Soul Lantern | Iron | överallt |
- Campfires och eldar slocknar på samma sätt i dålig luft, det kopplar ihop med kylan.
- Advancements: *Thin Air* (en fackla slocknar på dig), *Steady Flame* (en lampa under −30).

## Fas 2: Malmådror och Raw Ore-block (klart)
- Vanillas stora ådror (`ore_veins_enabled`) gäller bara koppar och järn. Bygg egna **ådror** för modens metaller (tin,
  galena/bly, guld osv.): långa slingrande band genom berget med **Raw X Block** i klumpar och fyllnadssten runt.
- Nya block: Raw Tin Block, Raw Lead Block (och vilka metaller som saknar ett). Krossas till raw ore och kan även craftas
  tillbaka från 9 raw.
- Ådrorna ligger på olika djup per metall, så att djupet betyder något (tin grunt, guld djupt, det sällsynta i deep rock).
- Ore Vein Map och `OreIndicators` pekar på de nya ådrorna.

**Byggt (feat/caves-veins):** allt i världen är data (`scripts/gen_ore_veins.py`). I 26.3 är vanillas stora ådror
material rules (`minecraft:ore_vein` + density functions), så modens ådror är det också: material rule
`mechanical:ore_veins` ligger där vanillas två låg i `minecraft:overworld`. Vanillas koppar- och järnådror är borttagna;
det var rent (två rader i sekvensen, och 26.3:s noise settings har ingen `ore_veins_enabled` längre).
- En åder är där två slingrande brusytor korsar varandra (en mest liggande, en mest stående): ett långt, tjockt band som
  vandrar genom berget. Ett regionbrus släpper bara fram ådror i sällsynta fläckar, och bandet tunnas ut mot fläckens
  och djupbandets kanter. Inne i ådern ger ett finkornigt brus **klumpar av Raw X Block**, resten är malm
  (deepslate-varianten exakt där berget blir deepslate) och fyllnadssten. Inget läggs ovanför ytan.
  | Metall | y | Fyllnadssten | Raw-block |
  |---|---|---|---|
  | Tin | 8 till 56 | Diorite | **Raw Tin Block** (ny, 9 Cassiterite) |
  | Copper | −8 till 48 | Granite | Raw Copper Block |
  | Galena | −32 till 16 | Limestone | **Raw Galena Block** (ny, 9 Raw Galena) |
  | Iron | −48 till −8 | Tuff | Raw Iron Block |
  | Gold | −62 till −36 | Quartzite | Raw Gold Block |
- **Kol:** platta flötser i Shale, 2–4 block tjocka, mitt kring y 34 (±14, böljar sakta), i breda fläckar. Enstaka Coal Block.
- De vanliga små malmfeaturerna (vanilla + Tin Ore/Galena) är kvar, så åldersstegen och verktygskraven är desamma.
- Nya block craftas 9 ↔ 1 och ger sig själva. Advancement *Mother Lode* (Bronze Age, efter *Copper Ore*) när man
  bryter ett råblock.
- `worldgen/OreVeins.java` läser samma density functions ur världsfröet: Minerns **Ore Vein Map** pekar nu på en
  riktig åder 32–400 block bort, av en metall i hans ålder eller nästa ("Tin Vein Map, Y 30" osv.). `OreIndicators`
  lägger ytfynd även över koppar- och tennådror (fyllnadssten räknas, inte bara malmblock).
- Test: gametest `mechanical:ore_veins` (data laddar, en åder per metall hittas i sitt band). Räkning på en riktig
  server (seed 20261130, 1024×1024 block runt 0,0, 4096 chunks), råblock per metall (de finns bara i ådrorna):
  | Metall | Råblock | Rutor (256×256) med åder, av 16 | Djup med flest |
  |---|---|---|---|
  | Tin | 1 143 | 5 | y 16–48 |
  | Copper | 3 997 | 9 | y 0–40 |
  | Galena | 3 299 | 6 | y −24–8 |
  | Iron | 1 626 | 3 | y −40–−24 |
  | Gold | 1 592 | 5 | y −56–−48 |
  | Kol | ~350 000 extra Coal Ore i y 24–40 (bakgrund ~50 000 per 8 block), 2 710 Coal Block | 13 | y 24–40 |
  Alltså ungefär en ådersfläck per metall på 300–500 block. Chunkgenerering: 256 chunks på 4,4 s mot 3,75 s utan
  (vanillas ådror på), cirka +17 %.

## Fas 3: Grottor som är roliga att utforska (klart)
Varje sak får en egen kvalitetsgranskning med bild ([[quality-bar]]). Hellre få och snygga än många och fula.

**Byggt (branch feat/caves-content), spelartext i [caves.md](caves.md) "Grottor att utforska":**
- **Landmärken i terrängen:** `scripts/gen_cave_landmarks.py` skriver egna brus och density functions
  (`mechanical:caves/hall`, `chasm`, `shaft`, `landmarks`) som `gen_terrain.py` lägger in med `min()` i final_density,
  bara i den underjordiska grenen (sloped_cheese ≥ 1.5625), så vanliga grottor är orörda. **Stora salar** (form-brus
  ~128 block innanför en sällsynt grind ~1024; kupol upp till ~40 block, pelare som vidgar sig mot golv och tak),
  **klyftor** (smal slits längs nollinjen av ett 2D-brus, smalnar mot botten och i ändarna) och **schakt** (runda, från
  y −50 och upp, ibland öppna mot ytan). `mechanical:caves/dry` läggs i akviferens `exclusion` (override av
  `noise_settings/overworld.json`), så landmärkena aldrig dränks. Utvecklingsverktyget `worldgen.CaveMap` (BiomeMap-läget
  `caves`) mäter hur vanliga de är: seed 1234 gav ~0,4 salar över 2000 m² per km², ~1 schakt per km² och klyftor på
  ~0,3 % av ytan. Kontrollerat i en riktig testvärld.
- **Features** (Java `worldgen.CaveLandmarks`): sjö i salens lägsta svacka (fylls lager för lager bara så högt som
  berget håller, grus/lerbotten) med en källa i taket som ger ett vattenfall; **Rope Bridge** (nytt block, `RopeBridgeBlock`,
  sjunker mot mitten, stolpar vid fästena) över klyftor 2–9 block breda och minst 10 djupa, med avsats och gång huggen
  till närmaste grotta, eller en kort gång som rasat igen. Craftbar: 2 Cordage + 3 trähalvstenar = 3.
- **Smått** (`worldgen.CaveClutter`): **Speleothems** av sex stenar (Limestone, Rock Salt, Chalk, Soapstone, Shale, Basalt;
  `SpeleothemBlock`, form som droppsten, växer/faller inte) i grottbiomerna i stället för de gamla väggblock-stalaktiterna,
  med droppande spetsar och droppvattenpölar; rasmassor; **Limestone/Shale Fossil** (ben, sällsynt **Ammonite Fossil**);
  tre grottsvampar (**Cave Oyster** ätbar, växer som halvrunda hyllor ut ur väggen, **Pale Inkcap** rostas, **Ghost Cap**
  giftig och lyser svagt); rötter i grunda tak. Limestone Caverns travertinpölar är egna små sänkor i golvet
  (`CaveLandmarks.POOL`, oregelbunden kant) i stället för vanillas pölfält, som gjorde ett rutmönster av vatten i salarna.
- **Spår av folk** (`worldgen.CaveTraces`): gamla stenåldersgångar med ruttna Deadwood-stöttor, ras och igenrasad ände
  (egen, sällsyntare struktur; vanillas mineshafts finns kvar), rasat gruvläger (kista `chests/miner_camp`, hans ben),
  offerplatser under y −10 (`chests/cave_offering`).
- **Ljud** (`client.CaveAmbience`, när `CaveDarkness` säger under jord): dropp med eko, småsten, långt borta ras; tätare
  och mer muller ju djupare.
- Advancements (Wilderness): *Hall of the Mountain*, *Over the Chasm*, *Cave Forager*, *Older Than Bones*. Gametest
  `mechanical:cave_content`.
- Inte gjort: vanillas mineshafts är inte utbytta; inga egna ljudfiler (bara vanillas); offerplatser och gruvläger är
  sällsynta och syntes inte i varje testområde.
- **Landmärkesgrottor:** sällsynta stora salar (stora hålrum, pelare, underjordisk sjö med vattenfall), raviner med
  hängbroar av rep och djupa schakt. Görs genom att justera grottornas density functions, inte bara med features.
- **Smått skräp och fynd:** stalagmiter av modens stenar, rasmassor med lösa stenar, fossiler i väggarna (ger ben och
  sällsynt en Fossil-trofé), grottsvamp (ätbar, några giftiga), pölar med droppvatten och rötter som hänger genom taket.
- **Spår av folk:** övergivna gruvgångar med ruttna stöttor (byter ut vanillas mineshafts mot stenålderns stil), ett
  rasat Miner-läger med kista, offerplatser och benhögar längre ned.
- **Ljud:** droppande vatten, eko och långt borta muller. Mer ju djupare man är.

## Fas 4: Fler väsen som bara finns under jord (klart)
Fyller luckorna i djuptabellen och ger det nya djupet sina invånare. Alla får eget Carcass och egna produkter, utom
magiska väsen.

**Byggt (branch feat/caves-mobs): Cave Cricket, Olm och Bergsrå.** Dvärgar, Muspelsväsen och Surt: se *Fas 4b* nedan.
- **Cave Cricket** (`wildlife/deep/CaveCricket`, i DeepFauna): puckelryggig, vinglös kamelsyrsa med långa antenner och stora
  hoppben. Svärmar på 4–8 via `Underground.addBand` (y 40 till 0, vikt 5), klättrar på väggar (ritas med huvudet uppåt),
  hoppar undan från spelare och djur. Spelar då och då: varje Vittra inom 16 block som inte jagar hör det och kommer för att
  äta den (`Vittra.hearChirp`; en spelare den hör går före). Tystnar nära spelare, och i facklans sken hörs den inte. Inget
  kadaver (som andra insekter): tappar Cave Cricket (snarbete, rostas till Roasted Cricket). Eget ljud
  `entity.cave_cricket.chirp`.
- **Olm:** fanns redan som **Cave Salamander** (grottolm, docs/fauna/deep.md), så den byggdes ut i stället för att bli ett
  andra, likadant djur: den lämnar nu ett **kadaver** (styckas till sig själv + **Olm Slime**), och Olm Slime smörjs in för
  Regeneration II i 12 s. Den spawnar som förut i mörka grottsjöar under y 50 (inte bara y 40 till 0).
- **Bergsrå** (`folklore/Bergsra`, en `Spirit`, syn 30): y 0 till −60 via `Underground.addBand` (vikt 1, stannar bara på
  en av tre platser och bara nära en troende). Alla hör henne sjunga (`entity.bergsra.song`); den som tror ser henne vid
  ljusets kant med en liten kopparlykta (eget glödlager) och ett glimmerspår. Hon håller sig 10 block före, längre in och
  nedåt; efter 90 s är hon borta och följarna är Lost i 90 s. Slå henne: Lost. Inget kadaver, kan inte dödas.
- Advancements: Chirping in the Dark och Slippery Cure (wilderness), olmen i Hunting-gruppen *The Deep*, Song in the Deep och
  Led Into the Mountain (folklore). Gametester `deep_cricket_lure`, `folklore_bergsra`, utökade `deep_yields`,
  `deep_small_loot` och `underground_spawn_rule` (banden).
- **y 40 till 0:** Cave Cricket-svärmar (ofarliga, men ljudet lockar Vittra) och Olm (blind grottödla i sjöar, ger ett
  läkande slem).
- **y 0 till −60:** **Bergsrå** (bergets motsvarighet till skogsrået): hörs locka längre in i grottan och leder vilse.
  Inget kadaver.
- **Deep rock (−60 till −80):** **Dvärgar**: en sällsynt handelsfolk som håller sina gångar upplysta, köper raw ore och
  säljer bättre verktyg och lampor. Ett bra motstycke till faran.
- **Underjorden (under −80):** eldväsen ur nordisk myt, **Muspelsväsen** (eldjättarnas småfolk). Längre fram eventuellt
  en boss, **Surt**.

**Fas 4b (klart 2026-12-01, branch feat/caves-deepmobs, byggd på feat/caves-deep): Dvärgar, Muspels och Surt.**
Java: `deepfolk/DeepFolk` (register, spawnregel, skärvans Fire Resistance), `Dwarf`, `Muspel`, `Surt`, `DeepFolkTest`;
världen `worldgen/DwarfHall` och `worldgen/SurtLair` (registrerade i `PeopleFeatures`); klienten `client/deepfolk`
(`DeepFolkModel`, `DeepFolkClient`, genererad `DeepFolkGeometry`). Data: `scripts/gen_deep_folk.py` (efter `gen_deep.py`),
modeller/skinn/ikoner: `scripts/gen_deep_folk_textures.py` (fristående, box_paint som folkloreväsendena).
- **Dvärgsalar** i det massiva bandet (y −63..−75, rarity 1/40 chunks, i provvärlden ungefär en per 25 chunks, bara där minst 75 % av lådan är berg och utan
  vätska): 9×7×4 i Deep Rock Bricks/Tiles/Polished, Chiseled-pelare, valv av trappsteg, **hängande Lanterns** (brinner i
  dålig luft), arbetsbänk (Crafting/Smithing Table, Anvil, Blast Furnace), tunnor (`chests/dwarf_hall`), en upplyst gång
  6–12 block. 1–2 **Dvärgar** (kort och bred, flätat kopparskägg med mässingsringar, järnhjälm med mässingslampa som lyser,
  läderförkläde, hammare i bältet, hackan i näven). Handel i vanillas merchant-meny (ritas av `VillagerTradeScreen`):
  köper Raw Copper/Cassiterite/Raw Galena/Raw Iron/Raw Gold och alla fem råmalmsblock för mynt, säljer Lantern, fylld
  Bronze Lantern, Iron Pickaxe/Shovel Head, Iron Tool Rod, Deep Rock Bricks, Chiseled Deep Rock och (var tredje) en karta
  till en guldåder (`Miners.veinMap`). Inget från stålåldern. Fredlig; slagen slåss han (och grannarna) och vägrar handla i
  5 min. `VillagerTrade` skickar nu om erbjudandena även för dvärgen.
- **Muspels** spawnar via `neoforge:add_spawns` i `#minecraft:is_nether` (vikt 40, 1–3), regeln håller dem under −96.
  Eldfasta, brännande klor, kastar en vanilla-eldkula efter en tydlig uppladdning (handen lyfts och flammar), vatten skadar,
  ljusa i mörkret (glödlager + blocklight 15). Ger **Muspel Ember**: bränsle i Clay Kiln (1000°/1400°) och Bloomery
  (1100°), tänder Unlit Torch och lampor utan att ta slut, 1 + 2 Stick → 8 Torch.
- **Surt** (600 liv, rustning 14, röd boss-bar, ritas 2× som Frostjätten): sitter på tronen tills en spelare kommer inom 16
  block och syns. Hugg (18 ticks uppladdning), Eldvåg (26 ticks, linjen ryker först, 18 block, eld efter sig), vid halva
  livet ett vrål (osårbar 44 ticks), svärdet brinner (eget glödlager `surt_flame`), två Muspels; sedan Eldring (30 ticks,
  rökring på 7 block). Eldattackerna är eldskada. Tillbaka till tronen efter 30 s utan motståndare (såren kvar).
  Ger **Shard of Surt's Sword** (Fire Resistance i handen), embers, guldmynt. Lyan: en per 48×48 chunks, den regionens
  utvalda chunk (från fröet) bygger den om den hittar ett golv nära lavahavet (y −226..−160, närmast −212).
- Advancements (Iron Age): *Under the Mountain* (efter *Into the Deep Rock*), *Sons of Muspel* (efter *The Underworld*),
  *Twilight of the Fire Giant* (efter *Sons of Muspel*). Ålderdok: 03-iron-age.md *12. Djupets folk*. Registry notes sv+en,
  progression.json.
- Bilder (riktig världsgenerering, frö 20261201): `docs/shots/deepfolk/` (dvärgsalen, dvärgen, lyan, Surt på tronen, stående, Eldringens och vrålets poser, Muspels). Lyan rensas från svampträd som grannchunkarna växer in (`SurtLair.clearGrowth`, när Surt tickar första gången).
- Öppet/förenklat: Surt skalar inte med antalet spelare (Elkwight gör det); lyan kan saknas i en region där den utvalda
  chunken inte har något golv; dvärgarna tänder inte släckta facklor (de använder lyktor, som inte slocknar).

## Fas 5: Deep rock-bandet (−60 till −80) (klart, se "Bygget fas 5–7")
- Nytt block **Deep Rock** (svart, mycket hårt, inte bedrock): kräver en Iron-pickaxe och är långsamt att hacka. Det
  finns Cobbled, Polished, Bricks, stairs/slab/wall som för andra stenar.
- Bedrock-golvet vid −64 tas bort. Deep Rock tar över gradvis från −56 (blandat med deepslate) och är helt fast från
  −64 till −80, med få och trånga grottor. Det ska kännas som att borra sig igenom.
- Här finns de sällsyntaste ådrorna och dvärgarnas gångar.

## Fas 6: Underjorden, nether under världen (under −80) (klart, se "Bygget fas 5–7")
Det största steget. Kräver att världen blir djupare.

**Världen nedåt:** override av `minecraft:dimension_type/overworld` och `noise_settings/overworld`. Förslag:
`min_y −256` (i dag −64), alltså 576 block hög.
| y | Lager |
|---|---|
| −56 till −80 | Deep Rock (fas 5) |
| −80 till −100 | Underjordens tak: netherrack och basalt, droppande lava |
| −100 till −220 | stora öppna nether-salar |
| −220 | lavahav |
| −256 | bedrock-golv |

**Teknik (känd risk, provas först i en spike):**
- **Terrängen:** under −80 blandas `final_density` över till nether-lik grottdensitet (som vanillas nether
  `base_3d_noise`) med en y-gradient.
- **Vätskor:** vanillas aquifer lägger **lava i alla grottor under y −54** (hårdkodat i `NoiseBasedChunkGenerator`). Det
  måste ändras med en mixin så att lavan ligger vid −220 i stället.
- **Biomer:** mixin i overworldens biomkälla. Under y −80 väljs nether-biomer (Nether Wastes, Crimson/Warped Forest,
  Soul Sand Valley, Basalt Deltas) efter egen brus. Då följer dimma, partiklar, musik och spawns med automatiskt.
- **Ytregler:** netherns surface rules kopieras in med ett y-villkor.
- **Strukturer:** Nether Fortress och Bastion kan placeras i de djupa biomerna.
- **Gamla världen (AmandaTest):** chunks som redan finns har bedrock vid −64 och **luft under**. Två vägar: (a) låt dem
  vara, så att bedrock stänger av och djupet bara finns under nygenererat land (samma regel som terrängplanen), eller
  (b) retrogen: vanilla har `BelowZeroRetrogen` från 1.18, som fyllde på under gamla chunks. Det kan gå att återanvända,
  men det måste provas.
- **Prestanda:** 36 sektioner per chunk i stället för 24. Det mesta är massiv sten, som lagras billigt, men det tar
  längre tid att generera. Det mäts i spiken.

## Fas 7: Klienten ritar bara den värld man är i (mätt, inte byggd: ingen vinst, se "Bygget fas 5–7")
- När man är i Underjorden (under −96) ritar klienten inga sektioner ovanför −64, och när man är ovanför −40 ritar den
  inget under −96. Deep Rock-bandet är massivt, så det syns aldrig att något saknas.
- Det görs med en mixin där klienten samlar ihop vilka sektioner den ska rita (section occlusion graph). Sektionerna som
  hoppas över kompileras inte heller, vilket sparar både GPU och CPU.
- Himlen ritas inte i Underjorden (biomdimman tar över).
- Servern skickar fortfarande hela chunken. Att hoppa över sektioner i nätverket går, men väntar tills det behövs.

## Spike fas 5–7 (klart 2026-11-30, branch feat/caves-deep)
En prototyp som visar att allt tekniskt går. Data: `scripts/gen_deep.py` (körs efter gen_terrain och gen_ore_veins).
Java: `worldgen/Deep.java` och mixinerna `DeepFluidPickerMixin`, `DeepRetrogenMixin`, `BelowZeroRetrogenMixin`,
`ProtoChunkRetrogenMixin`, `FeaturePlacerRetrogenMixin` och (klient) `DeepSectionCullMixin` (borttagen i bygget).
- **Höjden:** `dimension_type/overworld` och `noise_settings/overworld` med `min_y −256`, höjd 576 (vanillas gräns är
  4064). En ny värld laddar och genererar ned till −256. Bedrock-golvet hamnar av sig själv vid −256 (vanillas regel räknar
  från botten).
- **Lavan:** den hårdkodade lavan under −54 sitter i `NoiseBasedChunkGenerator.createFluidPicker`. En mixin byter den:
  under −80 är den globala vätskan lava upp till −220, ovanför havets vatten. Inget vatten i Underjorden.
- **Terrängen:** under botten-sliden i `final_density` (y < −64) ligger nu vanillas nether-densitet (`nether/base_3d_noise`
  med tak-slide −104..−80 och golv-slide −256..−224). Ovanför −64 är värdet exakt det gamla, så terrängen där är
  oförändrad (gamla och nya chunks passar ihop).
- **Biomerna:** ingen mixin behövs. Routerns `depth` (används bara för biomval) får ett hopp på +10 mellan −72 och −90
  (`mechanical:deep/biome_depth`), och fem nya rader i `ModBiomes.CAVES` lägger nether-biomerna på depth 6..30. Netherns
  surface rules ligger under −80 med flyttade höjder, och netherns placerade features flyttas till Underjordens höjder.
  Biomerna får netherns täta dimma och en himmel i dimmans färg (annars syns overworldens blå himmel längst bort).
- **Placeringar mot botten:** 61 vanilla-placeringar använder `above_bottom` och skulle följa med ned 192 block
  (diamanterna skulle försvinna, grottorna glesna). De låses till de gamla absoluta höjderna.
- **Gamla chunks (retrogen):** fungerar. En chunk sparad med botten −64 får vanillas `below_zero_retrogen`-märkning när
  den laddas (samma som 1.18:s datafixare gjorde), genereras om men får bara skriva under −64, och det gamla bedrock-golvet
  blir Deep Rock. Provat i en egen kopia: en kista vid −62, en guldpelare och alla block ovanför −64 är kvar, och under
  finns Deep Rock, tak, salar och bedrock-golv.
- **Prestanda:** samma 3 × 256 chunks: 6,8 s → 8,6 s (ungefär +25 %). Heap efter GC med ~300 chunks: 342 → 377 MB.
- **Klienten (fas 7):** en liten mixin i `SectionOcclusionGraph.getRelativeFrom` klipper grannsökningen vid Deep Rock-bandet.

Kvar efter spiken (byggt nedan): Deep Rock-textur och familj, trånga grottor i bandet, ojämn gräns mot taket, mindre
nether-biomer, Fortress och Bastion nedflyttade, mineshafts och strongholds över −64, portaler av, sken i Underjorden och
nether-vegetation på salarnas golv.

## Bygget fas 5–7 (klart 2026-12-01, branch feat/caves-deep)
Data: `scripts/gen_deep.py` (efter `gen_stone_families`, `gen_terrain`, `gen_caves` och `gen_ore_veins`; före
`gen_block_items`), textur: `scripts/gen_deep_textures.py` (fristående). Java: `worldgen/Deep.java`, mixinerna ovan plus
`NetherFortressDepthMixin`, `StructureDepthMixin`, `FlatLevelSourceDepthMixin`; dev-verktyg `/deepslice` (`DeepSlice`) och
klientens `DeepShots`. Gametest `deep_world` (i `MagmaTest`), `dimension_lock` utökad.
- **Deep Rock (fas 5):** eget block, styrka 12 (deepslate 3), kräver **Iron Pickaxe** (hela familjen i `needs_iron_tool`),
  ger Cobbled Deep Rock (Silk Touch: sig själv). Familjen är en rad i `gen_stone_families.py` / `StoneFamilies.java`
  (deepslate-mallen: Cobbled, Polished, Bricks, Tiles, Chiseled, Cracked, Mossy, slab/stairs/wall, murbruksrecept).
  Handgjord textur: liggande, kantiga plattor i nästan svart med kall violett ton och några glimmerprickar.
- **Bandet:** vertikal gradient deepslate → Deep Rock −56..−64 (ytregel efter malmådrorna), massivt under. Några trånga
  gångar: vanillas noodle-grottor som en gles tvilling mellan −79 och −61 (`mechanical:deep/band_tunnels`). Undre kanten är
  ojämn: en bred brus sätter den i steg mellan ca −94 och −76, och ytdjupet lägger 3–6 block till per kolumn
  (`mechanical:deep/edge`), så netherracken buktar upp i det svarta och ned igen.
- **Salarna (fas 6):** egen densitet `mechanical:deep/caverns` i stället för netherns 3D-brus: tak (ca −142..−96) och golv
  (ca −235..−185, under −220 blir det lavasjöar, och där en bred brus är hög sjunker golvet till ett lavahav) som höjer och
  sänker sig, väggar längs nollinjerna av en stor brus (med portar) som delar Underjorden i salar, pelare där en fin brus
  toppar, mycket få svävande öar mitt i de högsta salarna, och grov 3D-brus över allt. Ingen aquifer-lava under −80 (bara
  lavahavet). Lavafall ur taket och de övre väggarna (`spring_open`, 8 per chunk).
- **Biomerna:** under −76 är routerns temperature/vegetation netherns egna brus (skala 0,25), så biomerna får Netherns
  storlek (några hundra block) och ligger på vanillas nether-punkter i `ModBiomes.CAVES`.
- **Ljus och dimma:** netherbiomerna får en dämpad dimfärg (40 % av vanillas mot en mörk varm grå), dimma 28–80 block, en
  himmel i dimmans färg, inga moln/stjärnor, och en svag varm `ambient_light_color` per biom. `CaveDarkness` tonar in
  Underjorden och `DarkNightsMixin` låter biomens sken vara kvar där (i stället för grottmörkret): salarna är mörka men
  aldrig svarta, och väggarna längre bort syns. `Air` ger god luft under −80 (verifierat i gametest).
- **Vegetation:** netherns features flyttas till Underjordens höjder (`nether_y`: lavahavet 32 → −220, taket 128 → −96).
  Svampar, rötter, deltan och basaltpelare (`count_on_every_layer`, som räknar lager uppifrån och aldrig når salarnas golv)
  placeras i stället på slumpade punkter i de nedre salarna och släpps ned till golvet. Glowstone hänger i taken.
- **Strukturer:** Nether-portaler tänds aldrig utanför Nether (oavsett config; meddelandet säger att Nether ligger under
  världen, `DimensionLock`). **Nether Fortress** (`NetherFortressDepthMixin`: biomen kollas nere i salarna, delarna på
  −204..−182, lika högt över lavahavet som i Nether) och **Bastion Remnant** (start vid −216, lavahavets strand) genereras
  i Underjorden. Mineshafts och strongholds håller sig ovanför −64 (`StructureDepthMixin`). Superflata världar lägger sina
  lager från −64 som förut (`FlatLevelSourceDepthMixin`), och retrogen hoppar över dem.
- **Mätt i en testvärld (128×128 runt en fästning):** fästningen på y −215..−175 (13 700 Nether Bricks i det tätaste
  5-blockslagret), 1 spawner, 4 kistor, 40 Nether Wart, 106 Glowstone, svampar i Crimson/Warped Forest.
- **Fas 7, render-cull: mätt och borttagen.** Med `DeepSectionCullMixin` på och av (samma plats, `levelExtractor.countRenderedSections`):
  i en sal på −160: 855 / 832 sektioner, i salen med blicken uppåt: 536 / 533, på ytan (y 120): 716 / 703, i en grotta på
  −20: 39 / 39. Ingen skillnad: vanillas occlusion-graf stannar redan vid det massiva bandet. Bara med kameran **inne i**
  berget (spectator på −100) blev det 993 / 2002. Mixinen gjorde dessutom fel när spelaren grävt ett schakt genom bandet: då
  syntes himlen (och solen) i stället för världen ovanför. Därför togs den bort; FPS var låst och gick inte att jämföra.

Bilder: `deep3shots/r1` och `r2` i sessionens scratchpad (bandet, salarna, fästningen, bastionen, lavahavet), snitt med
`/deepslice` i `deep2/slices_e.png`.

Öppet: de sällsyntaste ådrorna i bandet (fas 2), musik, ghasts i de låga
salarna (vanillas spawns följer med biomerna, inte provat i lek). Sammanslagning med fas 3: `gen_deep.py` läser
`noise_settings/overworld.json` och `final_density.json` som `gen_terrain.py` skrivit och lappar bara det djupet behöver
(höjd, router depth/temperature/vegetation, aquifer, botten-sliden som söks upp i trädet), så landmärkestermer behålls.

---

## Ordning och storlek
1. Fas 1 facklor/luft: liten, en worktree.
2. Fas 2 ådror: medel, kan köras parallellt med fas 1.
3. Fas 3 grottinnehåll: medel–stor, i vågor med granskning.
4. Fas 4 väsen: medel per väsen.
5. **Spike för fas 5–6** i en worktree med en ny testvärld: djupare värld, aquifer-lavan, biomväxlingen, retrogen och
   prestanda. Sedan beslut.
6. Fas 5 + 6: stor.
7. Fas 7: liten–medel, men bara meningsfull efter fas 6.

## Beslut (2026-11-30)
- Underjorden **ersätter** Nether-dimensionen: portaler stängs av, och Fortress/Bastion flyttar ned.
- Gamla chunks i AmandaTest: **retrogen provas i spiken**. Om det inte går blir det (a), inget djup under gammal mark.
- Facklor: tunn luft från **y 0**, dålig luft från **−30** (som i fas 1).
- Deep Rock kräver en **Iron**-pickaxe.
- En Torch i handen under y 0 **brinner ner till en Unlit Torch** och kan tändas igen.
- Alla föreslagna väsen ska med: Cave Cricket, Olm, Bergsrå, Dvärgar, Muspelsväsen och Surt.
- Världen ska ned till **y −256**.
- Fas 1 och fas 2 byggs först, **parallellt** i varsin worktree.
- Fas 2, ådror: **Tin, Galena, koppar, järn, guld och kol** (kolet som platta flötser). Ädelstenarna får inga ådror.
- Tallow Lamp är **permanent**, har en mätare och fylls på med Tallow eller annat fett.
- Dålig luft påverkar mer än ljuset: **Campfires och eldar slocknar**, och spelaren **tröttnar** av att vara länge
  under −30 (mining fatigue och kortare andning efter spring).
- En Torch i handen räcker **3 min** i tunn luft och **45 s** i dålig luft.
- Den dåliga luften slutar vid det gamla bedrock-golvet: **i Underjorden (under −80) fungerar facklor, eldar och
  andningen som vanligt igen**. Luftzonerna blir alltså: bra ovanför y 0, tunn y 0 till −30, dålig −30 till −80 (genom
  Deep Rock), och bra igen under −80.

- Värme (v0.296.1): Deep Rock-bandet blir gradvis varmare nedåt, från grottkylan vid −56 till Underjordens hetta (lika varmt som Nether) vid −80.
