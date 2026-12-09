# The Fisherman's Landing

Status: **fas 1 (platsen) byggd i v0.395.0, inte speltestad.** Besluten är användarens. Det märkta *(förslag)* är Claudes.

Skiss: [ideas/fisherman.png](ideas/fisherman.png)

## Platsen

- En per värld, vid **sjön närmast spawn**. Finns ingen sjö, en **flod**. *(förslag: sök sjö inom 1500 block)*
- Fiskestuga, rökbod, torkställningar, eldplats, köksland, brygga med metplats och roddbåt.
- **Skyddad som Eldrins hus** (`worldgen.EldrinHouse`): inga block går att bryta eller bygga, inga monster.
- Samma detaljnivå som Capital-husen, med egna möbler. Skissen visar bara upplägget.
- *(förslag)* Gamla världar: `/structure fisherman`, som Eldrins.

## Hur man hittar dit

- Inga skyltar och ingen kartmarkering för spelaren.
- Folk i byar och städer i närheten har en **chans** att nämna fiskaren och åt vilket håll han bor.

## Familjen

Fiskaren, frun och barnet. **Ingen av dem kan skadas**, varken av monster eller spelare.

### Dagen

Avancerad AI med egna animationer.

| Vem | Gör |
|---|---|
| Fiskaren | Går ut på bryggan och fiskar *(förslag: ror ut, lagar nät)* |
| Frun | Hänger upp och sköter fisken på tork *(förslag: rensar fisk, eldar rökboden, köksland)* |
| Barnet | *(förslag: håvar i vassen, springer efter föräldrarna, sitter på bryggan)* |

### Natten

- De går in och **låser dörren**.
- Är en spelare inne ber de den lämna. Fiskaren säger till en gång. Är spelaren kvar efter **15 sekunder** knuffas den ut
  och får inga uppdrag på **3 dagar**.
- *(förslag)* Dörren går alltid att öppna inifrån, så ingen blir inlåst.

## Uppdragen

- Små: lämna in X stycken av fisk X.
- Nytt uppdrag efter X dagar. *(förslag: 3, ett uppdrag åt gången)*
- Betalar i **coins, inte mycket**, och ger **fishing XP**.
- **Per tribe**, med egen väntetid.
- *(förslag)* Bara fisk som går att få i hans vatten under rådande årstid.
- *(förslag)* Efter 10 uppdrag en engångsbelöning, till exempel ett bättre spö.
- Egen flik på quest-sidan och advancements.

## Att bygga på

- `people.FishGoal`, `people.DailyRhythmGoal`, `people.ChildGoal` (inte lästa än, kolla vad som går att använda).
- Samtalsskärmen (`TribeDialog`), quest-sidan (`QuestSync`), skyddet och placeringen från `EldrinHouse`.

## Faser *(förslag)*

1. **Platsen:** hitta vattnet och bygg huset med bryggan. Kontrollera på några seeds hur långt från spawn det hamnar.
2. **Familjen:** modeller, skydd mot skada, natt med låst dörr och utkastning.
3. **Uppdragen:** coins, fishing XP, quest-sida, advancements, ryktet i byarna.
4. **Dagssysslorna:** AI och animationer.

## Byggt (v0.395.0, fas 1)

- `worldgen.FisherLanding`: sjön närmast monumentet (annars en minst 12 block bred flod), inom 1500 block, sedan 3500.
- Stuga med inredning, rökbod, torkställningar, eldplats, köksland, brygga, roddbåt. Byggs vänd mot vattnet.
- Skydd som Eldrins hus (utan ljuseffekten). Ingen kan ta fisk från ställningarna.
- Nya världar får den automatiskt. Gamla: `/structure fisherman`, `/structure fisherman x z`, `/structure fisherman update`.
- Kvar: näten är järngaller tills de får ett eget block.

## Svar före fas 3

- ~~Kan sjöarna räknas ut från seeden?~~ Ja (`RegionEngine.waters`).
- Vilka fiskar lever i sjöar respektive floder?
