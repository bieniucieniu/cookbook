package com.bieniucieniu.cookbook.mobile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.bieniucieniu.cookbook.mobile.app.AppShell
import com.bieniucieniu.cookbook.mobile.data.ApiOrigin
import com.bieniucieniu.cookbook.mobile.data.ApiOriginStore
import com.bieniucieniu.cookbook.mobile.data.parseOrigins
import com.bieniucieniu.cookbook.mobile.di.cookbookModules
import org.koin.compose.KoinApplication
import org.koin.core.context.stopKoin
import org.koin.core.module.Module
import org.koin.dsl.koinConfiguration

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
        AppShell()
    }
}
