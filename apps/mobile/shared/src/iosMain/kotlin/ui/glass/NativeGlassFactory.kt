package com.bieniucieniu.cookbook.mobile.ui.glass

import androidx.compose.runtime.staticCompositionLocalOf
import platform.UIKit.UIViewController

/**
 * A navigation bar action as SwiftUI sees it. Taps come back through `ScreenHandle.tap(id)`. With
 * [menu], the bar shows a native menu instead, and a pick comes back as `tap(entry.id)`.
 */
data class NativeBarItem(
    val id: String,
    val label: String,
    val systemImage: String,
    val prominent: Boolean,
    val menu: List<NativeMenuItem>?,
)

/** One entry of a [NativeBarItem]'s menu. [selected] non-null draws it as a checkmark toggle. */
data class NativeMenuItem(
    val id: String,
    val label: String,
    val systemImage: String?,
    val selected: Boolean?,
    val enabled: Boolean,
    val destructive: Boolean,
)

/**
 * Implemented in Swift (`iosApp/Glass/GlassFactory.swift`) and passed to `IosApp.start`.
 * For glass inside a screen's Compose content; navigation and cook bars are SwiftUI's own.
 * Each call returns a handle that owns one SwiftUI hosting controller; Compose calls `update` on
 * recomposition instead of rebuilding the view. Callbacks are stable and always call the latest
 * Compose lambda. [tint] is the Material 3 primary color (ARGB) so glass accents match the
 * palette; [dark] follows the app's theme, not only the system's.
 */
interface NativeGlassFactory {
    fun button(label: String, systemImage: String?, prominent: Boolean, tint: Long, dark: Boolean, onClick: () -> Unit): GlassButtonHandle

    fun fab(label: String, systemImage: String, tint: Long, dark: Boolean, onClick: () -> Unit): GlassFabHandle
}

interface GlassButtonHandle {
    val viewController: UIViewController
    fun update(label: String, systemImage: String?, prominent: Boolean, tint: Long, dark: Boolean)
}

interface GlassFabHandle {
    val viewController: UIViewController
    fun update(label: String, systemImage: String, tint: Long, dark: Boolean)
}

val LocalNativeGlassFactory = staticCompositionLocalOf<NativeGlassFactory> {
    error("NativeGlassFactory is not provided; pass one to IosApp.start")
}
