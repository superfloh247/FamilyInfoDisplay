package de.florian500.familyinfo.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.net.HttpURLConnection
import java.net.URL

private const val TAG = "HomeConnect"
private val json = Json { ignoreUnknownKeys = true }

@Serializable
private class BulkEntry(val id: String = "", @SerialName("val") val value: JsonElement = JsonPrimitive(""))

private fun JsonElement.text(): String = (this as? JsonPrimitive)?.contentOrNull ?: ""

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
        // FQDN, not "maxi": Android's resolver ignores DNS search domains, so the
        // single-label LAN name only resolves for ping, not for HttpURLConnection.
        fun production(): HomeConnectClient = HomeConnectClient("http://maxi.fritz.box:8087") { url ->
            withContext(Dispatchers.IO) {
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.connectTimeout = 10_000
                conn.readTimeout = 10_000
                try {
                    val code = conn.responseCode
                    require(code == HttpURLConnection.HTTP_OK) { "HTTP $code" }
                    conn.inputStream.bufferedReader().readText()
                } catch (e: Exception) {
                    Log.e(TAG, "status fetch failed: $url (${e.message})", e)
                    throw e
                } finally {
                    conn.disconnect()
                }
            }
        }
    }
}
