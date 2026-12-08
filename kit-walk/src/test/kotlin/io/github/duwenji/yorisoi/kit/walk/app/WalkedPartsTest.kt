package io.github.duwenji.yorisoi.kit.walk.app

import io.github.duwenji.yorisoi.kit.walk.history.*

import io.github.duwenji.yorisoi.kit.geo.LatLon
import org.junit.Assert.assertEquals
import org.junit.Test

/** A walk's route without the parts gone by vehicle, for the frequent ways (platform RIDING R-5) and the map (R-9). */
class WalkedPartsTest {
    private val route = (0..9).map { LatLon(35.0 + it * 0.001, 139.0) }
    private fun walk(vararg rides: RouteSpan) = WalkRecord(1, 0, 1, 0.0, route, emptyList(), emptyList(), rides = rides.toList())

    @Test
    fun `a walk without a ride is one part`() {
        assertEquals(listOf(route), WalkApplication.walkedParts(walk()))
    }

    @Test
    fun `a ride cuts the route, each part keeping its ends`() {
        val parts = WalkApplication.walkedParts(walk(RouteSpan(2, 6)))
        assertEquals(listOf(route.subList(0, 3), route.subList(6, 10)), parts)
    }

    @Test
    fun `a ride to the end leaves the walk before it`() {
        assertEquals(listOf(route.subList(0, 4)), WalkApplication.walkedParts(walk(RouteSpan(3, 9))))
    }

    @Test
    fun `the map draws the rides apart, dashed, joined to the walk at their ends`() {
        val track = WalkTrack.of(route, listOf(RouteSpan(2, 6)))
        assertEquals(listOf(route.subList(0, 3), route.subList(6, 10)), track.walked)
        assertEquals(listOf(route.subList(2, 7)), track.rode)
        assertEquals(route, track.route)
    }

    @Test
    fun `a walk without a ride has nothing dashed`() {
        assertEquals(emptyList<List<LatLon>>(), WalkTrack.of(route, emptyList()).rode)
    }

    @Test
    fun `the record keeps its rides`() {
        val w = walk(RouteSpan(2, 6)).copy(ridingDistanceM = 4_200.0)
        val back = WalkJson.fromJson(WalkJson.toJson(w))
        assertEquals(w.rides, back.rides)
        assertEquals(4_200.0, back.ridingDistanceM, 0.0)
    }
}
