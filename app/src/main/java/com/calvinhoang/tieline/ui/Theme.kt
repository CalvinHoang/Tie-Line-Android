package com.calvinhoang.tieline.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFFB64A2E),
    onPrimary = Color.White,
    background = Color(0xFFF7F5EF),
    onBackground = Color(0xFF1D1D1B),
    surface = Color(0xFFFFFDF7),
    onSurface = Color(0xFF1D1D1B),
    outline = Color(0xFF74716B),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFB39C),
    background = Color(0xFF171613),
    surface = Color(0xFF201F1B),
    onSurface = Color(0xFFF0EEE8),
)

@Composable
fun TieLineTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content,
    )
}

