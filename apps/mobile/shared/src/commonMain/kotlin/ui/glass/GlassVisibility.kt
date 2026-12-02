package com.bieniucieniu.cookbook.mobile.ui.glass

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.IntOffset

const val NAV_SLIDE_MILLIS = 350

private val slideSpec = tween<IntOffset>(NAV_SLIDE_MILLIS, easing = FastOutSlowInEasing)

/** Push / pop slides, iOS style: the new screen covers the old one, which shifts a quarter left. */
object NavMotion {
    val enter: EnterTransition = slideInHorizontally(slideSpec) { it }
    val exit: ExitTransition = slideOutHorizontally(slideSpec) { -it / 4 }
    val popEnter: EnterTransition = slideInHorizontally(slideSpec) { -it / 4 }
    val popExit: ExitTransition = slideOutHorizontally(slideSpec) { it }

    /**
     * Going back by replacing (cook parts): the arriving screen is drawn on top, so it slides in
     * fully from the left while the old one shifts a quarter right underneath.
     */
    val backEnter: EnterTransition = slideInHorizontally(slideSpec) { -it }
    val backExit: ExitTransition = slideOutHorizontally(slideSpec) { it / 4 }
}

/**
 * Wrap a navigation destination's content. [screenKey] is its back stack entry id, which
 * [ScreenBar] uses to hand the screen's bar to the shared [HostedTopBar].
 */
@Composable
fun GlassHost(screenKey: String, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalScreenKey provides screenKey, content = content)
}
