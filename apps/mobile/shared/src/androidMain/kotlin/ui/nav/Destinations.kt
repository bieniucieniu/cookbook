package com.bieniucieniu.cookbook.mobile.ui.nav

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.bieniucieniu.cookbook.mobile.ui.glass.LocalScreenKey

/**
 * A pushed screen, part of the hosted top bar: features declare their destinations with this
 * instead of `composable`. [content] gets the entry and its typed route. Sheets (details or a few
 * buttons only) get their own builder when the first one exists.
 */
inline fun <reified T : Any> NavGraphBuilder.screen(
    noinline content: @Composable AnimatedContentScope.(entry: NavBackStackEntry, route: T) -> Unit,
) {
    composable<T> { entry ->
        CompositionLocalProvider(LocalScreenKey provides entry.id) { content(entry, entry.toRoute()) }
    }
}
