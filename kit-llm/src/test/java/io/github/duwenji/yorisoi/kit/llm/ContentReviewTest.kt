package io.github.duwenji.yorisoi.kit.llm

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GroundingCheckTest {
    private val given = "名称: 天祖神社\n地図データの情報:\n- 創建・設置: １６１０年\n資料: 法立寺は日蓮宗のお寺です。"

    /** ADR-TALK-QUALITY AC-9 (C-7). */
    @Test
    fun `takes out a sentence with a year or a sect the request didn't give`() {
        val text = "こちらが法立寺です。曹洞宗のお寺で、創建は元和二年と伝わっています。静かなお寺ですね。"
        assertEquals(listOf("曹洞宗のお寺で、創建は元和二年と伝わっています。"), GroundingCheck.ungrounded(text, given))
        assertEquals("こちらが法立寺です。静かなお寺ですね。", GroundingCheck.withoutUngrounded(text, given).first)
    }

    @Test
    fun `keeps a year or a sect that was given, in either width`() {
        assertTrue(GroundingCheck.ungrounded("1610年に創建された神社です。日蓮宗のお寺もあります。", given).isEmpty())
        assertEquals(1, GroundingCheck.ungrounded("1600年代の初めに建てられました。", given).size)
        assertEquals(1, GroundingCheck.ungrounded("天保5年の作だそうです。", given).size)
    }

    @Test
    fun `leaves words that only look like a sect, and keeps the marks of the lines`() {
        assertTrue(GroundingCheck.ungrounded("宗教の話はしません。改宗した人もいたかもしれません。", given).isEmpty())
        val text = "1-1：曹洞宗のお寺です。歩いてみましょう。\n1-2：続きの話です。"
        assertEquals("1-1：歩いてみましょう。\n1-2：続きの話です。", GroundingCheck.withoutUngrounded(text, given).first)
    }
}

class ContentReviewTest {
    private val user = "名称: 法立寺\n種別: 寺院"
    private val calls = mutableListOf<Triple<Purpose, String, String?>>()

    private fun review(rounds: Int, vararg replies: String): ContentReview {
        val queue = ArrayDeque(replies.toList())
        return ContentReview(
            narrator = { purpose, _, u, reviewOf ->
                calls += Triple(purpose, u, reviewOf)
                Generated(queue.removeFirst(), if (reviewOf == null) "id1" else null)
            },
            maxRounds = { rounds },
        )
    }

    private fun issues(vararg texts: String) =
        """{"issues": [${texts.joinToString { """{"text": "$it", "kind": "fact", "why": "渡していない"}""" }}]}"""

    @Test
    fun `stops at the first review that finds nothing`() = runBlocking {
        val r = review(3, "法立寺です。静かなお寺ですね。", """{"issues": []}""").make(Purpose.GUIDE, "s", user)
        assertEquals(Reviewed("法立寺です。静かなお寺ですね。", 0, true, emptyList()), r)
        assertEquals(listOf(Purpose.GUIDE, Purpose.REVIEW), calls.map { it.first })
        assertEquals("id1", calls[1].third)
    }

    @Test
    fun `rewrites with what was found, carrying the narration's number`() = runBlocking {
        val r = review(
            3,
            "法立寺です。昔は大きな池があったそうです。",
            issues("昔は大きな池があったそうです。"),
            "法立寺です。こういうお寺には池があることも多いですね。",
            """{"issues": []}""",
        ).make(Purpose.GUIDE, "s", user)
        assertEquals("法立寺です。こういうお寺には池があることも多いですね。", r.text)
        assertEquals(1, r.rewrites)
        assertEquals(listOf(Purpose.GUIDE, Purpose.REVIEW, Purpose.GUIDE, Purpose.REVIEW), calls.map { it.first })
        assertEquals(listOf(null, "id1", "id1", "id1"), calls.map { it.third })
        assertTrue(calls[2].second.startsWith(user + "\n\n# 直してほしいところ"))
        assertTrue(calls[2].second.contains("- 「昔は大きな池があったそうです。」: 渡していない"))
    }

    /** AC-7 (C-4): n rewrites at most, then the sentences still found are taken out. */
    @Test
    fun `after the most rewrites, says the best draft without what is still found`() = runBlocking {
        val r = review(
            1,
            "法立寺です。昔は池がありました。静かです。",
            issues("昔は池がありました。"),
            "法立寺です。昔は池がありました。人が集まります。",
            issues("昔は池がありました。", "人が集まります。"),
        ).make(Purpose.GUIDE, "s", user)
        assertEquals("法立寺です。静かです。", r.text)
        assertEquals(listOf("昔は池がありました。"), r.removed)
        assertEquals(4, calls.size)
    }

    @Test
    fun `with no rounds, only the machine looks`() = runBlocking {
        val r = review(0, "法立寺です。曹洞宗のお寺です。").make(Purpose.GUIDE, "s", user)
        assertEquals(Reviewed("法立寺です。", 0, false, listOf("曹洞宗のお寺です。")), r)
        assertEquals(1, calls.size)
    }

    @Test
    fun `a failing review leaves the machine's draft, and quotes not in the draft are ignored`() = runBlocking {
        val failing = ContentReview(
            narrator = { purpose, _, _, _ -> if (purpose == Purpose.REVIEW) error("down") else Generated("法立寺です。") },
            maxRounds = { 3 },
        )
        assertEquals(Reviewed("法立寺です。", 0, false, emptyList()), failing.make(Purpose.CHAT, "s", user))
        val r = review(3, "法立寺です。", issues("書いていない文。")).make(Purpose.CHAT, "s", user)
        assertEquals("法立寺です。", r.text)
        assertFalse(r.removed.isNotEmpty())
    }

    @Test
    fun `reads the reviewer's JSON, or nothing`() {
        assertEquals(listOf(Issue("A。", "env", "夜")), ContentReview.parseIssues("""結果: {"issues": [{"text": "A。", "kind": "env", "why": "夜"}]}"""))
        assertTrue(ContentReview.parseIssues("問題はありません").isEmpty())
    }

    @Test
    fun `records each draft and what was found`() = runBlocking {
        var record: ReviewRecord? = null
        val r = review(3, "法立寺です。昔は池がありました。", issues("昔は池がありました。"), "法立寺です。", """{"issues": []}""")
        r.onReviewed = { record = it }
        r.make(Purpose.CHAT, "s", user)
        assertEquals(listOf("法立寺です。昔は池がありました。", "法立寺です。"), record!!.drafts)
        assertEquals(listOf(1, 0), record!!.issues.map { it.size })
    }
}
