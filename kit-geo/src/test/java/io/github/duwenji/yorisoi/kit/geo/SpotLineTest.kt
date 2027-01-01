package io.github.duwenji.yorisoi.kit.geo

import io.github.duwenji.yorisoi.core.text.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Test

/** The fixed line of a spot with nothing to tell of it (platform TALK-QUALITY P-4). */
class SpotLineTest {
    @Test
    fun `the plain line names the kind only when the name doesn't`() {
        fun ja(name: String, category: String) = SpotLine.plain(name, category, AppLanguage.JA)
        assertEquals("架空陸橋です。", ja("架空陸橋", "橋"))
        assertEquals("架空寺です。", ja("架空寺", "寺院"))
        assertEquals("かくう、カフェです。", ja("かくう", "カフェ"))
        // 駅は、地図の名前に「駅」がないことが多い
        assertEquals("架空駅です。", ja("架空", "駅"))
        assertEquals("架空駅です。", ja("架空駅", "駅"))
        // 総称は言わない
        for (c in listOf("スポット", "名所", "自然", "水辺")) assertEquals("架空の丘です。", ja("架空の丘", c))
    }

    @Test
    fun `the plain line in the other languages`() {
        assertEquals("This is 架空寺.", SpotLine.plain("架空寺", "寺院", AppLanguage.EN))
        assertEquals("这里是架空寺。", SpotLine.plain("架空寺", "寺院", AppLanguage.ZH_HANS))
        assertEquals("여기는 架空寺입니다.", SpotLine.plain("架空寺", "寺院", AppLanguage.KO))
    }
}
