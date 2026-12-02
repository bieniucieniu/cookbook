package com.bieniucieniu.cookbook.mobile.ui.recipes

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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.bieniucieniu.cookbook.mobile.LocalShell
import com.bieniucieniu.cookbook.mobile.data.Prefs
import com.bieniucieniu.cookbook.mobile.data.RecipeRepository
import com.bieniucieniu.cookbook.mobile.domain.formatSpan
import com.bieniucieniu.cookbook.mobile.ui.common.IconLabel
import com.bieniucieniu.cookbook.mobile.ui.common.MarkdownText
import com.bieniucieniu.cookbook.mobile.ui.common.PageLoading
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
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * `/recipes/:id` on the web, list view: hero photo, title, times, description, the List / Cook
 * toggle and cooks stepper, "What you need" (a side column from expanded widths), and the lanes.
 */
@Composable
fun RecipeScreen(
    id: Int,
    onBack: (() -> Unit)?,
    onCook: (String?) -> Unit,
    onEdit: () -> Unit,
    onDeleted: () -> Unit,
    viewModel: RecipeViewModel = koinViewModel(key = "recipe-$id") { parametersOf(id) },
) {
    val state by viewModel.recipe.collectAsStateWithLifecycle()
    val catalog by viewModel.catalog.collectAsStateWithLifecycle()
    val cooks by viewModel.cooks.collectAsStateWithLifecycle()
    val checked by viewModel.checked.collectAsStateWithLifecycle()
    val canEdit by viewModel.canEdit.collectAsStateWithLifecycle()
    val prefs = koinInject<Prefs>()
    val sideBySide by prefs.sideBySide.collectAsStateWithLifecycle()
    val shell = LocalShell.current
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    val view = state.data
    val width = widthClass()

    val actions = buildList {
        if (canEdit && view != null) {
            add(GlassAction("share", "Share", "person.2", Tabler.Users, onClick = { sharing = true }))
            add(GlassAction("edit", "Edit", "pencil", Tabler.Pencil, onClick = onEdit))
            add(
                GlassAction(
                    "more", "More", "ellipsis", Tabler.Dots,
                    menu = listOf(GlassMenuItem("Delete recipe", { confirmDelete = true }, icon = Tabler.Trash, systemImage = "trash", destructive = true)),
                ),
            )
        }
    }
    Scaffold(topBar = { ScreenBar(title = view?.detail?.title ?: "Recipe", onBack = onBack, actions = actions) }) { padding ->
        when {
            view == null && state.error != null -> PageMessage(
                Tabler.AlertTriangle,
                "Recipe not found",
                detail = state.error?.userMessage(),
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
                    RecipeHeader(view, koinInject<RecipeRepository>()::photoUrl)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ViewToggle(cooking = false, onList = {}, onCook = { onCook(view.firstStep) })
                        Stepper(cooks ?: view.draft.cooks, viewModel::setCooks, 1..24, "cooks")
                    }
                    Button(onClick = { onCook(view.firstStep) }, shape = MaterialTheme.shapes.medium) {
                        Icon(Tabler.ChefHat, contentDescription = null, Modifier.size(ButtonDefaults.IconSize))
                        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                        Text("Start cooking")
                    }
                    HorizontalDivider()
                    if (width >= WidthClass.Expanded) {
                        Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                            WhatYouNeed(context, Modifier.width(320.dp))
                            Steps(view, context, sideBySide, prefs::setSideBySide, onCook, Modifier.weight(1f))
                        }
                    } else {
                        WhatYouNeed(context)
                        HorizontalDivider()
                        Steps(view, context, sideBySide, prefs::setSideBySide, onCook)
                    }
                }
            }
        }
    }

    if (confirmDelete && view != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete “${view.detail.title}”?") },
            text = { Text("This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        val error = viewModel.delete()
                        if (error == null) onDeleted() else shell.show(error)
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Keep") } },
        )
    }
    if (sharing) ShareSheet(id, onDismiss = { sharing = false })
}

@Composable
private fun RecipeHeader(view: RecipeView, photoUrl: (Int) -> String) {
    val detail = view.detail
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        detail.photos?.firstOrNull()?.let { photo ->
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
            if (detail.visibility.value == "private") IconLabel(Tabler.Lock, "Only you")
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
        view.lanes.forEachIndexed { index, lane ->
            if (index > 0) HorizontalDivider()
            LaneView(lane, view, sideBySide) { node, stepModifier ->
                StepView(
                    node,
                    context.copyWithoutChecks(),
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
private fun StepContext.copyWithoutChecks() = StepContext(view, catalog, cooks, checked, onToggle = null, onSpan = null)
