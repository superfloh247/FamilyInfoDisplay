package de.florian500.familyinfo.data

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class OpenMeteoClientTest {

    private val expectedUrl =
        "https://api.open-meteo.com/v1/forecast?latitude=52.444476&longitude=13.675989" +
            "&current=temperature_2m&daily=temperature_2m_max,temperature_2m_min," +
            "precipitation_probability_max&forecast_days=2&timezone=auto"

    // Recorded Open-Meteo response shape (v1/forecast, 2 days)
    private val sampleJson = """
        {
          "latitude": 52.444476,
          "longitude": 13.675989,
          "current": { "time": "2026-11-22T08:00", "temperature_2m": 8.3 },
          "daily": {
            "time": ["2026-11-22", "2026-11-23"],
            "temperature_2m_max": [12.1, 14.0],
            "temperature_2m_min": [5.2, -2.4],
            "precipitation_probability_max": [40, 70]
          }
        }
    """.trimIndent()

    private val nullRainJson = sampleJson.replace("\"precipitation_probability_max\": [40, 70]", "\"precipitation_probability_max\": [null, null]")

    @Test
    fun parses_recorded_response_and_requests_exact_url() = runTest {
        var requested: String? = null
        val client = OpenMeteoClient { url -> requested = url; sampleJson }
        val snap = client.forecast(52.444476, 13.675989)
        assertEquals(expectedUrl, requested)
        assertEquals(8.3, snap.currentTemp, 0.0001)
        assertEquals(DayForecast(5.2, 12.1, 40), snap.today)
        assertEquals(DayForecast(-2.4, 14.0, 70), snap.tomorrow)
        assertEquals(true, snap.fetchedAtMillis > 0)
    }

    @Test
    fun null_rain_probability_defaults_to_zero() = runTest {
        val client = OpenMeteoClient { nullRainJson }
        val snap = client.forecast(52.444476, 13.675989)
        assertEquals(0, snap.today.rainChance)
        assertEquals(0, snap.tomorrow.rainChance)
    }
}
