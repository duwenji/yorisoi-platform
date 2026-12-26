package io.github.duwenji.yorisoi.kit.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/** The yorisoi green, as on the launcher icons (drawable/yorisoi_launcher_background). */
private val Green = Color(0xFF2E7D32)
private val GreenContainer = Color(0xFFD7EED5)
private val OnGreenContainer = Color(0xFF0B2E0F)
private val Background = Color(0xFFFBFDF8)

private val GreenDark = Color(0xFF81C784)
private val GreenContainerDark = Color(0xFF1F3A21)
private val BackgroundDark = Color(0xFF111411)

/** Text, its fainter kind and the lines, the same under every look. */
private val Ink = Color(0xFF1A1F1B)
private val Faint = Color(0xFF4A524C)
private val Outline = Color(0xFF747D76)
private val OutlineVariant = Color(0xFFC6CEC6)
private val InkDark = Color(0xFFE6ECE6)
private val FaintDark = Color(0xFFBFC8C0)
private val OutlineDark = Color(0xFF89938B)
private val OutlineVariantDark = Color(0xFF414943)

/** The yorisoi colors, light or [dark]; kit-mood's MoodTheme starts from these with no mood. */
fun yorisoiColorScheme(dark: Boolean): ColorScheme =
    if (dark) appColorScheme(GreenDark, GreenContainerDark, GreenContainer, BackgroundDark, dark = true)
    else appColorScheme(Green, GreenContainer, OnGreenContainer, Background, dark = false)

/**
 * A whole scheme from one look: the main color, a soft [container] with [onContainer] on it, and the page's
 * [background]. The sheets, cards, menus and dialogs are the background tinted toward the container: Material's
 * own values for them are lilac, whatever the main color is, so none is left to its default.
 */
fun appColorScheme(primary: Color, container: Color, onContainer: Color, background: Color, dark: Boolean): ColorScheme {
    // On a dark page a raised surface is lighter; on a light one it is more tinted.
    fun raised(step: Int) = if (dark) lerp(background, onContainer, 0.03f * step) else lerp(background, container, 0.15f * step)
    return if (dark) {
        darkColorScheme(
            primary = primary, onPrimary = background,
            primaryContainer = container, onPrimaryContainer = onContainer,
            secondary = primary, onSecondary = background,
            secondaryContainer = container, onSecondaryContainer = onContainer,
            background = background, onBackground = InkDark, surface = background, onSurface = InkDark,
            surfaceVariant = raised(5), onSurfaceVariant = FaintDark, surfaceTint = primary,
            surfaceDim = background, surfaceBright = raised(6),
            surfaceContainerLowest = background, surfaceContainerLow = raised(1), surfaceContainer = raised(2),
            surfaceContainerHigh = raised(3), surfaceContainerHighest = raised(4),
            outline = OutlineDark, outlineVariant = OutlineVariantDark,
        )
    } else {
        lightColorScheme(
            primary = primary, onPrimary = Color.White,
            primaryContainer = container, onPrimaryContainer = onContainer,
            secondary = primary, onSecondary = Color.White,
            secondaryContainer = container, onSecondaryContainer = onContainer,
            background = background, onBackground = Ink, surface = background, onSurface = Ink,
            surfaceVariant = raised(5), onSurfaceVariant = Faint, surfaceTint = primary,
            surfaceDim = raised(5), surfaceBright = background,
            surfaceContainerLowest = Color.White, surfaceContainerLow = raised(1), surfaceContainer = raised(2),
            surfaceContainerHigh = raised(3), surfaceContainerHighest = raised(4),
            outline = Outline, outlineVariant = OutlineVariant,
        )
    }
}

/** The theme of a yorisoi app: the green, dark when [dark] (usually isSystemInDarkTheme()). */
@Composable
fun YorisoiTheme(dark: Boolean, content: @Composable () -> Unit) {
    SystemBarIcons(onDark = dark)
    MaterialTheme(colorScheme = yorisoiColorScheme(dark), content = content)
}
