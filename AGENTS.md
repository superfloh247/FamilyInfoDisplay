# AGENTS.md — FamilyInfoDisplay

Instructions for AI coding agents working in this repository.

## Project overview

FamilyInfoDisplay is a shared family info display for a single Android tablet
(Lenovo Tab TB311FU, 1920×1200 landscape). It shows weather, calendar
appointments, and sports weather (Sportwetter: Segelwetter or Skiwetter) as tiles on a home screen.

- Single module Gradle project (`:app`), Kotlin, Jetpack Compose (Material 3)
- Single activity (`MainActivity`), no navigation library — screen switching via
  a `Screen` enum and `remember` state
- Package: `de.florian500.familyinfo`
- The authoritative design spec is
  `docs/superpowers/specs/2026-11-21-familyinfo-display-design.md`; the
  implementation plan is in `docs/superpowers/plans/`. Consult them before
  changing behavior.

## Hard constraints (from the spec — do not violate)

- **UI language is German.** All user-facing strings, tile titles, and labels
  belong in `app/src/main/res/values/strings.xml` (or hardcoded German only
  where the existing code does so).
- **Landscape only** (`SCREEN_ORIENTATION_SENSOR_LANDSCAPE`); never add portrait support.
- **minSdk/targetSdk 36**, Java 17, compileSdk 37.
- **No new permissions** without explicit request. Current set: INTERNET,
  READ_CALENDAR, ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION (coarse is required
  alongside fine by Play policy; it is granted as part of the fine-location group).
- Read-only calendar display; no calendar editing, no accounts/login, no
  multi-device support, no runtime plugin system.
- Third-party resources/licenses must be documented in `THIRD_PARTY_LICENSES.md`
  and reflected on the About screen.

## Skills

Project skills live in `.agents/skills/`. **Always load `ponytail` and
`i-have-adhd` at the start of every session** — they shape how you work and
how you reply, for the whole session.

| Skill | When to load |
|---|---|
| `ponytail` | **Always.** Lazy senior dev mode: smallest change that fully solves the task, minimal new code, one-read replies. |
| `i-have-adhd` | **Always.** Shape output for an ADHD reader: lead with the next action, number multi-step work, restate state, suppress tangents. |
| `brainstorming` | Before any creative work — creating features, building components, adding functionality, or planning anything new. |
| `writing-plans` | When you have a spec/requirements for a multi-step task, before touching code. Plans go to `docs/superpowers/plans/YYYY-MM-DD-<feature>.md`. |
| `executing-plans` | When executing an implementation plan inline in the current session (no subagents). |

Rule: at the start of a task, pick the appropriate skills from the table
above (plus the two always-on ones) and load them before doing the work.
When in doubt, load the skill — don't guess whether it applies.

## Build & test commands

```bash
./gradlew :app:assembleDebug          # build debug APK
./gradlew :app:testDebugUnitTest      # JVM unit tests (fast, run these)
./gradlew :app:connectedDebugAndroidTest  # instrumented tests (needs device/emulator)
./gradlew :app:lintDebug              # lint
```

Prefer unit tests (`app/src/test/`) for logic; instrumented tests
(`app/src/androidTest/`) only when Android framework APIs are required.

After a successful build, always deploy to the tablet and start the app:

```bash
./gradlew :app:installDebug
adb shell monkey -p de.florian500.familyinfo -c android.intent.category.LAUNCHER 1
```

## Architecture

```
app/src/main/java/de/florian500/familyinfo/
├── MainActivity.kt        # single activity, screen switching, permissions, KEEP_SCREEN_ON
├── data/                  # repositories & clients, no UI dependencies
│   ├── SettingsRepository.kt   # DataStore Preferences (hidden tiles, location)
│   ├── CalendarRepository.kt   # Calendar ContentProvider + observer
│   ├── OpenMeteoClient.kt      # weather API (HttpURLConnection + kotlinx.serialization)
│   ├── HomeConnectClient.kt    # ioBroker restful API (washer/dishwasher states, getBulk)
│   ├── IpGeoLocator.kt         # IP-based location fallback
│   └── *Models.kt              # @Serializable DTOs and domain models
└── ui/
    ├── HomeScreen.kt, SettingsScreen.kt, AboutScreen.kt
    ├── tiles/
    │   ├── Tile.kt             # FamilyTile interface + TileRegistry (central tile list)
    │   ├── WeatherTile.kt, CalendarTile.kt, SportwetterTile.kt
    │   ├── ApplianceTile.kt    # washer/dishwasher tile + polling controller (TileRegistry.appliances)
    └── theme/                  # Color.kt, Theme.kt, Type.kt (Inter fonts)
```

### Key patterns to follow

- **Tiles**: a topic = an entry implementing `FamilyTile` (id, title,
  defaultVisible, `@Composable render()`), registered in `TileRegistry.all`
  in `ui/tiles/Tile.kt`. Visibility is stored per tile id via
  `SettingsRepository`. Add new topics by appending to the registry — no
  plugin system.
- **Data layer**: repositories/clients live in `data/`, expose `Flow`s or
  suspend functions, and never import Compose or UI classes. Network calls use
  `HttpURLConnection` on `Dispatchers.IO` via `withContext` (no Retrofit/OkHttp
  — keep dependencies minimal). JSON parsing uses kotlinx.serialization with
  `ignoreUnknownKeys = true` and nullable/defaulted fields.
- **Settings**: AndroidX DataStore Preferences only; add new keys inside
  `SettingsRepository.Keys` and expose them as `Flow`s.
- **State**: `collectAsStateWithLifecycle` in composables; `MutableStateFlow`
  for cross-component state passed from the activity.
- **Theming**: use the existing theme colors (`PanelBackground`,
  `TextPrimary`, etc.) from `ui/theme/`; don't introduce ad-hoc colors.

## Conventions

- Kotlin official code style (`kotlin.code.style=official`).
- Dependency versions are managed in `gradle/libs.versions.toml` — add new
  dependencies there, never hardcode versions in `build.gradle.kts`.
- Keep dependencies minimal; the project deliberately avoids heavy libraries.
- Commit messages follow Conventional Commits (`feat:`, `fix:`, `docs:`),
  often scoped, e.g. `fix(calendar): ...`.
- Do not commit `local.properties`, `build/`, or `.idea/` (already gitignored).

## Testing expectations

- Pure logic (date ranges, refresh scheduling, settings parsing, weather-mode
  selection) gets JVM unit tests in `app/src/test/`, mirroring the package
  structure of the code under test.
- Coroutines in tests use `kotlinx-coroutines-test`.
- Run `./gradlew :app:testDebugUnitTest` after changes to `data/` or tile logic.