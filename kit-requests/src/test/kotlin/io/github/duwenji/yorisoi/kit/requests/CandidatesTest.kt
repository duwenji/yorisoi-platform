package io.github.duwenji.yorisoi.kit.requests

import io.github.duwenji.yorisoi.core.text.Words
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

class CandidatesTest {
    private val noon = LocalDateTime.of(2026, 12, 21, 12, 0) // Monday
    private val meal = Request.of(RequestKind.MEAL, Mover.WALK)

    private fun shop(id: String, distance: Double, hours: String?, vararg tags: Pair<String, String>) = Place(
        id = id, name = id, lat = 0.0, lon = 0.0, distanceM = distance,
        tags = buildMap {
            put("amenity", "restaurant")
            hours?.let { put("opening_hours", it) }
            putAll(tags)
        },
    )

    @Test
    fun `AC-4 open ones nearest first, then unknown, and no closed ones`() {
        val places = listOf(
            shop("closed-near", 50.0, "Mo-Fr 17:00-22:00"),
            shop("unknown-near", 80.0, null),
            shop("open-far", 600.0, "Mo-Su 11:00-15:00"),
            shop("open-near", 300.0, "24/7"),
            shop("unknown-far", 700.0, "Mo-Fr 11:00-sunset"),
        )
        val chosen = Candidates.choose(places, meal, noon)
        assertEquals(listOf("open-near", "open-far", "unknown-near", "unknown-far"), chosen.map { it.place.id })
        assertEquals(listOf(1, 2, 3, 4), chosen.map { it.number })
        assertEquals(OpenState.UNKNOWN, chosen[2].open)
    }

    @Test
    fun `out of range and failing a condition are left out`() {
        val ramen = Request.parse("meal", listOf("cuisine" to "ramen"), null, emptyList(), Mover.WALK)!!
        val places = listOf(
            shop("ramen", 100.0, "24/7", "cuisine" to "ramen;japanese"),
            shop("sushi", 50.0, "24/7", "cuisine" to "sushi"),
            shop("ramen-far", 900.0, "24/7", "cuisine" to "ramen"),
        )
        assertEquals(listOf("ramen"), Candidates.choose(places, ramen, noon).map { it.place.id })
        assertEquals(listOf("ramen", "ramen-far"), Candidates.choose(places, ramen.widened(), noon).map { it.place.id })
    }

    @Test
    fun `only the nearest of a chain is kept`() {
        val places = listOf(
            shop("a", 100.0, "24/7", "brand" to "牛丼チェーン"),
            shop("b", 200.0, "24/7", "brand" to "牛丼チェーン"),
            shop("c", 300.0, "24/7"),
        )
        assertEquals(listOf("a", "c"), Candidates.choose(places, meal, noon).map { it.place.id })
    }

    @Test
    fun `at most ten are shown`() {
        val places = (1..15).map { shop("s$it", it * 10.0, "24/7") }
        assertEquals(Candidates.SHOWN, Candidates.choose(places, meal, noon).size)
    }

    @Test
    fun `a facility has no hours and is offered with the open ones`() {
        val toilets = Request.of(RequestKind.TOILETS, Mover.WALK)
        val place = Place("t", null, 0.0, 0.0, 120.0, label = Words("トイレ", "toilets", "厕所", "화장실"))
        val chosen = Candidates.choose(listOf(place), toilets, noon)
        assertEquals(1, chosen.size)
        assertNull(chosen[0].open)
    }
}
