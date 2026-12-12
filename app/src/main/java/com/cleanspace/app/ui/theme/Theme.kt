package com.cleanspace.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Immutable
data class CleanSpaceExtendedColors(
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val purple: Color,
    val purpleContainer: Color,
    val blue: Color,
    val blueContainer: Color,
    val cyan: Color,
    val cyanContainer: Color,
    val teal: Color,
    val tealContainer: Color,
    val slate: Color,
    val slateContainer: Color,
    val cardBorder: Color
)

private val LightExtended = CleanSpaceExtendedColors(
    success = Color(0xFF0F8A62),
    successContainer = Color(0xFFDFF6EC),
    warning = Color(0xFFD97706),
    warningContainer = Color(0xFFFEF3C7),
    danger = Color(0xFFDC2626),
    dangerContainer = Color(0xFFFEE2E2),
    purple = Color(0xFF7C3AED),
    purpleContainer = Color(0xFFEDE9FE),
    blue = Color(0xFF2563EB),
    blueContainer = Color(0xFFDBEAFE),
    cyan = Color(0xFF0891B2),
    cyanContainer = Color(0xFFCFFAFE),
    teal = Color(0xFF0D9488),
    tealContainer = Color(0xFFCCFBF1),
    slate = Color(0xFF475569),
    slateContainer = Color(0xFFE2E8F0),
    cardBorder = Color(0xFFE2E8EC)
)

private val DarkExtended = CleanSpaceExtendedColors(
    success = Color(0xFF34D399),
    successContainer = Color(0xFF0E2F25),
    warning = Color(0xFFFBBF24),
    warningContainer = Color(0xFF33260C),
    danger = Color(0xFFFB7185),
    dangerContainer = Color(0xFF3A151E),
    purple = Color(0xFFA78BFA),
    purpleContainer = Color(0xFF241B3E),
    blue = Color(0xFF60A5FA),
    blueContainer = Color(0xFF132540),
    cyan = Color(0xFF22D3EE),
    cyanContainer = Color(0xFF0E2B35),
    teal = Color(0xFF2DD4BF),
    tealContainer = Color(0xFF0E2E2B),
    slate = Color(0xFF94A3B8),
    slateContainer = Color(0xFF1E293B),
    cardBorder = Color(0xFF22302C)
)

val LocalCleanSpaceColors = staticCompositionLocalOf { LightExtended }

private val LightColors = lightColorScheme(
    primary = Color(0xFF0D7A5F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD2F4E7),
    onPrimaryContainer = Color(0xFF05291F),
    secondary = Color(0xFF3A5C52),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCEEE7),
    onSecondaryContainer = Color(0xFF102A22),
    tertiary = Color(0xFF2E5E7E),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD6EBF9),
    onTertiaryContainer = Color(0xFF0B2538),
    background = Color(0xFFF3F6F5),
    onBackground = Color(0xFF0F171A),
    surface = Color(0xFFF3F6F5),
    onSurface = Color(0xFF0F171A),
    surfaceVariant = Color(0xFFE4ECE9),
    onSurfaceVariant = Color(0xFF4B5C57),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFF8FAFA),
    surfaceContainerHigh = Color(0xFFEDF2F0),
    surfaceContainerHighest = Color(0xFFE3EBE8),
    outline = Color(0xFF9FB0AA),
    outlineVariant = Color(0xFFDCE5E2),
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF34D399),
    onPrimary = Color(0xFF03291E),
    primaryContainer = Color(0xFF0F3D30),
    onPrimaryContainer = Color(0xFFB7F7DF),
    secondary = Color(0xFF9AC2B5),
    onSecondary = Color(0xFF132D25),
    secondaryContainer = Color(0xFF1C352E),
    onSecondaryContainer = Color(0xFFD2ECE3),
    tertiary = Color(0xFF7DD3FC),
    onTertiary = Color(0xFF082738),
    tertiaryContainer = Color(0xFF13364B),
    onTertiaryContainer = Color(0xFFCDEEFF),
    background = Color(0xFF0B1110),
    onBackground = Color(0xFFEDF4F1),
    surface = Color(0xFF0B1110),
    onSurface = Color(0xFFEDF4F1),
    surfaceVariant = Color(0xFF1A2522),
    onSurfaceVariant = Color(0xFF97ACA5),
    surfaceContainerLowest = Color(0xFF090E0D),
    surfaceContainerLow = Color(0xFF121B19),
    surfaceContainer = Color(0xFF16211F),
    surfaceContainerHigh = Color(0xFF1C2A27),
    surfaceContainerHighest = Color(0xFF23332F),
    outline = Color(0xFF4E635D),
    outlineVariant = Color(0xFF243430),
    error = Color(0xFFFB7185),
    onError = Color(0xFF3B0912),
    errorContainer = Color(0xFF441621),
    onErrorContainer = Color(0xFFFFD6DC)
)

private val CleanSpaceTypography = Typography(
    headlineLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.3).sp
    ),
    headlineSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

object CleanSpaceTheme {
    val extended: CleanSpaceExtendedColors
        @Composable get() = LocalCleanSpaceColors.current
}

@Composable
fun CleanSpaceTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val extended = if (darkTheme) DarkExtended else LightExtended
    CompositionLocalProvider(LocalCleanSpaceColors provides extended) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = CleanSpaceTypography,
            content = content
        )
    }
}
