package io.github.duwenji.yorisoi.kit.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The topics with something to tell come first; the weather and the time of day at most once in 20 minutes (platform REQ-RICH-TALK F-17). */
class ChatTopicRichTest {
    private val minute = 60_000L

    @Test
    fun `a researched step or a calendar fact comes before the weather in turn`() {
        assertEquals(ChatTopic.RESEARCHED, ChatTopic.next(emptyList(), 0, nearbyKnown = true, calendarKnown = true, researchedKnown = true))
        assertEquals(ChatTopic.CALENDAR, ChatTopic.next(listOf(ChatTopic.ROUTE), 0, nearbyKnown = true, calendarKnown = true))
        // Not one of the last two: the others still have their turns.
        assertEquals(
            ChatTopic.ROUTE,
            ChatTopic.next(listOf(ChatTopic.RESEARCHED, ChatTopic.CALENDAR), 0, nearbyKnown = true, calendarKnown = true, researchedKnown = true,
                saidAgoMs = mapOf(ChatTopic.SEASON_WEATHER to 5 * minute, ChatTopic.TIME_OF_DAY to 5 * minute)),
        )
    }

    @Test
    fun `the weather and the time of day wait 20 minutes after their last`() {
        val recent = listOf(ChatTopic.CHANNEL, ChatTopic.BODY)
        assertEquals(ChatTopic.SEASON_WEATHER, ChatTopic.next(recent, 0, nearbyKnown = false, saidAgoMs = mapOf(ChatTopic.SEASON_WEATHER to 20 * minute)))
        assertEquals(ChatTopic.TIME_OF_DAY, ChatTopic.next(recent, 0, nearbyKnown = false, saidAgoMs = mapOf(ChatTopic.SEASON_WEATHER to 19 * minute)))
        assertEquals(
            ChatTopic.ROUTE,
            ChatTopic.next(recent, 0, nearbyKnown = false, saidAgoMs = mapOf(ChatTopic.SEASON_WEATHER to 19 * minute, ChatTopic.TIME_OF_DAY to minute)),
        )
    }

    @Test
    fun `with little left to talk of, only the last topic waits, so the talk doesn't fall silent`() {
        val capped = mapOf(ChatTopic.SEASON_WEATHER to minute, ChatTopic.TIME_OF_DAY to minute)
        fun next(vararg recent: ChatTopic) = ChatTopic.next(recent.toList(), 0, nearbyKnown = false, saidAgoMs = capped)
        assertEquals(ChatTopic.ROUTE, next(ChatTopic.ROUTE, ChatTopic.CHANNEL))
        assertEquals(ChatTopic.CHANNEL, next(ChatTopic.CHANNEL, ChatTopic.ROUTE))
    }

    @Test
    fun `chats made ahead leave out a capped topic and go on with the others`() {
        val topics = ChatTopic.batch(ChatTopic.SEASON_WEATHER, emptyList(), 40 * minute, nearbyKnown = true, saidAgoMs = mapOf(ChatTopic.SEASON_WEATHER to minute))
        assertFalse(ChatTopic.SEASON_WEATHER in topics)
        assertEquals(3, topics.size)
        assertTrue(topics.all { it in ChatTopic.KEPT })
    }
}
