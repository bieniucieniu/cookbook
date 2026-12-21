package com.bieniucieniu.cookbook.features.recipes

import io.micronaut.core.annotation.Introspected
import io.micronaut.data.annotation.Query
import io.micronaut.data.model.query.builder.sql.Dialect
import io.micronaut.data.r2dbc.annotation.R2dbcRepository
import io.micronaut.data.repository.GenericRepository

@Introspected
data class RecipeHead(
    val id: Long,
    val title: String,
    val description: String,
    val notes: String,
    val cooks: Int,
    val ownerId: Long?,
    val visibility: String,
    val handsOnMinSeconds: Int,
    val handsOnMaxSeconds: Int,
    val elapsedMinSeconds: Int,
    val elapsedMaxSeconds: Int,
    val yieldQty: Double?,
    val yieldUnit: String?,
)

@Introspected
data class RecipeListRow(
    val id: Long,
    val title: String,
    val cooks: Int,
    val ownerId: Long?,
    val visibility: String,
    val handsOnMinSeconds: Int,
    val handsOnMaxSeconds: Int,
    val elapsedMinSeconds: Int,
    val elapsedMaxSeconds: Int,
)

@Introspected
data class PhotoRow(
    val id: Long,
    val recipeId: Long?,
    val ownerId: Long,
    val ord: Int,
    val storageKey: String,
    val contentType: String,
    val alt: String,
)

@Introspected
data class CommentRow(
    val id: Long,
    val recipeId: Long,
    val stepKey: String,
    val userId: Long,
    val email: String,
    val body: String,
    val createdAt: Long,
)

@Introspected
data class GrantRow(val userId: Long, val email: String, val permission: String)

@Introspected
data class PermissionRow(val permission: String)

@Introspected
data class NodeRow(
    val id: Long,
    val recipeId: Long,
    val key: String,
    val title: String,
    val body: String,
    val branchMode: String,
    val joinMode: String,
    val repeatMin: Int,
    val repeatMax: Int,
    val ord: Int,
)

@Introspected
data class EdgeRow(val id: Long, val recipeId: Long, val fromNodeId: Long, val toNodeId: Long, val label: String)

@Introspected
data class SpanRow(val id: Long, val nodeId: Long, val ord: Int, val kind: String, val seconds: Int)

@Introspected
data class NodeIngredientRow(
    val id: Long,
    val nodeId: Long,
    val ingredientId: Long,
    val qty: Double?,
    val unit: String?,
    val optional: Boolean,
    val slug: String,
    val recipeId: Long?,
)

@Introspected
data class NodeToolRow(
    val id: Long,
    val nodeId: Long,
    val toolId: Long,
    val optional: Boolean,
    val hold: String,
    val slug: String,
)

@Introspected
data class NodeIngredientAltRow(
    val nodeIngredientId: Long,
    val nodeId: Long,
    val ingredientId: Long,
    val altIngredientId: Long,
    val ratio: Double,
    val note: String,
    val slug: String,
)

@Introspected
data class NodeToolAltRow(
    val nodeToolId: Long,
    val nodeId: Long,
    val toolId: Long,
    val altToolId: Long,
    val note: String,
    val slug: String,
)

@Introspected
data class IngredientFactRow(val recipeId: Long, val ingredientId: Long, val presence: String)

@Introspected
data class ToolFactRow(val recipeId: Long, val toolId: Long, val presence: String)

@Introspected
data class LinkRow(val linkedRecipeId: Long, val note: String)

@Introspected
data class RecipeIdRow(val id: Long)

@Introspected
data class RecipeIngredientAltRow(val recipeId: Long, val ingredientId: Long, val altIngredientId: Long)

@Introspected
data class RecipeToolAltRow(val recipeId: Long, val toolId: Long, val altToolId: Long)

/**
 * Recipes the user may list: public, owned, or granted. Expects `r` = recipes and a nullable `:userId`
 * (null = anonymous, so only public recipes match).
 */
private const val VISIBLE_TO_USER = """
(r.visibility = 'public'
 OR r.owner_id = CAST(:userId AS BIGINT)
 OR EXISTS (
      SELECT 1 FROM recipe_grants g
      WHERE g.recipe_id = r.id AND g.user_id = CAST(:userId AS BIGINT)
 ))
"""

private const val SUMMARY_COLUMNS = """
    r.id,
    r.title,
    r.cooks,
    r.owner_id,
    r.visibility,
    COALESCE(t.hands_on_min_seconds, 0) AS hands_on_min_seconds,
    COALESCE(t.hands_on_max_seconds, 0) AS hands_on_max_seconds,
    COALESCE(t.elapsed_min_seconds, 0) AS elapsed_min_seconds,
    COALESCE(t.elapsed_max_seconds, 0) AS elapsed_max_seconds
"""

@R2dbcRepository(dialect = Dialect.POSTGRES)
interface RecipeQueries : GenericRepository<RecipeHead, Long> {
    @Query(
        """
        SELECT $SUMMARY_COLUMNS
        FROM recipes r
        LEFT JOIN recipe_time t ON t.recipe_id = r.id
        WHERE $VISIBLE_TO_USER
        ORDER BY r.id
        """,
    )
    suspend fun selectVisibleSummaries(userId: Long?): List<RecipeListRow>

    @Query(
        """
        SELECT $SUMMARY_COLUMNS, r.description, r.notes,
               CAST(r.yield_qty AS DOUBLE PRECISION) AS yield_qty, r.yield_unit
        FROM recipes r
        LEFT JOIN recipe_time t ON t.recipe_id = r.id
        WHERE r.id = :id
        """,
    )
    suspend fun recipeById(id: Long): RecipeHead?

    /** The [ids] that [userId] may open (null = anonymous: public only). */
    @Query(
        """
        SELECT r.id
        FROM recipes r
        WHERE r.id IN (:ids) AND $VISIBLE_TO_USER
        ORDER BY r.id
        """,
    )
    suspend fun selectReadableIds(ids: Collection<Long>, userId: Long?): List<RecipeIdRow>

    /** [ids] and every recipe their ingredients are made with, at any depth. UNION stops on a loop. */
    @Query(
        """
        WITH RECURSIVE reach(id) AS (
          SELECT r.id FROM recipes r WHERE r.id IN (:ids)
          UNION
          SELECT ni.recipe_id
          FROM reach
          JOIN recipe_nodes n ON n.recipe_id = reach.id
          JOIN node_ingredients ni ON ni.node_id = n.id
          WHERE ni.recipe_id IS NOT NULL
        )
        SELECT id FROM reach
        """,
    )
    suspend fun selectSubRecipeReach(ids: Collection<Long>): List<RecipeIdRow>

    @Query(
        """
        SELECT linked_recipe_id, note
        FROM recipe_links
        WHERE recipe_id = :recipeId
        ORDER BY ord, linked_recipe_id
        """,
    )
    suspend fun selectLinks(recipeId: Long): List<LinkRow>

    @Query("DELETE FROM recipe_links WHERE recipe_id = :recipeId")
    suspend fun deleteLinks(recipeId: Long): Long

    @Query(
        """
        INSERT INTO recipe_links (recipe_id, linked_recipe_id, ord, note)
        VALUES (:recipeId, :linkedRecipeId, :ord, :note)
        """,
    )
    suspend fun insertLink(recipeId: Long, linkedRecipeId: Long, ord: Int, note: String): Long

    @Query("SELECT recipe_id, ingredient_id, presence FROM recipe_ingredient_facts WHERE recipe_id = :recipeId")
    suspend fun selectIngredientFacts(recipeId: Long): List<IngredientFactRow>

    @Query("SELECT recipe_id, tool_id, presence FROM recipe_tool_facts WHERE recipe_id = :recipeId")
    suspend fun selectToolFacts(recipeId: Long): List<ToolFactRow>

    @Query("SELECT permission FROM recipe_grants WHERE recipe_id = :recipeId AND user_id = :userId")
    suspend fun grantForUser(recipeId: Long, userId: Long): PermissionRow?

    @Query(
        """
        SELECT g.user_id, u.email, g.permission
        FROM recipe_grants g
        JOIN users u ON u.id = g.user_id
        WHERE g.recipe_id = :recipeId
        ORDER BY u.email
        """,
    )
    suspend fun grantsForRecipe(recipeId: Long): List<GrantRow>

    @Query(
        """
        INSERT INTO recipe_grants (recipe_id, user_id, permission, granted_by)
        VALUES (:recipeId, :userId, :permission, :grantedBy)
        ON CONFLICT (recipe_id, user_id) DO UPDATE SET
          permission = EXCLUDED.permission,
          granted_by = EXCLUDED.granted_by
        """,
    )
    suspend fun upsertGrant(recipeId: Long, userId: Long, permission: String, grantedBy: Long): Long

    @Query("DELETE FROM recipe_grants WHERE recipe_id = :recipeId AND user_id = :userId")
    suspend fun deleteGrant(recipeId: Long, userId: Long): Long

    @Query(
        """
        SELECT id, recipe_id, key, title, body, branch_mode, join_mode, repeat_min, repeat_max, ord
        FROM recipe_nodes
        WHERE recipe_id = :recipeId
        ORDER BY ord, id
        """,
    )
    suspend fun selectNodes(recipeId: Long): List<NodeRow>

    @Query(
        """
        SELECT e.id, e.recipe_id, e.from_node_id, e.to_node_id, e.label
        FROM recipe_edges e
        WHERE e.recipe_id = :recipeId
        ORDER BY e.id
        """,
    )
    suspend fun selectEdges(recipeId: Long): List<EdgeRow>

    @Query(
        """
        SELECT s.id, s.node_id, s.ord, s.kind, s.seconds
        FROM recipe_node_spans s
        JOIN recipe_nodes n ON n.id = s.node_id
        WHERE n.recipe_id = :recipeId
        ORDER BY s.node_id, s.ord
        """,
    )
    suspend fun selectSpans(recipeId: Long): List<SpanRow>

    // NUMERIC comes back as BigDecimal from r2dbc-postgresql; the casts hand the DTOs a Double.
    @Query(
        """
        SELECT ni.id, ni.node_id, ni.ingredient_id, CAST(ni.qty AS DOUBLE PRECISION) AS qty, ni.unit, ni.optional, i.slug,
               ni.recipe_id
        FROM node_ingredients ni
        JOIN ingredients i ON i.id = ni.ingredient_id
        JOIN recipe_nodes n ON n.id = ni.node_id
        WHERE n.recipe_id = :recipeId
        ORDER BY ni.id
        """,
    )
    suspend fun selectNodeIngredients(recipeId: Long): List<NodeIngredientRow>

    @Query(
        """
        SELECT nt.id, nt.node_id, nt.tool_id, nt.optional, nt.hold, t.slug
        FROM node_tools nt
        JOIN tools t ON t.id = nt.tool_id
        JOIN recipe_nodes n ON n.id = nt.node_id
        WHERE n.recipe_id = :recipeId
        ORDER BY nt.id
        """,
    )
    suspend fun selectNodeTools(recipeId: Long): List<NodeToolRow>

    @Query(
        """
        SELECT a.node_ingredient_id, ni.node_id, ni.ingredient_id, a.alt_ingredient_id,
               CAST(a.ratio AS DOUBLE PRECISION) AS ratio, a.note, i.slug
        FROM node_ingredient_alts a
        JOIN node_ingredients ni ON ni.id = a.node_ingredient_id
        JOIN recipe_nodes n ON n.id = ni.node_id
        JOIN ingredients i ON i.id = a.alt_ingredient_id
        WHERE n.recipe_id = :recipeId
        ORDER BY a.node_ingredient_id, a.alt_ingredient_id
        """,
    )
    suspend fun selectNodeIngredientAlts(recipeId: Long): List<NodeIngredientAltRow>

    @Query(
        """
        SELECT a.node_tool_id, nt.node_id, nt.tool_id, a.alt_tool_id, a.note, t.slug
        FROM node_tool_alts a
        JOIN node_tools nt ON nt.id = a.node_tool_id
        JOIN recipe_nodes n ON n.id = nt.node_id
        JOIN tools t ON t.id = a.alt_tool_id
        WHERE n.recipe_id = :recipeId
        ORDER BY a.node_tool_id, a.alt_tool_id
        """,
    )
    suspend fun selectNodeToolAlts(recipeId: Long): List<NodeToolAltRow>

    @Query(
        """
        SELECT f.recipe_id, f.ingredient_id, f.presence
        FROM recipe_ingredient_facts f
        JOIN recipes r ON r.id = f.recipe_id
        WHERE $VISIBLE_TO_USER
        ORDER BY f.recipe_id, f.ingredient_id
        """,
    )
    suspend fun selectVisibleIngredientFacts(userId: Long?): List<IngredientFactRow>

    @Query(
        """
        SELECT f.recipe_id, f.tool_id, f.presence
        FROM recipe_tool_facts f
        JOIN recipes r ON r.id = f.recipe_id
        WHERE $VISIBLE_TO_USER
        ORDER BY f.recipe_id, f.tool_id
        """,
    )
    suspend fun selectVisibleToolFacts(userId: Long?): List<ToolFactRow>

    @Query(
        """
        SELECT n.recipe_id, ni.ingredient_id, a.alt_ingredient_id
        FROM node_ingredient_alts a
        JOIN node_ingredients ni ON ni.id = a.node_ingredient_id
        JOIN recipe_nodes n ON n.id = ni.node_id
        JOIN recipes r ON r.id = n.recipe_id
        WHERE $VISIBLE_TO_USER
        ORDER BY n.recipe_id, a.node_ingredient_id
        """,
    )
    suspend fun selectVisibleNodeIngredientAlts(userId: Long?): List<RecipeIngredientAltRow>

    @Query(
        """
        SELECT n.recipe_id, nt.tool_id, a.alt_tool_id
        FROM node_tool_alts a
        JOIN node_tools nt ON nt.id = a.node_tool_id
        JOIN recipe_nodes n ON n.id = nt.node_id
        JOIN recipes r ON r.id = n.recipe_id
        WHERE $VISIBLE_TO_USER
        ORDER BY n.recipe_id, a.node_tool_id
        """,
    )
    suspend fun selectVisibleNodeToolAlts(userId: Long?): List<RecipeToolAltRow>

    @Query(
        """
        SELECT id, recipe_id, owner_id, ord, storage_key, content_type, alt
        FROM recipe_photos
        WHERE recipe_id = :recipeId
        ORDER BY ord, id
        """,
    )
    suspend fun selectPhotosForRecipe(recipeId: Long): List<PhotoRow>

    @Query(
        """
        SELECT id, recipe_id, owner_id, ord, storage_key, content_type, alt
        FROM recipe_photos
        WHERE id = :id
        """,
    )
    suspend fun photoById(id: Long): PhotoRow?

    @Query(
        """
        INSERT INTO recipe_photos (owner_id, storage_key, content_type, alt, created_at)
        VALUES (:ownerId, :storageKey, :contentType, '', :createdAt)
        RETURNING id
        """,
    )
    suspend fun insertPhoto(ownerId: Long, storageKey: String, contentType: String, createdAt: Long): Long

    @Query("UPDATE recipe_photos SET recipe_id = :recipeId, ord = :ord, alt = :alt WHERE id = :id")
    suspend fun attachPhoto(id: Long, recipeId: Long, ord: Int, alt: String): Long

    @Query("DELETE FROM recipe_photos WHERE id = :id")
    suspend fun deletePhoto(id: Long): Long

    @Query(
        """
        SELECT c.id, c.recipe_id, c.step_key, c.user_id, u.email, c.body, c.created_at
        FROM recipe_step_comments c
        JOIN users u ON u.id = c.user_id
        WHERE c.recipe_id = :recipeId
        ORDER BY c.created_at, c.id
        """,
    )
    suspend fun selectCommentsForRecipe(recipeId: Long): List<CommentRow>

    @Query(
        """
        SELECT c.id, c.recipe_id, c.step_key, c.user_id, u.email, c.body, c.created_at
        FROM recipe_step_comments c
        JOIN users u ON u.id = c.user_id
        WHERE c.id = :id AND c.recipe_id = :recipeId
        """,
    )
    suspend fun commentById(id: Long, recipeId: Long): CommentRow?

    @Query(
        """
        INSERT INTO recipe_step_comments (recipe_id, step_key, user_id, body, created_at)
        VALUES (:recipeId, :stepKey, :userId, :body, :createdAt)
        RETURNING id
        """,
    )
    suspend fun insertComment(recipeId: Long, stepKey: String, userId: Long, body: String, createdAt: Long): Long

    @Query("DELETE FROM recipe_step_comments WHERE recipe_id = :recipeId AND id = :id")
    suspend fun deleteComment(recipeId: Long, id: Long): Long

    @Query("DELETE FROM recipe_step_comments WHERE recipe_id = :recipeId")
    suspend fun deleteAllComments(recipeId: Long): Long

    @Query("DELETE FROM recipe_step_comments WHERE recipe_id = :recipeId AND step_key NOT IN (:keys)")
    suspend fun deleteCommentsNotIn(recipeId: Long, keys: List<String>): Long

    @Query(
        """
        INSERT INTO recipes (title, cooks, owner_id, visibility, description, notes, yield_qty, yield_unit)
        VALUES (:title, :cooks, :ownerId, :visibility, :description, :notes, :yieldQty, :yieldUnit)
        RETURNING id
        """,
    )
    suspend fun insertRecipe(
        title: String,
        cooks: Int,
        ownerId: Long?,
        visibility: String,
        description: String,
        notes: String,
        yieldQty: Double?,
        yieldUnit: String?,
    ): Long

    @Query(
        """
        UPDATE recipes
        SET title = :title,
            cooks = :cooks,
            visibility = :visibility,
            description = :description,
            notes = :notes,
            yield_qty = :yieldQty,
            yield_unit = :yieldUnit,
            owner_id = COALESCE(owner_id, :actorId)
        WHERE id = :id
        """,
    )
    suspend fun updateRecipe(
        id: Long,
        title: String,
        cooks: Int,
        visibility: String,
        description: String,
        notes: String,
        yieldQty: Double?,
        yieldUnit: String?,
        actorId: Long,
    ): Long

    @Query("DELETE FROM recipes WHERE id = :id")
    suspend fun deleteRecipe(id: Long): Long

    @Query("DELETE FROM recipe_ingredient_facts WHERE recipe_id = :recipeId")
    suspend fun deleteIngredientFacts(recipeId: Long): Long

    @Query("DELETE FROM recipe_tool_facts WHERE recipe_id = :recipeId")
    suspend fun deleteToolFacts(recipeId: Long): Long

    @Query("DELETE FROM recipe_time WHERE recipe_id = :recipeId")
    suspend fun deleteTime(recipeId: Long): Long

    @Query("DELETE FROM recipe_nodes WHERE recipe_id = :recipeId")
    suspend fun deleteNodes(recipeId: Long): Long

    @Query(
        """
        INSERT INTO recipe_nodes (recipe_id, key, title, body, branch_mode, join_mode, repeat_min, repeat_max, ord)
        VALUES (:recipeId, :key, :title, :body, :branchMode, :joinMode, :repeatMin, :repeatMax, :ord)
        RETURNING id
        """,
    )
    suspend fun insertNode(
        recipeId: Long,
        key: String,
        title: String,
        body: String,
        branchMode: String,
        joinMode: String,
        repeatMin: Int,
        repeatMax: Int,
        ord: Int,
    ): Long

    @Query("INSERT INTO recipe_node_spans (node_id, ord, kind, seconds) VALUES (:nodeId, :ord, :kind, :seconds)")
    suspend fun insertSpan(nodeId: Long, ord: Int, kind: String, seconds: Int): Long

    @Query(
        """
        INSERT INTO node_ingredients (node_id, ingredient_id, qty, unit, optional, recipe_id)
        VALUES (:nodeId, :ingredientId, :qty, :unit, :optional, :recipeId)
        RETURNING id
        """,
    )
    suspend fun insertNodeIngredient(
        nodeId: Long,
        ingredientId: Long,
        qty: Double?,
        unit: String?,
        optional: Boolean,
        recipeId: Long?,
    ): Long

    @Query(
        """
        INSERT INTO node_ingredient_alts (node_ingredient_id, alt_ingredient_id, ratio, note)
        VALUES (:nodeIngredientId, :altIngredientId, :ratio, :note)
        """,
    )
    suspend fun insertNodeIngredientAlt(nodeIngredientId: Long, altIngredientId: Long, ratio: Double, note: String): Long

    @Query(
        """
        INSERT INTO node_tools (node_id, tool_id, optional, hold)
        VALUES (:nodeId, :toolId, :optional, :hold)
        RETURNING id
        """,
    )
    suspend fun insertNodeTool(nodeId: Long, toolId: Long, optional: Boolean, hold: String): Long

    @Query("INSERT INTO node_tool_alts (node_tool_id, alt_tool_id, note) VALUES (:nodeToolId, :altToolId, :note)")
    suspend fun insertNodeToolAlt(nodeToolId: Long, altToolId: Long, note: String): Long

    @Query(
        """
        INSERT INTO recipe_edges (recipe_id, from_node_id, to_node_id, label)
        VALUES (:recipeId, :fromNodeId, :toNodeId, :label)
        """,
    )
    suspend fun insertEdge(recipeId: Long, fromNodeId: Long, toNodeId: Long, label: String): Long

    @Query(
        """
        INSERT INTO recipe_ingredient_facts (recipe_id, ingredient_id, presence)
        VALUES (:recipeId, :ingredientId, :presence)
        """,
    )
    suspend fun insertIngredientFact(recipeId: Long, ingredientId: Long, presence: String): Long

    @Query("INSERT INTO recipe_tool_facts (recipe_id, tool_id, presence) VALUES (:recipeId, :toolId, :presence)")
    suspend fun insertToolFact(recipeId: Long, toolId: Long, presence: String): Long

    @Query(
        """
        INSERT INTO recipe_time (
          recipe_id, hands_on_min_seconds, hands_on_max_seconds, elapsed_min_seconds, elapsed_max_seconds
        ) VALUES (
          :recipeId, :handsOnMinSeconds, :handsOnMaxSeconds, :elapsedMinSeconds, :elapsedMaxSeconds
        )
        """,
    )
    suspend fun insertTime(
        recipeId: Long,
        handsOnMinSeconds: Int,
        handsOnMaxSeconds: Int,
        elapsedMinSeconds: Int,
        elapsedMaxSeconds: Int,
    ): Long
}
