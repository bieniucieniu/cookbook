package com.bieniucieniu.cookbook.mobile.feature.editor

import com.bieniucieniu.cookbook.mobile.feature.recipes.icon
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.bieniucieniu.cookbook.mobile.domain.ItemKind
import com.bieniucieniu.cookbook.mobile.domain.PlacementCheck
import com.bieniucieniu.cookbook.mobile.domain.Relation
import com.bieniucieniu.cookbook.mobile.domain.RowMode
import com.bieniucieniu.cookbook.mobile.domain.SummaryLine
import com.bieniucieniu.cookbook.mobile.domain.Visibility
import com.bieniucieniu.cookbook.mobile.domain.canPlace
import com.bieniucieniu.cookbook.mobile.domain.formatAmount
import com.bieniucieniu.cookbook.mobile.domain.formatDuration
import com.bieniucieniu.cookbook.mobile.domain.roughSeconds
import com.bieniucieniu.cookbook.mobile.domain.rowMode
import com.bieniucieniu.cookbook.mobile.domain.stepSeconds
import com.bieniucieniu.cookbook.mobile.ui.common.IconLabel
import com.bieniucieniu.cookbook.mobile.ui.common.PageLoading
import com.bieniucieniu.cookbook.mobile.ui.common.PagePhase
import com.bieniucieniu.cookbook.mobile.ui.common.PageTransition
import com.bieniucieniu.cookbook.mobile.ui.common.StepNumber
import com.bieniucieniu.cookbook.mobile.ui.common.Stepper
import com.bieniucieniu.cookbook.mobile.ui.common.WidthClass
import com.bieniucieniu.cookbook.mobile.ui.common.widthClass
import com.bieniucieniu.cookbook.mobile.ui.glass.GlassAction
import com.bieniucieniu.cookbook.mobile.ui.glass.ScreenBar
import com.bieniucieniu.cookbook.mobile.ui.icons.Tabler
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import androidx.compose.foundation.clickable
import androidx.compose.material3.ListItem
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import org.koin.core.parameter.parametersOf

/**
 * `/recipes/new` and `/recipes/:id/edit` on the web. Expanded widths: summary and the selected
 * step side by side. Phones: the summary, or the selected step with "‹ Summary" to go back.
 */
@Composable
fun EditorScreen(
    id: Long?,
    onClose: () -> Unit,
    onSaved: (Long) -> Unit,
    onSettings: (Long) -> Unit,
    /** Opens the "Can be made with" picker for an ingredient (a pushed screen). */
    onPickMaker: (ingredientId: Long) -> Unit,
    /** Opens "Goes well with" (a pushed screen). */
    onLinks: () -> Unit,
    viewModel: EditorViewModel = editorViewModel(id),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val selection by viewModel.selection.collectAsStateWithLifecycle()
    val saving by viewModel.saving.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val expanded = widthClass() >= WidthClass.Expanded

    val actions = buildList {
        if (id != null) add(GlassAction("settings", "Recipe settings", "gearshape", Tabler.Settings, onClick = { onSettings(id) }))
        add(
            GlassAction(
                "save",
                if (saving) "Saving…" else "Save",
                "square.and.arrow.down",
                Tabler.DeviceFloppy,
                prominent = true,
                onClick = {
                    if (!saving) {
                        scope.launch { viewModel.save()?.let(onSaved) }
                    }
                },
            ),
        )
    }
    Scaffold(
        topBar = { ScreenBar(title = if (id == null) "New recipe" else "Edit recipe", onBack = onClose, actions = actions) },
    ) { padding ->
        PageTransition(state, { if (it == null) PagePhase.Loading else PagePhase.Content }) { current ->
            if (current == null) {
                PageLoading(Modifier.padding(padding))
                return@PageTransition
            }
            val summary = @Composable { modifier: Modifier -> SummaryPanel(current, viewModel, modifier) }
            val detail = @Composable { modifier: Modifier ->
                when (val s = selection) {
                    Selection.Summary -> if (expanded) DetailsPane(current, viewModel, onLinks, modifier) else summary(modifier)
                    Selection.Details -> DetailsPane(current, viewModel, onLinks, modifier)
                    is Selection.Step -> StepEditor(current, s.key, viewModel, onPickMaker, modifier)
                }
            }
            val inner = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding).padding(16.dp).padding(bottom = 48.dp)
            if (expanded) {
                Row(Modifier.fillMaxSize()) {
                    Box(Modifier.width(400.dp).fillMaxHeight()) { summary(inner) }
                    VerticalDivider()
                    Box(Modifier.weight(1f).fillMaxHeight()) { detail(inner) }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    if (selection != Selection.Summary) {
                        TextButton(
                            onClick = { viewModel.select(Selection.Summary) },
                            modifier = Modifier.padding(top = padding.calculateTopPadding()).padding(horizontal = 8.dp),
                        ) {
                            Icon(Tabler.ChevronLeft, contentDescription = null)
                            Text("Summary")
                        }
                        detail(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).padding(bottom = 48.dp))
                    } else {
                        summary(inner)
                    }
                }
            }
        }
    }
}

/**
 * The editor's view model for recipe [id] (null: new) in [owner]'s store. The editor's own
 * screens (the maker and links pickers) pass the editor's owner, so they edit the same draft.
 */
@Composable
fun editorViewModel(
    id: Long?,
    owner: ViewModelStoreOwner = checkNotNull(LocalViewModelStoreOwner.current) { "No ViewModelStoreOwner" },
): EditorViewModel = koinViewModel(viewModelStoreOwner = owner, key = "editor-${id ?: "new"}") { parametersOf(id) }

/** A text field that reads as part of the page, not a form box (the web's inline inputs). */
@Composable
internal fun InlineField(value: String, onChange: (String) -> Unit, placeholder: String, style: androidx.compose.ui.text.TextStyle, modifier: Modifier = Modifier) {
    TextField(
        value = value,
        onValueChange = onChange,
        placeholder = { Text(placeholder, style = style) },
        textStyle = style,
        modifier = modifier.fillMaxWidth(),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
        ),
    )
}

@Composable
private fun SummaryPanel(state: EditorState, viewModel: EditorViewModel, modifier: Modifier) {
    val draft = state.draft
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        InlineField(draft.title, { title -> viewModel.edit { it.copy(title = title) } }, "Recipe name, e.g. Tomato eggs", MaterialTheme.typography.headlineMedium)
        OutlinedTextField(
            value = draft.description,
            onValueChange = { text -> viewModel.edit { it.copy(description = text) } },
            label = { Text("About this recipe") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth(),
            supportingText = { Text("Markdown") },
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            IconLabel(Tabler.Users, "${draft.cooks} cooks")
            IconLabel(Tabler.Clock, "about ${formatDuration(roughSeconds(draft.nodes, draft.edges))}")
            IconLabel(Tabler.LayoutList, "${draft.nodes.size} steps")
            TextButton(onClick = { viewModel.select(Selection.Details) }) {
                Icon(Tabler.Settings, contentDescription = null, Modifier.size(18.dp))
                Text("Details", Modifier.padding(start = 6.dp))
            }
        }
        if (state.summary.ingredients.isNotEmpty() || state.summary.tools.isNotEmpty()) {
            HorizontalDivider()
            state.summary.ingredients.forEach { TotalRow(it, state, viewModel) }
            state.summary.tools.forEach { TotalRow(it, state, viewModel) }
        }
        HorizontalDivider()
        Text("Steps", style = MaterialTheme.typography.titleLarge)
        state.lanes.forEach { lane ->
            val mode = if (lane.size > 1) rowMode(lane, draft.nodes, draft.edges) else null
            Column(
                Modifier.then(if (mode != null) Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.shapes.medium).padding(8.dp) else Modifier),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (mode != null) {
                    IconLabel(
                        if (mode == RowMode.Xor) Tabler.ArrowsShuffle else Tabler.GitBranch,
                        if (mode == RowMode.Xor) "Pick one" else "At the same time",
                    )
                }
                lane.forEach { node ->
                    Row(
                        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable { viewModel.select(Selection.Step(node.key)) }.padding(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StepNumber(state.numbers[node.key] ?: 0, size = 28.dp)
                        Column(Modifier.weight(1f)) {
                            Text(node.title.ifBlank { "Untitled step" }, style = MaterialTheme.typography.titleSmall)
                            if (node.spans.isNotEmpty()) {
                                Text(formatDuration(stepSeconds(node)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        AddButtons(node.key, state, viewModel)
                    }
                }
            }
        }
        OutlinedButton(onClick = { viewModel.addStep(Relation.Next, null) }) {
            Icon(Tabler.Plus, contentDescription = null)
            Text(if (draft.nodes.isEmpty()) "Add a first step" else "Add a step at the end", Modifier.padding(start = 8.dp))
        }
        if (state.warnings.isNotEmpty()) {
            HorizontalDivider()
            Text("To fix before saving", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error)
            state.warnings.forEach { warning ->
                Row(
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).clickable { viewModel.goTo(warning.target) }.padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Tabler.AlertTriangle, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                    Text(warning.text, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/** Next / Or / Alongside. A placement that does not fit explains why instead of doing nothing. */
@Composable
internal fun AddButtons(anchor: String, state: EditorState, viewModel: EditorViewModel) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(
            Triple(Relation.Next, Tabler.ArrowDown, "Add next"),
            Triple(Relation.Alt, Tabler.ArrowsShuffle, "Add an alternative"),
            Triple(Relation.Parallel, Tabler.GitBranch, "Add alongside"),
        ).forEach { (relation, icon, label) ->
            val check = state.draft.canPlace(anchor, relation)
            FilledTonalIconButton(
                onClick = {
                    if (check is PlacementCheck.No) viewModel.tell(check.reason) else viewModel.addStep(relation, anchor)
                },
                modifier = Modifier.size(32.dp),
            ) {
                Icon(icon, contentDescription = label, Modifier.size(16.dp), tint = if (check is PlacementCheck.No) MaterialTheme.colorScheme.outline else LocalContentColor.current)
            }
        }
    }
}

@Composable
private fun TotalRow(line: SummaryLine, state: EditorState, viewModel: EditorViewModel) {
    val amount = line.amounts.map { formatAmount(it.qty, it.unit) }.filter { it.isNotBlank() }.joinToString(" + ")
    val tags = listOfNotNull(
        "optional".takeIf { line.optional },
        "in one option".takeIf { line.onlyInAlternative },
        line.alts.takeIf { it.isNotEmpty() }?.joinToString(prefix = "or ") { state.catalog.name(line.kind, it.id) },
    )
    Surface(
        color = if (line.conflict) MaterialTheme.colorScheme.errorContainer else Color.Transparent,
        shape = MaterialTheme.shapes.small,
        onClick = { line.optionalSteps.firstOrNull()?.takeIf { line.conflict }?.let { viewModel.select(Selection.Step(it)) } },
    ) {
        Row(Modifier.fillMaxWidth().padding(4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(line.kind.icon, contentDescription = null, Modifier.size(18.dp))
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (amount.isNotBlank()) Text(amount, fontWeight = FontWeight.Bold)
                    Text(state.catalog.name(line.kind, line.id))
                }
                if (tags.isNotEmpty()) {
                    Text(tags.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** Photos, cooks, who can see it, what a batch makes, links, and tips. The web's `DetailsEditor`. */
@Composable
private fun DetailsPane(state: EditorState, viewModel: EditorViewModel, onLinks: () -> Unit, modifier: Modifier) {
    val draft = state.draft
    val uploading by viewModel.uploading.collectAsStateWithLifecycle()
    val addPhoto = viewModel::addPhoto
    Column(modifier, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Text("Details", style = MaterialTheme.typography.headlineSmall)
        Text("Photos", style = MaterialTheme.typography.titleMedium)
        if (draft.photos.isEmpty()) {
            Surface(
                onClick = addPhoto,
                enabled = !uploading,
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth().height(160.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Icon(Tabler.Photo, contentDescription = null, Modifier.size(32.dp))
                    Text(if (uploading) "Uploading…" else "Add a photo of the dish", Modifier.padding(top = 8.dp))
                }
            }
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
                items(draft.photos, key = { it.id }) { photo ->
                    Box {
                        AsyncImage(
                            model = viewModel.photoUrl(photo.id),
                            contentDescription = photo.alt,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.height(160.dp).width(200.dp).clip(MaterialTheme.shapes.large),
                        )
                        FilledTonalIconButton(
                            onClick = { viewModel.edit { d -> d.copy(photos = d.photos.filterNot { it.id == photo.id }) } },
                            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                        ) { Icon(Tabler.Trash, contentDescription = "Remove photo") }
                    }
                }
                item {
                    Surface(onClick = addPhoto, enabled = !uploading, shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.height(160.dp).width(120.dp)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Icon(Tabler.Plus, contentDescription = null)
                            Text(if (uploading) "Uploading…" else "Add")
                        }
                    }
                }
            }
        }
        Stepper(draft.cooks, { cooks -> viewModel.edit { it.copy(cooks = cooks) } }, 1..12, "portions", showLabel = false)
        Text("Who can see it", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = draft.visibility == Visibility.Public,
                onClick = { viewModel.edit { it.copy(visibility = Visibility.Public) } },
                label = { Text("Everyone") },
                leadingIcon = { Icon(Tabler.World, null, Modifier.size(18.dp)) },
            )
            FilterChip(
                selected = draft.visibility == Visibility.Private,
                onClick = { viewModel.edit { it.copy(visibility = Visibility.Private) } },
                label = { Text("Only me") },
                leadingIcon = { Icon(Tabler.Lock, null, Modifier.size(18.dp)) },
            )
        }
        IconLabel(Tabler.BowlSpoon, "One batch makes")
        Text(
            "Optional. Set it when other recipes use this one as an ingredient (curry paste, a sauce), so they can scale it.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        NumberField("Amount", draft.yieldQty) { qty -> viewModel.edit { it.copy(yieldQty = qty?.takeIf { q -> q > 0 }) } }
        UnitChips(draft.yieldUnit) { unit -> viewModel.edit { it.copy(yieldUnit = unit) } }
        val recipes by viewModel.recipes.collectAsStateWithLifecycle()
        ListItem(
            headlineContent = { Text("Goes well with") },
            supportingContent = {
                val titles = draft.links.map { link -> recipes.firstOrNull { it.id == link.recipeId }?.title ?: "Recipe ${link.recipeId}" }
                Text(if (titles.isEmpty()) "A side, sauce, bread…" else titles.joinToString(", "))
            },
            leadingContent = { Icon(Tabler.Salad, contentDescription = null) },
            trailingContent = { Icon(Tabler.ChevronRight, contentDescription = null) },
            modifier = Modifier.clickable(onClick = onLinks),
        )
        OutlinedTextField(
            value = draft.notes,
            onValueChange = { text -> viewModel.edit { it.copy(notes = text) } },
            label = { Text("Tips") },
            minLines = 3,
            supportingText = { Text("Markdown") },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
