package com.bieniucieniu.cookbook.features.catalog

import com.bieniucieniu.cookbook.core.http.ApiException
import com.bieniucieniu.cookbook.core.http.mapped
import com.bieniucieniu.cookbook.features.catalog.domain.Allergen
import com.bieniucieniu.cookbook.features.catalog.domain.Ingredient
import com.bieniucieniu.cookbook.features.catalog.domain.IngredientAlt
import com.bieniucieniu.cookbook.features.catalog.domain.Tool
import com.bieniucieniu.cookbook.features.catalog.domain.ToolAlt
import io.micronaut.core.annotation.Introspected
import io.micronaut.data.annotation.Query
import io.micronaut.data.model.query.builder.sql.Dialect
import io.micronaut.data.r2dbc.annotation.R2dbcRepository
import io.micronaut.data.repository.GenericRepository
import io.micronaut.http.HttpStatus
import io.micronaut.transaction.annotation.Transactional
import io.micronaut.context.annotation.Context
import io.micronaut.context.annotation.Parallel
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

@Introspected
data class NamedRow(val id: Long, val slug: String, val name: String)

@Introspected
data class IngredientAllergenRow(val ingredientId: Long, val allergenId: Long)

@Introspected
data class IngredientAltRow(val ingredientId: Long, val altIngredientId: Long, val ratio: Double, val note: String)

@Introspected
data class ToolAltRow(val toolId: Long, val altToolId: Long, val note: String)

@Introspected
data class IdRow(val id: Long)

@R2dbcRepository(dialect = Dialect.POSTGRES)
interface CatalogQueries : GenericRepository<NamedRow, Long> {
    @Query("SELECT id, slug, name FROM allergens ORDER BY id")
    suspend fun selectAllergens(): List<NamedRow>

    @Query("SELECT id, slug, name FROM allergens WHERE id = :id")
    suspend fun allergenById(id: Long): NamedRow?

    @Query("SELECT id FROM allergens WHERE id IN (:ids)")
    suspend fun selectAllergenIds(ids: Collection<Long>): List<IdRow>

    @Query("INSERT INTO allergens (slug, name) VALUES (:slug, :name) RETURNING id")
    suspend fun insertAllergen(slug: String, name: String): Long

    @Query("UPDATE allergens SET slug = :slug, name = :name WHERE id = :id")
    suspend fun updateAllergen(id: Long, slug: String, name: String): Long

    @Query("DELETE FROM allergens WHERE id = :id")
    suspend fun deleteAllergen(id: Long): Long

    @Query("SELECT id, slug, name FROM ingredients ORDER BY id")
    suspend fun selectIngredients(): List<NamedRow>

    @Query("SELECT id, slug, name FROM ingredients WHERE id = :id")
    suspend fun ingredientById(id: Long): NamedRow?

    @Query("SELECT id FROM ingredients WHERE id IN (:ids)")
    suspend fun selectIngredientIds(ids: Collection<Long>): List<IdRow>

    @Query("INSERT INTO ingredients (slug, name) VALUES (:slug, :name) RETURNING id")
    suspend fun insertIngredient(slug: String, name: String): Long

    @Query("UPDATE ingredients SET slug = :slug, name = :name WHERE id = :id")
    suspend fun updateIngredient(id: Long, slug: String, name: String): Long

    @Query("DELETE FROM ingredients WHERE id = :id")
    suspend fun deleteIngredient(id: Long): Long

    @Query("SELECT ingredient_id, allergen_id FROM ingredient_allergens ORDER BY ingredient_id, allergen_id")
    suspend fun selectIngredientAllergens(): List<IngredientAllergenRow>

    @Query("SELECT ingredient_id, allergen_id FROM ingredient_allergens WHERE ingredient_id = :id ORDER BY allergen_id")
    suspend fun selectAllergensOfIngredient(id: Long): List<IngredientAllergenRow>

    @Query("DELETE FROM ingredient_allergens WHERE ingredient_id = :id")
    suspend fun deleteIngredientAllergens(id: Long): Long

    @Query("INSERT INTO ingredient_allergens (ingredient_id, allergen_id) VALUES (:ingredientId, :allergenId)")
    suspend fun insertIngredientAllergen(ingredientId: Long, allergenId: Long): Long

    // NUMERIC comes back as BigDecimal from r2dbc-postgresql; the cast hands the DTO a Double.
    @Query(
        """
        SELECT ingredient_id, alt_ingredient_id, CAST(ratio AS DOUBLE PRECISION) AS ratio, note
        FROM ingredient_alts
        ORDER BY ingredient_id, alt_ingredient_id
        """,
    )
    suspend fun selectIngredientAlts(): List<IngredientAltRow>

    @Query(
        """
        SELECT ingredient_id, alt_ingredient_id, CAST(ratio AS DOUBLE PRECISION) AS ratio, note
        FROM ingredient_alts
        WHERE ingredient_id = :id
        ORDER BY alt_ingredient_id
        """,
    )
    suspend fun selectAltsOfIngredient(id: Long): List<IngredientAltRow>

    @Query("DELETE FROM ingredient_alts WHERE ingredient_id = :id")
    suspend fun deleteIngredientAlts(id: Long): Long

    @Query(
        """
        INSERT INTO ingredient_alts (ingredient_id, alt_ingredient_id, ratio, note)
        VALUES (:ingredientId, :altIngredientId, :ratio, :note)
        """,
    )
    suspend fun insertIngredientAlt(ingredientId: Long, altIngredientId: Long, ratio: Double, note: String): Long

    @Query("SELECT id, slug, name FROM tools ORDER BY id")
    suspend fun selectTools(): List<NamedRow>

    @Query("SELECT id, slug, name FROM tools WHERE id = :id")
    suspend fun toolById(id: Long): NamedRow?

    @Query("SELECT id FROM tools WHERE id IN (:ids)")
    suspend fun selectToolIds(ids: Collection<Long>): List<IdRow>

    @Query("INSERT INTO tools (slug, name) VALUES (:slug, :name) RETURNING id")
    suspend fun insertTool(slug: String, name: String): Long

    @Query("UPDATE tools SET slug = :slug, name = :name WHERE id = :id")
    suspend fun updateTool(id: Long, slug: String, name: String): Long

    @Query("DELETE FROM tools WHERE id = :id")
    suspend fun deleteTool(id: Long): Long

    @Query("SELECT tool_id, alt_tool_id, note FROM tool_alts ORDER BY tool_id, alt_tool_id")
    suspend fun selectToolAlts(): List<ToolAltRow>

    @Query("SELECT tool_id, alt_tool_id, note FROM tool_alts WHERE tool_id = :id ORDER BY alt_tool_id")
    suspend fun selectAltsOfTool(id: Long): List<ToolAltRow>

    @Query("DELETE FROM tool_alts WHERE tool_id = :id")
    suspend fun deleteToolAlts(id: Long): Long

    @Query("INSERT INTO tool_alts (tool_id, alt_tool_id, note) VALUES (:toolId, :altToolId, :note)")
    suspend fun insertToolAlt(toolId: Long, altToolId: Long, note: String): Long
}

@Context
@Parallel
open class CatalogRepository(private val queries: CatalogQueries) {
    suspend fun listAllergens(): List<Allergen> =
        queries.selectAllergens().map { Allergen(id = it.id, slug = it.slug, name = it.name) }

    suspend fun allergen(id: Long): Allergen? =
        queries.allergenById(id)?.let { Allergen(id = it.id, slug = it.slug, name = it.name) }

    suspend fun createAllergen(slug: String, name: String): Allergen {
        val id = mapped { queries.insertAllergen(slug, name) }
        return Allergen(id, slug, name)
    }

    suspend fun updateAllergen(id: Long, slug: String, name: String): Boolean =
        mapped { queries.updateAllergen(id, slug, name) } == 1L

    suspend fun deleteAllergen(id: Long): Boolean =
        mapped { queries.deleteAllergen(id) } == 1L

    suspend fun listIngredients(): List<Ingredient> = coroutineScope {
        val rowsAsync = async { queries.selectIngredients() }
        val allergensAsync = async { allergensByIngredient() }
        val altsAsync = async { ingredientAltsByIngredient() }
        val allergens = allergensAsync.await()
        val alts = altsAsync.await()
        rowsAsync.await().map { row ->
            Ingredient(
                id = row.id,
                slug = row.slug,
                name = row.name,
                allergenIds = allergens[row.id].orEmpty(),
                alts = alts[row.id].orEmpty(),
            )
        }
    }

    suspend fun ingredient(id: Long): Ingredient? {
        val row = queries.ingredientById(id) ?: return null
        return Ingredient(
            id = row.id,
            slug = row.slug,
            name = row.name,
            allergenIds = queries.selectAllergensOfIngredient(id).map { it.allergenId },
            alts = queries.selectAltsOfIngredient(id).map { it.toAlt() },
        )
    }

    suspend fun createIngredient(slug: String, name: String): Ingredient {
        val id = mapped { queries.insertIngredient(slug, name) }
        return Ingredient(id, slug, name)
    }

    suspend fun updateIngredient(id: Long, slug: String, name: String): Boolean =
        mapped { queries.updateIngredient(id, slug, name) } == 1L

    suspend fun deleteIngredient(id: Long): Boolean =
        mapped { queries.deleteIngredient(id) } == 1L

    suspend fun replaceIngredientAllergens(id: Long, allergenIds: List<Long>) {
        mapped { writeIngredientAllergens(id, allergenIds) }
    }

    @Transactional
    open suspend fun writeIngredientAllergens(id: Long, allergenIds: List<Long>) {
        queries.deleteIngredientAllergens(id)
        for (allergenId in allergenIds.distinct()) {
            queries.insertIngredientAllergen(id, allergenId)
        }
    }

    suspend fun replaceIngredientAlts(id: Long, alts: List<IngredientAlt>) {
        mapped { writeIngredientAlts(id, alts) }
    }

    @Transactional
    open suspend fun writeIngredientAlts(id: Long, alts: List<IngredientAlt>) {
        queries.deleteIngredientAlts(id)
        for (alt in alts) {
            queries.insertIngredientAlt(id, alt.altIngredientId, alt.ratio, alt.note)
        }
    }

    suspend fun listTools(): List<Tool> {
        val rows = queries.selectTools()
        val alts = toolAltsByTool()
        return rows.map { row -> Tool(id = row.id, slug = row.slug, name = row.name, alts = alts[row.id].orEmpty()) }
    }

    suspend fun tool(id: Long): Tool? {
        val row = queries.toolById(id) ?: return null
        return Tool(id = row.id, slug = row.slug, name = row.name, alts = queries.selectAltsOfTool(id).map { it.toAlt() })
    }

    suspend fun createTool(slug: String, name: String): Tool {
        val id = mapped { queries.insertTool(slug, name) }
        return Tool(id, slug, name)
    }

    suspend fun updateTool(id: Long, slug: String, name: String): Boolean =
        mapped { queries.updateTool(id, slug, name) } == 1L

    suspend fun deleteTool(id: Long): Boolean =
        mapped { queries.deleteTool(id) } == 1L

    suspend fun replaceToolAlts(id: Long, alts: List<ToolAlt>) {
        mapped { writeToolAlts(id, alts) }
    }

    @Transactional
    open suspend fun writeToolAlts(id: Long, alts: List<ToolAlt>) {
        queries.deleteToolAlts(id)
        for (alt in alts) {
            queries.insertToolAlt(id, alt.altToolId, alt.note)
        }
    }

    /** Which of [ids] exist; only those rows are read. */
    suspend fun ingredientIds(ids: Set<Long>): Set<Long> =
        if (ids.isEmpty()) emptySet() else queries.selectIngredientIds(ids).map { it.id }.toSet()

    suspend fun toolIds(ids: Set<Long>): Set<Long> =
        if (ids.isEmpty()) emptySet() else queries.selectToolIds(ids).map { it.id }.toSet()

    suspend fun allergenIds(ids: Set<Long>): Set<Long> =
        if (ids.isEmpty()) emptySet() else queries.selectAllergenIds(ids).map { it.id }.toSet()

    suspend fun allergensByIngredient(): Map<Long, List<Long>> =
        queries.selectIngredientAllergens().groupBy({ it.ingredientId }, { it.allergenId })

    private suspend fun ingredientAltsByIngredient(): Map<Long, List<IngredientAlt>> =
        queries.selectIngredientAlts().groupBy({ it.ingredientId }) { it.toAlt() }

    private suspend fun toolAltsByTool(): Map<Long, List<ToolAlt>> =
        queries.selectToolAlts().groupBy({ it.toolId }) { it.toAlt() }
}

private fun IngredientAltRow.toAlt() = IngredientAlt(altIngredientId = altIngredientId, ratio = ratio, note = note)

private fun ToolAltRow.toAlt() = ToolAlt(altToolId = altToolId, note = note)

/** 409 listing each of [wanted] that [existing] does not find. */
internal suspend fun unknownIds(label: String, wanted: Set<Long>, existing: suspend (Set<Long>) -> Set<Long>) {
    val missing = wanted - existing(wanted)
    if (missing.isNotEmpty()) {
        throw ApiException(HttpStatus.CONFLICT, missing.sorted().map { "unknown $label id $it" })
    }
}
