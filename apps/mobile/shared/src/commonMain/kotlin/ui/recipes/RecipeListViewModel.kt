package com.bieniucieniu.cookbook.mobile.ui.recipes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bieniucieniu.cookbook.api.CookbookApi
import com.bieniucieniu.cookbook.api.client.models.RecipeListItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class RecipeListViewModel(private val api: CookbookApi) : ViewModel() {
    private val _state = MutableStateFlow<LoadState<List<RecipeListItem>>>(LoadState.Loading)
    val state: StateFlow<LoadState<List<RecipeListItem>>> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        _state.value = LoadState.Loading
        viewModelScope.launch {
            _state.value = try {
                val response = api.recipes.listRecipes()
                if (response.success) LoadState.Loaded(response.body())
                else LoadState.Failed("HTTP ${response.status}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LoadState.Failed(e.message ?: "Request failed")
            }
        }
    }
}
