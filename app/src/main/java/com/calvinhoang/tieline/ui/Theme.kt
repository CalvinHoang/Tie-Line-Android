package com.calvinhoang.tieline.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF9D3C25),
    onPrimary = Color(0xFFF6EFDD),
    background = Color(0xFFE7DEC6),
    onBackground = Color(0xFF2B2318),
    surface = Color(0xFFF0E9D6),
    onSurface = Color(0xFF2B2318),
    surfaceVariant = Color(0xFFECE3CC),
    onSurfaceVariant = Color(0xFF71634C),
    outline = Color(0xFFCEC0A0),
    error = Color(0xFF8E2F1C),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF56D4D2),
    onPrimary = Color(0xFF102728),
    background = Color(0xFF0D1013),
    onBackground = Color(0xFFF2F4F5),
    surface = Color(0xFF111418),
    onSurface = Color(0xFFF2F4F5),
    surfaceVariant = Color(0xFF181C21),
    onSurfaceVariant = Color(0xFF899199),
    outline = Color(0xFF30363D),
    error = Color(0xFFFF796D),
)

val LocalReducedMotion = compositionLocalOf { false }

@Composable
fun TieLineTheme(
    theme: String = "system",
    reducedMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = when (theme) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    CompositionLocalProvider(LocalReducedMotion provides reducedMotion) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            content = content,
        )
    }
}

