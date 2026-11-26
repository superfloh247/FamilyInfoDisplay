package de.florian500.familyinfo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.florian500.familyinfo.ui.tiles.visibleTiles
import de.florian500.familyinfo.ui.theme.AppBackground

/**
 * Fixed two-column layout (spec §7.1):
 * col 1: weather on top (34% weight) + calendar below (fills rest, content scrollable later)
 * col 2: segelwetter full column height
 * Hidden tiles collapse and the remaining tile in their column expands (weights renormalize).
 * Future tiles (ids beyond the initial three) are appended in a row below col 1 —
 * their final layout is chosen when they arrive (spec §7.1).
 */
@Composable
fun HomeScreen(hidden: Set<String>) {
    val visible = visibleTiles(hidden)
    val weather = visible.firstOrNull { it.id == "weather" }
    val calendar = visible.firstOrNull { it.id == "calendar" }
    val segelwetter = visible.firstOrNull { it.id == "segelwetter" }
    val extra = visible.filter { it.id !in setOf("weather", "calendar", "segelwetter") }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(AppBackground)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (weather != null && calendar != null) {
                Box(modifier = Modifier.weight(0.34f).fillMaxWidth()) { weather.render() }
                Box(modifier = Modifier.weight(0.66f).fillMaxWidth()) { calendar.render() }
            } else {
                weather?.let { Box(modifier = Modifier.weight(1f).fillMaxWidth()) { it.render() } }
                calendar?.let { Box(modifier = Modifier.weight(1f).fillMaxWidth()) { it.render() } }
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
