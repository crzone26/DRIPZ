package com.example.ui.theme

import androidx.compose.ui.graphics.Color

enum class DarkPalettePreset(
    val displayName: String,
    val subtitle: String,
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceHighest: Color,
    val outline: Color,
    val onBackground: Color,
    val onSurfaceVariant: Color
) {
    OBSIDIAN_OLED(
        displayName = "Obsidian OLED",
        subtitle = "Negro puro para pantallas AMOLED",
        isDark = true,
        background = Color(0xFF040508),
        surface = Color(0xFF0B0E14),
        surfaceElevated = Color(0xFF131823),
        surfaceHighest = Color(0xFF1C2333),
        outline = Color(0xFF252E42),
        onBackground = Color(0xFFF3F6FC),
        onSurfaceVariant = Color(0xFF8E9AB4)
    ),
    MIDNIGHT_SLATE(
        displayName = "Midnight Slate",
        subtitle = "Pizarra nocturna de estudio",
        isDark = true,
        background = Color(0xFF0B101B),
        surface = Color(0xFF131A29),
        surfaceElevated = Color(0xFF1B2438),
        surfaceHighest = Color(0xFF24304A),
        outline = Color(0xFF2E3C5C),
        onBackground = Color(0xFFF2F5FA),
        onSurfaceVariant = Color(0xFF94A3C4)
    ),
    WARM_VINYL(
        displayName = "Warm Vinyl",
        subtitle = "Carbón cálido estilo consola analógica",
        isDark = true,
        background = Color(0xFF110E0C),
        surface = Color(0xFF1B1613),
        surfaceElevated = Color(0xFF26201B),
        surfaceHighest = Color(0xFF332B24),
        outline = Color(0xFF42372E),
        onBackground = Color(0xFFF7F2EC),
        onSurfaceVariant = Color(0xFFB3A497)
    ),
    NORDIC_GRAPHITE(
        displayName = "Nordic Graphite",
        subtitle = "Grafito neutro de alto contraste",
        isDark = true,
        background = Color(0xFF121417),
        surface = Color(0xFF1B1E23),
        surfaceElevated = Color(0xFF242830),
        surfaceHighest = Color(0xFF2F343E),
        outline = Color(0xFF3A414E),
        onBackground = Color(0xFFF1F3F5),
        onSurfaceVariant = Color(0xFF9AA3B2)
    ),
    STUDIO_LIGHT(
        displayName = "Studio Paper",
        subtitle = "Modo claro minimalista de día",
        isDark = false,
        background = Color(0xFFF4F6FA),
        surface = Color(0xFFFFFFFF),
        surfaceElevated = Color(0xFFEBEFF7),
        surfaceHighest = Color(0xFFE0E6F2),
        outline = Color(0xFFD0D8E8),
        onBackground = Color(0xFF0E131F),
        onSurfaceVariant = Color(0xFF54617A)
    );

    companion object {
        fun fromName(raw: String?): DarkPalettePreset =
            entries.firstOrNull { it.name == raw } ?: OBSIDIAN_OLED
    }
}

enum class AccentPreset(
    val displayName: String,
    val primaryDark: Color,
    val primaryLight: Color,
    val onPrimaryDark: Color,
    val onPrimaryLight: Color,
    val secondary: Color
) {
    ELECTRIC_CYAN(
        displayName = "Cian Eléctrico",
        primaryDark = Color(0xFF00E5FF),
        primaryLight = Color(0xFF007A99),
        onPrimaryDark = Color(0xFF021920),
        onPrimaryLight = Color(0xFFFFFFFF),
        secondary = Color(0xFF53B8FF)
    ),
    ACID_LIME(
        displayName = "Lima Estudio",
        primaryDark = Color(0xFFB8FF2C),
        primaryLight = Color(0xFF4D8000),
        onPrimaryDark = Color(0xFF121C00),
        onPrimaryLight = Color(0xFFFFFFFF),
        secondary = Color(0xFF5CE68A)
    ),
    STUDIO_AMBER(
        displayName = "Ámbar Analógico",
        primaryDark = Color(0xFFFFB020),
        primaryLight = Color(0xFFB36B00),
        onPrimaryDark = Color(0xFF1F1200),
        onPrimaryLight = Color(0xFFFFFFFF),
        secondary = Color(0xFFFF7A45)
    ),
    CRIMSON_PULSE(
        displayName = "Pulso Carmesí",
        primaryDark = Color(0xFFFF4070),
        primaryLight = Color(0xFFC21848),
        onPrimaryDark = Color(0xFF26000B),
        onPrimaryLight = Color(0xFFFFFFFF),
        secondary = Color(0xFFFF7A9E)
    ),
    COBALT_VIOLET(
        displayName = "Violeta Cobalto",
        primaryDark = Color(0xFF8B7BFF),
        primaryLight = Color(0xFF5642E8),
        onPrimaryDark = Color(0xFF120B33),
        onPrimaryLight = Color(0xFFFFFFFF),
        secondary = Color(0xFFB69EFF)
    );

    companion object {
        fun fromName(raw: String?): AccentPreset =
            entries.firstOrNull { it.name == raw } ?: ELECTRIC_CYAN
    }
}

val DripzSuccess = Color(0xFF2EE68A)
val DripzWarning = Color(0xFFFFB020)
val DripzDanger = Color(0xFFFF4D6A)
