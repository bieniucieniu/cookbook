package com.bieniucieniu.cookbook.mobile.ui.glass

import androidx.compose.runtime.staticCompositionLocalOf
import platform.UIKit.UIViewController

/**
 * Implemented in Swift (`iosApp/Glass/GlassFactory.swift`) and passed to `MainViewController`.
 * Each call returns a handle that owns one SwiftUI hosting controller; Compose calls
 * `update` on recomposition instead of rebuilding the view. Callbacks are stable and
 * always call the latest Compose lambda.
 */
interface NativeGlassFactory {
    fun topBar(title: String, showBack: Boolean, actions: List<GlassAction>, onBack: () -> Unit): GlassTopBarHandle
    fun button(label: String, systemImage: String?, prominent: Boolean, onClick: () -> Unit): GlassButtonHandle
}

interface GlassTopBarHandle {
    val viewController: UIViewController
    fun update(title: String, showBack: Boolean, actions: List<GlassAction>)
}

interface GlassButtonHandle {
    val viewController: UIViewController
    fun update(label: String, systemImage: String?, prominent: Boolean)
}

val LocalNativeGlassFactory = staticCompositionLocalOf<NativeGlassFactory> {
    error("NativeGlassFactory is not provided; pass one to MainViewController")
}
