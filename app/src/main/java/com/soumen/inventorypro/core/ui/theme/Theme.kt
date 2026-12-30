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
    SYSTEM("System (Follow Device)"),
    EMERALD_LIGHT("Emerald Light"),
    MIDNIGHT_DARK("Midnight Dark"),
    OCEAN_INDIGO("Ocean Indigo"),
    WARM_TERRACOTTA("Warm Terracotta"),
    SOFT_ROSE("Soft Rose");

    companion object {
        fun fromName(name: String): AppThemeMode = when (name) {
            "AUTO" -> SYSTEM
            "LIGHT", "SOFT_GREEN" -> EMERALD_LIGHT
            "DARK_SAGE" -> MIDNIGHT_DARK
            "SOFT_PINK" -> SOFT_ROSE
            else -> entries.firstOrNull { it.name == name } ?: SYSTEM
        }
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
        cardColor = EmeraldSurface,
        cardElevatedColor = Color.White,
        borderColor = EmeraldGlassBorder,
        gradientTop = EmeraldGradientTop,
        gradientBottom = EmeraldGradientBottom
    )
}

private val EmeraldLightScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = EmeraldOnPrimary,
    primaryContainer = EmeraldPrimaryContainer,
    onPrimaryContainer = EmeraldOnPrimaryContainer,
    secondary = EmeraldSecondary,
    onSecondary = EmeraldOnSecondary,
    secondaryContainer = EmeraldSecondaryContainer,
    onSecondaryContainer = EmeraldOnSecondaryContainer,
    tertiary = EmeraldTertiary,
    onTertiary = EmeraldOnTertiary,
    tertiaryContainer = EmeraldTertiaryContainer,
    onTertiaryContainer = EmeraldOnTertiaryContainer,
    background = EmeraldBackground,
    onBackground = EmeraldOnBackground,
    surface = EmeraldSurface,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = EmeraldSurface,
    surfaceContainer = EmeraldSurface,
    surfaceContainerHigh = EmeraldSurface,
    surfaceContainerHighest = EmeraldSurfaceVariant,
    onSurface = EmeraldOnSurface,
    surfaceVariant = EmeraldSurfaceVariant,
    onSurfaceVariant = EmeraldOnSurfaceVariant,
    outline = EmeraldOutline,
    error = SemanticDanger
)

private val MidnightDarkScheme = darkColorScheme(
    primary = MidnightPrimary,
    onPrimary = MidnightOnPrimary,
    primaryContainer = MidnightPrimaryContainer,
    onPrimaryContainer = MidnightOnPrimaryContainer,
    secondary = MidnightSecondary,
    onSecondary = MidnightOnSecondary,
    secondaryContainer = MidnightSecondaryContainer,
    onSecondaryContainer = MidnightOnSecondaryContainer,
    tertiary = MidnightTertiary,
    onTertiary = MidnightOnTertiary,
    tertiaryContainer = MidnightTertiaryContainer,
    onTertiaryContainer = MidnightOnTertiaryContainer,
    background = MidnightBackground,
    onBackground = MidnightOnBackground,
    surface = MidnightSurface,
    surfaceContainerLowest = MidnightBackground,
    surfaceContainerLow = MidnightSurface,
    surfaceContainer = MidnightSurface,
    surfaceContainerHigh = MidnightSurfaceVariant,
    surfaceContainerHighest = MidnightSurfaceVariant,
    onSurface = MidnightOnSurface,
    surfaceVariant = MidnightSurfaceVariant,
    onSurfaceVariant = MidnightOnSurfaceVariant,
    outline = MidnightOutline,
    error = Color(0xFFF87171)
)

private val OceanIndigoScheme = lightColorScheme(
    primary = OceanPrimary,
    onPrimary = OceanOnPrimary,
    primaryContainer = OceanPrimaryContainer,
    onPrimaryContainer = OceanOnPrimaryContainer,
    secondary = OceanSecondary,
    onSecondary = OceanOnSecondary,
    secondaryContainer = OceanSecondaryContainer,
    onSecondaryContainer = OceanOnSecondaryContainer,
    tertiary = OceanTertiary,
    onTertiary = OceanOnTertiary,
    tertiaryContainer = OceanTertiaryContainer,
    onTertiaryContainer = OceanOnTertiaryContainer,
    background = OceanBackground,
    onBackground = OceanOnBackground,
    surface = OceanSurface,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = OceanSurface,
    surfaceContainer = OceanSurface,
    surfaceContainerHigh = OceanSurface,
    surfaceContainerHighest = OceanSurfaceVariant,
    onSurface = OceanOnSurface,
    surfaceVariant = OceanSurfaceVariant,
    onSurfaceVariant = OceanOnSurfaceVariant,
    outline = OceanOutline,
    error = SemanticDanger
)

private val WarmTerracottaScheme = lightColorScheme(
    primary = TerracottaPrimary,
    onPrimary = TerracottaOnPrimary,
    primaryContainer = TerracottaPrimaryContainer,
    onPrimaryContainer = TerracottaOnPrimaryContainer,
    secondary = TerracottaSecondary,
    onSecondary = TerracottaOnSecondary,
    secondaryContainer = TerracottaSecondaryContainer,
    onSecondaryContainer = TerracottaOnSecondaryContainer,
    tertiary = TerracottaTertiary,
    onTertiary = TerracottaOnTertiary,
    tertiaryContainer = TerracottaTertiaryContainer,
    onTertiaryContainer = TerracottaOnTertiaryContainer,
    background = TerracottaBackground,
    onBackground = TerracottaOnBackground,
    surface = TerracottaSurface,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = TerracottaSurface,
    surfaceContainer = TerracottaSurface,
    surfaceContainerHigh = TerracottaSurface,
    surfaceContainerHighest = TerracottaSurfaceVariant,
    onSurface = TerracottaOnSurface,
    surfaceVariant = TerracottaSurfaceVariant,
    onSurfaceVariant = TerracottaOnSurfaceVariant,
    outline = TerracottaOutline,
    error = SemanticDanger
)

private val SoftRoseScheme = lightColorScheme(
    primary = RosePrimary,
    onPrimary = RoseOnPrimary,
    primaryContainer = RosePrimaryContainer,
    onPrimaryContainer = RoseOnPrimaryContainer,
    secondary = RoseSecondary,
    onSecondary = RoseOnSecondary,
    secondaryContainer = RoseSecondaryContainer,
    onSecondaryContainer = RoseOnSecondaryContainer,
    tertiary = RoseTertiary,
    onTertiary = RoseOnTertiary,
    tertiaryContainer = RoseTertiaryContainer,
    onTertiaryContainer = RoseOnTertiaryContainer,
    background = RoseBackground,
    onBackground = RoseOnBackground,
    surface = RoseSurface,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = RoseSurface,
    surfaceContainer = RoseSurface,
    surfaceContainerHigh = RoseSurface,
    surfaceContainerHighest = RoseSurfaceVariant,
    onSurface = RoseOnSurface,
    surfaceVariant = RoseSurfaceVariant,
    onSurfaceVariant = RoseOnSurfaceVariant,
    outline = RoseOutline,
    error = SemanticDanger
)

private val InventoryShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun InventoryProTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val effectiveMode = when (themeMode) {
        AppThemeMode.SYSTEM -> if (systemDark) AppThemeMode.MIDNIGHT_DARK else AppThemeMode.EMERALD_LIGHT
        else -> themeMode
    }

    val colorScheme = when (effectiveMode) {
        AppThemeMode.EMERALD_LIGHT -> EmeraldLightScheme
        AppThemeMode.MIDNIGHT_DARK -> MidnightDarkScheme
        AppThemeMode.OCEAN_INDIGO -> OceanIndigoScheme
        AppThemeMode.WARM_TERRACOTTA -> WarmTerracottaScheme
        AppThemeMode.SOFT_ROSE -> SoftRoseScheme
        AppThemeMode.SYSTEM -> EmeraldLightScheme
    }

    val glassTokens = when (effectiveMode) {
        AppThemeMode.EMERALD_LIGHT -> GlassSurfaceTokens(
            isDark = false,
            cardColor = EmeraldSurface,
            cardElevatedColor = Color.White,
            borderColor = EmeraldGlassBorder,
            gradientTop = EmeraldGradientTop,
            gradientBottom = EmeraldGradientBottom
        )
        AppThemeMode.MIDNIGHT_DARK -> GlassSurfaceTokens(
            isDark = true,
            cardColor = MidnightSurface,
            cardElevatedColor = Color(0xFF18243E),
            borderColor = MidnightGlassBorder,
            gradientTop = MidnightGradientTop,
            gradientBottom = MidnightGradientBottom
        )
        AppThemeMode.OCEAN_INDIGO -> GlassSurfaceTokens(
            isDark = false,
            cardColor = OceanSurface,
            cardElevatedColor = Color.White,
            borderColor = OceanGlassBorder,
            gradientTop = OceanGradientTop,
            gradientBottom = OceanGradientBottom
        )
        AppThemeMode.WARM_TERRACOTTA -> GlassSurfaceTokens(
            isDark = false,
            cardColor = TerracottaSurface,
            cardElevatedColor = Color.White,
            borderColor = TerracottaGlassBorder,
            gradientTop = TerracottaGradientTop,
            gradientBottom = TerracottaGradientBottom
        )
        AppThemeMode.SOFT_ROSE -> GlassSurfaceTokens(
            isDark = false,
            cardColor = RoseSurface,
            cardElevatedColor = Color.White,
            borderColor = RoseGlassBorder,
            gradientTop = RoseGradientTop,
            gradientBottom = RoseGradientBottom
        )
        AppThemeMode.SYSTEM -> GlassSurfaceTokens(
            isDark = false,
            cardColor = EmeraldSurface,
            cardElevatedColor = Color.White,
            borderColor = EmeraldGlassBorder,
            gradientTop = EmeraldGradientTop,
            gradientBottom = EmeraldGradientBottom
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
