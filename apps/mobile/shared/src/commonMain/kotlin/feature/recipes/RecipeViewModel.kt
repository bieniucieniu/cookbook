package com.bieniucieniu.cookbook.mobile.feature.recipes

import androidx.compose.runtime.Composable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewModelScope
import com.bieniucieniu.cookbook.api.client.models.CommentResponse
import com.bieniucieniu.cookbook.api.client.models.RecipeDetail
import com.bieniucieniu.cookbook.mobile.auth.AuthRepository
import com.bieniucieniu.cookbook.mobile.auth.Session
import com.bieniucieniu.cookbook.mobile.data.RecipeRepository
import com.bieniucieniu.cookbook.mobile.data.Resource
import com.bieniucieniu.cookbook.mobile.domain.Catalog
import com.bieniucieniu.cookbook.mobile.domain.DraftNode
import com.bieniucieniu.cookbook.mobile.domain.RecipeDraft
import com.bieniucieniu.cookbook.mobile.domain.RecipeSummary
import com.bieniucieniu.cookbook.mobile.domain.detailToDraft
import com.bieniucieniu.cookbook.mobile.domain.lanes
import com.bieniucieniu.cookbook.mobile.domain.stepNumbers
import com.bieniucieniu.cookbook.mobile.domain.summarize
import com.bieniucieniu.cookbook.mobile.ui.common.Messenger
import com.bieniucieniu.cookbook.mobile.ui.common.userMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** A recipe, shaped for the list view and cook mode. Mirrors the web's `RecipeViewContext`. */
data class RecipeView(
    val detail: RecipeDetail,
    val draft: RecipeDraft,
    val lanes: List<List<DraftNode>>,
    val numbers: Map<String, Int>,
    val summary: RecipeSummary,
) {
    val firstStep: String? get() = lanes.firstOrNull()?.firstOrNull()?.key

    /** The lane index that holds [step], or 0. */
    fun laneOf(step: String?): Int = lanes.indexOfFirst { lane -> lane.any { it.key == step } }.coerceAtLeast(0)

    fun comments(step: String): List<CommentResponse> = detail.comments.orEmpty().filter { it.stepKey == step }

    companion object {
        fun of(detail: RecipeDetail): RecipeView {
            val draft = detailToDraft(detail)
            return RecipeView(
                detail = detail,
                draft = draft,
                lanes = lanes(draft.nodes, draft.edges),
                numbers = stepNumbers(draft.nodes, draft.edges),
                summary = summarize(draft.nodes, draft.edges),
            )
        }
    }
}

/**
 * One recipe on screen, with this visit's cooks count and check marks. The recipes home holds
 * one per recipe id, shared by the detail pane and cook mode ([recipeViewModel]).
 */
class RecipeViewModel(
    private val id: Long,
    private val repository: RecipeRepository,
    auth: AuthRepository,
    private val messenger: Messenger,
) : ViewModel() {
    // Loading and refresh states re-emit the same detail: build the view (draft, lanes, summary)
    // only when the detail itself changed.
    private var built: Pair<RecipeDetail, RecipeView>? = null

    val recipe: StateFlow<Resource<RecipeView>> = repository.recipe(id)
        .map { resource ->
            val view = resource.data?.let { detail ->
                built?.takeIf { it.first === detail }?.second ?: RecipeView.of(detail).also { built = detail to it }
            }
            Resource(view, resource.loading, resource.error)
        }
        // Decoding and graph layout are CPU work; keep them off the main thread.
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Resource())

    val catalog: StateFlow<Catalog> = repository.catalog

    /** Signed-in user id, for the owner and comment-author checks; null when signed out. */
    val userId: StateFlow<Long?> = auth.session
        .map { (it as? Session.SignedIn)?.me?.id }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** The cooks stepper. Scales ingredient amounts on screen only. Null = the recipe's own count. */
    private val _cooks = MutableStateFlow<Int?>(null)
    val cooks: StateFlow<Int?> = _cooks.asStateFlow()

    /** "What you need" check marks. They last for this visit only, as on the web. */
    private val _checked = MutableStateFlow(emptySet<String>())
    val checked: StateFlow<Set<String>> = _checked.asStateFlow()

    /** Ingredients to make with their recipe instead of buying. This visit only; empty = buy all. */
    private val _make = MutableStateFlow(emptySet<Long>())
    val make: StateFlow<Set<Long>> = _make.asStateFlow()

    /** Linked recipes added to the meal. This visit only. */
    private val _meal = MutableStateFlow(emptySet<Long>())
    val meal: StateFlow<Set<Long>> = _meal.asStateFlow()

    val canEdit: StateFlow<Boolean> = combine(recipe, userId) { r, user -> user != null && r.data?.detail?.ownerId == user }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    fun setCooks(value: Int) {
        _cooks.value = value.coerceIn(1, 24)
    }

    fun setMade(ingredientId: Long, made: Boolean) {
        _make.update { if (made) it + ingredientId else it - ingredientId }
    }

    fun setInMeal(recipeId: Long, included: Boolean) {
        _meal.update { if (included) it + recipeId else it - recipeId }
    }

    fun toggle(itemKey: String) {
        _checked.update { if (itemKey in it) it - itemKey else it + itemKey }
    }

    /** Posts a comment; true when it went through (the screen then clears its field). */
    suspend fun comment(step: String, body: String): Boolean =
        body.isNotBlank() && attempt("post the comment") { repository.comment(id, step, body) }

    fun deleteComment(commentId: Long) {
        viewModelScope.launch { attempt("delete the comment") { repository.deleteComment(id, commentId) } }
    }

    /** Runs [block], reporting a failure through the [Messenger]; true on success. */
    private suspend fun attempt(action: String, block: suspend () -> Unit): Boolean {
        _busy.value = true
        return try {
            block()
            true
        } catch (error: Exception) {
            messenger.show("Could not $action: ${error.userMessage()}")
            false
        } finally {
            _busy.value = false
        }
    }
}

/**
 * The [RecipeViewModel] for recipe [id] in [owner]'s store. Screens under the recipes home pass
 * its entry, so the detail pane and cook mode share one instance.
 */
@Composable
fun recipeViewModel(
    id: Long,
    owner: ViewModelStoreOwner = checkNotNull(LocalViewModelStoreOwner.current) { "No ViewModelStoreOwner" },
): RecipeViewModel = koinViewModel(viewModelStoreOwner = owner, key = "recipe-$id") { parametersOf(id) }
