package de.florian500.familyinfo.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZonedDateTime

class RefreshScheduleTest {
    private val slots = intArrayOf(5, 20, 35, 50)

    private fun at(minute: Int, second: Int = 0): ZonedDateTime =
        ZonedDateTime.of(2026, 5, 12, 10, minute, second, 0, java.time.ZoneOffset.UTC)

    @Test fun before_slot_waits_until_it() = assertEquals(30_000L, millisUntilSlot(at(4, 30), slots))
    @Test fun exactly_on_slot_waits_full_interval() = assertEquals(15 * 60_000L, millisUntilSlot(at(5, 0), slots))
    @Test fun just_after_slot_waits_next() = assertEquals(899_000L, millisUntilSlot(at(5, 1), slots))
    @Test fun after_last_slot_rolls_to_next_hour() = assertEquals(890_000L, millisUntilSlot(at(50, 10), slots))
    @Test fun on_last_slot_rolls_to_next_hour_slot() = assertEquals(15 * 60_000L, millisUntilSlot(at(50, 0), slots))

    @Test fun single_slot_rolls_to_next_hour() = assertEquals(55 * 60_000L, millisUntilSlot(at(10), intArrayOf(5)))
}
