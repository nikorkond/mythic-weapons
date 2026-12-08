# Wymagania — Mythic Weapons

## Gra i mod

| Co | Wersja | Uwagi |
|---|---|---|
| Minecraft (Java Edition) | **1.20.1** | tylko ta wersja (`minecraft_version_range=[1.20.1, 1.20.2)`) |
| Forge | **47.4.29** (działa od 47.x) | `forge_version_range=[47,)` |
| Mod | 1.0.0, id `mythicweapons` | po stronie klienta i serwera (`side="BOTH"`) |
| Inne mody | brak | mod nie ma zależności poza Forge |

Gracz potrzebuje tylko Minecrafta 1.20.1 z Forge 47.x i pliku `mythicweapons-1.0.jar` w folderze `mods`.
Na serwerze mod musi być zainstalowany i na serwerze, i u każdego gracza.

## Do tworzenia moda

| Narzędzie | Wersja | Do czego | Skąd |
|---|---|---|---|
| JDK | **17** (Temurin 17.0.21) | kompilacja; Forge 1.20.1 wymaga dokładnie Javy 17 | `winget install EclipseAdoptium.Temurin.17.JDK` |
| Gradle | 9.8.2 | budowanie; pobiera się sam przez `gradlew.bat` | wrapper w projekcie |
| ForgeGradle | 7.x | wtyczka Gradle z MDK Forge | `build.gradle` |
| Mapowania | `official` 1.20.1 | nazwy klas i metod Minecrafta | `gradle.properties` |
| Node.js | 22+ (testowane na 26.13) | generator modeli `tools/gen-models.mjs` | nodejs.org |
| Blockbench | 5.2+ (testowane na 5.2.4) | edycja modeli `.bbmodel`, eksport do Java Block/Item | blockbench.net |

Na Windows jest też stara Java 8. Przed budowaniem trzeba ustawić `JAVA_HOME` na JDK 17:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot'
.\gradlew.bat build       # gotowy mod: build/libs/mythicweapons-1.0.jar
.\gradlew.bat runClient   # uruchamia grę z modem
```

## Miejsce na dysku

- Pierwsze budowanie pobiera Minecrafta, Forge i biblioteki: **ok. 2–3 GB** w `%USERPROFILE%\.gradle`.
- `runClient` pobiera dodatkowo zasoby gry: ok. 0,5–1 GB.
- Bezpiecznie mieć **co najmniej 5 GB wolnego** na dysku C:.

## Opcjonalne (tylko do oglądania filmów z inspiracją)

| Narzędzie | Do czego |
|---|---|
| yt-dlp | pobranie fragmentu filmu (`--download-sections "*1:18:00-1:30:00"`) |
| ffmpeg | wycięcie klatek (`-vf fps=1/10,tile=3x3`) |
