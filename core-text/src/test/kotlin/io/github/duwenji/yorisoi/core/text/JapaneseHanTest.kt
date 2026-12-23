package io.github.duwenji.yorisoi.core.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.Charset

/** REQ-LANGUAGES R-1: simplified characters in a Japanese reply are put to their Japanese forms. */
class JapaneseHanTest {
    @Test
    fun `a simplified character slipped into Japanese is put to its Japanese form`() {
        assertEquals("ちょっと不思議な博物館が近づいてきますよ。", JapaneseHan.fromSimplified("ちょっと不思議な博物馆が近づいてきますよ。"))
        assertEquals("駒形橋の東側", JapaneseHan.fromSimplified("駒形桥の东側"))
    }

    @Test
    fun `Japanese text is left as it is`() {
        val text = "浅草寺の雷門は、静かな夜にも人が来ます。鱖魚群の頃ですね。"
        assertSame(text, JapaneseHan.fromSimplified(text))
    }

    @Test
    fun `no character in the table is one Japanese writes, and every form put back is`() {
        val sjis = Charset.forName("windows-31j").newEncoder()
        val simplified = "馆门车东们这说时对为发过还么样问题见经现动电开关长读记让请谢试图书话语认识钱买卖饭鱼鸟马龙风级节华园场乐处应义习亲爱边远运进连选达厅药顾产业师总历岁亚恶钟铁银钢锦闻阳阴际陆险隐难页顶项顺须领频颜飞饮骑验鸣龟齐桥庙汤烧热树岛县铺观览战线细绿红纪约织终结给绘统继续罗职联肃脑艺苏荣蓝虽补规视计订讨训设访证评词译诗调谈贝负财责败货质贵费贸资赏赛赵轮转轻载辆农迁邮邻酱释钓铃镇闭间闲阁队阶陈雾韩鸡齿"
        for (c in simplified) {
            assertTrue("$c is written in Japanese", !sjis.canEncode(c))
            val back = JapaneseHan.fromSimplified(c.toString()).single()
            assertTrue("$c has no Japanese form", back != c && sjis.canEncode(back))
        }
    }
}
