package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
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

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System")
}

@Immutable
data class CyberColors(
    val glassSurface: Color,
    val glassElevated: Color,
    val glassStroke: Color,
    val neonAccent: Color,
    val purpleAccent: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val isDark: Boolean
)

val LocalCyberColors = staticCompositionLocalOf {
    CyberColors(
        glassSurface = GlassCardDark,
        glassElevated = GlassCardElevatedDark,
        glassStroke = GlassStrokeDark,
        neonAccent = NeonCyan,
        purpleAccent = ElectricPurple,
        success = EmeraldPulse,
        warning = AmberAlert,
        danger = CrimsonDanger,
        isDark = true
    )
}

private val DarkColorScheme = darkColorScheme(
    primary = NeonCyan,
    onPrimary = ObsidianBlack,
    primaryContainer = Color(0xFF0A2A3B),
    onPrimaryContainer = NeonCyan,
    secondary = ElectricPurple,
    onSecondary = TextPrimaryDark,
    secondaryContainer = Color(0xFF2B1745),
    onSecondaryContainer = VioletGlow,
    tertiary = NeonBlue,
    onTertiary = TextPrimaryDark,
    background = ObsidianBlack,
    onBackground = TextPrimaryDark,
    surface = MidnightSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = Color(0xFF172036),
    onSurfaceVariant = TextSecondaryDark,
    outline = GlassStrokeDark,
    outlineVariant = Color(0xFF24304D),
    error = CrimsonDanger,
    onError = ObsidianBlack
)

private val LightColorScheme = lightColorScheme(
    primary = DeepCobalt,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1E3A8A),
    secondary = RoyalPurple,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEDE9FE),
    onSecondaryContainer = Color(0xFF4C1D95),
    tertiary = DeepCyan,
    onTertiary = Color.White,
    background = MistBackground,
    onBackground = TextPrimaryLight,
    surface = FrostSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = Color(0xFFE8EEF7),
    onSurfaceVariant = TextSecondaryLight,
    outline = GlassStrokeLight,
    outlineVariant = Color(0xFFCBD5E1),
    error = CrimsonDeep,
    onError = Color.White
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun AccessControlProTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = if (useDark) DarkColorScheme else LightColorScheme
    val cyberColors = if (useDark) {
        CyberColors(
            glassSurface = GlassCardDark,
            glassElevated = GlassCardElevatedDark,
            glassStroke = GlassStrokeDark,
            neonAccent = NeonCyan,
            purpleAccent = ElectricPurple,
            success = EmeraldPulse,
            warning = AmberAlert,
            danger = CrimsonDanger,
            isDark = true
        )
    } else {
        CyberColors(
            glassSurface = GlassCardLight,
            glassElevated = FrostSurface,
            glassStroke = GlassStrokeLight,
            neonAccent = DeepCobalt,
            purpleAccent = RoyalPurple,
            success = EmeraldDeep,
            warning = AmberDeep,
            danger = CrimsonDeep,
            isDark = false
        )
    }

    CompositionLocalProvider(LocalCyberColors provides cyberColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
