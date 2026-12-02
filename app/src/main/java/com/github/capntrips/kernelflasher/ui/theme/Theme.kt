package com.github.capntrips.kernelflasher.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.drawable.ColorDrawable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.github.capntrips.kernelflasher.AppSettings

private val TropsiShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

/** Corner shape for buttons. */
val TropsiShape = RoundedCornerShape(14.dp)

/** Corner shape for cards. */
val TropsiCardShape = RoundedCornerShape(18.dp)

/**
 * The look comes from the theme the user picked in Settings ([AppSettings.themeId]); every call
 * site picks it up without any parameters. All themes are dark except the white one, which also
 * switches the status and navigation bar icons and the window background to match.
 * The parameters are kept so existing callers keep compiling.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun KernelFlasherTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    AppSettings.ensureInit(LocalContext.current)
    val tropsi = resolvePalette(AppSettings.themeId)
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            // Light bars need dark icons and the other way round.
            controller.isAppearanceLightStatusBars = !tropsi.isDark
            controller.isAppearanceLightNavigationBars = !tropsi.isDark
            // Shows behind transitions and overscroll, so it must match the theme's background.
            window.setBackgroundDrawable(ColorDrawable(tropsi.void.toArgb()))
        }
    }
    CompositionLocalProvider(LocalTropsiPalette provides tropsi) {
        MaterialTheme(
            colorScheme = tropsi.toColorScheme(),
            typography = Typography,
            shapes = TropsiShapes,
            content = content
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
