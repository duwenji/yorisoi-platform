package io.github.duwenji.yorisoi.kit.geo.map

import io.github.duwenji.yorisoi.kit.geo.Facility
import io.github.duwenji.yorisoi.kit.geo.FacilityKind
import io.github.duwenji.yorisoi.kit.geo.LatLon
import io.github.duwenji.yorisoi.kit.geo.RouteGeometry
import io.github.duwenji.yorisoi.kit.geo.WalkRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DestinationTrackerTest {
    private val start = LatLon(35.0, 139.0)
    private fun north(m: Double) = RouteGeometry.destination(start, 0.0, m)

    // A shop 600 m north, along a straight street.
    private val shop = RouteTarget("node/9", "麺屋さくら", north(600.0).lat, north(600.0).lon, picked = true)
    private val street = WalkRoute(listOf(start, north(300.0), north(600.0)), 600.0, onPaths = true)
    private var now = 0L
    private val tracker = DestinationTracker(clock = { now })

    private fun kinds(events: List<DestinationEvent>) = events.map { it::class.simpleName }

    @Test
    fun `the four turns of a way come once each`() {
        val started = tracker.found(shop, street, start).single() as DestinationEvent.Started
        assertEquals(600.0, started.leftM, 1.0)
        assertEquals(0.0, started.bearingDeg, 1.0)
        assertTrue(tracker.moved(street, north(200.0)).isEmpty())
        assertEquals(listOf("Halfway"), kinds(tracker.moved(street, north(320.0))))
        assertTrue(tracker.moved(street, north(350.0)).isEmpty())
        val near = tracker.moved(street, north(520.0)).single() as DestinationEvent.Near
        assertEquals(80.0, near.leftM, 1.0)
        assertTrue(tracker.moved(street, north(560.0)).isEmpty())
        now = 7 * 60_000L
        assertEquals(7 * 60_000L, (tracker.arrived(shop) as DestinationEvent.Arrived).tookMs)
        assertNull(tracker.target)
    }

    @Test
    fun `a short way has no halfway turn, and one already near has no near turn`() {
        val close = RouteTarget("node/3", "コンビニ", north(300.0).lat, north(300.0).lon, picked = true)
        val way = WalkRoute(listOf(start, north(300.0)), 300.0, onPaths = true)
        tracker.found(close, way, start)
        assertEquals(listOf("Near"), kinds(tracker.moved(way, north(220.0))))

        val nextDoor = RouteTarget("node/4", "トイレ", north(60.0).lat, north(60.0).lon, picked = true)
        val short = WalkRoute(listOf(start, north(60.0)), 60.0, onPaths = true)
        assertEquals(listOf("Ended", "Started"), kinds(tracker.found(nextDoor, short, start)))
        assertTrue(tracker.moved(short, north(30.0)).isEmpty())
    }

    @Test
    fun `going the other way ends the way`() {
        tracker.found(shop, street, start)
        val back = RouteGeometry.destination(start, 180.0, 320.0)
        val left = tracker.moved(WalkRoute.straight(back, shop.at), back).single()
        assertTrue(left is DestinationEvent.Left)
        assertNull(tracker.target)
    }

    @Test
    fun `straying is said at most every two minutes`() {
        tracker.found(shop, street, start)
        val off = RouteGeometry.destination(north(100.0), 90.0, 50.0)
        val again = WalkRoute.straight(off, shop.at)
        assertTrue(tracker.rerouted(shop, again, off) is DestinationEvent.Rerouted)
        now += 60_000L
        assertNull(tracker.rerouted(shop, again, off))
        now += 61_000L
        assertTrue(tracker.rerouted(shop, again, off) is DestinationEvent.Rerouted)
    }

    @Test
    fun `walking away, straying from each way found, ends the way`() {
        tracker.found(shop, street, start)
        val away = RouteGeometry.destination(start, 180.0, 150.0)
        assertTrue(tracker.rerouted(shop, WalkRoute.straight(away, shop.at), away) is DestinationEvent.Rerouted)
        val farther = RouteGeometry.destination(start, 180.0, 350.0)
        assertTrue(tracker.rerouted(shop, WalkRoute.straight(farther, shop.at), farther) is DestinationEvent.Left)
        assertNull(tracker.target)
    }

    @Test
    fun `only a place the user picked is a destination`() {
        val suggested = RouteTarget("node/5", "八幡宮", north(500.0).lat, north(500.0).lon)
        assertTrue(tracker.found(suggested, street, start).isEmpty())
        val toilet = RouteTarget.of(Facility("node/6", FacilityKind.TOILETS, north(500.0).lat, north(500.0).lon, null))
        assertEquals(listOf("Started"), kinds(tracker.found(toilet, street, start)))
        assertEquals(DestinationEvent.EndReason.CLEARED, (tracker.ended(DestinationEvent.EndReason.CLEARED) as DestinationEvent.Ended).reason)
        assertNull(tracker.ended(DestinationEvent.EndReason.CLEARED))
    }

    @Test
    fun `what is left is measured along the way`() {
        // An L-shaped way: 300 m north, then 400 m east.
        val corner = north(300.0)
        val end = RouteGeometry.destination(corner, 90.0, 400.0)
        val way = listOf(start, corner, end)
        assertEquals(700.0, RouteGeometry.remainingM(start, way), 2.0)
        assertEquals(500.0, RouteGeometry.remainingM(north(200.0), way), 2.0)
        assertEquals(200.0, RouteGeometry.remainingM(RouteGeometry.destination(corner, 90.0, 200.0), way), 2.0)
    }
}
