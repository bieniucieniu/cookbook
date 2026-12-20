package com.bieniucieniu.cookbook.mobile.ui.glass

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
