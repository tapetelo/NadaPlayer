package com.tapetelo.nada.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// ---------------------------------------------------------------------------
// Warm retro vinyl palette (app default).
// Deep warm brown / charcoal background, dark-brown surfaces, cream text,
// amber + burnt-orange + gold accents. No cold neon.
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

private val NadaWarmScheme = darkColorScheme(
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
    outline = NadaOutline,
    error = Color(0xFFFFB59D),
    onError = Color(0xFF4A1200)
)

// Retro display type: serif for titles/headers, clean sans for body text.
private val NadaTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 40.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 27.sp,
        lineHeight = 33.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Serif,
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
 * NadaPlayer theme: warm retro vinyl by default.
 *
 * The warm brown/amber scheme above is always used as the app default so
 * the retro identity is never overridden by Material You dynamic color.
 */
@Composable
fun NadaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NadaWarmScheme,
        typography = NadaTypography,
        content = content
    )
}
