package de.florian500.familyinfo.ui.tiles

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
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
import java.time.ZonedDateTime

sealed interface WeatherState {
    data object NoLocation : WeatherState
    data object Loading : WeatherState
    data class Data(val snapshot: WeatherSnapshot, val mode: WeatherMode) : WeatherState
}

/** Owns the fetch loop (launch + every 15 min). Failure keeps the stale snapshot (Review Focus #2). */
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
                    last
                }
                last = snapshot
                if (snapshot != null) {
                    _state.value = WeatherState.Data(snapshot, weatherMode(ZonedDateTime.now().hour))
                }
                delay(15 * 60_000)
            }
        }
    }
}

class WeatherTile(val controller: WeatherController) : FamilyTile {
    override val id: String = "weather"
    override val title: String = "Wetter"
    override val defaultVisible: Boolean = true

    @Composable
    override fun render() {
        val s = controller.state.collectAsState().value
        Panel(modifier = Modifier.fillMaxSize(), title = title) {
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
                is WeatherState.Data -> WeatherContent(st.snapshot, st.mode)
            }
        }
    }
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
        day.rainChance >= 50 -> "☔"
        day.rainChance >= 20 -> "☁"
        else -> "☀"
    }
    Column(
        modifier = Modifier.fillMaxSize().padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(icon, style = MaterialTheme.typography.headlineSmall)
            Text(
                text = if (mode == WeatherMode.TODAY) "Heute" else "Morgen",
                color = TextSecondary,
                style = MaterialTheme.typography.titleSmall,
            )
        }
        Text(
            text = if (mode == WeatherMode.TODAY) {
                "${snapshot.currentTemp.toInt()} °C"
            } else {
                "${day.tMin.toInt()} °C / ${day.tMax.toInt()} °C"
            },
            color = statusColor,
            style = MaterialTheme.typography.displayLarge,
        )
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
