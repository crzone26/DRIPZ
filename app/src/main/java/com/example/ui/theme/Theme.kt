package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class DripzThemeTokens(
    val palette: DarkPalettePreset = DarkPalettePreset.OBSIDIAN_OLED,
    val accent: AccentPreset = AccentPreset.ELECTRIC_CYAN,
    val isDark: Boolean = true,
    val surfaceElevated: Color = Color(0xFF131823),
    val accentColor: Color = Color(0xFF00E5FF),
    val successColor: Color = DripzSuccess,
    val warningColor: Color = DripzWarning,
    val dangerColor: Color = DripzDanger
)

val LocalDripzTokens = staticCompositionLocalOf { DripzThemeTokens() }

val DripzShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(6.dp),
    large = RoundedCornerShape(8.dp),
    extraLarge = RoundedCornerShape(10.dp)
)

@Composable
fun DripzTheme(
    palette: DarkPalettePreset = DarkPalettePreset.OBSIDIAN_OLED,
    accent: AccentPreset = AccentPreset.ELECTRIC_CYAN,
    content: @Composable () -> Unit
) {
    val primaryColor = if (palette.isDark) accent.primaryDark else accent.primaryLight
    val onPrimaryColor = if (palette.isDark) accent.onPrimaryDark else accent.onPrimaryLight

    val colorScheme = if (palette.isDark) {
        darkColorScheme(
            primary = primaryColor,
            onPrimary = onPrimaryColor,
            primaryContainer = primaryColor.copy(alpha = 0.16f),
            onPrimaryContainer = primaryColor,
            secondary = accent.secondary,
            onSecondary = onPrimaryColor,
            secondaryContainer = accent.secondary.copy(alpha = 0.14f),
            onSecondaryContainer = accent.secondary,
            background = palette.background,
            onBackground = palette.onBackground,
            surface = palette.surface,
            onSurface = palette.onBackground,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.onSurfaceVariant,
            surfaceContainer = palette.surface,
            surfaceContainerLow = palette.background,
            surfaceContainerHigh = palette.surfaceElevated,
            surfaceContainerHighest = palette.surfaceHighest,
            outline = palette.outline,
            outlineVariant = palette.outline.copy(alpha = 0.6f),
            error = DripzDanger,
            onError = Color(0xFF280008),
            errorContainer = DripzDanger.copy(alpha = 0.16f),
            onErrorContainer = DripzDanger
        )
    } else {
        lightColorScheme(
            primary = primaryColor,
            onPrimary = onPrimaryColor,
            primaryContainer = primaryColor.copy(alpha = 0.12f),
            onPrimaryContainer = primaryColor,
            secondary = accent.secondary,
            onSecondary = Color.White,
            secondaryContainer = accent.secondary.copy(alpha = 0.14f),
            onSecondaryContainer = primaryColor,
            background = palette.background,
            onBackground = palette.onBackground,
            surface = palette.surface,
            onSurface = palette.onBackground,
            surfaceVariant = palette.surfaceElevated,
            onSurfaceVariant = palette.onSurfaceVariant,
            surfaceContainer = palette.surface,
            surfaceContainerLow = palette.background,
            surfaceContainerHigh = palette.surfaceElevated,
            surfaceContainerHighest = palette.surfaceHighest,
            outline = palette.outline,
            outlineVariant = palette.outline.copy(alpha = 0.6f),
            error = DripzDanger,
            onError = Color.White,
            errorContainer = DripzDanger.copy(alpha = 0.12f),
            onErrorContainer = DripzDanger
        )
    }

    val tokens = DripzThemeTokens(
        palette = palette,
        accent = accent,
        isDark = palette.isDark,
        surfaceElevated = palette.surfaceElevated,
        accentColor = primaryColor,
        successColor = DripzSuccess,
        warningColor = DripzWarning,
        dangerColor = DripzDanger
    )

    CompositionLocalProvider(LocalDripzTokens provides tokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = DripzTypography,
            shapes = DripzShapes,
            content = content
        )
    }
}
