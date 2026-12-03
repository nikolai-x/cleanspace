package com.cleanspace.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF1B6B52),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD2F3E4),
    onPrimaryContainer = Color(0xFF062017),
    secondary = Color(0xFF4A635A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCDE9DD),
    onSecondaryContainer = Color(0xFF072018),
    tertiary = Color(0xFF3E6374),
    background = Color(0xFFF6FAF7),
    surface = Color(0xFFF6FAF7),
    surfaceVariant = Color(0xFFE3ECE7),
    error = Color(0xFFBA1A1A)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8CD6B9),
    onPrimary = Color(0xFF003828),
    primaryContainer = Color(0xFF00513B),
    onPrimaryContainer = Color(0xFFA8F2D4),
    secondary = Color(0xFFB1CCC0),
    onSecondary = Color(0xFF1D352C),
    secondaryContainer = Color(0xFF334B42),
    onSecondaryContainer = Color(0xFFCDE9DD),
    tertiary = Color(0xFFA6CCE0),
    background = Color(0xFF101513),
    surface = Color(0xFF101513),
    surfaceVariant = Color(0xFF1E2623),
    error = Color(0xFFFFB4AB)
)

@Composable
fun CleanSpaceTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
