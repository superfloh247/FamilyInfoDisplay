package de.florian500.familyinfo.ui.tiles

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import de.florian500.familyinfo.R
import de.florian500.familyinfo.data.BambuClient
import de.florian500.familyinfo.data.DeviceStatus
import de.florian500.familyinfo.data.HomeConnectClient
import de.florian500.familyinfo.data.HomeMaticClient
import de.florian500.familyinfo.data.HomeMaticError
import de.florian500.familyinfo.data.OpenMeteoClient
import de.florian500.familyinfo.data.Poller
import de.florian500.familyinfo.data.SportMode
import de.florian500.familyinfo.data.WeatherController
import de.florian500.familyinfo.ui.theme.PanelBackground
import de.florian500.familyinfo.ui.theme.PanelBorder
import de.florian500.familyinfo.ui.theme.TextPrimary
import de.florian500.familyinfo.ui.theme.TextSecondary
import kotlinx.coroutines.flow.MutableStateFlow

/** Contract for a home-screen tile (spec §7.1). */
interface FamilyTile {
    val id: String
    val title: String
    val defaultVisible: Boolean
    @Composable
    fun render()
}

/** Static registry of the tiles, in spec order (spec §7.1). */
object TileRegistry {
    val weatherController = WeatherController(OpenMeteoClient.production())
    val weatherTile = WeatherTile(weatherController)
    /** Current sports-weather choice; synced from settings by MainActivity. */
    val sportMode = MutableStateFlow(SportMode.SEGEL)
    /** HomeMatic faults: keep the last known errors when a fetch fails. */
    val homeMaticPoller = Poller<List<HomeMaticError>>(
        initial = emptyList(),
        delayMs = { 600_000L },
        fetch = { HomeMaticClient.production().errors() },
        onError = { _, current -> current },
    )

    val all: List<FamilyTile> = listOf(
        weatherTile,
        SportwetterTile(sportMode),
    )

    /**
     * HomeMatic fault tile above the weather tile. It appears only while faults are active,
     * so it is not toggleable in settings and stays out of [all].
     */
    val homeMaticTile = HomeMaticTile(homeMaticPoller)

    /**
     * Devices above the Sportwetter tile, in display order. They appear only while running,
     * so they are not toggleable in settings and stay out of [all].
     * A failed fetch hides the tile: a device that cannot be read looks off.
     */
    val devices: List<ProgressTile> = run {
        val homeConnect = HomeConnectClient.production()
        val bambu = BambuClient.production()
        listOf(
            ProgressTile(
                id = "printer",
                title = "3D-Drucker",
                iconRes = R.drawable.ic_printer,
                poller = Poller<DeviceStatus?>(
                    initial = null,
                    delayMs = { 60_000L },
                    fetch = { bambu.status("bambulab.0.01S00C341100322") },
                    onError = { _, _ -> null },
                ),
            ),
            ProgressTile(
                id = "washer",
                title = "Waschmaschine",
                iconRes = R.drawable.ic_washer,
                poller = Poller<DeviceStatus?>(
                    initial = null,
                    delayMs = { 60_000L },
                    fetch = { homeConnect.status("homeconnect.0.BOSCH-WAV28G43-68A40E96C704") },
                    onError = { _, _ -> null },
                ),
            ),
            ProgressTile(
                id = "dishwasher",
                title = "Geschirrspüler",
                iconRes = R.drawable.ic_dishwasher,
                poller = Poller<DeviceStatus?>(
                    initial = null,
                    delayMs = { 60_000L },
                    fetch = { homeConnect.status("homeconnect.0.014050538281000300") },
                    onError = { _, _ -> null },
                ),
            ),
        )
    }
}

/** Filter [TileRegistry.all] by hidden ids, preserving registry order. */
fun visibleTiles(hidden: Set<String>): List<FamilyTile> = TileRegistry.all.filter { it.id !in hidden }

/** Simple placeholder tile: panel with title + "In Arbeit…" (spec §7.1). */
class PlaceholderTile(
    override val id: String,
    override val title: String,
    override val defaultVisible: Boolean = true,
) : FamilyTile {
    @Composable
    override fun render() {
        Panel(modifier = Modifier.fillMaxSize(), title = title) {
            Text(
                text = "In Arbeit…",
                color = TextSecondary,
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

/**
 * Superellipse (squircle) corner shape — equivalent to CSS `corner-shape: squircle`.
 *
 * Samples |x/r|^n + |y/r|^n = 1 (n = 4) around each corner for a smooth,
 * slightly-square transition instead of a circular arc.
 */
class SquircleShape(private val cornerRadius: Dp) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val r = with(density) { cornerRadius.toPx() }
        val w = size.width
        val h = size.height
        val cr = minOf(r, minOf(w, h) / 2f)

        val path = Path()
        val steps = 24
        val exp = 0.5 // 2 / n, n = 4

        path.moveTo(cr, 0f)
        path.lineTo(w - cr, 0f)
        corner(path, w - cr, cr, cr, 270.0, 360.0, steps, exp)   // top-right
        path.lineTo(w, h - cr)
        corner(path, w - cr, h - cr, cr, 0.0, 90.0, steps, exp)    // bottom-right
        path.lineTo(cr, h)
        corner(path, cr, h - cr, cr, 90.0, 180.0, steps, exp)     // bottom-left
        path.lineTo(0f, cr)
        corner(path, cr, cr, cr, 180.0, 270.0, steps, exp)         // top-left
        path.close()

        return Outline.Generic(path)
    }

    private fun corner(
        path: Path, cx: Float, cy: Float, r: Float,
        startDeg: Double, endDeg: Double, steps: Int, exp: Double,
    ) {
        for (i in 0..steps) {
            val rad = Math.toRadians(startDeg + (endDeg - startDeg) * i / steps)
            val c = cos(rad)
            val s = sin(rad)
            path.lineTo(
                cx + r * sign(c).toFloat() * abs(c).pow(exp).toFloat(),
                cy + r * sign(s).toFloat() * abs(s).pow(exp).toFloat(),
            )
        }
    }
}

/** Shared dark panel: squircle background + subtle border + optional title row (spec §7.6). */
@Composable
fun Panel(
    modifier: Modifier = Modifier,
    title: String? = null,
    trailing: @Composable (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val shape = SquircleShape(18.dp) // 12dp × 1.5
    Column(
        modifier = modifier
            .background(PanelBackground, shape = shape)
            .border(width = 1.dp, color = PanelBorder, shape = shape)
            .padding(12.dp),
    ) {
        if (title != null || trailing != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                title?.let { Text(text = it, color = TextPrimary) }
                Spacer(modifier = Modifier.weight(1f))
                trailing?.invoke()
            }
        }
        content()
    }
}
