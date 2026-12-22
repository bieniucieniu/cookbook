package com.bieniucieniu.cookbook.mobile.ios

import androidx.compose.runtime.Composable
import com.bieniucieniu.cookbook.mobile.feature.editor.EditorScreen
import com.bieniucieniu.cookbook.mobile.feature.editor.LinksScreen
import com.bieniucieniu.cookbook.mobile.feature.editor.MakerScreen
import com.bieniucieniu.cookbook.mobile.feature.editor.editorViewModel
import com.bieniucieniu.cookbook.mobile.feature.recipes.cook.CookScreen
import com.bieniucieniu.cookbook.mobile.feature.recipes.detail.RecipeScreen
import com.bieniucieniu.cookbook.mobile.feature.recipes.list.RecipeListScreen
import com.bieniucieniu.cookbook.mobile.feature.recipes.recipeViewModel
import com.bieniucieniu.cookbook.mobile.feature.recipes.settings.RecipeSettingsScreen
import com.bieniucieniu.cookbook.mobile.feature.settings.SettingsScreen

/**
 * One factory per destination of the SwiftUI stack (`iosApp/iosApp/Navigation/Screens.swift`).
 * Each returns a fresh hosting controller for the shared screen; the callbacks are the Swift
 * router's moves.
 */
object Screens {
    fun recipeList(onOpen: (Long) -> Unit, onNew: () -> Unit, onSettings: () -> Unit): ScreenHandle = screen {
        RecipeListScreen(onOpen = onOpen, onNew = onNew, onSettings = onSettings)
    }

    fun recipe(
        id: Long,
        onBack: () -> Unit,
        onCook: (String?) -> Unit,
        onEdit: () -> Unit,
        onSettings: () -> Unit,
        onOpenRecipe: (Long) -> Unit,
    ): ScreenHandle = screen {
        RecipeScreen(
            id = id,
            onBack = onBack,
            onCook = onCook,
            onEdit = onEdit,
            onSettings = onSettings,
            onOpenRecipe = onOpenRecipe,
            viewModel = recipeViewModel(id, IosApp.recipeOwner(id)),
        )
    }

    /** [step] is only the page to open on. */
    fun cook(id: Long, step: String?, onBack: () -> Unit, onList: () -> Unit): ScreenHandle = screen {
        CookScreen(id = id, step = step, onBack = onBack, onList = onList, viewModel = recipeViewModel(id, IosApp.recipeOwner(id)))
    }

    /** [id] null: a new recipe. Swift passes -1 for none (Kotlin `Long?` reaches Swift boxed). */
    fun editor(
        id: Long,
        onClose: () -> Unit,
        onSaved: (Long) -> Unit,
        onSettings: (Long) -> Unit,
        onPickMaker: (Long) -> Unit,
        onLinks: () -> Unit,
    ): ScreenHandle = screen {
        EditorScreen(
            id = id.takeIf { it >= 0 },
            onClose = onClose,
            onSaved = onSaved,
            onSettings = onSettings,
            onPickMaker = onPickMaker,
            onLinks = onLinks,
            viewModel = editorVm(id),
        )
    }

    /** "Can be made with" for [ingredientId], over the editor for [id] (-1: new). */
    fun editorMaker(id: Long, ingredientId: Long, onBack: () -> Unit): ScreenHandle = screen {
        MakerScreen(ingredientId, editorVm(id), onBack)
    }

    /** "Goes well with", over the editor for [id] (-1: new). */
    fun editorLinks(id: Long, onBack: () -> Unit): ScreenHandle = screen {
        LinksScreen(editorVm(id), onBack)
    }

    /** The editor's view model for [id] (-1: new), shared with its pickers. */
    @Composable
    private fun editorVm(id: Long) = editorViewModel(id.takeIf { it >= 0 }, IosApp.editorOwner(id))

    fun recipeSettings(id: Long, onBack: () -> Unit, onDeleted: () -> Unit): ScreenHandle = screen {
        RecipeSettingsScreen(id = id, onBack = onBack, onDeleted = onDeleted)
    }

    fun settings(onBack: () -> Unit): ScreenHandle = screen {
        SettingsScreen(onBack = onBack)
    }
}
