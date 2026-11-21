package kz.itspace.fire.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Нейтральный фон, синий для действий; красный/янтарный/зелёный только для статусов.
private val LightColors = lightColorScheme(
    primary = Color(0xFF1A5FD0),
    primaryContainer = Color(0xFF1A5FD0),
    onPrimaryContainer = Color.White,
    secondary = Color(0xFFB26A00),
    secondaryContainer = Color(0xFFDCE8FB),
    onSecondaryContainer = Color(0xFF0D3A80),
    tertiary = Color(0xFF2E7D32),
    error = Color(0xFFD32F2F),
    background = Color(0xFFF1F3F6),
    surface = Color(0xFFF1F3F6),
    surfaceContainerHighest = Color.White,
    onSurfaceVariant = Color(0xFF5B6673),
    outlineVariant = Color(0xFFD5DAE0),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF5B9BFF),
    onPrimary = Color(0xFF06162E),
    primaryContainer = Color(0xFF5B9BFF),
    onPrimaryContainer = Color(0xFF06162E),
    secondary = Color(0xFFFFB300),
    secondaryContainer = Color(0xFF22344F),
    onSecondaryContainer = Color(0xFFCFE0FF),
    tertiary = Color(0xFF5FCB6B),
    error = Color(0xFFFF6B5E),
    background = Color(0xFF0E1318),
    surface = Color(0xFF0E1318),
    surfaceContainerHighest = Color(0xFF1A222B),
    onSurface = Color(0xFFE8ECF1),
    onSurfaceVariant = Color(0xFF98A4B1),
    outlineVariant = Color(0xFF2C3642),
)

@Composable
fun FireTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content,
    )
}
