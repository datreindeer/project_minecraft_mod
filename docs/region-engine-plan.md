# Plan: regionmotorn, en naturlig värld med mycket större biomer (2026-12-03)

> Status: fas 0–4 byggda och fas 5 till största delen, i main från v0.329.0. Ersätter nivå C ("floder med riktigt fall") och fas 3–4 i `docs/terrain-v2-plan.md`, och
> bygger vidare på `docs/terrain-plan.md` och `gen_terrain.py`. Gamla världar behöver inte fungera: allt görs för en ny värld.

Önskemålet: terräng som påminner om TerraForged/ReTerraForged, alltså naturlig och realistisk, med **mycket större
biomer** (4× Large Biomes) och med världens spawn **mitt i en Deciduous Forest**.

## Utgångsläge

- Terrängformen är vanillas noise router, men `gen_terrain.py` har skrivit om `offset`, `factor`, `jaggedness`,
  `final_density` och `preliminary_surface_level` och lagt till `mechanical:flatness`. Toppar når y 280–295, dalarna har
  plana bottnar och slätterna är platta.
- Biomerna placeras av vanillas `MultiNoiseBiomeSource` från fem klimatvärden: temperature, vegetation (fukt),
  continentalness, erosion och weirdness (ridges). Moddens biomer delar vanillas platser
  (`ModBiomes.SURFACE`, `OverworldBiomeBuilderMixin`).
- Klimatbruset har vanillas skala (`base_octave` temperature -10, vegetation -8, continentalness -9, erosion -9,
  ridge -7). Large Biomes är bara två steg lägre, och den världstypen **använder inte alls vår terräng**
  (`overworld_large_biomes/*` skrivs aldrig om).
- **Deciduous Forest** har en smal plats i klimatet: tempererat band (temperature -0,15–0,2), fukt 0–0,1, på Forests
  platser. Med vanillas brus är det slumpen som avgör hur nära 0,0 den hamnar.
- Floderna ligger alltid i havets nivå där ridges går nära 0 ("valley"). Bergen är fläckar av låg erosion, inte kedjor.

## Hur TerraForged gör, och vad vi tar

| TerraForged | Hos oss |
|---|---|
| En egen chunkgenerator med egen höjdkarta | **Nej.** Vi behåller vanillas router, så att grottor, akviferer, malmådror, strukturer och biomkällan fungerar som förut. Vi byter bara det som går in i routern, som ReTerraForged. |
| Kontinenter och hav i stor skala | Ja, ur regionkartan. |
| Bergskedjor med erosion | Ja: kedjor som linjer och en erosionssimulering med droppar på kartan. |
| Floder från berg till hav, sjöar | Ja, planerade i kartan, i platta steg med fall emellan. |
| Klimat som följer geografin | Ja: höjd, avstånd till kusten och regnskugga. |
| GUI med förinställningar | Nej. Talen ligger i en Java-klass och i `gen_terrain.py`. |

## Grunden: regionkartan

En ny klass, `worldgen/region/RegionMap`, räknar en grov karta för en **region** på 2048 × 2048 block, med en punkt
var 4:e block (512 × 512 celler). Kartan är:
- **deterministisk:** samma seed och region ger samma karta, oavsett vilken chunk som efterfrågas först;
- **cachad:** en LRU-cache i minnet med ungefär 16 regioner. Kartorna sparas inte på disk i början, eftersom de alltid
  går att räkna om.
- **sömlös:** en region räknas med en marginal på 256 block in i grannregionerna, och kanterna blandas, så att floder
  och kedjor fortsätter över gränsen. Bergskedjor och flodnät som är större än en region läggs ut på en ännu grövre
  **världskarta** (en punkt per 64 block), som regionerna läser.

Varje cell innehåller: höjd, kontinent (0 = djuphav, 1 = långt inne i landet), bergighet, flodavstånd och flodnivå,
temperatur och fukt.

**Sampling in i världen:** egna `DensityFunction`-typer (kodekar registrerade i NeoForge), till exempel
`mechanical:region` med fältet `"field": "height" | "continent" | "mountain" | "river" | "temperature" | "humidity"`.
De interpolerar bilinjärt mellan cellerna. `gen_terrain.py` kopplar in dem i `noise_settings/overworld.json` i stället
för vanillas klimatbrus.

**Största risken: hastigheten.** En region räknas en gång (målet är under 1 s med erosionen), men den första chunken i
en ny region får vänta. Det mäts i fas 0 innan något annat byggs. Om det är för långsamt: räkna grannregionerna i
förväg på en egen tråd när en spelare närmar sig (som `RoadPrewarm`), eller förenkla erosionen.

## 1. Kontinenter och hav

- En världskarta med warpat brus i mycket stor skala ger kontinenter på tiotals kilometer, stora hav, halvöar, öar och
  skärgårdar.
- Kusterna får detaljer på regionkartan: fjordar där bergskedjor möter havet, flacka stränder och deltan där floder
  mynnar.
- Continentalness i routern kommer från kartan, så att alla moddens kontroller av kust och inland (`Areas`, `Landmass`,
  `ScorchedBarrens`, strukturer) fortsätter läsa samma värde.

## 2. Bergskedjor och erosion

- **Kedjor som linjer:** på världskartan dras kedjor som slingrande linjer, längs gränser mellan "plattor" (Voronoi-celler
  med warpade kanter). Höjden avtar från kedjans ås, och kedjan får pass och sadlar på några ställen. Högsta topparna
  stannar på y 280–295, som i dag.
- **Erosion:** droppar simuleras på regionkartan. Varje droppe rinner nedför, tar med sig material där den rinner fort
  och lägger av det där den saktar in. Resultatet blir V-dalar i bergen, skarpa åsar, rasbranter och mjuka slätter av
  sediment vid foten. Ungefär 50 000–150 000 droppar per region, vilket justeras efter mätningen i fas 0.
- **I routern:** kartans höjd blir `offset`. Kartans bergighet styr `factor` och `jaggedness`, så att 3D-bruset bara
  ger klippor och överhäng där det är bergigt. Weirdness/ridges finns kvar för biomvalet, men räknas från kartan.
- Det som `gen_terrain.py` gör i dag med platta slätter, platåer och dalbottnar flyttas in i samma modell, så att det
  finns ett sätt att bygga terrängen och inte två.

## 3. Floder och sjöar

- **Flodnätet** räknas på regionkartan efter erosionen: flödet samlas nedför, och där det blir tillräckligt stort börjar
  en bäck. Bäckar går ihop till floder som slutar i havet eller i en sjö.
- **Platta steg:** varje flod delas i sträckor med samma vattennivå. Mellan sträckorna blir det fors, fall eller en
  trappa av pooler. Vatten ligger alltså aldrig på en lutning, och inget kan rinna ut eller hänga i luften, eftersom
  fåran och bankarna skärs ut i `final_density` innan något placeras.
- **Vattnet** placeras av en feature som läser flodnivån ur kartan, och en gametest kontrollerar att inget vatten
  läcker eller hänger på tre seeds.
- **Formen** från nivå A i `terrain-v2-plan.md` tas med: flacka stränder och översvämningsäng i låglandet, grusbank i
  innerkurvan, brink i ytterkurvan, klippväggar i bergsdalar och delta vid mynningen.
- **Sjöar** i sänkor som kartan inte kan dränera, och dödisgölar i Glacial Moraine.

## 4. Klimat och biomer

- **Temperatur:** ett mycket storskaligt brus (zoner på tiotals km) minus en sänkning med höjden. Därför blir det snö
  på höga berg även i tempererat land.
- **Inga breddgrader:** zonerna är slumpade, så det är lika långt till snö och öken åt alla håll.
- **Fukt:** avtar med avståndet till havet, ökar längs floder och sjöar och sjunker kraftigt bakom bergskedjor
  (regnskugga, med vinden från ett håll per region). Öknar, Gypsum Flats och Mammoth Steppe hamnar i inlandet bakom
  bergen. Willow Fen, Reed Delta och Peat Bog hamnar vid mynningar och i sänkor.
- **Storlek: Ändrat i v0.499.0:** klimatfälten gjordes cirka tre gånger tätare (var 4× Large Biomes, 5–10 km), se `WorldShape.TEMPERATURE_SIZE`. Biomkartan
  (`BiomeMap`) ska visa det: medelstorlek per biom och avståndet till närmaste av varje biom från 0,0.
- **Biomplatserna** i `ModBiomes.SURFACE` och `OverworldBiomeBuilderMixin` ändras inte i början. Klimatvärdena kommer
  bara från en ny källa. Smala platser, som Deciduous Forest och Soapstone Valley, kan behöva breddas när fördelningen
  syns.
- Övergångarna blir långa av sig själva. Den nuvarande blandningen av kanter (`gen_blend_edges.py`) ligger kvar.

## 5. Spawn mitt i en Deciduous Forest

- **Klimatet tvingas runt 0,0:** inom en radie på cirka 1 500 block blandas temperatur, fukt, continentalness och
  erosion mjukt mot Deciduous Forests mittpunkt (inland, flackt till lätt kuperat, inga berg). Det blir alltid en stor
  lövskog mitt i världen, utan någon sökning.
- `spawn_target` i `noise_settings` sätts till samma klimatpunkt, så att vanillas spawnsökning stannar där.
- `SpawnMonument` byggs som i dag nära spawnen, på torr och flack mark. Glänta i skogen, inte på en kulle.
- Kontroll: ett test som skapar världar med flera seeds, kollar att biomen vid spawnen är Deciduous Forest och att
  skogen når minst 500 block åt alla håll.

## Vad som påverkas

Det här läser klimat eller terräng och måste kontrolleras eller räknas om:

| Del | Vad som kan hända |
|---|---|
| `ScorchedBarrens` (bortom 2 500 block, cirka 0,2 %) | Fläckarna blir färre och större. Gränsen räknas om. |
| `DawnStones`, `EmberVent`, `Fulgurite`, `MeteorCrater` | Söker toppar och mark. Täthet och spacing mäts om. |
| `ElkwightRuins`, `TribeVillageStructure`, `MedievalTownStructure`, `AncientOakStructure`, `Waystones` | Behöver flack mark och vissa biomer. Antalet räknas före och efter, och `frequency` justeras. |
| `RoadNetwork`, `RoadPlanner`, `Trails`, `BridgeSites`, `SurfaceGrid` | Vägnätet kan läsa regionkartan direkt i stället för att sampla bruset. Det blir fler och längre broar över riktiga floder. |
| `Areas`, `Landmass` (öar och regioner, v0.325.0) | Läser continentalness: större kontinenter ger färre men större öar. |
| `Territory`, `BurntForest` | Läser biomer och klimat. |
| `TerrainMap`, `BiomeMap` | Får lager för regionkartan: höjd, floder och klimat. |
| `gen_terrain.py` | Skriver routern med de nya funktionerna. Splinerna för offset och factor ersätts. |
| Gametester (`ElkwightWorldTest`, `DawnStonesTest`, `RoadGenTest` och fler) | Gränser och positioner uppdateras. |

Det som **inte** ändras: grottor, Deep, malmådror, akviferer, Rift och allt under ungefär y 0.

## Faser

| Fas | Innehåll | Klart när |
|---|---|---|
| **0** | `RegionMap` med världskarta, kontinenter och en första erosion, utan att kopplas in i världen. Mätning av hastigheten och bilder av kartan (höjd med skuggad relief). | Du har sett kartbilderna, och en region räknas tillräckligt snabbt. |
| **1** | Kontinenter och klimat i routern: större biomer (4× Large) och klimat som följer höjd och kust. Höjden är fortfarande vår nuvarande. | Biomkartor på tre seeds, mätta biomstorlekar, bilder från luften. |
| **2** | Spawn: lövskogen runt 0,0, `spawn_target` och monumentet i en glänta. | Spawntestet går igenom på flera seeds, och du har bilder. |
| **3** | Bergskedjor och erosion som terrängens höjd. | Före- och efterbilder, höjdstatistik (toppar 280–295 kvar), inga problem under jord. |
| **4** | Floder och sjöar i platta steg med fall och forsar, och flodernas form. | Inget vatten läcker eller hänger på tre seeds. Bilder i lågland, bergsdal och vid mynningen. |
| **5** | Strukturer, vägar, öar och tester räknas om (tabellen ovan). | Hela gametest-sviten går igenom, och antal strukturer och vägar är mätta. |
| **6** | Finputs efter bilder: biomgränser, smala biomer breddas, kustdetaljer. | Du har godkänt bilderna. |

Allt byggs i en worktree och testas i dess `run/` (aldrig i main `run/`). Det slås ihop när fas 0–5 är klara, så att
världen skapas en gång med den färdiga motorn.

### Status (worktree `mm_wt/region`)

- **Fas 0–2 byggda:** `worldgen/region/` (`WorldShape`, `Erosion`, `RegionMap`, `RegionEngine`, `RouterValues`,
  `RegionDensity`). `gen_terrain.py` låter routerns offset, factor, jaggedness och klimat läsa `mechanical:region`.
  `gen_deep.py` kopierar `overworld.json` till `large_biomes.json`. Spawn hamnar i Deciduous Forest (seed 12345: 0,82,0).
- **Fas 3 byggd:** kedjor med kam och utlöpare, droppar-erosion, platåer och kullar.
- **Fas 4 byggd:** `RiverNetwork` (D8 på 64-blocksceller, källor i höjd och väta, storlek = antal källor uppströms,
  vattennivå i hela block från havet och uppåt, sjöar där vattnet inte kommer vidare), `RegionRivers` (meandrar, dalen i
  rutnätet före erosionen, fåran i full upplösning) och `worldgen/RiverWater` (fyller fåran i steget lakes, med botten av
  sand, grus och lera).
- **Flodmodellen (efter bilderna):** vattennivån i en cell är den lägsta marken flodsträckan passerat sedan källan
  (minus 2), så den stiger aldrig nedströms och dalen skärs genom puckel i stället för att dämma. Erosionen får inte
  gräva dalbotten under vattnet. Ute i havet görs inga bankar, och mynningen ligger på y 62 (Minecrafts havsyta).
  `RiverWater` bygger inga väggar: en kolumns vatten slutar vid den verkliga marken hos torra grannar, och vid ett hål
  rinner vattnet ner i det.
- **Fas 5 (delvis):** strukturtätheten mätt och omkalibrerad (ancient_oak, dawn_stones, ember_vent), slätt land vid
  kusten så att stränder blir till, vägkorsningar med jitter och en "snårkostnad" så att vägarna inte går i rutnät, och
  vägar bygger bro över floder i stället för att gå genom dem. Kvar: Scorched Barrens/Elkwight-kontrollen.
- **Kvar till fas 6:** regioner räknas i förväg i bakgrunden (i dag kan chunkbygget stanna några sekunder när en spelare
  når en ny region), och finputs efter bilder.
- **Verktyg:** `RegionPreview` (fristående karta), `RegionCheck` (`regioncheck.flag`, runServer), BiomeMap-läget
  `structures` (`StructureCount`).

## Beslut (användaren, 2026-12-03)

1. **Spawnbiom:** Deciduous Forest.
2. **Biomstorlek:** 4× Large Biomes (regioner på 5–10 km).
3. **Omfattning:** hela regionmotorn: kontinenter, klimat, bergskedjor, erosion och floder.
4. **Gamla världar** behöver inte fungera.
5. **Världen är oändlig**, utan kant och utan ring av hav.
6. **Klimatet** kommer i slumpade zoner utan riktning (inga breddgrader).
7. **Mest land:** ungefär 35 % hav. Kontinenter på tiotals km med inlandshav, sjöar och skärgårdar.
8. **Berg:** få men enorma. Kedjor på 10–30 km med toppar på y 280–295, pass och dalar, och stora slätter och kullar
   mellan kedjorna.
9. **Vatten på land:** ett rikt nät. En flod, bäckar och sjöar inom ett par km nästan överallt utom i ökenland.
10. **Variation inuti biomerna:** gläntor i skogen, dungar på slätten, kärr i sänkor och kala toppar. Det görs med ett
    klimatbrus i mellanskala (några hundra block) ovanpå de stora zonerna och med dekoration som läser kartan (sänka,
    flodnära, topp).
11. **Strukturer** ska vara lika täta per km² som i dag, men placeras naturligt: i dalar, vid floder och på kusten.
12. **Hastighet:** kvaliteten går först. Erosionen behålls, och regioner räknas i förväg på en egen tråd när spelare
    närmar sig. Den första chunken i en ny region får dröja lite.
13. **Världstyp:** en ny värld skapas som **Default**. Large Biomes pekas om till samma motor
    (`noise_settings/large_biomes.json` får samma router), så att valet inte spelar någon roll.

## Öppna frågor

- Vindriktning för regnskugga: Claude väljer en riktning per region ur världskartan, som går att ändra efter bilderna.
