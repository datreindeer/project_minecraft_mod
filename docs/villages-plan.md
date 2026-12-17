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

## Byta ut gamla byar (kontrollerat 2026-11-30) — STRUKET
**Beslut 2026-11-30:** gamla byar byts inte ut. Bara nygenererade chunkar får de nya städerna; befintliga byar i AmandaTest står kvar som de är (de räknas ändå som städer för ryktet).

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
- **Fas 2 påbörjad (ocommittad):** `village/TownGuard` (`mechanical:town_guard`, spawnägg), egen villager-modell med fria armar (`client/village/TownGuardRenderer`), textur från `scripts/gen_town_guard.py` (behöver vanillas villager-texturer ur Minecraft-jaren som argument). Svärd eller båge, 30 hp, patrullerar 48 block runt sin post (portarna och torget), slåss mot monster (bågskyttar även creepers), anfaller spelare vid -40 eller den som slår dem, släpper spelare vars rykte lagats. 3/5/7 vakter per liten/mellan/stor stad. Att slå en vakt ger -8. Järngolemer som villagers kallar fram stoppas i städer (byggda golemer kommer fortfarande). Vakterna anfaller bara inne i sin egen stad och varnar först ("The guards of X order you out of town!", 10 s nåd, varningen gäller 5 min). Ej gjort: vakter i de gamla byarna, nattpass, gametest för vakter.
- **Fas 3 + 6 (ocommittad):** `village/TownMayor` (`mechanical:town_mayor`, spawnägg) i Town Hall, flyr när han blir slagen, ny borgmästare 3 dagar efter att han dött (`town_mayors`). `village/MayorQuests`: sex uppdrag per stad och spelarstam, +4 rykte vardera: bröd till fattighuset (24 bröd → 2 silver), pilar till vakten (32 → 3 silver), järn till smeden (8 smidesjärn → **Town Tabard**), sten till muren (64 stentegel → 1 guld), hö till stallet (16 höbalar → **Writ of the Mayor's Stable**), gåva till gillet (6 guldtackor, kräver vänskap 30 → **Town Signet**). Samma questskärm som Oak Folk (nu generell), i vinrött och guld. Tabard: mantel i Cloak-platsen, vakter inom 24 block anfaller den som skadar dig och monster du slåss mot. Writ: en tämjd, sadlad häst med rött täcke, 30 hp, snabbare och bättre hoppare. Signet: ring, Hero of the Village i städer (rabatt), vakterna vänder sig och hälsar. Gametest i `medieval_town`.
- **Fas 7 (ocommittad, utan spawn än):** `village/TownWorker` (`mechanical:town_worker`) med rollerna woodcutter (fäller träd utanför muren med TreeFelling, hugger upp stocken, planterar om), miner (trappat stenbrott 7×7×6 utanför muren, ibland kol/järn), lamplighter (tänder lyktorna i skymningen, släcker i gryningen), sweeper (plockar upp föremål, skottar snö), messenger (går ut genom porten och tillbaka). Alla går hem på natten, säger att de inte säljer något. `village/Storehouse`: arbetarna lämnar varor i förrådets kistor; kl. 9 och 15 får handlare med slutsålda varor nytt lager om förrådet kan betala 6 varor.
- **Övrigt:** "now entering" visar ditt rykte med staden. Advancements i Wilderness: Within the Walls, An Audience, In the Mayor's Service, Under the Town's Colours, The Mayor's Charger, Freedom of the Town, Ordered Out.

## Öppna frågor
1. ~~-25/50~~ Besvarat: -40.
2. ~~Gamla byar~~ **Besvarat:** de byts ut mot nya, i medeltida stil.
3. Stämmer förslagen för vad som sänker ryktet, och +3 per dag?
4. ~~Börja med utseendet~~ Besvarat: utseendet först (fas 4–5).
5. Öken- och savannstäder: medeltida stil överallt, eller egna varianter (lera/sandsten, platta tak)? 7 av de 8 gamla byarna i AmandaTest är öken eller savann.


## Läget 2026-11-30 kväll (allt i `../mm_wt/villages`, ocommittat, 268 gametester gröna)
- **Villager-modellen** (client/village/VillagerArmsModel, ArmedVillagerRenderer): fria armar med händer, alla yrken håller sitt verktyg (bonde hacka, fiskare spö, slaktare yxa, smeder hammare/hacka/svärd, pilmakare båge, herde sax, bibliotekarie bok, kartritare karta, präst brygd, garvare läder, murare mejsel, och de nya yrkenas föremål), handelsvaran visas i handen. Vakter, borgmästare och arbetare använder samma modell.
- **Sju nya yrken** (village/TownProfessions, JobSiteBlock, scripts/gen_town_trades.py m.fl.): Bagare (Bread Oven), Värdshusvärd (Ale Keg), Örtkvinna (Herb Table), Biodlare (Apiary Bench), Växlare (Counting Table), Guldsmed (Goldsmith's Bench), Spelman (Music Stand); recept i Iron Age (docs/ages/03-iron-age.md), fem nivåer handel i mynt, egna villager- och zombievillager-texturer. Husen får arbetsblocken efter sällsynthet (vanliga 5, ovanliga 2, sällsynta 1 mot vanillas 4). Advancements Workshops of the Town, Every Craft in Town.
- **Öken- och savannstäder** (Medieval.Style): väljs av biomen i stadens mitt; alla vanilla-byar blir städer. Förrådshus, lyktstolpar längs gatorna, gatupunkter för gatsoparen.
- **Borgmästare, quests, belöningar, arbetare, förråd** enligt ovan; borgmästare och arbetare spawnar i nya städer; egna kläder (scripts/gen_town_folk.py).
- **Kvar:** commit/merge med main (main har gått vidare till v0.251+), versionshöjning, savannfasaderna kan behöva mer färgbalans (för mycket grå akaciabark/orange), ökenkyrkans kupol är trappig.

## Defence and alarm (v0.330.0)

- Guards and Wizards attack monsters, bosses of any class, wild predators that are awake (hyenas, wolves, lions) and anything going for people, or a wild animal going for a player; whatever hurts a person is set on by those within 48 blocks.
- Guards pick again twice a second: the nearest foe, sooner if it is after somebody, later for each guard already on it. Street guards also go for what another guard sees.
- Guards change weapon by distance: blade under 4 blocks, bow (crossbow on the wall) beyond 8. Mushroom Men (they burst) and foes above or below are only shot. While one guard holds a foe up close the others shoot it, and their arrows fly past people.
- A townsperson hurt by a mob raises the alarm: the nearest bell rings for 8 seconds and 4 reserve guards (2 with bows) turn out for 3 minutes. One alarm per town per 3 minutes. Advancement: To Arms!
- Bowmen, crossbowmen (not on the wall walk) and Wizards back away from a foe closer than 7 blocks.

## Planstaden (teststad v0.381.0, 2026-12-07)

Önskemål: städerna var för slumpade. Nu ungefär dubbel yta, en ritad grundplan innanför muren som Capital, slumpade hus, egna block och möbler. Inte fler hus än förut, i stället större hus och fler byggnader som ingen bor i.

- **Byggt:** `MedievalTown.PLANNED` (storlek 3), provas med `/medievalsample 3 <seed>`. 109 x 105, plan mark, tre portar (norr, söder och en sidoport; planen speglas öst–väst efter seed). Huvudgata port till port genom torget, tvärgata från sidoporten, en bakgata på var sida, gränd under muren. Husen (Capitals huskit, `CapitalKit`) står vägg i vägg längs gatorna och torget, aldrig mot murgränden, så varje kvarter har gårdar i mitten (gräs, staket, träd, ved, bärbuskar).
- **Byggnader på ritade tomter:** ny kyrka (`Medieval.parishChurch`: torn, sidoskepp, kor, spira) med kyrkogård, Town Hall, Guild Hall, Inn, saluhall som arkad över huvudgatan (`marketHall`), Watch, Bakery, Stables, smedja, Storehouse, Tithe Barn, Alms House.
- **Torget:** fontän, åtta marknadsstånd och varor ur Capitals gatuset, Capitals stenläggning.
- **Arbetsblock:** bara hushållens egna, prästens brewing stand i kyrkan och smedens tre block i smedjan. Gametestet `medieval_town` underkänner alla andra block som villagers tar som arbetsplats.
- **Folk i teststaden:** borgmästaren i Town Hall, en villager per säng, vakter på post vid portarna, framför Town Hall och vid torgets infarter, armborstskyttar på muren.

### Tre storlekar, i världen (v0.382.0, 2026-12-07)

Beslut: marken plattas till (ingen terrassering), platsen får luta högst 16 block (by 12) och staden möter landskapet med en mjuk slänt. Byarna är fattigare jordbruksbyar utan egen borgmästare och utan viktiga byggnader: de hör till grannstaden.

- **Stor stad** (`PLANNED` = 3, 109 x 105): två ritade planer, var och en även spegelvänd. Plan A som ovan. Plan B: huvudgatan slutar i torget, tvärgatan går port till port längs torgets sydsida, kyrkan står söder om den med kyrkogård runt om och tornet i huvudgatans blickfång.
- **Mindre stad** (`TOWN` = 4, 81 x 77): två planer (speglas): kyrka med kyrkbacke norr om torget, Town Hall, Inn, Watch, Bakery, smedja, Storehouse. Plan A: huvudgata port till port genom torget, bakgata på var sida. Plan B: huvudgatan svänger österut i torget och går ut genom en sidoport, södra änden är en lugn återvändsgata utan port.
- **By** (`VILLAGE` = 5, 73 x 73): två planer (speglas): trampad väg genom en bytomt med brunn och träd, stugor som står var för sig, en gemensam lada, tegar (vete, morötter, potatis, rödbetor) innanför en gärdsgård i stället för mur. Alla hushåll är bönder. Ingen borgmästare, inget förråd, inga vakter utom en väktare, ingen trollkarl.
- **Världsgenerering** (`MedievalTownStructure`): rutnätet (48 chunkar) ger en stor stad per grupp om fyra rutor och i var tredje annan ruta en mindre stad. Byarna ligger i ett eget, tätare rutnät (`medieval_villages`) och byggs bara 150–256 block från en stad som verkligen står där, två–tre per stad. Byn bär stadens namn, vapen, rykte och mark (`Towns.seat`). Vägnätet når byarna med stigar, inte landsvägar.
- **Öken och savann:** samma ritade gator, torg och portar, men husen och kyrka, borgmästarhus, värdshus, förråd och smedja byggs i klimatets egen stil (de gamla byggarna). Övriga publika byggnader finns bara i den tempererade staden.
- **`/town rebuild`** (gamemaster): river staden eller byn man står i och bygger den efter de nya planerna (gammal stor → stor stad, mellan → mindre stad, liten → by under gruppens stad). Huvudporten, namnet och spelarnas rykte ligger kvar, folket byts ut. Vägar som redan ritats mot gamla sidoportar ändras inte.
- **Döda bybor ersätts:** när en villager med säng i en stad eller by dör flyttar en ny in i samma säng (och till samma arbetsblock) inom en vecka (`Households.Vacant`), när någon är i närheten.
- **Byn är fredad** (`Towns.protectedLand`): innanför gärdsgården kan spelare (utom i creative) inte bryta block, bygga, trampa ner åkrar eller använda föremål på marken (hink, hacka, eldstål); dörrar och kistor fungerar som vanligt. Byns djur i hagen (`Towns.BEAST`) kan inte ledas bort, klippas, mjölkas, matas, skadas eller lastas i båt.
- **Trappor och inredning:** varje kithus i en stad har trappa till alla våningar (`CapitalKit.stairs`, Capital själv är oförändrad), sängarna står på övervåningen, bottenvåningen har eldstad, bord och arbetsblock. Town Hall, Guild Hall, Inn, Watch, Stables, Storehouse, Tithe Barn, Bakery och Alms House har egen inredning (`Medieval.townHall` m.fl.). Testet går varje säng till fots från gatan. Vinden nås inte.
- **Borgmästaren** håller sig inne: högst tre steg från platsen innanför dörren (`TownMayor.REACH`).
- **Kvar:** gatlyktor är vanilla (lykttändaren byter block), öken- och savannstäderna saknar Guild Hall, saluhall, Watch, Stables, Tithe Barn, Bakery och Alms House, vakter och borgmästare ersätts inte när de dör, hagar med djur i byarna.

## Gamla världar: riva och bygga nytt (v0.383.0)

- `/town clear` tar bort alla gamla städer (storlekarna före de ritade planerna) i utforskat land: folk, djur, allt byggt och stadens plats i världens register. Marken lämnas som den låg före staden, kal. `/town clear all` tar även de nya.
- `/town generate` bygger de städer och byar som världsgenereringen skulle bygga i dag, i land som redan är genererat (där bygger världen inget själv längre). Samma regler som i ny mark: storlek efter rutnätet, plan torr mark, byar bara intill en stad. Stående städer lämnas i fred. Något byggt i vägen stoppar bara bygget där spelare har vistats (minst 20 minuter sammanlagt i chunken), eftersom världens egna läger, ben och ruiner inte går att skilja från spelares byggen; de platserna räknas upp i svaret.
- `/town rebuild` finns kvar för att bygga om en enskild stad där den står.
- Båda arbetar en stad i taget över flera tick och säger till när de är klara. Vilka städer som finns kommer från `Landmarks` (varje stad vars mitt har laddats), utforskat land från världens regionfiler.

## Förslag: forkarl mellan by och stad (inte byggt)

Idé från 2026-12-07: en bybo med häst och Cart som kör mellan byn och stadens Storehouse.

- **Vem:** en ny `TownWorker.Role.CARTER` (sist i listan, rollerna sparas efter ordning), en per by, med hem i ladan.
- **Dagen:** lastar vid ladan på morgonen, kör stigen till stadens port och Storehouse, står där mitt på dagen, är hemma före kvällen.
- **Häst och Cart:** samma koppling som handelskaravanerna (`Caravans.animal`, `CartEntity.hitchCaravan`, `CaravanGoal`).
- **Vägen:** 150–256 block är längre än vanlig stigfinning klarar. Han går i etapper längs stigen som `RoadNetwork` redan drar till byn. Är bitarna inte laddade flyttas han dit klockan säger att han ska vara.
- **Skydd:** häst och Cart räknas som byns djur (`Towns.BEAST`), så de kan inte tas.
- **Öppet:** ska han sälja eller köpa något av spelaren, eller bara synas? NPC-stigfinning sköts av en annan session, så det här bör byggas där eller efter att den är klar.
