package com.bieniucieniu.cookbook.mobile.domain

import com.bieniucieniu.cookbook.api.client.models.EdgeWrite
import com.bieniucieniu.cookbook.api.client.models.IngredientSwapWrite
import com.bieniucieniu.cookbook.api.client.models.NodeIngredientWrite
import com.bieniucieniu.cookbook.api.client.models.NodeToolWrite
import com.bieniucieniu.cookbook.api.client.models.NodeWrite
import com.bieniucieniu.cookbook.api.client.models.PhotoRef
import com.bieniucieniu.cookbook.api.client.models.RecipeDetail
import com.bieniucieniu.cookbook.api.client.models.RecipeLinkWrite
import com.bieniucieniu.cookbook.api.client.models.RecipeWrite
import com.bieniucieniu.cookbook.api.client.models.SpanWrite
import com.bieniucieniu.cookbook.api.client.models.ToolSwapWrite
import com.bieniucieniu.cookbook.api.client.models.GateMode as ApiGateMode
import com.bieniucieniu.cookbook.api.client.models.RecipeVisibility as ApiVisibility
import com.bieniucieniu.cookbook.api.client.models.SpanKind as ApiSpanKind
import com.bieniucieniu.cookbook.api.client.models.ToolHold as ApiToolHold
import kotlinx.serialization.Serializable

/** Port of `apps/web/src/lib/recipe-draft.ts`, as immutable values. Serializable for autosave. */
enum class BranchMode { None, And, Xor }

enum class SpanKind { Active, Wait }

enum class ToolHold { Active, Span }

enum class Visibility { Public, Private }

fun ApiVisibility.toDomain(): Visibility = if (this == ApiVisibility.Private) Visibility.Private else Visibility.Public

@Serializable
data class DraftSpan(val kind: SpanKind, val seconds: Int)

@Serializable
data class DraftIngredientAlt(val altIngredientId: Long, val ratio: Double = 1.0, val note: String = "")

@Serializable
data class DraftIngredient(
    val ingredientId: Long,
    val qty: Double? = null,
    val unit: String? = null,
    val optional: Boolean = false,
    val alts: List<DraftIngredientAlt> = emptyList(),
    /** A recipe that makes it. The cook picks make or buy. */
    val recipeId: Long? = null,
)

@Serializable
data class DraftToolAlt(val altToolId: Long, val note: String = "")

@Serializable
data class DraftTool(
    val toolId: Long,
    val optional: Boolean = false,
    val hold: ToolHold = ToolHold.Active,
    val alts: List<DraftToolAlt> = emptyList(),
)

@Serializable
data class DraftNode(
    override val key: String,
    val title: String = "",
    val body: String = "",
    override val branchMode: BranchMode = BranchMode.None,
    val joinMode: BranchMode = BranchMode.None,
    val repeatMin: Int = 1,
    val repeatMax: Int = 1,
    override val ord: Int,
    val spans: List<DraftSpan> = emptyList(),
    val ingredients: List<DraftIngredient> = emptyList(),
    val tools: List<DraftTool> = emptyList(),
) : GraphNode

@Serializable
data class DraftEdge(override val from: String, override val to: String, val label: String = "") : GraphEdge

@Serializable
data class DraftPhoto(val id: Long, val alt: String = "")

/** A recipe that goes well with this one. */
@Serializable
data class DraftLink(val recipeId: Long, val note: String = "")

@Serializable
data class RecipeDraft(
    val title: String = "",
    val description: String = "",
    val notes: String = "",
    val cooks: Int = 1,
    val visibility: Visibility = Visibility.Public,
    val nodes: List<DraftNode> = emptyList(),
    val edges: List<DraftEdge> = emptyList(),
    val photos: List<DraftPhoto> = emptyList(),
    /** How much one batch makes, so a recipe that uses it as an ingredient can scale it. */
    val yieldQty: Double? = null,
    val yieldUnit: String? = null,
    val links: List<DraftLink> = emptyList(),
)

fun blankNode(ord: Int, key: String) = DraftNode(key = key, ord = ord)

fun nextStepKey(nodes: List<GraphNode>): String {
    val keys = nodes.mapTo(HashSet()) { it.key }
    var index = nodes.size + 1
    while ("step-$index" in keys) index += 1
    return "step-$index"
}

fun blankDraft() = RecipeDraft()

private fun branchOf(value: String): BranchMode = when (value) {
    "and" -> BranchMode.And
    "xor" -> BranchMode.Xor
    else -> BranchMode.None
}

fun detailToDraft(recipe: RecipeDetail): RecipeDraft {
    val keyById = recipe.nodes.associate { it.id to it.key }
    return RecipeDraft(
        title = recipe.title,
        description = recipe.description,
        notes = recipe.notes,
        cooks = recipe.cooks,
        visibility = recipe.visibility.toDomain(),
        nodes = recipe.nodes.sortedBy { it.ord }.map { node ->
            DraftNode(
                key = node.key,
                title = node.title,
                body = node.body,
                branchMode = branchOf(node.branchMode.value),
                joinMode = branchOf(node.joinMode.value),
                repeatMin = node.repeatMin,
                repeatMax = node.repeatMax,
                ord = node.ord,
                spans = node.spans.sortedBy { it.ord }.map {
                    DraftSpan(if (it.kind.value == "wait") SpanKind.Wait else SpanKind.Active, it.seconds)
                },
                ingredients = node.ingredients.map { item ->
                    DraftIngredient(
                        ingredientId = item.ingredientId,
                        qty = item.qty,
                        unit = item.unit,
                        optional = item.optional,
                        alts = item.alts.orEmpty().map { DraftIngredientAlt(it.altIngredientId, it.ratio, it.note) },
                        recipeId = item.recipeId,
                    )
                },
                tools = node.tools.map { item ->
                    DraftTool(
                        toolId = item.toolId,
                        optional = item.optional,
                        hold = if (item.hold.value == "span") ToolHold.Span else ToolHold.Active,
                        alts = item.alts.orEmpty().map { DraftToolAlt(it.altToolId, it.note) },
                    )
                },
            )
        },
        edges = recipe.edges.mapNotNull { edge ->
            val from = keyById[edge.fromNodeId] ?: return@mapNotNull null
            val to = keyById[edge.toNodeId] ?: return@mapNotNull null
            DraftEdge(from, to, edge.label)
        },
        photos = recipe.photos.orEmpty().map { DraftPhoto(it.id, it.alt.orEmpty()) },
        yieldQty = recipe.yieldQty,
        yieldUnit = recipe.yieldUnit,
        links = recipe.links.map { DraftLink(it.recipeId, it.note) },
    )
}

private fun BranchMode.nodeBranch() = when (this) {
    BranchMode.None -> ApiGateMode.None
    BranchMode.And -> ApiGateMode.And
    BranchMode.Xor -> ApiGateMode.Xor
}

private fun BranchMode.nodeJoin() = when (this) {
    BranchMode.None -> ApiGateMode.None
    BranchMode.And -> ApiGateMode.And
    BranchMode.Xor -> ApiGateMode.Xor
}

fun draftToWrite(draft: RecipeDraft): RecipeWrite {
    val keys = draft.nodes.mapTo(HashSet()) { it.key }
    val modes = deriveModes(draft.nodes, draft.edges)
    return RecipeWrite(
        title = draft.title.trim(),
        description = draft.description,
        notes = draft.notes,
        cooks = draft.cooks,
        visibility = if (draft.visibility == Visibility.Private) ApiVisibility.Private else ApiVisibility.Public,
        nodes = draft.nodes.mapIndexed { index, node ->
            val mode = modes[node.key]
            NodeWrite(
                key = node.key,
                title = node.title.trim(),
                body = node.body,
                branchMode = (mode?.branchMode ?: BranchMode.None).nodeBranch(),
                joinMode = (mode?.joinMode ?: BranchMode.None).nodeJoin(),
                repeatMin = node.repeatMin,
                repeatMax = node.repeatMax,
                ord = index,
                spans = node.spans.mapIndexed { ord, span ->
                    SpanWrite(ord, if (span.kind == SpanKind.Wait) ApiSpanKind.Wait else ApiSpanKind.Active, span.seconds)
                },
                ingredients = node.ingredients.map { item ->
                    NodeIngredientWrite(
                        ingredientId = item.ingredientId,
                        qty = item.qty,
                        unit = item.unit,
                        optional = item.optional,
                        alts = item.alts.map { IngredientSwapWrite(it.altIngredientId, it.ratio, it.note) },
                        recipeId = item.recipeId,
                    )
                },
                tools = node.tools.map { item ->
                    NodeToolWrite(
                        toolId = item.toolId,
                        optional = item.optional,
                        hold = if (item.hold == ToolHold.Span) ApiToolHold.Span else ApiToolHold.Active,
                        alts = item.alts.map { ToolSwapWrite(it.altToolId, it.note) },
                    )
                },
            )
        },
        edges = draft.edges
            .filter { it.from.isNotEmpty() && it.to.isNotEmpty() && it.from in keys && it.to in keys }
            .map { EdgeWrite(it.from, it.to, it.label) },
        photos = draft.photos.map { PhotoRef(it.id, it.alt) },
        links = draft.links.map { RecipeLinkWrite(it.recipeId, it.note.trim()) },
        yieldQty = draft.yieldQty,
        yieldUnit = draft.yieldUnit.takeIf { draft.yieldQty != null },
    )
}

fun stepSeconds(node: DraftNode): Int = node.spans.sumOf { it.seconds } * node.repeatMin

fun activeSeconds(node: DraftNode): Int =
    node.spans.filter { it.kind == SpanKind.Active }.sumOf { it.seconds } * node.repeatMin

/** Wall clock along the longest path, ignoring cook limits. A rough figure for the builder. */
fun roughSeconds(nodes: List<DraftNode>, edges: List<GraphEdge>): Int {
    val byKey = nodes.associateBy { it.key }
    val memo = HashMap<String, Int>()
    val visiting = HashSet<String>()
    fun finish(key: String): Int {
        memo[key]?.let { return it }
        if (key in visiting) return 0
        visiting += key
        val before = edges.filter { it.to == key }.maxOfOrNull { finish(it.from) } ?: 0
        visiting -= key
        val total = before + (byKey[key]?.let(::stepSeconds) ?: 0)
        memo[key] = total
        return total
    }
    return nodes.maxOfOrNull { finish(it.key) } ?: 0
}
