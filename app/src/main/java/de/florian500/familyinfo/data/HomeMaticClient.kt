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
    private var names: Map<String, String> = emptyMap()

    suspend fun errors(): List<HomeMaticError> {
        val ids = json.decodeFromString<List<String>>(fetchText("$baseUrl/search?pattern=hm-rpc.*"))
        val errorIds = ids.filter { it.substringAfterLast('.') in HM_ERROR_SUFFIXES }
        if (errorIds.isEmpty()) return emptyList()
        val body = fetchText("$baseUrl/getBulk/${errorIds.joinToString(",")}/")
        val states = json.decodeFromString<List<BulkEntry>>(body).associate { it.id to it.value }
        if (names.isEmpty()) names = fetchNames()
        return homeMaticErrors(states, names)
    }

    /** Device display names from the state objects; fetched once and cached (names rarely change). */
    private suspend fun fetchNames(): Map<String, String> {
        val objects = json.decodeFromString<Map<String, JsonObject>>(fetchText("$baseUrl/objects?pattern=hm-rpc.*"))
        val names = mutableMapOf<String, String>()
        for ((id, obj) in objects) {
            val name = deviceName(obj["common"]?.jsonObject?.get("name")?.text() ?: "")
            if (name.isNotEmpty()) names.putIfAbsent(deviceIdOf(id), name)
        }
        return names
    }

    companion object {
        fun production(): HomeMaticClient = HomeMaticClient("http://maxi.fritz.box:8087") { url -> httpGet(url) }
    }
}
