package de.florian500.familyinfo.data

import org.junit.Assert.assertEquals
import org.junit.Test

class WeatherModeTest {
    @Test fun hour_5_is_tomorrow() = assertEquals(WeatherMode.TOMORROW, weatherMode(5))
    @Test fun hour_6_is_today() = assertEquals(WeatherMode.TODAY, weatherMode(6))
    @Test fun hour_15_is_today() = assertEquals(WeatherMode.TODAY, weatherMode(15))
    @Test fun hour_16_is_tomorrow() = assertEquals(WeatherMode.TOMORROW, weatherMode(16))
    @Test fun hour_23_is_tomorrow() = assertEquals(WeatherMode.TOMORROW, weatherMode(23))
    @Test fun hour_0_is_tomorrow() = assertEquals(WeatherMode.TOMORROW, weatherMode(0))

    @Test fun today_window_shows_today_and_offers_toggle() {
        assertEquals(WeatherMode.TODAY to true, displayFor(10, null))
    }

    @Test fun today_window_toggle_choice_persists() {
        assertEquals(WeatherMode.TOMORROW to true, displayFor(10, WeatherMode.TOMORROW))
    }

    @Test fun tomorrow_window_wins_and_hides_toggle() {
        assertEquals(WeatherMode.TOMORROW to false, displayFor(20, null))
        assertEquals(WeatherMode.TOMORROW to false, displayFor(20, WeatherMode.TODAY))
    }
}
