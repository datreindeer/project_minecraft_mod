# Staff crafting: Novice Staff Maker's Bench (plan, 2026-12-11)

Status: **bara plan** (uppdaterad 2026-12-11 med runor, reparation och gem-bänkar). Ingen kod än. Mana och spells finns inte i modden ännu (bara skillen `MAGIC`, max nivå 100).
Den här planen bestämmer bänkar, stats och dynamisk textur. Ett eget magisystem (mana och spells) är fas 3.

## Idén i korthet

- Alla funktionella **Castle Arcane**-block (Castle Arcane Staff Bench, Castle Arcane Gem Bench och senare fler) kräver
  att spelaren är medlem i Wizard Order (`Wizards.guildMember(player)`, attachment `mechanical:mage_guild`). Andra spelare
  får meddelandet *"Only sworn members of the Wizard Order may work this bench."*
- Varje Arcane-bänk får en **Novice**-variant som vem som helst kan bygga. Den är tydligt sämre.
  Den första är **Novice Staff Maker's Bench**.
- Staffs är **dynamiska**. Stats och textur bestäms av delarna, på samma sätt som `tool_parts` i Tool Station och ArrowParts.

## Novice Staff Maker's Bench

GUI i stil med Fletching Table, med fyra inputs i ett Y och en output till höger:

```
   [Gem]   [Dust]
       \   /
       [Log]   ──►  [Staff]
       [Log]
```

| Slot | Tar emot | Ger |
|---|---|---|
| Nedre två | Valfri **rough log** (alla 40 träslag, får blandas) | Magi-stats och durability. Värdet är medel av de två loggarna |
| Övre vänster | En **cut** gem (Cut Ruby, Polished Agate …) eller en **flawless** gem, tier 1–4 | Stavens **element** (magikategori) och stats |
| Övre höger | **Arcane Dust** (×0.8) eller **Superior Arcane Dust** (×1.2). Fler dusts kommer | Multiplikator på alla magi-stats |

- **Alla fyra slots måste fyllas.** Annars blir det ingen output.
- Rough gems tas inte emot. De måste först slipas på Lapidary Wheel.
- Magiska gems (Bleedstone, Duskglass, Grave Onyx, Eyestone) och Wizards stones (Seer's Eye, Emberheart, Dawnstone,
  Nightglass, Starfall Shard) passar **bara** i den riktiga Arcane-bänken. Det är en av sakerna som gör den bättre.
- **Novice craftsmanship:** allt från Novice-bänken får cirka **×0.6** på magi-stats och **×0.75** på durability (exakt värde skalar med crafterns MAGIC-nivå, se MAGIC-skillen).
  Castle Arcane Staff Bench ger ×1.0 och tar magiska gems. Senare kan den få en femte slot (rune eller core).
- **Bronze Age.** Recept: 2 Bronze Plate, 1 Bronze Tool Rod, 4 valfria planks, 1 Arcane Dust och 1 Polished Clear Quartz.
  Arcane Dust droppar från endermen när de styckas (Superior Arcane Dust från Ember Enderman), med 10 % chans per
  Moonwood-block som huggs igenom (v0.425.0), och Wizards säljer den.

## Stats

| Stat | Vad det gör (när magisystemet finns) |
|---|---|
| Magic Power | Grundskada och styrka för spells |
| Max Mana | Läggs på spelarens manapool |
| Mana Regen | Mana per sekund |
| Element affinity | +% styrka för spells av det elementet |
| Cooldown | −% cooldown på cast-spells (och special spells). Max −50 %. Påverkar inte channeling |
| Durability | Antal casts innan staffen går sönder. Grunden kommer från trä. Dust och bänk multiplicerar den som alla andra stats |

**Element:** 12 grundelement och 7 high-end element. Se avsnittet Element.

### Uträkning

```
trä     = medel(logg1, logg2)                       // magi-stats + durability
gem     = gemens stats (flawless: se nedan)
magi    = (trä + gem) × dust × bänk (novice 0.6, arcane 1.0)
dur     = trä.durability × dust × bänk (novice 0.75, arcane 1.0)
element = gemens primära element (+ flawless sekundära) + träets affinities
```

Exempel med Novice-bänken: Moonwood + Moonwood, Cut Ruby och Superior Arcane Dust (utan Rubyns lutning):
Magic Power (6+7)×1.2×0.6 = **9.4**, Max Mana (60+40)×1.2×0.6 = **72**, Mana Regen 1.0×1.2×0.6 = **0.72/s**,
Fire +25 % och Arcane +20 % (×1.2×0.6 → Fire +18 %, Arcane +14 %), durability 350×1.2×0.75 = **315**.

## Träslag (rough logs)

Moonwood är bäst. Träd med folklore-magi kommer sedan, och fruktträd ger nästan bara durability.

| Trä | Magic Power | Max Mana | Regen/s | Affinity | Durability |
|---|---|---|---|---|---|
| **Moonwood** | +6 | +60 | +1.0 | Moon +15 %, Arcane +10 % (Moon räknas bara från MAGIC 50) | 350 |
| Yew | +4 | +20 | +0.3 | Death +15 % | 450 |
| Rowan | +3 | +30 | +0.5 | Light +15 % | 380 |
| Ash | +3 | +25 | +0.4 | Lightning +10 %, Wind +10 % | 420 |
| Dark Oak | +3 | +15 | +0.2 | Shadow +15 % | 460 |
| Pale Oak | +3 | +20 | +0.2 | Death +10 %, Shadow +5 % | 320 |
| Walnut | +3 | +15 | +0.1 | – | 420 |
| Hazel | +2 | +40 | +0.6 | Arcane +10 % | 300 |
| Willow | +2 | +30 | +0.5 | Water +15 % | 250 |
| Oak | +2 | +15 | +0.2 | Earth +15 % | 480 |
| Pomegranate | +2 | +10 | +0.2 | Blood +15 % | 260 |
| Alder | +1 | +20 | +0.3 | Blood +10 %, Water +5 % | 300 |
| Linden | +1 | +25 | +0.7 | Nature +10 % | 280 |
| Wild Apple | +1 | +25 | +0.4 | Nature +5 %, Light +5 % | 260 |
| Olive | +1 | +20 | +0.4 | Light +10 % | 400 |
| Birch | +1 | +15 | +0.3 | Light +10 % | 240 |
| Aspen | +1 | +15 | +0.3 | Wind +15 % | 220 |
| Poplar | +1 | +10 | +0.2 | Wind +10 % | 240 |
| Cherry | +1 | +20 | +0.3 | Wind +10 % | 260 |
| Pine | +1 | +15 | +0.2 | Ice +10 % | 300 |
| Spruce | +1 | +15 | +0.2 | Ice +15 % | 340 |
| Acacia | +1 | +10 | +0.2 | Fire +15 % | 360 |
| Date Palm | +1 | +10 | +0.3 | Fire +10 %, Wind +5 % | 260 |
| Jungle | +1 | +15 | +0.3 | Nature +15 % | 320 |
| Mangrove | +1 | +15 | +0.3 | Water +10 %, Nature +5 % | 340 |
| Beech | 0 | +10 | +0.1 | – | 450 |
| Chestnut | 0 | +5 | +0.1 | Earth +5 % | 460 |
| Fruktträd* | 0 | +5 | +0.1 | – | 200–280 |

\* Almond 220, Apricot 220, Bird Cherry 240, Bitter Orange 200, Clementine 200, Lemon 200, Medlar 260, Mulberry 260,
Peach 220, Pear 260, Plum 240, Quince 280, Sweet Cherry 240.

## Gems

Gemen ger stavens **element**. Styrkan följer samma rarity tiers som `gem-tools-plan.md` (ju sällsyntare, desto bättre).

| Tier | Magic Power | Max Mana | Primär affinity |
|---|---|---|---|
| 1 Common | +2 | +10 | +10 % |
| 2 Uncommon | +3 | +20 | +15 % |
| 3 Rare | +5 | +30 | +20 % |
| 4 Very rare | +7 | +40 | +25 % |

| Gem | Tier | Element | Flawless: andra element | Lutning |
|---|---|---|---|---|
| Garnet | 1 | Fire | Blood | – |
| Carnelian | 1 | Fire | Earth | – |
| Agate | 1 | Earth | Nature | – |
| Jasper | 1 | Earth | Fire | – |
| Amber | 1 | Nature | Fire | – |
| Chalcedony | 1 | Ice | Water | – |
| Clear Quartz | 1 | Arcane | – (i stället +50 % Max Mana) | mana |
| Topaz | 2 | Lightning | Fire | power |
| Jade | 2 | Nature | Earth | regen |
| Opal | 2 | Arcane | slumpas vid crafting | – |
| Turquoise | 2 | Wind | Water | – |
| Rose Quartz | 2 | Light | Water | regen |
| Citrine | 2 | Light | Fire | – |
| Smoky Quartz | 2 | Death | Earth | – |
| Aquamarine | 2 | Water | Wind | mana |
| Celestine | 2 | Wind | Light | – |
| Amethyst | 2 | Arcane | Light | mana |
| Sapphire | 3 | Water | Ice | mana |
| Peridot | 3 | Nature | Light | regen |
| Fluorite | 3 | Arcane | Lightning | – |
| Tourmaline | 3 | Lightning | Earth | – |
| Bloodstone | 3 | Blood | Earth | power |
| Emerald | 3 | Nature | Water | regen |
| Ruby | 4 | Fire | Blood | power |
| Diamond | 4 | Light | Lightning | power |
| Moonstone | 4 | Ice | Arcane | regen (dubbel på natten) |

**Magiska gems och Wizards stenar** (bara Castle Arcane Staff Bench; tier 4 med **×1.25** på power, mana och affinity):

| Sten | Element | Flawless: andra element | Finns som flawless? |
|---|---|---|---|
| Bleedstone | Rift | Blood | ja |
| Duskglass | **Shadow** | Rift | ja |
| Grave Onyx | Soul | Death | ja |
| Eyestone | Mind | Arcane | ja |
| Seer's Eye | Mind | Arcane | nej |
| Emberheart | Ember | Fire | nej |
| Dawnstone | Dawn | Light | nej |
| Nightglass | Moon | Shadow | nej |
| Starfall Shard | Celestial | Light | nej |
| Phantom Eye (Mother Phantom) | Wind | Shadow | nej |

Duskglass är Shadow (ett grundelement, räknas utan MAGIC 50) med Rift som flawless-extra, så Shadow-staffen (Shade Bolt) går
att göra. Wizards stenar har ingen flawless-form och kan inte skäras till en.

"Lutning" flyttar 25 % av gemens stats mot den staten: power ger mer Magic Power, mana mer Max Mana och regen +0.1–0.4/s.

### Flawless gems och magi-nivå

En flawless gem ger **×1.5** gemstats och ett **andra element** med halva den primära affinityn. Hur mycket av det
spelaren får ut beror på **MAGIC-nivån hos den som håller staffen**. Det räknas när staffen används, inte när den
craftas, så en staff kan säljas eller ges bort.

| MAGIC-nivå | Flawless-extra stats | Andra elementet |
|---|---|---|
| 0–24 | 0 % (fungerar som en cut gem) | låst |
| 25–49 | nivå/50 (50–98 %) | 50 % styrka |
| 50+ | 100 % | full styrka |

Tooltipen visar delar som spelaren inte klarar än i grått, t.ex. "Blood (requires Magic 25)".

## Dynamisk textur

Staffens sprite byggs av lager, på samma sätt som tool_parts och ArrowParts:

1. **Nedre skaft**: färgen från logg 1.
2. **Övre skaft**: färgen från logg 2 (två träslag ger en tvåfärgad stav).
3. **Huvudfattning**: en form per element (t.ex. klor för Fire, en krok för Nature, en ring för Arcane).
4. **Sten**: gemens färg. Flawless får en glitter-overlay och det andra elementets färg som kant.
5. **Dust-glöd**: Arcane Dust ger svagt skimmer och Superior Arcane Dust starkare glöd. Det fungerar som `DynamicLights`
   om staffen hålls.

Moonwood får en egen ljus, blåvit skafttextur. Den ska inte bara vara en färgad generisk stav (se quality-bar).
**Byggt (fas 2, `scripts/gen_staff_look.py`):** item-definitionen väljer lager med item-model-propertyn
`mechanical:staff_part` (`client/StaffLook`, nycklar från `Staffs.look`): nedre/övre skaft per träslag (barkens färger ur
loggtexturen; i handen en stång med själva loggtexturen, Moonwood en egen blåvit textur som glöder svagt), en
huvudfattning per element (19 st; i handen samma pixelrutnät byggt av kuber), en sten per gem (egen slipning och palett;
flawless klarare, med glitter och en kant i det andra elementets färg, Flawless Opal en per möjligt andra element;
magiska gems och Wizard-stenar finns redan), dust-glimt (violett / gyllene, självlysande i handen) och en ferrule i brons
(Novice) eller silver (Arcane). Kvar: dust som `DynamicLights`-ljuskälla. Gametest `staffs` kollar att varje träslag, gem
och element har en modell.

Komponenten heter `staff_parts` (log1, log2, gem, dust, bench). Stats räknas från den och sparas aldrig som siffror,
så att tabellerna ovan kan balanseras om senare.

## Reparera staffs

En skadad staff + Arcane Dust i en vanlig **crafting table** ger tillbaka **25 %** durability. Med Superior Arcane Dust blir
det **50 %**. Det är ett shapeless-recept där staffen + 1–4 dust ger 25 % per dust. Reparationen ändrar inte stats eller
`staff_parts`. Dusten som staffen byggdes med finns kvar.

## Runes: special spells

I dag är Rune of Flame, Rune of Frost, Rune of Light och Rune of Ward (`MagicGoods.RUNES`) bara items. Wizards säljer dem
och de ges som quest-belöningar. Nu får de två användningar. De **ristas in i en staff** och ger den en special spell, som
castas med shift + högerklick. De är också **ammunition** för Novice-staffs.

| | Novice Staff Maker's Bench | Castle Arcane Staff Bench (Wizard Order) |
|---|---|---|
| Rista in | Ja: 1 runa i en extra slot, runan förbrukas | Ja: 1 runa, förbrukas |
| Varje special attack | **Förbrukar 1 runa av samma slag** ur Rune Pouch (sedan inventory), plus mana och cooldown. Som pilar | **Permanent**: bara mana och cooldown, inga runor |
| Styrka | ×0.6 (novice craftsmanship) | ×1.0 |

- **En runa per staff.** Den kan skrapas av på bänken, men då förstörs den ristade runan.
- **Element-match:** om runans element passar stavens element (Rune of Flame på en Fire-staff) blir spellen +25 % starkare
  och kostar −25 % mana. En runa som inte passar fungerar ändå, men kostar mer mana.
- Runorna blir därmed en vara som köps om och om igen hos Wizards (i dag 5 för 3 coins). Novice-magiker är beroende av
  dem, och Order-medlemmar slipper det.

| Rune | Special spell (förslag) | Element | Passar stavar med |
|---|---|---|---|
| Rune of Flame | **Flame Burst**: en eldkon framåt, sätter fiender i brand | Fire | Fire, Blood |
| Rune of Frost | **Frost Nova**: en ring runt dig som saktar ned och fryser vatten | Ice | Ice, Water |
| Rune of Light | **Dawnflare**: ett ljusklot som lyser upp en grotta en stund och skadar odöda och darkness monsters | Light | Light, Nature |
| Rune of Ward | **Warding**: en sköld som tar upp skada i några sekunder | Arcane | Earth, Arcane |

Framtida runor kan täcka resten av elementen, t.ex. Rune of Storm (Lightning/Wind), Rune of Grave (Death/Shadow),
Rune of Blood och Rune of Growth (Nature). Homeward Rune förblir ett eget engångsitem och kan inte ristas in.
Runed Core kan bli Arcane-bänkens femte slot (fas 4), så att staffen kan bära **två** runor.

### Rune Pouch

- Bärs i en av de två **Hip**-slotsen (`Accessory.HIP` / `HIP_2`), bredvid Quiver eller satchel.
- 4 slots för runor, 16 per slot (samma upplägg som `Quiver`). Runor man plockar upp hamnar i pouchen. B-menyn visar den
  tillsammans med satchel och quiver.
- Syns på höften: en liten läderpung med en runsymbol på locket. Den ritas med en egen modell som `WornQuiverModel`.
- Recept: läder + string + 1 Arcane Dust. Advancement i wilderness-fliken, likt `wilderness/quiver`.

## Gem Cutter's Bench

### Castle Arcane Gem Bench (Wizard Order)

GUI: **Gem**, **Dust**, **Rune** (valfri) → **Output**. Bänken gör tre saker:

1. **Cut → Flawless:** en cut gem + dust ger en *chans* på flawless. Om det misslyckas förstörs bara dusten och gemen
   finns kvar.

   | Tier | Grundchans |
   |---|---|
   | 1 | 50 % |
   | 2 | 35 % |
   | 3 | 20 % |
   | 4 | 10 % |

   Chansen = grundchans × dust (Arcane ×0.8, Superior ×1.2) + MAGIC-nivå/4 procentenheter, max 90 %.
   GUI:t visar chansen innan man tar ut resultatet.
2. **Skära magiska gems:** bänken är den "magic chisel" som saknas i `gem-tools-plan.md`. Rough Bleedstone, Duskglass,
   Grave Onyx, Eyestone och Uncut Seer's Eye + dust ger en cut gem, och det kräver MAGIC 25 (alltid lyckat, 60 XP). Därefter kan de också
   uppgraderas till flawless enligt punkt 1. Då kan de användas i staffs och verktyg.
3. **Ladda om element:** en cut eller flawless gem + en runa byter gemens **primära** element till runans element.
   Runan förbrukas. En flawless gems andra element finns kvar. Det sparas som en komponent på gemen (`gem_attunement`),
   och tooltipen visar "Attuned: Fire".

### Novice Gem Cutter's Bench

- Kan **bara** göra Cut → Flawless, och bara för **tier 1–2**.
- Chansen är hälften av Arcane-bänkens. Magic-nivån räknas inte.
- Kan inte skära magiska gems och inte ladda om element.
- **Bronze Age.** Recept: 2 Bronze Plate, 1 Bronze Ingot, 4 valfria planks, 1 Smooth Stone (slipskivan) och 1 Arcane Dust.

### Byggt (fas 5): bänkarna

- **Novice Gem Cutter's Bench** (`novice_gem_bench`, Bronze Age): gem + dust → Flawless, bara tier 1–2, halva chansen, Magic-nivån räknas inte.
- **Castle Arcane Gem Bench**: bara för Order-medlemmar. Gem, dust och en runa-ruta (öppnad i fas 4d). Cut → Flawless
  för alla tier (chans = tier × dust + Magic/4, max 90 %), magic chisel (Magic 25, alltid lyckat) och cut magisk gem → flawless där en flawless-form finns
  (Bleedstone, Duskglass, Grave Onyx, Eyestone). **Ladda om element** (`gem_attunement`) byggdes i fas 4d.
- Chansen visas i GUI:t före snittet. Rullningen görs på servern när man klickar på resultatet (`GemCutterMenu.clicked`): resultatrutan lånar aldrig ut sin stack,
  så varken ett misslyckat snitt eller shift-klick kan duplicera något. Misslyckat: bara dusten förbrukas. XP: flawless 40, misslyckat 10, magiskt snitt 60.
- Chansen: Novice `tier × dust / 2`, Arcane `min(90, tier × dust + Magic/4)`; tier 1/2/3/4 = 50/35/20/10 %; dust ×0.8 / ×1.2.
- **Castle Arcane Staff Bench** tar nu också cut och flawless magiska gems och Wizards stenar; Novice-bänken vägrar dem.
- Advancements: Bronze Age `novice_gem_bench` → `first_flawless` (Cut Above); Folklore `first_magic_cut` (The Magic Chisel, efter One of Us) → `high_end_staff`
  (Beyond the Elements, high-end staff vid Arcane-bänken).
- Kod: `magic/GemCutting.java` (ren uträkning), `magic/GemCutterMenu.java`, `client/GemCutterScreen.java`; data, modell och lang: `scripts/gen_gem_benches.py`. Gametest `gem_cutters`.

## Spell-typer

Varje spell har en typ. Grundspells använder Cast och Channel. De andra typerna används av special spells (runor) och
senare spells.

| Typ | Hur | Kostnad | Exempel |
|---|---|---|---|
| **Cast** | Ett klick ger en projektil eller en effekt där man tittar | Mana per cast + **cooldown** | Fireball, Ice Shard, Stone Spike |
| **Channel** | Håll ned högerklick. Spellen pågår så länge man håller | Mana **per sekund**, ingen cooldown. Slutar när manan är slut eller man släpper | Arcane Beam, Life Drain, Ember Stream |
| **Charge** | Håll ned för att ladda och släpp. Ju längre man laddar (upp till 2 s), desto starkare | Mana när man släpper (skalar med laddning) + cooldown | Charged Lightning, Boulder Throw |
| **Nova** (AOE runt dig) | En ring eller en våg ut från spelaren | Mana + lång cooldown | Frost Nova, Gust Ring, Dawn Pulse |
| **Zone** (AOE där du tittar) | En yta på marken som ligger kvar några sekunder och skadar eller påverkar alla i den | Mana + cooldown | Firestorm, Bramble Field, Rift Tear, Blizzard |
| **Aura** (på/av) | Slås på och av. Ger en effekt runt dig så länge den är på | Mana per sekund medan den är på | Warding Aura, Burning Aura, Moonlit Veil |
| **Self** (buff) | Effekt på dig själv under en tid | Mana + cooldown | Stoneskin, Haste of Wind, Shadow Step (kort teleport) |
| **Summon** | Kallar fram en tillfällig hjälpare | Mana + mycket lång cooldown. Max 1–2 åt gången | Soul Wisp-följeslagare, Ember Imp, Stone Guardian |
| **Trap** | En runa läggs på marken och löser ut när en fiende går på den | Mana + cooldown. Max 3 utlagda | Frost Rune, Fire Glyph |

- Channel-spells saktar ned spelaren (som att spänna en båge) och avbryts om man tar en stor träff.
- Skada och XP för channel räknas per tick, men XP är fortfarande mana / 5.
- Staffens **grundspell** följer gemens element. Special spells (runor) är alltid Cast.

| Element | Grundspell | Typ |
|---|---|---|
| Fire | Fireball (exploderar lite, tänder) | Cast |
| Water | Water Jet (knuff, släcker) | Channel |
| Ice | Ice Shard (saktar ned) | Cast |
| Earth | Stone Spike (upp ur marken under målet) | Cast |
| Wind | Gust (knuff, fallskydd för dig) | Cast |
| Lightning | Chain Spark (hoppar till 3 fiender) | Cast |
| Nature | Thorn Lash (gift) | Cast |
| Light | Sunbeam (bränner odöda) | Channel |
| Shadow | Shade Bolt (blindhet) | Cast |
| Death | Life Drain (stjäl HP) | Channel |
| Blood | Blood Lance (kostar HP i stället för mana) | Cast |
| Arcane | Arcane Beam | Channel |
| Rift | Unmaking Beam (tär bort fiender, kostar HP) | Channel |
| Soul | Soul Wisp (söker upp mål) | Cast |
| Mind | Daze (förvirrar en fiende) | Cast |
| Celestial | Starfall (ett stjärnfall där du tittar, kräver himmel) | Cast |
| Moon | Moonbeam (starkare på natten) | Channel |
| Dawn | Dawnlight (läker dig och bränner odöda) | Channel |
| Ember | Ember Stream (eld som vatten inte släcker) | Channel |

### Byggt (fas 3, del 1): siffrorna

Manapoolen är cirka 30 utan staff och 80–170 med en bra staff. Siffrorna är valda så att en ny magiker får tre fireballs eller
två sekunders stråle, och en mästare med Moonwood-staff kan hålla en stråle i 10 sekunder.

| Spell | Typ | Mana | Cooldown | Grundskada | Övrigt |
|---|---|---|---|---|---|
| Fireball | Cast | 10 | 30 ticks (1.5 s) | 5 på träffen | 5 s eld på målet; halv skada och 3 s eld inom 2.5 block (avtar med avståndet, minst 30 %); inga block skadas eller tänds; släcks i vatten; fart 1.25 block/tick, lite fall |
| Ice Shard | Cast | 6 | 16 ticks (0.8 s) | 3.5 | Slowness II i 3 s och 80 ticks frost; fart 2.4 block/tick, rak |
| Arcane Beam | Channel | 12/s | — | 1.5 var 10:e tick | räckvidd 16 block |
| Life Drain | Channel | 10/s | — | 1.25 var 10:e tick | räckvidd 12, håller målet till 14 block i sikte; läker 50 % av skadan |

- Skada = grund × (1 + power / 10) × (1 + affinity % / 100). En Novice Moonwood-staff med Ruby (power ≈ 9) ger alltså
  ungefär ×2.2 på Fireball.
- Channel: mana / 20 per tick, start kräver 0.5 s mana, en träff på 4 HP eller mer avbryter (20 ticks paus). Fräs (för lite
  mana) ger 10 ticks paus.
- Durability: 1 per cast, 1 per 20 ticks channel.
- Koden: en ny grundspell läggs till med `Spells.register(new Spell(...))` och en effekt (`Spell.Effect`); projektiler med
  `SpellBolt.KINDS`; channel-utseendet i `client/SpellVisuals`. Ljuden heter `mechanical:spell.<spell>.<cast|impact|start|loop>`
  och pekar på vanilla-ljud i sounds.json tills ElevenLabs-filerna finns.

### Byggt (fas 3, del 2): fem grundspells till

Alla är Cast. Ingen av dem skadar block eller tänder eld, och andra spelare träffas bara där PvP tillåter det.

| Spell | Element | Mana | Cooldown | Grundskada | Övrigt |
|---|---|---|---|---|---|
| Stone Spike | Earth | 9 | 28 ticks (1.4 s) | 4.5 | Stenspikar skjuter upp ur marken under det du tittar på (eller marken där du tittar), räckvidd 14 block. Träffar allt inom 1.3 block från punkten och kastar upp det (0.62 uppåt, minus knockback-motstånd). Kräver fast mark högst 6 block under punkten, annars bara ett dammpuff. Spikarna är av markens sten om marken är sten, annars vanlig sten; de står kvar ~1 s och sjunker sedan tillbaka |
| Gust | Wind | 7 | 30 ticks (1.5 s) | 1.5 | En vindkon framåt, 6 block, cirka 50° åt varje håll. Knuffar bort allt i den hårt (1.1 nära, hälften vid 6 block, minus knockback-motstånd) och ger dig Slow Falling i 2 s (fallet nollställs) |
| Chain Spark | Lightning | 10 | 32 ticks (1.6 s) | 4 | Träffar det du tittar på inom 16 block och hoppar till upp till 3 till (närmast, högst 6 block per hopp, måste synas). Skadan ×0.7 per hopp (4 → 2.8 → 2 → 1.4). Hoppar inte till dig eller dina tama djur. Ingen riktig blixt, ingen eld |
| Thorn Lash | Nature | 7 | 20 ticks (1 s) | 3.5 | En törnpiska till det du tittar på inom 10 block, Poison I i 4 s |
| Shade Bolt | Shadow | 8 | 24 ticks (1.2 s) | 4 | En mörk projektil (fart 1.6 block/tick, rak, 40 ticks), Blindness i 2 s. Ingen gem har Shadow än, så den kan inte kastas med en staff förrän en sådan finns |

- Utseendet: Stone Spike och Thorn Lash, Gust och Chain Spark skickas som `SpellFx` (magic/SpellFx.java) och ritas i
  `client/SpellVisuals` under några ticks: spikarna är en kolumn av markens egen textur (`client/SpikeChip`) som skjuter
  upp och sjunker, vinden tre spiraler längs konen, gnistan hackiga bågar som byts varje tick, piskan en vinranka med
  törnen. Shade Bolt är en `SpellBolt`.

### Byggt (fas 3, del 3): de sista fem grundspellsen

Nu har alla 12 grundelement sin spell. Soul och Mind finns bara i magiska gems, så de kan inte kastas med en staff förrän
Castle Arcane Staff Bench finns (som Shade Bolt).

| Spell | Element | Typ | Kostnad | Cooldown | Grundskada | Övrigt |
|---|---|---|---|---|---|---|
| Water Jet | Water | Channel | 8 mana/s | — | 0.75 var 10:e tick | En vattenstråle till det du tittar på inom 8 block, med en liten båge. Knuffar målet stadigt bort (0.07 per tick, minus knockback-motstånd). Släcker brinnande mål och eld som strålen träffar (det enda block som ändras) |
| Sunbeam | Light | Channel | 10 mana/s | — | 1.25 var 10:e tick, ×2 mot odöda och mörkrets varelser | En gyllene stråle, räckvidd 14. Målet lyser (Glowing) 1.5 s. Taggen `mechanical:fears_light`: `#minecraft:undead`, Bog Body, Dune Wraith, Ash Husk, Ashen Wretch, Chain Wraith, Bloodbound Knight, Eye Acolyte, Gatewarden, Sunless One, Free Wretch, Corrupt Watcher, Rift Wretch |
| Blood Lance | Blood | Cast | **3 HP** (ingen mana) | 30 ticks (1.5 s) | 7 | En snabb blodlans (fart 2.2 block/tick, rak, 16 ticks), Wither I i 2 s. Nekas (fräser) under 4 HP, så den kan inte döda dig. Hälsan dras direkt (ingen rustning eller skada). XP räknas som 3 × 3 = 9 mana |
| Soul Wisp | Soul | Cast | 9 mana | 36 ticks (1.8 s) | 5, genom rustning | En långsam själslåga (0.55 block/tick, 80 ticks) som styr mot det du tittade på, annars närmaste fiende inom 16 block som du ser. Svänger 16 % per tick och dyker rakt på målet de sista 3 blocken. Skadetypen `mechanical:spell_soul` ligger i `#minecraft:bypasses_armor` |
| Daze | Mind | Cast | 8 mana | 40 ticks (2 s) | 1 | Det du tittar på inom 16 block får Nausea och Slowness III i 3 s. En mob tappar sitt mål, går iväg en bit och kan inte välja ett nytt så länge Nausean sitter i (`Spells.onTarget`). Stjärnor snurrar över huvudet |

- Utseendet: Water Jet och Sunbeam ritas som strålar i `client/SpellVisuals` (från `Spells.CHANNEL`), Blood Lance och Soul
  Wisp är `SpellBolt` (Soul Wisp med `Kind.homing`), Daze skickas som `SpellFx` (vågor till huvudet, sedan stjärnor som
  följer målet så länge dazen varar).
- Fire blocks som Water Jet släcker: `#minecraft:fire` på blocket strålen träffar och blocket framför den sidan.

### Byggt (fas 3, del 4): de fem high-end-spellsen

Nu har alla 19 element sin grundspell. High-end-spellsen är starkare och dyrare än grundspellsen. Deras gems (Bleedstone,
Duskglass, Starfall Shard, Nightglass, Dawnstone, Emberheart) tas bara av Castle Arcane Staff Bench, så de kan inte kastas
förrän den finns.

| Spell | Element | Typ | Kostnad | Cooldown | Grundskada | Övrigt |
|---|---|---|---|---|---|---|
| Unmaking Beam | Rift | Channel | 18 mana/s | — | 3 var 10:e tick | En dissonant karmosin-svart stråle, räckvidd 16. **Kostar 0.25 HP var 10:e tick (0.5 HP/s)**, dras direkt som Blood Lance. Bryts (fräs, 1 s paus) om hälsan skulle gå under 1. Inga block tas bort, "unmaking" syns som smulande mörka flagor och flimrande sprickor där den träffar |
| Starfall | Celestial | Cast | 20 mana | 100 ticks (5 s) | 9 i mitten | En stjärna (`SpellBolt`, 2 block/tick) faller från 24 block ovanför, snett in 5 block bortifrån, på det du tittar på inom 24 block (eller blocket, eller luften där räckvidden tar slut). Skadar allt inom 3 block, ×(1 − avstånd/3), minst 40 %, och knuffar bort och upp (0.9, minus knockback-motstånd). Kräver fri himmel: inget block i `MOTION_BLOCKING`-höjdkartan över platsen, annars fräser den innan manan tas. Inte du själv, ingen eld, inga block |
| Moonbeam | Moon | Channel | 10 mana/s | — | 1.5 var 10:e tick | En blek silverblå stråle, räckvidd 14. ×0.6 på dagen, ×1.5 på natten (13000–23000), ×2 på natten vid fullmåne (`MOON_PHASE` vid casterns position) |
| Dawnlight | Dawn | Channel | 12 mana/s | — | 2 var 10:e tick | En pelare av varmt ljus runt dig, räckvidd 4. Var 10:e tick läker den dig, andra spelare och dina tama djur 0.5 HP (1 HP/s) och skadar `mechanical:fears_light` inom 4 block. ×1.5 i gryning (22500–1000) och skymning (12000–13300) |
| Ember Stream | Ember | Channel | 12 mana/s | — | 2 var 10:e tick | En kort eldkon, 6 block, cirka 37° åt varje håll, kräver sikt. Sätter målen i brand i 4 s. Skadan är ingen eldskada, så den fortsätter i vatten och regn (själva branden slocknar där som vanligt). Inga block tänds |

- Utseendet: Unmaking Beam, Moonbeam, Dawnlight och Ember Stream ritas i `client/SpellVisuals` från `Spells.CHANNEL`
  (Dawnlight som en pelare av stigande pärlor runt castern och en ring på marken som visar räckvidden, Ember Stream som
  glöd som kastas ut längs konen). Starfall är en `SpellBolt` med en lång vit-guld svans; nedslaget skickas som `SpellFx`
  (blixt, ljuspelare och en ring som rusar ut till 3 block).
- Ember Stream slår var 10:e tick, inte var 5:e: en träff ger målet 10 ticks skydd mot lika stor skada, så tätare pulser
  skulle bara hälften gå in.

Cooldown-statens källor: lätta och snabba träslag (Aspen, Poplar, Cherry och Ash −5 till −10 %) och gems med Wind eller
Lightning (Turquoise, Celestine, Topaz och Tourmaline −5 % per tier). Dusten multiplicerar den som alla andra stats.

## Mana och HUD

**Grundmana 30.** Max Mana ökar med **milstolpar** i MAGIC och med staffens stats. Den ökar inte per nivå.

| MAGIC-nivå | 10 | 20 | 30 | 40 | 50 | 60 | 70 | 80 | 90 | 100 |
|---|---|---|---|---|---|---|---|---|---|---|
| Max Mana (utan staff) | 35 | 40 | 45 | 50 | 60 | 65 | 70 | 75 | 80 | 100 |

Nivå 50 och 100 ger lite extra. Staffen är den stora källan: en Novice Moonwood-staff ger cirka +70. Därför måste
manakostnaderna i fas 3 utgå från ungefär 30–150 mana totalt, och staffs Max Mana kan behöva skalas ned när spells
balanseras. Regen är cirka 0.5/s utan staff. Mana sparas som en attachment (`mana`, `max_mana`), synkas till klienten och
fylls inte på vid död.

### Mana-orben (HUD)

- En rund orb i Diablo-stil **till höger om hotbaren**, i spegelbild till var health sitter. Vätskan är violett och
  blåaktig, har en svag rörelse på ytan och fylls nedifrån. Siffran syns när man håller muspekaren över den eller när
  F3 är öppen.
- **Syns först när spelaren har rört något magiskt.** När ett item med taggen `mechanical:magical` hamnar i inventoryt
  får spelaren attachmenten `magic_awakened` och en advancement, **"A Spark Within"**. Taggen innehåller i dag Arcane Dust,
  Superior Arcane Dust och alla Moonwood-items (log, rough log, planks, sapling …). Senare kommer runor och gems.
- Första gången tonar orben in med en liten puls och ett ljud.

## Element

**Grundelement (12)** kommer från vanliga gems och träslag och kan användas på Novice-bänken:

| Element | Färg | Känsla |
|---|---|---|
| Fire | orange-röd | brand, skada över tid |
| Water | blå | knuff, släcker, läker lite |
| Ice | ljusblå | saktar ned, fryser |
| Earth | brun | sten, rustning, knockback-motstånd |
| Wind | blekgrön-vit | knuff, fart, fallskydd |
| Lightning | gul-vit | kedjor mellan fiender, stun |
| Nature | grön | rötter, gift, regen |
| Light | guld | ljus, skada mot odöda och darkness monsters |
| Shadow | mörklila | osynlighet, blindhet. Också från Duskglass (flawless: Rift) |
| Death | grå-grön | wither, livsstöld |
| Blood | mörkröd | kostar HP i stället för mana, stark |
| Arcane | violett | ren kraft, mana-effekter |

**High-end element (7)** kommer bara från magiska gems, Wizards stones och Moonwood. De kräver **Castle Arcane Staff
Bench** och **MAGIC 50**. Under nivå 50 är de låsta och visas i grått i tooltipen.

| Element | Källa | Andra element (flawless) | Känsla |
|---|---|---|---|
| **Rift** | Bleedstone | Blood | Världsätarens magi: tär bort block och fiender, dissonant och farlig. Kostar lite HP |
| **Soul** | Grave Onyx | Death | andar som hjälper eller binds, skada genom rustning |
| **Mind** | Seer's Eye, Eyestone | Arcane / Rift | se igenom väggar, förvirra, styra fiender en kort stund |
| **Celestial** | Starfall Shard | Light | stjärnfall från himlen, stark ute under bar himmel |
| **Moon** | Moonwood, Nightglass | Ice / Shadow | starkare på natten och vid fullmåne (kopplat till kalendern) |
| **Dawn** | Dawnstone | Light / Fire | helande, starkt vid gryning och skymning, bränner odöda |
| **Ember** | Emberheart | Fire | eld som inte släcks av vatten och smälter sten |

Senare kan fler komma, t.ex. **Ward** (de gamla vaktarnas skyddsmagi från Warded Wood) och **Time**. Rift-magi kan vara
farlig att använda för mycket, t.ex. att man drar uppmärksamhet från Corrupt-varelser. Det är en idé till senare.

## Ljud (ElevenLabs)

Ett nytt skript, `scripts/gen_spell_sfx.py`, byggs som `gen_voices.py`. Det använder ElevenLabs sound effects-API med
samma nyckel (`~/.elevenlabs_key`) och ffmpeg till .ogg. Det ingår inte i generator-kedjan eftersom det kostar tecken.
Befintliga klipp behålls.

- Per element: **cast**, **träff** och **loop**, när en spell håller på (t.ex. Frost Nova eller Rift-tärning).
- Per special spell (runa): ett eget ljud.
- UI: orben tonar in, mana är slut, runan ristas in, flawless lyckas eller misslyckas vid gem-skärning.
- Tre varianter per ljud, så att det inte låter likadant varje gång.

## MAGIC-skillen (förslag)

I dag ger MAGIC ingen XP och har inga perks (`Skills.perks(MAGIC)` är tom). XP-kurvan är densamma som för andra skills:
nivå 25 ≈ 16 200 XP, nivå 50 ≈ 63 700 XP och nivå 100 ≈ 252 000 XP.

### XP-källor

| Handling | XP |
|---|---|
| Vanlig spell som träffar något (eller gör sin effekt) | mana som används / 5. En cast mot luften ger 0 |
| Special spell (runa) | 15 |
| Döda något med en spell (sista träffen) | mobens max-HP / 2. Magiska varelser (endermen, darkness monsters, Rift) ×2 |
| Bygga en staff | Novice 25, Arcane 50 |
| Cut → Flawless | 40 om det lyckas, 10 om det misslyckas |
| Skära en magisk gem | 60 |
| Rista in en runa / ladda om element | 30 |
| Wizard Order-quests | 500–2000 per steg |

XP:n följer mana, så att spamma spells stoppas av manan och inte av en extra spärr. Före magisystemet (fas 3) kommer XP
från crafting och quests. Det räcker för att nå MAGIC 25 och skära magiska gems.

### Nivån påverkar crafting

Staffen sparar **crafterns MAGIC-nivå** i `staff_parts`, och tooltipen visar "Crafted at Magic 42". En staff från en mästare
blir alltså bättre, och det ger staffs ett handelsvärde.

| Bänk | Craftsmanship (i stället för fast ×0.6 / ×1.0) |
|---|---|
| Novice | 0.5 + nivå × 0.002 (0.5 på nivå 1, 0.6 på nivå 50, 0.7 på nivå 100) |
| Arcane | 0.8 + nivå × 0.002 (0.8 på nivå 1, 1.0 på nivå 100) |

Durability-faktorn följer samma mönster (Novice 0.65–0.85, Arcane 0.9–1.1).

### Nivåkrav

| Nivå | Låser upp |
|---|---|
| 10 | Rista in runor |
| 25 | Skära magiska gems, flawless-gemens andra element (50 %), ladda om element |
| 50 | Flawless-gems fullt ut, Wizards stones i staffs (Arcane) |
| 75 | Runed Core: två runor per staff (Arcane) |

### Perks (samma `Skills.Perk`-system som andra skills)

- **Max Mana:** inte per nivå, utan **milstolpar** (se Mana och HUD).
- **Mana Regen:** +0.5 % per nivå.
- **Spell Power:** +0.5 % per nivå.
- **Rune Thrift** (Novice-ammunition): 10 % chans att inte förbruka runan på nivå 30, 20 % på 60 och 30 % på 90.
- Gem-skärning: +nivå/4 procentenheter på flawless-chansen (se Gem Cutter's Bench).

## Faser

1. **Bänkar och data:** Novice Staff Maker's Bench (block, recept, menu, skärm), `staff_parts`-komponenten, stats-tabeller,
   tooltip, reparation med dust och medlemskrav på alla funktionella Castle Arcane-block. Gametest för uträkningen.
2. **Dynamisk textur:** lagermodell, Moonwood-skaft, element-huvuden och flawless-glitter. Screenshot. *(Byggd.)*
3. **Magisystem (egen plan):** manabar, regen, några grundspells per element och durability per cast.
4. **Runor:** inristning (Novice och Arcane), de fyra special spells, rune-ammunition och Rune Pouch.
5. **Gem-bänkar:** Novice Gem Cutter's Bench, Castle Arcane Gem Bench (flawless-chans, magic chisel, element-laddning).
6. **Arcane-bänken fullt ut:** magiska gems och Wizards stones i staffs, femte slot (Runed Core), fler dusts.

Varje fas får advancements i rätt age-flik, plus uppdaterade registry.html och progression.json.

## Beslutat

- Mage Guild och Wizard Order är samma sak (`Wizards.guildMember`, attachment `mechanical:mage_guild`).
- Alla fyra slots i Novice Staff Maker's Bench måste fyllas. Två olika träslag får blandas.
- Staffs repareras med dust i crafting table.
- Novice-staffs förbrukar runor som ammunition. Arcane-ristade runor är permanenta.
- Novice-bänkarna hör till Bronze Age och byggs av brons, trä och annat. Arcane Dust kommer från endermen och Wizards.
- Dust multiplicerar **alla** stats, durability också.
- Grundmana 20–50 (planen: 30). Max Mana ökar med MAGIC-milstolpar, inte per nivå.
- Mana-orben i Diablo-stil syns först när spelaren har rört något magiskt (Arcane Dust, Moonwood).
- Spell-ljud görs med ElevenLabs.
- Två spell-typer: Cast (med cooldown) och Channel (håll ned, mana per sekund). Cooldown är en stat.
- High-end element (bl.a. Rift) ska finnas.

Fas 3 del 1 (spell-kärnan, Fireball, Ice Shard, Arcane Beam, Life Drain) är byggd. Nästa: grundspells för de andra 15 elementen.

## Ljud

Trollformlernas riktiga ljud görs med ElevenLabs sound generation: `python scripts/gen_spell_sfx.py [namn...]`. Skriptet är fristående
(inte med i generatorkedjan) och kostar krediter, ca 40 per genererad sekund. Det gör två varianter per ljud,
`assets/mechanical/sounds/spell/<namn>_1.ogg` och `_2.ogg` (mono 44,1 kHz, ca -18 LUFS, tystnad trimmad, kort fade ut). Befintliga
filer behålls; radera en .ogg för att göra om den. Därefter körs `python scripts/gen_spells.py`, som listar filerna i `sounds.json`
(saknas filen används det gamla vanilla-ljudet). Namnen följer `Spells.SOUNDS`: `<id>.cast|impact|start|loop` plus `fizzle`
(för lite mana), `mana_empty` (kanaliseringen tog slut), `interrupt` (avbruten av slag) och `awaken` (Magins uppvaknande).
Loopar spelas om var 20:e tick och är därför exakt 1,0 s med svansen invävd i början. Första omgången: 82 klipp, 616 krediter.
Inte inkopplat än: stavbänkens tillverkning och "flawless-redo" (ingen sådan krok finns).

## Fas 4: Runor, Rune Pouch och special spells (plan, beslutad 2026-12-11)

**Beslut:** inristning i en extra slot i bänken. Special spell med shift + högerklick. Runor för alla element. Nya spell-typer
nu: Nova och Zone. Self, Aura, Charge, Summon och Trap väntar.

### Delar

1. **Runslot i bänkarna.** Staff Maker's Bench (Novice) och Castle Arcane Staff Bench får en femte slot, bredvid staffen
   som ska ristas. Staff + runa in, staff med `rune` i `staff_parts` ut. Runan förbrukas. En tom knapp "Scrape" tar bort den
   ristade runan (förstörd). Kräver MAGIC 10. Staffen visar runan som en liten glyf på huvudet (dynamisk textur).
2. **Special spell.** Shift + högerklick castar staffens runspell (alltid Cast, Nova eller Zone). Egen cooldown och manakostnad
   per runa. Samma element-match som grundspells: +25 % skada och −25 % mana om runans element passar staffen.
3. **Ammunition (Novice).** Varje special attack förbrukar 1 runa av samma slag: först ur Rune Pouch, sedan ur inventoryt.
   Rune Thrift (10/20/30 % vid MAGIC 30/60/90) sparar runan. **Arcane-ristad runa är permanent**, bara mana + cooldown.
4. **Rune Pouch.** Hip-slot (HIP eller HIP_2), 4 slots × 16 runor, som Quiver. Modell på höften (läderpung med runa),
   recept läder + string + 1 Arcane Dust. Plockade runor hamnar i pouchen. Visas i B-menyn.
5. **Spell-typer.** *Nova*: ring/våg från spelaren, lång cooldown. *Zone*: yta där man tittar som ligger kvar 4–8 s och
   påverkar alla i den. Båda får SpellVisuals, SpellFx och ljud.
6. **Gem Bench: runslot.** Den gråade runplatsen på Castle Arcane Gem Bench aktiveras: gem + runa byter gemens element
   (runan förbrukas, kräver MAGIC 25).
7. **MAGIC-perks.** Spell Power (+0,5 %/nivå), Mana Regen (+0,5 %/nivå) och Rune Thrift via `Skills.Perk`. Nivåkrav:
   10 runor, 75 Runed Core (andra runan, Arcane).

### Runor (12 grundelement)

| Runa | Special spell | Typ | Passar staff med |
|---|---|---|---|
| Flame (finns) | Flame Burst: eldkon framåt, tänder fiender | Cast | Fire, Blood, Ember |
| Frost (finns) | Frost Nova: ring som saktar och fryser vatten | Nova | Ice, Water |
| Light (finns) | Dawnflare: ljusklot, lyser grottor, skadar odöda | Cast | Light, Dawn, Nature |
| Ward (finns) | Warding: sköld som tar upp skada i 6 s | Self (enkel buff) | Earth, Arcane |
| Storm (ny) | Thunderclap: slag i en ring, knuffar och stunnar | Nova | Lightning, Wind |
| Gale (ny) | Updraft: lyfter dig och mål ur marken | Zone | Wind, Water |
| Stone (ny) | Quake: skakande mark där du tittar | Zone | Earth |
| Growth (ny) | Bramble Field: törnen som fastnar och förgiftar | Zone | Nature |
| Shade (ny) | Veil: mörker som blindar fiender i en ring | Nova | Shadow |
| Grave (ny) | Withering Ground: yta som tar HP över tid | Zone | Death, Soul |
| Blood (ny) | Blood Rite: offrar HP, ger skada runt dig | Nova | Blood |
| Mind (ny) | Mind Snare: förvirrar mål i en yta | Zone | Mind |

De sex high-end-elementen (Rift, Soul, Celestial, Moon, Dawn och Ember) får runor senare. De ristas bara på Castle
Arcane-bänken. Wizards säljer de första fyra runorna. Nya runor droppas av mobs i sina element och kan köpas av Wizards
för mer. Alla runor får Rarity (silverram från Rare).

### Ordning (en agent, en tung sak i taget)

- **4a:** Rune Pouch (item, modell, slot, recept, advancement) och runslot i bänken (menu, screen, `staff_parts.rune`).
- **4b:** special-spell-systemet: shift+klick, ammunition, Rune Thrift, element-match, Nova- och Zone-typerna, fyra befintliga runor.
- **4c:** de åtta nya runorna med spells, texturer, ljud (ElevenLabs), advancements.
- **4d:** MAGIC-perks, gem-bench-runslot, tooltip, registry/progression, en testkörning och bilder.

### Bekräftat 2026-12-11 (svar på sista frågorna)

- De åtta nya runorna har special spells som i tabellen.
- En runa per staff. Runed Core (Arcane, MAGIC 75) ger en andra runa, och man växlar mellan dem med scroll eller en tangent.
- Mind är en vanlig runa nu (Mind Snare). Mind-staffs kräver fortfarande Eyestone.
- Rune Pouch: läder + string + 1 Arcane Dust.
- Inga öppna frågor.

### Byggt (fas 4a + 4b)

**Inristning.** Båda stavbänkarna har en plats för en färdig staff och en runplats under de fyra vanliga platserna. Runa +
fyra delar ger en ny ristad staff. Runa + färdig staff ger samma staff ristad (stats, slitage, namn och enchantments kvar).
MAGIC 10, 30 MAGIC XP, runan förbrukas. "Scrape" tar bort och förstör runan; en ristad staff måste skrapas innan en ny runa
får plats. Runan ligger i en egen komponent, `staff_runes` (lista av runa + permanent), så gamla staffs laddas som förut och
Runed Core kan få en andra runa. Novice-bänken ger ammunitionsruna, Arcane-bänken permanent runa.

**Special spells** (shift + högerklick). Siffrorna är före staffens stats. Rätt element: +25 % styrka och -25 % mana.
Fel element: +25 % mana. Egen cooldown per runslag, skild från grundspellen. 15 MAGIC XP per cast som träffar, eller per Warding.

| Runa | Spell | Mana | Cooldown | Verkan |
|---|---|---|---|---|
| Flame | Flame Burst | 14 | 6 s | 7 skada, kon 7 block, 5 s eld på mål, tänder aldrig block |
| Frost | Frost Nova | 16 | 10 s | 4 skada, radie 5, Slowness III i 4 s, vatten fryser och tinar igen |
| Light | Dawnflare | 16 | 15 s | Klot i 30 s, ljus 15, 1,5 skada två gånger per sekund mot ljusrädda inom 6 block |
| Ward | Warding | 18 | 20 s | Sköld som tar 8 x styrkan i skada, 6 s |

Dawnflare placerar inget ljusblock: klotet är en entitet som lyser, så inget kan bli kvar. Nova och Zone finns som färdiga
typer för 4c (`Spells.nova`, `SpellZone`). Zonen sparas inte och försvinner om castaren dör eller lämnar.

**Ammunition.** En runa av samma slag per cast, först Rune Pouch, sedan inventoryt. Utan runa fräser staffen och ingen mana dras.

**Rune Pouch.** 4 x 16 runor, HIP eller HIP_2, läder + string + 1 Arcane Dust. Högst en åt gången.

### Byggt (fas 4c)

Åtta nya runor, Rarity Rare. Samma regler som ovan. Zonerna läggs på marken där du siktar, högst 14 block bort.

| Runa | Spell | Mana | Cooldown | Verkan | Passar |
|---|---|---|---|---|---|
| Storm | Thunderclap (Nova) | 18 | 12 s | 4 skada, radie 5,5, kastar bakåt, 1,5 s stun (Slowness X, Weakness V) | Lightning, Wind |
| Gale | Updraft (Zone) | 14 | 12 s | Radie 2,5, 7 block hög, 5 s. Lyfter fiender och dig, 0,75 skada per puls. Smyg för att stå kvar; du får Slow Falling | Wind, Water |
| Stone | Quake (Zone) | 16 | 12 s | Radie 3,5, 4 s, 1,25 skada var halv sekund och Slowness II, bara den som står på marken | Earth |
| Growth | Bramble Field (Zone) | 16 | 15 s | Radie 3, 6 s, rotar (Slowness VII), Poison I, 0,75 skada per puls | Nature |
| Shade | Veil (Nova) | 14 | 15 s | 2 skada, radie 6, Blindness 5 s, mobs tappar sitt mål och ser bara 2,5 block | Shadow |
| Grave | Withering Ground (Zone) | 16 | 15 s | Radie 3, 8 s, 0,75 skada var halv sekund | Death, Soul |
| Blood | Blood Rite (Nova) | 4 HP | 12 s | 8 skada, radie 4,5, Wither I 3 s | Blood |
| Mind | Mind Snare (Zone) | 16 | 15 s | Radie 3, 5 s, förvirrar som Daze, 0,5 skada per sekund | Mind |

Blood Rite kostar HP i stället för mana: 3 HP på en Blood-staff, 5 på andra. Den vägrar om mindre än 1 HP skulle bli kvar.
Inga block, tämjda djur eller castaren skadas. En zon försvinner när tiden är ute eller castaren är borta.

**Källor.** Wizards säljer de nya för 8 guld (max 2 per påfyllning) och köper för 3. De fyra första kostar 5 guld. Dessutom
kan mobs tappa en runa när en spelare dödar dem. Det görs i `RuneDrops.java` och inte i loot tables, för vanilla-monster
lämnar ett kadaver och rullar ingen loot table.

| Runa | Tappas av |
|---|---|
| Storm | Creeper 1 %, Drowned 1 %, Frost Giant 15 % |
| Gale | Phantom 4 %, Breeze 10 %, Dune Wraith 5 % |
| Stone | Silverfish 1 %, Cave Spider 1 %, Troll 10 % |
| Growth | Spider 1 %, Bogged 3 %, Jungle Spirit Mask 10 % |
| Shade | Enderman 2 %, Chain Wraith 5 % |
| Grave | Skeleton 1 %, Wither Skeleton 3 %, Bog Body 10 % |
| Blood | Vindicator 4 %, Ravager 10 %, Bloodbound Knight 8 % |
| Mind | Witch 3 %, Evoker 15 %, Eye Acolyte 5 % |

**Advancements.** En för första special spell och en för alla tolv runor.

**Ljud.** 46 ElevenLabs-klipp (två varianter av varje) för alla tolv spells, inristning och skrapning. 486 credits.

### Byggt (fas 4d)

**Perks på Magic-sidan** (`SkillPerks`): Spell Power +0,5 % per nivå (på alla spells och special spells, fanns inte förut),
Mana Regen +0,5 % per nivå (fanns redan i `Mana`, visas nu som perk) och Rune Thrift 10/20/30 % vid 30/60/90 (bara
Novice-ammunition). Sidan listar också vad nivå 10, 25, 50 och 75 låser upp.

**Andra runan.** I Castle Arcane Staff Bench, Magic 75: staff + Runed Core öppnar en andra plats. Kärnan förbrukas, 30 XP.
Nästa inristade runa hamnar där och blir aktiv. Samma runa två gånger vägras. Byt aktiv runa med **smyg + scroll** eller
tangenten "Switch Staff Rune" (V, kan bindas om). Servern kontrollerar bytet, och det går inte mitt i en channel.
Tooltipen, texten ovanför hotbaren och glyfen på staven visar den aktiva. Novice-stavens ammunition följer den aktiva runan.
Skrapning tar den aktiva runan; den öppnade platsen finns kvar. Data: `active_rune` (finns den är platsen öppnad).

**Ladda om element.** I Castle Arcane Gem Bench, Magic 25: cut eller flawless gem (tier 1–4) + runa, utan dust, 30 XP.
Gemens första element blir runans (`gem_attunement`) och följer med in i `staff_parts`, så stavens element, spell, huvud, namn
och tooltip följer det. En flawless gems andra element och verktygsbonusen är orörda. Magiska gems, Wizards stenar och en runa
med gemens eget element vägras. Rune of Mind vägras också: Mind-staffs kräver Eyestone. En gem kan laddas om igen, och Cut → Flawless behåller laddningen. Gamla gems och staffs laddas som förut.

**Utseende.** Mind Snares trådar och Quakes sprickor är sammanhängande. Stavbänken krymper till fönstrets bredd: rutan till
höger visas bara om den får plats, annars visas de rader som ryms. Inuti en Updraft ser man bra, ingen ändring behövdes.

**Advancements.** Another Nature (laddad gem) och Two Voices (två runor).

Fas 4 är klar.
