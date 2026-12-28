package io.github.duwenji.yorisoi.kit.companion

import org.junit.Assert.assertEquals
import org.junit.Test

class SaidLinesTest {
    private val line = "ここのところ、あっという間に2キロ以上走ったね。灯火の数もだんだん増えたし、夜のまちは静かだけど、人の暮らしを感じる温かさがある。"

    private fun after(vararg lines: String) = SaidLines().apply { lines.forEach(::add) }

    @Test
    fun `a line copied with a comma less is dropped (seen on 2026-12-28)`() {
        assertEquals("", after(line).unsaid(line.replace("ところ、", "ところ")))
    }

    @Test
    fun `only the sentence said already is taken out`() {
        assertEquals("星が見えそうですね。", after(line).unsaid("灯火の数もだんだん増えたし、夜のまちは静かだけど、人の暮らしを感じる温かさがある。星が見えそうですね。"))
        assertEquals("The lamps are lit.", after("We have walked 3.5 km along the river.").unsaid("We have walked 3.5 km along the river. The lamps are lit."))
    }

    @Test
    fun `another place, another number or a short word is not the same`() {
        val said = after("氷川神社は、東京都足立区千住4丁目にある神社と紹介されています。", "歩いてきた道のりは1.3キロになりましたね。", "いい夜ですね。")
        for (new in listOf("氷川神社は、東京都足立区千住大川町にある神社と紹介されています。", "歩いてきた道のりは1.9キロになりましたね。", "いい夜ですね。")) {
            assertEquals(new, said.unsaid(new))
        }
        val names = after("勝専寺は、東京都足立区にある浄土宗の寺院です。")
        assertEquals("金蔵寺は、東京都足立区にある真言宗の寺院です。", names.unsaid("金蔵寺は、東京都足立区にある真言宗の寺院です。"))
    }

    @Test
    fun `text with nothing said already comes back as it was`() {
        val text = "静かな夜です。\n\n風も穏やかですね。 "
        assertEquals(text, after(line).unsaid(text))
    }
}
