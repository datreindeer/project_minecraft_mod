# TODO #19: Corrupt Waystone-dimensionen (The Rift)

Kravtexten står i `docs/TODO BIG` (#19). Namn på block, items och monster är förslag.

## Status
| Fas | Läge |
|---|---|
| 0. Watchernas och pylonernas färger | Klar, v0.260.1 |
| 1. Dimensionen och reglerna | Klar i v0.261.0. Himlen klar i v0.264.0, shaders stängs av därinne |
| 2. Ichor, himmel, ljus, dimma, ljud | Klar, v0.265.0 (bilder utan shaders: `docs/shots/rift_ichor.png`) |
| 3. Blocken | Klar, v0.273.0 (65 block, rödorange blockljus; ljustest i spelet: `docs/shots/rift_blocks_game_*.png`) |
| 4. Ön, zon 1 till 3 och vägen | Klar, v0.274.0. `scripts/gen_rift_island.py` bygger ön och kontrollerar att hela vägen går att gå. Bilder: `docs/shots/rift_island_*.png` |
| 5. Borgen och bossrummet | Klar, v0.277.0 (`scripts/rift_keep_inside.py`). Gångkontrollen går hela vägen till tronen och tillbaka; platser utan väg hem sparas och spelet drar tillbaka den som hamnar där. Insidan är inte granskad i spelet än |
| 6. Monstren, quest 6 till 9, portar, Lost Watcher, loot | Klar, v0.280.0 |
| 7. Bossen | Klar, v0.281.0 (`rift/RiftBoss`). Sedd i spelet stillastående; striden inte provspelad |
| 8. Vinsten | Klar, v0.281.0 (`rift/RiftVictory`) |
| 9. Spridningen | Klar, v0.281.0 (`rift/RiftStones`) |
| 10. Stenens fall | Klar, v0.281.0 (`rift/RiftStones`). Fallscenen inte sedd i spelet |

**Varelserna omgjorda (v0.284.0):** efter användarens varning om Elkwight (första versionen fick göras om) har alla
fem fått nya modeller och handmålade material (`scripts/rift_creature_art.py`), och bossens huvud har djup.
Granskade från fem håll med `scripts/model_preview.py` och i spelet (`docs/shots/rift_creatures.png`).

**Kvar efter fas 10:** musiken (väntar på mp3-filen), idén om en ankomstscen (inte beslutad), Waystone Amulet och
genomgången av Watcher-belöningarna, genvägen med kedjehiss, och trappor/portar att finslipa efter provspelning.

Fas 1: kod i `rift/` (`Rift`, `RiftData`, `RiftTest`), data i `scripts/gen_rift.py`. Dimensionen är provad i en
värld som skapades innan den fanns. Gametestservern har inga datapack-dimensioner, så `RiftTest` kör reglerna i
Nether som ersättning. Corrupt-nivån per död räknas först i fas 9.

## Finns redan
- Corrupt Waystone, ringen av Stone Watchers, The Warden och Rift Wretch (`CorruptWaystones`, `CorruptWatcher`).
- Warden släpper fram spelare efter quest 5. I dag säger stenen bara "unstable" då; det blir ingången.
- Quest 10 `rift` (`Task.BOSS`) finns, utan något som klarar den och utan belöning.
- Stammens delade framsteg: `Clans.sharerOf` (stam, eller ensam spelare).

## Watcherna vid Corrupt Waystone (nytt utseende)
**Byggt i v0.260.1** (bilder utan shaders: `docs/shots/corrupt_watcher_colors.png`). Kvar: kontroll med shaders.
**Beslut:** obeliskerna och deras kristaller har också biomets färger, med samma dragkamp i strålarna (byggt).

Just nu ser ringen ut att höra till det röda "laget". De ska tydligt kämpa **mot** stenen.

- **Dräkt och glöd:** biomets färger, samma `Waystones.Look` som watcherna vid vanliga waystones (efter biomet
  där stenen står). Gäller både ringen och Warden, som behåller något som visar att Warden är ledaren.
- **Magi:** i samma biomfärg. Det gäller strålarna mot stenen, Wardens storm och partiklar, drainen av spelare
  och fångsten av Rift Wretches.
- **Strålarna mot stenen:** biomfärgade från watchern och ungefär **3/4** av vägen. Sista fjärdedelen, närmast
  stenen, är röd, som om stenen trycker tillbaka.
- **Dragkampen:** gränsen mellan färgerna vandrar sakta fram och tillbaka, olika för varje stråle, med gnistor
  där färgerna möts.
- Stenen, plattformen, Rift Wretches och mörkret runt stenen förblir rött och svart.
- Senare: vid högre corrupt-nivå kan det röda trycka längre ut mot watcherna, så att nivån syns i strålarna
  (förslag, fas 9).

## Grunden
- **En** dimension, `mechanical:rift`. Varje stam får en egen ö på ett rutnät med 4096 block mellan öarna.
  En spelare utan stam får en egen ö. Vilken ö som är vems sparas.
- Världen är ett platt hav av **Ichor** (ny blodröd/svart vätska) utan botten. Ön byggs av kod första gången
  stammen går in, utspritt över flera ticks så att servern inte fryser.
- Fast tid, inget väder. Årstider, klimat/frost på block, djupkyla, vanliga mob-spawns, caravans och
  kalender-HUD stängs av här.

## Iris-shaders
**Beslut 2026-11-30:** moden **stänger av shaders i Rift** och slår på dem igen utanför (`rift/ShaderHold`,
`client/RiftShaders`, via Iris API, utan beroende till Iris).

Skälet: provat med Complementary Reimagined i Mechanical-instansen. Paketet ritar himlens geometri som rent ljus
(förstärkt och adderat), så tornen, den svarta röken och pupillen försvann, och paketets egna moln lades ovanpå.
`rift_end` är borttagen och dimensionen heter `mechanical:rift`.

Konsekvens: bilder till godkännandet av Ichor, block, borg och boss tas utan shaders.

## Regler på ön
| Regel | Lösning |
|---|---|
| Inget går att bryta | Brytning, explosioner, eld och pistonger stoppas för alla utom creative |
| Inget går att sätta ut | Placering och hinkar stoppas, med röda partiklar och "A dark will stays your hand" |
| Ingen lämnar ön | Ichor skadar hårt och drar ned. Långt utanför ön sliter magin spelaren tillbaka (elytra, ender pearl, båt) |
| Ingen väg ut | Recall-items och teleport nekas. Utloggning: man är kvar inne vid nästa inloggning. Ut kommer man bara genom döden eller bossens sten |
| Nödutgång | `/rift leave <spelare>` för op, om någon fastnar av en bugg |

## Himlen
**Inspiration: Oblivion-världarna.** Prototyp i v0.262.0 (`client/RiftSky`, `scripts/gen_rift_sky.py`, bild utan
shaders: `docs/shots/rift_sky.png`). Allt ritas som lysande geometri runt kameran.
- **Gräns:** himlen ligger på 0,8 av renderingsavståndet (längre ut döljer spelets dimma den), så den skymmer
  mark längre bort än så. Måste lösas innan den 500 block långa ön byggs (fas 4).

Ingen sol eller måne. Ett stort **öga** på himlen vars pupill följer spelaren och som ibland blinkar.
Mörkröd himmel med långsamt virvlande moln och röd dimma vid havet. Skymningsljust, plus lysande
sprickor, lyktor, kristaller och svampar. Ögat ska fungera med Iris-shaders.

## Ön
**Godkänd form (2026-11-30):** karta `docs/concept/rift_map.png` och sidovy `docs/concept/rift_side.png`
(ritas av `scripts/draw_rift_concept.py`, samma siffror styr båda).

- Ön är ungefär 600 × 225 block och huvudvägen ungefär 1080 block. Ankomsten ligger i söder, så att man går
  mot Ögat hela vägen. Havet och höga väggar är gränser. Svårare för varje zon.
- **Enorm borg:** ringmur, Great Hall, skattkammare, kapell, East Tower, High Bridge och The Great Tower. Tronen
  ligger 180 block över Ichor och spirorna når 250.
- **Höjden** (användarens idé: sänk Ichor): havet sänks från y 96 till y 32 och världen höjs från 256 till 320.
  Det ger 288 block över havet i stället för 160. Görs före fas 4. Redan skapade Rift-chunks behåller det gamla
  havet, så testvärldar som varit i Rift får ta bort dimensionens regionfiler.
- **På långt håll:** från stranden är det drygt 500 block till tronen, längre än riktiga block syns. Borgen ritas
  därför som en siluett i himlen som lämnar över till de riktiga blocken när man närmar sig. Löser också att
  himlen annars döljer mark långt bort.
- **Landmärken:** Fallen Colossus (stranden), Hanging Stone (broarna), Bell Tower (staden), Great Tower.
- **Beslut: Ögat hänger över borgen.** Borgen byggs norr om ankomsten, med The Great Tower rakt under Ögat.
  I spelet siktar Ögat på tornets plats och stiger när man närmar sig, så att borgen aldrig skymmer det
  (v0.265.2, `RiftSky`: `KEEP_NORTH` och `KEEP_SPIRES` ska stämma med bygget i fas 4–5).
- **Byggd i v0.292.0** (`rift/RiftLift`, bild `docs/shots/rift_lift.png`). **Beslut: kedjehiss** från ankomsten upp till foten av borgen. Låses upp uppifrån och består mellan försöken.

| Zon | Innehåll | Nya monster |
|---|---|---|
| 1. Ashen Shore | Ankomsten, svart sten, döda träd | Rift Wretch (finns), Ash Husk |
| 2. Chain Bridges | Broar och kedjor över Ichor | Chain Wraith (drar mot kanten) |
| 3. Outer Ward | Ruinstad, gårdar, portar | Bloodbound Knight, Eye Acolyte |
| 4. The Black Keep | Enorm borg, salar och trappor | Elitvakter, en mini-boss i porten |
| 5. Throne of the Eye | Bossrummet | Bossen |

Nya block (tyngd på brick): Riftbrick i flera varianter (vanlig, sprucken, huggen, rune), trappor, slabs,
väggar, pelare, galler, kedjor, Blood Lantern, Eye Sconce och svart marksten.

## Blocken och utseendet (fas 3, godkänt och byggt)
**Ljustestet 2026-12-01:** Outer Ward och borgens port byggdes upp i spelet block för block ur konceptscenen
(410 000 block, utan stora kedjor och glödpartiklar). 26.3 har `minecraft:visual/block_light_tint`, så blockljuset i
Rift tonas rödorange, och konceptbildernas strålkastare ersätts av osynliga `minecraft:light`-block. Testklienten höll
runt 118 FPS (tak 120) med 32 chunks. Ögat och himlen i spelet ser starkare ut än i förhandsbilderna. Testet lade
tillfälligt Ichor på y 32 och höjde världen till 320 (ska göras på riktigt före fas 4).
Konceptbilder i `docs/concept/`, ritade av `scripts/draw_rift_blocks.py` (med `rift_mock.py`, `rift_pixels.py`,
`rift_textures_extra.py`). Det är förhandsbilder med utkast till texturer, inte skärmdumpar, och inget finns i moden än.
Bilder: `rift_blocks.png`, `rift_reliquary.png`, `rift_arrival.png`, `rift_zone1_ashen_shore.png` till
`rift_zone5_throne.png`.

- **Krav 2026-11-30:** inte samma block över allt, lägg tid på detaljer. Det ska se **episkt** ut när man kommer in,
  och lite läskigt.
- **Variation:** flera viktade varianter per textur. Vädring när ön byggs: grundsten nederst, järnband, röd fukt
  nära Ichor, sot högt upp, sprickor och blod i klungor, aska på avsatser, lagrade klippor, trasig stenläggning.
- **Ankomsten:** Bone Road in under ett jätteskelett med besten skalle bredvid, två jättelika huvförsedda väktare
  med glödande ögon och svarta runsvärd, Ash Gate, borgen med kedjor upp i himlen, fastkedjade svävande klippor,
  Ögat. Bilden är hoptryckt: i spelet ligger borgen drygt 500 block bort (kräver siluetten, se "Ön").
- **Chain Bridges:** raka stenbroar på breda valv med pirar, banér och hängande burar.
- **Borgen** (förlaga för bygget i fas 4–5: `scripts/rift_keep.py` och `rift_keep_detail.py`, i full storlek efter
  kartan; bilder `rift_zone4_black_keep.png` och `rift_keep_gate.png`). **Krav 2026-11-30:** den får inte bli en svart
  tegelklump. Material per byggnadsdel: Rift Trimstone runt hörn, fönster och avsatser, Bloodslate Shingles på taken,
  Bloodstone Brick i salarna, Old Gilt på spirorna. Porten är ett gap med huggtänder under ett jätteöga. Dessutom
  rosettfönster formade som ögon, hörntorn, takkupor, nischer med väktare, vattenkastare med Ichor, gallerier och
  stöttor på Great Tower, banér, Ichor-fall nedför klippan och kedjor upp i skyn.
- **Tronen** har inte fått samma detaljarbete än.
- **De stora kedjorna** går inte att bygga med block (sneda block nuddar bara varandra). I spelet: två fästblock och
  en renderare som ritar länkarna mellan dem. Ingen kollision. Lodräta små kedjor är vanliga block.
- **Byggd i v0.290.0** (`client/RiftArrival`, bilder `docs/shots/rift_arrival_scene.png`): en ankomstscen första sekunderna: skärmen mörknar, ett dovt dån, Ögat öppnas och
  fäster blicken på spelaren, titeln "The Rift", musiken börjar.

## Musik (önskemål 2026-11-30)
**Byggd i v0.291.0** (`client/RiftMusic`). Filen ligger inte i git, bara på disk. En egen låt (från användaren) spelas i loop så länge man är i Rift, under reglaget **Jukebox/Note Blocks**
(`SoundSource.RECORDS`). Görs om till `.ogg` med `ffmpeg`, spelas strömmad, spelets bakgrundsmusik tystas därinne
och låten tonas ut när man går ut. Väntar på filen. Den följer med i jar-filen som sprids via sidan, så den måste
få spridas.

## Loot
**Krav:** det finns loot på ön, i ett **nytt block** (ingen kista) som öppnas med högerklick.

**Beslut 2026-11-30, innehållet:** massor av nya items som bara finns här inne. Vanligast är råvaror till magi,
vapen, gemstones och så vidare. **Rare:** en ny metall. **Ultra rare:** unika vapen, rustningar, magistavar och så
vidare. Listan och chanserna tas fram när looten byggs.

**Beslut:** egen loot per spelare. Namn och detaljer nedan är förslag:
- Namn **Rift Reliquary**: ett skrin av svart tegel med ett stängt öga som sigill. Vid högerklick öppnar sig ögat,
  locket glider undan och det lyser inifrån.
- Går inte att bryta eller flytta.
- Varje spelare får sin egen loot ur varje skrin, så att ingen i stammen blir utan.
- Ett skrin ger vanlig loot en gång per spelare. Att dö och gå in igen fyller inte på det.
- Seal Fragments (quest 8) och The Warden's Lost Sigil (quest 9) ligger i egna skrin.
- Vad skrinen innehåller bestäms zon för zon, bättre längre in.

## Bossen: The Sunless One
Ett stort monster vars huvud är ett öga som lyser som en sol. Svår, och skalas efter antal spelare inne.
1. **Blicken:** en stråle sveper rummet. Man gömmer sig bakom pelare.
2. **Pelarna faller:** han kallar på monster och skyddet minskar.
3. **Ögat öppnat:** rummet pulserar. Ögat går att träffa bara när det laddar.

**Utseende:** en mager jätte av svart järn och bränt kött som svävar, utan ben under kåpan. Huvudet är ett öga
som en kula av eld med spaltpupill, mellan två bandade ögonlock av järn och med en krans av lågor som snurrar
bakom. Under taggiga axelplåtar står revbenen öppna över ett glödande hjärta. Armarna når till knäna och slutar
i smälta händer med benklor och avslitna bojor. På manteln är förmörkelsen broderad i guldtråd.
- **Ögonlocken visar när han går att skada:** i fas 3 är ögat stängt (en bepansrad kula med en glödande söm)
  tills han laddar, då det slås upp. I fas 1 och 2 blinkar han ibland.
- **Faserna syns på honom:** från fas 2 tar sprickorna i rustningen eld, i fas 3 lyser förmörkelsen på manteln
  och ögats ådror.
- Modell, skinn och glödlager: `scripts/gen_rift_boss.py` (`--shots <mapp>` ritar bilder utan klienten).

När han dör reser sig en **stabil waystone** mitt i rummet.

## Vinst
1. Man går genom den stabila stenen och kommer ut vid stenen man gick in genom.
2. Corrupt Waystone blir **stabil**: samma stora sten i ljus vit/grön magi.
3. Warden (ledaren) tackar. Quest 10 klaras och stammen får **2 Stable Waystones**, en gång per stam.
4. **Stable Waystone:** liten, utan plattform. Sätts var som helst i overworld, de två länkas till varandra
   och kan plockas upp och flyttas. Bara medlemmar i en stam som klarat bossen kan sätta ut och använda dem.

### Beslut om vinsten
- **Den stabila stenen är ett monument** tills vidare: den står kvar lysande med watchers men går inte att resa
  med eller gå in i. Den kan få en annan funktion i framtiden.
- **Marken läker sakta**, ringvis utifrån och in under några speldagar.
- **Andra stammar som redan är inne får spela klart.** Vinner de får de också 2 Stable Waystones. Ingen ny kan
  gå in, och deras dödsfall sprider inget mer. Graven vid stenen fungerar som vanligt.
- **Belöningen räknas även per spelare:** en spelare som redan fått Stable Waystones med en stam ger ingen ny
  belöning. Inne i dimensionen går det inte att lämna, byta eller bli utslängd ur stammen.

- **Skydd:** bara medlemmar i en stam som klarat bossen kan sätta ut, använda och plocka upp en Stable
  Waystone. Den går inte att bryta eller spränga.
- **Förlorad sten:** försvinner en Stable Waystone kan **stammens ledare** få en ny av en Watcher-ledare (Warden).
  Den gamla slutar då att gälla, så att det aldrig finns fler än stammens 2.
- **Antal:** ingen gräns för hur många som är inne. Bossens liv ökar med antalet spelare.
- **Efterkomlingar:** alla behöver inte gå in samtidigt. Stammens delade quest 5 räcker, så länge stenen inte är
  stabil eller sprucken.
- **Efter nivå 10:** kratern och monstren finns kvar för alltid. Stammen letar upp en annan Corrupt Waystone;
  ön och de öppnade portarna finns kvar.

## Förlust
- Varje död därinne ger stenen **+1 corrupt-nivå** (1 till 10).
- Marken runt stenen förvandlas ringvis, från plattformens 22 block till ungefär **120 block** vid nivå 10.
  Det sker gradvis och även i chunks som laddas senare.
- Bara naturlig mark, växter och träd förvandlas. Spelarbyggen, kistor och stamländer lämnas.
- **Nivå 10:** alla ur stammen kastas ut ur dimensionen. Sedan en scen:
  1. Watchers säger att de inte kan hålla stenen längre.
  2. Warden skjuter en grön/vit stråle på var och en. De teleporteras bort, med ett kanaliseringsljud.
  3. Warden försvinner. Stenen skakar allt häftigare och **exploderar**.
  4. En krater med Ichor bildas där plattformen stod, med den spruckna stenen liggande i mitten.
  5. Dimensionens monster spawnar kring stenen och fortsätter komma tillbaka dit.
- Scenen ska klara en serveromstart mitt i, och ingen vätska får rinna ut utanför kratern.

## Faser
Varje fas går att testa för sig. Bilder ska godkännas före bygge i fas 3, 5 och 7.

0. **Watchernas färger och dragkampen i strålarna** (se ovan). Fristående från dimensionen, byggs först.
1. **Dimensionen:** ö per stam (provisorisk plattform), ingång, reglerna, död och nödutgång.
   Börjar med att verifiera att dimensionen laddas i en befintlig värld (AmandaTest, testas på kopia), och med
   himmelsprototypen för Iris (se ovan).
2. **Stämningen:** Ichor, himlen med ögat, ljus, dimma, ljud. Ögat provas tidigt, störst teknisk risk.
3. **Blocken:** brick-setet och dekorationerna.
4. **Ön:** zon 1 till 3 och vägen.
5. **Borgen** och bossrummet.
6. **Monstren.**
7. **Bossen.**
8. **Vinsten:** stabil sten, tacket, quest 10, Stable Waystone.
9. **Corrupt-spridningen** i 10 nivåer.
10. **Stenens fall.**

I varje fas: gen-script, advancements, `docs/ages`, registry och versionshöjning.

## Beslut
- **Död:** Downed gäller. Vid riktig död samlas sakerna i en grav vid Corrupt Waystone i overworld.
  Döden kostar en corrupt-nivå men inte utrustningen. Blir man väckt kostar det ingen nivå. Graven ska klara
  både spridningen och stenens explosion.
- **Nivåer räknas per sten:** alla stammars dödsfall läggs ihop. Vid 10 kastas alla stammar ut.
- **Ön:** monster och boss återställs mellan försöken. Öppnade portar och besegrad mini-boss består.
- **Inträde efter quest 5.** Quest 6 till 9 handlar om att hitta loot och utföra saker i dimensionen.

## Quest 6 till 9 (förslag, ersätter `crowns`, `wyrm`, `diamonds` och `wight`)
Ingen kommer ut utan att dö, så vid ankomstplatsen står en **Lost Watcher**, en instängd Stone Watcher som tar
emot inlämningar och öppnar vägen vidare. Varje quest hör till en zon och öppnar porten till nästa.

| # | Zon | Uppgift | Öppnar |
|---|---|---|---|
| 6 | Ashen Shore | Samla 12 **Ember Shard** från Ash Husks och lysande sprickor | Porten till broarna |
| 7 | Chain Bridges | Tänd 4 **Watch Beacons** längs sidovägar | Porten till Outer Ward |
| 8 | Outer Ward | Hitta 3 **Seal Fragments** i ruinstadens kistor | Borgporten, där mini-bossen väntar |
| 9 | The Black Keep | Ta **The Warden's Lost Sigil** i borgens skattkammare | Tronrummet |
| 10 | Throne of the Eye | Döda The Sunless One | Vägen ut |

- **The Lost Watcher ser uppgiven ut** (önskemål 2026-11-30, litet sidosteg senare): till exempel nere på knä.
  Den visar questlinjen och säger att enda vägen ut ligger i slutet av vägen. Den säger också att varje gång Ögat
  tar någon (någon dör därinne) växer waystonens kraft i overworld (berättarrösten för corrupt-nivåerna, fas 9).
- Framsteg och öppnade portar delas av stammen och består mellan försöken.
- Quest-items går till graven med resten om man dör, och går att lämna in vid nästa försök.
- Eftersom quest 9 öppnar tronrummet kan ingen döda bossen innan quest 6 till 9 är klara.
- En stam som redan klarat bossen och går in vid en annan Corrupt Waystone kommer till samma ö (en ö per
  stam): portarna är öppna, monster och boss är tillbaka, och quest-belöningen ges inte igen.
- En stam som redan hunnit förbi quest 5 i den gamla kedjan behåller sitt stegnummer. De nya portarna öppnas
  efter stegnumret.

## Stone Watcher-items (gås igenom senare)
Alla Stone Watcher-items ses över tillsammans senare. Ett önskemål redan nu:

- **Amulett** (förslag på namn: **Waystone Amulet**), bärs i halsplatsen. Med den på syns waystones på
  kartan (M), även utanför det man har sett eller har laddat.
- Förslag: servern räknar ut platserna (världens par från seeden och de handsatta länkarna) och skickar bara
  dem till den som bär amuletten.
- **Beslut:** den är en quest-belöning. **Byggd i v0.289.0** som belöning för quest 5.
- **Beslut:** Corrupt Waystones syns också, med en egen röd markör.

## Att gå igenom
- **Beslut 2026-12-01 (byggt i v0.293.0):** quest 6 = 1 Ancient Amber + 3 Rough Bleedstone; quest 7 = 2 Rough
  Duskglass + 4 Umbrite Nugget; quest 8 = 1 Umbrite Ingot + 3 Runed Shard + 8 Gold Coin. Quest 1 till 5, 9 och 10
  är oförändrade. Testkommando för operatörer: `/rift ready` räknar quest 1 till 5 som klara för stammen.
- Belöningarna för quest 6 till 9. Förslag: behåll dagens (Ancient Amber, 10 guldmynt, 8 Homeward Rune och
  8 guldmynt, Watcher's Heart). Rörs inte förrän vi gått igenom dem.
- Uppgifter och antal i tabellen ovan.
