package com.bieniucieniu.cookbook.mobile.data

import com.bieniucieniu.cookbook.api.CookbookApi
import com.bieniucieniu.cookbook.api.client.models.CommentWrite
import com.bieniucieniu.cookbook.api.client.models.GrantWrite
import com.bieniucieniu.cookbook.api.client.models.NamedWrite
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

/**
 * Everything the screens read and write. Reads stream from [Stores] (cache first, then network).
 * Writes call the API, then refetch what they changed so every screen updates.
 */
class RecipeRepository(
    private val api: CookbookApi,
    private val stores: Stores,
    private val http: HttpClient,
    private val baseUrl: String,
) {
    fun recipes(refresh: Boolean = false): Flow<Resource<List<RecipeListItem>>> = stores.stream(stores.recipes, Unit, refresh)

    fun recipe(id: Int, refresh: Boolean = false): Flow<Resource<RecipeDetail>> = stores.stream(stores.recipe, id, refresh)

    /** Ingredient and tool names, sorted. Empty until the first load. */
    fun catalog(): Flow<Catalog> = combine(
        stores.stream(stores.ingredients, Unit),
        stores.stream(stores.tools, Unit),
    ) { ingredients, tools ->
        Catalog(
            ingredients = ingredients.data.orEmpty().mapNotNull { row -> row.id?.let { CatalogItem(it, row.slug, row.name) } }.sortedBy { it.name.lowercase() },
            tools = tools.data.orEmpty().mapNotNull { row -> row.id?.let { CatalogItem(it, row.slug, row.name) } }.sortedBy { it.name.lowercase() },
        )
    }

    fun photoUrl(id: Int): String = "${baseUrl.trimEnd('/')}/api/v1/photos/$id"

    suspend fun create(draft: RecipeDraft): RecipeDetail {
        val created = api.recipes.createRecipe(draftToWrite(draft)).bodyOrThrow()
        stores.refresh(stores.recipes, Unit)
        return created
    }

    suspend fun update(id: Int, draft: RecipeDraft): RecipeDetail {
        val updated = api.recipes.updateRecipe(id.toString(), draftToWrite(draft)).bodyOrThrow()
        coroutineScope {
            launch { stores.refresh(stores.recipe, id) }
            launch { stores.refresh(stores.recipes, Unit) }
        }
        return updated
    }

    suspend fun delete(id: Int) {
        api.recipes.deleteRecipe(id.toString()).ensureSuccess()
        stores.recipe.clear(id)
        stores.refresh(stores.recipes, Unit)
    }

    suspend fun comment(id: Int, stepKey: String, body: String) {
        api.recipes.createRecipeComment(id.toString(), CommentWrite(stepKey, body.trim())).bodyOrThrow()
        stores.refresh(stores.recipe, id)
    }

    suspend fun deleteComment(id: Int, commentId: Int) {
        api.recipes.deleteRecipeComment(id.toString(), commentId.toString()).ensureSuccess()
        stores.refresh(stores.recipe, id)
    }

    /** Null when the caller may not manage access (only the owner can list grants). */
    suspend fun grants(id: Int): List<RecipeGrant>? {
        val response = api.recipes.listRecipeGrants(id.toString())
        return if (response.success) response.body() else null
    }

    suspend fun grant(id: Int, email: String, write: Boolean): List<RecipeGrant> =
        api.recipes.upsertRecipeGrant(
            id.toString(),
            GrantWrite(email.trim(), if (write) GrantWrite.Permission.WRITE else GrantWrite.Permission.READ),
        ).bodyOrThrow()

    suspend fun revoke(id: Int, userId: Int) {
        api.recipes.deleteRecipeGrant(id.toString(), userId.toString()).ensureSuccess()
    }

    /** Creates a catalog entry with the same slug rule as the web. */
    suspend fun createItem(kind: ItemKind, name: String): CatalogItem {
        val trimmed = name.trim()
        val write = NamedWrite(slug = slugify(trimmed), name = trimmed)
        val (id, slug, created) = when (kind) {
            ItemKind.Ingredient -> api.ingredients.createIngredient(write).bodyOrThrow().let { Triple(it.id, it.slug, it.name) }
            ItemKind.Tool -> api.tools.createTool(write).bodyOrThrow().let { Triple(it.id, it.slug, it.name) }
        }
        when (kind) {
            ItemKind.Ingredient -> stores.refresh(stores.ingredients, Unit)
            ItemKind.Tool -> stores.refresh(stores.tools, Unit)
        }
        return CatalogItem(id ?: throw ApiError(0, "Created \"$created\" has no id"), slug, created)
    }

    /**
     * Multipart `POST /photos`, field `file`. The generated client takes the file as a string, so
     * this one call is written by hand. [jpeg] is already re-encoded to at most 5 MiB.
     */
    suspend fun uploadPhoto(jpeg: ByteArray): PhotoCreated {
        val response = http.submitFormWithBinaryData(
            url = "${baseUrl.trimEnd('/')}/api/v1/photos",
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

    suspend fun refreshAll() = coroutineScope {
        launch { stores.refresh(stores.recipes, Unit) }
        launch { stores.refresh(stores.ingredients, Unit) }
        launch { stores.refresh(stores.tools, Unit) }
        Unit
    }
}
