package de.florian500.familyinfo.data

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZonedDateTime
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class WeatherToggleTest {
    private val validJson = """
        {"current": {"time": "2026-12-14T10:00", "temperature_2m": 8.0},
         "daily": {"time": ["2026-12-14","2026-12-15"],
                   "temperature_2m_max": [12.0, 14.0], "temperature_2m_min": [5.0, -2.0],
                   "precipitation_probability_max": [40, 70]},
         "hourly": {"time": ["2026-12-14T10:00","2026-12-14T11:00"], "weather_code": [1, 2],
                    "temperature_2m": [8.0, 9.0], "precipitation": [0.0, 0.1]}}
    """.trimIndent()

    /** Fixed hour 10 / minute 5 (a refresh slot) so the next slot is exactly 15 min later. */
    private fun controller(fetch: suspend (String) -> String = { validJson }): WeatherController =
        WeatherController(OpenMeteoClient(fetch), now = { ZonedDateTime.of(2026, 12, 14, 10, 5, 0, 0, ZoneOffset.UTC) })

    private fun modeAndVisibility(c: WeatherController): Pair<WeatherMode, Boolean> {
        val st = c.state.value as WeatherState.Data
        return st.mode to st.toggleVisible
    }

    @Test fun toggle_flips_mode_and_keeps_toggle_visible_in_today_window() = runTest {
        val c = controller()
        c.start(backgroundScope, GeoPoint(52.4, 13.7))
        advanceTimeBy(1L)
        assertEquals(WeatherMode.TODAY to true, modeAndVisibility(c))
        c.toggleMode()
        advanceTimeBy(1L)
        assertEquals(WeatherMode.TOMORROW to true, modeAndVisibility(c))
    }

    @Test fun refresh_reapplies_time_rule() = runTest {
        var hour = 10
        val c = WeatherController(OpenMeteoClient { validJson },
            now = { ZonedDateTime.of(2026, 12, 14, hour, 5, 0, 0, ZoneOffset.UTC) })
        c.start(backgroundScope, GeoPoint(52.4, 13.7))
        advanceTimeBy(1L) // let the fetch loop run to its first delay
        assertEquals(WeatherMode.TODAY to true, modeAndVisibility(c))

        c.toggleMode()
        advanceTimeBy(1L)
        assertEquals(WeatherMode.TOMORROW to true, modeAndVisibility(c))

        // Next refresh (15 min later) is still inside the TODAY window -> back to today.
        advanceTimeBy(900_000L)
        assertEquals(WeatherMode.TODAY to true, modeAndVisibility(c))

        hour = 20 // TOMORROW window -> mode tomorrow, toggle hidden
        advanceTimeBy(900_000L)
        assertEquals(WeatherMode.TOMORROW to false, modeAndVisibility(c))
    }

    @Test fun first_failure_surfaces_and_later_failure_keeps_the_stale_snapshot() = runTest {
        var fail = false
        val c = controller(fetch = { if (fail) throw RuntimeException("net") else validJson })
        c.start(backgroundScope, GeoPoint(52.4, 13.7))
        advanceTimeBy(1L)
        assertEquals(true, c.state.value is WeatherState.Data)

        fail = true
        advanceTimeBy(900_000L)
        assertEquals(true, c.state.value is WeatherState.Data) // stale kept

        val empty = controller(fetch = { throw RuntimeException("net") })
        empty.start(backgroundScope, GeoPoint(52.4, 13.7))
        advanceTimeBy(1L)
        assertEquals(true, empty.state.value is WeatherState.Failed)
    }
}
