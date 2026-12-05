package com.bieniucieniu.cookbook.mobile.ui.recipes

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
import androidx.compose.runtime.LaunchedEffect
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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.bieniucieniu.cookbook.api.client.models.RecipeGrant
import com.bieniucieniu.cookbook.mobile.LocalShell
import com.bieniucieniu.cookbook.mobile.data.RecipeRepository
import com.bieniucieniu.cookbook.mobile.ui.common.gutter
import com.bieniucieniu.cookbook.mobile.ui.common.userMessage
import com.bieniucieniu.cookbook.mobile.ui.common.widthClass
import com.bieniucieniu.cookbook.mobile.ui.glass.ScreenBar
import com.bieniucieniu.cookbook.mobile.ui.icons.Tabler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Who can see or edit one recipe. Only the owner can list grants, so null means "not yours". */
class ShareViewModel(private val id: Int, private val repository: RecipeRepository) : ViewModel() {
    private val _grants = MutableStateFlow<List<RecipeGrant>?>(null)
    val grants: StateFlow<List<RecipeGrant>?> = _grants.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun load() {
        viewModelScope.launch {
            _grants.value = try {
                repository.grants(id)
            } catch (e: Exception) {
                _error.value = e.userMessage()
                null
            }
        }
    }

    fun share(email: String, write: Boolean) {
        viewModelScope.launch {
            try {
                _grants.value = repository.grant(id, email, write)
                _error.value = null
            } catch (e: Exception) {
                _error.value = "Could not share: ${e.userMessage()}"
            }
        }
    }

    fun revoke(userId: Int) {
        viewModelScope.launch {
            try {
                repository.revoke(id, userId)
                _grants.value = _grants.value?.filterNot { it.userId == userId }
            } catch (e: Exception) {
                _error.value = "Could not remove access: ${e.userMessage()}"
            }
        }
    }
}

/**
 * Settings for one recipe the user owns: who it is shared with (the web's `ShareSheet`) and
 * deleting it.
 */
@Composable
fun RecipeSettingsScreen(
    id: Int,
    onBack: () -> Unit,
    onDeleted: () -> Unit,
    share: ShareViewModel = koinViewModel(key = "share-$id") { parametersOf(id) },
    recipe: RecipeViewModel = koinViewModel(key = "recipe-$id") { parametersOf(id) },
) {
    LaunchedEffect(id) { share.load() }
    val state by recipe.recipe.collectAsStateWithLifecycle()
    val title = state.data?.detail?.title
    val shell = LocalShell.current
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf(false) }
    Scaffold(topBar = { ScreenBar(title = "Recipe settings", onBack = onBack) }) { padding ->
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
                title?.let { Text(it, style = MaterialTheme.typography.headlineSmall) }
                Section("Collaborators") { ShareContent(share) }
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
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(if (title != null) "Delete “$title”?" else "Delete recipe?") },
            text = { Text("This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        val error = recipe.delete()
                        if (error == null) onDeleted() else shell.show(error)
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Keep") } },
        )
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
private fun ShareContent(viewModel: ShareViewModel) {
    val grants by viewModel.grants.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    var email by remember { mutableStateOf("") }
    var write by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("People with access", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val list = grants.orEmpty()
        if (list.isEmpty()) Text("Only you.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        list.forEach { grant ->
            ListItem(
                headlineContent = { Text(grant.email) },
                supportingContent = { Text(if (grant.permission.value == "write") "Can edit" else "Can view") },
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
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    }
}
