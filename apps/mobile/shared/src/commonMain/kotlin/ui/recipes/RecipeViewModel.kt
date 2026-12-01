package com.bieniucieniu.cookbook.mobile.ui.recipes

import androidx.lifecycle.ViewModel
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
import com.bieniucieniu.cookbook.mobile.ui.common.userMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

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

class RecipeViewModel(
    private val id: Int,
    private val repository: RecipeRepository,
    auth: AuthRepository,
) : ViewModel() {
    val recipe: StateFlow<Resource<RecipeView>> = repository.recipe(id)
        .map { resource -> Resource(resource.data?.let(RecipeView::of), resource.loading, resource.error) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Resource())

    val catalog: StateFlow<Catalog> = repository.catalog().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Catalog())

    /** Signed-in user id, for the owner and comment-author checks. */
    val userId: StateFlow<Int?> = auth.session
        .map { (it as? Session.SignedIn)?.me?.id }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val signedIn: StateFlow<Boolean> = userId.map { it != null }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** The cooks stepper. Scales ingredient amounts on screen only. Null = the recipe's own count. */
    private val _cooks = MutableStateFlow<Int?>(null)
    val cooks: StateFlow<Int?> = _cooks.asStateFlow()

    /** "What you need" check marks. They last for this visit only, as on the web. */
    private val _checked = MutableStateFlow(emptySet<String>())
    val checked: StateFlow<Set<String>> = _checked.asStateFlow()

    val canEdit: StateFlow<Boolean> = combine(recipe, userId) { r, user -> user != null && r.data?.detail?.ownerId == user }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    fun setCooks(value: Int) {
        _cooks.value = value.coerceIn(1, 24)
    }

    fun toggle(itemKey: String) {
        _checked.update { if (itemKey in it) it - itemKey else it + itemKey }
    }

    /** Runs [block]; returns an error message or null. */
    private suspend fun attempt(action: String, block: suspend () -> Unit): String? {
        _busy.value = true
        return try {
            block()
            null
        } catch (error: Exception) {
            "Could not $action: ${error.userMessage()}"
        } finally {
            _busy.value = false
        }
    }

    suspend fun delete(): String? = attempt("delete the recipe") { repository.delete(id) }

    suspend fun comment(step: String, body: String): String? =
        if (body.isBlank()) null else attempt("post the comment") { repository.comment(id, step, body) }

    suspend fun deleteComment(commentId: Int): String? = attempt("delete the comment") { repository.deleteComment(id, commentId) }
}
