package com.bieniucieniu.cookbook.mobile.ui.glass

import androidx.compose.runtime.Composable

/**
 * A screen's top bar, for `Scaffold(topBar = …)`. Each platform places it its own way: Android
 * hands it to the one Material 3 bar above the `NavHost` (`ScreenBar.android.kt`), iOS to the
 * native SwiftUI navigation bar of the screen's hosting controller (`ScreenBar.ios.kt`). In a
 * sheet both draw a plain `SheetHeader`.
 */
@Composable
expect fun ScreenBar(title: String, onBack: (() -> Unit)? = null, actions: List<GlassAction> = emptyList())
