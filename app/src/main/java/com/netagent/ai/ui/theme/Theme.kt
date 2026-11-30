package com.netagent.ai.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

// Midnight Agent palette — dark-first, teal primary, amber accents.
private val Teal = Color(0xFF2DD4BF)
private val TealDim = Color(0xFF14B8A6)
private val Sky = Color(0xFF38BDF8)
private val Amber = Color(0xFFFBBF24)
private val Rose = Color(0xFFFB7185)
private val BgDark = Color(0xFF0B1220)
private val SurfaceDark = Color(0xFF111A2C)
private val SurfaceDarkHigh = Color(0xFF18243A)
private val TextDark = Color(0xFFE6EDF7)
private val TextDimDark = Color(0xFF8CA3C3)
private val BgLight = Color(0xFFF3F6FB)
private val SurfaceLight = Color(0xFFFFFFFF)
private val TextLight = Color(0xFF12203A)
private val TextDimLight = Color(0xFF5B6B85)

private val DarkScheme = darkColorScheme(
    primary = Teal,
    onPrimary = Color(0xFF03231F),
    primaryContainer = Color(0xFF0E4A43),
    onPrimaryContainer = Teal,
    secondary = Sky,
    onSecondary = Color(0xFF06263A),
    secondaryContainer = Color(0xFF123A55),
    onSecondaryContainer = Sky,
    tertiary = Amber,
    onTertiary = Color(0xFF3A2A00),
    tertiaryContainer = Color(0xFF4A3A10),
    onTertiaryContainer = Amber,
    error = Rose,
    onError = Color(0xFF450A12),
    background = BgDark,
    onBackground = TextDark,
    surface = SurfaceDark,
    onSurface = TextDark,
    surfaceVariant = SurfaceDarkHigh,
    onSurfaceVariant = TextDimDark,
    outline = Color(0xFF33415C),
    outlineVariant = Color(0xFF223049)
)

private val LightScheme = lightColorScheme(
    primary = TealDim,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB2F1E8),
    onPrimaryContainer = Color(0xFF003731),
    secondary = Color(0xFF0284C7),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD3EBFA),
    onSecondaryContainer = Color(0xFF0A3B5C),
    tertiary = Color(0xFFB45309),
    onTertiary = Color.White,
    error = Color(0xFFBE123C),
    background = BgLight,
    onBackground = TextLight,
    surface = SurfaceLight,
    onSurface = TextLight,
    surfaceVariant = Color(0xFFE4EAF3),
    onSurfaceVariant = TextDimLight,
    outline = Color(0xFF9AA8BF),
    outlineVariant = Color(0xFFD5DDE9)
)

/**
 * NetAgent theme. The UI is Arabic-first, so the layout direction is pinned
 * to RTL for a consistent experience; code blocks opt back into LTR locally.
 */
@Composable
fun NetAgentTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkScheme else LightScheme,
        content = {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                content()
            }
        }
    )
}
