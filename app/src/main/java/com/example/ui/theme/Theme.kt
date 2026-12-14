package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

private val MotionCraftColorScheme = darkColorScheme(
    primary = McPurpleVibrant,
    onPrimary = McWhite,
    primaryContainer = McPurpleDeep,
    onPrimaryContainer = McWhite,
    secondary = McSilver,
    onSecondary = McBlack,
    secondaryContainer = McSurfaceElevated,
    onSecondaryContainer = McWhite,
    tertiary = McAmber,
    onTertiary = McBlack,
    background = McBlack,
    onBackground = McWhite,
    surface = McObsidian,
    onSurface = McWhite,
    surfaceVariant = McSurface,
    onSurfaceVariant = McSilver,
    outline = McSurfaceBorder,
    error = McRed,
    onError = McWhite
)

val MotionCraftShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MotionCraftTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = MotionCraftColorScheme,
        typography = MotionCraftTypography,
        shapes = MotionCraftShapes,
        content = content
    )
}
