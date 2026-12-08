package io.github.duwenji.yorisoi.kit.walk.settings

import io.github.duwenji.yorisoi.core.format.GuideLength
import io.github.duwenji.yorisoi.core.format.TalkEventKind
import io.github.duwenji.yorisoi.core.format.TalkEventKind.CHAT
import io.github.duwenji.yorisoi.core.format.TalkEventKind.FINISH
import io.github.duwenji.yorisoi.core.format.TalkEventKind.REVISIT
import io.github.duwenji.yorisoi.core.format.TalkEventKind.SONG
import io.github.duwenji.yorisoi.core.format.TalkEventKind.START
import io.github.duwenji.yorisoi.kit.channel.StationOverrides
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The user's channel changes as stored in preferences, the way an earlier version left them too (REQ-KOYOMI F-44). */
class StationPrefsTest {
    private val all = TalkEventKind.entries.toSet()
    private val quiet = setOf(START, FINISH)
    private val channels = mapOf("standard" to all, "quiet" to quiet)

    @Test
    fun `a change an earlier version saved still has chat and songs on the standard channel`() {
        // As 1.10.0 saved "revisits off": the six events of then, no list of the known ones.
        val old = mapOf("station_standard_events" to "spot,milestone,rest,start,finish")
        val events = StationPrefs.read(old, channels::get).getValue("standard").events!!
        assertTrue(CHAT in events && SONG in events)
        assertTrue(REVISIT !in events)
    }

    @Test
    fun `on a quiet channel they stay off`() {
        val old = mapOf("station_quiet_events" to "start,finish")
        assertEquals(quiet, StationPrefs.read(old, channels::get).getValue("quiet").events)
    }

    @Test
    fun `chat turned off by the user stays off once saved and read back`() {
        val change = mapOf("standard" to StationOverrides(events = all - CHAT, guideLength = GuideLength.LONG))
        val back = StationPrefs.read(StationPrefs.entries(change), channels::get)
        assertEquals(change, back)
    }

    @Test
    fun `the known events are saved beside the events, under the channel's id`() {
        val saved = StationPrefs.entries(mapOf("my_events" to StationOverrides(events = quiet)))
        assertEquals("start,finish", saved["station_my_events_events"])
        assertEquals(all.sortedBy { it.ordinal }.joinToString(",") { it.json }, saved["station_my_events_events_known"])
        // An id that itself ends like a field is still read back as that id.
        assertEquals(setOf("my_events"), StationPrefs.read(saved) { null }.keys)
    }

    @Test
    fun `a channel the app doesn't have keeps what was saved`() {
        val old = mapOf("station_gone_events" to "start")
        assertEquals(setOf(START), StationPrefs.read(old) { null }.getValue("gone").events)
    }
}
