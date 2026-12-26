package io.github.duwenji.yorisoi.kit.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/**
 * The clock, the battery and the navigation bar in light icons when the page under them is dark ([onDark]), else in
 * dark ones. enableEdgeToEdge() follows the device's setting only, while a page can be dark on a light device (the
 * night's mood, the riding screen). Leaving the composition puts back what was there.
 */
@Composable
fun SystemBarIcons(onDark: Boolean) {
    val view = LocalView.current
    val window = LocalContext.current.activity()?.window ?: return
    DisposableEffect(window, view, onDark) {
        val bars = WindowCompat.getInsetsController(window, view)
        val status = bars.isAppearanceLightStatusBars
        val navigation = bars.isAppearanceLightNavigationBars
        bars.isAppearanceLightStatusBars = !onDark
        bars.isAppearanceLightNavigationBars = !onDark
        onDispose {
            bars.isAppearanceLightStatusBars = status
            bars.isAppearanceLightNavigationBars = navigation
        }
    }
}

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}
