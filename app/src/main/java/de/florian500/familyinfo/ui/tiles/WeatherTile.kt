package de.florian500.familyinfo.ui.tiles

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.florian500.familyinfo.data.WeatherController
import de.florian500.familyinfo.data.WeatherMode
import de.florian500.familyinfo.data.WeatherSnapshot
import de.florian500.familyinfo.data.WeatherState
import de.florian500.familyinfo.ui.theme.TextPrimary
import de.florian500.familyinfo.ui.theme.TextSecondary

class WeatherTile(val controller: WeatherController) : FamilyTile {
    override val id: String = "weather"
    override val title: String = "Wetter"
    override val defaultVisible: Boolean = true

    @Composable
    override fun render() {
        val s = controller.state.collectAsStateWithLifecycle().value
        val panelTitle = when (val st = s) {
            is WeatherState.Data -> "$title · " + if (st.mode == WeatherMode.TODAY) "Heute" else "Morgen"
            else -> title
        }
        Panel(
            modifier = Modifier.fillMaxWidth(),
            title = panelTitle,
            trailing = if (s is WeatherState.Data && s.toggleVisible) {
                {
                    Text(
                        text = "🔄",
                        color = TextSecondary,
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.clickable(onClick = controller::toggleMode),
                    )
                }
            } else {
                null
            },
        ) {
            when (val st = s) {
                is WeatherState.NoLocation -> CenteredStatus("Standort in den Einstellungen festlegen")
                is WeatherState.Loading -> CenteredStatus("Wird geladen …")
                is WeatherState.Failed -> CenteredStatus("Wetter nicht geladen")
                is WeatherState.Data -> WeatherContent(st.snapshot, st.mode)
            }
        }
    }
}

@Composable
private fun CenteredStatus(text: String) {
    Text(
        text = text,
        color = TextSecondary,
        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun WeatherContent(snapshot: WeatherSnapshot, mode: WeatherMode) {
    val day = if (mode == WeatherMode.TODAY) snapshot.today else snapshot.tomorrow
    // Icon comes from the hours shown in the chart below: the hour with the most precipitation
    // (all zero -> the first hour, i.e. the current sky condition).
    val icon = weatherEmoji(snapshot.nextHours.maxByOrNull { it.precip }?.code ?: 0)
    val heroStyle = MaterialTheme.typography.displayLarge.copy(fontSize = 90.sp)
    Column(
        modifier = Modifier.fillMaxWidth().padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(icon, style = heroStyle)
            if (mode == WeatherMode.TODAY) {
                Text(
                    text = "${snapshot.currentTemp.toInt()} °C",
                    color = tempColor(snapshot.currentTemp),
                    style = heroStyle,
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${day.tMin.toInt()} °C", color = tempColor(day.tMin), style = heroStyle)
                    Text(" / ", color = TextPrimary, style = heroStyle)
                    Text("${day.tMax.toInt()} °C", color = tempColor(day.tMax), style = heroStyle)
                }
            }
        }
        ForecastChart(snapshot.nextHours, Modifier.fillMaxWidth().height(220.dp))
    }
}
