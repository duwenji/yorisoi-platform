package io.github.duwenji.yorisoi.kit.geo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which texts tell nothing beyond where a place is and what kind it is (platform TALK-QUALITY P-4). */
class BareTextTest {
    @Test
    fun `a sentence with only the place, the kind and the sect is bare`() {
        for (s in listOf(
            "高岩寺は、東京都豊島区巣鴨にある曹洞宗の寺院。",
            "根津神社は、東京都文京区根津にある神社。",
            "真性寺（しんしょうじ、旧字体：眞性寺）は、東京都豊島区巣鴨にある真言宗豊山派の寺院。",
            "碑文谷公園は、東京都目黒区碑文谷にある目黒区立の公園である。",
            "東京都千代田区・文京区にある東日本旅客鉄道・東京都交通局の駅",
            "葛飾区柴又にある神社",
        )) assertTrue(s, BareText.isBare(s))
    }

    @Test
    fun `a sentence that tells of the place is not bare`() {
        for (s in listOf(
            "和田倉橋とは、東京都千代田区にある、江戸城跡の内郭門のひとつである和田倉門に架かっていた橋。",
            "湯島天満宮は、東京都文京区湯島三丁目にある天満宮で、菅原道真を含む二柱の祭神を祀る神社。",
            "日枝神社は、東京都千代田区永田町二丁目にある、山王信仰の神社。",
            "山本亭は、東京都葛飾区柴又七丁目にある、1920年代に建てられた近代和風建築の邸宅。",
            "東京都北区にある日光御成道の一里塚",
            "A small shrine rebuilt in 1923",
        )) assertFalse(s, BareText.isBare(s))
    }

    @Test
    fun `a text tells when one of its sentences does`() {
        assertTrue(BareText.tells("東京都豊島区巣鴨にある真言宗豊山派の寺院。江戸六地蔵の第3番。"))
        assertFalse(BareText.tells("葛飾区柴又にある神社"))
        for (s in listOf("", " ", "。", "。。")) assertFalse(BareText.tells(s))
    }

    @Test(timeout = 1000)
    fun `a long text is judged at once`() {
        BareText.tells("東京都足立区の".repeat(2000))
    }

    @Test
    fun `the land's text keeps only what tells of the land`() {
        assertNull(BareText.landText("架空町は、東京都足立区の町名。現行行政地名は架空町一丁目から架空町七丁目。郵便番号は000-0000。"))
        assertNull(BareText.landText("架空町は、東京都足立区の町名。古くは湿地だった。"))
        assertEquals(
            "江戸時代に新田として開かれ、明治まで水田が広がっていた。",
            BareText.landText("架空町は、東京都足立区の町名。江戸時代に新田として開かれ、明治まで水田が広がっていた。人口は1万人。"),
        )
    }
}
