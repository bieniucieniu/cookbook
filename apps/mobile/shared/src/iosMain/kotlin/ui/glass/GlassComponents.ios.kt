package com.bieniucieniu.cookbook.mobile.ui.glass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import com.bieniucieniu.cookbook.mobile.ios.LocalScreenHandle
import com.bieniucieniu.cookbook.mobile.ios.NativeBottomBar

private const val MENU_SEPARATOR = '/'

internal fun List<GlassAction>.native() = map { action ->
    NativeBarItem(
        id = action.id,
        label = action.label,
        systemImage = action.systemImage,
        prominent = action.prominent,
        menu = action.menu?.mapIndexed { index, item ->
            NativeMenuItem(
                id = "${action.id}$MENU_SEPARATOR$index",
                label = item.label,
                systemImage = item.systemImage,
                selected = item.selected,
                enabled = item.enabled,
                destructive = item.destructive,
            )
        },
    )
}

/** A bar tap: an action id, or `action/index` for a menu entry. */
internal fun List<GlassAction>.dispatch(id: String) {
    val action = firstOrNull { it.id == id.substringBefore(MENU_SEPARATOR) } ?: return
    val index = id.substringAfter(MENU_SEPARATOR, missingDelimiterValue = "").toIntOrNull()
    if (index == null) action.onClick() else action.menu?.getOrNull(index)?.onClick?.invoke()
}

/**
 * Hands the toolbar to the screen's SwiftUI host, which floats it over the bottom of the screen
 * (`ComposeScreen.swift`), so it moves with the screen when it is pushed or popped.
 */
@Composable
actual fun GlassToolbar(
    label: String,
    progress: Float,
    nextLabel: String,
    onPrevious: (() -> Unit)?,
    onNext: () -> Unit,
    modifier: Modifier,
) {
    val handle = LocalScreenHandle.current ?: return
    SideEffect {
        handle.setBottomBar(NativeBottomBar(label, progress.toDouble(), nextLabel, onPrevious != null), onPrevious, onNext)
    }
    DisposableEffect(handle) { onDispose { handle.setBottomBar(null, null, null) } }
}
