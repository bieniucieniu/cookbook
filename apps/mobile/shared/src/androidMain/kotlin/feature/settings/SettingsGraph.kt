package com.bieniucieniu.cookbook.mobile.feature.settings

import androidx.navigation.NavGraphBuilder
import com.bieniucieniu.cookbook.mobile.ui.nav.AppNavigator
import com.bieniucieniu.cookbook.mobile.ui.nav.screen

fun NavGraphBuilder.settingsGraph(navigator: AppNavigator) {
    screen<Settings> { _, _ -> SettingsScreen(onBack = navigator::back) }
}
