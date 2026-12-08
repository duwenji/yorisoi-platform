package io.github.duwenji.yorisoi.kit.walk.settings

import io.github.duwenji.yorisoi.core.format.TalkEventKind
import io.github.duwenji.yorisoi.core.format.TalkEventKind.CHAT
import io.github.duwenji.yorisoi.core.format.TalkEventKind.FINISH
import io.github.duwenji.yorisoi.core.format.TalkEventKind.MILESTONE
import io.github.duwenji.yorisoi.core.format.TalkEventKind.REST
import io.github.duwenji.yorisoi.core.format.TalkEventKind.REVISIT
import io.github.duwenji.yorisoi.core.format.TalkEventKind.SONG
import io.github.duwenji.yorisoi.core.format.TalkEventKind.SPOT
import io.github.duwenji.yorisoi.core.format.TalkEventKind.START
import org.junit.Assert.assertEquals
import org.junit.Test

class EventOverridesTest {
    private val all = TalkEventKind.entries.toSet()
    private val quiet = setOf(START, FINISH)

    @Test
    fun `a change saved before chat and songs existed keeps the channel's own value for them (REQ-KOYOMI F-44)`() {
        // The user turned off revisits on the standard channel, saved as the six known then.
        val saved = setOf(SPOT, MILESTONE, REST, START, FINISH)
        // Every event added since (preview, chat, song, calendar…) keeps the channel's own value.
        assertEquals(saved + (all - EventOverrides.BEFORE_KNOWN), EventOverrides.resolve(saved, EventOverrides.BEFORE_KNOWN, all))
    }

    @Test
    fun `on a quiet channel they stay off`() {
        assertEquals(setOf(START, FINISH), EventOverrides.resolve(setOf(START, FINISH), EventOverrides.BEFORE_KNOWN, quiet))
    }

    @Test
    fun `a change saved with every event known is kept as it is`() {
        val saved = all - CHAT - SONG
        assertEquals(saved, EventOverrides.resolve(saved, all, all))
    }

    @Test
    fun `the events known before are the first six`() {
        assertEquals(setOf(SPOT, REVISIT, MILESTONE, REST, START, FINISH), EventOverrides.BEFORE_KNOWN)
    }
}
