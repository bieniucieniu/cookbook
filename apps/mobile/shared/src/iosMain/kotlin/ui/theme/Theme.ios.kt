package com.bieniucieniu.cookbook.mobile.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable

/** iOS exposes no system palette to apps; the brand scheme applies and the glass tints from it. */
@Composable
actual fun platformColorScheme(dark: Boolean): ColorScheme? = null
