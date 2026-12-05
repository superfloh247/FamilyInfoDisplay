package de.florian500.familyinfo.ui.tiles

import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.florian500.familyinfo.data.GeoPoint
import de.florian500.familyinfo.data.OpenMeteoClient
import de.florian500.familyinfo.data.WeatherMode
import de.florian500.familyinfo.data.WeatherSnapshot
import de.florian500.familyinfo.data.weatherMode
import de.florian500.familyinfo.ui.theme.Alert
import de.florian500.familyinfo.ui.theme.Ok
import de.florian500.familyinfo.ui.theme.Warn
import de.florian500.familyinfo.ui.theme.TextPrimary
import de.florian500.familyinfo.ui.theme.TextSecondary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.ZonedDateTime

sealed interface WeatherState {
    data object NoLocation : WeatherState
    data object Loading : WeatherState
    data class Data(val snapshot: WeatherSnapshot, val mode: WeatherMode) : WeatherState
    data class Failed(val message: String) : WeatherState
}

/** Owns the fetch loop (immediate fetch, then every 15 min at :05/:20/:35/:50). Failure keeps the stale snapshot (Review Focus #2). */
class WeatherController(private val client: OpenMeteoClient) {
    private val _state = MutableStateFlow<WeatherState>(WeatherState.NoLocation)
    val state: StateFlow<WeatherState> = _state
    private var refreshJob: Job? = null

    fun start(scope: CoroutineScope, location: GeoPoint?) {
        refreshJob?.cancel()
        if (location == null) {
            _state.value = WeatherState.NoLocation
            return
        }
        refreshJob = scope.launch {
            _state.value = WeatherState.Loading
            var last: WeatherSnapshot? = null
            while (true) {
                val snapshot = try {
                    client.forecast(location.lat, location.lon)
                } catch (e: Exception) {
                    Log.e("WeatherController", "forecast failed", e)
                    // No snapshot yet -> surface the failure; otherwise keep the stale one (Review Focus #2).
                    if (last == null) _state.value = WeatherState.Failed(e.message ?: "Fehler")
                    last
                }
                last = snapshot
                if (snapshot != null) {
                    _state.value = WeatherState.Data(snapshot, weatherMode(ZonedDateTime.now().hour))
                }
                delay(millisUntilNextRefresh(ZonedDateTime.now()))
            }
        }
    }
}

/** Wall-clock refresh slots, every 15 min (matches the Segelwetter web tile). */
private val REFRESH_MINUTES = intArrayOf(5, 20, 35, 50)

/** Ms from [now] until the next :05/:20/:35/:50 slot; always > 0 (a fetch straddling a slot skips it). */
internal fun millisUntilNextRefresh(now: ZonedDateTime): Long {
    val next = REFRESH_MINUTES.firstOrNull { it > now.minute }
    val target = now.withMinute(next ?: REFRESH_MINUTES.first())
        .plusHours(if (next == null) 1 else 0)
        .withSecond(0)
        .withNano(0)
    return Duration.between(now, target).toMillis()
}

class WeatherTile(val controller: WeatherController) : FamilyTile {
    override val id: String = "weather"
    override val title: String = "Wetter"
    override val defaultVisible: Boolean = true

    @Composable
    override fun render() {
        val s = controller.state.collectAsState().value
        Panel(modifier = Modifier.fillMaxWidth(), title = title) {
            when (val st = s) {
                is WeatherState.NoLocation -> Text(
                    text = "Standort in den Einstellungen festlegen",
                    color = TextSecondary,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    textAlign = TextAlign.Center,
                )
                is WeatherState.Loading -> Text(
                    text = "Wird geladen …",
                    color = TextSecondary,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    textAlign = TextAlign.Center,
                )
                is WeatherState.Failed -> Text(
                    text = "Wetter nicht geladen",
                    color = TextSecondary,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    textAlign = TextAlign.Center,
                )
                is WeatherState.Data -> WeatherContent(st.snapshot, st.mode)
            }
        }
    }
}

/** Same WMO weather_code → icon rules as Segelwetter (`WMO_WEATHER_ICONS` in api.js). */
private fun weatherEmoji(code: Int): String = when (code) {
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

@Composable
private fun WeatherContent(snapshot: WeatherSnapshot, mode: WeatherMode) {
    val day = if (mode == WeatherMode.TODAY) snapshot.today else snapshot.tomorrow
    val statusColor = when {
        day.rainChance == 0 -> Ok
        day.rainChance < 50 -> Warn
        else -> Alert
    }
    val icon = when {
        day.rainChance >= 50 -> "☔️"
        day.rainChance >= 20 -> "☁️"
        else -> "☀️"
    }
    val iconColor = when {
        day.rainChance >= 50 -> Color(0xFF6BC5F8)
        day.rainChance >= 20 -> Color(0xFFB0BEC5)
        else -> Color(0xFFFFD60A)
    }
    val heroStyle = MaterialTheme.typography.displayLarge.copy(fontSize = 68.sp)
    Column(
        modifier = Modifier.fillMaxWidth().padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = if (mode == WeatherMode.TODAY) "Heute" else "Morgen",
            color = TextSecondary,
            style = MaterialTheme.typography.titleSmall,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(icon, color = iconColor, style = heroStyle)
            Text(
                text = if (mode == WeatherMode.TODAY) {
                    "${snapshot.currentTemp.toInt()} °C"
                } else {
                    "${day.tMin.toInt()} °C / ${day.tMax.toInt()} °C"
                },
                color = statusColor,
                style = heroStyle,
            )
        }
        if (snapshot.nextHours.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
            ) {
                snapshot.nextHours.forEach { code ->
                    Text(weatherEmoji(code), style = MaterialTheme.typography.bodyMedium.copy(fontSize = 24.sp))
                }
            }
        }
        Text(
            text = if (mode == WeatherMode.TODAY) "Höchste: ${day.tMax.toInt()} °C" else "Niedrigste: ${day.tMin.toInt()} °C",
            color = TextPrimary,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = "Regen: ${day.rainChance} %",
            color = TextSecondary,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}
