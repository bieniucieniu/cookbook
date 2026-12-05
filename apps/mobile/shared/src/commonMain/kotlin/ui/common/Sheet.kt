package com.bieniucieniu.cookbook.mobile.ui.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.dp
import com.bieniucieniu.cookbook.mobile.ui.glass.GlassAction
import com.bieniucieniu.cookbook.mobile.ui.icons.Tabler
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * A sheet's dialog window: full width and edge to edge (no system bar insets), so the sheet
 * reaches the bottom of the screen; [SheetFrame] pads for the bars itself.
 */
expect fun sheetDialogProperties(): DialogProperties

/** True inside a sheet destination: [ScreenBar][com.bieniucieniu.cookbook.mobile.ui.glass.ScreenBar] draws a [SheetHeader]. */
val LocalSheet = compositionLocalOf { false }

/**
 * The frame of a sheet destination, drawn inside the destination's dialog window, in one colour
 * from the grab handle down (`surfaceContainerLow`), so content must not paint its own background. Compact and
 * medium widths: a bottom sheet with a grab handle, dragged down to dismiss. Expanded widths: a
 * centred card. A tap outside dismisses. Dialog windows sit above the iOS glass views, so the
 * header is plain Compose ([SheetHeader]), not a native glass bar.
 */
@Composable
fun SheetFrame(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val wide = widthClass().atLeastExpanded
    val shown = remember { MutableTransitionState(false) }.apply { targetState = true }
    val drag = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val dismissAt = with(LocalDensity.current) { 120.dp.toPx() }
    Box(
        Modifier.fillMaxSize().clickable(interactionSource = null, indication = null, onClick = onDismiss),
        contentAlignment = if (wide) Alignment.Center else Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            shown,
            enter = if (wide) fadeIn() + scaleIn(initialScale = 0.95f) else slideInVertically { it },
        ) {
            val shape = if (wide) MaterialTheme.shapes.extraLarge else RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            val size = if (wide) {
                Modifier.widthIn(max = 560.dp).fillMaxWidth().fillMaxHeight(0.85f)
            } else {
                Modifier.statusBarsPadding().padding(top = 24.dp).fillMaxWidth().fillMaxHeight()
            }
            Surface(
                size
                    .offset { IntOffset(0, drag.value.roundToInt()) }
                    // Swallow taps so only the area outside the sheet dismisses it.
                    .clickable(interactionSource = null, indication = null, onClick = {}),
                shape = shape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                // The surface runs under the navigation bar; its content stays above it.
                Column(Modifier.navigationBarsPadding()) {
                    if (!wide) {
                        Box(
                            Modifier.fillMaxWidth().draggable(
                                orientation = Orientation.Vertical,
                                state = rememberDraggableState { delta ->
                                    scope.launch { drag.snapTo((drag.value + delta).coerceAtLeast(0f)) }
                                },
                                onDragStopped = {
                                    if (drag.value > dismissAt) onDismiss() else drag.animateTo(0f)
                                },
                            ).padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier.size(width = 32.dp, height = 4.dp)
                                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f), RoundedCornerShape(2.dp)),
                            )
                        }
                    }
                    CompositionLocalProvider(LocalSheet provides true, content = content)
                }
            }
        }
    }
}

/**
 * A sheet's title row: a close button, the title, and [actions] as plain buttons (no menus).
 * [onClose] null hides the close button.
 */
@Composable
fun SheetHeader(title: String, onClose: (() -> Unit)?, actions: List<GlassAction> = emptyList()) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onClose != null) {
            IconButton(onClick = onClose) { Icon(Tabler.X, contentDescription = "Close") }
        }
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
        )
        actions.forEach { action ->
            if (action.prominent) {
                Button(onClick = action.onClick) { Text(action.label) }
            } else {
                IconButton(onClick = action.onClick) { Icon(action.icon, contentDescription = action.label) }
            }
        }
    }
}
