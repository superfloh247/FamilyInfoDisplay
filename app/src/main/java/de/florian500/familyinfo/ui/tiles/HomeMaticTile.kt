package de.florian500.familyinfo.ui.tiles

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.florian500.familyinfo.data.HomeMaticError
import de.florian500.familyinfo.data.HomeMaticErrorKind
import de.florian500.familyinfo.data.Poller
import de.florian500.familyinfo.ui.theme.Alert
import de.florian500.familyinfo.ui.theme.TextSecondary
import de.florian500.familyinfo.ui.theme.Warn
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** HomeMatic-Meldungen tile: active HomeMatic faults (unreachable, battery, thermostat valve). Empty means hidden. */
class HomeMaticTile(private val poller: Poller<List<HomeMaticError>>) : FamilyTile {
    override val id = "fehler"
    override val title = "HomeMatic-Meldungen"
    override val defaultVisible = true

    @Composable
    override fun render() {
        val errors = poller.value.collectAsStateWithLifecycle(emptyList()).value
        Panel(modifier = Modifier.fillMaxWidth(), title = title) {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(top = 8.dp),
            ) {
                errors.take(MAX_LINES).forEach { error ->
                    val device = if (error.type != null) "${error.device} (${error.type})" else error.device
                    Text(
                        text = "$device: ${error.label()}",
                        color = colorFor(error.kind),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (errors.size > MAX_LINES) {
                    Text(
                        text = "+ ${errors.size - MAX_LINES} weitere",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }

    private fun colorFor(kind: HomeMaticErrorKind) = when (kind) {
        HomeMaticErrorKind.Unreachable, HomeMaticErrorKind.BatteryEmpty -> Alert
        HomeMaticErrorKind.BatteryWeak, HomeMaticErrorKind.ThermostatFault -> Warn
    }

    private companion object {
        const val MAX_LINES = 4
    }
}
