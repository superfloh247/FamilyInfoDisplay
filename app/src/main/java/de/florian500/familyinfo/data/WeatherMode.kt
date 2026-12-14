package de.florian500.familyinfo.data

enum class WeatherMode { TODAY, TOMORROW }

/** 06:00–15:59 → TODAY, 16:00–05:59 → TOMORROW (spec §7.2). */
fun weatherMode(hour: Int): WeatherMode =
    if (hour in 6..15) WeatherMode.TODAY else WeatherMode.TOMORROW

/**
 * Displayed mode + toggle visibility for [hour]: when the time rule says TOMORROW it wins and the
 * toggle is hidden; while it says TODAY the manual [override] decides what is shown.
 */
fun displayFor(hour: Int, override: WeatherMode?): Pair<WeatherMode, Boolean> =
    if (weatherMode(hour) == WeatherMode.TOMORROW) WeatherMode.TOMORROW to false
    else (override ?: WeatherMode.TODAY) to true
