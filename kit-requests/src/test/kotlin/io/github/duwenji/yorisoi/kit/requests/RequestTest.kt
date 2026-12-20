package io.github.duwenji.yorisoi.kit.requests

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RequestTest {
    @Test
    fun `a button's request takes the mover's range`() {
        assertEquals(800, Request.of(RequestKind.MEAL, Mover.WALK).rangeM)
        assertEquals(2000, Request.of(RequestKind.MEAL, Mover.CYCLE).rangeM)
        assertEquals(1600, Request.of(RequestKind.MEAL, Mover.WALK).widened().rangeM)
    }

    @Test
    fun `the AI's answer keeps only known values`() {
        assertNull(Request.parse("taxi", emptyList(), null, emptyList(), Mover.WALK))
        assertNull(Request.parse(null, emptyList(), null, emptyList(), Mover.WALK))
        val r = Request.parse(
            "meal",
            listOf("cuisine" to "ramen", "cuisine" to "haggis", "cheap" to null, "wheelchair" to null, "wheelchair" to null),
            5, listOf(" 静か ", "", "静か"), Mover.WALK,
        )!!
        assertEquals(RequestKind.MEAL, r.kind)
        assertEquals(listOf(RequestCondition.Cuisine(CuisineKind.RAMEN), RequestCondition.Wheelchair), r.conditions)
        assertEquals(400, r.rangeM)
        assertEquals(listOf("静か"), r.unsupported)
    }

    @Test
    fun `minutes are bounded and follow the mover`() {
        assertEquals(60 * 80, Request.parse("cafe", emptyList(), 600, emptyList(), Mover.WALK)!!.rangeM)
        assertEquals(10 * 250, Request.parse("cafe", emptyList(), 10, emptyList(), Mover.CYCLE)!!.rangeM)
    }

    @Test
    fun `conditions read the OSM tags`() {
        assertTrue(RequestCondition.Takeaway.matches(mapOf("takeaway" to "only")))
        assertTrue(RequestCondition.NoSmoking.matches(mapOf("smoking" to "outside")))
        assertFalse(RequestCondition.NoSmoking.matches(mapOf("smoking" to "yes")))
        assertTrue(RequestCondition.Cuisine(CuisineKind.ITALIAN).matches(mapOf("cuisine" to "Pizza")))
        assertFalse(RequestCondition.Outdoor.matches(emptyMap()))
    }

    @Test
    fun `the kinds tell the errand layer's places`() {
        assertTrue(RequestKind.MEAL.matches(mapOf("amenity" to "fast_food", "name" to "バーガー")))
        assertFalse(RequestKind.MEAL.matches(mapOf("amenity" to "fast_food")))
        assertTrue(RequestKind.CAFE.matches(mapOf("shop" to "bakery", "name" to "パン屋")))
        assertTrue(RequestKind.STATION.matches(mapOf("railway" to "station", "name" to "浅草")))
        assertFalse(RequestKind.STATION.matches(mapOf("railway" to "station")))
        assertTrue(RequestKind.GROCERIES.matches(mapOf("amenity" to "pharmacy", "name" to "薬局")))
        assertTrue(RequestKind.SHOPPING.matches(mapOf("shop" to "department_store", "name" to "百貨店")))
        assertFalse(RequestKind.TOILETS.needsErrandLayer)
        assertTrue(RequestKind.REST.needsErrandLayer)
    }

    @Test
    fun `each app's buttons are those of the table, in its order`() {
        val walk = listOf("meal", "cafe", "convenience", "toilets", "drink", "rest", "station")
        assertEquals(walk, RequestKind.WALK.map { it.code })
        assertEquals(walk + listOf("tourist_info", "locker"), RequestKind.TRAVEL.map { it.code })
        assertEquals(
            listOf("meal", "cafe", "convenience", "toilets", "drink", "bike_shop", "pump", "bike_parking"),
            RequestKind.CYCLE.map { it.code },
        )
    }

    @Test
    fun `the facilities named are kit-geo's kinds`() {
        // kit-geo's FacilityKind; kit-geo checks the same list against its enum when it searches (X-2).
        val facilityKinds = setOf(
            "TOILETS", "DRINKING_WATER", "VENDING_MACHINE", "SHELTER", "BENCH", "BICYCLE_PARKING", "CONVENIENCE_STORE",
            "BICYCLE_SHOP", "BICYCLE_PUMP", "TOURIST_INFO", "LUGGAGE_LOCKER",
        )
        RequestKind.entries.forEach { assertTrue(it.name, facilityKinds.containsAll(it.facilities)) }
        RequestKind.entries.forEach { assertTrue(it.name, it.facilities.isNotEmpty() || it.needsErrandLayer) }
    }
}
