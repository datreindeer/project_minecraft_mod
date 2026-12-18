# Plan: realistisk terräng, floder och vägar (TODO #12, 2026-11-30)

> Status: vägnätet och broarna är byggda (v0.270.0), och av fas 2 marken efter lutning (v0.296.0, `docs/biomes.md`
> *Berg i branterna*). Lugnare backar och fas 3–4 är inte byggda. Bygger vidare på `docs/terrain-plan.md` (fas 0–7, byggda).

Önskemålet: mjukare mark men fortfarande höga berg, alla biomer bättre, roligare och mer realistiska, floder som ser
verkliga ut, och vägar som ser genomtänkta ut.

## Vad som är fel i dag

Bedömt från koden och äldre skärmbilder i `docs/shots/terrain/`. Inget är nytaget i spelet ännu.

| Problem | Orsak |
|---|---|
| Vägar går rakt över berg och stup | Världsstigarna (`worldgen/Trails`) är en rak linje med lite slingring. Höjden påverkar aldrig sträckningen; bara hav kan stoppa en stig. |
| Stammarnas vägar går ofta rakt uppför | `RoadBuilding` kör A* bara ±96 block framåt. Varje trappsteg kostar lika mycket oavsett hur många som kommer i rad, så en sicksack lönar sig aldrig. |
| Floder ser ut som kanaler | Vanillas floder ligger alltid i havets nivå, med jämna branta bankar av jord i trappsteg. |
| Branter ser ut som randig jord | Marken får gräs och jord även där det är brant. Där borde det vara klippa och rasmassor. |
| Jämna backar ser ut som trappor | Halvstegen (fas 2) halverar steget, men raderna syns fortfarande. |

## Grunden: en grov höjdkarta i förväg

Vägar och bäckar måste kunna "se" landskapet innan chunkarna finns. En ny klass räknar höjden på ett grovt rutnät
(en punkt per 8–16 block) direkt ur världens brus, sparar den i en cache och ger samma svar oavsett vilken chunk som
genereras först. `TerrainMap` gör redan en sådan sampling för kartverktyget.

**Största risken** är att samplingen är för långsam under generering. Därför mäts den först, i fas 0.

## 1. Vägar

En gemensam ruttplanerare för världsstigar, stammarnas vägar och framtida mål (städer, träd, platser).

- **Sökning** på höjdkartan i 8 riktningar, hela vägen från start till mål.
- **Lutning:** högst 1 block upp på 4 framåt för stigar. Det är en hård gräns, så serpentiner och omvägar uppstår
  av sig själva.
- **Kostnad:** vägen undviker att skära tvärs i en brant sidosluttning, följer gärna dalar och pass och korsar vatten
  där det är smalt.
- **Lutning (v0.328.1):** den lagda vägen får klättra upp till 1 på 2 (halvblock) för att följa marken; sökningen siktar fortfarande på flackare vägar.
- **Höjdprofil:** jämnas ut efteråt, med skärning och utfyllnad på högst 3 block. Skärningar får släntade sidor och
  utfyllnader en stödkant av natursten.
- **Går det inte:** en liten sidostig byggs inte om den kräver mer än 1,8 gånger fågelvägen. En huvudväg byggs alltid
  (se *Ett vägnät utan slut*) och får då gå långa omvägar, men bryter aldrig mot lutningsgränsen.
- **Utseende:** som i dag, upptrampad mark i biomens egna block. Stigen ska också synas på sand och sten (i dag målas
  bara jordmark).
- **Stammarnas vägar** får rutten från samma planerare, och NPC:erna bygger den som förut. Spelarbyggen skyddas som förut.
- **Byar:** stigen ska in genom en öppning och inte in i en stadsmur.

**Klart när:** en mätning på tre seeds visar att ingen stig lutar mer än gränsen eller har ett fall på 2+ block bredvid
sig utan räcke eller stödkant. Detta blir en gametest på planeraren, plus bilder i bergsterräng.

### Städernas anslutning (krav 2026-11-30)

I dag lägger staden en rak, 5 block bred vägstump, 15 block ut från varje port (`village/MedievalTown`), som bara
sticker ut och slutar. Världsstigen siktar dessutom på stadens mitt och inte på porten.

- Staden talar om var portarna ligger och åt vilket håll de vetter, uträknat ur seeden. Varje huvudväg **börjar i en
  port**, den som ligger bäst till för vägens riktning.
- Den raka stumpen tas bort. Vägen går rakt ut ur porten några block och **svänger sedan mjukt** in i sin sträckning.
- **Övergången syns inte:** stadens stensättning fortsätter ut i vägen med samma bredd vid porten, glesnar till
  kullersten i jord och blir till bred upptrampad jord. Bredden ändras gradvis.
- Marken utanför muren, som staden redan formar, och vägens höjdprofil möts utan steg eller kanter.
- En port utan väg får en kort, smal upptrampad stig som tonar ut i marken.
- Flera vägar till samma port går ihop i en korsning med vägvisare utanför muren.

**Klart när:** bilder från luften och i ögonhöjd vid portar på minst tre städer visar en väg utan skarv, och
gametesten för lutningen gäller även portinfarten.

### Ett vägnät utan slut (krav 2026-11-30)

Vägarna ska aldrig ta slut, utan binda ihop alla städer i hela världen. I dag kopplas bara platser inom 640 block, så
nätet faller isär i öar.

- **Huvudvägar:** världen delas i stora rutor (omkring 1500 block, justeras efter hur tätt städerna ligger). Varje ruta
  får en knutpunkt: en stad om det finns någon, annars en vägkorsning på bra mark. Knutpunkten kopplas till grannrutornas.
  Därför fortsätter nätet hur långt man än går, och vilken del som helst kan räknas ut utan resten av världen.
- **Övriga städer** i rutan får en egen väg in till huvudnätet. **Stigar** går vidare till alla besöksbara strukturer:
  Tribe Villages, Ancient Oaks och andra ovan jord (listan styrs av taggen `trail_connected`, så en ny struktur läggs
  till med en rad). Elkwight-ruinen, Corrupt Waystones och strukturer under vatten eller jord får ingen väg.
- **Gemensamma sträckor:** vägar åt samma håll slås ihop och delar sig vid en korsning. Två vägar ska inte löpa
  bredvid varandra.
- **Bredd:** huvudvägarna är bredare och mer upptrampade än stigarna.
- **Berg:** vägen tar pass, serpentiner eller en omväg. Där hela vägen är stängd får huvudvägen en uthuggen
  passväg eller en kort tunnel.
- **Hav:** en väg kan inte gå över ett hav. Den slutar vid en **brygga med ett hamnläge** vid kusten, och nätet
  fortsätter från bryggor på andra sidan. Sund och smala vikar får en stenbro.

**Klart när:** ett test på tre seeds visar att alla städer på samma landmassa, inom ett stort område (12 000 × 12 000
block), hänger ihop, och en karta över vägnätet ser rimlig ut.

### Platser längs vägarna (krav 2026-11-30)

Utplaceringen räknas längs vägen, så att det alltid finns något att komma till. Platserna ligger vid sidan av vägen på
plan mark, vänds mot den, och samma stora plats kommer inte två gånger i rad. Avstånden är startvärden.

| Hur ofta | Platser |
|---|---|
| **Små**, var 150–250 block | milsten, runsten, helgedom vid vägkanten, brunn eller källa, bänk och stock vid en eldplats, övergiven kärra, röse (Cairn), en vandrares grav |
| **Mellan**, var 600–900 block | rastplats för karavaner, jägarens vindskydd, kolarens läger, marknadsstånd, vakttorn i ruin, utsikt i ett bergspass, övergivet läger |
| **Stora**, var 2000–3000 block | värdshus med stall, tullstation vid en bro, rövarnäste, övergiven gård, ruin med hemlighet |
| **Vid varje korsning** | vägvisare med skyltar mot närmaste platser och avståndet dit |

- Det som redan finns återanvänds där det passar: Cairn, övergivet läger, jägarens vindskydd, eremitens stuga,
  waystones och Trader Caravans, som ska följa det nya vägnätet.
- Platserna byggs i traktens material och håller samma krav på detaljer som broarna. Ingen plats släpps innan den är
  granskad på närbild.
- Första omgången: vägvisare, milsten, rastplats, vägkantens helgedom och värdshus. Sedan resten i grupper.

### Bykaravaner på vägarna (krav 2026-11-30)

**Villagers** reser i karavaner längs vägarna, från stad till stad, ungefär som Wandering Trader men på riktigt: de
kommer någonstans ifrån och är på väg någonstans. Stammarnas Trader Caravans (`docs/traders-plan.md`) finns kvar
bredvid dem.

- **Följet:** en köpman, 1–2 medhjälpare, 2–4 **beväpnade vakter** och dragdjur med kärra, ibland en större med vagn.
  Kläder och last visar vilken sorts handel det är.
- **Resan:** de följer vägnätet och går rakt över broarna. Vid städer och rastplatser stannar de en stund och går sedan
  vidare.
- **Natten:** vakterna **bär facklor** som lyser upp vägen runt följet medan de går. På en rastplats slår de läger, med
  vakter på post.
- **Strid:** vakterna försvarar följet mot monster och rovdjur. Angriper en spelare någon i följet vänder de sig mot
  spelaren.
- **Handel:** högerklick på köpmannen öppnar handel i mynt. Varorna beror på vilken stad de kommer ifrån. Köpmannen
  berättar vart de är på väg.
- **Så många:** så att man möter en då och då på en huvudväg (startvärde ungefär en per timmes vistelse längs vägen).
  Sällan på stigar.

**Teknik:** karavaner långt borta finns bara som en post (vilken väg, hur långt de har kommit, vilka som lever) och
räknas fram efter tiden. De blir riktiga varelser när en spelare är nära och sparas undan igen när alla har gått.
Därför kan de resa hur långt som helst utan att chunkar hålls laddade. Det som finns återanvänds: stadsvakterna
(`village/TownGuard`) och deras utseende med vapen, byhandelns skärm, karavanernas gång i kolonn
(`CaravanGoal`, `CaravanNavigation`) och modens rörliga ljus (`client/DynamicLights`).

**Klart när:** gametest för att en karavan följer vägen över en bro, bevarar sina medlemmar när den sparas undan och
försvarar sig; bilder på dagen och på natten med facklorna.

### Broar (krav från användaren 2026-11-30, med referensbilder)

Världsgenererade broar ska vara **breda, raka stenvalvsbroar** i medeltida stil. Dagens broar (smala träspänger på tunna
stolpar, som går snett över vattnet och blir hackiga) görs om helt. Orsaken är att bron i dag ligger på stigens kurva,
i vilken vinkel den än råkar ha, med 3 blocks bredd.

- **Alltid rak längs väst–öst eller nord–syd**, aldrig snett. Planeraren väljer ett smalt ställe att korsa på, och
  vägen svänger in så att den går rakt minst 8 block före och efter bron.
- **Bredd:** 7 block totalt (5 att gå på och ett bröstvärn på var sida). Små stigar över bäckar får 5.
- **Valv:** riktiga rundade valv av block, trappor och slabs, med kraftiga pelare ända ned till botten, förtjockade vid
  foten, och en list under körbanan.
- **Detaljer:** bröstvärn av murar med stolpar (**inga lyktor**, beslut 2026-11-30), mossig och sprucken sten nära vattnet, och brofästen som går
  in i stranden så att inget glapp eller svävande hörn syns.

| Läge | Brotyp |
|---|---|
| Bäck eller smal å | Ett valv, lätt välvd rygg |
| Flod | Flera valv på pelare, plan körbana |
| Djup dal eller ravin, även torr | Hög viadukt med höga, smala valv |
| Stor huvudväg (sällsynt) | Viadukt med porttorn vid ändarna |

Sten per trakt (till exempel Stone Bricks, Cobblestone och Andesite, eller biomens egen bergart). Broarna byggs av kod
som anpassar längd, höjd och antal valv efter platsen, inte av fasta mallar. Dagens gränser (vatten högst 32 brett,
däck högst 12 över vattnet) höjs. Vägarna i övrigt är upptrampad mark, med gles kullersten på huvudvägarna närmast städer och broar
(se *Beslut*). Stammarnas egna byggen ändras inte.

**Klart när:** närbilder av alla fyra typerna, från sidan, snett uppifrån och i ögonhöjd på bron, håller måttet mot
referensbilderna, och en gametest visar att man kan gå över.

## 2. Mark och berg

- **Brant mark blir berg:** lutningen styr materialet. Flackt får biomens mark, brantare får grovjord och grus,
  brantast får bergart i naturliga lager. Vid foten av stup läggs rasmassor.
- **Lugnare backar:** mindre 3D-brus på sluttningar utanför bergen, så att höjdkurvorna blir oregelbundna och färre i
  rad. Topparna (y 220–295) och stupen behålls.
- **Mjuka kanter:** där rader av steg ändå syns bryts de upp med tuvor, stenar och växter.

## 3. Floder

| Nivå | Innehåll | Bedömning |
|---|---|---|
| **A: formen** | Floden ligger kvar i havets nivå. Bredd och djup varierar. Flacka stränder och översvämningsäng i låglandet, grus- eller sandbank i innerkurvan och brinkar i ytterkurvan, klippväggar i stället för jordväggar i bergsdalar, forsar med block, delta vid mynningen. | Gör störst skillnad för arbetet. |
| **B: bäckar nedför bergen** | Bäckar börjar vid källor, följer terrängen nedåt på höjdkartan och slutar i en flod eller sjö, med grunda trappstegspooler och små fall. | Ger vatten som rinner från bergen. Delar grunden med vägarna. |
| **C: floder med riktigt fall** | Ett eget flodsystem där hela floder sluttar från berg till hav. | Kräver eget vatten ovanför havsnivån genom hela världsgenereringen. Stort arbete och stor risk för läckande eller hängande vatten. Rekommenderas inte nu. |

**Beslutat: A och B.**

## 4. Biomerna

Först fotograferas **varje** biom, moddens och vanillas, från marken och från luften. Varje biom bedöms på fem punkter:
markform, markblock, växtlighet, **ett eget kännetecken** (det som gör den rolig att hitta) och liv. Du får bilderna
och bedömningen innan något byggs om. Därefter görs 4–5 biomer per omgång.

Första idéerna för kännetecken, som inte är prövade mot bilder:

| Biom | Idé |
|---|---|
| Deciduous Forest | Gläntor och raviner med bäck |
| Hazel Meadow | Hasseldungar runt öppna ängsrum |
| Willow Fen | Slingrande vattenarmar mellan tuvor |
| Pine Heath | Sandåsar med hällar |
| Chalk Downs | Vita kritbranter mot vatten och torra dalar |
| Peat Bog | Gungflyn och gölar i kedjor |
| Slate Highlands | Skiffer i lutande lager och steniga pass |
| Limestone Karst | Slukhål, sprickor och bäckar som försvinner ner i berget |
| Marble Gorge | Trånga raviner med släta väggar |
| Ochre Badlands | Raviner, pelare och randiga platåer |
| Basalt Coast | Pelarklippor och strandgrottor |
| Reed Delta | Många flodarmar och låga öar |
| Glacial Moraine | Långa moränryggar och dödisgölar |
| Mammoth Steppe | Vida böljande fält och uttorkade flodfåror |

## 5. Faser

| Fas | Innehåll | Klart när |
|---|---|---|
| **0** | Höjdkartan och mätning av dess hastighet. Nya bilder av alla biomer, floder och stigar. | Du har sett bilderna och vi vet att grunden är snabb nog. |
| **1a** | Brotyperna som prototyper på utvalda platser. | Du har godkänt närbilderna. |
| **1b** | Vägplaneraren och det sammanhängande vägnätet, med broarna; sedan stammarnas vägar. | Gametest för lutning, test för att städerna hänger ihop, karta och bilder. |
| **1c** | Platser längs vägarna, i omgångar. | Närbilder per plats. |
| **1d** | Bykaravaner på vägarna, med vakter och facklor. | Gametest och bilder dag och natt. |
| **2** | Brant mark blir berg, lugnare backar. | Före- och efterbilder, höjdstatistiken för bergen oförändrad. |
| **3** | Flodernas form (A). | Bilder i lågland, bergsdal och mynning. |
| **4** | Bäckar nedför bergen (B). | Inget hängande eller läckande vatten på tre seeds. |
| **5+** | Biomerna, 4–5 per omgång. | Bilder per biom. |

Vägarna kommer först efter mätningen eftersom de är det tydligaste felet. De räknas ur världens brus och följer därför
med när markformen ändras senare.

## Spelserverns värld

AmandaTest behålls (beslut 2026-11-25). Allt här syns bara i **nya** chunks. Varje ändring av markformen (fas 2–3)
ger dessutom en synlig skarv där gammalt möter nytt, och gamla stigar möter inte nya. Fas 2 och 3 bör därför nå
spelservern samtidigt, så att det blir en skarv i stället för två.

## Beslut (användaren, 2026-11-30)

1. **Floder:** A och B (bättre form och bäckar nedför bergen). Inte C.
2. **Hav:** bryggor med hamnläge på var sida, inga färjor.
3. **Huvudvägarnas yta:** bred upptrampad jord ute i naturen, som glest övergår i kullersten närmast städerna och
   broarna. Stigar har ingen sten.
4. **Karavaner:** båda finns. Villager Caravans reser längs vägarna, och stammarnas Trader Caravans är kvar som i dag.

**Ordning** (Claudes förslag): broprototyper, vägnät, platser längs vägarna, bykaravaner, och därefter mark, floder och
biomer.

## Inget läggs på vägarna (TODO #50, v0.462.1)

Vägnätet räknas fram ur fröet men ritas sist (`Trails`, top_layer_modification), så växter, byggnader och strukturer
som kom före hamnade på vägen. En enda fråga, `Trails.onRoad(net, x, z, marginal)` (per chunk och marginal i cache,
samma bredder som vägen ritas med), ställs nu där varje sak bestäms (`RoadKeep`):

- **Features:** varje enskild placering (`FeaturePlacer`, i `FeaturePlacerRetrogenMixin`) hoppas över om den ligger på
  en väg. Växter och träd håller 1,5 block från vägkanten, byggande features (läger, hyddor, stenar, dekor) 10 block
  från vägens mitt. Undantag: det som lägger vägen eller jobbar på hela chunken (Trails, SmoothGround, RiverWater,
  OldWard, WardRoadside, Capital, TownLand m.fl.) och det som ligger under marken.
- **Strukturer:** `Structure.generate` (`StructureCapitalMixin` -> `CapitalSite.allows`) avvisar en start vars delar
  står på en väg (4 block marginal). Strukturer som vägarna leder till (`trail_connected`) undantas: vägarna planeras
  runt dem. Underjordiska strukturer undantas.
- **Egna platser:** Surt Lair väljer plats själv och hoppar över en plats på vägen.
- `Trails.clearOver` finns kvar för kronor och stammar som växer in från grannchunkar.
- Inte täckt: Waystones och Corrupt Waystones (par- och platsval ur fröet, utan vägnät), Wardens' Clearing och
  Old Ward har egna vägregler.
