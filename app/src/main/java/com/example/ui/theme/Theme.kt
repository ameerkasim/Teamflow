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

private val TeamFlowLightColorScheme = lightColorScheme(
    primary = ForestGreen,
    onPrimary = PureWhite,
    primaryContainer = ForestGreenContainer,
    onPrimaryContainer = ForestGreen,
    secondary = DarkNavy,
    onSecondary = PureWhite,
    secondaryContainer = Color(0xFFE2E8F0),
    onSecondaryContainer = DarkNavy,
    tertiary = PremiumGold,
    onTertiary = DarkNavy,
    tertiaryContainer = PremiumGoldContainer,
    onTertiaryContainer = PremiumGoldDark,
    background = SoftIvory,
    onBackground = DarkNavy,
    surface = PureWhite,
    onSurface = DarkNavy,
    surfaceVariant = Color(0xFFF1F4EE),
    onSurfaceVariant = MutedSlate,
    outline = BorderSlate,
    outlineVariant = BorderSlate,
    error = DangerRed,
    onError = PureWhite,
    errorContainer = DangerContainer,
    onErrorContainer = DangerRed
)

private val TeamFlowDarkColorScheme = darkColorScheme(
    primary = Color(0xFF4ADE80),
    onPrimary = ForestGreen,
    primaryContainer = ForestGreen,
    onPrimaryContainer = ForestGreenContainer,
    secondary = Color(0xFF94A3B8),
    onSecondary = DarkNavy,
    secondaryContainer = DarkNavySurface,
    onSecondaryContainer = PureWhite,
    tertiary = PremiumGold,
    onTertiary = DarkNavy,
    tertiaryContainer = Color(0xFF4B370C),
    onTertiaryContainer = PremiumGoldContainer,
    background = DarkNavy,
    onBackground = SoftIvory,
    surface = DarkNavySurface,
    onSurface = SoftIvory,
    surfaceVariant = Color(0xFF283548),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF334155),
    outlineVariant = Color(0xFF334155),
    error = Color(0xFFFCA5A5),
    onError = Color(0xFF7F1D1D),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = DangerContainer
)

val TeamFlowShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun TeamFlowTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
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
