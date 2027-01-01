package de.florian500.familyinfo.data

/** Reads appliance states from the ioBroker RESTful adapter (`getBulk/<ids>/`). */
class HomeConnectClient(
    private val baseUrl: String,
    private val fetchText: suspend (url: String) -> String,
) {
    /** Device names from ioBroker's `general.name`, fetched once per device and cached. */
    private var names: Map<String, String> = emptyMap()

    suspend fun status(deviceId: String): DeviceStatus {
        val state = "$deviceId.status.BSH_Common_Status_OperationState"
        val type = "$deviceId.general.type"
        val progress = "$deviceId.programs.active.options.BSH_Common_Option_ProgramProgress"
        val remaining = "$deviceId.programs.active.options.BSH_Common_Option_RemainingProgramTime"
        val body = fetchText("$baseUrl/getBulk/${listOf(state, type, progress, remaining).joinToString(",")}/")
        val entries = lenientJson.decodeFromString<List<BulkEntry>>(body)

        fun value(id: String): String = entries.firstOrNull { it.id == id }?.value?.text() ?: ""

        val prog = value(progress).toIntOrNull()?.coerceIn(0, 100) ?: 0
        return DeviceStatus(
            running = isRunning(value(state)),
            progress = prog,
            remainingSeconds = value(remaining).toIntOrNull()?.coerceAtLeast(0) ?: 0,
            phaseIcon = phaseFor(parseType(value(type)), prog).icon,
        )
    }

    /** Active HomeConnect notifications: `events.<Event>` states whose value is Present. */
    suspend fun messages(): List<Meldung> {
        val ids = lenientJson.decodeFromString<List<String>>(fetchText("$baseUrl/search?pattern=homeconnect.*"))
            .filter { it.split(".").getOrNull(3) == "events" }
        if (ids.isEmpty()) return emptyList()

        val present = lenientJson.decodeFromString<List<BulkEntry>>(fetchText("$baseUrl/getBulk/${ids.joinToString(",")}/"))
            .filter { it.value.text() == PRESENT }
        if (present.isEmpty()) return emptyList()

        val devices = present.map { it.id.split(".").take(3).joinToString(".") }.distinct()
        val missing = devices.filter { it !in names }
        if (missing.isNotEmpty()) {
            val fetched = lenientJson.decodeFromString<List<BulkEntry>>(
                fetchText("$baseUrl/getBulk/${missing.joinToString(",") { "$it.general.name" }}/"),
            )
            names += fetched.filter { it.value.text().trim().isNotEmpty() }
                .associate { it.id.substringBefore(".general.name") to it.value.text() }
        }

        return present.map { entry ->
            val deviceId = entry.id.split(".").take(3).joinToString(".")
            val raw = names[deviceId]
            val device = if (raw == null) deviceId.substringAfterLast('.') else applianceName(raw).ifEmpty { raw }
            val (text, severity) = homeConnectEvent(entry.id.substringAfterLast('.'))
            Meldung(device, text, severity)
        }
    }

    companion object {
        /** Only this enum value means "the notification is currently on the device". */
        private const val PRESENT = "BSH.Common.EnumType.EventPresentState.Present"

        fun production(): HomeConnectClient = HomeConnectClient(IOBROKER_URL) { url -> httpGet(url) }
    }
}
