package de.florian500.familyinfo.data

import java.time.Duration
import java.time.ZonedDateTime

/**
 * Ms from [now] until the next listed minute slot; always > 0, so a read exactly on a slot
 * waits the full interval instead of fetching twice in the same slot.
 */
fun millisUntilSlot(now: ZonedDateTime, minutes: IntArray): Long {
    val next = minutes.firstOrNull { it > now.minute }
    val target = now.withMinute(next ?: minutes.first())
        .plusHours(if (next == null) 1 else 0)
        .withSecond(0)
        .withNano(0)
    return Duration.between(now, target).toMillis()
}
