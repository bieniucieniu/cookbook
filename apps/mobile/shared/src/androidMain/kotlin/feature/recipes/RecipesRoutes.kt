package com.bieniucieniu.cookbook.mobile.feature.recipes

import kotlinx.serialization.Serializable

// Type-safe routes (JetBrains navigation-compose). Navigate with `nav.navigate(Cook(id))`, read
// arguments with `entry.toRoute<Cook>()`. Other features reach these through `AppNavigator`.

/** The recipes graph, the start of the stack. [AppNavigator.recipes] pops back to it. */
@Serializable
data object RecipesGraph

/** `/` on the web: the recipe list, the root of the stack. */
@Serializable
data object RecipeList

/** `/recipes/:id` on the web: one recipe, pushed over the list. */
@Serializable
data class Recipe(val id: Long)

/**
 * `/recipes/:id/:step` on the web: cook mode, pushed over the recipe. [step] is only the page to
 * open on (null: the first step); paging does not write it back.
 */
@Serializable
data class Cook(val id: Long, val step: String? = null)

/** Collaborators and delete for a recipe the user owns, a pushed screen. The web keeps these in the share sheet and menu. */
@Serializable
data class RecipeSettings(val id: Long)
