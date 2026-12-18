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
- De gamla byarnas strukturer genereras fortfarande. De tas bort när invånarna finns, annars blir världen utan bybor.
- Inte sett i en spelklient: fällgaller som sänks, fanor med vapen, belysning på natten och hur det ser ut i snö.
- Den mindre staden (450), de fattiga byarna och öken- och savannstil.
- **Testsviten på branchen:** `tribe_downed` felar 3 av 3 gånger sedan kvällens ändringar (en kamrat ska skjuta en husk och resa upp en nedslagen; tiden tar slut med husken på 2 hp). `rune_brood` och `lindholt_village` felar redan på main. Orsaken är inte hittad.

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

## Öppet

- Ska spelare senare kunna köpa en tomt?
- Vad händer när någon har riktigt dåligt rykte: stängs porten även på dagen?
