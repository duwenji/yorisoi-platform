package io.github.duwenji.yorisoi.kit.geo.map

import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.TileSystemWebMercator

/** The user or a picked spot, shown below the cards over the map instead of under them. */
class CenterBelowCoveredTest {
    private val point = GeoPoint(35.7147, 139.7967)
    private val world = 256.0 * (1 shl 17)

    /** Where [point] is on the screen, in pixels right of and below the middle of a map centered on [center]. */
    private fun onScreen(center: GeoPoint, orientation: Float): Pair<Double, Double> {
        val tiles = TileSystemWebMercator()
        val x = (tiles.getX01FromLongitude(point.longitude, true) - tiles.getX01FromLongitude(center.longitude, true)) * world
        val y = (tiles.getY01FromLatitude(point.latitude, true) - tiles.getY01FromLatitude(center.latitude, true)) * world
        val turn = Math.toRadians(orientation.toDouble())
        return x * cos(turn) - y * sin(turn) to x * sin(turn) + y * cos(turn)
    }

    @Test
    fun `nothing covered centers the place itself`() {
        assertSame(point, centerBelowCovered(point, world, 0f, 0))
    }

    @Test
    fun `the place is half the covered height below the middle, however the map is turned`() {
        for (orientation in listOf(0f, -90f, -200f, 45f)) {
            val (right, below) = onScreen(centerBelowCovered(point, world, orientation, 600), orientation)
            assertEquals(0.0, right, 0.01)
            assertEquals(300.0, below, 0.01)
        }
    }

    @Test
    fun `north up, the map's center is north of the place`() {
        val center = centerBelowCovered(point, world, 0f, 600)
        assertEquals(point.longitude, center.longitude, 1e-9)
        assert(center.latitude > point.latitude)
    }
}
