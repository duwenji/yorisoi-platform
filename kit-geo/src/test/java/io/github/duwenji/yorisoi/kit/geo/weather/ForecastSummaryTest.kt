package io.github.duwenji.yorisoi.kit.geo.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ForecastSummaryTest {
    private val now = 1_000_000_000_000L
    private val slot = 15 * 60_000L

    /** Slots ending 15, 30, ... minutes from now, with these codes (and rain amounts). */
    private fun weather(code: Int, vararg slots: Pair<Int, Double>, mm: Double = 0.0) = Weather(
        WeatherCodes.describe(code), 15.0, mm, code = code,
        forecast = slots.mapIndexed { i, (c, p) -> ForecastSlot(now + (i + 1) * slot, c, p) },
    )

    private val dry = 2 to 0.0
    private val rain = 61 to 0.5

    @Test
    fun `rain starting`() {
        assertEquals("30分ほどで雨が降り出す予報", ForecastSummary.of(weather(2, dry, dry, rain, rain), now))
        assertEquals("まもなく雨が降り出す予報", ForecastSummary.of(weather(2, rain), now))
        assertEquals("1時間半ほどで雪が降り出す予報", ForecastSummary.of(weather(3, dry, dry, dry, dry, dry, dry, 73 to 0.3), now))
        assertEquals("30分ほどで雷雨になる予報", ForecastSummary.of(weather(3, dry, dry, 95 to 2.0), now))
    }

    @Test
    fun `rain stopping or getting heavy`() {
        assertEquals("1時間ほどで雨がやむ予報", ForecastSummary.of(weather(61, rain, rain, rain, rain, dry), now))
        assertEquals("30分ほどで雨が強まる予報", ForecastSummary.of(weather(61, rain, rain, 65 to 3.0), now))
        assertEquals("2時間ほどは雨が続く予報", ForecastSummary.of(weather(61, rain, rain), now))
    }

    @Test
    fun `no turn, and no forecast`() {
        assertEquals("2時間ほどは大きな変わりはない予報", ForecastSummary.of(weather(1, dry, dry, dry), now))
        assertNull(ForecastSummary.of(weather(1), now))
        // Slots already over don't count.
        assertNull(ForecastSummary.of(weather(1, rain).copy(forecast = listOf(ForecastSlot(now, 61, 1.0))), now))
    }

    @Test
    fun `how soon, in words`() {
        assertEquals("まもなく", ForecastSummary.soon(5))
        assertEquals("20分ほどで", ForecastSummary.soon(15))
        assertEquals("50分ほどで", ForecastSummary.soon(45))
        assertEquals("1時間ほどで", ForecastSummary.soon(60))
        assertEquals("1時間半ほどで", ForecastSummary.soon(90))
        assertEquals("2時間ほどで", ForecastSummary.soon(105))
    }
}
