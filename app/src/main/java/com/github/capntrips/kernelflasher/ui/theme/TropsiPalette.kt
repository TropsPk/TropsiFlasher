package com.github.capntrips.kernelflasher.ui.theme

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.github.capntrips.kernelflasher.AppSettings

/** Stable ids; [key] is what gets saved in settings. */
enum class ThemeId(val key: String) {
    TROPSI_RED("tropsi_red"),
    NEON_BLUE("neon_blue"),
    AMOLED_PURE("amoled_pure"),
    MATERIAL_YOU("material_you"),
    VIOLET("violet"),
    EMERALD("emerald"),
    LIGHT("light");

    companion object {
        fun from(key: String?): ThemeId = entries.firstOrNull { it.key == key } ?: TROPSI_RED
    }
}

/**
 * Every colour the app draws with comes from here, so a theme is just one palette.
 * "bright" is the primary accent, "core" the stronger tone used for glows and gradients,
 * "neon" the secondary accent (the blue rim light of the Tropsi logo in the default theme).
 */
@Immutable
data class TropsiPalette(
    val id: ThemeId,
    val bright: Color,
    val core: Color,
    val deep: Color,
    val soft: Color,
    val outline: Color,
    val forge: Color,
    val hot: Color,
    val neon: Color,
    val neonDeep: Color,
    val neonSoft: Color,
    val onBright: Color,
    val onNeon: Color,
    val void: Color = Void,
    val panel: Color = Panel,
    val panelHigh: Color = PanelHigh,
    val panelHighest: Color = PanelHighest,
    val hairline: Color = Hairline,
    /** Text on the background, and secondary text. */
    val onVoid: Color = Chrome,
    val muted: Color = Smoke,
    /** Surface just above the background (surfaceContainerLow). */
    val lowPanel: Color = Color(0xFF0A0A10),
    /** False only for the white theme: it uses a light colour scheme and dark system bar icons. */
    val isDark: Boolean = true,
    /** Log and status colours; the white theme uses darker tones so they stay readable on white. */
    val logSuccess: Color = LogSuccess,
    val logWarning: Color = LogWarning,
    val logError: Color = LogError,
    /** Flat themes (AMOLED Pure) switch off glow and the gradient rim light. */
    val flat: Boolean = false,
    /** Set for Material You: the wallpaper-derived scheme is used as is. */
    val dynamicScheme: ColorScheme? = null
) {
    private fun darkScheme(): ColorScheme = darkColorScheme(
        primary = bright,
        onPrimary = onBright,
        primaryContainer = deep,
        onPrimaryContainer = soft,
        inversePrimary = core,
        secondary = neon,
        onSecondary = onNeon,
        secondaryContainer = neonDeep,
        onSecondaryContainer = neonSoft,
        tertiary = onVoid,
        onTertiary = void,
        tertiaryContainer = panelHighest,
        onTertiaryContainer = onVoid,
        background = void,
        onBackground = onVoid,
        surface = void,
        onSurface = onVoid,
        surfaceVariant = panelHigh,
        onSurfaceVariant = muted,
        surfaceTint = Color.Transparent,
        inverseSurface = onVoid,
        inverseOnSurface = void,
        error = Color(0xFFFF8A80),
        onError = Color(0xFF3B0A06),
        errorContainer = Color(0xFF5C1410),
        onErrorContainer = Color(0xFFFFDAD6),
        outline = outline,
        outlineVariant = hairline,
        scrim = void,
        surfaceBright = panelHighest,
        surfaceDim = void,
        surfaceContainerLowest = void,
        surfaceContainerLow = if (flat) panel else lowPanel,
        surfaceContainer = panel,
        surfaceContainerHigh = panelHigh,
        surfaceContainerHighest = panelHighest
    )

    private fun lightScheme(): ColorScheme = lightColorScheme(
        primary = bright,
        onPrimary = onBright,
        primaryContainer = deep,
        onPrimaryContainer = soft,
        inversePrimary = hot,
        secondary = neon,
        onSecondary = onNeon,
        secondaryContainer = neonDeep,
        onSecondaryContainer = neonSoft,
        tertiary = onVoid,
        onTertiary = void,
        tertiaryContainer = panelHighest,
        onTertiaryContainer = onVoid,
        background = void,
        onBackground = onVoid,
        surface = void,
        onSurface = onVoid,
        surfaceVariant = panelHigh,
        onSurfaceVariant = muted,
        surfaceTint = Color.Transparent,
        inverseSurface = onVoid,
        inverseOnSurface = void,
        error = Color(0xFFB3261E),
        onError = Color.White,
        errorContainer = Color(0xFFF9DEDC),
        onErrorContainer = Color(0xFF410E0B),
        outline = outline,
        outlineVariant = hairline,
        scrim = Color.Black,
        surfaceBright = void,
        surfaceDim = panelHigh,
        surfaceContainerLowest = void,
        surfaceContainerLow = lowPanel,
        surfaceContainer = panel,
        surfaceContainerHigh = panelHigh,
        surfaceContainerHighest = panelHighest
    )

    fun toColorScheme(): ColorScheme = dynamicScheme ?: if (isDark) darkScheme() else lightScheme()
}

val TropsiRedPalette = TropsiPalette(
    id = ThemeId.TROPSI_RED,
    bright = RedBright, core = RedCore, deep = RedDeep, soft = RedSoft, outline = RedOutline,
    forge = Color(0xFF9E0A14), hot = Color(0xFFFF6A5C),
    neon = Neon, neonDeep = NeonDeep, neonSoft = NeonSoft,
    onBright = Color(0xFF230003), onNeon = Color(0xFF00131F)
)

val NeonBluePalette = TropsiPalette(
    id = ThemeId.NEON_BLUE,
    bright = Color(0xFF33B8FF), core = Color(0xFF0A8FE0), deep = Color(0xFF00304D),
    soft = Color(0xFFCDE9FF), outline = Color(0xFF1B4A66),
    forge = Color(0xFF005A99), hot = Color(0xFF7FD6FF),
    neon = RedBright, neonDeep = RedDeep, neonSoft = RedSoft,
    onBright = Color(0xFF00131F), onNeon = Color(0xFF230003)
)

val VioletPalette = TropsiPalette(
    id = ThemeId.VIOLET,
    bright = Color(0xFFB388FF), core = Color(0xFF7C4DFF), deep = Color(0xFF2E1A5E),
    soft = Color(0xFFEADDFF), outline = Color(0xFF3F2F6B),
    forge = Color(0xFF4A1FB8), hot = Color(0xFFD0BCFF),
    neon = Color(0xFF40E0D0), neonDeep = Color(0xFF00403A), neonSoft = Color(0xFFC8FFF6),
    onBright = Color(0xFF1E0A47), onNeon = Color(0xFF00201C)
)

val EmeraldPalette = TropsiPalette(
    id = ThemeId.EMERALD,
    bright = Color(0xFF3DDC84), core = Color(0xFF00A85A), deep = Color(0xFF0B4A2B),
    soft = Color(0xFFC8FFDF), outline = Color(0xFF1E5A3C),
    forge = Color(0xFF007A3F), hot = Color(0xFF9AF0C1),
    neon = Color(0xFFFFB300), neonDeep = Color(0xFF4D3600), neonSoft = Color(0xFFFFE9B0),
    onBright = Color(0xFF00210F), onNeon = Color(0xFF261A00)
)

val AmoledPurePalette = TropsiRedPalette.copy(
    id = ThemeId.AMOLED_PURE,
    void = Color(0xFF000000),
    panel = Color(0xFF060608),
    panelHigh = Color(0xFF0C0C10),
    panelHighest = Color(0xFF121218),
    hairline = Color(0xFF22222B),
    flat = true
)

/**
 * The white theme: white background, dark text, the same red/blue accents in darker tones that keep
 * their contrast on white. It is flat (no glow, no gradient rim light), like AMOLED Pure.
 */
val LightPalette = TropsiPalette(
    id = ThemeId.LIGHT,
    bright = Color(0xFFC8101A), core = Color(0xFFE00000), deep = Color(0xFFFFDAD9),
    soft = Color(0xFF410004), outline = Color(0xFFD9B3B6),
    forge = Color(0xFFA30D15), hot = Color(0xFFE5484D),
    neon = Color(0xFF0069B4), neonDeep = Color(0xFFD2E8FF), neonSoft = Color(0xFF001D33),
    onBright = Color.White, onNeon = Color.White,
    void = Color(0xFFFFFFFF), panel = Color(0xFFF5F5F8),
    panelHigh = Color(0xFFEDEDF2), panelHighest = Color(0xFFE4E4EB),
    hairline = Color(0xFFD4D4DE),
    onVoid = Color(0xFF14141C), muted = Color(0xFF5A5A6E), lowPanel = Color(0xFFFAFAFC),
    isDark = false,
    logSuccess = Color(0xFF1B7F3B), logWarning = Color(0xFF9A5B00), logError = Color(0xFFC62828),
    flat = true
)

/** Material You needs Android 12+; older versions fall back to the default red theme. */
val isMaterialYouSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** Static presets shown in the picker, in display order. */
val ThemePresets: List<TropsiPalette> = listOf(
    TropsiRedPalette, NeonBluePalette, AmoledPurePalette, VioletPalette, EmeraldPalette, LightPalette
)

@Composable
fun resolvePalette(id: ThemeId): TropsiPalette {
    val context = LocalContext.current
    return when (id) {
        ThemeId.TROPSI_RED -> TropsiRedPalette
        ThemeId.NEON_BLUE -> NeonBluePalette
        ThemeId.AMOLED_PURE -> AmoledPurePalette
        ThemeId.VIOLET -> VioletPalette
        ThemeId.EMERALD -> EmeraldPalette
        ThemeId.LIGHT -> LightPalette
        ThemeId.MATERIAL_YOU ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val scheme = dynamicDarkColorScheme(context)
                TropsiRedPalette.copy(
                    id = ThemeId.MATERIAL_YOU,
                    bright = scheme.primary, core = scheme.primary, deep = scheme.primaryContainer,
                    soft = scheme.onPrimaryContainer, outline = scheme.outline,
                    forge = scheme.primaryContainer, hot = scheme.primary,
                    neon = scheme.tertiary, neonDeep = scheme.tertiaryContainer,
                    neonSoft = scheme.onTertiaryContainer,
                    onBright = scheme.onPrimary, onNeon = scheme.onTertiary,
                    void = scheme.background, panel = scheme.surfaceContainer,
                    panelHigh = scheme.surfaceContainerHigh,
                    panelHighest = scheme.surfaceContainerHighest,
                    hairline = scheme.outlineVariant,
                    onVoid = scheme.onBackground, muted = scheme.onSurfaceVariant,
                    lowPanel = scheme.surfaceContainerLow,
                    dynamicScheme = scheme
                )
            } else TropsiRedPalette
    }
}

val LocalTropsiPalette = staticCompositionLocalOf { TropsiRedPalette }

/** Shorthand for the active palette inside composables. */
val palette: TropsiPalette
    @Composable get() = LocalTropsiPalette.current

/** Glow is on when the user wants it and the theme is not a flat one. */
val glowEnabled: Boolean
    @Composable get() = AppSettings.glow && !LocalTropsiPalette.current.flat

/**
 * Thin accent-to-accent rim light, like the edges of the logo.
 * Falls back to a flat hairline when the rim is off or the theme is flat.
 */
val RimBorder: BorderStroke
    @Composable get() {
        val p = LocalTropsiPalette.current
        return if (AppSettings.rimBorder && !p.flat) {
            BorderStroke(
                1.dp,
                Brush.horizontalGradient(
                    listOf(
                        p.neon.copy(alpha = 0.55f),
                        p.hairline,
                        p.bright.copy(alpha = 0.60f)
                    )
                )
            )
        } else {
            BorderStroke(1.dp, p.hairline)
        }
    }
