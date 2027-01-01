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
import de.florian500.familyinfo.data.Meldung
import de.florian500.familyinfo.data.Poller
import de.florian500.familyinfo.data.Severity
import de.florian500.familyinfo.ui.theme.Alert
import de.florian500.familyinfo.ui.theme.TextSecondary
import de.florian500.familyinfo.ui.theme.Warn

/** Meldungen tile: HomeMatic faults and HomeConnect notifications. Empty means hidden. */
class MeldungenTile(val poller: Poller<List<Meldung>>) : FamilyTile {
    override val id = "meldungen"
    override val title = "Meldungen"

    @Composable
    override fun render() {
        val messages = poller.value.collectAsStateWithLifecycle(emptyList()).value
        Panel(modifier = Modifier.fillMaxWidth(), title = title) {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(top = 8.dp),
            ) {
                messages.take(MAX_LINES).forEach { message ->
                    Text(
                        text = "${message.device}: ${message.text}",
                        color = colorFor(message.severity),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (messages.size > MAX_LINES) {
                    Text(
                        text = "+ ${messages.size - MAX_LINES} weitere",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }

    private fun colorFor(severity: Severity) = when (severity) {
        Severity.Error -> Alert
        Severity.Warning -> Warn
    }

    private companion object {
        const val MAX_LINES = 4
    }
}
