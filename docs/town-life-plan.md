# Livet i staden: varför man går dit (TODO, plan 2026-12-19)

Status: **faserna 1–12 byggda**, resten plan. Allt märkt *(förslag)* är Claudes val och inte bekräftat.

Bakgrund: efter första provspelet av stadsländerna (`town-lands-plan.md`) frågade användaren:
1. Varför ska man gå dit? Finns det saker som bara säljs där?
2. Kan stadens gille erbjuda spelaren något?
3. Finns det uppdrag som ger spelaren något att göra?

Användaren valde alla tolv förslagen nedan. Planen gäller de nya stadsländerna och, där det står, de fattiga byarna. De gamla villager-städerna genereras inte längre och får inget av detta.

## 1. Beslut

| # | Sak | Förslag till utformning |
|---|---|---|
| 1a | **Hantverkares specialvaror** | Varje stad säljer 2–3 saker som bara finns i städer, hos den som har yrket. Vilka väljs ur stadens seed bland de yrken staden faktiskt har, och efter klimatet (`TownSites.Site.style`). Tempererad: smedens **town-forged** verktygsdelar, väverns **Fine Wool Cloak**, bagarens **Journey Bread**, örtkvinnans **Warming Draught**. Öken: dadlar och kryddor (finns redan: `dried_dates`, `sweet_spice`, `golden_spice`, `pickling_spice`), **Woven Rug**, **Cooling Draught**. Savann: **Beaded Necklace**, **Cooling Draught**, torkat kött. Varorna tas ur lagret (`TownWork`) som all annan handel |
| 1b | **Tjänster** | Smeden **lagar** ett verktyg för mynt och **förstärker** det en gång (+25 % hållbarhet, raden "Reinforced"). Sadelmakaren i stallet säljer sadel, **Saddlebags** och läderbarding. Förvaltaren i borgen har **valvet** (en kista per spelare, samma innehåll i alla städer, avgift per insättning) och myntväxlingen som borgmästaren hade. Värdshuset **hyr ut en säng**: man sover där och vaknar där efter döden i 3 dagar. Stallet **hyr ut en häst**, som går hem av sig själv efter 3 dagar eller när man lämnar den i ett annat stads stall *(förslag)* |
| 1c | **Marknadsdag** | Var 7:e dag, med olika dag i varje stad efter seeden. En karavan av en sort staden inte har (`trader_kind`: `eastern`, `herbs`, `jewelry` …) ställer sig på torget från 08 till 18 och säljer frön och plantor från andra klimat (`TownCrops`, `Farming.climate`), ädelstenar och kartor. Månglarna får dubbelt förråd. Värdshuset och invånarna säger vilken dag nästa marknad är *(förslag)* |
| 1d | **Kartor och rykten** | Värdshusvärden säljer kartor (som gruvarbetarens `Miners.veinMap`) till en ruin, en grotta, en annan stad eller en fattig by. **Rykten:** en invånare på torget eller i värdshuset kan berätta om en plats ("they say there is a barrow two days east"). Platsen blir ett märke på spelarens egen karta (M), som "hört om" innan man varit där. Högst ett rykte per invånare och dag *(förslag)* |
| 2a | **Medlemskap med grader** | Gillesmästaren (`TownGuild.onInteract`) tar in den som klarar ett **prov** och har lägsta skill-nivå 10 i gillets skill (Magic, Archery, Melee). Prov: magi, träffa 6 mål i runcirkeln på 60 s; båge, 10 pilar mot driven, minst 60 poäng; närstrid, sparra mot en medlem tills en är nere på halva hälsan. Fyra grader *(förslag)*: **Apprentice, Journeyman, Adept, Master**. Medlemskapet gäller gillets sort i alla städer. Man kan vara med i alla tre. Gillena i städerna är novisgillen: Wizard Order i Capital är kvar som det höga magigillet |
| 2b | **Träning** | Betala mästaren (från 5 Copper, billigare med grad) för en timme på gårdens dockor, skyttelinje eller runcirkel. Varje träff ger skill-XP (`Skills.addXp`). Tak: högst 300 XP per dag och skill, och ingen XP över skill-nivå 30 *(förslag)*. Över det lär man sig bara ute i världen |
| 2c | **Gillesvaror** | Bara för medlemmar, fler varor ju högre grad. Båge: **Bodkin Arrow**, **Guild Longbow**. Närstrid: town-forged svärdsblad och parerstänger (samma kvalitet som 1a). Magi: runor (`rune_of_*`) och färdiga novisstavar (`Staffs.make` med `StaffStats.NOVICE_BENCH`). Inga arkana saker i städerna |
| 2d | **Gillesuppdrag** | 3 uppdrag per grad, efter samma maskineri som borgmästarens. Döda ett visst monster (Draugr, Mother Phantom, Mara …), vinn en tävling (som provet, men svårare), hämta en magisk ingrediens (Arcane Dust, Moonwood, en flawless gem). Alla uppdrag i en grad ger nästa grad |
| 3a | **Anslagstavla** | Ett nytt block, **Notice Board**, på varje torg. Varje gryning sätts 3–5 lappar upp (fler i en stor stad). Man tar en lapp (**Posted Notice**), gör jobbet och lämnar lappen till den som skrev den. Fyra sorter: **leverera** en vara som lagret saknar, **jaga** en vargflock som tar får vid fårfållan, **eskortera** en kärra till en fattig by, **hitta** en försvunnen person. Lönen är mynt och rykte. Högst 2 lappar åt gången *(förslag)* |
| 3b | **Folkets egna önskemål** | När lagret saknar det en invånare behöver för sitt arbete ber hen om det: bagaren vete, smeden malm eller kol, väveren ull. Bonden ber om hjälp med skörden och man får då skörda och så om på hens åker. Det ger rykte med staden och **gunst** hos den personen, som sänker priserna hos hen (högst −25 %) *(förslag)* |
| 3c | **Stadens försvar** | Under en Blood Moon eller ett larm (`TownAlarm`) räknas monster man dödar på stadens mark. I gryningen betalar vaktens sergeant vid baracken ut mynt och rykte. Efter 3 försvarade nätter får man **Watch Badge**: vakterna larmar en när staden anfalls, går på det man slåss mot och låter en vara på muren *(förslag)* |
| 3d | **Lordens kedja** | Lordens och damens linje (`MayorQuests` via `Ruler`) får 4 nya steg efter `signet`, bara i stadsländerna. Sista steget ger titeln **Baron** eller **Baroness of <stad>** och ett eget hus i staden: ett hem nära torget som tas ur planen, där spelaren får bygga och bryta inne på tomten. Titeln syns i namnet ovanför huvudet och i chatten |

## 2. Det som redan finns och återanvänds

| Behov | Finns i dag | Fil |
|---|---|---|
| Lager, brist och pris | Gemensamt lager per stad, `SHORT` ger högre pris, slutsålt vid tomt lager | `village/TownWork.java` (`stock`, `offers`, `product`) |
| Handelslistor | Data-drivna `trade_set` per yrke och nivå | `data/mechanical/trade_set/`, `TownWork.trades` |
| Rykte | Rykte per folk och spelare, `HOSTILE −40`, `FRIENDLY 30`, `BEST_FRIENDS 80`, priser efter rykte | `people/Tribe.java` (`addReputation`, `REPUTATION`), `village/Towns.java` (`tribeAt`, `protectedLand`) |
| Mynt | Copper, Silver, Gold, Coin Purse, betalning | `Coins.java` (`pay`) |
| Uppdrag | `OakQuests.Quest` med `Task` (BRING, SLAY, BOSS, SKILL, FEE …), framsteg per stam, skärmen `client/people/OakQuestScreen` | `people/OakQuests.java` |
| Lordens linje | 8 steg, belöningar Town Tabard, Stable Writ, Town Signet | `village/MayorQuests.java` (`QUESTS`, `Ruler`) |
| Samtal med knappar | `TribeDialog.open`, `Talker.answer(player, choice)` | `people/TribeDialog.java` |
| Gillet | Mästare, medlemmar, gårdens dockor, drivor, ring, runcirkel | `village/TownGuild.java`, `TownBuildings` |
| Gillesmedlemskap (Capital) | Wizard Order: avgift till Guild Master | `people/GuildMaster.java` (`join`), `people/WizardGoods.java` (`GUILD_FEE`) |
| Skills | XP, nivåer, perks | `skills/Skills.java` (`addXp`, `level`), `skills/Skill.java` |
| Invånare och yrken | Rullor, arbetsplatser, dygnsrytm, repliker | `village/TownResidents.java`, `TownResident` |
| Vakt och larm | Vakter, skift, larm, portvakt, Blood Moon-porten | `village/TownWatch`, `TownAlarm.java`, `TownNight.java`, `BloodMoon.java` (`isActive`) |
| Karavaner | Karavansorter som data, handelsskärm | `people/Caravans.java`, `people/CaravanTrade.java`, `data/mechanical/trader_kind/` |
| Kartor | Explorer-karta med kryss | `people/Miners.java` (`veinMap`) |
| Spelarens karta (M) | Platser, märken, utforskat per grupp | `map/MapNetwork.java` (`Features`), `client/map/MapMarks.java` |
| Kalender | Dag, månad, årstid | `Calendar.java` (`day`, `hour`) |
| Temperatur | Kyla och värme på spelaren | `Temperature.java` |
| Verktyg | Dynamiska verktyg av delar, Tool Station | `docs/skills-and-tools-plan.md`, `ToolStationRecipes` |
| Utrustningsplatser | Cloak, neck, charm, ring, hip, back | `equipment/`, taggarna `mechanical:equipment/<slot>` (`scripts/gen_equipment.py`) |
| Novisstavar och runor | Novice Staff Maker's Bench, 12 runor, Rune Pouch | `magic/Staffs.java`, `StaffStats.NOVICE_BENCH`, `docs/staff-crafting-plan.md` |
| Nedslagen, inte död | Sparring kan sluta utan död | `clan/Downed.java` |
| Kärror | Kärra och vagn med dragdjur, vägföljning | `TravoisEntity`, `people/CaravanNavigation.java` |
| Rum i värdshuset | 4 gästsängar på övervåningen | `village/Medieval.java` (värdshuset) |
| Förvaltaren | Har en plats i borgen, ingen syssla | `TownCastleRooms` |
| Stallet | Byggnad finns, Drover sålde djur i de gamla städerna | `TownBuildings`, advancement `town_drover` |

Capital har ingen egen uppdragsram än (`capital-quests-plan.md` är inte skriven). Anslagstavlan byggs därför så att Capital kan använda den senare.

## 3. Nya saker

Få men genomarbetade. Alla får egna texturer och modeller efter `quality-bar.md`: detalj och känsla, men i Minecrafts stil.

| Namn | Sort | Vad den gör | Var den säljs eller fås |
|---|---|---|---|
| **Town-forged** (kvalitet, inte ett eget item) | Datakomponent på verktygsdelar | +10 % hållbarhet och fart på delen, raden "Town-forged" | Smeden (1a), närstridsgillet (2c). Bara metaller i spelarens ålder |
| **Reinforced** (kvalitet) | Datakomponent på verktyg | +25 % max hållbarhet, en gång per verktyg | Smedens tjänst (1b) |
| **Fine Wool Cloak** | Cloak-plats | Värmer (`Temperature`), i stadens färger | Väveren, tempererade städer |
| **Woven Rug** | Block, 3 mönster | Möbel, 1×2 matta | Väveren, ökenstäder |
| **Beaded Necklace** | Neck-plats | +1 Trading-nivå | Krämaren, savannstäder |
| **Journey Bread** | Mat | Mättar mycket, stackas till 64, äts snabbt | Bagaren |
| **Warming Draught** | Dryck | Skyddar mot kyla i 10 minuter | Örtkvinnan, tempererade städer |
| **Cooling Draught** | Dryck | Skyddar mot hetta i 10 minuter | Örtkvinnan, öken och savann |
| **Saddlebags** | Hästutrustning | Ger en häst 9 platser förvaring | Sadelmakaren i stallet |
| **Guild Badge** | Charm-plats, 3 sorter (magi, båge, närstrid) | Visar grad. Rabatt i gillet, öppnar gillesvaror och bänkar | Fås vid Journeyman |
| **Guild Cloak** | Cloak-plats, 3 sorter | Mästarens mantel, ren prydnad plus gillets skill +2 | Fås vid Master |
| **Bodkin Arrow** | Pil | Går igenom rustning | Bågskyttegillet |
| **Guild Longbow** | Båge | Längre räckvidd och mer skada än Horn Bow | Bågskyttegillet, Adept |
| **Notice Board** | Block | Visar dagens lappar, öppnar tavlans skärm | Står på torget. Går inte att tillverka *(förslag)* |
| **Posted Notice** | Item | Ett uppdrag från tavlan. Texten säger vad, var och lön | Tavlan |
| **Watch Badge** | Neck-plats | Vakterna larmar en och slåss bredvid en | Vaktens sergeant, efter 3 nätter |
| **Letters Patent** | Item | Bevis på titeln. Visar staden och huset | Sista steget i lordens kedja |

Inga nya saker behövs för valvet, sängen, hyrhästen, kartorna, rykten och marknadsdagen. Där används vanilla eller sådant som redan finns.

## 4. Faser

Varje fas är lagom för en agent i ett svep. Varje fas uppdaterar `registry.html` och dess anteckningar, åldersdokumenten (`docs/ages/`) och `progression.json` där det behövs. Alla advancements läggs i Wilderness-fliken efter `town_gate` (`scripts/gen_advancements.py`, ges från Java). Bara de egna gametesterna körs i fasen. Hela sviten körs en gång på slutet.

Namnet "Market Day" är redan taget av `town_market`, så marknadsdagen får ett annat.

### Fas 1: Specialvaror (1a)
- Nya `trade_set`: `mechanical:town_smith`, `town_weaver`, `town_baker`, `town_herbalist`, `town_desert`, `town_savanna`. `TownWork.trades` lägger till dem efter yrke, klimat och seed. Högst 3 specialvaror per stad.
- Datakomponenten Town-forged och raden i verktygens stats.
- Items: Fine Wool Cloak, Woven Rug, Beaded Necklace, Journey Bread, Warming Draught, Cooling Draught.
- Gametester: `town_goods_unique` (varorna finns bara i stadens listor, inte hos karavaner eller stammar), `town_goods_climate` (öken säljer dadlar och rug, ingen kappa), `town_goods_store` (slutsålt när lagret är tomt).
- Advancements: `town_wares` "Made in Town" (köp en specialvara), `town_forged` "Town Steel" (sätt ihop ett verktyg av en town-forged del).

- **Byggt (v0.470.0):** allt i listan. Specialvarorna ligger i `trade_set/town_goods/<sort>` (smith, baker, weaver, herbalist, desert, desert_market, savanna, hot_herbalist) och väljs i `village/TownGoods.java`. Town-forged delar visas bara upp till den metall spelaren nått (åldersflikarnas root). Fine Wool Cloak färgas i stadens fältfärg, men bara på kroppen och ikonen. Själva capen ritas inte i färgen (`EquipmentLayer` färgar inte). Testet `town_goods_unique` läser trade-filerna och karavanernas `trader_kind`. Stammarnas Java-byten kontrolleras inte. Cooling Draught märks bara där hettan går över 14, alltså vid ventiler och i öknens middag.

### Fas 2: Smed, sadelmakare och stall (1b del 1)
- Smeden: knapparna "Mend" och "Reinforce" i samtalet. Priset efter metall och skada.
- Sadelmakaren: en ny post i stallet (`saddler`). Säljer sadel, Saddlebags och läderbarding.
- Hyrhäst: stallmästaren (`stablemaster`) hyr ut en häst för en deposition. Hästen märks som hyrd och går hem efter 3 dagar. Lämnas den i ett annat stads stall får man depositionen tillbaka.
- Gametester: `town_smith_mend`, `town_smith_reinforce` (bara en gång), `town_saddlebags`, `town_stable_hire` (hästen försvinner hem och depositionen kommer tillbaka).
- Advancements: `town_mended` "Good as New", `town_reinforced` "Built to Last", `town_saddlebags` "Packed for the Road", `town_hired_horse` "A Horse for Hire".

- **Byggt (v0.470.0):** allt i listan. `village/TownServices.java` har knapparna Mend this och Reinforce this hos smeden, verktygssmeden, rustningssmeden och vapensmeden. Priset är (10 + 10 per metallsteg) gånger slitaget, och Reinforce kostar 2 × metallvärdet + 20. Sadelmakaren och stallmästaren har egna poster i `Medieval.stables`. Hyrhästen kostar 3 Silver i avgift och 2 Gold i deposition och följs i SavedData `town_horse_hires`. Inte byggt: Saddlebags syns inte på hästen, och de kan bara tas av om hästen dör eller hyran går ut.

### Fas 3: Värdshuset och förvaltaren (1b del 2, 1d)
- Värdshuset: hyr en gästsäng (1 Silver för 3 dagar). Man vaknar där efter döden, gravarna (`graves/`) fungerar som förut.
- Förvaltaren: valvet (en kista per spelare, samma i alla städer, avgift 1 Copper per insättning) och myntväxlingen från `MayorQuests` (`exchanges`). Advancementet `town_exchange` ges som förut.
- Kartor hos värdshusvärden: ruin (`WardRuins`, Elkwight-ruiner), grotta, en annan stad, en fattig by. Bygger på `Miners.veinMap`.
- Rykten: en ny attachment med "hört om"-platser per spelare. `MapNetwork.Features` skickar med dem, och kartan ritar dem blekare tills man varit där.
- Gametester: `town_inn_rent` (sängen sätter spawn, går ut efter 3 dagar), `town_vault` (samma innehåll i två städer, ingenting försvinner när man dör), `town_maps` (kartan pekar på en riktig plats), `town_rumour` (platsen kommer med på kartan, ett rykte per person och dag).
- Advancements: `town_inn_room` "A Room for the Night", `town_vault` "Safe Keeping", `town_map` "The Innkeeper's Map", `town_rumour` "Word on the Street".

- **Byggt (v0.470.0):** `village/TownInn.java` och `TownVault.java`. Gästsängen är närmaste säng runt värdshusvärden som ingen invånare sover i. Den sätts som spawn och tas bort när de 3 dagarna gått. Valvet är SavedData `town_vaults`, och testet kör en codec-rundtur som vid en omstart. Kartorna säljs i värdshusvärdens handel: närmaste andra stad (inom 6000), fattiga by (inom 3000) och Elkwight-ruin. Rykten ger knappen "Any news?" hos värdshusvärden, tapparna och alla som har rast. De ritas bleka på kartan med namn och "heard of". Inte byggt: grottkartor (`Miners.veinMap`) och kartor till `WardRuins`. Gränsen ett rykte om dagen per person sparas inte, så den nollställs vid omstart.

### Fas 4: Marknadsdag (1c)
- Var 7:e dag i varje stad, efter seeden. En karavan av en sort som passar ett annat klimat ställer sig på torget 08–18.
- Nya `trader_kind`-filer för marknaden: frön och plantor från andra klimat, ädelstenar, kartor. Gamla sorter återanvänds där de passar.
- Repliker om nästa marknad hos värdshusvärden och månglarna.
- Gametester: `town_fair_day` (karavanen kommer rätt dag och går i skymningen), `town_fair_goods` (frön från ett annat klimat).
- Advancement: `town_fair` "The Fair Comes to Town".

- **Byggt (v0.470.1):** marknaden kommer **var 4:e dag** (beslutet i avsnitt 5, inte var 7:e), med en förskjutning efter seeden, och står på torget 08–18 (`village/TownFair.java`). Platsen är en bar torgcell 8–12 block från mitten, bort från borgen, med plats för vagnen (`TownWork.places`, platsen `fair`). Karavanen är stor, alltså vagn och sällsynta varor. Den sätts upp på sin plats och går vid 18 som andra karavaner. SavedData `town_fairs` ser till att det blir en karavan per marknad. Varannan marknad kommer frön och plantor från det andra klimatet: `southern_seeds` till tempererade städer, `northern_seeds` till öken och savann. Mellan dem kommer `maps` (kartor, kompass, papper, penna, bläck) eller `jewelry`, men jewelry aldrig till öknen där den hör hemma. De tre nya sorterna har vikt 0 och kommer bara till marknader. De har egna skins och capes (`gen_tribe_skins.py`, `gen_capes.py`). Värdshusvärden, tapparna och månglarna säger när nästa marknad är och vad som kommer. Advancementet `town_fair` ges vid handel med marknadens karavan. Inte byggt: månglarna får inte dubbelt lager på marknadsdagen, och karavanen går inte in genom porten (den sätts upp direkt på torget).

### Fas 5: Gillet, medlemskap och grader (2a)
- `TownGuild.onInteract`: mästaren erbjuder provet när skill-nivån räcker. Proven bygger på gårdens befintliga mål. Sparringen slutar vid halv hälsa, ingen dör.
- Grad per spelare och gillessort (attachment). Guild Badge vid Journeyman och Guild Cloak vid Master.
- Gametester: `town_guild_trial_melee`, `town_guild_trial_archery`, `town_guild_trial_magic`, `town_guild_rank` (graden gäller i en annan stad med samma sorts gille).
- Advancements: `guild_apprentice` "Taken On", `guild_journeyman` "Journeyman", `guild_adept` "Adept", `guild_master` "Master of the Guild".
- **Byggt (v0.480.0):** `GuildRanks` (grad per spelare och gillessort, attachment `town_guild`, följer med vid döden; Badge of the Circle/Bow/Blade i Charm-platsen, Cloak of the Circle/Bow/Blade i Cloak-platsen med +2 i gillets skill), `GuildYard` (proven: magi 6 träffar med spells på arcane-målen på 60 s, bågskytte 10 pilar och 60 poäng på 120 s, närstrid en sparring med en ur gården tills någon är nere på halv hälsa; kräver nivå 10 i skillen). Mästaren (Enchanter, Guildmaster) visar knappen "Take the trial" i samtalet. Gametesterna gick igenom.

### Fas 6: Träning och gillesvaror (2b, 2c)
- Träningstimme mot avgift. XP per träff, dagligt tak och nivåtak.
- Gillets lista per grad: Bodkin Arrow, Guild Longbow, town-forged svärdsdelar, runor, novisstavar.
- Gametester: `town_guild_training` (XP per träff), `town_guild_training_cap` (inget över taket), `town_guild_goods` (bara medlemmar, rätt grad).
- Advancements: `guild_training` "Practice Makes Perfect", `guild_goods` "Members Only".
- **Byggt (v0.480.1):** `GuildTraining` (knappen "Train an hour": 5 Copper, mindre per grad och med Badge; XP per träff i mästarens gård, 300 XP om dagen, inget över nivå 30), `GuildGoods` (knappen "Shop" för medlemmar: runor och novisstavar, Bodkin Arrow (järnåldern, halva rustningen), Guild Longbow (Adept, bronsåldern), svärdsblad efter ålder; Badge ger 10 % rabatt). Town-forged svärdsdelar finns inte på den här grenen (fas 1), så gillet säljer vanliga blad. Magins träning räknar alla gårdens mål, inte bara runcirkeln.

### Fas 7: Gillesuppdrag (2d)
- En ny uppdragslinje per gillessort med `OakQuests.Quest`. Nya `Task`-sorter: `HUNT` (ett visst monster) och `CONTEST` (vinn en tävling).
- Gametester: `town_guild_quest_hunt`, `town_guild_quest_contest`, `town_guild_quest_rank` (alla uppdrag i en grad ger nästa).
- Advancement: `guild_quest` "For the Guild".
- **Byggt (v0.480.2):** `GuildQuests` (knappen "Quest" för medlemmar, mayorns skärm i gillets färger med Badge som medalj; nio uppdrag per sort, tre per grad: BRING, HUNT (`LivingDeathEvent`, bara den sortens monster), CONTEST (startar ett svårare prov i `GuildYard`); det tredje i en grad ger nästa grad). Uppdragen syns inte i quest-boken (`QuestSync`), bara hos mästaren.

### Fas 8: Anslagstavlan, leverans och jakt (3a del 1)
- Blocket Notice Board (modell, textur, lappar som syns på tavlan). Det byggs in på torget i alla tre stilar, och `/town rebuild` tar med det.
- Dagens lappar ur stadens seed och dag. Leveranser väljs ur det lagret saknar.
- Jakt: en vargflock spawnas en bit från fårfållan, och lappen räknar bara de vargarna.
- Gametester: `town_board_daily` (nya lappar i gryningen, samma för alla spelare), `town_board_deliver` (lagret fylls, lön betalas), `town_board_cull`.
- Advancements: `town_notice` "Posted on the Square", `town_notices_10` "Odd Jobs" (10 lappar).

- **Byggt (v0.490.1):** tavlan är Capitals **Street Notice Board** (två poster, ett litet tak, lappar redan målade på den), inte ett nytt block. Den står på torget vid norra bänkens östra ände (`TownBuildings.dress`) i alla tre stilarna och kommer med i `/town rebuild`. Högerklick på den inne i ett stadsland öppnar en rad med dagens lappar (`village/TownNotices.java`); ett klick tar en **Posted Notice**. Tavlan görs vid första titten efter gryningen ur stadens seed och dag och sparas för dagen (SavedData `town_notices`), samma för alla. 3–4 lappar, 4–5 i en stad med minst 200 invånare. Leveranser väljs bland de varor lagret har minst av (vete, malm, kol, stockar, plank, ull, hudar, fisk, ägg, honung, järn), och den som skrev lappen är den invånare som behöver varan (mjölnaren vete, smeden malm och kol …). Varorna går in i lagret. Jakten sätter ut 3–4 **Grey Wolves** 24–32 block från herdens post när lappen tas; bara de vargarna räknas, vem som än dödar dem. Lappen lämnas med knappen **Hand in the notice** hos den som skrev den. Lön i mynt och +2 rykte med staden. Uppdragsslaget återanvänder `OakQuests.Task` (BRING, HUNT, nya ESCORT, FIND). Högst 2 lappar åt gången; slänger man lappen är uppdraget släppt. Samma lapp kan inte tas igen samma dag när den är klar. Inte byggt: lapparna på tavlan ändras inte med hur många som finns kvar (modellen har alltid sina papper).

### Fas 9: Anslagstavlan, eskort och försvunnen (3a del 2)
- Eskort: en kärra med dragdjur går längs vägen till närmaste fattiga by. Varg eller monster angriper på vägen. Lönen betalas när kärran är framme.
- Försvunnen: en invånare spawnas vilse inom ca 300 block, i en grotta, en ruin eller skogen. Man hittar hen, och hen följer en hem.
- Gametester: `town_board_escort`, `town_board_missing`.
- Advancements: `town_escort` "Safe Arrival", `town_missing` "Found and Brought Home".

- **Byggt (v0.490.1):** `village/TownEscorts.java`. **Eskort:** finns en fattig by inom 900 block kommer en eskortlapp varannan dag ungefär (förvaltaren, stallmästaren eller förrådsmannen skriver den). När den tas sätts en liten karavan med kärra och 2–3 vakter (sorten `foraging`) ner utanför muren på byns sida, och den går mot byn 20 block i taget (`Caravans.escort`, `onTo`). Halvvägs anfaller 3 Grey Wolves om dagen eller 3 zombier om natten, framför kärran. Lön (60 Copper + 1 per 5 block) när kärran är inom 16 block från byns mitt. Lappen misslyckas om ledaren dör, om kärran varit utom räckhåll i en minut (spelaren gick ifrån den) eller efter 2 dagar, och karavanen går då sin väg. **Försvunnen:** ungefär var tredje dag. Personen står 120–300 block ut, och lappen säger åt vilket håll och hur långt ("Last seen to the north-east, some 200 blocks out"). Hen sätts ut först när spelaren är inom 96 block, väntar tills spelaren pratar med hen och följer sedan efter (teleporterar om hen kommer mer än 24 block efter). Lön (90 Copper + 1 per 4 block) när hen är inne i stadens land, och hen går då in. Misslyckas om hen dör eller efter 2 dagar. Inte byggt: personen ställs inte i en grotta eller ruin, bara på marken där platsen hamnar; kärran följer inte vägnätet utan går rakt mot byn i korta etapper.

### Fas 10: Folkets egna önskemål (3b)
- Önskemål ur lagrets brist och yrket. En knapp i samtalet: "Can I help?".
- Gunst per spelare och invånare (rullans id). Gunsten ger rabatt bara hos den personen och följer med till den som flyttar in efter, i halv styrka *(förslag)*.
- Skördehjälp: man får skörda och så om på bondens åker så länge uppdraget pågår (undantag i `Towns.onBreak`).
- Gametester: `town_request_baker` (bagaren ber om vete bara när lagret saknar det), `town_request_favour` (rabatten), `town_request_harvest` (man får skörda, men inte bryta något annat).
- Advancements: `town_request` "A Neighbour's Favour", `town_harvest` "Many Hands".

- **Byggt (v0.490.2):** `village/TownRequests.java`. Knappen **Can I help?** syns hos den vars vara lagret har under 8 av (`TownWork.SHORT`): mjölnaren 16 Wheat (vete), bagaren 12 Wheat (mjöl), smeden 6 Raw Iron (järn), smältaren 12 Charcoal, väveren 8 White Wool, garvaren 6 Leather (hudar), sågaren 12 Oak Log, snickaren 24 Oak Planks. Har man varan lämnas den direkt och går in i lagret, annars säger personen vad hen behöver. Varje gång ger +1 rykte och 1 **gunst** hos just den personen (SavedData `town_favour`, per spelare och säng): 5 % rabatt per poäng i hens handel, högst 5 poäng (−25 %). **Skördehjälp:** bonden frågar alltid. Efter ja får spelaren i 5 minuter bryta grödor och så frön på åkermark inom 48 block från bondens post (undantag i `Towns.onBreak`, `onPlace` och `onRightClick`; allt annat är skyddat som förut). Efter 16 mogna grödor tackar bonden: gunst, +2 rykte och advancementet. Inte byggt: gunsten följer inte med till den som flyttar in efter, och bonden har ingen egen gunstrabatt att visa (bönder handlar inte).

### Fas 11: Stadens försvar (3c)
- Räkna monster man dödar på stadens mark under Blood Moon eller larm. En sergeant vid baracken betalar i gryningen.
- Watch Badge efter 3 nätter. Bäraren larmas som en vakt.
- Gametester: `town_defence_reward`, `town_watch_badge`.
- Advancements: `town_defender` "Held the Line", `town_watch_badge` "One of the Watch".

- **Byggt (v0.490.3):** `village/TownDefence.java`. Ett monster (Enemy eller `TownAlarm.isFoe`) som en spelare dödar på en stads mark medan larmet går (`TownAlarm.alarmed`) eller under Blood Moon räknas per spelare och stad och dygn (SavedData `town_defence`). Från gryningen dagen efter betalar **vilken vakt som helst** i staden (ingen egen sergeant): 4 copper per monster, 30 copper till för en Blood Moon-natt, och rykte (1 + kills/3, högst 5). Pratar man med en vakt utan något att få gör han som förut. En natt med minst 3 dödade räknas som försvarad, även om man aldrig hämtar lönen (då försvinner lönen men natten räknas). Efter 3 försvarade nätter i samma stad ger vakten **Watch Badge** (Neck-plats). Med den gör vakterna som för Town Tabard (sätter på det som slår bäraren och det bäraren slåss mot), och bäraren hör klockan: inom 400 block från en stad som larmar kommer ett rött meddelande och klockljud. Antalet Blood Moon-nätter sparas för lordens kedja (fas 12). Inte byggt: lönen gäller bara stadsländer (inte gamla städer eller byar), och badgen ger ingen egen stat.

### Fas 12: Lordens kedja (3d)
- 4 nya steg efter `signet`, bara när `Ruler.who()` är lorden eller damen *(förslag)*:
  1. `barrow`: döda en Draugr-ledare eller Necromancer i en ruin nära staden (BOSS).
  2. `bloodmoon`: försvara staden en Blood Moon-natt (bygger på fas 11).
  3. `tithe`: betala 10 Gold till borgen (FEE).
  4. `fealty`: bli bästa vän med staden (rykte 80) och svära trohet. Ger Letters Patent, titeln och huset.
- Huset: ett hem nära torget tas ur rullan (ingen invånare bor där längre). Tomten blir spelarens: bygga och bryta får man där, dörren är låst för andra spelare. `/town rebuild` rör inte spelarens hus.
- Gametester: `town_lord_chain` (stegen i ordning, bara i stadsländer), `town_lord_title` (titeln i namnet), `town_lord_house` (bygga inne på tomten men inte utanför, ingen invånare flyttar in).
- Advancements: `town_baron` "Baron of the Town", `town_house` "A House of One's Own".

- **Byggt (v0.490.4):** `village/MayorQuests.java` och `village/TownTitles.java`. Fyra steg efter `signet` i samma rad och samma skärm, men bara i ett stadsland (`TownTitles.lordly`: stammens stad är ett stadsland). En gammal stads borgmästare slutar efter 8 steg som förut (`FRIEND_QUEST` är nu fast 7). 1. `barrow` (BOSS): döda en Necromancer eller Runic Draugr inom 600 block från staden, 5 Gold. 2. `bloodmoon` (DEFEND): klaras när stadens vakt betalar ut en Blood Moon-natt med minst 3 dödade (fas 11) medan man står på steget, 4 Gold. 3. `tithe` (FEE): 10 Gold betalas med växel (`Coins.pay`), stapeln visar hur mycket guld man bär; belöningen är stadens egen banderoll (`Heraldry.banner`). 4. `fealty`: stapeln är ryktet upp till 80 (bästa vän). Eden ger **Letters Patent** och titeln. **Titeln:** en per stad (SavedData `town_titles`), ”Namn, Baron of Stad” på namnskylten, i chatten och i Tab-listan (`PlayerEvent.NameFormat` på servern, klienten får titlarna i paketet `town_titles` och gör om namnen). Har någon annan titeln vägrar eden och man står kvar på steget. Letters Patent: högerklick växlar Baron/Baroness och gör den staden till den man kallas efter (man kan vara baron i flera städer). **Huset:** det bebodda `home`-huset närmast torget, tomten plus ett block. De som bor där försvinner, och ingen ny flyttar in (`TownResidents.tick` hoppar över sängar i huset). Ägaren får bygga och bryta inom tomten (alla höjder), dörrar, grindar och luckor där är stängda för andra spelare, och `/town rebuild` hoppar över husets kolumner (`TownLandFeature.build` med `keep`). Inte byggt: dörren låser inte för monster eller invånare, huset följer titeln och inte klanen, och en gammal stads skärm visar 12 steg fast raden slutar vid 8.

### Fas 13: Putsning och prov
- En klientkörning (tyst) med bilder av tavlan, de nya sakerna i handen och på kroppen, gillets prov och marknaden.
- Hela gametest-sviten en gång.

- **Byggt (v0.491.1):** en tyst klientkörning (seed 12345, Oakhollow vid -5662,-4165, harnesset `TownShots` på grenen `feat/tl-p13`, inte för main) med bilder av tavlan och dess skärm, baronens namnskylt ("Dev, Baron of Oakhollow"), de nya sakerna i inventariet, vävda mattor, möbler på nära håll, magikerns tornbutik och studerkammare med Novice Staff Maker's Bench, en portvakt med det upprätta spjutet, och borgens porthus, portik och burspråk. Två fel rättade: **(1)** z-fight-fixen (`scripts/model_zfix.py`) växte lådor förbi modellens gräns (-16..32), så Bank Ledger Shelf, Great Throne och Stables Carriage laddades inte (saknad modell). Nu viker den tidigare lådan inåt i stället vid gränsen (v0.491.0). **(2)** Anslagstavlans skärm fick kistornas Sort-knapp, som låg över titeln och kunde blanda om dagens lappar på servern. Tavlan har ingen Sort-knapp längre (v0.491.1). Inte kollat: gillets prov och marknaden i bild, och om möbler flimrar i rörelse (en stillbild visar bara att inga lager syns igenom).

## 5. Öppna frågor (Claude bestämde natten 2026-12-19/20, användaren kan ändra)

1. **Marknadsdag:** var 4:e dag, inte var 7:e, så den hinner komma under en kväll. Den står på torget från morgon till kväll.
2. **Gillesgrad:** gäller gillessorten i alla städer. Man börjar inte om i nästa stad med samma gille.
3. **Titeln:** en titel per stad. Man kan bli baron i flera städer, men varje stad har bara en.

## 6. Risker

- **Stadens skydd:** huset, skördehjälpen och tavlans block kräver undantag i `Towns.protectedLand` och `Towns.onBreak`. Ett fel där öppnar hela staden för bygge eller stänger huset. Varje undantag får ett eget gametest.
- **Parallellt arbete på vakterna:** användaren har bett om bättre vakt-AI (fler vakter vid anfall, vakter som hjälper varandra, invånare som springer hem). Fas 11 bygger på `TownAlarm` och ska vänta tills det arbetet är klart, annars krockar det.
- **Progressionen:** specialvaror och gillesvaror kan hoppa över åldrar. Town-forged delar säljs bara i spelarens egen ålder, och Guild Longbow och Bodkin Arrow får krav i åldersdokumenten.
- **Skill-XP att köpa:** träningen kan bli ett sätt att köpa nivåer. Taken per dag och nivå håller det nere, men siffrorna behöver provas i spelet.
- **Eskort och försvunnen** är de svåraste uppdragen: en kärra som fastnar eller en person som inte hittar hem. Båda bygger på kod som redan går vägarna (`CaravanNavigation`, invånarnas vägnät), men måste kunna ge upp snyggt: uppdraget misslyckas och lappen kommer tillbaka.
- **Valvet** håller spelarens saker. Om det tappar data är det värre än en vanlig bugg. Det sparas som SavedData och testas för omstart.
- **Hyrda hästar** som laddas ur i en chunk långt borta. Hemgången räknas från rullan, inte från hästen.
- **Prestanda:** marknadskaravanen och eskortens kärra är fler entiteter i en stad som redan har ca 200 invånare. De finns bara när en spelare är nära, som invånarna.
- **Samma namn två gånger:** `town_market` heter redan "Market Day". Nya advancements får inte krocka med de gamla namnen.
