package io.github.duwenji.yorisoi.kit.requests

import io.github.duwenji.yorisoi.kit.requests.OpenState.CLOSED
import io.github.duwenji.yorisoi.kit.requests.OpenState.OPEN
import io.github.duwenji.yorisoi.kit.requests.OpenState.UNKNOWN
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class OpeningHoursTest {
    // 2026-12-21 is a Monday.
    private fun mon(h: Int, m: Int = 0) = LocalDateTime.of(2026, 12, 21, h, m)
    private fun sat(h: Int, m: Int = 0) = LocalDateTime.of(2026, 12, 26, h, m)

    @Test
    fun `AC-3 a weekday lunch place is open at noon and closed at three`() {
        assertEquals(OPEN, OpeningHours.stateAt("Mo-Fr 11:00-14:00", mon(12)))
        assertEquals(CLOSED, OpeningHours.stateAt("Mo-Fr 11:00-14:00", mon(15)))
        assertEquals(CLOSED, OpeningHours.stateAt("Mo-Fr 11:00-14:00", sat(12)))
    }

    @Test
    fun `AC-3 forms it can't read are unknown`() {
        for (value in listOf("Mo-Fr 10:00-sunset", "Mo-Fr 18:00+", "Jan-Mar Mo-Fr 10:00-17:00", "Mo-Fr", "\"by appointment\"", "", null)) {
            assertEquals(value, UNKNOWN, OpeningHours.stateAt(value, mon(12)))
        }
    }

    @Test
    fun `the end is exclusive and 24-7 is always open`() {
        assertEquals(CLOSED, OpeningHours.stateAt("Mo-Su 11:00-14:00", mon(14)))
        assertEquals(OPEN, OpeningHours.stateAt("Mo-Su 11:00-14:00", mon(11)))
        assertEquals(OPEN, OpeningHours.stateAt("24/7", mon(3)))
        assertEquals(OPEN, OpeningHours.stateAt("Mo-Su 00:00-24:00", mon(23, 59)))
    }

    @Test
    fun `several spans, lists of days and a later rule replacing an earlier`() {
        val v = "Mo-Sa 11:00-14:00,17:00-22:00; We off"
        assertEquals(OPEN, OpeningHours.stateAt(v, mon(18)))
        assertEquals(CLOSED, OpeningHours.stateAt(v, mon(15)))
        assertEquals(CLOSED, OpeningHours.stateAt(v, LocalDateTime.of(2026, 12, 23, 12, 0)))
        assertEquals(OPEN, OpeningHours.stateAt("Sa,Su 10:00-18:00", sat(10)))
    }

    @Test
    fun `a time past midnight runs into the next day`() {
        val v = "Mo-Sa 18:00-02:00"
        assertEquals(OPEN, OpeningHours.stateAt(v, mon(23)))
        // Sunday 01:00 is still Saturday's night.
        assertEquals(OPEN, OpeningHours.stateAt(v, LocalDateTime.of(2026, 12, 27, 1, 0)))
        // Monday 01:00: Sunday had no hours.
        assertEquals(CLOSED, OpeningHours.stateAt(v, mon(1)))
    }

    @Test
    fun `a range of days wraps past Sunday`() {
        assertEquals(OPEN, OpeningHours.stateAt("Sa-Mo 10:00-16:00", mon(12)))
        assertEquals(CLOSED, OpeningHours.stateAt("Sa-Mo 10:00-16:00", LocalDateTime.of(2026, 12, 22, 12, 0)))
    }

    @Test
    fun `public holidays follow the PH rule only on a holiday`() {
        val v = "Mo-Su 10:00-20:00; PH off"
        assertEquals(OPEN, OpeningHours.stateAt(v, mon(12)))
        assertEquals(CLOSED, OpeningHours.stateAt(v, mon(12), holiday = true))
        assertEquals(OPEN, OpeningHours.stateAt("Mo-Fr 09:00-17:00; Sa,PH 10:00-15:00", mon(12), holiday = true))
        assertEquals(CLOSED, OpeningHours.stateAt("Mo-Fr 09:00-17:00; Sa,PH 10:00-15:00", mon(16), holiday = true))
    }
}
