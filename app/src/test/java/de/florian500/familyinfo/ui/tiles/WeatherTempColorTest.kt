package de.florian500.familyinfo.ui.tiles

import de.florian500.familyinfo.ui.theme.Alert
import de.florian500.familyinfo.ui.theme.Ok
import de.florian500.familyinfo.ui.theme.TempCold
import de.florian500.familyinfo.ui.theme.TempMild
import de.florian500.familyinfo.ui.theme.Warn
import org.junit.Assert.assertEquals
import org.junit.Test

class WeatherTempColorTest {
    @Test fun bands_cold_mild_warm_hot() {
        assertEquals(TempCold, tempColor(-10.0))
        assertEquals(TempCold, tempColor(4.9))
        assertEquals(Ok, tempColor(5.0))
        assertEquals(Ok, tempColor(13.9))
        assertEquals(TempMild, tempColor(14.0))
        assertEquals(TempMild, tempColor(21.9))
        assertEquals(Warn, tempColor(22.0))
        assertEquals(Warn, tempColor(29.9))
        assertEquals(Alert, tempColor(30.0))
    }
}
