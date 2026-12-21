package com.bieniucieniu.cookbook.mobile.ui.nav

import androidx.navigation.NavBackStackEntry

/**
 * Every move between features, named. Feature graphs call these instead of building routes and
 * `popUpTo` rules themselves, so a feature never imports another's routes or screens and the
 * back stack rules live in one place (the shell's implementation, `NavControllerNavigator`).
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

    /** "Can be made with" for [ingredientId] in the editor for [editorId] (null: a new recipe). */
    fun editorMaker(editorId: Long?, ingredientId: Long)

    /** "Goes well with" in the editor for [editorId] (null: a new recipe). */
    fun editorLinks(editorId: Long?)

    /** The editor's back stack entry, the view model owner its pickers share; null when no editor is open. */
    fun editorEntry(): NavBackStackEntry?

    /** Collaborators and delete for a recipe the user owns. */
    fun recipeSettings(id: Long)

    /** App settings: account, theme, text size. */
    fun settings()
}
