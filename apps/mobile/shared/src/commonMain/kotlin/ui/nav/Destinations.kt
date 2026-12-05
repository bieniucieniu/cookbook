package com.bieniucieniu.cookbook.mobile.ui.nav

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.runtime.Composable
import androidx.compose.ui.window.DialogProperties
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.compose.dialog
import androidx.navigation.toRoute
import com.bieniucieniu.cookbook.mobile.ui.common.SheetFrame
import com.bieniucieniu.cookbook.mobile.ui.glass.GlassHost
import com.bieniucieniu.cookbook.mobile.ui.glass.NavMotion
import kotlin.reflect.KClass

/*
 * How each destination is presented. Features declare their destinations with these instead of
 * `composable` / `dialog`, so the shell never lists routes to decide layout or motion:
 *
 * - [screen]: pushed from the right (the default), part of the hosted top bar.
 * - [cover]: slides up over the current screen and back down (cook mode, the editor).
 * - [sheet]: a bottom sheet on phones, a centred card on wide screens (settings).
 */

/** Routes declared with [cover]. The NavHost's default motion keeps the screen under a cover still. */
private val coverRoutes = mutableSetOf<KClass<*>>()

/** True when this entry's destination was declared with [cover]. */
fun NavDestination.isCover(): Boolean = coverRoutes.any { hasRoute(it) }

/** A pushed screen. [content] gets the entry and its typed route. */
inline fun <reified T : Any> NavGraphBuilder.screen(
    noinline content: @Composable AnimatedContentScope.(entry: NavBackStackEntry, route: T) -> Unit,
) {
    composable<T> { entry -> GlassHost(entry.id) { content(entry, entry.toRoute()) } }
}

/** A full-screen cover: slides up over the current screen, which stays put underneath. */
inline fun <reified T : Any> NavGraphBuilder.cover(
    noinline content: @Composable AnimatedContentScope.(entry: NavBackStackEntry, route: T) -> Unit,
) {
    registerCover(T::class)
    composable<T>(
        enterTransition = { NavMotion.coverEnter },
        popEnterTransition = null,
        popExitTransition = { NavMotion.coverExit },
    ) { entry -> GlassHost(entry.id) { content(entry, entry.toRoute()) } }
}

/** A sheet. [content] gets a dismiss callback (back), and draws its own header via `ScreenBar`. */
inline fun <reified T : Any> NavGraphBuilder.sheet(
    noinline onDismiss: () -> Unit,
    noinline content: @Composable (entry: NavBackStackEntry, route: T) -> Unit,
) {
    dialog<T>(dialogProperties = DialogProperties(usePlatformDefaultWidth = false)) { entry ->
        SheetFrame(onDismiss) { content(entry, entry.toRoute()) }
    }
}

@PublishedApi
internal fun registerCover(route: KClass<*>) {
    coverRoutes += route
}

/** NavHost default for the screen being left: still under a cover, else shifted left as the new screen pushes in. */
fun AnimatedContentTransitionScope<NavBackStackEntry>.defaultExit(): ExitTransition =
    if (targetState.destination.isCover()) NavMotion.stay else NavMotion.exit

/** NavHost default for the screen coming back: already in place when a cover leaves, else slid back in. */
fun AnimatedContentTransitionScope<NavBackStackEntry>.defaultPopEnter(): EnterTransition =
    if (initialState.destination.isCover()) EnterTransition.None else NavMotion.popEnter
