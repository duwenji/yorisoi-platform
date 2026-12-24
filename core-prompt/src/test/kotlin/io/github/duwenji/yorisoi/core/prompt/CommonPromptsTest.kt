package io.github.duwenji.yorisoi.core.prompt

import io.github.duwenji.yorisoi.core.prompt.CommonPrompts.Frame
import io.github.duwenji.yorisoi.core.prompt.CommonPrompts.Mode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommonPromptsTest {
    private val walk = Frame(Mode.WALK, "イヤホンで、歩きながら聞いている", "散歩の連れ", "スポット", 80, "200〜300字程度")
    private val cycle = Frame(Mode.CYCLE, "自転車で走りながら、スピーカーで聞いている", "自転車の相棒", "見どころ", 75, "75字以内")

    private val templates = CommonPrompts.templates { error("no app file $it") }

    private fun guide(frame: Frame) =
        templates.render(CommonPrompts.GUIDE_SYSTEM, frame.vars() + mapOf("persona" to "案内人です。", "focus" to "歴史を話す。"))

    private fun companion(frame: Frame) =
        templates.render(CommonPrompts.COMPANION_SYSTEM, frame.vars() + mapOf("persona" to "友だちです。", "topics" to "季節の話。"))

    /** TALK-QUALITY AC-1 (P-11): the shared files name no way of moving; the apps' values do. */
    @Test
    fun `the frame names no way of moving`() {
        val words = listOf("散歩", "散策", "歩", "走", "自転車", "ポタリング", "ペダル", "ライド")
        for (name in CommonPrompts.FILES - CommonPrompts.CYCLE_CAUTION) {
            val text = CommonPrompts.read(name).replace(Regex("\\{\\{![\\s\\S]*?\\}\\}"), "")
            for (w in words) assertFalse("$name says $w", w in text)
        }
    }

    /** TALK-QUALITY AC-3 (P-8): the caution only when cycling, the traffic line always. */
    @Test
    fun `the cycling caution comes only with cycle, the traffic line with both`() {
        for (render in listOf(::guide, ::companion)) {
            val w = render(walk)
            val c = render(cycle)
            assertFalse(w.contains("目を向けさせる"))
            assertTrue(c.contains("目を向けさせる"))
            assertFalse(w.contains("スマートフォンを操作"))
            assertTrue(c.contains("スマートフォンを操作"))
            assertTrue(w.contains("交通の決まりに反すること"))
            assertTrue(c.contains("交通の決まりに反すること"))
        }
    }

    /** REQ-CHANNEL-CONTROLS D-1・F-2: outside the channel's regions the guard says so, and only then. */
    @Test
    fun `outside the channel's regions the guard says so`() {
        for (render in listOf(::guide, ::companion)) {
            assertFalse(render(walk).contains("このチャンネルが案内する地域の外"))
            assertTrue(render(walk.copy(outsideRegion = true)).contains("このチャンネルが案内する地域の外"))
            assertTrue(render(cycle.copy(outsideRegion = true)).contains("このチャンネルが案内する地域の外"))
        }
    }

    @Test
    fun `the app's values go in`() {
        val g = guide(walk)
        assertTrue(g.contains("利用者はイヤホンで、歩きながら聞いている。"))
        assertTrue(g.contains("散歩の連れとして"))
        assertTrue(g.contains("解説の本文は200〜300字程度を目安にまとめる"))
        assertTrue(g.contains("1〜2文・80字以内"))
        val c = companion(cycle)
        assertTrue(c.contains("あなたは自転車の相棒として話す。"))
        assertTrue(c.contains("1〜2文・75字以内で話しかける"))
    }

    @Test
    fun `every part renders, the purpose first and the guard last`() {
        for (text in listOf(guide(walk), companion(walk), guide(cycle), companion(cycle))) {
            assertTrue(text.startsWith("# 目的\n- 根拠のある話で"))
            // TALK-QUALITY P-1・P-2 (2026-12-22): no padding with general talk, no reputation or taste.
            assertTrue(text.contains("一般の話や感想で長さを満たさない"))
            assertTrue(text.contains("渡していない評判・人気・味・質・おすすめを言うこと"))
            assertFalse(text.contains("短く切り上げない"))
            assertTrue(text.substringAfterLast("# ").startsWith("守ること"))
            assertFalse(text.contains("{{"))
            assertTrue(text.contains("渡していない由来・年代・宗派・人物・出来事・構造"))
            assertTrue(text.contains("「〜と伝わります」「〜という言い伝えがあります」"))
        }
    }

    /** TALK-QUALITY C-2 ③: the reviewer looks for reputation and taste too; the rewrite adds no padding (C-3). */
    @Test
    fun `the reviewer looks for evaluations and the rewrite drops what has no ground`() {
        val system = CommonPrompts.read(CommonPrompts.Review.SYSTEM)
        assertTrue(system.contains("eval（評価の言い切り）"))
        assertTrue(system.contains("fact・env・eval のどれか"))
        val rewrite = CommonPrompts.read(CommonPrompts.Review.REWRITE)
        assertTrue(rewrite.contains("その文を削ってください"))
        assertFalse(rewrite.contains("同じくらいの長さを保って"))
        // A line with every sentence taken out keeps its mark only (seen on 2026-12-24: «続き：二百番目の番号で作り直します。»).
        assertTrue(rewrite.contains("その行には目印だけを残し、目印のあとには何も書かないでください"))
    }

    /** REQ-REQUESTS F-28: the introduction asks for 2 or 3 sentences of the facts given. */
    @Test
    fun `the destination is introduced from the facts given`() {
        val text = CommonPrompts.templates { error(it) }.render(
            CommonPrompts.DESTINATION_INTRO,
            mapOf("name" to "麺屋さくら", "category" to "飲食店", "tags" to listOf("cuisine=ramen", "start_date=1965"), "facts" to null, "refs" to null, "researched" to null),
        )
        assertTrue(text.contains("名称: 麺屋さくら"))
        assertTrue(text.contains("- start_date=1965"))
        assertTrue(text.contains("2〜3 文"))
        assertTrue(text.contains("評判・人気・味・質・おすすめは言わない"))
        assertFalse(text.contains("{{"))
    }

    /** The guide's body and continuations (platform REQ-RICH-TALK F-11〜F-13). */
    @Test
    fun `continuations come only from material, and the body doesn't start with the name and kind`() {
        val g = guide(cycle)
        assertTrue(g.contains("「続き」を0〜3つ付ける"))
        assertTrue(g.contains("① 由来・人物・できごと"))
        assertTrue(g.contains("続きを付けず本文だけにする"))
        assertTrue(g.contains("名前と種類だけで始めない"))
        assertTrue(g.contains("参考の文章の一言を付けたものだけを渡す"))
    }

    @Test
    fun `the reviewer's and the rewrite's prompts render`() {
        assertTrue(templates.render(CommonPrompts.Review.SYSTEM).contains("{\"issues\": []}"))
        val user = templates.render(CommonPrompts.Review.USER, mapOf("given" to "名称: 法立寺", "draft" to "法立寺です。"))
        assertEquals("# 作る AI に渡した情報\n名称: 法立寺\n\n# 確かめる話\n法立寺です。", user)
        val rewrite = templates.render(
            CommonPrompts.Review.REWRITE,
            mapOf("issues" to listOf(mapOf("text" to "曹洞宗のお寺です。", "why" to "宗派がない")), "draft" to "法立寺です。曹洞宗のお寺です。"),
        )
        assertTrue(rewrite.contains("- 「曹洞宗のお寺です。」: 宗派がない"))
        assertTrue(rewrite.contains("さきほどの話:\n法立寺です。曹洞宗のお寺です。"))
    }

    @Test
    fun `a bundle is asked for with its topics and marks`() {
        val text = templates.render(
            CommonPrompts.CHAT_BUNDLE,
            mapOf("topics" to listOf(mapOf("label" to "季節と天気"), mapOf("label" to "道")), "max_chars" to 120),
        )
        assertTrue(text.contains("- 季節と天気\n- 道"))
        assertTrue(text.contains("「1-1：」"))
        assertTrue(text.contains("1〜2文・120字以内"))
    }

    @Test
    fun `an app's own files still load, the frame's come from the library`() {
        val t = CommonPrompts.templates { name -> if (name == "app/system") "{{> common/guard}}\n" else error(name) }
        assertTrue(t.render("app/system", mapOf("cycle" to false, "outside_region" to false)).contains("事実でないことを、事実として話さない"))
    }

    /** platform REQ-NARRATOR-STYLE F-9・F-10・AC-5: the style after the role, none without one. */
    @Test
    fun `a narrator style comes after the role, with its rules, and nothing without one`() {
        for (render in listOf(::guide, ::companion)) {
            val plain = render(walk)
            assertFalse(plain.contains("話しぶり"))
            for (style in CommonPrompts.STYLES) {
                val text = render(walk.withStyle(style))
                val role = text.substringAfter("# 役割").substringBefore("\n# ")
                assertTrue(role.contains("## 話しぶり"))
                assertTrue(role.contains("人・地域・信仰・体・名前をからかわない"))
                assertTrue(role.contains("話しぶりの型の名前"))
                for (other in CommonPrompts.STYLES - style) assertFalse(role.contains(LINES.getValue(other)))
                assertTrue(role.contains(LINES.getValue(style)))
                assertFalse(text.contains("{{"))
            }
        }
        for (style in CommonPrompts.STYLES) {
            assertEquals(style, CommonPrompts.styleOf(guide(cycle.withStyle(style))))
            assertEquals(style, CommonPrompts.styleOf(companion(walk.withStyle(style))))
        }
        assertEquals(null, CommonPrompts.styleOf(guide(walk)))
        assertEquals(null, walk.withStyle("default").style)
        assertEquals(null, walk.withStyle("poet").style)
    }

    /** F-12: each style's words are 200 characters at most. */
    @Test
    fun `each style is 200 characters at most`() {
        for (style in CommonPrompts.STYLES) {
            val text = CommonPrompts.read("common/styles/$style").replace(Regex("\\{\\{![\\s\\S]*?\\}\\}"), "").trim()
            assertTrue("$style is ${text.length}", text.length <= 200)
        }
    }

    /** REQ-REQUESTS F-13: the request prompt takes no values and asks for the JSON alone. */
    @Test
    fun `the request prompt renders as written and asks for the JSON`() {
        val text = templates.render(CommonPrompts.Request.SYSTEM, emptyMap())
        assertFalse(text.contains("{{"))
        assertTrue(text.contains("JSON だけを出します"))
        assertTrue(text.contains("\"kind\": null"))
    }

    private companion object {
        val LINES = mapOf("humor" to "ユーモアを多めにする", "scholar" to "物知りらしく", "gentle" to "やさしく、気づかい")
    }
}
