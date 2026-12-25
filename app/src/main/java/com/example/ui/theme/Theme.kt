package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
    primary = SignalAmber,
    onPrimary = Color.White,
    primaryContainer = SignalAmberContainer,
    onPrimaryContainer = OnSignalAmberContainer,
    secondary = PrecisionTeal,
    onSecondary = Color.White,
    secondaryContainer = PrecisionTealContainer,
    onSecondaryContainer = OnPrecisionTealContainer,
    tertiary = SlateInk,
    onTertiary = Color.White,
    background = CeramicBackground,
    onBackground = TextPrimaryLight,
    surface = CeramicSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = CeramicSurfaceVariant,
    onSurfaceVariant = TextSecondaryLight,
    outline = CeramicOutline,
    outlineVariant = CeramicOutlineSubtle,
    error = AlertCrimson,
    errorContainer = AlertCrimsonContainer
)

private val DarkColors = darkColorScheme(
    primary = SignalAmberDark,
    onPrimary = Color(0xFF2B1200),
    primaryContainer = SignalAmberContainerDark,
    onPrimaryContainer = SignalAmberContainer,
    secondary = PrecisionTealDark,
    onSecondary = Color(0xFF002724),
    secondaryContainer = PrecisionTealContainerDark,
    onSecondaryContainer = PrecisionTealContainer,
    tertiary = Color(0xFFD1DCE2),
    onTertiary = SlateInk,
    background = InstrumentBgDark,
    onBackground = TextPrimaryDark,
    surface = InstrumentSurfaceDark,
    onSurface = TextPrimaryDark,
    surfaceVariant = InstrumentSurfaceVariantDark,
    onSurfaceVariant = TextSecondaryDark,
    outline = InstrumentOutlineDark,
    outlineVariant = Color(0xFF25323B),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF93000A)
)

private val ScaleSnapShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ScaleSnapTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = ScaleSnapTypography,
        shapes = ScaleSnapShapes,
        content = content
    )
}
