package com.bieniucieniu.cookbook.mobile.feature.recipes.detail

import com.bieniucieniu.cookbook.api.client.models.RecipeVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.bieniucieniu.cookbook.mobile.data.Prefs
import com.bieniucieniu.cookbook.mobile.feature.recipes.RecipeView
import com.bieniucieniu.cookbook.mobile.feature.recipes.RecipeViewModel
import com.bieniucieniu.cookbook.mobile.feature.recipes.StepContext
import com.bieniucieniu.cookbook.mobile.feature.recipes.LaneView
import com.bieniucieniu.cookbook.mobile.feature.recipes.StepView
import com.bieniucieniu.cookbook.mobile.feature.recipes.WhatYouNeed
import com.bieniucieniu.cookbook.mobile.feature.recipes.MealPicks
import com.bieniucieniu.cookbook.mobile.feature.recipes.recipeViewModel
import com.bieniucieniu.cookbook.mobile.data.RecipeRepository
import com.bieniucieniu.cookbook.mobile.domain.formatSpan
import com.bieniucieniu.cookbook.mobile.ui.common.IconLabel
import com.bieniucieniu.cookbook.mobile.ui.common.MarkdownText
import com.bieniucieniu.cookbook.mobile.ui.common.PageLoading
import com.bieniucieniu.cookbook.mobile.ui.common.phase
import com.bieniucieniu.cookbook.mobile.ui.common.PageTransition
import com.bieniucieniu.cookbook.mobile.ui.common.PageMessage
import com.bieniucieniu.cookbook.mobile.ui.common.Stepper
import com.bieniucieniu.cookbook.mobile.ui.common.WidthClass
import com.bieniucieniu.cookbook.mobile.ui.common.gutter
import com.bieniucieniu.cookbook.mobile.ui.common.userMessage
import com.bieniucieniu.cookbook.mobile.ui.common.widthClass
import com.bieniucieniu.cookbook.mobile.ui.glass.GlassAction
import com.bieniucieniu.cookbook.mobile.ui.glass.GlassMenuItem
import com.bieniucieniu.cookbook.mobile.ui.glass.ScreenBar
import com.bieniucieniu.cookbook.mobile.ui.icons.Tabler
import com.bieniucieniu.cookbook.mobile.ui.theme.emphasized
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * `/recipes/:id` on the web, list view: hero photo, title, times, description, the cooks
 * stepper, Start cooking, "What you need" (a side column from expanded widths), and the lanes.
 */
@Composable
fun RecipeScreen(
    id: Long,
    onBack: () -> Unit,
    onCook: (String?) -> Unit,
    onEdit: () -> Unit,
    onSettings: () -> Unit,
    onOpenRecipe: (Long) -> Unit,
    viewModel: RecipeViewModel = recipeViewModel(id),
) {
    val state by viewModel.recipe.collectAsStateWithLifecycle()
    val catalog by viewModel.catalog.collectAsStateWithLifecycle()
    val cooks by viewModel.cooks.collectAsStateWithLifecycle()
    val checked by viewModel.checked.collectAsStateWithLifecycle()
    val canEdit by viewModel.canEdit.collectAsStateWithLifecycle()
    val make by viewModel.make.collectAsStateWithLifecycle()
    val meal by viewModel.meal.collectAsStateWithLifecycle()
    val picks = MealPicks(make, meal, viewModel::setMade, viewModel::setInMeal, onOpenRecipe)
    val prefs = koinInject<Prefs>()
    val repository = koinInject<RecipeRepository>()
    val sideBySide by prefs.sideBySide.collectAsStateWithLifecycle()
    val view = state.data
    val width = widthClass()

    val actions = buildList {
        if (canEdit && view != null) {
            add(GlassAction("settings", "Recipe settings", "gearshape", Tabler.Settings, onClick = onSettings))
            add(GlassAction("edit", "Edit", "pencil", Tabler.Pencil, onClick = onEdit))
        }
    }
    Scaffold(topBar = { ScreenBar(title = view?.detail?.title ?: "Recipe", onBack = onBack, actions = actions) }) { padding ->
        PageTransition(state, { it.phase() }) { shown ->
            val view = shown.data
            when {
                view == null && shown.error != null -> PageMessage(
                    Tabler.AlertTriangle,
                    "Recipe not found",
                    detail = shown.error?.userMessage(),
                    error = true,
                    modifier = Modifier.padding(padding),
                )
                view == null -> PageLoading(Modifier.padding(padding))
                else -> {
                    val context = StepContext(view, catalog, cooks ?: view.draft.cooks, checked, viewModel::toggle, onSpan = null)
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)
                            .padding(horizontal = width.gutter).padding(bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        RecipeHeader(view, repository::photoUrl)
                        FlowRow(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            itemVerticalAlignment = Alignment.CenterVertically,
                        ) {
                            Stepper(cooks ?: view.draft.cooks, viewModel::setCooks, 1..24, "portions", showLabel = false)
                            Button(onClick = { onCook(view.firstStep) }, shape = MaterialTheme.shapes.medium) {
                                Icon(Tabler.ChefHat, contentDescription = null, Modifier.size(ButtonDefaults.IconSize))
                                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                                Text("Start cooking")
                            }
                        }
                        HorizontalDivider()
                        if (width >= WidthClass.Expanded) {
                            Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                                WhatYouNeed(context, picks, Modifier.width(320.dp))
                                Steps(view, context, sideBySide, prefs::setSideBySide, onCook, Modifier.weight(1f))
                            }
                        } else {
                            WhatYouNeed(context, picks)
                            HorizontalDivider()
                            Steps(view, context, sideBySide, prefs::setSideBySide, onCook)
                        }
                    }
                }
            }
        }
    }

}

@Composable
private fun RecipeHeader(view: RecipeView, photoUrl: (Long) -> String) {
    val detail = view.detail
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        detail.photos.firstOrNull()?.let { photo ->
            AsyncImage(
                model = photoUrl(photo.id),
                contentDescription = photo.alt,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().aspectRatio(21f / 9f).heightIn(max = 320.dp)
                    .clip(MaterialTheme.shapes.extraLarge),
            )
        }
        val title = MaterialTheme.typography.headlineLarge
        Text(detail.title, style = title, fontWeight = title.fontWeight.emphasized())
        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            IconLabel(Tabler.Clock, formatSpan(detail.elapsedMinSeconds, detail.elapsedMaxSeconds))
            IconLabel(Tabler.HandStop, "${formatSpan(detail.handsOnMinSeconds, detail.handsOnMaxSeconds)} hands on")
            if (detail.visibility == RecipeVisibility.Private) IconLabel(Tabler.Lock, "Only you")
        }
        MarkdownText(detail.description)
    }
}

@Composable
private fun Steps(
    view: RecipeView,
    context: StepContext,
    sideBySide: Boolean,
    onSideBySide: (Boolean) -> Unit,
    onCook: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasParallel = view.lanes.any { it.size > 1 }
    Column(modifier.widthIn(max = 800.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text("Steps", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            if (hasParallel) {
                FilterChip(
                    selected = sideBySide,
                    onClick = { onSideBySide(!sideBySide) },
                    label = { Text("Side by side") },
                    leadingIcon = { Icon(Tabler.Columns, contentDescription = null) },
                )
            }
        }
        // Overview steps are read-only: no check marks, no span timers.
        val overview = StepContext(view, context.catalog, context.cooks, context.checked, onToggle = null, onSpan = null)
        view.lanes.forEachIndexed { index, lane ->
            if (index > 0) HorizontalDivider()
            LaneView(lane, view, sideBySide) { node, stepModifier ->
                StepView(
                    node,
                    overview,
                    large = false,
                    modifier = stepModifier,
                    action = {
                        FilledTonalIconButton(onClick = { onCook(node.key) }) {
                            Icon(Tabler.ChefHat, contentDescription = "Cook this step")
                        }
                    },
                )
            }
        }
        if (view.lanes.isEmpty()) {
            Box(Modifier.padding(PaddingValues(vertical = 24.dp))) {
                Text("No steps yet.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Medium)
            }
        }
    }
}

/** In the list view only the aside is checkable; steps show plain rows. */
