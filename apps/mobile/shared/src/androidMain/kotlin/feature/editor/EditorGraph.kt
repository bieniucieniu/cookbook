package com.bieniucieniu.cookbook.mobile.feature.editor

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
        )
    }
}
