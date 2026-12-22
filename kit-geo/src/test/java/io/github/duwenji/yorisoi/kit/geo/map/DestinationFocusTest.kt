package io.github.duwenji.yorisoi.kit.geo.map

import io.github.duwenji.yorisoi.kit.geo.LatLon
import io.github.duwenji.yorisoi.kit.geo.RouteGeometry
import io.github.duwenji.yorisoi.kit.geo.WalkRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DestinationFocusTest {
    private val start = LatLon(35.0, 139.0)
    private fun north(m: Double) = RouteGeometry.destination(start, 0.0, m)
    private fun east(of: LatLon, m: Double) = RouteGeometry.destination(of, 90.0, m)

    private val shop = RouteTarget("node/9", "麺屋さくら", north(600.0).lat, north(600.0).lon, picked = true)
    private val street = WalkRoute(listOf(start, north(300.0), north(600.0)), 600.0, onPaths = true)
    private var route: RouteToSpot? = null
    private val focus = DestinationFocus { route }

    @Test
    fun `on the way only what lies along it, then at the place until the user leaves it`() {
        assertEquals(DestinationMode.Free, focus.mode(start))
        focus.on(DestinationEvent.Started(shop, 600.0, 0.0, onPaths = true))
        route = RouteToSpot(shop, street, start)
        val way = focus.mode(north(100.0)) as DestinationMode.OnTheWay
        assertTrue(way.along(east(north(200.0), 40.0)))
        assertFalse(way.along(east(north(200.0), 80.0)))

        focus.on(DestinationEvent.Arrived(shop, 300_000))
        assertEquals(DestinationMode.Stayed, focus.mode(north(590.0)))
        assertEquals(DestinationMode.Stayed, focus.mode(east(north(600.0), 45.0)))
        // 50 m away the talk is as always again, and stays so on coming back.
        assertEquals(DestinationMode.Free, focus.mode(east(north(600.0), 60.0)))
        assertEquals(DestinationMode.Free, focus.mode(north(600.0)))
    }

    @Test
    fun `before the way is found the straight line counts, and taking it off frees the talk`() {
        focus.on(DestinationEvent.Started(shop, 600.0, 0.0, onPaths = false))
        val way = focus.mode(start) as DestinationMode.OnTheWay
        assertTrue(way.along(east(north(300.0), 30.0)))
        focus.on(DestinationEvent.Ended(shop, DestinationEvent.EndReason.CLEARED))
        assertEquals(DestinationMode.Free, focus.mode(start))

        focus.on(DestinationEvent.Started(shop, 600.0, 0.0, onPaths = false))
        focus.on(DestinationEvent.Left(shop, 900.0))
        assertEquals(DestinationMode.Free, focus.mode(start))
    }

    @Test
    fun `the record names each span`() {
        assertEquals(null, DestinationModeRecord.why(DestinationMode.Free))
        assertEquals("on_the_way", DestinationModeRecord.why(DestinationMode.OnTheWay(listOf(start, north(10.0)))))
        assertEquals("stayed", DestinationModeRecord.why(DestinationMode.Stayed))
    }
}
