# TODO #19: Corrupt Waystone-dimensionen (The Rift)

Kravtexten står i `docs/TODO BIG` (#19). Namn på block, items och monster är förslag.

## Status
| Fas | Läge |
|---|---|
| 0. Watchernas och pylonernas färger | Klar, v0.260.1 |
| 1. Dimensionen och reglerna | Klar i v0.261.0. Himmelsprototypen i v0.262.0 **väntar på bedömning med shaders** |
| 2 till 10 | Inte påbörjade |

Fas 1: kod i `rift/` (`Rift`, `RiftData`, `RiftTest`), data i `scripts/gen_rift.py`. Dimensionen är provad i en
värld som skapades innan den fanns. Gametestservern har inga datapack-dimensioner, så `RiftTest` kör reglerna i
Nether som ersättning. Corrupt-nivån per död räknas först i fas 9. Namnet `mechanical:rift` ska bekräftas av
himmelsprototypen **innan** någon ö skapas i en riktig värld.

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

## Iris-shaders (krav)
Dimensionen ska vara snygg både utan och med shaders. Målet är det som Mechanical-instansen kör: Iris 1.11.7
och Complementary Reimagined r5.9.3 + Euphoria Patches 1.10.5.

**Problemet:** paketets `dimension.properties` ger alla okända dimensioner overworld-shaders (`dimension.world0=*`).
Då ritar shadern sin egen himmel med sol, måne och moln, och modens himmel kan försvinna. Namn som innehåller
`end` får i stället End-shaders.

Vägar att prova, i den här ordningen:
1. **Ögat och himlens delar ritas som lysande geometri i världen**, så att shadern ritar dem som vanliga objekt.
2. **End-shaders** genom namnet på dimensionen: ingen sol eller måne, men paketets egna End-färger. Namnet går
   inte att byta efter att öar har skapats, så det måste väljas i fas 1.
3. **Reserv:** moden upptäcker att shaders är på (Iris API) och anpassar sin egen ritning.

Moden ändrar och skickar inte med någon version av shaderpaketet. Andra paket testas inte och lovas inte.

**Provat 2026-11-30:** dev-klienten laddar Iris, Sodium och shaderpaketet, men Iris kraschar när världen ritas
(`Missing uniform InSampler` i `CenterDepthSampler`). Orsaken är inte utredd. Tills den är det tas shaderbilder i
Mechanical-instansen.

Prototypen görs **i fas 1**, med bilder med shaders av och på, innan något annat byggs på dimensionen. Samma två
bilder ingår sedan i godkännandet av Ichor, block, borg och boss (även att Ichor och lysande block ser rätt ut).
Strålarna i fas 0 kontrolleras också med shaders på.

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
- **Att bedöma med shaders** i Mechanical-instansen: `/rift sky rift` mot `/rift sky rift_end` (paketets
  overworld- mot End-shaders). Den som väljs bort tas sedan bort (`Rift.END_LOOK` och `dimension/rift_end.json`).
- **Gräns:** himlen ligger på 0,8 av renderingsavståndet (längre ut döljer spelets dimma den), så den skymmer
  mark längre bort än så. Måste lösas innan den 500 block långa ön byggs (fas 4).

Ingen sol eller måne. Ett stort **öga** på himlen vars pupill följer spelaren och som ibland blinkar.
Mörkröd himmel med långsamt virvlande moln och röd dimma vid havet. Skymningsljust, plus lysande
sprickor, lyktor, kristaller och svampar. Ögat ska fungera med Iris-shaders.

## Ön
En enda tydlig väg, ungefär 500 block, med havet och höga väggar som gränser. Svårare för varje zon.

| Zon | Innehåll | Nya monster |
|---|---|---|
| 1. Ashen Shore | Ankomsten, svart sten, döda träd | Rift Wretch (finns), Ash Husk |
| 2. Chain Bridges | Broar och kedjor över Ichor | Chain Wraith (drar mot kanten) |
| 3. Outer Ward | Ruinstad, gårdar, portar | Bloodbound Knight, Eye Acolyte |
| 4. The Black Keep | Enorm borg, salar och trappor | Elitvakter, en mini-boss i porten |
| 5. Throne of the Eye | Bossrummet | Bossen |

Nya block (tyngd på brick): Riftbrick i flera varianter (vanlig, sprucken, huggen, rune), trappor, slabs,
väggar, pelare, galler, kedjor, Blood Lantern, Eye Sconce och svart marksten.

## Bossen: The Sunless One
Ett stort monster vars huvud är ett öga som lyser som en sol. Svår, och skalas efter antal spelare inne.
1. **Blicken:** en stråle sveper rummet. Man gömmer sig bakom pelare.
2. **Pelarna faller:** han kallar på monster och skyddet minskar.
3. **Ögat öppnat:** rummet pulserar. Ögat går att träffa bara när det laddar.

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
- **Beslut:** den är en quest-belöning. Vilket quest bestäms när belöningarna gås igenom.
- **Beslut:** Corrupt Waystones syns också, med en egen röd markör.

## Att gå igenom
- Belöningarna för quest 6 till 9. Förslag: behåll dagens (Ancient Amber, 10 guldmynt, 8 Homeward Rune och
  8 guldmynt, Watcher's Heart). Rörs inte förrän vi gått igenom dem.
- Uppgifter och antal i tabellen ovan.
