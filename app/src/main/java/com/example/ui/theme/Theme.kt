package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ZyroDarkColorScheme = darkColorScheme(
    primary = ZyroCyan,
    onPrimary = ZyroObsidian,
    primaryContainer = ZyroCyanDeep,
    onPrimaryContainer = ZyroCyanBright,
    secondary = ZyroElectricBlue,
    onSecondary = ZyroObsidian,
    secondaryContainer = ZyroBlueDeep,
    onSecondaryContainer = ZyroTextPrimary,
    tertiary = ZyroEmerald,
    onTertiary = ZyroObsidian,
    tertiaryContainer = ZyroEmeraldDeep,
    onTertiaryContainer = ColorTokens.EmeraldBright,
    background = ZyroObsidian,
    onBackground = ZyroTextPrimary,
    surface = ZyroAbyss,
    onSurface = ZyroTextPrimary,
    surfaceVariant = ZyroSurface,
    onSurfaceVariant = ZyroTextSecondary,
    surfaceContainerLowest = ZyroObsidian,
    surfaceContainerLow = ZyroAbyss,
    surfaceContainer = ZyroSurface,
    surfaceContainerHigh = ZyroSurfaceHigh,
    surfaceContainerHighest = ZyroSurfaceHighest,
    outline = ZyroOutline,
    outlineVariant = ZyroOutlineSubtle,
    error = ZyroCrimson,
    onError = ZyroTextPrimary,
    errorContainer = ZyroCrimsonDeep,
    onErrorContainer = ZyroCrimsonBright
)

private object ColorTokens {
    val EmeraldBright = androidx.compose.ui.graphics.Color(0xFF6EE7B7)
}

private val ZyroShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ZyroTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = ZyroDarkColorScheme,
        typography = ZyroTypography,
        shapes = ZyroShapes,
        content = content
    )
}
