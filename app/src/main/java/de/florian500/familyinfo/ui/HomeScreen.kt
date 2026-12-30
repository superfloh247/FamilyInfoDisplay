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
import de.florian500.familyinfo.ui.tiles.TileHost
import de.florian500.familyinfo.ui.theme.AppBackground
import de.florian500.familyinfo.ui.theme.TextSecondary

/**
 * Fixed two-column layout (spec §7.1).
 * col 1: HomeMatic-Meldungen tile (only while HomeMatic faults are active) above weather (hugs its contents)
 *        + calendar (fills rest, content scrollable)
 * col 2: device tiles (only while running) above the sportwetter, which fills the rest
 * Hidden tiles collapse; remaining tiles in their column expand (weights renormalize).
 */
@Composable
fun HomeScreen(host: TileHost, hidden: Set<String>, onOpenSettings: () -> Unit) {
    val weather = host.weather.takeUnless { it.id in hidden }
    val calendar = host.calendar.takeUnless { it.id in hidden }
    val sportwetter = host.sportwetter.takeUnless { it.id in hidden }
    val homeMaticErrors = host.faults.poller.value.collectAsStateWithLifecycle(emptyList()).value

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
                Box(modifier = Modifier.fillMaxWidth()) { host.faults.render() }
            }
            if (weather != null && calendar != null) {
                Box(modifier = Modifier.fillMaxWidth()) { weather.render() }
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) { calendar.render() }
            } else {
                weather?.let { Box(modifier = Modifier.weight(1f).fillMaxWidth()) { it.render() } }
                calendar?.let { Box(modifier = Modifier.weight(1f).fillMaxWidth()) { it.render() } }
            }
        }
        val deviceStatuses = host.devices.map { it.poller.value.collectAsStateWithLifecycle(null).value }
        if (sportwetter != null || deviceStatuses.any { it?.running == true }) {
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                host.devices.forEachIndexed { i, tile ->
                    AnimatedVisibility(
                        visible = deviceStatuses[i]?.running == true,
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
