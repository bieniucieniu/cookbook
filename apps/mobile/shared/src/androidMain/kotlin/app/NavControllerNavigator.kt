package com.bieniucieniu.cookbook.mobile.app

import androidx.navigation.NavController
import androidx.navigation.NavBackStackEntry
import com.bieniucieniu.cookbook.mobile.feature.editor.Editor
import com.bieniucieniu.cookbook.mobile.feature.editor.EditorLinks
import com.bieniucieniu.cookbook.mobile.feature.editor.EditorMaker
import com.bieniucieniu.cookbook.mobile.feature.recipes.Cook
import com.bieniucieniu.cookbook.mobile.feature.recipes.Recipe
import com.bieniucieniu.cookbook.mobile.feature.recipes.RecipeList
import com.bieniucieniu.cookbook.mobile.feature.recipes.RecipeSettings
import com.bieniucieniu.cookbook.mobile.feature.recipes.RecipesGraph
import com.bieniucieniu.cookbook.mobile.feature.settings.Settings
import com.bieniucieniu.cookbook.mobile.ui.nav.AppNavigator

/** [AppNavigator] over the app's one [NavController]: the only place that knows the back stack rules. */
class NavControllerNavigator(private val nav: NavController) : AppNavigator {
    override fun back() {
        nav.popBackStack()
    }

    override fun recipes(id: Long?) {
        // Back to the list: screens and sheets above it go, then [id] opens over it.
        nav.navigate(RecipeList) { popUpTo<RecipesGraph>() }
        if (id != null) recipe(id)
    }

    override fun recipe(id: Long) {
        nav.navigate(Recipe(id))
    }

    override fun cook(id: Long, step: String?) {
        nav.navigate(Cook(id, step))
    }

    override fun leaveCook(id: Long) {
        // Cook opens over the recipe (deep links build the same stack), so back to it.
        if (!nav.popBackStack<Recipe>(inclusive = false)) recipes(id)
    }

    override fun newRecipe() {
        nav.navigate(Editor())
    }

    override fun editRecipe(id: Long) {
        nav.navigate(Editor(id))
    }

    override fun editorMaker(editorId: Long?, ingredientId: Long) {
        nav.navigate(EditorMaker(editorId, ingredientId)) { launchSingleTop = true }
    }

    override fun editorLinks(editorId: Long?) {
        nav.navigate(EditorLinks(editorId)) { launchSingleTop = true }
    }

    override fun editorEntry(): NavBackStackEntry? = runCatching { nav.getBackStackEntry<Editor>() }.getOrNull()

    override fun recipeSettings(id: Long) {
        nav.navigate(RecipeSettings(id)) { launchSingleTop = true }
    }

    override fun settings() {
        nav.navigate(Settings) { launchSingleTop = true }
    }
}
