package de.florian500.familyinfo.data

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class OpenMeteoClientTest {

    private val expectedUrl =
        "https://api.open-meteo.com/v1/forecast?latitude=52.444476&longitude=13.675989" +
            "&current=temperature_2m&daily=temperature_2m_max,temperature_2m_min," +
            "precipitation_probability_max&hourly=weather_code,temperature_2m,precipitation&forecast_days=3&timezone=auto"

    // Recorded Open-Meteo response shape (v1/forecast, 2 days + 13 hourly codes).
    // current.time 2026-11-22T08:00 → TOMORROW mode → window ends 2026-11-23T20:00 inclusive.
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
          },
          "hourly": {
            "time": ["2026-11-22T08:00","2026-11-22T09:00","2026-11-22T10:00","2026-11-22T11:00",
                     "2026-11-22T12:00","2026-11-22T13:00","2026-11-22T14:00","2026-11-22T15:00",
                     "2026-11-22T16:00","2026-11-22T17:00","2026-11-22T18:00","2026-11-22T19:00",
                     "2026-11-22T20:00","2026-11-23T08:00","2026-11-23T19:00","2026-11-23T20:00",
                     "2026-11-23T21:00"],
            "weather_code": [1, 2, 3, 3, 2, 1, 0, 0, 1, 2, 3, 45, 56, 4, 5, 6, 7],
            "temperature_2m": [8.0, 8.5, 9.0, 9.5, 10.0, 10.5, 11.0, 11.5, 11.0, 10.5, 10.0, 9.5, 9.0, 3.0, 12.0, 13.0, 12.0],
            "precipitation": [0.0, 0.0, 0.1, 0.1, 0.0, 0.0, 0.0, 0.0, 0.2, 0.2, 0.0, 0.5, 0.5, 0.0, 0.1, 0.2, 0.3]
          }
        }
    """.trimIndent()

    private val nullRainJson = sampleJson.replace("\"precipitation_probability_max\": [40, 70]", "\"precipitation_probability_max\": [null, null]")

    @Test
    fun parses_recorded_response_and_requests_exact_url() = runTest {
        var requested: String? = null
        val client = OpenMeteoClient { url -> requested = url; sampleJson }
        val snap = client.forecast(52.444476, 13.675989, WeatherMode.TOMORROW)
        assertEquals(expectedUrl, requested)
        assertEquals(8.3, snap.currentTemp, 0.0001)
        assertEquals(DayForecast(5.2, 12.1, 40), snap.today)
        assertEquals(DayForecast(-2.4, 14.0, 70), snap.tomorrow)
        assertEquals(
            listOf(
                HourForecast(8, 1, 8.0, 0.0), HourForecast(9, 2, 8.5, 0.0),
                HourForecast(10, 3, 9.0, 0.1), HourForecast(11, 3, 9.5, 0.1),
                HourForecast(12, 2, 10.0, 0.0), HourForecast(13, 1, 10.5, 0.0),
                HourForecast(14, 0, 11.0, 0.0), HourForecast(15, 0, 11.5, 0.0),
                HourForecast(16, 1, 11.0, 0.2), HourForecast(17, 2, 10.5, 0.2),
                HourForecast(18, 3, 10.0, 0.0), HourForecast(19, 45, 9.5, 0.5),
                HourForecast(20, 56, 9.0, 0.5), HourForecast(8, 4, 3.0, 0.0),
                HourForecast(19, 5, 12.0, 0.1), HourForecast(20, 6, 13.0, 0.2),
            ),
            snap.nextHours,
        )
        assertEquals(true, snap.fetchedAtMillis > 0)
    }

    @Test
    fun truncated_hourly_arrays_yield_only_available_hours() = runTest {
        val truncatedJson = """
            {
              "current": { "time": "2026-11-22T08:00", "temperature_2m": 8.3 },
              "daily": {
                "time": ["2026-11-22", "2026-11-23"],
                "temperature_2m_max": [12.1, 14.0],
                "temperature_2m_min": [5.2, -2.4],
                "precipitation_probability_max": [40, 70]
              },
              "hourly": {
                "time": ["2026-11-22T08:00","2026-11-22T09:00","2026-11-22T10:00"],
                "weather_code": [1, 2, 3],
                "temperature_2m": [8.0, 8.5, 9.0],
                "precipitation": [0.0, 0.1, 0.0]
              }
            }
        """.trimIndent()
        val client = OpenMeteoClient { truncatedJson }
        val snap = client.forecast(52.444476, 13.675989, WeatherMode.TOMORROW)
        assertEquals(
            listOf(
                HourForecast(8, 1, 8.0, 0.0),
                HourForecast(9, 2, 8.5, 0.1),
                HourForecast(10, 3, 9.0, 0.0),
            ),
            snap.nextHours,
        )
    }

    @Test
    fun null_rain_probability_defaults_to_zero() = runTest {
        val client = OpenMeteoClient { nullRainJson }
        val snap = client.forecast(52.444476, 13.675989, WeatherMode.TOMORROW)
        assertEquals(0, snap.today.rainChance)
        assertEquals(0, snap.tomorrow.rainChance)
    }

    // 3 days of hourly data; current time 2026-11-22T18:00 → TOMORROW mode → window ends 2026-11-23T20:00 inclusive.
    private val multiDayJson = """
        {
          "current": { "time": "2026-11-22T18:00", "temperature_2m": 8.3 },
          "daily": {
            "time": ["2026-11-22", "2026-11-23", "2026-11-24"],
            "temperature_2m_max": [12.1, 14.0, 13.0],
            "temperature_2m_min": [5.2, -2.4, 1.0],
            "precipitation_probability_max": [40, 70, 10]
          },
          "hourly": {
            "time": ["2026-11-22T18:00","2026-11-22T19:00","2026-11-22T20:00",
                     "2026-11-23T00:00","2026-11-23T12:00","2026-11-23T20:00","2026-11-23T21:00",
                     "2026-11-24T08:00"],
            "weather_code": [1, 2, 3, 4, 5, 6, 7, 8],
            "temperature_2m": [8.0, 7.5, 7.0, 2.0, 9.0, 10.0, 9.0, 5.0],
            "precipitation": [0.0, 0.1, 0.2, 0.0, 0.3, 0.4, 0.5, 0.0]
          }
        }
    """.trimIndent()

    @Test
    fun tomorrow_mode_window_ends_at_tomorrow_20_inclusive() = runTest {
        val client = OpenMeteoClient { multiDayJson }
        val snap = client.forecast(52.444476, 13.675989, WeatherMode.TOMORROW)
        assertEquals(
            listOf(
                HourForecast(18, 1, 8.0, 0.0), HourForecast(19, 2, 7.5, 0.1), HourForecast(20, 3, 7.0, 0.2),
                HourForecast(0, 4, 2.0, 0.0), HourForecast(12, 5, 9.0, 0.3), HourForecast(20, 6, 10.0, 0.4),
            ),
            snap.nextHours,
        )
    }
}
