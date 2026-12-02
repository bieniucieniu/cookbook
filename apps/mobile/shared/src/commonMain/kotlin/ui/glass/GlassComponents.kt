package com.bieniucieniu.cookbook.mobile.ui.glass

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * One entry of a top bar action's menu. [selected] non-null shows a check state. [icon] is the
 * Tabler icon (Android); [systemImage] the SF Symbol (iOS). [enabled] false shows an info row
 * (the account email). [destructive] draws it in the error / destructive style.
 */
data class GlassMenuItem(
    val label: String,
    val onClick: () -> Unit,
    val selected: Boolean? = null,
    val icon: ImageVector? = null,
    val systemImage: String? = null,
    val enabled: Boolean = true,
    val destructive: Boolean = false,
)

/**
 * A top bar action. [systemImage] is the SF Symbol for the iOS glass bar; [icon] is the Tabler
 * icon for Android. With [menu], a tap opens a menu instead of calling [onClick]: on iOS a
 * native SwiftUI menu that grows out of the glass button, on Android a Material 3 menu.
 * [prominent] draws a filled button with its label (Save).
 */
data class GlassAction(
    val id: String,
    val label: String,
    val systemImage: String,
    val icon: ImageVector,
    val onClick: () -> Unit = {},
    val menu: List<GlassMenuItem>? = null,
    val prominent: Boolean = false,
)

/**
 * Top bar. On iOS it is a SwiftUI Liquid Glass bar floating over the content, with native glass
 * menus; on Android a Material 3 top app bar with Material 3 menus. [onBack] null hides the
 * back button. Content should scroll under it (iOS) via the scaffold's top padding as content
 * padding.
 */
@Composable
expect fun GlassTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: List<GlassAction> = emptyList(),
)

/**
 * Hero call to action ("Start cooking"). iOS: SwiftUI `.glass` / `.glassProminent`. Android:
 * Material 3 filled or tonal button. Content buttons elsewhere stay plain Material 3.
 */
@Composable
expect fun GlassButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    systemImage: String? = null,
    icon: ImageVector? = null,
    prominent: Boolean = false,
)

/**
 * Floating bottom toolbar for cook mode: previous, progress with its [label], next.
 * iOS: a Liquid Glass capsule group. Android: a Material 3 floating toolbar surface.
 */
@Composable
expect fun GlassToolbar(
    label: String,
    progress: Float,
    nextLabel: String,
    onPrevious: (() -> Unit)?,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
)

/** Extended floating action button. iOS: glass prominent capsule. Android: M3 extended FAB. */
@Composable
expect fun GlassFab(
    label: String,
    systemImage: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
)
