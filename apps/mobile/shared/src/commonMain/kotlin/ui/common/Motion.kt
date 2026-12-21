package com.bieniucieniu.cookbook.mobile.ui.common

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.bieniucieniu.cookbook.mobile.data.Resource
import kotlinx.coroutines.delay

/** Which part of a page shows: the spinner, the error, or the content. */
enum class PagePhase { Loading, Error, Content }

/** The phase of a page fed by [resource]: content once data exists, even while a refresh runs. */
fun Resource<*>.phase(): PagePhase = when {
    data != null -> PagePhase.Content
    error != null -> PagePhase.Error
    else -> PagePhase.Loading
}

/** M3 "fade through" with a small rise: the old part fades out fast, the new one fades in and slides up. */
fun <S> AnimatedContentTransitionScope<S>.fadeThrough(): ContentTransform =
    (fadeIn(tween(220, delayMillis = 60)) + slideInVertically(tween(260, delayMillis = 60)) { it / 24 }) togetherWith
        fadeOut(tween(90))

/**
 * Animates between a page's spinner, error, and content. [state] is handed to [content] (so the
 * outgoing part keeps drawing its own data while it fades); only a change of [phase] animates,
 * not every new value.
 */
@Composable
fun <S> PageTransition(
    state: S,
    phase: (S) -> PagePhase,
    modifier: Modifier = Modifier,
    content: @Composable (S) -> Unit,
) {
    AnimatedContent(
        targetState = state,
        modifier = modifier,
        transitionSpec = { fadeThrough() },
        contentKey = phase,
        label = "page",
    ) { content(it) }
}

/**
 * A list row that fades and rises in when the list first shows, staggered by [index]. Rows
 * composed later (scrolling, or after [enabled] goes false) appear at once.
 */
@Composable
fun Modifier.appear(index: Int, enabled: Boolean): Modifier {
    val progress = remember { Animatable(if (enabled) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (progress.value < 1f) {
            delay(30L * index.coerceAtMost(10))
            progress.animateTo(1f, tween(240))
        }
    }
    val rise = 12.dp
    return graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * rise.toPx()
    }
}
