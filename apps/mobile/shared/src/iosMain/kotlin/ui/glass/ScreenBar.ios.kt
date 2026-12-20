package com.bieniucieniu.cookbook.mobile.ui.glass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import com.bieniucieniu.cookbook.mobile.ios.LocalScreenHandle

/**
 * Hands the bar to the screen's SwiftUI host, which shows it as the native navigation bar
 * (`ComposeScreen.swift`). It draws nothing here: the bar's height reaches the scaffold through
 * the safe area. Back is the system's back button and swipe, so [onBack] is unused.
 */
@Composable
actual fun ScreenBar(title: String, onBack: (() -> Unit)?, actions: List<GlassAction>) {
    val handle = LocalScreenHandle.current ?: return
    SideEffect { handle.setBar(title, actions) }
}
