# Mythic Weapons — mod do Minecraft Forge 1.20.1

Mod z „mitycznymi” broniami: każda ma umiejętności płacone **Mocą**, liczy **unikalne zabójstwa**
i można ją **ulepszyć** na kowadle: poziom II po 25, poziom III po 50 unikalnych zabójstwach (od 1.4.5; wcześniej 10/25).

## Skąd pomysł (kontekst z czatu, 2026-12-08)

- Inspiracja: film MinuteTech „The Hunt for Minecraft's Strongest Item”
  (https://www.youtube.com/watch?v=RoBabfioVF8, okolice 1:23:59). Serwer Kings & Queens SMP,
  mityczne przedmioty z **prywatnego** moda (AmyMialee) — kodu ani grafik nie mamy i nie kopiujemy.
- Z klatek filmu: **Primal Spear** („Throw — 1 Power”, „Agility — Speed II i Lunge”, „Upgrade available
  [Shift]”, „Unique Kills”, 5 dmg / 0.87 speed), wielkie czerwone ostrze, fioletowe miecze, rytuały.
- Zasada: **mechanika podobna, ale nazwy, wygląd i liczby własne.** Żadnych nazw/tekstur z filmu.
- Podgląd broni (strona do pokazania): https://claude.ai/artifact/PUBajh6pHVK26vYvd8zGSc

## Bronie

| id | Nazwa (pl) | PPM | Shift+PPM | Pasywna | Obrażenia I/II/III | Szybkość I/II/III |
|---|---|---|---|---|---|---|
| `rootspear` | Włócznia Korzeni | Rzut (1 Moc) | Doskok (1 Moc) | Szybkość II/II+skok/III+skok II | 6/8/10 | 1.0/1.1/1.2 |
| `crimson_cleaver` | Karmazynowy Tasak | Krwawe cięcie (2 Moce) | — | leczenie 10/20/30% obrażeń | 9/11/13 | 0.8/0.8/0.9 |
| `void_edge` | Ostrze Pustki | Krok w pustkę (1 Moc) | — | cios w plecy +50/75/100%; Znacznik Pustki | 7/9/11 | 1.6/1.6/1.7 |
| `storm_hammer` | Młot Burzy | Wstrząs (1 Moc) | Piorun (3 Moce) | — | 10/12/14 | 0.7/0.7/0.8 |

**Znacznik Pustki** (1.4.3, 2026-12-26): cios w plecy oznacza cel na 5/6/8 s (NBT encji `mythicweapons.voidMarkUntil/voidMarkBy`, pierścień `sigil` przez `Fx.later`, oznaczony gracz dostaje napis); Krok w pustkę idzie do najbliższego oznaczonego celu bez patrzenia (24/24/32 bloki), za 0 Mocy (`powerCost` w `MythicWeaponItem`), zużywa znacznik; lądowanie tylko w wolnym miejscu (`landingSpot`).

Każdy poziom zmienia umiejętności (wartości: `pick(tier, I, II, III)` w klasach broni; opisy w `lang/*.json`,
klucze `ability.mythicweapons.<key>.t1/.t2/.t3`). Poziomy III zaakceptowane przez użytkownika 2026-12-08.

**Wspólny system**
- Moc: 0–5, w `player.getPersistentData()` (`mythicweapons.power`), +1 co 20 s (`tickCount % 400`), +1 za zabójstwo.
  Każda zmiana idzie do klienta pakietem `PowerSyncPacket` (Moc + faza odnawiania) → `client/ClientPower`.
- Pasek Mocy (`client/PowerHud`): zamiast paska XP, gdy w ręce mityczna broń; wygląda jak pasek XP
  (tło z `textures/gui/icons.png`, ciągłe wypełnienie (Moc + ładowanie)/5, liczba w miejscu poziomu XP).
- Cooldowny umiejętności (`AbilityCooldowns`): osobny na każdą umiejętność, sekundy I/II/III w `Ability`
  (rzut 6/5/4, doskok 5/4/3, krwawe cięcie 8/7/6, krok w pustkę 6/5/4, wstrząs 8/7/6, piorun 20/16/12).
  Czas gotowości (game time) w `getPersistentData()` (`mythicweapons.cooldowns`), kopiowany przy śmierci (`PlayerEvent.Clone`);
  do klienta `CooldownSyncPacket` → `client/ClientCooldowns`; na slocie `client/CooldownDecorator`
  (PPM — biała zasłona jak vanilla, Shift+PPM — pasek u góry slotu), dźwięk gotowości, czas w opisie.
- Zabójstwa: NBT broni `UniqueKills` (lista typów mobów / `player:<uuid>`), poziom: NBT `MythicTier` (1–3).
- Ulepszenie: Shift+PPM na kowadle: ≥25 unikalnych → II, ≥50 → III (`killsForTier`), połysk enchantu od II.
- Opis przedmiotu: kolory per broń (`item/WeaponTheme`), tło/ramka przez `RenderTooltipEvent.Color`,
  ukryte linie atrybutów vanilla (`getDefaultTooltipHideFlags`). Kolory poziomów: I = kolor broni, II złoty, III pomarańczowy.
- Efekty wizualne: `Fx.java` (cząsteczki z serwera, widzą wszyscy + mini-harmonogram `Fx.later` dla efektów
  na kilka ticków: shockwave, risingSpiral). Haki w `MythicWeaponItem`: `heldEffect`, `hitEffect`, `killEffect`,
  `upgradeEffect`; umiejętności mają własne efekty w klasach broni. Efekty wokół gracza (w ręce, aura III)
  tylko po 3 s stania w miejscu (`ModEvents.standingStill`) — życzenie użytkownika 2026-12-09.
- Ochrona broni (życzenie użytkownika 2026-12-22): **nie da się zaklinać** (stół, kowadło z książką, /enchant —
  `isEnchantable`/`canApplyAtEnchantingTable`/`isBookEnchantable` w `MythicWeaponItem`), **niezniszczalna**
  (bez wytrzymałości `isDamageable`=false; wyrzucona nie ginie od kaktusa, ognia, lawy, wybuchu, piorunu — `canBeHurtBy`;
  nie znika po 5 min; z pustki wraca do rzucającego / ostatniego miejsca na ziemi / powierzchni / spawnu — `onEntityItemUpdate`),
  **nie wchodzi do skrzyni Endu**, także w shulkerze/worku (`EnderChestGuard`: podmiana slotów, serwer + klient w `ClientEvents`).
  **Tylko skrzynie i beczki** (1.4.4, życzenie użytkownika 2026-12-26, „nawet z modów”): `ContainerGuard` — co tick otwarte menu inne niż skrzynia/beczka (oprócz stołów roboczych) oddaje broń graczowi; co 40 ticków bloki-encje i encje-pojemniki w promieniu 4 chunków od graczy wyrzucają broń obok bloku; podnoszenie z ziemi omija plecaki (`EntityItemPickupEvent` HIGHEST); broń nie leży na lejku (`awayFromHopper`). Wózek/łódka ze skrzynią też nie przyjmują. Plecaki (1.4.6): broń wyjmowana z przedmiotów-pojemników (capability ITEM_HANDLER) w ekwipunku co tick, z ender chesta co 1 s, z plecaków w otwartych menu i skrzyniach/beczkach; PPM bronią na plecak zablokowane (`overrideStackedOnOther`); `EnderChestGuard.holdsWeapon` widzi broń w plecaku.
  /kill i /clear nadal działają.
- Test poziomu bez zabijania: `/give @s mythicweapons:storm_hammer{MythicTier:3}`.
- Ulepszenie bez zabijania: `/give @s mythicweapons:rootspear{UniqueKills:["a","b","c","d","e","f","g","h","i","j"]}` (10 wpisów — od 1.4.5 trzeba 25 różnych na II).
- Zdobywanie: **ołtarze** (bez craftingu, przepisy usunięte 2026-12-10). Osobny blok na każdą broń
  (`block/AltarBlock`, rejestracja i ofiary w `ModBlocks`): PPM z ofiarą w ekwipunku → rytuał 5 s (`AltarRitual`,
  efekty przez `Fx.later`, na koniec piorun tylko wizualny i broń wisi bez grawitacji 1 blok nad ziemią i nie znika); w kreatywnym za darmo;
  zniszczenie ołtarza w trakcie oddaje ofiarę.
  Nad ołtarzem tablica (zawsze przodem do kamery, do 12 bloków): „Tworzy: …” + wiersz na każdy przedmiot ofiary
  z ikonką, nazwą i licznikiem posiadane/potrzebne (zielony/czerwony; w kreatywnym ×N): `block/AltarBlockEntity`
  (bez danych) + `client/AltarRenderer`.
  **Jednorazowy**: po rytuale ołtarz się rozpada (życzenie użytkownika 2026-12-10). Ołtarze niezniszczalne w survivalu (strength -1).
  Ofiary: włócznia: 32 bloki szmaragdu, 1 jajo sniffera, 5 szablonów Wild armor trim,
  3 sztabki netherytu, 2 patyki, 64 bloki mchu; tasak: 16 płomiennych prętów, 32 brodawki netheru, 32 bloki złota,
  3 sztabki netherytu, 3 odłamki netherytu, 1 gwiazda Netheru; ostrze pustki: 8 skrzyń Endu, 16 pereł Endu,
  1 netherytowy miecz, 16 odłamków echa, 2 sztabki netherytu, 64 odłamki ametystu; młot: 32 bloki żelaza,
  64 bloki miedzi, 16 piorunochronów, 2 patyki, 3 sztabki netherytu, 16 bloków redstone'a. Wszystkie ofiary ustalił użytkownik 2026-12-10.
  Wygląd: `node tools/gen-altars.mjs .` (model postumentu + tekstury 16×16, podgląd `preview/altars.png`).
- Struktura z ołtarzami: użytkownik zbuduje sam i zapisze blokiem struktury jako `mythicweapons:<nazwa>`;
  plik .nbt → `data/mythicweapons/structures/`; stawiana tylko komendą `/place template mythicweapons:<nazwa> ~ ~ ~`
  (bez generowania w świecie — decyzja użytkownika 2026-12-10).
  Budowle powyżej 48 bloków: `/mw save <od> <do> <nazwa> [encje]` (`StructureCommand`, op, do 512 na bok) —
  zapisuje do `generated/` świata i, w grze deweloperskiej, od razu do `src/main/resources/data/mythicweapons/structures/` (2026-12-11).
  Osobna struktura na każdą broń, `<broń>_shrine.nbt`. Są już `rootspear_shrine` (43×38×48, z Ołtarzem Korzeni,
  2026-12-10) i `crimson_cleaver_shrine` (19×57×19, z Ołtarzem Karmazynu, zapisana komendą 2026-12-11)
  i `void_edge_shrine` (37×22×37, obsydian i ametysty, z Ołtarzem Pustki; nowa wersja 2026-12-19 z profilu Modrinth „NeoForge 1.21.1” = Forge 1.20.1, zastąpiła 9×9×9) i `storm_hammer_shrine` (63×37×63, 2026-12-18:
  zbudowana w 26.3 Fabric, przerobiona `node tools/structure-26-to-1201.mjs <in> <out>` — **bez ołtarza**, do dostawienia w grze i ponownego zapisu).
  Format struktur 26.x: paleta `id`/`properties` zamiast `Name`/`Properties`, inne dane bloków-encji, nowe bloki (miedziane klapy, żarówki, `iron_chain`);
  konwerter zamienia bloki na odpowiedniki 1.20.1 i zostawia z bloków-encji samo `id` (puste skrzynie, gładkie sztandary, tabliczki bez tekstu).

## Wydarzenie Krwawego Pierścienia (1.4.7, 2026-12-27)

- **Komendy** (skrócone 2026-12-28, życzenie użytkownika: mniej gałęzi; `EventCommand`, op): `/mw` = `/mythicweapons`: `start ring|purge|dream [x y z]|cross|kairos|xiuhtecuhtli|nestis|alyg|diary [gracz]`, `quest 1|2|3|done|new|reset [gracz]` (`done` samo wybiera: mający krew → Fałszywy Bóg, reszta → Panteon), `rank <ranga> [gracz]`, `bible <poziom> [gracz]`, `kidsmode [on|off]`, `save`. Stare (`run event:…`, `holy …`, `diary`) usunięte. `WorldData` (SavedData świata) pamięta kidsmode i miejsce Panteonu.
- Start: `/mw start ring [gracz]`; pierścień w slocie ring z **Curios** (wymagany w `mods.toml`; już jest na serwerze i u graczy). Wymiar `mythicweapons:blood_sea` (Krwawe Morze, płyn `ModFluids.BLOOD`, po stojącej krwi się chodzi, płynąca/spadająca krew jest pełnym blokiem).
- **Fałszywy Bóg** (`FalseGod`, `FalseGodEntity`/`Renderer`, kwestie `client/GodSpeech`, linie `falsegod.*` w lang): wizyty po śmierci (podczas dojścia tylko do przodu — `BloodSeaSky.onlyForward`), 4 rozkazy w NBT pierścienia `GodQuest`: 1 zemsta (zabij swojego ostatniego zabójcę), 2 ofiary (50 różnych mobów), 3 naczynie (50 śmierci), 4 rozmowa → pierścień pęka, tytuł „Something got out.”, gracz zostaje **naczyniem**.
- **Naczynie** (`Vessel`, NBT gracza `mythicweapons.vessel.*`/`escaped`, kopiowane w `Clone`): pierwsze serce = `textures/gui/corrupted_heart.png` (`client/CorruptedHeart`); oszukanie śmierci co 10 min (1 serce + 5 s szału), głód po 20 min bez zabójstwa, przejmowanie kamery przy niskim HP, moce pierścienia bez pierścienia (`BloodRingEvent.hasBlood`). Je tylko zgniłe mięso i oczy pająka; jedzenie z zabójstw 0,25 za 1 max HP ofiary.
- Noszący pierścień / naczynie nie mogą mieć mitycznych broni (`BloodRingPower.shedWeapons`, `ContainerGuard.onPickup`).
- **Słoik na serce** (`item/HeartJarItem`, przepis: butelka + 8 gwiazd Netheru): Shift+PPM wyjmuje serce, PPM pełnym wkłada (tylko właściciel), niezniszczalny (`MythicWeaponItem.guardDropped`), mówi w ręce (linie 45–56, czerwone).
- **Kraniec świata** (`GodFalls`, `EdgeFlatSource`): Krwawe Morze kończy się 4000 bloków od 0 0 (generator `mythicweapons:edge_flat`; stare światy z `minecraft:flat` w level.dat — podmiana generatora przez refleksję w `LevelEvent.Load`), krew spada w pustkę. Naczynie po śmierci trafia na brzeg (x≈3996), tam siedzi bóg; rozmowa → `/falsegod home|stay`. Brzegowa krew budzona w `LevelTickEvent` (nie w `ChunkEvent.Load` — czytanie świata podczas ładowania chunka zawieszało serwer).
- `dimension_type/blood_sea`: min_y -64, wysokość 320 (od 1.4.7).
- Pakiet `WhisperPacket` (kody ujemne: -7 kwestia boga, -8 flagi naczynia, -9 szał, -10 przejęcie kamery, -11 podpowiedź pierścienia). -12 białe światło, -13 kwestia boga Panteonu, -14 panel zadania (numer*1000+licznik), -15 cutscena proroctwa. Wersja sieci `ModNetwork.VERSION` = "8" (od 1.4.12; "7" w 1.4.11).
- **Podpowiedzi pierścienia** (1.4.8, `RingHints`): czerwone linie na ekranie (pakiet -11, kod = indeks nazwy*16 + linia, `WhisperOverlay.hint`) i ukryte w czacie do jego otwarcia (`client/QuietChat`, refleksja na `ChatComponent.addMessage` z addedTime w przeszłości); raz na gracza (NBT `mythicweapons.ringHints`), „full” najwyżej co 10 min. **Pamiętnik** (`RingHints.diary`, 10 stron w lang, czcionka `minecraft:alt` = pismo stołu do zaklęć, pl bez ogonków) leży 3–5 bloków od gracza po powrocie na spawn; `/mythicweapons diary` (op) daje go od razu. Pierścień w Krwawym Morzu: `RING_AT` = SURFACE+1.45, kamera patrzy 0.2 pod niego (ustawione przez użytkownika 2026-12-27). Napis o łańcuchach usunięty.
- **Tryb dla dzieci** (1.4.8, `KidsMode`, `/mw kidsmode on|off`, zapis w `WorldData`; gamerule usunięty na życzenie użytkownika 2026-12-28): gracz zabity na rozkaz pierścienia (cel zemsty albo ofiara rozpoczynająca Czystkę) zachowuje ekwipunek, Curios (do zwykłego ekwipunku) i XP przy tej śmierci.
- **JEI** (`JeiHide`, `@JeiPlugin`): żaden przedmiot ani płyn moda nie jest widoczny w Just Enough Items (życzenie użytkownika 2026-12-27). JEI tylko `compileOnly`/`runtimeOnly` w build.gradle, nie jest wymagany.

## Krwawy ołtarz i krwawy księżyc (1.4.9, 2026-12-28)

- `BloodMoon`: co 20. noc sama z siebie (bez snu, zabity gracz upuszcza głowę, naczynie ma Szybkość I); `BloodCompassItem` (kompas + 4 Blood of Prey) odlicza noce.
- `BloodOfPreyItem`: noszący pierścień/naczynie z pełną krwią napełnia butelki; po wypiciu butelka znika (2026-12-28); `BloodVialItem` ma 7 użyć.
- `BloodAltar` (+ `client/BloodAltarRenderer`, `AltarClickPacket`): stół do potek tylko dla naczynia, potki po 20 s (`BloodPotionItem`); działa po Czystce albo po próbie (`Purge.startTrial`); poziom II: `BloodCandleItem` i 50 mobów.
- `BloodBrewing` / `FuryPotionItem`: zwykły stojak: Blood of Prey + brodawka + 3× złote jabłko = Furia; + zaklęte jabłko = II (22 s ślepoty); + proch = do rzucania.
- **Blood Altar Manual** (1.4.10, 2026-12-28, `item/BloodManualItem`, `client/BloodManualScreen`, tekstury `node tools/gen-manual.mjs .`; ikona = rysunek użytkownika z Pixilart, 2026-12-28): książka z obrazkami, 12 stron (ołtarz, budzenie, przepisy, poziom II, Blood of Prey, Blood Vial); przepis: książka + Blood of Prey. Listy potek biorą się same z `BloodAltar.recipes`; teksty `manual.mythicweapons.<strona>.*` — muszą się zmieścić na stronie (132 px), sprawdzać en i pl.
- Zakładki kreatywne moda widzą **wszyscy gracze** (życzenie użytkownika 2026-12-30; wcześniej tylko „nikorkon”). W JEI przedmioty dalej ukryte (`JeiHide`).
- Do wyboru wciąż: wygląd tablicy ołtarza A–E (https://claude.ai/artifact/DU78waFAgBvyWqhbwVQVoX).

## Panteon / Inkwizytorzy (1.4.9, 2026-12-28)

- **Posągi** (`PantheonBlocks`, `block/StatueBlock`, `client/StatueRenderer`): THE HOLY 3×3×5, mniejsi 2×2×3; generator `node tools/gen-statues.mjs .` (potrzebuje skinów z `tools/skins`, które są w .gitignore). Panteon buduje użytkownik.
- **THE HOLY** (`HolyRealm`, wymiar `mythicweapons:holy_sea`, `HolyEntity`, `client/HolyRenderer/HolySky/HolyLight`, tekstury `tools/gen-holy.mjs`): błękitna nieprzezroczysta woda, słońce zasłania twarz, mówi zagadkami (`holy.mythicweapons.line.N`).
- **Proroctwo** (`Prophecy`, `client/DreamScene/PantheonHud`): `/mw start dream [x y z] [gracz]` tylko nastawia (współrzędne wystarczy podać raz); cutscena przy następnym spaniu, potem świat boga i współrzędne przez 20 s.
- **Mniejsi bogowie** (`LesserGod` = dane i kwestie, `GodScene` = scena, `LesserGodEntity`, `client/LesserGodRenderer`): pierwszy klik w posąg tylko zaprasza boga, przychodzi w następnym śnie (życzenie użytkownika 2026-12-28; `Prophecy.invite`, kolejka NBT `mythicweapons.godDreams`, jeden bóg na sen, scena zasypiania z jego tekstem i światłem, pobudka w łóżku; komenda dalej przenosi od razu: `/mw start kairos|xiuhtecuhtli|nestis|alyg`) → miejsce na holy_sea (z > 1000, każdy gracz ma własną kopię), bóg tyłem do gracza patrzy na swoją budowlę, potem staje przed graczem, w kolorowym skinie. Budowle: `weight_god` (użytkownika), `fire_god` i `hunger_god` (tymczasowe z `tools/gen-fire-shrine.mjs` i `tools/gen-hunger-shrine.mjs`, wspólny zapis `tools/structure.mjs`; zapis użytkownika pod tą nazwą je zastępuje). **Alyg** (2026-12-28, `blind_god` z `tools/gen-blind-shrine.mjs`): zaczyna się w ślepocie (`HolySky.dark`), idzie się za dzwonem („Warmer/Colder”, `GodScene.walk`), potem widać boga i zaćmienie słońca (symbol zamiast dosłownej głowy z opaską — życzenie użytkownika 2026-12-28); daje opaskę (`item/BlindfoldItem`, `node tools/gen-blindfold.mjs .`).
- **Pozy bogów** (`client/GodPoses`, 2026-12-28, życzenie użytkownika: każdy bóg wita w innej pozycji; kości z `CrossSceneRig`, rysuje `CrossSceneRenderer.drawSkin`): Kairos — ręce za plecami, potem głęboki ukłon z ręką na sercu; Xiuhtecuhtli — ręce w górze do ognia, potem latarnia nad głową i pięść na biodrze; Nestis — klęczy, podaje pustą miskę nad pochyloną głową; Alyg — siedzi w ciemności, nasłuchuje, wstaje i szuka ręką twarzy gracza. Alyg słyszy gracza od początku (`GodScene.walk` rusza przed końcem pierwszych kwestii).
- **THE HOLY też tylko we śnie** (życzenie użytkownika 2026-12-28, `HolyQuest.hasNews/dream/dreamt`): każdy nowy rozkaz i pochwała we śnie (razem w jednym, jeśli następny rozkaz jest dostępny), kolejka wspólna z mniejszymi bogami (`the_holy`); posąg sam mówi tylko przypomnienia i napełnia butelkę.
- `client/HolyLight`: biel trzyma się, aż serwer przeniesie gracza (pakiet -12 z 0).
- **Zadania** (`HolyQuest`, `client/HolyQuestHud`, klawisz O): THE HOLY: 1 = 100 zombie, 2 = 25 szkieletów w jedną noc, 3 = cała noc bez snu i śmierci (licznik w %), 4 = Wither (dopiero Ksiądz; liczy się wszystkim w 96 blokach); 11 = 40 mobów, które uderzyły pierwsze, 21 = 60 płonących stworzeń, 31 (Nestis) = 60 potworów bez jedzenia (kęs albo ciasto zeruje licznik), 41 (Alyg) = 30 potworów w ślepocie. Test: `/mw quest done|reset`.
- **Rangi** (`Rank`, `RankPacket`, 2026-12-28, pomysł użytkownika: od samego dołu do papieża; 3–4 graczy na serwerze): Nowicjusz → Mnich (3 rozkazy THE HOLY) → Ksiądz (Xiuhtecuhtli, Nestis) → Inkwizytor (Kairos, Alyg, Wither). Liczone z wykonanych zadań, nie zapisywane (NBT `mythicweapons.rank` = najwyższa już nagrodzona). Przed nickiem w czacie, na liście i nad głową. Nagrody: krzyże i 3 małe wody. Święcenie wody i woda z posągu od Mnicha. Mający krew nie mają rangi, posągi z nimi nie rozmawiają, zabójstwa się nie liczą. Mniejsi bogowie rozmawiają pierwszy raz dopiero od Mnicha/Księdza. Test: `/mw rank <ranga> [gracz]`. **Drugi etap, jeszcze nie zrobiony:** Biskup, Kardynał (1), Papież (1), błogosławieństwa bogów, odmowa rozkazu.
- **Biblia** (2026-12-29, pomysł i wygląd użytkownika ze strony „Biblia w grze”, https://claude.ai/artifact/NbDfVAJbzyZNv64cuEPw2a; robiona w 3 częściach, użytkownik testuje po każdej):
  - **Część 1, zrobiona:** `item/BibleItem`, `Bible` (serwer, NBT gracza `mythicweapons.bible`: poziom, XP, kupione, 2 wybrani bogowie), `BibleSkills` (78 ulepszeń, wspólne dla serwera i klienta), `client/BibleScreen` (całe menu na płótnie 480×270, piksel = całkowita liczba pikseli ekranu), `BiblePacket`/`BibleBuyPacket` (sieć „8”). PPM w powietrzu = książka; klik w posąg = drzewko tego boga; Shift+klik = wybór boga (najwyżej dwóch, trzeci zastępuje wcześniej wybranego; THE HOLY zawsze). Bogowie dopiero od swojej rangi (`LesserGod.needs`), a **wybrać można tylko boga, którego rozkaz jest wykonany** (życzenie użytkownika 2026-12-29, `HolyQuest.obeyed`; drzewko i zakupy są dostępne wcześniej). Biblię daje THE HOLY z pierwszym rozkazem; zgubiona: rozmowa z jego posągiem daje nową. Mający krew nie może jej używać. 2 punkty na poziom.
  - **Część 2, zrobiona** (2026-12-29): `BibleQuests` — 4 zadania dzienne (15 zombie, 10 szkieletów, 10 minut bez jedzenia, 10 stworzeń odepchniętych krzyżem, każde raz na dzień; po 50 XP) i 3 tygodniowe (300 nieumarłych, 5 święceń wody, wygrany najazd; po 200 XP). Od 2026-12-29 (wybór użytkownika) **losowane**: 15 dziennych i 8 tygodniowych (`Quest`: liczba i ikona; teksty `bible.mythicweapons.quest.<nazwa>`), nigdy te z poprzedniego dnia/tygodnia, dla wszystkich graczy te same (ziarno świata + dzień), święcenie wody dopiero od Mnicha; NBT `Quests`/`Counts`/`Claimed` = 7 miejsc. `/mw quest new [gracz]` losuje od razu inne (do testów). Nowe zadania i liczby wymyślone przeze mnie. Nowe o północy / w poniedziałek według zegara komputera serwera. Gotowe zadanie odbiera się kliknięciem w Biblii (`BibleClaimPacket`), nieodebrane XP dolicza się samo przy zmianie dnia. 300 XP = poziom, śmierć nic nie zabiera. Ranga wymaga rozkazów ORAZ poziomu (`Rank.level`: 5/12/20); gdy brakuje tylko poziomu, THE HOLY mówi linie 223–224. Srebrny krzyż da się zrobić od Księdza, złoty od Inkwizytora (`Rank.onCrafting` czyści wynik stołu; w kreatywnym bez blokady).
  - **Część 3, zrobiona** (2026-12-29, czeka na test użytkownika): `BiblePowers` — działanie ulepszeń: działają tylko THE HOLY i dwaj wybrani bogowie, u mających krew żadne (`Bible.working`, odświeżane co 10 ticków i od razu po zakupie/wyborze). Małe = stałe modyfikatory atrybutów (zapisywane, żeby dodatkowe serca były pełne po wejściu do gry), kopanie w `BreakSpeed`, szczęście w `BibleSkills.xp`. Dodatek do ciosu liczy się tylko dla celu zwykłego ciosu i słabnie przy niepełnym naładowaniu. `BibleMiracles` — trzy wielkie moce (Maska słońca, Wyrok, Zaćmienie): **Shift+PPM Biblią** (też z drugiej ręki), jedno kliknięcie = jedna moc, Wyrok pierwszy, gdy patrzy się na wroga; każda co 5 minut gry (NBT `Wait`). Bez wielkiej mocy Shift+PPM otwiera książkę. Moce THE HOLY i Gorący krzyż są w `CrossItem`/`HolyWaterItem`/`HolyRite`.
    Klient (`client/BibleSenses`, `BiblePowersPacket`): bieg na głodnego i Opaska (ślepota znika tylko na ekranie, na serwerze zostaje, bo liczy ją rozkaz Alyga). **Efekty bez cząsteczek to sceny moda** (pierścień, sny, zatrzymane serce): Opaska i Czyste ciało ich nie ruszają. Wróg = potwór albo to, co atakuje gracza; gracz tylko z krwią albo jeśli uderzył w ostatnich 10 s; Słuch i Dzwonek nigdy nie zdradzają graczy. Gracz z sercem dostaje od Maski i Wyroku tylko osłabienie i ogień (`HolyWaterItem.sicken`).
    Wymyślone przeze mnie, do potwierdzenia: Shift+PPM, próg głodu „połowa jedzenia” (Siła postu), Zapłata liczy cios od nowa po minucie bez walki, Wspólny stół daje 1 udko graczom do 8 bloków, ognisko do 4 bloków, drewniany krzyż pali za 1 obrażenie na sekundę.
  - Test: `/mw bible <poziom> [gracz]` (niższy poziom, niż wydane punkty = wszystko wraca), `/mw quest done` kończy też zadania Biblii, `/mw quest reset` kasuje też Biblię, `/mw rank` podnosi poziom do wymaganego. Obrazki: `node tools/gen-bible.mjs . [folder strony]`; ikona przedmiotu = rysunek użytkownika (2026-12-30); tekstury Minecrafta rysowane z plików gry, nie kopiowane; źródła strony w `tools/bible-page` (w .gitignore).
- **Święta woda** (`item/HolyWaterItem`, 2026-12-28, 3 rozmiary `holy_water_small/medium/large` z obrazków użytkownika przerysowanych na 16×16 (życzenie użytkownika 2026-12-28, `node tools/gen-holy-water.mjs .`)): PPM butelką na posąg THE HOLY od rangi Mnicha, raz na dzień gry mała (NBT `Water` w `holyQuest`); wypita: zdejmuje złe efekty + Regeneracja II 4/8/16 s; Shift+PPM rzut (vanilla `ThrownPotion` + `ProjectileImpactEvent`): 4/8/12 obrażeń, zasięg 2,5/4/6 i ogień dla nieumarłych i mających krew (−1/3/5 kropli). Działanie i zdobywanie wymyślone przeze mnie, do potwierdzenia.
- **Święcenie wody** (`HolyRite`, `block/HolyCauldronBlock` + `BlockEntity`, `client/HolyCauldronRenderer`, 2026-12-28, pomysł użytkownika: każdy rozmiar z poprzedniego, bez przepisów w craftingu): pełny kocioł + składnik (wrzucony albo PPM) + krzyż trzymany obok (do 3 bloków): woda + sztabka złota + drewniany → mała (10 s), 3 małe + złote jabłko + srebrny → średnia (20 s), 3 średnie + łza ghasta + złoty → duża (30 s, 3 fale nieumarłych); mocniejszy krzyż też działa. Dzień, gołe niebo, bez deszczu, ranga Mnicha (w kreatywnym niepotrzebna). Zostają 2 butelki. Opuszczenie krzyża albo odejście dalej niż 7 bloków = od nowa (składnik zostaje, Shift+PPM pustą ręką go wyjmuje); ktoś z krwią w promieniu 5 bloków podczas rytuału = woda zmienia się w krew. W czasie rytuału krzyż nie odpycha. Od 2026-12-29 puste wiadro wylewa świętą wodę, wiadro z wodą jej nie zmywa, a kocioł mówi przy każdym kliknięciu, czego brakuje (`HolyCauldronBlock.explain`).
- **Gracz z sercem nie dostaje obrażeń od świętych rzeczy** (życzenie użytkownika 2026-12-28, `HolyWaterItem.sicken/touched`): zamiast ciosu podpalenie (3/5/8 s, krzyż i dotknięcie 2 s; dodane na życzenie użytkownika, zwykły ogień więc zabiera HP) i krótko Osłabienie, Mdłości i Ślepota (woda 6/8/11 s, dotknięcie 3 s, krzyż 3 s co sekundę, ślepota tylko złoty). Pierścień bez serca i nieumarli palą się jak dawniej; scena złotego krzyża nadal zabiera połowę HP.
- **Krzyże** (`item/CrossItem`, `client/CrossPose`, 2026-12-28, obrazki użytkownika przerysowane na 16×16: `node tools/gen-crosses.mjs .`): drewniany/srebrny/złoty; przytrzymany PPM odpycha nieumarłych i mających krew (zasięg 4/6/8), srebrny i złoty palą (2/4 obrażeń na s), zużycie 1/s (120/400/900). Przepisy: deski + sznurek + złota bryłka; żelazo + mała święta woda; złoto + średnia. Działanie i przepisy wymyślone przeze mnie, do potwierdzenia.
- **Sąd złotym krzyżem** (2026-12-28, pomysł użytkownika, ruch wzorowany na filmie youtube me4Pk1ri9w4; druga, dużo lepsza wersja): gracz bez krwi uderza złotym krzyżem gracza z sercem → 10,5 s sceny (`CrossScene` = serwer: czasy uderzeń, obrażenia, blokada; `CrossScenePacket`): chwyt za kołnierz, 2 ciosy na stojąco, wyrzut w górę, skok, 8 ciosów na ziemi, rzut o ziemię, krzyż w górę w ciemności oczami ofiary, ostatni cios i wielki krzyż światła. Klient: `CrossSceneRig` (klatki kluczowe, kości z łokciami/kolanami, IK), `CrossSceneRenderer` (skiny i zbroje pocięte w stawach), `CrossSceneFx` (światła, gruz, krater; światła w `AFTER_WEATHER` z pustym `PoseStack`, bo obrót kamery jest tam już nałożony), `CrossSceneView` (ujęcia `SHOTS`, trzęsienie, ciemność, ekran bez klawiszy). Zabiera połowę maks. zdrowia mimo zbroi (11×2% + reszta w ostatnim ciosie, tylko ostatni zabija; serce może uratować), krzyż pęka (w kreatywnym nie). Tylko złoty krzyż i pęknięcie, połowa HP — życzenia użytkownika. **Uderzenie wyłączone na razie** (życzenie użytkownika 2026-12-28, `CrossScene.BY_HIT = false`, ukrywa też linię w opisie krzyża): scena tylko komendą `/mw start cross` (kukła), `/mw start cross <gracz>`.
- Teksty angielskie proste (bez rzadkich słów).

## Struktura

```
src/main/java/com/mythicweapons/
  MythicWeapons.java       — @Mod, rejestracja
  ModBlocks.java           — ołtarze (bloki + bloki-przedmioty) i ich ofiary
  StructureCommand.java    — /mythicweapons save: zapis struktury dowolnej wielkości
  AltarRitual.java         — rytuał na ołtarzu (sprawdzenie/zabranie ofiary, efekty, broń)
  block/AltarBlock.java    — blok ołtarza: kształt, PPM, cząsteczki, opis
  Fx.java                  — efekty cząsteczkowe (serwer) + harmonogram efektów na kilka ticków
  ModItems.java            — przedmioty + zakładka kreatywna
  Power.java               — Moc gracza (serwer), wysyłanie do klienta
  ModEvents.java           — pasywki (cios w plecy, leczenie, Szybkość), zabójstwa, odnawianie Mocy, sync przy logowaniu
  item/MythicWeaponItem.java — baza: poziomy 1–3, zabójstwa, tooltip, ulepszenie, raycast, cząsteczki
  item/WeaponTheme.java    — kolory interfejsu każdej broni (wspólne dla klienta i opisu przedmiotu)
  item/MythicTier.java, RootspearItem, CrimsonCleaverItem, VoidEdgeItem, StormHammerItem
  network/ModNetwork, PowerSyncPacket — kanał sieciowy (tylko serwer → klient)
  client/ClientEvents.java — nakładka paska Mocy, ukrycie paska XP, kolory tooltipa
  client/ClientPower, PowerHud
src/main/resources/
  assets/mythicweapons/models/item/*.json, textures/item/<broń>.png, lang/pl_pl.json, en_us.json
  assets/mythicweapons/blockstates/, models/block/, textures/block/ — ołtarze (z tools/gen-altars.mjs)
blockbench/*.bbmodel       — projekty modeli do edycji w Blockbench (tekstura wbudowana)
preview/*.png              — podgląd modeli (all.png) i ołtarzy (altars.png) z generatorów
tools/gen-models.mjs       — generator modeli (prostopadłościany w kodzie → .bbmodel + .json + tekstura + podgląd)
tools/gen-altars.mjs       — generator ołtarzy (model, tekstury, blockstate, podgląd)
tools/png.mjs              — wspólny zapis PNG
tools/structure-26-to-1201.mjs — przeróbka struktury .nbt z Minecrafta 26.x na 1.20.1
```

## Modele 3D

Modele powstają ze skryptu `node tools/gen-models.mjs .` (z katalogu moda), nie są rysowane ręcznie.
Kształty broni to tablice prostopadłościanów w skrypcie (`W = {...}`), każda broń ma własną teksturę
pixel-art (2 piksele na jednostkę modelu, każda ściana osobno w atlasie), malowaną funkcją `shade()`: rampy kolorów
materiałów (`RAMP`), fazki na krawędziach ścian, lekki szum, wzory (słoje, nerw liścia, iskry, rysy). Podgląd: `preview/all.png`.
Na podgląd bez ruszania projektu: `node tools/gen-models.mjs <katalog tymczasowy>`.
Od 2026-12-10 każda broń ma własny malarz (`rootPaint`, `cleaverPaint`, `darkPaint`, `stormPaint`; prefiksy materiałów r_/k_/d_/s_).
Życzenia użytkownika: piksele D=2 (nie drobniejsze), **żadnych elementów pod kątem**, **bez losowego szumu** (detale rysowane celowo),
bez poświaty wokół miecza. Elementy z `forge_data` (block/sky light 15) świecą w ciemności (zbiór `GLOW`). Tasak jest odbity `mirrorX`,
żeby krawędź w ręce była z przodu. Modele muszą mieścić się w -16..32 (generator przesuwa za wysokie w dół).
Podgląd z przodu / przybliżony: `PREVIEW_FRONT=1`, `PREVIEW_SCALE=24`.
Ostrze Pustki ma własne malarze (`longPaint`/`enderPaint`/`voidPaint`, wariant `VOID_STYLE`, domyślnie dark; piksele jak w innych broniach — D=2, życzenie użytkownika; poświata półprzezroczysta, `forge_data` = świeci w ciemności, bez elementów pod kątem — życzenie użytkownika); wygląd inspirowany obrazem „VOID” (VIK CLEO NATURIN) — nie kopiować 1:1, w README sekcja Credits (2026-12-10).
Styl zaakceptowany przez użytkownika 2026-12-08 (wcześniej odrzucił płaskie sprite’y 2D — chce modele 3D).
**Uwaga:** ponowne uruchomienie skryptu nadpisuje `blockbench/*.bbmodel` i modele w `assets` — po ręcznej
edycji w Blockbench (`C:\Users\nikor\AppData\Local\Programs\Blockbench`) już go nie uruchamiać,
tylko eksportować z Blockbench (File → Export → Java Block/Item) do `assets/.../models/item/`.

## Repozytorium

https://github.com/nikorkond/mythic-weapons (publiczne, gałąź `main`, `gh` zalogowany jako nikorkond).
Poprzedni mod użytkownika: https://github.com/Serrakon/minecraft-mod (inne konto).

Gałąź `fabric-26.3` (osierocona, osobny projekt; worktree w `c:\gamesprojects\mythic-weapons-fabric`, 2026-12-18):
mod na Fabric 26.3 z **samą komendą** `/mythicweapons save` (życzenie użytkownika — świat gra w 26.3 w Modrinth, profil „Fabric 26.3 (1)”).
Java 25 (`C:\Program Files\Eclipse Adoptium\jdk-25.0.5.10002-hotspot`), Loom 1.19-SNAPSHOT (1.20.x wymaga Gradle 9.9),
26.3 jest nieobfuskowane (nazwy Mojang, `Identifier` zamiast `ResourceLocation`, `Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)`),
struktury w `generated/<ns>/structure/` (bez „s”).

## Środowisko (Windows)

Pełna lista wersji i narzędzi — [WYMAGANIA.md](WYMAGANIA.md).

- JDK 17: `C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot` (winget Temurin 17).
  Globalnie jest też stara Java 8 — przed Gradle ustawić `JAVA_HOME` na JDK 17.
- Forge 47.4.29 (MDK z ForgeGradle 7, Gradle 9.8.2 z wrappera), mapowania `official`.
- Dysk C: był pełny (2026-12-08 zwolniono ~9 GB). Pierwszy build pobiera ~1–2 GB — sprawdzić miejsce.
- yt-dlp i ffmpeg zainstalowane przez winget (klatki z filmów: `yt-dlp --download-sections`, `ffmpeg -vf fps=…,tile=3x3`).

```powershell
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot'
.\gradlew.bat build        # jar w build/libs/
.\gradlew.bat runClient    # gra z modem
```

## Stan

- [x] Podgląd broni (strona), modele 3D, projekty Blockbench
- [x] Projekt Forge z MDK, cały kod broni, Moc, zabójstwa, ulepszenie, teksty pl/en, przepisy
- [x] Pierwsza kompilacja (2026-12-08): `gradlew build` przechodzi bez zmian w kodzie (tylko uwaga o deprecated API),
      `runClient` ładuje grę do menu bez błędów modeli/tekstur moda
- [x] Test w grze przez użytkownika (2026-12-08): „wszystko działa super”
- [x] Pasek Mocy w miejscu XP, stylizowane opisy, 3 poziomy (2026-12-08; ekran broni pod V usunięty 2026-12-11)
- [x] Efekty wizualne: umiejętności, trafienia, zabójstwa, ulepszenie, aura w ręce po 3 s bezruchu (2026-12-09)
- [ ] Poprawić pozycje w ręce (`display` w modelach) w Blockbench → zakładka Display
- [x] Pikselowe tekstury modeli 3D, każda broń własna (2026-12-08)

## Pomysły na później

- Prawdziwy rzucany pocisk dla włóczni (encja + renderer) zamiast „rzutu” promieniem z cząsteczkami
- Moc zachowywana po śmierci (`PlayerEvent.Clone`) — teraz po śmierci wraca do 5
- Więcej broni; config z liczbami (obrażenia, koszty, zasięgi)
