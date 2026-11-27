package de.florian500.familyinfo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.florian500.familyinfo.ui.tiles.FamilyTile
import de.florian500.familyinfo.ui.tiles.visibleTiles
import de.florian500.familyinfo.ui.theme.AppBackground
import de.florian500.familyinfo.ui.theme.TextSecondary

/**
 * Fixed two-column layout (spec §7.1).
 * col 1: weather (top, 34% weight) + calendar (fills rest, content scrollable)
 * col 2: segelwetter full column height
 * Hidden tiles collapse; remaining tiles in their column expand (weights renormalize).
 * `calendarTile` is injected (needs Context + permission callback, T4S4 wiring note).
 * Future tiles beyond the initial three are appended in a row below col 1 (spec §7.1).
 */
@Composable
fun HomeScreen(hidden: Set<String>, calendarTile: FamilyTile?, onOpenSettings: () -> Unit) {
    val visible = visibleTiles(hidden)
    val weather = visible.firstOrNull { it.id == "weather" }
    val segelwetter = visible.firstOrNull { it.id == "segelwetter" }
    val showCalendar = "calendar" !in hidden && calendarTile != null
    val extra = visible.filter { it.id !in setOf("weather", "calendar", "segelwetter") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppBackground)
            .systemBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.weight(1f))
            Text(
                text = "⚙",
                color = TextSecondary,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier
                    .padding(10.dp)
                    .clickable(onClick = onOpenSettings),
            )
        }
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (weather != null && showCalendar) {
                Box(modifier = Modifier.weight(0.34f).fillMaxWidth()) { weather.render() }
                Box(modifier = Modifier.weight(0.66f).fillMaxWidth()) { calendarTile?.render() }
            } else {
                weather?.let { Box(modifier = Modifier.weight(1f).fillMaxWidth()) { it.render() } }
                if (showCalendar) Box(modifier = Modifier.weight(1f).fillMaxWidth()) { calendarTile?.render() }
            }
            if (extra.isNotEmpty()) {
                Row(
                    modifier = Modifier.weight(0.4f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    extra.forEach { t -> Box(modifier = Modifier.weight(1f)) { t.render() } }
                }
            }
        }
        segelwetter?.let { tile ->
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) { tile.render() }
        }
        }
    }
}
