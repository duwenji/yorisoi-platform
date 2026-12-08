package io.github.duwenji.yorisoi.kit.mood

import io.github.duwenji.yorisoi.kit.geo.Poi
import io.github.duwenji.yorisoi.kit.geo.weather.Weather
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

/** The sky and the weather the AI is told of (platform REQ-ENVIRONMENT F-2, F-10, F-11, F-16, F-17). */
class SkiesTest {
    private val tokyo = 35.6581 to 139.7414
    private val day = LocalDate.of(2026, 12, 22) // sunset 16:32
    private fun at(hour: Int, minute: Int = 0) = day.atTime(hour, minute).toInstant(ZoneOffset.ofHours(9))
    private val cloudy = Weather("くもり", 8.0, 0.0, code = 3)
    private val temple = Poi("node/1", "高徳院", 35.3168, 139.5357, "寺院", emptyMap())

    @Test
    fun `the time of day is the Sun's where the place is known, the clock's before`() {
        // 17:30 in winter is dark: night, not the clock's evening (AC-2).
        assertEquals(TimeOfDay.NIGHT, Skies(where = { tokyo }).at(null, at(17, 30)).time)
        assertEquals(TimeOfDay.EVENING, Skies(where = { null }).at(null, at(17, 30)).time)
    }

    @Test
    fun `the day's sun and each turn of the light are told once`() {
        val suns = mutableListOf<String>()
        val turns = mutableListOf<String>()
        val skies = Skies(where = { tokyo }, onSun = { suns += it.date.toString() }, onTurn = { turns += "${it.time.name}/${it.daylight.name}" })
        skies.watch(at(15, 0))
        skies.watch(at(15, 30))
        skies.watch(at(16, 0)) // evening from 15:02
        skies.watch(at(16, 40)) // past the sunset: twilight
        skies.watch(at(16, 41))
        assertEquals(listOf("2026-12-22"), suns)
        assertEquals(listOf("EVENING/BRIGHT", "EVENING/TWILIGHT"), turns)
        // A record started later still gets the day's sun (F-16).
        skies.forget()
        skies.watch(at(16, 42))
        assertEquals(listOf("2026-12-22", "2026-12-22"), suns)
    }

    /** AC-6: a narration made under one sky isn't told under another. */
    @Test
    fun `the season's song is chosen by the Sun's time of day`() {
        assertEquals("night", SongMoment.timeOfDay(Skies(where = { tokyo }).at(null, at(17, 30)).time))
        assertEquals("evening", SongMoment.timeOfDay(Skies(where = { null }).at(null, at(17, 30)).time))
    }

    /** F-10: the guide is told of no more than goes in its key. */
}
