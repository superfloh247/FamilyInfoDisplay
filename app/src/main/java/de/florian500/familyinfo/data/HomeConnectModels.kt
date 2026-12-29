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

/** Live status of one Home Connect appliance. */
data class ApplianceStatus(
    val running: Boolean,
    val progress: Int,
    val remainingSeconds: Int,
    val phase: AppliancePhase,
)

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
