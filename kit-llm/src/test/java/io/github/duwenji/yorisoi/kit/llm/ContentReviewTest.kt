package io.github.duwenji.yorisoi.kit.llm

import io.github.duwenji.yorisoi.core.text.AppLanguage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GroundingCheckTest {
    private val given = "名称: 天祖神社\n地図データの情報:\n- 創建・設置: １６１０年\n資料: 法立寺は日蓮宗のお寺です。"

    /** TALK-QUALITY AC-9 (C-7). */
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

    /** Seen on 2026-12-01: 「三社祭…在每年4月的第三个星期举行」 to a request that gave no month (C-7). */
    @Test
    fun `takes out a sentence with a month the request didn't give, beyond this season`() {
        val text = "今天天气晴好。三社祭在每年4月的第三个星期举行。"
        assertEquals(listOf("三社祭在每年4月的第三个星期举行。"), GroundingCheck.ungrounded(text, given, thisMonth = 12))
        assertEquals(1, GroundingCheck.ungrounded("例大祭は五月です。", given, thisMonth = 12).size)
        assertTrue(GroundingCheck.ungrounded("例大祭は5月です。", "資料: 例大祭は５月", thisMonth = 12).isEmpty())
        assertTrue(GroundingCheck.ungrounded("十一月も終わり、もう12月ですね。1月が近づきます。", given, thisMonth = 12).isEmpty())
        assertTrue(GroundingCheck.ungrounded("3か月ぶりです。11月30日でした。", "日時: 11月30日", thisMonth = 2).isEmpty())
    }

    @Test
    fun `leaves words that only look like a sect, and keeps the marks of the lines`() {
        assertTrue(GroundingCheck.ungrounded("宗教の話はしません。改宗した人もいたかもしれません。", given).isEmpty())
        val text = "1-1：曹洞宗のお寺です。歩いてみましょう。\n1-2：続きの話です。"
        assertEquals("1-1：歩いてみましょう。\n1-2：続きの話です。", GroundingCheck.withoutUngrounded(text, given).first)
    }

    @Test
    fun `taking out part of a sentence leaves no comma at the start and no line of marks only`() {
        // Seen on 2026-12-02 in Chinese: «，今天二次散步，真有你的。» and «，» were read out.
        val text = "1-1：深夜很安静。\n2-1：不知不觉也走了八百米了，今天二次散步，真有你的。\n2-2：路上很开阔，只偶尔有灯。"
        assertEquals(
            "1-1：深夜很安静。\n2-1：今天二次散步，真有你的。\n2-2：",
            GroundingCheck.remove(text, listOf("不知不觉也走了八百米了", "路上很开阔，只偶尔有灯")),
        )
        assertEquals("歩きました。", GroundingCheck.remove("寺があり、、歩きました。", listOf("寺があり")))
        assertEquals("寺がありました。", GroundingCheck.remove("寺がありました、古い。", listOf("古い")))
        // Seen on 2026-12-02 in CycleGuide: «気温も12度くらいと冷えすぎず、» was read out.
        assertEquals("1-1：晴れたね。\n1-2：", GroundingCheck.remove("1-1：晴れたね。\n1-2：気温も12度くらいと冷えすぎず、ぽかぽかした陽射しが欲しいくらいかも。", listOf("ぽかぽかした陽射しが欲しいくらいかも。")))
        assertEquals("晴れたね。", GroundingCheck.remove("晴れたね。気温は低く、陽射しが欲しい。", listOf("陽射しが欲しい。")))
        // Seen on 2026-12-03 in Chinese: «空气总是感觉分外清新。，心情也会开阔起来。» was read out.
        assertEquals(
            "空气总是感觉分外清新。心情也会开阔起来。",
            GroundingCheck.remove("空气总是感觉分外清新。虽然城里的光会映亮夜空，但能这样清晰地看到星星，心情也会开阔起来。", listOf("虽然城里的光会映亮夜空，但能这样清晰地看到星星")),
        )
    }

    @Test
    fun `a clause left on a semicolon ends with a full stop and one left on a colon is dropped`() {
        // Seen on 2026-12-24 in Chinese: «江户时代这里靠近江户城北侧，多是武家屋敷；» was read out.
        assertEquals(
            "1-2：江户时代这里靠近江户城北侧，多是武家屋敷。",
            GroundingCheck.remove("1-2：江户时代这里靠近江户城北侧，多是武家屋敷；如今成了书香满街的地方，走起来还能想象出从前那条小路的影子。", listOf("如今成了书香满街的地方，走起来还能想象出从前那条小路的影子。")),
        )
        assertEquals("寺があります。", GroundingCheck.remove("寺があります；古い。", listOf("古い")))
        assertEquals("It was built in 1913.", GroundingCheck.remove("It was built in 1913; it seats 490.", listOf("it seats 490.")))
        assertEquals("寺があります。", GroundingCheck.remove("寺があります。見どころは二つ：本堂と庭です。", listOf("本堂と庭です。")))
    }

    @Test
    fun `an English clause left after a comma goes and the sentences around it stay`() {
        // Seen on 2026-12-26: «…the first gateway to this sacred site. , and has drawn millions of visitors…» was read out.
        assertEquals(
            "Just ahead is the Kaminarimon Gate. It is free to enter.",
            GroundingCheck.remove(
                "Just ahead is the Kaminarimon Gate. The temple was founded in 645, and has drawn millions of visitors, 3.5 million at New Year. It is free to enter.",
                listOf("The temple was founded in 645"),
            ),
        )
        // Seen the same day, with the comma in what was quoted: «…sways in the breeze. and has drawn millions each year…».
        assertEquals(
            "The lantern sways in the breeze. The temple is open from 6 a.m. to 5 p.m. every day.",
            GroundingCheck.remove(
                "The lantern sways in the breeze. It is the oldest temple in the city, and has drawn millions each year, especially in May. The temple is open from 6 a.m. to 5 p.m. every day.",
                listOf("It is the oldest temple in the city,"),
            ),
        )
        // «…visiting Senso-ji, .» was shown the same day.
        assertEquals("It served pilgrims visiting Senso-ji. It is lively.", GroundingCheck.remove("It served pilgrims visiting Senso-ji, one of the oldest temples. It is lively.", listOf("one of the oldest temples")))
        // A whole sentence quoted without its full stop leaves no full stop of its own.
        assertEquals("The gate is red. It is free.", GroundingCheck.remove("The gate is red. It was built in 1960. It is free.", listOf("It was built in 1960")))
        assertEquals("寺があります。庭も広いです。", GroundingCheck.remove("寺があります。1960年に建ちました。庭も広いです。", listOf("1960年に建ちました")))
        assertEquals(
            "A gate.\n\ncontinuation: It is red.",
            GroundingCheck.remove("A gate.\n\ncontinuation: It opened in 1960. It is red.", listOf("continuation: It opened in 1960.")),
        )
        assertEquals("1-1: It is sunny.\n1-2:", GroundingCheck.remove("1-1: It is sunny.\n1-2: Founded in 645, it is old.", listOf("Founded in 645")))
        assertEquals("It is free to enter.", GroundingCheck.remove("Founded in 645, it is the oldest temple. It is free to enter.", listOf("Founded in 645")))
        assertEquals("The gate is 3.9 m tall.", GroundingCheck.remove("The gate is 3.9 m tall. It is red, and was built in 1960.", listOf("and was built in 1960.")))
        assertEquals("The gate is 3.9 m tall.", GroundingCheck.remove("The gate is 3.9 m tall. Red, as built, it glows.", listOf("Red, as built, it glows.")))
        // In Korean the clause left can stand by itself, as in Japanese and Chinese.
        assertEquals("절이 있습니다. 마음도 편해집니다.", GroundingCheck.remove("절이 있습니다. 645년에 세워졌고, 마음도 편해집니다.", listOf("645년에 세워졌고")))
    }

    @Test
    fun `a sentence given with its line's mark is taken out and the mark stays`() {
        // Seen on 2026-12-24: the reviewer quoted «続き：…ちなむものです。», and «その庭園は…» joined the narration.
        val text = "劇場です。\n\n続き：地名の後楽園は、小石川後楽園にちなむものです。その庭園は今も文京区後楽に残っています。"
        assertEquals(
            "劇場です。\n\n続き：その庭園は今も文京区後楽に残っています。",
            GroundingCheck.remove(text, listOf("続き：地名の後楽園は、小石川後楽園にちなむものです。")),
        )
        assertEquals("1-1：晴れたね。\n1-2：", GroundingCheck.remove("1-1：晴れたね。\n1-2：寺がある。", listOf("1-2：寺がある。")))
    }
}

class ContentReviewTest {
    private val user = "名称: 法立寺\n種別: 寺院"
    private val calls = mutableListOf<Triple<Purpose, String, String?>>()

    private fun review(rounds: Int, vararg replies: String, language: AppLanguage = AppLanguage.JA): ContentReview {
        val queue = ArrayDeque(replies.toList())
        return ContentReview(
            narrator = { purpose, _, u, reviewOf ->
                calls += Triple(purpose, u, reviewOf)
                Generated(queue.removeFirst(), if (reviewOf == null) "id1" else null)
            },
            maxRounds = { rounds },
            language = { language },
        )
    }

    /** Seen on 2026-12-01: in Chinese, half the spots' narrations came in Japanese, and their rewrites too (C-13). */
    @Test
    fun `a first draft in another language is asked for again once, and reviewed only when it then is in the app's`() = runBlocking {
        val r = review(3, "こちらが了源寺です。静かなお寺ですね。", "这里是了源寺。是一座安静的寺院。", """{"issues": []}""", language = AppLanguage.ZH_HANS)
            .make(Purpose.GUIDE, "s", user)
        assertEquals("这里是了源寺。是一座安静的寺院。", r.text)
        assertEquals(listOf(Purpose.GUIDE, Purpose.GUIDE, Purpose.REVIEW), calls.map { it.first })
        assertEquals(listOf(null, "id1", "id1"), calls.map { it.third })
        assertTrue(calls[1].second.endsWith(ContentReview.LANGUAGE_AGAIN))
    }

    @Test
    fun `a draft still in another language isn't reviewed, and a rewrite in another language is left out`() = runBlocking {
        val off = review(3, "こちらが了源寺です。", "やはり了源寺です。", language = AppLanguage.ZH_HANS).make(Purpose.GUIDE, "s", user)
        assertEquals(Reviewed("こちらが了源寺です。", 0, false, emptyList()), off)
        assertEquals(2, calls.size)
        calls.clear()
        val r = review(
            3,
            "这里是了源寺。以前有一个大池塘。",
            issues("以前有一个大池塘。"),
            "こちらが了源寺です。",
            language = AppLanguage.ZH_HANS,
        ).make(Purpose.GUIDE, "s", user)
        assertEquals("这里是了源寺。", r.text)
        assertEquals(0, r.rewrites)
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

    /** C-5 ④: looked at once, what is found taken out, not rewritten. */
    @Test
    fun `without rewrites, reviews once and takes out what is found`() = runBlocking {
        val r = review(3, "法立寺です。昔は池がありました。静かです。", issues("昔は池がありました。"))
            .make(Purpose.GUIDE, "s", user, rewrite = false)
        assertEquals(Reviewed("法立寺です。静かです。", 0, true, listOf("昔は池がありました。")), r)
        assertEquals(listOf(Purpose.GUIDE, Purpose.REVIEW), calls.map { it.first })
        assertEquals("id1", calls[1].third)
        calls.clear()
        val none = review(0, "法立寺です。昔は池がありました。").make(Purpose.GUIDE, "s", user, rewrite = false)
        assertEquals(Reviewed("法立寺です。昔は池がありました。", 0, false, emptyList()), none)
        assertEquals(1, calls.size)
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
        assertEquals(null, ContentReview.parseIssues("問題はありません"))
        assertEquals(emptyList<Issue>(), ContentReview.parseIssues("""{"issues": []}"""))
        assertEquals(emptyList<Issue>(), ContentReview.parseIssues("""{"issues": []"""))
    }

    /** Seen on 2026-12-22: the reviewer took out «講道館柔道の発祥の地» as only in the 参考の文章 (TALK-QUALITY C-2). */
    @Test
    fun `a fact the reviewer quotes from what was given is kept, a quote not there or a clash with the situation is not`() = runBlocking {
        val given = "名称: 永昌寺\n<参考の文章 情報源=\"Wikipedia\">\n永昌寺は浄土宗の寺院。講道館柔道の発祥の地。\n</参考の文章>\n時間帯: 夜"
        val draft = "Wikipedia によると、講道館柔道の発祥の地です。室町時代の創建です。明るい昼ですね。"
        val found = """{"issues": [
            {"text": "Wikipedia によると、講道館柔道の発祥の地です。", "kind": "fact", "quote": "講道館柔道の 発祥の地。", "why": "タグにない"},
            {"text": "室町時代の創建です。", "kind": "fact", "quote": "室町時代に創建", "why": "渡していない"},
            {"text": "明るい昼ですね。", "kind": "env", "quote": "時間帯: 夜", "why": "夜"}
        ]}"""
        val r = review(1, draft, found).make(Purpose.GUIDE, "s", given, rewrite = false)
        assertEquals(listOf("室町時代の創建です。", "明るい昼ですね。"), r.removed)
        assertEquals("Wikipedia によると、講道館柔道の発祥の地です。", r.text)
        assertTrue(ContentReview.given(Issue("a", "eval", "", "浄土宗の寺院"), given))
        assertFalse(ContentReview.given(Issue("a", "fact", "", "寺院"), given))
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

    /** Seen on 2026-12-27 (TabiGuide 1.8.1): the reviewer found «煎じて飲んだ», and it was read out all the same. */
    @Test
    fun `a reply with a brace too many or a colon lost is still read`() {
        assertEquals(
            listOf(Issue("古い寺です。", "fact", "資料と食い違う"), Issue("御影を煎じて飲んだ", "fact", "資料にない", "御影を飲ませた"), Issue("評判です。", "eval", "評価")),
            ContentReview.parseIssues(
                """{"issues": [{"text": "古い寺です。", "kind": "fact", "quote": "", "why": "資料と食い違う"}}, {"text": "御影を煎じて飲んだ", "kind": "fact", "quote": "御影を飲ませた", "why": "資料にない"}, {"text": "評判です。", "kind": "eval", "why": "評価"}]}""",
            ),
        )
        assertEquals(
            listOf(Issue("A。", "fact", "由来は資料にない"), Issue("B。", "fact", "渡していない")),
            ContentReview.parseIssues("""{"issues": [{"text": "A。", "kind": "fact", "why", "由来は資料にない"}, {"text": "B。", "kind": "fact", "why", "why": "渡していない"}]}"""),
        )
        assertEquals(
            listOf(Issue("a site named \"Panda Bridge,\" here.", "fact", "ない")),
            ContentReview.parseIssues("""{"issues": [{"text": "a site named \"Panda Bridge,\" here.", "kind": "fact", "why": "ない"}}]}"""),
        )
        // A reply cut off in the middle keeps what was whole.
        assertEquals(listOf(Issue("A。", "fact", "ない")), ContentReview.parseIssues("""{"issues": [{"text": "A。", "kind": "fact", "why": "ない"}, {"text": "B"""))
    }

    @Test
    fun `what a broken reply found is rewritten, and a reply that can't be read isn't taken as nothing found`() = runBlocking {
        val broken = """{"issues": [{"text": "昔は大きな池があったそうです。", "kind": "fact", "why": "渡していない"}}]}"""
        val r = review(3, "法立寺です。昔は大きな池があったそうです。", broken, "法立寺です。", """{"issues": []}""").make(Purpose.GUIDE, "s", user)
        assertEquals(Reviewed("法立寺です。", 1, true, emptyList()), r)
        calls.clear()
        val unread = review(3, "法立寺です。", "確かめました。").make(Purpose.GUIDE, "s", user)
        assertEquals(Reviewed("法立寺です。", 0, false, emptyList()), unread)
    }
}
