package com.homeflixlab.bribebank.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.homeflixlab.bribebank.core.model.ThemeMode

private val DarkColors = darkColorScheme(
    primary = Indigo400,
    onPrimary = Indigo900,
    primaryContainer = Indigo600,
    onPrimaryContainer = Color.White,
    secondary = Purple400,
    onSecondary = Purple900,
    secondaryContainer = Color(0xFF3B1D5E),
    onSecondaryContainer = Purple100,
    tertiary = Pink400,
    background = Gray900,
    onBackground = Gray100,
    surface = Gray900,
    onSurface = Gray100,
    surfaceVariant = Gray700,
    onSurfaceVariant = Gray300,
    surfaceContainerLowest = Gray950,
    surfaceContainerLow = Color(0xFF18202F),
    surfaceContainer = Gray800,
    surfaceContainerHigh = Color(0xFF283344),
    surfaceContainerHighest = Gray700,
    outline = Gray600,
    outlineVariant = Gray700,
    error = Red400,
    onError = Red900,
    errorContainer = Color(0xFF5B1A1A),
    onErrorContainer = Red100,
)

private val LightColors = lightColorScheme(
    primary = Indigo600,
    onPrimary = Color.White,
    primaryContainer = Indigo100,
    onPrimaryContainer = Indigo900,
    secondary = Purple600,
    onSecondary = Color.White,
    secondaryContainer = Purple100,
    onSecondaryContainer = Purple900,
    tertiary = Pink600,
    background = Gray100,
    onBackground = Gray900,
    surface = Gray100,
    onSurface = Gray900,
    surfaceVariant = Gray200,
    onSurfaceVariant = Gray600,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Gray50,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Gray50,
    surfaceContainerHighest = Gray200,
    outline = Gray400,
    outlineVariant = Gray300,
    error = Red600,
    onError = Color.White,
    errorContainer = Red100,
    onErrorContainer = Red900,
)

val LocalExtendedColors = staticCompositionLocalOf { DarkExtendedColors }

/**
 * App theme. Defaults to dark, matching the web app's default.
 * Dynamic colour (Material You) is opt-in from Settings.
 */
@Composable
fun BribeBankTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colorScheme = when {
        dynamicColor && darkTheme -> dynamicDarkColorScheme(LocalContext.current)
        dynamicColor -> dynamicLightColorScheme(LocalContext.current)
        darkTheme -> DarkColors
        else -> LightColors
    }
    CompositionLocalProvider(
        LocalExtendedColors provides if (darkTheme) DarkExtendedColors else LightExtendedColors,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = BribeBankTypography,
            content = content,
        )
    }
}

/** Access to BribeBank-specific colours: `BribeBankTheme.extendedColors.success`. */
object BribeBankTheme {
    val extendedColors: BribeBankExtendedColors
        @Composable @ReadOnlyComposable get() = LocalExtendedColors.current
}
