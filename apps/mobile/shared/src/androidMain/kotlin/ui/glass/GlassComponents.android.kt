package com.bieniucieniu.cookbook.mobile.ui.glass

import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@OptIn(ExperimentalMaterial3Api::class)
@Composable
actual fun GlassTopBar(
    title: String,
    modifier: Modifier,
    onBack: (() -> Unit)?,
    actions: List<GlassAction>,
) {
    CenterAlignedTopAppBar(
        title = { Text(title) },
        modifier = modifier,
        navigationIcon = {
            if (onBack != null) TextButton(onClick = onBack) { Text("Back") }
        },
        actions = {
            actions.forEach { action ->
                TextButton(onClick = action.onClick) { Text(action.label) }
            }
        },
    )
}

@Composable
actual fun GlassButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier,
    systemImage: String?,
    prominent: Boolean,
) {
    if (prominent) {
        Button(onClick = onClick, modifier = modifier) { Text(label) }
    } else {
        FilledTonalButton(onClick = onClick, modifier = modifier) { Text(label) }
    }
}
