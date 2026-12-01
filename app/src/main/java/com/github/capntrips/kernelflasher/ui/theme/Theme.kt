package com.github.capntrips.kernelflasher.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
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
 * The app is always dark. The look comes from the theme the user picked in Settings
 * ([AppSettings.themeId]); every call site picks it up without any parameters.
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
    CompositionLocalProvider(LocalTropsiPalette provides tropsi) {
        MaterialTheme(
            colorScheme = tropsi.toColorScheme(),
            typography = Typography,
            shapes = TropsiShapes,
            content = content
        )
    }
}
