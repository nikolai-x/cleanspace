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
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.cleanspace.app.R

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

@Immutable
data class CleanSpaceExtendedColors(
    val bgTop: Color,
    val bgMid: Color,
    val bgDeep: Color,
    val panelTop: Color,
    val panelMid: Color,
    val panelBottom: Color,
    val glassSurface: Color,
    val glassBorder: Color,
    val glassBorderBright: Color,
    val actionStart: Color,
    val actionMid: Color,
    val actionEnd: Color,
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

/**
 * Calm Nordic Sea-Mist & Deep Twilight Slate palette —
 * inspired by luminous atmospheric dark-glass craft, tuned to soothing, low-glare tones
 * with crisp luminous frost-white typography throughout (never black text on dark surfaces).
 */
private val CalmSeaMistExtended = CleanSpaceExtendedColors(
    bgTop = Color(0xFF14242A),
    bgMid = Color(0xFF0E1B20),
    bgDeep = Color(0xFF091216),
    panelTop = Color(0xFF1D333A),
    panelMid = Color(0xFF14242A),
    panelBottom = Color(0xFF192D34),
    glassSurface = Color(0xEB15252B),
    glassBorder = Color(0xFF2B444D),
    glassBorderBright = Color(0xFF3E606B),
    actionStart = Color(0xFF2B7A72),
    actionMid = Color(0xFF3A8F84),
    actionEnd = Color(0xFF56A99C),
    success = Color(0xFF8CD5B8),
    successContainer = Color(0xFF1B3630),
    warning = Color(0xFFE7C691),
    warningContainer = Color(0xFF312A1F),
    danger = Color(0xFFE8989B),
    dangerContainer = Color(0xFF372026),
    purple = Color(0xFFB3BAE8),
    purpleContainer = Color(0xFF22273D),
    blue = Color(0xFF8EC7E2),
    blueContainer = Color(0xFF172F3C),
    cyan = Color(0xFF8BD6DB),
    cyanContainer = Color(0xFF163338),
    teal = Color(0xFF82CFC2),
    tealContainer = Color(0xFF173432),
    slate = Color(0xFFA7BEC2),
    slateContainer = Color(0xFF1F2F35),
    cardBorder = Color(0xFF2B444D)
)

val LocalCleanSpaceColors = staticCompositionLocalOf { CalmSeaMistExtended }

private val CalmDarkScheme = darkColorScheme(
    // Also the colour of text buttons, so it has to read well on the dark cards.
    primary = Color(0xFF7FD0BE),
    onPrimary = Color(0xFF06231F),
    primaryContainer = Color(0xFF1C3E39),
    onPrimaryContainer = Color(0xFFD9F7EB),
    secondary = Color(0xFF3A7385),
    onSecondary = Color(0xFFF2FAF9),
    // Fill of a chosen filter chip: clearly stronger than the outlined ones next to it.
    secondaryContainer = Color(0xFF2B6B62),
    onSecondaryContainer = Color(0xFFF2FFFB),
    tertiary = Color(0xFF5A679C),
    onTertiary = Color(0xFFF3F5FF),
    tertiaryContainer = Color(0xFF232842),
    onTertiaryContainer = Color(0xFFE0E4FB),
    background = Color(0xFF091216),
    onBackground = Color(0xFFF2FAF9),
    surface = Color(0xFF0E1B20),
    onSurface = Color(0xFFF2FAF9),
    surfaceVariant = Color(0xFF1B2E35),
    onSurfaceVariant = Color(0xFFAAC4C8),
    surfaceContainerLowest = Color(0xFF081014),
    surfaceContainerLow = Color(0xEB15252B),
    surfaceContainer = Color(0xFF192B32),
    surfaceContainerHigh = Color(0xFF21363E),
    surfaceContainerHighest = Color(0xFF2A424B),
    outline = Color(0xFF4C6A73),
    outlineVariant = Color(0xFF2B444D),
    error = Color(0xFFB3535F),
    onError = Color(0xFFFFF5F6),
    errorContainer = Color(0xFF3E2228),
    onErrorContainer = Color(0xFFFFD9DB)
)

private val CleanSpaceTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.Black,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineLarge = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.Black,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.3).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 27.sp,
        letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 14.5.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 18.sp
    ),
    labelLarge = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 14.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.SemiBold,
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
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalCleanSpaceColors provides CalmSeaMistExtended) {
        MaterialTheme(
            colorScheme = CalmDarkScheme,
            typography = CleanSpaceTypography
        ) {
            // Ensure transparent Scaffolds & Boxes inherit crisp mist-white instead of default Black!
            CompositionLocalProvider(
                LocalContentColor provides CalmDarkScheme.onBackground,
                content = content
            )
        }
    }
}
