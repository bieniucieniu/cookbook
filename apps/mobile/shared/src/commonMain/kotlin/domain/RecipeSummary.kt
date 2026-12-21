package com.bieniucieniu.cookbook.mobile.domain

/** Port of `apps/web/src/lib/recipe-summary.ts`. */
enum class ItemKind { Ingredient, Tool }

data class SummaryAmount(val qty: Double?, val unit: String?)

data class SummarySwap(val id: Long, val ratio: Double, val note: String, val stepKeys: List<String>)

/** One recipe-level line. Mirrors `RecipeDetail.summary` on the API (docs/recipes.md). */
data class SummaryLine(
    val kind: ItemKind,
    val id: Long,
    val amounts: List<SummaryAmount>,
    val optional: Boolean,
    /** Optional in some steps and required in others. Save is blocked. */
    val conflict: Boolean,
    val optionalSteps: List<String>,
    val requiredSteps: List<String>,
    val stepKeys: List<String>,
    val alts: List<SummarySwap>,
    /** Every step that uses it sits in an `xor` arm. */
    val onlyInAlternative: Boolean,
    /** A recipe that makes it (the first step use that names one). */
    val recipeId: Long? = null,
)

data class RecipeSummary(val ingredients: List<SummaryLine>, val tools: List<SummaryLine>)

private data class SwapUse(val id: Long, val ratio: Double, val note: String)

private data class Use(
    val stepKey: String,
    val id: Long,
    val qty: Double?,
    val unit: String?,
    val optional: Boolean,
    val alts: List<SwapUse>,
    val recipeId: Long? = null,
)

private fun line(kind: ItemKind, uses: List<Use>, armSteps: Set<String>): SummaryLine {
    val amounts = LinkedHashMap<String, SummaryAmount>()
    val alts = LinkedHashMap<Long, SummarySwap>()
    for (use in uses) {
        val unit = use.unit?.trim()?.takeIf { it.isNotEmpty() }
        val slot = unit.orEmpty()
        val known = amounts[slot]
        amounts[slot] = when {
            known == null -> SummaryAmount(use.qty, unit)
            use.qty != null -> known.copy(qty = (known.qty ?: 0.0) + use.qty)
            else -> known
        }
        for (alt in use.alts) {
            val swap = alts[alt.id]
            alts[alt.id] = when {
                swap == null -> SummarySwap(alt.id, alt.ratio, alt.note, listOf(use.stepKey))
                use.stepKey in swap.stepKeys -> swap
                else -> swap.copy(stepKeys = swap.stepKeys + use.stepKey)
            }
        }
    }
    val stepKeys = uses.map { it.stepKey }.distinct()
    val optionalSteps = uses.filter { it.optional }.map { it.stepKey }
    val requiredSteps = uses.filter { !it.optional }.map { it.stepKey }
    return SummaryLine(
        kind = kind,
        id = uses.firstOrNull()?.id ?: 0,
        amounts = amounts.values.toList(),
        optional = requiredSteps.isEmpty(),
        conflict = optionalSteps.isNotEmpty() && requiredSteps.isNotEmpty(),
        optionalSteps = optionalSteps,
        requiredSteps = requiredSteps,
        stepKeys = stepKeys,
        alts = alts.values.toList(),
        onlyInAlternative = stepKeys.all { it in armSteps },
        recipeId = uses.firstNotNullOfOrNull { it.recipeId },
    )
}

/** The whole recipe's lists, summed from its steps in step order. */
fun summarize(nodes: List<DraftNode>, edges: List<GraphEdge>): RecipeSummary {
    val ordered = nodes.sortedBy { it.ord }
    val armSteps = xorArmSteps(nodes, edges)
    val ingredients = ordered.flatMap { node ->
        node.ingredients.map { item ->
            Use(node.key, item.ingredientId, item.qty, item.unit, item.optional, item.alts.map { SwapUse(it.altIngredientId, it.ratio, it.note) }, item.recipeId)
        }
    }
    val tools = ordered.flatMap { node ->
        node.tools.map { item ->
            Use(node.key, item.toolId, null, null, item.optional, item.alts.map { SwapUse(it.altToolId, 1.0, it.note) })
        }
    }
    return RecipeSummary(
        ingredients = ingredients.groupBy { it.id }.values.map { line(ItemKind.Ingredient, it, armSteps) },
        tools = tools.groupBy { it.id }.values.map { line(ItemKind.Tool, it, armSteps).copy(amounts = emptyList()) },
    )
}
