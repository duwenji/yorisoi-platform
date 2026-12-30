package io.github.duwenji.yorisoi.kit.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineLinkTest {
    private var clock = 0L
    private val timers = mutableListOf<Pair<Long, () -> Unit>>()
    private val connected = mutableListOf<Int>()
    private val log = mutableListOf<String>()
    private val link = EngineLink(
        connect = { connected += it },
        later = { ms, action -> timers += clock + ms to action },
        now = { clock },
        onUp = { log += "up" },
        onDown = { log += "down($it)" },
    )

    /** Lets [ms] pass, running what comes due, in order. */
    private fun pass(ms: Long) {
        val end = clock + ms
        while (true) {
            val due = timers.filter { it.first <= end }.minByOrNull { it.first } ?: break
            timers -= due
            clock = due.first
            due.second()
        }
        clock = end
    }

    @Test
    fun `an engine that answers is used and left alone`() {
        link.start()
        link.answered(1, true)
        pass(300_000)
        assertEquals(listOf(1), connected)
        assertEquals(listOf("up"), log)
    }

    @Test
    fun `an engine that never answers is connected again`() {
        link.start()
        pass(EngineLink.ANSWER_MS + EngineLink.PAUSE_MS)
        assertEquals(listOf(1, 2), connected)
        // The one let go answers at last: it is not the one in use.
        link.answered(1, true)
        assertFalse(link.isUp)
        link.answered(2, true)
        assertTrue(link.isUp)
        assertEquals(listOf("up"), log)
    }

    @Test
    fun `after three tries the voice is given up and tried again when wanted`() {
        link.start()
        pass(60_000)
        assertEquals(listOf(1, 2, 3), connected)
        assertEquals(listOf("down(false)"), log)
        // Nothing to say: nothing is tried.
        pass(600_000)
        assertEquals(3, connected.size)
        link.wanted()
        link.wanted()
        assertEquals(listOf(1, 2, 3, 4), connected)
        pass(EngineLink.ANSWER_MS)
        // Just tried: not at every line.
        link.wanted()
        assertEquals(4, connected.size)
        assertEquals(listOf("down(false)"), log)
        link.wanted(soon = true)
        link.answered(5, true)
        assertEquals(listOf("down(false)", "up"), log)
    }

    @Test
    fun `a device without an engine is given up soon`() {
        link.start()
        repeat(3) {
            link.answered(connected.last(), false)
            pass(EngineLink.PAUSE_MS)
        }
        assertEquals(listOf("down(true)"), log)
        assertEquals(listOf(1, 2, 3), connected)
    }

    @Test
    fun `a lost engine is connected again from the first try`() {
        link.start()
        link.answered(1, true)
        link.start()
        assertFalse(link.isUp)
        pass(EngineLink.ANSWER_MS + EngineLink.PAUSE_MS)
        assertEquals(listOf(1, 2, 3), connected)
        link.answered(3, true)
        assertEquals(listOf("up", "up"), log)
    }
}
