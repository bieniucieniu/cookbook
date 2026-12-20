package com.bieniucieniu.cookbook.mobile.ui.glass

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.UIKitInteropInteractionMode
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitViewController
import com.bieniucieniu.cookbook.mobile.ios.LocalScreenHandle
import com.bieniucieniu.cookbook.mobile.ios.NativeBottomBar
import com.bieniucieniu.cookbook.mobile.ui.theme.LocalDarkTheme

/**
 * Glass views sit above the Compose canvas (`placedAsOverlay`), so their clear background shows
 * the Compose content underneath. The default places them below the canvas, behind a cut-out,
 * where the clear background shows the window's white background instead.
 */
@OptIn(ExperimentalComposeUiApi::class)
private val glassInteropProperties = UIKitInteropProperties(
    interactionMode = UIKitInteropInteractionMode.NonCooperative,
    isNativeAccessibilityEnabled = true,
    placedAsOverlay = true,
)

@Composable
private fun tint(): Long = MaterialTheme.colorScheme.primary.toArgb().toLong() and 0xFFFFFFFFL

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

@OptIn(ExperimentalComposeUiApi::class)
@Composable
actual fun GlassButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier,
    systemImage: String?,
    icon: ImageVector?,
    prominent: Boolean,
) {
    val factory = LocalNativeGlassFactory.current
    val tint = tint()
    val dark = LocalDarkTheme.current
    val currentOnClick by rememberUpdatedState(onClick)
    val handle = remember(factory) { factory.button(label, systemImage, prominent, tint, dark) { currentOnClick() } }
    UIKitViewController(
        factory = { handle.viewController },
        modifier = modifier.widthIn(min = 160.dp).height(52.dp),
        update = { handle.update(label, systemImage, prominent, tint, dark) },
        properties = glassInteropProperties,
    )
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

@OptIn(ExperimentalComposeUiApi::class)
@Composable
actual fun GlassFab(label: String, systemImage: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier) {
    val factory = LocalNativeGlassFactory.current
    val tint = tint()
    val dark = LocalDarkTheme.current
    val currentOnClick by rememberUpdatedState(onClick)
    val handle = remember(factory) { factory.fab(label, systemImage, tint, dark) { currentOnClick() } }
    UIKitViewController(
        factory = { handle.viewController },
        modifier = modifier.widthIn(min = 172.dp).height(56.dp),
        update = { handle.update(label, systemImage, tint, dark) },
        properties = glassInteropProperties,
    )
}
