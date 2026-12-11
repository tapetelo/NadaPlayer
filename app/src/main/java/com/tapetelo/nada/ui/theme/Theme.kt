package com.tapetelo.nada.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// ---------------------------------------------------------------------------
// Nada Player palettes.
//
// Dark (default): warm retro vinyl — deep warm brown background, dark-brown
// surfaces, cream text, amber + burnt-orange + gold accents.
//
// Light: warm cream retro — cream background (#FAF3E7), warm-white
// cards, dark-brown text, amber + burnt-orange accents. The vinyl
// record itself stays a black disc in both themes.
//
// Both schemes define the full surface-container scale explicitly.
// Without it, Material 3 falls back to the baseline (lavender-tinted)
// container colors, which showed up as a purple dropdown menu.
// ---------------------------------------------------------------------------

val NadaBackground = Color(0xFF17100B)
val NadaBackgroundDeep = Color(0xFF1E140D)
val NadaSurface = Color(0xFF2A1D13)
val NadaSurfaceVariant = Color(0xFF3A2A1B)
val NadaCream = Color(0xFFF5E9D3)
val NadaCreamMuted = Color(0xFFD8C6A5)
val NadaAmber = Color(0xFFE8A33D)
val NadaBurntOrange = Color(0xFFD96C33)
val NadaGold = Color(0xFFC9A227)
val NadaOnAmber = Color(0xFF2A1602)
val NadaOutline = Color(0xFF5C4630)

private val NadaDarkScheme = darkColorScheme(
    primary = NadaAmber,
    onPrimary = NadaOnAmber,
    primaryContainer = Color(0xFF5A3A12),
    onPrimaryContainer = Color(0xFFFFE3B3),
    secondary = NadaBurntOrange,
    onSecondary = Color(0xFF2A1002),
    secondaryContainer = Color(0xFF5A2B12),
    onSecondaryContainer = Color(0xFFFFD9C4),
    tertiary = NadaGold,
    onTertiary = Color(0xFF2A1E02),
    tertiaryContainer = Color(0xFF4A3A0E),
    onTertiaryContainer = Color(0xFFF3E2A8),
    background = NadaBackground,
    onBackground = NadaCream,
    surface = NadaSurface,
    onSurface = NadaCream,
    surfaceVariant = NadaSurfaceVariant,
    onSurfaceVariant = NadaCreamMuted,
    surfaceTint = NadaAmber,
    inverseSurface = NadaCream,
    inverseOnSurface = NadaSurface,
    inversePrimary = Color(0xFF9C5F00),
    outline = NadaOutline,
    outlineVariant = Color(0xFF4A3826),
    scrim = Color(0xFF000000),
    surfaceDim = NadaBackground,
    surfaceBright = Color(0xFF453322),
    surfaceContainerLowest = Color(0xFF120B06),
    surfaceContainerLow = NadaBackgroundDeep,
    surfaceContainer = NadaSurface,
    surfaceContainerHigh = Color(0xFF36271A),
    surfaceContainerHighest = Color(0xFF43301F),
    error = Color(0xFFFFB59D),
    onError = Color(0xFF4A1200)
)

private val NadaLightScheme = lightColorScheme(
    primary = Color(0xFF9C5F00),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFE3B3),
    onPrimaryContainer = Color(0xFF4A2E00),
    secondary = Color(0xFFB04E1F),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFDCC8),
    onSecondaryContainer = Color(0xFF4A1E05),
    tertiary = Color(0xFF7A5C00),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF3E2A8),
    onTertiaryContainer = Color(0xFF33260A),
    background = Color(0xFFFAF3E7),
    onBackground = Color(0xFF2E2118),
    surface = Color(0xFFFFF9EF),
    onSurface = Color(0xFF2E2118),
    surfaceVariant = Color(0xFFF3E7D3),
    onSurfaceVariant = Color(0xFF6B5744),
    surfaceTint = Color(0xFF9C5F00),
    inverseSurface = Color(0xFF2E2118),
    inverseOnSurface = Color(0xFFFAF3E7),
    inversePrimary = NadaAmber,
    outline = Color(0xFFB89B78),
    outlineVariant = Color(0xFFE3D2B4),
    scrim = Color(0xFF2E2118),
    surfaceDim = Color(0xFFEFE0C8),
    surfaceBright = Color(0xFFFFFDF7),
    surfaceContainerLowest = Color(0xFFFFFDF7),
    surfaceContainerLow = Color(0xFFFBF4E6),
    surfaceContainer = Color(0xFFF7EBD7),
    surfaceContainerHigh = Color(0xFFF1E2C8),
    surfaceContainerHighest = Color(0xFFEAD9BC),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B)
)

// Typography uses the device system font everywhere (FontFamily.Default),
// as requested — no custom or serif display fonts.
private val NadaTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 40.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 27.sp,
        lineHeight = 33.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 19.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 23.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 19.sp
    )
)

/**
 * Nada Player theme.
 *
 * [darkTheme] selects the warm retro dark scheme (default) or the warm
 * cream retro light scheme. The caller resolves the user's Theme setting
 * (Dark / Light / System) into this boolean.
 */
@Composable
fun NadaTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) NadaDarkScheme else NadaLightScheme,
        typography = NadaTypography,
        content = content
    )
}
