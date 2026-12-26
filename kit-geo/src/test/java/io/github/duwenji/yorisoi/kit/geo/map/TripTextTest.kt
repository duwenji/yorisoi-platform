package io.github.duwenji.yorisoi.kit.geo.map

import io.github.duwenji.yorisoi.core.text.AppLanguage
import io.github.duwenji.yorisoi.core.text.Languages
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class TripTextTest {
    @After
    fun tearDown() {
        Languages.current = AppLanguage.JA
    }

    @Test
    fun `how long it took is in minutes under an hour`() {
        assertEquals("0分", tripDuration(59_000))
        assertEquals("16分", tripDuration(16 * 60_000))
        assertEquals("1時間5分", tripDuration(65 * 60_000))
        Languages.current = AppLanguage.EN
        assertEquals("1 h 5 min", tripDuration(65 * 60_000))
    }

    @Test
    fun `how far it was has one decimal`() {
        assertEquals("0.0km", tripKm(0.0))
        assertEquals("3.3km", tripKm(3_270.0))
    }
}
