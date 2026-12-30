package de.florian500.familyinfo.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import java.net.HttpURLConnection
import java.net.URL

/** Lenient JSON for third-party payloads that add fields we don't model. */
internal val lenientJson = Json { ignoreUnknownKeys = true }

/** ioBroker RESTful adapter on the LAN (no auth). */
internal const val IOBROKER_URL = "http://maxi.fritz.box:8087"

/** One entry of the ioBroker RESTful `getBulk/<ids>/` response. */
@Serializable
internal class BulkEntry(val id: String = "", @SerialName("val") val value: JsonElement = JsonPrimitive(""))

internal fun JsonElement.text(): String = (this as? JsonPrimitive)?.contentOrNull ?: ""

internal fun JsonElement.flag(): Boolean = (this as? JsonPrimitive)?.booleanOrNull == true

internal fun JsonElement.numberValue(): Double? = (this as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()

/**
 * Plain GET against the ioBroker RESTful adapter on the LAN (no auth).
 * FQDN, not "maxi": Android's resolver ignores DNS search domains, so the single-label
 * LAN name only resolves for ping, not for HttpURLConnection.
 */
internal suspend fun httpGet(url: String, timeoutMs: Int = 10_000): String = withContext(Dispatchers.IO) {
    val conn = URL(url).openConnection() as HttpURLConnection
    conn.connectTimeout = timeoutMs
    conn.readTimeout = timeoutMs
    try {
        val code = conn.responseCode
        require(code == HttpURLConnection.HTTP_OK) { "HTTP $code" }
        conn.inputStream.bufferedReader().readText()
    } catch (e: Exception) {
        Log.e("Http", "GET failed: $url (${e.message})", e)
        throw e
    } finally {
        conn.disconnect()
    }
}
