package com.bieniucieniu.cookbook.mobile.domain

/**
 * Port of `apps/web/src/components/recipe/builder/actions.ts`. Every draft edit in one place, so
 * the screens stay thin and graph cleanup is not forgotten. Each function returns a new draft.
 */
data class Added(val draft: RecipeDraft, val key: String?)

private fun List<DraftNode>.renumbered() = mapIndexed { ord, node -> if (node.ord == ord) node else node.copy(ord = ord) }

/** [edges] with the labels of edges that were already there. */
private fun RecipeDraft.keepLabels(edges: List<GraphEdge>): List<DraftEdge> = edges.map { edge ->
    DraftEdge(edge.from, edge.to, this.edges.firstOrNull { it.from == edge.from && it.to == edge.to }?.label.orEmpty())
}

private fun RecipeDraft.updateNode(key: String, update: (DraftNode) -> DraftNode): RecipeDraft =
    copy(nodes = nodes.map { if (it.key == key) update(it) else it })

/** Rewires [key] to [relation] of [anchor], keeping labels of edges that survive. */
private fun RecipeDraft.wire(key: String, relation: Relation, anchor: String?): RecipeDraft {
    val detached = detachEdges(key, edges)
    val attached = attachEdges(key, relation, anchor, nodes, detached)
    return copy(
        edges = keepLabels(attached.edges),
        nodes = nodes.map { node -> attached.modes[node.key]?.let { node.copy(branchMode = it) } ?: node },
    )
}

/** List position for a step placed next to [anchor]: right after it. */
private fun RecipeDraft.positionFor(anchor: String?): Int {
    if (anchor == null) return nodes.size
    val at = nodes.indexOfFirst { it.key == anchor }
    return if (at < 0) nodes.size else at + 1
}

fun RecipeDraft.canPlace(anchor: String, relation: Relation): PlacementCheck = placement(anchor, relation, nodes, edges)

/** Adds an empty step at [relation] to [anchor]. No anchor: after every open arm. */
fun RecipeDraft.addStep(relation: Relation, anchor: String? = null): Added {
    if (anchor != null && canPlace(anchor, relation) != PlacementCheck.Ok) return Added(this, null)
    val key = nextStepKey(nodes)
    val at = positionFor(anchor)
    val inserted = copy(nodes = (nodes.take(at) + blankNode(at, key) + nodes.drop(at)).renumbered())
    return Added(inserted.wire(key, relation, anchor), key)
}

/** Moves an existing step. The check runs on the graph without it. */
fun RecipeDraft.place(key: String, relation: Relation, anchor: String?): RecipeDraft {
    if (anchor == key) return this
    if (anchor != null) {
        val without = detachEdges(key, edges)
        val others = nodes.filter { it.key != key }
        if (placement(anchor, relation, others, without) != PlacementCheck.Ok) return this
    }
    val node = nodes.firstOrNull { it.key == key } ?: return this
    val rest = nodes.filter { it.key != key }
    val anchorAt = anchor?.let { a -> rest.indexOfFirst { it.key == a } } ?: -1
    val at = if (anchorAt < 0) rest.size else anchorAt + 1
    return copy(nodes = (rest.take(at) + node + rest.drop(at)).renumbered()).wire(key, relation, anchor)
}

/** Placement moves only plain steps: one step before, one after at most. */
fun RecipeDraft.movable(key: String): Boolean = incoming(key, edges).size <= 1 && outgoing(key, edges).size <= 1

fun RecipeDraft.duplicateStep(key: String): Added {
    val at = nodes.indexOfFirst { it.key == key }
    val source = nodes.getOrNull(at) ?: return Added(this, null)
    val newKey = nextStepKey(nodes)
    val copied = copy(nodes = (nodes.take(at + 1) + source.copy(key = newKey) + nodes.drop(at + 1)).renumbered())
    return Added(copied.wire(newKey, Relation.Next, key), newKey)
}

fun RecipeDraft.removeStep(key: String): RecipeDraft {
    val rewired = detachEdges(key, edges)
    return copy(nodes = nodes.filter { it.key != key }.renumbered(), edges = keepLabels(rewired))
}

fun RecipeDraft.setStep(key: String, update: (DraftNode) -> DraftNode): RecipeDraft = updateNode(key, update)

fun RecipeDraft.addIngredient(key: String, ingredientId: Long): RecipeDraft {
    val node = nodes.firstOrNull { it.key == key } ?: return this
    if (node.ingredients.any { it.ingredientId == ingredientId }) return this
    // A new use follows how the rest of the recipe uses it, so optional and the recipe that makes it never mix.
    val uses = nodes.flatMap { other -> other.ingredients.filter { it.ingredientId == ingredientId } }
    val optional = uses.any { it.optional }
    val recipeId = uses.firstNotNullOfOrNull { it.recipeId }
    return updateNode(key) {
        it.copy(ingredients = it.ingredients + DraftIngredient(ingredientId, optional = optional, recipeId = recipeId))
    }
}

/** Sets the recipe that makes the ingredient on every step that uses it (null: always bought). */
fun RecipeDraft.setIngredientRecipe(ingredientId: Long, recipeId: Long?): RecipeDraft = copy(
    nodes = nodes.map { node ->
        node.copy(ingredients = node.ingredients.map { if (it.ingredientId == ingredientId) it.copy(recipeId = recipeId) else it })
    },
)

fun RecipeDraft.addLink(recipeId: Long): RecipeDraft =
    if (links.any { it.recipeId == recipeId }) this else copy(links = links + DraftLink(recipeId))

fun RecipeDraft.setLinkNote(recipeId: Long, note: String): RecipeDraft =
    copy(links = links.map { if (it.recipeId == recipeId) it.copy(note = note) else it })

fun RecipeDraft.removeLink(recipeId: Long): RecipeDraft = copy(links = links.filterNot { it.recipeId == recipeId })

fun RecipeDraft.patchIngredient(key: String, ingredientId: Long, patch: (DraftIngredient) -> DraftIngredient): RecipeDraft =
    updateNode(key) { node -> node.copy(ingredients = node.ingredients.map { if (it.ingredientId == ingredientId) patch(it) else it }) }

/** Sets optional on every step that uses the ingredient. */
fun RecipeDraft.setIngredientOptional(ingredientId: Long, optional: Boolean): RecipeDraft = copy(
    nodes = nodes.map { node ->
        node.copy(ingredients = node.ingredients.map { if (it.ingredientId == ingredientId) it.copy(optional = optional) else it })
    },
)

fun RecipeDraft.removeIngredient(key: String, ingredientId: Long): RecipeDraft =
    updateNode(key) { node -> node.copy(ingredients = node.ingredients.filter { it.ingredientId != ingredientId }) }

fun RecipeDraft.addIngredientAlt(key: String, ingredientId: Long, altIngredientId: Long): RecipeDraft {
    if (altIngredientId == ingredientId) return this
    return patchIngredient(key, ingredientId) { item ->
        if (item.alts.any { it.altIngredientId == altIngredientId }) item
        else item.copy(alts = item.alts + DraftIngredientAlt(altIngredientId))
    }
}

fun RecipeDraft.patchIngredientAlt(
    key: String,
    ingredientId: Long,
    altIngredientId: Long,
    patch: (DraftIngredientAlt) -> DraftIngredientAlt,
): RecipeDraft = patchIngredient(key, ingredientId) { item ->
    item.copy(alts = item.alts.map { if (it.altIngredientId == altIngredientId) patch(it) else it })
}

fun RecipeDraft.removeIngredientAlt(key: String, ingredientId: Long, altIngredientId: Long): RecipeDraft =
    patchIngredient(key, ingredientId) { item -> item.copy(alts = item.alts.filter { it.altIngredientId != altIngredientId }) }

fun RecipeDraft.addTool(key: String, toolId: Long): RecipeDraft {
    val node = nodes.firstOrNull { it.key == key } ?: return this
    if (node.tools.any { it.toolId == toolId }) return this
    val optional = nodes.any { other -> other.tools.any { it.toolId == toolId && it.optional } }
    return updateNode(key) { it.copy(tools = it.tools + DraftTool(toolId, optional = optional)) }
}

fun RecipeDraft.patchTool(key: String, toolId: Long, patch: (DraftTool) -> DraftTool): RecipeDraft =
    updateNode(key) { node -> node.copy(tools = node.tools.map { if (it.toolId == toolId) patch(it) else it }) }

fun RecipeDraft.setToolOptional(toolId: Long, optional: Boolean): RecipeDraft = copy(
    nodes = nodes.map { node -> node.copy(tools = node.tools.map { if (it.toolId == toolId) it.copy(optional = optional) else it }) },
)

fun RecipeDraft.removeTool(key: String, toolId: Long): RecipeDraft =
    updateNode(key) { node -> node.copy(tools = node.tools.filter { it.toolId != toolId }) }

fun RecipeDraft.addToolAlt(key: String, toolId: Long, altToolId: Long): RecipeDraft {
    if (altToolId == toolId) return this
    return patchTool(key, toolId) { item ->
        if (item.alts.any { it.altToolId == altToolId }) item else item.copy(alts = item.alts + DraftToolAlt(altToolId))
    }
}

fun RecipeDraft.removeToolAlt(key: String, toolId: Long, altToolId: Long): RecipeDraft =
    patchTool(key, toolId) { item -> item.copy(alts = item.alts.filter { it.altToolId != altToolId }) }

fun RecipeDraft.addSpan(key: String, span: DraftSpan): RecipeDraft = updateNode(key) { it.copy(spans = it.spans + span) }

fun RecipeDraft.patchSpan(key: String, index: Int, patch: (DraftSpan) -> DraftSpan): RecipeDraft =
    updateNode(key) { node -> node.copy(spans = node.spans.mapIndexed { i, span -> if (i == index) patch(span) else span }) }

fun RecipeDraft.removeSpan(key: String, index: Int): RecipeDraft =
    updateNode(key) { node -> node.copy(spans = node.spans.filterIndexed { i, _ -> i != index }) }
