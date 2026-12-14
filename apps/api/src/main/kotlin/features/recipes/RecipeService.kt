package com.bieniucieniu.cookbook.features.recipes

import com.bieniucieniu.cookbook.core.http.ApiException
import com.bieniucieniu.cookbook.features.catalog.CatalogRepository
import com.bieniucieniu.cookbook.features.catalog.unknownIds
import com.bieniucieniu.cookbook.features.recipes.domain.CommentResponse
import com.bieniucieniu.cookbook.features.recipes.domain.CommentWrite
import com.bieniucieniu.cookbook.features.recipes.domain.EdgeResponse
import com.bieniucieniu.cookbook.features.recipes.domain.GateMode
import com.bieniucieniu.cookbook.features.recipes.domain.IngredientSwapResponse
import com.bieniucieniu.cookbook.features.recipes.domain.IngredientFactResponse
import com.bieniucieniu.cookbook.features.recipes.domain.IngredientUse
import com.bieniucieniu.cookbook.features.recipes.domain.NodeIngredientResponse
import com.bieniucieniu.cookbook.features.recipes.domain.PhotoRef
import com.bieniucieniu.cookbook.features.recipes.domain.NodeResponse
import com.bieniucieniu.cookbook.features.recipes.domain.NodeToolResponse
import com.bieniucieniu.cookbook.features.recipes.domain.ParallelPair
import com.bieniucieniu.cookbook.features.recipes.domain.Presence
import com.bieniucieniu.cookbook.features.auth.Actor
import com.bieniucieniu.cookbook.features.auth.AuthRepository
import com.bieniucieniu.cookbook.features.auth.nowSeconds
import com.bieniucieniu.cookbook.features.recipes.domain.GrantWrite
import com.bieniucieniu.cookbook.features.recipes.domain.RecipeDetail
import com.bieniucieniu.cookbook.features.recipes.domain.RecipeGrant
import com.bieniucieniu.cookbook.features.recipes.domain.RecipeListItem
import com.bieniucieniu.cookbook.features.recipes.domain.RecipePermission
import com.bieniucieniu.cookbook.features.recipes.domain.RecipeVisibility
import com.bieniucieniu.cookbook.features.recipes.domain.RecipeWrite
import com.bieniucieniu.cookbook.features.recipes.domain.SpanKind
import com.bieniucieniu.cookbook.features.recipes.domain.SpanResponse
import com.bieniucieniu.cookbook.features.recipes.domain.RecipeSummary
import com.bieniucieniu.cookbook.features.recipes.domain.ToolSwapResponse
import com.bieniucieniu.cookbook.features.recipes.domain.ToolFactResponse
import com.bieniucieniu.cookbook.features.recipes.domain.ToolHold
import com.bieniucieniu.cookbook.features.recipes.graph.Analysis
import com.bieniucieniu.cookbook.features.recipes.graph.GraphFailure
import com.bieniucieniu.cookbook.features.recipes.graph.InputEdge
import com.bieniucieniu.cookbook.features.recipes.graph.InputGraph
import com.bieniucieniu.cookbook.features.recipes.graph.InputIngredient
import com.bieniucieniu.cookbook.features.recipes.graph.InputNode
import com.bieniucieniu.cookbook.features.recipes.graph.InputSpan
import com.bieniucieniu.cookbook.features.recipes.graph.InputTool
import com.bieniucieniu.cookbook.features.recipes.graph.SearchAlt
import com.bieniucieniu.cookbook.features.recipes.graph.SearchQuery
import com.bieniucieniu.cookbook.features.recipes.graph.SearchRecipe
import com.bieniucieniu.cookbook.features.recipes.graph.SearchToolAlt
import com.bieniucieniu.cookbook.features.recipes.graph.analyze
import com.bieniucieniu.cookbook.features.recipes.graph.avoidNodes
import com.bieniucieniu.cookbook.features.recipes.graph.search
import com.bieniucieniu.cookbook.features.photos.PhotoStorage
import com.bieniucieniu.cookbook.features.photos.StorageException
import io.micronaut.http.HttpStatus
import io.micronaut.context.annotation.Context
import io.micronaut.context.annotation.Parallel
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

@Context
@Parallel
class RecipeService(
    private val recipes: RecipeRepository,
    private val catalog: CatalogRepository,
    private val users: AuthRepository,
    private val storage: PhotoStorage,
) {
    /** The reads are independent (each filters visibility in SQL), so they run in parallel on pooled connections. */
    suspend fun list(actorId: Long?, query: SearchQuery): List<RecipeListItem> = coroutineScope {
        val allergensAsync = async { allergensFor(query) }
        val visibleAsync = async { recipes.visibleSummaries(actorId) }
        val ingredientFactsAsync = async { recipes.visibleIngredientFacts(actorId).groupBy { it.recipeId } }
        val toolFactsAsync = async { recipes.visibleToolFacts(actorId).groupBy { it.recipeId } }
        val ingredientAltsAsync = async { recipes.visibleIngredientAlts(actorId).groupBy { it.recipeId } }
        val toolAltsAsync = async { recipes.visibleToolAlts(actorId).groupBy { it.recipeId } }
        val allergens = allergensAsync.await()
        val visible = visibleAsync.await()
        val ingredientFacts = ingredientFactsAsync.await()
        val toolFacts = toolFactsAsync.await()
        val ingredientAlts = ingredientAltsAsync.await()
        val toolAlts = toolAltsAsync.await()
        val meta = visible.associateBy { it.id }
        val rows = visible.map { row ->
            SearchRecipe(
                id = row.id,
                title = row.title,
                cooks = row.cooks,
                handsOnMinSeconds = row.handsOnMinSeconds,
                handsOnMaxSeconds = row.handsOnMaxSeconds,
                elapsedMinSeconds = row.elapsedMinSeconds,
                elapsedMaxSeconds = row.elapsedMaxSeconds,
                ingredientFacts = ingredientFacts[row.id].orEmpty().associate {
                    it.ingredientId to presence(it.presence)
                },
                toolFacts = toolFacts[row.id].orEmpty().associate {
                    it.toolId to presence(it.presence)
                },
                ingredientAlts = ingredientAlts[row.id].orEmpty().map {
                    SearchAlt(it.ingredientId, it.altIngredientId)
                },
                toolAlts = toolAlts[row.id].orEmpty().map {
                    SearchToolAlt(it.toolId, it.altToolId)
                },
                allergensByIngredient = allergens,
            )
        }
        search(rows, query).map { hit ->
            val recipe = hit.recipe
            val summary = meta.getValue(recipe.id)
            RecipeListItem(
                id = recipe.id,
                title = recipe.title,
                cooks = recipe.cooks,
                ownerId = summary.ownerId,
                visibility = visibility(summary.visibility),
                handsOnMinSeconds = recipe.handsOnMinSeconds,
                handsOnMaxSeconds = recipe.handsOnMaxSeconds,
                elapsedMinSeconds = recipe.elapsedMinSeconds,
                elapsedMaxSeconds = recipe.elapsedMaxSeconds,
                missingCount = hit.missingCount,
                dislikeHits = hit.dislikeHits,
            )
        }
    }

    /**
     * Two parallel steps: the recipe and the actor's grant (for the read check), then every graph read at once.
     * Nothing past the check is loaded for a recipe the actor cannot read.
     */
    suspend fun get(actorId: Long?, id: Long, query: SearchQuery): RecipeDetail = coroutineScope {
        val recipeAsync = async { recipes.recipe(id) }
        val grantAsync = async { actorId?.let { recipes.grantFor(id, it) } }
        val recipe = recipeAsync.await() ?: throw ApiException(HttpStatus.NOT_FOUND, listOf("recipe not found"))
        val acl = RecipeAcl(recipe.ownerId, visibility(recipe.visibility), grantAsync.await())
        decide(actorId, acl, RecipeAction.Read)?.let { throw ApiException(it, listOf("recipe not found")) }

        val photosAsync = async { recipes.photos(id).map { PhotoRef(it.id, it.alt) } }
        val commentsAsync = async { recipes.comments(id).map { it.toResponse() } }
        val nodesAsync = async { recipes.nodes(id) }
        val ingredientRowsAsync = async { recipes.nodeIngredients(id) }
        val toolRowsAsync = async { recipes.nodeTools(id) }
        val spanRowsAsync = async { recipes.spans(id) }
        val edgeRowsAsync = async { recipes.edges(id) }
        val ingredientAltsAsync = async { recipes.ingredientAlts(id) }
        val toolAltsAsync = async { recipes.toolAlts(id) }
        val ingredientFactsAsync = async { recipes.ingredientFacts(id) }
        val toolFactsAsync = async { recipes.toolFacts(id) }
        val allergensAsync = async { allergensFor(query) }
        val photos = photosAsync.await()
        val comments = commentsAsync.await()
        val nodes = nodesAsync.await()
        val ingredientRows = ingredientRowsAsync.await()
        val toolRows = toolRowsAsync.await()
        val spanRows = spanRowsAsync.await()
        val edgeRows = edgeRowsAsync.await()
        val ingredientAlts = ingredientAltsAsync.await()
        val toolAlts = toolAltsAsync.await()
        if (nodes.isEmpty()) {
            return@coroutineScope recipe.toDetail(photos, comments, summary = RecipeSummary(emptyList(), emptyList(), 0))
        }
        val ingredientsByNode = ingredientRows.groupBy { it.nodeId }
        val toolsByNode = toolRows.groupBy { it.nodeId }
        val spansByNode = spanRows.groupBy { it.nodeId }
        val analysis = try {
            analyze(storedGraph(recipe.cooks, nodes, edgeRows, spansByNode, ingredientsByNode, toolsByNode))
        } catch (failure: GraphFailure) {
            throw ApiException(HttpStatus.BAD_REQUEST, failure.errors)
        }
        val searchRecipe = SearchRecipe(
            id = recipe.id,
            title = recipe.title,
            cooks = recipe.cooks,
            handsOnMinSeconds = recipe.handsOnMinSeconds,
            handsOnMaxSeconds = recipe.handsOnMaxSeconds,
            elapsedMinSeconds = recipe.elapsedMinSeconds,
            elapsedMaxSeconds = recipe.elapsedMaxSeconds,
            ingredientFacts = analysis.ingredientFacts,
            toolFacts = analysis.toolFacts,
            ingredientAlts = ingredientAlts.map { SearchAlt(it.ingredientId, it.altIngredientId) },
            toolAlts = toolAlts.map { SearchToolAlt(it.toolId, it.altToolId) },
            allergensByIngredient = allergensAsync.await(),
        )
        val avoid = avoidNodes(analysis.alternatives, searchRecipe, query).map { it.toLong() }.sorted()
        val ingredientSwaps = ingredientAlts.groupBy { it.nodeId to it.ingredientId }
        val toolSwaps = toolAlts.groupBy { it.nodeId to it.toolId }
        val nodeResponses = nodes.map { node ->
            val ingredients = ingredientsByNode[node.id].orEmpty()
            val tools = toolsByNode[node.id].orEmpty()
            NodeResponse(
                id = node.id,
                key = node.key,
                title = node.title,
                body = node.body,
                branchMode = gate(node.branchMode),
                joinMode = gate(node.joinMode),
                repeatMin = node.repeatMin,
                repeatMax = node.repeatMax,
                ord = node.ord,
                spans = spansByNode[node.id].orEmpty().map {
                    SpanResponse(ord = it.ord, kind = spanKind(it.kind), seconds = it.seconds)
                },
                ingredients = ingredients.map { row ->
                    NodeIngredientResponse(
                        row.ingredientId,
                        row.slug,
                        row.qty,
                        row.unit,
                        row.optional,
                        ingredientSwaps[node.id to row.ingredientId].orEmpty().map {
                            IngredientSwapResponse(it.altIngredientId, it.slug, it.ratio, it.note)
                        },
                    )
                },
                ingredientMap = ingredients.associate { row ->
                    row.slug to IngredientUse(row.ingredientId, row.qty, row.unit, row.optional)
                },
                tools = tools.map { row ->
                    NodeToolResponse(
                        row.toolId,
                        row.slug,
                        row.optional,
                        toolHold(row.hold),
                        toolSwaps[node.id to row.toolId].orEmpty().map {
                            ToolSwapResponse(it.altToolId, it.slug, it.note)
                        },
                    )
                },
            )
        }
        val ingredientFacts = ingredientFactsAsync.await().map {
            IngredientFactResponse(it.ingredientId, presence(it.presence))
        }
        val toolFacts = toolFactsAsync.await().map { ToolFactResponse(it.toolId, presence(it.presence)) }
        recipe.toDetail(
            photos = photos,
            comments = comments,
            nodes = nodeResponses,
            edges = edgeRows.map { EdgeResponse(it.fromNodeId, it.toNodeId, it.label) },
            summary = summarize(
                nodeResponses,
                ingredientFacts.associate { it.ingredientId to it.presence },
                toolFacts.associate { it.toolId to it.presence },
            ),
            ingredientFacts = ingredientFacts,
            toolFacts = toolFacts,
            parallelPairs = analysis.parallelPairs.map { (left, right) ->
                ParallelPair(left.toLong(), right.toLong())
            }.sortedWith(compareBy({ it.nodeId }, { it.otherNodeId })),
            avoidNodeIds = avoid,
        )
    }

    /** The allergen map only matters when the query excludes something, so skip the table read otherwise. */
    private suspend fun allergensFor(query: SearchQuery): Map<Long, Set<Long>> =
        if (!query.hasExclusions) emptyMap()
        else catalog.allergensByIngredient().mapValues { (_, ids) -> ids.toSet() }

    suspend fun create(actor: Actor, write: RecipeWrite, ownerId: Long? = actor.userId): RecipeDetail {
        val analysis = prepare(write)
        val saved = recipes.insert(write, analysis, ownerId, actor.userId)
        deleteObjects(saved.removedPhotoKeys)
        return get(actor.userId, saved.id, SearchQuery())
    }

    suspend fun update(actor: Actor, id: Long, write: RecipeWrite): RecipeDetail {
        val current = recipes.recipe(id) ?: throw ApiException(HttpStatus.NOT_FOUND, listOf("recipe not found"))
        require(actor.userId, current, RecipeAction.Update)
        if (visibility(current.visibility) != write.visibility) {
            require(actor.userId, current, RecipeAction.ChangeVisibility)
        }
        val analysis = prepare(write)
        val removed = recipes.replace(id, write, analysis, actor.userId)
        deleteObjects(removed)
        return get(actor.userId, id, SearchQuery())
    }

    suspend fun delete(actor: Actor, id: Long) {
        val current = recipes.recipe(id) ?: throw ApiException(HttpStatus.NOT_FOUND, listOf("recipe not found"))
        require(actor.userId, current, RecipeAction.Delete)
        val keys = recipes.photos(id).map { it.storageKey }
        if (!recipes.delete(id)) throw ApiException(HttpStatus.NOT_FOUND, listOf("recipe not found"))
        deleteObjects(keys)
    }

    suspend fun comment(actor: Actor, id: Long, write: CommentWrite): CommentResponse {
        val current = recipes.recipe(id) ?: throw ApiException(HttpStatus.NOT_FOUND, listOf("recipe not found"))
        require(actor.userId, current, RecipeAction.Read)
        val errors = mutableListOf<String>()
        if (write.stepKey.isBlank()) errors += "stepKey must not be blank"
        if (write.body.isBlank()) errors += "body must not be blank"
        if (errors.isNotEmpty()) throw ApiException(HttpStatus.BAD_REQUEST, errors)
        val keys = recipes.nodes(id).map { it.key }.toSet()
        if (write.stepKey !in keys) throw ApiException(HttpStatus.BAD_REQUEST, listOf("unknown step ${write.stepKey}"))
        val user = users.userById(actor.userId) ?: throw ApiException(HttpStatus.UNAUTHORIZED, listOf("login required"))
        val createdAt = nowSeconds()
        val commentId = recipes.insertComment(id, write.stepKey, actor.userId, write.body, createdAt)
        return CommentResponse(commentId, write.stepKey, actor.userId, user.email, write.body, createdAt)
    }

    suspend fun deleteComment(actor: Actor, id: Long, commentId: Long) {
        val current = recipes.recipe(id) ?: throw ApiException(HttpStatus.NOT_FOUND, listOf("recipe not found"))
        val comment = recipes.comment(id, commentId) ?: throw ApiException(HttpStatus.NOT_FOUND, listOf("comment not found"))
        val allowed = comment.userId == actor.userId || (current.ownerId != null && current.ownerId == actor.userId)
        if (!allowed) {
            require(actor.userId, current, RecipeAction.Read)
            throw ApiException(HttpStatus.FORBIDDEN, listOf("forbidden"))
        }
        if (!recipes.deleteComment(id, commentId)) {
            throw ApiException(HttpStatus.NOT_FOUND, listOf("comment not found"))
        }
    }

    suspend fun grants(actor: Actor, id: Long): List<RecipeGrant> {
        val current = loadOwned(actor, id)
        return recipes.grants(current.id)
    }

    suspend fun grant(actor: Actor, id: Long, write: GrantWrite): List<RecipeGrant> {
        val current = loadOwned(actor, id)
        if (write.email.isBlank()) throw ApiException(HttpStatus.BAD_REQUEST, listOf("email is required"))
        val user = users.userByEmail(write.email)
            ?: throw ApiException(HttpStatus.NOT_FOUND, listOf("user not found"))
        if (user.id == current.ownerId) throw ApiException(HttpStatus.BAD_REQUEST, listOf("owner already has access"))
        recipes.upsertGrant(id, user.id, write.permission, actor.userId)
        return recipes.grants(id)
    }

    suspend fun revoke(actor: Actor, id: Long, userId: Long) {
        loadOwned(actor, id)
        recipes.deleteGrant(id, userId)
    }

    private suspend fun loadOwned(actor: Actor, id: Long): RecipeHead {
        val current = recipes.recipe(id) ?: throw ApiException(HttpStatus.NOT_FOUND, listOf("recipe not found"))
        require(actor.userId, current, RecipeAction.Grant)
        return current
    }

    private suspend fun require(actorId: Long?, recipe: RecipeHead, action: RecipeAction) {
        val denied = recipes.denial(actorId, recipe, action)
        if (denied != null) throw ApiException(denied, listOf(if (denied == HttpStatus.NOT_FOUND) "recipe not found" else "forbidden"))
    }

    private suspend fun prepare(write: RecipeWrite): Analysis {
        val errors = mutableListOf<String>()
        if (write.title.isBlank()) errors += "title must not be blank"
        if (write.nodes.any { it.key.isBlank() }) errors += "step key must not be blank"
        if (write.nodes.map { it.key }.size != write.nodes.map { it.key }.toSet().size) {
            errors += "step keys must be unique"
        }
        if (write.nodes.any { it.title.isBlank() }) errors += "step title must not be blank"
        if (write.nodes.any { node -> node.ingredients.any { it.qty != null && it.qty < 0.0 } }) {
            errors += "ingredient qty must be >= 0"
        }
        errors += stepItemErrors(write.nodes)
        val analysis = try {
            analyze(write.toGraph())
        } catch (failure: GraphFailure) {
            errors += failure.errors
            null
        }
        if (errors.isNotEmpty() || analysis == null) throw ApiException(HttpStatus.BAD_REQUEST, errors)
        val ingredientIds = write.nodes.flatMap { node ->
            node.ingredients.flatMap { use -> listOf(use.ingredientId) + use.alts.map { it.altIngredientId } }
        }.toSet()
        val toolIds = write.nodes.flatMap { node ->
            node.tools.flatMap { use -> listOf(use.toolId) + use.alts.map { it.altToolId } }
        }.toSet()
        unknownIds("ingredient", ingredientIds, catalog.ingredientIds())
        unknownIds("tool", toolIds, catalog.toolIds())
        return analysis
    }

    private suspend fun deleteObjects(storageKeys: List<String>) {
        for (storageKey in storageKeys) {
            try {
                storage.delete(photoObjectKey(storageKey))
            } catch (_: StorageException) {
                throw ApiException(HttpStatus.BAD_GATEWAY, listOf("photo storage failed"))
            }
        }
    }
}

private fun CommentRow.toResponse() = CommentResponse(
    id = id,
    stepKey = stepKey,
    userId = userId,
    email = email,
    body = body,
    createdAt = createdAt,
)

private fun RecipeHead.toDetail(
    photos: List<PhotoRef>,
    comments: List<CommentResponse>,
    summary: RecipeSummary,
    nodes: List<NodeResponse> = emptyList(),
    edges: List<EdgeResponse> = emptyList(),
    ingredientFacts: List<IngredientFactResponse> = emptyList(),
    toolFacts: List<ToolFactResponse> = emptyList(),
    parallelPairs: List<ParallelPair> = emptyList(),
    avoidNodeIds: List<Long> = emptyList(),
) = RecipeDetail(
    id = id,
    title = title,
    description = description,
    notes = notes,
    cooks = cooks,
    ownerId = ownerId,
    visibility = visibility(visibility),
    handsOnMinSeconds = handsOnMinSeconds,
    handsOnMaxSeconds = handsOnMaxSeconds,
    elapsedMinSeconds = elapsedMinSeconds,
    elapsedMaxSeconds = elapsedMaxSeconds,
    nodes = nodes,
    edges = edges,
    summary = summary,
    ingredientFacts = ingredientFacts,
    toolFacts = toolFacts,
    parallelPairs = parallelPairs,
    avoidNodeIds = avoidNodeIds,
    photos = photos,
    comments = comments,
)

private fun RecipeWrite.toGraph() = InputGraph(
    cooks = cooks,
    nodes = nodes.map { node ->
        InputNode(
            key = node.key,
            branch = node.branchMode,
            join = node.joinMode,
            repeatMin = node.repeatMin,
            repeatMax = node.repeatMax,
            spans = node.spans.map { InputSpan(it.ord, it.kind, it.seconds) },
            ingredients = node.ingredients.map { InputIngredient(it.ingredientId, it.optional) },
            tools = node.tools.map { InputTool(it.toolId, it.optional, it.hold) },
        )
    },
    edges = edges.map { InputEdge(it.from, it.to) },
)

private fun storedGraph(
    cooks: Int,
    nodes: List<NodeRow>,
    edges: List<EdgeRow>,
    spans: Map<Long, List<SpanRow>>,
    ingredients: Map<Long, List<NodeIngredientRow>>,
    tools: Map<Long, List<NodeToolRow>>,
) = InputGraph(
    cooks = cooks,
    nodes = nodes.map { node ->
        InputNode(
            key = node.id.toString(),
            branch = gate(node.branchMode),
            join = gate(node.joinMode),
            repeatMin = node.repeatMin,
            repeatMax = node.repeatMax,
            spans = spans[node.id].orEmpty().map { InputSpan(it.ord, spanKind(it.kind), it.seconds) },
            ingredients = ingredients[node.id].orEmpty().map { InputIngredient(it.ingredientId, it.optional) },
            tools = tools[node.id].orEmpty().map { InputTool(it.toolId, it.optional, toolHold(it.hold)) },
        )
    },
    edges = edges.map { InputEdge(it.fromNodeId.toString(), it.toNodeId.toString()) },
)

internal fun visibility(value: String): RecipeVisibility = when (value) {
    "private" -> RecipeVisibility.Private
    else -> RecipeVisibility.Public
}

// Unknown stored values fall back to the first entry (the column default).
private fun gate(value: String): GateMode = GateMode.entries.firstOrNull { it.db == value } ?: GateMode.None

private fun spanKind(value: String): SpanKind = SpanKind.entries.firstOrNull { it.db == value } ?: SpanKind.Active

private fun toolHold(value: String): ToolHold = ToolHold.entries.firstOrNull { it.db == value } ?: ToolHold.Active

private fun presence(value: String): Presence = Presence.entries.firstOrNull { it.db == value } ?: Presence.AllPaths
