package com.bieniucieniu.cookbook.mobile.ui.recipes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bieniucieniu.cookbook.mobile.ui.glass.GlassButton
import com.bieniucieniu.cookbook.mobile.ui.glass.GlassTopBar
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Stub detail screen: title, description, notes, and a placeholder action. */
@Composable
fun RecipeDetailScreen(
    id: String,
    onBack: () -> Unit,
    viewModel: RecipeDetailViewModel = koinViewModel(key = "recipe-$id") { parametersOf(id) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val title = (state as? LoadState.Loaded)?.value?.title ?: "Recipe"
    Scaffold(topBar = { GlassTopBar(title = title, onBack = onBack) }) { padding ->
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            when (val s = state) {
                LoadState.Loading -> CircularProgressIndicator(Modifier.padding(padding))
                is LoadState.Failed -> Text(s.message, Modifier.padding(padding))
                // Padding inside the scroll, so content scrolls under the (glass) top bar.
                is LoadState.Loaded -> Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(s.value.title, style = MaterialTheme.typography.headlineSmall)
                    if (s.value.description.isNotBlank()) Text(s.value.description)
                    if (s.value.notes.isNotBlank()) Text(s.value.notes, style = MaterialTheme.typography.bodySmall)
                    Text("${s.value.nodes.size} steps", style = MaterialTheme.typography.labelLarge)
                    GlassButton(label = "Start cooking", systemImage = "flame", prominent = true, onClick = {})
                }
            }
        }
    }
}
