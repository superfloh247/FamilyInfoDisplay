package de.florian500.familyinfo.data

import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class PollerTest {
    @Test fun fetches_immediately_then_on_interval() = runTest {
        var calls = 0
        val p = Poller(0, { 1_000L }, { ++calls }, { _, cur -> cur })
        p.start(backgroundScope)
        advanceTimeBy(1L); assertEquals(1, p.value.value)
        advanceTimeBy(1_000L); assertEquals(2, p.value.value)
        advanceTimeBy(1_000L); assertEquals(3, p.value.value)
    }

    @Test fun error_keeps_last_value() = runTest {
        val p = Poller("ok", { 1_000L }, { throw RuntimeException("boom") }, { _, cur -> cur })
        p.start(backgroundScope)
        advanceTimeBy(1L)
        assertEquals("ok", p.value.value)
    }

    @Test fun error_can_replace_value_with_a_hidden_state() = runTest {
        val p = Poller<String?>(null, { 1_000L }, { throw RuntimeException("boom") }, { _, _ -> null })
        p.start(backgroundScope)
        advanceTimeBy(1L)
        assertEquals(null, p.value.value)
    }

    @Test fun start_cancels_the_previous_loop() = runTest {
        var calls = 0
        val p = Poller(0, { 1_000L }, { ++calls }, { _, cur -> cur })
        p.start(backgroundScope)
        p.start(backgroundScope)
        advanceTimeBy(2_000L)
        assertEquals(2, calls) // one loop: the cancelled loop never fetched, so 2 ticks = 2 fetches; two loops would fetch 4
    }

    @Test fun refresh_fetches_once_outside_the_loop() = runTest {
        var calls = 0
        val p = Poller(0, { 1_000L }, { ++calls }, { _, cur -> cur })
        p.refresh(backgroundScope)
        advanceTimeBy(1L)
        assertEquals(1, p.value.value)
        advanceTimeBy(5_000L)
        assertEquals(1, p.value.value) // no loop started
    }

    @Test fun set_seeds_the_state() = runTest {
        val p = Poller<String?>(null, { 1_000L }, { "fetched" }, { _, cur -> cur })
        p.set("seeded")
        assertEquals("seeded", p.value.value)
    }
}
