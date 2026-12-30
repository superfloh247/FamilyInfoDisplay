package de.florian500.familyinfo.data

import android.util.Log
import kotlinx.serialization.Serializable

private const val TAG = "IpGeoLocator"

@Serializable
private class IpGeoResponse(
    val latitude: Double? = null,
    val longitude: Double? = null,
)

/**
 * Coarse location from the device's public IP via ipwho.is (keyless, HTTPS).
 * Works on this tablet where the network location provider is disabled and GPS has no fix.
 */
suspend fun locateByIp(): GeoPoint? =
    fetchGeo("https://ipwho.is/").also { Log.d(TAG, "locateByIp -> $it") }

/** Error policy here is "no location", not "throw" — the caller falls back to the device providers. */
private suspend fun fetchGeo(url: String): GeoPoint? = try {
    val resp = lenientJson.decodeFromString<IpGeoResponse>(httpGet(url))
    if (resp.latitude != null && resp.longitude != null) GeoPoint(resp.latitude, resp.longitude) else null
} catch (e: Exception) {
    Log.w(TAG, "$url failed", e)
    null
}
