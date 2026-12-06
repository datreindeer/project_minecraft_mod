# Huvudstaden, Capital (#24)

Status: **grovbygget är klart och ligger i main (v0.345.1, pushat 2026-12-06): mur, portar, vattenportar, bred flod, egen biom, gator, ramper, broar och tomter. Nästa steg: seed-svep, sedan distrikten.** Besluten är användarens. Det märkta *(förslag)* är Claudes.

## Beslut
| Område | Beslut |
|---|---|
| Antal | En per värld, 3 000–8 000 block från spawn |
| Hitta dit | Rykten från borgmästarna |
| Storlek | 800×800 eller mer innanför muren |
| Layout | Helt handritad, samma stad i alla världar |
| Stil | Olika per distrikt (t.ex. hamnen i trä, adeln i vit sten, slottet mörkt och mäktigt) |
| Biom | Egen biom. Muren börjar vid biomgränsen och går hela varvet runt |
| Mur | Oregelbunden efter terrängen, raka murstycken mellan torn |
| Mark | Nivåer: hamnen lägst, slottet högst på en kulle |
| Vatten | En flod rakt igenom, in och ut genom muren, med hamn längs floden |
| Hamn | Man kan resa med båt härifrån till andra platser |
| Distrikt | Slott, shop district, hamn, Melee/Archery/Magic Guild, adelskvarter, slum, torg, värdshus, arena, tempel, bibliotek, katedral med kyrkogård, kloaker/katakomber/tjuvmarknad |
| Shops | Alla vanliga shopkeepers, unika butiker, bank/växling, beställningar hos hantverkare |
| Liv | Många invånare syns, men bara de nära spelaren är aktiva |
| Vakter | Svarta riddare: mörk rustning med egna modeller, långsvärd, sköld, crossbow |
| Skydd | Inga block kan brytas eller sättas |
| Event | Dygnsrytm, turneringar, högtider och parader, belägring |

## Byggt (v0.331.0)
- **Plats:** regionmotorn väljer platsen från seeden, på en flod (se "Floden genom staden"; 3 600–7 400 block från
  spawn, torr och ganska jämn mark). Capital är ett nav i vägnätet. Vägarna slutar vid portarna, och muren är ett hinder som vägar går runt.
- **Muren:** `CapitalRing` (radie 560, gång 40 över marken) skapas **med världen, chunk för chunk**, som vägarna
  (`CapitalFeature`, sista dekorationssteget). Alla höjder kommer från terränggeneratorn, så varje chunks del av mur,
  portar och mark beror bara på seeden, oavsett i vilken ordning chunks skapas. Bygget är uppdelat i steg (torn, mur,
  porthus...). Ett steg räknas ut en gång och sparas per chunk i en begränsad cache, och varje chunk skriver sin del.
  Ljuset räknas av spelet som för all annan worldgen. Loggen visar ms per chunk och per steg.
- **Innanför:** inget växer eller genereras innanför muren, i ett band runt den (cirka 40 block ut från murlinjen) eller
  vid portarna (träd, plantor, stenblock, sjöar, snö och modens dekorationer stoppas där; malm och grottor finns kvar).
  Marken formas efter planens nivåer. Där ska staden byggas.
- **Portar:** porthus med två torn, gjutpall och portcullis, och en slingrande stenväg ut med stenbro över vattendrag.
  Alla portar är **stängda**: vinschen är låst (`GateWinchBlockEntity.locked`).
- **Vakter:** `CapitalGuard`. Två Capital Guards står vid varje port och en Capital Guard Captain framför porten
  (`CapitalGate`). Högerklick på kaptenen ger "huvudstaden är stängd tills vidare" och advancement *The Gates Are Shut*.
- **Capital Emblem:** en krönt guldtorn på en blå sköld med guldkant (`scripts/capital_emblem.py`, samma blått och guld
  som vimplarna). Det finns på vakternas sköldar, tabarder och kaptenens kappa, och som Capitals ikon på kartan och i dashboarden.

## Ritning 2 (godkänd 2026-12-04)
![Toppvy](concept/capital_map_v2.png)

Skapas av `scripts/gen_capital_map.py` (koordinater i block, origo mitt i staden). 1170×1162 block, yta som 1072×1072,
mur cirka 3 950 block. Fyra landportar, två vattenportar, nivåer +0 till +46. Biomerna runt om är ett förslag.
Nytt mot [förslag 1](concept/capital_map.png): större slott med yttre och inre borggård och egen port, rak paradgata,
egen stil per distrikt, tempel i park och hantverkarmarknad i öster, saluhall och hantverksgator, Magic Guild på egen
höjd, fängelse, småtorg med brunnar och en förgård utanför Kungsporten för dem utan tillträde.

## Planen som data (v0.333.0)
`scripts/gen_capital_map.py` ritar kartan och skriver samtidigt det spelet bygger efter, så ritningen finns bara på ett ställe:
- `data/mechanical/capital/plan.json`: murens 21 hörn, portarna A–D (vid ett hörn), de två vattenportarnas murstycken,
  landmärkena 1–29 med namn och läge, och namnen på nivåer, marktyper och distrikt.
- `data/mechanical/capital/plan.png`: en pixel per block (1218×1210, från x0/z0 i json). R = marknivå över floden
  (0, 6, 14, 24, 30, 36, 46, och 255 utanför muren), G = marktyp (ground, water, quay, street, square, green, building, pier,
  bridge), B = distrikt (common, castle, noble, scholar, craft, east, harbour, slum, magic).
- `CapitalPlan` läser in båda (`level`, `kind`, `district`, `radiusAt`). `CapitalRing.layout` sätter ett stort torn på varje
  hörn, runda torn emellan (högst cirka 72 block isär) och portarna där ritningen har dem. Vägnätet följer samma murlinje.
- Vattenportarna byggs med floden, se nedan.
- Floden ligger i planen på sina terrassers nivå (+6 och +14 i norr). Markformningen sänker den och lägger kajer.

## Marken formad (v0.334.0, ändrad efter provkörning)
- `CapitalGround` formar varje chunk direkt efter att den tömts: höjd = bas + planens nivå, **ända fram till muren**
  (ingen naturlig remsa och ingen övergång längre).
- Basen är flodens vattenlinje: medianen längs muren av (fältets mark strax utanför − planens nivå strax innanför), så
  staden möter landet runt om så nära planen tillåter. Räknas en gång från terränggeneratorn.
- Muren står på stadens mark på insidan och på fältets mark på utsidan (`CapitalRing.ground`). Murgången ligger 40 över
  fältets mark och minst 20 över den högre av de två sidorna.
- Stödmurar i Capital-ashlar med coping överst bara där två terrasser i planen möts (och mot floden). Kajen har ashlar ovanpå.
- Floden grävs 5 under basen och fylls till basen, ända fram till muren.
- Världens floder (`RiverWater`) ritar inget innanför murlinjen eller under muren och dess fot.
- Porten ligger i höjd med fältet strax utanför. Från stadssidan leder en rak ramp i steg om ett block (coping-trappor,
  stenmurar med coping på sidorna) upp eller ner till stadens mark. Förgården har stenmurar åt båda håll, och allt porten
  gräver eller fyller slänts av mot landet (högst ett block på två), så inga lodräta jordväggar eller gropar blir kvar.
- Portens stenväg slutar rakt ut från porten (`CapitalRing.roadEnds`), och världens väg börjar exakt där, i samma höjd och riktning.
- Gator har ingen ramp eller trappa mellan nivåerna än. Det kommer med gatorna (steg 4).

## Floden genom staden (feat/capital, 2026-12-04)
- **Platsen väljs på en flod.** Regionmotorns flodnät (`RiverNetwork`) är bestämt av seeden och kan frågas innan några
  chunks finns, så motorn väljer nu platsen själv (`RiverNetwork.capital()`, `RegionEngine.capital()`), och vägnätet tar
  den därifrån. Planens flod (norra vattenporten till den södra) läggs på en flodcell, en fjärdedel, halvvägs eller tre
  fjärdedelar längs, så att floden kommer till muren från norr och lämnar den åt söder. Av de platserna vinner torr, jämn
  mark där floden behöver ledas kortast väg runt muren och inte förbi en landport. Hittas ingen blir det en torr plats som
  förut, utan flod genom staden.
- **Platsvalet efter seed-svepet (v0.346.0).** Platsen får ligga 3 000–8 000 block från spawn (beslutet), och floden
  läggs på 15 ställen längs planens flod. Vilken flod som helst duger, eftersom den breddas till stadens. Floden måste
  komma minst 10 celler (cirka 640 block) uppifrån och fortsätta minst 12 celler (cirka 770 block) efter staden, eller
  rinna ut i riktigt hav. Annars slutade den ofta i en damm strax nedanför muren. Varje cell provas med den längsta
  källstigen genom den. Svep över 64 seeds: 61 får en flod (förut 23 av 32), högst 3 s per seed vid världsstart.
  Verktyg: scratchpad `SeedSweep` (RegionPreview per seed, utan Minecraft).
- **Flodens väg.** Floden lämnar nätet vid cellen före muren (e), följer muren ungefär 90 block ut till den norra
  vattenportens mittlinje och går rakt in längs den. Där breddas den till stadens flod (48 block), och slingrorna dör ut.
  Ut genom södra porten går den på samma sätt runt till cellen efter muren (x), där den går tillbaka in i nätet eller
  slutar i en sjö långt från muren. Allt ligger i motorns flodsegment, så terräng, `RiverWater`, vägarnas broar och
  Capital ser samma flod.
- **Vattennivåer.** Stadens bas räknas av motorn: där landet runt muren möter planen (som förut, men från världens form
  före floder och erosion), sänkt till flodens nivå om den ligger lägre. Floden faller ett block i taget från sin nivå vid
  e till stadens vatten (bas − 1) vid portens bassäng, jämnt längs vägen och aldrig över marken den passerar. Ut ur södra
  porten faller den på samma sätt till nivån vid x. Inga vattenväggar vid portarna.
- **Andra floder.** En flod som skulle komma närmare muren än 150 block slutar i en sjö där (sjön håller sig minst 60
  block från muren). Ingen flod rinner in i muren.
- **Vattenportarna** (`CapitalRing.WaterGate`): muren går över floden på två spetsbågar med en pelare emellan, med
  isbrytare ut i strömmen. Bågarna har en ring av huggen sten på båda sidor, och sidorna har huggna stenkarmar. En
  portcullis står nere i murens mitt, från bågens spets ner i vattnet till botten (portcullis kan nu stå i vatten). Ingen
  kan simma in. Utanför går floden 30 block mellan kajmurar med coping, i höjd med landet eller stadens nivå, tills
  världens flod tar över. Murstycket över floden har inget mellantorn. Muren och tornen runt om är som förut.
- **Vägar** går inte på vattenportarnas raka sträcka (`RoadNetwork.onWaterGateRun`). De korsar floden längre ut, där den
  är smal. Landportarnas egna vägar bygger bro där floden runt muren korsar dem.
- **Bred flod även utanför muren (v0.345.0).** Utanför murarna är floden lika bred som inne i staden (cirka 46 block),
  från norra porten runt till nätet och vidare hela vägen nedströms. Uppströms smalnar den av till sin egen storlek
  under 24 celler (cirka 1,5 km): `RiverNetwork.Capital.wider`.

## Egen biom och marken runt muren (v0.339.0)
- **Biomen The Capital** (`mechanical:capital`): frodig grön gräsmark (gräs `#79c05a`), som plains utan träd, mild
  (temperatur 0.8). Den täcker staden och ungefär 100 block ut från murlinjen, så portvägarna och den jämnade marken är
  i den. Regionmotorn ger de kolumnerna en egen temperatur (`ModBiomes.CAPITAL_T` = 8) som inget annat land når, och
  biomen har en egen plats i klimattabellen där (`ModBiomes.CAVES`), så den vinner bara där. Grottbiomer under staden
  blir också Capital. Ytan blir vanligt gräs och jord (ingen terrakotta).
- **Marken läggs redan i terrängen** (`RiverNetwork.Capital.lay`, anropas i `RegionEngine.column`): innanför muren på
  planens nivå (bas + nivå), utanför helt plan till 36 block ut och mjukt tillbaka till världens mark vid 116 block.
  (v0.339.1: plan till 30 block, tillbaka vid 190 block, och 3D-bruset lugnt över hela slänten så den blir en jämn yta.
  Biomen når 110 block ut och har inga raviner eller vanliga grottor, bara de djupa, så inga gropar öppnar sig vid muren.)
  Nivån utanför är planens nivå strax innanför muren, utjämnad längs muren (cirka 40 block åt var håll) så den aldrig
  gör trappsteg. Vid varje landport ligger den exakt på stadens nivå innanför porten, vid vattenportarna ett block över
  stadens vatten (en låg flodäng, som övergår i resten över 24–120 block). 3D-bruset är lugnt där. En flod runt muren får alltid sina bankar.
- Basen räknas av motorn även utan flod (där land möter plan, från världens form), och `CapitalRing.base()` tar den.
- **Landportarna** ligger på stadens mark innanför porten. Ingen nedsänkt ramp in mot staden, och fältet utanför ligger
  redan i samma höjd, så vägen ut behöver nästan inget dike eller någon bank.
- **Vattenportarna:** floden håller stadens nivå hela den raka sträckan ut till ungefär 90 block (fallen sker längs bågen
  runt muren). Bassängens kajer har en enda höjd, två block över vattnet, med coping på kanten och stenläggning bakom,
  och fältet runt läggs mjukt mot dem (högst ett block på två). Portcullisen är rak upptill vid bågarnas anfang.

## Gator och torg (v0.340.0)
- Planen har en ny marktyp, `main_street` (sist i listan, så de gamla indexen står kvar). `gen_capital_map.py` gör varje
  väg som är minst 10 block bred (portvägarna in till Stora torget och vidare mot slottet) till huvudgata, och
  paradgatan likaså. Huvudgatorna ritas om över de vanliga gatorna, så en gränd korsar en huvudgata utan att skära av den.
  Resten av planen är oförändrad (bara street/square → main_street skiljer i plan.png).
- `CapitalGround` lägger stenläggningen: solfjädersten (FAN) på huvudgator och paradgatan, kullersten (COBBLE) på
  vanliga gator, stenplattor (FLAG) på torg och kajer. Torgen har ett band av kullersten två block in från kanten.
- Slitage blandas med mjukt brus: sliten mest i gatans mitt (där trafiken går), mossig nära kanter och i lugna hörn
  (mycket obelagd mark runt omkring), annars vanlig. Varianterna har samma stenar, så bytet syns inte som skarv.
- En kantsten av rampart coping i samma höjd där gata, torg eller kaj möter gräs, park eller byggtomt. Inga steg.
- Portens ramp in mot staden har samma solfjädersten, så huvudgatan går in i portvalvet utan skarv.
- Ashlar i stödmurarna sätts nu med `AshlarBlock.at` (i worldgen körs inte `onPlace`).
- Provbilder: `ringquick` på rad 2 i `capitalshots.flag` tar bara gatuvyerna (`CapitalShots.streetViews`), utan kartor, på cirka 5 minuter.
- Kvar: broar och tomter (egna steg).

## Ramper och trappor (v0.341.0)
- `CapitalWays` letar en gång i planen upp varje ställe där gata, huvudgata eller torg möter stenläggning på en annan nivå
  (en korsning) och lägger en väg upp där, längs gatans egen riktning genom kanten. Allt räknas ur planen, så varje chunk
  bygger sin del oberoende av ordningen.
- Huvudgator och paradgatan får en lång jämn ramp för vagnar: solfjädersten med nya **Fan Sett Slabs** (vanlig, sliten,
  mossig), ett halvt block per ett till två block (ungefär 1 på 3,5). Vanliga gator får en trappa lika bred som gatan, två
  block per steg med coping-trappsteg och kullersten, och vilplan mellan flighter på högst sex steg. Torg får en bred trappa
  i stenplattor.
- Höjden delas mellan ett schakt in i den övre terrassen och en bank ut på den nedre. Sidomurarna är ashlar med coping, i
  jämnhöjd med terrassen ovanför och med bröstvärn där vägen står över den nedre marken. Raderna går vinkelrätt mot närmaste
  väderstreck och förskjuts i sidled med gatan, så stegen är raka även när gatan korsar snett.
- Planen ändrades så att ingen gata längre löper längs en nivåkant: västra porten B:s väg, gatan förbi magikullen och
  östra huvudgatan korsar nu kanterna i stället (`gen_capital_map.py`).
- Undantag: brofästen (byggs med broarna) och inre borggårdens kant, där borgens innermur ska stå. Där finns bara den långa
  trappan upp vid inre porten.
- `CapitalTest` kontrollerar att varje korsning har en väg, att vägen börjar och slutar i planens nivåer och att den aldrig
  hoppar mer än ett halvt block per rad på en ramp eller ett block på en trappa.

## Mjuk mark och slänter (v0.342.0)
- `CapitalRelief` räknar en gång ur planen hur mycket den öppna marken (ground och green, inte vägarnas kolumner) står
  över eller under sin nivå. Bara `CapitalGround` lägger till det. `CapitalRing.ground` (muren, portarna, bilderna) och
  regionmotorns terräng har kvar planens nivåer, och det stämmer eftersom förskjutningen är 0 på allt fast och inom
  15 block från murlinjen. `CapitalGround` fyller och gräver själv från motorns mark.
- **Slänter:** där två öppna terrasser möts blir kanten en gräsbank, ungefär 1 på 2, delad lika mellan den övre och den
  nedre terrassen (medel av lägsta och högsta marken som stiger högst ett block per block). Ett steg på ett block på
  flyttad mark är gräs, två eller fler en stödmur. Ibland sten eller grov jord på stegen.
- **Fast mark:** inget flyttas närmare än 3 block från gator, torg, kajer, tomter, vägar upp, vatten och broar, och bortom
  det högst ett halvt block per block. Där sjunker stödmuren ner i banken ett block i taget, så muren slutar rent.
- **Slottskullen:** runt slottet stiger marken som en glacis, 3 block under borggårdens kant vid foten och ett halvt
  block per block nedåt därifrån. Borgens kanter står kvar som låga murar (ungefär 3 block). Borgtornens tomter som når ut
  över kanten räknas som öppen mark och följer glacisen, så de inte blir gropar (tornen ska stå över båda). Inre
  borggårdens kant är orörd.
- **Mjuka kullar:** jämnt brus på upp till 3 block, bara uppåt, på den öppna marken, hållet borta från fast mark och slänter
  på samma sätt.
- `CapitalTest` kontrollerar att inget utom öppen mark (och borgtornens fötter) flyttas och att marken aldrig lutar mer än 1 på 2 inom en nivå.

### Putsning (v0.342.1)
- Slänterna lutar nu ungefär 1 på 3 där det finns plats (1 på 2 nära fast mark). Glacisen faller ett block på tre och
  vågar sig lite (långsamt brus), så den inte ser ut som en amfiteater.
- Kullarna har större skala och högst 2 block, så stegen blir färre, längre och mjukare.
- Höjden avrundas till hela block per planblock, sedan två städpass: en flyttad kolumn som står över (under) minst tre av
  sina fyra grannar, och ingen åt andra hållet, sänks (höjs) ett block. Inga ensamma tänder eller gropar längs stegen.
- **Växter** på öppen mark och park (aldrig på stenläggning, vägar, tomter, kajer eller nära muren, minst 2 block från
  fast mark): kort gräs på ungefär en femtedel, mer längs stegkanter, ibland högt gräs, ormbunke eller buske, och blommor i
  fläckar efter brus (tätt i parker, sällan på vanlig mark), en sort per fläck med några andra insprängda. Inga träd än.

## Broar över floden (v0.343.0)
- **Planen:** `gen_capital_map.py` ritar inte längre broarna som fria rektanglar. Där en gata ska över floden får den två
  punkter rakt öster och väster om flodens mitt (`crossing()`), och bron blir en rak öst-västlig remsa över vattnet, lite
  bredare än gatan (gata 8 → bro 12, huvudgatan 11 → 15). Gatans egen kurva över vattnet blir flod igen, så inga gator
  ligger som dammar i floden. Gatorna till broarna vid z −344, −166 och 405 drogs om så att de korsar floden nästan i rät
  vinkel. Terrassen +14:s kant mot floden går nu i vattnet vid de två norra broarna, så västra stranden (kajen) ligger på
  +14 där, och inga brofästen blir kvar för `CapitalWays`.
- **`CapitalBridges`** hittar varje sammanhängande bro-område en gång ur planen och tar axeln från gatorna i båda ändar.
  Varje chunk bygger sina egna kolumner, så ordningen spelar ingen roll.
- **Däcket** går rakt från gatan i ena änden till gatan i andra, i deras nivå. Är nivåerna olika (+14 till +6) lutar det
  jämnt, ett halvt block i taget med slab. Är de lika får det en mjuk puckel, hög nog för en båt under bågarna (hamnbron
  på +0 reser sig 4 block). Solfjädersten på huvudgatans bro, kullersten på de andra, med samma slitage. Nya **Capital
  Cobble Slabs** (vanlig, sliten, mossig). Bröstvärn av ashlar med coping-slab ovanpå som följer däckets halvsteg, stolpar
  i ändarna och ett gesims av coping-trappor utanför under bröstvärnet.
- **Bågarna:** 2 till 4 lika stora bågar med udda spann (en enda topp) över den del av floden där hela bron står i vatten,
  symmetriskt, och det som blir över går till landfästena. Spetsbågar med två centrum som springer från flodbotten, så de
  syns som spetsiga huvuden över vattnet som vattenportarnas (segmentbåge bara om det är för lågt). Valvet byggs kolumn för
  kolumn i kvartsblock med coping-trappor och slabbar, och på båda sidor sitter en ring av coping runt huvudet. Pelarna är
  3 breda med spetsiga isbrytare uppströms (norr), täckta med coping-trappor. Mossig ashlar vid vattnet.
- `CapitalTest` kontrollerar att varje bro-block i planen har en byggd bro, att däcket möter gatan i båda ändar i dess
  nivå, aldrig stiger mer än ett halvt block per rad, att det finns luft över vattnet under varje båge och att pelarna står i floden.

## Tomter (v0.344.0)
- Sista delen av stadens skelett. Varje sammanhängande område av sorten `building` i planen är en **tomt**. `CapitalPlan`
  märker tomterna en gång med flood fill och ger hela tomten ett distrikt: det första i skriptets ordning (castle, magic,
  noble, scholar, craft, east, harbour, slum, common) som någon av dess block ligger i, så slottstornen som står över
  distriktsgränsen blir slott.
- Marken på en tomt läggs i distriktets färg, närmast takfärgerna på ritningen (`gen_capital_map.py`), med en kant på
  1 block i en mörkare sten runt varje tomt så att grannar i samma distrikt syns isär:
  common terrakotta/röd terrakotta, castle cyan terrakotta/grå betong, noble vit betong/ljusgrå betong, scholar ljusblå/blå
  terrakotta, craft lime/grön terrakotta, east gul/orange terrakotta, harbour packed mud/grå terrakotta (ljusgrå terrakotta ligger närmare men ser rosa ut, som common), slum brun/svart
  terrakotta, magic magenta/lila terrakotta (magikullen har inga tomter än).
- Tomterna ligger platt på planens nivå. Gatornas kantsten ligger kvar. Inga växter på tomterna. Där en tomt i planen
  går över en terrasskant (några slottstorn) står terrassens mur mitt i tomten.
- Landmärken som står på en tomt får en **lodestone** som stolpe vid sin punkt.
- Brunnarna på de små torgen är också tomter, små ringar mitt på torget.
- `CapitalTest` kontrollerar att varje distrikt har en fyllnad och en annan kant, att varje tomt är ett distrikt och att
  kanten är just de block som ligger intill mark utanför tomten.

## Hamnen, första distriktet (v0.347.0)
- `CapitalHouses` är husgeneratorn (beslut 2026-12-06: generator med byggsats per distrikt, landmärken handbyggs senare; hamnen först).
  Hus hittas en gång ur planen och varje chunk skriver sina kolumner, som broarna.
- **Packning:** tomten minus sin kant, från nordväst: vid varje fri ruta den största av några slumpade husytor som får plats,
  med en gränd på 1 block runt varje hus. Resten är gård (packed mud, coarse dirt, gravel). Taknocken går längs långsidan,
  dörren vetter mot den sida som har gata/kaj närmast. Smala hus (under 7 block) får högst två våningar.
- **Hus:** grund av cobblestone (mossig ibland), korsvirke (hörnstolpar, stolpe var 4:e block, bjälke vid varje bjälklag),
  bottenvåning i sten eller trä, övervåningar i spruce/oak/birch planks, fönster mellan stolparna, en hängande lantern i varje
  rum (inga mobs inne), sadeltak av dark oak, spruce eller deepslate tiles med 1 blocks utsprång, ifyllda gavlar med
  gavelfönster. Var tredje har skorsten med campfire. **Magasin** (minst 10×14): en eller två höga våningar, dubbeldörr.
- **Bryggor:** planens `pier` blir träbryggor i kajens höjd: spruce planks, kant av stripped spruce, stolpe ner till botten
  var 4:e block med en pollare av spruce fence.
- Distrikt med hus får inga lodestones och ingen färgad tomtmark. De andra distrikten ligger kvar som färgade tomter.

## Paradgatan med alléer (v0.356.0)
- Användaren 2026-12-06: paradgatan (50 × 200 block) såg ut som en tom stenöken. Beslut: smalare körbana med alléer.
- I planen (`gen_capital_map.py`): körbana 16 block (main_street, x −198..−182), på var sida en grön remsa 9 block bred
  (x −207..−199 och −181..−173, z −226..−44) och gångbanor av flagstenar närmast husen (square). Remsorna slutar vid det
  runda torget i söder.
- `CapitalParade` bygger i remsorna, var 11:e block: lindar (stam 5–6 högt, klippt rund krona 7 bred, mossa vid foten),
  var fjärde plats en banérmast (sockel och pelare av Noble Dressed Stone, mast av dark oak, stadens stora banér mot gatan,
  där ritningen har sina banér), och lyktstolpar mitt emellan. Inget står där remsan inte är plan grön mark (terrassens trappa).
- Paradgatan ligger plant, utan markrelief (`CapitalGround`). Statyerna på ritningen byggs senare, med landmärkena.

## Hamnens upphöjda kaj (v0.353.0)
- Användaren: en hamn har oftast en nivåskillnad ner till bryggorna, upp till en fast plattform där kranarna står.
- I planen (`gen_capital_map.py`, `TERRACE`, `QUAY_LEVEL = 4`) läggs en terrass +4 runt bassängen där marken låg på flodens
  nivå. Den nordvästra stranden ligger redan på +6. Vatten, bryggor och flodens egna kajer ligger kvar nere.
- Kanten håller en husrad borta från huvudgatan och från gatan i sydväst. Där står husen på +0 med ryggen mot kajmuren.
- Östra gatan och gatan i sydost ligger på kajen och korsar kanten i rät vinkel, med trappor (`CapitalWays`).
- Två nya ramper (huvudgator, 10 breda) leder upp: från huvudgatan ned till nordöstra kajen, och från gatan i sydväst upp till
  västra kajen.
- Hamndistriktet omfattar nu hela bassängens rand och går före de andra distrikten. Kajbandet (9 block, inga hus) ligger på +4.
- Bryggorna byggs av `CapitalPier`, rakt ut från första vattenblocket: 7 breda med ett T-huvud 11 brett över de sista 8 blocken.
  Däcket ligger ett block över vattnet på pålar (par vid kanterna var 4:e block plus en i mitten), som sticker upp som pollare.
  Under däcket ligger tvärbjälkar och kantsträvor, och plankorna har en mörk rad över varje bjälke. Lyktstolpar står var 12:e
  block, med tunnor och rep på huvudet och en stege ned i vattnet. Vid roten har varje brygga en trappa i spruce upp till kajen:
  det översta steget ligger i jämnhöjd med kajen och vangstyckena är av stripped spruce. På långa bryggors huvud står en kran.
- **Skepp: inga för tillfället (användaren 2026-12-06).** De gamla koggarna (20–26 block) var "små båtar". En genererad flotta
  (galeon, brigg, kogg, fiskebåt, roddbåt, pråm) jämfördes med handbyggda referensskepp och dög inte heller. Hamnen ligger
  utan skepp tills vidare. Väg framåt om det tas upp igen: skepp byggda för hand i kreativt läge, sparade som strukturer och
  placerade vid bryggorna, i stället för generator.

## Kvarteren (v0.348.0, beslut 2026-12-06)
- Användaren: husen fick inte se "basic" ut, och staden måste kännas som en stad, inte en stor mur med några hus. Referensbilder
  (memory: capital-house-references). Ritning 2 hade 60 % öppen gräsmark och 9 % tomter. **Beslut: den öppna marken blir
  bebyggda kvarter, parkerna (green) förblir gröna.** Mur, portar, flod, gator, torg, broar, terrasser och landmärkenas
  platser ligger kvar.
- **Kvartersmark** (`CapitalHouses.built`): ground och tomter, utom slottet och magikullen (byggs för hand), tomter med ett
  landmärke (behåller sin färg och lodestone, byggs senare), 14 block närmast muren och 2 block kring slänter mellan nivåer.
  Kvartersmark ligger platt på sin nivå (ingen relief), med gård av packed mud, coarse dirt och gravel.
- **Packning:** varje kvarter fylls först från gatorna: rader av hus med fasaden mot gatan och taknocken längs den, vägg i vägg
  med grannen (brandvägg: inget takutsprång, inga fönster där) eller minst 2 block isär. Sedan insidan, lägre hus med 2 blocks
  gränder. 3 627 hus, utlagda på cirka 0,5–1,7 s när världen startar. Husen byggs till en modell vid behov (cache) och varje chunk
  skriver sin del.
- **Husen:** stenbottenvåning med hörnstenar och timrad dörrram, korsvirke med puts (Calcite) eller planks, övervåningar som
  skjuter ut över gatan på konsoler, fönster med luckor, bräden och blomkrukor, branta tak (trappsteg över hela block) med
  inslag av ett annat material i fläckar, gavelkanter i ljust trä, kupor eller tvärgavel, skorsten med krage och rök. Vid dörren
  varierar det: tunnor, bänk, krukor, vedtrave, kittel, hö, lyktor på en eller båda sidor, skärmtak av stairs, slabs eller inget.
- **Gränder och gatuändar (v0.352.0, användaren 2026-12-06: varje hus ska nås från en väg och ingen väg får gå rakt in i en
  vägg).** `CapitalHouses.lanes`:
  - En gata som slutar mitt i kvartersmark förlängs längs sin egen riktning som gränd, lika bred som gatan, fram till nästa gata.
    Om den inte når någon gata slutar den vid första grändlinjen. Två gatuändar inom 48 block som pekar mot varandra (en tomt
    ritad över gatan) knyts ihop med ett rakt band.
  - Gränder 3 block breda var 42:a block i öst–väst och nord–syd genom kvarteren. Döda ändar skalas bort tills varje del går
    från väg till väg.
  - Gränderna räknas som gata: husrader vänds mot dem. De är belagda med cobble utan kantsten och ligger på kvarterets nivå.
  - Ett hus vars dörrsteg inte når en väg över gård, gränd eller gata på samma nivå tas bort (cirka 45). Gametestet kontrollerar
    detta. `run/capitalmap.flag` ger en karta, `run/capitalmap.png`.
- **Beläggningen (v0.352.0):** omritad med vanilla cobblestones gråskala, mindre stenar och hård ljus/skugga per texel, så den
  inte sticker ut bredvid vanilla sten.
- **Adelskvarteret i vit sten (v0.354.0, användarens beslut "adeln i vit sten"):** alla hus i distriktet `noble` byggs i
  `CapitalKit.Style.WHITE`: väggar av Calcite på en sockel av Polished Diorite, hörnstenar, överstycken, gördelgesims och
  trappsteg av Quartz Bricks, fönsterbänkar av Smooth Quartz Slab, en takfotslist av upp-och-nedvända Quartz Stairs i stället
  för stenkonsoler, dubbeldörr under valv med eldkorgar. Taken är skiffer (9 av 10). Inga butiker.
  **v0.355.0: egna block** (användaren: vanilla-vitt såg inte bra ut, "custom bricks"): **Noble Ashlar**, finhuggen ljus
  kalksten i skift om ett halvt block, kopplad som murens kvadersten, och **Noble Dressed Stone** (+ slab och stairs), stora
  huggna block med indragen kant. De ersätter Calcite, Sandstone och Quartz: väggar av Noble Ashlar, sockel, hörnstenar,
  överstycken, gördelgesims, fönsterbänkar, takfotslist och valv av Noble Dressed Stone.
  Användaren tyckte att de första var tråkiga, så de fick mer liv: fönsterluckor (Warped, Crimson eller Dark Oak Trapdoors,
  en färg per hus), hela hörnpilastrar av Quartz Pillar, en obruten takfotslist, kupor med vita sidor, och vart tredje hus i
  krämvit Smooth Sandstone. Grå sten (`STONE`) finns
  kvar för de lärdas hus.
- Bildläget `ringdistricts` (rad 3: distrikt med komma, t.ex. `noble,scholar`) tar två gatuvyer och en takvy per distrikt.
- **Nästa:** egna block (användaren vill ha det där det blir snyggare): puts med diagonala strävor, takpannor, blyinfattade
  fönster, butiksskyltar, markiser, hamnsaker. Stil per distrikt (adel i sten, slum i ruckel). Ljus i gårdar och gator (mobs).

## Inträde och rykte
- Ett **globalt villager-rykte**, skilt från stadsryktet, som kan öka och sjunka.
- Det ökar av borgmästarnas quests, försvar av städer, handel och gåvor samt nya hjälpuppdrag.
- Svårighet medel: ungefär tre städer hjälpta ordentligt.
- Utan tillräckligt rykte jagar vakterna dig och kastar ut dig, med böter.
- Det går att ta sig in ändå, men det är svårt (natten, simma in via floden, förklädnad, muta).

## Kungen
- Sitter på tronen. Vakterna släpper bara in den som har nog rykte.
- 10–12 quests i akter. Tema: kungen är sjuk eller förbannad, och hot utifrån.
- Belöningar: titel med egen rustning, ett unikt vapen eller föremål, snabbresa till huvudstaden.

## Gillen
- Man får gå med i alla tre men har ett huvudgille (högsta rangen och bästa belöningen). Byte kostar.
- Krav: skill-nivå och ett prov.
- Ger: ranger och quests, träning, nya förmågor, unik utrustning.
- Magic Guild byggs med staden. Magisystemet planeras som eget projekt efteråt.

## Tekniskt, att undersöka först
- 800×800 är cirka 2 500 chunks. Det går troligen inte som en vanlig struktur, så staden bör byggas chunk för chunk ur en fast ritning.
- Biomen kan inte komma ur klimatet (våra biomer är 5–10 km). Regionmotorn måste välja platsen och forma mark, flod och biom efter ritningen.
- En fast layout kan roteras så att floden ansluter till regionmotorns flodnät.
- Mäts tidigt: genereringstid, antal entiteter, serverns tick-tid.

## Ordning *(förslag)*
Markeringar: ✅ klart, 🟡 delvis, ⬜ inte påbörjat.
1. ✅ Toppvy av stadsplanen (mur, flod, distrikt, nivåer). Ritning 2 godkänd 2026-12-04.
2. 🟡 Teknikprov: plats i världen, biom, mark, flod är klara. Kvar: seed-svep över fler seeds, mätningar (genereringstid, tick-tid).
3. ✅ Mur, portar, vattenportar, gator, ramper, broar, tomter (v0.331.0–v0.345.1).
4. 🟡 Globalt rykte, vakter, utkastning, vägen in. Vakter och kapten vid stängda portar finns (v0.331.0). Kvar: ryktet, utkastning, vägen in.
5. 🟡 Distrikt ett i taget, med provbyggen och bilder. Kvarter med hus i hela staden (v0.348.0, `CapitalHouses`); kvar: egna block, stil per distrikt, landmärken.
6. ⬜ Shops, bank, beställningar, invånare, dygnsrytm.
7. ⬜ Kungens questline.
8. ⬜ Gillena.
9. ⬜ Båtresor, turneringar, parader, belägring, under jorden.

### Kvar att putsa i grovbygget
- ⬜ Broarna: låga, tunga valv. Bröstvärn och gesims trappar sig, och valvens undersida visar trappsteg.
- ⬜ Slottets tomtfärg (Cyan Terracotta) syns dåligt, grå på grå sten.
- ⬜ Slottskullens sluttning syns som rader på håll.
- ⬜ Floden går i en för jämn båge runt norra muren.
- ⬜ Brunnarna på småtorgen syns som färgade ringar.
- ⬜ Enstaka ensteg utanför landportarna.

## Öppna frågor
- Stadens namn, kungens namn och rikets historia.
- Vad förbannelsen är, och om quest och belöningar gäller per spelare eller per stam (en gång per värld?).
- Poäng och trösklar för det globala ryktet.
- Vart båtarna går.
- Hur belägringen startar och vad som händer om den förloras.
- Kan viktiga NPC:er dö? *(förslag: nej)*

## Gatuliv och träd i planteringar (v0.357.0)

- **Paradgatans träd** (CapitalParade.tree) står i upphöjda planteringar: kantsten av Noble Dressed Stone 5×5 med slabs i hörnen, jord, mossa och blommor i bädden. Stammen är 6–7 hög, med 3–4 grenar av bark ut i en krona av överlappande klumpar (mörka löv inuti, ljusa utanpå, ojämn kant). Bänkar står vid lyktorna på körbanans sida.
- **CapitalStreetLife** ställer saker längs kanterna på gator, huvudgator och torg, med ryggen mot husen. Allt räknas fram från planen: plattan ska vara jämn och fri från dörrar (±2), uppfarter, broar, kajer och paraden, och minst 3 block gata ska finnas kvar framför. Husmodellerna (CapitalHouses.empty) ska lämna 4 blocks fri höjd, så att utsprång och takskärmar inte hamnar över sakerna. Typer:
  - lyktstolpe med kedja;
  - handkärra och vagn: riktiga Cart- och Wagon-entiteter (v0.358.0) med last (cargo) och ibland kapell, `fixed` (sparat i TravoisEntity), som inte kan spännas för, lastas, öppnas eller tas bort; skapas av chunken där vagnens mitt står;
  - tunnor och varor;
  - vedskjul med Firewood Pile under snedtak, Rough Log Pile bredvid och huggkubbe;
  - bänk med blomtunna;
  - marknadsstånd (torg) med disk, varor, lykta och randig markis med kappa.
- Fotomotiv: `ringdistricts` med `life` (en av varje typ) och `parade`.
- Kvar att göra: fler sorters saker per distrikt (smedja i craft, fiskelådor i harbour, fattigare i slum), brunnar och statyer på torgen.

- Alla tunnor i staden är Storage Barrel (v0.358.0), inte vanilla Barrel (fiskarens arbetsblock). Composter är borttagen ur gatulivet. Smedjan i CapitalKit (v0.359.0) har moddets block: tänd Smithing Hearth med Bellows, Whetstone, Bronze Anvil och Feeding Trough med vatten som kylkar. Inga vanilla-arbetsblock finns kvar i staden.

## Bygga om staden i en befintlig värld (v0.360.0)

`/capital rebuild [district]` (op), CapitalRebuild: bygger staden igen i en värld som redan har den, så att en äldre stad får det som tillkommit.

- Går chunk för chunk över ServerTickEvent (25 ms per tick), med samma kod som världsgenereringen (`CapitalRing.generate` på en ny ring från `CapitalRing.fresh`).
- Marken formas om, vilket rensar allt ovanför den. Det spelare byggt eller lagt i kistor i den ombyggda delen försvinner.
- Gamla vakter och fasta Cart/Wagon i chunken tas bort innan de nya sätts ut. Chunkarna hålls laddade i förväg så att deras entiteter hinner läsas in.
- Med distrikt (`common`, `castle`, `noble`, `scholar`, `craft`, `east`, `harbour`, `slum`, `magic`) byggs bara de chunks distriktet har del i, hela chunks, alltså även grannens kant.
- Stadens läge och markhöjder får inte ändras mellan versionerna: terrängen utanför muren görs inte om.
- Avbryts ombyggnaden av att servern stängs får kommandot köras igen.

## Kungens slott (v0.362.0, pågår)

`CapitalCastle` bygger slottet i delar (`parts()`), var och en ett eget steg i `CapitalRing`.

- **Sten och färg:** svart sten (`royal_ashlar`, `royal_dressed` med slab, stairs och wall, `royal_gilded`), samma svarta som vakterna, med stadens blå och guld i banér, gesimsband och spiror. Fönstren är klart glas (`royal_leaded_pane`) med förgyllda blyspröjs, aldrig färgat glas.
- **Yttre muren:** nio torn (två stora), porthus med tvillingtorn på paradgatans axel (x -190) och en bred trappa ned till gatan. Gatan längs slottets fot går i en tunnel under trappan (z -232 till -228).
- **Inre muren:** åtta torn, inre porten och den långa trappan på palatsets axel (x -232).
- **Palatset:** huvudbyggnad i fem våningar, tronsal tvärs över den (en enda hög våning med stora fönster i norr och söder), två flyglar med arkader, kapell och vakthall, fyra hörntorn och två höga norrtorn.
- **Yttre borggården:** riddarsal, kasern, stall och smedja, tornerbana, hage, två brunnar, processionsväg med master och lyktor runt en fontän.
- **Trädgården:** all öppen mark mellan murarna är gräs med mjuka kullar (upp till fyra block), slingrande grusgångar (`WALKS`), två dammar, blomsterfält, buskar, rosor, och träd som aldrig är större än platsen de står på. Lyktor, bänkar och urnor längs gångarna.
- **Palatsgården:** en jätteek (`tree(…, 1.2, …)`) på en rund gräsmatta med stenbänk runt stammen och lyktor i grenarna.
- **Kullen utanför:** buskar, blommor och gräs på gräsbranten.
- **Kvar:** insidan (tronsal, trappor, rum, ljus).

## Kartikoner för stadens platser (v0.362.0)

Kartan visar tolv platser ur planens `landmarks` med egna ikoner (blå rundel med guldkant): Royal Castle, Great Market, Melee Guild, Archery Guild, Magic Guild, Harbour, Cathedral, Library, Arena, Bank, Crafters' Streets och Inn (fyra). Servern lägger till dem i `Snapshot.capital` som `capital_<plats>`; spelkartan ritar dem först vid zoom 0,3 och namnger dem vid 0,6. Ikonerna ritas av `scripts/capital_map_icons.py`, som skriver samma former till `MapArt.java` och webbkartans `app.js`.

## Slottets inredning och egna möbler (v0.363.0)

Beslut 2026-12-06: all inredning i slottet ska vara egna block/modeller, inte vanilla-block som låtsas vara möbler ("vanilla villages"). Samma sak gäller ute: slottsgården, trädgården och murarna.

**Så byggs det**
- Modellerna ritas i Python: `scripts/gen_castle_furniture.py` läser alla `scripts/castle_furniture_*.py` (seats, royal, hall, work, garden, living, keep, throne) och skriver texturer, modeller, blockstates, items, loot, lang och `CapitalFurnitureList.java`. `--preview <png>` ritar ett modellblad utan att skriva något.
- Varje pjäs är ett `CapitalFurniture.Piece` med `facing` och `part` (0..3). Modellerna är ritade mot norr; delar används för varianter eller för flerblockspjäser (vänster/mitt/höger, nedre/övre, fot/huvud).
- `CapitalCastleRooms` möblerar: `fit()` delar varje hall i rum per våning och tema, `Room.furnish(tema)` ställer ut pjäserna, `groups()` fyller öppna golv med möbelgrupper. `CapitalCastle` sköter gården, trädgården och murkrönen.

**Rum (teman)**: stairs, banquet/mess, kitchen, store, armoury, library, council, solar, royal, chamber, dormitory, treasury, guard, chapel, stable, forge, samt källarna landing, winecellar, dungeon, crypt.

**Var**
- Keepen: fem våningar i två halvor (kök, bankett, vakt, bibliotek, råd, solar, kungens svit, kammare, skattkammare, sovsalar för tjänstefolket överst). Under varje halva en källare (8 djup) med trappa ner från trapphallen: vinkällare, förråd, fängelsehåla, kungarnas krypta.
- Tronsalen: Great Throne (3 bred, 4 hög, två block) i en ljus nisch, marmorgolv, gallerier med bänkar och ljus.
- Flyglarna, kapellet (orgel, dopfunt, altare), riddarsalen, barracks, stall och smedja (med britsar för drängar och smeder), porthuset (vaktrum, signalhorn, gryta).
- Murkrönen: ballistor, pilställ, stenhögar, pilfat och facklor mellan eldkorgarna.
- Gården och trädgården: lyktstolpar, bänkar, urnor, statyer, topiary, fågelbad, solur, rabatter, bikupor, små fontäner; tornerbanan med måltavlor och träningsdockor; hagen med hitching post, kennlar, pump, uppstigningssten och duvslag.
- De blyinfattade rutorna lyser (ljusnivå 12) så att slottet syns upplyst på natten.

**Kvar**
- Rummen är mycket stora; fler mellanväggar eller alkover kan behövas efter speltest.
- Spaljéer (`castle_trellis`), klockan (`castle_bell`) och några andra pjäser finns som block men är inte utplacerade.
- Registersidan är medvetet inte uppdaterad under slottsbygget.
