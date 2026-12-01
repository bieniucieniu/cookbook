package com.bieniucieniu.cookbook.mobile

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.bieniucieniu.cookbook.mobile.di.appModule
import com.bieniucieniu.cookbook.mobile.ui.recipes.RecipeDetailScreen
import com.bieniucieniu.cookbook.mobile.ui.recipes.RecipeListScreen
import kotlinx.serialization.Serializable
import org.koin.compose.KoinApplication
import org.koin.dsl.koinConfiguration

@Serializable
data object RecipeListRoute

@Serializable
data class RecipeDetailRoute(val id: String)

@Composable
fun App() {
    KoinApplication(configuration = koinConfiguration { modules(appModule(platformBaseUrl())) }) {
        MaterialTheme {
            val nav = rememberNavController()
            NavHost(navController = nav, startDestination = RecipeListRoute) {
                composable<RecipeListRoute> {
                    RecipeListScreen(onOpen = { id -> nav.navigate(RecipeDetailRoute(id)) })
                }
                composable<RecipeDetailRoute> { entry ->
                    RecipeDetailScreen(
                        id = entry.toRoute<RecipeDetailRoute>().id,
                        onBack = { nav.popBackStack() },
                    )
                }
            }
        }
    }
}
