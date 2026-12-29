package de.florian500.familyinfo.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.florian500.familyinfo.ui.tiles.FamilyTile
import de.florian500.familyinfo.ui.tiles.TileRegistry
import de.florian500.familyinfo.ui.tiles.visibleTiles
import de.florian500.familyinfo.ui.theme.AppBackground
import de.florian500.familyinfo.ui.theme.TextSecondary

/**
 * Fixed two-column layout (spec §7.1).
 * col 1: HomeMatic-Meldungen tile (only while HomeMatic faults are active) above weather (hugs its contents)
 *        + calendar (fills rest, content scrollable)
 * col 2: appliance tiles (only while running) above the sportwetter, which fills the rest
 * Hidden tiles collapse; remaining tiles in their column expand (weights renormalize).
 * `calendarTile` is injected (needs Context + permission callback, T4S4 wiring note).
 * Future tiles beyond the initial three are appended in a row below col 1 (spec §7.1).
 */
@Composable
fun HomeScreen(hidden: Set<String>, calendarTile: FamilyTile?, onOpenSettings: () -> Unit) {
    val visible = visibleTiles(hidden)
    val weather = visible.firstOrNull { it.id == "weather" }
    val sportwetter = visible.firstOrNull { it.id == "sportwetter" }
    val showCalendar = "calendar" !in hidden && calendarTile != null
    val extra = visible.filter { it.id !in setOf("weather", "calendar", "sportwetter") }
    val homeMaticErrors = TileRegistry.homeMaticController.errors.collectAsStateWithLifecycle(emptyList()).value

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppBackground)
            .systemBarsPadding(),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
        Column(
            modifier = Modifier
                .weight(1.618f) // goldener Schnitt: linke Spalte breiter als rechte
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AnimatedVisibility(
                visible = homeMaticErrors.isNotEmpty(),
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                Box(modifier = Modifier.fillMaxWidth()) { TileRegistry.homeMaticTile.render() }
            }
            if (weather != null && showCalendar) {
                Box(modifier = Modifier.fillMaxWidth()) { weather.render() }
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) { calendarTile?.render() }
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
        val appliances = TileRegistry.appliances
        val applianceStatuses = appliances.map { it.controller.status.collectAsStateWithLifecycle(null).value }
        val printerStatus = TileRegistry.printerTile.controller.status.collectAsStateWithLifecycle(null).value
        if (sportwetter != null || applianceStatuses.any { it?.running == true } || printerStatus?.running == true) {
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AnimatedVisibility(
                    visible = printerStatus?.running == true,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) { TileRegistry.printerTile.render() }
                }
                appliances.forEachIndexed { i, tile ->
                    AnimatedVisibility(
                        visible = applianceStatuses[i]?.running == true,
                        enter = fadeIn(),
                        exit = fadeOut(),
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) { tile.render() }
                    }
                }
                sportwetter?.let { tile ->
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        tile.render()
                    }
                }
            }
        }
        }
        Icon(
            imageVector = Icons.Filled.Settings,
            contentDescription = "Einstellungen",
            tint = TextSecondary,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 18.dp, end = 22.dp)
                .size(MaterialTheme.typography.headlineSmall.fontSize.value.dp) // gleiche Größe wie der Wetter-Toggle
                .clickable(onClick = onOpenSettings),
        )
        }
    }
}
