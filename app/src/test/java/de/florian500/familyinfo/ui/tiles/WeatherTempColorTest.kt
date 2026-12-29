package de.florian500.familyinfo.ui.tiles

import de.florian500.familyinfo.ui.theme.Alert
import de.florian500.familyinfo.ui.theme.Ok
import de.florian500.familyinfo.ui.theme.TempCold
import de.florian500.familyinfo.ui.theme.TempMild
import de.florian500.familyinfo.ui.theme.Warn
import org.junit.Assert.assertEquals
import org.junit.Test

class WeatherTempColorTest {
    @Test fun stops_and_clamping() {
        assertEquals(TempCold, tempColor(-10.0))
        assertEquals(TempCold, tempColor(0.0))
        assertEquals(Ok, tempColor(9.5))
        assertEquals(TempMild, tempColor(18.0))
        assertEquals(Warn, tempColor(26.0))
        assertEquals(Alert, tempColor(34.0))
        assertEquals(Alert, tempColor(45.0))
    }

    @Test fun interpolated_between_stops() {
        assertEquals(mix(TempCold, Ok, 0.5f), tempColor(4.75))
        assertEquals(mix(TempMild, Warn, 0.5f), tempColor(22.0))
        assertEquals(mix(Warn, Alert, 0.25f), tempColor(28.0))
    }

    private fun mix(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color, f: Float) =
        androidx.compose.ui.graphics.Color(
            a.red + (b.red - a.red) * f,
            a.green + (b.green - a.green) * f,
            a.blue + (b.blue - a.blue) * f,
            a.alpha + (b.alpha - a.alpha) * f,
        )
}
