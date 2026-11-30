package com.example.dungeonalgorithm.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

/** Siempre oscuro (tema mazmorra); sin colores dinámicos del sistema para que se vea igual en todo teléfono. */
private val DungeonColorScheme = darkColorScheme(
    primary = DungeonColors.Gold,
    onPrimary = DungeonColors.OnGold,
    secondary = DungeonColors.Button,
    onSecondary = DungeonColors.Text,
    background = DungeonColors.Background,
    onBackground = DungeonColors.Text,
    surface = DungeonColors.Surface,
    onSurface = DungeonColors.Text,
    surfaceVariant = DungeonColors.SurfaceHigh,
    onSurfaceVariant = DungeonColors.TextMuted,
    surfaceContainerHigh = DungeonColors.Surface,
    outline = DungeonColors.Outline,
    error = DungeonColors.Danger
)

@Composable
fun DungeonAlgorithmTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = DungeonColorScheme, typography = Typography, content = content)
}
