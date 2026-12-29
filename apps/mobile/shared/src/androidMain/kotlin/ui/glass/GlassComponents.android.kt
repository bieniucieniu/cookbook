package com.bieniucieniu.cookbook.mobile.ui.glass

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
            actions.forEach { (id, label, _, icon, onClick, menu, prominent) ->
                val onClick = if (menu == null) onClick else ({ openMenu = id })
                // Each action anchors its own menu, so it opens under the button that was tapped.
                Box {
                    if (prominent) {
                        Button(onClick = onClick, modifier = Modifier.padding(horizontal = 4.dp)) {
                            Icon(icon, contentDescription = null)
                            Text(label, Modifier.padding(start = 8.dp))
                        }
                    } else {
                        IconButton(onClick = onClick) { Icon(icon, contentDescription = label) }
                    }
                    menu?.let { menu ->
                        ActionMenu(menu, expanded = openMenu == id, onDismiss = { openMenu = null })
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
        items.forEach { (label, onClick, selected, icon, _, enabled, destructive) ->
            val color = if (destructive) MaterialTheme.colorScheme.error else Color.Unspecified

            DropdownMenuItem(
                text = { Text(label, color = color) },
                enabled = enabled,
                onClick = {
                    onDismiss()
                    onClick()
                },
                leadingIcon = icon?.let {
                    {
                        Icon(
                            it,
                            contentDescription = null,
                            tint = if (destructive) color else LocalContentColor.current
                        )
                    }
                },
                trailingIcon = if (selected == true) {
                    { Icon(Tabler.Check, contentDescription = "Selected") }
                } else null,
            )
        }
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

    AnimatedVisibility(
        shown,
        modifier,
        enter = fadeIn(tween(250)) + slideInVertically(tween(300)) { it / 2 } + scaleIn(
            tween(300),
            initialScale = 0.9f
        )) {
        ToolbarContent(label, progress, nextLabel, onPrevious, onNext)
    }
}

@Composable
private fun ToolbarContent(
    label: String,
    progress: Float,
    nextLabel: String,
    onPrevious: (() -> Unit)?,
    onNext: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp,
        shadowElevation = 3.dp,
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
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
                elevation = FloatingActionButtonDefaults.bottomAppBarFabElevation(),
            )
        }
    }
}
