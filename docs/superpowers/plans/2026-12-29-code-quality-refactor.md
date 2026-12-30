# Code Quality Refactor Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: use executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Remove the structural regressions found by the code quality review — four duplicated polling loops, two near-identical device tiles, the global `TileRegistry`, the 433-line `WeatherTile`, layout spaghetti in `HomeScreen`, a leaking scope and unguarded query in `CalendarRepository`, and callback spaghetti in `SettingsScreen` — without changing behavior or the tablet layout.

**Architecture:** One generic `Poller<T>` in `data/` owns fetch loops; the activity builds a `TileHost` that holds every tile and poller and passes it down; layout becomes a typed slot list rendered by one `TileStack`; HTTP and JSON access go through the single canonical helper in `data/Http.kt`.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3), kotlinx-coroutines, kotlinx.serialization, `HttpURLConnection`, AndroidX DataStore, JUnit 4 + kotlinx-coroutines-test.

**Spec:** [docs/superpowers/specs/2026-12-29-code-quality-refactor-design.md](../specs/2026-12-29-code-quality-refactor-design.md) (behavior and layout unchanged; the design doc records the four chosen approaches).

## Global Constraints

- UI language German; strings in `app/src/main/res/values/strings.xml` or hardcoded German as existing code does.
- Landscape only (`SCREEN_ORIENTATION_SENSOR_LANDSCAPE`); no portrait support.
- minSdk 36, targetSdk 36, compileSdk 37, Java 17; Kotlin official code style.
- No new permissions, no new dependencies (versions only in `gradle/libs.versions.toml`).
- `data/` must not import Compose or UI classes.
- Visual layout of the home screen stays identical (spec §7.1).
- Tile state is read with `collectAsStateWithLifecycle`, never `collectAsState` (CalendarTile, SportwetterTile, WeatherTile change in Tasks 6 and 8).
- Run `./gradlew :app:testDebugUnitTest` after every task; `./gradlew :app:assembleDebug` at the end.

## Review Focus

Inputs the spec does not spell out that a person using the tablet will hit — each gets a test in the owning task:

1. ioBroker returns a missing or garbage datapoint value → device tile hides or degrades to 0 progress, never crashes.
2. Calendar query fails (missing permission or provider error) → the last events stay on screen and the periodic loop keeps running instead of crashing.
3. A location provider that never delivers a fix → "Standort ermitteln" still resolves (timeout → cached fix → IP), the button never appears dead.
4. Weather fetch fails on the first attempt → "Wetter nicht geladen"; a later failure keeps the stale chart.
5. Permission revoked in system settings → calendar tile shows the "Erlauben" button again at the next refresh instead of listing stale events.

---

### Task 1: Canonical HTTP and JSON helpers

**Files:**
- Modify: `app/src/main/java/de/florian500/familyinfo/data/Http.kt`
- Modify: `app/src/main/java/de/florian500/familyinfo/data/OpenMeteoClient.kt` (`companion.production`, `private val json`)
- Modify: `app/src/main/java/de/florian500/familyinfo/data/IpGeoLocator.kt` (`fetchGeo`)
- Modify: `app/src/main/java/de/florian500/familyinfo/data/HomeConnectClient.kt`, `BambuClient.kt`, `HomeMaticClient.kt` (`private val json`, `production`)
- Test: existing `app/src/test/java/de/florian500/familyinfo/data/OpenMeteoClientTest.kt`, `HomeConnectTest.kt`, `HomeMaticTest.kt`, `BambuClientTest.kt`

**Interfaces:**
- Produces: `internal val lenientJson: Json` (ignoreUnknownKeys), `internal const val IOBROKER_URL: String`, `internal suspend fun httpGet(url: String, timeoutMs: Int = 10_000): String` in `data/Http.kt`.

- [ ] **Step 1: Add the helpers to `Http.kt`** — `lenientJson`, `IOBROKER_URL = "http://maxi.fritz.box:8087"`, and `httpGet(url, timeoutMs)` (existing body, timeouts become the parameter).
- [ ] **Step 2: Replace the five `private val json = Json { ignoreUnknownKeys = true }`** with `lenientJson`, and the three hardcoded base URLs with `IOBROKER_URL`.
- [ ] **Step 3: `OpenMeteoClient.production()` becomes `OpenMeteoClient { url -> httpGet(url, 15_000) }`** — delete its own `HttpURLConnection` block.
- [ ] **Step 4: `IpGeoLocator.fetchGeo` uses `httpGet`** and returns `null` on any exception or non-parseable body (its error policy is "no location", not "throw").
- [ ] **Step 5: Run `./gradlew :app:testDebugUnitTest`** — expected PASS (all four client tests inject `fetchText`, so they must stay green unchanged).
- [ ] **Step 6: Commit** `git commit -m "refactor(data): single http and json helper for all clients"`

### Task 2: Generic `Poller<T>`

**Files:**
- Create: `app/src/main/java/de/florian500/familyinfo/data/Poller.kt`
- Test: `app/src/test/java/de/florian500/familyinfo/data/PollerTest.kt`

**Interfaces:**
- Produces:
  ```kotlin
  class Poller<T>(
      private val initial: T,
      private val delayMs: () -> Long,
      private val fetch: suspend () -> T,
      private val onError: (Exception, T) -> T,
  ) {
      val value: StateFlow<T>
      fun start(scope: CoroutineScope)   // cancels any previous loop, fetches immediately, then loops
      fun refresh(scope: CoroutineScope) // one immediate fetch outside the loop
      fun set(value: T)                  // seed the state (e.g. Loading, NoLocation)
  }
  ```
- Consumed by Tasks 4 and 5.

- [ ] **Step 1: Write the failing test** in `PollerTest.kt` (uses `runTest` + `backgroundScope` + `advanceTimeBy`):

```kotlin
@Test fun fetches_immediately_then_on_interval() = runTest {
    var calls = 0
    val p = Poller(0, { 1_000L }, { ++calls }, { _, cur -> cur })
    p.start(backgroundScope)
    advanceTimeBy(1L); assertEquals(1, p.value.value)
    advanceTimeBy(1_000L); assertEquals(2, p.value.value)
    advanceTimeBy(1_000L); assertEquals(3, p.value.value)
}

@Test fun error_keeps_last_value() = runTest {
    val p = Poller("ok", { 1_000L }, { throw RuntimeException("boom") }, { _, cur -> cur })
    p.start(backgroundScope)
    advanceTimeBy(1L)
    assertEquals("ok", p.value.value)
}

@Test fun error_can_replace_value_with_a_hidden_state() = runTest {
    val p = Poller<String?>(null, { 1_000L }, { throw RuntimeException("boom") }, { _, _ -> null })
    p.start(backgroundScope)
    advanceTimeBy(1L)
    assertEquals(null, p.value.value)
}

@Test fun start_cancels_the_previous_loop() = runTest {
    var calls = 0
    val p = Poller(0, { 1_000L }, { ++calls }, { _, cur -> cur })
    p.start(backgroundScope)
    p.start(backgroundScope)
    advanceTimeBy(2_000L)
    assertEquals(2, calls) // one loop running, not two
}
```

- [ ] **Step 2: Run `./gradlew :app:testDebugUnitTest --tests '*PollerTest'`** — expected FAIL (`Poller` does not exist).
- [ ] **Step 3: Implement `Poller`** in `data/Poller.kt`: `MutableStateFlow(initial)`, a single `Job` cancelled by `start`, loop body `value = try { fetch() } catch (e) { Log.e("Poller", "fetch failed", e); onError(e, value.value) }` then `delay(delayMs())`. `refresh` launches the same body once. Log message includes nothing else.
- [ ] **Step 4: Run the test again** — expected PASS.
- [ ] **Step 5: Commit** `git commit -m "feat(data): generic polling loop with pluggable error policy"`

### Task 3: One wall-clock slot helper

**Files:**
- Create: `app/src/main/java/de/florian500/familyinfo/data/RefreshSchedule.kt`
- Delete: `app/src/test/java/de/florian500/familyinfo/ui/tiles/RefreshScheduleTest.kt` (moved)
- Create: `app/src/test/java/de/florian500/familyinfo/data/RefreshScheduleTest.kt`
- Modify: `app/src/main/java/de/florian500/familyinfo/ui/tiles/WeatherTile.kt` (`millisUntilNextRefresh`, `REFRESH_MINUTES`)
- Modify: `app/src/main/java/de/florian500/familyinfo/ui/tiles/SportwetterTile.kt` (the `nextFive` block in `LaunchedEffect`)

**Interfaces:**
- Produces: `fun millisUntilSlot(now: ZonedDateTime, minutes: IntArray): Long` — ms until the next listed minute slot, always > 0 (a read exactly on a slot waits the full interval).
- Consumed by Tasks 4/5 (weather) and this task (sportwetter).

- [ ] **Step 1: Move `RefreshScheduleTest.kt` to `data/`** and rename the calls to `millisUntilSlot(at(...), intArrayOf(5, 20, 35, 50))`; keep the five existing assertions unchanged.
- [ ] **Step 2: Add the single-slot case** — a slot list of one minute must roll to the next hour:

```kotlin
@Test fun single_slot_rolls_to_next_hour() = assertEquals(55 * 60_000L, millisUntilSlot(at(10, 10), intArrayOf(5)))
```

- [ ] **Step 3: Run `./gradlew :app:testDebugUnitTest --tests '*RefreshScheduleTest'`** — expected FAIL.
- [ ] **Step 4: Implement `millisUntilSlot`** in `data/RefreshSchedule.kt` — the body currently in `millisUntilNextRefresh` (`firstOrNull { it > now.minute }`, roll to the first slot next hour, second/nano zeroed).
- [ ] **Step 5: Replace the weather call** with `millisUntilSlot(now(), REFRESH_MINUTES)`; keep `REFRESH_MINUTES` where the controller lives (Task 5 moves it).
- [ ] **Step 6: Replace the Sportwetter reload delay** with `delay(millisUntilSlot(ZonedDateTime.now(), intArrayOf(5)))`.
- [ ] **Step 7: Run `./gradlew :app:testDebugUnitTest`** — expected PASS.
- [ ] **Step 8: Commit** `git commit -m "refactor: one wall-clock slot helper for weather and sportwetter reloads"`

### Task 4: One device status, one device tile, poller-driven

**Files:**
- Create: `app/src/main/java/de/florian500/familyinfo/data/DeviceStatus.kt`
- Modify: `app/src/main/java/de/florian500/familyinfo/data/HomeConnectModels.kt` (drop `ApplianceStatus`), `HomeConnectClient.kt`, `BambuClient.kt` (drop `PrinterStatus`)
- Create: `app/src/main/java/de/florian500/familyinfo/ui/tiles/ProgressTile.kt`
- Delete: `app/src/main/java/de/florian500/familyinfo/ui/tiles/ApplianceTile.kt`, `PrinterTile.kt`
- Modify: `app/src/main/java/de/florian500/familyinfo/ui/tiles/HomeMaticTile.kt` (`HomeMaticController` → `Poller`)
- Test: `app/src/test/java/de/florian500/familyinfo/data/HomeConnectTest.kt`, `BambuClientTest.kt`, `HomeMaticTest.kt`

**Interfaces:**
- Consumes: `Poller` (Task 2).
- Produces:
  ```kotlin
  data class DeviceStatus(val running: Boolean, val progress: Int, val remainingSeconds: Int, val phaseIcon: String? = null)
  class HomeConnectClient(...) { suspend fun status(deviceId: String): DeviceStatus }
  class BambuClient(...) { suspend fun status(deviceId: String): DeviceStatus }
  class ProgressTile(override val id: String, override val title: String, private val iconRes: Int, private val poller: Poller<DeviceStatus?>) : FamilyTile
  ```
  `AppliancePhase`, `phaseFor`, `parseType`, `isRunning`, `isPrinting`, `parseRemainingTime`, `remainingText`, `endTimeText` keep their signatures.

- [ ] **Step 1: Update the client tests** to the new model — in `HomeConnectTest.kt` replace `status.phase` assertions with `status.phaseIcon` (`AppliancePhase.Wash.icon` etc.), in `BambuClientTest.kt` assert `phaseIcon == null`. Add one Review Focus #1 case:

```kotlin
@Test fun garbage_values_degrade_to_zero_instead_of_throwing() = runTest {
    val client = HomeConnectClient("http://x") { """[{"id":"a.programs.active.options.BSH_Common_Option_ProgramProgress","val":"NaN"}]""" }
    val s = client.status("a")
    assertEquals(0, s.progress); assertEquals(0, s.remainingSeconds); assertEquals(false, s.running)
}
```

- [ ] **Step 2: Run `./gradlew :app:testDebugUnitTest --tests '*HomeConnectTest' --tests '*BambuClientTest'`** — expected FAIL (no `DeviceStatus`).
- [ ] **Step 3: Implement `DeviceStatus.kt`** and make both clients return it (`phaseIcon = phaseFor(parseType(value(type)), prog).icon` for Home Connect, `null` for Bambu).
- [ ] **Step 4: Write `ProgressTile.kt`** — the merged body of the two tiles: `Poller<DeviceStatus?>` seeded `null`, `LaunchedEffect(Unit)` 5 s toggle, `Panel` with icon, progress `Canvas`, `Crossfade` showing `listOfNotNull(status?.phaseIcon, remainingText(seconds)).joinToString(" ")` or `"⏭ ${endTimeText(seconds)}"`.
- [ ] **Step 5: Delete `ApplianceTile.kt` and `PrinterTile.kt`**; replace `HomeMaticController` with a `Poller<List<HomeMaticError>>(emptyList(), { 600_000L }, { client.errors() }, { _, cur -> cur })` passed into `HomeMaticTile` (tile reads `poller.value`).
- [ ] **Step 6: Run `./gradlew :app:testDebugUnitTest`** — expected PASS (TileRegistry still references the old tiles until Task 6; fix its references to `ProgressTile` in this step so the module compiles).
- [ ] **Step 7: Commit** `git commit -m "refactor(tiles): one device status model and one progress tile driven by Poller"`

### Task 5: Weather controller into `data/`, `WeatherTile.kt` split

**Files:**
- Create: `app/src/main/java/de/florian500/familyinfo/data/WeatherController.kt` (`WeatherState`, `WeatherController`)
- Create: `app/src/main/java/de/florian500/familyinfo/ui/tiles/WeatherVisuals.kt` (`weatherEmoji`, `TEMP_STOPS`, `tempColor`)
- Create: `app/src/main/java/de/florian500/familyinfo/ui/tiles/ForecastChart.kt` (`ForecastChart`, `BarColor`)
- Modify: `app/src/main/java/de/florian500/familyinfo/ui/tiles/WeatherTile.kt` (tile + `WeatherContent` only)
- Test: `app/src/test/java/de/florian500/familyinfo/ui/tiles/WeatherToggleTest.kt`, `WeatherTempColorTest.kt`

**Interfaces:**
- Consumes: `Poller` (Task 2), `millisUntilSlot` (Task 3).
- Produces:
  ```kotlin
  class WeatherController(client: OpenMeteoClient, now: () -> ZonedDateTime = { ZonedDateTime.now() }) {
      val state: StateFlow<WeatherState>
      fun start(scope: CoroutineScope, location: GeoPoint?)
      fun toggleMode()
  }
  ```
  `WeatherState` (`NoLocation`, `Loading`, `Data(snapshot, mode, toggleVisible)`, `Failed(message)`) moves to `data/`. `tempColor` and `weatherEmoji` keep their signatures.

- [ ] **Step 1: Rewrite `WeatherToggleTest.kt`** to drive the controller through `start` instead of seeding `_state`:

```kotlin
@Test fun toggle_flips_mode_and_keeps_toggle_visible_in_today_window() = runTest {
    val c = WeatherController(OpenMeteoClient { validJson }, now = { ZonedDateTime.of(2026, 12, 14, 10, 5, 0, 0, ZoneOffset.UTC) })
    c.start(backgroundScope, GeoPoint(52.4, 13.7))
    advanceTimeBy(1L)
    assertEquals(WeatherMode.TODAY to true, modeAndVisibility(c))
    c.toggleMode(); advanceTimeBy(1L)
    assertEquals(WeatherMode.TOMORROW to true, modeAndVisibility(c))
}
```

- [ ] **Step 2: Add the Review Focus #4 case** (first failure surfaces, later failure keeps the stale snapshot):

```kotlin
@Test fun first_failure_surfaces_and_later_failure_keeps_the_stale_snapshot() = runTest {
    var fail = false
    val c = WeatherController(OpenMeteoClient { if (fail) throw RuntimeException("net"); validJson },
        now = { ZonedDateTime.of(2026, 12, 14, 10, 5, 0, 0, ZoneOffset.UTC) })
    c.start(backgroundScope, GeoPoint(52.4, 13.7)); advanceTimeBy(1L)
    assertEquals(true, c.state.value is WeatherState.Data)
    fail = true; advanceTimeBy(900_000L)
    assertEquals(true, c.state.value is WeatherState.Data) // stale kept
    val empty = WeatherController(OpenMeteoClient { throw RuntimeException("net") },
        now = { ZonedDateTime.of(2026, 12, 14, 10, 5, 0, 0, ZoneOffset.UTC) })
    empty.start(backgroundScope, GeoPoint(52.4, 13.7)); advanceTimeBy(1L)
    assertEquals(true, empty.state.value is WeatherState.Failed)
}
```

- [ ] **Step 3: Run `./gradlew :app:testDebugUnitTest --tests '*WeatherToggleTest'`** — expected FAIL.
- [ ] **Step 4: Implement `data/WeatherController.kt`** on top of `Poller<WeatherState>`: `initial = WeatherState.NoLocation`, `delayMs = { if (location == null) 60_000 else millisUntilSlot(now(), REFRESH_MINUTES) }`, `fetch` re-applies the time rule (`override = null`), fetches, stores `last`, returns `Data`; `onError = { e, cur -> if (last == null) WeatherState.Failed(e.message ?: "Fehler") else cur }`. `start(scope, location)` sets `location`, `scope`, `set(Loading)` when a location exists, then `poller.start(scope)`. `toggleMode()` flips `override`, copies the current `Data`, then `poller.refresh(scope)`.
- [ ] **Step 5: Split the visuals** — move `weatherEmoji`/`TEMP_STOPS`/`tempColor` to `WeatherVisuals.kt`, `ForecastChart`/`BarColor` to `ForecastChart.kt`. Inside `ForecastChart`, replace the four repeated `drawIntoCanvas { save; translate; paint; restore }` blocks with one local `fun DrawScope.paintText(text: TextLayoutResult, x: Float, y: Float)`. Import `rememberTextMeasurer` instead of fully qualifying it.
- [ ] **Step 6: Run `./gradlew :app:testDebugUnitTest`** — expected PASS; `WeatherTile.kt` should now be under ~150 lines.
- [ ] **Step 7: Commit** `git commit -m "refactor(weather): controller moves to data/ on Poller, tile split into chart and visuals"`

### Task 6: `TileHost` replaces `TileRegistry`

**Files:**
- Create: `app/src/main/java/de/florian500/familyinfo/ui/tiles/TileHost.kt`
- Delete: `app/src/main/java/de/florian500/familyinfo/ui/tiles/Tile.kt` parts (`TileRegistry`, `PlaceholderTile`, `defaultVisible`)
- Modify: `app/src/main/java/de/florian500/familyinfo/ui/tiles/Tile.kt` (`FamilyTile`, `visibleTiles`, `Panel`, `SquircleShape` stay)
- Modify: `app/src/main/java/de/florian500/familyinfo/MainActivity.kt`
- Modify: `app/src/main/java/de/florian500/familyinfo/ui/HomeScreen.kt`, `SettingsScreen.kt`
- Test: `app/src/test/java/de/florian500/familyinfo/ui/TileRegistryTest.kt` (deleted — Task 7's `HomeSlotsTest` covers the same behaviour)

**Interfaces:**
- Produces:
  ```kotlin
  class TileHost(
      val weatherController: WeatherController,
      val weather: FamilyTile,
      val calendar: FamilyTile,
      val sportwetter: FamilyTile,
      val faults: FamilyTile,
      /** Display order (spec §7.1): printer, washer, dishwasher. Each tile owns its poller. */
      val devices: List<ProgressTile>,
  ) {
      /** Toggleable tiles in display order (spec §7.1): weather, calendar, sportwetter. */
      val toggleable: List<FamilyTile>
      fun start(scope: CoroutineScope, location: GeoPoint?)
  }
  @Composable fun HomeScreen(host: TileHost, hidden: Set<String>, onOpenSettings: () -> Unit)
  @Composable fun SettingsScreen(settingsRepo: SettingsRepository, toggleable: List<FamilyTile>, onBack: () -> Unit, onOpenAbout: () -> Unit)
  ```
  `FamilyTile` loses `defaultVisible`; `PlaceholderTile`, `TileRegistry` and `visibleTiles` are deleted (after Task 7 filtering lives in the slot builders, so the helper would be dead). Device ids become constants in `TileHost` (`PRINTER_ID`, `WASHER_ID`, `DISHWASHER_ID`). `SportwetterTile` takes `mode: Flow<SportMode>` (from `SettingsRepository.sportMode`) instead of the registry's `MutableStateFlow`. `TileHost` tiles are typed `FamilyTile` (devices as `ProgressTile`) so Task 7 can build a stub host in a JVM test — the slot builders never call `render()`, and `Poller` lives in `data/`, so stub pollers are JVM-testable too.

- [ ] **Step 1: Implement `TileHost`** — construct `WeatherController(OpenMeteoClient.production())` + `WeatherTile`, `SportwetterTile(settingsRepo.sportMode)`, `HomeMaticTile(poller)` and three `ProgressTile`s (printer, washer, dishwasher), each holding its own `Poller<DeviceStatus?>`; `start(scope, location)` starts the weather controller, the HomeMatic poller and every device poller. `toggleable = listOf(weather, calendar, sportwetter)`.
- [ ] **Step 2: Rewire `MainActivity`** — build `calendarRepo` and `CalendarTile` as today, create `TileHost`, call `host.start(lifecycleScope, null)`; keep `LaunchedEffect(location) { host.weatherController.start(lifecycleScope, location) }`; pass `host` to `HomeScreen` and `host.toggleable` to `SettingsScreen`; delete `TileRegistry` references and the `LaunchedEffect(sportMode)`.
- [ ] **Step 3: Update `SettingsScreen`** to iterate the `toggleable` list — delete `allToggleableTiles` (order now lives in one place).
- [ ] **Step 4: Run `./gradlew :app:testDebugUnitTest && ./gradlew :app:assembleDebug`** — expected PASS (delete `TileRegistryTest.kt`; Task 7 replaces its coverage).
- [ ] **Step 5: Commit** `git commit -m "refactor(tiles): TileHost owned by MainActivity replaces the global TileRegistry"`

### Task 7: `HomeScreen` as a slot list

**Files:**
- Modify: `app/src/main/java/de/florian500/familyinfo/ui/HomeScreen.kt`
- Test: `app/src/test/java/de/florian500/familyinfo/ui/HomeSlotsTest.kt`

**Interfaces:**
- Consumes: `TileHost` (Task 6).
- Produces:
  ```kotlin
  data class TileSlot(val tile: FamilyTile, val visible: Boolean = true, val animated: Boolean = false)
  fun leftSlots(host: TileHost, hidden: Set<String>, faultsActive: Boolean): List<TileSlot>
  fun rightSlots(host: TileHost, hidden: Set<String>, devicesRunning: List<Boolean>): List<TileSlot>
  ```
  Both are pure functions; `TileStack` renders them: visible slots hug, the **last visible slot takes `weight(1f)`**, `animated` slots wrap in `AnimatedVisibility(visible = slot.visible)`.

- [ ] **Step 1: Write the failing test** `HomeSlotsTest.kt` (stub tiles stand in for the real host):

```kotlin
private class StubTile(override val id: String) : FamilyTile {
    override val title = id
    @Composable override fun render() {}
}

private fun stubHost(): TileHost = TileHost(
    weatherController = WeatherController(OpenMeteoClient { "{}" }),
    weather = StubTile("weather"), calendar = StubTile("calendar"),
    sportwetter = StubTile("sportwetter"), faults = StubTile("fehler"),
    devices = listOf(StubTile("printer"), StubTile("washer"), StubTile("dishwasher")),
    devicePollers = List(3) { Poller<DeviceStatus?>(null, { 0L }, { null }, { _, cur -> cur }) },
)

@Test fun faults_slot_is_animated_and_only_visible_with_faults() {
    val slots = leftSlots(stubHost(), emptySet(), faultsActive = false)
    assertEquals("fehler", slots.first().tile.id)
    assertEquals(false, slots.first().visible)
    assertEquals(true, slots.first().animated)
}

@Test fun hidden_weather_leaves_faults_and_calendar_in_the_left_column() {
    val ids = leftSlots(stubHost(), setOf("weather"), faultsActive = false).filter { it.visible }.map { it.tile.id }
    assertEquals(listOf("fehler", "calendar"), ids)
}

@Test fun right_column_is_empty_when_sportwetter_hidden_and_nothing_runs() {
    val slots = rightSlots(stubHost(), setOf("sportwetter"), listOf(false, false, false)).filter { it.visible }
    assertEquals(emptyList<String>(), slots.map { it.tile.id })
}

@Test fun running_devices_come_before_the_sportwetter_and_are_animated() {
    val slots = rightSlots(stubHost(), emptySet(), listOf(true, true, false))
    assertEquals(listOf("printer", "washer", "sportwetter"), slots.filter { it.visible }.map { it.tile.id })
    assertEquals(listOf(true, true, false), slots.map { it.animated })
}
```

- [ ] **Step 2: Run `./gradlew :app:testDebugUnitTest --tests '*HomeSlotsTest'`** — expected FAIL.
- [ ] **Step 3: Implement the slot builders and `TileStack`**, then rewrite `HomeScreen` to: left column = `TileStack(leftSlots(host, hidden, faultsActive))`, right column = `TileStack(rightSlots(host, hidden, devicesRunning))` rendered only when it has a visible slot, where `devicesRunning = host.devicePollers.map { it.value.collectAsStateWithLifecycle(null).value?.running == true }`. Golden-ratio weights (`1.618f` / `1f`), spacing, and the settings icon stay as today. Delete the `weather`/`sportwetter` id lookups, the `calendarTile != null` branch, the weather/calendar weight special case (the "last visible slot gets the weight" rule reproduces them), and the `extra` row — `TileRegistry.all` holds only weather and sportwetter today, so it can never render; re-add it when a fourth toggleable tile exists.
- [ ] **Step 4: Run `./gradlew :app:testDebugUnitTest && ./gradlew :app:assembleDebug`** — expected PASS.
- [ ] **Step 5: Commit** `git commit -m "refactor(ui): home layout becomes a typed slot list rendered by TileStack"`

### Task 8: `CalendarRepository` — activity scope, guarded refresh, owns permission

**Files:**
- Modify: `app/src/main/java/de/florian500/familyinfo/data/CalendarRepository.kt`
- Modify: `app/src/main/java/de/florian500/familyinfo/MainActivity.kt`
- Modify: `app/src/main/java/de/florian500/familyinfo/ui/tiles/CalendarTile.kt`
- Test: `app/src/androidTest/java/de/florian500/familyinfo/data/CalendarRepositoryInstrumentedTest.kt`

**Interfaces:**
- Produces:
  ```kotlin
  class CalendarRepository(private val context: Context, private val scope: CoroutineScope) {
      val events: StateFlow<Map<EventDay, List<CalendarEvent>>>
      val permission: StateFlow<Boolean>
      fun refresh()
  }
  ```
  `startObserving()`, `hasPermission()`, `events()` (function form) and the separate periodic-refresh body are deleted; `dayRangeMillis` and `expandToDays` keep their signatures. `CalendarTile(repo, permission, onRequestPermission)` takes the repository's `permission` flow.

- [ ] **Step 1: Update the instrumented test** constructor calls to `CalendarRepository(ctx, CoroutineScope(SupervisorJob() + Dispatchers.IO))` and `repo.events` (property) instead of `repo.events()`.
- [ ] **Step 2: Implement the repository**: `refresh()` updates `permission`, registers the observer when granted (guarded, once), queries inside `try { … } catch (e: Exception) { Log.e("Calendar", "query failed", e) }` and only assigns `events` on success; `init` calls `refresh()` and starts one `scope.launch { while (true) { delay(15 * 60_000L); refresh() } }`. The observer's `onChange` calls `refresh()`.
- [ ] **Step 3: In `MainActivity`** delete `permissionGranted`, `refreshPermissionState()` and the `SharedPreferences` listener; the permission-result callback becomes `calendarRepo.refresh()`; pass `calendarRepo.permission` to `CalendarTile`; construct the repository with `lifecycleScope`.
- [ ] **Step 4: Pin Review Focus #2 and #5 in the instrumented test** — after `sees_today_tomorrow_and_refreshes_on_delete`, add:

```kotlin
@Test fun revoked_permission_keeps_the_last_events_and_shows_no_permission() = runBlocking {
    val repo = CalendarRepository(ctx, CoroutineScope(SupervisorJob() + Dispatchers.IO))
    insertEvent("${marker}_today", ZonedDateTime.now().plusHours(2).toInstant().toEpochMilli())
    assertTrue(waitUntil(repo) { it.getValue(EventDay.TODAY).any { e -> e.title == "${marker}_today" } })
    ctx.revokeSelfPermission("android.permission.READ_CALENDAR")
    repo.refresh()
    assertEquals(false, repo.permission.value)
    assertTrue(repo.events.value.getValue(EventDay.TODAY).any { it.title == "${marker}_today" }) // stale kept, no crash
}
```

- [ ] **Step 5: Run `./gradlew :app:testDebugUnitTest && ./gradlew :app:assembleDebug`** — expected PASS.
- [ ] **Step 6: Deploy and check Review Focus #5 on the tablet** — `./gradlew :app:installDebug`, launch the app, revoke calendar permission (`adb -s <device> shell pm revoke de.florian500.familyinfo android.permission.READ_CALENDAR`), confirm the tile shows "Kalenderzugriff erlauben" within one refresh cycle (≤ 15 min). Re-grant afterwards.
- [ ] **Step 7: Commit** `git commit -m "fix(calendar): repository uses the activity scope, guards queries, owns permission state"`

### Task 9: `LocationFinder` out of the settings UI

**Files:**
- Create: `app/src/main/java/de/florian500/familyinfo/data/LocationFinder.kt`
- Create: `app/src/test/java/de/florian500/familyinfo/data/LocationFinderTest.kt`
- Modify: `app/src/main/java/de/florian500/familyinfo/ui/SettingsScreen.kt`
- Modify: `app/src/main/res/values/strings.xml`

**Interfaces:**
- Produces:
  ```kotlin
  suspend fun findLocation(
      byIp: suspend () -> GeoPoint?,
      providers: List<String>,
      liveFix: suspend (provider: String) -> GeoPoint?,   // null = unavailable or no fix within the timeout
      cachedFix: suspend (provider: String) -> GeoPoint?,
  ): GeoPoint?
  ```
- [ ] **Step 1: Write the failing test** `LocationFinderTest.kt` (Review Focus #3):

```kotlin
@Test fun ip_wins_over_device_providers() = runTest {
    assertEquals(GeoPoint(1.0, 2.0), findLocation({ GeoPoint(1.0, 2.0) }, listOf("fused"), { null }, { GeoPoint(9.0, 9.0) }))
}

@Test fun provider_without_a_fix_falls_through_to_the_next() = runTest {
    val providers = listOf("fused", "network", "gps")
    val p = findLocation({ null }, providers, { if (it == "network") GeoPoint(3.0, 4.0) else null }, { null })
    assertEquals(GeoPoint(3.0, 4.0), p)
}

@Test fun no_live_fix_falls_back_to_a_cached_one() = runTest {
    val p = findLocation({ null }, listOf("fused", "gps"), { null }, { if (it == "gps") GeoPoint(5.0, 6.0) else null })
    assertEquals(GeoPoint(5.0, 6.0), p)
}

@Test fun nothing_found_returns_null() = runTest {
    assertEquals(null, findLocation({ null }, listOf("fused"), { null }, { null }))
}
```

- [ ] **Step 2: Run `./gradlew :app:testDebugUnitTest --tests '*LocationFinderTest'`** — expected FAIL.
- [ ] **Step 3: Implement `findLocation`**: `byIp()` first, then `liveFix` per provider, then `cachedFix` per provider, else `null`.
- [ ] **Step 4: Replace `SettingsScreen.locate()`** with a call to `findLocation`: `byIp = { locateByIp() }`, `providers = listOf(FUSED, NETWORK, GPS)`, `liveFix` = permission guard + `provider !in lm.allProviders → null` + `withTimeoutOrNull(8_000L) { lm.getCurrentLocation(provider, null, executor).await() }` (wrap the callback with `suspendCancellableCoroutine`), `cachedFix` = `lm.getLastKnownLocation(provider)` inside `runCatching`. Delete the `handler`/`settled`/`timeout` machinery and the recursion.
- [ ] **Step 5: Make `locationError` real** — set it when a coordinate field is non-empty and unparseable (the message exists today but is never shown).
- [ ] **Step 6: Delete the unused strings** (`einstellungen`, `kacheln`, `wetterstandort`, `standort_ermitteln`, `breitengrad`, `laengengrad`, `info`) — only `app_name` is referenced.
- [ ] **Step 7: Run `./gradlew :app:testDebugUnitTest`** — expected PASS.
- [ ] **Step 8: Commit** `git commit -m "refactor(location): provider fallback chain moves to data/LocationFinder"`

### Task 10: Delete the leftovers, verify on the tablet

**Files:**
- Modify: `app/src/main/java/de/florian500/familyinfo/ui/tiles/SportwetterTile.kt`
- Modify: `app/src/main/java/de/florian500/familyinfo/ui/tiles/HomeMaticTile.kt`
- Modify: `THIRD_PARTY_LICENSES.md` only if a license entry changed (expected: no change)

- [ ] **Step 1: Replace `arrayOfNulls<WebView>(1)`** with `var webView by remember { mutableStateOf<WebView?>(null) }` assigned in the `AndroidView` factory; delete the empty `webChromeClient` object.
- [ ] **Step 2: Fold the duplicated `when (kind)` dispatch** — `HomeMaticErrorKind` gains `label(detail: String?): String` (the current `HomeMaticError.label()` body) and `HomeMaticTile.colorFor` keeps the color mapping; `HomeMaticError.label()` delegates to it.
- [ ] **Step 3: Run `./gradlew :app:testDebugUnitTest && ./gradlew :app:lintDebug && ./gradlew :app:assembleDebug`** — expected PASS (lint clean apart from pre-existing warnings).
- [ ] **Step 4: Deploy** — `./gradlew :app:installDebug` then `adb shell monkey -p de.florian500.familyinfo -c android.intent.category.LAUNCHER 1`; confirm weather chart, calendar days, sportwetter page, HomeMatic faults and the washer/dishwasher/printer tiles render as before.
- [ ] **Step 5: Commit** `git commit -m "refactor(tiles): drop webview holder box, empty chrome client, duplicated kind dispatch"`

## Bekannte Issues (bewusst nicht gefixt)

**Linke Spalte bleibt nach Permission-Revoke + Neustart leer.**
Entzieht man `READ_CALENDAR` (`adb shell pm revoke …`), stoppt die App und startet sie neu,
zeichnet Compose die Panels der linken Spalte (Wetter + Termine) ohne deren Inhalt: die
Accessibility-Hierarchie enthält die Texte mit echten Bounds, aber der letzte gerenderte Frame
hat nur die Panel-Hintergründe. Der Zustand bleibt bis zu jeder Recomposition (z. B.
Einstellungen → zurück) bestehen; danach ist alles korrekt. Mit erteilter Permission tritt er
nicht auf, und wenn die Sportwetter-Kachel ausgeblendet ist (kein WebView) ebenfalls nicht.
Kein Crash, kein `SecurityException`, keine Log-Fehler.

Betroffen sind `ui/HomeScreen.kt` (`TileStack`) und `ui/tiles/SportwetterTile.kt`
(`AndroidView`/WebView) — Verdacht: der erste Frame nach dem Start wird nicht invalidiert,
solange das WebView im Spiel ist. Kosten, wenn das echt ist: der Nutzer sieht nach einem
Permission-Entzug zwei leere Panels, bis er die App bedient.
