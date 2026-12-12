package com.bieniucieniu.cookbook.mobile.feature.recipes

import kotlinx.serialization.Serializable

// Type-safe routes (JetBrains navigation-compose). Navigate with `nav.navigate(Cook(id))`, read
// arguments with `entry.toRoute<Cook>()`. Other features reach these through `AppNavigator`.

/** The recipes area: a top-level destination with its own back stack. */
@Serializable
data object RecipesGraph

/**
 * `/` and `/recipes/:id` on the web: the list, with recipe [id] open in the detail pane (beside
 * the list from expanded widths, over it on phones). Picking recipes moves inside this
 * destination, not the back stack.
 */
@Serializable
data class RecipesHome(val id: Long? = null)

/** `/recipes/:id/:step` on the web: cook mode, pushed over the recipe. [step] null: the first step. */
@Serializable
data class Cook(val id: Long, val step: String? = null)

/** Collaborators and delete for a recipe the user owns, a pushed screen. The web keeps these in the share sheet and menu. */
@Serializable
data class RecipeSettings(val id: Long)
