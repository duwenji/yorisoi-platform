package io.github.duwenji.yorisoi.kit.walk.guide

import io.github.duwenji.yorisoi.kit.geo.Geohash
import io.github.duwenji.yorisoi.kit.geo.Poi
import io.github.duwenji.yorisoi.kit.geo.SpotRef
import io.github.duwenji.yorisoi.kit.geo.SpotReferences
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Asking the relay for a spot's Wikipedia text (platform REQ-SPOT-REFERENCES F-29, R-6). */
class ReferencesTest {
    private val hall = Poi("node/1834911434", "浅草公会堂", 35.7126, 139.7952, "劇場", mapOf("name" to "浅草公会堂"), fromTile = true)
    private val text = ref(SpotRef.Source.WIKIPEDIA, "浅草公会堂は、東京都台東区浅草にある台東区立の公会堂である。")
    private val board = ref(SpotRef.Source.OSM_BOARD, "この地には浅草区役所が建てられていた。説明板の文はここまで続く。")

    private fun ref(source: SpotRef.Source, text: String) =
        SpotRef(source, SpotRef.Part.SUMMARY, text, "浅草公会堂", "Wikipedia", "https://ja.wikipedia.org/wiki/x", "CC-BY-SA-4.0", "2026-12-22")

    private class Asks(private val answer: suspend () -> List<SpotRef>) {
        val asked = mutableListOf<Pair<String, String>>()
        val ask: suspend (String, String) -> List<SpotRef> = { tile, spot -> asked += tile to spot; answer() }
    }

    private fun refs(layer: SpotReferences = SpotReferences.NONE, asks: Asks?, day: () -> LocalDate = { LocalDate.of(2026, 12, 22) }) =
        References({ layer }, ask = asks?.ask, today = day)

    @Test
    fun `a spot without a Wikipedia text is asked with its tile and id, and the text is used`() = runBlocking {
        val asks = Asks { listOf(text) }
        val r = refs(asks = asks)
        assertEquals(listOf(text.text), r.forGuide(hall).map { it.text })
        assertEquals(listOf(Geohash.encode(hall.lat, hall.lon, 5) to hall.id), asks.asked)
        // Kept: the next narration asks no more, and a reading of older tiles keeps it.
        assertEquals(listOf(text.text), r.forGuide(hall).map { it.text })
        assertEquals(1, asks.asked.size)
        assertTrue(r.current.hasWikipedia(hall))
    }

    @Test
    fun `a spot with a Wikipedia text, one from Overpass, or a build without a relay asks nothing`() = runBlocking {
        val asks = Asks { listOf(text) }
        val layer = SpotReferences(mapOf(hall.id to listOf(text)), emptyList())
        refs(layer, asks).forGuide(hall)
        refs(asks = asks).forGuide(hall.copy(fromTile = false))
        assertEquals(emptyList<Pair<String, String>>(), asks.asked)
        assertEquals(emptyList<SpotRef>(), refs(asks = null).forGuide(hall))
    }

    @Test
    fun `a board's text alone still asks, and the found text joins it`() = runBlocking {
        val asks = Asks { listOf(text) }
        val r = refs(SpotReferences(mapOf(hall.id to listOf(board)), emptyList()), asks)
        assertEquals(setOf(board.text, text.text), r.forGuide(hall).map { it.text }.toSet())
    }

    @Test
    fun `a spot is asked once a day, found or not`() = runBlocking {
        var day = LocalDate.of(2026, 12, 22)
        val asks = Asks { emptyList() }
        val r = refs(asks = asks, day = { day })
        r.forGuide(hall)
        r.forGuide(hall)
        assertEquals(1, asks.asked.size)
        day = day.plusDays(1)
        r.forGuide(hall)
        assertEquals(2, asks.asked.size)
    }

    @Test
    fun `an answer too late is used from then on`() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val asks = Asks { gate.await(); listOf(text) }
        val r = refs(asks = asks)
        assertEquals(emptyList<SpotRef>(), r.forGuide(hall, waitMs = 50))
        gate.complete(Unit)
        r.lookUp(hall)?.await()
        assertNull(r.lookUp(hall))
        assertEquals(listOf(text.text), r.forGuide(hall).map { it.text })
        assertEquals(1, asks.asked.size)
    }

    @Test
    fun `a failed ask leaves the layer's texts and is not asked again that day`() = runBlocking {
        val asks = Asks { throw IllegalStateException("refs_limit_reached") }
        val r = refs(SpotReferences(mapOf(hall.id to listOf(board)), emptyList()), asks)
        assertEquals(listOf(board.text), r.forGuide(hall).map { it.text })
        assertEquals(listOf(board.text), r.forGuide(hall).map { it.text })
        assertEquals(1, asks.asked.size)
    }
}
