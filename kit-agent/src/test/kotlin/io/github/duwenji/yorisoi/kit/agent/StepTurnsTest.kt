package io.github.duwenji.yorisoi.kit.agent

import io.github.duwenji.yorisoi.core.agent.Result
import io.github.duwenji.yorisoi.core.agent.Step
import io.github.duwenji.yorisoi.core.agent.TalkThread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StepTurnsTest {
    private fun r(id: String, text: String) = Result(id, "calendar", text, null)
    private fun thread(vararg steps: List<Result>) = TalkThread(listOf("calendar", "season"), steps.mapIndexed { i, rs -> Step("calendar", "t$i", rs, "") })

    @Test
    fun `the steps come in turn, thread after thread`() {
        val turns = StepTurns()
        turns.replace(listOf(thread(listOf(r("R1", "a")), listOf(r("R2", "b")))))
        val first = turns.next(0)!!
        assertEquals(0, first.stepIndex)
        turns.told(first, 0)
        assertEquals(1, turns.next(1_000)!!.stepIndex)
    }

    @Test
    fun `a fact told from one thread isn't told again from the next threads of the walk`() {
        val turns = StepTurns()
        turns.replace(listOf(thread(listOf(r("R1", "下弦の月")), listOf(r("R2", "小雪")))))
        turns.told(turns.next(0)!!, 0)
        // Prepared again (another municipality): the same moon, and a new fact.
        turns.replace(listOf(thread(listOf(r("R1", "下弦の月")), listOf(r("R3", "初霜"), r("R4", "小雪"))), thread(listOf(r("R5", "下弦の月"), r("R6", "朔風払葉")))))
        val next = turns.next(1_000)!!
        assertEquals(0, next.threadIndex)
        assertEquals(1, next.stepIndex)
        assertEquals(listOf("初霜", "小雪"), next.step.results.map { it.text })
        turns.told(next, 1_000)
        val other = turns.next(2_000)!!
        assertEquals(1, other.threadIndex)
        assertEquals(listOf("朔風払葉"), other.step.results.map { it.text })
        turns.told(other, 2_000)
        assertNull(turns.next(3_000))
    }

    @Test
    fun `a thread left for half an hour isn't taken up again`() {
        val turns = StepTurns()
        turns.replace(listOf(thread(listOf(r("R1", "a")), listOf(r("R2", "b")))))
        turns.told(turns.next(0)!!, 0)
        assertNull(turns.next(31 * 60_000L))
    }
}
