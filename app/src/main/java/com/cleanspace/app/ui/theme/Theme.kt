package com.cleanspace.app.ui.theme

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Font
import com.cleanspace.app.R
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

/** Midnight blue with aqua. Mint means freed or safe, amber is a warning, red deletes. */
private val DarkExtended = CleanSpaceExtendedColors(
    panel = Color(0xFF182449),
    success = Color(0xFF7FE8BE),
    successContainer = Color(0xFF17453F),
    warning = Color(0xFFFFC978),
    warningContainer = Color(0xFF453726),
    danger = Color(0xFFFF9C9C),
    dangerContainer = Color(0xFF4A2440),
    blue = Color(0xFF8CC4FF),
    blueContainer = Color(0xFF1E3D73),
    neutral = Color(0xFFC9D4F2),
    neutralContainer = Color(0xFF263463)
)

val LocalCleanSpaceColors = staticCompositionLocalOf { DarkExtended }

private val DarkScheme = darkColorScheme(
    // Also the colour of text buttons, so it has to read well on the dark cards.
    primary = Color(0xFF86DDFF),
    onPrimary = Color(0xFF03263D),
    primaryContainer = Color(0xFF1B4A78),
    onPrimaryContainer = Color(0xFFD9F4FF),
    secondary = Color(0xFFC9D4F2),
    onSecondary = Color(0xFF14204A),
    // Material uses this for the empty part of progress bars and sliders.
    secondaryContainer = Color(0xFF2B3A6B),
    onSecondaryContainer = Color(0xFFF4F8FF),
    tertiary = Color(0xFFC3B2FF),
    onTertiary = Color(0xFF1E1450),
    tertiaryContainer = Color(0xFF382F6E),
    onTertiaryContainer = Color(0xFFE9E2FF),
    background = Color(0xFF0A1230),
    onBackground = Color(0xFFF6F9FF),
    surface = Color(0xFF0A1230),
    onSurface = Color(0xFFF6F9FF),
    surfaceVariant = Color(0xFF22305C),
    onSurfaceVariant = Color(0xFFB9C5E6),
    surfaceContainerLowest = Color(0xFF080E26),
    surfaceContainerLow = Color(0xFF15204A),
    surfaceContainer = Color(0xFF182449),
    surfaceContainerHigh = Color(0xFF22305C),
    surfaceContainerHighest = Color(0xFF2B3A6B),
    outline = Color(0xFF6F80B5),
    outlineVariant = Color(0xFF34447A),
    error = Color(0xFFC93F55),
    onError = Color.White,
    errorContainer = Color(0xFF4A2440),
    onErrorContainer = Color(0xFFFFDADF)
)

val DisplayFontFamily = FontFamily(
    Font(R.font.sofia_sans_semibold, FontWeight.SemiBold),
    Font(R.font.sofia_sans_bold, FontWeight.Bold),
    Font(R.font.sofia_sans_extrabold, FontWeight.ExtraBold),
    Font(R.font.sofia_sans_black, FontWeight.Black)
)

val BodyFontFamily = FontFamily(
    Font(R.font.nunito_regular, FontWeight.Normal),
    Font(R.font.nunito_semibold, FontWeight.Medium),
    Font(R.font.nunito_semibold, FontWeight.SemiBold),
    Font(R.font.nunito_bold, FontWeight.Bold),
    Font(R.font.nunito_extrabold, FontWeight.ExtraBold)
)

private val CleanSpaceTypography = Typography(
    displaySmall = TextStyle(fontFamily = DisplayFontFamily, fontWeight = FontWeight.Black, fontSize = 46.sp, lineHeight = 50.sp, letterSpacing = (-0.5).sp),
    headlineLarge = TextStyle(fontFamily = DisplayFontFamily, fontWeight = FontWeight.Black, fontSize = 32.sp, lineHeight = 37.sp, letterSpacing = (-0.2).sp),
    headlineMedium = TextStyle(fontFamily = DisplayFontFamily, fontWeight = FontWeight.Black, fontSize = 27.sp, lineHeight = 32.sp),
    headlineSmall = TextStyle(fontFamily = DisplayFontFamily, fontWeight = FontWeight.Black, fontSize = 23.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = DisplayFontFamily, fontWeight = FontWeight.Black, fontSize = 21.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = BodyFontFamily, fontWeight = FontWeight.ExtraBold, fontSize = 16.5.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = BodyFontFamily, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = BodyFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontFamily = BodyFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = BodyFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = BodyFontFamily, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, lineHeight = 19.sp),
    labelMedium = TextStyle(fontFamily = BodyFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 17.sp),
    labelSmall = TextStyle(fontFamily = BodyFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, lineHeight = 15.sp)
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
