package com.netagent.ai.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection

/**
 * NetAgent Design System v3.0 — "Aurora Ops". See design.md (the design
 * identity contract). Two modes: Midnight Aurora (dark, brand default) and
 * Daylight Aurora (light). All tokens below are the ONLY colors allowed.
 */

// ---------------- Midnight Aurora (dark) ----------------
private val DarkScheme = darkColorScheme(
    primary = Color(0xFF2CE0C2),
    onPrimary = Color(0xFF00201A),
    primaryContainer = Color(0xFF0A4A3E),
    onPrimaryContainer = Color(0xFF8CF7E3),
    secondary = Color(0xFF4FC6FF),
    onSecondary = Color(0xFF002E45),
    secondaryContainer = Color(0xFF0D3B5C),
    onSecondaryContainer = Color(0xFFB2E2FF),
    tertiary = Color(0xFFFFC940),
    onTertiary = Color(0xFF3B2C00),
    tertiaryContainer = Color(0xFF5C430E),
    onTertiaryContainer = Color(0xFFFFE8A8),
    error = Color(0xFFFF7B8F),
    onError = Color(0xFF490012),
    errorContainer = Color(0xFF5D1B2A),
    onErrorContainer = Color(0xFFFFD3DA),
    background = Color(0xFF060A14),
    onBackground = Color(0xFFE7EEF9),
    surface = Color(0xFF0D1626),
    onSurface = Color(0xFFE7EEF9),
    surfaceVariant = Color(0xFF142036),
    onSurfaceVariant = Color(0xFF93A7C7),
    surfaceTint = Color(0xFF2CE0C2),
    inverseSurface = Color(0xFFE7EEF9),
    inverseOnSurface = Color(0xFF0D1626),
    outline = Color(0xFF26385C),
    outlineVariant = Color(0xFF1A2740)
)

// ---------------- Daylight Aurora (light) ----------------
private val LightScheme = lightColorScheme(
    primary = Color(0xFF0A8F80),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFC0F4EA),
    onPrimaryContainer = Color(0xFF003B34),
    secondary = Color(0xFF0A6FA8),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD4EAFA),
    onSecondaryContainer = Color(0xFF083247),
    tertiary = Color(0xFFA66A00),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFE9B8),
    onTertiaryContainer = Color(0xFF3B2C00),
    error = Color(0xFFC01E48),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFD9DE),
    onErrorContainer = Color(0xFF44070F),
    background = Color(0xFFF2F5FA),
    onBackground = Color(0xFF101B30),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF101B30),
    surfaceVariant = Color(0xFFE7EDF6),
    onSurfaceVariant = Color(0xFF56688A),
    outline = Color(0xFFA8B6CE),
    outlineVariant = Color(0xFFDCE4F0)
)

/**
 * Semantic accents shared with the component layer. Provided through
 * [LocalAccents] so both modes stay consistent — chips, code blocks,
 * gradients and the timeline all read from here.
 */
data class AccentPalette(
    val success: Color,
    val warn: Color,
    val info: Color,
    val error: Color,
    val neutral: Color,
    val brandBrush: Brush,          // primary CTA gradient
    val brandBrushSoft: Brush,      // hero / header surfaces
    val codeBg: Color,              // code editor background
    val codeBorder: Color,
    val timelineLine: Color,
    val onBrand: Color
)

private val DarkAccents = AccentPalette(
    success = Color(0xFF34E89A),
    warn = Color(0xFFFFC940),
    info = Color(0xFF4FC6FF),
    error = Color(0xFFFF7B8F),
    neutral = Color(0xFF93A7C7),
    brandBrush = Brush.horizontalGradient(listOf(Color(0xFF2CE0C2), Color(0xFF4FC6FF))),
    brandBrushSoft = Brush.linearGradient(listOf(Color(0xFF0A2E3D), Color(0xFF0D1626))),
    codeBg = Color(0xFF080E1B),
    codeBorder = Color(0xFF1B2B47),
    timelineLine = Color(0xFF223759),
    onBrand = Color(0xFF03211C)
)

private val LightAccents = AccentPalette(
    success = Color(0xFF059669),
    warn = Color(0xFFA66A00),
    info = Color(0xFF0A6FA8),
    error = Color(0xFFC01E48),
    neutral = Color(0xFF56688A),
    brandBrush = Brush.horizontalGradient(listOf(Color(0xFF0A8F80), Color(0xFF0A6FA8))),
    brandBrushSoft = Brush.linearGradient(listOf(Color(0xFFE3F6F3), Color(0xFFF2F5FA))),
    codeBg = Color(0xFFF4F7FC),
    codeBorder = Color(0xFFDCE4F0),
    timelineLine = Color(0xFFC9D6E8),
    onBrand = Color(0xFFFFFFFF)
)

val LocalAccents = staticCompositionLocalOf { DarkAccents }

/**
 * NetAgent theme. Arabic-first: layout direction pinned to RTL; code blocks
 * opt back into LTR locally. The window background is synced to the active
 * scheme so light/dark switching never flashes.
 */
@Composable
fun NetAgentTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val scheme = if (darkTheme) DarkScheme else LightScheme
    val accents = if (darkTheme) DarkAccents else LightAccents
    val view = LocalView.current
    MaterialTheme(
        colorScheme = scheme,
        content = {
            CompositionLocalProvider(
                LocalLayoutDirection provides LayoutDirection.Rtl,
                LocalAccents provides accents
            ) {
                if (!view.isInEditMode) {
                    SideEffect {
                        (view.context as? Activity)?.window?.setBackgroundDrawable(
                            android.graphics.drawable.ColorDrawable(scheme.background.toArgb())
                        )
                    }
                }
                content()
            }
        }
    )
}
