package de.florian500.familyinfo.data

enum class WeatherMode { TODAY, TOMORROW }

/** 06:00–15:59 → TODAY, 16:00–05:59 → TOMORROW (spec §7.2). */
fun weatherMode(hour: Int): WeatherMode =
    if (hour in 6..15) WeatherMode.TODAY else WeatherMode.TOMORROW

/** Manual toggle wins over the time-based mode. */
fun effectiveMode(override: WeatherMode?, hour: Int): WeatherMode = override ?: weatherMode(hour)
