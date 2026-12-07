# Wetter-Tile: 12-Stunden-Prognose mit Kurve + Regenbalken — Design

Datum: 2026-12-07 · Status: freigegeben

## Intent

Das Wetter-Tile soll statt der reinen Emoji-Reihe eine echte 12-Stunden-Prognose
zeigen: Stundenlabels, Wetter-Icons, eine gezeichnete Temperaturkurve und
Regenbalken, angelehnt an `tmp/graph.png` / `tmp/graph2.png`. Zusätzlich
verschwindet der Einstellungen-Zahnrad-Button aktuell, wenn das Segelwetter-Tile
in den Einstellungen ausgeblendet wird — das muss immer funktionieren.

## Goals

- 12-Stunden-Prognose im Wetter-Tile: Stundenlabels, Wetter-Emoji,
  Temperaturkurve (echte Linie), Regenbalken darunter.
- Zeile "Niedrigste: … °C" und "Regen: … %" entfernen.
- "Heute"/"Morgen" aus dem Content in den Tile-Titel wandern
  ("Wetter · Heute" / "Wetter · Morgen").
- ⚙-Icon immer oben rechts sichtbar, unabhängig von ausgeblendeten Tiles.

## Non-goals / Anti-goals

- Kein Achsen-, Grid- oder Skalen-Overlay wie im Referenz-Graph (nur Kurve +
  Balken + Labels).
- Keine Änderung am Hero-Bereich (Icon + Temperatur) außer dem entfallenen
  Tages-Text.
- "Höchste: … °C"-Zeile bleibt erhalten.
- Keine neuen Berechtigungen, keine neuen Dependencies.

## Constraints

- UI-Sprache Deutsch; Strings wie bisher (Hardcode German ok, wo der Tile es tut).
- Bestehende Theme-Farben (`ui/theme/`) verwenden; Kurve in Blau wie im Graph.
- Datenlayer ohne UI-Abhängigkeiten; kotlinx.serialization, `ignoreUnknownKeys`.
- Landscape-Tablet 1920×1200; Tile passt in seine Panel-Fläche.

## Approaches

- **Canvas-Chart im Tile (gewählt):** Ein `Canvas` in `WeatherTile.kt` zeichnet
  Labels, Emoji-Row, Kurve (Catmull-Rom/Bézier durch die 12 Punkte) und
  Regenbalken. Kein neues Modul, keine Library, passt zum minimalen
  Dependencies-Gebot.
- **Eigene Chart-Composable-Datei:** gleiche Technik, aber ausgelagert. Verworfen:
  der Chart wird nur hier genutzt; eine Datei weniger.
- **Dritte Chart-Library:** verworfen — widerspricht "keep dependencies minimal".

## Design (the how)

1. **Daten** (`data/OpenMeteoClient.kt`, `data/WeatherModels.kt`):
   - Hourly-Request um `temperature_2m,precipitation` erweitern.
   - Neu: `data class HourForecast(hour: Int, code: Int, temp: Double, precip: Double)`.
   - `WeatherSnapshot.nextHours: List<Int>` ersetzen durch
     `nextHours: List<HourForecast>`; `hour` aus den API-Timestamps
     (lokale Stunde, 0–23).
2. **Chart** (`ui/tiles/WeatherTile.kt`):
   - Emoji-Row + "Höchste"/"Niedrigste"/"Regen"-Zeilen durch ein `Canvas` ersetzen.
   - Von oben: Stundenlabels (jede Stunde oder jede 2., je nach Breite),
     Wetter-Emoji pro Stunde, Temperaturkurve (geglättet, blau),
     Regenbalken darunter (Skalierung auf Maximum der 12 Werte).
   - "Höchste: … °C" bleibt als Text unter dem Chart.
3. **Titel:** `WeatherTile.render()` übergibt `Panel` den Titel
   "Wetter · Heute" bzw. "Wetter · Morgen"; der separate Tages-Text im Content
   entfällt. `FamilyTile.title` bleibt "Wetter" (Einstellungen-Liste).
4. **⚙ immer sichtbar** (`ui/HomeScreen.kt`): Das ⚙-`Text` aus dem
   `segelwetter?.let`-Block herausnehmen; die gesamte Tile-`Row` in ein `Box`
   legen und das ⚙ mit `Alignment.TopEnd` an der Row verankern.

## Tests

- `OpenMeteoClientTest.kt` an die neue `HourForecast`-Struktur anpassen
  (Stunde, Code, Temp, Precip aus dem Fixture-JSON prüfen).
- `./gradlew :app:testDebugUnitTest` läuft grün.

## Left to the builder

- Glattheits-Algorithmus der Kurve (Catmull-Rom vs. Bézier) und Padding-Werte.
- Ob jede Stunde oder nur gerade Stunden gelabelt wird (je nach verfügbarer Breite).