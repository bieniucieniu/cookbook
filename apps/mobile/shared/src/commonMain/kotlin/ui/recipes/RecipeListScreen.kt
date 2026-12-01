package com.bieniucieniu.cookbook.mobile.ui.recipes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bieniucieniu.cookbook.mobile.ui.glass.GlassAction
import com.bieniucieniu.cookbook.mobile.ui.glass.GlassButton
import com.bieniucieniu.cookbook.mobile.ui.glass.GlassTopBar
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun RecipeListScreen(onOpen: (String) -> Unit, viewModel: RecipeListViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            GlassTopBar(
                title = "Recipes",
                actions = listOf(
                    GlassAction(id = "refresh", label = "Refresh", systemImage = "arrow.clockwise", onClick = viewModel::refresh),
                ),
            )
        },
    ) { padding ->
        // The list ignores the top padding as a layout bound and uses it as content padding,
        // so rows scroll under the (glass) top bar.
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            when (val s = state) {
                LoadState.Loading -> CircularProgressIndicator(Modifier.padding(padding))
                is LoadState.Failed -> Column(
                    modifier = Modifier.padding(padding),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(s.message, style = MaterialTheme.typography.bodyMedium)
                    GlassButton(label = "Retry", systemImage = "arrow.clockwise", prominent = true, onClick = viewModel::refresh)
                }
                is LoadState.Loaded -> if (s.value.isEmpty()) {
                    Text("No recipes yet", Modifier.padding(padding))
                } else {
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
                        items(s.value, key = { it.id }) { recipe ->
                            ListItem(
                                headlineContent = { Text(recipe.title) },
                                supportingContent = { Text("Serves ${recipe.cooks} · ${recipe.elapsedMinSeconds / 60} min") },
                                modifier = Modifier.clickable { onOpen(recipe.id.toString()) },
                            )
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }
}
