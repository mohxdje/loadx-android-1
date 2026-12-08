package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.example.core.localization.ProvideLocalizedContext
import com.example.core.localization.findComponentActivity
import com.example.core.model.AppLanguage
import com.example.core.model.ThemeMode

private val LoadxLightColorScheme = lightColorScheme(
    primary = LoadxLightPrimary,
    onPrimary = Color.White,
    primaryContainer = LoadxLightPrimaryContainer,
    onPrimaryContainer = LoadxLightOnPrimaryContainer,
    secondary = LoadxAccentOrange,
    onSecondary = Color.White,
    secondaryContainer = LoadxLightSecondaryContainer,
    onSecondaryContainer = LoadxLightOnSecondaryContainer,
    tertiary = LoadxAccentOrange,
    onTertiary = Color.White,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceContainer,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = LightSurfaceContainerLowest,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = StatusErrorLight,
    onError = Color.White
)

private val LoadxDarkColorScheme = darkColorScheme(
    primary = LoadxDarkPrimary,
    onPrimary = DeepBrandNavy,
    primaryContainer = LoadxDarkPrimaryContainer,
    onPrimaryContainer = LoadxDarkOnPrimaryContainer,
    secondary = LoadxAccentOrange,
    onSecondary = Color.White,
    secondaryContainer = LoadxDarkSecondaryContainer,
    onSecondaryContainer = LoadxDarkOnSecondaryContainer,
    tertiary = LoadxAccentOrange,
    onTertiary = Color.White,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceContainer,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = DarkSurfaceContainerLowest,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = StatusErrorDark,
    onError = DeepBrandNavy
)

@Immutable
data class LoadxExtendedColors(
    val accentOrange: Color,
    val brandNavy: Color,
    val brandNavyElevated: Color,
    val success: Color,
    val isDark: Boolean
)

val LocalLoadxColors = staticCompositionLocalOf {
    LoadxExtendedColors(
        accentOrange = LoadxAccentOrange,
        brandNavy = DeepBrandNavy,
        brandNavyElevated = DeepBrandNavyElevated,
        success = StatusSuccessLight,
        isDark = false
    )
}

@Composable
fun LoadxTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    language: AppLanguage = AppLanguage.ARABIC,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDarkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (useDarkTheme) LoadxDarkColorScheme else LoadxLightColorScheme
    val extendedColors = LoadxExtendedColors(
        accentOrange = LoadxAccentOrange,
        brandNavy = DeepBrandNavy,
        brandNavyElevated = DeepBrandNavyElevated,
        success = if (useDarkTheme) StatusSuccessDark else StatusSuccessLight,
        isDark = useDarkTheme
    )

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context.findComponentActivity() ?: return@SideEffect
            val window = activity.window
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !useDarkTheme
            controller.isAppearanceLightNavigationBars = !useDarkTheme
        }
    }

    ProvideLocalizedContext(language = language) {
        CompositionLocalProvider(LocalLoadxColors provides extendedColors) {
            MaterialTheme(
                colorScheme = colorScheme,
                shapes = LoadxShapes,
                typography = loadxTypographyFor(language),
                content = content
            )
        }
    }
}
