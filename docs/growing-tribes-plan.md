# Växande stammar 2.0 (TODO BIG #8)

Status: **godkänd 2026-11-30. Fas 1 klar (v0.251.0), fas 2 klar (v0.252.0), fas 3 klar (v0.255.0), fas 4 klar (v0.256.0), fas 5 klar med markutjämning (v0.257.0), fas 6 klar plus stammarnas inriktning (v0.258.0), fas 7 klar (v0.259.0), fas 8 klar (v0.268.0), fas 9 klar (v0.269.0), fas 10 klar (v0.272.0), fas 11 klar (v0.298.0), fas 12 klar (v0.298.0). Alla faser klara.** Frågorna besvarades 2026-11-30 (se längst ned). Värden märkta *(förslag)* är mina, inte bestämda.

## Mål
Grannlägren ska leva som riktiga byar. De samlar riktiga saker och lägger dem i ett lager, bryter block som en spelare, röjer innan de bygger och växer med familjer och barn. Efter palissaden växer de vidare till en större by med Fire Pit, en yttre mur och facklor. Spelaren kan följa alla stammar på webbsidan och hyra en Hunter vid hög relation.

## Så fungerar det idag
- **Två sorters byar.** Worldgen-byar (`TribeVillageStructure`, `TribeCamp`) växer aldrig och ändras bara när stammen går upp en ålder (`AgeRebuild`). Grannläger som band bygger vid spelarens läger (`people/Settlements`, data i `Neighbours`) växer i steg 1–3: brasa och tält, sedan racks, barrel och woodpile, sedan palissad (`PALISADE_R=10`).
- **Resurser** är tre räknare, `stock[WOOD, STONE, HIDES]`. Inga föremål och inget lager. En NPC bär inget, bara flaggan `carryingWood`.
- **Ett nytt steg börjar** så fort räknarna räcker till hela steget. Mat, tid och antal invånare spelar ingen roll.
- **Byggandet:** en byggare svingar i 30 ticks, och sedan dyker blocket upp direkt. Ingenting röjs. En plats som är upptagen hoppas över, så palissaden kan få hål.
- **Bryta block:** ingen NPC bryter som en spelare, och inget droppas. Woodcutter fäller träd med spelarnas `TreeFelling.fell`, men den fallna stocken försvinner hel (`FelledLogEntity.removeAt`). Vägbyggare tar bort träd direkt (`RoadBuilding.treeOf`).
- **Folk:** worldgen-byar har 10–12 personer, och grannläger får 2 nya vid steg 2 och 3. Döda ersätts aldrig. Det finns inga barn, familjer eller hem. Alla sover på en straw bed vid brasan (`CampLife`).
- **Caravans** får en ny påhittad stam varje gång. Stammar skickar inga egna. Relationer mellan stammar saknas, och det beslutet togs i living-world-plan (B2).
- **Rykte:** inget händer vid 75. Det finns ingen kod för att hyra någon. Coins används redan som betalning (`RoadBuilding`, `CaravanTrade`).
- **Webbsidan** (`dashboard/`) har en flik Tribes, men den visar bara spelarstammar. NPC-stammar syns bara på kartan.
- **Finns och kan återanvändas:** `FirePitBlock`, `unlit_torch` (facklor slocknar redan), `TreeFelling`/`FelledLogEntity` (spelare hugger stocken bit för bit), `TrampledPaths`, `Coins`, `TribeDialog`, `Calendar` (30 dagar per månad).

## Delarna

### A. Inventory och lager
- Varje NPC får ett eget litet inventory med 9 platser. Det den bryter, plockar eller fångar hamnar där. Ett fullt inventory, eller kvällen, gör att den går till lagret och lämnar allt.
- **Warehouse:** stammens lager blir riktiga föremål i stället för tre räknare. Det syns i byn som en lagerhydda med kistor och högar av stockar, sten och hides, och högarna växer med lagret. Att ta ur lagret räknas som stöld (`CampFireTheft` finns).
- Att bygga kostar riktiga föremål ur lagret. En byggare hämtar det den behöver och bär det till bygget. Saknas något sätter stammen någon att skaffa det: hugga, hämta sten eller jaga.
- **Utan spelare i närheten:** när byn inte är laddad räknas inkomsten fram som idag, men i föremål. Annars skulle ingen by växa när spelaren är borta.
- Gamla grannläger flyttas inte över. De fortsätter som idag (se "Bara nya byar").

### B. Bryta block som en spelare
- En gemensam hjälpare för alla NPC:er. Tiden räknas med spelarens formel, från blockets hårdhet och verktyget i handen. Sprickorna syns (`destroyBlockProgress`), och blocket droppar som när en spelare bryter det. NPC:n går fram och plockar upp det, och sakerna hamnar i dess inventory.
- **Träd:** Woodcutter fäller med `TreeFelling.fell` som idag. Sedan hugger den upp den fallna stocken bit för bit, som en spelare gör, och plockar upp stockarna. Löv bryts eller faller som för spelaren.
- Verktyg: NPC:er håller verktyg efter stammens ålder, till exempel flint axe i stenåldern och bronze axe i bronsåldern.
- Kräver `mobGriefing`, som idag.

### C. Röja innan de bygger, och en hel palissad
- Varje bygge (hus, mur, väg) får först en röjning. Allt som står i vägen bryts med B, träd fälls, och marken jämnas till så att bygget står plant. Hålen fylls med jord eller sten ur lagret.
- **Palissaden är klar först när hela ringen är sluten.** Står ett träd eller ett block i vägen huggs det bort.
- **Spelarens block rörs aldrig.** Samma regel som `AgeRebuild` har. Står ett spelarblock i ringen blir det en lucka, och stammens Elder säger till spelaren. Luckan stängs när blocket är borta. Palissaden räknas som klar trots luckor som bara beror på spelarblock, så att en spelare inte kan låsa stammen.

### D. Mat
- Mat blir en resurs i lagret: kött från jakten, fisk (FishGoal ger en riktig fångst), bär och svamp (GatherGoal ger riktiga föremål) och senare skörd.
- Varje invånare äter varje dag *(förslag: 1 portion)*. Om maten tar slut växer stammen inte, och efter några dagar flyttar folk därifrån.
- **För att gå upp ett steg** krävs material för hela steget och ett matförråd på 5 dagars mat per invånare.
- Hänger ihop med planen "NPC-stammar samlar förråd inför vintern" i seasons-and-tribes.md, som kan byggas här.

### E. Familjer, hem och barn
- Vuxna bildar par, och varje par blir en familj som behöver **ett eget hem**: ett tält, en hydda eller senare ett hus. En familj utan hem gör att stammen bygger ett nytt.
- **Barn** föds när familjen har ett hem och stammen har mat över *(förslag: högst 1 barn per familj och månad)*. Barn är små, springer och leker, och följer en förälder. De blir vuxna efter 2 månader (60 dagar) och får då en roll efter vad stammen behöver.
- **De sover i sina hem** i stället för på straw beds vid brasan. Vakterna håller vakt som idag. Gamla byar utan hem fortsätter som idag tills de har byggt hem.
- Folkmängden begränsas av antalet hem och av maten. Döda kan ersättas av barn som växer upp.
- **Barn kan dö som vuxna,** av monster, spelare och olyckor. Vuxna i närheten försvarar dem och flyr med dem. Att skada ett barn sänker ryktet kraftigt *(förslag: -30 per slag)*, och att döda ett gör stammen fientlig för alltid, som när en vuxen dödas (-60).

### F. Steg 4: den större byn
- När palissaden är klar och lagret räcker börjar stammen **planera en större by**. Det är ett stort steg som tar 1–2 månader i spelets kalender (`Calendar`), alltså 30–60 Minecraft-dagar.
- **Campfire byts mot Fire Pit.** Det blir en NPC-variant av `FirePitBlock`, så att den inte blir centrum för en spelarstam.
- **En yttre mur** byggs några block utanför palissaden *(förslag: radie 18–20)*. Den är grövre: kraftiga stockar på en grund av sten, med en port.
- **Marken växer med varje steg.** Stammens mark i `Lands` och på kartan följer muren.
- **Facklor** sätts längs muren och vid porten. En fackla som har slocknat (`unlit_torch`) tänds igen av en NPC.
- Fler hem, ett större lager och platser för hantverk.
- **Utseendet provbyggs först.** Bilder av mur, port, hus och Fire Pit godkänns innan steget byggs ut.

### G. Vägbyggare i två roller
- Den ena går först och röjer marken: gräs, blommor, småstenar och träd (B och C). Det den hugger hamnar i inventory.
- Den andra går efter och lägger vägen (`RoadBuilding.buildCell`).
- Vägarna ser ut som idag, alltså nedtrampad mark.

### H. Fler traders och egna caravans
- Antalet traders växer med folkmängden *(förslag: 1 per 6 invånare, högst 3)*.
- **Egna caravans:** ibland skickar en stam en caravan med varor ur sitt lager till en vänlig granne. Det är samma caravan som idag (`Caravans`, `CaravanGoal`), men med stammens eget namn och färg.
- **Grannar** är både spelare (spelarläger och spelarstammar med bra rykte) och andra NPC-stammar som stammen är vän med (se K). Hos en NPC-stam byter caravanen varor: båda lagren ändras.

### K. Relationer mellan NPC-stammar
Det här ersätter beslutet B2 i living-world-plan ("inga relationer mellan NPC-stammar").
- Varje par av stammar inom *(förslag)* 400 block har en relation, -100..100. Startvärdet följer temperamenten *(förslag: två fredliga stammar börjar på 20, en krigisk och en fredlig på -10)*.
- Besök (stammarnas errands finns redan), caravans och handel höjer relationen. Ingenting sänker den än.
- Från *(förslag)* 30 och uppåt räknas de som vänner och skickar caravans till varandra.
- Relationerna syns på webbsidan (J).
- Inga krig och inga räder mellan stammar. Det kan komma senare.

### I. Hyra en Hunter (rykte 75+)
- Vid 75 eller högre kan man be Elder om en Hunter, via `TribeDialog`. Han kostar 2 silver coins per dag.
- Han följer med, jagar och slåss med båge, och teleporterar ikapp om han hamnar långt efter, som ett husdjur. Viltet han fäller blir ditt.
- När dagen är slut frågar han om han ska gå hem eller om du vill betala för en dag till. Om han går hem vandrar han till byn.
- *(Förslag:)* Om han dör förlorar du inget rykte, om det inte var du som dödade honom. Byn får en ny Hunter med tiden (E).
- En Hunter åt gången per spelare.

### J. Webbsidan: alla NPC-stammar
- En ny endpoint `/api/npc-tribes` och en flik **NPC Tribes** med sökning.
- Per stam visas namn, färg, sort (worldgen-by, läger eller grannläger), ålder, steg, ledare, antal invånare (vuxna och barn), resurser och mat, position och rykte hos varje spelarstam.
- Ett klick på en stam visar den på kartan.

### L. Worldgen-byar och worldgen-läger växer också
- **Tribe Villages** (`TribeVillageStructure`) har redan en palissad (radie 21), många hem och 10–12 invånare. De går in i systemet som om steg 3 vore klart: de får lager, mat, familjer och barn, och kan sedan gå till steg 4 med en yttre mur utanför sin palissad.
- **Tribe Camps** (`TribeCamp`, 3–5 personer) går in som steg 1 och växer som ett grannläger.
- Hunting Bands och Fishing Camps växer inte. De är på väg någonstans.
- **Åldrar:** `AgeRebuild` bygger om en by när stammen går upp en ålder. Det måste fungera ihop med det som stammen själv har byggt. Byggen från steg 4 och nya hem ska följa med, eller byggas om i den nya åldern.
### Bara nya byar
- Bara byar och läger som skapas efter uppdateringen får det nya systemet. Det gäller nya grannläger och nya worldgen-byar och worldgen-läger i nygenererad mark.
- Allt som redan finns i AmandaTest fortsätter som idag. Ingenting flyttas över eller byggs om.
- En ny by märks med en version i sin sparade data. En by utan den versionen sköts av den gamla koden.

## Faser
Varje fas går att spela och släppa för sig. Ordningen följer vad som bygger på vad.

1. **Webbsidan (J).** Liten och fristående. Den hjälper också att se att resten fungerar.
2. **Inventory och warehouse (A).** Grunden för allt annat. Gamla läger fortsätter som idag.
3. **Bryta som en spelare (B).** Woodcutter, stenhämtare och plockare går över till hjälparen.
4. **Röjning och hel palissad (C).**
5. **Mat (D).**
6. **Familjer, hem och barn (E).** En ny modell för barn, och sömn i hemmen.
7. **Vägbyggare i två roller (G).**
8. **Steg 4, den större byn (F).** Provbyggen godkänns först.
9. **Worldgen-byar och worldgen-läger går in i systemet (L).**
10. **Relationer mellan NPC-stammar (K).**
11. **Traders och caravans (H).**
12. **Hyra en Hunter (I).**

Varje fas får också advancements, uppdaterad registry och ages-docs (stenålderns avsnitt "Besökande stammar och grannläger"), gametester och en bild på det som syns.

## Risker
- **Prestanda.** Verklig brytning, droppade föremål och upplockning för många NPC:er kan bli tungt. Bara laddade byar gör det på riktigt. Resten räknas fram.
- **Spelarens bygge.** Röjningen får aldrig röra spelarens block. Det testas särskilt.
- **Gamla byar** sköts vidare av den gamla koden. Den får inte gå sönder när den nya byggs bredvid.
- **Worldgen-byar och `AgeRebuild`:** en åldersombyggnad får inte riva det stammen själv har byggt.
- **`mobGriefing` av:** då kan byarna inte bryta något. *(Förslag:)* de växer då som idag, utan röjning.

## Utanför planen (om inget annat sägs)
- Hunting Bands och Fishing Camps växer inte.
- Inga krig eller räder mellan NPC-stammar.
- Inga steg efter steg 4.

## Beslut (2026-11-30)
1. **Både grannläger och worldgen-byar/läger växer** (del L).
2. **Steg 4 tar 1–2 månader i spelets kalender,** alltså 30–60 Minecraft-dagar.
3. **Ett spelarblock i palissaden** ger en lucka, och Elder säger till.
4. **Caravans åker också till NPC-stammar.** Det kräver relationer mellan stammar (del K) och ersätter B2.
5. **Siffrorna gäller som start:** 9 platser i inventory, 5 dagars mat per invånare, barn vuxna efter 60 dagar och en Hunter för 2 silver per dag.
6. **Barn kan dö som vuxna.** Att skada eller döda ett barn kostar mycket rykte.
7. **Bara nya byar får systemet.** Befintliga byar och läger fortsätter som idag och flyttas inte över.

## Kvar att godkänna
- Hela planen, innan fas 1 börjar.
- Bilder av provbyggen till steg 4 (fas 8).
- Förslagen som fortfarande är märkta *(förslag)*: relationernas avstånd och startvärden, -30 för att slå ett barn, och 1 trader per 6 invånare.

## Houses reworked (v0.397.0, StageFour.house, camp stage 4)

Prototype of Stone Age houses that look hand-built, using only existing blocks (no new registry entries):
- Same 9 x 7 plan, door and furnishing spots, but a low silhouette: walls are two courses (was three), the roof is stepped Reed Thatch stairs (the spruce house: Turf stairs patched with thatch) that comes down to an eave of slabs one block outside the wall, ragged (gaps, odd stairs, hash-varied). Ridge is a thatch block with a Turf Slab cap.
- Walls are lashed-pole: upright log posts every few blocks, between them Wattle and Daub with Packed Mud patches (hash-mixed; Framed Wattle and Daub was tried and reads as half-timbered windows, so not used), on a footing of field stone laid unevenly (stone in about 3 of 5 base blocks, a few at the second course).
- Gables: ridge pole end sticks out under the overhang with a thin fence-pole cross over it (full-log cross poles and rafter ends were tried and look like chunky ears). No jetties, dormers, chimney, glass, planks or door.
- Doorway: a low gap between two posts under a lintel pole (no door; a hide flap block is not built yet).
- Smoke hole: the ridge is open over the hearth, Soot (stage 3) on the roof underside round it, hearth ringed with field stone in the floor.
Open: a hide flap for the doorway, the village longhouse and round hut (TribeVillageStructure) still use the old look.

### Houses, second pass (v0.398.0)
- Long walls are one course; the roof starts on them and the eave is a straight row of slabs resting on the ground (no isolated hanging slabs; the ground under is filled). Stairs step up F+1..F+3 to a ridge block with a cap; the gable ends are hipped one step lower.
- One material per house: oak house reed thatch with a turf-slab cap, spruce house turf stairs with a thatch cap. No custom turf edge blocks were added: the turf stairs show grass top and dirt side, which still reads as a grassy stepped pyramid. A proper sod-roof model is the next step if wanted.
- Doorway: a Hide Canvas block rolled up over the opening between two posts. Soot patch (stages 1-3) over the hearth, ridge and inner slopes.

### Houses, third pass (v0.399.0): sod roof, hide flap, village houses
- New blocks: **Turf Roof** (`EarthBlocks.TURF_ROOF`, a `BarkRoofBlock`, textures `sod_top`/`sod_under` from `gen_earth.py`: thin cut-sod slopes with a dark earth seam along each row, 3 Turf in a step -> 4) and **Hide Flap** (`People.HIDE_FLAP`, `HideFlapBlock`, models/recipe in `gen_tribes2.py`: a thin hide drape with no collision, an upper half hanging from a pole and a lower half with a ragged edge, 2 Hide Canvas -> 2). Registry notes added (sv/en); `registry.html` regenerated.
- Camp house (`StageFour.house`): the spruce house has the sod roof (mud-brick steps close the gable edge, no hipped overhang since a thin slope looks like loose poles end-on); the oak house keeps stepped thatch. The eave is deliberate: the back run starts late at the far end and runs on past the gable at the door end, a stretch of the front eave is a stair thick (a patch). The ridge pole runs out past each gable with one thin upright pole on its end (fence posts side by side read as horns again, and a true X cannot be built from blocks without floating pieces). Hide Flap in the doorway under a pole; bigger soot patch.
- Village (`TribeVillageStructure`): in the temperate and cold styles the bark roof is now thatch (Reed Thatch Roof) or, for wary tribes and in the cold, sod (Turf Roof); the longhouse and the round hut get an uneven field-stone footing, wattle-and-daub/packed-mud mix in daub walls and gables, a Hide Flap in the door, a lit hearth ringed with stone and soot on the roof underside, and an open smoke hole (longhouse ridge gap, round hut peak; raiders keep their log and pole). The warm mud longhouse gets footing, hide flap, hearth, smoke hole and soot. Age steps and climate variants are unchanged. Settlements.cost knows the new blocks.
- Shots: `StageFourShots`, flag line 2 `village` builds real `TribeVillageStructure.plan` villages (thatch, sod, mud) in a flat world and shoots longhouse and hut (corner, door, raised roof, inside); `house` is the camp house only. Images in `docs/samples/house/` and `docs/samples/village/`.

### Fixes (v0.407.0): ridge cap, sod tint
- Village longhouse: the dark log row on the ridge is gone; a low cap of Reed Thatch Slab (Turf Slab for sod, wary and cold houses) sits on the ridge instead, and the ridge pole shows only as its two ends past the gables. The smoke hole stays.
- Turf Roof is tinted by biome and season like grass (`SeasonalFoliage` grass tint). The slope tops use the grey texture `sod_grass` with `tintindex` 0; the earth edge strips and the underside are not tinted. The item is tinted like Turf.

### Unique names, fewer tribes (v0.410.0)
- Every NPC tribe has its own name, unique in the world: a two-part compound ("Ashmere Tribe", 50 x 36 parts) drawn from the tribe id, rerolled on a clash and saved in the overworld (`TribeNames`, saved data `mechanical:tribe_names`). The old name was one of 20 totem animals, so many tribes shared it. Old worlds: tribes get new names; people's nametags are rebuilt on load. Gametest `tribe_names_unique`.
- Tribes are about a third as common: `structure_set/tribe_village` spacing 36 -> 64, separation 14 -> 28 (density x0.32); `placed_feature/tribe_camp` rarity 1 in 150 -> 1 in 500 chunks (x0.3).
