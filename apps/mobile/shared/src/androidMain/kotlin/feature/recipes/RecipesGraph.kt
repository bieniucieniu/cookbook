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
            RecipeListScreen(
                onOpen = navigator::recipe,
                onNew = navigator::newRecipe,
                onSettings = navigator::settings
            )
        }
        screen<Recipe> { entry, (id) ->
            RecipeScreen(
                id = id,
                onBack = navigator::back,
                onCook = { step -> navigator.cook(id, step) },
                onEdit = { navigator.editRecipe(id) },
                onSettings = { navigator.recipeSettings(id) },
                onOpenRecipe = navigator::recipe,
                viewModel = recipeViewModel(id, entry),
            )
        }
        screen<Cook> { _, (id, step) ->
            // The recipe screen's view model, so cooks and check marks carry into cook mode.
            val recipe = remember(nav) { nav.getBackStackEntry<Recipe>() }
            CookScreen(
                id = id,
                step = step,
                onBack = navigator::back,
                onList = { navigator.leaveCook(id) },
                viewModel = recipeViewModel(id, recipe),
            )
        }
        screen<RecipeSettings> { _, (id) ->
            RecipeSettingsScreen(id = id, onBack = navigator::back, onDeleted = { navigator.recipes() })
        }
    }
}
