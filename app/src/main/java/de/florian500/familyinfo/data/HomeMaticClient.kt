package de.florian500.familyinfo.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

private val json = Json { ignoreUnknownKeys = true }

/** Reads active HomeMatic errors from the ioBroker RESTful adapter (`search` + `getBulk`). */
class HomeMaticClient(
    private val baseUrl: String,
    private val fetchText: suspend (url: String) -> String,
) {
    private var devices: Map<String, HmDevice> = emptyMap()

    suspend fun errors(): List<HomeMaticError> {
        val ids = json.decodeFromString<List<String>>(fetchText("$baseUrl/search?pattern=hm-rpc.*"))
        val errorIds = ids.filter { it.substringAfterLast('.') in HM_ERROR_SUFFIXES }
        if (errorIds.isEmpty()) return emptyList()
        val body = fetchText("$baseUrl/getBulk/${errorIds.joinToString(",")}/")
        val states = json.decodeFromString<List<BulkEntry>>(body).associate { it.id to it.value }
        if (devices.isEmpty()) devices = fetchDevices()
        return homeMaticErrors(states, devices)
    }

    /** Device names and types from the state objects; fetched once and cached (names rarely change). */
    private suspend fun fetchDevices(): Map<String, HmDevice> {
        val objects = json.decodeFromString<Map<String, JsonObject>>(fetchText("$baseUrl/objects?pattern=hm-rpc.*"))
        val devices = mutableMapOf<String, HmDevice>()
        for ((id, obj) in objects) {
            val rawName = obj["common"]?.jsonObject?.get("name")?.text() ?: ""
            val name = deviceName(rawName)
            if (name.isNotEmpty()) devices.putIfAbsent(deviceIdOf(id), HmDevice(name, deviceType(rawName)))
        }
        return devices
    }

    companion object {
        fun production(): HomeMaticClient = HomeMaticClient("http://maxi.fritz.box:8087") { url -> httpGet(url) }
    }
}
