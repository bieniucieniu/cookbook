package com.bieniucieniu.cookbook.mobile.ui.recipes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bieniucieniu.cookbook.api.client.models.RecipeListItem
import com.bieniucieniu.cookbook.mobile.LocalShell
import com.bieniucieniu.cookbook.mobile.auth.Session
import com.bieniucieniu.cookbook.mobile.domain.formatSpan
import com.bieniucieniu.cookbook.mobile.ui.common.IconLabel
import com.bieniucieniu.cookbook.mobile.ui.common.PageLoading
import com.bieniucieniu.cookbook.mobile.ui.common.PageMessage
import com.bieniucieniu.cookbook.mobile.ui.common.WidthClass
import com.bieniucieniu.cookbook.mobile.ui.common.gutter
import com.bieniucieniu.cookbook.mobile.ui.common.userMessage
import com.bieniucieniu.cookbook.mobile.ui.common.widthClass
import com.bieniucieniu.cookbook.mobile.ui.glass.GlassAction
import com.bieniucieniu.cookbook.mobile.ui.glass.ScreenBar
import com.bieniucieniu.cookbook.mobile.ui.icons.Tabler
import org.koin.compose.viewmodel.koinViewModel

/**
 * `/` on the web: a grid of recipe rows, 1 to 5 columns by width. In a two-pane layout it is the
 * list pane, always one column, with [selectedId] highlighted.
 */
@Composable
fun RecipeListScreen(
    selectedId: Int?,
    onOpen: (Int) -> Unit,
    onNew: () -> Unit,
    onSettings: () -> Unit,
    viewModel: RecipeListViewModel = koinViewModel(),
) {
    val state by viewModel.recipes.collectAsStateWithLifecycle()
    val session by LocalShell.current.session.collectAsStateWithLifecycle()
    val signedIn = session is Session.SignedIn
    val width = widthClass()
    // In a pane (expanded layouts) the list is narrow: one column.
    val columns = when {
        width >= WidthClass.Expanded -> 1
        width == WidthClass.Medium -> 2
        else -> 1
    }
    Scaffold(
        topBar = {
            val settings = GlassAction(id = "settings", label = "Settings", systemImage = "gearshape", icon = Tabler.Settings, onClick = onSettings)
            val newRecipe = GlassAction(id = "new", label = "New recipe", systemImage = "plus", icon = Tabler.Plus, onClick = onNew, prominent = true)
            ScreenBar(title = "Cookbook", actions = if (signedIn) listOf(settings, newRecipe) else listOf(settings))
        },
    ) { padding ->
        val recipes = state.data
        when {
            recipes == null && state.error != null -> PageMessage(
                Tabler.AlertTriangle,
                "Could not load recipes",
                detail = state.error?.userMessage(),
                error = true,
                modifier = Modifier.padding(padding),
                action = { TextButton(onClick = viewModel::refresh) { Text("Try again") } },
            )
            recipes == null -> PageLoading(Modifier.padding(padding))
            else -> PullToRefreshBox(
                isRefreshing = state.loading,
                onRefresh = viewModel::refresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                RecipeGrid(recipes, columns, padding, width, selectedId, signedIn, onOpen)
            }
        }
    }
}

@Composable
private fun RecipeGrid(
    recipes: List<RecipeListItem>,
    columns: Int,
    padding: PaddingValues,
    width: WidthClass,
    selectedId: Int?,
    signedIn: Boolean,
    onOpen: (Int) -> Unit,
) {
    val direction = LocalLayoutDirection.current
    // Top padding is content padding, so rows scroll under the (glass) top bar.
    val content = PaddingValues(
        start = padding.calculateStartPadding(direction) + width.gutter,
        end = padding.calculateEndPadding(direction) + width.gutter,
        top = padding.calculateTopPadding() + 8.dp,
        bottom = padding.calculateBottomPadding() + 16.dp,
    )
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        contentPadding = content,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text("Recipes", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(vertical = 12.dp))
        }
        if (recipes.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                PageMessage(
                    Tabler.ChefHat,
                    "No recipes yet",
                    detail = if (signedIn) "Start one with New recipe." else "Log in to write the first one.",
                )
            }
        }
        items(recipes, key = { it.id }) { recipe ->
            RecipeRow(recipe, selected = recipe.id == selectedId, onClick = { onOpen(recipe.id) })
        }
    }
}

/** The web's `RecipeRow`: a colored chef-hat tile, the title, and time / hands-on / privacy labels. */
@Composable
private fun RecipeRow(recipe: RecipeListItem, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val (tile, onTile) = when (recipe.id % 3) {
        0 -> colors.primaryContainer to colors.onPrimaryContainer
        1 -> colors.secondaryContainer to colors.onSecondaryContainer
        else -> colors.tertiaryContainer to colors.onTertiaryContainer
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(if (selected) colors.secondaryContainer else colors.surface)
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.size(56.dp).clip(MaterialTheme.shapes.large).background(tile), contentAlignment = Alignment.Center) {
            Icon(Tabler.ChefHat, contentDescription = null, tint = onTile)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(recipe.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconLabel(Tabler.Clock, formatSpan(recipe.elapsedMinSeconds, recipe.elapsedMaxSeconds))
                IconLabel(Tabler.HandStop, "${formatSpan(recipe.handsOnMinSeconds, recipe.handsOnMaxSeconds)} hands on")
                if (recipe.visibility.value == "private") IconLabel(Tabler.Lock, "Only you")
            }
        }
    }
}
