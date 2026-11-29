package io.github.duwenji.yorisoi.kit.geo.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WindTest {
    @Test
    fun `levels by speed and gusts`() {
        assertEquals(WindLevel.CALM, Wind(2.9).level)
        assertEquals(WindLevel.MODERATE, Wind(3.0).level)
        assertEquals(WindLevel.MODERATE, Wind(7.9, gustMs = 12.9).level)
        assertEquals(WindLevel.STRONG, Wind(8.0).level)
        assertEquals(WindLevel.STRONG, Wind(5.0, gustMs = 13.0).level)
    }

    @Test
    fun `described by where it blows from, without m per s`() {
        assertEquals("北からのやや強い風", Wind(5.0, fromDeg = 10.0).description)
        assertEquals("南西からの強い風", Wind(9.0, fromDeg = 225.0).description)
        assertEquals("やや強い風", Wind(5.0).description)
        assertEquals("風はおだやか", Wind(1.0, fromDeg = 90.0).description)
    }

    /** REQ-ENVIRONMENT AC-4. */
    @Test
    fun `head, tail and cross wind going north`() {
        assertEquals(RelativeWind.HEAD, Wind(5.0, fromDeg = 0.0).relativeTo(0.0))
        assertEquals(RelativeWind.HEAD, Wind(5.0, fromDeg = 340.0).relativeTo(10.0))
        assertEquals(RelativeWind.TAIL, Wind(5.0, fromDeg = 180.0).relativeTo(0.0))
        assertEquals(RelativeWind.CROSS, Wind(5.0, fromDeg = 90.0).relativeTo(0.0))
        // Stopped (no heading), calm, or no direction: nothing.
        assertNull(Wind(5.0, fromDeg = 0.0).relativeTo(null))
        assertNull(Wind(2.0, fromDeg = 0.0).relativeTo(0.0))
        assertNull(Wind(5.0).relativeTo(0.0))
    }
}
