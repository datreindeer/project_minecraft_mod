# Main quest

Status: **steg 1 byggt i v0.374.0 (Eldrin, huset, Spawn Spirits tal, borgmästarknappen), inte speltestat.** Besluten är användarens. Det märkta *(förslag)* är Claudes.

Namn (2026-12-10, `warded-wood-plan.md`): världen heter alltid **Ealdmark**, spawnskogen **The Warded Wood**, huvudstaden
**Kingsreach** och den rasade muren **The Old Ward**. Direkt efter `tale.1` skickar Eldrin
spelaren till Old Aldric i Lindholt, som berättar om muren (`tale.aldric`, se wardens-clearing-plan.md §9).

Main quest är en egen linje, skild från Stone Watchers, Wizard Order, Oak Folk och borgmästarnas quester.

## Beslutat

1. **Spawn Spirit** ger första steget: *"Hitta Eldrin. Han kan berätta mer."*
2. **Eldrin**, en gammal vis grå gubbe: en ny NPC som bara finns på en plats i världen, i ett eget hus inom 500 block från world spawn.
3. Han berättar om världens hemligheter och hot: Stone Watchers, Wizard Order, folket vid Ancient Oak, Villagers och historier
   om staden långt härifrån (Capital, som heter **Kingsreach**).
4. Han säger att vi behöver hjälp av dem han nämnt för att kunna ta oss till Capital.
5. Han ber oss hitta **Kungen** och berätta om en profetia: **The World Eater** är på väg att väckas till liv.

## The World Eater (beslutat)

En myt om en enorm drake som härskade över världen för 10 000 år sedan. Profetian säger att den är på väg att väckas till liv.

## Vägen till Capital (beslutat)

- I dag kommer man dit genom Wizard Order: sista uppgiften teleporterar spelaren till Mage Guild inne i staden.
- **Borgmästarna** är en andra väg. Efter **del 5** av en borgmästares quest-linje får samtalsrutan en ny knapp om Capital:
  åt vilket håll den ligger och hur man tar sig dit.
- **Om det går:** vägbeskrivningen blir en kedja. *"Följ [vägen] mot [staden], de kan berätta mer."* Borgmästaren där pekar
  vidare till nästa stad, tills man är framme. Kräver att spelet läser vilka vägar och städer som leder mot Capital.

### Går kedjan att bygga? (undersökt i koden 2026-12-07, inget körts)

Ja, medelsvårt. Vägnät och stadsnamn går att räkna ut från seeden utan att ladda chunks. Det som krävs:

- **Vägarna har inga namn.** Borgmästaren säger väderstreck: *"Följ vägen västerut mot [staden]."*
- **De flesta städer ligger på en avstickare** till en huvudväg, så ett hopp kan bli *"ta vår väg och sväng västerut vid korsningen"*.
- **Alla städer är inte förbundna** med Capital (hav, vägar som inte gick att dra). Då behövs en reservreplik: riktning och avstånd, eller att man måste över havet.
- **Beräkningen måste ske i bakgrunden** (gissningsvis sekunder), annars hackar servern.
- Mät med `RoadMap` på några seeds hur många städer som faktiskt når Capital, innan kedjan byggs.

*(förslag)* Bygg i två steg: först knappen med riktning och avstånd till Capital, sedan kedjan ovanpå samma knapp.

## Byggt (v0.374.0)

- **Eldrin** (`people.Eldrin`): grå trollkarlsmodell, hör inte till Orden, kan inte skadas.
- **Huset** (`worldgen.EldrinHouse`): byggs i nya världar 150–450 block från monumentet, mitt i en chunk. I gamla världar:
  `/structure eldrin` (väljer en plats nära spawn, hoppar över mark som spelare använt). Chunken och de åtta runt den är skyddade mot monster. Blocken i skyddet går varken att bryta eller bygga över (som vid world spawn); creative och op kan.
- **Spawn Spirit** nämner Eldrin i introt och säger vid samtal åt vilket håll huset ligger.
- **Borgmästarknappen** "The Capital": efter fem quester för en stad har alla borgmästare den. Den ger riktning och avstånd.
- **Quest-sidan:** egen flik Main Quest (The Called, The Old Man's Tale, Word for the King, Every Mayor Knows).
- **Inte byggt:** vägkedjan mellan borgmästarna, Kungens svar (Word for the King går inte att klara än).

## The Ward's Curse (beslutat 2026-12-10)

**Byggt 2026-12-10 (feat/ward-curse):** stegen **A Light Gone Out** (hitta en Snuffed Warden's Lantern i en Warden's Coffer),
**Rekindled** (Spawn Spirit tänder den, men först vid total nivå 100 i skills; under det nekar hon vänligt och säger
hur långt det är kvar) och **Beyond the Ward** (gå ut med tänd lykta) ligger mellan The Old Man's Tale och
Word for the King. Steget med Old Aldric i Lindholt byggs i feat/lindholt: det kopplas in via `WardCurse.toldByAldric` och
TODO-raden i `scripts/gen_advancements.py` (blir förälder till A Light Gone Out). Wizard Orders teleport hem kräver tänd
lykta om målet ligger utanför muren; någon teleport till Kingsreach finns inte än.

Ingen spelare kan lämna The Warded Wood utan en tänd **Warden's Lantern**. Det läggs **först** i main quest:
Spawn Spirit → Eldrin → **Old Aldric i Lindholt** berättar om muren och förbannelsen → hitta en Snuffed Warden's Lantern i
en Warden's Coffer i murens torn → **Spawn Spirit tänder den** → man kan gå ut. Förbannelsen bryts aldrig. Allt detaljerat i
`wardens-clearing-plan.md` §9–10.

**Inga städer och inga wizards innanför muren** (beslutat). Allt som behövs till Steel Age finns ändå inne i skogen. Folken
Eldrin skickar en till (Wizard Order, städerna, Kingsreach) ligger alltså utanför, och lyktan måste komma före dem.
Wizard Orders teleport till Mage Guild i Kingsreach kräver därför att spelaren redan har en tänd lykta.

## Steg *(förslag)*

| Steg | Mål | Klart när |
|---|---|---|
| 1 | Hitta den gamle | Första samtalet med honom |
| 2 | Få hjälp av folken | Se öppen fråga 1 |
| 3 | Ta dig till Capital | Spelaren når porten |
| 4 | Berätta profetian för Kungen | Samtal med Kungen |

- Questen syns på quest-sidan från välkomstintrot, överst i vänsterlistan.
- Framstegen delas inom spelarens tribe, som de andra quest-linjerna.
- Advancement för varje steg.

## Vad som redan finns att bygga på

- Capital ligger 3 600–7 400 block från spawn, portarna är låsta och kaptenen säger att staden är stängd.
- Kungen finns i slottet (`CapitalCourt`) och säger i dag att audiensen är stängd.
- Samtalsskärmen (`TribeDialog`) och quest-sidans NPC-rader (`QuestSync`).
- Monumentet vid world spawn placerar redan en unik struktur och en unik NPC.

## Öppna frågor

1. **Vad ska varje folk bidra med för att vi ska komma till Capital?** *(förslag: en sak var, till exempel ett sigill, som
   tillsammans öppnar porten. Hur långt i deras egna quest-linjer man måste ha kommit bör vara kort, annars blir main quest
   väldigt lång.)*
2. **Start i öken, snö eller djungel:** de spelarna hamnar långt från world spawn och därmed från gubben. *(förslag: Spawn
   Spirit pekar ut riktning och avstånd, och quest-sidan visar det.)*
3. **Hur hittar man huset?** *(förslag: rök från skorstenen och en stig från monumentet)*
4. **Efter profetian:** vad händer när Kungen har fått höra den?

## Slottets port (v0.395.0)

- De två hallebardiererna vid yttre porten (`CapitalCastleFolk.gateKeeper`) stoppar den som saknar pass: spelaren flyttas tillbaka ut ur passagen och vakten öppnar samtalsrutan *"State your business"* med knappen *"I must speak with the King"*.
- Svaret: han kan inte släppa förbi någon utan ett papper underskrivet av högre rang. Spelaren får själv lista ut hur man får det.
- Passet är än så länge en spelar-tagg, `capital_castle_pass` (`/tag <spelare> add capital_castle_pass`). Det riktiga pappret och vägen dit är **inte byggt**.
- Creative och spectator släpps igenom. Befintliga världar: `/capital rebuild` för att få in flaggan på vakterna.
