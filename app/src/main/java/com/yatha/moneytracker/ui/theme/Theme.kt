package com.yatha.moneytracker.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = Teal80,
    onPrimary = Color(0xFF00382F),
    primaryContainer = TealContainerDark,
    onPrimaryContainer = Color(0xFF9EF2DF),
    secondary = Neutral80,
    onSecondary = Color(0xFF1D352F),
    tertiary = Gold80,
    onTertiary = Color(0xFF373000),
    background = DarkBackground,
    onBackground = Color(0xFFE1E4E0),
    surface = DarkSurface,
    onSurface = Color(0xFFE1E4E0),
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = Color(0xFFBEC9C4),
)

private val LightColorScheme = lightColorScheme(
    primary = Teal40,
    onPrimary = Color.White,
    primaryContainer = TealContainerLight,
    onPrimaryContainer = Color(0xFF00201B),
    secondary = Neutral40,
    onSecondary = Color.White,
    tertiary = Gold40,
    onTertiary = Color.White,
    background = LightBackground,
    onBackground = Color(0xFF191C1A),
    surface = LightSurface,
    onSurface = Color(0xFF191C1A),
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = Color(0xFF3F4945),
)

val MoneyTrackerShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun MoneyTrackerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = Typography,
        shapes = MoneyTrackerShapes,
        content = content,
    )
}
