package com.bieniucieniu.cookbook.mobile.feature.editor

import androidx.compose.runtime.remember
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import com.bieniucieniu.cookbook.mobile.ui.nav.AppNavigator
import com.bieniucieniu.cookbook.mobile.ui.nav.screen

fun NavGraphBuilder.editorGraph(nav: NavController, navigator: AppNavigator) {
    screen<Editor> { _, route ->
        EditorScreen(
            id = route.id,
            onClose = navigator::back,
            onSaved = { saved -> navigator.recipes(saved) },
            onSettings = navigator::recipeSettings,
            onPickMaker = { ingredientId -> navigator.editorMaker(route.id, ingredientId) },
            onLinks = { navigator.editorLinks(route.id) },
        )
    }
    // The pickers edit the editor's draft: they take the view model from the Editor entry below them.
    screen<EditorMaker> { _, route ->
        val editor = remember(nav) { nav.getBackStackEntry<Editor>() }
        MakerScreen(route.ingredientId, editorViewModel(route.editorId, editor), onBack = navigator::back)
    }
    screen<EditorLinks> { _, route ->
        val editor = remember(nav) { nav.getBackStackEntry<Editor>() }
        LinksScreen(editorViewModel(route.editorId, editor), onBack = navigator::back)
    }
}
