package com.bieniucieniu.cookbook.mobile.di

import com.bieniucieniu.cookbook.api.CookbookApi
import com.bieniucieniu.cookbook.api.defaultHttpClient
import com.bieniucieniu.cookbook.mobile.ui.recipes.RecipeDetailViewModel
import com.bieniucieniu.cookbook.mobile.ui.recipes.RecipeListViewModel
import io.ktor.client.HttpClient
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module
import org.koin.dsl.onClose

/** App graph. The app owns the one [HttpClient]; [CookbookApi] borrows it. */
fun appModule(baseUrl: String) = module {
    single<HttpClient> { defaultHttpClient() } onClose { it?.close() }
    single { CookbookApi(baseUrl, get()) }
    viewModelOf(::RecipeListViewModel)
    viewModel { (id: String) -> RecipeDetailViewModel(id, get()) }
}
