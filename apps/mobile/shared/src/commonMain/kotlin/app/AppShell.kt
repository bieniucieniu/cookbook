package com.bieniucieniu.cookbook.mobile.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import com.bieniucieniu.cookbook.mobile.data.Prefs
import com.bieniucieniu.cookbook.mobile.feature.editor.editorGraph
import com.bieniucieniu.cookbook.mobile.feature.recipes.RecipesGraph
import com.bieniucieniu.cookbook.mobile.feature.recipes.recipesGraph
import com.bieniucieniu.cookbook.mobile.feature.settings.settingsGraph
import com.bieniucieniu.cookbook.mobile.ui.common.Message
import com.bieniucieniu.cookbook.mobile.ui.common.Messenger
import com.bieniucieniu.cookbook.mobile.ui.glass.HostedTopBar
import com.bieniucieniu.cookbook.mobile.ui.glass.LocalTopBarHost
import com.bieniucieniu.cookbook.mobile.ui.glass.NavMotion
import com.bieniucieniu.cookbook.mobile.ui.glass.TopBarHost
import com.bieniucieniu.cookbook.mobile.ui.nav.defaultExit
import com.bieniucieniu.cookbook.mobile.ui.nav.defaultPopEnter

import com.bieniucieniu.cookbook.mobile.ui.theme.CookbookTheme
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * Everything around the screens, inside the Koin graph: theme and text size, the snackbar fed by
 * the [Messenger], the top-level area chrome ([AppScaffold]), the navigation host, and the one
 * hosted top bar above it.
 */
@Composable
fun AppShell() {
    val prefs = koinInject<Prefs>()
    val theme by prefs.theme.collectAsStateWithLifecycle()
    val textScale by prefs.textScale.collectAsStateWithLifecycle()
    CookbookTheme(theme, textScale) {
        val snackbar = remember { SnackbarHostState() }
        val messenger = koinInject<Messenger>()
        LaunchedEffect(messenger) { messenger.messages.collect { snackbar.show(it) } }
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Box(Modifier.fillMaxSize()) {
                val nav = rememberNavController()
                AppScaffold(nav) { AppNavHost(nav) }
                SnackbarHost(
                    snackbar,
                    // Clear of the cook toolbar: glass views sit above everything but dialogs.
                    Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 88.dp),
                )
            }
        }
    }
}

/** Shows [message] until it is acted on, dismissed, times out, or its owner goes away. */
private suspend fun SnackbarHostState.show(message: Message) = coroutineScope {
    val showing = launch {
        val result = showSnackbar(
            message.text,
            actionLabel = message.action,
            withDismissAction = message.indefinite || message.action != null,
            duration = when {
                message.indefinite -> SnackbarDuration.Indefinite
                message.action != null -> SnackbarDuration.Long
                else -> SnackbarDuration.Short
            },
        )
        if (result == SnackbarResult.ActionPerformed) message.onAction() else message.onDismiss()
    }
    val withdraw = message.owner?.invokeOnCompletion { showing.cancel() }
    showing.join()
    withdraw?.dispose()
}

@Composable
private fun AppNavHost(nav: NavHostController) {
    val navigator = remember(nav) { NavControllerNavigator(nav) }
    val topBar = remember { TopBarHost() }
    val backStack by nav.currentBackStack.collectAsStateWithLifecycle()
    // The hosted bar belongs to the top screen; sheets (dialogs) and graphs above or around it do not change it.
    val screen = backStack.lastOrNull { it.destination is ComposeNavigator.Destination }
    LaunchedEffect(navigator) { DeepLinks.links.collect { uri -> parseDeepLink(uri)?.let(navigator::open) } }
    CompositionLocalProvider(LocalTopBarHost provides topBar) {
        Box(Modifier.fillMaxSize()) {
            NavHost(
                navController = nav,
                startDestination = RecipesGraph,
                enterTransition = { NavMotion.enter },
                exitTransition = { defaultExit() },
                popEnterTransition = { defaultPopEnter() },
                popExitTransition = { NavMotion.popExit },
            ) {
                recipesGraph(nav, navigator)
                editorGraph(navigator)
                settingsGraph(navigator)
            }
            // Outside the navigation stack: screens slide under it, and it switches to each screen's bar.
            HostedTopBar(topBar, screen?.id, Modifier.align(Alignment.TopCenter))
        }
    }
}
