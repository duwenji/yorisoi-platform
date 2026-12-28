package io.github.duwenji.yorisoi.kit.walk.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import io.github.duwenji.yorisoi.kit.companion.ChatTopic

/** Chats made ahead and a spot's more, kept for later (platform REQ-NEARBY-TALK D-22・F-36・D-23・F-38). */
class WalkSessionKeptTest {
    private val start = 1_000_000L
    private val minute = 60_000L

    private fun chat(text: String, topic: ChatTopic, at: Long) = WalkSession.KeptChat(text, topic, "文: 運営の AI", at)

    @Test
    fun `chats are said in order, and dropped when stale or no longer of the moment`() {
        val s = WalkSession(startedAt = start)
        s.keepChats(listOf(chat("一", ChatTopic.SEASON_WEATHER, start), chat("二", ChatTopic.TIME_OF_DAY, start), chat("三", ChatTopic.ROUTE, start + 8 * minute)))
        assertEquals("一", s.takeChat(start + minute)?.text)
        // Ten minutes on, the second is stale; the third, made later, is not (platform TALK-QUALITY S-8).
        assertEquals("三", s.takeChat(start + 11 * minute)?.text)
        assertNull(s.takeChat(start + 11 * minute))
        s.keepChats(listOf(chat("四", ChatTopic.NEARBY, start)))
        s.dropKeptChats()
        assertNull(s.takeChat(start))
    }

    @Test
    fun `a spot's more is said near it, and a new spot's replace it`() {
        val s = WalkSession(startedAt = start)
        s.keepMore(listOf(WalkSession.KeptMore("そういえば", "聖橋", 35.0, 139.0, null), WalkSession.KeptMore("夜も", "聖橋", 35.0, 139.0, null)))
        assertEquals("そういえば", s.takeMore { _, _ -> 100.0 }?.text)
        // 300 m away: the rest is dropped.
        assertNull(s.takeMore { _, _ -> 301.0 })
        assertNull(s.takeMore { _, _ -> 0.0 })
        s.keepMore(listOf(WalkSession.KeptMore("一", "後楽橋", 35.0, 139.0, null)))
        s.keepMore(listOf(WalkSession.KeptMore("二", "水道橋", 35.0, 139.0, null)))
        assertEquals("二", s.takeMore { _, _ -> 0.0 }?.text)
        // A spot with nothing more to say (platform REQ-NEARBY-TALK AC-22): the last spot's rest isn't said after it.
        s.keepMore(listOf(WalkSession.KeptMore("三", "水道橋", 35.0, 139.0, null)))
        s.keepMore(emptyList())
        assertNull(s.takeMore { _, _ -> 0.0 })
    }

    /** platform TALK-QUALITY S-3・S-8. */
    @Test
    fun `a topic's next parts follow it, until five minutes pass`() {
        val s = WalkSession(startedAt = start)
        s.keepRest(WalkSession.KeptChat("一", ChatTopic.SEASON_WEATHER, null, start, listOf("二", "三")), start)
        assertTrue(s.hasMore)
        assertEquals("二", s.takeMore(start + minute) { _, _ -> 1_000_000.0 }?.text)
        assertNull(s.takeMore(start + 7 * minute) { _, _ -> 0.0 })
        assertFalse(s.hasMore)
    }

    @Test
    fun `a change of the app's language drops what was kept in the one before`() {
        val s = WalkSession(startedAt = start)
        s.keepChats(listOf(chat("一", ChatTopic.SEASON_WEATHER, start), chat("二", ChatTopic.TIME_OF_DAY, start)))
        s.keepMore(listOf(WalkSession.KeptMore("そういえば", "聖橋", 35.0, 139.0, null)))
        assertEquals(3, s.dropKeptForLanguage())
        assertNull(s.takeChat(start))
        assertNull(s.takeMore { _, _ -> 0.0 })
        assertEquals(0, s.dropKeptForLanguage())
    }

    @Test
    fun `what was said already goes from a kept chat, and a chat of nothing else is passed over`() {
        val s = WalkSession(startedAt = start)
        s.remember("灯りの数もだんだん増えて、夜の町は静かですね。")
        val copied = "灯りの数もだんだん増えて夜の町は静かですね。"
        s.keepChats(listOf(chat(copied, ChatTopic.CHANNEL, start), WalkSession.KeptChat(copied, ChatTopic.TIME_OF_DAY, null, start, listOf("二段目です。")), chat("三", ChatTopic.NEARBY, start)))
        val taken = s.takeChat(start)
        assertEquals("二段目です。", taken?.text)
        assertEquals(emptyList<String>(), taken?.rest)
        assertEquals("三", s.takeChat(start)?.text)
    }

    @Test
    fun `topics made ahead are the ordinary ones, in turn, each once`() {
        assertEquals(
            listOf(ChatTopic.SEASON_WEATHER, ChatTopic.TIME_OF_DAY, ChatTopic.CHANNEL),
            ChatTopic.batch(ChatTopic.SEASON_WEATHER, emptyList(), 10 * minute, nearbyKnown = false),
        )
        assertEquals(
            listOf(ChatTopic.NEARBY, ChatTopic.CHANNEL, ChatTopic.SEASON_WEATHER),
            ChatTopic.batch(null, listOf(ChatTopic.TIME_OF_DAY, ChatTopic.ROUTE), 10 * minute, nearbyKnown = true),
        )
        // A calendar, a song, a local event or the way come (its minutes would be old) is made when said, not ahead.
        assertEquals(listOf(ChatTopic.SEASON_WEATHER, ChatTopic.TIME_OF_DAY, ChatTopic.CHANNEL), ChatTopic.batch(ChatTopic.ROUTE, emptyList(), 10 * minute, false))
        assertEquals(listOf(ChatTopic.SEASON_WEATHER, ChatTopic.TIME_OF_DAY, ChatTopic.CHANNEL), ChatTopic.batch(ChatTopic.CALENDAR, emptyList(), 10 * minute, false))
    }

    @Test
    fun `the chats' prompt has every topic, numbered`() {
        val vars = WalkCompanion.chatsVars(TalkEvent.Chats(listOf(ChatTopic.SEASON_WEATHER, ChatTopic.NEARBY)))
        assertEquals(true, vars["batch"])
        assertEquals(2, vars["count"])
        assertEquals(listOf(mapOf("n" to 1, "label" to "季節と天気"), mapOf("n" to 2, "label" to "周りの見どころ")), vars["topics"])
        assertEquals(true, vars["nearby_topic"])
        assertEquals(false, vars["body_topic"])
    }
}
