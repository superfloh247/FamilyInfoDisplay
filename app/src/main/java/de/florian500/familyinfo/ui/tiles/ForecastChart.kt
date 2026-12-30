package de.florian500.familyinfo.ui.tiles

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.florian500.familyinfo.data.HourForecast
import de.florian500.familyinfo.ui.theme.TextPrimary
import de.florian500.familyinfo.ui.theme.TextSecondary

private val BarColor = Color(0xFF3B6FD4)

/** Forecast chart: hour labels, weather emoji, temperature curve, rain bars (graph2.png style). */
@Composable
fun ForecastChart(hours: List<HourForecast>, modifier: Modifier = Modifier) {
    if (hours.isEmpty()) return
    val textMeasurer = rememberTextMeasurer()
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

        fun paintText(text: TextLayoutResult, x: Float, y: Float) {
            drawIntoCanvas { canvas ->
                canvas.save()
                canvas.translate(x, y)
                text.multiParagraph.paint(canvas)
                canvas.restore()
            }
        }

        val label = { i: Int -> "%02d".format(hours[i].hour) }
        val everyOther = textMeasurer.measure(label(0), labelStyle).size.width > colW * 0.9f
        for (i in hours.indices) {
            if (everyOther && i % 2 != 0) continue
            val text = textMeasurer.measure(label(i), labelStyle)
            paintText(text, colX(i) - text.size.width / 2f, labelY)
        }

        // Weather emoji row.
        for (i in hours.indices) {
            val text = textMeasurer.measure(weatherEmoji(hours[i].code), emojiStyle)
            paintText(text, colX(i) - text.size.width / 2f, emojiY)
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
            paintText(text, 0f, y - text.size.height / 2f)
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
                    size = Size(barW, barH),
                )
                // Expected amount of rain above each bar.
                val text = textMeasurer.measure("${"%.1f".format(p)} mm", barLabelStyle)
                paintText(text, colX(i) - text.size.width / 2f, barTopY - text.size.height - 2.dp.toPx())
            }
        }
    }
}
