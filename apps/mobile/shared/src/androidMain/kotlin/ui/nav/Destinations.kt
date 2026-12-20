package com.bieniucieniu.cookbook.mobile.ui.nav

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.runtime.Composable
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.compose.dialog
import androidx.navigation.toRoute
import com.bieniucieniu.cookbook.mobile.ui.common.SheetFrame
import com.bieniucieniu.cookbook.mobile.ui.common.sheetDialogProperties
import com.bieniucieniu.cookbook.mobile.ui.glass.GlassHost

/*
 * How each destination is presented. Features declare their destinations with these instead of
 * `composable` / `dialog`, so the shell never lists routes to decide layout:
 *
 * - [screen]: pushed from the right, part of the hosted top bar. Every full screen.
 * - [sheet]: a bottom sheet on phones, a centred card on wide screens. For extra details or a
 *   few simple actions (buttons) only: forms and multi-step work get a [screen].
 */

/** A pushed screen. [content] gets the entry and its typed route. */
inline fun <reified T : Any> NavGraphBuilder.screen(
    noinline content: @Composable AnimatedContentScope.(entry: NavBackStackEntry, route: T) -> Unit,
) {
    composable<T> { entry -> GlassHost(entry.id) { content(entry, entry.toRoute()) } }
}

/**
 * A sheet: extra details or a few buttons. Not for forms or multi-step work, which get a
 * [screen]. [content] draws straight on the sheet (no `Scaffold`, whose background would cover
 * the sheet's colour); a `ScreenBar` in it becomes a `SheetHeader`. [onDismiss] runs on a tap
 * outside or a drag down.
 */
inline fun <reified T : Any> NavGraphBuilder.sheet(
    noinline onDismiss: () -> Unit,
    noinline content: @Composable (entry: NavBackStackEntry, route: T) -> Unit,
) {
    dialog<T>(dialogProperties = sheetDialogProperties()) { entry ->
        SheetFrame(onDismiss) { content(entry, entry.toRoute()) }
    }
}
