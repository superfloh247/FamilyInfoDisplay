# Code Quality Refactor — Design (2026-12-29)

## Intent and why

A thermo-nuclear code quality review of the current branch found real structural
regressions: four hand-rolled polling loops, two ~90 % duplicated tiles, a global
mutable `TileRegistry` that duplicates settings state and leaks device ids into the UI,
a 433-line `WeatherTile`, spaghetti layout branching in `HomeScreen`, a leaking
coroutine scope and an unguarded periodic query in `CalendarRepository`, and a
SharedPreferences hack in `MainActivity`. The goal is to remove that complexity while
keeping behavior and the visual layout identical.

## Goals

- One polling mechanism instead of four.
- One device tile instead of two near-identical ones.
- Tile wiring owned by the activity (a `TileHost`), not by a global registry.
- `WeatherTile.kt` split so each file has one responsibility.
- `HomeScreen` layout expressed as a typed slot list, not scattered conditionals.
- `CalendarRepository` uses the activity's scope, guards failures, owns permission state.
- Location lookup as testable data-layer code, not ~70 lines of UI callbacks.
- Dead code deleted (`PlaceholderTile`, `defaultVisible`, unused strings, empty `WebChromeClient`).

## Non-goals

- No new dependencies, no new permissions, no navigation library.
- No visual change on the tablet (spec §7.1 layout stays as-is).
- No new features; behavior-preserving refactors only.

## Anti-goals

- A refactor that moves complexity around instead of deleting it.
- Making the registry "less global" by adding another global.
- Adding tests that restate the implementation.

## Constraints (from AGENTS.md / spec)

- UI strings German, in `strings.xml` or hardcoded German as existing code does.
- Landscape only; minSdk/targetSdk 36, compileSdk 37, Java 17.
- No new permissions; read-only calendar.
- `data/` never imports Compose or UI classes; network via `HttpURLConnection` on `Dispatchers.IO`.
- Dependency versions only in `gradle/libs.versions.toml`.

## Approaches considered

**1. Polling.** Four controllers (`Weather`, `Appliance`, `Printer`, `HomeMatic`) each own a
`MutableStateFlow` + `Job` + `while(true) { fetch; delay }`, differing only in error policy
(hide vs. keep stale) and schedule (fixed interval vs. wall-clock slots).

- *Generic `Poller<T>` in `data/`* — deletes three controller classes; error policy and
  schedule become constructor arguments. **Chosen.**
- *Shared `startPolling` helper, controllers kept* — keeps four types with the same shape.
- *Leave as-is* — the duplication is small but it is the same loop written four times.

**2. Tile wiring.** `TileRegistry` is a global object holding controllers, a
`MutableStateFlow<SportMode>` (a second source of truth next to `SettingsRepository`) and
hardcoded ioBroker device ids; `HomeScreen` reaches into it directly.

- *`TileHost` created by `MainActivity` and passed down* — one owner, no global state, ids
  live in one place. **Chosen.**
- *Keep registry, drop only `sportMode`* — leaves `HomeScreen` coupled to a global.

**3. Location lookup.** `SettingsScreen.locate()` recurses over providers with a
`Handler` timeout and a `settled` flag inside UI code.

- *Extract `data/LocationFinder.kt`* with injected `byIp`/`liveFix`/`cachedFix` lambdas,
  timeout via `withTimeoutOrNull` — pure and JVM-testable. **Chosen.**
- *Keep in UI, tidy only* — still untestable callback spaghetti in a composable.

**4. Device tiles.** `ApplianceTile` and `PrinterTile` differ only by a phase icon.

- *Merge into one `ProgressTile` + one `DeviceStatus` model* — ~120 lines become ~60.
  **Chosen.**
- *Share only the composable* — two classes and two status types remain.
- *Leave* — the copy will drift.

## Decisions left to the builder

- Exact `Poller` API (initial value, delay lambda, error callback, manual refresh).
- Whether future tiles stack or row in the left column (spec §7.1 row kept for now).
- Permission changes made in system settings are picked up at the next calendar refresh
  (≤ 15 min) instead of instantly — the `SharedPreferences` listener hack is deleted.
