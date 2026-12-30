package de.florian500.familyinfo.data

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class BambuClientTest {

    private val device = "bambulab.0.01S00C341100322"
    private val ids = listOf(
        "$device.gcode_state",
        "$device.mc_percent",
        "$device.mc_remaining_time",
    )

    private fun bulk(state: String, progress: Int?, remaining: String?) = """
        [
          {"id": "${ids[0]}", "val": "$state"},
          {"id": "${ids[1]}", "val": ${progress ?: "null"}},
          {"id": "${ids[2]}", "val": ${remaining?.let { "\"$it\"" } ?: "null"}}
        ]
    """.trimIndent()

    @Test
    fun requests_all_states_and_maps_running_print() = runTest {
        var requested: String? = null
        val client = BambuClient("http://maxi:8087") { url -> requested = url; bulk("RUNNING", 42, "47:41") }
        val status = client.status(device)
        assertEquals("http://maxi:8087/getBulk/${ids.joinToString(",")}/", requested)
        assertEquals(DeviceStatus(running = true, progress = 42, remainingSeconds = 47 * 3600 + 41 * 60, phaseIcon = null), status)
    }

    @Test
    fun idle_and_finished_are_not_running() = runTest {
        val client = BambuClient("http://maxi:8087") { bulk("IDLE", 0, "0:00") }
        assertEquals(false, client.status(device).running)
        val finished = BambuClient("http://maxi:8087") { bulk("FINISH", 100, "0:00") }
        assertEquals(false, finished.status(device).running)
    }

    @Test
    fun pause_counts_as_running() = runTest {
        val client = BambuClient("http://maxi:8087") { bulk("PAUSE", 10, "1:05") }
        assertEquals(true, client.status(device).running)
    }

    @Test
    fun missing_values_degrade_to_zero() = runTest {
        val client = BambuClient("http://maxi:8087") { bulk("RUNNING", null, null) }
        assertEquals(DeviceStatus(running = true, progress = 0, remainingSeconds = 0, phaseIcon = null), client.status(device))
    }

    @Test
    fun remaining_time_parses_hours_minutes_and_plain_minutes() {
        assertEquals(47 * 3600 + 41 * 60, parseRemainingTime("47:41"))
        assertEquals(5 * 60, parseRemainingTime("5"))
        assertEquals(0, parseRemainingTime("garbage"))
        assertEquals(0, parseRemainingTime(""))
    }
}
