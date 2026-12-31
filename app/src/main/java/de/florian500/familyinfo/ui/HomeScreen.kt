package de.florian500.familyinfo.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.florian500.familyinfo.data.HomeMaticError
import de.florian500.familyinfo.ui.tiles.FamilyTile
import de.florian500.familyinfo.ui.tiles.TileHost
import de.florian500.familyinfo.ui.theme.AppBackground
import de.florian500.familyinfo.ui.theme.TextSecondary

/** One tile in a column: hidden tiles take no space, animated ones fade in/out. */
data class TileSlot(val tile: FamilyTile, val visible: Boolean = true, val animated: Boolean = false)

/** Left column (spec §7.1): HomeMatic-Meldungen above weather + calendar. */
fun leftSlots(host: TileHost, hidden: Set<String>, faultsActive: Boolean): List<TileSlot> = listOf(
    TileSlot(host.faults, visible = faultsActive, animated = true),
    TileSlot(host.weather, visible = host.weather.id !in hidden),
    TileSlot(host.calendar, visible = host.calendar.id !in hidden),
)

/** Right column (spec §7.1): running devices above the sportwetter. Idle devices stay so they can fade out. */
fun rightSlots(host: TileHost, hidden: Set<String>, devicesRunning: List<Boolean>): List<TileSlot> =
    host.devices.mapIndexed { i, tile -> TileSlot(tile, visible = devicesRunning.getOrElse(i) { false }, animated = true) } +
        listOf(TileSlot(host.sportwetter, visible = host.sportwetter.id !in hidden))

/** Renders slots top-down: visible ones hug, the last visible one fills the remaining height. */
@Composable
private fun ColumnScope.TileStack(slots: List<TileSlot>) {
    val lastFilled = slots.indexOfLast { it.visible && !it.animated }
    slots.forEachIndexed { i, slot ->
        if (slot.animated) {
            AnimatedVisibility(visible = slot.visible, enter = fadeIn(), exit = fadeOut()) {
                Box(modifier = Modifier.fillMaxWidth()) { slot.tile.render() }
            }
        } else if (slot.visible) {
            val modifier = if (i == lastFilled) Modifier.weight(1f).fillMaxWidth() else Modifier.fillMaxWidth()
            Box(modifier = modifier) { slot.tile.render() }
        }
    }
}

/**
 * Fixed two-column layout (spec §7.1). Hidden tiles collapse; remaining tiles in their column
 * expand (weights renormalize). The right column is dropped entirely when nothing in it is visible.
 */
@Composable
fun HomeScreen(host: TileHost, hidden: Set<String>, onOpenSettings: () -> Unit) {
    val faultsActive = host.faults.poller.value.collectAsStateWithLifecycle(emptyList<HomeMaticError>()).value.isNotEmpty()
    val devicesRunning = host.devices.map {
        it.poller.value.collectAsStateWithLifecycle(null).value?.running == true
    }
    val right = rightSlots(host, hidden, devicesRunning)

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
                    TileStack(leftSlots(host, hidden, faultsActive))
                }
                if (right.any { it.visible }) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        TileStack(right)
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
                    .size(MaterialTheme.typography.headlineSmall.fontSize.value.dp * 1.2f) // 20% größer als der Wetter-Toggle
                    .clickable(onClick = onOpenSettings),
            )
        }
    }
}
