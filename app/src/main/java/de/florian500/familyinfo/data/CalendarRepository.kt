package de.florian500.familyinfo.data

import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.provider.CalendarContract
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Calendar reader bound to the caller's [scope] (the activity's lifecycleScope in production), so the
 * periodic loop dies with the activity. Queries are permission-guarded and never throw: a failed or
 * unpermitted query keeps the last events (stale data beats an empty tile).
 */
class CalendarRepository(private val context: Context, private val scope: CoroutineScope) {

    private val _events = MutableStateFlow(
        mapOf(
            EventDay.TODAY to emptyList<CalendarEvent>(),
            EventDay.TOMORROW to emptyList<CalendarEvent>(),
        ),
    )
    val events: StateFlow<Map<EventDay, List<CalendarEvent>>> = _events

    private val _permission = MutableStateFlow(hasPermission())
    val permission: StateFlow<Boolean> = _permission

    private val observer = object : ContentObserver(Handler(context.mainLooper)) {
        override fun onChange(selfChange: Boolean) {
            refresh()
        }
    }

    private var observerRegistered = false

    init {
        refresh()
        // Re-queries every 15 min: picks up cloud-synced events and midnight day rollovers.
        scope.launch {
            while (true) {
                delay(15 * 60_000L)
                refresh()
            }
        }
    }

    /** Update permission, register the observer once it is granted (only ever once), and re-query. */
    fun refresh() {
        val granted = hasPermission()
        _permission.value = granted
        if (granted && !observerRegistered) {
            // registerContentObserver throws SecurityException without READ_CALENDAR, hence the guard.
            observerRegistered = true
            context.contentResolver.registerContentObserver(
                CalendarContract.Events.CONTENT_URI, true, observer,
            )
        }
        scope.launch {
            val result = withContext(Dispatchers.IO) { queryEvents() }
            if (result != null) _events.value = result
        }
    }

    private fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.READ_CALENDAR,
        ) == PackageManager.PERMISSION_GRANTED

    private fun queryEvents(): Map<EventDay, List<CalendarEvent>>? {
        if (!hasPermission()) return null
        return try {
            queryWindow()
        } catch (e: Exception) {
            // A provider mid-sync can throw on a cursor; keep the last events instead of crashing.
            Log.e("Calendar", "query failed", e)
            null
        }
    }

    private fun queryWindow(): Map<EventDay, List<CalendarEvent>> {
        val now = ZonedDateTime.now()
        val (first, second) = dayRangeMillis(now)
        val tomorrowStart = now.toLocalDate().plusDays(1)
            .atStartOfDay(now.zone).toInstant().toEpochMilli()
        val dayAfterStart = now.toLocalDate().plusDays(2)
            .atStartOfDay(now.zone).toInstant().toEpochMilli()
        val windowStartDay = now.toLocalDate()
        val windowEndExclusive = Instant.ofEpochMilli(second).atZone(now.zone).toLocalDate()
        val out = mutableMapOf(
            EventDay.TODAY to mutableListOf<CalendarEvent>(),
            EventDay.TOMORROW to mutableListOf<CalendarEvent>(),
            EventDay.DAY_AFTER_TOMORROW to mutableListOf<CalendarEvent>(),
        )
        // Instances, not Events: the Events table holds only the first occurrence of a
        // recurring event (RRULE), so its DTEND is that occurrence's end and later
        // repetitions never match the window. Instances materializes every occurrence.
        // shortcut: range padded by 30 days each side — the provider returns only instances
        // inside the range, so multi-day events crossing the window need the padding.
        // expandToDays clips the result back to the display window.
        CalendarContract.Instances.query(
            context.contentResolver,
            // BEGIN/END are the instance's own occurrence times; Events.DTSTART/DTEND on
            // this cursor would return the event's first occurrence.
            arrayOf(CalendarContract.Events.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.END, CalendarContract.Events.ALL_DAY, CalendarContract.Events.EVENT_LOCATION),
            first - 30 * 24 * 60 * 60_000L,
            second + 30 * 24 * 60 * 60_000L,
        )?.use { c ->
            val titleIdx = c.getColumnIndexOrThrow(CalendarContract.Events.TITLE)
            val startIdx = c.getColumnIndexOrThrow(CalendarContract.Instances.BEGIN)
            val endIdx = c.getColumnIndexOrThrow(CalendarContract.Instances.END)
            val allDayIdx = c.getColumnIndexOrThrow(CalendarContract.Events.ALL_DAY)
            val locationIdx = c.getColumnIndexOrThrow(CalendarContract.Events.EVENT_LOCATION)
            while (c.moveToNext()) {
                val title = c.getString(titleIdx) ?: "(keine Bezeichnung)"
                val start = c.getLong(startIdx)
                val end = c.getLong(endIdx)
                val allDay = c.getInt(allDayIdx) != 0
                val location = c.getString(locationIdx)?.takeIf { it.isNotBlank() }
                // Multi-day events produce one entry per day they span.
                expandToDays(title, start, end, allDay, now.zone, windowStartDay, windowEndExclusive, location).forEach { e ->
                    val day = when {
                        e.startMillis < tomorrowStart -> EventDay.TODAY
                        e.startMillis < dayAfterStart -> EventDay.TOMORROW
                        else -> EventDay.DAY_AFTER_TOMORROW
                    }
                    out.getValue(day).add(e)
                }
            }
        }
        // Hide today's events that already ended (end before now).
        val nowMillis = now.toInstant().toEpochMilli()
        out.getValue(EventDay.TODAY).removeAll { it.endMillis <= nowMillis }
        out.getValue(EventDay.TODAY).sortBy { it.startMillis }
        out.getValue(EventDay.TOMORROW).sortBy { it.startMillis }
        out.getValue(EventDay.DAY_AFTER_TOMORROW).sortBy { it.startMillis }
        return out
    }

    companion object {
        fun dayRangeMillis(now: ZonedDateTime): Pair<Long, Long> {
            val todayStart = now.toLocalDate().atStartOfDay(now.zone).toInstant().toEpochMilli()
            val dayAfterStart = now.toLocalDate().plusDays(3)
                .atStartOfDay(now.zone).toInstant().toEpochMilli()
            return todayStart to dayAfterStart
        }

        /**
         * One entry per calendar day the event spans (DTSTART inclusive, DTEND inclusive for
         * timed events, exclusive for all-day per RFC 5545), clipped to the display window.
         * The event's time-of-day is kept on every day it appears.
         */
        fun expandToDays(
            title: String,
            start: Long,
            end: Long,
            allDay: Boolean,
            zone: ZoneId,
            windowStartDay: LocalDate,
            windowEndExclusive: LocalDate,
            location: String? = null,
        ): List<CalendarEvent> {
            val startDay = Instant.ofEpochMilli(start).atZone(zone).toLocalDate()
            val endDay = when {
                end <= start -> startDay
                allDay -> Instant.ofEpochMilli(end).atZone(zone).toLocalDate().minusDays(1).coerceAtLeast(startDay)
                else -> Instant.ofEpochMilli(end).atZone(zone).toLocalDate()
            }
            val timeOffset = start - startDay.atStartOfDay(zone).toInstant().toEpochMilli()
            val result = mutableListOf<CalendarEvent>()
            var day = startDay
            while (!day.isAfter(endDay)) {
                if (!day.isBefore(windowStartDay) && day.isBefore(windowEndExclusive)) {
                    val dayStart = day.atStartOfDay(zone).toInstant().toEpochMilli()
                    // Per-day end: the event's end clipped to the end of this day.
                    val dayEnd = if (end <= dayStart) dayStart + 1 else minOf(end, dayStart + 24 * 60 * 60_000L)
                    result.add(CalendarEvent(title, dayStart + timeOffset, allDay, dayEnd, location))
                }
                day = day.plusDays(1)
            }
            return result
        }
    }
}
