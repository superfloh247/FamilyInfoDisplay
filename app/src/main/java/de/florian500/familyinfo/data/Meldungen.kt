package de.florian500.familyinfo.data

/** How urgent a message is: a real fault, or a hint the appliance wants attention for. */
enum class Severity { Error, Warning }

/** One message on one device, ready to render (device already carries its type when known). */
data class Meldung(val device: String, val text: String, val severity: Severity)

/** HomeMatic error as a [Meldung]; unreachable and an empty battery are errors, the rest hints. */
fun HomeMaticError.toMeldung(): Meldung {
    val severity = when (kind) {
        HomeMaticErrorKind.Unreachable, HomeMaticErrorKind.BatteryEmpty -> Severity.Error
        HomeMaticErrorKind.BatteryWeak, HomeMaticErrorKind.ThermostatFault -> Severity.Warning
    }
    val deviceName = if (type != null) "$device ($type)" else device
    return Meldung(deviceName, label(), severity)
}

/** Both sources in one list: errors first, then device, then text; duplicates dropped. */
fun meldungen(homeMatic: List<HomeMaticError>, homeConnect: List<Meldung>): List<Meldung> =
    (homeMatic.map { it.toMeldung() } + homeConnect)
        .distinct()
        .sortedWith(compareBy({ it.severity }, { it.device }, { it.text }))
