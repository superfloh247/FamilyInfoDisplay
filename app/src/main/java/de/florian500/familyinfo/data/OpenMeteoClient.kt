package de.florian500.familyinfo.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL
import java.time.ZonedDateTime

private const val TAG = "OpenMeteo"
private val json = Json { ignoreUnknownKeys = true }

@Serializable
private class CurrentResponse(
    val time: String? = null,
    val temperature_2m: Double? = null,
)

@Serializable
private class HourlyResponse(
    val time: List<String> = emptyList(),
    val weather_code: List<Int?> = emptyList(),
    val temperature_2m: List<Double?> = emptyList(),
    val precipitation: List<Double?> = emptyList(),
)

@Serializable
private class ForecastResponse(
    val current: CurrentResponse = CurrentResponse(),
    val daily: DailyResponse = DailyResponse(),
    val hourly: HourlyResponse = HourlyResponse(),
)

@Serializable
private class DailyResponse(
    val time: List<String> = emptyList(),
    val temperature_2m_max: List<Double?> = emptyList(),
    val temperature_2m_min: List<Double?> = emptyList(),
    val precipitation_probability_max: List<Int?> = emptyList(),
)

class OpenMeteoClient(private val fetchText: suspend (url: String) -> String) {

    suspend fun forecast(lat: Double, lon: Double): WeatherSnapshot {
        val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
            "&current=temperature_2m&daily=temperature_2m_max,temperature_2m_min," +
            "precipitation_probability_max&hourly=weather_code,temperature_2m,precipitation&forecast_days=3&timezone=auto"
        val body = fetchText(url)
        val resp = json.decodeFromString<ForecastResponse>(body)

        fun day(index: Int): DayForecast = DayForecast(
            tMin = resp.daily.temperature_2m_min.getOrNull(index) ?: 0.0,
            tMax = resp.daily.temperature_2m_max.getOrNull(index) ?: 0.0,
            rainChance = resp.daily.precipitation_probability_max.getOrNull(index) ?: 0,
        )

        // Anchor on the current LOCAL HOUR (not the exact minute) so the window starts at the
        // current hour. TODAY mode: next 12 hours. TOMORROW mode: until tomorrow 20:00 (inclusive).
        val anchor = resp.current.time?.take(13)?.plus(":00") ?: ""
        val start = resp.hourly.time.indexOfFirst { it >= anchor }
        val endExclusive = if (weatherMode(ZonedDateTime.now().hour) == WeatherMode.TODAY) {
            (start + 12).coerceAtMost(resp.hourly.time.size)
        } else {
            val tomorrow = resp.daily.time.getOrNull(1)
            if (tomorrow == null) {
                (start + 12).coerceAtMost(resp.hourly.time.size)
            } else {
                val cutoff = "${tomorrow}T20:00"
                resp.hourly.time.indexOfFirst { it > cutoff }.takeIf { it >= 0 } ?: resp.hourly.time.size
            }
        }
        val nextHours = if (start in resp.hourly.time.indices && endExclusive > start) {
            (start until endExclusive).mapNotNull { i ->
                val time = resp.hourly.time.getOrNull(i) ?: return@mapNotNull null
                HourForecast(
                    hour = time.substringAfter("T").substringBefore(":").toIntOrNull() ?: 0,
                    code = resp.hourly.weather_code.getOrNull(i) ?: 0,
                    temp = resp.hourly.temperature_2m.getOrNull(i) ?: 0.0,
                    precip = resp.hourly.precipitation.getOrNull(i) ?: 0.0,
                )
            }
        } else {
            emptyList()
        }

        return WeatherSnapshot(
            fetchedAtMillis = System.currentTimeMillis(),
            currentTemp = resp.current.temperature_2m ?: 0.0,
            today = day(0),
            tomorrow = day(1),
            nextHours = nextHours,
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
