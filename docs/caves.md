# Grottbiomer

Tolv grottbiomer under jord, byggda kring modens stenar och jordarter (plan: `docs/world-materials-plan.md`, faserna 5 och 8).
En grottbiom ändrar inte grottornas form, bara vad de är gjorda av och vad som finns i dem. Vilken grottbiom du hittar
beror på klimatet ovanför (samma temperatur, fuktighet och kontinentalitet som ytbiomen) och på hur djupt du är. Djupen
nedan är uppmätta i en riktig värld och ungefärliga: under berg ligger allt djupare, under havet grundare. Dripstone Caves, Lush Caves och Deep Dark
finns kvar som förut.

Varje grottbiom har en advancement i fliken **Wilderness & Hunting**. Grottbjörnar (Cave Bear) kan finnas i alla.

Teknik: biomerna är rader i `scripts/gen_world_biomes.py` (`BIOMES`, `MATERIALS`), deras features i `scripts/gen_caves.py`
och klimatplatserna i `ModBiomes.CAVES`.

---

## Grunda grottor (mest y 20–45)

### Ochre Caves
**Under:** varmt och torrt land (savann, badlands, öken).
**Väggar:** Chalk Block, med klumpar av Red Ochre Block och Yellow Ochre Block. Golvet är Red Ochre Block.
**Hittar du:** Loose Red Ochre och Loose Yellow Ochre på golvet, alltså pigment direkt. På väggarna finns gamla
**grottmålningar** (Cave Painting) i rött, gult och svart: djur, jägare, solar, spiraler och handavtryck. De är lagda av
världen och går att skrapa bort med en kniv som dina egna.
**Faror:** inga särskilda.

### Bone Caves
**Under:** svalt till tempererat, torrt land.
**Väggar:** Limestone, golv av Coarse Dirt, korta kalkstalaktiter i taket.
**Hittar du:** Bone Pile på golvet och Bone Block i väggarna.
**Faror:** det här är rovdjurens lyor. Cave Bear och Cave Hyena hör hemma här (Cave Lion är också listat, men lejonen
vill ha ljus för att dyka upp). Ta med spjut och fackla.

### Glowworm Caves
**Under:** fuktig skog i tempererat eller varmt klimat.
**Väggar:** vanlig sten; bara golvet (Moss Block) och taket (Rooted Dirt) ändras. Det är biomen som visar att golv- och
takreglerna fungerar utan `wall`.
**Hittar du:** **Glowworm** i taket: mörka trådar med blåa lysande pärlor. De ger svagt ljus (nivå 6), man går rakt
igenom dem och de ger inget när de går sönder. Dessutom Hanging Roots, mossa, gräs och azalea på golvet, och små lerpölar.
Det är det enda naturliga ljuset under jord i Stone Age.
**Faror:** få; ljuset räcker inte för att hålla monster borta (Glowworm räknas inte som upplyst för nattens faror).

### Ice Caves
**Under:** de frusna biomerna (snötäckt land, isslätter).
**Väggar:** Slate, golv och tak av Packed Ice. Blue Ice i klumpar i berget.
**Hittar du:** istappar (Ice) i taket, frusna pölar och snödrivor på golvet. Snöflingor i luften.
**Faror:** golvet är halt, och luften är **nära fryspunkten (2) på alla djup**: utan päls fryser man.
**Kylrum:** mat i en kista, tunna, Storage Jar eller Root Cellar här åldras med **en fjärdedel** av normal takt (advancement Cold Store).

### Peat Hollows
**Under:** svalt och blött land (myrar, kalla träsk, taiga).
**Väggar:** vanlig sten; golv och tak av Peat.
**Hittar du:** Bog Oak-rötter (stockar som hänger ned från taket), Hanging Roots, lera i berget och torvbruna vattenpölar.
Mörkt och fuktigt, med mycelsporer i luften.
**Faror:** inga särskilda.

---

## Under kust och hav

### Flooded Caves
**Under:** kuster och grunt hav, mest kring y −20 till 0.
**Väggar:** vanlig sten; golv av Gravel och tak av Clay.
**Hittar du:** små sjöar med lerkant, vattenpölar överallt, lera i berget. Mörkt grönblått vatten.
Pike kan komma upp där vattnet ligger nära havsytan.
**Faror:** dykning: långa vattenfyllda gångar.

---

## Mellandjup (mest y −20 till 10)

### Limestone Caverns
**Under:** tempererat land en bit från kusten.
**Väggar:** Limestone, golv av Travertine.
**Hittar du:** travertinterrasser med klart vatten, tunna kalkstalaktiter och stalagmiter (Limestone Wall) och fler
Travertine-klumpar. Droppande ljud.
**Faror:** inga särskilda.

### Salt Caves
**Under:** hett och torrt land.
**Väggar:** Gypsum, golv och tak av Rock Salt.
**Hittar du:** saltdroppsten (Rock Salt) från tak och golv, gipsnålar (Gypsum Wall), Rock Salt- och Alabaster-klumpar i
väggarna. Ljust och vitt, med vitt damm i luften.
**Faror:** inga särskilda.

### Soapstone Grottos
**Under:** kallt och svalt land, mest i bergstrakter.
**Väggar:** Soapstone, golv av Slate och fler Slate-klumpar.
**Hittar du:** Glow Lichen och ibland ett **verktygsgömsle**: en kista med Stone Age-verktyg (flintverktyg, enkla
stenverktyg, Bone Needle) och flinta, stenbitar och Soapstone som någon lämnat.
**Faror:** inga särskilda.

---

## Djupt (y −20 och nedåt, mest kring y −40)

### Galena Seams
**Under:** kallt till tempererat land.
**Väggar:** Shale, tak av Alum Shale och stora Alum Shale-klumpar.
**Hittar du:** mycket Galena Ore (bly och lite silver i Iron Age).
**Faror:** mörkt och långt ned.

### Magma Vents
**Under:** varmt och hett land, djupt och ned till botten.
**Väggar:** Coastal Basalt, golv av Scoria.
**Hittar du:** Scoria, Pumice och Obsidian i väggarna, basaltpelare, Magma Block i golvet och lavasjöar. Aska i luften och
basaltdeltats ljud.
**Faror:** Magma Block bränner fötterna och lavan är överallt. **Luften är 30**: kroppen värms upp, över 17 tröttnar man och
över 19 brinner man (1 skada varannan sekund). Vatten kyler (stå i en källa eller sjö), Fire Resistance skyddar mot skadan
(advancement Hot Spring).

### Crystal Geodes
**Under:** tempererat land, sällsynt, djupt och ned till botten.
**Väggar:** Quartzite.
**Hittar du:** stora geoder av Quartzite och Calcite med kristaller av Clear Quartz, Rose Quartz eller Smoky Quartz inuti,
ibland en vanlig ametistgeod, och kristaller av Clear Quartz, Rose Quartz, Smoky Quartz, Citrine och Fluorite på golv och tak.
Klingande ljud.
**Faror:** djupt, nära Deep Dark.

---

## Grottor att utforska (fas 3 av [grottplanen](caves-upgrade-plan.md))

Det här finns i alla grottor, inte bara i grottbiomerna. Vanliga grottor ser ut som förut; landmärkena är sällsynta.

### Landmärken
- **Stora salar** (ungefär en på 2–3 km²): runda, upp till 40 block höga hålrum kring y −30 till 10, 40–90 block breda,
  med **stenpelare** som vidgar sig mot golv och tak. De är alltid torra (grundvattnet fyller dem inte). Ibland ligger en
  **sjö** i salens lägsta svacka, med grus- och lerbotten, och en **källa i taket** som faller som ett vattenfall ned i den.
  Advancement *Hall of the Mountain*.
- **Klyftor** (Chasm): djupa, smala raviner (4–10 block breda) som slingrar sig 100–300 block, från strax under ytan ned
  till y −44, smalast i botten. Torra som salarna. Här och var spänner en **Rope Bridge** över (se nedan).
- **Schakt:** runda lodräta schakt, 8–14 block breda, från y −50 och ända upp, ibland öppna mot ytan som ett slukhål.
  Ungefär ett per km². Se upp.

### Rope Bridge
Plankor bundna på två rep, med ett ledrep på var sida och stolpar vid fästena; bron hänger ned mot mitten. Världen lägger
dem över klyftor och djupa sprickor (2–9 block breda, minst 10 block djupa). Finns ingen avsats, är en liten avsats och en
gång huggen i berget fram till närmaste grotta; ibland har gången rasat igen efter några block. **Recept:**
`[Cordage][ ][Cordage]` / `[slab][slab][slab]` (vilken trähalvsten som helst) ger 3. Advancement *Over the Chasm*.

### Smått och fynd
- **Stalaktiter och stalagmiter** av grottans egen sten: Limestone (Limestone Caverns, Bone Caves), Rock Salt (Salt Caves),
  Chalk (Ochre Caves), Soapstone (Soapstone Grottos), Shale (Galena Seams) och Basalt (Magma Vents). Formade som vanillas
  droppsten (bas, mitt, spets), men de växer inte och faller inte. Under en del droppar det, ibland ned i en liten **pöl**
  i golvet. De våta stenarnas spetsar droppar synligt.
- **Rasmassor:** en hög av grottans egen sten (Cobblestone eller Cobbled X), grus och lösa stenar, där taket gett efter.
- **Fossil:** Limestone Fossil och Shale Fossil i väggarna (Limestone Caverns, Bone Caves, Galena Seams): en ammonit eller
  en fisk i stenen. Kräver pickaxe. Ger 1–3 Bone, 0–2 Bone Meal och ibland (8 %) en **Ammonite Fossil**, en trofé.
  Silk Touch ger blocket. Advancement *Older Than Bones*.
- **Grottsvamp** (växer på bar sten i mörker och sprider sig långsamt, plockas som skogens svampar):
  - **Cave Oyster** (grunda grottor): blekgrå hyllor ut ur väggen (som tickor), ätbar rå (2 hunger), rostas till Roasted Mushrooms.
  - **Pale Inkcap** (mellandjup): vita fjälliga klockor med svart bläckkant. Rå ger illamående och hunger; rostad är den bra
    (Roasted Mushrooms).
  - **Ghost Cap** (djupt, under y −15): små genomskinliga blågröna hattar som **lyser svagt** (ljus 3). **Giftig**
    (Poison och Blindness). Går inte att rosta.
  Advancement *Cave Forager*.
- **Rötter i taket:** Rooted Dirt och Hanging Roots där en grotta går högst 14 block under ytan.

### Spår av folk
- **Gamla gruvgångar:** en rak stenåldersgång (3 bred, 3 hög, 12–20 lång) huggen från en grotta in i berget, med ruttna
  stöttor av **Deadwood** var fjärde block. En del har ruttnat av och bjälken ligger på golvet. Shelf Fungus på stolparna,
  spindelväv i hörnen, ett ras halvvägs och en igenrasad ände. Flinta på golvet och en slocknad fackla på väggen.
  Vanillas mineshafts finns kvar; de här är egna och sällsyntare.
- **Rasat gruvläger:** som Minerns läger (under y 30), men taket har rasat över sängen: kall eld, halvt begravd Straw Bed,
  kistan med `chests/miner_camp` kvar, och hans ben (Rib Cage och Bone Pile) i kanten av rasmassorna.
- **Offerplatser** (under y −10): ett bord av stenhalvstenar med en dödskalle och utbrända ljus, en offerkruka
  (`chests/cave_offering`: ockra, ben, bärnsten, guldklimpar, amethyst, Antler, ibland en Ammonite Fossil), benhögar, en
  stenring och målningar på väggarna.

### Ljud
Under jord (samma regel som de kolsvarta grottorna) hörs vatten som droppar med eko från väggarna, småsten som rasslar
ned och, under y 10, långt borta mullret av ett ras. Ju djupare, desto oftare och mer muller.
