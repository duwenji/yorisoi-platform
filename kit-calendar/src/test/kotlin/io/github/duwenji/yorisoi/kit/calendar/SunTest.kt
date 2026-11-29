package io.github.duwenji.yorisoi.kit.calendar

import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class SunTest {
    private val jst = ZoneOffset.ofHours(9)

    /** The place 国立天文台「各地のこよみ」uses for Tokyo. */
    private val tokyoLat = 35.6581
    private val tokyoLon = 139.7414

    private fun at(date: LocalDate, hour: Int, minute: Int): Instant = date.atTime(hour, minute).toInstant(jst)

    private fun assertNear(expected: Instant, actual: Instant?, what: String) {
        requireNotNull(actual) { "$what is null" }
        val off = Duration.between(expected, actual).abs()
        assertTrue("$what: $actual is ${off.seconds}s from $expected", off <= Duration.ofMinutes(1))
    }

    /** REQ-ENVIRONMENT AC-1: 国立天文台 暦計算室「各地のこよみ」東京 2026 (s1306, s1312). */
    @Test
    fun `sunrise and sunset match the national observatory for Tokyo`() {
        val june = LocalDate.of(2026, 6, 21)
        Sun.on(june, tokyoLat, tokyoLon).let {
            assertNear(at(june, 4, 25), it.sunrise, "2026-06-21 sunrise")
            assertNear(at(june, 19, 0), it.sunset, "2026-06-21 sunset")
        }
        val december = LocalDate.of(2026, 12, 22)
        Sun.on(december, tokyoLat, tokyoLon).let {
            assertNear(at(december, 6, 47), it.sunrise, "2026-12-22 sunrise")
            assertNear(at(december, 16, 32), it.sunset, "2026-12-22 sunset")
        }
    }

    @Test
    fun `civil twilight brackets sunrise and sunset by about half an hour`() {
        for (date in listOf(LocalDate.of(2026, 6, 21), LocalDate.of(2026, 12, 22), LocalDate.of(2026, 3, 20))) {
            val sun = Sun.on(date, tokyoLat, tokyoLon)
            assertTrue(sun.isComplete)
            val morning = Duration.between(sun.dawn, sun.sunrise).toMinutes()
            val evening = Duration.between(sun.sunset, sun.dusk).toMinutes()
            assertTrue("$date dawn to sunrise $morning min", morning in 20..40)
            assertTrue("$date sunset to dusk $evening min", evening in 20..40)
        }
    }

    @Test
    fun `the times fall on the asked day`() {
        val date = LocalDate.of(2026, 11, 29)
        val sun = Sun.at(at(date, 23, 50), tokyoLat, tokyoLon)
        assertTrue(sun.date == date)
        listOf(sun.dawn, sun.sunrise, sun.sunset, sun.dusk).forEach {
            assertTrue("$it is on $date", it!!.atZone(jst).toLocalDate() == date)
        }
    }
}
