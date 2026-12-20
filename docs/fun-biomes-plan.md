# Plan: roligare biomer och fickor (2026-12-20)

Beslut av användaren: biomerna blir mindre men berg och floder behåller sin storlek (klart, v0.499.0), alla sex nya
biomer byggs, och det behövs gladare platser, till exempel små fruktlundar (en per fruktsort, i passande klimat).

## Ordning

Varje steg är en egen version, testas och visas med bilder innan nästa. Utseendet följer kvalitetsribban: genomarbetat,
men i Minecrafts stil. Varje ny sak får advancement, årstidsutseende, en rad i `docs/biomes.md` och registret.

| Steg | Vad | Innehåll |
|---|---|---|
| 1 | **Orchards** (fickor, ca 24×24) | En lund per fruktträd i `fruit_homes.HOMES`: träden i glesa rader på en öppen gräsyta, blommor emellan. Sällsynta nog att kännas som ett fynd. |
| 2 | **Trollskog** | Krokiga träd, mossiga jätteblock, dimma, dolda grottöppningar. Troll och vittror på natten kommer som ett eget delsteg. |
| 3 | **Geyser Basin** | Färgade källor, vit sinter, ånga, geysrar som kastar upp spelaren, varma bad, svavel. |
| 4 | **Elder Grove** | Träd med 8+ block breda stammar, grenar att gå på, bon och skatter i kronorna. |
| 5 | **Sunken Forest** | Träd i klart grunt vatten, ruiner under ytan. |
| 6 | **Giants' Field** | Jätteben, resta stenar, övervuxna jättevapen, loot och lore. Bossen är ett senare beslut. |
| 7 | **Glowing Marsh** | Lyktsvampar och irrbloss som lockar ut i kärret på natten. |

## Status (2026-12-20)

Steg 1–7 och småfickorna är byggda i v0.499.0. Inget av dem är sett i spelet. Troll och vittror på natten (eget delsteg i
Trollskog) och bossen i Giants' Field är inte byggda.

## Val jag gjort

- **Orchards är fickor, inte biomer:** användaren ville att de inte skulle vara så stora, och en biom blir minst några
  hundra block. De är features, så `/place feature mechanical:orchard_<frukt>` placerar en i en gammal värld.
- **De sex nya är riktiga biomer** som tar en del av en befintlig klimatplats (`ModBiomes.SURFACE`), som de övriga.
- Fler småfickor i de stora biomerna (glänta, tjärn, röse) tas efter orchards, med samma mekanism.
