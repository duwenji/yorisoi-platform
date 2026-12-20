package io.github.duwenji.yorisoi.kit.geo.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.osmdroid.util.BoundingBox

/** A request's candidates fitted below the cards over the map (REQ-REQUESTS F-10). */
class BelowCoveredTest {
    private val box = BoundingBox(35.72, 139.80, 35.71, 139.79)

    @Test
    fun `nothing covered leaves the box as it is`() {
        assertSame(box, belowCovered(box, 1000, 0))
    }

    @Test
    fun `the box grows north so it fits below the covered part`() {
        val grown = belowCovered(box, 1000, 400)
        assertEquals(35.71, grown.latSouth, 1e-9)
        // 600 of the 1000 pixels are left: the span is 1000 / 600 of the box's.
        assertEquals(35.71 + 0.01 * 1000 / 600, grown.latNorth, 1e-9)
        assertEquals(139.79, grown.lonWest, 1e-9)
        assertEquals(139.80, grown.lonEast, 1e-9)
    }

    @Test
    fun `at most half the height is given up`() {
        assertEquals(35.71 + 0.01 * 2, belowCovered(box, 1000, 900).latNorth, 1e-9)
    }
}
