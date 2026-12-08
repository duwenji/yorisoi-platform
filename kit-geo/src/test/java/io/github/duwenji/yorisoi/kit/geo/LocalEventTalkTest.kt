package io.github.duwenji.yorisoi.kit.geo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class LocalEventTalkTest {
    @Test
    fun `dates and times are given as the open data has them`() {
        val d = { m: Int, day: Int -> LocalDate.of(2026, m, day) }
        assertEquals("今日（11月21日）", LocalEventTalk.whenText(d(11, 21), d(11, 21), d(11, 21)))
        assertEquals("11月20日から23日まで（今日は2日目）", LocalEventTalk.whenText(d(11, 20), d(11, 23), d(11, 21)))
        assertEquals("11月30日から12月2日まで（今日は2日目）", LocalEventTalk.whenText(d(11, 30), d(12, 2), d(12, 1)))
        assertEquals("9:00〜12:00", LocalEventTalk.timeText(LocalTime.of(9, 0), LocalTime.of(12, 0)))
        assertEquals("18:30から", LocalEventTalk.timeText(LocalTime.of(18, 30), null))
        assertEquals("16:00まで", LocalEventTalk.timeText(null, LocalTime.of(16, 0)))
        assertNull(LocalEventTalk.timeText(null, null))
    }
}
