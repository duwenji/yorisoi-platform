package io.github.duwenji.yorisoi.kit.walk.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WalkPlanTest {
    @Test
    fun `prompt summary excludes note and planned locations`() {
        val plan = WalkPlan(
            themeCategory = "公園",
            durationMinutes = 60,
            distanceKm = 3,
            note = "この文はAIへ送らない",
            stops = listOf(PlannedStop("way/1", "中央公園", "公園", 35.0, 139.0)),
        )

        assertEquals("テーマ: 公園・時間: 60分・距離: 3km", plan.promptSummary())
        assertFalse(plan.promptSummary().orEmpty().contains("この文はAIへ送らない"))
        assertFalse(plan.promptSummary().orEmpty().contains("中央公園"))
        assertFalse(plan.promptSummary().orEmpty().contains("way/1"))
        assertFalse(plan.promptSummary().orEmpty().contains("35.0"))
        assertFalse(plan.promptSummary().orEmpty().contains("139.0"))
    }

    @Test
    fun `the transport is kept by its word, and a walk kept before the choice was on foot (platform RIDING R-11)`() {
        assertEquals(Transport.BICYCLE, Transport.of("bicycle"))
        assertEquals(Transport.TRANSIT, Transport.of("transit"))
        assertEquals(Transport.WALK, Transport.of(null))
        assertEquals(Transport.WALK, Transport.of("rocket"))
        assertEquals(Transport.WALK, WalkPlan().transport)
        // Not a wish for the AI: the walk's own words say it (R-14).
        assertEquals(null, WalkPlan(transport = Transport.BICYCLE).promptSummary())
    }

    @Test
    fun `toggling a selected stop removes it and toggling it again adds it`() {
        val stop = PlannedStop("way/1", "中央公園", "公園", 35.0, 139.0)
        val plan = WalkPlan().toggleStop(stop)

        assertEquals(listOf(stop), plan.stops)
        assertTrue(plan.toggleStop(stop).stops.isEmpty())
    }

    @Test
    fun `the next walk begins with the choices but not the stops and the memo`() {
        val plan = WalkPlan("temple", 60, 3, "memo", listOf(PlannedStop("a", "A", "temple", 35.0, 139.0)), Transport.BICYCLE)
        assertEquals(WalkPlan("temple", 60, 3, transport = Transport.BICYCLE), plan.forNext())
    }
}
