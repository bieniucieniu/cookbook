package com.bieniucieniu.cookbook.mobile.feature.editor

import androidx.compose.runtime.remember
import androidx.navigation.NavGraphBuilder
import com.bieniucieniu.cookbook.mobile.ui.nav.AppNavigator
import com.bieniucieniu.cookbook.mobile.ui.nav.screen

fun NavGraphBuilder.editorGraph(navigator: AppNavigator) {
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
    screen<EditorMaker> { entry, route ->
        val owner = remember(entry) { navigator.editorEntry() ?: entry }
        MakerScreen(route.ingredientId, editorViewModel(route.editorId, owner), onBack = navigator::back)
    }
    screen<EditorLinks> { entry, route ->
        val owner = remember(entry) { navigator.editorEntry() ?: entry }
        LinksScreen(editorViewModel(route.editorId, owner), onBack = navigator::back)
    }
}
