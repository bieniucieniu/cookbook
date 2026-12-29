package com.bieniucieniu.cookbook.mobile.feature.recipes

import com.bieniucieniu.cookbook.mobile.di.RootScope
import com.bieniucieniu.cookbook.mobile.feature.recipes.cook.CookTimers
import com.bieniucieniu.cookbook.mobile.feature.recipes.list.RecipeListViewModel
import com.bieniucieniu.cookbook.mobile.feature.recipes.settings.RecipeSettingsViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module
import org.koin.dsl.onClose

val recipesModule = module {
    /** App-wide: timers keep running, and alert, outside cook mode. */
    single { CookTimers(get(), get(), get(RootScope)) } onClose { it?.cancelAll() }
    viewModelOf(::RecipeListViewModel)
    viewModel { (id: Long) -> RecipeViewModel(id, get(), get(), get()) }
    viewModel { (id: Long) -> RecipeSettingsViewModel(id, get(), get()) }
}
