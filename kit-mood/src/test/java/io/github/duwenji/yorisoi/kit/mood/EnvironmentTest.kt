package io.github.duwenji.yorisoi.kit.mood

import io.github.duwenji.yorisoi.kit.calendar.Sun
import io.github.duwenji.yorisoi.kit.geo.weather.ForecastSlot
import io.github.duwenji.yorisoi.kit.geo.weather.Weather
import io.github.duwenji.yorisoi.kit.geo.weather.Wind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class EnvironmentTest {
    private val jst = ZoneOffset.ofHours(9)
    private val day = LocalDate.of(2026, 12, 22)
    private val sun = Sun.on(day, 35.6581, 139.7414) // sunset 16:32
    private fun at(hour: Int, minute: Int): Instant = day.atTime(hour, minute).toInstant(jst)

    private fun weather(now: Instant) = Weather(
        "くもり", 8.0, 0.0, code = 3,
        forecast = listOf(ForecastSlot(now.toEpochMilli() + 15 * 60_000L, 3, 0.0), ForecastSlot(now.toEpochMilli() + 30 * 60_000L, 61, 0.5)),
        apparentC = 4.6, maxC = 11.2, minC = 3.4, wind = Wind(6.0, 9.0, 0.0),
    )

    @Test
    fun `the companion's values`() {
        val now = at(15, 50)
        val vars = Environment(now, sun, weather(now)).companionVars(headingDeg = 0.0)
        assertEquals("夕方", vars["time_of_day"])
        assertEquals("明るい", vars["daylight"])
        assertEquals("くもり、気温8℃", vars["weather"])
        assertEquals("5", vars["feels_c"])
        assertEquals("20分ほどで雨が降り出す予報", vars["forecast"])
        assertEquals("日の入り 16:32、あと約40分", vars["sun_event"])
        assertEquals("11", vars["max_c"])
        assertEquals("3", vars["min_c"])
        assertEquals("北からのやや強い風", vars["wind"])
        assertEquals("向かい風", vars["relative_wind"])
    }

    @Test
    fun `values left out when not worth saying or not known`() {
        val now = at(12, 0)
        val near = weather(now).copy(apparentC = 7.0)
        val vars = Environment(now, sun, near).companionVars()
        assertNull(vars["feels_c"]) // within 3℃ of the temperature
        assertNull(vars["sun_event"]) // sunset more than two hours away
        assertNull(vars["relative_wind"]) // no heading
        val noWeather = Environment(now, sun, null).companionVars()
        assertEquals("昼", noWeather["time_of_day"])
        assertNull(noWeather["weather"])
        assertNull(noWeather["forecast"])
        assertNull(noWeather["wind"])
    }

    @Test
    fun `the day before noon is told as such`() {
        assertEquals("昼前", Environment(at(10, 41), sun, null).companionVars()["time_of_day"])
        assertEquals("昼前", Environment(at(11, 59), sun, null).companionVars()["time_of_day"])
        assertEquals("昼", Environment(at(12, 0), sun, null).companionVars()["time_of_day"])
        assertEquals("朝", Environment(at(9, 0), sun, null).companionVars()["time_of_day"])
    }

    @Test
    fun `sunrise is mentioned before it comes`() {
        val now = at(6, 5)
        assertEquals("日の出 6:47、あと約40分", Environment(now, sun, null).companionVars()["sun_event"])
        assertEquals("深夜", Environment(now, sun, null).companionVars()["time_of_day"])
    }

    /** REQ-ENVIRONMENT F-10, AC-6. */
    @Test
    fun `the guide gets the season, the light and the kind of sky, and its cache key changes with them`() {
        val noon = Environment(at(12, 0), sun, weather(at(12, 0)))
        assertEquals(mapOf("season" to "冬", "daylight" to "明るい", "sky" to "くもり"), noon.guideVars())
        val rain = Environment(at(12, 0), sun, weather(at(12, 0)).copy(code = 61))
        val night = Environment(at(18, 0), sun, weather(at(18, 0)))
        assertNotEquals(noon.guideKey, rain.guideKey)
        assertNotEquals(noon.guideKey, night.guideKey)
        // Fog counts as cloudy, so the cache still holds.
        assertEquals(noon.guideKey, Environment(at(13, 0), sun, weather(at(13, 0)).copy(code = 45)).guideKey)
    }

    @Test
    fun `the day's sun is worked out once a day`() {
        val daily = DailySun()
        val first = daily.at(at(9, 0), 35.6581, 139.7414)
        assertSame(first, daily.at(at(15, 0), 35.66, 139.75))
        assertNotEquals(first.date, daily.at(at(9, 0).plusSeconds(86_400), 35.6581, 139.7414).date)
    }
}
