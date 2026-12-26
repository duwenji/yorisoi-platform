package io.github.duwenji.yorisoi.kit.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppColorSchemeTest {
    private val surfaces: List<Pair<String, (ColorScheme) -> Color>> = listOf(
        "low" to { it.surfaceContainerLow }, "container" to { it.surfaceContainer }, "high" to { it.surfaceContainerHigh },
        "highest" to { it.surfaceContainerHighest }, "variant" to { it.surfaceVariant },
    )

    @Test
    fun `no surface is left to Material's lilac`() {
        for (dark in listOf(false, true)) {
            val material = if (dark) darkColorScheme() else lightColorScheme()
            for ((name, of) in surfaces) assertNotEquals("$name, dark=$dark", of(material), of(yorisoiColorScheme(dark)))
        }
    }

    @Test
    fun `text reads on every surface`() {
        for (dark in listOf(false, true)) {
            val s = yorisoiColorScheme(dark)
            for ((name, of) in surfaces) {
                assertTrue("$name, dark=$dark", contrast(s.onSurface, of(s)) >= 7f)
                assertTrue("faint on $name, dark=$dark", contrast(s.onSurfaceVariant, of(s)) >= 4.5f)
            }
            assertTrue("button, dark=$dark", contrast(s.onPrimary, s.primary) >= 4.5f)
        }
    }

    private fun contrast(a: Color, b: Color): Float {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05f) / (lo + 0.05f)
    }
}
