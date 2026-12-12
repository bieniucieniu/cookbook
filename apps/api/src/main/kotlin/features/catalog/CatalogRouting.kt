package com.bieniucieniu.cookbook.features.catalog

import com.bieniucieniu.cookbook.app.ApiVersion
import com.bieniucieniu.cookbook.core.http.ApiException
import com.bieniucieniu.cookbook.core.http.ErrorBody
import com.bieniucieniu.cookbook.features.catalog.domain.Allergen
import com.bieniucieniu.cookbook.features.catalog.domain.AllergenSet
import com.bieniucieniu.cookbook.features.catalog.domain.Ingredient
import com.bieniucieniu.cookbook.features.catalog.domain.IngredientAltSet
import com.bieniucieniu.cookbook.features.catalog.domain.NamedWrite
import com.bieniucieniu.cookbook.features.catalog.domain.Tool
import com.bieniucieniu.cookbook.features.catalog.domain.ToolAltSet
import io.micronaut.http.HttpResponse
import io.micronaut.http.HttpStatus
import io.micronaut.http.annotation.Body
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Delete
import io.micronaut.http.annotation.Get
import io.micronaut.http.annotation.Post
import io.micronaut.http.annotation.Put
import io.micronaut.http.annotation.Status
import io.micronaut.security.annotation.Secured
import io.micronaut.security.rules.SecurityRule
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.parameters.RequestBody
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag

private fun notFound(label: String) = ApiException(HttpStatus.NOT_FOUND, listOf("$label not found"))

/** Catalog dictionaries. Reads and writes are public (docs/AGENTS.md). */
@Controller(ApiVersion.V1)
@Secured(SecurityRule.IS_ANONYMOUS)
class CatalogController(private val repository: CatalogRepository) {
    @Get("/allergens")
    @Tag(name = "allergens")
    @Operation(operationId = "listAllergens")
    @ApiResponse(responseCode = "200", description = "Allergen dictionary")
    suspend fun listAllergens(): List<Allergen> = repository.listAllergens()

    @Post("/allergens")
    @Status(HttpStatus.CREATED)
    @Tag(name = "allergens")
    @Operation(operationId = "createAllergen")
    @RequestBody(required = true, description = "Allergen")
    @ApiResponse(responseCode = "201", description = "Created allergen")
    @ApiResponse(
        responseCode = "400",
        description = "Invalid allergen",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorBody::class))],
    )
    @ApiResponse(
        responseCode = "409",
        description = "Duplicate slug",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorBody::class))],
    )
    suspend fun createAllergen(@Body body: NamedWrite): Allergen {
        body.validate()
        return repository.createAllergen(body.slug, body.name)
    }

    @Get("/allergens/{id}")
    @Tag(name = "allergens")
    @Operation(operationId = "getAllergen")
    @ApiResponse(responseCode = "200", description = "Allergen")
    @ApiResponse(
        responseCode = "404",
        description = "Missing allergen",
        content = [Content(mediaType = "application/json", schema = Schema(implementation = ErrorBody::class))],
    )
    suspend fun getAllergen(id: Long): Allergen = repository.allergen(id) ?: throw notFound("allergen")

    @Put("/allergens/{id}")
    @Tag(name = "allergens")
    @Operation(operationId = "updateAllergen")
    @RequestBody(required = true, description = "Allergen")
    @ApiResponse(responseCode = "200", description = "Updated allergen")
    suspend fun updateAllergen(id: Long, @Body body: NamedWrite): Allergen {
        body.validate()
        if (!repository.updateAllergen(id, body.slug, body.name)) throw notFound("allergen")
        return Allergen(id, body.slug, body.name)
    }

    @Delete("/allergens/{id}")
    @Tag(name = "allergens")
    @Operation(operationId = "deleteAllergen")
    @ApiResponse(responseCode = "204", description = "Deleted allergen")
    suspend fun deleteAllergen(id: Long): HttpResponse<Unit> {
        if (!repository.deleteAllergen(id)) throw notFound("allergen")
        return HttpResponse.noContent()
    }

    @Get("/ingredients")
    @Tag(name = "ingredients")
    @Operation(operationId = "listIngredients")
    @ApiResponse(responseCode = "200", description = "Ingredient dictionary")
    suspend fun listIngredients(): List<Ingredient> = repository.listIngredients()

    @Post("/ingredients")
    @Status(HttpStatus.CREATED)
    @Tag(name = "ingredients")
    @Operation(operationId = "createIngredient")
    @RequestBody(required = true, description = "Ingredient")
    @ApiResponse(responseCode = "201", description = "Created ingredient")
    suspend fun createIngredient(@Body body: NamedWrite): Ingredient {
        body.validate()
        return repository.createIngredient(body.slug, body.name)
    }

    @Get("/ingredients/{id}")
    @Tag(name = "ingredients")
    @Operation(operationId = "getIngredient")
    @ApiResponse(responseCode = "200", description = "Ingredient")
    suspend fun getIngredient(id: Long): Ingredient = repository.ingredient(id) ?: throw notFound("ingredient")

    @Put("/ingredients/{id}")
    @Tag(name = "ingredients")
    @Operation(operationId = "updateIngredient")
    @RequestBody(required = true, description = "Ingredient")
    @ApiResponse(responseCode = "200", description = "Updated ingredient")
    suspend fun updateIngredient(id: Long, @Body body: NamedWrite): Ingredient {
        body.validate()
        if (!repository.updateIngredient(id, body.slug, body.name)) throw notFound("ingredient")
        return repository.ingredient(id) ?: throw notFound("ingredient")
    }

    @Delete("/ingredients/{id}")
    @Tag(name = "ingredients")
    @Operation(operationId = "deleteIngredient")
    @ApiResponse(responseCode = "204", description = "Deleted ingredient")
    suspend fun deleteIngredient(id: Long): HttpResponse<Unit> {
        if (!repository.deleteIngredient(id)) throw notFound("ingredient")
        return HttpResponse.noContent()
    }

    @Put("/ingredients/{id}/allergens")
    @Tag(name = "ingredients")
    @Operation(operationId = "replaceIngredientAllergens")
    @RequestBody(required = true, description = "Allergen ids")
    @ApiResponse(responseCode = "200", description = "Ingredient with replaced allergens")
    suspend fun replaceIngredientAllergens(id: Long, @Body body: AllergenSet): Ingredient {
        if (repository.ingredient(id) == null) throw notFound("ingredient")
        unknownIds("allergen", body.allergenIds.toSet(), repository.allergenIds())
        repository.replaceIngredientAllergens(id, body.allergenIds)
        return repository.ingredient(id)!!
    }

    @Put("/ingredients/{id}/alts")
    @Tag(name = "ingredients")
    @Operation(operationId = "replaceIngredientAlts")
    @RequestBody(required = true, description = "Ingredient alternatives")
    @ApiResponse(responseCode = "200", description = "Ingredient with replaced alternatives")
    suspend fun replaceIngredientAlts(id: Long, @Body body: IngredientAltSet): Ingredient {
        if (repository.ingredient(id) == null) throw notFound("ingredient")
        val errors = mutableListOf<String>()
        val pairs = body.alts.map { it.altIngredientId }
        if (pairs.size != pairs.toSet().size) errors += "alternative ingredients must be unique"
        for (alt in body.alts) {
            if (alt.altIngredientId == id) errors += "an ingredient cannot replace itself"
            if (alt.ratio <= 0.0) errors += "ratio must be > 0"
        }
        if (errors.isNotEmpty()) throw ApiException(HttpStatus.BAD_REQUEST, errors)
        unknownIds("ingredient", body.alts.map { it.altIngredientId }.toSet(), repository.ingredientIds())
        repository.replaceIngredientAlts(id, body.alts)
        return repository.ingredient(id)!!
    }

    @Get("/tools")
    @Tag(name = "tools")
    @Operation(operationId = "listTools")
    @ApiResponse(responseCode = "200", description = "Tool dictionary")
    suspend fun listTools(): List<Tool> = repository.listTools()

    @Post("/tools")
    @Status(HttpStatus.CREATED)
    @Tag(name = "tools")
    @Operation(operationId = "createTool")
    @RequestBody(required = true, description = "Tool")
    @ApiResponse(responseCode = "201", description = "Created tool")
    suspend fun createTool(@Body body: NamedWrite): Tool {
        body.validate()
        return repository.createTool(body.slug, body.name)
    }

    @Get("/tools/{id}")
    @Tag(name = "tools")
    @Operation(operationId = "getTool")
    @ApiResponse(responseCode = "200", description = "Tool")
    suspend fun getTool(id: Long): Tool = repository.tool(id) ?: throw notFound("tool")

    @Put("/tools/{id}")
    @Tag(name = "tools")
    @Operation(operationId = "updateTool")
    @RequestBody(required = true, description = "Tool")
    @ApiResponse(responseCode = "200", description = "Updated tool")
    suspend fun updateTool(id: Long, @Body body: NamedWrite): Tool {
        body.validate()
        if (!repository.updateTool(id, body.slug, body.name)) throw notFound("tool")
        return repository.tool(id) ?: throw notFound("tool")
    }

    @Delete("/tools/{id}")
    @Tag(name = "tools")
    @Operation(operationId = "deleteTool")
    @ApiResponse(responseCode = "204", description = "Deleted tool")
    suspend fun deleteTool(id: Long): HttpResponse<Unit> {
        if (!repository.deleteTool(id)) throw notFound("tool")
        return HttpResponse.noContent()
    }

    @Put("/tools/{id}/alts")
    @Tag(name = "tools")
    @Operation(operationId = "replaceToolAlts")
    @RequestBody(required = true, description = "Tool alternatives")
    @ApiResponse(responseCode = "200", description = "Tool with replaced alternatives")
    suspend fun replaceToolAlts(id: Long, @Body body: ToolAltSet): Tool {
        if (repository.tool(id) == null) throw notFound("tool")
        val ids = body.alts.map { it.altToolId }
        if (ids.size != ids.toSet().size) throw ApiException(HttpStatus.BAD_REQUEST, listOf("alternative tools must be unique"))
        if (body.alts.any { it.altToolId == id }) {
            throw ApiException(HttpStatus.BAD_REQUEST, listOf("a tool cannot replace itself"))
        }
        unknownIds("tool", ids.toSet(), repository.toolIds())
        repository.replaceToolAlts(id, body.alts)
        return repository.tool(id)!!
    }
}
