package de.florian500.familyinfo.data

data class DayForecast(val tMin: Double, val tMax: Double, val rainChance: Int)

data class WeatherSnapshot(
    val fetchedAtMillis: Long,
    val currentTemp: Double,
    val today: DayForecast,
    val tomorrow: DayForecast,
    val nextHours: List<Int> = emptyList(),
)
