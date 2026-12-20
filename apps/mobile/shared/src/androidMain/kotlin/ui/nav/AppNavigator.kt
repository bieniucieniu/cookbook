package com.bieniucieniu.cookbook.mobile.ui.nav

/**
 * Every move between features, named. Feature graphs call these instead of building routes and
 * `popUpTo` rules themselves, so a feature never imports another's routes or screens and the
 * back stack rules live in one place (the shell's implementation). Moves inside one destination
 * (list to detail in the recipes panes) stay with that destination.
 */
interface AppNavigator {
    /** Up one level: pops the current screen or sheet. */
    fun back()

    /** The recipe list, with recipe [id] pushed over it (null: just the list). Clears what was above it. */
    fun recipes(id: Long? = null)

    /** Recipe [id], pushed over the current screen. */
    fun recipe(id: Long)

    /** Cook mode for [id], at [step] (null: the first step). */
    fun cook(id: Long, step: String? = null)

    /** Back from cook mode to the recipe it was opened from. */
    fun leaveCook(id: Long)

    fun newRecipe()

    fun editRecipe(id: Long)

    /** Collaborators and delete for a recipe the user owns. */
    fun recipeSettings(id: Long)

    /** App settings: account, theme, text size. */
    fun settings()
}
