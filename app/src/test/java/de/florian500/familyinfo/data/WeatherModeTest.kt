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
}
