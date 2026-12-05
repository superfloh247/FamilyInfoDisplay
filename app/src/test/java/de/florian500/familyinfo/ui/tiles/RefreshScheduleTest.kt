package de.florian500.familyinfo.ui.tiles

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZonedDateTime

class RefreshScheduleTest {
    private fun at(minute: Int, second: Int = 0): ZonedDateTime =
        ZonedDateTime.of(2026, 5, 12, 10, minute, second, 0, java.time.ZoneOffset.UTC)

    @Test fun before_slot_waits_until_it() = assertEquals(30_000L, millisUntilNextRefresh(at(4, 30)))
    @Test fun exactly_on_slot_waits_full_interval() = assertEquals(15 * 60_000L, millisUntilNextRefresh(at(5, 0)))
    @Test fun just_after_slot_waits_next() = assertEquals(899_000L, millisUntilNextRefresh(at(5, 1)))
    @Test fun after_last_slot_rolls_to_next_hour() = assertEquals(890_000L, millisUntilNextRefresh(at(50, 10)))
    @Test fun on_last_slot_rolls_to_next_hour_slot() = assertEquals(15 * 60_000L, millisUntilNextRefresh(at(50, 0)))
}