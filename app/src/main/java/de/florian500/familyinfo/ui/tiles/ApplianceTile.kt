package de.florian500.familyinfo.ui.tiles

import android.util.Log
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.florian500.familyinfo.R
import de.florian500.familyinfo.data.ApplianceStatus
import de.florian500.familyinfo.data.HomeConnectClient
import de.florian500.familyinfo.data.endTimeText
import de.florian500.familyinfo.data.remainingText
import de.florian500.familyinfo.ui.theme.Accent
import de.florian500.familyinfo.ui.theme.PanelBorder
import de.florian500.familyinfo.ui.theme.TextPrimary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Fetches one appliance's status every minute. A failed fetch hides the tile (device looks off). */
class ApplianceController(private val client: HomeConnectClient, private val deviceId: String) {
    private val _status = MutableStateFlow<ApplianceStatus?>(null)
    val status: StateFlow<ApplianceStatus?> = _status
    private var job: Job? = null

    fun start(scope: CoroutineScope) {
        job?.cancel()
        job = scope.launch {
            while (true) {
                _status.value = try {
                    client.status(deviceId)
                } catch (e: Exception) {
                    Log.e("Appliance", "status failed for $deviceId", e)
                    null
                }
                delay(60_000)
            }
        }
    }
}

/** Appliance tile: device icon, progress bar, and remaining time ↔ end time (alternating every 5 s). */
class ApplianceTile(
    override val id: String,
    override val title: String,
    private val iconRes: Int,
    val controller: ApplianceController,
) : FamilyTile {
    override val defaultVisible: Boolean = true

    @Composable
    override fun render() {
        val status = controller.status.collectAsStateWithLifecycle(null).value
        var showRemaining by remember { mutableStateOf(true) }
        LaunchedEffect(Unit) {
            while (true) {
                delay(5_000)
                showRemaining = !showRemaining
            }
        }

        Panel(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = title,
                    tint = TextPrimary,
                    modifier = Modifier.size(40.dp),
                )
                Canvas(modifier = Modifier.weight(1f).height(10.dp)) {
                    val radius = CornerRadius(size.height / 2f)
                    drawRoundRect(PanelBorder, Offset.Zero, size, radius)
                    val p = (status?.progress ?: 0) / 100f
                    if (p > 0f) {
                        drawRoundRect(Accent, Offset.Zero, Size(size.width * p, size.height), radius)
                    }
                }
                Crossfade(
                    targetState = showRemaining,
                    animationSpec = tween(1200),
                    modifier = Modifier.width(200.dp),
                ) { show ->
                    val seconds = status?.remainingSeconds ?: 0
                    Text(
                        text = if (show) "${status?.phase?.icon ?: ""} ${remainingText(seconds)}" else "⏭ ${endTimeText(seconds)}",
                        color = TextPrimary,
                        style = MaterialTheme.typography.headlineSmall,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
