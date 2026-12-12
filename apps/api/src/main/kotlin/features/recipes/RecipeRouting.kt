package com.bieniucieniu.cookbook.features.recipes

import com.bieniucieniu.cookbook.app.ApiVersion
import com.bieniucieniu.cookbook.core.http.ErrorBody
import com.bieniucieniu.cookbook.features.auth.actor
import com.bieniucieniu.cookbook.features.auth.orLoginRequired
import com.bieniucieniu.cookbook.features.recipes.domain.CommentResponse
import com.bieniucieniu.cookbook.features.recipes.domain.CommentWrite
import com.bieniucieniu.cookbook.features.recipes.domain.GrantWrite
import com.bieniucieniu.cookbook.features.recipes.domain.RecipeDetail
import com.bieniucieniu.cookbook.features.recipes.domain.RecipeGrant
import com.bieniucieniu.cookbook.features.recipes.domain.RecipeListItem
import com.bieniucieniu.cookbook.features.recipes.domain.RecipeWrite
import com.bieniucieniu.cookbook.features.recipes.graph.SearchQuery
import io.micronaut.http.HttpResponse
import io.micronaut.http.HttpStatus
import io.micronaut.http.annotation.Body
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Delete
import io.micronaut.http.annotation.Get
import io.micronaut.http.annotation.Post
import io.micronaut.http.annotation.Put
import io.micronaut.http.annotation.QueryValue
import io.micronaut.http.annotation.Status
import io.micronaut.security.annotation.Secured
import io.micronaut.security.authentication.Authentication
import io.micronaut.security.rules.SecurityRule
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.parameters.RequestBody
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag

private const val JSON = "application/json"

@Controller(ApiVersion.V1)
@Secured(SecurityRule.IS_ANONYMOUS)
@Tag(name = "recipes")
class RecipeController(private val service: RecipeService) {
    @Get("/recipes")
    @Operation(
        operationId = "listRecipes",
        description = "List recipes. Repeat excludeIngredientId, excludeAllergenId, haveIngredientId, haveToolId, and dislikeIngredientId to filter.",
    )
    @ApiResponse(responseCode = "200", description = "Recipe summaries")
    @ApiResponse(responseCode = "400", description = "Bad query", content = [Content(mediaType = JSON, schema = Schema(implementation = ErrorBody::class))])
    suspend fun listRecipes(
        authentication: Authentication?,
        @QueryValue excludeIngredientId: List<Long>?,
        @QueryValue excludeAllergenId: List<Long>?,
        @QueryValue haveIngredientId: List<Long>?,
        @QueryValue haveToolId: List<Long>?,
        @QueryValue dislikeIngredientId: List<Long>?,
    ): List<RecipeListItem> = service.list(
        authentication.actor()?.userId,
        searchQuery(excludeIngredientId, excludeAllergenId, haveIngredientId, haveToolId, dislikeIngredientId),
    )

    @Post("/recipes")
    @Status(HttpStatus.CREATED)
    @Secured(SecurityRule.IS_AUTHENTICATED)
    @Operation(operationId = "createRecipe")
    @RequestBody(required = true, description = "Recipe")
    @ApiResponse(responseCode = "201", description = "Created recipe")
    @ApiResponse(responseCode = "400", description = "Invalid recipe", content = [Content(mediaType = JSON, schema = Schema(implementation = ErrorBody::class))])
    @ApiResponse(responseCode = "401", description = "Login required", content = [Content(mediaType = JSON, schema = Schema(implementation = ErrorBody::class))])
    @ApiResponse(responseCode = "409", description = "Unknown ingredient or tool", content = [Content(mediaType = JSON, schema = Schema(implementation = ErrorBody::class))])
    suspend fun createRecipe(authentication: Authentication?, @Body body: RecipeWrite): RecipeDetail =
        service.create(authentication.actor().orLoginRequired(), body)

    @Get("/recipes/{id}")
    @Operation(
        operationId = "getRecipe",
        description = "Recipe graph. The same exclusion query params as listRecipes fill avoidNodeIds.",
    )
    @ApiResponse(responseCode = "200", description = "Recipe")
    @ApiResponse(responseCode = "404", description = "Missing recipe", content = [Content(mediaType = JSON, schema = Schema(implementation = ErrorBody::class))])
    suspend fun getRecipe(
        id: Long,
        authentication: Authentication?,
        @QueryValue excludeIngredientId: List<Long>?,
        @QueryValue excludeAllergenId: List<Long>?,
        @QueryValue haveIngredientId: List<Long>?,
        @QueryValue haveToolId: List<Long>?,
        @QueryValue dislikeIngredientId: List<Long>?,
    ): RecipeDetail = service.get(
        authentication.actor()?.userId,
        id,
        searchQuery(excludeIngredientId, excludeAllergenId, haveIngredientId, haveToolId, dislikeIngredientId),
    )

    @Put("/recipes/{id}")
    @Secured(SecurityRule.IS_AUTHENTICATED)
    @Operation(operationId = "updateRecipe")
    @RequestBody(required = true, description = "Recipe")
    @ApiResponse(responseCode = "200", description = "Updated recipe")
    @ApiResponse(responseCode = "400", description = "Invalid recipe", content = [Content(mediaType = JSON, schema = Schema(implementation = ErrorBody::class))])
    @ApiResponse(responseCode = "401", description = "Login required", content = [Content(mediaType = JSON, schema = Schema(implementation = ErrorBody::class))])
    @ApiResponse(responseCode = "403", description = "Not allowed", content = [Content(mediaType = JSON, schema = Schema(implementation = ErrorBody::class))])
    @ApiResponse(responseCode = "404", description = "Missing recipe", content = [Content(mediaType = JSON, schema = Schema(implementation = ErrorBody::class))])
    @ApiResponse(responseCode = "409", description = "Unknown ingredient or tool", content = [Content(mediaType = JSON, schema = Schema(implementation = ErrorBody::class))])
    suspend fun updateRecipe(id: Long, authentication: Authentication?, @Body body: RecipeWrite): RecipeDetail =
        service.update(authentication.actor().orLoginRequired(), id, body)

    @Delete("/recipes/{id}")
    @Secured(SecurityRule.IS_AUTHENTICATED)
    @Operation(operationId = "deleteRecipe")
    @ApiResponse(responseCode = "204", description = "Deleted recipe")
    @ApiResponse(responseCode = "401", description = "Login required", content = [Content(mediaType = JSON, schema = Schema(implementation = ErrorBody::class))])
    @ApiResponse(responseCode = "403", description = "Not allowed", content = [Content(mediaType = JSON, schema = Schema(implementation = ErrorBody::class))])
    @ApiResponse(responseCode = "404", description = "Missing recipe", content = [Content(mediaType = JSON, schema = Schema(implementation = ErrorBody::class))])
    suspend fun deleteRecipe(id: Long, authentication: Authentication?): HttpResponse<Unit> {
        service.delete(authentication.actor().orLoginRequired(), id)
        return HttpResponse.noContent()
    }

    @Get("/recipes/{id}/grants")
    @Secured(SecurityRule.IS_AUTHENTICATED)
    @Operation(operationId = "listRecipeGrants")
    @ApiResponse(responseCode = "200", description = "Grants")
    @ApiResponse(responseCode = "401", description = "Login required", content = [Content(mediaType = JSON, schema = Schema(implementation = ErrorBody::class))])
    @ApiResponse(responseCode = "403", description = "Not the owner", content = [Content(mediaType = JSON, schema = Schema(implementation = ErrorBody::class))])
    @ApiResponse(responseCode = "404", description = "Missing recipe", content = [Content(mediaType = JSON, schema = Schema(implementation = ErrorBody::class))])
    suspend fun listRecipeGrants(id: Long, authentication: Authentication?): List<RecipeGrant> =
        service.grants(authentication.actor().orLoginRequired(), id)

    @Put("/recipes/{id}/grants")
    @Secured(SecurityRule.IS_AUTHENTICATED)
    @Operation(operationId = "upsertRecipeGrant")
    @RequestBody(required = true, description = "Grant")
    @ApiResponse(responseCode = "200", description = "Grants")
    @ApiResponse(responseCode = "400", description = "Invalid grant", content = [Content(mediaType = JSON, schema = Schema(implementation = ErrorBody::class))])
    @ApiResponse(responseCode = "401", description = "Login required", content = [Content(mediaType = JSON, schema = Schema(implementation = ErrorBody::class))])
    @ApiResponse(responseCode = "403", description = "Not the owner", content = [Content(mediaType = JSON, schema = Schema(implementation = ErrorBody::class))])
    @ApiResponse(responseCode = "404", description = "Missing user or recipe", content = [Content(mediaType = JSON, schema = Schema(implementation = ErrorBody::class))])
    suspend fun upsertRecipeGrant(id: Long, authentication: Authentication?, @Body body: GrantWrite): List<RecipeGrant> =
        service.grant(authentication.actor().orLoginRequired(), id, body)

    @Delete("/recipes/{id}/grants/{userId}")
    @Secured(SecurityRule.IS_AUTHENTICATED)
    @Operation(operationId = "deleteRecipeGrant")
    @ApiResponse(responseCode = "204", description = "Grant removed")
    @ApiResponse(responseCode = "401", description = "Login required", content = [Content(mediaType = JSON, schema = Schema(implementation = ErrorBody::class))])
    @ApiResponse(responseCode = "403", description = "Not the owner", content = [Content(mediaType = JSON, schema = Schema(implementation = ErrorBody::class))])
    @ApiResponse(responseCode = "404", description = "Missing recipe", content = [Content(mediaType = JSON, schema = Schema(implementation = ErrorBody::class))])
    suspend fun deleteRecipeGrant(id: Long, userId: Long, authentication: Authentication?): HttpResponse<Unit> {
        service.revoke(authentication.actor().orLoginRequired(), id, userId)
        return HttpResponse.noContent()
    }

    @Post("/recipes/{id}/comments")
    @Status(HttpStatus.CREATED)
    @Secured(SecurityRule.IS_AUTHENTICATED)
    @Operation(operationId = "createRecipeComment")
    @RequestBody(required = true, description = "Step comment")
    @ApiResponse(responseCode = "201", description = "Created comment")
    @ApiResponse(responseCode = "400", description = "Invalid comment", content = [Content(mediaType = JSON, schema = Schema(implementation = ErrorBody::class))])
    @ApiResponse(responseCode = "401", description = "Login required", content = [Content(mediaType = JSON, schema = Schema(implementation = ErrorBody::class))])
    @ApiResponse(responseCode = "404", description = "Missing recipe", content = [Content(mediaType = JSON, schema = Schema(implementation = ErrorBody::class))])
    suspend fun createRecipeComment(id: Long, authentication: Authentication?, @Body body: CommentWrite): CommentResponse =
        service.comment(authentication.actor().orLoginRequired(), id, body)

    @Delete("/recipes/{id}/comments/{commentId}")
    @Secured(SecurityRule.IS_AUTHENTICATED)
    @Operation(operationId = "deleteRecipeComment")
    @ApiResponse(responseCode = "204", description = "Deleted comment")
    @ApiResponse(responseCode = "401", description = "Login required", content = [Content(mediaType = JSON, schema = Schema(implementation = ErrorBody::class))])
    @ApiResponse(responseCode = "403", description = "Not the author or owner", content = [Content(mediaType = JSON, schema = Schema(implementation = ErrorBody::class))])
    @ApiResponse(responseCode = "404", description = "Missing comment", content = [Content(mediaType = JSON, schema = Schema(implementation = ErrorBody::class))])
    suspend fun deleteRecipeComment(id: Long, commentId: Long, authentication: Authentication?): HttpResponse<Unit> {
        service.deleteComment(authentication.actor().orLoginRequired(), id, commentId)
        return HttpResponse.noContent()
    }
}

private fun searchQuery(
    excludeIngredientId: List<Long>?,
    excludeAllergenId: List<Long>?,
    haveIngredientId: List<Long>?,
    haveToolId: List<Long>?,
    dislikeIngredientId: List<Long>?,
) = SearchQuery(
    excludeIngredientIds = excludeIngredientId.orEmpty().toSet(),
    excludeAllergenIds = excludeAllergenId.orEmpty().toSet(),
    haveIngredientIds = haveIngredientId.orEmpty().toSet(),
    haveToolIds = haveToolId.orEmpty().toSet(),
    dislikeIngredientIds = dislikeIngredientId.orEmpty().toSet(),
)
