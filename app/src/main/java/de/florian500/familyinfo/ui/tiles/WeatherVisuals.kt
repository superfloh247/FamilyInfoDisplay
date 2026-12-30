package de.florian500.familyinfo.ui.tiles

import androidx.compose.ui.graphics.Color
import de.florian500.familyinfo.ui.theme.Alert
import de.florian500.familyinfo.ui.theme.Ok
import de.florian500.familyinfo.ui.theme.TempCold
import de.florian500.familyinfo.ui.theme.TempMild
import de.florian500.familyinfo.ui.theme.Warn

/** Same WMO weather_code → icon rules as Segelwetter (`WMO_WEATHER_ICONS` in api.js). */
internal fun weatherEmoji(code: Int): String = when (code) {
    0 -> "☀️"
    1 -> "🌤️"
    2 -> "⛅"
    3 -> "☁️"
    45 -> "🌫️"
    48 -> "🌁"
    51 -> "💧"
    53 -> "💦"
    55 -> "🌦️"
    56 -> "💧❄️"
    57 -> "💦❄️"
    61 -> "🌦️"
    63 -> "🌧️"
    65 -> "☔️"
    66 -> "🌧️❄️"
    67 -> "🧊"
    71 -> "🌨️"
    73 -> "❄️"
    75 -> "❄️❄️"
    77 -> "🌨️"
    80 -> "🌦️"
    81 -> "🌧️"
    82 -> "☔️"
    85 -> "🌨️"
    86 -> "🌨️❄️"
    95 -> "⛈️"
    96 -> "⚡"
    99 -> "🧊"
    else -> "❓"
}

/** Temperature color stops (band centers of the old discrete bands), linearly interpolated between them. */
private val TEMP_STOPS = listOf(
    0.0 to TempCold,
    9.5 to Ok,
    18.0 to TempMild,
    26.0 to Warn,
    34.0 to Alert,
)

internal fun tempColor(t: Double): Color {
    if (t <= TEMP_STOPS.first().first) return TEMP_STOPS.first().second
    if (t >= TEMP_STOPS.last().first) return TEMP_STOPS.last().second
    for (i in 0 until TEMP_STOPS.size - 1) {
        val (t0, c0) = TEMP_STOPS[i]
        val (t1, c1) = TEMP_STOPS[i + 1]
        if (t <= t1) {
            val f = ((t - t0) / (t1 - t0)).toFloat()
            return Color(
                c0.red + (c1.red - c0.red) * f,
                c0.green + (c1.green - c0.green) * f,
                c0.blue + (c1.blue - c0.blue) * f,
                c0.alpha + (c1.alpha - c0.alpha) * f,
            )
        }
    }
    return TEMP_STOPS.last().second
}
