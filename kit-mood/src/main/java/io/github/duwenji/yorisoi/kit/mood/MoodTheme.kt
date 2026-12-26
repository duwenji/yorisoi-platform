package io.github.duwenji.yorisoi.kit.mood

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import io.github.duwenji.yorisoi.kit.ui.SystemBarIcons
import io.github.duwenji.yorisoi.kit.ui.yorisoiColorScheme

/**
 * The app theme under [mood]: the yorisoi green (kit-ui) whatever the hour or the weather, so what is pressed always
 * looks the same, and dark at night on a light device too. The mood's own colors are in the picture over the
 * companion's card ([MoodSceneHeader]). Colors fade over a few seconds.
 */
@Composable
fun MoodTheme(mood: Mood?, systemDark: Boolean, content: @Composable () -> Unit) {
    val dark = systemDark || mood?.time?.isDark == true
    SystemBarIcons(onDark = dark)
    MaterialTheme(colorScheme = yorisoiColorScheme(dark).animated(), content = content)
}

@Composable
private fun ColorScheme.animated(): ColorScheme {
    @Composable
    fun Color.fade(): Color = animateColorAsState(this, tween(FADE_MS), label = "mood").value

    return copy(
        primary = primary.fade(),
        onPrimary = onPrimary.fade(),
        primaryContainer = primaryContainer.fade(),
        onPrimaryContainer = onPrimaryContainer.fade(),
        secondary = secondary.fade(),
        secondaryContainer = secondaryContainer.fade(),
        onSecondaryContainer = onSecondaryContainer.fade(),
        background = background.fade(),
        onBackground = onBackground.fade(),
        surface = surface.fade(),
        onSurface = onSurface.fade(),
        surfaceContainerLow = surfaceContainerLow.fade(),
        surfaceContainer = surfaceContainer.fade(),
        surfaceContainerHigh = surfaceContainerHigh.fade(),
        surfaceContainerHighest = surfaceContainerHighest.fade(),
        surfaceContainerLowest = surfaceContainerLowest.fade(),
        surfaceVariant = surfaceVariant.fade(),
        outline = outline.fade(),
        outlineVariant = outlineVariant.fade(),
        onSurfaceVariant = onSurfaceVariant.fade(),
    )
}

private const val FADE_MS = 2_000
