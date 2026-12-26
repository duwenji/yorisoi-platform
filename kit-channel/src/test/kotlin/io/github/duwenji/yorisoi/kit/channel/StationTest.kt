package io.github.duwenji.yorisoi.kit.channel

import io.github.duwenji.yorisoi.kit.channel.material.SpotLocator
import io.github.duwenji.yorisoi.kit.channel.material.SpotPlace
import io.github.duwenji.yorisoi.core.format.CalendarKind
import io.github.duwenji.yorisoi.core.format.ChannelAgent
import io.github.duwenji.yorisoi.core.format.GuideLength
import io.github.duwenji.yorisoi.core.format.Slot
import io.github.duwenji.yorisoi.core.format.SpotRef
import io.github.duwenji.yorisoi.core.format.TalkLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StationTest {
    private object TestChannels : ResourceChannels("test-channels", "standard", listOf("standard", "quiet"))

    private val stations = TestChannels.load()
    private val standard = stations.first { it.id == "standard" }
    private val quiet = stations.first { it.id == "quiet" }

    @Test
    fun `built-in channels are read from the resources in the app's order, keyed by id and version`() {
        assertEquals(listOf("standard", "quiet"), stations.map { it.id })
        assertEquals(listOf("builtin:standard@1", "builtin:quiet@2"), stations.map { it.key })
        assertTrue(stations.all { it.isBuiltIn })
    }

    @Test
    fun `a channel's calendar kinds to put first and to leave out (REQ-KOYOMI F-21, F-22)`() {
        assertEquals(setOf(CalendarKind.KOU), quiet.calendarPrefer)
        assertEquals(setOf(CalendarKind.ROKUYOU), quiet.calendarSkip)
        // A channel without calendar has none.
        assertEquals(emptySet<CalendarKind>(), standard.calendarPrefer)
        assertEquals(emptySet<CalendarKind>(), standard.calendarSkip)
    }

    /**
     * REQ-CHANNEL-CONTROLS D-4: a spot left out by its OSM element, or by its name near that element (the area and the
     * node of one place), matched as a spot cue is.
     */
    @Test
    fun `a channel leaves out the spots it names, by id or by name near the spot of that id`() {
        val pkg = TestChannels.standard().let { it.copy(manifest = it.manifest.copy(skipSpots = listOf(
            SpotRef("way/1", null), SpotRef("relation/2", "浅草寺"),
        ))) }
        val s = Station(pkg, TestChannels.standard(), "p/x@1", id = "p/x")
        val found = SpotLocator { osm -> SpotPlace(35.7148, 139.7967).takeIf { osm == "relation/2" } }
        assertTrue(s.leavesOut("way/1", "どこか", 35.0, 139.0, found))
        assertTrue(s.leavesOut("relation/2", null, 35.7148, 139.7967, found))
        assertTrue(s.leavesOut("node/9", "浅草寺", 35.7150, 139.7965, found))
        assertFalse(s.leavesOut("node/9", "雷門", 35.7150, 139.7965, found))
        // A spot of that name far off is another place, and so is one when the app hasn't found relation/2.
        assertFalse(s.leavesOut("node/10", "浅草寺", 35.6500, 139.7000, found))
        assertFalse(s.leavesOut("node/9", "浅草寺", 35.7150, 139.7965, SpotLocator { null }))
        assertFalse(standard.leavesOut("way/1", null, 35.0, 139.0, found))
    }

    /** REQ-CHANNEL-CONTROLS D-1・F-1: outside the list's regions; a channel without regions is never outside. */
    @Test
    fun `a listed channel knows when the user is outside its regions`() {
        fun listed(regions: List<String>) = Station(
            TestChannels.standard(), TestChannels.standard(), "p/x@1", id = "p/x",
            source = StationSource("p", "リスト", "提供者", regions = regions),
        )
        val asakusa = 35.7148 to 139.7967
        val osaka = 34.6937 to 135.5023
        val tokyo = listed(listOf("xn77", "xn76"))
        assertFalse(tokyo.outsideRegion(asakusa.first, asakusa.second))
        assertTrue(tokyo.outsideRegion(osaka.first, osaka.second))
        assertFalse(listed(emptyList()).outsideRegion(osaka.first, osaka.second))
        assertFalse(standard.outsideRegion(osaka.first, osaka.second))
    }

    @Test
    fun `a slot the channel leaves empty gets the standard channel's text`() {
        assertEquals("あなたは町の案内人です。", quiet.slot(Slot.GUIDE_PERSONA))
        assertNull(quiet.slot(Slot.GUIDE_FOCUS))
    }

    @Test
    fun `the user's changes keep only what differs from the channel's own values`() {
        assertEquals(TalkLevel.QUIET, quiet.talkLevel)
        val changed = quiet.withOverrides(StationOverrides(talkLevel = TalkLevel.CHATTY, guideLength = GuideLength.SHORT))
        assertEquals(TalkLevel.CHATTY, changed.talkLevel)
        assertEquals(TalkLevel.QUIET, changed.defaultTalkLevel)
        assertEquals(StationOverrides(talkLevel = TalkLevel.CHATTY), changed.overrides)
    }

    @Test
    fun `the chosen channel comes with its changes, and a channel that is gone falls back to the standard one`() {
        val choice = MutableStateFlow(ChannelChoice("quiet", mapOf("quiet" to StationOverrides(talkLevel = TalkLevel.NORMAL))))
        val repo = StationRepository(stations, "standard", choice, CoroutineScope(Dispatchers.Unconfined))
        assertEquals("quiet", repo.current.value.id)
        assertEquals(TalkLevel.NORMAL, repo.current.value.talkLevel)
        choice.value = ChannelChoice("retired")
        assertEquals(standard.id, repo.current.value.id)
    }

    @Test
    fun `the channels used in order read as one line, a newer version counting as the same channel`() {
        val repo = StationRepository(stations, "standard", MutableStateFlow(ChannelChoice("standard")), CoroutineScope(Dispatchers.Unconfined))
        assertEquals("標準 → しずかに", repo.namesOf(listOf("builtin:standard@1", "builtin:quiet@1")))
        assertEquals("しずかに", repo.namesOf(listOf("builtin:quiet@1", "builtin:quiet@2")))
        assertEquals("標準 → （今はないチャンネル）", repo.namesOf(listOf("builtin:standard@1", "builtin:retired@1")))
    }

    /** AGENT A-10: a channel that plans says so under its summary, and that it reads web pages when `web` is on. */
    @Test
    fun `the description says when the channel looks things up and reads web pages`() {
        assertNull(standard.researchNote)
        assertEquals(standard.summary, standard.description)
        fun with(agent: ChannelAgent): Station {
            val pkg = TestChannels.standard()
            return Station(pkg.copy(manifest = pkg.manifest.copy(agent = agent)), pkg, "builtin:standard@1")
        }
        val web = with(ChannelAgent(plan = true))
        assertEquals("その場で調べて話します。自治体などのウェブのページも読みます。", web.researchNote)
        assertEquals(web.summary + "\n" + web.researchNote, web.description)
        assertEquals("その場で調べて話します。", with(ChannelAgent(plan = true, web = false)).researchNote)
    }
}
