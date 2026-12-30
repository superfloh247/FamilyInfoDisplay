package de.florian500.familyinfo.data

import kotlinx.serialization.json.JsonElement

/** Error kinds shown on the HomeMatic-Meldungen tile, in display order. */
enum class HomeMaticErrorKind {
    Unreachable, BatteryWeak, BatteryEmpty, ThermostatFault;

    /** German label; [detail] overrides the thermostat fallback. */
    fun label(detail: String?): String = when (this) {
        Unreachable -> "nicht erreichbar"
        BatteryWeak -> "Batterie schwach"
        BatteryEmpty -> "Batterie leer"
        ThermostatFault -> detail ?: "Ventilfehler"
    }
}

/** One active error on one HomeMatic device (already resolved to a display name). */
data class HomeMaticError(
    val device: String,
    val kind: HomeMaticErrorKind,
    val detail: String? = null,
    val type: String? = null,
) {
    fun label(): String = kind.label(detail)
}

/** Display name and device type of a HomeMatic device, parsed from the ioBroker object name. */
internal data class HmDevice(val name: String, val type: String?)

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

/**
 * German device type from the type token inside the ioBroker object name ("Bad HM-CC-RT-DN:0.UNREACH"
 * → "Thermostat"); null when the name carries no token or the type is unknown.
 * shortcut: only classic HomeMatic names carry a type token — Homematic IP objects have none, so those
 * devices stay without a type; upgrade if ioBroker ever exposes one.
 */
internal fun deviceType(rawName: String): String? {
    val token = rawName.substringBefore(':').trim().split(" ").lastOrNull { typeToken.matches(it) }
        ?.uppercase() ?: return null
    return when {
        token.contains("CC-RT") || token.contains("TC-IT") || token.contains("WTH") || token.contains("STH") -> "Thermostat"
        token.contains("SCO") || token.contains("SWD") || token.contains("SCI") -> "Fenstersensor"
        token.contains("SMO") || token.contains("SC-2") || token.contains("SEC-SC") -> "Rauchmelder"
        token.contains("PB-") || token.contains("WRC") || token.contains("RCV") -> "Wandtaster"
        token.contains("LC-SW") || token.contains("BDT") -> "Schalter"
        token.contains("WDS") || token.contains("TH-I") || token.contains("TH-O") -> "Thermometer"
        else -> null
    }
}

/** Device id ("hm-rpc.0.OEQ0705048") of a state id like "hm-rpc.0.OEQ0705048.0.LOWBAT". */
internal fun deviceIdOf(stateId: String): String = stateId.split(".").take(3).joinToString(".")

/**
 * Active errors from ioBroker state values, deduped per device (LOWBAT exists on several
 * channels of one device) and sorted by kind, then device name.
 */
internal fun homeMaticErrors(states: Map<String, JsonElement>, devices: Map<String, HmDevice>): List<HomeMaticError> {
    val errors = mutableListOf<HomeMaticError>()
    for ((id, value) in states) {
        val deviceId = deviceIdOf(id)
        val device = devices[deviceId]
        val name = device?.name ?: deviceId.substringAfterLast('.')
        val type = device?.type
        when (id.substringAfterLast('.')) {
            "UNREACH" -> if (value.flag()) errors += HomeMaticError(name, HomeMaticErrorKind.Unreachable, type = type)
            "LOWBAT", "LOW_BAT" -> if (value.flag()) errors += HomeMaticError(name, HomeMaticErrorKind.BatteryWeak, type = type)
            "FAULT_REPORTING" -> value.numberValue()?.let {
                if (it != 0.0) errors += HomeMaticError(name, HomeMaticErrorKind.ThermostatFault, faultLabel(it.toInt()), type)
            }
            // 0 V means "no battery datapoint" (mains-powered device), so only a real reading counts.
            "BATTERY_STATE", "OPERATING_VOLTAGE" -> value.numberValue()?.let {
                if (it in 0.5..BATTERY_EMPTY_VOLTS) errors += HomeMaticError(name, HomeMaticErrorKind.BatteryEmpty, type = type)
            }
        }
    }
    return errors.distinct().sortedWith(compareBy({ it.kind }, { it.device }))
}
