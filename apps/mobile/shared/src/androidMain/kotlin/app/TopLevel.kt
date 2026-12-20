package com.bieniucieniu.cookbook.mobile.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState
import com.bieniucieniu.cookbook.mobile.feature.recipes.RecipesGraph
import com.bieniucieniu.cookbook.mobile.ui.common.WidthClass
import com.bieniucieniu.cookbook.mobile.ui.common.widthClass
import com.bieniucieniu.cookbook.mobile.ui.icons.Tabler

/**
 * The app's top-level areas, each a nested graph with its own back stack. There is one today;
 * a second (search, a shopping list) turns on the navigation bar (phones) or rail (wider).
 */
enum class TopLevel(val graph: Any, val label: String, val icon: ImageVector) {
    Recipes(RecipesGraph, "Recipes", Tabler.ChefHat),
}

/**
 * Switches area like a tab bar: each area keeps its stack (saved and restored), and picking the
 * current one again returns to its root.
 */
fun NavController.navigateTo(top: TopLevel) {
    navigate(top.graph) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** The navigation bar or rail around [content], once there is more than one [TopLevel] area. */
@Composable
fun AppScaffold(nav: NavController, content: @Composable () -> Unit) {
    val areas = TopLevel.entries
    if (areas.size < 2) {
        content()
        return
    }
    val entry by nav.currentBackStackEntryAsState()
    val selected = areas.firstOrNull { top -> entry?.destination?.hierarchy?.any { it.hasRoute(top.graph::class) } == true }
    if (widthClass() >= WidthClass.Medium) {
        Row(Modifier.fillMaxSize()) {
            NavigationRail {
                areas.forEach { top ->
                    NavigationRailItem(
                        selected = top == selected,
                        onClick = { nav.navigateTo(top) },
                        icon = { Icon(top.icon, contentDescription = null) },
                        label = { Text(top.label) },
                    )
                }
            }
            Box(Modifier.weight(1f)) { content() }
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) { content() }
            NavigationBar {
                areas.forEach { top ->
                    NavigationBarItem(
                        selected = top == selected,
                        onClick = { nav.navigateTo(top) },
                        icon = { Icon(top.icon, contentDescription = null) },
                        label = { Text(top.label) },
                    )
                }
            }
        }
    }
}
