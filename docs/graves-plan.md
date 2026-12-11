# Gravsten och spökform (#38)

Beställt av användaren 2026-12-11. Det markerade *(förval)* är Claudes val där inget sades.

**Status:** byggt v0.431.0 (`graves/Graves`, `graves/Gravestone`, `client/GhostClient`, `scripts/gen_graves.py`, test `GraveTest`).
Spökformen hålls i minnet (som Downed): loggar man ut slutar den, graven står kvar.

## Användarens krav
- När man dör hamnar allt man bar i en **gravsten** där man dog.
- Efter respawn är man i **spökform**: en spökmodell på spelaren, svävar lätt, ingen fallskada. Spökformen försvinner om
  man skadas eller interagerar med block (eller annat).
- I spökform syns en **stig av partiklar** som visar vägen till graven. Bara man själv ser den, och bara i spökform.
- Graven **kan inte gå sönder**. Bara ägaren kan högerklicka och få tillbaka sina saker; då försvinner gravstenen.

## Bygger på
- `clan/Downed`: "spirit" efter respawn finns redan (mobs ser en inte, slutar vid slag/use). Spökformen byggs **på den**,
  inte bredvid.
- `rift/Rift`: Riftens egen grav vid stenen. Död i Riften behåller den; den nya graven gäller allt annat.
- `equipment/Equipment.dropOnDeath`: buren utrustning hamnar bland dropparna (Warden's Lantern stannar i Charm-platsen).

## Förval
- *(förval)* Graven tar **alla droppar** (inventory, rustning, utrustningsplatser) och **XP** (det vanilla skulle släppa).
  keepInventory, creative och död i Riften: ingen grav.
- *(förval)* Plats: där man dog. I vätska, void eller där blocket inte får plats: närmaste fria plats på fast mark i
  närheten (i void: över närmaste mark, annars vid världens botten + 1 på en egen sten).
- *(förval)* Saker tillbaka: rustning och utrustning till sina platser om de är tomma, resten i inventoryt, överskott
  släpps vid graven.
- *(förval)* Spökformen startar efter varje död som lämnar en grav (även om man vaknar i sängen), och har **ingen
  tidsgräns** så länge graven finns. Utan grav: som i dag (spirit utan säng, 2 min).
- *(förval)* Flera gravar kan finnas; stigen leder till den senaste i samma dimension.
- *(förval)* Stigen: lätta prickar längs marken från spelaren mot graven, cirka 32 block fram, uppdateras när man rör sig.
- Spökmodellen följer `entity-style`: genomskinlig, blåvit glöd vid huvud och händer, upplöst nertill.
- Gravstenen följer `quality-bar`: en gammal huggen sten med mossa och jord framför, inte en grå kub.
- Advancement: "Back for What Was Mine" (hämta sina saker ur graven) i stone_age-fliken.

## Tester
- Döden fyller graven med alla droppar och XP; inget ligger kvar på marken.
- Graven går inte att bryta; en annan spelare får inget.
- Ägaren får tillbaka allt (rustning på plats), graven försvinner.
- Spökformen slutar vid skada och vid högerklick på block; fallskada nollas i spökform.
- Ingen grav med keepInventory eller i Riften.
