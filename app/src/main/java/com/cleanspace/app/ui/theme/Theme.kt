package com.cleanspace.app.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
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
    val panel: Color,
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val blue: Color,
    val blueContainer: Color,
    val neutral: Color,
    val neutralContainer: Color
)

/** Neutral dark surfaces and one accent. Amber and red are kept for warnings and deleting. */
private val DarkExtended = CleanSpaceExtendedColors(
    panel = Color(0xFF1A1B1E),
    success = Color(0xFF5FE3B0),
    successContainer = Color(0xFF17352A),
    warning = Color(0xFFF0C36A),
    warningContainer = Color(0xFF33291A),
    danger = Color(0xFFFF8F87),
    dangerContainer = Color(0xFF3A1F1E),
    blue = Color(0xFF8AB4F8),
    blueContainer = Color(0xFF1C2A40),
    neutral = Color(0xFFC9CCD2),
    neutralContainer = Color(0xFF25272B)
)

val LocalCleanSpaceColors = staticCompositionLocalOf { DarkExtended }

private val DarkScheme = darkColorScheme(
    // Also the colour of text buttons, so it has to read well on the dark cards.
    primary = Color(0xFF5FE3B0),
    onPrimary = Color(0xFF00281A),
    primaryContainer = Color(0xFF17352A),
    onPrimaryContainer = Color(0xFFC9F7E2),
    secondary = Color(0xFFC9CCD2),
    onSecondary = Color(0xFF1A1B1E),
    // Material uses this for the empty part of progress bars and sliders.
    secondaryContainer = Color(0xFF33363B),
    onSecondaryContainer = Color(0xFFF2F3F5),
    tertiary = Color(0xFF8AB4F8),
    onTertiary = Color(0xFF0B1B33),
    tertiaryContainer = Color(0xFF1C2A40),
    onTertiaryContainer = Color(0xFFD6E4FF),
    background = Color(0xFF0E0F11),
    onBackground = Color(0xFFF2F3F5),
    surface = Color(0xFF0E0F11),
    onSurface = Color(0xFFF2F3F5),
    surfaceVariant = Color(0xFF25272B),
    onSurfaceVariant = Color(0xFFA3A7AE),
    surfaceContainerLowest = Color(0xFF0A0B0C),
    surfaceContainerLow = Color(0xFF1A1B1E),
    surfaceContainer = Color(0xFF1A1B1E),
    surfaceContainerHigh = Color(0xFF25272B),
    surfaceContainerHighest = Color(0xFF2E3035),
    outline = Color(0xFF6B7078),
    outlineVariant = Color(0xFF2E3035),
    error = Color(0xFFC9413C),
    onError = Color.White,
    errorContainer = Color(0xFF3A1F1E),
    onErrorContainer = Color(0xFFFFD9D6)
)

/** The phone's own font, so the app looks at home next to the system apps. */
private val CleanSpaceTypography = Typography(
    displaySmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 44.sp, lineHeight = 50.sp, letterSpacing = (-1.2).sp),
    headlineLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.3).sp),
    headlineSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 21.sp, lineHeight = 27.sp, letterSpacing = (-0.2).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.1).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 17.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 11.5.sp, lineHeight = 15.sp)
)

object CleanSpaceTheme {
    val extended: CleanSpaceExtendedColors
        @Composable get() = LocalCleanSpaceColors.current
}

@Composable
fun CleanSpaceTheme(
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalCleanSpaceColors provides DarkExtended) {
        MaterialTheme(
            colorScheme = DarkScheme,
            typography = CleanSpaceTypography
        ) {
            // Ensure transparent Scaffolds & Boxes inherit crisp mist-white instead of default Black!
            CompositionLocalProvider(
                LocalContentColor provides DarkScheme.onBackground,
                content = content
            )
        }
    }
}
