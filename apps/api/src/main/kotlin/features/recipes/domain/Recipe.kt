package com.bieniucieniu.cookbook.features.recipes.domain

import com.fasterxml.jackson.annotation.JsonProperty
import io.micronaut.serde.annotation.Serdeable
import io.swagger.v3.oas.annotations.media.Schema

/** An enum stored as a text column. */
interface DbEnum {
    val db: String
}

/** The entry stored as [value]; unknown values fall back to [default] (the column default). */
inline fun <reified E> fromDb(value: String, default: E): E where E : Enum<E>, E : DbEnum =
    enumValues<E>().firstOrNull { it.db == value } ?: default

@Serdeable
enum class GateMode(override val db: String) : DbEnum {
    @JsonProperty("none") None("none"),
    @JsonProperty("and") And("and"),
    @JsonProperty("xor") Xor("xor"),
}

@Serdeable
enum class SpanKind(override val db: String) : DbEnum {
    @JsonProperty("active") Active("active"),
    @JsonProperty("wait") Wait("wait"),
}

@Serdeable
enum class ToolHold(override val db: String) : DbEnum {
    @JsonProperty("active") Active("active"),
    @JsonProperty("span") Span("span"),
}

@Serdeable
enum class Presence(override val db: String) : DbEnum {
    @JsonProperty("all_paths") AllPaths("all_paths"),
    @JsonProperty("some_paths") SomePaths("some_paths"),
}

@Serdeable
data class SpanWrite(val ord: Int, val kind: SpanKind, val seconds: Int)

/** Another ingredient this step accepts instead. `ratio` is swap quantity / original quantity. */
@Serdeable
data class IngredientSwapWrite(
    val altIngredientId: Long,
    val ratio: Double = 1.0,
    val note: String = "",
)

@Serdeable
data class ToolSwapWrite(
    val altToolId: Long,
    val note: String = "",
)

@Serdeable
data class NodeIngredientWrite(
    val ingredientId: Long,
    val qty: Double? = null,
    val unit: String? = null,
    val optional: Boolean = false,
    val alts: List<IngredientSwapWrite> = emptyList(),
    /** A recipe that makes this ingredient. The cook picks make or buy. */
    val recipeId: Long? = null,
)

@Serdeable
data class NodeToolWrite(
    val toolId: Long,
    val optional: Boolean = false,
    val hold: ToolHold = ToolHold.Active,
    val alts: List<ToolSwapWrite> = emptyList(),
)

@Serdeable
data class NodeWrite(
    val key: String,
    val title: String,
    val body: String = "",
    val branchMode: GateMode = GateMode.None,
    val joinMode: GateMode = GateMode.None,
    val repeatMin: Int = 1,
    val repeatMax: Int = 1,
    val ord: Int = 0,
    val spans: List<SpanWrite> = emptyList(),
    val ingredients: List<NodeIngredientWrite> = emptyList(),
    val tools: List<NodeToolWrite> = emptyList(),
)

@Serdeable
data class EdgeWrite(val from: String, val to: String, val label: String = "")

@Serdeable
enum class RecipeVisibility(override val db: String) : DbEnum {
    @JsonProperty("public") Public("public"),
    @JsonProperty("private") Private("private"),
}

@Serdeable
enum class RecipePermission(override val db: String) : DbEnum {
    @JsonProperty("read") Read("read"),
    @JsonProperty("write") Write("write"),
}

@Serdeable
data class PhotoRef(val id: Long, val alt: String = "")

@Serdeable
data class PhotoCreated(val id: Long, val url: String)

@Serdeable
data class PhotoUpload(val file: String)

@Serdeable
data class CommentWrite(val stepKey: String, val body: String)

@Serdeable
data class CommentResponse(
    val id: Long,
    val stepKey: String,
    val userId: Long,
    val email: String,
    val body: String,
    val createdAt: Long,
)

/** A recipe that goes well with this one. */
@Serdeable
data class RecipeLinkWrite(val recipeId: Long, val note: String = "")

@Serdeable
data class RecipeWrite(
    val title: String,
    val description: String = "",
    val notes: String = "",
    val cooks: Int = 1,
    val visibility: RecipeVisibility = RecipeVisibility.Public,
    val nodes: List<NodeWrite>,
    val edges: List<EdgeWrite> = emptyList(),
    val photos: List<PhotoRef> = emptyList(),
    /** How much one batch makes, so a parent using it as an ingredient can scale it. */
    val yieldQty: Double?,
    val yieldUnit: String?,
    /** Must be sent (`[]` for none): a client that does not know links gets a 400 instead of wiping them. */
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    val links: List<RecipeLinkWrite>?,
)

@Serdeable
data class RecipeGrant(
    val userId: Long,
    val email: String,
    val permission: RecipePermission,
)

@Serdeable
data class GrantWrite(
    val email: String,
    val permission: RecipePermission,
)

@Serdeable
data class IngredientUse(
    val id: Long,
    val qty: Double? = null,
    val unit: String? = null,
    val optional: Boolean = false,
)

@Serdeable
data class IngredientSwapResponse(
    val altIngredientId: Long,
    val slug: String,
    val ratio: Double,
    val note: String,
)

@Serdeable
data class ToolSwapResponse(
    val altToolId: Long,
    val slug: String,
    val note: String,
)

@Serdeable
data class NodeIngredientResponse(
    val ingredientId: Long,
    val slug: String,
    val qty: Double? = null,
    val unit: String? = null,
    val optional: Boolean = false,
    val alts: List<IngredientSwapResponse> = emptyList(),
    val recipeId: Long? = null,
)

@Serdeable
data class NodeToolResponse(
    val toolId: Long,
    val slug: String,
    val optional: Boolean = false,
    val hold: ToolHold = ToolHold.Active,
    val alts: List<ToolSwapResponse> = emptyList(),
)

@Serdeable
data class SpanResponse(val ord: Int, val kind: SpanKind, val seconds: Int)

@Serdeable
data class NodeResponse(
    val id: Long,
    val key: String,
    val title: String,
    val body: String,
    val branchMode: GateMode,
    val joinMode: GateMode,
    val repeatMin: Int,
    val repeatMax: Int,
    val ord: Int,
    val spans: List<SpanResponse>,
    val ingredients: List<NodeIngredientResponse>,
    val ingredientMap: Map<String, IngredientUse>,
    val tools: List<NodeToolResponse>,
)

@Serdeable
data class EdgeResponse(val fromNodeId: Long, val toNodeId: Long, val label: String)

/** One summed amount. Uses with no quantity add nothing; `qty` stays null when no use had one. */
@Serdeable
data class SummaryAmount(val qty: Double? = null, val unit: String? = null)

@Serdeable
data class SummaryIngredientSwap(
    val altIngredientId: Long,
    val slug: String,
    val ratio: Double,
    val note: String,
    val stepKeys: List<String>,
)

@Serdeable
data class SummaryToolSwap(
    val altToolId: Long,
    val slug: String,
    val note: String,
    val stepKeys: List<String>,
)

@Serdeable
data class SummaryIngredient(
    val ingredientId: Long,
    val slug: String,
    val amounts: List<SummaryAmount>,
    val optional: Boolean,
    val presence: Presence,
    val stepKeys: List<String>,
    val alts: List<SummaryIngredientSwap>,
    /** A recipe that makes it (the first step use that names one). */
    val recipeId: Long? = null,
)

@Serdeable
data class SummaryTool(
    val toolId: Long,
    val slug: String,
    val optional: Boolean,
    val presence: Presence,
    val stepKeys: List<String>,
    val alts: List<SummaryToolSwap>,
)

/** The recipe-level lists. Only a sum of the steps; nothing here is stored on its own. */
@Serdeable
data class RecipeSummary(
    val ingredients: List<SummaryIngredient>,
    val tools: List<SummaryTool>,
    val stepCount: Int,
)

@Serdeable
data class IngredientFactResponse(val ingredientId: Long, val presence: Presence)

@Serdeable
data class ToolFactResponse(val toolId: Long, val presence: Presence)

@Serdeable
data class ParallelPair(val nodeId: Long, val otherNodeId: Long)

@Serdeable
data class RecipeListItem(
    val id: Long,
    val title: String,
    val cooks: Int,
    val ownerId: Long?,
    val visibility: RecipeVisibility,
    val handsOnMinSeconds: Int,
    val handsOnMaxSeconds: Int,
    val elapsedMinSeconds: Int,
    val elapsedMaxSeconds: Int,
    val missingCount: Int,
    val dislikeHits: Int,
)

@Serdeable
data class RecipeLinkResponse(val recipeId: Long, val note: String)

/**
 * A recipe this one reaches: the sub-recipe of an ingredient (at any depth) or a linked recipe (and its
 * sub-recipes). Only recipes the reader may open. The client sums the summaries it picks.
 */
@Serdeable
data class RelatedRecipe(
    val id: Long,
    val title: String,
    val cooks: Int,
    val yieldQty: Double?,
    val yieldUnit: String?,
    val handsOnMinSeconds: Int,
    val handsOnMaxSeconds: Int,
    val elapsedMinSeconds: Int,
    val elapsedMaxSeconds: Int,
    val summary: RecipeSummary,
)

@Serdeable
data class RecipeDetail(
    val id: Long,
    val title: String,
    val description: String,
    val notes: String,
    val cooks: Int,
    val ownerId: Long?,
    val visibility: RecipeVisibility,
    val handsOnMinSeconds: Int,
    val handsOnMaxSeconds: Int,
    val elapsedMinSeconds: Int,
    val elapsedMaxSeconds: Int,
    val nodes: List<NodeResponse>,
    val edges: List<EdgeResponse>,
    val summary: RecipeSummary,
    val ingredientFacts: List<IngredientFactResponse>,
    val toolFacts: List<ToolFactResponse>,
    val parallelPairs: List<ParallelPair>,
    val avoidNodeIds: List<Long> = emptyList(),
    val photos: List<PhotoRef> = emptyList(),
    val comments: List<CommentResponse> = emptyList(),
    val yieldQty: Double?,
    val yieldUnit: String?,
    val links: List<RecipeLinkResponse>,
    val related: List<RelatedRecipe>,
)
