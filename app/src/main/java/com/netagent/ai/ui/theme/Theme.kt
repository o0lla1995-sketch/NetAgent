package com.netagent.ai.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection

/**
 * NetAgent Design System — see design.md (the design identity contract).
 * Two modes: "Midnight Signal" (dark, brand default) and "Daylight Ops" (light).
 * All tokens below are the ONLY colors allowed anywhere in the app.
 */

// ---------------- Midnight Signal (dark) ----------------
private val DarkScheme = darkColorScheme(
    primary = Color(0xFF2DD4BF),
    onPrimary = Color(0xFF03231F),
    primaryContainer = Color(0xFF0E4A43),
    onPrimaryContainer = Color(0xFF2DD4BF),
    secondary = Color(0xFF38BDF8),
    onSecondary = Color(0xFF06263A),
    secondaryContainer = Color(0xFF123A55),
    onSecondaryContainer = Color(0xFF38BDF8),
    tertiary = Color(0xFFFBBF24),
    onTertiary = Color(0xFF3A2A00),
    tertiaryContainer = Color(0xFF4A3A10),
    onTertiaryContainer = Color(0xFFFBBF24),
    error = Color(0xFFFB7185),
    onError = Color(0xFF450A12),
    background = Color(0xFF0B1220),
    onBackground = Color(0xFFE8EEF8),
    surface = Color(0xFF111A2C),
    onSurface = Color(0xFFE8EEF8),
    surfaceVariant = Color(0xFF18243A),
    onSurfaceVariant = Color(0xFF8CA3C3),
    outline = Color(0xFF33415C),
    outlineVariant = Color(0xFF223049)
)

// ---------------- Daylight Ops (light) ----------------
private val LightScheme = lightColorScheme(
    primary = Color(0xFF0D9488),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFB7F1E9),
    onPrimaryContainer = Color(0xFF003731),
    secondary = Color(0xFF0369A1),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD6ECFA),
    onSecondaryContainer = Color(0xFF0A3B5C),
    tertiary = Color(0xFFB45309),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFDE8C8),
    onTertiaryContainer = Color(0xFF5A3E00),
    error = Color(0xFFBE123C),
    onError = Color(0xFFFFFFFF),
    background = Color(0xFFF2F5FA),
    onBackground = Color(0xFF101B30),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF101B30),
    surfaceVariant = Color(0xFFE7ECF4),
    onSurfaceVariant = Color(0xFF5B6B85),
    outline = Color(0xFF9AA8BF),
    outlineVariant = Color(0xFFDCE4F0)
)

/** Semantic status colors shared by both modes (chips, badges, checks). */
object NetAgentColors {
    val SuccessDark = Color(0xFF34D399)
    val SuccessLight = Color(0xFF059669)
}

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
    val view = LocalView.current
    MaterialTheme(
        colorScheme = scheme,
        content = {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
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
