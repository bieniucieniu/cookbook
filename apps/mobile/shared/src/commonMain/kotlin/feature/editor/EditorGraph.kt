package com.bieniucieniu.cookbook.mobile.feature.editor

import androidx.navigation.NavGraphBuilder
import com.bieniucieniu.cookbook.mobile.ui.nav.AppNavigator
import com.bieniucieniu.cookbook.mobile.ui.nav.cover
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

fun NavGraphBuilder.editorGraph(navigator: AppNavigator) {
    cover<Editor> { _, route ->
        EditorScreen(
            id = route.id,
            onClose = navigator::back,
            onSaved = { saved -> navigator.recipes(saved) },
            onSettings = navigator::recipeSettings,
        )
    }
}

val editorModule = module {
    viewModel { (id: Int?) -> EditorViewModel(id, get(), get(), get(), get()) }
}
