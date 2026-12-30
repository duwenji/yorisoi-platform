package io.github.duwenji.yorisoi.kit.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AirQueueTest {
    private val log = mutableListOf<String>()
    /** On air now, in the order started: its id by its text or file name. */
    private val onAir = linkedMapOf<String, String>()
    private var refused = ""
    private var reading: Pair<String, String>? = null
    private val queue = AirQueue(
        say = { id, text -> (text != refused).also { if (it) start(text, id) } },
        play = { id, file ->
            assertTrue("$onAir is on air as ${file.name} starts", onAir.isEmpty())
            start(file.name, id)
        },
        onBusy = { log += "busy" },
        onFree = { log += "free" },
        onReading = { id, text -> reading = id to text },
    )

    private fun start(name: String, id: String) {
        log += name
        onAir[name] = id
    }

    private fun end(name: String) = queue.ended(onAir.remove(name)!!)

    @Test
    fun `a clip follows its own words and the next words wait for its end`() {
        queue.start()
        queue.line("解説")
        queue.line("お知らせ")
        queue.clip(File("clip"))
        queue.line("一言")
        assertEquals(listOf("busy", "解説", "お知らせ"), log)
        end("解説")
        end("お知らせ")
        assertEquals("clip", log.last())
        // Another line that comes while the clip plays waits too.
        queue.line("天気")
        assertEquals("clip", log.last())
        assertTrue(queue.isBusy)
        end("clip")
        assertEquals(listOf("busy", "解説", "お知らせ", "clip", "一言", "天気"), log)
        end("一言")
        end("天気")
        assertEquals("free", log.last())
        assertFalse(queue.isBusy)
    }

    @Test
    fun `two clips play one after the other`() {
        queue.start()
        queue.clip(File("a"))
        queue.clip(File("b"))
        assertEquals(listOf("busy", "a"), log)
        end("a")
        end("b")
        assertEquals(listOf("busy", "a", "b", "free"), log)
    }

    @Test
    fun `a clip already playing or waiting is not put in again`() {
        queue.start()
        queue.clip(File("a"))
        queue.clip(File("a"))
        queue.clip(File("b"))
        queue.clip(File("b"))
        end("a")
        end("b")
        assertEquals(listOf("busy", "a", "b", "free"), log)
        // Over: it can be heard again.
        queue.clip(File("a"))
        assertEquals("a", log.last())
    }

    @Test
    fun `stopping drops what waits and late ends change nothing`() {
        queue.start()
        queue.clip(File("a"))
        queue.line("一言")
        queue.clear()
        assertEquals(listOf("busy", "a", "free"), log)
        queue.line("聞き直し")
        end("a")
        assertTrue(queue.isBusy)
        assertEquals(listOf("busy", "a", "free", "busy", "聞き直し"), log)
    }

    @Test
    fun `what is put in before the engine is ready waits for it`() {
        queue.line("あいさつ")
        queue.clip(File("a"))
        assertTrue(queue.isBusy)
        assertEquals(emptyList<String>(), log)
        queue.start()
        assertEquals(listOf("busy", "あいさつ"), log)
        end("あいさつ")
        assertEquals("a", log.last())
    }

    @Test
    fun `a line the engine refuses does not hold the rest`() {
        refused = "だめ"
        queue.start()
        queue.line("だめ")
        assertEquals(listOf("busy", "free"), log)
        queue.line("だめ")
        queue.clip(File("a"))
        assertEquals("a", log.last())
    }

    @Test
    fun `the line being read is told as it changes`() {
        queue.start()
        queue.line("一")
        queue.line("二")
        assertEquals("一", reading?.second)
        val first = reading!!.first
        assertTrue(queue.isReading(first))
        end("一")
        assertEquals("二", reading?.second)
        assertFalse(queue.isReading(first))
    }

    @Test
    fun `a lost engine drops its lines and what waits goes on with the next one`() {
        queue.start()
        queue.line("途中")
        queue.clip(File("a"))
        onAir.clear()
        queue.engineLost()
        assertTrue(queue.isBusy)
        assertEquals(listOf("busy", "途中"), log)
        queue.start()
        assertEquals("a", log.last())
        end("a")
        assertFalse(queue.isBusy)
        // With nothing waiting the talk isn't held.
        queue.line("また途中")
        onAir.clear()
        queue.engineLost()
        assertFalse(queue.isBusy)
        assertEquals("free", log.last())
    }
}
