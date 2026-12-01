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

/** `/recipes/:id/:step` on the web. [step] null starts at the first step. */
@Serializable
data class Cook(val id: Int, val step: String? = null)

/** `/recipes/new` ([id] null) and `/recipes/:id/edit`. [step] is the selected step, `details`, or null. */
@Serializable
data class Editor(val id: Int? = null, val step: String? = null)
