package com.bieniucieniu.cookbook.mobile.feature.recipes.list

import com.bieniucieniu.cookbook.api.client.models.RecipeVisibility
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
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.bieniucieniu.cookbook.mobile.ui.common.PageTransition
import com.bieniucieniu.cookbook.mobile.ui.common.appear
import com.bieniucieniu.cookbook.mobile.ui.common.phase
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bieniucieniu.cookbook.api.client.models.RecipeListItem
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

/** `/` on the web: a grid of recipe rows, two columns on medium widths, three from expanded. */
@Composable
fun RecipeListScreen(
    onOpen: (Long) -> Unit,
    onNew: () -> Unit,
    onSettings: () -> Unit,
    viewModel: RecipeListViewModel = koinViewModel(),
) {
    val state by viewModel.recipes.collectAsStateWithLifecycle()
    val signedIn by viewModel.signedIn.collectAsStateWithLifecycle()
    val loggingIn by viewModel.loggingIn.collectAsStateWithLifecycle()
    val width = widthClass()
    val columns = when {
        width >= WidthClass.Expanded -> 3
        width == WidthClass.Medium -> 2
        else -> 1
    }
    Scaffold(
        topBar = {
            val settings = GlassAction(id = "settings", label = "Settings", systemImage = "gearshape", icon = Tabler.Settings, onClick = onSettings)
            val newRecipe = GlassAction(id = "new", label = "New recipe", systemImage = "plus", icon = Tabler.Plus, onClick = onNew, prominent = true)
            val login = GlassAction(
                id = "login",
                label = if (loggingIn) "Logging in…" else "Log in",
                systemImage = "person.crop.circle",
                icon = Tabler.UserCircle,
                onClick = { if (!loggingIn) viewModel.login() },
            )
            ScreenBar(title = "Cookbook", actions = if (signedIn) listOf(settings, newRecipe) else listOf(login, settings))
        },
    ) { padding ->
        PageTransition(state, { it.phase() }) { shown ->
            val recipes = shown.data
            when {
                recipes == null && shown.error != null -> PageMessage(
                    Tabler.AlertTriangle,
                    "Could not load recipes",
                    detail = shown.error.userMessage(),
                    error = true,
                    modifier = Modifier.padding(padding),
                    action = { TextButton(onClick = viewModel::refresh) { Text("Try again") } },
                )
                recipes == null -> PageLoading(Modifier.padding(padding))
                else -> PullToRefreshBox(
                    isRefreshing = shown.loading,
                    onRefresh = viewModel::refresh,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    RecipeGrid(recipes, columns, padding, width, signedIn, onOpen)
                }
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
    signedIn: Boolean,
    onOpen: (Long) -> Unit,
) {
    val direction = LocalLayoutDirection.current
    // Rows rise in, one after another, when the list first shows; rows scrolled to later do not.
    var revealing by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(600)
        revealing = false
    }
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
        // animateItem: rows added, removed, or reordered by a refresh fade and slide into place.
        itemsIndexed(recipes, key = { _, recipe -> recipe.id }) { index, recipe ->
            RecipeRow(recipe, onClick = { onOpen(recipe.id) }, Modifier.animateItem().appear(index, revealing))
        }
    }
}

/** The web's `RecipeRow`: a colored chef-hat tile, the title, and time / hands-on / privacy labels. */
@Composable
private fun RecipeRow(recipe: RecipeListItem, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val (tile, onTile) = when ((recipe.id % 3).toInt()) {
        0 -> colors.primaryContainer to colors.onPrimaryContainer
        1 -> colors.secondaryContainer to colors.onSecondaryContainer
        else -> colors.tertiaryContainer to colors.onTertiaryContainer
    }
    Row(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(colors.surface)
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
                if (recipe.visibility == RecipeVisibility.Private) IconLabel(Tabler.Lock, "Only you")
            }
        }
    }
}
