package com.bieniucieniu.cookbook.mobile.feature.recipes.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bieniucieniu.cookbook.api.client.models.RecipeListItem
import com.bieniucieniu.cookbook.mobile.auth.AuthRepository
import com.bieniucieniu.cookbook.mobile.auth.Session
import com.bieniucieniu.cookbook.mobile.data.RecipeRepository
import com.bieniucieniu.cookbook.mobile.data.Resource
import com.bieniucieniu.cookbook.mobile.ui.common.Messenger
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class RecipeListViewModel(
    private val repository: RecipeRepository,
    private val auth: AuthRepository,
    private val messenger: Messenger,
) : ViewModel() {
    private val refreshes = MutableStateFlow(0)

    /** Cached list first, then the network; pull to refresh forces a fetch. */
    val recipes: StateFlow<Resource<List<RecipeListItem>>> = refreshes
        .flatMapLatest { count -> repository.recipes(refresh = count > 0) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(TIMEOUT), Resource())

    /** Signed in: New recipe shows, and the empty state invites a first recipe. */
    val signedIn: StateFlow<Boolean> = auth.session
        .map { it is Session.SignedIn }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(TIMEOUT), false)

    /** A login is running (the browser sheet is open). */
    val loggingIn: StateFlow<Boolean> = auth.busy

    /** Log in sits next to the settings gear; log out stays in settings. */
    fun login() {
        viewModelScope.launch {
            auth.login()?.let {
                messenger.show("Could not log in: $it")
            }
        }
    }

    fun refresh() {
        refreshes.value += 1
    }

    companion object {
        const val TIMEOUT = 5_000L
    }
}
