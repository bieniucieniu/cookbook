package com.bieniucieniu.cookbook.mobile.ui.glass

import androidx.compose.runtime.staticCompositionLocalOf
import platform.UIKit.UIViewController

/**
 * A top bar action as the Swift bar sees it. Taps come back through `onItem(id)`. With [menu],
 * the bar shows a native glass menu instead, and a pick comes back as `onItem(entry.id)`.
 */
class NativeBarItem(
    val id: String,
    val label: String,
    val systemImage: String,
    val prominent: Boolean,
    val menu: List<NativeMenuItem>?,
)

/** One entry of a [NativeBarItem]'s menu. [selected] non-null draws it as a checkmark toggle. */
class NativeMenuItem(
    val id: String,
    val label: String,
    val systemImage: String?,
    val selected: Boolean?,
    val enabled: Boolean,
    val destructive: Boolean,
)

/**
 * Implemented in Swift (`iosApp/Glass/GlassFactory.swift`) and passed to `MainViewController`.
 * Each call returns a handle that owns one SwiftUI hosting controller; Compose calls `update` on
 * recomposition instead of rebuilding the view. Callbacks are stable and always call the latest
 * Compose lambda. [tint] is the Material 3 primary color (ARGB) so glass accents match the
 * palette; [dark] follows the app's theme, not only the system's.
 */
interface NativeGlassFactory {
    fun topBar(
        title: String,
        showBack: Boolean,
        items: List<NativeBarItem>,
        tint: Long,
        dark: Boolean,
        onBack: () -> Unit,
        onItem: (String) -> Unit,
    ): GlassTopBarHandle

    fun button(label: String, systemImage: String?, prominent: Boolean, tint: Long, dark: Boolean, onClick: () -> Unit): GlassButtonHandle

    fun toolbar(
        label: String,
        progress: Double,
        nextLabel: String,
        canGoBack: Boolean,
        tint: Long,
        dark: Boolean,
        onPrevious: () -> Unit,
        onNext: () -> Unit,
    ): GlassToolbarHandle

    fun fab(label: String, systemImage: String, tint: Long, dark: Boolean, onClick: () -> Unit): GlassFabHandle
}

interface GlassTopBarHandle {
    val viewController: UIViewController
    fun update(title: String, showBack: Boolean, items: List<NativeBarItem>, tint: Long, dark: Boolean)
}

interface GlassButtonHandle {
    val viewController: UIViewController
    fun update(label: String, systemImage: String?, prominent: Boolean, tint: Long, dark: Boolean)
}

interface GlassToolbarHandle {
    val viewController: UIViewController
    fun update(label: String, progress: Double, nextLabel: String, canGoBack: Boolean, tint: Long, dark: Boolean)
}

interface GlassFabHandle {
    val viewController: UIViewController
    fun update(label: String, systemImage: String, tint: Long, dark: Boolean)
}

val LocalNativeGlassFactory = staticCompositionLocalOf<NativeGlassFactory> {
    error("NativeGlassFactory is not provided; pass one to MainViewController")
}
