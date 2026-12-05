package com.bieniucieniu.cookbook.mobile.feature.settings

import androidx.navigation.NavGraphBuilder
import com.bieniucieniu.cookbook.mobile.ui.nav.AppNavigator
import com.bieniucieniu.cookbook.mobile.ui.nav.screen
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

fun NavGraphBuilder.settingsGraph(navigator: AppNavigator) {
    screen<Settings> { _, _ -> SettingsScreen(onBack = navigator::back) }
}

val settingsModule = module {
    viewModelOf(::SettingsViewModel)
}
