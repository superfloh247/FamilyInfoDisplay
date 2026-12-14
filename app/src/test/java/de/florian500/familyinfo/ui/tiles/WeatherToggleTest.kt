package de.florian500.familyinfo.ui.tiles

import de.florian500.familyinfo.data.DayForecast
import de.florian500.familyinfo.data.OpenMeteoClient
import de.florian500.familyinfo.data.WeatherMode
import de.florian500.familyinfo.data.WeatherSnapshot
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class WeatherToggleTest {
    private val snapshot = WeatherSnapshot(
        fetchedAtMillis = 0L,
        currentTemp = 8.0,
        today = DayForecast(5.0, 12.0, 40),
        tomorrow = DayForecast(-2.0, 14.0, 70),
    )

    private fun controllerWithData(): WeatherController {
        val controller = WeatherController(OpenMeteoClient { "" })
        controller._state.value = WeatherState.Data(snapshot, WeatherMode.TODAY)
        return controller
    }

    @Test fun toggle_flips_mode_and_updates_state() = runTest {
        val controller = controllerWithData()
        controller.toggleMode()
        val st = controller.state.value as WeatherState.Data
        assertEquals(WeatherMode.TOMORROW, st.mode)
        controller.toggleMode()
        assertEquals(WeatherMode.TODAY, (controller.state.value as WeatherState.Data).mode)
    }
}
