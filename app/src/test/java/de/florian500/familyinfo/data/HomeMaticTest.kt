package de.florian500.familyinfo.data

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeMaticClientTest {

    private fun search(ids: List<String>) =
        "[" + ids.joinToString(",") { "\"$it\"" } + "]"

    private fun bulk(vararg pairs: Pair<String, String>) =
        "[" + pairs.joinToString(",") { (id, v) -> "{\"id\": \"$id\", \"val\": $v}" } + "]"

    private val objects = """
        {"hm-rpc.0.OEQ0705048.0.LOWBAT": {"common": {"name": "Yannes HM-Sec-SCo:0.LOWBAT"}},
         "hm-rpc.0.OEQ0657317.0.UNREACH": {"common": {"name": "Bad HM-CC-RT-DN:0.UNREACH"}},
         "hm-rpc.1.000A5A4991BEEE.0.LOW_BAT": {"common": {"name": "LOW_BAT"}}}
    """.trimIndent()

    @Test
    fun searches_then_bulks_only_error_states() = runTest {
        val urls = mutableListOf<String>()
        val client = HomeMaticClient("http://maxi:8087") { url ->
            urls += url
            when {
                url.startsWith("http://maxi:8087/search") -> search(
                    listOf(
                        "hm-rpc.0.OEQ0705048.0.LOWBAT",
                        "hm-rpc.0.OEQ0705048.1.LOWBAT",
                        "hm-rpc.0.OEQ0657317.0.UNREACH",
                        "hm-rpc.0.OEQ0657317.4.FAULT_REPORTING",
                        "hm-rpc.0.OEQ0705048.0.RSSI_DEVICE",
                    ),
                )
                url.startsWith("http://maxi:8087/getBulk") -> bulk(
                    "hm-rpc.0.OEQ0705048.0.LOWBAT" to "true",
                    "hm-rpc.0.OEQ0705048.1.LOWBAT" to "true",
                    "hm-rpc.0.OEQ0657317.0.UNREACH" to "true",
                    "hm-rpc.0.OEQ0657317.4.FAULT_REPORTING" to "7",
                )
                else -> objects
            }
        }

        assertEquals(
            listOf(
                HomeMaticError("Bad", HomeMaticErrorKind.Unreachable, type = "Thermostat"),
                HomeMaticError("Yannes", HomeMaticErrorKind.BatteryWeak, type = "Fenstersensor"),
                HomeMaticError("Bad", HomeMaticErrorKind.ThermostatFault, "Ventil-Position fehlerhaft", "Thermostat"),
            ),
            client.errors(),
        )
        assertEquals("http://maxi:8087/search?pattern=hm-rpc.*", urls[0])
        assertEquals(
            "http://maxi:8087/getBulk/hm-rpc.0.OEQ0705048.0.LOWBAT,hm-rpc.0.OEQ0705048.1.LOWBAT," +
                "hm-rpc.0.OEQ0657317.0.UNREACH,hm-rpc.0.OEQ0657317.4.FAULT_REPORTING/",
            urls[1],
        )
    }

    @Test
    fun no_error_states_skips_the_bulk_request() = runTest {
        var calls = 0
        val client = HomeMaticClient("http://maxi:8087") { url ->
            calls++
            assertEquals(true, url.startsWith("http://maxi:8087/search"))
            search(listOf("hm-rpc.0.OEQ0705048.0.RSSI_DEVICE"))
        }
        assertEquals(emptyList<HomeMaticError>(), client.errors())
        assertEquals(1, calls)
    }
}

class HomeMaticModelsTest {

    private fun states(vararg pairs: Pair<String, String>) =
        pairs.associate { (id, v) -> id to JsonPrimitive(v) }

    private val devices = mapOf(
        "hm-rpc.0.OEQ0705048" to HmDevice("Yannes", "Fenstersensor"),
        "hm-rpc.0.OEQ0657317" to HmDevice("Bad", "Thermostat"),
    )

    @Test
    fun false_and_zero_states_are_not_errors() {
        assertEquals(
            emptyList<HomeMaticError>(),
            homeMaticErrors(
                states(
                    "hm-rpc.0.OEQ0657317.0.UNREACH" to "false",
                    "hm-rpc.0.OEQ0657317.0.LOWBAT" to "false",
                    "hm-rpc.0.OEQ0657317.4.FAULT_REPORTING" to "0",
                    "hm-rpc.1.0001D3C99C2E7D.0.OPERATING_VOLTAGE" to "0",
                ),
                devices,
            ),
        )
    }

    @Test
    fun lowbat_on_two_channels_is_one_error() {
        assertEquals(
            listOf(HomeMaticError("Yannes", HomeMaticErrorKind.BatteryWeak, type = "Fenstersensor")),
            homeMaticErrors(
                states(
                    "hm-rpc.0.OEQ0705048.0.LOWBAT" to "true",
                    "hm-rpc.0.OEQ0705048.1.LOWBAT" to "true",
                ),
                devices,
            ),
        )
    }

    @Test
    fun homematic_ip_low_bat_is_a_battery_error() {
        assertEquals(
            listOf(HomeMaticError("000A5A4991BEEE", HomeMaticErrorKind.BatteryWeak)),
            homeMaticErrors(states("hm-rpc.1.000A5A4991BEEE.0.LOW_BAT" to "true"), emptyMap()),
        )
    }

    @Test
    fun battery_voltage_at_or_below_two_volts_is_empty() {
        val errors = homeMaticErrors(
            states(
                "hm-rpc.0.OEQ0657317.4.BATTERY_STATE" to "1.9",
                "hm-rpc.0.OEQ0655513.4.BATTERY_STATE" to "2.0",
                "hm-rpc.0.OEQ0656570.4.BATTERY_STATE" to "2.1",
            ),
            devices,
        )
        assertEquals(
            listOf(
                HomeMaticError("Bad", HomeMaticErrorKind.BatteryEmpty, type = "Thermostat"),
                HomeMaticError("OEQ0655513", HomeMaticErrorKind.BatteryEmpty),
            ),
            errors,
        )
    }

    @Test
    fun fault_codes_get_german_labels() {
        assertEquals("Ventil dicht", faultLabel(1))
        assertEquals("Kommunikationsfehler", faultLabel(4))
        assertEquals("Ventil-Position fehlerhaft", faultLabel(7))
        assertEquals("Fehler 5", faultLabel(5))
    }

    @Test
    fun device_name_drops_type_and_serial() {
        assertEquals("Wohnzimmerlicht 1", deviceName("Wohnzimmerlicht 1 HM-LC-Sw1-FM:0.LOWBAT"))
        assertEquals("Wohnzimmer", deviceName("Wohnzimmer HM-Sec-SCo OEQ0432132:0.LOWBAT"))
        assertEquals("", deviceName("LOW_BAT"))
        assertEquals("", deviceName("000A5A4991BEEE:0.LOW_BAT_ALARM"))
    }

    @Test
    fun device_type_comes_from_the_type_token() {
        assertEquals("Thermostat", deviceType("Bad HM-CC-RT-DN:0.UNREACH"))
        assertEquals("Thermostat", deviceType("Wohnzimmer HM-TC-IT-WM-W-EU PEQ1457933:0.LOWBAT"))
        assertEquals("Wandtaster", deviceType("BidCoS-RF HM-RCV-50:0.UNREACH"))
        assertEquals("Fenstersensor", deviceType("Yannes HM-Sec-SCo:0.LOWBAT"))
        assertEquals("Fenstersensor", deviceType("Gästezimmer HM-Sec-Sco:0.UNREACH"))
        assertEquals("Rauchmelder", deviceType("Küche HM-Sec-SC-2:0.UNREACH"))
        assertEquals("Schalter", deviceType("Wohnzimmerlicht 1 HM-LC-Sw1-FM:0.UNREACH"))
        assertEquals("Wandtaster", deviceType("Wohnzimmer HM-PB-6-WM55:0.UNREACH"))
        assertEquals(null, deviceType("LOW_BAT"))
        assertEquals(null, deviceType("Wohnzimmerlicht 1"))
    }

    @Test
    fun labels_are_german() {
        assertEquals("nicht erreichbar", HomeMaticError("Bad", HomeMaticErrorKind.Unreachable).label())
        assertEquals("Batterie schwach", HomeMaticError("Yannes", HomeMaticErrorKind.BatteryWeak).label())
        assertEquals("Batterie leer", HomeMaticError("Bad", HomeMaticErrorKind.BatteryEmpty).label())
        assertEquals("Ventil dicht", HomeMaticError("Bad", HomeMaticErrorKind.ThermostatFault, "Ventil dicht").label())
    }
}
