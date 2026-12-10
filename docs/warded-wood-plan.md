# The Warded Wood och The Old Ward

Plan beslutad 2026-12-10. Spawnskogen får en 1000 år gammal rasad stenmur runt hela sig, och världen och platserna får fasta namn.

## Namn (beslutade)

| Vad | Namn |
|---|---|
| Världen | **Ealdmark** |
| Spawnskogen (Deciduous Forest runt spawn) | **The Warded Wood** |
| Huvudstaden | **Kingsreach** |
| Muren | **The Old Ward** |

- Namnen är fasta och lika i alla världar. `SpawnMonument.nameFor(seed)` och `NAME_HEADS`/`NAME_TAILS` tas bort.
  `worldName()` returnerar alltid "Ealdmark", även i gamla världar som har ett slumpat namn sparat (`Data.name` ignoreras).
- Namnen ligger i lang-filen (`place.mechanical.ealdmark` osv.) så att de går att översätta och återanvända.

## Loren i korthet

För tusen år sedan byggde Ealdmarks gamla kungar The Old Ward runt den heliga skogen för att hålla monstren ute. Den höll i
århundraden. För ungefär tvåhundra år sedan föll den: ingen vaktade den längre, stenarna rasade och monstren tog sig in genom
hålen. Lite av murens gamla kraft finns ändå kvar i marken, och därför är det färre monster innanför än utanför (§6).
**Eldrin berättar historien** (§5). Spawn Spirit nämner bara muren i förbigående. Kopplingen till The World Eater lämnas
öppen tills vidare.

## 1. Murens linje (`worldgen/WardLine`)

Spawnskogen finns tack vare region engine (`region-engine-plan.md` §5): klimatet tvingas mot Deciduous Forest inom cirka
1 500 block från 0,0. Skogens kant är därför ungefär en ring, men den är taggig.

- **Allt räknas från världens seed**, på samma sätt som `RoadNetwork`. Linjen kan räknas ut på vilken worldgen-tråd som helst
  och sparas i minnet en gång per seed. Inget SavedData behövs.
- **Sätt att räkna:** skicka 256 strålar ut från 0,0. Längs varje stråle samplas ytbiomen (från `RandomState`/klimatet,
  utan att några chunkar laddas) var 16:e block, ut till högst 3 000 block. Murens radie på den strålen blir det första
  avståndet där skogen tar slut under minst 48 block i rad, minus 24 block. Muren hamnar alltså lite innanför kanten, och
  små gläntor och utbuktningar räknas inte som kanten.
- **Utjämning:** radierna jämnas ut runt hela ringen (glidande median och sedan medelvärde, cirka 9 strålar brett). Ingen
  radie får ändras mer än 3 % mot grannen. Då blir muren långa lugna bågar och inte ett sicksackmönster.
- **Det blir en polygon** med 256 hörn. Den ger två frågor: `inside(x, z)` och `distance(x, z)`, avstånd till muren med tecken.
- **Reserv:** hittas ingen kant (all skog ut till 3 000 block) får strålen grannarnas radie. Om fler än 25 % av strålarna
  saknar kant byggs ingen mur alls, och det loggas.

## 2. Hur muren ser ut (`worldgen/OldWard`, feature i chunkens dekorationssteg)

Muren byggs chunk för chunk. Varje chunk bygger bara den del av muren som går genom den, och det bestäms av linjen och
seeden. Det ger inga skarvar mellan chunkar.

- **Profil när muren är hel:** 2–3 block tjock och 4–6 block hög, med en krön av kanttegel där den står kvar högst.
  Grunden går 2 block ned i marken så att den inte svävar i backar.
- **Material:** blandad Stone Bricks, Mossy Stone Bricks, Cracked Stone Bricks, Cobblestone och Mossy Cobblestone.
  Andelen mossa ökar där det är fuktigare och mer skuggigt. Finns det en mod-sten från `world-materials-plan.md` som
  passar bättre för den här biomen används den. Behövs egna ruinblock görs de (`custom-blocks-allowed.md`).
- **Förfall längs muren** styrs av mjukt brus på en meters skala och ändras i sträckor på 10–60 block:
  - **Står kvar (cirka 35 %):** full höjd, med hackig överkant.
  - **Halvt rasad (cirka 35 %):** 1–3 block hög, med stenar och slab-block i en ras-sluttning på utsidan.
  - **Bara grund (cirka 20 %):** grunden syns i marknivå, ibland med en ensam sten.
  - **Helt borta (cirka 10 %):** bara gräs och kanske en sten i gräset.
- **Ras:** utanför och innanför halvt rasade sträckor ligger nedfallna stenar 2–6 block ut, som Cobblestone, Mossy Cobblestone,
  slab-block och trappsteg som ligger fel. Några sjunker ned i marken.
- **Naturen har tagit över:** vines på den sida som ligger mest i skugga, mossmattor, ormbunkar och gräs vid foten. Ibland
  står ett träd mitt i muren och har brutit sönder den, med rötter över stenen. Träden i skogen tas inte bort, utan muren
  läggs runt stammar som redan står där.
- **Vakttorn:** cirka var 300:e–500:e block står ett rasat vakttorn på muren, rund eller fyrkantig, med 1–3 våningar kvar.
  Inuti ligger skräp och kanske en kista med lite gammalt (`loot-format-26.md`), till exempel rostig järnskrot och mynt.
- **Mark och vatten:**
  - **Brant mark:** muren följer marken i trappsteg. Över cirka 45° lutning går den bara i bitar.
  - **Floder:** muren slutar vid strandkanten på båda sidor. Över breda floder står kvar en rasad vattenport, med två
    pelare och en bruten båge.
  - **Sjöar och hav:** ingen mur under vatten. Den börjar igen på andra sidan.
- **Saker som inte får krocka:** byar, städer, Tribe Villages, Ancient Oaks och andra strukturer behåller sin plats. Muren
  ger plats åt dem: den hoppar över och lämnar en "bara grund"-sträcka i ett strukturavstånd plus 8 block.

## 3. Portar där vägarna går ut (`worldgen/WardGates`)

- **Var vägarna korsar muren:** `RoadNetwork` har alla vägar från seeden. Vägarnas linjer skärs mot murens polygon och ger
  en lista med korsningar, som också sparas i minnet en gång per seed.
- **Huvudväg →** **portbyggnad**: två kraftiga pelare eller torn och en bred båge i samma stil som broarna
  (`stone-bridges.md`). Bågen kan vara rasad, hel eller halv, och det bestäms av seeden. Inga portdörrar finns kvar, bara
  rostiga gångjärn. Vägen fortsätter som trampad mark (`natural-roads.md`) och lämnar 1 block till på varje sida fritt från
  mur.
- **Stig (trail) →** **ett hål** i muren, 3–4 block brett, med ras på båda sidor som om någon har tagit sig igenom.
- Vid varje portbyggnad står en **milstolpe** med en sliten inskription som går att läsa: "The Warded Wood" på insidan
  och "Ealdmark" på utsidan. En skylt finns redan (`signposts.md`), och den återanvänds om stilen passar.
- Muren byggs aldrig på vägen. Vägen vinner alltid.

## 4. Platsnamn när man går in och ut (`people/PlaceTitles`)

- Varje sekund kollas varje spelare på servern mot platser i ett litet register. Varje plats har namn, en `inside`-fråga och
  en marginal:
  - **The Warded Wood:** `WardLine.distance` med 12 blocks marginal. Utanför räknas när avståndet är större än +12, innanför
    när det är mindre än −12, och däremellan ändras ingenting. Då blinkar texten inte när man går längs muren.
  - **Kingsreach:** `CapitalRing.FULL_RADIUS` runt `CapitalSite`, med samma marginal.
- **När status ändras** skickas en titel till spelaren, i stil med vanillas `/title` men lugnare:
  - Liten text överst, "You are now leaving", och stor text under, "The Warded Wood". In och ut tonar 1 s, och texten står 3 s.
  - In: "You are now entering" / "Kingsreach".
- Status sparas per spelare (en attachment), så att det inte står "entering" efter varje inloggning.
- Gamla världar utan mur får ändå texten för The Warded Wood, eftersom linjen räknas från seeden. Det är okej.
- Senare kan fler platser läggas till i registret, som Scorched Barrens, Riften och huvudstadens stadsdelar. Inget av det
  byggs nu.

## 5. Text och quests

- **Spawn Spirit:** "Welcome to Ealdmark." Välkomsttexten nämner skogen och muren, till exempel: "Within the Old Ward the
  Warded Wood still sleeps. Beyond it, Ealdmark is wide and not kind." Den slutliga texten skrivs i fasen.
- **Huvudstaden:** alla 60 "the Capital" i `en_us.json` gås igenom. Där det låter naturligt byts det mot "Kingsreach", i
  repliker, quests och skyltar. Kortet "the Capital" får stå kvar där det är talspråk ("Head to the capital").
  `main-quest-plan.md` och `capital-plan.md` uppdateras med namnet.
- **Eldrin** berättar om muren i sin berättelse, med en eller två nya `tale`-repliker mellan tale.1 och tale.2. Där säger
  han: kungarna byggde muren mot monstren, den föll för ungefär tvåhundra år sedan när ingen längre vaktade den, och nu
  kommer de in. "That is why the nights are louder than they were." Repliken passar ihop med att det är färre monster
  innanför, eftersom han kan säga att lite av muren fortfarande håller.

### Röster (`scripts/gen_voices.py`, ElevenLabs, kostar tecken)
Ändrade repliker behöver nya klipp. Ta bort de gamla .ogg-filerna och kör skriptet för just de nycklarna:
- **Spawn Spirit:** `spawn_spirit.welcome`, och `spawn_intro.body_1`. Världens namn är nu fast, så meningen med namnet kan
  också läsas upp. Ta bort `split(" This land")` och kommentaren "differ per world" i skriptet.
- **Eldrin:** de nya `tale`-replikerna, plus `tale.4` och `again` om "the Capital" blir "Kingsreach".
- **Kingsreach i andra repliker med röst:** `capital_guard_captain.closed`, `quest.wizard.guild.story` och
  `talk.wizard.quest.fee`. Om texten ändras ska klippen göras om. Annars kan man låta texten stå kvar.
- Inga andra NPC:er behöver nya röster för den här planen.

## 6. Färre monster innanför muren (`people/WardCalm`)

- Varje gång ett fientligt monster ska spawna naturligt (`FinalizeSpawnEvent` med `NATURAL`/`CHUNK_GENERATION`) och står
  innanför linjen (`WardLine.inside`) stoppas en del av dem:
  - **Mitt i skogen** (mer än 400 block innanför muren): 70 % stoppas.
  - **Närmare muren:** andelen sjunker jämnt ned till 30 % vid muren. Monstren "läcker in" vid hålen, precis som Eldrin säger.
  - **Utanför:** som vanligt.
- Spawners, Blood Moon, quests, Riften och monster som kommer från strukturer räknas inte och spawnar som vanligt.
  Folklore-monster i underjorden spawnar också som vanligt, eftersom muren bara skyddar ytan (y över havsnivå − 10).
- Spelaren märker det som "lugnare nätter i skogen", och ingen text förklarar det. Det är Eldrins berättelse som förklarar.
- Gametest: 1 000 spawnförsök mitt i, nära muren och utanför. Andelen som stoppas ska ligga inom ±5 %.

## 7. Advancements (`advancements-for-everything.md`)

Stone Age-fliken:
- **Beyond the Old Ward:** lämna The Warded Wood för första gången.
- **The Watch That Failed:** stå i ett rasat vakttorn.
- **All Roads Lead to Kingsreach:** gå in i Kingsreach. Om en advancement för att nå huvudstaden redan finns döps den om
  och läggs inte till som en ny.

## Faser (uppdaterade)

1. **Namn och text:** fasta namn, Spawn Spirit, Eldrins berättelse om muren, lang-nycklar, "the Capital" → Kingsreach, och
   dokumenten. Därefter nya röster för de ändrade replikerna (§5).
2. **WardLine:** polygon från seeden, och en karta i `BiomeMap` (rad 5 `ward`) som ritar muren ovanpå biomkartan för några
   seeds. Gametest: linjen ligger i Deciduous Forest, är sluten och har sin radie inom 500–3 000 block.
3. **PlaceTitles + WardCalm:** titlar för The Warded Wood och Kingsreach, och färre monster innanför. Gametest för båda.
4. **OldWard-prototyp:** en handbyggd sträcka på cirka 60 block med alla fyra förfallsgrader, ett vakttorn och en port.
   Bilder skickas till användaren innan den genereras (`quality-bar.md`).
5. **OldWard i worldgen:** muren chunk för chunk, med ras, natur, floder och strukturer som får plats.
6. **WardGates:** korsningar med vägarna, portbyggnader, hål och milstolpar.
7. **Advancements, registry och dokument:** `registry.html`, `progression.json`, `docs/ages/stone.md` och news.txt.
8. **Kontroll:** fyra seeds flygs runt hela muren med korta bilder av portar, floder och vakttorn
   (`short-visual-tests.md`). Ett gametest och sedan push.

## Öppna frågor

- Om muren kan lagas senare, så att man kan bygga upp en bit och få ännu lugnare runt den, blir det ett eget projekt.

## Status (worktree `mm_wt/ward`, branch `feat/warded-wood`)

Byggt: §1 WardLine, §2 OldWard, §3 WardGates, §4 PlaceTitles, §6 WardCalm och §7 advancements. §5 (namn, text och röster)
görs i en annan worktree.

- **`worldgen/WardLine`**: 256 strålar från 0,0, råa ytbiomen (klimatet vid djup 0, inga chunkar) var 16:e block ut till
  3 000. Kanten är där Deciduous Forest har tagit slut i 48 block, minus 24. Sedan median och medelvärde över 9 strålar,
  högst 3 % skillnad mot grannen (den högre sänks alltid) och till sist `pullIn`: hörn och mittpunkter som ändå hamnat
  utanför skogen (eller har öppen mark 8 block utanför) dras in 16 block åt gången tills hela ringen står i skogen.
  `inside`, `distance` (med tecken, negativ innanför), `nearest` (båglängd och riktning), `towers()` (båglängder var
  300–500 block). Räknas en gång per seed, parallellt, på första tråd som frågar; `ready()` väntar aldrig (för
  serverns tick). Tar 5–80 ms när regionerna redan finns (vilket de gör: världsstarten bygger dem).
- **`worldgen/WardGates`**: vägarnas linjer från `RoadNetwork` skärs mot ringen (per väg, sparas). Korsningar närmare än 24
  block slås ihop (huvudvägen vinner). En korsning på en bro får ingen portbyggnad.
- **`worldgen/OldWard`** (feature `mechanical:old_ward`, biome modifier `ward.json` i `surface_structures`, alltså
  före träden): sträckor på 10–60 block med förfall (står kvar 35 %, halvt rasad 35 %, grund 20 %, borta 10 %), högre
  sträckor rasar ned mot lägre, 2–3 block tjock, grund 2 block ned, krön av slabs, ras, mossa, vines på norrsidan,
  ormbunkar vid foten. Ingen mur på vägar (`Trails.cover`, vägen ritas senare men muren läser dess planerade kolumner),
  i vatten eller inom 8 block från en chunk med ytstruktur (då bara grund), inte heller vid huvudstaden eller
  Fisherman's Landing. Vakttorn (runda eller fyrkantiga, 1–3 våningar, dörr mot skogen, kista `chests/old_ward_tower` i
  60 %). Stigar får ett hål med ras. Allt i en kolumn följer av seeden, linjen och kolumnens egen mark, så det blir inga
  skarvar.
- **Träden och muren**: muren byggs före skogen, så träden växer runt den, aldrig på den (stenen bär inga plantor).
  Placeringsfiltret `mechanical:ward_verge` (`OldWard.Verge`, på skogarnas `*_trees` i `gen_biomes.py`) håller en sliten
  remsa längs muren: inga träd inom 2 block från linjen, färre ut till 5. Ungefär var 240:e murkolumn i linjens mitt
  har ett träd (bok, lind, ask) som vuxit upp genom muren, satt av muren själv.
- **Portbyggnader**: två pelare 5 långa och 4 breda, en segmentbåge över vägen som på stenbroarna (halv ellips, trappor
  och slabs under, en ring av huggen sten, Chiseled Stone Bricks som slutsten, en kragsten där bågen börjar). Hel (60 %)
  eller bruten: ena halvan har fallit, den pelaren står bara strax över bågfoten och stenarna ligger i en hög vid dess
  fot med slutstenen överst. Muren går upp i full höjd in i pelarna och rasar ned till sträckans egen höjd. Gångjärn av
  Iron Chain och milstolpe med skyltar.
- **`people/PlaceTitles`** + **`client/PlaceTitleOverlay`**: varje sekund, marginal 12, status i attachment
  `places_inside` (första kollen sparar bara). Platser: The Warded Wood och Kingsreach (`CapitalSite.distance`).
- **`people/WardCalm`**: `FinalizeSpawnEvent` med `NATURAL`/`CHUNK_GENERATION`, 70 % → 30 %, bara ytan och inte under
  Blood Moon.
- **Advancements** (Stone Age-fliken, `gen_advancements.py`): Beyond the Old Ward, The Watch That Failed, All Roads Lead
  to Kingsreach (det fanns ingen för att nå huvudstaden förut; The Gates Are Shut är för vakten vid porten).
- **Data**: `scripts/gen_warded_wood.py` (feature, placed feature, biome modifier, loot table och lang-nycklarna
  `place.mechanical.*`, `gui.mechanical.place.*`). Kedjan: efter `gen_trails`, före `gen_loot_format` och `gen_advancements`.
- **Test**: `worldgen/WardTest` (`ward_line`, `ward_titles`, `ward_calm`). Kartor: `BiomeMap` läge `ward`
  (`docs/maps/ward/`). Bilder: `worldgen/WardShots` (`docs/shots/ward/`).
- **Inte byggt:** vattenport med pelare och bruten båge över breda floder (muren slutar bara vid stranden), mod-sten per
  biom, och att muren tar hänsyn till fuktighet i mossan.
