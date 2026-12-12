# Plan: snyggare växter och mat, fler fruktträd (2026-12-12)

> Status: **förslag**, inget byggt. Bygger på `docs/flora-and-food-plan.md`.

## Arbetsordning (stor uppdatering)
1. **Prototyper, godkänns i spelet:** en stor buske (Blackthorn) som växer ihop och ett fruktträd (Sweet Cherry).
2. **Alla gamla buskar och löv** görs om efter prototyperna.
   - Buskar: i dag en kärna 10 px bred med tunna plan mot grannen. Ihopkopplade sidor ska vara fyllda ända ut till
     blockkanten i full höjd, med texturer som går jämnt över skarven.
   - Löv: frukten sitter i samma mönster på varje block, är liten och bladverket är likartat brus. Varje sort får egen
     bladform, större klasar och flera slumpade varianter.
3. **Nya träd:** Fig, Sour Cherry, Persimmon, Banana, Mango, Coconut Palm, Pistachio, Damson, Avocado, Papaya, Lime,
   Carob, Cornelian Cherry, Pawpaw.
4. **Nya bär och buskar:** Hawthorn, Saskatoon, Aronia, Honeyberry, Salmonberry, Dewberry, Goji, Mahonia, Prickly Pear,
   Deadly Nightshade (giftig), Snowberry (giftig).
5. **Nya rankor och markväxter:** Kiwi, Passion Fruit, Pineapple, Dragon Fruit, Physalis.
6. Biomfördelningen (nedan) utökas med de nya, sedan mat, advancements och registry.

## Uppdelning per biom
**Krav:** alla frukter och bär, gamla som nya (även smultron, blåbär, hallon och björnbär), genereras bara i sina
hembiomer, och hembiomen måste passa sortens temperatur och fukt (klimatfönstren i `gen_flora.py`). Inget tropiskt i
kyla, inget nordligt i värme.

I dag växer mycket nästan överallt (Blackberry i över 30 biomer). Förslag: varje sort får 1–3 hembiomer, så att
biomen känns igen på sin frukt och det lönar sig att resa och byteshandla. **Fet** = ny sort.

| Biom | Träd | Buskar och bär |
|---|---|---|
| Deciduous Forest (spawn) | Wild Apple | Blackberry, Raspberry, Wild Strawberry |
| Birch Forest | Rowan | Blueberry, Raspberry |
| Forest / Flower Forest / Cherry Grove | Sweet Cherry, **Sour Cherry** | Wild Strawberry, White Currant |
| Dark Forest | Chestnut | Blackberry, Red Currant |
| Hazel Meadow | Medlar, Pear | Hazel, Gooseberry |
| Plains / Sunflower Plains / Meadow | Plum | Blackthorn, Rosehip |
| Chalk Downs | Walnut, Quince | Barberry, Grape |
| Willow Fen / Reed Delta / Swamp | Bird Cherry, Mulberry | Elderberry, Black Currant |
| Peat Bog | | Cranberry, Cloudberry |
| Taiga (alla) | Rowan | Lingonberry, Blueberry |
| Snö och berg | | Crowberry, Cloudberry, Bearberry |
| Kuster (Shingle, Basalt, Stony Shore) | | Sea Buckthorn, Rosehip |
| Pine Heath / Slate Highlands / Moraine | Rowan | Lingonberry, Bearberry |
| Marble Gorge | Olive, **Fig**, Lemon | Caper, Grape |
| Limestone Karst | Almond, Apricot | Barberry |
| Savanna | Peach, Bitter Orange, Clementine, **Persimmon** | Jujube |
| Badlands (alla) | Pomegranate, **Pistachio** | Jujube |
| Desert / Gypsum Flats | Date Palm | Jujube |
| Jungle | **Banana**, **Mango** | |
| Varma sandstränder | **Coconut Palm** | |

Mammoth Steppe och Soapstone Valley behåller sina nuvarande buskar minus de vanliga skogsbären.

## Fas 4: användning
Några få rätter och torkade varor för de nya frukterna, advancements, `docs/ages/` och registry.

## Att bestämma
- Alla sju träden, eller ett urval?
- Har nya träslag plankor, dörrar och hela setet (som de gamla), eller bara stock och löv? Förslag: hela setet för
  Fig, Mango och Persimmon; Banana och Coconut Palm får bara det som passar en ört och en palm.
