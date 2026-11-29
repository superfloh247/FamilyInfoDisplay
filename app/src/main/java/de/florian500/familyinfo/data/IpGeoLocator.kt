package de.florian500.familyinfo.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

private const val TAG = "IpGeoLocator"
private val geoJson = Json { ignoreUnknownKeys = true }

@Serializable
private class IpGeoResponse(
    val latitude: Double? = null,
    val longitude: Double? = null,
)

/**
 * Coarse location from the device's public IP via ipwho.is (keyless, HTTPS).
 * Works on this tablet where the network location provider is disabled and GPS has no fix.
 */
suspend fun locateByIp(): GeoPoint? = withContext(Dispatchers.IO) {
    fetchGeo("https://ipwho.is/").also { Log.d(TAG, "locateByIp -> $it") }
}

private fun fetchGeo(url: String): GeoPoint? {
    val conn = URL(url).openConnection() as HttpURLConnection
    conn.connectTimeout = 10_000
    conn.readTimeout = 10_000
    return try {
        if (conn.responseCode != HttpURLConnection.HTTP_OK) {
            null
        } else {
            val body = conn.inputStream.bufferedReader().readText()
            val resp = geoJson.decodeFromString<IpGeoResponse>(body)
            if (resp.latitude != null && resp.longitude != null) GeoPoint(resp.latitude, resp.longitude) else null
        }
    } catch (e: Exception) {
        Log.w(TAG, "$url failed", e)
        null
    } finally {
        conn.disconnect()
    }
}