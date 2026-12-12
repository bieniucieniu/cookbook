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
import androidx.compose.material3.FilterChip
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
import com.bieniucieniu.cookbook.mobile.domain.SummaryLine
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
                    icon = Tabler.Carrot,
                    amount = formatAmount(qty, item.unit),
                    name = context.catalog.name(ItemKind.Ingredient, item.ingredientId),
                    supporting = supporting(item.optional, alts),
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
                    icon = Tabler.ToolsKitchen2,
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

private fun supporting(optional: Boolean, alts: List<String>): String? =
    listOfNotNull("optional".takeIf { optional }, alts.takeIf { it.isNotEmpty() }?.joinToString(prefix = "or ")).joinToString(" · ").ifBlank { null }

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
            Icon(if (active) Tabler.HandStop else Tabler.Hourglass, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(formatDuration(span.seconds), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Text(if (active) "hands on" else "wait", style = MaterialTheme.typography.labelSmall)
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
fun WhatYouNeed(context: StepContext, modifier: Modifier = Modifier) {
    val summary = context.view.summary
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("What you need", style = MaterialTheme.typography.titleLarge)
        if (summary.ingredients.isNotEmpty()) {
            Text("Ingredients", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            summary.ingredients.forEach { line -> SummaryRow(line, context) }
        }
        if (summary.tools.isNotEmpty()) {
            Text("Tools", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            summary.tools.forEach { line -> SummaryRow(line, context) }
        }
        if (context.view.detail.notes.isNotBlank()) {
            Text("Tips", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            MarkdownText(context.view.detail.notes)
        }
    }
}

@Composable
private fun SummaryRow(line: SummaryLine, context: StepContext) {
    val amount = line.amounts.map { formatAmount(scaleAmount(it.qty, context.view.draft.cooks, context.cooks), it.unit) }.filter { it.isNotBlank() }.joinToString(" + ")
    val alts = line.alts.map { context.catalog.name(line.kind, it.id) }
    val tags = listOfNotNull(
        "optional".takeIf { line.optional },
        "in one option".takeIf { line.onlyInAlternative },
        alts.takeIf { it.isNotEmpty() }?.joinToString(prefix = "or "),
    )
    ItemRow(
        icon = if (line.kind == ItemKind.Ingredient) Tabler.Carrot else Tabler.ToolsKitchen2,
        amount = amount,
        name = context.catalog.name(line.kind, line.id),
        supporting = tags.joinToString(" · ").ifBlank { null },
        key = itemKey(line.kind, line.id),
        context = context,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** The "List / Cook" connected toggle. */
@Composable
fun ViewToggle(cooking: Boolean, onList: (() -> Unit)?, onCook: (() -> Unit)?, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = !cooking, onClick = { onList?.invoke() }, label = { Text("List") }, leadingIcon = { Icon(Tabler.LayoutList, null, Modifier.size(18.dp)) })
        FilterChip(selected = cooking, onClick = { onCook?.invoke() }, label = { Text("Cook") }, leadingIcon = { Icon(Tabler.ChefHat, null, Modifier.size(18.dp)) })
    }
}
