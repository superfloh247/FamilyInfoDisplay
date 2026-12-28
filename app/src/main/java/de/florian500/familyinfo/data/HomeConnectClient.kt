package de.florian500.familyinfo.data

import kotlinx.serialization.json.Json

private val json = Json { ignoreUnknownKeys = true }

/** Reads appliance states from the ioBroker RESTful adapter (`getBulk/<ids>/`). */
class HomeConnectClient(
    private val baseUrl: String,
    private val fetchText: suspend (url: String) -> String,
) {
    suspend fun status(deviceId: String): ApplianceStatus {
        val state = "$deviceId.status.BSH_Common_Status_OperationState"
        val type = "$deviceId.general.type"
        val progress = "$deviceId.programs.active.options.BSH_Common_Option_ProgramProgress"
        val remaining = "$deviceId.programs.active.options.BSH_Common_Option_RemainingProgramTime"
        val body = fetchText("$baseUrl/getBulk/${listOf(state, type, progress, remaining).joinToString(",")}/")
        val entries = json.decodeFromString<List<BulkEntry>>(body)

        fun value(id: String): String = entries.firstOrNull { it.id == id }?.value?.text() ?: ""

        val prog = value(progress).toIntOrNull()?.coerceIn(0, 100) ?: 0
        return ApplianceStatus(
            running = isRunning(value(state)),
            progress = prog,
            remainingSeconds = value(remaining).toIntOrNull()?.coerceAtLeast(0) ?: 0,
            phase = phaseFor(parseType(value(type)), prog),
        )
    }

    companion object {
        fun production(): HomeConnectClient = HomeConnectClient("http://maxi.fritz.box:8087") { url -> httpGet(url) }
    }
}
