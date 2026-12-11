# Ruiner och minnen i The Warded Wood

Plan beslutad med användaren 2026-12-10. Bygger på `warded-wood-plan.md` (The Old Ward), `wardens-clearing-plan.md`
(Lindholt, Wardens' Clearing) och `spawn-monument.md` (som byggs om, §1). Allt gäller nya världar. Gamla världar får
`/structure`-kommandon för det som går (`structure-regen-command`).

## Loren

Innan muren föll var Warded Wood inte vildmark. Mitt i skogen stod **Highwatch**, murens utkiks- och fyrtorn. Därifrån
såg vakterna hela muren runt och tände signaler som gick från kulle till kulle ut till tornen på muren. Väktarnas familjer,
byggarna och bönderna bodde i **Ashford**, den enda staden innanför muren. Vägar gick mellan Highwatch, Ashford och portarna.

Under de sista åren skrev folket brev och dagböcker på det gamla språket. Där står att något stort hade setts utanför muren.
Signalerna tändes natt efter natt, marken skakade och träd bröts högt upp. Sedan brann Ashford och Highwatch rasade. Vad det
var säger ingen. Kopplingen till The World Eater lämnas öppen.

## 1. Highwatch, tornruinen vid spawn (ersätter Spawn Monument)

- **Form:** ett stort, runt (eller åttkantigt) torn som har rasat. Ytterväggen står kvar runt hela tornet, med en
  innerdiameter på cirka 13–15 block och en höjd på 12–20 block. Krönet är hackigt och högst på en sida, där väggen lutar.
  Väggen är tillräckligt hel för att skydda spelarna: inga hål som monster tar sig in genom, och bara en ingång (en bred
  båge med en rasad dörr) mot väg 1.
- **Inne:** inget tak och inga våningar kvar, bara bjälkhål och konsoler i väggen där golven låg. Golvet är gammal
  stenläggning med gräs i fogarna och Spirit Sigil i mitten. Spawn Spirit svävar kvar, och Spirit Orbs flyttas till
  nischer i väggen. Allt som Spawn Spirit och SpawnIntro gör nu behålls.
- **Trappa (om den blir snygg):** en trasig spiraltrappa längs insidan av väggen, som slutar mitt i luften en bit upp. Därifrån
  ser man Beacon Hills (§4). Ser den fel ut i prototypen tas den bort.
- **Rasmassorna:** tornets övre del föll åt **ett** håll, som bestäms av seeden. Åt det hållet ligger en lång tunga av
  stenblock, krönstenar, en bit av fyrkorgen (järnkorg och rostiga gallerblock) och delar av väggen som ligger på sidan, 10–25
  block ut och med gräs och mossa över sig. Runt resten av tornet ligger glesare stenar. Rasmassorna får aldrig blockera vägarna.
- **Material:** Dolomite-familjen som monumentet har nu, med mossa och sprickor. Egna block görs om vanilla eller
  Dolomite ser sämre ut (`custom-blocks-allowed`), till exempel en fallen krönsten eller en fyrkorg.
- **Namn och karta:** platstitel "Highwatch". Landmark `world_spawn` får en ny ikon, ett rasat torn. `/structure world_spawn`
  bygger det nya tornet.
- **Prototyp först:** tornet byggs och användaren får se det innan det genereras i världar (`quality-bar`).
- **Byggt (v0.420.0, branch `feat/highwatch-spawn`, prototypen v0.418.0 godkänd):** `worldgen/Highwatch.java` bygger tornet: rund
  Dolomite-vägg (innerdiameter 15, två block tjock, 12–19 hög, lutar mot sin höga sida), en fem block bred rundbåge (fyra
  väderstreck), bjälkhål, konsoler och två ruttna bjälkändar vid de gamla golven, fyra Spirit Orbs i nischer och en ovanför
  bågen, Spirit Sigil med runringen i mitten, Spawn Spirit på sin vanliga post (centrum + 3 norrut) och en spiraltrappa på 13
  steg som slutar i luften ett block över krönets lägsta del (brottet, mitt emot den höga sidan och minst 60° från bågen).
  Toppen har störtat i en linje ut från den höga sidan (22–30 block): en låg rygg av sten, tre långa murpartier liggande på
  sidan (bandet tvärs över, bjälkhål i den sida som vänder upp), krönstenar och fyrkorgen med galler och kedja längst ut.
  Gläntan röjs med hela träd (stam, rötter, egna löv), gamla rotkakor av fallna träd tas bort, utanför står träden hela,
  ibland lämnas en stubbe, och snittets ettstegskanter mjukas upp med Grass Stairs och Grass Slab. Nya block: Fallen Crown
  Stone, Broken Beacon Basket, Rusted Grate (`scripts/gen_highwatch.py`).
- **Ersätter spawnmonumentet** i nya världar (`SpawnMonument.build` bygger Highwatch, `/structure world_spawn` likaså; spawnpunkt,
  yaw, respawn_radius, andens post, SpawnIntro och landmärket oförändrade). Alla tre huvudvägar (`RoadNetwork.planInner`)
  börjar framför bågen, som vänder sig mot Eldrins väg, och går runt tornet utanför rasmassorna (rasets ruta är spärrad i
  vägsökningen, `Highwatch.layout`/`onRubble` räknar ut rasets riktning från spawnens kolumn enbart); vägarnas kolumner hålls fria
  från sten när tornet byggs. Kartikonen (spel och webb) är ett brutet runt torn, platsnamnet "Highwatch". `/structure
  highwatch [x z]` bygger bara tornet (båge söderut) utan att flytta spawn. Gametest `highwatch` kollar att väggen är hel utom
  bågen och att en väg över rasmassorna hålls fri.

## 2. Vägarna innanför muren

Innanför muren läggs vägarna **från fasta punkter** och slumpas inte. Utanför muren fungerar `RoadNetwork` som förut.

| Väg | Sträcka |
|---|---|
| **Väg 1** | Highwatch → Eldrins hus → en port i muren |
| **Väg 2** | Highwatch → Lindholt → en port i muren |
| **Väg 3** | Highwatch → Ashford → en port i muren |
| **Stigar** | från närmaste huvudväg till varje Tribe Village innanför muren |
| **Småstigar** | till Barracks, Shrines, Quarry och andra ruiner (§4), där det ser naturligt ut |

- De tre vägarna går ut åt olika håll från Highwatch (minst cirka 90° mellan dem), till tre olika portar. `WardGates` får sina
  korsningar från de här vägarna.
- Alla är trampad mark med ojämna kanter (`natural-roads`). Huvudvägarna är bredare och stigarna smala. Vägarna följer
  terrängen och går runt sjöar. Över floder står The Old Bridge (§4) eller ett vadställe.
- Det första steget är att läsa `RoadNetwork`/`RoadPlanner`/`WardGates` och se om de fasta punkterna kan läggas in i
  nätet, eller om vägarna innanför muren behöver en egen planerare.
- Eldrins hus och Lindholt placeras redan av sina egna regler. Vägarna anpassar sig efter dem och inte tvärtom.

**Byggt (v0.417.0, nya världar):** `WardAnchors` räknar ut spawn, Eldrins hus, Lindholt och Ashfords plats enbart från
seeden (bashöjder från bruset, biomkällan, region engine och nätets strukturer), så att vägarna kan planeras innan några
chunks finns. Samma regler som förut, men Lindholt läggs minst 100° från Eldrins riktning om seeden tillåter, och Ashford
600–1 000 från spawn, 300 från Eldrin och Lindholt, åt ett tredje håll, på den plattaste torra marken (180 block bred).
`SpawnMonument.onStarted` bygger allt exakt där. `RoadNetwork.planInner` lägger de tre huvudvägarna: ut från var sin trappa
på monumentet, till Eldrins trädgårdsgrind (söderut), en lucka mellan Lindholts hus (inte mot vattnet) och Ashfords mitt,
sedan ut genom en egen port (minst 400 block mellan portarna) och vidare till närmaste väg utanför. Inga nav eller navvägar
innanför muren eller tvärs igenom den; nätet utanför går runt. Tribe Villages och andra platser innanför får stigar till
närmaste fasta väg (inom 1 200 block, samma omvägs- och schaktgränser som förr), och inga stigar korsar muren. Gamla världar:
`/structure`-kommandona letar som förut, men vägnätet följer seeden även där i nya chunks. Småstigar till ruinerna (§4)
kommer med ruinerna.

## 3. Ashford, den döda staden

- **En per värld, stor:** cirka 120–180 block bred. Den ligger innanför muren, 600–1 000 block från spawn och minst 300
  block från Eldrin och Lindholt, på någorlunda plan mark. Den gamla stadsmuren runt Ashford är låg och rasad.
- **Innehåll:** 25–40 nedbrunna och rasade hus av olika storlekar. Där finns ett torg med en uttorkad brunn, en rasad kyrka
  eller ett tempel, en smedja med en kall ässja, en lagerbod och en kvarnruin vid vatten om det finns något.
- **Brand:** sotig och sprucken sten, förkolnade bjälkar som står upp, aska och kol i golven, ingen hel takstol. Egna block
  där vanilla ser sämre ut, till exempel Charred Beam, Sooty Stone och Ash Layer.
- **Naturen tar tillbaka staden:** gräs, buskar och unga träd växer i husen, mossa sitter på murarna och vines hänger från
  väggarna.
- **Lootkistor:** **Ashford Chest**, ett eget block. Den är **personlig**, så varje spelare får sin egen loot första gången den
  öppnas och kistan blir aldrig tom för nästa spelare. UUID:n sparas i blockentityn. Loot: enkla saker som fiber, rep,
  flinta, trä, mat och mynt, och sällan ett Stone Age-verktyg. Följer `loot-format-26`.
- **Karta:** platstitel "Ashford", en landmark med egen ikon (ett hus utan tak med en rökslinga). `/structure ashford` bygger
  staden i gamla världar.

**Byggt (v0.419.0, nya världar):** `AshfordTown` lägger staden på `WardAnchors` plats när världen skapas
(`SpawnMonument.onStarted`, efter Lindholt). Väg 3 slutar nu vid två av åtta luckor i stadsmuren (radie 76, vridna av
seeden) i stället för mitt i staden, och därifrån går två huvudgator i en mjuk båge in till torget. Torget (radie cirka 12)
har gammal, trasig kullersten med gräs i fogarna och en uttorkad brunn med en förkolnad vindstolpe, en halv tvärbjälke och
en kedja ner i schaktet. Upp till tre gränder går ut från torget och en ringgata (radie cirka 42) binder ihop dem, öppen
bakom kapellet. Gatorna är trampad jord, grov jord och grus med ojämna kanter och gräs (kullersten bara närmast torget).
25–38 byggnader står längs gatorna: kapellet mitt emot huvudgatorna (lång stenhuskropp med strävpelare och höga fönster,
västgavel med valvdörr, rund fönsteröppning och klockgavel cirka 19 block upp, klockan liggande på golvet, förkolnade
bänkar, altare, nedfallna takbjälkar, en rasad långvägg), en smedja vid torget (kall ässja med huv och skorsten, städ,
kittel, slipsten), en hög lagerbod med smala gluggar och bred port, stadshus med förkolnat korsvirke (Charred Post,
syllbjälke, kvarvarande fack av lerklining och kalkputs) över stenbottenvåningen, stugor och hus nedbrunna till grunden.
Husen har ljusare fältsten med hörnkedjor, dörr- och fönsteromfattningar av huggen sten, bjälklintlar och fönsterbänkar.
Sot bara högt upp och kring öppningarna. Många har en stående stengavel med trappsteg och en avbruten nockbjälke, eller en
skorsten av sten med täckhäll. En vägg per hus har rasat utåt i en solfjäder av sten. Ungefär en tredjedel har en Ashford
Chest (kapellet och lagerboden två). Stadsmuren är låg (0–3 skift, ibland borta helt med sten kvar på marken) och har
grindstolpar vid huvudgatorna. Trädet på platsen fälls som hela träd, marken jämnas mjukt (inom 10 block), och gräs,
ormbunkar, Fireweed, buskar och unga björkar och ekar växer i husen och mellan dem. Nya block: Charred Post (tunn stolpe,
som staket) och Charred Stairs. Platstitel "Ashford", advancement **Ashes of Ashford** (Stone Age, när man går in),
landmärke med egen ikon (hus utan tak med rökslinga) på kartan och i webbkartan. `/structure ashford` bygger staden där
seeden lägger den, `/structure ashford x z` där man vill; att bygga två gånger på samma plats stöds inte. Ingen kvarn:
platsen väljs torr och plan, så vatten finns sällan. Gametester: `ashford_town_plan` (planen, 25 frön) och `ashford_town_build` (bygget: kistor, gator, torg, klockmur).

**Omgjort (v0.419.1, efter feedback "tråkig, för höga hus" och "igenvuxen"):** husen är nedbrutna till 1–4 skift med ojämna toppar, luckor och hela sidor nere (stenarna ligger utfallna på marken); bara ungefär var tredje har en hög bit kvar (gavel, skorsten eller ett hörn), en fjärdedel är rivna till grund och ett hörn. Kapellets front har en rasad skuldra och hål, sidomurarna är ojämna och strävpelarna stumpar; klockmuren står kvar som enda höga landmärke. Staden är igenvuxen efter 200 år: 40–50 fullvuxna träd av skogens slag bland ruinerna, i gränderna, vid torget och inne i husen (genom golvet), snår, högt gräs och ormbunkar, mer murgröna och mossa, askdrivor i grupper, förkolnade stubbar. Bara väg 3 är kvar som upptrampad väg; gränderna är gräs med spår av grus. Grushögar i gränderna (några stänger en gränd), fler fallna bjälkar, gamla källare, en bränd kärra, förvildade trädgårdar bakom husen med brutna stolpstaket och blommor. Husen står inte längre i rader (en del på tvären, olika långt in). Skogen står ända fram till muren, brunnens stolpe är borta och torget samt sluttningar har mjuka halvsteg i stället för jordkanter.

## 4. Mindre ruiner i skogen

Glest, ungefär 1 ruin per 150–250 block innanför muren. Ingen ruin hamnar på vägarna, men småstigar leder till några av dem.

- **Wardens' Barracks:** rasade vaktstugor nära murens torn. Där finns ruttna sängramar, ett vapenställ med en rostig
  spjutspets och en askfylld eldstad.
- **Pilgrim Shrines:** små stenaltare längs stigarna, med en staty utan huvud och ett offerfat. Lägger man ett mynt i fatet
  händer ibland något litet, som en kort buff eller en viskning.
  **Byggt (v0.423.0, branch `feat/ward-ruins-b`):** var 420:e block längs de fasta vägarna (sex av tio sträckor), vända mot
  vägen. Gammal stenläggning som till en tredjedel växt igen, en Headless Statue på sockel framför en låg absid som rasat åt
  ena sidan, ett altare med Offering Bowl och gamla ljus (en flygel avbruten), statyns huvud (Statue Head) i gräset, två
  grindstolpar (en raserad) och en gammal stig till vägen. Ett mynt i fatet (en gång per spelare och dag): ibland en kort buff
  (Luck, Regeneration, Speed, Night Vision; bättre mynt, bättre chans), ibland en viskning från Wardens sista år, ofta
  ingenting. Advancement **A Coin for the Road**. `/structure pilgrim_shrine [x z | seed]`.
  Gemensamt: allt från seeden och de planerade vägarna, minst 64 block innanför muren, aldrig på väg, stig, bro eller
  vägrenen som vägen formar, minst 140 block isär, inte nära Highwatch, Eldrin, Lindholt, Ashford eller andra platser
  (Tribe Villages m.fl.); torr och jämn mark. Inga egna småstigar i vägnätet, bara en upptrampad gammal stig fram till vägen.
- **Hollow Steading:** en gårdsgrund med en stenmur kring en gammal åker, ett förvildat fruktträd och gamla grödor som växer
  vilt.
- **Ward-Keeper's Lodge:** 1–2 per värld. Murens väktare hade sitt säte här. Där finns ett trasigt kartbord som visar muren
  hel.
- **Sunken Waystation:** vid huvudvägarna. En brunn, en krubba och en milsten ("Kingsreach — 40 leagues").
  **Byggt (v0.423.0, branch `feat/ward-ruins-b`):** en per fast väg med minst 320 block innanför muren, mitt på vägen
  (`WardRoadside`/`RoadsideRuins`). Ett stenhus nedsänkt ett steg i marken (6×6, ojämna murar 1–4 skift, en vägg utrasad
  mot brunnen med stenarna i gräset, en förmultnad takbjälke, en Ashford Chest i hörnet), en brunn med schakt och vatten och en
  kvarlämnad vindspelsstolpe, två Old Manger (en trasig), stolpar, och en Old Milestone vid gårdens kant mot vägen som visar
  "Kingsreach — 40 leagues". Advancement **Forty Leagues**. `/structure sunken_waystation [x z | seed]`.
- **Beacon Hills:** 4–6 rasade signalbrasor på kullar mellan Highwatch och muren. Från toppen av Highwatch ser man dem.
- **The Quarry:** 1 per värld. Stenbrottet där stenen till muren och tornet bröts, med ett trasigt lyftställ, halvhuggna
  block och rostiga verktyg.
- **The Old Bridge:** en rasad stenbro där en huvudväg går över en flod (`stone-bridges`). Bron är bred och rak.
  **Byggt (v0.423.0, branch `feat/ward-ruins-b`):** huvudvägarnas egna stenbroar innanför muren (minst 24 block in) vittras i
  samma pass som de byggs (`OldBridge`, krok i `Trails.draw`): mossig och sprucken sten, luckor i bröstvärnet, poster utan
  täckhäll, en eller två rasade sträckor (3–6 kolumner, aldrig vid ändarna) där bröstvärnet och däckets kant är borta med
  stenarna nere i floden, och rankor från gesimsen. Körbanorna innanför bröstvärnet lämnas hela, så vägen går att använda.
  `/structure old_bridge [x z]` bygger och vittrar den närmaste planerade bron igen.
- **Wardens' Graveyard:** rader av stenrösen med rostiga hjälmar, vid Highwatch eller Ashford. Den som gräver i dem får
  Ward's Curse.

**Byggt, markplatserna (v0.423.0, branch `feat/ward-ruins-c`, nya världar):** `WardLandRuins` väljer platserna enbart från
seeden (bruset, murlinjen, `WardAnchors`, vägnätet och strukturerna) och `SpawnMonument.onStarted` bygger dem efter Ashford.
Alla ligger minst 60 block innanför muren plus sin radie (aldrig i Wardens' Clearing), minst 110 från Highwatch och
borta från Eldrin, Lindholt, Ashford, Tribe Villages och andra platser, inga vägar eller stigar över dem, och minst 160
block mellan två platser (320 mellan två gårdar). Seed 12345: stenbrottet vid 1120,-514, fem Beacon Hills och sex gårdar.
- **The Quarry** (`WardQuarry`, 1 per värld): på hög, fast mark halvvägs ut mot muren, rampen ut mot lägre mark. En rundad
  grop 29 × 21 med två avsatser ner till en botten 8 under kanten; alla väggar bearbetad Dolomite (råhuggen, slätkilad,
  Half-Cut Stone med kilhål), torvkant överst. Regnvatten på lera i djupänden, grus och flisor, fyrkantiga block som ligger
  redo (ett kluvet), halvhuggna block kvar i bakväggen med rostiga verktyg framför, en kranmast på stenfot med en stump av
  bommen och avbruten kedja över gropen, resten av bommen nedfallen på första avsatsen och vinschen vid masten. Huggarnas
  bod (stenfot, en hörnstolpe, en Ashford Chest), en igenvuxen gråstenshög, björkar på avsatserna, mossa, ormbunkar, vines.
- **Beacon Hills** (`BeaconHill`, 4–6): en per sektor runt Highwatch, på den högsta kullen (höjd plus hur mycket den reser
  sig över omgivningen) 30–80 % av vägen ut till muren, klättrad till toppen; den som syns från Highwatchs krön (marken, inte
  träden) väljs om sektorn har en. Kalhuggen kulle, rund Dolomite-platå med sliten kant, sotad pelarstump, aska och
  förkolnad ved, Broken Beacon Basket nedfallen åt seedens håll med galler och kedja, ringmuren mest utrasad i rader av sten.
  Advancement **The Last Watch** (kriterier beacon_0–5, de som världen saknar ges med det första).
- **Hollow Steading** (`HollowSteading`, 3–6 efter skogens storlek): på plan torr mark. Husgrund 6 × 10 i fältsten (0–3
  skift), skorstensstump med härd och aska, ruttna bjälkar, en kvarnsten, en björk genom golvet och en Ashford Chest. Åkern
  18 × 19 inom en låg, delvis rasad stenmur med grindstenar: vilda sädesslag i gamla remsor, vilda ärter, vissna strån,
  vallmo och blåklint, björkar som kryper in vid murarna. Ett förvildat fruktträd (apel, päron, plommon eller vildapel) med
  björnbärssnår och ett ruttet staket.
- Nya block: Half-Cut Stone, Rusted Quarry Tools, Broken Windlass (`scripts/gen_ward_land_ruins.py`). Advancements **Where
  the Ward Was Cut** och **Hollow Steading**. `/structure quarry|beacon_hills|hollow_steading` bygger där seeden lägger dem,
  med `x z` en på given plats. Kistorna är Ashford Chests (Ashfords loot); breven (fas 5) läggs in där det står i koden.
  Inga småstigar dit än. Gametester `ward_land_plan`, `ward_land_quarry`, `ward_land_beacon`, `ward_land_steading`.
**Byggt: Wardens' Barracks, Ward-Keeper's Lodge och Wardens' Graveyard (v0.423.0, branch `feat/ward-ruins-a`).**
`worldgen/WardRuins.java` (block, plats ur seeden, kommandon, advancements, kartan) och `WardRuinsBuild.java` (byggena),
data och texturer i `scripts/gen_ward_ruins.py`. Platserna räknas enbart ur seeden (`WardRuins.plan`): innanför muren
(minst sin räckvidd + 12 in), minst 100 + räckvidd från Highwatch, 60 från Eldrin, 90 från Lindholt, Ashfords stadsmur +
14, fritt från andra strukturer (Tribe Villages m.m.), på torr mark som är jämn inom 3 och utan väg inom räckvidden
(`Trails.cover`, 3 blocks marginal). Byggs en gång när en ny värld har startat (efter Highwatch, Eldrin, Lindholt och
Ashford), med egen SavedData. Träden på platsen fälls hela, marken jämnas och mjukas ut mot omgivningen utan bankar.
- **Wardens' Barracks** (2–4 per värld, var 7:e torn ungefär, minst 450 block isär): 30–44 block in från ett tornfäste.
  En lång vaktstuga av fältsten (hörnkedjor av huggen sten) med en långvägg som fallit ut i en rad på marken, britsar av
  Rotted Bed Frame längs väggen, Wardens' Weapon Rack vid dörren med den sista rostiga spjutspetsen (högerklick tar den,
  en gång), en Broken Spear bredvid, en eldstad full av aska under skorstensstumpen (sot uppför bakstycket), en nedfallen
  takbjälke och en Ashford Chest; en liten stuga bredvid rasad till grunden med en björk i, och en trasig gårdsmur.
- **Ward-Keeper's Lodge** (1, 2 på en lång ring, minst 600 isär, ungefär halvvägs mellan mitten och muren): en taklös hall
  av huggen sten med hög gavel, rundbåge och fönsterglugg (en axel rasad), strävpelarstumpar, takstolpar nere i stumpar,
  två takbjälkar på stengolvet med gräs i fogarna, eldstad i västväggen, ett podium med väktarens stol och **Broken Map
  Table**, ett rasat trapptorn vid ena hörnet (högt mot hallen, toppen utkastad i en tunga sten) och väktarens kammare med
  brits, tomt vapenställ, lykta och en Ashford Chest. Kartbordet ger en låst karta "The Old Ward, as the Keepers Drew It"
  med hela ringen ritad (torn, portar, vägarna innanför, Highwatch, Ashford, Lindholt, Eldrin), en karta per värld, en
  kopia per spelare som inte redan bär den.
- **Wardens' Graveyard** (1, vid Ashford eller Highwatch, seeden väljer): en låg kallmur med grindstolpar och nedfallen
  överliggare, tre rader med 6 rösen (Warden's Cairn, ett högt huvudröse och ett lågt fotröse) med Rusted Helm on a Cairn (graveyard_helm),
  vissa nedfallna, vissa borta, ibland en gravsten, kaptenens långa röse vid stigens slut, en gammal ek. Den som bryter
  ett röse eller en hjälm i survival tas av Ward's Curse (`WardCurse.curse`: samma mörker och uppvaknande vid närmaste
  port, även med lykta). Röset och hjälmen ger inget.
- **Kommandon:** `/structure wardens_barracks|ward_keepers_lodge|wardens_graveyard [x z]` (där man står, fronten mot
  spawn), `/structure ward_ruins` (seedens alla platser, äldre världar) och `/structure ward_ruins list`.
- **Advancements** (Stone Age): Cold Hearths, The Keeper's Seat, The Wall Whole, Where the Wardens Lie, Let the Dead Lie.
- Kistorna drar ur `chests/ashford` plus Weathered Letters och insignier (§5, v0.425.0).
- Inte gjort: småstigar till ruinerna och kartikoner.

## 5. Minnen och Eldrins översättning

- **Weathered Letters:** läsbara brev skrivna på det gamla språket. Man ser bara obegripliga runor tills Eldrin har
  översatt dem. Det finns **12 olika**, i kistor i Ashford, Barracks, Lodge, Quarry och Highwatch. Ett brev ligger aldrig två
  gånger hos samma spelare (personlig loot).
- **Översättning:** när man har hittat alla 12 och visar dem för Eldrin översätter han dem. Han berättar samlat vad
  breven säger: alla var oroliga och något stort hade setts utanför muren. Signalerna tändes natt efter natt, marken skakade
  i mörkret, träd bröts högt upp och skogen dog där det gick. Det sista brevet slutar mitt i en mening. Det som syntes namnges
  aldrig.
- **Belöning:** advancement **"What the Watch Saw"** och en **Scroll of Experience** (§6).
- **Old Ward Insignia:** vaktmärken, sköldbräckor och rostiga hjälmar. De går att lämna till Eldrin eller Aldric för en kort
  historia och lite skill-XP.
- **Carved Names:** ristningar i murstenen och tornväggen, som namn, dagstreck eller ett hjärta. Högerklickar man visas en rad
  text.
- **Echoes:** i skymningen syns ibland en blek vakt som går sin runda på muren eller i Highwatch. Den försvinner när man
  kommer nära och gör ingen skada (`entity-style`, `folklore-plan`).
  **Byggt (v0.423.0):** `folklore/Echo` (entity `mechanical:echo`, "Echo of the Watch"): en genomskinlig blåvit vakt med
  nässkyddshjälm, ringbrynja, vapenrock med Wardens tecken, en mantel som tunnas ut och slits sönder till dimma, ett spjut
  och ben som bleknar bort ovanför marken. Ögon, händer, spjutspets, hjälmkam och kanter lyser. Kommer bara i skymningen
  (dygnstid 12000–13300), med 1 på 20 var femte sekund per spelare, inom 64 block från Highwatch (går runt tornet, 11,5 från
  mitten) eller inom 48 block från murens linje (går 36 block fram och tillbaka på murkrönet). Han dyker upp 20–44 block bort
  och bara en per område (96 block). Han bleknar och försvinner när någon kommer inom 12 block, tittar på honom i 2,5 s eller
  slår honom, och när skymningen är slut. Inga drops, ingen skada, sparas aldrig. Den som får honom att blekna får
  advancement **Echo of the Watch** (Stone Age, under The Watch That Failed). Modell och skinn: `scripts/gen_echo.py`
  (`client/folklore/EchoGeometry`, `EchoClient`). Gametests `echo_spawn_rules`, `echo_fade`, `echo_ghost`.
- **Advancements:** en egen rad i Stone Age-fliken. Till exempel "Highwatch" (gå in i tornet), "Ashes of Ashford" (hitta
  staden), "Before the Fall" (första brevet), "The Last Watch" (alla Beacon Hills) och "What the Watch Saw" (översättningen).

**Byggt (v0.423.0, branch `feat/ward-memories`, utom Echoes):** `people/WardMemories` (konst och text i
`scripts/gen_ward_memories.py`, i kedjan efter gen_scrolls). **Weathered Letter** är ett item med komponenten
`mechanical:ward_letter` (1–12). Varje spelare har en bitmask över breven den har fått (`ward_letters`, följer med vid död), så
samma brev kommer aldrig två gånger och efter alla tolv kommer inga fler. Högerklick öppnar brevet i bokskärmen; före
översättningen visas samma text med förtrollningsbordets runor (fonten `minecraft:alt`). Har spelaren hittat alla tolv brev (sedan v0.425.0 räknas
hittade, inte burna) när hen pratar med Eldrin (efter hans berättelse) läser han dem: en sammanfattning, flaggan `ward_letters_read` (alla ens brev blir
läsbara), **What the Watch Saw** och en Scroll of Experience, bara en gång. Med färre brev säger han att han vill ha alla tolv.
**Old Ward Insignia**, **Ward Shield Fragment** och **Rusted Warden's Helm** lämnas till Eldrin eller Aldric (håll den i handen och
prata): en tas, en kort historia per sak och person, 150 Defense-XP. **Carved Stone Bricks** sitter glest i The Old Wards mur
(ögonhöjd, ungefär var 200:e murkolumn) och **Carved Dolomite Bricks** (upp till fyra) i Highwatchs innervägg; högerklick visar en
av 16 rader i action bar. Highwatch har nu en personlig kista (Ashford Chest med egen loot, `chests/highwatch`) lågt i väggen.
Advancements i Stone Age: **Highwatch** (stå inne i tornet) → Ashes of Ashford → **Before the Fall** (första brevet) → **What the
Watch Saw**. Gametester: `ward_letters`, `ward_translate`, `ward_carving`, `ward_insignia`.

**Kroken för fler kistor (fas 4-ruinerna):** en rad där den personliga kistans innehåll rullas första gången för en spelare:
`WardMemories.stock(player, container, WardMemories.LETTER_CHANCE, WardMemories.INSIGNIA_CHANCE)` (egna chanser går också).
Ruiner som använder `AshfordChest` får det redan; byt bara loot-tabell med `AshfordChest.Entity#setLoot(...)` efter att kistan
satts ut. Med bara Ashford (70 % per kista) och Highwatch räcker breven oftast inte till tolv: Barracks, Lodge och Quarry behöver
kopplas in.

**Ihopslaget (v0.425.0, branch `feat/ward-ruins-all`: ruins-a, -b, -c, memories och echoes):**
- Kistorna i Barracks, Lodge, Sunken Waystation, stenbrottets bod och Hollow Steadings är alla Ashford Chests, så breven och
  insignierna rullas redan där (`AshfordChest.Entity#contents` → `WardMemories.stock`); platshållarna "fas 5" är borta.
- Eldrin läser breven efter vad spelaren har **hittat** (`ward_letters`), inte vad hen bär: alla tolv hittade räcker, även om
  några har tappats. Ett tappat brev kommer fortfarande aldrig igen, men behövs inte heller. Testet `ward_translate` visar det.
- Ruinplanerarna känner varandra i fast ordning: markplatserna (`WardLandRuins`) först, sedan Wardens' sites (`WardRuins`),
  sist vägkanten (`WardRoadside`). En senare plats håller sig minst båda radierna + 60 block från en tidigare
  (`WardLandRuins.KEEP`, `footprints`). Gametest `ward_sites_apart`: inga två platser av någon sort närmare än radierna + 40 på
  seed 12345, 777 och -4242.
- Advancements i Stone Age hänger nu på Highwatch: Highwatch → Cold Hearths → The Keeper's Seat → The Wall Whole; Highwatch →
  Where the Wardens Lie → Let the Dead Lie; Highwatch → Where the Ward Was Cut → The Last Watch; Highwatch → A Coin for the
  Road → Forty Leagues; Ashes of Ashford → Hollow Steading.
- Klientkörning (seed 12345, `highwatchshots.flag` rad 4 `ruins`: en bild per sort, kameran letar fri sikt mellan
  träden): alla sorter står där de ska. Efteråt: Hollow Steadings åker jämnas ut (en block bred fåra eller grop fylls med
  jord innan grödorna sätts).

## 6. Scrolls of Experience

| Item | Nivåer |
|---|---|
| **Scroll of Experience** | 5 |
| **Scroll of Greater Experience** | 10 |
| **Scroll of Superior Experience** | 15 |

- Högerklick öppnar samma sorts skärm som poängsidan i SpawnIntro: + och − på varje skill, pips för poängen som är kvar,
  Reset och Confirm. Varje poäng ger en nivå i en skill. Ramen har en pergamentfärg i stället för den ljusblå.
- Scrollen förbrukas först när man trycker Confirm. Stänger man skärmen behåller man scrollen.
- Servern kontrollerar på samma sätt som för SpawnIntro: summan ska stämma, inga negativa tal och man får inte gå över
  skillens maxnivå.
- Bara Scroll of Experience delas ut nu (§5). Greater och Superior registreras och får texturer, men ingen källa förrän
  senare i spelet.
- **Byggt (v0.418.0):** de tre scrollarna (`people/ExperienceScrolls`, texturer i `scripts/gen_scrolls.py`) och skärmen
  `client/people/ExperienceScrollScreen`. Poängsidan delas nu med SpawnIntro via `client/people/SkillPointsScreen` (samma
  utseende för första ankomsten). Escape stänger och behåller scrollen; Confirm stänger och servern öppnar igen om svaret nekas.
  Gametest `experience_scroll`. Alla tre finns i creative-fliken och via /give; Eldrins belöning för breven (§5) ger en Scroll of
  Experience sedan v0.423.0.

## Faser

1. **Vägarna** (§2): läsa nätet, fasta punkter, tre huvudvägar och stigar. Kontroll med kartbilder från RoadCheck.
2. **Highwatch** (§1): prototyp, visas för användaren och ersätter sedan monumentet.
3. **Ashford** (§3): de egna brandblocken, Ashford Chest, en prototyp av ett hus som visas, sedan hela staden.
4. **De mindre ruinerna** (§4).
5. **Minnen och Scrolls** (§5–6): brev, Eldrins översättning, scrolls, insignia, Carved Names och advancements.
6. **Echoes** (§5).

Varje fas avslutas med registry.html, docs/ages och progression.json enligt de vanliga reglerna.
