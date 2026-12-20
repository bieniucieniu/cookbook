package com.bieniucieniu.cookbook.mobile.feature.recipes.settings

import com.bieniucieniu.cookbook.api.client.models.RecipePermission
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bieniucieniu.cookbook.mobile.domain.Visibility
import com.bieniucieniu.cookbook.mobile.ui.common.gutter
import com.bieniucieniu.cookbook.mobile.ui.common.widthClass
import com.bieniucieniu.cookbook.mobile.ui.common.FormPage
import com.bieniucieniu.cookbook.mobile.ui.common.Section
import com.bieniucieniu.cookbook.mobile.ui.glass.ScreenBar
import com.bieniucieniu.cookbook.mobile.ui.icons.Tabler
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Settings for one recipe the user owns: who can see it, who it is shared with (the web's
 * `ShareSheet`) and deleting it.
 */
@Composable
fun RecipeSettingsScreen(
    id: Long,
    onBack: () -> Unit,
    onDeleted: () -> Unit,
    viewModel: RecipeSettingsViewModel = koinViewModel(key = "recipe-settings-$id") { parametersOf(id) },
) {
    val title by viewModel.title.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf(false) }
    Scaffold(topBar = { ScreenBar(title = "Recipe settings", onBack = onBack) }) { padding ->
        FormPage(padding) {
            title?.let { Text(it, style = MaterialTheme.typography.headlineSmall) }
            Section("Visibility") { VisibilityContent(viewModel) }
            Section("Collaborators") { ShareContent(viewModel) }
            Section("Danger zone") {
                Text(
                    "Deleting removes the recipe for everyone it is shared with. This cannot be undone.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = { confirmDelete = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Icon(Tabler.Trash, contentDescription = null, Modifier.padding(end = 8.dp))
                    Text("Delete recipe")
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(if (title != null) "Delete “$title”?" else "Delete recipe?") },
            text = { Text("This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch { if (viewModel.delete()) onDeleted() }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Keep") } },
        )
    }
}

@Composable
private fun VisibilityContent(viewModel: RecipeSettingsViewModel) {
    val visibility by viewModel.visibility.collectAsStateWithLifecycle()
    val saving by viewModel.savingVisibility.collectAsStateWithLifecycle()
    Text(
        when (visibility) {
            Visibility.Private -> "Only you and the people you share it with can see this recipe."
            Visibility.Public -> "Anyone can find and view this recipe."
            null -> "Loading…"
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = visibility == Visibility.Public,
            onClick = { viewModel.setVisibility(Visibility.Public) },
            enabled = visibility != null && !saving,
            label = { Text("Everyone") },
            leadingIcon = { Icon(Tabler.World, null, Modifier.size(18.dp)) },
        )
        FilterChip(
            selected = visibility == Visibility.Private,
            onClick = { viewModel.setVisibility(Visibility.Private) },
            enabled = visibility != null && !saving,
            label = { Text("Only me") },
            leadingIcon = { Icon(Tabler.Lock, null, Modifier.size(18.dp)) },
        )
    }
}

@Composable
private fun ShareContent(viewModel: RecipeSettingsViewModel) {
    val state by viewModel.share.collectAsStateWithLifecycle()
    var email by remember { mutableStateOf("") }
    var write by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("People with access", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val list = state.grants.orEmpty()
        if (!state.loading && list.isEmpty()) Text("Only you.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        list.forEach { grant ->
            ListItem(
                headlineContent = { Text(grant.email) },
                supportingContent = { Text(if (grant.permission == RecipePermission.Write) "Can edit" else "Can view") },
                trailingContent = {
                    FilledTonalIconButton(onClick = { viewModel.revoke(grant.userId) }) {
                        Icon(Tabler.Trash, contentDescription = "Remove ${grant.email}")
                    }
                },
            )
        }
        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("Email") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !write, onClick = { write = false }, label = { Text("Can view") })
            FilterChip(selected = write, onClick = { write = true }, label = { Text("Can edit") })
            Button(
                onClick = {
                    viewModel.share(email, write)
                    email = ""
                },
                enabled = email.contains('@'),
                modifier = Modifier.weight(1f, fill = false),
            ) { Text("Share") }
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    }
}
