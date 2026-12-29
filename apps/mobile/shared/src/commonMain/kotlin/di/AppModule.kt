package com.bieniucieniu.cookbook.mobile.di

import com.bieniucieniu.cookbook.api.CookbookApi
import com.bieniucieniu.cookbook.mobile.auth.AuthRepository
import com.bieniucieniu.cookbook.mobile.data.*
import com.bieniucieniu.cookbook.mobile.feature.editor.editorModule
import com.bieniucieniu.cookbook.mobile.feature.recipes.recipesModule
import com.bieniucieniu.cookbook.mobile.feature.settings.settingsModule
import com.bieniucieniu.cookbook.mobile.ui.common.Messenger
import io.ktor.client.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.koin.core.module.Module
import org.koin.core.qualifier.named
import org.koin.dsl.module
import org.koin.dsl.onClose

private val BaseUrl = named("baseUrl")


/** The app graph's coroutine scope, cancelled when the graph closes (an API origin switch). */
val RootScope = named("RootScope")

/**
 * Core app graph: data, auth, and the [Messenger]. The platform module provides `TokenStore`,
 * `AuthLauncher`, `CacheDriverFactory`, `TimerAlerts`, and `PhotoPicker`; feature modules add
 * their view models and services. The app owns the one [HttpClient]; [CookbookApi] and Coil
 * borrow it. [origin] is the API origin the graph is built for; `App` stops Koin and builds a new
 * graph when it changes, so everything closes on Koin stop.
 */
fun appModule(origin: ApiOrigin) = module {
    single { origin }
    single(BaseUrl) { origin.current }
    single(RootScope) { CoroutineScope(SupervisorJob() + Dispatchers.Main) } onClose { it?.cancel() }
    single { SessionToken(store = get()) }
    single { cookbookHttpClient(token = get()) } onClose { it?.close() }
    single { CookbookApi(baseUrl = get(BaseUrl), httpClient = get()) }
    single {
        val factory: CacheDriverFactory = get()
        factory.create()
    } onClose { it?.close() }
    single { Cache(driver = get()) }
    single { Stores(api = get(), cache = get()) }
    single { Prefs(cache = get(), scope = get(RootScope)) }
    single {
        RecipeRepository(
            api = get(),
            stores = get(),
            http = get(),
            baseUrl = get(BaseUrl),
            scope = get(RootScope)
        )
    }
    single {
        AuthRepository(
            api = get(),
            stores = get(),
            tokens = get(),
            launcher = get(),
            baseUrl = get(BaseUrl),
            scope = get(RootScope)
        )
    }
    single { Messenger() }
}

/** The platform module, the core graph, and each feature's module, for `KoinApplication`. */
fun cookbookModules(origin: ApiOrigin, platform: Module): List<Module> =
    listOf(platform, appModule(origin), recipesModule, editorModule, settingsModule)
