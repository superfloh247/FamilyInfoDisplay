package de.florian500.familyinfo.data

import kotlinx.serialization.json.Json

private val json = Json { ignoreUnknownKeys = true }

/** Live status of the Bambu 3D printer. */
data class PrinterStatus(
    val running: Boolean,
    val progress: Int,
    val remainingSeconds: Int,
)

/** Gcode states that mean a print is in progress (paused prints still count). */
private val PRINTING_STATES = setOf("RUNNING", "PAUSE")

internal fun isPrinting(gcodeState: String): Boolean = gcodeState.uppercase() in PRINTING_STATES

/**
 * `mc_remaining_time` arrives as "hours:minutes" (e.g. "47:41"); a plain integer is minutes.
 * Returns seconds, 0 when unparseable.
 */
internal fun parseRemainingTime(raw: String): Int {
    val parts = raw.trim().split(":")
    return when (parts.size) {
        2 -> {
            val hours = parts[0].toIntOrNull() ?: return 0
            val minutes = parts[1].toIntOrNull() ?: return 0
            (hours * 3600 + minutes * 60).coerceAtLeast(0)
        }
        1 -> (parts[0].toIntOrNull() ?: 0).coerceAtLeast(0) * 60
        else -> 0
    }
}

/** Reads printer states from the ioBroker RESTful adapter (`getBulk/<ids>/`). */
class BambuClient(
    private val baseUrl: String,
    private val fetchText: suspend (url: String) -> String,
) {
    suspend fun status(deviceId: String): PrinterStatus {
        val state = "$deviceId.gcode_state"
        val progress = "$deviceId.mc_percent"
        val remaining = "$deviceId.mc_remaining_time"
        val body = fetchText("$baseUrl/getBulk/${listOf(state, progress, remaining).joinToString(",")}/")
        val entries = json.decodeFromString<List<BulkEntry>>(body)

        fun value(id: String): String = entries.firstOrNull { it.id == id }?.value?.text() ?: ""

        return PrinterStatus(
            running = isPrinting(value(state)),
            progress = value(progress).toIntOrNull()?.coerceIn(0, 100) ?: 0,
            remainingSeconds = parseRemainingTime(value(remaining)),
        )
    }

    companion object {
        fun production(): BambuClient = BambuClient("http://maxi.fritz.box:8087") { url -> httpGet(url) }
    }
}
