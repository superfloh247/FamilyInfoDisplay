package de.florian500.familyinfo.data

import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZonedDateTime

class CalendarRepository(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _events = MutableStateFlow(
        mapOf(
            EventDay.TODAY to emptyList<CalendarEvent>(),
            EventDay.TOMORROW to emptyList<CalendarEvent>(),
        ),
    )

    private val observer = object : ContentObserver(Handler(context.mainLooper)) {
        override fun onChange(selfChange: Boolean) {
            refresh()
        }
    }

    init {
        if (hasPermission()) registerObserver()
        refresh()
        startPeriodicRefresh()
    }

    /** Re-queries every 15 min: picks up cloud-synced events and midnight day rollovers. No-op without permission. */
    private fun startPeriodicRefresh() {
        scope.launch {
            while (true) {
                delay(15 * 60_000L)
                val result = queryEvents()
                if (result != null) _events.value = result
            }
        }
    }

    /**
     * Register the content observer. Requires READ_CALENDAR (or WRITE_CALENDAR) —
     * [ContentResolver.registerContentObserver] throws SecurityException on a calendar
     * URI without it. Call again after the user grants permission (no-op if already
     * registered). The [refresh] path stays safe without permission (queryEvents guards).
     */
    fun startObserving() {
        if (!observerRegistered && hasPermission()) registerObserver()
    }

    private var observerRegistered = false

    private fun registerObserver() {
        context.contentResolver.registerContentObserver(
            CalendarContract.Events.CONTENT_URI, true, observer,
        )
        observerRegistered = true
    }

    fun events(): StateFlow<Map<EventDay, List<CalendarEvent>>> = _events

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.READ_CALENDAR,
        ) == PackageManager.PERMISSION_GRANTED

    fun refresh() {
        scope.launch {
            val result = withContext(Dispatchers.IO) { queryEvents() }
            if (result != null) _events.value = result
        }
    }

    private fun queryEvents(): Map<EventDay, List<CalendarEvent>>? {
        if (!hasPermission()) return null
        val now = ZonedDateTime.now()
        val (first, second) = dayRangeMillis(now)
        val tomorrowStart = now.toLocalDate().plusDays(1)
            .atStartOfDay(now.zone).toInstant().toEpochMilli()
        val dayAfterStart = now.toLocalDate().plusDays(2)
            .atStartOfDay(now.zone).toInstant().toEpochMilli()
        val out = mutableMapOf(
            EventDay.TODAY to mutableListOf<CalendarEvent>(),
            EventDay.TOMORROW to mutableListOf<CalendarEvent>(),
            EventDay.DAY_AFTER_TOMORROW to mutableListOf<CalendarEvent>(),
        )
        context.contentResolver.query(
            CalendarContract.Events.CONTENT_URI,
            arrayOf(CalendarContract.Events.TITLE, CalendarContract.Events.DTSTART, CalendarContract.Events.ALL_DAY),
            "${CalendarContract.Events.DTSTART} >= $first AND ${CalendarContract.Events.DTSTART} < $second",
            null,
            "${CalendarContract.Events.DTSTART} ASC",
        )?.use { c ->
            val titleIdx = c.getColumnIndexOrThrow(CalendarContract.Events.TITLE)
            val startIdx = c.getColumnIndexOrThrow(CalendarContract.Events.DTSTART)
            val allDayIdx = c.getColumnIndexOrThrow(CalendarContract.Events.ALL_DAY)
            while (c.moveToNext()) {
                val title = c.getString(titleIdx) ?: "(keine Bezeichnung)"
                val start = c.getLong(startIdx)
                val allDay = c.getInt(allDayIdx) != 0
                val day = when {
                    start < tomorrowStart -> EventDay.TODAY
                    start < dayAfterStart -> EventDay.TOMORROW
                    else -> EventDay.DAY_AFTER_TOMORROW
                }
                out.getValue(day).add(CalendarEvent(title, start, allDay))
            }
        }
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
    }
}
