package com.bieniucieniu.cookbook.mobile.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import com.bieniucieniu.cookbook.mobile.data.TextScale
import com.bieniucieniu.cookbook.mobile.data.ThemeChoice

/**
 * The device's own palette, when it has one: Material You wallpaper colors on Android 12+.
 * iOS has no system palette for apps, so it returns null and the brand scheme applies.
 */
@Composable
expect fun platformColorScheme(dark: Boolean): ColorScheme?

/** Whether the app is drawing dark, for native views (glass) that follow it. */
val LocalDarkTheme = staticCompositionLocalOf { false }

/**
 * Material 3 everywhere, as on the web. Type and shape scales are the M3 defaults, which are the
 * web's values (apps/web/src/m3-tokens.css). [textScale] grows all text like the web's reading menu.
 */
@Composable
fun CookbookTheme(theme: ThemeChoice, textScale: TextScale, content: @Composable () -> Unit) {
    val dark = when (theme) {
        ThemeChoice.System -> isSystemInDarkTheme()
        ThemeChoice.Light -> false
        ThemeChoice.Dark -> true
    }
    val colors = platformColorScheme(dark) ?: if (dark) BrandDark else BrandLight
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDarkTheme provides dark,
        LocalDensity provides Density(density.density, density.fontScale * textScale.factor),
    ) {
        MaterialTheme(colorScheme = colors, content = content)
    }
}

/** The web's "emphasized" type styles: the same size, +100 weight. */
fun FontWeight?.emphasized(): FontWeight = FontWeight(((this ?: FontWeight.Normal).weight + 100).coerceAtMost(1000))
