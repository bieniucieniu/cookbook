package com.bieniucieniu.cookbook.mobile.data

import com.bieniucieniu.cookbook.api.CookbookApi
import com.bieniucieniu.cookbook.api.CookbookJson
import io.ktor.client.statement.bodyAsText
import com.bieniucieniu.cookbook.api.client.infrastructure.HttpResponse
import com.bieniucieniu.cookbook.api.client.models.Ingredient
import com.bieniucieniu.cookbook.api.client.models.MeResponse
import com.bieniucieniu.cookbook.api.client.models.RecipeDetail
import com.bieniucieniu.cookbook.api.client.models.RecipeListItem
import com.bieniucieniu.cookbook.api.client.models.Tool
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.scan
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import org.mobilenativefoundation.store.store5.Fetcher
import org.mobilenativefoundation.store.store5.SourceOfTruth
import org.mobilenativefoundation.store.store5.Store
import org.mobilenativefoundation.store.store5.StoreBuilder
import org.mobilenativefoundation.store.store5.StoreReadRequest
import org.mobilenativefoundation.store.store5.StoreReadResponse
import org.mobilenativefoundation.store.store5.impl.extensions.fresh
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/** A failed API call. [status] is the HTTP status, 0 when the request never got an answer. */
class ApiError(val status: Int, message: String) : Exception(message)

/** The body of a successful response, or [ApiError] with the API's `{errors}` text. */
suspend fun <T : Any> HttpResponse<T>.bodyOrThrow(): T {
    if (success) return body()
    throw ApiError(status, errorText())
}

/** Throws [ApiError] unless the response is a success. For calls with no body. */
suspend fun HttpResponse<*>.ensureSuccess() {
    if (!success) throw ApiError(status, errorText())
}

private suspend fun HttpResponse<*>.errorText(): String {
    val raw = try {
        response.bodyAsText()
    } catch (_: Exception) {
        ""
    }
    val parsed = try {
        CookbookJson.decodeFromString(ErrorList.serializer(), raw).errors.joinToString("; ")
    } catch (_: Exception) {
        ""
    }
    return parsed.ifBlank { "HTTP $status" }
}

@Serializable
private data class ErrorList(val errors: List<String> = emptyList())

/** Who is signed in, cached so the shell renders offline. [me] null = signed out. */
@Serializable
data class Account(val me: MeResponse? = null)

/**
 * What a screen shows for one store: the cached value (if any) while a refresh runs, and the
 * last error. A cached value stays on screen when the network fails.
 */
data class Resource<out T>(val data: T? = null, val loading: Boolean = true, val error: Throwable? = null)

fun <T> Flow<StoreReadResponse<Cached<T>>>.asResource(): Flow<Resource<T>> =
    scan(Resource<T>()) { last, response ->
        when (response) {
            is StoreReadResponse.Data -> Resource(response.value.value, loading = false, error = null)
            is StoreReadResponse.Loading -> last.copy(loading = true)
            is StoreReadResponse.NoNewData -> last.copy(loading = false)
            is StoreReadResponse.Error.Exception -> last.copy(loading = false, error = response.error)
            is StoreReadResponse.Error.Message -> last.copy(loading = false, error = Exception(response.message))
            is StoreReadResponse.Error.Custom<*> -> last.copy(loading = false, error = Exception(response.errorMessageOrNull()))
            else -> last
        }
    }

/**
 * Store5 stores over [Cache]. Each fetches through [CookbookApi], writes the JSON row, and
 * streams the row back, so every screen reading a recipe sees one copy.
 */
class Stores(private val api: CookbookApi, private val cache: Cache) {
    private fun <K : Any, T : Any> store(
        kind: String,
        serializer: KSerializer<T>,
        maxAge: Duration,
        keyOf: (K) -> String,
        fetch: suspend (K) -> T,
    ): Store<K, Cached<T>> = StoreBuilder.from(
        fetcher = Fetcher.of { key: K -> Cached(fetch(key), nowMillis()) },
        sourceOfTruth = SourceOfTruth.of<K, Cached<T>, Cached<T>>(
            reader = { key -> cache.observe(kind, keyOf(key), serializer) },
            writer = { key, value -> cache.write(kind, keyOf(key), serializer, value) },
            delete = { key -> cache.remove(kind, keyOf(key)) },
            deleteAll = { cache.clearKind(kind) },
        ),
    ).build().also { maxAges[it] = maxAge }

    /**
     * How old a cached row may get before a read refreshes it. Not a Store5 `Validator`: that hides
     * a stale row until the network answers (a spinner, and nothing offline). Here the row shows at
     * once and [stream] refreshes it in the background.
     */
    private val maxAges = mutableMapOf<Store<*, *>, Duration>()

    val recipes: Store<Unit, Cached<List<RecipeListItem>>> =
        store("recipes", ListSerializer(RecipeListItem.serializer()), 5.minutes, { "all" }) {
            api.recipes.listRecipes().bodyOrThrow()
        }

    val recipe: Store<Long, Cached<RecipeDetail>> =
        store("recipe", RecipeDetail.serializer(), 5.minutes, { it.toString() }) { id ->
            api.recipes.getRecipe(id).bodyOrThrow()
        }

    val ingredients: Store<Unit, Cached<List<Ingredient>>> =
        store("ingredients", ListSerializer(Ingredient.serializer()), 1.hours, { "all" }) {
            api.ingredients.listIngredients().bodyOrThrow()
        }

    val tools: Store<Unit, Cached<List<Tool>>> =
        store("tools", ListSerializer(Tool.serializer()), 1.hours, { "all" }) {
            api.tools.listTools().bodyOrThrow()
        }

    /** 401 means signed out, which is an answer to cache, not an error. */
    val account: Store<Unit, Cached<Account>> =
        store("account", Account.serializer(), 5.minutes, { "me" }) {
            val response = api.auth.currentUser()
            if (response.status == 401) Account(null) else Account(response.bodyOrThrow())
        }

    /**
     * Cache first: a cached row shows at once, whatever its age. A missing row (or [refresh]) fetches
     * now; a row older than the store's max age refreshes in the background and the screen updates
     * when it lands. Offline, the cached row stays.
     */
    fun <K : Any, T> stream(store: Store<K, Cached<T>>, key: K, refresh: Boolean = false): Flow<Resource<T>> =
        channelFlow {
            val maxAge = maxAges[store]
            var checked = refresh
            store.stream(StoreReadRequest.cached(key, refresh = refresh)).collect { response ->
                send(response)
                if (!checked && response is StoreReadResponse.Data) {
                    checked = true
                    val stale = maxAge != null && nowMillis() - response.value.fetchedAt >= maxAge.inWholeMilliseconds
                    if (stale) launch { refresh(store, key) }
                }
            }
        }.asResource()

    /** After a write: refetch what the write changed, like the web's revalidate-everything. */
    suspend fun <K : Any, T> refresh(store: Store<K, Cached<T>>, key: K) {
        try {
            store.fresh(key)
        } catch (_: Exception) {
            // Offline: the screen keeps the cached copy and its own error state.
        }
    }

    suspend fun clearAll() {
        cache.clearAll()
        recipes.clear()
        recipe.clear()
        ingredients.clear()
        tools.clear()
        account.clear()
    }
}
