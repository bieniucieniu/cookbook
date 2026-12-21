package com.bieniucieniu.cookbook.mobile.feature.editor

import com.bieniucieniu.cookbook.mobile.feature.recipes.label
import com.bieniucieniu.cookbook.mobile.feature.recipes.icon
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bieniucieniu.cookbook.mobile.domain.CatalogItem
import com.bieniucieniu.cookbook.mobile.domain.DraftIngredient
import com.bieniucieniu.cookbook.mobile.domain.DraftNode
import com.bieniucieniu.cookbook.mobile.domain.DraftSpan
import com.bieniucieniu.cookbook.mobile.domain.DraftTool
import com.bieniucieniu.cookbook.mobile.domain.ItemKind
import com.bieniucieniu.cookbook.mobile.domain.PlacementCheck
import com.bieniucieniu.cookbook.mobile.domain.Relation
import com.bieniucieniu.cookbook.mobile.domain.SpanKind
import com.bieniucieniu.cookbook.mobile.domain.ToolHold
import com.bieniucieniu.cookbook.mobile.domain.UnitGroup
import com.bieniucieniu.cookbook.mobile.domain.addIngredient
import com.bieniucieniu.cookbook.mobile.domain.addIngredientAlt
import com.bieniucieniu.cookbook.mobile.domain.addSpan
import com.bieniucieniu.cookbook.mobile.domain.addTool
import com.bieniucieniu.cookbook.mobile.domain.addToolAlt
import com.bieniucieniu.cookbook.mobile.domain.currentPlacement
import com.bieniucieniu.cookbook.mobile.domain.detachEdges
import com.bieniucieniu.cookbook.mobile.domain.durationPresets
import com.bieniucieniu.cookbook.mobile.domain.formatAmount
import com.bieniucieniu.cookbook.mobile.domain.formatDuration
import com.bieniucieniu.cookbook.mobile.domain.formatQty
import com.bieniucieniu.cookbook.mobile.domain.movable
import com.bieniucieniu.cookbook.mobile.domain.patchIngredient
import com.bieniucieniu.cookbook.mobile.domain.patchIngredientAlt
import com.bieniucieniu.cookbook.mobile.domain.patchSpan
import com.bieniucieniu.cookbook.mobile.domain.patchTool
import com.bieniucieniu.cookbook.mobile.domain.place
import com.bieniucieniu.cookbook.mobile.domain.placement
import com.bieniucieniu.cookbook.mobile.domain.removeIngredient
import com.bieniucieniu.cookbook.mobile.domain.removeIngredientAlt
import com.bieniucieniu.cookbook.mobile.domain.removeSpan
import com.bieniucieniu.cookbook.mobile.domain.removeTool
import com.bieniucieniu.cookbook.mobile.domain.removeToolAlt
import com.bieniucieniu.cookbook.mobile.domain.setIngredientOptional
import com.bieniucieniu.cookbook.mobile.domain.setStep
import com.bieniucieniu.cookbook.mobile.domain.setToolOptional
import com.bieniucieniu.cookbook.mobile.domain.units
import com.bieniucieniu.cookbook.mobile.ui.common.StepNumber
import com.bieniucieniu.cookbook.mobile.ui.common.Stepper
import com.bieniucieniu.cookbook.mobile.ui.common.userMessage
import com.bieniucieniu.cookbook.mobile.ui.icons.Tabler
import kotlinx.coroutines.launch

/** What a bottom sheet is editing. Stands in for the web's popovers. */
private sealed interface Sheet {
    data class Ingredient(val id: Long) : Sheet
    data class IngredientAlt(val id: Long, val alt: Long) : Sheet
    data class Tool(val id: Long) : Sheet
    data class Span(val index: Int) : Sheet
    data class Pick(val kind: ItemKind, val swapFor: Long? = null) : Sheet
}

/** The web's `StepEditor`: one step's title, placement, items, time, and note. */
@Composable
internal fun StepEditor(state: EditorState, key: String, viewModel: EditorViewModel, onPickMaker: (Long) -> Unit, modifier: Modifier) {
    val node = state.draft.nodes.firstOrNull { it.key == key } ?: return
    var sheet by remember(key) { mutableStateOf<Sheet?>(null) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StepNumber(state.numbers[key] ?: 0, size = 36.dp)
            InlineField(node.title, { t -> viewModel.edit { it.setStep(key) { n -> n.copy(title = t) } } }, "Step name", MaterialTheme.typography.headlineSmall, Modifier.weight(1f))
            IconButton(onClick = { viewModel.duplicate(key) }) { Icon(Tabler.Copy, contentDescription = "Duplicate step") }
            IconButton(onClick = { viewModel.remove(key) }) { Icon(Tabler.Trash, contentDescription = "Delete step") }
        }
        PlacementRow(state, node, viewModel)

        Section("Ingredients") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                node.ingredients.forEach { item ->
                    val label = listOf(formatAmount(item.qty, item.unit), state.catalog.name(ItemKind.Ingredient, item.ingredientId))
                        .filter { it.isNotBlank() }.joinToString(" ")
                    InputChip(selected = item.optional, onClick = { sheet = Sheet.Ingredient(item.ingredientId) }, label = { Text(label) })
                    item.alts.forEach { alt ->
                        AssistChip(
                            onClick = { sheet = Sheet.IngredientAlt(item.ingredientId, alt.altIngredientId) },
                            label = { Text("or ${state.catalog.name(ItemKind.Ingredient, alt.altIngredientId)}") },
                        )
                    }
                }
                TextButton(onClick = { sheet = Sheet.Pick(ItemKind.Ingredient) }) {
                    Icon(Tabler.Plus, contentDescription = null, Modifier.size(18.dp))
                    Text("Ingredient", Modifier.padding(start = 4.dp))
                }
            }
        }
        Section("Tools") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                node.tools.forEach { item ->
                    InputChip(selected = item.optional, onClick = { sheet = Sheet.Tool(item.toolId) }, label = { Text(state.catalog.name(ItemKind.Tool, item.toolId)) })
                    item.alts.forEach { alt ->
                        AssistChip(
                            onClick = { viewModel.edit { it.removeToolAlt(key, item.toolId, alt.altToolId) } },
                            label = { Text("or ${state.catalog.name(ItemKind.Tool, alt.altToolId)}") },
                            trailingIcon = { Icon(Tabler.X, contentDescription = "Remove swap", Modifier.size(16.dp)) },
                        )
                    }
                }
                TextButton(onClick = { sheet = Sheet.Pick(ItemKind.Tool) }) {
                    Icon(Tabler.Plus, contentDescription = null, Modifier.size(18.dp))
                    Text("Tool", Modifier.padding(start = 4.dp))
                }
            }
        }
        Section("Time") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                node.spans.forEachIndexed { index, span ->
                    AssistChip(
                        onClick = { sheet = Sheet.Span(index) },
                        label = { Text("${formatDuration(span.seconds)} ${span.kind.label}") },
                        leadingIcon = { Icon(span.kind.icon, null, Modifier.size(18.dp)) },
                    )
                }
                TextButton(onClick = { viewModel.edit { it.addSpan(key, DraftSpan(SpanKind.Active, 300)) } }) { Text("+ Hands on") }
                TextButton(onClick = { viewModel.edit { it.addSpan(key, DraftSpan(SpanKind.Wait, 600)) } }) { Text("+ Wait") }
            }
            Stepper(node.repeatMin, { n -> viewModel.edit { it.setStep(key) { s -> s.copy(repeatMin = n, repeatMax = n) } } }, 1..20, "times")
        }
        var showNote by remember(key) { mutableStateOf(node.body.isNotBlank()) }
        if (showNote) {
            OutlinedTextField(
                value = node.body,
                onValueChange = { text -> viewModel.edit { it.setStep(key) { n -> n.copy(body = text) } } },
                label = { Text("Note") },
                supportingText = { Text("Markdown") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            TextButton(onClick = { showNote = true }) {
                Icon(Tabler.Note, contentDescription = null, Modifier.size(18.dp))
                Text("Add a note", Modifier.padding(start = 6.dp))
            }
        }
        HorizontalDivider()
        AddButtons(key, state, viewModel)
    }

    when (val s = sheet) {
        null -> Unit
        is Sheet.Ingredient -> node.ingredients.firstOrNull { it.ingredientId == s.id }?.let { item ->
            IngredientSheet(
                item,
                state,
                key,
                viewModel,
                onSwap = { sheet = Sheet.Pick(ItemKind.Ingredient, swapFor = s.id) },
                onPickMaker = {
                    sheet = null
                    onPickMaker(s.id)
                },
                onDismiss = { sheet = null },
            )
        }
        is Sheet.IngredientAlt -> node.ingredients.firstOrNull { it.ingredientId == s.id }?.alts?.firstOrNull { it.altIngredientId == s.alt }?.let { alt ->
            EditorSheet(onDismiss = { sheet = null }) {
                Text("or ${state.catalog.name(ItemKind.Ingredient, s.alt)}", style = MaterialTheme.typography.titleLarge)
                NumberField("Amount × (1 = same amount)", alt.ratio) { r -> viewModel.edit { it.patchIngredientAlt(key, s.id, s.alt) { a -> a.copy(ratio = r ?: 1.0) } } }
                OutlinedButton(onClick = {
                    viewModel.edit { it.removeIngredientAlt(key, s.id, s.alt) }
                    sheet = null
                }) { Text("Remove swap") }
            }
        }
        is Sheet.Tool -> node.tools.firstOrNull { it.toolId == s.id }?.let { item ->
            ToolSheet(item, state, key, viewModel, onSwap = { sheet = Sheet.Pick(ItemKind.Tool, swapFor = s.id) }, onDismiss = { sheet = null })
        }
        is Sheet.Span -> node.spans.getOrNull(s.index)?.let { span ->
            SpanSheet(span, onChange = { patch -> viewModel.edit { it.patchSpan(key, s.index) { patch } } }, onRemove = {
                viewModel.edit { it.removeSpan(key, s.index) }
                sheet = null
            }, onDismiss = { sheet = null })
        }
        is Sheet.Pick -> ItemPicker(
            kind = s.kind,
            state = state,
            viewModel = viewModel,
            onPick = { picked ->
                viewModel.edit { draft ->
                    when {
                        s.kind == ItemKind.Ingredient && s.swapFor != null -> draft.addIngredientAlt(key, s.swapFor, picked.id)
                        s.kind == ItemKind.Ingredient -> draft.addIngredient(key, picked.id)
                        s.swapFor != null -> draft.addToolAlt(key, s.swapFor, picked.id)
                        else -> draft.addTool(key, picked.id)
                    }
                }
                sheet = null
            },
            onDismiss = { sheet = null },
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        content()
    }
}

/** "How this step runs" and "Relative to step". Splits and joins move by moving the steps around them. */
@Composable
private fun PlacementRow(state: EditorState, node: DraftNode, viewModel: EditorViewModel) {
    val draft = state.draft
    if (!draft.movable(node.key)) {
        Text(
            "Arms split or meet at this step. Move the steps around it instead.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    // Each placement check walks the graph; recompute only when the graph or the step changes.
    val (current, others, fits) = remember(draft.nodes, draft.edges, node.key) {
        val current = currentPlacement(node.key, draft.nodes, draft.edges)
        val others = draft.nodes.filter { it.key != node.key }
        val without = detachEdges(node.key, draft.edges)
        val relationFits = Relation.entries.associateWith { relation ->
            current.anchor == null || placement(current.anchor, relation, others, without) == PlacementCheck.Ok
        }
        val anchorFits = others.associate { it.key to (placement(it.key, current.relation, others, without) == PlacementCheck.Ok) }
        Triple(current, others, relationFits to anchorFits)
    }
    val (relationFits, anchorFits) = fits
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Dropdown(
            label = "How this step runs",
            value = current.relation.label,
            options = Relation.entries.map { relation ->
                Triple(relation.label, relationFits.getValue(relation)) { viewModel.edit { it.place(node.key, relation, current.anchor) } }
            },
            modifier = Modifier.weight(1f),
        )
        Dropdown(
            label = "Relative to step",
            value = current.anchor?.let { a -> "${state.numbers[a] ?: ""}. ${draft.nodes.firstOrNull { it.key == a }?.title.orEmpty()}" } ?: "—",
            options = others.map { other ->
                Triple("${state.numbers[other.key] ?: ""}. ${other.title.ifBlank { "Untitled" }}", anchorFits.getValue(other.key)) {
                    viewModel.edit { it.place(node.key, current.relation, other.key) }
                }
            },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun Dropdown(label: String, value: String, options: List<Triple<String, Boolean, () -> Unit>>, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }, modifier = modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (text, enabled, pick) ->
                DropdownMenuItem(text = { Text(text) }, enabled = enabled, onClick = {
                    open = false
                    pick()
                })
            }
        }
    }
}

@Composable
private fun EditorSheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) { content() }
    }
}

@Composable
internal fun NumberField(label: String, value: Double?, onChange: (Double?) -> Unit) {
    var text by remember { mutableStateOf(value?.let(::formatQty).orEmpty()) }
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            onChange(it.replace(',', '.').toDoubleOrNull())
        },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun IngredientSheet(
    item: DraftIngredient,
    state: EditorState,
    key: String,
    viewModel: EditorViewModel,
    onSwap: () -> Unit,
    onPickMaker: () -> Unit,
    onDismiss: () -> Unit,
) {
    val recipes by viewModel.recipes.collectAsStateWithLifecycle()
    EditorSheet(onDismiss) {
        Text(state.catalog.name(ItemKind.Ingredient, item.ingredientId), style = MaterialTheme.typography.titleLarge)
        NumberField("Amount", item.qty) { qty -> viewModel.edit { it.patchIngredient(key, item.ingredientId) { i -> i.copy(qty = qty) } } }
        UnitChips(item.unit) { next -> viewModel.edit { it.patchIngredient(key, item.ingredientId) { i -> i.copy(unit = next) } } }
        OptionalSwitch(item.optional, "Applies to every step that uses it") { on -> viewModel.edit { it.setIngredientOptional(item.ingredientId, on) } }
        ListItem(
            headlineContent = { Text("Can be made with") },
            supportingContent = {
                val maker = item.recipeId?.let { id -> recipes.firstOrNull { it.id == id }?.title ?: "Recipe $id" }
                Text(maker ?: "Nothing: always bought")
            },
            trailingContent = { Icon(Tabler.ChevronRight, contentDescription = null) },
            modifier = Modifier.clickable(onClick = onPickMaker),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onSwap) { Text("Swap") }
            OutlinedButton(onClick = {
                viewModel.edit { it.removeIngredient(key, item.ingredientId) }
                onDismiss()
            }) { Text("Remove") }
        }
    }
}

/** Unit picks grouped by kind, like the web's `QtyUnit`. Tapping the picked one clears it. */
@Composable
internal fun UnitChips(unit: String?, onChange: (String?) -> Unit) {
    UnitGroup.entries.forEach { group ->
        Text(group.label, style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            units.filter { it.group == group }.forEach { option ->
                FilterChip(
                    selected = unit == option.value,
                    onClick = { onChange(if (unit == option.value) null else option.value) },
                    label = { Text(option.value) },
                )
            }
        }
    }
}

@Composable
private fun ToolSheet(item: DraftTool, state: EditorState, key: String, viewModel: EditorViewModel, onSwap: () -> Unit, onDismiss: () -> Unit) {
    EditorSheet(onDismiss) {
        Text(state.catalog.name(ItemKind.Tool, item.toolId), style = MaterialTheme.typography.titleLarge)
        Text("Busy", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = item.hold == ToolHold.Active, onClick = { viewModel.edit { it.patchTool(key, item.toolId) { t -> t.copy(hold = ToolHold.Active) } } }, label = { Text("While hands on") })
            FilterChip(selected = item.hold == ToolHold.Span, onClick = { viewModel.edit { it.patchTool(key, item.toolId) { t -> t.copy(hold = ToolHold.Span) } } }, label = { Text("Whole step") })
        }
        OptionalSwitch(item.optional, "Applies to every step that uses it") { on -> viewModel.edit { it.setToolOptional(item.toolId, on) } }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onSwap) { Text("Swap") }
            OutlinedButton(onClick = {
                viewModel.edit { it.removeTool(key, item.toolId) }
                onDismiss()
            }) { Text("Remove") }
        }
    }
}

@Composable
private fun OptionalSwitch(checked: Boolean, detail: String, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text("Optional") },
        supportingContent = { Text(detail) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange) },
    )
}

@Composable
private fun SpanSheet(span: DraftSpan, onChange: (DraftSpan) -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit) {
    EditorSheet(onDismiss) {
        Text("Time", style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = span.kind == SpanKind.Active, onClick = { onChange(span.copy(kind = SpanKind.Active)) }, label = { Text("Hands on") })
            FilterChip(selected = span.kind == SpanKind.Wait, onClick = { onChange(span.copy(kind = SpanKind.Wait)) }, label = { Text("Wait") })
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            durationPresets.forEach { seconds ->
                FilterChip(selected = span.seconds == seconds, onClick = { onChange(span.copy(seconds = seconds)) }, label = { Text(formatDuration(seconds)) })
            }
        }
        var minutes by remember { mutableStateOf((span.seconds / 60).toString()) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = minutes,
                onValueChange = { minutes = it },
                label = { Text("Minutes") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
            Button(onClick = { minutes.toIntOrNull()?.takeIf { it > 0 }?.let { onChange(span.copy(seconds = it * 60)) } }) { Text("Set") }
        }
        OutlinedButton(onClick = onRemove) { Text("Remove") }
    }
}

/** The web's `ItemPicker`: search, "In this recipe", "All", and "Create …". */
@Composable
private fun ItemPicker(kind: ItemKind, state: EditorState, viewModel: EditorViewModel, onPick: (CatalogItem) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val all = state.catalog.items(kind)
    val used = if (kind == ItemKind.Ingredient) {
        state.draft.nodes.flatMap { n -> n.ingredients.flatMap { listOf(it.ingredientId) + it.alts.map { a -> a.altIngredientId } } }
    } else {
        state.draft.nodes.flatMap { n -> n.tools.flatMap { listOf(it.toolId) + it.alts.map { a -> a.altToolId } } }
    }.toSet()
    val matches = all.filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
    val inRecipe = matches.filter { it.id in used }
    val rest = matches.filter { it.id !in used }
    val exact = all.any { it.name.equals(query.trim(), ignoreCase = true) }
    EditorSheet(onDismiss) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text(if (kind == ItemKind.Ingredient) "Ingredient" else "Tool") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        LazyColumn(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            if (query.isNotBlank() && !exact) {
                item {
                    ListItem(
                        headlineContent = { Text(if (creating) "Creating…" else "Create “${query.trim()}”") },
                        leadingContent = { Icon(Tabler.Plus, contentDescription = null) },
                        trailingContent = {
                            TextButton(enabled = !creating, onClick = {
                                creating = true
                                scope.launch {
                                    viewModel.createItem(kind, query)?.let(onPick)
                                    creating = false
                                }
                            }) { Text("Create") }
                        },
                    )
                }
            }
            if (inRecipe.isNotEmpty()) {
                item { Text("In this recipe", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(vertical = 8.dp)) }
                items(inRecipe, key = { "r${it.id}" }) { PickRow(it, onPick) }
            }
            if (rest.isNotEmpty()) {
                item { Text("All", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(vertical = 8.dp)) }
                items(rest, key = { "a${it.id}" }) { PickRow(it, onPick) }
            }
        }
    }
}

@Composable
private fun PickRow(item: CatalogItem, onPick: (CatalogItem) -> Unit) {
    TextButton(onClick = { onPick(item) }, modifier = Modifier.fillMaxWidth()) {
        Text(item.name, modifier = Modifier.fillMaxWidth())
    }
}
