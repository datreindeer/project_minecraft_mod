# En levande värld: stora önskelistan (2026-11-22)

> Status: **fas 1 byggd (v0.136.0):** F1 stockar, B7 multiplayer-sidan, B1 zontitel, B2 relationsflik, B4 anvil-hjul.
> **Fas 2 byggd (Servern lever):** A1, A2, A3, A9, se *Byggt i fas 2* under tabell A.
> **Fas 7 byggd (Vägar):** A5–A8, se *Byggt i fas 7* under tabell A.
> **F4 byggd (Ekens folk):** grupp vid varje Ancient Oak, Keeper med questlinje (omgjord 2026-12 till 6 steg som slutar i en ny helig lund och Friend of the Oak, `docs/oak-quest-plan.md`), relation, Ancient Ritual Knife (knivnivå 4) med fina delar; se *Ekens folk* i `docs/ages/01-stone-age.md`. Skärmbilder: `docs/shots/oak/` (oak_group, oak_keeper, oak_worshipper, oak_gatherer, oak_lightbearer_night, oak_quest_gui; questskärmen i alla lägen: oak_quest_current, _first, _focus_done, _two_rewards, _finished, _closed).
> **Stammarnas AI byggd:** C (hela) och B8 (tyst ljuduppsättning, ljudlista i `docs/tribe-sounds.md`), se *Byggt: stammarnas AI* under C.
> Resten är plan. Alla frågor besvarade 2026-11-22 (se *Beslut* längst ned). Byggs fas för fas;
> det som byggs förs också in i respektive åldersdokument (`docs/ages/*.md`).

Målet: världen ska kännas levande och dynamisk även när ingen är där. Stammar bygger, handlar och lever sina liv,
djur påverkar naturen, och döden blir ett ögonblick där stammen hjälper varandra.

Befintligt som det här bygger på: `Clans` (spelarstammar, Fire Pit som centrum), `CampAge` (lägrets zon, radie 24),
`Tribe.REPUTATION` (NPC-stammars relation, idag **per spelare**, -100..100), `TribeVisits`/`Settlements`/`Raids`,
`Trails` (förgenererade stigar), `WagonEntity`, `FallingTreeEntity`/`TreeFelling`, `CarcassEntity`/`CarcassHauling`,
`Gemstones` (med flawless), `KnifeItem` (tier 1–3), Clay Kiln som redan smälter guld vid 1100°.

---

## A. Servern: världen lever vidare

| # | Sak | Plan |
|---|---|---|
| A1 | Tiden går när servern är tom | Kalendern och dygnet fortsätter. Vanillas `pause-when-empty-seconds` sätts till 0 (eller kringgås), så forceladdade chunks tickar. **Ändrar ett tidigare beslut** (se fråga 1). |
| A2 | Fire Pit forceladdar | En stams Fire Pit forceladdar chunken den står i + de 8 runt om (3x3, täcker zonen på radie 24). Grödor, djur, ugnar osv. rullar på. Släpps när stammen upplöses/flyttar. |
| A3 | Inga besök/raider utan spelare | `TribeVisits` och `Raids` hoppar över ett läger där ingen stammedlem står inom zonen. |
| A4 | Relation per stam (byggd) | `REPUTATION` flyttas från spelare till spelarstam: alla i stammen delar relationen. Spelare utan stam har sin egen som idag. Gamla värden slås ihop vid uppgradering (se fråga 3). |
| A5 | Vägbygge | Vid **Friendly** eller högre kan man be NPC-stammens ledare (dialog) bygga en väg. Man får en **Road Marker** (banner) och sätter den där vägen ska sluta. Stammens folk går ut, hugger/gräver material, och bygger en stig (1–2 block bred, grus/trampad jord). Undviker att förstöra spelarbyggen (inga block som spelare satt rivs; vägen går runt). Broar bara när det inte går runt. |
| A6 | Handelsväg | Vid högre relation (t.ex. 60+) kan stigen uppgraderas till en bred handelsväg (3–4 block, upptrampad mark i biomens stil). Samma process. |
| A7 | Inga stup | Vägbyggaren lägger trappor/slabs där höjden ändras mer än 1 block. Samma regel läggs in i `Trails` (förgenererade stigar). |
| A8 | Forceladdad handelsväg | En NPC-stam med handelsväg till en spelarstam forceladdar sin bas (3x3) och chunksen vägen går över, så bygge och handlare rör sig även när ingen är där. |
| A9 | Prestanda | Max ~10 spelare. Forceladdning bara för: spelarstammars Fire Pits, NPC-stammar med handelsväg, och vägchunks **bara medan någon rör sig/bygger på vägen** (handlare eller byggare). Vägchunks laddas i ett "fönster" runt de NPC:er som är ute, inte hela vägen hela tiden. Tickhastighet för slumpticks/entiteter i tomma forceladdade chunks behålls som vanilla. Mäts med `/tick query`/MSPT innan vi släpper det. |
| A10 | Levande natur | Djur betar gräs (gräs → jord, växer tillbaka), hjortar/älgar äter av unga träd och buskar, **bävrar** (ny djurart) fäller träd vid vatten och bygger dammar, vildsvin bökar upp jord, fåglar sprider bärbuskar. Fler förslag läggs till efter hand. |

### Byggt i fas 2 (Servern lever)

- **A1** (`EmptyServer`): en tom dedikerad server pausar inte (`pause-when-empty-seconds` sätts till 0 vid start) och kör
  på **10 TPS** tills någon loggar in. Hela världen går i halv takt, så ett speldygn = 2 h. Valt framför att bara halvera
  klockan: då hade grödor, ugnar och förskämning (räknas i game ticks) gått dubbelt så fort mot kalendern, och en tom
  server gör nu halva jobbet. Forceladdade chunks tickar som vanligt, bara mer sällan. Gäller inte singleplayer eller
  gametestservern. En op:s egen `/tick rate` lämnas i fred.
- **A2** (`Clans.keepPitsLoaded`, var 5:e s): varje stams Fire Pit forceladdar 3x3 chunks med NeoForges `TicketController`
  (`mechanical:tribe_pit`, ägare = pit-positionen). Biljetterna sparas av NeoForge; vid start släpps de som inte hör till
  någon stams pit (`Clans.validateTickets`). Släpps när stammen upplöses, Fire Pit:en flyttas eller försvinner (då står
  stammen utan centrum, som efter en flytt-röstning). Radien är `Clans.LOAD_RADIUS` (2 = 5x5, både vanlig och stor Fire Pit).
  Ingen naturlig mob-spawn i chunksen.
- **A3** (`Clans.someoneHome`): besök och räder hoppar över ett läger där ingen medlem av stammen vars Fire Pit ligger i
  lägret står inom 24 block. Ett läger som ingen stam har kräver någon spelare inom 24 block.
- **A9:** bara stammarnas Fire Pits forceladdar än så länge. Mätt 2026-11-22 på en tom dedikerad testserver (ny värld,
  10 TPS, `/tick query`, 3x3 chunks per läger med vanlig terräng och djur, utan byggen eller gårdar): inga läger
  0,2 ms/tick, 4 läger 0,4 ms, 10 läger 0,8 ms (P99 1,5 ms) av 100 ms budget. Speltiden gick 300 ticks på 30 s (halv takt).
### Byggt i fas 7 (Vägar)

- **A5** (`people/RoadBuilding.java`, `RoadMarkerItem`, `RoadBuildGoal`): vid Friendly får grannlägrets ledare och handlare
  knappen *Build a road*; man får en **Road Marker** och sätter den där vägen ska sluta (högst 1000 block från lägret).
  Två av lägrets folk bygger en 2 block bred stig ruta för ruta. Rutten planeras med A* 96 block runt
  fronten (v0.233.0; 24 rutor byggs innan den planerar om) och håller sig till **plan mark, även med omväg**: ett steg upp
  eller ner kostar som 8 plana block extra, och mark som lutar bredvid vägen, stup, raviner och hål (4+ ner inom 7 block),
  väggar, vattenkanter och byggen intill kostar också. Pucklar och gropar på 1-2 rutor jämnas bort. Spelarbyggen och allt
  som inte är naturlig mark är förbjudet, och vid själva bygget lämnas en kolumn med något byggt i. Vatten korsas på en
  plankbana bara när det inte går runt. Vägjobben sparas (SavedData `mechanical:roads`).
- **Pris (bestämt av Claude, kan ändras):** gratis upp till 500 block, sedan **1 Silver Coin per påbörjade 50 block**
  (max 10), handelsvägen **dubbelt**. Gold Coin räknas som 10 Silver, växel i silver. Längden är fågelvägen läger → markör.
- **A6:** vid rykte 60 och en färdig stig (din eller din spelarstams) knappen *Trade road*: samma rutt byggs om till en
  bredare, upptrampad väg. Byggt 2026-11-23 (v0.181.0), ersätter stenvägen; gamla stenvägar räknas fortfarande som väg.
  Hur vägarna ser ut (båda sorterna, v0.179.1): ett **upptrampat spår, ingen sten**. Rutten slingrar sig
  (A* dras mot en mjukt slingrande linje upp till 4 block åt sidan, så även en väg över slätt mark böjer sig), bredden
  vandrar (stig 2–3, handelsväg 3–4). Vägen läggs med en fyrkantig pensel (2x2 stig, 3x3 handelsväg), så det blir inga
  luckor i svängar, och **varje kolumn i vägen blir väg** (v0.233.0: inget gräs, inga gräspucklar mellan hjulspår, inga
  gruskorn på gräsmark). Kanterna är ojämna genom en extra kolumn på ena sidan där ett brus säger det. **Alla vilda växter**
  (gräs, blommor, buskar, svampar, plantor; aldrig grödor) tas bort på vägen och 1-2 block bredvid. Marken är
  fläckig av fullhöga jordblock i brusfläckar, aldrig ränder (`RoadBuilding.palette`; marken 4 block ut på var sida röstar,
  och sand, snö m.m. gäller bara när den är i klar majoritet mot vanlig mark, annars biomen): Coarse Dirt, Rooted Dirt och
  Packed Mud på gräs; Coarse Dirt, Podzol och Rooted Dirt i taiga; Packed Sand och Sand i öken (Packed Red Sand och Red
  Sand i badlands) med strödda Coarse Dirt, grus och lite
  Packed Mud, mörkare i två brutna hjulspår; Packed Mud, Rooted Dirt och Coarse Dirt i träsk; Packed Snow i snö, med jord
  i hjulspåren och snön som låg där tillbaka (lika djup på kanterna, 2 lager mindre på spåret); Loess och Peat blandas in
  där de är traktens mark, Chalk Block bara som enstaka korn. En skärning i en backe mjukas upp: kolumnen närmast vägen blir en slab av sin egen mark ett
  halvsteg över vägen och nästa kolumn ett helt block över, så det blir trappsteg i stället för en vägg; där vägen ligger
  ett block över marken får marken bredvid en slab. Fyllning Dirt (Sand i öken). Över vatten plankor på stigen och en
  kavelväg av stockar på tvären på handelsvägen (gran i kall trakt, annars ek).
- **A7:** vägen ändras högst 1 block per ruta och aldrig två rutor i rad (skär in i backar, fyller över gropar), så varje
  stigning blir en slab och sedan hela blocket. Varje steg får en slab av
  vägens egen mark (Coarse Dirt Slab, Sand Slab, Grass Slab, Dirt Slab ...), ett halvsteg på var sida. `Trails`: där marken
  längs stigen stiger 2+ block läggs en jordtrappa (Coarse Dirt/Dirt Stairs) på den lägre rutan, och stigarnas mitt är
  fullhög jord (Coarse Dirt, Rooted Dirt, Packed Mud, lite grus) i stället för Trodden Path.
  Över en å i en skärning spänner `Trails` en hög gångbro i strändernas höjd (räcke, stolpar), och stigar till en Tribe
  Village eller Ancient Oak går runt palissaden/stammen till porten (v0.182.0, se `docs/biomes.md`).
- **A8/A9:** fönster av 3x3 chunks runt varje byggare, och under bygget 13x13 runt fronten så att rutten ser 96 block
  (`mechanical:road_window`, följer med varje sekund);
  en stam med färdig handelsväg forceladdar sitt läger 3x3 (`mechanical:road_base`) och dess handlare följs av fönstret
  tills de är hemma. Byggarna arbetar på dagen och går hem till kvällen (v0.234.0). MSPT inte mätt för vägar ännu.

- Obs: lägerålder (`CampAge`) räknas för brinnande eldar i laddade chunks, så en eld i en stams forceladdade läger åldrar
  lägret även när ingen är där.

## B. Klienten: visa världen

| # | Sak | Plan |
|---|---|---|
| B1 | "Du går nu in på X:s mark" | När man går in i en stams zon (spelarstam eller NPC-stam) visas en titel i stamsidans stil med namn, färg och er relation (t.ex. "Friendly 45"). Visas en gång per inträde. |
| B2 | Relationssida | En ny flik på stamsidan (`G`): alla NPC-stammar man känner till med relation, och andra spelarstammar. Se fråga 5 om NPC↔NPC och spelarstam↔spelarstam. |
| B3 | Squid-carcass hänger fel | Bugg: vänd modellen rätt. |
| B4 | Smithing Hammer-val på anvil | Shift+högerklick öppnar ett **radialt val** (hjul runt hårkorset) med ikon för varje smidesform, i stället för texten under. |
| B5 | Vedhög ramlar fel | Bugg: ved landar på fel sida av toppen. Fixa fallordningen. |
| B6 | Blod i hagen | Bugg: tama djur sprider blod utan att vara skadade. Hitta orsaken (troligen trängsel-/kvävningsskada eller blodsdroppar från hunger). |
| B7 | Multiplayer-sidan | Servrar med moddet visar en detaljerad rad i Tab-stil: säsong och datum, världsålder, antal stammar, spelare online per stam. Data skickas i serverns status-svar. Servrar utan moddet ser ut som vanligt. |
| B8 | Eget ljud för stammar | Inte villager-ljud. Se fråga 11. |

## C. Stammarnas folk (stor AI-uppgradering)

- Går aldrig in i Fire Pit/campfire (pathfinding-straff och stannar vid kanten).
- **Vid besök hos spelare:** alla sätter sig runt elden i stället för att vandra. Finns vatten nära går fiskarna dit och fiskar,
  och några av de andra följer med och sätter sig vid vattnet. Ledaren reser sig ibland och går fram till en spelare i stammen.
- **Idle-animationer:** sitta och tälja, kolla vapnet, rota i väskan, äta, prata med varandra (vända sig mot varandra, gestikulera),
  sträcka på sig, värma händerna vid elden.
- **Natt:** alla utom krigarna lägger ut en Straw Bed på marken nära elden och sover till morgonen. Krigarna vaktar.
- **Hem före mörkret (v0.234.0, `NightHomeGoal`):** från kvällen (10500) släpper lägerfolk mer än 20 block från elden
  ärenden och vägbygge och går hem. Kommer de inte fram (ingen framgång på 20 s av natten, eller ute 90 s av natten)
  flyttas de hem till elden. Inte för räder, besökare, karavaner, Miner, Oak Folk. Oladdade chunks tickar inte, så den som
  står i en sådan går (eller flyttas) först när den laddas.
- **Gräver sig upp (`DigOut`):** den som är instängd i ett hål (kan inte gå någonstans) i 5 s gräver ett trappsteg i
  sekunden uppåt. Bara naturlig mark, sten, växter och löv, aldrig byggen, och aldrig intill vatten eller lava.
- **Ny ledare (v0.234.1):** dör ledaren eller lägrets Elder utses en ny (en kvarvarande Elder först, annars den
  närmaste). I läger och besök blir den nya **Elder** (namn, stav, kappa, banner, byteshandel). Ett läger (även med en enda kvar)
  som varit utan Elder i ungefär 2 minuter utser också en. Bara bland dem i laddade chunks; en Elder som är
  oladdad så länge kan därför ge lägret två. Inte för räder, karavaner, Miner, Oak Folk.
- **Dygnsrytm i byn:** morgon (äta, sträcka), dag (arbeta: hugga, samla, fiska, bygga), kväll (samlas vid elden), natt (sova, vakter).
- **Försvar (byggt):** besökande stammar hjälper till mot monster och raiders vid ens eld (krigarna slåss, de andra flyr till elden).
- **Carcass som gåva (byggt, en gåva per dag och stam räknas):** lämnar man en carcass hos en stam (Neutral eller högre) ses det som en generös gåva (+relation, mer för större djur). Under Neutral ses det som ett hot (-relation, krigarna blir vaksamma).

### Byggt: stammarnas AI

- **Eld:** Campfire (även släckt) och Fire Pit ger `PathType.FIRE` (CampfireBlockMixin, FirePitBlock), så alla mobs undviker
  dem och stamfolk (FIRE = -1, granne till eld 16) går runt och stannar vid kanten.
- **CampLife** (en per person): sittplats runt elden (gyllene vinkeln efter id), idle-handlingar (synkas som ett tal till
  klienten, poseras i `TribeIdlePoses` efter `HumanoidModel.setupAnim`), Straw Bed på natten (fot 3 block från elden, huvud
  bort från den; tas bort när de vaknar), krigarnas vakt (Hunter och Guard, sex block ut, byter post var ~30 s).
- **DailyRhythmGoal** (prioritet 4, lägerfolk med hem): morgon 0–1500 på klockan (äta, sträcka), dag 1500–10500 (arbetsmålen
  som förut), kväll 10500–12500 (sitter vid elden), natt (sover/vaktar). Inte för räder, besökare, ärenden, karavaner, Miner.
- **VisitRest** (från VisitGoal, AT_CAMP/STAYING): alla sitter vid elden; fiskare fiskar vid vatten inom ~16 block
  (FishGoal återanvänds), var tredje icke-krigare sätter sig bredvid en fiskare; ledaren går fram till en spelare ungefär en
  gång per minut. Beviljad natt (STAYING): sover på Straw Beds, krigarna vaktar.
- **B8:** `TribeSounds` (ambient, hurt, death, greet, trade) med tomma `sounds`-listor i sounds.json: tyst tills filerna finns.
- Gametester: `tribe_fire_path`, `tribe_visit_sit`, `tribe_night_camp` (TribeAiTest). Skärmbilder: `docs/shots/tribeai/`.

## D. Vagn, hästar och djur

| # | Sak | Plan |
|---|---|---|
| D1 | Vagnen som en enhet | Hästarna är fast i vagnen (ingen lead som kan lossna). Häst 2 följer häst 1 exakt, vagnen följer hästarna som en stel enhet, ingen kollision mellan dem. |
| D2 | Spänna fast | Rid häst 1 eller led den med lead till vagnen och klicka på vagnen → låst i första spannet. Samma för häst 2. Shift+högerklick på en spänd häst släpper den. |
| D3 | Tyngd och trötthet | Hästen får en "ork"-mätare. Last (vagn, carcasses, trä, ryttare) sänker farten lite och tömmer orken snabbare. Trött häst går långsammare; helt slut stannar den, kastar av ryttaren och lägger sig. Vatten (hink eller att den går ner till vatten, utan att simma) och vila fyller på. |
| D4 | Små carcasses på hästen | De man bär på axlarna kan hängas på hästens sidor (en per sida). |

**D1–D4 byggt** (`WagonEntity`, `HorseWork`, gametester `HorseWorkTest`). Detaljer i [ages/02-bronze-age.md](ages/02-bronze-age.md)
(*Den tama hästen*: ork, kroppar på sidorna) och [ages/03-iron-age.md](ages/03-iron-age.md) (*Spannet*). Avvikelser: "lägger
sig" ritas bara på den tama hästen (andra hästar stannar men står kvar); andra hästen placeras av servern, så på klienten
kan den släpa en bråkdel efter i full galopp.
| D5 | Tama djur trampar marken | Där många tama djur går: gräs → jord → coarse dirt → mud (när det regnar) → packed mud (när det torkar). Byggs på `TrampledPaths`. |
| D6 | Feeding Trough | Tama djur och hästar behöver mat och vatten. Utan det dör de inte, men går långsamt (ny trött-animation) och vill inte para sig. **Feeding Trough** som man fyller med hink (vatten) eller mat (rätt mat per djur). Flera tråg bredvid varandra blir ett större. Vattnet räcker länge. Ät-/drick-animationer. |

## E. Döden, att bli nedslagen och att vakna

**Byggt (fas 7, `clan/Downed`, `client/DownedClient`):** som nedan och i besluten. Detaljer: nedslagen ligger i vanilla-posen
SLEEPING (kroppen utsträckt, egna arm- och benställningar), med ett halvt hjärta som inte läker; klockan står still medan man
bärs; bäraren bär med samma armställning som en carcass på axlarna och den nedslagna rider på hen (spelare kan annars inte
ridas, `EntityRideMixin`). Ge upp = håll R 1,5 s, hjälpa upp 3 s, återuppliva 3 s, vakna 4 s. Att logga ut nedslagen är att
dö. Andlig form slutar också vid död. Kvar: i vatten kan en nedslagen fortfarande simma lite (fart-attributet styr inte
simning), och Q (släppa item) spärras bara på klienten.

- **Nedslagen (downed):** vid 0 liv lägger sig spelaren på marken (egen modell/pose). Man ser och kan vrida kameran, men synen blir
  sämre och blodigare med tiden. Inga items, ingen hotbar eller inventory. På skärmen: "En stammedlem kan hjälpa dig upp" och
  "Håll [tangent] för att ge upp" (respawn). Efter ~1 minut dör man (se fråga 8).
- **Hjälpa upp:** en stammedlem shift+högerklickar och håller; en animation som tar några sekunder och avbryts av slag.
  Sedan bär hjälparen den nedslagna på axlarna (som en carcass), kan lägga ner den, och på en säker plats hålla en tangent för att
  **återuppliva**. Den nedslagna vaknar med 2 hjärtan och behåller sitt inventory. Bara död/ge upp tappar allt.
- **Vakna utan säng (world spawn):** tredjepersonskamera, man ligger på marken, ögonen öppnas långsamt (fade/blink), reser sig, sedan
  förstaperson och styrning. **Andlig form** i 2 minuter eller tills man slår/interagerar: osynlig för mobs.
- **Vakna i säng:** samma animation fast i sängen, utan andlig form.

## F. Nya saker

| # | Sak | Plan |
|---|---|---|
| F1 | Dra fällda träd | Se fråga 6. Grundidé: ett fällt träd är en **stock-entitet** (block som hör ihop). Man drar i rotänden (rep/lead?), stocken "sugs ihop" till en lång stock. Tyngre ju större; stora träd kräver flera spelare. Kan yxas/sågas av block för block, då delas stocken. Max längd för att få plats i vagnen (lite överhäng, vagnens bakgavel tas bort i modellen). |
| F2 | Sawmill (ångåldern) | Multiblock (lång bädd med sågblad) driven av vattenhjul. Man drar in hela stockar. Snabbare och ger mer plankor och bark än handsågning. |
| F3 | Kolsvarta grottor | Bara lava, kristaller och ljuskällor man själv sätter lyser. Se fråga 7. Byggt: under jord (himmelsljus ≤ 2 vid ögonen och 8+ block värld ovanför) tas ljusgolvet bort och Brightness ersätts av ett fast värde (svart förblir svart, ljuskällor lyser upp omkring sig), tonas på 2 s. Se [underground-plan.md](underground-plan.md) avsnitt 4. |
| F4 | Ancient Oak-dyrkare | Ny folkgrupp vid Ancient Oaks, i gröna naturfärgade kläder. Tre sorter: **samlare** (kniv + korg, plockar bär och svamp, planterar nya buskar och svampar i tomrum runt trädet, flera sorter), **bedjare** (sitter och ber till trädet), **ljusbärare** (går runt med tända ljus, ny animation). **Ledaren** har en krona av giant deer-horn, speciella kläder och en magisk stav med gröna partiklar och sken. Högerklick öppnar en ny GUI med en **questlinje** som delas av hela stammen. Uppdrag: samla items m.m., allt svårare. Högre uppdrag ger unika items, bl.a. **Ancient Ritual Knife** (bästa kniven, högsta slaktgraden). Se fråga 9. |
| F5 | Crop Stakes | Grödor med crop stakes växer snabbare (förslag +25 %). Byggt: +25 % tillväxt (`Farming.STAKED_GROWTH`). |
| F6 | Rock-items | En Rock för varje ny stensort (från world-materials-plan) som saknar en. Byggt: 21 nya Loose rocks + Rock-items (gen_stone_rocks.py). |
| F7 | Mold Chest | En kista som bara tar emot clay molds. Byggt: Mold Chest, 27 platser, tagg `#mechanical:molds`. |
| F8 | Spärra fler vanilla-recept | String → Wool tas bort. Gör en genomgång av alla vanilla-recept som kringgår moddets progression och spärrar dem (listan förs in i åldersdokumenten). |
| F9 | Satchel-uppgradering | Se fråga 10. Byggt: Tool Loops ger en Leather Satchel 3 verktygsplatser (`mechanical:satchel_tools`), Steel-Frame Pack 5x5 med öglor (04-steel-age.md, avsnitt 2). |
| F10 | Guld och smycken | Ett nytt multiblock för **guldgjutning** som byggs med stål. En **Jeweler's Bench** som gör smycken av guld + gemstones, till ring-/halsband-slotsen. Vanliga stenar ger små fördelar (skydd mot kyla osv.), **flawless** ger riktiga fördelar. Se fråga 10. Byggt: Steel Casting Table intill en Clay Kiln på 1100° gjuter Gold Ring Blank / Gold Chain, Jeweler's Bench fattar stenen med mejsel; bonustabell i 04-steel-age.md avsnitt 2. |
| F11 | Dirt Slab | Kan bli grass/path/snötäckt som ett vanligt dirt block. (Mjukare worldgen med slabs väntar, tveksamt.) Byggt: Dirt Slab, Grass Slab, Dirt Path Slab. |
| F12 | Stor Fire Pit (Iron/Steel) | Uppgradering till 3x3. Brinner längre och effektivare, mycket större rökpelare. Uppgraderingen fungerar som ett multiblock: den säger vad som står i vägen och växer åt det håll som är ledigt. Fire Grate, Tripod och Kettle får nya större modeller. Man kan hänga ett helt flått djur över elden → mycket cooked food. Ger också fördelar framåt (se fråga 12). Byggt: Steel Hearth Ring, växer åt fritt håll, hel stek, större Tripod/Kettle, 5x5 forceload, 2 band åt gången, `Clan.isBigPit()` (04-steel-age.md, avsnitt 2). |

---

## Förslag på ordning (faser)

1. **Snabba buggar:** B3 squid, B5 vedhög, B6 blod i hagen, F5 crop stakes, F8 vanilla-recept, F6 rocks, F7 Mold Chest, F11 Dirt Slab.
2. **Servern lever:** A1, A2, A3, A9 (forceladdning och tid).
3. **Vagnen:** D1, D2, sedan D3, D4.
4. **Relationer:** A4, B1, B2, C (gåvor, försvar).
5. **Stammarnas AI:** C (sitta, sova, idle-animationer, dygnsrytm), B8 ljud.
6. **Döden:** E.
7. **Vägar:** A5–A8.
8. **Smide och fire pit:** B4 anvil-hjul, F12 stor Fire Pit, F9 satchel, F10 guld och smycken.
9. **Djur och natur:** D5, D6, A10 (bävrar m.m.).
10. **Ancient Oak-dyrkare:** F4.
11. **Träd och såg:** F1, F2 (F2 när ångåldern finns).
12. **Multiplayer-sidan:** B7. **Grottor:** F3.

## Beslut (2026-11-22)

Gäller före tabellerna ovan där de skiljer sig.

| Fråga | Beslut |
|---|---|
| Tom server (A1) | Tiden går vidare i **halv hastighet** när ingen är online (ett speldygn = 2 h). Ersätter beslutet i `seasons-and-tribes.md` om att tiden står still. |
| Fire Pit forceload (A2) | 3x3 chunks. Stor Fire Pit: 5x5. |
| Relation per stam (A4) | Vid sammanslagning får stammen **medelvärdet** av medlemmarnas relationer. |
| Vägar (A5–A6) | Max **1000 block**. Gratis under 500 block, längre än så vill de ha betalt i silver/guld (Silver Coin/Gold Coin). **Pris (Claude, fas 7):** 1 Silver Coin per påbörjade 50 block över 500, handelsväg dubbelt. |
| Relationssidan (B2) | Bara er relation till varje NPC-stam. Inga nya NPC↔NPC- eller spelarstam↔spelarstam-relationer. |
| Dra träd (F1) | **Allt på en gång:** alla fällda träd blir stock-entiteter med gravitation som kan dras och yxas/sågas av (delas). Man drar med **lead i rotänden**; flera spelare kan sätta var sin lead och dragkraften läggs ihop. |
| Grottor (F3) | Spelarens Brightness (gamma) ignoreras under jord. Glow Lichen m.m. lyser som idag. |
| Nedslagen (E) | Dör efter ~1 minut utan hjälp. Mobs ignorerar nedslagna (spelare och raiders kan avsluta). Ingen stammedlem online eller singleplayer → dör direkt. |
| Dyrkarna (F4) | 10–15 uppdrag. Har en relation till stammen som andra NPC-stammar och kan bli fientliga (skada trädet/dem); dålig relation stänger questlinjen. Belöningar: Claude föreslår en lista för godkännande. **Ancient Ritual Knife** ger en **ny slaktnivå**: finare delar (t.ex. sener, organ, troféer) som bara den kniven kan ta. **Bestämt (fas 10):** 12 uppdrag, belöningarna i tabellen *Ekens folk* i `01-stone-age.md` (unika: Verdant Staff, Mistletoe Charm, Ancient Ritual Knife); kniven är knivnivå 4 (`KnifeItem.RITUAL`), fina delar Animal Heart, Fine Sinew, Trophy Skull. Questlinjen stängs för gott vid fientlig (−40). **Omgjord 2026-12:** 6 steg, se `docs/oak-quest-plan.md`. |
| Satchel (F9) | Satchel kan uppgraderas med **fack för verktyg** (de nya, som Saw, Tongs osv.). Sedan en ny större väska, **5x5**, av läder + stål (Steel, slutet av järnåldern). |
| Guld (F10) | Clay Kiln smälter guld som idag. Det nya multiblocket (byggs med stål) behövs för att **gjuta** smyckesämnen och andra guldföremål. |
| Smycken (F10) | Claude föreslår en bonus per gemsort i vanlig och flawless, för godkännande innan bygget. **Bestämt (nattkörningen):** en egenskap per sten (t.ex. Ruby +1/+4 Max Health, Sapphire +0,5/+2 Armor, Garnet/Amber/Citrine värme 5 %/15 %), Flawless ungefär 4× vanlig; hela tabellen i `03-iron-age.md` 4b och `Jewelry.BONUSES`. |
| Ljud (B8) | CC0-ljud från freesound.org (.ogg), med källa och licens noterade. |
| Stor Fire Pit (F12) | Kommer vid **Steel**. Ger forceload 5x5, fler besökande band kan stanna samtidigt, och krävs för senare stamfunktioner. |
| Återuppliva (E) | Säker plats = inga fientliga mobs eller raiders inom ~16 block, och bäraren har inte tagit skada de senaste 10 sekunderna. Gäller var som helst. |
| Bete (D6, A10) | Betande djur (kor, får, hästar, getter) som går på gräs blir mätta av det. Feeding Trough behövs i hagar utan gräs och för vatten. |
| Natur i zoner (A10) | Bävrar, bökande vildsvin och bete sker **överallt**, även i spelarstammars zoner. Man får stängsla eller jaga bort djuren. |
| Vanilla-recept (F8) | Claude går igenom alla vanilla-recept och visar en lista med vad som spärras och varför. Inget tas bort före godkännande. **Gjort (nattkörningen):** String → Wool och guldverktygen spärrade, resten lämnat eller listat som osäkert i `docs/vanilla-recipe-review.md`. |
| Nattkörning (2026-11-22) | Claude går igenom faserna i ordning utan att vänta mellan dem. Det som skulle godkännas (smyckesbonusar, dyrkarnas belöningar, vägpris, receptlistan) **bestämmer Claude och dokumenterar** så att det kan ändras efteråt. Varje fas får en commit och en ny version, men pushas inte. Varje fas testas med gametester och skärmbilder. En fas som inte går igenom läggs på en egen gren, och arbetet fortsätter med nästa. |
| Ljud (B8), natt | Claude väljer CC0-ljud på freesound och listar länkarna. Stammarna är tysta i stället för att låta som villagers tills filerna är nedladdade. |
| Nedslagen-tangent (E) | En egen tangent, **R** som standard. Den används för att ge upp och för att återuppliva. |
| Bäverdamm (A10) | Ett nytt block, **Beaver Dam**, av pinnar och lera. Det håller undan vatten och ger Sticks och lera när det bryts. |
| Crop Stakes (F5) | +25 % tillväxt. |
| Sawmill (F2) | Väntar tills ångåldern finns. |
| Ordning | **Ändrat 2026-11-22:** ny fas 1 = F1 stockar, B7 multiplayer-sidan och GUI-ändringarna (B1 zontitel, B2 relationsflik, B4 anvil-hjul). Sedan faserna ovan i ordning. |
