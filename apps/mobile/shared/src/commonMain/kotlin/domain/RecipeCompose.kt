package com.bieniucieniu.cookbook.mobile.domain

import com.bieniucieniu.cookbook.api.client.models.RelatedRecipe

/** Port of `apps/web/src/lib/recipe-compose.ts`: the shopping list of a meal, summed on the device. */

/** One ingredient or tool line, whichever summary it came from (the draft or the API). */
data class ComposeLine(
    val id: Long,
    val amounts: List<SummaryAmount>,
    val optional: Boolean,
    val alts: List<Long>,
    /** A recipe that makes it. Only ingredients have one. */
    val recipeId: Long? = null,
)

data class ComposeSummary(val ingredients: List<ComposeLine>, val tools: List<ComposeLine>)

/** A summed line of the whole meal. [from] lists every recipe that needs it, in the order found. */
data class ComposedLine(
    val id: Long,
    val amounts: List<SummaryAmount>,
    val optional: Boolean,
    val alts: List<Long>,
    val from: List<Long>,
    /** Some amount is a guess: a made sub-recipe whose yield does not match the unit used. */
    val guess: Boolean,
)

/** An ingredient a readable recipe can make. The cook picks make or buy. */
data class SubProduct(
    val ingredientId: Long,
    val recipe: RelatedRecipe,
    val made: Boolean,
    /** Made, but the yield could not be matched to the amount used, so one batch is counted. */
    val guess: Boolean,
)

data class ComposedList(
    val ingredients: List<ComposedLine>,
    val tools: List<ComposedLine>,
    val subProducts: List<SubProduct>,
)

data class Batches(val factor: Double, val guess: Boolean)

/** The draft summary in the shape [composeList] reads. */
fun RecipeSummary.toCompose(): ComposeSummary {
    fun line(item: SummaryLine) = ComposeLine(item.id, item.amounts, item.optional, item.alts.map { it.id }, item.recipeId)
    return ComposeSummary(ingredients.map(::line), tools.map(::line))
}

/** A related recipe's summary in the shape [composeList] reads. */
fun RelatedRecipe.toCompose(): ComposeSummary = ComposeSummary(
    ingredients = summary.ingredients.map { line ->
        ComposeLine(
            id = line.ingredientId,
            amounts = line.amounts.map { SummaryAmount(it.qty, it.unit) },
            optional = line.optional,
            alts = line.alts.map { it.altIngredientId },
            recipeId = line.recipeId,
        )
    },
    tools = summary.tools.map { line ->
        ComposeLine(line.toolId, emptyList(), line.optional, line.alts.map { it.altToolId })
    },
)

private fun sameUnit(left: String?, right: String?): Boolean =
    left?.trim()?.lowercase()?.ifEmpty { null } == right?.trim()?.lowercase()?.ifEmpty { null }

/**
 * Batches of a recipe needed for one use: the amount used (times [factor]) over the yield, when there
 * is exactly one amount in the yield's unit. Otherwise one batch per batch of the parent.
 */
fun batches(amounts: List<SummaryAmount>, factor: Double, yieldQty: Double?, yieldUnit: String?): Batches {
    val only = amounts.filter { it.qty != null }.singleOrNull()
    val qty = only?.qty
    if (yieldQty != null && yieldQty > 0 && qty != null && sameUnit(only.unit, yieldUnit)) {
        return Batches(qty * factor / yieldQty, guess = false)
    }
    return Batches(factor, guess = true)
}

private class Entry(val id: Long) {
    val amounts = mutableListOf<SummaryAmount>()
    var optional = true
    val alts = mutableListOf<Long>()
    val from = mutableListOf<Long>()
    var guess = false

    fun line() = ComposedLine(id, amounts.toList(), optional, alts.toList(), from.toList(), guess)
}

/**
 * The shopping list of a meal (docs/recipes.md, Sub-recipes and links):
 *
 * 1. The main recipe's lines times [scale] (cooks / the recipe's cooks).
 * 2. An ingredient in [make] whose recipe is in [related] is replaced by that recipe's lines, scaled
 *    to the amount used ([batches]). Its own sub-products follow the same choices.
 * 3. Each recipe in [meal] adds its lines times [cooks] / its own cooks.
 * 4. Lines add up per ingredient and unit. Tools are a union.
 */
fun composeList(
    rootId: Long,
    main: ComposeSummary,
    related: List<RelatedRecipe>,
    make: Set<Long>,
    meal: List<Long>,
    scale: Double,
    cooks: Int,
): ComposedList {
    val byId = related.associateBy { it.id }
    val ingredients = LinkedHashMap<Long, Entry>()
    val tools = LinkedHashMap<Long, Entry>()
    val subProducts = LinkedHashMap<Long, SubProduct>()

    fun add(target: MutableMap<Long, Entry>, line: ComposeLine, factor: Double, guess: Boolean, from: Long) {
        val entry = target.getOrPut(line.id) { Entry(line.id) }
        for (amount in line.amounts) {
            val qty = amount.qty?.let { it * factor }
            val index = entry.amounts.indexOfFirst { sameUnit(it.unit, amount.unit) }
            if (index < 0) {
                entry.amounts += SummaryAmount(qty, amount.unit)
            } else if (qty != null) {
                val same = entry.amounts[index]
                entry.amounts[index] = same.copy(qty = (same.qty ?: 0.0) + qty)
            }
        }
        entry.optional = entry.optional && line.optional
        for (alt in line.alts) if (alt !in entry.alts) entry.alts += alt
        if (from !in entry.from) entry.from += from
        entry.guess = entry.guess || guess
    }

    fun expand(recipeId: Long, summary: ComposeSummary, factor: Double, guess: Boolean, path: Set<Long>) {
        for (line in summary.ingredients) {
            val recipe = line.recipeId?.let(byId::get)
            // A loop cannot be saved, but a stale cache could still show one: buy it then.
            if (recipe == null || recipe.id in path) {
                add(ingredients, line, factor, guess, recipeId)
                continue
            }
            val known = subProducts[line.id]
            if (line.id !in make) {
                if (known == null) subProducts[line.id] = SubProduct(line.id, recipe, made = false, guess = false)
                add(ingredients, line, factor, guess, recipeId)
                continue
            }
            val needed = batches(line.amounts, factor, recipe.yieldQty, recipe.yieldUnit)
            subProducts[line.id] = SubProduct(line.id, recipe, made = true, guess = (known?.guess ?: false) || needed.guess)
            expand(recipe.id, recipe.toCompose(), needed.factor, guess || needed.guess, path + recipe.id)
        }
        for (line in summary.tools) add(tools, line, 1.0, false, recipeId)
    }

    expand(rootId, main, scale, false, setOf(rootId))
    for (id in meal) {
        val recipe = byId[id] ?: continue
        if (id == rootId) continue
        val factor = if (recipe.cooks > 0) cooks.toDouble() / recipe.cooks else 1.0
        expand(id, recipe.toCompose(), factor, false, setOf(rootId, id))
    }
    return ComposedList(
        ingredients = ingredients.values.map { it.line() },
        tools = tools.values.map { it.line() },
        subProducts = subProducts.values.toList(),
    )
}
