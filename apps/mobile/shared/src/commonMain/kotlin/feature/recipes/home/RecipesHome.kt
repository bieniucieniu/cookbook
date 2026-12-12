package com.bieniucieniu.cookbook.mobile.feature.recipes.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffold
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.PaneAdaptedValue
import androidx.compose.material3.adaptive.layout.ThreePaneScaffoldDestinationItem
import androidx.compose.material3.adaptive.layout.ThreePaneScaffoldRole
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.navigation.BackNavigationBehavior
import androidx.compose.material3.adaptive.navigation.ThreePaneScaffoldNavigator
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.bieniucieniu.cookbook.mobile.feature.recipes.detail.RecipeScreen
import com.bieniucieniu.cookbook.mobile.feature.recipes.list.RecipeListScreen
import com.bieniucieniu.cookbook.mobile.ui.common.PageMessage
import com.bieniucieniu.cookbook.mobile.ui.glass.GlassHost
import com.bieniucieniu.cookbook.mobile.ui.glass.HostedBarKey
import com.bieniucieniu.cookbook.mobile.ui.glass.LocalInPane
import com.bieniucieniu.cookbook.mobile.ui.icons.Tabler
import com.bieniucieniu.cookbook.mobile.ui.nav.AppNavigator
import kotlinx.coroutines.launch

/** Back within the panes: on phones detail to list; side by side, past every pick at once. */
private val PaneBack = BackNavigationBehavior.PopUntilScaffoldValueChange

/**
 * The recipes home: the list and one recipe, in Material 3 adaptive panes. From expanded widths
 * they sit side by side and a pick swaps the detail; narrower, the detail covers the list and
 * back returns to it. Picks move the pane navigator, not the app's back stack, so the list (and
 * its scroll) stays put. [initialId] opens a recipe in the detail pane (deep links, after a save).
 *
 * The hosted top bar follows the visible pane; side by side each pane draws its own.
 */
@Composable
fun RecipesHomeScreen(entry: NavBackStackEntry, initialId: Long?, navigator: AppNavigator) {
    val panes = rememberListDetailPaneScaffoldNavigator<Long>(
        // Spacer 0: the panes meet at a divider, as on the web.
        scaffoldDirective = calculatePaneScaffoldDirective(currentWindowAdaptiveInfo()).copy(horizontalPartitionSpacerSize = 0.dp),
        initialDestinationHistory = buildList<ThreePaneScaffoldDestinationItem<Long>> {
            add(ThreePaneScaffoldDestinationItem(ListDetailPaneScaffoldRole.List))
            if (initialId != null) add(ThreePaneScaffoldDestinationItem(ListDetailPaneScaffoldRole.Detail, initialId))
        },
    )
    val scope = rememberCoroutineScope()
    val sideBySide = panes.shows(ListDetailPaneScaffoldRole.List) && panes.shows(ListDetailPaneScaffoldRole.Detail)
    val current = panes.currentDestination
    val selected = current?.takeIf { it.pane == ListDetailPaneScaffoldRole.Detail }?.contentKey
    // The recipe stays on screen while the detail pane slides away on phones.
    var shownId by rememberSaveable { mutableStateOf(initialId) }
    if (selected != null) shownId = selected

    val listKey = "${entry.id}/list"
    val detailKey = "${entry.id}/detail"
    HostedBarKey(
        entryKey = entry.id,
        screenKey = when {
            sideBySide -> null
            current?.pane == ListDetailPaneScaffoldRole.Detail -> detailKey
            else -> listKey
        },
    )
    val back = { scope.launch { panes.navigateBack(PaneBack) }; Unit }
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = panes.canNavigateBack(PaneBack),
        onBackCompleted = back,
    )

    ListDetailPaneScaffold(
        directive = panes.scaffoldDirective,
        scaffoldState = panes.scaffoldState,
        listPane = {
            AnimatedPane(Modifier.preferredWidth(400.dp)) {
                Pane(listKey, sideBySide) {
                    Row {
                        Box(Modifier.weight(1f)) {
                            RecipeListScreen(
                                selectedId = selected.takeIf { sideBySide },
                                onOpen = { id -> scope.launch { panes.navigateTo(ListDetailPaneScaffoldRole.Detail, id) } },
                                onNew = navigator::newRecipe,
                                onSettings = navigator::settings,
                            )
                        }
                        if (sideBySide) VerticalDivider(Modifier.fillMaxHeight())
                    }
                }
            }
        },
        detailPane = {
            AnimatedPane {
                Pane(detailKey, sideBySide) {
                    val id = if (sideBySide) selected else shownId
                    if (id == null) {
                        PageMessage(Tabler.ChefHat, "Pick a recipe", detail = "Its steps open here.")
                    } else {
                        RecipeScreen(
                            id = id,
                            onBack = if (sideBySide) null else back,
                            onCook = { step -> navigator.cook(id, step) },
                            onEdit = { navigator.editRecipe(id) },
                            onSettings = { navigator.recipeSettings(id) },
                        )
                    }
                }
            }
        },
    )
}

private fun ThreePaneScaffoldNavigator<*>.shows(role: ThreePaneScaffoldRole): Boolean =
    scaffoldValue[role] == PaneAdaptedValue.Expanded

/** One pane: its own top bar key, and its own bar when [besideAnother]. */
@Composable
private fun Pane(screenKey: String, besideAnother: Boolean, content: @Composable () -> Unit) {
    GlassHost(screenKey) {
        CompositionLocalProvider(LocalInPane provides besideAnother, content = content)
    }
}
