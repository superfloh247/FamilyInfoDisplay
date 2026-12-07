# Wetter 12h-Prognose-Chart Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: use executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the weather tile's emoji row with a 12-hour forecast chart (hour labels, weather icons, drawn temperature curve, rain bars), move the day into the tile title, and keep the settings gear always visible.

**Architecture:** Extend the Open-Meteo hourly request with temperature and precipitation, model them as `HourForecast`, and draw the chart in a single Compose `Canvas` inside `WeatherTile.kt`. The gear icon moves out of the Segelwetter block in `HomeScreen.kt` into a screen-level `Box`.

**Tech Stack:** Kotlin, Jetpack Compose (Canvas), kotlinx.serialization, JUnit4 + kotlinx-coroutines-test.

**Spec:** `docs/superpowers/specs/2026-12-07-weather-forecast-chart-design.md`

## Global Constraints

- UI language German; hardcoded German strings acceptable where the tile already does so.
- No new dependencies, no new permissions.
- Use existing theme colors from `ui/theme/`; curve drawn in blue `Color(0xFF4A7DB8)`-like tone matching the graph (builder picks exact value near the graph blue).
- Landscape tablet 1920×1200; chart must fit the tile panel.
- Run `./gradlew :app:testDebugUnitTest` after data-layer changes.

## Review Focus

- Hourly arrays shorter than 12 or missing fields → chart must render with however many hours exist, never crash (pinned in Task 1 tests).
- All-zero precipitation → rain bars area collapses to zero height, no division by zero (guard implemented in Task 2, verified visually in its Step 4).
- Flat temperature range (min == max) → curve must not divide by zero when normalizing (guard implemented in Task 2, verified visually in its Step 4).
- Segelwetter hidden → gear still visible and clickable (pinned in Task 3).
- Weather tile hidden → gear still visible (pinned in Task 3).

---

### Task 1: Hourly temperature + precipitation in the data layer

**Files:**
- Modify: `app/src/main/java/de/florian500/familyinfo/data/WeatherModels.kt`
- Modify: `app/src/main/java/de/florian500/familyinfo/data/OpenMeteoClient.kt`
- Test: `app/src/test/java/de/florian500/familyinfo/data/OpenMeteoClientTest.kt`

**Interfaces:**
- Consumes: existing `WeatherSnapshot`, `DayForecast`.
- Produces: `data class HourForecast(val hour: Int, val code: Int, val temp: Double, val precip: Double)` in `data/WeatherModels.kt`; `WeatherSnapshot.nextHours: List<HourForecast>` (replaces `List<Int>`); hourly request now `hourly=weather_code,temperature_2m,precipitation`.

- [ ] **Step 1: Update the failing test**

In `OpenMeteoClientTest.kt`:
- Update `expectedUrl` hourly param to `hourly=weather_code,temperature_2m,precipitation`.
- Extend `sampleJson` hourly block with `"temperature_2m": [8.0, 8.5, 9.0, 9.5, 10.0, 10.5, 11.0, 11.5, 11.0, 10.5, 10.0, 9.5, 9.0]` and `"precipitation": [0.0, 0.0, 0.1, 0.1, 0.0, 0.0, 0.0, 0.0, 0.2, 0.2, 0.0, 0.5, 0.5]`.
- Replace the `nextHours` assertion with:

```kotlin
assertEquals(
    listOf(
        HourForecast(8, 1, 8.0, 0.0), HourForecast(9, 2, 8.5, 0.0),
        HourForecast(10, 3, 9.0, 0.1), HourForecast(11, 3, 9.5, 0.1),
        HourForecast(12, 2, 10.0, 0.0), HourForecast(13, 1, 10.5, 0.0),
        HourForecast(14, 0, 11.0, 0.0), HourForecast(15, 0, 11.5, 0.0),
        HourForecast(16, 1, 11.0, 0.2), HourForecast(17, 2, 10.5, 0.2),
        HourForecast(18, 3, 10.0, 0.0), HourForecast(19, 45, 9.5, 0.5),
    ),
    snap.nextHours,
)
```

- Add a test that a response whose hourly arrays are truncated to 3 entries yields exactly 3 `HourForecast`s (no crash, no padding).

- [ ] **Step 2: Run test to verify it fails**

Run: `./gradlew :app:testDebugUnitTest --tests "*OpenMeteoClientTest*"`
Expected: FAIL (compile error: `HourForecast` unresolved / URL mismatch)

- [ ] **Step 3: Implement**

`WeatherModels.kt`: add `HourForecast` (exact signature above); change `nextHours` to `List<HourForecast> = emptyList()`.

`OpenMeteoClient.kt`:
- URL: `hourly=weather_code,temperature_2m,precipitation`.
- `HourlyResponse`: add `temperature_2m: List<Double?>` and `precipitation: List<Double?>` (default `emptyList()`).
- Build `nextHours` from the same 12-slot window: `hour` = hour component parsed from the API timestamp string (substring after `T`, before `:`, `toInt()`), `code`/`temp`/`precip` default to `0` when the list entry is null or missing.

- [ ] **Step 4: Run test to verify it passes**

Run: `./gradlew :app:testDebugUnitTest`
Expected: PASS (all tests, including existing ones)

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/de/florian500/familyinfo/data/ app/src/test/java/de/florian500/familyinfo/data/
git commit -m "feat(weather): hourly temperature and precipitation in forecast snapshot"
```

---

### Task 2: Forecast chart in the weather tile

**Files:**
- Modify: `app/src/main/java/de/florian500/familyinfo/ui/tiles/WeatherTile.kt`

**Interfaces:**
- Consumes: `WeatherSnapshot.nextHours: List<HourForecast>` (Task 1), `weatherEmoji(code: Int): String` (existing, private).
- Produces: `@Composable private fun ForecastChart(hours: List<HourForecast>, modifier: Modifier)` — the Canvas chart; `WeatherContent` renders it plus the remaining "Höchste" line.

- [ ] **Step 1: Replace the emoji row and removed lines**

In `WeatherContent`:
- Delete the `if (snapshot.nextHours.isNotEmpty()) { Row … weatherEmoji … }` block.
- Delete the "Niedrigste" and "Regen: … %" `Text`s. Keep the "Höchste: … °C" `Text` (today) — for tomorrow mode keep showing "Höchste" too (the day line becomes uniform; builder keeps the existing conditional but drops the `Niedrigste` branch, i.e. always "Höchste: ${day.tMax.toInt()} °C").
- Insert `ForecastChart(snapshot.nextHours, Modifier.fillMaxWidth().weight(1f))` between the hero row and the "Höchste" line.

- [ ] **Step 2: Implement `ForecastChart`**

Signature: `@Composable private fun ForecastChart(hours: List<HourForecast>, modifier: Modifier = Modifier)`.

Single `Canvas(modifier)` drawing, top to bottom, in these bands (fractions of canvas height, builder may tune):
1. Hour labels: `Text`-like via `drawText` (use `androidx.compose.foundation.gestures`-free approach: `TextMeasurer` from `androidx.compose.ui.text.rememberTextMeasurer`), every hour if width allows, else every 2nd hour; format `%02d`.
2. Weather emoji row: `drawText(weatherEmoji(h.code))` centered per hour column.
3. Temperature curve: smooth path through the 12 points (Catmull-Rom converted to cubic Bézier), stroked ~3.dp in a blue tone; y-scale maps `[minTemp, maxTemp]` of the window to the band with padding; guard `maxTemp == minTemp` by centering the flat line.
4. Rain bars: below the curve band, bar per hour, width ~60% of the column, height proportional to `precip / maxPrecip`; guard `maxPrecip == 0.0` by drawing nothing; color a blue matching the bars in graph2.png.

Columns: `hours.size` equal-width slots across the canvas width; each element centered in its slot. Empty `hours` → draw nothing.

- [ ] **Step 3: Move the day into the title**

In `WeatherTile.render()`: the `Panel` title becomes `if (st is WeatherState.Data) "Wetter · " + (if (st.mode == WeatherMode.TODAY) "Heute" else "Morgen") else title`. In `WeatherContent`, delete the standalone "Heute"/"Morgen" `Text` above the hero row. `override val title` stays `"Wetter"`.

- [ ] **Step 4: Build and verify**

Run: `./gradlew :app:assembleDebug`
Expected: BUILD SUCCESSFUL. Then install on the tablet/emulator and eyeball the chart against `tmp/graph2.png` (labels, icons, curve, bars all visible, nothing clipped).

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/de/florian500/familyinfo/ui/tiles/WeatherTile.kt
git commit -m "feat(weather): 12h forecast chart with temperature curve and rain bars"
```

---

### Task 3: Settings gear always visible

**Files:**
- Modify: `app/src/main/java/de/florian500/familyinfo/ui/HomeScreen.kt`

**Interfaces:**
- Consumes: existing `onOpenSettings: () -> Unit` parameter.
- Produces: no new interfaces; the ⚙ `Text` moves from inside `segelwetter?.let` to a screen-level `Box`.

- [ ] **Step 1: Restructure the layout**

Wrap the tile `Row` (the one with `Modifier.weight(1f).padding(12.dp)`) in a `Box(modifier = Modifier.fillMaxSize())`. Move the ⚙ `Text` out of the `segelwetter?.let` block into that `Box`, aligned `Alignment.TopEnd`, keeping the same style, padding (`top = 18.dp, end = 22.dp`) and `clickable(onClick = onOpenSettings)`. The `Row` keeps its `fillMaxSize()` inside the `Box`.

- [ ] **Step 2: Build and verify**

Run: `./gradlew :app:assembleDebug`
Expected: BUILD SUCCESSFUL. On device: hide Segelwetter in settings → gear still visible top-right and opens settings; hide weather too → gear still visible.

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/de/florian500/familyinfo/ui/HomeScreen.kt
git commit -m "fix(ui): keep settings gear visible when tiles are hidden"
```