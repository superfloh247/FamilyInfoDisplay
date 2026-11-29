package de.florian500.familyinfo.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

private const val TAG = "OpenMeteo"
private val json = Json { ignoreUnknownKeys = true }

@Serializable
private class CurrentResponse { val temperature_2m: Double? = null }

@Serializable
private class DailyResponse(
    val time: List<String> = emptyList(),
    val temperature_2m_max: List<Double?> = emptyList(),
    val temperature_2m_min: List<Double?> = emptyList(),
    val precipitation_probability_max: List<Int?> = emptyList(),
)

@Serializable
private class ForecastResponse(
    val current: CurrentResponse = CurrentResponse(),
    val daily: DailyResponse = DailyResponse(),
)

class OpenMeteoClient(private val fetchText: suspend (url: String) -> String) {

    suspend fun forecast(lat: Double, lon: Double): WeatherSnapshot {
        val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
            "&current=temperature_2m&daily=temperature_2m_max,temperature_2m_min," +
            "precipitation_probability_max&forecast_days=2&timezone=auto"
        val body = fetchText(url)
        val resp = json.decodeFromString<ForecastResponse>(body)

        fun day(index: Int): DayForecast = DayForecast(
            tMin = resp.daily.temperature_2m_min.getOrNull(index) ?: 0.0,
            tMax = resp.daily.temperature_2m_max.getOrNull(index) ?: 0.0,
            rainChance = resp.daily.precipitation_probability_max.getOrNull(index) ?: 0,
        )

        return WeatherSnapshot(
            fetchedAtMillis = System.currentTimeMillis(),
            currentTemp = resp.current.temperature_2m ?: 0.0,
            today = day(0),
            tomorrow = day(1),
        )
    }

    companion object {
        fun production(): OpenMeteoClient = OpenMeteoClient { url ->
            withContext(Dispatchers.IO) {
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.connectTimeout = 15_000
                conn.readTimeout = 15_000
                Log.d(TAG, "GET " + url.take(120))
                try {
                    val code = conn.responseCode
                    Log.d(TAG, "responseCode=$code")
                    require(code == HttpURLConnection.HTTP_OK) { "HTTP $code" }
                    val body = conn.inputStream.bufferedReader().readText()
                    Log.d(TAG, "body=" + body.take(160))
                    body
                } catch (e: Exception) {
                    Log.e(TAG, "forecast fetch failed", e)
                    throw e
                } finally {
                    conn.disconnect()
                }
            }
        }
    }
}
