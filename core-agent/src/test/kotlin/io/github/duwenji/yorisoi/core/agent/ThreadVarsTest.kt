package io.github.duwenji.yorisoi.core.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A thread's step for the speaker, the same in the app and the review's samples (yorisoi-platform AGENT A-43・A-54). */
class ThreadVarsTest {
    private val thread = TalkThread(
        listOf("calendar", "events"),
        listOf(
            Step("calendar", "今日の暦", listOf(Result("R1", "calendar", "今日 11月23日は勤労感謝の日", null, ResultRole.FACT)), ""),
            Step("events", "催しの話", listOf(
                Result("R2", "read_page", "養浩館庭園の秋のライトアップは11月29日まで", Origin("福井県福井市", "municipality", "ライトアップ", "https://www.city.fukui.lg.jp/x.html", "2026-08-25"), ResultRole.FACT),
                Result("R3", "read_page", "<b>水仙まつり</b>が開かれる", Origin("越前町観光連盟", "tourism", null, null, null), ResultRole.FACT),
                Result("R4", "read_page", "L1 一覧", null, ResultRole.LINKS),
            ), "そういえば"),
        ),
    )

    @Test
    fun `a step carries its place in the thread, its bridge after the first, and only its facts`() {
        val first = ThreadVars.step(thread, 0)
        assertEquals(1, first["step"]); assertEquals(2, first["steps"]); assertEquals(true, first["first"]); assertNull(first["bridge"])
        @Suppress("UNCHECKED_CAST")
        assertEquals("暦", ((first["facts"] as List<Map<String, Any?>>).single())["source"])
        val second = ThreadVars.step(thread, 1)
        assertEquals("そういえば", second["bridge"])
        @Suppress("UNCHECKED_CAST")
        val facts = second["facts"] as List<Map<String, Any?>>
        assertEquals(2, facts.size)
        assertEquals(mapOf("text" to "養浩館庭園の秋のライトアップは11月29日まで", "source" to "福井県福井市", "official" to true, "date" to "2026-08-25"), facts[0])
        assertEquals("＜b＞水仙まつり＜/b＞が開かれる", facts[1]["text"]); assertNull("a tourism body's isn't said outright", facts[1]["official"])
    }
}
