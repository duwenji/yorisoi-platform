package io.github.duwenji.yorisoi.core.text

import io.github.duwenji.yorisoi.core.text.AppLanguage.EN
import io.github.duwenji.yorisoi.core.text.AppLanguage.JA
import io.github.duwenji.yorisoi.core.text.AppLanguage.KO
import io.github.duwenji.yorisoi.core.text.AppLanguage.ZH_HANS
import org.junit.Assert.assertEquals
import org.junit.Test

/** People's own words and the voices that can read them (REQ-LANGUAGES D-9). */
class ForeignTextTest {
    /** Each text and the app languages whose voice reads it. */
    private val read = mapOf(
        "きょうは縁日です。通りに露店が並んでいます。" to setOf(JA),
        "桜がきれい" to setOf(JA),
        "Tokyo Skytree がよく見えます" to setOf(JA),
        "The evening market opens at five today." to setOf(EN),
        "Lovely view of Sensō-ji (浅草寺) from here" to setOf(EN),
        "今天有庙会，街上有很多摊位。" to setOf(ZH_HANS),
        "오늘은 장날입니다. 거리에 노점이 늘어서 있습니다." to setOf(KO),
        // Can't be told: read by the voices that can make something of it.
        "本日定休日" to setOf(JA, ZH_HANS),
        "Cafe 24" to setOf(JA, EN, ZH_HANS, KO),
        "！？ 100" to setOf(JA, EN, ZH_HANS, KO),
    )

    @Test
    fun `only the voices of its own language read a text`() {
        read.forEach { (text, languages) ->
            assertEquals(text, languages, AppLanguage.entries.filterNot { LanguageCheck.isForeign(text, it) }.toSet())
        }
    }
}
