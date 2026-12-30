package com.soumen.inventorypro.core.ui.theme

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

enum class AppThemeMode(val displayName: String) {
    LIGHT("Light (Default)"),
    SOFT_GREEN("Soft Green"),
    SOFT_PINK("Soft Pink"),
    DARK_SAGE("Dark / Sage"),
    AUTO("Auto (Follow System)");

    companion object {
        fun fromName(name: String): AppThemeMode =
            entries.firstOrNull { it.name == name } ?: LIGHT
    }
}

@Immutable
data class GlassSurfaceTokens(
    val isDark: Boolean,
    val cardColor: Color,
    val cardElevatedColor: Color,
    val borderColor: Color,
    val gradientTop: Color,
    val gradientBottom: Color
)

val LocalGlassTokens = staticCompositionLocalOf {
    GlassSurfaceTokens(
        isDark = false,
        cardColor = LightSurface,
        cardElevatedColor = Color.White,
        borderColor = LightGlassBorder,
        gradientTop = LightGradientTop,
        gradientBottom = LightGradientBottom
    )
}

private val LightScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightSecondary,
    onSecondary = LightOnSecondary,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSecondaryContainer,
    tertiary = LightTertiary,
    onTertiary = LightOnTertiary,
    tertiaryContainer = LightTertiaryContainer,
    onTertiaryContainer = LightOnTertiaryContainer,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    error = SemanticDanger
)

private val SoftGreenScheme = lightColorScheme(
    primary = GreenPrimary,
    onPrimary = GreenOnPrimary,
    primaryContainer = GreenPrimaryContainer,
    onPrimaryContainer = GreenOnPrimaryContainer,
    secondary = GreenSecondary,
    onSecondary = GreenOnSecondary,
    secondaryContainer = GreenSecondaryContainer,
    onSecondaryContainer = GreenOnSecondaryContainer,
    tertiary = GreenTertiary,
    onTertiary = GreenOnTertiary,
    tertiaryContainer = GreenTertiaryContainer,
    onTertiaryContainer = GreenOnTertiaryContainer,
    background = GreenBackground,
    onBackground = GreenOnBackground,
    surface = GreenSurface,
    onSurface = GreenOnSurface,
    surfaceVariant = GreenSurfaceVariant,
    onSurfaceVariant = GreenOnSurfaceVariant,
    outline = GreenOutline,
    error = SemanticDanger
)

private val SoftPinkScheme = lightColorScheme(
    primary = PinkPrimary,
    onPrimary = PinkOnPrimary,
    primaryContainer = PinkPrimaryContainer,
    onPrimaryContainer = PinkOnPrimaryContainer,
    secondary = PinkSecondary,
    onSecondary = PinkOnSecondary,
    secondaryContainer = PinkSecondaryContainer,
    onSecondaryContainer = PinkOnSecondaryContainer,
    tertiary = PinkTertiary,
    onTertiary = PinkOnTertiary,
    tertiaryContainer = PinkTertiaryContainer,
    onTertiaryContainer = PinkOnTertiaryContainer,
    background = PinkBackground,
    onBackground = PinkOnBackground,
    surface = PinkSurface,
    onSurface = PinkOnSurface,
    surfaceVariant = PinkSurfaceVariant,
    onSurfaceVariant = PinkOnSurfaceVariant,
    outline = PinkOutline,
    error = SemanticDanger
)

private val DarkSageScheme = darkColorScheme(
    primary = SageDarkPrimary,
    onPrimary = SageDarkOnPrimary,
    primaryContainer = SageDarkPrimaryContainer,
    onPrimaryContainer = SageDarkOnPrimaryContainer,
    secondary = SageDarkSecondary,
    onSecondary = SageDarkOnSecondary,
    secondaryContainer = SageDarkSecondaryContainer,
    onSecondaryContainer = SageDarkOnSecondaryContainer,
    tertiary = SageDarkTertiary,
    onTertiary = SageDarkOnTertiary,
    tertiaryContainer = SageDarkTertiaryContainer,
    onTertiaryContainer = SageDarkOnTertiaryContainer,
    background = SageDarkBackground,
    onBackground = SageDarkOnBackground,
    surface = SageDarkSurface,
    onSurface = SageDarkOnSurface,
    surfaceVariant = SageDarkSurfaceVariant,
    onSurfaceVariant = SageDarkOnSurfaceVariant,
    outline = SageDarkOutline,
    error = Color(0xFFF87171)
)

private val InventoryShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun InventoryProTheme(
    themeMode: AppThemeMode = AppThemeMode.LIGHT,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val effectiveMode = when (themeMode) {
        AppThemeMode.AUTO -> if (systemDark) AppThemeMode.DARK_SAGE else AppThemeMode.LIGHT
        else -> themeMode
    }

    val colorScheme = when (effectiveMode) {
        AppThemeMode.LIGHT -> LightScheme
        AppThemeMode.SOFT_GREEN -> SoftGreenScheme
        AppThemeMode.SOFT_PINK -> SoftPinkScheme
        AppThemeMode.DARK_SAGE -> DarkSageScheme
        AppThemeMode.AUTO -> LightScheme
    }

    val glassTokens = when (effectiveMode) {
        AppThemeMode.LIGHT -> GlassSurfaceTokens(
            isDark = false,
            cardColor = LightSurface,
            cardElevatedColor = Color(0xF7FFFFFF),
            borderColor = LightGlassBorder,
            gradientTop = LightGradientTop,
            gradientBottom = LightGradientBottom
        )
        AppThemeMode.SOFT_GREEN -> GlassSurfaceTokens(
            isDark = false,
            cardColor = GreenSurface,
            cardElevatedColor = Color(0xF5FBFEFB),
            borderColor = GreenGlassBorder,
            gradientTop = GreenGradientTop,
            gradientBottom = GreenGradientBottom
        )
        AppThemeMode.SOFT_PINK -> GlassSurfaceTokens(
            isDark = false,
            cardColor = PinkSurface,
            cardElevatedColor = Color(0xF5FFFBFC),
            borderColor = PinkGlassBorder,
            gradientTop = PinkGradientTop,
            gradientBottom = PinkGradientBottom
        )
        AppThemeMode.DARK_SAGE -> GlassSurfaceTokens(
            isDark = true,
            cardColor = SageDarkSurface,
            cardElevatedColor = Color(0xE61C2B25),
            borderColor = SageDarkGlassBorder,
            gradientTop = SageDarkGradientTop,
            gradientBottom = SageDarkGradientBottom
        )
        AppThemeMode.AUTO -> GlassSurfaceTokens(
            isDark = false,
            cardColor = LightSurface,
            cardElevatedColor = Color.White,
            borderColor = LightGlassBorder,
            gradientTop = LightGradientTop,
            gradientBottom = LightGradientBottom
        )
    }

    CompositionLocalProvider(LocalGlassTokens provides glassTokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = InventoryProTypography,
            shapes = InventoryShapes,
            content = content
        )
    }
}
