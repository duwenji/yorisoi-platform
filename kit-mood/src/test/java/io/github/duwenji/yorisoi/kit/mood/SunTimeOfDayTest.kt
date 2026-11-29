package io.github.duwenji.yorisoi.kit.mood

import io.github.duwenji.yorisoi.kit.calendar.Sun
import io.github.duwenji.yorisoi.kit.calendar.SunTimes
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class SunTimeOfDayTest {
    private val jst = ZoneOffset.ofHours(9)
    private val december = LocalDate.of(2026, 12, 22)
    private val june = LocalDate.of(2026, 6, 21)
    private val winter = Sun.on(december, 35.6581, 139.7414)
    private val summer = Sun.on(june, 35.6581, 139.7414)

    private fun at(date: LocalDate, hour: Int, minute: Int): Instant = date.atTime(hour, minute).toInstant(jst)

    /** REQ-ENVIRONMENT AC-2. */
    @Test
    fun `a winter half past five is night and dark, a summer quarter to seven is evening and bright`() {
        assertEquals(TimeOfDay.NIGHT, TimeOfDay.of(at(december, 17, 30), winter))
        assertEquals(Daylight.DARK, Daylight.of(at(december, 17, 30), winter))
        assertEquals(TimeOfDay.EVENING, TimeOfDay.of(at(june, 18, 45), summer))
        assertEquals(Daylight.BRIGHT, Daylight.of(at(june, 18, 45), summer))
    }

    @Test
    fun `the time of day follows the Sun through a winter day`() {
        // Tokyo 2026-12-22: dawn ~6:20, sunrise 6:47, sunset 16:32, dusk ~16:59.
        assertEquals(TimeOfDay.LATE_NIGHT, TimeOfDay.of(at(december, 5, 30), winter))
        assertEquals(TimeOfDay.MORNING, TimeOfDay.of(at(december, 6, 30), winter))
        assertEquals(Daylight.TWILIGHT, Daylight.of(at(december, 6, 30), winter))
        assertEquals(TimeOfDay.MORNING, TimeOfDay.of(at(december, 9, 40), winter)) // before sunrise + 3 h
        assertEquals(TimeOfDay.DAY, TimeOfDay.of(at(december, 9, 50), winter))
        assertEquals(TimeOfDay.DAY, TimeOfDay.of(at(december, 14, 55), winter))
        assertEquals(TimeOfDay.EVENING, TimeOfDay.of(at(december, 15, 5), winter)) // sunset - 1.5 h
        assertEquals(TimeOfDay.EVENING, TimeOfDay.of(at(december, 16, 45), winter))
        assertEquals(Daylight.TWILIGHT, Daylight.of(at(december, 16, 45), winter))
        assertEquals(TimeOfDay.NIGHT, TimeOfDay.of(at(december, 22, 59), winter))
        assertEquals(TimeOfDay.LATE_NIGHT, TimeOfDay.of(at(december, 23, 0), winter))
    }

    @Test
    fun `a summer morning ends three hours after sunrise, before ten`() {
        // Sunrise 4:25, so sunrise + 3 h is 7:25: the earlier end wins.
        assertEquals(TimeOfDay.MORNING, TimeOfDay.of(at(june, 4, 0), summer))
        assertEquals(TimeOfDay.MORNING, TimeOfDay.of(at(june, 7, 20), summer))
        assertEquals(TimeOfDay.DAY, TimeOfDay.of(at(june, 7, 30), summer))
        assertEquals(TimeOfDay.NIGHT, TimeOfDay.of(at(june, 19, 45), summer))
    }

    @Test
    fun `without the Sun's times, the clock decides`() {
        val noon = at(december, 17, 30)
        assertEquals(TimeOfDay.EVENING, TimeOfDay.of(noon, null))
        assertEquals(Daylight.BRIGHT, Daylight.of(noon, null))
        val incomplete = SunTimes(december, null, null, null, null)
        assertEquals(TimeOfDay.EVENING, TimeOfDay.of(noon, incomplete))
        // Another day's times are not used.
        assertEquals(TimeOfDay.EVENING, TimeOfDay.of(noon, summer))
    }

    @Test
    fun `the mood takes the Sun's time of day`() {
        val mood = Mood.at(at(december, 17, 30), winter, Sky.CLEAR)
        assertEquals("冬の夜、晴れ", mood.summary)
    }
}
