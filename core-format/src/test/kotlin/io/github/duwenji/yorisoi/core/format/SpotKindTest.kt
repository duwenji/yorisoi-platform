package io.github.duwenji.yorisoi.core.format

import io.github.duwenji.yorisoi.core.text.AppLanguage
import io.github.duwenji.yorisoi.core.text.Languages
import org.junit.After
import org.junit.Test
import org.junit.Assert.assertEquals

class SpotKindTest {
    @After
    fun back() {
        Languages.current = AppLanguage.JA
    }

    @Test
    fun `a category reads in the app's language, the one no kind has too`() {
        Languages.current = AppLanguage.EN
        assertEquals("Temple", SpotKind.labelOf("寺院"))
        assertEquals("Spot", SpotKind.labelOf(SpotKind.OTHER))
        assertEquals("未知", SpotKind.labelOf("未知"))
        Languages.current = AppLanguage.JA
        assertEquals("寺院", SpotKind.labelOf("寺院"))
    }
}
