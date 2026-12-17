# Magi i modet

Hur magin används: element, spells, skada, effekter och partiklar. Tillverkning av stavar och runor ingår inte (se `staff-crafting-plan.md`). Siffrorna är grundvärden ur koden 2026-12-13. Skada anges i HP (2 HP = 1 hjärta).

## Så fungerar det

### Kontroller

| Handling | Resultat |
|---|---|
| Högerklick | Stavens grundspell (ett kast) |
| Håll högerklick | Grundspell av typen kanal |
| Shift + högerklick | Runans specialspell |
| Shift + scroll (eller tangenten för runbyte) | Byter runa, om staven har två |

### Mana
- Vaknar första gången du har ett magiskt föremål (Arcane Dust eller Moonwood) i inventoryt. HUD-klotet tonar in.
- Max 30. +5 vid MAGIC 10, 20, 30, 40, 60, 70, 80, 90, +10 vid 50 och +20 vid 100 (100 totalt). Staven lägger till mer.
- Regen 0,5/s, +0,5 % per MAGIC-level, plus stavens regen. Moonstone-stavar regenererar dubbelt på natten.
- **Blood-spells kostar HP i stället för mana** och vägrar om du skulle få under 1 HP kvar.

### Skada

`bas × (1 + power/10) × (1 + affinity%/100) × (1 + spell power-perken)`

- Power och affinity kommer från staven. Spell power-perken ger +0,5 % per MAGIC-level.
- Cooldown minskas av stavens Cooldown %, högst 50 %.
- Skadan är en egen typ ("spell"). Soul Wisp går dessutom genom rustning.

### Regler
- Varje kast, och varje sekund kanal, kostar 1 durability.
- En kanal kräver mana för en halv sekund för att starta. Den bryts om mana tar slut eller om du tar 4 HP eller mer i en träff (då 1 s cooldown).
- För lite mana ger en "fizzle": rök, gnistor och 0,5 s paus.
- Inga spells bryter eller tänder block. Water Jet släcker eld, och Frost Nova fryser vatten tillfälligt.
- Area-spells träffar inte dig, din ridning, dina tama djur eller spelare som PvP skyddar.
- MAGIC XP: mana/5 när en spell träffar något levande. Dödar du med en spell får du max HP/2, dubbelt för magiska varelser.

## Element

12 bas-element och 7 högre. De högre räknas först från MAGIC 50.

| Element | Färg | Grundspell |
|---|---|---|
| Fire | `#E8542A` | Fireball |
| Water | `#3A78E0` | Water Jet |
| Ice | `#9ED8F2` | Ice Shard |
| Earth | `#8A6238` | Stone Spike |
| Wind | `#D4EAD2` | Gust |
| Lightning | `#F4EC8A` | Chain Spark |
| Nature | `#4CAE48` | Thorn Lash |
| Light | `#F0C040` | Sunbeam |
| Shadow | `#5A2E78` | Shade Bolt |
| Death | `#8A9A7A` | Life Drain |
| Blood | `#8E1626` | Blood Lance |
| Arcane | `#A060E8` | Arcane Beam |
| Rift (hög) | `#C0306A` | Unmaking Beam |
| Soul (hög) | `#7AE0D8` | Soul Wisp |
| Mind (hög) | `#E08AE8` | Daze |
| Celestial (hög) | `#C8D8FF` | Starfall |
| Moon (hög) | `#B4C8F0` | Moonbeam |
| Dawn (hög) | `#FFB070` | Dawnlight |
| Ember (hög) | `#FF7A1E` | Ember Stream |

## Grundspells: kast

| Spell | Element | Kostnad | Cooldown | Skada | Räckvidd | Effekt |
|---|---|---|---|---|---|---|
| Fireball | Fire | 10 mana | 1,5 s | 5 | projektil | Brinner 5 s. Explosion 2,5 block: upp till halv skada, brinner 3 s, knuff. Slocknar i vatten |
| Ice Shard | Ice | 6 | 0,8 s | 3,5 | projektil | Slowness II 3 s och frost |
| Stone Spike | Earth | 9 | 1,4 s | 4,5 | 14 | Stenspetsar ur marken (radie 1,3) som kastar upp målen |
| Gust | Wind | 7 | 1,5 s | 1,5 | kon 6 | Hård knuff. Du får Slow Falling 2 s |
| Chain Spark | Lightning | 10 | 1,6 s | 4 | 16 | Hoppar till 3 mål till (inom 6 block), ×0,7 per hopp |
| Thorn Lash | Nature | 7 | 1 s | 3,5 | 10 | Poison I 4 s |
| Shade Bolt | Shadow | 8 | 1,2 s | 4 | projektil | Blindness 2 s |
| Blood Lance | Blood | 3 HP | 1,5 s | 7 | kort, snabb projektil | Wither I 2 s, blodstänk |
| Soul Wisp | Soul | 9 mana | 1,8 s | 5 | långsam, målsökande (16) | Går genom rustning |
| Daze | Mind | 8 | 2 s | 1 | 16 | Nausea och Slowness III 3 s. Mobben tappar sitt mål och irrar |
| Starfall | Celestial | 20 | 5 s | 9 | 24 | Stjärna från himlen, radie 3 (minst 40 % skada i kanten), knuff. Kräver öppen himmel |

## Grundspells: kanaler

Skadan delas ut i pulser två gånger i sekunden.

| Spell | Element | Kostnad/s | Skada/puls | Räckvidd | Effekt |
|---|---|---|---|---|---|
| Arcane Beam | Arcane | 12 | 1,5 | 16 | Ren stråle |
| Life Drain | Death | 10 | 1,25 | 12 (håller till 14) | Läker dig med 50 % av skadan |
| Water Jet | Water | 8 | 0,75 | 8 | Knuffar stadigt, släcker eld på mål, block och dig |
| Sunbeam | Light | 10 | 1,25 (×2 mot ljusskygga) | 14 | Glowing |
| Unmaking Beam | Rift | 18 | 3 | 16 | Tar 0,25 HP av dig per puls, bryts innan du når under 1 HP |
| Moonbeam | Moon | 10 | 1,5 (×0,6 dag, ×1,5 natt, ×2 fullmåne) | 14 | Starkare i månljus |
| Dawnlight | Dawn | 12 | 2 (×1,5 gryning och skymning) | radie 4 runt dig | Läker dig, spelare och husdjur 0,5 HP per puls. Bränner ljusskygga |
| Ember Stream | Ember | 12 | 2 | kon 6 | Brinner 4 s. Skadan fungerar även i vatten och regn |

"Ljusskygga" är odöda, Bog Body, Dune Wraith, Rifts varelser och Corrupt Watcher (taggen `fears_light`).

## Runor (specialspells)

- Kräver MAGIC 10. En runa från Novice-bänken förbrukas vid varje kast (Rune Pouch först, sedan inventoryt). En från Arcane-bänken är permanent.
- Runed Core (MAGIC 75) ger staven en andra runplats.
- Passar runan stavens element: ×1,25 skada och ×0,75 kostnad. Annars ×1,25 kostnad.
- Cooldown ligger på runan, så den löper vid sidan av stavens.
- Varje träffande kast ger 15 MAGIC XP. Runspell-thrift-perken ger 10/20/30 % chans (level 30/60/90) att en Novice-runa inte förbrukas.

| Runa | Spell | Passar | Kostnad | Cooldown | Skada | Vad den gör |
|---|---|---|---|---|---|---|
| Flame | Flame Burst | Fire, Blood, Ember | 14 | 6 s | 7 | Eldkon 7 block, brinner 5 s |
| Frost | Frost Nova | Ice, Water | 16 | 10 s | 4 | Ring radie 5: Slowness III 4 s, frost, fryser stilla vatten |
| Light | Dawnflare | Light, Dawn, Nature | 16 | 15 s | 1,5 (×2) | Liten sol som hänger 30 s, lyser (15) och bränner ljusskygga inom 6 varje sekund |
| Ward | Warding | Earth, Arcane | 18 | 20 s | – | Sköld som tar 8 skada (skalas med staven) i 6 s |
| Storm | Thunderclap | Lightning, Wind | 18 | 12 s | 4 | Radie 5,5: kastar bort och stunnar 1,5 s |
| Gale | Updraft | Wind, Water | 14 | 12 s | 0,75 / 0,25 s | Virvel 5 s (radie 2,5, höjd 7) som lyfter fiender och dig. Shift håller dig på marken |
| Stone | Quake | Earth | 16 | 12 s | 1,25 / 0,5 s | 4 s, radie 3,5: bara de på marken, Slowness II och små kast |
| Growth | Bramble Field | Nature | 16 | 15 s | 0,75 / 0,5 s | 6 s, radie 3: håller fast och förgiftar |
| Shade | Veil | Shadow | 14 | 15 s | 2 | Radie 6: Blindness 5 s, mobbar tappar sitt mål |
| Grave | Withering Ground | Death, Soul | 16 | 15 s | 0,75 / 0,5 s | 8 s, radie 3: suger liv |
| Blood | Blood Rite | Blood | 4 HP | 12 s | 8 | Radie 4,5: Wither I 3 s |
| Mind | Mind Snare | Mind | 16 mana | 15 s | 0,5 / 1 s | 5 s, radie 3: förvirrar |
| Brood | Brood Call | Wind, Shadow, Soul | 20 | 30 s | 1,5 per bett | 2 andar (3 om runan passar) jagar i 15 s: den du tittar på, den du slåss med, den som är ute efter dig |

Zoner (Updraft, Quake, Bramble, Withering, Mind Snare) läggs på marken där du tittar, upp till 14 block bort, och försvinner om du dör eller byter dimension.

## Partiklar

Modet har tre egna, som färgas per spell: **glow** (kärnor, strålar, utbrott), **spark** (glittrande gnista) och **shard** (tumlande skärva). Under ett kast i första person krymps eller hoppas partiklar nära ögat över.

| Spell | Utseende | Vanilla-partiklar |
|---|---|---|
| Fireball | Vitgul kärna, orange kropp, röd kant; explosion | flame, lava, smoke, large smoke |
| Ice Shard | Tunn isnål, frostskärvor | snowflake, snowball |
| Arcane Beam | Vit-violett kärna med två indigoslingor | – |
| Life Drain | Hängande grön-svart sträng, röda livspärlor mot dig | sculk soul |
| Stone Spike | Stenspetsar av markens bergart, reser sig och sjunker | block, dust pillar, poof |
| Gust | Fyra spiraler av blek luft | gust, small gust |
| Chain Spark | Taggiga förgrenade blixtar | electric spark |
| Thorn Lash | Grön piska med tornar och löv | tinted leaves |
| Shade Bolt | Nästan svart klump med violett glimt | smoke, reverse portal, squid ink |
| Water Jet | Vattenstråle som hänger lite, skum och stänk | splash, falling water, cloud |
| Sunbeam | Vitguld stråle med ringar av ljus | smoke (på ljusskygga) |
| Blood Lance | Hård röd spets, droppar | blod |
| Soul Wisp | Fladdrande cyan själslåga | soul fire flame, soul |
| Daze | Rosa vågor, stjärnor runt huvudet | – |
| Unmaking Beam | Skakig crimson och svart stråle, sprickor vid träffen | block, smoke |
| Starfall | Fallande stjärna, ljuspelare och guldring | end rod, firework |
| Moonbeam | Kylig silverblå stråle med måndamm | – |
| Dawnlight | Ljuspelare runt dig och ring på marken | smoke |
| Ember Stream | Vrålande eldkon, bubblor under vatten | flame, lava, smoke, bubble |
| Flame Burst | Bred eldkon med klumpar | flame, lava, smoke |
| Frost Nova | Köldvägg och två ringar isspetsar | snowflake |
| Dawnflare | Vit blixt, strålar, klot med kretsande stoft | smoke |
| Warding | Runcirkel som blir ett skal runt dig | – |
| Thunderclap | Blixt uppifrån och ring av ljusbågar | electric spark |
| Veil | Rullande mörkervägg med ögon | – |
| Blood Rite | Femuddig blodstjärna som brister | blod, nether wart-spetsar |
| Updraft | Virvlande pelare | tinted leaves, small gust |
| Quake | Glödande sprickor, stenflak | block |
| Bramble Field | Tornrankor i bågar | tinted leaves, block |
| Withering Ground | Mörk pöl med benklor | soul, ash |
| Mind Snare | Snurrande spiral i en bur av trådar | – |
| Brood Call | Lysande genomskinliga små phantoms med glödspår | soul |

Alla spells har egna ljudnamn (`mechanical:spell.<namn>.*`). Tills egna ljudfiler finns pekar de på vanilla-ljud.

## Magiska föremål utan mana

### Rift-stavar
Högerklick träffar det du tittar på. Inget mål kostar inget.

| Stav | Skada | Cooldown | Räckvidd | Användningar | Effekt | Partiklar |
|---|---|---|---|---|---|---|
| Cinder Staff | 5 | 3 s | 16 | 250 | Brinner 6 s | flame, smoke, lava |
| Staff of Chains | 2 | 5 s | 20 | 250 | Drar målet till dig, Slowness III 3 s | grå dust-länkar, soul |
| Sunless Staff | 12 | 8 s | 32 | 150 | Glowing 8 s, Blindness 3 s | guldkärna med svarta slingor, ett öga på målet |

### Rift-vapen och rustning
- **Thirsting Blade:** läker 25 % av skadan.
- **Gaolbreaker:** drar den slagna till dig.
- **Eyepiercer:** Glowing och Weakness 8 s.
- **Sunless-rustningen** (hela setet): immun mot Darkness, Blindness och Wither.

### Verdant Staff (Oak Folk)
Högerklick på sapling eller gröda ger bone meal-effekt. 32 laddningar, 5 s cooldown, laddas om av en natt på ett Offering Altar. Gröna dust-partiklar.

## Magi hos NPC:er och monster

| Vem | Magi |
|---|---|
| Wizard | Höjer staven och skjuter en liten eldboll mot monster (tänder inga block), var 2,5–4 s. Staven glöder med end rod |
| Stone Watchers | Stråle i stenens färg som dödar ett monster direkt. Slår du en väktare: knuff, 6 magisk skada, Blindness 4 s, Slowness II 7 s, och den blinkar bort |
| Chain Wraith | Kedja som drar in dig (2 skada, var 5,5 s) |
| Eye Acolyte | Blick som bränner: 5 magisk skada och Glowing 5 s (var 3,5 s, upp till 22 block) |
| Gatewarden | Markslag: 7 skada och kast (var 6,5 s) |
| Rift-bossen | Svepande eldblick (6 skada och brinner, göm dig bakom pelare). Fas 3: pulser (2 skada på dem som står på marken) och en laddad smäll (16) som bryts om han tar nog med skada. Välter pelare och kallar vakter |
| Mage Guild-magiker | Bara utseende, inga strider. Pyromancer: small flame. Cryomancer: snowflake. Stormcaller: electric spark. Geomancer: ash. Illusionist och Healer: end rod. Summoner och Warden: witch. Övriga: enchant |
