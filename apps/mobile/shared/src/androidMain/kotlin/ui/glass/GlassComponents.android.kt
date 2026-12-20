package com.bieniucieniu.cookbook.mobile.ui.glass

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LocalContentColor
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bieniucieniu.cookbook.mobile.ui.icons.Tabler

/** Material 3 top app bar with Material 3 action menus. [onBack] null hides the back button. */
@Composable
fun GlassTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: List<GlassAction> = emptyList(),
) {
    var openMenu by remember { mutableStateOf<String?>(null) }
    TopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        modifier = modifier,
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) { Icon(Tabler.ArrowLeft, contentDescription = "Back") }
            }
        },
        actions = {
            actions.forEach { action ->
                val onClick = if (action.menu == null) action.onClick else ({ openMenu = action.id })
                // Each action anchors its own menu, so it opens under the button that was tapped.
                Box {
                    if (action.prominent) {
                        Button(onClick = onClick, modifier = Modifier.padding(horizontal = 4.dp)) {
                            Icon(action.icon, contentDescription = null)
                            Text(action.label, Modifier.padding(start = 8.dp))
                        }
                    } else {
                        IconButton(onClick = onClick) { Icon(action.icon, contentDescription = action.label) }
                    }
                    action.menu?.let { menu ->
                        ActionMenu(menu, expanded = openMenu == action.id, onDismiss = { openMenu = null })
                    }
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer),
    )
}

@Composable
private fun ActionMenu(items: List<GlassMenuItem>, expanded: Boolean, onDismiss: () -> Unit) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        items.forEach { item ->
            val color = if (item.destructive) MaterialTheme.colorScheme.error else Color.Unspecified
            DropdownMenuItem(
                text = { Text(item.label, color = color) },
                enabled = item.enabled,
                onClick = {
                    onDismiss()
                    item.onClick()
                },
                leadingIcon = item.icon?.let { { Icon(it, contentDescription = null, tint = if (item.destructive) color else LocalContentColor.current) } },
                trailingIcon = if (item.selected == true) {
                    { Icon(Tabler.Check, contentDescription = "Selected") }
                } else {
                    null
                },
            )
        }
    }
}

@Composable
actual fun GlassButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier,
    systemImage: String?,
    icon: ImageVector?,
    prominent: Boolean,
) {
    val content: @Composable () -> Unit = {
        if (icon != null) Icon(icon, contentDescription = null, Modifier.padding(end = 8.dp))
        Text(label)
    }
    if (prominent) {
        Button(onClick = onClick, modifier = modifier) { content() }
    } else {
        FilledTonalButton(onClick = onClick, modifier = modifier) { content() }
    }
}

@Composable
actual fun GlassToolbar(
    label: String,
    progress: Float,
    nextLabel: String,
    onPrevious: (() -> Unit)?,
    onNext: () -> Unit,
    modifier: Modifier,
) {
    // Rises into place when it first appears (cook mode shows it once the screen settles).
    val shown = remember { MutableTransitionState(false) }.apply { targetState = true }
    AnimatedVisibility(shown, modifier, enter = fadeIn(tween(250)) + slideInVertically(tween(300)) { it / 2 } + scaleIn(tween(300), initialScale = 0.9f)) {
        ToolbarContent(label, progress, nextLabel, onPrevious, onNext)
    }
}

@Composable
private fun ToolbarContent(label: String, progress: Float, nextLabel: String, onPrevious: (() -> Unit)?, onNext: () -> Unit) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp,
        shadowElevation = 3.dp,
    ) {
        Row(
            Modifier.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FilledTonalIconButton(onClick = { onPrevious?.invoke() }, enabled = onPrevious != null) {
                Icon(Tabler.ChevronLeft, contentDescription = "Previous")
            }
            Column(Modifier.width(120.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                LinearProgressIndicator(progress = { progress })
            }
            ExtendedFloatingActionButton(
                onClick = onNext,
                text = { Text(nextLabel) },
                icon = { Icon(Tabler.ChevronRight, contentDescription = null) },
                elevation = androidx.compose.material3.FloatingActionButtonDefaults.bottomAppBarFabElevation(),
            )
        }
    }
}

@Composable
actual fun GlassFab(label: String, systemImage: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier) {
    ExtendedFloatingActionButton(
        onClick = onClick,
        modifier = modifier,
        text = { Text(label) },
        icon = { Icon(icon, contentDescription = null) },
    )
}
