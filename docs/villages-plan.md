# Städer: uppgraderingen av vanilla-byarna (TODO BIG #6)

Status: **plan, inget byggt än.** Värden märkta *(förslag)* är mina, inte bestämda. Öppna frågor står längst ned.

## Mål
- Byarna blir snyggare, större och bättre, med rektangulär mur, torn i hörnen och 1–2 vaktade portar.
- Varje stad är ett eget "folk" med rykte, en borgmästare och quests med unika belöningar.
- Villager-vakter (svärd eller båge) ersätter iron golems.
- Yrkes-villagers jobbar och handlar som i vanilla. Nya arbetare håller igång staden utan att sälja något.
- Många fler sorters villagers, där vissa är sällsynta.

## Det som redan finns och återanvänds
| Finns | Används till |
|---|---|
| `people/Tribe`: rykte -100..100 per spelare, delat inom spelarstammen | Stadens rykte. Staden får ett id från strukturens start-chunk, med egna regler (som Oak Folk och Stone Watchers har) |
| `dashboard/Villages`: hittar byarna och ger dem namn | Stadens id, namn och mark |
| `clan/Lands`: "now entering" | Visar stadens namn och ditt rykte |
| `people/TribeDialog` | Prata med borgmästaren |
| `people/OakQuests` (har redan två questlinjer) | Borgmästarens quests |
| `people/VillagerTrade` och vår handelsruta | Handeln. Vanillas nivåer och lager är kvar |
| Stammarnas arbetsmål (`ChopWoodGoal`, `FishGoal` m.fl.) | Förebild för arbetarna. De är skrivna för Tribesperson och behöver anpassas |

## Rykte
| Rykte | Vad som händer |
|---|---|
| 0 (start) eller högre | Handel och borgmästare som vanligt |
| under 0 | Ingen handel. Borgmästaren vägrar prata |
| -25 eller lägre *(förslag, se fråga 1)* | Vakterna attackerar när du går in i staden |

- **Sänker ryktet** *(värdena är förslag)*: förstöra stadens block -2, ta ur stadens kistor -10, slå en invånare -8, döda en invånare -60, tända eld -15.
- **Räknas inte** *(förslag)*: block du själv har satt dit, gräs, blommor och snö. Att skörda en åker utan att så om räknas.
- **Återhämtning:** +3 per Minecraft-dag *(förslag)* medan ryktet är negativt. Den stannar på 0.
- **Höjer ryktet:** quests och handel, som hos stammarna.
- Priserna följer stadens rykte på samma sätt som hos stammarna.

## Faser
Varje fas går att spela och släppa för sig.

1. **Staden som folk.** Id, mark, rykte, straff för förstörelse, stängd handel, daglig återhämtning, advancements. Fungerar även i gamla byar.
2. **Vakter.** Svärds- och bågvakter patrullerar och slåss mot monster. Inga nya naturliga iron golems i byar. Golems som spelare bygger är kvar. Vakterna attackerar vid fiendligt rykte.
3. **Borgmästaren.** En per stad, med egen modell och dialog. Kommer tillbaka efter några dagar om han dör.
4. **Medeltida stil.** Provbyggen av några hus, en muravsnitt, ett hörntorn och en port, med bilder som godkänns innan resten byggs.
5. **Den nya staden.** En egen struktur i medeltida stil ersätter vanillas byar helt: hus, gator, rektangulär mur, hörntorn och 1–2 portar. Samma byggkod används för ny mark och för att byta ut de gamla byarna (se nedan).
6. **Quests.** En kedja hos borgmästaren med unika belöningar. Belöningslistan tas fram och godkänns innan den byggs.
7. **Arbetare.** Woodcutter, miner och fler. Jobbar på dagen, lägger sakerna i stadens lager och sover på natten.
8. **Fler villager-typer.** Varje typ har en egen chans (common, uncommon, rare), eget utseende och egen handel. Typlistan godkänns innan den byggs.

Varje fas får också advancements, uppdaterad registry och ages-docs, gametester och en bild på det som syns.

## Byta ut gamla byar (kontrollerat 2026-11-30)
**Det går.** AmandaTest har 8 sparade byar, alla med färdiga chunks och sin struktur-start kvar. Spelaren uppger att inget spelarbyggt finns runt dem (inte kontrollerat block för block).

| By | Typ | Mitt (x, z) | Storlek | Y (alla delar) |
|---|---|---|---|---|
| Hazelbury | savanna | -1814, 1934 | 124×132 | 51–74 |
| Ochrerock | desert | -2885, 1821 | 65×119 | 62–69 |
| Meadowley | plains | -1859, 3670 | 118×105 | 62–101 |
| Wolfveld | savanna | -2370, 3930 | 152×104 | 62–76 |
| Emberspring | savanna | -1783, 4180 | 113×161 | 60–75 |
| Oakham | savanna | -2892, 3532 | 161×160 | 125–154 |
| Thornton | desert | -3423, 2437 | 59×104 | 58–139 |
| Duneton | desert | -3802, 1856 | 94×93 | 62–86 |

Inga Waystones, Tribe Villages eller Ancient Oaks refererar till byarnas chunks. Bara mineshafts och under Oakham en ancient city, som antas ligga djupt under marken.

**Metod: bygg om på plats.** `worldgen/PlaceStructure` kan redan forma marken, bygga en struktur i genererade chunks och spara start och referenser. Det som saknas:
1. Ta bort den gamla byn. Allt ovan mark i den nya stadens rektangel (minst lika stor som den gamla) röjs och marken läggs om.
2. Ta bort den gamla struktur-starten och referenserna, annars räknas båda.
3. Flytta villagers till den nya staden (de behåller yrke och trades) och ge dem nya sängar och jobbstationer. Ta bort iron golems och flytta djurfållan.
4. Behåll stadens namn och id, så att kartan och ryktet följer med.

**Valt bort:** att radera chunks och låta världen generera dem på nytt. Terrängen har ändrats sedan världen skapades (`terrain-plan.md`), så det kan bli skarvar.

**Risker:** Oakham, Thornton och Meadowley har stora höjdskillnader bland delarna. Staden behöver terrasser. Att plana ut helt skulle ge stup. Ombytet går inte att ångra, så världen säkerhetskopieras först och det provkörs på en kopia, med servern stoppad innan den riktiga världen rörs.

## Utanför planen (om inget annat sägs)
- Zombie-byar får varken mur, vakter eller borgmästare.
- Städer växer inte och bygger inte själva (det hör till #8).
- Vägar mellan städer ändras inte.

## Stilprover (fas 4)
Byggda 2026-11-30, **väntar på godkännande**. Kod: `village/Medieval.java` (byggplaner) och `village/MedievalSample.java` (`/medievalsample`, plattar till marken, bara för testvärld) på branchen `feat/villages` i `../mm_wt/villages`, inte committat. Bilder i `../mm_wt/villages/run/medievalshots/`. Husen har inga möbler än.

**Önskemål 2026-11-30:** tät medeltidsstad i London-stil. Nästan inget gräs, husen sitter ihop längs gatorna, flera krokiga gator och inte en lång huvudgata. Provstad byggd i `village/MedievalTown.java` (80×72, 116 hus, torg, mur runt, en port). Kvar: kontrollera att alla dörrar går att nå, en andra port, möbler, särskilda byggnader.

**Gjort 2026-11-30:** staden följer marken innanför muren (halva steg som plattor, plant torg, hus på stenfot på egen höjd), tak med kupor, spiror, konsoler, slitna fläckar och nockkam på trätak, butiksskyltar och murgröna. Provet har påhittad kulle/sänka; muren står ännu på plan mark. Sedan: kyrka (torn med klockvåning, spira, glasmålningar, bänkar, altare) mot torget, värdshus på torget, borgmästarhus mot torget, smedjan söker egen plats vid en gata, gångar runt alla torn så att varje dörr nås från porten (självkontroll i `/medievalsample`).

**Önskemål 2026-11-30: alla städer olika.** Varje stad får egen storlek (liten ~50×50, mellan ~80×70, stor 110×100+, för gamla byar efter den gamla byns storlek), egen murform (ibland avlång eller avskuret hörn, 1–2 portar på olika sidor) och eget gatunät slumpat från stadens seed: krokiga huvudgator från portarna till torget, gränder emellan, torg och särskilda byggnader på olika ställen. Provstadens handritade `LANES` ersätts då. Görs när staden blir struktur (fas 5).

**Fas 5, påbörjad 2026-11-30:**
- Husen omgjorda så de inte ser vanilla ut: putsen dominerar, stolpe bara vid husgränsen och mitt på breda hus, kurviga strävor över fönstren, indragna fönster och dörrar, färgade luckor (mörk ek, mangrove, crimson), hörnstenar på tegelhus, butiksdiskar.
- Möbler: varje hus har arbetsblock (vanillas 13 yrkesblock) och kista nere, trappa längs sidoväggen (villagers klättrar inte på stegar) och 1–3 sängar uppe; små hus har sängen nere. Smedjan har en säng i bakrummet, kyrkan ett bryggställ åt prästen. Antal sängar = antal villagers som staden får.
- Layout per seed: storlek liten (~46×51), mellan (~77×75) eller stor (~94×94), porten inte alltid mitt på, 0–1 extra port i söder, väster eller öster. Torget slumpas, kyrkan och borgmästarhuset (och värdshuset om det får plats) får var sin sida av torget. Gatorna läggs som billigaste väg över en brusig kostnadskarta: huvudgator från portarna till torget, gator från muren till torget, gränder tills ingen fri ruta är mer än 9 steg från en gata. Självkontroll: alla dörrar nås från porten.
- `/medievalsample [storlek] [seed]`, `/medievalsample houses` och `/medievalsample cut` (husrad, med framsidan bortskuren för att se möblerna).
- **Strukturen i världen** (`worldgen/MedievalTownStructure`, `mechanical:medieval_town`): vanillas `minecraft:villages` structure set är överskriven så att slätt-, taiga- och snöbyar blir medeltida städer (vikt 3), öken- och savannbyar är kvar som vanilla tills de får egna varianter. Separation 10 chunks (stora städer är ~145 block med marginal). Staden räknas som `#minecraft:village` (kartan, Lands). Platsen ska vara nästan torr (högst 8 % grunt vatten) och ha högst 20–26 blocks höjdskillnad, annars provas en mindre storlek. Marken utanför muren: plan i 6 block, sedan slänt tillbaka till terrängen; stenfot under muren. Träd och växter röjs. En villager per tre sängar (6–30) på torget. `/structure medieval_town x z` och `/medievalsample town` (letar slätt och placerar).
- Gametest `medieval_town`: sex layouter (alla storlekar, plan och kuperad mark) utan branta steg eller avskurna dörrar, kyrka och borgmästare finns, och strukturen kan placeras.
- **Kvar i fas 5:** byta ut de 8 gamla byarna (bara Meadowley är slätt; 4 savann, 3 öken, se frågan nedan), chunkkanter där staket och rutor kan missa grannen i nästa chunk.

## Beslut 2026-11-30 (villagers)
- Vakterna anfaller vid rykte **-40** (samma som stammarna). Under 0: ingen handel och borgmästaren pratar inte.
- Vakter och borgmästare får **villager-utseende** (stor näsa), i en egen villager-modell med fria armar så att de kan hålla svärd och båge.
- Nya yrken med handel: **Bagare, Värdshusvärd** (vanliga), **Örtkvinna, Biodlare** (ovanliga), **Växlare, Guldsmed, Spelman** (sällsynta).
- Arbetare utan handel: **Skogshuggare, Gruvarbetare, Lykttändare, Gatsopare, Budbärare**.
- Affärsskyltar: hängskyltar med yrket ("Baker", "Fletcher" …), värdshusets namn ("The Red Lion" …), "Smithy", "Town Hall". Klart.
- **2026-11-30, "kör på alla faser", inget halvdåligt:** villager-modellen görs om med fria armar så att alla villagers håller sitt yrkes verktyg. Bara handlare handlar; arbetare (skogshuggare, gruvarbetare, lykttändare, gatsopare, budbärare) har ingen handel. Borgmästarens questbelöningar: **stadens vapenrock** (mantel, vakterna hjälper dig i strid nära staden), **borgmästarens häst** (namngiven, bättre fart och hälsa, sadel och täcke), **stadens signetring** (ringplatsen: billigare handel i alla städer, vakterna hälsar). Öken och savann får **egna stadsvarianter** (sandsten/lera; akacia/lera/halmtak). De sju nya yrkena får **egna arbetsblock** med modeller och recept. Arbetarnas varor går till **stadens förråd och handlarnas lager**.
- Ordning: rykte (fas 1) → vakter (fas 2) → borgmästare (fas 3) → yrken och arbetare (fas 7–8).
- **Fas 1 klar (ocommittad, 2026-11-30):** `village/Towns.java`. Varje stad (medeltida stad eller gammal vanilla-by, allt i `#minecraft:village`) är ett folk med id från startchunken och temperament TOWN i `Tribe` (start 0, handel från 0, fientlig vid -40). Bryta stadens block -2 (inte spelarlagda block, växter, grödor eller snö; spelarlagda block i städer sparas i `town_placed`), tömma stadens kistor -10, slå invånare -8, döda -60, tända eld -15. Under 0 vägrar villagers handla. Dåligt rykte +3 per dag upp till 0. Gametest i `medieval_town`. Ej gjort än: advancements, "now entering" med rykte, att kistor räknas bara när något faktiskt tas.
- **Fas 2 påbörjad (ocommittad):** `village/TownGuard` (`mechanical:town_guard`, spawnägg), egen villager-modell med fria armar (`client/village/TownGuardRenderer`), textur från `scripts/gen_town_guard.py` (behöver vanillas villager-texturer ur Minecraft-jaren som argument). Svärd eller båge, 30 hp, patrullerar 48 block runt sin post (portarna och torget), slåss mot monster (bågskyttar även creepers), anfaller spelare vid -40 eller den som slår dem, släpper spelare vars rykte lagats. 3/5/7 vakter per liten/mellan/stor stad. Att slå en vakt ger -8. Järngolemer som villagers kallar fram stoppas i städer (byggda golemer kommer fortfarande). Ej gjort: vakter i de gamla byarna, att vakterna varnar innan de anfaller, att de sover eller byter pass på natten, gametest för vakter.

## Öppna frågor
1. ~~-25/50~~ Besvarat: -40.
2. ~~Gamla byar~~ **Besvarat:** de byts ut mot nya, i medeltida stil.
3. Stämmer förslagen för vad som sänker ryktet, och +3 per dag?
4. ~~Börja med utseendet~~ Besvarat: utseendet först (fas 4–5).
5. Öken- och savannstäder: medeltida stil överallt, eller egna varianter (lera/sandsten, platta tak)? 7 av de 8 gamla byarna i AmandaTest är öken eller savann.
