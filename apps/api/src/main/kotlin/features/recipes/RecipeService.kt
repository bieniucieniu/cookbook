package com.bieniucieniu.cookbook.features.recipes

import com.bieniucieniu.cookbook.core.http.ApiException
import com.bieniucieniu.cookbook.core.http.forbidden
import com.bieniucieniu.cookbook.core.http.notFound
import com.bieniucieniu.cookbook.features.auth.loginRequired
import com.bieniucieniu.cookbook.features.recipes.domain.fromDb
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
import com.bieniucieniu.cookbook.features.recipes.domain.RecipeLinkResponse
import com.bieniucieniu.cookbook.features.recipes.domain.RecipeListItem
import com.bieniucieniu.cookbook.features.recipes.domain.RelatedRecipe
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
import io.micronaut.http.HttpStatus
import io.micronaut.context.annotation.Context
import io.micronaut.context.annotation.Parallel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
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
    /** Alternatives only change the result when the query excludes or has something, so they are skipped otherwise. */
    suspend fun list(actorId: Long?, query: SearchQuery): List<RecipeListItem> = coroutineScope {
        val allergensAsync = async { allergensFor(query) }
        val visibleAsync = async { recipes.visibleSummaries(actorId) }
        val ingredientFactsAsync = async { recipes.visibleIngredientFacts(actorId).groupBy { it.recipeId } }
        val toolFactsAsync = async { recipes.visibleToolFacts(actorId).groupBy { it.recipeId } }
        val ingredientAltsAsync = async {
            if (!query.hasExclusions && query.haveIngredientIds.isEmpty()) emptyMap()
            else recipes.visibleIngredientAlts(actorId).groupBy { it.recipeId }
        }
        val toolAltsAsync = async {
            if (query.haveToolIds.isEmpty()) emptyMap() else recipes.visibleToolAlts(actorId).groupBy { it.recipeId }
        }
        val allergens = allergensAsync.await()
        val visible = visibleAsync.await()
        val ingredientFacts = ingredientFactsAsync.await()
        val toolFacts = toolFactsAsync.await()
        val ingredientAlts = ingredientAltsAsync.await()
        val toolAlts = toolAltsAsync.await()
        val byId = visible.associateBy { it.id }
        val rows = visible.map { row ->
            SearchRecipe(
                id = row.id,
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
            val row = byId.getValue(hit.recipe.id)
            RecipeListItem(
                id = row.id,
                title = row.title,
                cooks = row.cooks,
                ownerId = row.ownerId,
                visibility = visibility(row.visibility),
                handsOnMinSeconds = row.handsOnMinSeconds,
                handsOnMaxSeconds = row.handsOnMaxSeconds,
                elapsedMinSeconds = row.elapsedMinSeconds,
                elapsedMaxSeconds = row.elapsedMaxSeconds,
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
        val recipe = recipeAsync.await() ?: throw notFound("recipe")
        val acl = RecipeAcl(recipe.ownerId, visibility(recipe.visibility), grantAsync.await())
        decide(actorId, acl, RecipeAction.Read)?.let { throw denied(it) }

        val photosAsync = async { recipes.photos(id).map { PhotoRef(it.id, it.alt) } }
        val commentsAsync = async { recipes.comments(id).map { it.toResponse() } }
        val linksAsync = async { recipes.links(id) }
        val graphAsync = async { loadGraph(id) }
        val allergensAsync = async { allergensFor(query) }
        val photos = photosAsync.await()
        val comments = commentsAsync.await()
        val links = linksAsync.await()
        val graph = graphAsync.await()
        val relatedAsync = async { related(actorId, id, graph.subRecipeIds, links.map { it.linkedRecipeId }) }
        val linkResponses = links.map { RecipeLinkResponse(it.linkedRecipeId, it.note) }
        if (graph.nodes.isEmpty()) {
            return@coroutineScope recipe.toDetail(
                photos,
                comments,
                summary = RecipeSummary(emptyList(), emptyList(), 0),
                links = linkResponses,
                related = relatedAsync.await(),
            )
        }
        val analysis = try {
            analyze(graph.input(recipe.cooks))
        } catch (failure: GraphFailure) {
            throw ApiException(HttpStatus.BAD_REQUEST, failure.errors)
        }
        val searchRecipe = SearchRecipe(
            id = recipe.id,
            ingredientFacts = analysis.ingredientFacts,
            toolFacts = analysis.toolFacts,
            ingredientAlts = graph.ingredientAlts.map { SearchAlt(it.ingredientId, it.altIngredientId) },
            toolAlts = graph.toolAlts.map { SearchToolAlt(it.toolId, it.altToolId) },
            allergensByIngredient = allergensAsync.await(),
        )
        val avoid = avoidNodes(analysis.alternatives, searchRecipe, query).map { it.toLong() }.sorted()
        val nodeResponses = graph.responses()
        val edgeRows = graph.edges
        // The same facts the write stored: both come from analyzing this graph.
        recipe.toDetail(
            photos = photos,
            comments = comments,
            nodes = nodeResponses,
            edges = edgeRows.map { EdgeResponse(it.fromNodeId, it.toNodeId, it.label) },
            summary = summarize(nodeResponses, analysis.ingredientFacts, analysis.toolFacts),
            ingredientFacts = analysis.ingredientFacts.toSortedMap().map { (id, presence) -> IngredientFactResponse(id, presence) },
            toolFacts = analysis.toolFacts.toSortedMap().map { (id, presence) -> ToolFactResponse(id, presence) },
            parallelPairs = analysis.parallelPairs.map { (left, right) ->
                ParallelPair(left.toLong(), right.toLong())
            }.sortedWith(compareBy({ it.nodeId }, { it.otherNodeId })),
            avoidNodeIds = avoid,
            links = linkResponses,
            related = relatedAsync.await(),
        )
    }

    /** Every graph read of one recipe, in parallel. */
    private suspend fun loadGraph(id: Long): LoadedGraph = coroutineScope {
        val nodes = async { recipes.nodes(id) }
        val ingredients = async { recipes.nodeIngredients(id) }
        val tools = async { recipes.nodeTools(id) }
        val spans = async { recipes.spans(id) }
        val edges = async { recipes.edges(id) }
        val ingredientAlts = async { recipes.ingredientAlts(id) }
        val toolAlts = async { recipes.toolAlts(id) }
        LoadedGraph(
            nodes.await(),
            edges.await(),
            spans.await(),
            ingredients.await(),
            tools.await(),
            ingredientAlts.await(),
            toolAlts.await(),
        )
    }

    /**
     * The recipes [rootId] reaches that [actorId] may open, one level at a time: sub-recipes at any depth,
     * linked recipes one hop (with their sub-recipes). Each comes with its own summary; the client sums them.
     */
    private suspend fun related(
        actorId: Long?,
        rootId: Long,
        subRecipeIds: Set<Long>,
        linkIds: List<Long>,
    ): List<RelatedRecipe> = coroutineScope {
        val seen = mutableSetOf(rootId)
        val found = mutableListOf<RelatedRecipe>()
        var level = (subRecipeIds + linkIds).filterTo(linkedSetOf()) { it !in seen }
        while (level.isNotEmpty() && found.size < MAX_RELATED) {
            seen += level
            val readable = recipes.readableIds(level, actorId)
            val loaded = level.filter { it in readable }.map { id -> async { relatedRecipe(id) } }.awaitAll().filterNotNull()
            found += loaded.map { it.first }
            level = loaded.flatMap { it.second }.filterTo(linkedSetOf()) { it !in seen }
        }
        found.take(MAX_RELATED)
    }

    /** One related recipe with its summary (presence from the stored facts), and the recipes its ingredients are made with. */
    private suspend fun relatedRecipe(id: Long): Pair<RelatedRecipe, Set<Long>>? = coroutineScope {
        val headAsync = async { recipes.recipe(id) }
        val graphAsync = async { loadGraph(id) }
        val ingredientFactsAsync = async { recipes.ingredientFacts(id) }
        val toolFactsAsync = async { recipes.toolFacts(id) }
        val head = headAsync.await() ?: return@coroutineScope null
        val graph = graphAsync.await()
        val summary = summarize(
            graph.responses(),
            ingredientFactsAsync.await().associate { it.ingredientId to presence(it.presence) },
            toolFactsAsync.await().associate { it.toolId to presence(it.presence) },
        )
        RelatedRecipe(
            id = head.id,
            title = head.title,
            cooks = head.cooks,
            yieldQty = head.yieldQty,
            yieldUnit = head.yieldUnit,
            handsOnMinSeconds = head.handsOnMinSeconds,
            handsOnMaxSeconds = head.handsOnMaxSeconds,
            elapsedMinSeconds = head.elapsedMinSeconds,
            elapsedMaxSeconds = head.elapsedMaxSeconds,
            summary = summary,
        ) to graph.subRecipeIds
    }

    /** The allergen map only matters when the query excludes something, so skip the table read otherwise. */
    private suspend fun allergensFor(query: SearchQuery): Map<Long, Set<Long>> =
        if (!query.hasExclusions) emptyMap()
        else catalog.allergensByIngredient().mapValues { (_, ids) -> ids.toSet() }

    suspend fun create(actor: Actor, write: RecipeWrite, ownerId: Long? = actor.userId): RecipeDetail {
        val analysis = prepare(write, actor.userId, selfId = null)
        val saved = recipes.insert(write, analysis, ownerId, actor.userId)
        deleteObjects(saved.removedPhotoKeys)
        return get(actor.userId, saved.id, SearchQuery())
    }

    suspend fun update(actor: Actor, id: Long, write: RecipeWrite): RecipeDetail {
        val current = load(actor, id, RecipeAction.Update)
        if (visibility(current.visibility) != write.visibility) {
            require(actor.userId, current, RecipeAction.ChangeVisibility)
        }
        val analysis = prepare(write, actor.userId, selfId = id)
        val removed = recipes.replace(id, write, analysis, actor.userId)
        deleteObjects(removed)
        return get(actor.userId, id, SearchQuery())
    }

    suspend fun delete(actor: Actor, id: Long) {
        load(actor, id, RecipeAction.Delete)
        val keys = recipes.photos(id).map { it.storageKey }
        if (!recipes.delete(id)) throw notFound("recipe")
        deleteObjects(keys)
    }

    suspend fun comment(actor: Actor, id: Long, write: CommentWrite): CommentResponse {
        load(actor, id, RecipeAction.Read)
        val errors = mutableListOf<String>()
        if (write.stepKey.isBlank()) errors += "stepKey must not be blank"
        if (write.body.isBlank()) errors += "body must not be blank"
        if (errors.isNotEmpty()) throw ApiException(HttpStatus.BAD_REQUEST, errors)
        val keys = recipes.nodes(id).map { it.key }.toSet()
        if (write.stepKey !in keys) throw ApiException(HttpStatus.BAD_REQUEST, listOf("unknown step ${write.stepKey}"))
        val user = users.userById(actor.userId) ?: throw loginRequired()
        val createdAt = nowSeconds()
        val commentId = recipes.insertComment(id, write.stepKey, actor.userId, write.body, createdAt)
        return CommentResponse(commentId, write.stepKey, actor.userId, user.email, write.body, createdAt)
    }

    suspend fun deleteComment(actor: Actor, id: Long, commentId: Long) {
        val current = recipes.recipe(id) ?: throw notFound("recipe")
        val comment = recipes.comment(id, commentId) ?: throw notFound("comment")
        val allowed = comment.userId == actor.userId || (current.ownerId != null && current.ownerId == actor.userId)
        if (!allowed) {
            require(actor.userId, current, RecipeAction.Read)
            throw forbidden()
        }
        if (!recipes.deleteComment(id, commentId)) throw notFound("comment")
    }

    suspend fun grants(actor: Actor, id: Long): List<RecipeGrant> {
        load(actor, id, RecipeAction.Grant)
        return recipes.grants(id)
    }

    suspend fun grant(actor: Actor, id: Long, write: GrantWrite): List<RecipeGrant> {
        val current = load(actor, id, RecipeAction.Grant)
        if (write.email.isBlank()) throw ApiException(HttpStatus.BAD_REQUEST, listOf("email is required"))
        val user = users.userByEmail(write.email)
            ?: throw notFound("user")
        if (user.id == current.ownerId) throw ApiException(HttpStatus.BAD_REQUEST, listOf("owner already has access"))
        recipes.upsertGrant(id, user.id, write.permission, actor.userId)
        return recipes.grants(id)
    }

    suspend fun revoke(actor: Actor, id: Long, userId: Long) {
        load(actor, id, RecipeAction.Grant)
        recipes.deleteGrant(id, userId)
    }

    /** The recipe [actor] may run [action] on; 404 or 403 otherwise. */
    private suspend fun load(actor: Actor, id: Long, action: RecipeAction): RecipeHead {
        val current = recipes.recipe(id) ?: throw notFound("recipe")
        require(actor.userId, current, action)
        return current
    }

    private suspend fun require(actorId: Long?, recipe: RecipeHead, action: RecipeAction) {
        recipes.denial(actorId, recipe, action)?.let { throw denied(it) }
    }

    private suspend fun prepare(write: RecipeWrite, actorId: Long, selfId: Long?): Analysis {
        val errors = mutableListOf<String>()
        if (write.yieldQty != null && write.yieldQty <= 0.0) errors += "yieldQty must be > 0"
        val subRecipeIds = write.nodes.flatMap { node -> node.ingredients.mapNotNull { it.recipeId } }.toSet()
        if (write.links == null) errors += "links is required (send [] for none)"
        val linkIds = write.links.orEmpty().map { it.recipeId }
        if (linkIds.size != linkIds.toSet().size) errors += "a recipe is linked twice"
        if (selfId != null && selfId in linkIds) errors += "a recipe cannot link to itself"
        if (selfId != null && selfId in subRecipeIds) errors += "a recipe cannot be made with itself"
        if (write.title.isBlank()) errors += "title must not be blank"
        // Blank and duplicate step keys are reported by analyze().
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
        unknownIds("ingredient", ingredientIds, catalog::ingredientIds)
        unknownIds("tool", toolIds, catalog::toolIds)
        val referenced = subRecipeIds + linkIds
        val unknown = (referenced - recipes.readableIds(referenced, actorId)).sorted()
        if (unknown.isNotEmpty()) throw ApiException(HttpStatus.BAD_REQUEST, unknown.map { "unknown recipe $it" })
        if (selfId != null && selfId in recipes.subRecipeReach(subRecipeIds)) {
            throw ApiException(HttpStatus.BAD_REQUEST, listOf("sub-recipes must not loop back to this recipe"))
        }
        return analysis
    }

    private suspend fun deleteObjects(storageKeys: List<String>) {
        for (storageKey in storageKeys) storage.delete(photoObjectKey(storageKey))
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
    links: List<RecipeLinkResponse>,
    related: List<RelatedRecipe>,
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
    yieldQty = yieldQty,
    yieldUnit = yieldUnit,
    links = links,
    related = related,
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

/** Linked and sub-recipes a detail lists at most. */
private const val MAX_RELATED = 32

/** The stored rows of one recipe's graph. */
private class LoadedGraph(
    val nodes: List<NodeRow>,
    val edges: List<EdgeRow>,
    spans: List<SpanRow>,
    ingredients: List<NodeIngredientRow>,
    tools: List<NodeToolRow>,
    val ingredientAlts: List<NodeIngredientAltRow>,
    val toolAlts: List<NodeToolAltRow>,
) {
    private val spansByNode = spans.groupBy { it.nodeId }
    private val ingredientsByNode = ingredients.groupBy { it.nodeId }
    private val toolsByNode = tools.groupBy { it.nodeId }

    val subRecipeIds: Set<Long> = ingredients.mapNotNullTo(linkedSetOf()) { it.recipeId }

    fun input(cooks: Int) = InputGraph(
        cooks = cooks,
        nodes = nodes.map { node ->
            InputNode(
                key = node.id.toString(),
                branch = gate(node.branchMode),
                join = gate(node.joinMode),
                repeatMin = node.repeatMin,
                repeatMax = node.repeatMax,
                spans = spansByNode[node.id].orEmpty().map { InputSpan(it.ord, spanKind(it.kind), it.seconds) },
                ingredients = ingredientsByNode[node.id].orEmpty().map { InputIngredient(it.ingredientId, it.optional) },
                tools = toolsByNode[node.id].orEmpty().map { InputTool(it.toolId, it.optional, toolHold(it.hold)) },
            )
        },
        edges = edges.map { InputEdge(it.fromNodeId.toString(), it.toNodeId.toString()) },
    )

    fun responses(): List<NodeResponse> {
        val ingredientSwaps = ingredientAlts.groupBy { it.nodeId to it.ingredientId }
        val toolSwaps = toolAlts.groupBy { it.nodeId to it.toolId }
        return nodes.map { node ->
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
                        row.recipeId,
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
    }
}

internal fun visibility(value: String): RecipeVisibility = fromDb(value, RecipeVisibility.Public)

private fun gate(value: String): GateMode = fromDb(value, GateMode.None)

private fun spanKind(value: String): SpanKind = fromDb(value, SpanKind.Active)

private fun toolHold(value: String): ToolHold = fromDb(value, ToolHold.Active)

private fun presence(value: String): Presence = fromDb(value, Presence.AllPaths)

/** A [decide] status as the error the recipe routes answer with. */
private fun denied(status: HttpStatus): ApiException =
    if (status == HttpStatus.NOT_FOUND) notFound("recipe") else ApiException(status, listOf("forbidden"))
