package de.florian500.familyinfo.data

import android.app.Application
import android.content.ContentResolver
import android.content.ContentValues
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.ZonedDateTime

/**
 * The instrumented test runs in the app-under-test process (the app's own UID), so the calendar
 * provider checks permissions against de.florian500.familyinfo. READ_CALENDAR is in the main
 * manifest (the production app only reads the calendar); WRITE_CALENDAR is declared in the debug
 * manifest (app/src/debug/AndroidManifest.xml) because the fixture inserts/deletes test events to
 * exercise the ContentObserver refresh — the release build omits it.
 *
 * Environmental precondition (grant once per install; install resets grants):
 *   adb -s <device> shell pm grant de.florian500.familyinfo android.permission.READ_CALENDAR
 *   adb -s <device> shell pm grant de.florian500.familyinfo android.permission.WRITE_CALENDAR
 * (androidx.test:core 1.7.0 in this project does not expose PermissionUtils.grantRuntimePermission.)
 *
 * Losing permission (Review Focus #5) cannot be exercised here — nothing in this dependency set can
 * revoke a permission from inside the test process — so it is checked on the tablet instead:
 *   adb -s <device> shell pm revoke de.florian500.familyinfo android.permission.READ_CALENDAR
 * and the tile must show "Kalenderzugriff erlauben" while the events already shown stay on screen.
 */
@RunWith(AndroidJUnit4::class)
class CalendarRepositoryInstrumentedTest {

    private lateinit var ctx: Application
    private lateinit var resolver: ContentResolver
    private val insertedIds = mutableListOf<Long>()
    private val marker = "FID_TEST_EVENT_"

    @Before
    fun setup() {
        ctx = ApplicationProvider.getApplicationContext()
        resolver = ctx.contentResolver
        assertTrue(
            "app must have READ_CALENDAR (main manifest): " +
                "adb shell pm grant de.florian500.familyinfo android.permission.READ_CALENDAR",
            ctx.checkSelfPermission("android.permission.READ_CALENDAR") == PackageManager.PERMISSION_GRANTED,
        )
        assertTrue(
            "app (debug build) must have WRITE_CALENDAR (debug manifest) for the test fixture: " +
                "adb shell pm grant de.florian500.familyinfo android.permission.WRITE_CALENDAR",
            ctx.checkSelfPermission("android.permission.WRITE_CALENDAR") == PackageManager.PERMISSION_GRANTED,
        )
    }

    @After
    fun cleanup() {
        while (insertedIds.isNotEmpty()) {
            val id = insertedIds.removeAt(0)
            resolver.delete(CalendarContract.Events.CONTENT_URI, "${CalendarContract.Events._ID} = $id", null)
        }
    }

    /**
     * Returns all calendar IDs on the device, ordered as the provider returns them.
     * The caller (insertEvent) tries each one until an insert succeeds, because on this
     * tablet the local/PC-sync calendar (row 0) is read-only and the family Google calendar
     * appears further down the list.
     */
    private fun allCalendarIds(): List<Long> {
        val c = resolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            arrayOf(CalendarContract.Calendars._ID),
            null, null, null,
        ) ?: error("no calendars")
        val out = mutableListOf<Long>()
        c.use {
            while (it.moveToNext()) out.add(it.getLong(0))
        }
        assertTrue("no calendars found", out.isNotEmpty())
        return out
    }

    private fun insertEvent(title: String, startMillis: Long, rrule: String? = null) {
        val values = ContentValues().apply {
            put(CalendarContract.Events.TITLE, title)
            put(CalendarContract.Events.DTSTART, startMillis)
            // AOSP docs mark DURATION as read-only (computed from DTEND − DTSTART); on this
            // vendor the provider additionally expects an ISO-8601 string (PT1H) and rejects
            // a millisecond Long, so we set DTEND explicitly and omit DURATION.
            put(CalendarContract.Events.DTEND, startMillis + 3_600_000L)
            put(CalendarContract.Events.EVENT_TIMEZONE, "Europe/Berlin")
            rrule?.let { put(CalendarContract.Events.RRULE, it) }
        }
        var lastFailure: String? = null
        for (calId in allCalendarIds()) {
            val v = ContentValues(values).apply { put(CalendarContract.Events.CALENDAR_ID, calId) }
            val result = runCatching { resolver.insert(CalendarContract.Events.CONTENT_URI, v) }
            if (result.isSuccess && result.getOrNull() != null) {
                // Found a writable calendar — look up the inserted event ID and record it.
                val c = resolver.query(
                    CalendarContract.Events.CONTENT_URI,
                    arrayOf(CalendarContract.Events._ID),
                    "${CalendarContract.Events.TITLE} = ?", arrayOf(title), null,
                ) ?: error("insert query returned null for $title")
                c.use {
                    assertTrue("insert lookup failed for $title", it.moveToFirst())
                    insertedIds.add(it.getLong(0))
                }
                return
            }
            lastFailure = result.exceptionOrNull()?.let { "insert on cal $calId threw ${it::class.simpleName}: ${it.message}" }
                ?: "insert on cal $calId returned null"
        }
        error("insert failed on all ${allCalendarIds().size} calendars; last: $lastFailure — " +
            "ensure the tablet has a writable (synced) calendar")
    }

    private suspend fun waitUntil(repo: CalendarRepository, timeoutMs: Long = 10_000, condition: (Map<EventDay, List<CalendarEvent>>) -> Boolean): Boolean {
        var waited = 0L
        while (waited < timeoutMs) {
            if (condition(repo.events.first())) return true
            delay(200)
            waited += 200
        }
        return condition(repo.events.first())
    }

    @Test
    fun sees_recurring_occurrences_of_an_event_that_started_in_the_past(): Unit = runBlocking {
        val repo = CalendarRepository(ctx, CoroutineScope(SupervisorJob() + Dispatchers.IO))
        val now = ZonedDateTime.now()
        // DTSTART two weeks ago: the Events row's DTEND is that first occurrence, so a
        // window query on Events would miss today's repetition entirely.
        val firstStart = now.plusHours(2).minusDays(14).toInstant().toEpochMilli()
        insertEvent("${marker}_daily", firstStart, "FREQ=DAILY;COUNT=30")

        assertTrue(
            "daily recurring event must show today's occurrence",
            waitUntil(repo) { it.getValue(EventDay.TODAY).any { e -> e.title == "${marker}_daily" } },
        )
        val map = repo.events.first()
        assertTrue(map.getValue(EventDay.TOMORROW).any { it.title == "${marker}_daily" })
        assertTrue(
            "occurrence must carry today's date",
            map.getValue(EventDay.TODAY).filter { it.title == "${marker}_daily" }
                .all { java.time.Instant.ofEpochMilli(it.startMillis).atZone(now.zone).toLocalDate() == now.toLocalDate() },
        )
    }

    @Test
    fun sees_today_tomorrow_and_refreshes_on_delete(): Unit = runBlocking {
        val repo = CalendarRepository(ctx, CoroutineScope(SupervisorJob() + Dispatchers.IO))
        val now = ZonedDateTime.now()
        // Two hours ahead: ended events are hidden from "today", so a morning fixture
        // would fail when the test runs in the evening.
        val today = now.plusHours(2).toInstant().toEpochMilli()
        val tomorrow = now.toLocalDate().plusDays(1).atTime(9, 0).atZone(now.zone).toInstant().toEpochMilli()
        val nextWeek = now.toLocalDate().plusDays(7).atTime(9, 0).atZone(now.zone).toInstant().toEpochMilli()

        insertEvent("${marker}_today", today)
        insertEvent("${marker}_tomorrow", tomorrow)
        insertEvent("${marker}_nextweek", nextWeek)

        assertTrue(waitUntil(repo) { it.getValue(EventDay.TODAY).any { e -> e.title == "${marker}_today" } })
        val map = repo.events.first()
        assertTrue(map.getValue(EventDay.TODAY).any { it.title == "${marker}_today" })
        assertTrue(map.getValue(EventDay.TOMORROW).any { it.title == "${marker}_tomorrow" })
        assertTrue(map.values.flatten().none { it.title == "${marker}_nextweek" })

        val tomorrowId = insertedIds[1]
        resolver.delete(CalendarContract.Events.CONTENT_URI, "${CalendarContract.Events._ID} = $tomorrowId", null)
        insertedIds.removeAt(1)
        assertTrue(waitUntil(repo) { it.getValue(EventDay.TOMORROW).none { e -> e.title.startsWith(marker) } })
    }
}