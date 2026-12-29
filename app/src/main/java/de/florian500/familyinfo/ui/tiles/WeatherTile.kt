package de.florian500.familyinfo.ui.tiles

import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.florian500.familyinfo.data.GeoPoint
import de.florian500.familyinfo.data.HourForecast
import de.florian500.familyinfo.data.OpenMeteoClient
import de.florian500.familyinfo.data.WeatherMode
import de.florian500.familyinfo.data.WeatherSnapshot
import de.florian500.familyinfo.data.displayFor
import de.florian500.familyinfo.data.weatherMode
import de.florian500.familyinfo.ui.theme.Alert
import de.florian500.familyinfo.ui.theme.Ok
import de.florian500.familyinfo.ui.theme.TempCold
import de.florian500.familyinfo.ui.theme.TempMild
import de.florian500.familyinfo.ui.theme.Warn
import de.florian500.familyinfo.ui.theme.TextPrimary
import de.florian500.familyinfo.ui.theme.TextSecondary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.ZonedDateTime

sealed interface WeatherState {
    data object NoLocation : WeatherState
    data object Loading : WeatherState
    /** [toggleVisible] follows the time rule (true while TODAY would be shown), not the displayed mode. */
    data class Data(val snapshot: WeatherSnapshot, val mode: WeatherMode, val toggleVisible: Boolean) : WeatherState
    data class Failed(val message: String) : WeatherState
}

/** Owns the fetch loop (immediate fetch, then every 15 min at :05/:20/:35/:50). Failure keeps the stale snapshot (Review Focus #2). */
class WeatherController(
    private val client: OpenMeteoClient,
    private val now: () -> ZonedDateTime = { ZonedDateTime.now() },
) {
    internal val _state = MutableStateFlow<WeatherState>(WeatherState.NoLocation)
    val state: StateFlow<WeatherState> = _state
    private var refreshJob: Job? = null
    private var scope: CoroutineScope? = null
    private var location: GeoPoint? = null

    /** Manual choice from the toggle; cleared by the next refresh, which re-applies the time rule. */
    private var override: WeatherMode? = null

    private fun current(): Pair<WeatherMode, Boolean> = displayFor(now().hour, override)

    /** Flip today ↔ tomorrow. The chart window depends on the mode, so refetch immediately. */
    fun toggleMode() {
        val (mode, toggleVisible) = current()
        val next = if (mode == WeatherMode.TODAY) WeatherMode.TOMORROW else WeatherMode.TODAY
        override = next
        (_state.value as? WeatherState.Data)?.let { _state.value = it.copy(mode = next, toggleVisible = toggleVisible) }
        val loc = location ?: return
        scope?.launch {
            val snapshot = try {
                client.forecast(loc.lat, loc.lon, next)
            } catch (e: Exception) {
                Log.e("WeatherController", "forecast failed", e)
                null
            }
            if (snapshot != null) _state.value = WeatherState.Data(snapshot, next, toggleVisible)
        }
    }

    fun start(scope: CoroutineScope, location: GeoPoint?) {
        refreshJob?.cancel()
        this.scope = scope
        this.location = location
        if (location == null) {
            _state.value = WeatherState.NoLocation
            return
        }
        refreshJob = scope.launch {
            _state.value = WeatherState.Loading
            var last: WeatherSnapshot? = null
            while (true) {
                // Refresh always re-applies the time rule, clearing any manual toggle choice.
                val mode = weatherMode(now().hour)
                override = null
                val snapshot = try {
                    client.forecast(location.lat, location.lon, mode)
                } catch (e: Exception) {
                    Log.e("WeatherController", "forecast failed", e)
                    // No snapshot yet -> surface the failure; otherwise keep the stale one (Review Focus #2).
                    if (last == null) _state.value = WeatherState.Failed(e.message ?: "Fehler")
                    last
                }
                last = snapshot
                if (snapshot != null) {
                    _state.value = WeatherState.Data(snapshot, mode, toggleVisible = mode == WeatherMode.TODAY)
                }
                delay(millisUntilNextRefresh(now()))
            }
        }
    }
}

/** Wall-clock refresh slots, every 15 min (matches the Segelwetter web tile). */
private val REFRESH_MINUTES = intArrayOf(5, 20, 35, 50)

/** Ms from [now] until the next :05/:20/:35/:50 slot; always > 0 (a fetch straddling a slot skips it). */
internal fun millisUntilNextRefresh(now: ZonedDateTime): Long {
    val next = REFRESH_MINUTES.firstOrNull { it > now.minute }
    val target = now.withMinute(next ?: REFRESH_MINUTES.first())
        .plusHours(if (next == null) 1 else 0)
        .withSecond(0)
        .withNano(0)
    return Duration.between(now, target).toMillis()
}

class WeatherTile(val controller: WeatherController) : FamilyTile {
    override val id: String = "weather"
    override val title: String = "Wetter"
    override val defaultVisible: Boolean = true

    @Composable
    override fun render() {
        val s = controller.state.collectAsState().value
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
                is WeatherState.NoLocation -> Text(
                    text = "Standort in den Einstellungen festlegen",
                    color = TextSecondary,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    textAlign = TextAlign.Center,
                )
                is WeatherState.Loading -> Text(
                    text = "Wird geladen …",
                    color = TextSecondary,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    textAlign = TextAlign.Center,
                )
                is WeatherState.Failed -> Text(
                    text = "Wetter nicht geladen",
                    color = TextSecondary,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    textAlign = TextAlign.Center,
                )
                is WeatherState.Data -> WeatherContent(st.snapshot, st.mode)
            }
        }
    }
}

/** Same WMO weather_code → icon rules as Segelwetter (`WMO_WEATHER_ICONS` in api.js). */
private fun weatherEmoji(code: Int): String = when (code) {
    0 -> "☀️"
    1 -> "🌤️"
    2 -> "⛅"
    3 -> "☁️"
    45 -> "🌫️"
    48 -> "🌁"
    51 -> "💧"
    53 -> "💦"
    55 -> "🌦️"
    56 -> "💧❄️"
    57 -> "💦❄️"
    61 -> "🌦️"
    63 -> "🌧️"
    65 -> "☔️"
    66 -> "🌧️❄️"
    67 -> "🧊"
    71 -> "🌨️"
    73 -> "❄️"
    75 -> "❄️❄️"
    77 -> "🌨️"
    80 -> "🌦️"
    81 -> "🌧️"
    82 -> "☔️"
    85 -> "🌨️"
    86 -> "🌨️❄️"
    95 -> "⛈️"
    96 -> "⚡"
    99 -> "🧊"
    else -> "❓"
}

/** Temperature color stops (band centers of the old discrete bands), linearly interpolated between them. */
private val TEMP_STOPS = listOf(
    0.0 to TempCold,
    9.5 to Ok,
    18.0 to TempMild,
    26.0 to Warn,
    34.0 to Alert,
)

internal fun tempColor(t: Double): Color {
    if (t <= TEMP_STOPS.first().first) return TEMP_STOPS.first().second
    if (t >= TEMP_STOPS.last().first) return TEMP_STOPS.last().second
    for (i in 0 until TEMP_STOPS.size - 1) {
        val (t0, c0) = TEMP_STOPS[i]
        val (t1, c1) = TEMP_STOPS[i + 1]
        if (t <= t1) {
            val f = ((t - t0) / (t1 - t0)).toFloat()
            return Color(
                c0.red + (c1.red - c0.red) * f,
                c0.green + (c1.green - c0.green) * f,
                c0.blue + (c1.blue - c0.blue) * f,
                c0.alpha + (c1.alpha - c0.alpha) * f,
            )
        }
    }
    return TEMP_STOPS.last().second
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

private val BarColor = Color(0xFF3B6FD4)

/** Forecast chart: hour labels, weather emoji, temperature curve, rain bars (graph2.png style). */
@Composable
private fun ForecastChart(hours: List<HourForecast>, modifier: Modifier = Modifier) {
    if (hours.isEmpty()) return
    val textMeasurer = androidx.compose.ui.text.rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, color = TextPrimary)
    val axisStyle = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, color = TextSecondary)
    val barLabelStyle = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp, color = TextPrimary)
    val emojiStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 20.sp)
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        // Eine Spalte pro Stunde: Achsenlabels links, danach ein gemeinsames Raster für
        // Stundenlabel, Icon, Kurvenpunkt und Regenbalken.
        val axisX = 44.dp.toPx()
        val gridLeft = axisX + 4.dp.toPx()
        val colW = (w - gridLeft) / hours.size
        val colX = { i: Int -> gridLeft + colW * (i + 0.5f) }
        // Bands: labels (top), emoji, curve, rain bars (bottom).
        val labelBand = h * 0.14f
        val emojiBand = h * 0.30f
        val curveBand = h * 0.34f
        val barBand = h * 0.22f
        val labelY = 0f
        val emojiY = labelBand
        val curveTop = labelBand + emojiBand
        val barTop = curveTop + curveBand

        val label = { i: Int -> "%02d".format(hours[i].hour) }
        val everyOther = textMeasurer.measure(label(0), labelStyle).size.width > colW * 0.9f
        for (i in hours.indices) {
            if (everyOther && i % 2 != 0) continue
            val text = textMeasurer.measure(label(i), labelStyle)
            drawIntoCanvas { canvas ->
                canvas.save()
                canvas.translate(colX(i) - text.size.width / 2f, labelY)
                text.multiParagraph.paint(canvas)
                canvas.restore()
            }
        }

        // Weather emoji row.
        for (i in hours.indices) {
            val e = weatherEmoji(hours[i].code)
            val text = textMeasurer.measure(e, emojiStyle)
            drawIntoCanvas { canvas ->
                canvas.save()
                canvas.translate(colX(i) - text.size.width / 2f, emojiY)
                text.multiParagraph.paint(canvas)
                canvas.restore()
            }
        }

        // Temperature curve (Catmull-Rom through cubic Bézier), scaled to the window's min/max.
        val temps = hours.map { it.temp }
        val tMin = temps.min()
        val tMax = temps.max()
        val pad = curveBand * 0.15f
        fun tempY(t: Double): Float = when {
            tMax == tMin -> curveTop + curveBand / 2f
            else -> curveTop + pad + (1f - ((t - tMin) / (tMax - tMin)).toFloat()) * (curveBand - 2 * pad)
        }

        // Horizontal grid lines with temperature axis labels (max, middle, min).
        val gridColor = Color(0xFF3A3D42)
        val gridTemps = if (tMax == tMin) listOf(tMin) else listOf(tMax, (tMax + tMin) / 2.0, tMin)
        for (t in gridTemps) {
            val y = tempY(t)
            drawLine(gridColor, Offset(gridLeft, y), Offset(w, y), strokeWidth = 1.dp.toPx())
            val text = textMeasurer.measure("${t.toInt()}°", axisStyle)
            drawIntoCanvas { canvas ->
                canvas.save()
                canvas.translate(0f, y - text.size.height / 2f)
                text.multiParagraph.paint(canvas)
                canvas.restore()
            }
        }

        // Temperature at a curve height (inverse of tempY); used to color the curve continuously.
        fun tempAtY(y: Float): Double = if (tMax == tMin) tMin
        else tMin + (1f - (y - curveTop - pad) / (curveBand - 2 * pad)) * (tMax - tMin)

        // Subdivide each hour segment so the color follows the interpolated temperature along the curve.
        val subdivisions = 8
        val strokeWidth = 4.5.dp.toPx()
        for (i in 1 until hours.size) {
            val x = colX(i)
            val y = tempY(temps[i])
            val x0 = colX(i - 1); val y0 = tempY(temps[i - 1])
            val xPrev = if (i >= 2) colX(i - 2) else x0
            val yPrev = if (i >= 2) tempY(temps[i - 2]) else y0
            val xNext = if (i < hours.size - 1) colX(i + 1) else x
            val yNext = if (i < hours.size - 1) tempY(temps[i + 1]) else y
            val c1x = x0 + (x - xPrev) / 6f
            val c1y = y0 + (y - yPrev) / 6f
            val c2x = x - (xNext - x0) / 6f
            val c2y = y - (yNext - y0) / 6f
            fun point(t: Float): Offset {
                val u = 1f - t
                return Offset(
                    u * u * u * x0 + 3 * u * u * t * c1x + 3 * u * t * t * c2x + t * t * t * x,
                    u * u * u * y0 + 3 * u * u * t * c1y + 3 * u * t * t * c2y + t * t * t * y,
                )
            }
            var prev = point(0f)
            for (s in 1..subdivisions) {
                val next = point(s.toFloat() / subdivisions)
                drawLine(
                    tempColor(tempAtY((prev.y + next.y) / 2f)),
                    prev, next,
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round,
                )
                prev = next
            }
        }

        // Rain bars, scaled to the window's max precipitation; nothing when all zero.
        val maxPrecip = hours.maxOf { it.precip }
        if (maxPrecip > 0.0) {
            val barW = colW * 0.5f
            for (i in hours.indices) {
                val p = hours[i].precip
                if (p <= 0.0) continue
                val barH = (p / maxPrecip).toFloat() * barBand
                val barTopY = barTop + barBand - barH
                drawRect(
                    color = BarColor,
                    topLeft = Offset(colX(i) - barW / 2f, barTopY),
                    size = androidx.compose.ui.geometry.Size(barW, barH),
                )
                // Expected amount of rain above each bar.
                val text = textMeasurer.measure("${"%.1f".format(p)} mm", barLabelStyle)
                drawIntoCanvas { canvas ->
                    canvas.save()
                    canvas.translate(colX(i) - text.size.width / 2f, barTopY - text.size.height - 2.dp.toPx())
                    text.multiParagraph.paint(canvas)
                    canvas.restore()
                }
            }
        }
    }
}
