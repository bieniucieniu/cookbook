package com.bieniucieniu.cookbook.mobile.ui.glass

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.UIKitInteropInteractionMode
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitViewController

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

@OptIn(ExperimentalComposeUiApi::class)
@Composable
actual fun GlassTopBar(
    title: String,
    modifier: Modifier,
    onBack: (() -> Unit)?,
    actions: List<GlassAction>,
) {
    val factory = LocalNativeGlassFactory.current
    val currentOnBack by rememberUpdatedState(onBack)
    val handle = remember(factory) {
        factory.topBar(title, onBack != null, actions) { currentOnBack?.invoke() }
    }
    UIKitViewController(
        factory = { handle.viewController },
        modifier = modifier.fillMaxWidth().statusBarsPadding().height(56.dp),
        update = { handle.update(title, onBack != null, actions) },
        properties = glassInteropProperties,
    )
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
actual fun GlassButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier,
    systemImage: String?,
    prominent: Boolean,
) {
    val factory = LocalNativeGlassFactory.current
    val currentOnClick by rememberUpdatedState(onClick)
    val handle = remember(factory) {
        factory.button(label, systemImage, prominent) { currentOnClick() }
    }
    UIKitViewController(
        factory = { handle.viewController },
        modifier = modifier.widthIn(min = 120.dp).height(52.dp),
        update = { handle.update(label, systemImage, prominent) },
        properties = glassInteropProperties,
    )
}
