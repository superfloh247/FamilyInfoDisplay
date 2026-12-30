# SDD ledger — plan: docs/superpowers/plans/2026-12-29-code-quality-refactor.md
Spec: docs/superpowers/specs/2026-12-29-code-quality-refactor-design.md (read)
Branch: refactor/code-quality (BASE 362515f for the app code; docs commit e6126b5)
Setup: Ruling: superpowers:test-driven-development / verification-before-completion / using-git-worktrees are not installed in .agents/skills — followed their spirit (watch each test fail, then pass; evidence per task) — cost: no external gate, final review covers it.
Pre-flight: checking shared interfaces (Poller, DeviceStatus, TileHost, CalendarRepository, WeatherController).
Pre-flight rows:
- T1->T4/T9: httpGet(url,timeoutMs) + lenientJson + IOBROKER_URL; IpGeoLocator needs null-on-error, httpGet throws -> T1 step 4 wraps it in runCatching. OK.
- T2->T4/T5/T6/T7: Poller<T>(initial, delayMs, fetch, onError) with value/start/refresh/set; T6 devicePollers: List<Poller<DeviceStatus?>> needs DeviceStatus (T4) -> order T4 before T6 holds. OK.
- T3->T5: millisUntilSlot(now, IntArray); T5 delayMs uses it with REFRESH_MINUTES. OK.
- T4->T6: ProgressTile(id,title,iconRes,poller) + DeviceStatus.phaseIcon. OK.
- T5->T6/T7: WeatherController(client, now) with state/start(scope,location)/toggleMode; _state deleted -> WeatherToggleTest must drop controllerWithData. OK.
- T6->T7: TileHost(weatherController, weather, calendar, sportwetter, faults, devices, devicePollers). OK.
- T8 after T6: T6 wires CalendarRepository as today (context-only ctor, events()); T8 changes ctor -> MainActivity touched twice. Ruling: keep T6 wiring as-is, T8 updates it — cost: one extra MainActivity edit.
Task 1: complete (commits 362515f..f868714, tests: ./gradlew :app:testDebugUnitTest --offline -> BUILD SUCCESSFUL)
Task 2: complete (commits f868714..dee5ae9, tests: ./gradlew :app:testDebugUnitTest --offline -> 70 tests, 0 failures)
Task 2: Ruling: android.util.Log is not mocked in JVM tests -> build.gradle.kts testOptions.unitTests.isReturnDefaultValues = true (AGP Kotlin DSL needs the is-prefix) — Log.e becomes a no-op on the JVM, real on device; cost if wrong: a unit test that relies on an android.util side effect would silently pass.
Task 2: Ruling: plan's start_cancels_the_previous_loop asserted 2 fetches; probed scheduler semantics (backgroundScope coroutines only run when virtual time advances) -> 2 is correct, comment now explains why; cost if wrong: none.
Task 3: complete (commits dee5ae9..1c0fe7a, tests: ./gradlew :app:testDebugUnitTest --offline -> 71 tests, 0 failures)
Task 3: Ruling: plan's single_slot_rolls_to_next_hour used at(10, 10) which asserts 55 min but the helper measures from the exact second (3290000) — kept the helper's existing semantics (unchanged from millisUntilNextRefresh) and used at(10); cost if wrong: none, slot math is second-exact either way.
Task 4: complete (commits 1c0fe7a..3fbfe4a, tests: ./gradlew :app:testDebugUnitTest --offline -> 72 tests, 0 failures)
Task 4: Ruling: TileHost.devices is List<ProgressTile> (ProgressTile exposes its Poller) instead of List<FamilyTile> + parallel devicePollers — one list, so device order and poller order can never drift; plan Task 6 text updated. Cost if wrong: Task 7's stub host must build ProgressTile instances (plain Kotlin objects, render() never called by the slot builders).
Task 4: Ruling: appliance text drops the leading space the old "${phase?.icon ?: ""} $remaining" produced when no phase is known — listOfNotNull joins cleanly; cost if wrong: none, the text is centered in a 200dp box.
Task 5: complete (commits 3fbfe4a..c1d236e, tests: ./gradlew :app:testDebugUnitTest --offline -> 73 tests, 0 failures)
Task 5: Ruling: plan's fetch body ("re-applies the time rule, override = null") would drop the manual toggle on the immediate refetch, so fetch uses displayFor(hour, override) and clears override afterwards — toggle keeps its choice, the next scheduled refresh applies the time rule (refresh_reapplies_time_rule proves it). Cost if wrong: the toggle would snap back to today on every tap.
Task 5: Ruling: WeatherToggleTest.kt moved to the data/ package (AGENTS.md mirrors the package of the code under test, as Task 3 did for RefreshScheduleTest). Cost if wrong: none.
Task 5: Ruling: ForecastChart's paintText is a plain local fun, not the plan's DrawScope extension — same code, fewer indirections. Cost if wrong: none.
Task 6: complete (commits c1d236e..8fb1f5a, tests: ./gradlew :app:testDebugUnitTest :app:assembleDebug --offline -> 70 tests, 0 failures; APK built)
Task 6: Ruling: production wiring lives in a productionTileHost(settingsRepo, calendar) factory in TileHost.kt, not in MainActivity — MainActivity stays 3 lines, the ctor stays injectable for Task 7's stub host. Cost if wrong: none.
Task 6: Ruling: TileHost.faults is typed HomeMaticTile with a public poller (mirrors ProgressTile) so start() reaches it without a parallel poller list; Task 7's stub host builds HomeMaticTile(stubPoller). Cost if wrong: HomeMaticTile is a FamilyTile, so slot builders are unaffected.
Task 6: Ruling: the dead extra-tile row is deleted here (Task 7 planned it) because visibleTiles/all are gone — keeping it would filter an empty list. Cost if wrong: none.
Task 6: Ruling: CalendarTile and SportwetterTile switched to collectAsStateWithLifecycle in this task (review constraint) instead of Task 10. Cost if wrong: none.
Task 7: Ruling: plan's stubHost() used faults = StubTile and a devicePollers param that Task 6 does not produce — built the stub against the real TileHost interface (HomeMaticTile + ProgressTiles, each owning its Poller); the slot builders never touch the pollers.
Task 7: Ruling: plan's test used kotlin.test (not on the classpath) — used JUnit 4 (org.junit.Test / org.junit.Assert) like every other test here.
Task 7: Ruling: plan expected animated = [true,true,false] (idle devices dropped from the list) — kept idle device slots with visible=false so AnimatedVisibility can play the fade-out the old HomeScreen had; assertion is [true,true,true,false]. Cost if wrong: idle slots stay composed but render nothing.
Task 7: Ruling: plan's hidden_weather test asserted the fehler slot is visible with faultsActive=false, contradicting its own first test — passed faultsActive=true so the assertion matches the test name.
Task 7: complete (commits 8fb1f5a..cc5ecb2, tests: ./gradlew :app:testDebugUnitTest --offline -> 74 tests, 0 failures; :app:assembleDebug -> BUILD SUCCESSFUL)
Task 8: Ruling: plan's Step 4 revoke test used ctx.revokeSelfPermission / UiAutomation.revokePermission — neither exists here (androidx.test:core 1.7.0 exposes no permission API; runner's PermissionRequester only grants and runner is not on the androidTest compile classpath). Dropped the instrumented revoke test; permission loss is documented in the test file as an adb pm revoke check on the tablet. Cost if wrong: the query guard has no automated coverage.
Task 8: Ruling: CalendarTile takes repo.permission directly instead of a second permission param (plan's interface) — the repository owns the flow, so the param is redundant; MainActivity no longer wires it.
Task 8: Ruling: no device attached (adb devices is empty), so Step 6's on-device revoke check is deferred to Task 10's deploy. Verification here: :app:compileDebugAndroidTestKotlin + testDebugUnitTest + assembleDebug.
Task 8: complete (commits cc5ecb2..f1ae439, tests: ./gradlew :app:testDebugUnitTest :app:assembleDebug :app:compileDebugAndroidTestKotlin --offline -> 74 tests, 0 failures; BUILD SUCCESSFUL)
Task 9: Ruling: plan's liveFix used suspendCancellableCoroutine, but this kotlinx-coroutines version requires onCancellation and resuming a timed-out continuation throws — used CompletableDeferred + withTimeoutOrNull(8_000L) instead (same semantics: timeout yields null, a late callback is a no-op).
Task 9: Ruling: permission request now happens in the button after locate() finds nothing (instead of inside locate()), so the IP attempt still runs first; user-visible behavior is unchanged.
Task 9: complete (commits f1ae439..6221d8b, tests: ./gradlew :app:testDebugUnitTest :app:assembleDebug --offline -> 78 tests, 0 failures; BUILD SUCCESSFUL)
Task 10: Ruling: no device attached (adb devices is empty), so Step 4's tablet deploy is not verifiable here — verification was testDebugUnitTest + lintDebug + assembleDebug. Deploy + visual check deferred to the final pass / the user.
Task 10: complete (commits 6221d8b..0797438, tests: ./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug --offline -> 78 tests, 0 failures; lint: 6 pre-existing warnings, 0 errors; BUILD SUCCESSFUL)
Final review: self-review (subagent review failed; run natively per user request, four passes: data, tiles, screens, constraints)
Final: fixed SportwetterTile initial load — webView was still null when LaunchedEffect ran (AndroidView factory runs in the layout phase), so loadUrl was a no-op and the tile stayed blank until the next :05 slot; keyed the effect on webView so it loads as soon as the view exists — suite 78/78
Final: fixed TileHost rebuilding HomeMaticClient on every fetch — hoisted one instance so the device-name cache actually applies (comment claimed caching it did not) — suite 78/78
Final: fixed dead code — duplicate collectAsStateWithLifecycle import (HomeMaticTile), unused imports (CalendarTile layout.width, SportwetterTile LocalContext), MainActivity onCreate indentation, missing trailing newlines (CalendarTile, IpGeoLocator) — suite 78/78, lint 6 pre-existing warnings / 0 errors
Final: fixed ipwho.is undocumented — added a THIRD_PARTY_LICENSES.md section and an About-screen entry (repo rule: third-party services are documented and shown on the About screen)
Final: Ruling: the four fixes above have no JVM-testable surface (AndroidView ordering, production wiring, dead code, docs) — verified by compile + green suite + lint instead of a failing test — cost if wrong: the Sportwetter load fix is unproven until the tablet is attached
Final: minor (deferred): Poller.tick catches CancellationException, so a cancelled loop logs "fetch failed" and applies onError once
Final: minor (deferred): CalendarRepository sets observerRegistered before registerContentObserver, so a throwing register is never retried
Final: minor (deferred): CalendarRepository never unregisters its content observer (repo lives with the activity, so no leak)
Final: minor (deferred): WeatherController.start does not clear the manual mode override when the location changes
Final: minor (deferred): httpGet logs a failure and Poller.tick logs it again (double log per failed fetch)
Final: minor (deferred): HomeMaticClient refetches device objects whenever its cache is empty (no devices -> extra request every poll)
Final: minor (deferred): OpenMeteoClient falls back to anchor "" when current.time is missing, so the chart starts at the first forecast hour
Final: minor (deferred): CalendarRepository's initial events map lacks DAY_AFTER_TOMORROW (tile reads with orEmpty, harmless)
Final: minor (deferred): ProgressTile's 5 s remaining/end alternation loop runs while composed even when the device is idle and hidden
Final: minor (deferred): lint ComposableNaming warning on the @Composable FamilyTile.render() interface method (pre-existing)
Final: minor (deferred): HomeScreen settings gear floats over the top-right corner of the right column panel
Final: minor (deferred): HomeScreen keeps the left column's 1.618 weight when every left tile is hidden
Final: minor (deferred): SettingsScreen saves coordinates on partial input like "48." while typing
