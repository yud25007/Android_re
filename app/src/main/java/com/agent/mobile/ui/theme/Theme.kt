package com.agent.mobile.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Blue40,
    onPrimary = Color.White,
    primaryContainer = Blue90,
    onPrimaryContainer = Color(0xFF001355),
    secondary = Teal40,
    background = NeutralBg,
    surface = SurfaceLight,
    surfaceVariant = Color(0xFFE3E6EF),
)

private val DarkColors = darkColorScheme(
    primary = Blue90,
    onPrimary = Color(0xFF001355),
    primaryContainer = Color(0xFF1B3ACC),
    onPrimaryContainer = Blue90,
    secondary = Teal90,
    background = Color(0xFF111217),
    surface = SurfaceDark,
    surfaceVariant = Color(0xFF3A3C46),
)

@Composable
fun MobileAgentTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = AppTypography,
        shapes = androidx.compose.material3.Shapes(),
        content = content,
    )
}
