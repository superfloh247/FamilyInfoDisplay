package de.florian500.familyinfo.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class CalendarRangeTest {

    @Test
    fun range_is_today_midnight_to_three_days_later_midnight() {
        val now = ZonedDateTime.of(2026, 11, 21, 10, 0, 0, 0, ZoneId.of("Europe/Berlin"))
        val (first, second) = CalendarRepository.dayRangeMillis(now)
        val todayStart = ZonedDateTime.of(2026, 11, 21, 0, 0, 0, 0, ZoneId.of("Europe/Berlin")).toInstant().toEpochMilli()
        val dayAfterStart = ZonedDateTime.of(2026, 11, 24, 0, 0, 0, 0, ZoneId.of("Europe/Berlin")).toInstant().toEpochMilli()
        assertEquals(todayStart, first)
        assertEquals(dayAfterStart, second)
    }

    @Test
    fun range_spans_exactly_three_days() {
        val now = ZonedDateTime.of(2026, 1, 1, 23, 59, 0, 0, ZoneId.of("Europe/Berlin"))
        val (first, second) = CalendarRepository.dayRangeMillis(now)
        assertEquals(3L, (second - first) / (24 * 60 * 60 * 1000L))
    }
}
