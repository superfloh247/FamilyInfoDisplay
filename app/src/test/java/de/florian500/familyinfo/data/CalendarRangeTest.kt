package de.florian500.familyinfo.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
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

    @Test
    fun multi_day_all_day_event_renders_on_every_spanned_day() {
        val zone = ZoneId.of("Europe/Berlin")
        val start = ZonedDateTime.of(2026, 11, 30, 0, 0, 0, 0, zone).toInstant().toEpochMilli()
        val end = ZonedDateTime.of(2026, 12, 2, 0, 0, 0, 0, zone).toInstant().toEpochMilli() // DTEND exclusive
        val events = CalendarRepository.expandToDays("Urlaub", start, end, true, zone, LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 3))
        assertEquals(2, events.size)
        assertEquals(LocalDate.of(2026, 11, 30), Instant.ofEpochMilli(events[0].startMillis).atZone(zone).toLocalDate())
        assertEquals(LocalDate.of(2026, 12, 1), Instant.ofEpochMilli(events[1].startMillis).atZone(zone).toLocalDate())
        assertTrue(events.all { it.allDay })
    }

    @Test
    fun location_is_carried_through_expanded_days() {
        val zone = ZoneId.of("Europe/Berlin")
        val start = ZonedDateTime.of(2026, 11, 30, 9, 0, 0, 0, zone).toInstant().toEpochMilli()
        val events = CalendarRepository.expandToDays("Training", start, start + 3600_000, false, zone, LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 3), "Sporthalle")
        assertEquals("Sporthalle", events.single().location)
    }

    @Test
    fun single_day_all_day_event_with_dtend_equal_dtstart_still_renders() {
        val zone = ZoneId.of("Europe/Berlin")
        val start = ZonedDateTime.of(2026, 11, 30, 0, 0, 0, 0, zone).toInstant().toEpochMilli()
        val events = CalendarRepository.expandToDays("Feiertag", start, start, true, zone, LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 3))
        assertEquals(1, events.size)
        assertTrue(events.single().allDay)
    }

    @Test
    fun timed_event_spanning_midnight_renders_on_both_days_with_time() {
        val zone = ZoneId.of("Europe/Berlin")
        val start = ZonedDateTime.of(2026, 11, 30, 15, 30, 0, 0, zone).toInstant().toEpochMilli()
        val end = ZonedDateTime.of(2026, 12, 1, 9, 0, 0, 0, zone).toInstant().toEpochMilli()
        val events = CalendarRepository.expandToDays("Schicht", start, end, false, zone, LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 3))
        assertEquals(2, events.size)
        events.forEach {
            assertEquals(LocalTime.of(15, 30), Instant.ofEpochMilli(it.startMillis).atZone(zone).toLocalTime())
        }
    }

    @Test
    fun expansion_is_clipped_to_the_display_window() {
        val zone = ZoneId.of("Europe/Berlin")
        val start = ZonedDateTime.of(2026, 11, 28, 0, 0, 0, 0, zone).toInstant().toEpochMilli()
        val end = ZonedDateTime.of(2026, 12, 5, 0, 0, 0, 0, zone).toInstant().toEpochMilli()
        val events = CalendarRepository.expandToDays("Lange Reise", start, end, true, zone, LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 3))
        assertEquals(3, events.size)
    }

    @Test
    fun per_day_end_is_clipped_to_end_of_that_day() {
        val zone = ZoneId.of("Europe/Berlin")
        val start = ZonedDateTime.of(2026, 11, 30, 15, 30, 0, 0, zone).toInstant().toEpochMilli()
        val end = ZonedDateTime.of(2026, 12, 1, 9, 0, 0, 0, zone).toInstant().toEpochMilli()
        val events = CalendarRepository.expandToDays("Schicht", start, end, false, zone, LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 3))
        val day1End = ZonedDateTime.of(2026, 12, 1, 0, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(day1End, events[0].endMillis)
        assertEquals(end, events[1].endMillis)
    }
}
