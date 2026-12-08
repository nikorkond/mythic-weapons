# Mythic Weapons — mod do Minecraft Forge 1.20.1

Mod z „mitycznymi” broniami: każda ma umiejętności płacone **Mocą**, liczy **unikalne zabójstwa**
i po 10 zabójstwach można ją **ulepszyć do poziomu II** na kowadle.

## Skąd pomysł (kontekst z czatu, 2026-12-08)

- Inspiracja: film MinuteTech „The Hunt for Minecraft's Strongest Item”
  (https://www.youtube.com/watch?v=RoBabfioVF8, okolice 1:23:59). Serwer Kings & Queens SMP,
  mityczne przedmioty z **prywatnego** moda (AmyMialee) — kodu ani grafik nie mamy i nie kopiujemy.
- Z klatek filmu: **Primal Spear** („Throw — 1 Power”, „Agility — Speed II i Lunge”, „Upgrade available
  [Shift]”, „Unique Kills”, 5 dmg / 0.87 speed), wielkie czerwone ostrze, fioletowe miecze, rytuały.
- Zasada: **mechanika podobna, ale nazwy, wygląd i liczby własne.** Żadnych nazw/tekstur z filmu.
- Podgląd broni (strona do pokazania): https://claude.ai/artifact/PUBajh6pHVK26vYvd8zGSc

## Bronie

| id | Nazwa (pl) | PPM | Shift+PPM | Pasywna | Obrażenia / szybkość (I → II) |
|---|---|---|---|---|---|
| `rootspear` | Włócznia Korzeni | Rzut (1 Moc) | Doskok (1 Moc) | Szybkość II w ręce | 6/1.0 → 8/1.1 |
| `crimson_cleaver` | Karmazynowy Tasak | Krwawe cięcie (2 Moce) | — | leczenie 10%/20% obrażeń | 9/0.8 → 11/0.8 |
| `void_edge` | Ostrze Pustki | Krok w pustkę (1 Moc) | — | cios w plecy +50%/+75% | 7/1.6 → 9/1.6 |
| `storm_hammer` | Młot Burzy | Wstrząs (1 Moc) | Piorun (3 Moce) | — | 10/0.7 → 12/0.7 |

Poziom II zmienia też umiejętności (opisy w `lang/*.json`, klucze `ability.mythicweapons.<key>.t1/.t2`).

**Wspólny system**
- Moc: 0–5, w `player.getPersistentData()` (`mythicweapons.power`), +1 co 20 s, +1 za zabójstwo;
  pokazywana na pasku akcji (◆◇) — bez pakietów sieciowych.
- Zabójstwa: NBT broni `UniqueKills` (lista typów mobów / `player:<uuid>`), poziom: NBT `MythicTier`.
- Ulepszenie: Shift+PPM na kowadle przy ≥10 unikalnych zabójstwach → poziom II (połysk enchantu).
- Zdobywanie: na razie **tymczasowe przepisy craftingu** (`data/mythicweapons/recipes/`); docelowo rytuał.

## Struktura

```
src/main/java/com/mythicweapons/
  MythicWeapons.java       — @Mod, rejestracja
  ModItems.java            — przedmioty + zakładka kreatywna
  Power.java               — Moc gracza
  ModEvents.java           — pasywki (cios w plecy, leczenie, Szybkość), zabójstwa, odnawianie Mocy
  item/MythicWeaponItem.java — baza: poziomy, zabójstwa, tooltip, ulepszenie, raycast, cząsteczki
  item/MythicTier.java, RootspearItem, CrimsonCleaverItem, VoidEdgeItem, StormHammerItem
src/main/resources/
  assets/mythicweapons/models/item/*.json, textures/item/<broń>.png, lang/pl_pl.json, en_us.json
  data/mythicweapons/recipes/*.json
blockbench/*.bbmodel       — projekty modeli do edycji w Blockbench (tekstura wbudowana)
preview/*.png              — podgląd modeli z generatora
tools/gen-models.mjs       — generator modeli (prostopadłościany w kodzie → .bbmodel + .json + tekstura + podgląd)
```

## Modele 3D

Modele powstają ze skryptu `node tools/gen-models.mjs .` (z katalogu moda), nie są rysowane ręcznie.
Kształty broni to tablice prostopadłościanów w skrypcie (`W = {...}`), każda broń ma własną teksturę
pixel-art (2 piksele na jednostkę modelu, każda ściana osobno w atlasie), malowaną funkcją `shade()`: rampy kolorów
materiałów (`RAMP`), fazki na krawędziach ścian, lekki szum, wzory (słoje, nerw liścia, iskry, rysy). Podgląd: `preview/all.png`.
Na podgląd bez ruszania projektu: `node tools/gen-models.mjs <katalog tymczasowy>`.
Styl zaakceptowany przez użytkownika 2026-12-08 (wcześniej odrzucił płaskie sprite’y 2D — chce modele 3D).
**Uwaga:** ponowne uruchomienie skryptu nadpisuje `blockbench/*.bbmodel` i modele w `assets` — po ręcznej
edycji w Blockbench (`C:\Users\nikor\AppData\Local\Programs\Blockbench`) już go nie uruchamiać,
tylko eksportować z Blockbench (File → Export → Java Block/Item) do `assets/.../models/item/`.

## Repozytorium

https://github.com/nikorkond/mythic-weapons (publiczne, gałąź `main`, `gh` zalogowany jako nikorkond).
Poprzedni mod użytkownika: https://github.com/Serrakon/minecraft-mod (inne konto).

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
- [ ] Test w grze: każda umiejętność, koszt Mocy, poziom II, opis przedmiotu, modele w ręce/GUI
- [ ] Poprawić pozycje w ręce (`display` w modelach) w Blockbench → zakładka Display
- [x] Pikselowe tekstury modeli 3D, każda broń własna (2026-12-08)

## Pomysły na później

- Prawdziwy rzucany pocisk dla włóczni (encja + renderer) zamiast „rzutu” promieniem z cząsteczkami
- Pasek Mocy jako własny HUD (wymaga pakietu sieciowego do synchronizacji z klientem)
- Rytuały zdobywania broni zamiast craftingu (ołtarz, składniki, efekt jak w filmie)
- Moc zachowywana po śmierci (`PlayerEvent.Clone`) — teraz po śmierci wraca do 5
- Więcej broni; config z liczbami (obrażenia, koszty, zasięgi)
