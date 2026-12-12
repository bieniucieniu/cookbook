package com.bieniucieniu.cookbook.mobile.app

import androidx.navigation.NavController
import com.bieniucieniu.cookbook.mobile.feature.editor.Editor
import com.bieniucieniu.cookbook.mobile.feature.recipes.Cook
import com.bieniucieniu.cookbook.mobile.feature.recipes.RecipeSettings
import com.bieniucieniu.cookbook.mobile.feature.recipes.RecipesGraph
import com.bieniucieniu.cookbook.mobile.feature.recipes.RecipesHome
import com.bieniucieniu.cookbook.mobile.feature.settings.Settings
import com.bieniucieniu.cookbook.mobile.ui.nav.AppNavigator

/** [AppNavigator] over the app's one [NavController]: the only place that knows the back stack rules. */
class NavControllerNavigator(private val nav: NavController) : AppNavigator {
    override fun back() {
        nav.popBackStack()
    }

    override fun recipes(id: Long?) {
        // A fresh home: screens and sheets above it go, and the detail pane opens on [id].
        nav.navigate(RecipesHome(id)) { popUpTo<RecipesGraph>() }
    }

    override fun cook(id: Long, step: String?) {
        nav.navigate(Cook(id, step))
    }

    override fun leaveCook(id: Long) {
        // Cook opens over the recipe, so back to it; a deep link may have opened it on its own.
        if (!nav.popBackStack<RecipesHome>(inclusive = false)) recipes(id)
    }

    override fun newRecipe() {
        nav.navigate(Editor())
    }

    override fun editRecipe(id: Long) {
        nav.navigate(Editor(id))
    }

    override fun recipeSettings(id: Long) {
        nav.navigate(RecipeSettings(id)) { launchSingleTop = true }
    }

    override fun settings() {
        nav.navigate(Settings) { launchSingleTop = true }
    }
}
