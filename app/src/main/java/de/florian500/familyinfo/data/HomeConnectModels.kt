package de.florian500.familyinfo.data

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Appliance type, from ioBroker's `general.type`. */
enum class ApplianceType { Washer, WasherDryer, Dishwasher }

/** Program phase shown as a unicode icon next to the remaining time. */
enum class AppliancePhase(val icon: String) {
    Wash("🫧"),
    Rinse("🚿"),
    Spin("🌀"),
    Dry("☀️"),
}

/** Operation states that mean "a program is running" (BSH.Common.EnumType.OperationState.*). */
private val RUNNING_STATES = setOf("Run", "DelayedStart", "Pause")

internal fun isRunning(operationState: String): Boolean =
    operationState.substringAfterLast(".") in RUNNING_STATES

internal fun parseType(raw: String): ApplianceType? = when (raw) {
    "Washer" -> ApplianceType.Washer
    "WasherDryer" -> ApplianceType.WasherDryer
    "Dishwasher" -> ApplianceType.Dishwasher
    else -> null
}

/**
 * shortcut: these appliances expose no ProcessPhase datapoint (ioBroker.homeconnect has the key
 * in its catalogue, but neither device sends it), so the phase is estimated from progress.
 * Upgrade to the real phase value once the adapter publishes it.
 */
internal fun phaseFor(type: ApplianceType?, progress: Int): AppliancePhase = when (type) {
    ApplianceType.Dishwasher -> if (progress < 70) AppliancePhase.Rinse else AppliancePhase.Dry
    ApplianceType.WasherDryer -> when {
        progress < 40 -> AppliancePhase.Wash
        progress < 60 -> AppliancePhase.Rinse
        progress < 80 -> AppliancePhase.Spin
        else -> AppliancePhase.Dry
    }
    else -> when {
        progress < 50 -> AppliancePhase.Wash
        progress < 75 -> AppliancePhase.Rinse
        else -> AppliancePhase.Spin
    }
}

private val clockFormat = DateTimeFormatter.ofPattern("HH:mm")

/** German label and severity for a HomeConnect event suffix (`events.<Event>`). */
internal fun homeConnectEvent(suffix: String): Pair<String, Severity> = when (suffix) {
    "BSH_Common_Event_ProgramAborted" -> "Programm abgebrochen" to Severity.Error
    "BSH_Common_Event_ProgramFinished" -> "Programm fertig" to Severity.Warning
    "Dishcare_Dishwasher_Event_SaltNearlyEmpty" -> "Salz fast leer" to Severity.Warning
    "Dishcare_Dishwasher_Event_RinseAidNearlyEmpty" -> "Klarspüler fast leer" to Severity.Warning
    "Dishcare_Dishwasher_Event_SmartFilterCleaningReminder" -> "Filter reinigen" to Severity.Warning
    "Dishcare_Dishwasher_Event_MachineCareAndFilterCleaningReminder" -> "Maschinenpflege / Filter reinigen" to Severity.Warning
    // shortcut: events the adapter adds later show their raw name as a hint; upgrade to fixed labels once one appears regularly.
    else -> suffix.substringAfter("Event_").replace("_", " ").replace(camelSplit, "$1 $2") to Severity.Warning
}

private val camelSplit = Regex("([a-z])([A-Z])")

private val modelToken = Regex("^[A-Z0-9]*\\d[A-Z0-9]*$")

/** ioBroker's `general.name` without the model token: "Waschmaschine WAV28G43" → "Waschmaschine". */
internal fun applianceName(raw: String): String =
    raw.trim().split(" ").dropLastWhile { modelToken.matches(it) }.joinToString(" ")

/** "noch 25 min" / "noch 1 h 20 min". */
internal fun remainingText(seconds: Int): String {
    val min = (seconds + 30) / 60
    return if (min >= 60) "noch ${min / 60}:${"%02d".format(min % 60)} h" else "noch $min min"
}

/** Clock time the program ends, e.g. "18:45"; with a day offset for multi-day runs, e.g. "16:57 (+2)". */
internal fun endTimeText(seconds: Int, now: LocalDateTime = LocalDateTime.now()): String {
    val end = now.plusSeconds(seconds.toLong())
    val days = java.time.temporal.ChronoUnit.DAYS.between(now.toLocalDate(), end.toLocalDate())
    return end.format(clockFormat) + if (days > 0) " (+$days)" else ""
}
