package com.bieniucieniu.cookbook.mobile.feature.recipes

import androidx.compose.runtime.remember
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.navigation
import com.bieniucieniu.cookbook.mobile.di.AppScope
import com.bieniucieniu.cookbook.mobile.feature.recipes.cook.CookScreen
import com.bieniucieniu.cookbook.mobile.feature.recipes.cook.CookTimers
import com.bieniucieniu.cookbook.mobile.feature.recipes.home.RecipesHomeScreen
import com.bieniucieniu.cookbook.mobile.feature.recipes.list.RecipeListViewModel
import com.bieniucieniu.cookbook.mobile.feature.recipes.settings.RecipeSettingsScreen
import com.bieniucieniu.cookbook.mobile.feature.recipes.settings.RecipeSettingsViewModel
import com.bieniucieniu.cookbook.mobile.ui.nav.AppNavigator
import com.bieniucieniu.cookbook.mobile.ui.nav.cover
import com.bieniucieniu.cookbook.mobile.ui.nav.screen
import com.bieniucieniu.cookbook.mobile.ui.nav.sheet
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module
import org.koin.dsl.onClose

/** The recipes area: home (list + detail panes), cook mode, and recipe settings. */
fun NavGraphBuilder.recipesGraph(nav: NavController, navigator: AppNavigator) {
    navigation<RecipesGraph>(startDestination = RecipesHome()) {
        screen<RecipesHome> { entry, route -> RecipesHomeScreen(entry, route.id, navigator) }
        cover<Cook> { _, route ->
            // The detail pane's view model, so cooks and check marks carry into cook mode.
            val home = remember(nav) { nav.getBackStackEntry<RecipesHome>() }
            CookScreen(
                id = route.id,
                step = route.step,
                onBack = navigator::back,
                onList = { navigator.leaveCook(route.id) },
                settled = !transition.isRunning,
                viewModel = recipeViewModel(route.id, home),
            )
        }
        sheet<RecipeSettings>(onDismiss = navigator::back) { _, route ->
            RecipeSettingsScreen(id = route.id, onBack = navigator::back, onDeleted = { navigator.recipes() })
        }
    }
}

val recipesModule = module {
    /** App-wide: timers keep running, and alert, outside cook mode. */
    single { CookTimers(get(), get(), get(AppScope)) } onClose { it?.cancelAll() }
    viewModelOf(::RecipeListViewModel)
    viewModel { (id: Int) -> RecipeViewModel(id, get(), get(), get()) }
    viewModel { (id: Int) -> RecipeSettingsViewModel(id, get(), get()) }
}
