package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

@Immutable
data class VaultExtendedColors(
    val borderSubtle: Color,
    val surfaceElevated: Color,
    val emeraldGlow: Color,
    val cyanGlow: Color,
    val amberGlow: Color,
    val mutedText: Color,
)

val LocalVaultColors = staticCompositionLocalOf {
    VaultExtendedColors(
        borderSubtle = ObsidianBorder,
        surfaceElevated = ObsidianSurfaceHigh,
        emeraldGlow = EmeraldPrimary,
        cyanGlow = CyanSecondary,
        amberGlow = AmberTertiary,
        mutedText = SlateTextMuted,
    )
}

private val VaultDarkColorScheme = darkColorScheme(
    primary = EmeraldPrimary,
    onPrimary = ObsidianBg,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = EmeraldPrimary,
    secondary = CyanSecondary,
    onSecondary = ObsidianBg,
    secondaryContainer = CyanContainer,
    onSecondaryContainer = CyanSecondary,
    tertiary = AmberTertiary,
    onTertiary = ObsidianBg,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = AmberTertiary,
    background = ObsidianBg,
    onBackground = SlateTextPrimary,
    surface = ObsidianSurface,
    onSurface = SlateTextPrimary,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = SlateTextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceHigh,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    outline = ObsidianBorder,
    outlineVariant = ObsidianBorder.copy(alpha = 0.6f),
    error = RoseError,
    errorContainer = RoseContainer,
    onError = ObsidianBg,
    onErrorContainer = RoseError,
)

private val VaultLightColorScheme = lightColorScheme(
    primary = DaylightEmerald,
    onPrimary = Color.White,
    primaryContainer = DaylightEmeraldContainer,
    onPrimaryContainer = DaylightEmerald,
    secondary = DaylightCyan,
    onSecondary = Color.White,
    secondaryContainer = DaylightCyanContainer,
    onSecondaryContainer = DaylightCyan,
    tertiary = DaylightAmber,
    onTertiary = Color.White,
    tertiaryContainer = DaylightAmberContainer,
    onTertiaryContainer = DaylightAmber,
    background = DaylightBg,
    onBackground = DaylightTextPrimary,
    surface = DaylightSurface,
    onSurface = DaylightTextPrimary,
    surfaceVariant = DaylightSurfaceHigh,
    onSurfaceVariant = DaylightTextSecondary,
    surfaceContainerLowest = DaylightSurface,
    surfaceContainerLow = DaylightBg,
    surfaceContainer = DaylightSurfaceHigh,
    surfaceContainerHigh = DaylightSurfaceHigh,
    outline = DaylightBorder,
    outlineVariant = DaylightBorder.copy(alpha = 0.6f),
    error = Color(0xFFBE123C),
    errorContainer = Color(0xFFFFE4E6),
    onError = Color.White,
    onErrorContainer = Color(0xFF881337),
)

val VaultShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun VaultAssistTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) VaultDarkColorScheme else VaultLightColorScheme
    val extendedColors = if (darkTheme) {
        VaultExtendedColors(
            borderSubtle = ObsidianBorder,
            surfaceElevated = ObsidianSurfaceHigh,
            emeraldGlow = EmeraldPrimary,
            cyanGlow = CyanSecondary,
            amberGlow = AmberTertiary,
            mutedText = SlateTextMuted,
        )
    } else {
        VaultExtendedColors(
            borderSubtle = DaylightBorder,
            surfaceElevated = DaylightSurfaceHigh,
            emeraldGlow = DaylightEmerald,
            cyanGlow = DaylightCyan,
            amberGlow = DaylightAmber,
            mutedText = DaylightTextSecondary,
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
        }
    }

    CompositionLocalProvider(LocalVaultColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = VaultTypography,
            shapes = VaultShapes,
            content = content,
        )
    }
}
