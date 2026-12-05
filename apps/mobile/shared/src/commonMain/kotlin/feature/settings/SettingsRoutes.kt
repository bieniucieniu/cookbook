package com.bieniucieniu.cookbook.mobile.feature.settings

import kotlinx.serialization.Serializable

/** Account, theme, text size, and (debug builds) the API origin, a pushed screen. No web equivalent: the web keeps them in the app bar. */
@Serializable
data object Settings
