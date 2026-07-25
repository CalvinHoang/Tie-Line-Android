package com.calvinhoang.tieline.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.calvinhoang.tieline.R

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

/**
 * Typefaces from `src/app/styles.css`. The dark theme runs on Geist; the light
 * theme is the mid-century print plate — Courier Prime body with STIX serif
 * headings. STIX also carries the board glyphs in both themes, which is why it
 * is exposed rather than reached only through [MaterialTheme.typography].
 */
internal val TieLineMono = FontFamily(
    Font(R.font.courier_prime_regular, FontWeight.Normal),
    Font(R.font.courier_prime_bold, FontWeight.Bold),
)
internal val TieLineSerif = FontFamily(Font(R.font.stix_two_text))
internal val TieLineSans = FontFamily(Font(R.font.geist))

private fun typographyFor(body: FontFamily, heading: FontFamily, headingWeight: FontWeight): Typography {
    val base = Typography()
    fun TextStyle.asBody() = copy(fontFamily = body)
    fun TextStyle.asHeading() = copy(fontFamily = heading, fontWeight = headingWeight)
    return base.copy(
        displayLarge = base.displayLarge.asHeading(),
        displayMedium = base.displayMedium.asHeading(),
        displaySmall = base.displaySmall.asHeading(),
        headlineLarge = base.headlineLarge.asHeading(),
        headlineMedium = base.headlineMedium.asHeading(),
        headlineSmall = base.headlineSmall.asHeading(),
        titleLarge = base.titleLarge.asHeading(),
        titleMedium = base.titleMedium.asHeading(),
        titleSmall = base.titleSmall.asBody(),
        bodyLarge = base.bodyLarge.asBody(),
        bodyMedium = base.bodyMedium.asBody(),
        bodySmall = base.bodySmall.asBody(),
        labelLarge = base.labelLarge.asBody(),
        labelMedium = base.labelMedium.asBody(),
        labelSmall = base.labelSmall.asBody(),
    )
}

private val DarkTypography = typographyFor(TieLineSans, TieLineSans, FontWeight.SemiBold)
private val LightTypography = typographyFor(TieLineMono, TieLineSerif, FontWeight.Medium)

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
            typography = if (dark) DarkTypography else LightTypography,
            content = content,
        )
    }
}
