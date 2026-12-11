# The Wardens' Clearing

En ny biome som ligger som en ring utanför The Old Ward, i alla nya världar. Den är torr och kal och har inga träd. Bygger på
`warded-wood-plan.md`. Beslut tagna med användaren 2026-12-10.

## Lore

När Ealdmarks gamla kungar byggde The Old Ward lät de också hugga ned skogen en pil-längd ut från muren. Väktarna i tornen
skulle se allt som kom innan det hann fram. I nästan åttahundra år höll **Wardens** marken kal: de högg varje planta och brände
varje snår, och där de gick sin runda trampades marken hård.

Muren föll för ungefär tvåhundra år sedan och ingen har hållit marken ren sedan dess, men skogen har aldrig kommit tillbaka.
Gräset är torrt, jorden sprucken och stubbarna från den sista avverkningen står kvar. Folk säger att murens kraft inte kom ur
ingenting. **Den drack ur landet utanför.** Det som håller Warded Wood lite lugnare än i dag (WardCalm) tar fortfarande livet
ur marken på andra sidan. Därför växer ingenting här, inte ens med bone meal.

Ingen vet om det är sant. **Byns äldste** (§9) säger det som ett rykte, och kopplingen till The World Eater lämnas öppen.

## Beslut

| Fråga | Beslut |
|---|---|
| Namn | **The Wardens' Clearing**, id `mechanical:wardens_clearing` |
| Bredd | Varierar från cirka 80 till 130 block, med noise längs ringen. Aldrig en passarcirkel. |
| Stigar | Stigarna från murens portar fortsätter genom ringen som trampad mark och följer terrängen, enligt `natural-roads`. |
| Monster | Lika många som utanför muren. Ringen räknas inte in i WardCalm. |
| Plantor | Saplings växer inte alls i ringen, inte heller med bone meal. |
| Karta och titel | Namnet visas på kartan och som platstitel när man går in i ringen. |
| Omfång | Allt nedan, i faser och med en prototyp som visas först. |

## 1. Biomen (`worldgen/WardensClearing`)

- **Placering:** samma mixin som Scorched Barrens (`MultiNoiseBiomeSourceMixin`). Rå ytbiome → Wardens' Clearing där
  `0 < WardLine.distance(x, z) ≤ width(x, z)`. `width` blir 80–130 block från en mjuk 1D-noise längs ringens båglängd
  (`nearest(...)` ger `along`), plus lite 2D-noise så att kanten blir ojämn.
- **Undantag:** ocean, river, beach och frozen river ändras inte, så att floder och kuster behålls. Inte heller Scorched Barrens
  eller Kingsreach (eller vad som nu står i vägen).
- **Seed:** WardLine räknas ut från den råa biomen (`source.getNoiseBiome(TargetPoint)`). Den går inte genom mixinen, så det
  blir ingen cirkel. Mixinen känner inte till seeden: WardLine nås via samplerns/källans seed (en karta från
  `MultiNoiseBiomeSource` och `Climate.Sampler` till en WardLine). Utanför `WardLine.MAX + 130` görs ingen uppslagning alls,
  så det kostar ingenting i resten av världen.
- **Väntan:** den första chunken inom ringens räckvidd väntar på att WardLine blir klar. Det sker en gång per seed. Tiden mäts
  och loggas.
- **Terräng:** bara biomen ändras. Höjder och form kommer från noise som förut.
- **Biomens JSON:** torr olivgul gräsfärg och lövfärg, dämpad himmel och dimma, inga trädfeatures. Spawns: kaniner och
  kråkor (fåglar från `Birds`) och vanliga ytmonster. Ambient-ljud: vind i torrt gräs, inga sjungande fåglar.
- **Klimat** (`blocks-react-to-climate`): grönare gräs på våren, halmgult på sommaren, grått på hösten, frost på bar mark på
  vintern. Följer de befintliga reglerna för säsongstint.

## 2. Ytan och floran

- **Ytregel:** grass block med fläckar av coarse dirt och sprucken, uttorkad jord. Torrare och mer bar närmast muren, där
  väktarna gick.
- **Vegetation:** glest. Short Dry Grass, Tall Dry Grass i fläckar (från idé 2, the Ashen Steppe), Heather (finns), Dead Bush,
  lite Short Grass. Tistlar om ett nytt block behövs. Användaren vill ha *lite grönt*, inte öken.
- **Stenblock:** lavklädda stenblock av den lokala stenen, glest.

## 3. Lorefeatures (feature, efter ytan)

- **Hewn Stumps:** glest utspridda stubbar av lövträdsarter (oak, beech, ash, linden) med vittrade **yxhugg**. Det blir ett nytt
  block eller en variant med egen textur, efter `quality-bar`. Ett fåtal har **klomärken** på sidan som vetter mot muren
  (monstren kom den här vägen).
- **Wardens' Cairns:** låga, delvis rasade stenrösen med jämna mellanrum längs ringen (cirka var 150–250 block), en bit utanför
  muren. Gamla gränsmärken. Räknas från seeden, som tornen (`WardLine.towers`).
- **Kråkor** på stubbar och rösen.

## 4. Plantor som inte växer

- En sapling som står i Wardens' Clearing växer aldrig: varken random tick eller bone meal. Bone meal förbrukas inte och ger en
  liten grå partikel och ett torrt ljud, så att spelaren förstår.
- Gäller saplings från mod och vanilla (tag `minecraft:saplings` + modens egna). Grödor och gräs påverkas inte.
- Advancement när man försöker: *"Nothing Takes Root"*.

## 5. Platstitel och karta

- **Titel:** en ny `Place("wardens_clearing", ...)` i `PlaceTitles`. Avståndet blir `max(-d, d - width)` med `d =
  WardLine.distance`, alltså negativt inne i ringen. Går man från skogen ut genom porten visas först *leaving the Warded Wood*
  och sedan *entering The Wardens' Clearing*.
- **Karta:** biomens färg syns i `MapScreen` som en ring. Namnet skrivs på 4–6 ställen längs ringen, som `map.Areas` gör med
  namngivna områden. Det visas när spelarens tribe har varit där.
- **Advancement** när man går in: *"The Wardens' Clearing"* i Stone Age-fliken.

## 6. Väktarnas spår (sällsynt)

- **Warden's Post:** rester av en vaktpost, några block stora: en stenring runt en gammal eldplats, en rostig lykta och ett
  avbrutet spjut som sticker upp ur marken. Mycket sällsynt, ungefär 4–8 längs hela ringen.
- **Suspicious Coarse Dirt:** att borsta fram, glest i ringen. Loot: gamla pilspetsar, rostiga spännen, bitar av spjut och
  ibland ett **Warden's Badge**. Märket gör ingenting än. En senare quest kan fråga efter det.
- Advancement: *"Badge of the Last Watch"* när man hittar ett märke.

## 7. The Last Wardens' Barrow

- **En enda gravkulle** i varje värld, någonstans i ringen, räknad från seeden. En låg gräsbevuxen kulle med en stenportal, en
  liten gravkammare och en inskription om de sista väktarna, som stannade när ingen kom och avlöste dem.
- Lite loot, och kanske märken. Ingen boss.
- **Op-kommando** för att återskapa den i gamla världar (`structure-regen-command`), till exempel `/wardens barrow`.
- Advancement: *"They Kept the Watch"*.

## 8. Text

- **Byns äldste** (§9), inte Eldrin: *"Beyond the Ward the old kings cut the forest back, so the watch could see what came. It
  never grew again. Some say the Ward drinks from the land outside it, to keep the inside quiet. I say the wardens salted it.
  Nobody knows."* Plus en röstklipp, som de andra.
- **Inskription** på gravkullen, och tooltip för Warden's Badge.
- `place.mechanical.wardens_clearing`, `biome.mechanical.wardens_clearing`.

## 9. Lindholt, byn i Warded Wood

Önskemål från användaren 2026-12-10. Claudes förslag godkändes samma dag ("kör på dina förslag").

- **Namn: Lindholt** ("lindskogen"). `place.mechanical.lindholt`.
- **Finns alltid** i varje ny värld, inne i Warded Wood. Bara en. **Läge:** 500–1 000 block från spawn, minst 200 block innanför
  muren, på ganska plan mark nära vatten, långt från Eldrins hus. Räknas från seeden.
- **4–5 familjer**, var och en i sitt eget hus, i en liten by med egna NPC:er (ingen tribesfolk, ingen vanilla villager).
- **Husen har en egen äldre stil:** låga timmerhus med torvtak, rökhål och hudar på tork. De ska se ut som ett folk som har bott
  här i generationer, inte som en stam som slagit läger. Prototyp visas först (`quality-bar`, `custom-furniture`).
- **Jägare och samlare:** inga farm animals och inga crops. Männen går ut och jagar som tribes gör (samma jakt som
  `HuntingBand`/tribesfolk). Kvinnorna samlar bär, svamp och örter i skogen runt byn, och barnen leker mellan husen.
- **Handel:** en eller två av dem säljer eller byter kött, hudar och örter mot mynt (`coins-and-caravans`).
- **Ledaren, Old Aldric,** är en gammal man som rör sig runt i byn. Han berättar **hela** sagan om The Old Ward
  (`tale.ward.0/1` flyttas från Eldrin) och om The Wardens' Clearing (§8). Eldrin säger i stället ungefär *"Ask old Aldric in
  Lindholt, he knows it better than I."*
- **Byns mark syns på kartan** (som `TRIBE_VILLAGE`-mark i `MapMarks`, med byns namn). **Inga monster spawnar** inom marken
  (som `CapitalNoMonsters` och Eldrins hus).
- **NPC:erna kan dö.** Monster ser dem som mål (`MonstersHuntPeople`), och de kan dö på andra sätt. **Några dagar senare
  respawnar** den som dött: efter 3 dagar, vid gryningen i sitt eget hus. Det gäller också Aldric. Bygger på samma sätt som
  `Wizards.Seat`/`TownMayor.Seat`, som redan ersätter döda NPC:er efter 3 dagar.
- **Om spelaren dödar någon** blir byn sorgsen, inte fientlig: ingen handel och inga sagor från den familjen tills den döda har
  kommit tillbaka. NPC:erna säger något kort och sorgset. *(Claudes val, frågan lämnades öppen.)*
- **Op-kommando** för att bygga byn i gamla världar (`structure-regen-command`).
- **Advancements:** hitta byn, höra hela sagan.

**Byggt 2026-12-10 (feat/lindholt):** `worldgen/Lindholt`, `people/LindholtFolk`, `people/LindholtLife`, `people/Aldric`,
inredning `castle_lindholt_*`, texter i `scripts/gen_lindholt.py`, röster i gen_voices. Byggs när Spawn Monument byggs;
gamla världar: `/structure lindholt`. Advancements `stone_age/lindholt` och `stone_age/aldric_saga`. Hook för main quest:
`Aldric.CURSE_TOLD` (lyssnare anropas när en spelare har hört förbannelsen) och `Aldric.heardCurse(player)`. Byborna har en
egen enkel AI (`LindholtLife`), inte tribesfolkens mål; jakten återanvänder `Tribesperson.isPrey`. Gametests: `lindholt_*`.

**Runda 2 (2026-12-10, efter användarens granskning):** husen byggdes om med mer detalj (knutar, tjockt torvtak med ojämn
kant och uppböjd nock, gavlar av wattle and daub, öppet rökhål, sovbänkar med fällar, vävstol, arbetsbänk, verktyg och båge
på väggen, hängande kött, olika storlek och riktning, skjul på två hus). Varje husplats graderas in i terrängen (skärning
och gräsklädd fyllning som sluttar ut, stensyll), så inget hus står på en bar jordkub. Aldric fick en egen röst
(ElevenLabs Cornelius), skild från Oak Keeper och Eldrin.

**Runda 3 (2026-12-10):** taket blev egna block (Sod Roof, Sod Roof over a Gable, Sod Ridge): tjock torv på bräder och
takstolar, tuvor och blommor, trasig takfot, rundad kam utan bar jord. Inne: sluttande brädtak, åsar som kött och örter
hänger från, flata hällar runt härden och en gryta på trefot, fler och färggladare fällar, hyllor, kista, pallar, ved vid
dörren. `/structure lindholt <x z>` och `update` river nu den gamla byn (block och bybor) innan de bygger; testet
`lindholt_village` bygger om på plats och flyttar byn och kontrollerar att det aldrig blir två.

## 10. The Ward's Curse och Warden's Lantern

Beslutat med användaren 2026-12-10. Det markerade *(förslag)* är Claudes.

**Byggt 2026-12-10 (feat/ward-curse):** allt nedan utom Aldric-steget i main quest (byggs i feat/lindholt; kroken är
`WardCurse.toldByAldric` och en TODO i `gen_advancements.py`). Kod: `people/WardCurse.java` (förbannelsen, marginal 12,
djup 16, 20 s i mörkret räcker också, svart på 2,5 s), `people/WardensLantern.java`, `people/WardensCoffer.java`,
`client/WardCurseClient.java` (mörker, ansikten och händer, viskningar, dämpat ljud, gungande blick, ögonlocken),
`client/WornLanternModel.java`, `worldgen/WardLine.home` (närmaste port, på vägen minst 9 block in), coffers i
`worldgen/OldWard` (torn och portbyggnader). Texturer, modeller, loot och text: `scripts/gen_ward_curse.py`. Tester:
`ward_curse_*` och `ward_home`. Avvikelser: lyktan räknas bara i Charm-platsen eller i handen (inte i packningen);
creative och spectator är fria; en vagn bakom hästen följer inte med tillbaka. Wizards teleport till Kingsreach finns
inte än; kravet sitter på Wizards hem-teleport (och `WardCurse.mayGoTo` för senare teleporter).

**Nivåkrav (tillagt 2026-12-10):** Spawn Spirit tänder lyktan först vid **total nivå 100** (`WardensLantern.LIGHT_LEVEL`,
samma som Jack of All Trades; en ny spelare har 21). Under det säger hon vänligt att ljuset behöver mer liv levt i skogen,
hur långt man kommit ("I feel 34 of that life in you; it asks for 100") och vad som bygger erfarenhet (alla skills räknas).
Man kan alltså inte rusa ut: man måste ha levt i The Warded Wood en tid. Test: `ward_curse_lantern` (21 och 99 nej, 100 ja).

**Åt båda hållen (beslutat 2026-12-11, ersätter "ju längre ut desto tätare" nedan):** förbannelsen är ett **bälte, Wardens'
Clearing**, inte allt utanför muren. Innanför muren och utanför ringen är man fri, med eller utan lykta.
- Mörkret ligger i ringen från 12 block utanför den inre muren till 12 block innanför ringens ytterkant (så att båda murarna och
  deras torn är fria). Det tätnar inåt från båda kanterna (16 block till helt mörkt); 20 s i mörkret räcker också.
- Man tas tillbaka till **den sida man kom ifrån**: innanför vid närmaste port, vänd inåt, eller **utanför ringen**, vänd utåt.
  En spelare utifrån hamnar aldrig innanför (då vore man fast, och monstren kunde gå in).
- Sidan man är på sparas. Den byts bara genom att gå över med tänd lykta. Kommer man till andra sidan utan lykta (ender
  pearl, Nether, teleport) tas man tillbaka till sin sida. Wizards teleport nekas om målet ligger på andra sidan eller i ringen.
- Den som tappar lyktan där ute: **en yttre mur** (fas B) runt ringens ytterkant, rasad som den inre, med torn som har
  Warden's Coffers (släckta lyktor). **Stone Watchers** (vid waystones) tänder en släckt lykta gratis, med samma nivåkrav 100
  som Spawn Spirit. En annan spelare får gärna ge en tänd lykta.
- Fas A: förbannelsen (WardCurse, Ward.width, home utanför, tester). Fas B: yttre muren, coffers, Watchers tänder.
- **Byggt 2026-12-11:** fas A v0.429.0, fas B v0.430.0. Den yttre muren är `WardLine.outer()` (en andra linje där varje
  stråle ligger ringens jämna bredd från den inre, mätt som biomen mäter; eget seed), byggd av samma `OldWard` (torn, portar
  där vägarna går ut, Coffers, förfall). På den yttre muren står portens Coffer på utsidan och milstenens inre skylt säger
  "The Wardens' Clearing". Bältet räknas mellan murarna (`distance - outer().distance`), så båda murarna ligger i de fria
  12 blocken. Utifrån vaknar man 16 block utanför den yttre muren (`WardLine.homeOutside`). Stone Watchers tänder en släckt
  lykta i handen från nivå 100 (`WardensLantern.kindle`, samma ljusström som Spawn Spirit). Test: `ward_home` (yttre muren,
  portar, vakna utanför), `ward_curse_return`/`ward_curse_lantern` (båda hållen, ender pearl). Ej sett i spel än.

**Lore:** samma kraft som håller monstren ute och dricker ur marken utanför håller också folket inne. Wardens kunde aldrig
lämna sin post utan sina lyktor. Lindholts folk har försökt gå ut, utan framgång. **Förbannelsen bryts aldrig.**

### Förbannelsen
- En spelare **utan tänd lykta** som befinner sig **utanför muren** går in i ett mörker av själar som försöker ta en: mörkret
  kryper in från kanterna, själar (ansikten och händer av soul-ljus) sträcker sig och drar, viskningar, ljudet försvinner.
  Ju längre ut, desto tätare. Efter cirka 10–20 block bleknar skärmen och man vaknar **innanför muren vid närmaste port**, med
  ansiktet inåt. Ingen skada, inga förlorade saker.
- **Kontrollen gäller position**, inte hur man kom dit: till fots, båt, häst, ender pearl, Nether, teleport. Alla tar en till
  samma ställe. Muren räknas från `WardLine.distance` med en marginal så att muren själv och portarna är fria.
- **Med tänd lykta** går man igenom: själarna samlas runt en vid muren men viker undan för ljuset och når inte fram.
- Bara spelare. Djur, monster och NPC:er påverkas inte (Lindholts jägare stannar ändå innanför, se §9).
- **Gamla världar spelar ingen roll** (AmandaTest är bara en testserver under utveckling). Inget undantag för spelare som
  redan har varit ute. Världar där muren saknas (ingen WardLine) har ingen förbannelse.
- **Allt som behövs ända till Steel Age finns inne i skogen** (användaren 2026-12-10). Förbannelsen låser alltså inte
  progressionen.
- **Inga städer och inga wizards innanför muren.** Städer (`medieval_town`/`medieval_village`) kan redan inte hamna där, eftersom
  deras biome-tag saknar Deciduous Forest. **Vandrande wizards kan det i dag** (`add_wizard.json` har `deciduous_forest`). Fix:
  Wizards spawn-regel (`Wizards.spawnRules`) nekar spawn där `WardLine.inside(x, z)`. Wizard Orders teleport till Kingsreach
  kräver tänd lykta.

### Warden's Lantern (charmen)
- En lykta med **animerade spöken/själar som rör sig runt** inne i glaset. Ligger i **charm-platsen** (equipment slots) och
  syns på spelaren, och kan också hållas i handen. Modell och animation enligt `held-models-quality` och `entity-style`.
- **Två lägen:** *Snuffed Warden's Lantern*, tyst och slocknad, som man hittar, och *Warden's Lantern*, tänd.
- **Tändning:** questtexten säger att en Spirit borde kunna få igång den igen. Man går till **Spawn Spirit**, som tänder den.
  *(förslag)* Andra andar (Oak Folk, Stone Watchers) säger att det inte är deras sorts ljus.
- **Förlorar man den** (eller den förstörs) måste man hitta en ny. *(förslag)* Den ligger kvar i charm-platsen när man dör, så att
  man inte blir fast bara för att man dog utanför.

### Warden's Coffer (nytt lootblock)
- Ett nytt block som ser ut som en gammal, väderbiten kista. **Loot är unik för varje spelare** (som vanillas vault): varje
  spelare kan öppna den en gång, och **efter några dagar fylls den på igen för just den spelaren**. *(förslag)* 7 dagar.
- **Innehåll:** en Snuffed Warden's Lantern och skräp: flinta, pinnar, 1–2 kopparmynt.
- **Var:** *(förslag)* en i varje rasat torn och gatehouse längs muren, så att den alltid finns inom räckhåll. De vanliga
  kistorna i tornen ger bara skräp.
- Kan inte brytas av spelare i survival (som spawnskyddet).

### I main quest
- Kommer **direkt i början**: Spawn Spirit → Eldrin → *"Ask old Aldric in Lindholt"* → Aldric berättar om muren och
  förbannelsen → leta i tornen efter en lykta → Spawn Spirit tänder den → man kan gå ut.
- Se `main-quest-plan.md`.

## Faser

0. **Byn** (§9) kan byggas fristående från ringen och parallellt med den. Sagan om The Wardens' Clearing läggs till när
   ringen finns.
1. **Biomen**: placering, bredd, undantag, JSON, ytregel, flora. Prototyp: en biomkarta (`BiomeMap` med `ward`) och en
   flygbild av ringen vid en port, som **visas för användaren innan något mer görs**.
2. **Hewn Stumps, klomärken, Wardens' Cairns, kråkor.**
3. **Plantor som inte växer** + advancement.
4. **Platstitel, karta**, advancement.
5. **Warden's Post, Suspicious Coarse Dirt, Warden's Badge.**
6. **The Last Wardens' Barrow** + op-kommando.
7. **Eldrin-repliken**, docs/ages, registry.html, gametests (ringens bredd, att floder behålls, att plantor inte växer).

**Byggt 2026-12-10 (feat/wardens-clearing):** fas 1–6 och testerna i fas 7: biomen (§1–2), Hewn Stumps med klomärken,
Wardens' Cairns, kråkor i spawnlistan (§3), plantor som inte växer (§4), platstitel, kartnamn och advancement (§5), Warden's
Post, Suspicious Coarse Dirt och Warden's Badge (§6), The Last Wardens' Barrow med `/structure wardens_barrow` (§7) och
texterna i §8 utom äldstes replik, som byggs med Lindholt (§9). Kod: `worldgen/WardensClearing`, `WardensClearingFeature`,
`WardensFinds`, `WardensTest`, `mixin/RandomStateSeedMixin`; data: `scripts/gen_wardens_clearing.py` och raden i
`gen_world_biomes.py`. Seeden når biomkällan via `RandomStateSeedMixin` (temperatursamplern -> seed), så att WardLine kan räknas
där. Biomens klimatplats ligger på temperatur -8, som ingen kolumn når.

## Tester

- Ringen ligger utanför muren på alla testseeds, och bredden är mellan 80 och 130 block.
- Floder och ocean i ringen är kvar.
- Inget Wardens' Clearing långt ute eller inne i Warded Wood.
- En sapling i ringen växer inte efter många random ticks eller med bone meal; samma sapling växer utanför.
- Platstiteln går in och ut utan att flimra.

## Dead and grey (2026-12-11)

Ringen ska kännas död, grå och hemsökt av själar. Mekaniken (kurs, cairns, posts, barrow, saplings) är orörd.

- **Palett:** gräs `#7f8470`, löv `#767a68`, torrt löv `#76766c`, vatten `#475a5a` (grågrönt, grumligt), himmel `#8b9298`, dimma
  `#9aa3a8` med `fog_end_distance` x0,62 (tjock kall dimma), vattendimma `#1f2b2c`. `SeasonLook.grass/foliage` känner igen
  ringens basfärger och ger en egen månadstabell (`ASH`): vår en skymt sjukligt grön, sommar halmgrå, höst aska, vinter frost på
  grått. Aldrig så färsk som grannarna.
- **Mark:** ytregeln (gen_world_biomes) har Parched Earth (nu askgrå plattor, ny textur i gen_wardens_clearing), coarse dirt, gravel
  och tuff i fläckar, resten gräs. `WardensClearingFeature.grounds()` barar mer (närmare muren mest), lägger gravel/tuff och
  soul soil i fläckar inom 7 block från cairns och posts. Benhögar (Bone Pile) vid cairnernas fot och glest i ringen.
- **Flora:** bara döda ting. Short/Tall Dry Grass (grått av tinten), Dead Bush, Hewn Stumps. Short Grass, Heather och sockerrör är
  borta.
- **Själar:** biomens `ambient_particles`: `soul` (0,0035) och `white_ash` (0,006) per tick, långsamt stigande bleka ljus och lite
  aska. Ingen egen klientkod.
- **Ljud:** torrt gräs ersatt. `BiomeAmbience` ger ringen kall ihålig vind (breeze idle, djup tonhöjd) och svaga viskningar
  (soul sand valley additions, samma som Ward's Curse), tyst.
- Dev: `ClearingShots` (flagga `clearingshots.flag`) tar bilder inifrån ringen.
