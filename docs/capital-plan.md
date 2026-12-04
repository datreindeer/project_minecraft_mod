# Huvudstaden, Capital (#24)

Status: **ritning 2 godkänd, muren följer den och planen finns som data (v0.333.0, 2026-12-04).** Besluten är användarens. Det märkta *(förslag)* är Claudes.

## Beslut
| Område | Beslut |
|---|---|
| Antal | En per värld, 3 000–8 000 block från spawn |
| Hitta dit | Rykten från borgmästarna |
| Storlek | 800×800 eller mer innanför muren |
| Layout | Helt handritad, samma stad i alla världar |
| Stil | Olika per distrikt (t.ex. hamnen i trä, adeln i vit sten, slottet mörkt och mäktigt) |
| Biom | Egen biom. Muren börjar vid biomgränsen och går hela varvet runt |
| Mur | Oregelbunden efter terrängen, raka murstycken mellan torn |
| Mark | Nivåer: hamnen lägst, slottet högst på en kulle |
| Vatten | En flod rakt igenom, in och ut genom muren, med hamn längs floden |
| Hamn | Man kan resa med båt härifrån till andra platser |
| Distrikt | Slott, shop district, hamn, Melee/Archery/Magic Guild, adelskvarter, slum, torg, värdshus, arena, tempel, bibliotek, katedral med kyrkogård, kloaker/katakomber/tjuvmarknad |
| Shops | Alla vanliga shopkeepers, unika butiker, bank/växling, beställningar hos hantverkare |
| Liv | Många invånare syns, men bara de nära spelaren är aktiva |
| Vakter | Svarta riddare: mörk rustning med egna modeller, långsvärd, sköld, crossbow |
| Skydd | Inga block kan brytas eller sättas |
| Event | Dygnsrytm, turneringar, högtider och parader, belägring |

## Byggt (v0.331.0)
- **Plats:** vägnätet väljer platsen från seeden (`RoadNetwork.capital()`, 3 600–7 400 block från spawn, torr och
  ganska jämn mark). Capital är ett nav i vägnätet. Vägarna slutar vid portarna, och muren är ett hinder som vägar går runt.
- **Muren:** `CapitalRing` (radie 560, gång 40 över marken) skapas **med världen, chunk för chunk**, som vägarna
  (`CapitalFeature`, sista dekorationssteget). Alla höjder kommer från terränggeneratorn, så varje chunks del av mur,
  portar och mark beror bara på seeden, oavsett i vilken ordning chunks skapas. Bygget är uppdelat i steg (torn, mur,
  porthus...). Ett steg räknas ut en gång och sparas per chunk i en begränsad cache, och varje chunk skriver sin del.
  Ljuset räknas av spelet som för all annan worldgen. Loggen visar ms per chunk och per steg.
- **Innanför:** inget växer eller genereras innanför muren, i ett band runt den (cirka 40 block ut från murlinjen) eller
  vid portarna (träd, plantor, stenblock, sjöar, snö och modens dekorationer stoppas där; malm och grottor finns kvar).
  Marken formas efter planens nivåer. Där ska staden byggas.
- **Portar:** porthus med två torn, gjutpall och portcullis, och en slingrande stenväg ut med stenbro över vattendrag.
  Alla portar är **stängda**: vinschen är låst (`GateWinchBlockEntity.locked`).
- **Vakter:** `CapitalGuard`. Två Capital Guards står vid varje port och en Capital Guard Captain framför porten
  (`CapitalGate`). Högerklick på kaptenen ger "huvudstaden är stängd tills vidare" och advancement *The Gates Are Shut*.
- **Capital Emblem:** en krönt guldtorn på en blå sköld med guldkant (`scripts/capital_emblem.py`, samma blått och guld
  som vimplarna). Det finns på vakternas sköldar, tabarder och kaptenens kappa, och som Capitals ikon på kartan och i dashboarden.

## Ritning 2 (godkänd 2026-12-04)
![Toppvy](concept/capital_map_v2.png)

Skapas av `scripts/gen_capital_map.py` (koordinater i block, origo mitt i staden). 1170×1162 block, yta som 1072×1072,
mur cirka 3 950 block. Fyra landportar, två vattenportar, nivåer +0 till +46. Biomerna runt om är ett förslag.
Nytt mot [förslag 1](concept/capital_map.png): större slott med yttre och inre borggård och egen port, rak paradgata,
egen stil per distrikt, tempel i park och hantverkarmarknad i öster, saluhall och hantverksgator, Magic Guild på egen
höjd, fängelse, småtorg med brunnar och en förgård utanför Kungsporten för dem utan tillträde.

## Planen som data (v0.333.0)
`scripts/gen_capital_map.py` ritar kartan och skriver samtidigt det spelet bygger efter, så ritningen finns bara på ett ställe:
- `data/mechanical/capital/plan.json`: murens 21 hörn, portarna A–D (vid ett hörn), de två vattenportarnas murstycken,
  landmärkena 1–29 med namn och läge, och namnen på nivåer, marktyper och distrikt.
- `data/mechanical/capital/plan.png`: en pixel per block (1218×1210, från x0/z0 i json). R = marknivå över floden
  (0, 6, 14, 24, 30, 36, 46, och 255 utanför muren), G = marktyp (ground, water, quay, street, square, green, building, pier,
  bridge), B = distrikt (common, castle, noble, scholar, craft, east, harbour, slum, magic).
- `CapitalPlan` läser in båda (`level`, `kind`, `district`, `radiusAt`). `CapitalRing.layout` sätter ett stort torn på varje
  hörn, runda torn emellan (högst cirka 72 block isär) och portarna där ritningen har dem. Vägnätet följer samma murlinje.
- Vattenportarna är vanlig mur än så länge. De byggs med floden (steg 3).
- Floden ligger i planen på sina terrassers nivå (+6 och +14 i norr). Markformningen sänker den och lägger kajer.

## Marken formad (v0.334.0, ändrad efter provkörning)
- `CapitalGround` formar varje chunk direkt efter att den tömts: höjd = bas + planens nivå, **ända fram till muren**
  (ingen naturlig remsa och ingen övergång längre).
- Basen är flodens vattenlinje: medianen längs muren av (fältets mark strax utanför − planens nivå strax innanför), så
  staden möter landet runt om så nära planen tillåter. Räknas en gång från terränggeneratorn.
- Muren står på stadens mark på insidan och på fältets mark på utsidan (`CapitalRing.ground`). Murgången ligger 40 över
  fältets mark och minst 20 över den högre av de två sidorna.
- Stödmurar i Capital-ashlar med coping överst bara där två terrasser i planen möts (och mot floden). Kajen har ashlar ovanpå.
- Floden grävs 5 under basen och fylls till basen, nu ända fram till muren (vattenportarna är vanlig mur tills steg 3).
- Världens floder (`RiverWater`) ritar inget innanför murlinjen eller under muren och dess fot. Där en flod möter muren
  utifrån är det inte löst än (väntar på beslut om floden genom staden).
- Porten ligger i höjd med fältet strax utanför. Från stadssidan leder en rak ramp i steg om ett block (coping-trappor,
  stenmurar med coping på sidorna) upp eller ner till stadens mark. Förgården har stenmurar åt båda håll, och allt porten
  gräver eller fyller slänts av mot landet (högst ett block på två), så inga lodräta jordväggar eller gropar blir kvar.
- Portens stenväg slutar rakt ut från porten (`CapitalRing.roadEnds`), och världens väg börjar exakt där, i samma höjd och riktning.
- Gator har ingen ramp eller trappa mellan nivåerna än. Det kommer med gatorna (steg 4).

## Inträde och rykte
- Ett **globalt villager-rykte**, skilt från stadsryktet, som kan öka och sjunka.
- Det ökar av borgmästarnas quests, försvar av städer, handel och gåvor samt nya hjälpuppdrag.
- Svårighet medel: ungefär tre städer hjälpta ordentligt.
- Utan tillräckligt rykte jagar vakterna dig och kastar ut dig, med böter.
- Det går att ta sig in ändå, men det är svårt (natten, simma in via floden, förklädnad, muta).

## Kungen
- Sitter på tronen. Vakterna släpper bara in den som har nog rykte.
- 10–12 quests i akter. Tema: kungen är sjuk eller förbannad, och hot utifrån.
- Belöningar: titel med egen rustning, ett unikt vapen eller föremål, snabbresa till huvudstaden.

## Gillen
- Man får gå med i alla tre men har ett huvudgille (högsta rangen och bästa belöningen). Byte kostar.
- Krav: skill-nivå och ett prov.
- Ger: ranger och quests, träning, nya förmågor, unik utrustning.
- Magic Guild byggs med staden. Magisystemet planeras som eget projekt efteråt.

## Tekniskt, att undersöka först
- 800×800 är cirka 2 500 chunks. Det går troligen inte som en vanlig struktur, så staden bör byggas chunk för chunk ur en fast ritning.
- Biomen kan inte komma ur klimatet (våra biomer är 5–10 km). Regionmotorn måste välja platsen och forma mark, flod och biom efter ritningen.
- En fast layout kan roteras så att floden ansluter till regionmotorns flodnät.
- Mäts tidigt: genereringstid, antal entiteter, serverns tick-tid.

## Ordning *(förslag)*
1. Toppvy av stadsplanen (mur, flod, distrikt, nivåer). **Godkänns innan något byggs.**
2. Teknikprov: plats i världen, biom, mark, flod. Mätningar.
3. Mur, portar, vattenportar, gator.
4. Globalt rykte, vakter, utkastning, vägen in.
5. Distrikt ett i taget, med provbyggen och bilder.
6. Shops, bank, beställningar, invånare, dygnsrytm.
7. Kungens questline.
8. Gillena.
9. Båtresor, turneringar, parader, belägring, under jorden.

## Öppna frågor
- Stadens namn, kungens namn och rikets historia.
- Vad förbannelsen är, och om quest och belöningar gäller per spelare eller per stam (en gång per värld?).
- Poäng och trösklar för det globala ryktet.
- Vart båtarna går.
- Hur belägringen startar och vad som händer om den förloras.
- Kan viktiga NPC:er dö? *(förslag: nej)*
