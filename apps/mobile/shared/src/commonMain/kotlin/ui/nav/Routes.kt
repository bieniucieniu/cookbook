package com.bieniucieniu.cookbook.mobile.ui.nav

import kotlinx.serialization.Serializable

// Type-safe navigation routes (JetBrains navigation-compose). No string routes anywhere: navigate
// with `navController.navigate(Recipe(id))` and read arguments with `entry.toRoute<Recipe>()`.

/** Graph holding the browse screens, so view models scoped to it outlive single destinations. */
@Serializable
data object BrowseGraph

/** `/` on the web. */
@Serializable
data object RecipeList

/** `/recipes/:id` on the web. On expanded widths it shows next to the list. */
@Serializable
data class Recipe(val id: Int)

/** Collaborators and delete for a recipe the user owns. The web keeps these in the recipe's share sheet and menu. */
@Serializable
data class RecipeSettings(val id: Int)

/** `/recipes/:id/:step` on the web. [step] is where cook mode opens (null: the first step); parts then move in its nested [CookPart] navigation. */
@Serializable
data class Cook(val id: Int, val step: String? = null)

/**
 * One part (lane) of cook mode, in the cook screen's nested navigation; the top bar, timers, and
 * bottom toolbar stay outside it. [step] is the tab to open within the lane, null for the first.
 */
@Serializable
data class CookPart(val lane: Int, val step: String? = null)

/** Theme, text size, and (debug builds) the API origin. No web equivalent: the web keeps them in the app bar. */
@Serializable
data object Settings

/** `/recipes/new` ([id] null) and `/recipes/:id/edit`. [step] is the selected step, `details`, or null. */
@Serializable
data class Editor(val id: Int? = null, val step: String? = null)
