package com.saeedgolchin.pasin.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.saeedgolchin.pasin.ui.locale.AppThemeMode

private val PasinLightColors = lightColorScheme(
    primary = Color(0xFF171717),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF5F5F5),
    onPrimaryContainer = Color(0xFF171717),
    secondary = Color(0xFF525252),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE5E5E5),
    onSecondaryContainer = Color(0xFF171717),
    tertiary = Color(0xFF525252),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF5F5F5),
    onTertiaryContainer = Color(0xFF171717),
    background = Color.White,
    onBackground = Color(0xFF171717),
    surface = Color.White,
    onSurface = Color(0xFF171717),
    surfaceVariant = Color(0xFFF5F5F5),
    onSurfaceVariant = Color(0xFF737373),
    outline = Color(0xFFD4D4D4),
    outlineVariant = Color(0xFFE5E5E5)
)

private val PasinDarkColors = darkColorScheme(
    primary = Color(0xFFF9FAFB),
    onPrimary = Color(0xFF0A0A0A),
    primaryContainer = Color(0xFF262626),
    onPrimaryContainer = Color(0xFFF9FAFB),
    secondary = Color(0xFFA3A3A3),
    onSecondary = Color(0xFF0A0A0A),
    secondaryContainer = Color(0xFF303030),
    onSecondaryContainer = Color(0xFFF9FAFB),
    tertiary = Color(0xFFA3A3A3),
    onTertiary = Color(0xFF0A0A0A),
    tertiaryContainer = Color(0xFF262626),
    onTertiaryContainer = Color(0xFFF9FAFB),
    background = Color(0xFF0A0A0A),
    onBackground = Color(0xFFF9FAFB),
    surface = Color(0xFF0A0A0A),
    onSurface = Color(0xFFF9FAFB),
    surfaceVariant = Color(0xFF202020),
    onSurfaceVariant = Color(0xFFA3A3A3),
    outline = Color(0xFF525252),
    outlineVariant = Color(0xFF303030)
)

@Composable
fun PasinTheme(
    themeMode: AppThemeMode = AppThemeMode.LIGHT,
    content: @Composable () -> Unit
) {
    val colorScheme = when (themeMode) {
        AppThemeMode.LIGHT -> PasinLightColors
        AppThemeMode.DARK -> PasinDarkColors
    }
    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
