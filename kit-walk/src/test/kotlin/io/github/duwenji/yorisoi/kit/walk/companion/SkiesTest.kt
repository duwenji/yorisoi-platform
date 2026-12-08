package io.github.duwenji.yorisoi.kit.walk.companion

import io.github.duwenji.yorisoi.kit.geo.Poi
import io.github.duwenji.yorisoi.kit.geo.weather.Weather
import io.github.duwenji.yorisoi.kit.mood.Environment
import io.github.duwenji.yorisoi.kit.mood.TimeOfDay
import io.github.duwenji.yorisoi.kit.walk.guide.GuidePrompt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset
import io.github.duwenji.yorisoi.kit.mood.Skies

/** The sky and the weather the AI is told of (platform REQ-ENVIRONMENT F-2, F-10, F-11, F-16, F-17). */
class SkiesTest {
    private val tokyo = 35.6581 to 139.7414
    private val day = LocalDate.of(2026, 12, 22) // sunset 16:32
    private fun at(hour: Int, minute: Int = 0) = day.atTime(hour, minute).toInstant(ZoneOffset.ofHours(9))
    private val cloudy = Weather("くもり", 8.0, 0.0, code = 3)
    private val temple = Poi("node/1", "高徳院", 35.3168, 139.5357, "寺院", emptyMap())

    @Test
    fun `a narration is kept by the season, the light and the kind of sky`() {
        val skies = Skies(where = { tokyo })
        val noon = skies.at(cloudy, at(12))
        assertNotEquals(GuidePrompt.skyKey(noon), GuidePrompt.skyKey(skies.at(cloudy.copy(code = 61), at(12))))
        assertNotEquals(GuidePrompt.skyKey(noon), GuidePrompt.skyKey(skies.at(cloudy, at(18))))
        // Another hour of the same light and sky, or fog for cloud: the same narration.
        assertEquals(GuidePrompt.skyKey(noon), GuidePrompt.skyKey(skies.at(cloudy.copy(code = 45, temperatureC = 11.0), at(14))))
    }

    /** R-a: the record tells a narration made again only for the sky. */
    @Test
    fun `a narration kept under another sky is told apart`() {
        val skies = Skies(where = { tokyo })
        val noon = skies.at(cloudy, at(12))
        val rain = skies.at(cloudy.copy(code = 61), at(12))
        val base = "ja/operator/standard/node/1"
        val kept = listOf(base + GuidePrompt.skyKey(noon), "ja/operator/standard/node/2" + GuidePrompt.skyKey(rain))
        assertEquals(true, GuidePrompt.otherSky(kept, base + GuidePrompt.skyKey(rain), rain))
        assertEquals(false, GuidePrompt.otherSky(kept, "ja/operator/standard/node/3" + GuidePrompt.skyKey(rain), rain))
        assertEquals(false, GuidePrompt.otherSky(kept, base + GuidePrompt.skyKey(noon), noon))
    }

    @Test
    fun `the guide gets the season, the light and the kind of sky, and the tone only with them`() {
        val env: Environment = Skies(where = { tokyo }).at(cloudy, at(12))
        val vars = GuidePrompt.spotVars(temple, 30, sky = env, moodTone = true)
        assertEquals(listOf("冬", "明るい", "くもり", true), listOf(vars["season"], vars["daylight"], vars["sky"], vars["mood"]))
        assertNull(GuidePrompt.spotVars(temple, 30, sky = env)["mood"])
        val none = GuidePrompt.spotVars(temple, 30, moodTone = true)
        assertEquals(listOf(null, null, null, null), listOf(none["season"], none["daylight"], none["sky"], none["mood"]))
    }
}
