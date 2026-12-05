package com.bieniucieniu.cookbook.mobile.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bieniucieniu.cookbook.mobile.LocalShell
import com.bieniucieniu.cookbook.mobile.auth.Session
import com.bieniucieniu.cookbook.mobile.data.TextScale
import com.bieniucieniu.cookbook.mobile.data.ThemeChoice
import com.bieniucieniu.cookbook.mobile.ui.common.widthClass
import com.bieniucieniu.cookbook.mobile.ui.common.gutter
import com.bieniucieniu.cookbook.mobile.ui.glass.ScreenBar
import com.bieniucieniu.cookbook.mobile.ui.icons.Tabler
import org.koin.compose.viewmodel.koinViewModel

/** The account (log in, or the email and Log out), theme and text size, plus the API origin in debug builds. */
@Composable
fun SettingsScreen(onBack: () -> Unit, viewModel: SettingsViewModel = koinViewModel()) {
    val theme by viewModel.theme.collectAsStateWithLifecycle()
    val scale by viewModel.textScale.collectAsStateWithLifecycle()
    Scaffold(topBar = { ScreenBar(title = "Settings", onBack = onBack) }) { padding ->
        // imePadding: the origin field and its Use button stay above the keyboard.
        Box(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .padding(padding)
                    .padding(horizontal = widthClass().gutter, vertical = 16.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                AccountSection()
                Section("Appearance") {
                    Choice(
                        label = "Theme",
                        options = listOf(
                            Triple(ThemeChoice.Light, "Light", Tabler.Sun),
                            Triple(ThemeChoice.Dark, "Dark", Tabler.Moon),
                            Triple(ThemeChoice.System, "System", Tabler.DeviceDesktop),
                        ),
                        selected = theme,
                        onSelect = viewModel::setTheme,
                    )
                    Choice(
                        label = "Text size",
                        options = TextScale.entries.map { Triple(it, it.label, null) },
                        selected = scale,
                        onSelect = viewModel::setTextScale,
                    )
                }
                if (viewModel.apiEditable) ApiSection(viewModel)
            }
        }
    }
}

@Composable
private fun AccountSection() {
    val shell = LocalShell.current
    val session by shell.session.collectAsStateWithLifecycle()
    val loggingIn by shell.loggingIn.collectAsStateWithLifecycle()
    when (val s = session) {
        is Session.SignedIn -> Section("Account") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Tabler.UserCircle, contentDescription = null)
                Text(s.me.email, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = shell::logout) {
                    Icon(Tabler.Logout, contentDescription = null, Modifier.padding(end = 8.dp))
                    Text("Log out")
                }
            }
        }
        Session.SignedOut -> Section("Account") {
            Text(
                "Log in to write and edit recipes.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = shell::login, enabled = !loggingIn) {
                Icon(Tabler.UserCircle, contentDescription = null, Modifier.padding(end = 8.dp))
                Text(if (loggingIn) "Logging in…" else "Log in")
            }
        }
        Session.Unknown -> Unit
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        content()
    }
}

@Composable
private fun <T> Choice(label: String, options: List<Triple<T, String, ImageVector?>>, selected: T, onSelect: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, (value, text, icon) ->
                SegmentedButton(
                    selected = value == selected,
                    onClick = { onSelect(value) },
                    shape = SegmentedButtonDefaults.itemShape(index, options.size),
                    icon = {
                        if (value == selected || icon == null) {
                            SegmentedButtonDefaults.Icon(value == selected)
                        } else {
                            Icon(icon, contentDescription = null, Modifier.padding(end = 2.dp))
                        }
                    },
                ) { Text(text, maxLines = 1) }
            }
        }
    }
}

/** Debug builds only: point the app at another API without rebuilding it. */
@Composable
private fun ApiSection(viewModel: SettingsViewModel) {
    val session by LocalShell.current.session.collectAsStateWithLifecycle()
    val switching by viewModel.switching.collectAsStateWithLifecycle()
    var input by rememberSaveable { mutableStateOf(viewModel.apiOrigin) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    // Pending switch waiting for confirmation: the origin, or "" for the build default.
    var confirm by rememberSaveable { mutableStateOf<String?>(null) }
    val overridden = viewModel.apiOrigin != viewModel.buildDefault
    val canUse = !switching && input.trim().trimEnd('/') != viewModel.apiOrigin

    fun request(target: String?) {
        error = null
        if (session is Session.SignedIn) confirm = target ?: "" else error = viewModel.switchApi(target)
    }

    Section("Developer") {
        Text(
            "API origin for this debug build. Switching signs you out and clears cached recipes.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (viewModel.apiPresets.size > 1) {
            Column(Modifier.selectableGroup()) {
                viewModel.apiPresets.forEachIndexed { index, preset ->
                    val isDefault = index == 0
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = preset == viewModel.apiOrigin,
                                enabled = !switching,
                                role = Role.RadioButton,
                                onClick = {
                                    if (preset != viewModel.apiOrigin) {
                                        input = preset
                                        request(if (isDefault) null else preset)
                                    }
                                },
                            )
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RadioButton(selected = preset == viewModel.apiOrigin, onClick = null, enabled = !switching)
                        Column {
                            Text(preset, style = MaterialTheme.typography.bodyLarge)
                            if (isDefault) {
                                Text("Build default", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
        OutlinedTextField(
            value = input,
            onValueChange = {
                input = it
                error = null
            },
            label = { Text("API origin") },
            singleLine = true,
            isError = error != null,
            supportingText = {
                Text(error ?: "Build default: ${viewModel.buildDefault}. iOS allows plain http only on the local network.")
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done, autoCorrectEnabled = false),
            keyboardActions = KeyboardActions(onDone = { if (canUse) request(input) }),
            enabled = !switching,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { request(input) }, enabled = canUse) { Text(if (switching) "Switching…" else "Use") }
            if (overridden) {
                OutlinedButton(onClick = { request(null) }, enabled = !switching) { Text("Reset to default") }
            }
        }
    }

    confirm?.let { target ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Switch API?") },
            text = { Text("You will be signed out of ${viewModel.apiOrigin} and cached recipes will be cleared.") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    error = viewModel.switchApi(target.ifEmpty { null })
                }) { Text("Switch") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } },
        )
    }
}
