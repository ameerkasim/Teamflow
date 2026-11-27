package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val TeamFlowLightColorScheme = lightColorScheme(
    primary = PrimaryBlack,
    onPrimary = PureWhite,
    primaryContainer = SoftLavender,
    onPrimaryContainer = PrimaryBlack,
    secondary = AccentPurple,
    onSecondary = PureWhite,
    secondaryContainer = SoftPink,
    onSecondaryContainer = PrimaryBlack,
    tertiary = AccentBlue,
    onTertiary = PureWhite,
    tertiaryContainer = SoftPeach,
    onTertiaryContainer = PrimaryBlack,
    background = SoftBackground,
    onBackground = PrimaryBlack,
    surface = PureWhite,
    onSurface = PrimaryBlack,
    surfaceVariant = SoftSurfaceMuted,
    onSurfaceVariant = SecondaryText,
    outline = SoftBorder,
    outlineVariant = SoftBorder,
    error = SoftRedText,
    onError = PureWhite,
    errorContainer = SoftRedContainer,
    onErrorContainer = SoftRedText
)

private val TeamFlowDarkColorScheme = darkColorScheme(
    primary = PureWhite,
    onPrimary = PrimaryBlack,
    primaryContainer = Color(0xFF332945),
    onPrimaryContainer = SoftLavender,
    secondary = AccentPurple,
    onSecondary = PureWhite,
    secondaryContainer = Color(0xFF3C2837),
    onSecondaryContainer = SoftPink,
    tertiary = AccentBlue,
    onTertiary = PureWhite,
    tertiaryContainer = Color(0xFF3D2B27),
    onTertiaryContainer = SoftPeach,
    background = Color(0xFF141414),
    onBackground = PureWhite,
    surface = Color(0xFF1E1E1E),
    onSurface = PureWhite,
    surfaceVariant = Color(0xFF2A2A2A),
    onSurfaceVariant = Color(0xFFA8A29E),
    outline = Color(0xFF33302E),
    outlineVariant = Color(0xFF33302E),
    error = Color(0xFFFCA5A5),
    onError = Color(0xFF7F1D1D),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = SoftRedContainer
)

val TeamFlowShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

@Composable
fun TeamFlowTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) TeamFlowDarkColorScheme else TeamFlowLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = TeamFlowTypography,
        shapes = TeamFlowShapes,
        content = content
    )
}
