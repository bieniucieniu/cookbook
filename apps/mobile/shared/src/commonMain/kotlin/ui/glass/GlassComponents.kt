package com.bieniucieniu.cookbook.mobile.ui.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.bieniucieniu.cookbook.mobile.ui.icons.Tabler

/** One entry of a top bar action's menu. [selected] non-null shows a check state. */
data class GlassMenuItem(
    val label: String,
    val onClick: () -> Unit,
    val selected: Boolean? = null,
    val icon: ImageVector? = null,
)

/**
 * A top bar action. [systemImage] is the SF Symbol for the iOS glass bar; [icon] is the Tabler
 * icon for Android. With [menu], a tap opens a Material 3 menu (on both platforms) instead of
 * calling [onClick]. [prominent] draws a filled button with its label (Save).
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
 * Top bar. On iOS it is a SwiftUI Liquid Glass bar floating over the content; on Android a
 * Material 3 top app bar. Menus are Material 3 on both, anchored under the bar's trailing edge.
 * [onBack] null hides the back button. Content should scroll under it (iOS) via the scaffold's
 * top padding as content padding.
 */
@Composable
fun GlassTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: List<GlassAction> = emptyList(),
) {
    var openMenu by remember { mutableStateOf<String?>(null) }
    val wired = actions.map { action ->
        if (action.menu == null) action else action.copy(onClick = { openMenu = action.id })
    }
    Box(modifier.fillMaxWidth()) {
        PlatformTopBar(title = title, onBack = onBack, actions = wired)
        val menu = actions.firstOrNull { it.id == openMenu }?.menu
        Box(Modifier.align(Alignment.BottomEnd)) {
            DropdownMenu(
                expanded = menu != null,
                onDismissRequest = { openMenu = null },
                offset = DpOffset((-12).dp, 0.dp),
            ) {
                menu?.forEach { item ->
                    DropdownMenuItem(
                        text = { Text(item.label) },
                        onClick = {
                            openMenu = null
                            item.onClick()
                        },
                        leadingIcon = item.icon?.let { { Icon(it, contentDescription = null) } },
                        trailingIcon = if (item.selected == true) {
                            { Icon(Tabler.Check, contentDescription = "Selected") }
                        } else {
                            null
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal expect fun PlatformTopBar(title: String, onBack: (() -> Unit)?, actions: List<GlassAction>)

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
