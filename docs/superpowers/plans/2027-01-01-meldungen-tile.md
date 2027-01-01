# Meldungen-Tile Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: use executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Ein Tile in Spalte 1 ganz oben zeigt HomeMatic-Störungen und HomeConnect-Meldungen in einem Panel — nur solange Meldungen da sind, Fehler vor Hinweisen, Gerät benannt.

**Architecture:** Die Daten-Schicht liefert ein gemeinsames Modell `Meldung(device, text, severity)`: `HomeMaticClient.errors()` wird abgebildet, `HomeConnectClient.messages()` liest ioBroker-`events.*`-States. Ein `Poller<List<Meldung>>` speist ein einziges `MeldungenTile`, das `HomeMaticTile` ersetzt; `HomeScreen` bleibt bei einem animierten Slot.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3), kotlinx.serialization, `HttpURLConnection` gegen ioBroker `restful`, JUnit + kotlinx-coroutines-test.

**Spec:** `docs/superpowers/specs/2027-01-01-meldungen-tile-design.md` (Ansatz A, Entscheidungen dort).

## Global Constraints

- UI-Text Deutsch; Titel und Labels hartcodiert wie im bestehenden `HomeMaticTile` (kein neues `strings.xml`-Feld)
- Landscape only, minSdk/targetSdk 36, compileSdk 37, Java 17
- Keine neuen Permissions, keine neuen Dependencies (`gradle/libs.versions.toml` bleibt unverändert)
- `data/` importiert kein Compose; ein Client pro Quelle
- ioBroker `restful` antwortet mit Feld `val` (`BulkEntry.value` ist per `@SerialName("val")` gemappt)
- Tile max. 4 Zeilen, danach `+ n weitere`
- Commit-Nachrichten: Conventional Commits, z. B. `feat(ui): …`

## Review Focus

- HomeConnect meldet ein Event, das wir nicht kennen → Zeile mit Hinweis-Label aus dem Suffix, nicht verschluckt.
- Event-State `Off`, `null` oder Müll → keine Zeile (nur `…EventPresentState.Present` zählt).
- Ein Gerät mit mehreren Events gleichzeitig → eine Zeile pro Event, Gerät in jeder Zeile benannt.
- Gerät ohne `general.name` in ioBroker → Zeile mit der Serial aus der State-Id, kein Crash.
- Mehr als 4 Meldungen → 4 Zeilen + `+ n weitere`, damit Wetter und Kalender nicht zubauen (Zeilenkürzung ist unverändert aus dem bestehenden Tile übernommen; geprüft auf dem Tablet in Task 4 Step 3).

---

### Task 1: Gemeinsames Meldung-Modell

**Files:**
- Create: `app/src/main/java/de/florian500/familyinfo/data/Meldungen.kt`
- Test: `app/src/test/java/de/florian500/familyinfo/data/MeldungenTest.kt`

**Interfaces:**
- Produces:
  - `enum class Severity { Error, Warning }`
  - `data class Meldung(val device: String, val text: String, val severity: Severity)`
  - `fun HomeMaticError.toMeldung(): Meldung` — Gerätename inklusive Typ-Klammer, wenn `type != null`
  - `fun meldungen(homeMatic: List<HomeMaticError>, homeConnect: List<Meldung>): List<Meldung>` — dedup pro Gerät+Text, sortiert nach Severity (Error zuerst), Gerät, Text

- [ ] **Step 1: Write the failing tests** in `MeldungenTest.kt`

```kotlin
@Test fun homeMatic_error_maps_to_meldung_with_device_type() {
    val m = HomeMaticError("Bad", HomeMaticErrorKind.Unreachable, type = "Thermostat").toMeldung()
    assertEquals(Meldung("Bad (Thermostat)", "nicht erreichbar", Severity.Error), m)
}

@Test fun battery_weak_is_a_warning() {
    assertEquals(Severity.Warning, HomeMaticError("Küche", HomeMaticErrorKind.BatteryWeak).toMeldung().severity)
}

@Test fun errors_come_before_warnings_and_duplicates_are_dropped() {
    val hm = listOf(HomeMaticError("Bad", HomeMaticErrorKind.BatteryWeak))
    val hc = listOf(
        Meldung("Waschmaschine", "Programm abgebrochen", Severity.Error),
        Meldung("Geschirrspüler", "Salz fast leer", Severity.Warning),
        Meldung("Geschirrspüler", "Salz fast leer", Severity.Warning),
    )
    assertEquals(
        listOf(
            Meldung("Waschmaschine", "Programm abgebrochen", Severity.Error),
            Meldung("Bad", "Batterie schwach", Severity.Warning),
            Meldung("Geschirrspüler", "Salz fast leer", Severity.Warning),
        ),
        meldungen(hm, hc),
    )
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "*MeldungenTest*"`
Expected: FAIL — `Meldung` / `meldungen` nicht vorhanden

- [ ] **Step 3: Implement `Meldungen.kt`**

Signaturen wie im Interfaces-Block. `toMeldung()` bildet `HomeMaticErrorKind.Unreachable` und `BatteryEmpty` auf `Severity.Error` ab, `BatteryWeak` und `ThermostatFault` auf `Severity.Warning` (identisch zu `HomeMaticTile.colorFor` heute) und nutzt `label(detail)` als Text. `meldungen()` deduped mit `distinct()` und sortiert mit `compareBy({ it.severity }, { it.device }, { it.text })` — `Severity.Error` ist der erste Enum-Wert, also zuerst.

- [ ] **Step 4: Run tests to verify they pass**

Run: `./gradlew :app:testDebugUnitTest --tests "*MeldungenTest*"`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/de/florian500/familyinfo/data/Meldungen.kt app/src/test/java/de/florian500/familyinfo/data/MeldungenTest.kt
git commit -m "feat(data): shared Meldung model for HomeMatic and HomeConnect"
```

---

### Task 2: HomeConnect-Meldungen aus ioBroker

**Files:**
- Modify: `app/src/main/java/de/florian500/familyinfo/data/HomeConnectClient.kt`
- Modify: `app/src/main/java/de/florian500/familyinfo/data/HomeConnectModels.kt`
- Test: `app/src/test/java/de/florian500/familyinfo/data/HomeConnectTest.kt`

**Interfaces:**
- Consumes: `Meldung` und `Severity` aus Task 1; bestehende `BulkEntry`, `JsonElement.text()`, `lenientJson`, `httpGet`
- Produces: `suspend fun HomeConnectClient.messages(): List<Meldung>`
- Produces: `internal fun homeConnectEvent(suffix: String): Pair<String, Severity>` in `HomeConnectModels.kt`
- Produces: `internal fun applianceName(raw: String): String` in `HomeConnectModels.kt`

- [ ] **Step 1: Write the failing tests** in `HomeConnectTest.kt` (neue Klasse `HomeConnectMessagesTest`)

```kotlin
@Test fun present_events_become_warnings_with_device_name() {
    val dev = "homeconnect.0.014050538281000300"
    val client = HomeConnectClient("http://maxi:8087") { url ->
        when {
            url.contains("/search") -> """["${dev}.events.Dishcare_Dishwasher_Event_MachineCareAndFilterCleaningReminder","${dev}.status.BSH_Common_Status_OperationState"]"""
            url.contains("general.name") -> """[{"id":"${dev}.general.name","val":"Geschirrspüler SBH6TCX01E"}]"""
            else -> """[{"id":"${dev}.events.Dishcare_Dishwasher_Event_MachineCareAndFilterCleaningReminder","val":"BSH.Common.EnumType.EventPresentState.Present"}]"""
        }
    }
    assertEquals(listOf(Meldung("Geschirrspüler", "Maschinenpflege / Filter reinigen", Severity.Warning)), client.messages())
}

@Test fun off_events_and_garbage_are_ignored() {
    val dev = "homeconnect.0.014050538281000300"
    val event = "$dev.events.Dishcare_Dishwasher_Event_SaltNearlyEmpty"
    val client = HomeConnectClient("http://maxi:8087") { url ->
        when {
            url.contains("/search") -> """["$event"]"""
            url.contains("general.name") -> """[{"id":"$dev.general.name","val":"Geschirrspüler SBH6TCX01E"}]"""
            url.contains("getBulk") -> """[{"id":"$event","val":"BSH.Common.EnumType.EventPresentState.Off"},{"id":"$event","val":null}]"""
            else -> "[]"
        }
    }
    assertEquals(emptyList<Meldung>(), client.messages())
}

@Test fun aborted_program_is_an_error_and_unknown_events_fall_back_to_the_suffix() {
    val dev = "homeconnect.0.BOSCH-WAV28G43-68A40E96C704"
    val client = HomeConnectClient("http://maxi:8087") { url ->
        when {
            url.contains("/search") -> """["${dev}.events.BSH_Common_Event_ProgramAborted","${dev}.events.BSH_Common_Event_NewThing"]"""
            url.contains("general.name") -> """[{"id":"$dev.general.name","val":"Waschmaschine WAV28G43"}]"""
            else -> """[
              {"id":"${dev}.events.BSH_Common_Event_ProgramAborted","val":"BSH.Common.EnumType.EventPresentState.Present"},
              {"id":"${dev}.events.BSH_Common_Event_NewThing","val":"BSH.Common.EnumType.EventPresentState.Present"}
            ]"""
        }
    }
    assertEquals(
        listOf(
            Meldung("Waschmaschine", "Programm abgebrochen", Severity.Error),
            Meldung("Waschmaschine", "New Thing", Severity.Warning),
        ),
        client.messages(),
    )
}

@Test fun device_without_name_falls_back_to_the_serial() {
    val dev = "homeconnect.0.014050538281000300"
    val event = "$dev.events.Dishcare_Dishwasher_Event_RinseAidNearlyEmpty"
    val client = HomeConnectClient("http://maxi:8087") { url ->
        when {
            url.contains("/search") -> """["$event"]"""
            url.contains("general.name") -> "[]"
            else -> """[{"id":"$event","val":"BSH.Common.EnumType.EventPresentState.Present"}]"""
        }
    }
    assertEquals(listOf(Meldung("014050538281000300", "Klarspüler fast leer", Severity.Warning)), client.messages())
}

@Test fun appliance_name_strips_the_model_token() {
    assertEquals("Waschmaschine", applianceName("Waschmaschine WAV28G43"))
    assertEquals("Waschmaschine", applianceName("Waschmaschine"))
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "*HomeConnect*"`
Expected: FAIL — `messages()` / `applianceName()` fehlen

- [ ] **Step 3: Implement `homeConnectEvent` and `applianceName` in `HomeConnectModels.kt`**

`homeConnectEvent(suffix)` gibt ein festes deutsches Label und Severity für die sechs bekannten Suffixe zurück: `BSH_Common_Event_ProgramAborted` → `"Programm abgebrochen"`, `Severity.Error`; `BSH_Common_Event_ProgramFinished` → `"Programm fertig"`, `Severity.Warning`; `Dishcare_Dishwasher_Event_SaltNearlyEmpty` → `"Salz fast leer"`; `Dishcare_Dishwasher_Event_RinseAidNearlyEmpty` → `"Klarspüler fast leer"`; `Dishcare_Dishwasher_Event_SmartFilterCleaningReminder` → `"Filter reinigen"`; `Dishcare_Dishwasher_Event_MachineCareAndFilterCleaningReminder` → `"Maschinenpflege / Filter reinigen"` — alle `Severity.Warning`. Unbekanntes Suffix: Text = Teil nach `Event_`, `_` → Leerzeichen, `Severity.Warning`. `shortcut:` neue Adapter-Events erscheinen als Hinweis mit englischem Rest-Label; upgrade auf feste Labels, wenn ein Event regelmäßig auftritt.

`applianceName(raw)` schneidet führende Leerzeichen und am Ende alle Tokens ab, die nur aus Großbuchstaben/Ziffern enthalten mindestens eine Ziffer bestehen (`Regex("^[A-Z0-9]*\d[A-Z0-9]*$")`) — Modellnamen wie `WAV28G43` fallen weg, „Waschmaschine" bleibt.

- [ ] **Step 4: Implement `messages()` in `HomeConnectClient.kt`**

Wie `HomeMaticClient.errors()`: `GET $baseUrl/search?pattern=homeconnect.*`, Ids behalten, deren viertes Segment `events` ist; ein `getBulk` dieser Ids; nur Werte, deren Text mit `BSH.Common.EnumType.EventPresentState.Present` endet, zählen. Gerätename: Ids der betroffenen Geräte (`split(".").take(3)`) plus `.general.name` in einem zweiten `getBulk`, Ergebnis in einem `private var names: Map<String, String>` gecacht (Muster wie `HomeMaticClient.fetchDevices()`); fehlt der Name, Serial der State-Id. Rückgabe: `Meldung(applianceName(name), label, severity)` pro Present-Event.

- [ ] **Step 5: Run tests to verify they pass**

Run: `./gradlew :app:testDebugUnitTest --tests "*HomeConnect*"`
Expected: PASS (auch die bestehenden `HomeConnectClientTest`-Tests laufen weiter)

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/de/florian500/familyinfo/data/HomeConnectClient.kt app/src/main/java/de/florian500/familyinfo/data/HomeConnectModels.kt app/src/test/java/de/florian500/familyinfo/data/HomeConnectTest.kt
git commit -m "feat(data): read HomeConnect event notifications from ioBroker"
```

---

### Task 3: Meldungen-Tile statt HomeMatic-Tile

**Files:**
- Create: `app/src/main/java/de/florian500/familyinfo/ui/tiles/MeldungenTile.kt`
- Delete: `app/src/main/java/de/florian500/familyinfo/ui/tiles/HomeMaticTile.kt`
- Modify: `app/src/main/java/de/florian500/familyinfo/ui/tiles/TileHost.kt`
- Modify: `app/src/main/java/de/florian500/familyinfo/ui/HomeScreen.kt`
- Test: `app/src/test/java/de/florian500/familyinfo/ui/HomeSlotsTest.kt`

**Interfaces:**
- Consumes: `Poller<List<Meldung>>`, `meldungen(...)` aus Task 1, `HomeConnectClient.messages()` aus Task 2, `HomeMaticClient.errors()`
- Produces: `class MeldungenTile(val poller: Poller<List<Meldung>>) : FamilyTile` mit `id = "meldungen"`, `title = "Meldungen"`
- Produces: `TileHost.meldungen: MeldungenTile` (ersetzt `faults`)
- Produces: `fun leftSlots(host: TileHost, hidden: Set<String>, meldungenActive: Boolean): List<TileSlot>`

- [ ] **Step 1: Update the failing tests** in `HomeSlotsTest.kt`

`stubHost()` baut `meldungen = MeldungenTile(Poller(emptyList<Meldung>(), { 0L }, { emptyList() }, { _, cur -> cur }))`; die drei Tests, die `faultsActive` verwenden, heißen `meldungenActive` und erwarten `"meldungen"` statt `"fehler"`:

```kotlin
@Test fun meldungen_slot_is_animated_and_only_visible_with_messages() {
    val slots = leftSlots(stubHost(), emptySet(), meldungenActive = false)
    assertEquals("meldungen", slots.first().tile.id)
    assertEquals(false, slots.first().visible)
    assertEquals(true, slots.first().animated)
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `./gradlew :app:testDebugUnitTest --tests "*HomeSlotsTest*"`
Expected: FAIL — `MeldungenTile` / `meldungen` existieren noch nicht

- [ ] **Step 3: Implement `MeldungenTile.kt`**

Kopiere `HomeMaticTile.render()` (Panel mit `title`, `Column(spacedBy = 4.dp)`, `take(MAX_LINES)`, `+ n weitere`), Textfarbe aus `severity`: `Severity.Error -> Alert`, `Severity.Warning -> Warn`. `MAX_LINES = 4` bleibt.

- [ ] **Step 4: Rewire `TileHost` and `HomeScreen`**

`TileHost`: Feld `faults: HomeMaticTile` → `meldungen: MeldungenTile`; `start()` bleibt `meldungen.poller.start(scope)`. `productionTileHost()`: ein Poller mit `FAULT_DELAY_MS` und Fetch `{ meldungen(homeMatic.errors(), homeConnect.messages()) }`, `onError = { _, current -> current }` (eine Quelle, die nicht erreichbar ist, darf die bereits angezeigten Meldungen der anderen nicht löschen — die letzte Liste bleibt bis zum nächsten erfolgreichen Fetch). `HomeScreen`: `val meldungenActive = host.meldungen.poller.value.collectAsStateWithLifecycle(emptyList<Meldung>()).value.isNotEmpty()` und `leftSlots(host, hidden, meldungenActive)`.

- [ ] **Step 5: Run tests and build**

Run: `./gradlew :app:testDebugUnitTest :app:assembleDebug`
Expected: PASS / BUILD SUCCESSFUL (kein Rest von `HomeMaticTile` im Quellbaum: `grep -rn HomeMaticTile app/src` ist leer)

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/de/florian500/familyinfo/ui app/src/test/java/de/florian500/familyinfo/ui
git commit -m "feat(ui): single Meldungen tile for HomeMatic and HomeConnect"
```

---

### Task 4: Spec und Deployment

**Files:**
- Modify: `docs/superpowers/specs/2026-11-21-familyinfo-display-design.md` (§7.1 Zeile 45, §7.9)
- Modify: `docs/superpowers/specs/2027-01-01-meldungen-tile-design.md` (nur falls beim Bauen etwas anders fiel)

**Interfaces:**
- Consumes: Endergebnis aus Task 3 (id `meldungen`, Titel „Meldungen", Severity-Farben, 10 min Refresh)

- [ ] **Step 1: Update §7.1** — Spalte-1-Zeile liest: „Meldungen tile on top (HomeMatic + HomeConnect, only while messages are active, §7.9)".

- [ ] **Step 2: Update §7.9** — Abschnitt umbenennen zu „Meldungen-Tile (HomeMatic + HomeConnect)"; HomeMatic-Text bleibt, ergänzt um: HomeConnect-Events via `GET /search?pattern=homeconnect.*` + `getBulk`, nur `EventPresentState.Present`, Gerät aus `general.name` (Modell abgeschnitten), `ProgramAborted` = Fehler (`Alert`), übrige Events und `ProgramFinished` = Hinweis (`Warn`), unbekanntes Event = Hinweis mit Suffix-Label, id `meldungen` statt `fehler`, nicht als Einstellungs-Toggle.

- [ ] **Step 3: Deploy to the tablet**

```bash
./gradlew :app:installDebug
adb shell monkey -p de.florian500.familyinfo -c android.intent.category.LAUNCHER 1
```
Expected: `Installed on 1 device`; die Maschinenpflege-Meldung des Geschirrspülers erscheint links oben (Stand 2027-01-01: `MachineCareAndFilterCleaningReminder = Present`).

- [ ] **Step 4: Commit**

```bash
git add docs/superpowers/specs
git commit -m "docs(spec): Meldungen tile covers HomeMatic and HomeConnect"
```
