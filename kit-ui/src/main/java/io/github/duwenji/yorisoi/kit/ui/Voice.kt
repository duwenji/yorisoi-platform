package io.github.duwenji.yorisoi.kit.ui

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp

/**
 * The type of what the companion says and what it speaks of, in the device's serif (Mincho in Japanese), apart from
 * everything to press or set, which stays in the theme's own type. The same wherever the user is.
 */
object Voice {
    /** A line said, on the companion's card. */
    val line = TextStyle(fontFamily = FontFamily.Serif, fontSize = 16.sp, lineHeight = 25.sp)

    /** A spot's name as a title. */
    val name = TextStyle(fontFamily = FontFamily.Serif, fontSize = 22.sp, lineHeight = 31.sp)

    /** A spot's guide, read standing still. */
    val story = TextStyle(fontFamily = FontFamily.Serif, fontSize = 17.sp, lineHeight = 28.sp)
}
