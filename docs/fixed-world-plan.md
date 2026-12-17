# Den fasta världen (TODO #47)

Status: **idé och design, 2026-12-13. Inget är byggt.** Allt märkt *(förslag)* är Claudes och inte bekräftat.

- Världskarta: `maps/fixed-world-v17.png` (ritas av `maps/fixed_world_detail.py`, geografin i `maps/fixed_world_map.py`; stads- och områdesnamnen på kartan är förslag)
- Huvudstaden i detalj: `maps/capital-detail.png`
- Historia: `lore/world.md`

## Grundidén

En värld utan slumpad seed, så att berättelser och biomer går att styra. Norrut är det kallt, söderut varmt. Stort hav runt
allt.

*(förslag)* En ritad karta ersätter bruset i `worldgen/region/WorldShape`. Kuster, erosion, floder och biomer räknas sedan
fram som i dag. Viktiga platser får fasta koordinater.

## Öarna

| Ö | Vad |
|---|---|
| **Wardholm** (start) | Som i dag med The Warded Wood och muren, minst ca 1000 block land utanför, sedan hav. Flikig kust |
| **Bonewatch** | Skeppsbrottet mellan Ashhaven och Westhaven |
| **Ealdmark** (huvudön) | Ca 11 × 17 km, flikig kust |
| **Rift Isle** | Liten, karg och kall, långt i nordväst (ca 9000 block). Den enorma Corrupt Waystone |
| **Hollowfrost** *(namnet förslag)* | Liten ö (ca 1500 block) mycket långt norr om Ealdmark, extrem kyla, dungeons |
| Småöar | Flera, dit man senare kan segla med en kapten |

En tredje stor ö ("expansion") är struken tills vidare.

## Wardholm

- **Ingen magi innanför muren.** Ingen waystone i The Warded Wood.
- Hamnstaden **Ashhaven** på östkusten. Kaptenen bor där.

## Resan

- En hamn i Ashhaven ingår i main quest. Kaptenen teleporterar; samma kapten och skepp finns på båda sidor.
- **Första gången går skeppet på grund vid Bonewatch.** Sedan går resan direkt, fram och tillbaka.
- *(förslag)* Stormen driver tillbaka egna båtar.
- *(förslag)* Wizard Orders teleport till Capital fungerar först efter första överfarten.

## Bonewatch

Fortruin, liten brygga, farliga skelett. Fiskespö finns på båten. Dör man vaknar man vid bryggan.

**Bunden till spelaren eller gruppen:** alla måste göra den, och varje grupp får en egen kopia. *(förslag: egen dimension
med en ö per tribe, som Riften)*

Questen (beslutad): fortet var en fyr som ledde skepp genom stormen. Överlev, laga skrovet, hitta kommendantens loggbok,
hämta fyrlinsen, besegra kommendanten, tänd fyren. Detaljer i `lore/world.md`.

**Öppet:** måste en ny medlem i en tribe som redan klarat ön göra den själv? *(förslag: ja, de andra får hjälpa till)*

## Ealdmark

Tre regioner:

| Region | Folk | Städer |
|---|---|---|
| **Frostmarch** (norr) | Snöfolket | 3, varav Snöfolkets stad |
| **The Heartlands** (mitten) | Capitals folk | 6 och **Kingsreach** |
| **The Sunsands** (söder) | Sandfolket | 3, varav Sandfolkets stad |

- **Westhaven:** stor handelshamn vid flodens västra mynning, dit man kommer.
- **Den stora floden:** från bergen genom Capital till havet i söder, med en västlig gren. 70–260 block bred. Binder ihop
  städer. *(förslag: broar, senare en flodskeppare; smalnar av vid Capitals vattenportar)*
- **Huvudvägar** i slingor mellan städerna. *(förslag: vägbyggaren behålls men får en lista över vad som binds ihop)*
- Byar mellan städerna.
- *(förslag)* Städerna får detaljerade hus och eget folk i stället för villagers, också i byarna. Varje stad får namn och
  en huvudsak (fiske, gruva, gränsfort, marknad).

## Waystones

Fasta platser.

- **Corrupt (Eyes pant):** en i Frostmarch, två i The Heartlands (väster och öster), en i The Sunsands, och den enorma på
  Rift Isle. **Långt från vägar och bebyggelse.** *(förslag: inga slumpade, och inget byggs nära dem)*
- **Vanliga:** vid Capital, i regionerna och på några småöar.
  *(förslag: ett nätverk, man reser mellan dem man har rört, i stället för dagens slumpade par; ingen på Rift Isle)*

Rift Isle hör till Stone Watchers quest. *(förslag: en annan kapten seglar dit sent i questen)*

## Hollowfrost och dungeons (tankar)

- Ö med **extrem kyla**, man tar sig dit långt fram i spelet.
- En **liten hamnstad**, som är hubben.
- En **portal** till en dimension med dungeons: en karta med monster, loot och bossar.
- Bossen i slutet av en nivå låter en gå **djupare** till nästa nivå, eller **tillbaka till hubben**.
- Senare: **endless dungeons**.

## Sjöar, Wardholms utkanter och småöarna *(förslag, utritade på kartan)*

Sjöar: Heron Water (i The Warded Wood, fiskarfamiljen), North Mere (Wardholm), Mirrormere, Highwater, The Still Ice (frusen), The Oasis.

| Plats | Vad | Belöning |
|---|---|---|
| **Stonehowe** (norra Wardholm) | Gammalt stenbrott där muren höggs. Grotta och bra sten | Första riktiga malmen, ledtråd om muren |
| **Cinder Fields** (södra Wardholm) | Vägen folket flydde efter branden: övergivna vagnar, gravar, brev | Lore, Ashford-nycklar |
| **Frostwatch** (norra ön) | Släckt fyrtorn, nästa länk i signalkedjan. Tänd det | Stormen lugnar, säker väg till Hollowfrost |
| **Sunken Temple** (södra ön) | Waybound-tempel, halvt under vatten, pussel | Sandfolkets skrift om pakten |
| **Smugglers' Cove** (sydväst) | Smugglarläger | Handlare med ovanliga varor, båtuppdrag |

Regel: varje ö har en sak man inte får någon annanstans. Ingen magi innanför muren.

## Senaste kartändringar (2026-12-13)

- All text på kartan är på engelska. Småöarna har namn *(förslag)*.
- **Scorched Barrens** är en egen ö i söder (Elkwight Ruins), inte längre intill Capital.
- **The Sunwall** med **Sun Gate** stänger av Dunewell-delen av The Sunsands vid ett smalt näs.
- **The Wardens' Clearing** (finns redan i spelet) är utritad utanför The Old Ward. *(användaren skrev "wardens crossing";
  tolkat som Clearing)*
- Många POI:er *(förslag)*; namnen står i `maps/fixed_world_detail.py`.

## Får inte tappas bort *(förslag)*

- En lista över alla biomer, grottbiomer, strukturer, djur och malmer, var och en med en bestämd plats. Jungle, badlands,
  cherry grove, dark forest, mangrove och mushroom island är inte utritade än.
- Ett test som går igenom hela kartan och säger ifrån om något saknas.
- Wardholm måste ha allt som krävs för de första åldrarna och main quest.

## Öppet

- Var draken (The World Eater) är.
- Allt märkt *(förslag)* ovan.
