package com.bieniucieniu.cookbook.mobile.ui.glass

import androidx.compose.foundation.layout.Arrangement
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

@Composable
internal actual fun PlatformTopBar(title: String, onBack: (() -> Unit)?, actions: List<GlassAction>) {
    TopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) { Icon(Tabler.ArrowLeft, contentDescription = "Back") }
            }
        },
        actions = {
            actions.forEach { action ->
                if (action.prominent) {
                    Button(onClick = action.onClick, modifier = Modifier.padding(horizontal = 4.dp)) {
                        Icon(action.icon, contentDescription = null)
                        Text(action.label, Modifier.padding(start = 8.dp))
                    }
                } else {
                    IconButton(onClick = action.onClick) { Icon(action.icon, contentDescription = action.label) }
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer),
    )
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
    Surface(
        modifier = modifier,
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
