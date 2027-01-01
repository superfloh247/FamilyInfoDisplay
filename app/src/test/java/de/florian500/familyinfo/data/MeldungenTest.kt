package de.florian500.familyinfo.data

import org.junit.Assert.assertEquals
import org.junit.Test

class MeldungenTest {

    @Test fun homeMatic_error_maps_to_meldung_with_device_type() {
        val m = HomeMaticError("Bad", HomeMaticErrorKind.Unreachable, type = "Thermostat").toMeldung()
        assertEquals(Meldung("Bad (Thermostat)", "nicht erreichbar", Severity.Error), m)
    }

    @Test fun battery_weak_is_a_warning() {
        assertEquals(Severity.Warning, HomeMaticError("Küche", HomeMaticErrorKind.BatteryWeak).toMeldung().severity)
    }

    @Test fun thermostat_fault_detail_is_the_text() {
        val m = HomeMaticError("Bad", HomeMaticErrorKind.ThermostatFault, faultLabel(2), "Thermostat").toMeldung()
        assertEquals(Meldung("Bad (Thermostat)", "Justierbereich zu groß", Severity.Warning), m)
    }

    @Test fun errors_come_before_warnings_and_duplicates_are_dropped() {
        val hm = listOf(HomeMaticError("Bad", HomeMaticErrorKind.BatteryWeak))
        val hc = listOf(
            Meldung("Waschmaschine", "Programm abgebrochen", Severity.Error),
            Meldung("Geschirrspüler", "Salz fast leer", Severity.Warning),
            Meldung("Geschirrspüler", "Salz fast leer", Severity.Warning),
        )
        assertEquals(
            listOf(
                Meldung("Waschmaschine", "Programm abgebrochen", Severity.Error),
                Meldung("Bad", "Batterie schwach", Severity.Warning),
                Meldung("Geschirrspüler", "Salz fast leer", Severity.Warning),
            ),
            meldungen(hm, hc),
        )
    }
}
