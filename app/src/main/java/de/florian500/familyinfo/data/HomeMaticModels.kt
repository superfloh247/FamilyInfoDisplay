package de.florian500.familyinfo.data

import kotlinx.serialization.json.JsonElement

/** Error kinds shown on the HomeMatic-Meldungen tile, in display order. */
enum class HomeMaticErrorKind { Unreachable, BatteryWeak, BatteryEmpty, ThermostatFault }

/** One active error on one HomeMatic device (already resolved to a display name). */
data class HomeMaticError(val device: String, val kind: HomeMaticErrorKind, val detail: String? = null) {
    fun label(): String = when (kind) {
        HomeMaticErrorKind.Unreachable -> "nicht erreichbar"
        HomeMaticErrorKind.BatteryWeak -> "Batterie schwach"
        HomeMaticErrorKind.BatteryEmpty -> "Batterie leer"
        HomeMaticErrorKind.ThermostatFault -> detail ?: "Ventilfehler"
    }
}

/** Battery voltage at or below this counts as empty (LOWBAT already trips around 2.1 V). */
internal const val BATTERY_EMPTY_VOLTS = 2.0

/** HomeMatic state suffixes the tile reads; every other state on a device is ignored. */
internal val HM_ERROR_SUFFIXES = setOf(
    "UNREACH", "LOWBAT", "LOW_BAT", "FAULT_REPORTING", "BATTERY_STATE", "OPERATING_VOLTAGE",
)

/** German labels for the thermostat FAULT_REPORTING enum (ioBroker hm-rpc value list). */
internal fun faultLabel(code: Int): String = when (code) {
    1 -> "Ventil dicht"
    2 -> "Justierbereich zu groß"
    3 -> "Justierbereich zu klein"
    4 -> "Kommunikationsfehler"
    6 -> "Batterie schwach"
    7 -> "Ventil-Position fehlerhaft"
    else -> "Fehler $code"
}

private val classicSerial = Regex("^[A-Z]{2}EQ\\d+$")
private val ipSerial = Regex("^[0-9A-F]{10,14}$")
private val typeToken = Regex("^[A-Z][A-Z0-9]*(-[A-Za-z0-9]+)+$")
private val datapointName = Regex("^[A-Z][A-Z0-9_]*$")

/** "Wohnzimmerlicht 1 HM-LC-Sw1-FM:0.LOWBAT" → "Wohnzimmerlicht 1"; "" when nothing is left. */
internal fun deviceName(rawName: String): String {
    val prefix = rawName.substringBefore(':').trim()
    val kept = prefix.split(" ").dropLastWhile { it.isEmpty() }.dropLastWhile {
        classicSerial.matches(it) || ipSerial.matches(it) || typeToken.matches(it) || datapointName.matches(it)
    }
    return kept.joinToString(" ")
}

/** Device id ("hm-rpc.0.OEQ0705048") of a state id like "hm-rpc.0.OEQ0705048.0.LOWBAT". */
internal fun deviceIdOf(stateId: String): String = stateId.split(".").take(3).joinToString(".")

/**
 * Active errors from ioBroker state values, deduped per device (LOWBAT exists on several
 * channels of one device) and sorted by kind, then device name.
 */
internal fun homeMaticErrors(states: Map<String, JsonElement>, names: Map<String, String>): List<HomeMaticError> {
    val errors = mutableListOf<HomeMaticError>()
    for ((id, value) in states) {
        val device = names[deviceIdOf(id)] ?: deviceIdOf(id).substringAfterLast('.')
        when (id.substringAfterLast('.')) {
            "UNREACH" -> if (value.flag()) errors += HomeMaticError(device, HomeMaticErrorKind.Unreachable)
            "LOWBAT", "LOW_BAT" -> if (value.flag()) errors += HomeMaticError(device, HomeMaticErrorKind.BatteryWeak)
            "FAULT_REPORTING" -> value.numberValue()?.let {
                if (it != 0.0) errors += HomeMaticError(device, HomeMaticErrorKind.ThermostatFault, faultLabel(it.toInt()))
            }
            // 0 V means "no battery datapoint" (mains-powered device), so only a real reading counts.
            "BATTERY_STATE", "OPERATING_VOLTAGE" -> value.numberValue()?.let {
                if (it in 0.5..BATTERY_EMPTY_VOLTS) errors += HomeMaticError(device, HomeMaticErrorKind.BatteryEmpty)
            }
        }
    }
    return errors.distinct().sortedWith(compareBy({ it.kind }, { it.device }))
}
