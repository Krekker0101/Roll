package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val RollLightColorScheme = lightColorScheme(
    primary = RollTurquoise,
    onPrimary = RollSurfacePure,
    primaryContainer = RollBlue.copy(alpha = 0.18f),
    onPrimaryContainer = RollGraphite,
    secondary = RollGraphite,
    onSecondary = RollWhite,
    secondaryContainer = RollLightGray,
    onSecondaryContainer = RollGraphite,
    tertiary = RollBlue,
    onTertiary = RollSurfacePure,
    background = RollWhite,
    onBackground = RollGraphite,
    surface = RollSurfacePure,
    onSurface = RollGraphite,
    surfaceVariant = RollLightGray,
    onSurfaceVariant = RollMediumGray,
    outline = RollMediumGray.copy(alpha = 0.4f),
    outlineVariant = RollLightGray,
    error = RollWarningRed,
    onError = RollSurfacePure,
)

private val RollShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(34.dp),
)

@Composable
fun RollTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = RollLightColorScheme,
        typography = RollTypography,
        shapes = RollShapes,
        content = content,
    )
}
