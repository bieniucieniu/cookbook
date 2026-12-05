package com.bieniucieniu.cookbook.mobile

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import com.bieniucieniu.cookbook.mobile.ui.glass.GlassHost
import com.bieniucieniu.cookbook.mobile.ui.glass.HostedTopBar
import com.bieniucieniu.cookbook.mobile.ui.glass.LocalInPane
import com.bieniucieniu.cookbook.mobile.ui.glass.LocalTopBarHost
import com.bieniucieniu.cookbook.mobile.ui.glass.TopBarHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.NavDestination.Companion.hasRoute
import com.bieniucieniu.cookbook.mobile.ui.glass.NavMotion
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.bieniucieniu.cookbook.mobile.data.ApiOrigin
import com.bieniucieniu.cookbook.mobile.data.ApiOriginStore
import com.bieniucieniu.cookbook.mobile.data.parseOrigins
import com.bieniucieniu.cookbook.mobile.di.cookbookModules
import com.bieniucieniu.cookbook.mobile.ui.ShellViewModel
import com.bieniucieniu.cookbook.mobile.ui.common.PageMessage
import com.bieniucieniu.cookbook.mobile.ui.common.atLeastExpanded
import com.bieniucieniu.cookbook.mobile.ui.common.widthClass
import com.bieniucieniu.cookbook.mobile.ui.editor.EditorScreen
import com.bieniucieniu.cookbook.mobile.ui.icons.Tabler
import com.bieniucieniu.cookbook.mobile.ui.nav.BrowseGraph
import com.bieniucieniu.cookbook.mobile.ui.nav.Cook
import com.bieniucieniu.cookbook.mobile.ui.nav.Editor
import com.bieniucieniu.cookbook.mobile.ui.nav.Recipe
import com.bieniucieniu.cookbook.mobile.ui.nav.RecipeList
import com.bieniucieniu.cookbook.mobile.ui.nav.RecipeSettings
import com.bieniucieniu.cookbook.mobile.ui.nav.Settings
import com.bieniucieniu.cookbook.mobile.ui.recipes.CookScreen
import com.bieniucieniu.cookbook.mobile.ui.recipes.CookTimersViewModel
import com.bieniucieniu.cookbook.mobile.ui.recipes.RecipeListScreen
import com.bieniucieniu.cookbook.mobile.ui.recipes.RecipeScreen
import com.bieniucieniu.cookbook.mobile.ui.recipes.RecipeSettingsScreen
import com.bieniucieniu.cookbook.mobile.ui.settings.SettingsScreen
import com.bieniucieniu.cookbook.mobile.ui.theme.CookbookTheme
import org.koin.compose.KoinApplication
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.context.stopKoin
import org.koin.core.module.Module
import org.koin.dsl.koinConfiguration

/** App-wide snackbar, so a screen can report a failed write without owning a scaffold slot. */
val LocalSnackbar = staticCompositionLocalOf<SnackbarHostState> { error("No snackbar host") }

/** The shell's session and preferences, for the account and settings actions in every top bar. */
val LocalShell = staticCompositionLocalOf<ShellViewModel> { error("No shell") }

/**
 * Root composable. [platform] provides the platform pieces (token store, auth launcher, SQLite
 * driver, timer alerts, photo picker). [apiUrl] is the API origin from the build: Android
 * `BuildConfig.API_URL`, iOS the `CookbookApiUrl` Info.plist key. It may be a comma-separated
 * list ([parseOrigins]): the first is the default, all are presets in debug Settings. Debug builds pass
 * [apiOriginStore], which holds an origin picked in Settings that replaces [apiUrl]. Android
 * hosts it from `MainActivity`, iOS from `MainViewController`.
 */
@Composable
fun App(platform: Module, apiUrl: String, apiOriginStore: ApiOriginStore? = null) {
    val presets = remember(apiUrl) { parseOrigins(apiUrl).ifEmpty { listOf(apiUrl.trim().trimEnd('/')) } }
    val buildDefault = presets.first()
    var origin by remember { mutableStateOf(apiOriginStore?.read() ?: buildDefault) }
    val owner = LocalViewModelStoreOwner.current
    // One app graph per origin. Koin is global and outlives this composition, and koinViewModel
    // keeps view models in the host's store, so a switch stops both before the new graph starts.
    key(origin) {
        val apiOrigin = remember {
            ApiOrigin(origin, presets, apiOriginStore) { next ->
                stopKoin()
                owner?.viewModelStore?.clear()
                origin = next
            }
        }
        CookbookGraph(platform, apiOrigin)
    }
}

@Composable
private fun CookbookGraph(platform: Module, origin: ApiOrigin) {
    KoinApplication(configuration = koinConfiguration { modules(cookbookModules(origin, platform)) }) {
        val shell = koinViewModel<ShellViewModel>()
        val theme by shell.theme.collectAsStateWithLifecycle()
        val textScale by shell.textScale.collectAsStateWithLifecycle()
        CookbookTheme(theme, textScale) {
            val snackbar = remember { SnackbarHostState() }
            LaunchedEffect(shell) { shell.messages.collect { snackbar.showSnackbar(it) } }
            CompositionLocalProvider(LocalSnackbar provides snackbar, LocalShell provides shell) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                    Box(Modifier.fillMaxSize()) {
                        CookbookNavHost(rememberNavController())
                        SnackbarHost(
                            snackbar,
                            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 88.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CookbookNavHost(nav: NavHostController) {
    val expanded = widthClass().atLeastExpanded
    val topBar = remember { TopBarHost() }
    val current by nav.currentBackStackEntryAsState()
    // Two-pane destinations draw a bar per pane instead of the shared one.
    val twoPane = expanded && current?.destination?.let { it.hasRoute<RecipeList>() || it.hasRoute<Recipe>() } == true
    CompositionLocalProvider(LocalTopBarHost provides topBar) {
        Box(Modifier.fillMaxSize()) {
            NavHost(
                navController = nav,
                startDestination = BrowseGraph,
                enterTransition = { NavMotion.enter },
                exitTransition = { NavMotion.exit },
                popEnterTransition = { NavMotion.popEnter },
                popExitTransition = { NavMotion.popExit },
            ) {
                navigation<BrowseGraph>(startDestination = RecipeList) {
                    composable<RecipeList> { entry ->
                        GlassHost(entry.id) {
                            val list = @Composable { selected: Int? ->
                                RecipeListScreen(
                                    selectedId = selected,
                                    onOpen = { id -> nav.navigate(Recipe(id)) },
                                    onNew = { nav.navigate(Editor()) },
                                    onSettings = { nav.navigate(Settings) },
                                )
                            }
                            if (expanded) {
                                TwoPane(list = { list(null) }) {
                                    PageMessage(Tabler.ChefHat, "Pick a recipe", detail = "Its steps open here.")
                                }
                            } else {
                                list(null)
                            }
                        }
                    }
                    composable<Recipe> { entry ->
                        GlassHost(entry.id) {
                            val id = entry.toRoute<Recipe>().id
                            val detail = @Composable { showBack: Boolean ->
                                RecipeScreen(
                                    id = id,
                                    onBack = if (showBack) ({ nav.popBackStack() }) else null,
                                    onCook = { step -> nav.navigate(Cook(id, step)) },
                                    onEdit = { nav.navigate(Editor(id)) },
                                    onSettings = { nav.navigate(RecipeSettings(id)) },
                                )
                            }
                            if (expanded) {
                                TwoPane(
                                    list = {
                                        RecipeListScreen(
                                            selectedId = id,
                                            // Swap the detail pane instead of stacking one entry per tap.
                                            onOpen = { other -> nav.navigate(Recipe(other)) { popUpTo<RecipeList>() } },
                                            onNew = { nav.navigate(Editor()) },
                                            onSettings = { nav.navigate(Settings) },
                                        )
                                    },
                                ) { detail(false) }
                            } else {
                                detail(true)
                            }
                        }
                    }
                    composable<RecipeSettings> { entry ->
                        GlassHost(entry.id) {
                            RecipeSettingsScreen(
                                id = entry.toRoute<RecipeSettings>().id,
                                onBack = { nav.popBackStack() },
                                onDeleted = { nav.popBackStack<RecipeList>(inclusive = false) },
                            )
                        }
                    }
                    composable<Cook> { entry ->
                        GlassHost(entry.id) {
                            val route = entry.toRoute<Cook>()
                            // Scoped to the browse graph, so timers keep running across step changes.
                            val graphEntry = remember(entry) { nav.getBackStackEntry<BrowseGraph>() }
                            val timers = koinViewModel<CookTimersViewModel>(viewModelStoreOwner = graphEntry)
                            CookScreen(
                                id = route.id,
                                step = route.step,
                                timers = timers,
                                onBack = { nav.popBackStack() },
                                onList = { if (!nav.popBackStack<Recipe>(inclusive = false)) nav.navigate(Recipe(route.id)) },
                            )
                        }
                    }
                    composable<Editor> { entry ->
                        GlassHost(entry.id) {
                            val route = entry.toRoute<Editor>()
                            EditorScreen(
                                id = route.id,
                                onClose = { nav.popBackStack() },
                                onSaved = { saved ->
                                    nav.navigate(Recipe(saved)) { popUpTo<RecipeList>() }
                                },
                                onSettings = { recipe -> nav.navigate(RecipeSettings(recipe)) },
                            )
                        }
                    }
                }
                composable<Settings> { entry ->
                    GlassHost(entry.id) { SettingsScreen(onBack = { nav.popBackStack() }) }
                }
            }
            // Outside the navigation stack: screens slide under it, and it switches to each screen's bar.
            HostedTopBar(topBar, current?.id, hasBar = !twoPane, modifier = Modifier.align(Alignment.TopCenter))
        }
    }
}

/** List next to detail on expanded widths (tablets, iPad, desktop-size windows). */
@Composable
private fun TwoPane(list: @Composable () -> Unit, detail: @Composable () -> Unit) = CompositionLocalProvider(LocalInPane provides true) {
    Row(Modifier.fillMaxSize()) {
        Box(Modifier.width(400.dp).fillMaxHeight()) { list() }
        VerticalDivider()
        Box(Modifier.weight(1f).fillMaxHeight()) { detail() }
    }
}
