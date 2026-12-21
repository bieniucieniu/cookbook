package com.bieniucieniu.cookbook.features.recipes

import com.bieniucieniu.cookbook.core.http.ApiException
import com.bieniucieniu.cookbook.core.http.forbidden
import com.bieniucieniu.cookbook.core.http.mapped
import com.bieniucieniu.cookbook.core.http.notFound
import com.bieniucieniu.cookbook.features.recipes.domain.PhotoRef
import com.bieniucieniu.cookbook.features.recipes.domain.RecipeGrant
import com.bieniucieniu.cookbook.features.recipes.domain.RecipePermission
import com.bieniucieniu.cookbook.features.recipes.domain.fromDb
import com.bieniucieniu.cookbook.features.recipes.domain.RecipeWrite
import com.bieniucieniu.cookbook.features.recipes.graph.Analysis
import io.micronaut.http.HttpStatus
import io.micronaut.transaction.annotation.Transactional
import jakarta.inject.Singleton

data class SavedRecipe(val id: Long, val removedPhotoKeys: List<String>)

fun photoObjectKey(storageKey: String): String = "photos/$storageKey"

@Singleton
open class RecipeRepository(private val queries: RecipeQueries) {
    suspend fun visibleSummaries(userId: Long?): List<RecipeListRow> = queries.selectVisibleSummaries(userId)

    suspend fun recipe(id: Long): RecipeHead? = queries.recipeById(id)

    suspend fun grantFor(recipeId: Long, userId: Long): RecipePermission? =
        queries.grantForUser(recipeId, userId)?.let { permission(it.permission) }

    suspend fun grants(recipeId: Long): List<RecipeGrant> =
        queries.grantsForRecipe(recipeId).map { RecipeGrant(it.userId, it.email, permission(it.permission)) }

    suspend fun upsertGrant(recipeId: Long, userId: Long, permission: RecipePermission, grantedBy: Long) {
        mapped { queries.upsertGrant(recipeId, userId, permission.db, grantedBy) }
    }

    suspend fun deleteGrant(recipeId: Long, userId: Long) {
        mapped { queries.deleteGrant(recipeId, userId) }
    }

    suspend fun nodes(recipeId: Long): List<NodeRow> = queries.selectNodes(recipeId)

    suspend fun edges(recipeId: Long): List<EdgeRow> = queries.selectEdges(recipeId)

    suspend fun spans(recipeId: Long): List<SpanRow> = queries.selectSpans(recipeId)

    suspend fun nodeIngredients(recipeId: Long): List<NodeIngredientRow> = queries.selectNodeIngredients(recipeId)

    suspend fun nodeTools(recipeId: Long): List<NodeToolRow> = queries.selectNodeTools(recipeId)

    suspend fun ingredientAlts(recipeId: Long): List<NodeIngredientAltRow> = queries.selectNodeIngredientAlts(recipeId)

    suspend fun toolAlts(recipeId: Long): List<NodeToolAltRow> = queries.selectNodeToolAlts(recipeId)

    /** Facts and alternatives of the recipes [userId] may list (null = anonymous: public only). */
    suspend fun visibleIngredientFacts(userId: Long?): List<IngredientFactRow> = queries.selectVisibleIngredientFacts(userId)

    suspend fun visibleToolFacts(userId: Long?): List<ToolFactRow> = queries.selectVisibleToolFacts(userId)

    suspend fun visibleIngredientAlts(userId: Long?): List<RecipeIngredientAltRow> =
        queries.selectVisibleNodeIngredientAlts(userId)

    suspend fun visibleToolAlts(userId: Long?): List<RecipeToolAltRow> = queries.selectVisibleNodeToolAlts(userId)

    suspend fun links(recipeId: Long): List<LinkRow> = queries.selectLinks(recipeId)

    suspend fun ingredientFacts(recipeId: Long): List<IngredientFactRow> = queries.selectIngredientFacts(recipeId)

    suspend fun toolFacts(recipeId: Long): List<ToolFactRow> = queries.selectToolFacts(recipeId)

    /** The [ids] that [userId] may open. */
    suspend fun readableIds(ids: Collection<Long>, userId: Long?): Set<Long> =
        if (ids.isEmpty()) emptySet() else queries.selectReadableIds(ids, userId).map { it.id }.toSet()

    /** [ids] plus every recipe their ingredients are made with, at any depth. */
    suspend fun subRecipeReach(ids: Collection<Long>): Set<Long> =
        if (ids.isEmpty()) emptySet() else queries.selectSubRecipeReach(ids).map { it.id }.toSet()

    suspend fun photos(recipeId: Long): List<PhotoRow> = queries.selectPhotosForRecipe(recipeId)

    suspend fun photo(id: Long): PhotoRow? = queries.photoById(id)

    suspend fun comments(recipeId: Long): List<CommentRow> = queries.selectCommentsForRecipe(recipeId)

    suspend fun comment(recipeId: Long, commentId: Long): CommentRow? = queries.commentById(commentId, recipeId)

    suspend fun insertPhoto(ownerId: Long, storageKey: String, contentType: String, createdAt: Long): Long =
        mapped { queries.insertPhoto(ownerId, storageKey, contentType, createdAt) }

    suspend fun deletePhoto(id: Long) {
        mapped { queries.deletePhoto(id) }
    }

    suspend fun insertComment(recipeId: Long, stepKey: String, userId: Long, body: String, createdAt: Long): Long =
        mapped { queries.insertComment(recipeId, stepKey, userId, body, createdAt) }

    suspend fun deleteComment(recipeId: Long, commentId: Long): Boolean =
        mapped { queries.deleteComment(recipeId, commentId) } == 1L

    suspend fun insert(write: RecipeWrite, analysis: Analysis, ownerId: Long?, actorId: Long): SavedRecipe =
        mapped { insertTx(write, analysis, ownerId, actorId) }

    suspend fun replace(id: Long, write: RecipeWrite, analysis: Analysis, actorId: Long): List<String> =
        mapped { replaceTx(id, write, analysis, actorId) }

    suspend fun delete(id: Long): Boolean = mapped { queries.deleteRecipe(id) } == 1L

    @Transactional
    open suspend fun insertTx(write: RecipeWrite, analysis: Analysis, ownerId: Long?, actorId: Long): SavedRecipe {
        val id = queries.insertRecipe(
            title = write.title,
            cooks = write.cooks,
            ownerId = ownerId,
            visibility = write.visibility.db,
            description = write.description,
            notes = write.notes,
            yieldQty = write.yieldQty,
            yieldUnit = write.yieldUnit?.trim()?.ifEmpty { null },
        )
        writeGraph(id, write, analysis)
        val removed = attachPhotos(id, actorId, write.photos)
        return SavedRecipe(id, removed)
    }

    /** Throws 404 inside the transaction so nothing is written for a recipe that vanished. */
    @Transactional
    open suspend fun replaceTx(id: Long, write: RecipeWrite, analysis: Analysis, actorId: Long): List<String> {
        val updated = queries.updateRecipe(
            id = id,
            title = write.title,
            cooks = write.cooks,
            visibility = write.visibility.db,
            description = write.description,
            notes = write.notes,
            yieldQty = write.yieldQty,
            yieldUnit = write.yieldUnit?.trim()?.ifEmpty { null },
            actorId = actorId,
        )
        if (updated == 0L) throw notFound("recipe")
        writeGraph(id, write, analysis)
        return attachPhotos(id, actorId, write.photos)
    }

    private suspend fun writeGraph(recipeId: Long, write: RecipeWrite, analysis: Analysis) {
        queries.deleteIngredientFacts(recipeId)
        queries.deleteToolFacts(recipeId)
        queries.deleteTime(recipeId)
        queries.deleteNodes(recipeId)
        val ids = mutableMapOf<String, Long>()
        for (node in write.nodes) {
            val nodeId = queries.insertNode(
                recipeId = recipeId,
                key = node.key,
                title = node.title,
                body = node.body,
                branchMode = node.branchMode.db,
                joinMode = node.joinMode.db,
                repeatMin = node.repeatMin,
                repeatMax = node.repeatMax,
                ord = node.ord,
            )
            ids[node.key] = nodeId
            for (span in node.spans) {
                queries.insertSpan(nodeId, span.ord, span.kind.db, span.seconds)
            }
            for (ingredient in node.ingredients) {
                val useId = queries.insertNodeIngredient(
                    nodeId = nodeId,
                    ingredientId = ingredient.ingredientId,
                    qty = ingredient.qty,
                    unit = ingredient.unit,
                    optional = ingredient.optional,
                    recipeId = ingredient.recipeId,
                )
                for (alt in ingredient.alts) {
                    queries.insertNodeIngredientAlt(useId, alt.altIngredientId, alt.ratio, alt.note)
                }
            }
            for (tool in node.tools) {
                val useId = queries.insertNodeTool(nodeId, tool.toolId, tool.optional, tool.hold.db)
                for (alt in tool.alts) {
                    queries.insertNodeToolAlt(useId, alt.altToolId, alt.note)
                }
            }
        }
        for (edge in write.edges) {
            queries.insertEdge(recipeId, ids.getValue(edge.from), ids.getValue(edge.to), edge.label)
        }
        queries.deleteLinks(recipeId)
        for ((ord, link) in write.links.orEmpty().withIndex()) {
            queries.insertLink(recipeId, link.recipeId, ord, link.note)
        }
        for ((ingredientId, presence) in analysis.ingredientFacts) {
            queries.insertIngredientFact(recipeId, ingredientId, presence.db)
        }
        for ((toolId, presence) in analysis.toolFacts) {
            queries.insertToolFact(recipeId, toolId, presence.db)
        }
        val time = analysis.time
        queries.insertTime(
            recipeId = recipeId,
            handsOnMinSeconds = time.handsOnMinSeconds,
            handsOnMaxSeconds = time.handsOnMaxSeconds,
            elapsedMinSeconds = time.elapsedMinSeconds,
            elapsedMaxSeconds = time.elapsedMaxSeconds,
        )
        val keys = write.nodes.map { it.key }
        if (keys.isEmpty()) queries.deleteAllComments(recipeId) else queries.deleteCommentsNotIn(recipeId, keys)
    }

    private suspend fun attachPhotos(recipeId: Long, actorId: Long, photos: List<PhotoRef>): List<String> {
        val wanted = photos.map { it.id }
        if (wanted.size != wanted.toSet().size) {
            throw ApiException(HttpStatus.BAD_REQUEST, listOf("photo ids must be unique"))
        }
        val current = queries.selectPhotosForRecipe(recipeId)
        for ((index, photo) in photos.withIndex()) {
            val row = queries.photoById(photo.id) ?: throw ApiException(HttpStatus.BAD_REQUEST, listOf("photo not found"))
            if (photoAttachForbidden(row.ownerId, actorId, row.recipeId, recipeId)) throw forbidden()
            queries.attachPhoto(photo.id, recipeId, index, photo.alt)
        }
        val removed = current.filter { it.id !in wanted }
        for (row in removed) {
            queries.deletePhoto(row.id)
        }
        return removed.map { it.storageKey }
    }
}

fun photoAttachForbidden(ownerId: Long, actorId: Long, attachedRecipeId: Long?, recipeId: Long): Boolean {
    if (attachedRecipeId == recipeId) return false
    if (ownerId != actorId) return true
    return attachedRecipeId != null
}

private fun permission(value: String): RecipePermission = fromDb(value, RecipePermission.Read)
