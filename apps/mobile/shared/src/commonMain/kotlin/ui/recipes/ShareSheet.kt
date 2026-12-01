package com.bieniucieniu.cookbook.mobile.ui.recipes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.widthIn
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.bieniucieniu.cookbook.api.client.models.RecipeGrant
import com.bieniucieniu.cookbook.mobile.data.RecipeRepository
import com.bieniucieniu.cookbook.mobile.ui.common.atLeastExpanded
import com.bieniucieniu.cookbook.mobile.ui.common.userMessage
import com.bieniucieniu.cookbook.mobile.ui.common.widthClass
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

/** The web's `ShareSheet`: a bottom sheet on phones, a dialog-sized side panel on wide screens. */
@Composable
fun ShareSheet(id: Int, onDismiss: () -> Unit, viewModel: ShareViewModel = koinViewModel(key = "share-$id") { parametersOf(id) }) {
    LaunchedEffect(id) { viewModel.load() }
    if (widthClass().atLeastExpanded) {
        Dialog(onDismissRequest = onDismiss) {
            Surface(shape = MaterialTheme.shapes.extraLarge, modifier = Modifier.widthIn(max = 480.dp)) {
                ShareContent(viewModel, Modifier.padding(24.dp))
            }
        }
    } else {
        ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            ShareContent(viewModel, Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp).navigationBarsPadding())
        }
    }
}

@Composable
private fun ShareContent(viewModel: ShareViewModel, modifier: Modifier) {
    val grants by viewModel.grants.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    var email by remember { mutableStateOf("") }
    var write by remember { mutableStateOf(false) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Share", style = MaterialTheme.typography.headlineSmall)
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
