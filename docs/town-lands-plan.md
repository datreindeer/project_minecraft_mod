# Stadens mark (TODO #49)

Status: **fas 1 (serverprovet) klar 2026-12-17, resten är plan.** Allt märkt *(förslag)* är Claudes och inte bekräftat.

- Karta över en stor stad, godkänd 2026-12-17: `maps/town-land-v2.png` (ritas av `maps/town_land_map.py`). Den är ett exempel: varje stad får egen form.
- Gäller den vanliga slumpade världen, inte `fixed-world-plan.md`, som är pausad.
- Städerna i dag: `villages-plan.md`.

## Beslut 2026-12-17

| Fråga | Beslut |
|---|---|
| Form | En yttre mur runt hela stadens mark, flera portar, väg till varje hus, slottet med egen mur i mitten |
| Storlek | Två storlekar, *(förslag)* ca 450 och ca 700 block tvärs över |
| Innehåll | Marken ska kännas fylld: hus, kyrka med kyrkogård, verkstäder, åkrar, gruva, skogsbruk |
| Yttre muren | Sten, ca 10–12 block hög med gång ovanpå, runda torn, portar med fällgaller, stadens flaggor. Lägre än Capitals |
| Slottsmuren | Bara slottet, barack, stall och förråd. Torg, kyrka, värdshus och gille ligger utanför slottsporten |
| Styre | En lord eller lady tar över borgmästarens uppdrag och belöningar |
| Landskap | Behålls med kullar, skog och vatten. Raviner och hål fylls igen, och ingen flod går in i ett hus |
| Invånare | Människor som i Capital, inte villagers. Helt ny AI. 150 i en stor stad, *(förslag)* ca 70 i en mindre. Serverprovet kan sänka antalet |
| Hur vanliga | Mycket ovanligare än i dag, aldrig nära varandra. *(förslag)* minst ca 2000 block mellan två städers murar |
| Rikedom | Tydligt enklare än Capital, men med stenlagda vägar innanför muren och egna block, hus och möbler. Inga vanilla-hus. Utanför muren är vägarna upptrampade som förut |
| Vakter | Stadens egna, **inte Capitals vakter**. Egen utrustning i stadens färger och vapen, enklare än Capitals |
| Arbete | Verkligt men förenklat, med ett gemensamt lager. Brist ger sämre handel, men ingen svälter ihjäl |
| Handlare | Finns kvar, var och en med en egen arbetsplats (smedja, sågverk och så vidare) |
| Gruva och skog | Tar inte slut. Skogen planteras om och malmen kommer sakta tillbaka |
| Död | En ny person flyttar in efter några dagar |
| Ingen spelare nära | Staden står still. Lagret räknas ikapp och alla står där klockan säger |
| Natt | Portarna stängs. Portvakten släpper in spelare vars rykte inte är dåligt |
| Monster | Spawnar inte på marken. Kommer in genom öppna portar, genom att flyga eller klättra, och under Blood Moon genom att slå sönder porten |
| Vapen | Eget vapen, egna flaggor och färger, som i dag. Vakter patrullerar marken |
| Gille | Slumpat: magi, bågskytte eller närstrid. Präglar staden först, medlemskap kommer senare |
| Stadsmagiker | En i varje stad, oavsett gille, som förut: handel, uppdrag, teleport, hjälper till i strid och ersätts när den dör (`people/TownWizard`). *(förslag)* Ser ut som en människa som resten av staden och bor i ett eget litet torn med örtagård |
| Spelaren | Marken är skyddad: inte bygga, hugga eller gräva |
| Fattiga byar | Självständiga, mellan städerna. Eget namn och rykte, ingen mur och inga vakter. Vanligt folk försvarar sig med det de har. Lever på jordbruk |
| Warded Wood (2026-12-18) | Ingen by eller stad står i Warded Wood: hela marken (räckvidd + 154 block) ligger utanför Old Wards linje och Wardens' Clearing. Sållas i `TownSites`, som väntar på linjen, så alla delar ser samma byar |
| Grödor efter klimat (2026-12-18) | Varje stad och by odlar bara det som kan växa där (`TownCrops`): 3–5 åkergrödor, trädgårdens grönsaker och örter, bärbuskar och fruktträd, valda ur platsens frö och värme (`Site.warmth`). Grödorna går efter spelets egna fönster (`Farming.climate`), buskarna efter snårens egna; örter, gamla bärbuskar och fruktträd efter hembiomernas temperatur |

## Vad koden visar

| Sak | Läge | Följd |
|---|---|---|
| Stadens storlek | En struktur når 8 chunks åt varje håll. 700 block kräver 22 | Marken byggs chunk för chunk, som Capital och The Old Ward. Det sättet är i dag bundet till en enda plats och görs om för många |
| Stadens identitet | Namn, rykte och karta slår upp strukturen | Städerna får ett eget register. Allt som frågar "vilken stad står jag i?" flyttas dit. **Största risken** |
| Avstånd | Rutnätet är 768 block, minst 256 mellan två städer | Glesare rutnät med minsta avstånd ca 2000 block |
| Mur | Capitals mur klarar alla vinklar och ojämn mark, men är 40 hög och 12 tjock | Samma teknik, mindre mått |
| Port | Capital har ett fällgaller som sänks i skymningen | Återanvänds. Dörren för sena spelare och att slå sönder porten är nytt |
| Raviner | Platsvalet ser dem inte, eftersom de grävs efteråt | Fylls när marken byggs, som Capital gör |
| Vatten | Att leda om floder är svårt, eftersom städerna placeras efter terrängen | Staden planeras runt vattnet. Stora floder väljs bort, en bäck får gå genom muren |
| Människorna | Capitals figurer, kläder och animationer går att använda. De saknar dygnsrytm och sömn | AI:n byggs ny. Skogshuggarens och gruvarbetarens arbete finns i `TownWorker` |
| Villagers | Handel, hushåll, förråd, larm och sju yrken bygger på dem | Allt flyttas till det nya folket innan villagers tas bort |
| Slott | Bara Capitals finns, ca 370 x 300 | Ett nytt, mindre och enklare slott ritas, lika omsorgsfullt byggt som Capital men inte lika rikt |

## Invånarnas dag *(förslag)*

Vaknar, äter, går till arbetet, rast på torget eller värdshuset, arbetar, går hem, sover. Vakter och värdshusvärd har andra tider.

- **De ska inte stå i vägen:** alla följer vägarna, möts på var sin sida, går undan för spelaren och stannar aldrig i dörrar eller på broar.
- **De syns arbeta:** varje yrke har en plats, en rörelse, ett ljud och något att bära.
- **Varukedjor:** vete till kvarnen, mjöl till bagaren, bröd till alla. Malm och kol till smältverket, järn till smeden. Stockar till sågverket, plank till snickaren.
- **Bara nära spelare är allt fullt ut.** Längre bort rör de sig enklare, så att servern klarar 150.

## Byggordning *(förslag)*

Varje fas går att prova för sig. Allt byggs på branchen `feat/town-lands` och slås ihop med main först när hela staden fungerar (beslut). Natten till 2026-12-18 byggs det vidare utan att vänta på bildgodkännande.

1. **Serverprov:** klart, se nedan. 150 invånare håller, om de går längs stadens egna vägpunkter.
2. **Stadens register:** namn, rykte, karta och skydd utan strukturgränsen, fortfarande med dagens städer.
3. **Marken:** platsval, avstånd, yttre mur, portar, vägar, igenfyllda raviner och bäck med galler. Bild att godkänna.
4. **Slottet:** ett provbygge med mur, barack, stall och inredning. Bild att godkänna.
5. **Husen:** kvarter, byar, kyrka, gille, verkstäder, åkrar, gruva och skogsodling.
6. **Invånarna:** ny AI, dygnsrytm, gång på vägar, hem och ersättare.
7. **Arbetet:** animationer, varukedjor, lager, handel och ikappräkning. Villagers försvinner ur städerna.
8. **Vakter och natt:** patruller, portar, portvakt, monster och Blood Moon.
9. **Lorden och gillet:** uppdragen flyttas över, gillet präglar staden.
10. **Den mindre staden och de fattiga byarna.**
11. **Öken och savann** i egen stil.

Varje fas får gametester, advancements och uppdaterad registry. Op-kommandot `/town rebuild` följer med till den nya staden.

## Serverprovet 2026-12-17

Hela marken (752 x 752 block) laddad på Tomahawk, kartans vägar utlagda, alla invånare går samtidigt utan paus. Ingen spelare inne. 2 minuter per mätning, 20 tick i sekunden. Gränsen för en tick är 50 ms.

| Invånare | Hela servern, medel | Bara invånarna |
|---|---|---|
| 0 (före / efter) | 28,5 / 34,2 ms | 0 |
| 75 längs vägpunkter | 28,2 ms | 0,8 ms |
| 150 längs vägpunkter | 33,7 ms | 1,8 ms |
| 300 längs vägpunkter | 34,2 ms | 3,5 ms |
| 150 med Minecrafts egen vägsökning | 39,2 ms | 4,8 ms |

- **Beslut:** 150 invånare, och de går från punkt till punkt längs stadens vägar.
- Servern svajar lika mycket av sig själv (28–34 ms tom) som invånarna kostar, så kolumnen "bara invånarna" är den att lita på.
- **Den tomma marken är den stora kostnaden**, ca 30 ms. Hela staden ska därför inte hållas laddad, bara det som spelare är nära.
- 3 av 150 fastnade på 2 minuter. Det måste bli noll i fas 6.
- **Inte mätt:** arbete, animationer, strid, handel, trafik till spelare, och Amanda, som är en annan dator.

Prov: `village/ResidentTrial.java` på branchen `feat/town-lands`. Snabba testvärldar: miljövariabeln `MECHANICAL_BAREWORLD`.

## Läget natten 2026-12-17/18

Allt finns på branchen `feat/town-lands`, i worktree `mm_wt/town-lands`. Inget är pushat, och bara Waystone-rättningen (v0.449.1) är tänkt för main.

**Klart (fas 2–5, utom invånarna):**
- **Platser:** ur seeden, i en tempererad zon med lugn mark och utan floder. Avståndet mellan städer är minst 2 700 block (ca 2 000 från mur till mur), och minst 2 600 block till spawn och till Capital. Hittas i `worldgen/region/TownSites`.
- **Marken:** jämnad med högst ett halvt block per block, med hål och raviner igenfyllda och vridningar och spegling åt 8 håll. Den har bäck med broar och damm, åkrar, betesmark, vingård, fruktträdgård, kyrkogård, dungar, torg och stenlagda vägar innanför muren. Utanför muren är vägarna trampade. Hittas i `TownLand` och `TownGround`.
- **Ringmuren:** sten, 11 block till gången, runda torn (vartannat med skifferkon) och fyra porthus med fällgaller och vinsch. Den har skyddstak av trä, skjul, trappor upp, valv med galler där bäcken går under, och stadens fanor. Hittas i `TownWall`, `TownTower` och `TownGate`.
- **Borgen:** egen mur med hörntorn, porthus med fällgaller, huvudbyggnad med flyglar och kärntorn, barack, stall, förråd och brunn. Rummen är inredda, med lorden, damen, förvaltaren, kocken, tjänare, vakter och soldater som arbetsplatser. Hittas i `TownCastle`, `TownCastleRooms` och `TownCastleYard`.
- **Hus:**
  - kyrka, värdshus, bageri, stall, fattighus och tiondelada
  - fyra vakthus vid portarna
  - gille (magi, bågskytte eller närstrid, efter seeden) och magikertorn med örtagård
  - smedja, garveri, väveri, krukmakare, snickare och badhus
  - väderkvarn, vattenkvarn och sågkvarn vid bäcken, och fiskarstuga med brygga vid dammen
  - gruva, kolmila, vedhuggare, två lador, ladugård, fårfålla, hönshus, bigård och stencirkel
  - ca 130 hem: stadshus i korsvirke vid torget och bondgårdar ute på marken

  Hittas i `TownBuildings`, `TownWorks` och `TownFarms`.
- **Stadens identitet:** namn, rykte, skydd (inget får byggas, huggas eller grävas innanför muren), gräns för klanmark och advancementet `town_gate`. Samma ägarid som dagens städer, så rykte och namn fungerar som förut.
- **Vägar:** stadens fyra portar är hubbar i vägnätet. Inga korsvägar eller andra strukturer hamnar på marken.
- **Opkommandon:** `/locate villager_town` visar närmaste stad, och `/town rebuild` bygger om marken man står på.
- **Prov:** gametest `town_land` (avstånd, alla landmärken i 8 vridningar, sluttningar). Provvärld med seed 12345: hela staden på 2 809 chunkar, 75 ms per chunk. Alla fyra portar hänger ihop och alla dörrar och sängar går att nå.
- Snabbare testvärldar: `MECHANICAL_BAREWORLD=6000` ger vägar ut till 6 000 block.

**Inte gjort:**
- **Invånarna (fas 7–9):** arbete på riktigt, vakter och portar på natten, och lordens uppdrag. Fas 6 (dygnsrytm, gång och ersättare) finns på `feat/tl-residents`, se nedan.
- De gamla byarnas och städernas strukturer (`medieval_town`, `medieval_village`) genereras inte längre i nya världar (v0.461.1, 2026-12-19): stadsländerna och de fattiga byarna ersätter dem. `/structure` och testerna bygger dem fortfarande för hand.
- Inte sett i en spelklient: fällgaller som sänks, fanor med vapen, belysning på natten och hur det ser ut i snö.
- Den mindre staden (450), de fattiga byarna och öken- och savannstil.
- **Testsviten på branchen:** `tribe_downed` felar 3 av 3 gånger sedan kvällens ändringar (en kamrat ska skjuta en husk och resa upp en nedslagen; tiden tar slut med husken på 2 hp). `rune_brood` och `lindholt_village` felar redan på main. Orsaken är inte hittad.

## Fas 10: den mindre staden och de fattiga byarna (2026-12-18)

Byggt på branchen `feat/tl-small` (från `feat/town-lands`), inte sammanslaget.

- **Två storlekar:** var tredje stad är den stora (ca 700 block), resten den mindre (ca 450 block), efter seeden (`TownSites.Site.size`). Den mindre har samma mur, torn och porthus, men bara två eller tre portar (söderporten mot torget finns alltid). Samma borg, torg, kyrka med kyrkogård, värdshus, bageri, gille, magikertorn, smedja, väveri, snickare, vakthus vid varje port, lada och hönshus. Halva de mindre städerna har en bäck bakom borgen med vattenkvarn, de andra en väderkvarn. Gruva eller vedhuggare efter seeden. Ca 45 hem och 125 sängar (borgen inräknad).
- **Planerna:** `TownLand` har nu ritade planer (`Layout`): `large` (den godkända kartan), `small`, och två byformer, `street` (hus längs en gata) och `round` (hus runt en byäng). Allt annat (markens höjd, vägar, broar, hus vid vägar, trädgårdar, åkrar) är samma maskineri.
- **Fattiga byar:** ett eget rutnät (1 152 block), i fyra rutor av fem en by på den lugnaste marken, aldrig närmare än ca 820 block från en stads mitt eller 700 från en annan by. Ca 6 byar per stad. Ingen mur, inga vakter, 9–14 hem: låga hyddor av flätverk och lera, lerväggar eller bräder under tjockt halmtak, med eldstad i golvet, rökhål och vedskjul (`TownFarms.hovel`), och några bondgårdar. Lada, hönshus och fårfålla eller bigård, brunn på byängen, ett vägkors vid infarten, staket, trädgårdar och åkrar. Bara upptrampade vägar.
- **Identitet och skydd:** en by är ett eget folk med eget namn och rykte (samma `TownLands.at` som städerna). Marken inom byns kant är skyddad som i dagens bondbyar.
- **Vägar:** byarna får en väg från närmaste huvudväg (som en stad, men aldrig en egen knutpunkt). Vägvisare pekar på dem som byar.
- **Kommandon:** `/locate poor_village` visar närmaste by, `/town rebuild` bygger om stad eller by man står i. Advancementet `poor_village` ("Thatch and Mud") ges när man går in i en by.
- **Prov:** gametest `town_land` provar alla tre storlekarna i 8 vridningar (landmärken, hem, portar, sluttning) och att byarna ligger mellan städerna. Bilder: `run/small_3d.png`, `run/v0_3d.png`, `run/v1_3d.png` i worktree `mm_wt/tl-small`.
- **Inte gjort:** byarnas invånare (kommer med fas 6), kapell i byarna (bara vägkors nu), öken- och savannstil (fas 11).

## Fas 11: öken och savann (2026-12-18)

Byggt på branchen `feat/tl-styles` (från `feat/town-lands`), inte sammanslaget.

- **Platsval:** städer och byar får nu stå i öken och savann. Klimatet läses som vanilla läser det (`TownSites.climate`): het mark (temperatur över 0,6) blir öken, varm och torr mark (över 0,2, fuktighet under −0,15) savann, resten som förut den tempererade staden. Alla nio provpunkter runt platsen måste vara samma klimat, så ingen stad står på gränsen. Kall mark och djungel väljs fortfarande bort, liksom brant mark och floder. Klimatet ligger i `TownSites.Site.style`.
- **Samma plan:** samma Layout, vägar, hus, platser och `posts`. Bara blocken byts. `TownStyle` byter varje block som planerna, muren och marken lägger (med alla egenskaper kvar).
- **Öken:** sandsten i mur, borg och torn. Tornen är fyrkantiga med tinnar och utan koner. Taken är röda tegel på borg, kyrka och portar. Husen är ökenhus med platta tak bakom bröstvärn, terrasser, loggior och vindtorn i sandsten, adobe, lertegel och röd sandsten. Värdshus, bageri, stall, vakthus och de andra kit-husen är vitkalkad sten under rött tegel. Virket är dadelpalm. Marken är sand med torrt gräs, döda buskar och någon kaktus, utan gräs och blommor. Vägarna är sandsten innanför muren och packad sand och grus utanför. Åkrar finns bara nära bäcken eller dammen och har en vattenränna i varje teg. De andra blir dadellundar. Palmer växer vid vattnet.
- **Fattig ökenby:** låga lerhus med platt tak och en inmurad gård med palm, skuggtak av palmträ, vattenkrukor och lerugn (`TownFarms.mudHouse`).
- **Savann:** lertegel och packad lera i mur och torn, under halmkoner. Husen har akaciaramar, lerklining och vasstak. Vägarna är lertegel och packad lera innanför muren. Betesmarken har en kraal av törnris och akaciastörar, och akacior står glest.
- **Fattig savannby:** runda hyddor med lervägg och målat band, halmkon med takstolpe, eld mitt i golvet, två sovplatser och ett litet sädesförråd på pålar (`TownFarms.roundHut`). Någon enstaka hydda av den vanliga sorten.
- **Prov:** gametest `town_land` provar också en mindre stad och en by i varje klimat (landmärken, hem, att alla block finns, inget gräs på ökenmark). Bilder ligger i `mm_wt/tl-styles/run/`. Förhandsvisning: `MECHANICAL_TOWNPREVIEW=small:<seed>:0:desert` (klimatet tvingas), `desert.homes` och `hut0`.
- **Inte gjort:** badlands får ökenstilen. Ingen egen röd sand. Pilskyttegluggarna är kvar i grå sten. Kyrkan, gillet och magikertornet har kvar sin form, bara i klimatets block. Ingen värld har provats i spelet. Det är inte kontrollerat hur vanliga ökenstäderna blir: i seed 12345 och 777 hittades savannstäder och savannbyar, men ingen ökenstad nära mitten.

## Putsning 2026-12-18

Byggt på branchen `feat/tl-polish` (från `feat/town-lands`), inte sammanslaget. Bilder före och efter i `mm_wt/tl-polish/run/` (`before_*.png`, `polish_*.png`).

- **Marken utanför muren:** den röjda remsan (ca 40 block) är inte längre platt gräsmatta. Den böljar lite (högst ett par block, aldrig under vägar, åkrar eller hus) och har tuvor, högt gräs, blommor i stråk, buskar, stenar och någon stubbe, tätare ju längre ut. Öken: torrt gräs, döda buskar och stenar i sanden. Savann: torra tuvor, bar jord och termitstackar. Bara där vildmarken hölls borta, så den går över i den vanliga terrängen. Inga träd nära muren.
- **Öken:** husen får en trapphydda och ett skuggtak av palmribbor och randigt tyg på taket. Röd sandsten bara som list (de helt orange husen är borta). Halm och spån blir rött tegel, lador får lägre tak, bräder blir lertegel och fältsten sandsten, så också murens skyddstak. Kyrktornet får en vitkalkad kupol och magikertornet en kupol. Byarna ligger tätare (15–20 hem nära byns mitt, utan köksträdgårdar), med getfålla, en brunn med skuggtak, vattenkrukor och palmer runt brunnen. Städernas brunnar i öknen är likadana. Färre bruna prickar i sanden.
- **Prestanda:** servertråden planerar aldrig en hel mark. `TownLands.at` ber en egen tråd (`mechanical-town-planner`) räkna fram planen och svarar under tiden bara efter avståndet (innanför den ring som säkert ligger inom muren).
- **Inte gjort:** gillets och kyrkans skepp har kvar sina tempererade former och tak (bara tornen är ändrade). Byns stora lada står kvar (gametestet kräver den), nu med lertegel och lågt tegeltak.
## Väg från spawn utan huvuduppdraget (branchen `feat/tl-spawnroad`, 2026-12-18)

- **Beslut:** med `classic.mainquest=false` räknas World Spawn-monumentets plats fram ur seeden, med samma skogsregler som `WardAnchors`, och den hamnar minst 32 block från huvudvägarna. Platsen planeras in i vägnätet (`RoadNetwork.spawn`). En väg lika bred som en stads går ut genom valvet till närmaste huvudväg, och huvudvägarna leder vidare från nav till nav till städerna. Inget läggs till i efterhand. Planen räknas på planeringstråden när världen laddas, så att nya världar inte blir långsammare. Gametestet `road_spawn_wardless` (seed 4242) kontrollerar den.

## Fas 6: invånarna (branchen `feat/tl-residents`, 2026-12-18)

- **Vilka som bor där:** en invånare för varje säng i stadens plan. Undantag är soldaternas, vakternas, gillets och magikerns sängar (fas 8–9) och värdshusets gästsängar. Arbetsplatserna (`posts`) går först till dem som sover i samma hus, sedan till närmaste lediga säng i ett vanligt hem. Alla andra arbetar på en åker, högst 8 på varje. Varje åker har nu en öppning i staketet, mot den väg som ligger närmast, och dit går de längs en stig. Slottets sängar blir aldrig åkerarbetare. Bagaren och värdshusvärden har fått egna arbetsplatser i `Medieval`. Antalet räknas fram ur planen och är inte hårdkodat.
- **Utseende:** Capitals figurer och animationer. Varje yrke har fått den figur som passar bäst, till exempel smeden som Capitals smed, garvaren som läderarbetare, mjölnaren som bärare och gruvarbetaren som stenhuggare. Entiteten heter `town_resident` ("Townsperson") och har ett eget spawn egg och två repliker per yrke.
- **Dygnet:** sover 21–06, är hemma 06–07, arbetar 07–12, har rast 12–13 (på torget för den som arbetar inom 200 block, annars vid arbetsplatsen), arbetar 13–18, och halva staden är på torget 18–20, sedan hemma. Var och en är upp till 20 minuter före eller efter de andra. Värdshusvärden arbetar till 23. På natten ligger de i sin egen säng.
- **Gång:** vägarna är ett nät av punkter med ca 6 blocks mellanrum. De går kortaste vägen i nätet och tar korta hopp med Minecrafts vägsökning mellan punkterna, på höger sida av vägen, så att de som möts går förbi varandra. Från dörren till vägen och från vägen till nästa dörr är det också korta hopp. Dörrar öppnas och stängs efter dem. De kliver åt sidan för en spelare och stannar aldrig i en dörr. Den som inte kommer närmare på tre försök sätts ned på nästa punkt och räknas som fast.
- **Långt från spelare** (mer än 64 block) hoppar de från punkt till punkt, ett hopp varannan sekund. Ingen spelare inom ca 100 block från staden betyder att staden står still: invånarna sparas inte med sina chunkar.
- **Ikapp:** när en spelare kommer nära sätts var och en ned där klockan säger, högst 12 i sekunden: i sängen på natten och vid arbetsplatsen på dagen.
- **Döda:** rullorna (SavedData `town_residents`) håller reda på vem som lever och sedan när en död varit död. Efter 3 dagar flyttar en ny person in, med ett nytt utseende.
- **Gamla bybor** kan inte komma in på en stads mark.
- **Kommandon:** `/town residents` visar invånarna i staden man står i, och `/town residents respawn` sätter ned alla på nytt.
- **Advancement:** `town_neighbour` ("Neighbours"), att tala med en invånare.
- **Prov:** gametesterna `town_resident_day`, `_unstuck`, `_replace` och `_plan`. Serverprov: miljövariabeln `MECHANICAL_RESIDENTTRIAL` (`TownResidentTrial`).
- **Vägsökningen:** Minecrafts sökning slutar efter 64 gångna block. Från en kammare i slottet runt till trappan och tillbaka är det längre, så invånarna söker upp till 128 block. Stängda fallluckor i huvudhöjd (fönsterluckor) räknas som hinder, för sökningen tror annars att man kan gå under dem.
- **Serverprovet** (stor stad, 197 invånare, 328 sängar, ny värld med `MECHANICAL_BAREWORLD=6000`, 2400 tick per fas):

  | Fas | Tick i snitt | p95 | Invånarna per tick | Framme | Fast |
  |---|---|---|---|---|---|
  | Till arbetet 06:40 | 17,2 ms | 28,7 | 2,43 ms | 55 | 0 |
  | Till torget 11:55 | 21,1 ms | 30,9 | 2,73 ms | 169 | 0 |
  | Hem 17:55 | 12,7 ms | 25,6 | 2,12 ms | 121 | 0 |
  | Till arbetet, ingen nära | 11,9 ms | 22,0 | 1,15 ms | 145 | 0 |

- **Inte klart:** 197 invånare i den stora staden, fler än de ca 150 som var tänkt, eftersom varje hemsäng får en invånare. 156 av dem arbetar på åkrarna tills fas 7 ger fler arbetsplatser. Sovställningen och figurerna är inte sedda i en klient.

## Fas 9: lorden och gillet (branchen `feat/tl-lord`, 2026-12-18)

- **Lorden eller damen:** en av dem styr, efter stadens seed (`TownResidents.ruler`), den andra är gemål. Den som styr har sitt arbete på högsätet i borgens stora sal och håller rätt där 07–18. Gemålen sitter i sin kammare på övervåningen. Två barn bor i borgens vindsrum och leker vid harpan och sitter vid läxorna (nya `child`-platser i `TownCastleRooms`). Förvaltare, kock och tjänare fanns redan sedan fas 6.
- **Uppdragen:** borgmästarens hela uppdragslinje (`MayorQuests`, samma uppdrag, belöningar och rykte) ges nu av den som styr. `MayorQuests` tar emot en `Ruler` (borgmästaren eller en invånare som styr). Lorden har egna hälsningar (`talk.mechanical.lord.*`). Borgmästaren finns kvar bara i de gamla villager-städerna. Myntväxlingen följde inte med (se nedan).
- **Gillet:** gillets folk är Capitals gillesfigurer med sin egen träning: i en närstridsstad slår två på halmdockan och pålen och ett par sparrar i ringen, i en bågskyttestad skjuter fyra vid skyttelinjen mot driven, i en magistad kastar fyra eld, frost, åska och besvärjelser vid måltavlorna och i runcirkeln. Mästaren står i salen och fyra medlemmar vid bänkar och bord i huset, efter gillets sort (`TownGuild`). Rullan sätter ut dem på dagen och tar in dem på natten (bara när ingen spelare är inom 24 block). De sparas aldrig med sina chunkar. Gårdens utseende per sort (driven, halmdockor, ring, runcirkel, örtbäddar) fanns redan från fas 5.
- **Medlemskap:** inte byggt. Mästaren säger att gillet inte tar in några nya just nu, och `TownGuild.onInteract` är stället där medlemskapet ska erbjudas.
- **Stadsmagikern:** stadens gamla Wizard (handel, uppdrag, hemresa, Mage Guild, hjälp i strid, efterträdare efter några dagar) står vid foten av magikertornet. I stadens mark ser han ut som en människa (`Wizards.WIZARD`). Han sparas som förut och dubbleras aldrig: finns ingen vid tornet sätts en ny dit, om inte den förra just dött.
- **Advancements:** `town_lord` ("Holding Court") och `town_guild` ("Guild Hall").
- **Prov:** gametesterna `town_lord_plan` (alla tre gillen och båda storlekarna: en härskare i salen, en gemål, två barn, gillesmästare och åtta medlemmar, en magiker i tornet), `town_lord_court` (damen styr och tar emot brödet, lorden gör det inte) och `town_guild_yard` (fyra av gillet på dagen, inga på natten, magikern kvar och inte dubblerad).
- **Inte gjort:** myntväxlingen (borgmästarens) har ingen i de nya städerna. Den passar förvaltaren när handeln byggs i fas 7. Fattiga byar har ingen äldste med uppdrag än, eftersom byarna saknar en plats för honom. Gillesfigurerna går inte mellan säng och gård, utan finns bara på dagen. Ingenting är sett i en spelklient.
## Fas 8: vakter och natt (branchen `feat/tl-guards`, 2026-12-18)

- **Stadens vakt:** en egen entitet, `town_watchman` ("Watchman", `TownWatch`), aldrig Capitals vakter. En människa på stadsfolkets modell (samma kropp, huvud och ansikten som invånarna) med sex ansikten, fyra män och två kvinnor, järnhatt, ringbrynja, läderarmskydd, bälte och stövlar, och en vapenrock i stadens färger: tyget i fältets färg, kanten och märket i metallens (`scripts/gen_town_watch.py`, `client/village/TownWatchModel`, `TownWatchRenderer`; striderna i armarna är vanillas: båge, armborst, spjut, sköld och hugg). Den slåss som de gamla stadsvakterna (`TownGuard`): svärd eller spjut nära, båge eller armborst på avstånd, delar upp fienderna och skjuter förbi folk.
- **Vilka och var:** en vakt för varje säng i baracken (12) och varje brits i vakthusen vid portarna (upp till 3 per vakthus, nya `bed_watch`-poster i `Medieval.watchHouse`). Varannan säng hör till nattvakten. Dagvakten (06–20) tar först portarna (två per port), sedan borgporten, gatorna kring torget, muren och borgen. Nattvakten (19–07) tar först en portvakt vid varje port, sedan borgporten, gatorna och muren. Stor stad: 23 vakter, dag 8 vid portarna, 2 vid borgporten och 2 på gatorna, natt 4 portvakter, 2 vid borgporten, 2 på gatorna och 3 på muren. Mindre stad: 19 (dag 6 + 2 + 2, natt 3 + 2 + 2 + 2). Muren: varje vakt går fram och tillbaka mellan sin post och nästa, och vakterna sprids jämnt runt muren. Vakterna står i rullorna som invånarna och ersätts efter 3 dagar. En by har ingen vakt.
- **Skift:** en vakt som går av går längs vägarna till sin säng i baracken eller vakthuset och sover (britsen räknas som säng för vakten). Den som går på vaknar och går till sin post, upp på muren via närmaste trappa. Var och en är upp till 10 minuter före eller efter.
- **Portarna:** fällgallren i alla murens portar och borgporten sänks i skymningen och vevas upp i gryningen (Capitals vinsch, som de redan hade). Vakter som går förbi en stängd port får den uppvevad en stund.
- **Portvakten:** står på natten på kullerstenen precis innanför gallret (inte uppe i salen vid vindspelet, där ingen såg honom), med lykta i handen som hela nattvakten. Han vevar upp gallret en stund för en spelare vars rykte inte är dåligt (neutralt eller bättre), med en replik. Den med dåligt rykte (under neutralt) får en replik och porten förblir stängd. Advancement `town_after_dark` ("After Dark").
- **Monster:** inga monster spawnar på en stads eller bys mark (naturligt, patruller, Blood Moon, hordar, spawners, i alla höjder). Ägg, `/summon` och djur fungerar. Monster kommer in genom öppna portar, flygande eller klättrande.
- **Blood Moon:** monster nära en stängd port går mot den och slår på gallret, ett slag i sekunden var. Efter 60 slag rasar det och porten står öppen resten av natten. I gryningen hängs ett nytt galler upp. Advancement `town_gate_broken` ("The Gate Has Fallen").
- **Invånarna:** monster går nu på invånarna. I en stad springer den som ser en fiende hem och stannar inne en stund, och vakterna larmas (`TownAlarm`, inga gamla reservvakter på en stads mark). I en by, som saknar vakt, går två av tre på fienden med sina verktyg (3 i skada), resten springer hem. Efter striden går de tillbaka dit de skulle.
- **Prov:** gametesterna `town_gate_night` (sänks på natten, upp på dagen, slås sönder och lagas i gryningen), `town_gatekeeper` (släpper in gott rykte, inte dåligt), `town_no_monsters`, `town_watch_fight` (vakten dödar en husk), `town_village_fight` (en bybo går på en husk) `town_watch_shift` (dagvakten sover på natten, går till sin post på morgonen och tillbaka till sängen på kvällen) och `town_watch_plan` (portvakt vid varje port på natten, vakter vid portarna och på gatorna på dagen, folk på muren på natten, i stor och liten stad) och `town_gate_posts` (varje porthus byggs på riktigt, portvakten går vid nattens början till sin post innanför gallret). Alla 22 `town_*`-tester går igenom.
- **Inte gjort:** ingen liten dörr i porten, portvakten vevar upp hela gallret. Bybornas vapen syns inte, de slår med figurens verktyg (ingen båge). Vakterna är inte sedda i en klient. Gatornas vakter går omkring inom ca 48 block från torget, inte längs alla gator. Muren är glest bevakad (sängarna räcker inte till fler), och på dagen står ingen på muren.
## Larmet (branchen `feat/tl-ai`, 2026-12-19)

- **Vad som var fel:** larmet gick bara när någon av folket redan blivit skadad, och en invånare sprang bara hem från en fiende den själv såg inom 10 block. En fiende som jagade spelaren, eller flög in (fantomer, Mother Phantom), väckte ingen. Ett rop på hjälp nådde bara vakterna inom 48 block och tog alla, portvakterna också, och vanillas strid slutade vid kanten av vaktens runda (12 block för en portvakt), så den som kallades längre bort blev stående. En stads mark fick inga reservvakter. Bara `Monster` gick på invånarna (inte fantomer, Mother Phantom eller rovdjuren), och rovdjuren tog bara stamfolk.
- **Hela staden larmas** (`TownAlarm.watch`): en gång i sekunden letar varje stad nära en spelare efter fiender på sin mark eller inom 16 block utanför den. Finns det någon är staden larmad: klockan ringer, vakterna kallas till varje fiende, baracken skickar ut reserver, och varje invånare inom 64 block från en fiende springer hem (snabbare än den går) och stannar inne tills ingen fiende synts på 20 s. Den som ligger i sängen blir kvar där. Larmet släpper 30 s efter den sista fienden.
- **Vakterna hjälper varandra** (`TownAlarm.rally`): när en vakt eller invånare skadas, och för varje fiende under ett larm, går alla lediga vakter och magiker inom 48 block på fienden, och de närmaste lediga vakterna inom 96 block tills sex är på den. En portvakt går bara om en annan ledig portvakt står kvar vid hans port, så varje port behåller en man. Murens armborstskyttar går bara på en fiende inom 28 block. Med en fiende följer vakten den bortom sin runda, och efteråt går stadens vakt tillbaka längs vägarna till sin post.
- **Reserver:** under ett larm går reserver ut ur den barack eller det vakthus som ligger närmast fienden, två i sekunden, upp till 8 i en stor stad och 5 i en mindre, aldrig fler ute på en gång. När larmet är över går de tillbaka in och försvinner (direkt om ingen spelare är inom 24 block). De sparas aldrig.
- **Flygande fiender:** vakterna tar fram bågen mot en fiende som är högre upp än 2,5 block, så alla skjuter på fantomer och Mother Phantom.
- **Alla fiender går på invånarna** (`MonstersHuntPeople`, ett ställe): alla monster och bossar (`Enemy`, inte neutrala), flygande också, men inte Mother Phantoms yngel som hon själv skickar, går på invånare och vakter. Rovdjuren som tar folk (gråvarg, grottlejon, tiger, sibirisk tiger, puma, leopard och Gloson) och de stora djuren som går på spelare (troll, vittra, lindorm och så vidare) tar invånare och vakter som de tar stamfolk.
- **Byar:** som förut går två av tre på fienden. Barnen springer alltid hem.
- **Prov:** gametesterna `town_alarm_home` (en husk 50 block bort skickar bonden hem), `town_watch_rally` (en vakt som slås drar fyra vakter från över 48 block bort, och av en ports två portvakter stannar en), `town_watch_reserves` (fem reserver i en mindre stad, inga fler, och de går när larmet är över) och `town_foes_hunt` (en Runic Draugr och en fantom går på en invånare).
- **Inte gjort:** invånarna söker inte skydd i närmaste hus, utan går hem längs vägarna. Inget är sett i en spelklient.

## Fas 7: arbetet (branchen `feat/tl-work`, 2026-12-18)

- **Fler arbetsplatser:** varje arbetsplats med en `post` får fler händer bredvid sig (`TownResidents.HANDS`): garvare, krukmakare, mjölnare och bagare två, värdshuset två skänkare, gruvan, kolmilan och vedhuggarna fler, ladugård, fårfålla, hönshus, bigård och fiskarstuga en till, och vid ladorna två drängar. Torgets åtta stånd har var sin månglare, och kyrkan en präst vid läspulpeten. Stadshusen (de i korsvirke nära torget) får en verkstad med villagerns arbetsblock (rökugn, vävstol, slipsten, läspulpet och så vidare). Den som sover där arbetar där, som smed, slaktare, skrivare, krämare och de andra villageryrkena (`TownResidents.CRAFTS`). Siffrorna står under Fördelningen.
- **Figurer och rörelser:** de nya yrkena har fått den Capital-figur som passar bäst, till exempel skänkaren som vinförsäljaren, månglaren som försäljaren, prästen som ljusvaktaren och vapensmeden som vapenhandlaren. Inga nya key frames. Varje yrke har två egna repliker.
- **Lagret** (`TownWork`, SavedData `town_store`): ett gemensamt lager per stad. Varje levande invånare gör sin dags arbete (`TownWork.WORK`): bönder och drängar ger vete, mjölnaren gör mjöl av vete, bagaren bröd av mjöl, gruvarbetaren malm, kolaren kol, smedens gesäll järn av malm och kol, smeden verktyg av järn, vedhuggaren stockar, sågaren plank av stockar, snickaren möbler av plank, och likadant ull till tyg och hudar till läder. Mjölk, ägg, honung, fisk och krukor kommer ur intet. Alla äter lite bröd varje dag. Ingen svälter: ett tomt lager betyder bara att det inte finns något att sälja. Högst 400 av varje vara.
- **Ikapp:** lagret räknas bara när en spelare är nära staden (som invånarna). Kommer man tillbaka efter flera dagar räknas dagarna ikapp på en gång, högst 30. En stad som ses första gången börjar med tre dagars arbete i lagret.
- **Bära:** när en arbetsperiod slutar tar en av tre sitt arbete vidare till nästa arbetsplats, om lagret har något av varan: drängen vete till kvarnen, mjölnaren mjölsäckar till bageriet, bagaren en korg bröd till värdshuset, gruvarbetaren malm och kolaren kolsäckar till smedjan, vedhuggaren stockar till sågen, sågaren plank till snickaren, fåraherden ull till väveriet, och mjölk, ägg, honung och fisk till värdshuset eller bageriet. De går stadens vägar som annars, med lasten på ryggen (säckar, korg, låda, stock), lämnar den vid dörren med ett ljud och går tillbaka. Bara nära spelare. Det som bärs är det synliga av lagret: lagret räknas ändå, även när ingen bär.
- **Ljud:** varje yrke har ett lågt ljud medan det arbetar (städ, såg, yxa, hacka, kvarnsten, eld, mjölkning, sax, bikupa, vävstol, flaska och så vidare).
- **Handel:** den som har ett hantverk handlar på sin arbetsplats under arbetstid, med samma byteslistor som villagers hade (mynt i stället för smaragder): smeden som verktygs- och rustningssmed, garvaren som läderarbetare, bagaren, värdshusvärden och de andra med modens egna listor, månglarna med en lista var. Utanför arbetstid säger de att man får komma förbi verkstaden. Priserna följer ryktet (som hos Caplings), dåligt rykte betyder ingen handel. Det de säljer tas ur lagret: lite i lagret ger högre pris, tomt lager betyder slutsålt. Det man säljer till dem går in i lagret. Nytt förråd varje gryning.
- **Advancement:** `town_market` ("Market Day"), att handla med en invånare på hans arbetsplats.
- **Kommando:** `/town residents` visar nu också lagret.
- **Åkrarna:** högst 4 på varje åker (var 8). Sängar som blir över står tomma, så antalet invånare följer arbetet och inte sängarna.
- **Prov:** gametesterna `town_work_chain` (vete till mjöl till bröd, malm och kol till järn till verktyg, brödet växer dag för dag, inget bröd utan vete), `town_work_catchup` (tre dagars start, fem dagar ikapp på en gång, högst 30), `town_work_trade` (bagaren säljer ur lagret, slutsålt och dyrare när lagret är tomt, ingen handel hemma, mjölnaren bär mjöl till bageriets dörr och går tillbaka) och `town_work_mix`. Alla 18 `town_*`-tester går igenom.
- **Fördelningen** (provplanen, seed 4242):

  | Stad | Invånare | Bönder | Handlar | Yrken |
  |---|---|---|---|---|
  | Stor | 215 (329 sängar) | 81 (38 %) | 97 | 47 |
  | Mindre | 101 | 23 (23 %) | 57 | 34 |

- **Serverprovet** (mindre staden Oldford i seed 12345, 114 invånare, `MECHANICAL_BAREWORLD=6000`, 2400 tick per fas, `run/residents-trial.txt` i `mm_wt/tl-work`):

  | Fas | Tick i snitt | p95 | Invånarna per tick | Framme | Gav sig av med varor | Fast |
  |---|---|---|---|---|---|---|
  | Till arbetet 06:40 | 13,2 ms | 24,2 | 1,28 ms | 68 | 1 | 0 |
  | Till torget 11:55 | 14,4 ms | 23,1 | 1,50 ms | 112 | 0 | 0 |
  | Hem 17:55 | 11,3 ms | 28,8 | 1,68 ms | 116 | 0 | 0 |
  | Till arbetet, ingen nära | 9,6 ms | 19,8 | 0,82 ms | 119 | 0 | 0 |
  | På arbetet 09:30 | 11,7 ms | 23,1 | 1,13 ms | 35 | 8 | 0 |

  I första fasen kommer en enstaka tick på ca 2 s, i alla tre körningarna ungefär 2 minuter in. Invånarnas egen tid stiger inte då, så den ligger troligen utanför dem, men orsaken är inte hittad. Den stora staden är inte provad med arbetet.
- **Inte gjort:** varorna bärs bara som syn, lagret räknas ändå. Sett i klient: inte alls (lasten på ryggen, ljuden, handelsrutan). Stadens förråd i villagers gamla mening (`Storehouse`, hushållen och larmet) är inte flyttade till invånarna; larmet hör till fas 8. Bönderna har inget eget att bära (bara drängarna vid ladorna). Ingen handel med åkerfolk, drängar eller tjänstefolk.

## Öppet

- Ska spelare senare kunna köpa en tomt?
- Vad händer när någon har riktigt dåligt rykte: stängs porten även på dagen? (Fas 8: nej, porten står öppen på dagen för alla. Vakterna går på den som staden är fientlig mot, som förut.)
