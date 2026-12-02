package com.personal.storagecleaner.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Linear × Nothing OS × Apple Photos Obsidian-Mint palette tuned for Galaxy S23 AMOLED.
 */
object CleanSpaceColors {
    val ObsidianBg = Color(0xFF0A0D0C)
    val SurfaceCard = Color(0xFF131816)
    val SurfaceElevated = Color(0xFF1A201E)
    val Hairline = Color(0xFF202724)
    val Mint = Color(0xFF8DF0C1)
    val MintDeep = Color(0xFF47B882)
    val OnMint = Color(0xFF07140F)
    val TextPrimary = Color(0xFFF3F6F4)
    val TextSecondary = Color(0xFF8D9893)
    val BarUsed = Color(0xFF9EA8A4)
    val BarTrack = Color(0xFF242B28)
    val Danger = Color(0xFFFF7D73)
}

private val CleanSpaceColorScheme = darkColorScheme(
    primary = CleanSpaceColors.Mint,
    onPrimary = CleanSpaceColors.OnMint,
    primaryContainer = CleanSpaceColors.SurfaceElevated,
    onPrimaryContainer = CleanSpaceColors.TextPrimary,
    secondary = CleanSpaceColors.MintDeep,
    onSecondary = CleanSpaceColors.OnMint,
    secondaryContainer = CleanSpaceColors.SurfaceCard,
    onSecondaryContainer = CleanSpaceColors.TextPrimary,
    tertiaryContainer = CleanSpaceColors.SurfaceElevated,
    onTertiaryContainer = CleanSpaceColors.TextPrimary,
    background = CleanSpaceColors.ObsidianBg,
    onBackground = CleanSpaceColors.TextPrimary,
    surface = CleanSpaceColors.ObsidianBg,
    onSurface = CleanSpaceColors.TextPrimary,
    surfaceVariant = CleanSpaceColors.SurfaceCard,
    onSurfaceVariant = CleanSpaceColors.TextSecondary,
    outline = CleanSpaceColors.Hairline,
    outlineVariant = CleanSpaceColors.Hairline,
    error = CleanSpaceColors.Danger,
    errorContainer = Color(0xFF2B1716),
    onErrorContainer = Color(0xFFFFC7C2)
)

private val CleanSpaceTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 36.sp,
        lineHeight = 42.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.8).sp
    ),
    headlineLarge = TextStyle(
        fontSize = 32.sp,
        lineHeight = 38.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.6).sp
    ),
    headlineMedium = TextStyle(
        fontSize = 26.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.4).sp
    ),
    titleLarge = TextStyle(
        fontSize = 21.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontSize = 17.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal
    ),
    bodySmall = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Normal
    ),
    labelMedium = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.1.sp
    )
)

@Composable
fun StorageCleanerTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = CleanSpaceColorScheme,
        typography = CleanSpaceTypography,
        content = content
    )
}
