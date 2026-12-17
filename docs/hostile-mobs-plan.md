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
  samtidigt. Då och då (i snitt var tolfte sekund) föder hon en ny, aldrig fler än 8 samtidigt. När hon dör fattar de eld.
- **Phantom Fangs:** gapet öppnas och lyser (1,2 s), sedan 5 spjut (fas 2: 8), 6–7 skada styck. De siktar på där man står, så
  man undviker genom att springa åt sidan. Missar sitter i marken i 4 s.
- **Dykning:** hon stannar i luften och skriker (1,5 s), låser platsen och dyker (12 skada). Missar hon ligger hon på marken
  i 4 s (fas 2: 3 s): chansen för närstrid. Fas 1: var tredje attack. Fas 2 (under halva livet): varannan.
- Hon **despawnar aldrig** (bara Peaceful tar bort henne). Når hon inte spelaren på en minut (inomhus, under tak) flyger hon
  tillbaka till sin jaktmark och anfaller igen när hon ser någon inom 64 block.
- **Loot (kroppen styckas):** Raw Phantom Hide, Phantom Membrane och alltid en **Mother's Fang** → **Fang Spear**.
- **Magi (v0.449.0):** alltid en **Phantom Eye** (magisk gem för Wind, bara Castle Arcane Staff Bench) och 3–5 **Rune of the Brood**
  (Brood Call: 2–3 Brood Spirits jagar åt dig i 15 s, `magic/BroodSpirit.java`). 15 % chans på **Rune of Gale** när en spelare dödar henne.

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

## 5. Draugr (byggt 2026-12-16)
Zombies byts ut mot **Draugr**, nordiska gengångare. I koden är de kvar som `minecraft:zombie`, så Blood Moon-horder, smygare,
jakt, loot och advancements fortsätter fungera. Egna modeller, rörelser och attacker:
- **Draugr** (vanlig zombie): krokig, släpar ena benet, kastar sig fram i attacken. Kroppsvarianter: saknad arm, öppna
  revben, skägg, hjälm, päls.
- **Draugr Brute**: stor och bred, slår näven i marken så att man knuffas bort.
- **Gaunt**: lång och mager, springer på alla fyra och hoppar.
- **Draugr Warrior** (ersätter Clubber): rostigt vapen och trasig sköld som blockerar framifrån.
- **Crawler**: en Draugr som tar mycket skada kan tappa benen och fortsätta krypa.
- Animationer: gräver sig upp ur marken, vädrar, vacklar när de träffas, faller på olika sätt, slår sönder facklor.
- Ungefär en tredjedel färre vanliga nätter, var och en farligare. Blood Moon lika full. Inga baby zombies.
- Ordning: A) Draugr med varianter och animationer, visa bild. B) Brute, Gaunt, Warrior, Crawler. C) Husk (torr ökenvariant),
  Drowned (**Draug** med sjögräs), Zombie Villager.

## 6. Magiska nattmonster (byggt 2026-12-16)
Idag är det i praktiken bara Enderman som ger magiska föremål en vanlig natt. Vanliga nattmonster släpper runor i 1 % av
fallen (`magic/RuneDrops.java`), och folkloreväsen är sällsynta. Önskemål: fler magiska monster ute på natten.
Godkänt 2026-12-16. Detaljer: `docs/ages/01-stone-age.md`, "Nattens magi". Necromancerns benstav blev inte av: stavar byggs av delar
(`magic/Staffs.java`), så en färdig stav skulle behöva en egen sort.
- **Necromancer** (steg 3) flyttad hit: kallar upp Draugr som faller ihop när Necromancern dör. Arcane Dust, Rune of the Grave.
- **Runic Draugr**: sällsynt Draugr med lysande runor ristade i huden, kastar en runa. Arcane Dust, liten chans på en runa.
- **Mara**: mardrömsväsen, en svart rökgestalt som dras till den som sover och mattar sinnet. Rune of Mind, Rune of Shade.
- **Gast**: osalig ande som går genom väggar och skriker så att man saktas ned. Rune of Gale, Arcane Dust.

## Senare (inte beslutat)
Harpy (klippor, lyfter och släpper), Barrow Wight (vaknar när man plundrar en gravhög), Wyvern (eget projekt).
