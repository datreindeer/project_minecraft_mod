# Huvudstaden, Capital (#24)

Status: **grovbygget är klart och ligger i main (v0.345.1, pushat 2026-12-06): mur, portar, vattenportar, bred flod, egen biom, gator, ramper, broar och tomter. Nästa steg: seed-svep, sedan distrikten.** Besluten är användarens. Det märkta *(förslag)* är Claudes.

**Namn:** staden heter **Kingsreach** (2026-12-10, `warded-wood-plan.md`). I spelets texter står Kingsreach i stället för
"the Capital"; kod, id:n och registernamn (`capital_*`) och typnamn som "Capital Guard" behålls.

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
- ✅ Broarna: låga, tunga valv. Bröstvärn och gesims trappar sig, och valvens undersida visar trappsteg.
  Däcket ligger nu plant över vattnet på den lägre gatans nivå (minst 4 över floden) och rampar rakt upp till varje gata, så bröstvärn och gesims går i en jämn linje. Valven är alltid låga segmentbågar (aldrig spetsbågar), vilket ger mjukare valvundersidor av slabs och trappor (CapitalBridges).
- ✅ Slottets tomtfärg (Cyan Terracotta) syns dåligt, grå på grå sten.
  Slottets tomter läggs nu med slottets egna stenplattor och en kant av coping. Där en tornplatta sticker ut över borggårdens kant på kullen blir det gräs i stället (CapitalGround.castlePlot).
- ✅ Slottskullens sluttning syns som rader på håll.
  Glacisen faller nu i en takt som varierar runt kullen (ett block på 2,5 till 4). Två vågor av olika storlek lutar den, så stegen får ojämna avstånd och följer inte borggårdens kant som ringar (CapitalRelief.glacis).
- ✅ Floden går i en för jämn båge runt norra muren.
  Loppet runt murarna slingrar sig nu in och ut, 11 block in till 35 block ut från ARC_OUT, i två vågor av olika längd. Vågorna tonar bort mot ändarna, så floden möter nätet och vattenportens raka lopp som förut (RiverNetwork.swing).
- ✅ Brunnarna på småtorgen syns som färgade ringar.
  De tio brunnarna är nu riktiga brunnar på stenplattor. De har ett schakt av ashlar ned till vattnet och en kant av coping. Två stolpar bär vindspelet med kedja under ett litet tegeltak, och en hink står vid kanten. Inga hus byggs på brunnstomterna (CapitalGround.wellColumn).
- ✅ Enstaka ensteg utanför landportarna.
  Där portvägen stiger ett block mellan två kolumner lägger vägen en slab av sitt eget material på den lägre (kullersten, andesit, sten, grus, grovjord eller trampad jord), så steget halveras (CapitalRing.road).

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
- v0.364.1: spaljéer klättrar på murarna där trädgården möter dem, larmklockan hänger i porthusets övre rum, tornerbanan ligger mellan riddarsalen och innermuren (x -365..-355), tronen står på en egen plattform två steg över podiet, mattorna är golvblock (`castle_carpet`) så att möblerna står på dem.
- Registersidan är medvetet inte uppdaterad under slottsbygget.
## Patruller och trupper (vakternas rörelse)

CapitalGuard har tre lägen (synkade data `MODE`, `SLOT`, sparas i NBT): 0 står på sin post (som förut: sikte mot spelare, ryckt tillbaka vid >0,6 block, teleport vid >8; utan post står han där han skapades), 1 patrullerar ensam, 2 marscherar i trupp.

- **Solopatrull:** 2–4 vägpunkter, går mellan dem i fart 0,8, står 3–8 s vid varje och ser sig om, fram och tillbaka (ping-pong). Vanlig markpathfinding. Mer än 40 block från rutten, eller fastkörd i 5 s, sätts han på närmaste/nästa vägpunkt.
- **Trupp (3–5):** ledaren (slot 0, vilken sort som helst, den som skapar den) går rutten i fart 0,6; efterföljarna (slot 1..n) siktar på ledarens plats minus hans gångriktning × 1,6 × slot, ompathas var 10:e tick, fart skalas med avståndet så att de sluter upp utan att gå om; teleport vid >24 block. Vid en vägpunkt stannar ledaren, kolonnen sluter upp och ställer sig i led bredvid honom (sidoförskjutning 1,5 per par) tills han går vidare. Saknas ledaren i 20 s blir efterföljaren solopatrullerare på rutten (eller stannar där han står).
- Ledare och solopatruller stannar en stund när man pratar med dem. Prat: sergeant, captain, royal champion och general (`entity.mechanical.<id>.closed`).
- **Kod:** `CapitalGuard.postUp / spawnSolo / spawnSquad`, platserna i `CapitalPatrols` (fasta plankoordinater från plan.png, bara sträckor på en och samma nivå), grindvakterna i `CapitalGate`.
- **Grindar:** per grind ett par av guard/spearman/halberdier (väljs av grindens koordinater), en crossbowman bakom varje sida, en sergeant bredvid captain.
- **Staden:** sju solopatruller (common x3, harbour x2, slum, east), en stadstrupp (sergeant + spearman, halberdier, crossbowman) på Paradgatan (-190,-226 till -190,-112). **Slottet:** kungavakt + kungssköld vid inre porten (-190,-363) och vid donjonens dörr (-232,-453), en royal champion innanför porten vända mot den, en kunglig trupp (champion + 3 kungsvakter) längs yttre borggården (z -348), och generalen ensam på inre borggården framför donjonen (-232,-444). Slottet är ännu inte byggt, så posterna står på det formade marken.
- Alla sätts en gång av den chunk där post eller första vägpunkt ligger. `/capital rebuild` tar bort vandrarna efter var de började (`CapitalPatrols.clear`, de som står i olästa chunkar missas) och sätter dem på nytt.

## Guard kinds (looks and animation)

Ten kinds (`GuardKind`), all from `scripts/gen_capital_guard.py` (boxes, skins, solved hand poses: `CapitalGuardGeometry`, `CapitalGuardPoses`, `textures/entity/capital/<id>.png`). Previews: `python scripts/gen_capital_guard.py --preview <dir>`.

| Kind | Rank | Weapon | Head | Notes |
| --- | --- | --- | --- | --- |
| guard | rank and file | longsword planted point down | great helm with beak and comb | kite shield on the back |
| spearman | rank and file | spear with leaf head and tassel | kettle hat with nasal | round emblem shield on the left arm |
| halberdier | rank and file | halberd (axe, spike, hook) | sallet with visor | |
| crossbowman | rank and file | crossbow at the chest | wide-brimmed kettle hat | gambeson, quiver, short sword |
| sergeant | officer | flanged mace | bare: brown hair, moustache | buckler, mail collar, crimson sash, gold trim |
| captain | officer | longsword planted | bare: grey-streaked hair, short beard, gold band | mantle and great cape |
| royal_guard | royal | glaive with pennon | crested great helm, gold face mask, blue horsehair plume | gilt plate, short blue cape |
| royal_shield | royal | arming sword, blade up | crested great helm | tower shield with the crowned tower on the left arm |
| royal_champion | royal officer | greatsword on the shoulder | bare: long fair hair, crown circlet | fur-trimmed white cloak lined blue |
| general | royal officer | war hammer on the shoulder | bare: cropped grey hair, scar over the left eye (as seen from the front) | model 1.25x (about 2.6 blocks), black plate, huge pauldrons |

Animation (`CapitalGuardModel`, state: kind, mode, slot, phase, clock): each kind has three solved poses (stand, carry, march) of weapon and both arms; the pose is blended by walk speed. Stand: breath, weight shift, head scan, shrug. Patrol: walk-animation stride, weapon carried, free arm swings, head scans. March: fixed 20-tick cadence from the world clock (same for the whole squad), weapon at one angle, head forward, stronger footfall bob.

## Court and servants (behaviour and spawns)

`CapitalCourt` (one entity type + spawn egg per `CourtKind`: king, queen, prince, princess, steward, maid, footman, page; ids `capital_<id>`). Invulnerable placeholders like the guards (only /kill), not pushable, persistent, LookAtPlayer, right-click opens a short `TribeDialog` (`entity.mechanical.capital_<id>.closed`). Synced `mode()`: 0 stands, 1 walks, 2 at work (servant pausing at a workspot), set each tick from what it does.

- **Post or route:** one waypoint = stands at the post (leash 0.6 blocks, teleport back at 8); two or more = loops them (`wp+1 mod n`), pausing at each, lost > 40 blocks or stuck 5 s = set on the waypoint.
- **Pauses and speed:** King, Queen, Prince: seat 1-3 min, other two waypoints 20-60 s, speed 0.7. Steward: 5-12 s "at work" (inspecting) per waypoint. Maid: 8-20 s at work per workspot. Footman: at attention at the keep door (post). Page: 1-3 s, speed 1.2 (errand runner). Princess: no route, wanders to random points within 8 blocks of her post (near the Queen), pause 2-10 s, speed 0.9.
- **Spawns:** `CapitalCourtSpawns.SPOTS` (one small table of plan coordinates), set once per chunk by the chunk of the first waypoint (called from `CapitalPatrols.man`); `/capital rebuild` takes them away by origin chunk (`CapitalCourtSpawns.clear`, those standing in unloaded chunks are missed) and sets them again. King (-236,-447) and Queen (-228,-447) before the keep door, Princess (-226,-443), Steward, Prince and three Maids on short courtyard routes, Footmen (-243,-451)/(-221,-451) beside the door guards, two Pages between the inner gate (-190,-380) and the keep.
- **Not built yet:** the castle is not hand-built, so every coordinate is a guess on the shaped ground and may stand in a wall or air once the castle exists: move the rows in `SPOTS`.
- Test: `capital_court_kinds` (every kind, harm, size, page moves, maid works).

## Court and servants (looks and animation)

Eight kinds (`CourtKind`), all from `scripts/gen_capital_court.py`: boxes and skins (`CapitalCourtGeometry`, one `LayerDefinition` per kind, texture 128 x 128 declared, `textures/entity/capital/court_<id>.png` at 2 texels a unit), poses and animation tables (`CapitalCourtPoses`), spawn egg textures, items, models and lang. Previews: `python scripts/gen_capital_court.py --preview <dir>` (lineup, five views per kind and pose, faces, walk strips). All kinds share one skeleton: `body` pivots at the hips, `head`, `right_arm`/`left_arm` (with `*_forearm` elbows) are its children, legs are roots, so one animator (`CapitalCourtModel`) drives them; props are parts on a forearm (or the body) that show in the poses that use them.

| Kind | Look | Props per mode (0 stand / 1 walk / 2 work) |
| --- | --- | --- |
| king | grey beard, gold crown with gems, ermine mantle, blue robe with ermine hem, brocade doublet, long cape with the emblem, broad build (9 wide) | sceptre in the right hand (planted when standing, carried forward walking), left hand on the belt |
| queen | blue gown with an ivory brocade underskirt (three swaying tiers), bell cuffs, necklace with pendant, tall diadem, long braid with gold tie | hands folded; walking: left hand holds the skirt, right swings |
| prince | gold hair, circlet, blue doublet with the emblem, steel pauldron and gorget, short cape from the left shoulder, arming sword at the hip | left hand on the hilt, thumb in belt; walking: hand stays on the hilt |
| princess (child, 22 units = 1.4 blocks) | big head, pale blue dress with gold sash and bow, three skirt tiers, long braid with blue ribbons, small tiara | doll in the right hand (swings, fidgets, bounces on her toes), left hand on the skirt; walks with a hop |
| steward | bald with grey side tufts, black-blue tailcoat, white jabot, gold chain of office, ring of keys | staff of office, left hand behind the back; walking: staff carried, chin up, brisk; work: ledger and a pointing hand |
| maid | grey-blue dress, white apron and collar, cap with ribbon, hair bun | stand: hands clasped on the apron; walk: basket on the left hip; work: sweeping with a broom, both hands on it |
| footman | powdered wig with side rolls and a queue, blue coat with gold braid, buttons and epaulettes, white hose | stand: at attention; walk: covered silver tray at the chest; work: pours from a jug into a goblet |
| page (child, 24 units = 1.5 blocks) | auburn hair, floppy blue cap with gold band and feather, blue tunic with the emblem | stand: hands behind the back, shifts feet, looks about; walk: hurries with a rolled scroll; work: holds a candle, the other hand shielding it |

Animation (`CapitalCourtModel`, state: kind, `carry`, `work`, `phase` = entity id): three poses per kind (stand, carry, work). The renderer smooths the weights (`carry` for mode 1, `work` for mode 2, time constant about 7 ticks) so modes never pop; props follow the strongest pose. Hands in each pose were placed by an IK search in the script (hands close on belts, hilts, shafts, trays and the broom). On top: per-pose idle / work oscillations (breath, sway, sweep, pour, fidget, head scan), the walk from `walkAnimationPos/Speed` (leg swing, free arm swing, footfall dip, hop for the princess, children step faster), a clamped head turn to a nearby player and a slow idle scan, and swaying cloth driven by walk speed and `ageInTicks` (king's cape and robe panels that follow the legs, queen's and princess's skirt tiers and braids, coat tails, keys, the prince's cape and tail, the page's tunic). The phase from the entity id keeps neighbours out of step. Children and adults share the formulas; a child is only a smaller geometry.

Hitboxes: adults 0.7 x 2.0 as the guards (the king's crown stands above 2.05 and is cosmetic); the princess model is 1.375 blocks tall and the page 1.5, so 0.5 x 1.4 / 0.5 x 1.5 (eye height about 1.2 / 1.3) fit them better than a shared child box. Shadow radius 0.45 adults, 0.3 children.

## Workers (CapitalWorker)

People with jobs doing visible work, in the right place: 26 jobs, each in a male and a female build, five skins per job and gender (130 per gender, 260 in all) that differ in face, hair (style: short, cropped, curly, ponytail, shaved, long, bald for men; long, bun, curly, braid, ponytail, short, headscarf for women; clean two-to-three-tone strands), skin tone, age (lines; exactly one skin in five per job and gender is an elder with grey or white hair, the rest have colour: black, dark, brown, chestnut, auburn, blond, fair, ginger, copper, ash), beard or moustache, freckles, glasses, hat or none, and the colours of shirt, trousers or skirt, apron and hat. One entity class `capital/CapitalWorker` (PathfinderMob), type `capital_worker`, spawn egg `capital_worker_spawn_egg` (random job, gender and skin). Hitbox 0.6 x 1.85. Synced `variant` = job (bits 0-7) | gender (bit 8) | skin (bits 9+); synced `mode` 0 break, 1 walking with the tools carried, 2 at work. Placeholders like the guards: only /kill harms them, nobody pushes them, they never despawn.

Jobs (`capital/WorkerJob`, the order is the generator's): blacksmith, baker, butcher, fisher, docker, shipwright, stonemason, tailor, seller (market), innkeeper, scribe, apothecary, farmer, water carrier, street sweeper, lamplighter, town crier, carter, and the castle's and gardens' caretaker, cleaner (mop), cook, stable hand, gardener (four tasks), laundress, candle keeper, woodcutter. Each has its own clothing (leather or flour apron, rolled sleeves, hood, oilskin, toque, straw hat, plumed hat...), tools as boxes on the hands (hammer and tongs with a hot iron, cleaver and block, saw and plank, mallet and chisel on a stone, needle and cloth, quill and ledger, pestle and mortar, hoe, yoke with two buckets, broom, lamp pole, bell and scroll, whip and reins, ring of keys, mop and bucket, spoon and pot, pitchfork, spade / rake / shears / watering can, trough and linen, snuffer and candle, axe and logs...), a work loop, a walking pose and a break.

Model and animation (`scripts/gen_capital_workers.py` writes `CapitalWorkerGeometry`, `CapitalWorkerPoses`, the skins and the egg; `CapitalWorkerModel` plays it, `CapitalWorkerClient` registers 52 layers and one renderer that picks the model by job and gender and the skin by the variant): the body leans from the hips; every arm has an upper arm, a forearm and a hand block (the wrist bends, the tool keeps its solved angle); every leg has a thigh and a shin (knees bend in the stride and when the body sinks into a blow, so the feet stay on the ground); the apron's hanging cloth (`apron_low`) and the women's skirt swing with the legs and hang straight when the body leans; tools sit on a `tool_r` / `tool_l` part on the hand whose rotation is either "up" (the tool stands in body space tilted by a given pitch and roll whatever the forearm does: hammers, brooms, hoes) or "arm" (follows the forearm: tongs, saw, peel); a belly part `aux` carries what is really carried (crate, net, logs, lantern, yoke on the shoulders). What a trade works on is a worksite instead: part `site`, solid and standing on the ground in front of the worker (anvil on a stump, chopping block with a joint, sawhorses with a plank, bench with a stone, table with cloth, lectern with a book, table with mortar, hearth with a pot, trestle trough, bucket and puddle, stump with a log, furrowed soil, the gardener's four beds, hay pile and a horse); it grows out of the ground when the worker settles and sinks when it walks off. Sub-parts `site_t<N>` follow the task; `site_w` (the laundress's washing line with sheets) shows at work only. Key frames (duration, both arms' joints, lean, bob, head, tools, aux) are authored as hand targets and solved by a two-bone IK in the script, so the hands close on the work (anvil, dough, page, mortar). The renderer keeps smoothed weights for the three modes per worker (WeakHashMap, about a quarter of a second to settle) and the model mixes the three loops, so nobody snaps between poses; the loop's tempo and phase come from the entity id, and strikes turn the torso into the blow and nod the head. Mode 2 plays the work loop (hammer strikes with body bob, kneading, sawing back and forth, chiselling, sweeping, stirring, writing, grinding, hoeing, hawking wares, ringing the bell...), mode 0 a break (wipe the brow, stretch, hand on the hip, look about), mode 1 one carry pose plus a stride. Gardener, woodcutter and stable hand change tool set (and site) per frame (`task`: spade, rake, shears, watering can; chopping block or logs in the arms; pitchfork and hay, or the brush and curry comb on a horse's flank).

Behaviour: a worker with one stop works 30-90 s at its post facing it, takes a 5-15 s break, works again; with two or more stops it walks them in a loop (docker between a store and the quay, water carrier and sweeper along a street, lamplighter between two lamp posts, caretaker, candle keeper and woodcutter through the castle) and works and breaks at each. One moved off a stop walks back (teleports from 8 blocks). Right-click: halts, a short line (`entity.mechanical.capital_worker.<job>.line.a` / `.b`, the Capital is closed for now).

Spawns (`CapitalWorkerSpawns`, called from `CapitalRing` next to `CapitalPatrols.man`, `/capital rebuild` takes them away and sets them again): each spot is found once from the plan (the table at the top of the class), then the chunk that holds its first stop sets it as it is generated, checking the real blocks (solid under, two free above, no fluid), at most 6 to a chunk. A route worker checks every other stop the same way the first time it is about to go there (when that chunk is loaded): a stop that fails is skipped for good, one in an unloaded chunk is passed over for now, and the stuck-teleport only ever sets it down on a stop that passed.

| job | where | how many | workspot |
| --- | --- | --- | --- |
| blacksmith | houses with a smithy front (craft, east, ...) | every one | the Anvil found in the house model, one step out of the forge's mouth, facing it |
| seller | market stalls on squares and main streets | 2 of 3 | behind the counter, facing the street |
| carter | beside carts and wagons | 1 of 3 | street side of the vehicle, facing it |
| lamplighter | streets | 6 pairs | walks between two lamp posts 14-50 blocks apart on one straight street |
| baker, butcher, tailor | common, craft, east, noble | 3 each | the step before a shop-front house's door |
| innkeeper | common | 4 | the step before a door |
| scribe, apothecary | scholar, magic | 3 each | the step before a door |
| fisher, shipwright | harbour | 6, 3 | the working quay's edge, facing the water |
| docker | port | 5 | from a store's door to the quay edge and back |
| stonemason | craft, east, outside | 4 | street cell beside a house wall, facing it |
| water carrier | common, slum | 4 | a 12-24 block street run |
| sweeper | common, noble, east | 5 (+2 in the castle) | a 10-18 block street run |
| crier | common squares | 2 | a square |
| farmer | outside the wall | 4 | grass or ground |
| gardener | beside greens in noble and common, castle gardens | 3 + 3 + 4 | street cell facing the green; castle (fixed) |
| castle staff | castle district, fixed plan coordinates (guesses on the shaped ground until the castle is built, clear of `CapitalCourtSpawns` and the guards' posts) | caretaker 2, cleaner 2, cook 2, stable hand 2, laundress 1, candle keeper 1, woodcutter 1 | courtyard, kitchens (west), stables (east), gardens |

Known limits: no fingers; props are boxes; the worksite belongs to the worker (a prop on the ground that is not in the world: it clips into a wall or a house if the post is close to one, and it is gone the moment the worker walks off, though it sinks away smoothly); the horse is a prop too, not a real animal; the knees follow one simple rule, not a foot solver; castle spots are guesses; the compile of the new model parts (`ModelPart.yScale`, `hasChild`) and the gametest are not run here.

## Common folk

`CapitalCommoner` (one entity type `capital_commoner`, spawn egg `capital_commoner_spawn_egg`): the Capital's ordinary people without a trade: men, women, boys and girls. Script `scripts/gen_capital_commoners.py` (one script, fixed seeds; `--preview <dir>` writes the crowd montage, sheets, close-ups and idle/walk strips) writes `CapitalCommonerGeometry` (client), `CapitalCommonerLook` (tables both sides share) and `textures/entity/capital/commoner/<group>_<n>.png`.

- **Variant (synced int):** group (2 bits: man, woman, boy, girl) | skin 0..35 (6 bits) | build 0..7 | idle pose 0..7 | gait 0..3. Skin = wealth tier x 12 + n: tier 0 poor (grey, patched, ragged hems, bare feet or wrappings, dirt), 1 common (plain wool and linen, belts, a few patches), 2 well-off (velvet colours, gold or Capital blue only as small trim, furred collars, ruffs, chains, circlets). n 0..7 plain, 8..9 weathered (tanned, wool caps, sou'westers, oilskin, striped knit: the harbour), 10..11 elders for men and women (grey or white hair, wrinkles, stoop, slow gait; the children's are plain). 36 skins per group, 144 distinct 256x128 PNGs (about 5 KB each, 128 colours).
- **Looks per skin:** skin tone, eyes, brows, nose, mouth, cheeks, freckles, wrinkles, moles; hair style and colour (strands, crown parting, greying), beards and moustaches for men (stubble, full, goatee, moustaches, mutton chops), headwear (flat cap, wool cap, felt, straw, beret, sou'wester, kerchief, bonnet, circlet, veil), buns, braids, pigtails, long hair; tunic, smock, jersey, oilskin, vest, jerkin, coat, doublet, dress, bodice, gown; belt, pouch, shawl, scarf, patches, shoes, boots, wrappings or bare feet.
- **Expressions:** own face painter (not the guards'): per skin smile, pleasant, neutral, grin (teeth), smirk, curious (one brow up) or, for some men and elders, stern; level brows with a clear skin row above the eye, an eye highlight pixel, mouth corners level or lifted, children mostly grinning or cheeky. Nobody is painted sad.
- **Build:** 8 (height, width) scales, adults 0.94..1.06 high; hitbox 0.6 x 1.85 (children 0.5 x 1.22) from the variant (`getDefaultDimensions`), the renderer scales the model to match. A woman is 4.5 % shorter at the same build. One model layer holds the four body sets (children have a big head on a short body, girls and women a two-part skirt that swings).
- **Idle:** one of 8 poses per variant (adults: arms at the sides, crossed, behind the back, hands on hips, scratching the head now and then, hand to the chin, hands clasped, one hand on the hip; children: behind the back, swaying, hugging themselves, hips, scratching, clasped, arms up, sides), a breath, a weight shift and the head looking about; when a player is near the head follows (clamped), elders and children do not follow with their eyes only (no eye movement in the model).
- **Gait:** brisk, slouched, slow (elders) or bouncy (children), a stride frequency and phase per person, arm swing, bob and lean per gait.
- **Behaviour (server, `CapitalCommoner`):** invulnerable placeholders (only /kill), not pushed, persistent, no monster targets them. Standing 4-18 s (children 2-7 s), then a stroll to an open-air street block within 12 blocks of home (never under a roof or awning, never water, closed doors avoided) and standing again; grown-ups sometimes start a chat with a neighbour (two blocks apart, facing each other, 25-70 s, speaker gestures and the listener nods); elders sometimes sit; children run about within 5 blocks of home, spin or sit. Navigation re-targets only when a stand ends (every few seconds); a lost one (over 40 blocks) is set back at home.
- **Spawns (`CapitalCommonerSpawns`, called from `CapitalPatrols.man`):** each chunk once as it is generated, seeded by the chunk, so the same in every world. Candidate cells are level street, main street and square paving (no stair or way beside it, not the parade), 3 blocks from doors, 14 from gates, no water around. Per chunk: the district's number x the chunk's street share (cells / 60, at most 1.5), at most 5, 5 blocks apart. About 18 % are a talking pair, 14 % children playing in twos or threes.

| District | per chunk | poor / common / well-off |
| --- | --- | --- |
| common | 2.4 | 15 / 65 / 20 |
| east | 3.0 | 20 / 60 / 20 |
| harbour | 2.2 (half of them weathered) | 35 / 55 / 10 |
| slum | 2.4 | 75 / 25 / 0 |
| craft | 1.8 | 10 / 65 / 25 |
| scholar | 1.0 | 5 / 45 / 50 |
| noble | 0.5 | 0 / 15 / 85 |
| castle | 0.2 | 0 / 10 / 90 |
| magic | 0.5 | 5 / 35 / 60 |

`/capital rebuild` takes them away by the chunk they began in (`CapitalCommonerSpawns.clear`, within 20 blocks of the chunk; those standing in unloaded chunks are missed) and sets them again. Test: `capital_commoners` (`CapitalCommonerTest`: every group, harm, children smaller, ranges of random variants, stay near home).

## Magic Guild: bygget (plan 2026-12-07)

Magikullen (distrikt `magic`, plan x −558..−383, z −74..89, en enda nivå +30, landmärke 14 i (−470, 8)) byggs för hand som slottet. Vald form: **ett mycket högt magikertorn med skolor runt en gård**, i ljus sten med lila och silver, så att det skiljer sig tydligt från slottets svarta sten med blått och guld.

**Upplägg**
- **Stora tornet** mitt på kullen (−470, 8): runt, i avsmalnande våningar, klart högre än slottets torn, lila spira med en lysande kristall överst. Syns över hela staden. Inne: Guild Masters sal, arkivet, spådomssalen, observatoriet högst upp.
- **Fyrkanten runt gården:** fyra längor i kvadrat (cirka 100×100) med klostergång mot gården, ett skoltorn i varje hörn och porthus mot öster (mot staden). Två skolor per länga: eld och jord (söder), is och storm (norr), alkemi och läkning (öster, vid porten), illusion och besvärjelse/åkallan (väster), spådom och arkiv i tornet.
- **Gården:** stenlagd med en runcirkel runt tornets fot, speldamm, bänkar och silverlyktor.
- **Utanför fyrkanten på platån:** örtagård (alkemi/läkning), stencirkel för åkallarna, övningsplan för eld och storm med brända/frusna mål, lund med lila träd, låg mur med lyktor längs platåns kant.

**Egna block (familj `arcane_*`)**: ashlar, dressed (+slab, stairs, wall), silvered (bård med silverrunor), violett takskiffer (+slab, stairs), blyinfattat fönster med lila ton (lyser), kristall (lyser).

**Egna möbler (`scripts/castle_furniture_arcane.py`, id `guild_*` via samma pipeline)**: alkemibänk, destillator, trolldryckshylla, kristallkula, stjärnkarta, orrery, teleskop (finns), runcirkel/åkallningscirkel i golvet, fokuskristall på sockel, stavställ, rullhylla, läspulpet (finns), örttork, isskulptur, eldfat med magisk låga, åskledare, läkarbädd, m.m.

**Teknik**: slottets byggdelar återanvänds (torn, hallar, rum med `fit`, tak, trädgård) genom att `CapitalCastle` får en utbytbar palett (`Look`: wall, trim, gilt, tak, glas); ny byggare `CapitalMageGuild` med egna `Part`-steg i `CapitalRing`. Nya rumsteman per skola i `CapitalCastleRooms`. Magikerna sätts ut av rummen/gårdarna (`CapitalCastleFolk`-mönstret, ny `mage(kind)`), Guild Master i tornets sal; de gissade platserna i `CapitalMageSpawns.SPOTS` används inte.

**Krav från användaren (2026-12-07)**: magiska partiklar och animationer över området där det går (lysande kristaller som pulserar, runcirklar som glöder, gnistor kring tornets spets, svävande föremål); egna block och modeller genomgående, inte vanilla-block som låtsas; och gillet ska stämma med loren om trollkarlsorden (`docs/wizard-quest-plan.md`, `docs/caplings-and-wizards-plan.md`, Guild Masters dialog).

**Ur loren (`docs/lore/wizard-order.md`, Guild Masters dialog, `MageKind`): det här ska finnas i bygget**
- **Guild Masters sal** i stora tornet med **namnboken** på en pulpet vid hans post ("Twenty years I have kept this book").
- **Hans arbetsrum bakom salen**, med en bokhyllevägg och **en hög båge av staplade böcker** (porten till The Unwritten, öppnas senare; färger blekt guld och blått bläck, inte lila/rött). Här står också **gillets ritbord** (Unwritten Atlas Charm görs där).
- **Biblioteket/arkivet** ("seventeen thousand volumes"), stängt för utomstående tills vidare.
- **Helarnas sal** vid porten, öppen för sårade ("my door is never locked to the wounded").
- **Bevakad port** med wardens ("wards hold only as long as someone watches them").
- **Ett tomt rum för spelaren** ("Keeper of the Book" får eget rum i gillet), och lediga platser för senare: stavverkstad (Verdant Staff-uppgradering), magisk slipbänk för Wizards' stones (enchanter/geomancer), en ankomstalkov för teleport/waystone på gården.
- **Orden tror att magin kommer från stjärnorna**: observatoriet överst, stjärnkartor, Starfall Shards/meteorit som motiv. Emblem saknas i loren; jag använder **halvmåne och stjärna i silver på violett** (motiven finns redan på trollkarlarnas kläder).
- **Skolornas färger** (ur magikernas dräkter): eld orange, is isblå, storm gul, jord ockra, illusion turkos, besvärjelse ljuslila, alkemi gulgrön, läkning blekgrön, åkallan violett, spådom blåvit, arkiv varmt guld. Rummens kristaller, lågor och partiklar följer skolans färg. Rött och svart undviks (mörk magi).
- **Partiklar**: modens `rune_mote` och `rune_orbit` (färgade, `StoneWatchers.mote/orbit`) används för kristaller, runcirklar och tornspetsen; mall är waystonens `animateTick`.
- Spelet säger "Mage Guild" i dialog och uppdrag och "Magic Guild" på kartan; bygget ändrar inte namnen.

**Faser**
1. Palett + `arcane`-block, platåns markplan, stora tornet och fyrkantens skal med tak. Bildrunda.
2. Interiörer: rumsteman per skola, möbelsetet.
3. Gården och platån utanför (örtagård, stencirkel, övningsplan, lund, kantmur).
4. Magikerna och Guild Master på plats; `/capital rebuild magic`.

**Läge v0.370.0 (fas 1 och första omgången av fas 2 och 4 byggda)**
- `CapitalMageGuild`: stora tornet (tre steg, radie 13,3/10,8/8,3, toppar +40/+72/+104 över kullens golv, golv var åttonde, en trappa genom alla, kristaller infällda i väggen på diagonalerna, spira med kristallspets), fyra längor (två våningar, arkad mot gården), fyra hörntorn, portaler genom östra längan. Delar: `guild ranges`, `guild corner tower`, `guild great tower`, `guild rooms`, `guild tower rooms`.
- Palett: `CapitalCastle.Look` (`Looks.ROYAL`, `Looks.ARCANE`) i en `ThreadLocal`; gillets delar sätter `ARCANE` medan de byggs.
- Rum (`CapitalCastleRooms.guild` + `Room.guild(theme)`): norr frost, storm, kök; söder pyro, geo, förråd; väster illusion, matsal, summon, enchant; öster alchemy, gateway (porthallen), healing ×2. Övervåning: scriptorium, lecture, library, chamber, dormitory. Hjälpare: `item` (spec `namn`, `namn*4`, `namn#1`, `namn:2`), `along`, `hang`, `circle`, `lamps`, `school`.
- Tornets våningar (`CapitalMageGuild.floors`): 0 entréhall, 8–24 arkiv och skrivsal, 32 Guild Masters sal med namnboken, 40 arbetsrum, 48 besvärjelse, 56 spådom, 64 stavkammare, 72–88 stjärnrum och tornets hjärta, 96 observatorium.
- Folk: `CapitalCastleFolk.mage(kind)` och `guildMaster()`; cirka 25 magiker och Guild Master, alla med fast post. `CapitalMageSpawns.SPOTS` används inte.
- Partiklar: `CapitalFurniture.GLOWS` (färgade `rune_mote`/`rune_orbit` per möbel) och `CapitalBlocks.CrystalBlock` (kretsande motes, gnistor som syns på håll när blocket har luft över sig).
- **Kullen (v0.371.0):** planens runda stenskiva och jämna kon är borta. `CapitalRelief.hillAt` ger kullen en egen höjdyta: en hylla 3–16 block runt gillet, sedan ett fall på 30–46 block med rundad axel och fot, en utlöpare österut under gatan och en långsam vågighet. Kullen möter allt som håller sin nivå (gillets stenläggning, husen vid foten, trappornas golv) på den sakens egen nivå, så inga raka murar längs den gamla kanten. `CapitalRelief.turf` gör skivan till gräs utom gillets fyrkant, tornfötterna och en förgård vid porten. Där marken ändå måste stega två block är det berg (`CapitalGround.rock`), inte kvadermur. Delen "guild hill" sätter klippor, träd i glesa lundar, buskar, syren, ormbunkar och blomdrivor; gatulivet håller sig borta från kullen.
- **v0.374.0:** egna trädblock (Moonwood, Moonleaf, Moonleaf Blossom: lyser svagt, släpper ljuspartiklar) och några få stora träd runt kullen i stället för vanliga lundar, två små i gården. Gården: ringar av slät sten, violett tegel och runsilver runt tornfoten med åtta infällda kristaller, gångar till längorna, två dammar, bänkar och lyktor. Västra terrassen mot stadsmuren är plan: örtagård (odlingsbäddar, måndial), stencirkel (åtta resta stenar), övningsplan (dockor, eld- och isfat). Trampad stig runt murarna. Andra möbelomgången (17 block): bokbågen (fyra block: left, right, top, veil), ritbord, gem bench, staff bench, teleport plinth, herb planter, moon dial, practice dummy, standing stone, floor, wall field, rug, tapestry, chandelier. Inne: gillets eget golv och väggfält i alla rum och torn, silverlist, ljuskronor, emblemet på gavelväggarna; Guild Masters arbetsrum har bokbågen och ritbordet; hörntornen har rum (stjärnskådare NO, elementen NV, örtkunniga SV, verkstäder och spelarens tomma rum SO).
- **v0.376.0:** två stigar av Trodden Earth från gången runt murarna ner till gatorna nordost och sydost om kullen (`CapitalMageGuild.PATHS`, `footpath()`; inga klippor eller träd på dem). Längornas rum har egen matta (`castle_arcane_carpet`, fält/kant/hörn/löpare som slottets). `/capital rebuild magic` tar nu med hela kullen, även delen utanför distriktets gräns (`CapitalRebuild.has`). Rättat i både slott och gille: golvet på våningen över fyllde igen trapphålen (läggs nu bara på hela block), fängelsehålans sista cell stod öppen utan galler (resten efter sista hela cellen är mur), cellgallret är ett eget block (`castle_cell_bars`) eftersom vanilla Iron Bars inte fäster mot celldörren, och varje rum får facklor (i gillet lampetter) var sjätte block längs bar vägg.
- **Kvar:** AI och gångvägar för magikerna (annan session); slottets öppna spis och vapensköld står kvar i gillets rum.

## Mage Guild

The first of the guilds' people; Melee and Archery later get theirs the same way. The guild's head is the old **Guild Master** (`people.GuildMaster`, unchanged look and join-the-guild talk): the Capital sets one at the guild, and that one (`keepPost`, saved) stays on his spot, fights nothing and only /kill harms him; one from a spawn egg behaves as before. The mages (`CapitalMage`, entity `capital_mage`, one spawn egg) are placeholders that stand and work: invulnerable (only /kill), persistent, not pushed, no monster targets them, closed-doors talk (2 lines per kind).

- **Kinds (`MageKind`, 13 x male/female x 5 skins):** pyromancer, cryomancer, stormcaller, geomancer, illusionist, enchanter (also does the rune work), alchemist, healer, summoner, diviner, archivist, apprentice, warden. Variant (synced int) = kind | female << 8 | skin << 9; mode (synced int) = 0 break, 1 walking, 2 casting/working.
- **Look:** built on the Wizard's boxes and painter (`scripts/gen_capital_mages.py` imports `gen_wizards.py`): one muted deep colour per school, gold or dull trim, small glow accents. Heads: hat (stormcaller, diviner), hood (cryomancer, geomancer, illusionist, summoner), else bare. Hands: staff with one orb, a held flask or book (alchemist, apprentice), or free. The script writes `CapitalMageGeometry`, `textures/entity/capital/mage/` (a `_glow` layer per skin) and the egg; lang lines are hand-kept. `--preview <dir>` for pictures.
- **Motion (`CapitalMageModel`, mirrored by `pose()` in the script):** the Wizard's walk and idle; casting raises the staff (the orb flares now and then) or both hands (a small wisp over the left); the archivist's one book floats beside her or him. One particle every 1.5 s while working and a player is within 24 blocks.
- **Behaviour:** at the post work 30-90 s, break 5-15 s; wardens mostly stand. Archivists, apprentices and two wardens walk between two points.
- **Spawns:** `CapitalMageSpawns` (chunk by chunk; `/capital rebuild` re-places them): Guild Master (-470, 8), 31 mages: wardens 4 (posts (-430, 3), (-430, 13), two patrols near x -438), apprentices 5 and archivists 2 on routes, two of each other kind within x -508..-446, z -30..38. **The spots are on the bare plateau; move them when the guild hall is built.**
- **Test:** `capital_mage_kinds` (`CapitalMageTest`).
- v0.365.0: Great Throne ombyggd till 7 bred, drygt 10 hög, 3 djup: tio modeller på tre block-id (`castle_great_throne`, `_mid`, `_top`), ankare 3 isär i x och y, nedersta raden ett block över golvet; ljusnivå 13. Sittplatsen är nedersta mittankarets cell. Källare (8 djupa) även under flyglarna, kapellet (kungarnas krypta, trappa från kapellets låga ände) och riddarnas matsal.
- v0.367.0: gårdsset i `scripts/castle_furniture_yard.py`: `castle_rail` (ledat staket), `castle_rail_corner` (hörn, stängd/öppen grind, ändstolpe), `castle_mast` (fot, skaft, bandat skaft, topp), `castle_hay`, `castle_trough`, `castle_quintain`, `castle_weapon_stand`. `CapitalCastle.rails(...)` ritar en inhägnad med hörn och grind; används runt tornerbanan och hagen. Hängande lyktor är `castle_lantern`.

### Slottets folk (v0.368.0)

Slottets NPC:er sätts ut av rummen och gårdarna själva, inte av koordinattabeller: `CapitalCastleFolk.set(w, x, y, z, facing, who)` lägger en op i sinken som skapar NPC:n när blocken står. Alla har bara en post (ingen rutt); AI och pathing gås igenom separat.

- Rum: `Room.people(theme)` i `CapitalCastleRooms` (körs efter möbleringen, `Room.folk` väljer närmaste fria golvruta). Kök: kockar, bagare, piga. Bankettsal: lakej, piga. Mäss: soldater. Bibliotek: bibliotekarie/lärd, skrivare. Rådssal: Steward (en), skrivare. Solar: Princess (en), piga. Kungliga gemak: Royal Guard, piga. Skattkammare: Royal Shield ×2, räknare. Vaktrum: Sergeant (en)/Spearman, Crossbowman. Kapell: präst, korist, syster. Stall: stallmästare, stalldrängar. Smedja: smeder. Fängelse: Warden (en), fångvaktare. Krypta: munk. Förråd, kammare och sovsalar får folk bara ibland.
- Tronsalen (`throne()`): King och Queen framför tronen, General och Royal Champion nedanför podiet, tolv royal guards längs gången, två pager, två lakejer vid dörren.
- Gårdarna (`CapitalCastle.folk()`): vakter innanför yttre porten och vid inre portens trappa, Drill Sergeant, soldater, armborstskytt och Prince på tornerbanan, stalldräng, tvätterska, vattenbärare, smed, vedhuggare, trädgårdsmästare.
- Murarna (`curtain()`): en vaktpost var fjärde 16-fack. `CapitalCastleFolk.set` hoppar över en post utan golv under sig (där en sal eller ett torn står i murens ställe).
- Totalt 162 (testet `capital_blocks` räknar dem, 60..220). `/capital rebuild` tar bort dem först (`CapitalCastleFolk.clear`, efter `origin`; postade vakter rensas redan av stadens kod).
- De gamla gissade tabellerna (`CapitalCourtSpawns.SPOTS`, slottsposterna i `CapitalPatrols.POSTS`) används inte.

## Special places

Folket på de särskilda platserna (feat/guards). En entitet, `capital_townsperson` (spawnägg: Capital Townsperson), med en `TownRole`.
Den är en `CapitalWorker` i allt utom utseende och repliker: post eller rutt, oskadlig platshållare, högerklick ger en av två repliker.
Skinn, modeller och animationer: `scripts/gen_capital_places.py` (4 skinn per roll och kön).

| Plats (landmärke) | Roller |
|---|---|
| Banken (8) | Banker, Bank clerk (skriver vid bord), Money counter (vågskålar), Bank guard (spjut) |
| Beställningshallen (9) | Order clerk (stämplar i orderbok) |
| Biblioteket (17) | Librarian (ställer in böcker), Scholar (läser), Map maker (passare och ritbord) |
| Arenan (18) | Champion (övar med träsvärd), Announcer (ropar genom händerna), Bet taker |
| Fängelset (22) | Prison warden, Jailer (skramlar med nycklar), Prisoner (trasor, bakom galler) |
| Kasernen (21) | Drill sergeant, Soldier off duty (äter, hjälmen på bordet), Dicing soldier |
| Stallen (23) | Stable master (stalldrängarna fanns redan) |
| Resekajen (11) | Ferryman (stakar och rullar tåg), Ship captain, Boat clerk |
| Värdshusen (20) | Minstrel (luta), Drunk, Card player, Server, Traveller (värdshusvärdarna fanns redan) |
| Tjuvmarknaden (28) | Fence, Pickpocket, Smuggler, Shady dealer |
| Slummen (25) | Beggar, Street urchin |

**Byggnaderna finns inte än.** Alla platser står i en enda tabell överst i `CapitalPlacesSpawns` och flyttas dit husen byggs. Är en
ruta blockerad flyttar personen till närmaste fria ruta i samma chunk, annars utelämnas den. Bord, bänkar, diskar, hyllor och fångarnas
galler är delar av personens modell (ingen kollision) tills riktiga rum byggs; ta då bort rekvisitan ur generatorn.

- Tjuvmarknaden ska ligga under jord, men tunnlar saknas: den står i en bakgränd vid plan (80, 348).
- Resekajens landmärke (455, 278) ligger i vattnet; folket står på land runt x 476-484.
- `/capital rebuild` tar bort och sätter ut dem igen.

## Archery Guild: bygget (v0.377.0)
Landmärke 13 (plan 512, 5) ligger mitt i en lång grön yta (x 461..562, z −62..67) som korsas snett av slänten mellan nivå +6 (nordväst) och +0 (sydost). Gillets tomt är rektangeln x 491..548, z 50..62 på nivå 0. Kod: `CapitalArcheryGuild` (delar som slottets, hakas in i `CapitalRing` efter Magic Guild).
- **Stil:** jaktslott i korsvirke under gröna takpannor (`capital_roof_tiles_green`, ny färg i `CapitalKit.GREEN`), mörkt timmer, brons, läder och halm. Husen är stadens egen byggsats (`CapitalKit`), inte slottets hallar.
- **Huset:** hallen i mitten (27×13, öppen upp till övervåningens fönster med bindbjälkar och hornkronor), bågmakarens verkstad väster och pilmakarens öster som lägre gavelflyglar. Gården av Trodden Earth.
- **Banan:** skjutlinje under ett skärmtak på z 37..41 (`LINE` = 38), sex banor (x 499..539, var åttonde) norrut till tavlor vid släntens fot. Slänten går snett, så tavlorna står på 12 till cirka 30 blocks avstånd. Halmbalar och låg vall bakom varje tavla, vimpelstolpar längs banorna och ett rep mellan stolpar framför linjen.
- **Tornet:** utkikstorn i timmer uppe på slänten (519, 1).
- **Runt om:** falkenerarens gård öster om huset (sittpinnar, burar), jägarnas hudramar väster.
- **Möbler:** `scripts/castle_furniture_archery.py`, 20 block `castle_archery_*` (target, clout_butt, bow_rack, arrow_barrel, quiver_stand, bowyer_bench, fletcher_bench, string_jig, falcon_perch, mews_cage, line_post, banner, trophy, pavise, hide_rack, arrow_table, lodge_bench, lodge_chandelier, lodge_lantern, straw_bale).
- **Folk:** Guildmaster, Bowyer, Fletcher, Falconer, Hunter, sex skyttar på linjen, Instructor, tre Keepers vid tavlorna och en Instructor i tornet, satta av bygget (`CapitalCastleFolk.set`); tabellen i `CapitalArcherSpawns` används inte.
- **Kvar:** trappa eller stig upp för slänten till tornet; övervåningarna i flyglarna nås inte; gilleshusets framsida skyms delvis av skärmtaket; AI.

## Gatusetet (v0.377.0)
`scripts/castle_furniture_street.py`, 20 block `castle_street_*`: lamp_post (fot, skaft, huvud med en eller två lyktor), wall_lantern, bench, well, pump, trough, hitching_post, signpost, notice_board, crates, barrels, sacks, planter, handcart, woodpile, stall_counter, stall_awning, bollard, cellar_hatch, gutter_barrel. `CapitalStreetLife` använder dem i stället för vanilla-block (lyktstolpe, bänk, varor, vedbod, stånd) och har fem nya slag: PUMP, TROUGH (ho med bindbom), NOTICE (anslagstavla eller vägvisare), PLANTERS, HANDCART. Paradgatans lyktor är samma stolpe med dubbelt huvud. Ännu oanvända: well, wall_lantern, bollard, cellar_hatch, gutter_barrel (tänkta för husuppgraderingen).

Ljus i möbler: modeller med ljus får `ambientocclusion` och bara oskuggade delar (lågor, glödande rutor) får `light_emission` 15, så att inte hela pjäsen lyser.

## Archery Guild

NPCs of the guild with its shooting range (landmark 13, plan 512, 5). Placeholders like the mages: invulnerable (only /kill), persistent, not pushed, no monster targets them, right-click opens a short `TribeDialog` (2 lines per kind, `entity.mechanical.capital_archer.<kind>.line.a/.b`). The **Guildmaster** takes no new members while the Capital is closed. No real projectiles: nothing flies.

- **One entity** `capital_archer` (spawn egg: random person) with synced variant = kind | female << 8 | skin << 9 and mode = 0 break, 1 walking, 2 shooting or working. `ArcherKind`: guildmaster, longbow, crossbow, hunter, instructor, fletcher, bowyer, keeper (target keeper), falconer, recruit (young, 0.86x), and `target`, the straw butt (a prop of the same entity: stands still, no dialog, never from the egg).
- **Look** (`scripts/gen_capital_archers.py`, on the workers' body, faces and arm solver): forest and olive green, brown leather, bone accents; male and female, five skins each. Writes `CapitalArcherGeometry`, `CapitalArcherPoses`, `textures/entity/capital/archer/`, the egg and the lang lines. `--preview <dir>` for pictures.
- **Motion** (`CapitalArcherModel`, mirrored by `posed()` in the script): longbow and recruit: arrow from the quiver, nock, raise, draw to the chin, hold, loose, lower, side on to the mark; the limbs bend and the string follows the draw hand. Crossbow: stirrup down, haul the string to the nut, bolt, aim, loose. Fletcher at a bench with feathers and glue, bowyer shaving a stave with a drawknife, keeper pulling arrows, falconer stroking and lifting the falcon, guildmaster with a grounded great bow reading the targets, instructor pointing and showing the draw, hunter sighting along a shaft.
- **Spawns:** `CapitalArcherSpawns`, one table at the top (chunk by chunk; `/capital rebuild` re-places them): 25 people and 12 targets. Firing line on z 0 from x 484 to 528 facing north (4 recruits, 5 longbows, 3 crossbows), targets on z -22, 3 keepers walking between a butt and behind the line, 2 instructors, 2 fletchers and 2 bowyers along x 478, 2 hunters and the falconer behind the line, Guildmaster at (512, 5). **The range is not built: all spots are on the bare level 6 ground; move them when it is.** The landmark sits by a 6-block step down to the south-east, so the range runs north from it.
- **Test:** `capital_archer_kinds` (`CapitalArcherTest`).

## Cathedral: bygget (plan 2026-12-08)

Landmärke 15 (plan 60, −380), distrikt `scholar`. Folket finns redan (se "Cathedral and Temple", `CapitalClericSpawns`, `ClericKind`). Tron är **Church of the First Light**: svart, elfenben, djupt karmin och lite matt guld.

Användaren (2026-12-08): den ska läsas som en **katedral, inte en kyrka**, och husmarken runt om får tas fritt. Beslutat: två torn med spiror och takryttare över korsningen; klostergård, kapitelhus och västlänga; två kyrkogårdar med terrassmur och Mourners' Stair; kryptan byggs nu med en gallerförsedd blind båge mot katakomberna.

Form: **en hög gotisk katedral i blek kalksten under svart skiffer**. Långhus med sidoskepp och en rad sidokapell mellan strävpelarna, tvärskepp med egna portaler och rosfönster, kor med koromgång och en krans av sju kapell, två torn med spiror i sydfasaden. Den ska skilja sig från slottets svarta sten med blått och guld, från Magic Guilds ljusa torn med lila och från adelns vita hus: varmare elfenbensfärgad sten i stora skift, svart tak, färgat glas (slottet har aldrig färgat glas).

Bilder från undersökningen, i samma scratchpad-mapp som den här filen: `plan_crop.png` (planen runt den gamla tomten med de 27 gissade platserna) och `cathedral_layout.png` (det nya förslaget ritat över planen, x −60..200, z −585..−270).

**Marken (ur `plan.png`)**
- **Planens tomt** (kind building, 8 974 block, nivå +24): ett kors x 12..107, z −483..−320. Långhus x 37..82, tvärskepp z −436..−405, två runda tornfötter i söder. Den nya katedralen är större än tomten åt alla håll utom söder.
- **Planens kyrkogård** (kind green, nivå +14): x 122..177, z −474..−357, tio block lägre än katedralen.
- **Nivåkanten +24/+14:** x 121..124 norr om z −500, x 116 vid z −420, x 112 vid z −350, x 110 vid z −330. Söder därom viker den snett åt sydväst och korsar gatan vid x 72..77.
- **Huvudgatan från norra porten (D i (40, −572))** går snett: x 21..35 vid z −560, x 4..16 vid z −540, x −9..2 vid z −520, x −22..−13 vid z −480, x −24..−15 vid z −460..−340, x −30..−20 vid z −300.
- **Gatan i söder:** z −288..−281 vid x 60 (nivå +24), z −292..−285 vid x 30. Den går ner till nivå +14 vid x 72..77, där `CapitalWays` lägger en trappa.
- **Stadsmuren i norr:** planen är "utanför" från z −567 vid x 60, z −558 vid x 90, z −575 vid x 22. Husen håller 14 block från murlinjen (`WALL_KEEP`).
- **Kvarteret:** all mark på nivå +24 mellan huvudgatan, murens band, nivåkanten och gatan i söder är ett enda kvarter. Katedralen tar hela det.
- **Långaxeln är nord–syd** (portarna i söder, koret i norr), som planens kors och spawn-tabellen. Axeln ligger kvar på x = 60.

**Höjder att hålla sig under** (b = stadens bas, flodens vattenlinje; katedralens mark g = b + 24)
- Slottets två norrtorn: spets cirka b + 184. Magic Guilds stora torn: cirka b + 173. Tronsalens takryttare b + 154, dess nock b + 122. Keepens fyra hörntorn b + 135.
- **Katedralen: spiror b + 159, takryttare b + 139, nock b + 104.** Högst i nedre staden, över keepens hörntorn, under magikertornet och slottets spiror.
- Världen går till y 319 (min_y −256, height 576, havsnivå 63). Spirornas spets hamnar runt y 222 om b ligger nära 63, så bygghöjden begränsar inte.

**Upplägg** (alla mått är ytterväggar; kyrkogolvet ligger på g + 2)
- **Mått i stort:** 216 lång (z −542..−327), 61 bred över långhuset, 73 över tornfasaden och koravslutningen, 121 över tvärskeppet. Förra förslaget var 170 × 45 × 95.
- **Snittet** (x, spegelvänt kring 60): mittskepp fritt x 49..71 (23), pelare x 46..48 och 72..74 (3×3), sidoskepp x 37..45 och 75..83 (9), kapellens skärmlinje x 36 och 84, sidokapell x 32..35 och 85..88 (4 djupa, mellan strävpelarnas väggar), ytterväggar x 30..31 och 89..90. **Fack om 10 block.**
- **Sydfasaden:** två fyrkantiga torn, väst x 24..48 och öst x 72..96, z −351..−327 (25×25, mitt i (36, −339) och (84, −339)). De står utanför långhusets väggar, så fasaden blir 73 bred. Mellan dem portfacket x 49..71 med fasaden indragen till z −329: huvudportal (9 bred, hjässa g + 22) med `cathedral_sigil` i tympanon, ett galleri med nischer, ett **rosfönster med radie 9** (mitt g + 46) och en spetsig gavel. En sidoportal i varje tornfot. Tre breda trappsteg ned till förgården.
- **Långhuset:** x 30..90, z −441..−352, nio fack. Sidodörrar i fack fem: väst till klostergången, öst till övre kyrkogården (z −397).
- **Korsningen:** x 46..74, z −470..−442 (29×29), fyra pelare 5×5, takryttare över den.
- **Tvärskeppet:** x 0..120, z −478..−434 (121 × 45, mitt z −456). Mittskepp fritt z −467..−445 (23), pelare z −444..−442 och −470..−468, sidoskepp 6 breda på båda sidor. Tre fack per arm. Varje gavel har en portal, ett rosfönster med radie 8 (mitt g + 46) och två trapptorn i hörnen.
  - **Västgaveln** (x 0) ligger 13 block från huvudgatans kantsten: en stenlagd förgård x −13..−1, z −478..−434.
  - **Östgaveln** (x 119..120) står **på terrassmuren**: väggen går ned till g − 10 med en hög sockel, och gaveln reser sig 90 block rakt ur nedre kyrkogården.
- **Koret:** x 30..90, z −500..−479, tre fack med sidoskepp och kapell som långhuset.
- **Koravslutningen:** halvcirkel med mitt (60, −500). Korets pelarkrans radie 13, koromgång radie 15..24, yttervägg radie 26. **Sju kapell i krans** ut till radie 36 (rundade, med egna tak). Det mittersta, Chapel of the First Light, är rakt och djupare: x 55..65, till z −542. Strävbågar i två språng över kapellen.
- **Sakristia med skattkammare över:** x 92..112, z −497..−480, i vinkeln mellan östra tvärskeppet och koret, dörr från östra korsidoskeppet.
- **Krypta:** under kor och korsning (x 49..71, z −500..−442), golv g − 8, tre skepp på låga pelare. Trappor ned från båda korsidoskeppen vid z −481. Biskoparnas gravar. I sydväggen en **blind båge med galler i (60, g − 8, −441)**, mot katakomberna.
- **Klostergården** (väster om långhuset, söder om västra tvärskeppet): x −11..29, z −433..−386. Gräsgård x 1..24, z −428..−391 (24 × 38) med brunn och en idegran; gångar 5 breda med arkad på norr-, öst- och sydsidan.
- **Västlängan** (matsal nere, sovsal uppe, för munkar och systrar): x −11..0, z −433..−380. Den västra klostergången är längans arkad mot gården. Fasaden mot huvudgatan (x −11) har port, burspråk och fönsterrad, med en stenlagd gångbana tre block bred (x −14..−12) fram till kantstenen.
- **Kapitelhuset:** åttkant med mitt (14, −370), radie 10, förstuga från södra klostergången. Mellan det och västtornet en örtagård.
- **Övre kyrkogården** (nivå g, de gamla gravarna): x 92..119, z −433..−354, mellan långhuset, östra tvärskeppet och terrassmuren.
- **Terrassmuren:** rak stödmur x 121..122 från z −545 till z −350, i stället för gräsbanken. Planens kant avviker högst nio block från den (mest i söder, där marken fylls upp). Från (121, −350) går muren snett till (110, −328) och följer sedan planens kant ned till gatans trappa. Bröstvärn upptill.
- **Mourners' Stair:** framför östra tvärskeppsportalen en avsats på valv (x 121..128, z −462..−450, höjd g + 2) och två trapplopp längs muren ned till nedre kyrkogården, norrut (z −474..−463) och söderut (z −449..−438), sex block breda.
- **Nedre kyrkogården** (nivå g − 10): x 123..181, z −500..−354, bakom en låg mur med järnstaket. Planens park plus en remsa norrut till z −500.
  - Gångkors: nord–syd längs x 151..152 och öst–väst längs z −428..−427, med en stor idegran och ett högt gravkors i mitten.
  - Gravrader öst–väst var fjärde z, med huvudändan i väster.
  - Fem mausoleer längs norra muren (7×7). Benhus i nordöstra hörnet (x 170..180, z −499..−488).
  - Dödgrävarens stuga och redskapsskjul i sydvästra hörnet (x 124..131, z −364..−357).
  - En öppen grav med bår vid (142, −381). Fattighörna med träkors i sydost.
  - **Lych gate** i södra muren vid (160, −354), med en trampad stig ned till gatan vid z −336. En liten grind i östra muren vid (181, −427).
- **Förgården:** z −326..−290, **36 djup** på axeln (33 vid x 30, där gatan ligger längre norrut). Stenlagd x 12..100 vid tornen, smalnande längs terrassmuren i sydost (till x ~70 vid z −290). Pilgrimskors vid (48, −312), två rader lindar (`CapitalParade.tree`), lyktstolpar. Väster om x 12 gräs med lindar fram till huvudgatan. Gatans trappa med sina sidomurar vid x 66..84 rörs inte.
- **Resten av kvarteret:** gräs, lindar och en stenlagd gång runt hela katedralen. Norr om kapellkransen en gång och en trädrad innanför murens band. I den nordvästra kilen mellan koret och huvudgatan en muromgärdad trädgård. Inga hus i kvarteret.
- **Katakomberna (27, inte i det här jobbet):** ytan x 57..63, z −299..−291 på förgården hålls fri från träd och pjäser, för en nedsänkt trappa senare. Kryptans blinda båge ligger 146 block norr om den; en gång kan dras under mittskeppets mittlinje. Ett andra läge för en mynning är terrassmuren mot nivå +14 vid cirka (82, −296).

**Höjder** (över g)
| Del | Höjd |
|---|---|
| Kyrkogolv | +2 |
| Sidokapell: takfot | +18 |
| Sidoskepp och koromgång: arkadbågens hjässa / valv / takfot | +24 / +26 / +27 |
| Triforium | +30..+37 |
| Klerestorium: fönsterbänk / takfot | +39 / +61 |
| Valvens hjässa (mittskepp, tvärskepp, kor) | +58 |
| Nock | +80 |
| Takryttare över korsningen, spets | +115 |
| Tornen: portvåning / rosvåning / klockvåning | till +30 / +30..+61 / +61..+88 |
| Tornens bröstvärn / hörnfialer | +90 / +100 |
| Klockkammarens golv, klockorna | +62, +72 |
| Spirorna (åttkantiga, svart skiffer), spets med knopp | +135 |
| Kapellkransen: takfot / takspets | +18 / +28 |
| Tvärskeppets trapptorn, spets | +78 |
| Sakristia: takfot / nock | +14 / +24 |
| Klostergång takfot / västlängan takfot och nock | +6 / +13, +22 |
| Kapitelhuset: takfot / spets | +14 / +32 |
| Kryptans golv | −8 |
| Nedre kyrkogården | −10 |

**Proportioner** (så att inget blir en sträckt tom vägg)
- Mittskeppet är 23 brett och 56 högt inne (1 : 2,4). Ett fack är 10 långt, med pelare 3×3 och en arkadöppning 7 bred och 22 hög.
- Varje fack har tre våningar som alla har öppningar: arkad, triforium (tre små bågar) och ett klerestoriefönster 5 brett och 20 högt med spröjsverk.
- Varje sidokapell har ett fönster 5 brett och 12 högt. Strävpelarnas väggar mellan kapellen fortsätter upp som pelare med fial (till g + 36) och bär en strävbåge till klerestoriet (landar g + 50).
- Tornen är 25 breda och 90 höga till bröstvärnet (1 : 3,6), delade i tre våningar med gesims, och klockvåningen har två höga ljudöppningar per sida.

**Var de 27 står** (axeln ligger kvar, men korsningen har flyttat 36 block norrut, så alla poster är nya; alla står på fast post vid det riktiga blocket, och ingen går en rutt förrän AI:n är gjord)
| Vem | Plats |
|---|---|
| Archbishop | framför `cathedra` vid högaltaret, (60, −494), vänd söderut |
| Priest (läser) | i `pulpit` vid korsningens nordvästra pelare, (50, −466) |
| Priest (välsignar) | innanför huvudportalen, (60, −345) |
| Priest (rökelse) | i mittgången, (60, −400), vid `censer_stand` |
| Monk ×2 | västra tvärskeppet: en på `kneeler` (20, −460), en vid `lectern` (18, −450) |
| Sister ×2 | östra tvärskeppet: en på `kneeler` (100, −460), en vid `lectern` (102, −450) |
| Chorister ×3 | på korets trappsteg, (54 / 60 / 66, −474), mellan `choir_stall`-raderna |
| Choir child ×3 | ett steg framför dem, (57 / 60 / 63, −472) |
| Bell ringer ×2 | ringkammaren i varje tornfot, (36, −339) och (84, −339), vid `bell_rope` |
| Paladin ×2 (vakt) | på trappan utanför huvudportalen, (55, −326) och (65, −326) |
| Paladin (vaka) | vid `reliquary` i östra koromgången, (80, −505) |
| Pilgrim (stav) | på förgården på väg mot porten, (60, −308) |
| Pilgrim (knäböjer) | vid pilgrimskorset, (48, −313) |
| Gravedigger | vid den öppna graven på nedre kyrkogården, (142, −382) |
| Grave keeper (lykta) | vid en `headstone` i övre kyrkogården, (104, −372) |
| Grave keeper (sopar) | vid en `table_tomb` i övre kyrkogården, (112, −400) |
| Mourner (står) | övre kyrkogården, (100, −380) |
| Mourner (knäböjer) | nedre kyrkogården vid en ny grav, (140, −402) |
| Mourner (står) | vid mittkorset under idegranen, (150, −425) |

**Det befintliga räcker till**
- `CapitalCastle.Hall`: väggar två tjocka, strävpelare ett till två block ut, spetsiga ljus (`light`), stort spröjsat fönster med stenposter (`great`), portal i tre språng (`portal`), brant tak med valfri lutning, gavlar med krön och knopp, fialer, nockkam, `clear()` och `blind()`. Bra för sakristian, västlängan och som mall för portalerna.
- `Look`/`Looks` i en `ThreadLocal`: ny palett `Looks.SACRED`. `Part`-stegen, `CapitalRing.steps()`, `/capital rebuild`.
- `cone` (trapptorn, kapitelhuset, kapellens tak), flyglarnas arkadgång (mall för klostergången), `CapitalMeleeRooms.arcade`/`joists`/`floor`, Melee Guilds fyrkantiga torn (mall för tornkroppen), slottets källare (mall för kryptan), `rails`, trädgårdsgångar (`WALKS`), `CapitalParade.tree`, `CapitalCastleFolk.set`.

**Måste skrivas nytt** (i `CapitalCathedral`)
- **Basilikesnitt** (`vessel`): mittskepp, sidoskepp och kapellrad i tre takhöjder, med arkad, triforium och klerestorium, längs valfri axel. `Hall` har bara ett rum under ett tak, lägger plankgolv i takfotshöjd och har ingen inre arkad. Används för långhus, kor och tvärskepp.
- **Koravslutning** i polära koordinater: pelarkrans, koromgång, kapellkrans (`Hall` är bara rätvinklig).
- **Ribbvalv** per fack (kryssvalv ur en höjdfunktion, ribbor och slutsten av egna block), korsningens valv, koromgångens valv.
- **Strävbågar**, raka över långhuset och radiella i två språng runt koret, med fial på varje pelare.
- **Rosfönster** (radie 9 och 8) av spröjsverksblock, och färgat glas i mönster efter position.
- **Fyrkantigt torn** i tre våningar med klockvåning och **åttkantig spira** med hörnfialer och gavelkupor. `tower()` är runt, med krenelering och kon.
- **Klostergård** med kapitelhus, **terrassmur med avsats och dubbeltrappa**, kyrkogårdens mur, gravfält och idegranar.

**Egna block (familj `cathedral_*`, `scripts/draw_capital_blocks.py` + `gen_capital_blocks.py`)**
- `cathedral_ashlar` (`AshlarBlock`, sammanhängande textur): blek elfenbensfärgad kalksten i stora skift, lite sotigare nedtill. Tydligt varmare och grövre än Noble Ashlar.
- `cathedral_dressed` (+ `_slab`, `_stairs`, `_wall`): huggen sten för poster, bågar, lister, fialer.
- `cathedral_banded`: gesimsband med huggen fyrpassfris (palettens `gilt`-plats). Ingen sigill här.
- `cathedral_dark` (+ `_slab`, `_stairs`): svart polerad sten för socklar, kolonnskaft och trappsteg.
- `cathedral_slate` (+ `_slab`, `_stairs`): svart skiffer, tre slumpade varianter som `martial_tile`. Slottets `SLATE` är blå.
- `cathedral_tracery`: spröjsverk i sten som pane (post, båghuvud vänster/höger, fyrpass, ekrar till rosorna).
- `cathedral_glass_crimson`, `_ivory`, `_amber`: blyinfattat färgat glas (pane, ljus 12). Mönster utan figurer: karminfält med elfenbensbårder och enstaka bärnstensrutor.
- `cathedral_pier`: knippepelare som känner av grannar (bas, skaft, kapitäl).
- `cathedral_rib` och `cathedral_boss`: valvribba (rak och diagonal) och slutsten.
- `cathedral_pinnacle` (två hög) och `cathedral_gargoyle` (riktad, sticker ut som `CorbelBlock`).
- `cathedral_louvre`: ljudlucka av sneda skifferblad till klockvåningen (pane).
- `cathedral_floor`: golv i schack av svart och elfenben efter position, med en karminbård.
- `cathedral_finial`: matt guldknopp med spets (palettens `finial`).
- `cathedral_railing`: järnstaket med spjutspetsar (pane).
- `cathedral_sigil`: **det enda blocket med sigillen** (lågan i den öppna bågen, huggen i sten). Sitter i huvudportalens tympanon, i korsningens golv och över högaltaret. Tillsammans med möblerna `great_banner` och `altar` är det fyra ställen ur en textur (`cath_sigil.png`), lätta att byta om loren ändras.
- Utomhus återanvänds stadens `Paving.FLAG` på förgård och gångar, med band av `cathedral_dressed`. Mot gatans trappa och stadens stödmur söder om z −328 används stadens `ASHLAR` och `COPING`, så skarven ligger i en hörnpelare. `BEAM` till takstolar och klockstol. Yew Log och Yew Leaves finns redan i modden och används till idegranarna (egen trädform: bred, mörk, flerstammig).

**Passar inte** (stadens blått och guld, eller ett gilles färger)
- `royal_*`, `SLATE`, `BANNER`, `PENNANT`, `castle_banner_stand`, `castle_tapestry`.
- `castle_altar` (blå sammetsfront med guld), `castle_sarcophagus` (blå och guld sköldar), `castle_candelabra`, `castle_chandelier`, `castle_lamp_post` (mycket guld).
- `castle_pew`, `castle_organ`, `castle_font`, `castle_lectern`, `castle_bell` är slottskapellets små pjäser. Jag har inte granskat deras texturer; katedralen behöver ändå större, egna.
- Alla `arcane_*`, `martial_*` och `castle_melee_*`. Noble Ashlar och Noble Dressed Stone.
- **Passar:** `castle_wheelbarrow`, `castle_street_bench`, `castle_street_wall_lantern`, `castle_street_well`, och `castle_street_lamp_post` om den inte har guld (kontrollera).

**Egna möbler (`scripts/castle_furniture_cathedral.py`, id `castle_cathedral_*`, texturer `cath_*`)**
- **Kyrkorummet:** pew (löpande, gavel i varje ände), kneeler, altar (löpande tre delar, karmin front med sigillen), altar_rail, cathedra (två hög), pulpit (två hög med ljudtak), lectern, choir_stall (löpande, hög rygg med baldakin), organ (konsol + pipverk, 5 bred och 6 hög på flera block-id som Great Throne), font (med lock), confessional (två hög, tre delar), reliquary (skrin på sockel, lyser svagt), bier, censer_stand, offering_box, holy_water_stoup, tomb_effigy (två lång), bishop_slab, chapel_screen (genombrutet galler, löpande, till kapellens skärmlinje), great_banner (1 bred, 4 hög, svart och karmin med sigillen), hanging_lamp, candle_stand, great_candelabrum (två hög), votive_rack, corona (ljuskrona i järnring), great_door (portblad med järnbeslag, två hög).
- **Tornen:** bell (stor klocka i två block), bell_frame, bell_rope (löpande nedåt genom golven).
- **Sakristia, kloster:** vestment_press, chalice_cabinet, scriptorium_desk, refectory_table och refectory_bench (löpande), cot, cloister_bench.
- **Kyrkogården:** headstone (part 0–5: rundad, spetsig, kors i ring, lutande, bruten, barnsten), grave_cross (sten, två hög), wooden_cross, table_tomb (två lång), grave_slab, grave_mound, open_grave (två lång), grave_lantern, lych_gate (stolpe, takdel, grind), spade_rack, coffin_trestle, urn_plinth, yew_bench.
- **Ljus:** bara lågor och glödande rutor får `light_emission`. Ljusnivå: corona 15, great_candelabrum 14, candle_stand 12, votive_rack 10, grave_lantern 10.
- **Prästernas rekvisita:** när folket sätts ut av bygget ska modellens egen stående rekvisita döljas (pulpet, gravsten, klockstol, grav), som `CapitalFighter.placed()`. `CapitalCleric` har ingen sådan flagga än: en ledig bit i varianten, `placed()`, och `scripts/gen_capital_clerics.py` + `CapitalClericModel` lämnar bort delarna. Det de håller i händerna visas som förut.

**Planen eller kodundantag?**
Katedralen står nu till största delen utanför planens tomt. Två saker hör hemma i planen, resten i kod.
- **Ändra i `scripts/gen_capital_map.py` (rekommenderas för just detta):** nivåkanten rak på x 121/122 mellan z −545 och z −350 (och den korta sneda biten till (110, −328)), och landmärke 15:s tomt omritad till det nya fotavtrycket. Nivån läses av många (`CapitalGround`, `CapitalRelief`, `CapitalRing.ground`, regionmotorns terräng, `CapitalPatrols.floor`), och en kodöverstyrning på alla de ställena blir fler och skörare ändringar än en omritad kant. Ingen gata korsar den ändrade kanten, så `CapitalWays` påverkas inte. Kostnad: `plan.png` skrivs om (samordna med den som arbetar i trädet nu), kartbilden i `docs/concept` görs om, och husraderna i grannkvarteren kan flytta sig. Jag har inte läst skriptet.
- **I kod, med en enda `CapitalCathedral.plot(x, z)`** (hela kvarteret på nivå +24 plus nedre kyrkogården x 119..185, z −504..−350 och stigen till gatan), som Melee Guild:
  - `CapitalHouses.buildable`: inga hus i `plot`. `free()`: `CapitalCathedral.skirt` håller husen öster om nedre kyrkogårdens mur fyra block undan.
  - `CapitalHouses.lanes`: inga gränder i `plot`. Kontrollera att grändnätet (var 42:a block) inte dras genom området när det inte längre är kvartersmark, och att husen norr och öster om nedre kyrkogården fortfarande når en väg.
  - `CapitalRelief`: `plot` är fast mark (ingen gräsbank, inga kullar). `CapitalGround`: inga växter, ingen färgad tomtmark, ingen kantmur i tomtens mörka sten; lodestone i (60, −380) tas bort av bygget.
  - `CapitalGroves.turf`: inga träd inom 6 block från `plot`.
  - `CapitalStreetLife`: inga pjäser längs gatans norra kant framför förgården (x 12..70), och inga på huvudgatans östra kant framför västgavelns förgård (z −478..−434) och västlängan (z −433..−380).
- **Om planen inte ändras:** då måste dessutom `CapitalGround` och `CapitalRelief` få en nivåöverstyrning för remsan x 112..122, z −545..−328, och bygget fylla upp till tio block där.

**Storlek och generering**
- Fotavtrycket med grunder är ungefär 97 × 216 block och 145 högt (från kryptan till spetsarna). Marken runt om är cirka 200 × 265, ungefär 220 chunkar. Slottet täcker ungefär 400 × 340.
- Uppskattat antal blockskrivningar (inte mätt): långhus och kor cirka 135 000, tvärskepp 55 000, koravslutning 50 000, torn och spiror 50 000, krypta 15 000, kloster, västlänga, kapitelhus och sakristia 40 000, mark, murar och kyrkogårdar 60 000, inredning 25 000. **Omkring 430 000**, med osäkerhet åt båda håll.
- Slottet är större: bara tronsalens `clear()` skriver cirka 240 000 luftblock och keepens grund cirka 100 000. Katedralen bör hamna på en tredjedel till hälften av slottet, om skalet skrivs utan att först tömma volymen (marken är redan tömd av `CapitalGround`).
- **`Part`-schemat räcker, men delarna måste vara små.** Ett steg spelas in en gång och sparas per chunk (6 byte per skrivning), och ett steg som släpps ur minnet spelas in igen om en chunk behöver det. Dela därför efter z: långhuset i tre delar om tre fack, tvärskeppet i tre (väst, korsning, öst), koret, koravslutningen i två, varje torn i två (kropp, spira), och valv och tak som egna delar. Sikta på högst cirka 60 000 skrivningar per del, omkring 25 delar. Inget nytt behövs i `CapitalSink` eller `CapitalRing`.
- Två saker att se upp med: använd inte `clear()` på hela mittskeppet, och låt valvfunktionen räkna per fack (inte en global sökning per block), annars blir inspelningen långsam.

**Teknik**: som Melee Guild. Tre klasser: `CapitalCathedral` (skal, `parts()`, `plot`, `skirt`), `CapitalCathedralRooms` (inredning), `CapitalCathedralYard` (förgård, klostergård, kyrkogårdar, folk). `/capital rebuild cathedral`.

**Faser**
1. **Block och skal.** Palett `Looks.SACRED` och `cathedral_*`-blocken; planändringen och `plot`; marken (terrassmur, förgård, kyrkogårdarnas nivåer); långhus, tvärskepp, kor och koravslutning med valv, strävbågar, fönster och tak; tornen med spiror; takryttaren; skalen till sakristia, klostergård, västlänga och kapitelhus; kryptans rum. Inga möbler. *Bildrunda:* fasaden från förgården, snett från sydost med strävbågarna, västgaveln från huvudgatan, östgaveln nedifrån kyrkogården, kapellkransen från norr, från luften, från stadsmuren med slottet i bakgrunden (höjdjämförelsen), mittskeppet inifrån mot koret, valven, korsningen, ett sidoskepp med kapell, koromgången.
2. **Möbelsetet.** `castle_furniture_cathedral.py`, alla pjäser. *Bild:* modellbladet (`sheet.png`, `sheet_far.png`) utan spelet, sedan en vy i spelet av de största (organ, altar, choir_stall, bell).
3. **Interiörer.** Långhus (bänkrader, pelarnas ljus, fanor), sidokapellen (18 stycken, ett tema var: gravkapell, ljuskapell, relikkapell, dopkapell med flera), kor (stallar, högaltare, cathedra, altarskrank), kapellkransen, tvärskeppen (biktstolar, gravar), orgelläktare över huvudportalen, tornen (ringkammare, klockvåning), sakristia och skattkammare, krypta, kapitelhus, västlängan. *Bildrunda:* cirka 14 vyer inne.
4. **Kyrkogårdar, förgård, kloster och folket.** Gravfält, mausoleer, benhus, dödgrävarens stuga, lych gate, idegranar, murar, Mourners' Stair, förgårdens kors och lindar, klostergårdens brunn, örtagården, trädgården i nordväst; de 27 på plats. *Bildrunda:* cirka 10 vyer ute, och en kontroll av att rekvisitan är dold.

**Övriga hakar**
- `CapitalRing.steps()`: `CapitalCathedral.parts()` efter Melee Guild.
- `CapitalRebuild`: `cathedral` som eget val (som `melee`), med delarnas egna chunkar.
- `CapitalCastleFolk.castle()`: katedralens ruta (x −30..190, z −560..−280), så `clear` tar bort folket vid ombyggnad. `CapitalCleric` rensas redan där.
- `CapitalClericSpawns.SPOTS`: de 27 första raderna blir bara rollistan (sort, handling; kön och skin efter radnummer). `man` anropas redan inte.
- `CapitalWays`: gatans trappa vid x 66..84 står kvar; förgårdens kant och terrassmuren ansluter till dess sidomurar.
- `CapitalShots`: läget `cathedral`.
- `CapitalFurniture.GLOWS`: lågpartiklar för ljusen om det ser bra ut (fas 3).
- Lang, loot, registret (`docs/registry.html`), advancement för att ha besökt katedralen, `mod_version`, `news.txt`.

**Tester att utöka**
- `CapitalTest.blocks()`: bygg `CapitalCathedral.parts()` i räknesinken och kontrollera: 27 utsättningar; `cathedral_slate` på nocken; färgat glas i de tre rosorna; högaltaret, cathedra, orgeln och en klocka på sin plats; fria vägar (`CLEAR`-lista som Melee: de fem portalerna, mittgången, sidodörrarna, trapporna till krypta och klockvåning, Mourners' Stair); inget block över g + 137; ingen del över cirka 80 000 skrivningar.
- `CapitalClericTest`: `placed`-flaggan, och fortfarande exakt en ärkebiskop.
- Testet för hus: inget hus i `CapitalCathedral.plot`, och varje hus runt om når fortfarande en väg.
- Testet för slänter: `plot` flyttas inte av `CapitalRelief`.
- Om planen ändras: testerna som räknar tomter, tomtkanter och korsningar körs om; inga nya korsningar ska uppstå.

**Avvikelser från målen**
- **Tvärskeppet är 121 brett** (mål 120–125). Axeln flyttades inte: östgaveln står på terrassmuren, som föreslaget. En flytt västerut hade tagit klostergårdens plats mot huvudgatan.
- **Sidoskepp plus kapellrad** i stället för dubbla sidoskepp: kapellen ger rum att inreda och strävpelare att bära strävbågarna, och 6 block breda dubbla sidoskepp hade blivit trånga.
- **Tornfasaden är 73 bred**, bredare än långhusets 61, eftersom tornen står utanför sidoväggarna. Det behövs för att 25 breda torn ska bära 90 höga murar.
- **Förgården är 36 djup på axeln men 33 vid x 30**, där gatan böjer norrut.
- **Klostergårdens gräsgård är 24 × 38**, smalare än lång. Västlängan står tre block från huvudgatans kantsten, utan egen förgård; fasaden får i stället port och burspråk direkt mot gatan.
- **Tvärskeppets sidoskepp är 6 breda** (långhusets 9), för att hålla tvärskeppet på 45 block djup.
- Mellan axialkapellets nordspets (z −542) och murlinjen (z −567) finns 25 block: murens band på 14 och en gång på 11.

### Läge (2026-12-08, fas 1 och inredningen i fas 3 byggda, inte committat)

Kyrkans skal står: `CapitalCathedralShape` (ren geometri, 22 delar, cirka 320 000 block) och `CapitalCathedral` (block, delar, tomten). Byggt: långhus med nio travéer, sidoskepp, sidokapell, triforium, klerestorium, strävpelare med strävbågar och pinnacles, tvärskepp med gavelportaler och rosfönster, korsmitt med flèche till +115, kor, chevet med koromgång och sju kapell, sydfasad med tre portaler, ros, galleri och två torn med svarta spiror till +135, krypta med trappa, terrassmur under östra gaveln. Stenfamiljen `cathedral_*` finns (26 block). Tomten (`CapitalCathedral.plot`) är hela kvarteret på nivå 24 plus nedre kyrkogården: inga hus, gränder, dungar, slänter eller gatuliv där. `plan.png` är omritad bara inom katedralens ruta (nivåkanten vid x 121/122). `/capital rebuild cathedral` bygger om den. Putsomgång 2026-12-08 (två omgångar): sockeln är två svarta skift i liv med muren under en avfasad `cathedral_dressed`-trappa (inget svart sticker ut); chevets kapell är månghörniga med smala hörnsträvor, genombruten räcke på en list och valmat skiffertak upp mot koromgångens mur; sidoskeppens tak är låga (+28 till +32, ett halvt block per rad) och muren däröver upp till klerestoriets bänk (+39) är en blindarkad; portalerna har gavlar med lutande krön av trappor, krabbor och korsblomma, släta fält med en rosett, och dörrblad av `cathedral_door` (ny, del 0 plankor, del 1 gångjärnsband) som står öppna inåt; strävbågarna lutar ett block per rad från +48; korset på sydgaveln är sju högt och fem brett; perrong med dubbeltrappa från östra terrassen ned till nedre kyrkogården; pelare med bas, ringar och kapitäl; valvets nock har en ribba med en slutsten per travé. Skalet är cirka 320 000 block. Sista skalomgången: `cathedral_arch` (valvsten med utskuren båge, facing + kind 0 anfang, 1 och 2 brant par, 3 spets) bär alla portalers bågar, tornportalerna har spetsbågig öppning, `cathedral_weathering` (sluttande avtäckning med droppnäsa) sitter på alla strävpelares avsatser, tornens båge mot sidoskeppet är lika bred som skeppet. Offline-bilder av skalet: en strålföljare över `CapitalCathedralShape` (kvartsblock, trappor och hällar med) låg i sessionens scratchpad och är inte incheckad.

Avvikelser från planen: tvärskeppets armar har fyra travéer om tio (inte tre), klerestoriets fönster är 19 höga, 20 sidokapell (16 i långhuset, 4 i koret), glas och masverk är tunna plan (`PlaneBlock`) i stället för rutor av glasrutetyp. Insidan lystes av osynliga ljusblock; med inredningen är de låga borta där lampor ger ljuset, de höga under valven står kvar (se inredningens stycke). Fem av prästerskapets platser i `CapitalClericSpawns` flyttades ur de nya murarna, resten av tabellen står kvar.

Kvar: folkets platser (de 27 i prästerskapet står ännu inte vid möblerna). Marken runt kyrkan och inredningen är byggda, se de två nästa styckena.

**Läge, kyrkans omgivning (2026-12-08, byggd, inte committad).** `CapitalCathedralGrounds` är ren geometri som skalet (elva delar, cirka 46 000 skrivningar, störst `cathedral west range` med 9 700) och frågar staden genom `Land` (`CapitalCathedral.LAND`: tomt, nivå, öppen mark). `CapitalCathedral.parts()` ger nu 33 delar: skalets 22 och sedan `cathedral parvis`, `cathedral west close`, `cathedral cloister`, `cathedral west range`, `cathedral chapter house`, `cathedral sacristy`, `cathedral upper churchyard`, `cathedral graveyard`, `cathedral graveyard walls`, `cathedral canons walk`, `cathedral precinct`. Omgivningen byggs efter skalet, eftersom den tar upp dörrar i kyrkans murar. `/capital rebuild cathedral` tar alla.
- **Parvis** (x 13..108, z −326 till gatan): `cathedral_paving` i fält om tio block med svarta ramar och en sliten ruta i mitten, mittgången x 54..66 bandad var femte rad med en karmosinröd sten på axeln, svart kant med `street_bollard` mot gatan, tio lindar i bäddar med stenkant (`BEDS`), bänkar, åtta lyktstolpar, predikokors vid (48, −312). Gatan är stadens egen kullersten.
- **Väster**: flaggad gångbana x −14..−12 längs huvudgatan; förplats framför västportalen (x −11..−1, z −478..−434); korsgång med arkader (kolonnetter, spetsbågar av `cathedral_arch`, bröstmur), pulpettak av skiffer, bjälklag och vägglyktor, gräsgård x 6..22, z −425..−393 med brunn vid (14, −409), gruskors, tre örtbäddar och en idegran; västlänga x −11..0, z −431..−381 (refektorium z −430..−409, slype z −407..−405 med port mot gatan, parlatorium z −403..−392, trapphall z −390..−382, dormitorium ovanpå, burspråk z −420..−417, strävpelare var tionde); åttkantigt kapitelhus vid (14, −370) med mittpelare, ribbor, tre stora fönster och spira till +33, förbundet med södra gången genom en passage x 12..16; låg mur med järnräcke från västlängan till z −331 med grind vid z −347..−345, gräsmatta med lindar och grusgång till parvisen, kantsten mot gatan i sydväst. Dörr från östra korsgången in i långhuset vid x 30..31, z −398..−396.
- **Öster**: sakristia x 94..112, z −497..−482 i två våningar med dörr till koret (x 89..90, z −485..−484) och till gården i öster; övre kyrkogården x 94..120, z −431..−354 med grusgång, fyra idegranar, sex tumbor av sten, fundament för gravstenar och dörr från långhuset (x 89..90, z −398..−396); terrassmuren har järnräcke mellan strävpelarnas huvuden och en vattenkastare i varje fack, perrongen svart kant och järnräcke.
- **Nedre kyrkogården** (x 123..181, z −500..−354): låg mur med krön och räcke, lych gate vid (160, −354) med skiffertak och bänkar och en trampad väg ned till gatan, östgrind vid z −428..−426, gruskors med högkors vid (160, −427), gravrader var fjärde block med fundament, hällar, en öppen grav vid (142, −382) och ett fattighörn, åtta idegranar och fyra lutande lindar, gravgrävarens hus x 125..132, z −364..−357 med redskapsskjul, gravkor och benhus mot terrassmuren (x 124..130, z −494 och −484).
- **Norr**: kanikernas gång i en båge med radie 48,5 runt (60, −500) från västra förplatsen till sakristians dörr, kantsten på utsidan, pelaridegranar mellan kapellen, lyktstolpar, låg mur mot gatan i nordväst. Murens band på 14 block är fritt.
- **Kanter**: bröstning med räcke längs fallet i sydost (`cathedral precinct`). `CapitalCathedral.skirt` håller husen från nedre kyrkogårdens mur (två till tre block), från terrassmurens fot norr om den och från vägen x 158..162 mellan lych gate och gatan; `CapitalHouses.free` läser den. Tomten har fått remsan x 122 vid murfoten.
- **Nya block**: `cathedral_paving` (kind 0 elfenben, 1 svart, 2 sliten), `cathedral_gravel` och `cathedral_earth`. De två sista är `CapitalBlocks.PathBlock`: mot en sida där jord eller gräs ligger i samma höjd under fri luft lägger blocket en trasig frans över grannens topp (north, east, south, west), i ytterhörn en liten hög och i innerhörn en fyllning (north_east och så vidare), så att en gång får mjuk kant i stället för fyrkanter. Mot sin egen sort, kantsten, mur eller fall är kanten rak. Jorden räknar gruset som sin egen sort. Vid bygget räknas sidorna ur allt som katedralen skriver (`CapitalCathedral.beside`), i spelet ur grannarna (`updateShape`; ett diagonalt grannbyte uppdaterar inte hörnet). Gångarna läggs med långsamt växlande bredd som bara blir bredare, aldrig med ensamma rutor. Träden är modens Yew och Linden med `persistent` löv.
- **Platser för möbler**: `CapitalCathedral.spots()` ger 356 platser (vad, x, höjd över kyrkans mark, z, riktning) med namn ur `castle_furniture_cathedral.py`: nedre kyrkogården 169 `headstone`, 23 `grave_cross`, 23 `ledger`, 12 `grave_marker`, `bier` (två), `street_bench`, `open_grave`; vid muren `kneeler`, `tool_rack`, `tomb_effigy`, `figure`; övre kyrkogården 65 `headstone`, 6 `table_tomb`, `grave_lantern`; korsgången 8 `cloister_bench`, `stoup`; kapitelhuset `cathedra`, 6 `cloister_bench`, `lectern`; västlängan 18 `cot`, `refectory_table`, 2 `bench`, `lectern`, `scriptorium_desk`, `cloister_bench`; sakristian 3 `vestment_press`, 2 `chalice_cupboard`, `reliquary`, `alms_box`; parvisen `kneeler`. Alla platserna är fyllda av `CapitalCathedralRooms` (se inredningens stycke).
- **Avvikelser**: gatorna runt tomten är stadens kullersten, inte trampad mark; korsgångens gräsgård är 17 × 33 (planen 24 × 38) för att gångarna ska bli fyra breda; övre kyrkogården börjar vid x 94 (strävpelarna står till x 93); gravgrävarens hus står ett block från muren; parvisens träd är lindar, inga idegranar; ingen fontän (predikokorset valdes).
- **Test**: `CapitalTest.blocks()` bygger alla 44 delar (33 för skal och mark, 11 för inredning och lampor), kontrollerar att ingen skriver utanför sin ruta, att parvis, korsgång, gräsgård, slype, kapitelhus, sakristia, övre kyrkogården, kanikernas gång, västgrinden, nedre kyrkogården, lych gate och östgrinden nås till fots från sydporten, och att inget hus står på tomten eller i `skirt`. Bilder: `CapitalShots`-läget `cathedral` tar 26 vyer av inredning och gravar (`cw_in_*`, `cw_out_*`); med `cathedral close` på flaggans tredje rad tas i stället de 28 vyerna av omgivningen.

**Läge, kyrkans inredning (2026-12-08, byggd, inte committad).** `CapitalCathedralRooms` är ren geometri som skalet: den läser allt skal och mark har skrivit genom `World.at` och ger `puts` (område, möbel, cell, riktning, del, hur den hålls: `STANDS`, `LEANS`, `HUNG`, `TOLD`, `LOOSE`), `laid` (golvblock per område) och `errors` (ska vara tom; en möbel utan golv, vägg eller fäste hamnar där och i testet). `CapitalCathedral.parts()` lägger elva delar sist: `cathedral nave furniture`, `chapels`, `crossing`, `choir`, `transept`, `chevet`, `crypt`, `towers`, `close`, `graveyard` och `cathedral lamps`. Cirka 4 000 möbelceller av alla 74 `castle_cathedral_*` plus `cot`, `street_bench` och `wheelbarrow`; inga slottsmöbler i blått eller guld, inga möbler av vanilla-block.
- **Långhuset**: karmosinröd löpare på axeln och tvärs vid sidodörrarna, bänkrader med mittgång, predikstol med ljudtak vid västra pelarraden, dopfunt på egen matta mellan fyra ljus i första travén, vigvattenskar och offerbössor vid dörrarna, psalmtavlor, ljuskronor från valvet varannan travé, baner i två höjder på pelarna, gravhällar i golvet.
- **Kapellen**: 20 sidokapell med järngaller (grindens cell öppen) och var sitt tema (ljus, grav, helgonbild, bikt, skrå, relik, minnestavlor, bibliotek, botgörare, sakrament, chantry, baner), sju kapell i chevet där axialkapellet är rikast (altare på podium, retabel, relikskrin, knäfall).
- **Korsmitten och koret**: stjärna av `cathedral_inlay` runt sigillet, ljuskrona, baner i tre höjder på de fyra stora pelarna, korskrank vid z −468 med dörröppning x 59..61 och triumfkors mellan fyra ljus ovanpå, korstolar i två rader per sida (bakre raden ett steg upp under baldakiner), läspulpet, orgel på en fyra block hög svart sockel i västra arkaden med spelbord framför, altarskrank, högaltare på två steg med retabel, tabernakel, kredens, biskopsstol och sedilia.
- **Tvärskepp, koromgång, krypta, torn**: altare, biktstolar, bår, processionskors och baner i tvärskeppens sidoskepp, två ljuskronor och baner på gavelväggen i varje arm; minnestavlor, hällar och ljus i koromgången; kryptan med sarkofager, bennischer och vägglampor; tre klockor per torn i klockstol på +63 med rep ned till ringkammaren.
- **Husen och gravarna**: kapitelhus, refektorium, parlatorium, dormitorium, sakristia och skattkammare möblerade; de 356 platserna fyllda med blandade `headstone` och `headstone_old` (lutade efter ålder), kors, hällar, markörer, tumbor; den öppna graven är mark (grop, jordhög, plankor) med bår, skottkärra och gravmarkör.
- **Nya block**: `cathedral_carpet` (kind 0 fält, 1 bård på en sida, 2 hörn, 3 bård mot bortre sidan) och `cathedral_inlay` (0 ringband, 1 diagonal stråle, 2 rak stråle, 3 romb), båda `ArchBlock` med facing. Korstegens kant är befintliga `cathedral_dark`-trappor, inget eget block.
- **Ljus**: `CapitalFurniture.LIT_PART` tänder läspulpet, ståljus, kandelaber, relikskrin och spelbord i del 1; rökelsekaret ryker (`GLOWS`). `lamps()` tar bort 95 låga osynliga ljusblock där lamporna håller golvet på minst 7; 1 044 står kvar högre upp. Testet kontrollerar att inget golv blir mörkt.
- **Kvar och kända brister**: stora pjäser (klocka, ljuskrona, baldakiner) har krock bara i sin egen cell, eftersom möblerna saknar flercellskrock.

**Läge, putsrundan (2026-12-08, byggd, inte committad).** 4 755 möbelceller av 97 sorter; 20 nya `castle_cathedral_*` från `_polish(K)` i `scripts/castle_furniture_cathedral.py`: `organ_base`, `organ_rank`, `organ_round`, `organ_crown`, `gallery_front`, `bourdon`, `treble_bell`, `wainscot`, `brace`, `refectory_pulpit`, `serving_hatch`, `cell_partition`, `chest`, `mat`, `peg_rail`, `blind_arcade`, `wall_tomb`, `rood`, `screen_door`, `spoil_heap`.
- **Ljus**: de mörka fläckarna kom av att skalet bara hade ljus 15 på axeln och 7 ut, var 14:e i höjd, så pelarsidorna däremellan fick 0 till 3. `lamps()` flodfyller nu insidan, tar bort skalets ljus där och lägger ett rymdcentrerat gitter av `LIGHT` nivå 12 (celler där x, y, z alla är 0 eller alla är 2 modulo 4), räknar riktigt ljus (`shine`) och fyller på där en yta hamnar under 8. Cirka 21 600 ljusceller; `dim(lights, 8)` ska vara tom och står i testet.
- **Orgeln**: läktare (`tribune()`) över västportalen, golv på +12 från x 49 till 71, två stenpelare, stentrappor längs sidoväggarna, bröstning `gallery_front`; orgelhus 19 brett mot västväggen med fem runda torn (höjd 9 till 14) och flata fält emellan, ryggpositiv i bröstningen, spelbord på (60, +13, −337). Den gamla orgeln i koret är borta.
- **Klockvåningen**: klockstol av hela bjälkar (16 stolpar, +63 till +72, bjälklag på +67 och +72) som fyller kammaren, sex stora klockor med hjul och en `bourdon` i mitten på +65, åtta `treble_bell` på +71, gångbord runt väggarna på +68 med räcke, stege. Rep bara från yttersta klockraden: x 32 (väst) och x 90 (öst), z −344, −339, −335, undan portalgången.
- **Refektoriet**: två långbord med bänkar på båda sidor, högbord på mörkt podium, läsarstol i östväggen, serveringslucka, panel (`wainscot`), synliga bjälkar på `brace`, två ljuskronor.
- **Dormitoriet**: brädat innertak med åsar och hängstolpar (takrummet stängt), celler var fjärde block med `cell_partition`, bädd, kista, matta, klädhängare, nattljus, bönehörna i sydöst.
- **Övrigt**: kapitelhuset har stenbänk runt alla väggar med blindarkad över och biskopsstolen som mittsäte; koromgången väggravar (`wall_tomb`), tumbor, ståljus vid varje kapell och fler hällar; korskranket är fem högt med dörrbåge och `rood` ovanpå, fyra ljuskronor runt korsmitten i stället för en på axeln; kryptan har grundarens grav längst in i mittgången; den öppna gravens jordhög är `spoil_heap` med spade.
- **Bilder**: `CapitalShots` läge `cathedral` tar 38 vyer (`cw_<namn>.png`).
- **Kända brister**: dormitoriets tak är platt.

**Läge, tredje rundan (2026-12-08, byggd, inte committad).** 5 947 möbelceller av 100 sorter; tre nya `castle_cathedral_*`: `bell_cage` (0 knut där stolpe och bjälkar möts, 1 sträva, 2 stolpfot på syll, 3 stolpe med bjälke åt ett håll), `handrail` (run, träräcke vid en golvkant) och `stair_rail` (0 räcke på cellens västkant, 1 östkant; står i cellen bredvid ett trappsteg och ett upp).
- **Klockstolen** är nu smäckert virke (8 px, järnband): `bell_frame` 0 som stolpar och 2 som bjälkar, `bell_cage` i knutar, fötter och strävor, så att man ser klockorna genom stommen. Klockornas axeltappar ligger på bärbjälkar på +66 (väst x0+3 och x0+7, öst x0+11 och x0+15), gångbordet har `handrail`. Västtornets rep står på x 33, östtornets på x 89.
- **Orgeln**: fem block högre (tornen 14 till 19, fortfarande under rosen som börjar på +39), `stair_rail` på båda trapporna, bröstningen `gallery_front` är en hel cell hög med öppen arkad.
- **Refektoriet**: läsarstolen har två trappsteg längs väggen (z −416, −417), öppning mot trappan och baldakin (tre delar, `tall3`); bonader på långväggarna mellan strävorna.
- **Dormitoriet**: bönehörnan är ett avskärmat oratorium (x −5..−1, z −386..−382) bakom `gallery_front`, ingång vid östväggen.
- **Folket**: `CapitalCathedral.POSTS` (33 poster: ärkebiskop, tre präster, tre munkar varav en organist, två systrar, tre korsångare, tre korbarn, sex ringare, tre paladiner, två pilgrimer, dödgrävare, två gravvaktare, fyra sörjande) sätts sist av delen `cathedral people` genom `CapitalCastleFolk.set`, alla står stilla på sin post. `CapitalCleric.placed()` (bit 16 i varianten) gömmer modellens egna rekvisita (del `site`: pulpet, klockställning, gravsten, grop) där möbeln finns på riktigt. `CapitalClericSpawns.SPOTS` har bara Templet kvar; `man` anropas inte, så inga dubbletter, och `/capital rebuild cathedral` tar bort dem genom `CapitalCastleFolk.clear` innan de sätts igen. Varje post kontrolleras mot möbleringen (`CapitalCathedral.unposted()`: ledig cell, golv, inte i en gång) i `capital_clerics` och `capital`.
- **Bilder**: `CapitalShots` läge `cathedral` tar 35 vyer (klockstol, orgel, läsarstol, oratorium och `folk_*`).

## Temple: bygget (plan 2026-12-08)

Landmärke 16 (plan 397, −330), öster om floden. Folket finns redan (se "Cathedral and Temple", `CapitalClericSpawns`, `ClericKind`). Tron är den äldre, tysta tron på lund och vatten: olinnat lin, mossgrönt, trä och brons, sigill ett löv i en ring.

Användarens riktning (2026-12-08): templet ska vara **katedralens motsats, inte en andra kyrka**. Lågt, gammalt, lugnt och invuxet i sin park. En rund tempelring med pelargång av vittrad sten och tungt mörkt timmer under ett brett, lågt, ärgat bronstak som är öppet i mitten mot himlen, runt en helig källa och ett mycket gammalt träd. Parken är minst lika viktig som byggnaden. Fas 1 är skalet och parken; möbler och folk kommer efter granskning.

**Marken (ur `plan.png`)**
- **Parken** är planens gröna yta (kind green och building, 42 487 block, nivå +6): x 286..499, z −471..−209, cirka 213 × 262. Det är stadens största landmärkestomt, så **inget togs från grannarna**.
- **Floden** ligger strax väster om parken (kajkant vid x cirka 282, vatten på nivå 0, sex block under parken). Mellan kajen och parkens mur finns en remsa mark på tre till sex block.
- **Gator**: bron över floden (gatan från (180, −335)) når parkens västkant vid x 287..290, z −350..−340. Samma gata fortsätter från parkens nordöstra kant vid x 393..407, z −437..−429 mot muren. Planens park ligger alltså över gatan, och parkens grusgångar är förbindelsen. Inga gator i söder eller öster.
- **Grannar**: husmark (kind ground) runt om, ett brunnstorg vid (390, −480) i norr, stadsmuren 20 till 25 block öster om parken.
- **Förut**: gräs med vilda växter, inga träd (parkerna hade ingen egen plantering), och en tomtfärgad cirkel med radie 30 där templet skulle stå.
- **Omritat i `gen_capital_map.py`**: tempelringen (radie 24,5) med den öppna gården, offerhallen, källhuset, väktarstugan, dammens två flikar och gångarna. `plan.png` ändras bara inom x 367..439, z −401..−280, och tomtens yta är densamma.

**Form (alla höjder över parkens markblock g = b + 6)**
- **Tempelringen**, mitt (397, −330). Sockel i ett steg (golv på +1) ut till radie 23,5 med en halv trappstegsring utanför. Gården innanför radie 9,5 ligger ett steg lägre, på marken.
  - **Gården**: det stora trädets ö (radie 3,4), källans damm runt den (radie 3,4..6,6, ett block djup), en krans av mossiga stenar, gräs och mossa, ett halvsteg upp till golvet.
  - **Tolv timmerstolpar** (`temple_post`) på radie 11, åtta höga, under en ringbjälke på +10 med knäsnedsträvor (`temple_bracket`).
  - **Tjugofyra stenkolonner** (`temple_column`) på radie 20, fyra höga, under en ringbjälke på +6. Mellan kolonnerna en låg mur av `temple_stone` utom vid de fyra axlarna.
  - **Taket**: ett enda lågt tak av `temple_roof_slab` som faller utåt ett halvt block per rad, från gårdens kant (+12,5) till takfoten på radie 24,5 (+5,5). Takfoten skjuter ut 4,5 block utanför kolonnerna. Inga trappade helblock.
  - **Det stora trädet** är en ask (modens Ash): stam tre block tvärs med rötter över ön, sju grenar ut över gårdens kant, krona cirka 35 tvärs och topp på +31. Det går upp genom takets öppning.
- **Offerhallen** söder om ringen: x 388..406, z −304..−283, dörr mot omgången och en mot söder.
- **Källhuset** (badhus) öster om ringen: x 424..436, z −336..−324, med ett nedsänkt bad (radie 2,6) som källan matar.
- Båda husen och **väktarstugan** (x 378..390, z −398..−389, nordväst om norra gången) byggs av samma `hall()`: ett skift gammal sten, timmerstolpar var tredje block med bräder eller galler (`temple_lattice`) emellan, hammarband, bindbjälkar och valmat bronstak med två blocks takfot.
- **Gongpaviljongen** vid (428, −368) och **meditationspaviljongen** på dammen vid (322, −370): fem block i kvadrat, fyra snidade stolpar, bjälkring på snedsträvor, lågt pyramidtak med bronsknopp. Den på dammen står på pålar med brädgolv (`temple_planks_slab`, vattenfylld) och har en spång från norra stranden.

**Parken**
- **Mur**: låg torrmur längs hela tomtgränsen (ett block `temple_stone` eller `temple_stone_mossy` och en täckhäll, mossa här och där), ingen järnräcke. Två **timmerportar** (två stolpar på sigillstenar, tvärbjälke på snedsträvor, litet bronstak): västporten vid (288, −345) mot bron och norrporten vid (400, −430).
- **Gångar**: två grusgångar (`temple_gravel`) från portarna till ringens väst- och nordaxel. Jordstigar (`temple_earth`) genom lunden till stenringen, från offerhallens söderdörr, österut förbi mossträdgården till norra gången, över bron och runt dammen, till klivstenarna, spången, stugan och gongen. Båda är `PathBlock` med fransad kant.
- **Vattnet**: rännilen (`temple_channel`) lämnar källans damm västerut, går in under golvet, kommer fram under sockeln vid (373, −338), går genom ett runt kar vid (364, −341) och ut i dammens lilla flik. Dammen har en stor flik runt (322, −370), en liten runt (350, −356) och en hals emellan. Över halsen en **låg välvd bro** av tunna hällar (x 337..339, z −368..−356, hjässa +3), över lilla fliken **klivstenar** (`temple_stepping_stone`), näckrosor, vass av högt gräs och ormbunkar på stranden.
- **Rännilen är ett block, inte rinnande vatten**: riktigt vatten finns bara i dammen, karet, källans damm och badet, alltid som stillastående källblock med fast mark eller sten på alla sidor.
- **Lunden** i sydväst (x under 388, z över −322): höga bokar och kastanjer tätt, mörk mark av podsol och mossa, ormbunkar. I övrigt glesare blandat (bok, ask, lind, tall, rönn, hassel), pilar och alar vid dammen, rönn och hassel i mossträdgården. 192 träd.
- **Mossträdgården** öster om ringen runt (458, −316): mossa med en ström av småsten, bumlingar, ormbunkar.
- **Stenringen** vid (405, −246): nio resta stenar (`temple_monolith`, två till fyra höga) på radie 8 runt en flat offersten, i en glänta av barr och mossa. Åtta ensamma resta stenar i parken.
- **Sju vägkapell** vid stigarna: mossig fot, sigillsten (`temple_sigil`), bronshäll och en offerhäll framför.

**Nya block (`temple_*`, 24 stycken, genom `draw_capital_blocks.py` och `gen_capital_blocks.py`)**
`temple_stone` och `temple_stone_mossy` (sammanhängande som ashlar), `temple_dressed` (+ slab, stairs, wall), `temple_paving` (kind 0 vittrad, 1 mossa i fogarna, 2 sliten), `temple_gravel` och `temple_earth` (`PathBlock`), `temple_roof` (+ slab, stairs, tre varianter), `temple_bronze`, `temple_sigil`, `temple_timber` (bjälke med axis), `temple_planks` (+ slab), `temple_post` och `temple_column` (kind 0 fot, 1 skaft, 2 huvud; modeller), `temple_bracket` (facing), `temple_lattice` (plan), `temple_channel` (ny `ChannelBlock`: north, east, south, west), `temple_stepping_stone` (ny `SteppingStoneBlock`, waterlogged), `temple_monolith` (kind 0 fot, 1 mitt med sigill, 2 topp). Mossa på marken är vanilla Moss Block och Moss Carpet, som såg bra ut.

**Koden**
- `CapitalTempleShape` (ren geometri: ringen, taket, offerhallen, källhuset, det stora trädet; `hall()`, `hip()`, `tree()`), `CapitalTempleGrounds` (parken; frågar staden genom `Land.plot`), `CapitalTemple` (block per kod, tomten, delarna, `spots()`). 12 delar i `CapitalRing.steps()` efter katedralen: `temple circle`, `temple roof`, `temple hall of offerings`, `temple spring house`, `temple great tree`, `temple park ground`, `temple park water`, `temple park gates`, `temple park stones`, `temple keepers lodge`, `temple gong pavilion`, `temple park trees`.
- Tomten (`CapitalTemple.plot`): inga hus (`CapitalHouses.buildable`), ingen slänt eller vild växt (`CapitalRelief`), ingen tomtfärg (`CapitalGround`), inget gatuliv mot muren (`CapitalStreetLife`). `/capital rebuild temple` bygger om den.
- `CapitalShots`: läget `temple` på flaggans tredje rad (23 vyer, `cw_temple_*.png`).
- En strålföljare för offline-bilder låg i sessionens scratchpad (`temple1/prev/Render.java`) och är inte incheckad. Den kontrollerar också att inget vatten kan rinna ut.

**Platser för möbler (kommande `castle_temple_*`)**: `CapitalTemple.spots()` ger 76 platser: 22 `stone_lantern`, 8 `seat`, 7 `wayside_shrine`, 16 `offering_bowl`, 3 `offering_table`, 2 `offering_stone`, 2 `offering_box` vid portarna, `bronze_bowl`, 4 `bath_bench`, `linen_rack`, `gong`, `gong_mallet`, 2 `prayer_mat`, och i stugan 4 `cot`, `table`, `bench`, `chest`, `hearth`.

**Folket (inte flyttat i fas 1)**: de nio platserna i `CapitalClericSpawns.SPOTS` står kvar som gissningar och anropas inte. De bör flyttas så här när möblerna finns: äldsten mediterande i omgången vid gårdens kant framför trädet (cirka (397, +2, −342), vänd mot söder mot trädet); en präst välsignande på västra tröskeln (374, +2, −330), en läsande i offerhallen vid offerbordet (397, +2, −288), en som går mellan gongpaviljongen (428, −366) och norra gången; två akolyter mediterande på paviljongen på dammen (322, −370), en som bär offer mellan offerhallens norra dörr (397, −302) och offerstenen i gården; en kapellväktare vid vägkapellet (318, −347) och en som går med rökelsekar mellan stenringen (405, −250) och kapellet vid (340, −268).

### Läge (2026-12-09, skal, park, möbler och folk byggda, inte committat)

Templet är byggt i två omgångar: skal och park (fas 1), sedan en omgång som rättade det svaga, möblerade och ställde ut folket. `CapitalTemple.parts()` ger 13 delar: skalets fem, parkens sju och sist `temple people`. Testet räknar cirka 165 000 skilda block.

**Rättat i omgång 2**
- **Stigar:** vägarna är splines (`curved`), grus 3 brett och jord 2 till 3 brett utan brus i bredden. Trodden Grove Earth är ljusare, en trampad brun. Fransen mot gräs fanns redan (`PathBlock`), den syntes bara inte mot den nästan svarta jorden.
- **Det stora trädet (omgång 3):** egen bark, Old Oak Bark (`temple_bark`, fåror längs axeln) och Mossy Old Oak Bark (`temple_bark_mossy`) nedtill. Stammen är cirka sex bred vid foten, har ny kontur i varje lager och sväller ut i ett stöd mot varje rot. Sju rötter är egna modeller (`castle_temple_root` rakt, `castle_temple_root_diag` snett; del 0 hög, 1 lägre, 2 spetsen) som faller ut i dammen och dess kant. Sex grenar går i en båge, två gånger två block tjocka närmast stammen och ett block i spetsarna, och delar sig i två; varje cell följer på den förra över en sida och allt trä som inte hänger ihop med stammen byggs inte. Kronan sveper om grenarnas yttre halvor, har en kupol överst och lämnar himmel över gården. `castle_temple_hanging_moss` under de tunna grenarna. 14 osynliga ljus (nivå 14) runt dammen och under kronan.
- **Flyglarna:** hall, källhus och stuga har valmat tak nedtill och sadeltak upptill (`roofed`) med gavelspetsar av bräder, rygg, `castle_temple_finial` i nockändarna, takfot tre block ut med `castle_temple_rafter`, veranda med stolpar (hallen i söder, stugan i öster), dörrblad (`castle_temple_door`) och galler över dörren.
- **Bron (omgång 3):** ett tunt valv, fem brett: ett block tjockt vid anfangen och ett halvt i hjässan, öppet under, däck som en mjuk puckel i halva steg, en halv blocks kant längs sidorna som löper ut på bankarna.
- **Mossträdgården (omgång 3):** vid (453, -317) med oregelbunden kant, mark av Temple Garden Moss, två större bäddar av Raked Temple Gravel (`temple_raked`, en `PathBlock` vars kant fransar ut över mossan) med mjuk kontur och en mossö med stengrupp (`castle_temple_boulder`) i varje, rundade buskar (`castle_temple_shrub`, sju tunna lager), stenlyktor, fågelbad, trampstenar av Temple Paving. Stigen går öster om den.
- **Podzol** är bytt mot Grove Leaf Litter (`temple_litter`).
- **Parken:** ormbunksdrev i lunden, blomsterängar med en sort per fläck, vass (`castle_temple_reeds`) i klungor vid vattnet, fallna stockar, klippta buskar längs de två grusvägarna in, lutande träd och tvillingstammar, tallar utan grenkors.
- **Smått:** takknoppen är `castle_temple_finial`, plintens steg är Temple Dressed Stone Stairs där ringen går rakt, rännilen faller ur plinten genom `castle_temple_spout` vid (373, -338).

**Möbler:** 42 delar `castle_temple_*` i `scripts/castle_furniture_temple.py`. Geometrin lägger dem som koden `FURN` (index i `CapitalTempleShape.F`, riktning, del), så de går samma väg som blocken och de gamla reserverade platserna finns inte kvar. Ljus: `castle_temple_hanging_lamp` under båda bjälkringarna (24) och under hallarnas bindbjälkar, `castle_temple_stone_lantern` i gården, i trädgården och längs alla vägar, `castle_temple_hearth` i stugan. Osynliga ljus (nivå 11) sitter kvar under ringtaket utom precis vid en lampa, och under takfoten.

**Folk:** `CapitalTemple.POSTS` (9), satta av `temple people` genom `CapitalCastleFolk.set`; `CapitalClericSpawns.SPOTS` är tom. Elder vid offerstenen i gården, Temple Priest och prästinna vid hallens offerbord, Acolyte på matta i gången och vid bassängen, Shrine Keeper vid gongen, i paviljongen på vattnet, i stenringen och vid stugans dörr. Bara poster, ingen dialog eller AI.

**Tester:** varje `castle_temple_*` står någonstans och har golv, tak eller vägg; ljus minst 3 på varje golv under ringtaket; nio poster på fritt golv; vattnet instängt; allt nås till fots från västra porten.

**Kända brister:** hallens tak är stort och går ihop med ringtaket till en T-form uppifrån; gavelspetsarnas kant är trappad; det stora trädets stöd vid foten är fortfarande staplade block och grenen närmast stammen är en fyrkantig balk sedd från gården; brons ändar och däck är trappade i hela och halva block (valvet är öppet men bron är ingen mjuk båge); mossträdgården är platt; `capital_clerics` (katedralens munk "should stand on the floor") och `capital_mage_kinds` föll någon gång av tio körningar i omgång 2 och gick igenom i nästa (inte sett i omgång 3, orsaken inte utredd); `/capital rebuild temple` är inte kört i en riktig värld.

## Cathedral and Temple

The people of landmark 15 (the Cathedral and its graveyard, plan 60, -380) and 16 (the Temple and its park, 397, -330). One entity type, `CapitalCleric` (`capital_cleric`, one spawn egg), a `ClericKind` each: invulnerable placeholders (only /kill), persistent, not pushed, no monster targets them, two lines each on right-click.

**Faiths (new lore, proposals to be approved):**
- **The Cathedral** keeps a *Church of the First Light*: it tends candles in memory of a first light it only half knows (a nod to the Spawn Spirit in `lore/spawn-spirit.md`; the Church does not know who she is). Black, ivory, deep crimson, little dull gold. Its sigil is a **flame standing in an arch that is open below** (paladins' tabards, the archbishop's cope and mitre); it is not the city's emblem.
- **The Temple** is an older, quieter faith of grove and water: it asks nothing and reads no signs. Undyed linen, moss green, wood, bronze. Its sigil is a **leaf in a ring**.

- **Kinds (16, 5 skins per gender):** archbishop, priest, monk (men), sister (women), chorister, choir child, bell ringer, gravedigger, grave keeper, mourner, pilgrim, paladin; temple elder, temple priest/priestess, acolyte, shrine keeper. No temple gardeners (`CapitalWorker` has them).
- **Variant (synced int):** kind | female << 8 | skin << 9 | activity << 12; **mode:** 0 rest, 1 walking, 2 at work.
- **Activities:** kneeling prayer, blessing (the hand drawn in an arch), reading at a lectern or from a held book, singing (mouth opens, the choir keeps one time), swinging a censer (a thread of smoke), digging, sweeping a grave, a lantern held over a stone, ringing (a bell in its own wooden frame), standing and kneeling mourning, a pilgrim's staff, a paladin's watch and vigil over a planted sword, meditating cross-legged, offering, tending a shrine.
- **Look and poses:** `scripts/gen_capital_clerics.py` (on the workers' body, face painter and arm solver) writes `CapitalClericGeometry`, `CapitalClericPoses`, `textures/entity/capital/cleric/`, the egg and, once, the lang lines; `--preview <dir>` for pictures. `CapitalClericModel` mirrors its `posed()`.
- **Spawns:** the Cathedral's 33 people stand at posts by its furniture (`CapitalCathedral.POSTS`, set by the build; see "Läge, tredje rundan"). `CapitalClericSpawns` keeps the Temple's table of 9 (not called yet): the elder (a woman) at the back of the temple circle. **The Temple does not exist yet: its spots are on the bare plot; move them when it is built.**
- **Known limits:** standing props (lectern, headstone, bell frame, shrine, grave) belong to the person and are not real blocks: they clip into walls if a post is close to one and sink away when it walks; the bell makes no sound; kneeling and sitting do not change the hitbox.
- **Test:** `capital_clerics` (`CapitalClericTest`).

## Library: bygget (plan 2026-12-09)

Landmärke 17, lärdomskvarteret söder om Cathedral, mitt på planens (55, −185), nivå +14. Ett värdigt stadsbibliotek: inte en kyrka och inte ett magikertorn. Varm honungsgul sten med fält av rödbrunt tegel, mörk ek, grågrön skiffer och kopparnock. Inget stadsblått, inget av Cathedrals karmin, svart och guld, inget av magikernas lila.

**Tomten.** Planen hade en T-formad byggnadsyta på 86 × 36 plus ett skaft på 30 × 28 (ungefär 3 700 rutor) utan gata intill. Biblioteket har fått en egen muromgärdad tomt: x 15..98, z −206..−129 (84 × 78), trädgården norr om den x 32..84, z −229..−207 (53 × 23) och en stenlagd hals x 47..63, z −128..−125 ned till brunnstorget vid (55, −115). Det är ungefär 4 100 rutor husmark som tagits från grannkvarteren, allt på nivå +14; en remsa på tre rutor utanför murarna hålls fri från hus. Terrasskanten mot +24 går snett nordväst om tomten och rörs inte. Cathedrals sydfasad ligger 125 rutor norrut på +24: trädgårdsgrinden i norr ligger på bibliotekets mittlinje (x 55), fem rutor väster om kyrkans (x 60), så tornen står rakt fram när man går ut i trädgården.

**Formen** (höjder över tomtens markblock):
- **Läsesalen** går öst-väst, 67 × 23 (x 22..88, z −182..−160), elva fack om sex rutor. Golv på +3, väggkrön +21, taklist +22, nock +34 med kopparrulle på +35. Inne är den tre våningar hög och öppen i mitten: stenpelare i två rader, gallerier i ek på +9 och +15 runt om med balustrad och knän, öppna takstolar, höga rundbågiga fönster i tre rader. Bokhyllor som alkover mellan pelarna och ytterväggen på alla tre plan.
- **Frontespisen** mitt på sydsidan (x 46..64): loggia med tre rundbågar fem rutor breda överst på en bred trappa, däröver ett glasat burspråk med fem lufter, den öppna boken huggen i överstycket över dörren, gavel till +32.
- **Två flyglar** norrut (13 × 23 var, nock +21) på var sida om en upphöjd lärdomsgård (29 × 23, golv +3): västra har scriptorium och bokbinderi nere och kartrum uppe, östra har arkiv nere, föreläsningssal och bibliotekariens studerkammare uppe, och ett valvslaget kassavalv i källaren under arkivet (golv −5).
- **Trapptornet** i sydöstra hörnet, åttkantigt, nio rutor tvärs över, spindeltrappa till båda gallerierna och upp till en observatorielanterna på +33, kopparhuv, armillarsfär på +43. Det är husets enda höjdaccent: 57 över stadens grund mot Cathedrals nock på 104 och spiror på 159.
- **Gården** har pelargång på tre sidor under pulpettak, grusgångar i kors, plats för ett solur, två örtsängar och ett träd, och en skärmmur med grind och tre steg ned till trädgården.
- **Omgivningen:** stenlagd förgård (flags med ljusa band och kantsten, sockel för en staty, två lindar i stenramar, fyra `street_lamp_post`, pollare i halsen mot torget), gräsremsor med låg mur mot söder, två sidogårdar med grindar, och trädgården bakom med grusgångar (`library_gravel`, fransad kant), rabatter och grind i norr.

**Egna block (`library_*`, 35 st):** `library_ashlar` och `library_brick` (sammanhängande 8 × 8-bilder), `library_dressed` (+ slab, stairs, wall), `library_plinth` (den släta, utåtlutande sockeln, sluttar åt de sidor som är fria), `library_string`, `library_cornice`, `library_sigil` (tre block: den öppna boken), `library_slate` (+ slab, stairs, tre nyanser), `library_copper` (+ slab), `library_leaded` (klart blyglas, tre varianter), `library_arch` och `library_window_head` (rundbågens stenar, sex slag, sexton skivor per sten så att bågen är en riktig kurva; fönstrets har glaset i sig), `library_rake` (gavelns lutande krön), `library_weathering`, `library_pier`, `library_column`, `library_finial`, `library_paving` (tre slag), `library_parquet`, `library_gravel`, `library_beam`, `library_planks` (+ slab, stairs), `library_panel` (ljusare ek sedan runda 2), `library_bracket`, `library_balustrade`, `library_shelf` (fyra slag, tre slumpade bokbilder var), `library_armillary`.

**Möbler (`castle_library_*`, 61 slag, 1 178 rutor).** Allt löst i huset är egna möbelblock ur `scripts/castle_furniture_library.py`; inga möbler av vanliga block och inga osynliga ljus. `CapitalLibraryShape.furnish()` och `CapitalLibraryGrounds` lägger dem som `Spot(what, x, y, z, facing, part, hold)`, där `hold` säger vad möbeln vilar på (STANDS, LEANS, HUNG, FREE).
- **Trapporna** är öppna timmertrappor: `flight` (steg med vangstycken och balustrad), `newel` vid foten (mitt, västkant eller östkant) och ett vilplan på en enda smal svarvad stolpe (`landing_post`, två rutor hög).
- **Ljuset** kommer bara från riktiga lampor (283 st): `pier_lamp` på pelarna, `chandelier` i salens mitt, lampor i kedja från bindbjälkarna över övre galleriet, `lamp_standard` (fot och huvud) inne och på förgården, `wall_lantern` i pelargången och `walk_lantern` i trädgården. Varje golvruta inomhus har ljus 7 eller mer.
- **Rummen:** läsesalen (reading table, bench, alcove desk, lectern, globe, great globe, catalogue cabinet, librarian's desk, book ladder, rug), scriptoriet (scribe's desk, ink shelf, paper stack), binderiet (binding press, sewing frame, glue pot), kartrummet (map table, map rack, wall map), arkivet (archive table, chest, study case), kassavalvet (strongbox, strongroom door, chained book), föreläsningssalen (lecture bench, lecture desk, slate board), studerkammaren (study desk, study chair), lanternan (telescope, star chart).
- **Ute:** statue på sockeln, garden bench, garden urn, bee skep, sundial, herb label, grindar (yard, court, garden) och ett grovt gårdsträd med 2 × 2 stam på (60, −202).

**Folket (15, bara på post).** `CapitalLibrary.POSTS` är tabellen: vem, ruta, håll, roll och `placed`. Sista delen, "library people", sätter ut dem med `CapitalCastleFolk.set`, så att `/capital rebuild library` först tar bort de gamla och ingen blir dubbel. Ingen AI utöver att stå på posten.

| Vem | Post (x, y över mark, z) | Roll |
|---|---|---|
| Head Librarian | 55, 4, −172, bakom librarian's desk | LIBRARIAN |
| Librarian | 63, 4, −179, vid catalogue cabinet | LIBRARIAN |
| Librarian | 46, 10, −180, nedre galleriet | LIBRARIAN |
| Scholar | 25, 4, −176, vid lectern | SCHOLAR |
| Scholar | 43, 4, −180, vid reading table | SCHOLAR |
| Scholar | 67, 10, −164, alkov på galleriet | SCHOLAR |
| Scribe (två) | 30, 4, −191 och 30, 4, −188 | SCHOLAR |
| Bookbinder | 34, 4, −200, vid sewing frame | TAILOR |
| Map maker | 33, 10, −201, vid map table | MAPMAKER |
| Archivist | 74, 4, −184, arkivet | CARETAKER |
| Lecturer | 80, 10, −203, vid lecture desk | LIBRARIAN |
| Astronomer | 94, 34, −165, lanternan | MAPMAKER |
| Porter | 58, 4, −157, loggian | CARETAKER |
| Gardener | 49, 4, −194, örtsängen | GARDENER |

`placed` (bit 16 i variantens tal hos `CapitalWorker` och `CapitalTownsperson`) gömmer modellens egen arbetsplats där en riktig möbel står, som hos `CapitalCleric`. Flaggan måste ligga i varianten innan `addFreshEntity`, annars tappas den i worldgen. De sex gissade raderna i `CapitalPlacesSpawns` är borta.

**Kod:** `CapitalLibraryShape` (byggnaderna och möblerna som rena tal), `CapitalLibraryGrounds` (omgivningen), `CapitalLibrary` (block, delar, tomt, POSTS). Tolv delar, byggda sist i `CapitalRing.steps()`. `/capital rebuild library` bygger om bara bibliotekets chunkar. Bildlägen (rad 3 i `run/capitalshots.flag`): `library` tar alla 70 vyerna, `library,libraryfix` bara de 18 som ändrades sist.

**Test (`CapitalTest`):** tolv delar med "library people" sist; varje `Spot` är rätt möbel och hålls av något; alla 61 slagen används; inga osynliga ljus och inga främmande möbler; ljus 7 eller mer på alla golv inomhus; gångvägar till alla rum och poster; 15 poster, alla olika, nåbara och ljusa (Gardener står ute och är undantagen ljuset).

### Läge (2026-12-09, runda 2 byggd, inte committat)

- **Byggt:** skal, förgård, gård och trädgård (runda 1), och i runda 2 alla möbler, lampor, trappor, grindar och folket på post. 37 831 block, 1 178 möbelrutor, 15 personer.
- **Rättat i runda 2:** öppna gallertrappor i timmer i stället för massiva block, komponerade gavlar, rundbågar som riktiga kurvor, grovt gårdsträd, lugn sockel (`library_plinth`), nattljus från riktiga lampor, ljusare panel i flyglarna.
- **Svagt än:** trappstegen är hela plankblock mellan vangstyckena; kartrummets södra ände är tom; fönstren lyser inte utifrån på natten (fasaden lyses bara av förgårdens lampor); de röda accentfläckarna i stenläggningen från runda 1 är kvar; Scholar vid (25, 4, −176) sitter vid modellens eget lilla bord bredvid riktig lectern. Bildvyerna `library_turret_stair` (visar bara vägg) och `staff_astronomer` (teleskopet skymmer honom) behöver nya kameror.
- **Inte byggt:** folkets AI (de står på posten), uppdrag, böcker att läsa.
- **Planen:** `gen_capital_map.py` ritar tomten som grönyta med byggnaderna i; `plan.png` ändrades bara inom x 12..98, z −230..−129.
- **Heightmap:** `gen_heightmap.py` kördes om; `library_finial` (smal modell på hel kub) står nu i skriptets `SOLID`.

## Melee Guild: bygget (plan 2026-12-08)

Landmärke 12 (plan −295, 3), distrikt `common`, hela tomten plan på nivå +14. Vald form (användaren, 2026-12-08): **Kämparnas fäste**, en tung hall i grov grå sten med strävpelare, hörntorn och porttorn mot gården, under rödbrunt tegeltak med järnbeslag. Den ska skilja sig tydligt från Archery Guilds jaktslott i korsvirke och Magic Guilds ljusa torn. Färger: rödbrunt läder, järn, oblekt linne; inget stadsblått, inget guld.

**Tomten (ur `plan.png`)**
- **Hallen** (kind building): x −352..−238, z −11..17 (114×28), långsidan mot gården i söder.
- **Västflygeln** (kind building): x −356..−334, z 24..80 (22×56).
- **Gården** (kind square): x −359..−231, z −12..92. Planens tre ringar: (−308, 55), (−270, 72), (−252, 38), radie 12.
- Gatan kommer in från väster på z 18..22, mellan hallen och flygeln.

**Upplägg**
- **Hallen:** porttorn mitt på sydsidan (−295) med gillets fana, ett hörntorn i varje ände. Inne, från väster: matsal och kök, **Hall of Arms** i mitten (öppen upp i takstolarna, Guildmasters högsäte, långbord, troféer av korsade vapen, sköldar längs väggarna), rustkammaren och Armourers smedja med härd i öster. Övervåning: sovsal för rekryter, instruktörernas rum, Guildmasters kammare.
- **Västflygeln:** Quartermasters förråd och skrivpulpet, Field Surgeons sjukstuga med bäddar, tvättrum. Ett öppet skärmtak mot gården längs hela flygeln, med bänkar för dem som ser på.
- **Gården:** stenlagd runt om, packad sand och Trodden Earth där man slåss. Tre sparringringar med stolpar och rep, en rad halmgubbar och pålar framför hallen, drillplan med linjer i sydväst, vikthörna vid flygeln (stenar, stång, sandsäckar i en ställning), vapenställ och vattentunnor vid varje ring, en duellbana för Duelists.

**Egna block (familj `martial_*`)**: rubble (grov mur), dressed (+slab, stairs, wall), banded (bård med järnband och nitar), rödbrunt taktegel (+slab, stairs) om stadens `RED_TILES` inte räcker, smalt blyinfattat fönster med järngaller.

**Egna möbler (`scripts/castle_furniture_melee.py`, id `castle_melee_*`)**: training_dummy, pell, ring_post (rep, löpande), weapon_rack, spear_rack, shield_wall, armour_stand, grindstone, forge_hearth, weights, weight_bar, sandbag_frame, practice_bin (träsvärd i tunna), hall_table, hall_bench, high_seat, banner, trophy, bunk, surgeon_table, bandage_shelf, quartermaster_desk, arms_chest, brazier, chandelier (järnhjul), water_barrel, tally_board. Emblem: **korsade svärd över en sköld**, järn på rödbrunt.

- **Möbler (byggda och utplacerade 2026-12-08):** `scripts/castle_furniture_melee.py`, 31 block `castle_melee_*` med egna texturer `mel_*`: training_dummy, pell, ring_post, ring_rope, ring_corner, weapon_rack, spear_rack, shield_wall, armour_stand, grindstone, forge_hearth, weights, weight_bar, sandbag_frame, practice_bin, hall_table, hall_bench, high_seat, banner, post (smal stolpe: part 0 skaft, 1 huvud med strävor åt båda håll längs `facing`s tvärriktning, 2 skaft med lykta), great_banner (1 bred, 4 hög, delar 0-3 nedifrån, syns från båda sidor så den också kan hänga fritt under en bjälke), trophy, bunk, surgeon_table, bandage_shelf, quartermaster_desk, arms_chest, brazier, chandelier, water_barrel, tally_board. Sätts med `CapitalFurniture.of("melee_<namn>", facing, part)`.
  - **Två höga** (part 0 nere, 1 uppe): training_dummy, pell, weapon_rack, spear_rack, armour_stand, sandbag_frame, high_seat, banner.
  - **Löpande öst-väst** (part 0 ensam, 1 västände, 2 mitt, 3 östände; vrid `facing` för nord-syd): ring_post, weight_bar, hall_table, hall_bench.
  - **Varianter per part:** shield_wall (0 heater, 1 round, 2 kite), trophy (0 korsade svärd, 1 korsade yxor, 2 sönderhuggen sköld), weights (0 tre stenar, 1 en stor, 2 två av olika storlek).
  - **Bunk:** två lång och två hög, huvudändan i väster: part 0 väst nere, 1 väst uppe, 2 öst nere, 3 öst uppe.
  - **Ringen:** ring_post är stolpe med rep, ring_rope ett repspann utan stolpe, ring_corner en hörnstolpe (vid `facing` north går repen mot öster och söder). Ett hörn, sedan omväxlande rep och stolpe, ger en ring av valfri storlek.
  - **Väggpjäser** (ryggen mot z = 16, ingen kollision): weapon_rack, shield_wall, banner, trophy, bandage_shelf, tally_board. chandelier hänger från blocket ovanför.
  - **Ljus:** forge_hearth 13, brazier 14, chandelier 15. Bara glöden och lågorna har `light_emission`.
  - Bilder utan spelet: `python scripts/castle_furniture_melee.py <mapp>` (en remsa per pjäs, `sheet.png`, `sheet_far.png`). Kontroll av filer och referenser: `--check`.

**Teknik**: som Magic Guild. Ny palett `Looks.MARTIAL` i `CapitalCastle.Look`, slottets hall- och tornbyggare återanvänds, ny byggare `CapitalMeleeGuild` med `Part`-steg i `CapitalRing` efter Archery Guild, rumsteman i `CapitalCastleRooms`. Folket sätts ut av bygget (`CapitalCastleFolk.set`), och `CapitalMeleeSpawns.SPOTS` används då inte. Kämparnas rekvisita i modellen (halmgubbe, vikter, slipsten) ska döljas när de står vid ett riktigt block. `/capital rebuild melee`.

**Faser**
1. Palett + `martial`-block, hallens och flygelns skal med tak och torn, gårdens mark. Bildrunda.
2. Möbelsetet och interiörerna.
3. Gården: ringar, halmgubbar, drillplan, vikthörna, skärmtak.
4. Folket på plats; `/capital rebuild melee`.

**Läge (alla fyra faser byggda 2026-12-08, inte committade):** skalet står, rummen har fått egen arkitektur och möbler, gården är inredd och folket står på plats. `CapitalMeleeGuild.parts()` ger tio delar i ordning: `melee yard`, `melee hall`, `melee wing`, `melee gate tower`, `melee west tower`, `melee east tower`, `melee rooms`, `melee furniture`, `melee yard props`, `melee surrounds`; de körs i `CapitalRing` efter Archery Guild och av `/capital rebuild melee` (bara gillets egna chunkar). Block: `martial_rubble` och `martial_dressed` (båda `AshlarBlock` med sammanhängande textur), `martial_dressed_slab`/`_stairs`/`_wall` och `martial_banded` (foglösa `martial_dressed_block`), `martial_iron`, `martial_leaded_pane`, `martial_tile` (+`_slab`, `_stairs`; tre slumpade texturvarianter) och `martial_panel` (mörk ekpanel med järnnitar: bröstpanel och skärmväggar). Palett `Looks.MARTIAL`. Skalet: egna takkupor (`CapitalMeleeGuild.dormer`; ventilkuporna är borttagna), tung nock, portal 7 bred och 7 hög med fällgaller och lyktor, tre great_banner i bredd på porttornets panel, tornhuvar över konsoler, flygelns östvägg slät under lean-to-taket. Rummen (`CapitalMeleeRooms`): varje rum får först sin stomme med hjälparna `joists` (bjälklag under taket), `post` (smal ekstolpe av möbeln `post`: skaft, ett skaft med lykta och ett huvud med strävor upp mot bjälken), `wheel` (chandelier under en bjälke), `arcade` (stenpelare med bågar), `wainscot` (tre block `martial_panel` där det står `martial_rubble`), `hood` (härdkåpa) och `floor`, sedan möbler. Hall of Arms: flagstones med gång av `martial_dressed`, bredare podium, härdomfattning av sten med troféer bakom high seat, great_banner mellan fönstren, på tvärväggarna och under varje takstol, en sköldfris under bindbjälkarna och en längs galleriets front, fyra långbord i hallens riktning med mittgången fri, panelskärm under galleriet. Mess: plankgolv, stolprader, panel, bås i söder. Kitchen: flagstones, i tre delar: köket runt härden med kåpa (ugnar i härdens flank, worktable på tre sidor, hanging_food över borden), en rad worktable mitt i rummet längs gången mellan dörrarna (gången z 0..3 är lagd med setts mellan två rader `martial_dressed` och står fri, `CLEAR`) med tre stolpar med lykta, och söder om gången mellan dörrarna en arkad mot scullery (`martial_dressed`-golv, street_trough som disktråg, water_barrel) och larder bakom en mellanvägg. Armoury: golv av `martial_dressed`, två arkader, vapenställ rygg mot rygg i gångar, rustningar i nischer. Smithy: flagstones, ässja i stenbås med kåpa, städ framför, förråd bakom halvmur. Dormitory: britsar fyra och fyra i bås som står öppna mot mittgången (bara en panelstump vid britsarnas huvudändar), arms_chest, bänkar och brazier längs gången, fyra chandelier under bjälklaget. Instructors' room: delat av en panelvägg under södra bjälken i ett samlingsrum vid trappan (bord med bänkar, skrivpulpet, tally_board, vapen) och tre sovbås mellan två block höga skärmar, öppna däröver: stolpe med lykta i varje bås, `curtain` av olinne på järnstång i öppningen, `peg_rail` med mannens egna saker, `stool`, vapenställ i två av dem. Trapphålens räcke är slottets `rail` och `rail_corner` av trä (`CapitalMeleeGuild.flight`). Chandelier under bjälklaget i alla tre övre rum. Guildmaster's chamber: sovalkov, rådsbord under två great_banner. Flygeln: två bjälkar på stolpar; store med varurader och quartermaster_desk vänd mot söder, infirmary med sängbås öppna mot en mittgång på båda sidor och kirurgens hörn vid skorstensstocken (två surgeon_table, tre bandage_shelf, brazier, väntbänk), wash room med stenbås. Inga blå eller guldiga pjäser: slottets `washstand`, `crate` (blått märke) och `worktable` i smedjan (mat på bordet) används inte; `worktable` och `keg` finns bara i köket. `CapitalMeleeRooms.CLEAR` listar dörr- och trappvägar som `CapitalTest.blocks()` kontrollerar, tillsammans med high seat, forge hearth, great_banner på porten, en ring post och lean-to-taket. Gården (`CapitalMeleeYard`): lean-to längs flygeln (tegeltak på smala ekstolpar med strävor, bänkar, rustningar, brazier i ändarna); åskådarläktare längs östmuren vid duellbanan (`stand`: muren höjd bakom, tegeltak på stolpar, två bänkrader, sista facket förråd med spear_rack och armour_stand); tre lindar av paradens sort i upphöjda bäddar med kant av `martial_dressed` (`CapitalParade.tree`) vid x −247; varje ring inhägnad med `ring_corner`/`ring_post`/`ring_rope` i en kvadrat innanför kantstenen med en öppning (ring 1 norr, ring 2 norr, ring 3 väster) och ett skärmtak utanför: rygg av `martial_panel`, tegeltak på två stolpar, bänk, water_barrel, practice_bin och tally_board på ryggen; breda gångar av `martial_dressed` från porttornet till varje ring och ned till sydporten (`CapitalMeleeGuild.WALKS`); pell och training_dummy omväxlande på pell strip och en andra rad mot flygeln; drill square med en rad setts per led, spear_rack fritt längs väst- och östsidan vända inåt, brazier i hörnen, drillmästarens block (3 x 3 `martial_dressed` med trappsteg) i söder och bakom det en fanstång av `post` med två great_banner under en rå; vikthörna (`weights`, `weight_bar`, `sandbag_frame`); duellbana av plank på östsidan (`PISTE`); brunn, tråg och hitching posts; gårdsmur fyra block hög med krön och pelare runt de öppna sidorna, lyktstolpar innanför varje öppning och ett porthus av `martial_dressed` över sydporten x −284..−280 (`CapitalMeleeYard.arch`): pirer 2 x 3 block som står ett block framför muren åt båda håll, med sockel och band av `martial_banded`, båge med hängande slutsten, fris med tre sköldar på var sida, skärmtak av slabs och fyra `street_wall_lantern`. Ringarnas skärmtak har rygg av två block `martial_panel` mellan tre stolpar med strävor och är öppna däröver; `peg_rail`, tally_board och sköldar på ryggen. Marken runt gillet (`melee surrounds`, `CapitalMeleeYard.surrounds`, rutan X0−10..X1+9, Z0−4..Z1+10): sockel av trappsten och pirfötter utanför gårdsmuren, bruten rännsten av setts längs den, förplatser av `martial_dressed` och setts framför de tre sydportarna och de två östportarna, rännsten bakom hallen, i väster en flagstonegång runt västtornet, flaggad avsats vid gatutrappans fot, stödmur av `martial_rubble` med slabkrön där Magic Guild-kullen är högre, och ingången z 18..22 med tröskel, bandade pirer och vägglyktor. `CapitalHouses.free` lämnar `CapitalMeleeGuild.skirt` (4 block väster, 5 öster, 7 norr, 6 söder) fri från hus; gatorna runt om är fortfarande trampad mark. Folket (fas 4, `CapitalMeleeYard.people`): samma 27 som i `CapitalMeleeSpawns.SPOTS` (sort, handling, kön och skin efter radens nummer), satta med `CapitalCastleFolk.set` på fasta poster vid det riktiga blocket: Guildmaster på podiet framför high seat; fem par (shield veteran mot axe fighter och två recruits i ring 1, brawlers i ring 2, two-handers i ring 3, duelists på duellbanan); tre vid pell och training_dummy på pell strip; fyra recruits i led på drill square mot drillmästaren på sitt block; en instruktör vid ring 1 och en vid drill square; två som lyfter i vikthörnan; armourer vid grindstone i smithy, quartermaster vid sin pulpet i store, surgeon vid surgeon_table och en recruit som lindar armen vid väntbänken i infirmary. `CapitalFighter.placed()` (bit 16 i den synkade varianten) döljer modellens egen stående rekvisita (halmgubbe, vikter, slipsten, bord) för dem bygget satt ut; det som hålls i händerna visas som förut, och de tre vid bänk lutar sig ett halvt block fram mot det riktiga bordet (`CapitalFighterModel`). Spawn egg-kämpar är oförändrade. `/capital rebuild melee` tar bort dem genom `CapitalCastleFolk.clear` (efter `origin`) och sätter dem igen. Tester: `CapitalTest.blocks()` räknar 27 utsättningar i ett bygge, `capital_melee_kinds` kontrollerar flaggan. `CapitalMeleeSpawns.man` anropas inte. Bilder: `CapitalShots`-läget `melee` tar 21 vyer (10 ute, 11 inne). Nya möbler i `castle_furniture_melee.py`: `peg_rail` (tre varianter), `curtain` (tre delar) och `stool`; lyktan på `post` lyser nu (ljus 13 bara på delen med lykta, `CapitalFurniture.LIT_PART`). Bilder: `CapitalShots`-läget `melee` tar 15 vyer (fyra sidor från luften och i ögonhöjd, västra ingången, kitchen, sovbåsen, ett skärmtak, vikthörnan, armourer, sydporten i mörker). Sett i bild 2026-12-08: rekvisitan är dold, armourer står synlig vid sin grindstone (rustningarna flyttade till väggen), stenarna i vikthörnan är möbeln `weights` på marken och svävar inte. Inte sett i bild: sydgatan i ögonhöjd (kameran stod i ett hus, flyttad i koden efteråt) och västra ingången från trappfoten (kameran stod för lågt bakom trappans krön, flyttad). Svagast nu: husen i norr och söder står kvar tätt mot gillets gator (5 till 6 block), och förplatserna i söder är små.
- **Hallen:** markplan y = g (planens nivå 14), övervåning g+8, takfot g+15, nock g+34. Tvärväggar x −315 och −275 upp i taket; **Hall of Arms** x −314..−276 öppen till takstolarna, galleri g+8 längs sydväggen (z 13..15). Nere från väster: kök x −350..−335, matsal −333..−316, Hall of Arms, rustkammare −274..−258, smedja −256..−240 (alla z −9..15); dörrar i mellanväggarna på z 2..3. Uppe: sovsal x −350..−316, instruktörer −274..−258, Guildmasters kammare −256..−240, galleriets dörrar z 14..15. Trappor: (−324..−317, z −9..−8) uppåt österut och (−266..−259, z −9..−8) uppåt västerut. Dörrar ut: porten x −296..−294 genom porttornet (z 16..23), köksdörr i västgaveln z 0..1, smedjans dörr i östgaveln z −7..−6.
- **Torn:** porttorn x −301..−289, z 11..23, golv g+8/16/24/32, krön g+41, stege (−292, 21), fanans fält x −297..−293, y g+10..g+15 på z 23. Hörntorn väst x −358..−348, z 7..17 och öst x −243..−233, z 9..19: golv g+8/16/24, krön g+32, dörr till hallen på båda plan.
- **Smedjans skorsten:** östgaveln, x −239..−237, z 0..6, topp g+40; härdens öppning i väggen x −239, z 2..4, y g+1..g+3. Öppna spisar i nordväggen: x −347..−346 (köket) och −296..−294 (Hall of Arms), z −10.
- **Västflygeln:** övervåning g+6, takfot g+11. Rum från norr: förråd z 26..41, sjukstuga 43..62, tvättrum 64..78, ett loft över allt; mellanväggar z 42 och 63 med dörr x −345..−344; trappa (−354..−353, z 27..32) uppåt söderut; dörrar mot gården i östväggen z 33..34, 52..53, 70..71. **Skärmtaket (fas 3)** vilar på konsolerna utanför östväggen: x −333, y g+6, var fjärde z från 26 till 78.
- **Gården:** ringarna har radie 10,4 med kant av `martial_dressed`, drillplan x −326..−288, z 71..89, pålremsan framför hallen x −284..−250, z 21..25. Inga hus, marknadsstånd eller träd på tomten (`CapitalMeleeGuild.plot`).
- Bilder: `capitalshots.flag` rad 2 `ringdistricts`, rad 3 `melee` (21 vyer, ca 5 min).

## Melee Guild

The guild at plan landmark 12 (-295, 3). Its people are placeholders (`CapitalFighter`, entity `capital_fighter`, one spawn egg): invulnerable (only /kill), persistent, not pushed, no monster targets them; right-click gives one of two lines per kind (`TribeDialog`). The guildmaster says the guild takes no recruits while the Capital is closed. Ranks, tests and training for the player are not built.

- **Kinds** (`MeleeKind`, male and female, 5 skins each): guildmaster (a grey veteran with old cuts and two fingers gone from the left hand, brigandine, half-cloak, greatsword; the Capital's is a woman), weapon instructor, duelist (rapier and dagger), shield veteran (mail, nasal helm, heater shield), greatsword fighter, axe fighter, spear drillmaster, brawler (bare arms, wrapped hands), recruit (oversized padded jacket, wooden sword), armourer, quartermaster, field surgeon.
- **Colours:** deep red-brown leather, iron, off-white linen. No city blue or emblem, no gold.
- **Work** (`MeleeKind.Act`, packed in the synced variant): sparring A/B (partners two blocks apart face to face, brawlers one; B is A half a loop later and the blades meet at both strikes), straw man, line drill, sandbag lifting, binding a forearm, and each kind's own (the armourer grinds an edge, the quartermaster writes, the surgeon rolls bandages, the guildmaster watches and points). Rest: leaning on the weapon, arms crossed, wiping the brow.
- **In step:** sparring and drill loops are all 48 ticks and run on the world's clock; they work 65 s and rest 15 s together (the drill half a turn later).
- **Props** (straw man, weights, grindstone, benches) are model parts of the person, not blocks: they sink away when it walks and do not block anything. One set by the guild's build (`CapitalFighter.placed()`, bit 16 of the variant) stands at the real block and shows none of them; what it holds in its hands stays. A fighter from the spawn egg or a command keeps its own props.
- **Spawns:** the hall and its yard are built (see "Melee Guild: bygget"), and the guild's build sets the people itself: `CapitalMeleeYard.people()` places the cast of 27 with `CapitalCastleFolk.set`, each at a fixed post by the real thing it works at (rings, duelling piste, pells, drill square, weights, grindstone, desk, surgeon's table); nobody walks a route. `CapitalMeleeSpawns.SPOTS` is now only the cast list (kind and act by row; gender and skin by row number); its coordinates and `man` are not used. `/capital rebuild melee` removes them through `CapitalCastleFolk.clear` (by the chunk each was set in) and sets them again.
- **Generator:** `scripts/gen_capital_melee.py` (geometry, key frames, skins, egg, lang; `--preview <dir>`; prints blade gaps and hands that fall short). It builds on `gen_capital_workers.py` (body, faces, arm IK).
- **Test:** `capital_melee_kinds` (`CapitalMeleeTest`).

## NPC-utplacering avstängd (2026-12-07)
På användarens begäran sätts inga nya NPC:er ut i staden. Bara portvakterna (två Guards och en Captain) som förut.
Allt annat finns som spawn-ägg. Slå på igen genom att anropa respektive `Spawns.man` i `CapitalRing`.

## Nobles, shops, forecourt and catacombs

En entitet, `capital_citizen` (spawnägg: Capital Citizen, slumpad roll och kön), med en `CitizenRole`. Samma sort som Special places:
en `CapitalWorker` i allt utom utseende och repliker, oskadlig platshållare, högerklick ger en av två repliker. 4 skinn per roll och kön.
**De sätts inte ut någonstans** (ingen spawntabell, ingen koppling till `CapitalRing`/`CapitalRebuild`): bara spawnägg.

| Del (landmärke) | Roller |
|---|---|
| Adelskvarteret (24) | Lord / lady (samma roll, kön avgör), young noble, noble child, valet / lady's companion, house guard (husets egna färger, inget stadsvapen) |
| Butiker och saluhallen (6) | Jeweller, bookseller, furrier, hatter, spice merchant, curio dealer, weapon shop keeper, toymaker, chandler, cheese and wine merchant, market porter |
| Förgården utanför Kungsporten (26) | Petitioner, refugee, refugee child, travelling pedlar, waiting mercenary, tent dweller |
| Katakomber och kloaker (27, 29) | Rat catcher (utan hund), tomb keeper, sewer cleaner, grave robber |
| Östra hantverkarmarknaden (19) | Potter (drejskiva), weaver (ståvävstol), carpenter (hyvelbänk), cooper (band på tunna), leatherworker, cobbler (läst), glassblower (pipa och ugn), basket weaver |

- **Generator:** `scripts/gen_capital_citizens.py` (bygger på `gen_capital_places.py` och `gen_capital_workers.py`, så rättningar där
  följer med vid nästa körning). Skriver `CapitalCitizenGeometry`, `CapitalCitizenPoses`, `textures/entity/capital/citizens/`, ägget och
  replikerna. `--preview <dir>` ger bilder.
- **Rekvisita** (diskar, ställ, tält, gryta, sarkofag, fälla) är delar av personens modell utan kollision, och sjunker undan när den går.
- **Test:** `capital_citizens_people` (`CapitalCitizenTest`).

## Great Square: bygget (plan 2026-12-09)

Landmärke 5, stadens stora torg, mitt på planens (−58, 132), nivå +6. Planens torgyta är en avrundad oval på 13 927 rutor (x −132..17, z 76..189) där fyra huvudgator löper in: slottsvägen från norr vid (−88, 78), östra vägen vid (16, 121), södra vid (−62, 188) och västra vid (−131, 136). Torget bygger bara på planens torgrutor. Inga tomter har tagits från husen runt om, så `CapitalHouses`, `CapitalRelief`, `CapitalGround` och `CapitalGroves` är orörda. Stadens egen kantsten (de två yttersta rutorna mot husen) ligger kvar.

**Mittpunkten** är en upphöjd rund terrass (radie 26, tre steg upp till +2) med låg balustrad, öppen i de fyra väderstrecken. På terrassen en ring av tolv lindar (radie 18) vars stammar går rakt ned i stenlagda trädgropar, bänkar och åtta lyktor parvis vid ingångarna. Mitt på står fontänen, skulpterad som en rotationskropp i egna modeller (skivor om 1/16 ruta, riktiga rundningar och inga trappstegskurvor), 1,75 gånger bredare och 1,6 gånger högre än första omgången: bassängkant, vattenspegel, trumma med lejonmasker i brons, stor och liten skål på balusterfötter och överst en **kolonn** (`castle_square_finial`, tre rutor): profilerad bas, kannelerat skaft som smalnar lite uppåt, kapitäl under en fyrkantig abakus och ett klot i ärgad brons med förgyllt band och en liten krona. Där södra vägen kommer in står två släta kvadersocklar med var sin **bronsurna** (`castle_square_urn`). Kolonn och urnor är runda i halvpixelskivor. Terrass och fontän genereras som en kvart som vrids runt: 59 fontänblock och 62 terrassblock, tabellerna i `CapitalSquareFountain`.

**Stenläggningen** är lugn i ögonhöjd. Inga ringkonturer längre:
- Egen sten `square_paving` i tre sorter: blek kalksten, mörk smågatsten och röd sandsten.
- Under terrassen blek platta. Från varje gatumynning ett rakt blekt band med fransade kanter in till terrassen, med en röd sten här och där, och ett solfjädersfält (`Paving.FAN`) runt terrassfoten.
- Marknadsfälten i kullersten, promenaden längs husen i kullersten med fransad kant, resten stadens flags med `CapitalGround.wear`.

**Kanterna.** Fem arkader på de rakare sidorna i egen sten (`square_ashlar`, `square_dressed`, `square_dressed_slab`, `square_column`, `square_arch`, ljus kalksten): bakvägg i kvader som nu dras ända fram till husen (inga glipor), tre rutor bred gång, rundbågar på kolonner, bjälklag och pulpettak i skiffer. Framför arkaderna en allé (träd var sjätte ruta), stammarna rakt ned i små stenlagda gropar utan liggande rotstockar. I de rundade hörnen promenaden med träd, lyktor och bänkar.

**Livet på torget:**
- **Marknaden** fyller östra och västra halvan: 96 stånd i par längs riktiga gångar, fyra sorter under markiser i krapprött, ockra och mossgrönt, varor, lådor, tunnor, säckar och handkärror vid gångarnas ändar. Mellanstånden har en lykta i markisen (`castle_square_awning_lantern_*`, ljus 13).
- **Marknadshallen** i östra halvan: tak på åtta ekstolpar (`castle_square_pavilion_post`, stenfot, stolpe och huvud med fyra strävor), bjälklag, trappat skiffertak, ett långt handelsbord med varor, två lyktor.
- **Härolds-estraden** i nordväst, **brunnen** och **skampålen** i sydväst som förut.
- Vid varje gatumynning (7 rutor in) två fanstänger som ramar in gatan med planteringskärl bredvid. Den tippade gatulivskärran vid rampen är borta.

**Slottsvägens ramp.** Slottsvägen kommer ned från terrassen (nivå 14) på en ramp, 28 × 16 rutor, som ligger på torgets norra planrutor. De rutorna räknas som gata (`CapitalWays.WAYS`), inte torg. Norra arkaden börjar därför vid x −71, och hillebardiärerna står vid rampens fot.

**Ljus.** Riktiga lyktor i linjer, ungefär hälften så många som förut: en ring om åtta vid terrassfoten, åtta på terrassen vid ingångarna, par längs gatubanden var elfte ruta, promenaden var sjuttonde, rampfoten, två i marknadshallen och lyktorna i markiserna. `street_wall_lantern` i arkaderna. Inga osynliga ljusblock.

**Folk** (bara på post, `CapitalSquare.POSTS`, sista delen "square people"): 38 personer. En försäljare eller bagare bakom vart femte stånd och två i hallen, utroparen, vattenbärare, sopare, lykttändare, kärrkarl, två hillebardiärer vid rampens fot, sergeant och vakter, resande, en bard, en gatunge och en tiggare. Bara befintliga roller.

**Kod:** `CapitalSquareShape` (fontän, arkader, estrad, brunn, skampåle), `CapitalSquareGrounds` (stenläggning, marknad, promenad), `CapitalSquare` (block, delar, poster), `scripts/castle_furniture_square.py` (möbler och fontän). Kopplat i `CapitalRing.steps()`, `CapitalStreetLife` (inget gatuliv på torget), `CapitalRebuild` (`/capital rebuild square`), `CapitalCastleFolk`, `CapitalShots` (läge `square`) och `CapitalTest`.

### Läge (2026-12-09, tredje omgången, byggt, inte committat)

Torget står: 13 delar (12 byggdelar och "square people"), ungefär 35 500 block, drygt 3 400 möbler och 38 personer på post. Andra omgången gav terrassen, den större fontänen, 96 stånd i två marknadshalvor, marknadshallen, allén, lugnare stenläggning, hälften så många lyktor i linjer, egen arkadsten och arkadväggar ända fram till husen. Tredje omgången: bronskungen är borttagen. Fontänen har en kannelerad kolonn med bronsklot och krona (`castle_square_finial`), södra vägen har bronsurnor på släta socklar (`castle_square_urn`), och träden har inte längre liggande rotstockar vid foten. Nya block sedan första omgången: 59 fontän- och 62 terrassblock, `castle_square_finial`, `castle_square_urn`, `castle_square_pavilion_post`, tre `castle_square_awning_lantern_*` och fem stenblock (`square_ashlar`, `square_dressed`, `square_dressed_slab`, `square_column`, `square_arch`). `capital*` och `heightmap*` går igenom.

Kvar att putsa:
- Arkadtaken och hallens tak använder fortfarande Library-skiffer och -bjälkar (`library_*`).
- Terrassens översta steg visar tunna mörka skarvar mellan skivorna.
- Inga fruktpyramider på marken, bara varor i stånden och i hallen.
- Riktiga vagnar och folkets AI saknas: folket står bara på post.

## Market Hall: bygget (plan 2026-12-09)

Landmärke 6, Saluhallen, planens (−232, 182), distrikt `common`, nivå +6. Stadens täckta matmarknad: en lång basilikahall på stenarkader med hög takfot, ljusgaller och lanternin längs nocken, som de gamla franska *halles*. Den ska skilja sig från Library (honungssten, tegel, skiffer, koppar), Cathedral (karmin, svart, guld) och Melee Guild (grå bruksten, oxblodstegel). Färger: rosa sandsten, mörk väderbiten ek, kalkvit puts, ett tak av mörka spån (silvergrå-bruna, varken skiffer eller tegel), krapp och ockra i markiserna. Inget stadsblått.

**Tomten (ur `plan.png`).** Planens byggnadsyta är rektangeln x −288..−177, z 155..208 (112 × 54), allt på nivå +6, utan gata intill: gatan x −303..−298 löper nord-syd väster om den med nio rutor husmark mellan, och tvärgatan z 232..237 ligger 24 rutor söderut bakom en rad husplatser. Saluhallen tar därför husmark i två remsor: förplatsen väster om hallen ut till gatan (x −297..−289, z 155..213) och **Market Lane**, en körväg för kärror längs södra sidan (x −297..−177, z 209..213), från gatan till bakgården. Tomten blir x −297..−177, z 155..213 (121 × 59, ungefär 1 100 rutor husmark tagna). Tre rutor utanför hålls fria från hus. Gatan i väster går söderut mot hantverksgatorna (landmärke 7), så förplatsen och körvägen vetter åt det hållet.

**Formen** (höjder över tomtens markblock):
- **Hallen** x −274..−202 (tolv fack om sex), z 168..196. Mittskeppet z 175..189 (15 brett) mellan två arkadlinjer på z 174 och 190, sidoskepp z 169..173 och 191..195.
- **Ytterväggarna** (z 168 och 196) är öppna arkader mot gatorna: en rundbåge fem bred i varje fack (öppen y 1..4, båge y 5..6, riktiga kurvor i skivor), pelare på facklinjerna med pilaster ett block ut, krönlist y 9. Sidoskeppen har pulpettak av spån från y 9 vid takfoten upp till y 15 mot mittskeppet, bräder under.
- **Mittskeppets arkader:** runda kolonner (bas, skaft, kapitäl, y 1..7) med rundbågar fem breda (y 8..9) och mur till y 15. Över sidotaken ett **ljusgaller i korsvirke**, y 16..22: syll, stolpar var tredje ruta, blyinfattade fönster två breda (y 17..20), kalkputs (y 21), hammarband (y 22).
- **Taket:** sadeltak av spån 45° från y 23 vid takfoten till nock y 32, bräder under. Synliga takstolar i varje facklinje: bindbjälke y 22 med knän, hanbjälke och åsar y 26, kungsstolpe och nockås. **Lanterninen** sitter på nocken över de sex mittersta facken (x −256..−220): jalusier av ek på båda sidor (y 31..33), eget litet sadeltak till y 36 med gavlar.
- **Gavlarna** (väster mot förplatsen, öster mot bakgården): stengavlar med list och lutande täckning (`market_rake`), knäsatser vid takfoten och en knopp i toppen; strävpelare på arkadlinjerna. Västgaveln: stor portbåge fem bred (y 1..8) mitt för mittskeppet, två sidoportar tre breda, bågar för sidoskeppen, tre rundbågiga fönster i rad över porten, och **marknadsklockan** (tre gånger tre rutor, rund urtavla i skivor, bronsring, timstreck och visare) på en slät panel av huggen sten, en ventil av jalusier i gavelspetsen. Östgaveln: körport för kärrorna in till förrådet, samma fönster, ventil.

**Inne** (alla möbler egna `castle_market_*`):
- **Stånden** står i två rader längs mittgången (gång z 178..186, nio bred): bakhylla på z 175 (189), ståndsägaren på z 176 (188), disk på z 177 (187) mot gången. Mellanväggar av smala ekstolpar på facklinjerna, ett plankhuvud med lykta över varje disk och en målad skylt ovanpå. Två fack per hantverk: **slaktare** (köttställning med skinkor och sidor, huggkubbe-disk), **fiskhandlare** (fisk på krossad is på lutande disk, istunnor), **bagare** (brödhylla, disk med limpor), **ost** (hylla med ostar, disk), **kryddor** (hylla med burkar, disk med öppna säckar och kryddkoner), **grönsaker och frukt** (trappstegsställ med lådor, disk med korgar).
- **Mitten** (fack 5 och 6, under lanterninen): **marknadsfogdens kontor** i norr (en bod av plank med disk mot gången, skrivbord, hylla med liggare, penningskrin), **vågmästarens bord** i söder med den stora balansvågen i en ram av ek och vikter.
- **Krogen** i sydöstra hörnet (fack 9 och 10 söder): disk med fat, kaggställ, en grill med spett och glöd; bockbord och bänkar i sidoskeppet utanför.
- **Förrådet** i östligaste facket (båda sidor): bodar av plank med hyllor, lådor, tunnor och säckar, och körporten ut mot bakgården.
- **Västligaste facket:** anslagstavla och prislista, bänkar, bärarnas säckkärror.
- **Sidoskeppen:** varor staplade mellan pelarna, istunnor och huggkubbar bakom stånden, sitplatser vid krogen. Lyktor hänger i kedja från arkadbågarna och sitter på konsol på kolonnerna och pelarna.

**Ute:**
- **Förplatsen** (x −297..−275): stenlagd med ljusa band från gatan till portarna, två lindar i stenlagda gropar, lyktstolpar, en pump med tråg, kärror och handkärror, väggmarkiser mot gaveln vid sidoportarna, säckar och lådor vid dem.
- **Norra promenaden** (z 155..167): stenlagd, lindar i rad, bänkar och lyktor mellan sidoskeppets bågar och husen.
- **Market Lane** (z 197..213): körväg av gatsten med kantsten och gångbana längs hallens sydsida, parkerade kärror, lyktor.
- **Bakgården** (x −201..−177, z 158..208): gatsten, mur i norr och öster, öppen mot Market Lane med grindstolpar. Två kärror som lastas av vid körporten, staplade lådor och tunnor, hö vid en krubba, vattenho, hitching posts och ett skärmtak mot norra muren.

**Egna block (`market_*`):** `market_stone` (rosa sandsten, sammanhängande bild som `AshlarBlock`), `market_dressed` (+ slab, stairs), `market_string` (list), `market_column` (bas, skaft, kapitäl), `market_arch` (rundbågens stenar, sexton skivor), `market_rake`, `market_finial`, `market_shingle` (+ slab, stairs, tre slumpade bilder), `market_beam`, `market_planks` (+ slab, stairs), `market_plaster`, `market_louvre`, `market_bracket`. Ritas av `draw_capital_blocks.py`, modeller av `gen_capital_blocks.py`.

**Folket (bara på post).** `CapitalMarket.POSTS`, sista delen "market people" med `CapitalCastleFolk.set`: två slaktare (BUTCHER), två fiskhandlare (FISHER), två bagare (BAKER), en ostförsäljare (SELLER), en kryddhandlare (APOTHECARY), en grönsakshandlare (SELLER) och en bonde (FARMER), vågmästaren (MONEYCOUNTER), marknadsfogden (ORDERCLERK), två bärare (DOCKER), en kärrkarl i bakgården (CARTER), krögaren (INNKEEPER), en kock vid grillen (COOK), en servitör (SERVER), tre handlande (TRAVELLER), sopare på förplatsen (SWEEPER) och två vakter (GUARD). Inga gamla gissade poster för saluhallen fanns i spawntabellerna.

**Kod:** `CapitalMarketShape` (hallen, taket, inredningen som rena tal), `CapitalMarketGrounds` (förplatsen, promenaden, körvägen, bakgården), `CapitalMarket` (block, delar, tomt, POSTS). Kopplat i `CapitalRing.steps()`, `CapitalHouses`, `CapitalRelief`, `CapitalGround`, `CapitalGroves`, `CapitalStreetLife`, `CapitalRebuild` (`/capital rebuild market`), `CapitalCastleFolk`, `CapitalShots` (läge `market`) och `CapitalTest`.

**Möbler (`castle_market_*`, `scripts/castle_furniture_market.py`, 37 sorter):** disk för varje handel (kött, fisk, bröd, ost, kryddor, grönt) med varorna på, köttställning med krokar, brödhylla, osthylla, kryddhylla med örtknippen, grönsaksställ, fisktunna på is, huggkubbe, ståndstolpe (tre höga), plankhuv med målad list och lykta i mitten, målade skyltar (två block, fyra motiv var), lyktstolpe, kedjelykta, vägglykta, den stora vågen, vågmästarens bord, fogdens pulpet, hylla, kassakista, pall, krogdisk, ölfat på bock, grill, bockbord, kärra (två celler, tunnor eller säckar), säckkärra, skärmtak, höhäck och klockan (3 × 3 på västra gaveln). Gatuuppsättningen och torgets stånd återanvänds ute.

### Läge (2026-12-09, runda 2 byggd, inte committat)
Inredningen godkänd och orörd. Runda 2, utsidan: båda gavlarna har nu en urtavla sju block bred (`castle_market_clock_0..6`, fem gånger fem celler som var och en ritar sin femtedel) på en släthuggen panel med list, konsollist under och huv över, ett trefaldigt rundbågefönster och lufthål i gavelfältet, konsolfris under gavelns täckstenar, en liten klockstapel med klocka (`castle_market_bell`) i toppen, utskjutande gesims i takfotshöjd och profilerade arkivolter över portar och fönster. Långsidorna: avsatsband och krön på pilastrarna, gesims under sidoskeppets takfot, gördelgesims över sidotaket och gesims under skeppets takfot. Lyktstolparna mitt i gången borta; i stället lyktor på stånd-stolparna mot gången, på arkadens kolonner och vid portarna inne (ljus 7+ överallt inne). Förplatsen: fyra stånd med markiser längs vägen in, bänkar, två lyktstolpar vid porten. Bakgården: lastkaj av plank framför körporten med lyftkran (`castle_market_hoist`), två vagnar med kapell (`castle_market_wagon`), varor runt dem, en bärare till (26 personer). Kvar: bakgården ser fortfarande gles ut från sydost; vagnarna syns inte i bilden; gavelns nedre aisle-delar är släta.

## Craft Streets: bygget (plan 2026-12-09)

Landmärke 7, Hantverksgatorna, planens (−330, 269), distrikt `common`, nivå +6. Ett kvarter av verkstäder i stadens godkända korsvirke (samma block och sätt att bygga som `CapitalKit`: utkragade våningar, branta tak i lager, gavlar och takkupor, skorstenar), där hantverket syns från gatan och väller ut på den. Färger: kalkvit, ockra, rosa och salviagrön puts mellan mörka timmer, rött och umbra tegel på taken (ingen skiffer: den läser som stadsblått bland grannarna), sten i bottenvåningen på hälften av husen, krapp och ockra i tygerna. Inget stadsblått.

**Tomten (ur planen).** Husmark mellan gatan x −303..−298 i öster och generatorns gränd på x −336 (ränna x −337..−335), tvärgatorna z 234..238 i norr och z 296..300 i söder. Kvarteret tar huvudkroppen x −373..−304, z 254..285 och två remsor x −339..−333 ut till tvärgatorna (z 240..253 i norr, z 286..294 i söder). Tre rutor fria från hus runt huvudkroppen, en runt remsorna. Generatorns gränder på x −336 och z 252 bygger på `buildable`, så de försvinner där tomten ligger.

**Formen:**
- **Craft Street** löper öst-väst från gatan i öster till gillets förgård i väster: körbana z 267..271 av trampad jord med lera i hjulspåren och gatsten som fransar in vid kanterna, rännsten av mörka sättstenar på z 266 och 272, slitna kullerstensförkläden under utsprången (z 265, 273).
- **Tio verkstadshus**, fem på varje sida, 9 eller 10 breda och 10 djupa, var och ett handbyggt: öppen bottenvåning mot gatan (hörnstolpar, syll y 4, dörr på ena sidan), luckor nedfällda till diskar med varorna på och uppfällda som huvar över (`craft_shop_flap`), en eller två utkragade korsvirkesvåningar, gavel eller takfot mot gatan, takkupor, egen skorsten (smedjans, glasblåsarens, krukmakarens och färgarens från ugnen), en hängskylt med hantverkets motiv under utsprånget och en vägglykta på hörnstolpen. Norr: tunnbindare, vävare, ljusstöpare, glasblåsare, smed. Söder: snickare, färgare, krukmakare, skomakare, låssmed.
- **Gillets hus** stänger gatans västra ände (x −371..−361, z 262..276, fasad mot öster): stenbottenvåning med trefaldig dörr under huggen överstycke, fyra stenfönster, två korsvirkesvåningar under en brant gavel mot gatan, två skorstenar, gillets skylt, lyktor vid dörren och anslagstavlan. Inne: mästarnas långbord med bänkar, kista, hyllor, två lyktor.
- **Vävargränden** (norr, x −337..−335) ut till tvärgatan: tyglinor mellan stolpar, en spinnerska vid sitt rock, ullkorgar, bänk, handkärra, lykta.
- **Färgargränden** (söder) ut till tvärgatan: färgkar längs båda sidor, hudar i ramar, garvarens skavbock, pump och tråg, färgat tyg på linor mellan radernas baksidor, lykta.
- **Brunnen** där gränderna korsar gatan, med bänkar och ljus sten runt; lyktstolpar vid korsningen, vid förgården och vid gatans mynning.
- **Ute vid dörrarna:** tunnbindarens tunnor, snickarens handkärra med plank och lådor, krukmakarens krukor, smedens kol och ved, låssmedens kärra, färgarens kar, regntunnor vid husens stolpar, källarluckor. Tyg och tvätt hänger tvärs över gatan mellan utsprången (y 7).

**Möbler (`castle_craft_*`, `scripts/castle_furniture_craft.py`, 44 sorter):** butiksdisk (två block, åtta sorters varor), lucka (fyra kantfärger), hängskyltar (tre block, tolv motiv), smedjans härd med bälg och huv (två höga, glöd), städ, kyltunna, verktygshylla, ny tunna (två skeden), bandhylla, täljbock, stäveld, hyvelbänk (rad), svarv, lutade plank, sågbock, vävstol (två halvor), spinnrock, tygbalar, ullkorgar, färgkar (fyra färger), färgkittel (glöd), härvställ, ljusställ, vaxgryta (glöd), ljushylla (glöd), glasugn (glöd), marmorbord, glashylla, drejskiva, brännugn (glöd), kruk­hylla, krukor (fyra grupper), skomakarbänk, stövelhylla, låssmedens bänk (rad), nyckeltavla, hudram, skavbock, tyglina (fyra), tvättlina (fyra) och linstolpe. Gatuuppsättningen och saluhallens lyktor, hyllor, pallar, kista, kärra och bockbord återanvänds.

**Folket (bara på post).** `CapitalCrafts.POSTS`, sista delen "crafts people" med `CapitalCastleFolk.set`: mästaren i varje verkstad (smed och låssmed BLACKSMITH, tunnbindare och snickare WOODCUTTER, vävare och skomakare TAILOR, färgare LAUNDRESS, ljusstöpare CANDLEKEEPER, glasblåsare och krukmakare STONEMASON), en till i flera (smedens dräng, tunnbindarens lärpojke, spinnerska, svarvare) och en bakom disken i de flesta (SELLER), fyra kunder vid diskarna (TRAVELLER), kärrkarl (CARTER), vattenbärare vid brunnen (WATERCARRIER), ett barn (URCHIN), sopare (SWEEPER), spinnerska i Vävargränden, garvare i Färgargränden och en vakt vid förgården (GUARD). Inga gamla gissade poster för kvarteret fanns i spawntabellerna; verkstadsarbetarna i husgeneratorns hus försvinner med husen.

**Kod:** `CapitalCraftsShape` (husen och gillet som rena tal), `CapitalCraftsGrounds` (gatan, gränderna, brunnen, linorna), `CapitalCrafts` (block, delar, tomt, POSTS). Kopplat i `CapitalRing.steps()`, `CapitalHouses`, `CapitalRelief`, `CapitalGround`, `CapitalGroves`, `CapitalStreetLife`, `CapitalRebuild` (`/capital rebuild crafts`), `CapitalCastleFolk`, `CapitalShots` (läge `crafts`) och `CapitalTest`.

### Läge (2026-12-09, runda 2 byggd, inte committat)
Gatan godkänd och orörd. Runda 2, verkstäderna inne: smedjan har en murad härd mot bakväggen (tegelkinder, en utkragad tegellist över eldstaden, axlar som smalnar in i skorstenen), stor blåsbälg på bock, kolbox med skyffel, slipsten, ställ med stångjärn, verktygstavlor, låssmedsbänk som arbetsbänk, städ och kyltunna vid härden, golv av trampad jord med en stig av stenhällar från dörren till härden. Glasblåsarens ugn har fått samma murade härd, glashyllor på båda väggarna och lårar med krossglas. Alla stenhus har fått ett synligt timmerverk inne (stolpar vid bakhörnen och mitt på sidoväggarna, väggband och en tvärbjälke under taket, knän), bara där inget står. Golv: plank, stenhällar hos färgaren, krukmakaren och framför glasugnen. Vävaren har tygbalar på hyllor, härvställ och fler ullkorgar; färgaren och krukmakaren fler hyllor. Nya möbler: `castle_craft_bellows`, `coal_bin`, `grindstone`, `bar_rack`, `cullet` (49 sorter, 491 möbler). Ringen runt brunnen är nu en sorts stenhällar med trasig kant, korsningen trampad jord. Kärrkarlen står vid sin handkärra. Kvar: härdens huv är klumpig (hela block och trappsteg), timmerstolparna inne är hela block, grannkanterna runt brunnen (förklädenas kullersten) är fortfarande lite brokiga.

## Bank: bygget (plan 2026-12-09)

Landmärke 8, Banken och växlingen, planens (−138, 62), distrikt `common`, nivå +14, uppe på terrassen vid slottsvägen strax innan den går ned på rampen till Stora torget. Stadens uttalande om rikedom och ordning: ett tungt, värdigt stenhus med en toppbelyst bankhall. Det ska skilja sig från Library (honungssten och rött tegel), Market Hall (rosa sandsten), Cathedral (blek gotik) och Great Square (blek grå kalksten): mörk varmgrå granit i rustik nere, slät ljusare silvergrå granit uppe, brons, valnöt, grönsvart och vit marmor inne, bly på taken. Inget stadsblått.

**Tomten (ur `plan.png`).** Planen har en byggnadsyta x −158..−119, z 49..74 utan gata intill; slottsvägen (main street) löper snett 6 till 20 rutor öster om den, från (−113, 50) till (−98, 74), och torget ligger sydost nedanför rampen. Banken vänder fasaden mot slottsvägen (öster) och sidan med gården mot söder, mot torget. Tomten tar husmark runt byggnadsytan: x −164 till en rad innanför slottsvägens kant (`E(z)`, ungefär −119 i norr, −107 vid mitten, −100 vid z 74, och sedan in mot väster där marken faller mot rampen), z 43..83. Ungefär 1 300 rutor husmark tas; tre rutor runt om hålls fria från hus. Allt ligger på nivå 14 och korsar ingen trappa.

**Formen** (höjder över tomtens markblock; golv på +2, övervåning på +12, tak i rummen +22):
- **Huvudkroppen** x −156..−130, z 47..77 (27 × 31). Bottenvåning i rusticerad granit (`bank_rustic`, djupa fogar) från sockel till ett band på +12, slät övervåning (`bank_stone`) till fris +22 och huvudgesims +23, balustrad (`castle_bank_balustrade`) på +24 med pirar och urnor (`castle_bank_urn`) över hörn och pilastrar. Bottenvåningen har små högt sittande fönster med bronsgaller (`bank_grille`) mellan släthuggen bröstning och överstycke med slutsten; övervåningen höga rundbågiga fönster med fönsterbänk och droppkant, och pilastrar mellan fackens fönster. Fyra fack på norr-, söder- och västsidan.
- **Portiken** framför mitten av östfasaden: x −129..−125, z 55..69, två trappsteg upp, fyra kolonner (`bank_column`, kannelerade) på z 55, 59, 65, 69, arkitrav och gesims på +11..+12 och balustrad på taket (en balkong framför övervåningens mittfönster). Bakom kolonnerna stora porten, fem bred med rundbåge (+3..+10), och två fönster i de smala mellanrummen. Bronsdörrar (`castle_bank_door`) står uppslagna mot väggens insida.
- **Bankhallens tak** reser sig över huvudgesimsen mellan de lägre takterrasserna: ett lågt sadeltak av bly (`bank_lead_slope`, en halv ruta upp per ruta, riktiga lutningar i skivor, inga trappsteg) med nock öst-väst, och mot slottsvägen en **fronton** (`bank_rake` i samma lutning) med myntet och vågen (`castle_bank_device`, förgylld brons) mitt i fältet och festonger (`castle_bank_swag`) på var sida. En glasad **lanternin** på nocken lyser hallen uppifrån. Ringrummens tak är platta blyterrasser bakom balustraden, med två skorstenar.

**Inne:**
- **Bankhallen** x −147..−131, z 56..68, öppen från golvet upp till ett kassettak (`bank_ceiling`) på +22 med lanterninens öppning i mitten. Golv i marmor, vitt och grönsvart i schack med kant. Valnötspanel längs väggarnas fot. **Disken** går nord-syd på x −143 med mässingsgaller och tre kassörsluckor (`castle_bank_counter`, `castle_bank_grille`, `castle_bank_counter_gate`); bakom den kassörernas pulpeter mot västväggen. Framför den väntbänkar, ett skrivbord för kunderna, en tavla med växelkurserna (`castle_bank_rate_board`), planteringar och lampor. Övre väggarna har inre fönster från arkivet, direktörens rum och styrelserummet, så att de ser ned i hallen.
- **Växlingen** norr om hallen (x −141..−137, z 48..54) öppnar sig mot hallen genom en stor båge: två växlarbord (`castle_bank_changer_table`) med vågar och högar av koppar-, silver- och guldmynt, växlarna bakom och kurstavlan över dem.
- **Vaktrummet** i nordost (x −135..−131): vaktens pulpet med vaktbok, hillebardställ, bänk.
- **Trapphuset upp** i nordväst bakom disken (x −147..−143): en trappa i två lopp runt en mittvägg till övervåningen.
- **Räknerummet** söder om hallen (x −147..−131, z 70..76), bara från kassörssidan: räknare vid pulpeter med myntbrickor och kulramar, ett stort räknebord, vågar och kassakistor.
- **Västra längan** (x −155..−149): vakternas rum i norr, **valvtrappan** i mitten (rak trappa i ett schakt, åtta steg ned till −6, med bronsräcke runt öppningen) och **mottagningsrummet** i söder med sidodörren mot gården, där kassakistorna kommer in.
- **Övervåningen:** **arkivet** över norra längan (liggarhyllor längs väggarna, bord med öppna liggare, liggarförvaltarens pulpet), **styrelserummet** i västra längan (långt bord, stolar), förrum med sekreterare och **direktörens rum** över södra längan, med skrivbord, högryggad stol, myntskåp och utsikt ned i hallen.
- **Valvet** under jord (golv −6): förrum med valvvaktens pulpet, en **rund valvdörr** (`castle_bank_vault_ring`, `castle_bank_vault_leaf`: ram och dörrblad som riktiga kurvor i skivor, bladet uppslaget mot väggen, bultar och ratt) och bakom den valvet med kassafack (`castle_bank_deposit_wall`), myntkistor, staplade tackor (`castle_bank_bar_stack`) av guld, silver och koppar, kassaskrin och två starka rum.

**Ute:** förgård av granithällar med ljusa band från slottsvägen till trappan, pollare (`castle_bank_bollard`) längs vägkanten, bronslyktstolpar vid trappan och i hörnen, två lindar i stenlagda gropar. En gång runt norr och väster. I söder en **gård** bakom mur med grindpelare, där en kärra med kassakistor (`castle_bank_strong_cart`) lastas av vid sidodörren.

**Egna block (`bank_*`):** `bank_rustic` och `bank_stone` (sammanhängande 8 × 8-bilder), `bank_dressed` (+ slab, stairs), `bank_cornice`, `bank_column` (fot, kannelerat skaft, kapitäl), `bank_arch` (rundbågens stenar, sexton skivor), `bank_rake` och `bank_lead_slope` (halva lutningar: kind 0 nedre, 1 övre halvan, i skivor), `bank_lead` (+ slab), `bank_marble` (vit, grönsvart, grå kant), `bank_ceiling` (parkett ovanpå, kassetter under), `bank_panel` (valnöt), `bank_grille` (bronsgaller), `bank_paving` (granithäll, mörk sättsten, ljust band).

**Möbler (`castle_bank_*`, `scripts/castle_furniture_bank.py`):** disk, galler med luckor, disklucka, växlarbord, stol, väntbänk, kurstavla, pulpet, direktörens skrivbord och stol, liggarhylla, arkivbord, myntskåp, ljuskrona, vägglampa, lyktstolpe, pollare, dörrblad, frontonens mynt och våg, festong, urna, balustrad, valvdörrens ram och blad, myntkista, tackstapel, kassaskrin, kassafack, kärra med kassakistor, hillebardställ, vaktpulpet, styrelsebord, trappräcke. Mynten är världens egna: koppar, silver och guld i myntens färger.

**Folket (bara på post).** `CapitalBank.POSTS`, sista delen "bank people" med `CapitalCastleFolk.set`: direktören (BANKER), tre kassörer vid luckorna (CLERK), två växlare och två räknare (MONEYCOUNTER), liggarförvaltaren (SCRIBE), en sekreterare (CLERK), vakter vid porten, i vaktrummet och vid valvdörren (BANKGUARD), två kunder (TRAVELLER), kuriren och en bärare vid kärran (CARTER, DOCKER). De sex gissade bankposterna i `CapitalPlacesSpawns` tas bort.

**Kod:** `CapitalBankShape` (huset, rummen, valvet och möblerna som rena tal), `CapitalBankGrounds` (förgården, gångarna, gården), `CapitalBank` (block, delar, tomt, POSTS). Kopplat i `CapitalRing.steps()`, `CapitalHouses`, `CapitalRelief`, `CapitalGround`, `CapitalGroves`, `CapitalStreetLife`, `CapitalRebuild` (`/capital rebuild bank`), `CapitalCastleFolk`, `CapitalShots` (läge `bank`) och `CapitalTest`.

### Läge (2026-12-09, runda 2 byggd, inte committat)

Banken står på tomten x −164..vägkanten (ett block in från rampen vid z 65..74), z 43..83, nivå 14. `CapitalBank.parts()` ger tretton delar: `bank paving`, `bank shell`, `bank front`, `bank roof`, `bank vault`, `bank hall`, `bank rooms`, `bank upper floor`, `bank lights`, `bank forecourt`, `bank lanes`, `bank yard`, `bank people`. 17 egna block `bank_*`, 47 möbelsorter `castle_bank_*` (1082 utsatta bitar, alla sorter används), 17 personer på post (de gissade bankposterna i `CapitalPlacesSpawns` är borttagna). Exteriören och valvet är godkända. Runda 2 (interiören): hallens och portikens golv är ett lugnt fält av ljus marmor med grå kant, mörkt band, en mörk romb mitt under lanterninen och en grå linje längs disken (`CapitalBankShape.floor`); hallens väggar över panelen har kannelerade pilastrar på konsoler under en utkragande list, blinda bågar med valnötspanel, grundarens porträtt (norr) och stadens charter (söder), vägglampor på pilastrarna och en list runt lanterninens öppning. Övervåningens rum är panelade upp till frisen på innerväggarna och har bjälkar under taken (även bottenvåningens rum, `CapitalBankShape.beam`); ljuskronor hänger från bjälken där en går över. Styrelserummet har en spis (`castle_bank_fireplace`) med chartern över, direktörens rum spis med porträttet, höga liggarhyllor, matta (`castle_bank_rug`), skåp och skrivbord. Valnötspanel (`castle_bank_wainscot`) två block hög längs ytterväggarna i alla rum där väggen är hel. Portiken har en hängande lampa och lyktor på pilastrarna, hallens östfönster har lampor emellan. Allt nås till fots och har ljus 7+ (978 golvceller, valvet med). `/capital rebuild bank`, `CapitalShots`-läget `bank` (16 vyer). Svagast nu: räknekammarens yttervägg är fortfarande rå granit ovanför panelen, fasaden är fortfarande mörk på natten (fönstren lyser knappt), bilden `bank_people_tellers` skyms av kunden, gården är smal.

## Order Hall: bygget (plan 2026-12-09)

Landmärke 9, Beställningshallen, planens (−118, 190), distrikt `common`, nivå +6, mellan Stora torgets sydvästra rundade hörn och Saluhallen. Gillenas beställningshus: här lägger borgare och äventyrare beställningar hos stadens hantverksgillen och hämtar färdigt arbete, som i en medeltida gillesbörs eller klädeshall. Det ska skilja sig från grannarna (Bank mörk granit, Market Hall rosa sandsten, Craft Streets korsvirke i färgad puts, Library honungssten och tegel): **rostbrun järnsten** i bottenvåningen med ljusa sandstensomfattningar, ett **svartvitt korsvirke** ovanpå (svarttjärade ekstockar, vit kalkputs, fyrpassfält och fiskbensstrævor), ett brant tak av **grönglaserat tegel** och förgyllda detaljer. Inget stadsblått.

**Tomten (ur `plan.png`).** Planens byggnadsyta är rektangeln x −138..−99, z 172..207 (40 × 36), allt nivå 6. Norr om den ligger sju rader husmark (z 165..171) och sedan torgets sneda sydvästkant, som når z 171 vid x −115 och z 180 vid x −98; öster om den en kil husmark fram till södra huvudgatan (x −71) och den sneda gatan mot sydväst. Hallen vänder gaveln mot torget. Tomten är x −134..−88, z 166..209 utom torgets, gatornas och huvudgatans rutor: förplatsen mot torget i norr (z 166..175), **kurirgården** i öster (x −105..−88), en gränd i väster (x −134..−129) och en i söder (z 207..209). Ungefär 850 rutor husmark tas, tre rutor runt om hålls fria från hus.

**Formen** (höjder över tomtens markblock; golv +1, gillessalens golv +7, väggband +12):
- **Huset** x −128..−106, z 176..206 (23 × 31), längdaxel nord–syd. Bottenvåning i järnsten +1..+7 på en sockel, hörnkedjor och fönsteromfattningar i sandsten, ett profilerat band +7. Pelare var fjärde ruta på långsidorna och ett rundbågigt fönster (riktiga bågstenar i skivor) i varje fack, högt över bodarna inne.
- **Övervåningen** +8..+11 i svartvitt korsvirke (`order_frame`, fack om 4 × 4: fyrpassfack, fönsterfack med blyinfattade bågar som lyser på natten, fiskbensfack), syll på bandet, hammarband (`order_beam`) +12.
- **Taket**: sadeltak 45° av grönglaserat tegel från takfoten +12 till nock +24, ett block utsprång. Gavlarna har svarta vindskivor (`order_barge`, snedskurna i skivor så takkanten blir en rak linje i stället för trappsteg) och förgyllda knoppar på spetsarna. En **klockvåning** (flèche) på nocken över norra delen: ekstolpar och jalusier runt en klocka, en spira av grönt tegel och en förgylld knopp.
- **Norra gaveln** mot torget: stora porten fem bred med rundbåge och utstående sandstensomfattning, ekdörrar uppslagna inne, **stadens beställningssigill** (`castle_order_seal`, 3 × 3, förgyllt lagerkransat medaljong med liggare, penna och vaxsigill under en krona) i korsvirket över porten, fönster på var sida, gillenas sköldar längs bottenvåningen, gillesfanor vid hörnen; gavelröstet utkragat ett block på ett profilerat bjälklag, fyllt med korsvirke, ett fönsterpar och sigillet upprepat högt upp.

**Inne** (alla möbler egna `castle_order_*` utom hantverkens varor, som är samma `castle_craft_*` som i verkstäderna):
- **Bodarnas hall** z 177..197, öppen från golvet till takstolarna: golv av ljus sandstenshäll med mörk kant, plank i bodarna. **Tio bodar**, fem längs varje långvägg mellan pelarna (tre rutor disk, en ruta stolpe och skärm): varuhylla mot väggen med gillets varor, beställningsskrivaren bakom disken, disken (`counter`) med orderbok, stämpel och lappar, en pulpettak-huv (`booth_canopy`) med krapp- och ockrafärgad kappa, skylten med hantverkets märke ovanpå (samma motiv som verkstädernas skyltar) och en hänglykta under huven. Väster: smed, tunnbindare, snickare, vävare, färgare; öster: krukmakare, ljusstöpare, glasblåsare, skomakare, låssmed.
- **Den stora beställningstavlan** mitt i hallen (fem gånger tre rutor, dubbelsidig, fastnålade lappar, ett litet spåntak), väntbänkar i rader framför och bakom den, en sigillpulpet med vaxpanna nära hämtdisken.
- **Hämtdisken** tvärs över hallens södra ände (z 198) i en skärm av ek; bakom den **förrådet** med paketlådor på hyllor och i högar.
- **Hallmästarens kontor** (sydväst): skrivbord, högryggad stol, liggarhyllor, kista.
- **Kurirrummet** (sydost): fack för brev, väskor på krokar, postsäckar, dörr ut till kurirgården, trappan upp.
- **Gillessalen** på läktaren över de södra rummen (+7), öppen mot hallen bakom en balustrad: långbord för gillesmötena, stolar, kista, fanor.
- **Takstolarna**: en stol var fjärde ruta på pelarlinjerna: bindbjälke +12, kungsstolpe, väggstolpar på konsoler och krökta knäbågar (`brace`), sneda innertaksbräder med takstolsben (`roof_boards`, riktig 45°-lutning, inga trappsteg), åsbjälke.

**Ute:** förplatsen stenlagd med ett ljust band från torget till porten med fransade kanter, anslagsstolpe med beställningslappar (`notice_post`), bänkar, lyktstolpar i linje; kurirgården i kullersten med kurirens handkärra (`courier_cart`) vid dörren, postsäckar, paketlådor, en vattenho och lyktor; grändernas kullersten.

**Folket (bara på post).** `CapitalOrders.POSTS`, sista delen "order people": en beställningsskrivare (ORDERCLERK) i varje bod, hallmästaren (BANKER, rollen med pengar och liggare) i sitt kontor, gillesfogden (CLERK) på läktaren, sigillskrivaren (SCRIBE) vid sigillbordet, förrådsförvaltaren (SELLER), två kurirer (CARTER), en i kurirrummet och en vid kärran, kunder vid bodarna och tavlan, däribland en resenär, och en vakt vid porten. De två gissade raderna för beställningshallen i `CapitalPlacesSpawns` flyttas till `POSTS`.

**Egna block (`order_*`):** `order_stone` (järnsten, sammanhängande bild), `order_dressed` (+ slab, stairs, sandsten), `order_arch` (rundbågens stenar i skivor), `order_frame` (svartvitt korsvirke, tre fackmönster), `order_beam`, `order_plaster`, `order_floor` (ljus häll, mörk kant, plank), `order_planks` (+ slab) och `order_barge` (vindskiva). Taket i stadens gröna tegel (`capital_roof_tiles_green`).

**Kod:** `CapitalOrdersShape` (huset, taket, inredningen som rena tal), `CapitalOrdersGrounds` (förplatsen, kurirgården, gränderna), `CapitalOrders` (block, delar, tomt, POSTS). Kopplat i `CapitalRing.steps()`, `CapitalHouses`, `CapitalRelief`, `CapitalGround`, `CapitalGroves`, `CapitalStreetLife`, `CapitalRebuild` (`/capital rebuild orders`), `CapitalCastleFolk`, `CapitalShots` (läge `orders`) och `CapitalTest`.


**Läge (2026-12-09):** byggt i feat/capital (v0.392.0, inte committat). 15 delar, cirka 65 000 block, 5 628 möbelbitar, 34 personer på post. Andra rundan efter granskningen: huvudporten är nu en triumfbåge (pilastrar på postament, kapitäl, arkitrav, fris och gesims i arkadernas profilerade sten, en indragen attika med inramad tavla, fanor och master, sidobågarna kvar) och portgången fortsätter under läktarna ut på sanden med en öppen port i skranket; det kungliga podiets sidomurar har travertin mellan ljusa pilastrar under en gesims, framför den en bröstning som trappar ned med raderna, och en liten attika med kungens draperier; vomitoriernas sidomurar följer raderna med en halvhög krönsten; åtta höga fyrfat på postament runt sandens kant; väntrum och rustkammare har fått vapenställ, rustningar, sköldar på väggarna, kistor, slipsten, pall och bänk. `capital*` och `heightmap*` gröna; två klientkörningar (`arena1/shots1`, `shots2`). Svagt kvar: sandens mitt är fortfarande mörk på natten (fyrfaten lyser kanten, ljuset når inte 24 block in), och frisen får små lodräta steg av kurvstenarnas snedvinkel.

## Arena: bygget (plan 2026-12-09)

Landmärke 18, Arenan, planens (−425, 245), distrikt `common`, nivå +6, i väster mellan Hantverksgatorna (−330, 269), värdshuset vid (−524, 232) och Stallen (−515, 181). Stadens arena för tornerspel och strider: en **rund amfiteater** av sten i tre våningar arkader, en sandplan med låg skrank, ett kungligt podium med baldakin, kämpaportar mot varandra, rum under läktarna, en förplats med vadhållningsbod. Den ska skilja sig från grannarna (Craft Streets korsvirke i färgad puts, Market Hall rosa sandsten, Bank mörk granit, Melee Guild grå bruksten): **väderbiten travertin** (varmt gräddgrå sten med porer) i muren, ljusare huggen kalksten i lister, bågar och skrank, gul sand, mörk ek i bänkarna. Turneringens färger på masterna är krapprött och ockra; över det kungliga podiet kungens egna färger, marinblått och guld (de kungliga vakternas och tronens färger, mörkare än stadsblått).

**Tomten (ur `plan.png`).** Planen har en oval byggnadsring x −471..−380, z 183..306 runt en ovalt torg (kind square) x −451..−400, z 207..282, allt nivå 6, utan gata intill: gatan nord–syd x ≈ −484..−478 löper väster om ringen med 7 till 9 rutor husmark emellan, och Hantverksgatornas norra tvärgata (z 233..241) slutar vid x −364, 16 rutor öster om ringen. Arenan byggs rund i stället för oval (inom ringens mark: diameter 89 mot planens 92 × 124), så att murens kurva kan göras av en enda sorts kurvstenar och fasadens bågar av en kvart som vrids runt; marken som blir över i norr och söder blir kämparnas gårdar. Tomten: cirkeln r ≤ 49 runt mitten, förplatsen i öster ut till tvärgatans mynning (x −384..−364, z 226..252), kungens gård i väster ut till gatan (z 236..254) och kämpagårdarna i norr och söder. Ungefär 2 000 rutor husmark tas utöver ringen; tre rutor runt om hålls fria från hus.

**Mått** (mitten i hörnet mellan rutorna vid (−425, 245), r till rutans mitt; höjder över tomtens markblock):
- **Sandplanen** r < 24 (48 över), golv av egen sand i tre sorter (lugn, trampad vid portarna och i mitten).
- **Skranket/podiet** r 24..26,5: mur y 1..5 mot sanden, gång för domare och vakter på toppen (ingen bröstning: sockel- och gesimsprofilen i huggen sten räcker, och sikten från första raden blir fri).
- **Läktarna**: åtta rader, var och en två djup och ett hög, r 26,5..42,5, golv y 6..13. En träbänk längs varje rads framkant.
- **Ytterväggen** r 42,5..44,5, 40 fack (9°, 7 rutor vid ytterytan). Tre våningar arkader: bottenvåningen y 1..7 (bågar fyra breda, sex höga), andra våningen y 8..13, tredje (loggian bakom översta raden) y 14..19 med bröstning i öppningarna; profilerade band y 7 och 13, sockel y 0, huvudgesims y 19, attika y 20 med fanmaster på var fjärde pir. Bågarnas stenar och slutstenar i ljus kalksten.
- **Inne i muren**: en nedre ringgång r 38,5..42,5 (y 1..6) bakom bottenvåningens bågar och en övre ringgång (y 8..11/12) under de två översta raderna bakom andra våningens bågar. Fyra raka trappor mellan dem på ringgångens insida, en på var sida om öst- och västaxeln (x −387..−386 och −465..−464), så att ringgångarna går runt obrutna. Tre vomitorier (raka gångar i y 8 från den övre ringgången in till rad 2, öppna mot himlen sista biten med låga murar och krön av huggen sten): i norr, söder och öster; i väster sitter det kungliga podiet.

**Kurvan.** Ingen trappstegsrund av hela block. Allt som är runt görs av egna **kurvstenar** (`arena_curve`, `arena_curve_dressed`, `arena_bench`): ett block skuret av ett lodrätt plan i 16 riktningar per kvarts varv (och fyra vridningar) och 15 fyllnadsgrader, ritat i sexton skivor så ytan blir en jämn kurva. Den huggna stenen finns också med profil (band, gesims, sockel), så lister och sockel följer kurvan. Läktarradernas framkanter, skranket, ringgångarnas väggar och ytterväggens ytor är sådana stenar, och samma regel ger både modellerna (`gen_capital_blocks.py`) och bygget (`CapitalArenaShape.curve`). Det som inte är ett enda plan (bågarnas huvuden och smygarnas hörn i fasaden) är egna skivade modeller per ruta (`castle_arena_facade_*`, genererade som fontänen av `scripts/castle_furniture_arena.py` för en kvart; de andra tre kvartarna är samma, vridna).

**Portar och rum:**
- **Huvudporten** i öster mot förplatsen: en triumfbåge som står ut framför fasaden på axeln, stor mittbåge och två sidobågar, attika med tavla och turneringens fanor. Den leder in i den nedre ringgången.
- **Kungens ingång** i väster från kungens gård, in i en bakre hall under eget tak och därifrån, via ringgångens västra trappor, upp till **det kungliga podiet** (ingen egen yttertrappa): en rak avsats av sten som skjuter ut över skranket på västaxeln (golv y 7), balustrad, två troner och stolar under en **baldakin** i marinblått och guld på smala förgyllda stolpar, ett kungligt draperi över skranket och kungliga vakter.
- **Kämpaportarna** i norr och söder: raka gångar från fasaden genom ringgången till sanden, med en tung port i skranket. Härolds-estraden över norra porten på skranket, resultattavlan (turneringens sköldar och streck) över södra.
- **Under läktarna** vid kämpaportarna: kämparnas väntrum (bänkar, vapenställ, rustningar), rustkammaren (ställ, slipsten, rustmästaren), läkarens rum (britsar, bord, hyllor med förband) och förrådet (sandkrattor, tunnor, reservsköldar). Ljus 7+ på varje golvruta inne.
- **Vapenställ** vid kämpaportarna på sanden, fyrfat (`castle_arena_brazier`) på skranket runt planen.

**Ute:** förplatsen stenlagd med ljusa band från tvärgatan till porten och fransade kanter, **vadhållningsboden** (disk, kurstavla, penningskrin), två matstånd, anslaget om nästa tornering, en bänk, lyktstolpar i linje, en lind.  En stenlagd gång runt hela arenan med lyktor. Kungens gård i väster med lyktor och kungliga vakter. Kämpagårdarna i norr och söder med pålar, vattentunna, vattenho, vapenställ och en kärra med sand; en lind i södra gården.

**Egna block (`arena_*`):** `arena_travertine` (mur), `arena_dressed` (+ slab, stairs, ljus kalksten), `arena_sand` (tre sorter), `arena_paving` (travertinhäll, mörk sättsten, sandfärgat band), `arena_curve` och `arena_curve_dressed` (kurvstenarna, den senare med profilerna platt, band, gesims, sockel) och `arena_bench` (träbänken längs raderna).

**Möbler (`castle_arena_*`, `scripts/castle_furniture_arena.py`):** fasadens skivade bitar, baldakin, baldakinstolpe, tron, kunglig stol, kungligt draperi, podiets balustrad, kämpaport, härolds-estrad, resultattavla, vapenställ, sköldställ, fyrfat, fanmast med vimpel, långa fanor, vadhållningsbod, kurstavla, matstånd, anslag, hänglykta, väntbänk, brits, sandkratta, sandkärra. Gatans lyktstolpar, bänk, tunnor, lådor och vattenho och Melee Guilds vapenställ, rustningar, slipsten, vapenkista, läkarbord, förbandshylla, vattentunna, pålar och pall återanvänds. Dessutom vägglykta och hänglykta i ringgångarna och rummen.

**Folket (bara på post).** `CapitalArena.POSTS`, sista delen "arena people" med `CapitalCastleFolk.set`: mästaren som övar med träsvärd på sanden (GLADIATOR), två kämpar som sparrar på sanden och två som väntar i väntrummet (`CapitalFighter`), härolden på estraden (ANNOUNCER), två vadhållare vid boden (BETTAKER), rustmästaren vid slipstenen (ARMOURER) och läkaren vid bordet (SURGEON), vakter vid huvudporten och kämpaportarna (GUARD), kungliga vakter vid podiet och kungens ingång (ROYAL_GUARD), en krattare på sanden (SWEEPER), en matförsäljare och en kock vid stånden (SELLER, COOK), en utropare vid anslaget (CRIER) och åskådare på läktarna (vanligt folk och resande). De sex gissade arenaraderna i `CapitalPlacesSpawns` flyttas till `POSTS`.

**Kod:** `CapitalArenaShape` (sanden, skranket, läktarna, muren inne, portarna, rummen, inredningen som rena tal), `CapitalArenaFacade` (fasadens kvart, genererad), `CapitalArenaGrounds` (förplatsen, gången runt, kungens gård, kämpagårdarna), `CapitalArena` (block, delar, tomt, POSTS). Kopplat i `CapitalRing.steps()`, `CapitalHouses`, `CapitalRelief`, `CapitalGround`, `CapitalGroves`, `CapitalStreetLife`, `CapitalRebuild` (`/capital rebuild arena`), `CapitalCastleFolk`, `CapitalShots` (läge `arena`) och `CapitalTest`.

**Läge (2026-12-09):** byggt i feat/capital (v0.392.0, inte committat). 15 delar, 64 445 block, 5 565 möbelbitar, 34 personer på post. `capital*` (11) och `heightmap*` (2) gröna; arenadelen av `CapitalTest` prövar delar och lådor, bara egen tomt, gång från förplatsen till sanden, alla åtta rader, podiet, rummen och den övre ringgången, möbler hållna och alla `castle_arena_*` använda, ljus 7+ på varje golv under tak, posterna. En klientkörning (`arena`, 16 bilder). Svagt kvar: huvudporten är en slät låda med valv (ingen riktig triumfbåge med pilastrar och attikatavla), vomitoriernas sidomurar sticker upp som vita block över läktarna, väntrum och rustkammare är glest möblerade, sanden ligger mörk på natten (fyrfaten lyser bara skranket).

## East Craft Market: bygget (plan 2026-12-09)

Landmärke 19, Östra hantverkarmarknaden, planens (338, −52), distrikt `craft`, nivå +6, mellan Templets park i norr och hamnen i sydväst. Stadens andra och råare marknad: här säljer hantverkare och handlare från hamnen och de östra vägarna sina egna varor direkt, under ett stort öppet marknadstak och runt det. Mer arbetsvardag än Stora torget: rep, nät, korgar, träkärl, läder, pälsar, metallvaror, tyg och krukor, och lådor, balar och tunnor från skeppen. Färger: mörkt timmer, ett tak av **rödbruna ekspån** (eget, varken stadsblått, skiffer, saluhallens grå spån eller tegel), kalkputs i ockra i gavlarna, krapp, ockra och mossgrönt i markiserna.

**Tomten (ur `plan.png`).** Planens torgyta är en oval på 7 912 rutor (x 280..391, z −96..−8), allt nivå 6, utan gata intill: kvarteren ligger runt om och generatorns gränder (tre breda, var 42:a ruta) mynnar på torget på åtta ställen: väster (281, −42), nordväst (294, −85), norr (336, −97), nordost (371, −84) och (378, −78), öster (391, −42), sydost (377, −21), söder (336, −7) och sydväst (295, −18). Gatan nord–syd vid x 427..432 (mot de östra vägarna) når torget genom östra gränden på z −42, hamnen genom de södra. Marknaden bygger på hela ovalen och tar husmark i två rektanglar vid södra kanten för verkstäderna (x 318..326 och 344..352, z −15..−4, ungefär 120 rutor), utanför gränderna; tre rutor runt dem hålls fria från hus.

**Marknadstaket (halle)** mitt på torget, längs ovalens långa axel:
- Nio fack om sex: stolpar på x 312, 318 .. 360 i två rader på z −60 och −46 (15 brett), egna modeller (`castle_eastmarket_post`, fem rutor höga): sockel av huggen sten, en kraftig fasad ekstolpe och huvud med krökta knän ut till syllarna åt båda håll längs taket och in mot bindbjälken. Syllar längs raderna och bindbjälkar tvärs över på y 6 (stadens mörka timmer), kungsstolpe i varje takstol upp till nockåsen på y 13.
- Taket: sadeltak 45° av egna rödbruna spån (`eastmarket_shingle`, + slab, stairs, tre slumpade bilder) från takfoten y 5 två rutor utanför stolparna (z −62 och −44) till nock y 14, två rutor utsprång över gavlarna (x 310..362). Under taket sneda innertaksbräder (`castle_order_roof_boards`) ända ut över takfoten, så att undersidan är en rak lutning utan trappsteg. En liten **lanternin** av jalusier med eget spåntak sitter på nocken mitt på.
- Gavlarna (x 312 och 360) är öppna under bindbjälken; över den är gavelröstet fyllt med korsvirke i ockra kalkputs med en jalusi i mitten, vindskivor (`order_barge`) längs takfallen och en knopp i toppen.
- Under taket: golv av slitna stenhällar. I varje fack ett stånd på var sida med disk mot mittgången, säljaren bakom och varor bakom honom (`castle_eastmarket_stall_*`, `castle_eastmarket_goods`, balar), och i mitten en rad låga varubord; gångar på var sida, tvärgångar vid varje stolpe. Lyktor på stolparnas insidor och hängande lyktor från bindbjälkarna (ljus 7+ överallt under taket). Under takfoten utanför stolparna säckar, balar, korgar och bänkar.

**Runt om:**
- **Ståndsraderna** norr och söder om taket: par av stånd rygg mot rygg med säljarna emellan, som på Stora torget (torgets markiser i krapp, ockra och mossgrönt, var tredje med lykta), varje stånd ett hantverk: läder, rep och nät, träkärl, korgar, metallvaror, pälsar, tyg och krukor. Två par norr om taket, ett söder om det, och en rad enkla stånd söder om repbanan med ryggen mot den. Gränderna fortsätter som stigar av trampad jord genom raderna fram till taket.
- **Repslagarbanan** längs z −28 från x 300 till 372: repslagarens verkstad i väster (fasad mot banan), snurrhjulet framför den, låga bockar med pinnar var sjätte ruta som bär sträckta kardeler (`castle_eastmarket_rope_*`), löparsläden med tyngder i östra änden, trampad jord längs banan.
- **Verkstäderna** vid södra kanten, i stadens korsvirke (samma byggsats och hus som Hantverksgatorna: öppen bottenvåning med luckor som diskar och huvar, utkragad våning, brant tak, skorsten, hängskylt): **svarvaren och tunnbindaren** (x 318..326) och **körsnären** (x 344..352), fasaderna mot marknaden. Varor ute vid dörrarna: tunnor och träkärl, hudar i ramar.
- **Vågbodan** (`weighhouse`) öster om taket på takets axel, fasaden mot östra gaveln: ett litet stenhus med gavel och tegeltak, öppen disk med vågmästarens bord, den stora vågen inne, tullskrivarens pulpet, kassakista och hylla; den offentliga vågen och anslagstavlan ute på den lilla vågplatsen mellan gaveln och bodan.
- **Vagnhörnet** i nordost vid gränderna från de östra vägarna: vagnar med kapell och kärror parkerade i rad, höhäckar, vattenho, hitching posts, säckkärror och varor som lastas av.
- **Hamnhörnet** i sydost: travar av lådor, balar och tunnor från skeppen, en vagn som lastas ur, bärare.
- **Västra platsen** vid västra gaveln: brunnen med en ring av hällar, bänkar, två träd i stenlagda gropar, en pump med tråg; träd i gropar också vid gränderna i söder och norr.
- **Marken:** kullersten över hela torget, slitna hällar under taket, stigar av trampad jord från varje gränd in till taket med fransade kanter, hällring runt brunnen, kantsten av mörka sättstenar vid trädgroparna. Inga schackmönster.
- **Ljus:** lyktstolpar längs gångarna och vid gränderna, lyktor i markiserna, i verkstäderna och vågbodan hängande lyktor.

**Egna block:** `eastmarket_shingle` (+ slab, stairs). **Möbler (`castle_eastmarket_*`, `scripts/castle_furniture_eastmarket.py`):** takets stolpe, sex ståndsdiskar (läder, rep och nät, träkärl, korgar, metallvaror, pälsar), varor bakom säljaren (korgar, rep och nät, pälsar, träkärl), balar och lådor från skeppen, nätställning, pälsställning, hylla med träkärl, repslagarens snurrhjul, repbanans bock, kardeler, löparsläde och hängskyltar (rep, päls, våg, skål). Gatans, torgets, saluhallens och hantverksgatornas möbler återanvänds där de passar.

**Folket (bara på post).** `CapitalEastMarket.POSTS`, sista delen "eastmarket people" med `CapitalCastleFolk.set`: en säljare bakom vartannat stånd under taket och i raderna (SELLER), repslagaren och hans dräng (WOODCUTTER), svarvaren och tunnbindaren (WOODCUTTER), körsnären (TAILOR), vågmästaren (MONEYCOUNTER) och tullskrivaren (CLERK), kärrkarlar vid vagnarna (CARTER), bärare och hamnarbetare (DOCKER), köpare (TRAVELLER), vattenbärare vid brunnen (WATERCARRIER), en sopare (SWEEPER), en vakt och en sergeant (GUARD, SERGEANT) och ett barn (URCHIN). Inga gamla gissade poster för marknaden fanns i spawntabellerna.

**Kod:** `CapitalEastMarketShape` (taket, repbanan, vågbodans och verkstädernas inredning som rena tal; husen byggs med `CapitalCraftsShape`s byggsats), `CapitalEastMarketGrounds` (marken, stånden, vagnhörnet, hamnhörnet, västra platsen, träd och lyktor), `CapitalEastMarket` (block, delar, tomt, POSTS). Kopplat i `CapitalRing.steps()`, `CapitalHouses`, `CapitalRelief`, `CapitalGround`, `CapitalGroves`, `CapitalStreetLife`, `CapitalRebuild` (`/capital rebuild eastmarket`), `CapitalCastleFolk`, `CapitalShots` (läge `eastmarket`) och `CapitalTest`.

**Läge (2026-12-09, feat/capital, ej committat):** byggt enligt ovan. Taket: nio fack med 18 stolpar, 16 stånd under taket och låga bord i mitten, 46 stånd med markiser i raderna norr och söder om taket, repbanan (x 303–370) med snurrhjul, tio bockar, kardeler och släde, repslagarens, svarvarens och körsnärens verkstäder och vågbodan som byggsatsens hus med egna inredningar (`CapitalCraftsShape.workshop` med en callback; byggsatsen kan nu också vända ett hus mot väster). Verkstädernas mark tas från husen söder om torget: x 316–328 och 342–354, z −16..−3 (utanför grändernas band). 63 poster. Möblerna räknas efter hantverksgatornas i `F_SET` (`CapitalCraftsShape.MORE`). Testerna `capital*` (11) och `heightmap*` (2) går igenom. Bilderna finns i scratchpad `eastmarket1/shots1` och `shots2`. Kvar: inga egna möbler till ståndens utsida (rader med torgets markisstånd, en del med grönsaker), trampade stigar ser rutiga ut på nära håll, vagnhörnet är glest, ingen rörelse eller prat hos folket.

## Inns: bygget (plan 2026-12-09)

Landmärke 20, Värdshusen: fyra värdshus på planens (52, 245), (−70, 415), (−524, 232) och (452, −105). Alla fyra byggs av **en byggsats** (`CapitalInnShape`, ovanpå Craft Streets husbyggsats i `CapitalCraftsShape`: korsvirke med utkragning, branta tak i lager, fönsterluckor, takkupor) med egna mått, färger och inredning, så att de skiljer sig men hör till samma stad. Varje hus har en skänkstuga med bardisk, fat och flaskhylla, en eldstad med eld, bord och bänkar, kök (bakugn, spett, gryta, skafferi, hängande mat), förråd eller källare, gästrum på övervåningarna (sängar, kistor, tvättställ, i de finare garderob, matta, spegel) och värdens eget rum. Varje värdshus har en **hängande skylt** med eget motiv.

**De fyra:**
- **The Salt Anchor** (52, 245), vid hamnen, nivå 0: ett lågt sjömanskrog, 18 brett, en våning och takkupor, nedre våningen i sten, mörkbrunt timmer. Ankare och skeppsratt på väggarna, kortbord, spelmansvrå vid elden, källare med tunnor. Gården: bord på bockar och tunnor framför, nät på torkställningar, staplade tunnor och lådor, kärra, tvätt på lina, vedtrave, pump och ho, dass, källarlucka och fat som rullas in från hamnen. Skylt: guldankare på hamnblått.
- **The Coach and Horses** (−70, 415), skjutsstationen mot södra porten, nivå 0: störst, 27 brett, två våningar, rött timmer i ockra puts, **valvport för vagnar** genom mitten (kullersten, bressummer och knutbanden) in till en muromgärdad stallgård. Kaffestuga med bokningskontor (anslagstavla med skjutstider) i öster, skänkstuga i väster. Gården: stall med spiltor, selkammare och höhäckar, pump och ho, uppsittningssten, kusk vid vagnen, en vagn till och kärror, hö, vedtrave. Skylt: vagnshjul och posthorn på rött. Husmarken z 428..442 mellan gården och gatan tas från kvarteret.
- **The Crossed Swords** (−524, 232), vid Arenan, nivå 6: kämparnas krog, 16 brett, gavel mot gatan, nedre våningen i sten. Långbord med Melee Guilds bänkar, troféer, sköldvägg, vapenställ och streckbräda, tärningsbord. Bakom en hästgård med **övningsring** (rep och stolpar), pålar, vattentunna, ho, hö och ett stallskjul. Skylt: korsade svärd över en hästsko på svart.
- **The Golden Pear** (452, −105), vid Östra hantverkarmarknaden, nivå 6: köpmännens fina värdshus, 20 brett, två våningar, takkupor, nedre våningen i sten. Harpa och notställ, schackbord, vinställ i källaren, badkar i det finaste rummet. Bakom en muromgärdad **trädgård**: gångar till en rund plats med brunn, fyra päronträd, rabatter, spaljé, bänkar, bord med stolar, bikupor, fågelbad, solur och urna. Skylt: gyllene päron på grönt.

**Egna möbler (`castle_inn_*`, `scripts/castle_furniture_inn.py`):** skylten (fyra motiv), flaskhyllan (två höga), högryggad bänk vid elden (fyra delar), kortbordet, spiltväggen i stallet, Salt Anchors skeppssaker (ankare, skeppsratt) och griffeltavlan med dagens mat. Inga nya byggblock: husen använder Craft Streets block. Allt annat återanvänds (stadens lyktor och gatumöbler, slottets sängar och kök, Melee Guilds väggsaker och ring, Market Halls bardisk och fat, Mage Guilds trädgårdssaker).

**Folket (bara på post).** `CapitalInns.POSTS`, sista delen "inns people" med `CapitalCastleFolk.set`: i varje värdshus värden bakom disken (INNKEEPER), en uppassare (SERVER) och kocken (COOK); gästerna efter husets sort: sjömän, hamnarbetare, fiskare, fyllo, kortspelare och spelman i Salt Anchor; resande, bokningsskrivaren, spelman, kortspelare, stalldrängar och kusken vid Coach and Horses; kämpar (`CapitalFighter`, två som sparrar i ringen), tärningsspelare, fyllo och stalldräng i Crossed Swords; köpmän vid schack och bord, spelman vid harpan, trädgårdsmästaren och en gäst i trädgården i Golden Pear. De fyra gissade värdshusraderna i `CapitalPlacesSpawns` flyttas hit.

**Kod:** `CapitalInnShape` (byggsatsen och de fyra husens inredning som rena tal, rummen för testet), `CapitalInnGrounds` (tomterna, marken, gårdarna och trädgården), `CapitalInns` (block, delar, tomt, POSTS). Kopplat i `CapitalRing.steps()`, `CapitalHouses`, `CapitalRelief`, `CapitalGround`, `CapitalGroves`, `CapitalStreetLife`, `CapitalRebuild` (`/capital rebuild inns`), `CapitalCastleFolk`, `CapitalShots` (läge `inns`) och `CapitalTest`.

**Läge (2026-12-09, feat/capital, ej committat):** byggt enligt ovan. 15 delar, 32 962 block, 1 221 möbelbitar, 46 personer på post, 70 rum; tomterna tar 4 020 rutor husmark (Salt Anchor 654, Coach and Horses 1 416 varav remsan mot gatan 480, Crossed Swords 988, Golden Pear 962). `capital*` (11) och `heightmap*` (2) gröna; värdshusdelen av `CapitalTest` prövar delar och lådor, bara egen tomt, att alla 70 rum har golv och nås från gatan (källare och båda övervåningar), möbler hållna och alla `castle_inn_*` använda, ljus 7+ på varje rumsgolv, posterna, plan mark utan ramp och inga hus på tomterna. Två klientkörningar (`inns`). Svagt kvar: husen är byggsatsens lådform med utkragning, utan egna takkupor eller burspråk på Crossed Swords; skylten sitter lågt under utkragningen; gästrummen är lika varandra; kortspelarnas och uppassarnas poser är modellernas egna. Rättelserunda samma dag: varje front fick sitt eget drag (Salt Anchor ett skärmtak av timmer på stolpar med bänk, Coach and Horses ett utkragat burspråk över valvporten och ett galleri med räcke mot gården, Crossed Swords ett gavelförtak med tre sköldar på gaveln, Golden Pear ett burspråk i två våningar över dörren med blomlådor, egen möbel `castle_inn_window_box`); skylten är större och hänger på en smidesarm ut från övervåningens vägg; alla skänkstugans fönster lyser, lyktor hänger längs framfönstren och en lykta sitter över varje dörr. 33 180 block, 1 275 möbelbitar.

## Barracks: bygget (plan 2026-12-09)

Landmärke 21, Kasernen, på planens (88, 492) i slumdistriktet, nivå 0: en muromgärdad gård 94 × 52 (x 42..135, z 456..507) med en gränd på 7 i bredd västerut från huvudgatan (x 14..41) fram till porten. Byggd av Craft Streets husbyggsats (`CapitalCraftsShape.house`) och värdshusens rumsverktyg (`CapitalInnShape.Build`), med egen mur, egna torn och eget porthus (`CapitalBarracksShape`, `CapitalBarracksGrounds`, `CapitalBarracks`).

- **Muren:** kvadersten på mossig sockel, täckplattor och merloner, strävpelare och skottgluggar var åttonde ruta, fyra hörntorn 5 × 5 med hörnsträvor, konsoler, krenelerad plattform och skottgluggar i tre höjder.
- **Porthuset** i väster: valvad portgång med fällgaller (`castle_barracks_portcullis`) och vindspel, portvaktens rum med nyckeltavla, vaktrum med bord, pallar, rulla, horn och kolpanna, trappa upp till portrummet med pilfat, brits och skottgluggar mot gatan; valmade tegeltak över båda tornen.
- **Kasernlängan** (40 lång, sten nere, korsvirke uppe, umbrabrunt tak): sergeantens kammare, trapphall och två långa sovsalar med våningssängar, kistor (`castle_barracks_footlocker`), klädkrokar (`castle_barracks_kit_pegs`), vapenställ, bord och eldstad.
- **Mässen** (30 lång, ockra puts, rött tak): kök med ugn, spett, gryta, skafferi och utlämningslucka; matsal öppen upp till takstolarna med långbord, bänkar, ljuskronor och eldstad.
- **Rustkammaren** (20 lång, salviagrön puts): vapen- och spjutställ, rustningsställ, sköldvägg, slipsten; smedjehörna med ässja, städ, släcktunna och verktygsställ; förråd uppe med kvartermästarens pulpet, lådor, säckar och kaggar.
- **Högkvarteret** (16 långt, gavel mot gården): hall med skrivare, kaptenens kontor med kartbord, väggkarta, skrivbord, eldstad och rustning; kaptenens kammare uppe.
- **Stallet** mot södra muren: fem spiltor och selkammare.
- **Gården:** trampad jord med flaggstensträskel innanför porten, flaggstång (`castle_barracks_mast`, svart flagga med oxblodsröd kant och benvitt torn) på stensockel, träningspålar, dockor, quintain, bågskyttebana med skjutlinje, skottavlor och halmbalar, ho och pump, vedtrave, kärra, lyktstolpar.
- **Folket** (46 på post, inga repliker, ingen AI): hillebardiärer och armborstskytt vid porten, vakter i vaktrummet, sergeanten framför en trupp på nio, drillsergeant vid pålarna, två som fäktas, armborstskyttar vid skjutlinjen, kock, ätande soldater, tärningsspelare, smed, rustmästare, kvartermästare, kaptenen vid kartbordet, skrivare, stalldrängar.

Inga nya byggblock; fem nya möbler (`scripts/castle_furniture_barracks.py`). Taken i tegel och umbra, inget skiffer (räknas som stadsblått). De gissade kasernraderna i `CapitalPlacesSpawns` är borttagna. `/capital rebuild barracks` bygger om kasernen i befintliga världar.

**Läge (2026-12-09, feat/capital, ej committat):** byggt enligt ovan. 11 delar, 32 184 block, 749 möbelbitar, 46 personer på post, 22 rum. `capital*` (11) och `heightmap*` (2) gröna; kaserndelen av `CapitalTest` prövar delar och lådor, bara egen tomt, att alla 22 rum har golv och nås från huvudgatan (portrummet och båda övervåningarna med), möbler hållna och alla `castle_barracks_*` använda, ljus 7+ på varje rumsgolv, posterna, plan mark utan ramp och inga hus på tomten. Två klientkörningar (`barracks`). Svagt kvar: husen läser som stadens borgarhus (korsvirke, puts) mer än som militärbyggnader; gården är stor och kal mellan pålarna och truppen; tärningsspelarnas sittpose ser hopsjunken ut; uppifrån skyms gården av grannhusens tak. Rättelserunda samma dag: gården fick struktur, med en exercisplats av flaggsten runt flaggstången (slitna kanter som fransar ut i jorden), grusgångar från porten till varje dörr, gräs och grovjord längs murarna och slitna tuvor där få går. Längs västra muren står ett övningsskjul med pulpettak av rött tegel på ekstolpar (vapenställ, kistor med sköldar, spjut, rustningsställ, slipsten, bänk och lyktor). Runt gården står vapenställ, tunnor och lådor, övningsdockor, en kolpanna, en bänk och en kärra som lastas. Husen fick gardets färger: hängande baner (`castle_barracks_banner`, svart med oxblodsröd kant och benvitt torn) på fronterna och porthuset, sköldar över dörrarna (`castle_barracks_door_shield`) och skottgluggar i stället för fönster i rustkammarens bottenvåning. Stallet flyttades två steg norrut så att takfoten inte längre tar merlonerna på södra muren. 32 397 block, 822 möbelbitar.

## Prison: bygget (plan 2026-12-09)

Landmärke 22, Fängelset, på planens (-125, 484) i det vanliga distriktet, nivå 0: en muromgärdad tomt 82 × 52 (x -166..-85, z 458..509) med porthuset mot gatan i nordväst. Egen form, mark och huvudklass (`CapitalPrisonShape`, `CapitalPrisonGrounds`, `CapitalPrison`) efter kasernens mönster, med Craft Streets geometrisats.

- **Muren:** kvadersten 7 hög med täckplattor och merloner, fyra hörntorn 4 × 4. En inre mur med två grindar skiljer de yttre gårdarna från rastgården i söder.
- **Porthuset:** valvad portgång med tunga, nitade portflyglar (`castle_prison_gate_leaf`) och fällgaller innanför, maskikuli på konsoler över porten, stadens vapensköld över valvet, klocka i klockstol på taket, lyktor och anslagstavla. Inne: fångvaktarens loge (liggare, `castle_prison_ledger`, två nyckeltavlor, brits, kista, kolpanna, bojor), vaktrum (bord, pallar, vapenställ, rulla, horn), och en trappa upp till skrivarens rum (pulpet, rullhyllor, kista) och direktörens kontor (skrivbord, eldstad med skorsten, bokhyllor, kassakista, nyckeltavla, matta, besöksstol).
- **Fångtornet** (47 × 17, högt och slätt, få små gallerfönster, konsolkrans, krenelering och valmat umbrabrunt tak, strävpelare): nyckelknektarnas hall med trappor upp och ned, en korridor med ränndal och arton gallerceller (17 celler och passagen till gården), var och en med halmbrits, slaskhink, bojor, kedjor, halm, talgljus (`castle_prison_rushlight`) och streck på väggen (`castle_prison_tally`). Uppe: nyckelknektarnas rum och åtta bättre rum för gäldenärer (säng, kista, tvättställ, bord och stolar, olika för lärd, familj och köpman) bakom vanliga dörrar med titthål.
- **Fängelsehålan** (y -5, ned en trappa): valvad korridor, fem celler med galler, vaktarens nisch, och en oubliette (en grop 5 djup) under ett galler (`castle_prison_grate`).
- **Rastgården:** trampad jord med en sliten ring runt brunnen, flaggsten vid dörrar och grindar, gräs längs murarna, pump och ho, stocken och skampålen på en stendais, en återhållsam galge (plattform, stolpar och bjälke, ingen snara) på grus i hörnet, vaktskjul med bänkar och kolpanna, lyktstolpar.
- **De yttre gårdarna:** vagnskjul med fängelsets kärra, hö och ved, förråd, pump och ho, tvättlinor, planteringar och bänkar.
- **Folket** (43 på post, inga repliker, ingen AI): hillebardiärer vid porten och tornets dörr, fångvaktare, vakter, spjutman, skrivare, direktören, nyckelknektar, fångar i cellerna och hålan, gäldenärer, fångar som går i ringen, en sergeant och en armborstskytt i rastgården.

Inga nya byggblock (galler är vanilla `iron_bars`); åtta nya möbler (`scripts/castle_furniture_prison.py`). De gissade fängelseraderna i `CapitalPlacesSpawns` är borttagna. `/capital rebuild prison` bygger om fängelset i befintliga världar.

**Läge (2026-12-09, feat/capital, ej committat):** byggt enligt ovan. 12 delar, 21 689 block, 849 möbelbitar, 43 personer på post, 44 rum. `capital*` och `heightmap*` (2) gröna (`capital_mage_kinds` föll en gång men gick igenom ensam, alltså fladdrigt och utan koppling hit). Fängelsedelen av `CapitalTest` prövar delar, bara egen tomt, att alla 44 rum har golv och nås till fots från gatan (låsta celler räknas nåbara genom celldörren), möbler hållna och alla prison-möbler använda, ljus 7+ på varje rumsgolv, posterna och att inga hus står på tomten. Två klientkörningar (`prison`). Svagt kvar: gatan framför är smal och kantad av hus, så fronten syns bara snett; tornet är en lång kloss uppifrån; galgen ser ut som en enkel träram; vaktskjulets tak ser klumpigt ut från gaveln; natten är mörk i rastgården trots lyktorna.

**Rättelserunda (2026-12-09):** galgen är byggd om som egna smala möbler (`castle_prison_gallows`: stolpar i järnsko, bjälke med snedsträva och järnring utan rep, `castle_prison_gallows_trap`: fallucka i två flyglar). Den står på en upphöjd plattform av mörka bräder med kjol och hörnstolpar, räcke runt däcket och ett trappsteg med räcken. Gruset under är utbytt mot slitna flaggstenar och packad jord. Skampålen (`castle_prison_pillory`) är en stolpe på korsade fötter med en gångjärnsbräda med tre hål, hasp och hänglås. Vaktskjulet fick ett rent pulpettak av tegeltrappor på stolpar med en fasbjälke. Tornet fick ett vakttorn i nordvästra hörnet (sju i fyrkant, upp till 21, med band, skottgluggar, merloner och valmad huv), tre skorstenar på nocken, sex små takkupor med gallerljus och trappstegade strävpelare längs långsidorna. Mitt emot porten, på andra sidan gatan, ligger nu ett litet stenlagt förgårdstorg (x -157..-139, z 444..451) som hör till tomten och hålls fritt från hus, med en uppsittningssten, två lyktstolpar, en bänk och tunnor. Därifrån syns porten rakt framifrån. Väggarna runt rastgården fick lyktor och porten två hängande lyktor under maskikulerna. 13 delar, 22 288 block, 896 möbelbitar. `capital*` (11) och `heightmap*` (2) gröna.

## Stables: bygget (plan 2026-12-09)

Landmärke 23, Stallet, på planens (-515, 181) i det vanliga distriktet, nivå 6: en tomt 57 × 44 (x -542..-486, z 150..193) med porttornet mot gatan i öster. Egen form, mark och huvudklass (`CapitalStablesShape`, `CapitalStablesGrounds`, `CapitalStables`) efter fängelsets mönster. Krockar inte med Crossed Swords eller Arenan.

- **Porttornet** (12 × 12, kvadersten, x -498..-487): valvad vagnsport 4 bred rakt igenom med pelare, sköldar och lyktor, konsolkrans och valmat umbrabrunt tak, och en lanternin med urtavlor på fyra sidor (`castle_stables_clock`, 2 × 2) och en klocka. Inne: stallmästarens kontor, sadelmakarens rum, trappa upp till stallmästarens bostad (säng, eldstad med skorsten, bord, garderob, bokhylla).
- **Stallängan** i norr (37 lång, sten nere, korsvirke uppe, rött tegeltak med tre takkupor och två takryttare): stenlagd gång med ränndal, sju spiltor och två boxar med halvdörr (`castle_stables_box_door`), krubba (`castle_stables_manger`) och höhäck i varje, halm, lyktor, sadelbockar längs gången, foderkammare med trappa. Uppe: stalldrängarnas kammare (britsar, eldstad, bord, tvättställ) och höloftet med hölucka och vinsch under mittkupan.
- **Vagnslängan** i söder: vagnshus bakom tre segmentvalv med två vagnar (`castle_stables_carriage`) och en kärra; sadelkammare (sadelbockar, `castle_stables_saddle_horse`, seltyg på pinnar `castle_stables_harness_pegs`, täckesstänger `castle_stables_rug_rail`, kista, kolpanna, ryktdon `castle_stables_grooming`); hovslagarsmedja med ässja och skorsten, städ, släcktunna, hästskotavla (`castle_stables_horseshoe_board`), bälg och slipsten.
- **Gården:** kullersten med sliten vagnsväg, flaggsten vid dörrar, pump och hoar, uppsittningssten, hölass, duvslag, hästkrubbor; gödselstaden (`castle_stables_manure`) bakom en låg mur i västra gården. Skodskjul med ett rent pulpettak och skobock (`castle_stables_shoeing_stocks`) mot tornets södra vägg. Ståndare och hoar vid gatan, en lind, lyktstolpar.
- **Hästmarknaden och hagen** (z 182..193): staket med grindar, longeringsring med sliten jord, två fållor med hoar och hö, handlarens stånd med tak och disk, bänkar, ståndare, gräskanter, halm.
- **Folket** (29 på post, inga repliker, ingen AI): hillebardiärer vid porten, stallmästaren, stalldrängar, hovslagare, sadelmakaren, kuskar, hästhandlaren och köpare.

Inga levande hästar: staden har ingen hjälp för att placera hästar och `/capital rebuild` rensar dem inte, så hästarna lämnades bort. Inga nya byggblock; elva nya möbler (`scripts/castle_furniture_stables.py`). Den gissade stallmästarraden i `CapitalPlacesSpawns` är borttagen. `/capital rebuild stables` bygger om stallet i befintliga världar.

**Läge (2026-12-10, feat/capital, ej committat):** byggt enligt ovan. 8 delar, 13 343 block, 548 möbelbitar, 29 personer på post. `capital_blocks` (med stalldelen) och `heightmap*` (2) gröna; i olika körningar föll `capital_mage_kinds` och `capital_clerics` en gång var, fladdrigt och utan koppling hit. Stalldelen av `CapitalTest` prövar delar, bara egen tomt, att rummen nås till fots från gatan, möbler hållna och alla stables-möbler använda, ljus 7+ på rumsgolven, posterna och att inga hus står på tomten. Två klientkörningar (`stables`; den första hängde efter första bilden när skärmen var låst, den andra gick med vsync av). Svagt kvar: gatan framför är smal, så tornet syns bara underifrån och lanterninen inte alls framifrån; bilden från nordost, sadelkammaren, smedjan och vagnshuset är dåligt inramade (ansikten eller en vagn rakt framför kameran); höloftet är ett långt tomt golv med några balar.

## Noble quarter: bygget (plan 2026-12-10)

Landmärke 24, Adelskvarteret, kring planens (-505, -250) i adelsdistriktet, nivå 24: en tomt x -533..-478, z -296..-204 öster om stadsmuren (14 block från muren) och väster om gatan. Egen form, mark och huvudklass (`CapitalNoblesShape`, `CapitalNoblesGrounds`, `CapitalNobles`) efter stallets mönster.

- **Torget** (z -259..-241, följer gatans lutning i öster): ljus stenläggning med sättstensband längs kanterna och genom mitten, röd ring kring fontänen i sin bassäng med kantsten, grundarens staty på trappad sockel med urnor i väster, en lindallé i två rader med gräsgropar, bänkar under lindarna, lyktstolpar, blomsterrabatter, en bärstol som väntar vid Sorels port och en hyrvagn med uppsittningssten vid gatan. Stenläggningen fransar ut i trampad jord mot gatan.
- **Fyra palats**, två på var sida av torget, varje ätt med egen färg och sköld (`castle_nobles_arms`, `castle_nobles_banner`):
  - **Varne** (karmosin och guld, hjorten): vit kvadersten, grönt skiffer, coped gavlar, hörntorn med skifferkon, orangeri.
  - **Ashcombe** (grönt och silver, eken): tegel och sten, umbrabrunt tegel, trappgavlar, burspråk, paviljong.
  - **Morlaix** (svart och guld, tornet): vit kvadersten, svart skiffer, svängda gavlar, burspråk, trapptorn i trädgården, orangeri.
  - **Sorel** (violett och silver, rosen): vit kvadersten, rött tegel, trappgavlar, hörntorn med kopparkon, paviljong.
- **Varje palats** från torget och inåt: skärmmur av pelare och järnstaket med finialer, porthus med vagnsport under ättens sköld och baner, lyktor och uppslagna grindflyglar (`castle_nobles_gate`); stenlagd cour d'honneur med körväg, lyktstolpar och urnor vid trappan, spaljéer, bänkar, formklippta träd (`castle_nobles_topiary`) och grundarens staty med rabatter (hos Varne en vagn och uppsittningssten); köksflygeln med valmat tak och skorsten. Huset på sockel, två våningar och vind under sadeltak med takfotslist och konsoler, mittrisalit med gavel och fönster, takkupor, gavelskorstenar, balkong över porten, höga blyinfattade fönster med överstycken.
- **Rummen:** trapphall med trappa upp till avsatsen, porträtt, baner och två ljuskronor; salong med snidad eldstad och skölden ovanför, gobelänger, porträtt, matta, fåtöljer, schackbord och skärm; matsal med långt dukat bord för tolv (`castle_nobles_chair` i ättens färg), vinställ, skåp; uppe bibliotek med bokhyllor, stege, glob och skrivbord, herrens och damens sängkammare med himmelssäng (`castle_nobles_canopy_bed`, `_b`), eldstad, garderob, tvättställ, spegel (damens med badkar och skärm), musikrum eller damens solar med cembalo (`castle_nobles_harpsichord`), harpa, notställ och spinnrock. Köket med spett, gryta, bakugn, arbetsbord och skafferi; tjänstefolkets kamrar ovanpå med britsar och kista. Lampetter på alla rumsväggar.
- **Trädgården** bakom muren: terrass med urnor och lyktstolpar, två knotplanteringar av klippt buxbom (`castle_nobles_hedge`) med ättens blommor och formklippta träd, fontän med kant och bänkar, solur eller fågelbad, pergola (`castle_nobles_pergola`) längs ena muren, orangeri med apelsinträd i baljor (`castle_nobles_orange_tub`) och balustrad eller paviljong med kon (`castle_nobles_cone`, `_cone_b`), skottkärra, bikupa.
- **Folket** (65 på post, inga repliker, ingen AI): en husvakt vid varje port, lakejer vid dörren, förvaltaren i trapphallen, herren i salongen, damen uppe, pigor i sängkamrarna, en musikant i musikrummen, kock och köksjungfru, en lakej som är ledig, trädgårdsmästare, unga herrar eller barn med guvernant och pager; på torget ett adligt par, bärstolsbärare och en kusk.

Inga nya byggblock (Noble-, Library-, Cathedral- och Bank-blocken räckte); femton nya möbler (`scripts/castle_furniture_nobles.py`). Möbelindexet i `CapitalCraftsShape` gick över 8 bitar och fick två höga bitar (bit 22–23). `/capital rebuild nobles` bygger om kvarteret i befintliga världar.

**Läge (2026-12-10, feat/capital, ej committat):** byggt enligt ovan, med en putsrunda efter granskning:
- **Porten:** porthusen är borta. Varje hus har nu en låg skärm: sockel med järnstaket, smala pelare (`castle_nobles_gate_pier`), vagnsport mellan två höga pelare och ett smidesöverstycke med ättens sköld (`castle_nobles_overthrow`, `_overthrow_arms`).
- **Fasaderna:** hörnkedjor, gördelgesims, takfotsgesims av halvsteg mellan konsolerna, små frontoner över bottenvåningens fönster och droppkanter över övervåningens, en portik med två kolonner och balkong ovanpå, vägglyktor.
- **Taket och gavlarna:** Sorel har nu ett brett valmat tak med takkupor och inget torn. Trappgavlarna är borttagna; Ashcombe har täckta gavlar.
- **Orangeriet:** höga glas med hörnpelare och en tunn gesims av halvsteg.
- **Torgets golv:** kantband i mörkt och rött, kompassros kring fontänen, inlagda linjer, grusgångar under lindarna med gräsytor kring stammarna, slitna flaggstenar vid kanterna och portarna.
- **Natten:** fler lyktstolpar kring fontänen och vid varje port.

7 delar, 33 356 block, 1 759 möbelbitar, 65 personer på post. `capital*` grönt utom `capital_mage_kinds`, som är känt fladdrig och gick igenom när det kördes ensamt; `heightmap*` (2) grönt. Bilderna ligger i `nobles1/shots3/` (fyra klientkörningar totalt).

Svagt kvar:
- Framifrån ramar lindarna in Ashcombe, Morlaix och Sorel hårt.
- Ashcombes och Morlaix bilder har en lyktstolpe från kompassen i nedre vänstra hörnet och husvakten i högra.
- Nattbilden är fortfarande mörk.
- Fönstren lyser inte särskilt (inga upplysta glas).

## Slum: bygget (plan 2026-12-10)

Landmärke 25, Slummen, kring planens (125, 420), nivå 0: en tomt x 96..156, z 394..448. Den håller sig fri från kasernen (z 456 och söderut), från Salt Anchor (52, 245) och från tjuvmarknaden (80, 348; landmärke 28, under jord, byggs senare). Egen form, mark och huvudklass (`CapitalSlumShape`, `CapitalSlumGrounds`, `CapitalSlum`) efter adelskvarterets mönster. Husen är stadens egna korsvirkeshus (`CapitalCraftsShape.house`), bara fattigare.

- **Gatorna:** Rag Lane går öst–väst mellan två krokiga husrader. Gin Alley korsar den, och två gränder leder bakåt. Marken är trampad jord och lera med en blöt ränna i mitten och pölar i den. Grovt grus ligger vid husfötterna och gräs där ingen går. Gatsten finns inte, bara spruckna flaggstenar vid trösklarna. Tvätt hänger över gatan från utsprång till utsprång.
- **Brunnsgården** bakom norra raden har trampad lera och en ring av trasiga flaggstenar kring brunnen. Där står tvättbaljor och en tvättlina, en kolpanna med bänk, ett päronträd och ett kortspel på en låda. Övernattningshuset ligger tvärs över gårdens bakkant.
- **Husen** (15 st): hyreskaserner i 2–4 våningar med utsprång, och nya smutsgrå och lappade putsfärger (`capital_timber_frame_grimy`, `_patched`). Mörka fönster är ofta igenspikade (`slum_boards`), och taken har udda tegel i fel färg. Några husfronter stöttas av snedsträvor (`castle_slum_prop_beam`). Taken har skorstenar och takkupor, med gavlar mot gatan eller takfot längs den.
- **Rummen:** varje våning i en hyreskasern är en familjs enda rum. Där finns halmbädd på golvet (bakom ett lappat draperi i de bredare husen), härd mot sidoväggen, vagga, en låda som bord med pallar, hink, trashög eller säckar, mat som hänger från en bjälke, talgljus och tjärstickor. Alla delar en trappa längs bakväggen. Dessutom:
  - templets **soppkök** med den stora grytan på härden, serveringsbord, långbord med bänkar, kollektbössa och ett husaltare, och systrarnas kammare ovanpå;
  - **övernattningshuset** med rader av halmbäddar på två våningar och värdens liggare;
  - **ginbutiken** med disk, fat, flaskhylla och skylt;
  - **pantlånaren** med pant i fönstret, disk, hyllor med lappade saker och kassakista;
  - **råttfångaren** med burar, stång och hundbädd;
  - ett **kapell** som är häckskola om vardagarna, med altare, ljusställ, bänkar och griffeltavla.
- **Bakgårdarna:** grisstior i flätade gärdsgårdar, hönshus, odlingsbäddar, en lump- och benhandlares gård med trashögar och kärror, skjul med pulpettak mot bakväggarna, dass, vedtravar och tvättlinor.
- **Folket** (104 på post, inga repliker, ingen AI):
  - i husen: mödrar vid härden, barn, gamla män vid fönstret och någon full make;
  - vid soppkittlarna: systrar och en broder (`ClericKind`), och en kö utanför;
  - i butikerna: ginförsäljaren, pantlånaren, råttfångaren och övernattningshusets värd;
  - ute: tvätterskor, en vattenbärerska, tiggare, lekande barn, en full man som sover mot väggen, en gammal man vid kolpannan, kortspelare, svinaherde, lumphandlare och kvinnor i odlingarna.

Nytt byggblock: `slum_boards` (grå bräder, igenspikat fönster, tjärade bräder). Nya korsvirkesfärger: `grimy` och `patched`. 19 nya möbler (`scripts/castle_furniture_slum.py`). Kitet `CapitalCraftsShape` fick `partyWalls`, så att hus som byggs utifrån kan stå vägg i vägg utan att taken går in i grannens vägg. Platsraderna för slummen i `CapitalPlacesSpawns` är borttagna. `/capital rebuild slum` bygger om slummen i befintliga världar.

**Läge (2026-12-10, feat/capital, ej committat):** byggt enligt ovan. Efter den första bildrundan fick bakgårdarna i söder fler odlingsbäddar, en tredje stia, pulpettak och vedtravar, och de fina blå pallarna och duk-borden byttes mot enkla pallar och bockbord. 18 delar, 22 212 block, 993 möbelbitar, 104 personer på post. `capital*` (11) och `heightmap*` (2) är gröna. Bilderna ligger i `slum1/` (två klientkörningar).

Svagt kvar:
- Fasaderna ser renare ut än önskat. De smutsiga och lappade färgerna syns mest ovanifrån, och gatan ser mer välskött än fattig ut.
- Övernattningshusets halmbäddar ser för prydliga ut, nästan som sängar.
- Pölarna är nu fläckar av blöt lera i marknivå, inget vatten.
- Råttfångaren, pantlånaren och kapellet saknar egna bilder.
- Natten är mörk mellan lyktorna.

## Forecourt: bygget (plan 2026-12-10)

Landmärke 26, Förplanen utanför muren, vid södra porten (port A, mitt (10, 558)). Planens punkt (-122, 640) ligger långt ute på sluttningen. Förplanen samlas därför som en tät klunga längs vägen ut från porten: en tomt x -98..48, z 574..680, utom porthusets gård (x -12..32 norr om z 588). Egen form, mark och huvudklass (`CapitalForecourtShape`, `CapitalForecourtGrounds`, `CapitalForecourt`) efter slummens mönster.

- **Marken följer fältet.** Utanför muren är planens nivå inte stadens, så `CapitalCastle` fick ett valfritt fält `ground` (fältets höjd) som ringen sätter för förplanens delar. Fältet jämnas först ut (bulor och gropar tas bort, men vid tomtens kant gäller fältets egen höjd). Fyra plana ytor (`PADS`) läggs ut: portens på golvnivå (mönstringsplatsen, tullen, marknaden, karavanseraljet, hospitset och småbruket), stugornas, garveriets och vägkapellets. Var och en ligger på markens medelhöjd under den. Marken mellan ytorna läggs som ett spänt tyg, avslappnat mot grannarnas medel inom 11 block, med brus i avrundningen så att höjdkurvorna blir trasiga. Det blir inga raka trappsteg och inga diken vid kanterna. Utan `ground` (testerna) är allt plant.
- **Vägarna** är trampad jord med trasiga kanter. Gatsten finns bara vid porttröskeln (z ≤ 592). Stigar går mellan husen, till vägkapellet, ut till tegarna och över vägen till odlingslotterna.
- **Mönstringsplatsen** framför porten: vakter, en tiggare vid porten, brunn och hästtråg, en anslagstavla, väntande folk, en spelman med barn.
- **Tullen:** en bom över vägen vid z 608, en taxetavla med lykta, tullhuset (sten) med vågar och vägbord, en kolpanna, tulltjänsteman, vakt och vågmästare. Kärror, en vagn och pilgrimer köar på vägen.
- **Marknadsskjulen:** två öppna skjul med spåntak och lyktor, bönder vid stånden, kärror och lyktor vid gatans båda ändar.
- **Karavanseraljet** direkt väster om marknaden: en gård inom gärdsgårdar med två ingångar. Där finns randiga och vanliga tält med en lykta på stång vid varje tältöppning, handlarens eld och en stor eld för drivarna mitt på gården. Vidare stockar att sitta på, sovfällar, en tjuderlina med hö och tråg, sadlar, säckar och fat. Folket: karavanhandlaren, drivare, en kock, en tältfamilj och en svärdsknekt vid ingången.
- **Garveriet** söder om karavanseraljet, vid spåret: garvkar i rader, hudställningar, barkhögar, en skavbänk, pump och tråg, färgarens kar och garvarens hus. Marken är packad lera och grov jord, ingen mörk dy. Garvaren, hans dräng, en skrapare och färgerskan arbetar där.
- **Vid vägen:** en vägvisare vid vägskälet och milstenar. **Vägkapellet** är tre block högt: en trappad stensockel med ljus, blommor, bröd och stenar som offergåvor, en nisch med ett snidat helgon i ljus sten mellan två ljus och ett litet sadeltak av spån med kors. Framför står en knäfallsbänk på ett förkläde av gatsten, och bredvid finns en bänk och ett träd. Där står pilgrimer.
- **Stugorna** längs spåret: en stuga, korgmakarens, smedjan med skoningsbås och hästräcke, ett småbruk med höns, stia och bikupor. Där finns köksträdgårdar, tvätt och vedtravar.
- **Hospitset** för pilgrimer och sjuka (sten, röd gavel) med bänkar, en liten kyrkogård med träkors och en örtagård med syster.
- **Landsbygden runt omkring:**
  - smala tegar med säd söder om stugorna, en pojke som skrämmer kråkor och en bonde som hackar;
  - häckar av hagtorn med en och annan blommande buske;
  - odlingslotter och en fruktträdgård över vägen, en hage med gärdsgårdar och tre höstackar;
  - ensamma träd vid muren och ute på fälten. Det är stadens egna ekar (`CapitalParade.tree`) med riktiga stammar och grenar.
- **Folket** (75 på post, inga repliker, ingen AI): bara befintliga sorter (`GuardKind`, `ClericKind`, `CitizenRole`, `TownRole`, `WorkerJob`).

Inga galgar. 15 nya möbler (`scripts/castle_furniture_forecourt.py`): bom, taxetavla, två tält, lägereld, sittstock, sovfäll, tjuderlina, garvkar, hudställning, barkhög, vägkapell (tre delar), milsten, knäfallsbänk och lykta på tältstång. Nya material: häck och packad lera. Inga nya byggblock. `/capital rebuild forecourt` bygger om förplanen i befintliga världar. Det fanns inga gissade platsrader för förplanen i `CapitalPlacesSpawns`.

**Läge (2026-12-10, feat/capital, ej committat):** byggt enligt ovan, efter en granskningsrunda. Den rundan gav mjuk mark i stället för raka avsatser, en tätare klunga med landsbygd runt, ett riktigt vägkapell, stadens träd, ljusare garverimark och mer ljus i lägret på natten.

Siffror: 12 delar, 37 334 block, 887 möbelbitar och 75 personer på post. `capital*` (11) och `heightmap*` (2) är gröna. `capital_mage_kinds` och `capital_clerics` föll en gång men gick igenom när de kördes ensamma. Bilderna ligger i `forecourt1/` och `forecourt1/shots3/`.

Svagt kvar:
- Det finns fortfarande enstaka korta jordkanter på 1–2 block, till exempel vid vägen nära stugorna och bakom vägkapellet.
- Fältet utanför tomten har sina egna naturliga trappsteg.
- Natten i lägret är fortfarande mörk mellan lyktorna, och elden skyms av tälten.
- Det ensamma tältet ser platt ut från sidan.
- Pilgrimerna står i stället för att knäböja.
- Inga hästar vid tjuderlinan.

## Catacombs: bygget (plan 2026-12-10)

Landmärke 27, Katakomberna, under planens punkt (60, -295): under katedralens parvis (nivå 24). Tomten är en låda x 8..82, z -324..-282, helt under mark. Katedralen hade redan lämnat x 57..63, z -299..-291 fri åt ingången. Egen form och huvudklass (`CapitalCatacombsShape`, `CapitalCatacombs`) efter förplanens mönster. Steget läggs sist i ringen, efter parvisen.

- **Ingången:** ett litet gotiskt benkapell på parvisen, i katedralens elfenbenssten under svart skiffer. Gavlarna reser sig ett skift över skiffern under en slät täckning av huggna trappsteg, från en knäsats på varje hörnsträvpelare upp till en spira. Där finns en profilerad sockel runt foten, ett gesimsband under takfoten och ett runt gallerfönster i framgaveln. Portalen står framskjuten ur muren, två block djup. Den har huggna smygar, en rundbåge med dödskalle och korslagda ben som slutsten, en droppkant och ett litet fronton med spira. Grinden står mellan två järngaller, med en lykta på var sida. Bredvid står mörka klippta cypresser och två gamla gravstenar. Gluggar med galler finns i långväggarna. Inne står staplade ben på båda sidor om trapphålet, med ben i nischer över, en benkrona under nocken och ljus vid dörren.
- **Trappan** går tre block bred och elva steg ner mot norr, till väktarens vestibul. En lykta sitter var tredje steg, växelvis på var vägg. Vestibulen har ett kragvalv, väktarens bord, pall, glödpanna och nyckeltavla, klockarens liggare, redskap och en bår med bårtäcke. Gallergrinden leder vidare till gångarna.
- **Lokulernas gång** (x 10..80) och **södra gången** (x 10..54) binds ihop av två tvärgångar. Det är tre block breda gångar under kragvalv. De har en sockel, pilastrar var sjunde block med gravlampor, en gesims och lokuler i tre våningar mellan pilastrarna. Lokulerna är förseglade med inskriven platta eller öppna med svepta kvarlevor, och här och där brutna. Arkosolier med sarkofag eller gravbild står under en blekt målad lunett. Benkronor hänger i korsningarna. Båda ändarna är rasade med stenskravel och hängande rötter. Lärde mannen sitter och skriver av inskrifter. Offergåvor ligger vid nischerna.
- **Ossariet:** väggar av dödskallehyllor i fack med benmönster, låga murar av staplade ben, fyra smala benpelare (egen modell: lårben stående i skift runt en kärna, ett band av dödskallar och ett kapitäl under ljusstaken) och en dödskallepyramid under benkronan. Benvaktaren har sitt hörn med en bår av ben som sorteras.
- **Klippkapellet:** putsade väggar med bleka målningar över en sockel av polerad tuff, fyra pelare av levande berg och ett altare huggit ur berget under sin målning. Där finns stående ljus, knäfallsbänkar, ett votivställ och en munk som ber.
- **Fyra släktkryptor** (Varne, Ashcombe, Morlaix, Sorel) ligger bakom järngrindar med släktens tavla över. Inne står en kistgrav i mitten, upphöjd på en sockel av huggen tuff, med gravbild eller sarkofag ovanpå, släktens vapen på sidorna och ett högt ljus i varje hörn. Golvet är lugna plattor inom en kant, släktens egna lokuler i sidoväggarna och en målning på bakväggen (med släktens tavla över i två av kryptorna) och en knäfallsbänk. En nunna ber i en krypta, och en sörjande står i en annan.
- **Den översvämmade gången** (x 10..50, z -285..-283) ligger en nivå lägre, nedför en trappa från södra gångens västra ände. Stilla vatten står i golvnivå, inga nedsänkta hål, med trampstenar och en båt vid kanten. Två gravplundrare står vid en bruten nisch med säckar och redskap.
- **Folket** (9 på post, inga repliker, ingen AI): väktare (vakt), klockare, benvaktare, munk, nunna, sörjande, lärd och två gravplundrare. Inga monster.

14 nya möbler (`scripts/castle_furniture_catacombs.py`): lokulus, bruten lokulus, dödskallehylla, benstapel (mur, pyramid och pelartrumma), benpelare, benkrona, gravbild, lykta (golv och vägg), offergåva, fresk (2x2), klippaltare, kryptgrind, båt och stenskravel. Därtill återanvänds katedralens och några andra befintliga möbler. Inga nya byggblock: tuff, djupskiffer, benblock, kalcit, hängande rötter och katedralens egna stenar. `/capital rebuild catacombs` bygger om katakomberna i befintliga världar. Det fanns inga gissade platsrader för katakomberna i `CapitalPlacesSpawns`.

**Läge (2026-12-10, feat/capital, ej committat):** byggt enligt ovan. Ljuskravet i testet är sänkt till ljus 4 (i stället för 7) för katakomberna, med flit: de ska vara glest upplysta. En rättelserunda gav kapellet gotisk form, smala benpelare, lugna kryptgolv, större kistgravar och ljus i trappan. Siffror: 9 delar, 16 586 block, 1 397 möbelbitar och 9 personer på post. `capital*` (11) och `heightmap*` (2) är gröna. Bilderna ligger i `catacombs1/` och `catacombs1/shots3/`.

Svagt kvar:
- Valven är trappade kragvalv och ser platta ut på nära håll.
- Folket står upp. Munken och nunnan knäböjer inte.

## Thieves' market: bygget (plan 2026-12-10)

Landmärke 28, Tjuvmarknaden, under planens punkt (80, 348): en gammal cistern under slummen (nivå 0), helt under mark. Den byggs i samma form och huvudklass som kloakerna (`CapitalSewersShape`, `CapitalSewers`), men som egna delar med namn som börjar på "thieves", så att `/capital rebuild thieves` bygger om bara marknaden.

- **Den dolda vägen in:** en fallucka bakom disken i ginkrogen i slummen (x 107, z 412). Den öppnas mot en stege ner i krogens källare, där det står fat, en fatställning, säckar och ett ljus på en lårlåda. En trasa hänger för gångens mynning. Gången är grovt huggen genom berget och stöttad med timmerramar, med tranljus på väggarna. Den går österut, sedan söderut nerför en lång trappa och in genom marknadens bakdörr.
- **Vägen från kloaken:** den djupa grenen slutar vid gillets vaktrum (x 87..93, z 325..331). Där står en slussport vid kanalens början, vaktens bord och pall, en glödpanna, tunnor och en nyckeltavla. En trappa leder ner i hallen.
- **Hallen** (x 62..98, z 336..362, golv på -12, valv på -2): femton pelare i stenhuggen sten bär rundbågar under ett platt valv. Längs norra väggen finns giftblanderskans hyllor med flaskor och örter, låssmedens bänk och dyrktavlor, förfalskarens skrivpulpet med ljus, sigill och papper, och smugglarnas lårar, tunnor och säckar. Hälarnas stånd står i en rad framför pelarna med silver, juveler, blad och kläder. Mitt på golvet står varor på bockbord och lårbord. I sydöstra hörnet ligger tärningshålan under hängande trasor, med tärningsbord på tunnor, ett kortbord, pallar, fat, en vadtavla och en glödpanna. I sydvästra hörnet ligger förrådet. Lyktor sitter på pelarnas sidor och på väggarna, så hallen är varmt upplyst men full av skuggor mellan bågarna.
- **Gillesmästarens podium** ligger i västra änden, ett steg upp, bakom ett rött sammetsdraperi på en bjälke mellan pelarna. Draperiet är fördraget med två öppningar och knutet åt sidan vid dem. Där står hans höga stol med vapenkrön (dolk och nyckel) framför två fanor, glödpannor, kistor, en matta och ljusstakar.
- **Folket** (20 på post, inga repliker, ingen AI): gillesmästaren (hälare), två livvakter (legoknektar), två utkikar (gatubarn), två hälare, förfalskaren (skrivare), låssmeden (smed), giftblanderskan (apotekare), två smugglare, två ficktjuvar, en langare, två tärningsspelare, en kortspelare, en vadhållare och gillets man i vaktrummet. Inga monster.

8 nya möbler (`scripts/castle_furniture_thieves.py`): hälarstånd (4 sorters varor), förfalskarpulpet (2 delar, ljuset lyser bara i den vänstra), dyrktavla (2), giftskåp (2), draperi (fördraget och uppknutet, nedre och övre del), tärningsbord (2), hängande trasa (4 färger) och gillesmästarens stol (sits och rygg). Därtill återanvänds befintliga möbler. Inga nya byggblock: stenhuggen sten, andesit och kullersten. De gissade platsraderna för tjuvmarknaden ("en bakgata tills vidare") är borttagna ur `CapitalPlacesSpawns`.

**Läge (2026-12-10, feat/capital, ej committat):** byggt enligt ovan. Testet går från krogens golv ner genom falluckan och kräver att varje golv i marknaden nås till fots och har ljus 7 eller mer. Det kräver också att varje möbel står och hålls som den sattes, att alla egna möbler används och att varje person har en fri, upplyst post. Ginkrogens eget golv lämnas orört runt falluckan. Bilderna ligger i `under1/`.

Svagt kvar:
- Folket står upp. Ingen sitter vid tärningsborden eller i mästarens stol.
- Valvet mellan bågarna är platt.

## Sewers: bygget (plan 2026-12-10)

Landmärke 29, Kloakerna, med utloppen vid (208, -225) och (166, 34). Utloppen sitter i kajmuren vid flodens västra strand, där kajen går ut i vattnet (x 186..191 och x 153..158). Delarna har namn som börjar på "sewers", och `/capital rebuild sewers` bygger om dem. Steget läggs allra sist i ringen, efter katakomberna.

- **Huvudkloaken** går under stadens östra del längs x 135. Den börjar i en hörnkorsning bakom norra utloppet (z -225, golv på 3 under nivå 14) och går söderut. Vid stadens trappsteg faller den fem block i ett dammvalv: kanalen störtar som ett tre block brett vattenfall, gångbanorna trappar ner bredvid, och en slussport med ratt sitter på övre kanalen. Därefter går den vidare (golv på -2 under nivå 6) genom en korsning, där en låg sidogång leder till toshernas håla, och fram till södra korsningen (z 34).
- **Grenen** går från södra korsningen söderut, västerut längs z 70 och sedan söderut längs x 90 under slummens sida. Den trappar ner två gånger i mindre dammvalv (till -4 och -8) och slutar vid tjuvmarknadens vaktrum.
- **Tunnlarna** är tegel- eller stenvalv över en tre block bred kanal med strömmande vatten ett block under golvet, med gångbanor på båda sidor och kantsten mot kanalen. De är byggda i fyra stilar: rött tegel, gammal sten, tegel på stenfot och grov kullersten. Valvet har två kragringar av trappsteg, med ett stenribb var åttonde block. Det finns gångbroar av plattor över kanalen, små välvda sidodrän i väggarna (med en kant och slem som droppar), slem och droppar från valvet över vattnet, råttor längs väggarna och mossa lågt vid vattnet. En lykta hänger var åttonde block, så tunnlarna är dunkla, med ljus 4 eller mer.
- **Korsningarna** är fyrkantiga valvkammare där kanalerna möts. De har en kant av polerad andesit, gångbroar över varje arm, en hängande lykta och fyra vägglyktor. Två av dem har en slussport med ratt på en arm.
- **Fem galler** sitter uppe i gatan (i huvudgatan, på torget, i slummens gator). Ett schakt med stenfoder går ner till valvet, och ljuset faller ner genom schaktet och ut över kanalen.
- **Sidoplatser:** ett helgon i en nisch med ett ljus, toshernas håla (pallar, härd, såll på bock, stänger och dagens fynd), smugglarnas gömställe bakom en öppning i väggen och en rasad sidogång.
- **Utloppen:** norra utloppet är en stor mur av stenblock som står ut i floden. Mynningen är en rundbåge med en ring av huggna valvstenar och stadens vapen på slutstenen. En fällgallerport är nedsläppt över mynningen, och kanalen rinner ut under den och faller ner i floden. Muren har ett gesimsband, en bröstvärn i kajens höjd och en gatlykta i var ände. Södra utloppet är lägre, med en mindre båge, vapen, fällgaller och en pip på var sida som häller ut vatten i floden. Innanför trappar kulverten ner till korsningen vid en liten kaskad, och en slussport håller floden tillbaka.
- **Folket** (4 på post): en tosher i hålan, en kloakarbetare vid dammens sluss, en råttfångare i en korsning och en tosher i den långa grenen.

8 nya möbler (`scripts/castle_furniture_sewers.py`): kloaklykta (hängande och på konsol), slussport (3 delar, foten nere i vattnet), slussratt, gatgaller, ljusstråle genom gallret, råttor (4 sorter), slem och droppar (2) och tosherns redskap (såll, stänger och fynd). Inga nya byggblock: tegel, stenhuggen sten, kullersten, andesit, lera och grus. Utloppens fällgaller är järngaller med kasernens fällgaller som tandad fot.

**Läge (2026-12-10, feat/capital, ej committat):** byggt enligt ovan. Testet `capital_blocks` kräver att allt ligger minst två block under marken, utom vid utloppen, gallren och ginkällaren. Inget får ligga under bankens, fängelsets eller katakombernas mark. Varje golv i kloaken nås till fots från ginkrogens fallucka, varje golv har ljus 4 eller mer, varje galler ligger i gatans egen nivå, och inget hus står över ett galler eller ett utlopp. Siffror för kloak och marknad tillsammans: 15 delar plus två delar folk, 87 188 block, 640 möbelbitar och 24 personer.

Svagt kvar:
- Vattnet står still i kanalerna, eftersom det är källblock. Bara fallen vid dammarna och utloppen strömmar.
- Vattnet i södra kulverten rinner inåt från floden vid kaskaden.
- Norra utloppets mur är rektangulär mot en sned strand, så den står ut olika långt.
