package com.bieniucieniu.cookbook.mobile.feature.recipes

import androidx.compose.runtime.remember
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.navigation
import com.bieniucieniu.cookbook.mobile.feature.recipes.cook.CookScreen
import com.bieniucieniu.cookbook.mobile.feature.recipes.detail.RecipeScreen
import com.bieniucieniu.cookbook.mobile.feature.recipes.list.RecipeListScreen
import com.bieniucieniu.cookbook.mobile.feature.recipes.settings.RecipeSettingsScreen
import com.bieniucieniu.cookbook.mobile.ui.nav.AppNavigator
import com.bieniucieniu.cookbook.mobile.ui.nav.screen

/** The recipes area: list, recipe, cook mode, and recipe settings, one stack. */
fun NavGraphBuilder.recipesGraph(nav: NavController, navigator: AppNavigator) {
    navigation<RecipesGraph>(startDestination = RecipeList) {
        screen<RecipeList> { _, _ ->
            RecipeListScreen(onOpen = navigator::recipe, onNew = navigator::newRecipe, onSettings = navigator::settings)
        }
        screen<Recipe> { entry, route ->
            RecipeScreen(
                id = route.id,
                onBack = navigator::back,
                onCook = { step -> navigator.cook(route.id, step) },
                onEdit = { navigator.editRecipe(route.id) },
                onSettings = { navigator.recipeSettings(route.id) },
                onOpenRecipe = navigator::recipe,
                viewModel = recipeViewModel(route.id, entry),
            )
        }
        screen<Cook> { _, route ->
            // The recipe screen's view model, so cooks and check marks carry into cook mode.
            val recipe = remember(nav) { nav.getBackStackEntry<Recipe>() }
            CookScreen(
                id = route.id,
                step = route.step,
                onBack = navigator::back,
                onList = { navigator.leaveCook(route.id) },
                viewModel = recipeViewModel(route.id, recipe),
            )
        }
        screen<RecipeSettings> { _, route ->
            RecipeSettingsScreen(id = route.id, onBack = navigator::back, onDeleted = { navigator.recipes() })
        }
    }
}
