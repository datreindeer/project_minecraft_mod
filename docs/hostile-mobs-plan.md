# Fientliga varelser: plan

Mål: mer fara **på dagen**, och fiender som beter sig olika. Byggs en i taget, i den här ordningen (beslutat 2026-12-16).

## Regler för alla
- Ovanliga men farliga. Aldrig i Capital, i en stad, på World Spawn eller innanför The Old Ward (`CapitalNoMonsters`,
  `SpawnGround` och `WardCalm` bromsar redan naturliga spawns; egna spawnare ska använda `EntitySpawnReason.NATURAL`).
- Varje attack har en tydlig förvarning och går att undvika. Alla går att besegra utan båge.
- Utseende: tydligt ansikte, glöd där det betyder något, en kulörton.
- Varje varelse får spawn egg, loot, advancement, gametest och registertext (sv + en).

## 1. Mother Phantom (miniboss)
Kod: `hostile/`, klient `client/hostile/`, data och texturer `scripts/gen_mother_phantom.py`.
- **Var och när:** dagtid, berg och öppna slätter (taggen `mechanical:has_mother_phantom`), minst 1000 block från 0,0, under
  öppen himmel. Varje minut 1 på 40 per spelare, aldrig två inom 256 block. Hon kommer flygande med ett skri.
- **150 liv**, boss bar, 8–9 block mellan vingspetsarna, skugga på marken under henne.
- **Ungarna:** 6–8 vanliga phantoms som inte brinner så länge hon lever. De cirklar runt henne; högst 2 (fas 2: 3) anfaller
  samtidigt. När hon dör fattar de eld.
- **Phantom Fangs:** gapet öppnas och lyser (1,2 s), sedan 5 spjut (fas 2: 8), 6–7 skada styck. De siktar på där man står, så
  man undviker genom att springa åt sidan. Missar sitter i marken i 4 s.
- **Dykning:** hon stannar i luften och skriker (1,5 s), låser platsen och dyker (12 skada). Missar hon ligger hon på marken
  i 4 s (fas 2: 3 s): chansen för närstrid. Fas 1: var tredje attack. Fas 2 (under halva livet): varannan.
- Når hon inte spelaren på en minut (inomhus, under tak) ger hon upp och flyger iväg.
- **Loot (kroppen styckas):** Raw Phantom Hide, Phantom Membrane och alltid en **Mother's Fang** → **Fang Spear**.

## 2. Bandits
Grupper om 3–5 längs vägar och i små läger, dag och natt: Bandit (yxa/klubba), Bandit Archer, ibland en Bandit Leader.
Inte `Monster` i koden (då skulle de vara rädda för eld). Ledaren kräver coins först: betala eller slåss. Dör ledaren flyr
resten. Loot: coins, mat, vapen, stulet gods. Hänger ihop med `world-structures-plan.md` (brända vagnar, plundrade läger).

## 3. Necromancer
Sällsynt, vid ruiner och gravhögar, dag och natt. Huva, benstav, glödande ögon och händer. Kallar upp 2–3 skelett eller
zombies som inte brinner; de faller ihop när Necromancern dör. Skjuter svaga bolts och håller avstånd. Loot: Arcane Dust,
runor, liten chans på benstaven.

## 4. Goblins och Gargoyle
- **Goblins:** små tjuvar i flock i skogen. Snor ett föremål och springer; man får tillbaka det om man hinner ikapp.
- **Gargoyle:** ser ut som en staty vid ruiner tills man vänder ryggen till.

## 5. Zombies (önskat 2026-12-16, gås igenom senare)
Antingen byta ut dem mot andra monster eller göra dem bättre: egna animationer och flera modellvarianter. Gå igenom
tillsammans med användaren innan något byggs.

## Senare (inte beslutat)
Harpy (klippor, lyfter och släpper), Barrow Wight (vaknar när man plundrar en gravhög), Wyvern (eget projekt).
