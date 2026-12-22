package io.github.duwenji.yorisoi.kit.requests

import io.github.duwenji.yorisoi.core.text.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.LocalTime

class DestinationFactsTest {
    private val ramen = mapOf(
        "amenity" to "restaurant", "name" to "麺屋さくら", "cuisine" to "ramen", "opening_hours" to "Mo-Su 11:00-21:30",
        "payment:cash" to "only", "smoking" to "no", "takeaway" to "yes", "website" to "https://example.jp",
    )

    // AC-10: the introduction says what the place is, from the tags only.
    @Test
    fun `the introduction without the AI says what the place is`() {
        assertEquals("麺屋さくらは、ラーメンの店です。", DestinationFacts.intro("麺屋さくら", ramen, AppLanguage.JA))
        assertEquals("Sakura is a ramen place.", DestinationFacts.intro("Sakura", ramen, AppLanguage.EN))
        assertEquals("喫茶ひなたは、カフェです。", DestinationFacts.intro("喫茶ひなた", mapOf("amenity" to "cafe"), AppLanguage.JA))
        assertEquals("食堂は、飲食店です。", DestinationFacts.intro("食堂", mapOf("amenity" to "restaurant"), AppLanguage.JA))
        assertNull(DestinationFacts.intro("北千住駅", mapOf("railway" to "station"), AppLanguage.JA))
    }

    // F-28: the AI is asked only when the tags tell more than the name and the kind.
    @Test
    fun `the AI introduces only a place with more than its name and kind`() {
        assertFalse(DestinationFacts.hasGrounds(ramen))
        assertFalse(DestinationFacts.hasGrounds(mapOf("amenity" to "restaurant", "name" to "今半 別館", "name:en" to "IMAHAN", "payment:cash" to "only")))
        assertTrue(DestinationFacts.hasGrounds(ramen + ("start_date" to "1965")))
        assertTrue(DestinationFacts.hasGrounds(mapOf("amenity" to "cafe", "description" to "古民家を使った喫茶")))
    }

    // AC-10: what is said on arriving isn't given to the AI's introduction.
    @Test
    fun `the introduction is given no fact said on arriving`() {
        val given = DestinationFacts.forIntro(ramen)
        assertEquals(setOf("amenity", "name", "cuisine", "website"), given.keys)
    }

    // AC-10: on arriving, cash only and the closing time are said.
    @Test
    fun `on arriving what helps is said`() {
        val at = LocalDateTime.of(2026, 12, 22, 20, 45)
        assertEquals(
            listOf("閉まるのは 21 時 30 分です。", "支払いは現金だけです。", "禁煙です。", "持ち帰りもできます。"),
            DestinationFacts.arrival(ramen, at, AppLanguage.JA),
        )
        assertEquals(
            "麺屋さくらに着きました。閉まるのは 21 時 30 分です。支払いは現金だけです。禁煙です。持ち帰りもできます。",
            RequestLines.destinationArrived("麺屋さくら", DestinationFacts.arrival(ramen, at, AppLanguage.JA), AppLanguage.JA),
        )
        assertEquals(
            "Here's Sakura. It closes at 21:30. It takes cash only. It's non-smoking. Takeaway is available.",
            RequestLines.destinationArrived("Sakura", DestinationFacts.arrival(ramen, at, AppLanguage.EN), AppLanguage.EN),
        )
    }

    @Test
    fun `the closing time is said only within the hour`() {
        assertTrue(DestinationFacts.arrival(ramen, LocalDateTime.of(2026, 12, 22, 19, 0), AppLanguage.JA).none { it.startsWith("閉まる") })
        assertEquals(listOf("閉まるのは 2 時です。"), DestinationFacts.arrival(mapOf("opening_hours" to "Mo-Su 18:00-02:00"), LocalDateTime.of(2026, 12, 23, 1, 30), AppLanguage.JA))
    }

    @Test
    fun `how to pay is said from the payment tags`() {
        val at = LocalDateTime.of(2026, 12, 22, 12, 0)
        assertEquals(listOf("カードや電子決済が使えます。"), DestinationFacts.arrival(mapOf("payment:cash" to "yes", "payment:suica" to "yes"), at, AppLanguage.JA))
        assertEquals(listOf("支払いは現金だけです。"), DestinationFacts.arrival(mapOf("payment:cash" to "yes", "payment:credit_cards" to "no"), at, AppLanguage.JA))
        assertEquals(emptyList<String>(), DestinationFacts.arrival(mapOf("payment:cash" to "yes"), at, AppLanguage.JA))
        assertEquals(emptyList<String>(), DestinationFacts.arrival(mapOf("amenity" to "toilets"), at, AppLanguage.JA))
    }

    @Test
    fun `the closing time is read from the hours`() {
        assertEquals(LocalTime.of(14, 0), OpeningHours.closesAt("Mo-Fr 11:00-14:00,17:00-22:00", LocalDateTime.of(2026, 12, 22, 12, 0)))
        assertEquals(LocalTime.of(22, 0), OpeningHours.closesAt("Mo-Fr 11:00-14:00,17:00-22:00", LocalDateTime.of(2026, 12, 22, 21, 0)))
        assertNull(OpeningHours.closesAt("Mo-Fr 11:00-14:00", LocalDateTime.of(2026, 12, 22, 15, 0)))
        assertNull(OpeningHours.closesAt("24/7", LocalDateTime.of(2026, 12, 22, 15, 0)))
        assertNull(OpeningHours.closesAt("sunrise-sunset", LocalDateTime.of(2026, 12, 22, 15, 0)))
    }
}
