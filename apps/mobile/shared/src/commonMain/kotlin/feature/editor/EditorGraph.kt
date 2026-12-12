package com.bieniucieniu.cookbook.mobile.feature.editor

import androidx.navigation.NavGraphBuilder
import com.bieniucieniu.cookbook.mobile.ui.nav.AppNavigator
import com.bieniucieniu.cookbook.mobile.ui.nav.screen
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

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

val editorModule = module {
    viewModel { (id: Long?) -> EditorViewModel(id, get(), get(), get(), get()) }
}
