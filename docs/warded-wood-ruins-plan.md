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

## 4. Mindre ruiner i skogen

Glest, ungefär 1 ruin per 150–250 block innanför muren. Ingen ruin hamnar på vägarna, men småstigar leder till några av dem.

- **Wardens' Barracks:** rasade vaktstugor nära murens torn. Där finns ruttna sängramar, ett vapenställ med en rostig
  spjutspets och en askfylld eldstad.
- **Pilgrim Shrines:** små stenaltare längs stigarna, med en staty utan huvud och ett offerfat. Lägger man ett mynt i fatet
  händer ibland något litet, som en kort buff eller en viskning.
- **Hollow Steading:** en gårdsgrund med en stenmur kring en gammal åker, ett förvildat fruktträd och gamla grödor som växer
  vilt.
- **Ward-Keeper's Lodge:** 1–2 per värld. Murens väktare hade sitt säte här. Där finns ett trasigt kartbord som visar muren
  hel.
- **Sunken Waystation:** vid huvudvägarna. En brunn, en krubba och en milsten ("Kingsreach — 40 leagues").
- **Beacon Hills:** 4–6 rasade signalbrasor på kullar mellan Highwatch och muren. Från toppen av Highwatch ser man dem.
- **The Quarry:** 1 per värld. Stenbrottet där stenen till muren och tornet bröts, med ett trasigt lyftställ, halvhuggna
  block och rostiga verktyg.
- **The Old Bridge:** en rasad stenbro där en huvudväg går över en flod (`stone-bridges`). Bron är bred och rak.
- **Wardens' Graveyard:** rader av stenrösen med rostiga hjälmar, vid Highwatch eller Ashford. Den som gräver i dem får
  Ward's Curse.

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
- **Advancements:** en egen rad i Stone Age-fliken. Till exempel "Highwatch" (gå in i tornet), "Ashes of Ashford" (hitta
  staden), "Before the Fall" (första brevet), "The Last Watch" (alla Beacon Hills) och "What the Watch Saw" (översättningen).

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

## Faser

1. **Vägarna** (§2): läsa nätet, fasta punkter, tre huvudvägar och stigar. Kontroll med kartbilder från RoadCheck.
2. **Highwatch** (§1): prototyp, visas för användaren och ersätter sedan monumentet.
3. **Ashford** (§3): de egna brandblocken, Ashford Chest, en prototyp av ett hus som visas, sedan hela staden.
4. **De mindre ruinerna** (§4).
5. **Minnen och Scrolls** (§5–6): brev, Eldrins översättning, scrolls, insignia, Carved Names och advancements.
6. **Echoes** (§5).

Varje fas avslutas med registry.html, docs/ages, progression.json och news.txt enligt de vanliga reglerna.
