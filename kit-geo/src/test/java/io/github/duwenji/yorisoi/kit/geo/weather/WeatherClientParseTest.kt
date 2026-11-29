package io.github.duwenji.yorisoi.kit.geo.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** REQ-ENVIRONMENT AC-3: Open-Meteo's answer with and without the items F-4 adds. */
class WeatherClientParseTest {
    private val full = """
        {"utc_offset_seconds":32400,
         "current":{"time":"2026-11-29T15:00","temperature_2m":11.4,"precipitation":0.0,"weather_code":3,
                    "apparent_temperature":7.2,"wind_speed_10m":5.3,"wind_gusts_10m":11.0,"wind_direction_10m":350},
         "minutely_15":{"time":["2026-11-29T15:15","2026-11-29T15:30"],"weather_code":[3,61],"precipitation":[0.0,0.4]},
         "daily":{"time":["2026-11-29"],"sunset":["2026-11-29T16:28"],"temperature_2m_max":[13.1],"temperature_2m_min":[6.4]}}
    """.trimIndent()

    @Test
    fun `reads the feel, the day's range and the wind`() {
        val w = WeatherClient().parse(full)
        assertEquals("くもり、気温11℃", w.toString())
        assertEquals(7.2, w.apparentC!!, 0.0)
        assertEquals(13.1, w.maxC!!, 0.0)
        assertEquals(6.4, w.minC!!, 0.0)
        assertEquals(Wind(5.3, 11.0, 350.0), w.wind)
        assertEquals("北からのやや強い風", w.wind!!.description)
        assertEquals(2, w.forecast.size)
    }

    @Test
    fun `works with only what it had before`() {
        val old = """
            {"utc_offset_seconds":32400,
             "current":{"time":"2026-11-29T15:00","temperature_2m":11.4,"precipitation":0.0,"weather_code":3},
             "daily":{"time":["2026-11-29"],"sunset":["2026-11-29T16:28"]}}
        """.trimIndent()
        val w = WeatherClient().parse(old)
        assertEquals("くもり", w.description)
        assertNull(w.apparentC)
        assertNull(w.maxC)
        assertNull(w.minC)
        assertNull(w.wind)
    }

    @Test
    fun `nulls in the answer are unknown`() {
        val withNulls = full
            .replace("\"apparent_temperature\":7.2", "\"apparent_temperature\":null")
            .replace("\"wind_speed_10m\":5.3", "\"wind_speed_10m\":null")
            .replace("\"temperature_2m_max\":[13.1]", "\"temperature_2m_max\":[null]")
        val w = WeatherClient().parse(withNulls)
        assertNull(w.apparentC)
        assertNull(w.wind)
        assertNull(w.maxC)
        assertEquals(6.4, w.minC!!, 0.0)
    }
}
