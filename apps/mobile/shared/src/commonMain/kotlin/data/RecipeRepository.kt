package com.bieniucieniu.cookbook.mobile.data

import com.bieniucieniu.cookbook.api.CookbookApi
import com.bieniucieniu.cookbook.api.client.models.CommentWrite
import com.bieniucieniu.cookbook.api.client.models.GrantWrite
import com.bieniucieniu.cookbook.api.client.models.NamedWrite
import com.bieniucieniu.cookbook.api.client.models.RecipePermission
import com.bieniucieniu.cookbook.api.client.models.PhotoCreated
import com.bieniucieniu.cookbook.api.client.models.RecipeDetail
import com.bieniucieniu.cookbook.api.client.models.RecipeGrant
import com.bieniucieniu.cookbook.api.client.models.RecipeListItem
import com.bieniucieniu.cookbook.mobile.domain.Catalog
import com.bieniucieniu.cookbook.mobile.domain.CatalogItem
import com.bieniucieniu.cookbook.mobile.domain.ItemKind
import com.bieniucieniu.cookbook.mobile.domain.RecipeDraft
import com.bieniucieniu.cookbook.mobile.domain.draftToWrite
import com.bieniucieniu.cookbook.mobile.domain.slugify
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

/**
 * Everything the screens read and write. Reads stream from [Stores] (cache first, then network).
 * Writes call the API, then refetch what they changed so every screen updates.
 */
class RecipeRepository(
    private val api: CookbookApi,
    private val stores: Stores,
    private val http: HttpClient,
    private val baseUrl: String,
    scope: CoroutineScope,
) {
    fun recipes(refresh: Boolean = false): Flow<Resource<List<RecipeListItem>>> = stores.stream(stores.recipes, Unit, refresh)

    fun recipe(id: Long): Flow<Resource<RecipeDetail>> = stores.stream(stores.recipe, id)

    /** Ingredient and tool names, sorted. Empty until the first load. */
    // One copy for the whole app, built off the main thread: every screen shares it instead of
    // decoding and sorting both dictionaries again. Kept while anyone reads it, and 1 min after.
    private val sharedCatalog: StateFlow<Catalog> = combine(
        stores.stream(stores.ingredients, Unit),
        stores.stream(stores.tools, Unit),
    ) { ingredients, tools ->
        Catalog(
            ingredients = ingredients.data.orEmpty().map { CatalogItem(it.id, it.slug, it.name) }.sortedBy { it.name.lowercase() },
            tools = tools.data.orEmpty().map { CatalogItem(it.id, it.slug, it.name) }.sortedBy { it.name.lowercase() },
        )
    }.flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.WhileSubscribed(60_000), Catalog())

    fun catalog(): StateFlow<Catalog> = sharedCatalog

    private val photos = "$baseUrl/api/v1/photos"

    fun photoUrl(id: Long): String = "$photos/$id"

    suspend fun create(draft: RecipeDraft): RecipeDetail {
        val created = api.recipes.createRecipe(draftToWrite(draft)).bodyOrThrow()
        stores.refresh(stores.recipes, Unit)
        return created
    }

    suspend fun update(id: Long, draft: RecipeDraft): RecipeDetail {
        val updated = api.recipes.updateRecipe(id, draftToWrite(draft)).bodyOrThrow()
        coroutineScope {
            launch { stores.refresh(stores.recipe, id) }
            launch { stores.refresh(stores.recipes, Unit) }
        }
        return updated
    }

    suspend fun delete(id: Long) {
        api.recipes.deleteRecipe(id).ensureSuccess()
        stores.recipe.clear(id)
        stores.refresh(stores.recipes, Unit)
    }

    suspend fun comment(id: Long, stepKey: String, body: String) {
        api.recipes.createRecipeComment(id, CommentWrite(stepKey, body.trim())).bodyOrThrow()
        stores.refresh(stores.recipe, id)
    }

    suspend fun deleteComment(id: Long, commentId: Long) {
        api.recipes.deleteRecipeComment(id, commentId).ensureSuccess()
        stores.refresh(stores.recipe, id)
    }

    /** Null when the caller may not manage access (only the owner can list grants). */
    suspend fun grants(id: Long): List<RecipeGrant>? {
        val response = api.recipes.listRecipeGrants(id)
        return if (response.success) response.body() else null
    }

    suspend fun grant(id: Long, email: String, write: Boolean): List<RecipeGrant> =
        api.recipes.upsertRecipeGrant(
            id,
            GrantWrite(email.trim(), if (write) RecipePermission.Write else RecipePermission.Read),
        ).bodyOrThrow()

    suspend fun revoke(id: Long, userId: Long) {
        api.recipes.deleteRecipeGrant(id, userId).ensureSuccess()
    }

    /** Creates a catalog entry with the same slug rule as the web. */
    suspend fun createItem(kind: ItemKind, name: String): CatalogItem {
        val trimmed = name.trim()
        val write = NamedWrite(slug = slugify(trimmed), name = trimmed)
        val created = when (kind) {
            ItemKind.Ingredient -> api.ingredients.createIngredient(write).bodyOrThrow().let { CatalogItem(it.id, it.slug, it.name) }
            ItemKind.Tool -> api.tools.createTool(write).bodyOrThrow().let { CatalogItem(it.id, it.slug, it.name) }
        }
        when (kind) {
            ItemKind.Ingredient -> stores.refresh(stores.ingredients, Unit)
            ItemKind.Tool -> stores.refresh(stores.tools, Unit)
        }
        return created
    }

    /**
     * Multipart `POST /photos`, field `file`. The generated client takes the file as a string, so
     * this one call is written by hand. [jpeg] is already re-encoded to at most 5 MiB.
     */
    suspend fun uploadPhoto(jpeg: ByteArray): PhotoCreated {
        val response = http.submitFormWithBinaryData(
            url = photos,
            formData = formData {
                append(
                    "file",
                    jpeg,
                    Headers.build {
                        append(HttpHeaders.ContentType, "image/jpeg")
                        append(HttpHeaders.ContentDisposition, "filename=\"photo.jpg\"")
                    },
                )
            },
        )
        if (!response.status.isSuccess()) throw ApiError(response.status.value, "Could not upload the photo")
        return response.body()
    }
}
