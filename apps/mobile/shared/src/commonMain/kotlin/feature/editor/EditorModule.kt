package com.bieniucieniu.cookbook.mobile.feature.editor

import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val editorModule = module {
    viewModel { (id: Long?) -> EditorViewModel(id, get(), get(), get(), get()) }
}
