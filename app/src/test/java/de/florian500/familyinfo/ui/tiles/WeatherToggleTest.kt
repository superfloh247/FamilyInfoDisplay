package de.florian500.familyinfo.ui.tiles

import de.florian500.familyinfo.data.DayForecast
import de.florian500.familyinfo.data.GeoPoint
import de.florian500.familyinfo.data.OpenMeteoClient
import de.florian500.familyinfo.data.WeatherMode
import de.florian500.familyinfo.data.WeatherSnapshot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZonedDateTime
import java.time.ZoneOffset

class WeatherToggleTest {
    private val snapshot = WeatherSnapshot(
        fetchedAtMillis = 0L,
        currentTemp = 8.0,
        today = DayForecast(5.0, 12.0, 40),
        tomorrow = DayForecast(-2.0, 14.0, 70),
    )

    private val validJson = """
        {"current": {"time": "2026-12-14T10:00", "temperature_2m": 8.0},
         "daily": {"time": ["2026-12-14","2026-12-15"],
                   "temperature_2m_max": [12.0, 14.0], "temperature_2m_min": [5.0, -2.0],
                   "precipitation_probability_max": [40, 70]},
         "hourly": {"time": ["2026-12-14T10:00","2026-12-14T11:00"], "weather_code": [1, 2],
                    "temperature_2m": [8.0, 9.0], "precipitation": [0.0, 0.1]}}
    """.trimIndent()

    private fun controllerWithData(): WeatherController {
        // Fixed hour 10 so the time rule always says TODAY.
        val controller = WeatherController(OpenMeteoClient { validJson }, now = { ZonedDateTime.of(2026, 12, 14, 10, 0, 0, 0, ZoneOffset.UTC) })
        controller._state.value = WeatherState.Data(snapshot, WeatherMode.TODAY, toggleVisible = true)
        return controller
    }

    @Test fun toggle_flips_mode_and_keeps_toggle_visible_in_today_window() = runTest {
        val controller = controllerWithData()
        controller.toggleMode()
        val st = controller.state.value as WeatherState.Data
        assertEquals(WeatherMode.TOMORROW, st.mode)
        assertEquals(true, st.toggleVisible)
        controller.toggleMode()
        assertEquals(WeatherMode.TODAY, (controller.state.value as WeatherState.Data).mode)
    }

    private fun modeAndVisibility(controller: WeatherController): Pair<WeatherMode, Boolean> {
        val st = controller.state.value as WeatherState.Data
        return st.mode to st.toggleVisible
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun refresh_reapplies_time_rule() = runTest {
        var hour = 10
        val controller = WeatherController(OpenMeteoClient { validJson }, now = { ZonedDateTime.of(2026, 12, 14, hour, 5, 0, 0, ZoneOffset.UTC) })
        controller.start(backgroundScope, GeoPoint(52.4, 13.7))
        advanceTimeBy(1L) // let the fetch loop run to its first delay
        assertEquals(WeatherMode.TODAY to true, modeAndVisibility(controller))

        controller.toggleMode()
        advanceTimeBy(1L)
        assertEquals(WeatherMode.TOMORROW to true, modeAndVisibility(controller))

        // Next refresh (15 min later) is still inside the TODAY window -> back to today.
        advanceTimeBy(900_000L)
        assertEquals(WeatherMode.TODAY to true, modeAndVisibility(controller))

        hour = 20 // TOMORROW window -> mode tomorrow, toggle hidden
        advanceTimeBy(900_000L)
        assertEquals(WeatherMode.TOMORROW to false, modeAndVisibility(controller))
    }
}
