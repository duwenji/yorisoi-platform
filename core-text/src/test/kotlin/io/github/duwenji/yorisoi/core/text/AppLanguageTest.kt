package io.github.duwenji.yorisoi.core.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** REQ-LANGUAGES D-1・D-3・D-5・D-6・F-1. */
class AppLanguageTest {
    @Test
    fun `the first of the device's languages that is one of the four, else English`() {
        assertEquals(AppLanguage.KO, AppLanguage.resolve(listOf("fr-FR", "ko-KR", "ja-JP")))
        assertEquals(AppLanguage.EN, AppLanguage.resolve(listOf("fr-FR", "de-DE")))
        assertEquals(AppLanguage.EN, AppLanguage.resolve(emptyList()))
        assertEquals(AppLanguage.JA, AppLanguage.resolve(listOf("ja_JP")))
    }

    @Test
    fun `any Chinese is Simplified Chinese`() {
        assertEquals(AppLanguage.ZH_HANS, AppLanguage.resolve(listOf("zh-Hant-TW")))
        assertEquals(AppLanguage.ZH_HANS, AppLanguage.of("zh-CN"))
        assertEquals(AppLanguage.ZH_HANS, AppLanguage.of("zh-Hans"))
        assertNull(AppLanguage.of("fr"))
        assertNull(AppLanguage.of(null))
    }

    @Test
    fun `each language is found from its own tag`() {
        AppLanguage.entries.forEach { assertEquals(it, AppLanguage.of(it.tag)) }
    }

    @Test
    fun `lengths in Japanese characters become lengths that take as long to read`() {
        assertEquals(150, AppLanguage.JA.fromJapanese(150))
        assertEquals(420, AppLanguage.EN.fromJapanese(150))
        assertEquals(120, AppLanguage.ZH_HANS.fromJapanese(150))
        assertEquals(75, AppLanguage.JA.chars(15))
    }

    @Test
    fun `only the other languages add an instruction, which names the language`() {
        assertNull(AppLanguage.JA.instruction)
        assertTrue(AppLanguage.EN.instruction!!.contains("英語"))
        assertTrue(AppLanguage.ZH_HANS.instruction!!.contains("中国語（簡体字）"))
        assertTrue(AppLanguage.KO.instruction!!.contains("韓国語"))
    }

    @Test
    fun `the reminder speaks of the marks only when they are asked for`() {
        assertNull(AppLanguage.JA.reminder("「続き：」"))
        assertEquals("（答えは中国語（簡体字）だけで話す。印や番号は付けない）", AppLanguage.ZH_HANS.reminder("世間話を一言してください"))
        val marks = "（答えは中国語（簡体字）だけで話す。印は指示にある形のまま日本語で書く）"
        assertEquals(marks, AppLanguage.ZH_HANS.reminder("続きは「続き：」の後に書く"))
        assertEquals(marks, AppLanguage.ZH_HANS.reminder("「1-1：」「1-2：」の形で"))
        assertEquals(marks, AppLanguage.ZH_HANS.reminder("「1：」「2：」と番号を付ける"))
    }
    @Test
    fun `English and Korean requests carry the readings of the names in them`() {
        val readings = mapOf("横網" to "よこあみ", "隅田川テラス" to "すみだがわてらす", "谷" to "や", "両国" to "りょうごく")
        val asked = "いま走っているあたりの町「横網」について。スポット: 隅田川テラス"
        assertEquals("（名前の読み: 隅田川テラス=すみだがわてらす、横網=よこあみ）", AppLanguage.EN.readingsNote(asked, readings))
        assertEquals("（名前の読み: 隅田川テラス=すみだがわてらす、横網=よこあみ）", AppLanguage.KO.readingsNote(asked, readings))
        assertNull(AppLanguage.JA.readingsNote(asked, readings))
        assertNull(AppLanguage.ZH_HANS.readingsNote(asked, readings))
        assertNull(AppLanguage.EN.readingsNote("浅草寺のあたり", readings))
        assertTrue(AppLanguage.EN.instruction!!.contains("名前の読み"))
        assertTrue(!AppLanguage.ZH_HANS.instruction!!.contains("名前の読み"))
    }

    @Test
    fun `a word in a script the app doesn't speak is stray`() {
        assertTrue(LanguageCheck.hasStrayScript("灯りの数 шагает すが", AppLanguage.JA))
        assertTrue(LanguageCheck.hasStrayScript("The bridge مرحبا is old", AppLanguage.EN))
        assertTrue(LanguageCheck.hasStrayScript("浅草寺の 센소지", AppLanguage.JA))
        assertTrue(!LanguageCheck.hasStrayScript("센소지(浅草寺)는 오래된 절입니다", AppLanguage.KO))
        assertTrue(!LanguageCheck.hasStrayScript("Sensō-ji (浅草寺) is an old temple", AppLanguage.EN))
        assertTrue(!LanguageCheck.hasStrayScript("冬の夜、灯りが温かく見えます", AppLanguage.JA))
    }
}
