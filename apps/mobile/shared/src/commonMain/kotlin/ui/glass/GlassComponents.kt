package com.bieniucieniu.cookbook.mobile.ui.glass

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** A trailing nav bar action. [systemImage] is an SF Symbol name on iOS; Android shows [label]. */
data class GlassAction(
    val id: String,
    val label: String,
    val systemImage: String,
    val onClick: () -> Unit,
)

/**
 * Top navigation bar. iOS renders the SwiftUI Liquid Glass bar from `iosApp/Glass`
 * through [NativeGlassFactory]; Android renders a Material 3 top app bar.
 * [onBack] null hides the back button.
 */
@Composable
expect fun GlassTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: List<GlassAction> = emptyList(),
)

/**
 * Button. iOS renders SwiftUI `.glass` / `.glassProminent`; Android renders a Material 3
 * filled or tonal button. [systemImage] is an SF Symbol name, used on iOS only.
 */
@Composable
expect fun GlassButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    systemImage: String? = null,
    prominent: Boolean = false,
)
