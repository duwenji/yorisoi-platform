package io.github.duwenji.yorisoi.kit.voice

import org.junit.Assert.assertEquals
import org.junit.Test

/** Names read as their readings just before the engine speaks (PLACE-READINGS P-1〜P-4). */
class ReadingsTest {
    private val readings = Readings(
        mapOf(
            "大谷田" to Readings.Entry("おおやた", "town"),
            "谷中" to Readings.Entry("やなか", "town"),
            "福寿院" to Readings.Entry("ふくじゅいん", "spot"),
            "東" to Readings.Entry("ひがし", "town"),
        ),
    )

    private fun spoken(text: String) = readings.apply(text).text

    @Test
    fun `a name is read as its reading, with what comes after it`() {
        assertEquals("おおやた公園が見えてきたね", spoken("大谷田公園が見えてきたね"))
        assertEquals("おおやた新町歩道橋", spoken("大谷田新町歩道橋"))
        assertEquals("やなかの路地を抜けると、ふくじゅいんです。", spoken("谷中の路地を抜けると、福寿院です。"))
    }

    @Test
    fun `a name right after a kanji is left as it is`() {
        assertEquals("大谷中学校", spoken("大谷中学校"))
        assertEquals("北大谷田", spoken("北大谷田"))
        assertEquals("「おおやた」", spoken("「大谷田」"))
    }

    @Test
    fun `the longest name comes first, and nothing inside it is matched again`() {
        val r = Readings(mapOf("大谷田" to Readings.Entry("おおやた", "town"), "大谷田新町" to Readings.Entry("おおやたしんまち", "spot"), "谷田" to Readings.Entry("やた", "town")))
        assertEquals("おおやたしんまち歩道橋", r.apply("大谷田新町歩道橋").text)
        assertEquals(listOf(Readings.Replaced("大谷田新町", "おおやたしんまち", "spot")), r.apply("大谷田新町歩道橋").replaced)
    }

    @Test
    fun `what was put in is told, and a name of one character is never matched`() {
        val applied = readings.apply("東の大谷田から谷中へ")
        assertEquals("東のおおやたからやなかへ", applied.text)
        assertEquals(listOf(Readings.Replaced("大谷田", "おおやた", "town"), Readings.Replaced("谷中", "やなか", "town")), applied.replaced)
        assertEquals(Readings.Applied("大谷田", emptyList()), Readings.NONE.apply("大谷田"))
    }

    @Test
    fun `a word of one kanji standing alone is read as given, and left as it is inside a word`() {
        val applied = Readings.NONE.apply("名前に「仏」とあるが、仏教とは関係がない。今日は仏滅。")
        assertEquals("名前に「ほとけ」とあるが、仏教とは関係がない。今日は仏滅。", applied.text)
        assertEquals(listOf(Readings.Replaced("仏", "ほとけ", "word")), applied.replaced)
        assertEquals("ほとけさまのお顔。大仏と仏像", spoken("仏さまのお顔。大仏と仏像"))
        assertEquals("ほとけ", spoken("仏"))
    }

    @Test
    fun `a word of one kanji right after kana is read as given, and left as it is after a digit or a kanji`() {
        val applied = Readings.NONE.apply("歩いた分だけ、景色が変わる。")
        assertEquals("歩いたぶんだけ、景色が変わる。", applied.text)
        assertEquals(listOf(Readings.Replaced("分", "ぶん", "word")), applied.replaced)
        assertEquals("そのぶん、ゆっくり。カロリーぶんは歩いた。", spoken("その分、ゆっくり。カロリー分は歩いた。"))
        assertEquals("あと5分、10分ほど。自分の半分。", spoken("あと5分、10分ほど。自分の半分。"))
        assertEquals("道が分かれる。ここで分ける。よく分る。", spoken("道が分かれる。ここで分ける。よく分る。"))
        assertEquals("分だけ", spoken("分だけ"))
        assertEquals("のぶん", spoken("の分"))
    }

    @Test
    fun `a word of one kanji with two readings is read as given only in the phrases that tell it`() {
        val applied = Readings.NONE.apply("次の角を曲がってみませんか。")
        assertEquals("次のかどを曲がってみませんか。", applied.text)
        assertEquals(listOf(Readings.Replaced("角", "かど", "word")), applied.replaced)
        assertEquals("町のかどに昔の面影。2つ目のかどまで。", spoken("町の角に昔の面影。2つ目の角まで。"))
        assertEquals("そのかどを左に。かどの店。このかどを曲がると", spoken("その角を左に。角の店。この角を曲がると"))
        assertEquals("大鹿の角が落ちるころ。鹿の角を拾う。角が生える", spoken("大鹿の角が落ちるころ。鹿の角を拾う。角が生える"))
        assertEquals("街角を曲がる。町の角度。三角と四角", spoken("街角を曲がる。町の角度。三角と四角"))
        assertEquals("次のかど", spoken("次の角"))
    }
}
