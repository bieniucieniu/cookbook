package com.bieniucieniu.cookbook.mobile.feature.recipes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.bieniucieniu.cookbook.mobile.domain.Catalog
import com.bieniucieniu.cookbook.mobile.domain.DraftNode
import com.bieniucieniu.cookbook.mobile.domain.DraftSpan
import com.bieniucieniu.cookbook.mobile.domain.ItemKind
import com.bieniucieniu.cookbook.mobile.domain.RowMode
import com.bieniucieniu.cookbook.mobile.domain.SpanKind
import com.bieniucieniu.cookbook.mobile.domain.ComposedLine
import com.bieniucieniu.cookbook.mobile.domain.SubProduct
import com.bieniucieniu.cookbook.mobile.domain.composeList
import com.bieniucieniu.cookbook.mobile.domain.formatSpan
import com.bieniucieniu.cookbook.mobile.domain.toCompose
import androidx.compose.foundation.clickable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.material3.FilterChip
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import com.bieniucieniu.cookbook.mobile.domain.formatAmount
import com.bieniucieniu.cookbook.mobile.domain.formatDuration
import com.bieniucieniu.cookbook.mobile.domain.rowMode
import com.bieniucieniu.cookbook.mobile.domain.scaleAmount
import com.bieniucieniu.cookbook.mobile.ui.common.IconLabel
import com.bieniucieniu.cookbook.mobile.ui.common.MarkdownText
import com.bieniucieniu.cookbook.mobile.ui.common.StepNumber
import com.bieniucieniu.cookbook.mobile.ui.icons.Tabler
import com.bieniucieniu.cookbook.mobile.ui.theme.emphasized

/** Check-mark keys: one per ingredient or tool, recipe-wide for the aside, per step in cook mode. */
fun itemKey(kind: ItemKind, id: Long, step: String? = null) = "${kind.name}:$id${step?.let { ":$it" } ?: ""}"

/** Everything a step view needs from its recipe. */
class StepContext(
    val view: RecipeView,
    val catalog: Catalog,
    val cooks: Int,
    val checked: Set<String>,
    val onToggle: ((String) -> Unit)?,
    val onSpan: ((DraftNode, DraftSpan) -> Unit)?,
)

/**
 * The web's `StepView`. Compact: number, title, ingredients and tools, time badges, note.
 * [large] is cook mode: bigger type, checkable rows, and badges that start a timer.
 */
@Composable
fun StepView(
    node: DraftNode,
    context: StepContext,
    large: Boolean,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
) {
    val number = context.view.numbers[node.key] ?: 0
    Column(modifier, verticalArrangement = Arrangement.spacedBy(if (large) 20.dp else 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StepNumber(number, size = if (large) 40.dp else 32.dp)
            val style = if (large) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.titleMedium
            Text(
                node.title.ifBlank { "Step $number" },
                style = style,
                fontWeight = if (large) style.fontWeight.emphasized() else style.fontWeight,
                modifier = Modifier.weight(1f),
            )
            if (node.repeatMin > 1) Text("×${node.repeatMin}", style = MaterialTheme.typography.titleMedium)
            action?.invoke()
        }
        StepItems(node, context, large)
        if (node.spans.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                node.spans.forEach { span ->
                    SpanBadge(span, onClick = context.onSpan?.takeIf { large }?.let { start -> { start(node, span) } })
                }
            }
        }
        if (node.body.isNotBlank()) MarkdownText(node.body)
        footer?.invoke()
    }
}

@Composable
private fun StepItems(node: DraftNode, context: StepContext, large: Boolean) {
    if (node.ingredients.isEmpty() && node.tools.isEmpty()) return
    val ingredients: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            node.ingredients.forEach { item ->
                val qty = scaleAmount(item.qty, context.view.draft.cooks, context.cooks)
                val alts = item.alts.map { context.catalog.name(ItemKind.Ingredient, it.altIngredientId) }
                ItemRow(
                    icon = ItemKind.Ingredient.icon,
                    amount = formatAmount(qty, item.unit),
                    name = context.catalog.name(ItemKind.Ingredient, item.ingredientId),
                    supporting = supporting(item.optional, alts, "make or buy".takeIf { item.recipeId != null }),
                    key = itemKey(ItemKind.Ingredient, item.ingredientId, node.key).takeIf { large },
                    context = context,
                )
            }
        }
    }
    val tools: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            node.tools.forEach { item ->
                ItemRow(
                    icon = ItemKind.Tool.icon,
                    amount = "",
                    name = context.catalog.name(ItemKind.Tool, item.toolId),
                    supporting = supporting(item.optional, item.alts.map { context.catalog.name(ItemKind.Tool, it.altToolId) }),
                    key = itemKey(ItemKind.Tool, item.toolId, node.key).takeIf { large },
                    context = context,
                )
            }
        }
    }
    // Side by side once there is room (the web's `@xs`), else stacked.
    FlowRow(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (node.ingredients.isNotEmpty()) ingredients(Modifier.width(260.dp))
        if (node.tools.isNotEmpty()) tools(Modifier.width(260.dp))
    }
}

/** "optional · or butter · …" under an item, or null when there is nothing to say. */
private fun supporting(optional: Boolean, alts: List<String>, vararg extra: String?): String? =
    listOfNotNull(
        "optional".takeIf { optional },
        alts.takeIf { it.isNotEmpty() }?.joinToString(prefix = "or "),
        *extra,
    ).joinToString(" · ").ifBlank { null }

/** The web's `ItemRow`: bold amount and name, supporting text, and a check box when [key] is set. */
@Composable
fun ItemRow(
    icon: ImageVector,
    amount: String,
    name: String,
    supporting: String?,
    key: String?,
    context: StepContext,
    modifier: Modifier = Modifier,
) {
    val checked = key != null && key in context.checked
    Row(
        modifier.alpha(if (checked) 0.38f else 1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (key != null && context.onToggle != null) {
            Checkbox(checked = checked, onCheckedChange = { context.onToggle.invoke(key) })
        } else {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
        Column {
            val decoration = if (checked) TextDecoration.LineThrough else null
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (amount.isNotEmpty()) {
                    Text(amount, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, textDecoration = decoration)
                }
                Text(name, style = MaterialTheme.typography.bodyLarge, textDecoration = decoration)
            }
            if (supporting != null) {
                Text(supporting, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * A time badge. Hands on: filled secondary container with a hand. Wait: dashed-style outline with
 * an hourglass. With [onClick] (cook mode) it starts a timer.
 */
@Composable
fun SpanBadge(span: DraftSpan, onClick: (() -> Unit)?) {
    val active = span.kind == SpanKind.Active
    val colors = MaterialTheme.colorScheme
    val content: @Composable () -> Unit = {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (onClick != null) Icon(Tabler.PlayerPlay, contentDescription = null, modifier = Modifier.size(16.dp))
            Icon(span.kind.icon, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(formatDuration(span.seconds), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Text(span.kind.label, style = MaterialTheme.typography.labelSmall)
        }
    }
    val container = if (active) colors.secondaryContainer else colors.surface
    val border = if (active) null else BorderStroke(1.dp, colors.outline)
    if (onClick != null) {
        Surface(onClick = onClick, shape = MaterialTheme.shapes.small, color = container, contentColor = colors.onSecondaryContainer, border = border, content = content)
    } else {
        Surface(shape = MaterialTheme.shapes.small, color = container, contentColor = colors.onSecondaryContainer, border = border, content = content)
    }
}

/**
 * One lane: a single step, "Pick one" tabs (xor), or "At the same time" (and), stacked or side
 * by side. [step] is drawn by the caller so list view and cook mode can differ.
 */
@Composable
fun LaneView(
    lane: List<DraftNode>,
    view: RecipeView,
    sideBySide: Boolean,
    modifier: Modifier = Modifier,
    selectedTab: Int? = null,
    onTab: ((Int) -> Unit)? = null,
    step: @Composable (DraftNode, Modifier) -> Unit,
) {
    if (lane.size == 1) {
        step(lane.first(), modifier)
        return
    }
    val mode = rowMode(lane, view.draft.nodes, view.draft.edges)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        IconLabel(
            if (mode == RowMode.Xor) Tabler.ArrowsShuffle else Tabler.GitBranch,
            if (mode == RowMode.Xor) "Pick one" else "At the same time",
        )
        if (mode == RowMode.Xor) {
            var local by remember(lane) { mutableIntStateOf(0) }
            val tab = (selectedTab ?: local).coerceIn(0, lane.lastIndex)
            SecondaryTabRow(selectedTabIndex = tab) {
                lane.forEachIndexed { index, node ->
                    Tab(
                        selected = index == tab,
                        onClick = { if (onTab != null) onTab(index) else local = index },
                        text = { Text(node.title.ifBlank { "Option ${index + 1}" }, maxLines = 1) },
                    )
                }
            }
            step(lane[tab], Modifier.padding(top = 8.dp))
        } else if (sideBySide) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                itemsIndexed(lane, key = { _, node -> node.key }) { index, node ->
                    Row {
                        if (index > 0) VerticalDivider(Modifier.padding(end = 16.dp))
                        Box(Modifier.width(320.dp)) { step(node, Modifier) }
                    }
                }
            }
        } else {
            lane.forEachIndexed { index, node ->
                if (index > 0) HorizontalDivider()
                step(node, Modifier)
            }
        }
    }
}

/** "What you need": recipe-wide ingredient and tool checklists, then Tips. */
@Composable
fun WhatYouNeed(context: StepContext, picks: MealPicks, modifier: Modifier = Modifier) {
    val view = context.view
    val related = remember(view) { view.detail.related.associateBy { it.id } }
    val composed = remember(view, context.cooks, picks.make, picks.meal) {
        composeList(
            rootId = view.detail.id,
            main = view.summary.toCompose(),
            related = view.detail.related,
            make = picks.make,
            // Summed in link order, like the web.
            meal = view.detail.links.map { it.recipeId }.filter { it in picks.meal },
            scale = if (view.draft.cooks > 0) context.cooks.toDouble() / view.draft.cooks else 1.0,
            cooks = context.cooks,
        )
    }
    val titles = remember(view) { related.mapValues { it.value.title } + (view.detail.id to view.detail.title) }
    val linked = remember(view) { view.detail.links.mapNotNull { link -> related[link.recipeId]?.let { it to link.note } } }
    // Make / Buy and Add to meal change the list: its height animates instead of jumping.
    Column(modifier.animateContentSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("What you need", style = MaterialTheme.typography.titleLarge)
        if (composed.subProducts.isNotEmpty()) {
            IconLabel(Tabler.BowlSpoon, "Make or buy")
            composed.subProducts.forEach { item -> SubProductRow(item, context, picks) }
        }
        if (composed.ingredients.isNotEmpty()) {
            Text("Ingredients", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            composed.ingredients.forEach { line -> ComposedRow(ItemKind.Ingredient, line, view.detail.id, titles, context) }
        }
        if (composed.tools.isNotEmpty()) {
            Text("Tools", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            composed.tools.forEach { line -> ComposedRow(ItemKind.Tool, line, view.detail.id, titles, context) }
        }
        if (linked.isNotEmpty()) {
            IconLabel(Tabler.Salad, "Goes well with")
            linked.forEach { (recipe, note) ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f).clickable { picks.onOpenRecipe(recipe.id) }) {
                        Text(recipe.title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
                        if (note.isNotBlank()) {
                            Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    FilterChip(
                        selected = recipe.id in picks.meal,
                        onClick = { picks.setInMeal(recipe.id, recipe.id !in picks.meal) },
                        label = { Text("Add to meal") },
                    )
                }
            }
        }
        if (view.detail.notes.isNotBlank()) {
            Text("Tips", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            MarkdownText(view.detail.notes)
        }
    }
}

/** The reader's make-or-buy and meal picks for this visit, and a way to open another recipe. */
data class MealPicks(
    val make: Set<Long>,
    val meal: Set<Long>,
    val setMade: (Long, Boolean) -> Unit,
    val setInMeal: (Long, Boolean) -> Unit,
    val onOpenRecipe: (Long) -> Unit,
)

@Composable
private fun SubProductRow(item: SubProduct, context: StepContext, picks: MealPicks) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            context.catalog.name(ItemKind.Ingredient, item.ingredientId),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable { picks.onOpenRecipe(item.recipe.id) },
        )
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf(false to "Buy", true to "Make").forEachIndexed { index, (made, label) ->
                SegmentedButton(
                    selected = item.made == made,
                    onClick = { picks.setMade(item.ingredientId, made) },
                    shape = SegmentedButtonDefaults.itemShape(index, 2),
                ) { Text(label) }
            }
        }
        AnimatedVisibility(item.made, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            val text = if (item.guess) {
                "Counts one batch of ${item.recipe.title}: its yield does not match the amount used."
            } else {
                "Adds ${item.recipe.title} (${formatSpan(item.recipe.elapsedMinSeconds, item.recipe.elapsedMaxSeconds)})."
            }
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ComposedRow(kind: ItemKind, line: ComposedLine, rootId: Long, titles: Map<Long, String>, context: StepContext) {
    val amount = line.amounts.map { formatAmount(it.qty, it.unit) }.filter { it.isNotBlank() }.joinToString(" + ")
    // "for Paste, Naan" once a line comes from more than the recipe on screen.
    val from = if (line.from.singleOrNull() == rootId) null else line.from.joinToString(prefix = "for ") { titles[it].orEmpty() }
    ItemRow(
        icon = kind.icon,
        amount = amount,
        name = context.catalog.name(kind, line.id),
        supporting = supporting(line.optional, line.alts.map { context.catalog.name(kind, it) }, from, "about".takeIf { line.guess }),
        key = itemKey(kind, line.id),
        context = context,
        modifier = Modifier.fillMaxWidth(),
    )
}

val ItemKind.icon: ImageVector
    get() = when (this) {
        ItemKind.Ingredient -> Tabler.Carrot
        ItemKind.Tool -> Tabler.ToolsKitchen2
    }

val SpanKind.icon: ImageVector get() = if (this == SpanKind.Active) Tabler.HandStop else Tabler.Hourglass

/** "hands on" or "wait", as the web labels spans. */
val SpanKind.label: String get() = if (this == SpanKind.Active) "hands on" else "wait"
