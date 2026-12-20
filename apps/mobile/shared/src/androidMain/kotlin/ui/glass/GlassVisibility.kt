package com.bieniucieniu.cookbook.mobile.ui.glass

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.ui.unit.IntOffset

private val slideSpec = tween<IntOffset>(350, easing = FastOutSlowInEasing)

/** Push / pop slides, iOS style: the new screen covers the old one, which shifts a quarter left. */
object NavMotion {
    val enter: EnterTransition = slideInHorizontally(slideSpec) { it }
    val exit: ExitTransition = slideOutHorizontally(slideSpec) { -it / 4 }
    val popEnter: EnterTransition = slideInHorizontally(slideSpec) { -it / 4 }
    val popExit: ExitTransition = slideOutHorizontally(slideSpec) { it }
}
