package io.github.duwenji.yorisoi.kit.walk.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The silence counts from when the air went free, not from when the last line began (platform REQ-NEARBY-TALK D-7). */
class WalkSessionSilenceTest {
    private val start = 1_000_000L

    @Test
    fun `quiet since the walk began until something is said`() {
        val s = WalkSession(startedAt = start)
        assertFalse(s.noteAir(onAir = false, now = start + 5_000))
        assertEquals(5_000L, s.silentMs(start + 5_000))
    }

    @Test
    fun `a line is on air from when it is said until the air goes free`() {
        val s = WalkSession(startedAt = start)
        s.remember("こんにちは")
        // Said, not yet seen on air: no silence yet.
        assertNull(s.silentMs(System.currentTimeMillis()))
        assertFalse(s.noteAir(onAir = true, now = start + 10_000))
        assertNull(s.silentMs(start + 20_000))
        // Ended at 70 s: the silence counts from there, however long the line was.
        assertTrue(s.noteAir(onAir = false, now = start + 70_000))
        assertEquals(45_000L, s.silentMs(start + 115_000))
        // Only the first free tick is the end.
        assertFalse(s.noteAir(onAir = false, now = start + 73_000))
        assertEquals(start + 70_000, s.airFreeAt)
    }

    @Test
    fun `a song after the line keeps the air busy until it ends`() {
        val s = WalkSession(startedAt = start)
        s.remember("唱歌を流しますね")
        s.noteAir(onAir = true, now = start + 1_000)
        assertTrue(s.noteAir(onAir = false, now = start + 6_000))
        // The melody starts a moment later: on air again, and the silence starts over when it ends.
        s.noteAir(onAir = true, now = start + 9_000)
        assertNull(s.silentMs(start + 60_000))
        assertTrue(s.noteAir(onAir = false, now = start + 120_000))
        assertEquals(0L, s.silentMs(start + 120_000))
    }

    @Test
    fun `a card without a voice is left ten seconds, and the silence counts on`() {
        val s = WalkSession(startedAt = start)
        assertFalse(s.silentCardUp(start + 30_000))
        s.silentCardShown(start + 30_000)
        assertTrue(s.silentCardUp(start + 39_999))
        assertFalse(s.silentCardUp(start + 40_000))
        assertEquals(40_000L, s.silentMs(start + 40_000))
    }
}
