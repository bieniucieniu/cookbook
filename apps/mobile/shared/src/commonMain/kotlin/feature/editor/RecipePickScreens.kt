package com.bieniucieniu.cookbook.mobile.feature.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bieniucieniu.cookbook.mobile.domain.ItemKind
import com.bieniucieniu.cookbook.mobile.domain.addLink
import com.bieniucieniu.cookbook.mobile.domain.removeLink
import com.bieniucieniu.cookbook.mobile.domain.setIngredientRecipe
import com.bieniucieniu.cookbook.mobile.domain.setLinkNote
import com.bieniucieniu.cookbook.mobile.ui.common.PageLoading
import com.bieniucieniu.cookbook.mobile.ui.common.PagePhase
import com.bieniucieniu.cookbook.mobile.ui.common.PageTransition
import com.bieniucieniu.cookbook.mobile.ui.glass.ScreenBar
import com.bieniucieniu.cookbook.mobile.ui.icons.Tabler

/** Search over [RecipeOption] titles; blank shows all. */
private fun List<RecipeOption>.matching(query: String) =
    if (query.isBlank()) this else filter { it.title.contains(query.trim(), ignoreCase = true) }

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = query,
        onValueChange = onChange,
        label = { Text("Search recipes") },
        leadingIcon = { Icon(Tabler.Search, contentDescription = null) },
        singleLine = true,
        modifier = modifier.fillMaxWidth(),
    )
}

/**
 * "Can be made with" for one ingredient: pick the recipe that makes it, or none (always bought).
 * A pushed screen over the editor; [viewModel] is the editor's own, so the pick lands in its draft.
 * The pick applies to every step that uses the ingredient.
 */
@Composable
fun MakerScreen(ingredientId: Long, viewModel: EditorViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val recipes by viewModel.recipes.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    val current = state
    val name = current?.catalog?.name(ItemKind.Ingredient, ingredientId) ?: "Ingredient"
    Scaffold(topBar = { ScreenBar(title = "Make $name with", onBack = onBack) }) { padding ->
        PageTransition(state, { if (it == null) PagePhase.Loading else PagePhase.Content }) { current ->
            if (current == null) {
                PageLoading(Modifier.padding(padding))
                return@PageTransition
            }
            val picked = current.draft.nodes.firstNotNullOfOrNull { node ->
                node.ingredients.firstOrNull { it.ingredientId == ingredientId }?.recipeId
            }
            val pick = { recipeId: Long? ->
                viewModel.edit { it.setIngredientRecipe(ingredientId, recipeId) }
                onBack()
            }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
                item { SearchField(query, { query = it }, Modifier.padding(16.dp)) }
                item {
                    PickRow("Nothing: always bought", selected = picked == null) { pick(null) }
                    HorizontalDivider()
                }
                items(recipes.matching(query), key = { it.id }) { recipe ->
                    PickRow(recipe.title, selected = recipe.id == picked, Modifier.animateItem()) { pick(recipe.id) }
                }
            }
        }
    }
}

@Composable
private fun PickRow(title: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        leadingContent = { RadioButton(selected = selected, onClick = null) },
        modifier = modifier.clickable(onClick = onClick),
    )
}

/**
 * "Goes well with": the recipes linked to this one, each with a note, and a searchable list to
 * add more. A pushed screen over the editor, editing the editor's draft through [viewModel].
 */
@Composable
fun LinksScreen(viewModel: EditorViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val recipes by viewModel.recipes.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    Scaffold(topBar = { ScreenBar(title = "Goes well with", onBack = onBack) }) { padding ->
        PageTransition(state, { if (it == null) PagePhase.Loading else PagePhase.Content }) { current ->
            if (current == null) {
                PageLoading(Modifier.padding(padding))
                return@PageTransition
            }
            val links = current.draft.links
            val linked = links.map { it.recipeId }.toSet()
            val titleOf = { id: Long -> recipes.firstOrNull { it.id == id }?.title ?: "Recipe $id" }
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = padding.calculateTopPadding(),
                    bottom = padding.calculateBottomPadding() + 24.dp,
                ),
            ) {
                if (links.isEmpty()) {
                    item {
                        Text(
                            "No recipes yet. Add a side, a sauce, or bread from the list below.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
                items(links, key = { "link-${it.recipeId}" }) { link ->
                    Row(
                        // Added and removed links slide into place.
                    Modifier.animateItem().fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = link.note,
                            onValueChange = { note -> viewModel.edit { it.setLinkNote(link.recipeId, note) } },
                            label = { Text("${titleOf(link.recipeId)}: note") },
                            placeholder = { Text("Optional, like “for dipping”") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { viewModel.edit { it.removeLink(link.recipeId) } }) {
                            Icon(Tabler.Trash, contentDescription = "Remove ${titleOf(link.recipeId)}")
                        }
                    }
                }
                item {
                    HorizontalDivider(Modifier.padding(top = 12.dp))
                    Text("Add a recipe", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp))
                    SearchField(query, { query = it }, Modifier.padding(horizontal = 16.dp))
                }
                items(recipes.filter { it.id !in linked }.matching(query), key = { "add-${it.id}" }) { recipe ->
                    ListItem(
                        headlineContent = { Text(recipe.title) },
                        leadingContent = { Icon(Tabler.Plus, contentDescription = null) },
                        modifier = Modifier.animateItem().clickable { viewModel.edit { it.addLink(recipe.id) } },
                    )
                }
            }
        }
    }
}
