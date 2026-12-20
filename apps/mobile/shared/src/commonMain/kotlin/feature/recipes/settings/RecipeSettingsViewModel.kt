package com.bieniucieniu.cookbook.mobile.feature.recipes.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bieniucieniu.cookbook.api.client.models.RecipeDetail
import com.bieniucieniu.cookbook.api.client.models.RecipeGrant
import com.bieniucieniu.cookbook.mobile.data.RecipeRepository
import com.bieniucieniu.cookbook.mobile.domain.Visibility
import com.bieniucieniu.cookbook.mobile.domain.detailToDraft
import com.bieniucieniu.cookbook.mobile.domain.toDomain
import com.bieniucieniu.cookbook.mobile.ui.common.Messenger
import com.bieniucieniu.cookbook.mobile.ui.common.userMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Who can see or edit a recipe. [grants] null while loading or when the caller may not manage access. */
data class ShareState(val grants: List<RecipeGrant>? = null, val loading: Boolean = true, val error: String? = null)

/** Recipe settings: the title, visibility, who it is shared with, and delete. */
class RecipeSettingsViewModel(
    private val id: Long,
    private val repository: RecipeRepository,
    private val messenger: Messenger,
) : ViewModel() {
    private val detail: StateFlow<RecipeDetail?> = repository.recipe(id)
        .map { it.data }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val title: StateFlow<String?> = detail
        .map { it?.title }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Null until the recipe loads. */
    val visibility: StateFlow<Visibility?> = detail
        .map { it?.visibility?.toDomain() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _savingVisibility = MutableStateFlow(false)
    val savingVisibility: StateFlow<Boolean> = _savingVisibility.asStateFlow()

    private val _share = MutableStateFlow(ShareState())
    val share: StateFlow<ShareState> = _share.asStateFlow()

    init {
        viewModelScope.launch {
            _share.value = try {
                ShareState(grants = repository.grants(id), loading = false)
            } catch (e: Exception) {
                ShareState(loading = false, error = e.userMessage())
            }
        }
    }

    fun share(email: String, write: Boolean) {
        viewModelScope.launch {
            try {
                val grants = repository.grant(id, email, write)
                _share.update { it.copy(grants = grants, error = null) }
            } catch (e: Exception) {
                _share.update { it.copy(error = "Could not share: ${e.userMessage()}") }
            }
        }
    }

    fun revoke(userId: Long) {
        viewModelScope.launch {
            try {
                repository.revoke(id, userId)
                _share.update { state -> state.copy(grants = state.grants?.filterNot { it.userId == userId }, error = null) }
            } catch (e: Exception) {
                _share.update { it.copy(error = "Could not remove access: ${e.userMessage()}") }
            }
        }
    }

    /** Saves the recipe as it is with a new [Visibility]. A failure goes to the [Messenger]. */
    fun setVisibility(visibility: Visibility) {
        val current = detail.value ?: return
        if (_savingVisibility.value || current.visibility.toDomain() == visibility) return
        val draft = detailToDraft(current)
        _savingVisibility.value = true
        viewModelScope.launch {
            try {
                repository.update(id, draft.copy(visibility = visibility))
            } catch (e: Exception) {
                messenger.show("Could not change visibility: ${e.userMessage()}")
            } finally {
                _savingVisibility.value = false
            }
        }
    }

    /** Deletes the recipe; true when it is gone. A failure goes to the [Messenger]. */
    suspend fun delete(): Boolean = try {
        repository.delete(id)
        true
    } catch (e: Exception) {
        messenger.show("Could not delete the recipe: ${e.userMessage()}")
        false
    }
}
