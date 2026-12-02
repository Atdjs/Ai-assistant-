package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val JarvisColorScheme = darkColorScheme(
    primary = CyanGlow,
    onPrimary = NavyDeep,
    primaryContainer = CyanDim,
    onPrimaryContainer = FrostWhite,
    secondary = CyanSoft,
    onSecondary = NavyDeep,
    secondaryContainer = NavyMid,
    onSecondaryContainer = FrostWhite,
    tertiary = EmeraldActive,
    background = NavyDeep,
    onBackground = FrostWhite,
    surface = NavyMid,
    onSurface = FrostWhite,
    surfaceVariant = NavyGlass,
    onSurfaceVariant = SlateIce,
    outline = NavyGlassBorder,
    error = RedAlert,
    onError = FrostWhite
)

private val JarvisShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun JarvisTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = JarvisColorScheme,
        typography = JarvisTypography,
        shapes = JarvisShapes,
        content = content
    )
}
