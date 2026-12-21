package com.bieniucieniu.cookbook.mobile.feature.recipes.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bieniucieniu.cookbook.api.client.models.RecipeListItem
import com.bieniucieniu.cookbook.mobile.auth.AuthRepository
import com.bieniucieniu.cookbook.mobile.auth.Session
import com.bieniucieniu.cookbook.mobile.data.RecipeRepository
import com.bieniucieniu.cookbook.mobile.data.Resource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.bieniucieniu.cookbook.mobile.ui.common.Messenger

class RecipeListViewModel(
    private val repository: RecipeRepository,
    private val auth: AuthRepository,
    private val messenger: Messenger,
) : ViewModel() {
    private val refreshes = MutableStateFlow(0)

    /** Cached list first, then the network; pull to refresh forces a fetch. */
    val recipes: StateFlow<Resource<List<RecipeListItem>>> = refreshes
        .flatMapLatest { count -> repository.recipes(refresh = count > 0) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Resource())

    /** Signed in: New recipe shows, and the empty state invites a first recipe. */
    val signedIn: StateFlow<Boolean> = auth.session
        .map { it is Session.SignedIn }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** A login is running (the browser sheet is open). */
    val loggingIn: StateFlow<Boolean> = auth.busy

    /** Log in sits next to the settings gear; log out stays in settings. */
    fun login() {
        viewModelScope.launch { auth.login()?.let { messenger.show("Could not log in: $it") } }
    }

    fun refresh() {
        refreshes.value += 1
    }
}
